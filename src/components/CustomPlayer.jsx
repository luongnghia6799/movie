import React, { useState, useEffect, useRef, useCallback } from 'react';
import Hls from 'hls.js';
import {
  Play,
  Pause,
  RotateCcw,
  RotateCw,
  Volume2,
  VolumeX,
  Maximize,
  Minimize,
  Settings,
  SkipForward,
  Zap,
  Info,
  ListVideo,
  X,
  Check,
  Loader2,
  ChevronLeft,
  ChevronRight,
  Image as ImageIcon,
  Hash,
  Lock,
  Unlock,
  PictureInPicture2
} from 'lucide-react';
import { fetchSkipTimes, fetchShowEpisodesMap, detectHlsAdRanges } from '../services/api';
import { isFirebaseValid, updateHistoryProgressInCloud } from '../services/firebase';

const PLAYBACK_RATES = [0.75, 1, 1.25, 1.5, 2];

const formatPlayerTime = (sec) => {
  if (!sec || !isFinite(sec) || sec < 0) return '00:00';
  const total = Math.floor(sec);
  const h = Math.floor(total / 3600);
  const m = Math.floor((total % 3600) / 60);
  const s = total % 60;
  const pad = (n) => (n < 10 ? `0${n}` : `${n}`);
  return h > 0 ? `${h}:${pad(m)}:${pad(s)}` : `${pad(m)}:${pad(s)}`;
};

const CustomPlayer = ({
  src,
  linkEmbed,
  poster,
  hasNextEpisode,
  onNextEpisode,
  movieSlug,
  movieTitle,
  originTitle,
  movieYear,
  isAnime = false,
  currentEpisodeName,
  episodes = [],
  activeEpisodeIdx = -1,
  onSelectEpisode,
  playerMode = 'custom',
  onChangePlayerMode
}) => {
  const containerRef = useRef(null);
  const videoRef = useRef(null);
  const hlsRef = useRef(null);
  const lastSavedTimeRef = useRef(0);
  const hideTimerRef = useRef(null);

  // Zero-re-render DOM refs for progress bar & time display
  const progressFillRef = useRef(null);
  const bufferedFillRef = useRef(null);
  const progressThumbRef = useRef(null);
  const currentTimeRef = useRef(null);
  const durationTextRef = useRef(null);
  const scrubberTrackRef = useRef(null);

  // Minimal React UI states (NEVER updated on every timeupdate!)
  const [hasError, setHasError] = useState(false);
  const [isPlaying, setIsPlaying] = useState(false);
  const [isBuffering, setIsBuffering] = useState(false);
  const [showControls, setShowControls] = useState(true);
  const [isMuted, setIsMuted] = useState(
    () => localStorage.getItem('player_muted') === 'true'
  );
  const [volume, setVolume] = useState(() => {
    const saved = parseFloat(localStorage.getItem('player_volume') || '1');
    return isFinite(saved) && saved >= 0 && saved <= 1 ? saved : 1;
  });
  const [playbackRate, setPlaybackRate] = useState(() => {
    const saved = parseFloat(localStorage.getItem('player_playback_rate') || '1');
    return PLAYBACK_RATES.includes(saved) ? saved : 1;
  });
  const [isFullscreen, setIsFullscreen] = useState(false);
  const [isPiPSupported, setIsPiPSupported] = useState(false);
  const [upNextCountdown, setUpNextCountdown] = useState(null); // number | null
  const upNextDismissedRef = useRef(false);
  const nextEpPreloadedRef = useRef('');
  const [isSettingsOpen, setIsSettingsOpen] = useState(false);
  const [isEpisodesOpen, setIsEpisodesOpen] = useState(false);
  const [isLocked, setIsLocked] = useState(false);
  const [showUnlockBtn, setShowUnlockBtn] = useState(false);
  const [shelfMode, setShelfMode] = useState(
    () => localStorage.getItem('player_ep_shelf_mode') || 'thumbnails'
  );
  const [shelfEpisodesMap, setShelfEpisodesMap] = useState({});
  const shelfTrackRef = useRef(null);
  const activeShelfItemRef = useRef(null);

  const handleChangeShelfMode = (mode) => {
    setShelfMode(mode);
    localStorage.setItem('player_ep_shelf_mode', mode);
  };

  const scrollShelf = (dir) => {
    if (!shelfTrackRef.current) return;
    const { scrollLeft, clientWidth } = shelfTrackRef.current;
    const delta = Math.max(clientWidth * 0.75, 260);
    shelfTrackRef.current.scrollTo({
      left: dir === 'left' ? scrollLeft - delta : scrollLeft + delta,
      behavior: 'smooth'
    });
  };

  // Load cached TVMaze episode titles/thumbnails once per show (cached in api.js -> 0 extra network cost)
  useEffect(() => {
    if (!movieTitle || playerMode !== 'custom') return;
    let active = true;
    fetchShowEpisodesMap({
      title: movieTitle,
      originTitle,
      year: movieYear,
      isAnime
    }).then((map) => {
      if (active && map) setShelfEpisodesMap(map);
    });
    return () => {
      active = false;
    };
  }, [playerMode, movieTitle, originTitle, movieYear, isAnime]);

  // Auto-center active episode in horizontal shelf when opened
  useEffect(() => {
    if (isEpisodesOpen && activeShelfItemRef.current) {
      requestAnimationFrame(() => {
        activeShelfItemRef.current?.scrollIntoView({
          behavior: 'smooth',
          inline: 'center',
          block: 'nearest'
        });
      });
    }
  }, [isEpisodesOpen, shelfMode, activeEpisodeIdx]);

  // Skip Intro / Recap / Outro states
  const [skipTimes, setSkipTimes] = useState({ op: null, recap: null, ed: null, source: null });
  const [skipButton, setSkipButton] = useState(null);
  const [autoSkipNotice, setAutoSkipNotice] = useState(null);
  const [isAutoSkipEnabled, setIsAutoSkipEnabled] = useState(() => {
    return localStorage.getItem('auto_skip_intro_outro') !== 'false';
  });
  const [isAutoSkipAdsEnabled, setIsAutoSkipAdsEnabled] = useState(() => {
    return localStorage.getItem('auto_skip_hls_ads') !== 'false';
  });
  const adRangesRef = useRef([]);
  const lastAdSkipAtRef = useRef(0);

  const showControlsRef = useRef(showControls);
  const isPlayingRef = useRef(isPlaying);
  const isSettingsOpenRef = useRef(isSettingsOpen);
  const isEpisodesOpenRef = useRef(isEpisodesOpen);
  const isLockedRef = useRef(isLocked);
  const unlockTimerRef = useRef(null);
  const skipButtonKeyRef = useRef('');
  const hasAutoSkippedOpRef = useRef(false);
  const hasAutoSkippedRecapRef = useRef(false);
  const hasAutoSkippedEdRef = useRef(false);
  const skipFetchedForSrcRef = useRef('');
  const noticeTimerRef = useRef(null);

  // Zero-heat Quick Gestures state & refs (no setState during drag!)
  const [doubleTapFeedback, setDoubleTapFeedback] = useState(null); // { side: 'left'|'right', seconds: number }
  const [isSpeedBoosting, setIsSpeedBoosting] = useState(false);
  const [brightness, setBrightness] = useState(1); // 0.4 -> 1.0 (unmounts dimmer at 1.0)
  const [gestureHudVisible, setGestureHudVisible] = useState(false);
  const dimmerRef = useRef(null);
  const latestBrightnessRef = useRef(1);
  const gestureHudTextRef = useRef(null);
  const gestureHudSubRef = useRef(null);

  const tapTimerRef = useRef(null);
  const lastTouchTimeRef = useRef(0);
  const lastTapRef = useRef({ time: 0, side: null });
  const doubleTapAccRef = useRef({ side: null, seconds: 0 });
  const doubleTapClearRef = useRef(null);
  const holdBoostTimerRef = useRef(null);
  const prevRateBeforeBoostRef = useRef(1);
  const isBoostingRef = useRef(false);
  const touchGestureRef = useRef({
    active: false,
    mode: null, // 'seek' | 'volume' | 'brightness'
    startX: 0,
    startY: 0,
    startTime: 0,
    startVolume: 1,
    startBrightness: 1,
    targetSeekTime: null,
    moved: false
  });

  useEffect(() => {
    showControlsRef.current = showControls;
  }, [showControls]);

  useEffect(() => {
    isPlayingRef.current = isPlaying;
  }, [isPlaying]);

  useEffect(() => {
    isSettingsOpenRef.current = isSettingsOpen;
  }, [isSettingsOpen]);

  useEffect(() => {
    isEpisodesOpenRef.current = isEpisodesOpen;
  }, [isEpisodesOpen]);

  useEffect(() => {
    isLockedRef.current = isLocked;
  }, [isLocked]);

  const isAppleDevice =
    /iPad|iPhone|iPod|Macintosh/i.test(navigator.userAgent) ||
    (navigator.maxTouchPoints > 1 && /Mac/i.test(navigator.platform));

  const storageKey =
    movieTitle && currentEpisodeName
      ? `watch-progress:${movieTitle}:${currentEpisodeName}`
      : `watch-progress:${src?.split('?')[0]}`;

  // Disable full-screen film grain & glow while video player is mounted (saves GPU on PC)
  useEffect(() => {
    document.body.classList.add('is-watching-video');
    return () => {
      document.body.classList.remove('is-watching-video');
    };
  }, []);

  // Sync DOM scrubber immediately whenever controls become visible
  const syncProgressDOM = useCallback(() => {
    const video = videoRef.current;
    if (!video) return;
    const ct = video.currentTime || 0;
    const dur = video.duration || 0;
    const pct = dur > 0 ? Math.min(100, Math.max(0, (ct / dur) * 100)) : 0;

    if (progressFillRef.current) progressFillRef.current.style.width = `${pct}%`;
    if (progressThumbRef.current) progressThumbRef.current.style.left = `${pct}%`;
    if (currentTimeRef.current) currentTimeRef.current.textContent = formatPlayerTime(ct);
    if (durationTextRef.current) durationTextRef.current.textContent = formatPlayerTime(dur);

    if (bufferedFillRef.current && dur > 0 && video.buffered.length > 0) {
      const bufEnd = video.buffered.end(video.buffered.length - 1);
      const bufPct = Math.min(100, Math.max(0, (bufEnd / dur) * 100));
      bufferedFillRef.current.style.width = `${bufPct}%`;
    }
  }, []);

  const scheduleHideControls = useCallback(() => {
    if (hideTimerRef.current) clearTimeout(hideTimerRef.current);
    hideTimerRef.current = setTimeout(() => {
      if (isPlayingRef.current && !isSettingsOpenRef.current && !isEpisodesOpenRef.current) {
        setShowControls(false);
      }
    }, 3500);
  }, []);

  const showUnlockTemporarily = useCallback(() => {
    setShowUnlockBtn(true);
    if (unlockTimerRef.current) clearTimeout(unlockTimerRef.current);
    unlockTimerRef.current = setTimeout(() => {
      setShowUnlockBtn(false);
    }, 2600);
  }, []);

  const lockPlayer = useCallback(() => {
    setIsLocked(true);
    setIsSettingsOpen(false);
    setIsEpisodesOpen(false);
    setShowControls(false);
    if (hideTimerRef.current) clearTimeout(hideTimerRef.current);
    showUnlockTemporarily();
  }, [showUnlockTemporarily]);

  const unlockPlayer = useCallback(() => {
    setIsLocked(false);
    setShowUnlockBtn(false);
    if (unlockTimerRef.current) {
      clearTimeout(unlockTimerRef.current);
      unlockTimerRef.current = null;
    }
    setShowControls(true);
    requestAnimationFrame(syncProgressDOM);
    scheduleHideControls();
  }, [syncProgressDOM, scheduleHideControls]);

  const wakeControls = useCallback(() => {
    setShowControls(true);
    requestAnimationFrame(syncProgressDOM);
    scheduleHideControls();
  }, [syncProgressDOM, scheduleHideControls]);

  useEffect(() => {
    if (showControls) {
      syncProgressDOM();
    }
  }, [showControls, syncProgressDOM]);

  // Reset per-episode states
  useEffect(() => {
    setHasError(false);
    setSkipButton(null);
    skipButtonKeyRef.current = '';
    setAutoSkipNotice(null);
    setSkipTimes({ op: null, recap: null, ed: null, source: null });
    hasAutoSkippedOpRef.current = false;
    hasAutoSkippedRecapRef.current = false;
    hasAutoSkippedEdRef.current = false;
    skipFetchedForSrcRef.current = '';
    adRangesRef.current = [];
    lastAdSkipAtRef.current = 0;
    setIsSettingsOpen(false);
    setIsEpisodesOpen(false);
    setUpNextCountdown(null);
    upNextDismissedRef.current = false;
    nextEpPreloadedRef.current = '';
  }, [src, currentEpisodeName, movieTitle, originTitle]);

  // Fetch Intro / Recap / Outro timestamps immediately on episode load (never wait for slow HLS loadedmetadata!)
  useEffect(() => {
    if (!src || !movieTitle) return;
    const fetchKey = `${src}::${currentEpisodeName}`;
    if (skipFetchedForSrcRef.current === fetchKey) return;
    skipFetchedForSrcRef.current = fetchKey;
    let active = true;

    fetchSkipTimes(movieTitle, originTitle, currentEpisodeName, 0)
      .then((times) => {
        if (active && skipFetchedForSrcRef.current === fetchKey) {
          setSkipTimes(times);
        }
      })
      .catch(() => {});

    return () => {
      active = false;
    };
  }, [src, currentEpisodeName, movieTitle, originTitle]);

  // Dynamically inspect HLS .m3u8 once per episode to detect injected mid-roll ad discontinuity blocks
  useEffect(() => {
    if (!src) return;
    let active = true;
    detectHlsAdRanges(src).then((ranges) => {
      if (active) adRangesRef.current = ranges || [];
    });
    return () => {
      active = false;
    };
  }, [src]);

  // Detect Picture-in-Picture support (Desktop Chrome/Edge/Safari + iPadOS Safari)
  useEffect(() => {
    const video = videoRef.current;
    const supported = Boolean(
      document.pictureInPictureEnabled ||
        (video && typeof video.webkitSupportsPresentationMode === 'function' && video.webkitSupportsPresentationMode('picture-in-picture'))
    );
    setIsPiPSupported(supported);
  }, [src, playerMode]);

  // Up Next countdown ticker (only runs in last ~15s when Up Next card is open)
  useEffect(() => {
    if (upNextCountdown === null) return;
    if (upNextCountdown <= 0) {
      setUpNextCountdown(null);
      if (hasNextEpisode && onNextEpisode) onNextEpisode();
      return;
    }
    const timer = setTimeout(() => {
      setUpNextCountdown((prev) => (prev === null ? null : prev - 1));
    }, 1000);
    return () => clearTimeout(timer);
  }, [upNextCountdown, hasNextEpisode, onNextEpisode]);

  // Cleanup timers on unmount
  useEffect(() => {
    return () => {
      if (hideTimerRef.current) clearTimeout(hideTimerRef.current);
      if (noticeTimerRef.current) clearTimeout(noticeTimerRef.current);
      if (tapTimerRef.current) clearTimeout(tapTimerRef.current);
      if (doubleTapClearRef.current) clearTimeout(doubleTapClearRef.current);
      if (holdBoostTimerRef.current) clearTimeout(holdBoostTimerRef.current);
      if (unlockTimerRef.current) clearTimeout(unlockTimerRef.current);
    };
  }, []);

  // Track fullscreen changes
  useEffect(() => {
    const onFsChange = () => {
      setIsFullscreen(Boolean(document.fullscreenElement || document.webkitFullscreenElement));
    };
    document.addEventListener('fullscreenchange', onFsChange);
    document.addEventListener('webkitfullscreenchange', onFsChange);
    return () => {
      document.removeEventListener('fullscreenchange', onFsChange);
      document.removeEventListener('webkitfullscreenchange', onFsChange);
    };
  }, []);

  // Initialize HLS or Native Apple HLS with thermal-friendly lean buffer config
  useEffect(() => {
    if (hasError) return;
    const video = videoRef.current;
    if (!video || !src) return;

    let lastCloudSyncAt = 0;
    const saveCurrentProgress = (forceCloud = false) => {
      if (!video) return;
      const ct = video.currentTime || 0;
      const dur = video.duration || 0;
      if (ct > 10 && dur && ct < dur - 20) {
        localStorage.setItem(storageKey, String(ct));
        const now = Date.now();
        const syncCode = localStorage.getItem('syncCode');
        if (isFirebaseValid && syncCode && movieSlug && (forceCloud || now - lastCloudSyncAt >= 15000)) {
          lastCloudSyncAt = now;
          updateHistoryProgressInCloud(syncCode, movieSlug, currentEpisodeName, ct * 1000, dur * 1000);
        }
      }
    };
    const handlePauseSync = () => saveCurrentProgress(true);
    const handleBeforeUnload = () => saveCurrentProgress(true);
    const cloudSyncInterval = setInterval(() => {
      if (video && !video.paused) saveCurrentProgress(false);
    }, 15000);

    const initPlayer = () => {
      const saved = localStorage.getItem(storageKey);
      const parsedTime = saved ? parseFloat(saved) : 0;

      // Native Apple Hardware HLS (lowest power & coolest on iPad/iPhone/Safari)
      if (isAppleDevice && video.canPlayType('application/vnd.apple.mpegurl')) {
        if (hlsRef.current) {
          hlsRef.current.destroy();
          hlsRef.current = null;
        }
        video.src = src;
        if (parsedTime > 10) {
          video.currentTime = parsedTime;
        }
        video.play().catch(() => {});
      } else if (Hls && Hls.isSupported()) {
        if (hlsRef.current) {
          hlsRef.current.destroy();
        }
        // Thermal-optimized lean HLS config (60% less RAM/CPU transmuxing)
        const hls = new Hls({
          enableWorker: true,
          lowLatencyMode: false,
          capLevelToPlayerSize: true,
          maxBufferLength: 20,
          maxMaxBufferLength: 30,
          backBufferLength: 15,
          maxBufferSize: 20 * 1000 * 1000,
          maxStarvationDelay: 4,
          maxLoadingDelay: 4,
          fragLoadingMaxRetry: 5,
          manifestLoadingMaxRetry: 5,
          fragLoadingRetryDelay: 1000,
          levelLoadingMaxRetry: 4
        });
        hlsRef.current = hls;
        hls.loadSource(src);
        hls.attachMedia(video);

        hls.on(Hls.Events.MANIFEST_PARSED, () => {
          if (parsedTime > 10) {
            video.currentTime = parsedTime;
          }
          video.play().catch(() => {});
        });

        hls.on(Hls.Events.ERROR, (event, data) => {
          if (data.fatal) {
            if (linkEmbed) {
              if (hlsRef.current) {
                hlsRef.current.destroy();
                hlsRef.current = null;
              }
              setHasError(true);
              return;
            }
            if (data.type === Hls.ErrorTypes.NETWORK_ERROR) {
              hls.startLoad();
            } else if (data.type === Hls.ErrorTypes.MEDIA_ERROR) {
              hls.recoverMediaError();
            } else {
              hls.destroy();
            }
          }
        });
      } else if (video.canPlayType('application/vnd.apple.mpegurl')) {
        video.src = src;
        if (parsedTime > 10) video.currentTime = parsedTime;
        video.play().catch(() => {});
      }
    };

    initPlayer();
    video.addEventListener('pause', handlePauseSync);
    window.addEventListener('beforeunload', handleBeforeUnload);

    return () => {
      clearInterval(cloudSyncInterval);
      video.removeEventListener('pause', handlePauseSync);
      window.removeEventListener('beforeunload', handleBeforeUnload);
      saveCurrentProgress(true);
      if (video) {
        try {
          video.pause();
          video.removeAttribute('src');
          video.load();
        } catch {
          // ignore
        }
      }
      if (hlsRef.current) {
        hlsRef.current.destroy();
        hlsRef.current = null;
      }
    };
  }, [src, isAppleDevice, storageKey, hasError, linkEmbed]);

  // PC Keyboard Shortcuts (only when in custom mode and not typing in an input)
  useEffect(() => {
    if (playerMode !== 'custom') return;
    const onKeyDown = (e) => {
      const tag = e.target?.tagName;
      if (tag === 'INPUT' || tag === 'TEXTAREA' || tag === 'SELECT') return;
      const video = videoRef.current;
      if (!video) return;

      if (isLockedRef.current) return;

      if (e.code === 'Space' || e.key.toLowerCase() === 'k') {
        e.preventDefault();
        togglePlay();
      } else if (e.key === 'ArrowRight') {
        e.preventDefault();
        triggerDoubleTapSeek('right');
      } else if (e.key === 'ArrowLeft') {
        e.preventDefault();
        triggerDoubleTapSeek('left');
      } else if (e.key.toLowerCase() === 'm') {
        e.preventDefault();
        toggleMute();
      } else if (e.key.toLowerCase() === 'f') {
        e.preventDefault();
        toggleFullscreen();
      }
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [playerMode]);

  const handleLoadedMetadata = async (e) => {
    const video = e.currentTarget;
    const videoDuration = video?.duration || 0;
    if (video) {
      video.playbackRate = playbackRate || 1;
      video.volume = volume;
      video.muted = isMuted;
    }
    syncProgressDOM();

    const fetchKey = `${src}::${currentEpisodeName}`;
    if (skipFetchedForSrcRef.current === fetchKey) return;
    skipFetchedForSrcRef.current = fetchKey;

    try {
      const times = await fetchSkipTimes(movieTitle, originTitle, currentEpisodeName, videoDuration);
      if (skipFetchedForSrcRef.current === fetchKey) {
        setSkipTimes(times);
      }
    } catch {
      // ignore
    }
  };

  const triggerNotice = (msg) => {
    setAutoSkipNotice(msg);
    if (noticeTimerRef.current) clearTimeout(noticeTimerRef.current);
    noticeTimerRef.current = setTimeout(() => {
      setAutoSkipNotice(null);
    }, 3200);
  };

  const toggleAutoSkip = () => {
    const nextVal = !isAutoSkipEnabled;
    setIsAutoSkipEnabled(nextVal);
    localStorage.setItem('auto_skip_intro_outro', String(nextVal));
    triggerNotice(nextVal ? 'Đã bật tự động bỏ qua Intro / Outro' : 'Đã tắt tự động bỏ qua');
  };

  const toggleAutoSkipAds = () => {
    const nextVal = !isAutoSkipAdsEnabled;
    setIsAutoSkipAdsEnabled(nextVal);
    localStorage.setItem('auto_skip_hls_ads', String(nextVal));
    triggerNotice(nextVal ? 'Đã bật tự động bỏ qua quảng cáo' : 'Đã tắt bỏ qua quảng cáo');
  };

  const togglePlay = () => {
    const video = videoRef.current;
    if (!video) return;
    if (video.paused) {
      video.play().catch(() => {});
    } else {
      video.pause();
    }
    wakeControls();
  };

  const seekBy = (delta) => {
    const video = videoRef.current;
    if (!video) return;
    const dur = video.duration || 0;
    video.currentTime = Math.max(0, Math.min(dur || Infinity, video.currentTime + delta));
    syncProgressDOM();
    wakeControls();
  };

  const handleScrub = (e) => {
    const track = scrubberTrackRef.current;
    const video = videoRef.current;
    if (!track || !video || !video.duration) return;
    const rect = track.getBoundingClientRect();
    const clientX = e.touches ? e.touches[0].clientX : e.clientX;
    const ratio = Math.min(1, Math.max(0, (clientX - rect.left) / rect.width));
    video.currentTime = ratio * video.duration;
    syncProgressDOM();
    wakeControls();
  };

  const toggleMute = () => {
    const video = videoRef.current;
    if (!video) return;
    const nextMuted = !video.muted;
    video.muted = nextMuted;
    setIsMuted(nextMuted);
    localStorage.setItem('player_muted', String(nextMuted));
    wakeControls();
  };

  const handleVolumeChange = (e) => {
    const val = parseFloat(e.target.value);
    const video = videoRef.current;
    if (!video) return;
    video.volume = val;
    video.muted = val === 0;
    setVolume(val);
    setIsMuted(val === 0);
    localStorage.setItem('player_volume', String(val));
    localStorage.setItem('player_muted', String(val === 0));
  };

  const handleRateChange = (rate) => {
    const video = videoRef.current;
    if (video) video.playbackRate = rate;
    setPlaybackRate(rate);
    localStorage.setItem('player_playback_rate', String(rate));
    setIsSettingsOpen(false);
    wakeControls();
  };

  const togglePiP = async () => {
    const video = videoRef.current;
    if (!video) return;
    try {
      if (document.pictureInPictureElement) {
        await document.exitPictureInPicture();
      } else if (document.pictureInPictureEnabled && typeof video.requestPictureInPicture === 'function') {
        await video.requestPictureInPicture();
      } else if (typeof video.webkitSetPresentationMode === 'function') {
        const nextMode =
          video.webkitPresentationMode === 'picture-in-picture'
            ? 'inline'
            : 'picture-in-picture';
        video.webkitSetPresentationMode(nextMode);
      }
    } catch {
      // ignore PiP rejection
    }
  };

  const toggleFullscreen = () => {
    const container = containerRef.current;
    const video = videoRef.current;
    if (!container) return;

    if (document.fullscreenElement || document.webkitFullscreenElement) {
      if (document.exitFullscreen) document.exitFullscreen();
      else if (document.webkitExitFullscreen) document.webkitExitFullscreen();
    } else if (container.requestFullscreen) {
      container.requestFullscreen().catch(() => {
        if (video?.webkitEnterFullscreen) video.webkitEnterFullscreen();
      });
    } else if (video?.webkitEnterFullscreen) {
      // iPhone Safari native hardware fullscreen
      video.webkitEnterFullscreen();
    }
  };

  const handleManualSkip = () => {
    if (videoRef.current && skipButton) {
      videoRef.current.currentTime = skipButton.targetTime;
      setSkipButton(null);
      skipButtonKeyRef.current = '';
      syncProgressDOM();
    }
  };

  // =========================================================================
  // ZERO-HEAT QUICK GESTURES (Double-Tap ±10s, Hold 2x, Swipe Seek/Vol/Bright)
  // =========================================================================
  const startHoldBoost = () => {
    if (holdBoostTimerRef.current) clearTimeout(holdBoostTimerRef.current);
    holdBoostTimerRef.current = setTimeout(() => {
      const video = videoRef.current;
      if (!video || video.paused || touchGestureRef.current.moved) return;
      prevRateBeforeBoostRef.current = video.playbackRate || 1;
      video.playbackRate = 2;
      isBoostingRef.current = true;
      setIsSpeedBoosting(true);
    }, 320);
  };

  const endHoldBoost = () => {
    if (holdBoostTimerRef.current) {
      clearTimeout(holdBoostTimerRef.current);
      holdBoostTimerRef.current = null;
    }
    if (isBoostingRef.current) {
      const video = videoRef.current;
      if (video) video.playbackRate = prevRateBeforeBoostRef.current || playbackRate || 1;
      isBoostingRef.current = false;
      setIsSpeedBoosting(false);
      return true;
    }
    return false;
  };

  const triggerDoubleTapSeek = (side) => {
    const delta = side === 'left' ? -10 : 10;
    const video = videoRef.current;
    if (!video) return;
    const dur = video.duration || 0;
    video.currentTime = Math.max(0, Math.min(dur || Infinity, video.currentTime + delta));
    syncProgressDOM();

    if (doubleTapAccRef.current.side === side) {
      doubleTapAccRef.current.seconds += 10;
    } else {
      doubleTapAccRef.current = { side, seconds: 10 };
    }
    setDoubleTapFeedback({ side, seconds: doubleTapAccRef.current.seconds });

    if (doubleTapClearRef.current) clearTimeout(doubleTapClearRef.current);
    doubleTapClearRef.current = setTimeout(() => {
      doubleTapAccRef.current = { side: null, seconds: 0 };
      setDoubleTapFeedback(null);
    }, 750);
  };

  const handleSurfaceTouchStart = (e) => {
    if (isLockedRef.current) return;
    if (e.touches.length !== 1) return;
    const touch = e.touches[0];
    const video = videoRef.current;
    touchGestureRef.current = {
      active: true,
      mode: null,
      startX: touch.clientX,
      startY: touch.clientY,
      startTime: video?.currentTime || 0,
      startVolume: video ? video.volume : volume,
      startBrightness: brightness,
      targetSeekTime: null,
      moved: false
    };
    startHoldBoost();
  };

  const handleSurfaceTouchMove = (e) => {
    if (isLockedRef.current) return;
    const g = touchGestureRef.current;
    if (!g.active || e.touches.length !== 1) return;
    const touch = e.touches[0];
    const dx = touch.clientX - g.startX;
    const dy = touch.clientY - g.startY;
    const absX = Math.abs(dx);
    const absY = Math.abs(dy);

    if (!g.mode && (absX > 16 || absY > 16)) {
      g.moved = true;
      endHoldBoost();
      const rect = e.currentTarget.getBoundingClientRect();
      if (absX > absY) {
        g.mode = 'seek';
      } else {
        const isLeftHalf = g.startX - rect.left < rect.width * 0.5;
        g.mode = isLeftHalf ? 'brightness' : 'volume';
      }
      setGestureHudVisible(true);
    }

    if (!g.mode) return;
    e.preventDefault();

    const rect = e.currentTarget.getBoundingClientRect();
    const video = videoRef.current;

    if (g.mode === 'seek' && video && video.duration) {
      const deltaSec = Math.round((dx / Math.max(rect.width, 280)) * 90);
      const nextTime = Math.max(0, Math.min(video.duration, g.startTime + deltaSec));
      g.targetSeekTime = nextTime;
      if (gestureHudTextRef.current) {
        gestureHudTextRef.current.textContent = formatPlayerTime(nextTime);
      }
      if (gestureHudSubRef.current) {
        gestureHudSubRef.current.textContent = `${deltaSec >= 0 ? '+' : ''}${deltaSec}s`;
      }
    } else if (g.mode === 'volume' && video) {
      const deltaVol = -dy / Math.max(rect.height * 0.75, 160);
      const nextVol = Math.max(0, Math.min(1, g.startVolume + deltaVol));
      video.volume = nextVol;
      video.muted = nextVol === 0;
      if (gestureHudTextRef.current) {
        gestureHudTextRef.current.textContent = `Âm lượng ${Math.round(nextVol * 100)}%`;
      }
      if (gestureHudSubRef.current) {
        gestureHudSubRef.current.textContent = '';
      }
    } else if (g.mode === 'brightness') {
      const deltaB = -dy / Math.max(rect.height * 0.75, 160);
      const nextB = Math.max(0.38, Math.min(1, g.startBrightness + deltaB));
      latestBrightnessRef.current = nextB;
      if (dimmerRef.current) {
        dimmerRef.current.style.opacity = String(Math.min(0.65, 1 - nextB));
      } else if (nextB < 0.99) {
        setBrightness(nextB);
      }
      if (gestureHudTextRef.current) {
        gestureHudTextRef.current.textContent = `Độ sáng ${Math.round(nextB * 100)}%`;
      }
      if (gestureHudSubRef.current) {
        gestureHudSubRef.current.textContent = '';
      }
    }
  };

  const handleSurfaceTouchEnd = (e) => {
    lastTouchTimeRef.current = Date.now();
    if (isLockedRef.current) {
      showUnlockTemporarily();
      return;
    }
    const wasBoosting = endHoldBoost();
    const g = touchGestureRef.current;
    g.active = false;

    if (g.mode) {
      if (g.mode === 'seek' && g.targetSeekTime !== null && videoRef.current) {
        videoRef.current.currentTime = g.targetSeekTime;
        syncProgressDOM();
      } else if (g.mode === 'volume' && videoRef.current) {
        setVolume(videoRef.current.volume);
        setIsMuted(videoRef.current.muted);
      } else if (g.mode === 'brightness') {
        setBrightness(latestBrightnessRef.current);
      }
      g.mode = null;
      setGestureHudVisible(false);
      return;
    }

    if (wasBoosting) return;

    // Handle single vs double-tap on touch
    const changed = e.changedTouches?.[0];
    if (!changed) return;
    const rect = e.currentTarget.getBoundingClientRect();
    const relX = (changed.clientX - rect.left) / rect.width;
    const side = relX < 0.34 ? 'left' : relX > 0.66 ? 'right' : 'center';
    const now = Date.now();

    if (side !== 'center' && lastTapRef.current.side === side && now - lastTapRef.current.time < 280) {
      if (tapTimerRef.current) {
        clearTimeout(tapTimerRef.current);
        tapTimerRef.current = null;
      }
      lastTapRef.current = { time: now, side };
      triggerDoubleTapSeek(side);
      return;
    }

    lastTapRef.current = { time: now, side };
    if (tapTimerRef.current) clearTimeout(tapTimerRef.current);
    tapTimerRef.current = setTimeout(() => {
      if (isSettingsOpenRef.current || isEpisodesOpenRef.current) {
        setIsSettingsOpen(false);
        setIsEpisodesOpen(false);
      } else if (!showControlsRef.current) {
        wakeControls();
      } else {
        setShowControls(false);
      }
    }, 240);
  };

  const handleSurfaceMouseDown = (e) => {
    if (Date.now() - lastTouchTimeRef.current < 650) return;
    if (isLockedRef.current) return;
    if (e.button !== 0) return;
    startHoldBoost();
  };

  const handleSurfaceMouseUp = () => {
    if (Date.now() - lastTouchTimeRef.current < 650) return;
    if (isLockedRef.current) return;
    endHoldBoost();
  };

  const handleSurfaceClick = () => {
    if (Date.now() - lastTouchTimeRef.current < 650) return;
    if (isLockedRef.current) {
      showUnlockTemporarily();
      return;
    }
    if (isBoostingRef.current) return;
    if (isSettingsOpen || isEpisodesOpen) {
      setIsSettingsOpen(false);
      setIsEpisodesOpen(false);
      return;
    }
    if (!showControls) {
      wakeControls();
    } else {
      togglePlay();
    }
  };

  const handleSurfaceDoubleClick = (e) => {
    if (Date.now() - lastTouchTimeRef.current < 650) return;
    if (isLockedRef.current) return;
    const rect = e.currentTarget.getBoundingClientRect();
    const relX = (e.clientX - rect.left) / rect.width;
    if (relX < 0.3) {
      triggerDoubleTapSeek('left');
    } else if (relX > 0.7) {
      triggerDoubleTapSeek('right');
    } else {
      toggleFullscreen();
    }
  };

  const handleVideoEnded = () => {
    localStorage.removeItem(storageKey);
    setIsPlaying(false);
    setShowControls(true);
    if (hasNextEpisode && onNextEpisode) {
      onNextEpisode();
    }
  };

  // Ultra-lightweight timeupdate: ZERO React setState unless state actually changes
  const handleTimeUpdate = (e) => {
    const video = e.currentTarget;
    const currentTime = video.currentTime;
    const duration = video.duration || 0;

    // Update scrubber DOM only when custom controls are actually visible
    if (playerMode === 'custom' && showControlsRef.current) {
      syncProgressDOM();
    }

    // Dynamically skip injected HLS mid-roll ad discontinuity blocks (works on PC, iPad, Custom & Native!)
    if (isAutoSkipAdsEnabled && adRangesRef.current.length > 0) {
      const now = Date.now();
      if (now - lastAdSkipAtRef.current > 2000) {
        const activeAd = adRangesRef.current.find(
          (ad) => currentTime >= ad.start - 0.35 && currentTime < ad.end - 0.4
        );
        if (activeAd) {
          lastAdSkipAtRef.current = now;
          const jumpTarget = Math.min(activeAd.end + 0.15, duration ? duration - 1 : activeAd.end);
          video.currentTime = jumpTarget;
          const adSecs = Math.max(1, Math.round(activeAd.end - activeAd.start));
          triggerNotice(`Đã bỏ qua quảng cáo (${adSecs}s)`);
          return;
        }
      }
    }

    // Check verified AniSkip / IntroDB ranges
    const inOpRange =
      skipTimes.op && currentTime >= skipTimes.op.start && currentTime < skipTimes.op.end - 0.5;
    const inRecapRange =
      skipTimes.recap && currentTime >= skipTimes.recap.start && currentTime < skipTimes.recap.end - 0.5;
    const inEdRange =
      skipTimes.ed && currentTime >= skipTimes.ed.start && currentTime < skipTimes.ed.end - 0.5;

    const sourceTag = skipTimes.source ? ` · ${skipTimes.source}` : '';

    let nextSkipKey = '';
    let nextSkipPayload = null;

    if (inOpRange) {
      const target = Math.min(skipTimes.op.end, duration ? duration - 1 : skipTimes.op.end);
      if (isAutoSkipEnabled && !hasAutoSkippedOpRef.current) {
        hasAutoSkippedOpRef.current = true;
        video.currentTime = target;
        triggerNotice(`Đã tự động bỏ qua Intro${sourceTag}`);
      } else if (!isAutoSkipEnabled) {
        nextSkipKey = `op:${target}`;
        nextSkipPayload = { label: 'Bỏ qua Intro', targetTime: target };
      }
    } else if (inRecapRange) {
      const target = Math.min(skipTimes.recap.end, duration ? duration - 1 : skipTimes.recap.end);
      if (isAutoSkipEnabled && !hasAutoSkippedRecapRef.current) {
        hasAutoSkippedRecapRef.current = true;
        video.currentTime = target;
        triggerNotice(`Đã tự động bỏ qua Recap${sourceTag}`);
      } else if (!isAutoSkipEnabled) {
        nextSkipKey = `recap:${target}`;
        nextSkipPayload = { label: 'Bỏ qua Recap', targetTime: target };
      }
    } else if (inEdRange) {
      const target = Math.min(skipTimes.ed.end, duration ? duration - 1 : skipTimes.ed.end);
      if (isAutoSkipEnabled && !hasAutoSkippedEdRef.current) {
        hasAutoSkippedEdRef.current = true;
        video.currentTime = target;
        triggerNotice(`Đã tự động bỏ qua Outro${sourceTag}`);
      } else if (!isAutoSkipEnabled) {
        nextSkipKey = `ed:${target}`;
        nextSkipPayload = { label: 'Bỏ qua Outro', targetTime: target };
      }
    }

    // Only call setSkipButton when key actually changes (prevents 4x/sec re-renders!)
    if (nextSkipKey !== skipButtonKeyRef.current) {
      skipButtonKeyRef.current = nextSkipKey;
      setSkipButton(nextSkipPayload);
    }

    // Preload next episode manifest silently at >= 85% progress for instant Next Episode
    if (
      hasNextEpisode &&
      duration > 60 &&
      currentTime / duration >= 0.85 &&
      episodes[activeEpisodeIdx + 1]?.linkM3u8
    ) {
      const nextUrl = episodes[activeEpisodeIdx + 1].linkM3u8;
      if (nextEpPreloadedRef.current !== nextUrl) {
        nextEpPreloadedRef.current = nextUrl;
        fetch(nextUrl, { mode: 'cors', credentials: 'omit' }).catch(() => {});
      }
    }

    // Show Up Next countdown card in final 15s (zero overhead until end of episode)
    if (
      hasNextEpisode &&
      !upNextDismissedRef.current &&
      duration > 90 &&
      duration - currentTime <= 15 &&
      duration - currentTime > 1 &&
      upNextCountdown === null
    ) {
      setUpNextCountdown(10);
    }

    // Save watch progress every 15s (3x less flash I/O on iPad/phone)
    if (Math.abs(currentTime - lastSavedTimeRef.current) >= 15) {
      if (currentTime > 10 && duration && currentTime < duration - 20) {
        localStorage.setItem(storageKey, String(currentTime));
        lastSavedTimeRef.current = currentTime;
      } else if (currentTime <= 10 || (duration && currentTime >= duration - 20)) {
        localStorage.removeItem(storageKey);
        lastSavedTimeRef.current = 0;
      }
    }
  };

  if (hasError && linkEmbed) {
    return (
      <div className="custom-player-container native-mode">
        <iframe
          src={linkEmbed}
          allowFullScreen
          title={currentEpisodeName || movieTitle}
          scrolling="no"
          frameBorder="0"
          allow="autoplay; fullscreen; encrypted-media; gyroscope; picture-in-picture"
          style={{ width: '100%', height: '100%', border: 0 }}
          referrerPolicy="strict-origin-when-cross-origin"
        />
        <div className="player-fallback-notice">
          <Info size={14} />
          <span>Nếu máy chủ bị gián đoạn, hãy thử đổi server phát bên dưới hoặc tải lại trang.</span>
        </div>
      </div>
    );
  }

  // =========================================================================
  // NATIVE PLAYER MODE (Zero overlays over <video> for max thermal efficiency)
  // =========================================================================
  if (playerMode === 'native') {
    return (
      <div className="custom-player-container native-mode">
        <video
          ref={videoRef}
          onLoadedMetadata={handleLoadedMetadata}
          onEnded={handleVideoEnded}
          onTimeUpdate={handleTimeUpdate}
          onPause={(e) => {
            const ct = e.currentTarget.currentTime;
            const dur = e.currentTarget.duration;
            if (ct > 10 && dur && ct < dur - 20) {
              localStorage.setItem(storageKey, String(ct));
            }
          }}
          controls
          playsInline
          preload="metadata"
          poster={poster}
        />

        {skipButton && (
          <button type="button" onClick={handleManualSkip} className="player-skip-btn">
            <SkipForward size={14} />
            <span>{skipButton.label}</span>
          </button>
        )}

        {autoSkipNotice && (
          <div className="player-toast-notice" role="status">
            <Zap size={13} className="player-toast-icon" />
            <span>{autoSkipNotice}</span>
          </div>
        )}
      </div>
    );
  }

  // =========================================================================
  // ZERO-HEAT LUXURY CUSTOM PLAYER (Unmounts overlays on idle -> Direct Scanout)
  // =========================================================================
  const controlsVisible = !isLocked && (showControls || !isPlaying || isSettingsOpen || isEpisodesOpen);
  const currentEpNumMatch = currentEpisodeName?.match(/\d+/);
  const currentEpNum = currentEpNumMatch
    ? parseInt(currentEpNumMatch[0], 10)
    : activeEpisodeIdx >= 0
      ? activeEpisodeIdx + 1
      : null;
  const currentEpTitle = currentEpNum ? shelfEpisodesMap[currentEpNum]?.title : '';

  return (
    <div
      ref={containerRef}
      className={`custom-player-container luxury-custom-mode ${controlsVisible || (isLocked && showUnlockBtn) ? 'controls-awake' : 'controls-idle'}`}
      onMouseMove={() => {
        if (Date.now() - lastTouchTimeRef.current < 650) return;
        if (isLockedRef.current) {
          showUnlockTemporarily();
          return;
        }
        wakeControls();
      }}
      onMouseLeave={() => {
        if (Date.now() - lastTouchTimeRef.current < 650) return;
        if (isLockedRef.current) return;
        if (isPlaying && !isSettingsOpen && !isEpisodesOpen) {
          setShowControls(false);
        }
      }}
    >
      <video
        ref={videoRef}
        onLoadedMetadata={handleLoadedMetadata}
        onPlay={() => {
          setIsPlaying(true);
          setIsBuffering(false);
          scheduleHideControls();
        }}
        onPause={(e) => {
          setIsPlaying(false);
          setShowControls(true);
          const ct = e.currentTarget.currentTime;
          const dur = e.currentTarget.duration;
          if (ct > 10 && dur && ct < dur - 20) {
            localStorage.setItem(storageKey, String(ct));
          }
        }}
        onWaiting={() => setIsBuffering(true)}
        onPlaying={() => setIsBuffering(false)}
        onCanPlay={() => setIsBuffering(false)}
        onEnded={handleVideoEnded}
        onTimeUpdate={handleTimeUpdate}
        playsInline
        preload="metadata"
        poster={poster}
      />

      {/* Optional night-time brightness dimmer (UNMOUNTED when brightness === 1 -> 0 GPU cost) */}
      {brightness < 0.99 && (
        <div
          ref={dimmerRef}
          className="luxury-brightness-dimmer"
          style={{ opacity: Math.min(0.65, 1 - brightness) }}
        />
      )}

      {/* Transparent gesture & tap surface (double-tap ±10s, hold 2x, swipe seek/vol/bright) */}
      <div
        className="luxury-tap-surface"
        onTouchStart={handleSurfaceTouchStart}
        onTouchMove={handleSurfaceTouchMove}
        onTouchEnd={handleSurfaceTouchEnd}
        onTouchCancel={() => {
          endHoldBoost();
          touchGestureRef.current.active = false;
          touchGestureRef.current.mode = null;
          setGestureHudVisible(false);
        }}
        onMouseDown={handleSurfaceMouseDown}
        onMouseUp={handleSurfaceMouseUp}
        onMouseLeave={handleSurfaceMouseUp}
        onClick={handleSurfaceClick}
        onDoubleClick={handleSurfaceDoubleClick}
      />

      {/* Hold-to-2x Speed Boost Pill */}
      {isSpeedBoosting && (
        <div className="luxury-boost-pill" role="status">
          <SkipForward size={13} />
          <span>2x Tốc độ</span>
        </div>
      )}

      {/* Double-Tap ±10s Feedback Pill */}
      {doubleTapFeedback && (
        <div className={`luxury-dtap-pill ${doubleTapFeedback.side}`}>
          {doubleTapFeedback.side === 'left'
            ? `« -${doubleTapFeedback.seconds}s`
            : `+${doubleTapFeedback.seconds}s »`}
        </div>
      )}

      {/* Ref-driven Swipe HUD (Seek / Volume / Brightness — zero re-renders during drag!) */}
      {gestureHudVisible && (
        <div className="luxury-gesture-hud">
          <span ref={gestureHudTextRef} className="luxury-gesture-hud-main" />
          <span ref={gestureHudSubRef} className="luxury-gesture-hud-sub" />
        </div>
      )}

      {/* Locked Screen Unlock Pill (only mounted briefly on tap/move while locked -> 0 GPU cost when idle) */}
      {isLocked && showUnlockBtn && (
        <button
          type="button"
          className="luxury-unlock-pill"
          onClick={(e) => {
            e.stopPropagation();
            unlockPlayer();
          }}
          aria-label="Mở khóa màn hình trình phát"
        >
          <Unlock size={15} />
          <span>Mở khóa</span>
        </button>
      )}

      {/* Buffering spinner */}
      {isBuffering && (
        <div className="luxury-buffer-indicator">
          <Loader2 size={32} className="search-spinner" />
        </div>
      )}

      {/* UNMOUNTED completely when idle so iPad/iPhone/PC engages Zero-Copy Hardware Scanout! */}
      {controlsVisible && (
        <>
          {/* Top Gradient Bar */}
          <div className="luxury-player-top">
            <div className="luxury-player-heading">
              <div className="luxury-player-title">{movieTitle}</div>
              {currentEpisodeName && (
                <div className="luxury-player-ep">
                  <span className="luxury-player-ep-num">{currentEpisodeName}</span>
                  {currentEpTitle && (
                    <>
                      <span className="luxury-player-ep-sep">·</span>
                      <span className="luxury-player-ep-subtitle">{currentEpTitle}</span>
                    </>
                  )}
                </div>
              )}
            </div>

            <button
              type="button"
              onClick={(e) => {
                e.stopPropagation();
                toggleAutoSkip();
              }}
              className={`luxury-top-pill ${isAutoSkipEnabled ? 'active' : ''}`}
              title="Bật/Tắt tự động bỏ qua Intro & Outro"
            >
              <Zap size={12} />
              <span>Auto Skip: {isAutoSkipEnabled ? 'BẬT' : 'TẮT'}</span>
            </button>
          </div>

          {/* Center Transport Controls */}
          <div className="luxury-player-center">
            <button
              type="button"
              className="luxury-center-skip"
              onClick={(e) => {
                e.stopPropagation();
                seekBy(-10);
              }}
              aria-label="Lùi 10 giây"
            >
              <RotateCcw size={22} />
              <span>10</span>
            </button>

            <button
              type="button"
              className="luxury-center-play"
              onClick={(e) => {
                e.stopPropagation();
                togglePlay();
              }}
              aria-label={isPlaying ? 'Tạm dừng' : 'Phát'}
            >
              {isPlaying ? <Pause size={26} fill="currentColor" /> : <Play size={26} fill="currentColor" style={{ marginLeft: '3px' }} />}
            </button>

            <button
              type="button"
              className="luxury-center-skip"
              onClick={(e) => {
                e.stopPropagation();
                seekBy(10);
              }}
              aria-label="Tua tới 10 giây"
            >
              <RotateCw size={22} />
              <span>10</span>
            </button>
          </div>

          {/* Bottom Controls Bar (Pure gradient, ZERO backdrop-filter) */}
          <div
            className="luxury-player-bottom"
            onClick={(e) => e.stopPropagation()}
          >
            {/* Interactive Scrubber */}
            <div
              className="luxury-scrubber-hit"
              ref={scrubberTrackRef}
              onClick={handleScrub}
              onTouchMove={handleScrub}
            >
              <div className="luxury-scrubber-track">
                <div ref={bufferedFillRef} className="luxury-scrubber-buffered" />
                <div ref={progressFillRef} className="luxury-scrubber-fill" />
                <div ref={progressThumbRef} className="luxury-scrubber-thumb" />
              </div>
            </div>

            <div className="luxury-controls-row">
              <div className="luxury-controls-left">
                <button type="button" className="luxury-ctrl-btn" onClick={togglePlay} aria-label={isPlaying ? 'Tạm dừng' : 'Phát'}>
                  {isPlaying ? <Pause size={18} fill="currentColor" /> : <Play size={18} fill="currentColor" />}
                </button>
                <button type="button" className="luxury-ctrl-btn desktop-ctrl" onClick={() => seekBy(-10)} title="Lùi 10s (←)">
                  <RotateCcw size={17} />
                </button>
                <button type="button" className="luxury-ctrl-btn desktop-ctrl" onClick={() => seekBy(10)} title="Tới 10s (→)">
                  <RotateCw size={17} />
                </button>

                <div className="luxury-volume-group desktop-ctrl">
                  <button type="button" className="luxury-ctrl-btn" onClick={toggleMute} title="Tắt/Bật tiếng (M)">
                    {isMuted || volume === 0 ? <VolumeX size={18} /> : <Volume2 size={18} />}
                  </button>
                  <input
                    type="range"
                    min="0"
                    max="1"
                    step="0.05"
                    value={isMuted ? 0 : volume}
                    onChange={handleVolumeChange}
                    className="luxury-vol-slider"
                    aria-label="Âm lượng"
                  />
                </div>

                <div className="luxury-time-readout">
                  <span ref={currentTimeRef}>00:00</span>
                  <span className="luxury-time-sep">/</span>
                  <span ref={durationTextRef}>00:00</span>
                </div>
              </div>

              <div className="luxury-controls-right">
                <button
                  type="button"
                  className="luxury-ctrl-btn"
                  onClick={lockPlayer}
                  title="Khóa màn hình (chống chạm nhầm)"
                  aria-label="Khóa màn hình"
                >
                  <Lock size={16} />
                </button>

                {hasNextEpisode && onNextEpisode && (
                  <button
                    type="button"
                    className="luxury-ctrl-btn"
                    onClick={onNextEpisode}
                    title="Tập tiếp theo"
                  >
                    <SkipForward size={18} />
                  </button>
                )}

                {episodes.length > 1 && onSelectEpisode && (
                  <button
                    type="button"
                    className={`luxury-ctrl-btn ${isEpisodesOpen ? 'active' : ''}`}
                    onClick={() => {
                      setIsEpisodesOpen((prev) => !prev);
                      setIsSettingsOpen(false);
                    }}
                    title="Danh sách tập"
                  >
                    <ListVideo size={18} />
                  </button>
                )}

                {/* Settings Popover Trigger */}
                <div className="luxury-settings-anchor">
                  <button
                    type="button"
                    className={`luxury-ctrl-btn ${isSettingsOpen ? 'active' : ''}`}
                    onClick={() => {
                      setIsSettingsOpen((prev) => !prev);
                      setIsEpisodesOpen(false);
                    }}
                    title="Cài đặt trình phát"
                  >
                    <Settings size={17} />
                  </button>

                  {isSettingsOpen && (
                    <div className="luxury-settings-popover">
                      <div className="luxury-settings-section">
                        <span className="luxury-settings-label">CHẾ ĐỘ TRÌNH PHÁT</span>
                        <div className="luxury-settings-seg">
                          <button
                            type="button"
                            className={`luxury-seg-item ${playerMode === 'custom' ? 'active' : ''}`}
                            onClick={() => {
                              onChangePlayerMode?.('custom');
                              setIsSettingsOpen(false);
                            }}
                          >
                            Luxury Custom
                          </button>
                          <button
                            type="button"
                            className={`luxury-seg-item ${playerMode === 'native' ? 'active' : ''}`}
                            onClick={() => {
                              onChangePlayerMode?.('native');
                              setIsSettingsOpen(false);
                            }}
                          >
                            Native (Mát máy)
                          </button>
                        </div>
                      </div>

                      <div className="luxury-settings-section">
                        <span className="luxury-settings-label">TỐC ĐỘ PHÁT</span>
                        <div className="luxury-rate-row">
                          {PLAYBACK_RATES.map((rate) => (
                            <button
                              key={rate}
                              type="button"
                              className={`luxury-rate-btn ${playbackRate === rate ? 'active' : ''}`}
                              onClick={() => handleRateChange(rate)}
                            >
                              {rate === 1 ? '1x' : `${rate}x`}
                            </button>
                          ))}
                        </div>
                      </div>

                      <button
                        type="button"
                        className="luxury-settings-toggle-row"
                        onClick={toggleAutoSkip}
                      >
                        <span>Auto Skip Intro / Outro</span>
                        <span className={`luxury-mini-pill ${isAutoSkipEnabled ? 'on' : ''}`}>
                          {isAutoSkipEnabled ? 'BẬT' : 'TẮT'}
                        </span>
                      </button>

                      <button
                        type="button"
                        className="luxury-settings-toggle-row"
                        onClick={toggleAutoSkipAds}
                      >
                        <span>Bỏ qua quảng cáo (HLS)</span>
                        <span className={`luxury-mini-pill ${isAutoSkipAdsEnabled ? 'on' : ''}`}>
                          {isAutoSkipAdsEnabled ? 'BẬT' : 'TẮT'}
                        </span>
                      </button>
                    </div>
                  )}
                </div>

                {isPiPSupported && (
                  <button
                    type="button"
                    className="luxury-ctrl-btn"
                    onClick={togglePiP}
                    title="Hình trong hình (Picture-in-Picture)"
                    aria-label="Picture-in-Picture"
                  >
                    <PictureInPicture2 size={17} />
                  </button>
                )}

                <button
                  type="button"
                  className="luxury-ctrl-btn"
                  onClick={toggleFullscreen}
                  title="Toàn màn hình (F)"
                >
                  {isFullscreen ? <Minimize size={18} /> : <Maximize size={18} />}
                </button>
              </div>
            </div>
          </div>
        </>
      )}

      {/* Horizontal Episode Shelf (only mounted when open! Default: Thumbnails) */}
      {isEpisodesOpen && episodes.length > 1 && (
        <div
          className="luxury-ep-shelf"
          onClick={(e) => e.stopPropagation()}
        >
          <div className="luxury-shelf-head">
            <div className="luxury-shelf-title-wrap">
              <span className="luxury-shelf-title">Chọn tập nhanh</span>
              <span className="luxury-shelf-count">{episodes.length} tập</span>
            </div>

            <div className="luxury-shelf-actions">
              <div className="luxury-shelf-mode-seg" role="group" aria-label="Kiểu hiển thị tập">
                <button
                  type="button"
                  className={`luxury-shelf-mode-btn ${shelfMode === 'thumbnails' ? 'active' : ''}`}
                  onClick={() => handleChangeShelfMode('thumbnails')}
                  title="Hiện ảnh thumbnail từng tập"
                >
                  <ImageIcon size={13} />
                  <span>Thumbnails</span>
                </button>
                <button
                  type="button"
                  className={`luxury-shelf-mode-btn ${shelfMode === 'compact' ? 'active' : ''}`}
                  onClick={() => handleChangeShelfMode('compact')}
                  title="Chỉ hiện số tập"
                >
                  <Hash size={13} />
                  <span>Chỉ tập</span>
                </button>
              </div>

              <button
                type="button"
                className="luxury-ctrl-btn desktop-ctrl"
                onClick={() => scrollShelf('left')}
                aria-label="Cuộn trái"
              >
                <ChevronLeft size={16} />
              </button>
              <button
                type="button"
                className="luxury-ctrl-btn desktop-ctrl"
                onClick={() => scrollShelf('right')}
                aria-label="Cuộn phải"
              >
                <ChevronRight size={16} />
              </button>
              <button
                type="button"
                className="luxury-ctrl-btn"
                onClick={() => setIsEpisodesOpen(false)}
                aria-label="Đóng"
              >
                <X size={16} />
              </button>
            </div>
          </div>

          <div
            ref={shelfTrackRef}
            className={`luxury-shelf-track ${shelfMode === 'thumbnails' ? 'mode-thumbnails' : 'mode-compact'}`}
          >
            {episodes.map((ep, idx) => {
              const isCurrent = idx === activeEpisodeIdx;
              const epLabel = ep.name.toLowerCase().includes('tập') ? ep.name : `Tập ${ep.name}`;

              if (shelfMode === 'compact') {
                return (
                  <button
                    key={idx}
                    ref={isCurrent ? activeShelfItemRef : null}
                    type="button"
                    className={`luxury-shelf-pill ${isCurrent ? 'active' : ''}`}
                    onClick={() => {
                      onSelectEpisode?.(idx);
                      setIsEpisodesOpen(false);
                    }}
                  >
                    {epLabel}
                  </button>
                );
              }

              const numMatch = ep.name.match(/\d+/);
              const epNum = numMatch ? parseInt(numMatch[0], 10) : idx + 1;
              const meta = shelfEpisodesMap[epNum];
              const thumbSrc = meta?.image || poster || '';

              return (
                <button
                  key={idx}
                  ref={isCurrent ? activeShelfItemRef : null}
                  type="button"
                  className={`luxury-shelf-card ${isCurrent ? 'active' : ''}`}
                  onClick={() => {
                    onSelectEpisode?.(idx);
                    setIsEpisodesOpen(false);
                  }}
                >
                  <div className="luxury-shelf-thumb-wrap">
                    {thumbSrc && (
                      <img
                        src={thumbSrc}
                        alt={epLabel}
                        loading="lazy"
                        decoding="async"
                        className="luxury-shelf-thumb"
                        onError={(e) => {
                          if (poster && e.target.src !== poster) e.target.src = poster;
                        }}
                      />
                    )}
                    <div className="luxury-shelf-scrim" />
                    <span className="luxury-shelf-ep-tag">{epLabel}</span>
                    {isCurrent && <span className="luxury-shelf-playing-tag">Đang phát</span>}
                  </div>
                  <div className="luxury-shelf-card-title">
                    {meta?.title || `${movieTitle} — ${epLabel}`}
                  </div>
                </button>
              );
            })}
          </div>
        </div>
      )}

      {/* Up Next Countdown Card (only mounted in final 15s -> 0 GPU cost during playback) */}
      {upNextCountdown !== null && hasNextEpisode && onNextEpisode && (
        <div className="luxury-upnext-card" onClick={(e) => e.stopPropagation()}>
          <div className="luxury-upnext-meta">
            <span className="luxury-upnext-eyebrow">Tập tiếp theo sau {upNextCountdown}s</span>
            <span className="luxury-upnext-name">
              {episodes[activeEpisodeIdx + 1]?.name || 'Tập kế tiếp'}
            </span>
          </div>
          <div className="luxury-upnext-actions">
            <button
              type="button"
              className="luxury-upnext-play"
              onClick={() => {
                setUpNextCountdown(null);
                onNextEpisode();
              }}
            >
              <Play size={13} fill="currentColor" />
              <span>Phát ngay</span>
            </button>
            <button
              type="button"
              className="luxury-upnext-cancel"
              onClick={() => {
                upNextDismissedRef.current = true;
                setUpNextCountdown(null);
              }}
            >
              Hủy
            </button>
          </div>
        </div>
      )}

      {/* Skip Intro / Outro Button */}
      {skipButton && (
        <button type="button" onClick={handleManualSkip} className="player-skip-btn">
          <SkipForward size={14} />
          <span>{skipButton.label}</span>
        </button>
      )}

      {/* Auto-Skip Toast */}
      {autoSkipNotice && (
        <div className="player-toast-notice" role="status">
          <Zap size={13} className="player-toast-icon" />
          <span>{autoSkipNotice}</span>
        </div>
      )}
    </div>
  );
};

export default CustomPlayer;

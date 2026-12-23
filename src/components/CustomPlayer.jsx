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
  Hash
} from 'lucide-react';
import { fetchSkipTimes, fetchShowEpisodesMap } from '../services/api';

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
  const [isMuted, setIsMuted] = useState(false);
  const [volume, setVolume] = useState(1);
  const [playbackRate, setPlaybackRate] = useState(1);
  const [isFullscreen, setIsFullscreen] = useState(false);
  const [isSettingsOpen, setIsSettingsOpen] = useState(false);
  const [isEpisodesOpen, setIsEpisodesOpen] = useState(false);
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

  // Load cached TVMaze thumbnails only when shelf is opened in thumbnails mode
  useEffect(() => {
    if (!isEpisodesOpen || shelfMode !== 'thumbnails' || !movieTitle) return;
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
  }, [isEpisodesOpen, shelfMode, movieTitle, originTitle, movieYear, isAnime]);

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

  const showControlsRef = useRef(showControls);
  const isPlayingRef = useRef(isPlaying);
  const isSettingsOpenRef = useRef(isSettingsOpen);
  const isEpisodesOpenRef = useRef(isEpisodesOpen);
  const skipButtonKeyRef = useRef('');
  const hasAutoSkippedOpRef = useRef(false);
  const hasAutoSkippedRecapRef = useRef(false);
  const hasAutoSkippedEdRef = useRef(false);
  const skipFetchedForSrcRef = useRef('');
  const noticeTimerRef = useRef(null);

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
    }, 2600);
  }, []);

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
    setIsSettingsOpen(false);
    setIsEpisodesOpen(false);
  }, [src, currentEpisodeName, movieTitle, originTitle]);

  // Cleanup timers on unmount
  useEffect(() => {
    return () => {
      if (hideTimerRef.current) clearTimeout(hideTimerRef.current);
      if (noticeTimerRef.current) clearTimeout(noticeTimerRef.current);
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

    const saveCurrentProgress = () => {
      if (!video) return;
      const ct = video.currentTime || 0;
      const dur = video.duration || 0;
      if (ct > 10 && dur && ct < dur - 20) {
        localStorage.setItem(storageKey, String(ct));
      }
    };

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
    window.addEventListener('beforeunload', saveCurrentProgress);

    return () => {
      window.removeEventListener('beforeunload', saveCurrentProgress);
      saveCurrentProgress();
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

      if (e.code === 'Space' || e.key.toLowerCase() === 'k') {
        e.preventDefault();
        togglePlay();
      } else if (e.key === 'ArrowRight') {
        e.preventDefault();
        seekBy(10);
      } else if (e.key === 'ArrowLeft') {
        e.preventDefault();
        seekBy(-10);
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
    const videoDuration = e.currentTarget?.duration || 0;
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
  };

  const handleRateChange = (rate) => {
    const video = videoRef.current;
    if (video) video.playbackRate = rate;
    setPlaybackRate(rate);
    setIsSettingsOpen(false);
    wakeControls();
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
  const controlsVisible = showControls || !isPlaying || isSettingsOpen || isEpisodesOpen;

  return (
    <div
      ref={containerRef}
      className={`custom-player-container luxury-custom-mode ${controlsVisible ? 'controls-awake' : 'controls-idle'}`}
      onMouseMove={wakeControls}
      onMouseLeave={() => {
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

      {/* Transparent tap target to wake controls or play/pause */}
      <div
        className="luxury-tap-surface"
        onClick={() => {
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
        }}
        onDoubleClick={toggleFullscreen}
      />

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
                <div className="luxury-player-ep">{currentEpisodeName}</div>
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
                    </div>
                  )}
                </div>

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

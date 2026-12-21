import React, { useState, useEffect, useRef } from 'react';
import Hls from 'hls.js';
import { Zap, SkipForward, Info } from 'lucide-react';
import { fetchSkipTimes } from '../services/api';

const CustomPlayer = ({
  src,
  linkEmbed,
  poster,
  hasNextEpisode,
  onNextEpisode,
  movieTitle,
  originTitle,
  currentEpisodeName
}) => {
  const videoRef = useRef(null);
  const hlsRef = useRef(null);
  const lastSavedTimeRef = useRef(0);
  const retryCountRef = useRef(0);
  const [hasError, setHasError] = useState(false);

  // Skip Intro / Recap / Outro states
  const [skipTimes, setSkipTimes] = useState({ op: null, recap: null, ed: null, source: null });
  const [skipButton, setSkipButton] = useState(null); // { label: string, targetTime: number }
  const [autoSkipNotice, setAutoSkipNotice] = useState(null);
  const [isAutoSkipEnabled, setIsAutoSkipEnabled] = useState(() => {
    return localStorage.getItem('auto_skip_intro_outro') !== 'false';
  });
  const hasAutoSkippedOpRef = useRef(false);
  const hasAutoSkippedRecapRef = useRef(false);
  const hasAutoSkippedEdRef = useRef(false);
  const skipFetchedForSrcRef = useRef('');

  const isAppleDevice = /iPad|iPhone|iPod|Macintosh/i.test(navigator.userAgent) || 
    (navigator.maxTouchPoints > 1 && /Mac/i.test(navigator.platform));

  const storageKey = movieTitle && currentEpisodeName 
    ? `watch-progress:${movieTitle}:${currentEpisodeName}` 
    : `watch-progress:${src?.split('?')[0]}`;

  useEffect(() => {
    setHasError(false);
    retryCountRef.current = 0;
    setSkipButton(null);
    setAutoSkipNotice(null);
    setSkipTimes({ op: null, recap: null, ed: null, source: null });
    hasAutoSkippedOpRef.current = false;
    hasAutoSkippedRecapRef.current = false;
    hasAutoSkippedEdRef.current = false;
    skipFetchedForSrcRef.current = '';
  }, [src, currentEpisodeName, movieTitle, originTitle]);

  const handleLoadedMetadata = async (e) => {
    const videoDuration = e.currentTarget?.duration || 0;
    const fetchKey = `${src}::${currentEpisodeName}`;
    if (skipFetchedForSrcRef.current === fetchKey) return;
    skipFetchedForSrcRef.current = fetchKey;

    try {
      const times = await fetchSkipTimes(movieTitle, originTitle, currentEpisodeName, videoDuration);
      if (skipFetchedForSrcRef.current === fetchKey) {
        setSkipTimes(times);
        if (times.source) {
          console.log(`[Skip Timeline Loaded · ${times.source}]`, times);
        }
      }
    } catch (err) {
      console.warn('Failed to load skip times:', err);
    }
  };

  useEffect(() => {
    if (hasError) return;
    const video = videoRef.current;
    if (!video || !src) return;

    const initPlayer = () => {
      const saved = localStorage.getItem(storageKey);
      const parsedTime = saved ? parseFloat(saved) : 0;

      // Prioritize Native iOS/Safari/Apple HLS playback
      if (isAppleDevice && video.canPlayType('application/vnd.apple.mpegurl')) {
        if (hlsRef.current) {
          hlsRef.current.destroy();
          hlsRef.current = null;
        }
        video.src = src;
        if (parsedTime > 10) {
          video.currentTime = parsedTime;
        }
        video.play().catch(err => console.log("Autoplay blocked:", err));
      } else if (Hls && Hls.isSupported()) {
        if (hlsRef.current) {
          hlsRef.current.destroy();
        }
        const hls = new Hls({
          enableWorker: true,
          lowLatencyMode: false,
          maxBufferLength: 60,
          maxMaxBufferLength: 120,
          maxBufferSize: 60 * 1000 * 1000,
          maxStarvationDelay: 4,
          maxLoadingDelay: 4,
          highBufferWatchdogPeriod: 2,
          fragLoadingMaxRetry: 6,
          manifestLoadingMaxRetry: 6,
          fragLoadingRetryDelay: 1000,
          fragLoadingMaxRetryTimeout: 64000,
          levelLoadingMaxRetry: 4,
        });
        hlsRef.current = hls;
        hls.loadSource(src);
        hls.attachMedia(video);
        
        hls.on(Hls.Events.MANIFEST_PARSED, () => {
          if (parsedTime > 10) {
            video.currentTime = parsedTime;
          }
          video.play().catch(err => console.log("Autoplay blocked:", err));
        });

        hls.on(Hls.Events.ERROR, (event, data) => {
          if (data.fatal) {
            console.warn("HLS fatal error:", data.type, data.details);
            if (linkEmbed) {
              console.warn("M3U8 network/CORS error, switching immediately to embed player iframe...");
              if (hlsRef.current) {
                hlsRef.current.destroy();
                hlsRef.current = null;
              }
              setHasError(true);
              return;
            }
            switch (data.type) {
              case Hls.ErrorTypes.NETWORK_ERROR:
                console.log("Fatal network error, attempting recovery...");
                hls.startLoad();
                break;
              case Hls.ErrorTypes.MEDIA_ERROR:
                console.log("Fatal media error, attempting recovery...");
                hls.recoverMediaError();
                break;
              default:
                console.log("Fatal player error, rebuilding Hls instance...");
                const savedTime = video.currentTime;
                hls.destroy();
                initPlayer();
                hlsRef.current?.once(Hls.Events.MANIFEST_PARSED, () => {
                  if (videoRef.current) {
                    videoRef.current.currentTime = savedTime;
                    videoRef.current.play().catch(err => console.log("Play failed after crash recovery:", err));
                  }
                });
                break;
            }
          } else {
            if (data.details === Hls.ErrorDetails.BUFFER_STALLED_ERROR) {
              console.warn("HLS buffer stalled. System watchdog will attempt recovery.");
            }
          }
        });
      } else if (video.canPlayType('application/vnd.apple.mpegurl')) {
        if (hlsRef.current) {
          hlsRef.current.destroy();
          hlsRef.current = null;
        }
        video.src = src;
        if (parsedTime > 10) {
          video.currentTime = parsedTime;
        }
        video.play().catch(err => console.log("Autoplay blocked:", err));
      }
    };

    initPlayer();

    return () => {
      if (video) {
        try {
          video.pause();
          video.src = "";
          video.load();
        } catch (e) {
          console.warn("Video cleanup failed:", e);
        }
      }
      if (hlsRef.current) {
        hlsRef.current.destroy();
        hlsRef.current = null;
      }
    };
  }, [src, isAppleDevice, storageKey, hasError, linkEmbed]);

  // Handle Autoplay Next Episode when video finishes
  const handleVideoEnded = () => {
    localStorage.removeItem(storageKey);
    if (hasNextEpisode && onNextEpisode) {
      onNextEpisode();
    }
  };

  const triggerNotice = (msg) => {
    setAutoSkipNotice(msg);
    setTimeout(() => {
      setAutoSkipNotice(null);
    }, 3500);
  };

  const toggleAutoSkip = () => {
    const nextVal = !isAutoSkipEnabled;
    setIsAutoSkipEnabled(nextVal);
    localStorage.setItem('auto_skip_intro_outro', String(nextVal));
    triggerNotice(nextVal ? 'Đã bật tự động bỏ qua Intro / Outro' : 'Đã tắt tự động bỏ qua');
  };

  const handleManualSkip = () => {
    if (videoRef.current && skipButton) {
      videoRef.current.currentTime = skipButton.targetTime;
      setSkipButton(null);
    }
  };

  const handleTimeUpdate = (e) => {
    const video = e.currentTarget;
    const currentTime = video.currentTime;
    const duration = video.duration || 0;

    // Only skip using verified AniSkip / IntroDB timestamps (no blind guessing)
    const inOpRange =
      skipTimes.op && currentTime >= skipTimes.op.start && currentTime < skipTimes.op.end - 0.5;
    const inRecapRange =
      skipTimes.recap && currentTime >= skipTimes.recap.start && currentTime < skipTimes.recap.end - 0.5;
    const inEdRange =
      skipTimes.ed && currentTime >= skipTimes.ed.start && currentTime < skipTimes.ed.end - 0.5;

    const sourceTag = skipTimes.source ? ` · ${skipTimes.source}` : '';

    if (inOpRange) {
      const target = Math.min(skipTimes.op.end, duration ? duration - 1 : skipTimes.op.end);
      if (isAutoSkipEnabled && !hasAutoSkippedOpRef.current) {
        hasAutoSkippedOpRef.current = true;
        video.currentTime = target;
        triggerNotice(`Đã tự động bỏ qua Intro${sourceTag}`);
        setSkipButton(null);
      } else if (!isAutoSkipEnabled) {
        setSkipButton({ label: 'Bỏ qua Intro', targetTime: target });
      }
    } else if (inRecapRange) {
      const target = Math.min(skipTimes.recap.end, duration ? duration - 1 : skipTimes.recap.end);
      if (isAutoSkipEnabled && !hasAutoSkippedRecapRef.current) {
        hasAutoSkippedRecapRef.current = true;
        video.currentTime = target;
        triggerNotice(`Đã tự động bỏ qua Recap${sourceTag}`);
        setSkipButton(null);
      } else if (!isAutoSkipEnabled) {
        setSkipButton({ label: 'Bỏ qua Recap', targetTime: target });
      }
    } else if (inEdRange) {
      const target = Math.min(skipTimes.ed.end, duration ? duration - 1 : skipTimes.ed.end);
      if (isAutoSkipEnabled && !hasAutoSkippedEdRef.current) {
        hasAutoSkippedEdRef.current = true;
        video.currentTime = target;
        triggerNotice(`Đã tự động bỏ qua Outro${sourceTag}`);
        setSkipButton(null);
      } else if (!isAutoSkipEnabled) {
        setSkipButton({ label: 'Bỏ qua Outro', targetTime: target });
      }
    } else {
      setSkipButton(null);
    }

    // Save progress if it has changed by at least 5 seconds
    if (Math.abs(currentTime - lastSavedTimeRef.current) >= 5) {
      if (currentTime > 10 && duration && currentTime < duration - 20) {
        localStorage.setItem(storageKey, String(currentTime));
        lastSavedTimeRef.current = currentTime;
      } else if (currentTime <= 10 || (duration && currentTime >= duration - 20)) {
        // Clear close to start or near the end
        localStorage.removeItem(storageKey);
        lastSavedTimeRef.current = 0;
      }
    }
  };

  if (hasError && linkEmbed) {
    return (
      <div className="custom-player-container native-mode" style={{ width: '100%', height: '100%', background: '#000', position: 'relative' }}>
        <iframe
          src={linkEmbed}
          allowFullScreen
          title={currentEpisodeName || movieTitle}
          scrolling="no"
          frameBorder="0"
          allow="autoplay; encrypted-media; gyroscope; picture-in-picture"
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

  return (
    <div 
      className="custom-player-container native-mode" 
      style={{ width: '100%', height: '100%', background: '#000', position: 'relative', overflow: 'hidden' }}
    >
      <video
        ref={videoRef}
        onLoadedMetadata={handleLoadedMetadata}
        onEnded={handleVideoEnded}
        onTimeUpdate={handleTimeUpdate}
        controls
        playsInline
        poster={poster}
        style={{ width: '100%', height: '100%', objectFit: 'contain', display: 'block' }}
      />

      {/* Auto-Skip Toggle Switch in Player Top Right */}
      <button
        type="button"
        onClick={toggleAutoSkip}
        title="Bật/Tắt tự động bỏ qua đoạn mở đầu và kết thúc phim"
        className={`player-autoskip-btn ${isAutoSkipEnabled ? 'active' : ''}`}
      >
        <Zap size={13} />
        <span>Auto Skip</span>
        <span className="player-autoskip-state">{isAutoSkipEnabled ? 'BẬT' : 'TẮT'}</span>
      </button>

      {/* Skip Button Floating Overlay (Bottom Right) */}
      {skipButton && (
        <button
          type="button"
          onClick={handleManualSkip}
          className="player-skip-btn"
        >
          <SkipForward size={14} />
          <span>{skipButton.label}</span>
        </button>
      )}

      {/* Auto-Skip Toast Notification (Bottom Center) */}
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

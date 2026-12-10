import React, { useState, useEffect, useRef } from 'react';
import Hls from 'hls.js';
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

  // Skip Intro / Outro states
  const [skipTimes, setSkipTimes] = useState({ op: null, ed: null });
  const [skipButton, setSkipButton] = useState(null); // { label: string, targetTime: number }
  const [autoSkipNotice, setAutoSkipNotice] = useState(null);
  const [isAutoSkipEnabled, setIsAutoSkipEnabled] = useState(() => {
    return localStorage.getItem('auto_skip_intro_outro') !== 'false';
  });
  const hasAutoSkippedOpRef = useRef(false);
  const hasAutoSkippedEdRef = useRef(false);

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
    hasAutoSkippedOpRef.current = false;
    hasAutoSkippedEdRef.current = false;

    // Fetch Intro / Outro times from AniSkip / IntroDB
    let active = true;
    const loadSkips = async () => {
      try {
        const times = await fetchSkipTimes(movieTitle, originTitle, currentEpisodeName);
        if (active) {
          setSkipTimes(times);
          console.log("[Intro/Outro Skip API Loaded]", times);
        }
      } catch (err) {
        console.warn("Failed to load skip times:", err);
      }
    };
    loadSkips();

    return () => {
      active = false;
    };
  }, [src, currentEpisodeName, movieTitle, originTitle]);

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
    triggerNotice(nextVal ? "⚡ Đã BẬT tự động bỏ qua Intro/Outro" : "Đã TẮT tự động bỏ qua");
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

    // 1. Check OP / Intro Range
    let inOpRange = false;
    let targetOpEnd = -1;
    if (skipTimes.op) {
      if (currentTime >= skipTimes.op.start && currentTime < skipTimes.op.end) {
        inOpRange = true;
        targetOpEnd = skipTimes.op.end;
      }
    } else if (duration > 600) { // Smart fallback: 60s - 150s for standard anime/tv intro
      if (currentTime >= 60 && currentTime < 150) {
        inOpRange = true;
        targetOpEnd = 150;
      }
    }

    // 2. Check ED / Outro Range
    let inEdRange = false;
    let targetEdEnd = -1;
    if (skipTimes.ed) {
      if (currentTime >= skipTimes.ed.start && currentTime < skipTimes.ed.end) {
        inEdRange = true;
        targetEdEnd = skipTimes.ed.end;
      }
    } else if (duration > 600) { // Smart fallback: last 90s for ending
      const outroThreshold = duration - 90;
      if (currentTime >= outroThreshold && currentTime < duration - 5) {
        inEdRange = true;
        targetEdEnd = duration - 3;
      }
    }

    // Handle Skip Action
    if (inOpRange) {
      if (isAutoSkipEnabled && !hasAutoSkippedOpRef.current) {
        hasAutoSkippedOpRef.current = true;
        video.currentTime = targetOpEnd + 0.5;
        triggerNotice("⚡ Đã tự động bỏ qua Intro");
        setSkipButton(null);
      } else if (!isAutoSkipEnabled) {
        setSkipButton({ label: "⏭ Bỏ qua Intro", targetTime: targetOpEnd + 0.5 });
      }
    } else if (inEdRange) {
      if (isAutoSkipEnabled && !hasAutoSkippedEdRef.current) {
        hasAutoSkippedEdRef.current = true;
        video.currentTime = targetEdEnd;
        triggerNotice("⚡ Đã tự động bỏ qua Outro / Ending");
        setSkipButton(null);
      } else if (!isAutoSkipEnabled) {
        setSkipButton({ label: "⏭ Bỏ qua Outro", targetTime: targetEdEnd });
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
        <div style={{
          position: 'absolute',
          bottom: '12px',
          right: '12px',
          background: 'rgba(0,0,0,0.85)',
          backdropFilter: 'blur(8px)',
          border: '1px solid rgba(255,255,255,0.15)',
          padding: '8px 14px',
          borderRadius: '8px',
          color: '#fff',
          fontSize: '12px',
          display: 'flex',
          alignItems: 'center',
          gap: '8px',
          zIndex: 10
        }}>
          <span>💡 Nếu máy chủ bị gián đoạn, hãy đổi sang nguồn <b>KKPhim / VSMOV / Nguồn C</b> (icon 🗄️ góc trên phải)</span>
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
        onEnded={handleVideoEnded}
        onTimeUpdate={handleTimeUpdate}
        controls
        playsInline
        poster={poster}
        style={{ width: '100%', height: '100%', objectFit: 'contain', display: 'block' }}
      />

      {/* Auto-Skip Toggle Switch in Player Top Right */}
      <button
        onClick={toggleAutoSkip}
        title="Bật/Tắt tự động bỏ qua đoạn mở đầu và kết thúc phim"
        style={{
          position: 'absolute',
          top: '16px',
          right: '16px',
          background: isAutoSkipEnabled ? 'rgba(0, 240, 118, 0.18)' : 'rgba(15, 23, 42, 0.75)',
          backdropFilter: 'blur(12px)',
          border: isAutoSkipEnabled ? '1px solid #00f076' : '1px solid rgba(255, 255, 255, 0.2)',
          color: isAutoSkipEnabled ? '#00f076' : '#94a3b8',
          borderRadius: '20px',
          padding: '6px 14px',
          fontSize: '12px',
          fontWeight: '700',
          cursor: 'pointer',
          display: 'flex',
          alignItems: 'center',
          gap: '6px',
          zIndex: 20,
          transition: 'all 0.25s ease'
        }}
      >
        <span>⚡ Auto Skip: {isAutoSkipEnabled ? 'BẬT' : 'TẮT'}</span>
      </button>

      {/* Skip Button Floating Overlay (Bottom Right) */}
      {skipButton && (
        <button
          onClick={handleManualSkip}
          style={{
            position: 'absolute',
            bottom: '72px',
            right: '24px',
            background: 'linear-gradient(135deg, #00f076 0%, #00c853 100%)',
            border: 'none',
            color: '#060a12',
            borderRadius: '24px',
            padding: '10px 22px',
            fontSize: '14px',
            fontWeight: '800',
            cursor: 'pointer',
            boxShadow: '0 8px 24px rgba(0, 240, 118, 0.35)',
            zIndex: 20,
            display: 'flex',
            alignItems: 'center',
            gap: '8px',
            animation: 'fadeIn 0.3s ease-out'
          }}
        >
          {skipButton.label}
        </button>
      )}

      {/* Auto-Skip Toast Notification (Bottom Center) */}
      {autoSkipNotice && (
        <div
          style={{
            position: 'absolute',
            bottom: '80px',
            left: '50%',
            transform: 'translateX(-50%)',
            background: 'rgba(8, 12, 20, 0.88)',
            backdropFilter: 'blur(12px)',
            border: '1px solid rgba(0, 240, 118, 0.4)',
            color: '#00f076',
            borderRadius: '20px',
            padding: '8px 20px',
            fontSize: '13px',
            fontWeight: '700',
            boxShadow: '0 8px 20px rgba(0,0,0,0.5)',
            zIndex: 20,
            animation: 'fadeIn 0.25s ease-out'
          }}
        >
          {autoSkipNotice}
        </div>
      )}
    </div>
  );
};

export default CustomPlayer;

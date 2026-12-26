import React, { useState, useRef, useEffect } from 'react';
import { createPortal } from 'react-dom';
import { Play, Volume2, VolumeX, X } from 'lucide-react';
import { fetchMovieTrailerId, extractYouTubeId } from '../services/api';

const MovieCard = ({ movie, onClick, onContextMenu }) => {
  const [trailerId, setTrailerId] = useState(null);
  const [isTrailerMuted, setIsTrailerMuted] = useState(true);
  const [iframeReady, setIframeReady] = useState(false);

  // Touch long-press trailer modal (iPad / iPhone) with smooth open/close animation
  const [touchTrailerId, setTouchTrailerId] = useState(null);
  const [isTouchTrailerClosing, setIsTouchTrailerClosing] = useState(false);
  const [isTouchMuted, setIsTouchMuted] = useState(true);
  const touchIframeRef = useRef(null);
  const touchCloseTimerRef = useRef(null);
  const longPressTimerRef = useRef(null);
  const longPressTriggeredRef = useRef(false);
  const touchStartPosRef = useRef({ x: 0, y: 0 });

  const iframeRef = useRef(null);
  const hoverTimerRef = useRef(null);
  const readyTimerRef = useRef(null);
  const isHoveredRef = useRef(false);

  useEffect(() => {
    return () => {
      if (hoverTimerRef.current) clearTimeout(hoverTimerRef.current);
      if (readyTimerRef.current) clearTimeout(readyTimerRef.current);
      if (longPressTimerRef.current) clearTimeout(longPressTimerRef.current);
      if (touchCloseTimerRef.current) clearTimeout(touchCloseTimerRef.current);
    };
  }, []);

  const closeTouchTrailer = () => {
    if (!touchTrailerId || isTouchTrailerClosing) return;
    setIsTouchTrailerClosing(true);
    if (touchCloseTimerRef.current) clearTimeout(touchCloseTimerRef.current);
    touchCloseTimerRef.current = setTimeout(() => {
      setTouchTrailerId(null);
      setIsTouchTrailerClosing(false);
      touchCloseTimerRef.current = null;
    }, 190);
  };

  const handleMouseEnter = () => {
    // PC mouse hover only — completely disabled on iPad/mobile for zero heat & battery savings
    if (!window.matchMedia('(hover: hover) and (pointer: fine)').matches) return;
    if (!movie?.slug || movie?.source === 'phimngan') return;

    isHoveredRef.current = true;
    if (hoverTimerRef.current) clearTimeout(hoverTimerRef.current);

    hoverTimerRef.current = setTimeout(async () => {
      if (!isHoveredRef.current) return;
      const directId = extractYouTubeId(movie.trailerUrl);
      const ytId = directId || (await fetchMovieTrailerId(movie.source || 'kkphim', movie.slug));
      if (ytId && isHoveredRef.current) {
        setIsTrailerMuted(true);
        setIframeReady(false);
        setTrailerId(ytId);
      }
    }, 600);
  };

  const handleMouseLeave = () => {
    isHoveredRef.current = false;
    if (hoverTimerRef.current) {
      clearTimeout(hoverTimerRef.current);
      hoverTimerRef.current = null;
    }
    if (readyTimerRef.current) {
      clearTimeout(readyTimerRef.current);
      readyTimerRef.current = null;
    }
    setIframeReady(false);
    setTrailerId(null);
  };

  const handleIframeLoad = () => {
    if (readyTimerRef.current) clearTimeout(readyTimerRef.current);
    // Briefly wait for YouTube's initial title overlay to fade out before revealing pure footage
    readyTimerRef.current = setTimeout(() => {
      setIframeReady(true);
    }, 700);
  };

  const sendMuteCommand = (targetIframe, nextMuted) => {
    try {
      targetIframe?.contentWindow?.postMessage(
        JSON.stringify({
          event: 'command',
          func: nextMuted ? 'mute' : 'unMute',
          args: []
        }),
        '*'
      );
      if (!nextMuted) {
        targetIframe?.contentWindow?.postMessage(
          JSON.stringify({
            event: 'command',
            func: 'setVolume',
            args: [85]
          }),
          '*'
        );
      }
    } catch {
      // ignore cross-origin postMessage errors
    }
  };

  // Toggle sound live via YouTube postMessage API — NEVER restarts the trailer!
  const handleToggleMute = (e) => {
    e.stopPropagation();
    const nextMuted = !isTrailerMuted;
    setIsTrailerMuted(nextMuted);
    sendMuteCommand(iframeRef.current, nextMuted);
  };

  const handleToggleTouchMute = (e) => {
    e.stopPropagation();
    const nextMuted = !isTouchMuted;
    setIsTouchMuted(nextMuted);
    sendMuteCommand(touchIframeRef.current, nextMuted);
  };

  // iPad / iPhone Long-Press (Hold 420ms -> open Trailer Modal if trailer exists)
  const handleTouchStart = (e) => {
    if (!movie?.slug || movie?.source === 'phimngan') return;
    const t = e.touches?.[0];
    if (!t) return;
    touchStartPosRef.current = { x: t.clientX, y: t.clientY };
    longPressTriggeredRef.current = false;

    if (longPressTimerRef.current) clearTimeout(longPressTimerRef.current);
    longPressTimerRef.current = setTimeout(async () => {
      longPressTriggeredRef.current = true;
      const directId = extractYouTubeId(movie.trailerUrl);
      const ytId = directId || (await fetchMovieTrailerId(movie.source || 'kkphim', movie.slug));
      if (ytId) {
        if (touchCloseTimerRef.current) {
          clearTimeout(touchCloseTimerRef.current);
          touchCloseTimerRef.current = null;
        }
        setIsTouchTrailerClosing(false);
        setIsTouchMuted(true);
        setTouchTrailerId(ytId);
      }
    }, 420);
  };

  const handleTouchMove = (e) => {
    if (!longPressTimerRef.current) return;
    const t = e.touches?.[0];
    if (!t) return;
    const dx = Math.abs(t.clientX - touchStartPosRef.current.x);
    const dy = Math.abs(t.clientY - touchStartPosRef.current.y);
    if (dx > 10 || dy > 10) {
      clearTimeout(longPressTimerRef.current);
      longPressTimerRef.current = null;
    }
  };

  const handleTouchEnd = () => {
    if (longPressTimerRef.current) {
      clearTimeout(longPressTimerRef.current);
      longPressTimerRef.current = null;
    }
  };

  const handleCardClick = (e) => {
    if (longPressTriggeredRef.current) {
      e.preventDefault();
      e.stopPropagation();
      longPressTriggeredRef.current = false;
      return;
    }
    if (onClick) onClick(e);
  };

  return (
    <>
      <article
        className={`movie-card-premium ${trailerId ? 'is-playing-trailer' : ''}`}
        onClick={handleCardClick}
        onMouseEnter={handleMouseEnter}
        onMouseLeave={handleMouseLeave}
        onTouchStart={handleTouchStart}
        onTouchMove={handleTouchMove}
        onTouchEnd={handleTouchEnd}
        onTouchCancel={handleTouchEnd}
        onContextMenu={(e) => {
          e.preventDefault();
          if (onContextMenu) onContextMenu(e);
        }}
      >
        <div className="card-image-wrapper">
          <img
            className="card-img-premium"
            src={
              trailerId
                ? movie.thumbUrl || movie.posterUrl || 'https://placehold.co/320x180?text=Trailer'
                : movie.posterUrl || movie.thumbUrl || 'https://placehold.co/300x450?text=No+Poster'
            }
            alt={movie.name}
            loading="lazy"
            decoding="async"
            draggable={false}
            onError={(e) => {
              e.target.src = 'https://placehold.co/300x450?text=No+Poster';
            }}
          />

          {trailerId && (
            <div className="card-trailer-in-place">
              <iframe
                ref={iframeRef}
                key={trailerId}
                className={`trailer-hover-iframe ${iframeReady ? 'ready' : ''}`}
                src={`https://www.youtube.com/embed/${trailerId}?autoplay=1&mute=1&enablejsapi=1&controls=0&disablekb=1&fs=0&iv_load_policy=3&modestbranding=1&rel=0&playsinline=1&loop=1&playlist=${trailerId}&origin=${encodeURIComponent(window.location.origin)}`}
                title={`Trailer ${movie.name}`}
                allow="autoplay; encrypted-media; picture-in-picture"
                referrerPolicy="strict-origin-when-cross-origin"
                onLoad={handleIframeLoad}
                tabIndex={-1}
              />
              <div className="trailer-hover-scrim" />
              <span className="card-trailer-badge">Trailer</span>
              <button
                type="button"
                className="card-trailer-mute-btn"
                onClick={handleToggleMute}
                aria-label={isTrailerMuted ? 'Bật tiếng trailer' : 'Tắt tiếng trailer'}
                title={isTrailerMuted ? 'Bật tiếng trailer' : 'Tắt tiếng trailer'}
              >
                {isTrailerMuted ? <VolumeX size={13} /> : <Volume2 size={13} />}
              </button>
            </div>
          )}

          {movie.quality && !trailerId && (
            <div className="card-top-badges">
              <span className="card-badge-quality">{movie.quality}</span>
            </div>
          )}

          {!trailerId && (
            <div className="card-play-overlay">
              <div className="card-play-circle">
                <Play size={18} fill="currentColor" />
              </div>
            </div>
          )}
        </div>

        <div className="card-caption-editorial">
          <h3 className="card-title-premium">{movie.name}</h3>
          <div className="card-meta-premium">
            <span>{movie.year || '2026'}</span>
            {movie.lang && (
              <>
                <span className="card-meta-sep">·</span>
                <span>{movie.lang}</span>
              </>
            )}
          </div>
        </div>
      </article>

      {/* Touch Long-Press Trailer Modal (iPad / iPhone) with smooth enter/exit animation */}
      {touchTrailerId &&
        createPortal(
          <div
            className={`modal-overlay trailer-modal-overlay ${isTouchTrailerClosing ? 'closing' : ''}`}
            onClick={closeTouchTrailer}
          >
            <div
              className={`modal-content touch-trailer-modal ${isTouchTrailerClosing ? 'closing' : ''}`}
              onClick={(e) => e.stopPropagation()}
            >
              <div className="touch-trailer-video-box">
                <iframe
                  ref={touchIframeRef}
                  key={touchTrailerId}
                  className="touch-trailer-iframe"
                  src={`https://www.youtube.com/embed/${touchTrailerId}?autoplay=1&mute=1&enablejsapi=1&controls=0&disablekb=1&fs=0&iv_load_policy=3&modestbranding=1&rel=0&playsinline=1&loop=1&playlist=${touchTrailerId}&origin=${encodeURIComponent(window.location.origin)}`}
                  title={`Trailer ${movie.name}`}
                  allow="autoplay; encrypted-media; picture-in-picture"
                  referrerPolicy="strict-origin-when-cross-origin"
                />
                <span className="card-trailer-badge">Trailer</span>
                <button
                  type="button"
                  className="card-trailer-mute-btn"
                  onClick={handleToggleTouchMute}
                  aria-label={isTouchMuted ? 'Bật tiếng trailer' : 'Tắt tiếng trailer'}
                >
                  {isTouchMuted ? <VolumeX size={14} /> : <Volume2 size={14} />}
                </button>
                <button
                  type="button"
                  className="touch-trailer-close-btn"
                  onClick={closeTouchTrailer}
                  aria-label="Đóng trailer"
                >
                  <X size={15} />
                </button>
              </div>

              <div className="touch-trailer-footer">
                <div className="touch-trailer-meta">
                  <h3 className="touch-trailer-title">{movie.name}</h3>
                  <p className="touch-trailer-sub">
                    {movie.year || '2026'}
                    {movie.lang ? ` · ${movie.lang}` : ''}
                    {movie.quality ? ` · ${movie.quality}` : ''}
                  </p>
                </div>
                <button
                  type="button"
                  className="btn btn-primary"
                  style={{ padding: '0.55rem 1rem', fontSize: '0.78rem', flexShrink: 0 }}
                  onClick={() => {
                    closeTouchTrailer();
                    setTimeout(() => {
                      if (onClick) onClick();
                    }, 160);
                  }}
                >
                  <Play size={14} fill="currentColor" />
                  <span>Xem phim</span>
                </button>
              </div>
            </div>
          </div>,
          document.body
        )}
    </>
  );
};

export default MovieCard;

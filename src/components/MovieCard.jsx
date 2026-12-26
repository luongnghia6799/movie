import React, { useState, useRef, useEffect } from 'react';
import { Play, Volume2, VolumeX } from 'lucide-react';
import { fetchMovieTrailerId, extractYouTubeId } from '../services/api';

const MovieCard = ({ movie, onClick, onContextMenu }) => {
  const [trailerId, setTrailerId] = useState(null);
  const [isTrailerMuted, setIsTrailerMuted] = useState(true);
  const [iframeReady, setIframeReady] = useState(false);
  const iframeRef = useRef(null);
  const hoverTimerRef = useRef(null);
  const readyTimerRef = useRef(null);
  const isHoveredRef = useRef(false);

  useEffect(() => {
    return () => {
      if (hoverTimerRef.current) clearTimeout(hoverTimerRef.current);
      if (readyTimerRef.current) clearTimeout(readyTimerRef.current);
    };
  }, []);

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

  // Toggle sound live via YouTube postMessage API — NEVER restarts the trailer!
  const handleToggleMute = (e) => {
    e.stopPropagation();
    const nextMuted = !isTrailerMuted;
    setIsTrailerMuted(nextMuted);
    try {
      iframeRef.current?.contentWindow?.postMessage(
        JSON.stringify({
          event: 'command',
          func: nextMuted ? 'mute' : 'unMute',
          args: []
        }),
        '*'
      );
      if (!nextMuted) {
        iframeRef.current?.contentWindow?.postMessage(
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

  return (
    <article
      className={`movie-card-premium ${trailerId ? 'is-playing-trailer' : ''}`}
      onClick={onClick}
      onMouseEnter={handleMouseEnter}
      onMouseLeave={handleMouseLeave}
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
  );
};

export default MovieCard;

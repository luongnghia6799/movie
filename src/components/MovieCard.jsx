import React, { useState, useRef, useEffect } from 'react';
import { createPortal } from 'react-dom';
import { Play, Volume2, VolumeX } from 'lucide-react';
import { fetchMovieTrailerId, extractYouTubeId } from '../services/api';

const MovieCard = ({ movie, onClick, onContextMenu }) => {
  const [hoverPreview, setHoverPreview] = useState(null); // { trailerId, top, left, width }
  const [isTrailerMuted, setIsTrailerMuted] = useState(true);
  const [iframeReady, setIframeReady] = useState(false);
  const cardRef = useRef(null);
  const hoverTimerRef = useRef(null);
  const readyTimerRef = useRef(null);
  const isHoveredRef = useRef(false);

  useEffect(() => {
    return () => {
      if (hoverTimerRef.current) clearTimeout(hoverTimerRef.current);
      if (readyTimerRef.current) clearTimeout(readyTimerRef.current);
    };
  }, []);

  const closePreview = () => {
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
    setHoverPreview(null);
  };

  // Close floating preview if page scrolls so it never drifts away from the card
  useEffect(() => {
    if (!hoverPreview) return;
    const onScroll = () => closePreview();
    window.addEventListener('scroll', onScroll, { passive: true });
    return () => window.removeEventListener('scroll', onScroll);
  }, [hoverPreview]);

  const handleMouseEnter = () => {
    // PC mouse hover only — completely disabled on iPad/mobile for zero heat & battery savings
    if (!window.matchMedia('(hover: hover) and (pointer: fine)').matches) return;
    if (!movie?.slug || movie?.source === 'phimngan') return;

    isHoveredRef.current = true;
    if (hoverTimerRef.current) clearTimeout(hoverTimerRef.current);

    hoverTimerRef.current = setTimeout(async () => {
      if (!isHoveredRef.current || !cardRef.current) return;
      const directId = extractYouTubeId(movie.trailerUrl);
      const ytId = directId || (await fetchMovieTrailerId(movie.source || 'kkphim', movie.slug));
      if (!ytId || !isHoveredRef.current || !cardRef.current) return;

      const rect = cardRef.current.getBoundingClientRect();
      const previewWidth = 336;
      const previewHeight = 252; // 189px (16:9 video) + ~63px caption strip
      const centerX = rect.left + rect.width / 2;
      const centerY = rect.top + rect.height / 2;

      const clampedLeft = Math.max(
        16,
        Math.min(centerX - previewWidth / 2, window.innerWidth - previewWidth - 16)
      );
      const clampedTop = Math.max(
        82,
        Math.min(centerY - previewHeight / 2, window.innerHeight - previewHeight - 16)
      );

      setIsTrailerMuted(true);
      setIframeReady(false);
      setHoverPreview({
        trailerId: ytId,
        left: clampedLeft,
        top: clampedTop,
        width: previewWidth
      });
    }, 600);
  };

  const handleCardMouseLeave = () => {
    // If preview isn't open yet, cancel pending hover timer immediately
    if (!hoverPreview) {
      closePreview();
    }
  };

  const handleIframeLoad = () => {
    if (readyTimerRef.current) clearTimeout(readyTimerRef.current);
    // Delay reveal briefly so YouTube's initial title overlay fades out before showing pure video
    readyTimerRef.current = setTimeout(() => {
      setIframeReady(true);
    }, 700);
  };

  const backdropThumb = movie.thumbUrl || movie.posterUrl || 'https://placehold.co/320x180?text=Trailer';

  return (
    <>
      <article
        ref={cardRef}
        className="movie-card-premium"
        onClick={onClick}
        onMouseEnter={handleMouseEnter}
        onMouseLeave={handleCardMouseLeave}
        onContextMenu={(e) => {
          e.preventDefault();
          if (onContextMenu) onContextMenu(e);
        }}
      >
        <div className="card-image-wrapper">
          <img
            className="card-img-premium"
            src={movie.posterUrl || movie.thumbUrl || 'https://placehold.co/300x450?text=No+Poster'}
            alt={movie.name}
            loading="lazy"
            decoding="async"
            draggable={false}
            onError={(e) => {
              e.target.src = 'https://placehold.co/300x450?text=No+Poster';
            }}
          />

          {movie.quality && (
            <div className="card-top-badges">
              <span className="card-badge-quality">{movie.quality}</span>
            </div>
          )}

          <div className="card-play-overlay">
            <div className="card-play-circle">
              <Play size={18} fill="currentColor" />
            </div>
          </div>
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

      {hoverPreview &&
        createPortal(
          <div
            className="trailer-hover-card"
            style={{
              left: `${hoverPreview.left}px`,
              top: `${hoverPreview.top}px`,
              width: `${hoverPreview.width}px`
            }}
            onMouseLeave={closePreview}
            onClick={() => {
              closePreview();
              if (onClick) onClick();
            }}
          >
            <div className="trailer-hover-video-box">
              <img
                src={backdropThumb}
                alt={movie.name}
                className="trailer-hover-poster-bg"
                draggable={false}
              />
              <iframe
                key={`${hoverPreview.trailerId}-${isTrailerMuted ? 'm' : 'u'}`}
                className={`trailer-hover-iframe ${iframeReady ? 'ready' : ''}`}
                src={`https://www.youtube.com/embed/${hoverPreview.trailerId}?autoplay=1&mute=${isTrailerMuted ? 1 : 0}&controls=0&disablekb=1&fs=0&iv_load_policy=3&modestbranding=1&rel=0&playsinline=1&loop=1&playlist=${hoverPreview.trailerId}&origin=${encodeURIComponent(window.location.origin)}`}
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
                onClick={(e) => {
                  e.stopPropagation();
                  setIframeReady(false);
                  setIsTrailerMuted((prev) => !prev);
                }}
                aria-label={isTrailerMuted ? 'Bật tiếng trailer' : 'Tắt tiếng trailer'}
                title={isTrailerMuted ? 'Bật tiếng trailer' : 'Tắt tiếng trailer'}
              >
                {isTrailerMuted ? <VolumeX size={13} /> : <Volume2 size={13} />}
              </button>
            </div>

            <div className="trailer-hover-footer">
              <div className="trailer-hover-info">
                <div className="trailer-hover-title">{movie.name}</div>
                <div className="trailer-hover-meta">
                  {movie.quality && <span className="trailer-hover-q">{movie.quality}</span>}
                  <span>{movie.year || '2026'}</span>
                  {movie.lang && <span>· {movie.lang}</span>}
                </div>
              </div>
              <span className="trailer-hover-play-pill">
                <Play size={12} fill="currentColor" />
              </span>
            </div>
          </div>,
          document.body
        )}
    </>
  );
};

export default MovieCard;

import React from 'react';
import { Play } from 'lucide-react';

const MovieCard = ({ movie, onClick, onContextMenu }) => {
  return (
    <article
      className="movie-card-premium"
      onClick={onClick}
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
  );
};

export default MovieCard;

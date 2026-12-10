import React from 'react';
import { Play } from 'lucide-react';

const MovieCard = ({ movie, onClick, onContextMenu }) => {
  return (
    <div className="movie-card-premium" onClick={onClick} onContextMenu={onContextMenu}>
      <div className="card-image-wrapper">
        <img
          className="card-img-premium"
          src={movie.posterUrl || movie.thumbUrl || 'https://placehold.co/300x450?text=No+Poster'}
          alt={movie.name}
          loading="lazy"
          onError={(e) => {
            e.target.src = 'https://placehold.co/300x450?text=No+Poster';
          }}
        />
        <div className="card-play-btn-capsule">
          <div className="card-play-btn-glow">
            <Play size={20} fill="currentColor" />
          </div>
        </div>
      </div>
      
      <div className="card-overlay-premium">
        <h3 className="card-title-premium">{movie.name}</h3>
        <div className="card-meta-premium">
          <span className="card-badge-year">{movie.year || '2026'}</span>
          {movie.quality && <span className="card-badge-quality">{movie.quality}</span>}
          {movie.lang && (
            <span className="card-badge-lang">
              {movie.lang}
            </span>
          )}
        </div>
      </div>
    </div>
  );
};

export default MovieCard;

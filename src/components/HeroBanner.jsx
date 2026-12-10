import React from 'react';
import { Play, Info } from 'lucide-react';

const HeroBanner = ({ movie, onPlay, onInfo }) => {
  if (!movie) {
    return <div style={{ height: '50vh', backgroundColor: '#141414' }}></div>;
  }

  return (
    <div
      className="hero"
      style={{
        backgroundImage: `url(${movie.posterUrl || movie.thumbUrl || ''})`,
      }}
    >
      <div className="hero-content">
        <span className="hero-tag">Nổi bật</span>
        <h1 className="hero-title">{movie.name}</h1>
        <p className="hero-desc">{movie.description || `${movie.originName} (${movie.year})`}</p>
        <div className="hero-btns">
          <button className="btn btn-primary" onClick={onPlay}>
            <Play size={20} fill="currentColor" />
            Xem ngay
          </button>
          <button className="btn btn-secondary" onClick={onInfo}>
            <Info size={20} />
            Thông tin chi tiết
          </button>
        </div>
      </div>
    </div>
  );
};

export default HeroBanner;

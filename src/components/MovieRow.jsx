import React, { useRef } from 'react';
import { ChevronLeft, ChevronRight } from 'lucide-react';
import MovieCard from './MovieCard';

const MovieRow = ({ title, eyebrow, movies, onMovieSelect }) => {
  const rowRef = useRef(null);

  const handleScroll = (direction) => {
    if (rowRef.current) {
      const { scrollLeft, clientWidth } = rowRef.current;
      const scrollTo =
        direction === 'left'
          ? scrollLeft - clientWidth * 0.78
          : scrollLeft + clientWidth * 0.78;
      rowRef.current.scrollTo({ left: scrollTo, behavior: 'smooth' });
    }
  };

  if (!movies || movies.length === 0) return null;

  return (
    <section className="movie-section-premium">
      <div className="section-header-premium">
        <div className="section-header-left">
          {eyebrow && <span className="section-eyebrow">{eyebrow}</span>}
          <h2 className="section-title-premium">{title}</h2>
        </div>

        <div className="section-row-controls">
          <button
            className="btn-scroll-inline"
            onClick={() => handleScroll('left')}
            aria-label="Cuộn sang trái"
          >
            <ChevronLeft size={18} />
          </button>
          <button
            className="btn-scroll-inline"
            onClick={() => handleScroll('right')}
            aria-label="Cuộn sang phải"
          >
            <ChevronRight size={18} />
          </button>
        </div>
      </div>

      <div className="movie-row-wrapper">
        <div className="row-container-premium" ref={rowRef}>
          {movies.map((movie) => (
            <MovieCard
              key={`${movie.source || 'default'}-${movie.id || movie.slug}`}
              movie={movie}
              onClick={() => onMovieSelect(movie)}
            />
          ))}
        </div>
      </div>
    </section>
  );
};

export default MovieRow;

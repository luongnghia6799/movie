import React, { useRef } from 'react';
import { ChevronLeft, ChevronRight } from 'lucide-react';
import MovieCard from './MovieCard';

const MovieRow = ({ title, movies, onMovieSelect }) => {
  const rowRef = useRef(null);

  const handleScroll = (direction) => {
    if (rowRef.current) {
      const { scrollLeft, clientWidth } = rowRef.current;
      const scrollTo = direction === 'left'
        ? scrollLeft - clientWidth * 0.75
        : scrollLeft + clientWidth * 0.75;
      rowRef.current.scrollTo({ left: scrollTo, behavior: 'smooth' });
    }
  };

  if (!movies || movies.length === 0) return null;

  return (
    <div className="movie-section-premium">
      <div className="section-header-premium">
        <h2 className="section-title-premium">{title}</h2>
      </div>

      <div className="movie-row-wrapper">
        <button
          className="btn-scroll-premium left"
          onClick={() => handleScroll('left')}
          aria-label="Cuộn sang trái"
        >
          <ChevronLeft size={24} />
        </button>

        <div className="row-container-premium" ref={rowRef}>
          {movies.map((movie) => (
            <MovieCard
              key={movie.id || movie.slug}
              movie={movie}
              onClick={() => onMovieSelect(movie)}
            />
          ))}
        </div>

        <button
          className="btn-scroll-premium right"
          onClick={() => handleScroll('right')}
          aria-label="Cuộn sang phải"
        >
          <ChevronRight size={24} />
        </button>
      </div>
    </div>
  );
};

export default MovieRow;

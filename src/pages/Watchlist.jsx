import React from 'react';
import { useNavigate } from 'react-router-dom';
import MovieCard from '../components/MovieCard';

const Watchlist = ({ watchlist, apiSource }) => {
  const navigate = useNavigate();

  return (
    <div className="page-wrapper fade-in">
      <div className="page-header">
        <h1 className="page-title">Danh sách của tôi</h1>
        <p style={{ color: 'var(--text-muted)' }}>
          Các bộ phim bạn đã lưu để xem sau.
        </p>
      </div>

      {watchlist.length === 0 ? (
        <div style={{ textAlign: 'center', padding: '5rem 0', color: 'var(--text-muted)' }}>
          <p style={{ fontSize: '1.2rem', marginBottom: '0.5rem' }}>Danh sách yêu thích đang trống.</p>
          <p style={{ fontSize: '0.95rem' }}>Hãy bấm vào nút "Danh sách của tôi" trong trang chi tiết phim để lưu lại.</p>
        </div>
      ) : (
        <div className="grid-container">
          {watchlist.map((movie) => (
            <MovieCard
              key={`${movie.source}-${movie.slug}`}
              movie={movie}
              onClick={() => navigate(`/movie/${movie.source || apiSource}/${movie.slug}`)}
            />
          ))}
        </div>
      )}
    </div>
  );
};

export default Watchlist;

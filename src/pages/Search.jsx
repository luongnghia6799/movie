import React, { useState, useEffect } from 'react';
import { useSearchParams, useNavigate } from 'react-router-dom';
import MovieCard from '../components/MovieCard';
import { searchMovies } from '../services/api';

const Search = ({ apiSource, watchlist = [], watchHistory = [], toggleWatchlist, onWatchEpisode }) => {
  const [searchParams] = useSearchParams();
  const query = searchParams.get('q') || '';
  const [movies, setMovies] = useState([]);
  const [page, setPage] = useState(1);
  const [totalPages, setTotalPages] = useState(1);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);
  const [selectedYear, setSelectedYear] = useState('Tất cả');
  const navigate = useNavigate();

  // Reset page and year filter whenever query or source changes
  useEffect(() => {
    setPage(1);
    setSelectedYear('Tất cả');
  }, [query, apiSource]);

  useEffect(() => {
    if (!query) return;
    let active = true;

    const performSearch = async () => {
      try {
        setLoading(true);
        setError(null);
        const data = await searchMovies(apiSource, query, page);
        if (active) {
          setMovies(data.items);
          setTotalPages(data.pagination.totalPages || 1);
        }
      } catch (err) {
        console.error("Error searching movies:", err);
        if (active) setError("Không thể hoàn tất tìm kiếm. Vui lòng kiểm tra lại đường truyền mạng hoặc thử lại sau.");
      } finally {
        if (active) setLoading(false);
      }
    };

    performSearch();

    return () => {
      active = false;
    };
  }, [apiSource, query, page]);

  // Extract unique years from current search results
  const availableYears = ['Tất cả', ...new Set(movies.map(m => m.year).filter(Boolean))].sort((a, b) => b - a);

  // Filter movies locally by selected year
  const filteredMovies = selectedYear === 'Tất cả'
    ? movies
    : movies.filter(movie => String(movie.year) === String(selectedYear));

  if (!query) {
    return (
      <div className="page-wrapper fade-in" style={{ textAlign: 'center', padding: '150px 2%' }}>
        <h2>Nhập từ khóa để bắt đầu tìm kiếm phim.</h2>
      </div>
    );
  }

  if (loading) {
    return (
      <div className="loading-screen">
        <div className="spinner"></div>
        <p>Đang tìm kiếm kết quả cho "{query}"...</p>
      </div>
    );
  }

  if (error) {
    return (
      <div className="error-screen">
        <h2>Đã xảy ra lỗi</h2>
        <p>{error}</p>
      </div>
    );
  }

  return (
    <div className="page-wrapper fade-in">
      <div className="page-header" style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: '1rem' }}>
        <div>
          <h1 className="page-title">Kết quả tìm kiếm</h1>
          <p style={{ color: 'var(--text-muted)' }}>
            Tìm thấy {filteredMovies.length} kết quả cho từ khóa "{query}" từ nguồn{' '}
            <span style={{ color: 'var(--brand-red)', fontWeight: 'bold', textTransform: 'uppercase' }}>
              {apiSource}
            </span>
          </p>
        </div>

        {/* Year Filter Dropdown */}
        {movies.length > 0 && (
          <div style={{ display: 'flex', alignItems: 'center', gap: '0.5rem' }}>
            <span style={{ fontSize: '0.9rem', fontWeight: 600, color: 'var(--text-muted)' }}>Lọc theo năm:</span>
            <select
              value={selectedYear}
              onChange={(e) => setSelectedYear(e.target.value)}
              style={{
                background: 'var(--bg-card)',
                border: '1px solid var(--glass-border)',
                color: 'var(--text-main)',
                padding: '0.5rem 1rem',
                borderRadius: '8px',
                outline: 'none',
                cursor: 'pointer',
                fontWeight: 600,
                fontSize: '0.9rem'
              }}
            >
              {availableYears.map(yr => (
                <option key={yr} value={yr} style={{ background: 'var(--bg-secondary)', color: 'var(--text-main)' }}>
                  {yr === 'Tất cả' ? 'Tất cả năm' : yr}
                </option>
              ))}
            </select>
          </div>
        )}
      </div>

      {filteredMovies.length === 0 ? (
        <div style={{ textAlign: 'center', padding: '5rem 0', color: 'var(--text-muted)' }}>
          <p style={{ fontSize: '1.2rem', marginBottom: '0.5rem' }}>Không tìm thấy kết quả phù hợp.</p>
          <p style={{ fontSize: '0.95rem' }}>
            {selectedYear !== 'Tất cả'
              ? `Không có phim sản xuất năm ${selectedYear} trên trang này. Hãy thử chọn năm khác hoặc trang khác.`
              : 'Hãy thử từ khóa khác hoặc chuyển nguồn API ở thanh điều hướng.'}
          </p>
        </div>
      ) : (
        <div className="grid-container">
          {filteredMovies.map((movie) => (
            <MovieCard
              key={movie.id}
              movie={movie}
              onClick={() => navigate(`/movie/${movie.source || apiSource}/${movie.slug}`)}
            />
          ))}
        </div>
      )}

      {/* Pagination */}
      {movies.length > 0 && totalPages > 1 && (
        <div className="pagination-wrapper">
          <button
            className="pagination-btn"
            disabled={page === 1}
            onClick={() => setPage((prev) => Math.max(prev - 1, 1))}
          >
            Trang trước
          </button>
          <span className="pagination-info">
            Trang {page} / {totalPages}
          </span>
          <button
            className="pagination-btn"
            disabled={page === totalPages}
            onClick={() => setPage((prev) => Math.min(prev + 1, totalPages))}
          >
            Trang sau
          </button>
        </div>
      )}
    </div>
  );
};

export default Search;

import React, { useState, useEffect } from 'react';
import { useParams, useNavigate } from 'react-router-dom';
import MovieCard from '../components/MovieCard';
import CustomSelect from '../components/CustomSelect';
import { fetchMoviesByCategory } from '../services/api';

const GENRES = [
  { name: 'Tất cả thể loại', slug: 'all' },
  { name: 'Hành Động', slug: 'hanh-dong' },
  { name: 'Cổ Trang', slug: 'co-trang' },
  { name: 'Hoạt Hình', slug: 'hoat-hinh' },
  { name: 'Tình Cảm', slug: 'tinh-cam' },
  { name: 'Viễn Tưởng', slug: 'vien-tuong' },
  { name: 'Kinh Dị', slug: 'kinh-di' },
  { name: 'Hài Hước', slug: 'hai-huoc' },
  { name: 'Tâm Lý', slug: 'tam-ly' },
  { name: 'Hình Sự', slug: 'hinh-su' },
  { name: 'Võ Thuật', slug: 'vo-thuat' },
  { name: 'Phiêu Lưu', slug: 'phieu-luu' }
];

const SHORT_DRAMA_GENRES = [
  { name: 'Tất cả thể loại', slug: 'all' },
  { name: 'Phim AI', slug: 'Phim AI' },
  { name: 'Ngôn Tình', slug: 'Ngôn Tình' },
  { name: 'Đô Thị', slug: 'Đô Thị' },
  { name: 'Cổ Trang', slug: 'Cổ Trang' },
  { name: 'Hành Động', slug: 'Hành Động' },
  { name: 'Huyền Huyễn', slug: 'Huyền Huyễn' },
  { name: 'Tâm Lý', slug: 'Tâm Lý' },
  { name: 'Hài', slug: 'Hài' },
  { name: 'Trọng Sinh', slug: 'Trọng Sinh' },
  { name: 'Xuyên Không', slug: 'Xuyên Không' },
  { name: 'Báo Thù', slug: 'Báo Thù' },
  { name: 'Sảng Văn', slug: 'Sảng Văn' },
  { name: 'Tổng Tài', slug: 'Tổng Tài' },
  { name: 'Cung Đấu', slug: 'Cung Đấu' },
  { name: 'Nữ Cường', slug: 'Nữ Cường' },
  { name: 'Tiên Hiệp', slug: 'Tiên Hiệp' },
  { name: 'Kinh Dị', slug: 'Kinh Dị' }
];

const YEARS = ['Tất cả năm', '2026', '2025', '2024', '2023', '2022', '2021', '2020', '2019', '2018', '2017', '2016', '2015', '2014', '2013', '2012', '2011', '2010'];

const Browse = ({ apiSource, watchlist = [], watchHistory = [], toggleWatchlist, onWatchEpisode }) => {
  const { categorySlug } = useParams();
  const [movies, setMovies] = useState([]);
  const [page, setPage] = useState(1);
  const [totalPages, setTotalPages] = useState(1);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);
  const [selectedGenre, setSelectedGenre] = useState('all');
  const [selectedYear, setSelectedYear] = useState('Tất cả năm');
  const navigate = useNavigate();

  // Reset page and filters when category changes
  useEffect(() => {
    setPage(1);
    setSelectedGenre('all');
    setSelectedYear('Tất cả năm');
  }, [categorySlug]);

  const isShortDrama =
    categorySlug === 'phim-ngan' ||
    categorySlug === 'short-drama' ||
    categorySlug === 'phim-ai';
  const effectiveSource = isShortDrama ? 'phimngan' : apiSource;

  useEffect(() => {
    let active = true;

    const loadCategoryData = async () => {
      try {
        setLoading(true);
        setError(null);
        const data = await fetchMoviesByCategory(
          effectiveSource,
          categorySlug,
          page,
          selectedGenre,
          selectedYear
        );
        if (active) {
          setMovies(data.items);
          setTotalPages(data.pagination.totalPages || 100);
        }
      } catch (err) {
        console.error("Error fetching category page data:", err);
        if (active) setError("Không thể tải danh sách phim. Vui lòng thử lại sau.");
      } finally {
        if (active) setLoading(false);
      }
    };

    loadCategoryData();

    return () => {
      active = false;
    };
  }, [effectiveSource, categorySlug, page, selectedGenre, selectedYear, navigate]);

  const getTitle = () => {
    switch (categorySlug) {
      case 'phim-le':
        return 'Phim Lẻ';
      case 'phim-bo':
        return 'Phim Bộ';
      case 'hoat-hinh':
        return 'Phim Hoạt Hình';
      case 'phim-ngan':
      case 'short-drama':
        return 'Short Drama / Phim Ngắn';
      default:
        return 'Khám Phá';
    }
  };

  if (loading && movies.length === 0) {
    return (
      <div className="loading-screen">
        <div className="spinner"></div>
        <p>Đang tải danh sách phim...</p>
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
      <div className="page-header-premium">
        <div>
          <span className="page-eyebrow">Thư viện điện ảnh</span>
          <div className="browse-header-navigation">
            <button 
              className={`browse-nav-title ${categorySlug === 'phim-le' ? 'active' : ''}`}
              onClick={() => navigate('/browse/phim-le')}
            >
              Phim Lẻ
            </button>
            <span className="browse-nav-separator">/</span>
            <button 
              className={`browse-nav-title ${categorySlug === 'phim-bo' ? 'active' : ''}`}
              onClick={() => navigate('/browse/phim-bo')}
            >
              Phim Bộ
            </button>
            {apiSource !== 'nguonc' && (
              <>
                <span className="browse-nav-separator">/</span>
                <button 
                  className={`browse-nav-title ${categorySlug === 'hoat-hinh' ? 'active' : ''}`}
                  onClick={() => navigate('/browse/hoat-hinh')}
                >
                  Anime
                </button>
                <span className="browse-nav-separator">/</span>
                <button 
                  className={`browse-nav-title ${categorySlug === 'phim-ngan' || categorySlug === 'short-drama' ? 'active' : ''}`}
                  onClick={() => navigate('/browse/phim-ngan')}
                >
                  Phim Ngắn
                </button>
                <span className="browse-nav-separator">/</span>
                <button 
                  className={`browse-nav-title ${categorySlug === 'phim-ai' ? 'active' : ''}`}
                  onClick={() => navigate('/browse/phim-ai')}
                >
                  Phim AI
                </button>
              </>
            )}
          </div>
          
          <p className="page-subtitle">
            Khám phá tuyển tập phim chất lượng cao được cập nhật liên tục mỗi ngày.
          </p>
        </div>

        {/* Filter Controls Row */}
        {apiSource !== 'nguonc' && categorySlug !== 'phim-ai' && (
          <div className="premium-filter-bar">
            {/* Genre selector */}
            <div className="premium-filter-group">
              <span className="filter-label">THỂ LOẠI</span>
              <CustomSelect
                options={isShortDrama ? SHORT_DRAMA_GENRES : GENRES}
                value={selectedGenre}
                onChange={(val) => {
                  setPage(1);
                  setSelectedGenre(val);
                }}
                minWidth="210px"
                ariaLabel="Chọn thể loại"
              />
            </div>

            {/* Year selector (for KKPhim categories) */}
            {!isShortDrama && (
              <div className="premium-filter-group">
                <span className="filter-label">NĂM SẢN XUẤT</span>
                <CustomSelect
                  options={YEARS}
                  value={selectedYear}
                  onChange={(val) => {
                    setPage(1);
                    setSelectedYear(val);
                  }}
                  minWidth="165px"
                  ariaLabel="Chọn năm sản xuất"
                />
              </div>
            )}
          </div>
        )}
      </div>

      {movies.length === 0 ? (
        <div style={{ textAlign: 'center', padding: '3rem', color: 'var(--text-muted)' }}>
          Không tìm thấy phim nào trong danh mục này.
        </div>
      ) : (
        <div className={`grid-container ${loading ? 'grid-loading-dim' : ''}`}>
          {movies.map((movie) => (
            <MovieCard
              key={movie.id}
              movie={movie}
              onClick={() => navigate(`/movie/${movie.source || effectiveSource}/${movie.slug}`)}
            />
          ))}
        </div>
      )}

      {/* Pagination */}
      {movies.length > 0 && (
        <div className="pagination-wrapper">
          <button
            className="pagination-btn"
            disabled={page === 1}
            onClick={() => {
              setPage((prev) => Math.max(prev - 1, 1));
              window.scrollTo({ top: 0, behavior: 'smooth' });
            }}
          >
            Trang trước
          </button>
          <span className="pagination-info">
            Trang {page} / {totalPages}
          </span>
          <button
            className="pagination-btn"
            disabled={page === totalPages}
            onClick={() => {
              setPage((prev) => Math.min(prev + 1, totalPages));
              window.scrollTo({ top: 0, behavior: 'smooth' });
            }}
          >
            Trang sau
          </button>
        </div>
      )}
    </div>
  );
};

export default Browse;

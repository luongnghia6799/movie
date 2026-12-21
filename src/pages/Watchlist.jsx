import React, { useState, useEffect } from 'react';
import { useNavigate } from 'react-router-dom';
import { X, Trash2 } from 'lucide-react';
import MovieCard from '../components/MovieCard';

const Watchlist = ({ watchlist, toggleWatchlist, apiSource }) => {
  const navigate = useNavigate();
  const [contextMenu, setContextMenu] = useState({ visible: false, x: 0, y: 0, movie: null });

  useEffect(() => {
    const handleClose = () => {
      setContextMenu((prev) => (prev.visible ? { ...prev, visible: false } : prev));
    };
    window.addEventListener('click', handleClose);
    return () => window.removeEventListener('click', handleClose);
  }, []);

  const handleContextMenu = (e, movie) => {
    e.preventDefault();
    const menuWidth = 230;
    const menuHeight = 56;
    let x = e.clientX;
    let y = e.clientY;
    if (x + menuWidth > window.innerWidth) x = window.innerWidth - menuWidth - 10;
    if (y + menuHeight > window.innerHeight) y = window.innerHeight - menuHeight - 10;
    setContextMenu({ visible: true, x, y, movie });
  };

  const handleRemoveFromMenu = (e) => {
    e.stopPropagation();
    if (contextMenu.movie && toggleWatchlist) {
      toggleWatchlist(contextMenu.movie);
    }
    setContextMenu({ visible: false, x: 0, y: 0, movie: null });
  };

  return (
    <div className="page-wrapper fade-in">
      <div className="page-header">
        <div>
          <span className="page-eyebrow">Bộ sưu tập cá nhân</span>
          <h1 className="page-title">Danh sách của tôi</h1>
          <p className="page-subtitle">
            Các tác phẩm bạn đã lưu để thưởng thức sau ({watchlist.length} phim). Bấm nút × ở góc poster để gỡ khỏi danh sách.
          </p>
        </div>
      </div>

      {watchlist.length === 0 ? (
        <div className="empty-state-editorial">
          <h3>Danh sách yêu thích đang trống</h3>
          <p>
            Hãy bấm vào nút &ldquo;Danh sách của tôi&rdquo; trong trang chi tiết phim để lưu lại tác phẩm yêu thích.
          </p>
          <button className="btn btn-primary" onClick={() => navigate('/browse/phim-le')}>
            Khám phá phim ngay
          </button>
        </div>
      ) : (
        <div className="grid-container">
          {watchlist.map((movie) => (
            <div key={`${movie.source}-${movie.slug}`} className="history-card-wrapper">
              <MovieCard
                movie={movie}
                onClick={() => navigate(`/movie/${movie.source || apiSource}/${movie.slug}`)}
                onContextMenu={(e) => handleContextMenu(e, movie)}
              />
              {toggleWatchlist && (
                <button
                  type="button"
                  className="history-card-remove-btn"
                  title="Xóa khỏi danh sách yêu thích"
                  aria-label={`Xóa ${movie.name} khỏi danh sách yêu thích`}
                  onClick={(e) => {
                    e.stopPropagation();
                    toggleWatchlist(movie);
                  }}
                >
                  <X size={14} />
                </button>
              )}
            </div>
          ))}
        </div>
      )}

      {contextMenu.visible && (
        <div
          className="custom-context-menu"
          style={{ top: contextMenu.y, left: contextMenu.x }}
          onClick={(e) => e.stopPropagation()}
        >
          <button onClick={handleRemoveFromMenu} className="context-menu-danger-btn">
            <Trash2 size={16} />
            Xóa khỏi danh sách yêu thích
          </button>
        </div>
      )}
    </div>
  );
};

export default Watchlist;

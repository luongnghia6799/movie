import React, { useState, useEffect } from 'react';
import { useNavigate } from 'react-router-dom';
import { Trash2 } from 'lucide-react';
import MovieCard from '../components/MovieCard';

const ContinueWatching = ({ watchHistory = [], removeFromWatchHistory, apiSource }) => {
  const navigate = useNavigate();
  const [contextMenu, setContextMenu] = useState({ visible: false, x: 0, y: 0, movie: null });

  useEffect(() => {
    const handleCloseMenu = () => {
      setContextMenu((prev) => (prev.visible ? { ...prev, visible: false } : prev));
    };
    window.addEventListener('click', handleCloseMenu);
    return () => window.removeEventListener('click', handleCloseMenu);
  }, []);

  const handleContextMenu = (e, movie) => {
    e.preventDefault();
    // Adjust menu position if it exceeds window boundaries
    const menuWidth = 220;
    const menuHeight = 50;
    let x = e.clientX;
    let y = e.clientY;

    if (x + menuWidth > window.innerWidth) {
      x = window.innerWidth - menuWidth - 10;
    }
    if (y + menuHeight > window.innerHeight) {
      y = window.innerHeight - menuHeight - 10;
    }

    setContextMenu({
      visible: true,
      x,
      y,
      movie
    });
  };

  const handleRemove = (e) => {
    e.stopPropagation();
    if (contextMenu.movie && removeFromWatchHistory) {
      removeFromWatchHistory(contextMenu.movie.slug, contextMenu.movie.source);
    }
    setContextMenu({ visible: false, x: 0, y: 0, movie: null });
  };

  return (
    <div className="page-wrapper fade-in">
      <div className="page-header">
        <h1 className="page-title">Tiếp tục xem</h1>
        <p style={{ color: 'var(--text-muted)' }}>
          Danh sách các bộ phim bạn đang xem dở. Click để tiếp tục xem tập cuối nhanh nhất. Nhấp chuột phải (hoặc nhấn giữ) vào phim để xóa.
        </p>
      </div>

      {watchHistory.length === 0 ? (
        <div style={{ textAlign: 'center', padding: '5rem 0', color: 'var(--text-muted)' }}>
          <p style={{ fontSize: '1.2rem', marginBottom: '0.5rem' }}>Lịch sử xem đang trống.</p>
          <p style={{ fontSize: '0.95rem' }}>Hãy bấm chọn tập bất kỳ của một bộ phim để bắt đầu lưu lịch sử.</p>
        </div>
      ) : (
        <div className="grid-container">
          {watchHistory.map((historyItem) => {
            const movieMeta = {
              id: historyItem.id,
              name: `${historyItem.name} (${historyItem.lastEpisodeName})`,
              slug: historyItem.slug,
              posterUrl: historyItem.posterUrl,
              thumbUrl: historyItem.thumbUrl,
              source: historyItem.source,
              year: historyItem.year,
              quality: historyItem.quality,
              lang: historyItem.lang
            };
            return (
              <MovieCard
                key={`${historyItem.source}-${historyItem.slug}`}
                movie={movieMeta}
                onClick={() => navigate(`/movie/${historyItem.source || apiSource}/${historyItem.slug}`)}
                onContextMenu={(e) => handleContextMenu(e, historyItem)}
              />
            );
          })}
        </div>
      )}

      {contextMenu.visible && (
        <div
          className="custom-context-menu"
          style={{
            position: 'fixed',
            top: contextMenu.y,
            left: contextMenu.x,
            zIndex: 9999,
            background: 'var(--glass-bg)',
            border: '1px solid var(--glass-border)',
            borderRadius: '12px',
            padding: '6px',
            boxShadow: 'var(--shadow-main)',
            backdropFilter: 'blur(20px)',
            WebkitBackdropFilter: 'blur(20px)',
            minWidth: '220px',
            animation: 'pageSlideIn 0.15s cubic-bezier(0.16, 1, 0.3, 1) forwards'
          }}
          onClick={(e) => e.stopPropagation()}
        >
          <button
            onClick={handleRemove}
            style={{
              width: '100%',
              display: 'flex',
              alignItems: 'center',
              gap: '10px',
              padding: '10px 12px',
              background: 'transparent',
              border: 'none',
              borderRadius: '8px',
              color: '#ef4444',
              cursor: 'pointer',
              fontSize: '0.9rem',
              fontWeight: '600',
              textAlign: 'left',
              transition: 'var(--transition-smooth)'
            }}
            onMouseEnter={(e) => {
              e.currentTarget.style.background = 'rgba(239, 68, 68, 0.12)';
            }}
            onMouseLeave={(e) => {
              e.currentTarget.style.background = 'transparent';
            }}
          >
            <Trash2 size={16} />
            Xóa khỏi danh sách xem tiếp
          </button>
        </div>
      )}
    </div>
  );
};

export default ContinueWatching;

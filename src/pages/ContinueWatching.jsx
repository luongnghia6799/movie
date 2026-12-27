import React, { useState, useEffect } from 'react';
import { useNavigate } from 'react-router-dom';
import { Play, Trash2, X, Clock } from 'lucide-react';

const formatTime = (sec) => {
  if (!sec || isNaN(sec)) return '';
  const m = Math.floor(sec / 60);
  const s = Math.floor(sec % 60);
  return `${m < 10 ? '0' : ''}${m}:${s < 10 ? '0' : ''}${s}`;
};

const getSavedProgress = (item) => {
  try {
    const key =
      item.name && item.lastEpisodeName
        ? `watch-progress:${item.name}:${item.lastEpisodeName}`
        : null;
    if (!key) return 0;
    const raw = localStorage.getItem(key);
    const val = raw ? parseFloat(raw) : 0;
    return val > 10 ? val : 0;
  } catch {
    return 0;
  }
};

const ContinueWatching = ({ watchHistory = [], removeFromWatchHistory, apiSource }) => {
  const navigate = useNavigate();
  const [contextMenu, setContextMenu] = useState({ visible: false, x: 0, y: 0, movie: null });
  const sourceWatchHistory = (watchHistory || []).filter(
    (item) => (item.source || 'kkphim') === apiSource
  );

  useEffect(() => {
    const handleCloseMenu = () => {
      setContextMenu((prev) => (prev.visible ? { ...prev, visible: false } : prev));
    };
    window.addEventListener('click', handleCloseMenu);
    return () => window.removeEventListener('click', handleCloseMenu);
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
        <div>
          <span className="page-eyebrow">Nhật ký phòng chiếu</span>
          <h1 className="page-title">Tiếp tục xem</h1>
          <p className="page-subtitle">
            {sourceWatchHistory.length > 0
              ? `${sourceWatchHistory.length} tác phẩm đang xem dở — chạm để phát tiếp ngay vị trí cũ.`
              : 'Các bộ phim bạn đang xem dở ở nguồn hiện tại sẽ được lưu tự động tại đây.'}
          </p>
        </div>
      </div>

      {sourceWatchHistory.length === 0 ? (
        <div className="empty-state-editorial">
          <h3>Lịch sử xem đang trống</h3>
          <p>
            Hãy chọn một tập phim bất kỳ để hệ thống tự động lưu lại tiến trình xem của bạn.
          </p>
          <button className="btn btn-primary" onClick={() => navigate('/')}>
            Quay về trang chủ
          </button>
        </div>
      ) : (
        <div className="continue-grid-editorial">
          {sourceWatchHistory.map((item) => {
            const savedSec = getSavedProgress(item);
            // Estimate visual progress bar width (assume ~24m for anime/series or ~45m, clamped 15%-92%)
            const progressPct = savedSec > 0 ? Math.min(92, Math.max(15, Math.round((savedSec / 1440) * 100))) : 22;
            const epLabel = item.lastEpisodeName
              ? item.lastEpisodeName.toLowerCase().includes('tập')
                ? item.lastEpisodeName
                : `Tập ${item.lastEpisodeName}`
              : 'Đang xem';
            const imgSrc = item.thumbUrl || item.posterUrl || 'https://placehold.co/640x360?text=No+Image';

            return (
              <article
                key={`${item.source}-${item.slug}`}
                className="continue-card-editorial"
                onClick={() => navigate(`/movie/${item.source || apiSource}/${item.slug}`)}
                onContextMenu={(e) => handleContextMenu(e, item)}
              >
                <div className="continue-thumb-wrap">
                  <img
                    src={imgSrc}
                    alt={item.name}
                    loading="lazy"
                    decoding="async"
                    className="continue-thumb-img"
                    onError={(e) => {
                      if (item.posterUrl && e.target.src !== item.posterUrl) {
                        e.target.src = item.posterUrl;
                      } else {
                        e.target.src = 'https://placehold.co/640x360?text=No+Image';
                      }
                    }}
                  />
                  <div className="continue-thumb-scrim" />

                  <span className="continue-ep-pill">{epLabel}</span>

                  {removeFromWatchHistory && (
                    <button
                      type="button"
                      className="history-card-remove-btn"
                      title="Xóa khỏi danh sách xem tiếp"
                      aria-label={`Xóa ${item.name} khỏi danh sách xem tiếp`}
                      onClick={(e) => {
                        e.stopPropagation();
                        removeFromWatchHistory(item.slug, item.source);
                      }}
                    >
                      <X size={14} />
                    </button>
                  )}

                  <div className="continue-play-overlay">
                    <div className="continue-play-circle">
                      <Play size={18} fill="currentColor" />
                    </div>
                  </div>

                  {/* Subtle Antique Gold Progress Bar */}
                  <div className="continue-progress-track">
                    <div
                      className="continue-progress-fill"
                      style={{ width: `${progressPct}%` }}
                    />
                  </div>
                </div>

                <div className="continue-card-body">
                  <h3 className="continue-card-title" title={item.name}>
                    {item.name}
                  </h3>
                  <div className="continue-card-meta">
                    {savedSec > 0 ? (
                      <span className="continue-time-highlight">
                        <Clock size={12} />
                        Đã xem {formatTime(savedSec)}
                      </span>
                    ) : (
                      <span className="continue-time-highlight">Tiếp tục {epLabel}</span>
                    )}
                    {item.quality && (
                      <>
                        <span className="card-meta-sep">·</span>
                        <span>{item.quality}</span>
                      </>
                    )}
                    {item.lang && (
                      <>
                        <span className="card-meta-sep">·</span>
                        <span>{item.lang}</span>
                      </>
                    )}
                  </div>
                </div>
              </article>
            );
          })}
        </div>
      )}

      {contextMenu.visible && (
        <div
          className="custom-context-menu"
          style={{
            top: contextMenu.y,
            left: contextMenu.x
          }}
          onClick={(e) => e.stopPropagation()}
        >
          <button onClick={handleRemove} className="context-menu-danger-btn">
            <Trash2 size={16} />
            Xóa khỏi danh sách xem tiếp
          </button>
        </div>
      )}
    </div>
  );
};

export default ContinueWatching;

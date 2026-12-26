import React, { useState, useEffect, useMemo } from 'react';
import { useNavigate } from 'react-router-dom';
import { X, Trash2, Sparkles, Tag } from 'lucide-react';
import MovieCard from '../components/MovieCard';
import { fetchMovieDetails } from '../services/api';

const CURATED_LISTS = [
  { id: 'all', label: 'Tất cả' },
  { id: 'weekend', label: 'Xem cuối tuần' },
  { id: 'anime', label: 'Anime tủ' },
  { id: 'completed', label: 'Đã xem xong' }
];

const parseEpNum = (val) => {
  if (!val) return null;
  const m = String(val).match(/\d+/);
  return m ? parseInt(m[0], 10) : null;
};

const Watchlist = ({
  watchlist = [],
  watchHistory = [],
  toggleWatchlist,
  updateWatchlistTag,
  apiSource
}) => {
  const navigate = useNavigate();
  const [activeList, setActiveList] = useState('all');
  const [newEpMap, setNewEpMap] = useState({}); // { slug: latestEpNum }
  const [contextMenu, setContextMenu] = useState({ visible: false, x: 0, y: 0, movie: null });

  useEffect(() => {
    const handleClose = () => {
      setContextMenu((prev) => (prev.visible ? { ...prev, visible: false } : prev));
    };
    window.addEventListener('click', handleClose);
    return () => window.removeEventListener('click', handleClose);
  }, []);

  // Check for newly released episodes on serialized watchlist shows (cached 30 min in sessionStorage)
  useEffect(() => {
    if (!watchlist.length) return;
    let active = true;

    const historyBySlug = new Map(watchHistory.map((h) => [h.slug, h]));
    const candidates = watchlist
      .filter((m) => m.source !== 'phimngan' && m.listTag !== 'completed')
      .slice(0, 8);

    const checkUpdates = async () => {
      const results = {};
      await Promise.all(
        candidates.map(async (movie) => {
          const watched = historyBySlug.get(movie.slug);
          const watchedNum = watched
            ? parseEpNum(watched.lastEpisodeName) ?? parseEpNum(watched.lastEpisodeSlug)
            : null;
          if (!watchedNum) return;

          const cacheKey = `wl_ep_check:${movie.slug}`;
          try {
            const cachedRaw = sessionStorage.getItem(cacheKey);
            if (cachedRaw) {
              const cached = JSON.parse(cachedRaw);
              if (Date.now() - cached.ts < 30 * 60 * 1000) {
                if (cached.latestNum > watchedNum) results[movie.slug] = cached.latestNum;
                return;
              }
            }
          } catch {
            // ignore
          }

          try {
            const detail = await fetchMovieDetails(movie.source || apiSource || 'kkphim', movie.slug);
            const eps = detail?.servers?.[0]?.episodes || [];
            if (eps.length > 1) {
              const latestNum = eps.reduce((max, ep) => {
                const n = parseEpNum(ep.name) ?? parseEpNum(ep.slug) ?? 0;
                return n > max ? n : max;
              }, 0);
              sessionStorage.setItem(cacheKey, JSON.stringify({ latestNum, ts: Date.now() }));
              if (latestNum > watchedNum) {
                results[movie.slug] = latestNum;
              }
            }
          } catch {
            // ignore per-movie fetch errors
          }
        })
      );

      if (active) setNewEpMap(results);
    };

    checkUpdates();
    return () => {
      active = false;
    };
  }, [watchlist, watchHistory, apiSource]);

  const listCounts = useMemo(() => {
    const counts = { all: watchlist.length, weekend: 0, anime: 0, completed: 0 };
    watchlist.forEach((m) => {
      if (m.listTag && counts[m.listTag] !== undefined) {
        counts[m.listTag] += 1;
      }
    });
    return counts;
  }, [watchlist]);

  const filteredWatchlist = useMemo(() => {
    if (activeList === 'all') return watchlist;
    return watchlist.filter((m) => m.listTag === activeList);
  }, [watchlist, activeList]);

  const handleContextMenu = (e, movie) => {
    e.preventDefault();
    const menuWidth = 230;
    const menuHeight = 160;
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
            Các tác phẩm bạn đã lưu ({watchlist.length} phim). Phân loại theo bộ sưu tập và tự động báo tập mới khi phim cập nhật.
          </p>
        </div>
      </div>

      {watchlist.length > 0 && (
        <div className="watchlist-filter-bar" role="tablist" aria-label="Bộ sưu tập">
          {CURATED_LISTS.map((list) => (
            <button
              key={list.id}
              type="button"
              role="tab"
              aria-selected={activeList === list.id}
              className={`watchlist-filter-pill ${activeList === list.id ? 'active' : ''}`}
              onClick={() => setActiveList(list.id)}
            >
              <span>{list.label}</span>
              <span className="watchlist-filter-count">{listCounts[list.id] || 0}</span>
            </button>
          ))}
        </div>
      )}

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
      ) : filteredWatchlist.length === 0 ? (
        <div className="empty-state-editorial">
          <h3>Chưa có phim nào trong bộ sưu tập này</h3>
          <p>Bấm chọn thẻ phân loại nhỏ dưới mỗi poster ở tab &ldquo;Tất cả&rdquo; để thêm phim vào đây.</p>
          <button className="btn btn-secondary" onClick={() => setActiveList('all')}>
            Xem tất cả phim đã lưu
          </button>
        </div>
      ) : (
        <div className="grid-container">
          {filteredWatchlist.map((movie) => {
            const newEp = newEpMap[movie.slug];
            return (
              <div key={`${movie.source}-${movie.slug}`} className="history-card-wrapper">
                <MovieCard
                  movie={movie}
                  onClick={() => navigate(`/movie/${movie.source || apiSource}/${movie.slug}`)}
                  onContextMenu={(e) => handleContextMenu(e, movie)}
                />
                {newEp && (
                  <span className="watchlist-new-ep-badge" title={`Đã có Tập ${newEp}`}>
                    <Sparkles size={11} />
                    Tập mới · {newEp}
                  </span>
                )}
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
                {updateWatchlistTag && (
                  <div className="watchlist-card-tags" onClick={(e) => e.stopPropagation()}>
                    {CURATED_LISTS.filter((l) => l.id !== 'all').map((list) => {
                      const isTagged = movie.listTag === list.id;
                      return (
                        <button
                          key={list.id}
                          type="button"
                          className={`watchlist-mini-tag ${isTagged ? 'active' : ''}`}
                          onClick={() => updateWatchlistTag(movie, isTagged ? '' : list.id)}
                        >
                          {list.label}
                        </button>
                      );
                    })}
                  </div>
                )}
              </div>
            );
          })}
        </div>
      )}

      {contextMenu.visible && (
        <div
          className="custom-context-menu"
          style={{ top: contextMenu.y, left: contextMenu.x }}
          onClick={(e) => e.stopPropagation()}
        >
          {updateWatchlistTag &&
            CURATED_LISTS.filter((l) => l.id !== 'all').map((list) => (
              <button
                key={list.id}
                type="button"
                className="context-menu-item-btn"
                onClick={() => {
                  const isTagged = contextMenu.movie?.listTag === list.id;
                  updateWatchlistTag(contextMenu.movie, isTagged ? '' : list.id);
                  setContextMenu({ visible: false, x: 0, y: 0, movie: null });
                }}
              >
                <Tag size={14} />
                <span>
                  {contextMenu.movie?.listTag === list.id ? `Bỏ khỏi ${list.label}` : `Thêm vào ${list.label}`}
                </span>
              </button>
            ))}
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

import React, { useState, useEffect, useRef } from 'react';
import { Play, ChevronLeft, ChevronRight, Trophy } from 'lucide-react';
import { fetchMoviesByCategory } from '../services/api';

const RANKING_TABS = [
  { id: 'phim-le', label: 'Phim Lẻ', category: 'phim-le', genre: 'all' },
  { id: 'phim-bo', label: 'Phim Bộ', category: 'phim-bo', genre: 'all' },
  { id: 'hoat-hinh', label: 'Anime', category: 'hoat-hinh', genre: 'all' },
  { id: 'hanh-dong', label: 'Hành Động', category: 'phim-le', genre: 'hanh-dong' },
  { id: 'tinh-cam', label: 'Tình Cảm', category: 'phim-bo', genre: 'tinh-cam' },
  { id: 'co-trang', label: 'Cổ Trang', category: 'phim-bo', genre: 'co-trang' },
  { id: 'kinh-di', label: 'Kinh Dị', category: 'phim-le', genre: 'kinh-di' },
  { id: 'vien-tuong', label: 'Viễn Tưởng', category: 'phim-le', genre: 'vien-tuong' }
];

const rankingCache = new Map();

const GenreRankings = ({ apiSource = 'kkphim', onMovieSelect }) => {
  const availableTabs = RANKING_TABS;

  const [activeTabId, setActiveTabId] = useState('phim-le');
  const [movies, setMovies] = useState([]);
  const [loading, setLoading] = useState(true);
  const stripRef = useRef(null);

  useEffect(() => {
    if (!availableTabs.some((t) => t.id === activeTabId)) {
      setActiveTabId(availableTabs[0]?.id || 'phim-le');
    }
  }, [apiSource]);

  useEffect(() => {
    const tab = availableTabs.find((t) => t.id === activeTabId) || availableTabs[0];
    if (!tab) return;

    const cacheKey = `${apiSource}::${tab.id}`;
    if (rankingCache.has(cacheKey)) {
      setMovies(rankingCache.get(cacheKey));
      setLoading(false);
      if (stripRef.current) stripRef.current.scrollLeft = 0;
      return;
    }

    let active = true;
    const loadTop20 = async () => {
      try {
        setLoading(true);
        const page1 = await fetchMoviesByCategory(apiSource, tab.category, 1, tab.genre, 'Tất cả năm');
        let combined = Array.isArray(page1?.items) ? [...page1.items] : [];

        // Fetch page 2 if page 1 has fewer than 20 items
        if (combined.length < 20 && (page1?.pagination?.totalPages || 1) > 1) {
          try {
            const page2 = await fetchMoviesByCategory(apiSource, tab.category, 2, tab.genre, 'Tất cả năm');
            if (Array.isArray(page2?.items)) {
              const seen = new Set(combined.map((m) => m.slug));
              for (const item of page2.items) {
                if (!seen.has(item.slug)) {
                  seen.add(item.slug);
                  combined.push(item);
                }
              }
            }
          } catch {
            // Keep page 1 items if page 2 fails
          }
        }

        const top20 = combined.slice(0, 20);
        rankingCache.set(cacheKey, top20);

        if (active) {
          setMovies(top20);
          if (stripRef.current) stripRef.current.scrollLeft = 0;
        }
      } catch (err) {
        console.error('Failed to load genre rankings:', err);
        if (active) setMovies([]);
      } finally {
        if (active) setLoading(false);
      }
    };

    loadTop20();
    return () => {
      active = false;
    };
  }, [apiSource, activeTabId]);

  const handleScrollStrip = (direction) => {
    if (!stripRef.current) return;
    const { scrollLeft, clientWidth } = stripRef.current;
    const delta = Math.max(clientWidth * 0.78, 320);
    stripRef.current.scrollTo({
      left: direction === 'left' ? scrollLeft - delta : scrollLeft + delta,
      behavior: 'smooth'
    });
  };

  const top3 = movies.slice(0, 3);
  const rest = movies.slice(3, 20);
  const padRank = (n) => String(n).padStart(2, '0');

  return (
    <section className="rankings-section">
      {/* Header & Genre Tabs */}
      <div className="rankings-header">
        <div className="rankings-title-group">
          <span className="section-eyebrow">
            <Trophy size={12} style={{ display: 'inline', marginRight: '6px', verticalAlign: '-1px' }} />
            Bảng xếp hạng tuyển chọn
          </span>
          <h2 className="section-title-premium">Top 20 Theo Thể Loại</h2>
        </div>

        <div className="rankings-tabs-scroll" role="tablist" aria-label="Chọn thể loại bảng xếp hạng">
          {availableTabs.map((tab) => (
            <button
              key={tab.id}
              type="button"
              role="tab"
              aria-selected={activeTabId === tab.id}
              className={`ranking-tab-pill ${activeTabId === tab.id ? 'active' : ''}`}
              onClick={() => setActiveTabId(tab.id)}
            >
              {tab.label}
            </button>
          ))}
        </div>
      </div>

      {loading ? (
        <div className="rankings-loading">
          <div className="spinner" />
          <span>Đang tổng hợp Top 20...</span>
        </div>
      ) : movies.length === 0 ? (
        <div className="rankings-empty">Chưa có dữ liệu bảng xếp hạng cho thể loại này.</div>
      ) : (
        <div className="rankings-body">
          {/* Top 3 Spotlight Podium */}
          <div className="rankings-podium">
            {top3.map((movie, idx) => {
              const rank = idx + 1;
              return (
                <article
                  key={`${movie.source || apiSource}-${movie.slug}`}
                  className={`podium-card rank-${rank}`}
                  onClick={() => onMovieSelect(movie)}
                >
                  <div className="podium-poster-wrap">
                    <img
                      src={movie.posterUrl || movie.thumbUrl || 'https://placehold.co/300x450?text=No+Poster'}
                      alt={movie.name}
                      loading="lazy"
                      decoding="async"
                      className="podium-poster"
                      onError={(e) => {
                        e.target.src = 'https://placehold.co/300x450?text=No+Poster';
                      }}
                    />
                    <div className="podium-play-overlay">
                      <div className="card-play-circle">
                        <Play size={16} fill="currentColor" />
                      </div>
                    </div>
                  </div>

                  <div className="podium-info">
                    <div className="podium-rank-row">
                      <span className={`podium-rank-num rank-${rank}`}>{padRank(rank)}</span>
                      <span className="podium-rank-label">
                        {rank === 1 ? 'Quán quân' : rank === 2 ? 'Á quân' : 'Hạng ba'}
                      </span>
                    </div>

                    <h3 className="podium-title" title={movie.name}>{movie.name}</h3>
                    {movie.originName && (
                      <div className="podium-origin" title={movie.originName}>{movie.originName}</div>
                    )}

                    <div className="podium-meta">
                      {movie.quality && <span className="podium-badge-gold">{movie.quality}</span>}
                      <span>{movie.year || '2026'}</span>
                      {movie.lang && (
                        <>
                          <span className="card-meta-sep">·</span>
                          <span>{movie.lang}</span>
                        </>
                      )}
                    </div>
                  </div>
                </article>
              );
            })}
          </div>

          {/* Ranks #04 - #20 Horizontal Scroll Strip */}
          {rest.length > 0 && (
            <div className="rankings-rest-block">
              <div className="rankings-rest-header">
                <span className="rankings-rest-label">Hạng 04 — {padRank(movies.length)}</span>
                <div className="section-row-controls">
                  <button
                    type="button"
                    className="btn-scroll-inline"
                    onClick={() => handleScrollStrip('left')}
                    aria-label="Cuộn bảng xếp hạng sang trái"
                  >
                    <ChevronLeft size={17} />
                  </button>
                  <button
                    type="button"
                    className="btn-scroll-inline"
                    onClick={() => handleScrollStrip('right')}
                    aria-label="Cuộn bảng xếp hạng sang phải"
                  >
                    <ChevronRight size={17} />
                  </button>
                </div>
              </div>

              <div className="rankings-strip" ref={stripRef}>
                {rest.map((movie, idx) => {
                  const rank = idx + 4;
                  return (
                    <article
                      key={`${movie.source || apiSource}-${movie.slug}`}
                      className="ranked-strip-card"
                      onClick={() => onMovieSelect(movie)}
                    >
                      <div className="ranked-poster-stage">
                        <span className="ranked-big-num" aria-hidden="true">
                          {padRank(rank)}
                        </span>
                        <div className="ranked-poster-box">
                          <img
                            src={movie.posterUrl || movie.thumbUrl || 'https://placehold.co/300x450?text=No+Poster'}
                            alt={movie.name}
                            loading="lazy"
                            decoding="async"
                            className="ranked-poster-img"
                            onError={(e) => {
                              e.target.src = 'https://placehold.co/300x450?text=No+Poster';
                            }}
                          />
                          {movie.quality && (
                            <span className="ranked-quality-tag">{movie.quality}</span>
                          )}
                          <div className="card-play-overlay">
                            <div className="card-play-circle">
                              <Play size={16} fill="currentColor" />
                            </div>
                          </div>
                        </div>
                      </div>

                      <div className="ranked-caption">
                        <h3 className="card-title-premium" title={movie.name}>{movie.name}</h3>
                        <div className="card-meta-premium">
                          <span>{movie.year || '2026'}</span>
                          {movie.lang && (
                            <>
                              <span className="card-meta-sep">·</span>
                              <span>{movie.lang}</span>
                            </>
                          )}
                        </div>
                      </div>
                    </article>
                  );
                })}
              </div>
            </div>
          )}
        </div>
      )}
    </section>
  );
};

export default GenreRankings;

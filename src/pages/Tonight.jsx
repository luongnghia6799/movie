import React, { useState, useEffect, useRef, useCallback } from 'react';
import { useNavigate } from 'react-router-dom';
import {
  Sparkles,
  Dices,
  Layers,
  X,
  Heart,
  Play,
  RotateCcw,
  RefreshCw,
  Check,
  Loader2,
  Clock,
  Flame
} from 'lucide-react';
import { fetchMoviesByCategory, fetchMoviesByGenre, fetchMovies } from '../services/api';

const MOODS = [
  { id: 'any', label: 'Ngẫu nhiên', genre: '' },
  { id: 'laugh', label: 'Muốn cười', genre: 'hai-huoc' },
  { id: 'action', label: 'Hành động', genre: 'hanh-dong' },
  { id: 'chill', label: 'Lãng mạn', genre: 'tinh-cam' },
  { id: 'mind', label: 'Hack não', genre: 'bi-an' },
  { id: 'scary', label: 'Kinh dị', genre: 'kinh-di' },
  { id: 'anime', label: 'Anime', genre: 'hoat-hinh' },
  { id: 'scifi', label: 'Viễn tưởng', genre: 'vien-tuong' }
];

const TIME_MODES = [
  { id: 'any', label: 'Mọi thời lượng' },
  { id: 'quick', label: 'Gọn 1 tập (Phim lẻ)' },
  { id: 'binge', label: 'Cày dài (Phim bộ)' },
  { id: 'fresh', label: 'Mới 2025–2026' }
];

const shuffleArray = (arr) => {
  const copy = [...arr];
  for (let i = copy.length - 1; i > 0; i--) {
    const j = Math.floor(Math.random() * (i + 1));
    [copy[i], copy[j]] = [copy[j], copy[i]];
  }
  return copy;
};

const Tonight = ({ apiSource = 'kkphim', watchlist = [], watchHistory = [], toggleWatchlist }) => {
  const navigate = useNavigate();

  const [mode, setMode] = useState('swipe'); // 'swipe' | 'roulette'
  const [selectedMood, setSelectedMood] = useState('any');
  const [selectedTime, setSelectedTime] = useState('any');
  const [pageSeed, setPageSeed] = useState(1);

  const [deck, setDeck] = useState([]);
  const [currentIdx, setCurrentIdx] = useState(0);
  const [historyStack, setHistoryStack] = useState([]); // for Undo
  const [savedToast, setSavedToast] = useState('');
  const [loading, setLoading] = useState(true);

  // Swipe drag state (minimal updates + ref for silky 60/120fps on iPad & PC)
  const [dragOffset, setDragOffset] = useState({ x: 0, y: 0, dragging: false });
  const [flyOutDir, setFlyOutDir] = useState(null); // 'left' | 'right' | null
  const dragStartRef = useRef({ active: false, x: 0, y: 0 });
  const toastTimerRef = useRef(null);

  // Roulette state
  const [isSpinning, setIsSpinning] = useState(false);
  const [rouletteIdx, setRouletteIdx] = useState(0);
  const [winnerMovie, setWinnerMovie] = useState(null);
  const spinTimerRef = useRef(null);

  const showToast = useCallback((msg) => {
    setSavedToast(msg);
    if (toastTimerRef.current) clearTimeout(toastTimerRef.current);
    toastTimerRef.current = setTimeout(() => setSavedToast(''), 2000);
  }, []);

  useEffect(() => {
    return () => {
      if (toastTimerRef.current) clearTimeout(toastTimerRef.current);
      if (spinTimerRef.current) clearTimeout(spinTimerRef.current);
    };
  }, []);

  // Load curated deck matching Mood + Time criteria (excluding already-watched movies)
  useEffect(() => {
    let active = true;
    const loadDeck = async () => {
      setLoading(true);
      setWinnerMovie(null);
      setFlyOutDir(null);
      setDragOffset({ x: 0, y: 0, dragging: false });

      try {
        const moodObj = MOODS.find((m) => m.id === selectedMood) || MOODS[0];
        const yearFilter = selectedTime === 'fresh' ? '2025' : '';
        let res = null;

        if (selectedTime === 'quick') {
          res = await fetchMoviesByCategory(apiSource, 'phim-le', pageSeed, moodObj.genre, '');
        } else if (selectedTime === 'binge') {
          const catSlug = moodObj.genre === 'hoat-hinh' ? 'hoat-hinh' : 'phim-bo';
          const genreArg = moodObj.genre === 'hoat-hinh' ? '' : moodObj.genre;
          res = await fetchMoviesByCategory(apiSource, catSlug, pageSeed, genreArg, '');
        } else if (moodObj.genre) {
          res = await fetchMoviesByGenre(apiSource, moodObj.genre, pageSeed, yearFilter);
        } else {
          res = await fetchMovies(apiSource, pageSeed);
        }

        if (!active) return;

        const watchedSlugs = new Set(watchHistory.map((w) => w.slug));
        let items = (res?.items || []).filter((m) => m?.slug && !watchedSlugs.has(m.slug));
        if (items.length < 4 && res?.items?.length) {
          items = res.items;
        }
        const shuffled = shuffleArray(items);
        setDeck(shuffled);
        setCurrentIdx(0);
        setHistoryStack([]);
        setRouletteIdx(0);
      } catch (err) {
        console.error('Error loading Tonight deck:', err);
        if (active) setDeck([]);
      } finally {
        if (active) setLoading(false);
      }
    };

    loadDeck();
    return () => {
      active = false;
    };
  }, [apiSource, selectedMood, selectedTime, pageSeed]);

  const activeMovie = deck[currentIdx] || null;
  const nextMovies = deck.slice(currentIdx + 1, currentIdx + 3);

  const isMovieSaved = useCallback(
    (movie) =>
      Boolean(
        movie &&
          watchlist.some(
            (w) => w.slug === movie.slug && (w.source === movie.source || !w.source || !movie.source)
          )
      ),
    [watchlist]
  );

  const commitSwipe = useCallback(
    (dir) => {
      if (!activeMovie || flyOutDir) return;
      setFlyOutDir(dir);

      if (dir === 'right') {
        if (!isMovieSaved(activeMovie) && toggleWatchlist) {
          toggleWatchlist(activeMovie);
        }
        showToast(`Đã lưu "${activeMovie.name}" vào Yêu thích`);
      }

      setTimeout(() => {
        setHistoryStack((prev) => [...prev, { idx: currentIdx, dir }]);
        setCurrentIdx((prev) => prev + 1);
        setFlyOutDir(null);
        setDragOffset({ x: 0, y: 0, dragging: false });
      }, 220);
    },
    [activeMovie, flyOutDir, currentIdx, isMovieSaved, toggleWatchlist, showToast]
  );

  const handleUndo = useCallback(() => {
    if (historyStack.length === 0 || flyOutDir) return;
    const last = historyStack[historyStack.length - 1];
    setHistoryStack((prev) => prev.slice(0, -1));
    setCurrentIdx(last.idx);
  }, [historyStack, flyOutDir]);

  // PC Keyboard shortcuts in Swipe mode
  useEffect(() => {
    if (mode !== 'swipe' || !activeMovie) return;
    const onKeyDown = (e) => {
      const tag = e.target?.tagName;
      if (tag === 'INPUT' || tag === 'TEXTAREA') return;
      if (e.key === 'ArrowLeft') {
        e.preventDefault();
        commitSwipe('left');
      } else if (e.key === 'ArrowRight') {
        e.preventDefault();
        commitSwipe('right');
      } else if (e.key === 'Enter') {
        e.preventDefault();
        navigate(`/movie/${activeMovie.source || apiSource}/${activeMovie.slug}`);
      } else if (e.key.toLowerCase() === 'z') {
        e.preventDefault();
        handleUndo();
      }
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [mode, activeMovie, commitSwipe, handleUndo, navigate, apiSource]);

  // Pointer drag handlers for top card (works identically with touch on iPad/iPhone & mouse on PC)
  const handlePointerDown = (e) => {
    if (flyOutDir) return;
    if (e.button !== undefined && e.button !== 0) return;
    dragStartRef.current = { active: true, x: e.clientX, y: e.clientY };
    e.currentTarget.setPointerCapture?.(e.pointerId);
    setDragOffset({ x: 0, y: 0, dragging: true });
  };

  const handlePointerMove = (e) => {
    if (!dragStartRef.current.active) return;
    const dx = e.clientX - dragStartRef.current.x;
    const dy = (e.clientY - dragStartRef.current.y) * 0.25;
    setDragOffset({ x: dx, y: dy, dragging: true });
  };

  const handlePointerUp = () => {
    if (!dragStartRef.current.active) return;
    dragStartRef.current.active = false;
    if (dragOffset.x > 95) {
      commitSwipe('right');
    } else if (dragOffset.x < -95) {
      commitSwipe('left');
    } else {
      setDragOffset({ x: 0, y: 0, dragging: false });
    }
  };

  // Roulette decelerating spin
  const handleSpinRoulette = () => {
    if (isSpinning || deck.length === 0) return;
    setIsSpinning(true);
    setWinnerMovie(null);

    const totalSteps = 18 + Math.floor(Math.random() * 10);
    let step = 0;
    let idx = rouletteIdx;

    const tick = () => {
      idx = (idx + 1) % deck.length;
      setRouletteIdx(idx);
      step += 1;

      if (step >= totalSteps) {
        setIsSpinning(false);
        setWinnerMovie(deck[idx]);
        return;
      }

      // Smooth deceleration curve: fast start (55ms) -> dramatic slow landing (260ms)
      const progress = step / totalSteps;
      const delay = Math.round(55 + progress * progress * 220);
      spinTimerRef.current = setTimeout(tick, delay);
    };

    tick();
  };

  const handleReloadDeck = () => {
    setPageSeed((prev) => (prev >= 5 ? 1 : prev + 1));
  };

  const rouletteCard = deck[rouletteIdx] || deck[0] || null;
  const swipeRatio = Math.min(1, Math.abs(dragOffset.x) / 110);
  const swipeRotation = dragOffset.x * 0.055;

  const topCardTransform =
    flyOutDir === 'right'
      ? 'translate3d(420px, -24px, 0) rotate(18deg)'
      : flyOutDir === 'left'
        ? 'translate3d(-420px, -24px, 0) rotate(-18deg)'
        : `translate3d(${dragOffset.x}px, ${dragOffset.y}px, 0) rotate(${swipeRotation}deg)`;

  return (
    <div className="page-wrapper fade-in tonight-page">
      {/* Header + Mode Switcher */}
      <div className="tonight-header">
        <div>
          <span className="page-eyebrow">
            <Sparkles size={12} style={{ verticalAlign: '-1px', marginRight: '6px' }} />
            Gợi ý tức thì
          </span>
          <h1 className="page-title">Tối nay xem gì?</h1>
          <p className="page-subtitle">
            Chọn nhanh tâm trạng & thời gian rảnh — quẹt phải để lưu, quẹt trái bỏ qua, hoặc quay chốt đơn ngay 1 bộ.
          </p>
        </div>

        <div className="tonight-mode-seg" role="tablist" aria-label="Chế độ chọn phim">
          <button
            type="button"
            role="tab"
            aria-selected={mode === 'swipe'}
            className={`tonight-mode-btn ${mode === 'swipe' ? 'active' : ''}`}
            onClick={() => setMode('swipe')}
          >
            <Layers size={15} />
            <span>Quẹt bài</span>
          </button>
          <button
            type="button"
            role="tab"
            aria-selected={mode === 'roulette'}
            className={`tonight-mode-btn ${mode === 'roulette' ? 'active' : ''}`}
            onClick={() => setMode('roulette')}
          >
            <Dices size={15} />
            <span>Quay chốt đơn</span>
          </button>
        </div>
      </div>

      {/* Compact Mood + Time Filter Strip */}
      <div className="tonight-filters">
        <div className="tonight-filter-group">
          <span className="tonight-filter-label">
            <Flame size={12} /> Tâm trạng
          </span>
          <div className="tonight-pills-row">
            {MOODS.map((m) => (
              <button
                key={m.id}
                type="button"
                className={`tonight-pill ${selectedMood === m.id ? 'active' : ''}`}
                onClick={() => {
                  setSelectedMood(m.id);
                  setPageSeed(1);
                }}
              >
                {m.label}
              </button>
            ))}
          </div>
        </div>

        <div className="tonight-filter-group">
          <span className="tonight-filter-label">
            <Clock size={12} /> Thời gian
          </span>
          <div className="tonight-pills-row">
            {TIME_MODES.map((t) => (
              <button
                key={t.id}
                type="button"
                className={`tonight-pill ${selectedTime === t.id ? 'active' : ''}`}
                onClick={() => {
                  setSelectedTime(t.id);
                  setPageSeed(1);
                }}
              >
                {t.label}
              </button>
            ))}
          </div>
        </div>
      </div>

      {/* Saved Toast */}
      {savedToast && (
        <div className="tonight-toast" role="status">
          <Check size={14} />
          <span>{savedToast}</span>
        </div>
      )}

      {/* Main Interactive Stage */}
      {loading ? (
        <div className="tonight-stage-empty">
          <Loader2 size={30} className="search-spinner" />
          <p>Đang xào bài chọn phim hợp gu bạn...</p>
        </div>
      ) : deck.length === 0 ? (
        <div className="tonight-stage-empty">
          <h3>Chưa tìm thấy phim khớp bộ lọc này</h3>
          <p>Thử đổi sang tâm trạng hoặc thời lượng khác nhé.</p>
          <button
            type="button"
            className="btn btn-primary"
            onClick={() => {
              setSelectedMood('any');
              setSelectedTime('any');
            }}
          >
            Đặt lại bộ lọc
          </button>
        </div>
      ) : mode === 'swipe' ? (
        /* ================= SWIPE DECK MODE ================= */
        <div className="tonight-swipe-stage">
          {activeMovie ? (
            <>
              <div className="tonight-deck-stack">
                {/* Background stacked cards for depth */}
                {nextMovies
                  .slice()
                  .reverse()
                  .map((m, idx) => {
                    const depth = nextMovies.length - idx;
                    return (
                      <div
                        key={m.slug}
                        className="tonight-card tonight-card-back"
                        style={{
                          transform: `translate3d(0, ${depth * 10}px, 0) scale(${1 - depth * 0.045})`,
                          opacity: 1 - depth * 0.22,
                          zIndex: 10 - depth
                        }}
                      >
                        <img
                          src={m.posterUrl || m.thumbUrl}
                          alt={m.name}
                          className="tonight-card-img"
                          draggable={false}
                        />
                      </div>
                    );
                  })}

                {/* Active Draggable Top Card */}
                <div
                  key={activeMovie.slug}
                  className={`tonight-card tonight-card-top ${dragOffset.dragging ? 'dragging' : ''} ${flyOutDir ? `fly-${flyOutDir}` : ''}`}
                  style={{
                    transform: topCardTransform,
                    opacity: flyOutDir ? 0 : 1,
                    zIndex: 20
                  }}
                  onPointerDown={handlePointerDown}
                  onPointerMove={handlePointerMove}
                  onPointerUp={handlePointerUp}
                  onPointerCancel={handlePointerUp}
                >
                  <img
                    src={activeMovie.posterUrl || activeMovie.thumbUrl}
                    alt={activeMovie.name}
                    className="tonight-card-img"
                    draggable={false}
                    onError={(e) => {
                      e.target.src = 'https://placehold.co/360x540?text=No+Poster';
                    }}
                  />
                  <div className="tonight-card-scrim" />

                  {/* Swipe Right Stamp */}
                  {(dragOffset.x > 24 || flyOutDir === 'right') && (
                    <div
                      className="tonight-stamp save"
                      style={{ opacity: flyOutDir === 'right' ? 1 : swipeRatio }}
                    >
                      LƯU ♥
                    </div>
                  )}

                  {/* Swipe Left Stamp */}
                  {(dragOffset.x < -24 || flyOutDir === 'left') && (
                    <div
                      className="tonight-stamp skip"
                      style={{ opacity: flyOutDir === 'left' ? 1 : swipeRatio }}
                    >
                      BỎ QUA
                    </div>
                  )}

                  <div className="tonight-card-badges">
                    {activeMovie.quality && (
                      <span className="tonight-badge gold">{activeMovie.quality}</span>
                    )}
                    {activeMovie.year && (
                      <span className="tonight-badge">{activeMovie.year}</span>
                    )}
                    {activeMovie.lang && (
                      <span className="tonight-badge">{activeMovie.lang}</span>
                    )}
                  </div>

                  <div className="tonight-card-caption">
                    <h2 className="tonight-card-title">{activeMovie.name}</h2>
                    {activeMovie.originName && activeMovie.originName !== activeMovie.name && (
                      <p className="tonight-card-origin">{activeMovie.originName}</p>
                    )}
                    <div className="tonight-card-counter">
                      Lá {currentIdx + 1} / {deck.length}
                    </div>
                  </div>
                </div>
              </div>

              {/* Action Buttons */}
              <div className="tonight-actions">
                <button
                  type="button"
                  className="tonight-act-btn mini"
                  onClick={handleUndo}
                  disabled={historyStack.length === 0}
                  title="Hoàn tác (Z)"
                  aria-label="Hoàn tác"
                >
                  <RotateCcw size={17} />
                </button>

                <button
                  type="button"
                  className="tonight-act-btn skip"
                  onClick={() => commitSwipe('left')}
                  title="Bỏ qua (←)"
                  aria-label="Bỏ qua"
                >
                  <X size={22} />
                </button>

                <button
                  type="button"
                  className="tonight-act-btn play"
                  onClick={() =>
                    navigate(`/movie/${activeMovie.source || apiSource}/${activeMovie.slug}`)
                  }
                  title="Xem phim ngay (Enter)"
                >
                  <Play size={18} fill="currentColor" />
                  <span>Xem ngay</span>
                </button>

                <button
                  type="button"
                  className="tonight-act-btn save"
                  onClick={() => commitSwipe('right')}
                  title="Lưu vào Yêu thích (→)"
                  aria-label="Lưu vào Yêu thích"
                >
                  <Heart size={20} fill={isMovieSaved(activeMovie) ? 'currentColor' : 'none'} />
                </button>

                <button
                  type="button"
                  className="tonight-act-btn mini"
                  onClick={handleReloadDeck}
                  title="Đổi bộ bài mới"
                  aria-label="Đổi bộ bài mới"
                >
                  <RefreshCw size={16} />
                </button>
              </div>

              <p className="tonight-hint">
                Kéo sang phải để lưu · Kéo sang trái để bỏ qua · Phím ← / → / Enter trên PC
              </p>
            </>
          ) : (
            <div className="tonight-stage-empty">
              <h3>Bạn đã lướt hết bộ bài này!</h3>
              <p>Bấm rút bộ phim mới để khám phá thêm các lựa chọn khác.</p>
              <button type="button" className="btn btn-primary" onClick={handleReloadDeck}>
                <RefreshCw size={15} />
                <span>Rút bộ bài mới</span>
              </button>
            </div>
          )}
        </div>
      ) : (
        /* ================= ROULETTE MODE ================= */
        <div className="tonight-roulette-stage">
          {rouletteCard && (
            <div
              className={`tonight-roulette-card ${isSpinning ? 'spinning' : ''} ${winnerMovie ? 'winner' : ''}`}
              onClick={() => {
                if (!isSpinning) {
                  navigate(`/movie/${rouletteCard.source || apiSource}/${rouletteCard.slug}`);
                }
              }}
            >
              <div className="tonight-roulette-poster-wrap">
                <img
                  src={rouletteCard.posterUrl || rouletteCard.thumbUrl}
                  alt={rouletteCard.name}
                  className="tonight-roulette-img"
                  draggable={false}
                />
                {winnerMovie && (
                  <span className="tonight-winner-ribbon">
                    <Sparkles size={12} /> Chốt đơn tối nay
                  </span>
                )}
              </div>

              <div className="tonight-roulette-info">
                <span className="panel-eyebrow">
                  {isSpinning
                    ? 'Đang quay chọn phim...'
                    : winnerMovie
                      ? 'Lựa chọn dành cho bạn'
                      : 'Sẵn sàng quay'}
                </span>
                <h2 className="tonight-roulette-title">{rouletteCard.name}</h2>
                {rouletteCard.originName && rouletteCard.originName !== rouletteCard.name && (
                  <p className="tonight-roulette-origin">{rouletteCard.originName}</p>
                )}
                <div className="tonight-roulette-meta">
                  {rouletteCard.quality && (
                    <span className="tonight-badge gold">{rouletteCard.quality}</span>
                  )}
                  {rouletteCard.year && (
                    <span className="tonight-badge">{rouletteCard.year}</span>
                  )}
                  {rouletteCard.lang && (
                    <span className="tonight-badge">{rouletteCard.lang}</span>
                  )}
                </div>

                <div className="tonight-roulette-btns" onClick={(e) => e.stopPropagation()}>
                  <button
                    type="button"
                    className="btn btn-primary"
                    onClick={handleSpinRoulette}
                    disabled={isSpinning}
                  >
                    <Dices size={16} />
                    <span>{isSpinning ? 'Đang quay...' : winnerMovie ? 'Quay bộ khác' : 'Quay chốt đơn'}</span>
                  </button>

                  {!isSpinning && (
                    <>
                      <button
                        type="button"
                        className="btn btn-secondary"
                        onClick={() =>
                          navigate(
                            `/movie/${rouletteCard.source || apiSource}/${rouletteCard.slug}`
                          )
                        }
                      >
                        <Play size={15} fill="currentColor" />
                        <span>Xem ngay</span>
                      </button>

                      {toggleWatchlist && (
                        <button
                          type="button"
                          className="btn btn-secondary"
                          onClick={() => {
                            toggleWatchlist(rouletteCard);
                            showToast(
                              isMovieSaved(rouletteCard)
                                ? 'Đã gỡ khỏi Yêu thích'
                                : `Đã lưu "${rouletteCard.name}"`
                            );
                          }}
                        >
                          <Heart
                            size={15}
                            fill={isMovieSaved(rouletteCard) ? 'currentColor' : 'none'}
                          />
                          <span>{isMovieSaved(rouletteCard) ? 'Đã lưu' : 'Lưu'}</span>
                        </button>
                      )}
                    </>
                  )}
                </div>
              </div>
            </div>
          )}
        </div>
      )}
    </div>
  );
};

export default Tonight;

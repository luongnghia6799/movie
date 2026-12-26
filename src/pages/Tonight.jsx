import React, { useState, useEffect, useRef, useCallback, useMemo } from 'react';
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

const REEL_ITEM_WIDTH = 152; // 140px card + 12px gap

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
  const [historyStack, setHistoryStack] = useState([]);
  const [savedToast, setSavedToast] = useState('');
  const [loading, setLoading] = useState(true);

  // 100% Ref-driven 120fps Swipe Physics (ZERO React re-renders during drag!)
  const topCardRef = useRef(null);
  const saveStampRef = useRef(null);
  const skipStampRef = useRef(null);
  const dragRef = useRef({ active: false, startX: 0, startY: 0, dx: 0, dy: 0, rafId: 0 });
  const isAnimatingOutRef = useRef(false);
  const toastTimerRef = useRef(null);

  // Hardware-accelerated single-transition CSS Slot Reel Roulette (0 React re-renders during spin!)
  const reelTrackRef = useRef(null);
  const reelViewportRef = useRef(null);
  const [isSpinning, setIsSpinning] = useState(false);
  const [winnerMovie, setWinnerMovie] = useState(null);
  const spinEndTimerRef = useRef(null);
  const currentReelIndexRef = useRef(0);

  const showToast = useCallback((msg) => {
    setSavedToast(msg);
    if (toastTimerRef.current) clearTimeout(toastTimerRef.current);
    toastTimerRef.current = setTimeout(() => setSavedToast(''), 2000);
  }, []);

  useEffect(() => {
    return () => {
      if (toastTimerRef.current) clearTimeout(toastTimerRef.current);
      if (spinEndTimerRef.current) clearTimeout(spinEndTimerRef.current);
      if (dragRef.current.rafId) cancelAnimationFrame(dragRef.current.rafId);
    };
  }, []);

  // Load curated deck matching Mood + Time criteria
  useEffect(() => {
    let active = true;
    const loadDeck = async () => {
      setLoading(true);
      setWinnerMovie(null);
      setIsSpinning(false);
      isAnimatingOutRef.current = false;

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
        currentReelIndexRef.current = 0;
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

  // Repeat deck 4x for seamless long horizontal GPU slot reel
  const reelItems = useMemo(() => {
    if (deck.length === 0) return [];
    const base = deck.slice(0, 14);
    return [...base, ...base, ...base, ...base];
  }, [deck]);

  // Center initial reel position cleanly when entering Roulette mode
  useEffect(() => {
    if (mode !== 'roulette' || reelItems.length === 0) return;
    requestAnimationFrame(() => {
      const track = reelTrackRef.current;
      const viewport = reelViewportRef.current;
      if (!track || !viewport) return;
      const centerOffset = viewport.clientWidth / 2 - 70;
      const startIdx = Math.min(2, reelItems.length - 1);
      currentReelIndexRef.current = startIdx;
      track.style.transition = 'none';
      track.style.transform = `translate3d(${centerOffset - startIdx * REEL_ITEM_WIDTH}px, 0, 0)`;
    });
  }, [mode, reelItems]);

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

  // Reset top card DOM transform whenever currentIdx changes
  useEffect(() => {
    isAnimatingOutRef.current = false;
    if (topCardRef.current) {
      topCardRef.current.style.transition = 'none';
      topCardRef.current.style.transform = 'translate3d(0, 0, 0) rotate(0deg)';
      topCardRef.current.style.opacity = '1';
    }
    if (saveStampRef.current) saveStampRef.current.style.opacity = '0';
    if (skipStampRef.current) skipStampRef.current.style.opacity = '0';
  }, [currentIdx, deck]);

  const commitSwipe = useCallback(
    (dir) => {
      if (!activeMovie || isAnimatingOutRef.current) return;
      isAnimatingOutRef.current = true;

      const card = topCardRef.current;
      if (card) {
        card.style.transition = 'transform 0.24s cubic-bezier(0.22, 1, 0.36, 1), opacity 0.22s ease';
        card.style.transform =
          dir === 'right'
            ? 'translate3d(440px, -18px, 0) rotate(16deg)'
            : 'translate3d(-440px, -18px, 0) rotate(-16deg)';
        card.style.opacity = '0';
      }
      if (dir === 'right' && saveStampRef.current) saveStampRef.current.style.opacity = '1';
      if (dir === 'left' && skipStampRef.current) skipStampRef.current.style.opacity = '1';

      if (dir === 'right') {
        if (!isMovieSaved(activeMovie) && toggleWatchlist) {
          toggleWatchlist(activeMovie);
        }
        showToast(`Đã lưu "${activeMovie.name}" vào Yêu thích`);
      }

      setTimeout(() => {
        setHistoryStack((prev) => [...prev, { idx: currentIdx, dir }]);
        setCurrentIdx((prev) => prev + 1);
      }, 220);
    },
    [activeMovie, currentIdx, isMovieSaved, toggleWatchlist, showToast]
  );

  const handleUndo = useCallback(() => {
    if (historyStack.length === 0 || isAnimatingOutRef.current) return;
    const last = historyStack[historyStack.length - 1];
    setHistoryStack((prev) => prev.slice(0, -1));
    setCurrentIdx(last.idx);
  }, [historyStack]);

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

  // Pure DOM-ref Pointer Drag Handlers (0 React re-renders -> locked 60/120fps on iPad & PC!)
  const handlePointerDown = (e) => {
    if (isAnimatingOutRef.current) return;
    if (e.button !== undefined && e.button !== 0) return;
    dragRef.current = { active: true, startX: e.clientX, startY: e.clientY, dx: 0, dy: 0, rafId: 0 };
    e.currentTarget.setPointerCapture?.(e.pointerId);
    if (topCardRef.current) {
      topCardRef.current.style.transition = 'none';
    }
  };

  const handlePointerMove = (e) => {
    const d = dragRef.current;
    if (!d.active) return;
    d.dx = e.clientX - d.startX;
    d.dy = (e.clientY - d.startY) * 0.22;

    if (!d.rafId) {
      d.rafId = requestAnimationFrame(() => {
        d.rafId = 0;
        const card = topCardRef.current;
        if (!card) return;
        const rot = d.dx * 0.05;
        card.style.transform = `translate3d(${d.dx}px, ${d.dy}px, 0) rotate(${rot}deg)`;

        const ratio = Math.min(1, Math.max(0, (Math.abs(d.dx) - 20) / 90));
        if (saveStampRef.current) saveStampRef.current.style.opacity = d.dx > 20 ? String(ratio) : '0';
        if (skipStampRef.current) skipStampRef.current.style.opacity = d.dx < -20 ? String(ratio) : '0';
      });
    }
  };

  const handlePointerUp = () => {
    const d = dragRef.current;
    if (!d.active) return;
    d.active = false;
    if (d.rafId) {
      cancelAnimationFrame(d.rafId);
      d.rafId = 0;
    }

    if (d.dx > 92) {
      commitSwipe('right');
    } else if (d.dx < -92) {
      commitSwipe('left');
    } else {
      // Silky spring-back to center
      if (topCardRef.current) {
        topCardRef.current.style.transition = 'transform 0.28s cubic-bezier(0.16, 1, 0.3, 1)';
        topCardRef.current.style.transform = 'translate3d(0, 0, 0) rotate(0deg)';
      }
      if (saveStampRef.current) saveStampRef.current.style.opacity = '0';
      if (skipStampRef.current) skipStampRef.current.style.opacity = '0';
    }
  };

  // Single GPU-composited CSS translate3d Slot Reel spin (ZERO React re-renders during spin!)
  const handleSpinRoulette = () => {
    if (isSpinning || reelItems.length < 4) return;
    const track = reelTrackRef.current;
    const viewport = reelViewportRef.current;
    if (!track || !viewport) return;

    const baseLen = Math.min(deck.length, 14);
    const centerOffset = viewport.clientWidth / 2 - 70;

    // Reset silently into first copy so we always have 2+ full loops of runway ahead
    const resetIdx = currentReelIndexRef.current % baseLen;
    track.style.transition = 'none';
    track.style.transform = `translate3d(${centerOffset - resetIdx * REEL_ITEM_WIDTH}px, 0, 0)`;
    // Force single layout flush before starting GPU transition
    void track.offsetWidth;

    // Pick a random winner 2 full loops ahead
    const randomOffset = Math.floor(Math.random() * baseLen);
    const targetIdx = baseLen * 2 + randomOffset;
    currentReelIndexRef.current = targetIdx;

    setIsSpinning(true);
    setWinnerMovie(null);

    track.style.transition = 'transform 2.1s cubic-bezier(0.1, 0.88, 0.16, 1)';
    track.style.transform = `translate3d(${centerOffset - targetIdx * REEL_ITEM_WIDTH}px, 0, 0)`;

    if (spinEndTimerRef.current) clearTimeout(spinEndTimerRef.current);
    spinEndTimerRef.current = setTimeout(() => {
      setIsSpinning(false);
      setWinnerMovie(reelItems[targetIdx]);
    }, 2150);
  };

  const handleReloadDeck = () => {
    setPageSeed((prev) => (prev >= 5 ? 1 : prev + 1));
  };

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
        /* ================= 120FPS REF-DRIVEN SWIPE DECK ================= */
        <div className="tonight-swipe-stage">
          {activeMovie ? (
            <>
              <div className="tonight-deck-stack">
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
                          opacity: 1 - depth * 0.24,
                          zIndex: 10 - depth
                        }}
                      >
                        <img
                          src={m.posterUrl || m.thumbUrl}
                          alt={m.name}
                          className="tonight-card-img"
                          decoding="async"
                          draggable={false}
                        />
                      </div>
                    );
                  })}

                <div
                  ref={topCardRef}
                  key={activeMovie.slug}
                  className="tonight-card tonight-card-top"
                  style={{ zIndex: 20 }}
                  onPointerDown={handlePointerDown}
                  onPointerMove={handlePointerMove}
                  onPointerUp={handlePointerUp}
                  onPointerCancel={handlePointerUp}
                >
                  <img
                    src={activeMovie.posterUrl || activeMovie.thumbUrl}
                    alt={activeMovie.name}
                    className="tonight-card-img"
                    decoding="async"
                    draggable={false}
                    onError={(e) => {
                      e.target.src = 'https://placehold.co/360x540?text=No+Poster';
                    }}
                  />
                  <div className="tonight-card-scrim" />

                  <div ref={saveStampRef} className="tonight-stamp save" style={{ opacity: 0 }}>
                    LƯU ♥
                  </div>
                  <div ref={skipStampRef} className="tonight-stamp skip" style={{ opacity: 0 }}>
                    BỎ QUA
                  </div>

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
        /* ================= 120FPS GPU SLOT REEL ROULETTE ================= */
        <div className="tonight-reel-stage">
          <div className="tonight-reel-viewport" ref={reelViewportRef}>
            <div className="tonight-reel-pointer" aria-hidden="true" />
            <div className="tonight-reel-fade left" aria-hidden="true" />
            <div className="tonight-reel-fade right" aria-hidden="true" />

            <div className="tonight-reel-track" ref={reelTrackRef}>
              {reelItems.map((m, idx) => (
                <div
                  key={`${m.slug}-${idx}`}
                  className={`tonight-reel-item ${winnerMovie && idx === currentReelIndexRef.current ? 'winner' : ''}`}
                  onClick={() => {
                    if (!isSpinning) {
                      navigate(`/movie/${m.source || apiSource}/${m.slug}`);
                    }
                  }}
                >
                  <img
                    src={m.posterUrl || m.thumbUrl}
                    alt={m.name}
                    className="tonight-reel-img"
                    decoding="async"
                    draggable={false}
                  />
                </div>
              ))}
            </div>
          </div>

          <div className="tonight-reel-result">
            {winnerMovie ? (
              <>
                <span className="panel-eyebrow">
                  <Sparkles size={11} style={{ verticalAlign: '-1px', marginRight: '5px' }} />
                  Chốt đơn tối nay
                </span>
                <h2 className="tonight-roulette-title">{winnerMovie.name}</h2>
                <div className="tonight-roulette-meta" style={{ justifyContent: 'center' }}>
                  {winnerMovie.quality && (
                    <span className="tonight-badge gold">{winnerMovie.quality}</span>
                  )}
                  {winnerMovie.year && <span className="tonight-badge">{winnerMovie.year}</span>}
                  {winnerMovie.lang && <span className="tonight-badge">{winnerMovie.lang}</span>}
                </div>
              </>
            ) : (
              <p className="tonight-hint">
                {isSpinning ? 'Đang quay chọn phim hợp gu bạn...' : 'Bấm nút bên dưới để quay chốt đơn 1 bộ phim!'}
              </p>
            )}

            <div className="tonight-roulette-btns" style={{ justifyContent: 'center' }}>
              <button
                type="button"
                className="btn btn-primary"
                onClick={handleSpinRoulette}
                disabled={isSpinning}
              >
                <Dices size={16} />
                <span>{isSpinning ? 'Đang quay...' : winnerMovie ? 'Quay bộ khác' : 'Quay chốt đơn'}</span>
              </button>

              {winnerMovie && !isSpinning && (
                <>
                  <button
                    type="button"
                    className="btn btn-secondary"
                    onClick={() =>
                      navigate(`/movie/${winnerMovie.source || apiSource}/${winnerMovie.slug}`)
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
                        toggleWatchlist(winnerMovie);
                        showToast(
                          isMovieSaved(winnerMovie)
                            ? 'Đã gỡ khỏi Yêu thích'
                            : `Đã lưu "${winnerMovie.name}"`
                        );
                      }}
                    >
                      <Heart
                        size={15}
                        fill={isMovieSaved(winnerMovie) ? 'currentColor' : 'none'}
                      />
                      <span>{isMovieSaved(winnerMovie) ? 'Đã lưu' : 'Lưu'}</span>
                    </button>
                  )}
                </>
              )}
            </div>
          </div>
        </div>
      )}
    </div>
  );
};

export default Tonight;

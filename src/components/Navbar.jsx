import React, { useState, useEffect, useRef } from 'react';
import { useNavigate, useLocation } from 'react-router-dom';
import {
  Search,
  Home,
  Cloud,
  X,
  Loader2,
  Star,
  Clock,
  Compass,
  Film,
  User,
  Sparkles
} from 'lucide-react';
import { searchMovies, searchActors } from '../services/api';

const Navbar = ({ apiSource, setApiSource, onOpenSync }) => {
  const [searchQuery, setSearchQuery] = useState('');
  const [isSearchActive, setIsSearchActive] = useState(false);
  const [isSearchClosing, setIsSearchClosing] = useState(false);
  const [isScrolled, setIsScrolled] = useState(false);
  const [suggestions, setSuggestions] = useState([]);
  const [actorSuggestions, setActorSuggestions] = useState([]);
  const [loadingSuggestions, setLoadingSuggestions] = useState(false);
  const [theme, setTheme] = useState(() => localStorage.getItem('theme') || 'dark');

  const navigate = useNavigate();
  const location = useLocation();
  const searchInputRef = useRef(null);
  const closeTimerRef = useRef(null);

  const openSearch = () => {
    if (closeTimerRef.current) {
      clearTimeout(closeTimerRef.current);
      closeTimerRef.current = null;
    }
    setIsSearchClosing(false);
    setIsSearchActive(true);
  };

  const closeSearch = () => {
    if (!isSearchActive || isSearchClosing) return;
    setIsSearchClosing(true);
    closeTimerRef.current = setTimeout(() => {
      setIsSearchActive(false);
      setIsSearchClosing(false);
      closeTimerRef.current = null;
    }, 200);
  };

  useEffect(() => {
    return () => {
      if (closeTimerRef.current) clearTimeout(closeTimerRef.current);
    };
  }, []);

  const isHomePage = location.pathname === '/';

  // Apply theme attribute
  useEffect(() => {
    document.documentElement.setAttribute('data-theme', theme);
  }, [theme]);

  // Track window scroll for header frosted-glass transition
  useEffect(() => {
    const handleScroll = () => {
      setIsScrolled(window.scrollY > 24);
    };
    handleScroll();
    window.addEventListener('scroll', handleScroll, { passive: true });
    return () => window.removeEventListener('scroll', handleScroll);
  }, []);

  const toggleTheme = (e) => {
    const nextTheme = theme === 'dark' ? 'light' : 'dark';
    const applyThemeInstant = () => {
      document.documentElement.classList.add('theme-switching');
      setTheme(nextTheme);
      localStorage.setItem('theme', nextTheme);
      document.documentElement.setAttribute('data-theme', nextTheme);
      // Force single style flush, then re-enable normal hover transitions on next frame
      void document.documentElement.offsetHeight;
      requestAnimationFrame(() => {
        document.documentElement.classList.remove('theme-switching');
      });
    };

    const reduceMotion = window.matchMedia('(prefers-reduced-motion: reduce)').matches;
    if (reduceMotion) {
      applyThemeInstant();
      return;
    }

    const rect = e?.currentTarget?.getBoundingClientRect();
    const x = rect ? rect.left + rect.width / 2 : window.innerWidth - 40;
    const y = rect ? rect.top + rect.height / 2 : 36;

    // Lightweight single-layer GPU opacity dimmer flash (0 framedrops)
    const flash = document.createElement('div');
    flash.className = `lamp-dimmer-flash ${nextTheme === 'light' ? 'to-light' : 'to-dark'}`;
    flash.style.setProperty('--lamp-x', `${x}px`);
    flash.style.setProperty('--lamp-y', `${y}px`);
    document.body.appendChild(flash);

    requestAnimationFrame(() => {
      flash.classList.add('peak');
    });

    setTimeout(() => {
      applyThemeInstant();
      flash.classList.remove('peak');
      flash.classList.add('fade');
    }, 110);

    setTimeout(() => {
      flash.remove();
    }, 440);
  };

  // Debounced search suggestions (Movies + Actors in parallel)
  useEffect(() => {
    if (!searchQuery.trim() || searchQuery.trim().length < 2) {
      setSuggestions([]);
      setActorSuggestions([]);
      return;
    }

    const timer = setTimeout(async () => {
      try {
        setLoadingSuggestions(true);
        const [moviesRes, actorsRes] = await Promise.all([
          searchMovies(apiSource, searchQuery.trim(), 1).catch(() => ({ items: [] })),
          searchActors(searchQuery.trim()).catch(() => [])
        ]);
        setSuggestions(moviesRes.items ? moviesRes.items.slice(0, 6) : []);
        setActorSuggestions(Array.isArray(actorsRes) ? actorsRes.slice(0, 3) : []);
      } catch (err) {
        console.error('Error fetching search suggestions:', err);
      } finally {
        setLoadingSuggestions(false);
      }
    }, 350);

    return () => clearTimeout(timer);
  }, [searchQuery, apiSource]);

  useEffect(() => {
    if (isSearchActive && searchInputRef.current) {
      setTimeout(() => {
        searchInputRef.current?.focus();
      }, 40);
    }
  }, [isSearchActive]);

  useEffect(() => {
    const handleKeyDown = (e) => {
      if (e.key === 'Escape') {
        closeSearch();
      }
      if ((e.metaKey || e.ctrlKey) && e.key.toLowerCase() === 'k') {
        e.preventDefault();
        if (isSearchActive && !isSearchClosing) {
          closeSearch();
        } else {
          openSearch();
        }
      }
    };
    window.addEventListener('keydown', handleKeyDown);
    return () => window.removeEventListener('keydown', handleKeyDown);
  }, [isSearchActive, isSearchClosing]);

  const handleSearchSubmit = (e) => {
    e.preventDefault();
    if (searchQuery.trim()) {
      navigate(`/search?q=${encodeURIComponent(searchQuery.trim())}`);
      closeSearch();
    }
  };

  const handleSuggestionClick = (movie) => {
    navigate(`/movie/${movie.source || apiSource}/${movie.slug}`);
    closeSearch();
  };

  const handleClearSearch = () => {
    setSearchQuery('');
    setSuggestions([]);
    setActorSuggestions([]);
    searchInputRef.current?.focus();
  };

  const handleActorSuggestionClick = (actor) => {
    navigate(`/actor/${encodeURIComponent(actor.name)}`);
    closeSearch();
  };

  const isActive = (path) => location.pathname === path;

  return (
    <>
      {/* Fixed Editorial Top Header */}
      <header className={`cinema-header ${isScrolled ? 'scrolled' : ''} ${!isHomePage ? 'solid' : ''}`}>
        <div className="cinema-header-left">
          <button
            className="cinema-brand"
            onClick={() => navigate('/')}
            title="LyangMovie — Trang chủ"
          >
            <img src="/logo.png" alt="LyangMovie" className="cinema-brand-logo" />
            <span className="cinema-brand-name">
              LYANG<span>MOVIE</span>
            </span>
          </button>

          <nav className="cinema-nav" aria-label="Điều hướng chính">
            <button
              className={`cinema-nav-link ${isActive('/') ? 'active' : ''}`}
              onClick={() => navigate('/')}
            >
              Trang chủ
            </button>
            <button
              className={`cinema-nav-link ${
                location.pathname.startsWith('/browse') &&
                !location.pathname.includes('phim-ngan') &&
                !location.pathname.includes('phim-ai')
                  ? 'active'
                  : ''
              }`}
              onClick={() => navigate('/browse/phim-le')}
            >
              Khám phá
            </button>
            <button
              className={`cinema-nav-link ${
                location.pathname.includes('phim-ngan') || location.pathname.includes('phim-ai')
                  ? 'active'
                  : ''
              }`}
              onClick={() => navigate('/browse/phim-ngan')}
            >
              Phim ngắn
            </button>
            <button
              className={`cinema-nav-link ${isActive('/tonight') ? 'active' : ''}`}
              onClick={() => navigate('/tonight')}
            >
              Tối nay
            </button>
            <button
              className={`cinema-nav-link ${isActive('/continue-watching') ? 'active' : ''}`}
              onClick={() => navigate('/continue-watching')}
            >
              Xem tiếp
            </button>
            <button
              className={`cinema-nav-link ${isActive('/watchlist') ? 'active' : ''}`}
              onClick={() => navigate('/watchlist')}
            >
              Yêu thích
            </button>
          </nav>
        </div>

        <div className="cinema-header-right">
          {/* Quick Search Trigger */}
          <button
            className="cinema-search-trigger"
            onClick={openSearch}
            title="Tìm kiếm phim"
          >
            <Search size={15} />
            <span className="cinema-search-text">Tìm phim...</span>
          </button>

          {/* Cloud Sync */}
          <button
            onClick={onOpenSync}
            className="cinema-icon-btn"
            title="Đồng bộ thiết bị"
          >
            <Cloud size={16} />
            <span className="sync-status-dot" />
          </button>

          {/* Lightbulb Theme Switcher */}
          <button
            type="button"
            onClick={toggleTheme}
            className={`cinema-icon-btn lamp-toggle-btn ${theme === 'light' ? 'lamp-on' : 'lamp-off'}`}
            title={theme === 'dark' ? 'Bật đèn (Giao diện Sáng)' : 'Tắt đèn (Giao diện Tối)'}
            aria-label={theme === 'dark' ? 'Bật đèn chuyển sang giao diện Sáng' : 'Tắt đèn chuyển sang giao diện Tối'}
          >
            <svg
              className="lamp-svg"
              viewBox="0 0 24 24"
              fill="none"
              stroke="currentColor"
              strokeWidth="1.7"
              strokeLinecap="round"
              strokeLinejoin="round"
              aria-hidden="true"
            >
              {/* Radiating light rays (visible when lamp is ON) */}
              <g className="lamp-rays">
                <line x1="12" y1="1.8" x2="12" y2="3.4" />
                <line x1="4.7" y1="4.7" x2="5.8" y2="5.8" />
                <line x1="19.3" y1="4.7" x2="18.2" y2="5.8" />
                <line x1="2.2" y1="11" x2="3.8" y2="11" />
                <line x1="20.2" y1="11" x2="21.8" y2="11" />
              </g>
              {/* Bulb glass */}
              <path
                className="lamp-bulb"
                d="M9 15.2c0-.9-.5-1.7-1.2-2.4A5.2 5.2 0 1 1 16.2 12.8c-.7.7-1.2 1.5-1.2 2.4"
              />
              {/* Inner glowing filament */}
              <path className="lamp-filament" d="M10.4 11.4l1.6 1.5 1.6-1.5" />
              {/* Screw base */}
              <line x1="9.5" y1="18" x2="14.5" y2="18" />
              <line x1="10.3" y1="20.6" x2="13.7" y2="20.6" />
            </svg>
          </button>
        </div>
      </header>

      {/* Mobile Bottom Dock */}
      <nav className="mobile-bottom-dock" aria-label="Điều hướng di động">
        <button
          className={`dock-item ${isActive('/') ? 'active' : ''}`}
          onClick={() => navigate('/')}
        >
          <Home size={19} />
          <span>Trang chủ</span>
        </button>
        <button
          className={`dock-item ${
            location.pathname.startsWith('/browse') && !location.pathname.includes('phim-ngan')
              ? 'active'
              : ''
          }`}
          onClick={() => navigate('/browse/phim-le')}
        >
          <Compass size={19} />
          <span>Khám phá</span>
        </button>
        <button
          className={`dock-item ${location.pathname.includes('phim-ngan') ? 'active' : ''}`}
          onClick={() => navigate('/browse/phim-ngan')}
        >
          <Film size={19} />
          <span>Phim ngắn</span>
        </button>
        <button
          className={`dock-item ${isActive('/tonight') ? 'active' : ''}`}
          onClick={() => navigate('/tonight')}
        >
          <Sparkles size={19} />
          <span>Tối nay</span>
        </button>
        <button
          className={`dock-item ${isActive('/continue-watching') ? 'active' : ''}`}
          onClick={() => navigate('/continue-watching')}
        >
          <Clock size={19} />
          <span>Xem tiếp</span>
        </button>
        <button
          className={`dock-item ${isActive('/watchlist') ? 'active' : ''}`}
          onClick={() => navigate('/watchlist')}
        >
          <Star size={19} />
          <span>Yêu thích</span>
        </button>
      </nav>

      {/* Luxury Command Palette Search Overlay */}
      {isSearchActive && (
        <div
          className={`navbar-search-overlay ${isSearchClosing ? 'closing' : ''}`}
          onClick={(e) => {
            if (e.target === e.currentTarget) {
              closeSearch();
            }
          }}
        >
          <div className="search-overlay-content">
            <form onSubmit={handleSearchSubmit} className="search-overlay-form">
              <Search size={20} className="search-overlay-icon" />
              <input
                ref={searchInputRef}
                type="text"
                placeholder="Tìm kiếm tên phim, diễn viên, anime..."
                value={searchQuery}
                onChange={(e) => setSearchQuery(e.target.value)}
              />
              {loadingSuggestions && <Loader2 size={18} className="search-spinner" />}
              {searchQuery.length > 0 && (
                <button
                  type="button"
                  className="search-clear-btn"
                  onClick={handleClearSearch}
                  title="Xóa từ khóa"
                >
                  Xóa
                </button>
              )}
              <span className="search-actions-divider" />
              <button
                type="button"
                className="search-overlay-close"
                onClick={closeSearch}
                title="Đóng tìm kiếm"
              >
                <X size={16} />
              </button>
            </form>

            {(actorSuggestions.length > 0 || suggestions.length > 0) && (
              <div className="search-suggestions-list">
                {actorSuggestions.length > 0 && (
                  <div className="search-actors-block">
                    <div className="suggestions-header">DIỄN VIÊN ({actorSuggestions.length})</div>
                    <div className="search-actors-row">
                      {actorSuggestions.map((actor) => (
                        <button
                          key={actor.id}
                          type="button"
                          className="actor-suggestion-pill"
                          onClick={() => handleActorSuggestionClick(actor)}
                        >
                          <div className="actor-sug-avatar">
                            {actor.image ? (
                              <img src={actor.image} alt={actor.name} />
                            ) : (
                              <User size={14} />
                            )}
                          </div>
                          <div className="actor-sug-text">
                            <span className="actor-sug-name">{actor.name}</span>
                            {actor.country && (
                              <span className="actor-sug-sub">{actor.country}</span>
                            )}
                          </div>
                        </button>
                      ))}
                    </div>
                  </div>
                )}

                {suggestions.length > 0 && (
                  <>
                    <div className="suggestions-header">GỢI Ý PHIM ({suggestions.length})</div>
                    {suggestions.map((movie) => (
                      <div
                        key={movie.id || movie.slug}
                        className="suggestion-item"
                        onClick={() => handleSuggestionClick(movie)}
                      >
                        <div className="suggestion-poster">
                          <img
                            src={movie.posterUrl || movie.thumbUrl}
                            alt={movie.name}
                            onError={(e) => {
                              e.target.src = 'https://placehold.co/100x150?text=No+Poster';
                            }}
                          />
                        </div>
                        <div className="suggestion-info">
                          <div className="suggestion-name">{movie.name}</div>
                          <div className="suggestion-meta">
                            <span>{movie.year || 'N/A'}</span>
                            {movie.quality && <span className="suggestion-badge">{movie.quality}</span>}
                            {movie.lang && <span className="suggestion-badge lang">{movie.lang}</span>}
                          </div>
                        </div>
                      </div>
                    ))}
                  </>
                )}
              </div>
            )}

            <div className="search-overlay-footer">
              <span>Nhấn Enter để xem tất cả kết quả</span>
              <span>ESC để đóng</span>
            </div>
          </div>
        </div>
      )}
    </>
  );
};

export default Navbar;

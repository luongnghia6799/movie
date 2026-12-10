import React, { useState, useEffect, useRef } from 'react';
import { useNavigate, useLocation } from 'react-router-dom';
import { Search, Home, Cloud, X, Loader2, Sun, Moon, Star, Clock, Database, Compass, Menu, Film, Swords } from 'lucide-react';
import { searchMovies } from '../services/api';

const Navbar = ({ apiSource, setApiSource, onOpenSync }) => {
  const [searchQuery, setSearchQuery] = useState('');
  const [isSearchActive, setIsSearchActive] = useState(false);
  const [isSourceDropdownOpen, setIsSourceDropdownOpen] = useState(false);
  const [isMobileMenuOpen, setIsMobileMenuOpen] = useState(false);
  const [suggestions, setSuggestions] = useState([]);
  const [loadingSuggestions, setLoadingSuggestions] = useState(false);
  const [theme, setTheme] = useState(() => {
    return localStorage.getItem('theme') || 'dark';
  });
  const navigate = useNavigate();
  const location = useLocation();
  const searchInputRef = useRef(null);
  const dropdownRef = useRef(null);

  const isMoviePage = location.pathname.startsWith('/movie');
  const isYugiohPage = location.pathname.startsWith('/yugioh');

  // Apply theme class/attribute on initial mount & state change
  useEffect(() => {
    document.documentElement.setAttribute('data-theme', theme);
  }, [theme]);

  // Close mobile menu on location change
  useEffect(() => {
    setIsMobileMenuOpen(false);
  }, [location]);

  // Handle clicking outside to close API source dropdown
  useEffect(() => {
    const handleClickOutside = (e) => {
      if (dropdownRef.current && !dropdownRef.current.contains(e.target)) {
        setIsSourceDropdownOpen(false);
      }
    };
    document.addEventListener('mousedown', handleClickOutside);
    return () => document.removeEventListener('mousedown', handleClickOutside);
  }, []);

  const toggleTheme = () => {
    const nextTheme = theme === 'dark' ? 'light' : 'dark';
    setTheme(nextTheme);
    localStorage.setItem('theme', nextTheme);
    document.documentElement.setAttribute('data-theme', nextTheme);
  };

  // Debounced search suggestions fetching
  useEffect(() => {
    if (!searchQuery.trim() || searchQuery.trim().length < 2) {
      setSuggestions([]);
      return;
    }

    const timer = setTimeout(async () => {
      try {
        setLoadingSuggestions(true);
        const res = await searchMovies(apiSource, searchQuery.trim(), 1);
        setSuggestions(res.items ? res.items.slice(0, 6) : []);
      } catch (err) {
        console.error("Error fetching search suggestions:", err);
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
      }, 50);
    }
  }, [isSearchActive]);

  useEffect(() => {
    const handleKeyDown = (e) => {
      if (e.key === 'Escape') {
        setIsSearchActive(false);
      }
      if ((e.metaKey || e.ctrlKey) && e.key === 'k') {
        e.preventDefault();
        setIsSearchActive((prev) => !prev);
      }
    };
    window.addEventListener('keydown', handleKeyDown);
    return () => window.removeEventListener('keydown', handleKeyDown);
  }, []);

  const handleSearchSubmit = (e) => {
    e.preventDefault();
    if (searchQuery.trim()) {
      navigate(`/search?q=${encodeURIComponent(searchQuery.trim())}`);
      setIsSearchActive(false);
    }
  };

  const handleSuggestionClick = (movie) => {
    navigate(`/search?q=${encodeURIComponent(movie.name)}`);
    setIsSearchActive(false);
  };

  const isActive = (path) => {
    return location.pathname === path ? 'active' : '';
  };

  return (
    <>
      {/* Floating Brand Logo (Top Left) */}
      <div className="top-left-logo" onClick={() => navigate('/')} title="LyangMovie">
        <img src="/logo.png" alt="LyangMovie" className="brand-logo-img" />
      </div>

      {/* Floating Capsule Sidebar Menu (Hidden when on Yugioh page) */}
      {!isYugiohPage && (
        <nav className="floating-sidebar">
          {/* Item 1: Trang chủ */}
          <button 
            className={`sidebar-item ${isActive('/')}`} 
            onClick={() => navigate('/')}
            title="Trang chủ"
          >
            <Home size={22} />
          </button>

          {/* Item 2: Tìm kiếm */}
          <button 
            className={`sidebar-item ${isSearchActive ? 'active' : ''}`} 
            onClick={() => setIsSearchActive(true)}
            title="Tìm kiếm (Ctrl+K)"
          >
            <Search size={22} />
          </button>

          {/* Item 3: Khám phá */}
          <button 
            className={`sidebar-item ${location.pathname.startsWith('/browse') && !location.pathname.includes('phim-ngan') ? 'active' : ''}`} 
            onClick={() => navigate('/browse/phim-le')}
            title="Khám phá"
          >
            <Compass size={22} />
          </button>

          {/* Item 3.5: Phim Ngắn / Short Drama */}
          <button 
            className={`sidebar-item ${location.pathname.includes('phim-ngan') ? 'active' : ''}`} 
            onClick={() => navigate('/browse/phim-ngan')}
            title="Phim Ngắn (Short Drama)"
          >
            <Film size={22} />
          </button>

          {/* Item 3.6: Yu-Gi-Oh! HTV2 */}
          <button 
            className={`sidebar-item yugioh-sidebar-btn ${location.pathname.startsWith('/yugioh') ? 'active' : ''}`} 
            onClick={() => navigate('/yugioh')}
            title="🃏 Vua Trò Chơi Yu-Gi-Oh! (224 Tập HTV2)"
          >
            <Swords size={22} />
          </button>

          {/* Item 4: Xem tiếp */}
          <button 
            className={`sidebar-item ${isActive('/continue-watching')}`} 
            onClick={() => navigate('/continue-watching')}
            title="Xem tiếp (Lịch sử)"
          >
            <Clock size={22} />
          </button>

          {/* Item 5: Yêu thích */}
          <button 
            className={`sidebar-item ${isActive('/watchlist')}`} 
            onClick={() => navigate('/watchlist')}
            title="Yêu thích"
          >
            <Star size={22} />
          </button>
        </nav>
      )}

      {/* Floating Top Right Utilities (Contains Settings & Theme Toggles) */}
      <div className="top-right-utilities">
        {/* Sync Button */}
        <button 
          onClick={onOpenSync} 
          className="utility-action-btn"
          title="Đồng bộ Firebase"
          style={{ position: 'relative' }}
        >
          <Cloud size={18} />
          <span className="sidebar-badge">1</span>
        </button>

        {/* API Source Dropdown Trigger Container */}
        <div className="api-dropdown-container" ref={dropdownRef}>
          <button 
            className={`utility-action-btn ${isSourceDropdownOpen ? 'active' : ''}`}
            onClick={() => setIsSourceDropdownOpen(prev => !prev)}
            title="Chọn nguồn phim"
          >
            <Database size={18} />
            <span className="source-mini-badge">
              {apiSource === 'kkphim' ? 'KK' : apiSource === 'vsmov' ? 'VS' : 'NC'}
            </span>
          </button>

          {isSourceDropdownOpen && (
            <div className="api-dropdown-menu">
              <div className="dropdown-header">CHỌN NGUỒN PHIM</div>
              <button 
                className={`dropdown-item ${apiSource === 'kkphim' ? 'selected' : ''}`}
                onClick={() => {
                  setApiSource('kkphim');
                  setIsSourceDropdownOpen(false);
                }}
              >
                <span className="source-indicator"></span>
                <span className="source-label">KKPhim (Mặc định)</span>
              </button>
              <button 
                className={`dropdown-item ${apiSource === 'vsmov' ? 'selected' : ''}`}
                onClick={() => {
                  setApiSource('vsmov');
                  setIsSourceDropdownOpen(false);
                }}
              >
                <span className="source-indicator"></span>
                <span className="source-label">VSMOV</span>
              </button>
              <button 
                className={`dropdown-item ${apiSource === 'nguonc' ? 'selected' : ''}`}
                onClick={() => {
                  setApiSource('nguonc');
                  setIsSourceDropdownOpen(false);
                }}
              >
                <span className="source-indicator"></span>
                <span className="source-label">Nguồn C</span>
              </button>
            </div>
          )}
        </div>

        {/* Light/Dark Theme Switcher */}
        <button 
          onClick={toggleTheme} 
          className="utility-action-btn"
          title="Đổi giao diện Sáng / Tối"
        >
          {theme === 'dark' ? <Sun size={18} /> : <Moon size={18} />}
        </button>
      </div>

      {/* Mobile Search Toggle Button */}
      <button 
        className="mobile-search-toggle"
        onClick={() => setIsSearchActive(true)}
        title="Tìm kiếm"
      >
        <Search size={22} />
      </button>

      {/* Mobile Menu Toggle Button (Only visible on mobile via CSS) */}
      <button 
        className={`mobile-menu-toggle ${isMobileMenuOpen ? 'active' : ''}`}
        onClick={() => setIsMobileMenuOpen(!isMobileMenuOpen)}
        title="Menu"
      >
        {isMobileMenuOpen ? <X size={24} /> : <Menu size={24} />}
      </button>

      {/* Mobile Menu Drawer Overlay */}
      {isMobileMenuOpen && (
        <div className="mobile-menu-drawer-overlay" onClick={() => setIsMobileMenuOpen(false)}>
          <div className="mobile-menu-drawer" onClick={(e) => e.stopPropagation()}>
            <div className="mobile-drawer-header">
              <div className="mobile-drawer-logo" onClick={() => { navigate('/'); setIsMobileMenuOpen(false); }}>
                <img src="/logo.png" alt="LyangMovie" className="brand-logo-img" />
                <span className="mobile-drawer-logo-text">LYANGMOVIE</span>
              </div>
            </div>

            <div className="mobile-drawer-nav">
              <button 
                className={`drawer-nav-item ${isActive('/')}`} 
                onClick={() => { navigate('/'); setIsMobileMenuOpen(false); }}
              >
                <Home size={20} />
                <span>Trang chủ</span>
              </button>
              <button 
                className={`drawer-nav-item ${isSearchActive ? 'active' : ''}`} 
                onClick={() => { setIsSearchActive(true); setIsMobileMenuOpen(false); }}
              >
                <Search size={20} />
                <span>Tìm kiếm</span>
              </button>
              <button 
                className={`drawer-nav-item ${location.pathname.startsWith('/browse') ? 'active' : ''}`} 
                onClick={() => { navigate('/browse/phim-le'); setIsMobileMenuOpen(false); }}
              >
                <Compass size={20} />
                <span>Khám phá</span>
              </button>
              <button 
                className={`drawer-nav-item yugioh-drawer-item ${location.pathname.startsWith('/yugioh') ? 'active' : ''}`} 
                onClick={() => { navigate('/yugioh'); setIsMobileMenuOpen(false); }}
              >
                <Swords size={20} />
                <span>🃏 Yu-Gi-Oh! HTV2</span>
              </button>
              <button 
                className={`drawer-nav-item ${isActive('/continue-watching')}`} 
                onClick={() => { navigate('/continue-watching'); setIsMobileMenuOpen(false); }}
              >
                <Clock size={20} />
                <span>Xem tiếp</span>
              </button>
              <button 
                className={`drawer-nav-item ${isActive('/watchlist')}`} 
                onClick={() => { navigate('/watchlist'); setIsMobileMenuOpen(false); }}
              >
                <Star size={20} />
                <span>Yêu thích</span>
              </button>
            </div>

            <div className="mobile-drawer-divider"></div>

            <div className="mobile-drawer-settings">
              <div className="settings-section-title">CÀI ĐẶT & TIỆN ÍCH</div>
              
              {/* Theme Toggle */}
              <div className="drawer-setting-row">
                <span className="setting-label">Giao diện: {theme === 'dark' ? 'Tối' : 'Sáng'}</span>
                <button onClick={toggleTheme} className="drawer-action-btn">
                  {theme === 'dark' ? <Sun size={18} /> : <Moon size={18} />}
                </button>
              </div>

              {/* Sync Button */}
              <div className="drawer-setting-row">
                <span className="setting-label">Đồng bộ Firebase</span>
                <button 
                  onClick={() => { onOpenSync(); setIsMobileMenuOpen(false); }} 
                  className="drawer-action-btn sync-btn"
                >
                  <Cloud size={18} />
                  <span className="btn-badge">1</span>
                </button>
              </div>

              {/* Movie Source selection */}
              <div className="drawer-setting-row source-selection">
                <span className="setting-label">Nguồn phim</span>
                <div className="drawer-source-buttons">
                  <button 
                    className={`source-chip ${apiSource === 'kkphim' ? 'active' : ''}`}
                    onClick={() => setApiSource('kkphim')}
                  >
                    KKPhim
                  </button>
                  <button 
                    className={`source-chip ${apiSource === 'vsmov' ? 'active' : ''}`}
                    onClick={() => setApiSource('vsmov')}
                  >
                    VSMOV
                  </button>
                  <button 
                    className={`source-chip ${apiSource === 'nguonc' ? 'active' : ''}`}
                    onClick={() => setApiSource('nguonc')}
                  >
                    Nguồn C
                  </button>
                </div>
              </div>
            </div>
          </div>
        </div>
      )}

      {/* Centered Modal Overlay Search (Command Palette) */}
      {isSearchActive && (
        <div 
          className="navbar-search-overlay" 
          onClick={(e) => {
            if (e.target === e.currentTarget) {
              setIsSearchActive(false);
            }
          }}
        >
          <div className="search-overlay-content">
            <form onSubmit={handleSearchSubmit} className="search-overlay-form">
              <Search size={22} className="search-overlay-icon" />
              <input
                ref={searchInputRef}
                type="text"
                placeholder="Nhập tên phim, thể loại (Esc để đóng)..."
                value={searchQuery}
                onChange={(e) => setSearchQuery(e.target.value)}
              />
              {loadingSuggestions && (
                <Loader2 size={20} className="search-spinner" style={{ color: 'var(--brand-green)' }} />
              )}
              <button 
                type="button" 
                className="search-overlay-close" 
                onClick={() => setIsSearchActive(false)}
                title="Đóng tìm kiếm"
              >
                <X size={20} />
              </button>
            </form>

            {suggestions.length > 0 && (
              <div className="search-suggestions-list">
                <div className="suggestions-header">GỢI Ý TÌM KIẾM ({suggestions.length})</div>
                {suggestions.map((movie) => (
                  <div 
                    key={movie.id} 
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
                        <span className="suggestion-year">{movie.year || 'N/A'}</span>
                        {movie.quality && <span className="suggestion-badge">{movie.quality}</span>}
                        {movie.lang && <span className="suggestion-badge lang">{movie.lang}</span>}
                      </div>
                    </div>
                  </div>
                ))}
              </div>
            )}
          </div>
        </div>
      )}
    </>
  );
};

export default Navbar;

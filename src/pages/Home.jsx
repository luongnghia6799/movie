import React, { useState, useEffect, useRef } from 'react';
import { useNavigate } from 'react-router-dom';
import { Play, ChevronLeft, ChevronRight } from 'lucide-react';
import GreetingsCard from '../components/GreetingsCard';
import MovieRow from '../components/MovieRow';
import { fetchMovies, fetchMovieDetails } from '../services/api';

const Home = ({ apiSource, watchlist = [], watchHistory = [], toggleWatchlist, onWatchEpisode }) => {
  const navigate = useNavigate();
  const carouselRef = useRef(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);
  const [featuredMovies, setFeaturedMovies] = useState([]);
  const [newReleases, setNewReleases] = useState([]);
  const [activeHeroIndex, setActiveHeroIndex] = useState(0);

  // Double-buffering states for 60 FPS GPU-accelerated background transitions
  const [bg1, setBg1] = useState('');
  const [bg2, setBg2] = useState('');
  const [activeLayer, setActiveLayer] = useState(1);

  useEffect(() => {
    let active = true;
    const loadHomeData = async () => {
      try {
        setLoading(true);
        setError(null);

        const releasesRes = await fetchMovies(apiSource, 1);
        if (!active) return;

        const rawItems = releasesRes.items || [];
        setNewReleases(rawItems);

        // Fetch detailed info for either watchHistory (if exists) or newReleases (featured)
        const activeSourceItems = watchHistory && watchHistory.length > 0 ? watchHistory : rawItems;
        const topMovies = activeSourceItems.slice(0, 8);
        
        const detailedList = await Promise.all(
          topMovies.map(async (m) => {
            try {
              const detail = await fetchMovieDetails(m.source || apiSource, m.slug);
              return { 
                ...m, 
                ...detail,
                lastEpisodeSlug: m.lastEpisodeSlug || null,
                lastEpisodeName: m.lastEpisodeName || null,
                serverName: m.serverName || null
              };
            } catch (err) {
              console.error("Failed to load details for", m.slug, err);
              return m; // fallback to basic info
            }
          })
        );

        if (active) {
          setFeaturedMovies(detailedList);
          if (detailedList.length > 0) {
            const firstBg = detailedList[0].thumbUrl || detailedList[0].posterUrl || '';
            setBg1(firstBg);
            setActiveLayer(1);
            
            // Preload all background images to make cross-fade transition smooth and lag-free
            detailedList.forEach((m) => {
              const bgUrl = m.thumbUrl || m.posterUrl;
              if (bgUrl) {
                const img = new Image();
                img.src = bgUrl;
              }
            });
          }
        }
      } catch (err) {
        console.error("Error loading home page content:", err);
        if (active) setError("Không thể kết nối đến nguồn API. Vui lòng kiểm tra lại kết nối mạng hoặc đổi nguồn API khác.");
      } finally {
        if (active) setLoading(false);
      }
    };

    loadHomeData();

    return () => {
      active = false;
    };
  }, [apiSource, watchHistory]);

  // Handle double-buffered background cross-fade whenever active index changes
  useEffect(() => {
    const activeMovie = featuredMovies[activeHeroIndex];
    if (activeMovie) {
      const nextBg = activeMovie.thumbUrl || activeMovie.posterUrl || '';
      if (nextBg) {
        if (activeLayer === 1) {
          // If layer 1 is currently showing, load next image into layer 2 and fade it in
          if (nextBg !== bg1) {
            setBg2(nextBg);
            setActiveLayer(2);
          }
        } else {
          // If layer 2 is currently showing, load next image into layer 1 and fade it in
          if (nextBg !== bg2) {
            setBg1(nextBg);
            setActiveLayer(1);
          }
        }
      }
    }
  }, [activeHeroIndex, featuredMovies, bg1, bg2, activeLayer]);

  // Auto scroll/cycle hero banner every 8 seconds
  useEffect(() => {
    if (featuredMovies.length === 0) return;
    const interval = setInterval(() => {
      setActiveHeroIndex((prev) => (prev + 1) % featuredMovies.length);
    }, 8000);
    return () => clearInterval(interval);
  }, [featuredMovies.length]);

  if (loading) {
    return (
      <div className="loading-screen">
        <div className="spinner"></div>
        <p>Đang chuẩn bị nội dung...</p>
      </div>
    );
  }

  if (error) {
    return (
      <div className="error-screen">
        <h2>Đã xảy ra lỗi</h2>
        <p style={{ maxWidth: '400px', textAlign: 'center' }}>{error}</p>
      </div>
    );
  }

  const handleMovieSelect = (movie) => {
    const source = movie.source || apiSource;
    navigate(`/movie/${source}/${movie.slug}`);
  };

  const handleWatchNow = (movie) => {
    if (movie.lastEpisodeSlug) {
      // Resume play!
      onWatchEpisode(movie, { slug: movie.lastEpisodeSlug, name: movie.lastEpisodeName }, movie.serverName);
      navigate(`/movie/${movie.source || apiSource}/${movie.slug}`);
    } else {
      handleMovieSelect(movie);
    }
  };

  const handlePrevHero = () => {
    if (featuredMovies.length > 0) {
      setActiveHeroIndex((prev) => (prev - 1 + featuredMovies.length) % featuredMovies.length);
    }
  };

  const handleNextHero = () => {
    if (featuredMovies.length > 0) {
      setActiveHeroIndex((prev) => (prev + 1) % featuredMovies.length);
    }
  };

  const handleScrollCarousel = (direction) => {
    if (carouselRef.current) {
      const scrollAmount = 240;
      carouselRef.current.scrollBy({
        left: direction === 'left' ? -scrollAmount : scrollAmount,
        behavior: 'smooth',
      });
    }
  };

  const heroMovie = featuredMovies[activeHeroIndex] || featuredMovies[0] || {};
  
  // Format metadata using real API data
  const movieYear = heroMovie.year || '';
  const movieDuration = heroMovie.time || '';
  const movieQuality = heroMovie.quality || 'FHD';
  const movieLang = heroMovie.lang || 'Vietsub';
  const genres = heroMovie.category && heroMovie.category.length > 0 
    ? heroMovie.category.slice(0, 3).join(' | ') 
    : 'Hành Động | Viễn Tưởng';

  return (
    <div className="cinematic-home-container fade-in">
      {/* Bounded background layers covering the entire Home page */}
      <div className="cinematic-home-bg-wrapper">
        <div 
          className="cinematic-home-bg-layer"
          style={{
            backgroundImage: bg1 ? `url(${bg1})` : 'none',
            opacity: activeLayer === 1 ? 0.85 : 0,
            visibility: activeLayer === 1 ? 'visible' : 'hidden',
            zIndex: activeLayer === 1 ? 2 : 1,
            transition: 'opacity 0.8s cubic-bezier(0.25, 1, 0.5, 1), visibility 0.8s'
          }}
        />
        
        <div 
          className="cinematic-home-bg-layer"
          style={{
            backgroundImage: bg2 ? `url(${bg2})` : 'none',
            opacity: activeLayer === 2 ? 0.85 : 0,
            visibility: activeLayer === 2 ? 'visible' : 'hidden',
            zIndex: activeLayer === 2 ? 2 : 1,
            transition: 'opacity 0.8s cubic-bezier(0.25, 1, 0.5, 1), visibility 0.8s'
          }}
        />
        
        <div className="cinematic-home-overlay" />
      </div>

      {/* Cinematic Hero Section */}
      <div className="cinematic-hero-section">
        
        <div className="cinematic-hero-content">
          <h1 className="cinematic-hero-title">{heroMovie.name}</h1>
          
          <div className="cinematic-hero-meta">
            <span className="imdb-badge-capsule" style={{ background: 'var(--brand-green)', color: '#000', fontWeight: 800, padding: '2px 6px', borderRadius: '4px', fontSize: '0.8rem' }}>
              {movieQuality}
            </span>
            <span className="meta-dot"></span>
            <span>{movieLang}</span>
            {movieYear && (
              <>
                <span className="meta-dot"></span>
                <span>{movieYear}</span>
              </>
            )}
            {movieDuration && (
              <>
                <span className="meta-dot"></span>
                <span>{movieDuration}</span>
              </>
            )}
            <span className="meta-dot"></span>
            <span>{genres}</span>
          </div>

          <p className="cinematic-hero-desc">
            {heroMovie.description || "Nội dung phim đang được cập nhật. Vui lòng bấm vào Xem ngay để trải nghiệm tập phim chất lượng cao."}
          </p>

          <div className="cinematic-hero-buttons">
            <button className="btn-watch-trailer" onClick={() => handleMovieSelect(heroMovie)}>
              Chi tiết
            </button>
            <button className="btn-watch-now" onClick={() => handleWatchNow(heroMovie)}>
              <Play size={18} fill="currentColor" />
              {heroMovie.lastEpisodeSlug ? `Xem tiếp ${heroMovie.lastEpisodeName}` : 'Watch now'}
            </button>
          </div>
        </div>

        {/* Interactive Bottom Carousel & Playlists (Placed inside the hero section to flow naturally) */}
        <div className="cinematic-bottom-container">
          <div className="cinematic-carousel-header">
            <h2 style={{ fontSize: '1.4rem', fontWeight: 700, letterSpacing: '0.5px' }}>
              {watchHistory && watchHistory.length > 0 ? 'XEM TIẾP' : 'NỔI BẬT & ĐỀ XUẤT'}
            </h2>
            <div className="cinematic-arrows">
              <button className="cinematic-arrow-btn" onClick={handlePrevHero} title="Trước">
                <ChevronLeft size={22} />
              </button>
              <button className="cinematic-arrow-btn" onClick={handleNextHero} title="Sau">
                <ChevronRight size={22} />
              </button>
            </div>
          </div>

          <div className="cinematic-carousel-viewport" ref={carouselRef}>
            <div className="cinematic-carousel-track">
              {featuredMovies.map((movie, idx) => (
                <div 
                  key={movie.id || idx}
                  className={`cinematic-carousel-card ${idx === activeHeroIndex ? 'active' : ''}`}
                  onClick={() => setActiveHeroIndex(idx)}
                >
                  <img 
                    src={movie.posterUrl || movie.thumbUrl || 'https://placehold.co/300x450?text=No+Poster'} 
                    alt={movie.name}
                    onError={(e) => {
                      e.target.src = 'https://placehold.co/300x450?text=No+Poster';
                    }}
                  />
                </div>
              ))}
            </div>
          </div>
        </div>
      </div>

      {/* Spotlight Banner: Yu-Gi-Oh! 224 Episodes */}
      <div className="yugioh-spotlight-banner-home" onClick={() => navigate('/yugioh')}>
        <div className="spotlight-content">
          <div className="spotlight-tags">
            <span className="spotlight-badge gold">🃏 ĐỘC QUYỀN TUỔI THƠ</span>
            <span className="spotlight-badge purple">TRỌN BỘ 224 TẬP</span>
            <span className="spotlight-badge blue">HTV2 THUYẾT MINH</span>
          </div>
          <h2 className="spotlight-title">Vua Trò Chơi: Yu-Gi-Oh! Duel Monsters</h2>
          <p className="spotlight-desc">
            Trải nghiệm lại hành trình đỉnh cao của Pharaoh Atem, Yugi Muto và Tam Đại Thần Bài Cổ Đại qua 7 Mùa giải đấu huyền thoại.
          </p>
          <div className="spotlight-action">
            <button className="spotlight-btn">
              <Play size={16} fill="currentColor" />
              <span>Xem Trọn Bộ Ngay</span>
            </button>
            <span className="spotlight-ep-count">224/224 Tập • Thuyết Minh Gốc</span>
          </div>
        </div>
      </div>

      {/* Row details for history and other items */}
      <div className="cinematic-row-section">
        <MovieRow 
          title="PHIM MỚI CẬP NHẬT" 
          movies={newReleases} 
          onMovieSelect={handleMovieSelect}
        />
      </div>
    </div>
  );
};

export default Home;

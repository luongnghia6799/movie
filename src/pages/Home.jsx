import React, { useState, useEffect, useRef } from 'react';
import { useNavigate } from 'react-router-dom';
import { Play, Info, ChevronLeft, ChevronRight } from 'lucide-react';
import MovieRow from '../components/MovieRow';
import GenreRankings from '../components/GenreRankings';
import { fetchMovies, fetchMovieDetails, fetchMoviesByGenre } from '../services/api';

const GENRE_NAME_TO_SLUG = {
  'hành động': 'hanh-dong',
  'phiêu lưu': 'phieu-luu',
  'hoạt hình': 'hoat-hinh',
  'tình cảm': 'tinh-cam',
  'hài hước': 'hai-huoc',
  'kinh dị': 'kinh-di',
  'viễn tưởng': 'vien-tuong',
  'khoa học': 'khoa-hoc',
  'tâm lý': 'tam-ly',
  'cổ trang': 'co-trang',
  'hình sự': 'hinh-su',
  'bí ẩn': 'bi-an',
  'chính kịch': 'chinh-kich',
  'giả tưởng': 'gia-tuong',
  'võ thuật': 'vo-thuat',
  'chiến tranh': 'chien-tranh'
};

const Home = ({ apiSource, watchlist = [], watchHistory = [], onWatchEpisode }) => {
  const navigate = useNavigate();
  const carouselRef = useRef(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);
  const [featuredMovies, setFeaturedMovies] = useState([]);
  const [newReleases, setNewReleases] = useState([]);
  const [recommendedMovies, setRecommendedMovies] = useState([]);
  const [recommendedReason, setRecommendedReason] = useState('');
  const [activeHeroIndex, setActiveHeroIndex] = useState(0);

  const sourceWatchHistory = React.useMemo(
    () => (watchHistory || []).filter((item) => (item.source || 'kkphim') === apiSource),
    [watchHistory, apiSource]
  );

  // Double-buffering states for smooth background transitions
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

        const activeSourceItems =
          sourceWatchHistory.length > 0 ? sourceWatchHistory : rawItems;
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
              console.error('Failed to load details for', m.slug, err);
              return m;
            }
          })
        );

        if (active) {
          setFeaturedMovies(detailedList);
          setActiveHeroIndex(0);

          // Personalized "Vì bạn vừa xem..." recommendations from top 3 recent watchHistory genres
          if (sourceWatchHistory.length > 0 && detailedList.length > 0) {
            const genreCounts = {};
            detailedList.slice(0, 3).forEach((m) => {
              (m.category || []).forEach((cat) => {
                const key = String(cat || '').trim().toLowerCase();
                if (GENRE_NAME_TO_SLUG[key]) {
                  genreCounts[key] = (genreCounts[key] || 0) + 1;
                }
              });
            });
            const topGenre = Object.entries(genreCounts).sort((a, b) => b[1] - a[1])[0]?.[0];
            if (topGenre && GENRE_NAME_TO_SLUG[topGenre]) {
              const watchedSlugs = new Set(sourceWatchHistory.map((w) => w.slug));
              fetchMoviesByGenre(apiSource, GENRE_NAME_TO_SLUG[topGenre], 1)
                .then((res) => {
                  if (!active) return;
                  const picks = (res?.items || [])
                    .filter((item) => !watchedSlugs.has(item.slug))
                    .slice(0, 14);
                  setRecommendedMovies(picks);
                  setRecommendedReason(detailedList[0]?.name || '');
                })
                .catch(() => {});
            }
          } else {
            setRecommendedMovies([]);
            setRecommendedReason('');
          }

          if (detailedList.length > 0) {
            const firstBg = detailedList[0].thumbUrl || detailedList[0].posterUrl || '';
            setBg1(firstBg);
            setActiveLayer(1);

            // Preload hero backdrops on PC only (skip on iPad/touch to save RAM & heat)
            const isTouchDevice =
              window.matchMedia('(hover: none), (pointer: coarse)').matches ||
              navigator.maxTouchPoints > 1;
            if (!isTouchDevice) {
              detailedList.forEach((m) => {
                const bgUrl = m.thumbUrl || m.posterUrl;
                if (bgUrl) {
                  const img = new Image();
                  img.src = bgUrl;
                }
              });
            }
          }
        }
      } catch (err) {
        console.error('Error loading home page content:', err);
        if (active) {
          setError(
            'Không thể kết nối đến nguồn API. Vui lòng kiểm tra lại kết nối mạng hoặc đổi nguồn API khác.'
          );
        }
      } finally {
        if (active) setLoading(false);
      }
    };

    loadHomeData();
    return () => {
      active = false;
    };
  }, [apiSource, sourceWatchHistory]);

  useEffect(() => {
    const activeMovie = featuredMovies[activeHeroIndex];
    if (activeMovie) {
      const nextBg = activeMovie.thumbUrl || activeMovie.posterUrl || '';
      if (nextBg) {
        if (activeLayer === 1) {
          if (nextBg !== bg1) {
            setBg2(nextBg);
            setActiveLayer(2);
          }
        } else if (nextBg !== bg2) {
          setBg1(nextBg);
          setActiveLayer(1);
        }
      }
    }
  }, [activeHeroIndex, featuredMovies, bg1, bg2, activeLayer]);

  // Auto-cycle hero: normal on PC; pauses when scrolled/hidden on iPad/touch
  useEffect(() => {
    if (featuredMovies.length <= 1) return;
    const isTouchDevice =
      window.matchMedia('(hover: none), (pointer: coarse)').matches ||
      navigator.maxTouchPoints > 1;
    const interval = setInterval(() => {
      if (isTouchDevice && (document.hidden || window.scrollY >= 380)) {
        return;
      }
      setActiveHeroIndex((prev) => (prev + 1) % featuredMovies.length);
    }, 8000);
    return () => clearInterval(interval);
  }, [featuredMovies.length]);

  if (loading) {
    return (
      <div className="loading-screen">
        <div className="spinner"></div>
        <p>Đang chuẩn bị phòng chiếu...</p>
      </div>
    );
  }

  if (error) {
    return (
      <div className="error-screen">
        <h2>Không thể tải dữ liệu</h2>
        <p style={{ maxWidth: '420px' }}>{error}</p>
      </div>
    );
  }

  const handleMovieSelect = (movie) => {
    const source = movie.source || apiSource;
    navigate(`/movie/${source}/${movie.slug}`);
  };

  const handleWatchNow = (movie) => {
    if (movie.lastEpisodeSlug) {
      onWatchEpisode(
        movie,
        { slug: movie.lastEpisodeSlug, name: movie.lastEpisodeName },
        movie.serverName
      );
      navigate(`/movie/${movie.source || apiSource}/${movie.slug}`);
    } else {
      handleMovieSelect(movie);
    }
  };

  const handlePrevHero = () => {
    if (featuredMovies.length > 0) {
      setActiveHeroIndex(
        (prev) => (prev - 1 + featuredMovies.length) % featuredMovies.length
      );
    }
  };

  const handleNextHero = () => {
    if (featuredMovies.length > 0) {
      setActiveHeroIndex((prev) => (prev + 1) % featuredMovies.length);
    }
  };

  const heroMovie = featuredMovies[activeHeroIndex] || featuredMovies[0] || {};
  const movieYear = heroMovie.year || '';
  const movieDuration = heroMovie.time || '';
  const movieQuality = heroMovie.quality || 'FHD';
  const movieLang = heroMovie.lang || 'Vietsub';
  const genres =
    heroMovie.category && heroMovie.category.length > 0
      ? heroMovie.category.slice(0, 3).join(' · ')
      : 'Điện ảnh · Đề xuất';

  const padIndex = (n) => String(n).padStart(2, '0');

  return (
    <div className="cinematic-home-container fade-in">
      {/* Full-Bleed Editorial Hero Stage */}
      <section className="cinema-hero-stage">
        <div className="cinematic-home-bg-wrapper">
          <div
            className="cinematic-home-bg-layer"
            style={{
              backgroundImage: bg1 ? `url(${bg1})` : 'none',
              opacity: activeLayer === 1 ? 0.82 : 0,
              visibility: activeLayer === 1 ? 'visible' : 'hidden',
              zIndex: activeLayer === 1 ? 2 : 1,
              transition: 'opacity 0.9s cubic-bezier(0.25, 1, 0.5, 1), visibility 0.9s'
            }}
          />
          <div
            className="cinematic-home-bg-layer"
            style={{
              backgroundImage: bg2 ? `url(${bg2})` : 'none',
              opacity: activeLayer === 2 ? 0.82 : 0,
              visibility: activeLayer === 2 ? 'visible' : 'hidden',
              zIndex: activeLayer === 2 ? 2 : 1,
              transition: 'opacity 0.9s cubic-bezier(0.25, 1, 0.5, 1), visibility 0.9s'
            }}
          />
          <div className="cinematic-home-overlay" />
        </div>

        <div className="cinema-hero-inner">
          <div className="cinematic-hero-content">
            <div className="hero-eyebrow">
              <span className="hero-eyebrow-line" />
              <span>
                {sourceWatchHistory.length > 0 ? 'Tiếp tục xem' : 'Tuyển chọn nổi bật'}
              </span>
              {featuredMovies.length > 0 && (
                <span className="hero-eyebrow-counter">
                  {padIndex(activeHeroIndex + 1)} / {padIndex(featuredMovies.length)}
                </span>
              )}
            </div>

            <h1 className="cinematic-hero-title">{heroMovie.name}</h1>

            <div className="cinematic-hero-meta">
              <span className="hero-quality-pill">{movieQuality}</span>
              <span>{movieLang}</span>
              {movieYear && (
                <>
                  <span className="meta-sep">/</span>
                  <span>{movieYear}</span>
                </>
              )}
              {movieDuration && (
                <>
                  <span className="meta-sep">/</span>
                  <span>{movieDuration}</span>
                </>
              )}
              <span className="meta-sep">/</span>
              <span>{genres}</span>
            </div>

            <p className="cinematic-hero-desc">
              {heroMovie.description ||
                'Nội dung phim đang được cập nhật. Bấm vào Xem ngay để thưởng thức chất lượng hình ảnh sắc nét.'}
            </p>

            <div className="cinematic-hero-buttons">
              <button className="btn-watch-now" onClick={() => handleWatchNow(heroMovie)}>
                <Play size={16} fill="currentColor" />
                {heroMovie.lastEpisodeSlug
                  ? `Xem tiếp ${heroMovie.lastEpisodeName}`
                  : 'Xem phim ngay'}
              </button>
              <button
                className="btn-watch-trailer"
                onClick={() => handleMovieSelect(heroMovie)}
              >
                <Info size={16} />
                Chi tiết
              </button>
            </div>
          </div>

          {/* Editorial Filmstrip Selector */}
          <div className="cinematic-bottom-container">
            <div className="cinematic-carousel-header">
              <span className="cinematic-carousel-label">
                {sourceWatchHistory.length > 0
                  ? 'Danh sách đang xem'
                  : 'Đề xuất hôm nay'}
              </span>
              <div className="cinematic-arrows">
                <button
                  className="cinematic-arrow-btn"
                  onClick={handlePrevHero}
                  title="Phim trước"
                >
                  <ChevronLeft size={18} />
                </button>
                <button
                  className="cinematic-arrow-btn"
                  onClick={handleNextHero}
                  title="Phim tiếp theo"
                >
                  <ChevronRight size={18} />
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
                    title={movie.name}
                  >
                    <img
                      src={
                        movie.posterUrl ||
                        movie.thumbUrl ||
                        'https://placehold.co/300x450?text=No+Poster'
                      }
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
      </section>

      {/* Curated Editorial Rows & Spotlight */}
      <div className="home-editorial-body">
        {recommendedMovies.length > 0 && (
          <MovieRow
            eyebrow={recommendedReason ? `Vì bạn vừa xem ${recommendedReason}` : 'Dành riêng cho bạn'}
            title="Gợi Ý Đúng Gu Của Bạn"
            movies={recommendedMovies}
            onMovieSelect={handleMovieSelect}
          />
        )}

        <MovieRow
          eyebrow="Mới ra mắt"
          title="Phim Mới Cập Nhật"
          movies={newReleases}
          onMovieSelect={handleMovieSelect}
        />

        {/* Top 20 Genre Rankings */}
        <GenreRankings apiSource={apiSource} onMovieSelect={handleMovieSelect} />

        {watchlist && watchlist.length > 0 && (
          <MovieRow
            eyebrow="Bộ sưu tập cá nhân"
            title="Danh Sách Yêu Thích"
            movies={watchlist}
            onMovieSelect={handleMovieSelect}
          />
        )}
      </div>
    </div>
  );
};

export default Home;

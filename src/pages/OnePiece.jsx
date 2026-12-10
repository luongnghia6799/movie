import React, { useState, useEffect, useRef, useMemo } from 'react';
import { useParams, useNavigate } from 'react-router-dom';
import { 
  Play, 
  ArrowLeft, 
  SkipBack, 
  SkipForward, 
  Star, 
  Check, 
  Sparkles, 
  Search, 
  Flame, 
  Share2, 
  Layers,
  ChevronRight,
  Loader2,
  Compass,
  Ship,
  Anchor,
  Skull,
  Award,
  Zap,
  Volume2,
  Database,
  Users,
  BookOpen,
  Trophy,
  Tv,
  Film
} from 'lucide-react';
import { ONE_PIECE_ARCS } from '../data/onePieceArcs';
import { STRAW_HAT_PIRATES } from '../data/onePieceCharacters';
import { 
  getOnePieceFullDetails, 
  ONE_PIECE_INFO, 
  ONE_PIECE_SOURCE_SLUGS,
  getArcByEpisode, 
  parseEpisodeNumber 
} from '../services/onePieceService';
import './OnePiece.css';

// SVG Biểu tượng Jolly Roger Băng Mũ Rơm (Straw Hat Skull)
const StrawHatSkull = ({ size = 28, className = "" }) => (
  <svg width={size} height={size} viewBox="0 0 100 100" fill="none" xmlns="http://www.w3.org/2000/svg" className={className}>
    <path d="M15 15L85 85M85 15L15 85" stroke="#fef08a" strokeWidth="8" strokeLinecap="round" />
    <circle cx="15" cy="15" r="7" fill="#fef08a" />
    <circle cx="85" cy="15" r="7" fill="#fef08a" />
    <circle cx="15" cy="85" r="7" fill="#fef08a" />
    <circle cx="85" cy="85" r="7" fill="#fef08a" />
    <circle cx="50" cy="52" r="28" fill="#fff" stroke="#1c1917" strokeWidth="4" />
    <ellipse cx="50" cy="36" rx="42" ry="11" fill="#eab308" stroke="#ca8a04" strokeWidth="3" />
    <path d="M26 36C26 20 74 20 74 36" fill="#eab308" stroke="#ca8a04" strokeWidth="3" />
    <path d="M26 36C34 32 66 32 74 36C70 39 30 39 26 36Z" fill="#dc2626" />
    <circle cx="40" cy="52" r="6" fill="#1c1917" />
    <circle cx="60" cy="52" r="6" fill="#1c1917" />
    <path d="M50 58L47 64H53L50 58Z" fill="#1c1917" />
    <path d="M38 70C44 75 56 75 62 70" stroke="#1c1917" strokeWidth="3" strokeLinecap="round" />
    <line x1="44" y1="69" x2="44" y2="73" stroke="#1c1917" strokeWidth="2" />
    <line x1="50" y1="70" x2="50" y2="74" stroke="#1c1917" strokeWidth="2" />
    <line x1="56" y1="69" x2="56" y2="73" stroke="#1c1917" strokeWidth="2" />
  </svg>
);

// SVG Bánh Lái Tàu Hải Tặc (Pirate Ship Wheel)
const PirateWheel = ({ size = 22, className = "" }) => (
  <svg width={size} height={size} viewBox="0 0 100 100" fill="none" xmlns="http://www.w3.org/2000/svg" className={className}>
    <circle cx="50" cy="50" r="32" stroke="#d97706" strokeWidth="6" fill="rgba(217, 119, 6, 0.1)" />
    <circle cx="50" cy="50" r="14" fill="#92400e" stroke="#fbbf24" strokeWidth="4" />
    <circle cx="50" cy="50" r="4" fill="#fbbf24" />
    <line x1="50" y1="6" x2="50" y2="94" stroke="#d97706" strokeWidth="6" strokeLinecap="round" />
    <line x1="6" y1="50" x2="94" y2="50" stroke="#d97706" strokeWidth="6" strokeLinecap="round" />
    <line x1="19" y1="19" x2="81" y2="81" stroke="#d97706" strokeWidth="6" strokeLinecap="round" />
    <line x1="81" y1="19" x2="19" y2="81" stroke="#d97706" strokeWidth="6" strokeLinecap="round" />
  </svg>
);

const API_SOURCE_OPTIONS = [
  { id: 'kkphim', name: 'KKPhim', desc: '1192 tập + Lồng Tiếng 1018 tập', badge: 'VIP' },
  { id: 'vsmov', name: 'VSMOV', desc: '1180 tập Vietsub', badge: 'HD' },
  { id: 'nguonc', name: 'Nguồn C', desc: '1180 tập + Lồng Tiếng 516 tập', badge: 'FHD' }
];

const OnePiece = ({ watchlist = [], watchHistory = [], toggleWatchlist, onWatchEpisode, apiSource = 'kkphim' }) => {
  const { episode } = useParams();
  const navigate = useNavigate();
  const playerContainerRef = useRef(null);
  const watchSectionRef = useRef(null);

  const [currentSource, setCurrentSource] = useState(apiSource || 'kkphim');
  const [loading, setLoading] = useState(true);
  const [fetchingSource, setFetchingSource] = useState(false);
  const [details, setDetails] = useState(null);
  const [activeServerIdx, setActiveServerIdx] = useState(0);
  const [selectedArcId, setSelectedArcId] = useState('all');
  const [episodeSearch, setEpisodeSearch] = useState('');
  const [isTheaterMode, setIsTheaterMode] = useState(false);
  const [copiedLink, setCopiedLink] = useState(false);
  const [pageChunk, setPageChunk] = useState(0);
  const [selectedCharacter, setSelectedCharacter] = useState(STRAW_HAT_PIRATES[0]);

  // Load One Piece Data based on currentSource
  useEffect(() => {
    let active = true;
    setFetchingSource(true);
    getOnePieceFullDetails(currentSource).then(data => {
      if (active) {
        setDetails(data);
        setLoading(false);
        setFetchingSource(false);
      }
    });
    return () => { active = false; };
  }, [currentSource]);

  const currentServer = useMemo(() => {
    if (!details || !details.servers || details.servers.length === 0) return null;
    return details.servers[activeServerIdx] || details.servers[0];
  }, [details, activeServerIdx]);

  const episodes = useMemo(() => {
    return currentServer?.episodes || [];
  }, [currentServer]);

  // Find active episode based on URL param or default
  const currentEpisode = useMemo(() => {
    if (!episodes || episodes.length === 0) return null;

    if (episode) {
      const found = episodes.find(ep => 
        ep.slug === episode || 
        ep.slug === `tap-${episode}` || 
        ep.name.toLowerCase().includes(episode.toLowerCase()) ||
        parseEpisodeNumber(ep.name) === parseInt(episode, 10)
      );
      if (found) return found;
    }

    const lastWatched = watchHistory.find(item => item.id === 'dao-hai-tac' || item.slug === 'dao-hai-tac' || item.slug === 'one-piece');
    if (lastWatched && lastWatched.episodeSlug) {
      const found = episodes.find(ep => ep.slug === lastWatched.episodeSlug);
      if (found) return found;
    }

    return episodes[0];
  }, [episodes, episode, watchHistory]);

  const currentEpIndex = useMemo(() => {
    if (!currentEpisode || !episodes) return -1;
    return episodes.findIndex(ep => ep.slug === currentEpisode.slug);
  }, [episodes, currentEpisode]);

  const currentEpNum = useMemo(() => {
    if (!currentEpisode) return 1;
    return parseEpisodeNumber(currentEpisode.name);
  }, [currentEpisode]);

  const currentArc = useMemo(() => {
    return getArcByEpisode(currentEpNum);
  }, [currentEpNum]);

  // Save to watch history when episode changes
  useEffect(() => {
    if (onWatchEpisode && currentEpisode && details) {
      const moviePayload = {
        id: details.id || 'dao-hai-tac',
        name: ONE_PIECE_INFO.name,
        slug: details.slug || 'dao-hai-tac',
        posterUrl: ONE_PIECE_INFO.bannerImg,
        thumbUrl: ONE_PIECE_INFO.bannerImg,
        year: 1999,
        quality: 'FHD',
        lang: currentServer?.serverName || 'Vietsub',
        source: currentSource
      };
      onWatchEpisode(moviePayload, currentEpisode, currentServer?.serverName || 'Vietsub');
    }
  }, [currentEpisode, currentServer, onWatchEpisode, details, currentSource]);

  // Scroll to player when episode param changes in URL
  const prevEpRef = useRef(episode);
  useEffect(() => {
    if (episode && prevEpRef.current !== episode) {
      prevEpRef.current = episode;
      if (playerContainerRef.current) {
        playerContainerRef.current.scrollIntoView({ behavior: 'smooth', block: 'center' });
      }
    }
  }, [episode]);

  // Smooth scroll to section
  const scrollToSection = (id) => {
    const el = document.getElementById(id);
    if (el) {
      el.scrollIntoView({ behavior: 'smooth' });
    }
  };

  const handleSelectSource = (newSource) => {
    if (newSource === currentSource) return;
    setCurrentSource(newSource);
    setActiveServerIdx(0);
  };

  // Filter episodes by Arc and Search
  const filteredEpisodes = useMemo(() => {
    if (!episodes) return [];
    let list = [...episodes];

    if (selectedArcId !== 'all') {
      const arc = ONE_PIECE_ARCS.find(a => a.id === selectedArcId);
      if (arc) {
        list = list.filter(ep => {
          const num = parseEpisodeNumber(ep.name);
          return num >= arc.range[0] && num <= arc.range[1];
        });
      }
    }

    if (episodeSearch.trim()) {
      const q = episodeSearch.toLowerCase().trim();
      list = list.filter(ep => 
        ep.name.toLowerCase().includes(q) || 
        ep.slug.toLowerCase().includes(q)
      );
    }

    return list;
  }, [episodes, selectedArcId, episodeSearch]);

  const CHUNK_SIZE = 100;
  const totalChunks = Math.ceil(filteredEpisodes.length / CHUNK_SIZE);
  const currentChunkEpisodes = useMemo(() => {
    if (filteredEpisodes.length <= CHUNK_SIZE) return filteredEpisodes;
    const start = pageChunk * CHUNK_SIZE;
    return filteredEpisodes.slice(start, start + CHUNK_SIZE);
  }, [filteredEpisodes, pageChunk]);

  useEffect(() => {
    setPageChunk(0);
  }, [selectedArcId, episodeSearch]);

  const handleSelectEpisode = (ep) => {
    navigate(`/one-piece/${ep.slug}`);
    if (playerContainerRef.current) {
      playerContainerRef.current.scrollIntoView({ behavior: 'smooth', block: 'center' });
    }
  };

  const handlePrevEpisode = () => {
    if (currentEpIndex > 0) {
      const prevEp = episodes[currentEpIndex - 1];
      navigate(`/one-piece/${prevEp.slug}`);
    }
  };

  const handleNextEpisode = () => {
    if (currentEpIndex < episodes.length - 1) {
      const nextEp = episodes[currentEpIndex + 1];
      navigate(`/one-piece/${nextEp.slug}`);
    }
  };

  const isFavorited = useMemo(() => {
    return watchlist.some(item => item.id === 'dao-hai-tac' || item.slug === 'dao-hai-tac');
  }, [watchlist]);

  const handleToggleFavorite = () => {
    if (toggleWatchlist) {
      toggleWatchlist({
        id: 'dao-hai-tac',
        slug: 'dao-hai-tac',
        apiSource: currentSource,
        name: ONE_PIECE_INFO.name,
        originName: ONE_PIECE_INFO.originName,
        thumbUrl: ONE_PIECE_INFO.bannerImg,
        posterUrl: ONE_PIECE_INFO.bannerImg,
        year: '1999',
        quality: 'FHD',
        lang: currentServer?.serverName || 'Vietsub'
      });
    }
  };

  const handleShare = () => {
    const url = window.location.href;
    if (navigator.clipboard) {
      navigator.clipboard.writeText(url).then(() => {
        setCopiedLink(true);
        setTimeout(() => setCopiedLink(false), 2500);
      });
    }
  };

  if (loading) {
    return (
      <div className="onepiece-loading-screen">
        <div className="onepiece-loading-box">
          <StrawHatSkull size={64} className="onepiece-skull-spin" />
          <h2 className="onepiece-loading-title">ĐANG CĂNG BUỒM RA KHƠI...</h2>
          <p className="onepiece-loading-desc">Đang tải toàn bộ dữ liệu Đại Hải Trình One Piece từ nguồn API</p>
          <div className="onepiece-loading-progress-bar">
            <div className="onepiece-progress-bar-fill"></div>
          </div>
        </div>
      </div>
    );
  }

  return (
    <div className={`onepiece-website-root ${isTheaterMode ? 'theater-mode' : ''}`}>
      {/* Background Ambience */}
      <div className="op-web-ocean-ambient"></div>
      <div className="op-web-grain-ambient"></div>

      {/* 1. TOP NAVBAR (Matching Reference: Home, About, Characters, Arcs, Awards) */}
      <nav className="op-web-navbar">
        <div className="op-web-navbar-inner">
          {/* Logo */}
          <div className="op-web-nav-logo" onClick={() => scrollToSection('home')}>
            <StrawHatSkull size={34} className="op-nav-skull-icon" />
            <div className="op-nav-logo-text">
              <span className="op-logo-one">ONE</span>
              <span className="op-logo-piece">PIECE</span>
            </div>
          </div>

          {/* Navigation Links */}
          <div className="op-web-nav-links">
            <button onClick={() => scrollToSection('home')} className="op-nav-link active">Home</button>
            <button onClick={() => scrollToSection('about')} className="op-nav-link">About</button>
            <button onClick={() => scrollToSection('characters')} className="op-nav-link">Characters</button>
            <button onClick={() => scrollToSection('watch')} className="op-nav-link watch-glow">Watch</button>
            <button onClick={() => scrollToSection('arcs')} className="op-nav-link">Arcs</button>
            <button onClick={() => scrollToSection('awards')} className="op-nav-link">Awards</button>
          </div>

          {/* Quick Actions */}
          <div className="op-web-nav-actions">
            <button 
              onClick={() => navigate('/')} 
              className="op-nav-back-pill"
              title="Về App Movie"
            >
              <ArrowLeft size={16} />
              <span>Về App</span>
            </button>
            <button 
              onClick={handleToggleFavorite} 
              className={`op-nav-action-pill ${isFavorited ? 'favorited' : ''}`}
              title="Kho Báu Yêu Thích"
            >
              <Star size={16} fill={isFavorited ? '#fbbf24' : 'none'} stroke={isFavorited ? '#fbbf24' : 'currentColor'} />
            </button>
            <button 
              onClick={handleShare} 
              className="op-nav-action-pill" 
              title="Chia sẻ"
            >
              {copiedLink ? <Check size={16} color="#4ade80" /> : <Share2 size={16} />}
            </button>
          </div>
        </div>
      </nav>

      {/* 2. HERO SHOWCASE SECTION (Exact Match to User Reference Image!) */}
      <section id="home" className="op-hero-showcase-section">
        <div className="op-hero-container">
          {/* Left Content */}
          <div className="op-hero-left">
            <div className="op-hero-japanese-title">ワンピース</div>
            <h1 className="op-hero-main-heading">One Piece</h1>
            <p className="op-hero-synopsis">
              Gol D. Roger - Vua Hải Tặc huyền thoại trước lúc bị xử tử đã tiết lộ về kho báu vĩ đại nhất thế giới "One Piece" được giấu ở Đại Hải Trình (Grand Line). Lời trăn trối ấy đã khai mở kỷ nguyên Đại Hải Tặc! Cậu bé Monkey D. Luffy mang ước mơ trở thành Tân Vua Hải Tặc cùng đồng đội kiệt xuất trên con tàu Thousand Sunny bắt đầu hành trình vĩ đại tìm kiếm tự do tuyệt đối.
            </p>

            <div className="op-hero-cta-group">
              <button 
                onClick={() => scrollToSection('watch')} 
                className="op-hero-watch-btn"
                id="hero-watch-button"
              >
                <Play size={18} fill="#fff" stroke="#fff" />
                <span>Watch</span>
              </button>
              
              <button 
                onClick={() => scrollToSection('characters')} 
                className="op-hero-secondary-btn"
              >
                <Users size={18} />
                <span>Băng Mũ Rơm</span>
              </button>
            </div>

            <div className="op-hero-stats-row">
              <div className="op-stat-item">
                <span className="op-stat-num">1200+</span>
                <span className="op-stat-label">Tập phim chuẩn</span>
              </div>
              <div className="op-stat-divider"></div>
              <div className="op-stat-item">
                <span className="op-stat-num">25+</span>
                <span className="op-stat-label">Năm phát sóng</span>
              </div>
              <div className="op-stat-divider"></div>
              <div className="op-stat-item">
                <span className="op-stat-num">3 Nguồn</span>
                <span className="op-stat-label">API Tốc độ cao</span>
              </div>
            </div>
          </div>

          {/* Right Visual: Straw Hat Crew Collage (Exact Style from Image) */}
          <div className="op-hero-right">
            <div className="op-crew-image-wrapper">
              <img 
                src="/images/onepiece/straw_hat_crew.jpg" 
                alt="Straw Hat Pirates Crew - Luffy, Zoro, Sanji, Nami, Usopp, Chopper, Robin, Franky, Brook, Jinbe"
                className="op-crew-hero-img"
              />
              <div className="op-crew-glow-ring"></div>
            </div>
          </div>
        </div>
      </section>

      {/* 3. CHARACTERS SHOWCASE SECTION (Straw Hat Pirates) */}
      <section id="characters" className="op-section op-characters-section">
        <div className="op-section-header">
          <div className="op-section-badge">
            <Users size={16} /> BĂNG HẢI TẶC MŨ RƠM
          </div>
          <h2 className="op-section-title">STRAW HAT PIRATES CREW</h2>
          <p className="op-section-sub">10 thành viên kiệt xuất cùng chung lời thề sinh tử trên con tàu Thousand Sunny</p>
        </div>

        <div className="op-characters-grid">
          {STRAW_HAT_PIRATES.map(char => {
            const isSelected = selectedCharacter.id === char.id;
            return (
              <div 
                key={char.id} 
                className={`op-char-card ${isSelected ? 'active' : ''}`}
                onClick={() => setSelectedCharacter(char)}
                style={{ '--char-theme': char.color }}
              >
                <div className="op-char-wanted-header">
                  <span className="op-char-wanted-tag">WANTED</span>
                  <span className="op-char-bounty-val">{char.bounty}</span>
                </div>
                <div className="op-char-info">
                  <h3 className="op-char-name">{char.name}</h3>
                  <span className="op-char-role">{char.role}</span>
                  <span className="op-char-alias">{char.alias}</span>
                </div>
                <div className="op-char-power">
                  <strong>Năng lực:</strong> {char.fruit}
                </div>
              </div>
            );
          })}
        </div>

        {/* Selected Character Spotlight Drawer */}
        {selectedCharacter && (
          <div className="op-character-spotlight-box" style={{ borderColor: selectedCharacter.color }}>
            <div className="op-spotlight-header">
              <div className="op-spotlight-bounty-badge">
                <span className="op-bounty-txt">TIỀN TRUY NÃ</span>
                <span className="op-bounty-num">{selectedCharacter.bounty}</span>
              </div>
              <div>
                <h3 className="op-spotlight-name" style={{ color: selectedCharacter.color }}>
                  {selectedCharacter.name} ({selectedCharacter.japanese})
                </h3>
                <span className="op-spotlight-alias">{selectedCharacter.alias} • {selectedCharacter.role}</span>
              </div>
            </div>
            <p className="op-spotlight-desc">{selectedCharacter.desc}</p>
            <div className="op-spotlight-meta-row">
              <div className="op-spotlight-pill">
                <strong>Trái Ác Quỷ / Võ Kỹ:</strong> {selectedCharacter.fruit}
              </div>
              <div className="op-spotlight-pill">
                <strong>Haki & Kỹ Năng:</strong> {selectedCharacter.haki}
              </div>
            </div>
          </div>
        )}
      </section>

      {/* 4. WATCH / VIDEO PLAYER SECTION (Pure API Sources - NO HLS toggle) */}
      <section id="watch" className="op-section op-watch-section" ref={watchSectionRef}>
        <div className="op-section-header">
          <div className="op-section-badge">
            <Tv size={16} /> TRÌNH PHÁT TRỰC TUYẾN
          </div>
          <h2 className="op-section-title">XEM PHIM ONE PIECE</h2>
          <p className="op-section-sub">Phát mượt mà từ 3 nguồn API tốc độ cao, hỗ trợ Vietsub & Lồng Tiếng trọn bộ</p>
        </div>

        {/* API Source Switcher */}
        <div className="op-watch-source-bar">
          <div className="op-source-bar-title">
            <Database size={16} color="#fbbf24" />
            <span>CHỌN NGUỒN PHÁT API:</span>
          </div>
          <div className="op-source-btn-group">
            {API_SOURCE_OPTIONS.map(src => {
              const isActive = currentSource === src.id;
              return (
                <button
                  key={src.id}
                  className={`op-source-btn ${isActive ? 'active' : ''}`}
                  onClick={() => handleSelectSource(src.id)}
                >
                  <span className="op-source-indicator"></span>
                  <span className="op-source-btn-name">{src.name}</span>
                  <span className="op-source-btn-desc">{src.desc}</span>
                </button>
              );
            })}
          </div>
          {fetchingSource && (
            <div className="op-source-loading-badge">
              <Loader2 size={14} className="op-spin" />
              <span>Đang tải {currentSource.toUpperCase()}...</span>
            </div>
          )}
        </div>

        {/* Main 2-Column Watch Grid */}
        <div className="op-watch-main-grid">
          
          {/* Player & Current Episode */}
          <div className="op-player-column">
            
            <div className="op-player-container-card" ref={playerContainerRef}>
              {/* Player Topbar */}
              <div className="op-player-top-bar">
                <div className="op-current-ep-pill">
                  <PirateWheel size={16} className="op-spin-wheel" />
                  <span className="op-ep-name">
                    {currentEpisode ? currentEpisode.name : 'Đang tải...'}
                  </span>
                  {currentArc && (
                    <span className="op-arc-chip" style={{ backgroundColor: `${currentArc.color}22`, borderColor: currentArc.color, color: currentArc.color }}>
                      {currentArc.name}
                    </span>
                  )}
                </div>

                <div className="op-player-right-source-tag">
                  <span className="op-active-source-badge">
                    Nguồn: {currentSource.toUpperCase()}
                  </span>
                </div>
              </div>

              {/* Viewport 16:9 Clean (Direct API Official Player - Zero HLS Errors) */}
              <div className="onepiece-player-viewport">
                {currentEpisode ? (
                  <iframe
                    key={`${currentSource}-${activeServerIdx}-${currentEpisode.slug}`}
                    src={currentEpisode.linkEmbed || currentEpisode.linkM3u8}
                    title={`One Piece - ${currentEpisode.name}`}
                    allowFullScreen
                    className="onepiece-embed-frame"
                    allow="accelerometer; autoplay; clipboard-write; encrypted-media; gyroscope; picture-in-picture"
                    scrolling="no"
                    frameBorder="0"
                  />
                ) : (
                  <div className="onepiece-player-placeholder">
                    <StrawHatSkull size={48} />
                    <p>Chọn tập để bắt đầu dong buồm ra khơi</p>
                  </div>
                )}
              </div>

              {/* Player Bottom Bar */}
              <div className="op-player-bottom-bar">
                <div className="op-nav-ep-btns">
                  <button 
                    onClick={handlePrevEpisode}
                    disabled={currentEpIndex <= 0}
                    className="op-nav-step-btn"
                  >
                    <SkipBack size={16} />
                    <span>Tập Trước</span>
                  </button>
                  <button 
                    onClick={handleNextEpisode}
                    disabled={currentEpIndex >= episodes.length - 1}
                    className="op-nav-step-btn primary"
                  >
                    <span>Tập Tiếp</span>
                    <SkipForward size={16} />
                  </button>
                </div>

                {/* Server Switcher (Vietsub / Lồng Tiếng) */}
                <div className="op-servers-switch-group">
                  <span className="op-servers-label">
                    <Volume2 size={15} /> Bản dịch:
                  </span>
                  <div className="op-server-chips-list">
                    {details?.servers?.map((srv, idx) => (
                      <button
                        key={idx}
                        className={`op-server-chip ${activeServerIdx === idx ? 'active' : ''}`}
                        onClick={() => setActiveServerIdx(idx)}
                      >
                        <span className="op-server-name">{srv.serverName}</span>
                        <span className="op-server-count">({srv.episodes?.length || 0})</span>
                      </button>
                    ))}
                  </div>
                </div>

                {/* Theater Mode */}
                <button 
                  onClick={() => setIsTheaterMode(prev => !prev)}
                  className={`op-theater-toggle-btn ${isTheaterMode ? 'active' : ''}`}
                  title="Chế độ rạp chiếu phim"
                >
                  <Layers size={16} />
                  <span>Rạp chiếu</span>
                </button>
              </div>
            </div>

            {/* Current Episode Info Parchment Card */}
            <div className="op-episode-parchment-box">
              <div className="op-parchment-top">
                <span className="op-parchment-bounty-badge">DEAD OR ALIVE</span>
                <span className="op-parchment-saga-name" style={{ color: currentArc.color }}>
                  {currentArc.name} ({currentArc.japanese})
                </span>
              </div>
              <h3 className="op-parchment-ep-title">
                One Piece - {currentEpisode?.name}
              </h3>
              <p className="op-parchment-desc">{currentArc.desc}</p>
            </div>

          </div>

          {/* Episode Grid & Saga Filter Column */}
          <div className="op-episodes-column">
            
            {/* Arcs Quick Filter Bar */}
            <div className="op-arcs-quick-bar">
              <div className="op-arcs-quick-title">
                <Compass size={18} color="#fbbf24" />
                <span>CHỌN SAGA / ARC:</span>
              </div>
              <div className="op-arcs-pills-row">
                {ONE_PIECE_ARCS.map(arc => (
                  <button
                    key={arc.id}
                    onClick={() => setSelectedArcId(arc.id)}
                    className={`op-arc-pill ${selectedArcId === arc.id ? 'active' : ''}`}
                    style={{ '--arc-col': arc.color }}
                  >
                    <span>{arc.name}</span>
                    <small>{arc.badge}</small>
                  </button>
                ))}
              </div>
            </div>

            {/* Episodes List Card */}
            <div className="op-episodes-list-card">
              <div className="op-ep-filter-header">
                <div className="op-ep-counter">
                  <StrawHatSkull size={18} />
                  <span>
                    Danh sách tập: <strong>{filteredEpisodes.length} tập</strong>
                  </span>
                </div>

                <div className="op-ep-search-box">
                  <Search size={15} className="op-search-icon" />
                  <input 
                    type="text" 
                    placeholder="Tìm tập (VD: 1071, 1089...)..."
                    value={episodeSearch}
                    onChange={(e) => setEpisodeSearch(e.target.value)}
                  />
                </div>
              </div>

              {totalChunks > 1 && (
                <div className="op-pagination-chunks">
                  <span className="op-chunk-label">Trang:</span>
                  <div className="op-chunk-buttons">
                    {Array.from({ length: totalChunks }, (_, i) => {
                      const start = i * CHUNK_SIZE + 1;
                      const end = Math.min((i + 1) * CHUNK_SIZE, filteredEpisodes.length);
                      return (
                        <button
                          key={i}
                          className={`op-chunk-btn ${pageChunk === i ? 'active' : ''}`}
                          onClick={() => setPageChunk(i)}
                        >
                          {start} - {end}
                        </button>
                      );
                    })}
                  </div>
                </div>
              )}

              {/* Wanted Poster Grid */}
              <div className="op-episodes-grid">
                {currentChunkEpisodes.map((ep, idx) => {
                  const epNum = parseEpisodeNumber(ep.name);
                  const isSelected = currentEpisode?.slug === ep.slug;

                  return (
                    <button
                      key={ep.slug || idx}
                      onClick={() => handleSelectEpisode(ep)}
                      className={`op-episode-card ${isSelected ? 'selected' : ''}`}
                      title={ep.name}
                    >
                      <div className="op-card-wanted-header">
                        <span className="op-card-wanted-title">WANTED</span>
                        <span className="op-card-bounty">฿ {epNum}</span>
                      </div>

                      <div className="op-card-center-icon">
                        {isSelected ? (
                          <div className="op-playing-pulse">
                            <Play size={16} fill="#dc2626" stroke="#dc2626" />
                          </div>
                        ) : (
                          <StrawHatSkull size={20} className="op-card-skull-watermark" />
                        )}
                      </div>

                      <div className="op-card-footer">
                        <span className="op-card-ep-number">{ep.name}</span>
                      </div>
                    </button>
                  );
                })}
              </div>

              {filteredEpisodes.length === 0 && (
                <div className="op-episodes-empty">
                  <Compass size={36} color="#64748b" />
                  <p>Không tìm thấy tập nào cho từ khóa "{episodeSearch}"</p>
                  <button onClick={() => { setEpisodeSearch(''); setSelectedArcId('all'); }} className="op-reset-btn">
                    Tất cả các tập
                  </button>
                </div>
              )}

            </div>

          </div>

        </div>
      </section>

      {/* 5. ABOUT SECTION */}
      <section id="about" className="op-section op-about-section">
        <div className="op-section-header">
          <div className="op-section-badge">
            <BookOpen size={16} /> VŨ TRỤ ĐẠI HẢI TRÌNH
          </div>
          <h2 className="op-section-title">ABOUT ONE PIECE</h2>
          <p className="op-section-sub">Kiệt tác Manga & Anime vĩ đại nhất lịch sử của tác giả Eiichiro Oda</p>
        </div>

        <div className="op-about-features-grid">
          <div className="op-about-feature-box">
            <div className="op-feature-icon-circle red">
              <Skull size={24} />
            </div>
            <h3>Kho Báu One Piece</h3>
            <p>
              Kho báu huyền thoại do Vua Hải Tặc Gol D. Roger để lại tại hòn đảo cuối cùng của Grand Line - Laugh Tale. Chỉ những người có thể giải mã 4 khối Road Poneglyph mới có thể đến được đó.
            </p>
          </div>

          <div className="op-about-feature-box">
            <div className="op-feature-icon-circle gold">
              <Flame size={24} />
            </div>
            <h3>Trái Ác Quỷ (Devil Fruits)</h3>
            <p>
              Những quả thần bí ban tặng năng lực siêu nhiên nhưng tước đi khả năng bơi lội. Gồm 3 hệ: Paramecia (Siêu nhiên), Zoan (Động vật / Thần thoại) và Logia (Nguyên tố tự nhiên).
            </p>
          </div>

          <div className="op-about-feature-box">
            <div className="op-feature-icon-circle blue">
              <Zap size={24} />
            </div>
            <h3>Sức Mạnh Haki (Bá Khí)</h3>
            <p>
              Nguồn sức mạnh tiềm ẩn trong ý chí gồm: Haki Quan Sát (Kenbunshoku), Haki Vũ Trang (Busoshoku) và Haki Bá Vương (Haoshoku) - chỉ một trong một triệu người mới sở hữu khí chất đế vương.
            </p>
          </div>

          <div className="op-about-feature-box">
            <div className="op-feature-icon-circle cyan">
              <Ship size={24} />
            </div>
            <h3>Chiến Hạm Thousand Sunny</h3>
            <p>
              Con tàu báu vật được đóng từ Gỗ Bảo Thụ Adam bởi Franky tại Water 7. Mang trong mình ước mơ cùng Vua Hải Tặc tương lai đi đến tận cùng thế giới.
            </p>
          </div>
        </div>
      </section>

      {/* 6. ARCS SECTION */}
      <section id="arcs" className="op-section op-arcs-section">
        <div className="op-section-header">
          <div className="op-section-badge">
            <Compass size={16} /> HẢI TRÌNH GRAND LINE
          </div>
          <h2 className="op-section-title">CHRONOLOGICAL SAGAS & ARCS</h2>
          <p className="op-section-sub">Toàn bộ 11 Đại Saga trong hành trình phiêu lưu của Băng Mũ Rơm</p>
        </div>

        <div className="op-arcs-timeline-grid">
          {ONE_PIECE_ARCS.filter(a => a.id !== 'all').map((arc, idx) => (
            <div 
              key={arc.id} 
              className="op-arc-timeline-card"
              onClick={() => {
                setSelectedArcId(arc.id);
                scrollToSection('watch');
              }}
              style={{ '--arc-accent': arc.color }}
            >
              <div className="op-arc-card-top">
                <span className="op-arc-number">SAGA #{idx + 1}</span>
                <span className="op-arc-range-badge" style={{ color: arc.color, borderColor: arc.color }}>
                  {arc.badge}
                </span>
              </div>
              <h3 className="op-arc-title">{arc.name}</h3>
              <span className="op-arc-jp">{arc.japanese}</span>
              <p className="op-arc-summary">{arc.desc}</p>
              <button className="op-arc-watch-cta" style={{ color: arc.color }}>
                <span>Xem Saga này</span>
                <ChevronRight size={16} />
              </button>
            </div>
          ))}
        </div>
      </section>

      {/* 7. AWARDS & RECORDS SECTION */}
      <section id="awards" className="op-section op-awards-section">
        <div className="op-section-header">
          <div className="op-section-badge">
            <Trophy size={16} /> KỶ LỤC & THÀNH TỰU
          </div>
          <h2 className="op-section-title">AWARDS & WORLD RECORDS</h2>
          <p className="op-section-sub">Những kỷ lục thế giới vô tiền khoáng hậu của thương hiệu One Piece</p>
        </div>

        <div className="op-awards-cards-grid">
          <div className="op-award-card">
            <div className="op-award-medal">🏆</div>
            <h3>Kỷ Lục Guinness Thế Giới</h3>
            <p className="op-award-highlight">516,000,000+ Bản In</p>
            <p>
              Được Tổ chức Kỷ lục Guinness thế giới vinh danh là bộ truyện tranh do một tác giả duy nhất sáng tác có số lượng bản in phát hành nhiều nhất trong lịch sử nhân loại.
            </p>
          </div>

          <div className="op-award-card">
            <div className="op-award-medal">⭐</div>
            <h3>Tập Phim Điểm 9.8/10 IMDb</h3>
            <p className="op-award-highlight">Tập 1015 & Tập 1071</p>
            <p>
              Tập 1015 (Rơm Mũ Luffy - Người trở thành Vua Hải Tặc) và Tập 1071 (Thức tỉnh Gear 5 Thần Mặt Trời Nika) trở thành hiện tượng toàn cầu làm sập các trang phát phim trực tuyến.
            </p>
          </div>

          <div className="op-award-card">
            <div className="op-award-medal">👑</div>
            <h3>Văn Hóa Đại Chúng Toàn Cầu</h3>
            <p className="op-award-highlight">25 Năm Huy Hoàng</p>
            <p>
              Hơn 25 năm gắn liền với tuổi thơ của hàng triệu khán giả khắp năm châu, chuyển thể thành công bom tấn Live-Action #1 Netflix tại hơn 84 quốc gia.
            </p>
          </div>
        </div>
      </section>

      {/* Footer */}
      <footer className="op-web-footer">
        <div className="op-footer-inner">
          <StrawHatSkull size={40} className="op-footer-skull" />
          <h3 className="op-footer-title">ONE PIECE • ĐẠI HẢI TRÌNH</h3>
          <p className="op-footer-desc">
            Bản quyền thuộc về Eiichiro Oda / Shueisha, Toei Animation. Dữ liệu phát trực tuyến đồng bộ từ KKPhim, VSMOV và Nguồn C.
          </p>
          <div className="op-footer-links">
            <button onClick={() => scrollToSection('home')}>Home</button>
            <button onClick={() => scrollToSection('about')}>About</button>
            <button onClick={() => scrollToSection('characters')}>Characters</button>
            <button onClick={() => scrollToSection('watch')}>Watch</button>
            <button onClick={() => scrollToSection('arcs')}>Arcs</button>
            <button onClick={() => scrollToSection('awards')}>Awards</button>
          </div>
          <div className="op-footer-copy">
            © 2026 One Piece Dedicated Portal • Built with Pirate Spirit 🏴‍☠️
          </div>
        </div>
      </footer>

    </div>
  );
};

export default OnePiece;

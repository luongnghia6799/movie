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
  Swords, 
  Search, 
  Flame, 
  Tv, 
  Crown, 
  Share2, 
  Layers,
  ChevronRight,
  MonitorPlay,
  RotateCcw,
  Loader2,
  Zap,
  Shield,
  Eye,
  Disc,
  Compass
} from 'lucide-react';
import { YUGIOH_SAGAS, YUGIOH_INFO } from '../data/yugiohEpisodes';
import { getYugiohFullDetails, getSagaByEpisode } from '../services/yugiohService';
import CustomPlayer from '../components/CustomPlayer';
import './Yugioh.css';

// SVG Biểu tượng Con Mắt Ngàn Năm (Millennium Eye)
const MillenniumEye = ({ size = 20, className = "" }) => (
  <svg width={size} height={size} viewBox="0 0 100 100" fill="none" xmlns="http://www.w3.org/2000/svg" className={className}>
    <path d="M50 15C25 15 5 50 5 50C5 50 25 85 50 85C75 85 95 50 95 50C95 50 75 15 50 15Z" stroke="#fbbf24" strokeWidth="6" strokeLinejoin="round" fill="rgba(245, 158, 11, 0.15)"/>
    <circle cx="50" cy="50" r="18" fill="#fbbf24" stroke="#d97706" strokeWidth="4"/>
    <circle cx="50" cy="50" r="8" fill="#000"/>
    <path d="M50 5V18M50 82V95M15 50H5M95 50H85" stroke="#fbbf24" strokeWidth="6" strokeLinecap="round"/>
    <path d="M50 25L54 36H46L50 25Z" fill="#fbbf24"/>
  </svg>
);

// SVG Ngôi sao Level TCG Yugioh (Ngọc đỏ viền vàng)
const YugiohLevelStar = ({ size = 13 }) => (
  <svg width={size} height={size} viewBox="0 0 24 24" fill="none" xmlns="http://www.w3.org/2000/svg">
    <circle cx="12" cy="12" r="10.5" fill="#f59e0b" stroke="#78350f" strokeWidth="1.5"/>
    <circle cx="12" cy="12" r="8.5" fill="radial-gradient(circle, #ef4444 0%, #b91c1c 100%)" />
    <path d="M12 4L14.2 9.5L20 10.2L15.6 14.1L16.9 19.8L12 16.8L7.1 19.8L8.4 14.1L4 10.2L9.8 9.5L12 4Z" fill="#fbbf24" stroke="#78350f" strokeWidth="0.8"/>
  </svg>
);

// Attribute Badge (DARK, LIGHT, DIVINE)
const YugiohAttribute = ({ type = "DARK" }) => {
  const colors = {
    DARK: { bg: '#581c87', border: '#a855f7', text: '#e9d5ff', label: 'DARK' },
    DIVINE: { bg: '#854d0e', border: '#facc15', text: '#fef08a', label: 'DIVINE' },
    LIGHT: { bg: '#ca8a04', border: '#fde047', text: '#fffbeb', label: 'LIGHT' }
  };
  const c = colors[type] || colors.DARK;
  return (
    <span 
      className="yugioh-attribute-badge" 
      style={{ backgroundColor: c.bg, borderColor: c.border, color: c.text }}
      title={`Thuộc tính: ${c.label}`}
    >
      {c.label}
    </span>
  );
};

const Yugioh = ({ watchlist = [], watchHistory = [], toggleWatchlist, onWatchEpisode }) => {
  const { episode } = useParams();
  const navigate = useNavigate();
  const playerContainerRef = useRef(null);

  const [loading, setLoading] = useState(true);
  const [details, setDetails] = useState(null);
  const [activeServerIdx, setActiveServerIdx] = useState(0); // 0 = Lồng Tiếng HTV2, 1 = Vietsub
  const [playerMode, setPlayerMode] = useState('custom'); // 'custom' (HLS) | 'embed'
  const [selectedSagaId, setSelectedSagaId] = useState(1);
  const [episodeSearch, setEpisodeSearch] = useState('');
  const [isTheaterMode, setIsTheaterMode] = useState(false);
  const [copiedLink, setCopiedLink] = useState(false);

  // Load details from API
  useEffect(() => {
    let active = true;
    getYugiohFullDetails().then(data => {
      if (active) {
        setDetails(data);
        setLoading(false);
      }
    });
    return () => { active = false; };
  }, []);

  const currentServer = useMemo(() => {
    if (!details || !details.servers || details.servers.length === 0) return null;
    return details.servers[activeServerIdx] || details.servers[0];
  }, [details, activeServerIdx]);

  const episodeList = useMemo(() => {
    return currentServer?.episodes || [];
  }, [currentServer]);

  // Current active episode index
  const activeEpisodeIdx = useMemo(() => {
    if (episodeList.length === 0) return 0;
    if (episode) {
      const cleanEp = parseInt(episode.replace(/\D/g, ''), 10);
      if (!isNaN(cleanEp)) {
        const foundIdx = episodeList.findIndex(e => {
          const num = parseInt(e.name.replace(/\D/g, ''), 10);
          return num === cleanEp;
        });
        if (foundIdx !== -1) return foundIdx;
      }
      const slugIdx = episodeList.findIndex(e => e.slug === episode || e.slug === `tap-${episode}`);
      if (slugIdx !== -1) return slugIdx;
    }

    // Fallback: check history
    const historyItem = watchHistory.find(item => item.slug === 'vua-tro-choi-2000' || item.slug === 'yugioh-htv2');
    if (historyItem && historyItem.lastEpisodeSlug) {
      const histIdx = episodeList.findIndex(e => e.slug === historyItem.lastEpisodeSlug);
      if (histIdx !== -1) return histIdx;
    }

    return 0;
  }, [episode, episodeList, watchHistory]);

  const currentEpisode = useMemo(() => {
    return episodeList[activeEpisodeIdx] || episodeList[0] || null;
  }, [episodeList, activeEpisodeIdx]);

  const currentEpNum = useMemo(() => {
    if (!currentEpisode) return 1;
    const num = parseInt(currentEpisode.name.replace(/\D/g, ''), 10);
    return isNaN(num) ? activeEpisodeIdx + 1 : num;
  }, [currentEpisode, activeEpisodeIdx]);

  const currentSaga = useMemo(() => {
    return getSagaByEpisode(currentEpNum);
  }, [currentEpNum]);

  // Sync selected Saga tab when episode changes
  useEffect(() => {
    if (currentSaga) {
      setSelectedSagaId(currentSaga.id);
    }
  }, [currentSaga]);

  // Record to Continue Watching history
  useEffect(() => {
    if (onWatchEpisode && currentEpisode && details) {
      const moviePayload = {
        id: details.id || 'vua-tro-choi-2000',
        name: "Vua Trò Chơi: Yu-Gi-Oh! (HTV2)",
        slug: 'vua-tro-choi-2000',
        posterUrl: details.posterUrl || YUGIOH_INFO.posterUrl,
        thumbUrl: details.thumbUrl || YUGIOH_INFO.bannerUrl,
        year: 2000,
        quality: details.quality || 'FHD',
        lang: currentServer?.serverName || 'Lồng Tiếng HTV2',
        source: 'kkphim'
      };
      onWatchEpisode(moviePayload, currentEpisode, currentServer?.serverName || 'Lồng Tiếng');
    }
  }, [currentEpisode, currentServer, details, onWatchEpisode]);

  const isFavorited = useMemo(() => {
    return watchlist.some(item => item.slug === 'vua-tro-choi-2000' || item.slug === YUGIOH_INFO.slug);
  }, [watchlist]);

  const handleToggleFavorite = () => {
    if (toggleWatchlist) {
      toggleWatchlist({
        id: 'vua-tro-choi-2000',
        name: "Vua Trò Chơi: Yu-Gi-Oh! Duel Monsters",
        slug: 'vua-tro-choi-2000',
        posterUrl: details?.posterUrl || YUGIOH_INFO.posterUrl,
        thumbUrl: details?.thumbUrl || YUGIOH_INFO.bannerUrl,
        year: 2000,
        quality: 'FHD',
        lang: 'HTV2 Lồng Tiếng',
        source: 'kkphim'
      });
    }
  };

  const handleSelectEpisode = (idx) => {
    const target = episodeList[idx];
    if (target) {
      const num = parseInt(target.name.replace(/\D/g, ''), 10) || (idx + 1);
      navigate(`/yugioh/${num}`);
      if (playerContainerRef.current) {
        playerContainerRef.current.scrollIntoView({ behavior: 'smooth', block: 'start' });
      }
    }
  };

  const handlePrevEpisode = () => {
    if (activeEpisodeIdx > 0) {
      handleSelectEpisode(activeEpisodeIdx - 1);
    }
  };

  const handleNextEpisode = () => {
    if (activeEpisodeIdx < episodeList.length - 1) {
      handleSelectEpisode(activeEpisodeIdx + 1);
    }
  };

  const handleShare = () => {
    const url = window.location.href;
    if (navigator.clipboard) {
      navigator.clipboard.writeText(url);
      setCopiedLink(true);
      setTimeout(() => setCopiedLink(false), 2000);
    }
  };

  // Filter episodes by selected Saga or Search query
  const filteredEpisodes = useMemo(() => {
    if (episodeSearch.trim()) {
      const q = episodeSearch.trim().toLowerCase();
      return episodeList.map((ep, idx) => ({ ...ep, originalIdx: idx })).filter(ep => {
        return ep.name.toLowerCase().includes(q) || ep.slug.toLowerCase().includes(q);
      });
    }

    const saga = YUGIOH_SAGAS.find(s => s.id === selectedSagaId);
    if (!saga) return episodeList.map((ep, idx) => ({ ...ep, originalIdx: idx }));

    return episodeList
      .map((ep, idx) => ({ ...ep, originalIdx: idx }))
      .filter(ep => {
        const num = parseInt(ep.name.replace(/\D/g, ''), 10) || (ep.originalIdx + 1);
        return num >= saga.start && num <= saga.end;
      });
  }, [episodeList, selectedSagaId, episodeSearch]);

  if (loading) {
    return (
      <div className="yugioh-page-wrapper loading-state">
        <div className="summoning-circle-spin"></div>
        <MillenniumEye size={56} className="pulsing-eye" />
        <h2 className="loading-title">IT'S TIME TO DUEL!</h2>
        <p className="loading-subtitle">Đang tải toàn bộ 224 lá bài quyết đấu Yu-Gi-Oh...</p>
      </div>
    );
  }

  return (
    <div className={`yugioh-page-wrapper ${isTheaterMode ? 'theater-active' : ''}`}>
      {/* Ancient Egyptian & Duel Field Ambience */}
      <div className="yugioh-field-lines"></div>
      <div className="yugioh-magic-circle-bg"></div>

      {/* Top Header Bar */}
      <div className="yugioh-duel-topbar">
        <div className="topbar-left">
          <button 
            className="duel-nav-btn return-home" 
            onClick={() => navigate('/')}
            title="Quay về trang chủ"
          >
            <ArrowLeft size={18} />
            <span>TRANG CHỦ</span>
          </button>

          <div className="duel-breadcrumb-tag">
            <MillenniumEye size={16} />
            <span className="gold-text">YU-GI-OH!</span>
            <ChevronRight size={13} className="divider" />
            <span className="saga-text">{currentSaga?.name}</span>
            <ChevronRight size={13} className="divider" />
            <span className="active-card-text">LÁ BÀI SỐ #{currentEpNum}</span>
          </div>
        </div>

        <div className="topbar-right">
          <button 
            className={`duel-action-btn ${isFavorited ? 'active' : ''}`}
            onClick={handleToggleFavorite}
            title={isFavorited ? "Đã thêm vào Hộp Bài (Deck)" : "Lưu vào Hộp Bài (Deck)"}
          >
            {isFavorited ? <Check size={16} /> : <Star size={16} />}
            <span>{isFavorited ? 'ĐÃ LƯU DECK' : 'LƯU VÀO DECK'}</span>
          </button>

          <button 
            className="duel-action-btn"
            onClick={handleShare}
            title="Chia sẻ trận đấu"
          >
            <Share2 size={16} />
            <span>{copiedLink ? 'ĐÃ SAO CHÉP!' : 'CHIA SẺ'}</span>
          </button>
        </div>
      </div>

      {/* SOLID VISION DUEL ARENA - VIDEO PLAYER SECTION */}
      <div className="yugioh-arena-section" ref={playerContainerRef}>
        <div className="arena-solid-vision-frame">
          {/* Top Frame Hologram Bar */}
          <div className="hologram-header-bar">
            <div className="hologram-status">
              <span className="hologram-dot"></span>
              <span className="hologram-text">KAIBA-CORP SOLID VISION 3D</span>
            </div>
            <div className="duel-life-points">
              <span className="lp-label">LP:</span>
              <span className="lp-value">4000</span>
              <span className="card-phase">TẬP {currentEpNum} / 224</span>
            </div>
          </div>

          {/* Video Player Display */}
          <div className="arena-screen-viewport">
            {playerMode === 'custom' && currentEpisode?.linkM3u8 ? (
              <CustomPlayer
                key={`custom-${currentEpisode.slug}-${currentEpisode.linkM3u8}`}
                src={currentEpisode.linkM3u8}
                linkEmbed={currentEpisode.linkEmbed}
                poster={details?.posterUrl || YUGIOH_INFO.posterUrl}
                movieTitle="Vua Trò Chơi: Yu-Gi-Oh!"
                originTitle="Yu-Gi-Oh! Duel Monsters"
                currentEpisodeName={currentEpisode.name}
                episodes={episodeList}
                activeEpisodeIdx={activeEpisodeIdx}
                onSelectEpisode={handleSelectEpisode}
                hasNextEpisode={activeEpisodeIdx < episodeList.length - 1}
                onNextEpisode={handleNextEpisode}
              />
            ) : (
              <iframe
                key={`embed-${currentEpisode?.slug}`}
                src={currentEpisode?.linkEmbed}
                title={currentEpisode?.name || "Yu-Gi-Oh Player"}
                className="yugioh-iframe"
                allowFullScreen
                allow="autoplay; encrypted-media; picture-in-picture"
                scrolling="no"
                frameBorder="0"
              />
            )}
          </div>

          {/* Hologram Duel Disk Control Strip */}
          <div className="duel-controls-strip">
            <div className="current-card-meta">
              <MillenniumEye size={20} className="eye-pulse" />
              <div className="card-info-cluster">
                <div className="card-name-title">
                  {currentEpisode?.name} • {currentServer?.serverName?.includes('Vietsub') ? 'Bản Vietsub' : 'HTV2 Thuyết Minh'}
                </div>
                <div className="card-saga-indicator">
                  <span className="saga-badge">{currentSaga?.name}</span>
                  <span className="saga-range-text">(Tập {currentSaga?.start} - {currentSaga?.end})</span>
                </div>
              </div>
            </div>

            <div className="duel-control-actions">
              {/* Server selector */}
              {details?.servers && details.servers.length > 1 && (
                <div className="server-button-group">
                  {details.servers.map((s, idx) => (
                    <button
                      key={s.serverName}
                      className={`control-btn server ${activeServerIdx === idx ? 'active' : ''}`}
                      onClick={() => setActiveServerIdx(idx)}
                      title={`Đổi server ${s.serverName}`}
                    >
                      <Zap size={14} />
                      <span>{s.serverName.includes('Lồng') ? 'HTV2 Thuyết Minh' : 'Vietsub'}</span>
                    </button>
                  ))}
                </div>
              )}

              {/* Player mode toggle */}
              <button 
                className={`control-btn mode ${playerMode === 'embed' ? 'active' : ''}`}
                onClick={() => setPlayerMode(prev => prev === 'custom' ? 'embed' : 'custom')}
                title={playerMode === 'custom' ? "Đổi sang Player Embed Dự Phòng" : "Đổi sang Player Chuẩn HLS"}
              >
                <MonitorPlay size={15} />
                <span>{playerMode === 'custom' ? 'Dự Phòng' : 'HLS Chuẩn'}</span>
              </button>

              {/* Prev / Next Turn Buttons */}
              <button 
                className="control-btn turn"
                onClick={handlePrevEpisode}
                disabled={activeEpisodeIdx <= 0}
                title="Lá bài trước"
              >
                <SkipBack size={15} />
                <span>Trước</span>
              </button>

              <button 
                className="control-btn turn primary"
                onClick={handleNextEpisode}
                disabled={activeEpisodeIdx >= episodeList.length - 1}
                title="Rút lá bài kế tiếp (Next Turn)"
              >
                <span>Tập Tiếp</span>
                <SkipForward size={15} />
              </button>

              <button 
                className={`control-btn theater ${isTheaterMode ? 'active' : ''}`}
                onClick={() => setIsTheaterMode(!isTheaterMode)}
                title="Chế độ Tắt Đèn / Rạp Phim"
              >
                <Tv size={15} />
                <span>{isTheaterMode ? 'Bật Đèn' : 'Tắt Đèn'}</span>
              </button>
            </div>
          </div>
        </div>
      </div>

      {/* YUGIOH TRADING CARD BANNER - THIẾT KẾ DẠNG LÁ BÀI MA THUẬT SIÊU TO (TCG CARD) */}
      <div className="yugioh-tcg-master-card">
        {/* Holographic foil overlay on card */}
        <div className="card-holo-foil-layer"></div>

        {/* Card Header (Tên lá bài & Thuộc tính) */}
        <div className="tcg-card-header">
          <div className="tcg-card-title-group">
            <span className="card-icon-eye">👁️</span>
            <h1 className="tcg-card-name">VUA TRÒ CHƠI: YU-GI-OH! DUEL MONSTERS</h1>
          </div>
          <YugiohAttribute type="DIVINE" />
        </div>

        {/* Card Level Stars (12 Sao Thần Bài) */}
        <div className="tcg-card-level-stars">
          {Array.from({ length: 12 }).map((_, i) => (
            <YugiohLevelStar key={i} size={15} />
          ))}
          <span className="stars-count">RANK 12 • PHARAOH ATEM</span>
        </div>

        {/* Card Content (Ảnh thẻ bài & Khung mô tả Effect) */}
        <div className="tcg-card-body-frame">
          <div className="tcg-card-artwork-box">
            <img 
              src={details?.posterUrl || YUGIOH_INFO.posterUrl} 
              alt="Yu-Gi-Oh Artwork" 
              className="tcg-card-art-img" 
            />
            <div className="artwork-rarity-stamp">1st EDITION • ULTRA RARE</div>
          </div>

          <div className="tcg-card-effect-box">
            <div className="effect-race-type">
              [ PHÁP SƯ / THẦN CỔ ĐẠI / LỒNG TIẾNG HTV2 / TRỌN BỘ 224 TẬP ]
            </div>

            <p className="effect-text">
              <strong>[Hiệu ứng Quyết Đấu]:</strong> Khi triệu hồi lá bài này, người xem được kích hoạt trọn bộ <strong>224 Tập phim huyền thoại</strong> của thời đại Duel Monsters với giọng thuyết minh lồng tiếng HTV2 kinh điển. Sức mạnh gia tăng vô hạn qua 7 Mùa giải đấu khốc liệt đối đầu với Pegasus, Marik, Dartz, Zigfried và Tà thần Zorc. Khi người chơi tập hợp đủ 3 Lá Bài Thần Cổ Đại, cánh cổng ký ức Ai Cập 3000 năm trước sẽ chính thức được khai mở!
            </p>

            <div className="effect-stats-footer">
              <div className="card-serial-code">SERIES: YGO-HTV2-2000</div>
              <div className="card-atk-def">
                <span className="stat-badge">ATK / ∞</span>
                <span className="stat-badge">DEF / ∞</span>
              </div>
            </div>
          </div>
        </div>
      </div>

      {/* DUEL ARENA - SEVEN SAGAS & CARD DECK SELECTOR */}
      <div className="yugioh-deck-section">
        <div className="deck-header-bar">
          <div className="deck-header-title">
            <Swords size={22} className="gold-icon" />
            <div>
              <h3>HỘP BÀI QUYẾT ĐẤU ({episodeList.length} LÁ BÀI / TẬP PHIM)</h3>
              <p>Chọn phân khu giải đấu trong 7 Mùa kinh điển để rút lá bài tương ứng</p>
            </div>
          </div>

          {/* Card Search Box */}
          <div className="deck-search-slot">
            <Search size={16} className="search-slot-icon" />
            <input 
              type="text" 
              placeholder="Rút lá bài số... (VD: 6, 42, 100)"
              value={episodeSearch}
              onChange={(e) => setEpisodeSearch(e.target.value)}
            />
            {episodeSearch && (
              <button className="clear-slot-btn" onClick={() => setEpisodeSearch('')}>×</button>
            )}
          </div>
        </div>

        {/* 7 Saga Arenas (Styled as Ancient Egyptian Tombs & Duel Fields) */}
        <div className="saga-arenas-grid">
          {YUGIOH_SAGAS.map(saga => {
            const isSelected = selectedSagaId === saga.id && !episodeSearch;
            const hasCurrent = currentEpNum >= saga.start && currentEpNum <= saga.end;
            return (
              <button
                key={saga.id}
                className={`arena-slot-btn ${isSelected ? 'active' : ''} ${hasCurrent ? 'summoned' : ''}`}
                onClick={() => {
                  setSelectedSagaId(saga.id);
                  setEpisodeSearch('');
                }}
              >
                <div className="arena-slot-header">
                  <span className="arena-num">MÙA #{saga.id}</span>
                  <span className="arena-tag">Tập {saga.start} - {saga.end}</span>
                </div>
                <div className="arena-name">{saga.name}</div>
                <div className="arena-sub">{saga.subName}</div>
              </button>
            );
          })}
        </div>

        {/* Active Saga Lore Summary */}
        {!episodeSearch && (
          <div className="active-saga-tomb-card">
            <div className="tomb-header">
              <span className="tomb-symbol">𓀀</span>
              <div className="tomb-title-wrap">
                <span className="tomb-label">CHIẾN TRƯỜNG MÙA {selectedSagaId}:</span>
                <span className="tomb-name">
                  {YUGIOH_SAGAS.find(s => s.id === selectedSagaId)?.name} • {YUGIOH_SAGAS.find(s => s.id === selectedSagaId)?.subName}
                </span>
              </div>
            </div>
            <p className="tomb-desc">
              {YUGIOH_SAGAS.find(s => s.id === selectedSagaId)?.desc}
            </p>
          </div>
        )}

        {/* EPISODE CARDS GRID - MỖI TẬP LÀ 1 THẺ BÀI YUGIOH MINI */}
        <div className="cards-deck-matrix">
          {filteredEpisodes.map(ep => {
            const isPlaying = ep.originalIdx === activeEpisodeIdx;
            const num = parseInt(ep.name.replace(/\D/g, ''), 10) || (ep.originalIdx + 1);
            return (
              <div
                key={ep.slug || ep.name}
                className={`tcg-mini-card ${isPlaying ? 'card-playing' : ''}`}
                onClick={() => handleSelectEpisode(ep.originalIdx)}
                title={`Kích hoạt Lá bài Tập ${num}`}
              >
                {/* Holographic foil shine effect */}
                <div className="foil-glare"></div>

                <div className="mini-card-header">
                  <span className="mini-card-type">CARD</span>
                  <span className="mini-card-level">★</span>
                </div>

                <div className="mini-card-artwork">
                  <div className="card-number-large">{num}</div>
                  {isPlaying ? (
                    <div className="summon-icon">
                      <Play size={14} fill="#fbbf24" color="#fbbf24" />
                    </div>
                  ) : null}
                </div>

                <div className="mini-card-footer">
                  <span className="mini-card-status">
                    {isPlaying ? '▶ ĐANG ĐẤU' : (currentServer?.serverName?.includes('Vietsub') ? 'VIETSUB' : 'HTV2 TM')}
                  </span>
                </div>
              </div>
            );
          })}
        </div>

        {filteredEpisodes.length === 0 && (
          <div className="empty-deck-alert">
            <MillenniumEye size={40} className="empty-eye" />
            <p>Không tìm thấy lá bài nào khớp với "{episodeSearch}" trong bộ bài!</p>
            <button className="reset-deck-btn" onClick={() => setEpisodeSearch('')}>
              Xem toàn bộ hộp bài
            </button>
          </div>
        )}
      </div>

      {/* THREE EGYPTIAN GOD CARDS - TAM ĐẠI THẦN BÀI HUYỀN THOẠI */}
      <div className="yugioh-gods-sanctuary">
        <div className="sanctuary-title-row">
          <Crown size={24} className="gold-crown" />
          <h2>TAM ĐẠI THẦN BÀI CỔ ĐẠI (THREE EGYPTIAN GODS)</h2>
        </div>

        <div className="god-cards-trio">
          {/* Slifer */}
          <div className="god-card-pedestal slifer">
            <div className="god-card-back slifer-bg">
              <div className="god-card-inner">
                <div className="god-card-top">
                  <span className="god-card-title">SLIFER THE SKY DRAGON</span>
                  <YugiohAttribute type="DIVINE" />
                </div>
                <div className="god-artwork-wrapper">
                  <img src="/images/yugioh/slifer.jpg" alt="Slifer the Sky Dragon" className="god-art-img" />
                </div>
                <div className="god-card-stats">
                  <span className="god-jp-name">オシリスの天空竜 • Thần Bầu Trời</span>
                  <p className="god-lore-text">
                    Mỗi lá bài trên tay người sở hữu tăng 1000 điểm ATK và DEF. Đòn tấn công Lôi Giảo sấm sét giáng đòn hủy diệt lên bất kỳ quái vật nào vừa được triệu hồi.
                  </p>
                  <div className="god-power">ATK / X000 • DEF / X000</div>
                </div>
              </div>
            </div>
          </div>

          {/* Obelisk */}
          <div className="god-card-pedestal obelisk">
            <div className="god-card-back obelisk-bg">
              <div className="god-card-inner">
                <div className="god-card-top">
                  <span className="god-card-title">OBELISK THE TORMENTOR</span>
                  <YugiohAttribute type="DIVINE" />
                </div>
                <div className="god-artwork-wrapper">
                  <img src="/images/yugioh/obelisk.jpg" alt="Obelisk the Tormentor" className="god-art-img" />
                </div>
                <div className="god-card-stats">
                  <span className="god-jp-name">オベリスクの巨神兵 • Cự Thần Binh</span>
                  <p className="god-lore-text">
                    Thể chất thần thánh bất khả xâm phạm. Khi hiến tế 2 quái thú trên sân, Obelisk giải phóng nắm đấm Nộ Nộ Chấn quét sạch toàn bộ quái vật đối thủ.
                  </p>
                  <div className="god-power">ATK / 4000 • DEF / 4000</div>
                </div>
              </div>
            </div>
          </div>

          {/* Ra */}
          <div className="god-card-pedestal ra">
            <div className="god-card-back ra-bg">
              <div className="god-card-inner">
                <div className="god-card-top">
                  <span className="god-card-title">THE WINGED DRAGON OF RA</span>
                  <YugiohAttribute type="DIVINE" />
                </div>
                <div className="god-artwork-wrapper">
                  <img src="/images/yugioh/ra.jpg" alt="The Winged Dragon of Ra" className="god-art-img" />
                </div>
                <div className="god-card-stats">
                  <span className="god-jp-name">ラーの翼神竜 • Thần Kim Kê Tối Cao</span>
                  <p className="god-lore-text">
                    Vị thần tối cao cai quản mặt trời. Người chơi có thể đánh đổi sinh mệnh xuống 1 LP để chuyển hóa thành sức mạnh tấn công và bất tử cùng Ngọn Lửa Phượng Hoàng!
                  </p>
                  <div className="god-power">ATK / ???? • DEF / ????</div>
                </div>
              </div>
            </div>
          </div>
        </div>
      </div>
    </div>
  );
};

export default Yugioh;

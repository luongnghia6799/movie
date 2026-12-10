import React, { useState, useEffect, useRef } from 'react';
import { useParams, useNavigate } from 'react-router-dom';
import { ArrowLeft, Play, Plus, Check } from 'lucide-react';
import { fetchMovieDetails, searchMovies } from '../services/api';
import CustomPlayer from '../components/CustomPlayer';
import MovieCard from '../components/MovieCard';

// Arc constants for One Piece and Naruto
const ONE_PIECE_ARCS = [
  { name: 'East Blue (1 - 61)', start: 1, end: 61 },
  { name: 'Alabasta (62 - 135)', start: 62, end: 135 },
  { name: 'Skypiea (136 - 206)', start: 136, end: 206 },
  { name: 'Water 7 & Enies Lobby (207 - 325)', start: 207, end: 325 },
  { name: 'Thriller Bark (326 - 384)', start: 326, end: 384 },
  { name: 'Summit War (385 - 516)', start: 385, end: 516 },
  { name: 'Fish-Man Island (517 - 574)', start: 517, end: 574 },
  { name: 'Punk Hazard & Dressrosa (575 - 746)', start: 575, end: 746 },
  { name: 'Whole Cake Island (747 - 889)', start: 747, end: 889 },
  { name: 'Wano Country (890 - 1088)', start: 890, end: 1088 },
  { name: 'Egghead (1089+)', start: 1089, end: 9999 }
];

const NARUTO_ARCS = [
  { name: 'Sóng Quốc & Kì thi Chunin (1 - 80)', start: 1, end: 80 },
  { name: 'Hủy diệt Konoha & Tìm Tsunade (81 - 135)', start: 81, end: 135 },
  { name: 'Thu phục Sasuke & Ngoại truyện (136 - 220)', start: 136, end: 220 }
];

const NARUTO_SHIPPUDEN_ARCS = [
  { name: 'Cứu Phong Ảnh & Cầu Thiên Địa (1 - 53)', start: 1, end: 53 },
  { name: 'Akatsuki & Truy đuổi Itachi (54 - 112)', start: 54, end: 112 },
  { name: 'Truyền thuyết Jiraiya & Pain (113 - 175)', start: 113, end: 175 },
  { name: 'Hội nghị 5 Kage & Giam cầm Vĩ thú (176 - 242)', start: 176, end: 242 },
  { name: 'Đại chiến Ninja lần 4 (243 - 393)', start: 243, end: 393 },
  { name: 'Vô hạn Nguyệt Độc & Kaguya (394 - 479)', start: 394, end: 479 },
  { name: 'Ngoại truyện & Lễ cưới Naruto (480 - 500)', start: 480, end: 500 }
];

const getEpisodeNumber = (name) => {
  const match = name.match(/\d+/);
  return match ? parseInt(match[0], 10) : null;
};

// Extractor to find base series name (e.g. "Đao Kiếm Thần Vực (Phần 1)" -> "Đao Kiếm Thần Vực")
const getBaseTitle = (title) => {
  if (!title) return '';
  return title
    .replace(/\(?(Phần|Season|Part|ss|p)\s*\d+\)?/gi, '') // Remove Season/Part/Phần X
    .replace(/\(?(Live Action|Movie|OVA|TV)\)?/gi, '')       // Remove type tags
    .replace(/:\s*.*$/, '')                                // Remove sub-titles after colon
    .trim();
};

const formatTime = (seconds) => {
  if (isNaN(seconds)) return '00:00';
  const mins = Math.floor(seconds / 60);
  const secs = Math.floor(seconds % 60);
  return `${mins.toString().padStart(2, '0')}:${secs.toString().padStart(2, '0')}`;
};

const MovieDetail = ({ watchlist = [], watchHistory = [], toggleWatchlist, onWatchEpisode, apiSource }) => {
  const { source: routeSource, slug } = useParams();
  const navigate = useNavigate();

  const movieSource = routeSource || apiSource || 'kkphim';
  const [currentSource, setCurrentSource] = useState(movieSource);

  const [loading, setLoading] = useState(true);
  const [details, setDetails] = useState(null);
  const [activeServerIdx, setActiveServerIdx] = useState(0);
  const [activeEpisodeIdx, setActiveEpisodeIdx] = useState(-1); // -1 means showing detail banner, not playing yet
  const [activeGroupTab, setActiveGroupTab] = useState('');
  const [relatedMovies, setRelatedMovies] = useState([]);
  const [shouldScroll, setShouldScroll] = useState(false);
  const [resumeDialog, setResumeDialog] = useState(null);

  const playerRef = useRef(null);

  useEffect(() => {
    setCurrentSource(movieSource);
  }, [slug, movieSource]);

  const isInWatchlist = details && watchlist.some(item => item.slug === details.slug && item.source === currentSource);
  const savedHistory = details && watchHistory.find(item => item.slug === details.slug && item.source === currentSource);

  // Load movie details on open with automatic API source fallback resilience
  useEffect(() => {
    let active = true;
    const prevName = details?.name;
    const prevOriginName = details?.originName;

    // Reset all player and detail states immediately to stop old video and show loading screen
    setDetails(null);
    setActiveEpisodeIdx(-1);
    setActiveServerIdx(0);
    setRelatedMovies([]);

    const loadDetails = async () => {
      try {
        setLoading(true);
        let data = null;
        let activeSource = currentSource;
        let activeSlug = slug;

        // Try primary source first
        try {
          data = await fetchMovieDetails(currentSource, slug);
        } catch (err) {
          console.warn(`[API Fail] Primary source "${currentSource}" failed for slug "${slug}". Trying keyword search on this source...`);
          
          // Try to search for the movie on this source using the name (if we already have details loaded)
          if (prevName) {
            try {
              const searchResult = await searchMovies(currentSource, prevName, 1);
              if (searchResult && searchResult.items && searchResult.items.length > 0) {
                const bestMatch = searchResult.items.find(
                  item => item.name.toLowerCase() === prevName.toLowerCase() || 
                          (item.originName && prevOriginName && item.originName.toLowerCase() === prevOriginName.toLowerCase())
                ) || searchResult.items[0];
                
                if (bestMatch) {
                  console.log(`[API Search Match] Found slug "${bestMatch.slug}" on source "${currentSource}" for movie "${prevName}"`);
                  data = await fetchMovieDetails(currentSource, bestMatch.slug);
                  activeSlug = bestMatch.slug;
                }
              }
            } catch (searchErr) {
              console.warn(`[API Search Fail] Search failed on source "${currentSource}":`, searchErr);
            }
          }

          // If still no data, fallback to other sources
          if (!data) {
            console.warn(`[API Fail] Keyword search also failed. Trying fallback sources...`);
            const fallbacks = ['kkphim', 'vsmov', 'nguonc'].filter(s => s !== currentSource);
            for (const fallback of fallbacks) {
              try {
                // First try direct slug
                try {
                  data = await fetchMovieDetails(fallback, slug);
                  activeSource = fallback;
                  activeSlug = slug;
                  break;
                } catch (fallbackDirectErr) {
                  // If direct slug fails, try search on fallback source
                  if (prevName) {
                    const searchResult = await searchMovies(fallback, prevName, 1);
                    if (searchResult && searchResult.items && searchResult.items.length > 0) {
                      const bestMatch = searchResult.items.find(
                        item => item.name.toLowerCase() === prevName.toLowerCase() || 
                                (item.originName && prevOriginName && item.originName.toLowerCase() === prevOriginName.toLowerCase())
                      ) || searchResult.items[0];
                      
                      if (bestMatch) {
                        data = await fetchMovieDetails(fallback, bestMatch.slug);
                        activeSource = fallback;
                        activeSlug = bestMatch.slug;
                        break;
                      }
                    }
                  }
                }
              } catch (fallbackErr) {
                console.warn(`[API Fail] Fallback source "${fallback}" also failed.`);
              }
            }
          }
        }

        if (!data) {
          throw new Error('All API sources failed to retrieve this movie.');
        }

        if (active) {
          setDetails(data);
          
          // Update URL if the slug or source changed
          if (activeSource !== routeSource || activeSlug !== slug) {
            navigate(`/movie/${activeSource}/${activeSlug}`, { replace: true });
          }
          
          // Pre-select server and episode based on watch history if available
          const savedHistory = watchHistory.find(item => item.slug === activeSlug && item.source === activeSource);
          if (savedHistory && data.servers && data.servers.length > 0) {
            const serverIdx = data.servers.findIndex(s => s.serverName === savedHistory.serverName);
            const activeSrvIdx = serverIdx !== -1 ? serverIdx : 0;
            const episodeIdx = data.servers[activeSrvIdx].episodes.findIndex(e => e.slug === savedHistory.lastEpisodeSlug);
            
            setActiveServerIdx(activeSrvIdx);
            if (episodeIdx !== -1) {
              setActiveEpisodeIdx(episodeIdx);
            } else {
              setActiveEpisodeIdx(-1);
            }
          } else {
            setActiveServerIdx(0);
            setActiveEpisodeIdx(-1);
          }
        }
      } catch (err) {
        console.error("Error loading movie details:", err);
        if (active) setDetails(null);
      } finally {
        if (active) setLoading(false);
      }
    };
    loadDetails();

    return () => {
      active = false;
    };
  }, [slug, currentSource]);

  // Load related movies/seasons based on base title
  useEffect(() => {
    if (!details) return;
    let active = true;
    const loadRelated = async () => {
      try {
        const baseTitle = getBaseTitle(details.name);
        if (baseTitle && baseTitle.length > 1) {
          const res = await searchMovies(currentSource, baseTitle, 1);
          if (active && res && res.items) {
            // Filter out current movie
            const filtered = res.items.filter(item => item.slug !== details.slug);
            setRelatedMovies(filtered);
          }
        }
      } catch (err) {
        console.error("Error loading related movies:", err);
      }
    };
    loadRelated();

    return () => {
      active = false;
    };
  }, [details, currentSource]);

  // Scroll to player when activeEpisodeIdx changes via user click
  useEffect(() => {
    if (activeEpisodeIdx !== -1 && shouldScroll) {
      const timer = setTimeout(() => {
        if (playerRef.current) {
          playerRef.current.scrollIntoView({ behavior: 'smooth', block: 'center' });
          setShouldScroll(false);
        }
      }, 100);
      return () => clearTimeout(timer);
    }
  }, [activeEpisodeIdx, shouldScroll]);

  const handlePlayEpisode = (serverIdx, episodeIdx) => {
    const ep = details.servers[serverIdx]?.episodes[episodeIdx];
    if (!ep) return;

    const storageKey = `watch-progress:${details.name}:${ep.name}`;
    const saved = localStorage.getItem(storageKey);
    if (saved) {
      const parsedTime = parseFloat(saved);
      if (parsedTime > 10) {
        setResumeDialog({
          serverIdx,
          episodeIdx,
          savedTime: parsedTime,
          storageKey
        });
        return;
      }
    }

    // Play from beginning
    setShouldScroll(true);
    setActiveServerIdx(serverIdx);
    setActiveEpisodeIdx(episodeIdx);
  };

  const confirmResume = () => {
    if (!resumeDialog) return;
    const { serverIdx, episodeIdx } = resumeDialog;
    setShouldScroll(true);
    setActiveServerIdx(serverIdx);
    setActiveEpisodeIdx(episodeIdx);
    setResumeDialog(null);
  };

  const confirmStartOver = () => {
    if (!resumeDialog) return;
    const { serverIdx, episodeIdx, storageKey } = resumeDialog;
    localStorage.removeItem(storageKey);
    setShouldScroll(true);
    setActiveServerIdx(serverIdx);
    setActiveEpisodeIdx(episodeIdx);
    setResumeDialog(null);
  };

  // Trigger watch history save
  useEffect(() => {
    if (activeEpisodeIdx === -1 || !details) return;
    const activeEp = details.servers[activeServerIdx]?.episodes[activeEpisodeIdx];
    if (activeEp && onWatchEpisode) {
      onWatchEpisode(details, activeEp, details.servers[activeServerIdx].serverName);
    }
  }, [activeEpisodeIdx, activeServerIdx, details, onWatchEpisode]);

  // Group episodes dynamically (pagination or arcs)
  const episodes = (details && details.servers && details.servers[activeServerIdx]?.episodes) || [];
  let groupedEpisodes = {};
  let groupTabs = [];

  const isOnePiece = slug === 'dao-hai-tac';
  const isNaruto = slug === 'naruto';
  const isNarutoShippuden = slug === 'naruto-shippuden';

  if (details && (isOnePiece || isNaruto || isNarutoShippuden)) {
    const arcs = isOnePiece ? ONE_PIECE_ARCS : (isNaruto ? NARUTO_ARCS : NARUTO_SHIPPUDEN_ARCS);
    
    arcs.forEach(arc => {
      groupedEpisodes[arc.name] = [];
    });
    const fallbackName = 'Khác';
    groupedEpisodes[fallbackName] = [];
    
    episodes.forEach((ep, idx) => {
      const epNum = getEpisodeNumber(ep.name);
      if (epNum === null) {
        groupedEpisodes[fallbackName].push({ ep, originalIdx: idx });
      } else {
        const matchedArc = arcs.find(arc => epNum >= arc.start && epNum <= arc.end);
        if (matchedArc) {
          groupedEpisodes[matchedArc.name].push({ ep, originalIdx: idx });
        } else {
          groupedEpisodes[fallbackName].push({ ep, originalIdx: idx });
        }
      }
    });
    
    groupTabs = Object.keys(groupedEpisodes).filter(tabKey => groupedEpisodes[tabKey].length > 0);
  } else if (details && episodes.length > 40) {
    const pageSize = 50;
    const totalPages = Math.ceil(episodes.length / pageSize);
    
    for (let i = 0; i < totalPages; i++) {
      const startEp = i * pageSize + 1;
      const endEp = Math.min((i + 1) * pageSize, episodes.length);
      const tabName = `Tập ${startEp} - ${endEp}`;
      groupTabs.push(tabName);
      groupedEpisodes[tabName] = episodes.slice(i * pageSize, (i + 1) * pageSize).map((ep, offsetIdx) => ({
        ep,
        originalIdx: i * pageSize + offsetIdx
      }));
    }
  } else if (details) {
    groupedEpisodes['Tất cả'] = episodes.map((ep, idx) => ({ ep, originalIdx: idx }));
    groupTabs = ['Tất cả'];
  }

  // Set default active tab whenever server/details change or episode is played
  useEffect(() => {
    if (groupTabs.length > 0) {
      if (activeEpisodeIdx !== -1) {
        const activeTab = groupTabs.find(tab => 
          groupedEpisodes[tab]?.some(item => item.originalIdx === activeEpisodeIdx)
        );
        if (activeTab) {
          setActiveGroupTab(activeTab);
        } else {
          setActiveGroupTab(groupTabs[0]);
        }
      } else {
        setActiveGroupTab(groupTabs[0]);
      }
    } else {
      setActiveGroupTab('');
    }
  }, [activeServerIdx, details, activeEpisodeIdx, groupTabs.length]);

  return (
    <div className="page-wrapper fade-in">
      {loading ? (
        <div className="loading-screen">
          <div className="spinner"></div>
          <p>Đang tải thông tin phim...</p>
        </div>
      ) : !details ? (
        <div className="error-screen">
          <h2>Không thể tải thông tin chi tiết phim</h2>
          <button className="btn btn-primary" style={{ marginTop: '1rem' }} onClick={() => navigate(-1)}>
            <ArrowLeft size={16} /> Quay lại
          </button>
        </div>
      ) : (
        <div className="detail-page-container">
          
          {/* Immersive Video Player OR Cinematic Poster Hero Header */}
          {activeEpisodeIdx !== -1 && details.servers[activeServerIdx]?.episodes[activeEpisodeIdx] ? (
            <div className="detail-player-section-wrapper">
              <div ref={playerRef} className="detail-video-player-container">
                {details.servers[activeServerIdx].episodes[activeEpisodeIdx].linkM3u8 ? (
                  <CustomPlayer
                    src={details.servers[activeServerIdx].episodes[activeEpisodeIdx].linkM3u8}
                    linkEmbed={details.servers[activeServerIdx].episodes[activeEpisodeIdx].linkEmbed}
                    poster={details.posterUrl || details.thumbUrl}
                    movieTitle={details.name}
                    originTitle={details.originName}
                    currentEpisodeName={details.servers[activeServerIdx].episodes[activeEpisodeIdx].name}
                    episodes={details.servers[activeServerIdx].episodes}
                    activeEpisodeIdx={activeEpisodeIdx}
                    onSelectEpisode={(idx) => {
                      setShouldScroll(true);
                      setActiveEpisodeIdx(idx);
                    }}
                    hasNextEpisode={activeEpisodeIdx < details.servers[activeServerIdx].episodes.length - 1}
                    onNextEpisode={() => {
                      setShouldScroll(true);
                      setActiveEpisodeIdx(prev => prev + 1);
                    }}
                  />
                ) : (
                  <iframe
                    src={details.servers[activeServerIdx].episodes[activeEpisodeIdx].linkEmbed}
                    allowFullScreen
                    title={details.servers[activeServerIdx].episodes[activeEpisodeIdx].name}
                    scrolling="no"
                    frameBorder="0"
                    allow="autoplay; encrypted-media; gyroscope; picture-in-picture"
                    referrerPolicy="strict-origin-when-cross-origin"
                  />
                )}
              </div>

              {/* Active Player Movie Title Info Strip */}
              <div className="player-movie-info-strip">
                <div className="strip-left">
                  <h2 className="strip-title">{details.name}</h2>
                  <div className="strip-meta">
                    <span className="strip-badge">{details.quality}</span>
                    <span className="strip-dot"></span>
                    <span>{details.lang}</span>
                    <span className="strip-dot"></span>
                    <span>Đang chiếu: {details.servers[activeServerIdx]?.episodes[activeEpisodeIdx]?.name}</span>
                  </div>
                </div>
                
                {toggleWatchlist && (
                  <button
                    className={`detail-btn-watchlist ${isInWatchlist ? 'active' : ''}`}
                    onClick={() => toggleWatchlist(details)}
                  >
                    {isInWatchlist ? <Check size={18} /> : <Plus size={18} />}
                    <span>{isInWatchlist ? 'Đã lưu' : 'Danh sách của tôi'}</span>
                  </button>
                )}
              </div>
            </div>
          ) : (
            /* Immersive Cinema Hero Header Banner */
            <div className="detail-hero-banner">
              <div className="detail-hero-bg" style={{ backgroundImage: `url(${details.thumbUrl || details.posterUrl})` }}></div>
              <div className="detail-hero-overlay"></div>
              
              <div className="detail-hero-content">
                <div className="detail-poster-wrapper">
                  <img 
                    src={details.posterUrl || details.thumbUrl} 
                    alt={details.name}
                    className="detail-poster-img"
                    onError={(e) => {
                      e.target.src = 'https://placehold.co/300x450?text=No+Poster';
                    }}
                  />
                  {details.quality && <span className="detail-poster-badge">{details.quality}</span>}
                </div>
                
                <div className="detail-info-main">
                  <h1 className="detail-movie-title">{details.name}</h1>
                  {details.originName && <h2 className="detail-movie-origin">{details.originName}</h2>}
                  
                  <div className="detail-meta-badges">
                    {details.year && <span className="detail-meta-badge">{details.year}</span>}
                    {details.time && <span className="detail-meta-badge">{details.time}</span>}
                    {details.lang && <span className="detail-meta-badge lang">{details.lang}</span>}
                    <span className="detail-meta-badge source">{details.source.toUpperCase()}</span>
                  </div>
                  
                  <p className="detail-desc">{details.description || "Nội dung phim đang được cập nhật..."}</p>
                  
                  <div className="detail-action-buttons">
                    {episodes.length > 0 && (
                      <button
                        className="detail-btn-play"
                        onClick={() => {
                          if (savedHistory) {
                            const serverIdx = details.servers.findIndex(s => s.serverName === savedHistory.serverName);
                            const activeSrvIdx = serverIdx !== -1 ? serverIdx : 0;
                            const episodeIdx = details.servers[activeSrvIdx].episodes.findIndex(e => e.slug === savedHistory.lastEpisodeSlug);
                            handlePlayEpisode(serverIdx !== -1 ? serverIdx : 0, episodeIdx !== -1 ? episodeIdx : 0);
                          } else {
                            handlePlayEpisode(0, 0);
                          }
                        }}
                      >
                        <Play size={20} fill="currentColor" />
                        <span>{savedHistory ? `Xem tiếp ${savedHistory.lastEpisodeName}` : 'Xem phim ngay'}</span>
                      </button>
                    )}
                    
                    {toggleWatchlist && (
                      <button
                        className={`detail-btn-watchlist ${isInWatchlist ? 'active' : ''}`}
                        onClick={() => toggleWatchlist(details)}
                      >
                        {isInWatchlist ? <Check size={20} /> : <Plus size={20} />}
                        <span>{isInWatchlist ? 'Đã lưu' : 'Danh sách của tôi'}</span>
                      </button>
                    )}
                  </div>
                </div>
              </div>
            </div>
          )}

          {/* 2-Column Info & Episodes Section */}
          <div className="detail-page-body-grid">
            
            {/* Left Column: Source selector & Episodes grid */}
            <div className="detail-body-left">
              {/* Source Switcher */}
              <div className="source-switcher-container">
                <span className="source-switcher-label">Chọn nguồn phát:</span>
                <div className="source-switcher-buttons">
                  {['kkphim', 'vsmov', 'nguonc'].map((src) => (
                    <button
                      key={src}
                      className={`source-btn ${currentSource === src ? 'active' : ''}`}
                      onClick={() => {
                        setDetails(null);
                        setActiveEpisodeIdx(-1);
                        navigate(`/movie/${src}/${slug}`, { replace: true });
                      }}
                    >
                      {src === 'kkphim' ? 'KKPhim' : src === 'vsmov' ? 'VSMOV' : 'Nguồn C'}
                    </button>
                  ))}
                </div>
              </div>

              {/* Episode list */}
              {episodes.length > 0 && (
                <div className="episodes-section-premium">
                  <h3 className="section-title">Danh sách tập phim</h3>
                  
                  {/* Server Tabs */}
                  {details.servers.length > 1 && (
                    <div className="server-tabs-premium">
                      {details.servers.map((srv, idx) => {
                        const hasHls = srv.episodes?.some(ep => ep.linkM3u8);
                        return (
                          <button
                            key={idx}
                            className={`server-tab-btn ${activeServerIdx === idx ? 'active' : ''}`}
                            onClick={() => {
                              setActiveServerIdx(idx);
                              setActiveEpisodeIdx(-1);
                            }}
                          >
                            {srv.serverName} {hasHls ? '⚡ (Mượt/Mát máy)' : '(IframeEmbed/Nóng máy)'}
                          </button>
                        );
                      })}
                    </div>
                  )}

                  {/* Arcs / Groups Tabs */}
                  {groupTabs.length > 1 && (
                    <div className="group-tabs-premium">
                      {groupTabs.map((tab) => (
                        <button
                          key={tab}
                          className={`group-tab-btn ${activeGroupTab === tab ? 'active' : ''}`}
                          onClick={() => setActiveGroupTab(tab)}
                        >
                          {tab}
                        </button>
                      ))}
                    </div>
                  )}

                  {/* Episode Button Grid */}
                  <div className="episode-grid-premium">
                    {(groupedEpisodes[activeGroupTab] || []).map(({ ep, originalIdx }) => (
                      <button
                        key={originalIdx}
                        className={`episode-btn-premium ${activeEpisodeIdx === originalIdx ? 'active' : ''}`}
                        onClick={() => handlePlayEpisode(activeServerIdx, originalIdx)}
                      >
                        {ep.name.toLowerCase().includes('tập') ? ep.name : `Tập ${ep.name}`}
                      </button>
                    ))}
                  </div>
                </div>
              )}
            </div>

            {/* Right Column: Full Metadata Sidebar (Director, Cast, Genre, Country) */}
            <div className="detail-body-right">
              <div className="metadata-card-premium">
                <h4 className="metadata-card-title">Thông tin chi tiết</h4>
                
                <div className="metadata-items-list">
                  {details.director && details.director.length > 0 && (
                    <div className="metadata-item">
                      <span className="meta-item-label">Đạo diễn</span>
                      <span className="meta-item-value">{details.director.join(', ')}</span>
                    </div>
                  )}
                  {details.actor && details.actor.length > 0 && (
                    <div className="metadata-item">
                      <span className="meta-item-label">Diễn viên</span>
                      <span className="meta-item-value">{details.actor.join(', ')}</span>
                    </div>
                  )}
                  {details.category && details.category.length > 0 && (
                    <div className="metadata-item">
                      <span className="meta-item-label">Thể loại</span>
                      <span className="meta-item-value">{details.category.join(', ')}</span>
                    </div>
                  )}
                  {details.country && details.country.length > 0 && (
                    <div className="metadata-item">
                      <span className="meta-item-label">Quốc gia</span>
                      <span className="meta-item-value">{details.country.join(', ')}</span>
                    </div>
                  )}
                  <div className="metadata-item">
                    <span className="meta-item-label">Nguồn dữ liệu</span>
                    <span className="meta-item-value source-tag">{details.source.toUpperCase()}</span>
                  </div>
                </div>
              </div>
            </div>

          </div>

          {/* Related Movies / Seasons Section */}
          {relatedMovies.length > 0 && (
            <div className="related-section-premium">
              <h3 className="section-title-related">Các phần phim liên quan</h3>
              <div className="grid-container" style={{ gridTemplateColumns: 'repeat(auto-fill, minmax(150px, 1fr))', gap: '1.2rem', padding: '0' }}>
                {relatedMovies.map((movie) => (
                  <MovieCard
                    key={movie.id}
                    movie={movie}
                    onClick={() => {
                      navigate(`/movie/${movie.source || currentSource}/${movie.slug}`);
                      window.scrollTo(0, 0);
                    }}
                  />
                ))}
              </div>
            </div>
          )}

        </div>
      )}

      {resumeDialog && (
        <div 
          className="sync-modal-backdrop" 
          style={{
            position: 'fixed',
            top: 0,
            left: 0,
            width: '100vw',
            height: '100vh',
            background: 'rgba(0, 0, 0, 0.75)',
            backdropFilter: 'blur(8px)',
            WebkitBackdropFilter: 'blur(8px)',
            display: 'flex',
            alignItems: 'center',
            justifyContent: 'center',
            zIndex: 99999,
            animation: 'fadeIn 0.25s ease-out'
          }}
        >
          <div 
            className="sync-modal-content"
            style={{
              width: '90%',
              maxWidth: '400px',
              background: 'var(--bg-secondary, #141414)',
              border: '1px solid var(--glass-border, rgba(255, 255, 255, 0.08))',
              borderRadius: '16px',
              padding: '1.8rem',
              textAlign: 'center',
              boxShadow: 'var(--shadow-main, 0 10px 40px rgba(0,0,0,0.5))',
              animation: 'scaleUp 0.3s cubic-bezier(0.34, 1.56, 0.64, 1)'
            }}
          >
            <h3 style={{ fontSize: '1.2rem', fontWeight: 700, color: 'var(--text-main, #fff)', marginBottom: '0.8rem' }}>
              Bạn muốn xem tiếp không?
            </h3>
            <p style={{ fontSize: '0.88rem', color: 'var(--text-muted, rgba(255,255,255,0.6))', lineHeight: '1.4rem', marginBottom: '1.8rem' }}>
              Hệ thống tìm thấy lịch sử xem dở tập phim này của bạn tại vị trí <strong>{formatTime(resumeDialog.savedTime)}</strong>.
            </p>
            
            <div style={{ display: 'flex', flexDirection: 'column', gap: '0.8rem' }}>
              <button 
                onClick={confirmResume}
                style={{
                  background: 'var(--brand-green, #00f076)',
                  border: 'none',
                  color: '#000',
                  padding: '0.75rem 1rem',
                  fontSize: '0.88rem',
                  fontWeight: 700,
                  borderRadius: '8px',
                  cursor: 'pointer',
                  boxShadow: '0 4px 12px rgba(0, 240, 118, 0.25)',
                  transition: 'transform 0.15s, opacity 0.15s'
                }}
              >
                Xem tiếp từ {formatTime(resumeDialog.savedTime)}
              </button>
              
              <button 
                onClick={confirmStartOver}
                style={{
                  background: 'rgba(255, 255, 255, 0.06)',
                  border: '1px solid rgba(255, 255, 255, 0.15)',
                  color: 'var(--text-main, #fff)',
                  padding: '0.7rem 1rem',
                  fontSize: '0.88rem',
                  fontWeight: 600,
                  borderRadius: '8px',
                  cursor: 'pointer',
                  transition: 'background 0.2s'
                }}
              >
                Xem lại từ đầu
              </button>

              <button 
                onClick={() => setResumeDialog(null)}
                style={{
                  background: 'transparent',
                  border: 'none',
                  color: 'var(--text-muted, rgba(255,255,255,0.4))',
                  padding: '0.4rem',
                  fontSize: '0.85rem',
                  fontWeight: 500,
                  cursor: 'pointer',
                  marginTop: '0.4rem',
                  textDecoration: 'underline'
                }}
              >
                Hủy bỏ
              </button>
            </div>
          </div>
        </div>
      )}

      <style>{`
        @keyframes fadeIn {
          from { opacity: 0; }
          to { opacity: 1; }
        }
        @keyframes scaleUp {
          from { transform: scale(0.92); opacity: 0; }
          to { transform: scale(1); opacity: 1; }
        }
      `}</style>
    </div>
  );
};

export default MovieDetail;

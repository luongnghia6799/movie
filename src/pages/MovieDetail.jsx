import React, { useState, useEffect, useRef, lazy, Suspense } from 'react';
import { createPortal } from 'react-dom';
import { useParams, useNavigate } from 'react-router-dom';
import { ArrowLeft, Play, Plus, Check, Clock, Calendar, LayoutGrid, Rows3, X, ChevronLeft, ChevronRight, ExternalLink, Tv } from 'lucide-react';
import { fetchMovieDetails, searchMovies, fetchEpisodePreview, fetchShowEpisodesMap } from '../services/api';
import { isFirebaseValid, sendRemotePlayToTV } from '../services/firebase';
import MovieCard from '../components/MovieCard';
import CustomSelect from '../components/CustomSelect';

const CustomPlayer = lazy(() => import('../components/CustomPlayer'));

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
  if (!name) return null;
  const match = String(name).match(/\d+/);
  return match ? parseInt(match[0], 10) : null;
};

// Bulletproof episode matcher across TV App & Web (matches exact slug, exact name, or normalized episode number across servers)
const findSavedServerAndEpisode = (servers, savedHistory) => {
  if (!servers || servers.length === 0 || !savedHistory) {
    return { serverIdx: 0, episodeIdx: -1 };
  }

  const targetSlug = (savedHistory.lastEpisodeSlug || '').trim().toLowerCase();
  const targetName = (savedHistory.lastEpisodeName || '').trim().toLowerCase();
  const targetNum =
    getEpisodeNumber(savedHistory.lastEpisodeName) ??
    getEpisodeNumber(savedHistory.lastEpisodeSlug);

  const matchEpisodeInList = (eps = []) => {
    if (!eps.length) return -1;
    // 1. Exact slug match
    if (targetSlug) {
      const bySlug = eps.findIndex((e) => (e.slug || '').trim().toLowerCase() === targetSlug);
      if (bySlug !== -1) return bySlug;
    }
    // 2. Exact name match
    if (targetName) {
      const byName = eps.findIndex((e) => (e.name || '').trim().toLowerCase() === targetName);
      if (byName !== -1) return byName;
    }
    // 3. Normalized numeric episode match (e.g., TV "Tập 50" / "50" vs Web "tap-050" / "Tập 50")
    if (targetNum !== null) {
      const byNum = eps.findIndex(
        (e) => getEpisodeNumber(e.name) === targetNum || getEpisodeNumber(e.slug) === targetNum
      );
      if (byNum !== -1) return byNum;
    }
    return -1;
  };

  // Prefer saved serverName first (exact or partial case-insensitive match)
  const savedSrvLower = (savedHistory.serverName || '').trim().toLowerCase();
  const preferredIdx = savedSrvLower
    ? servers.findIndex((s) => {
        const sn = (s.serverName || '').trim().toLowerCase();
        return sn === savedSrvLower || sn.includes(savedSrvLower) || savedSrvLower.includes(sn);
      })
    : 0;

  if (preferredIdx !== -1) {
    const epIdx = matchEpisodeInList(servers[preferredIdx]?.episodes);
    if (epIdx !== -1) return { serverIdx: preferredIdx, episodeIdx: epIdx };
  }

  // Fallback: search all servers for the episode (handles TV vs Web server name differences)
  for (let i = 0; i < servers.length; i++) {
    const epIdx = matchEpisodeInList(servers[i]?.episodes);
    if (epIdx !== -1) return { serverIdx: i, episodeIdx: epIdx };
  }

  return { serverIdx: preferredIdx !== -1 ? preferredIdx : 0, episodeIdx: -1 };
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

const MovieDetail = ({ watchlist = [], watchHistory = [], toggleWatchlist, onWatchEpisode, apiSource, syncCode }) => {
  const { source: routeSource, slug } = useParams();
  const navigate = useNavigate();
  const [tvSentStatus, setTvSentStatus] = useState('');

  const movieSource = routeSource || apiSource || 'kkphim';
  const normalizeAllowedSource = (src) =>
    src === 'phimngan' || src === 'vsmov' ? src : 'kkphim';
  const [currentSource, setCurrentSource] = useState(normalizeAllowedSource(movieSource));

  const [loading, setLoading] = useState(true);
  const [details, setDetails] = useState(null);
  const [activeServerIdx, setActiveServerIdx] = useState(0);
  const [activeEpisodeIdx, setActiveEpisodeIdx] = useState(-1); // -1 means showing detail banner, not playing yet
  const [activeGroupTab, setActiveGroupTab] = useState('');
  const [relatedMovies, setRelatedMovies] = useState([]);
  const [shouldScroll, setShouldScroll] = useState(false);
  const [resumeDialog, setResumeDialog] = useState(null);
  const [epPreview, setEpPreview] = useState(null);
  const [touchPreview, setTouchPreview] = useState(null); // { ep, originalIdx, data, loading, savedTime }
  const [showAllActors, setShowAllActors] = useState(false);
  const [playerMode, setPlayerMode] = useState(
    () => localStorage.getItem('player_mode') || 'custom'
  );
  const handleChangePlayerMode = (mode) => {
    setPlayerMode(mode);
    localStorage.setItem('player_mode', mode);
  };
  const [episodeViewMode, setEpisodeViewMode] = useState(
    () => localStorage.getItem('episodeViewMode') || 'compact'
  );
  const [showEpisodesMap, setShowEpisodesMap] = useState({});
  const previewTimerRef = useRef(null);
  const longPressTimerRef = useRef(null);
  const longPressTriggeredRef = useRef(false);
  const previewReqIdRef = useRef(0);
  const epCardsRowRef = useRef(null);
  const activeEpCardRef = useRef(null);

  // Auto-scroll horizontal episode cards row to the currently playing episode (horizontal only, no vertical page jump)
  useEffect(() => {
    if (episodeViewMode !== 'cards' || activeEpisodeIdx === -1) return;
    let rafId1 = 0;
    let rafId2 = 0;
    rafId1 = requestAnimationFrame(() => {
      rafId2 = requestAnimationFrame(() => {
        const container = epCardsRowRef.current;
        const activeEl = activeEpCardRef.current;
        if (!container || !activeEl) return;
        const containerRect = container.getBoundingClientRect();
        const elRect = activeEl.getBoundingClientRect();
        const nextScrollLeft =
          container.scrollLeft +
          (elRect.left - containerRect.left) -
          (container.clientWidth - elRect.width) / 2;
        container.scrollTo({
          left: Math.max(0, nextScrollLeft),
          behavior: 'smooth'
        });
      });
    });
    return () => {
      cancelAnimationFrame(rafId1);
      cancelAnimationFrame(rafId2);
    };
  }, [activeEpisodeIdx, activeGroupTab, episodeViewMode, details]);

  const handleScrollEpisodeCards = (direction) => {
    if (!epCardsRowRef.current) return;
    const { scrollLeft, clientWidth } = epCardsRowRef.current;
    const delta = Math.max(clientWidth * 0.78, 300);
    epCardsRowRef.current.scrollTo({
      left: direction === 'left' ? scrollLeft - delta : scrollLeft + delta,
      behavior: 'smooth'
    });
  };

  useEffect(() => {
    return () => {
      if (previewTimerRef.current) clearTimeout(previewTimerRef.current);
      if (longPressTimerRef.current) clearTimeout(longPressTimerRef.current);
    };
  }, []);

  const isAnimeMovie = Boolean(
    details?.category?.some((c) => /hoạt hình|anime/i.test(c)) ||
      details?.type === 'hoathinh'
  );

  // Batch load episode thumbnails & titles when switching to Cards Preview mode
  useEffect(() => {
    if (!details || episodeViewMode !== 'cards') return;
    let active = true;
    fetchShowEpisodesMap({
      title: details.name,
      originTitle: details.originName,
      year: details.year,
      isAnime: isAnimeMovie
    }).then((map) => {
      if (active) setShowEpisodesMap(map || {});
    });
    return () => {
      active = false;
    };
  }, [details, episodeViewMode, isAnimeMovie]);

  const toggleEpisodeViewMode = (mode) => {
    setEpisodeViewMode(mode);
    localStorage.setItem('episodeViewMode', mode);
    handleEpisodeMouseLeave();
  };

  const getSavedEpisodeTime = (ep) => {
    if (!details || !ep) return 0;
    const epStorageKey =
      details.name && ep.name
        ? `watch-progress:${details.name}:${ep.name}`
        : `watch-progress:${ep.linkM3u8?.split('?')[0]}`;
    const savedRaw = localStorage.getItem(epStorageKey);
    const savedTime = savedRaw ? parseFloat(savedRaw) : 0;
    return savedTime > 10 ? savedTime : 0;
  };

  const handleEpisodeTouchStart = (ep, originalIdx) => {
    longPressTriggeredRef.current = false;
    if (longPressTimerRef.current) clearTimeout(longPressTimerRef.current);
    longPressTimerRef.current = setTimeout(async () => {
      longPressTriggeredRef.current = true;
      const savedTime = getSavedEpisodeTime(ep);
      setTouchPreview({ ep, originalIdx, data: null, loading: true, savedTime });

      const data = await fetchEpisodePreview({
        title: details?.name,
        originTitle: details?.originName,
        year: details?.year,
        isAnime: isAnimeMovie,
        episodeName: ep.name
      });
      setTouchPreview((prev) =>
        prev && prev.originalIdx === originalIdx ? { ...prev, data, loading: false } : prev
      );
    }, 360);
  };

  const handleEpisodeTouchEnd = () => {
    if (longPressTimerRef.current) {
      clearTimeout(longPressTimerRef.current);
      longPressTimerRef.current = null;
    }
  };

  const handleEpisodeMouseEnter = (e, ep) => {
    if (!details) return;
    const rect = e.currentTarget.getBoundingClientRect();
    if (previewTimerRef.current) clearTimeout(previewTimerRef.current);

    previewTimerRef.current = setTimeout(async () => {
      const reqId = ++previewReqIdRef.current;
      const epStorageKey =
        details.name && ep.name
          ? `watch-progress:${details.name}:${ep.name}`
          : `watch-progress:${ep.linkM3u8?.split('?')[0]}`;
      const savedRaw = localStorage.getItem(epStorageKey);
      const savedTime = savedRaw ? parseFloat(savedRaw) : 0;

      setEpPreview({
        ep,
        rect: {
          top: rect.top,
          bottom: rect.bottom,
          left: rect.left,
          width: rect.width
        },
        data: null,
        loading: true,
        savedTime: savedTime > 10 ? savedTime : 0
      });

      const data = await fetchEpisodePreview({
        title: details.name,
        originTitle: details.originName,
        year: details.year,
        isAnime: isAnimeMovie,
        episodeName: ep.name
      });

      if (previewReqIdRef.current === reqId) {
        setEpPreview((prev) => (prev ? { ...prev, data, loading: false } : null));
      }
    }, 150);
  };

  const handleEpisodeMouseLeave = () => {
    if (previewTimerRef.current) {
      clearTimeout(previewTimerRef.current);
      previewTimerRef.current = null;
    }
    previewReqIdRef.current += 1;
    setEpPreview(null);
  };

  const playerRef = useRef(null);

  useEffect(() => {
    setCurrentSource(normalizeAllowedSource(movieSource));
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
    setShowAllActors(false);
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

          // KKPhim only (no multi-source fallback)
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
          
          // Pre-select server and episode based on watch history (works across TV & Web formats)
          const matchedHistory = watchHistory.find(
            (item) => item.slug === activeSlug && (item.source === activeSource || !item.source)
          );
          if (matchedHistory && data.servers && data.servers.length > 0) {
            const { serverIdx: foundSrvIdx, episodeIdx: foundEpIdx } =
              findSavedServerAndEpisode(data.servers, matchedHistory);
            setActiveServerIdx(foundSrvIdx);
            setActiveEpisodeIdx(foundEpIdx);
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

    // For PhimNganAPI, open the official player directly in a new tab to avoid embed domain lock
    if (details?.source === 'phimngan' && ep?.linkEmbed) {
      if (onWatchEpisode) {
        onWatchEpisode(details, ep, details.servers[serverIdx]?.serverName || 'Vietsub');
      }
      window.open(ep.linkEmbed, '_blank', 'noopener,noreferrer');
      return;
    }

    // Play from beginning
    setShouldScroll(true);
    setActiveServerIdx(serverIdx);
    setActiveEpisodeIdx(episodeIdx);
  };

  const handleCastToTV = async () => {
    if (!details || !isFirebaseValid || !syncCode) return;
    const ep =
      activeEpisodeIdx !== -1
        ? details.servers[activeServerIdx]?.episodes[activeEpisodeIdx]
        : details.servers[activeServerIdx]?.episodes?.[0];
    if (!ep) return;

    const epStorageKey = `watch-progress:${details.name}:${ep.name}`;
    const savedTime = parseFloat(localStorage.getItem(epStorageKey) || '0') || 0;

    setTvSentStatus('sending');
    const ok = await sendRemotePlayToTV(syncCode, {
      slug: details.slug,
      name: details.name,
      source: currentSource,
      posterUrl: details.posterUrl || details.thumbUrl || '',
      serverName: details.servers[activeServerIdx]?.serverName || 'Vietsub',
      episodeSlug: ep.slug,
      episodeName: ep.name,
      linkM3u8: ep.linkM3u8 || '',
      currentTime: savedTime
    });
    setTvSentStatus(ok ? 'sent' : 'error');
    setTimeout(() => setTvSentStatus(''), 2600);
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

  const isSingleMovie = Boolean(
    episodes.length === 1 &&
      (details?.type === 'single' ||
        /^(full|tập full|hd|fhd|vietsub|thuyết minh|lồng tiếng)$/i.test(
          (episodes[0]?.name || '').trim()
        ))
  );

  const isPlaying = activeEpisodeIdx !== -1 && details?.servers[activeServerIdx]?.episodes[activeEpisodeIdx];

  const renderCreditsCard = (inHero = false) => (
    <div className={`metadata-card-premium ${inHero ? 'in-hero' : ''}`}>
      <span className="panel-eyebrow">Hồ sơ tác phẩm</span>
      <h4 className="metadata-card-title">Thông tin chi tiết</h4>

      <div className="metadata-items-list">
        {details.director && details.director.length > 0 && (
          <div className="metadata-item">
            <span className="meta-item-label">Đạo diễn</span>
            <span className="meta-item-value meta-director">{details.director.join(', ')}</span>
          </div>
        )}
        {details.actor && details.actor.length > 0 && (
          <div className="metadata-item">
            <span className="meta-item-label">Diễn viên</span>
            <div className="actor-chips-list">
              {(showAllActors ? details.actor : details.actor.slice(0, 8)).map((actorName) => (
                <button
                  key={actorName}
                  type="button"
                  className="actor-chip"
                  onClick={() => navigate(`/actor/${encodeURIComponent(actorName.trim())}`)}
                  title={`Xem các phim của ${actorName}`}
                >
                  {actorName}
                </button>
              ))}
              {details.actor.length > 8 && (
                <button
                  type="button"
                  className="actor-chip actor-chip-more"
                  onClick={() => setShowAllActors((prev) => !prev)}
                >
                  {showAllActors ? 'Thu gọn' : `+${details.actor.length - 8} thêm`}
                </button>
              )}
            </div>
          </div>
        )}
        {details.category && details.category.length > 0 && (
          <div className="metadata-item">
            <span className="meta-item-label">Thể loại</span>
            <div className="meta-pill-list">
              {details.category.map((cat) => (
                <span key={cat} className="meta-pill">{cat}</span>
              ))}
            </div>
          </div>
        )}
        {details.country && details.country.length > 0 && (
          <div className="metadata-item">
            <span className="meta-item-label">Quốc gia</span>
            <div className="meta-pill-list">
              {details.country.map((ct) => (
                <span key={ct} className="meta-pill">{ct}</span>
              ))}
            </div>
          </div>
        )}
      </div>
    </div>
  );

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
          {/* Full-page cinematic blurred poster ambient backdrop (PC only — disabled on iPad/touch for zero heat) */}
          {(details.posterUrl || details.thumbUrl) && (
            <div className="detail-ambient-backdrop" aria-hidden="true">
              <div
                className="detail-ambient-poster-img"
                style={{ backgroundImage: `url(${details.posterUrl || details.thumbUrl})` }}
              />
              <div className="detail-ambient-vignette" />
            </div>
          )}
          
          {/* Immersive Video Player OR Cinematic Poster Hero Header */}
          {activeEpisodeIdx !== -1 && details.servers[activeServerIdx]?.episodes[activeEpisodeIdx] ? (
            <div className="detail-player-section-wrapper">
              <div ref={playerRef} className="detail-video-player-container">
                {details.servers[activeServerIdx].episodes[activeEpisodeIdx].linkM3u8 ? (
                  <Suspense
                    fallback={
                      <div className="loading-screen" style={{ minHeight: '100%' }}>
                        <div className="spinner"></div>
                      </div>
                    }
                  >
                  <CustomPlayer
                    src={details.servers[activeServerIdx].episodes[activeEpisodeIdx].linkM3u8}
                    linkEmbed={details.servers[activeServerIdx].episodes[activeEpisodeIdx].linkEmbed}
                    poster={details.thumbUrl || details.posterUrl}
                    movieSlug={details.slug}
                    movieTitle={details.name}
                    originTitle={details.originName}
                    movieYear={details.year}
                    isAnime={isAnimeMovie}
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
                    playerMode={playerMode}
                    onChangePlayerMode={handleChangePlayerMode}
                  />
                  </Suspense>
                ) : (
                  <iframe
                    src={details.servers[activeServerIdx].episodes[activeEpisodeIdx].linkEmbed}
                    allowFullScreen
                    title={details.servers[activeServerIdx].episodes[activeEpisodeIdx].name}
                    scrolling="no"
                    frameBorder="0"
                    allow="autoplay; fullscreen; encrypted-media; gyroscope; picture-in-picture"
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
                
                <div style={{ display: 'flex', alignItems: 'center', gap: '0.65rem', flexWrap: 'wrap' }}>
                  {details.servers[activeServerIdx]?.episodes[activeEpisodeIdx]?.linkM3u8 && (
                    <div className="source-segmented-control" role="group" aria-label="Chế độ trình phát">
                      <button
                        type="button"
                        className={`source-seg-btn ${playerMode === 'custom' ? 'active' : ''}`}
                        onClick={() => handleChangePlayerMode('custom')}
                        title="Trình phát Luxury Custom (Zero-Heat)"
                      >
                        Custom
                      </button>
                      <button
                        type="button"
                        className={`source-seg-btn ${playerMode === 'native' ? 'active' : ''}`}
                        onClick={() => handleChangePlayerMode('native')}
                        title="Trình phát mặc định hệ thống (Mát máy tối đa)"
                      >
                        Native
                      </button>
                    </div>
                  )}
                  {!details.servers[activeServerIdx]?.episodes[activeEpisodeIdx]?.linkM3u8 &&
                    details.servers[activeServerIdx]?.episodes[activeEpisodeIdx]?.linkEmbed && (
                      <a
                        href={details.servers[activeServerIdx].episodes[activeEpisodeIdx].linkEmbed}
                        target="_blank"
                        rel="noopener noreferrer"
                        className="detail-btn-watchlist"
                        style={{ textDecoration: 'none' }}
                      >
                        Mở trình phát gốc
                      </a>
                    )}
                  {isFirebaseValid && syncCode && details.source !== 'phimngan' && (
                    <button
                      type="button"
                      className={`detail-btn-watchlist ${tvSentStatus === 'sent' ? 'active' : ''}`}
                      onClick={handleCastToTV}
                      title="Gửi lệnh mở phim này ngay trên TV app cùng tài khoản Firebase"
                    >
                      <Tv size={17} />
                      <span>
                        {tvSentStatus === 'sending'
                          ? 'Đang gửi...'
                          : tvSentStatus === 'sent'
                            ? 'Đã gửi lên TV'
                            : 'Mở trên TV'}
                      </span>
                    </button>
                  )}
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
            </div>
          ) : (
            /* Immersive Cinema Hero Header Banner */
            <div className="detail-hero-banner">
              <div
                className="detail-hero-bg"
                style={{ backgroundImage: `url(${details.posterUrl || details.thumbUrl})` }}
              ></div>
              <div className="detail-hero-overlay"></div>
              
              <div className="detail-hero-content">
                <div className="detail-poster-wrapper">
                  <img 
                    src={details.posterUrl || details.thumbUrl} 
                    alt={details.name}
                    className="detail-poster-img"
                    draggable={false}
                    onError={(e) => {
                      e.target.src = 'https://placehold.co/300x450?text=No+Poster';
                    }}
                  />
                  {details.quality && <span className="detail-poster-badge">{details.quality}</span>}
                  <div className="detail-poster-title-overlay">
                    <div className="detail-poster-caption-title">{details.name}</div>
                    {details.originName && details.originName !== details.name && (
                      <div className="detail-poster-caption-origin">{details.originName}</div>
                    )}
                  </div>
                </div>
                
                <div className="detail-info-main">
                  <h1 className="detail-movie-title">{details.name}</h1>
                  {details.originName && <h2 className="detail-movie-origin">{details.originName}</h2>}
                  
                  <div className="detail-meta-badges">
                    {details.year && <span className="detail-meta-badge">{details.year}</span>}
                    {details.time && <span className="detail-meta-badge">{details.time}</span>}
                    {details.lang && <span className="detail-meta-badge lang">{details.lang}</span>}
                  </div>
                  
                  <p className="detail-desc">{details.description || "Nội dung phim đang được cập nhật..."}</p>
                  
                  <div className="detail-action-buttons">
                    {details.source === 'phimngan' ? (
                      <a
                        href={
                          details.servers[activeServerIdx]?.episodes?.[0]?.linkEmbed ||
                          `https://phimnganapi.com/embed?slug=${encodeURIComponent(details.slug)}`
                        }
                        target="_blank"
                        rel="noopener noreferrer"
                        className="detail-btn-play"
                        onClick={() => {
                          const ep = details.servers[activeServerIdx]?.episodes?.[0] || {
                            name: 'Full',
                            slug: 'full'
                          };
                          if (onWatchEpisode) {
                            onWatchEpisode(
                              details,
                              ep,
                              details.servers[activeServerIdx]?.serverName || 'Vietsub'
                            );
                          }
                        }}
                      >
                        <Play size={20} fill="currentColor" />
                        <span>Xem phim ngay</span>
                        <ExternalLink size={15} />
                      </a>
                    ) : (
                      episodes.length > 0 && (
                        <button
                          className="detail-btn-play"
                          onClick={() => {
                            if (savedHistory) {
                              const { serverIdx: foundSrvIdx, episodeIdx: foundEpIdx } =
                                findSavedServerAndEpisode(details.servers, savedHistory);
                              handlePlayEpisode(foundSrvIdx, foundEpIdx !== -1 ? foundEpIdx : 0);
                            } else {
                              handlePlayEpisode(0, 0);
                            }
                          }}
                        >
                          <Play size={20} fill="currentColor" />
                          <span>{savedHistory ? `Xem tiếp ${savedHistory.lastEpisodeName}` : 'Xem phim ngay'}</span>
                        </button>
                      )
                    )}
                    
                    {isFirebaseValid && syncCode && details.source !== 'phimngan' && (
                    <button
                      type="button"
                      className={`detail-btn-watchlist ${tvSentStatus === 'sent' ? 'active' : ''}`}
                      onClick={handleCastToTV}
                      title="Gửi lệnh mở phim này ngay trên TV app cùng tài khoản Firebase"
                    >
                      <Tv size={17} />
                      <span>
                        {tvSentStatus === 'sending'
                          ? 'Đang gửi...'
                          : tvSentStatus === 'sent'
                            ? 'Đã gửi lên TV'
                            : 'Mở trên TV'}
                      </span>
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

                {/* Editorial Film Credits Card integrated inside Hero Banner */}
                <aside className="detail-hero-credits">
                  {renderCreditsCard(true)}
                </aside>
              </div>
            </div>
          )}

          {/* Body Section: Full-width when Hero already shows Credits; 2-col while Playing */}
          {(!isSingleMovie || details.servers.length > 1 || isPlaying) && (
          <div className={`detail-page-body-grid ${!isPlaying || isSingleMovie ? 'single-movie' : ''}`}>
            
            {/* Single Movie: only show server switcher bar if there are multiple servers (e.g., Vietsub / Lồng Tiếng) */}
            {isSingleMovie ? (
              details.servers.length > 1 ? (
                <div className="single-movie-source-bar">
                  <div className="single-source-left">
                    <span className="panel-eyebrow" style={{ marginBottom: 0 }}>Bản chiếu</span>
                    <div className="server-tabs-editorial">
                      {details.servers.map((srv, idx) => {
                        const hasHls = srv.episodes?.some(ep => ep.linkM3u8);
                        return (
                          <button
                            key={idx}
                            className={`server-tab-editorial ${activeServerIdx === idx ? 'active' : ''}`}
                            onClick={() => {
                              setActiveServerIdx(idx);
                              if (activeEpisodeIdx !== -1) {
                                handlePlayEpisode(idx, 0);
                              }
                            }}
                          >
                            <span>{srv.serverName}</span>
                            {hasHls && <span className="hls-mini-tag">HLS</span>}
                          </button>
                        );
                      })}
                    </div>
                  </div>
                </div>
              ) : null
            ) : (
            <div className="detail-body-left">
              <section className="episodes-panel-editorial">
                <div className="episodes-panel-header">
                  <div>
                    <span className="panel-eyebrow">Phòng chiếu</span>
                    <div className="panel-title-row">
                      <h3 className="panel-title">Danh sách tập phim</h3>
                      {episodes.length > 0 && (
                        <span className="episode-count-pill">{episodes.length} tập</span>
                      )}
                    </div>
                  </div>
                </div>

                {episodes.length > 0 ? (
                  <div className="episodes-panel-body">
                    {/* Unified Toolbar: Server Tabs (Left) + View Mode & Arc Select (Right) */}
                    <div className="episodes-toolbar">
                      {details.servers.length > 1 ? (
                        <div className="server-tabs-editorial">
                          {details.servers.map((srv, idx) => {
                            const hasHls = srv.episodes?.some(ep => ep.linkM3u8);
                            return (
                              <button
                                key={idx}
                                className={`server-tab-editorial ${activeServerIdx === idx ? 'active' : ''}`}
                                onClick={() => {
                                  setActiveServerIdx(idx);
                                  setActiveEpisodeIdx(-1);
                                }}
                              >
                                <span>{srv.serverName}</span>
                                {hasHls && <span className="hls-mini-tag">HLS</span>}
                              </button>
                            );
                          })}
                        </div>
                      ) : (
                        <div />
                      )}

                      <div className="episodes-toolbar-right">
                        {groupTabs.length > 1 && (
                          <div className="arc-select-wrapper">
                            <span className="arc-select-label">Phần / Arc</span>
                            <CustomSelect
                              options={groupTabs}
                              value={activeGroupTab}
                              onChange={(val) => setActiveGroupTab(val)}
                              minWidth="215px"
                              ariaLabel="Chọn phần hoặc nhóm tập"
                            />
                          </div>
                        )}

                        <div className="ep-view-toggle" role="group" aria-label="Chế độ hiển thị tập">
                          <button
                            type="button"
                            className={`ep-view-btn ${episodeViewMode === 'compact' ? 'active' : ''}`}
                            onClick={() => toggleEpisodeViewMode('compact')}
                            title="Lưới gọn (PC: rê chuột để preview • iPad: nhấn giữ)"
                          >
                            <LayoutGrid size={15} />
                          </button>
                          <button
                            type="button"
                            className={`ep-view-btn ${episodeViewMode === 'cards' ? 'active' : ''}`}
                            onClick={() => toggleEpisodeViewMode('cards')}
                            title="Thẻ Preview cuộn ngang (xem ảnh & tóm tắt từng tập)"
                          >
                            <Rows3 size={15} />
                          </button>
                        </div>

                        {episodeViewMode === 'cards' && (
                          <div className="ep-scroll-arrows">
                            <button
                              type="button"
                              className="ep-scroll-arrow-btn"
                              onClick={() => handleScrollEpisodeCards('left')}
                              aria-label="Cuộn tập sang trái"
                            >
                              <ChevronLeft size={16} />
                            </button>
                            <button
                              type="button"
                              className="ep-scroll-arrow-btn"
                              onClick={() => handleScrollEpisodeCards('right')}
                              aria-label="Cuộn tập sang phải"
                            >
                              <ChevronRight size={16} />
                            </button>
                          </div>
                        )}
                      </div>
                    </div>

                    {/* Episode List: Horizontal Preview Cards OR Compact Grid */}
                    {episodeViewMode === 'cards' ? (
                      <div className="episode-cards-row" ref={epCardsRowRef}>
                        {(groupedEpisodes[activeGroupTab] || []).map(({ ep, originalIdx }) => {
                          const isCurrent = activeEpisodeIdx === originalIdx;
                          const epNumMatch = ep.name.match(/\d+/);
                          const epNum = epNumMatch ? parseInt(epNumMatch[0], 10) : originalIdx + 1;
                          const meta = showEpisodesMap[epNum];
                          const epLabel = ep.name.toLowerCase().includes('tập')
                            ? ep.name
                            : `Tập ${ep.name}`;
                          const thumbSrc = meta?.image || details?.thumbUrl || details?.posterUrl || '';
                          const savedTime = getSavedEpisodeTime(ep);

                          return (
                            <button
                              key={originalIdx}
                              ref={isCurrent ? activeEpCardRef : null}
                              type="button"
                              className={`episode-preview-card ${isCurrent ? 'active' : ''}`}
                              onClick={() => handlePlayEpisode(activeServerIdx, originalIdx)}
                            >
                              <div className="ep-card-thumb-wrap">
                                {thumbSrc && (
                                  <img
                                    src={thumbSrc}
                                    alt={epLabel}
                                    loading="lazy"
                                    className="ep-card-thumb"
                                    onError={(e) => {
                                      if (details?.thumbUrl && e.target.src !== details.thumbUrl) {
                                        e.target.src = details.thumbUrl;
                                      }
                                    }}
                                  />
                                )}
                                <div className="ep-card-scrim" />
                                <span className="ep-card-badge">{epLabel}</span>
                                <div className="ep-card-play-overlay">
                                  <Play size={16} fill="currentColor" />
                                </div>
                              </div>

                              <div className="ep-card-info">
                                <div className="ep-card-title">
                                  {meta?.title || `${details?.name} — ${epLabel}`}
                                </div>
                                <div className="ep-card-meta">
                                  {meta?.runtime && <span>{meta.runtime} phút</span>}
                                  {meta?.runtime && meta?.airdate && <span>·</span>}
                                  {meta?.airdate && <span>{meta.airdate}</span>}
                                  {savedTime > 0 && (
                                    <span className="ep-card-resume">
                                      Đã xem {formatTime(savedTime)}
                                    </span>
                                  )}
                                </div>
                                {meta?.summary && (
                                  <p className="ep-card-summary">{meta.summary}</p>
                                )}
                              </div>
                            </button>
                          );
                        })}
                      </div>
                    ) : (
                      <div className="episode-grid-premium">
                        {(groupedEpisodes[activeGroupTab] || []).map(({ ep, originalIdx }) => {
                          const isCurrent = activeEpisodeIdx === originalIdx;
                          return (
                            <button
                              key={originalIdx}
                              className={`episode-btn-premium ${isCurrent ? 'active' : ''}`}
                              onClick={() => {
                                if (longPressTriggeredRef.current) {
                                  longPressTriggeredRef.current = false;
                                  return;
                                }
                                handleEpisodeMouseLeave();
                                handlePlayEpisode(activeServerIdx, originalIdx);
                              }}
                              onMouseEnter={(e) => handleEpisodeMouseEnter(e, ep)}
                              onMouseLeave={handleEpisodeMouseLeave}
                              onTouchStart={() => handleEpisodeTouchStart(ep, originalIdx)}
                              onTouchEnd={handleEpisodeTouchEnd}
                              onTouchMove={handleEpisodeTouchEnd}
                              onContextMenu={(e) => {
                                if ('ontouchstart' in window) e.preventDefault();
                              }}
                            >
                              <Play size={11} fill="currentColor" className="ep-play-icon" />
                              <span>{ep.name.toLowerCase().includes('tập') ? ep.name : `Tập ${ep.name}`}</span>
                            </button>
                          );
                        })}
                      </div>
                    )}
                  </div>
                ) : (
                  <div className="episodes-empty-note">
                    Chưa có tập phim nào từ nguồn này. Hãy thử chuyển sang nguồn phát khác ở góc trên.
                  </div>
                )}
              </section>
            </div>
            )}

            {/* Show Credits Card below only when Playing (since Hero Banner is replaced by Player) */}
            {isPlaying && (
              <aside className="detail-body-right">
                {renderCreditsCard(false)}
              </aside>
            )}

          </div>
          )}

          {/* Related Movies / Seasons Section */}
          {relatedMovies.length > 0 && (
            <div className="related-section-premium">
              <h3 className="section-title-related">Các phần phim liên quan</h3>
              <div className="grid-container">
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

      {epPreview &&
        createPortal(
          (() => {
            const cardWidth = 310;
            const gap = 12;
            const centerX = epPreview.rect.left + epPreview.rect.width / 2;
            const clampedLeft = Math.max(
              16,
              Math.min(centerX - cardWidth / 2, window.innerWidth - cardWidth - 16)
            );
            const showBelow = epPreview.rect.top < 270;
            const posStyle = showBelow
              ? { top: `${epPreview.rect.bottom + gap}px`, left: `${clampedLeft}px` }
              : {
                  bottom: `${window.innerHeight - epPreview.rect.top + gap}px`,
                  left: `${clampedLeft}px`
                };

            const epLabel = epPreview.ep.name.toLowerCase().includes('tập')
              ? epPreview.ep.name
              : `Tập ${epPreview.ep.name}`;
            const thumbSrc =
              epPreview.data?.image || details?.thumbUrl || details?.posterUrl || '';

            return (
              <div className="episode-preview-popover" style={posStyle}>
                <div className="ep-preview-thumb-wrap">
                  {thumbSrc && (
                    <img
                      src={thumbSrc}
                      alt={epLabel}
                      className="ep-preview-thumb"
                      onError={(e) => {
                        if (details?.thumbUrl && e.target.src !== details.thumbUrl) {
                          e.target.src = details.thumbUrl;
                        }
                      }}
                    />
                  )}
                  <div className="ep-preview-thumb-scrim" />
                  <span className="ep-preview-badge">{epLabel}</span>
                  {epPreview.data?.runtime && (
                    <span className="ep-preview-runtime">
                      <Clock size={11} />
                      {epPreview.data.runtime} phút
                    </span>
                  )}
                </div>

                <div className="ep-preview-body">
                  {epPreview.loading ? (
                    <div className="ep-preview-skeleton">
                      <span className="ep-skel-line short" />
                      <span className="ep-skel-line" />
                    </div>
                  ) : (
                    <>
                      <div className="ep-preview-title">
                        {epPreview.data?.title || `${details?.name} — ${epLabel}`}
                      </div>
                      {epPreview.data?.airdate && (
                        <div className="ep-preview-date">
                          <Calendar size={11} />
                          <span>Phát sóng: {epPreview.data.airdate}</span>
                        </div>
                      )}
                      {epPreview.data?.summary ? (
                        <p className="ep-preview-summary">{epPreview.data.summary}</p>
                      ) : (
                        <p className="ep-preview-summary muted">
                          Bấm để phát ngay {epLabel} với chất lượng cao.
                        </p>
                      )}
                    </>
                  )}

                  {epPreview.savedTime > 0 && (
                    <div className="ep-preview-resume-strip">
                      <Play size={11} fill="currentColor" />
                      <span>Đang xem dở tại {formatTime(epPreview.savedTime)}</span>
                    </div>
                  )}
                </div>
              </div>
            );
          })(),
          document.body
        )}

      {/* Touch Long-Press Episode Preview Modal (iPad / Mobile) */}
      {touchPreview &&
        createPortal(
          <div className="modal-overlay" onClick={() => setTouchPreview(null)}>
            <div
              className="modal-content touch-preview-modal"
              onClick={(e) => e.stopPropagation()}
            >
              <button
                type="button"
                className="modal-close"
                onClick={() => setTouchPreview(null)}
                aria-label="Đóng preview"
              >
                <X size={16} />
              </button>

              <div className="ep-preview-thumb-wrap">
                <img
                  src={
                    touchPreview.data?.image ||
                    details?.thumbUrl ||
                    details?.posterUrl ||
                    ''
                  }
                  alt={touchPreview.ep.name}
                  className="ep-preview-thumb"
                />
                <div className="ep-preview-thumb-scrim" />
                <span className="ep-preview-badge">
                  {touchPreview.ep.name.toLowerCase().includes('tập')
                    ? touchPreview.ep.name
                    : `Tập ${touchPreview.ep.name}`}
                </span>
                {touchPreview.data?.runtime && (
                  <span className="ep-preview-runtime">
                    <Clock size={11} />
                    {touchPreview.data.runtime} phút
                  </span>
                )}
              </div>

              <div className="touch-preview-body">
                {touchPreview.loading ? (
                  <div className="ep-preview-skeleton">
                    <span className="ep-skel-line short" />
                    <span className="ep-skel-line" />
                  </div>
                ) : (
                  <>
                    <h3 className="ep-preview-title" style={{ fontSize: '1.4rem' }}>
                      {touchPreview.data?.title ||
                        `${details?.name} — ${touchPreview.ep.name}`}
                    </h3>
                    {touchPreview.data?.airdate && (
                      <div className="ep-preview-date">
                        <Calendar size={12} />
                        <span>Phát sóng: {touchPreview.data.airdate}</span>
                      </div>
                    )}
                    <p className="ep-preview-summary" style={{ WebkitLineClamp: 5 }}>
                      {touchPreview.data?.summary ||
                        'Chạm nút bên dưới để phát ngay tập phim này với chất lượng cao.'}
                    </p>
                  </>
                )}

                {touchPreview.savedTime > 0 && (
                  <div className="ep-preview-resume-strip">
                    <Play size={11} fill="currentColor" />
                    <span>Đang xem dở tại {formatTime(touchPreview.savedTime)}</span>
                  </div>
                )}

                <button
                  type="button"
                  className="btn btn-primary"
                  style={{ width: '100%', marginTop: '0.85rem' }}
                  onClick={() => {
                    const idx = touchPreview.originalIdx;
                    setTouchPreview(null);
                    handlePlayEpisode(activeServerIdx, idx);
                  }}
                >
                  <Play size={15} fill="currentColor" />
                  Phát tập này
                </button>
              </div>
            </div>
          </div>,
          document.body
        )}

      {resumeDialog &&
        createPortal(
          <div className="modal-overlay" onClick={() => setResumeDialog(null)}>
            <div
              className="modal-content"
              style={{ maxWidth: '420px', textAlign: 'center' }}
              onClick={(e) => e.stopPropagation()}
            >
              <span className="page-eyebrow">Tiếp tục phát</span>
              <h3 style={{ fontFamily: 'var(--font-display)', fontSize: '1.75rem', fontWeight: 500, color: 'var(--text-main)', marginBottom: '0.65rem' }}>
                Bạn muốn xem tiếp không?
              </h3>
              <p style={{ fontSize: '0.9rem', color: 'var(--text-muted)', lineHeight: 1.6, marginBottom: '1.75rem' }}>
                Hệ thống tìm thấy lịch sử xem dở tập phim này tại vị trí <strong style={{ color: 'var(--accent)' }}>{formatTime(resumeDialog.savedTime)}</strong>.
              </p>
              
              <div style={{ display: 'flex', flexDirection: 'column', gap: '0.75rem' }}>
                <button onClick={confirmResume} className="btn btn-primary" style={{ width: '100%' }}>
                  Xem tiếp từ {formatTime(resumeDialog.savedTime)}
                </button>
                
                <button onClick={confirmStartOver} className="btn btn-secondary" style={{ width: '100%' }}>
                  Xem lại từ đầu
                </button>

                <button 
                  onClick={() => setResumeDialog(null)}
                  style={{
                    background: 'transparent',
                    border: 'none',
                    color: 'var(--text-muted)',
                    padding: '0.45rem',
                    fontSize: '0.82rem',
                    letterSpacing: '0.08em',
                    textTransform: 'uppercase',
                    cursor: 'pointer',
                    marginTop: '0.25rem'
                  }}
                >
                  Hủy bỏ
                </button>
              </div>
            </div>
          </div>,
          document.body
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

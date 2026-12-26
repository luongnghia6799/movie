import React, { useState, useEffect, useCallback, lazy, Suspense } from 'react';
import { BrowserRouter as Router, Routes, Route, useLocation } from 'react-router-dom';
import Navbar from './components/Navbar';
import Home from './pages/Home';
import CustomCursor from './components/CustomCursor';
import ScrollToTopProgress from './components/ScrollToTopProgress';

const Browse = lazy(() => import('./pages/Browse'));
const Search = lazy(() => import('./pages/Search'));
const Watchlist = lazy(() => import('./pages/Watchlist'));
const ContinueWatching = lazy(() => import('./pages/ContinueWatching'));
const MovieDetail = lazy(() => import('./pages/MovieDetail'));
const Yugioh = lazy(() => import('./pages/Yugioh'));
const Actor = lazy(() => import('./pages/Actor'));
const Tonight = lazy(() => import('./pages/Tonight'));
const SyncModal = lazy(() => import('./components/SyncModal'));
import { 
  generateSyncCode, 
  saveWatchlistToCloud,
  removeHistoryItemFromCloud,
  upsertHistoryItemToCloud,
  subscribeUserData, 
  mergeLocalDataToFirebase, 
  isFirebaseValid,
  onAuthChange
} from './services/firebase';

const ScrollToTopOnRoute = () => {
  const { pathname, search } = useLocation();
  useEffect(() => {
    window.scrollTo({ top: 0, left: 0, behavior: 'instant' });
  }, [pathname, search]);
  return null;
};

const areListsEqual = (arr1, arr2) => {
  if (arr1 === arr2) return true;
  if (!arr1 || !arr2) return false;
  if (arr1.length !== arr2.length) return false;
  
  return arr1.every((item1, idx) => {
    const item2 = arr2[idx];
    if (!item1 || !item2) return false;
    const keys1 = Object.keys(item1);
    const keys2 = Object.keys(item2);
    if (keys1.length !== keys2.length) return false;
    return keys1.every(key => item1[key] === item2[key]);
  });
};

function App() {
  // Sync Modal visibility
  const [isSyncOpen, setIsSyncOpen] = useState(false);



  // Global API source locked to KKPhim
  const [apiSource, setApiSource] = useState(() => {
    localStorage.setItem('apiSource', 'kkphim');
    return 'kkphim';
  });

  // Unique Sync Code for Firebase database sync
  const [syncCode, setSyncCode] = useState(() => {
    let saved = localStorage.getItem('syncCode');
    if (!saved && isFirebaseValid) {
      saved = generateSyncCode();
      localStorage.setItem('syncCode', saved);
    }
    return saved || '';
  });

  // Current logged in user state
  const [currentUser, setCurrentUser] = useState(null);

  // Monitor Firebase Auth State transitions
  useEffect(() => {
    if (!isFirebaseValid) return;
    
    const unsubscribe = onAuthChange((user) => {
      setCurrentUser(user);
      if (user) {
        // Logged in: use the Firebase UID as the sync key to link accounts
        localStorage.setItem('syncCode', user.uid);
        setSyncCode(user.uid);
        
        // Cloud is source of truth for existing accounts; only seed if brand new cloud doc
        const currentLocalWatchlist = JSON.parse(localStorage.getItem('watchlist') || '[]');
        const currentLocalHistory = JSON.parse(localStorage.getItem('watchHistory') || '[]');
        
        mergeLocalDataToFirebase(user.uid, currentLocalWatchlist, currentLocalHistory).then((cloudData) => {
          if (cloudData) {
            setWatchlist(cloudData.watchlist);
            setWatchHistory(cloudData.watchHistory);
          }
        });
      } else {
        // Logged out: fall back to a short-lived or local anonymous sync code
        let saved = localStorage.getItem('syncCode');
        if (!saved || saved.length > 20) { // UID is long (28 chars), Sync Codes are short (e.g. LY-XXXXX)
          saved = generateSyncCode();
          localStorage.setItem('syncCode', saved);
        }
        setSyncCode(saved);
      }
    });

    return () => unsubscribe();
  }, []);

  // Watchlist state (Favorites)
  const [watchlist, setWatchlist] = useState(() => {
    const DEFAULT_PINNED = [
      {
        id: "dao-hai-tac",
        name: "Đảo Hải Tặc",
        originName: "One Piece",
        slug: "dao-hai-tac",
        posterUrl: "https://phimimg.com/upload/vod/20240310-1/31e6c244a0673838a46732d3b4f0b190.jpg",
        thumbUrl: "https://phimimg.com/upload/vod/20240310-1/d61250d0c1670917fd783a1b48cbb29c.jpg",
        year: 1999,
        quality: "FHD",
        lang: "Vietsub + Lồng Tiếng",
        source: "kkphim"
      },
      {
        id: "naruto",
        name: "Naruto",
        originName: "Naruto",
        slug: "naruto",
        posterUrl: "https://phimimg.com/upload/vod/20240902-1/7dcfa841d910cc96425432f893f2a192.jpg",
        thumbUrl: "https://phimimg.com/upload/vod/20240902-1/b6351dd1c32a103effae4d0c28093061.jpg",
        year: 2002,
        quality: "FHD",
        lang: "Vietsub",
        source: "kkphim"
      },
      {
        id: "naruto-shippuden",
        name: "Naruto Shippuden",
        originName: "Naruto Shippuden",
        slug: "naruto-shippuden",
        posterUrl: "https://phimimg.com/upload/vod/20240902-1/7eed050b63a25cdde46ac7d4ca1383b7.jpg",
        thumbUrl: "https://phimimg.com/upload/vod/20240902-1/906557a923eec92f176a1be6add31ac6.jpg",
        year: 2007,
        quality: "FHD",
        lang: "Vietsub",
        source: "kkphim"
      },
      {
        id: "dao-kiem-than-vuc-phan-1",
        name: "Đao Kiếm Thần Vực (Phần 1)",
        originName: "Sword Art Online (Season 1)",
        slug: "dao-kiem-than-vuc-phan-1",
        posterUrl: "https://phimimg.com/upload/vod/20250316-1/dc71c8a99074fd5ad2818640d7196ecd.jpg",
        thumbUrl: "https://phimimg.com/upload/vod/20250316-1/41ad7849cabddf9e34da8f88e04d8469.jpg",
        year: 2012,
        quality: "FHD",
        lang: "Vietsub",
        source: "kkphim"
      }
    ];

    try {
      const saved = localStorage.getItem('watchlist');
      if (saved === null) {
        return DEFAULT_PINNED;
      }
      const parsed = JSON.parse(saved);
      if (!Array.isArray(parsed)) return DEFAULT_PINNED;
      // Clean up old broken entries only (never re-inject deleted DEFAULT_PINNED items!)
      return parsed.filter(
        item =>
          !(item.slug === 'su-menh-than-chet' && item.source === 'kkphim') &&
          !(item.slug === 'bleach' && item.source === 'ophim')
      );
    } catch {
      return DEFAULT_PINNED;
    }
  });

  // Continue Watching state (Watch History)
  const [watchHistory, setWatchHistory] = useState(() => {
    try {
      const saved = localStorage.getItem('watchHistory');
      return saved ? JSON.parse(saved) : [];
    } catch {
      return [];
    }
  });

  // Initialize theme from localStorage or default to dark
  useEffect(() => {
    const savedTheme = localStorage.getItem('theme') || 'dark';
    document.documentElement.setAttribute('data-theme', savedTheme);
  }, []);

  // Disable native Windows / browser right-click context menu globally (except inside text inputs)
  useEffect(() => {
    const handleContextMenu = (e) => {
      const tag = e.target?.tagName;
      if (tag === 'INPUT' || tag === 'TEXTAREA') return;
      e.preventDefault();
    };
    window.addEventListener('contextmenu', handleContextMenu);
    return () => window.removeEventListener('contextmenu', handleContextMenu);
  }, []);

  // Subscribe to real-time database updates from Firestore
  useEffect(() => {
    if (!isFirebaseValid || !syncCode) return;

    const unsubscribe = subscribeUserData(syncCode, (data) => {
      if (data.watchlist) {
        setWatchlist((current) => {
          const isSame = areListsEqual(current, data.watchlist);
          return isSame ? current : data.watchlist;
        });
      }
      if (data.watchHistory) {
        setWatchHistory((current) => {
          const isSame = areListsEqual(current, data.watchHistory);
          return isSame ? current : data.watchHistory;
        });
      }
    });

    return () => unsubscribe();
  }, [syncCode]);

  // Listen for sync parameter in URL (supports Firebase Sync Code & legacy Base64 sync link)
  useEffect(() => {
    const params = new URLSearchParams(window.location.search);
    const syncData = params.get('sync');
    if (syncData) {
      if (syncData.startsWith('LY-')) {
        // Firebase Cloud Sync Code
        localStorage.setItem('syncCode', syncData);
        setSyncCode(syncData);
        window.history.replaceState({}, document.title, window.location.pathname);
        
        if (isFirebaseValid) {
          mergeLocalDataToFirebase(syncData, watchlist, watchHistory).then((merged) => {
            if (merged) {
              setWatchlist(merged.watchlist);
              setWatchHistory(merged.watchHistory);
            }
          });
        }
        alert('Liên kết và đồng bộ Cloud thành công! 🎉');
      } else {
        // Legacy Base64 import
        try {
          const decodedStr = decodeURIComponent(atob(syncData).split('').map(function(c) {
            return '%' + ('00' + c.charCodeAt(0).toString(16)).slice(-2);
          }).join(''));

          const parsed = JSON.parse(decodedStr);
          if (parsed.watchlist || parsed.watchHistory) {
            if (parsed.watchlist) {
              localStorage.setItem('watchlist', JSON.stringify(parsed.watchlist));
              setWatchlist(parsed.watchlist);
            }
            if (parsed.watchHistory) {
              localStorage.setItem('watchHistory', JSON.stringify(parsed.watchHistory));
              setWatchHistory(parsed.watchHistory);
            }
            // Remove query params from URL
            window.history.replaceState({}, document.title, window.location.pathname);
            alert('Đồng bộ dữ liệu thiết bị thành công! 🎉');
          }
        } catch (err) {
          console.error("Legacy sync data decoding failed:", err);
        }
      }
    }
  }, []);

  // Persist API Source changes
  useEffect(() => {
    localStorage.setItem('apiSource', apiSource);
  }, [apiSource]);

  // Refs to always hold the latest state without triggering stale Firestore overwrites
  const syncCodeRef = React.useRef(syncCode);
  const watchlistRef = React.useRef(watchlist);
  const watchHistoryRef = React.useRef(watchHistory);

  useEffect(() => {
    syncCodeRef.current = syncCode;
  }, [syncCode]);

  // Persist to localStorage only (NEVER auto-write to Firestore on mount or onSnapshot receive!)
  useEffect(() => {
    watchlistRef.current = watchlist;
    localStorage.setItem('watchlist', JSON.stringify(watchlist));
  }, [watchlist]);

  useEffect(() => {
    watchHistoryRef.current = watchHistory;
    localStorage.setItem('watchHistory', JSON.stringify(watchHistory));
  }, [watchHistory]);

  // Toggle movie in Favorites list (explicit user action -> writes ONLY watchlist to Cloud)
  const toggleWatchlist = useCallback((movie) => {
    setWatchlist((prev) => {
      const exists = prev.some(item => item.slug === movie.slug && item.source === movie.source);
      const next = exists
        ? prev.filter(item => !(item.slug === movie.slug && item.source === movie.source))
        : [
            {
              id: movie.id,
              name: movie.name,
              originName: movie.originName || movie.original_name || '',
              slug: movie.slug,
              posterUrl: movie.posterUrl,
              thumbUrl: movie.thumbUrl,
              year: movie.year,
              quality: movie.quality,
              lang: movie.lang || movie.language || 'Vietsub',
              source: movie.source
            },
            ...prev
          ];
      watchlistRef.current = next;
      if (isFirebaseValid && syncCodeRef.current) {
        saveWatchlistToCloud(syncCodeRef.current, next);
      }
      return next;
    });
  }, []);

  // Add or update movie in Continue Watching list (atomic upsert on Cloud -> never resurrects deleted movies!)
  const onWatchEpisode = useCallback((movie, episode, serverName) => {
    if (!movie) return;

    const epObj = episode || {
      name: movie.episodeName || movie.lastEpisodeName || 'Tập 1',
      slug: movie.episodeSlug || movie.lastEpisodeSlug || 'tap-1'
    };
    const sName = serverName || movie.serverName || 'Vietsub';
    const epNameStr = String(epObj?.name || 'Tập 1');
    const lastEpisodeName = epNameStr.toLowerCase().includes('tập') ? epNameStr : `Tập ${epNameStr}`;
    const lastEpisodeSlug = epObj?.slug || 'tap-1';

    setWatchHistory((prev) => {
      if (prev.length > 0) {
        const top = prev[0];
        if (
          top.slug === movie.slug &&
          top.source === movie.source &&
          top.lastEpisodeSlug === lastEpisodeSlug &&
          top.serverName === sName &&
          top.lastEpisodeName === lastEpisodeName
        ) {
          return prev;
        }
      }

      const filtered = prev.filter(item => item.slug !== movie.slug);
      
      const newEntry = {
        id: movie.id,
        name: movie.name,
        slug: movie.slug,
        posterUrl: movie.posterUrl,
        thumbUrl: movie.thumbUrl,
        year: movie.year,
        quality: movie.quality,
        lang: movie.lang,
        source: movie.source || 'kkphim',
        serverName: sName,
        lastEpisodeName: lastEpisodeName,
        lastEpisodeSlug: lastEpisodeSlug
      };

      const next = [newEntry, ...filtered].slice(0, 20);
      watchHistoryRef.current = next;
      if (isFirebaseValid && syncCodeRef.current) {
        upsertHistoryItemToCloud(syncCodeRef.current, newEntry);
      }
      return next;
    });
  }, []);

  // Update curated list tag for a watchlist movie (writes ONLY watchlist to Cloud)
  const updateWatchlistTag = useCallback((movie, tag) => {
    if (!movie) return;
    setWatchlist((prev) => {
      const next = prev.map((item) =>
        item.slug === movie.slug && item.source === movie.source
          ? { ...item, listTag: tag || '' }
          : item
      );
      watchlistRef.current = next;
      if (isFirebaseValid && syncCodeRef.current) {
        saveWatchlistToCloud(syncCodeRef.current, next);
      }
      return next;
    });
  }, []);

  // Remove movie from Continue Watching list (atomic delete by slug on Cloud -> never resurrects!)
  const removeFromWatchHistory = useCallback((slug) => {
    if (!slug) return;
    setWatchHistory((prev) => {
      const next = prev.filter((item) => item.slug !== slug);
      watchHistoryRef.current = next;
      return next;
    });
    if (isFirebaseValid && syncCodeRef.current) {
      removeHistoryItemFromCloud(syncCodeRef.current, slug);
    }
  }, []);

  const [showSplash, setShowSplash] = useState(true);
  const [fadeSplash, setFadeSplash] = useState(false);

  useEffect(() => {
    const fadeTimer = setTimeout(() => {
      setFadeSplash(true);
    }, 1150);
    const removeTimer = setTimeout(() => {
      setShowSplash(false);
    }, 1700);
    return () => {
      clearTimeout(fadeTimer);
      clearTimeout(removeTimer);
    };
  }, []);

  useEffect(() => {
    if (showSplash) {
      document.body.style.overflow = 'hidden';
    } else {
      document.body.style.overflow = '';
    }
    return () => {
      document.body.style.overflow = '';
    };
  }, [showSplash]);

  return (
    <>
      {showSplash && (
        <div className={`app-splash-screen ${fadeSplash ? 'fade-out' : ''}`}>
          <div className="splash-content">
            <div className="splash-logo-wrapper">
              <img src="/logo.png" alt="LyangMovie Logo" className="splash-logo" />
            </div>
            <h1 className="splash-title">LYANGMOVIE</h1>
            <p className="splash-subtitle">Curated Cinema Experience</p>
            <div className="splash-loader-bar">
              <div className="splash-loader-progress"></div>
            </div>
          </div>
        </div>
      )}
      <Router>
        <ScrollToTopOnRoute />
        <div className="app-container">
        <Navbar 
          apiSource={apiSource} 
          setApiSource={setApiSource} 
          onOpenSync={() => setIsSyncOpen(true)} 
        />
        
        <main className="main-content">
          <Suspense
            fallback={
              <div className="loading-screen">
                <div className="spinner"></div>
              </div>
            }
          >
          <Routes>
            <Route
              path="/"
              element={
                <Home
                  apiSource={apiSource}
                  watchlist={watchlist}
                  watchHistory={watchHistory}
                  toggleWatchlist={toggleWatchlist}
                  onWatchEpisode={onWatchEpisode}
                />
              }
            />
            <Route
              path="/continue-watching"
              element={
                <ContinueWatching
                  watchHistory={watchHistory}
                  watchlist={watchlist}
                  toggleWatchlist={toggleWatchlist}
                  onWatchEpisode={onWatchEpisode}
                  removeFromWatchHistory={removeFromWatchHistory}
                  apiSource={apiSource}
                />
              }
            />
            <Route
              path="/browse/:categorySlug"
              element={
                <Browse
                  apiSource={apiSource}
                  watchlist={watchlist}
                  watchHistory={watchHistory}
                  toggleWatchlist={toggleWatchlist}
                  onWatchEpisode={onWatchEpisode}
                />
              }
            />
            <Route
              path="/search"
              element={
                <Search
                  apiSource={apiSource}
                  watchlist={watchlist}
                  watchHistory={watchHistory}
                  toggleWatchlist={toggleWatchlist}
                  onWatchEpisode={onWatchEpisode}
                />
              }
            />
            <Route
              path="/tonight"
              element={
                <Tonight
                  apiSource={apiSource}
                  watchlist={watchlist}
                  watchHistory={watchHistory}
                  toggleWatchlist={toggleWatchlist}
                />
              }
            />
            <Route
              path="/watchlist"
              element={
                <Watchlist
                  watchlist={watchlist}
                  watchHistory={watchHistory}
                  toggleWatchlist={toggleWatchlist}
                  updateWatchlistTag={updateWatchlistTag}
                  apiSource={apiSource}
                />
              }
            />
            <Route
              path="/movie/:source/:slug"
              element={
                <MovieDetail
                  watchlist={watchlist}
                  watchHistory={watchHistory}
                  toggleWatchlist={toggleWatchlist}
                  onWatchEpisode={onWatchEpisode}
                  apiSource={apiSource}
                  syncCode={syncCode}
                />
              }
            />
            <Route
              path="/actor/:actorName"
              element={<Actor />}
            />
            <Route
              path="/yugioh"
              element={
                <Yugioh
                  watchlist={watchlist}
                  watchHistory={watchHistory}
                  toggleWatchlist={toggleWatchlist}
                  onWatchEpisode={onWatchEpisode}
                />
              }
            />
            <Route
              path="/yugioh/:episode"
              element={
                <Yugioh
                  watchlist={watchlist}
                  watchHistory={watchHistory}
                  toggleWatchlist={toggleWatchlist}
                  onWatchEpisode={onWatchEpisode}
                />
              }
            />
          </Routes>
          </Suspense>
        </main>

        {isSyncOpen && (
          <Suspense fallback={null}>
            <SyncModal
              watchlist={watchlist}
              watchHistory={watchHistory}
              syncCode={syncCode}
              setSyncCode={setSyncCode}
              currentUser={currentUser}
              onClose={() => setIsSyncOpen(false)}
            />
          </Suspense>
        )}

        <ScrollToTopProgress />
      </div>
    </Router>
    </>
  );
}

export default App;

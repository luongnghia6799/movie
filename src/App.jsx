import React, { useState, useEffect, useCallback } from 'react';
import { BrowserRouter as Router, Routes, Route } from 'react-router-dom';
import Navbar from './components/Navbar';
import Home from './pages/Home';
import Browse from './pages/Browse';
import Search from './pages/Search';
import Watchlist from './pages/Watchlist';
import ContinueWatching from './pages/ContinueWatching';
import MovieDetail from './pages/MovieDetail';
import Yugioh from './pages/Yugioh';
import SyncModal from './components/SyncModal';
import CustomCursor from './components/CustomCursor';
import { 
  generateSyncCode, 
  saveUserData, 
  subscribeUserData, 
  mergeLocalDataToFirebase, 
  isFirebaseValid,
  onAuthChange
} from './services/firebase';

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



  // Global state for selected movie API source (ophim, kkphim, or nguonc)
  const [apiSource, setApiSource] = useState(() => {
    return localStorage.getItem('apiSource') || 'kkphim';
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
        
        // Read current local storage lists directly to avoid stale closures
        const currentLocalWatchlist = JSON.parse(localStorage.getItem('watchlist') || '[]');
        const currentLocalHistory = JSON.parse(localStorage.getItem('watchHistory') || '[]');
        
        // Merge current local storage lists to account Firestore doc
        mergeLocalDataToFirebase(user.uid, currentLocalWatchlist, currentLocalHistory).then((merged) => {
          if (merged) {
            setWatchlist(merged.watchlist);
            setWatchHistory(merged.watchHistory);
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
      },
      {
        id: "bleach",
        name: "Bleach",
        originName: "Bleach (2004)",
        slug: "bleach",
        posterUrl: "https://img.ophim.live/uploads/movies/bleach-poster.jpg",
        thumbUrl: "https://img.ophim.live/uploads/movies/bleach-thumb.jpg",
        year: 2004,
        quality: "HD",
        lang: "Vietsub",
        source: "ophim"
      }
    ];

    try {
      const saved = localStorage.getItem('watchlist');
      const parsed = saved ? JSON.parse(saved) : [];
      // Clean up old live action version
      const merged = parsed.filter(item => !(item.slug === 'su-menh-than-chet' && item.source === 'kkphim'));
      DEFAULT_PINNED.forEach(pinned => {
        const exists = merged.some(item => item.slug === pinned.slug && item.source === pinned.source);
        if (!exists) {
          merged.push(pinned);
        }
      });
      return merged;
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

  // Ref to always hold the latest syncCode without triggering effects
  const syncCodeRef = React.useRef(syncCode);
  useEffect(() => {
    syncCodeRef.current = syncCode;
  }, [syncCode]);

  // Persist watchlist & watchHistory changes together to prevent race condition write overrides
  useEffect(() => {
    localStorage.setItem('watchlist', JSON.stringify(watchlist));
    localStorage.setItem('watchHistory', JSON.stringify(watchHistory));
    if (isFirebaseValid && syncCodeRef.current) {
      saveUserData(syncCodeRef.current, watchlist, watchHistory);
    }
  }, [watchlist, watchHistory]);


  // Toggle movie in Favorites list
  const toggleWatchlist = useCallback((movie) => {
    setWatchlist((prev) => {
      const exists = prev.some(item => item.slug === movie.slug && item.source === movie.source);
      if (exists) {
        return prev.filter(item => !(item.slug === movie.slug && item.source === movie.source));
      } else {
        return [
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
      }
    });
  }, []);

  // Add or update movie in Continue Watching list
  const onWatchEpisode = useCallback((movie, episode, serverName) => {
    if (!movie) return;

    // Support both 3 arguments (movie, episode, serverName) and single merged object payload
    const epObj = episode || {
      name: movie.episodeName || movie.lastEpisodeName || 'Tập 1',
      slug: movie.episodeSlug || movie.lastEpisodeSlug || 'tap-1'
    };
    const sName = serverName || movie.serverName || 'Vietsub';
    const epNameStr = String(epObj?.name || 'Tập 1');
    const lastEpisodeName = epNameStr.toLowerCase().includes('tập') ? epNameStr : `Tập ${epNameStr}`;
    const lastEpisodeSlug = epObj?.slug || 'tap-1';

    setWatchHistory((prev) => {
      // Prevent unnecessary state updates if watching the exact same episode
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

      const filtered = prev.filter(item => !(item.slug === movie.slug && item.source === movie.source));
      
      const newEntry = {
        id: movie.id,
        name: movie.name,
        slug: movie.slug,
        posterUrl: movie.posterUrl,
        thumbUrl: movie.thumbUrl,
        year: movie.year,
        quality: movie.quality,
        lang: movie.lang,
        source: movie.source,
        serverName: sName,
        lastEpisodeName: lastEpisodeName,
        lastEpisodeSlug: lastEpisodeSlug
      };

      return [newEntry, ...filtered].slice(0, 20);
    });
  }, []);

  // Remove movie from Continue Watching list
  const removeFromWatchHistory = useCallback((slug, source) => {
    setWatchHistory((prev) => prev.filter(item => !(item.slug === slug && item.source === source)));
  }, []);

  const [showSplash, setShowSplash] = useState(true);
  const [fadeSplash, setFadeSplash] = useState(false);

  useEffect(() => {
    const fadeTimer = setTimeout(() => {
      setFadeSplash(true);
    }, 2000);
    const removeTimer = setTimeout(() => {
      setShowSplash(false);
    }, 2600);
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
            <p className="splash-subtitle">Trải nghiệm điện ảnh đỉnh cao</p>
            <div className="splash-loader-bar">
              <div className="splash-loader-progress"></div>
            </div>
          </div>
        </div>
      )}
      <Router>
        <div className="app-container">
        <CustomCursor />
        <Navbar 
          apiSource={apiSource} 
          setApiSource={setApiSource} 
          onOpenSync={() => setIsSyncOpen(true)} 
        />
        
        <main className="main-content">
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
              path="/watchlist"
              element={
                <Watchlist
                  watchlist={watchlist}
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
                />
              }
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
        </main>

        {isSyncOpen && (
          <SyncModal
            watchlist={watchlist}
            watchHistory={watchHistory}
            syncCode={syncCode}
            setSyncCode={setSyncCode}
            currentUser={currentUser}
            onClose={() => setIsSyncOpen(false)}
          />
        )}
      </div>
    </Router>
    </>
  );
}

export default App;

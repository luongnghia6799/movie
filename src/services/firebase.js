import { initializeApp } from 'firebase/app';
import { getFirestore, doc, onSnapshot, setDoc, getDoc } from 'firebase/firestore';
import { 
  getAuth, 
  signInWithEmailAndPassword, 
  createUserWithEmailAndPassword, 
  signOut, 
  onAuthStateChanged 
} from 'firebase/auth';

const firebaseConfig = {
  apiKey: import.meta.env.VITE_FIREBASE_API_KEY || "",
  authDomain: import.meta.env.VITE_FIREBASE_AUTH_DOMAIN || "",
  projectId: import.meta.env.VITE_FIREBASE_PROJECT_ID || "",
  storageBucket: import.meta.env.VITE_FIREBASE_STORAGE_BUCKET || "",
  messagingSenderId: import.meta.env.VITE_FIREBASE_MESSAGING_SENDER_ID || "",
  appId: import.meta.env.VITE_FIREBASE_APP_ID || ""
};

const isFirebaseValid = !!(firebaseConfig.apiKey && firebaseConfig.apiKey !== "YOUR_API_KEY");

let db = null;
let auth = null;

if (isFirebaseValid) {
  try {
    const app = initializeApp(firebaseConfig);
    db = getFirestore(app);
    auth = getAuth(app);
    console.log("Firebase initialized successfully!");
  } catch (error) {
    console.error("Firebase initialization failed:", error);
  }
} else {
  console.warn("Firebase config is missing or invalid. Sync will default to local-only mode.");
}

// Generate a readable 6-character sync code: LY-XXXX
export const generateSyncCode = () => {
  const chars = 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789'; // Avoid confusing chars like O, I, 0, 1
  let code = '';
  for (let i = 0; i < 5; i++) {
    code += chars.charAt(Math.floor(Math.random() * chars.length));
  }
  return `LY-${code}`;
};

// Save ONLY watchlist to Firestore (never overwrites watchHistory!)
export const saveWatchlistToCloud = async (syncKey, watchlist) => {
  if (!db || !syncKey) return;
  try {
    const docRef = doc(db, 'users', syncKey);
    await setDoc(
      docRef,
      {
        watchlist: watchlist || [],
        updatedAt: new Date().toISOString()
      },
      { merge: true }
    );
  } catch (err) {
    console.error('Error saving watchlist to Firestore:', err);
  }
};

// Atomically remove a single movie from Firestore watchHistory (read-modify-write so deletions NEVER resurrect)
export const removeHistoryItemFromCloud = async (syncKey, slug) => {
  if (!db || !syncKey || !slug) return;
  try {
    const docRef = doc(db, 'users', syncKey);
    const snap = await getDoc(docRef);
    const current = snap.exists() && Array.isArray(snap.data()?.watchHistory)
      ? snap.data().watchHistory
      : [];
    const next = current.filter((item) => item?.slug !== slug);
    await setDoc(
      docRef,
      {
        watchHistory: next,
        updatedAt: new Date().toISOString()
      },
      { merge: true }
    );
  } catch (err) {
    console.error('Error removing watchHistory item from Firestore:', err);
  }
};

// Atomically upsert a single watched movie onto latest Firestore watchHistory (never resurrects items deleted on other devices)
export const upsertHistoryItemToCloud = async (syncKey, newEntry) => {
  if (!db || !syncKey || !newEntry?.slug) return;
  try {
    const docRef = doc(db, 'users', syncKey);
    const snap = await getDoc(docRef);
    const current = snap.exists() && Array.isArray(snap.data()?.watchHistory)
      ? snap.data().watchHistory
      : [];
    const filtered = current.filter((item) => item?.slug !== newEntry.slug);
    const next = [newEntry, ...filtered].slice(0, 20);
    await setDoc(
      docRef,
      {
        watchHistory: next,
        updatedAt: new Date().toISOString()
      },
      { merge: true }
    );
  } catch (err) {
    console.error('Error upserting watchHistory item to Firestore:', err);
  }
};

// Save watchlist & watch history to Firestore
export const saveUserData = async (syncKey, watchlist, watchHistory) => {
  if (!db || !syncKey) return;
  try {
    const docRef = doc(db, 'users', syncKey);
    await setDoc(docRef, {
      watchlist: watchlist || [],
      watchHistory: watchHistory || [],
      updatedAt: new Date().toISOString()
    }, { merge: true });
  } catch (err) {
    console.error("Error saving user data to Firestore:", err);
  }
};

// Subscribe to real-time updates from Firestore
export const subscribeUserData = (syncKey, onUpdate) => {
  if (!db || !syncKey) return () => {};
  const docRef = doc(db, 'users', syncKey);
  return onSnapshot(docRef, (docSnap) => {
    if (docSnap.exists()) {
      const data = docSnap.data();
      onUpdate({
        watchlist: data.watchlist || [],
        watchHistory: data.watchHistory || []
      });
    }
  }, (err) => {
    console.error("Firestore subscription error:", err);
  });
};

// Fetch user data once from Firestore (returns null if doc doesn't exist yet)
export const fetchUserDataOnce = async (syncKey) => {
  if (!db || !syncKey) return null;
  try {
    const docRef = doc(db, 'users', syncKey);
    const docSnap = await getDoc(docRef);
    if (docSnap.exists()) {
      const data = docSnap.data();
      return {
        watchlist: Array.isArray(data.watchlist) ? data.watchlist : [],
        watchHistory: Array.isArray(data.watchHistory) ? data.watchHistory : []
      };
    }
    return null;
  } catch (err) {
    console.error('Error fetching user data from Firestore:', err);
    return null;
  }
};

// Link to an existing cloud syncKey: Cloud is source of truth if it exists;
// only seed from local data when the cloud document is brand new (does not exist yet).
export const mergeLocalDataToFirebase = async (syncKey, localWatchlist, localWatchHistory) => {
  if (!db || !syncKey) return null;
  try {
    const docRef = doc(db, 'users', syncKey);
    const docSnap = await getDoc(docRef);

    if (docSnap.exists()) {
      const data = docSnap.data();
      return {
        watchlist: Array.isArray(data.watchlist) ? data.watchlist : [],
        watchHistory: Array.isArray(data.watchHistory) ? data.watchHistory : []
      };
    }

    // Brand new cloud document: initialize with current local data
    const initialWatchlist = Array.isArray(localWatchlist) ? localWatchlist : [];
    const initialHistory = Array.isArray(localWatchHistory) ? localWatchHistory.slice(0, 20) : [];

    await setDoc(
      docRef,
      {
        watchlist: initialWatchlist,
        watchHistory: initialHistory,
        updatedAt: new Date().toISOString()
      },
      { merge: true }
    );

    return { watchlist: initialWatchlist, watchHistory: initialHistory };
  } catch (err) {
    console.error('Error syncing data with Firestore:', err);
    return null;
  }
};

// Authentication Helper Functions
export const loginWithEmail = (email, password) => {
  if (!auth) return Promise.reject("Firebase Auth not initialized");
  return signInWithEmailAndPassword(auth, email, password);
};

export const registerWithEmail = (email, password) => {
  if (!auth) return Promise.reject("Firebase Auth not initialized");
  return createUserWithEmailAndPassword(auth, email, password);
};

export const logout = () => {
  if (!auth) return Promise.reject("Firebase Auth not initialized");
  return signOut(auth);
};

export const onAuthChange = (callback) => {
  if (!auth) return () => {};
  return onAuthStateChanged(auth, callback);
};

// Update ONLY playback position/duration (ms) for a movie in Cloud watchHistory (syncs Web <-> TV resume minute)
export const updateHistoryProgressInCloud = async (syncKey, slug, episodeName, positionMs, durationMs) => {
  if (!db || !syncKey || !slug || !positionMs || positionMs < 5000) return;
  try {
    const docRef = doc(db, 'users', syncKey);
    const snap = await getDoc(docRef);
    if (!snap.exists()) return;
    const current = Array.isArray(snap.data()?.watchHistory) ? snap.data().watchHistory : [];
    let updated = false;
    const next = current.map((item) => {
      if (item?.slug === slug) {
        updated = true;
        return {
          ...item,
          ...(episodeName ? { lastEpisodeName: item.lastEpisodeName || episodeName } : {}),
          position: Math.round(positionMs),
          duration: durationMs > 0 ? Math.round(durationMs) : (item.duration || 0)
        };
      }
      return item;
    });
    if (!updated) return;
    await setDoc(
      docRef,
      {
        watchHistory: next,
        updatedAt: new Date().toISOString()
      },
      { merge: true }
    );
  } catch (err) {
    console.error('Error updating watchHistory progress in Firestore:', err);
  }
};

// Send Remote Play command to TV via Firestore (users/{syncKey}.remotePlay)
export const sendRemotePlayToTV = async (syncKey, payload) => {
  if (!db || !syncKey) return false;
  try {
    const docRef = doc(db, 'users', syncKey);
    await setDoc(
      docRef,
      {
        remotePlay: {
          ...payload,
          triggeredAt: Date.now()
        },
        updatedAt: new Date().toISOString()
      },
      { merge: true }
    );
    return true;
  } catch (err) {
    console.error('Error sending remote play to TV:', err);
    return false;
  }
};

export { db, auth, isFirebaseValid };

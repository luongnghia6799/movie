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

// Merge local storage data with Firestore data
export const mergeLocalDataToFirebase = async (syncKey, localWatchlist, localWatchHistory) => {
  if (!db || !syncKey) return null;
  try {
    const docRef = doc(db, 'users', syncKey);
    const docSnap = await getDoc(docRef);
    
    let remoteWatchlist = [];
    let remoteHistory = [];
    
    if (docSnap.exists()) {
      const data = docSnap.data();
      remoteWatchlist = data.watchlist || [];
      remoteHistory = data.watchHistory || [];
    }

    // Merge logic: combine both and filter out duplicates based on slug + source
    const mergedWatchlist = [...remoteWatchlist];
    localWatchlist.forEach(item => {
      const exists = mergedWatchlist.some(m => m.slug === item.slug && m.source === item.source);
      if (!exists) mergedWatchlist.push(item);
    });

    const mergedHistory = [...remoteHistory];
    localWatchHistory.forEach(item => {
      const exists = mergedHistory.some(m => m.slug === item.slug && m.source === item.source);
      if (!exists) mergedHistory.push(item);
    });

    // Sort or cap histories to keep standard limit (e.g. 20)
    const finalHistory = mergedHistory.slice(0, 20);

    // Save back to Firestore
    await setDoc(docRef, {
      watchlist: mergedWatchlist,
      watchHistory: finalHistory,
      updatedAt: new Date().toISOString()
    }, { merge: true });

    return { watchlist: mergedWatchlist, watchHistory: finalHistory };
  } catch (err) {
    console.error("Error merging data with Firestore:", err);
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

export { db, auth, isFirebaseValid };

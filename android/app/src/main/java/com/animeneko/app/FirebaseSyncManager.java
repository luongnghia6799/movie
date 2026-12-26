package com.animeneko.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.SharedPreferences;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import com.google.android.gms.tasks.OnCompleteListener;
import com.google.android.gms.tasks.Task;
import com.google.firebase.auth.AuthResult;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.EventListener;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.FirebaseFirestoreException;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.SetOptions;
import com.google.firebase.firestore.Source;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class FirebaseSyncManager {
    private static final String PREFS_NAME = "AnimeNekoPrefs";
    private static FirebaseAuth mAuth;
    private static FirebaseFirestore mDb;
    private static ListenerRegistration realtimeListener;

    public interface SyncCallback {
        void onSyncComplete();
    }

    public static void init() {
        try {
            mAuth = FirebaseAuth.getInstance();
            mDb = FirebaseFirestore.getInstance();
        } catch (Throwable t) {
            android.util.Log.e("FirebaseSyncManager", "Firebase init exception: " + t.getMessage());
            mAuth = null;
            mDb = null;
        }
    }

    public static FirebaseAuth getAuth() {
        if (mAuth == null) {
            init();
        }
        return mAuth;
    }

    public static boolean isUserLoggedIn() {
        try {
            FirebaseAuth auth = getAuth();
            return auth != null && auth.getCurrentUser() != null;
        } catch (Throwable t) {
            return false;
        }
    }

    public static String getUserEmail() {
        try {
            FirebaseAuth auth = getAuth();
            FirebaseUser user = auth != null ? auth.getCurrentUser() : null;
            return user != null ? user.getEmail() : null;
        } catch (Throwable t) {
            return null;
        }
    }

    public static void showAccountDialog(final Activity activity, final View tabView, final SyncCallback callback) {
        if (isUserLoggedIn()) {
            // Custom Luxury Cinema Account & Version Dialog
            final View accountView = LayoutInflater.from(activity).inflate(R.layout.dialog_account_luxury, null);
            TextView txtEmail = accountView.findViewById(R.id.txtAccountEmail);
            TextView txtVersion = accountView.findViewById(R.id.txtAccountVersion);
            final TextView btnCheckUpdate = accountView.findViewById(R.id.btnAccountCheckUpdate);
            final TextView btnToggleTrailer = accountView.findViewById(R.id.btnAccountToggleTrailer);
            final TextView btnToggleSkipAds = accountView.findViewById(R.id.btnAccountToggleSkipAds);
            final TextView btnLogout = accountView.findViewById(R.id.btnAccountLogout);
            final TextView btnClose = accountView.findViewById(R.id.btnAccountClose);

            if (txtEmail != null) {
                String email = getUserEmail();
                txtEmail.setText(email != null ? email : "Tài khoản LyangMovie");
            }
            if (txtVersion != null) {
                txtVersion.setText("Phiên bản " + AppUpdateManager.getLocalVersionLabel());
            }

            final AlertDialog accountDialog = new AlertDialog.Builder(activity)
                    .setView(accountView)
                    .setCancelable(true)
                    .create();
            if (accountDialog.getWindow() != null) {
                accountDialog.getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT));
            }

            if (btnCheckUpdate != null) {
                setupFocusScale(btnCheckUpdate);
                btnCheckUpdate.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        accountDialog.dismiss();
                        AppUpdateManager.checkForUpdates(activity, true);
                    }
                });
            }
            if (btnToggleTrailer != null) {
                final SharedPreferences trailerPrefs = activity.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
                final boolean[] enabledRef = new boolean[]{ trailerPrefs.getBoolean("auto_play_trailer", true) };
                final Runnable syncTrailerBtnUi = new Runnable() {
                    @Override
                    public void run() {
                        boolean on = enabledRef[0];
                        btnToggleTrailer.setText(on ? "Tự động phát Trailer: BẬT" : "Tự động phát Trailer: TẮT");
                        btnToggleTrailer.setSelected(on);
                        btnToggleTrailer.setTextColor(btnToggleTrailer.isFocused() ? 0xff0e0c09 : (on ? 0xffe8c77b : 0xff988f82));
                    }
                };
                syncTrailerBtnUi.run();
                btnToggleTrailer.setOnFocusChangeListener(new View.OnFocusChangeListener() {
                    @Override
                    public void onFocusChange(View v, boolean hasFocus) {
                        v.animate().scaleX(hasFocus ? 1.04f : 1.0f).scaleY(hasFocus ? 1.04f : 1.0f).setDuration(150).start();
                        syncTrailerBtnUi.run();
                    }
                });
                btnToggleTrailer.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        enabledRef[0] = !enabledRef[0];
                        trailerPrefs.edit().putBoolean("auto_play_trailer", enabledRef[0]).apply();
                        syncTrailerBtnUi.run();
                        Toast.makeText(activity,
                                enabledRef[0] ? "Đã BẬT tự động phát Trailer" : "Đã TẮT tự động phát Trailer",
                                Toast.LENGTH_SHORT).show();
                    }
                });
            }
            if (btnToggleSkipAds != null) {
                final SharedPreferences adsPrefs = activity.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
                final boolean[] adsEnabledRef = new boolean[]{ adsPrefs.getBoolean("auto_skip_hls_ads", true) };
                final Runnable syncAdsBtnUi = new Runnable() {
                    @Override
                    public void run() {
                        boolean on = adsEnabledRef[0];
                        btnToggleSkipAds.setText(on ? "Tự động bỏ qua Quảng cáo: BẬT" : "Tự động bỏ qua Quảng cáo: TẮT");
                        btnToggleSkipAds.setSelected(on);
                        btnToggleSkipAds.setTextColor(btnToggleSkipAds.isFocused() ? 0xff0e0c09 : (on ? 0xffe8c77b : 0xff988f82));
                    }
                };
                syncAdsBtnUi.run();
                btnToggleSkipAds.setOnFocusChangeListener(new View.OnFocusChangeListener() {
                    @Override
                    public void onFocusChange(View v, boolean hasFocus) {
                        v.animate().scaleX(hasFocus ? 1.04f : 1.0f).scaleY(hasFocus ? 1.04f : 1.0f).setDuration(150).start();
                        syncAdsBtnUi.run();
                    }
                });
                btnToggleSkipAds.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        adsEnabledRef[0] = !adsEnabledRef[0];
                        adsPrefs.edit().putBoolean("auto_skip_hls_ads", adsEnabledRef[0]).apply();
                        syncAdsBtnUi.run();
                    }
                });
            }
            if (btnLogout != null) {
                btnLogout.setOnFocusChangeListener(new View.OnFocusChangeListener() {
                    @Override
                    public void onFocusChange(View v, boolean hasFocus) {
                        v.animate().scaleX(hasFocus ? 1.04f : 1.0f).scaleY(hasFocus ? 1.04f : 1.0f).setDuration(150).start();
                        btnLogout.setTextColor(hasFocus ? 0xff0e0c09 : 0xfff87171);
                    }
                });
                btnLogout.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        accountDialog.dismiss();
                        stopRealtimeSync();
                        getAuth().signOut();
                        Toast.makeText(activity, "Đã đăng xuất tài khoản", Toast.LENGTH_SHORT).show();
                        SharedPreferences prefs = activity.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
                        prefs.edit().putString("watchlist", "[]").putString("history", "[]").apply();
                        if (callback != null) callback.onSyncComplete();
                    }
                });
            }
            if (btnClose != null) {
                btnClose.setOnFocusChangeListener(new View.OnFocusChangeListener() {
                    @Override
                    public void onFocusChange(View v, boolean hasFocus) {
                        v.animate().scaleX(hasFocus ? 1.04f : 1.0f).scaleY(hasFocus ? 1.04f : 1.0f).setDuration(150).start();
                        btnClose.setTextColor(hasFocus ? 0xff0e0c09 : 0xfff4efe6);
                    }
                });
                btnClose.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        accountDialog.dismiss();
                    }
                });
            }

            accountDialog.show();
            if (btnCheckUpdate != null) {
                btnCheckUpdate.requestFocus();
            }
        } else {
            // Hiển thị dialog đăng nhập
            final View dialogView = LayoutInflater.from(activity).inflate(R.layout.dialog_login, null);
            final EditText edtEmail = dialogView.findViewById(R.id.edtEmail);
            final EditText edtPassword = dialogView.findViewById(R.id.edtPassword);
            final Button btnLogin = dialogView.findViewById(R.id.btnLogin);
            final Button btnRegister = dialogView.findViewById(R.id.btnRegister);
            final Button btnCancel = dialogView.findViewById(R.id.btnCancel);

            setupFocusScale(edtEmail);
            setupFocusScale(edtPassword);
            setupFocusScale(btnLogin);
            setupFocusScale(btnRegister);
            setupFocusScale(btnCancel);

            final AlertDialog loginDialog = new AlertDialog.Builder(activity, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                    .setView(dialogView)
                    .setCancelable(true)
                    .create();

            btnLogin.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    String email = edtEmail.getText().toString().trim();
                    String password = edtPassword.getText().toString().trim();

                    if (email.isEmpty() || password.isEmpty()) {
                        Toast.makeText(activity, "Vui lòng nhập đầy đủ email và mật khẩu", Toast.LENGTH_SHORT).show();
                        return;
                    }

                    btnLogin.setEnabled(false);
                    getAuth().signInWithEmailAndPassword(email, password)
                            .addOnCompleteListener(activity, new OnCompleteListener<AuthResult>() {
                                @Override
                                public void onComplete(Task<AuthResult> task) {
                                    btnLogin.setEnabled(true);
                                    if (task.isSuccessful()) {
                                        Toast.makeText(activity, "Đăng nhập thành công!", Toast.LENGTH_SHORT).show();
                                        loginDialog.dismiss();
                                        
                                        // Tải dữ liệu từ Firestore xuống thiết bị
                                        fetchFromCloud(activity, callback);
                                    } else {
                                        String err = task.getException() != null ? task.getException().getMessage() : "Lỗi không xác định";
                                        Toast.makeText(activity, "Đăng nhập thất bại: " + err, Toast.LENGTH_LONG).show();
                                    }
                                }
                            });
                }
            });

            btnRegister.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    String email = edtEmail.getText().toString().trim();
                    String password = edtPassword.getText().toString().trim();

                    if (email.isEmpty() || password.isEmpty()) {
                        Toast.makeText(activity, "Vui lòng nhập đầy đủ email và mật khẩu", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    if (password.length() < 6) {
                        Toast.makeText(activity, "Mật khẩu phải từ 6 ký tự trở lên", Toast.LENGTH_SHORT).show();
                        return;
                    }

                    btnRegister.setEnabled(false);
                    getAuth().createUserWithEmailAndPassword(email, password)
                            .addOnCompleteListener(activity, new OnCompleteListener<AuthResult>() {
                                @Override
                                public void onComplete(Task<AuthResult> task) {
                                    btnRegister.setEnabled(true);
                                    if (task.isSuccessful()) {
                                        Toast.makeText(activity, "Đăng ký tài khoản thành công!", Toast.LENGTH_SHORT).show();
                                        loginDialog.dismiss();
                                        
                                        // Sync dữ liệu hiện tại lên Cloud luôn
                                        syncToCloud(activity);
                                        if (callback != null) callback.onSyncComplete();
                                    } else {
                                        String err = task.getException() != null ? task.getException().getMessage() : "Lỗi không xác định";
                                        Toast.makeText(activity, "Đăng ký thất bại: " + err, Toast.LENGTH_LONG).show();
                                    }
                                }
                            });
                }
            });

            btnCancel.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    loginDialog.dismiss();
                }
            });

            loginDialog.show();
        }
    }

    public static void ensureDefaultLogin(final Context context, final SyncCallback callback) {
        try {
            FirebaseAuth auth = getAuth();
            if (auth == null) {
                if (callback != null) callback.onSyncComplete();
                return;
            }
            if (isUserLoggedIn()) {
                fetchFromCloud(context, callback);
                return;
            }
            final String defaultEmail = "luong@gmail.com";
            final String defaultPass = "123456";
            auth.signInWithEmailAndPassword(defaultEmail, defaultPass)
                    .addOnCompleteListener(new OnCompleteListener<AuthResult>() {
                        @Override
                        public void onComplete(Task<AuthResult> task) {
                            try {
                                if (task.isSuccessful()) {
                                    fetchFromCloud(context, callback);
                                } else {
                                    FirebaseAuth a = getAuth();
                                    if (a != null) {
                                        a.createUserWithEmailAndPassword(defaultEmail, defaultPass)
                                                .addOnCompleteListener(new OnCompleteListener<AuthResult>() {
                                                    @Override
                                                    public void onComplete(Task<AuthResult> regTask) {
                                                        try {
                                                            if (regTask.isSuccessful()) {
                                                                syncToCloud(context);
                                                            }
                                                        } catch (Throwable ignored) {}
                                                        if (callback != null) callback.onSyncComplete();
                                                    }
                                                });
                                    } else {
                                        if (callback != null) callback.onSyncComplete();
                                    }
                                }
                            } catch (Throwable t) {
                                if (callback != null) callback.onSyncComplete();
                            }
                        }
                    });
        } catch (Throwable t) {
            android.util.Log.e("FirebaseSyncManager", "ensureDefaultLogin failed: " + t.getMessage());
            if (callback != null) callback.onSyncComplete();
        }
    }

    public static void stopRealtimeSync() {
        try {
            if (realtimeListener != null) {
                realtimeListener.remove();
                realtimeListener = null;
            }
        } catch (Throwable ignored) {}
    }

    public static void startRealtimeSync(final Context context, final SyncCallback callback) {
        try {
            stopRealtimeSync();
            FirebaseAuth auth = getAuth();
            if (auth == null || mDb == null) return;
            FirebaseUser user = auth.getCurrentUser();
            if (user == null) return;

            final Context appCtx = context.getApplicationContext();
            realtimeListener = mDb.collection("users").document(user.getUid())
                    .addSnapshotListener(new EventListener<DocumentSnapshot>() {
                        @Override
                        public void onEvent(DocumentSnapshot doc, FirebaseFirestoreException error) {
                            if (error != null || doc == null || !doc.exists()) return;
                            try {
                                applyCloudSnapshotToLocal(appCtx, doc);
                                handleRemotePlayIfFresh(appCtx, doc);
                                if (callback != null) callback.onSyncComplete();
                            } catch (Throwable t) {
                                t.printStackTrace();
                            }
                        }
                    });
        } catch (Throwable t) {
            t.printStackTrace();
        }
    }

    private static String nowIsoUtc() {
        java.text.SimpleDateFormat sdf = new java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", java.util.Locale.US);
        sdf.setTimeZone(java.util.TimeZone.getTimeZone("UTC"));
        return sdf.format(new java.util.Date());
    }

    private static Map<String, Object> buildCloudHistoryMap(JSONObject item) {
        String slug = item.optString("slug", "");
        String source = item.optString("source", "kkphim");
        boolean isTorrent = item.optBoolean("is_torrent", false)
                || "tmdb".equalsIgnoreCase(source)
                || slug.startsWith("tmdb-") || slug.startsWith("tmdb_");

        String thumb = item.optString("poster_url", "");
        if (thumb.isEmpty()) thumb = item.optString("thumb_url", "");

        Map<String, Object> historyMap = new HashMap<>();
        historyMap.put("id", slug);
        historyMap.put("slug", slug);
        historyMap.put("name", item.optString("name", ""));
        if (item.has("original_name")) historyMap.put("originName", item.optString("original_name", ""));
        historyMap.put("thumbUrl", thumb);
        historyMap.put("posterUrl", thumb);
        historyMap.put("quality", item.optString("quality", "HD"));
        historyMap.put("source", isTorrent ? "tmdb" : source);
        historyMap.put("lang", "Vietsub");
        historyMap.put("serverName", "Vietsub");
        historyMap.put("year", item.optInt("year", 2026));
        historyMap.put("isTorrent", isTorrent);
        if (item.has("imdb_id")) historyMap.put("imdbId", item.optString("imdb_id"));
        if (item.has("season")) historyMap.put("season", item.optInt("season", 0));
        if (item.has("episode")) historyMap.put("episode", item.optInt("episode", 0));
        if (item.has("is_tv")) historyMap.put("is_tv", item.optBoolean("is_tv", false));

        JSONObject watchedEp = item.optJSONObject("watchedEpisode");
        if (watchedEp != null) {
            historyMap.put("lastEpisodeName", watchedEp.optString("name", "Tập 1"));
            historyMap.put("lastEpisodeSlug", watchedEp.optString("slug", "tap-01"));
            if (watchedEp.has("position")) historyMap.put("position", watchedEp.optLong("position", 0));
            if (watchedEp.has("duration")) historyMap.put("duration", watchedEp.optLong("duration", 0));
        } else if (item.has("current_episode")) {
            historyMap.put("lastEpisodeName", item.optString("current_episode", "Tập 1"));
            historyMap.put("lastEpisodeSlug", "tap-01");
        }
        return historyMap;
    }

    private static Map<String, Object> buildCloudWatchlistMap(JSONObject item) {
        String slug = item.optString("slug", "");
        String source = item.optString("source", "kkphim");
        boolean isTorrent = item.optBoolean("is_torrent", false)
                || "tmdb".equalsIgnoreCase(source)
                || slug.startsWith("tmdb-") || slug.startsWith("tmdb_");

        String thumb = item.optString("poster_url", "");
        if (thumb.isEmpty()) thumb = item.optString("thumb_url", "");

        Map<String, Object> map = new HashMap<>();
        map.put("id", slug);
        map.put("slug", slug);
        map.put("name", item.optString("name", ""));
        map.put("originName", item.optString("original_name", ""));
        map.put("thumbUrl", thumb);
        map.put("posterUrl", thumb);
        map.put("quality", item.optString("quality", "HD"));
        map.put("source", isTorrent ? "tmdb" : source);
        map.put("isTorrent", isTorrent);
        if (item.has("imdb_id")) map.put("imdbId", item.optString("imdb_id"));
        map.put("lang", "Vietsub");
        map.put("year", item.optInt("year", 2026));
        return map;
    }

    private static boolean sameMovie(Map<String, Object> map, String slug, String source, boolean isTorrent) {
        if (map == null || slug == null) return false;
        String cSlug = map.get("slug") != null ? String.valueOf(map.get("slug")) : "";
        String cSource = map.get("source") != null ? String.valueOf(map.get("source")) : "kkphim";
        return slug.equals(cSlug) && (source.equals(cSource) || (isTorrent && "tmdb".equals(cSource)));
    }

    /**
     * Upsert ONLY the newly watched item onto the latest server watchHistory,
     * preserving all movies watched on Web and other devices.
     */
    public static void upsertWatchHistoryItem(final Context context, final JSONObject watchedItem) {
        try {
            if (watchedItem == null) return;
            final String slug = watchedItem.optString("slug", "");
            if (slug.isEmpty()) return;
            final String source = watchedItem.optString("source", "kkphim");
            final boolean isTorrent = watchedItem.optBoolean("is_torrent", false)
                    || "tmdb".equalsIgnoreCase(source)
                    || slug.startsWith("tmdb-") || slug.startsWith("tmdb_");

            FirebaseAuth auth = getAuth();
            if (auth == null || mDb == null) return;
            final FirebaseUser user = auth.getCurrentUser();
            if (user == null) return;

            final Context appCtx = context.getApplicationContext();
            final DocumentReference docRef = mDb.collection("users").document(user.getUid());

            // Prefer fresh server state so we never overwrite Web's latest history with stale cache
            docRef.get(Source.SERVER).addOnCompleteListener(new OnCompleteListener<DocumentSnapshot>() {
                @Override
                public void onComplete(Task<DocumentSnapshot> task) {
                    if (task.isSuccessful() && task.getResult() != null) {
                        writeSingleHistoryUpsert(appCtx, docRef, task.getResult(), watchedItem, slug, source, isTorrent);
                    } else {
                        // Offline fallback: read default cache
                        docRef.get().addOnCompleteListener(new OnCompleteListener<DocumentSnapshot>() {
                            @Override
                            public void onComplete(Task<DocumentSnapshot> fallbackTask) {
                                if (fallbackTask.isSuccessful() && fallbackTask.getResult() != null) {
                                    writeSingleHistoryUpsert(appCtx, docRef, fallbackTask.getResult(), watchedItem, slug, source, isTorrent);
                                }
                            }
                        });
                    }
                }
            });
        } catch (Throwable t) {
            t.printStackTrace();
        }
    }

    private static void writeSingleHistoryUpsert(Context appCtx, DocumentReference docRef, DocumentSnapshot doc,
                                                 JSONObject watchedItem, String slug, String source, boolean isTorrent) {
        try {
            List<Map<String, Object>> cloudHistory = new ArrayList<>();
            if (doc != null && doc.exists()) {
                List<Map<String, Object>> cHistory = (List<Map<String, Object>>) doc.get("watchHistory");
                if (cHistory != null) cloudHistory.addAll(cHistory);
            }

            // Remove existing entry for ONLY this movie, preserving all Web & other TV items in order
            for (int k = cloudHistory.size() - 1; k >= 0; k--) {
                if (sameMovie(cloudHistory.get(k), slug, source, isTorrent)) {
                    cloudHistory.remove(k);
                }
            }

            cloudHistory.add(0, buildCloudHistoryMap(watchedItem));
            if (cloudHistory.size() > 30) {
                cloudHistory = new ArrayList<>(cloudHistory.subList(0, 30));
            }

            Map<String, Object> data = new HashMap<>();
            data.put("watchHistory", cloudHistory);
            data.put("updatedAt", nowIsoUtc());
            docRef.set(data, SetOptions.merge());

            // Keep local SharedPreferences aligned with merged cloud order
            saveCloudHistoryToPrefs(appCtx, cloudHistory);
        } catch (Throwable t) {
            t.printStackTrace();
        }
    }

    /**
     * Add or remove a single movie in Cloud watchlist without disturbing other Web/TV favorites.
     */
    public static void updateWatchlistItem(final Context context, final JSONObject item, final boolean add) {
        try {
            if (item == null) return;
            final String slug = item.optString("slug", "");
            if (slug.isEmpty()) return;
            final String source = item.optString("source", "kkphim");
            final boolean isTorrent = item.optBoolean("is_torrent", false)
                    || "tmdb".equalsIgnoreCase(source)
                    || slug.startsWith("tmdb-") || slug.startsWith("tmdb_");

            FirebaseAuth auth = getAuth();
            if (auth == null || mDb == null) return;
            final FirebaseUser user = auth.getCurrentUser();
            if (user == null) return;

            final Context appCtx = context.getApplicationContext();
            final DocumentReference docRef = mDb.collection("users").document(user.getUid());
            docRef.get(Source.SERVER).addOnCompleteListener(new OnCompleteListener<DocumentSnapshot>() {
                @Override
                public void onComplete(Task<DocumentSnapshot> task) {
                    DocumentSnapshot snap = (task.isSuccessful() && task.getResult() != null) ? task.getResult() : null;
                    if (snap != null) {
                        writeSingleWatchlistUpdate(appCtx, docRef, snap, item, slug, source, isTorrent, add);
                    } else {
                        docRef.get().addOnCompleteListener(new OnCompleteListener<DocumentSnapshot>() {
                            @Override
                            public void onComplete(Task<DocumentSnapshot> fbTask) {
                                if (fbTask.isSuccessful() && fbTask.getResult() != null) {
                                    writeSingleWatchlistUpdate(appCtx, docRef, fbTask.getResult(), item, slug, source, isTorrent, add);
                                }
                            }
                        });
                    }
                }
            });
        } catch (Throwable t) {
            t.printStackTrace();
        }
    }

    private static void writeSingleWatchlistUpdate(Context appCtx, DocumentReference docRef, DocumentSnapshot doc,
                                                   JSONObject item, String slug, String source, boolean isTorrent, boolean add) {
        try {
            List<Map<String, Object>> cloudWatchlist = new ArrayList<>();
            if (doc != null && doc.exists()) {
                List<Map<String, Object>> cWatch = (List<Map<String, Object>>) doc.get("watchlist");
                if (cWatch != null) cloudWatchlist.addAll(cWatch);
            }

            for (int k = cloudWatchlist.size() - 1; k >= 0; k--) {
                if (sameMovie(cloudWatchlist.get(k), slug, source, isTorrent)) {
                    cloudWatchlist.remove(k);
                }
            }
            if (add) {
                cloudWatchlist.add(0, buildCloudWatchlistMap(item));
            }

            Map<String, Object> data = new HashMap<>();
            data.put("watchlist", cloudWatchlist);
            data.put("updatedAt", nowIsoUtc());
            docRef.set(data, SetOptions.merge());

            saveCloudWatchlistToPrefs(appCtx, cloudWatchlist);
        } catch (Throwable t) {
            t.printStackTrace();
        }
    }

    /**
     * Remove a single movie from Cloud watchHistory.
     */
    public static void removeWatchHistoryItem(final Context context, final String slugToRemove) {
        try {
            if (slugToRemove == null || slugToRemove.isEmpty()) return;
            FirebaseAuth auth = getAuth();
            if (auth == null || mDb == null) return;
            final FirebaseUser user = auth.getCurrentUser();
            if (user == null) return;

            final Context appCtx = context.getApplicationContext();
            final DocumentReference docRef = mDb.collection("users").document(user.getUid());
            docRef.get(Source.SERVER).addOnCompleteListener(new OnCompleteListener<DocumentSnapshot>() {
                @Override
                public void onComplete(Task<DocumentSnapshot> task) {
                    if (!task.isSuccessful() || task.getResult() == null || !task.getResult().exists()) return;
                    try {
                        List<Map<String, Object>> cloudHistory = new ArrayList<>();
                        List<Map<String, Object>> cHistory = (List<Map<String, Object>>) task.getResult().get("watchHistory");
                        if (cHistory != null) cloudHistory.addAll(cHistory);
                        for (int k = cloudHistory.size() - 1; k >= 0; k--) {
                            String cSlug = cloudHistory.get(k).get("slug") != null ? String.valueOf(cloudHistory.get(k).get("slug")) : "";
                            if (slugToRemove.equals(cSlug)) {
                                cloudHistory.remove(k);
                            }
                        }
                        Map<String, Object> data = new HashMap<>();
                        data.put("watchHistory", cloudHistory);
                        data.put("updatedAt", nowIsoUtc());
                        docRef.set(data, SetOptions.merge());
                        saveCloudHistoryToPrefs(appCtx, cloudHistory);
                    } catch (Throwable t) {
                        t.printStackTrace();
                    }
                }
            });
        } catch (Throwable t) {
            t.printStackTrace();
        }
    }

    /**
     * Clear Cloud watchHistory explicitly when user clicks "Xóa tất cả".
     */
    public static void clearCloudHistory(final Context context) {
        try {
            FirebaseAuth auth = getAuth();
            if (auth == null || mDb == null) return;
            final FirebaseUser user = auth.getCurrentUser();
            if (user == null) return;

            Map<String, Object> data = new HashMap<>();
            data.put("watchHistory", new ArrayList<Map<String, Object>>());
            data.put("updatedAt", nowIsoUtc());
            mDb.collection("users").document(user.getUid()).set(data, SetOptions.merge());
        } catch (Throwable t) {
            t.printStackTrace();
        }
    }

    public static void syncToCloud(final Context context) {
        try {
            FirebaseAuth auth = getAuth();
            if (auth == null || mDb == null) return;
            final FirebaseUser user = auth.getCurrentUser();
            if (user == null) return;

            final SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            final String localWatchlistJson = prefs.getString("watchlist", "[]");
            final String localHistoryJson = prefs.getString("history", "[]");
            final String rdApiKey = prefs.getString("rd_api_key", "");

            final DocumentReference docRef = mDb.collection("users").document(user.getUid());
            docRef.get(Source.SERVER).addOnCompleteListener(new OnCompleteListener<DocumentSnapshot>() {
                @Override
                public void onComplete(Task<DocumentSnapshot> task) {
                    if (!task.isSuccessful() || task.getResult() == null) return;
                    try {
                        DocumentSnapshot doc = task.getResult();
                        // Only seed initial local data if the Cloud document does not exist yet
                        if (doc.exists()) {
                            applyCloudSnapshotToLocal(context.getApplicationContext(), doc);
                            return;
                        }

                        List<Map<String, Object>> cloudWatchlist = new ArrayList<>();
                        List<Map<String, Object>> cloudHistory = new ArrayList<>();

                        JSONArray localWatchlist = new JSONArray(localWatchlistJson);
                        for (int i = 0; i < localWatchlist.length(); i++) {
                            JSONObject item = localWatchlist.getJSONObject(i);
                            if (!item.optString("slug").isEmpty()) {
                                cloudWatchlist.add(buildCloudWatchlistMap(item));
                            }
                        }

                        JSONArray localHistory = new JSONArray(localHistoryJson);
                        int limit = Math.min(localHistory.length(), 30);
                        for (int i = 0; i < limit; i++) {
                            JSONObject item = localHistory.getJSONObject(i);
                            if (!item.optString("slug").isEmpty()) {
                                cloudHistory.add(buildCloudHistoryMap(item));
                            }
                        }

                        Map<String, Object> data = new HashMap<>();
                        data.put("watchlist", cloudWatchlist);
                        data.put("watchHistory", cloudHistory);
                        if (!rdApiKey.isEmpty()) {
                            data.put("rdApiKey", rdApiKey);
                        }
                        data.put("updatedAt", nowIsoUtc());
                        docRef.set(data, SetOptions.merge());
                    } catch (Exception e) {
                        e.printStackTrace();
                    }
                }
            });
        } catch (Throwable t) {
            t.printStackTrace();
        }
    }

    private static void saveCloudWatchlistToPrefs(Context context, List<Map<String, Object>> watchlistCloud) {
        try {
            SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            JSONArray newWatchlist = new JSONArray();
            if (watchlistCloud != null) {
                for (Map<String, Object> map : watchlistCloud) {
                    if (map == null) continue;
                    JSONObject item = new JSONObject();
                    String slug = map.get("slug") != null ? String.valueOf(map.get("slug")) : "";
                    if (slug.isEmpty()) continue;
                    item.put("slug", slug);
                    item.put("name", map.get("name"));
                    item.put("original_name", map.get("originName"));

                    String thumb = map.get("posterUrl") != null ? String.valueOf(map.get("posterUrl")) : "";
                    if (thumb.isEmpty() && map.get("thumbUrl") != null) thumb = String.valueOf(map.get("thumbUrl"));
                    item.put("thumb_url", thumb);
                    item.put("poster_url", thumb);

                    item.put("quality", map.get("quality"));
                    String src = map.get("source") != null ? String.valueOf(map.get("source")) : "kkphim";
                    item.put("source", src);
                    item.put("current_episode", "");

                    String thumbLower = thumb.toLowerCase();
                    String epSlugLower = map.get("lastEpisodeSlug") != null ? String.valueOf(map.get("lastEpisodeSlug")).toLowerCase() : "";
                    boolean isTorrent = Boolean.TRUE.equals(map.get("isTorrent"))
                            || Boolean.TRUE.equals(map.get("is_torrent"))
                            || "tmdb".equalsIgnoreCase(src)
                            || "torrent".equalsIgnoreCase(src)
                            || map.get("imdbId") != null
                            || map.get("tmdbId") != null
                            || thumbLower.contains("image.tmdb.org")
                            || epSlugLower.contains("real-debrid")
                            || epSlugLower.contains("torrentio")
                            || epSlugLower.contains("magnet:")
                            || (slug.startsWith("tmdb-") || slug.startsWith("tmdb_") || slug.matches("^tt\\d+$") || slug.matches("^\\d+$"));
                    if (isTorrent) {
                        item.put("is_torrent", true);
                        item.put("source", "tmdb");
                        if (map.containsKey("imdbId")) item.put("imdb_id", map.get("imdbId"));
                    }
                    newWatchlist.put(item);
                }
            }
            prefs.edit().putString("watchlist", newWatchlist.toString()).apply();
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private static void saveCloudHistoryToPrefs(Context context, List<Map<String, Object>> historyCloud) {
        try {
            SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            JSONArray newHistory = new JSONArray();
            if (historyCloud != null) {
                for (Map<String, Object> map : historyCloud) {
                    if (map == null) continue;
                    JSONObject item = new JSONObject();
                    String slug = map.get("slug") != null ? String.valueOf(map.get("slug")) : "";
                    if (slug.isEmpty()) continue;
                    item.put("slug", slug);
                    item.put("name", map.get("name"));
                    if (map.containsKey("originName")) item.put("original_name", map.get("originName"));

                    String thumb = map.get("posterUrl") != null ? String.valueOf(map.get("posterUrl")) : "";
                    if (thumb.isEmpty() && map.get("thumbUrl") != null) thumb = String.valueOf(map.get("thumbUrl"));
                    item.put("thumb_url", thumb);
                    item.put("poster_url", thumb);

                    item.put("quality", map.get("quality"));
                    String src = map.get("source") != null ? String.valueOf(map.get("source")) : "kkphim";
                    item.put("source", src);
                    item.put("current_episode", map.get("lastEpisodeName"));

                    String thumbLower = thumb.toLowerCase();
                    String epSlugLower = map.get("lastEpisodeSlug") != null ? String.valueOf(map.get("lastEpisodeSlug")).toLowerCase() : "";
                    boolean isTorrent = Boolean.TRUE.equals(map.get("isTorrent"))
                            || Boolean.TRUE.equals(map.get("is_torrent"))
                            || "tmdb".equalsIgnoreCase(src)
                            || "torrent".equalsIgnoreCase(src)
                            || map.get("imdbId") != null
                            || map.get("tmdbId") != null
                            || thumbLower.contains("image.tmdb.org")
                            || epSlugLower.contains("real-debrid")
                            || epSlugLower.contains("torrentio")
                            || epSlugLower.contains("magnet:")
                            || (slug.startsWith("tmdb-") || slug.startsWith("tmdb_") || slug.matches("^tt\\d+$") || slug.matches("^\\d+$"));
                    if (isTorrent) {
                        item.put("is_torrent", true);
                        item.put("source", "tmdb");
                        if (map.containsKey("imdbId")) item.put("imdb_id", map.get("imdbId"));
                        if (map.containsKey("season")) item.put("season", map.get("season"));
                        if (map.containsKey("episode")) item.put("episode", map.get("episode"));
                        if (map.containsKey("is_tv")) item.put("is_tv", map.get("is_tv"));
                    }

                    JSONObject watchedEp = new JSONObject();
                    watchedEp.put("name", map.get("lastEpisodeName"));
                    watchedEp.put("slug", map.get("lastEpisodeSlug"));
                    if (map.containsKey("position")) watchedEp.put("position", map.get("position"));
                    if (map.containsKey("duration")) watchedEp.put("duration", map.get("duration"));
                    item.put("watchedEpisode", watchedEp);
                    item.put("watchedAt", System.currentTimeMillis());

                    newHistory.put(item);
                }
            }
            prefs.edit().putString("history", newHistory.toString()).apply();
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private static void applyCloudSnapshotToLocal(Context context, DocumentSnapshot doc) {
        if (doc == null || !doc.exists()) return;
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String cloudRdKey = (String) doc.get("rdApiKey");
        if (cloudRdKey != null && !cloudRdKey.isEmpty() && prefs.getString("rd_api_key", "").isEmpty()) {
            prefs.edit().putString("rd_api_key", cloudRdKey).apply();
        }
        // Cloud is source of truth (matching Web app behavior)
        List<Map<String, Object>> watchlistCloud = (List<Map<String, Object>>) doc.get("watchlist");
        List<Map<String, Object>> historyCloud = (List<Map<String, Object>>) doc.get("watchHistory");
        saveCloudWatchlistToPrefs(context, watchlistCloud);
        saveCloudHistoryToPrefs(context, historyCloud);
    }

    @SuppressWarnings("unchecked")
    private static void handleRemotePlayIfFresh(final Context appCtx, DocumentSnapshot doc) {
        if (doc == null || !doc.exists() || appCtx == null) return;
        try {
            Object rawRemote = doc.get("remotePlay");
            if (!(rawRemote instanceof Map)) return;
            Map<String, Object> remote = (Map<String, Object>) rawRemote;

            Object tsObj = remote.get("triggeredAt");
            long triggeredAt = 0L;
            if (tsObj instanceof Number) {
                triggeredAt = ((Number) tsObj).longValue();
            }
            if (triggeredAt <= 0L) return;

            SharedPreferences prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            long lastHandled = prefs.getLong("last_remote_play_ts", 0L);
            long ageMs = Math.abs(System.currentTimeMillis() - triggeredAt);
            // Only trigger once for commands sent within the last 3 minutes
            if (triggeredAt <= lastHandled || ageMs > 180_000L) {
                return;
            }
            prefs.edit().putLong("last_remote_play_ts", triggeredAt).apply();

            final String slug = remote.get("slug") != null ? String.valueOf(remote.get("slug")) : "";
            final String name = remote.get("name") != null ? String.valueOf(remote.get("name")) : "";
            final String source = remote.get("source") != null ? String.valueOf(remote.get("source")) : "kkphim";
            final String posterUrl = remote.get("posterUrl") != null ? String.valueOf(remote.get("posterUrl")) : "";
            final String episodeName = remote.get("episodeName") != null ? String.valueOf(remote.get("episodeName")) : "";
            final String linkM3u8 = remote.get("linkM3u8") != null ? String.valueOf(remote.get("linkM3u8")) : "";

            double currentTimeSec = 0.0;
            Object ctObj = remote.get("currentTime");
            if (ctObj instanceof Number) {
                currentTimeSec = ((Number) ctObj).doubleValue();
            }
            final long startPosMs = currentTimeSec > 1.0 ? (long) (currentTimeSec * 1000.0) : 0L;

            if (linkM3u8.isEmpty() && slug.isEmpty()) return;

            new android.os.Handler(android.os.Looper.getMainLooper()).post(new Runnable() {
                @Override
                public void run() {
                    try {
                        String toastLabel = name.isEmpty() ? "phim từ điện thoại" : name;
                        if (!episodeName.isEmpty()) toastLabel += " • " + episodeName;
                        Toast.makeText(appCtx, "Đang mở trên TV: " + toastLabel, Toast.LENGTH_LONG).show();

                        if (!linkM3u8.isEmpty()) {
                            android.content.Intent intent = new android.content.Intent(appCtx, PlayerActivity.class);
                            intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK | android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP);
                            intent.putExtra("animeSlug", slug);
                            intent.putExtra("animeName", name);
                            intent.putExtra("animeThumb", posterUrl);
                            intent.putExtra("source", source);
                            ArrayList<String> embeds = new ArrayList<>();
                            embeds.add(linkM3u8);
                            ArrayList<String> epNames = new ArrayList<>();
                            epNames.add(episodeName.isEmpty() ? "Tập 1" : episodeName);
                            intent.putStringArrayListExtra("episodeEmbeds", embeds);
                            intent.putStringArrayListExtra("episodeNames", epNames);
                            intent.putExtra("episodeIndex", 0);
                            if (startPosMs > 0L) {
                                intent.putExtra("remoteStartPosMs", startPosMs);
                            }
                            appCtx.startActivity(intent);
                        } else {
                            android.content.Intent intent = new android.content.Intent(appCtx, DetailActivity.class);
                            intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK | android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP);
                            intent.putExtra("slug", slug);
                            intent.putExtra("name", name);
                            intent.putExtra("poster", posterUrl);
                            intent.putExtra("source", source);
                            appCtx.startActivity(intent);
                        }
                    } catch (Throwable t) {
                        android.util.Log.e("FirebaseSyncManager", "Remote play launch failed: " + t.getMessage());
                    }
                }
            });
        } catch (Throwable t) {
            android.util.Log.e("FirebaseSyncManager", "handleRemotePlayIfFresh error: " + t.getMessage());
        }
    }

    public static void fetchFromCloud(final Context context, final SyncCallback callback) {
        try {
            FirebaseAuth auth = getAuth();
            if (auth == null || mDb == null) {
                if (callback != null) callback.onSyncComplete();
                return;
            }
            FirebaseUser user = auth.getCurrentUser();
            if (user == null) {
                if (callback != null) callback.onSyncComplete();
                return;
            }

            final Context appCtx = context.getApplicationContext();
            final DocumentReference docRef = mDb.collection("users").document(user.getUid());
            docRef.get(Source.SERVER)
                .addOnCompleteListener(new OnCompleteListener<DocumentSnapshot>() {
                    @Override
                    public void onComplete(Task<DocumentSnapshot> task) {
                        if (task.isSuccessful() && task.getResult() != null) {
                            DocumentSnapshot doc = task.getResult();
                            if (doc.exists()) {
                                applyCloudSnapshotToLocal(appCtx, doc);
                            }
                            if (callback != null) callback.onSyncComplete();
                        } else {
                            // Offline fallback
                            docRef.get().addOnCompleteListener(new OnCompleteListener<DocumentSnapshot>() {
                                @Override
                                public void onComplete(Task<DocumentSnapshot> fbTask) {
                                    if (fbTask.isSuccessful() && fbTask.getResult() != null && fbTask.getResult().exists()) {
                                        applyCloudSnapshotToLocal(appCtx, fbTask.getResult());
                                    }
                                    if (callback != null) callback.onSyncComplete();
                                }
                            });
                        }
                    }
                });
        } catch (Throwable t) {
            t.printStackTrace();
            if (callback != null) {
                callback.onSyncComplete();
            }
        }
    }

    private static List<Map<String, Object>> jsonToListMap(JSONArray array) throws JSONException {
        List<Map<String, Object>> list = new ArrayList<>();
        for (int i = 0; i < array.length(); i++) {
            Map<String, Object> map = new HashMap<>();
            org.json.JSONObject obj = array.getJSONObject(i);
            java.util.Iterator<String> keys = obj.keys();
            while (keys.hasNext()) {
                String key = keys.next();
                Object val = obj.get(key);
                if (val instanceof org.json.JSONObject) {
                    map.put(key, jsonToMap((org.json.JSONObject) val));
                } else if (val instanceof JSONArray) {
                    map.put(key, jsonToListMap((JSONArray) val));
                } else {
                    map.put(key, val);
                }
            }
            list.add(map);
        }
        return list;
    }

    private static Map<String, Object> jsonToMap(org.json.JSONObject obj) throws JSONException {
        Map<String, Object> map = new HashMap<>();
        java.util.Iterator<String> keys = obj.keys();
        while (keys.hasNext()) {
            String key = keys.next();
            Object val = obj.get(key);
            if (val instanceof org.json.JSONObject) {
                map.put(key, jsonToMap((org.json.JSONObject) val));
            } else if (val instanceof JSONArray) {
                map.put(key, jsonToListMap((JSONArray) val));
            } else {
                map.put(key, val);
            }
        }
        return map;
    }

    private static JSONArray listMapToJson(List<Map<String, Object>> list) {
        JSONArray arr = new JSONArray();
        if (list == null) return arr;
        for (Map<String, Object> map : list) {
            try {
                arr.put(mapToJsonObject(map));
            } catch (Exception e) {
                e.printStackTrace();
            }
        }
        return arr;
    }

    private static org.json.JSONObject mapToJsonObject(Map<String, Object> map) throws JSONException {
        org.json.JSONObject obj = new org.json.JSONObject();
        if (map == null) return obj;
        for (Map.Entry<String, Object> entry : map.entrySet()) {
            String key = entry.getKey();
            Object val = entry.getValue();
            if (val instanceof Map) {
                obj.put(key, mapToJsonObject((Map<String, Object>) val));
            } else if (val instanceof List) {
                obj.put(key, listToJsonArray((List<Object>) val));
            } else {
                obj.put(key, val);
            }
        }
        return obj;
    }

    private static JSONArray listToJsonArray(List<Object> list) throws JSONException {
        JSONArray arr = new JSONArray();
        if (list == null) return arr;
        for (Object val : list) {
            if (val instanceof Map) {
                arr.put(mapToJsonObject((Map<String, Object>) val));
            } else if (val instanceof List) {
                arr.put(listToJsonArray((List<Object>) val));
            } else {
                arr.put(val);
            }
        }
        return arr;
    }

    private static void setupFocusScale(final View view) {
        if (view == null) return;
        view.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override
            public void onFocusChange(View v, boolean hasFocus) {
                if (hasFocus) {
                    v.animate().scaleX(1.05f).scaleY(1.05f)
                        .setDuration(220)
                        .setInterpolator(new android.view.animation.DecelerateInterpolator(1.5f))
                        .start();
                    v.setElevation(8);
                } else {
                    v.animate().scaleX(1.0f).scaleY(1.0f)
                        .setDuration(220)
                        .setInterpolator(new android.view.animation.DecelerateInterpolator(1.5f))
                        .start();
                    v.setElevation(2);
                }
            }
        });
    }
}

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
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.SetOptions;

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
            // Hiển thị dialog thông tin tài khoản & Đăng xuất
            AlertDialog.Builder builder = new AlertDialog.Builder(activity, android.R.style.Theme_DeviceDefault_Dialog_Alert);
            builder.setTitle("TÀI KHOẢN")
                   .setMessage("Đã đăng nhập email:\n" + getUserEmail())
                   .setPositiveButton("Đăng Xuất", new DialogInterface.OnClickListener() {
                       @Override
                       public void onClick(DialogInterface dialog, int which) {
                           getAuth().signOut();
                           Toast.makeText(activity, "Đã đăng xuất tài khoản", Toast.LENGTH_SHORT).show();
                           
                           // Xoá trắng dữ liệu Local khi đăng xuất (tuỳ chọn của anh)
                           SharedPreferences prefs = activity.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
                           prefs.edit().putString("watchlist", "[]").putString("history", "[]").apply();
                           
                           if (callback != null) callback.onSyncComplete();
                       }
                   })
                   .setNegativeButton("Đóng", null)
                   .show();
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
        docRef.get().addOnCompleteListener(new OnCompleteListener<DocumentSnapshot>() {
            @Override
            public void onComplete(Task<DocumentSnapshot> task) {
                try {
                    List<Map<String, Object>> cloudWatchlist = new ArrayList<>();
                    List<Map<String, Object>> cloudHistory = new ArrayList<>();

                    if (task.isSuccessful() && task.getResult() != null && task.getResult().exists()) {
                        DocumentSnapshot doc = task.getResult();
                        List<Map<String, Object>> cWatchlist = (List<Map<String, Object>>) doc.get("watchlist");
                        List<Map<String, Object>> cHistory = (List<Map<String, Object>>) doc.get("watchHistory");
                        if (cWatchlist != null) cloudWatchlist.addAll(cWatchlist);
                        if (cHistory != null) cloudHistory.addAll(cHistory);
                    }

                    JSONArray localWatchlist = new JSONArray(localWatchlistJson);
                    JSONArray localHistory = new JSONArray(localHistoryJson);

                    // 1. Merge Watchlist (Yêu thích)
                    for (int i = 0; i < localWatchlist.length(); i++) {
                        JSONObject item = localWatchlist.getJSONObject(i);
                        String slug = item.optString("slug");
                        String source = item.optString("source", "kkphim");
                        if (slug.isEmpty()) continue;

                        boolean isTorrent = item.optBoolean("is_torrent", false)
                                || "tmdb".equalsIgnoreCase(source)
                                || slug.startsWith("tmdb-") || slug.startsWith("tmdb_");

                        boolean exists = false;
                        for (Map<String, Object> map : cloudWatchlist) {
                            String cSlug = (String) map.get("slug");
                            String cSource = (String) map.get("source");
                            if (cSource == null) cSource = "kkphim";
                            if (slug.equals(cSlug) && (source.equals(cSource) || (isTorrent && "tmdb".equals(cSource)))) {
                                exists = true;
                                break;
                            }
                        }

                        if (!exists) {
                            Map<String, Object> map = new HashMap<>();
                            map.put("id", slug);
                            map.put("slug", slug);
                            map.put("name", item.optString("name"));
                            map.put("originName", item.optString("original_name"));
                            map.put("thumbUrl", item.optString("thumb_url"));
                            map.put("posterUrl", item.optString("thumb_url"));
                            map.put("quality", item.optString("quality"));
                            map.put("source", isTorrent ? "tmdb" : source);
                            map.put("isTorrent", isTorrent);
                            if (item.has("imdb_id")) map.put("imdbId", item.optString("imdb_id"));
                            map.put("lang", "Vietsub");
                            map.put("year", 2026);
                            cloudWatchlist.add(map);
                        }
                    }

                    // 2. Merge Watch History (Lịch sử xem)
                    for (int i = 0; i < localHistory.length(); i++) {
                        JSONObject item = localHistory.getJSONObject(i);
                        String slug = item.optString("slug");
                        String source = item.optString("source", "kkphim");
                        if (slug.isEmpty()) continue;

                        boolean isTorrent = item.optBoolean("is_torrent", false)
                                || "tmdb".equalsIgnoreCase(source)
                                || slug.startsWith("tmdb-") || slug.startsWith("tmdb_");

                        int matchIdx = -1;
                        for (int k = 0; k < cloudHistory.size(); k++) {
                            Map<String, Object> map = cloudHistory.get(k);
                            String cSlug = (String) map.get("slug");
                            String cSource = (String) map.get("source");
                            if (cSource == null) cSource = "kkphim";
                            if (slug.equals(cSlug) && (source.equals(cSource) || (isTorrent && "tmdb".equals(cSource)))) {
                                matchIdx = k;
                                break;
                            }
                        }

                        Map<String, Object> historyMap;
                        if (matchIdx >= 0) {
                            historyMap = cloudHistory.remove(matchIdx);
                        } else {
                            historyMap = new HashMap<>();
                            historyMap.put("id", slug);
                            historyMap.put("slug", slug);
                            historyMap.put("name", item.optString("name"));
                            historyMap.put("thumbUrl", item.optString("thumb_url"));
                            historyMap.put("posterUrl", item.optString("thumb_url"));
                            historyMap.put("quality", item.optString("quality"));
                            historyMap.put("source", isTorrent ? "tmdb" : source);
                            historyMap.put("lang", "Vietsub");
                            historyMap.put("serverName", "Vietsub");
                            historyMap.put("year", 2026);
                        }

                        historyMap.put("isTorrent", isTorrent);
                        if (item.has("imdb_id")) historyMap.put("imdbId", item.optString("imdb_id"));
                        if (item.has("season")) historyMap.put("season", item.optInt("season", 0));
                        if (item.has("episode")) historyMap.put("episode", item.optInt("episode", 0));
                        if (item.has("is_tv")) historyMap.put("is_tv", item.optBoolean("is_tv", false));
                        if (item.has("original_name")) historyMap.put("originName", item.optString("original_name"));

                        JSONObject watchedEp = item.optJSONObject("watchedEpisode");
                        if (watchedEp != null) {
                            historyMap.put("lastEpisodeName", watchedEp.optString("name"));
                            historyMap.put("lastEpisodeSlug", watchedEp.optString("slug"));
                            if (watchedEp.has("position")) historyMap.put("position", watchedEp.optLong("position", 0));
                            if (watchedEp.has("duration")) historyMap.put("duration", watchedEp.optLong("duration", 0));
                        } else if (item.has("current_episode")) {
                            historyMap.put("lastEpisodeName", item.optString("current_episode"));
                            historyMap.put("lastEpisodeSlug", "tap-01");
                        }
                        // Đưa mục xem gần nhất lên đầu danh sách
                        cloudHistory.add(0, historyMap);
                    }

                    // Giới hạn lịch sử xem tối đa 50 phim
                    if (cloudHistory.size() > 50) {
                        cloudHistory = cloudHistory.subList(0, 50);
                    }

                    Map<String, Object> data = new HashMap<>();
                    data.put("watchlist", cloudWatchlist);
                    data.put("watchHistory", cloudHistory);
                    if (!rdApiKey.isEmpty()) {
                        data.put("rdApiKey", rdApiKey);
                    }
                    data.put("updatedAt", new java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", java.util.Locale.US)
                            .format(new java.util.Date()));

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

            mDb.collection("users").document(user.getUid())
                .get()
                .addOnCompleteListener(new OnCompleteListener<DocumentSnapshot>() {
                    @Override
                    public void onComplete(Task<DocumentSnapshot> task) {
                        if (task.isSuccessful() && task.getResult() != null) {
                            DocumentSnapshot doc = task.getResult();
                            if (doc.exists()) {
                                SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
                                SharedPreferences.Editor editor = prefs.edit();

                                List<Map<String, Object>> watchlistCloud = (List<Map<String, Object>>) doc.get("watchlist");
                                List<Map<String, Object>> historyCloud = (List<Map<String, Object>>) doc.get("watchHistory");

                                // 0. Sync Real-Debrid API Key nếu local chưa có
                                String cloudRdKey = (String) doc.get("rdApiKey");
                                if (cloudRdKey != null && !cloudRdKey.isEmpty() && prefs.getString("rd_api_key", "").isEmpty()) {
                                    editor.putString("rd_api_key", cloudRdKey);
                                }

                                // 1. Merge Cloud Watchlist với Local Watchlist
                                try {
                                    String currentLocalWJson = prefs.getString("watchlist", "[]");
                                    JSONArray currentLocalW = new JSONArray(currentLocalWJson);
                                    JSONArray newWatchlist = new JSONArray();

                                    // Cho toàn bộ Cloud Watchlist vào
                                    if (watchlistCloud != null) {
                                        for (Map<String, Object> map : watchlistCloud) {
                                            JSONObject item = new JSONObject();
                                            String slug = (String) map.get("slug");
                                            item.put("slug", slug);
                                            item.put("name", map.get("name"));
                                            item.put("original_name", map.get("originName"));

                                            String thumb = (String) map.get("posterUrl");
                                            if (thumb == null || thumb.isEmpty()) thumb = (String) map.get("thumbUrl");
                                            item.put("thumb_url", thumb);
                                            item.put("poster_url", thumb);

                                            item.put("quality", map.get("quality"));
                                            String src = map.get("source") != null ? (String) map.get("source") : "kkphim";
                                            item.put("source", src);
                                            item.put("current_episode", "");

                                            String thumbLower = thumb != null ? thumb.toLowerCase() : "";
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
                                                    || (slug != null && (slug.startsWith("tmdb-") || slug.startsWith("tmdb_") || slug.matches("^tt\\d+$") || slug.matches("^\\d+$")));
                                            if (isTorrent) {
                                                item.put("is_torrent", true);
                                                item.put("source", "tmdb");
                                                if (map.containsKey("imdbId")) item.put("imdb_id", map.get("imdbId"));
                                            }

                                            newWatchlist.put(item);
                                        }
                                    }

                                    // Thêm những phim ở Local chưa có trên Cloud
                                    for (int i = 0; i < currentLocalW.length(); i++) {
                                        JSONObject lItem = currentLocalW.getJSONObject(i);
                                        String lSlug = lItem.optString("slug");
                                        String lSource = lItem.optString("source", "kkphim");
                                        boolean exists = false;
                                        for (int j = 0; j < newWatchlist.length(); j++) {
                                            JSONObject nItem = newWatchlist.getJSONObject(j);
                                            if (lSlug.equals(nItem.optString("slug")) && lSource.equals(nItem.optString("source", "kkphim"))) {
                                                exists = true;
                                                break;
                                            }
                                        }
                                        if (!exists) {
                                            newWatchlist.put(lItem);
                                        }
                                    }
                                    editor.putString("watchlist", newWatchlist.toString());
                                } catch (Exception e) {
                                    e.printStackTrace();
                                }

                                // 2. Merge Cloud History với Local History
                                try {
                                    String currentLocalHJson = prefs.getString("history", "[]");
                                    JSONArray currentLocalH = new JSONArray(currentLocalHJson);
                                    JSONArray newHistory = new JSONArray();

                                    if (historyCloud != null) {
                                        for (Map<String, Object> map : historyCloud) {
                                            JSONObject item = new JSONObject();
                                            String slug = (String) map.get("slug");
                                            item.put("slug", slug);
                                            item.put("name", map.get("name"));
                                            if (map.containsKey("originName")) item.put("original_name", map.get("originName"));

                                            String thumb = (String) map.get("posterUrl");
                                            if (thumb == null || thumb.isEmpty()) thumb = (String) map.get("thumbUrl");
                                            item.put("thumb_url", thumb);
                                            item.put("poster_url", thumb);

                                            item.put("quality", map.get("quality"));
                                            String src = map.get("source") != null ? (String) map.get("source") : "kkphim";
                                            item.put("source", src);
                                            item.put("current_episode", map.get("lastEpisodeName"));

                                            String thumbLower = thumb != null ? thumb.toLowerCase() : "";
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
                                                    || (slug != null && (slug.startsWith("tmdb-") || slug.startsWith("tmdb_") || slug.matches("^tt\\d+$") || slug.matches("^\\d+$")));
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

                                    // Thêm những phim local xem gần đây nếu chưa có
                                    for (int i = 0; i < currentLocalH.length(); i++) {
                                        JSONObject lItem = currentLocalH.getJSONObject(i);
                                        String lSlug = lItem.optString("slug");
                                        String lSource = lItem.optString("source", "kkphim");
                                        boolean exists = false;
                                        for (int j = 0; j < newHistory.length(); j++) {
                                            JSONObject nItem = newHistory.getJSONObject(j);
                                            if (lSlug.equals(nItem.optString("slug")) && lSource.equals(nItem.optString("source", "kkphim"))) {
                                                exists = true;
                                                break;
                                            }
                                        }
                                        if (!exists && newHistory.length() < 50) {
                                            newHistory.put(lItem);
                                        }
                                    }
                                    editor.putString("history", newHistory.toString());
                                } catch (Exception e) {
                                    e.printStackTrace();
                                }

                                editor.apply();

                                if (callback != null) {
                                    callback.onSyncComplete();
                                }
                            } else {
                                if (callback != null) {
                                    callback.onSyncComplete();
                                }
                            }
                        } else {
                            if (callback != null) {
                                callback.onSyncComplete();
                            }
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

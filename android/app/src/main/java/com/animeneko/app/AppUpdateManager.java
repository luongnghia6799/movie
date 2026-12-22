package com.animeneko.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.ProgressDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;

import androidx.core.content.FileProvider;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * Checks GitHub Releases (luongnghia6799/movie) using commit SHA & tag version,
 * and downloads + installs the latest release APK directly on Android TV / Mobile.
 */
public class AppUpdateManager {
    private static final String REPO = "luongnghia6799/movie";
    private static final String LATEST_RELEASE_API = "https://api.github.com/repos/" + REPO + "/releases/latest";
    private static final Handler mainHandler = new Handler(Looper.getMainLooper());

    public static String getLocalVersionLabel() {
        String sha = BuildConfig.GIT_COMMIT_SHA != null ? BuildConfig.GIT_COMMIT_SHA.trim() : "";
        if (!sha.isEmpty()) {
            return "v" + BuildConfig.VERSION_NAME + " (" + sha + ")";
        }
        return "v" + BuildConfig.VERSION_NAME;
    }

    public static void checkForUpdates(final Activity activity, final boolean userInitiated) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;

        if (userInitiated) {
            Toast.makeText(activity, "Đang kiểm tra bản cập nhật...", Toast.LENGTH_SHORT).show();
        }

        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    String releaseJson = httpGet(LATEST_RELEASE_API);
                    if (releaseJson == null || releaseJson.isEmpty()) {
                        notifyUpToDateOrError(activity, userInitiated, "Không thể kết nối GitHub Releases.");
                        return;
                    }

                    JSONObject rel = new JSONObject(releaseJson);
                    final String tagName = rel.optString("tag_name", "").trim();
                    final String releaseTitle = rel.optString("name", tagName).trim();
                    final String releaseNotes = rel.optString("body", "").trim();

                    // Find APK asset download URL
                    String apkUrl = "";
                    String assetSha256 = "";
                    JSONArray assets = rel.optJSONArray("assets");
                    if (assets != null) {
                        for (int i = 0; i < assets.length(); i++) {
                            JSONObject a = assets.optJSONObject(i);
                            if (a == null) continue;
                            String name = a.optString("name", "").toLowerCase();
                            if (name.endsWith(".apk")) {
                                apkUrl = a.optString("browser_download_url", "");
                                assetSha256 = a.optString("digest", "");
                                break;
                            }
                        }
                    }

                    if (apkUrl.isEmpty()) {
                        notifyUpToDateOrError(activity, userInitiated, "Chưa có file APK trên bản phát hành mới nhất.");
                        return;
                    }

                    // Resolve the exact commit SHA of the release tag via GitHub Git Ref API
                    String remoteSha = resolveTagCommitSha(tagName);
                    if (remoteSha.isEmpty()) {
                        String targetCommitish = rel.optString("target_commitish", "").trim();
                        if (targetCommitish.matches("^[0-9a-fA-F]{7,40}$")) {
                            remoteSha = targetCommitish;
                        }
                    }

                    final String shortRemoteSha = remoteSha.length() > 7 ? remoteSha.substring(0, 7) : remoteSha;
                    final String localSha = BuildConfig.GIT_COMMIT_SHA != null ? BuildConfig.GIT_COMMIT_SHA.trim() : "";
                    final String localTag = "v" + BuildConfig.VERSION_NAME;

                    boolean isNewer = false;
                    int versionCmp = compareVersions(tagName, localTag);
                    if (versionCmp > 0) {
                        isNewer = true;
                    } else if (versionCmp == 0 && !localSha.isEmpty() && !shortRemoteSha.isEmpty()) {
                        // Same version tag, check if commit SHA changed (re-published build)
                        if (!remoteSha.toLowerCase().startsWith(localSha.toLowerCase())
                                && !localSha.toLowerCase().startsWith(shortRemoteSha.toLowerCase())) {
                            isNewer = true;
                        }
                    }

                    final String finalApkUrl = apkUrl;
                    final String finalShaDisplay = shortRemoteSha.isEmpty() ? assetSha256 : shortRemoteSha;

                    if (isNewer) {
                        mainHandler.post(new Runnable() {
                            @Override
                            public void run() {
                                if (!activity.isFinishing() && !activity.isDestroyed()) {
                                    showUpdateDialog(activity, releaseTitle, tagName, finalShaDisplay, releaseNotes, finalApkUrl);
                                }
                            }
                        });
                    } else {
                        notifyUpToDateOrError(activity, userInitiated,
                                "Bạn đang dùng bản mới nhất " + getLocalVersionLabel());
                    }
                } catch (Exception e) {
                    e.printStackTrace();
                    notifyUpToDateOrError(activity, userInitiated, "Lỗi kiểm tra cập nhật: " + e.getMessage());
                }
            }
        }).start();
    }

    private static String resolveTagCommitSha(String tagName) {
        if (tagName == null || tagName.isEmpty()) return "";
        try {
            String refUrl = "https://api.github.com/repos/" + REPO + "/git/ref/tags/" + Uri.encode(tagName);
            String refJson = httpGet(refUrl);
            if (refJson == null || refJson.isEmpty()) return "";
            JSONObject refObj = new JSONObject(refJson);
            JSONObject obj = refObj.optJSONObject("object");
            if (obj == null) return "";
            String type = obj.optString("type", "");
            String sha = obj.optString("sha", "");
            if ("tag".equals(type) && !sha.isEmpty()) {
                // Annotated tag -> dereference to commit SHA
                String tagJson = httpGet("https://api.github.com/repos/" + REPO + "/git/tags/" + sha);
                if (tagJson != null && !tagJson.isEmpty()) {
                    JSONObject tagObj = new JSONObject(tagJson);
                    JSONObject commitObj = tagObj.optJSONObject("object");
                    if (commitObj != null) {
                        return commitObj.optString("sha", sha);
                    }
                }
            }
            return sha;
        } catch (Exception e) {
            return "";
        }
    }

    private static int compareVersions(String remoteTag, String localTag) {
        String r = remoteTag != null ? remoteTag.replaceAll("^[^0-9]+", "") : "";
        String l = localTag != null ? localTag.replaceAll("^[^0-9]+", "") : "";
        String[] rp = r.split("\\.");
        String[] lp = l.split("\\.");
        int max = Math.max(rp.length, lp.length);
        for (int i = 0; i < max; i++) {
            int rv = 0;
            int lv = 0;
            try {
                if (i < rp.length) rv = Integer.parseInt(rp[i].replaceAll("[^0-9].*", ""));
            } catch (Exception ignored) {}
            try {
                if (i < lp.length) lv = Integer.parseInt(lp[i].replaceAll("[^0-9].*", ""));
            } catch (Exception ignored) {}
            if (rv != lv) return Integer.compare(rv, lv);
        }
        return 0;
    }

    private static void notifyUpToDateOrError(final Activity activity, final boolean userInitiated, final String msg) {
        if (!userInitiated) return;
        mainHandler.post(new Runnable() {
            @Override
            public void run() {
                if (!activity.isFinishing() && !activity.isDestroyed()) {
                    Toast.makeText(activity, msg, Toast.LENGTH_LONG).show();
                }
            }
        });
    }

    private static void showUpdateDialog(final Activity activity, String title, String tag, String sha,
                                         String notes, final String apkUrl) {
        StringBuilder sb = new StringBuilder();
        sb.append("Phiên bản mới: ").append(tag);
        if (sha != null && !sha.isEmpty()) {
            sb.append(" (SHA: ").append(sha).append(")");
        }
        sb.append("\nPhiên bản hiện tại: ").append(getLocalVersionLabel());
        if (notes != null && !notes.isEmpty()) {
            String cleanNotes = notes.replace("##", "").replace("**", "").trim();
            if (cleanNotes.length() > 420) cleanNotes = cleanNotes.substring(0, 420) + "...";
            sb.append("\n\n").append(cleanNotes);
        }

        new AlertDialog.Builder(activity, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("CẬP NHẬT MỚI • " + title)
                .setMessage(sb.toString())
                .setPositiveButton("Tải & Cài đặt", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        downloadAndInstallApk(activity, apkUrl);
                    }
                })
                .setNegativeButton("Để sau", null)
                .show();
    }

    private static void downloadAndInstallApk(final Activity activity, final String apkUrl) {
        final ProgressDialog progress = new ProgressDialog(activity, android.R.style.Theme_DeviceDefault_Dialog_Alert);
        progress.setTitle("Đang tải bản cập nhật");
        progress.setMessage("Vui lòng chờ trong giây lát...");
        progress.setIndeterminate(false);
        progress.setMax(100);
        progress.setProgressStyle(ProgressDialog.STYLE_HORIZONTAL);
        progress.setCancelable(false);
        progress.show();

        new Thread(new Runnable() {
            @Override
            public void run() {
                HttpURLConnection conn = null;
                try {
                    URL url = new URL(apkUrl);
                    conn = (HttpURLConnection) url.openConnection();
                    conn.setConnectTimeout(15000);
                    conn.setReadTimeout(30000);
                    conn.setInstanceFollowRedirects(true);
                    conn.setRequestProperty("User-Agent", "LyangMovie-AndroidTV");
                    conn.connect();

                    int total = conn.getContentLength();
                    File dir = activity.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS);
                    if (dir == null) dir = activity.getCacheDir();
                    if (!dir.exists()) dir.mkdirs();
                    final File apkFile = new File(dir, "lyangmovie-update.apk");

                    InputStream in = conn.getInputStream();
                    FileOutputStream out = new FileOutputStream(apkFile);
                    byte[] buf = new byte[16384];
                    long downloaded = 0;
                    int len;
                    int lastPct = -1;
                    while ((len = in.read(buf)) != -1) {
                        out.write(buf, 0, len);
                        downloaded += len;
                        if (total > 0) {
                            final int pct = (int) ((downloaded * 100L) / total);
                            if (pct != lastPct) {
                                lastPct = pct;
                                mainHandler.post(new Runnable() {
                                    @Override
                                    public void run() {
                                        progress.setProgress(pct);
                                    }
                                });
                            }
                        }
                    }
                    out.flush();
                    out.close();
                    in.close();

                    mainHandler.post(new Runnable() {
                        @Override
                        public void run() {
                            try { progress.dismiss(); } catch (Exception ignored) {}
                            installApk(activity, apkFile);
                        }
                    });
                } catch (final Exception e) {
                    e.printStackTrace();
                    mainHandler.post(new Runnable() {
                        @Override
                        public void run() {
                            try { progress.dismiss(); } catch (Exception ignored) {}
                            Toast.makeText(activity, "Tải bản cập nhật thất bại: " + e.getMessage(), Toast.LENGTH_LONG).show();
                        }
                    });
                } finally {
                    if (conn != null) conn.disconnect();
                }
            }
        }).start();
    }

    private static void installApk(Activity activity, File apkFile) {
        try {
            Uri apkUri;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                apkUri = FileProvider.getUriForFile(activity, activity.getPackageName() + ".fileprovider", apkFile);
            } else {
                apkUri = Uri.fromFile(apkFile);
            }
            Intent intent = new Intent(Intent.ACTION_VIEW);
            intent.setDataAndType(apkUri, "application/vnd.android.package-archive");
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            activity.startActivity(intent);
        } catch (Exception e) {
            e.printStackTrace();
            Toast.makeText(activity, "Không thể mở trình cài đặt APK: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private static String httpGet(String urlStr) throws Exception {
        HttpURLConnection conn = null;
        try {
            URL url = new URL(urlStr);
            conn = (HttpURLConnection) url.openConnection();
            conn.setConnectTimeout(10000);
            conn.setReadTimeout(12000);
            conn.setRequestProperty("Accept", "application/vnd.github+json");
            conn.setRequestProperty("User-Agent", "LyangMovie-AndroidTV");
            int code = conn.getResponseCode();
            if (code < 200 || code >= 300) return null;
            BufferedReader reader = new BufferedReader(new InputStreamReader(conn.getInputStream()));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line);
            }
            reader.close();
            return sb.toString();
        } finally {
            if (conn != null) conn.disconnect();
        }
    }
}

package com.animeneko.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ProgressBar;
import android.widget.TextView;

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
 * 100% Custom Luxury Cinema GitHub Release Updater (zero Android TV OS Toast / AlertDialog / ProgressDialog).
 * Compares both release tag version and exact commit SHA against BuildConfig.GIT_COMMIT_SHA.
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

    private static class LuxuryUpdateDialog {
        final AlertDialog dialog;
        final TextView eyebrow;
        final TextView title;
        final TextView meta;
        final TextView message;
        final View progressGroup;
        final ProgressBar progressBar;
        final TextView percent;
        final TextView btnPrimary;
        final TextView btnSecondary;

        LuxuryUpdateDialog(Activity activity) {
            View v = LayoutInflater.from(activity).inflate(R.layout.dialog_update_luxury, null);
            eyebrow = v.findViewById(R.id.txtUpdateEyebrow);
            title = v.findViewById(R.id.txtUpdateTitle);
            meta = v.findViewById(R.id.txtUpdateMeta);
            message = v.findViewById(R.id.txtUpdateMessage);
            progressGroup = v.findViewById(R.id.updateProgressGroup);
            progressBar = v.findViewById(R.id.updateProgressBar);
            percent = v.findViewById(R.id.txtUpdatePercent);
            btnPrimary = v.findViewById(R.id.btnUpdatePrimary);
            btnSecondary = v.findViewById(R.id.btnUpdateSecondary);

            dialog = new AlertDialog.Builder(activity)
                    .setView(v)
                    .setCancelable(true)
                    .create();
            if (dialog.getWindow() != null) {
                dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            }

            if (btnPrimary != null) {
                btnPrimary.setOnFocusChangeListener(new View.OnFocusChangeListener() {
                    @Override
                    public void onFocusChange(View view, boolean hasFocus) {
                        view.animate().scaleX(hasFocus ? 1.04f : 1.0f).scaleY(hasFocus ? 1.04f : 1.0f).setDuration(150).start();
                    }
                });
            }
            if (btnSecondary != null) {
                btnSecondary.setOnFocusChangeListener(new View.OnFocusChangeListener() {
                    @Override
                    public void onFocusChange(View view, boolean hasFocus) {
                        view.animate().scaleX(hasFocus ? 1.04f : 1.0f).scaleY(hasFocus ? 1.04f : 1.0f).setDuration(150).start();
                        btnSecondary.setTextColor(hasFocus ? 0xff0e0c09 : 0xfff4efe6);
                    }
                });
                btnSecondary.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View view) {
                        dialog.dismiss();
                    }
                });
            }
        }
    }

    public static void checkForUpdates(final Activity activity, final boolean userInitiated) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;

        final LuxuryUpdateDialog checkingUi = userInitiated ? new LuxuryUpdateDialog(activity) : null;
        if (checkingUi != null) {
            checkingUi.eyebrow.setText("KIỂM TRA PHIÊN BẢN");
            checkingUi.title.setText("Đang kiểm tra cập nhật");
            checkingUi.meta.setVisibility(View.VISIBLE);
            checkingUi.meta.setText("Hiện tại: " + getLocalVersionLabel());
            checkingUi.message.setText("Đang đối chiếu mã SHA & bản phát hành mới nhất từ GitHub...");
            checkingUi.progressGroup.setVisibility(View.VISIBLE);
            checkingUi.progressBar.setIndeterminate(true);
            checkingUi.percent.setText("Đang kết nối...");
            checkingUi.btnPrimary.setVisibility(View.GONE);
            checkingUi.btnSecondary.setText("Đóng");
            checkingUi.dialog.show();
            checkingUi.btnSecondary.requestFocus();
        }

        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    String releaseJson = httpGet(LATEST_RELEASE_API);
                    if (releaseJson == null || releaseJson.isEmpty()) {
                        showStatusOnUi(activity, checkingUi, userInitiated,
                                "KHÔNG THỂ KẾT NỐI",
                                "Lỗi kiểm tra cập nhật",
                                "Không thể kết nối tới GitHub Releases. Vui lòng thử lại sau.");
                        return;
                    }

                    JSONObject rel = new JSONObject(releaseJson);
                    final String tagName = rel.optString("tag_name", "").trim();
                    final String releaseTitle = rel.optString("name", tagName).trim();
                    final String releaseNotes = rel.optString("body", "").trim();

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
                        showStatusOnUi(activity, checkingUi, userInitiated,
                                "CHƯA CÓ BẢN CÀI ĐẶT",
                                "Chưa có file APK",
                                "Bản phát hành mới nhất chưa đính kèm file APK.");
                        return;
                    }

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
                                    showUpdateAvailableDialog(activity, checkingUi, releaseTitle, tagName, finalShaDisplay, releaseNotes, finalApkUrl);
                                }
                            }
                        });
                    } else {
                        showStatusOnUi(activity, checkingUi, userInitiated,
                                "ĐÃ CẬP NHẬT MỚI NHẤT",
                                "Bạn đang dùng bản mới nhất",
                                "Phiên bản " + getLocalVersionLabel() + " đã khớp với bản phát hành mới nhất trên GitHub.");
                    }
                } catch (final Exception e) {
                    e.printStackTrace();
                    showStatusOnUi(activity, checkingUi, userInitiated,
                            "LỖI KIỂM TRA",
                            "Không thể kiểm tra cập nhật",
                            "Chi tiết: " + e.getMessage());
                }
            }
        }).start();
    }

    private static void showStatusOnUi(final Activity activity, final LuxuryUpdateDialog existingUi,
                                       final boolean userInitiated, final String eyebrowText,
                                       final String titleText, final String bodyText) {
        if (!userInitiated) return;
        mainHandler.post(new Runnable() {
            @Override
            public void run() {
                if (activity.isFinishing() || activity.isDestroyed()) return;
                LuxuryUpdateDialog ui = existingUi != null ? existingUi : new LuxuryUpdateDialog(activity);
                ui.eyebrow.setText(eyebrowText);
                ui.title.setText(titleText);
                ui.meta.setVisibility(View.VISIBLE);
                ui.meta.setText("Phiên bản: " + getLocalVersionLabel());
                ui.message.setText(bodyText);
                ui.progressGroup.setVisibility(View.GONE);
                ui.btnPrimary.setVisibility(View.GONE);
                ui.btnSecondary.setText("Đóng");
                if (!ui.dialog.isShowing()) {
                    ui.dialog.show();
                }
                ui.btnSecondary.requestFocus();
            }
        });
    }

    private static void showUpdateAvailableDialog(final Activity activity, final LuxuryUpdateDialog existingUi,
                                                  String title, String tag, String sha,
                                                  String notes, final String apkUrl) {
        final LuxuryUpdateDialog ui = existingUi != null ? existingUi : new LuxuryUpdateDialog(activity);
        ui.eyebrow.setText("CẬP NHẬT MỚI KHẢ DỤNG");
        ui.title.setText(title);
        String metaText = "Bản mới: " + tag + (sha != null && !sha.isEmpty() ? " (" + sha + ")" : "")
                + "  •  Hiện tại: " + getLocalVersionLabel();
        ui.meta.setVisibility(View.VISIBLE);
        ui.meta.setText(metaText);

        String cleanNotes = notes != null ? notes.replace("##", "").replace("**", "").trim() : "";
        if (cleanNotes.length() > 380) cleanNotes = cleanNotes.substring(0, 380) + "...";
        ui.message.setText(cleanNotes.isEmpty() ? "Đã có phiên bản mới với nhiều cải tiến hiệu năng và giao diện." : cleanNotes);

        ui.progressGroup.setVisibility(View.GONE);
        ui.btnPrimary.setVisibility(View.VISIBLE);
        ui.btnPrimary.setText("Tải & Cài đặt");
        ui.btnSecondary.setText("Để sau");
        ui.btnPrimary.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                downloadAndInstallApk(activity, ui, apkUrl);
            }
        });

        if (!ui.dialog.isShowing()) {
            ui.dialog.show();
        }
        ui.btnPrimary.requestFocus();
    }

    private static void downloadAndInstallApk(final Activity activity, final LuxuryUpdateDialog ui, final String apkUrl) {
        ui.dialog.setCancelable(false);
        ui.eyebrow.setText("ĐANG TẢI BẢN CẬP NHẬT");
        ui.title.setText("Đang tải gói cài đặt APK");
        ui.message.setText("Vui lòng giữ ứng dụng mở trong lúc tải về...");
        ui.progressGroup.setVisibility(View.VISIBLE);
        ui.progressBar.setIndeterminate(false);
        ui.progressBar.setProgress(0);
        ui.percent.setText("0%");
        ui.btnPrimary.setVisibility(View.GONE);
        ui.btnSecondary.setVisibility(View.GONE);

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

                    final int total = conn.getContentLength();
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
                            final float mbDone = downloaded / (1024f * 1024f);
                            final float mbTotal = total / (1024f * 1024f);
                            if (pct != lastPct) {
                                lastPct = pct;
                                mainHandler.post(new Runnable() {
                                    @Override
                                    public void run() {
                                        ui.progressBar.setProgress(pct);
                                        ui.percent.setText(String.format(java.util.Locale.US, "%.1f / %.1f MB  •  %d%%", mbDone, mbTotal, pct));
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
                            try { ui.dialog.dismiss(); } catch (Exception ignored) {}
                            installApk(activity, apkFile);
                        }
                    });
                } catch (final Exception e) {
                    e.printStackTrace();
                    mainHandler.post(new Runnable() {
                        @Override
                        public void run() {
                            ui.dialog.setCancelable(true);
                            ui.btnSecondary.setVisibility(View.VISIBLE);
                            showStatusOnUi(activity, ui, true,
                                    "TẢI THẤT BẠI",
                                    "Không thể tải bản cập nhật",
                                    "Lỗi: " + e.getMessage());
                        }
                    });
                } finally {
                    if (conn != null) conn.disconnect();
                }
            }
        }).start();
    }

    private static void installApk(final Activity activity, File apkFile) {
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
            showStatusOnUi(activity, null, true,
                    "LỖI CÀI ĐẶT",
                    "Không thể mở trình cài đặt",
                    "Vui lòng cấp quyền cài đặt ứng dụng không rõ nguồn gốc cho LyangMovie.\nChi tiết: " + e.getMessage());
        }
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

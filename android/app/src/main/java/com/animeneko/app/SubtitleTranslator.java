package com.animeneko.app;

import android.content.Context;
import android.net.Uri;
import android.util.Log;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.GZIPInputStream;

public class SubtitleTranslator {
    private static final String TAG = "SubtitleTranslator";

    public static class SubtitleItem {
        public String id;
        public String url;
        public String lang;
        public String fileName;
        public int score;

        public SubtitleItem(String id, String url, String lang, String fileName) {
            this.id = id;
            this.url = url;
            this.lang = lang;
            this.fileName = fileName;
        }
    }

    public static class SubtitleResult {
        public Uri viTranslatedUri;
        public Uri directViUri;
        public Uri enOriginalUri;
        public String matchedRelease;
        public int totalCuesCount;
    }

    public interface SubtitleCallback {
        void onProgress(String message);
        void onSuccess(SubtitleResult result);
        void onError(Exception e);
    }

    private static class SubtitleCue {
        String startTime;
        String endTime;
        String originalText;
        String translatedText;

        SubtitleCue(String startTime, String endTime, String originalText) {
            this.startTime = startTime;
            this.endTime = endTime;
            this.originalText = originalText;
        }
    }

    /**
     * Tải và dịch phụ đề cho phim hoặc tập phim Torrent
     */
    public static void prepareSubtitles(final Context context,
                                        final String movieTitle,
                                        final String imdbId,
                                        final int season,
                                        final int episode,
                                        final boolean isTV,
                                        final String releaseTitle,
                                        final SubtitleCallback callback) {
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    if (imdbId == null || !imdbId.startsWith("tt")) {
                        throw new Exception("IMDb ID không hợp lệ: " + imdbId);
                    }

                    postProgress(callback, "Đang tìm phụ đề khớp với bản phát hành...");

                    // 1. Kiểm tra cache đã dịch trước đó hay chưa (v2: Nhất quán danh xưng cổ trang / hoàng gia)
                    String cacheKey = imdbId + (isTV ? ("_s" + season + "e" + episode) : "") + "_" + (releaseTitle != null ? Integer.toHexString(releaseTitle.hashCode()) : "std") + "_ai35_v2";
                    File cachedViFile = new File(context.getCacheDir(), "sub_vi_" + cacheKey + ".vtt");
                    File cachedEnFile = new File(context.getCacheDir(), "sub_en_" + cacheKey + ".vtt");

                    if (cachedViFile.exists() && cachedViFile.length() > 200) {
                        Log.d(TAG, "Loaded translated subtitle from disk cache: " + cachedViFile.getAbsolutePath());
                        final SubtitleResult cachedResult = new SubtitleResult();
                        cachedResult.viTranslatedUri = Uri.fromFile(cachedViFile);
                        if (cachedEnFile.exists()) {
                            cachedResult.enOriginalUri = Uri.fromFile(cachedEnFile);
                        }
                        cachedResult.matchedRelease = releaseTitle;
                        cachedResult.totalCuesCount = 1000;
                        postSuccess(callback, cachedResult);
                        return;
                    }

                    // 2. Fetch danh sách Subtitles với nhiều endpoint fallback
                    List<String> endpointCandidates = new ArrayList<>();
                    if (isTV && season > 0 && episode > 0) {
                        endpointCandidates.add("https://opensubtitles-v3.strem.io/subtitles/series/" + imdbId + ":" + season + ":" + episode + ".json");
                        endpointCandidates.add("https://opensubtitles.strem.io/stremio/v1/subtitles/series/" + imdbId + ":" + season + ":" + episode + ".json");
                        endpointCandidates.add("https://opensubtitles-v3.strem.fun/subtitles/series/" + imdbId + ":" + season + ":" + episode + ".json");
                    } else {
                        endpointCandidates.add("https://opensubtitles-v3.strem.io/subtitles/movie/" + imdbId + ".json");
                        endpointCandidates.add("https://opensubtitles.strem.io/stremio/v1/subtitles/movie/" + imdbId + ".json");
                        endpointCandidates.add("https://opensubtitles-v3.strem.fun/subtitles/movie/" + imdbId + ".json");
                    }

                    JSONArray subsArray = null;
                    for (String candidateUrl : endpointCandidates) {
                        String jsonStr = fetchHttpContent(candidateUrl);
                        if (jsonStr != null && !jsonStr.trim().isEmpty()) {
                            try {
                                JSONObject root = new JSONObject(jsonStr);
                                JSONArray arr = root.optJSONArray("subtitles");
                                if (arr != null && arr.length() > 0) {
                                    subsArray = arr;
                                    Log.d(TAG, "Successfully fetched " + arr.length() + " subtitles from: " + candidateUrl);
                                    break;
                                }
                            } catch (Exception ignored) {}
                        }
                    }

                    if (subsArray == null || subsArray.length() == 0) {
                        throw new Exception("Không tìm thấy phụ đề cho phim này trên server");
                    }

                    List<SubtitleItem> engList = new ArrayList<>();
                    List<SubtitleItem> viList = new ArrayList<>();

                    for (int i = 0; i < subsArray.length(); i++) {
                        JSONObject s = subsArray.getJSONObject(i);
                        String lang = s.optString("lang", "").toLowerCase();
                        String subUrl = s.optString("url", "");
                        String id = s.optString("id", "");
                        String fName = s.optString("SubFileName", "");
                        if (fName.isEmpty()) fName = id;

                        if (subUrl.isEmpty()) continue;

                        SubtitleItem item = new SubtitleItem(id, subUrl, lang, fName);
                        item.score = calculateMatchScore(fName, releaseTitle);

                        if (lang.equals("eng") || lang.equals("en")) {
                            engList.add(item);
                        } else if (lang.equals("vie") || lang.equals("vi")) {
                            viList.add(item);
                        }
                    }

                    // Sắp xếp theo điểm khớp releaseTitle cao nhất
                    Comparator<SubtitleItem> scoreComp = new Comparator<SubtitleItem>() {
                        @Override
                        public int compare(SubtitleItem o1, SubtitleItem o2) {
                            return Integer.compare(o2.score, o1.score);
                        }
                    };
                    Collections.sort(engList, scoreComp);
                    Collections.sort(viList, scoreComp);

                    if (engList.isEmpty() && viList.isEmpty()) {
                        throw new Exception("Không tìm thấy phụ đề tiếng Anh hoặc tiếng Việt phù hợp");
                    }

                    final SubtitleResult finalResult = new SubtitleResult();

                    // Nếu có sẵn bản tiếng Việt từ cộng đồng
                    if (!viList.isEmpty()) {
                        SubtitleItem bestVi = viList.get(0);
                        String viRaw = fetchHttpContent(bestVi.url);
                        if (viRaw != null && !viRaw.trim().isEmpty()) {
                            File directViFile = new File(context.getCacheDir(), "sub_direct_vi_" + cacheKey + ".vtt");
                            saveAsVtt(viRaw, directViFile);
                            finalResult.directViUri = Uri.fromFile(directViFile);
                        }
                    }

                    // Ưu tiên tải bản Tiếng Anh để tự động dịch khớp 100%
                    if (!engList.isEmpty()) {
                        SubtitleItem bestEng = engList.get(0);
                        finalResult.matchedRelease = bestEng.fileName;
                        postProgress(callback, "Đang tải phụ đề gốc (" + bestEng.fileName + ")...");

                        String engRaw = fetchHttpContent(bestEng.url);
                        if (engRaw == null || engRaw.trim().isEmpty()) {
                            throw new Exception("Lỗi khi tải nội dung phụ đề tiếng Anh");
                        }

                        // Lưu bản tiếng Anh gốc vào cache
                        saveAsVtt(engRaw, cachedEnFile);
                        finalResult.enOriginalUri = Uri.fromFile(cachedEnFile);

                        // Phân tích các câu thoại
                        List<SubtitleCue> cues = parseSubtitleCues(engRaw);
                        finalResult.totalCuesCount = cues.size();

                        if (!cues.isEmpty()) {
                            translateAllCues(context, movieTitle, cues, callback);

                            // Lưu bản tiếng Việt dịch hoàn chỉnh vào file VTT
                            saveCuesToVtt(cues, cachedViFile);
                            finalResult.viTranslatedUri = Uri.fromFile(cachedViFile);
                        }
                    }

                    postSuccess(callback, finalResult);

                } catch (final Exception e) {
                    Log.e(TAG, "Error in prepareSubtitles", e);
                    postError(callback, e);
                }
            }
        }).start();
    }

    public static void prepareSubtitles(final Context context,
                                        final String imdbId,
                                        final int season,
                                        final int episode,
                                        final boolean isTV,
                                        final String releaseTitle,
                                        final SubtitleCallback callback) {
        prepareSubtitles(context, "", imdbId, season, episode, isTV, releaseTitle, callback);
    }

    /**
     * Chấm điểm độ khớp giữa tên file Subtitle và tên bản Torrent
     */
    private static int calculateMatchScore(String subFileName, String releaseTitle) {
        if (subFileName == null || releaseTitle == null) return 0;
        int score = 0;
        String sUpper = subFileName.toUpperCase();
        String rUpper = releaseTitle.toUpperCase();

        // Release groups
        String[] groups = {"YTS", "YIFY", "SPARKS", "RARBG", "PSA", "FLUX", "FGT", "GALAXYRG", "EMBER", "EVO", "KOGI", "AMIABLE", "ION10", "CMRG"};
        for (String g : groups) {
            if (rUpper.contains(g) && sUpper.contains(g)) score += 50;
        }

        // Source types
        String[] sources = {"BLURAY", "BLU-RAY", "BDRIP", "BRRIP", "WEB-DL", "WEBRIP", "HDTV", "REMUX", "DVDRIP"};
        for (String src : sources) {
            if (rUpper.contains(src) && sUpper.contains(src)) score += 30;
        }

        // Resolutions
        String[] res = {"2160P", "4K", "1080P", "720P"};
        for (String re : res) {
            if (rUpper.contains(re) && sUpper.contains(re)) score += 20;
        }

        // Codecs
        String[] codecs = {"X264", "H264", "X265", "H265", "HEVC", "10BIT"};
        for (String c : codecs) {
            if (rUpper.contains(c) && sUpper.contains(c)) score += 10;
        }

        return score;
    }

    /**
     * Parse nội dung file SRT / VTT thành danh sách các SubtitleCue
     */
    private static List<SubtitleCue> parseSubtitleCues(String content) {
        List<SubtitleCue> list = new ArrayList<>();
        if (content == null || content.isEmpty()) return list;

        // Chuẩn hóa xuống dòng
        content = content.replace("\r\n", "\n").replace("\r", "\n");
        String[] blocks = content.split("\n\n+");

        Pattern timePattern = Pattern.compile("(\\d{1,2}:\\d{2}:\\d{2}[,\\.]\\d{3})\\s*-->\\s*(\\d{1,2}:\\d{2}:\\d{2}[,\\.]\\d{3})");

        for (String block : blocks) {
            block = block.trim();
            if (block.isEmpty() || block.equalsIgnoreCase("WEBVTT")) continue;

            String[] lines = block.split("\n");
            String startTime = null;
            String endTime = null;
            StringBuilder textBuilder = new StringBuilder();

            for (String line : lines) {
                line = line.trim();
                Matcher m = timePattern.matcher(line);
                if (m.find()) {
                    startTime = m.group(1).replace(",", ".");
                    endTime = m.group(2).replace(",", ".");
                } else if (startTime != null && !line.matches("^\\d+$")) {
                    // Loại bỏ tag HTML thừa nếu có (vd: <i>, </b>, <font...>)
                    String cleanLine = line.replaceAll("<[^>]*>", "").trim();
                    if (!cleanLine.isEmpty()) {
                        if (textBuilder.length() > 0) textBuilder.append("\n");
                        textBuilder.append(cleanLine);
                    }
                }
            }

            if (startTime != null && endTime != null && textBuilder.length() > 0) {
                list.add(new SubtitleCue(startTime, endTime, textBuilder.toString()));
            }
        }
        return list;
    }

    public static final String[] DEFAULT_GEMINI_KEYS = loadDefaultGeminiKeys();
    public static final String DEFAULT_GEMINI_KEY = DEFAULT_GEMINI_KEYS.length > 0 ? DEFAULT_GEMINI_KEYS[0] : "";
    private static final java.util.concurrent.atomic.AtomicInteger keyIndexCounter = new java.util.concurrent.atomic.AtomicInteger(0);

    private static String[] loadDefaultGeminiKeys() {
        String raw = BuildConfig.GEMINI_API_KEYS;
        if (raw == null || raw.trim().isEmpty()) {
            return new String[0];
        }
        String[] parts = raw.split(",");
        List<String> keys = new ArrayList<>();
        for (String p : parts) {
            if (p != null && !p.trim().isEmpty()) {
                keys.add(p.trim());
            }
        }
        return keys.toArray(new String[0]);
    }

    private static List<String> getActiveKeyPool(Context context) {
        List<String> pool = new ArrayList<>();
        if (context != null) {
            android.content.SharedPreferences prefs = context.getSharedPreferences("AnimeNekoPrefs", Context.MODE_PRIVATE);
            String customKey = prefs.getString("gemini_api_key", "");
            if (customKey != null && !customKey.trim().isEmpty()) {
                pool.add(customKey.trim());
            }
        }
        for (String k : DEFAULT_GEMINI_KEYS) {
            if (!pool.contains(k)) {
                pool.add(k);
            }
        }
        return pool;
    }

    /**
     * Dịch toàn bộ kịch bản phụ đề với AI Gemini (Full Script Context) và Smart Pronoun Adapter
     */
    private static void translateAllCues(Context context, String movieTitle, List<SubtitleCue> cues, SubtitleCallback callback) {
        List<String> keyPool = getActiveKeyPool(context);

        boolean aiTranslated = false;
        if (!keyPool.isEmpty()) {
            postProgress(callback, "AI Gemini đang phân tích vai vế & dịch kịch bản (" + cues.size() + " câu)...");
            aiTranslated = translateWithGeminiFlash(keyPool, movieTitle, cues, callback);
        }

        if (!aiTranslated) {
            // High-speed Parallel Batch Translator + Smart Pronoun Context Normalizer
            postProgress(callback, "Đang dịch thần tốc đa luồng (" + cues.size() + " câu)...");
            final int BATCH_SIZE = 40;
            final String DELIMITER = " @@@ ";
            int totalBatches = (cues.size() + BATCH_SIZE - 1) / BATCH_SIZE;
            java.util.concurrent.ExecutorService executor = java.util.concurrent.Executors.newFixedThreadPool(8);
            java.util.concurrent.CountDownLatch latch = new java.util.concurrent.CountDownLatch(totalBatches);
            final java.util.concurrent.atomic.AtomicInteger finishedCount = new java.util.concurrent.atomic.AtomicInteger(0);

            for (int i = 0; i < cues.size(); i += BATCH_SIZE) {
                final int start = i;
                final int end = Math.min(i + BATCH_SIZE, cues.size());
                final List<SubtitleCue> subList = cues.subList(start, end);

                executor.execute(new Runnable() {
                    @Override
                    public void run() {
                        try {
                            StringBuilder batchBuilder = new StringBuilder();
                            for (int k = 0; k < subList.size(); k++) {
                                String singleText = subList.get(k).originalText.replace("\n", " ");
                                batchBuilder.append(singleText);
                                if (k < subList.size() - 1) {
                                    batchBuilder.append(DELIMITER);
                                }
                            }

                            String translatedBatch = translateTextWithGoogle(batchBuilder.toString());
                            if (translatedBatch != null && !translatedBatch.isEmpty()) {
                                String[] parts = translatedBatch.split("\\s*@@@\\s*");
                                for (int k = 0; k < subList.size(); k++) {
                                    if (k < parts.length && !parts[k].trim().isEmpty()) {
                                        subList.get(k).translatedText = normalizePronouns(parts[k].trim());
                                    } else {
                                        subList.get(k).translatedText = normalizePronouns(subList.get(k).originalText);
                                    }
                                }
                            } else {
                                for (SubtitleCue cue : subList) {
                                    cue.translatedText = normalizePronouns(cue.originalText);
                                }
                            }
                        } catch (Exception e) {
                            for (SubtitleCue cue : subList) {
                                cue.translatedText = normalizePronouns(cue.originalText);
                            }
                        } finally {
                            finishedCount.incrementAndGet();
                            latch.countDown();
                        }
                    }
                });
            }

            try {
                latch.await(15, java.util.concurrent.TimeUnit.SECONDS);
            } catch (InterruptedException ignored) {}
            executor.shutdown();
        }
    }

    /**
     * Dịch song song các khối ngữ cảnh BẰNG DUY NHẤT Gemini 3.5 Flash Lite với đa luồng & xoay vòng 3 Key
     */
    private static boolean translateWithGeminiFlash(final List<String> keyPool, final String movieTitle, final List<SubtitleCue> cues, final SubtitleCallback callback) {
        final int CHUNK_SIZE = 45; // 45 câu mỗi chunk để Gemini 3.5 Flash Lite sinh kết quả trong 2s
        final String TARGET_MODEL = "gemini-3.5-flash-lite";
        final int totalChunks = (cues.size() + CHUNK_SIZE - 1) / CHUNK_SIZE;

        try {
            java.util.concurrent.ExecutorService executor = java.util.concurrent.Executors.newFixedThreadPool(4);
            final java.util.concurrent.CountDownLatch latch = new java.util.concurrent.CountDownLatch(totalChunks);
            final java.util.concurrent.atomic.AtomicInteger completedChunks = new java.util.concurrent.atomic.AtomicInteger(0);

            for (int i = 0; i < cues.size(); i += CHUNK_SIZE) {
                final int start = i;
                final int end = Math.min(i + CHUNK_SIZE, cues.size());
                final List<SubtitleCue> subList = cues.subList(start, end);
                final int chunkIndex = i / CHUNK_SIZE;

                executor.execute(new Runnable() {
                    @Override
                    public void run() {
                        try {
                            StringBuilder scriptBuilder = new StringBuilder();
                            scriptBuilder.append("Bạn là đạo diễn chuyển ngữ phụ đề phim điện ảnh chuyên nghiệp hàng đầu.\n");
                            if (movieTitle != null && !movieTitle.trim().isEmpty()) {
                                scriptBuilder.append("TÊN PHIM / SERIE: ").append(movieTitle.trim()).append("\n");
                            }
                            scriptBuilder.append("QUY TẮC BẮT BUỘC VỀ DANH XƯNG & TÍNH NHẤT QUÁN:\n");
                            scriptBuilder.append("1. NHẤT QUÁN TUYỆT ĐỐI trong toàn tập: Một cặp nhân vật khi đối thoại phải giữ nguyên cặp đại từ xưng hô, không được đổi qua lại lộn xộn.\n");
                            scriptBuilder.append("2. BỐI CẢNH CỔ TRANG / HOÀNG GIA / THẦN THOẠI (Merlin, Game of Thrones, Camelot, King Arthur...):\n");
                            scriptBuilder.append("   - Vua / Quốc vương (King / Sire / Majesty / Uther) <-> Con / Con nuôi (Arthur / Morgana): Xưng 'Con' - 'Bệ hạ' (hoặc 'Phụ vương'), Vua xưng 'Ta' - 'Con'.\n");
                            scriptBuilder.append("   - Bề tôi / Người hầu (Merlin, Gaius, Knights) <-> Vua / Hoàng gia: Xưng 'Thần' - 'Bệ hạ' hoặc 'Tôi' - 'Điện hạ' / 'Cậu chủ'. Vua gọi bề tôi là 'Ngươi / Khanh / Cậu'.\n");
                            scriptBuilder.append("   - Hai người ngang hàng / Thân thiết: Xưng 'Huynh - Đệ', 'Tỷ - Muội' hoặc 'Cậu - Tớ' / 'Ta - Ngươi'.\n");
                            scriptBuilder.append("3. BỐI CẢNH HIỆN ĐẠI: Dùng 'Anh - Em', 'Cậu - Tớ', 'Mày - Tao' tùy độ thân mật. TUYỆT ĐỐI KHÔNG dịch cứng nhắc thành 'Tôi - Bạn'.\n");
                            scriptBuilder.append("4. ĐỊNH DẠNG ĐẦU RA: Chỉ trả về từng dòng dạng: [ID]::: [Bản dịch tiếng Việt], không giải thích hay thêm bớt nội dung khác.\n\n");
                            scriptBuilder.append("DANH SÁCH THOẠI CẦN DỊCH:\n");

                            for (int k = 0; k < subList.size(); k++) {
                                int globalIndex = start + k;
                                scriptBuilder.append("[").append(globalIndex).append("]::: ")
                                        .append(subList.get(k).originalText.replace("\n", " ")).append("\n");
                            }

                            JSONObject promptObj = new JSONObject();
                            JSONArray contentsArray = new JSONArray();
                            JSONObject contentItem = new JSONObject();
                            JSONArray partsArray = new JSONArray();
                            JSONObject partItem = new JSONObject();
                            partItem.put("text", scriptBuilder.toString());
                            partsArray.put(partItem);
                            contentItem.put("parts", partsArray);
                            contentsArray.put(contentItem);
                            promptObj.put("contents", contentsArray);

                            JSONObject genConfig = new JSONObject();
                            genConfig.put("temperature", 0.2);
                            promptObj.put("generationConfig", genConfig);

                            String responseStr = null;
                            int startKeyIdx = (Math.abs(keyIndexCounter.getAndIncrement()) + chunkIndex) % keyPool.size();
                            for (int kOffset = 0; kOffset < keyPool.size(); kOffset++) {
                                String currentApiKey = keyPool.get((startKeyIdx + kOffset) % keyPool.size());
                                String apiUrl = "https://generativelanguage.googleapis.com/v1beta/models/" + TARGET_MODEL + ":generateContent?key=" + currentApiKey;
                                responseStr = postJsonContent(apiUrl, promptObj.toString());
                                if (responseStr != null && !responseStr.isEmpty() && !responseStr.contains("\"error\"")) {
                                    break;
                                } else {
                                    Log.w(TAG, "Key " + (currentApiKey.length() > 8 ? currentApiKey.substring(0, 8) : "") + "... rate-limited/failed, rotating to backup key...");
                                }
                            }

                            if (responseStr != null && !responseStr.isEmpty()) {
                                JSONObject resRoot = new JSONObject(responseStr);
                                JSONArray candidates = resRoot.optJSONArray("candidates");
                                if (candidates != null && candidates.length() > 0) {
                                    JSONObject candidate = candidates.getJSONObject(0);
                                    JSONObject content = candidate.optJSONObject("content");
                                    if (content != null) {
                                        JSONArray parts = content.optJSONArray("parts");
                                        if (parts != null && parts.length() > 0) {
                                            String replyText = parts.getJSONObject(0).optString("text", "");
                                            String[] lines = replyText.split("\n");
                                            for (String line : lines) {
                                                line = line.trim();
                                                int openB = line.indexOf("[");
                                                int closeB = line.indexOf("]");
                                                if (openB >= 0 && closeB > openB) {
                                                    try {
                                                        String numStr = line.substring(openB + 1, closeB).trim();
                                                        if (numStr.matches("^\\d+$")) {
                                                            int idx = Integer.parseInt(numStr);
                                                            String trans = line.substring(closeB + 1).replace(":::", "").replace(":", "").trim();
                                                            if (trans.startsWith("**")) trans = trans.substring(2);
                                                            if (trans.endsWith("**")) trans = trans.substring(0, trans.length() - 2);
                                                            trans = trans.trim();

                                                            if (idx >= 0 && idx < cues.size() && !trans.isEmpty()) {
                                                                cues.get(idx).translatedText = trans;
                                                            }
                                                        }
                                                    } catch (Exception ignored) {}
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        } catch (Exception e) {
                            Log.w(TAG, "Gemini chunk " + chunkIndex + " failed: " + e.getMessage());
                        } finally {
                            int done = completedChunks.incrementAndGet();
                            postProgress(callback, "AI Gemini 3.5 Flash Lite đang dịch (" + done + "/" + totalChunks + " phần)...");
                            latch.countDown();
                        }
                    }
                });
            }

            latch.await(25, java.util.concurrent.TimeUnit.SECONDS);
            executor.shutdown();

            int translatedCount = 0;
            for (SubtitleCue cue : cues) {
                if (cue.translatedText != null && !cue.translatedText.isEmpty()) {
                    translatedCount++;
                }
            }
            return translatedCount > (cues.size() / 2);

        } catch (Exception e) {
            Log.w(TAG, "Gemini 3.5 Flash Lite translation failed: " + e.getMessage());
            return false;
        }
    }

    public static final int STYLE_CAU_TO = 0;   // Cậu - Tớ (Bạn bè / Phổ biến)
    public static final int STYLE_ANH_EM = 1;   // Anh - Em (Tình cảm / Nam chính)
    public static final int STYLE_EM_ANH = 2;   // Em - Anh (Nữ chính)
    public static final int STYLE_MAY_TAO = 3;  // Mày - Tao (Hành động / Bụi bặm)
    public static final int STYLE_TA_NGUOI = 4; // Ta - Ngươi (Cổ trang / Thần thoại)
    public static final int STYLE_TOI_CAU = 5;  // Tôi - Cậu (Lịch sự / Công sở)

    /**
     * Bộ lọc triệt tiêu "Tôi - Bạn" máy móc & chuyển đổi theo Phong cách Xưng hô (Persona)
     */
    public static String normalizePronouns(String text, int style) {
        if (text == null || text.trim().isEmpty()) return text;
        String t = text;

        // 1. Chuẩn hóa ngữ cảnh chung
        t = t.replaceAll("(?i)\\bbạn của tôi\\b", "bạn tôi");
        t = t.replaceAll("(?i)\\bngười bạn của tôi\\b", "bạn tôi");
        t = t.replaceAll("(?i)\\bcon trai của tôi\\b", "con trai tôi");
        t = t.replaceAll("(?i)\\bcon gái của tôi\\b", "con gái tôi");
        t = t.replaceAll("(?i)\\bvợ của tôi\\b", "vợ tôi");
        t = t.replaceAll("(?i)\\bchồng của tôi\\b", "chồng tôi");
        t = t.replaceAll("(?i)\\blàm ơn,\\b", "xin đấy,");
        t = t.replaceAll("(?i)\\blàm ơn\\b", "làm ơn đi");
        t = t.replaceAll("(?i)\\bchúa ơi\\b", "trời ơi");
        t = t.replaceAll("(?i)\\blạy chúa\\b", "trời đất ơi");
        t = t.replaceAll("(?i)\\bồ chúa tôi\\b", "ôi trời ơi");

        // 2. Chuyển đổi đại từ xưng hô theo phong cách người dùng chọn
        switch (style) {
            case STYLE_ANH_EM:
                t = t.replaceAll("(?i)\\btôi yêu bạn\\b", "anh yêu em");
                t = t.replaceAll("(?i)\\bbạn yêu tôi\\b", "em yêu anh");
                t = t.replaceAll("(?i)\\bcảm ơn bạn\\b", "cảm ơn em");
                t = t.replaceAll("(?i)\\bbạn có sao không\\b", "em có sao không");
                t = t.replaceAll("(?i)\\bbạn đang làm gì\\b", "em đang làm gì");
                t = t.replaceAll("\\bCác bạn\\b", "Mọi người");
                t = t.replaceAll("\\bcác bạn\\b", "mọi người");
                t = t.replaceAll("\\bChúng tôi\\b", "Bọn anh");
                t = t.replaceAll("\\bchúng tôi\\b", "bọn anh");
                t = t.replaceAll("\\bBạn\\b", "Em");
                t = t.replaceAll("\\bbạn\\b", "em");
                t = t.replaceAll("\\bTôi\\b", "Anh");
                t = t.replaceAll("\\btôi\\b", "anh");
                break;

            case STYLE_EM_ANH:
                t = t.replaceAll("(?i)\\btôi yêu bạn\\b", "em yêu anh");
                t = t.replaceAll("(?i)\\bbạn yêu tôi\\b", "anh yêu em");
                t = t.replaceAll("(?i)\\bcảm ơn bạn\\b", "cảm ơn anh");
                t = t.replaceAll("(?i)\\bbạn có sao không\\b", "anh có sao không");
                t = t.replaceAll("(?i)\\bbạn đang làm gì\\b", "anh đang làm gì");
                t = t.replaceAll("\\bCác bạn\\b", "Mọi người");
                t = t.replaceAll("\\bcác bạn\\b", "mọi người");
                t = t.replaceAll("\\bChúng tôi\\b", "Bọn em");
                t = t.replaceAll("\\bchúng tôi\\b", "bọn em");
                t = t.replaceAll("\\bBạn\\b", "Anh");
                t = t.replaceAll("\\bbạn\\b", "anh");
                t = t.replaceAll("\\bTôi\\b", "Em");
                t = t.replaceAll("\\btôi\\b", "em");
                break;

            case STYLE_MAY_TAO:
                t = t.replaceAll("(?i)\\bcảm ơn bạn\\b", "cảm ơn mày");
                t = t.replaceAll("(?i)\\bbạn có sao không\\b", "mày có sao không");
                t = t.replaceAll("(?i)\\bbạn đang làm gì\\b", "mày đang làm gì");
                t = t.replaceAll("\\bCác bạn\\b", "Chúng mày");
                t = t.replaceAll("\\bcác bạn\\b", "chúng mày");
                t = t.replaceAll("\\bChúng tôi\\b", "Bọn tao");
                t = t.replaceAll("\\bchúng tôi\\b", "bọn tao");
                t = t.replaceAll("\\bBạn\\b", "Mày");
                t = t.replaceAll("\\bbạn\\b", "mày");
                t = t.replaceAll("\\bTôi\\b", "Tao");
                t = t.replaceAll("\\btôi\\b", "tao");
                break;

            case STYLE_TA_NGUOI:
                t = t.replaceAll("(?i)\\bcảm ơn bạn\\b", "cảm tạ ngươi");
                t = t.replaceAll("(?i)\\bbạn có sao không\\b", "ngươi có sao không");
                t = t.replaceAll("(?i)\\bbạn đang làm gì\\b", "ngươi đang làm gì");
                t = t.replaceAll("\\bCác bạn\\b", "Các ngươi");
                t = t.replaceAll("\\bcác bạn\\b", "các ngươi");
                t = t.replaceAll("\\bChúng tôi\\b", "Chúng ta");
                t = t.replaceAll("\\bchúng tôi\\b", "chúng ta");
                t = t.replaceAll("\\bBạn\\b", "Ngươi");
                t = t.replaceAll("\\bbạn\\b", "ngươi");
                t = t.replaceAll("\\bTôi\\b", "Ta");
                t = t.replaceAll("\\btôi\\b", "ta");
                break;

            case STYLE_TOI_CAU:
                t = t.replaceAll("(?i)\\bcảm ơn bạn\\b", "cảm ơn cậu");
                t = t.replaceAll("(?i)\\bbạn có sao không\\b", "cậu có sao không");
                t = t.replaceAll("(?i)\\bbạn đang làm gì\\b", "cậu đang làm gì");
                t = t.replaceAll("\\bCác bạn\\b", "Các anh");
                t = t.replaceAll("\\bcác bạn\\b", "các anh");
                t = t.replaceAll("\\bBạn\\b", "Cậu");
                t = t.replaceAll("\\bbạn\\b", "cậu");
                break;

            case STYLE_CAU_TO:
            default:
                t = t.replaceAll("(?i)\\btôi yêu bạn\\b", "tớ thích cậu");
                t = t.replaceAll("(?i)\\bbạn yêu tôi\\b", "cậu thích tớ");
                t = t.replaceAll("(?i)\\bcảm ơn bạn\\b", "cảm ơn cậu");
                t = t.replaceAll("(?i)\\bbạn có sao không\\b", "cậu có sao không");
                t = t.replaceAll("(?i)\\bbạn đang làm gì\\b", "cậu đang làm gì");
                t = t.replaceAll("\\bCác bạn\\b", "Các cậu");
                t = t.replaceAll("\\bcác bạn\\b", "các cậu");
                t = t.replaceAll("\\bChúng tôi\\b", "Chúng tớ");
                t = t.replaceAll("\\bchúng tôi\\b", "chúng tớ");
                t = t.replaceAll("\\bBạn\\b", "Cậu");
                t = t.replaceAll("\\bbạn\\b", "cậu");
                t = t.replaceAll("\\bTôi\\b", "Tớ");
                t = t.replaceAll("\\btôi\\b", "tớ");
                break;
        }

        return t;
    }

    public static String normalizePronouns(String text) {
        return normalizePronouns(text, STYLE_CAU_TO);
    }

    /**
     * Chuyển đổi nhanh toàn bộ file WebVTT sang một phong cách xưng hô mới
     */
    public static void convertVttPronounStyle(File sourceVtt, File targetVtt, int style) {
        if (sourceVtt == null || !sourceVtt.exists()) return;
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(new java.io.FileInputStream(sourceVtt), StandardCharsets.UTF_8));
             java.io.BufferedWriter writer = new java.io.BufferedWriter(new java.io.OutputStreamWriter(new java.io.FileOutputStream(targetVtt), StandardCharsets.UTF_8))) {

            String line;
            while ((line = reader.readLine()) != null) {
                if (line.contains("-->") || line.startsWith("WEBVTT") || line.trim().matches("^\\d+$")) {
                    writer.write(line);
                } else if (!line.trim().isEmpty()) {
                    writer.write(normalizePronouns(line, style));
                }
                writer.newLine();
            }
        } catch (Exception e) {
            Log.e(TAG, "convertVttPronounStyle error", e);
        }
    }

    /**
     * Gọi Google Translate API (GTX Free Endpoint)
     */
    private static String translateTextWithGoogle(String text) {
        HttpURLConnection conn = null;
        BufferedReader reader = null;
        try {
            String encodedQuery = URLEncoder.encode(text, "UTF-8");
            String urlStr = "https://translate.googleapis.com/translate_a/single?client=gtx&sl=en&tl=vi&dt=t&q=" + encodedQuery;

            URL url = new URL(urlStr);
            conn = (HttpURLConnection) url.openConnection();
            conn.setConnectTimeout(0);
            conn.setReadTimeout(0);
            conn.setRequestMethod("GET");
            conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36");

            int code = conn.getResponseCode();
            if (code != 200) {
                return null;
            }

            InputStream in = conn.getInputStream();
            reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line);
            }

            JSONArray root = new JSONArray(sb.toString());
            JSONArray sentences = root.optJSONArray(0);
            if (sentences != null) {
                StringBuilder translatedResult = new StringBuilder();
                for (int j = 0; j < sentences.length(); j++) {
                    JSONArray item = sentences.optJSONArray(j);
                    if (item != null) {
                        String trans = item.optString(0, "");
                        translatedResult.append(trans);
                    }
                }
                return translatedResult.toString();
            }
            return null;
        } catch (Exception e) {
            Log.w(TAG, "Google Translate error: " + e.getMessage());
            return null;
        } finally {
            if (reader != null) {
                try { reader.close(); } catch (Exception ignored) {}
            }
            if (conn != null) {
                conn.disconnect();
            }
        }
    }

    /**
     * Gửi JSON POST request
     */
    private static String postJsonContent(String urlString, String jsonBody) {
        HttpURLConnection conn = null;
        BufferedReader reader = null;
        try {
            URL url = new URL(urlString);
            conn = (HttpURLConnection) url.openConnection();
            conn.setConnectTimeout(0);
            conn.setReadTimeout(0);
            conn.setRequestMethod("POST");
            conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
            conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36");
            if (urlString.contains("key=")) {
                String k = urlString.substring(urlString.indexOf("key=") + 4);
                if (k.contains("&")) k = k.substring(0, k.indexOf("&"));
                if (!k.isEmpty()) {
                    conn.setRequestProperty("x-goog-api-key", k);
                }
            }
            conn.setDoOutput(true);

            try (java.io.OutputStream os = conn.getOutputStream()) {
                byte[] input = jsonBody.getBytes(StandardCharsets.UTF_8);
                os.write(input, 0, input.length);
                os.flush();
            }

            int code = conn.getResponseCode();
            InputStream in = (code >= 200 && code < 300) ? conn.getInputStream() : conn.getErrorStream();
            if (in == null) return null;

            reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line).append("\n");
            }
            return sb.toString();
        } catch (Exception e) {
            Log.w(TAG, "POST JSON failed: " + e.getMessage());
            return null;
        } finally {
            if (reader != null) {
                try { reader.close(); } catch (Exception ignored) {}
            }
            if (conn != null) {
                conn.disconnect();
            }
        }
    }

    /**
     * Lưu danh sách Cues thành định dạng file WebVTT
     */
    private static void saveCuesToVtt(List<SubtitleCue> cues, File targetFile) throws Exception {
        if (targetFile.getParentFile() != null && !targetFile.getParentFile().exists()) {
            targetFile.getParentFile().mkdirs();
        }

        try (OutputStreamWriter writer = new OutputStreamWriter(new FileOutputStream(targetFile), StandardCharsets.UTF_8)) {
            writer.write("WEBVTT\n\n");
            for (SubtitleCue cue : cues) {
                String textToDisplay = (cue.translatedText != null && !cue.translatedText.isEmpty()) ? cue.translatedText : cue.originalText;
                writer.write(cue.startTime + " --> " + cue.endTime + "\n");
                writer.write(textToDisplay + "\n\n");
            }
            writer.flush();
        }
    }

    /**
     * Chuyển đổi và lưu chuỗi SRT/VTT thô thành file .vtt chuẩn
     */
    private static void saveAsVtt(String rawContent, File targetFile) throws Exception {
        if (targetFile.getParentFile() != null && !targetFile.getParentFile().exists()) {
            targetFile.getParentFile().mkdirs();
        }

        List<SubtitleCue> cues = parseSubtitleCues(rawContent);
        if (!cues.isEmpty()) {
            saveCuesToVtt(cues, targetFile);
        } else {
            // Ghi trực tiếp nếu không parse được
            try (OutputStreamWriter writer = new OutputStreamWriter(new FileOutputStream(targetFile), StandardCharsets.UTF_8)) {
                if (!rawContent.startsWith("WEBVTT")) {
                    writer.write("WEBVTT\n\n");
                }
                writer.write(rawContent.replace(",", "."));
                writer.flush();
            }
        }
    }

    /**
     * Tải nội dung HTTP (Hỗ trợ giải nén GZIP tự động)
     */
    private static String fetchHttpContent(String urlString) {
        HttpURLConnection conn = null;
        BufferedReader reader = null;
        try {
            URL url = new URL(urlString);
            conn = (HttpURLConnection) url.openConnection();
            conn.setInstanceFollowRedirects(true);
            conn.setConnectTimeout(0);
            conn.setReadTimeout(0);
            conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36");
            conn.setRequestProperty("Accept-Encoding", "gzip, deflate");

            InputStream in = conn.getInputStream();
            String encoding = conn.getContentEncoding();
            if ("gzip".equalsIgnoreCase(encoding)) {
                in = new GZIPInputStream(in);
            }

            reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line).append("\n");
            }
            return sb.toString();
        } catch (Exception e) {
            Log.w(TAG, "Failed to fetch HTTP content from: " + urlString + " -> " + e.getMessage());
            return null;
        } finally {
            if (reader != null) {
                try { reader.close(); } catch (Exception ignored) {}
            }
            if (conn != null) {
                conn.disconnect();
            }
        }
    }

    private static void postProgress(final SubtitleCallback callback, final String message) {
        if (callback == null) return;
        new android.os.Handler(android.os.Looper.getMainLooper()).post(new Runnable() {
            @Override
            public void run() {
                callback.onProgress(message);
            }
        });
    }

    private static void postSuccess(final SubtitleCallback callback, final SubtitleResult result) {
        if (callback == null) return;
        new android.os.Handler(android.os.Looper.getMainLooper()).post(new Runnable() {
            @Override
            public void run() {
                callback.onSuccess(result);
            }
        });
    }

    private static void postError(final SubtitleCallback callback, final Exception e) {
        if (callback == null) return;
        new android.os.Handler(android.os.Looper.getMainLooper()).post(new Runnable() {
            @Override
            public void run() {
                callback.onError(e);
            }
        });
    }
}

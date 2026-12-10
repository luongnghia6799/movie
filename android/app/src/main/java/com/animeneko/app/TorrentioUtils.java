package com.animeneko.app;

import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;

public class TorrentioUtils {

    public static class TorrentStream {
        public String title;
        public String quality;
        public String size;
        public int seeders;
        public String infoHash;
        public String magnetUri;
        public String streamUrl;
        public String source;
        public boolean isRealDebrid;
        public boolean isRdCached;

        public TorrentStream(String title, String quality, String size, int seeders, String infoHash, String magnetUri, String streamUrl, String source, boolean isRealDebrid, boolean isRdCached) {
            this.title = title;
            this.quality = quality;
            this.size = size;
            this.seeders = seeders;
            this.infoHash = infoHash;
            this.magnetUri = magnetUri;
            this.streamUrl = streamUrl;
            this.source = source;
            this.isRealDebrid = isRealDebrid;
            this.isRdCached = isRdCached;
        }

        public TorrentStream(String title, String quality, String size, int seeders, String infoHash, String magnetUri, String streamUrl, String source, boolean isRealDebrid) {
            this(title, quality, size, seeders, infoHash, magnetUri, streamUrl, source, isRealDebrid, isRealDebrid);
        }
    }

    public static final String DEFAULT_RD_KEY = "OYPJRDI4XPLZD4RYKSKINT2P6PXWFLOOQBVLK4LLZUC56U2OUWJA";

    public interface TorrentCallback {
        void onSuccess(ArrayList<TorrentStream> streams);
        void onError(Exception e);
    }

    public static void fetchStreams(final String imdbId, final int season, final int episode, final boolean isTV, final String rdApiKey, final TorrentCallback callback) {
        new Thread(new Runnable() {
            @Override
            public void run() {
                final ArrayList<TorrentStream> list = new ArrayList<>();
                try {
                    if (imdbId == null || imdbId.isEmpty() || !imdbId.startsWith("tt")) {
                        throw new Exception("Invalid IMDb ID: " + imdbId);
                    }

                    // 1. Fetch from Torrentio (with Real-Debrid token if configured or default)
                    String effectiveKey = (rdApiKey != null && !rdApiKey.trim().isEmpty()) ? rdApiKey.trim() : DEFAULT_RD_KEY;
                    String prefix = "";
                    if (!effectiveKey.isEmpty()) {
                        prefix = "realdebrid=" + effectiveKey + "/";
                    }

                    String torrentioUrl;
                    if (isTV) {
                        torrentioUrl = "https://torrentio.strem.fun/" + prefix + "stream/series/" + imdbId + ":" + season + ":" + episode + ".json";
                    } else {
                        torrentioUrl = "https://torrentio.strem.fun/" + prefix + "stream/movie/" + imdbId + ".json";
                    }

                    String torrentioJson = NetworkUtils.fetchString(torrentioUrl);
                    if (torrentioJson != null && !torrentioJson.isEmpty()) {
                        JSONObject root = new JSONObject(torrentioJson);
                        JSONArray streamsArray = root.optJSONArray("streams");
                        if (streamsArray != null) {
                            for (int i = 0; i < streamsArray.length(); i++) {
                                JSONObject s = streamsArray.getJSONObject(i);
                                String name = s.optString("name", "Torrentio");
                                String title = s.optString("title", "");
                                String infoHash = s.optString("infoHash", "");
                                String streamUrl = s.optString("url", "");
                                boolean isRdCached = name.contains("[RD+]") || (name.contains("RD") && name.contains("+"));
                                boolean isRd = isRdCached || name.contains("[RD") || (streamUrl != null && streamUrl.contains("real-debrid.com"));

                                // Parse resolution from title
                                String quality = "1080p";
                                if (title.contains("4k") || title.contains("4K") || title.contains("2160p") || name.contains("4k") || name.contains("4K")) {
                                    quality = "4K HDR";
                                } else if (title.contains("1080p") || name.contains("1080p")) {
                                    quality = "1080p";
                                } else if (title.contains("720p") || name.contains("720p")) {
                                    quality = "720p";
                                }

                                // Parse seeders from title (e.g. "👤 45")
                                int seeders = isRdCached ? 999 : 1;
                                String size = "";
                                String[] lines = title.split("\n");
                                for (String line : lines) {
                                    if (line.contains("👤")) {
                                        try {
                                            String seedStr = line.replaceAll("[^0-9]", "");
                                            if (!seedStr.isEmpty()) seeders = Integer.parseInt(seedStr);
                                        } catch (Exception ignored) {}
                                    }
                                    if (line.contains("💾") || line.contains("GB") || line.contains("MB")) {
                                        size = line.replace("💾", "").trim();
                                    }
                                }

                                // Extract specific episode filename or release name
                                String epFilename = "";
                                JSONObject behaviorHints = s.optJSONObject("behaviorHints");
                                if (behaviorHints != null) {
                                    epFilename = behaviorHints.optString("filename", "");
                                }

                                if (epFilename.isEmpty() && isTV && lines.length > 1) {
                                    for (int l = 1; l < lines.length; l++) {
                                        String candidate = lines[l].trim();
                                        if (!candidate.contains("👤") && !candidate.contains("💾") && !candidate.contains("⚙️") 
                                                && !candidate.contains("MB") && !candidate.contains("GB")
                                                && (candidate.toLowerCase().contains(".mkv") || candidate.toLowerCase().contains(".mp4") 
                                                || candidate.toLowerCase().contains(".avi") || candidate.toLowerCase().matches(".*[sS]\\d+[eE]\\d+.*")
                                                || candidate.toLowerCase().contains("season") || candidate.toLowerCase().contains("ep"))) {
                                            epFilename = candidate;
                                            break;
                                        }
                                    }
                                }

                                if (epFilename.isEmpty() && streamUrl != null && !streamUrl.isEmpty()) {
                                    try {
                                        String lastSegment = streamUrl.substring(streamUrl.lastIndexOf('/') + 1);
                                        if (lastSegment.contains("?")) lastSegment = lastSegment.substring(0, lastSegment.indexOf("?"));
                                        String decoded = java.net.URLDecoder.decode(lastSegment, "UTF-8");
                                        if (decoded.toLowerCase().endsWith(".mkv") || decoded.toLowerCase().endsWith(".mp4") || decoded.toLowerCase().endsWith(".avi")) {
                                            epFilename = decoded;
                                        }
                                    } catch (Exception ignored) {}
                                }

                                if (epFilename.contains("/")) {
                                    epFilename = epFilename.substring(epFilename.lastIndexOf('/') + 1);
                                }
                                if (epFilename.contains("\\")) {
                                    epFilename = epFilename.substring(epFilename.lastIndexOf('\\') + 1);
                                }

                                String releaseTitle;
                                if (!epFilename.isEmpty()) {
                                    releaseTitle = epFilename.trim();
                                } else if (lines.length > 0 && !lines[0].trim().isEmpty()) {
                                    releaseTitle = lines[0].trim();
                                } else {
                                    releaseTitle = name + " " + quality;
                                }

                                String magnet = !infoHash.isEmpty() ? ("magnet:?xt=urn:btih:" + infoHash) : "";
                                String sourceLabel = isRdCached ? "Real-Debrid+" : (isRd ? "Real-Debrid" : "Torrentio");

                                list.add(new TorrentStream(
                                    releaseTitle,
                                    quality,
                                    size,
                                    seeders,
                                    infoHash,
                                    magnet,
                                    streamUrl,
                                    sourceLabel,
                                    isRd,
                                    isRdCached
                                ));
                            }
                        }
                    }

                    // 2. Fetch from YTS (Movies only fallback)
                    if (!isTV && (rdApiKey == null || rdApiKey.trim().isEmpty())) {
                        try {
                            String ytsUrl = "https://yts.mx/api/v2/list_movies.json?query_term=" + imdbId;
                            String ytsJson = NetworkUtils.fetchString(ytsUrl);
                            if (ytsJson != null) {
                                JSONObject ytsRoot = new JSONObject(ytsJson);
                                JSONObject data = ytsRoot.optJSONObject("data");
                                if (data != null) {
                                    JSONArray movies = data.optJSONArray("movies");
                                    if (movies != null && movies.length() > 0) {
                                        JSONObject movie = movies.getJSONObject(0);
                                        JSONArray torrents = movie.optJSONArray("torrents");
                                        if (torrents != null) {
                                            for (int j = 0; j < torrents.length(); j++) {
                                                JSONObject t = torrents.getJSONObject(j);
                                                String q = t.optString("quality", "1080p");
                                                String type = t.optString("type", "bluray");
                                                String hash = t.optString("hash", "");
                                                String sz = t.optString("size", "");
                                                int seeds = t.optInt("seeds", 0);
                                                String magnet = "magnet:?xt=urn:btih:" + hash + "&dn=" + movie.optString("title", "movie");

                                                list.add(new TorrentStream(
                                                    "YTS " + q + " " + type.toUpperCase(),
                                                    q,
                                                    sz,
                                                    seeds,
                                                    hash,
                                                    magnet,
                                                    "",
                                                    "YTS",
                                                    false
                                                ));
                                            }
                                        }
                                    }
                                }
                            }
                        } catch (Exception ignored) {}
                    }

                    android.os.Handler mainHandler = new android.os.Handler(android.os.Looper.getMainLooper());
                    mainHandler.post(new Runnable() {
                        @Override
                        public void run() {
                            callback.onSuccess(list);
                        }
                    });

                } catch (final Exception e) {
                    android.os.Handler mainHandler = new android.os.Handler(android.os.Looper.getMainLooper());
                    mainHandler.post(new Runnable() {
                        @Override
                        public void run() {
                            callback.onError(e);
                        }
                    });
                }
            }
        }).start();
    }
}

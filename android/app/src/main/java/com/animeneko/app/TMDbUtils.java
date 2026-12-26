package com.animeneko.app;

import org.json.JSONArray;
import org.json.JSONObject;
import java.io.UnsupportedEncodingException;
import java.net.URLEncoder;
import java.util.ArrayList;

public class TMDbUtils {
    public static final String API_KEY = "4e44d9029b1270a757cddc766a1bcb63";
    private static final String BASE_URL = "https://api.themoviedb.org/3";
    public static final String IMAGE_BASE_W300 = "https://image.tmdb.org/t/p/w300";
    public static final String IMAGE_BASE_W500 = "https://image.tmdb.org/t/p/w500";
    public static final String IMAGE_BASE_ORIGINAL = "https://image.tmdb.org/t/p/original";

    public static class EpisodeMeta {
        public final String stillUrl;
        public final String title;

        public EpisodeMeta(String stillUrl, String title) {
            this.stillUrl = stillUrl;
            this.title = title;
        }
    }

    public static class TvShowPlan {
        public final int tvId;
        public final int fixedSeason; // > 0 if Vietsub item corresponds to a single TMDb season
        public final ArrayList<int[]> seasons; // each element: {seasonNumber, episodeCount}
        public final java.util.concurrent.ConcurrentHashMap<Integer, JSONArray> seasonCache = new java.util.concurrent.ConcurrentHashMap<>();

        public TvShowPlan(int tvId, int fixedSeason, ArrayList<int[]> seasons) {
            this.tvId = tvId;
            this.fixedSeason = fixedSeason;
            this.seasons = seasons;
        }
    }

    public interface TvPlanCallback {
        void onResolved(TvShowPlan plan);
    }

    public interface EpisodeRangeCallback {
        void onLoaded(java.util.Map<Integer, EpisodeMeta> episodesByNumber);
    }

    public interface TMDbCallback {
        void onSuccess(ArrayList<JSONObject> items);
        void onError(Exception e);
    }

    public interface TMDbDetailCallback {
        void onSuccess(JSONObject details);
        void onError(Exception e);
    }

    public interface ImdbIdCallback {
        void onSuccess(String imdbId);
        void onError(Exception e);
    }

    public static void fetchTrending(final TMDbCallback callback) {
        String url = BASE_URL + "/trending/all/week?api_key=" + API_KEY + "&language=vi-VN";
        fetchTMDbList(url, callback);
    }

    public static void fetchNowPlaying(final TMDbCallback callback) {
        String url = BASE_URL + "/movie/now_playing?api_key=" + API_KEY + "&language=vi-VN&page=1";
        fetchTMDbList(url, callback);
    }

    public static void fetchTopRated(final TMDbCallback callback) {
        String url = BASE_URL + "/movie/top_rated?api_key=" + API_KEY + "&language=vi-VN&page=1";
        fetchTMDbList(url, callback);
    }

    public static void fetchPopularTV(final TMDbCallback callback) {
        String url = BASE_URL + "/tv/popular?api_key=" + API_KEY + "&language=vi-VN&page=1";
        fetchTMDbList(url, callback);
    }

    public static void fetchAnime(final TMDbCallback callback) {
        String url = BASE_URL + "/discover/movie?api_key=" + API_KEY + "&with_genres=16&language=vi-VN&sort_by=popularity.desc";
        fetchTMDbList(url, callback);
    }

    public static void searchMulti(String query, final TMDbCallback callback) {
        try {
            String encoded = URLEncoder.encode(query, "UTF-8");
            String url = BASE_URL + "/search/multi?api_key=" + API_KEY + "&query=" + encoded + "&language=vi-VN&include_adult=false";
            fetchTMDbList(url, callback);
        } catch (UnsupportedEncodingException e) {
            callback.onError(e);
        }
    }

    public static void fetchDetails(final int id, final boolean isTV, final TMDbDetailCallback callback) {
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    String type = isTV ? "tv" : "movie";
                    String urlVi = BASE_URL + "/" + type + "/" + id + "?api_key=" + API_KEY + "&language=vi-VN&append_to_response=credits,external_ids,videos&include_video_language=vi,en,null";
                    String jsonStr = NetworkUtils.fetchString(urlVi);
                    if (jsonStr == null || jsonStr.isEmpty()) {
                        throw new Exception("Empty TMDb response");
                    }
                    final JSONObject obj = new JSONObject(jsonStr);

                    // If overview in vi-VN is missing, fetch en-US overview as fallback
                    String overview = obj.optString("overview", "");
                    if (overview.trim().isEmpty()) {
                        try {
                            String urlEn = BASE_URL + "/" + type + "/" + id + "?api_key=" + API_KEY + "&language=en-US";
                            String enJsonStr = NetworkUtils.fetchString(urlEn);
                            if (enJsonStr != null && !enJsonStr.isEmpty()) {
                                JSONObject enObj = new JSONObject(enJsonStr);
                                String enOverview = enObj.optString("overview", "");
                                if (!enOverview.trim().isEmpty()) {
                                    obj.put("overview", enOverview);
                                }
                            }
                        } catch (Exception ignored) {}
                    }

                    android.os.Handler mainHandler = new android.os.Handler(android.os.Looper.getMainLooper());
                    mainHandler.post(new Runnable() {
                        @Override
                        public void run() {
                            callback.onSuccess(obj);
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

    public static void fetchSeasonEpisodes(final int tvId, final int seasonNumber, final TMDbDetailCallback callback) {
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    String url = BASE_URL + "/tv/" + tvId + "/season/" + seasonNumber + "?api_key=" + API_KEY + "&language=vi-VN";
                    String jsonStr = NetworkUtils.fetchString(url);
                    if (jsonStr == null || jsonStr.isEmpty()) {
                        throw new Exception("Empty season response");
                    }
                    final JSONObject obj = new JSONObject(jsonStr);
                    android.os.Handler mainHandler = new android.os.Handler(android.os.Looper.getMainLooper());
                    mainHandler.post(new Runnable() {
                        @Override
                        public void run() {
                            callback.onSuccess(obj);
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

    public static void fetchImdbId(final int id, final boolean isTV, final ImdbIdCallback callback) {
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    String type = isTV ? "tv" : "movie";
                    String url = BASE_URL + "/" + type + "/" + id + "/external_ids?api_key=" + API_KEY;
                    String jsonStr = NetworkUtils.fetchString(url);
                    if (jsonStr != null) {
                        JSONObject obj = new JSONObject(jsonStr);
                        final String imdbId = obj.optString("imdb_id", "");
                        android.os.Handler mainHandler = new android.os.Handler(android.os.Looper.getMainLooper());
                        mainHandler.post(new Runnable() {
                            @Override
                            public void run() {
                                callback.onSuccess(imdbId);
                            }
                        });
                        return;
                    }
                    throw new Exception("Could not fetch IMDb ID");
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

    private static void fetchTMDbList(final String url, final TMDbCallback callback) {
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    String jsonStr = NetworkUtils.fetchString(url);
                    if (jsonStr == null || jsonStr.isEmpty()) {
                        throw new Exception("TMDb fetch failed");
                    }
                    JSONObject root = new JSONObject(jsonStr);
                    JSONArray results = root.optJSONArray("results");
                    final ArrayList<JSONObject> list = new ArrayList<>();
                    if (results != null) {
                        for (int i = 0; i < results.length(); i++) {
                            JSONObject item = results.getJSONObject(i);
                            // Transform into uniform format compatible with AnimeNeko app item rendering
                            JSONObject movieObj = new JSONObject();
                            int id = item.optInt("id");
                            String mediaType = item.optString("media_type", "movie");
                            boolean isTV = "tv".equals(mediaType) || item.has("first_air_date");

                            String title = item.optString("title", item.optString("name", ""));
                            String originalTitle = item.optString("original_title", item.optString("original_name", ""));
                            String overview = item.optString("overview", "");
                            String posterPath = item.optString("poster_path", "");
                            if (posterPath.equals("null") || !posterPath.startsWith("/")) posterPath = "";
                            String backdropPath = item.optString("backdrop_path", "");
                            if (backdropPath.equals("null") || !backdropPath.startsWith("/")) backdropPath = "";
                            double vote = item.optDouble("vote_average", 0.0);
                            String releaseDate = item.optString("release_date", item.optString("first_air_date", ""));
                            String year = releaseDate.length() >= 4 ? releaseDate.substring(0, 4) : "";

                            movieObj.put("tmdb_id", id);
                            movieObj.put("is_tv", isTV);
                            movieObj.put("is_torrent", true);
                            movieObj.put("source", "tmdb");
                            movieObj.put("slug", "tmdb-" + (isTV ? "tv-" : "movie-") + id);
                            movieObj.put("name", title);
                            movieObj.put("origin_name", originalTitle);
                            movieObj.put("year", year);
                            movieObj.put("vote_average", String.format(java.util.Locale.US, "%.1f", vote));
                            movieObj.put("overview", overview);
                            
                            if (!posterPath.isEmpty()) {
                                movieObj.put("poster_url", IMAGE_BASE_W500 + posterPath);
                                movieObj.put("thumb_url", IMAGE_BASE_W500 + posterPath);
                            }
                            if (!backdropPath.isEmpty()) {
                                movieObj.put("backdrop_url", IMAGE_BASE_ORIGINAL + backdropPath);
                            }
                            movieObj.put("quality", "4K / Remux");
                            movieObj.put("lang", "Torrent");
                            movieObj.put("episode_current", isTV ? "Series" : "Phim Lẻ");

                            list.add(movieObj);
                        }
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

    private static String cleanTitleForTmdbSearch(String raw) {
        if (raw == null) return "";
        String s = raw.replaceAll("(?i)\\s*\\([^)]*\\)", " ")
                .replaceAll("(?i)\\s+(phần|season|part|ss|mùa)\\s*\\d+.*", "")
                .replaceAll("\\s+", " ")
                .trim();
        return s;
    }

    /**
     * Resolves a Vietsub TV series to its TMDb TV show ID and season layout
     * so we can fetch lightweight w300 episode still previews on demand per page.
     */
    public static void resolveTvShowForVietsub(
            final int tmdbIdHint,
            final int seasonHint,
            final String originName,
            final String vnName,
            final int totalLocalEpisodes,
            final TvPlanCallback callback) {
        if (callback == null) return;
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    int tvId = tmdbIdHint;
                    if (tvId <= 0) {
                        String[] queries = new String[] {
                            cleanTitleForTmdbSearch(originName),
                            cleanTitleForTmdbSearch(vnName)
                        };
                        for (String q : queries) {
                            if (q == null || q.length() < 2) continue;
                            String searchUrl = BASE_URL + "/search/tv?api_key=" + API_KEY
                                    + "&query=" + URLEncoder.encode(q, "UTF-8")
                                    + "&language=vi-VN&include_adult=false";
                            String searchResp = NetworkUtils.fetchString(searchUrl);
                            if (searchResp == null || searchResp.isEmpty()) continue;
                            JSONObject root = new JSONObject(searchResp);
                            JSONArray results = root.optJSONArray("results");
                            if (results != null && results.length() > 0) {
                                tvId = results.getJSONObject(0).optInt("id", 0);
                                if (tvId > 0) break;
                            }
                        }
                    }

                    if (tvId <= 0) return;

                    String detailUrl = BASE_URL + "/tv/" + tvId + "?api_key=" + API_KEY + "&language=vi-VN";
                    String detailResp = NetworkUtils.fetchString(detailUrl);
                    if (detailResp == null || detailResp.isEmpty()) return;

                    JSONObject detailObj = new JSONObject(detailResp);
                    JSONArray rawSeasons = detailObj.optJSONArray("seasons");
                    ArrayList<int[]> seasons = new ArrayList<>();
                    int hintSeasonEpCount = 0;

                    if (rawSeasons != null) {
                        for (int i = 0; i < rawSeasons.length(); i++) {
                            JSONObject sObj = rawSeasons.optJSONObject(i);
                            if (sObj == null) continue;
                            int sNum = sObj.optInt("season_number", 0);
                            int epCount = sObj.optInt("episode_count", 0);
                            if (sNum >= 1 && epCount > 0) {
                                seasons.add(new int[] { sNum, epCount });
                                if (sNum == seasonHint) {
                                    hintSeasonEpCount = epCount;
                                }
                            }
                        }
                    }
                    if (seasons.isEmpty()) return;

                    int fixedSeason = 0;
                    if (seasonHint > 0 && hintSeasonEpCount > 0 && totalLocalEpisodes <= hintSeasonEpCount + 5) {
                        fixedSeason = seasonHint;
                    }

                    final TvShowPlan plan = new TvShowPlan(tvId, fixedSeason, seasons);
                    new android.os.Handler(android.os.Looper.getMainLooper()).post(new Runnable() {
                        @Override
                        public void run() {
                            callback.onResolved(plan);
                        }
                    });
                } catch (Throwable ignored) {
                }
            }
        }).start();
    }

    /**
     * Fetches episode still thumbnails (w300) and titles only for the seasons needed
     * by the visible episode range [startEp1Based .. endEp1Based].
     */
    public static void fetchEpisodePreviewsForRange(
            final TvShowPlan plan,
            final int startEp1Based,
            final int endEp1Based,
            final EpisodeRangeCallback callback) {
        if (plan == null || callback == null || endEp1Based < startEp1Based) return;
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    // Map each 1-based episode number in range to {seasonNumber, episodeNumberInSeason}
                    java.util.LinkedHashMap<Integer, int[]> epToSeasonEp = new java.util.LinkedHashMap<>();
                    java.util.LinkedHashSet<Integer> seasonsNeeded = new java.util.LinkedHashSet<>();

                    for (int epNum = startEp1Based; epNum <= endEp1Based; epNum++) {
                        if (plan.fixedSeason > 0) {
                            epToSeasonEp.put(epNum, new int[] { plan.fixedSeason, epNum });
                            seasonsNeeded.add(plan.fixedSeason);
                        } else {
                            int remaining = epNum;
                            for (int[] sInfo : plan.seasons) {
                                int sNum = sInfo[0];
                                int sCount = sInfo[1];
                                if (remaining <= sCount) {
                                    epToSeasonEp.put(epNum, new int[] { sNum, remaining });
                                    seasonsNeeded.add(sNum);
                                    break;
                                }
                                remaining -= sCount;
                            }
                        }
                    }

                    // Fetch any uncached seasons needed for this page
                    for (Integer sNum : seasonsNeeded) {
                        if (!plan.seasonCache.containsKey(sNum)) {
                            String url = BASE_URL + "/tv/" + plan.tvId + "/season/" + sNum
                                    + "?api_key=" + API_KEY + "&language=vi-VN";
                            String resp = NetworkUtils.fetchString(url);
                            if (resp != null && !resp.isEmpty()) {
                                JSONObject sObj = new JSONObject(resp);
                                JSONArray eps = sObj.optJSONArray("episodes");
                                if (eps != null) {
                                    plan.seasonCache.put(sNum, eps);
                                }
                            }
                        }
                    }

                    // Build result map: local 1-based episode number -> EpisodeMeta
                    final java.util.HashMap<Integer, EpisodeMeta> result = new java.util.HashMap<>();
                    for (java.util.Map.Entry<Integer, int[]> entry : epToSeasonEp.entrySet()) {
                        int localEp = entry.getKey();
                        int sNum = entry.getValue()[0];
                        int epInSeason = entry.getValue()[1];
                        JSONArray eps = plan.seasonCache.get(sNum);
                        if (eps == null) continue;
                        for (int i = 0; i < eps.length(); i++) {
                            JSONObject epObj = eps.optJSONObject(i);
                            if (epObj == null) continue;
                            if (epObj.optInt("episode_number", -1) == epInSeason) {
                                String stillPath = epObj.optString("still_path", "");
                                if ("null".equalsIgnoreCase(stillPath) || !stillPath.startsWith("/")) {
                                    stillPath = "";
                                }
                                String stillUrl = stillPath.isEmpty() ? "" : (IMAGE_BASE_W300 + stillPath);
                                String title = epObj.optString("name", "").trim();
                                if (!stillUrl.isEmpty() || !title.isEmpty()) {
                                    result.put(localEp, new EpisodeMeta(stillUrl, title));
                                }
                                break;
                            }
                        }
                    }

                    if (!result.isEmpty()) {
                        new android.os.Handler(android.os.Looper.getMainLooper()).post(new Runnable() {
                            @Override
                            public void run() {
                                callback.onLoaded(result);
                            }
                        });
                    }
                } catch (Throwable ignored) {
                }
            }
        }).start();
    }
}

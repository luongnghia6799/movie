package com.animeneko.app;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.KeyEvent;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.ScrollView;
import android.widget.HorizontalScrollView;
import android.widget.FrameLayout;
import android.net.Uri;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;

public class DetailActivity extends Activity {
    private ScrollView detailScrollView;
    private ImageView detailPoster, detailBackdrop;
    private TextView detailTitle, detailOriginalTitle, detailMeta, detailDescription, episodesSectionHeader;
    private TextView badgeQuality;
    private LinearLayout episodesLayoutContainer;
    private Button btnFavorite, btnResume;
    private android.widget.FrameLayout detailTrailerBackdropContainer;
    private String currentTrailerYoutubeId = "";
    private final android.os.Handler detailTrailerHandler = new android.os.Handler(android.os.Looper.getMainLooper());
    private Runnable pendingDetailTrailerRunnable = null;
    private android.webkit.WebView activeDetailTrailerWebView = null;
    private android.widget.ImageButton btnConfigRd;

    // API Source Selector support
    private Button btnSourceNguonC, btnSourceKKPhim, btnSourceOPhim, btnSourceVSMOV;
    private String currentSource = "kkphim";

    // Server tabs support
    private TextView serverSectionTitle;
    private View serverScrollView;
    private LinearLayout serverTabsContainer;
    private JSONArray episodesArray;
    private int selectedServerIndex = 0;
    private int selectedPageIndex = 0;

    // Related movies support
    private TextView relatedSectionTitle;
    private HorizontalScrollView relatedScrollView;
    private LinearLayout relatedMoviesContainer;

    private String slug = "";
    private String animeName = "";
    private String thumbUrl = "";
    private String originalName = "";
    private String currentEpisode = "";
    private String quality = "";

    // TMDb episode still previews & titles for Vietsub series
    private TMDbUtils.TvShowPlan tmdbEpisodePlan = null;
    private int currentEpisodeRenderGen = 0;
    private int currentRenderedStartEp = 1;
    private int currentRenderedEndEp = 0;
    private int pendingEpisodeFocusSlot = -1; // 0 = first card of new page, -2 = last card of new page
    private final java.util.HashMap<Integer, ImageView> episodeThumbViews = new java.util.HashMap<>();
    private final java.util.HashMap<Integer, TextView> episodeSubtitleViews = new java.util.HashMap<>();

    private boolean isFavorite = false;
    private android.graphics.Typeface appFont;
    private android.graphics.Typeface displayFont;

    private void applyAppFont(TextView view, boolean isBold) {
        if (view == null) return;
        if (appFont != null) {
            view.setTypeface(appFont, isBold ? android.graphics.Typeface.BOLD : android.graphics.Typeface.NORMAL);
        } else {
            view.setTypeface(null, isBold ? android.graphics.Typeface.BOLD : android.graphics.Typeface.NORMAL);
        }
    }

    private void applyDisplayFont(TextView view, boolean isItalic) {
        if (view == null) return;
        if (displayFont != null) {
            view.setTypeface(displayFont, isItalic ? android.graphics.Typeface.ITALIC : android.graphics.Typeface.BOLD);
        } else {
            view.setTypeface(android.graphics.Typeface.SERIF, isItalic ? android.graphics.Typeface.ITALIC : android.graphics.Typeface.BOLD);
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_detail);

        try {
            appFont = androidx.core.content.res.ResourcesCompat.getFont(this, R.font.be_vietnam_pro);
            displayFont = androidx.core.content.res.ResourcesCompat.getFont(this, R.font.cormorant_garamond_bold);
        } catch (Exception e) {
            appFont = null;
            displayFont = null;
        }

        detailScrollView = findViewById(R.id.detailScrollView);
        detailPoster = findViewById(R.id.detailPoster);
        detailBackdrop = findViewById(R.id.detailBackdrop);
        badgeQuality = findViewById(R.id.badgeQuality);
        detailTitle = findViewById(R.id.detailTitle);
        detailOriginalTitle = findViewById(R.id.detailOriginalTitle);
        detailMeta = findViewById(R.id.detailMeta);
        detailDescription = findViewById(R.id.detailDescription);
        episodesSectionHeader = findViewById(R.id.episodesSectionHeader);
        episodesLayoutContainer = findViewById(R.id.episodesLayoutContainer);
        btnFavorite = findViewById(R.id.btnFavorite);
        btnResume = findViewById(R.id.btnResume);
        detailTrailerBackdropContainer = findViewById(R.id.detailTrailerBackdropContainer);

        serverSectionTitle = findViewById(R.id.serverSectionTitle);
        serverScrollView = findViewById(R.id.serverScrollView);
        serverTabsContainer = findViewById(R.id.serverTabsContainer);

        relatedSectionTitle = findViewById(R.id.relatedSectionTitle);
        relatedScrollView = findViewById(R.id.relatedScrollView);
        relatedMoviesContainer = findViewById(R.id.relatedMoviesContainer);

        applyDisplayFont(detailTitle, false);
        applyDisplayFont(detailOriginalTitle, true);
        applyAppFont(detailMeta, true);
        applyAppFont(badgeQuality, true);
        applyAppFont(detailDescription, false);
        applyDisplayFont(episodesSectionHeader, false);
        applyAppFont(btnFavorite, true);
        applyAppFont(btnResume, true);
        applyDisplayFont((TextView) findViewById(R.id.sourceSectionTitle), false);
        applyDisplayFont(serverSectionTitle, false);
        applyDisplayFont(relatedSectionTitle, false);

        setupFocusScale(btnFavorite);
        setupFocusScale(btnResume);

        btnConfigRd = findViewById(R.id.btnConfigRd);
        if (btnConfigRd != null) {
            setupFocusScale(btnConfigRd);
        }

        btnSourceNguonC = findViewById(R.id.btnSourceNguonC);
        btnSourceKKPhim = findViewById(R.id.btnSourceKKPhim);
        btnSourceOPhim = findViewById(R.id.btnSourceOPhim);
        btnSourceVSMOV = findViewById(R.id.btnSourceVSMOV);

        if (btnSourceNguonC != null) btnSourceNguonC.setVisibility(View.VISIBLE);
        if (btnSourceKKPhim != null) btnSourceKKPhim.setVisibility(View.VISIBLE);
        if (btnSourceOPhim != null) btnSourceOPhim.setVisibility(View.GONE);
        if (btnSourceVSMOV != null) btnSourceVSMOV.setVisibility(View.VISIBLE);

        applyAppFont(btnSourceKKPhim, true);
        applyAppFont(btnSourceVSMOV, true);
        applyAppFont(btnSourceNguonC, true);

        setupFocusScale(btnSourceKKPhim);
        setupFocusScale(btnSourceVSMOV);
        setupFocusScale(btnSourceNguonC);

        if (btnSourceKKPhim != null) {
            btnSourceKKPhim.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    switchSource("kkphim");
                }
            });
        }
        if (btnSourceVSMOV != null) {
            btnSourceVSMOV.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    switchSource("vsmov");
                }
            });
        }
        if (btnSourceNguonC != null) {
            btnSourceNguonC.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    switchSource("nguonc");
                }
            });
        }

        View sourceSectionTitle = findViewById(R.id.sourceSectionTitle);
        View sourceScrollView = findViewById(R.id.sourceScrollView);
        if (sourceSectionTitle != null) sourceSectionTitle.setVisibility(View.VISIBLE);
        if (sourceScrollView != null) sourceScrollView.setVisibility(View.VISIBLE);

        if (detailPoster != null && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.LOLLIPOP) {
            detailPoster.setOutlineProvider(new android.view.ViewOutlineProvider() {
                @Override
                public void getOutline(View view, android.graphics.Outline outline) {
                    int radius = (int) android.util.TypedValue.applyDimension(
                        android.util.TypedValue.COMPLEX_UNIT_DIP, 12, getResources().getDisplayMetrics()
                    );
                    outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), radius);
                }
            });
            detailPoster.setClipToOutline(true);
        }

        setupFocusScale(btnFavorite);
        setupFocusScale(btnResume);

        btnFavorite.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                toggleFavorite();
            }
        });

        SharedPreferences prefs = getSharedPreferences("AnimeNekoPrefs", MODE_PRIVATE);
        slug = getIntent().getStringExtra("slug");
        currentSource = getIntent().getStringExtra("source");
        if (currentSource == null || currentSource.isEmpty()) {
            currentSource = prefs.getString("api_source", "kkphim");
        }
        if (!"kkphim".equals(currentSource) && !"vsmov".equals(currentSource) && !"nguonc".equals(currentSource)) {
            currentSource = "kkphim";
        }
        if (slug != null) {
            if (slug.startsWith("tmdb-") || slug.startsWith("tmdb_") || getIntent().getBooleanExtra("is_torrent", false) || "tmdb".equalsIgnoreCase(currentSource)) {
                loadTorrentDetail();
            } else {
                loadDetail(slug, currentSource, true);
            }
            checkFavoriteStatus();
        } else {
            finish();
        }
    }

    private void scrollToView(final View view) {
        if (detailScrollView == null || view == null || detailScrollView.getChildCount() == 0) return;
        try {
            android.graphics.Rect rect = new android.graphics.Rect(0, 0, view.getWidth(), view.getHeight());
            detailScrollView.offsetDescendantRectToMyCoords(view, rect);
            int offset = (int) (110 * getResources().getDisplayMetrics().density);
            int targetY = Math.max(0, rect.top - offset);
            if (detailScrollView instanceof SmoothScrollView) {
                ((SmoothScrollView) detailScrollView).smoothScrollToTargetY(targetY);
            } else {
                detailScrollView.smoothScrollTo(0, targetY);
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private void scrollHorizontalToView(final HorizontalScrollView hsv, final View view) {
        if (hsv == null || view == null || hsv.getChildCount() == 0) return;
        try {
            android.graphics.Rect rect = new android.graphics.Rect(0, 0, view.getWidth(), view.getHeight());
            hsv.offsetDescendantRectToMyCoords(view, rect);
            int leadMargin = (int) (40 * getResources().getDisplayMetrics().density);
            int targetX = Math.max(0, rect.left - leadMargin);
            if (hsv instanceof SmoothHorizontalScrollView) {
                ((SmoothHorizontalScrollView) hsv).smoothScrollToTargetX(targetX);
            } else {
                hsv.smoothScrollTo(targetX, 0);
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private static final android.view.animation.Interpolator FOCUS_INTERPOLATOR =
            new android.view.animation.PathInterpolator(0.05f, 0.7f, 0.1f, 1.0f);
    private static final android.view.animation.Interpolator SCROLL_INTERPOLATOR =
            new android.view.animation.PathInterpolator(0.2f, 0.0f, 0.0f, 1.0f);
    private android.animation.ObjectAnimator activeRelatedScrollAnim = null;

    private void setupFocusScale(final View view) {
        view.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override
            public void onFocusChange(View v, boolean hasFocus) {
                v.animate().cancel();
                View sheen = v.findViewById(R.id.posterFocusSheen);
                boolean isCard = (sheen != null);
                float targetScale = hasFocus ? (isCard ? 1.06f : 1.04f) : 1.0f;
                long duration = hasFocus ? 160L : 130L;
                v.animate().scaleX(targetScale).scaleY(targetScale)
                    .setDuration(duration)
                    .setInterpolator(FOCUS_INTERPOLATOR)
                    .start();
                if (sheen != null) {
                    sheen.animate().cancel();
                    if (hasFocus) {
                        if (sheen.getVisibility() != View.VISIBLE) {
                            sheen.setAlpha(0f);
                            sheen.setVisibility(View.VISIBLE);
                        }
                        sheen.animate().alpha(1f)
                            .setDuration(duration)
                            .setInterpolator(FOCUS_INTERPOLATOR)
                            .withEndAction(null)
                            .start();
                    } else if (sheen.getVisibility() == View.VISIBLE) {
                        sheen.animate().alpha(0f)
                            .setDuration(duration)
                            .setInterpolator(FOCUS_INTERPOLATOR)
                            .withEndAction(new Runnable() {
                                @Override
                                public void run() {
                                    if (!v.isFocused()) sheen.setVisibility(View.GONE);
                                }
                            })
                            .start();
                    }
                }
                if (hasFocus) {
                    if (v == btnFavorite || v == btnResume) {
                        if (detailScrollView != null) {
                            detailScrollView.smoothScrollTo(0, 0);
                        }
                    } else {
                        scrollToView(v);
                    }

                    // Auto horizontal scroll if view is inside any HorizontalScrollView
                    android.view.ViewParent parent = v.getParent();
                    while (parent != null) {
                        if (parent instanceof HorizontalScrollView) {
                            scrollHorizontalToView((HorizontalScrollView) parent, v);
                            break;
                        }
                        if (parent instanceof View) {
                            parent = ((View) parent).getParent();
                        } else {
                            break;
                        }
                    }
                }

                // Google TV Pill Contrast: dark text/icon on white focused pill
                if (v == btnFavorite) {
                    updateFavoriteButton();
                } else if (v == btnSourceKKPhim || v == btnSourceVSMOV || v == btnSourceNguonC) {
                    updateSourceSelectorUI();
                } else if (v == btnResume && v instanceof TextView) {
                    ((TextView) v).setTextColor(0xff111318);
                } else if (v instanceof Button) {
                    ((Button) v).setTextColor(hasFocus ? 0xff111318 : (v.isSelected() ? 0xffffffff : 0xffcbd5e1));
                }
            }
        });
    }

    private void checkFavoriteStatus() {
        SharedPreferences prefs = getSharedPreferences("AnimeNekoPrefs", MODE_PRIVATE);
        String favStr = prefs.getString("watchlist", "[]");
        try {
            JSONArray favArray = new JSONArray(favStr);
            isFavorite = false;
            for (int i = 0; i < favArray.length(); i++) {
                JSONObject item = favArray.getJSONObject(i);
                if (slug.equals(item.optString("slug"))) {
                    isFavorite = true;
                    break;
                }
            }
            updateFavoriteButton();
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private void updateFavoriteButton() {
        btnFavorite.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_favorites_sm, 0, 0, 0);
        btnFavorite.setCompoundDrawablePadding((int) (8 * getResources().getDisplayMetrics().density));
        boolean focused = btnFavorite.isFocused();
        int fgColor = (focused || isFavorite) ? 0xffe8c77b : 0xfff7f3eb;
        btnFavorite.setText(isFavorite ? "ĐÃ LƯU" : "DANH SÁCH CỦA TÔI");
        btnFavorite.setTextColor(fgColor);
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M) {
            btnFavorite.setCompoundDrawableTintList(android.content.res.ColorStateList.valueOf(fgColor));
        }
    }

    private void toggleFavorite() {
        SharedPreferences prefs = getSharedPreferences("AnimeNekoPrefs", MODE_PRIVATE);
        String favStr = prefs.getString("watchlist", "[]");
        try {
            JSONArray favArray = new JSONArray(favStr);
            JSONObject toggledItem = new JSONObject();
            toggledItem.put("slug", slug);
            toggledItem.put("name", animeName);
            toggledItem.put("thumb_url", thumbUrl);
            toggledItem.put("poster_url", thumbUrl);
            toggledItem.put("original_name", originalName);
            toggledItem.put("current_episode", currentEpisode);
            toggledItem.put("quality", quality);
            boolean isTorrentFlag = getIntent().getBooleanExtra("is_torrent", false)
                    || (slug != null && (slug.startsWith("tmdb-") || slug.startsWith("tmdb_")))
                    || "tmdb".equalsIgnoreCase(currentSource);
            if (isTorrentFlag) {
                toggledItem.put("is_torrent", true);
                toggledItem.put("source", "tmdb");
            } else {
                toggledItem.put("source", currentSource);
            }

            if (isFavorite) {
                // Remove
                JSONArray newArray = new JSONArray();
                for (int i = 0; i < favArray.length(); i++) {
                    JSONObject item = favArray.getJSONObject(i);
                    if (!slug.equals(item.optString("slug"))) {
                        newArray.put(item);
                    }
                }
                favArray = newArray;
                isFavorite = false;
                Toast.makeText(this, "Đã xóa khỏi danh sách yêu thích", Toast.LENGTH_SHORT).show();
            } else {
                // Add
                favArray.put(toggledItem);
                isFavorite = true;
                Toast.makeText(this, "Đã thêm vào danh sách yêu thích", Toast.LENGTH_SHORT).show();
            }
            prefs.edit().putString("watchlist", favArray.toString()).apply();
            FirebaseSyncManager.updateWatchlistItem(this, toggledItem, isFavorite);
            updateFavoriteButton();
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private void switchSource(String newSource) {
        if (currentSource.equals(newSource)) return;
        currentSource = newSource;
        updateSourceSelectorUI();
        loadDetail(slug, currentSource, false);
    }

    private void updateSourceSelectorUI() {
        if (btnSourceKKPhim != null) {
            boolean sel = "kkphim".equals(currentSource);
            btnSourceKKPhim.setSelected(sel);
            btnSourceKKPhim.setTextColor(btnSourceKKPhim.isFocused() ? 0xff111318 : (sel ? 0xffffffff : 0xffcbd5e1));
        }
        if (btnSourceOPhim != null) {
            btnSourceOPhim.setVisibility(View.GONE);
        }
        if (btnSourceVSMOV != null) {
            boolean sel = "vsmov".equals(currentSource);
            btnSourceVSMOV.setSelected(sel);
            btnSourceVSMOV.setTextColor(btnSourceVSMOV.isFocused() ? 0xff111318 : (sel ? 0xffffffff : 0xffcbd5e1));
        }
        if (btnSourceNguonC != null) {
            boolean sel = "nguonc".equals(currentSource);
            btnSourceNguonC.setSelected(sel);
            btnSourceNguonC.setTextColor(btnSourceNguonC.isFocused() ? 0xff111318 : (sel ? 0xffffffff : 0xffcbd5e1));
        }
    }

    private void loadTorrentDetail() {
        // 1. Hide Vietsub source switchers
        View sourceSectionTitle = findViewById(R.id.sourceSectionTitle);
        View sourceScrollView = findViewById(R.id.sourceScrollView);
        if (sourceSectionTitle != null) sourceSectionTitle.setVisibility(View.GONE);
        if (sourceScrollView != null) sourceScrollView.setVisibility(View.GONE);
        if (serverSectionTitle != null) {
            serverSectionTitle.setText("DANH SÁCH NGUỒN TORRENT (STREMIO / 4K REMUX)");
        }

        int tmdbId = getIntent().getIntExtra("tmdb_id", 0);
        boolean isTV = getIntent().getBooleanExtra("is_tv", false);
        if (tmdbId <= 0 && slug != null && (slug.startsWith("tmdb-") || slug.startsWith("tmdb_"))) {
            try {
                String[] parts = slug.replace('_', '-').split("-");
                if (parts.length >= 3) {
                    isTV = "tv".equals(parts[1]);
                    tmdbId = Integer.parseInt(parts[2]);
                }
            } catch (Exception e) {
                e.printStackTrace();
            }
        }

        final boolean finalIsTV = isTV;
        final int finalTmdbId = tmdbId;

        // For TV series, setupTvTorrentUI provides its own structured titles; for movies, show header
        if (episodesSectionHeader != null) {
            if (finalIsTV) {
                episodesSectionHeader.setVisibility(View.GONE);
            } else {
                episodesSectionHeader.setText("NGUỒN PHÁT TORRENT & REAL-DEBRID");
        episodesSectionHeader.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_bolt_sm, 0, 0, 0);
                episodesSectionHeader.setVisibility(View.VISIBLE);
            }
        }

        // Populate preliminary data from intent if available
        String mName = getIntent().getStringExtra("movie_name");
        String pUrl = getIntent().getStringExtra("poster_url");
        String overview = getIntent().getStringExtra("overview");
        String year = getIntent().getStringExtra("year");
        String vote = getIntent().getStringExtra("vote_average");

        if (mName != null && !mName.isEmpty()) {
            animeName = mName;
            detailTitle.setText(animeName);
        }
        if (pUrl != null && !pUrl.isEmpty()) {
            thumbUrl = pUrl;
            if (detailBackdrop != null) NetworkUtils.loadImage(thumbUrl, detailBackdrop);
            if (detailPoster != null) NetworkUtils.loadImage(thumbUrl, detailPoster);
        }
        if (overview != null && !overview.isEmpty()) {
            detailDescription.setText(overview);
        }
        if (year != null && !year.isEmpty()) {
            detailMeta.setText("Vietsub + Thuyết Minh  •  " + year + "  •  Torrent 4K Remux");
        }
        if (badgeQuality != null) {
            badgeQuality.setText("4K UHD");
        }

        // Early check for continue watching button from local history
        checkTorrentResumeButton("", finalIsTV);

        // Fetch full details & IMDb ID from TMDb
        if (finalTmdbId > 0) {
            TMDbUtils.fetchDetails(finalTmdbId, finalIsTV, new TMDbUtils.TMDbDetailCallback() {
                @Override
                public void onSuccess(JSONObject details) {
                    try {
                        String title = details.optString("title", details.optString("name", ""));
                        if (!title.isEmpty()) {
                            animeName = title;
                            detailTitle.setText(animeName);
                        }
                        originalName = details.optString("original_title", details.optString("original_name", ""));
                        if (!originalName.isEmpty() && !originalName.equalsIgnoreCase(animeName)) {
                            detailOriginalTitle.setText(originalName);
                            detailOriginalTitle.setVisibility(View.VISIBLE);
                        } else {
                            detailOriginalTitle.setVisibility(View.GONE);
                        }

                        String desc = details.optString("overview", "");
                        if (desc.isEmpty() && overview != null && !overview.isEmpty()) {
                            desc = overview;
                        }
                        if (!desc.isEmpty()) {
                            detailDescription.setText(desc);
                        } else {
                            detailDescription.setText("Chưa có mô tả nội dung cho phim này.");
                        }

                        String posterPath = details.optString("poster_path", "");
                        if (!posterPath.isEmpty() && !posterPath.equals("null") && posterPath.startsWith("/")) {
                            thumbUrl = TMDbUtils.IMAGE_BASE_W500 + posterPath;
                            if (detailPoster != null) NetworkUtils.loadImage(thumbUrl, detailPoster);
                        }

                        String backdropPath = details.optString("backdrop_path", "");
                        if (!backdropPath.isEmpty() && !backdropPath.equals("null") && backdropPath.startsWith("/")) {
                            String backdropUrl = TMDbUtils.IMAGE_BASE_ORIGINAL + backdropPath;
                            if (detailBackdrop != null) NetworkUtils.loadImage(backdropUrl, detailBackdrop);
                        } else if (!thumbUrl.isEmpty() && detailBackdrop != null) {
                            NetworkUtils.loadImage(thumbUrl, detailBackdrop);
                        }

                        String releaseDate = details.optString("release_date", details.optString("first_air_date", ""));
                        String rYear = releaseDate.length() >= 4 ? releaseDate.substring(0, 4) : "";
                        String tmdbTrailerKey = extractTmdbTrailerKey(details);
                        if (!tmdbTrailerKey.isEmpty()) {
                            setTrailerYoutubeId(tmdbTrailerKey);
                        }
                        int runtime = details.optInt("runtime", 0);
                        if (runtime <= 0 && finalIsTV) {
                            JSONArray epRuntimes = details.optJSONArray("episode_run_time");
                            if (epRuntimes != null && epRuntimes.length() > 0) {
                                runtime = epRuntimes.optInt(0, 0);
                            }
                        }

                        JSONArray genresArr = details.optJSONArray("genres");
                        StringBuilder genresBuilder = new StringBuilder();
                        if (genresArr != null) {
                            for (int g = 0; g < Math.min(genresArr.length(), 3); g++) {
                                JSONObject gObj = genresArr.optJSONObject(g);
                                if (gObj != null) {
                                    String gName = gObj.optString("name", "");
                                    if (!gName.isEmpty()) {
                                        if (genresBuilder.length() > 0) genresBuilder.append(" | ");
                                        genresBuilder.append(gName);
                                    }
                                }
                            }
                        }

                        String meta = "Vietsub + Lồng Tiếng" + 
                                     (!rYear.isEmpty() ? "  •  " + rYear : "") + 
                                     (runtime > 0 ? ("  •  " + runtime + " phút" + (finalIsTV ? "/tập" : "")) : "") + 
                                     (genresBuilder.length() > 0 ? "  •  " + genresBuilder.toString() : "");
                        detailMeta.setText(meta);
                        if (badgeQuality != null) {
                            badgeQuality.setText("4K UHD");
                        }

                        // Get IMDb ID from details or external_ids
                        JSONObject extIds = details.optJSONObject("external_ids");
                        String imdbId = extIds != null ? extIds.optString("imdb_id", "") : details.optString("imdb_id", "");
                        if (!imdbId.isEmpty()) {
                            currentImdbId = imdbId;
                            checkTorrentResumeButton(imdbId, finalIsTV);
                            if (finalIsTV) {
                                setupTvTorrentUI(details, imdbId, finalTmdbId);
                            } else {
                                loadTorrentStreams(imdbId, 1, 1, false);
                            }
                        } else {
                            TMDbUtils.fetchImdbId(finalTmdbId, finalIsTV, new TMDbUtils.ImdbIdCallback() {
                                @Override
                                public void onSuccess(String fetchedImdbId) {
                                    if (fetchedImdbId != null && !fetchedImdbId.isEmpty()) {
                                        currentImdbId = fetchedImdbId;
                                        checkTorrentResumeButton(fetchedImdbId, finalIsTV);
                                        if (finalIsTV) {
                                            setupTvTorrentUI(details, fetchedImdbId, finalTmdbId);
                                        } else {
                                            loadTorrentStreams(fetchedImdbId, 1, 1, false);
                                        }
                                    } else {
                                        showNoTorrentStreams();
                                    }
                                }
                                @Override
                                public void onError(Exception e) {
                                    showNoTorrentStreams();
                                }
                            });
                        }

                    } catch (Exception e) {
                        e.printStackTrace();
                    }
                }

                @Override
                public void onError(Exception e) {
                    e.printStackTrace();
                }
            });
        }
    }

    private String currentImdbId = "";

    private void checkTorrentResumeButton(final String imdbId, final boolean isTV) {
        if (btnResume == null) return;
        try {
            SharedPreferences prefs = getSharedPreferences("AnimeNekoPrefs", MODE_PRIVATE);
            String histStr = prefs.getString("history", "[]");
            JSONArray histArray = new JSONArray(histStr);
            for (int i = 0; i < histArray.length(); i++) {
                JSONObject item = histArray.getJSONObject(i);
                if (slug != null && slug.equals(item.optString("slug"))) {
                    JSONObject watchedEp = item.optJSONObject("watchedEpisode");
                    final String lastStreamUrl = watchedEp != null ? watchedEp.optString("slug", "") : "";
                    String epName = watchedEp != null ? watchedEp.optString("name", "") : item.optString("current_episode", "");
                    final int savedSeason = isTV ? item.optInt("season", 1) : 0;
                    final int savedEpisode = isTV ? item.optInt("episode", 1) : 0;
                    final String savedImdb = item.optString("imdb_id", imdbId);

                    if (isTV) {
                        selectedSeasonNumber = savedSeason > 0 ? savedSeason : 1;
                        selectedEpisodeNumber = savedEpisode > 0 ? savedEpisode : 1;
                        String displayEp = epName;
                        if (displayEp.isEmpty()) {
                            displayEp = "Tập " + selectedEpisodeNumber + (selectedSeasonNumber > 1 ? " (Mùa " + selectedSeasonNumber + ")" : "");
                        }
                        btnResume.setText("Xem tiếp " + displayEp);
                    } else {
                        btnResume.setText("Xem tiếp");
                    }

                    btnResume.setVisibility(View.VISIBLE);
                    final String finalDisplayEp = isTV ? (epName.isEmpty() ? ("Tập " + selectedEpisodeNumber) : epName) : "";
                    btnResume.setOnClickListener(new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            String targetImdb = !savedImdb.isEmpty() ? savedImdb : currentImdbId;
                            if (isTV) {
                                selectedSeasonNumber = savedSeason > 0 ? savedSeason : 1;
                                selectedEpisodeNumber = savedEpisode > 0 ? savedEpisode : 1;
                                // Update season buttons active UI state
                                for (int k = 0; k < seasonButtonViews.size(); k++) {
                                    View sv = seasonButtonViews.get(k);
                                    if (sv instanceof Button) {
                                        Button b = (Button) sv;
                                        Object tag = b.getTag();
                                        boolean isSeasonMatch = (tag instanceof Integer && (Integer) tag == selectedSeasonNumber);
                                        b.setSelected(isSeasonMatch);
                                        b.setTextColor(isSeasonMatch ? 0xffffffff : 0xff9ca3af);
                                        b.setCompoundDrawableTintList(android.content.res.ColorStateList.valueOf(isSeasonMatch ? 0xffffffff : 0xff9ca3af));
                                    }
                                }
                                // Update episode cards active UI state
                                for (int k = 0; k < episodeCardViews.size(); k++) {
                                    View c = episodeCardViews.get(k);
                                    Object tag = c.getTag();
                                    boolean isEpMatch = (tag instanceof Integer && (Integer) tag == selectedEpisodeNumber);
                                    c.setSelected(isEpMatch);
                                }
                                // Fetch and render streams for the target episode
                                loadTvTorrentStreams(targetImdb, selectedSeasonNumber, selectedEpisodeNumber);
                                if (detailScrollView != null && episodesLayoutContainer != null) {
                                    detailScrollView.smoothScrollTo(0, episodesLayoutContainer.getTop());
                                }
                            } else {
                                if (!lastStreamUrl.isEmpty()) {
                                    TorrentioUtils.TorrentStream directStream = new TorrentioUtils.TorrentStream(
                                        finalDisplayEp, "4K / 1080p", "", 999, "", "", lastStreamUrl, "Real-Debrid", true
                                    );
                                    launchTorrentPlayer(directStream, targetImdb, 0, 0);
                                } else {
                                    loadTorrentStreams(targetImdb, 0, 0, false);
                                }
                            }
                        }
                    });

                    btnResume.requestFocus();
                    return;
                }
            }
            
            // Default "Xem ngay" button if no history yet
            btnResume.setText("Xem ngay");
            btnResume.setVisibility(View.VISIBLE);
            btnResume.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    String targetImdb = !currentImdbId.isEmpty() ? currentImdbId : imdbId;
                    if (isTV) {
                        loadTvTorrentStreams(targetImdb, selectedSeasonNumber, selectedEpisodeNumber);
                    } else {
                        loadTorrentStreams(targetImdb, 0, 0, false);
                    }
                }
            });
            btnResume.requestFocus();
        } catch (Exception e) {
            e.printStackTrace();
            btnResume.setText("Xem ngay");
            btnResume.setVisibility(View.VISIBLE);
        }
    }

    private int selectedSeasonNumber = 1;
    private int selectedEpisodeNumber = 1;
    private ArrayList<View> seasonButtonViews = new ArrayList<>();
    private ArrayList<View> episodeCardViews = new ArrayList<>();
    private LinearLayout torrentEpisodesContainer;
    private LinearLayout torrentStreamsContainer;

    private void setupTvTorrentUI(final JSONObject details, final String imdbId, final int tmdbId) {
        if (episodesLayoutContainer == null) return;
        episodesLayoutContainer.removeAllViews();

        if (btnConfigRd != null) {
            btnConfigRd.setVisibility(View.VISIBLE);
            btnConfigRd.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    showRealDebridInputDialog(imdbId, selectedSeasonNumber, selectedEpisodeNumber, true);
                }
            });
        }

        // 2. Season Title & HorizontalScrollView
        JSONArray seasonsArray = details.optJSONArray("seasons");
        final ArrayList<JSONObject> validSeasons = new ArrayList<>();
        if (seasonsArray != null) {
            for (int i = 0; i < seasonsArray.length(); i++) {
                JSONObject s = seasonsArray.optJSONObject(i);
                if (s != null && s.optInt("season_number", 0) > 0) {
                    validSeasons.add(s);
                }
            }
            if (validSeasons.isEmpty() && seasonsArray.length() > 0) {
                validSeasons.add(seasonsArray.optJSONObject(0));
            }
        }

        if (!validSeasons.isEmpty()) {
            TextView seasonTitle = new TextView(this);
            seasonTitle.setText("CHỌN MÙA PHIM (SEASONS)");
            seasonTitle.setTextColor(0xffffffff);
            seasonTitle.setTextSize(14);
            applyAppFont(seasonTitle, true);
            seasonTitle.setCompoundDrawablesWithIntrinsicBounds(R.drawable.ic_layers_seasons, 0, 0, 0);
            seasonTitle.setCompoundDrawablePadding((int) (8 * getResources().getDisplayMetrics().density));
            seasonTitle.setGravity(android.view.Gravity.CENTER_VERTICAL);
            seasonTitle.setPadding(0, (int)(4 * getResources().getDisplayMetrics().density), 0, (int)(10 * getResources().getDisplayMetrics().density));
            episodesLayoutContainer.addView(seasonTitle);

            HorizontalScrollView seasonScrollView = new HorizontalScrollView(this);
            seasonScrollView.setHorizontalScrollBarEnabled(false);
            seasonScrollView.setClipChildren(false);
            seasonScrollView.setClipToPadding(false);

            final LinearLayout seasonRow = new LinearLayout(this);
            seasonRow.setOrientation(LinearLayout.HORIZONTAL);
            seasonRow.setClipChildren(false);
            seasonRow.setClipToPadding(false);

            seasonButtonViews.clear();
            for (int i = 0; i < validSeasons.size(); i++) {
                final JSONObject sObj = validSeasons.get(i);
                final int sNum = sObj.optInt("season_number", 1);
                String sName = sObj.optString("name", "Mùa " + sNum);
                int epCount = sObj.optInt("episode_count", 0);
                if (epCount > 0) sName += " (" + epCount + " tập)";

                final Button btnSeason = new Button(this);
                btnSeason.setTag(sNum);
                btnSeason.setText(sName);
                btnSeason.setTextSize(12.5f);
                applyAppFont(btnSeason, true);
                btnSeason.setMinHeight(0);
                btnSeason.setMinWidth(0);
                btnSeason.setIncludeFontPadding(false);
                btnSeason.setGravity(android.view.Gravity.CENTER);
                btnSeason.setAllCaps(false);
                btnSeason.setBackgroundResource(R.drawable.btn_tab_background);
                btnSeason.setCompoundDrawablesWithIntrinsicBounds(R.drawable.ic_movie_film, 0, 0, 0);
                btnSeason.setCompoundDrawablePadding((int) (6 * getResources().getDisplayMetrics().density));
                
                boolean isSeasonActive = (sNum == selectedSeasonNumber);
                btnSeason.setSelected(isSeasonActive);
                btnSeason.setTextColor(isSeasonActive ? 0xffffffff : 0xff9ca3af);
                btnSeason.setCompoundDrawableTintList(android.content.res.ColorStateList.valueOf(isSeasonActive ? 0xffffffff : 0xff9ca3af));
                
                int padSeasonH = (int) (18 * getResources().getDisplayMetrics().density);
                btnSeason.setPadding(padSeasonH, 0, padSeasonH, 0);
                btnSeason.setFocusable(true);
                btnSeason.setClickable(true);
                setupFocusScale(btnSeason);

                LinearLayout.LayoutParams sParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    (int) (40 * getResources().getDisplayMetrics().density)
                );
                sParams.setMargins(0, 0, (int)(12 * getResources().getDisplayMetrics().density), (int)(14 * getResources().getDisplayMetrics().density));
                btnSeason.setLayoutParams(sParams);

                btnSeason.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        selectedSeasonNumber = sNum;
                        selectedEpisodeNumber = 1;
                        for (int k = 0; k < seasonButtonViews.size(); k++) {
                            View sv = seasonButtonViews.get(k);
                            if (sv instanceof Button) {
                                Button b = (Button) sv;
                                Object tag = b.getTag();
                                boolean match = (tag instanceof Integer && (Integer) tag == sNum);
                                b.setSelected(match);
                                b.setTextColor(match ? 0xffffffff : 0xff9ca3af);
                                b.setCompoundDrawableTintList(android.content.res.ColorStateList.valueOf(match ? 0xffffffff : 0xff9ca3af));
                            }
                        }
                        loadTvEpisodesRow(tmdbId, sNum, imdbId);
                    }
                });

                seasonButtonViews.add(btnSeason);
                seasonRow.addView(btnSeason);
            }

            seasonScrollView.addView(seasonRow);
            episodesLayoutContainer.addView(seasonScrollView);
        }

        // 3. Episodes Section (Title + HorizontalScrollView for episode preview cards)
        TextView epSectionTitle = new TextView(this);
        epSectionTitle.setText("DANH SÁCH TẬP (EPISODES & PREVIEW)");
        epSectionTitle.setTextColor(0xffffffff);
        epSectionTitle.setTextSize(14);
        applyAppFont(epSectionTitle, true);
        epSectionTitle.setCompoundDrawablesWithIntrinsicBounds(R.drawable.ic_movie_film, 0, 0, 0);
        epSectionTitle.setCompoundDrawablePadding((int) (8 * getResources().getDisplayMetrics().density));
        epSectionTitle.setGravity(android.view.Gravity.CENTER_VERTICAL);
        epSectionTitle.setPadding(0, (int)(6 * getResources().getDisplayMetrics().density), 0, (int)(10 * getResources().getDisplayMetrics().density));
        episodesLayoutContainer.addView(epSectionTitle);

        HorizontalScrollView epScrollView = new HorizontalScrollView(this);
        epScrollView.setHorizontalScrollBarEnabled(false);
        epScrollView.setClipChildren(false);
        epScrollView.setClipToPadding(false);

        torrentEpisodesContainer = new LinearLayout(this);
        torrentEpisodesContainer.setOrientation(LinearLayout.HORIZONTAL);
        torrentEpisodesContainer.setClipChildren(false);
        torrentEpisodesContainer.setClipToPadding(false);
        epScrollView.addView(torrentEpisodesContainer);
        episodesLayoutContainer.addView(epScrollView);

        // 4. Torrent Streams Section (Header + Container for torrent streams of selected episode)
        TextView streamSectionTitle = new TextView(this);
        streamSectionTitle.setText("NGUỒN PHÁT TORRENT & REAL-DEBRID");
        streamSectionTitle.setTextColor(0xff38bdf8);
        streamSectionTitle.setTextSize(14);
        applyAppFont(streamSectionTitle, true);
        streamSectionTitle.setCompoundDrawablesWithIntrinsicBounds(R.drawable.ic_torrent_magnet, 0, 0, 0);
        streamSectionTitle.setCompoundDrawablePadding((int) (8 * getResources().getDisplayMetrics().density));
        streamSectionTitle.setGravity(android.view.Gravity.CENTER_VERTICAL);
        streamSectionTitle.setPadding(0, (int)(16 * getResources().getDisplayMetrics().density), 0, (int)(10 * getResources().getDisplayMetrics().density));
        episodesLayoutContainer.addView(streamSectionTitle);

        torrentStreamsContainer = new LinearLayout(this);
        torrentStreamsContainer.setOrientation(LinearLayout.VERTICAL);
        torrentStreamsContainer.setClipChildren(false);
        torrentStreamsContainer.setClipToPadding(false);
        episodesLayoutContainer.addView(torrentStreamsContainer);

        // Load active Season episodes & streams
        int initialSeason = selectedSeasonNumber;
        if (initialSeason <= 0) {
            initialSeason = validSeasons.isEmpty() ? 1 : validSeasons.get(0).optInt("season_number", 1);
            selectedSeasonNumber = initialSeason;
        }
        if (selectedEpisodeNumber <= 0) {
            selectedEpisodeNumber = 1;
        }
        loadTvEpisodesRow(tmdbId, initialSeason, imdbId);
    }

    private void loadTvEpisodesRow(final int tmdbId, final int seasonNumber, final String imdbId) {
        if (torrentEpisodesContainer == null) return;
        torrentEpisodesContainer.removeAllViews();

        TextView tvLoading = new TextView(this);
        tvLoading.setText("Đang tải danh sách tập mùa " + seasonNumber + " từ TMDb...");
        tvLoading.setTextColor(0xff9ca3af);
        tvLoading.setTextSize(12);
        applyAppFont(tvLoading, false);
        tvLoading.setPadding(16, 16, 16, 16);
        torrentEpisodesContainer.addView(tvLoading);

        TMDbUtils.fetchSeasonEpisodes(tmdbId, seasonNumber, new TMDbUtils.TMDbDetailCallback() {
            @Override
            public void onSuccess(JSONObject seasonObj) {
                if (torrentEpisodesContainer == null) return;
                torrentEpisodesContainer.removeAllViews();

                JSONArray eps = seasonObj.optJSONArray("episodes");
                if (eps == null || eps.length() == 0) {
                    TextView tvNone = new TextView(DetailActivity.this);
                    tvNone.setText("Chưa có dữ liệu tập cho mùa này.");
                    tvNone.setTextColor(0xff9ca3af);
                    applyAppFont(tvNone, false);
                    torrentEpisodesContainer.addView(tvNone);
                    return;
                }

                episodeCardViews.clear();
                for (int i = 0; i < eps.length(); i++) {
                    final JSONObject ep = eps.optJSONObject(i);
                    if (ep == null) continue;

                    final int epNum = ep.optInt("episode_number", i + 1);
                    final String epName = ep.optString("name", "Tập " + epNum);
                    String stillPath = ep.optString("still_path", "");
                    if (stillPath.equals("null") || !stillPath.startsWith("/")) {
                        stillPath = "";
                    }
                    final String epThumb = !stillPath.isEmpty() ? (TMDbUtils.IMAGE_BASE_W500 + stillPath) : thumbUrl;

                    // Episode Card
                    final LinearLayout epCard = new LinearLayout(DetailActivity.this);
                    epCard.setTag(epNum);
                    epCard.setOrientation(LinearLayout.VERTICAL);
                    epCard.setBackgroundResource(R.drawable.movie_card_background);
                    boolean isEpActive = (epNum == selectedEpisodeNumber);
                    epCard.setSelected(isEpActive);
                    epCard.setPadding(
                        (int)(8 * getResources().getDisplayMetrics().density),
                        (int)(8 * getResources().getDisplayMetrics().density),
                        (int)(8 * getResources().getDisplayMetrics().density),
                        (int)(8 * getResources().getDisplayMetrics().density)
                    );

                    LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(
                        (int) (220 * getResources().getDisplayMetrics().density),
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    );
                    cardLp.setMargins(0, 0, (int)(14 * getResources().getDisplayMetrics().density), (int)(10 * getResources().getDisplayMetrics().density));
                    epCard.setLayoutParams(cardLp);

                    // 16:9 Thumbnail FrameLayout
                    FrameLayout imgFrame = new FrameLayout(DetailActivity.this);
                    FrameLayout.LayoutParams frameLp = new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        (int) (124 * getResources().getDisplayMetrics().density)
                    );
                    imgFrame.setLayoutParams(frameLp);

                    ImageView ivStill = new ImageView(DetailActivity.this);
                    ivStill.setLayoutParams(new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
                    ivStill.setScaleType(ImageView.ScaleType.CENTER_CROP);
                    NetworkUtils.loadImage(epThumb, ivStill);
                    imgFrame.addView(ivStill);

                    epCard.addView(imgFrame);

                    // Title
                    TextView txtTitle = new TextView(DetailActivity.this);
                    txtTitle.setText(epNum + ". " + epName);
                    txtTitle.setTextColor(0xffffffff);
                    txtTitle.setTextSize(12);
                    applyAppFont(txtTitle, true);
                    txtTitle.setMaxLines(1);
                    txtTitle.setEllipsize(android.text.TextUtils.TruncateAt.END);
                    txtTitle.setPadding(0, (int)(6 * getResources().getDisplayMetrics().density), 0, 0);
                    epCard.addView(txtTitle);

                    epCard.setFocusable(true);
                    epCard.setClickable(true);
                    setupFocusScale(epCard);

                    epCard.setOnClickListener(new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            selectedEpisodeNumber = epNum;
                            for (int k = 0; k < episodeCardViews.size(); k++) {
                                View c = episodeCardViews.get(k);
                                Object tag = c.getTag();
                                boolean isMatch = (tag instanceof Integer && (Integer) tag == epNum);
                                c.setSelected(isMatch);
                            }
                            loadTvTorrentStreams(imdbId, seasonNumber, epNum);
                        }
                    });

                    episodeCardViews.add(epCard);
                    torrentEpisodesContainer.addView(epCard);
                }

                // Active selector: Mark the card matching selectedEpisodeNumber as active
                int activeIndex = -1;
                for (int k = 0; k < episodeCardViews.size(); k++) {
                    View c = episodeCardViews.get(k);
                    Object tag = c.getTag();
                    boolean isMatch = (tag instanceof Integer && (Integer) tag == selectedEpisodeNumber);
                    c.setSelected(isMatch);
                    if (isMatch) activeIndex = k;
                }
                if (activeIndex == -1 && !episodeCardViews.isEmpty()) {
                    episodeCardViews.get(0).setSelected(true);
                    selectedEpisodeNumber = 1;
                }
                loadTvTorrentStreams(imdbId, seasonNumber, selectedEpisodeNumber);
            }

            @Override
            public void onError(Exception e) {
                if (torrentEpisodesContainer != null) {
                    torrentEpisodesContainer.removeAllViews();
                    TextView tvErr = new TextView(DetailActivity.this);
                    tvErr.setText("Không thể tải danh sách tập TMDb: " + e.getMessage());
                    tvErr.setTextColor(0xffef4444);
                    applyAppFont(tvErr, false);
                    torrentEpisodesContainer.addView(tvErr);
                }
            }
        });
    }

    private static class ViMatchInfo {
        boolean hasInternalVi;
        String badgeText;
        int badgeColor;
        int badgeBgColor;
    }

    private ViMatchInfo checkVietnameseMatch(TorrentioUtils.TorrentStream s) {
        ViMatchInfo info = new ViMatchInfo();
        String titleUpper = (s.title + " " + s.source + " " + s.quality).toUpperCase();

        // Torrent with internal audio/sub (thuyết minh, lồng tiếng, vietsub)
        if (titleUpper.contains("VIE") || titleUpper.contains("VIETSUB") || titleUpper.contains("THUYETMINH") ||
            titleUpper.contains("THUYET MINH") || titleUpper.contains("LONGTIENG") || titleUpper.contains("LỒNG TIẾNG") ||
            titleUpper.contains("VIET") || titleUpper.contains(".VN") || titleUpper.contains("MULTI-AUDIO")) {
            info.hasInternalVi = true;
            info.badgeText = "SẴN THUYẾT MINH / SUB";
            info.badgeColor = 0xffe8c77b; // Emerald green
            info.badgeBgColor = 0x25d4a853;
            return info;
        }

        return null;
    }

    private View createTorrentStreamCard(final TorrentioUtils.TorrentStream s, final String imdbId, final int season, final int episode) {
        final LinearLayout card = new LinearLayout(DetailActivity.this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundResource(R.drawable.movie_card_background);
        int pad = (int) (12 * getResources().getDisplayMetrics().density);
        card.setPadding(pad, pad, pad, pad);

        // Thiết kế thẻ hình chữ nhật ngang chuẩn (230dp x 112dp)
        int cardWidth = (int) (230 * getResources().getDisplayMetrics().density);
        int cardHeight = (int) (112 * getResources().getDisplayMetrics().density);
        LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(cardWidth, cardHeight);
        cardParams.setMargins(0, 0, (int) (12 * getResources().getDisplayMetrics().density), (int) (10 * getResources().getDisplayMetrics().density));
        card.setLayoutParams(cardParams);

        // 1. Top Badges Row (Chất lượng & Nguồn RD / Vietsub)
        LinearLayout topRow = new LinearLayout(DetailActivity.this);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(android.view.Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams topRowParams = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        topRow.setLayoutParams(topRowParams);

        // Quality Badge (1080p, 4K, 720p...)
        TextView qBadge = new TextView(DetailActivity.this);
        String qText = s.quality != null && !s.quality.isEmpty() ? s.quality : "HD";
        qBadge.setText(qText);
        qBadge.setTextColor(0xffe8c77b); // Emerald
        qBadge.setTextSize(10.5f);
        applyAppFont(qBadge, true);
        android.graphics.drawable.GradientDrawable qBg = new android.graphics.drawable.GradientDrawable();
        qBg.setColor(0x20d4a853);
        qBg.setCornerRadius(4 * getResources().getDisplayMetrics().density);
        qBg.setStroke((int) (1 * getResources().getDisplayMetrics().density), 0xffe8c77b);
        qBadge.setBackground(qBg);
        int pLR = (int) (7 * getResources().getDisplayMetrics().density);
        int pTB = (int) (2.5f * getResources().getDisplayMetrics().density);
        qBadge.setPadding(pLR, pTB, pLR, pTB);
        topRow.addView(qBadge);

        // Codec compatibility warning badge (AV1, DV without TV support)
        String codecWarning = DeviceCodecUtils.getCodecWarning(s.title);
        if (codecWarning != null) {
            TextView warnBadge = new TextView(DetailActivity.this);
            warnBadge.setText(codecWarning);
            warnBadge.setTextColor(0xffffa116);
            warnBadge.setTextSize(9.5f);
            applyAppFont(warnBadge, true);
            android.graphics.drawable.GradientDrawable wBg = new android.graphics.drawable.GradientDrawable();
            wBg.setColor(0x20ffa116);
            wBg.setCornerRadius(4 * getResources().getDisplayMetrics().density);
            wBg.setStroke((int) (1 * getResources().getDisplayMetrics().density), 0xffffa116);
            warnBadge.setBackground(wBg);
            warnBadge.setPadding(pLR, pTB, pLR, pTB);
            LinearLayout.LayoutParams wLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            wLp.setMargins((int) (6 * getResources().getDisplayMetrics().density), 0, 0, 0);
            warnBadge.setLayoutParams(wLp);
            topRow.addView(warnBadge);
        }

        // Spacer
        View spacer = new View(DetailActivity.this);
        LinearLayout.LayoutParams spLp = new LinearLayout.LayoutParams(0, 1, 1f);
        spacer.setLayoutParams(spLp);
        topRow.addView(spacer);

        // Provider Badge (RD+ Cached / RD Uncached / Vietsub)
        ViMatchInfo viInfo = checkVietnameseMatch(s);
        TextView rightBadge = new TextView(DetailActivity.this);
        if (viInfo != null) {
            rightBadge.setText("VN SUB");
            rightBadge.setTextColor(0xff38bdf8);
            android.graphics.drawable.GradientDrawable rBg = new android.graphics.drawable.GradientDrawable();
            rBg.setColor(0x2038bdf8);
            rBg.setCornerRadius(4 * getResources().getDisplayMetrics().density);
            rBg.setStroke((int) (1 * getResources().getDisplayMetrics().density), 0xff38bdf8);
            rightBadge.setBackground(rBg);
        } else if (s.isRdCached) {
            rightBadge.setText("RD+");
            rightBadge.setTextColor(0xffe8c77b); // Emerald Green for instant cached streams
            android.graphics.drawable.GradientDrawable rBg = new android.graphics.drawable.GradientDrawable();
            rBg.setColor(0x25d4a853);
            rBg.setCornerRadius(4 * getResources().getDisplayMetrics().density);
            rBg.setStroke((int) (1 * getResources().getDisplayMetrics().density), 0xffe8c77b);
            rightBadge.setBackground(rBg);
        } else if (s.isRealDebrid) {
            rightBadge.setText("RD");
            rightBadge.setTextColor(0xfff5c518); // Gold for uncached RD streams
            android.graphics.drawable.GradientDrawable rBg = new android.graphics.drawable.GradientDrawable();
            rBg.setColor(0x20f5c518);
            rBg.setCornerRadius(4 * getResources().getDisplayMetrics().density);
            rBg.setStroke((int) (1 * getResources().getDisplayMetrics().density), 0xfff5c518);
            rightBadge.setBackground(rBg);
        } else {
            rightBadge.setText("P2P");
            rightBadge.setTextColor(0xff9ca3af);
            android.graphics.drawable.GradientDrawable rBg = new android.graphics.drawable.GradientDrawable();
            rBg.setColor(0x209ca3af);
            rBg.setCornerRadius(4 * getResources().getDisplayMetrics().density);
            rightBadge.setBackground(rBg);
        }
        rightBadge.setTextSize(10.5f);
        applyAppFont(rightBadge, true);
        rightBadge.setPadding(pLR, pTB, pLR, pTB);
        topRow.addView(rightBadge);

        card.addView(topRow);

        // 2. Center: Release Title with MARQUEE effect
        final TextView titleView = new TextView(DetailActivity.this);
        String displayReleaseTitle = s.title;
        if (season > 0 && episode > 0 && !displayReleaseTitle.toLowerCase().contains("tập " + episode) && !displayReleaseTitle.toLowerCase().contains("e" + (episode < 10 ? "0" + episode : episode))) {
            displayReleaseTitle = "Tập " + episode + " • " + displayReleaseTitle;
        }
        titleView.setText(displayReleaseTitle);
        titleView.setTextColor(0xffffffff);
        titleView.setTextSize(12f);
        applyAppFont(titleView, true);
        titleView.setSingleLine(true);
        titleView.setEllipsize(android.text.TextUtils.TruncateAt.MARQUEE);
        titleView.setMarqueeRepeatLimit(-1);
        titleView.setHorizontallyScrolling(true);
        titleView.setFocusable(false);
        titleView.setSelected(true);
        titleView.setGravity(android.view.Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 
            0,
            1.0f
        );
        titleParams.setMargins(0, (int) (6 * getResources().getDisplayMetrics().density), 0, (int) (6 * getResources().getDisplayMetrics().density));
        titleView.setLayoutParams(titleParams);
        card.addView(titleView);

        // 3. Bottom info (Dung lượng & Nguồn)
        LinearLayout bottomRow = new LinearLayout(DetailActivity.this);
        bottomRow.setOrientation(LinearLayout.HORIZONTAL);
        bottomRow.setGravity(android.view.Gravity.CENTER_VERTICAL);
        bottomRow.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView sizeView = new TextView(DetailActivity.this);
        sizeView.setText(!s.size.isEmpty() ? s.size : (s.source != null ? s.source : ""));
        sizeView.setTextColor(0xff9ca3af);
        sizeView.setTextSize(10.5f);
        applyAppFont(sizeView, false);
        sizeView.setMaxLines(1);
        bottomRow.addView(sizeView);

        if (!s.isRealDebrid && s.seeders > 0) {
            View bSpacer = new View(DetailActivity.this);
            bSpacer.setLayoutParams(new LinearLayout.LayoutParams(0, 1, 1f));
            bottomRow.addView(bSpacer);

            TextView speedView = new TextView(DetailActivity.this);
            speedView.setText(s.seeders + " seeds");
            speedView.setTextColor(0xff9ca3af);
            speedView.setTextSize(10.5f);
            applyAppFont(speedView, true);
            speedView.setMaxLines(1);
            bottomRow.addView(speedView);
        }

        card.addView(bottomRow);

        card.setFocusable(true);
        card.setClickable(true);

        card.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override
            public void onFocusChange(View v, boolean hasFocus) {
                titleView.setSelected(true);
                if (hasFocus) {
                    v.animate().scaleX(1.05f).scaleY(1.05f)
                        .setDuration(200)
                        .setInterpolator(new android.view.animation.DecelerateInterpolator(1.5f))
                        .start();
                } else {
                    v.animate().scaleX(1.0f).scaleY(1.0f)
                        .setDuration(200)
                        .setInterpolator(new android.view.animation.DecelerateInterpolator(1.5f))
                        .start();
                }
            }
        });

        card.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                launchTorrentPlayer(s, imdbId, season, episode);
            }
        });

        return card;
    }

    private void loadTvTorrentStreams(final String imdbId, final int season, final int episode) {
        if (torrentStreamsContainer == null) return;
        torrentStreamsContainer.removeAllViews();

        SharedPreferences prefs = getSharedPreferences("AnimeNekoPrefs", MODE_PRIVATE);
        final String rdApiKey = prefs.getString("rd_api_key", TorrentioUtils.DEFAULT_RD_KEY);

        TextView loadingTv = new TextView(this);
        String notice = "Đang quét nguồn Real-Debrid Mùa " + season + " Tập " + episode + "...";
        loadingTv.setText(notice);
        loadingTv.setTextColor(0xff38bdf8);
        loadingTv.setTextSize(13);
        applyAppFont(loadingTv, true);
        loadingTv.setPadding(16, 12, 16, 12);
        torrentStreamsContainer.addView(loadingTv);

        renderTvTorrentStreams(imdbId, season, episode, rdApiKey);
    }

    private void renderTvTorrentStreams(final String imdbId, final int season, final int episode, final String rdApiKey) {
        TorrentioUtils.fetchStreams(imdbId, season, episode, true, rdApiKey, new TorrentioUtils.TorrentCallback() {
            @Override
            public void onSuccess(final ArrayList<TorrentioUtils.TorrentStream> streams) {
                if (torrentStreamsContainer == null) return;
                torrentStreamsContainer.removeAllViews();

                if (streams.isEmpty()) {
                    TextView tvNone = new TextView(DetailActivity.this);
                    tvNone.setText("Chưa tìm thấy nguồn torrent cho Mùa " + season + " Tập " + episode);
                    tvNone.setTextColor(0xff9ca3af);
                    tvNone.setTextSize(13);
                    applyAppFont(tvNone, false);
                    tvNone.setPadding(16, 12, 16, 12);
                    torrentStreamsContainer.addView(tvNone);
                    return;
                }

                // Sort streams prioritizing Vietnamese audio and hardware compatibility
                java.util.Collections.sort(streams, new java.util.Comparator<TorrentioUtils.TorrentStream>() {
                    @Override
                    public int compare(TorrentioUtils.TorrentStream a, TorrentioUtils.TorrentStream b) {
                        ViMatchInfo matchA = checkVietnameseMatch(a);
                        ViMatchInfo matchB = checkVietnameseMatch(b);
                        int scoreA = DeviceCodecUtils.getHardwareCompatibilityScore(a.title);
                        int scoreB = DeviceCodecUtils.getHardwareCompatibilityScore(b.title);
                        if (matchA != null && matchA.hasInternalVi) scoreA += 100;
                        if (matchB != null && matchB.hasInternalVi) scoreB += 100;
                        if (a.isRealDebrid) scoreA += 30;
                        if (b.isRealDebrid) scoreB += 30;
                        return Integer.compare(scoreB, scoreA);
                    }
                });

                HorizontalScrollView horizontalScrollView = new HorizontalScrollView(DetailActivity.this);
                horizontalScrollView.setHorizontalScrollBarEnabled(false);
                horizontalScrollView.setClipChildren(false);
                horizontalScrollView.setClipToPadding(false);

                LinearLayout torrentRow = new LinearLayout(DetailActivity.this);
                torrentRow.setOrientation(LinearLayout.HORIZONTAL);
                torrentRow.setClipChildren(false);
                torrentRow.setClipToPadding(false);

                for (int i = 0; i < streams.size(); i++) {
                    final TorrentioUtils.TorrentStream s = streams.get(i);
                    View card = createTorrentStreamCard(s, imdbId, season, episode);
                    torrentRow.addView(card);
                }

                horizontalScrollView.addView(torrentRow);
                torrentStreamsContainer.addView(horizontalScrollView);

                if (torrentRow.getChildCount() > 0) {
                    torrentRow.getChildAt(0).requestFocus();
                }
            }

            @Override
            public void onError(Exception e) {
                if (torrentStreamsContainer != null) {
                    torrentStreamsContainer.removeAllViews();
                    TextView tvErr = new TextView(DetailActivity.this);
                    tvErr.setText("Lỗi quét nguồn torrent: " + e.getMessage());
                    tvErr.setTextColor(0xffef4444);
                    applyAppFont(tvErr, false);
                    torrentStreamsContainer.addView(tvErr);
                }
            }
        });
    }

    private void showNoTorrentStreams() {
        if (episodesLayoutContainer != null) {
            episodesLayoutContainer.removeAllViews();
            TextView tv = new TextView(this);
            tv.setText("Chưa tìm thấy nguồn torrent khả dụng cho phim này.");
            tv.setTextColor(0xff9ca3af);
            tv.setTextSize(14);
            applyAppFont(tv, false);
            tv.setPadding(16, 16, 16, 16);
            episodesLayoutContainer.addView(tv);
        }
    }

    private void loadTorrentStreams(final String imdbId, final int season, final int episode, final boolean isTV) {
        SharedPreferences prefs = getSharedPreferences("AnimeNekoPrefs", MODE_PRIVATE);
        final String rdApiKey = prefs.getString("rd_api_key", TorrentioUtils.DEFAULT_RD_KEY);

        if (episodesLayoutContainer != null) {
            episodesLayoutContainer.removeAllViews();
            TextView loadingTv = new TextView(this);
            String notice = "Đang quét nguồn Real-Debrid 4K cho IMDb: " + imdbId + "...";
            loadingTv.setText(notice);
            loadingTv.setTextColor(0xff38bdf8);
            loadingTv.setTextSize(14);
            applyAppFont(loadingTv, true);
            loadingTv.setPadding(16, 16, 16, 16);
            episodesLayoutContainer.addView(loadingTv);
        }

        renderMovieTorrentStreams(imdbId, season, episode, isTV, rdApiKey);
    }

    private void renderMovieTorrentStreams(final String imdbId, final int season, final int episode, final boolean isTV, final String rdApiKey) {
        TorrentioUtils.fetchStreams(imdbId, season, episode, isTV, rdApiKey, new TorrentioUtils.TorrentCallback() {
            @Override
            public void onSuccess(final ArrayList<TorrentioUtils.TorrentStream> streams) {
                if (episodesLayoutContainer == null) return;
                episodesLayoutContainer.removeAllViews();

                if (btnConfigRd != null) {
                    btnConfigRd.setVisibility(View.VISIBLE);
                    btnConfigRd.setOnClickListener(new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            showRealDebridInputDialog(imdbId, season, episode, isTV);
                        }
                    });
                }

                if (streams.isEmpty()) {
                    showNoTorrentStreams();
                    return;
                }

                // Sort streams prioritizing Vietnamese audio and hardware compatibility
                java.util.Collections.sort(streams, new java.util.Comparator<TorrentioUtils.TorrentStream>() {
                    @Override
                    public int compare(TorrentioUtils.TorrentStream a, TorrentioUtils.TorrentStream b) {
                        ViMatchInfo matchA = checkVietnameseMatch(a);
                        ViMatchInfo matchB = checkVietnameseMatch(b);
                        int scoreA = DeviceCodecUtils.getHardwareCompatibilityScore(a.title);
                        int scoreB = DeviceCodecUtils.getHardwareCompatibilityScore(b.title);
                        if (matchA != null && matchA.hasInternalVi) scoreA += 100;
                        if (matchB != null && matchB.hasInternalVi) scoreB += 100;
                        if (a.isRealDebrid) scoreA += 30;
                        if (b.isRealDebrid) scoreB += 30;
                        return Integer.compare(scoreB, scoreA);
                    }
                });

                HorizontalScrollView horizontalScrollView = new HorizontalScrollView(DetailActivity.this);
                horizontalScrollView.setHorizontalScrollBarEnabled(false);
                horizontalScrollView.setClipChildren(false);
                horizontalScrollView.setClipToPadding(false);

                LinearLayout torrentRow = new LinearLayout(DetailActivity.this);
                torrentRow.setOrientation(LinearLayout.HORIZONTAL);
                torrentRow.setClipChildren(false);
                torrentRow.setClipToPadding(false);

                for (int i = 0; i < streams.size(); i++) {
                    final TorrentioUtils.TorrentStream s = streams.get(i);
                    View card = createTorrentStreamCard(s, imdbId, season, episode);
                    torrentRow.addView(card);
                }

                horizontalScrollView.addView(torrentRow);
                episodesLayoutContainer.addView(horizontalScrollView);

                if (torrentRow.getChildCount() > 0) {
                    torrentRow.getChildAt(0).requestFocus();
                }
            }

            @Override
            public void onError(Exception e) {
                showNoTorrentStreams();
            }
        });
    }

    private void showRealDebridInputDialog(final String imdbId, final int season, final int episode, final boolean isTV) {
        final EditText input = new EditText(this);
        input.setHint("Nhập API Token Real-Debrid...");
        input.setTextColor(0xffffffff);
        input.setHintTextColor(0xff9ca3af);
        SharedPreferences prefs = getSharedPreferences("AnimeNekoPrefs", MODE_PRIVATE);
        input.setText(prefs.getString("rd_api_key", TorrentioUtils.DEFAULT_RD_KEY));

        new android.app.AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("CẤU HÌNH REAL-DEBRID")
            .setMessage("API Key Real-Debrid đã được cài sẵn để stream 4K Remux tốc độ cao. Bạn có thể đổi sang Key cá nhân hoặc bấm 'MẶC ĐỊNH' để khôi phục.")
            .setView(input)
            .setPositiveButton("LƯU KEY MỚI", new android.content.DialogInterface.OnClickListener() {
                @Override
                public void onClick(android.content.DialogInterface dialog, int which) {
                    String token = input.getText().toString().trim();
                    if (token.isEmpty()) token = TorrentioUtils.DEFAULT_RD_KEY;
                    getSharedPreferences("AnimeNekoPrefs", MODE_PRIVATE)
                        .edit().putString("rd_api_key", token).apply();
                    Toast.makeText(DetailActivity.this, "Đã lưu API Key Real-Debrid!", Toast.LENGTH_SHORT).show();
                    if (isTV) {
                        loadTvTorrentStreams(imdbId, season, episode);
                    } else {
                        loadTorrentStreams(imdbId, season, episode, false);
                    }
                }
            })
            .setNegativeButton("MẶC ĐỊNH", new android.content.DialogInterface.OnClickListener() {
                @Override
                public void onClick(android.content.DialogInterface dialog, int which) {
                    getSharedPreferences("AnimeNekoPrefs", MODE_PRIVATE)
                        .edit().putString("rd_api_key", TorrentioUtils.DEFAULT_RD_KEY).apply();
                    Toast.makeText(DetailActivity.this, "Đã khôi phục API Key mặc định!", Toast.LENGTH_SHORT).show();
                    if (isTV) {
                        loadTvTorrentStreams(imdbId, season, episode);
                    } else {
                        loadTorrentStreams(imdbId, season, episode, false);
                    }
                }
            })
            .setNeutralButton("ĐÓNG", null)
            .show();
    }

    private void launchTorrentPlayer(TorrentioUtils.TorrentStream stream, String targetImdbId, int season, int episode) {
        Intent intent = new Intent(DetailActivity.this, PlayerActivity.class);
        intent.putExtra("animeName", animeName);
        intent.putExtra("animeOriginalTitle", originalName);
        intent.putExtra("animeThumb", thumbUrl);
        intent.putExtra("animeSlug", slug);
        intent.putExtra("source", "tmdb");
        intent.putExtra("season", season);
        intent.putExtra("episode", episode);
        intent.putExtra("isTV", season > 0 && episode > 0);
        String finalImdb = (targetImdbId != null && !targetImdbId.isEmpty()) ? targetImdbId : currentImdbId;
        intent.putExtra("imdbId", finalImdb);

        ArrayList<String> embeds = new ArrayList<>();
        ArrayList<String> names = new ArrayList<>();

        String playTarget = (stream.streamUrl != null && !stream.streamUrl.isEmpty()) ? stream.streamUrl : stream.magnetUri;
        embeds.add(playTarget);

        String epLabel;
        if (season > 0 && episode > 0) {
            epLabel = "Tập " + episode + (season > 1 ? " (Mùa " + season + ")" : "");
        } else {
            epLabel = stream.quality;
        }
        names.add(epLabel);

        intent.putStringArrayListExtra("embeds", embeds);
        intent.putStringArrayListExtra("names", names);
        intent.putExtra("currentEpisode", epLabel);
        intent.putExtra("quality", stream.quality);
        intent.putExtra("currentIndex", 0);
        intent.putExtra("is_torrent", true);
        intent.putExtra("torrentTitle", stream.title);

        startActivity(intent);
        overridePendingTransition(R.anim.fade_in, R.anim.fade_out);
    }

    private void loadDetail(final String targetSlug, final String source, final boolean allowFallback) {
        String checkedSource = source;
        if (!"kkphim".equals(checkedSource) && !"vsmov".equals(checkedSource) && !"nguonc".equals(checkedSource)) {
            checkedSource = "kkphim";
        }
        final String activeSource = checkedSource;
        currentSource = activeSource;
        updateSourceSelectorUI();

        String url;
        if ("vsmov".equals(currentSource)) {
            url = "https://vsmov.com/api/phim/" + targetSlug;
        } else if ("nguonc".equals(currentSource)) {
            url = "https://phim.nguonc.com/api/film/" + targetSlug;
        } else {
            url = "https://phimapi.com/phim/" + targetSlug;
        }

        NetworkUtils.fetchJson(url, new NetworkUtils.Callback<String>() {
            @Override
            public void onSuccess(String result) {
                try {
                    JSONObject root = new JSONObject(result);
                    if (!root.has("movie")) {
                        throw new Exception("No movie content");
                    }
                    JSONObject movie = root.getJSONObject("movie");

                    if (movie.has("name")) {
                        animeName = movie.optString("name", "");
                    } else if (movie.has("title")) {
                        animeName = movie.optString("title", "");
                    } else {
                        animeName = targetSlug;
                    }

                    String poster = movie.optString("poster_url", "");
                    String thumb = movie.optString("thumb_url", "");
                    if (!poster.isEmpty() && !poster.startsWith("http")) {
                        if ("kkphim".equals(activeSource)) {
                            poster = "https://images.phimapi.com/uploads/movies/" + poster;
                        } else if ("vsmov".equals(activeSource)) {
                            poster = "https://nguon.vsphim.com/storage/images/" + poster;
                        } else {
                            poster = "https://img.ophim.live/uploads/movies/" + poster;
                        }
                    }
                    if (!thumb.isEmpty() && !thumb.startsWith("http")) {
                        if ("kkphim".equals(activeSource)) {
                            thumb = "https://images.phimapi.com/uploads/movies/" + thumb;
                        } else if ("vsmov".equals(activeSource)) {
                            thumb = "https://nguon.vsphim.com/storage/images/" + thumb;
                        } else {
                            thumb = "https://img.ophim.live/uploads/movies/" + thumb;
                        }
                    }

                    if ("vsmov".equals(activeSource)) {
                        // VSMOV uses thumb_url for 2:3 portrait poster and poster_url for 16:9 landscape backdrop
                        thumbUrl = !thumb.isEmpty() ? thumb : poster;
                        String targetBackdrop = !poster.isEmpty() ? poster : thumbUrl;
                        if (detailBackdrop != null && !targetBackdrop.isEmpty()) {
                            NetworkUtils.loadImage(targetBackdrop, detailBackdrop, 640, 360);
                        }
                        if (detailPoster != null && !thumbUrl.isEmpty()) {
                            NetworkUtils.loadImage(thumbUrl, detailPoster, 200, 300);
                        }
                    } else {
                        thumbUrl = !poster.isEmpty() ? poster : thumb;
                        String targetBackdrop = !thumb.isEmpty() ? thumb : (!poster.isEmpty() ? poster : thumbUrl);
                        if (detailBackdrop != null && !targetBackdrop.isEmpty()) {
                            NetworkUtils.loadImage(targetBackdrop, detailBackdrop, 640, 360);
                        }
                        if (detailPoster != null && !thumbUrl.isEmpty()) {
                            NetworkUtils.loadImage(thumbUrl, detailPoster, 200, 300);
                        }
                    }

                    if (episodesSectionHeader != null) {
                        episodesSectionHeader.setText("Danh Sách Tập Phim");
                        episodesSectionHeader.setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, 0, 0);
                        episodesSectionHeader.setVisibility(View.VISIBLE);
                    }

                    String timeStr = "";
                    String langStr = "Vietsub";
                    if ("nguonc".equals(activeSource)) {
                        originalName = movie.optString("original_name", "");
                        currentEpisode = movie.optString("current_episode", "");
                        quality = movie.optString("quality", "FHD");
                        setHtmlText(detailDescription, movie.optString("description", "Không có mô tả nội dung."));
                        timeStr = movie.optString("time", "");
                        langStr = movie.optString("language", "Vietsub");
                        episodesArray = movie.optJSONArray("episodes");
                        if (episodesArray == null) episodesArray = new JSONArray();
                    } else {
                        originalName = movie.optString("origin_name", "");
                        currentEpisode = movie.optString("episode_current", "");
                        quality = movie.optString("quality", "FHD");
                        String rawTrailer = movie.optString("trailer_url", "");
                        String ytId = extractYouTubeId(rawTrailer);
                        if (!ytId.isEmpty()) {
                            setTrailerYoutubeId(ytId);
                        }
                        setHtmlText(detailDescription, movie.optString("content", movie.optString("description", "Không có mô tả nội dung.")));
                        timeStr = movie.optString("time", "");
                        langStr = movie.optString("lang", "Vietsub");

                        JSONArray rawEpisodes = root.optJSONArray("episodes");
                        if (rawEpisodes == null && movie.has("episodes")) {
                            rawEpisodes = movie.optJSONArray("episodes");
                        }
                        if (rawEpisodes == null) rawEpisodes = new JSONArray();

                        JSONArray convertedEpisodes = new JSONArray();
                        for (int s = 0; s < rawEpisodes.length(); s++) {
                            JSONObject rawServer = rawEpisodes.optJSONObject(s);
                            if (rawServer == null) continue;

                            JSONObject newServer = new JSONObject();
                            String serverName = rawServer.optString("server_name", "Vietsub")
                                    .replace("\r", " ").replace("\n", " ").trim();
                            newServer.put("server_name", serverName);
                            JSONArray newItems = new JSONArray();
                            JSONArray rawData = rawServer.optJSONArray("server_data");
                            if (rawData == null) rawData = rawServer.optJSONArray("items");
                            if (rawData == null) rawData = new JSONArray();

                            for (int j = 0; j < rawData.length(); j++) {
                                JSONObject rawItem = rawData.optJSONObject(j);
                                if (rawItem == null) continue;

                                JSONObject newItem = new JSONObject();
                                newItem.put("name", rawItem.optString("name", "Tập " + (j + 1)));
                                String embed = rawItem.optString("link_m3u8", "");
                                if (embed.isEmpty()) {
                                    embed = rawItem.optString("link_embed", "");
                                }
                                if (embed.isEmpty()) {
                                    embed = rawItem.optString("embed", "");
                                }
                                if (embed.isEmpty()) {
                                    embed = rawItem.optString("m3u8", "");
                                }
                                newItem.put("embed", embed);
                                newItems.put(newItem);
                            }
                            newServer.put("items", newItems);
                            convertedEpisodes.put(newServer);
                        }
                        episodesArray = convertedEpisodes;
                    }

                    if (episodesArray == null) {
                        episodesArray = new JSONArray();
                    }

                    detailTitle.setText(animeName);
                    if (!originalName.isEmpty() && !originalName.equalsIgnoreCase(animeName)) {
                        detailOriginalTitle.setText(originalName);
                        detailOriginalTitle.setVisibility(View.VISIBLE);
                    } else {
                        detailOriginalTitle.setVisibility(View.GONE);
                    }

                    String genresStr = "";
                    try {
                        if ("nguonc".equals(activeSource)) {
                            JSONObject catObj = movie.optJSONObject("category");
                            if (catObj != null) {
                                JSONObject theLoai = catObj.optJSONObject("2");
                                if (theLoai != null) {
                                    JSONArray list = theLoai.optJSONArray("list");
                                    if (list != null) {
                                        StringBuilder sb = new StringBuilder();
                                        for (int i = 0; i < Math.min(list.length(), 3); i++) {
                                            String cn = list.optJSONObject(i).optString("name", "");
                                            if (!cn.isEmpty()) {
                                                if (sb.length() > 0) sb.append(" | ");
                                                sb.append(cn);
                                            }
                                        }
                                        genresStr = sb.toString();
                                    }
                                }
                            }
                        } else {
                            JSONArray catArr = movie.optJSONArray("category");
                            if (catArr != null) {
                                StringBuilder sb = new StringBuilder();
                                for (int i = 0; i < Math.min(catArr.length(), 3); i++) {
                                    JSONObject c = catArr.optJSONObject(i);
                                    if (c != null) {
                                        String cn = c.optString("name", "");
                                        if (!cn.isEmpty()) {
                                            if (sb.length() > 0) sb.append(" | ");
                                            sb.append(cn);
                                        }
                                    }
                                }
                                genresStr = sb.toString();
                            }
                        }
                    } catch (Exception e) {
                        e.printStackTrace();
                    }

                    String rYear = movie.optString("year", "");
                    String meta = (langStr != null && !langStr.isEmpty() ? langStr : "Vietsub") + 
                        (!rYear.isEmpty() ? "  •  " + rYear : "") + 
                        (!timeStr.isEmpty() && !"N/A".equals(timeStr) ? "  •  " + timeStr : "") + 
                        (!genresStr.isEmpty() ? "  •  " + genresStr : "");
                    detailMeta.setText(meta);

                    if (badgeQuality != null) {
                        String q = quality != null && !quality.isEmpty() ? quality.toUpperCase() : "FHD";
                        badgeQuality.setText(q.contains("4K") ? "4K UHD" : (q.contains("1080") ? "FHD" : q));
                    }

                    selectedServerIndex = 0;
                    boolean hasHistory = updateVietsubResumeButton();

                    renderServerTabs();
                    renderEpisodes(selectedServerIndex);

                    // Resolve TMDb TV show asynchronously to populate episode preview thumbnails & titles
                    int totalEpsCount = 0;
                    try {
                        if (episodesArray != null && episodesArray.length() > 0) {
                            totalEpsCount = episodesArray.getJSONObject(0).getJSONArray("items").length();
                        }
                    } catch (Exception ignored) {}
                    if (totalEpsCount > 1) {
                        int tmdbIdHint = 0;
                        int seasonHint = 0;
                        JSONObject tmdbObj = movie.optJSONObject("tmdb");
                        if (tmdbObj != null) {
                            String tmdbType = tmdbObj.optString("type", "");
                            if (!"movie".equalsIgnoreCase(tmdbType)) {
                                String rawId = tmdbObj.optString("id", "");
                                try {
                                    if (!rawId.isEmpty()) tmdbIdHint = Integer.parseInt(rawId);
                                } catch (Exception ignored) {}
                                seasonHint = tmdbObj.optInt("season", 0);
                            }
                        }
                        tmdbEpisodePlan = null;
                        TMDbUtils.resolveTvShowForVietsub(
                            tmdbIdHint,
                            seasonHint,
                            originalName,
                            animeName,
                            totalEpsCount,
                            new TMDbUtils.TvPlanCallback() {
                                @Override
                                public void onResolved(TMDbUtils.TvShowPlan plan) {
                                    if (isFinishing() || isDestroyed()) return;
                                    tmdbEpisodePlan = plan;
                                    applyTmdbPreviewsForCurrentPage();
                                }
                            }
                        );
                    }

                    // Load related movies based on category/genre
                    loadRelatedMovies(movie, activeSource, targetSlug);

                    if (hasHistory) {
                        btnResume.requestFocus();
                    } else {
                        btnFavorite.requestFocus();
                    }
                } catch (Exception e) {
                    e.printStackTrace();
                    Toast.makeText(DetailActivity.this, "Nguồn phim này bị lỗi hoặc chưa cập nhật. Hãy thử chọn nguồn khác bên dưới!", Toast.LENGTH_LONG).show();
                }
            }

            @Override
            public void onFailure(Exception e) {
                Toast.makeText(DetailActivity.this, "Không kết nối được tới nguồn này. Hãy thử chọn nguồn khác bên dưới!", Toast.LENGTH_LONG).show();
            }
        });
    }

    private void loadRelatedMovies(JSONObject movie, final String source, final String currentSlug) {
        if (relatedMoviesContainer == null) return;
        relatedMoviesContainer.removeAllViews();
        if (relatedSectionTitle != null) relatedSectionTitle.setVisibility(View.GONE);
        if (relatedScrollView != null) relatedScrollView.setVisibility(View.GONE);

        // 1. Lấy tên gốc của bộ phim (bỏ 'Phần X', 'Season X', 'SSX', 'Part X'...) để tìm các phần liên quan
        String rawMovieName = movie.optString("name", "");
        final String rootName = cleanMovieRootName(rawMovieName);

        String categorySlug = "";
        try {
            if ("nguonc".equals(source)) {
                JSONObject catObj = movie.optJSONObject("category");
                if (catObj != null) {
                    JSONObject theLoai = catObj.optJSONObject("2"); // Group 2: Thể loại
                    if (theLoai != null) {
                        JSONArray list = theLoai.optJSONArray("list");
                        if (list != null && list.length() > 0) {
                            String catName = list.optJSONObject(0).optString("name", "");
                            categorySlug = normalizeSlug(catName);
                        }
                    }
                }
            } else {
                JSONArray catArray = movie.optJSONArray("category");
                if (catArray != null && catArray.length() > 0) {
                    JSONObject firstCat = catArray.optJSONObject(0);
                    if (firstCat != null) {
                        categorySlug = firstCat.optString("slug", "");
                    }
                }
            }
        } catch (Exception e) {
            e.printStackTrace();
        }

        if (categorySlug == null || categorySlug.isEmpty()) {
            categorySlug = "hanh-dong";
        }
        final String finalCategorySlug = categorySlug;

        // Ưu tiên tìm kiếm các phần của phim cùng tên (ví dụ: Merlin Phần 1 -> tìm Merlin để ra Phần 2, 3, 4, 5)
        if (!rootName.isEmpty() && rootName.length() >= 2) {
            String searchUrl = "";
            if ("kkphim".equals(source)) {
                searchUrl = "https://phimapi.com/v1/api/tim-kiem?keyword=" + Uri.encode(rootName);
            } else if ("vsmov".equals(source)) {
                searchUrl = "https://vsmov.com/api/tim-kiem?keyword=" + Uri.encode(rootName);
            } else if ("nguonc".equals(source)) {
                searchUrl = "https://phim.nguonc.com/api/films/search?keyword=" + Uri.encode(rootName);
            } else {
                searchUrl = "https://ophim1.com/v1/api/tim-kiem?keyword=" + Uri.encode(rootName);
            }

            NetworkUtils.fetchJson(searchUrl, new NetworkUtils.Callback<String>() {
                @Override
                public void onSuccess(String result) {
                    try {
                        JSONObject root = new JSONObject(result);
                        JSONArray items = root.optJSONArray("items");
                        String cdnImage = root.optString("APP_DOMAIN_CDN_IMAGE", "");
                        if (items == null && root.has("data")) {
                            JSONObject data = root.optJSONObject("data");
                            if (data != null) {
                                items = data.optJSONArray("items");
                                String dataCdn = data.optString("APP_DOMAIN_CDN_IMAGE", "");
                                if (!dataCdn.isEmpty()) {
                                    cdnImage = dataCdn;
                                } else {
                                    JSONObject appImage = data.optJSONObject("APP_IMAGE_CONFIG");
                                    if (appImage != null) {
                                        cdnImage = appImage.optString("image_host", cdnImage);
                                    }
                                }
                            }
                        }

                        ArrayList<JSONObject> relatedList = new ArrayList<>();
                        if (items != null) {
                            for (int i = 0; i < items.length(); i++) {
                                JSONObject it = items.optJSONObject(i);
                                if (it == null) continue;
                                String itSlug = it.optString("slug", "");
                                if (!itSlug.isEmpty() && !itSlug.equals(currentSlug)) {
                                    relatedList.add(it);
                                }
                            }
                        }

                        // Nếu tìm thấy các phần khác của bộ phim -> render ngay
                        if (!relatedList.isEmpty()) {
                            if (relatedSectionTitle != null) {
                                relatedSectionTitle.setText("CÁC PHẦN LIÊN QUAN & GỢI Ý");
                                relatedSectionTitle.setVisibility(View.VISIBLE);
                            }
                            if (relatedScrollView != null) relatedScrollView.setVisibility(View.VISIBLE);
                            renderRelatedMovies(relatedList, source, cdnImage);
                        } else {
                            // Nếu không có phần nào khác cùng tên -> fallback sang gợi ý theo thể loại
                            fetchRelatedByCategory(finalCategorySlug, source, currentSlug);
                        }
                    } catch (Exception e) {
                        e.printStackTrace();
                        fetchRelatedByCategory(finalCategorySlug, source, currentSlug);
                    }
                }

                @Override
                public void onFailure(Exception e) {
                    fetchRelatedByCategory(finalCategorySlug, source, currentSlug);
                }
            });
        } else {
            fetchRelatedByCategory(finalCategorySlug, source, currentSlug);
        }
    }

    private void fetchRelatedByCategory(String categorySlug, final String source, final String currentSlug) {
        String url = "";
        if ("kkphim".equals(source)) {
            url = "https://phimapi.com/v1/api/the-loai/" + categorySlug + "?page=1";
        } else if ("vsmov".equals(source)) {
            url = "https://vsmov.com/api/the-loai/" + categorySlug + "?page=1";
        } else if ("nguonc".equals(source)) {
            url = "https://phim.nguonc.com/api/films/the-loai/" + categorySlug + "?page=1";
        } else {
            url = "https://ophim1.com/v1/api/the-loai/" + categorySlug + "?page=1";
        }

        NetworkUtils.fetchJson(url, new NetworkUtils.Callback<String>() {
            @Override
            public void onSuccess(String result) {
                try {
                    JSONObject root = new JSONObject(result);
                    JSONArray items = root.optJSONArray("items");
                    String cdnImage = root.optString("APP_DOMAIN_CDN_IMAGE", "");
                    if (items == null && root.has("data")) {
                        JSONObject data = root.optJSONObject("data");
                        if (data != null) {
                            items = data.optJSONArray("items");
                            String dataCdn = data.optString("APP_DOMAIN_CDN_IMAGE", "");
                            if (!dataCdn.isEmpty()) {
                                cdnImage = dataCdn;
                            } else {
                                JSONObject appImage = data.optJSONObject("APP_IMAGE_CONFIG");
                                if (appImage != null) {
                                    cdnImage = appImage.optString("image_host", cdnImage);
                                }
                            }
                        }
                    }
                    if (items == null) return;

                    final ArrayList<JSONObject> relatedList = new ArrayList<>();
                    for (int i = 0; i < items.length(); i++) {
                        JSONObject it = items.optJSONObject(i);
                        if (it == null) continue;
                        String itSlug = it.optString("slug", "");
                        if (!itSlug.isEmpty() && !itSlug.equals(currentSlug)) {
                            relatedList.add(it);
                        }
                    }

                    if (relatedList.isEmpty()) return;

                    if (relatedSectionTitle != null) {
                        relatedSectionTitle.setText("PHIM LIÊN QUAN");
                        relatedSectionTitle.setVisibility(View.VISIBLE);
                    }
                    if (relatedScrollView != null) relatedScrollView.setVisibility(View.VISIBLE);
                    renderRelatedMovies(relatedList, source, cdnImage);
                } catch (Exception e) {
                    e.printStackTrace();
                }
            }

            @Override
            public void onFailure(Exception e) {
                // Silently ignore
            }
        });
    }

    private String cleanMovieRootName(String name) {
        if (name == null) return "";
        String cleaned = name.trim();
        // Loại bỏ các hậu tố "(Phần X)", "Phần X", "Season X", "SSX", "Part X", "Tập X", ": Season X"...
        cleaned = cleaned.replaceAll("(?i)\\s*\\([Pp]hần\\s*\\d+.*\\)", "");
        cleaned = cleaned.replaceAll("(?i)\\s*\\([Ss]eason\\s*\\d+.*\\)", "");
        cleaned = cleaned.replaceAll("(?i)\\s*\\([Pp]art\\s*\\d+.*\\)", "");
        cleaned = cleaned.replaceAll("(?i)\\s*\\([Ss]{1,2}\\s*\\d+.*\\)", "");
        cleaned = cleaned.replaceAll("(?i)\\s*[-–:]*\\s*(phần|tập|season|part|ss|p|p\\.)\\s*\\d+.*", "");
        cleaned = cleaned.replaceAll("(?i)\\s+ss\\d+.*", "");
        cleaned = cleaned.replaceAll("(?i)\\s+p\\d+.*", "");
        return cleaned.trim();
    }

    private void renderRelatedMovies(ArrayList<JSONObject> items, final String source, String defaultCdn) {
        if (relatedMoviesContainer == null) return;
        relatedMoviesContainer.removeAllViews();
        LayoutInflater inflater = LayoutInflater.from(DetailActivity.this);

        for (int i = 0; i < items.size(); i++) {
            final JSONObject item = items.get(i);
            final String name = item.optString("name", "");
            final String slug = item.optString("slug", "");
            String rawThumb = "";

            if ("ophim".equals(source)) {
                rawThumb = item.optString("thumb_url", "");
                if (rawThumb.isEmpty()) rawThumb = item.optString("poster_url", "");
            } else {
                rawThumb = item.optString("poster_url", "");
                if (rawThumb.isEmpty()) rawThumb = item.optString("thumb_url", "");
            }

            if (!rawThumb.isEmpty() && !rawThumb.startsWith("http")) {
                String cdn = defaultCdn != null ? defaultCdn : "";
                if (cdn.isEmpty()) {
                    if ("kkphim".equals(source)) cdn = "https://phimimg.com";
                    else if ("vsmov".equals(source)) cdn = "https://nguon.vsphim.com";
                    else cdn = "https://img.ophim.live";
                }
                if (cdn.endsWith("/")) cdn = cdn.substring(0, cdn.length() - 1);

                if (rawThumb.startsWith("/")) {
                    rawThumb = cdn + rawThumb;
                } else if (rawThumb.startsWith("upload")) {
                    rawThumb = cdn + "/" + rawThumb;
                } else {
                    rawThumb = cdn + "/uploads/movies/" + rawThumb;
                }
            }
            final String thumbUrl = rawThumb;

            final View card = inflater.inflate(R.layout.item_movie, relatedMoviesContainer, false);
            ImageView poster = card.findViewById(R.id.moviePoster);
            TextView title = card.findViewById(R.id.movieTitle);

            if (title != null) title.setText(name);
            if (poster != null && !thumbUrl.isEmpty()) {
                NetworkUtils.loadImage(thumbUrl, poster);
            }

            card.setFocusable(true);
            card.setClickable(true);
            setupFocusScale(card);

            final int cardIndex = i;
            final int totalCards = items.size();
            card.setId(View.generateViewId());
            if (cardIndex == 0) {
                card.setNextFocusLeftId(card.getId());
            }
            if (cardIndex == totalCards - 1) {
                card.setNextFocusRightId(card.getId());
            }

            card.setOnFocusChangeListener(new View.OnFocusChangeListener() {
                @Override
                public void onFocusChange(View v, boolean hasFocus) {
                    TextView titleTv = v.findViewById(R.id.movieTitle);
                    if (titleTv != null) {
                        titleTv.setSelected(hasFocus);
                    }
                    v.animate().cancel();
                    View sheen = v.findViewById(R.id.posterFocusSheen);
                    long duration = hasFocus ? 160L : 130L;
                    float targetScale = hasFocus ? 1.07f : 1.0f;
                    v.animate().scaleX(targetScale).scaleY(targetScale)
                        .setDuration(duration).setInterpolator(FOCUS_INTERPOLATOR).start();
                    if (sheen != null) {
                        sheen.animate().cancel();
                        if (hasFocus) {
                            if (sheen.getVisibility() != View.VISIBLE) {
                                sheen.setAlpha(0f);
                                sheen.setVisibility(View.VISIBLE);
                            }
                            sheen.animate().alpha(1f)
                                .setDuration(duration).setInterpolator(FOCUS_INTERPOLATOR).withEndAction(null).start();
                        } else if (sheen.getVisibility() == View.VISIBLE) {
                            sheen.animate().alpha(0f)
                                .setDuration(duration).setInterpolator(FOCUS_INTERPOLATOR)
                                .withEndAction(new Runnable() {
                                    @Override
                                    public void run() {
                                        if (!v.isFocused()) sheen.setVisibility(View.GONE);
                                    }
                                }).start();
                        }
                    }
                    if (hasFocus) {
                        scrollToView(v);
                        if (relatedScrollView != null && relatedScrollView.getChildCount() > 0) {
                            try {
                                android.graphics.Rect hRect = new android.graphics.Rect(0, 0, v.getWidth(), v.getHeight());
                                relatedScrollView.offsetDescendantRectToMyCoords(v, hRect);
                                int currentX = relatedScrollView.getScrollX();
                                int leadMargin = (int) (36 * getResources().getDisplayMetrics().density);
                                int maxScrollX = Math.max(0, relatedScrollView.getChildAt(0).getWidth() - relatedScrollView.getWidth());
                                int targetX = Math.max(0, Math.min(hRect.left - leadMargin, maxScrollX));
                                if (relatedScrollView instanceof SmoothHorizontalScrollView) {
                                    ((SmoothHorizontalScrollView) relatedScrollView).smoothScrollToTargetX(targetX);
                                } else if (Math.abs(targetX - currentX) > (int) (8 * getResources().getDisplayMetrics().density)) {
                                    if (activeRelatedScrollAnim != null) activeRelatedScrollAnim.cancel();
                                    activeRelatedScrollAnim = android.animation.ObjectAnimator.ofInt(relatedScrollView, "scrollX", currentX, targetX);
                                    activeRelatedScrollAnim.setDuration(220);
                                    activeRelatedScrollAnim.setInterpolator(SCROLL_INTERPOLATOR);
                                    activeRelatedScrollAnim.start();
                                }
                            } catch (Exception e) {
                                e.printStackTrace();
                            }
                        }
                    }
                }
            });

            card.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    Intent intent = new Intent(DetailActivity.this, DetailActivity.class);
                    intent.putExtra("slug", slug);
                    intent.putExtra("source", source);
                    startActivity(intent);
                    overridePendingTransition(R.anim.fade_in, R.anim.fade_out);
                }
            });

            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                (int) (140 * getResources().getDisplayMetrics().density),
                ViewGroup.LayoutParams.WRAP_CONTENT
            );
            params.setMargins(0, 0, (int) (16 * getResources().getDisplayMetrics().density), 0);
            card.setLayoutParams(params);

            relatedMoviesContainer.addView(card);
        }
    }

    private String normalizeSlug(String text) {
        if (text == null) return "";
        String nfdNormalizedString = java.text.Normalizer.normalize(text, java.text.Normalizer.Form.NFD);
        java.util.regex.Pattern pattern = java.util.regex.Pattern.compile("\\p{InCombiningDiacriticalMarks}+");
        String slug = pattern.matcher(nfdNormalizedString).replaceAll("");
        slug = slug.toLowerCase().replaceAll("đ", "d");
        slug = slug.replaceAll("[^a-z0-9\\s-]", "");
        slug = slug.replaceAll("\\s+", "-");
        return slug;
    }

    private void renderServerTabs() {
        serverTabsContainer.removeAllViews();
        if (episodesArray == null || episodesArray.length() <= 1) {
            serverSectionTitle.setVisibility(View.GONE);
            serverScrollView.setVisibility(View.GONE);
            return;
        }
        serverSectionTitle.setVisibility(View.VISIBLE);
        serverScrollView.setVisibility(View.VISIBLE);

        for (int i = 0; i < episodesArray.length(); i++) {
            try {
                JSONObject server = episodesArray.getJSONObject(i);
                String serverName = server.getString("server_name");

                final Button tabButton = new Button(DetailActivity.this);
                tabButton.setText(serverName);
                tabButton.setTextSize(12.5f);
                applyAppFont(tabButton, true);
                tabButton.setMinHeight(0);
                tabButton.setMinWidth(0);
                tabButton.setIncludeFontPadding(false);
                tabButton.setGravity(android.view.Gravity.CENTER);
                tabButton.setFocusable(true);
                tabButton.setAllCaps(false);
                tabButton.setBackgroundResource(R.drawable.btn_tab_background);
                tabButton.setTextColor(0xffffffff);
                tabButton.setPadding((int) (18 * getResources().getDisplayMetrics().density), 0, (int) (18 * getResources().getDisplayMetrics().density), 0);

                LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    (int) (38 * getResources().getDisplayMetrics().density)
                );
                params.setMargins(0, 0, (int) (12 * getResources().getDisplayMetrics().density), 0);
                tabButton.setLayoutParams(params);

                final int serverIdx = i;

                if (serverIdx == selectedServerIndex) {
                    tabButton.setSelected(true);
                }

                tabButton.setOnFocusChangeListener(new View.OnFocusChangeListener() {
                    @Override
                    public void onFocusChange(View v, boolean hasFocus) {
                        if (hasFocus) {
                            v.animate().scaleX(1.08f).scaleY(1.08f).setDuration(200).start();
                            if (v instanceof TextView) ((TextView) v).setTextColor(0xff111318);
                            scrollToView(v);
                        } else {
                            v.animate().scaleX(1.0f).scaleY(1.0f).setDuration(200).start();
                            if (v instanceof TextView) ((TextView) v).setTextColor(v.isSelected() ? 0xffffffff : 0xffcbd5e1);
                        }
                    }
                });

                tabButton.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        if (selectedServerIndex != serverIdx) {
                            selectedServerIndex = serverIdx;
                            for (int k = 0; k < serverTabsContainer.getChildCount(); k++) {
                                View child = serverTabsContainer.getChildAt(k);
                                child.setSelected(k == selectedServerIndex);
                            }
                            renderEpisodes(selectedServerIndex);
                        }
                    }
                });

                serverTabsContainer.addView(tabButton);
            } catch (Exception e) {
                e.printStackTrace();
            }
        }
    }

    private void renderEpisodes(int serverIndex) {
        renderEpisodes(serverIndex, 0);
    }

    private void renderEpisodes(int serverIndex, final int pageIndex) {
        episodesLayoutContainer.removeAllViews();
        if (episodesArray == null || episodesArray.length() <= serverIndex) return;

        try {
            JSONObject server = episodesArray.getJSONObject(serverIndex);
            JSONArray items = server.getJSONArray("items");
            int totalEpisodes = items.length();
            int pageSize = 20;

            // Single movie (<= 1 episode): hide "Danh Sách Tập Phim" section cleanly (play via Xem ngay / Xem tiếp button)
            if (totalEpisodes <= 1) {
                if (episodesSectionHeader != null) episodesSectionHeader.setVisibility(View.GONE);
                episodesLayoutContainer.setVisibility(View.GONE);
                return;
            } else {
                if (episodesSectionHeader != null) episodesSectionHeader.setVisibility(View.VISIBLE);
                episodesLayoutContainer.setVisibility(View.VISIBLE);
            }

            // Nếu số lượng tập phim > 20, tạo thanh chọn trang có thể cuộn ngang (HorizontalScrollView)
            if (totalEpisodes > pageSize) {
                int totalPages = (int) Math.ceil((double) totalEpisodes / pageSize);
                final float density = getResources().getDisplayMetrics().density;

                final android.widget.HorizontalScrollView pageScrollView = new android.widget.HorizontalScrollView(DetailActivity.this);
                pageScrollView.setHorizontalScrollBarEnabled(false);
                pageScrollView.setClipChildren(false);
                pageScrollView.setClipToPadding(false);
                pageScrollView.setPadding(0, (int) (4 * density), 0, (int) (4 * density));

                LinearLayout.LayoutParams scrollParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                );
                scrollParams.setMargins(0, 0, 0, (int) (14 * density));
                pageScrollView.setLayoutParams(scrollParams);

                LinearLayout pageSelectorLayout = new LinearLayout(DetailActivity.this);
                pageSelectorLayout.setOrientation(LinearLayout.HORIZONTAL);
                pageSelectorLayout.setClipChildren(false);
                pageSelectorLayout.setClipToPadding(false);
                pageSelectorLayout.setLayoutParams(new ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ));

                final Button[] selectedPageBtnRef = new Button[1];

                for (int p = 0; p < totalPages; p++) {
                    final int currentPage = p;
                    int start = p * pageSize + 1;
                    int end = Math.min((p + 1) * pageSize, totalEpisodes);
                    
                    final Button pageBtn = new Button(DetailActivity.this);
                    pageBtn.setText(start + " - " + end);
                    pageBtn.setTextSize(12.5f);
                    applyAppFont(pageBtn, true);
                    pageBtn.setMinHeight(0);
                    pageBtn.setMinWidth(0);
                    pageBtn.setIncludeFontPadding(false);
                    pageBtn.setFocusable(true);
                    pageBtn.setAllCaps(false);
                    pageBtn.setBackgroundResource(R.drawable.btn_tab_background);
                    pageBtn.setTextColor(currentPage == pageIndex ? 0xffe8c77b : 0xffffffff);
                    pageBtn.setGravity(android.view.Gravity.CENTER);
                    int padPageH = (int) (16 * density);
                    pageBtn.setPadding(padPageH, 0, padPageH, 0);
                    pageBtn.setSelected(currentPage == pageIndex);
                    if (currentPage == pageIndex) {
                        selectedPageBtnRef[0] = pageBtn;
                    }
                    
                    LinearLayout.LayoutParams btnParams = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        (int) (36 * density)
                    );
                    btnParams.setMargins(0, 0, (int) (8 * density), 0);
                    pageBtn.setLayoutParams(btnParams);

                    pageBtn.setOnFocusChangeListener(new View.OnFocusChangeListener() {
                        @Override
                        public void onFocusChange(View v, boolean hasFocus) {
                            if (hasFocus) {
                                v.animate().scaleX(1.06f).scaleY(1.06f).setDuration(180).start();
                                ((Button) v).setTextColor(0xff111318);
                                scrollToView(v);
                                int targetX = Math.max(0, v.getLeft() - (pageScrollView.getWidth() - v.getWidth()) / 2);
                                pageScrollView.smoothScrollTo(targetX, 0);
                            } else {
                                v.animate().scaleX(1.0f).scaleY(1.0f).setDuration(180).start();
                                ((Button) v).setTextColor(v.isSelected() ? 0xffffffff : 0xffcbd5e1);
                            }
                        }
                    });

                    pageBtn.setOnClickListener(new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            renderEpisodes(selectedServerIndex, currentPage);
                        }
                    });

                    pageSelectorLayout.addView(pageBtn);
                }

                pageScrollView.addView(pageSelectorLayout);
                episodesLayoutContainer.addView(pageScrollView);

                // Auto-scroll horizontally to the active page button (e.g. 201 - 220)
                if (selectedPageBtnRef[0] != null) {
                    pageScrollView.post(new Runnable() {
                        @Override
                        public void run() {
                            Button activeBtn = selectedPageBtnRef[0];
                            if (activeBtn != null) {
                                int targetX = Math.max(0, activeBtn.getLeft() - (pageScrollView.getWidth() - activeBtn.getWidth()) / 2);
                                pageScrollView.scrollTo(targetX, 0);
                            }
                        }
                    });
                }
            }

            int startItem = pageIndex * pageSize;
            int endItem = Math.min(startItem + pageSize, totalEpisodes);

            // PRE-CACHE WATCHED EPISODES ONCE (O(1) lookup inside loop)
            final java.util.HashSet<String> watchedSlugsSet = new java.util.HashSet<>();
            try {
                android.content.SharedPreferences prefs = getSharedPreferences("AnimeNekoPrefs", MODE_PRIVATE);
                String histStr = prefs.getString("history", "[]");
                JSONArray histArray = new JSONArray(histStr);
                for (int i = 0; i < histArray.length(); i++) {
                    JSONObject item = histArray.getJSONObject(i);
                    if (slug.equals(item.optString("slug"))) {
                        JSONObject watchedEp = item.optJSONObject("watchedEpisode");
                        if (watchedEp != null) {
                            watchedSlugsSet.add(watchedEp.optString("slug"));
                        }
                    }
                }
                String watchedKey = "watched_episodes_" + slug;
                String watchedStr = prefs.getString(watchedKey, "[]");
                JSONArray watchedArray = new JSONArray(watchedStr);
                for (int i = 0; i < watchedArray.length(); i++) {
                    watchedSlugsSet.add(watchedArray.getString(i));
                }
            } catch (Exception e) {
                e.printStackTrace();
            }

            LayoutInflater inflater = LayoutInflater.from(DetailActivity.this);
            final boolean usePreviewCards = totalEpisodes > 1;
            final float density = getResources().getDisplayMetrics().density;

            final int renderGen = ++currentEpisodeRenderGen;
            episodeThumbViews.clear();
            episodeSubtitleViews.clear();
            currentRenderedStartEp = startItem + 1;
            currentRenderedEndEp = endItem;

            // Build episode embed/name lists ONCE instead of rebuilding inside every card loop
            final ArrayList<String> embedsList = new ArrayList<>(items.length());
            final ArrayList<String> namesList = new ArrayList<>(items.length());
            for (int j = 0; j < items.length(); j++) {
                JSONObject epObj = items.getJSONObject(j);
                embedsList.add(epObj.getString("embed"));
                namesList.add(epObj.getString("name"));
            }

            // Single horizontal 60Hz VSync carousel for episodes (no tiring multi-row vertical scrolling!)
            final SmoothHorizontalScrollView epHScroll = new SmoothHorizontalScrollView(DetailActivity.this);
            epHScroll.setHorizontalScrollBarEnabled(false);
            epHScroll.setClipChildren(false);
            epHScroll.setClipToPadding(false);
            epHScroll.setPadding(0, (int) (6 * density), 0, (int) (10 * density));
            LinearLayout.LayoutParams hScrollLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            );
            epHScroll.setLayoutParams(hScrollLp);

            LinearLayout epHorizontalRow = new LinearLayout(DetailActivity.this);
            epHorizontalRow.setOrientation(LinearLayout.HORIZONTAL);
            epHorizontalRow.setClipChildren(false);
            epHorizontalRow.setClipToPadding(false);
            epHScroll.addView(epHorizontalRow);
            episodesLayoutContainer.addView(epHScroll);

            for (int i = startItem; i < endItem; i++) {
                final JSONObject item = items.getJSONObject(i);
                final String epName = item.getString("name");
                final int position = i;
                final int epNumber1Based = i + 1;

                View card;
                final TextView text;
                View focusTarget;
                if (usePreviewCards) {
                    card = inflater.inflate(R.layout.item_episode_card, epHorizontalRow, false);
                    text = card.findViewById(R.id.episodeText);
                    ImageView epThumb = card.findViewById(R.id.episodeThumb);
                    TextView epSub = card.findViewById(R.id.episodeSubTitle);
                    applyAppFont(text, true);
                    applyAppFont(epSub, false);

                    if (epThumb != null && thumbUrl != null && !thumbUrl.isEmpty()) {
                        NetworkUtils.loadImage(thumbUrl, epThumb, 280, 158);
                    }
                    if (epThumb != null) episodeThumbViews.put(epNumber1Based, epThumb);
                    if (epSub != null) episodeSubtitleViews.put(epNumber1Based, epSub);
                    focusTarget = card;
                } else {
                    card = inflater.inflate(R.layout.item_episode, epHorizontalRow, false);
                    text = card.findViewById(R.id.episodeText);
                    applyAppFont(text, true);
                    focusTarget = text;
                }

                final String epEmbed = item.getString("embed");
                final boolean isWatched = watchedSlugsSet.contains(epEmbed);

                String displayText = epName;
                if (!displayText.toLowerCase().startsWith("tập") && !displayText.toLowerCase().startsWith("ep")) {
                    displayText = "Tập " + displayText;
                }

                if (isWatched) {
                    text.setText("✓ " + displayText);
                    text.setTextColor(0xffe8c77b);
                    if (!usePreviewCards) text.setBackgroundResource(R.drawable.bg_episode_watched);
                } else {
                    text.setText(displayText);
                    text.setTextColor(0xfff4efe6);
                    if (!usePreviewCards) text.setBackgroundResource(R.drawable.bg_episode_normal);
                }

                final View epSheen = card.findViewById(R.id.posterFocusSheen);
                focusTarget.setOnFocusChangeListener(new View.OnFocusChangeListener() {
                    @Override
                    public void onFocusChange(final View v, boolean hasFocus) {
                        v.animate().cancel();
                        float s = hasFocus ? 1.06f : 1.0f;
                        long dur = hasFocus ? 160L : 130L;
                        v.animate().scaleX(s).scaleY(s).setDuration(dur).setInterpolator(FOCUS_INTERPOLATOR).start();
                        if (epSheen != null) {
                            epSheen.animate().cancel();
                            if (hasFocus) {
                                if (epSheen.getVisibility() != View.VISIBLE) {
                                    epSheen.setAlpha(0f);
                                    epSheen.setVisibility(View.VISIBLE);
                                }
                                epSheen.animate().alpha(1f).setDuration(dur).setInterpolator(FOCUS_INTERPOLATOR).withEndAction(null).start();
                            } else if (epSheen.getVisibility() == View.VISIBLE) {
                                epSheen.animate().alpha(0f).setDuration(dur).setInterpolator(FOCUS_INTERPOLATOR)
                                    .withEndAction(new Runnable() {
                                        @Override
                                        public void run() {
                                            if (!v.isFocused()) epSheen.setVisibility(View.GONE);
                                        }
                                    }).start();
                            }
                        }
                        if (hasFocus) {
                            if (!usePreviewCards) text.setTextColor(0xff0e0c09);
                            scrollHorizontalToView(epHScroll, v);
                            scrollToView(v);
                        } else {
                            if (isWatched) {
                                text.setTextColor(0xffe8c77b);
                            } else {
                                text.setTextColor(0xfff4efe6);
                            }
                        }
                    }
                });

                focusTarget.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        playEpisodeDirectly(embedsList, namesList, position);
                    }
                });

                final boolean isFirstInPage = (i == startItem);
                final boolean isLastInPage = (i == endItem - 1);
                final int finalPageIndex = pageIndex;
                final int finalTotalPages = (int) Math.ceil((double) totalEpisodes / pageSize);
                focusTarget.setOnKeyListener(new View.OnKeyListener() {
                    @Override
                    public boolean onKey(View v, int keyCode, KeyEvent event) {
                        if (event.getAction() == KeyEvent.ACTION_DOWN) {
                            if (keyCode == KeyEvent.KEYCODE_DPAD_CENTER || keyCode == KeyEvent.KEYCODE_ENTER) {
                                playEpisodeDirectly(embedsList, namesList, position);
                                return true;
                            }
                            if (keyCode == KeyEvent.KEYCODE_DPAD_RIGHT && isLastInPage) {
                                if (finalPageIndex + 1 < finalTotalPages) {
                                    pendingEpisodeFocusSlot = 0;
                                    renderEpisodes(selectedServerIndex, finalPageIndex + 1);
                                }
                                return true;
                            }
                            if (keyCode == KeyEvent.KEYCODE_DPAD_LEFT && isFirstInPage) {
                                if (finalPageIndex > 0) {
                                    pendingEpisodeFocusSlot = -2;
                                    renderEpisodes(selectedServerIndex, finalPageIndex - 1);
                                }
                                return true;
                            }
                        }
                        return false;
                    }
                });

                LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(
                    usePreviewCards ? (int) (212 * density) : ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                );
                cardParams.setMargins(0, 0, (int) (14 * density), 0);
                card.setLayoutParams(cardParams);
                epHorizontalRow.addView(card);
            }

            // Seamlessly place focus on the first or last episode when auto-paging via DPAD Left/Right
            if (pendingEpisodeFocusSlot != -1 && epHorizontalRow.getChildCount() > 0) {
                final int slotToFocus = (pendingEpisodeFocusSlot == -2) ? (epHorizontalRow.getChildCount() - 1) : 0;
                pendingEpisodeFocusSlot = -1;
                final View targetCard = epHorizontalRow.getChildAt(slotToFocus);
                if (targetCard != null) {
                    epHScroll.post(new Runnable() {
                        @Override
                        public void run() {
                            targetCard.requestFocus();
                            scrollHorizontalToView(epHScroll, targetCard);
                        }
                    });
                }
            }

            // Trigger TMDb preview thumbnails & titles for the currently displayed page
            if (usePreviewCards && tmdbEpisodePlan != null && renderGen == currentEpisodeRenderGen) {
                applyTmdbPreviewsForCurrentPage();
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private void applyTmdbPreviewsForCurrentPage() {
        if (tmdbEpisodePlan == null || currentRenderedEndEp < currentRenderedStartEp) return;
        final int gen = currentEpisodeRenderGen;
        TMDbUtils.fetchEpisodePreviewsForRange(
            tmdbEpisodePlan,
            currentRenderedStartEp,
            currentRenderedEndEp,
            new TMDbUtils.EpisodeRangeCallback() {
                @Override
                public void onLoaded(java.util.Map<Integer, TMDbUtils.EpisodeMeta> episodesByNumber) {
                    if (isFinishing() || isDestroyed() || gen != currentEpisodeRenderGen) return;
                    for (java.util.Map.Entry<Integer, TMDbUtils.EpisodeMeta> entry : episodesByNumber.entrySet()) {
                        int epNum = entry.getKey();
                        TMDbUtils.EpisodeMeta meta = entry.getValue();
                        if (meta == null) continue;
                        ImageView thumbView = episodeThumbViews.get(epNum);
                        if (thumbView != null && meta.stillUrl != null && !meta.stillUrl.isEmpty()) {
                            NetworkUtils.loadImage(meta.stillUrl, thumbView, 280, 158);
                        }
                        TextView subView = episodeSubtitleViews.get(epNum);
                        if (subView != null && meta.title != null && !meta.title.isEmpty()) {
                            subView.setText(meta.title);
                            subView.setVisibility(View.VISIBLE);
                        }
                    }
                }
            }
        );
    }

    private void playEpisodeDirectly(ArrayList<String> embeds, ArrayList<String> names, int position) {
        Intent intent = new Intent(DetailActivity.this, PlayerActivity.class);
        intent.putExtra("animeSlug", slug);
        intent.putExtra("animeName", animeName);
        intent.putExtra("animeThumb", thumbUrl);
        intent.putExtra("animeOriginalTitle", originalName);
        intent.putExtra("currentEpisode", currentEpisode);
        intent.putExtra("quality", quality);
        intent.putExtra("source", currentSource);

        intent.putStringArrayListExtra("embeds", embeds);
        intent.putStringArrayListExtra("names", names);
        intent.putExtra("currentIndex", position);
        startActivity(intent);
        overridePendingTransition(R.anim.fade_in, R.anim.fade_out);
    }

    private boolean updateVietsubResumeButton() {
        if (btnResume == null || episodesArray == null || episodesArray.length() == 0) return false;
        boolean hasHistory = false;
        try {
            SharedPreferences prefs = getSharedPreferences("AnimeNekoPrefs", MODE_PRIVATE);
            String histStr = prefs.getString("history", "[]");
            JSONArray histArray = new JSONArray(histStr);
            for (int i = 0; i < histArray.length(); i++) {
                JSONObject item = histArray.getJSONObject(i);
                if (slug != null && slug.equals(item.optString("slug"))) {
                    JSONObject watchedEp = item.optJSONObject("watchedEpisode");
                    if (watchedEp != null) {
                        String epSlug = watchedEp.optString("slug", "");
                        String epName = watchedEp.optString("name", "");

                        int matchServerIndex = 0;
                        int matchEpisodeIndex = -1;
                        boolean foundInHistory = false;
                        for (int s = 0; s < episodesArray.length(); s++) {
                            JSONObject srvObj = episodesArray.optJSONObject(s);
                            if (srvObj == null) continue;
                            JSONArray serverItems = srvObj.optJSONArray("items");
                            if (serverItems == null) continue;

                            for (int j = 0; j < serverItems.length(); j++) {
                                JSONObject it = serverItems.optJSONObject(j);
                                if (it != null && (it.optString("embed", "").equals(epSlug) || it.optString("name", "").equals(epName))) {
                                    matchServerIndex = s;
                                    matchEpisodeIndex = j;
                                    foundInHistory = true;
                                    break;
                                }
                            }
                            if (foundInHistory) break;
                        }

                        if (foundInHistory && matchServerIndex < episodesArray.length()) {
                            selectedServerIndex = matchServerIndex;
                        }

                        final ArrayList<String> fullEmbeds = new ArrayList<>();
                        final ArrayList<String> fullNames = new ArrayList<>();
                        if (selectedServerIndex < episodesArray.length()) {
                            JSONObject server = episodesArray.optJSONObject(selectedServerIndex);
                            if (server != null) {
                                JSONArray serverItems = server.optJSONArray("items");
                                if (serverItems != null) {
                                    for (int j = 0; j < serverItems.length(); j++) {
                                        JSONObject epObj = serverItems.optJSONObject(j);
                                        if (epObj != null) {
                                            fullEmbeds.add(epObj.optString("embed", ""));
                                            fullNames.add(epObj.optString("name", "Tập " + (j + 1)));
                                        }
                                    }
                                }
                            }
                        }

                        if (!fullEmbeds.isEmpty()) {
                            boolean isSingleEp = (fullEmbeds.size() <= 1);
                            if (isSingleEp) {
                                btnResume.setText("Xem tiếp");
                            } else {
                                String formattedEpName = epName;
                                if (epName != null && !epName.isEmpty()) {
                                    String lower = epName.toLowerCase();
                                    if (!lower.startsWith("tập") && !lower.startsWith("ep") && !lower.startsWith("tâp") && !lower.startsWith("tap")) {
                                        formattedEpName = "Tập " + epName;
                                    }
                                }
                                btnResume.setText("Xem tiếp " + formattedEpName);
                            }
                            btnResume.setVisibility(View.VISIBLE);
                            final int finalMatchIndex = (matchEpisodeIndex >= 0 && matchEpisodeIndex < fullEmbeds.size()) ? matchEpisodeIndex : 0;
                            btnResume.setOnClickListener(new View.OnClickListener() {
                                @Override
                                public void onClick(View v) {
                                    playEpisodeDirectly(fullEmbeds, fullNames, finalMatchIndex);
                                }
                            });
                            hasHistory = true;
                        }
                    }
                    break;
                }
            }
        } catch (Exception e) {
            e.printStackTrace();
        }

        if (!hasHistory && episodesArray != null && episodesArray.length() > 0) {
            JSONObject firstServer = episodesArray.optJSONObject(0);
            if (firstServer != null) {
                JSONArray firstItems = firstServer.optJSONArray("items");
                if (firstItems != null && firstItems.length() > 0) {
                    final ArrayList<String> firstEmbeds = new ArrayList<>();
                    final ArrayList<String> firstNames = new ArrayList<>();
                    for (int j = 0; j < firstItems.length(); j++) {
                        JSONObject epObj = firstItems.optJSONObject(j);
                        if (epObj != null) {
                            firstEmbeds.add(epObj.optString("embed", ""));
                            firstNames.add(epObj.optString("name", "Tập " + (j + 1)));
                        }
                    }
                    btnResume.setText("Xem ngay");
                    btnResume.setVisibility(View.VISIBLE);
                    btnResume.setOnClickListener(new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            playEpisodeDirectly(firstEmbeds, firstNames, 0);
                        }
                    });
                }
            }
        }
        return hasHistory;
    }

    @Override
    public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        if (level >= TRIM_MEMORY_MODERATE) {
            NetworkUtils.trimMemoryCache(true);
        } else if (level >= TRIM_MEMORY_BACKGROUND) {
            NetworkUtils.trimMemoryCache(false);
        }
    }

    @Override
    public void onLowMemory() {
        super.onLowMemory();
        NetworkUtils.trimMemoryCache(true);
    }

    @Override
    protected void onPause() {
        super.onPause();
        stopBackdropTrailer();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        stopBackdropTrailer();
        detailTrailerHandler.removeCallbacksAndMessages(null);
        episodeThumbViews.clear();
        episodeSubtitleViews.clear();
        tmdbEpisodePlan = null;
        NetworkUtils.clearPendingImageLoads();
    }

    private boolean isTorrentDetail() {
        return (slug != null && (slug.startsWith("tmdb-") || slug.startsWith("tmdb_")))
                || getIntent().getBooleanExtra("is_torrent", false)
                || "tmdb".equalsIgnoreCase(currentSource);
    }

    @Override
    protected void onResume() {
        super.onResume();
        checkFavoriteStatus();
        if (isTorrentDetail()) {
            checkTorrentResumeButton(currentImdbId, selectedSeasonNumber > 0 && selectedEpisodeNumber > 0);
        } else {
            updateVietsubResumeButton();
            if (episodesArray != null && episodesArray.length() > selectedServerIndex) {
                renderEpisodes(selectedServerIndex);
            }
        }
    }

    private void setHtmlText(TextView textView, String html) {
        if (html == null) return;
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.N) {
            textView.setText(android.text.Html.fromHtml(html, android.text.Html.FROM_HTML_MODE_LEGACY));
        } else {
            textView.setText(android.text.Html.fromHtml(html));
        }
    }

    private String extractYouTubeId(String raw) {
        if (raw == null) return "";
        String url = raw.trim();
        if (url.isEmpty()) return "";
        if (url.matches("^[A-Za-z0-9_-]{11}$")) return url;
        java.util.regex.Matcher m = java.util.regex.Pattern
                .compile("(?:youtube\\.com/(?:watch\\?.*v=|embed/|shorts/|v/)|youtu\\.be/)([A-Za-z0-9_-]{11})")
                .matcher(url);
        if (m.find()) {
            return m.group(1);
        }
        return "";
    }

    private String extractTmdbTrailerKey(JSONObject details) {
        if (details == null) return "";
        JSONObject videos = details.optJSONObject("videos");
        if (videos == null) return "";
        JSONArray results = videos.optJSONArray("results");
        if (results == null || results.length() == 0) return "";

        String officialTrailer = "";
        String anyTrailer = "";
        String anyTeaser = "";
        String anyYoutube = "";
        for (int i = 0; i < results.length(); i++) {
            JSONObject v = results.optJSONObject(i);
            if (v == null) continue;
            if (!"YouTube".equalsIgnoreCase(v.optString("site", ""))) continue;
            String key = v.optString("key", "").trim();
            if (key.isEmpty()) continue;
            String type = v.optString("type", "");
            boolean official = v.optBoolean("official", false);
            if ("Trailer".equalsIgnoreCase(type) && official && officialTrailer.isEmpty()) {
                officialTrailer = key;
            } else if ("Trailer".equalsIgnoreCase(type) && anyTrailer.isEmpty()) {
                anyTrailer = key;
            } else if ("Teaser".equalsIgnoreCase(type) && anyTeaser.isEmpty()) {
                anyTeaser = key;
            } else if (anyYoutube.isEmpty()) {
                anyYoutube = key;
            }
        }
        if (!officialTrailer.isEmpty()) return officialTrailer;
        if (!anyTrailer.isEmpty()) return anyTrailer;
        if (!anyTeaser.isEmpty()) return anyTeaser;
        return anyYoutube;
    }

    private void setTrailerYoutubeId(final String ytId) {
        if (ytId == null || ytId.trim().isEmpty()) return;
        final String cleanId = ytId.trim();
        if (cleanId.equals(currentTrailerYoutubeId) && activeDetailTrailerWebView != null) return;
        currentTrailerYoutubeId = cleanId;
        scheduleBackdropTrailerAutoPlay(cleanId);
    }

    private void scheduleBackdropTrailerAutoPlay(final String ytId) {
        if (pendingDetailTrailerRunnable != null) {
            detailTrailerHandler.removeCallbacks(pendingDetailTrailerRunnable);
            pendingDetailTrailerRunnable = null;
        }
        if (ytId == null || ytId.isEmpty()) return;
        if (!getSharedPreferences("AnimeNekoPrefs", MODE_PRIVATE).getBoolean("auto_play_trailer", true)) return;
        pendingDetailTrailerRunnable = new Runnable() {
            @Override
            public void run() {
                if (!isFinishing() && !isDestroyed() && hasWindowFocus() && activeDetailTrailerWebView == null) {
                    startBackdropTrailer(ytId);
                }
            }
        };
        detailTrailerHandler.postDelayed(pendingDetailTrailerRunnable, 5000L);
    }

    private void stopBackdropTrailer() {
        if (pendingDetailTrailerRunnable != null) {
            detailTrailerHandler.removeCallbacks(pendingDetailTrailerRunnable);
            pendingDetailTrailerRunnable = null;
        }
        android.webkit.WebView wv = activeDetailTrailerWebView;
        activeDetailTrailerWebView = null;
        if (detailTrailerBackdropContainer != null) {
            detailTrailerBackdropContainer.animate().cancel();
            detailTrailerBackdropContainer.removeAllViews();
            detailTrailerBackdropContainer.setVisibility(View.GONE);
            detailTrailerBackdropContainer.setAlpha(0f);
        }
        if (wv != null) {
            try {
                wv.onPause();
                wv.loadUrl("about:blank");
                wv.destroy();
            } catch (Throwable ignored) {}
        }
    }

    private void startBackdropTrailer(final String ytId) {
        if (ytId == null || ytId.isEmpty() || isFinishing() || isDestroyed() || detailTrailerBackdropContainer == null) return;
        stopBackdropTrailer();

        final android.webkit.WebView webView = new android.webkit.WebView(this);
        webView.setBackgroundColor(0xff000000);
        webView.setFocusable(false);
        webView.setFocusableInTouchMode(false);
        webView.setClickable(false);
        webView.setLayoutParams(new android.widget.FrameLayout.LayoutParams(
                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                android.view.ViewGroup.LayoutParams.MATCH_PARENT));

        android.webkit.WebSettings ws = webView.getSettings();
        ws.setJavaScriptEnabled(true);
        ws.setDomStorageEnabled(true);
        ws.setMediaPlaybackRequiresUserGesture(false);
        ws.setLoadWithOverviewMode(true);
        ws.setUseWideViewPort(true);
        ws.setMixedContentMode(android.webkit.WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);
        webView.setWebChromeClient(new android.webkit.WebChromeClient());
        webView.setWebViewClient(new android.webkit.WebViewClient());
        webView.addJavascriptInterface(new Object() {
            @android.webkit.JavascriptInterface
            public void onPlaying() {
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (!isFinishing() && !isDestroyed()
                                && activeDetailTrailerWebView == webView
                                && detailTrailerBackdropContainer != null) {
                            detailTrailerBackdropContainer.animate()
                                    .alpha(1f)
                                    .setDuration(600)
                                    .start();
                        }
                    }
                });
            }
        }, "DetailTrailerBridge");

        String appOrigin = "https://" + getPackageName();
        String safeYtId = ytId.replaceAll("[^A-Za-z0-9_-]", "");
        String html = "<!DOCTYPE html><html><head><meta name='viewport' content='width=device-width,initial-scale=1.0'>"
                + "<style>html,body{margin:0;padding:0;width:100%;height:100%;background:#000;overflow:hidden;}"
                + "#wrap{position:fixed;inset:0;overflow:hidden;background:#000;}"
                + "#player,iframe{position:absolute;top:50%;left:50%;width:136%;height:136%;transform:translate(-50%,-50%);border:0;pointer-events:none;}</style></head>"
                + "<body><div id='wrap'><div id='player'></div></div>"
                + "<script src='https://www.youtube.com/iframe_api'></script>"
                + "<script>"
                + "var revealed=false;"
                + "function onYouTubeIframeAPIReady(){"
                + "  new YT.Player('player',{"
                + "    videoId:'" + safeYtId + "',"
                + "    host:'https://www.youtube.com',"
                + "    playerVars:{autoplay:1,mute:1,controls:0,disablekb:1,fs:0,rel:0,modestbranding:1,iv_load_policy:3,playsinline:1,loop:1,playlist:'" + safeYtId + "',origin:'" + appOrigin + "'},"
                + "    events:{"
                + "      onReady:function(e){try{e.target.mute();e.target.playVideo();}catch(err){}},"
                + "      onStateChange:function(e){"
                + "        if(e.data===1&&!revealed){"
                + "          revealed=true;"
                + "          try{e.target.unMute();e.target.setVolume(75);}catch(err){}"
                + "          setTimeout(function(){try{DetailTrailerBridge.onPlaying();}catch(err){}},450);"
                + "        }"
                + "      }"
                + "    }"
                + "  });"
                + "}"
                + "</script></body></html>";

        detailTrailerBackdropContainer.setAlpha(0f);
        detailTrailerBackdropContainer.setVisibility(View.VISIBLE);
        detailTrailerBackdropContainer.addView(webView);
        activeDetailTrailerWebView = webView;
        webView.onResume();
        webView.loadDataWithBaseURL(appOrigin, html, "text/html", "UTF-8", null);
    }

    @Override
    public void finish() {
        super.finish();
        overridePendingTransition(R.anim.fade_in, R.anim.fade_out);
    }
}

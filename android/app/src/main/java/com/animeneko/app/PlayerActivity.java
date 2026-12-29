package com.animeneko.app;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.RelativeLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.ImageView;
import android.widget.Toast;
import androidx.media3.common.MediaItem;
import androidx.media3.common.Player;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.ui.PlayerView;
import androidx.media3.ui.DefaultTimeBar;
import java.util.ArrayList;

public class PlayerActivity extends Activity {
    private PlayerView playerView;
    private ExoPlayer player;
    private WebView hiddenWebView;
    private RelativeLayout loadingLayout;
    private TextView loadingText;
    private ImageView playerLoadingBackground;

    private String animeName;
    private ArrayList<String> embeds;
    private ArrayList<String> names;
    private int currentIndex;

    private boolean isM3u8Captured = false;
    private boolean isControllerVisible = false;
    private androidx.media3.datasource.HttpDataSource.Factory httpDataSourceFactory;

    // Stream auto-recovery state (prevents VSMOV / Cloudflare transient segment drops from killing playback)
    private static final int MAX_STREAM_RECOVERY_ATTEMPTS = 4;
    private int streamRecoveryAttempts = 0;
    private long pendingRecoveryPositionMs = -1L;
    private Runnable pendingRecoveryRunnable = null;
    private final Runnable resetRecoveryCountRunnable = new Runnable() {
        @Override
        public void run() {
            streamRecoveryAttempts = 0;
        }
    };

    // Auto-Skip Intro/Outro Components
    private View skipButtonContainer;
    private TextView btnSkipIntroOutro;
    private TextView txtAutoSkipNotice;
    private android.widget.ImageButton btnToggleAutoSkip;
    private boolean isAutoSkipEnabled = true;
    private boolean isAutoSkipAdsEnabled = true;
    private boolean currentSkipIsNextEpisode = false;

    // Minimalist Seek Delta HUD Components (D-Pad Left/Right without showing full controller)
    private View seekIndicatorContainer;
    private android.widget.ImageView imgSeekIndicator;
    private TextView txtSeekDelta;
    private TextView txtSeekTargetTime;
    private int accumulatedSeekSec = 0;

    // Timestamps in milliseconds (-1 means not detected; verified AniSkip / IntroDB only)
    private long opStartTimeMs = -1;
    private long opEndTimeMs = -1;
    private long recapStartTimeMs = -1;
    private long recapEndTimeMs = -1;
    private long edStartTimeMs = -1;
    private long edEndTimeMs = -1;
    private boolean hasAutoSkippedOp = false;
    private boolean hasAutoSkippedRecap = false;
    private boolean hasAutoSkippedEd = false;
    private boolean hasFetchedSkipTimes = false;
    private String skipSourceName = "";
    private int currentMalId = -1;
    private String currentImdbId = "";

    // Dynamic HLS mid-roll ad ranges in ms: each entry is { startMs, endMs } (zero hardcoded timestamps)
    private final java.util.List<long[]> detectedAdRangesMs = new java.util.concurrent.CopyOnWriteArrayList<>();
    private long lastAdSkipElapsedMs = 0;
    private boolean hasConsumedRemoteStartPos = false;

    private int currentSeason = 0;
    private int currentEpisode = 0;

    // Subtitle Management (Auto Translate Engine)
    private View btnPlayerSubtitles;
    private View playerEpisodeShelf;
    private android.widget.HorizontalScrollView playerEpisodeShelfScroll;
    private LinearLayout playerEpisodeShelfContainer;
    private boolean isEpisodeShelfVisible = false;
    private TMDbUtils.TvShowPlan playerTmdbPlan = null;
    private final java.util.HashMap<Integer, android.widget.ImageView> shelfThumbViews = new java.util.HashMap<>();
    private final java.util.HashMap<Integer, TextView> shelfSubViews = new java.util.HashMap<>();
    private int shelfWindowStart = 0;
    private int shelfWindowEnd = 0;
    private Uri currentViSubUri = null;
    private Uri currentEnSubUri = null;
    private Uri currentDirectViUri = null;
    private String currentSubtitleReleaseName = "";
    private boolean hasEmbedSubtitlesForCurrentEpisode = false;
    private int episodeSessionId = 0;
    private int activeSubtitleMode = 0; // 0 = VI Auto, 1 = EN Original, 2 = VI Direct, 3 = OFF
    private String currentVideoUrl = "";
    private boolean isSubtitleLoadingStarted = false;

    // Stream Stats & Network Speed HUD Components
    private androidx.media3.exoplayer.upstream.DefaultBandwidthMeter bandwidthMeter;
    private View btnStreamStats;
    private View streamStatsContainer;
    private TextView txtStatSpeed;
    private TextView txtStatBufferPercent;
    private TextView txtStatResolution;
    private TextView txtStatDownloadedBytes;
    private TextView loadingSubText;
    private boolean isStatsHudVisible = false;
    private long totalBytesDownloaded = 0;
    private double currentSpeedMbps = 0.0;
    private double currentSpeedMBps = 0.0;

    private Runnable statsCheckerRunnable = new Runnable() {
        @Override
        public void run() {
            updateStreamStatsUI();
            if (player != null) {
                progressHandler.postDelayed(this, 1000);
            }
        }
    };



    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        
        // Bypass SSL check for older Android TV boxes or certificate issues
        NetworkUtils.disableSSLCertificateChecking();
        
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        setContentView(R.layout.activity_player);

        currentSeason = getIntent().getIntExtra("season", 0);
        currentEpisode = getIntent().getIntExtra("episode", 0);

        playerView = findViewById(R.id.playerView);
        hiddenWebView = findViewById(R.id.hiddenWebView);
        loadingLayout = findViewById(R.id.loadingLayout);
        loadingText = findViewById(R.id.loadingText);
        loadingSubText = findViewById(R.id.loadingSubText);
        playerLoadingBackground = findViewById(R.id.playerLoadingBackground);

        // Stats HUD Views
        streamStatsContainer = findViewById(R.id.streamStatsContainer);
        txtStatSpeed = findViewById(R.id.txtStatSpeed);
        txtStatBufferPercent = findViewById(R.id.txtStatBufferPercent);
        txtStatResolution = findViewById(R.id.txtStatResolution);
        txtStatDownloadedBytes = findViewById(R.id.txtStatDownloadedBytes);
        btnStreamStats = findViewById(R.id.btn_stream_stats);

        animeName = getIntent().getStringExtra("animeName");
        embeds = getIntent().getStringArrayListExtra("embeds");
        names = getIntent().getStringArrayListExtra("names");
        currentIndex = getIntent().getIntExtra("currentIndex", 0);

        // Bind Back Button
        View playerBackButton = findViewById(R.id.playerBackButton);
        if (playerBackButton != null) {
            playerBackButton.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    finish();
                }
            });
        }

        // Setup Focus Scales on custom controls
        setupFocusScale(findViewById(R.id.playerBackButton));
        setupFocusScale(findViewById(R.id.exo_rew));
        setupFocusScale(findViewById(R.id.exo_play_pause));
        setupFocusScale(findViewById(R.id.exo_ffwd));
        setupFocusScale(findViewById(R.id.btn_next_episode));
        setupFocusScale(findViewById(R.id.btn_select_episode));
        setupFocusScale(findViewById(R.id.btn_toggle_auto_skip));
        setupFocusScale(findViewById(R.id.btnSkipIntroOutro));
        setupFocusScale(btnStreamStats);


        skipButtonContainer = findViewById(R.id.skipButtonContainer);
        btnSkipIntroOutro = findViewById(R.id.btnSkipIntroOutro);
        txtAutoSkipNotice = findViewById(R.id.txtAutoSkipNotice);
        btnToggleAutoSkip = findViewById(R.id.btn_toggle_auto_skip);
        seekIndicatorContainer = findViewById(R.id.seekIndicatorContainer);
        imgSeekIndicator = findViewById(R.id.imgSeekIndicator);
        txtSeekDelta = findViewById(R.id.txtSeekDelta);
        txtSeekTargetTime = findViewById(R.id.txtSeekTargetTime);

        // Stream Stats HUD Toggle button listener
        if (btnStreamStats != null) {
            btnStreamStats.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    isStatsHudVisible = !isStatsHudVisible;
                    if (streamStatsContainer != null) {
                        streamStatsContainer.setVisibility(isStatsHudVisible ? View.VISIBLE : View.GONE);
                    }
                    showAutoSkipNotice(isStatsHudVisible ? "Đã BẬT bảng thông số mạng" : "Đã TẮT bảng thông số");
                }
            });
        }

        // Load Auto-skip preferences (default: true)
        final android.content.SharedPreferences appPrefs = getSharedPreferences("AnimeNekoPrefs", MODE_PRIVATE);
        isAutoSkipEnabled = appPrefs.getBoolean("auto_skip_intro_outro", true);
        isAutoSkipAdsEnabled = appPrefs.getBoolean("auto_skip_hls_ads", true);
        updateAutoSkipToggleUI();

        if (btnToggleAutoSkip != null) {
            btnToggleAutoSkip.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    isAutoSkipEnabled = !isAutoSkipEnabled;
                    appPrefs.edit().putBoolean("auto_skip_intro_outro", isAutoSkipEnabled).apply();
                    updateAutoSkipToggleUI();
                    showAutoSkipNotice(isAutoSkipEnabled ? "Đã BẬT tự động bỏ qua & qua tập" : "Đã TẮT tự động bỏ qua & qua tập");
                }
            });
        }

        if (btnSkipIntroOutro != null) {
            btnSkipIntroOutro.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    performManualSkip();
                }
            });
        }

        View nextBtn = findViewById(R.id.btn_next_episode);
        if (nextBtn != null) {
            nextBtn.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    playNext();
                }
            });
        }

        playerEpisodeShelf = findViewById(R.id.playerEpisodeShelf);
        playerEpisodeShelfScroll = findViewById(R.id.playerEpisodeShelfScroll);
        playerEpisodeShelfContainer = findViewById(R.id.playerEpisodeShelfContainer);

        if (names != null && names.size() > 1) {
            String origTitleExtra = getIntent().getStringExtra("animeOriginalTitle");
            TMDbUtils.resolveTvShowForVietsub(
                0,
                0,
                origTitleExtra != null ? origTitleExtra : "",
                animeName,
                names.size(),
                new TMDbUtils.TvPlanCallback() {
                    @Override
                    public void onResolved(TMDbUtils.TvShowPlan plan) {
                        if (isFinishing() || isDestroyed()) return;
                        playerTmdbPlan = plan;
                        if (isEpisodeShelfVisible) {
                            loadTmdbPreviewsForShelf();
                        }
                    }
                }
            );
        }

        View selectEpBtn = findViewById(R.id.btn_select_episode);
        if (selectEpBtn != null) {
            selectEpBtn.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    showEpisodeSelectionDialog();
                }
            });
        }

        btnPlayerSubtitles = findViewById(R.id.btn_player_subtitles);
        setupFocusScale(btnPlayerSubtitles);
        if (btnPlayerSubtitles != null) {
            btnPlayerSubtitles.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    showSubtitleSelectionDialog();
                }
            });
        }

        DefaultTimeBar exoProgress = findViewById(R.id.exo_progress);
        if (exoProgress != null) {
            exoProgress.setOnKeyListener(new View.OnKeyListener() {
                @Override
                public boolean onKey(View v, int keyCode, KeyEvent event) {
                    if (event.getAction() == KeyEvent.ACTION_DOWN) {
                        if (keyCode == KeyEvent.KEYCODE_DPAD_LEFT) {
                            long duration = player.getDuration();
                            long newPos = Math.max(0, player.getCurrentPosition() - 10000);
                            player.seekTo(newPos);
                            showSeekIndicator(-10, newPos, duration);
                            return true;
                        } else if (keyCode == KeyEvent.KEYCODE_DPAD_RIGHT) {
                            long duration = player.getDuration();
                            long newPos = duration > 0 ? Math.min(duration, player.getCurrentPosition() + 10000) : player.getCurrentPosition() + 10000;
                            player.seekTo(newPos);
                            showSeekIndicator(10, newPos, duration);
                            return true;
                        }
                    }
                    return false;
                }
            });
        }


        // Build BandwidthMeter with TransferListener to capture real-time bitrate & bytes transferred
        bandwidthMeter = new androidx.media3.exoplayer.upstream.DefaultBandwidthMeter.Builder(this)
            .setResetOnNetworkTypeChange(true)
            .build();
        
        bandwidthMeter.addEventListener(new android.os.Handler(android.os.Looper.getMainLooper()), new androidx.media3.exoplayer.upstream.BandwidthMeter.EventListener() {
            @Override
            public void onBandwidthSample(int elapsedMs, long bytesTransferred, long bitrateEstimate) {
                totalBytesDownloaded += bytesTransferred;
                double bps = (double) bitrateEstimate;
                currentSpeedMbps = bps / (1000.0 * 1000.0);
                currentSpeedMBps = bps / (8.0 * 1024.0 * 1024.0);
                updateStreamStatsUI();
            }
        });

        // Configure ExoPlayer with OkHttp (HTTP/2 + clean connection pooling for Cloudflare/VSMOV)
        // and fallback to DefaultHttpDataSource if OkHttp SSL setup ever fails.
        httpDataSourceFactory = createResilientHttpDataSourceFactory(bandwidthMeter);

        androidx.media3.datasource.DataSource.Factory dataSourceFactory = new androidx.media3.datasource.DataSource.Factory() {
            @Override
            public androidx.media3.datasource.DataSource createDataSource() {
                return new androidx.media3.datasource.DefaultDataSource(PlayerActivity.this, httpDataSourceFactory.createDataSource());
            }
        };

        // Resilient HLS/HTTP retry policy: tolerates transient Cloudflare/B2 5xx/429/EOF hiccups
        // while fast-failing on 403/410 so onPlayerError can refresh expired signed URLs (e.g. VSMOV).
        androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy loadErrorHandlingPolicy =
            new androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy(6) {
                @Override
                public long getRetryDelayMsFor(LoadErrorInfo loadErrorInfo) {
                    java.io.IOException exception = loadErrorInfo.exception;
                    if (exception instanceof androidx.media3.common.ParserException
                            || exception instanceof java.io.FileNotFoundException
                            || exception instanceof androidx.media3.datasource.HttpDataSource.CleartextNotPermittedException
                            || exception instanceof androidx.media3.exoplayer.upstream.Loader.UnexpectedLoaderException) {
                        return androidx.media3.common.C.TIME_UNSET;
                    }
                    if (exception instanceof androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException) {
                        int code = ((androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException) exception).responseCode;
                        if (code == 403 || code == 410) {
                            return loadErrorInfo.errorCount <= 1 ? 1000L : androidx.media3.common.C.TIME_UNSET;
                        }
                        if (code == 429) {
                            return Math.min((long) loadErrorInfo.errorCount * 2000L, 8000L);
                        }
                    }
                    return Math.min((long) loadErrorInfo.errorCount * 1500L, 6000L);
                }
            };

        androidx.media3.exoplayer.source.DefaultMediaSourceFactory mediaSourceFactory =
            new androidx.media3.exoplayer.source.DefaultMediaSourceFactory(this)
                .setDataSourceFactory(dataSourceFactory)
                .setLoadErrorHandlingPolicy(loadErrorHandlingPolicy);

        // Configure Renderers with Decoder Fallback to prevent HEVC/4K MediaCodec crashes
        androidx.media3.exoplayer.DefaultRenderersFactory renderersFactory = 
            new androidx.media3.exoplayer.DefaultRenderersFactory(this)
                .setExtensionRendererMode(androidx.media3.exoplayer.DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER)
                .setEnableDecoderFallback(true);

        // Free poster bitmap cache before starting ExoPlayer video decoder (crucial on 2GB RAM TVs)
        NetworkUtils.trimMemoryCache(true);

        boolean is2GbOrLessTv = false;
        try {
            android.app.ActivityManager am = (android.app.ActivityManager) getSystemService(android.content.Context.ACTIVITY_SERVICE);
            if (am != null) {
                android.app.ActivityManager.MemoryInfo mi = new android.app.ActivityManager.MemoryInfo();
                am.getMemoryInfo(mi);
                is2GbOrLessTv = am.isLowRamDevice() || mi.totalMem <= 2_400_000_000L || am.getMemoryClass() <= 256;
            }
        } catch (Throwable ignored) {}

        // Memory-safe LoadControl tuned for 2GB RAM Android TVs (prevents OOM / LMK kills during playback)
        androidx.media3.exoplayer.DefaultLoadControl loadControl = new androidx.media3.exoplayer.DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                is2GbOrLessTv ? 15000 : 20000,   // minBufferMs
                is2GbOrLessTv ? 30000 : 50000,   // maxBufferMs
                1500,                            // bufferForPlaybackMs (fast start)
                2500                             // bufferForPlaybackAfterRebufferMs
            )
            .setTargetBufferBytes(is2GbOrLessTv ? (16 * 1024 * 1024) : (32 * 1024 * 1024))
            .setPrioritizeTimeOverSizeThresholds(false)
            .setBackBuffer(is2GbOrLessTv ? 10000 : 15000, false)
            .build();

        player = new ExoPlayer.Builder(this, renderersFactory)
            .setLoadControl(loadControl)
            .setBandwidthMeter(bandwidthMeter)
            .setMediaSourceFactory(mediaSourceFactory)
            .setSeekBackIncrementMs(10000)
            .setSeekForwardIncrementMs(10000)
            .build();
        playerView.setPlayer(player);

        applySubtitleAppearance();

        playerView.setControllerVisibilityListener(new PlayerView.ControllerVisibilityListener() {
            @Override
            public void onVisibilityChanged(int visibility) {
                isControllerVisible = (visibility == View.VISIBLE);
                if (isControllerVisible) {
                    View playPause = findViewById(R.id.exo_play_pause);
                    if (playPause != null && playPause.getVisibility() == View.VISIBLE) {
                        playPause.requestFocus();
                    }
                    resetControllerHideTimer();
                } else {
                    progressHandler.removeCallbacks(hideControllerRunnable);
                    View topBar = findViewById(R.id.playerTopBar);
                    View centerControls = findViewById(R.id.playerCenterControls);
                    View controlsRoot = findViewById(R.id.playerControlsRoot);
                    if (topBar != null) topBar.setVisibility(View.VISIBLE);
                    if (centerControls != null) centerControls.setVisibility(View.VISIBLE);
                    if (controlsRoot != null) controlsRoot.setBackgroundColor(android.graphics.Color.parseColor("#99000000"));
                }
            }
        });

        player.addListener(new Player.Listener() {
            @Override
            public void onPlaybackStateChanged(int playbackState) {
                if (playbackState == Player.STATE_ENDED) {
                    // Clear saved position on completion
                    String animeSlug = getIntent().getStringExtra("animeSlug");
                    if (animeSlug != null && !animeSlug.isEmpty()) {
                        getSharedPreferences("AnimeNekoPrefs", MODE_PRIVATE)
                            .edit().remove("progress_" + animeSlug + "_" + currentIndex).apply();
                    }
                    playNext();
                }
            }

            @Override
            public void onIsPlayingChanged(boolean isPlaying) {
                if (isPlaying) {
                    resetControllerHideTimer();
                    progressHandler.removeCallbacks(skipCheckerRunnable);
                    progressHandler.post(skipCheckerRunnable);
                    progressHandler.removeCallbacks(statsCheckerRunnable);
                    progressHandler.post(statsCheckerRunnable);
                    // Reset recovery counter after 15s of stable playback so occasional CDN blips stay recoverable
                    progressHandler.removeCallbacks(resetRecoveryCountRunnable);
                    progressHandler.postDelayed(resetRecoveryCountRunnable, 15000);
                } else {
                    progressHandler.removeCallbacks(hideControllerRunnable);
                    progressHandler.removeCallbacks(skipCheckerRunnable);
                    progressHandler.removeCallbacks(statsCheckerRunnable);
                    progressHandler.removeCallbacks(resetRecoveryCountRunnable);
                }
            }

            @Override
            public void onPlayerError(androidx.media3.common.PlaybackException error) {
                android.util.Log.e("PlayerActivity", "ExoPlayer Error: " + error.getMessage(), error);
                if (isFinishing() || isDestroyed()) return;

                String errStr = (error.getMessage() != null ? error.getMessage() : "") + " " + error.getErrorCodeName();
                errStr = errStr.toLowerCase();
                boolean isCodecError = errStr.contains("mediacodec") || errStr.contains("decoder")
                        || errStr.contains("no_exceeds_capabilities") || errStr.contains("unsupported")
                        || errStr.contains("hevc") || errStr.contains("av1") || errStr.contains("dolby")
                        || errStr.contains("error_code_decoder_init_failed") || errStr.contains("error_code_decoding_failed");

                final long resumePos = (player != null && player.getCurrentPosition() > 0) ? player.getCurrentPosition() : Math.max(0L, pendingRecoveryPositionMs);
                if (resumePos > 0) {
                    savePlaybackPosition();
                }

                // Detect HTTP 403/410 (e.g. expired signedMasterUrl on VSMOV)
                boolean isExpiredOrAuthError = false;
                Throwable cause = error.getCause();
                while (cause != null) {
                    if (cause instanceof androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException) {
                        int code = ((androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException) cause).responseCode;
                        if (code == 403 || code == 410 || code == 401) {
                            isExpiredOrAuthError = true;
                        }
                        break;
                    }
                    cause = cause.getCause();
                }

                // Silent automatic recovery for transient network/CDN/signed-URL errors (e.g. VSMOV Cloudflare/B2)
                if (!isCodecError && streamRecoveryAttempts < MAX_STREAM_RECOVERY_ATTEMPTS) {
                    streamRecoveryAttempts++;
                    final int attempt = streamRecoveryAttempts;
                    if (pendingRecoveryRunnable != null) {
                        progressHandler.removeCallbacks(pendingRecoveryRunnable);
                    }

                    String curEmbed = (embeds != null && currentIndex >= 0 && currentIndex < embeds.size()) ? embeds.get(currentIndex) : "";
                    boolean isWebEmbed = curEmbed != null && !curEmbed.isEmpty()
                            && !curEmbed.contains(".m3u8") && !curEmbed.contains(".mp4")
                            && !curEmbed.contains(".mkv") && !curEmbed.startsWith("magnet:")
                            && !getIntent().getBooleanExtra("is_torrent", false);

                    final boolean shouldReloadEmbed = isWebEmbed && (isExpiredOrAuthError || attempt >= 3);
                    long delayMs = shouldReloadEmbed ? 1200L : (1500L * attempt);

                    android.util.Log.w("PlayerActivity", "Auto-recovering playback (attempt " + attempt + "/" + MAX_STREAM_RECOVERY_ATTEMPTS
                            + ", reloadEmbed=" + shouldReloadEmbed + ", resumePos=" + resumePos + ")");
                    showAutoSkipNotice(shouldReloadEmbed
                            ? ("Đang làm mới luồng phát (" + attempt + "/" + MAX_STREAM_RECOVERY_ATTEMPTS + ")...")
                            : ("Mạng chập chờn, đang kết nối lại (" + attempt + "/" + MAX_STREAM_RECOVERY_ATTEMPTS + ")..."));

                    pendingRecoveryRunnable = new Runnable() {
                        @Override
                        public void run() {
                            if (isFinishing() || isDestroyed() || player == null) return;
                            if (shouldReloadEmbed) {
                                pendingRecoveryPositionMs = resumePos;
                                startEpisode();
                            } else {
                                if (resumePos > 0) {
                                    player.seekTo(resumePos);
                                }
                                player.prepare();
                                player.play();
                            }
                        }
                    };
                    progressHandler.postDelayed(pendingRecoveryRunnable, delayMs);
                    return;
                }

                loadingLayout.setVisibility(View.GONE);

                android.app.AlertDialog.Builder builder = new android.app.AlertDialog.Builder(PlayerActivity.this, android.R.style.Theme_DeviceDefault_Dialog_Alert);
                builder.setTitle("KHÔNG THỂ PHÁT BẢN NÀY");
                if (isCodecError) {
                    builder.setMessage("Chip giải mã của TV không hỗ trợ codec/định dạng của bản phim này (ví dụ: AV1, 4K Dolby Vision, TrueHD, DTS).\n\nBạn hãy quay lại chọn bản 1080p hoặc H.264 (x264) để xem mượt mà!");
                } else {
                    builder.setMessage("Không thể phát luồng video từ nguồn này (" + error.getMessage() + ").\n\nBạn có thể thử phát lại hoặc quay lại chọn server khác!");
                }
                if (!isCodecError) {
                    builder.setNeutralButton("Thử phát lại", new android.content.DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(android.content.DialogInterface dialog, int which) {
                            streamRecoveryAttempts = 0;
                            pendingRecoveryPositionMs = resumePos;
                            startEpisode();
                        }
                    });
                }
                builder.setPositiveButton("Quay lại chọn bản khác", new android.content.DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(android.content.DialogInterface dialog, int which) {
                        finish();
                    }
                });
                builder.setCancelable(false);
                try {
                    builder.show();
                } catch (Exception e) {
                    Toast.makeText(PlayerActivity.this, "Lỗi phát video! Vui lòng thử lại hoặc chọn nguồn khác.", Toast.LENGTH_LONG).show();
                }
            }
        });

        // Initialize hidden WebView for stream parsing with full browser capability
        hiddenWebView.getSettings().setJavaScriptEnabled(true);
        hiddenWebView.getSettings().setDomStorageEnabled(true);
        hiddenWebView.getSettings().setDatabaseEnabled(true);
        hiddenWebView.getSettings().setMediaPlaybackRequiresUserGesture(false);
        hiddenWebView.getSettings().setUserAgentString("Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36");

        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.LOLLIPOP) {
            hiddenWebView.getSettings().setMixedContentMode(android.webkit.WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);
            android.webkit.CookieManager.getInstance().setAcceptThirdPartyCookies(hiddenWebView, true);
        }
        android.webkit.CookieManager.getInstance().setAcceptCookie(true);

        hiddenWebView.addJavascriptInterface(new Object() {
            @android.webkit.JavascriptInterface
            public void onPlaylistCaptured(final String playlistText, final String baseUrl) {
                android.util.Log.d("PlayerActivity", "JS Interface captured playlist from: " + baseUrl);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        processAndPlayPlaylist(playlistText, baseUrl);
                    }
                });
            }
        }, "JSInterface");

        hiddenWebView.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageStarted(WebView view, String url, android.graphics.Bitmap favicon) {
                super.onPageStarted(view, url, favicon);
                injectCaptureScript(view);
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                super.onPageFinished(view, url);
                injectCaptureScript(view);
            }

            @Override
            public android.webkit.WebResourceResponse shouldInterceptRequest(WebView view, android.webkit.WebResourceRequest request) {
                final String url = request.getUrl().toString();
                android.util.Log.d("PlayerActivity", "WebView Intercept: " + url);
                
                // Intercept and bypass DevTools detection reload loop!
                if (url.contains("devtools.js")) {
                    String mockJs = "window.devtoolsDetector = { launch: function(){}, addListener: function(c){} };";
                    return new android.webkit.WebResourceResponse(
                        "application/javascript",
                        "UTF-8",
                        new java.io.ByteArrayInputStream(mockJs.getBytes())
                    );
                }

                boolean isBase64Path = false;
                try {
                    String path = request.getUrl().getPath();
                    String host = request.getUrl().getHost();
                    if (path != null && path.startsWith("/")) {
                        String segment = path.substring(1);
                        if (segment.length() > 50 && !segment.contains(".") && !segment.contains("/")) {
                            if (host == null || !host.contains("streamc")) {
                                isBase64Path = true;
                            }
                        }
                    }
                } catch (Exception e) {}

                if ((url.contains(".m3u8") || isBase64Path) && !url.contains("embed.php") && !url.contains("player.js") && !isM3u8Captured) {
                    isM3u8Captured = true;
                    android.util.Log.d("PlayerActivity", "Captured M3U8 Stream URL: " + url + " (isBase64Path=" + isBase64Path + ")");
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            playVideoStream(url);
                        }
                    });
                }
                return super.shouldInterceptRequest(view, request);
            }

            @Override
            public void onReceivedSslError(WebView view, android.webkit.SslErrorHandler handler, android.net.http.SslError error) {
                android.util.Log.w("PlayerActivity", "WebView SSL Error: " + error.toString());
                handler.proceed(); // Bypass SSL errors (important for older Android TV boxes)
            }

            @Override
            public void onReceivedError(WebView view, int errorCode, String description, String failingUrl) {
                android.util.Log.e("PlayerActivity", "WebView Error: " + description + " for URL: " + failingUrl);
                super.onReceivedError(view, errorCode, description, failingUrl);
            }
        });

        hiddenWebView.setWebChromeClient(new android.webkit.WebChromeClient() {
            @Override
            public boolean onConsoleMessage(android.webkit.ConsoleMessage consoleMessage) {
                android.util.Log.d("PlayerActivity", "JS Console: " + consoleMessage.message() + 
                    " -- From line " + consoleMessage.lineNumber() + " of " + consoleMessage.sourceId());
                return true;
            }

            @Override
            public boolean onJsAlert(WebView view, String url, String message, android.webkit.JsResult result) {
                android.util.Log.w("PlayerActivity", "Suppressed WebView JS Alert from " + url + ": " + message);
                result.cancel();
                return true;
            }

            @Override
            public boolean onJsConfirm(WebView view, String url, String message, android.webkit.JsResult result) {
                android.util.Log.w("PlayerActivity", "Suppressed WebView JS Confirm from " + url + ": " + message);
                result.cancel();
                return true;
            }

            @Override
            public boolean onJsPrompt(WebView view, String url, String message, String defaultValue, android.webkit.JsPromptResult result) {
                android.util.Log.w("PlayerActivity", "Suppressed WebView JS Prompt from " + url + ": " + message);
                result.cancel();
                return true;
            }
        });

        // Enable web contents debugging for Chrome remote inspection
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.KITKAT) {
            WebView.setWebContentsDebuggingEnabled(true);
        }

        // Add native JavascriptInterface for devtoolsDetector to prevent page reload loops
        hiddenWebView.addJavascriptInterface(new Object() {
            @android.webkit.JavascriptInterface
            public void launch() {
                android.util.Log.d("PlayerActivity", "JS Interface: devtoolsDetector.launch() invoked");
            }
            @android.webkit.JavascriptInterface
            public void addListener(Object listener) {
                android.util.Log.d("PlayerActivity", "JS Interface: devtoolsDetector.addListener() invoked");
            }
        }, "devtoolsDetector");

        startEpisode();
    }

    private android.os.Handler progressHandler = new android.os.Handler();
    private Runnable saveProgressRunnable = new Runnable() {
        @Override
        public void run() {
            savePlaybackPosition();
            progressHandler.postDelayed(this, 5000);
        }
    };

    private Runnable skipCheckerRunnable = new Runnable() {
        @Override
        public void run() {
            checkAndHandleSkip();
            if (player != null && player.isPlaying()) {
                progressHandler.postDelayed(this, 500);
            }
        }
    };

    private void updateAutoSkipToggleUI() {
        if (btnToggleAutoSkip != null) {
            btnToggleAutoSkip.setSelected(isAutoSkipEnabled);
            btnToggleAutoSkip.setColorFilter(isAutoSkipEnabled ? 0xffe8c77b : 0xff988f82);
        }
    }

    private void resetSkipState() {
        opStartTimeMs = -1;
        opEndTimeMs = -1;
        recapStartTimeMs = -1;
        recapEndTimeMs = -1;
        edStartTimeMs = -1;
        edEndTimeMs = -1;
        hasAutoSkippedOp = false;
        hasAutoSkippedRecap = false;
        hasAutoSkippedEd = false;
        hasFetchedSkipTimes = false;
        skipSourceName = "";
        detectedAdRangesMs.clear();
        lastAdSkipElapsedMs = 0;
        currentSkipIsNextEpisode = false;
        if (skipButtonContainer != null) skipButtonContainer.setVisibility(View.GONE);
        if (txtAutoSkipNotice != null) txtAutoSkipNotice.setVisibility(View.GONE);
    }

    private int extractSeasonNumber(String title, String originTitle) {
        if (currentSeason > 0) return currentSeason;
        String combined = (originTitle != null ? originTitle : "") + " " + (title != null ? title : "");
        java.util.regex.Matcher m = java.util.regex.Pattern
                .compile("(?:Season|Phần|SS|Part|S)\\s*0*(\\d+)", java.util.regex.Pattern.CASE_INSENSITIVE)
                .matcher(combined);
        if (m.find()) {
            try { return Integer.parseInt(m.group(1)); } catch (Exception ignored) {}
        }
        return 1;
    }

    private String cleanSkipSearchTitle(String raw) {
        if (raw == null) return "";
        return raw.replaceAll("\\([^)]*\\)", " ")
                .replaceAll("\\[[^]]*\\]", " ")
                .replaceAll("(?i)(Phần|Season|SS|Part|Tập|Tap|Movie|Full|Vietsub|Thuyết Minh|Lồng Tiếng)\\s*\\d*", " ")
                .replaceAll("[:\\-–_]", " ")
                .replaceAll("\\s+", " ")
                .trim();
    }

    private int resolveMalIdSynced(String cleanTitle, int seasonNumber) {
        try {
            String queryTerm = seasonNumber > 1 ? (cleanTitle + " Season " + seasonNumber) : cleanTitle;
            org.json.JSONArray candidates = fetchJikanCandidates(queryTerm, true);
            if ((candidates == null || candidates.length() == 0) && seasonNumber > 1) {
                candidates = fetchJikanCandidates(cleanTitle, true);
            }
            if (candidates == null || candidates.length() == 0) {
                candidates = fetchJikanCandidates(cleanTitle, false);
            }
            if (candidates == null || candidates.length() == 0) return -1;

            String normQ = cleanTitle.toLowerCase();
            int bestId = -1;
            double bestScore = -1;
            for (int i = 0; i < candidates.length(); i++) {
                org.json.JSONObject item = candidates.optJSONObject(i);
                if (item == null) continue;
                int malId = item.optInt("mal_id", -1);
                if (malId <= 0) continue;

                java.util.ArrayList<String> titles = new java.util.ArrayList<>();
                String t1 = item.optString("title", "");
                String t2 = item.optString("title_english", "");
                if (!t1.isEmpty()) titles.add(t1.toLowerCase());
                if (!t2.isEmpty()) titles.add(t2.toLowerCase());
                org.json.JSONArray syns = item.optJSONArray("title_synonyms");
                if (syns != null) {
                    for (int s = 0; s < syns.length(); s++) {
                        String st = syns.optString(s, "");
                        if (!st.isEmpty()) titles.add(st.toLowerCase());
                    }
                }

                double score = 0;
                boolean exact = false, starts = false, includes = false, hasSeason = false;
                String sNum = String.valueOf(seasonNumber);
                for (String t : titles) {
                    if (t.equals(normQ)) exact = true;
                    else if (t.startsWith(normQ)) starts = true;
                    else if (t.contains(normQ)) includes = true;
                    if (seasonNumber > 1 && t.contains(sNum)) hasSeason = true;
                }
                if (exact) score += 100;
                else if (starts) score += 60;
                else if (includes) score += 30;
                if ("TV".equalsIgnoreCase(item.optString("type", ""))) score += 25;
                if (hasSeason) score += 20;
                score += Math.min(item.optInt("members", 0) / 100000.0, 15.0);

                if (score > bestScore) {
                    bestScore = score;
                    bestId = malId;
                }
            }
            return bestId;
        } catch (Exception e) {
            return -1;
        }
    }

    private org.json.JSONArray fetchJikanCandidates(String term, boolean onlyTv) {
        try {
            String url = "https://api.jikan.moe/v4/anime?q=" + java.net.URLEncoder.encode(term, "UTF-8")
                    + "&limit=6" + (onlyTv ? "&type=tv" : "");
            String resp = NetworkUtils.fetchString(url);
            if (resp != null && !resp.isEmpty()) {
                return new org.json.JSONObject(resp).optJSONArray("data");
            }
        } catch (Exception ignored) {}
        return null;
    }

    private String resolveImdbIdSynced(String cleanTitle) {
        // 1. Try TVMaze (same as Web)
        try {
            String tvMazeUrl = "https://api.tvmaze.com/search/shows?q=" + java.net.URLEncoder.encode(cleanTitle, "UTF-8");
            String resp = NetworkUtils.fetchString(tvMazeUrl);
            if (resp != null && !resp.isEmpty()) {
                org.json.JSONArray arr = new org.json.JSONArray(resp);
                for (int i = 0; i < Math.min(arr.length(), 5); i++) {
                    org.json.JSONObject show = arr.optJSONObject(i) != null ? arr.optJSONObject(i).optJSONObject("show") : null;
                    org.json.JSONObject ext = show != null ? show.optJSONObject("externals") : null;
                    String imdb = ext != null ? ext.optString("imdb", "") : "";
                    if (imdb != null && !imdb.isEmpty() && !"null".equalsIgnoreCase(imdb)) {
                        return imdb;
                    }
                }
            }
        } catch (Exception ignored) {}

        // 2. Fallback to TMDb external_ids
        try {
            String tmdbSearch = "https://api.themoviedb.org/3/search/tv?api_key=e69622d0fb7be43d9fb5a287c80521ca&query="
                    + java.net.URLEncoder.encode(cleanTitle, "UTF-8");
            String tmdbResp = NetworkUtils.fetchString(tmdbSearch);
            if (tmdbResp != null) {
                org.json.JSONArray tmdbResults = new org.json.JSONObject(tmdbResp).optJSONArray("results");
                if (tmdbResults != null && tmdbResults.length() > 0) {
                    int tvId = tmdbResults.getJSONObject(0).optInt("id", 0);
                    if (tvId > 0) {
                        String extUrl = "https://api.themoviedb.org/3/tv/" + tvId + "/external_ids?api_key=e69622d0fb7be43d9fb5a287c80521ca";
                        String extResp = NetworkUtils.fetchString(extUrl);
                        if (extResp != null) {
                            String imdb = new org.json.JSONObject(extResp).optString("imdb_id", "");
                            if (imdb != null && !imdb.isEmpty() && !"null".equalsIgnoreCase(imdb)) {
                                return imdb;
                            }
                        }
                    }
                }
            }
        } catch (Exception ignored) {}
        return "";
    }

    private void fetchAniSkipTimes() {
        if (hasFetchedSkipTimes) return;
        hasFetchedSkipTimes = true;

        final String currentEpLabel = (names != null && currentIndex < names.size()) ? names.get(currentIndex) : "";
        if (currentEpLabel != null && currentEpLabel.trim().matches("(?i)^(full|hd|fhd)$")) {
            return;
        }
        final int episodeNum = extractEpisodeNumber();
        final String origTitle = getIntent().getStringExtra("animeOriginalTitle");
        final int seasonNumber = extractSeasonNumber(animeName, origTitle);
        final String rawTitle = (origTitle != null && !origTitle.trim().isEmpty()) ? origTitle : animeName;
        final String cleanTitle = cleanSkipSearchTitle(rawTitle);
        if (cleanTitle.isEmpty()) return;

        final long durationSec = (player != null && player.getDuration() > 60000) ? Math.round(player.getDuration() / 1000.0) : 0;

        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND);

                    // 1. IntroDB /segments FIRST (fast ~300ms via TVMaze -> IMDb; never blocked by slow Jikan!)
                    if (currentImdbId == null || currentImdbId.isEmpty()) {
                        currentImdbId = resolveImdbIdSynced(cleanTitle);
                    }
                    if (currentImdbId != null && !currentImdbId.isEmpty()) {
                        String introDbUrl = "https://api.introdb.app/segments?imdb_id="
                                + java.net.URLEncoder.encode(currentImdbId, "UTF-8")
                                + "&season=" + seasonNumber + "&episode=" + episodeNum;
                        String introDbResp = NetworkUtils.fetchString(introDbUrl);
                        if (introDbResp != null && !introDbResp.isEmpty()) {
                            org.json.JSONObject data = new org.json.JSONObject(introDbResp);
                            org.json.JSONObject intro = data.optJSONObject("intro");
                            if (intro != null && intro.has("start_sec") && intro.has("end_sec")) {
                                double s = intro.optDouble("start_sec", -1);
                                double e = intro.optDouble("end_sec", -1);
                                if (s >= 0 && e > s) {
                                    opStartTimeMs = (long) (s * 1000);
                                    opEndTimeMs = (long) (e * 1000);
                                }
                            }
                            org.json.JSONObject recap = data.optJSONObject("recap");
                            if (recap != null && recap.has("start_sec") && recap.has("end_sec")) {
                                double s = recap.optDouble("start_sec", -1);
                                double e = recap.optDouble("end_sec", -1);
                                if (s >= 0 && e > s) {
                                    recapStartTimeMs = (long) (s * 1000);
                                    recapEndTimeMs = (long) (e * 1000);
                                }
                            }
                            org.json.JSONObject outro = data.optJSONObject("outro");
                            if (outro != null && outro.has("start_sec") && outro.has("end_sec")) {
                                double s = outro.optDouble("start_sec", -1);
                                double e = outro.optDouble("end_sec", -1);
                                if (s >= 0 && e > s) {
                                    edStartTimeMs = (long) (s * 1000);
                                    edEndTimeMs = (long) (e * 1000);
                                }
                            }
                            if (opStartTimeMs >= 0 || recapStartTimeMs >= 0 || edStartTimeMs >= 0) {
                                skipSourceName = "IntroDB";
                            }
                        }
                    }

                    // 2. AniSkip v2 fallback/supplement (only if op, recap, or ed is still missing)
                    if (opStartTimeMs < 0 || recapStartTimeMs < 0 || edStartTimeMs < 0) {
                        if (currentMalId <= 0) {
                            currentMalId = resolveMalIdSynced(cleanTitle, seasonNumber);
                        }
                        if (currentMalId > 0) {
                            String aniskipResp = fetchAniSkipJson(currentMalId, episodeNum, durationSec);
                            org.json.JSONObject aniskipJson = aniskipResp != null ? new org.json.JSONObject(aniskipResp) : null;
                            if ((aniskipJson == null || !aniskipJson.optBoolean("found", false)) && durationSec > 0) {
                                aniskipResp = fetchAniSkipJson(currentMalId, episodeNum, 0);
                                aniskipJson = aniskipResp != null ? new org.json.JSONObject(aniskipResp) : null;
                            }
                            if (aniskipJson != null && aniskipJson.optBoolean("found", false)) {
                                org.json.JSONArray results = aniskipJson.optJSONArray("results");
                                if (results != null) {
                                    boolean gotAniSkip = false;
                                    for (int i = 0; i < results.length(); i++) {
                                        org.json.JSONObject res = results.optJSONObject(i);
                                        if (res == null) continue;
                                        String skipType = res.optString("skipType", "").toLowerCase();
                                        org.json.JSONObject interval = res.optJSONObject("interval");
                                        if (interval == null) continue;
                                        double startSec = interval.optDouble("startTime", -1);
                                        double endSec = interval.optDouble("endTime", -1);
                                        if (startSec < 0 || endSec <= startSec) continue;

                                        if (("op".equals(skipType) || "mixed-op".equals(skipType)) && opStartTimeMs < 0) {
                                            opStartTimeMs = (long) (startSec * 1000);
                                            opEndTimeMs = (long) (endSec * 1000);
                                            gotAniSkip = true;
                                        } else if ("recap".equals(skipType) && recapStartTimeMs < 0) {
                                            recapStartTimeMs = (long) (startSec * 1000);
                                            recapEndTimeMs = (long) (endSec * 1000);
                                            gotAniSkip = true;
                                        } else if (("ed".equals(skipType) || "mixed-ed".equals(skipType)) && edStartTimeMs < 0) {
                                            edStartTimeMs = (long) (startSec * 1000);
                                            edEndTimeMs = (long) (endSec * 1000);
                                            gotAniSkip = true;
                                        }
                                    }
                                    if (gotAniSkip) {
                                        skipSourceName = skipSourceName.isEmpty() ? "AniSkip" : "IntroDB + AniSkip";
                                    }
                                }
                            }
                        }
                    }
                } catch (Exception e) {
                    android.util.Log.w("PlayerActivity", "Skip timestamps search error: " + e.getMessage());
                }
            }
        }).start();
    }

    private String fetchAniSkipJson(int malId, int epNumber, long episodeLengthSec) {
        try {
            String url = "https://api.aniskip.com/v2/skip-times/" + malId + "/" + epNumber
                    + "?types=op&types=ed&types=mixed-op&types=mixed-ed&types=recap&episodeLength=" + episodeLengthSec;
            return NetworkUtils.fetchString(url);
        } catch (Exception e) {
            return null;
        }
    }

    private int extractEpisodeNumber() {
        try {
            if (names != null && currentIndex < names.size()) {
                String epName = names.get(currentIndex);
                java.util.regex.Matcher m = java.util.regex.Pattern.compile("\\d+").matcher(epName);
                if (m.find()) {
                    return Integer.parseInt(m.group());
                }
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
        return currentIndex + 1;
    }

    private void detectHlsAdRangesAsync(final String m3u8Url) {
        if (m3u8Url == null || !m3u8Url.contains(".m3u8")) return;
        detectedAdRangesMs.clear();
        lastAdSkipElapsedMs = 0;
        currentSkipIsNextEpisode = false;
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND);
                    String text;
                    if (m3u8Url.startsWith("file://")) {
                        java.io.File f = new java.io.File(android.net.Uri.parse(m3u8Url).getPath());
                        if (!f.exists()) return;
                        java.io.BufferedReader br = new java.io.BufferedReader(new java.io.FileReader(f));
                        StringBuilder sb = new StringBuilder();
                        String l;
                        while ((l = br.readLine()) != null) sb.append(l).append('\n');
                        br.close();
                        text = sb.toString();
                    } else {
                        text = NetworkUtils.fetchString(m3u8Url);
                    }
                    if (text == null || text.isEmpty()) return;
                    String mediaUrl = m3u8Url;

                    if (text.contains("#EXT-X-STREAM-INF")) {
                        String[] masterLines = text.split("\\r?\\n");
                        for (String raw : masterLines) {
                            String line = raw.trim();
                            if (!line.isEmpty() && !line.startsWith("#")) {
                                mediaUrl = new java.net.URI(m3u8Url).resolve(line).toString();
                                String subText = NetworkUtils.fetchString(mediaUrl);
                                if (subText != null && !subText.isEmpty()) {
                                    text = subText;
                                }
                                break;
                            }
                        }
                    }

                    // Parse all discontinuity blocks first so we know the dominant movie segment prefix
                    String[] lines = text.split("\\r?\\n");
                    java.util.List<double[]> blockTimes = new java.util.ArrayList<>();
                    java.util.List<String> blockFirstUris = new java.util.ArrayList<>();
                    double elapsedSec = 0.0;
                    double blockStartSec = 0.0;
                    double blockDurSec = 0.0;
                    double pendingDurSec = 0.0;
                    String firstUri = "";

                    for (String raw : lines) {
                        String line = raw.trim();
                        if (line.isEmpty()) continue;
                        if (line.startsWith("#EXTINF:")) {
                            int commaIdx = line.indexOf(',');
                            String numStr = commaIdx > 8 ? line.substring(8, commaIdx) : line.substring(8);
                            try {
                                pendingDurSec = Double.parseDouble(numStr.trim());
                            } catch (Exception ignored) {
                                pendingDurSec = 0.0;
                            }
                        } else if ("#EXT-X-DISCONTINUITY".equals(line)) {
                            if (!firstUri.isEmpty() && blockDurSec > 0.0) {
                                blockTimes.add(new double[]{ blockStartSec, elapsedSec, blockDurSec });
                                blockFirstUris.add(firstUri);
                            }
                            blockStartSec = elapsedSec;
                            blockDurSec = 0.0;
                            firstUri = "";
                        } else if (!line.startsWith("#")) {
                            if (firstUri.isEmpty()) firstUri = line;
                            elapsedSec += pendingDurSec;
                            blockDurSec += pendingDurSec;
                            pendingDurSec = 0.0;
                        }
                    }
                    if (!firstUri.isEmpty() && blockDurSec > 0.0) {
                        blockTimes.add(new double[]{ blockStartSec, elapsedSec, blockDurSec });
                        blockFirstUris.add(firstUri);
                    }

                    // Find the dominant movie segment prefix (longest total duration block)
                    String dominantPrefix = "";
                    double maxDur = 0.0;
                    for (int i = 0; i < blockTimes.size(); i++) {
                        if (blockTimes.get(i)[2] > maxDur) {
                            maxDur = blockTimes.get(i)[2];
                            dominantPrefix = extractSegmentPrefix(blockFirstUris.get(i));
                        }
                    }

                    java.util.List<long[]> found = new java.util.ArrayList<>();
                    for (int i = 0; i < blockTimes.size(); i++) {
                        double bStart = blockTimes.get(i)[0];
                        double bEnd = blockTimes.get(i)[1];
                        double bDur = blockTimes.get(i)[2];
                        String uri = blockFirstUris.get(i);
                        if (bDur < 5.0 || bDur > 120.0) continue;
                        // Match explicit ad paths OR short mid-roll discontinuity blocks from a different path/host than the main movie
                        boolean explicitAd = isInjectedAdSegmentPath(uri);
                        boolean foreignMidroll = (blockTimes.size() >= 3 && i > 0 && i < blockTimes.size() - 1
                                && maxDur >= 180.0
                                && !dominantPrefix.isEmpty()
                                && !dominantPrefix.equals(extractSegmentPrefix(uri)));
                        if (explicitAd || foreignMidroll) {
                            found.add(new long[] {
                                    Math.round(bStart * 1000.0),
                                    Math.round(bEnd * 1000.0)
                            });
                        }
                    }

                    if (!found.isEmpty() && m3u8Url.equals(currentVideoUrl)) {
                        detectedAdRangesMs.clear();
                        detectedAdRangesMs.addAll(found);
                        android.util.Log.d("PlayerActivity", "Detected " + found.size() + " HLS ad block(s)");
                    }
                } catch (Exception e) {
                    android.util.Log.w("PlayerActivity", "HLS ad detection skipped: " + e.getMessage());
                }
            }
        }).start();
    }

    private String extractSegmentPrefix(String uri) {
        if (uri == null) return "";
        String clean = uri.trim().toLowerCase();
        int q = clean.indexOf('?');
        if (q >= 0) clean = clean.substring(0, q);
        int lastSlash = clean.lastIndexOf('/');
        return lastSlash >= 0 ? clean.substring(0, lastSlash + 1) : "__relative__";
    }

    private boolean isInjectedAdSegmentPath(String uri) {
        if (uri == null || uri.isEmpty()) return false;
        String lower = uri.toLowerCase();
        if (lower.matches("^convertv\\d+/.*")) return false;
        return lower.matches("^/v\\d+/[^/]+/segment_\\d+.*")
                || lower.contains("/ad/")
                || lower.contains("/ads/")
                || lower.contains("adjump")
                || lower.contains("quangcao")
                || lower.contains("/promo/")
                || (lower.startsWith("/") && lower.matches(".*/segment_\\d+\\.ts.*"));
    }

    private void checkAndHandleSkip() {
        if (player == null) return;
        final long pos = player.getCurrentPosition();
        final long duration = player.getDuration();

        // Dynamically skip injected HLS mid-roll ad discontinuity blocks (respects user toggle)
        if (isAutoSkipAdsEnabled && !detectedAdRangesMs.isEmpty()) {
            long now = android.os.SystemClock.elapsedRealtime();
            if (now - lastAdSkipElapsedMs > 2000L) {
                for (long[] range : detectedAdRangesMs) {
                    if (pos >= range[0] - 350 && pos < range[1] - 400) {
                        lastAdSkipElapsedMs = now;
                        long target = duration > 0 ? Math.min(range[1] + 150, duration - 1000) : (range[1] + 150);
                        player.seekTo(target);
                        long adSec = Math.max(1, Math.round((range[1] - range[0]) / 1000.0));
                        showAutoSkipNotice("Đã bỏ qua quảng cáo (" + adSec + "s)");
                        return;
                    }
                }
            }
        }

        // Only skip using verified AniSkip / IntroDB timestamps (synced with Web — no blind guessing)
        boolean inOp = (opStartTimeMs >= 0 && opEndTimeMs > opStartTimeMs && pos >= opStartTimeMs && pos < opEndTimeMs - 500);
        boolean inRecap = (recapStartTimeMs >= 0 && recapEndTimeMs > recapStartTimeMs && pos >= recapStartTimeMs && pos < recapEndTimeMs - 500);
        boolean inEd = (edStartTimeMs >= 0 && edEndTimeMs > edStartTimeMs && pos >= edStartTimeMs && pos < edEndTimeMs - 500);
        String sourceTag = (skipSourceName != null && !skipSourceName.isEmpty()) ? (" · " + skipSourceName) : "";

        if (inOp) {
            long target = duration > 0 ? Math.min(opEndTimeMs, duration - 1000) : opEndTimeMs;
            currentSkipIsNextEpisode = false;
            if (isAutoSkipEnabled && !hasAutoSkippedOp) {
                hasAutoSkippedOp = true;
                player.seekTo(target);
                showAutoSkipNotice("Đã tự động bỏ qua Intro" + sourceTag);
                hideSkipButton();
            } else if (!isAutoSkipEnabled) {
                showSkipButton("Bỏ qua Intro", target);
            }
        } else if (inRecap) {
            long target = duration > 0 ? Math.min(recapEndTimeMs, duration - 1000) : recapEndTimeMs;
            currentSkipIsNextEpisode = false;
            if (isAutoSkipEnabled && !hasAutoSkippedRecap) {
                hasAutoSkippedRecap = true;
                player.seekTo(target);
                showAutoSkipNotice("Đã tự động bỏ qua Recap" + sourceTag);
                hideSkipButton();
            } else if (!isAutoSkipEnabled) {
                showSkipButton("Bỏ qua Recap", target);
            }
        } else if (inEd) {
            long target = duration > 0 ? Math.min(edEndTimeMs, duration - 1000) : edEndTimeMs;
            boolean hasNextEp = (embeds != null && currentIndex + 1 < embeds.size());
            if (isAutoSkipEnabled && !hasAutoSkippedEd) {
                hasAutoSkippedEd = true;
                hideSkipButton();
                if (hasNextEp) {
                    showAutoSkipNotice("Chuyển tập tiếp theo (Outro" + sourceTag + ")");
                    playNext();
                } else {
                    player.seekTo(target);
                    showAutoSkipNotice("Đã tự động bỏ qua Outro" + sourceTag);
                }
            } else if (!isAutoSkipEnabled) {
                currentSkipIsNextEpisode = hasNextEp;
                showSkipButton(hasNextEp ? "Tập tiếp theo" : "Bỏ qua Outro", target);
            }
        } else {
            currentSkipIsNextEpisode = false;
            hideSkipButton();
        }
    }

    private long currentSkipTargetMs = -1;

    private void showSkipButton(final String label, final long targetMs) {
        currentSkipTargetMs = targetMs;
        if (skipButtonContainer != null && btnSkipIntroOutro != null) {
            btnSkipIntroOutro.setText(label);
            if (skipButtonContainer.getVisibility() != View.VISIBLE) {
                skipButtonContainer.setVisibility(View.VISIBLE);
                skipButtonContainer.animate().alpha(1.0f).setDuration(250).start();
            }
        }
    }

    private void hideSkipButton() {
        if (skipButtonContainer != null && skipButtonContainer.getVisibility() == View.VISIBLE) {
            skipButtonContainer.animate().alpha(0.0f).setDuration(250).withEndAction(new Runnable() {
                @Override
                public void run() {
                    skipButtonContainer.setVisibility(View.GONE);
                }
            }).start();
        }
    }

    private void performManualSkip() {
        if (player == null) return;
        if (currentSkipIsNextEpisode && embeds != null && currentIndex + 1 < embeds.size()) {
            currentSkipIsNextEpisode = false;
            hideSkipButton();
            showAutoSkipNotice("Đang chuyển tập tiếp theo...");
            playNext();
            return;
        }
        if (currentSkipTargetMs > 0) {
            player.seekTo(currentSkipTargetMs);
            hideSkipButton();
            showAutoSkipNotice("Đã bỏ qua");
        }
    }

    private void showAutoSkipNotice(final String message) {
        if (message == null || message.isEmpty()) return;
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                if (txtAutoSkipNotice != null && !isFinishing() && !isDestroyed()) {
                    txtAutoSkipNotice.setText(message);
                    txtAutoSkipNotice.setVisibility(View.VISIBLE);
                    txtAutoSkipNotice.animate().cancel();
                    txtAutoSkipNotice.setAlpha(0f);
                    txtAutoSkipNotice.animate().alpha(1.0f).setDuration(220).start();

                    txtAutoSkipNotice.removeCallbacks(hideNoticeRunnable);
                    txtAutoSkipNotice.postDelayed(hideNoticeRunnable, 2600);
                }
            }
        });
    }

    private final Runnable hideNoticeRunnable = new Runnable() {
        @Override
        public void run() {
            if (txtAutoSkipNotice != null && txtAutoSkipNotice.getVisibility() == View.VISIBLE) {
                txtAutoSkipNotice.animate().alpha(0.0f).setDuration(300).withEndAction(new Runnable() {
                    @Override
                    public void run() {
                        txtAutoSkipNotice.setVisibility(View.GONE);
                    }
                }).start();
            }
        }
    };

    private void showSeekIndicator(int deltaSec, long newPosMs, long durationMs) {
        if (seekIndicatorContainer == null || txtSeekDelta == null) return;

        if ((deltaSec > 0 && accumulatedSeekSec < 0) || (deltaSec < 0 && accumulatedSeekSec > 0)) {
            accumulatedSeekSec = 0;
        }
        accumulatedSeekSec += deltaSec;

        if (imgSeekIndicator != null) {
            imgSeekIndicator.setImageResource(accumulatedSeekSec >= 0 ? R.drawable.ic_player_forward : R.drawable.ic_player_rewind);
        }
        txtSeekDelta.setText((accumulatedSeekSec > 0 ? "+" : "") + accumulatedSeekSec + "s");

        if (txtSeekTargetTime != null) {
            String timeText = durationMs > 0
                    ? (formatTime(newPosMs) + " / " + formatTime(durationMs))
                    : formatTime(newPosMs);
            txtSeekTargetTime.setText(timeText);
        }

        seekIndicatorContainer.animate().cancel();
        if (seekIndicatorContainer.getVisibility() != View.VISIBLE) {
            seekIndicatorContainer.setAlpha(0f);
            seekIndicatorContainer.setVisibility(View.VISIBLE);
        }
        seekIndicatorContainer.animate().alpha(1.0f).setDuration(120).start();

        progressHandler.removeCallbacks(hideSeekIndicatorRunnable);
        progressHandler.postDelayed(hideSeekIndicatorRunnable, 1200);
    }

    private final Runnable hideSeekIndicatorRunnable = new Runnable() {
        @Override
        public void run() {
            accumulatedSeekSec = 0;
            if (seekIndicatorContainer != null && seekIndicatorContainer.getVisibility() == View.VISIBLE) {
                seekIndicatorContainer.animate().alpha(0.0f).setDuration(220).withEndAction(new Runnable() {
                    @Override
                    public void run() {
                        seekIndicatorContainer.setVisibility(View.GONE);
                    }
                }).start();
            }
        }
    };

    private Runnable hideControllerRunnable = new Runnable() {
        @Override
        public void run() {
            if (player != null && player.isPlaying() && playerView != null) {
                playerView.hideController();
            }
        }
    };

    private void resetControllerHideTimer() {
        progressHandler.removeCallbacks(hideControllerRunnable);
        if (player != null && player.isPlaying()) {
            progressHandler.postDelayed(hideControllerRunnable, 3000);
        }
    }

    private long getCloudSyncedPositionMs(android.content.SharedPreferences prefs, String slug, String currentEpName) {
        if (prefs == null || slug == null || slug.isEmpty()) return 0L;
        try {
            String historyStr = prefs.getString("history", "[]");
            org.json.JSONArray arr = new org.json.JSONArray(historyStr);
            for (int i = 0; i < arr.length(); i++) {
                org.json.JSONObject item = arr.optJSONObject(i);
                if (item == null || !slug.equals(item.optString("slug", ""))) continue;
                org.json.JSONObject watchedEp = item.optJSONObject("watchedEpisode");
                if (watchedEp == null) continue;

                long pos = watchedEp.optLong("position", 0L);
                long dur = watchedEp.optLong("duration", 0L);
                if (pos <= 0L) continue;
                // Handle legacy/seconds values safely: if duration is also small (< 10000), convert seconds -> ms
                if (pos < 10000L && dur > 0L && dur < 10000L) {
                    pos = pos * 1000L;
                }
                if (pos < 5000L) continue;

                String cloudEpName = watchedEp.optString("name", "").trim();
                boolean isSingle = (names == null || names.size() <= 1);
                if (isSingle || cloudEpName.isEmpty() || currentEpName == null || currentEpName.trim().isEmpty()) {
                    return pos;
                }
                if (cloudEpName.equalsIgnoreCase(currentEpName.trim())) {
                    return pos;
                }
                // Match by extracted episode number (e.g. "Tập 05" vs "5")
                java.util.regex.Matcher mCloud = java.util.regex.Pattern.compile("(\\d+)").matcher(cloudEpName);
                java.util.regex.Matcher mCur = java.util.regex.Pattern.compile("(\\d+)").matcher(currentEpName);
                if (mCloud.find() && mCur.find()) {
                    try {
                        if (Integer.parseInt(mCloud.group(1)) == Integer.parseInt(mCur.group(1))) {
                            return pos;
                        }
                    } catch (NumberFormatException ignored) {}
                }
            }
        } catch (Throwable ignored) {}
        return 0L;
    }

    private void savePlaybackPosition() {
        if (player != null) {
            long position = player.getCurrentPosition();
            long duration = player.getDuration();
            if (position > 0 && duration > 0) {
                String animeSlug = getIntent().getStringExtra("animeSlug");
                if (animeSlug != null && !animeSlug.isEmpty()) {
                    android.content.SharedPreferences prefs = getSharedPreferences("AnimeNekoPrefs", MODE_PRIVATE);
                    // Reset progress if watched > 90% or only 5 minutes (300k ms) left
                    if (position > duration * 0.90 || position > duration - 300000) {
                        prefs.edit().remove("progress_" + animeSlug + "_" + currentIndex).apply();
                    } else {
                        prefs.edit().putLong("progress_" + animeSlug + "_" + currentIndex, position).apply();
                    }
                    saveToHistory();
                }
            }
        }
    }

    private void saveToHistory() {
        String animeSlug = getIntent().getStringExtra("animeSlug");
        if (animeSlug == null || animeSlug.isEmpty()) return;

        android.content.SharedPreferences prefs = getSharedPreferences("AnimeNekoPrefs", MODE_PRIVATE);
        String histStr = prefs.getString("history", "[]");
        try {
            org.json.JSONArray histArray = new org.json.JSONArray(histStr);
            org.json.JSONArray newArray = new org.json.JSONArray();

            org.json.JSONObject item = new org.json.JSONObject();
            item.put("slug", animeSlug);
            item.put("name", getIntent().getStringExtra("animeName"));
            item.put("thumb_url", getIntent().getStringExtra("animeThumb"));
            item.put("poster_url", getIntent().getStringExtra("animeThumb"));
            item.put("original_name", getIntent().getStringExtra("animeOriginalTitle"));

            String epName = (names != null && currentIndex >= 0 && currentIndex < names.size()) ? names.get(currentIndex) : getIntent().getStringExtra("currentEpisode");
            String epEmbed = (embeds != null && currentIndex >= 0 && currentIndex < embeds.size()) ? embeds.get(currentIndex) : "";

            item.put("current_episode", epName);
            item.put("quality", getIntent().getStringExtra("quality"));
            item.put("season", getIntent().getIntExtra("season", 0));
            item.put("episode", getIntent().getIntExtra("episode", 0));
            item.put("imdb_id", getIntent().getStringExtra("imdbId"));
            item.put("episode_index", currentIndex);

            boolean isTorrent = getIntent().getBooleanExtra("is_torrent", false)
                    || (animeSlug != null && (animeSlug.startsWith("tmdb-") || animeSlug.startsWith("tmdb_")))
                    || "tmdb".equalsIgnoreCase(getIntent().getStringExtra("source"));
            if (isTorrent) {
                item.put("is_torrent", true);
                item.put("source", "tmdb");
            } else {
                String srcExtra = getIntent().getStringExtra("source");
                if (srcExtra == null || srcExtra.trim().isEmpty()) {
                    String thumbLower = getIntent().getStringExtra("animeThumb") != null ? getIntent().getStringExtra("animeThumb").toLowerCase() : "";
                    String embedLower = epEmbed != null ? epEmbed.toLowerCase() : "";
                    if (thumbLower.contains("vsmov") || thumbLower.contains("vsphim") || embedLower.contains("vsmov") || embedLower.contains("vsphim")) {
                        srcExtra = "vsmov";
                    } else if (thumbLower.contains("nguonc") || embedLower.contains("nguonc")) {
                        srcExtra = "nguonc";
                    } else {
                        srcExtra = prefs.getString("api_source", "kkphim");
                    }
                }
                item.put("source", srcExtra);
            }

            org.json.JSONObject watchedEp = new org.json.JSONObject();
            watchedEp.put("name", epName);
            watchedEp.put("slug", epEmbed);
            watchedEp.put("index", currentIndex);
            if (player != null && player.getCurrentPosition() > 0) {
                watchedEp.put("position", player.getCurrentPosition());
                watchedEp.put("duration", player.getDuration());
            }
            item.put("watchedEpisode", watchedEp);
            item.put("watchedAt", System.currentTimeMillis());

            newArray.put(item);

            for (int i = 0; i < histArray.length(); i++) {
                org.json.JSONObject oldItem = histArray.getJSONObject(i);
                if (!animeSlug.equals(oldItem.optString("slug"))) {
                    newArray.put(oldItem);
                }
            }

            if (newArray.length() > 30) {
                org.json.JSONArray limitedArray = new org.json.JSONArray();
                for (int i = 0; i < 30; i++) {
                    limitedArray.put(newArray.get(i));
                }
                newArray = limitedArray;
            }

            // Save to watched list for detailed indicator
            String watchedKey = "watched_episodes_" + animeSlug;
            String watchedStr = prefs.getString(watchedKey, "[]");
            org.json.JSONArray watchedArray = new org.json.JSONArray(watchedStr);
            boolean alreadyWatched = false;
            if (epEmbed != null && !epEmbed.isEmpty()) {
                for (int k = 0; k < watchedArray.length(); k++) {
                    if (epEmbed.equals(watchedArray.getString(k))) {
                        alreadyWatched = true;
                        break;
                    }
                }
                if (!alreadyWatched) {
                    watchedArray.put(epEmbed);
                }
            }

            prefs.edit()
                .putString("history", newArray.toString())
                .putString(watchedKey, watchedArray.toString())
                .apply();
            FirebaseSyncManager.upsertWatchHistoryItem(this, item);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private String formatTime(long ms) {
        long sec = ms / 1000;
        long min = sec / 60;
        sec = sec % 60;
        return String.format("%02d:%02d", min, sec);
    }

    private void setupFocusScale(final View view) {
        if (view == null) return;
        view.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override
            public void onFocusChange(View v, boolean hasFocus) {
                if (hasFocus) {
                    v.animate().scaleX(1.10f).scaleY(1.10f)
                        .setDuration(200)
                        .setInterpolator(new android.view.animation.DecelerateInterpolator(1.5f))
                        .start();
                    if (v instanceof android.widget.ImageView && v.getId() != R.id.exo_play_pause) {
                        ((android.widget.ImageView) v).setColorFilter(0xff111318);
                    } else if (v == btnSkipIntroOutro && v instanceof TextView) {
                        ((TextView) v).setTextColor(0xff111318);
                        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M) {
                            ((TextView) v).setCompoundDrawableTintList(android.content.res.ColorStateList.valueOf(0xff111318));
                        }
                    }
                } else {
                    v.animate().scaleX(1.0f).scaleY(1.0f)
                        .setDuration(200)
                        .setInterpolator(new android.view.animation.DecelerateInterpolator(1.5f))
                        .start();
                    if (v instanceof android.widget.ImageView && v.getId() != R.id.exo_play_pause) {
                        if (v == btnToggleAutoSkip) {
                            ((android.widget.ImageView) v).setColorFilter(isAutoSkipEnabled ? 0xffe8c77b : 0xff988f82);
                        } else {
                            ((android.widget.ImageView) v).setColorFilter(0xfff8fafc);
                        }
                    } else if (v == btnSkipIntroOutro && v instanceof TextView) {
                        ((TextView) v).setTextColor(0xffffffff);
                        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M) {
                            ((TextView) v).setCompoundDrawableTintList(android.content.res.ColorStateList.valueOf(0xffffffff));
                        }
                    }
                }
            }
        });
    }

    private void setupDialogCardFocus(final View view) {
        if (view == null) return;
        view.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override
            public void onFocusChange(View v, boolean hasFocus) {
                if (hasFocus) {
                    v.animate().scaleX(1.01f).scaleY(1.02f)
                        .setDuration(150)
                        .setInterpolator(new android.view.animation.DecelerateInterpolator(1.2f))
                        .start();
                } else {
                    v.animate().scaleX(1.0f).scaleY(1.0f)
                        .setDuration(150)
                        .setInterpolator(new android.view.animation.DecelerateInterpolator(1.2f))
                        .start();
                }
            }
        });
    }

    private void setupDialogButtonFocus(final View view) {
        if (view == null) return;
        view.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override
            public void onFocusChange(View v, boolean hasFocus) {
                if (hasFocus) {
                    v.animate().scaleX(1.03f).scaleY(1.03f)
                        .setDuration(150)
                        .setInterpolator(new android.view.animation.DecelerateInterpolator(1.2f))
                        .start();
                } else {
                    v.animate().scaleX(1.0f).scaleY(1.0f)
                        .setDuration(150)
                        .setInterpolator(new android.view.animation.DecelerateInterpolator(1.2f))
                        .start();
                }
            }
        });
    }

    private void startEpisode() {
        if (currentIndex < 0 || currentIndex >= embeds.size()) {
            showAutoSkipNotice("Hết danh sách tập phim!");
            finish();
            return;
        }

        progressHandler.removeCallbacks(saveProgressRunnable);
        progressHandler.removeCallbacks(resetRecoveryCountRunnable);
        if (pendingRecoveryRunnable != null) {
            progressHandler.removeCallbacks(pendingRecoveryRunnable);
            pendingRecoveryRunnable = null;
        }
        if (pendingRecoveryPositionMs < 0L) {
            streamRecoveryAttempts = 0;
        }
        final int sessionId = ++episodeSessionId;
        isM3u8Captured = false;
        currentVideoUrl = "";
        hasEmbedSubtitlesForCurrentEpisode = false;
        currentViSubUri = null;
        currentEnSubUri = null;
        currentDirectViUri = null;
        currentSubtitleReleaseName = "";
        
        if (player != null) {
            player.stop();
            player.clearMediaItems();
        }
        playerView.setVisibility(View.GONE);
        loadingLayout.setVisibility(View.VISIBLE);
        
        String epName = names.get(currentIndex);
        String formattedEpName = epName;
        if (epName != null) {
            String lower = epName.toLowerCase();
            if (!lower.startsWith("tập") && !lower.startsWith("ep") && !lower.startsWith("tâp") && !lower.startsWith("tap")) {
                formattedEpName = "Tập " + epName;
            }
        }
        loadingText.setText("Đang giải mã luồng: " + formattedEpName);

        String thumbUrl = getIntent().getStringExtra("animeThumb");
        if (thumbUrl != null && !thumbUrl.isEmpty() && playerLoadingBackground != null) {
            NetworkUtils.loadImage(thumbUrl, playerLoadingBackground);
        }

        // Update Title on Custom Controls Overlay
        TextView titleText = findViewById(R.id.playerTitleText);
        if (titleText != null) {
            titleText.setText(animeName + " - " + formattedEpName);
        }

        // Save progress to History
        saveToHistory();

        // Load the embed URL with Referer header to satisfy server-side domain verification
        String embedUrl = embeds.get(currentIndex);
        String referer = getRefererForEmbed(embedUrl);
        
        // Dynamically configure ExoPlayer HTTP referrer for video chunks (only for web embeds, not direct Real-Debrid / Torrent streams)
        java.util.Map<String, String> exoHeaders = new java.util.HashMap<>();
        if (!embedUrl.contains("real-debrid.com") && !embedUrl.contains("torrentio.strem.fun")) {
            exoHeaders.put("Referer", referer);
        }
        exoHeaders.put("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36");
        httpDataSourceFactory.setDefaultRequestProperties(exoHeaders);

        if (embedUrl.contains(".m3u8") || embedUrl.endsWith(".m3u8") || embedUrl.contains(".mp4") || embedUrl.contains(".mkv") || getIntent().getBooleanExtra("is_torrent", false)) {
            if (embedUrl.startsWith("magnet:")) {
                try {
                    Intent magnetIntent = new Intent(Intent.ACTION_VIEW, Uri.parse(embedUrl));
                    startActivity(magnetIntent);
                    Toast.makeText(this, "Đang mở luồng Magnet Torrent...", Toast.LENGTH_LONG).show();
                    finish();
                    return;
                } catch (Exception e) {
                    android.util.Log.e("PlayerActivity", "Magnet Intent failed: " + e.getMessage());
                    Toast.makeText(this, "Lỗi: Không tìm thấy ứng dụng hỗ trợ link Magnet (VLC, TorrServe, v.v.)", Toast.LENGTH_LONG).show();
                    finish();
                    return;
                }
            }
            playVideoStream(embedUrl);
            return;
        }

        // Clear WebView storage/cookies to prevent third-party players from applying stale cached progress values
        try {
            hiddenWebView.clearCache(true);
            hiddenWebView.clearHistory();
            android.webkit.WebStorage.getInstance().deleteAllData();
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.LOLLIPOP) {
                android.webkit.CookieManager.getInstance().removeAllCookies(null);
                android.webkit.CookieManager.getInstance().flush();
            } else {
                android.webkit.CookieManager.getInstance().removeAllCookie();
            }
        } catch (Exception e) {
            e.printStackTrace();
        }

        // Fetch soft VTT subtitles declared in embed HTML (e.g. VSMOV playerOptions.subtitles) in parallel
        fetchEmbedSubtitlesAsync(embedUrl, referer, sessionId);

        java.util.Map<String, String> headers = new java.util.HashMap<>();
        headers.put("Referer", referer);
        hiddenWebView.loadUrl(embedUrl, headers);
    }

    private void fetchEmbedSubtitlesAsync(final String embedUrl, final String referer, final int sessionId) {
        if (embedUrl == null || (!embedUrl.startsWith("http://") && !embedUrl.startsWith("https://"))) {
            return;
        }
        new Thread(new Runnable() {
            @Override
            public void run() {
                java.net.HttpURLConnection conn = null;
                try {
                    java.net.URL url = new java.net.URL(embedUrl);
                    conn = (java.net.HttpURLConnection) url.openConnection();
                    conn.setRequestMethod("GET");
                    conn.setConnectTimeout(8000);
                    conn.setReadTimeout(8000);
                    conn.setInstanceFollowRedirects(true);
                    conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36");
                    String refHeader = embedUrl.toLowerCase().contains("vsmov") ? "https://vsmov.com/" : referer;
                    if (refHeader != null && !refHeader.isEmpty()) {
                        conn.setRequestProperty("Referer", refHeader);
                    }
                    if (conn.getResponseCode() != 200) return;

                    java.io.BufferedReader reader = new java.io.BufferedReader(
                        new java.io.InputStreamReader(conn.getInputStream(), java.nio.charset.StandardCharsets.UTF_8)
                    );
                    StringBuilder sb = new StringBuilder();
                    String line;
                    while ((line = reader.readLine()) != null) {
                        sb.append(line).append('\n');
                        if (sb.length() > 512 * 1024) break; // safety cap 512KB
                    }
                    reader.close();

                    String html = sb.toString();
                    String subtitlesJson = extractJsonArrayAfterKey(html, "subtitles");
                    if (subtitlesJson == null || subtitlesJson.isEmpty()) return;

                    org.json.JSONArray arr = new org.json.JSONArray(subtitlesJson);
                    Uri foundVi = null;
                    Uri foundEn = null;

                    for (int i = 0; i < arr.length(); i++) {
                        org.json.JSONObject item = arr.optJSONObject(i);
                        if (item == null) continue;
                        String rawUrl = item.optString("url", "");
                        if (rawUrl.isEmpty()) rawUrl = item.optString("file", "");
                        if (rawUrl.isEmpty()) rawUrl = item.optString("src", "");
                        if (rawUrl.isEmpty()) continue;

                        String absUrl = resolveRelativeUrl(embedUrl, rawUrl);
                        String code = item.optString("code", item.optString("lang", item.optString("language", ""))).toLowerCase();
                        String name = item.optString("name", item.optString("label", "")).toLowerCase();
                        String lowerUrl = absUrl.toLowerCase();

                        boolean isVi = code.startsWith("vi") || name.contains("vie") || name.contains("viet") || name.contains("việt") || lowerUrl.contains("/vie_") || lowerUrl.contains("_vie.");
                        boolean isEn = code.startsWith("en") || name.contains("eng") || name.contains("english") || lowerUrl.contains("/eng_") || lowerUrl.contains("_eng.");

                        if (isVi && foundVi == null) {
                            foundVi = Uri.parse(absUrl);
                        } else if (isEn && foundEn == null) {
                            foundEn = Uri.parse(absUrl);
                        }
                    }

                    if (foundVi == null && foundEn == null) return;

                    final Uri finalVi = foundVi;
                    final Uri finalEn = foundEn;
                    final String sourceLabel = embedUrl.toLowerCase().contains("vsmov") ? "VSMOV" : "Embed";
                    android.util.Log.d("PlayerActivity", "Extracted embed subtitles (" + sourceLabel + "): vi=" + finalVi + ", en=" + finalEn);

                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            if (isFinishing() || isDestroyed() || sessionId != episodeSessionId) return;
                            hasEmbedSubtitlesForCurrentEpisode = true;
                            if (finalVi != null) currentDirectViUri = finalVi;
                            if (finalEn != null) currentEnSubUri = finalEn;
                            currentSubtitleReleaseName = sourceLabel;

                            if (player != null && currentVideoUrl != null && !currentVideoUrl.isEmpty() && playerView != null && playerView.getVisibility() == View.VISIBLE) {
                                applySubtitlesToPlayer(true);
                            }
                        }
                    });
                } catch (Exception e) {
                    android.util.Log.w("PlayerActivity", "fetchEmbedSubtitlesAsync failed: " + e.getMessage());
                } finally {
                    if (conn != null) conn.disconnect();
                }
            }
        }).start();
    }

    private String extractJsonArrayAfterKey(String html, String key) {
        if (html == null || html.isEmpty()) return null;
        java.util.regex.Matcher m = java.util.regex.Pattern
            .compile("[\"']?" + java.util.regex.Pattern.quote(key) + "[\"']?\\s*:\\s*\\[")
            .matcher(html);
        if (!m.find()) return null;

        int start = m.end() - 1; // index of '['
        int depth = 0;
        boolean inString = false;
        boolean escaped = false;
        for (int i = start; i < html.length(); i++) {
            char c = html.charAt(i);
            if (inString) {
                if (escaped) {
                    escaped = false;
                } else if (c == '\\') {
                    escaped = true;
                } else if (c == '"') {
                    inString = false;
                }
            } else {
                if (c == '"') {
                    inString = true;
                } else if (c == '[') {
                    depth++;
                } else if (c == ']') {
                    depth--;
                    if (depth == 0) {
                        return html.substring(start, i + 1);
                    }
                }
            }
        }
        return null;
    }

    private void playVideoStream(String videoUrl) {
        if (hiddenWebView != null) {
            hiddenWebView.stopLoading();
            hiddenWebView.loadUrl("about:blank");
        }
        currentVideoUrl = videoUrl;

        String animeSlug = getIntent().getStringExtra("animeSlug");
        boolean isTorrent = getIntent().getBooleanExtra("is_torrent", false)
                || (animeSlug != null && (animeSlug.startsWith("tmdb-") || animeSlug.startsWith("tmdb_")))
                || "tmdb".equalsIgnoreCase(getIntent().getStringExtra("source"));
        String imdbId = getIntent().getStringExtra("imdbId");

        // Reset trạng thái phụ đề (giữ nguyên nếu đã trích xuất được phụ đề mềm từ trang embed)
        if (!hasEmbedSubtitlesForCurrentEpisode) {
            currentViSubUri = null;
            currentEnSubUri = null;
            currentDirectViUri = null;
        }

        if (!hasEmbedSubtitlesForCurrentEpisode && (isTorrent || (imdbId != null && imdbId.startsWith("tt")))) {
            // Phát video ngay lập tức để nạp buffer tức thì, tải & dịch phụ đề ngầm trong nền
            startVideoPlayback();
            loadTorrentSubtitles(null);
        } else {
            startVideoPlayback();
        }
    }

    private void startVideoPlayback() {
        loadingLayout.setVisibility(View.GONE);
        playerView.setVisibility(View.VISIBLE);
        applySubtitlesToPlayer(false); // Clean initial start, do not inherit old position!

        // Restore saved position specifically for this episode (recovery > remote cast > cloud-synced history > local prefs)
        String animeSlug = getIntent().getStringExtra("animeSlug");
        long savedPos = 0;
        boolean resumedFromRecovery = false;
        long remoteStartPosMs = (!hasConsumedRemoteStartPos) ? getIntent().getLongExtra("remoteStartPosMs", 0L) : 0L;
        if (pendingRecoveryPositionMs > 0L) {
            savedPos = pendingRecoveryPositionMs;
            pendingRecoveryPositionMs = -1L;
            resumedFromRecovery = true;
        } else if (remoteStartPosMs > 0L) {
            hasConsumedRemoteStartPos = true;
            savedPos = remoteStartPosMs;
        } else if (animeSlug != null && !animeSlug.isEmpty()) {
            android.content.SharedPreferences prefs = getSharedPreferences("AnimeNekoPrefs", MODE_PRIVATE);
            long localPos = prefs.getLong("progress_" + animeSlug + "_" + currentIndex, 0);
            String curEpName = (names != null && currentIndex >= 0 && currentIndex < names.size()) ? names.get(currentIndex) : "";
            long cloudPos = getCloudSyncedPositionMs(prefs, animeSlug, curEpName);
            savedPos = Math.max(localPos, cloudPos);
        }

        if (savedPos > 0) {
            player.seekTo(savedPos);
            showAutoSkipNotice(resumedFromRecovery
                    ? ("Đã kết nối lại tại " + formatTime(savedPos))
                    : ("Tiếp tục xem từ " + formatTime(savedPos)));
        } else {
            player.seekTo(0);
        }

        // Reset Skip Timestamps & Fetch fresh metadata
        resetSkipState();
        detectHlsAdRangesAsync(currentVideoUrl);
        fetchAniSkipTimes();

        player.play();
        playerView.requestFocus();

        // Start periodic position saving & Skip checker loop
        progressHandler.removeCallbacks(saveProgressRunnable);
        progressHandler.postDelayed(saveProgressRunnable, 5000);

        progressHandler.removeCallbacks(skipCheckerRunnable);
        progressHandler.post(skipCheckerRunnable);

        progressHandler.removeCallbacks(statsCheckerRunnable);
        progressHandler.post(statsCheckerRunnable);
    }

    private void applySubtitlesToPlayer() {
        applySubtitlesToPlayer(true);
    }

    private void applySubtitlesToPlayer(boolean preservePosition) {
        if (player == null || currentVideoUrl == null || currentVideoUrl.isEmpty()) return;

        MediaItem.Builder mediaItemBuilder = new MediaItem.Builder()
            .setUri(Uri.parse(currentVideoUrl));

        String lowerUrl = currentVideoUrl.toLowerCase();
        if (lowerUrl.contains(".m3u8")) {
            mediaItemBuilder.setMimeType(androidx.media3.common.MimeTypes.APPLICATION_M3U8);
        } else if (lowerUrl.contains(".mp4")) {
            mediaItemBuilder.setMimeType(androidx.media3.common.MimeTypes.VIDEO_MP4);
        } else if (lowerUrl.contains(".mkv")) {
            mediaItemBuilder.setMimeType(androidx.media3.common.MimeTypes.VIDEO_MATROSKA);
        } else if (lowerUrl.contains(".webm")) {
            mediaItemBuilder.setMimeType(androidx.media3.common.MimeTypes.VIDEO_WEBM);
        } else if (lowerUrl.contains(".ts")) {
            mediaItemBuilder.setMimeType(androidx.media3.common.MimeTypes.VIDEO_MP2T);
        }

        // Resolve effective subtitle mode (auto-fallback to embed/direct VI when activeSubtitleMode == 0 and no auto-translated VI exists)
        int effectiveMode = activeSubtitleMode;
        if (effectiveMode == 0 && currentViSubUri == null) {
            if (currentDirectViUri != null) effectiveMode = 2;
            else if (currentEnSubUri != null) effectiveMode = 1;
        } else if (effectiveMode == 1 && currentEnSubUri == null) {
            if (currentViSubUri != null) effectiveMode = 0;
            else if (currentDirectViUri != null) effectiveMode = 2;
        } else if (effectiveMode == 2 && currentDirectViUri == null) {
            if (currentViSubUri != null) effectiveMode = 0;
            else if (currentEnSubUri != null) effectiveMode = 1;
        }

        java.util.List<MediaItem.SubtitleConfiguration> subtitleConfigurations = new java.util.ArrayList<>();

        if (currentViSubUri != null) {
            MediaItem.SubtitleConfiguration viSub = new MediaItem.SubtitleConfiguration.Builder(currentViSubUri)
                .setMimeType(androidx.media3.common.MimeTypes.TEXT_VTT)
                .setLanguage("vi")
                .setLabel("Tiếng Việt (Auto Translate)")
                .setSelectionFlags(effectiveMode == 0 ? androidx.media3.common.C.SELECTION_FLAG_DEFAULT : 0)
                .build();
            subtitleConfigurations.add(viSub);
        }

        if (currentEnSubUri != null) {
            MediaItem.SubtitleConfiguration enSub = new MediaItem.SubtitleConfiguration.Builder(currentEnSubUri)
                .setMimeType(androidx.media3.common.MimeTypes.TEXT_VTT)
                .setLanguage("en")
                .setLabel(hasEmbedSubtitlesForCurrentEpisode ? ("English (" + currentSubtitleReleaseName + ")") : "English (Original)")
                .setSelectionFlags(effectiveMode == 1 ? androidx.media3.common.C.SELECTION_FLAG_DEFAULT : 0)
                .build();
            subtitleConfigurations.add(enSub);
        }

        if (currentDirectViUri != null) {
            MediaItem.SubtitleConfiguration directViSub = new MediaItem.SubtitleConfiguration.Builder(currentDirectViUri)
                .setMimeType(androidx.media3.common.MimeTypes.TEXT_VTT)
                .setLanguage("vi-direct")
                .setLabel(hasEmbedSubtitlesForCurrentEpisode ? ("Tiếng Việt (" + currentSubtitleReleaseName + ")") : "Tiếng Việt (Cộng đồng)")
                .setSelectionFlags(effectiveMode == 2 ? androidx.media3.common.C.SELECTION_FLAG_DEFAULT : 0)
                .build();
            subtitleConfigurations.add(directViSub);
        }

        long pos = preservePosition ? player.getCurrentPosition() : 0;
        boolean wasPlaying = player.isPlaying();

        if (!subtitleConfigurations.isEmpty()) {
            mediaItemBuilder.setSubtitleConfigurations(subtitleConfigurations);
        }

        player.setMediaItem(mediaItemBuilder.build(), pos > 0 ? pos : 0);
        player.prepare();
        if (wasPlaying) {
            player.play();
        }

        // Configure active subtitle track language selection
        androidx.media3.common.TrackSelectionParameters.Builder paramBuilder = player.getTrackSelectionParameters().buildUpon();
        if (effectiveMode == 0 && currentViSubUri != null) {
            paramBuilder.setPreferredTextLanguage("vi")
                .setTrackTypeDisabled(androidx.media3.common.C.TRACK_TYPE_TEXT, false);
        } else if (effectiveMode == 1 && currentEnSubUri != null) {
            paramBuilder.setPreferredTextLanguage("en")
                .setTrackTypeDisabled(androidx.media3.common.C.TRACK_TYPE_TEXT, false);
        } else if (effectiveMode == 2 && currentDirectViUri != null) {
            paramBuilder.setPreferredTextLanguage("vi-direct")
                .setTrackTypeDisabled(androidx.media3.common.C.TRACK_TYPE_TEXT, false);
        } else if (effectiveMode == 3) {
            paramBuilder.setTrackTypeDisabled(androidx.media3.common.C.TRACK_TYPE_TEXT, true);
        }
        player.setTrackSelectionParameters(paramBuilder.build());
    }

    private void loadTorrentSubtitles(final Runnable onComplete) {
        String imdbId = getIntent().getStringExtra("imdbId");
        if (imdbId == null || !imdbId.startsWith("tt")) {
            if (onComplete != null) onComplete.run();
            return;
        }

        int season = getIntent().getIntExtra("season", 0);
        int episode = getIntent().getIntExtra("episode", 0);
        boolean isTV = getIntent().getBooleanExtra("isTV", season > 0 && episode > 0);
        String releaseTitle = getIntent().getStringExtra("torrentTitle");
        String movieTitle = animeName != null ? animeName : getIntent().getStringExtra("animeName");

        SubtitleTranslator.prepareSubtitles(this, movieTitle, imdbId, season, episode, isTV, releaseTitle, new SubtitleTranslator.SubtitleCallback() {
            @Override
            public void onProgress(final String message) {
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (loadingText != null && loadingLayout != null && loadingLayout.getVisibility() == View.VISIBLE) {
                            loadingText.setText(message);
                        } else {
                            Toast.makeText(PlayerActivity.this, message, Toast.LENGTH_SHORT).show();
                        }
                    }
                });
            }

            @Override
            public void onSuccess(final SubtitleTranslator.SubtitleResult result) {
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        currentViSubUri = result.viTranslatedUri;
                        currentEnSubUri = result.enOriginalUri;
                        currentDirectViUri = result.directViUri;
                        currentSubtitleReleaseName = result.matchedRelease != null ? result.matchedRelease : "";

                        if (onComplete != null) {
                            onComplete.run();
                        } else {
                            applySubtitlesToPlayer();
                        }
                        Toast.makeText(PlayerActivity.this, "Đã nạp phụ đề Tiếng Việt chuẩn vai vế (Khớp 100%)", Toast.LENGTH_LONG).show();
                    }
                });
            }

            @Override
            public void onError(Exception e) {
                android.util.Log.w("PlayerActivity", "Subtitle error: " + e.getMessage());
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (onComplete != null) {
                            onComplete.run();
                        }
                    }
                });
            }
        });
    }

    private void loadTorrentSubtitles() {
        loadTorrentSubtitles(null);
    }


    private void showSubtitleSelectionDialog() {
        if (playerView != null) {
            playerView.hideController();
        }

        final android.app.Dialog dialog = new android.app.Dialog(this);
        dialog.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);
        final android.view.View content = getLayoutInflater().inflate(R.layout.dialog_subtitle_settings, null);
        dialog.setContentView(content);

        android.view.Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT));
            window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
            int drawerWidth = (int) (380 * dm.density);
            int drawerHeight = (int) (dm.heightPixels * 0.90f);
            window.setLayout(drawerWidth, drawerHeight);
            android.view.WindowManager.LayoutParams lp = window.getAttributes();
            lp.gravity = android.view.Gravity.END | android.view.Gravity.CENTER_VERTICAL;
            lp.x = (int) (24 * dm.density);
            lp.dimAmount = 0f;
            window.setAttributes(lp);
        }

        final android.content.SharedPreferences prefs = getSharedPreferences("AnimeNekoPrefs", MODE_PRIVATE);
        final TextView txtLivePreview = content.findViewById(R.id.txtSubLivePreview);
        final LinearLayout trackListContainer = content.findViewById(R.id.subTrackListContainer);
        final TextView btnSizeMinus = content.findViewById(R.id.btnSubSizeMinus);
        final TextView txtSizeValue = content.findViewById(R.id.txtSubSizeValue);
        final TextView btnSizePlus = content.findViewById(R.id.btnSubSizePlus);
        final TextView btnPosMinus = content.findViewById(R.id.btnSubPosMinus);
        final TextView txtPosValue = content.findViewById(R.id.txtSubPosValue);
        final TextView btnPosPlus = content.findViewById(R.id.btnSubPosPlus);
        final TextView btnFontPrev = content.findViewById(R.id.btnSubFontPrev);
        final TextView txtFontValue = content.findViewById(R.id.txtSubFontValue);
        final TextView btnFontNext = content.findViewById(R.id.btnSubFontNext);
        final TextView btnAudioTrack = content.findViewById(R.id.btnSubAudioTrack);
        final TextView btnPronounStyle = content.findViewById(R.id.btnSubPronounStyle);
        final TextView btnReload = content.findViewById(R.id.btnSubReload);
        final TextView btnGeminiKey = content.findViewById(R.id.btnSubGeminiKey);
        final TextView btnClose = content.findViewById(R.id.btnSubClose);

        final String[] fontKeys = {"monospace", "be_vietnam", "sans_serif", "serif"};
        final String[] fontLabels = {"Monospace", "Be Vietnam", "Sans-Serif", "Serif"};

        final View.OnFocusChangeListener editorialFocusStyle = new View.OnFocusChangeListener() {
            @Override
            public void onFocusChange(View v, boolean hasFocus) {
                if (v instanceof TextView) {
                    TextView tv = (TextView) v;
                    tv.setTextColor(hasFocus ? 0xff0e0c09 : (tv.isSelected() ? 0xffe8c77b : 0xffe7e1d6));
                }
            }
        };

        TextView[] editorialButtons = {
            btnSizeMinus, btnSizePlus, btnPosMinus, btnPosPlus,
            btnFontPrev, btnFontNext, btnAudioTrack, btnPronounStyle, btnReload, btnGeminiKey
        };
        for (TextView btn : editorialButtons) {
            if (btn != null) btn.setOnFocusChangeListener(editorialFocusStyle);
        }

        // Hide Torrent/AI-only actions when using native embed subtitles (e.g. VSMOV)
        if (hasEmbedSubtitlesForCurrentEpisode) {
            if (btnPronounStyle != null) btnPronounStyle.setVisibility(View.GONE);
            if (btnReload != null) btnReload.setVisibility(View.GONE);
            if (btnGeminiKey != null) btnGeminiKey.setVisibility(View.GONE);
        }

        final Runnable refreshLivePreview = new Runnable() {
            @Override
            public void run() {
                String fontType = prefs.getString("sub_font_type", "monospace");
                float fontSize = prefs.getFloat("sub_font_size", 25f);
                float bottomPos = prefs.getFloat("sub_vertical_pos", 0.08f);

                int fontIdx = 0;
                for (int i = 0; i < fontKeys.length; i++) {
                    if (fontKeys[i].equals(fontType)) {
                        fontIdx = i;
                        break;
                    }
                }

                if (txtSizeValue != null) txtSizeValue.setText(Math.round(fontSize) + "sp");
                if (txtPosValue != null) txtPosValue.setText(Math.round(bottomPos * 100f) + "%");
                if (txtFontValue != null) txtFontValue.setText(fontLabels[fontIdx]);

                if (txtLivePreview != null) {
                    android.graphics.Typeface tf;
                    if ("sans_serif".equals(fontType)) {
                        tf = android.graphics.Typeface.SANS_SERIF;
                    } else if ("serif".equals(fontType)) {
                        tf = android.graphics.Typeface.SERIF;
                    } else if ("be_vietnam".equals(fontType)) {
                        try {
                            tf = androidx.core.content.res.ResourcesCompat.getFont(PlayerActivity.this, R.font.be_vietnam_pro_bold);
                        } catch (Exception e) {
                            tf = android.graphics.Typeface.create(android.graphics.Typeface.MONOSPACE, android.graphics.Typeface.BOLD);
                        }
                    } else {
                        tf = android.graphics.Typeface.create(android.graphics.Typeface.MONOSPACE, android.graphics.Typeface.BOLD);
                    }
                    txtLivePreview.setTypeface(tf);
                    // Scale preview text proportionally (0.72x) so it fits cleanly inside the 96dp preview stage while clearly reflecting size changes
                    float previewSp = Math.max(12f, Math.min(28f, fontSize * 0.72f));
                    txtLivePreview.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, previewSp);

                    // Reflect vertical position inside preview stage
                    float density = getResources().getDisplayMetrics().density;
                    int bottomPx = Math.round(bottomPos * 56f * density);
                    txtLivePreview.setPadding(0, 0, 0, bottomPx);

                    if (activeSubtitleMode == 3) {
                        txtLivePreview.setAlpha(0.32f);
                        txtLivePreview.setText("Phụ đề đang tắt");
                    } else if (activeSubtitleMode == 1 && currentEnSubUri != null) {
                        txtLivePreview.setAlpha(1f);
                        txtLivePreview.setText("It's destiny, that's what I mean.");
                    } else {
                        txtLivePreview.setAlpha(1f);
                        txtLivePreview.setText("Đây là định mệnh, ý tớ là vậy.");
                    }
                }

                // Apply live directly to the real ExoPlayer SubtitleView on TV!
                applySubtitleAppearance();
            }
        };

        // Populate dynamic subtitle track pills
        final java.util.ArrayList<TextView> trackButtons = new java.util.ArrayList<>();
        final java.util.ArrayList<Integer> trackModes = new java.util.ArrayList<>();

        final Runnable updateTrackSelectionUi = new Runnable() {
            @Override
            public void run() {
                int effMode = activeSubtitleMode;
                if (effMode == 0 && currentViSubUri == null && currentDirectViUri != null) {
                    effMode = 2;
                }
                for (int i = 0; i < trackButtons.size(); i++) {
                    TextView tv = trackButtons.get(i);
                    int mode = trackModes.get(i);
                    boolean sel = (mode == effMode);
                    tv.setSelected(sel);
                    String baseLabel = (String) tv.getTag();
                    tv.setText(sel ? ("✓  " + baseLabel) : baseLabel);
                    tv.setTextColor(tv.isFocused() ? 0xff0e0c09 : (sel ? 0xffe8c77b : 0xffe7e1d6));
                }
            }
        };

        final java.util.LinkedHashMap<Integer, String> trackEntries = new java.util.LinkedHashMap<>();
        if (currentDirectViUri != null) {
            String viLabel = hasEmbedSubtitlesForCurrentEpisode
                ? ("Tiếng Việt (" + (currentSubtitleReleaseName.isEmpty() ? "Embed" : currentSubtitleReleaseName) + ")")
                : "Tiếng Việt (Cộng đồng)";
            trackEntries.put(2, viLabel);
        }
        if (currentViSubUri != null) {
            trackEntries.put(0, "Tiếng Việt (Auto Translate)");
        }
        if (currentEnSubUri != null) {
            String enLabel = currentSubtitleReleaseName.isEmpty() ? "Tiếng Anh (Gốc)" : ("Tiếng Anh (" + currentSubtitleReleaseName + ")");
            trackEntries.put(1, enLabel);
        }
        trackEntries.put(3, "Tắt phụ đề");

        float density = getResources().getDisplayMetrics().density;
        android.graphics.Typeface appFont = null;
        try {
            appFont = androidx.core.content.res.ResourcesCompat.getFont(this, R.font.be_vietnam_pro);
        } catch (Exception ignored) {}

        for (final java.util.Map.Entry<Integer, String> entry : trackEntries.entrySet()) {
            TextView pill = new TextView(this);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                (int) (40 * density)
            );
            lp.bottomMargin = (int) (6 * density);
            pill.setLayoutParams(lp);
            pill.setGravity(android.view.Gravity.CENTER_VERTICAL);
            pill.setPadding((int) (14 * density), 0, (int) (14 * density), 0);
            pill.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 13.5f);
            if (appFont != null) pill.setTypeface(appFont, android.graphics.Typeface.BOLD);
            pill.setBackgroundResource(R.drawable.btn_editorial_tab);
            pill.setFocusable(true);
            pill.setClickable(true);
            pill.setTag(entry.getValue());
            pill.setOnFocusChangeListener(editorialFocusStyle);
            pill.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    activeSubtitleMode = entry.getKey();
                    prefs.edit().putInt("active_subtitle_mode", activeSubtitleMode).apply();
                    applySubtitlesToPlayer(true);
                    updateTrackSelectionUi.run();
                    refreshLivePreview.run();
                }
            });
            trackListContainer.addView(pill);
            trackButtons.add(pill);
            trackModes.add(entry.getKey());
        }

        // Size -/+ listeners
        if (btnSizeMinus != null) {
            btnSizeMinus.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    float cur = prefs.getFloat("sub_font_size", 25f);
                    float next = Math.max(16f, cur - 2f);
                    prefs.edit().putFloat("sub_font_size", next).apply();
                    refreshLivePreview.run();
                }
            });
        }
        if (btnSizePlus != null) {
            btnSizePlus.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    float cur = prefs.getFloat("sub_font_size", 25f);
                    float next = Math.min(42f, cur + 2f);
                    prefs.edit().putFloat("sub_font_size", next).apply();
                    refreshLivePreview.run();
                }
            });
        }

        // Position -/+ listeners
        if (btnPosMinus != null) {
            btnPosMinus.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    float cur = prefs.getFloat("sub_vertical_pos", 0.08f);
                    float next = Math.max(0.02f, Math.round((cur - 0.02f) * 100f) / 100f);
                    prefs.edit().putFloat("sub_vertical_pos", next).apply();
                    refreshLivePreview.run();
                }
            });
        }
        if (btnPosPlus != null) {
            btnPosPlus.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    float cur = prefs.getFloat("sub_vertical_pos", 0.08f);
                    float next = Math.min(0.26f, Math.round((cur + 0.02f) * 100f) / 100f);
                    prefs.edit().putFloat("sub_vertical_pos", next).apply();
                    refreshLivePreview.run();
                }
            });
        }

        // Font prev/next listeners
        View.OnClickListener cycleFont = new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                String cur = prefs.getString("sub_font_type", "monospace");
                int idx = 0;
                for (int i = 0; i < fontKeys.length; i++) {
                    if (fontKeys[i].equals(cur)) {
                        idx = i;
                        break;
                    }
                }
                int delta = (v == btnFontNext) ? 1 : -1;
                int nextIdx = (idx + delta + fontKeys.length) % fontKeys.length;
                prefs.edit().putString("sub_font_type", fontKeys[nextIdx]).apply();
                refreshLivePreview.run();
            }
        };
        if (btnFontPrev != null) btnFontPrev.setOnClickListener(cycleFont);
        if (btnFontNext != null) btnFontNext.setOnClickListener(cycleFont);

        if (btnAudioTrack != null) {
            btnAudioTrack.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    dialog.dismiss();
                    showAudioTrackSelectionDialog();
                }
            });
        }
        if (btnPronounStyle != null) {
            btnPronounStyle.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    dialog.dismiss();
                    showPronounStyleDialog();
                }
            });
        }
        if (btnReload != null) {
            btnReload.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    dialog.dismiss();
                    clearSubtitleCache();
                    Toast.makeText(PlayerActivity.this, "Đang quét và dịch mới lại phụ đề...", Toast.LENGTH_SHORT).show();
                    loadTorrentSubtitles();
                }
            });
        }
        if (btnGeminiKey != null) {
            btnGeminiKey.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    dialog.dismiss();
                    showGeminiApiKeyDialog();
                }
            });
        }
        if (btnClose != null) {
            btnClose.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    dialog.dismiss();
                }
            });
        }

        updateTrackSelectionUi.run();
        refreshLivePreview.run();
        dialog.show();

        // Focus the first subtitle track pill (or Size Plus if empty) for instant TV D-pad control
        if (!trackButtons.isEmpty()) {
            trackButtons.get(0).requestFocus();
        } else if (btnSizePlus != null) {
            btnSizePlus.requestFocus();
        }
    }

    private void showAudioTrackSelectionDialog() {
        if (player == null) return;
        androidx.media3.common.Tracks currentTracks = player.getCurrentTracks();
        final java.util.ArrayList<androidx.media3.common.TrackGroup> audioGroups = new java.util.ArrayList<>();
        final java.util.ArrayList<Integer> trackIndices = new java.util.ArrayList<>();
        java.util.ArrayList<String> audioNames = new java.util.ArrayList<>();

        for (androidx.media3.common.Tracks.Group group : currentTracks.getGroups()) {
            if (group.getType() == androidx.media3.common.C.TRACK_TYPE_AUDIO) {
                for (int i = 0; i < group.length; i++) {
                    androidx.media3.common.Format format = group.getTrackFormat(i);
                    String label = format.label != null ? format.label : "";
                    String lang = format.language != null ? format.language : "Không rõ";
                    String mime = format.sampleMimeType != null ? format.sampleMimeType.replace("audio/", "") : "";
                    String isSelected = group.isTrackSelected(i) ? "  ✓" : "";
                    
                    String display = (lang.toUpperCase() + " • " + mime.toUpperCase() + (label.isEmpty() ? "" : " (" + label + ")") + isSelected);
                    audioNames.add(display);
                    audioGroups.add(group.getMediaTrackGroup());
                    trackIndices.add(i);
                }
            }
        }

        if (audioNames.isEmpty()) {
            Toast.makeText(this, "Không tìm thấy track âm thanh bổ sung!", Toast.LENGTH_SHORT).show();
            return;
        }

        new android.app.AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("CHỌN KÊNH ÂM THANH (AUDIO TRACK)")
            .setItems(audioNames.toArray(new String[0]), new android.content.DialogInterface.OnClickListener() {
                @Override
                public void onClick(android.content.DialogInterface dialog, int which) {
                    androidx.media3.common.TrackGroup selectedGroup = audioGroups.get(which);
                    int trackIdx = trackIndices.get(which);
                    androidx.media3.common.TrackSelectionOverride override = 
                        new androidx.media3.common.TrackSelectionOverride(selectedGroup, java.util.Collections.singletonList(trackIdx));
                    player.setTrackSelectionParameters(
                        player.getTrackSelectionParameters().buildUpon().setOverrideForType(override).build()
                    );
                    Toast.makeText(PlayerActivity.this, "Đã chuyển sang kênh âm thanh đã chọn", Toast.LENGTH_SHORT).show();
                }
            })
            .show();
    }

    private void applySubtitleAppearance() {
        if (playerView == null || playerView.getSubtitleView() == null) return;
        android.content.SharedPreferences prefs = getSharedPreferences("AnimeNekoPrefs", MODE_PRIVATE);
        String fontType = prefs.getString("sub_font_type", "monospace");
        float fontSize = prefs.getFloat("sub_font_size", 25f);
        float bottomPadding = prefs.getFloat("sub_vertical_pos", 0.08f);

        android.graphics.Typeface tf;
        if ("sans_serif".equals(fontType)) {
            tf = android.graphics.Typeface.SANS_SERIF;
        } else if ("serif".equals(fontType)) {
            tf = android.graphics.Typeface.SERIF;
        } else if ("be_vietnam".equals(fontType)) {
            try {
                tf = androidx.core.content.res.ResourcesCompat.getFont(this, R.font.be_vietnam_pro_bold);
            } catch (Exception e) {
                tf = android.graphics.Typeface.create(android.graphics.Typeface.MONOSPACE, android.graphics.Typeface.BOLD);
            }
        } else {
            tf = android.graphics.Typeface.create(android.graphics.Typeface.MONOSPACE, android.graphics.Typeface.BOLD);
        }

        androidx.media3.ui.CaptionStyleCompat style = new androidx.media3.ui.CaptionStyleCompat(
            0xffffffff,
            0x00000000,
            0x00000000,
            androidx.media3.ui.CaptionStyleCompat.EDGE_TYPE_OUTLINE,
            0xff000000,
            tf
        );
        androidx.media3.ui.SubtitleView subView = playerView.getSubtitleView();
        subView.setApplyEmbeddedStyles(false);
        subView.setApplyEmbeddedFontSizes(false);
        subView.setStyle(style);
        subView.setFixedTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, fontSize);
        subView.setBottomPaddingFraction(0.02f);

        int refHeight = playerView.getHeight();
        if (refHeight <= 0) {
            refHeight = getResources().getDisplayMetrics().heightPixels;
        }
        int bottomPadPx = Math.round(refHeight * bottomPadding);
        subView.setPadding(0, 0, 0, bottomPadPx);
        subView.requestLayout();
        subView.invalidate();
    }

    private void showSubtitleFontDialog() {
        final String[] fontOptions = {
            "Monospace / Đơn cách (Mặc định)",
            "Sans-Serif (Hiện đại / Không chân)",
            "BeVietnam Pro (Bo tròn / Dễ đọc)",
            "Serif (Cổ điển / Có chân)"
        };
        final String[] fontKeys = {"monospace", "sans_serif", "be_vietnam", "serif"};

        new android.app.AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("CHỌN FONT CHỮ PHỤ ĐỀ")
            .setItems(fontOptions, new android.content.DialogInterface.OnClickListener() {
                @Override
                public void onClick(android.content.DialogInterface dialog, int which) {
                    getSharedPreferences("AnimeNekoPrefs", MODE_PRIVATE)
                        .edit().putString("sub_font_type", fontKeys[which]).apply();
                    applySubtitleAppearance();
                    Toast.makeText(PlayerActivity.this, "Đã chọn: " + fontOptions[which], Toast.LENGTH_SHORT).show();
                }
            })
            .setNegativeButton("ĐÓNG", null)
            .show();
    }

    private void showSubtitleSizeDialog() {
        final String[] sizeOptions = {
            "Nhỏ gọn (18sp)",
            "Vừa phải (22sp)",
            "Tiêu chuẩn (25sp - Mặc định)",
            "Lớn (29sp)",
            "Rất lớn (34sp)",
            "Khổng lồ (40sp)"
        };
        final float[] sizeValues = {18f, 22f, 25f, 29f, 34f, 40f};

        new android.app.AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("CHỌN CỠ CHỮ PHỤ ĐỀ")
            .setItems(sizeOptions, new android.content.DialogInterface.OnClickListener() {
                @Override
                public void onClick(android.content.DialogInterface dialog, int which) {
                    getSharedPreferences("AnimeNekoPrefs", MODE_PRIVATE)
                        .edit().putFloat("sub_font_size", sizeValues[which]).apply();
                    applySubtitleAppearance();
                    Toast.makeText(PlayerActivity.this, "Đã chọn kích thước: " + sizeOptions[which], Toast.LENGTH_SHORT).show();
                }
            })
            .setNegativeButton("ĐÓNG", null)
            .show();
    }

    private void showSubtitlePositionDialog() {
        final String[] posOptions = {
            "Sát mép dưới (4%)",
            "Tiêu chuẩn (8% - Mặc định)",
            "Nâng cao vừa (14%)",
            "Nâng cao nhiều (20% - Tránh che sub gốc)"
        };
        final float[] posValues = {0.04f, 0.08f, 0.14f, 0.20f};

        new android.app.AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("VỊ TRÍ PHỤ ĐỀ (ĐỘ CAO)")
            .setItems(posOptions, new android.content.DialogInterface.OnClickListener() {
                @Override
                public void onClick(android.content.DialogInterface dialog, int which) {
                    getSharedPreferences("AnimeNekoPrefs", MODE_PRIVATE)
                        .edit().putFloat("sub_vertical_pos", posValues[which]).apply();
                    applySubtitleAppearance();
                    Toast.makeText(PlayerActivity.this, "Đã cập nhật vị trí: " + posOptions[which], Toast.LENGTH_SHORT).show();
                }
            })
            .setNegativeButton("ĐÓNG", null)
            .show();
    }

    private void clearSubtitleCache() {
        try {
            java.io.File cacheDir = getCacheDir();
            if (cacheDir != null && cacheDir.isDirectory()) {
                java.io.File[] files = cacheDir.listFiles();
                if (files != null) {
                    for (java.io.File f : files) {
                        if (f.getName().startsWith("sub_") && f.getName().endsWith(".vtt")) {
                            f.delete();
                        }
                    }
                }
            }
        } catch (Exception ignored) {}
    }

    private void showPronounStyleDialog() {
        if (currentViSubUri == null) {
            Toast.makeText(this, "Chưa có phụ đề Tiếng Việt để áp dụng phong cách!", Toast.LENGTH_SHORT).show();
            return;
        }

        final String[] styles = {
            "Cậu - Tớ (Bạn bè / Phổ thông)",
            "Anh - Em (Tình cảm / Nam chính)",
            "Em - Anh (Nữ chính)",
            "Mày - Tao (Hành động / Bụi bặm)",
            "Ta - Ngươi (Cổ trang / Hoàng gia)",
            "Tôi - Cậu (Lịch sự / Công sở)"
        };

        new android.app.AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("CHỌN PHONG CÁCH XƯNG HÔ")
            .setItems(styles, new android.content.DialogInterface.OnClickListener() {
                @Override
                public void onClick(android.content.DialogInterface dialog, int which) {
                    try {
                        java.io.File src = new java.io.File(currentViSubUri.getPath());
                        java.io.File styledFile = new java.io.File(getCacheDir(), "sub_vi_styled_" + which + "_" + System.currentTimeMillis() + ".vtt");
                        SubtitleTranslator.convertVttPronounStyle(src, styledFile, which);
                        if (styledFile.exists() && styledFile.length() > 100) {
                            currentViSubUri = android.net.Uri.fromFile(styledFile);
                            applySubtitlesToPlayer();
                            Toast.makeText(PlayerActivity.this, "Đã chuyển sang phong cách: " + styles[which], Toast.LENGTH_SHORT).show();
                        }
                    } catch (Exception e) {
                        Toast.makeText(PlayerActivity.this, "Lỗi chuyển đổi phong cách: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                    }
                }
            })
            .setNegativeButton("HỦY", null)
            .show();
    }

    private void showGeminiApiKeyDialog() {
        final android.content.SharedPreferences prefs = getSharedPreferences("AnimeNekoPrefs", MODE_PRIVATE);
        String currentKey = prefs.getString("gemini_api_key", "");

        final android.widget.EditText input = new android.widget.EditText(this);
        input.setHint("Dán Gemini API Key từ Google AI Studio (AIzaSy...)");
        input.setText(currentKey);
        input.setTextColor(0xffffffff);
        input.setHintTextColor(0xff9ca3af);

        android.widget.FrameLayout container = new android.widget.FrameLayout(this);
        int pad = (int) (16 * getResources().getDisplayMetrics().density);
        container.setPadding(pad, pad / 2, pad, pad / 2);
        container.addView(input);

        new android.app.AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("CẤU HÌNH GEMINI AI KEY")
            .setMessage("Lưu ý: API Key của Google AI Studio BẮT ĐẦU BẰNG 'AIzaSy...'.\n\nBạn có thể lấy miễn phí tại https://aistudio.google.com -> 'Get API key'.")
            .setView(container)
            .setPositiveButton("LƯU & DỊCH LẠI", new android.content.DialogInterface.OnClickListener() {
                @Override
                public void onClick(android.content.DialogInterface dialog, int which) {
                    String key = input.getText().toString().trim();
                    prefs.edit().putString("gemini_api_key", key).apply();
                    clearSubtitleCache();
                    Toast.makeText(PlayerActivity.this, "Đã lưu API Key! Đang nạp lại phụ đề...", Toast.LENGTH_SHORT).show();
                    loadTorrentSubtitles();
                }
            })
            .setNegativeButton("HỦY", null)
            .show();
    }



    private void playNext() {
        String animeSlug = getIntent().getStringExtra("animeSlug");
        boolean isTorrent = getIntent().getBooleanExtra("is_torrent", false)
                || (animeSlug != null && (animeSlug.startsWith("tmdb-") || animeSlug.startsWith("tmdb_")))
                || "tmdb".equalsIgnoreCase(getIntent().getStringExtra("source"));
        String imdbId = getIntent().getStringExtra("imdbId");
        int season = getIntent().getIntExtra("season", currentSeason);
        int episode = getIntent().getIntExtra("episode", currentEpisode);
        boolean isTV = getIntent().getBooleanExtra("isTV", season > 0 && episode > 0);

        if ((isTorrent || (imdbId != null && imdbId.startsWith("tt"))) && isTV && episode > 0) {
            // Tự động chuyển sang tập Torrent tiếp theo
            playNextTorrentEpisode(imdbId, season, episode + 1);
            return;
        }

        if (currentIndex + 1 < embeds.size()) {
            savePlaybackPosition();
            currentIndex++;
            startEpisode();
        } else {
            Toast.makeText(this, "Bạn đã xem hết tập phim cuối cùng!", Toast.LENGTH_SHORT).show();
            finish();
        }
    }

    private void playNextTorrentEpisode(final String imdbId, final int season, final int nextEpisode) {
        if (loadingLayout != null) {
            loadingLayout.setVisibility(View.VISIBLE);
            loadingText.setText("Đang tự động tìm nguồn tập " + nextEpisode + "...");
        }
        if (player != null) {
            player.stop();
        }
        if (playerView != null) {
            playerView.setVisibility(View.GONE);
        }

        final String lastReleaseTitle = getIntent().getStringExtra("torrentTitle");
        android.content.SharedPreferences prefs = getSharedPreferences("AnimeNekoPrefs", MODE_PRIVATE);
        String rdKey = prefs.getString("rd_api_key", TorrentioUtils.DEFAULT_RD_KEY);

        TorrentioUtils.fetchStreams(imdbId, season, nextEpisode, true, rdKey, new TorrentioUtils.TorrentCallback() {
            @Override
            public void onSuccess(final java.util.ArrayList<TorrentioUtils.TorrentStream> streams) {
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (streams == null || streams.isEmpty()) {
                            Toast.makeText(PlayerActivity.this, "Không tìm thấy nguồn tập " + nextEpisode + "!", Toast.LENGTH_SHORT).show();
                            finish();
                            return;
                        }

                        // Chọn nguồn tốt nhất:
                        // 1. Cùng Release Group / Tương đồng với bản tập trước
                        // 2. Độ tương thích giải mã TV cao nhất
                        // 3. Real-Debrid / Vietsub có sẵn
                        TorrentioUtils.TorrentStream bestStream = streams.get(0);
                        int bestScore = -9999;

                        for (TorrentioUtils.TorrentStream s : streams) {
                            int score = DeviceCodecUtils.getHardwareCompatibilityScore(s.title);
                            if (s.isRealDebrid) score += 30;

                            // Match release group (ví dụ: Erai-raws, SubsPlease, PSA, GalaxyTV, MeGusta...)
                            if (lastReleaseTitle != null && !lastReleaseTitle.isEmpty()) {
                                String group = extractReleaseGroup(lastReleaseTitle);
                                if (!group.isEmpty() && s.title.toLowerCase().contains(group.toLowerCase())) {
                                    score += 50;
                                }
                                // Match quality (1080p, 720p, 2160p)
                                if (lastReleaseTitle.contains("1080p") && s.title.contains("1080p")) score += 20;
                                else if (lastReleaseTitle.contains("720p") && s.title.contains("720p")) score += 20;
                                else if (lastReleaseTitle.contains("2160p") && s.title.contains("2160p")) score += 20;
                            }

                            if (score > bestScore) {
                                bestScore = score;
                                bestStream = s;
                            }
                        }

                        // Cập nhật Intent data cho tập mới
                        currentEpisode = nextEpisode;
                        getIntent().putExtra("episode", nextEpisode);
                        getIntent().putExtra("torrentTitle", bestStream.title);
                        getIntent().putExtra("quality", bestStream.quality);

                        String epLabel = "Tập " + nextEpisode + (season > 1 ? " (Mùa " + season + ")" : "");
                        getIntent().putExtra("currentEpisode", epLabel);

                        TextView titleText = findViewById(R.id.playerTitleText);
                        if (titleText != null) {
                            titleText.setText(animeName + " - " + epLabel);
                        }

                        String playTarget = (bestStream.streamUrl != null && !bestStream.streamUrl.isEmpty()) 
                                ? bestStream.streamUrl : bestStream.magnetUri;
                        
                        saveToHistory();
                        playVideoStream(playTarget);
                    }
                });
            }

            @Override
            public void onError(final Exception e) {
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        Toast.makeText(PlayerActivity.this, "Không thể tải tập tiếp theo: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                        finish();
                    }
                });
            }
        });
    }

    private String extractReleaseGroup(String title) {
        if (title == null || title.isEmpty()) return "";
        java.util.regex.Matcher m1 = java.util.regex.Pattern.compile("^\\[([^\\]]+)\\]").matcher(title.trim());
        if (m1.find()) return m1.group(1);
        java.util.regex.Matcher m2 = java.util.regex.Pattern.compile("-([A-Za-z0-9_]+)(?:\\[.*?\\])?$").matcher(title.trim());
        if (m2.find()) return m2.group(1);
        return "";
    }

    private void playEpisodeAtIndex(int index) {
        if (index >= 0 && index < embeds.size()) {
            savePlaybackPosition();
            currentIndex = index;
            startEpisode();
        }
    }

    private void showEpisodeSelectionDialog() {
        showEpisodeShelf();
    }

    private void showEpisodeShelf() {
        if (playerEpisodeShelf == null || playerEpisodeShelfContainer == null || names == null || names.size() <= 1) {
            return;
        }
        if (isEpisodeShelfVisible) return;
        isEpisodeShelfVisible = true;

        if (playerView != null) {
            playerView.hideController();
            // Block ExoPlayer & hidden Play/Pause buttons from stealing focus while browsing episodes
            playerView.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
            playerView.setFocusable(false);
        }

        // Make shelf VISIBLE before building & requesting focus so focus never drops on frame 0
        playerEpisodeShelf.setVisibility(View.VISIBLE);
        playerEpisodeShelf.setAlpha(0f);
        playerEpisodeShelf.setTranslationY(180f);
        buildEpisodeShelfItems();

        playerEpisodeShelf.animate()
            .alpha(1f)
            .translationY(0f)
            .setDuration(200)
            .setInterpolator(new android.view.animation.PathInterpolator(0.16f, 1.0f, 0.3f, 1.0f))
            .start();

        if (playerTmdbPlan != null) {
            loadTmdbPreviewsForShelf();
        }
    }

    private void hideEpisodeShelf() {
        if (!isEpisodeShelfVisible || playerEpisodeShelf == null) return;
        isEpisodeShelfVisible = false;
        if (playerView != null) {
            playerView.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);
            playerView.setFocusable(true);
        }
        playerEpisodeShelf.animate()
            .alpha(0f)
            .translationY(180f)
            .setDuration(170)
            .withEndAction(new Runnable() {
                @Override
                public void run() {
                    if (playerEpisodeShelf != null && !isEpisodeShelfVisible) {
                        playerEpisodeShelf.setVisibility(View.GONE);
                    }
                }
            })
            .start();
    }

    private void buildEpisodeShelfItems() {
        if (playerEpisodeShelfContainer == null || names == null) return;
        playerEpisodeShelfContainer.removeAllViews();
        shelfThumbViews.clear();
        shelfSubViews.clear();

        int total = names.size();
        // Keep window lightweight (max 30 cards around current episode) for smooth TV 2017 performance
        if (total <= 40) {
            shelfWindowStart = 0;
            shelfWindowEnd = total;
        } else {
            shelfWindowStart = Math.max(0, currentIndex - 5);
            shelfWindowEnd = Math.min(total, shelfWindowStart + 30);
        }

        final float density = getResources().getDisplayMetrics().density;
        android.view.LayoutInflater inflater = android.view.LayoutInflater.from(this);
        final View[] focusTargetRef = new View[1];
        int preferredFocusIdx = (currentIndex + 1 < shelfWindowEnd) ? (currentIndex + 1) : currentIndex;

        for (int i = shelfWindowStart; i < shelfWindowEnd; i++) {
            final int epIdx = i;
            final int epNum1Based = i + 1;
            String rawName = names.get(i);
            String epLabel = (!rawName.toLowerCase().startsWith("tập") && !rawName.toLowerCase().startsWith("ep"))
                    ? ("Tập " + rawName) : rawName;
            final boolean isCurrent = (i == currentIndex);

            View card = inflater.inflate(R.layout.item_episode_card, playerEpisodeShelfContainer, false);
            android.widget.ImageView epThumb = card.findViewById(R.id.episodeThumb);
            TextView epText = card.findViewById(R.id.episodeText);
            TextView epSub = card.findViewById(R.id.episodeSubTitle);

            if (epText != null) {
                epText.setText(isCurrent ? ("Đang phát • " + epLabel) : epLabel);
                epText.setTextColor(isCurrent ? 0xff00f076 : 0xfff8fafc);
            }
            String fallbackThumb = getIntent().getStringExtra("animeThumb");
            if (epThumb != null && fallbackThumb != null && !fallbackThumb.isEmpty()) {
                NetworkUtils.loadImage(fallbackThumb, epThumb, 280, 158);
            }
            if (epThumb != null) shelfThumbViews.put(epNum1Based, epThumb);
            if (epSub != null) shelfSubViews.put(epNum1Based, epSub);

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                (int) (192 * density),
                ViewGroup.LayoutParams.WRAP_CONTENT
            );
            lp.setMargins(0, 0, (int) (12 * density), 0);
            card.setLayoutParams(lp);

            final View shelfSheen = card.findViewById(R.id.posterFocusSheen);
            final android.view.animation.PathInterpolator shelfInterp =
                    new android.view.animation.PathInterpolator(0.16f, 1.0f, 0.3f, 1.0f);
            card.setOnFocusChangeListener(new View.OnFocusChangeListener() {
                @Override
                public void onFocusChange(final View v, boolean hasFocus) {
                    v.animate().cancel();
                    long dur = hasFocus ? 160L : 130L;
                    v.animate().scaleX(hasFocus ? 1.07f : 1.0f).scaleY(hasFocus ? 1.07f : 1.0f)
                        .setDuration(dur).setInterpolator(shelfInterp).start();
                    if (shelfSheen != null) {
                        shelfSheen.animate().cancel();
                        if (hasFocus) {
                            if (shelfSheen.getVisibility() != View.VISIBLE) {
                                shelfSheen.setAlpha(0f);
                                shelfSheen.setVisibility(View.VISIBLE);
                            }
                            shelfSheen.animate().alpha(1f).setDuration(dur).setInterpolator(shelfInterp).withEndAction(null).start();
                        } else if (shelfSheen.getVisibility() == View.VISIBLE) {
                            shelfSheen.animate().alpha(0f).setDuration(dur).setInterpolator(shelfInterp)
                                .withEndAction(new Runnable() {
                                    @Override
                                    public void run() {
                                        if (!v.isFocused()) shelfSheen.setVisibility(View.GONE);
                                    }
                                }).start();
                        }
                    }
                    if (hasFocus && playerEpisodeShelfScroll != null) {
                        int targetX = Math.max(0, v.getLeft() - (playerEpisodeShelfScroll.getWidth() - v.getWidth()) / 2);
                        if (playerEpisodeShelfScroll instanceof SmoothHorizontalScrollView) {
                            ((SmoothHorizontalScrollView) playerEpisodeShelfScroll).smoothScrollToTargetX(targetX);
                        } else {
                            playerEpisodeShelfScroll.smoothScrollTo(targetX, 0);
                        }
                    }
                }
            });

            card.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    hideEpisodeShelf();
                    if (epIdx != currentIndex) {
                        playEpisodeAtIndex(epIdx);
                    }
                }
            });

            if (i == preferredFocusIdx) {
                focusTargetRef[0] = card;
            }
            playerEpisodeShelfContainer.addView(card);
        }

        if (focusTargetRef[0] != null && playerEpisodeShelfScroll != null) {
            playerEpisodeShelfScroll.post(new Runnable() {
                @Override
                public void run() {
                    View target = focusTargetRef[0];
                    if (target != null && playerEpisodeShelfScroll != null) {
                        int targetX = Math.max(0, target.getLeft() - (playerEpisodeShelfScroll.getWidth() - target.getWidth()) / 2);
                        playerEpisodeShelfScroll.scrollTo(targetX, 0);
                        target.requestFocus();
                    }
                }
            });
        }
    }

    private void loadTmdbPreviewsForShelf() {
        if (playerTmdbPlan == null || shelfWindowEnd <= shelfWindowStart) return;
        TMDbUtils.fetchEpisodePreviewsForRange(
            playerTmdbPlan,
            shelfWindowStart + 1,
            shelfWindowEnd,
            new TMDbUtils.EpisodeRangeCallback() {
                @Override
                public void onLoaded(java.util.Map<Integer, TMDbUtils.EpisodeMeta> episodesByNumber) {
                    if (isFinishing() || isDestroyed() || !isEpisodeShelfVisible) return;
                    for (java.util.Map.Entry<Integer, TMDbUtils.EpisodeMeta> entry : episodesByNumber.entrySet()) {
                        int epNum = entry.getKey();
                        TMDbUtils.EpisodeMeta meta = entry.getValue();
                        if (meta == null) continue;
                        android.widget.ImageView thumbView = shelfThumbViews.get(epNum);
                        if (thumbView != null && meta.stillUrl != null && !meta.stillUrl.isEmpty()) {
                            NetworkUtils.loadImage(meta.stillUrl, thumbView, 280, 158);
                        }
                        TextView subView = shelfSubViews.get(epNum);
                        if (subView != null && meta.title != null && !meta.title.isEmpty()) {
                            subView.setText(meta.title);
                            subView.setVisibility(View.VISIBLE);
                        }
                    }
                }
            }
        );
    }

    @Override
    protected void onPause() {
        super.onPause();
        progressHandler.removeCallbacks(saveProgressRunnable);
        progressHandler.removeCallbacks(skipCheckerRunnable);
        progressHandler.removeCallbacks(statsCheckerRunnable);
        progressHandler.removeCallbacks(hideSeekIndicatorRunnable);
        progressHandler.removeCallbacks(resetRecoveryCountRunnable);
        if (pendingRecoveryRunnable != null) {
            progressHandler.removeCallbacks(pendingRecoveryRunnable);
            pendingRecoveryRunnable = null;
        }
        savePlaybackPosition();
        if (player != null) {
            player.pause();
        }
    }

    @Override
    public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        if (level >= TRIM_MEMORY_RUNNING_LOW) {
            NetworkUtils.trimMemoryCache(true);
        }
    }

    @Override
    public void onLowMemory() {
        super.onLowMemory();
        NetworkUtils.trimMemoryCache(true);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        shelfThumbViews.clear();
        shelfSubViews.clear();
        playerTmdbPlan = null;
        NetworkUtils.clearPendingImageLoads();
        progressHandler.removeCallbacks(saveProgressRunnable);
        progressHandler.removeCallbacks(skipCheckerRunnable);
        progressHandler.removeCallbacks(statsCheckerRunnable);
        progressHandler.removeCallbacks(hideSeekIndicatorRunnable);
        progressHandler.removeCallbacks(resetRecoveryCountRunnable);
        if (pendingRecoveryRunnable != null) {
            progressHandler.removeCallbacks(pendingRecoveryRunnable);
            pendingRecoveryRunnable = null;
        }
        if (player != null) {
            player.release();
            player = null;
        }
        if (hiddenWebView != null) {
            hiddenWebView.destroy();
        }
    }

    private void updateStreamStatsUI() {
        if (player == null) return;

        long currentPos = player.getCurrentPosition();
        long bufferedPos = player.getBufferedPosition();
        long duration = player.getDuration();

        long bufferAheadMs = Math.max(0, bufferedPos - currentPos);
        
        int bufferPercent = 0;
        if (duration > 0) {
            bufferPercent = (int) ((bufferedPos * 100) / duration);
            if (bufferPercent > 100) bufferPercent = 100;
        }

        // Formatted network speed (MB/s or KB/s)
        String speedDisplay;
        if (currentSpeedMBps >= 1.0) {
            speedDisplay = String.format(java.util.Locale.US, "%.2f MB/s", currentSpeedMBps);
        } else if (currentSpeedMBps > 0.0) {
            double kbps = currentSpeedMBps * 1024.0;
            speedDisplay = String.format(java.util.Locale.US, "%.0f KB/s", kbps);
        } else {
            speedDisplay = "0 KB/s";
        }

        // Formatted total downloaded bytes
        String dataDownloadedDisplay;
        double mbDownloaded = totalBytesDownloaded / (1024.0 * 1024.0);
        if (mbDownloaded >= 1024.0) {
            dataDownloadedDisplay = String.format(java.util.Locale.US, "%.2f GB", mbDownloaded / 1024.0);
        } else {
            dataDownloadedDisplay = String.format(java.util.Locale.US, "%.1f MB", mbDownloaded);
        }

        // Video format / resolution
        String resDisplay = "Đang tải";
        try {
            androidx.media3.common.Format format = player.getVideoFormat();
            if (format != null && format.width > 0 && format.height > 0) {
                resDisplay = format.width + "x" + format.height;
                if (format.frameRate > 0) {
                    resDisplay += " (" + (int) format.frameRate + "fps)";
                }
            } else {
                String qualityExtra = getIntent().getStringExtra("quality");
                if (qualityExtra != null && !qualityExtra.isEmpty()) {
                    resDisplay = qualityExtra;
                }
            }
        } catch (Exception ignored) {}

        // Buffer text display: If duration is not yet known or short buffer, show buffer ahead seconds
        long aheadSec = bufferAheadMs / 1000;
        String bufferText;
        if (duration > 0 && bufferPercent > 0) {
            bufferText = bufferPercent + "% (" + aheadSec + "s đệm trước)";
        } else if (aheadSec > 0) {
            bufferText = aheadSec + "s đệm trước";
        } else {
            bufferText = "Đang nạp luồng...";
        }

        // Update HUD text
        if (txtStatSpeed != null) {
            txtStatSpeed.setText("Tốc độ mạng: " + speedDisplay + " (" + String.format(java.util.Locale.US, "%.1f Mbps", currentSpeedMbps) + ")");
        }
        if (txtStatBufferPercent != null) {
            txtStatBufferPercent.setText("Đã tải vào đệm: " + bufferText);
        }
        if (txtStatResolution != null) {
            txtStatResolution.setText("Độ phân giải: " + resDisplay);
        }
        if (txtStatDownloadedBytes != null) {
            txtStatDownloadedBytes.setText("Dữ liệu đã nhận: " + dataDownloadedDisplay);
        }

        // Speed button hidden for clean minimalist player header
        if (btnStreamStats != null) {
            btnStreamStats.setVisibility(View.GONE);
        }
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (event.getAction() == KeyEvent.ACTION_DOWN) {
            int keyCode = event.getKeyCode();

            // Handle YouTube-style bottom episode shelf navigation with strict focus lock
            if (isEpisodeShelfVisible) {
                if (keyCode == KeyEvent.KEYCODE_BACK || keyCode == KeyEvent.KEYCODE_DPAD_UP) {
                    hideEpisodeShelf();
                    return true;
                }
                if (keyCode == KeyEvent.KEYCODE_DPAD_DOWN) {
                    return true;
                }
                if ((keyCode == KeyEvent.KEYCODE_DPAD_LEFT || keyCode == KeyEvent.KEYCODE_DPAD_RIGHT)
                        && playerEpisodeShelfContainer != null && playerEpisodeShelfContainer.getChildCount() > 0) {
                    int count = playerEpisodeShelfContainer.getChildCount();
                    int focusedIdx = -1;
                    View cur = getCurrentFocus();
                    for (int i = 0; i < count; i++) {
                        View child = playerEpisodeShelfContainer.getChildAt(i);
                        if (child == cur || (cur != null && cur.getParent() == child)) {
                            focusedIdx = i;
                            break;
                        }
                    }
                    if (focusedIdx < 0) {
                        focusedIdx = Math.max(0, Math.min(count - 1, currentIndex - shelfWindowStart));
                    } else {
                        focusedIdx += (keyCode == KeyEvent.KEYCODE_DPAD_RIGHT) ? 1 : -1;
                        focusedIdx = Math.max(0, Math.min(count - 1, focusedIdx));
                    }
                    playerEpisodeShelfContainer.getChildAt(focusedIdx).requestFocus();
                    return true;
                }
                return super.dispatchKeyEvent(event);
            }

            if (keyCode == KeyEvent.KEYCODE_BACK) {
                if (isControllerVisible && playerView != null) {
                    progressHandler.removeCallbacks(hideControllerRunnable);
                    playerView.hideController();
                    return true;
                }
                finish();
                return true;
            }

            if (isControllerVisible) {
                resetControllerHideTimer();
            }

            if (player != null && playerView != null) {
                View topBar = findViewById(R.id.playerTopBar);
                View centerControls = findViewById(R.id.playerCenterControls);
                View controlsRoot = findViewById(R.id.playerControlsRoot);

                boolean isSeekingOnly = isControllerVisible && (centerControls != null && centerControls.getVisibility() != View.VISIBLE);
                boolean isSkipBtnVisible = skipButtonContainer != null && skipButtonContainer.getVisibility() == View.VISIBLE && btnSkipIntroOutro != null;

                // When controller is visible, reach Skip Intro/Recap button via D-pad Right from center controls (not D-pad Down)
                if (isControllerVisible && !isSeekingOnly && isSkipBtnVisible) {
                    View focused = getCurrentFocus();
                    if (keyCode == KeyEvent.KEYCODE_DPAD_RIGHT && focused != null) {
                        View nextEpBtn = findViewById(R.id.btn_next_episode);
                        boolean isRightmostCenterBtn = focused.getId() == R.id.btn_next_episode
                                || (focused.getId() == R.id.exo_ffwd && (nextEpBtn == null || nextEpBtn.getVisibility() != View.VISIBLE));
                        if (isRightmostCenterBtn) {
                            btnSkipIntroOutro.requestFocus();
                            return true;
                        }
                    } else if (keyCode == KeyEvent.KEYCODE_DPAD_LEFT && focused == btnSkipIntroOutro) {
                        View nextEpBtn = findViewById(R.id.btn_next_episode);
                        if (nextEpBtn != null && nextEpBtn.getVisibility() == View.VISIBLE) {
                            nextEpBtn.requestFocus();
                        } else {
                            View ffwdBtn = findViewById(R.id.exo_ffwd);
                            if (ffwdBtn != null) ffwdBtn.requestFocus();
                        }
                        return true;
                    }
                }

                // If controller is visible and user presses DOWN from timeline or center controls, open episode shelf immediately
                if (isControllerVisible && !isSeekingOnly && keyCode == KeyEvent.KEYCODE_DPAD_DOWN) {
                    View focused = getCurrentFocus();
                    boolean inCenterOrTimeline = false;
                    if (focused != null) {
                        if (focused.getId() == R.id.exo_progress) {
                            inCenterOrTimeline = true;
                        } else if (centerControls != null) {
                            android.view.ViewParent p = focused.getParent();
                            while (p != null) {
                                if (p == centerControls) {
                                    inCenterOrTimeline = true;
                                    break;
                                }
                                p = p.getParent();
                            }
                        }
                    }
                    if (inCenterOrTimeline && names != null && names.size() > 1) {
                        showEpisodeShelf();
                        return true;
                    }
                }

                if (!isControllerVisible || isSeekingOnly) {
                    // D-pad Down -> Open YouTube-style Episode Preview Shelf directly (if series has > 1 episode)
                    if (keyCode == KeyEvent.KEYCODE_DPAD_DOWN && names != null && names.size() > 1) {
                        showEpisodeShelf();
                        return true;
                    }

                    // D-pad Up (or Down for single movie) -> Show/Restore full controls
                    if (keyCode == KeyEvent.KEYCODE_DPAD_UP || keyCode == KeyEvent.KEYCODE_DPAD_DOWN) {
                        if (topBar != null) topBar.setVisibility(View.VISIBLE);
                        if (centerControls != null) centerControls.setVisibility(View.VISIBLE);
                        if (controlsRoot != null) controlsRoot.setBackgroundResource(R.drawable.bg_player_controls_scrim);
                        playerView.showController();
                        return true;
                    }

                    // Press OK / Enter / Space -> Execute Skip if Skip button is focused, otherwise show full controls & toggle play/pause
                    if (keyCode == KeyEvent.KEYCODE_DPAD_CENTER || keyCode == KeyEvent.KEYCODE_ENTER || keyCode == KeyEvent.KEYCODE_SPACE) {
                        if (isSkipBtnVisible && btnSkipIntroOutro.hasFocus()) {
                            performManualSkip();
                            return true;
                        }
                        if (topBar != null) topBar.setVisibility(View.VISIBLE);
                        if (centerControls != null) centerControls.setVisibility(View.VISIBLE);
                        if (controlsRoot != null) controlsRoot.setBackgroundResource(R.drawable.bg_player_controls_scrim);
                        playerView.showController();
                        if (player.isPlaying()) {
                            player.pause();
                        } else {
                            player.play();
                        }
                        return true;
                    }

                    // D-pad Left / Right -> Seek directly WITHOUT showing player buttons, only show seek seconds HUD
                    if (keyCode == KeyEvent.KEYCODE_DPAD_LEFT || keyCode == KeyEvent.KEYCODE_DPAD_RIGHT) {
                        long duration = player.getDuration();
                        long newPos;
                        int deltaSec;
                        if (keyCode == KeyEvent.KEYCODE_DPAD_LEFT) {
                            newPos = Math.max(0, player.getCurrentPosition() - 10000);
                            deltaSec = -10;
                        } else {
                            newPos = duration > 0 ? Math.min(duration, player.getCurrentPosition() + 10000) : player.getCurrentPosition() + 10000;
                            deltaSec = 10;
                        }
                        player.seekTo(newPos);
                        showSeekIndicator(deltaSec, newPos, duration);
                        return true;
                    }
                }
            }
        }
        return super.dispatchKeyEvent(event);
    }

    private void injectCaptureScript(WebView view) {
        String script = "(function() {" +
            "if (window.hasInjectedCapture) return;" +
            "window.hasInjectedCapture = true;" +
            "console.log('Injecting capture script v2');" +
            "function reportPlaylist(text, baseUrl) {" +
            "  try {" +
            "    if (typeof text === 'string' && text.indexOf('#EXTM3U') !== -1) {" +
            "      var safeBase = (baseUrl && baseUrl.indexOf('http') === 0) ? baseUrl : window.location.href;" +
            "      window.JSInterface.onPlaylistCaptured(text, safeBase);" +
            "    }" +
            "  } catch(e) {}" +
            "}" +
            "function tryDecodeBuffer(buf, baseUrl) {" +
            "  try {" +
            "    if (!buf) return;" +
            "    var bytes = buf instanceof Uint8Array ? buf : (buf instanceof ArrayBuffer ? new Uint8Array(buf) : (buf.buffer ? new Uint8Array(buf.buffer, buf.byteOffset || 0, buf.byteLength || buf.length) : null));" +
            "    if (!bytes || bytes.length < 7) return;" +
            "    if (bytes[0]===0x23 && bytes[1]===0x45 && bytes[2]===0x58 && bytes[3]===0x54 && bytes[4]===0x4D && bytes[5]===0x33 && bytes[6]===0x55) {" +
            "      var txt = new TextDecoder('utf-8').decode(bytes);" +
            "      reportPlaylist(txt, baseUrl);" +
            "    }" +
            "  } catch(e) {}" +
            "}" +
            "try {" +
            "  var origDecode = TextDecoder.prototype.decode;" +
            "  TextDecoder.prototype.decode = function() {" +
            "    var res = origDecode.apply(this, arguments);" +
            "    if (typeof res === 'string' && res.indexOf('#EXTM3U') !== -1) {" +
            "      reportPlaylist(res, window.location.href);" +
            "    }" +
            "    return res;" +
            "  };" +
            "} catch(e) { console.error('Failed to hook TextDecoder', e); }" +
            "try {" +
            "  if (window.crypto && window.crypto.subtle && window.crypto.subtle.decrypt) {" +
            "    var origDecrypt = window.crypto.subtle.decrypt.bind(window.crypto.subtle);" +
            "    window.crypto.subtle.decrypt = function() {" +
            "      return origDecrypt.apply(window.crypto.subtle, arguments).then(function(buf) {" +
            "        tryDecodeBuffer(buf, window.location.href);" +
            "        return buf;" +
            "      });" +
            "    };" +
            "  }" +
            "} catch(e) { console.error('Failed to hook subtle.decrypt', e); }" +
            "try {" +
            "  var oldCreate = URL.createObjectURL;" +
            "  URL.createObjectURL = function(blob) {" +
            "    var url = oldCreate.apply(this, arguments);" +
            "    try {" +
            "      var reader = new FileReader();" +
            "      reader.onload = function() {" +
            "        reportPlaylist(reader.result, window.location.href);" +
            "      };" +
            "      reader.readAsText(blob);" +
            "    } catch(e2) {}" +
            "    return url;" +
            "  };" +
            "} catch(e) { console.error('Failed to hook createObjectURL', e); }" +
            "try {" +
            "  if (window.fetch) {" +
            "    var origFetch = window.fetch;" +
            "    window.fetch = function(input) {" +
            "      var reqUrl = (typeof input === 'string') ? input : (input && input.url ? input.url : window.location.href);" +
            "      return origFetch.apply(this, arguments).then(function(resp) {" +
            "        try {" +
            "          var ct = (resp.headers && resp.headers.get('content-type')) || '';" +
            "          if (ct.indexOf('mpegurl') !== -1 || ct.indexOf('text') !== -1 || ct.indexOf('octet') !== -1 || reqUrl.indexOf('.m3u8') !== -1) {" +
            "            resp.clone().text().then(function(t) { reportPlaylist(t, reqUrl); }).catch(function(){});" +
            "          }" +
            "        } catch(e3) {}" +
            "        return resp;" +
            "      });" +
            "    };" +
            "  }" +
            "} catch(e) { console.error('Failed to hook fetch', e); }" +
            "try {" +
            "  var oldOpen = XMLHttpRequest.prototype.open;" +
            "  XMLHttpRequest.prototype.open = function(method, url) {" +
            "    this._url = url;" +
            "    return oldOpen.apply(this, arguments);" +
            "  };" +
            "  var oldSend = XMLHttpRequest.prototype.send;" +
            "  XMLHttpRequest.prototype.send = function() {" +
            "    var self = this;" +
            "    var oldChange = this.onreadystatechange;" +
            "    this.onreadystatechange = function() {" +
            "      if (self.readyState === 4) {" +
            "        try {" +
            "          if (!self.responseType || self.responseType === 'text') {" +
            "            reportPlaylist(self.responseText, self._url);" +
            "          } else if (self.responseType === 'arraybuffer' && self.response) {" +
            "            tryDecodeBuffer(self.response, self._url);" +
            "          }" +
            "        } catch(e) {}" +
            "      }" +
            "      if (oldChange) oldChange.apply(this, arguments);" +
            "    };" +
            "    return oldSend.apply(this, arguments);" +
            "  };" +
            "} catch(e) { console.error('Failed to hook XHR', e); }" +
            "})();";
        view.evaluateJavascript(script, null);
    }

    private void processAndPlayPlaylist(String playlistText, String baseUrl) {
        if (isM3u8Captured || playlistText == null || !playlistText.contains("#EXTM3U")) return;
        // For encrypted embed hosts like streamc.xyz, skip master playlists whose variant URLs are still encrypted
        // and wait for the decrypted media playlist (#EXTINF).
        boolean isMasterOnly = playlistText.contains("#EXT-X-STREAM-INF") && !playlistText.contains("#EXTINF");
        if (isMasterOnly && baseUrl != null && baseUrl.toLowerCase().contains("streamc")) {
            android.util.Log.d("PlayerActivity", "Skipping encrypted streamc master playlist, waiting for media playlist...");
            return;
        }
        isM3u8Captured = true;

        // Convert relative URLs inside playlist to absolute URLs
        StringBuilder newPlaylist = new StringBuilder();
        String[] lines = playlistText.split("\n");
        for (String line : lines) {
            String trimmed = line.trim();
            if (!trimmed.isEmpty() && !trimmed.startsWith("#")) {
                if (!trimmed.startsWith("http://") && !trimmed.startsWith("https://")) {
                    trimmed = resolveRelativeUrl(baseUrl, trimmed);
                }
            } else if (trimmed.startsWith("#EXT-X-KEY") && trimmed.contains("URI=\"")) {
                int uriStart = trimmed.indexOf("URI=\"") + 5;
                int uriEnd = trimmed.indexOf("\"", uriStart);
                if (uriEnd > uriStart) {
                    String keyUri = trimmed.substring(uriStart, uriEnd);
                    if (!keyUri.startsWith("http://") && !keyUri.startsWith("https://")) {
                        String absKeyUri = resolveRelativeUrl(baseUrl, keyUri);
                        trimmed = trimmed.substring(0, uriStart) + absKeyUri + trimmed.substring(uriEnd);
                    }
                }
            }
            newPlaylist.append(trimmed).append("\n");
        }

        // Save HLS playlist to local stream.m3u8 file
        java.io.File cacheFile = new java.io.File(getCacheDir(), "stream.m3u8");
        try (java.io.FileWriter writer = new java.io.FileWriter(cacheFile)) {
            writer.write(newPlaylist.toString());
            android.util.Log.d("PlayerActivity", "Saved playlist to: " + cacheFile.getAbsolutePath() + " (len=" + newPlaylist.length() + ")");
            playVideoStream(Uri.fromFile(cacheFile).toString());
        } catch (Exception e) {
            e.printStackTrace();
            playVideoStream(baseUrl);
        }
    }

    private String resolveRelativeUrl(String baseUrl, String relativePath) {
        try {
            java.net.URL base = new java.net.URL(baseUrl);
            java.net.URL absolute = new java.net.URL(base, relativePath);
            return absolute.toString();
        } catch (Exception e) {
            return relativePath;
        }
    }

    private androidx.media3.datasource.HttpDataSource.Factory createResilientHttpDataSourceFactory(
            androidx.media3.exoplayer.upstream.DefaultBandwidthMeter transferListener) {
        final String ua = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36";
        try {
            javax.net.ssl.X509TrustManager trustAllManager = new javax.net.ssl.X509TrustManager() {
                @Override
                public java.security.cert.X509Certificate[] getAcceptedIssuers() {
                    return new java.security.cert.X509Certificate[0];
                }
                @Override
                public void checkClientTrusted(java.security.cert.X509Certificate[] certs, String authType) {}
                @Override
                public void checkServerTrusted(java.security.cert.X509Certificate[] certs, String authType) {}
            };
            javax.net.ssl.SSLContext sslContext = javax.net.ssl.SSLContext.getInstance("TLS");
            sslContext.init(null, new javax.net.ssl.TrustManager[]{ trustAllManager }, new java.security.SecureRandom());

            okhttp3.OkHttpClient okHttpClient = new okhttp3.OkHttpClient.Builder()
                .connectTimeout(20, java.util.concurrent.TimeUnit.SECONDS)
                .readTimeout(25, java.util.concurrent.TimeUnit.SECONDS)
                .writeTimeout(20, java.util.concurrent.TimeUnit.SECONDS)
                .retryOnConnectionFailure(true)
                .followRedirects(true)
                .followSslRedirects(true)
                .connectionPool(new okhttp3.ConnectionPool(4, 30, java.util.concurrent.TimeUnit.SECONDS))
                .sslSocketFactory(sslContext.getSocketFactory(), trustAllManager)
                .hostnameVerifier(new javax.net.ssl.HostnameVerifier() {
                    @Override
                    public boolean verify(String hostname, javax.net.ssl.SSLSession session) {
                        return true;
                    }
                })
                .build();

            return new androidx.media3.datasource.okhttp.OkHttpDataSource.Factory(okHttpClient)
                .setUserAgent(ua)
                .setTransferListener(transferListener);
        } catch (Throwable t) {
            android.util.Log.w("PlayerActivity", "OkHttpDataSource init failed, falling back to DefaultHttpDataSource: " + t.getMessage());
            return new androidx.media3.datasource.DefaultHttpDataSource.Factory()
                .setUserAgent(ua)
                .setConnectTimeoutMs(20000)
                .setReadTimeoutMs(25000)
                .setAllowCrossProtocolRedirects(true)
                .setTransferListener(transferListener);
        }
    }

    private String getRefererForEmbed(String embedUrl) {
        try {
            java.net.URL url = new java.net.URL(embedUrl);
            return url.getProtocol() + "://" + url.getHost() + "/";
        } catch (Exception e) {
            return "https://phim.nguonc.com/";
        }
    }



    @Override
    public void finish() {
        super.finish();
        overridePendingTransition(R.anim.fade_in, R.anim.fade_out);
    }
}

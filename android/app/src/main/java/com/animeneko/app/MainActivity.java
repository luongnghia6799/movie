package com.animeneko.app;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.RelativeLayout;
import android.animation.ArgbEvaluator;
import android.animation.ValueAnimator;
import android.graphics.Bitmap;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.UnsupportedEncodingException;
import java.net.URLEncoder;
import java.util.ArrayList;

public class MainActivity extends Activity {
    private android.widget.AutoCompleteTextView searchEditText;
    private View heroLayout;
    private RelativeLayout rootMainLayout;
    private TextView heroTitle, heroDesc, heroBadge, heroClock, heroDate, headerClock, headerDate;
    private android.widget.ImageView imgHeroPoster, appSharpBackgroundImageView;
    private TextView btnHeroPlay;
    private android.graphics.Typeface appFont;
    private android.graphics.Typeface displayFont;
    private TextView btnSleepTimer; // Kept as null to satisfy obsolete countdown updates
    private java.util.ArrayList<String> suggestionsList;
    private android.widget.ArrayAdapter<String> suggestionAdapter;

    // Sleep Timer fields
    private static long sleepEndTime = 0;
    private static final android.os.Handler sleepHandler = new android.os.Handler();
    private static Runnable sleepRunnable;
    private static Runnable sleepCountdownRunnable;

    private TextView row1Title, row2Title, row3Title, row4Title, row5Title;
    private View row1ScrollView, row2ScrollView, row3ScrollView, row4ScrollView, row5ScrollView;
    private LinearLayout row1Container, row2Container, row3Container, row4Container, row5Container;
    private ProgressBar progressBar;
    private LinearLayout homeErrorLayout;
    private Button btnRetryHome;

    // Redesign Top Tabs and Containers
    private RelativeLayout headerLayout;
    private android.widget.ImageView btnTabHome, btnTabDiscover, btnTabVietnam, btnTabFavorites, btnTabHistory, btnTabAccount;
    private android.widget.ImageView btnTabSearch;
    private boolean isSeeAllVietnamMode = false;
    private ScrollView homeScrollView, discoverLayout, searchLayout, seeAllLayout, favoritesLayout, historyLayout;
    private LinearLayout searchResultRowsContainer, favoritesListContainer, historyListContainer;
    private TextView searchResultTitle, seeAllTitle, txtPageIndicator;
    private Button btnClearHistory, btnPrevPage, btnNextPage;
    private LinearLayout filterYearContainer, filterGenreContainer, seeAllResultContainer;
    private LinearLayout discoverCategoryTabsContainer, seeAllCategoryTabsContainer;
    private String currentSeeAllType = "phim-bo";
    private int currentSeeAllPage = 1;
    private String currentSelectedYear = "";
    private String currentSelectedGenre = "";
    private LinearLayout discoverRow1Container, discoverRow2Container, discoverRow3Container, discoverRow4Container;
    private boolean isDiscoverDataLoaded = false;
    private String homeSource = "kkphim";
    private String appMode = "vietsub"; // "vietsub" or "torrent"
    private android.widget.ImageView btnSwitchAppMode;
    private LinearLayout sourceContainerLayout;
    private TextView txtSourceLabel;
    private Button btnNavSourceNguonC, btnNavSourceKKPhim, btnNavSourceOPhim, btnNavSourceVSMOV;
    private android.widget.ImageView appBackgroundImageView;

    private String heroSlug = "dao-hai-tac-9-no-vao-mua-dong-hoa-sakura-dieu-ky";
    private String activeTab = "home";
    private int currentHomeLoadSessionId = 0;
    private int currentSearchSessionId = 0;
    private boolean isFirstLaunchFocusRequested = false;

    private final android.os.Handler clockHandler = new android.os.Handler();
    private final Runnable clockRunnable = new Runnable() {
        @Override
        public void run() {
            try {
                java.util.Date now = new java.util.Date();
                if (heroClock != null) {
                    java.text.SimpleDateFormat sdfClock = new java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault());
                    heroClock.setText(sdfClock.format(now));
                }
                if (heroDate != null) {
                    java.text.SimpleDateFormat sdfDate = new java.text.SimpleDateFormat("EEEE, dd/MM", new java.util.Locale("vi"));
                    String dateStr = sdfDate.format(now);
                    if (dateStr.length() > 0) {
                        dateStr = dateStr.substring(0, 1).toUpperCase() + dateStr.substring(1);
                    }
                    heroDate.setText(dateStr);
                }
                if (headerClock != null) {
                    java.text.SimpleDateFormat sdfClock = new java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault());
                    headerClock.setText(sdfClock.format(now));
                }
                if (headerDate != null) {
                    java.text.SimpleDateFormat sdfDate = new java.text.SimpleDateFormat("dd/MM", java.util.Locale.getDefault());
                    headerDate.setText(sdfDate.format(now));
                }
            } catch (Exception e) {
                e.printStackTrace();
            }
            clockHandler.postDelayed(this, 1000);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        
        // 1. Bypass SSL check to support older Android TV Boxes/Emulators
        NetworkUtils.disableSSLCertificateChecking();

        // Detect <= 2GB RAM / older Android TV devices
        try {
            android.app.ActivityManager am = (android.app.ActivityManager) getSystemService(Context.ACTIVITY_SERVICE);
            if (am != null) {
                android.app.ActivityManager.MemoryInfo mi = new android.app.ActivityManager.MemoryInfo();
                am.getMemoryInfo(mi);
                isLowRamDevice = am.isLowRamDevice()
                        || mi.totalMem <= 2_400_000_000L
                        || am.getMemoryClass() <= 256;
            }
        } catch (Throwable ignored) {}

        // Initialize HTTP Response Cache for network optimization
        try {
            java.io.File httpCacheDir = new java.io.File(getCacheDir(), "http");
            long httpCacheSize = 10 * 1024 * 1024; // 10 MiB
            android.net.http.HttpResponseCache.install(httpCacheDir, httpCacheSize);
        } catch (java.io.IOException e) {
            android.util.Log.i("AnimeNeko", "HTTP response cache installation failed: " + e);
        }

        setContentView(R.layout.activity_main);

        try {
            appFont = androidx.core.content.res.ResourcesCompat.getFont(this, R.font.be_vietnam_pro);
            displayFont = androidx.core.content.res.ResourcesCompat.getFont(this, R.font.cormorant_garamond_bold);
        } catch (Exception e) {
            appFont = null;
            displayFont = null;
        }

        // Bind existing views
        searchEditText = findViewById(R.id.searchEditText);
        
        // Setup AutoComplete Search Suggestions
        final String[] popularSuggestions = {
            "Đảo Hải Tặc (One Piece)", "Thám Tử Lừng Danh Conan", "Naruto", "Chú Thuật Hồi Chiến (Jujutsu Kaisen)",
            "Thanh Gươm Diệt Quỷ (Demon Slayer)", "Đại Chiến Titan (Attack on Titan)", "Rồng Ngọc (Dragon Ball)",
            "Black Clover", "Học Viện Siêu Anh Hùng", "Boruto", "Tokyo Ghoul"
        };
        suggestionsList = new java.util.ArrayList<>(java.util.Arrays.asList(popularSuggestions));
        suggestionAdapter = new android.widget.ArrayAdapter<>(
            this, android.R.layout.simple_dropdown_item_1line, suggestionsList
        );
        searchEditText.setAdapter(suggestionAdapter);
        searchEditText.setOnItemClickListener(new android.widget.AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(android.widget.AdapterView<?> parent, View view, int position, long id) {
                String selection = (String) parent.getItemAtPosition(position);
                searchEditText.setText(selection);
                searchEditText.setSelection(selection.length());
                performSearch(selection);
            }
        });

        rootMainLayout = findViewById(R.id.rootMainLayout);
        appSharpBackgroundImageView = findViewById(R.id.appSharpBackgroundImageView);
        // Silent check for newer GitHub Release (by commit SHA & version tag) after startup settles
        marqueeHandler.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (!isFinishing() && !isDestroyed()) {
                    AppUpdateManager.checkForUpdates(MainActivity.this, false);
                }
            }
        }, 3500);
        headerLayout = findViewById(R.id.headerLayout);
        heroLayout = findViewById(R.id.heroLayout);
        heroBadge = findViewById(R.id.heroBadge);
        heroTitle = findViewById(R.id.heroTitle);
        heroDesc = findViewById(R.id.heroDesc);
        headerClock = findViewById(R.id.headerClock);
        headerDate = findViewById(R.id.headerDate);
        imgHeroPoster = findViewById(R.id.imgHeroPoster);
        btnHeroPlay = findViewById(R.id.btnHeroPlay);

        applyAppFont(heroBadge, true);
        if (heroTitle != null && displayFont != null) {
            heroTitle.setTypeface(displayFont, android.graphics.Typeface.BOLD);
        } else {
            applyAppFont(heroTitle, true);
        }
        applyAppFont(heroDesc, false);
        applyAppFont(btnHeroPlay, true);
        if (btnHeroPlay != null) {
            btnHeroPlay.setTextColor(0xff0e0c09);
            btnHeroPlay.post(new Runnable() {
                @Override
                public void run() {
                    if ("home".equals(activeTab) && btnHeroPlay.getVisibility() == View.VISIBLE) {
                        btnHeroPlay.requestFocus();
                    }
                }
            });
        }
        setupFocusScale(btnHeroPlay);

        row1Title = findViewById(R.id.row1Title);
        row2Title = findViewById(R.id.row2Title);
        row3Title = findViewById(R.id.row3Title);
        row4Title = findViewById(R.id.row4Title);
        row5Title = findViewById(R.id.row5Title);
        row1ScrollView = findViewById(R.id.row1ScrollView);
        row2ScrollView = findViewById(R.id.row2ScrollView);
        row3ScrollView = findViewById(R.id.row3ScrollView);
        row4ScrollView = findViewById(R.id.row4ScrollView);
        row5ScrollView = findViewById(R.id.row5ScrollView);
        row1Container = findViewById(R.id.row1Container);
        row2Container = findViewById(R.id.row2Container);
        row3Container = findViewById(R.id.row3Container);
        row4Container = findViewById(R.id.row4Container);
        row5Container = findViewById(R.id.row5Container);
        progressBar = findViewById(R.id.progressBar);
        homeErrorLayout = findViewById(R.id.homeErrorLayout);
        btnRetryHome = findViewById(R.id.btnRetryHome);

        if (btnRetryHome != null) {
            setupFocusScale(btnRetryHome);
            btnRetryHome.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    loadHomeData();
                }
            });
        }

        // Bind tabs and switchable layouts
        btnTabHome = findViewById(R.id.btnTabHome);
        btnTabDiscover = findViewById(R.id.btnTabDiscover);
        btnTabVietnam = findViewById(R.id.btnTabVietnam);
        btnTabFavorites = findViewById(R.id.btnTabFavorites);
        btnTabHistory = findViewById(R.id.btnTabHistory);
        btnTabAccount = findViewById(R.id.btnTabAccount);
        btnTabSearch = findViewById(R.id.btnTabSearch);
        
        // Khởi tạo Firebase SDK Native & Tự động đăng nhập mặc định + Đồng bộ thời gian thực
        try {
            FirebaseSyncManager.init();
            final FirebaseSyncManager.SyncCallback refreshSyncedUi = new FirebaseSyncManager.SyncCallback() {
                @Override
                public void onSyncComplete() {
                    if (!isFinishing() && !isDestroyed()) {
                        runOnUiThread(new Runnable() {
                            @Override
                            public void run() {
                                try {
                                    updateDashboard();
                                    if ("favorites".equals(activeTab)) {
                                        loadFavorites();
                                    } else if ("history".equals(activeTab)) {
                                        loadHistory();
                                    }
                                    loadHistoryRow();
                                    updateTabStyles();
                                } catch (Throwable t) {
                                    t.printStackTrace();
                                }
                            }
                        });
                    }
                }
            };
            FirebaseSyncManager.ensureDefaultLogin(this, new FirebaseSyncManager.SyncCallback() {
                @Override
                public void onSyncComplete() {
                    refreshSyncedUi.onSyncComplete();
                    FirebaseSyncManager.startRealtimeSync(MainActivity.this, refreshSyncedUi);
                }
            });
        } catch (Throwable t) {
            android.util.Log.e("MainActivity", "Firebase init error: " + t.getMessage());
        }
        homeScrollView = findViewById(R.id.homeScrollView);
        if (homeScrollView != null) {
            homeScrollView.getViewTreeObserver().addOnScrollChangedListener(new android.view.ViewTreeObserver.OnScrollChangedListener() {
                @Override
                public void onScrollChanged() {
                    updateHeroSharpBackdropFade();
                }
            });
        }

        // Set frosted glass sidebar background once
        if (headerLayout != null) {
            headerLayout.setBackgroundResource(R.drawable.bg_sidebar_glass);
        }
        discoverLayout = findViewById(R.id.discoverLayout);
        favoritesLayout = findViewById(R.id.favoritesLayout);
        historyLayout = findViewById(R.id.historyLayout);
        searchLayout = findViewById(R.id.searchLayout);
        favoritesListContainer = findViewById(R.id.favoritesListContainer);
        historyListContainer = findViewById(R.id.historyListContainer);
        searchResultRowsContainer = findViewById(R.id.searchResultRowsContainer);
        searchResultTitle = findViewById(R.id.searchResultTitle);
        btnClearHistory = findViewById(R.id.btnClearHistory);
        seeAllLayout = findViewById(R.id.seeAllLayout);
        seeAllTitle = findViewById(R.id.seeAllTitle);
        txtPageIndicator = findViewById(R.id.txtPageIndicator);
        filterYearContainer = findViewById(R.id.filterYearContainer);
        filterGenreContainer = findViewById(R.id.filterGenreContainer);
        seeAllResultContainer = findViewById(R.id.seeAllResultContainer);
        btnPrevPage = findViewById(R.id.btnPrevPage);
        btnNextPage = findViewById(R.id.btnNextPage);
        btnNavSourceNguonC = findViewById(R.id.btnNavSourceNguonC);
        btnNavSourceKKPhim = findViewById(R.id.btnNavSourceKKPhim);
        btnNavSourceOPhim = findViewById(R.id.btnNavSourceOPhim);
        btnNavSourceVSMOV = findViewById(R.id.btnNavSourceVSMOV);
        btnSwitchAppMode = findViewById(R.id.btnSwitchAppMode);
        sourceContainerLayout = findViewById(R.id.sourceContainerLayout);
        txtSourceLabel = findViewById(R.id.txtSourceLabel);
        appBackgroundImageView = findViewById(R.id.appBackgroundImageView);

        if (btnSwitchAppMode != null) {
            btnSwitchAppMode.setVisibility(View.GONE);
            btnSwitchAppMode.setFocusable(false);
            btnSwitchAppMode.setClickable(false);
        }

        discoverRow1Container = findViewById(R.id.discoverRow1Container);
        discoverRow2Container = findViewById(R.id.discoverRow2Container);
        discoverRow3Container = findViewById(R.id.discoverRow3Container);
        discoverRow4Container = findViewById(R.id.discoverRow4Container);
        discoverCategoryTabsContainer = findViewById(R.id.discoverCategoryTabsContainer);
        seeAllCategoryTabsContainer = findViewById(R.id.seeAllCategoryTabsContainer);
        populateEditorialCategoryBar(discoverCategoryTabsContainer, "phim-bo", false);
        
        appBackgroundImageView = findViewById(R.id.appBackgroundImageView);
        setupLazyScrollListeners();

        if (btnNavSourceNguonC != null) btnNavSourceNguonC.setVisibility(View.GONE);
        if (btnNavSourceKKPhim != null) btnNavSourceKKPhim.setVisibility(View.VISIBLE);
        if (btnNavSourceOPhim != null) btnNavSourceOPhim.setVisibility(View.GONE);
        if (btnNavSourceVSMOV != null) btnNavSourceVSMOV.setVisibility(View.VISIBLE);

        // Setup Focus scale effect for static elements
        setupFocusScale(btnHeroPlay);
        
        // Custom focus listener for searchEditText to open soft keyboard
        searchEditText.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override
            public void onFocusChange(final View v, boolean hasFocus) {
                applyScale(v, hasFocus);
                if (hasFocus) {
                    if (searchLayout != null) {
                        searchLayout.smoothScrollTo(0, 0);
                    }
                    v.postDelayed(new Runnable() {
                        @Override
                        public void run() {
                            android.view.inputmethod.InputMethodManager imm = (android.view.inputmethod.InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
                            if (imm != null) {
                                imm.showSoftInput(v, android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT);
                            }
                        }
                    }, 200);
                }
            }
        });

        // Click listener for searchEditText to open soft keyboard when clicked
        searchEditText.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                searchEditText.requestFocus();
                android.view.inputmethod.InputMethodManager imm = (android.view.inputmethod.InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
                if (imm != null) {
                    imm.showSoftInput(searchEditText, android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT);
                }
            }
        });

        setupFocusScale(btnTabHome);
        setupFocusScale(btnTabFavorites);
        setupFocusScale(btnTabHistory);
        setupFocusScale(btnClearHistory);
        if (btnPrevPage != null) setupFocusScale(btnPrevPage);
        if (btnNextPage != null) setupFocusScale(btnNextPage);
        setupFocusScale(btnNavSourceKKPhim);
        setupFocusScale(btnNavSourceVSMOV);
        setupFocusScale(btnNavSourceNguonC);

        if (btnNavSourceKKPhim != null) {
            btnNavSourceKKPhim.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    switchHomeSource("kkphim");
                    SharedPreferences prefs = getSharedPreferences("AnimeNekoPrefs", MODE_PRIVATE);
                    prefs.edit().putString("api_source", "kkphim").apply();
                }
            });
        }

        if (btnNavSourceVSMOV != null) {
            btnNavSourceVSMOV.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    switchHomeSource("vsmov");
                    SharedPreferences prefs = getSharedPreferences("AnimeNekoPrefs", MODE_PRIVATE);
                    prefs.edit().putString("api_source", "vsmov").apply();
                }
            });
        }

        if (btnNavSourceNguonC != null) {
            btnNavSourceNguonC.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    switchHomeSource("nguonc");
                    SharedPreferences prefs = getSharedPreferences("AnimeNekoPrefs", MODE_PRIVATE);
                    prefs.edit().putString("api_source", "nguonc").apply();
                }
            });
        }

        updateNavSourceUI();



        // Tab click/focus handling
        btnTabHome.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                switchTab("home");
            }
        });
        btnTabHome.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override
            public void onFocusChange(View v, boolean hasFocus) {
                applyScale(v, hasFocus);
                updateTabStyles();
            }
        });

        if (btnTabDiscover != null) {
            btnTabDiscover.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    switchTab("discover");
                }
            });
            btnTabDiscover.setOnFocusChangeListener(new View.OnFocusChangeListener() {
                @Override
                public void onFocusChange(View v, boolean hasFocus) {
                    applyScale(v, hasFocus);
                    updateTabStyles();
                }
            });
        }

        if (btnTabVietnam != null) {
            btnTabVietnam.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    switchTab("vietnam");
                }
            });
            btnTabVietnam.setOnFocusChangeListener(new View.OnFocusChangeListener() {
                @Override
                public void onFocusChange(View v, boolean hasFocus) {
                    applyScale(v, hasFocus);
                    updateTabStyles();
                }
            });
        }

        btnTabFavorites.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                switchTab("favorites");
            }
        });
        btnTabFavorites.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override
            public void onFocusChange(View v, boolean hasFocus) {
                applyScale(v, hasFocus);
                updateTabStyles();
            }
        });

        btnTabHistory.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                switchTab("history");
            }
        });
        btnTabHistory.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override
            public void onFocusChange(View v, boolean hasFocus) {
                applyScale(v, hasFocus);
                updateTabStyles();
            }
        });

        if (btnTabAccount != null) {
            setupFocusScale(btnTabAccount);
            btnTabAccount.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    FirebaseSyncManager.showAccountDialog(MainActivity.this, btnTabAccount, new FirebaseSyncManager.SyncCallback() {
                        @Override
                        public void onSyncComplete() {
                            if (FirebaseSyncManager.isUserLoggedIn()) {
                                FirebaseSyncManager.startRealtimeSync(MainActivity.this, new FirebaseSyncManager.SyncCallback() {
                                    @Override
                                    public void onSyncComplete() {
                                        if (!isFinishing() && !isDestroyed()) {
                                            runOnUiThread(new Runnable() {
                                                @Override
                                                public void run() {
                                                    updateDashboard();
                                                    if ("favorites".equals(activeTab)) loadFavorites();
                                                    else if ("history".equals(activeTab)) loadHistory();
                                                    loadHistoryRow();
                                                    updateTabStyles();
                                                }
                                            });
                                        }
                                    }
                                });
                            } else {
                                FirebaseSyncManager.stopRealtimeSync();
                            }
                            updateDashboard();
                            if ("favorites".equals(activeTab)) {
                                loadFavorites();
                            } else if ("history".equals(activeTab)) {
                                loadHistory();
                            }
                            loadHistoryRow();
                            updateTabStyles();
                        }
                    });
                }
            });
            btnTabAccount.setOnFocusChangeListener(new View.OnFocusChangeListener() {
                @Override
                public void onFocusChange(View v, boolean hasFocus) {
                    applyScale(v, hasFocus);
                    updateTabStyles();
                }
            });
        }

        if (btnTabSearch != null) {
            btnTabSearch.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    switchTab("search");
                }
            });
            btnTabSearch.setOnFocusChangeListener(new View.OnFocusChangeListener() {
                @Override
                public void onFocusChange(View v, boolean hasFocus) {
                    applyScale(v, hasFocus);
                    updateTabStyles();
                }
            });
        }

        btnClearHistory.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                SharedPreferences prefs = getSharedPreferences("AnimeNekoPrefs", MODE_PRIVATE);
                prefs.edit().putString("history", "[]").apply();
                FirebaseSyncManager.clearCloudHistory(MainActivity.this);
                Toast.makeText(MainActivity.this, "Đã xóa toàn bộ lịch sử xem", Toast.LENGTH_SHORT).show();
                loadHistory();
            }
        });

        // Search Action Listener
        searchEditText.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override
            public boolean onEditorAction(TextView v, int actionId, KeyEvent event) {
                if (actionId == EditorInfo.IME_ACTION_SEARCH || 
                    (event != null && (event.getKeyCode() == KeyEvent.KEYCODE_ENTER || event.getKeyCode() == KeyEvent.KEYCODE_DPAD_CENTER) && event.getAction() == KeyEvent.ACTION_DOWN)) {
                    String query = searchEditText.getText().toString().trim();
                    
                    if (!query.isEmpty()) {
                        performSearch(query);
                    } else {
                        restoreHomeView();
                    }
                    return true;
                }
                return false;
            }
        });

        searchEditText.setOnKeyListener(new View.OnKeyListener() {
            @Override
            public boolean onKey(View v, int keyCode, KeyEvent event) {
                if (event.getAction() == KeyEvent.ACTION_DOWN && 
                    (keyCode == KeyEvent.KEYCODE_ENTER || keyCode == KeyEvent.KEYCODE_DPAD_CENTER)) {
                    String query = searchEditText.getText().toString().trim();
                    if (!query.isEmpty()) {
                        performSearch(query);
                    } else {
                        restoreHomeView();
                    }
                    return true;
                }
                return false;
            }
        });

        // Keep Header navbar permanently visible and fixed at the top
        if (headerLayout != null) {
            headerLayout.setTranslationY(0);
        }

        // Dynamic landscape background for heroLayout
        updateHeroBackground();
        if (imgHeroPoster != null && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.LOLLIPOP) {
            imgHeroPoster.setClipToOutline(false);
        }

        // Initial loading
        updateDashboard();
        
        // Force Vietsub mode by default (Torrent Cinema temporarily disabled/hidden)
        SharedPreferences prefs = getSharedPreferences("AnimeNekoPrefs", MODE_PRIVATE);
        appMode = "vietsub";
        prefs.edit().putString("app_mode", "vietsub").apply();
        updateModeUI();
        if (prefs.contains("api_source")) {
            homeSource = prefs.getString("api_source", "kkphim");
            if ("ophim".equals(homeSource) || "nguonc".equals(homeSource)) {
                homeSource = "kkphim";
                prefs.edit().putString("api_source", "kkphim").apply();
            }
            updateNavSourceUI();
            loadHomeData();
        } else {
            showSourceSelectionDialog();
        }
        switchTab("home");
    }

    @Override
    protected void onResume() {
        super.onResume();
        updateDashboard();
        clockHandler.post(clockRunnable);

        // Restore Sleep Timer countdown UI if active
        if (sleepEndTime > System.currentTimeMillis()) {
            if (sleepCountdownRunnable != null) {
                sleepHandler.removeCallbacks(sleepCountdownRunnable);
            }
            sleepCountdownRunnable = new Runnable() {
                @Override
                public void run() {
                    long remaining = sleepEndTime - System.currentTimeMillis();
                    if (remaining > 0) {
                        long mins = remaining / 60000;
                        long secs = (remaining % 60000) / 1000;
                        if (btnSleepTimer != null) {
                            btnSleepTimer.setText(String.format("Tắt sau %02d:%02d", mins, secs));
                        }
                        sleepHandler.postDelayed(this, 1000);
                    } else {
                        if (btnSleepTimer != null) {
                            btnSleepTimer.setText("Hẹn giờ tắt");
                        }
                    }
                }
            };
            sleepHandler.post(sleepCountdownRunnable);
        } else {
            if (btnSleepTimer != null) {
                btnSleepTimer.setText("Hẹn giờ tắt");
            }
        }

        // Refresh active views if they rely on local storage
        if ("favorites".equals(activeTab)) {
            loadFavorites();
        } else if ("history".equals(activeTab)) {
            loadHistory();
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        cancelPendingTrailerPreview();
        dismissMiniTrailerOverlay(false);
        clockHandler.removeCallbacks(clockRunnable);
        if (sleepCountdownRunnable != null) {
            sleepHandler.removeCallbacks(sleepCountdownRunnable);
        }
    }

    @Override
    protected void onStop() {
        super.onStop();
        // Trim half of poster cache when navigating to Detail/Player to keep RAM free on 2GB TVs
        NetworkUtils.trimMemoryCache(false);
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
    protected void onDestroy() {
        super.onDestroy();
        cancelPendingTrailerPreview();
        dismissMiniTrailerOverlay(false);
        clockHandler.removeCallbacks(clockRunnable);
        backdropHandler.removeCallbacksAndMessages(null);
        marqueeHandler.removeCallbacksAndMessages(null);
        trailerPreviewHandler.removeCallbacksAndMessages(null);
        FirebaseSyncManager.stopRealtimeSync();
        NetworkUtils.clearPendingImageLoads();
    }

    private void switchTab(String tabName) {
        switchTab(tabName, false);
    }

    private void switchTab(String tabName, boolean isSearching) {
        NetworkUtils.clearPendingImageLoads();
        activeTab = tabName;
        btnTabHome.setSelected("home".equals(tabName));
        if (btnTabDiscover != null) btnTabDiscover.setSelected("discover".equals(tabName));
        if (btnTabVietnam != null) btnTabVietnam.setSelected("vietnam".equals(tabName));
        btnTabFavorites.setSelected("favorites".equals(tabName));
        btnTabHistory.setSelected("history".equals(tabName));
        if (btnTabSearch != null) btnTabSearch.setSelected("search".equals(tabName));



        // Dynamically update D-Pad nextFocusRightId from Left Sidebar to active tab content
        int targetFocusRightId = R.id.btnNavSourceKKPhim;
        if ("discover".equals(tabName) || "vietnam".equals(tabName)) {
            targetFocusRightId = R.id.seeAllCategoryTabsContainer;
        } else if ("favorites".equals(tabName)) {
            targetFocusRightId = R.id.favoritesListContainer;
        } else if ("history".equals(tabName)) {
            targetFocusRightId = R.id.btnClearHistory;
        } else if ("search".equals(tabName)) {
            targetFocusRightId = R.id.searchEditText;
        }

        btnTabHome.setNextFocusRightId(targetFocusRightId);
        if (btnTabDiscover != null) btnTabDiscover.setNextFocusRightId(targetFocusRightId);
        if (btnTabVietnam != null) btnTabVietnam.setNextFocusRightId(targetFocusRightId);
        btnTabFavorites.setNextFocusRightId(targetFocusRightId);
        btnTabHistory.setNextFocusRightId(targetFocusRightId);
        if (btnTabAccount != null) btnTabAccount.setNextFocusRightId(targetFocusRightId);
        if (btnTabSearch != null) btnTabSearch.setNextFocusRightId(targetFocusRightId);

        if ("search".equals(tabName)) {
            if (searchResultRowsContainer != null) searchResultRowsContainer.setNextFocusUpId(R.id.searchEditText);
        }

        homeScrollView.setVisibility("home".equals(tabName) ? View.VISIBLE : View.GONE);
        if (!"home".equals(tabName) && homeErrorLayout != null) {
            homeErrorLayout.setVisibility(View.GONE);
        }
        // Old multi-row discoverLayout is replaced directly by the editorial seeAllLayout
        if (discoverLayout != null) discoverLayout.setVisibility(View.GONE);
        favoritesLayout.setVisibility("favorites".equals(tabName) ? View.VISIBLE : View.GONE);
        historyLayout.setVisibility("history".equals(tabName) ? View.VISIBLE : View.GONE);
        if (searchLayout != null) searchLayout.setVisibility("search".equals(tabName) ? View.VISIBLE : View.GONE);
        if (seeAllLayout != null) seeAllLayout.setVisibility(("discover".equals(tabName) || "vietnam".equals(tabName)) ? View.VISIBLE : View.GONE);

        if ("discover".equals(tabName)) {
            if (isSeeAllVietnamMode || !isDiscoverDataLoaded || seeAllResultContainer == null || seeAllResultContainer.getChildCount() == 0) {
                isSeeAllVietnamMode = false;
                isDiscoverDataLoaded = true;
                openSeeAllCategory("phim-bo", "Phim Bộ");
            } else {
                focusActiveSeeAllCategoryTab();
            }
        } else if ("vietnam".equals(tabName)) {
            if (!isSeeAllVietnamMode || seeAllResultContainer == null || seeAllResultContainer.getChildCount() == 0) {
                isSeeAllVietnamMode = true;
                openSeeAllCategory("phim-bo", "Phim Bộ");
            } else {
                focusActiveSeeAllCategoryTab();
            }
        } else if ("favorites".equals(tabName)) {
            loadFavorites();
        } else if ("history".equals(tabName)) {
            loadHistory();
        } else if ("search".equals(tabName)) {
            if (searchEditText != null) {
                searchEditText.requestFocus();
            }
        }
        View targetContainer = null;
        if ("home".equals(tabName)) targetContainer = homeScrollView;
        else if ("discover".equals(tabName) || "vietnam".equals(tabName)) targetContainer = seeAllLayout;
        else if ("favorites".equals(tabName)) targetContainer = favoritesLayout;
        else if ("history".equals(tabName)) targetContainer = historyLayout;
        else if ("search".equals(tabName)) targetContainer = searchLayout;
        animateTabOpen(targetContainer);
        updateHeroSharpBackdropFade();

        updateTabStyles();
    }

    private void updateHeroSharpBackdropFade() {
        if (appSharpBackgroundImageView == null) return;
        if (!"home".equals(activeTab) || homeScrollView == null) {
            appSharpBackgroundImageView.setAlpha(0f);
            return;
        }
        float density = getResources().getDisplayMetrics().density;
        int scrollY = homeScrollView.getScrollY();
        float fade = Math.max(0f, Math.min(1f, 1f - (scrollY / (220f * density))));
        appSharpBackgroundImageView.setAlpha(0.85f * fade);
    }

    private void animateTabOpen(final View targetView) {
        if (targetView == null) return;
        float density = getResources().getDisplayMetrics().density;
        targetView.animate().cancel();
        targetView.setAlpha(0f);
        targetView.setTranslationX(18f * density);
        // No .withLayer() — avoids allocating an 8MB 1080p GPU FBO on every tab switch
        targetView.animate()
            .alpha(1f)
            .translationX(0f)
            .setDuration(150)
            .setInterpolator(FOCUS_INTERPOLATOR)
            .start();
    }

    private void updateTabStyles() {
        if (btnTabHome != null) {
            btnTabHome.setColorFilter(btnTabHome.isFocused() ? 0xff0e0c09 : ("home".equals(activeTab) ? 0xffe8c77b : 0xffb8afa2));
        }
        if (btnTabDiscover != null) {
            btnTabDiscover.setColorFilter(btnTabDiscover.isFocused() ? 0xff0e0c09 : ("discover".equals(activeTab) ? 0xffe8c77b : 0xffb8afa2));
        }
        if (btnTabVietnam != null) {
            btnTabVietnam.setColorFilter(btnTabVietnam.isFocused() ? 0xff0e0c09 : ("vietnam".equals(activeTab) ? 0xffe8c77b : 0xffb8afa2));
        }
        if (btnTabFavorites != null) {
            btnTabFavorites.setColorFilter(btnTabFavorites.isFocused() ? 0xff0e0c09 : ("favorites".equals(activeTab) ? 0xffe8c77b : 0xffb8afa2));
        }
        if (btnTabHistory != null) {
            btnTabHistory.setColorFilter(btnTabHistory.isFocused() ? 0xff0e0c09 : ("history".equals(activeTab) ? 0xffe8c77b : 0xffb8afa2));
        }
        if (btnTabAccount != null) {
            updateAccountAvatar();
        }
        if (btnTabSearch != null) {
            btnTabSearch.setColorFilter(btnTabSearch.isFocused() ? 0xff0e0c09 : ("search".equals(activeTab) ? 0xffe8c77b : 0xffb8afa2));
        }
    }

    private void updateAccountAvatar() {
        if (btnTabAccount == null) return;
        try {
            float density = getResources().getDisplayMetrics().density;
            if (FirebaseSyncManager.isUserLoggedIn()) {
                int p = (int) (2 * density);
                btnTabAccount.setPadding(p, p, p, p);
                btnTabAccount.clearColorFilter();
                btnTabAccount.setScaleType(ImageView.ScaleType.CENTER_CROP);
                btnTabAccount.setImageResource(R.drawable.ic_sidebar_mascot);
            } else {
                int p = (int) (11 * density);
                btnTabAccount.setPadding(p, p, p, p);
                btnTabAccount.setScaleType(ImageView.ScaleType.FIT_CENTER);
                btnTabAccount.setImageResource(R.drawable.ic_nav_account);
                btnTabAccount.setColorFilter(btnTabAccount.isFocused() ? 0xff0e0c09 : 0xffb8afa2);
            }
        } catch (Throwable ignored) {}
    }

    private String currentBackdropUrl = "";
    private final android.os.Handler backdropHandler = new android.os.Handler(android.os.Looper.getMainLooper());
    private Runnable pendingBackdropRunnable = null;
    private boolean isLowRamDevice = false;

    // Auto-play mini YouTube trailer morphing from focused movie poster after 5 seconds
    private static final long POSTER_TRAILER_DWELL_MS = 5000L;
    private final android.os.Handler trailerPreviewHandler = new android.os.Handler(android.os.Looper.getMainLooper());
    private Runnable pendingTrailerRunnable = null;
    private View activeMiniTrailerOverlay = null;
    private android.webkit.WebView activeMiniTrailerWebView = null;
    private View activeMiniTrailerCard = null;
    private final java.util.Map<String, String> trailerIdCache = new java.util.concurrent.ConcurrentHashMap<>();

    private static class TrailerCardMeta {
        final String slug;
        final String name;
        final String source;
        final int tmdbId;
        final boolean isTv;
        final String directTrailerUrl;

        TrailerCardMeta(String slug, String name, String source, int tmdbId, boolean isTv, String directTrailerUrl) {
            this.slug = slug != null ? slug : "";
            this.name = name != null ? name : "";
            this.source = source != null ? source : "kkphim";
            this.tmdbId = tmdbId;
            this.isTv = isTv;
            this.directTrailerUrl = directTrailerUrl != null ? directTrailerUrl : "";
        }
    }

    // Lazy-loading helpers to avoid loading off-screen posters all at once
    private static final int INITIAL_EAGER_ROW_POSTERS = 5;
    private static final int INITIAL_EAGER_GRID_POSTERS = 12;

    private void bindLazyPoster(ImageView poster, String url, boolean eager) {
        if (poster == null) return;
        if (url == null || url.trim().isEmpty()) {
            poster.setTag(R.id.moviePoster, null);
            poster.setImageBitmap(null);
            return;
        }
        if (eager) {
            poster.setTag(R.id.moviePoster, null);
            NetworkUtils.loadImage(url, poster);
        } else {
            poster.setImageBitmap(null);
            poster.setTag(R.id.moviePoster, url);
        }
    }

    private void triggerPosterLoadIfPending(View card) {
        if (card == null) return;
        ImageView poster = card.findViewById(R.id.moviePoster);
        if (poster != null) {
            Object pendingUrl = poster.getTag(R.id.moviePoster);
            if (pendingUrl instanceof String) {
                String url = (String) pendingUrl;
                poster.setTag(R.id.moviePoster, null);
                NetworkUtils.loadImage(url, poster);
            }
        }
    }

    private void loadVisiblePostersInRow(View scrollView, LinearLayout container) {
        if (scrollView == null || container == null || scrollView.getVisibility() != View.VISIBLE) return;
        int scrollX = scrollView.getScrollX();
        int viewWidth = scrollView.getWidth();
        if (viewWidth <= 0) viewWidth = getResources().getDisplayMetrics().widthPixels;
        int prefetchMargin = (int) (280 * getResources().getDisplayMetrics().density);
        int leftBound = scrollX - prefetchMargin;
        int rightBound = scrollX + viewWidth + prefetchMargin;

        int count = container.getChildCount();
        for (int i = 0; i < count; i++) {
            View child = container.getChildAt(i);
            if (child == null) continue;
            if (child.getRight() >= leftBound && child.getLeft() <= rightBound) {
                triggerPosterLoadIfPending(child);
            }
        }
    }

    private void loadVisiblePostersInGrid(ScrollView scrollView, LinearLayout container) {
        if (scrollView == null || container == null || scrollView.getVisibility() != View.VISIBLE) return;
        int scrollY = scrollView.getScrollY();
        int viewHeight = scrollView.getHeight();
        if (viewHeight <= 0) viewHeight = getResources().getDisplayMetrics().heightPixels;
        int prefetchMargin = (int) (320 * getResources().getDisplayMetrics().density);
        int topBound = scrollY - prefetchMargin;
        int bottomBound = scrollY + viewHeight + prefetchMargin;

        int rowCount = container.getChildCount();
        for (int i = 0; i < rowCount; i++) {
            View row = container.getChildAt(i);
            if (!(row instanceof ViewGroup)) continue;
            int rowTop = row.getTop() + container.getTop();
            int rowBottom = row.getBottom() + container.getTop();
            if (rowBottom >= topBound && rowTop <= bottomBound) {
                ViewGroup rowGroup = (ViewGroup) row;
                for (int j = 0; j < rowGroup.getChildCount(); j++) {
                    triggerPosterLoadIfPending(rowGroup.getChildAt(j));
                }
            }
        }
    }

    private void setupLazyScrollListeners() {
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.M) return;

        attachRowScrollListener(row1ScrollView, row1Container);
        attachRowScrollListener(row2ScrollView, row2Container);
        attachRowScrollListener(row3ScrollView, row3Container);
        attachRowScrollListener(row4ScrollView, row4Container);
        attachRowScrollListener(row5ScrollView, row5Container);

        attachRowScrollListener(findViewById(R.id.discoverRow1ScrollView), discoverRow1Container);
        attachRowScrollListener(findViewById(R.id.discoverRow2ScrollView), discoverRow2Container);
        attachRowScrollListener(findViewById(R.id.discoverRow3ScrollView), discoverRow3Container);
        attachRowScrollListener(findViewById(R.id.discoverRow4ScrollView), discoverRow4Container);

        attachGridScrollListener(favoritesLayout, favoritesListContainer);
        attachGridScrollListener(historyLayout, historyListContainer);
        attachGridScrollListener(searchLayout, searchResultRowsContainer);
        attachGridScrollListener(seeAllLayout, seeAllResultContainer);
    }

    private void attachRowScrollListener(final View scrollView, final LinearLayout container) {
        if (scrollView == null || container == null) return;
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M) {
            scrollView.setOnScrollChangeListener(new View.OnScrollChangeListener() {
                @Override
                public void onScrollChange(View v, int scrollX, int scrollY, int oldScrollX, int oldScrollY) {
                    loadVisiblePostersInRow(scrollView, container);
                }
            });
        }
    }

    private void attachGridScrollListener(final ScrollView scrollView, final LinearLayout container) {
        if (scrollView == null || container == null) return;
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M) {
            scrollView.setOnScrollChangeListener(new View.OnScrollChangeListener() {
                @Override
                public void onScrollChange(View v, int scrollX, int scrollY, int oldScrollX, int oldScrollY) {
                    loadVisiblePostersInGrid(scrollView, container);
                }
            });
        }
    }

    private void preloadAdjacentCards(View focusedCard) {
        if (focusedCard == null || !(focusedCard.getParent() instanceof ViewGroup)) return;
        ViewGroup parent = (ViewGroup) focusedCard.getParent();
        int idx = parent.indexOfChild(focusedCard);
        if (idx < 0) return;
        for (int k = Math.max(0, idx - 2); k <= Math.min(parent.getChildCount() - 1, idx + 4); k++) {
            triggerPosterLoadIfPending(parent.getChildAt(k));
        }
    }

    private void updateDynamicBackdrop(final String imageUrl, final String movieTitle, final String movieDesc) {
        if (isLowRamDevice || imageUrl == null || imageUrl.isEmpty() || imageUrl.equals(currentBackdropUrl)) {
            return;
        }

        if (pendingBackdropRunnable != null) {
            backdropHandler.removeCallbacks(pendingBackdropRunnable);
        }

        pendingBackdropRunnable = new Runnable() {
            @Override
            public void run() {
                if (isFinishing() || isDestroyed()) return;
                currentBackdropUrl = imageUrl;
                NetworkUtils.loadBlurredBackdrop(imageUrl, 16, new NetworkUtils.ImageCallback() {
                    @Override
                    public void onBitmapLoaded(final Bitmap blurred) {
                        if (isFinishing() || isDestroyed()) return;
                        if (blurred != null && !blurred.isRecycled() && appBackgroundImageView != null) {
                            appBackgroundImageView.animate().cancel();
                            appBackgroundImageView.setImageBitmap(blurred);
                            appBackgroundImageView.setVisibility(View.VISIBLE);
                            appBackgroundImageView.setAlpha(0.65f);
                        }
                    }
                });
            }
        };
        backdropHandler.postDelayed(pendingBackdropRunnable, 350);
    }

    private void setupFocusScale(final View view) {
        setupFocusScale(view, null, null, null);
    }

    private void setupFocusScale(final View view, final String backdropUrl, final String movieName, final String movieDesc) {
        // Cache child lookups once at bind time so onFocusChange does zero tree walks
        final TextView cachedTitleTv = view.findViewById(R.id.movieTitle);
        final View cachedSheen = view.findViewById(R.id.posterFocusSheen);
        view.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override
            public void onFocusChange(final View v, boolean hasFocus) {
                cancelPendingTrailerPreview();
                if (activeMiniTrailerOverlay != null && (!hasFocus || v != activeMiniTrailerCard)) {
                    dismissMiniTrailerOverlay(true);
                }
                applyScale(v, cachedSheen, hasFocus);
                if (cachedTitleTv != null) {
                    if (pendingMarqueeRunnable != null) {
                        marqueeHandler.removeCallbacks(pendingMarqueeRunnable);
                        pendingMarqueeRunnable = null;
                    }
                    if (!hasFocus) {
                        cachedTitleTv.setSelected(false);
                    } else {
                        pendingMarqueeRunnable = new Runnable() {
                            @Override
                            public void run() {
                                if (v.isFocused()) {
                                    cachedTitleTv.setSelected(true);
                                }
                            }
                        };
                        marqueeHandler.postDelayed(pendingMarqueeRunnable, 420);
                    }
                }

                if (v instanceof TextView) {
                    TextView tv = (TextView) v;
                    if (v == btnTabHome || v == btnTabDiscover || v == btnTabFavorites || v == btnTabHistory || v == btnTabAccount) {
                        updateTabStyles();
                    } else if (v == btnNavSourceKKPhim || v == btnNavSourceOPhim || v == btnNavSourceVSMOV || v == btnNavSourceNguonC) {
                        updateNavSourceUI();
                    } else if (v == btnHeroPlay || v == btnRetryHome) {
                        tv.setTextColor(0xff0e0c09);
                    } else if (v == btnClearHistory) {
                        tv.setTextColor(hasFocus ? 0xff0e0c09 : 0xfff87171);
                    } else {
                        tv.setTextColor(hasFocus ? 0xff0e0c09 : (tv.isSelected() ? 0xffe8c77b : 0xffd2cabd));
                    }
                }
                if (hasFocus) {
                    if (!isSidebarView(v) && activeTab != null) {
                        lastFocusedContentByTab.put(activeTab, new java.lang.ref.WeakReference<>(v));
                    }
                    // Infinite scroll trigger + offscreen row texture recycling for 2GB RAM TVs
                    if (seeAllLayout != null && seeAllLayout.getVisibility() == View.VISIBLE
                            && seeAllResultContainer != null) {
                        android.view.ViewParent rowParent = v.getParent();
                        if (rowParent instanceof View && rowParent.getParent() == seeAllResultContainer) {
                            int rowIdx = seeAllResultContainer.indexOfChild((View) rowParent);
                            recycleOffscreenSeeAllRows(rowIdx);
                            int maxRows = isLowRamDevice ? 36 : 60;
                            if (!isLoadingMoreSeeAll && currentSeeAllPage < totalSeeAllPages
                                    && seeAllResultContainer.getChildCount() < maxRows
                                    && rowIdx >= seeAllResultContainer.getChildCount() - 2) {
                                currentSeeAllPage++;
                                loadSeeAllData(true);
                            }
                        }
                    }
                    scheduleDeferredPreload(v);
                    if (!isLowRamDevice && backdropUrl != null && !backdropUrl.isEmpty()) {
                        updateDynamicBackdrop(backdropUrl, movieName, movieDesc);
                    }
                    smoothScrollFocusedViewIntoPlace(v);
                    Object trailerTag = v.getTag(R.id.movieTitle);
                    if (trailerTag instanceof TrailerCardMeta) {
                        scheduleTrailerAutoPlay(v, (TrailerCardMeta) trailerTag);
                    }
                }
            }
        });
    }

    private void cancelPendingTrailerPreview() {
        if (pendingTrailerRunnable != null) {
            trailerPreviewHandler.removeCallbacks(pendingTrailerRunnable);
            pendingTrailerRunnable = null;
        }
    }

    private void scheduleTrailerAutoPlay(final View focusedCard, final TrailerCardMeta meta) {
        cancelPendingTrailerPreview();
        if (focusedCard == null || meta == null) return;
        if (!getSharedPreferences("AnimeNekoPrefs", MODE_PRIVATE).getBoolean("auto_play_trailer", true)) return;
        pendingTrailerRunnable = new Runnable() {
            @Override
            public void run() {
                if (isFinishing() || isDestroyed() || !hasWindowFocus() || !focusedCard.isFocused()) return;
                if (activeMiniTrailerOverlay != null) return;

                final String cacheKey = (meta.tmdbId > 0 ? ("tmdb:" + (meta.isTv ? "tv:" : "mv:") + meta.tmdbId) : (meta.source + ":" + meta.slug));
                String cached = trailerIdCache.get(cacheKey);
                if (cached != null) {
                    if (!cached.isEmpty()) {
                        showMiniTrailerFromPoster(focusedCard, meta, cached);
                    }
                    return;
                }

                new Thread(new Runnable() {
                    @Override
                    public void run() {
                        android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND);
                        final String ytId = resolveTrailerIdBlocking(meta);
                        trailerIdCache.put(cacheKey, ytId != null ? ytId : "");
                        if (ytId != null && !ytId.isEmpty()) {
                            runOnUiThread(new Runnable() {
                                @Override
                                public void run() {
                                    if (!isFinishing() && !isDestroyed() && hasWindowFocus()
                                            && focusedCard.isFocused()
                                            && activeMiniTrailerOverlay == null) {
                                        showMiniTrailerFromPoster(focusedCard, meta, ytId);
                                    }
                                }
                            });
                        }
                    }
                }).start();
            }
        };
        trailerPreviewHandler.postDelayed(pendingTrailerRunnable, POSTER_TRAILER_DWELL_MS);
    }

    private String extractYouTubeId(String raw) {
        if (raw == null) return "";
        String url = raw.trim();
        if (url.isEmpty()) return "";
        if (url.matches("^[A-Za-z0-9_-]{11}$")) return url;
        java.util.regex.Matcher m = java.util.regex.Pattern
                .compile("(?:youtube\\.com/(?:watch\\?.*v=|embed/|shorts/|v/)|youtu\\.be/)([A-Za-z0-9_-]{11})")
                .matcher(url);
        return m.find() ? m.group(1) : "";
    }

    private String resolveTrailerIdBlocking(TrailerCardMeta meta) {
        try {
            String direct = extractYouTubeId(meta.directTrailerUrl);
            if (!direct.isEmpty()) return direct;

            if (meta.tmdbId > 0) {
                String type = meta.isTv ? "tv" : "movie";
                String url = "https://api.themoviedb.org/3/" + type + "/" + meta.tmdbId
                        + "/videos?api_key=" + TMDbUtils.API_KEY + "&include_video_language=vi,en,null";
                String resp = NetworkUtils.fetchString(url);
                if (resp != null && !resp.isEmpty()) {
                    JSONObject root = new JSONObject(resp);
                    JSONArray results = root.optJSONArray("results");
                    if (results != null) {
                        String officialTrailer = "", anyTrailer = "", anyTeaser = "", anyYt = "";
                        for (int i = 0; i < results.length(); i++) {
                            JSONObject v = results.optJSONObject(i);
                            if (v == null || !"YouTube".equalsIgnoreCase(v.optString("site", ""))) continue;
                            String key = v.optString("key", "").trim();
                            if (key.isEmpty()) continue;
                            String t = v.optString("type", "");
                            boolean off = v.optBoolean("official", false);
                            if ("Trailer".equalsIgnoreCase(t) && off && officialTrailer.isEmpty()) officialTrailer = key;
                            else if ("Trailer".equalsIgnoreCase(t) && anyTrailer.isEmpty()) anyTrailer = key;
                            else if ("Teaser".equalsIgnoreCase(t) && anyTeaser.isEmpty()) anyTeaser = key;
                            else if (anyYt.isEmpty()) anyYt = key;
                        }
                        if (!officialTrailer.isEmpty()) return officialTrailer;
                        if (!anyTrailer.isEmpty()) return anyTrailer;
                        if (!anyTeaser.isEmpty()) return anyTeaser;
                        if (!anyYt.isEmpty()) return anyYt;
                    }
                }
                return "";
            }

            if (meta.slug.isEmpty()) return "";
            String detailUrl;
            if ("vsmov".equalsIgnoreCase(meta.source)) {
                detailUrl = "https://nguon.vsphim.com/phim/" + meta.slug;
            } else if ("ophim".equalsIgnoreCase(meta.source)) {
                detailUrl = "https://ophim1.com/phim/" + meta.slug;
            } else if ("nguonc".equalsIgnoreCase(meta.source)) {
                detailUrl = "https://phim.nguonc.com/api/film/" + meta.slug;
            } else {
                detailUrl = "https://phimapi.com/phim/" + meta.slug;
            }
            String resp = NetworkUtils.fetchString(detailUrl);
            if (resp == null || resp.isEmpty()) return "";
            JSONObject root = new JSONObject(resp);
            JSONObject movie = root.optJSONObject("movie");
            if (movie == null) movie = root.optJSONObject("data");
            if (movie != null && movie.has("item")) movie = movie.optJSONObject("item");
            if (movie == null) return "";
            return extractYouTubeId(movie.optString("trailer_url", ""));
        } catch (Throwable ignored) {
            return "";
        }
    }

    private void dismissMiniTrailerOverlay(boolean animate) {
        final View overlay = activeMiniTrailerOverlay;
        final android.webkit.WebView wv = activeMiniTrailerWebView;
        activeMiniTrailerOverlay = null;
        activeMiniTrailerWebView = null;
        activeMiniTrailerCard = null;
        if (overlay == null) return;

        final Runnable cleanup = new Runnable() {
            @Override
            public void run() {
                try {
                    if (rootMainLayout != null) {
                        rootMainLayout.removeView(overlay);
                    }
                } catch (Throwable ignored) {}
                try {
                    if (wv != null) {
                        wv.onPause();
                        wv.loadUrl("about:blank");
                        wv.destroy();
                    }
                } catch (Throwable ignored) {}
            }
        };

        if (animate) {
            overlay.animate().cancel();
            overlay.animate()
                    .alpha(0f)
                    .scaleX(0.92f)
                    .scaleY(0.92f)
                    .setDuration(160)
                    .withEndAction(cleanup)
                    .start();
        } else {
            cleanup.run();
        }
    }

    private void showMiniTrailerFromPoster(final View sourceCard, final TrailerCardMeta meta, final String ytId) {
        if (isFinishing() || isDestroyed() || rootMainLayout == null || sourceCard == null || ytId == null || ytId.isEmpty()) return;
        dismissMiniTrailerOverlay(false);

        final float d = getResources().getDisplayMetrics().density;
        View anchor = sourceCard.findViewById(R.id.moviePoster);
        if (anchor == null) anchor = sourceCard;

        int[] anchorLoc = new int[2];
        int[] rootLoc = new int[2];
        anchor.getLocationInWindow(anchorLoc);
        rootMainLayout.getLocationInWindow(rootLoc);

        final int startX = anchorLoc[0] - rootLoc[0];
        final int startY = anchorLoc[1] - rootLoc[1];
        final int startW = Math.max(anchor.getWidth(), (int) (120 * d));
        final int startH = Math.max(anchor.getHeight(), (int) (170 * d));

        final int rootW = rootMainLayout.getWidth();
        final int rootH = rootMainLayout.getHeight();
        final int targetW = Math.min((int) (360 * d), (int) (rootW * 0.44f));
        final int targetH = (int) Math.round(targetW * 9.0 / 16.0);

        int margin = (int) (20 * d);
        int leftSafe = (int) (88 * d); // keep clear of left sidebar
        int centerX = startX + startW / 2;
        int centerY = startY + startH / 2;
        final int targetX = Math.max(leftSafe, Math.min(rootW - targetW - margin, centerX - targetW / 2));
        final int targetY = Math.max(margin, Math.min(rootH - targetH - margin, centerY - targetH / 2));

        final android.widget.FrameLayout cardFrame = new android.widget.FrameLayout(this);
        cardFrame.setFocusable(false);
        cardFrame.setFocusableInTouchMode(false);
        cardFrame.setClickable(false);
        cardFrame.setElevation(24 * d);

        GradientDrawable frameBg = new GradientDrawable();
        frameBg.setColor(0xff000000);
        frameBg.setCornerRadius(12 * d);
        cardFrame.setBackground(frameBg);
        cardFrame.setClipToOutline(true);

        final android.webkit.WebView webView = new android.webkit.WebView(this);
        webView.setBackgroundColor(0xff000000);
        webView.setFocusable(false);
        webView.setFocusableInTouchMode(false);
        webView.setClickable(false);
        webView.setAlpha(0f);
        webView.setLayoutParams(new android.widget.FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));

        // Clean movie image cover shown while YouTube buffers, hiding YouTube's title/share/logo chrome completely
        final ImageView coverImg = new ImageView(this);
        coverImg.setScaleType(ImageView.ScaleType.CENTER_CROP);
        coverImg.setBackgroundColor(0xff090b10);
        coverImg.setLayoutParams(new android.widget.FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        if (anchor instanceof ImageView && ((ImageView) anchor).getDrawable() != null) {
            coverImg.setImageDrawable(((ImageView) anchor).getDrawable());
        }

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
                        if (activeMiniTrailerOverlay == cardFrame) {
                            webView.animate().alpha(1f).setDuration(300).start();
                            coverImg.animate().alpha(0f).setDuration(320).withEndAction(new Runnable() {
                                @Override
                                public void run() {
                                    coverImg.setVisibility(View.GONE);
                                }
                            }).start();
                        }
                    }
                });
            }
        }, "TrailerBridge");

        // Official YT IFrame API with mute=1 for instant playback, unmuted once PLAYING,
        // 155% overscan crop + reveal only after PLAYING so YouTube title/share/More videos/logo NEVER appear
        String appOrigin = "https://" + getPackageName();
        String safeYtId = ytId.replaceAll("[^A-Za-z0-9_-]", "");
        String html = "<!DOCTYPE html><html><head><meta name='viewport' content='width=device-width,initial-scale=1.0'>"
                + "<style>html,body{margin:0;padding:0;width:100%;height:100%;background:#000;overflow:hidden;}"
                + "#wrap{position:fixed;inset:0;overflow:hidden;background:#000;}"
                + "#player,iframe{position:absolute;top:50%;left:50%;width:155%;height:155%;transform:translate(-50%,-50%);border:0;pointer-events:none;}</style></head>"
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
                + "          try{e.target.unMute();e.target.setVolume(85);}catch(err){}"
                + "          setTimeout(function(){try{TrailerBridge.onPlaying();}catch(err){}},450);"
                + "        }"
                + "      }"
                + "    }"
                + "  });"
                + "}"
                + "</script></body></html>";
        webView.loadDataWithBaseURL(appOrigin, html, "text/html", "UTF-8", null);
        cardFrame.addView(webView);
        cardFrame.addView(coverImg);

        // Start at exact poster bounds, then smoothly morph to 16:9 mini trailer
        final RelativeLayout.LayoutParams lp = new RelativeLayout.LayoutParams(startW, startH);
        lp.leftMargin = startX;
        lp.topMargin = startY;
        cardFrame.setAlpha(0f);
        rootMainLayout.addView(cardFrame, lp);

        activeMiniTrailerOverlay = cardFrame;
        activeMiniTrailerWebView = webView;
        activeMiniTrailerCard = sourceCard;

        android.animation.ValueAnimator morph = android.animation.ValueAnimator.ofFloat(0f, 1f);
        morph.setDuration(320);
        morph.setInterpolator(FOCUS_INTERPOLATOR);
        morph.addUpdateListener(new android.animation.ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(android.animation.ValueAnimator anim) {
                if (activeMiniTrailerOverlay != cardFrame) {
                    anim.cancel();
                    return;
                }
                float f = (float) anim.getAnimatedValue();
                lp.width = (int) (startW + (targetW - startW) * f);
                lp.height = (int) (startH + (targetH - startH) * f);
                lp.leftMargin = (int) (startX + (targetX - startX) * f);
                lp.topMargin = (int) (startY + (targetY - startY) * f);
                cardFrame.setAlpha(Math.min(1f, f * 1.4f));
                cardFrame.setLayoutParams(lp);
            }
        });
        morph.start();
    }

    private static final android.view.animation.Interpolator FOCUS_INTERPOLATOR =
            new android.view.animation.PathInterpolator(0.16f, 1.0f, 0.3f, 1.0f);
    private static final android.view.animation.Interpolator SCROLL_INTERPOLATOR =
            new android.view.animation.PathInterpolator(0.2f, 0.0f, 0.0f, 1.0f);
    private android.animation.ObjectAnimator activeVerticalScrollAnim = null;
    private android.animation.ObjectAnimator activeHorizontalScrollAnim = null;
    private final android.os.Handler marqueeHandler = new android.os.Handler(android.os.Looper.getMainLooper());
    private Runnable pendingMarqueeRunnable = null;
    private Runnable pendingPreloadRunnable = null;

    private void scheduleDeferredPreload(final View focusedView) {
        if (pendingPreloadRunnable != null) {
            marqueeHandler.removeCallbacks(pendingPreloadRunnable);
        }
        // Defer bitmap decoding/texture uploads until rapid DPAD scrolling pauses for 140ms
        pendingPreloadRunnable = new Runnable() {
            @Override
            public void run() {
                if (!isFinishing() && !isDestroyed()) {
                    preloadAdjacentCards(focusedView);
                }
            }
        };
        marqueeHandler.postDelayed(pendingPreloadRunnable, isLowRamDevice ? 150 : 90);
    }

    private void smoothScrollFocusedViewIntoPlace(final View v) {
        if (v == null) return;
        try {
            final float density = getResources().getDisplayMetrics().density;

            // 1. Smooth horizontal glide inside parent SmoothHorizontalScrollView
            android.view.ViewParent parent = v.getParent();
            android.widget.HorizontalScrollView parentHScroll = null;
            while (parent != null) {
                if (parent instanceof android.widget.HorizontalScrollView) {
                    parentHScroll = (android.widget.HorizontalScrollView) parent;
                    break;
                }
                parent = parent.getParent();
            }
            if (parentHScroll != null && parentHScroll.getChildCount() > 0) {
                android.graphics.Rect hRect = new android.graphics.Rect(0, 0, v.getWidth(), v.getHeight());
                parentHScroll.offsetDescendantRectToMyCoords(v, hRect);
                int currentX = parentHScroll.getScrollX();
                int viewportW = parentHScroll.getWidth();
                int leadMargin = (int) (36 * density);
                int maxScrollX = Math.max(0, parentHScroll.getChildAt(0).getWidth() - viewportW);
                int targetX = Math.max(0, Math.min(hRect.left - leadMargin, maxScrollX));
                if (parentHScroll instanceof SmoothHorizontalScrollView) {
                    ((SmoothHorizontalScrollView) parentHScroll).smoothScrollToTargetX(targetX);
                } else if (Math.abs(targetX - currentX) > (int) (8 * density)) {
                    if (activeHorizontalScrollAnim != null) {
                        activeHorizontalScrollAnim.cancel();
                    }
                    activeHorizontalScrollAnim = android.animation.ObjectAnimator.ofInt(
                            parentHScroll, "scrollX", currentX, targetX
                    );
                    activeHorizontalScrollAnim.setDuration(165);
                    activeHorizontalScrollAnim.setInterpolator(SCROLL_INTERPOLATOR);
                    activeHorizontalScrollAnim.start();
                }
            }

            // 2. Smooth vertical glide inside active SmoothScrollView
            ScrollView activeScrollView = null;
            if (homeScrollView != null && homeScrollView.getVisibility() == View.VISIBLE) {
                activeScrollView = homeScrollView;
            } else if (discoverLayout != null && discoverLayout.getVisibility() == View.VISIBLE) {
                activeScrollView = discoverLayout;
            } else if (searchLayout != null && searchLayout.getVisibility() == View.VISIBLE) {
                activeScrollView = searchLayout;
            } else if (favoritesLayout != null && favoritesLayout.getVisibility() == View.VISIBLE) {
                activeScrollView = favoritesLayout;
            } else if (historyLayout != null && historyLayout.getVisibility() == View.VISIBLE) {
                activeScrollView = historyLayout;
            } else if (seeAllLayout != null && seeAllLayout.getVisibility() == View.VISIBLE) {
                activeScrollView = seeAllLayout;
            }

            if (activeScrollView != null && activeScrollView.getChildCount() > 0) {
                int currentY = activeScrollView.getScrollY();
                int targetY;
                if (activeScrollView == homeScrollView && (v == btnHeroPlay || v == btnNavSourceKKPhim
                        || v == btnNavSourceOPhim || v == btnNavSourceVSMOV || v == btnNavSourceNguonC)) {
                    targetY = 0;
                } else {
                    android.graphics.Rect vRect = new android.graphics.Rect(0, 0, v.getWidth(), v.getHeight());
                    activeScrollView.offsetDescendantRectToMyCoords(v, vRect);
                    int offset = (int) (96 * density);
                    int maxScrollY = Math.max(0, activeScrollView.getChildAt(0).getHeight() - activeScrollView.getHeight());
                    targetY = Math.max(0, Math.min(vRect.top - offset, maxScrollY));
                }
                if (Math.abs(targetY - currentY) > (int) (12 * density) || (targetY == 0 && currentY > 0)) {
                    if (activeScrollView instanceof SmoothScrollView) {
                        ((SmoothScrollView) activeScrollView).smoothScrollToTargetY(targetY);
                    } else {
                        if (activeVerticalScrollAnim != null) {
                            activeVerticalScrollAnim.cancel();
                        }
                        activeVerticalScrollAnim = android.animation.ObjectAnimator.ofInt(
                                activeScrollView, "scrollY", currentY, targetY
                        );
                        activeVerticalScrollAnim.setDuration(180);
                        activeVerticalScrollAnim.setInterpolator(SCROLL_INTERPOLATOR);
                        activeVerticalScrollAnim.start();
                    }
                }
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private void applyScale(final View v, boolean hasFocus) {
        applyScale(v, v != null ? v.findViewById(R.id.posterFocusSheen) : null, hasFocus);
    }

    private void applyScale(final View v, final View sheen, boolean hasFocus) {
        if (v == null) return;
        v.animate().cancel();
        boolean isPosterCard = (sheen != null);
        float targetScale = hasFocus ? (isPosterCard ? 1.07f : 1.04f) : 1.0f;
        long duration = hasFocus ? 160L : 130L;

        // Pure GPU scale transform: NO .withLayer() (FBO thrash) and NO translationZ (2-pass shadows on Mali-T860)
        v.animate()
            .scaleX(targetScale)
            .scaleY(targetScale)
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
                sheen.animate()
                    .alpha(1f)
                    .setDuration(duration)
                    .setInterpolator(FOCUS_INTERPOLATOR)
                    .withEndAction(null)
                    .start();
            } else if (sheen.getVisibility() == View.VISIBLE) {
                sheen.animate()
                    .alpha(0f)
                    .setDuration(duration)
                    .setInterpolator(FOCUS_INTERPOLATOR)
                    .withEndAction(new Runnable() {
                        @Override
                        public void run() {
                            if (!v.isFocused()) {
                                sheen.setVisibility(View.GONE);
                            }
                        }
                    })
                    .start();
            }
        }
    }

    private ArrayList<JSONObject> jsonArrayToArrayList(JSONArray jsonArray) {
        ArrayList<JSONObject> list = new ArrayList<>();
        if (jsonArray != null) {
            for (int i = 0; i < jsonArray.length(); i++) {
                try {
                    list.add(jsonArray.getJSONObject(i));
                } catch (Exception e) {
                    e.printStackTrace();
                }
            }
        }
        return list;
    }

    public static boolean isTorrentMovie(JSONObject item) {
        if (item == null) return false;
        String source = item.optString("source", "").trim().toLowerCase();
        String slug = item.optString("slug", "").trim().toLowerCase();
        String thumb = item.optString("thumb_url", "").trim().toLowerCase();
        String poster = item.optString("poster_url", "").trim().toLowerCase();
        String imdbId = item.optString("imdb_id", item.optString("imdbId", "")).trim();

        if ("tmdb".equals(source)
                || "torrent".equals(source)
                || "torrentio".equals(source)
                || "stremio".equals(source)
                || "real-debrid".equals(source)
                || "rd".equals(source)) {
            return true;
        }
        if (item.optBoolean("is_torrent", false)
                || item.optBoolean("isTorrent", false)
                || item.has("tmdb_id")
                || item.has("tmdbId")
                || !imdbId.isEmpty()) {
            return true;
        }
        if (slug.startsWith("tmdb-")
                || slug.startsWith("tmdb_")
                || slug.matches("^tt\\d+$")
                || slug.matches("^\\d+$")
                || slug.matches("^(movie|tv)-\\d+$")) {
            return true;
        }
        if (thumb.contains("image.tmdb.org")
                || thumb.contains("themoviedb.org")
                || poster.contains("image.tmdb.org")
                || poster.contains("themoviedb.org")) {
            return true;
        }
        JSONObject watchedEp = item.optJSONObject("watchedEpisode");
        if (watchedEp != null) {
            String epSlug = watchedEp.optString("slug", "").toLowerCase();
            if (epSlug.contains("real-debrid")
                    || epSlug.contains("torrentio")
                    || epSlug.contains("magnet:")
                    || epSlug.contains("rdeb.io")
                    || epSlug.contains("stremio")) {
                return true;
            }
        }
        return false;
    }

    private String resolveEffectiveSource(JSONObject item) {
        if (item == null) return "";
        String src = item.optString("source", "").trim().toLowerCase();
        String thumb = item.optString("thumb_url", "").toLowerCase();
        String poster = item.optString("poster_url", "").toLowerCase();
        if ("ophim".equals(src) || thumb.contains("ophim") || poster.contains("ophim")) {
            return "ophim";
        }
        if (thumb.contains("vsphim") || thumb.contains("vsmov") || poster.contains("vsphim") || poster.contains("vsmov")) {
            return "vsmov";
        }
        if (thumb.contains("nguonc") || poster.contains("nguonc")) {
            return "nguonc";
        }
        if (src.isEmpty()) {
            if (thumb.contains("phimapi") || poster.contains("phimapi") || thumb.contains("phimimg") || poster.contains("phimimg")) {
                return "kkphim";
            }
        }
        return src;
    }

    private boolean belongsToCurrentSource(JSONObject item) {
        if (item == null || isTorrentMovie(item)) return false;
        String src = resolveEffectiveSource(item);
        if (src.isEmpty() || "ophim".equals(src) || "nguonc".equals(src)) {
            return false;
        }
        return homeSource != null && homeSource.equalsIgnoreCase(src);
    }

    private void loadFavorites() {
        SharedPreferences prefs = getSharedPreferences("AnimeNekoPrefs", MODE_PRIVATE);
        String favStr = prefs.getString("watchlist", "[]");
        try {
            JSONArray favArray = new JSONArray(favStr);
            ArrayList<JSONObject> list = new ArrayList<>();
            for (int i = 0; i < favArray.length(); i++) {
                JSONObject item = favArray.getJSONObject(i);
                if (belongsToCurrentSource(item)) {
                    list.add(item);
                }
            }
            populateSearchGrid(list, favoritesListContainer);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private void loadHistory() {
        SharedPreferences prefs = getSharedPreferences("AnimeNekoPrefs", MODE_PRIVATE);
        String histStr = prefs.getString("history", "[]");
        try {
            JSONArray histArray = new JSONArray(histStr);
            ArrayList<JSONObject> list = new ArrayList<>();
            java.util.HashSet<String> seenSlugs = new java.util.HashSet<>();
            for (int i = 0; i < histArray.length(); i++) {
                JSONObject item = histArray.getJSONObject(i);
                if (belongsToCurrentSource(item)) {
                    String s = item.optString("slug", "").trim().toLowerCase();
                    if (s.isEmpty() || seenSlugs.add(s)) {
                        list.add(item);
                    }
                }
            }
            populateSearchGrid(list, historyListContainer);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private void showHistoryItemOptionsDialog(final JSONObject item, final String name, final String slug, final boolean isTorrent, final String itemSource, final String thumbUrl) {
        String[] options = new String[] {
            "Xem tiếp",
            "Xóa khỏi lịch sử",
            "Chi tiết phim"
        };
        android.app.AlertDialog.Builder builder = new android.app.AlertDialog.Builder(MainActivity.this, android.R.style.Theme_DeviceDefault_Dialog_Alert);
        builder.setTitle(name != null && !name.isEmpty() ? name : "Tùy chọn");
        builder.setItems(options, new android.content.DialogInterface.OnClickListener() {
            @Override
            public void onClick(android.content.DialogInterface dialog, int which) {
                if (which == 0 || which == 2) {
                    Intent intent = new Intent(MainActivity.this, DetailActivity.class);
                    intent.putExtra("slug", slug);
                    intent.putExtra("source", isTorrent ? "tmdb" : itemSource);
                    if (isTorrent) {
                        intent.putExtra("is_torrent", true);
                        intent.putExtra("movie_name", name);
                        intent.putExtra("poster_url", thumbUrl);
                    }
                    startActivity(intent);
                    overridePendingTransition(R.anim.fade_in, R.anim.fade_out);
                } else if (which == 1) {
                    removeSingleHistoryItem(slug);
                }
            }
        });
        builder.show();
    }

    private void removeSingleHistoryItem(String slugToRemove) {
        if (slugToRemove == null || slugToRemove.isEmpty()) return;
        try {
            SharedPreferences prefs = getSharedPreferences("AnimeNekoPrefs", MODE_PRIVATE);
            String histStr = prefs.getString("history", "[]");
            JSONArray histArray = new JSONArray(histStr);
            JSONArray newArray = new JSONArray();
            for (int i = 0; i < histArray.length(); i++) {
                JSONObject item = histArray.getJSONObject(i);
                if (!slugToRemove.equals(item.optString("slug"))) {
                    newArray.put(item);
                }
            }
            prefs.edit().putString("history", newArray.toString()).apply();
            FirebaseSyncManager.removeWatchHistoryItem(MainActivity.this, slugToRemove);
            Toast.makeText(MainActivity.this, "Đã xóa khỏi lịch sử xem", Toast.LENGTH_SHORT).show();
            // Refresh history screen, continue row, and hero banner
            loadHistory();
            loadHistoryRow();
            updateDashboard();
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private void applyAppFont(TextView view, boolean isBold) {
        if (view == null) return;
        if (appFont != null) {
            view.setTypeface(appFont, isBold ? android.graphics.Typeface.BOLD : android.graphics.Typeface.NORMAL);
        } else {
            view.setTypeface(null, isBold ? android.graphics.Typeface.BOLD : android.graphics.Typeface.NORMAL);
        }
    }

    private void updateDashboard() {
        // 1. Dynamic Greeting
        java.util.Calendar calendar = java.util.Calendar.getInstance();
        int hour = calendar.get(java.util.Calendar.HOUR_OF_DAY);
        String greeting = "Chào buổi tối!";
        if (hour >= 5 && hour < 12) {
            greeting = "Chào buổi sáng!";
        } else if (hour >= 12 && hour < 18) {
            greeting = "Chào buổi chiều!";
        }

        // 2. Load statistics and last watched from Prefs based on active appMode
        SharedPreferences prefs = getSharedPreferences("AnimeNekoPrefs", MODE_PRIVATE);
        String histStr = prefs.getString("history", "[]");
        
        try {
            JSONArray histArray = new JSONArray(histStr);
            ArrayList<JSONObject> modeHist = new ArrayList<>();
            for (int i = 0; i < histArray.length(); i++) {
                JSONObject item = histArray.getJSONObject(i);
                if (belongsToCurrentSource(item)) {
                    modeHist.add(item);
                }
            }
            
            if (modeHist.size() > 0) {
                // There is watch history for current mode, configure "XEM TIẾP"
                final JSONObject lastWatched = modeHist.get(0);
                final String lastSlug = lastWatched.getString("slug");
                String lastName = lastWatched.getString("name");
                String lastThumb = lastWatched.optString("thumb_url", "");
                if (lastThumb.isEmpty()) {
                    lastThumb = lastWatched.optString("poster_url", "");
                }
                final boolean isTorrent = isTorrentMovie(lastWatched);
                final String itemSource = lastWatched.optString("source", isTorrent ? "tmdb" : homeSource);
                final String finalThumb = lastThumb;
                final String finalName = lastName;

                JSONObject watchedEp = lastWatched.optJSONObject("watchedEpisode");
                String epName = watchedEp != null ? watchedEp.optString("name", "") : lastWatched.optString("current_episode", "");
                int savedEp = lastWatched.optInt("episode", 0);
                int savedSeason = lastWatched.optInt("season", 0);

                if (heroBadge != null) {
                    heroBadge.setText("ĐANG XEM DỞ");
                    heroBadge.setVisibility(View.VISIBLE);
                }

                heroTitle.setText(lastName);
                
                StringBuilder descBuilder = new StringBuilder();
                if (!epName.isEmpty() && !isSingleMovieEpisode(lastWatched, epName)) {
                    descBuilder.append(cleanEpisodeBadgeText(epName));
                } else if (savedEp > 1) {
                    descBuilder.append("Tập ").append(savedEp);
                    if (savedSeason > 1) {
                        descBuilder.append(" (Mùa ").append(savedSeason).append(")");
                    }
                } else {
                    descBuilder.append("Đang xem dở");
                }
                descBuilder.append("  •  ").append(isTorrent ? "Torrent Cinema 4K UHD" : "Vietsub FHD");
                heroDesc.setText(descBuilder.toString());

                btnHeroPlay.setText("Xem tiếp ngay");
                btnHeroPlay.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        Intent intent = new Intent(MainActivity.this, DetailActivity.class);
                        intent.putExtra("slug", lastSlug);
                        intent.putExtra("source", itemSource);
                        if (isTorrent) {
                            intent.putExtra("is_torrent", true);
                            intent.putExtra("movie_name", finalName);
                            intent.putExtra("poster_url", finalThumb);
                        }
                        startActivity(intent);
                        overridePendingTransition(R.anim.fade_in, R.anim.fade_out);
                    }
                });

                if (!lastThumb.isEmpty()) {
                    // Load sharp top-right spotlight masked smoothly into the surrounding blurred backdrop
                    if (appSharpBackgroundImageView != null) {
                        appSharpBackgroundImageView.setVisibility(View.VISIBLE);
                        NetworkUtils.loadFeatheredHeroSpotlight(lastThumb, appSharpBackgroundImageView);
                        updateHeroSharpBackdropFade();
                    }
                    NetworkUtils.loadBlurredBackdrop(lastThumb, 18, new NetworkUtils.ImageCallback() {
                        @Override
                        public void onBitmapLoaded(final Bitmap blurred) {
                            if (isFinishing() || isDestroyed()) return;
                            if (blurred != null && !blurred.isRecycled() && appBackgroundImageView != null) {
                                appBackgroundImageView.setImageBitmap(blurred);
                                appBackgroundImageView.setVisibility(View.VISIBLE);
                                appBackgroundImageView.setAlpha(0.68f);
                            }
                        }
                    });
                }
            } else {
                // No history for current mode, show default intro
                if (heroBadge != null) {
                    heroBadge.setVisibility(View.GONE);
                }
                if ("torrent".equals(appMode)) {
                    heroTitle.setText("Torrent Cinema 4K");
                    heroDesc.setText("Kho phim chiếu rạp, TV Series quốc tế chất lượng cao từ TMDb & Stremio Real-Debrid.");
                    btnHeroPlay.setText("Khám phá ngay");
                } else {
                    heroTitle.setText(greeting);
                    heroDesc.setText("Chào mừng bạn trở lại với LyangMovie. Hôm nay bạn muốn xem phim gì nào?");
                    btnHeroPlay.setText("Khám phá ngay");
                }
                btnHeroPlay.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        if (row1Container != null && row1Container.getChildCount() > 0) {
                            row1Container.getChildAt(0).requestFocus();
                        }
                    }
                });
                if (imgHeroPoster != null) {
                    imgHeroPoster.setVisibility(View.GONE);
                }
            }
        } catch (Exception e) {
            e.printStackTrace();
            if (heroBadge != null) {
                heroBadge.setVisibility(View.GONE);
            }
            btnHeroPlay.setText("Khám phá ngay");
            btnHeroPlay.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (row1Container != null && row1Container.getChildCount() > 0) {
                        row1Container.getChildAt(0).requestFocus();
                    }
                }
            });
            if (imgHeroPoster != null) {
                imgHeroPoster.setVisibility(View.GONE);
            }
        }
    }

    private void showModeSelectionDialog(final boolean isStartup) {
        if (isFinishing() || isDestroyed()) return;
        try {
            View dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_mode_selection, null);
            final android.app.AlertDialog dialog = new android.app.AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                    .setView(dialogView)
                    .setCancelable(!isStartup)
                    .create();

            if (dialog.getWindow() != null) {
                dialog.getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT));
            }

            View cardVietsub = dialogView.findViewById(R.id.cardModeVietsub);
            View cardTorrent = dialogView.findViewById(R.id.cardModeTorrent);
            final android.widget.CheckBox chkRemember = dialogView.findViewById(R.id.chkRememberMode);

            setupFocusScale(cardVietsub);
            setupFocusScale(cardTorrent);
            setupFocusScale(chkRemember);

            cardVietsub.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    appMode = "vietsub";
                    SharedPreferences prefs = getSharedPreferences("AnimeNekoPrefs", MODE_PRIVATE);
                    prefs.edit()
                        .putString("app_mode", "vietsub")
                        .putBoolean("remember_app_mode", chkRemember != null && chkRemember.isChecked())
                        .apply();
                    try { dialog.dismiss(); } catch (Exception ignored) {}
                    updateModeUI();
                    if (prefs.contains("api_source")) {
                        homeSource = prefs.getString("api_source", "kkphim");
                        updateNavSourceUI();
                        loadHomeData();
                    } else {
                        showSourceSelectionDialog();
                    }
                }
            });

            cardTorrent.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    appMode = "torrent";
                    SharedPreferences prefs = getSharedPreferences("AnimeNekoPrefs", MODE_PRIVATE);
                    prefs.edit()
                        .putString("app_mode", "torrent")
                        .putBoolean("remember_app_mode", chkRemember != null && chkRemember.isChecked())
                        .apply();
                    try { dialog.dismiss(); } catch (Exception ignored) {}
                    updateModeUI();
                    loadHomeData();
                }
            });

            if (!isFinishing() && !isDestroyed()) {
                dialog.show();
                if (cardVietsub != null) {
                    cardVietsub.requestFocus();
                }
            }
        } catch (Throwable t) {
            t.printStackTrace();
        }
    }

    private void updateModeUI() {
        appMode = "vietsub";
        if (btnSwitchAppMode != null) {
            btnSwitchAppMode.setVisibility(View.GONE);
        }
        if (sourceContainerLayout != null) {
            if ("torrent".equals(appMode)) {
                sourceContainerLayout.setVisibility(View.GONE);
            } else {
                sourceContainerLayout.setVisibility(View.VISIBLE);
                if (txtSourceLabel != null) txtSourceLabel.setText("Nguồn phim:");
                if (btnNavSourceKKPhim != null) btnNavSourceKKPhim.setVisibility(View.VISIBLE);
                if (btnNavSourceOPhim != null) btnNavSourceOPhim.setVisibility(View.GONE);
                if (btnNavSourceVSMOV != null) btnNavSourceVSMOV.setVisibility(View.VISIBLE);
                if (btnNavSourceNguonC != null) btnNavSourceNguonC.setVisibility(View.GONE);
            }
        }
        if (btnTabDiscover != null) {
            btnTabDiscover.setVisibility("torrent".equals(appMode) ? View.GONE : View.VISIBLE);
        }
        updateDashboard();
        loadHistoryRow();
    }

    private void showSourceSelectionDialog() {
        if (isFinishing() || isDestroyed()) return;
        final String[] sources = {"KKPhim (Phong phú)", "VSMOV (Nguồn 4K/Bilingual)"};
        final String[] sourceKeys = {"kkphim", "vsmov"};
        
        android.app.AlertDialog.Builder builder = new android.app.AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert);
        builder.setTitle("CHỌN NGUỒN PHIM CHÍNH")
               .setCancelable(false)
               .setItems(sources, new android.content.DialogInterface.OnClickListener() {
                   @Override
                   public void onClick(android.content.DialogInterface dialog, int which) {
                       homeSource = sourceKeys[which];
                       
                       // Lưu nguồn phim được chọn
                       SharedPreferences prefs = getSharedPreferences("AnimeNekoPrefs", MODE_PRIVATE);
                       prefs.edit().putString("api_source", homeSource).apply();
                       isDiscoverDataLoaded = false;
                       updateNavSourceUI();
                       loadHomeData();
                   }
               });
        builder.create().show();
    }

    private void switchHomeSource(String source) {
        if (homeSource.equals(source)) return;
        homeSource = source;
        SharedPreferences prefs = getSharedPreferences("AnimeNekoPrefs", MODE_PRIVATE);
        prefs.edit().putString("api_source", homeSource).apply();
        isDiscoverDataLoaded = false;
        updateNavSourceUI();
        updateDashboard();
        loadHomeData();
    }

    private void updateNavSourceUI() {
        if (btnNavSourceKKPhim != null) {
            boolean sel = "kkphim".equals(homeSource);
            btnNavSourceKKPhim.setSelected(sel);
            btnNavSourceKKPhim.setTextColor(btnNavSourceKKPhim.isFocused() ? 0xff111318 : (sel ? 0xffffffff : 0xffcbd5e1));
        }
        if (btnNavSourceOPhim != null) {
            btnNavSourceOPhim.setVisibility(View.GONE);
        }
        if (btnNavSourceVSMOV != null) {
            boolean sel = "vsmov".equals(homeSource);
            btnNavSourceVSMOV.setSelected(sel);
            btnNavSourceVSMOV.setTextColor(btnNavSourceVSMOV.isFocused() ? 0xff111318 : (sel ? 0xffffffff : 0xffcbd5e1));
        }
        if (btnNavSourceNguonC != null) {
            boolean sel = "nguonc".equals(homeSource);
            btnNavSourceNguonC.setSelected(sel);
            btnNavSourceNguonC.setTextColor(btnNavSourceNguonC.isFocused() ? 0xff111318 : (sel ? 0xffffffff : 0xffcbd5e1));
        }
    }

    private void loadHistoryRow() {
        row2Container.removeAllViews();
        SharedPreferences prefs = getSharedPreferences("AnimeNekoPrefs", MODE_PRIVATE);
        String histStr = prefs.getString("history", "[]");
        try {
            final JSONArray histArray = new JSONArray(histStr);
            ArrayList<JSONObject> customItems = new ArrayList<>();
            java.util.HashSet<String> seenSlugs = new java.util.HashSet<>();
            for (int i = 0; i < histArray.length(); i++) {
                JSONObject item = histArray.getJSONObject(i);
                if (belongsToCurrentSource(item)) {
                    String s = item.optString("slug", "").trim().toLowerCase();
                    if (s.isEmpty() || seenSlugs.add(s)) {
                        customItems.add(item);
                    }
                }
            }

            if (customItems.isEmpty()) {
                row2Title.setVisibility(View.GONE);
                row2ScrollView.setVisibility(View.GONE);
                
                if (!isFirstLaunchFocusRequested) {
                    isFirstLaunchFocusRequested = true;
                    if (!"torrent".equals(appMode)) {
                        btnNavSourceKKPhim.post(new Runnable() {
                            @Override
                            public void run() {
                                Button targetSourceBtn = "ophim".equals(homeSource) ? btnNavSourceOPhim : btnNavSourceKKPhim;
                                if (targetSourceBtn != null) {
                                    targetSourceBtn.requestFocus();
                                }
                            }
                        });
                    }
                }
            } else {
                row2Title.setVisibility(View.VISIBLE);
                row2ScrollView.setVisibility(View.VISIBLE);
                row2Title.setText("Xem Tiếp");
                
                int limit = Math.min(customItems.size(), 10);
                ArrayList<JSONObject> displayed = new ArrayList<>();
                for (int i = 0; i < limit; i++) {
                    displayed.add(customItems.get(i));
                }
                populateRowWithCustomItems(displayed, row2Container);

                // Set dynamic blurred background from the first item
                JSONObject firstItem = displayed.get(0);
                String rawThumb = firstItem.optString("thumb_url", "");
                if (rawThumb.isEmpty()) {
                    rawThumb = firstItem.optString("poster_url", "");
                }
                boolean isTorrentItem = isTorrentMovie(firstItem);
                final String itemSource = firstItem.optString("source", isTorrentItem ? "tmdb" : homeSource);
                String cdnImage = firstItem.optString("cdnImage", "");
                if (cdnImage.isEmpty()) {
                    cdnImage = "kkphim".equals(itemSource) ? "https://phimimg.com" : "https://img.ophim.live";
                }
                if (cdnImage.endsWith("/")) {
                    cdnImage = cdnImage.substring(0, cdnImage.length() - 1);
                }
                if (!rawThumb.isEmpty() && !rawThumb.startsWith("http")) {
                    if (rawThumb.startsWith("/")) {
                        rawThumb = cdnImage + rawThumb;
                    } else if (rawThumb.startsWith("upload")) {
                        rawThumb = cdnImage + "/" + rawThumb;
                    } else {
                        rawThumb = cdnImage + "/uploads/movies/" + rawThumb;
                    }
                }
                final String bgUrl = rawThumb;
                if (!bgUrl.isEmpty()) {
                    NetworkUtils.loadBlurredBackdrop(bgUrl, 20, new NetworkUtils.ImageCallback() {
                        @Override
                        public void onBitmapLoaded(final Bitmap blurred) {
                            if (isFinishing() || isDestroyed()) return;
                            if (blurred != null && !blurred.isRecycled() && appBackgroundImageView != null) {
                                appBackgroundImageView.setImageBitmap(blurred);
                                appBackgroundImageView.setVisibility(View.VISIBLE);
                                appBackgroundImageView.setAlpha(0.65f);
                            }
                        }
                    });
                }
            }
        } catch (Exception e) {
            e.printStackTrace();
            row2Title.setVisibility(View.GONE);
            row2ScrollView.setVisibility(View.GONE);
        }
    }

    private void loadHomeData() {
        NetworkUtils.clearPendingImageLoads();
        if (homeErrorLayout != null) {
            homeErrorLayout.setVisibility(View.GONE);
        }
        progressBar.setVisibility(View.VISIBLE);
        row1Container.removeAllViews();
        row2Container.removeAllViews();
        row3Container.removeAllViews();
        row4Container.removeAllViews();
        row5Container.removeAllViews();

        loadHistoryRow();

        row3Title.setVisibility(View.GONE);
        row3ScrollView.setVisibility(View.GONE);
        row4Title.setVisibility(View.GONE);
        row4ScrollView.setVisibility(View.GONE);
        row5Title.setVisibility(View.GONE);
        row5ScrollView.setVisibility(View.GONE);

        final int sessionId = ++currentHomeLoadSessionId;
        final int[] completedRequests = {0};
        final int totalRequests = 4;

        final Runnable checkFinish = new Runnable() {
            @Override
            public void run() {
                completedRequests[0]++;
                if (completedRequests[0] >= totalRequests) {
                    if (sessionId == currentHomeLoadSessionId) {
                        progressBar.setVisibility(View.GONE);
                        boolean hasItems = (row1Container != null && row1Container.getChildCount() > 0)
                                        || (row3Container != null && row3Container.getChildCount() > 0)
                                        || (row4Container != null && row4Container.getChildCount() > 0)
                                        || (row5Container != null && row5Container.getChildCount() > 0);
                        if (!hasItems) {
                            if (homeErrorLayout != null) {
                                homeErrorLayout.setVisibility(View.VISIBLE);
                                if (btnRetryHome != null) {
                                    btnRetryHome.requestFocus();
                                }
                            }
                        } else {
                            if (homeErrorLayout != null) {
                                homeErrorLayout.setVisibility(View.GONE);
                            }
                        }
                    }
                }
            }
        };

        if ("torrent".equals(appMode)) {
            row1Title.setVisibility(View.VISIBLE);
            row1Title.setText("PHIM THỊNH HÀNH (TRENDING)");
            row1Title.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_trending_fire, 0, 0, 0);
            row3Title.setVisibility(View.VISIBLE);
            row3ScrollView.setVisibility(View.VISIBLE);
            row3Title.setText("PHIM CHIẾU RẠP MỚI NHẤT");
            row3Title.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_movie_sm, 0, 0, 0);
            row4Title.setVisibility(View.VISIBLE);
            row4ScrollView.setVisibility(View.VISIBLE);
            row4Title.setText("TOP PHIM ĐIỂM CAO (IMDb)");
            row4Title.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_star_top, 0, 0, 0);
            row5Title.setVisibility(View.VISIBLE);
            row5ScrollView.setVisibility(View.VISIBLE);
            row5Title.setText("PHIM BỘ & TV SERIES HOT");
            row5Title.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_tv_series, 0, 0, 0);

            TMDbUtils.fetchTrending(new TMDbUtils.TMDbCallback() {
                @Override
                public void onSuccess(ArrayList<JSONObject> items) {
                    if (sessionId == currentHomeLoadSessionId) {
                        populateRowWithCustomItems(items, row1Container);
                        checkFinish.run();
                    }
                }
                @Override
                public void onError(Exception e) {
                    checkFinish.run();
                }
            });

            TMDbUtils.fetchNowPlaying(new TMDbUtils.TMDbCallback() {
                @Override
                public void onSuccess(ArrayList<JSONObject> items) {
                    if (sessionId == currentHomeLoadSessionId) {
                        populateRowWithCustomItems(items, row3Container);
                        checkFinish.run();
                    }
                }
                @Override
                public void onError(Exception e) {
                    checkFinish.run();
                }
            });

            TMDbUtils.fetchTopRated(new TMDbUtils.TMDbCallback() {
                @Override
                public void onSuccess(ArrayList<JSONObject> items) {
                    if (sessionId == currentHomeLoadSessionId) {
                        populateRowWithCustomItems(items, row4Container);
                        checkFinish.run();
                    }
                }
                @Override
                public void onError(Exception e) {
                    checkFinish.run();
                }
            });

            TMDbUtils.fetchPopularTV(new TMDbUtils.TMDbCallback() {
                @Override
                public void onSuccess(ArrayList<JSONObject> items) {
                    if (sessionId == currentHomeLoadSessionId) {
                        populateRowWithCustomItems(items, row5Container);
                        checkFinish.run();
                    }
                }
                @Override
                public void onError(Exception e) {
                    checkFinish.run();
                }
            });
            return;
        }

        // Restore Vietsub editorial section titles (clean typography, no leading icons)
        row1Title.setText("Phim Mới Cập Nhật");
        row1Title.setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, 0, 0);
        row3Title.setText("Bảng Xếp Hạng Phim Bộ");
        row3Title.setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, 0, 0);
        row5Title.setText("Bảng Xếp Hạng Phim Lẻ");
        row5Title.setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, 0, 0);
        row4Title.setText("Bảng Xếp Hạng Anime");
        row4Title.setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, 0, 0);

        String urlRow1, urlRow3, urlRow4, urlRow5;
        
        if ("nguonc".equals(homeSource)) {
            urlRow1 = "https://phim.nguonc.com/api/films/phim-moi-cap-nhat?page=1";
            urlRow3 = "https://phim.nguonc.com/api/films/danh-sach/phim-bo?page=1";
            urlRow5 = "https://phim.nguonc.com/api/films/danh-sach/phim-le?page=1";
            urlRow4 = "https://phim.nguonc.com/api/films/danh-sach/tv-shows?page=1";
        } else if ("vsmov".equals(homeSource)) {
            urlRow1 = "https://vsmov.com/api/danh-sach/phim-moi-cap-nhat?page=1";
            urlRow3 = "https://vsmov.com/api/danh-sach/phim-bo?page=1";
            urlRow5 = "https://vsmov.com/api/danh-sach/phim-le?page=1";
            urlRow4 = "https://vsmov.com/api/the-loai/hoat-hinh?page=1";
        } else if ("kkphim".equals(homeSource)) {
            urlRow1 = "https://phimapi.com/danh-sach/phim-moi-cap-nhat?page=1";
            urlRow3 = "https://phimapi.com/v1/api/danh-sach/phim-bo?page=1&limit=20";
            urlRow5 = "https://phimapi.com/v1/api/danh-sach/phim-le?page=1&limit=20";
            urlRow4 = "https://phimapi.com/v1/api/danh-sach/hoat-hinh?page=1&limit=20";
        } else {
            urlRow1 = "https://ophim1.com/danh-sach/phim-moi-cap-nhat?page=1";
            urlRow3 = "https://ophim1.com/v1/api/danh-sach/phim-bo?page=1";
            urlRow5 = "https://ophim1.com/v1/api/danh-sach/phim-le?page=1";
            urlRow4 = "https://ophim1.com/v1/api/danh-sach/hoat-hinh?page=1";
        }

        // Row 1: Phim mới cập nhật
        NetworkUtils.fetchJson(urlRow1, new NetworkUtils.Callback<String>() {
            @Override
            public void onSuccess(String result) {
                if (isFinishing() || isDestroyed()) return;
                if (sessionId == currentHomeLoadSessionId) {
                    populateRow(result, row1Container, homeSource);
                }
                checkFinish.run();
            }
            @Override
            public void onFailure(Exception e) {
                if (isFinishing() || isDestroyed()) return;
                if (sessionId == currentHomeLoadSessionId) {
                    Toast.makeText(MainActivity.this, "Lỗi tải phim mới", Toast.LENGTH_SHORT).show();
                }
                checkFinish.run();
            }
        });

        // Row 3: Phim bộ
        NetworkUtils.fetchJson(urlRow3, new NetworkUtils.Callback<String>() {
            @Override
            public void onSuccess(String result) {
                if (isFinishing() || isDestroyed()) return;
                if (sessionId == currentHomeLoadSessionId) {
                    populateRankingRow(result, row3Container, homeSource);
                    row3Title.setVisibility(View.VISIBLE);
                    row3ScrollView.setVisibility(View.VISIBLE);
                }
                checkFinish.run();
            }
            @Override
            public void onFailure(Exception e) {
                if (isFinishing() || isDestroyed()) return;
                checkFinish.run();
            }
        });

        // Row 5: Phim lẻ
        NetworkUtils.fetchJson(urlRow5, new NetworkUtils.Callback<String>() {
            @Override
            public void onSuccess(String result) {
                if (isFinishing() || isDestroyed()) return;
                if (sessionId == currentHomeLoadSessionId) {
                    populateRankingRow(result, row5Container, homeSource);
                    row5Title.setVisibility(View.VISIBLE);
                    row5ScrollView.setVisibility(View.VISIBLE);
                }
                checkFinish.run();
            }
            @Override
            public void onFailure(Exception e) {
                if (isFinishing() || isDestroyed()) return;
                checkFinish.run();
            }
        });

        // Row 4: Anime
        NetworkUtils.fetchJson(urlRow4, new NetworkUtils.Callback<String>() {
            @Override
            public void onSuccess(String result) {
                if (isFinishing() || isDestroyed()) return;
                if (sessionId == currentHomeLoadSessionId) {
                    populateRankingRow(result, row4Container, homeSource);
                    row4Title.setVisibility(View.VISIBLE);
                    row4ScrollView.setVisibility(View.VISIBLE);
                }
                checkFinish.run();
            }
            @Override
            public void onFailure(Exception e) {
                if (isFinishing() || isDestroyed()) return;
                checkFinish.run();
            }
        });
    }

    private void populateRankingRow(String jsonResult, LinearLayout container, final String source) {
        try {
            JSONObject root = new JSONObject(jsonResult);
            JSONObject data = root.optJSONObject("data");
            JSONArray items;
            String cdnImage = "";
            
            if (data != null) {
                items = data.getJSONArray("items");
                cdnImage = data.optString("APP_DOMAIN_CDN_IMAGE", "");
            } else {
                items = root.getJSONArray("items");
                cdnImage = root.optString("APP_DOMAIN_CDN_IMAGE", "");
            }
            
            if (cdnImage.isEmpty()) {
                if ("kkphim".equals(source)) {
                    cdnImage = "https://phimimg.com";
                } else if ("vsmov".equals(source)) {
                    cdnImage = "https://nguon.vsphim.com/storage/images";
                } else {
                    cdnImage = "https://img.ophim.live";
                }
            }
            if (cdnImage.endsWith("/")) {
                cdnImage = cdnImage.substring(0, cdnImage.length() - 1);
            }
            
            LayoutInflater inflater = LayoutInflater.from(this);
            int limit = Math.min(items.length(), 20);
            for (int i = 0; i < limit; i++) {
                JSONObject item = items.getJSONObject(i);
                final String name = item.getString("name");
                final String slug = item.getString("slug");
                
                String rawThumb;
                if ("ophim".equals(source) || "vsmov".equals(source)) {
                    rawThumb = item.optString("thumb_url", "");
                    if (rawThumb.isEmpty()) {
                        rawThumb = item.optString("poster_url", "");
                    }
                } else {
                    rawThumb = item.optString("poster_url", "");
                    if (rawThumb.isEmpty()) {
                        rawThumb = item.optString("thumb_url", "");
                    }
                }
                if (!rawThumb.startsWith("http")) {
                    if (rawThumb.startsWith("/")) {
                        rawThumb = cdnImage + rawThumb;
                    } else if (rawThumb.startsWith("upload")) {
                        rawThumb = cdnImage + "/" + rawThumb;
                    } else {
                        rawThumb = cdnImage + "/uploads/movies/" + rawThumb;
                    }
                }
                final String thumbUrl = rawThumb;
                
                View card = inflater.inflate(R.layout.item_ranking, container, false);
                TextView txtRank = card.findViewById(R.id.rankingNumber);
                TextView txtTitle = card.findViewById(R.id.movieTitle);
                ImageView poster = card.findViewById(R.id.moviePoster);
                
                String rankStr = String.valueOf(i + 1);
                txtRank.setText(rankStr);
                if (rankStr.length() > 1) {
                    txtRank.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 72f);
                } else {
                    txtRank.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 106f);
                }
                if (txtRank instanceof OutlineTextView) {
                    if (i < 3) {
                        // Top 1-3: Gleaming Champagne Gold
                        ((OutlineTextView) txtRank).setLuxuryStyle(0xfff3d997, 0x44d4a853, 4.5f);
                    } else {
                        // Top 4-20: Burnished Antique Gold
                        ((OutlineTextView) txtRank).setLuxuryStyle(0xffd4a853, 0x1ed4a853, 3.8f);
                    }
                }
                txtTitle.setText(name);
                bindLazyPoster(poster, thumbUrl, i < INITIAL_EAGER_ROW_POSTERS);
                
                card.setFocusable(true);
                card.setClickable(true);
                card.setTag(R.id.movieTitle, new TrailerCardMeta(slug, name, source, 0, false, item.optString("trailer_url", "")));
                setupFocusScale(card, thumbUrl, name, "");
                
                card.setId(View.generateViewId());
                if (i == 0) {
                    card.setNextFocusLeftId(R.id.btnTabHome);
                }
                if (i == limit - 1) {
                    card.setNextFocusRightId(card.getId());
                }
                
                card.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        Intent intent = new Intent(MainActivity.this, DetailActivity.class);
                        intent.putExtra("slug", slug);
                        intent.putExtra("source", source);
                        startActivity(intent);
                        overridePendingTransition(R.anim.fade_in, R.anim.fade_out);
                    }
                });
                
                LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                        (int) (218 * getResources().getDisplayMetrics().density),
                        ViewGroup.LayoutParams.WRAP_CONTENT
                );
                params.setMargins(0, 0, (int) (16 * getResources().getDisplayMetrics().density), 0);
                card.setLayoutParams(params);
                
                container.addView(card);
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private void populateRow(String jsonResult, LinearLayout container, final String source) {
        try {
            JSONObject root = new JSONObject(jsonResult);
            JSONArray items;
            
            if (root.has("data") && root.getJSONObject("data").has("items")) {
                items = root.getJSONObject("data").getJSONArray("items");
            } else {
                items = root.getJSONArray("items");
            }
            
            LayoutInflater inflater = LayoutInflater.from(this);
            int maxRowItems = isLowRamDevice ? 12 : 20;
            int limit = Math.min(items.length(), maxRowItems);
            boolean suggestionsAdded = false;

            for (int i = 0; i < limit; i++) {
                JSONObject item = items.getJSONObject(i);
                final String name = item.getString("name");
                final String slug = item.getString("slug");
                
                String rawThumb;
                if ("ophim".equals(source) || "vsmov".equals(source)) {
                    rawThumb = item.optString("thumb_url", "");
                    if (rawThumb.isEmpty()) {
                        rawThumb = item.optString("poster_url", "");
                    }
                } else {
                    rawThumb = item.optString("poster_url", "");
                    if (rawThumb.isEmpty()) {
                        rawThumb = item.optString("thumb_url", "");
                    }
                }
                if (!rawThumb.startsWith("http")) {
                    if ("kkphim".equals(source)) {
                        rawThumb = "https://phimimg.com/uploads/movies/" + rawThumb;
                    } else if ("vsmov".equals(source)) {
                        rawThumb = "https://nguon.vsphim.com/storage/images/" + rawThumb;
                    } else if ("ophim".equals(source)) {
                        rawThumb = "https://img.ophim.live/uploads/movies/" + rawThumb;
                    }
                }
                final String thumbUrl = rawThumb;

                // Inflate native movie card
                View card = inflater.inflate(R.layout.item_movie, container, false);
                ImageView poster = card.findViewById(R.id.moviePoster);
                TextView title = card.findViewById(R.id.movieTitle);

                title.setText(name);
                if (name != null && suggestionsList != null && !suggestionsList.contains(name)) {
                    suggestionsList.add(name);
                    suggestionsAdded = true;
                }
                bindLazyPoster(poster, thumbUrl, i < INITIAL_EAGER_ROW_POSTERS);

                if (i == 0 && container == row1Container && (appBackgroundImageView == null || appBackgroundImageView.getVisibility() != View.VISIBLE)) {
                    if (!thumbUrl.isEmpty()) {
                        NetworkUtils.loadBlurredBackdrop(thumbUrl, 20, new NetworkUtils.ImageCallback() {
                            @Override
                            public void onBitmapLoaded(final Bitmap blurred) {
                                if (isFinishing() || isDestroyed()) return;
                                if (blurred != null && !blurred.isRecycled() && appBackgroundImageView != null) {
                                    appBackgroundImageView.setImageBitmap(blurred);
                                    appBackgroundImageView.setVisibility(View.VISIBLE);
                                    appBackgroundImageView.setAlpha(0.65f);
                                }
                            }
                        });
                    }
                }

                // Enable focus state highlight natively
                card.setFocusable(true);
                card.setClickable(true);
                card.setTag(R.id.movieTitle, new TrailerCardMeta(slug, name, source, 0, false, item.optString("trailer_url", "")));
                setupFocusScale(card, thumbUrl, name, "");

                card.setId(View.generateViewId());
                if (i == 0) {
                    card.setNextFocusLeftId(R.id.btnTabHome);
                }
                if (i == limit - 1) {
                    card.setNextFocusRightId(card.getId());
                }

                card.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        Intent intent = new Intent(MainActivity.this, DetailActivity.class);
                        intent.putExtra("slug", slug);
                        intent.putExtra("source", source);
                        startActivity(intent);
                        overridePendingTransition(R.anim.fade_in, R.anim.fade_out);
                    }
                });

                // Spacing between cards (closer layout)
                LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                        (int) (132 * getResources().getDisplayMetrics().density),
                        ViewGroup.LayoutParams.WRAP_CONTENT
                );
                params.setMargins(0, 0, (int) (16 * getResources().getDisplayMetrics().density), 0);
                card.setLayoutParams(params);

                container.addView(card);
            }
            if (suggestionsAdded && suggestionAdapter != null) {
                suggestionAdapter.notifyDataSetChanged();
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private String cleanEpisodeBadgeText(String raw) {
        if (raw == null || raw.trim().isEmpty()) return "";
        String s = raw.trim();
        // If already nicely formatted
        if (s.startsWith("Tập ") || s.startsWith("Mùa ") || s.equalsIgnoreCase("Full") || s.equals("4K HDR") || s.equals("1080p") || s.equals("720p")) {
            return s;
        }

        // Try regex matching SxxExx or Exx
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("(?i)S(\\d+)E(\\d+)").matcher(s);
        if (m.find()) {
            int season = Integer.parseInt(m.group(1));
            int ep = Integer.parseInt(m.group(2));
            return "Tập " + ep + " (Mùa " + season + ")";
        }
        java.util.regex.Matcher m2 = java.util.regex.Pattern.compile("(?i)E(?:p)?(?:isode)?\\.?\\s*(\\d+)").matcher(s);
        if (m2.find()) {
            return "Tập " + Integer.parseInt(m2.group(1));
        }
        java.util.regex.Matcher m3 = java.util.regex.Pattern.compile("(?i)S(?:eason)?\\.?\\s*(\\d+)").matcher(s);
        if (m3.find()) {
            return "Mùa " + Integer.parseInt(m3.group(1));
        }

        // If contains resolution keywords
        if (s.toLowerCase().contains("4k") || s.toLowerCase().contains("2160p")) {
            return "4K HDR";
        }
        if (s.toLowerCase().contains("1080p")) {
            return "1080p";
        }
        if (s.toLowerCase().contains("720p")) {
            return "720p";
        }

        String lower = s.toLowerCase();
        if (!lower.startsWith("tập") && !lower.startsWith("ep") && !lower.startsWith("tâp") && !lower.startsWith("tap")) {
            return "Tập " + s;
        }
        return s;
    }

    private boolean isSingleMovieEpisode(JSONObject item, String epName) {
        if (item != null) {
            String type = item.optString("type", "").trim().toLowerCase();
            if ("single".equals(type) || "movie".equals(type)) return true;
            String currEp = item.optString("current_episode", item.optString("episode_current", "")).trim().toLowerCase();
            if (currEp.equals("full") || currEp.startsWith("full ") || currEp.contains("full hd")) return true;
        }
        if (epName == null) return true;
        String clean = epName.trim().toLowerCase();
        return clean.isEmpty()
                || clean.equals("full")
                || clean.startsWith("full ")
                || clean.equals("hd")
                || clean.equals("fhd")
                || clean.equals("1")
                || clean.equals("01")
                || clean.equals("tập 1")
                || clean.equals("tập 01")
                || clean.equals("ep 1")
                || clean.equals("ep 01")
                || clean.equals("vietsub")
                || clean.equals("thuyết minh")
                || clean.equals("lồng tiếng");
    }

    private void populateRowWithCustomItems(ArrayList<JSONObject> customItems, LinearLayout container) {
        try {
            LayoutInflater inflater = LayoutInflater.from(this);
            for (int i = 0; i < customItems.size(); i++) {
                JSONObject item = customItems.get(i);
                final String name = item.optString("name", item.optString("origin_name", ""));
                final String slug = item.optString("slug", "");
                final String thumbUrl = item.optString("thumb_url", item.optString("poster_url", ""));
                String itemSource = resolveEffectiveSource(item);
                if (itemSource.isEmpty()) itemSource = homeSource;
                if ("nguonc".equals(itemSource)) {
                    itemSource = homeSource;
                }
                final String source = itemSource;

                // Inflate native movie card
                View card = inflater.inflate(R.layout.item_movie, container, false);
                ImageView poster = card.findViewById(R.id.moviePoster);
                TextView title = card.findViewById(R.id.movieTitle);
                TextView badge = card.findViewById(R.id.movieEpisodeBadge);

                title.setText(name);
                bindLazyPoster(poster, thumbUrl, i < INITIAL_EAGER_ROW_POSTERS);

                // Set up group badge if applicable
                final boolean isGroup = item.optBoolean("isGroup", false);
                final String partsJson = item.optString("parts_json", "");
                if (isGroup) {
                    if (badge != null) {
                        badge.setVisibility(View.VISIBLE);
                        badge.setText(item.optString("badgeText", ""));
                        badge.setBackground(null);
                        badge.setTextColor(0xffe8c77b);
                    }
                } else if (item.has("watchedEpisode")) {
                    JSONObject watchedEp = item.optJSONObject("watchedEpisode");
                    boolean isTV = item.optBoolean("is_tv", false) || item.optInt("season", 0) > 0 || (watchedEp != null && watchedEp.optInt("season", 0) > 0);
                    boolean isTorrent = isTorrentMovie(item);
                    String epName = watchedEp != null ? watchedEp.optString("name", "") : "";
                    boolean isSingleMovie = (!isTV && isTorrent) || isSingleMovieEpisode(item, epName);

                    if (isSingleMovie) {
                        if (badge != null) {
                            badge.setVisibility(View.GONE);
                        }
                    } else if (watchedEp != null && badge != null) {
                        String cleanText = cleanEpisodeBadgeText(epName);
                        if (!cleanText.isEmpty()) {
                            badge.setVisibility(View.VISIBLE);
                            badge.setText(cleanText);
                            badge.setBackground(null);
                            badge.setTextColor(0xffe8c77b);
                        } else {
                            badge.setVisibility(View.GONE);
                        }
                    } else if (badge != null) {
                        badge.setVisibility(View.GONE);
                    }
                } else {
                    if (badge != null) {
                        badge.setVisibility(View.GONE);
                    }
                }

                card.setFocusable(true);
                card.setClickable(true);
                card.setTag(R.id.movieTitle, new TrailerCardMeta(slug, name, source, item.optInt("tmdb_id", 0), item.optBoolean("is_tv", false), item.optString("trailer_url", "")));
                setupFocusScale(card, thumbUrl, name, "");
                card.setNextFocusUpId(R.id.searchEditText);

                card.setId(View.generateViewId());
                if (i == 0) {
                    card.setNextFocusLeftId(R.id.btnTabHome);
                }
                if (i == customItems.size() - 1) {
                    card.setNextFocusRightId(card.getId());
                }

                final boolean isTorrent = isTorrentMovie(item);
                card.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        if (isGroup) {
                            showPartsSelectionDialog(name, partsJson, source);
                        } else {
                            Intent intent = new Intent(MainActivity.this, DetailActivity.class);
                            intent.putExtra("slug", slug);
                            intent.putExtra("source", isTorrent ? "tmdb" : source);
                            if (isTorrent) {
                                intent.putExtra("is_torrent", true);
                                intent.putExtra("movie_name", name);
                                intent.putExtra("poster_url", thumbUrl);
                            }
                            startActivity(intent);
                            overridePendingTransition(R.anim.fade_in, R.anim.fade_out);
                        }
                    }
                });

                if (item.has("watchedEpisode") || container == row2Container) {
                    card.setLongClickable(true);
                    card.setOnLongClickListener(new View.OnLongClickListener() {
                        @Override
                        public boolean onLongClick(View v) {
                            showHistoryItemOptionsDialog(item, name, slug, isTorrent, source, thumbUrl);
                            return true;
                        }
                    });
                }

                LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                        (int) (132 * getResources().getDisplayMetrics().density),
                        ViewGroup.LayoutParams.WRAP_CONTENT
                );
                params.setMargins(0, 0, (int) (16 * getResources().getDisplayMetrics().density), 0);
                card.setLayoutParams(params);

                container.addView(card);
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private String cleanMovieName(String name) {
        if (name == null) return "";
        String cleaned = name;
        // Regex to strip endings like " Phần X", " Season X", " SSX", " Part X", " PX", " P.X", " Tập X" case-insensitive
        cleaned = cleaned.replaceAll("(?i)\\s+(phần|tập|season|part|ss|p|p\\.)\\s*\\d+.*", "");
        cleaned = cleaned.replaceAll("(?i)\\s+ss\\d+.*", "");
        cleaned = cleaned.replaceAll("(?i)\\s+p\\d+.*", "");
        cleaned = cleaned.trim();
        return cleaned;
    }

    private void showPartsSelectionDialog(String groupTitle, String partsJsonStr, final String source) {
        try {
            final JSONArray partsArray = new JSONArray(partsJsonStr);
            String[] partNames = new String[partsArray.length()];
            for (int i = 0; i < partsArray.length(); i++) {
                partNames[i] = partsArray.getJSONObject(i).getString("name");
            }

            android.app.AlertDialog.Builder builder = new android.app.AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert);
            builder.setTitle(groupTitle.toUpperCase());
            builder.setItems(partNames, new android.content.DialogInterface.OnClickListener() {
                @Override
                public void onClick(android.content.DialogInterface dialog, int which) {
                    try {
                        JSONObject selectedPart = partsArray.getJSONObject(which);
                        Intent intent = new Intent(MainActivity.this, DetailActivity.class);
                        intent.putExtra("slug", selectedPart.getString("slug"));
                        intent.putExtra("source", source);
                        startActivity(intent);
                        overridePendingTransition(R.anim.fade_in, R.anim.fade_out);
                    } catch (Exception e) {
                        e.printStackTrace();
                    }
                }
            });
            builder.show();
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private void hideKeyboard() {
        View view = getCurrentFocus();
        if (view == null) {
            view = searchEditText;
        }
        if (view != null) {
            android.view.inputmethod.InputMethodManager imm = (android.view.inputmethod.InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) {
                imm.hideSoftInputFromWindow(view.getWindowToken(), 0);
            }
            view.clearFocus();
        }
        if (btnTabSearch != null) {
            btnTabSearch.requestFocus();
        }
    }

    private void performSearch(final String keyword) {
        hideKeyboard();
        progressBar.setVisibility(View.VISIBLE);
        if (searchResultTitle != null) {
            searchResultTitle.setText("Kết quả tìm kiếm cho: \"" + keyword + "\"");
        }

        if ("torrent".equals(appMode)) {
            searchResultRowsContainer.removeAllViews();
            TMDbUtils.searchMulti(keyword, new TMDbUtils.TMDbCallback() {
                @Override
                public void onSuccess(ArrayList<JSONObject> items) {
                    progressBar.setVisibility(View.GONE);
                    if (items.isEmpty()) {
                        Toast.makeText(MainActivity.this, "Không tìm thấy kết quả Torrent", Toast.LENGTH_SHORT).show();
                    } else {
                        populateSearchGrid(items, searchResultRowsContainer);
                    }
                }
                @Override
                public void onError(Exception e) {
                    progressBar.setVisibility(View.GONE);
                    Toast.makeText(MainActivity.this, "Lỗi tìm kiếm TMDb", Toast.LENGTH_SHORT).show();
                }
            });
            return;
        }

        final int searchSessionId = ++currentSearchSessionId;
        final ArrayList<JSONObject> combinedResults = new ArrayList<>();
        
        String url;
        if ("nguonc".equals(homeSource)) {
            try {
                url = "https://phim.nguonc.com/api/films/search?keyword=" + URLEncoder.encode(keyword, "UTF-8");
            } catch (UnsupportedEncodingException e) {
                url = "https://phim.nguonc.com/api/films/search?keyword=" + keyword;
            }
        } else if ("vsmov".equals(homeSource)) {
            try {
                url = "https://vsmov.com/api/tim-kiem?keyword=" + URLEncoder.encode(keyword, "UTF-8");
            } catch (UnsupportedEncodingException e) {
                url = "https://vsmov.com/api/tim-kiem?keyword=" + keyword;
            }
        } else if ("kkphim".equals(homeSource)) {
            try {
                url = "https://phimapi.com/v1/api/tim-kiem?keyword=" + URLEncoder.encode(keyword, "UTF-8");
            } catch (UnsupportedEncodingException e) {
                url = "https://phimapi.com/v1/api/tim-kiem?keyword=" + keyword;
            }
        } else {
            try {
                url = "https://ophim1.com/v1/api/tim-kiem?keyword=" + URLEncoder.encode(keyword, "UTF-8");
            } catch (UnsupportedEncodingException e) {
                url = "https://ophim1.com/v1/api/tim-kiem?keyword=" + keyword;
            }
        }

        NetworkUtils.fetchJson(url, new NetworkUtils.Callback<String>() {
            @Override
            public void onSuccess(String result) {
                if (searchSessionId != currentSearchSessionId) return;
                progressBar.setVisibility(View.GONE);
                try {
                    JSONObject root = new JSONObject(result);
                    JSONArray items;
                    if ("nguonc".equals(homeSource) || "vsmov".equals(homeSource)) {
                        items = root.getJSONArray("items");
                    } else {
                        JSONObject data = root.getJSONObject("data");
                        items = data.getJSONArray("items");
                    }

                    java.util.LinkedHashMap<String, java.util.ArrayList<JSONObject>> groups = new java.util.LinkedHashMap<>();
                    
                    for (int i = 0; i < items.length(); i++) {
                        JSONObject item = items.getJSONObject(i);
                        String name = item.getString("name");
                        String cleanedName = cleanMovieName(name);
                        
                        if (!groups.containsKey(cleanedName)) {
                            groups.put(cleanedName, new java.util.ArrayList<JSONObject>());
                        }
                        groups.get(cleanedName).add(item);
                    }

                    for (java.util.Map.Entry<String, java.util.ArrayList<JSONObject>> entry : groups.entrySet()) {
                        String cleanedName = entry.getKey();
                        java.util.ArrayList<JSONObject> groupItems = entry.getValue();
                        
                        if (groupItems.size() == 1) {
                            JSONObject item = groupItems.get(0);
                            JSONObject customItem = new JSONObject();
                            customItem.put("name", item.getString("name"));
                            customItem.put("slug", item.getString("slug"));
                            
                            String thumb;
                            if ("ophim".equals(homeSource) || "vsmov".equals(homeSource)) {
                                thumb = item.optString("thumb_url", "");
                                if (thumb.isEmpty()) {
                                    thumb = item.optString("poster_url", "");
                                }
                            } else {
                                thumb = item.optString("poster_url", "");
                                if (thumb.isEmpty()) {
                                    thumb = item.optString("thumb_url", "");
                                }
                            }
                            if (!thumb.startsWith("http")) {
                                if ("kkphim".equals(homeSource)) {
                                    thumb = "https://phimimg.com/uploads/movies/" + thumb;
                                } else if ("vsmov".equals(homeSource)) {
                                    thumb = "https://nguon.vsphim.com/storage/images/" + thumb;
                                } else if ("ophim".equals(homeSource)) {
                                    thumb = "https://img.ophim.live/uploads/movies/" + thumb;
                                }
                            }
                            customItem.put("thumb_url", thumb);
                            customItem.put("source", homeSource);
                            customItem.put("isGroup", false);
                            combinedResults.add(customItem);
                        } else {
                            // Multiple parts: Create a Group Card
                            JSONObject firstItem = groupItems.get(0);
                            JSONObject customItem = new JSONObject();
                            customItem.put("name", cleanedName);
                            customItem.put("slug", firstItem.getString("slug")); // fallback default
                            
                            String thumb;
                            if ("ophim".equals(homeSource) || "vsmov".equals(homeSource)) {
                                thumb = firstItem.optString("thumb_url", "");
                                if (thumb.isEmpty()) {
                                    thumb = firstItem.optString("poster_url", "");
                                }
                            } else {
                                thumb = firstItem.optString("poster_url", "");
                                if (thumb.isEmpty()) {
                                    thumb = firstItem.optString("thumb_url", "");
                                }
                            }
                            if (!thumb.startsWith("http")) {
                                if ("kkphim".equals(homeSource)) {
                                    thumb = "https://phimimg.com/uploads/movies/" + thumb;
                                } else if ("vsmov".equals(homeSource)) {
                                    thumb = "https://nguon.vsphim.com/storage/images/" + thumb;
                                } else if ("ophim".equals(homeSource)) {
                                    thumb = "https://img.ophim.live/uploads/movies/" + thumb;
                                }
                            }
                            customItem.put("thumb_url", thumb);
                            customItem.put("source", homeSource);
                            customItem.put("isGroup", true);
                            customItem.put("badgeText", groupItems.size() + " phần");
                            
                            // Map group parts to JSON string
                            JSONArray partsArray = new JSONArray();
                            for (JSONObject git : groupItems) {
                                JSONObject partObj = new JSONObject();
                                partObj.put("name", git.getString("name"));
                                partObj.put("slug", git.getString("slug"));
                                partsArray.put(partObj);
                            }
                            customItem.put("parts_json", partsArray.toString());
                            combinedResults.add(customItem);
                        }
                    }

                    if (combinedResults.isEmpty()) {
                        Toast.makeText(MainActivity.this, "Không tìm thấy phim nào", Toast.LENGTH_SHORT).show();
                    } else {
                        if (searchResultRowsContainer != null) {
                            populateSearchGrid(combinedResults, searchResultRowsContainer);
                            searchResultRowsContainer.postDelayed(new Runnable() {
                                @Override
                                public void run() {
                                    if (searchResultRowsContainer.getChildCount() > 0) {
                                        ViewGroup firstRow = (ViewGroup) searchResultRowsContainer.getChildAt(0);
                                        if (firstRow != null && firstRow.getChildCount() > 0) {
                                            firstRow.getChildAt(0).requestFocus();
                                        }
                                    }
                                }
                            }, 100);
                        }
                    }
                } catch (Exception e) {
                    e.printStackTrace();
                    Toast.makeText(MainActivity.this, "Lỗi phân tích kết quả tìm kiếm", Toast.LENGTH_SHORT).show();
                }
            }

            @Override
            public void onFailure(Exception e) {
                if (searchSessionId != currentSearchSessionId) return;
                progressBar.setVisibility(View.GONE);
                Toast.makeText(MainActivity.this, "Lỗi kết nối khi tìm kiếm", Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void populateSearchGrid(ArrayList<JSONObject> items, LinearLayout container) {
        populateSearchGrid(items, container, false);
    }

    private void populateSearchGrid(ArrayList<JSONObject> items, LinearLayout container, boolean append) {
        if (!append) {
            container.removeAllViews();
        }
        int existingRowCount = container.getChildCount();
        int itemsPerRow = 6;
        int totalItems = items.size();
        for (int i = 0; i < totalItems; i += itemsPerRow) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setClipChildren(false);
            row.setClipToPadding(false);
            
            LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
            );
            rowParams.setMargins(0, 0, 0, (int) (22 * getResources().getDisplayMetrics().density));
            row.setLayoutParams(rowParams);
            
            for (int j = i; j < i + itemsPerRow && j < totalItems; j++) {
                final JSONObject item = items.get(j);
                View card = getLayoutInflater().inflate(R.layout.item_movie, row, false);
                ImageView poster = card.findViewById(R.id.moviePoster);
                TextView title = card.findViewById(R.id.movieTitle);
                TextView badge = card.findViewById(R.id.movieEpisodeBadge);
                
                final String name = item.optString("name", "");
                final String slug = item.optString("slug", "");
                final boolean isGroup = item.optBoolean("isGroup", false);
                final String partsJson = item.optString("parts_json", "");
                String resolvedSrc = resolveEffectiveSource(item);
                final String itemSource = resolvedSrc.isEmpty() ? homeSource : resolvedSrc;
                String rawThumb;
                if ("ophim".equals(itemSource)) {
                    rawThumb = item.optString("thumb_url", "");
                    if (rawThumb.isEmpty()) {
                        rawThumb = item.optString("poster_url", "");
                    }
                } else {
                    rawThumb = item.optString("poster_url", "");
                    if (rawThumb.isEmpty()) {
                        rawThumb = item.optString("thumb_url", "");
                    }
                }
                
                if (!rawThumb.isEmpty() && !rawThumb.startsWith("http")) {
                    String cdnImage = item.optString("cdnImage", "");
                    if (cdnImage.isEmpty()) {
                        cdnImage = "kkphim".equals(itemSource) ? "https://phimimg.com" : "https://img.ophim.live";
                    }
                    if (cdnImage.endsWith("/")) {
                        cdnImage = cdnImage.substring(0, cdnImage.length() - 1);
                    }
                    
                    if (rawThumb.startsWith("/")) {
                        rawThumb = cdnImage + rawThumb;
                    } else if (rawThumb.startsWith("upload")) {
                        rawThumb = cdnImage + "/" + rawThumb;
                    } else {
                        rawThumb = cdnImage + "/uploads/movies/" + rawThumb;
                    }
                }
                final String thumbUrl = rawThumb;
                
                title.setText(name);
                final View finalCard = card;
                card.post(new Runnable() {
                    @Override
                    public void run() {
                        int width = finalCard.getWidth();
                        if (width > 0) {
                            View posterContainer = (View) finalCard.findViewById(R.id.moviePoster).getParent();
                            if (posterContainer != null) {
                                ViewGroup.LayoutParams lp = posterContainer.getLayoutParams();
                                int targetHeight = (int) (width * 1.4f);
                                if (lp.height != targetHeight) {
                                    lp.height = targetHeight;
                                    posterContainer.setLayoutParams(lp);
                                }
                            }
                        }
                    }
                });
                poster.setTag(R.id.movieTitle, thumbUrl);
                bindLazyPoster(poster, thumbUrl, j < INITIAL_EAGER_GRID_POSTERS || append);
                
                if (isGroup) {
                    badge.setVisibility(View.VISIBLE);
                    badge.setText(item.optString("badgeText", ""));
                    badge.setBackground(null);
                    badge.setTextColor(0xffe8c77b);
                } else if (item.has("watchedEpisode")) {
                    JSONObject watchedEp = item.optJSONObject("watchedEpisode");
                    boolean isTV = item.optBoolean("is_tv", false) || item.optInt("season", 0) > 0 || (watchedEp != null && watchedEp.optInt("season", 0) > 0);
                    boolean isTorrent = isTorrentMovie(item);
                    String epName = watchedEp != null ? watchedEp.optString("name", "") : "";
                    boolean isSingleMovie = (!isTV && isTorrent) || isSingleMovieEpisode(item, epName);

                    if (isSingleMovie) {
                        badge.setVisibility(View.GONE);
                    } else if (watchedEp != null) {
                        String cleanText = cleanEpisodeBadgeText(epName);
                        if (!cleanText.isEmpty()) {
                            badge.setVisibility(View.VISIBLE);
                            badge.setText(cleanText);
                            badge.setBackground(null);
                            badge.setTextColor(0xffe8c77b);
                        } else {
                            badge.setVisibility(View.GONE);
                        }
                    } else {
                        badge.setVisibility(View.GONE);
                    }
                } else {
                    badge.setVisibility(View.GONE);
                }
                
                card.setFocusable(true);
                card.setClickable(true);
                card.setTag(R.id.movieTitle, new TrailerCardMeta(slug, name, itemSource, item.optInt("tmdb_id", 0), item.optBoolean("is_tv", false), item.optString("trailer_url", "")));
                setupFocusScale(card);

                card.setId(View.generateViewId());
                if (j == i) {
                    int sidebarTarget = R.id.btnTabHome;
                    if (container.getId() == R.id.searchResultRowsContainer) {
                        sidebarTarget = R.id.btnTabSearch;
                    } else if (container.getId() == R.id.seeAllResultContainer) {
                        sidebarTarget = isSeeAllVietnamMode ? R.id.btnTabVietnam : R.id.btnTabDiscover;
                    } else if (container.getId() == R.id.favoritesListContainer) {
                        sidebarTarget = R.id.btnTabFavorites;
                    } else if (container.getId() == R.id.historyListContainer) {
                        sidebarTarget = R.id.btnTabHistory;
                    }
                    card.setNextFocusLeftId(sidebarTarget);
                }
                if (j == i + itemsPerRow - 1 || j == totalItems - 1) {
                    card.setNextFocusRightId(card.getId());
                }
                
                if (i == 0 && existingRowCount == 0) {
                    if (container.getId() == R.id.searchResultRowsContainer) {
                        card.setNextFocusUpId(R.id.searchEditText);
                    } else if (container.getId() == R.id.seeAllResultContainer) {
                        card.setNextFocusUpId(R.id.filterGenreContainer);
                    } else if (container.getId() == R.id.favoritesListContainer) {
                        card.setNextFocusUpId(R.id.btnTabFavorites);
                    } else if (container.getId() == R.id.historyListContainer) {
                        card.setNextFocusUpId(R.id.btnClearHistory);
                    }
                }
                
                final boolean isTorrent = isTorrentMovie(item);
                card.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        if (isGroup) {
                            showPartsSelectionDialog(name, partsJson, itemSource);
                        } else {
                            Intent intent = new Intent(MainActivity.this, DetailActivity.class);
                            intent.putExtra("slug", slug);
                            intent.putExtra("source", isTorrent ? "tmdb" : itemSource);
                            if (isTorrent) {
                                intent.putExtra("is_torrent", true);
                                intent.putExtra("movie_name", name);
                                intent.putExtra("poster_url", thumbUrl);
                            }
                            startActivity(intent);
                            overridePendingTransition(R.anim.fade_in, R.anim.fade_out);
                        }
                    }
                });
                
                if (item.has("watchedEpisode") || container.getId() == R.id.historyListContainer) {
                    card.setLongClickable(true);
                    card.setOnLongClickListener(new View.OnLongClickListener() {
                        @Override
                        public boolean onLongClick(View v) {
                            showHistoryItemOptionsDialog(item, name, slug, isTorrent, itemSource, thumbUrl);
                            return true;
                        }
                    });
                }
                
                LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(
                        0,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        1.0f
                );
                cardParams.setMargins(0, 0, (int) (16 * getResources().getDisplayMetrics().density), 0);
                card.setLayoutParams(cardParams);
                row.addView(card);
            }
            
            // If the last row has fewer than 6 items, add invisible placeholders to keep grid aligned
            int itemsInRow = Math.min(itemsPerRow, totalItems - i);
            if (itemsInRow < itemsPerRow) {
                for (int k = 0; k < itemsPerRow - itemsInRow; k++) {
                    View spacer = new View(this);
                    LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(
                            0,
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            1.0f
                    );
                    cardParams.setMargins(0, 0, (int) (16 * getResources().getDisplayMetrics().density), 0);
                    spacer.setLayoutParams(cardParams);
                    spacer.setVisibility(View.INVISIBLE);
                    row.addView(spacer);
                }
            }
            
            container.addView(row);
        }
    }

    private void restoreHomeView() {
        heroLayout.setVisibility(View.VISIBLE);
        // row2 (Xem tiếp) visibility is managed dynamically in loadHistoryRow()
        row3Title.setVisibility(View.GONE);
        row3ScrollView.setVisibility(View.GONE);
        row4Title.setVisibility(View.GONE);
        row4ScrollView.setVisibility(View.GONE);
        row1Title.setText("Phim Mới Cập Nhật");
        row1Title.setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, 0, 0);
        loadHomeData();
    }



    private void showSleepTimerDialog() {
        final String[] options = {
            "Hẹn giờ tắt TV (Mở Cài đặt TV)",
            "Hẹn giờ tắt Ứng dụng (15 phút)",
            "Hẹn giờ tắt Ứng dụng (30 phút)",
            "Hẹn giờ tắt Ứng dụng (60 phút)",
            "Hẹn giờ tắt Ứng dụng (90 phút)",
            "Tắt hẹn giờ đã đặt"
        };
        android.app.AlertDialog.Builder builder = new android.app.AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert);
        builder.setTitle("Hẹn Giờ Tự Tắt");
        builder.setItems(options, new android.content.DialogInterface.OnClickListener() {
            @Override
            public void onClick(android.content.DialogInterface dialog, int which) {
                if (which == 0) {
                    try {
                        Intent intent = new Intent(android.provider.Settings.ACTION_SETTINGS);
                        startActivity(intent);
                        Toast.makeText(MainActivity.this, "Đang mở Cài đặt TV. Hãy chọn mục 'Hẹn giờ' hoặc 'Hệ thống > Thời gian' để hẹn giờ tắt TV.", Toast.LENGTH_LONG).show();
                    } catch (Exception e) {
                        e.printStackTrace();
                        Toast.makeText(MainActivity.this, "Không thể mở Cài đặt hệ thống TV", Toast.LENGTH_SHORT).show();
                    }
                } else if (which == 5) {
                    cancelSleepTimer();
                    Toast.makeText(MainActivity.this, "Đã tắt hẹn giờ", Toast.LENGTH_SHORT).show();
                } else {
                    int minutes = 15;
                    if (which == 2) minutes = 30;
                    else if (which == 3) minutes = 60;
                    else if (which == 4) minutes = 90;
                    
                    startSleepTimer(minutes);
                    Toast.makeText(MainActivity.this, "Ứng dụng sẽ tự tắt sau " + minutes + " phút", Toast.LENGTH_SHORT).show();
                }
            }
        });
        builder.show();
    }

    private void startSleepTimer(int minutes) {
        cancelSleepTimer();
        
        long durationMs = minutes * 60 * 1000L;
        sleepEndTime = System.currentTimeMillis() + durationMs;
        
        sleepRunnable = new Runnable() {
            @Override
            public void run() {
                MainActivity.this.finishAffinity();
                System.exit(0);
            }
        };
        sleepHandler.postDelayed(sleepRunnable, durationMs);
        
        sleepCountdownRunnable = new Runnable() {
            @Override
            public void run() {
                long remaining = sleepEndTime - System.currentTimeMillis();
                if (remaining > 0) {
                    long mins = remaining / 60000;
                    long secs = (remaining % 60000) / 1000;
                    if (btnSleepTimer != null) {
                        btnSleepTimer.setText(String.format("Tắt sau %02d:%02d", mins, secs));
                    }
                    sleepHandler.postDelayed(this, 1000);
                } else {
                    if (btnSleepTimer != null) {
                        btnSleepTimer.setText("Hẹn giờ tắt");
                    }
                }
            }
        };
        sleepHandler.post(sleepCountdownRunnable);
    }

    private void cancelSleepTimer() {
        if (sleepRunnable != null) {
            sleepHandler.removeCallbacks(sleepRunnable);
            sleepRunnable = null;
        }
        if (sleepCountdownRunnable != null) {
            sleepHandler.removeCallbacks(sleepCountdownRunnable);
            sleepCountdownRunnable = null;
        }
        sleepEndTime = 0;
        if (btnSleepTimer != null) {
            btnSleepTimer.setText("Hẹn giờ tắt");
        }
    }

    private void updateHeroBackground() {
        try {
            // 1. Borderless transparent Hero container so backdrop poster melts into obsidian background
            if (heroLayout != null) {
                heroLayout.setBackgroundColor(android.graphics.Color.TRANSPARENT);
            }

            // 2. Unified deep obsidian background across the app
            if (rootMainLayout != null) {
                GradientDrawable darkBg = new GradientDrawable(
                        GradientDrawable.Orientation.TOP_BOTTOM,
                        new int[]{0xff090b10, 0xff07090d}
                );
                rootMainLayout.setBackground(darkBg);
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private void loadDiscoverData() {
        if (isDiscoverDataLoaded) return;
        isDiscoverDataLoaded = true;

        progressBar.setVisibility(View.VISIBLE);
        discoverRow1Container.removeAllViews();
        discoverRow2Container.removeAllViews();
        discoverRow3Container.removeAllViews();
        discoverRow4Container.removeAllViews();

        final int[] completed = {0};
        final int total = 4;
        final Runnable checkFinish = new Runnable() {
            @Override
            public void run() {
                completed[0]++;
                if (completed[0] == total) {
                    progressBar.setVisibility(View.GONE);
                }
            }
        };

        String baseApi;
        if ("kkphim".equals(homeSource)) {
            baseApi = "https://phimapi.com/v1/api/danh-sach/";
        } else {
            baseApi = "https://ophim1.com/v1/api/danh-sach/";
        }

        // Row 1: Phim Bộ
        NetworkUtils.fetchJson(baseApi + "phim-bo?page=1", new NetworkUtils.Callback<String>() {
            @Override
            public void onSuccess(String result) {
                populateDiscoverRow(result, discoverRow1Container);
                checkFinish.run();
            }
            @Override
            public void onFailure(Exception e) {
                checkFinish.run();
            }
        });

        // Row 2: Phim Lẻ
        NetworkUtils.fetchJson(baseApi + "phim-le?page=1", new NetworkUtils.Callback<String>() {
            @Override
            public void onSuccess(String result) {
                populateDiscoverRow(result, discoverRow2Container);
                checkFinish.run();
            }
            @Override
            public void onFailure(Exception e) {
                checkFinish.run();
            }
        });

        // Row 3: Hoạt Hình
        NetworkUtils.fetchJson(baseApi + "hoat-hinh?page=1", new NetworkUtils.Callback<String>() {
            @Override
            public void onSuccess(String result) {
                populateDiscoverRow(result, discoverRow3Container);
                checkFinish.run();
            }
            @Override
            public void onFailure(Exception e) {
                checkFinish.run();
            }
        });

        // Row 4: TV Shows
        NetworkUtils.fetchJson(baseApi + "tv-shows?page=1", new NetworkUtils.Callback<String>() {
            @Override
            public void onSuccess(String result) {
                populateDiscoverRow(result, discoverRow4Container);
                checkFinish.run();
            }
            @Override
            public void onFailure(Exception e) {
                checkFinish.run();
            }
        });
    }

    private void populateDiscoverRow(String jsonResult, LinearLayout container) {
        try {
            JSONObject root = new JSONObject(jsonResult);
            JSONObject data = root.getJSONObject("data");
            JSONArray items = data.getJSONArray("items");

            String cdnImage = data.optString("APP_DOMAIN_CDN_IMAGE", "");
            if (cdnImage.isEmpty()) {
                cdnImage = root.optString("APP_DOMAIN_CDN_IMAGE", "");
            }
            if (cdnImage.isEmpty()) {
                if ("kkphim".equals(homeSource)) {
                    cdnImage = "https://phimimg.com";
                } else {
                    cdnImage = "https://img.ophim.live";
                }
            }
            if (cdnImage.endsWith("/")) {
                cdnImage = cdnImage.substring(0, cdnImage.length() - 1);
            }
            
            final String categoryType;
            final String categoryName;
            if (container == discoverRow1Container) {
                categoryType = "phim-bo";
                categoryName = "Phim Bộ";
            } else if (container == discoverRow2Container) {
                categoryType = "phim-le";
                categoryName = "Phim Lẻ";
            } else if (container == discoverRow3Container) {
                categoryType = "hoat-hinh";
                categoryName = "Anime";
            } else {
                categoryType = "tv-shows";
                categoryName = "TV Shows";
            }

            LayoutInflater inflater = LayoutInflater.from(this);
            int limit = Math.min(items.length(), 10);
            for (int i = 0; i < limit; i++) {
                JSONObject item = items.getJSONObject(i);
                final String name = item.getString("name");
                final String slug = item.getString("slug");
                
                String rawThumb;
                if ("ophim".equals(homeSource)) {
                    rawThumb = item.optString("thumb_url", "");
                    if (rawThumb.isEmpty()) {
                        rawThumb = item.optString("poster_url", "");
                    }
                } else {
                    rawThumb = item.optString("poster_url", "");
                    if (rawThumb.isEmpty()) {
                        rawThumb = item.optString("thumb_url", "");
                    }
                }
                
                if (!rawThumb.startsWith("http")) {
                    if (rawThumb.startsWith("/")) {
                        rawThumb = cdnImage + rawThumb;
                    } else if (rawThumb.startsWith("upload")) {
                        rawThumb = cdnImage + "/" + rawThumb;
                    } else {
                        rawThumb = cdnImage + "/uploads/movies/" + rawThumb;
                    }
                }
                final String thumbUrl = rawThumb;

                View card = inflater.inflate(R.layout.item_movie, container, false);
                ImageView poster = card.findViewById(R.id.moviePoster);
                TextView title = card.findViewById(R.id.movieTitle);

                title.setText(name);
                bindLazyPoster(poster, thumbUrl, i < INITIAL_EAGER_ROW_POSTERS);

                card.setFocusable(true);
                card.setClickable(true);
                card.setTag(R.id.movieTitle, new TrailerCardMeta(slug, name, homeSource, 0, false, item.optString("trailer_url", "")));
                setupFocusScale(card, thumbUrl, name, "");

                card.setId(View.generateViewId());
                if (i == 0) {
                    card.setNextFocusLeftId(R.id.btnTabHome);
                }
                if (container == discoverRow1Container) {
                    card.setNextFocusUpId(R.id.btnTabDiscover);
                }

                card.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        Intent intent = new Intent(MainActivity.this, DetailActivity.class);
                        intent.putExtra("slug", slug);
                        intent.putExtra("source", homeSource);
                        startActivity(intent);
                        overridePendingTransition(R.anim.fade_in, R.anim.fade_out);
                    }
                });

                LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                        (int) (132 * getResources().getDisplayMetrics().density),
                        ViewGroup.LayoutParams.WRAP_CONTENT
                );
                params.setMargins(0, 0, (int) (16 * getResources().getDisplayMetrics().density), 0);
                card.setLayoutParams(params);

                container.addView(card);
            }

            // Add See All card at the end of the row
            View seeAllCard = inflater.inflate(R.layout.item_see_all, container, false);
            seeAllCard.setFocusable(true);
            seeAllCard.setClickable(true);
            setupFocusScale(seeAllCard);
            seeAllCard.setId(View.generateViewId());
            seeAllCard.setNextFocusRightId(seeAllCard.getId());
            seeAllCard.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    openSeeAllCategory(categoryType, categoryName);
                }
            });
            LinearLayout.LayoutParams seeAllParams = new LinearLayout.LayoutParams(
                    (int) (132 * getResources().getDisplayMetrics().density),
                    ViewGroup.LayoutParams.WRAP_CONTENT
            );
            seeAllParams.setMargins(0, 0, (int) (16 * getResources().getDisplayMetrics().density), 0);
            seeAllCard.setLayoutParams(seeAllParams);
            container.addView(seeAllCard);

        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private void populateEditorialCategoryBar(LinearLayout container, final String activeType, final boolean isInSeeAll) {
        if (container == null) return;
        container.removeAllViews();
        final String[][] cats = (isInSeeAll && isSeeAllVietnamMode)
            ? new String[][] {
                {"Phim Bộ", "phim-bo"},
                {"Phim Lẻ", "phim-le"},
                {"TV Shows", "tv-shows"},
                {"Hoạt Hình", "hoat-hinh"}
            }
            : new String[][] {
                {"Phim Lẻ", "phim-le"},
                {"Phim Bộ", "phim-bo"},
                {"Anime", "hoat-hinh"},
                {"TV Shows", "tv-shows"}
            };
        float density = getResources().getDisplayMetrics().density;
        for (int i = 0; i < cats.length; i++) {
            final String catLabel = cats[i][0];
            final String catType = cats[i][1];
            final boolean isSelected = isInSeeAll ? catType.equals(activeType) : (i == 0);

            if (i > 0) {
                TextView slash = new TextView(this);
                slash.setText(" / ");
                slash.setTextSize(30f);
                applyAppFont(slash, false);
                slash.setTextColor(0xff334155);
                slash.setIncludeFontPadding(false);
                container.addView(slash);
            }

            final TextView tab = new TextView(this);
            tab.setText(catLabel);
            tab.setTextSize(32f);
            applyAppFont(tab, true);
            tab.setLetterSpacing(-0.02f);
            tab.setIncludeFontPadding(false);
            tab.setFocusable(true);
            tab.setClickable(true);
            tab.setSelected(isSelected);
            tab.setTextColor(isSelected ? 0xffe8c77b : 0xff4b5563);
            tab.setPadding((int) (4 * density), (int) (2 * density), (int) (4 * density), (int) (2 * density));

            if (i == 0) {
                tab.setNextFocusLeftId(isSeeAllVietnamMode ? R.id.btnTabVietnam : R.id.btnTabDiscover);
            }

            tab.setOnFocusChangeListener(new View.OnFocusChangeListener() {
                @Override
                public void onFocusChange(View v, boolean hasFocus) {
                    v.animate().cancel();
                    v.animate().scaleX(hasFocus ? 1.05f : 1.0f).scaleY(hasFocus ? 1.05f : 1.0f).setDuration(hasFocus ? 200 : 160).setInterpolator(FOCUS_INTERPOLATOR).start();
                    tab.setTextColor(hasFocus ? 0xffffffff : (tab.isSelected() ? 0xffe8c77b : 0xff4b5563));
                }
            });

            tab.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    openSeeAllCategory(catType, catLabel);
                }
            });

            container.addView(tab);
        }
    }

    private void focusActiveSeeAllCategoryTab() {
        if (seeAllCategoryTabsContainer == null) return;
        seeAllCategoryTabsContainer.post(new Runnable() {
            @Override
            public void run() {
                if (seeAllLayout != null) {
                    seeAllLayout.scrollTo(0, 0);
                }
                for (int i = 0; i < seeAllCategoryTabsContainer.getChildCount(); i++) {
                    View child = seeAllCategoryTabsContainer.getChildAt(i);
                    if (child != null && child.isFocusable() && child.isSelected()) {
                        child.requestFocus();
                        return;
                    }
                }
            }
        });
    }

    private void openSeeAllCategory(String type, String name) {
        currentSeeAllType = type;
        currentSeeAllPage = 1;
        currentSelectedYear = "";
        currentSelectedGenre = "";
        
        if (seeAllTitle != null) {
            if (isSeeAllVietnamMode) {
                seeAllTitle.setText("Tuyển chọn " + name.toLowerCase() + " Việt Nam cập nhật liên tục");
            } else {
                seeAllTitle.setText("Khám phá danh sách " + name.toLowerCase() + " cập nhật liên tục");
            }
        }
        populateEditorialCategoryBar(seeAllCategoryTabsContainer, type, true);
        
        homeScrollView.setVisibility(View.GONE);
        if (discoverLayout != null) discoverLayout.setVisibility(View.GONE);
        favoritesLayout.setVisibility(View.GONE);
        historyLayout.setVisibility(View.GONE);
        searchLayout.setVisibility(View.GONE);
        seeAllLayout.setVisibility(View.VISIBLE);
        
        setupFilterYears();
        setupFilterGenres();
        loadSeeAllData();
    }

    private static final String[] FILTER_YEARS = {"Tất cả", "2026", "2025", "2024", "2023", "2022", "2021", "2020", "2019"};
    private static final String[][] FILTER_GENRES = {
        {"Tất cả", ""},
        {"Hành Động", "hanh-dong"},
        {"Viễn Tưởng", "khoa-hoc-vien-tuong"},
        {"Kinh Dị", "kinh-di"},
        {"Hài Hước", "hai-huoc"},
        {"Tình Cảm", "tinh-cam"},
        {"Cổ Trang", "co-trang"},
        {"Tâm Lý", "tam-ly"}
    };

    private String getCurrentGenreLabel() {
        for (String[] g : FILTER_GENRES) {
            if (g[1].equals(currentSelectedGenre)) return g[0];
        }
        return "Tất cả";
    }

    private void setupFilterYears() {
        renderCompactLuxuryFilterBar();
    }

    private void setupFilterGenres() {
        renderCompactLuxuryFilterBar();
    }

    private void renderCompactLuxuryFilterBar() {
        if (filterYearContainer == null) return;
        filterYearContainer.removeAllViews();
        float density = getResources().getDisplayMetrics().density;

        String yearDisplay = currentSelectedYear.isEmpty() ? "Tất cả" : currentSelectedYear;
        String genreDisplay = getCurrentGenreLabel();

        // 1. Sleek Year Selector Pill
        TextView btnYear = createLuxuryFilterPill(
                "Năm  •  " + yearDisplay + "  ▾",
                !currentSelectedYear.isEmpty(),
                density
        );
        btnYear.setNextFocusLeftId(isSeeAllVietnamMode ? R.id.btnTabVietnam : R.id.btnTabDiscover);
        btnYear.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                String[][] opts = new String[FILTER_YEARS.length][2];
                for (int i = 0; i < FILTER_YEARS.length; i++) {
                    opts[i][0] = FILTER_YEARS[i];
                    opts[i][1] = "Tất cả".equals(FILTER_YEARS[i]) ? "" : FILTER_YEARS[i];
                }
                showLuxuryFilterPicker("CHỌN NĂM PHÁT HÀNH", opts, currentSelectedYear, new Runnable() {
                    @Override
                    public void run() {
                        currentSeeAllPage = 1;
                        renderCompactLuxuryFilterBar();
                        loadSeeAllData();
                    }
                }, true);
            }
        });
        filterYearContainer.addView(btnYear);

        // 2. Sleek Genre Selector Pill
        TextView btnGenre = createLuxuryFilterPill(
                "Thể loại  •  " + genreDisplay + "  ▾",
                !currentSelectedGenre.isEmpty(),
                density
        );
        btnGenre.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showLuxuryFilterPicker("CHỌN THỂ LOẠI", FILTER_GENRES, currentSelectedGenre, new Runnable() {
                    @Override
                    public void run() {
                        currentSeeAllPage = 1;
                        renderCompactLuxuryFilterBar();
                        loadSeeAllData();
                    }
                }, false);
            }
        });
        filterYearContainer.addView(btnGenre);

        // 3. Reset Pill (only visible when a filter is active)
        if (!currentSelectedYear.isEmpty() || !currentSelectedGenre.isEmpty()) {
            TextView btnReset = createLuxuryFilterPill("Đặt lại", false, density);
            btnReset.setTextColor(0xfff87171);
            btnReset.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    currentSelectedYear = "";
                    currentSelectedGenre = "";
                    currentSeeAllPage = 1;
                    renderCompactLuxuryFilterBar();
                    loadSeeAllData();
                }
            });
            filterYearContainer.addView(btnReset);
        }
    }

    private TextView createLuxuryFilterPill(String label, boolean isActive, float density) {
        TextView pill = new TextView(this);
        pill.setText(label);
        pill.setFocusable(true);
        pill.setClickable(true);
        pill.setGravity(android.view.Gravity.CENTER);
        pill.setTextSize(13f);
        applyAppFont(pill, true);

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                (int) (38 * density)
        );
        lp.setMargins(0, 0, (int) (12 * density), 0);
        pill.setLayoutParams(lp);
        pill.setPadding((int) (18 * density), 0, (int) (18 * density), 0);
        pill.setBackgroundResource(R.drawable.btn_tab_background);
        pill.setSelected(isActive);
        pill.setTextColor(isActive ? 0xffe8c77b : 0xffd2cabd);
        setupFocusScale(pill);
        return pill;
    }

    private void showLuxuryFilterPicker(String heading, final String[][] options, final String currentVal,
                                        final Runnable onPicked, final boolean isYearPicker) {
        float density = getResources().getDisplayMetrics().density;
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundResource(R.drawable.bg_luxury_dialog);
        int pad = (int) (26 * density);
        root.setPadding(pad, pad, pad, (int) (18 * density));
        root.setMinimumWidth((int) (460 * density));
        root.setClipChildren(false);
        root.setClipToPadding(false);

        TextView eyebrow = new TextView(this);
        eyebrow.setText(heading);
        eyebrow.setTextColor(0xffd4a853);
        eyebrow.setTextSize(11.5f);
        eyebrow.setLetterSpacing(0.12f);
        applyAppFont(eyebrow, true);
        LinearLayout.LayoutParams eyeLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        eyeLp.bottomMargin = (int) (16 * density);
        eyebrow.setLayoutParams(eyeLp);
        root.addView(eyebrow);

        final android.app.AlertDialog dialog = new android.app.AlertDialog.Builder(this)
                .setView(root)
                .setCancelable(true)
                .create();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT));
        }

        // Clean symmetrical 3-column grid of sleek borderless Luxury pills
        int cols = 3;
        View initialFocus = null;
        for (int i = 0; i < options.length; i += cols) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setClipChildren(false);
            row.setClipToPadding(false);
            LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rowLp.bottomMargin = (int) (10 * density);
            row.setLayoutParams(rowLp);

            int rowItems = Math.min(cols, options.length - i);
            for (int j = i; j < i + rowItems; j++) {
                final String optLabel = options[j][0];
                final String optVal = options[j][1];
                final boolean selected = optVal.equals(currentVal);

                final TextView chip = new TextView(this);
                chip.setText(optLabel);
                chip.setFocusable(true);
                chip.setClickable(true);
                chip.setGravity(android.view.Gravity.CENTER);
                chip.setTextSize(13f);
                applyAppFont(chip, true);
                chip.setBackgroundResource(R.drawable.btn_tab_background);
                chip.setSelected(selected);
                chip.setTextColor(selected ? 0xffe8c77b : 0xfff4efe6);

                LinearLayout.LayoutParams chipLp = new LinearLayout.LayoutParams(0, (int) (40 * density), 1f);
                if (j - i < cols - 1) chipLp.rightMargin = (int) (10 * density);
                chip.setLayoutParams(chipLp);

                chip.setOnFocusChangeListener(new View.OnFocusChangeListener() {
                    @Override
                    public void onFocusChange(View v, boolean hasFocus) {
                        v.animate().scaleX(hasFocus ? 1.05f : 1.0f).scaleY(hasFocus ? 1.05f : 1.0f).setDuration(140).start();
                        chip.setTextColor(hasFocus ? 0xff0e0c09 : (selected ? 0xffe8c77b : 0xfff4efe6));
                    }
                });
                chip.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        if (isYearPicker) {
                            currentSelectedYear = optVal;
                            if (!isSeeAllVietnamMode) currentSelectedGenre = "";
                        } else {
                            currentSelectedGenre = optVal;
                            if (!isSeeAllVietnamMode) currentSelectedYear = "";
                        }
                        dialog.dismiss();
                        if (onPicked != null) onPicked.run();
                    }
                });

                if (selected || initialFocus == null) {
                    initialFocus = chip;
                }
                row.addView(chip);
            }
            // Pad missing columns on the last row so all pills keep identical widths
            for (int s = rowItems; s < cols; s++) {
                View spacer = new View(this);
                LinearLayout.LayoutParams spLp = new LinearLayout.LayoutParams(0, (int) (40 * density), 1f);
                if (s < cols - 1) spLp.rightMargin = (int) (10 * density);
                spacer.setLayoutParams(spLp);
                spacer.setVisibility(View.INVISIBLE);
                row.addView(spacer);
            }
            root.addView(row);
        }

        dialog.show();
        if (initialFocus != null) {
            initialFocus.requestFocus();
        }
    }

    private boolean isLoadingMoreSeeAll = false;
    private int totalSeeAllPages = 1;

    /**
     * Releases ImageView bitmaps/GPU textures for rows far offscreen (> 3 rows away from focus)
     * and re-binds them when scrolled back into view — keeps RAM flat on 2GB TVs during infinite scroll.
     */
    private void recycleOffscreenSeeAllRows(int focusedRowIdx) {
        if (seeAllResultContainer == null) return;
        int totalRows = seeAllResultContainer.getChildCount();
        if (totalRows <= 7) return;
        for (int r = 0; r < totalRows; r++) {
            View rowView = seeAllResultContainer.getChildAt(r);
            if (!(rowView instanceof ViewGroup)) continue;
            ViewGroup rowGroup = (ViewGroup) rowView;
            boolean inWindow = Math.abs(r - focusedRowIdx) <= 3;
            for (int c = 0; c < rowGroup.getChildCount(); c++) {
                View card = rowGroup.getChildAt(c);
                ImageView iv = card != null ? card.findViewById(R.id.moviePoster) : null;
                if (iv == null) continue;
                Object savedUrlObj = iv.getTag(R.id.movieTitle);
                String savedUrl = savedUrlObj instanceof String ? (String) savedUrlObj : null;
                if (inWindow) {
                    if (iv.getDrawable() == null && savedUrl != null && !savedUrl.isEmpty()) {
                        NetworkUtils.loadImage(savedUrl, iv);
                    }
                } else {
                    if (iv.getDrawable() != null) {
                        iv.setTag(null);
                        iv.setImageDrawable(null);
                        iv.setBackgroundResource(R.drawable.movie_card_background);
                    }
                }
            }
        }
    }

    private void loadSeeAllData() {
        loadSeeAllData(false);
    }

    private void loadSeeAllData(final boolean append) {
        if (append && isLoadingMoreSeeAll) return;
        isLoadingMoreSeeAll = true;
        if (btnPrevPage != null) btnPrevPage.setVisibility(View.GONE);
        if (btnNextPage != null) btnNextPage.setVisibility(View.GONE);

        if (!append) {
            progressBar.setVisibility(View.VISIBLE);
            seeAllResultContainer.removeAllViews();
            totalSeeAllPages = 1;
        }
        if (txtPageIndicator != null) {
            txtPageIndicator.setText("Đang tải thêm phim...");
            txtPageIndicator.setTextColor(0xff988f82);
        }

        String url;
        if (isSeeAllVietnamMode) {
            StringBuilder sb = new StringBuilder();
            sb.append("https://phimapi.com/v1/api/danh-sach/").append(currentSeeAllType)
              .append("?country=viet-nam&page=").append(currentSeeAllPage).append("&limit=12");
            if (!currentSelectedYear.isEmpty()) {
                sb.append("&year=").append(currentSelectedYear);
            }
            if (!currentSelectedGenre.isEmpty()) {
                sb.append("&category=").append(currentSelectedGenre);
            }
            url = sb.toString();
        } else if (!currentSelectedYear.isEmpty()) {
            url = "https://phimapi.com/v1/api/nam/" + currentSelectedYear + "?page=" + currentSeeAllPage + "&limit=12";
        } else if (!currentSelectedGenre.isEmpty()) {
            url = "https://phimapi.com/v1/api/the-loai/" + currentSelectedGenre + "?page=" + currentSeeAllPage + "&limit=12";
        } else {
            String baseApi = "kkphim".equals(homeSource) ? "https://phimapi.com/v1/api/danh-sach/" : "https://ophim1.com/v1/api/danh-sach/";
            url = baseApi + currentSeeAllType + "?page=" + currentSeeAllPage + ("kkphim".equals(homeSource) ? "&limit=12" : "");
        }

        final int seeAllSessionId = append ? currentHomeLoadSessionId : ++currentHomeLoadSessionId;

        NetworkUtils.fetchJson(url, new NetworkUtils.Callback<String>() {
            @Override
            public void onSuccess(String result) {
                isLoadingMoreSeeAll = false;
                if (seeAllSessionId != currentHomeLoadSessionId) return;
                progressBar.setVisibility(View.GONE);

                try {
                    JSONObject root = new JSONObject(result);
                    JSONObject data = root.getJSONObject("data");
                    JSONArray items = data.getJSONArray("items");

                    JSONObject params = data.getJSONObject("params");
                    JSONObject pagination = params.getJSONObject("pagination");
                    int totalItems = pagination.getInt("totalItems");
                    int totalItemsPerPage = Math.max(1, pagination.getInt("totalItemsPerPage"));
                    totalSeeAllPages = (int) Math.ceil((double) totalItems / totalItemsPerPage);

                    String cdnImage = data.optString("APP_DOMAIN_CDN_IMAGE", "");
                    if (cdnImage.isEmpty()) {
                        cdnImage = root.optString("APP_DOMAIN_CDN_IMAGE", "");
                    }

                    ArrayList<JSONObject> listItems = new ArrayList<>();
                    for (int i = 0; i < items.length(); i++) {
                        JSONObject item = items.getJSONObject(i);
                        item.put("cdnImage", cdnImage);
                        listItems.add(item);
                    }
                    populateSearchGrid(listItems, seeAllResultContainer, append);

                    if (txtPageIndicator != null) {
                        if (currentSeeAllPage < totalSeeAllPages) {
                            txtPageIndicator.setText("Lướt xuống để tải thêm  •  " + (seeAllResultContainer.getChildCount() * 6) + " / " + totalItems + " phim");
                        } else {
                            txtPageIndicator.setText("Đã hiển thị tất cả " + totalItems + " phim");
                        }
                    }

                    if (!append) {
                        if (seeAllLayout != null) {
                            seeAllLayout.scrollTo(0, 0);
                        }
                        focusActiveSeeAllCategoryTab();
                    }

                } catch (Exception e) {
                    e.printStackTrace();
                    if (!append) {
                        Toast.makeText(MainActivity.this, "Lỗi nạp danh sách phim", Toast.LENGTH_SHORT).show();
                    }
                }
            }

            @Override
            public void onFailure(Exception e) {
                isLoadingMoreSeeAll = false;
                if (seeAllSessionId != currentHomeLoadSessionId) return;
                progressBar.setVisibility(View.GONE);
                if (txtPageIndicator != null) {
                    txtPageIndicator.setText("Lỗi kết nối — thử lướt lại");
                }
            }
        });
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_BACK) {
            if (activeMiniTrailerOverlay != null) {
                dismissMiniTrailerOverlay(true);
                return true;
            }
            if (seeAllLayout != null && seeAllLayout.getVisibility() == View.VISIBLE) {
                switchTab("home");
                if (btnTabHome != null) {
                    btnTabHome.requestFocus();
                }
                return true;
            }
            if ("search".equals(activeTab)) {
                switchTab("home");
                return true;
            }
            if ("home".equals(activeTab) && heroLayout != null && heroLayout.getVisibility() == View.GONE) {
                searchEditText.setText("");
                restoreHomeView();
                return true;
            }
        }
        return super.onKeyDown(keyCode, event);
    }

    private void focusRow(LinearLayout targetRow, View currentFocused) {
        if (targetRow == null || targetRow.getChildCount() == 0) return;
        
        View rowChild = currentFocused;
        while (rowChild != null && rowChild.getParent() != null) {
            android.view.ViewParent parent = rowChild.getParent();
            if (parent == discoverRow1Container || parent == discoverRow2Container 
                || parent == discoverRow3Container || parent == discoverRow4Container
                || parent == row1Container || parent == row2Container
                || parent == row3Container || parent == row4Container || parent == row5Container) {
                break;
            }
            if (parent instanceof View) {
                rowChild = (View) parent;
            } else {
                break;
            }
        }
        
        int index = 0;
        if (rowChild != null && rowChild.getParent() instanceof ViewGroup) {
            ViewGroup currentParent = (ViewGroup) rowChild.getParent();
            index = currentParent.indexOfChild(rowChild);
        }
        
        int targetIndex = Math.min(index, targetRow.getChildCount() - 1);
        if (targetIndex >= 0) {
            View targetView = targetRow.getChildAt(targetIndex);
            if (targetView != null) {
                targetView.requestFocus();
            }
        }
    }

    private final java.util.HashMap<String, java.lang.ref.WeakReference<View>> lastFocusedContentByTab = new java.util.HashMap<>();

    private boolean isSidebarView(View v) {
        return v != null && (v == btnTabHome || v == btnTabDiscover || v == btnTabVietnam
                || v == btnTabFavorites || v == btnTabHistory || v == btnTabSearch || v == btnTabAccount);
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (event.getAction() == KeyEvent.ACTION_DOWN && event.getKeyCode() == KeyEvent.KEYCODE_DPAD_RIGHT) {
            View focused = getCurrentFocus();
            if (isSidebarView(focused) && activeTab != null) {
                java.lang.ref.WeakReference<View> ref = lastFocusedContentByTab.get(activeTab);
                View saved = ref != null ? ref.get() : null;
                if (saved != null && saved.isAttachedToWindow() && saved.isShown() && saved.isFocusable()) {
                    saved.requestFocus();
                    return true;
                }
            }
        }
        if (event.getAction() == KeyEvent.ACTION_DOWN && event.getKeyCode() == KeyEvent.KEYCODE_DPAD_UP) {
            View focused = getCurrentFocus();
            if (focused != null) {
                if ("discover".equals(activeTab)) {
                    if (isOrInside(focused, discoverRow2Container)) {
                        focusRow(discoverRow1Container, focused);
                        return true;
                    } else if (isOrInside(focused, discoverRow3Container)) {
                        focusRow(discoverRow2Container, focused);
                        return true;
                    } else if (isOrInside(focused, discoverRow4Container)) {
                        focusRow(discoverRow3Container, focused);
                        return true;
                    }
                } else if ("home".equals(activeTab)) {
                    if (isOrInside(focused, row4Container)) {
                        if (row5Container != null && row5Container.getVisibility() == View.VISIBLE && row5Container.getChildCount() > 0) {
                            focusRow(row5Container, focused);
                            return true;
                        } else if (row3Container != null && row3Container.getVisibility() == View.VISIBLE && row3Container.getChildCount() > 0) {
                            focusRow(row3Container, focused);
                            return true;
                        } else if (row1Container != null && row1Container.getChildCount() > 0) {
                            focusRow(row1Container, focused);
                            return true;
                        } else if (row2Container != null && row2Container.getVisibility() == View.VISIBLE && row2Container.getChildCount() > 0) {
                            focusRow(row2Container, focused);
                            return true;
                        } else if (btnHeroPlay != null && btnHeroPlay.getVisibility() == View.VISIBLE) {
                            btnHeroPlay.requestFocus();
                            return true;
                        }
                    } else if (isOrInside(focused, row5Container)) {
                        if (row3Container != null && row3Container.getVisibility() == View.VISIBLE && row3Container.getChildCount() > 0) {
                            focusRow(row3Container, focused);
                            return true;
                        } else if (row1Container != null && row1Container.getChildCount() > 0) {
                            focusRow(row1Container, focused);
                            return true;
                        } else if (row2Container != null && row2Container.getVisibility() == View.VISIBLE && row2Container.getChildCount() > 0) {
                            focusRow(row2Container, focused);
                            return true;
                        } else if (btnHeroPlay != null && btnHeroPlay.getVisibility() == View.VISIBLE) {
                            btnHeroPlay.requestFocus();
                            return true;
                        }
                    } else if (isOrInside(focused, row3Container)) {
                        if (row1Container != null && row1Container.getChildCount() > 0) {
                            focusRow(row1Container, focused);
                            return true;
                        } else if (row2Container != null && row2Container.getVisibility() == View.VISIBLE && row2Container.getChildCount() > 0) {
                            focusRow(row2Container, focused);
                            return true;
                        } else if (btnHeroPlay != null && btnHeroPlay.getVisibility() == View.VISIBLE) {
                            btnHeroPlay.requestFocus();
                            return true;
                        }
                    } else if (isOrInside(focused, row1Container)) {
                        if (row2ScrollView != null && row2ScrollView.getVisibility() == View.VISIBLE
                                && row2Container != null && row2Container.getChildCount() > 0) {
                            focusRow(row2Container, focused);
                            return true;
                        } else if (btnHeroPlay != null && btnHeroPlay.getVisibility() == View.VISIBLE) {
                            btnHeroPlay.requestFocus();
                            return true;
                        } else if (btnNavSourceKKPhim != null && btnNavSourceKKPhim.getVisibility() == View.VISIBLE) {
                            btnNavSourceKKPhim.requestFocus();
                            return true;
                        }
                    } else if (isOrInside(focused, row2Container)) {
                        if (btnHeroPlay != null && btnHeroPlay.getVisibility() == View.VISIBLE) {
                            btnHeroPlay.requestFocus();
                            return true;
                        } else if (btnNavSourceKKPhim != null && btnNavSourceKKPhim.getVisibility() == View.VISIBLE) {
                            btnNavSourceKKPhim.requestFocus();
                            return true;
                        }
                    } else if (focused == btnHeroPlay) {
                        if (btnNavSourceKKPhim != null && btnNavSourceKKPhim.getVisibility() == View.VISIBLE) {
                            btnNavSourceKKPhim.requestFocus();
                            return true;
                        }
                    }
                }

                if (headerLayout != null && !isOrInside(focused, headerLayout)) {
                    // Handled by left sidebar navigation on DPAD_LEFT
                }
            }
        } else if (event.getAction() == KeyEvent.ACTION_DOWN && event.getKeyCode() == KeyEvent.KEYCODE_DPAD_LEFT) {
            View focused = getCurrentFocus();
            if (focused != null && headerLayout != null && !isOrInside(focused, headerLayout)) {
                View nextFocus = android.view.FocusFinder.getInstance().findNextFocus(
                    (ViewGroup) focused.getRootView(), focused, View.FOCUS_LEFT
                );
                if (nextFocus != null && isOrInside(nextFocus, headerLayout)) {
                    View activeTabBtn = getActiveTabButton();
                    if (activeTabBtn != null) {
                        activeTabBtn.requestFocus();
                        return true;
                    }
                }
            }
        }
        return super.dispatchKeyEvent(event);
    }

    private boolean isOrInside(View child, View parent) {
        if (child == parent) return true;
        if (parent instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) parent;
            for (int i = 0; i < vg.getChildCount(); i++) {
                if (isOrInside(child, vg.getChildAt(i))) {
                    return true;
                }
            }
        }
        return false;
    }

    private View getActiveTabButton() {
        if ("home".equals(activeTab)) return btnTabHome;
        if ("discover".equals(activeTab)) return btnTabDiscover;
        if ("vietnam".equals(activeTab)) return btnTabVietnam;
        if ("favorites".equals(activeTab)) return btnTabFavorites;
        if ("history".equals(activeTab)) return btnTabHistory;
        if ("search".equals(activeTab)) return btnTabSearch;
        return null;
    }
}


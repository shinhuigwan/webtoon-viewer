package com.longtoon.viewer;

import android.app.Activity;
import android.app.AlertDialog;
import android.Manifest;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Typeface;
import android.media.AudioAttributes;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.ColorDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Build;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.speech.tts.Voice;
import android.provider.Settings;
import android.text.SpannableString;
import android.text.style.BackgroundColorSpan;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.GridView;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.text.TextUtils;
import android.util.LruCache;
import android.webkit.CookieManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.charset.Charset;
import java.net.URL;
import java.text.Collator;
import java.text.BreakIterator;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class MainActivity extends Activity {
    private static final String PREFS = "webtoon_viewer_prefs";
    private static final String KEY_READ = "read_entries_v1";
    private static final String KEY_BOOKMARKS = "bookmarked_entries_v1";
    private static final String KEY_VIEW_SCALE = "viewer_width_scale_v1";
    private static final String KEY_IMAGE_FIT = "viewer_image_fit_v2";
    private static final String KEY_DARK_THEME = "viewer_dark_theme_v2";
    private static final String KEY_AUTO_NEXT = "viewer_auto_next_v2";
    private static final String KEY_FIXED_NAV = "viewer_fixed_nav_v2";
    private static final String KEY_SWIPE_NAV = "viewer_swipe_nav_v2";
    private static final String KEY_SWIPE_SENSITIVITY = "viewer_swipe_sensitivity_v2";
    private static final String KEY_CONTENT_MODE = "content_mode_v1";
    private static final String KEY_NOVEL_FONT_SIZE = "novel_font_size_v1";
    private static final String KEY_TTS_RATE = "novel_tts_rate_v1";
    private static final String KEY_TTS_VOICE = "novel_tts_voice_v1";
    private static final String KEY_TTS_ENABLED = "novel_tts_enabled_v1";
    private static final String KEY_TTS_CONTROLS_EXPANDED = "novel_tts_controls_expanded_v1";
    private static final String KEY_TTS_PITCH = "novel_tts_pitch_v1";
    private static final String KEY_TTS_PAUSE_MODE = "novel_tts_pause_mode_v1";
    private static final String KEY_DOWNLOAD_URL = "mobile_download_url_v1";
    private static final String KEY_LIBRARY_BACKGROUND = "app_theme_v3";
    private static final String KEY_LAST_EPISODE_PREFIX = "last_episode_v1_";
    private static final String STATE_SCREEN = "screen";
    private static final String STATE_SERIES = "series";
    private static final String STATE_ENTRY = "entry";
    private static final String STATE_PROGRESS = "progress";

    private static final int INK = Color.rgb(18, 22, 31);
    private static final int INK_SOFT = Color.rgb(39, 45, 58);
    private static final int PAPER = Color.rgb(246, 244, 239);
    private static final int SURFACE = Color.WHITE;
    private static final int ACCENT = Color.rgb(241, 104, 64);
    private static final int ACCENT_DARK = Color.rgb(205, 75, 39);
    private static final int TEAL = Color.rgb(31, 127, 121);
    private static final int TEXT = Color.rgb(31, 34, 41);
    private static final int MUTED = Color.rgb(109, 113, 124);
    private static final int LINE = Color.rgb(227, 224, 217);

    /*
     * Version 3.1.1 was once saved after UTF-8 text had been decoded as CP949.
     * Keep a small compatibility table so existing UI literals are repaired at render time.
     */
    private static final String[] KOREAN_TEXT_CANDIDATES = {
            "키보드: ← 이전화 / → 다음화 / PgUp·PgDn 페이지\n\n정주행 ON: 진행률 98%에 도달하면 2초 후 다음화로 자동 이동\n\n버튼 고정 ON: 스크롤 중에도 좌우 이전/다음 버튼을 항상 표시\n\n좌우 스와이프: 둔감 160dp · 보통 100dp · 민감 60dp",
            "본문 위 글자 조절 바의 − / + 버튼으로 12~30px까지 세밀하게 조절할 수 있습니다.\n\n선택한 글자 크기와 테마는 다른 소설과 앱 재실행 후에도 유지됩니다.",
            "선택한 폴더에 웹툰 이미지가 없습니다.\n아래 버튼으로 폴더를 선택하세요.",
            "선택한 폴더에 TXT 소설이 없습니다.\n아래 버튼으로 폴더를 선택하세요.",
            "파일을 불러오지 못했습니다.\n\n", "폴더를 읽을 수 없습니다. 다시 선택해 주세요.",
            "제목을 눌러 소설 뷰어로 전환할 수 있어요", "제목을 눌러 웹툰 뷰어로 전환할 수 있어요",
            "웹툰 뷰어와 소설 뷰어 전환", "‹   해당 작품 목록으로 돌아가기",
            "아직 저장한 북마크가 없습니다.", "이미지 일부를 읽지 못했습니다.",
            "이미지 타일을 읽지 못했습니다.", "이미지 파일을 열 수 없습니다.",
            "소설 파일을 읽을 수 없습니다.", "표시할 작품이 없습니다.",
            "북마크에 저장했습니다.", "북마크를 해제했습니다.",
            "소설 뷰어로 전환했습니다.", "웹툰 뷰어로 전환했습니다.",
            "회차 목록으로 돌아가기", "정주행 모드", "이전/다음화\n버튼 고정",
            "좌우 스와이프", "스와이프\n민감도", "읽기 위치를 처음으로",
            "＋  웹툰·소설 폴더 선택", "웹툰 뷰어  ▾", "소설 뷰어  ▾",
            "제목 없는 작품", "오프라인 보관 중", "용량 정보 없음",
            "본문이 비어 있습니다.", "이미지를 읽지 못했습니다.",
            "★\n북마크", "✓\n읽음", "\n책갈피", "★ 북마크 ", "✓ 읽음 ",
            "회차 목록", "뷰어 설정", "소설 설정", "설정 닫기",
            "‹  작품 목록", "전체 작품", "★ 북마크", "✓ 완료",
            "이어보기", "이전화", "다음화", "다음화 ›", "‹ 이전화",
            "화부터 읽기", "책갈피만", "전체 회차", "책갈피한 회차가 없습니다.",
            "책갈피", "목록", "이미지 폭", "글자 크기", "글자",
            "테마", "다크", "라이트", "기본", "와이드", "전체",
            "둔감", "보통", "민감", "작게", "크게", "회차 없음",
            "TXT · ", " · 회차 ", "화 · 총 ", "화 ~ ", "개 파일", "작품 ", "총 ", "화"
    };
    private static final Map<String, String> TEXT_REPAIRS = createTextRepairs();

    private static final Pattern EXPLICIT_EPISODE = Pattern.compile(
            "^(.*?)[\\s_\\-–—]*(\\d+)\\s*(?:화|회|ep(?:isode)?\\.?)(?:\\s.*)?$",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern NUMBER_PATTERN = Pattern.compile("(\\d+)");

    private enum Screen { LIBRARY, SERIES, VIEWER, DOWNLOAD }
    private enum ViewerMode { WEBTOON, NOVEL }

    private static final class SeriesGroup {
        final String key;
        final String title;
        final String description;
        final File coverFile;
        final List<ImageEntry> episodes = new ArrayList<>();

        SeriesGroup(String key, String title, String description, File coverFile) {
            this.key = key;
            this.title = title;
            this.description = description == null ? "" : description;
            this.coverFile = coverFile;
        }
    }

    private static final class UiTheme {
        final boolean lightSystemBars;
        final int chrome;
        final int chromeText;
        final int muted;
        final int card;
        final int cardText;
        final int cardMuted;
        final int accent;
        final int status;
        final int border;

        UiTheme(boolean lightSystemBars, int chrome, int chromeText, int muted,
                int card, int cardText, int cardMuted, int accent, int status, int border) {
            this.lightSystemBars = lightSystemBars;
            this.chrome = chrome;
            this.chromeText = chromeText;
            this.muted = muted;
            this.card = card;
            this.cardText = cardText;
            this.cardMuted = cardMuted;
            this.accent = accent;
            this.status = status;
            this.border = border;
        }
    }

    private final List<ImageEntry> allEntries = new ArrayList<>();
    private final List<SeriesGroup> allSeries = new ArrayList<>();
    private final List<SeriesGroup> visibleSeries = new ArrayList<>();
    private final Set<String> readEntries = new HashSet<>();
    private final Set<String> bookmarkedEntries = new HashSet<>();

    private SharedPreferences preferences;
    private Screen currentScreen = Screen.LIBRARY;
    private ViewerMode currentMode = ViewerMode.WEBTOON;
    private SeriesGroup currentSeries;
    private int currentIndex = -1;
    private boolean bookmarksOnly;
    private boolean seriesBookmarksOnly;
    private final List<ImageEntry> visibleEpisodes = new ArrayList<>();

    private GridView libraryGrid;
    private GridView episodeGrid;
    private TextView librarySummary;
    private TextView libraryEmpty;
    private Button allFilterButton;
    private Button bookmarkFilterButton;
    private TextView viewerTitle;
    private TextView viewerProgress;
    private Button viewerBookmarkButton;
    private Button previousButton;
    private Button nextButton;
    private Button sidePreviousButton;
    private Button sideNextButton;
    private Button novelBottomPreviousButton;
    private Button novelBottomNextButton;
    private Button novelTtsPlayButton;
    private Button novelTtsRateButton;
    private Button novelTtsVoiceButton;
    private LongImageView imageView;
    private PageStripView pageStripView;
    private ScrollView novelScroll;
    private TextView novelText;
    private TextView novelFontValue;
    private TextToSpeech novelTts;
    private final List<TtsSegment> novelTtsSegments = new ArrayList<>();
    private String novelTtsFullText = "";
    private String novelTtsEntryKey = "";
    private String activeTtsUtterance = "";
    private int novelTtsIndex;
    private int novelTtsSession;
    private float novelTtsRate = 1f;
    private float novelTtsPitch = 1f;
    private int novelTtsPauseMode;
    private boolean novelTtsEnabled = true;
    private boolean novelTtsControlsExpanded = true;
    private boolean novelTtsReady;
    private boolean novelTtsInitializationComplete;
    private boolean novelTtsPlaying;
    private boolean novelTtsPendingPlay;
    private boolean novelTtsAutoPlayNext;
    private FrameLayout viewerRoot;
    private LinearLayout viewerToolbar;
    private LinearLayout viewerBottomBar;
    private View viewerPanelOverlay;
    private float viewerScale = 1f;
    private float pendingEpisodeProgress;
    private int imageFit;
    private boolean darkTheme = true;
    private boolean autoNext;
    private boolean fixedNavigation;
    private boolean swipeNavigation = true;
    private int swipeSensitivity = 1;
    private int novelFontSize = 16;
    private int libraryBackground;
    private boolean viewerChromeVisible = true;
    private int autoAdvanceToken;
    private boolean autoAdvanceScheduled;
    private WebView downloadWebView;
    private EditText downloadUrlInput;
    private EditText downloadStartInput;
    private EditText downloadEndInput;
    private CheckBox downloadUntilFinal;
    private TextView downloadStatus;
    private ProgressBar downloadProgress;
    private boolean crawlerReceiverRegistered;
    private final LruCache<String, Bitmap> coverCache = new LruCache<String, Bitmap>(8 * 1024 * 1024) {
        @Override protected int sizeOf(String key, Bitmap value) { return value.getByteCount(); }
    };

    private static final class TtsSegment {
        final String text;
        final int start;
        final int end;
        TtsSegment(String text, int start, int end) {
            this.text = text;
            this.start = start;
            this.end = end;
        }
    }

    private final BroadcastReceiver crawlerReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            String message = intent.getStringExtra("message");
            int current = intent.getIntExtra("current", 0);
            int total = intent.getIntExtra("total", 0);
            boolean finished = intent.getBooleanExtra("finished", false);
            if (downloadStatus != null && message != null) downloadStatus.setText(message);
            if (downloadProgress != null) {
                downloadProgress.setIndeterminate(total <= 0 && !finished);
                downloadProgress.setMax(Math.max(1, total));
                downloadProgress.setProgress(Math.min(current, Math.max(1, total)));
            }
            if (finished) {
                String resumeUrl = intent.getStringExtra("resumeUrl");
                int resumeEpisode = intent.getIntExtra("resumeEpisode", 0);
                if (intent.hasExtra("error") && resumeUrl != null && !resumeUrl.isEmpty()) {
                    preferences.edit().putString(KEY_DOWNLOAD_URL, resumeUrl).apply();
                    if (downloadUrlInput != null) downloadUrlInput.setText(resumeUrl);
                    if (downloadStartInput != null && resumeEpisode > 0) {
                        downloadStartInput.setText(String.valueOf(resumeEpisode));
                    }
                    if (downloadWebView != null && resumeUrl.contains("/novel/")) {
                        downloadStatus.setText("중단된 회차를 열었습니다. 사람 확인 퍼즐을 완료한 뒤 시작을 누르세요.");
                        downloadWebView.loadUrl(resumeUrl);
                    }
                }
                scanInternalLibraryAndRebuild();
                Toast.makeText(MainActivity.this, intent.hasExtra("error")
                        ? "다운로드를 완료하지 못했습니다." : "다운로드가 완료되어 보관함에 추가되었습니다.",
                        Toast.LENGTH_LONG).show();
            }
        }
    };

    private String restoreScreen;
    private String restoreSeriesKey;
    private String restoreEntryUri;
    private float restoreProgress;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        System.setProperty("java.net.preferIPv4Stack", "true");
        System.setProperty("java.net.preferIPv6Addresses", "false");
        preferences = getSharedPreferences(PREFS, MODE_PRIVATE);
        readEntries.addAll(preferences.getStringSet(KEY_READ, Collections.emptySet()));
        bookmarkedEntries.addAll(preferences.getStringSet(KEY_BOOKMARKS, Collections.emptySet()));
        viewerScale = clampViewerScale(preferences.getFloat(KEY_VIEW_SCALE, 1f));
        imageFit = preferences.contains(KEY_IMAGE_FIT)
                ? preferences.getInt(KEY_IMAGE_FIT, 0) : scaleToImageFit(viewerScale);
        darkTheme = preferences.getBoolean(KEY_DARK_THEME, true);
        autoNext = preferences.getBoolean(KEY_AUTO_NEXT, false);
        fixedNavigation = preferences.getBoolean(KEY_FIXED_NAV, false);
        swipeNavigation = preferences.getBoolean(KEY_SWIPE_NAV, true);
        swipeSensitivity = Math.max(0, Math.min(2,
                preferences.getInt(KEY_SWIPE_SENSITIVITY, 1)));
        currentMode = "novel".equals(preferences.getString(KEY_CONTENT_MODE, "webtoon"))
                ? ViewerMode.NOVEL : ViewerMode.WEBTOON;
        novelFontSize = Math.max(12, Math.min(30,
                preferences.getInt(KEY_NOVEL_FONT_SIZE, 16)));
        novelTtsRate = Math.max(0.6f, Math.min(2f,
                preferences.getFloat(KEY_TTS_RATE, 1f)));
        novelTtsPitch = Math.max(0.75f, Math.min(1.25f,
                preferences.getFloat(KEY_TTS_PITCH, 1f)));
        novelTtsEnabled = preferences.getBoolean(KEY_TTS_ENABLED, true);
        novelTtsControlsExpanded = preferences.getBoolean(KEY_TTS_CONTROLS_EXPANDED, true);
        novelTtsPauseMode = Math.max(0, Math.min(2,
                preferences.getInt(KEY_TTS_PAUSE_MODE, 0)));
        libraryBackground = Math.max(0, Math.min(11,
                preferences.getInt(KEY_LIBRARY_BACKGROUND, 0)));
        viewerScale = imageFitScale();

        getWindow().setStatusBarColor(INK);
        getWindow().setNavigationBarColor(INK);
        setLightSystemBarIcons(false);
        initializeNovelTts();

        if (savedInstanceState != null) {
            restoreScreen = savedInstanceState.getString(STATE_SCREEN);
            restoreSeriesKey = savedInstanceState.getString(STATE_SERIES);
            restoreEntryUri = savedInstanceState.getString(STATE_ENTRY);
            restoreProgress = savedInstanceState.getFloat(STATE_PROGRESS, 0f);
        }

        loadLibrary();
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (!crawlerReceiverRegistered) {
            IntentFilter filter = new IntentFilter(MobileCrawlerService.ACTION_PROGRESS);
            if (Build.VERSION.SDK_INT >= 33) registerReceiver(crawlerReceiver, filter, RECEIVER_NOT_EXPORTED);
            else registerReceiver(crawlerReceiver, filter);
            crawlerReceiverRegistered = true;
        }
    }

    @Override
    protected void onStop() {
        if (crawlerReceiverRegistered) {
            unregisterReceiver(crawlerReceiver);
            crawlerReceiverRegistered = false;
        }
        super.onStop();
    }

    private void showLibrary() {
        saveCurrentProgress();
        releaseViewer();
        UiTheme theme = uiTheme();
        getWindow().setStatusBarColor(theme.chrome);
        getWindow().setNavigationBarColor(theme.chrome);
        setLightSystemBarIcons(theme.lightSystemBars);
        currentScreen = Screen.LIBRARY;
        currentSeries = null;
        currentIndex = -1;

        FrameLayout shell = new FrameLayout(this);
        shell.addView(new LibraryBackgroundView(this, libraryBackground), matchMatch());

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.TRANSPARENT);
        root.setFitsSystemWindows(true);

        LinearLayout hero = new LinearLayout(this);
        hero.setOrientation(LinearLayout.VERTICAL);
        hero.setPadding(dp(wide() ? 24 : 16), dp(16), dp(wide() ? 24 : 16), dp(14));
        hero.setBackground(roundStroke(theme.chrome, theme.border, 1, 18));
        hero.setElevation(dp(8));

        LinearLayout identity = new LinearLayout(this);
        identity.setOrientation(LinearLayout.HORIZONTAL);
        identity.setGravity(Gravity.CENTER_VERTICAL);

        TextView appIcon = label("▣", 25, theme.accent, Typeface.BOLD);
        appIcon.setGravity(Gravity.CENTER);
        appIcon.setBackground(roundStroke(theme.card, theme.border, 1, 12));

        LinearLayout titleBlock = new LinearLayout(this);
        titleBlock.setOrientation(LinearLayout.VERTICAL);
        titleBlock.setPadding(dp(12), 0, dp(8), 0);
        TextView title = label(currentMode == ViewerMode.WEBTOON ? "Webtoon Viewer  ▾" : "Novel Viewer  ▾",
                wide() ? 27 : 23, theme.chromeText, Typeface.BOLD);
        title.setContentDescription("웹툰 뷰어와 소설 뷰어 전환");
        title.setClickable(true);
        title.setOnClickListener(view -> toggleContentMode());
        TextView subtitle = label(currentMode == ViewerMode.WEBTOON
                        ? "제목을 눌러 소설 뷰어로 전환할 수 있어요"
                        : "제목을 눌러 웹툰 뷰어로 전환할 수 있어요", 12,
                theme.muted, Typeface.NORMAL);
        titleBlock.addView(title, matchWrap());
        titleBlock.addView(subtitle, matchWrap());

        Button backgroundButton = toolbarButton("◐");
        backgroundButton.setTextSize(22);
        backgroundButton.setTextColor(theme.chromeText);
        backgroundButton.setBackground(roundStroke(theme.card, theme.border, 1, 13));
        backgroundButton.setContentDescription("화면 테마 변경");
        backgroundButton.setOnClickListener(view -> showLibraryBackgroundPicker());
        identity.addView(appIcon, new LinearLayout.LayoutParams(dp(52), dp(52)));
        identity.addView(titleBlock, new LinearLayout.LayoutParams(0, dp(56), 1f));
        identity.addView(backgroundButton, new LinearLayout.LayoutParams(dp(48), dp(48)));
        hero.addView(identity, matchWrap());

        View divider = new View(this);
        divider.setBackgroundColor(theme.border);
        LinearLayout.LayoutParams dividerParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(1));
        dividerParams.setMargins(0, dp(12), 0, dp(10));
        hero.addView(divider, dividerParams);

        LinearLayout filterBar = new LinearLayout(this);
        filterBar.setOrientation(LinearLayout.HORIZONTAL);
        filterBar.setGravity(Gravity.CENTER_VERTICAL);
        filterBar.setBackgroundColor(Color.TRANSPARENT);

        allFilterButton = darkChip("전체 작품", !bookmarksOnly);
        bookmarkFilterButton = darkChip("★ 북마크", bookmarksOnly);
        allFilterButton.setOnClickListener(view -> setBookmarkFilter(false));
        bookmarkFilterButton.setOnClickListener(view -> setBookmarkFilter(true));
        filterBar.addView(allFilterButton, wrapWrap());
        LinearLayout.LayoutParams bookmarkParams = wrapWrap();
        bookmarkParams.setMargins(dp(8), 0, 0, 0);
        filterBar.addView(bookmarkFilterButton, bookmarkParams);

        librarySummary = label(librarySummaryText(), 12, theme.muted, Typeface.NORMAL);
        librarySummary.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        filterBar.addView(librarySummary, new LinearLayout.LayoutParams(0, dp(44), 1f));
        hero.addView(filterBar, matchWrap());

        FrameLayout content = new FrameLayout(this);
        content.setBackgroundColor(Color.TRANSPARENT);
        libraryGrid = grid();
        libraryGrid.setBackgroundColor(Color.TRANSPARENT);
        libraryGrid.setNumColumns(wide() ? 2 : 1);
        libraryGrid.setAdapter(new SeriesAdapter());
        libraryGrid.setOnItemClickListener((parent, view, position, id) -> showSeries(visibleSeries.get(position)));

        libraryEmpty = label(emptyLibraryText(), 16, theme.muted, Typeface.NORMAL);
        libraryEmpty.setGravity(Gravity.CENTER);
        libraryEmpty.setPadding(dp(32), dp(48), dp(32), dp(48));
        content.addView(libraryGrid, matchMatch());
        content.addView(libraryEmpty, matchMatch());
        libraryGrid.setEmptyView(libraryEmpty);

        LinearLayout bottom = new LinearLayout(this);
        bottom.setOrientation(LinearLayout.VERTICAL);
        bottom.setPadding(dp(wide() ? 24 : 14), dp(10), dp(wide() ? 24 : 14), dp(14));
        bottom.setBackgroundColor(Color.TRANSPARENT);
        bottom.setElevation(dp(12));
        LinearLayout downloadAction = downloadActionRow();
        downloadAction.setOnClickListener(view -> showDownloadScreen());
        bottom.addView(downloadAction, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(62)));

        LinearLayout.LayoutParams heroParams = matchWrap();
        heroParams.setMargins(dp(wide() ? 20 : 10), dp(8), dp(wide() ? 20 : 10), 0);
        root.addView(hero, heroParams);
        root.addView(content, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        root.addView(bottom, matchWrap());
        shell.addView(root, matchMatch());
        setContentView(shell);
    }

    private void showLibraryBackgroundPicker() {
        UiTheme activeTheme = uiTheme();
        String[] names = {
                "01  미니멀 다크", "02  사이버펑크", "03  우주", "04  숲",
                "05  달밤", "06  노을", "07  도트 패턴", "08  글래스모피즘",
                "09  블루 그라데이션", "10  베이지 페이퍼", "11  AMOLED 블랙", "12  라이트 모드"
        };
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(18), dp(18), dp(18), dp(12));
        panel.setBackground(roundRect(INK, 18));

        TextView heading = label("화면 테마", 21, Color.WHITE, Typeface.BOLD);
        TextView guidance = label("선택한 배경과 UI 디자인이 작품·회차 목록에 함께 적용됩니다.",
                12, Color.rgb(177, 183, 195), Typeface.NORMAL);
        guidance.setPadding(0, dp(4), 0, dp(14));
        panel.addView(heading, matchWrap());
        panel.addView(guidance, matchWrap());

        GridLayout choices = new GridLayout(this);
        choices.setColumnCount(2);
        ScrollView choiceScroll = new ScrollView(this);
        choiceScroll.setFillViewport(true);
        choiceScroll.setVerticalScrollBarEnabled(false);
        choiceScroll.addView(choices, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        panel.addView(choiceScroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(430)));

        Button close = toolbarButton("닫기");
        close.setTextColor(Color.rgb(255, 150, 114));
        LinearLayout.LayoutParams closeParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(46));
        closeParams.setMargins(dp(4), dp(10), dp(4), 0);
        panel.addView(close, closeParams);

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setView(panel)
                .create();
        for (int i = 0; i < names.length; i++) {
            final int selected = i;
            FrameLayout choice = new FrameLayout(this);
            choice.setBackground(roundRect(Color.BLACK, 12));
            choice.setClipToOutline(true);
            LibraryBackgroundView thumbnail = new LibraryBackgroundView(this, i);
            View shade = new View(this);
            shade.setBackgroundColor(Color.argb(72, 0, 0, 0));
            TextView caption = label(names[i] + (libraryBackground == i ? "  ✓" : ""),
                    12, Color.WHITE, Typeface.BOLD);
            caption.setGravity(Gravity.BOTTOM | Gravity.START);
            caption.setPadding(dp(12), dp(8), dp(10), dp(10));
            choice.addView(thumbnail, matchMatch());
            choice.addView(shade, matchMatch());
            choice.addView(caption, matchMatch());
            choice.setForeground(roundStroke(Color.TRANSPARENT,
                    libraryBackground == i ? activeTheme.accent : Color.argb(120, 255, 255, 255),
                    libraryBackground == i ? 3 : 1, 12));
            choice.setContentDescription(names[i] + (libraryBackground == i ? ", 선택됨" : ""));
            choice.setClickable(true);
            choice.setFocusable(true);
            choice.setOnClickListener(view -> {
                libraryBackground = selected;
                preferences.edit().putInt(KEY_LIBRARY_BACKGROUND, selected).apply();
                dialog.dismiss();
                showLibrary();
            });
            GridLayout.LayoutParams params = new GridLayout.LayoutParams();
            params.width = 0;
            params.height = dp(104);
            params.columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f);
            params.setMargins(dp(4), dp(4), dp(4), dp(4));
            choices.addView(choice, params);
        }
        close.setOnClickListener(view -> dialog.dismiss());
        dialog.setOnShowListener(ignored -> {
            if (dialog.getWindow() != null) {
                dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            }
        });
        dialog.show();
    }

    private void showDownloadScreen() {
        saveCurrentProgress();
        releaseViewer();
        currentScreen = Screen.DOWNLOAD;
        currentSeries = null;
        currentIndex = -1;
        getWindow().setStatusBarColor(INK);
        getWindow().setNavigationBarColor(INK);
        setLightSystemBarIcons(false);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(INK);
        root.setFitsSystemWindows(true);

        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(10), dp(5), dp(12), dp(5));
        Button back = toolbarButton("‹ 보관함");
        back.setOnClickListener(view -> showLibrary());
        TextView title = label("웹툰·소설 다운로드", 17, Color.WHITE, Typeface.BOLD);
        title.setPadding(dp(8), 0, 0, 0);
        header.addView(back, new LinearLayout.LayoutParams(dp(92), dp(40)));
        header.addView(title, new LinearLayout.LayoutParams(0, dp(40), 1f));

        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(10), dp(7), dp(10), dp(8));
        form.setBackgroundColor(PAPER);

        downloadUrlInput = new EditText(this);
        downloadUrlInput.setSingleLine(true);
        downloadUrlInput.setText(preferences.getString(KEY_DOWNLOAD_URL,
                "https://sbxh9.com/webtoon/849149/nv-849149-1"));
        downloadUrlInput.setHint("작품 또는 회차 URL");
        downloadUrlInput.setTextSize(12);
        downloadUrlInput.setPadding(dp(9), 0, dp(9), 0);
        downloadUrlInput.setBackground(roundStroke(Color.WHITE, LINE, 1, 8));

        LinearLayout range = new LinearLayout(this);
        range.setGravity(Gravity.CENTER_VERTICAL);
        downloadStartInput = new EditText(this);
        downloadStartInput.setSingleLine(true);
        downloadStartInput.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        downloadStartInput.setHint("시작 회차");
        downloadStartInput.setText("1");
        downloadStartInput.setTextSize(12);
        downloadStartInput.setPadding(dp(8), 0, dp(8), 0);
        downloadStartInput.setBackground(roundStroke(Color.WHITE, LINE, 1, 8));
        TextView rangeSeparator = label("~", 13, MUTED, Typeface.BOLD);
        rangeSeparator.setGravity(Gravity.CENTER);
        downloadEndInput = new EditText(this);
        downloadEndInput.setSingleLine(true);
        downloadEndInput.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        downloadEndInput.setHint("종료 회차");
        downloadEndInput.setText("1");
        downloadEndInput.setTextSize(12);
        downloadEndInput.setPadding(dp(8), 0, dp(8), 0);
        downloadEndInput.setBackground(roundStroke(Color.WHITE, LINE, 1, 8));
        downloadUntilFinal = new CheckBox(this);
        downloadUntilFinal.setText("최종 회차까지");
        downloadUntilFinal.setTextSize(11);
        downloadUntilFinal.setButtonTintList(android.content.res.ColorStateList.valueOf(ACCENT));
        downloadUntilFinal.setPadding(0, 0, 0, 0);
        downloadUntilFinal.setTextColor(TEXT);
        downloadUntilFinal.setOnCheckedChangeListener((button, checked) ->
                downloadEndInput.setEnabled(!checked));
        range.addView(downloadStartInput, new LinearLayout.LayoutParams(0, dp(36), 1f));
        range.addView(rangeSeparator, new LinearLayout.LayoutParams(dp(22), dp(36)));
        range.addView(downloadEndInput, new LinearLayout.LayoutParams(0, dp(36), 1f));
        LinearLayout.LayoutParams finalParams = new LinearLayout.LayoutParams(dp(112), dp(36));
        finalParams.setMargins(dp(5), 0, 0, 0);
        range.addView(downloadUntilFinal, finalParams);

        LinearLayout actions = new LinearLayout(this);
        Button open = primaryButton("페이지 열기");
        Button start = primaryButton("접속 확인 · 시작");
        open.setOnClickListener(view -> openDownloadPage());
        start.setOnClickListener(view -> startDownloadFromWebView());
        open.setTextSize(12);
        start.setTextSize(12);
        actions.addView(open, new LinearLayout.LayoutParams(0, dp(40), 1f));
        LinearLayout.LayoutParams startParams = new LinearLayout.LayoutParams(0, dp(40), 1f);
        startParams.setMargins(dp(6), 0, 0, 0);
        actions.addView(start, startParams);

        LinearLayout secondary = new LinearLayout(this);
        Button resume = toolbarButton("마지막 작업 재개");
        Button cancel = toolbarButton("다운로드 중지");
        resume.setTextSize(11);
        cancel.setTextSize(11);
        resume.setOnClickListener(view -> resumeLastDownload());
        cancel.setOnClickListener(view -> {
            stopService(new Intent(this, MobileCrawlerService.class));
            if (downloadStatus != null) downloadStatus.setText("다운로드를 중지했습니다.");
        });
        secondary.addView(resume, new LinearLayout.LayoutParams(0, dp(34), 1f));
        LinearLayout.LayoutParams cancelParams = new LinearLayout.LayoutParams(0, dp(34), 1f);
        cancelParams.setMargins(dp(6), 0, 0, 0);
        secondary.addView(cancel, cancelParams);

        downloadStatus = label("6개 병렬 · WebP 82 · 페이지를 확인한 뒤 시작하세요.", 10, MUTED, Typeface.NORMAL);
        downloadStatus.setPadding(dp(2), dp(4), dp(2), dp(2));
        downloadProgress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        downloadProgress.setMax(1);
        downloadProgress.setProgressTintList(android.content.res.ColorStateList.valueOf(ACCENT));

        form.addView(downloadUrlInput, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(38)));
        LinearLayout.LayoutParams rangeParams = matchWrap(); rangeParams.setMargins(0, dp(5), 0, 0);
        form.addView(range, rangeParams);
        LinearLayout.LayoutParams actionsParams = matchWrap(); actionsParams.setMargins(0, dp(5), 0, 0);
        form.addView(actions, actionsParams);
        LinearLayout.LayoutParams secondaryParams = matchWrap(); secondaryParams.setMargins(0, dp(4), 0, 0);
        form.addView(secondary, secondaryParams);
        form.addView(downloadStatus, matchWrap());
        form.addView(downloadProgress, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(5)));

        downloadWebView = new WebView(this);
        WebSettings webSettings = downloadWebView.getSettings();
        webSettings.setJavaScriptEnabled(true);
        webSettings.setDomStorageEnabled(true);
        webSettings.setLoadsImagesAutomatically(true);
        webSettings.setUserAgentString(webSettings.getUserAgentString());
        CookieManager.getInstance().setAcceptCookie(true);
        CookieManager.getInstance().setAcceptThirdPartyCookies(downloadWebView, true);
        downloadWebView.addJavascriptInterface(new DownloadUrlBridge(), "LongtoonUrlBridge");
        downloadWebView.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                syncDownloadUrl(request.getUrl().toString());
                return false;
            }

            @Override public boolean shouldOverrideUrlLoading(WebView view, String url) {
                syncDownloadUrl(url);
                return false;
            }

            @Override public void onPageStarted(WebView view, String url, Bitmap favicon) {
                syncDownloadUrl(url);
            }

            @Override public void doUpdateVisitedHistory(WebView view, String url, boolean isReload) {
                syncDownloadUrl(url);
            }

            @Override public void onPageFinished(WebView view, String url) {
                syncDownloadUrl(url);
                String previous = lastDownloadResult();
                if (downloadStatus != null) downloadStatus.setText(previous == null
                        ? "페이지가 열렸습니다. 웹툰 이미지 또는 소설 본문이 보이면 시작하세요." : previous);
                view.evaluateJavascript("(() => {if(window.__longtoonUrlSync)return;window.__longtoonUrlSync=true;"
                        + "const send=()=>{try{LongtoonUrlBridge.update(location.href)}catch(e){}};"
                        + "for(const n of ['pushState','replaceState']){const o=history[n];history[n]=function(){const r=o.apply(this,arguments);send();return r;}}"
                        + "addEventListener('popstate',send);addEventListener('hashchange',send);setInterval(send,1000);send();})()", null);
                if (downloadStartInput != null && downloadEndInput != null
                        && (downloadStartInput.getText().toString().trim().isEmpty()
                        || "1".equals(downloadStartInput.getText().toString().trim()))
                        && (downloadEndInput.getText().toString().trim().isEmpty()
                        || "1".equals(downloadEndInput.getText().toString().trim()))) {
                    String episodeScript = "(() => {const p=location.pathname;"
                            + "if(/^\\/webtoon\\/\\d+\\/?$/.test(p))return '';"
                            + "const s=[document.title,...document.querySelectorAll('main strong,h1')].map(x=>typeof x==='string'?x:(x.textContent||'')).find(x=>/\\d+\\s*화/.test(x));"
                            + "const m=(s||'').match(/(\\d+)\\s*화/);return m?m[1]:'';})()";
                    view.evaluateJavascript(episodeScript, encoded -> {
                        try {
                            String value = new JSONArray("[" + encoded + "]").getString(0);
                            if (!value.isEmpty()) {
                                if (downloadStartInput != null) downloadStartInput.setText(value);
                                if (downloadEndInput != null) downloadEndInput.setText(value);
                            }
                        } catch (Exception ignored) {
                        }
                    });
                }
            }
        });

        root.addView(header, matchWrap());
        root.addView(downloadWebView, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        root.addView(form, matchWrap());
        setContentView(root);
        openDownloadPage();
    }

    private void openDownloadPage() {
        if (downloadWebView == null || downloadUrlInput == null) return;
        String url = downloadUrlInput.getText().toString().trim();
        if (!url.startsWith("https://") && !url.startsWith("http://")) {
            Toast.makeText(this, "올바른 회차 URL을 입력하세요.", Toast.LENGTH_LONG).show();
            return;
        }
        preferences.edit().putString(KEY_DOWNLOAD_URL, url).apply();
        downloadStatus.setText("페이지를 여는 중입니다…");
        downloadWebView.loadUrl(url);
    }

    private void syncDownloadUrl(String url) {
        if (url == null || (!url.startsWith("https://") && !url.startsWith("http://"))) return;
        runOnUiThread(() -> {
            if (downloadUrlInput != null && !url.equals(downloadUrlInput.getText().toString())) {
                downloadUrlInput.setText(url);
                downloadUrlInput.setSelection(url.length());
            }
            preferences.edit().putString(KEY_DOWNLOAD_URL, url).apply();
        });
    }

    private final class DownloadUrlBridge {
        @JavascriptInterface
        public void update(String url) {
            syncDownloadUrl(url);
        }
    }

    private void startDownloadFromWebView() {
        if (downloadWebView == null) return;
        String actualUrl = downloadWebView.getUrl();
        if (actualUrl == null || (!actualUrl.contains("/webtoon/") && !actualUrl.contains("/novel/"))) {
            Toast.makeText(this, "먼저 시작 회차 페이지를 여세요.", Toast.LENGTH_LONG).show();
            return;
        }
        boolean untilFinal = downloadUntilFinal != null && downloadUntilFinal.isChecked();
        int startEpisode;
        try { startEpisode = Integer.parseInt(downloadStartInput.getText().toString().trim()); }
        catch (Exception error) {
            Toast.makeText(this, "시작 회차를 숫자로 입력하세요.", Toast.LENGTH_LONG).show();
            return;
        }
        if (startEpisode <= 0) {
            Toast.makeText(this, "시작 회차는 1 이상이어야 합니다.", Toast.LENGTH_LONG).show();
            return;
        }
        int endEpisode = 0;
        if (!untilFinal) {
            try { endEpisode = Integer.parseInt(downloadEndInput.getText().toString().trim()); }
            catch (Exception error) {
                Toast.makeText(this, "마지막 회차를 숫자로 입력하세요.", Toast.LENGTH_LONG).show();
                return;
            }
            if (endEpisode < startEpisode) {
                Toast.makeText(this, "종료 회차는 시작 회차 이상이어야 합니다.", Toast.LENGTH_LONG).show();
                return;
            }
        }
        final int requestedStart = startEpisode;
        final int requestedEnd = endEpisode;
        final String pageUrl = actualUrl;
        String script = "(() => {const nx=[...document.querySelectorAll('a')].find(x=>(x.textContent||'').replace(/\\s/g,'').includes('다음화'));"
                + "if(location.pathname.includes('/novel/')){"
                + "const label=[...document.querySelectorAll('main strong')].map(x=>x.textContent||'').find(x=>/\\d+\\s*화/.test(x))||'';"
                + "const em=label.match(/(\\d+)/);const links=[...document.querySelectorAll('main a')];"
                + "const work=links.find(x=>/^\\/novel\\/\\d+\\/?$/.test(new URL(x.href,location.href).pathname));"
                + "return JSON.stringify({kind:'novel',title:document.title,seriesTitle:work?(work.textContent||'').trim():'',"
                + "chapterTitle:(document.querySelector('main h1')?.textContent||'').trim(),episode:em?+em[1]:0,"
                + "novelText:window.__novelTTSText||'',captchaToken:sessionStorage.getItem('novelCaptchaToken')||'',nextUrl:nx?nx.href:null});}"
                + "const wm=location.pathname.match(/^\\/webtoon\\/(\\d+)/);const wid=wm?wm[1]:'';"
                + "const label=[document.title,...document.querySelectorAll('main strong,h1')].map(x=>typeof x==='string'?x:(x.textContent||'')).find(x=>/\\d+\\s*화/.test(x))||'';"
                + "const em=label.match(/(\\d+)\\s*화/);const seenEp=new Set(),episodes=[];"
                + "[...document.querySelectorAll('a[href]')].forEach(x=>{try{const u=new URL(x.href,location.href);"
                + "if(!wid||!u.pathname.startsWith('/webtoon/'+wid+'/'))return;const t=(x.innerText||x.textContent||'').trim();"
                + "const m=t.match(/(\\d+)\\s*화/)||t.match(/^\\s*(\\d+)(?:\\D|$)/);if(!m)return;const no=+m[1];"
                + "if(no>0&&!seenEp.has(no)){seenEp.add(no);episodes.push({episode:no,url:u.href});}}catch(e){}});"
                + "episodes.sort((a,b)=>a.episode-b.episode);"
                + "const h1=(document.querySelector('h1')?.textContent||'').trim();const ogt=document.querySelector('meta[property=\"og:title\"]')?.content||'';"
                + "const para=[...document.querySelectorAll('p')].map(x=>(x.innerText||x.textContent||'').trim()).sort((a,b)=>b.length-a.length)[0]||'';"
                + "const desc=para||(document.querySelector('meta[property=\"og:description\"],meta[name=\"description\"]')?.content||'');"
                + "const cover=document.querySelector('meta[property=\"og:image\"]')?.content||'';"
                + "const a=[...document.querySelectorAll('img.viewer-ratio-img,img[alt^=page]')];"
                + "const s=new Set(),images=[];a.forEach((n,i)=>{const u=n.currentSrc||n.src||n.dataset.src||n.dataset.original;"
                + "if(u&&!s.has(u)){s.add(u);const m=(n.alt||'').match(/(\\d+)/);images.push({page:m?+m[1]:i+1,url:u});}});"
                + "return JSON.stringify({kind:'webtoon',title:document.title,seriesTitle:h1||(ogt.split(' - ')[0]||''),episode:em?+em[1]:0,"
                + "description:desc.trim(),coverUrl:cover,episodes:episodes,images:images,nextUrl:nx?nx.href:null});})()";
        downloadStatus.setText("회차 내용과 다음 회차를 확인 중입니다…");
        downloadWebView.evaluateJavascript(script, encoded -> {
            try {
                String json = new JSONArray("[" + encoded + "]").getString(0);
                JSONObject page = new JSONObject(json);
                boolean novel = "novel".equals(page.optString("kind"));
                if (novel) {
                    if (page.optInt("episode", 0) <= 0 || page.optString("novelText", "").trim().isEmpty()) {
                        throw new Exception("소설 본문이 아직 준비되지 않았습니다.");
                    }
                } else if ((page.optJSONArray("images") == null || page.optJSONArray("images").length() == 0)
                        && (page.optJSONArray("episodes") == null || page.optJSONArray("episodes").length() == 0)) {
                    throw new Exception("웹툰 회차 목록 또는 이미지를 찾지 못했습니다.");
                }
                Intent service = createCrawlerIntent(pageUrl, requestedStart, requestedEnd, untilFinal,
                        CookieManager.getInstance().getCookie(pageUrl),
                        buildCookieJar(page, pageUrl),
                        downloadWebView.getSettings().getUserAgentString(), json);
                startCrawlerService(service);
                preferences.edit().putString(KEY_DOWNLOAD_URL, pageUrl).apply();
                downloadStatus.setText((novel ? "소설" : "웹툰") + " 백그라운드 다운로드를 시작했습니다. 화면을 꺼도 계속됩니다.");
            } catch (Exception error) {
                downloadStatus.setText("내용을 찾지 못했습니다. 소설은 본문/확인 화면이 끝까지 열린 뒤 다시 시작하세요.");
                Toast.makeText(this, "회차 내용 확인에 실패했습니다.", Toast.LENGTH_LONG).show();
            }
        });
    }

    private Intent createCrawlerIntent(String startUrl, int startEpisode, int endEpisode, boolean untilFinal,
                                       String cookie, String cookieJar,
                                       String userAgent, String firstPage) {
        return new Intent(this, MobileCrawlerService.class)
                .putExtra(MobileCrawlerService.EXTRA_START_URL, startUrl)
                .putExtra(MobileCrawlerService.EXTRA_START_EPISODE, startEpisode)
                .putExtra(MobileCrawlerService.EXTRA_END_EPISODE, endEpisode)
                .putExtra(MobileCrawlerService.EXTRA_UNTIL_FINAL, untilFinal)
                .putExtra(MobileCrawlerService.EXTRA_COOKIE, cookie == null ? "" : cookie)
                .putExtra(MobileCrawlerService.EXTRA_COOKIE_JAR, cookieJar == null ? "" : cookieJar)
                .putExtra(MobileCrawlerService.EXTRA_USER_AGENT, userAgent == null ? "" : userAgent)
                .putExtra(MobileCrawlerService.EXTRA_FIRST_PAGE, firstPage == null ? "" : firstPage);
    }

    private String buildCookieJar(JSONObject page, String pageUrl) {
        JSONObject jar = new JSONObject();
        try {
            JSONArray images = page.optJSONArray("images");
            List<String> urls = new ArrayList<>();
            urls.add(pageUrl);
            if (images != null) {
                for (int index = 0; index < images.length(); index++) {
                    urls.add(images.getJSONObject(index).optString("url", ""));
                }
            }
            for (String value : urls) {
                if (value.isEmpty()) continue;
                URL url = new URL(new URL(pageUrl), value);
                String cookie = CookieManager.getInstance().getCookie(url.toString());
                if (cookie != null && !cookie.isEmpty()) jar.put(url.getHost().toLowerCase(Locale.ROOT), cookie);
            }
        } catch (Exception ignored) {
        }
        return jar.toString();
    }

    private void startCrawlerService(Intent service) {
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 7002);
        }
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(service); else startService(service);
        if (downloadProgress != null) downloadProgress.setIndeterminate(true);
    }

    private void resumeLastDownload() {
        File job = new File(new File(getFilesDir(), "mobile_jobs"), "last.properties");
        if (!job.isFile()) {
            Toast.makeText(this, "재개할 작업이 없습니다.", Toast.LENGTH_SHORT).show();
            return;
        }
        try (FileInputStream input = new FileInputStream(job)) {
            Properties p = new Properties(); p.load(input);
            String resumeUrl = p.getProperty("resumeUrl", p.getProperty("startUrl", ""));
            int resumeEpisode = Integer.parseInt(p.getProperty("resumeEpisode",
                    p.getProperty("startEpisode", "1")));
            int endEpisode = Integer.parseInt(p.getProperty("endEpisode", "0"));
            boolean untilFinal = Boolean.parseBoolean(p.getProperty("untilFinal", "false"));
            if (downloadUrlInput != null) downloadUrlInput.setText(resumeUrl);
            if (downloadStartInput != null) downloadStartInput.setText(String.valueOf(resumeEpisode));
            if (downloadEndInput != null && endEpisode > 0) downloadEndInput.setText(String.valueOf(endEpisode));
            if (downloadUntilFinal != null) downloadUntilFinal.setChecked(untilFinal);
            preferences.edit().putString(KEY_DOWNLOAD_URL, resumeUrl).apply();
            if (downloadWebView != null) downloadWebView.loadUrl(resumeUrl);
            if (downloadStatus != null) {
                downloadStatus.setText("중단된 " + resumeEpisode + "화를 열었습니다. 사람 확인이 나오면 퍼즐 완료 후 시작을 누르세요.");
            }
        } catch (Exception error) {
            Toast.makeText(this, "마지막 작업 정보를 읽지 못했습니다.", Toast.LENGTH_LONG).show();
        }
    }

    private String lastDownloadResult() {
        File job = new File(new File(getFilesDir(), "mobile_jobs"), "last.properties");
        if (!job.isFile()) return null;
        try (FileInputStream input = new FileInputStream(job)) {
            Properties p = new Properties(); p.load(input);
            String status = p.getProperty("status", "");
            if ("error".equals(status)) return "이전 작업 오류: " + p.getProperty("error", "알 수 없는 오류");
            if ("complete".equals(status)) return "이전 다운로드가 완료되었습니다.";
            if ("cancelled".equals(status)) return "이전 다운로드가 중지되었습니다. 재개할 수 있습니다.";
        } catch (Exception ignored) {
        }
        return null;
    }

    private void toggleContentMode() {
        currentMode = currentMode == ViewerMode.WEBTOON ? ViewerMode.NOVEL : ViewerMode.WEBTOON;
        preferences.edit().putString(KEY_CONTENT_MODE,
                currentMode == ViewerMode.NOVEL ? "novel" : "webtoon").apply();
        bookmarksOnly = false;
        buildSeries();
        showLibrary();
        Toast.makeText(this, currentMode == ViewerMode.NOVEL
                ? "소설 뷰어로 전환했습니다." : "웹툰 뷰어로 전환했습니다.", Toast.LENGTH_SHORT).show();
    }

    private void showSeries(SeriesGroup series) {
        saveCurrentProgress();
        releaseViewer();
        boolean enteringFromLibrary = currentScreen == Screen.LIBRARY;
        boolean changingSeries = currentSeries == null || !currentSeries.key.equals(series.key);
        if (enteringFromLibrary || changingSeries) seriesBookmarksOnly = false;
        if (seriesBookmarksOnly && bookmarkCount(series) == 0) seriesBookmarksOnly = false;
        UiTheme theme = uiTheme();
        getWindow().setStatusBarColor(theme.chrome);
        getWindow().setNavigationBarColor(theme.chrome);
        setLightSystemBarIcons(theme.lightSystemBars);
        currentScreen = Screen.SERIES;
        currentSeries = series;
        currentIndex = -1;

        FrameLayout shell = new FrameLayout(this);
        shell.addView(new LibraryBackgroundView(this, libraryBackground), matchMatch());

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.TRANSPARENT);
        root.setFitsSystemWindows(true);

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setPadding(dp(wide() ? 30 : 18), dp(14), dp(wide() ? 30 : 18), dp(20));
        header.setBackgroundColor(Color.TRANSPARENT);

        Button back = toolbarButton("‹  작품 목록");
        back.setTextColor(theme.chromeText);
        back.setBackground(roundStroke(theme.card, theme.border, 1, 13));
        back.setOnClickListener(view -> showLibrary());
        header.addView(back, new LinearLayout.LayoutParams(dp(128), dp(44)));

        TextView title = label(series.title, wide() ? 31 : 27, theme.chromeText, Typeface.BOLD);
        title.setPadding(dp(4), dp(16), dp(4), dp(4));
        TextView range = label(seriesRange(series), 14, theme.muted, Typeface.NORMAL);
        range.setPadding(dp(4), 0, dp(4), dp(12));
        header.addView(title);
        header.addView(range);

        ProgressBar readProgress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        readProgress.setMax(Math.max(1, series.episodes.size()));
        readProgress.setProgress(readCount(series));
        readProgress.setProgressTintList(android.content.res.ColorStateList.valueOf(theme.accent));
        readProgress.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(theme.border));
        header.addView(readProgress, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(5)));

        LinearLayout summary = new LinearLayout(this);
        summary.setGravity(Gravity.CENTER_VERTICAL);
        summary.setPadding(dp(wide() ? 32 : 20), dp(13), dp(wide() ? 32 : 20), dp(9));
        summary.setBackgroundColor(Color.TRANSPARENT);
        TextView readLabel = label("✓ 읽음 " + readCount(series) + " / " + series.episodes.size(), 14, theme.status, Typeface.BOLD);
        TextView bookmarkLabel = label("★ 북마크 " + bookmarkCount(series), 14, theme.accent, Typeface.BOLD);
        bookmarkLabel.setGravity(Gravity.END);
        summary.addView(readLabel, new LinearLayout.LayoutParams(0, dp(38), 1f));
        summary.addView(bookmarkLabel, new LinearLayout.LayoutParams(0, dp(38), 1f));

        int lastIndex = lastEpisodeIndex(series);
        LinearLayout quickActions = new LinearLayout(this);
        quickActions.setGravity(Gravity.CENTER_VERTICAL);
        quickActions.setPadding(dp(wide() ? 32 : 18), dp(2), dp(wide() ? 32 : 18), dp(8));

        ImageEntry continueEntry = series.episodes.isEmpty() ? null
                : series.episodes.get(lastIndex >= 0 ? lastIndex : 0);
        String continueText = continueEntry == null ? "▶  회차 없음"
                : lastIndex >= 0 ? "▶  이어보기 · " + episodeShortTitle(continueEntry)
                : "▶  " + episodeShortTitle(continueEntry) + "부터 읽기";
        Button continueButton = toolbarButton(continueText);
        continueButton.setTextColor(Color.WHITE);
        continueButton.setBackground(roundStroke(theme.accent, theme.accent, 1, 13));
        continueButton.setEnabled(continueEntry != null);
        continueButton.setOnClickListener(view -> {
            int index = lastEpisodeIndex(series);
            openEpisode(index >= 0 ? index : 0);
        });

        Button episodeBookmarkFilter = toolbarButton(seriesBookmarksOnly
                ? "☰  전체 회차" : "★  책갈피만 " + bookmarkCount(series));
        episodeBookmarkFilter.setTextColor(theme.cardText);
        episodeBookmarkFilter.setBackground(roundStroke(theme.card, theme.border, 1, 13));
        episodeBookmarkFilter.setEnabled(seriesBookmarksOnly || bookmarkCount(series) > 0);
        episodeBookmarkFilter.setOnClickListener(view -> {
            seriesBookmarksOnly = !seriesBookmarksOnly;
            showSeries(series);
        });

        LinearLayout.LayoutParams quickLeft = new LinearLayout.LayoutParams(0, dp(46), 1.35f);
        quickLeft.setMarginEnd(dp(8));
        quickActions.addView(continueButton, quickLeft);
        quickActions.addView(episodeBookmarkFilter, new LinearLayout.LayoutParams(0, dp(46), 1f));

        visibleEpisodes.clear();
        for (ImageEntry episode : series.episodes) {
            if (!seriesBookmarksOnly || bookmarked(episode)) visibleEpisodes.add(episode);
        }

        episodeGrid = grid();
        episodeGrid.setBackgroundColor(Color.TRANSPARENT);
        episodeGrid.setNumColumns(wide() ? 2 : 1);
        episodeGrid.setAdapter(new EpisodeAdapter(visibleEpisodes));
        episodeGrid.setOnItemClickListener((parent, view, position, id) -> {
            ImageEntry selected = visibleEpisodes.get(position);
            openEpisode(series.episodes.indexOf(selected));
        });

        root.addView(header, matchWrap());
        root.addView(summary, matchWrap());
        root.addView(quickActions, matchWrap());
        root.addView(episodeGrid, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        shell.addView(root, matchMatch());
        setContentView(shell);

        if (!seriesBookmarksOnly && lastIndex >= 0) {
            final int target = lastIndex;
            episodeGrid.post(() -> episodeGrid.setSelection(target));
        }
    }

    private void openEpisode(int index) {
        if (currentSeries == null || index < 0 || index >= currentSeries.episodes.size()) return;
        currentScreen = Screen.VIEWER;
        currentIndex = index;
        ImageEntry entry = currentEntry();
        rememberLastEpisode(currentSeries, entry);
        setRead(entry, true);

        if (entry.novel) {
            openNovelEpisode(entry);
            return;
        }
        if (entry.isPageBundle()) {
            openPageBundleEpisode(entry);
            return;
        }

        autoAdvanceScheduled = false;
        autoAdvanceToken++;
        viewerChromeVisible = true;
        int chrome = darkTheme ? Color.rgb(14, 18, 27) : Color.rgb(250, 249, 246);
        int chromeSoft = darkTheme ? Color.rgb(31, 36, 47) : Color.rgb(235, 232, 225);
        int chromeText = darkTheme ? Color.WHITE : TEXT;
        int chromeMuted = darkTheme ? Color.rgb(157, 163, 176) : MUTED;
        getWindow().setStatusBarColor(chrome);
        getWindow().setNavigationBarColor(chrome);
        setLightSystemBarIcons(!darkTheme);
        viewerRoot = new FrameLayout(this);
        viewerRoot.setBackgroundColor(darkTheme ? Color.rgb(9, 12, 18) : Color.rgb(235, 232, 226));
        viewerRoot.setFitsSystemWindows(true);
        imageView = new LongImageView(this);
        imageView.setViewerTheme(darkTheme);
        float savedProgress = restoreProgress > 0f && entry.uri.toString().equals(restoreEntryUri)
                ? restoreProgress : savedProgress(entry);
        pendingEpisodeProgress = savedProgress;
        restoreProgress = 0f;
        restoreEntryUri = null;
        imageView.setPageScale(viewerScale);
        imageView.setSwipeNavigation(swipeNavigation, swipeThresholdDp());
        imageView.setListener(new LongImageView.Listener() {
            private boolean errorShown;

            @Override
            public void onImageReady(int width, int height) {
                errorShown = false;
                imageView.post(() -> imageView.jumpTo(pendingEpisodeProgress));
            }

            @Override
            public void onImageError(String message) {
                if (!errorShown) {
                    errorShown = true;
                    Toast.makeText(MainActivity.this, message, Toast.LENGTH_LONG).show();
                }
            }

            @Override
            public void onPositionChanged(float progress) {
                handleAutoAdvance(progress);
            }

            @Override
            public void onChromeVisibilityRequested(boolean show) {
                if (show) showViewerChrome(); else hideViewerChrome();
            }

            @Override
            public void onEpisodeSwipe(int direction) {
                if (swipeNavigation) switchEpisode(currentIndex + direction);
            }

            @Override
            public void onSingleTap() {
                if (viewerPanelOverlay != null) closeViewerPanel();
                else if (viewerChromeVisible) hideViewerChrome();
                else showViewerChrome();
            }
        });

        viewerToolbar = new LinearLayout(this);
        viewerToolbar.setGravity(Gravity.CENTER_VERTICAL);
        viewerToolbar.setPadding(dp(wide() ? 20 : 8), dp(4), dp(wide() ? 20 : 8), dp(4));
        viewerToolbar.setBackgroundColor(chrome);
        viewerToolbar.setElevation(dp(8));
        Button back = overlayIconButton("‹", "회차 목록으로 돌아가기", chromeText);
        back.setOnClickListener(view -> showSeries(currentSeries));
        LinearLayout titleBlock = new LinearLayout(this);
        titleBlock.setOrientation(LinearLayout.VERTICAL);
        titleBlock.setGravity(Gravity.CENTER_VERTICAL);
        titleBlock.setPadding(dp(8), 0, dp(8), 0);
        TextView seriesTitle = label(currentSeries.title, 11, chromeMuted, Typeface.BOLD);
        seriesTitle.setSingleLine(true);
        LinearLayout episodeLine = new LinearLayout(this);
        episodeLine.setGravity(Gravity.CENTER_VERTICAL);
        viewerTitle = label(episodeShortTitle(entry), 15, chromeText, Typeface.BOLD);
        viewerTitle.setSingleLine(true);
        viewerProgress = label(episodePositionText(), 11, chromeMuted, Typeface.BOLD);
        viewerProgress.setPadding(dp(9), dp(2), 0, 0);
        episodeLine.addView(viewerTitle, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(26)));
        episodeLine.addView(viewerProgress, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(26)));
        titleBlock.addView(seriesTitle, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(20)));
        titleBlock.addView(episodeLine, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(28)));
        Button settings = overlayIconButton("⚙", "뷰어 설정", chromeText);
        Button list = overlayIconButton("☰", "회차 목록", chromeText);
        settings.setOnClickListener(view -> showSettingsPanel());
        list.setOnClickListener(view -> showEpisodeDrawer());
        viewerToolbar.addView(back, new LinearLayout.LayoutParams(dp(48), dp(56)));
        viewerToolbar.addView(titleBlock, new LinearLayout.LayoutParams(0, dp(56), 1f));
        viewerToolbar.addView(settings, new LinearLayout.LayoutParams(dp(48), dp(56)));
        viewerToolbar.addView(list, new LinearLayout.LayoutParams(dp(48), dp(56)));

        viewerBottomBar = new LinearLayout(this);
        viewerBottomBar.setGravity(Gravity.CENTER);
        viewerBottomBar.setPadding(dp(4), dp(3), dp(4), dp(3));
        viewerBottomBar.setBackground(roundRect(chromeSoft, 14));
        viewerBottomBar.setElevation(dp(12));
        previousButton = viewerBottomButton("‹", "이전화", chromeText);
        viewerBookmarkButton = viewerBottomButton(bookmarked(entry) ? "★" : "▣", "책갈피", chromeText);
        Button bottomList = viewerBottomButton("▦", "목록", chromeText);
        nextButton = viewerBottomButton("›", "다음화", chromeText);
        previousButton.setOnClickListener(view -> switchEpisode(currentIndex - 1));
        viewerBookmarkButton.setOnClickListener(view -> toggleBookmark());
        bottomList.setOnClickListener(view -> showEpisodeDrawer());
        nextButton.setOnClickListener(view -> switchEpisode(currentIndex + 1));
        viewerBottomBar.addView(previousButton, new LinearLayout.LayoutParams(0, dp(64), 1f));
        viewerBottomBar.addView(viewerBookmarkButton, new LinearLayout.LayoutParams(0, dp(64), 1f));
        viewerBottomBar.addView(bottomList, new LinearLayout.LayoutParams(0, dp(64), 1f));
        viewerBottomBar.addView(nextButton, new LinearLayout.LayoutParams(0, dp(64), 1f));
        sidePreviousButton = sideNavigationButton("‹", "이전화", chromeText, chrome);
        sideNextButton = sideNavigationButton("›", "다음화", chromeText, chrome);
        sidePreviousButton.setOnClickListener(view -> switchEpisode(currentIndex - 1));
        sideNextButton.setOnClickListener(view -> switchEpisode(currentIndex + 1));
        viewerRoot.addView(imageView, matchMatch());
        viewerRoot.addView(viewerToolbar, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(64), Gravity.TOP));
        FrameLayout.LayoutParams bottomParams = new FrameLayout.LayoutParams(wide() ? dp(430) : ViewGroup.LayoutParams.MATCH_PARENT, dp(70), Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        bottomParams.setMargins(dp(wide() ? 0 : 8), 0, dp(wide() ? 0 : 8), dp(10));
        viewerRoot.addView(viewerBottomBar, bottomParams);
        int sideWidth = dp(wide() ? 58 : 46);
        int sideHeight = dp(wide() ? 74 : 60);
        FrameLayout.LayoutParams leftParams = new FrameLayout.LayoutParams(sideWidth, sideHeight, Gravity.START | Gravity.CENTER_VERTICAL);
        leftParams.setMargins(dp(wide() ? 24 : 8), 0, 0, 0);
        FrameLayout.LayoutParams rightParams = new FrameLayout.LayoutParams(sideWidth, sideHeight, Gravity.END | Gravity.CENTER_VERTICAL);
        rightParams.setMargins(0, 0, dp(wide() ? 24 : 8), 0);
        viewerRoot.addView(sidePreviousButton, leftParams);
        viewerRoot.addView(sideNextButton, rightParams);
        setContentView(viewerRoot);
        updateNavigationButtons();
        imageView.open(getContentResolver(), entry.uri);
    }

    private void openPageBundleEpisode(ImageEntry entry) {
        autoAdvanceScheduled = false;
        autoAdvanceToken++;
        viewerChromeVisible = true;
        int chrome = darkTheme ? Color.rgb(14, 18, 27) : Color.rgb(250, 249, 246);
        int chromeSoft = darkTheme ? Color.rgb(31, 36, 47) : Color.rgb(235, 232, 225);
        int chromeText = darkTheme ? Color.WHITE : TEXT;
        int chromeMuted = darkTheme ? Color.rgb(157, 163, 176) : MUTED;
        getWindow().setStatusBarColor(chrome);
        getWindow().setNavigationBarColor(chrome);
        setLightSystemBarIcons(!darkTheme);
        viewerRoot = new FrameLayout(this);
        viewerRoot.setBackgroundColor(darkTheme ? Color.rgb(9, 12, 18) : Color.rgb(235, 232, 226));
        viewerRoot.setFitsSystemWindows(true);

        pageStripView = new PageStripView(this);
        pageStripView.setViewerTheme(darkTheme);
        pageStripView.setPageScale(viewerScale);
        float saved = restoreProgress > 0f && entry.uri.toString().equals(restoreEntryUri)
                ? restoreProgress : savedProgress(entry);
        pendingEpisodeProgress = saved;
        restoreProgress = 0f;
        restoreEntryUri = null;
        pageStripView.setListener(new PageStripView.Listener() {
            private boolean errorShown;
            @Override public void onReady(int pageCount, int totalHeight) {
                errorShown = false;
                pageStripView.post(() -> restorePageStripProgress(pendingEpisodeProgress));
            }
            @Override public void onError(String message) {
                if (!errorShown) {
                    errorShown = true;
                    Toast.makeText(MainActivity.this, message, Toast.LENGTH_LONG).show();
                }
            }
            @Override public void onProgress(float progress) {
                handleAutoAdvance(progress);
            }
            @Override public void onScrollDirection(int direction) {
                if (direction > 0) hideViewerChrome(); else showViewerChrome();
            }
        });

        viewerToolbar = new LinearLayout(this);
        viewerToolbar.setGravity(Gravity.CENTER_VERTICAL);
        viewerToolbar.setPadding(dp(wide() ? 20 : 8), dp(4), dp(wide() ? 20 : 8), dp(4));
        viewerToolbar.setBackgroundColor(chrome);
        viewerToolbar.setElevation(dp(8));
        Button back = overlayIconButton("‹", "회차 목록으로 돌아가기", chromeText);
        back.setOnClickListener(view -> showSeries(currentSeries));
        LinearLayout titleBlock = new LinearLayout(this);
        titleBlock.setOrientation(LinearLayout.VERTICAL);
        titleBlock.setGravity(Gravity.CENTER_VERTICAL);
        titleBlock.setPadding(dp(8), 0, dp(8), 0);
        TextView seriesTitle = label(currentSeries.title, 11, chromeMuted, Typeface.BOLD);
        seriesTitle.setSingleLine(true);
        LinearLayout episodeLine = new LinearLayout(this);
        episodeLine.setGravity(Gravity.CENTER_VERTICAL);
        viewerTitle = label(episodeShortTitle(entry), 15, chromeText, Typeface.BOLD);
        viewerTitle.setSingleLine(true);
        viewerProgress = label(episodePositionText(), 11, chromeMuted, Typeface.BOLD);
        viewerProgress.setPadding(dp(9), dp(2), 0, 0);
        episodeLine.addView(viewerTitle, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(26)));
        episodeLine.addView(viewerProgress, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(26)));
        titleBlock.addView(seriesTitle, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(20)));
        titleBlock.addView(episodeLine, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(28)));
        Button settings = overlayIconButton("⚙", "뷰어 설정", chromeText);
        Button list = overlayIconButton("☰", "회차 목록", chromeText);
        settings.setOnClickListener(view -> showSettingsPanel());
        list.setOnClickListener(view -> showEpisodeDrawer());
        viewerToolbar.addView(back, new LinearLayout.LayoutParams(dp(48), dp(56)));
        viewerToolbar.addView(titleBlock, new LinearLayout.LayoutParams(0, dp(56), 1f));
        viewerToolbar.addView(settings, new LinearLayout.LayoutParams(dp(48), dp(56)));
        viewerToolbar.addView(list, new LinearLayout.LayoutParams(dp(48), dp(56)));

        viewerBottomBar = new LinearLayout(this);
        viewerBottomBar.setGravity(Gravity.CENTER);
        viewerBottomBar.setPadding(dp(4), dp(3), dp(4), dp(3));
        viewerBottomBar.setBackground(roundRect(chromeSoft, 14));
        viewerBottomBar.setElevation(dp(12));
        previousButton = viewerBottomButton("◀", "이전화", chromeText);
        viewerBookmarkButton = viewerBottomButton(bookmarked(entry) ? "★" : "☆", "책갈피", chromeText);
        Button bottomList = viewerBottomButton("☰", "목록", chromeText);
        nextButton = viewerBottomButton("▶", "다음화", chromeText);
        previousButton.setOnClickListener(view -> switchEpisode(currentIndex - 1));
        viewerBookmarkButton.setOnClickListener(view -> toggleBookmark());
        bottomList.setOnClickListener(view -> showEpisodeDrawer());
        nextButton.setOnClickListener(view -> switchEpisode(currentIndex + 1));
        viewerBottomBar.addView(previousButton, new LinearLayout.LayoutParams(0, dp(64), 1f));
        viewerBottomBar.addView(viewerBookmarkButton, new LinearLayout.LayoutParams(0, dp(64), 1f));
        viewerBottomBar.addView(bottomList, new LinearLayout.LayoutParams(0, dp(64), 1f));
        viewerBottomBar.addView(nextButton, new LinearLayout.LayoutParams(0, dp(64), 1f));
        sidePreviousButton = sideNavigationButton("‹", "이전화", chromeText, chrome);
        sideNextButton = sideNavigationButton("›", "다음화", chromeText, chrome);
        sidePreviousButton.setOnClickListener(view -> switchEpisode(currentIndex - 1));
        sideNextButton.setOnClickListener(view -> switchEpisode(currentIndex + 1));

        viewerRoot.addView(pageStripView, matchMatch());
        viewerRoot.addView(viewerToolbar, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(64), Gravity.TOP));
        FrameLayout.LayoutParams bottomParams = new FrameLayout.LayoutParams(
                wide() ? dp(430) : ViewGroup.LayoutParams.MATCH_PARENT, dp(70),
                Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        bottomParams.setMargins(dp(wide() ? 0 : 8), 0, dp(wide() ? 0 : 8), dp(10));
        viewerRoot.addView(viewerBottomBar, bottomParams);
        int sideWidth = dp(wide() ? 58 : 46);
        int sideHeight = dp(wide() ? 74 : 60);
        FrameLayout.LayoutParams leftParams = new FrameLayout.LayoutParams(
                sideWidth, sideHeight, Gravity.START | Gravity.CENTER_VERTICAL);
        leftParams.setMargins(dp(wide() ? 24 : 8), 0, 0, 0);
        FrameLayout.LayoutParams rightParams = new FrameLayout.LayoutParams(
                sideWidth, sideHeight, Gravity.END | Gravity.CENTER_VERTICAL);
        rightParams.setMargins(0, 0, dp(wide() ? 24 : 8), 0);
        viewerRoot.addView(sidePreviousButton, leftParams);
        viewerRoot.addView(sideNextButton, rightParams);
        setContentView(viewerRoot);
        updateNavigationButtons();
        pageStripView.open(entry.pageBundleDirectory);
    }

    private float pageStripProgress() {
        return pageStripView == null ? 0f : pageStripView.getProgress();
    }

    private void restorePageStripProgress(float progress) {
        if (pageStripView != null) pageStripView.setProgress(progress);
    }

    private void openNovelEpisode(ImageEntry entry) {
        autoAdvanceScheduled = false;
        autoAdvanceToken++;
        viewerChromeVisible = true;
        final boolean showTtsControls = novelTtsEnabled && novelTtsControlsExpanded;
        final int background = darkTheme ? Color.rgb(31, 33, 36) : Color.rgb(246, 244, 239);
        final int surface = darkTheme ? Color.rgb(36, 38, 41) : Color.WHITE;
        final int border = darkTheme ? Color.rgb(61, 64, 69) : Color.rgb(215, 211, 204);
        final int text = darkTheme ? Color.rgb(226, 228, 232) : Color.rgb(39, 41, 46);
        final int muted = darkTheme ? Color.rgb(125, 129, 137) : Color.rgb(118, 116, 112);
        final int controlBackground = darkTheme ? Color.rgb(31, 27, 28) : Color.rgb(242, 239, 234);
        final int red = Color.rgb(187, 4, 10);
        getWindow().setStatusBarColor(surface);
        getWindow().setNavigationBarColor(surface);
        setLightSystemBarIcons(!darkTheme);

        viewerRoot = new FrameLayout(this);
        viewerRoot.setBackgroundColor(background);
        viewerRoot.setFitsSystemWindows(true);

        novelScroll = new ScrollView(this);
        novelScroll.setFillViewport(true);
        novelScroll.setBackgroundColor(background);
        novelScroll.setVerticalScrollBarEnabled(true);
        novelText = label("", novelFontSize, text, Typeface.NORMAL);
        novelText.setLineSpacing(dp(7), 1.32f);
        novelText.setPadding(dp(wide() ? 70 : 25), dp(176), dp(wide() ? 70 : 25),
                dp(showTtsControls ? 156 : 110));
        novelText.setTextIsSelectable(true);
        String novelBody = readNovelText(entry);
        novelTtsFullText = entry.displayName + "\n\n" + novelBody;
        novelText.setText(novelTtsFullText);
        prepareNovelTts(entry, novelBody, entry.displayName.length() + 2);
        novelScroll.addView(novelText, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        viewerToolbar = new LinearLayout(this);
        viewerToolbar.setOrientation(LinearLayout.VERTICAL);
        viewerToolbar.setPadding(dp(wide() ? 28 : 12), dp(8), dp(wide() ? 28 : 12), dp(8));
        viewerToolbar.setBackgroundColor(surface);
        viewerToolbar.setElevation(dp(8));

        LinearLayout topActions = new LinearLayout(this);
        topActions.setGravity(Gravity.CENTER);
        Button list = novelIconButton("☷", "회차 목록", text, border);
        viewerBookmarkButton = novelIconButton(bookmarked(entry) ? "★" : "☆", "책갈피", text, border);
        Button settings = novelIconButton("⚙", "소설 설정", text, border);
        list.setOnClickListener(view -> showEpisodeDrawer());
        viewerBookmarkButton.setOnClickListener(view -> toggleBookmark());
        settings.setOnClickListener(view -> showNovelSettingsPanel());
        Button[] topButtons = {list, viewerBookmarkButton, settings};
        for (int i = 0; i < topButtons.length; i++) {
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, dp(52), 1f);
            if (i > 0) params.setMargins(dp(10), 0, 0, 0);
            topActions.addView(topButtons[i], params);
        }

        LinearLayout fontRow = new LinearLayout(this);
        fontRow.setGravity(Gravity.CENTER);
        LinearLayout fontControl = new LinearLayout(this);
        fontControl.setGravity(Gravity.CENTER);
        fontControl.setPadding(dp(13), 0, dp(8), 0);
        fontControl.setBackground(roundStroke(controlBackground, border, 1, 28));
        TextView fontLabel = label("글자", 13, Color.rgb(150, 164, 184), Typeface.BOLD);
        Button smaller = novelRoundControl("−", text, border, surface);
        novelFontValue = label(novelFontSize + "px", 13, Color.rgb(255, 70, 81), Typeface.BOLD);
        novelFontValue.setGravity(Gravity.CENTER);
        Button larger = novelRoundControl("+", text, border, surface);
        Button reset = novelResetControl("기본", muted, border, surface);
        smaller.setOnClickListener(view -> changeNovelFont(-1));
        larger.setOnClickListener(view -> changeNovelFont(1));
        reset.setOnClickListener(view -> resetNovelFont());
        fontControl.addView(fontLabel, new LinearLayout.LayoutParams(dp(50), dp(42)));
        fontControl.addView(smaller, new LinearLayout.LayoutParams(dp(38), dp(38)));
        fontControl.addView(novelFontValue, new LinearLayout.LayoutParams(dp(58), dp(42)));
        fontControl.addView(larger, new LinearLayout.LayoutParams(dp(38), dp(38)));
        LinearLayout.LayoutParams resetParams = new LinearLayout.LayoutParams(dp(54), dp(38));
        resetParams.setMargins(dp(8), 0, 0, 0);
        fontControl.addView(reset, resetParams);
        fontRow.addView(fontControl, new LinearLayout.LayoutParams(
                wide() ? dp(380) : ViewGroup.LayoutParams.MATCH_PARENT, dp(52)));

        viewerToolbar.addView(topActions, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(52)));
        LinearLayout.LayoutParams fontParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(58));
        fontParams.setMargins(dp(wide() ? 32 : 0), dp(7), dp(wide() ? 32 : 0), 0);
        viewerToolbar.addView(fontRow, fontParams);

        viewerBottomBar = new LinearLayout(this);
        viewerBottomBar.setOrientation(LinearLayout.VERTICAL);
        viewerBottomBar.setGravity(Gravity.CENTER);
        viewerBottomBar.setPadding(dp(8), dp(6), dp(8), dp(6));
        viewerBottomBar.setBackgroundColor(surface);
        viewerBottomBar.setElevation(dp(12));

        LinearLayout ttsRow = new LinearLayout(this);
        ttsRow.setGravity(Gravity.CENTER);
        Button ttsPrevious = novelTopButton("◀", text, border);
        novelTtsPlayButton = novelTopButton("▶", text, border);
        Button ttsStop = novelTopButton("■", text, border);
        Button ttsNext = novelTopButton("▶|", text, border);
        novelTtsRateButton = novelTopButton(ttsRateLabel(), text, border);
        novelTtsVoiceButton = novelTopButton("음성", text, border);
        ttsPrevious.setContentDescription("이전 문장");
        novelTtsPlayButton.setContentDescription("음성 재생 또는 일시정지");
        ttsStop.setContentDescription("음성 정지");
        ttsNext.setContentDescription("다음 문장");
        novelTtsRateButton.setContentDescription("음성 속도");
        novelTtsVoiceButton.setContentDescription("한국어 음성 선택");
        ttsPrevious.setOnClickListener(view -> moveNovelTts(-1));
        novelTtsPlayButton.setOnClickListener(view -> toggleNovelTts());
        ttsStop.setOnClickListener(view -> stopNovelTts(true));
        ttsNext.setOnClickListener(view -> moveNovelTts(1));
        novelTtsRateButton.setOnClickListener(view -> cycleNovelTtsRate());
        novelTtsVoiceButton.setOnClickListener(view -> showNovelTtsVoiceDialog());
        Button[] ttsButtons = {ttsPrevious, novelTtsPlayButton, ttsStop, ttsNext,
                novelTtsRateButton, novelTtsVoiceButton};
        for (int i = 0; i < ttsButtons.length; i++) {
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, dp(40), 1f);
            if (i > 0) params.setMargins(dp(5), 0, 0, 0);
            ttsRow.addView(ttsButtons[i], params);
        }

        LinearLayout navigationRow = new LinearLayout(this);
        navigationRow.setGravity(Gravity.CENTER);
        novelBottomPreviousButton = novelBottomButton("‹ 이전화", false, text, muted, border, red);
        Button bottomList = novelBottomButton("목록", false, text, muted, border, red);
        novelBottomNextButton = novelBottomButton("다음화 ›", true, text, muted, border, red);
        novelBottomPreviousButton.setOnClickListener(view -> switchEpisode(currentIndex - 1));
        bottomList.setOnClickListener(view -> showSeries(currentSeries));
        novelBottomNextButton.setOnClickListener(view -> switchEpisode(currentIndex + 1));
        Button[] bottomButtons = {novelBottomPreviousButton, bottomList, novelBottomNextButton};
        for (int i = 0; i < bottomButtons.length; i++) {
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, dp(48), 1f);
            if (i > 0) params.setMargins(dp(8), 0, 0, 0);
            navigationRow.addView(bottomButtons[i], params);
        }
        if (showTtsControls) {
            viewerBottomBar.addView(ttsRow, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(40)));
        }
        LinearLayout.LayoutParams navigationParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(48));
        navigationParams.setMargins(0, showTtsControls ? dp(5) : 0, 0, 0);
        viewerBottomBar.addView(navigationRow, navigationParams);

        viewerRoot.addView(novelScroll, matchMatch());
        viewerRoot.addView(viewerToolbar, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(142), Gravity.TOP));
        FrameLayout.LayoutParams bottomParams = new FrameLayout.LayoutParams(
                wide() ? dp(620) : ViewGroup.LayoutParams.MATCH_PARENT,
                dp(showTtsControls ? 105 : 60),
                Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        viewerRoot.addView(viewerBottomBar, bottomParams);
        setContentView(viewerRoot);
        updateNavigationButtons();

        float progress = restoreProgress > 0f && entry.uri.toString().equals(restoreEntryUri)
                ? restoreProgress : savedProgress(entry);
        restoreProgress = 0f;
        restoreEntryUri = null;
        novelScroll.post(() -> restoreNovelProgress(progress));
        updateNovelTtsButtons();
        if (novelTtsAutoPlayNext) {
            novelTtsAutoPlayNext = false;
            novelScroll.postDelayed(this::startNovelTts, 220L);
        }
    }

    private String readNovelText(ImageEntry entry) {
        try (InputStream input = getContentResolver().openInputStream(entry.uri);
             BufferedReader reader = new BufferedReader(new InputStreamReader(input, StandardCharsets.UTF_8))) {
            StringBuilder text = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) text.append(line).append('\n');
            String value = text.toString().replace("\ufeff", "").trim();
            int metadataEnd = value.indexOf("\n\n");
            if (metadataEnd > 0) {
                String metadata = value.substring(0, metadataEnd);
                if (metadata.contains("\n출처:")) value = value.substring(metadataEnd + 2).trim();
            }
            return value.isEmpty() ? "본문이 비어 있습니다." : value;
        } catch (Exception error) {
            Toast.makeText(this, "소설 파일을 읽을 수 없습니다.", Toast.LENGTH_LONG).show();
            return "파일을 불러오지 못했습니다.\n\n" + error.getMessage();
        }
    }

    private void initializeNovelTts() {
        novelTts = new TextToSpeech(this, status -> {
            novelTtsInitializationComplete = true;
            if (status != TextToSpeech.SUCCESS || novelTts == null) {
                novelTtsReady = false;
                novelTtsPendingPlay = false;
                runOnUiThread(this::updateNovelTtsButtons);
                return;
            }
            novelTts.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build());
            int language = novelTts.setLanguage(Locale.KOREAN);
            novelTtsReady = language != TextToSpeech.LANG_MISSING_DATA
                    && language != TextToSpeech.LANG_NOT_SUPPORTED;
            String savedVoice = preferences.getString(KEY_TTS_VOICE, "");
            if (novelTtsReady && !savedVoice.isEmpty()) {
                for (Voice voice : novelTts.getVoices()) {
                    if (savedVoice.equals(voice.getName())) {
                        novelTts.setVoice(voice);
                        break;
                    }
                }
            }
            novelTts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                @Override public void onStart(String utteranceId) {
                }

                @Override public void onDone(String utteranceId) {
                    runOnUiThread(() -> finishNovelTtsSegment(utteranceId));
                }

                @Override public void onError(String utteranceId) {
                    runOnUiThread(() -> {
                        if (!utteranceId.equals(activeTtsUtterance)) return;
                        novelTtsPlaying = false;
                        updateNovelTtsButtons();
                        Toast.makeText(MainActivity.this, "음성 재생 중 오류가 발생했습니다.", Toast.LENGTH_LONG).show();
                    });
                }
            });
            if (novelTtsPendingPlay) {
                novelTtsPendingPlay = false;
                runOnUiThread(this::startNovelTts);
            }
        });
    }

    private void prepareNovelTts(ImageEntry entry, String body, int prefixLength) {
        novelTtsSegments.clear();
        novelTtsEntryKey = "novel_tts_position_" + Integer.toHexString(entry.uri.toString().hashCode());
        BreakIterator iterator = BreakIterator.getSentenceInstance(Locale.KOREAN);
        iterator.setText(body);
        int start = iterator.first();
        for (int end = iterator.next(); end != BreakIterator.DONE; start = end, end = iterator.next()) {
            addNovelTtsSegment(body, start, end, prefixLength);
        }
        if (novelTtsSegments.isEmpty() && !body.trim().isEmpty()) {
            addNovelTtsSegment(body, 0, body.length(), prefixLength);
        }
        groupNovelTtsSegmentsForPauseMode();
        novelTtsIndex = Math.max(0, Math.min(novelTtsSegments.size() - 1,
                preferences.getInt(novelTtsEntryKey, 0)));
    }

    private void addNovelTtsSegment(String body, int rawStart, int rawEnd, int prefixLength) {
        int start = rawStart;
        int end = rawEnd;
        while (start < end && Character.isWhitespace(body.charAt(start))) start++;
        while (end > start && Character.isWhitespace(body.charAt(end - 1))) end--;
        while (end - start > 3000) {
            int split = Math.min(end, start + 3000);
            int space = body.lastIndexOf(' ', split);
            if (space > start + 1200) split = space;
            String value = normalizeNovelTtsText(body.substring(start, split));
            if (!value.isEmpty()) novelTtsSegments.add(new TtsSegment(value,
                    prefixLength + start, prefixLength + split));
            start = split;
            while (start < end && Character.isWhitespace(body.charAt(start))) start++;
        }
        if (end > start) {
            String value = normalizeNovelTtsText(body.substring(start, end));
            if (!value.isEmpty()) novelTtsSegments.add(new TtsSegment(value,
                    prefixLength + start, prefixLength + end));
        }
    }

    private String normalizeNovelTtsText(String value) {
        return value.replaceAll("[\\r\\n\\t\\f\\u00A0\\u3000 ]+", " ").trim();
    }

    private void groupNovelTtsSegmentsForPauseMode() {
        if (novelTtsPauseMode >= 2 || novelTtsSegments.size() < 2) return;
        int maximumCharacters = novelTtsPauseMode == 0 ? 900 : 360;
        int maximumSentences = novelTtsPauseMode == 0 ? 6 : 2;
        List<TtsSegment> original = new ArrayList<>(novelTtsSegments);
        List<TtsSegment> grouped = new ArrayList<>();
        StringBuilder spoken = new StringBuilder();
        int groupStart = -1;
        int groupEnd = -1;
        int sentenceCount = 0;
        for (TtsSegment segment : original) {
            int combinedLength = spoken.length() + (spoken.length() == 0 ? 0 : 1)
                    + segment.text.length();
            if (spoken.length() > 0 && (combinedLength > maximumCharacters
                    || sentenceCount >= maximumSentences)) {
                grouped.add(new TtsSegment(spoken.toString(), groupStart, groupEnd));
                spoken.setLength(0);
                groupStart = -1;
                sentenceCount = 0;
            }
            if (spoken.length() > 0) spoken.append(' ');
            spoken.append(segment.text);
            if (groupStart < 0) groupStart = segment.start;
            groupEnd = segment.end;
            sentenceCount++;
        }
        if (spoken.length() > 0) {
            grouped.add(new TtsSegment(spoken.toString(), groupStart, groupEnd));
        }
        novelTtsSegments.clear();
        novelTtsSegments.addAll(grouped);
    }

    private void toggleNovelTts() {
        if (novelTtsPlaying) {
            novelTtsPlaying = false;
            novelTtsPendingPlay = false;
            novelTtsSession++;
            activeTtsUtterance = "";
            if (novelTts != null) novelTts.stop();
            updateNovelTtsButtons();
        } else {
            startNovelTts();
        }
    }

    private void startNovelTts() {
        if (!novelTtsEnabled) {
            Toast.makeText(this, "소설 설정에서 TTS 기능을 켜주세요.", Toast.LENGTH_SHORT).show();
            return;
        }
        if (novelTtsSegments.isEmpty()) {
            Toast.makeText(this, "읽을 소설 본문이 없습니다.", Toast.LENGTH_SHORT).show();
            return;
        }
        if (!novelTtsReady || novelTts == null) {
            novelTtsPendingPlay = !novelTtsInitializationComplete;
            Toast.makeText(this, novelTtsInitializationComplete
                            ? "한국어 TTS 음성 엔진이 설치되어 있지 않습니다."
                            : "한국어 음성 엔진을 준비하는 중입니다.",
                    Toast.LENGTH_LONG).show();
            return;
        }
        if (novelTtsIndex >= novelTtsSegments.size()) novelTtsIndex = 0;
        novelTtsPlaying = true;
        speakCurrentNovelTtsSegment();
    }

    private void speakCurrentNovelTtsSegment() {
        if (!novelTtsPlaying || novelTts == null || novelTtsIndex < 0
                || novelTtsIndex >= novelTtsSegments.size()) return;
        TtsSegment segment = novelTtsSegments.get(novelTtsIndex);
        novelTts.setSpeechRate(novelTtsRate);
        novelTts.setPitch(novelTtsPitch);
        activeTtsUtterance = "novel-" + (++novelTtsSession) + "-" + novelTtsIndex;
        highlightNovelTtsSegment(false);
        preferences.edit().putInt(novelTtsEntryKey, novelTtsIndex).apply();
        int result = novelTts.speak(segment.text, TextToSpeech.QUEUE_FLUSH, null, activeTtsUtterance);
        if (result == TextToSpeech.ERROR) {
            novelTtsPlaying = false;
            updateNovelTtsButtons();
            Toast.makeText(this, "선택한 음성으로 재생할 수 없습니다.", Toast.LENGTH_LONG).show();
            return;
        }
        updateNovelTtsButtons();
    }

    private void finishNovelTtsSegment(String utteranceId) {
        if (!novelTtsPlaying || !utteranceId.equals(activeTtsUtterance)) return;
        novelTtsIndex++;
        if (novelTtsIndex < novelTtsSegments.size()) {
            speakCurrentNovelTtsSegment();
            return;
        }
        preferences.edit().putInt(novelTtsEntryKey, 0).apply();
        novelTtsPlaying = false;
        activeTtsUtterance = "";
        updateNovelTtsButtons();
        if (currentSeries != null && currentIndex >= 0
                && currentIndex + 1 < currentSeries.episodes.size()
                && currentSeries.episodes.get(currentIndex + 1).novel) {
            novelTtsAutoPlayNext = true;
            switchEpisode(currentIndex + 1);
        } else {
            novelTtsIndex = Math.max(0, novelTtsSegments.size() - 1);
            highlightNovelTtsSegment(false);
            Toast.makeText(this, "마지막 회차까지 모두 읽었습니다.", Toast.LENGTH_SHORT).show();
        }
    }

    private void moveNovelTts(int direction) {
        if (novelTtsSegments.isEmpty()) return;
        novelTtsIndex = Math.max(0, Math.min(novelTtsSegments.size() - 1,
                novelTtsIndex + direction));
        preferences.edit().putInt(novelTtsEntryKey, novelTtsIndex).apply();
        if (novelTtsPlaying) speakCurrentNovelTtsSegment();
        else highlightNovelTtsSegment(false);
    }

    private void stopNovelTts(boolean clearHighlight) {
        novelTtsPendingPlay = false;
        novelTtsPlaying = false;
        novelTtsSession++;
        activeTtsUtterance = "";
        if (novelTts != null) novelTts.stop();
        if (clearHighlight && novelText != null) novelText.setText(novelTtsFullText);
        updateNovelTtsButtons();
    }

    private void highlightNovelTtsSegment(boolean clear) {
        if (novelText == null || novelTtsFullText.isEmpty()) return;
        if (clear || novelTtsSegments.isEmpty()) {
            novelText.setText(novelTtsFullText);
            return;
        }
        TtsSegment segment = novelTtsSegments.get(Math.max(0,
                Math.min(novelTtsIndex, novelTtsSegments.size() - 1)));
        SpannableString highlighted = new SpannableString(novelTtsFullText);
        highlighted.setSpan(new BackgroundColorSpan(darkTheme
                        ? Color.rgb(82, 67, 25) : Color.rgb(255, 235, 148)),
                segment.start, segment.end, SpannableString.SPAN_EXCLUSIVE_EXCLUSIVE);
        novelText.setText(highlighted);
        novelText.post(() -> {
            if (novelText == null || novelScroll == null || novelText.getLayout() == null) return;
            int line = novelText.getLayout().getLineForOffset(segment.start);
            int y = Math.max(0, novelText.getLayout().getLineTop(line) + novelText.getTop() - dp(220));
            novelScroll.smoothScrollTo(0, y);
        });
    }

    private void cycleNovelTtsRate() {
        float[] rates = {0.8f, 1f, 1.2f, 1.5f, 2f};
        int closest = 0;
        for (int i = 0; i < rates.length; i++) {
            if (Math.abs(rates[i] - novelTtsRate) < 0.05f) { closest = i; break; }
        }
        novelTtsRate = rates[(closest + 1) % rates.length];
        preferences.edit().putFloat(KEY_TTS_RATE, novelTtsRate).apply();
        if (novelTtsRateButton != null) novelTtsRateButton.setText(ttsRateLabel());
        if (novelTtsPlaying) speakCurrentNovelTtsSegment();
    }

    private String ttsRateLabel() {
        return String.format(Locale.ROOT, "%.1f×", novelTtsRate);
    }

    private void showNovelTtsVoiceDialog() {
        if (!novelTtsReady || novelTts == null || novelTts.getVoices() == null) {
            Toast.makeText(this, "사용 가능한 한국어 음성을 찾는 중입니다.", Toast.LENGTH_SHORT).show();
            return;
        }
        List<Voice> voices = new ArrayList<>();
        for (Voice voice : novelTts.getVoices()) {
            if ("ko".equalsIgnoreCase(voice.getLocale().getLanguage())) voices.add(voice);
        }
        voices.sort((left, right) -> {
            if (left.isNetworkConnectionRequired() != right.isNetworkConnectionRequired()) {
                return left.isNetworkConnectionRequired() ? -1 : 1;
            }
            int quality = Integer.compare(right.getQuality(), left.getQuality());
            return quality != 0 ? quality : left.getName().compareToIgnoreCase(right.getName());
        });
        if (voices.isEmpty()) {
            Toast.makeText(this, "한국어 음성 데이터가 없습니다. 휴대전화 TTS 설정에서 내려받아 주세요.", Toast.LENGTH_LONG).show();
            return;
        }
        String[] labels = new String[voices.size()];
        int selected = 0;
        String current = novelTts.getVoice() == null ? "" : novelTts.getVoice().getName();
        for (int i = 0; i < voices.size(); i++) {
            Voice voice = voices.get(i);
            String source = voice.isNetworkConnectionRequired()
                    ? "온라인 · 자연스러움" : "오프라인";
            String quality = !voice.isNetworkConnectionRequired()
                    && voice.getQuality() >= Voice.QUALITY_HIGH ? " · 고음질" : "";
            labels[i] = "한국어 음성 " + (i + 1) + " · " + source + quality;
            if (voices.get(i).getName().equals(current)) selected = i;
        }
        final int checked = selected;
        new AlertDialog.Builder(this)
                .setTitle("음성 선택")
                .setSingleChoiceItems(labels, checked, (dialog, which) -> {
                    Voice voice = voices.get(which);
                    novelTts.setVoice(voice);
                    preferences.edit().putString(KEY_TTS_VOICE, voice.getName()).apply();
                    dialog.dismiss();
                    if (novelTtsPlaying) speakCurrentNovelTtsSegment();
                    else previewNovelTtsVoice();
                })
                .setNeutralButton("음성 세부 설정", (dialog, which) -> showNovelTtsOutputDialog())
                .setNegativeButton("닫기", null)
                .show();
    }

    private void previewNovelTtsVoice() {
        if (!novelTtsReady || novelTts == null) return;
        novelTts.setSpeechRate(novelTtsRate);
        novelTts.setPitch(novelTtsPitch);
        novelTts.speak("선택한 음성입니다. 편안한 소설 감상을 시작해 보세요.",
                TextToSpeech.QUEUE_FLUSH, null, "novel-voice-preview-" + (++novelTtsSession));
    }

    private void showNovelTtsOutputDialog() {
        String enginePackage = novelTts == null ? "" : novelTts.getDefaultEngine();
        String engine = enginePackage != null && enginePackage.contains("google")
                ? "Google 음성 서비스" : enginePackage == null || enginePackage.isEmpty()
                ? "기본 음성 엔진" : enginePackage;
        String[] options = {
                "말하기 속도 변경 · 현재 " + ttsRateLabel(),
                "음높이 변경 · 현재 " + ttsPitchLabel(),
                "선택한 음성 미리 듣기",
                "속도·음높이를 기본값으로 초기화",
                "휴대전화 음성 데이터 관리 열기"
        };
        new AlertDialog.Builder(this)
                .setTitle("음성 출력 설정\n" + engine + " · 한국어(대한민국)")
                .setItems(options, (dialog, which) -> {
                    if (which == 0) {
                        cycleNovelTtsRate();
                        previewNovelTtsVoice();
                        novelText.postDelayed(this::showNovelTtsOutputDialog, 180L);
                    } else if (which == 1) {
                        cycleNovelTtsPitch();
                        previewNovelTtsVoice();
                        novelText.postDelayed(this::showNovelTtsOutputDialog, 180L);
                    } else if (which == 2) {
                        previewNovelTtsVoice();
                    } else if (which == 3) {
                        novelTtsRate = 1f;
                        novelTtsPitch = 1f;
                        preferences.edit().putFloat(KEY_TTS_RATE, novelTtsRate)
                                .putFloat(KEY_TTS_PITCH, novelTtsPitch).apply();
                        updateNovelTtsButtons();
                        previewNovelTtsVoice();
                    } else {
                        launchSystemTtsSettings();
                    }
                })
                .setNegativeButton("닫기", null)
                .show();
    }

    private void cycleNovelTtsPitch() {
        float[] pitches = {0.86f, 1f, 1.12f};
        int closest = 0;
        for (int i = 0; i < pitches.length; i++) {
            if (Math.abs(pitches[i] - novelTtsPitch) < 0.04f) { closest = i; break; }
        }
        novelTtsPitch = pitches[(closest + 1) % pitches.length];
        preferences.edit().putFloat(KEY_TTS_PITCH, novelTtsPitch).apply();
        if (novelTtsPlaying) speakCurrentNovelTtsSegment();
    }

    private String ttsPitchLabel() {
        return novelTtsPitch < 0.93f ? "차분" : novelTtsPitch > 1.07f ? "밝게" : "자연";
    }

    private void launchSystemTtsSettings() {
        try {
            startActivity(new Intent("com.android.settings.TTS_SETTINGS"));
        } catch (Exception ignored) {
            try {
                startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
            } catch (Exception error) {
                Toast.makeText(this, "휴대전화 설정에서 TTS 또는 텍스트 읽어주기를 열어주세요.",
                        Toast.LENGTH_LONG).show();
            }
        }
    }

    private void updateNovelTtsButtons() {
        if (novelTtsPlayButton != null) novelTtsPlayButton.setText(novelTtsPlaying ? "Ⅱ" : "▶");
        if (novelTtsRateButton != null) novelTtsRateButton.setText(ttsRateLabel());
        if (novelTtsVoiceButton != null) novelTtsVoiceButton.setEnabled(novelTtsReady);
    }

    private void changeNovelFont(int amount) {
        setNovelFontSize(Math.max(12, Math.min(30, novelFontSize + amount)));
    }

    private void resetNovelFont() {
        setNovelFontSize(16);
    }

    private void setNovelFontSize(int size) {
        if (novelText == null) return;
        float progress = novelProgress();
        novelFontSize = size;
        preferences.edit().putInt(KEY_NOVEL_FONT_SIZE, novelFontSize).apply();
        novelText.setTextSize(novelFontSize);
        if (novelFontValue != null) novelFontValue.setText(novelFontSize + "px");
        novelScroll.post(() -> restoreNovelProgress(progress));
    }

    private float novelProgress() {
        if (novelScroll == null || novelScroll.getChildCount() == 0) return 0f;
        int range = Math.max(0, novelScroll.getChildAt(0).getHeight() - novelScroll.getHeight());
        return range == 0 ? 0f : Math.max(0f, Math.min(1f, novelScroll.getScrollY() / (float) range));
    }

    private void restoreNovelProgress(float progress) {
        if (novelScroll == null || novelScroll.getChildCount() == 0) return;
        int range = Math.max(0, novelScroll.getChildAt(0).getHeight() - novelScroll.getHeight());
        novelScroll.scrollTo(0, Math.round(range * Math.max(0f, Math.min(1f, progress))));
    }

    private void switchEpisode(int index) {
        if (currentSeries == null || index < 0 || index >= currentSeries.episodes.size()) return;
        saveCurrentProgress();
        if (currentSeries.episodes.get(index).novel || currentSeries.episodes.get(index).isPageBundle()
                || (currentEntry() != null && currentEntry().isPageBundle())) {
            releaseViewer();
            openEpisode(index);
            return;
        }
        currentIndex = index;
        ImageEntry entry = currentEntry();
        rememberLastEpisode(currentSeries, entry);
        setRead(entry, true);
        autoAdvanceScheduled = false;
        autoAdvanceToken++;
        viewerTitle.setText(episodeShortTitle(entry));
        viewerProgress.setText(episodePositionText());
        viewerBookmarkButton.setText((bookmarked(entry) ? "★" : "▣") + "\n책갈피");
        updateNavigationButtons();
        pendingEpisodeProgress = savedProgress(entry);
        imageView.open(getContentResolver(), entry.uri);
        showViewerChrome();
    }

    private void toggleBookmark() {
        ImageEntry entry = currentEntry();
        if (entry == null) return;
        String id = entry.uri.toString();
        boolean adding = !bookmarkedEntries.contains(id);
        if (adding) bookmarkedEntries.add(id);
        else bookmarkedEntries.remove(id);
        persistSet(KEY_BOOKMARKS, bookmarkedEntries);
        saveCurrentProgress();
        viewerBookmarkButton.setText(entry.novel
                ? (adding ? "★" : "☆")
                : (adding ? "★" : "▣") + "\n책갈피");
        Toast.makeText(this, adding ? "북마크에 저장했습니다." : "북마크를 해제했습니다.", Toast.LENGTH_SHORT).show();
    }

    private void setRead(ImageEntry entry, boolean value) {
        if (entry == null) return;
        String id = entry.uri.toString();
        if (value) readEntries.add(id);
        else readEntries.remove(id);
        persistSet(KEY_READ, readEntries);
    }

    private void saveCurrentProgress() {
        ImageEntry entry = currentEntry();
        if (entry == null) return;
        float progress;
        if (entry.novel) {
            if (novelScroll == null) return;
            progress = novelProgress();
        } else if (entry.isPageBundle()) {
            if (pageStripView == null) return;
            progress = pageStripProgress();
        } else {
            if (imageView == null) return;
            progress = imageView.getProgress();
        }
        preferences.edit().putFloat(progressKey(entry), progress).apply();
        if (progress >= 0.90f) setRead(entry, true);
    }

    private float savedProgress(ImageEntry entry) {
        return preferences.getFloat(progressKey(entry), 0f);
    }

    private String progressKey(ImageEntry entry) {
        return "progress_" + Integer.toHexString(entry.uri.toString().hashCode());
    }

    private void persistSet(String key, Set<String> values) {
        preferences.edit().putStringSet(key, new HashSet<>(values)).apply();
    }

    private float clampViewerScale(float value) {
        return Math.max(0.6f, Math.min(1.4f, value));
    }

    private int scaleToImageFit(float scale) {
        if (scale >= 0.97f) return 2;
        if (scale >= 0.88f) return 1;
        return 0;
    }

    private float imageFitScale() {
        if (imageFit == 2) return 1f;
        if (imageFit == 1) return 0.92f;
        return 0.82f;
    }

    private int swipeThresholdDp() {
        if (swipeSensitivity == 0) return 160;
        if (swipeSensitivity == 2) return 60;
        return 100;
    }

    private String episodeShortTitle(ImageEntry entry) {
        return entry.episode == Integer.MAX_VALUE ? entry.displayName : entry.episode + "화";
    }

    private String episodePositionText() {
        return (currentIndex + 1) + "/" + currentSeries.episodes.size();
    }

    private void handleAutoAdvance(float progress) {
        if (!autoNext || progress < 0.98f || currentSeries == null
                || currentIndex >= currentSeries.episodes.size() - 1) {
            if (progress < 0.98f) {
                autoAdvanceScheduled = false;
                autoAdvanceToken++;
            }
            return;
        }
        if (autoAdvanceScheduled || imageView == null) return;
        autoAdvanceScheduled = true;
        final int token = ++autoAdvanceToken;
        imageView.postDelayed(() -> {
            if (token != autoAdvanceToken || !autoNext || imageView == null) return;
            autoAdvanceScheduled = false;
            if (imageView.getProgress() >= 0.98f) switchEpisode(currentIndex + 1);
        }, 2000L);
    }

    private void showViewerChrome() {
        if (viewerToolbar == null || viewerBottomBar == null || viewerPanelOverlay != null) return;
        viewerChromeVisible = true;
        viewerToolbar.setVisibility(View.VISIBLE);
        viewerBottomBar.setVisibility(View.VISIBLE);
        viewerToolbar.animate().translationY(0f).alpha(1f).setDuration(180).start();
        viewerBottomBar.animate().translationY(0f).alpha(1f).setDuration(180).start();
        setSideButtonsVisible(true);
    }

    private void hideViewerChrome() {
        if (viewerToolbar == null || viewerBottomBar == null || viewerPanelOverlay != null) return;
        viewerChromeVisible = false;
        viewerToolbar.animate().translationY(-viewerToolbar.getHeight()).alpha(0f).setDuration(180).start();
        viewerBottomBar.animate().translationY(viewerBottomBar.getHeight() + dp(16)).alpha(0f).setDuration(180).start();
        if (!fixedNavigation) setSideButtonsVisible(false);
    }

    private void setSideButtonsVisible(boolean visible) {
        if (sidePreviousButton == null || sideNextButton == null) return;
        sidePreviousButton.animate().alpha(visible ? (sidePreviousButton.isEnabled() ? 1f : 0.28f) : 0f).setDuration(160).start();
        sideNextButton.animate().alpha(visible ? (sideNextButton.isEnabled() ? 1f : 0.28f) : 0f).setDuration(160).start();
        sidePreviousButton.setClickable(visible && sidePreviousButton.isEnabled());
        sideNextButton.setClickable(visible && sideNextButton.isEnabled());
    }

    private void updateNavigationButtons() {
        if (currentSeries == null) return;
        boolean hasPrevious = currentIndex > 0;
        boolean hasNext = currentIndex < currentSeries.episodes.size() - 1;
        setNavigationState(previousButton, hasPrevious);
        setNavigationState(nextButton, hasNext);
        setNavigationState(sidePreviousButton, hasPrevious);
        setNavigationState(sideNextButton, hasNext);
        setNavigationState(novelBottomPreviousButton, hasPrevious);
        setNavigationState(novelBottomNextButton, hasNext);
    }

    private void setNavigationState(Button button, boolean enabled) {
        if (button == null) return;
        button.setEnabled(enabled);
        button.setAlpha(enabled ? 1f : 0.28f);
    }

    private void showEpisodeDrawer() {
        if (viewerRoot == null || currentSeries == null) return;
        closeViewerPanel();
        showViewerChrome();
        int panelBackground = darkTheme ? Color.rgb(10, 14, 22) : Color.rgb(250, 249, 246);
        int panelText = darkTheme ? Color.rgb(238, 240, 245) : TEXT;
        FrameLayout overlay = panelOverlay();
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(6), dp(6), dp(6), dp(8));
        panel.setBackgroundColor(panelBackground);
        panel.setClickable(true);
        panel.setElevation(dp(18));
        Button returnToSeries = new RepairButton(this);
        returnToSeries.setText("‹   해당 작품 목록으로 돌아가기");
        returnToSeries.setTextSize(13);
        returnToSeries.setTextColor(Color.WHITE);
        returnToSeries.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        returnToSeries.setAllCaps(false);
        returnToSeries.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        returnToSeries.setPadding(dp(15), 0, dp(12), 0);
        returnToSeries.setBackground(roundRect(Color.rgb(184, 10, 17), 10));
        returnToSeries.setStateListAnimator(null);
        returnToSeries.setOnClickListener(view -> showSeries(currentSeries));
        panel.addView(returnToSeries, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(48)));
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(true);
        LinearLayout rows = new LinearLayout(this);
        rows.setOrientation(LinearLayout.VERTICAL);
        rows.setPadding(0, dp(8), 0, dp(16));
        for (int i = currentSeries.episodes.size() - 1; i >= 0; i--) {
            final int episodeIndex = i;
            ImageEntry episode = currentSeries.episodes.get(i);
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(11), dp(5), dp(9), dp(5));
            if (i == currentIndex) row.setBackground(roundRect(darkTheme ? INK_SOFT : Color.rgb(235, 231, 224), 8));
            TextView number = label(episode.episode == Integer.MAX_VALUE ? "—" : episode.episode + "화", 13, ACCENT, Typeface.BOLD);
            TextView title = label(episode.displayName, 13, panelText, Typeface.NORMAL);
            title.setSingleLine(true);
            TextView state = label(read(episode) ? "✓" : "", 12, TEAL, Typeface.BOLD);
            state.setGravity(Gravity.CENTER);
            row.addView(number, new LinearLayout.LayoutParams(dp(62), dp(42)));
            row.addView(title, new LinearLayout.LayoutParams(0, dp(42), 1f));
            row.addView(state, new LinearLayout.LayoutParams(dp(28), dp(42)));
            row.setOnClickListener(view -> { closeViewerPanel(); switchEpisode(episodeIndex); });
            rows.addView(row, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(52)));
        }
        scroll.addView(rows, new ScrollView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        panel.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        int panelWidth = Math.min(dp(390), Math.round(getResources().getDisplayMetrics().widthPixels * 0.92f));
        FrameLayout.LayoutParams panelParams = new FrameLayout.LayoutParams(panelWidth, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.END);
        ImageEntry openEntry = currentEntry();
        panelParams.setMargins(0, dp(openEntry != null && openEntry.novel ? 142 : 64), 0, 0);
        overlay.addView(panel, panelParams);
        viewerRoot.addView(overlay, matchMatch());
        viewerPanelOverlay = overlay;
        hideViewerControlsForPanel();
        panel.setTranslationX(panelWidth);
        panel.animate().translationX(0f).setDuration(220).start();
        scroll.post(() -> scroll.scrollTo(0, Math.max(0,
                (currentSeries.episodes.size() - 1 - currentIndex) * dp(52) - dp(120))));
    }

    private void showSettingsPanel() {
        if (viewerRoot == null) return;
        closeViewerPanel();
        showViewerChrome();
        int panelBackground = darkTheme ? Color.rgb(14, 18, 27) : Color.rgb(250, 249, 246);
        int panelText = darkTheme ? Color.rgb(237, 239, 244) : TEXT;
        int panelMuted = darkTheme ? Color.rgb(135, 142, 157) : MUTED;
        FrameLayout overlay = panelOverlay();
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackground(roundRect(panelBackground, 14));
        scroll.setElevation(dp(18));
        scroll.setClickable(true);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(16), dp(12), dp(16), dp(16));
        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView heading = label("뷰어 설정", 17, panelText, Typeface.BOLD);
        Button close = overlayIconButton("×", "설정 닫기", panelText);
        close.setOnClickListener(view -> closeViewerPanel());
        header.addView(heading, new LinearLayout.LayoutParams(0, dp(44), 1f));
        header.addView(close, new LinearLayout.LayoutParams(dp(44), dp(44)));
        content.addView(header, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(48)));
        addSettingRow(content, "이미지 폭", new String[]{"기본", "와이드", "전체"}, imageFit, panelText, value -> {
            imageFit = value; viewerScale = imageFitScale();
            preferences.edit().putInt(KEY_IMAGE_FIT, imageFit).putFloat(KEY_VIEW_SCALE, viewerScale).apply();
            if (imageView != null) imageView.setPageScale(viewerScale);
            if (pageStripView != null) pageStripView.setPageScale(viewerScale);
            showSettingsPanel();
        });
        addSettingRow(content, "테마", new String[]{"다크", "라이트"}, darkTheme ? 0 : 1, panelText, value -> {
            darkTheme = value == 0; preferences.edit().putBoolean(KEY_DARK_THEME, darkTheme).apply(); reopenViewer(true);
        });
        addSettingRow(content, "정주행 모드", new String[]{"ON", "OFF"}, autoNext ? 0 : 1, panelText, value -> {
            autoNext = value == 0; preferences.edit().putBoolean(KEY_AUTO_NEXT, autoNext).apply(); showSettingsPanel();
        });
        addSettingRow(content, "이전/다음화\n버튼 고정", new String[]{"ON", "OFF"}, fixedNavigation ? 0 : 1, panelText, value -> {
            fixedNavigation = value == 0; preferences.edit().putBoolean(KEY_FIXED_NAV, fixedNavigation).apply(); showSettingsPanel();
        });
        addSettingRow(content, "좌우 스와이프", new String[]{"ON", "OFF"}, swipeNavigation ? 0 : 1, panelText, value -> {
            swipeNavigation = value == 0; preferences.edit().putBoolean(KEY_SWIPE_NAV, swipeNavigation).apply();
            if (imageView != null) imageView.setSwipeNavigation(swipeNavigation, swipeThresholdDp()); showSettingsPanel();
        });
        addSettingRow(content, "스와이프\n민감도", new String[]{"둔감", "보통", "민감"}, swipeSensitivity, panelText, value -> {
            swipeSensitivity = value; preferences.edit().putInt(KEY_SWIPE_SENSITIVITY, swipeSensitivity).apply();
            if (imageView != null) imageView.setSwipeNavigation(swipeNavigation, swipeThresholdDp()); showSettingsPanel();
        });
        TextView guide = label("키보드: ← 이전화 / → 다음화 / PgUp·PgDn 페이지\n\n"
                        + "정주행 ON: 진행률 98%에 도달하면 2초 후 다음화로 자동 이동\n\n"
                        + "버튼 고정 ON: 스크롤 중에도 좌우 이전/다음 버튼을 항상 표시\n\n"
                        + "좌우 스와이프: 둔감 160dp · 보통 100dp · 민감 60dp", 11, panelMuted, Typeface.NORMAL);
        guide.setLineSpacing(dp(3), 1f);
        guide.setPadding(dp(2), dp(18), dp(2), 0);
        content.addView(guide, matchWrap());
        scroll.addView(content, new ScrollView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        int panelWidth = Math.min(dp(370), Math.round(getResources().getDisplayMetrics().widthPixels * 0.94f));
        FrameLayout.LayoutParams panelParams = new FrameLayout.LayoutParams(panelWidth, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.END);
        panelParams.setMargins(0, dp(68), dp(8), dp(82));
        overlay.addView(scroll, panelParams);
        viewerRoot.addView(overlay, matchMatch());
        viewerPanelOverlay = overlay;
        hideViewerControlsForPanel();
    }

    private void showNovelSettingsPanel() {
        if (viewerRoot == null || currentEntry() == null || !currentEntry().novel) return;
        closeViewerPanel();
        showViewerChrome();
        int panelBackground = darkTheme ? Color.rgb(14, 18, 27) : Color.rgb(250, 249, 246);
        int panelText = darkTheme ? Color.rgb(237, 239, 244) : TEXT;
        int panelMuted = darkTheme ? Color.rgb(135, 142, 157) : MUTED;
        FrameLayout overlay = panelOverlay();
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackground(roundRect(panelBackground, 14));
        scroll.setElevation(dp(18));
        scroll.setClickable(true);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(16), dp(12), dp(16), dp(18));

        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView heading = label("소설 설정", 17, panelText, Typeface.BOLD);
        Button close = overlayIconButton("×", "설정 닫기", panelText);
        close.setOnClickListener(view -> closeViewerPanel());
        header.addView(heading, new LinearLayout.LayoutParams(0, dp(44), 1f));
        header.addView(close, new LinearLayout.LayoutParams(dp(44), dp(44)));
        content.addView(header, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(48)));

        int selectedFont = novelFontSize <= 14 ? 0 : novelFontSize >= 19 ? 2 : 1;
        addSettingRow(content, "글자 크기", new String[]{"작게", "기본", "크게"},
                selectedFont, panelText, value -> {
                    int[] sizes = {14, 16, 20};
                    setNovelFontSize(sizes[value]);
                    showNovelSettingsPanel();
                });
        addSettingRow(content, "테마", new String[]{"다크", "라이트"},
                darkTheme ? 0 : 1, panelText, value -> {
                    darkTheme = value == 0;
                    preferences.edit().putBoolean(KEY_DARK_THEME, darkTheme).apply();
                    reopenViewer(true);
                });
        addSettingRow(content, "TTS 기능", new String[]{"ON", "OFF"},
                novelTtsEnabled ? 0 : 1, panelText, value -> {
                    novelTtsEnabled = value == 0;
                    preferences.edit().putBoolean(KEY_TTS_ENABLED, novelTtsEnabled).apply();
                    if (!novelTtsEnabled) stopNovelTts(true);
                    reopenViewer(true);
                });
        addSettingRow(content, "TTS 조작바", new String[]{"펼침", "접힘"},
                novelTtsControlsExpanded ? 0 : 1, panelText, value -> {
                    novelTtsControlsExpanded = value == 0;
                    preferences.edit().putBoolean(KEY_TTS_CONTROLS_EXPANDED,
                            novelTtsControlsExpanded).apply();
                    reopenViewer(true);
                });
        addSettingRow(content, "TTS 문장 간격", new String[]{"최소", "짧게", "원문"},
                novelTtsPauseMode, panelText, value -> {
                    novelTtsPauseMode = value;
                    preferences.edit().putInt(KEY_TTS_PAUSE_MODE, novelTtsPauseMode).apply();
                    reopenViewer(true);
                });
        int selectedPitch = novelTtsPitch < 0.93f ? 0 : novelTtsPitch > 1.07f ? 2 : 1;
        addSettingRow(content, "TTS 음색", new String[]{"차분", "자연", "밝게"},
                selectedPitch, panelText, value -> {
                    float[] pitches = {0.86f, 1f, 1.12f};
                    novelTtsPitch = pitches[value];
                    preferences.edit().putFloat(KEY_TTS_PITCH, novelTtsPitch).apply();
                    if (novelTtsPlaying) speakCurrentNovelTtsSegment();
                    showNovelSettingsPanel();
                });

        Button startOver = toolbarButton("읽기 위치를 처음으로");
        startOver.setBackground(roundStroke(darkTheme ? Color.rgb(18, 23, 34)
                : Color.rgb(235, 232, 225), darkTheme ? Color.rgb(61, 66, 78) : LINE, 1, 9));
        startOver.setTextColor(panelText);
        startOver.setOnClickListener(view -> {
            preferences.edit().putFloat(progressKey(currentEntry()), 0f).apply();
            closeViewerPanel();
            restoreNovelProgress(0f);
        });
        LinearLayout.LayoutParams startParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(44));
        startParams.setMargins(0, dp(10), 0, 0);
        content.addView(startOver, startParams);

        TextView guide = label("본문 위 글자 조절 바의 − / + 버튼으로 12~30px까지 세밀하게 조절할 수 있습니다.\n\n"
                + "TTS를 끄거나 조작바만 접을 수 있으며, 선택한 음성·문장 간격·음색은 모든 소설에 공통 적용됩니다.\n\n"
                + "문장 간격 '최소'는 최대 6문장을 한 번에 합성해 엔진 재시작 공백을 줄입니다.\n\n"
                + "온라인 고음질 음성은 더 자연스럽지만 인터넷 연결이 필요할 수 있습니다.",
                11, panelMuted, Typeface.NORMAL);
        guide.setLineSpacing(dp(3), 1f);
        guide.setPadding(dp(2), dp(18), dp(2), 0);
        content.addView(guide, matchWrap());
        scroll.addView(content, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        int panelWidth = Math.min(dp(370),
                Math.round(getResources().getDisplayMetrics().widthPixels * 0.94f));
        FrameLayout.LayoutParams panelParams = new FrameLayout.LayoutParams(
                panelWidth, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.END);
        panelParams.setMargins(0, dp(148), dp(8), dp(70));
        overlay.addView(scroll, panelParams);
        viewerRoot.addView(overlay, matchMatch());
        viewerPanelOverlay = overlay;
        hideViewerControlsForPanel();
    }

    private FrameLayout panelOverlay() {
        FrameLayout overlay = new FrameLayout(this);
        overlay.setBackgroundColor(Color.argb(118, 0, 0, 0));
        overlay.setClickable(true);
        overlay.setOnClickListener(view -> closeViewerPanel());
        return overlay;
    }

    private void closeViewerPanel() {
        boolean hadPanel = viewerPanelOverlay != null;
        if (hadPanel && viewerRoot != null) viewerRoot.removeView(viewerPanelOverlay);
        viewerPanelOverlay = null;
        if (hadPanel) showViewerChrome();
    }

    private void hideViewerControlsForPanel() {
        if (viewerBottomBar != null) viewerBottomBar.animate()
                .translationY(viewerBottomBar.getHeight() + dp(16)).alpha(0f).setDuration(150).start();
        setSideButtonsVisible(false);
    }

    private interface ChoiceHandler { void onChoice(int value); }

    private void addSettingRow(LinearLayout content, String title, String[] choices, int selected,
                               int textColor, ChoiceHandler handler) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(5), 0, dp(5));
        TextView label = label(title, 12, textColor, Typeface.BOLD);
        label.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        row.addView(label, new LinearLayout.LayoutParams(dp(108), dp(title.contains("\n") ? 52 : 46)));
        LinearLayout options = new LinearLayout(this);
        options.setGravity(Gravity.CENTER_VERTICAL);
        for (int i = 0; i < choices.length; i++) {
            final int value = i;
            Button choice = settingChoice(choices[i], i == selected, textColor);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, dp(40), 1f);
            if (i > 0) params.setMargins(dp(4), 0, 0, 0);
            options.addView(choice, params);
            choice.setOnClickListener(view -> handler.onChoice(value));
        }
        row.addView(options, new LinearLayout.LayoutParams(0, dp(46), 1f));
        content.addView(row, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(title.contains("\n") ? 62 : 56)));
    }

    private Button settingChoice(String text, boolean selected, int textColor) {
        Button button = new RepairButton(this);
        button.setText(text);
        button.setTextSize(11);
        button.setTextColor(selected ? Color.WHITE : textColor);
        button.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        button.setAllCaps(false);
        button.setMinHeight(0); button.setMinWidth(0);
        button.setPadding(dp(5), 0, dp(5), 0);
        button.setBackground(roundRect(selected ? Color.rgb(190, 10, 16)
                : darkTheme ? Color.rgb(18, 23, 34) : Color.rgb(235, 232, 225), 9));
        button.setStateListAnimator(null);
        return button;
    }

    private void reopenViewer(boolean reopenSettings) {
        if (currentSeries == null || currentIndex < 0) return;
        int index = currentIndex;
        saveCurrentProgress(); closeViewerPanel(); releaseViewer(); openEpisode(index);
        if (!reopenSettings) return;
        if (imageView != null) imageView.postDelayed(this::showSettingsPanel, 220L);
        else if (pageStripView != null) pageStripView.postDelayed(this::showSettingsPanel, 220L);
        else if (novelScroll != null) novelScroll.postDelayed(this::showNovelSettingsPanel, 220L);
    }

    private void releaseViewer() {
        autoAdvanceScheduled = false;
        autoAdvanceToken++;
        if (novelText != null) stopNovelTts(false);
        viewerPanelOverlay = null;
        if (imageView != null) {
            imageView.shutdown();
            imageView = null;
        }
        if (pageStripView != null) {
            pageStripView.shutdown();
            pageStripView = null;
        }
        novelScroll = null;
        novelText = null;
        novelFontValue = null;
        novelBottomPreviousButton = null;
        novelBottomNextButton = null;
        novelTtsPlayButton = null;
        novelTtsRateButton = null;
        novelTtsVoiceButton = null;
        novelTtsSegments.clear();
        novelTtsFullText = "";
        novelTtsEntryKey = "";
        previousButton = null;
        nextButton = null;
        viewerBookmarkButton = null;
        sidePreviousButton = null;
        sideNextButton = null;
        viewerToolbar = null;
        viewerBottomBar = null;
        viewerRoot = null;
        if (downloadWebView != null) {
            downloadWebView.stopLoading();
            downloadWebView.destroy();
            downloadWebView = null;
            downloadUrlInput = null;
            downloadStartInput = null;
            downloadEndInput = null;
            downloadUntilFinal = null;
            downloadStatus = null;
            downloadProgress = null;
        }
    }

    private void loadLibrary() {
        allEntries.clear();
        allSeries.clear();
        scanInternalBundles();
        buildSeries();
        restoreRequestedScreen();
    }

    private void scanInternalBundles() {
        File library = new File(getFilesDir(), "mobile_library");
        File[] seriesDirectories = library.listFiles(File::isDirectory);
        if (seriesDirectories == null) return;
        for (File seriesDirectory : seriesDirectories) {
            String seriesDescription = "";
            File seriesCover = new File(seriesDirectory, "cover.webp");
            File seriesManifest = new File(seriesDirectory, "series.properties");
            if (seriesManifest.isFile()) {
                try (FileInputStream input = new FileInputStream(seriesManifest)) {
                    Properties metadata = new Properties();
                    metadata.load(input);
                    seriesDescription = metadata.getProperty("description", "").trim();
                } catch (Exception ignored) {
                }
            }
            if (!seriesCover.isFile()) seriesCover = null;
            File[] episodeDirectories = seriesDirectory.listFiles(File::isDirectory);
            if (episodeDirectories == null) continue;
            for (File episodeDirectory : episodeDirectories) {
                File manifest = new File(episodeDirectory, "episode.properties");
                File pages = new File(episodeDirectory, "pages");
                File novelManifest = new File(episodeDirectory, "novel.properties");
                File chapter = new File(episodeDirectory, "chapter.txt");
                File selectedManifest = manifest.isFile() ? manifest : novelManifest;
                if (!selectedManifest.isFile()) continue;
                try (FileInputStream input = new FileInputStream(selectedManifest)) {
                    Properties p = new Properties();
                    p.load(input);
                    if (!Boolean.parseBoolean(p.getProperty("complete", "false"))) continue;
                    String title = p.getProperty("seriesTitle", seriesDirectory.getName());
                    int episode = Integer.parseInt(p.getProperty("episode", "0"));
                    String display = p.getProperty("displayName", title + " - " + episode + "화");
                    if (novelManifest.equals(selectedManifest)) {
                        if (!chapter.isFile() || chapter.length() == 0L) continue;
                        allEntries.add(new ImageEntry(chapter, display, title, chapter.length(), episode, true,
                                seriesDescription, seriesCover));
                    } else {
                        if (!pages.isDirectory()) continue;
                        File[] pageFiles = pages.listFiles(file -> file.isFile() && !file.getName().endsWith(".part"));
                        if (pageFiles == null || pageFiles.length == 0) continue;
                        long size = 0L;
                        for (File page : pageFiles) size += page.length();
                        allEntries.add(new ImageEntry(episodeDirectory, display, title, size, episode,
                                seriesDescription, seriesCover));
                    }
                } catch (Exception ignored) {
                }
            }
        }
    }

    private void scanInternalLibraryAndRebuild() {
        allEntries.clear();
        scanInternalBundles();
        buildSeries();
        if (currentScreen == Screen.LIBRARY) showLibrary();
    }

    private void buildSeries() {
        allSeries.clear();
        Collator korean = Collator.getInstance(Locale.KOREAN);
        Map<String, SeriesGroup> groups = new LinkedHashMap<>();
        for (ImageEntry entry : allEntries) {
            if (entry.novel != (currentMode == ViewerMode.NOVEL)) continue;
            String key = normalizeKey(entry.seriesTitle);
            SeriesGroup group = groups.get(key);
            if (group == null) {
                group = new SeriesGroup(key, entry.seriesTitle, entry.seriesDescription, entry.seriesCoverFile);
                groups.put(key, group);
            }
            group.episodes.add(entry);
        }
        allSeries.addAll(groups.values());
        for (SeriesGroup group : allSeries) {
            Collections.sort(group.episodes, (left, right) -> {
                if (left.episode != right.episode) return Integer.compare(left.episode, right.episode);
                return korean.compare(left.displayName, right.displayName);
            });
        }
        Collections.sort(allSeries, (left, right) -> korean.compare(left.title, right.title));
        rebuildVisibleSeries();
    }

    private void restoreRequestedScreen() {
        if (restoreScreen != null && !Screen.LIBRARY.name().equals(restoreScreen)) {
            SeriesGroup series = findSeries(restoreSeriesKey);
            if (series != null) {
                if (Screen.VIEWER.name().equals(restoreScreen) && restoreEntryUri != null) {
                    currentSeries = series;
                    int index = findEntryIndex(series, restoreEntryUri);
                    if (index >= 0) {
                        restoreScreen = null;
                        openEpisode(index);
                        return;
                    }
                }
                restoreScreen = null;
                showSeries(series);
                return;
            }
        }
        restoreScreen = null;
        showLibrary();
    }

    private void setBookmarkFilter(boolean enabled) {
        bookmarksOnly = enabled;
        rebuildVisibleSeries();
        showLibrary();
    }

    private void rebuildVisibleSeries() {
        visibleSeries.clear();
        for (SeriesGroup group : allSeries) {
            if (!bookmarksOnly || bookmarkCount(group) > 0) visibleSeries.add(group);
        }
    }

    private SeriesGroup findSeries(String key) {
        if (key == null) return null;
        for (SeriesGroup series : allSeries) if (series.key.equals(key)) return series;
        return null;
    }

    private int findEntryIndex(SeriesGroup series, String uri) {
        for (int i = 0; i < series.episodes.size(); i++) {
            if (series.episodes.get(i).uri.toString().equals(uri)) return i;
        }
        return -1;
    }

    private static final class ParsedName {
        final String seriesTitle;
        final int episode;

        ParsedName(String seriesTitle, int episode) {
            this.seriesTitle = seriesTitle;
            this.episode = episode;
        }
    }

    private ParsedName parseName(String fileName) {
        String base = stripExtension(fileName).trim();
        Matcher explicit = EXPLICIT_EPISODE.matcher(base);
        if (explicit.matches()) {
            return new ParsedName(cleanTitle(explicit.group(1)), parseInt(explicit.group(2)));
        }
        Matcher numbers = NUMBER_PATTERN.matcher(base);
        int lastStart = -1;
        int episode = Integer.MAX_VALUE;
        while (numbers.find()) {
            lastStart = numbers.start();
            episode = parseInt(numbers.group(1));
        }
        if (lastStart > 0) {
            return new ParsedName(cleanTitle(base.substring(0, lastStart)), episode);
        }
        return new ParsedName(base, Integer.MAX_VALUE);
    }

    private String cleanTitle(String value) {
        String title = value.replaceAll("[\\s_\\-–—]+$", "").trim();
        return title.isEmpty() ? "제목 없는 작품" : title;
    }

    private String stripExtension(String name) {
        int dot = name.lastIndexOf('.');
        return dot > 0 ? name.substring(0, dot) : name;
    }

    private String normalizeKey(String value) {
        return Normalizer.normalize(value.trim().toLowerCase(Locale.ROOT), Normalizer.Form.NFC);
    }

    private int parseInt(String value) {
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException ignored) {
            return Integer.MAX_VALUE;
        }
    }

    private boolean isSupportedImage(String mime, String name) {
        if ("vnd.android.document/directory".equals(mime)) return false;
        if (mime != null && (mime.equals("image/png") || mime.equals("image/jpeg") || mime.equals("image/webp"))) return true;
        String lower = name == null ? "" : name.toLowerCase(Locale.ROOT);
        return lower.endsWith(".png") || lower.endsWith(".jpg") || lower.endsWith(".jpeg") || lower.endsWith(".webp");
    }

    private boolean isSupportedNovel(String mime, String name) {
        if ("vnd.android.document/directory".equals(mime)) return false;
        if (mime != null && mime.equals("text/plain")) return true;
        String lower = name == null ? "" : name.toLowerCase(Locale.ROOT);
        return lower.endsWith(".txt");
    }

    private ImageEntry currentEntry() {
        if (currentSeries == null || currentIndex < 0 || currentIndex >= currentSeries.episodes.size()) return null;
        return currentSeries.episodes.get(currentIndex);
    }

    private boolean read(ImageEntry entry) {
        return entry != null && readEntries.contains(entry.uri.toString());
    }

    private boolean bookmarked(ImageEntry entry) {
        return entry != null && bookmarkedEntries.contains(entry.uri.toString());
    }

    private String lastEpisodePreferenceKey(SeriesGroup series) {
        return KEY_LAST_EPISODE_PREFIX + series.key;
    }

    private void rememberLastEpisode(SeriesGroup series, ImageEntry entry) {
        if (series == null || entry == null) return;
        preferences.edit().putString(lastEpisodePreferenceKey(series), entry.uri.toString()).apply();
    }

    private int lastEpisodeIndex(SeriesGroup series) {
        if (series == null || series.episodes.isEmpty()) return -1;
        String savedUri = preferences.getString(lastEpisodePreferenceKey(series), "");
        if (!savedUri.isEmpty()) {
            for (int i = 0; i < series.episodes.size(); i++) {
                if (savedUri.equals(series.episodes.get(i).uri.toString())) return i;
            }
        }

        // 이전 버전에서 이미 읽은 데이터도 곧바로 이어보기에 활용한다.
        for (int i = series.episodes.size() - 1; i >= 0; i--) {
            if (read(series.episodes.get(i))) return i;
        }
        return -1;
    }

    private int readCount(SeriesGroup series) {
        int count = 0;
        for (ImageEntry entry : series.episodes) if (read(entry)) count++;
        return count;
    }

    private int bookmarkCount(SeriesGroup series) {
        int count = 0;
        for (ImageEntry entry : series.episodes) if (bookmarked(entry)) count++;
        return count;
    }

    private String seriesRange(SeriesGroup series) {
        if (series.episodes.isEmpty()) return "회차 없음";
        int min = Integer.MAX_VALUE;
        int max = Integer.MIN_VALUE;
        for (ImageEntry entry : series.episodes) {
            if (entry.episode != Integer.MAX_VALUE) {
                min = Math.min(min, entry.episode);
                max = Math.max(max, entry.episode);
            }
        }
        if (min == Integer.MAX_VALUE) return "총 " + series.episodes.size() + "개 파일";
        if (min == max) return min + "화 · 총 " + series.episodes.size() + "화";
        return min + "화 ~ " + max + "화 · 총 " + series.episodes.size() + "화";
    }

    private String librarySummaryText() {
        int count = 0;
        for (SeriesGroup series : allSeries) count += series.episodes.size();
        return "작품 " + allSeries.size() + " · 회차 " + count;
    }

    private String emptyLibraryText() {
        if (allSeries.isEmpty() && !bookmarksOnly) return currentMode == ViewerMode.NOVEL
                ? "아직 다운로드한 소설이 없습니다.\n아래 다운로드 버튼으로 작품을 추가하세요."
                : "아직 다운로드한 웹툰이 없습니다.\n아래 다운로드 버튼으로 작품을 추가하세요.";
        return bookmarksOnly ? "아직 저장한 북마크가 없습니다." : "표시할 작품이 없습니다.";
    }

    private String formatBytes(long bytes) {
        if (bytes >= 1024L * 1024L) return String.format(Locale.KOREAN, "%.1f MB", bytes / (1024f * 1024f));
        if (bytes >= 1024L) return String.format(Locale.KOREAN, "%.0f KB", bytes / 1024f);
        return bytes > 0 ? bytes + " B" : "용량 정보 없음";
    }

    private Bitmap seriesCover(File file) {
        if (file == null || !file.isFile()) return null;
        String key = file.getAbsolutePath() + ":" + file.lastModified();
        Bitmap cached = coverCache.get(key);
        if (cached != null) return cached;
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(file.getAbsolutePath(), bounds);
        int sample = 1;
        while (bounds.outWidth / sample > 360 || bounds.outHeight / sample > 360) sample *= 2;
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inSampleSize = Math.max(1, sample);
        options.inPreferredConfig = Bitmap.Config.RGB_565;
        Bitmap bitmap = BitmapFactory.decodeFile(file.getAbsolutePath(), options);
        if (bitmap != null) coverCache.put(key, bitmap);
        return bitmap;
    }

    private final class SeriesAdapter extends BaseAdapter {
        @Override public int getCount() { return visibleSeries.size(); }
        @Override public SeriesGroup getItem(int position) { return visibleSeries.get(position); }
        @Override public long getItemId(int position) { return position; }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            SeriesGroup series = getItem(position);
            UiTheme theme = uiTheme();
            LinearLayout card = new LinearLayout(MainActivity.this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(dp(16), dp(14), dp(16), dp(14));
            card.setBackground(roundStroke(theme.card, theme.border, 1, 18));
            card.setElevation(dp(2));

            LinearLayout top = new LinearLayout(MainActivity.this);
            top.setGravity(Gravity.CENTER_VERTICAL);
            TextView badge = label(currentMode == ViewerMode.NOVEL ? "NOVEL" : "WEBTOON",
                    10, ACCENT_DARK, Typeface.BOLD);
            badge.setLetterSpacing(0.08f);
            badge.setGravity(Gravity.CENTER);
            badge.setBackground(roundRect(Color.rgb(255, 233, 224), 20));
            TextView completion = label(readCount(series) == series.episodes.size() && !series.episodes.isEmpty()
                    ? "✓ 완료" : readCount(series) + "/" + series.episodes.size(), 12,
                    readCount(series) > 0 ? theme.status : theme.cardMuted, Typeface.BOLD);
            completion.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
            top.addView(badge, new LinearLayout.LayoutParams(dp(78), dp(28)));
            top.addView(completion, new LinearLayout.LayoutParams(0, dp(28), 1f));

            LinearLayout body = new LinearLayout(MainActivity.this);
            body.setOrientation(LinearLayout.HORIZONTAL);
            body.setGravity(Gravity.CENTER_VERTICAL);
            body.setPadding(0, dp(10), 0, 0);

            FrameLayout coverBox = new FrameLayout(MainActivity.this);
            coverBox.setBackground(roundStroke(theme.chrome, theme.border, 1, 12));
            ImageView cover = new ImageView(MainActivity.this);
            cover.setScaleType(ImageView.ScaleType.CENTER_CROP);
            Bitmap bitmap = seriesCover(series.coverFile);
            if (bitmap != null) cover.setImageBitmap(bitmap);
            TextView coverPlaceholder = label(currentMode == ViewerMode.NOVEL ? "NOVEL" : "WEB\nTOON",
                    12, theme.muted, Typeface.BOLD);
            coverPlaceholder.setGravity(Gravity.CENTER);
            coverPlaceholder.setVisibility(bitmap == null ? View.VISIBLE : View.GONE);
            coverBox.addView(cover, matchMatch());
            coverBox.addView(coverPlaceholder, matchMatch());

            LinearLayout info = new LinearLayout(MainActivity.this);
            info.setOrientation(LinearLayout.VERTICAL);
            info.setPadding(dp(14), 0, 0, 0);
            TextView title = label(series.title, 20, theme.cardText, Typeface.BOLD);
            title.setSingleLine(true);
            title.setEllipsize(TextUtils.TruncateAt.END);
            TextView range = label(seriesRange(series), 13, theme.cardMuted, Typeface.NORMAL);
            range.setPadding(0, dp(4), 0, 0);
            TextView description = label(series.description.isEmpty()
                    ? "저장된 작품 소개가 없습니다." : series.description.replaceAll("\\s+", " "),
                    12, theme.cardMuted, Typeface.NORMAL);
            description.setMaxLines(3);
            description.setEllipsize(TextUtils.TruncateAt.END);
            description.setPadding(0, dp(7), 0, 0);
            TextView bookmarks = label(bookmarkCount(series) > 0 ? "★ 북마크 " + bookmarkCount(series) : "오프라인 보관 중",
                    12, bookmarkCount(series) > 0 ? theme.accent : theme.cardMuted, Typeface.BOLD);
            bookmarks.setPadding(0, dp(7), 0, 0);

            info.addView(title, matchWrap());
            info.addView(range, matchWrap());
            info.addView(description, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
            info.addView(bookmarks, matchWrap());
            body.addView(coverBox, new LinearLayout.LayoutParams(dp(94), dp(128)));
            body.addView(info, new LinearLayout.LayoutParams(0, dp(128), 1f));

            card.addView(top, matchWrap());
            card.addView(body, matchWrap());
            card.setLayoutParams(new GridView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(190)));
            return card;
        }
    }

    private final class EpisodeAdapter extends BaseAdapter {
        private final List<ImageEntry> items;

        EpisodeAdapter(List<ImageEntry> items) { this.items = items; }
        @Override public int getCount() { return items.size(); }
        @Override public ImageEntry getItem(int position) { return items.get(position); }
        @Override public long getItemId(int position) { return position; }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            ImageEntry entry = getItem(position);
            UiTheme theme = uiTheme();
            LinearLayout card = new LinearLayout(MainActivity.this);
            card.setOrientation(LinearLayout.HORIZONTAL);
            card.setGravity(Gravity.CENTER_VERTICAL);
            card.setPadding(dp(16), dp(12), dp(15), dp(12));
            card.setBackground(roundStroke(theme.card, theme.border, 1, 16));
            card.setElevation(dp(1));

            TextView number = label(entry.episode == Integer.MAX_VALUE ? "—" : String.valueOf(entry.episode), 19,
                    Color.WHITE, Typeface.BOLD);
            number.setGravity(Gravity.CENTER);
            number.setBackground(roundRect(read(entry) ? theme.status : theme.accent, 15));

            LinearLayout info = new LinearLayout(MainActivity.this);
            info.setOrientation(LinearLayout.VERTICAL);
            info.setPadding(dp(14), 0, dp(8), 0);
            TextView title = label(entry.episode == Integer.MAX_VALUE ? entry.displayName : entry.episode + "화",
                    17, theme.cardText, Typeface.BOLD);
            TextView details = label((entry.novel ? "TXT · " : "") + formatBytes(entry.size),
                    12, theme.cardMuted, Typeface.NORMAL);
            details.setPadding(0, dp(3), 0, 0);
            info.addView(title);
            info.addView(details);

            TextView state = label(bookmarked(entry) ? "★\n북마크" : read(entry) ? "✓\n읽음" : "이어보기",
                    11, bookmarked(entry) ? theme.accent : read(entry) ? theme.status : theme.cardMuted, Typeface.BOLD);
            state.setGravity(Gravity.CENTER);
            card.addView(number, new LinearLayout.LayoutParams(dp(54), dp(54)));
            card.addView(info, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            card.addView(state, new LinearLayout.LayoutParams(dp(58), dp(54)));
            card.setLayoutParams(new GridView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(86)));
            return card;
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        saveCurrentProgress();
        outState.putString(STATE_SCREEN, currentScreen.name());
        if (currentSeries != null) outState.putString(STATE_SERIES, currentSeries.key);
        ImageEntry entry = currentEntry();
        if (entry != null) outState.putString(STATE_ENTRY, entry.uri.toString());
        if (imageView != null) outState.putFloat(STATE_PROGRESS, imageView.getProgress());
        else if (pageStripView != null) outState.putFloat(STATE_PROGRESS, pageStripProgress());
        else if (novelScroll != null) outState.putFloat(STATE_PROGRESS, novelProgress());
        super.onSaveInstanceState(outState);
    }

    @Override
    protected void onPause() {
        saveCurrentProgress();
        super.onPause();
    }

    @Override
    public void onBackPressed() {
        if (viewerPanelOverlay != null) closeViewerPanel();
        else if (currentScreen == Screen.VIEWER && currentSeries != null) showSeries(currentSeries);
        else if (currentScreen == Screen.SERIES) showLibrary();
        else if (currentScreen == Screen.DOWNLOAD) showLibrary();
        else super.onBackPressed();
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (currentScreen == Screen.VIEWER) {
            if (keyCode == KeyEvent.KEYCODE_DPAD_LEFT) { switchEpisode(currentIndex - 1); return true; }
            if (keyCode == KeyEvent.KEYCODE_DPAD_RIGHT) { switchEpisode(currentIndex + 1); return true; }
            if (keyCode == KeyEvent.KEYCODE_PAGE_UP && imageView != null) { imageView.pageBy(-1); return true; }
            if (keyCode == KeyEvent.KEYCODE_PAGE_DOWN && imageView != null) { imageView.pageBy(1); return true; }
            if (keyCode == KeyEvent.KEYCODE_PAGE_UP && pageStripView != null) {
                pageStripView.pageBy(-1); return true;
            }
            if (keyCode == KeyEvent.KEYCODE_PAGE_DOWN && pageStripView != null) {
                pageStripView.pageBy(1); return true;
            }
            if (keyCode == KeyEvent.KEYCODE_PAGE_UP && novelScroll != null) {
                novelScroll.smoothScrollBy(0, -Math.max(dp(240), novelScroll.getHeight() - dp(120))); return true;
            }
            if (keyCode == KeyEvent.KEYCODE_PAGE_DOWN && novelScroll != null) {
                novelScroll.smoothScrollBy(0, Math.max(dp(240), novelScroll.getHeight() - dp(120))); return true;
            }
        }
        return super.onKeyDown(keyCode, event);
    }

    @Override
    protected void onDestroy() {
        releaseViewer();
        if (novelTts != null) {
            novelTts.stop();
            novelTts.shutdown();
            novelTts = null;
        }
        super.onDestroy();
    }

    private UiTheme uiTheme() {
        switch (libraryBackground) {
            case 1:
                return new UiTheme(false, Color.argb(226, 26, 8, 45), Color.WHITE,
                        Color.rgb(220, 190, 231), Color.argb(222, 42, 14, 62), Color.WHITE,
                        Color.rgb(211, 183, 221), Color.rgb(255, 42, 197), Color.rgb(62, 224, 205),
                        Color.argb(190, 255, 42, 197));
            case 2:
                return new UiTheme(false, Color.argb(230, 3, 17, 39), Color.WHITE,
                        Color.rgb(175, 201, 224), Color.argb(224, 5, 27, 52), Color.WHITE,
                        Color.rgb(166, 195, 219), Color.rgb(34, 171, 255), Color.rgb(73, 205, 255),
                        Color.argb(185, 34, 171, 255));
            case 3:
                return new UiTheme(false, Color.argb(230, 8, 31, 18), Color.WHITE,
                        Color.rgb(184, 210, 189), Color.argb(224, 12, 43, 24), Color.WHITE,
                        Color.rgb(172, 203, 178), Color.rgb(92, 207, 119), Color.rgb(246, 194, 65),
                        Color.argb(175, 92, 207, 119));
            case 4:
                return new UiTheme(false, Color.argb(230, 3, 27, 49), Color.WHITE,
                        Color.rgb(173, 205, 224), Color.argb(224, 5, 36, 63), Color.WHITE,
                        Color.rgb(160, 194, 215), Color.rgb(66, 190, 255), Color.rgb(66, 190, 255),
                        Color.argb(175, 66, 190, 255));
            case 5:
                return new UiTheme(false, Color.argb(215, 67, 29, 42), Color.WHITE,
                        Color.rgb(244, 206, 190), Color.argb(210, 104, 48, 43), Color.WHITE,
                        Color.rgb(239, 202, 181), Color.rgb(255, 139, 58), Color.rgb(255, 194, 68),
                        Color.argb(185, 255, 139, 58));
            case 6:
                return new UiTheme(true, Color.argb(238, 250, 250, 248), Color.rgb(27, 31, 37),
                        Color.rgb(92, 99, 106), Color.argb(242, 255, 255, 255), Color.rgb(28, 33, 38),
                        Color.rgb(96, 103, 110), Color.rgb(27, 144, 143), Color.rgb(27, 144, 143),
                        Color.rgb(203, 211, 211));
            case 7:
                return new UiTheme(false, Color.argb(92, 255, 255, 255), Color.WHITE,
                        Color.rgb(239, 235, 250), Color.argb(84, 255, 255, 255), Color.WHITE,
                        Color.rgb(235, 229, 246), Color.rgb(190, 153, 255), Color.rgb(122, 231, 240),
                        Color.argb(160, 255, 255, 255));
            case 8:
                return new UiTheme(true, Color.argb(105, 255, 255, 255), Color.rgb(18, 67, 126),
                        Color.rgb(52, 99, 149), Color.argb(210, 255, 255, 255), Color.rgb(18, 67, 126),
                        Color.rgb(58, 103, 151), Color.rgb(38, 142, 246), Color.rgb(38, 142, 246),
                        Color.argb(175, 255, 255, 255));
            case 9:
                return new UiTheme(true, Color.argb(205, 255, 247, 229), Color.rgb(44, 35, 25),
                        Color.rgb(102, 79, 55), Color.argb(222, 255, 249, 235), Color.rgb(43, 34, 25),
                        Color.rgb(103, 80, 57), Color.rgb(129, 92, 54), Color.rgb(129, 92, 54),
                        Color.argb(180, 157, 124, 88));
            case 10:
                return new UiTheme(false, Color.BLACK, Color.WHITE, Color.rgb(148, 157, 153),
                        Color.rgb(3, 5, 5), Color.WHITE, Color.rgb(153, 160, 157),
                        Color.rgb(24, 211, 145), Color.rgb(75, 224, 131), Color.rgb(23, 60, 48));
            case 11:
                return new UiTheme(true, Color.argb(238, 250, 251, 252), Color.rgb(24, 29, 33),
                        Color.rgb(98, 105, 111), Color.argb(244, 255, 255, 255), Color.rgb(25, 30, 34),
                        Color.rgb(98, 105, 111), Color.rgb(24, 137, 137), Color.rgb(24, 137, 137),
                        Color.rgb(215, 220, 223));
            default:
                return new UiTheme(false, Color.argb(242, 18, 22, 31), Color.WHITE,
                        Color.rgb(174, 180, 192), Color.argb(242, 25, 29, 38), Color.WHITE,
                        Color.rgb(172, 178, 189), Color.rgb(245, 103, 68), Color.rgb(43, 201, 184),
                        Color.rgb(58, 65, 78));
        }
    }

    private boolean wide() {
        Configuration configuration = getResources().getConfiguration();
        return configuration.screenWidthDp >= 600;
    }

    private void setLightSystemBarIcons(boolean lightBackground) {
        int flags = lightBackground
                ? View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
                : 0;
        getWindow().getDecorView().setSystemUiVisibility(flags);
    }

    private GridView grid() {
        GridView grid = new GridView(this);
        int horizontal = dp(wide() ? 16 : 12);
        grid.setHorizontalSpacing(horizontal);
        grid.setVerticalSpacing(dp(12));
        grid.setPadding(dp(wide() ? 32 : 18), dp(8), dp(wide() ? 32 : 18), dp(24));
        grid.setClipToPadding(false);
        grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        grid.setVerticalScrollBarEnabled(false);
        grid.setBackgroundColor(PAPER);
        return grid;
    }

    private static Map<String, String> createTextRepairs() {
        Map<String, String> repairs = new LinkedHashMap<>();
        Set<String> collisions = new HashSet<>();
        try {
            Charset cp949 = Charset.forName("x-windows-949");
            for (String correct : KOREAN_TEXT_CANDIDATES) {
                String broken = new String(correct.getBytes(StandardCharsets.UTF_8), cp949)
                        .replace('\ufffd', '?');
                if (broken.equals(correct)) continue;
                if (repairs.containsKey(broken)) collisions.add(broken);
                else repairs.put(broken, correct);
            }
        } catch (Exception ignored) {
        }
        for (String collision : collisions) repairs.remove(collision);
        return repairs;
    }

    private static String repairText(CharSequence source) {
        String value = source == null ? "" : source.toString();
        for (Map.Entry<String, String> repair : TEXT_REPAIRS.entrySet()) {
            if (value.contains(repair.getKey())) value = value.replace(repair.getKey(), repair.getValue());
        }
        return value;
    }

    private static final class RepairTextView extends TextView {
        RepairTextView(Context context) { super(context); }
        @Override public void setText(CharSequence text, BufferType type) {
            super.setText(repairText(text), type);
        }
        @Override public void setContentDescription(CharSequence description) {
            super.setContentDescription(repairText(description));
        }
    }

    private static final class RepairButton extends Button {
        RepairButton(Context context) { super(context); }
        @Override public void setText(CharSequence text, BufferType type) {
            super.setText(repairText(text), type);
        }
        @Override public void setContentDescription(CharSequence description) {
            super.setContentDescription(repairText(description));
        }
    }

    private static final class Toast {
        static final int LENGTH_SHORT = android.widget.Toast.LENGTH_SHORT;
        static final int LENGTH_LONG = android.widget.Toast.LENGTH_LONG;
        static android.widget.Toast makeText(Context context, CharSequence text, int duration) {
            return android.widget.Toast.makeText(context, repairText(text), duration);
        }
    }

    private TextView label(String value, float sp, int color, int style) {
        TextView view = new RepairTextView(this);
        view.setText(value);
        view.setTextSize(sp);
        view.setTextColor(color);
        view.setTypeface(Typeface.create("sans-serif", style));
        return view;
    }

    private Button primaryButton(String value) {
        Button button = new RepairButton(this);
        button.setText(value);
        button.setTextSize(16);
        button.setTextColor(Color.WHITE);
        button.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        button.setAllCaps(false);
        button.setBackground(roundRect(ACCENT, 16));
        button.setStateListAnimator(null);
        return button;
    }

    private LinearLayout downloadActionRow() {
        UiTheme theme = uiTheme();
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(16), 0, dp(14), 0);
        row.setBackground(roundStroke(theme.card, theme.accent, 1, 13));
        row.setElevation(dp(5));
        row.setClickable(true);
        row.setFocusable(true);
        row.setContentDescription("웹툰·소설 다운로드");

        TextView icon = label("▣", 22, theme.accent, Typeface.BOLD);
        icon.setGravity(Gravity.CENTER);
        LinearLayout copy = new LinearLayout(this);
        copy.setOrientation(LinearLayout.VERTICAL);
        copy.setPadding(dp(12), 0, 0, 0);
        TextView title = label("웹툰·소설 다운로드", 16, theme.accent, Typeface.BOLD);
        TextView subtitle = label("모바일에서 바로 저장하고 읽기", 11, theme.cardMuted, Typeface.NORMAL);
        copy.addView(title, matchWrap());
        copy.addView(subtitle, matchWrap());
        TextView chevron = label("›", 32, theme.accent, Typeface.NORMAL);
        chevron.setGravity(Gravity.CENTER);

        row.addView(icon, new LinearLayout.LayoutParams(dp(28), dp(48)));
        row.addView(copy, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(chevron, new LinearLayout.LayoutParams(dp(28), dp(48)));
        return row;
    }

    private Button darkChip(String value, boolean selected) {
        UiTheme theme = uiTheme();
        Button button = new RepairButton(this);
        button.setText(value);
        button.setTextSize(12);
        button.setTextColor(selected ? Color.WHITE : theme.cardText);
        button.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        button.setAllCaps(false);
        button.setMinHeight(0);
        button.setMinWidth(0);
        button.setPadding(dp(14), 0, dp(14), 0);
        button.setBackground(roundStroke(selected ? theme.accent : theme.card,
                selected ? theme.accent : theme.border, 1, 22));
        button.setStateListAnimator(null);
        button.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(38)));
        return button;
    }

    private Button chip(String value, boolean selected) {
        Button button = new RepairButton(this);
        button.setText(value);
        button.setTextSize(13);
        button.setTextColor(selected ? Color.WHITE : MUTED);
        button.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        button.setAllCaps(false);
        button.setMinHeight(0);
        button.setMinWidth(0);
        button.setPadding(dp(16), 0, dp(16), 0);
        button.setBackground(roundRect(selected ? INK : Color.rgb(232, 230, 224), 22));
        button.setStateListAnimator(null);
        button.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(40)));
        return button;
    }

    private Button toolbarButton(String value) {
        Button button = new RepairButton(this);
        button.setText(value);
        button.setTextSize(13);
        button.setTextColor(Color.WHITE);
        button.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        button.setAllCaps(false);
        button.setMinHeight(0);
        button.setMinWidth(0);
        button.setPadding(dp(8), 0, dp(8), 0);
        button.setBackground(roundRect(INK_SOFT, 13));
        button.setStateListAnimator(null);
        return button;
    }

    private Button overlayIconButton(String value, String description, int color) {
        Button button = new RepairButton(this);
        button.setText(value); button.setTextSize(22); button.setTextColor(color);
        button.setTypeface(Typeface.DEFAULT, Typeface.NORMAL); button.setAllCaps(false);
        button.setMinHeight(0); button.setMinWidth(0); button.setPadding(0, 0, 0, 0);
        button.setBackgroundColor(Color.TRANSPARENT); button.setStateListAnimator(null);
        button.setContentDescription(description);
        return button;
    }

    private Button viewerBottomButton(String icon, String title, int color) {
        Button button = new RepairButton(this);
        button.setText(icon + "\n" + title); button.setTextSize(11); button.setTextColor(color);
        button.setTypeface(Typeface.DEFAULT, Typeface.BOLD); button.setAllCaps(false);
        button.setGravity(Gravity.CENTER); button.setMinHeight(0); button.setMinWidth(0);
        button.setPadding(dp(3), dp(2), dp(3), dp(2)); button.setBackgroundColor(Color.TRANSPARENT);
        button.setStateListAnimator(null); button.setContentDescription(title);
        return button;
    }

    private Button sideNavigationButton(String value, String description, int color, int background) {
        Button button = new RepairButton(this);
        button.setText(value); button.setTextSize(wide() ? 31 : 27); button.setTextColor(color);
        button.setTypeface(Typeface.DEFAULT, Typeface.NORMAL); button.setAllCaps(false);
        button.setGravity(Gravity.CENTER); button.setMinHeight(0); button.setMinWidth(0);
        button.setPadding(0, 0, 0, dp(4)); button.setBackground(roundRect(background, 14));
        button.setStateListAnimator(null); button.setElevation(dp(8)); button.setContentDescription(description);
        return button;
    }

    private Button viewerControl(String value) {
        Button button = toolbarButton(value);
        button.setTextSize(13);
        return button;
    }

    private Button viewerIconControl(String value, String description) {
        Button button = toolbarButton(value);
        button.setTextSize(20);
        button.setContentDescription(description);
        return button;
    }

    private Button compactControl(String value, String description) {
        Button button = new RepairButton(this);
        button.setText(value);
        button.setTextSize(20);
        button.setTextColor(Color.WHITE);
        button.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        button.setAllCaps(false);
        button.setMinHeight(0);
        button.setMinWidth(0);
        button.setPadding(0, 0, 0, 0);
        button.setBackgroundColor(Color.TRANSPARENT);
        button.setStateListAnimator(null);
        button.setContentDescription(description);
        return button;
    }

    private Button novelTopButton(String value, int textColor, int borderColor) {
        Button button = new RepairButton(this);
        button.setText(value);
        button.setTextSize(11);
        button.setTextColor(textColor);
        button.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        button.setAllCaps(false);
        button.setMinHeight(0);
        button.setMinWidth(0);
        button.setPadding(dp(4), 0, dp(4), 0);
        button.setBackground(roundStroke(Color.TRANSPARENT, borderColor, 1, 8));
        button.setStateListAnimator(null);
        return button;
    }

    private Button novelIconButton(String value, String description, int textColor, int borderColor) {
        Button button = novelTopButton(value, textColor, borderColor);
        button.setTextSize(25);
        button.setContentDescription(description);
        return button;
    }

    private Button novelRoundControl(String value, int textColor, int borderColor, int background) {
        Button button = novelTopButton(value, textColor, borderColor);
        button.setTextSize(17);
        button.setPadding(0, 0, 0, dp(2));
        button.setBackground(roundStroke(background, borderColor, 1, 20));
        return button;
    }

    private Button novelResetControl(String value, int textColor, int borderColor, int background) {
        Button button = novelTopButton(value, textColor, borderColor);
        button.setTextSize(11);
        button.setBackground(roundStroke(background, borderColor, 1, 19));
        return button;
    }

    private Button novelBottomButton(String value, boolean highlighted, int textColor,
                                     int mutedColor, int borderColor, int accentColor) {
        Button button = novelTopButton(value, highlighted ? Color.WHITE : textColor, borderColor);
        button.setTextSize(12);
        button.setBackground(highlighted ? roundRect(accentColor, 8)
                : roundStroke(Color.TRANSPARENT, borderColor, 1, 8));
        button.setTag(highlighted ? accentColor : mutedColor);
        return button;
    }

    private GradientDrawable roundStroke(int color, int strokeColor, int strokeDp, int radiusDp) {
        GradientDrawable drawable = roundRect(color, radiusDp);
        drawable.setStroke(dp(strokeDp), strokeColor);
        return drawable;
    }

    private GradientDrawable roundRect(int color, int radiusDp) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(dp(radiusDp));
        return drawable;
    }

    private LinearLayout.LayoutParams weightedButton() {
        return new LinearLayout.LayoutParams(0, dp(48), 1f);
    }

    private LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private LinearLayout.LayoutParams wrapWrap() {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private FrameLayout.LayoutParams matchMatch() {
        return new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}

package com.samosa.minitube;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.DownloadManager;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.content.res.ColorStateList;
import android.util.Log;
import android.view.ContextThemeWrapper;
import android.view.HapticFeedbackConstants;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.webkit.CookieManager;
import android.webkit.ConsoleMessage;
import android.webkit.JavascriptInterface;
import android.webkit.PermissionRequest;
import android.webkit.URLUtil;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebStorage;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.webkit.WebSettingsCompat;
import androidx.webkit.WebViewAssetLoader;
import androidx.webkit.WebViewCompat;
import androidx.webkit.WebViewFeature;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLDecoder;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.IntConsumer;
import java.util.regex.Pattern;

public class MainActivity extends Activity {

    private static final String HOME_URL = "https://appassets.androidplatform.net/assets/home.html";
    private static final String DOWNLOADS_URL =
            "https://appassets.androidplatform.net/assets/downloads.html";
    private static final String ABOUT_URL =
            "https://appassets.androidplatform.net/assets/about.html";
    private static final String YOUTUBE_URL = "https://m.youtube.com/shorts";
    private static final String GOOGLE_ACCOUNT_URL = "https://accounts.google.com/";
    private static final String THEME_IMAGE_URL =
            "https://appassets.androidplatform.net/theme/bg.jpg";
    private static final String DESKTOP_UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
                    + "(KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36";
    private static final String CHROME_UA =
            "Mozilla/5.0 (Linux; Android 13; Pixel 7) AppleWebKit/537.36 "
                    + "(KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36";
    private static final Pattern HOST = Pattern.compile(
            "^[a-zA-Z0-9][a-zA-Z0-9.-]*\\.[a-zA-Z]{2,}(?::\\d{1,5})?(?:[/?#].*)?$");
    private static final Pattern IPV4 = Pattern.compile(
            "^\\d{1,3}(?:\\.\\d{1,3}){3}(?::\\d{1,5})?(?:[/?#].*)?$");
    private static final int REQ_STORAGE = 41;
    private static final int REQ_THEME_IMAGE = 42;
    private static final int REQ_MEDIA_FOLDER = 43;
    private static final int REQ_NOTIFICATIONS = 44;

    private WebView webView;
    private EditText urlBar;
    private ProgressBar progress;
    private ImageButton btnBack;
    private ImageButton btnForward;
    private ImageButton btnReload;
    private ImageButton btnDownload;
    private ImageView navHomeIcon;
    private ImageView navYoutubeIcon;
    private ImageView navMenuIcon;
    private TextView navHomeLabel;
    private TextView navYoutubeLabel;
    private TextView navMenuLabel;
    private View topBar;
    private View bottomBar;
    private FrameLayout root;
    private View loadingOverlay;
    private View loadingCard;
    private TextView loadingText;
    private ImageView themeBackdrop;
    private Bitmap themeBitmap;
    private long themeBitmapStamp = -1;
    private int themeGeneration;
    private WebChromeClient chromeClient;
    private View customView;
    private WebChromeClient.CustomViewCallback customViewCallback;
    private AdBlocker adBlocker;
    private Prefs prefs;
    private WebViewAssetLoader assetLoader;
    private Runnable pendingDownload;
    private String defaultUA;
    private volatile boolean downloadsPageVisible;
    private boolean googleSignIn;
    private boolean ytDocStart;
    private boolean adblockDocStart;
    private boolean pageHasVideo;
    private String detectedMediaUrl = "";
    private boolean mediaFetching;
    private boolean pendingMediaPicker;
    private int mediaFetchToken;
    private AlertDialog mediaLoadingDialog;
    private MediaPickerDialog mediaPicker;

    private final Handler ui = new Handler(Looper.getMainLooper());

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        prefs = new Prefs(this);
        MediaJobStore.init(this);
        if (!MediaDownloadService.isRunning()) {
            MediaJobStore.recoverActive(this,
                    "Download stopped when AdBerry closed. Tap retry to continue.");
        }
        DownloadEngine.prime(this);
        // Ad blocking and adult-content filtering are compulsory in AdBerry.
        prefs.setAdblock(true);
        prefs.setBlockAdult(true);
        adBlocker = new AdBlocker(this);
        adBlocker.setEnabled(true);
        adBlocker.setAdultEnabled(true);

        bind();
        setupWebView();
        // CookieManager is only reliable once the WebView exists, so the
        // Restricted Mode cookie is applied after setup.
        applyRestrictedMode(true);
        setupBars();
        applyTheme();

        if (savedInstanceState != null && webView.restoreState(savedInstanceState) != null) {
            // Session restored.
        } else {
            openIntent(getIntent());
        }
        updateBars(webView.getUrl());
    }

    private void bind() {
        root = findViewById(R.id.root);
        themeBackdrop = new ImageView(this);
        themeBackdrop.setScaleType(ImageView.ScaleType.CENTER_CROP);
        themeBackdrop.setClickable(false);
        themeBackdrop.setFocusable(false);
        root.addView(themeBackdrop, 0, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        topBar = findViewById(R.id.topBar);
        bottomBar = findViewById(R.id.bottomBar);
        webView = findViewById(R.id.webView);
        urlBar = findViewById(R.id.urlBar);
        progress = findViewById(R.id.progress);
        btnBack = findViewById(R.id.btnBack);
        btnForward = findViewById(R.id.btnForward);
        btnReload = findViewById(R.id.btnReload);
        btnDownload = findViewById(R.id.btnDownload);
        navHomeIcon = findViewById(R.id.navHomeIcon);
        navYoutubeIcon = findViewById(R.id.navYoutubeIcon);
        navMenuIcon = findViewById(R.id.navMenuIcon);
        navHomeLabel = findViewById(R.id.navHomeLabel);
        navYoutubeLabel = findViewById(R.id.navYoutubeLabel);
        navMenuLabel = findViewById(R.id.navMenuLabel);
        loadingOverlay = findViewById(R.id.loadingOverlay);
        loadingCard = findViewById(R.id.loadingCard);
        loadingText = findViewById(R.id.loadingText);
    }

    @SuppressLint("SetJavaScriptEnabled")
    private void setupWebView() {
        WebSettings s = webView.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setUseWideViewPort(true);
        s.setLoadWithOverviewMode(true);
        s.setBuiltInZoomControls(true);
        s.setDisplayZoomControls(false);
        s.setSupportZoom(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setJavaScriptCanOpenWindowsAutomatically(true);
        s.setSupportMultipleWindows(false);
        s.setCacheMode(WebSettings.LOAD_DEFAULT);
        defaultUA = s.getUserAgentString();
        if (prefs.desktop()) {
            s.setUserAgentString(DESKTOP_UA);
        }

        CookieManager cookies = CookieManager.getInstance();
        cookies.setAcceptCookie(true);
        cookies.setAcceptThirdPartyCookies(webView, true);

        if (WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)) {
            try {
                // Websites must render with their own colours. Algorithmic
                // darkening turned white pages into black "laptop screen"
                // pages on Android 13+.
                WebSettingsCompat.setAlgorithmicDarkeningAllowed(s, false);
            } catch (Throwable ignored) {
            }
        }
        if (Build.VERSION.SDK_INT >= 29) {
            try {
                s.setForceDark(WebSettings.FORCE_DARK_OFF);
            } catch (Throwable ignored) {
            }
        }

        // White, not the app's dark chrome colour: a page that does not paint
        // its own background must look like a normal browser page.
        webView.setBackgroundColor(Color.WHITE);

        assetLoader = new WebViewAssetLoader.Builder()
                .addPathHandler("/assets/", new WebViewAssetLoader.AssetsPathHandler(this))
                .build();

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                return handleUri(request.getUrl());
            }

            @Override
            public void onPageStarted(WebView view, String url, Bitmap favicon) {
                downloadsPageVisible = url != null && url.startsWith(DOWNLOADS_URL);
                pageHasVideo = false;
                detectedMediaUrl = "";
                progress.setVisibility(View.VISIBLE);
                progress.setProgress(0);
                showLoading();
                showUrl(url);
                updateNav();
                updateBars(url);
                if (!ytDocStart || !adblockDocStart) {
                    fallbackInject(url);
                }
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                downloadsPageVisible = url != null && url.startsWith(DOWNLOADS_URL);
                progress.setVisibility(View.GONE);
                hideLoading();
                updateNav();
                showUrl(url);
                updateBars(url);
                if (url != null && (url.startsWith(HOME_URL)
                        || url.startsWith(DOWNLOADS_URL)
                        || url.startsWith(ABOUT_URL))) {
                    applyPageTheme();
                }
                if (googleSignIn) {
                    String host = null;
                    try {
                        host = Uri.parse(url).getHost();
                    } catch (Exception ignored) {
                    }
                    if (host != null && !host.endsWith("google.com")
                            && !host.endsWith("youtube.com")) {
                        view.getSettings().setUserAgentString(
                                prefs.desktop() ? DESKTOP_UA : defaultUA);
                        googleSignIn = false;
                    }
                }
                if (!ytDocStart || !adblockDocStart) {
                    fallbackInject(url);
                }
                if (!isInternal(url)) {
                    view.evaluateJavascript(MediaUrls.detectorScript(MainActivity.this), null);
                }
                if (pendingMediaPicker && !isInternal(url)) {
                    pendingMediaPicker = false;
                    ui.postDelayed(MainActivity.this::openMediaDownload, 700);
                }
            }

            @Override
            public void doUpdateVisitedHistory(WebView view, String url, boolean isReload) {
                downloadsPageVisible = url != null && url.startsWith(DOWNLOADS_URL);
                showUrl(url);
                updateNav();
                updateBars(url);
            }

            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                try {
                    if (request.getUrl().toString().startsWith(THEME_IMAGE_URL)) {
                        File image = themeImageFile();
                        if (image.exists()) {
                            try {
                                return new WebResourceResponse("image/jpeg", null,
                                        new FileInputStream(image));
                            } catch (Exception ignored) {
                            }
                        }
                    }
                    WebResourceResponse local = assetLoader.shouldInterceptRequest(request.getUrl());
                    if (local != null) {
                        return local;
                    }
                    return adBlocker.intercept(request.getUrl().toString(), request.isForMainFrame());
                } catch (Throwable t) {
                    return null;
                }
            }

            @Override
            public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                if (request.isForMainFrame()) {
                    hideLoading();
                    showError(request.getUrl().toString(), String.valueOf(error.getDescription()));
                }
            }
        });

        chromeClient = new WebChromeClient() {
            @Override
            public boolean onConsoleMessage(ConsoleMessage message) {
                Log.i("MiniTubeJS", message.message()
                        + " @" + message.sourceId() + ":" + message.lineNumber());
                return true;
            }

            @Override
            public void onProgressChanged(WebView view, int newProgress) {
                progress.setProgress(newProgress);
                progress.setVisibility(newProgress >= 100 ? View.GONE : View.VISIBLE);
                if (newProgress >= 100) {
                    hideLoading();
                }
            }

            @Override
            public void onShowCustomView(View view, CustomViewCallback callback) {
                if (customView != null) {
                    callback.onCustomViewHidden();
                    return;
                }
                customView = view;
                customViewCallback = callback;
                root.addView(view, new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT));
                topBar.setVisibility(View.GONE);
                bottomBar.setVisibility(View.GONE);
                progress.setVisibility(View.GONE);
                getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
                getWindow().getDecorView().setSystemUiVisibility(
                        View.SYSTEM_UI_FLAG_FULLSCREEN
                                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                                | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                                | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
            }

            @Override
            public void onHideCustomView() {
                if (customView == null) {
                    return;
                }
                root.removeView(customView);
                customView = null;
                if (customViewCallback != null) {
                    customViewCallback.onCustomViewHidden();
                    customViewCallback = null;
                }
                topBar.setVisibility(View.VISIBLE);
                updateBars(webView.getUrl());
                getWindow().clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
                applyTheme();
            }

            @Override
            public void onPermissionRequest(PermissionRequest request) {
                request.deny();
            }
        };
        webView.setWebChromeClient(chromeClient);
        webView.addJavascriptInterface(new DownloadBridge(), "MiniDownloads");
        webView.addJavascriptInterface(new ThemeBridge(), "MiniTheme");
        webView.addJavascriptInterface(new AdblockBridge(), "MiniAdblock");
        webView.addJavascriptInterface(new ShortcutsBridge(), "MiniShortcuts");
        webView.addJavascriptInterface(new UiBridge(), "MiniUi");
        webView.addJavascriptInterface(new MediaBridge(), "MiniMedia");

        webView.setDownloadListener((url, userAgent, contentDisposition, mimeType, contentLength) -> {
            if (url == null || url.startsWith("blob:") || url.startsWith("data:")) {
                toast("This download isn't supported");
                return;
            }
            Runnable start = () -> startDownload(url, userAgent, contentDisposition, mimeType);
            if (Build.VERSION.SDK_INT <= 28
                    && checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE)
                    != PackageManager.PERMISSION_GRANTED) {
                pendingDownload = start;
                requestPermissions(new String[]{android.Manifest.permission.WRITE_EXTERNAL_STORAGE},
                        REQ_STORAGE);
            } else {
                start.run();
            }
        });

        String ytScript = YouTubeMode.script(this);
        if (ytScript != null && WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            Set<String> rules = new HashSet<>(Arrays.asList(
                    "https://youtube.com",
                    "https://*.youtube.com",
                    "https://youtu.be",
                    "https://*.youtu.be",
                    "https://youtube-nocookie.com",
                    "https://*.youtube-nocookie.com"));
            try {
                WebViewCompat.addDocumentStartJavaScript(webView, ytScript, rules);
                ytDocStart = true;
            } catch (Throwable ignored) {
            }
        }

        String adblockScript = AdblockScript.script(this);
        if (adblockScript != null
                && WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            try {
                WebViewCompat.addDocumentStartJavaScript(webView, adblockScript,
                        Collections.singleton("*"));
                adblockDocStart = true;
            } catch (Throwable ignored) {
            }
        }
    }

    private void setupBars() {
        btnBack.setOnClickListener(v -> {
            if (webView.canGoBack()) {
                webView.goBack();
            }
        });
        btnForward.setOnClickListener(v -> {
            if (webView.canGoForward()) {
                webView.goForward();
            }
        });
        btnReload.setOnClickListener(v -> webView.reload());
        btnDownload.setOnClickListener(v -> openMediaDownload());

        urlBar.setOnEditorActionListener((v, actionId, event) -> {
            boolean go = actionId == EditorInfo.IME_ACTION_GO
                    || actionId == EditorInfo.IME_ACTION_DONE
                    || (event != null
                    && event.getKeyCode() == KeyEvent.KEYCODE_ENTER
                    && event.getAction() == KeyEvent.ACTION_DOWN);
            if (go) {
                navigate(urlBar.getText().toString());
                return true;
            }
            return false;
        });
        urlBar.setOnFocusChangeListener((v, hasFocus) -> {
            if (hasFocus) {
                urlBar.selectAll();
            }
        });

        View navYoutube = findViewById(R.id.navYoutube);
        findViewById(R.id.navHome).setOnClickListener(v -> webView.loadUrl(HOME_URL));
        navYoutube.setOnClickListener(v -> {
            updateBars(YOUTUBE_URL);
            webView.loadUrl(YOUTUBE_URL);
        });
        navYoutube.setOnLongClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
            showShortcutDialog();
            return true;
        });
        final float[] touchStartY = new float[1];
        final boolean[] draggingUp = new boolean[1];
        navYoutube.setOnTouchListener((v, event) -> {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    touchStartY[0] = event.getY();
                    draggingUp[0] = false;
                    break;
                case MotionEvent.ACTION_MOVE:
                    if (touchStartY[0] - event.getY() > dp(30)) {
                        draggingUp[0] = true;
                    }
                    break;
                case MotionEvent.ACTION_UP:
                    if (draggingUp[0]) {
                        draggingUp[0] = false;
                        v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                        showShortcutDialog();
                        return true;
                    }
                    break;
                case MotionEvent.ACTION_CANCEL:
                    draggingUp[0] = false;
                    break;
                default:
                    break;
            }
            return false;
        });
        findViewById(R.id.navMenu).setOnClickListener(this::showMenu);
    }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private void navigate(String input) {
        String q = input == null ? "" : input.trim();
        if (q.isEmpty()) {
            return;
        }
        hideKeyboard();
        urlBar.clearFocus();
        String lower = q.toLowerCase(Locale.ROOT);
        if (lower.startsWith("http://") || lower.startsWith("https://")
                || lower.startsWith("about:")) {
            webView.loadUrl(q);
        } else if (lower.startsWith("intent:")) {
            handleUri(Uri.parse(q));
        } else if (looksLikeHost(q)) {
            webView.loadUrl("https://" + q);
        } else {
            String search = "https://www.google.com/search?q=" + Uri.encode(q);
            if (prefs.blockAdult()) {
                search += "&safe=active";
            }
            webView.loadUrl(search);
        }
    }

    private boolean looksLikeHost(String s) {
        if (s.contains(" ")) {
            return false;
        }
        if (s.toLowerCase(Locale.ROOT).startsWith("localhost")) {
            return true;
        }
        return HOST.matcher(s).matches() || IPV4.matcher(s).matches();
    }

    private boolean handleUri(Uri uri) {
        if (uri == null) {
            return false;
        }
        String scheme = uri.getScheme();
        if (scheme == null) {
            return false;
        }
        scheme = scheme.toLowerCase(Locale.ROOT);
        if (scheme.equals("http") || scheme.equals("https") || scheme.equals("about")
                || scheme.equals("data") || scheme.equals("file") || scheme.equals("javascript")) {
            return false;
        }
        if (scheme.equals("intent")) {
            try {
                Intent intent = Intent.parseUri(uri.toString(), Intent.URI_INTENT_SCHEME);
                intent.addCategory(Intent.CATEGORY_BROWSABLE);
                intent.setComponent(null);
                intent.setSelector(null);
                startActivity(intent);
            } catch (Exception e) {
                toast("No app can open this link");
            }
            return true;
        }
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, uri));
        } catch (ActivityNotFoundException e) {
            toast("No app can open this link");
        } catch (Exception ignored) {
        }
        return true;
    }

    private void updateNav() {
        boolean back = webView.canGoBack();
        boolean forward = webView.canGoForward();
        btnBack.setEnabled(back);
        btnForward.setEnabled(forward);
        btnBack.setAlpha(back ? 1f : 0.3f);
        btnForward.setAlpha(forward ? 1f : 0.3f);
    }

    private void updateBars(String url) {
        updateDownloadButton(url);
        if (customView != null) {
            return;
        }
        boolean youtube = false;
        try {
            youtube = url != null && YouTubeMode.matches(Uri.parse(url).getHost());
        } catch (Exception ignored) {
        }
        boolean home = url != null && url.startsWith(HOME_URL);
        // Keep the navigation bar available on every page so the YouTube
        // shortcut is always one tap away.
        bottomBar.setVisibility(View.VISIBLE);
        int active = getColor(R.color.accent);
        int idle = prefs.dark() ? getColor(R.color.text_dim)
                : getColor(R.color.light_text_dim);
        setNavActive(navHomeIcon, navHomeLabel, home, active, idle);
        setNavActive(navYoutubeIcon, navYoutubeLabel, youtube, active, idle);
        if (navMenuIcon != null) {
            navMenuIcon.setColorFilter(idle);
        }
        if (navMenuLabel != null) {
            navMenuLabel.setTextColor(idle);
        }
    }

    private static void setNavActive(ImageView icon, TextView label, boolean active,
                                     int activeColor, int idleColor) {
        if (icon != null) {
            icon.setColorFilter(active ? activeColor : idleColor);
        }
        if (label != null) {
            label.setTextColor(active ? activeColor : idleColor);
            label.setAlpha(active ? 1f : 0.9f);
        }
    }

    // ------------------------------------------------------------------ theme
    private void applyTheme() {
        boolean dark = prefs.dark();
        int bg = dark ? getColor(R.color.bg) : getColor(R.color.light_bg);
        int surface = dark ? getColor(R.color.surface) : getColor(R.color.light_surface);
        int surface2 = dark ? getColor(R.color.surface2) : getColor(R.color.light_surface2);
        int text = dark ? getColor(R.color.text) : getColor(R.color.light_text);
        int dim = dark ? getColor(R.color.text_dim) : getColor(R.color.light_text_dim);
        int hint = dark ? getColor(R.color.hint) : getColor(R.color.light_hint);
        int accent = getColor(R.color.accent);

        themeGeneration++;
        if (themeBitmap != null) {
            themeBitmap.recycle();
            themeBitmap = null;
            themeBitmapStamp = -1;
        }
        if (themeBackdrop != null) {
            themeBackdrop.setImageDrawable(null);
            themeBackdrop.setBackgroundColor(bg);
        }

        root.setBackgroundColor(bg);
        topBar.setBackgroundColor(bg);
        bottomBar.setBackgroundColor(surface);

        urlBar.setTextColor(text);
        urlBar.setHintTextColor(hint);
        urlBar.setBackground(roundedBackground(surface2, 21f));

        btnBack.setColorFilter(text);
        btnForward.setColorFilter(text);
        btnReload.setColorFilter(text);

        progress.setProgressTintList(ColorStateList.valueOf(accent));
        progress.setProgressBackgroundTintList(ColorStateList.valueOf(surface2));
        ProgressBar ring = findViewById(R.id.loadingRing);
        if (ring != null) {
            ring.setIndeterminateTintList(ColorStateList.valueOf(accent));
        }
        if (loadingOverlay != null) {
            loadingOverlay.setBackgroundColor(dark ? 0x33000000 : 0x33FFFFFF);
        }
        if (loadingCard != null) {
            loadingCard.setBackground(cardBackground(surface, surface2));
        }
        if (loadingText != null) {
            loadingText.setTextColor(dim);
        }

        setSystemBars(bg, surface, !dark);
        updateBars(webView == null ? null : webView.getUrl());
        applyPageTheme();
    }

    private GradientDrawable roundedBackground(int color, float radiusDp) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(dp(radiusDp));
        return drawable;
    }

    private GradientDrawable cardBackground(int color, int stroke) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(dp(20));
        drawable.setStroke(dp(1), stroke);
        return drawable;
    }

    private void applyPageTheme() {
        try {
            String url = webView == null ? null : webView.getUrl();
            if (url != null && (url.startsWith(HOME_URL)
                    || url.startsWith(DOWNLOADS_URL)
                    || url.startsWith(ABOUT_URL))) {
                webView.evaluateJavascript(
                        "window.applyMiniTheme&&window.applyMiniTheme()", null);
            }
        } catch (Exception ignored) {
        }
    }

    private void setSystemBars(int status, int navigation, boolean lightBackground) {
        try {
            getWindow().setStatusBarColor(status);
            getWindow().setNavigationBarColor(navigation);
            View decor = getWindow().getDecorView();
            int flags = decor.getSystemUiVisibility();
            if (lightBackground) {
                flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
                        | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            } else {
                flags &= ~(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
                        | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
            }
            decor.setSystemUiVisibility(flags);
        } catch (Throwable ignored) {
        }
    }

    private void showLoading() {
        if (loadingOverlay == null) {
            return;
        }
        loadingOverlay.animate().cancel();
        loadingOverlay.setAlpha(0f);
        loadingOverlay.setVisibility(View.VISIBLE);
        loadingOverlay.animate().alpha(1f).setDuration(120).start();
    }

    private void hideLoading() {
        if (loadingOverlay == null || loadingOverlay.getVisibility() != View.VISIBLE) {
            return;
        }
        loadingOverlay.animate().cancel();
        loadingOverlay.animate().alpha(0f).setDuration(150)
                .withEndAction(() -> {
                    if (loadingOverlay != null) {
                        loadingOverlay.setVisibility(View.GONE);
                    }
                })
                .start();
    }

    private File themeImageFile() {
        return new File(new File(getFilesDir(), "theme"), "bg.jpg");
    }

    private void loadThemeBitmap(final int generation) {
        final File file = themeImageFile();
        final long stamp = file.lastModified() * 31 + file.length();
        if (themeBitmap != null && themeBitmapStamp == stamp) {
            themeBackdrop.setImageBitmap(themeBitmap);
            return;
        }
        final int target = Math.max(720, getResources().getDisplayMetrics().widthPixels);
        new Thread(() -> {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(file.getAbsolutePath(), bounds);
            int sample = 1;
            while (bounds.outWidth / (sample * 2) >= target) {
                sample *= 2;
            }
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inSampleSize = sample;
            Bitmap bitmap = BitmapFactory.decodeFile(file.getAbsolutePath(), options);
            if (bitmap == null) {
                return;
            }
            runOnUiThread(() -> {
                if (generation != themeGeneration || isFinishing() || isDestroyed()) {
                    bitmap.recycle();
                    return;
                }
                if (themeBitmap != null) {
                    themeBitmap.recycle();
                }
                themeBitmap = bitmap;
                themeBitmapStamp = stamp;
                themeBackdrop.setImageBitmap(bitmap);
            });
        }, "theme-bitmap").start();
    }

    private void saveThemeImage(Uri uri) {
        new Thread(() -> {
            try {
                File dir = new File(getFilesDir(), "theme");
                if (!dir.exists() && !dir.mkdirs()) {
                    throw new IOException("no theme dir");
                }
                File out = new File(dir, "bg.jpg");

                BitmapFactory.Options bounds = new BitmapFactory.Options();
                bounds.inJustDecodeBounds = true;
                try (InputStream in = getContentResolver().openInputStream(uri)) {
                    BitmapFactory.decodeStream(in, null, bounds);
                }
                int sample = 1;
                while (bounds.outWidth / (sample * 2) >= 1440) {
                    sample *= 2;
                }
                BitmapFactory.Options options = new BitmapFactory.Options();
                options.inSampleSize = sample;
                Bitmap bitmap;
                try (InputStream in = getContentResolver().openInputStream(uri)) {
                    bitmap = BitmapFactory.decodeStream(in, null, options);
                }
                if (bitmap == null) {
                    throw new IOException("decode failed");
                }
                try (FileOutputStream fos = new FileOutputStream(out)) {
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 88, fos);
                }
                bitmap.recycle();
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) {
                        return;
                    }
                    prefs.setTheme(6);
                    applyTheme();
                    toast("Background image set");
                });
            } catch (Exception e) {
                runOnUiThread(() -> toast("Could not use that image"));
            }
        }, "theme-save").start();
    }

    private void pickThemeImage() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("image/*");
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            startActivityForResult(intent, REQ_THEME_IMAGE);
        } catch (ActivityNotFoundException e) {
            toast("No gallery app found");
        }
    }

    private void showThemeDialog() {
        final String[] items = {
                "Dark (default)",
                "AMOLED black",
                "Ocean gradient",
                "Sunset gradient",
                "Forest gradient",
                "Custom gradient...",
                "Background image...",
                "Reset theme"
        };
        new AlertDialog.Builder(this)
                .setTitle("Theme")
                .setItems(items, (dialog, which) -> {
                    switch (which) {
                        case 0:
                            setThemeMode(0);
                            break;
                        case 1:
                            setThemeMode(1);
                            break;
                        case 2:
                            setThemeGradient(0xFF0F2027, 0xFF2C5364);
                            break;
                        case 3:
                            setThemeGradient(0xFF2A0845, 0xFFC33764);
                            break;
                        case 4:
                            setThemeGradient(0xFF0B3D2E, 0xFF1E6F5C);
                            break;
                        case 5:
                            pickCustomGradient();
                            break;
                        case 6:
                            pickThemeImage();
                            break;
                        case 7:
                            resetTheme();
                            break;
                    }
                })
                .show();
    }

    private void setThemeMode(int mode) {
        prefs.setTheme(mode);
        applyTheme();
    }

    private void setThemeGradient(int start, int end) {
        prefs.setTheme(5);
        prefs.setThemeGradient(start, end);
        applyTheme();
        toast("Gradient theme applied");
    }

    private void resetTheme() {
        prefs.setTheme(0);
        prefs.setThemeGradient(0xFF0F2027, 0xFF2C5364);
        File image = themeImageFile();
        if (image.exists()) {
            image.delete();
        }
        applyTheme();
        toast("Theme reset");
    }

    private void pickCustomGradient() {
        pickColor("Start color", start ->
                pickColor("End color", end -> setThemeGradient(start, end)));
    }

    private void pickColor(String title, IntConsumer done) {
        final int[] colors = {
                0xFF0E1014, 0xFF1B1F2A, 0xFF0F2027, 0xFF2C5364,
                0xFF2A0845, 0xFF6A11CB, 0xFF7F1D2E, 0xFFFF512F,
                0xFF0B3D2E, 0xFF1E6F5C, 0xFF3A1C71, 0xFFD76D77
        };
        final String[] names = {
                "Black", "Charcoal", "Deep teal", "Steel blue",
                "Deep purple", "Violet", "Crimson", "Orange",
                "Forest", "Emerald", "Indigo", "Rose"
        };
        final String[] entries = new String[names.length + 1];
        System.arraycopy(names, 0, entries, 0, names.length);
        entries[names.length] = "Custom hex...";
        new AlertDialog.Builder(this)
                .setTitle(title)
                .setItems(entries, (dialog, which) -> {
                    if (which == names.length) {
                        inputHex(title, done);
                    } else {
                        done.accept(colors[which]);
                    }
                })
                .show();
    }

    private void inputHex(String title, IntConsumer done) {
        EditText input = new EditText(this);
        input.setHint("#RRGGBB");
        input.setSingleLine(true);
        int pad = (int) (20 * getResources().getDisplayMetrics().density);
        input.setPadding(pad, pad / 2, pad, pad / 2);
        new AlertDialog.Builder(this)
                .setTitle(title)
                .setView(input)
                .setPositiveButton("OK", (dialog, which) -> {
                    try {
                        done.accept(Color.parseColor(input.getText().toString().trim()));
                    } catch (Exception e) {
                        toast("Use a color like #2C5364");
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private static String colorHex(int color) {
        return String.format(Locale.ROOT, "#%06X", 0xFFFFFF & color);
    }

    private void showMenu(View anchor) {
        ContextThemeWrapper themed = new ContextThemeWrapper(this,
                prefs.dark() ? android.R.style.Theme_Material
                        : android.R.style.Theme_Material_Light);
        PopupMenu pm = new PopupMenu(themed, anchor);
        try {
            java.lang.reflect.Field field = PopupMenu.class.getDeclaredField("mPopup");
            field.setAccessible(true);
            Object helper = field.get(pm);
            if (helper != null) {
                helper.getClass().getMethod("setForceShowIcon", boolean.class)
                        .invoke(helper, true);
            }
        } catch (Throwable ignored) {
        }

        pm.getMenu().add(0, 1, 0, "Add custom shortcut")
                .setIcon(R.drawable.ic_menu_shortcut);
        pm.getMenu().add(0, 2, 1, "Downloads")
                .setIcon(R.drawable.ic_menu_download);
        pm.getMenu().add(0, 8, 2, "Download video from this page")
                .setIcon(R.drawable.ic_menu_download);
        pm.getMenu().add(0, 9, 3, "Download folder")
                .setIcon(R.drawable.ic_menu_folder);
        pm.getMenu().add(0, 3, 4, prefs.dark()
                        ? "Switch to light theme" : "Switch to dark theme")
                .setIcon(R.drawable.ic_menu_theme);
        pm.getMenu().add(0, 4, 5, "Desktop site")
                .setIcon(R.drawable.ic_menu_desktop)
                .setCheckable(true).setChecked(prefs.desktop());
        pm.getMenu().add(0, 5, 6, "Google account")
                .setIcon(R.drawable.ic_menu_account);
        pm.getMenu().add(0, 6, 7, "Clear browsing data")
                .setIcon(R.drawable.ic_menu_clear);
        pm.getMenu().add(0, 7, 8, "About AdBerry")
                .setIcon(R.drawable.ic_menu_info);

        pm.setOnMenuItemClickListener(item -> {
            switch (item.getItemId()) {
                case 1:
                    showShortcutDialog();
                    return true;
                case 2:
                    openDownloadsPage();
                    return true;
                case 8:
                    openMediaDownload();
                    return true;
                case 9:
                    pickMediaFolder();
                    return true;
                case 3:
                    toggleTheme();
                    return true;
                case 4:
                    toggleDesktop();
                    return true;
                case 5:
                    openGoogleAccount();
                    return true;
                case 6:
                    confirmClear();
                    return true;
                case 7:
                    showAbout();
                    return true;
                default:
                    return false;
            }
        });
        pm.show();
    }

    private void toggleTheme() {
        prefs.setDark(!prefs.dark());
        applyTheme();
        toast(prefs.dark() ? "Dark theme" : "Light theme");
    }

    private void toggleDesktop() {
        boolean desktop = !prefs.desktop();
        prefs.setDesktop(desktop);
        webView.getSettings().setUserAgentString(desktop ? DESKTOP_UA : defaultUA);
        webView.reload();
        toast(desktop ? "Desktop site on" : "Desktop site off");
    }

    private void toggleAdblock() {
        boolean on = !adBlocker.isEnabled();
        adBlocker.setEnabled(on);
        prefs.setAdblock(on);
        webView.reload();
        toast(on ? "Ad blocking on" : "Ad blocking off");
    }

    private void toggleAdult() {
        boolean on = !prefs.blockAdult();
        prefs.setBlockAdult(on);
        adBlocker.setAdultEnabled(on);
        applyRestrictedMode(on);
        webView.reload();
        toast(on ? "18+ blocking on" : "18+ blocking off");
    }

    /**
     * YouTube reads Restricted Mode from its PREF cookie. Google SafeSearch is
     * appended by navigate() and by the home page form.
     */
    private void applyRestrictedMode(boolean on) {
        try {
            CookieManager cookies = CookieManager.getInstance();
            String value = on
                    ? "PREF=f6=40000000; path=/; Secure"
                    : "PREF=f6=0; path=/; Secure";
            cookies.setCookie("https://www.youtube.com", value);
            cookies.setCookie("https://m.youtube.com", value);
            cookies.setCookie("https://youtube.com", value);
            cookies.flush();
        } catch (Throwable ignored) {
        }
    }

    private void openDownloadsPage() {
        webView.loadUrl(DOWNLOADS_URL);
    }

    // ------------------------------------------------------- media downloads

    private void updateDownloadButton(String url) {
        if (btnDownload == null) {
            return;
        }
        boolean visible = url != null && !isInternal(url)
                && (MediaUrls.supported(url) || pageHasVideo);
        btnDownload.setVisibility(visible ? View.VISIBLE : View.GONE);
    }

    private void openMediaDownload() {
        String page = webView == null ? null : webView.getUrl();
        if (page == null || isInternal(page)) {
            toast("Open a video page first");
            return;
        }
        if (mediaFetching) {
            toast("Still reading the available formats");
            return;
        }
        if (MediaUrls.drm(page)) {
            showMediaError(page, "This service streams with DRM, so yt-dlp can't download it.");
            return;
        }
        // Pages the engine doesn't know can still hold a plain <video> stream.
        String target = page;
        if (!MediaUrls.supported(page) && detectedMediaUrl != null
                && (detectedMediaUrl.startsWith("http://")
                || detectedMediaUrl.startsWith("https://"))) {
            target = detectedMediaUrl;
        }
        final String url = target;
        mediaFetching = true;
        final int token = ++mediaFetchToken;

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(android.view.Gravity.CENTER);
        box.setPadding(dp(24), dp(22), dp(24), dp(8));
        ProgressBar spinner = new ProgressBar(this);
        spinner.setIndeterminateTintList(ColorStateList.valueOf(getColor(R.color.accent)));
        box.addView(spinner, new LinearLayout.LayoutParams(dp(42), dp(42)));
        TextView label = new TextView(this);
        label.setText("Reading available formats\u2026");
        label.setTextSize(14);
        label.setTextColor(prefs.dark() ? getColor(R.color.text) : getColor(R.color.light_text));
        label.setGravity(android.view.Gravity.CENTER);
        label.setPadding(0, dp(10), 0, dp(2));
        box.addView(label);
        TextView hint = new TextView(this);
        hint.setText(DownloadEngine.isReady()
                ? "yt-dlp is asking the site for its format list."
                : "First run prepares yt-dlp and FFmpeg. This can take a few seconds.");
        hint.setTextSize(11);
        hint.setTextColor(prefs.dark() ? getColor(R.color.text_dim)
                : getColor(R.color.light_text_dim));
        hint.setGravity(android.view.Gravity.CENTER);
        box.addView(hint);

        AlertDialog.Builder builder = new AlertDialog.Builder(this, dialogTheme())
                .setTitle("Prepare download")
                .setView(box)
                .setNegativeButton("Cancel", null);
        mediaLoadingDialog = builder.create();
        styleDialog(mediaLoadingDialog);
        mediaLoadingDialog.setOnDismissListener(d -> {
            if (mediaFetching) {
                mediaFetching = false;
                mediaFetchToken++;
            }
        });
        mediaLoadingDialog.show();

        DownloadEngine.fetchFormats(this, url, new DownloadEngine.FetchCallback() {
            @Override
            public void onFormats(MediaInfo info) {
                if (token != mediaFetchToken) {
                    return;
                }
                mediaFetching = false;
                if (mediaLoadingDialog != null) {
                    mediaLoadingDialog.dismiss();
                    mediaLoadingDialog = null;
                }
                if (info.videos.size() <= 1 && info.audios.isEmpty()) {
                    showMediaError(url, "No downloadable video or audio was found on this page.");
                    return;
                }
                mediaPicker = new MediaPickerDialog(MainActivity.this, prefs, info, url,
                        new MediaPickerDialog.Listener() {
                            @Override
                            public void onDownload(MediaJob job) {
                                startMediaJob(job);
                            }

                            @Override
                            public void onPickFolder() {
                                pickMediaFolder();
                            }
                        });
                mediaPicker.show();
            }

            @Override
            public void onError(String message) {
                if (token != mediaFetchToken) {
                    return;
                }
                mediaFetching = false;
                if (mediaLoadingDialog != null) {
                    mediaLoadingDialog.dismiss();
                    mediaLoadingDialog = null;
                }
                showMediaError(url, message);
            }
        });
    }

    private void showMediaError(String url, String message) {
        AlertDialog.Builder builder = new AlertDialog.Builder(this, dialogTheme())
                .setTitle("Can't read this video")
                .setMessage(message)
                .setPositiveButton("Retry", (d, w) -> openMediaDownload())
                .setNeutralButton("Downloads", (d, w) -> openDownloadsPage())
                .setNegativeButton("Close", null);
        AlertDialog dialog = builder.create();
        styleDialog(dialog);
        dialog.show();
    }

    private void startMediaJob(MediaJob job) {
        MediaJobStore.saveNow(this, job);
        MediaDownloadService.start(this, job.id);
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(
                    new String[]{android.Manifest.permission.POST_NOTIFICATIONS},
                    REQ_NOTIFICATIONS);
        }
        toast("Download started \u00b7 " + job.qualityLabel);
    }

    private void pickMediaFolder() {
        try {
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                    | Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                    | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
            startActivityForResult(intent, REQ_MEDIA_FOLDER);
        } catch (Exception e) {
            toast("This device has no folder picker");
        }
    }

    private void openMediaFile(String uriString, String mime) {
        if (uriString == null || uriString.isEmpty()) {
            toast("File is not ready yet");
            return;
        }
        try {
            Uri uri = Uri.parse(uriString);
            Intent intent = new Intent(Intent.ACTION_VIEW);
            intent.setDataAndType(uri, mime == null || mime.isEmpty() ? "*/*" : mime);
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(intent);
        } catch (ActivityNotFoundException e) {
            toast("No app can open this file");
        } catch (Exception e) {
            toast("Can't open this file");
        }
    }

    private void openGoogleAccount() {
        googleSignIn = true;
        webView.getSettings().setUserAgentString(CHROME_UA);
        webView.loadUrl(GOOGLE_ACCOUNT_URL);
        toast("Sign in with Google; YouTube will use this account");
    }

    private void confirmClear() {
        new AlertDialog.Builder(this, dialogTheme())
                .setTitle("Clear browsing data?")
                .setMessage("Cache, history, form data and site storage will be cleared. "
                        + "Logins, saved accounts and downloads stay.")
                .setPositiveButton("Clear", (d, w) -> clearBrowsingData())
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void clearBrowsingData() {
        // Cookies are intentionally kept, so Google/YouTube and every other
        // signed-in site stay logged in after a clear.
        CookieManager.getInstance().flush();
        webView.clearCache(true);
        webView.clearHistory();
        webView.clearFormData();
        clearSiteStorage();

        File image = themeImageFile();
        if (image.exists()) {
            image.delete();
        }
        prefs.setDesktop(false);
        webView.getSettings().setUserAgentString(defaultUA);
        adBlocker.resetCount();
        applyTheme();
        toast("Browsing data cleared. Logins kept.");
    }

    /** Deletes site storage for normal sites but not Google/YouTube or AdBerry. */
    private void clearSiteStorage() {
        WebStorage storage = WebStorage.getInstance();
        if (storage == null) {
            return;
        }
        storage.getOrigins(origins -> {
            if (origins == null) {
                return;
            }
            for (Object key : origins.keySet()) {
                if (!(key instanceof String)) {
                    continue;
                }
                String origin = (String) key;
                if (origin == null) {
                    continue;
                }
                String value = origin.toLowerCase(Locale.ROOT);
                if (value.contains("google.") || value.contains("youtube.")
                        || value.contains("youtu.be")
                        || value.contains("appassets.androidplatform.net")) {
                    continue;
                }
                try {
                    storage.deleteOrigin(origin);
                } catch (Exception ignored) {
                }
            }
        });
    }

    private void showSecureDns() {
        new AlertDialog.Builder(this)
                .setTitle("Secure DNS")
                .setMessage("Android controls DNS for the whole phone, so AdBerry can open "
                        + "the screen but cannot force the setting.\n\n"
                        + "1. Tap Open settings\n"
                        + "2. Choose Private DNS provider hostname\n"
                        + "3. Enter:\nfamily.cloudflare-dns.com\n\n"
                        + "This encrypts DNS and blocks adult content and malware in "
                        + "every app, including this browser.")
                .setPositiveButton("Open settings", (d, w) -> openPrivateDnsSettings())
                .setNeutralButton("Copy hostname",
                        (d, w) -> copyText("family.cloudflare-dns.com", "DNS hostname copied"))
                .setNegativeButton("Close", null)
                .show();
    }

    private void openPrivateDnsSettings() {
        try {
            Intent intent;
            if (Build.VERSION.SDK_INT >= 28) {
                intent = new Intent("android.settings.PRIVATE_DNS_SETTINGS");
            } else {
                intent = new Intent(android.provider.Settings.ACTION_WIRELESS_SETTINGS);
            }
            startActivity(intent);
        } catch (Exception e) {
            toast("Open Settings > Network > Private DNS");
        }
    }

    private void copyText(String text, String message) {
        try {
            ClipboardManager manager =
                    (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            if (manager != null) {
                manager.setPrimaryClip(ClipData.newPlainText("AdBerry", text));
                toast(message);
            }
        } catch (Exception ignored) {
        }
    }

    private void showAbout() {
        webView.loadUrl(ABOUT_URL);
    }

    /**
     * Adds a website to the home screen shortcuts. Opened by long pressing or
     * dragging upward on the YouTube button in the bottom bar.
     */
    private void showShortcutDialog() {
        int pad = dp(20);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(pad, dp(8), pad, 0);

        TextView hint = new TextView(this);
        hint.setText("This link appears in the shortcut grid on the home screen.");
        hint.setTextSize(12);
        hint.setAlpha(0.7f);
        hint.setPadding(0, 0, 0, dp(10));
        box.addView(hint);

        EditText name = new EditText(this);
        name.setHint("Name (optional)");
        name.setSingleLine(true);
        name.setTextSize(15);
        box.addView(name, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));

        EditText url = new EditText(this);
        url.setHint("example.com");
        url.setSingleLine(true);
        url.setTextSize(15);
        url.setInputType(android.text.InputType.TYPE_TEXT_VARIATION_URI);
        box.addView(url, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));

        AlertDialog dialog = new AlertDialog.Builder(this, dialogTheme())
                .setTitle("Add a website")
                .setView(box)
                .setPositiveButton("Add", null)
                .setNegativeButton("Cancel", null)
                .create();
        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(v -> {
                    String address = normalizeShortcutUrl(url.getText().toString());
                    if (address == null) {
                        url.setError("Enter a website like example.com");
                        return;
                    }
                    String label = name.getText().toString().trim();
                    if (label.isEmpty()) {
                        label = shortcutHost(address);
                    }
                    if (label.length() > 30) {
                        label = label.substring(0, 30);
                    }
                    String updated = prefs.addShortcut(label, address);
                    if (updated == null) {
                        toast("You can add up to 20 shortcuts");
                        return;
                    }
                    if (webView != null && webView.getUrl() != null
                            && webView.getUrl().startsWith(HOME_URL)) {
                        webView.evaluateJavascript(
                                "window.reloadShortcuts&&window.reloadShortcuts()", null);
                    }
                    toast("Shortcut added");
                    dialog.dismiss();
                }));
        dialog.show();
        styleDialog(dialog);
    }

    /** Matches alert dialogs to the current dark/light palette and red accent. */
    private void styleDialog(AlertDialog dialog) {
        boolean dark = prefs.dark();
        int surface = dark ? getColor(R.color.surface) : getColor(R.color.light_bg);
        int line = dark ? getColor(R.color.surface2) : getColor(R.color.light_surface2);
        int accent = getColor(R.color.accent);
        int text = dark ? getColor(R.color.text) : getColor(R.color.light_text);
        int dim = dark ? getColor(R.color.text_dim) : getColor(R.color.light_text_dim);

        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(cardBackground(surface, line));
        }
        Button positive = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
        if (positive != null) {
            positive.setTextColor(accent);
        }
        Button negative = dialog.getButton(AlertDialog.BUTTON_NEGATIVE);
        if (negative != null) {
            negative.setTextColor(dim);
        }
        Button neutral = dialog.getButton(AlertDialog.BUTTON_NEUTRAL);
        if (neutral != null) {
            neutral.setTextColor(dim);
        }
        TextView title = dialog.findViewById(
                getResources().getIdentifier("alertTitle", "id", "android"));
        if (title != null) {
            title.setTextColor(text);
        }
        TextView message = dialog.findViewById(android.R.id.message);
        if (message != null) {
            message.setTextColor(dim);
        }
    }

    private int dialogTheme() {
        return prefs.dark() ? android.R.style.Theme_Material_Dialog_Alert
                : android.R.style.Theme_Material_Light_Dialog_Alert;
    }

    private static String normalizeShortcutUrl(String raw) {
        String value = raw == null ? "" : raw.trim();
        if (value.isEmpty()) {
            return null;
        }
        if (!value.matches("(?i)^https?://.*")) {
            value = "https://" + value;
        }
        if (!value.matches("(?i)^https?://[^\\s/]+\\.[^\\s/]+.*")) {
            return null;
        }
        return value;
    }

    private static String shortcutHost(String url) {
        try {
            String host = Uri.parse(url).getHost();
            if (host == null || host.isEmpty()) {
                return url;
            }
            return host.startsWith("www.") ? host.substring(4) : host;
        } catch (Exception e) {
            return url;
        }
    }

    private final class ThemeBridge {
        @JavascriptInterface
        public int mode() {
            return prefs.dark() ? 0 : 1;
        }

        @JavascriptInterface
        public boolean dark() {
            return prefs.dark();
        }

        @JavascriptInterface
        public String accent() {
            return colorHex(getColor(R.color.accent));
        }

        @JavascriptInterface
        public void toggle() {
            runOnUiThread(() -> {
                prefs.setDark(!prefs.dark());
                applyTheme();
            });
        }

        @JavascriptInterface
        public String start() {
            return colorHex(prefs.themeStart());
        }

        @JavascriptInterface
        public String end() {
            return colorHex(prefs.themeEnd());
        }

        @JavascriptInterface
        public String image() {
            if (prefs.theme() != 6) {
                return "";
            }
            File file = themeImageFile();
            if (!file.exists()) {
                return "";
            }
            return THEME_IMAGE_URL + "?v=" + file.lastModified() + "-" + file.length();
        }
    }

    private final class AdblockBridge {
        @JavascriptInterface
        public boolean enabled() {
            return prefs.adblock();
        }

        @JavascriptInterface
        public boolean adult() {
            return prefs.blockAdult();
        }
    }

    private final class ShortcutsBridge {
        @JavascriptInterface
        public String list() {
            return prefs.shortcutsJson();
        }

        @JavascriptInterface
        public String add(String name, String url) {
            String cleanUrl = normalizeShortcutUrl(url);
            if (cleanUrl == null) {
                return prefs.shortcutsJson();
            }
            String cleanName = name == null ? "" : name.trim();
            if (cleanName.isEmpty()) {
                cleanName = shortcutHost(cleanUrl);
            }
            if (cleanName.length() > 30) {
                cleanName = cleanName.substring(0, 30);
            }
            String updated = prefs.addShortcut(cleanName, cleanUrl);
            return updated == null ? prefs.shortcutsJson() : updated;
        }

        @JavascriptInterface
        public String remove(int index) {
            return prefs.removeShortcut(index);
        }
    }

    /** Lets the home page header gear open the same native popup menu. */
    private final class UiBridge {
        @JavascriptInterface
        public void openMenu() {
            runOnUiThread(() -> showMenu(findViewById(R.id.navMenu)));
        }
    }

    private final class MediaBridge {

        @JavascriptInterface
        public void detect(String pageUrl, String mediaUrl, String poster) {
            ui.post(() -> {
                if (webView == null || pageUrl == null) {
                    return;
                }
                String current = webView.getUrl();
                if (current == null) {
                    return;
                }
                try {
                    if (!Uri.parse(pageUrl).getHost().equals(Uri.parse(current).getHost())) {
                        return;
                    }
                } catch (Exception ignored) {
                }
                pageHasVideo = true;
                detectedMediaUrl = mediaUrl == null ? "" : mediaUrl;
                updateDownloadButton(current);
            });
        }

        @JavascriptInterface
        public String list() {
            if (!downloadsPageVisible) {
                return "[]";
            }
            return MediaJobStore.json(MainActivity.this);
        }

        @JavascriptInterface
        public String folder() {
            return MediaPublisher.folderLabel(MainActivity.this, prefs.mediaDest());
        }

        @JavascriptInterface
        public String status() {
            return DownloadEngine.statusText();
        }

        @JavascriptInterface
        public String cancel(String id) {
            DownloadEngine.cancel(MainActivity.this, id);
            return MediaJobStore.json(MainActivity.this);
        }

        @JavascriptInterface
        public String retry(String id) {
            MediaJob job = MediaJobStore.get(MainActivity.this, id);
            if (job != null && !job.active()) {
                DownloadEngine.clearCanceled(id);
                job.status = MediaJob.QUEUED;
                job.error = "";
                job.progress = 0;
                job.doneBytes = 0;
                job.totalBytes = 0;
                job.speed = 0;
                job.etaSeconds = -1;
                job.finishedAt = 0;
                MediaJobStore.saveNow(MainActivity.this, job);
                MediaDownloadService.start(MainActivity.this, id);
                ui.post(() -> {
                    if (Build.VERSION.SDK_INT >= 33
                            && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
                            != PackageManager.PERMISSION_GRANTED) {
                        requestPermissions(
                                new String[]{android.Manifest.permission.POST_NOTIFICATIONS},
                                REQ_NOTIFICATIONS);
                    }
                });
            }
            return MediaJobStore.json(MainActivity.this);
        }

        @JavascriptInterface
        public String remove(String id) {
            MediaJob job = MediaJobStore.get(MainActivity.this, id);
            if (job != null && job.active()) {
                DownloadEngine.cancel(MainActivity.this, id);
            }
            if (job != null && !job.active()) {
                MediaPublisher.delete(MainActivity.this, job);
            }
            MediaJobStore.remove(MainActivity.this, id);
            return MediaJobStore.json(MainActivity.this);
        }

        @JavascriptInterface
        public String open(String id) {
            MediaJob job = MediaJobStore.get(MainActivity.this, id);
            if (job != null) {
                ui.post(() -> openMediaFile(job.fileUri, job.mime));
            }
            return MediaJobStore.json(MainActivity.this);
        }

        @JavascriptInterface
        public String clearFinished() {
            MediaJobStore.clearFinished(MainActivity.this);
            return MediaJobStore.json(MainActivity.this);
        }

        @JavascriptInterface
        public void pickFolder() {
            ui.post(MainActivity.this::pickMediaFolder);
        }

        @JavascriptInterface
        public void updateEngine() {
            DownloadEngine.retryInit();
            ui.post(() -> toast("Updating yt-dlp\u2026"));
            DownloadEngine.updateEngine(MainActivity.this,
                    message -> toast(message));
        }

        @JavascriptInterface
        public void openPicker() {
            ui.post(MainActivity.this::openMediaDownload);
        }
    }

    private final class DownloadBridge {
        @JavascriptInterface
        public String list() {
            if (!downloadsPageVisible) {
                return "[]";
            }
            return downloadsJson();
        }

        @JavascriptInterface
        public String open(long id) {
            if (!downloadsPageVisible) {
                return "[]";
            }
            ui.post(() -> openDownloadedFile(id));
            return downloadsJson();
        }

        @JavascriptInterface
        public String remove(long id) {
            if (!downloadsPageVisible) {
                return "[]";
            }
            prefs.removeDownloadId(id);
            ui.post(() -> {
                try {
                    DownloadManager manager =
                            (DownloadManager) getSystemService(DOWNLOAD_SERVICE);
                    if (manager != null) {
                        manager.remove(id);
                    }
                } catch (Exception ignored) {
                }
            });
            return downloadsJson();
        }
    }

    private String downloadsJson() {
        JSONArray array = new JSONArray();
        DownloadManager manager = (DownloadManager) getSystemService(DOWNLOAD_SERVICE);
        if (manager == null) {
            return array.toString();
        }
        for (long id : prefs.downloadIds()) {
            Cursor cursor = null;
            try {
                cursor = manager.query(new DownloadManager.Query().setFilterById(id));
                if (cursor == null || !cursor.moveToFirst()) {
                    prefs.removeDownloadId(id);
                    continue;
                }
                JSONObject item = new JSONObject();
                item.put("id", id);
                item.put("name", column(cursor, DownloadManager.COLUMN_TITLE));
                int status = cursor.getInt(
                        cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS));
                item.put("status", status);
                item.put("statusText", statusText(status));
                long total = cursor.getLong(
                        cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES));
                long done = cursor.getLong(
                        cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR));
                item.put("total", total);
                item.put("done", done);
                item.put("mime", column(cursor, DownloadManager.COLUMN_MEDIA_TYPE));
                array.put(item);
            } catch (Exception ignored) {
            } finally {
                if (cursor != null) {
                    cursor.close();
                }
            }
        }
        return array.toString();
    }

    private static String column(Cursor cursor, String name) {
        int index = cursor.getColumnIndex(name);
        return index >= 0 && !cursor.isNull(index) ? cursor.getString(index) : "";
    }

    private static String statusText(int status) {
        switch (status) {
            case DownloadManager.STATUS_PENDING:
                return "Waiting";
            case DownloadManager.STATUS_RUNNING:
                return "Downloading";
            case DownloadManager.STATUS_PAUSED:
                return "Paused";
            case DownloadManager.STATUS_SUCCESSFUL:
                return "Completed";
            case DownloadManager.STATUS_FAILED:
                return "Failed";
            default:
                return "Unknown";
        }
    }

    private void openDownloadedFile(long id) {
        try {
            DownloadManager manager = (DownloadManager) getSystemService(DOWNLOAD_SERVICE);
            if (manager == null) {
                return;
            }
            Uri uri = manager.getUriForDownloadedFile(id);
            if (uri == null) {
                toast("File is not ready yet");
                return;
            }
            String mime = null;
            Cursor cursor = manager.query(new DownloadManager.Query().setFilterById(id));
            if (cursor != null) {
                try {
                    if (cursor.moveToFirst()) {
                        mime = column(cursor, DownloadManager.COLUMN_MEDIA_TYPE);
                    }
                } finally {
                    cursor.close();
                }
            }
            Intent intent = new Intent(Intent.ACTION_VIEW);
            intent.setDataAndType(uri, mime != null && !mime.isEmpty() ? mime : "*/*");
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(intent);
        } catch (ActivityNotFoundException e) {
            toast("No app can open this file");
        } catch (Exception e) {
            toast("Can't open this file");
        }
    }

    private static final Map<String, String> MIME_TO_EXT = new HashMap<>();
    private static final Map<String, String> EXT_TO_MIME = new HashMap<>();

    static {
        putMime("video/mp4", "mp4");
        putMime("video/x-matroska", "mkv");
        putMime("video/matroska", "mkv");
        putMime("video/webm", "webm");
        putMime("video/x-msvideo", "avi");
        putMime("video/avi", "avi");
        putMime("video/quicktime", "mov");
        putMime("video/x-flv", "flv");
        putMime("video/x-ms-wmv", "wmv");
        putMime("video/x-m4v", "m4v");
        putMime("video/mpeg", "mpg");
        putMime("video/mp2t", "ts");
        putMime("video/3gpp", "3gp");
        putMime("video/ogg", "ogv");
        putMime("application/vnd.apple.mpegurl", "m3u8");
        putMime("application/x-mpegurl", "m3u8");
        putMime("audio/mpeg", "mp3");
        putMime("audio/mp4", "m4a");
        putMime("audio/x-m4a", "m4a");
        putMime("audio/aac", "aac");
        putMime("audio/flac", "flac");
        putMime("audio/x-flac", "flac");
        putMime("audio/wav", "wav");
        putMime("audio/x-wav", "wav");
        putMime("audio/ogg", "ogg");
        putMime("audio/opus", "opus");
        putMime("audio/x-ms-wma", "wma");
        putMime("image/jpeg", "jpg");
        putMime("image/png", "png");
        putMime("image/gif", "gif");
        putMime("image/webp", "webp");
        putMime("image/bmp", "bmp");
        putMime("image/svg+xml", "svg");
        putMime("image/heic", "heic");
        putMime("image/avif", "avif");
        putMime("application/pdf", "pdf");
        putMime("application/zip", "zip");
        putMime("application/x-zip-compressed", "zip");
        putMime("application/vnd.rar", "rar");
        putMime("application/x-7z-compressed", "7z");
        putMime("application/gzip", "gz");
        putMime("application/x-tar", "tar");
        putMime("application/vnd.android.package-archive", "apk");
        putMime("text/plain", "txt");
        putMime("text/csv", "csv");
        putMime("text/html", "html");
        putMime("application/json", "json");
        putMime("application/msword", "doc");
        putMime("application/vnd.openxmlformats-officedocument.wordprocessingml.document", "docx");
        putMime("application/vnd.ms-excel", "xls");
        putMime("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "xlsx");
        putMime("application/vnd.ms-powerpoint", "ppt");
        putMime("application/vnd.openxmlformats-officedocument.presentationml.presentation", "pptx");
        putMime("application/epub+zip", "epub");
        putMime("application/rtf", "rtf");
    }

    private static void putMime(String mime, String extension) {
        MIME_TO_EXT.put(mime, extension);
        if (!EXT_TO_MIME.containsKey(extension)) {
            EXT_TO_MIME.put(extension, mime);
        }
    }

    /**
     * Starts a download. When the URL, Content-Disposition and MIME type are
     * enough to name the file confidently it is enqueued immediately. When they
     * are not (the usual cause of ".bin" files) the file is probed first so it
     * is saved with the real extension and MIME type, as Chrome does.
     */
    private void startDownload(String url, String userAgent, String contentDisposition,
                               String mimeType) {
        String guessed = URLUtil.guessFileName(url, contentDisposition, mimeType);
        String known = confidentExtension(guessed, url, contentDisposition, mimeType);
        if (known != null) {
            enqueueResolved(url, userAgent, withExtension(guessed, known),
                    resolveMime(mimeType, known));
            return;
        }
        final String referer = webView != null ? webView.getUrl() : null;
        new Thread(() -> {
            SniffResult sniff = sniffDownload(url, userAgent, referer);
            String base = guessed;
            String extension = null;
            String mime = mimeType;
            if (sniff != null) {
                if (sniff.fileName != null && !sniff.fileName.trim().isEmpty()) {
                    base = sniff.fileName;
                }
                extension = sniff.extension;
                if (sniff.mime != null && !sniff.mime.isEmpty()) {
                    mime = sniff.mime;
                }
            }
            String name = extension != null ? withExtension(base, extension) : base;
            String resolved = resolveMime(mime,
                    extension != null ? extension : extFromName(name));
            ui.post(() -> enqueueResolved(url, userAgent, name, resolved));
        }, "minitube-download-probe").start();
    }

    private void enqueueResolved(String url, String userAgent, String rawName, String mimeType) {
        try {
            String name = safeFileName(rawName);
            DownloadManager.Request request = new DownloadManager.Request(Uri.parse(url));
            request.setMimeType(mimeType);
            request.setTitle(name);
            request.setDescription("Downloading...");
            request.setNotificationVisibility(
                    DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
            request.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, name);
            String cookie = CookieManager.getInstance().getCookie(url);
            if (cookie != null) {
                request.addRequestHeader("Cookie", cookie);
            }
            if (userAgent != null) {
                request.addRequestHeader("User-Agent", userAgent);
            }
            DownloadManager manager = (DownloadManager) getSystemService(DOWNLOAD_SERVICE);
            if (manager != null) {
                long id = manager.enqueue(request);
                prefs.addDownloadId(id);
                toast("Download started");
                ui.postDelayed(this::openDownloadsPage, 600);
            }
        } catch (Exception e) {
            toast("Download failed");
        }
    }

    private static String confidentExtension(String guessed, String url,
                                             String contentDisposition, String mimeType) {
        String extension = extFromName(contentDispositionFilename(contentDisposition));
        if (isKnownExtension(extension)) return extension;
        extension = extFromName(guessed);
        if (isKnownExtension(extension)) return extension;
        extension = extensionFromUrl(url);
        if (isKnownExtension(extension)) return extension;
        extension = extensionForMime(mimeType);
        return isKnownExtension(extension) ? extension : null;
    }

    private static String extensionFromUrl(String url) {
        try {
            return extFromName(Uri.parse(url).getLastPathSegment());
        } catch (Exception e) {
            return null;
        }
    }

    private static String extFromName(String name) {
        if (name == null) return null;
        int slash = Math.max(name.lastIndexOf('/'), name.lastIndexOf('\\'));
        int dot = name.lastIndexOf('.');
        if (dot <= slash || dot >= name.length() - 1) return null;
        String extension = name.substring(dot + 1).toLowerCase(Locale.ROOT);
        int end = extension.length();
        for (int i = 0; i < extension.length(); i++) {
            char c = extension.charAt(i);
            if (!((c >= 'a' && c <= 'z') || (c >= '0' && c <= '9'))) {
                end = i;
                break;
            }
        }
        return end == 0 ? null : extension.substring(0, end);
    }

    private static boolean isKnownExtension(String extension) {
        return extension != null && EXT_TO_MIME.containsKey(extension);
    }

    private static String extensionForMime(String mimeType) {
        if (mimeType == null) return null;
        int semi = mimeType.indexOf(';');
        String key = (semi > 0 ? mimeType.substring(0, semi) : mimeType)
                .trim().toLowerCase(Locale.ROOT);
        String mapped = MIME_TO_EXT.get(key);
        if (mapped != null) return mapped;
        String guessed = android.webkit.MimeTypeMap.getSingleton()
                .getExtensionFromMimeType(key);
        if (guessed != null) {
            guessed = guessed.toLowerCase(Locale.ROOT);
            if (!guessed.equals("bin")) return guessed;
        }
        return null;
    }

    private static String mimeForExtension(String extension) {
        if (extension == null || extension.isEmpty()) return null;
        String key = extension.toLowerCase(Locale.ROOT);
        String mapped = EXT_TO_MIME.get(key);
        if (mapped != null) return mapped;
        return android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(key);
    }

    private static String resolveMime(String mimeType, String extension) {
        String fromExtension = mimeForExtension(extension);
        if (fromExtension != null) return fromExtension;
        if (mimeType != null && !mimeType.trim().isEmpty()) {
            return mimeType.trim();
        }
        return "application/octet-stream";
    }

    private static String withExtension(String name, String extension) {
        String safe = safeFileName(name);
        if (extension == null || extension.isEmpty()) return safe;
        String suffix = extension.toLowerCase(Locale.ROOT);
        int dot = safe.lastIndexOf('.');
        if (dot > 0 && dot < safe.length() - 1) {
            return safe.substring(0, dot + 1) + suffix;
        }
        return safe + "." + suffix;
    }

    private static String safeFileName(String name) {
        String cleaned = name == null ? "" : name.trim();
        if (cleaned.isEmpty()) cleaned = "download";
        StringBuilder safe = new StringBuilder(cleaned.length());
        for (int i = 0; i < cleaned.length(); i++) {
            char c = cleaned.charAt(i);
            boolean bad = c < 0x20 || c == 0x7F || c == '\\' || c == '/' || c == ':'
                    || c == '*' || c == '?' || c == '"' || c == '<' || c == '>'
                    || c == '|';
            safe.append(bad ? '_' : c);
        }
        cleaned = safe.toString().trim();
        if (cleaned.isEmpty()) cleaned = "download";
        if (cleaned.length() > 120) {
            int dot = cleaned.lastIndexOf('.');
            String extension = dot > 0 ? cleaned.substring(dot) : "";
            int keep = Math.max(1, 120 - extension.length());
            cleaned = cleaned.substring(0, keep) + extension;
        }
        return cleaned;
    }

    private static String contentDispositionFilename(String value) {
        if (value == null || value.isEmpty()) return null;
        String plain = null;
        int index = 0;
        while (index < value.length()) {
            int equals = value.indexOf('=', index);
            if (equals < 0) break;
            int semi = value.indexOf(';', equals + 1);
            String key = value.substring(index, equals).trim().toLowerCase(Locale.ROOT);
            String raw = (semi < 0 ? value.substring(equals + 1)
                    : value.substring(equals + 1, semi)).trim();
            if (key.endsWith("filename*")) {
                String decoded = decodeExtendedFilename(raw);
                if (decoded != null && !decoded.isEmpty()) return decoded;
            } else if (key.endsWith("filename")) {
                plain = stripQuotes(raw);
            }
            index = semi < 0 ? value.length() : semi + 1;
        }
        return plain == null || plain.isEmpty() ? null : plain;
    }

    private static String decodeExtendedFilename(String raw) {
        if (raw == null || raw.isEmpty()) return null;
        int quote = raw.indexOf("''");
        String encoded = quote >= 0 ? raw.substring(quote + 2) : raw;
        try {
            return stripQuotes(URLDecoder.decode(encoded, "UTF-8"));
        } catch (Exception e) {
            return null;
        }
    }

    private static String stripQuotes(String value) {
        if (value == null) return null;
        String trimmed = value.trim();
        if (trimmed.length() >= 2 && trimmed.charAt(0) == '"'
                && trimmed.charAt(trimmed.length() - 1) == '"') {
            return trimmed.substring(1, trimmed.length() - 1);
        }
        return trimmed;
    }

    private static final class SniffResult {
        String fileName;
        String extension;
        String mime;
    }

    private SniffResult sniffDownload(String url, String userAgent, String referer) {
        String target = url;
        for (int hop = 0; hop < 5; hop++) {
            HttpURLConnection connection = null;
            InputStream stream = null;
            try {
                connection = (HttpURLConnection) new URL(target).openConnection();
                connection.setInstanceFollowRedirects(false);
                connection.setConnectTimeout(8000);
                connection.setReadTimeout(8000);
                connection.setRequestMethod("GET");
                connection.setRequestProperty("Range", "bytes=0-8191");
                connection.setRequestProperty("Accept", "*/*");
                if (userAgent != null && !userAgent.isEmpty()) {
                    connection.setRequestProperty("User-Agent", userAgent);
                }
                if (referer != null && !referer.isEmpty()) {
                    connection.setRequestProperty("Referer", referer);
                }
                String cookie = CookieManager.getInstance().getCookie(target);
                if (cookie != null) {
                    connection.setRequestProperty("Cookie", cookie);
                }
                int code = connection.getResponseCode();
                if (code >= 300 && code < 400) {
                    String location = connection.getHeaderField("Location");
                    if (location == null) return null;
                    target = new URL(new URL(target), location).toString();
                    continue;
                }
                if (code >= 400) return null;
                SniffResult result = new SniffResult();
                result.fileName = contentDispositionFilename(
                        connection.getHeaderField("Content-Disposition"));
                String contentType = connection.getContentType();
                if (contentType != null) {
                    int semi = contentType.indexOf(';');
                    result.mime = (semi > 0 ? contentType.substring(0, semi) : contentType)
                            .trim().toLowerCase(Locale.ROOT);
                }
                result.extension = extFromName(result.fileName);
                if (!isKnownExtension(result.extension)) {
                    result.extension = extensionForMime(result.mime);
                }
                if (!isKnownExtension(result.extension)) {
                    stream = connection.getInputStream();
                    byte[] head = readHead(stream, 8192);
                    result.extension = sniffExtension(head);
                    if (result.extension != null && isGenericMime(result.mime)) {
                        String fromMagic = mimeForExtension(result.extension);
                        if (fromMagic != null) result.mime = fromMagic;
                    }
                }
                if (result.extension == null && result.fileName == null) return null;
                return result;
            } catch (Exception e) {
                return null;
            } finally {
                if (stream != null) {
                    try {
                        stream.close();
                    } catch (IOException ignored) {
                    }
                }
                if (connection != null) {
                    connection.disconnect();
                }
            }
        }
        return null;
    }
    private static boolean isGenericMime(String mime) {
        return mime == null || mime.isEmpty()
                || mime.equals("application/octet-stream")
                || mime.equals("binary/octet-stream")
                || mime.equals("application/download")
                || mime.equals("application/force-download");
    }

    private static byte[] readHead(InputStream stream, int limit) throws IOException {
        byte[] buffer = new byte[limit];
        int total = 0;
        while (total < limit) {
            int read = stream.read(buffer, total, limit - total);
            if (read <= 0) break;
            total += read;
        }
        byte[] head = new byte[total];
        System.arraycopy(buffer, 0, head, 0, total);
        return head;
    }

    private static String sniffExtension(byte[] head) {
        if (head == null || head.length < 4) return null;
        // EBML header: Matroska (.mkv) and WebM both start with 1A 45 DF A3.
        if ((head[0] & 0xFF) == 0x1A && (head[1] & 0xFF) == 0x45
                && (head[2] & 0xFF) == 0xDF && (head[3] & 0xFF) == 0xA3) {
            String text = new String(head, 0, Math.min(head.length, 128),
                    java.nio.charset.StandardCharsets.ISO_8859_1);
            return text.contains("webm") ? "webm" : "mkv";
        }
        if (head.length >= 12 && head[4] == 'f' && head[5] == 't'
                && head[6] == 'y' && head[7] == 'p') {
            String brand = new String(head, 8, 4,
                    java.nio.charset.StandardCharsets.ISO_8859_1);
            if ("qt  ".equals(brand)) return "mov";
            if (brand.startsWith("3gp")) return "3gp";
            return "mp4";
        }
        if (head[0] == 'R' && head[1] == 'I' && head[2] == 'F' && head[3] == 'F'
                && head.length >= 12) {
            if (head[8] == 'A' && head[9] == 'V' && head[10] == 'I') return "avi";
            if (head[8] == 'W' && head[9] == 'A' && head[10] == 'V') return "wav";
            if (head[8] == 'W' && head[9] == 'E' && head[10] == 'B') return "webp";
        }
        if (head[0] == 'F' && head[1] == 'L' && head[2] == 'V') return "flv";
        if (head[0] == 'O' && head[1] == 'g' && head[2] == 'g' && head[3] == 'S') {
            return "ogg";
        }
        if (head[0] == 'I' && head[1] == 'D' && head[2] == '3') return "mp3";
        if ((head[0] & 0xFF) == 0xFF && (head[1] & 0xE0) == 0xE0) return "mp3";
        if ((head[0] & 0xFF) == 0x00 && (head[1] & 0xFF) == 0x00
                && (head[2] & 0xFF) == 0x01 && (head[3] & 0xFF) == 0xBA) {
            return "mpg";
        }
        if ((head[0] & 0xFF) == 0x47
                && (head.length < 189 || (head[188] & 0xFF) == 0x47)) {
            return "ts";
        }
        if (head[0] == '%' && head[1] == 'P' && head[2] == 'D' && head[3] == 'F') {
            return "pdf";
        }
        if ((head[0] & 0xFF) == 0x89 && head[1] == 'P' && head[2] == 'N'
                && head[3] == 'G') {
            return "png";
        }
        if ((head[0] & 0xFF) == 0xFF && (head[1] & 0xFF) == 0xD8) return "jpg";
        if (head[0] == 'G' && head[1] == 'I' && head[2] == 'F') return "gif";
        if (head[0] == 'P' && head[1] == 'K' && head[2] == 3 && head[3] == 4) {
            return "zip";
        }
        return null;
    }

    private void showError(String failedUrl, String reason) {
        boolean dark = prefs.dark();
        String bg = dark ? "#0e1014" : "#ffffff";
        String fg = dark ? "#e8eaed" : "#111827";
        String dim = dark ? "#8b93a1" : "#5b6472";
        String html = "<!doctype html><html><head>"
                + "<meta name='viewport' content='width=device-width,initial-scale=1'>"
                + "<style>body{background:" + bg + ";color:" + fg
                + ";font-family:sans-serif;"
                + "display:flex;align-items:center;justify-content:center;height:100vh;margin:0;"
                + "text-align:center;padding:24px}h1{font-size:20px;margin:0 0 8px}"
                + "p{color:" + dim + ";font-size:14px;margin:0 0 20px;word-break:break-all}"
                + "a{display:inline-block;background:#5B21F5;color:#fff;text-decoration:none;"
                + "padding:10px 18px;border-radius:10px;font-size:14px}</style></head>"
                + "<body><div><h1>Can't reach this page</h1><p>"
                + TextUtils.htmlEncode(reason == null ? "" : reason)
                + "</p><a href='" + TextUtils.htmlEncode(failedUrl) + "'>Try again</a>"
                + "</div></body></html>";
        webView.loadDataWithBaseURL(null, html, "text/html", "utf-8", null);
        urlBar.setText(failedUrl);
    }

    private void fallbackInject(String url) {
        try {
            String host = Uri.parse(url).getHost();
            if (YouTubeMode.matches(host)) {
                String script = YouTubeMode.script(this);
                if (script != null) {
                    webView.evaluateJavascript(script, null);
                }
                return;
            }
            if (url != null && (url.startsWith("http://") || url.startsWith("https://"))
                    && !isInternal(url)) {
                String adblock = AdblockScript.script(this);
                if (adblock != null) {
                    webView.evaluateJavascript(adblock, null);
                }
            }
        } catch (Exception ignored) {
        }
    }

    private void showUrl(String url) {
        if (url == null) {
            return;
        }
        if (url.startsWith(HOME_URL) || url.startsWith(DOWNLOADS_URL)
                || url.startsWith(ABOUT_URL)) {
            urlBar.setText("");
        } else if (!isInternal(url)) {
            urlBar.setText(url);
        }
    }

    private boolean isInternal(String url) {
        return url == null || url.startsWith("about:") || url.startsWith("data:")
                || url.startsWith(HOME_URL) || url.startsWith(DOWNLOADS_URL)
                || url.startsWith(ABOUT_URL);
    }

    private void openIntent(Intent intent) {
        if (intent != null && intent.getBooleanExtra("open_media", false)) {
            // Deep link used to open the format picker from outside the app.
            pendingMediaPicker = true;
        }
        if (intent != null && intent.getBooleanExtra("open_downloads", false)) {
            webView.loadUrl(DOWNLOADS_URL);
            return;
        }
        if (intent != null && Intent.ACTION_VIEW.equals(intent.getAction())
                && intent.getData() != null) {
            String url = intent.getData().toString();
            if (url.startsWith("http://") || url.startsWith("https://")) {
                webView.loadUrl(url);
                return;
            }
        }
        webView.loadUrl(HOME_URL);
    }

    private void hideKeyboard() {
        InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (imm != null) {
            imm.hideSoftInputFromWindow(urlBar.getWindowToken(), 0);
        }
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        openIntent(intent);
    }

    @Override
    public void onBackPressed() {
        if (customView != null) {
            chromeClient.onHideCustomView();
            return;
        }
        if (webView != null && webView.canGoBack()) {
            webView.goBack();
        } else {
            super.onBackPressed();
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        webView.saveState(outState);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_THEME_IMAGE && resultCode == RESULT_OK
                && data != null && data.getData() != null) {
            saveThemeImage(data.getData());
            return;
        }
        if (requestCode == REQ_MEDIA_FOLDER && resultCode == RESULT_OK
                && data != null && data.getData() != null) {
            Uri tree = data.getData();
            int flags = data.getFlags()
                    & (Intent.FLAG_GRANT_READ_URI_PERMISSION
                    | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            try {
                getContentResolver().takePersistableUriPermission(tree, flags);
            } catch (Exception ignored) {
            }
            prefs.setMediaDest(tree.toString());
            if (mediaPicker != null) {
                mediaPicker.refreshFolder();
            }
            toast("Saving media to "
                    + MediaPublisher.folderLabel(this, tree.toString()));
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions,
                                           int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_STORAGE) {
            if (grantResults.length > 0
                    && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                if (pendingDownload != null) {
                    pendingDownload.run();
                }
            } else {
                toast("Storage permission is needed to download");
            }
            pendingDownload = null;
        }
    }

    @Override
    protected void onDestroy() {
        ui.removeCallbacksAndMessages(null);
        if (mediaPicker != null) {
            mediaPicker.dismiss();
            mediaPicker = null;
        }
        if (mediaLoadingDialog != null) {
            mediaLoadingDialog.dismiss();
            mediaLoadingDialog = null;
        }
        if (themeBackdrop != null) {
            themeBackdrop.setImageDrawable(null);
        }
        if (themeBitmap != null) {
            themeBitmap.recycle();
            themeBitmap = null;
        }
        if (webView != null) {
            webView.stopLoading();
            webView.destroy();
            webView = null;
        }
        super.onDestroy();
    }
}

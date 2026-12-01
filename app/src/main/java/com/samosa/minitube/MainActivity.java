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
import android.util.Log;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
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
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.PopupMenu;
import android.widget.ProgressBar;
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
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.function.IntConsumer;
import java.util.regex.Pattern;

public class MainActivity extends Activity {

    private static final String HOME_URL = "https://appassets.androidplatform.net/assets/home.html";
    private static final String DOWNLOADS_URL =
            "https://appassets.androidplatform.net/assets/downloads.html";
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

    private WebView webView;
    private EditText urlBar;
    private ProgressBar progress;
    private ImageButton btnBack;
    private ImageButton btnForward;
    private ImageButton btnReload;
    private ImageView navHomeIcon;
    private ImageView navYoutubeIcon;
    private ImageView navMenuIcon;
    private View topBar;
    private View bottomBar;
    private FrameLayout root;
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

    private final Handler ui = new Handler(Looper.getMainLooper());

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        prefs = new Prefs(this);
        adBlocker = new AdBlocker(this);
        adBlocker.setEnabled(prefs.adblock());
        adBlocker.setAdultEnabled(prefs.blockAdult());
        // The Theme menu is gone in 2.4; keep the browser chrome on the default
        // dark palette so an old gradient/photo cannot get stuck forever.
        prefs.setTheme(0);

        bind();
        setupWebView();
        // CookieManager is only reliable once the WebView exists, so the
        // Restricted Mode cookie is applied after setup.
        if (prefs.blockAdult()) {
            applyRestrictedMode(true);
        }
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
        navHomeIcon = findViewById(R.id.navHomeIcon);
        navYoutubeIcon = findViewById(R.id.navYoutubeIcon);
        navMenuIcon = findViewById(R.id.navMenuIcon);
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
                progress.setVisibility(View.VISIBLE);
                progress.setProgress(0);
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
                updateNav();
                showUrl(url);
                updateBars(url);
                if (url != null && (url.startsWith(HOME_URL)
                        || url.startsWith(DOWNLOADS_URL))) {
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
                getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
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

        webView.setDownloadListener((url, userAgent, contentDisposition, mimeType, contentLength) -> {
            if (url == null || url.startsWith("blob:") || url.startsWith("data:")) {
                toast("This download isn't supported");
                return;
            }
            Runnable start = () -> {
                long id = enqueueDownload(url, userAgent, contentDisposition, mimeType);
                if (id >= 0) {
                    ui.postDelayed(this::openDownloadsPage, 600);
                }
            };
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

        findViewById(R.id.navHome).setOnClickListener(v -> webView.loadUrl(HOME_URL));
        findViewById(R.id.navYoutube).setOnClickListener(v -> {
            updateBars(YOUTUBE_URL);
            webView.loadUrl(YOUTUBE_URL);
        });
        findViewById(R.id.navMenu).setOnClickListener(this::showMenu);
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
        if (customView != null) {
            return;
        }
        boolean youtube = false;
        try {
            youtube = url != null && YouTubeMode.matches(Uri.parse(url).getHost());
        } catch (Exception ignored) {
        }
        bottomBar.setVisibility(youtube ? View.GONE : View.VISIBLE);
        boolean home = url != null && url.startsWith(HOME_URL);
        int active = getColor(R.color.accent);
        int idle = getColor(R.color.text_dim);
        navHomeIcon.setColorFilter(home ? active : idle);
        navYoutubeIcon.setColorFilter(youtube ? active : idle);
        navMenuIcon.setColorFilter(idle);
    }

    // ------------------------------------------------------------------ theme
    private void applyTheme() {
        final int generation = ++themeGeneration;
        int mode = prefs.theme();
        int start = prefs.themeStart();
        int end = prefs.themeEnd();
        int bar = 0xCC0E1014;
        boolean hasImage = mode == 6 && themeImageFile().exists();

        if (!hasImage) {
            themeBackdrop.setImageDrawable(null);
            if (themeBitmap != null) {
                themeBitmap.recycle();
                themeBitmap = null;
                themeBitmapStamp = -1;
            }
        }

        if (hasImage) {
            themeBackdrop.setBackgroundColor(0xFF0E1014);
            loadThemeBitmap(generation);
            topBar.setBackgroundColor(bar);
            bottomBar.setBackgroundColor(bar);
            setSystemBars(0xFF0E1014, 0xFF0E1014);
        } else if (mode >= 2 && mode <= 5) {
            themeBackdrop.setBackground(new GradientDrawable(
                    GradientDrawable.Orientation.TL_BR, new int[]{start, end}));
            topBar.setBackgroundColor(bar);
            bottomBar.setBackgroundColor(bar);
            setSystemBars(start, end);
        } else if (mode == 1) {
            themeBackdrop.setBackgroundColor(0xFF000000);
            topBar.setBackgroundColor(0xFF000000);
            bottomBar.setBackgroundColor(0xFF000000);
            setSystemBars(0xFF000000, 0xFF000000);
        } else {
            themeBackdrop.setBackgroundColor(getColor(R.color.bg));
            topBar.setBackgroundColor(getColor(R.color.bg));
            bottomBar.setBackgroundColor(getColor(R.color.surface));
            setSystemBars(getColor(R.color.bg), getColor(R.color.bg));
        }
        applyPageTheme();
    }

    private void applyPageTheme() {
        try {
            String url = webView == null ? null : webView.getUrl();
            if (url != null && (url.startsWith(HOME_URL)
                    || url.startsWith(DOWNLOADS_URL))) {
                webView.evaluateJavascript(
                        "window.applyMiniTheme&&window.applyMiniTheme()", null);
            }
        } catch (Exception ignored) {
        }
    }

    private void setSystemBars(int status, int navigation) {
        try {
            getWindow().setStatusBarColor(status);
            getWindow().setNavigationBarColor(navigation);
        } catch (Throwable ignored) {
        }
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
        PopupMenu pm = new PopupMenu(this, anchor);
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
        int blocked = adBlocker.blockedCount();
        String blockTitle;
        if (!adBlocker.isEnabled()) {
            blockTitle = "Block ads (off)";
        } else if (blocked > 0) {
            blockTitle = "Block ads (" + blocked + " blocked)";
        } else {
            blockTitle = "Block ads";
        }
        String adultTitle = prefs.blockAdult()
                ? "Block 18+ content (on)" : "Block 18+ content (off)";

        pm.getMenu().add(0, 1, 0, "Desktop site")
                .setIcon(R.drawable.ic_menu_desktop)
                .setCheckable(true).setChecked(prefs.desktop());
        pm.getMenu().add(0, 2, 1, blockTitle)
                .setIcon(R.drawable.ic_menu_shield)
                .setCheckable(true).setChecked(adBlocker.isEnabled());
        pm.getMenu().add(0, 3, 2, adultTitle)
                .setIcon(R.drawable.ic_menu_adult)
                .setCheckable(true).setChecked(prefs.blockAdult());
        pm.getMenu().add(0, 4, 3, "Downloads")
                .setIcon(R.drawable.ic_menu_download);
        pm.getMenu().add(0, 5, 4, "Clear browsing data")
                .setIcon(R.drawable.ic_menu_clear);
        pm.getMenu().add(0, 6, 5, "Secure DNS")
                .setIcon(R.drawable.ic_menu_dns);
        pm.getMenu().add(0, 7, 6, "Google account")
                .setIcon(R.drawable.ic_menu_account);
        pm.getMenu().add(0, 8, 7, "About AdBerry")
                .setIcon(R.drawable.ic_menu_info);
        if (blocked > 0) {
            pm.getMenu().add(0, 9, 8, "Reset blocked count (" + blocked + ")")
                    .setIcon(R.drawable.ic_menu_reset);
        }
        pm.setOnMenuItemClickListener(item -> {
            switch (item.getItemId()) {
                case 1:
                    toggleDesktop();
                    return true;
                case 2:
                    toggleAdblock();
                    return true;
                case 3:
                    toggleAdult();
                    return true;
                case 4:
                    openDownloadsPage();
                    return true;
                case 5:
                    confirmClear();
                    return true;
                case 6:
                    showSecureDns();
                    return true;
                case 7:
                    openGoogleAccount();
                    return true;
                case 8:
                    showAbout();
                    return true;
                case 9:
                    adBlocker.resetCount();
                    toast("Blocked count reset");
                    return true;
                default:
                    return false;
            }
        });
        pm.show();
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

    private void openGoogleAccount() {
        googleSignIn = true;
        webView.getSettings().setUserAgentString(CHROME_UA);
        webView.loadUrl(GOOGLE_ACCOUNT_URL);
        toast("Sign in with Google; YouTube will use this account");
    }

    private void confirmClear() {
        new AlertDialog.Builder(this)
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

        prefs.setTheme(0);
        prefs.setThemeGradient(0xFF0F2027, 0xFF2C5364);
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
        new AlertDialog.Builder(this)
                .setTitle("AdBerry 2.5")
                .setMessage("AdBerry is a tiny browser with built-in ad blocking and a YouTube mode.\n\n"
                        + "â€¢ Ads and trackers blocked at the network level\n"
                        + "â€¢ Website filters from EasyList, EasyPrivacy and AdGuard\n"
                        + "â€¢ 18+ domains blocked, plus YouTube Restricted Mode and SafeSearch\n"
                        + "â€¢ YouTube rules ported from Adblock for YouTube 7.2.7\n"
                        + "â€¢ YouTube tab opens Shorts; the bottom bar hides there\n"
                        + "â€¢ In-app downloads page for files saved from websites\n"
                        + "â€¢ No telemetry, no background services\n\n"
                        + "Not affiliated with Google or YouTube.")
                .setPositiveButton("OK", null)
                .show();
    }

    private final class ThemeBridge {
        @JavascriptInterface
        public int mode() {
            return prefs.theme();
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

    private long enqueueDownload(String url, String userAgent, String contentDisposition,
                                 String mimeType) {
        try {
            String name = URLUtil.guessFileName(url, contentDisposition, mimeType);
            DownloadManager.Request request = new DownloadManager.Request(Uri.parse(url));
            request.setMimeType(mimeType);
            request.setTitle(name);
            request.setDescription("Downloadingâ€¦");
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
                return id;
            }
        } catch (Exception e) {
            toast("Download failed");
        }
        return -1;
    }

    private void showError(String failedUrl, String reason) {
        String html = "<!doctype html><html><head>"
                + "<meta name='viewport' content='width=device-width,initial-scale=1'>"
                + "<style>body{background:#0e1014;color:#e8eaed;font-family:sans-serif;"
                + "display:flex;align-items:center;justify-content:center;height:100vh;margin:0;"
                + "text-align:center;padding:24px}h1{font-size:20px;margin:0 0 8px}"
                + "p{color:#8b93a1;font-size:14px;margin:0 0 20px;word-break:break-all}"
                + "a{display:inline-block;background:#ff4d4d;color:#fff;text-decoration:none;"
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
        if (url.startsWith(HOME_URL) || url.startsWith(DOWNLOADS_URL)) {
            urlBar.setText("");
        } else if (!isInternal(url)) {
            urlBar.setText(url);
        }
    }

    private boolean isInternal(String url) {
        return url == null || url.startsWith("about:") || url.startsWith("data:")
                || url.startsWith(HOME_URL) || url.startsWith(DOWNLOADS_URL);
    }

    private void openIntent(Intent intent) {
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

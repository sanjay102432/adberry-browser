package com.samosa.minitube;

import android.content.Context;
import android.net.Uri;
import android.webkit.WebResourceResponse;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

/** Host-based request blocker. Runs on WebView's background thread. */
final class AdBlocker {

    /** Hosts (and their subdomains) that must never be blocked. */
    private static final Set<String> ALLOW = new HashSet<>(Arrays.asList(
            "google.com", "googleapis.com", "gstatic.com", "googleusercontent.com",
            "googlevideo.com", "youtube.com", "youtu.be", "ytimg.com", "ggpht.com",
            "google.co.in", "google.co.uk", "google.de", "google.fr", "google.ca",
            "gvt1.com", "gvt2.com", "gvt3.com", "android.com", "clients6.google.com",
            "jsdelivr.net", "unpkg.com", "jquery.com", "bootstrapcdn.com",
            "fontawesome.com", "recaptcha.net", "hcaptcha.com", "gstatic.cn"
    ));

    private final BloomFilter filter;
    private final BloomFilter allowFilter;
    private final BloomFilter adultFilter;
    private final AtomicInteger blocked = new AtomicInteger();
    private volatile boolean enabled = true;
    private volatile boolean adultEnabled = true;

    AdBlocker(Context context) {
        BloomFilter loaded = null;
        BloomFilter loadedAllow = null;
        BloomFilter loadedAdult = null;
        try {
            loaded = BloomFilter.load(context.getAssets(), "blocklist.bloom");
        } catch (Exception ignored) {
            // Fail open: no list, no blocking.
        }
        try {
            loadedAllow = BloomFilter.load(context.getAssets(), "allowlist.bloom");
        } catch (Exception ignored) {
            // Filter-list exceptions are optional.
        }
        try {
            loadedAdult = BloomFilter.load(context.getAssets(), "adult.bloom");
        } catch (Exception ignored) {
            // Adult list is optional too.
        }
        this.filter = loaded;
        this.allowFilter = loadedAllow;
        this.adultFilter = loadedAdult;
    }

    void setEnabled(boolean value) {
        this.enabled = value;
    }

    boolean isEnabled() {
        return enabled;
    }

    /** Adult blocking is independent of the ad-block toggle. */
    void setAdultEnabled(boolean value) {
        this.adultEnabled = value;
    }

    boolean isAdultEnabled() {
        return adultEnabled;
    }

    int blockedCount() {
        return blocked.get();
    }

    void resetCount() {
        blocked.set(0);
    }

    WebResourceResponse intercept(String url, boolean mainFrame) {
        if (url == null) {
            return null;
        }
        // Adult domains are blocked for the whole page, not only subresources.
        if (adultEnabled && isAdult(url)) {
            blocked.incrementAndGet();
            return mainFrame ? blockedPage() : empty();
        }
        if (!enabled || mainFrame) {
            return null;
        }
        // URL-level rules from Adblock for YouTube v7.2.7 that a host list
        // cannot express (the hosts themselves must stay reachable).
        if (isBlockedUrl(url)) {
            blocked.incrementAndGet();
            return empty();
        }
        if (filter == null) {
            return null;
        }
        String host = hostOf(url);
        if (host == null || host.isEmpty() || isAllowed(host)) {
            return null;
        }
        if (isBlocked(host)) {
            blocked.incrementAndGet();
            return empty();
        }
        return null;
    }

    private boolean isAdult(String url) {
        if (adultFilter == null) {
            return false;
        }
        String host = hostOf(url);
        if (host == null || host.isEmpty() || isAllowed(host)) {
            return false;
        }
        String current = host;
        while (current != null && current.indexOf('.') > 0) {
            if (adultFilter.mightContain(current)) {
                return true;
            }
            current = current.substring(current.indexOf('.') + 1);
        }
        return false;
    }

    private static WebResourceResponse blockedPage() {
        String html = "<!doctype html><html><head>"
                + "<meta name='viewport' content='width=device-width,initial-scale=1'>"
                + "<style>body{background:#0e1014;color:#e8eaed;font-family:sans-serif;"
                + "display:flex;align-items:center;justify-content:center;height:100vh;"
                + "margin:0;text-align:center;padding:24px}"
                + "h1{font-size:20px;margin:0 0 8px}p{color:#8b93a1;font-size:14px;"
                + "margin:0 0 20px}a{display:inline-block;background:#ff4d4d;color:#fff;"
                + "text-decoration:none;padding:10px 18px;border-radius:10px;font-size:14px}"
                + "</style></head><body><div><h1>Adult content blocked</h1>"
                + "<p>AdBerry's 18+ filter stopped this page.<br>"
                + "Turn it off in Menu if this is a mistake.</p>"
                + "<a href='javascript:history.back()'>Go back</a>"
                + "</div></body></html>";
        return new WebResourceResponse("text/html", "utf-8",
                new ByteArrayInputStream(html.getBytes(StandardCharsets.UTF_8)));
    }

    private static WebResourceResponse empty() {
        return new WebResourceResponse("text/plain", "utf-8",
                new ByteArrayInputStream(new byte[0]));
    }

    private static boolean isBlockedUrl(String url) {
        String u = url.toLowerCase(Locale.ROOT);
        if (u.contains("youtube.com/pagead/")
                || u.contains("youtube.com/youtubei/v1/player/ad_break")
                || u.contains("youtube.com/get_midroll_")
                || u.contains("google.com/pagead/")) {
            return true;
        }
        if (u.contains("get_video_info") && u.contains("adunit")) {
            return true;
        }
        return u.contains("googlevideo.com/initplayback") && u.contains("oad=");
    }

    private boolean isBlocked(String host) {
        String current = host;
        while (current != null && current.indexOf('.') > 0) {
            if (filter.mightContain(current)) {
                return true;
            }
            current = current.substring(current.indexOf('.') + 1);
        }
        return false;
    }

    private boolean isAllowed(String host) {
        if ("appassets.androidplatform.net".equals(host)) {
            return true;
        }
        String current = host;
        while (current != null && current.indexOf('.') > 0) {
            if (ALLOW.contains(current)) {
                return true;
            }
            if (allowFilter != null && allowFilter.mightContain(current)) {
                return true;
            }
            current = current.substring(current.indexOf('.') + 1);
        }
        return false;
    }

    private static String hostOf(String url) {
        try {
            String host = Uri.parse(url).getHost();
            return host == null ? null : host.toLowerCase(Locale.ROOT);
        } catch (Exception e) {
            return null;
        }
    }
}

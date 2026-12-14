package com.samosa.minitube;

import android.content.Context;
import android.net.Uri;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/** URL detection and the page-side <video> detector. */
final class MediaUrls {

    private static final String[] HOSTS = {
            "youtube.com", "youtu.be", "youtube-nocookie.com",
            "vimeo.com", "dailymotion.com", "dai.ly",
            "facebook.com", "fb.watch", "instagram.com",
            "twitter.com", "x.com", "tiktok.com",
            "reddit.com", "redd.it", "twitch.tv",
            "soundcloud.com", "bandcamp.com",
            "bilibili.com", "rumble.com", "odysee.com", "lbry.tv",
            "streamable.com", "imgur.com", "giphy.com",
            "pinterest.com", "linkedin.com", "snapchat.com",
            "vk.com", "ok.ru", "rutube.ru",
            "hotstar.com", "sonyliv.com", "zee5.com", "jiocinema.com",
            "primevideo.com", "netflix.com", "crunchyroll.com",
            "archive.org", "ted.com", "bitchute.com",
            "media.ccc.de", "nicovideo.jp", "weibo.com",
            "ixigua.com", "kuaishou.com", "douyin.com"
    };

    /** Hosts where DRM makes yt-dlp fail predictably. Still detected, with a clear error. */
    private static final String[] DRM_HOSTS = {
            "netflix.com", "primevideo.com", "hotstar.com", "sonyliv.com",
            "zee5.com", "jiocinema.com", "crunchyroll.com"
    };

    private static String cachedScript;

    private MediaUrls() {
    }

    static boolean supported(String url) {
        String host = host(url);
        if (host == null) {
            return false;
        }
        for (String suffix : HOSTS) {
            if (host.equals(suffix) || host.endsWith("." + suffix)) {
                return true;
            }
        }
        String lower = url.toLowerCase(Locale.ROOT);
        return lower.endsWith(".mp4") || lower.endsWith(".m3u8")
                || lower.contains(".mp4?") || lower.contains(".m3u8?");
    }

    static boolean drm(String url) {
        String host = host(url);
        if (host == null) {
            return false;
        }
        for (String suffix : DRM_HOSTS) {
            if (host.equals(suffix) || host.endsWith("." + suffix)) {
                return true;
            }
        }
        return false;
    }

    static String host(String url) {
        if (url == null) {
            return null;
        }
        try {
            String host = Uri.parse(url).getHost();
            return host == null ? null : host.toLowerCase(Locale.ROOT);
        } catch (Exception e) {
            return null;
        }
    }

    static boolean directMedia(String url) {
        if (url == null) {
            return false;
        }
        String lower = url.toLowerCase(Locale.ROOT);
        return lower.endsWith(".mp4") || lower.endsWith(".m3u8")
                || lower.endsWith(".webm") || lower.endsWith(".mkv")
                || lower.endsWith(".mp3") || lower.endsWith(".m4a");
    }

    static synchronized String detectorScript(Context context) {
        if (cachedScript != null) {
            return cachedScript;
        }
        try (InputStream in = context.getAssets().open("media.js")) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int read;
            while ((read = in.read(buffer)) != -1) {
                out.write(buffer, 0, read);
            }
            cachedScript = out.toString(StandardCharsets.UTF_8.name());
            return cachedScript;
        } catch (Exception e) {
            return "(function(){})()";
        }
    }
}

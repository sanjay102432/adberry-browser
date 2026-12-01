package com.samosa.minitube;

import android.content.Context;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/** Helpers for the YouTube-specific script injection. */
final class YouTubeMode {

    private static String cachedScript;

    private YouTubeMode() {
    }

    static boolean matches(String host) {
        if (host == null) {
            return false;
        }
        host = host.toLowerCase(Locale.ROOT);
        return host.equals("youtube.com") || host.endsWith(".youtube.com")
                || host.equals("youtu.be") || host.endsWith(".youtu.be")
                || host.equals("youtube-nocookie.com") || host.endsWith(".youtube-nocookie.com");
    }

    static synchronized String script(Context context) {
        if (cachedScript != null) {
            return cachedScript;
        }
        try (InputStream in = context.getAssets().open("yt.js")) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int read;
            while ((read = in.read(buffer)) != -1) {
                out.write(buffer, 0, read);
            }
            cachedScript = out.toString(StandardCharsets.UTF_8.name());
            return cachedScript;
        } catch (Exception e) {
            return null;
        }
    }
}

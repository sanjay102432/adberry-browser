package com.samosa.minitube;

import android.content.Context;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/** Loads and caches the website-wide cosmetic filtering script. */
final class AdblockScript {

    private static String cachedScript;

    private AdblockScript() {
    }

    static synchronized String script(Context context) {
        if (cachedScript != null) {
            return cachedScript;
        }
        try (InputStream in = context.getAssets().open("adblock.js")) {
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

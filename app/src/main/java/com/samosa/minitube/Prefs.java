package com.samosa.minitube;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

final class Prefs {

    private static final String DOWNLOAD_IDS = "download_ids";
    private static final String SHORTCUTS = "shortcuts";

    private final SharedPreferences sp;

    Prefs(Context context) {
        sp = context.getSharedPreferences("minitube", Context.MODE_PRIVATE);
    }

    boolean adblock() {
        return sp.getBoolean("adblock", true);
    }

    void setAdblock(boolean value) {
        sp.edit().putBoolean("adblock", value).apply();
    }

    boolean blockAdult() {
        return sp.getBoolean("block_adult", true);
    }

    void setBlockAdult(boolean value) {
        sp.edit().putBoolean("block_adult", value).apply();
    }

    boolean desktop() {
        return sp.getBoolean("desktop", false);
    }

    void setDesktop(boolean value) {
        sp.edit().putBoolean("desktop", value).apply();
    }

    /** 0 = dark, 1 = light. */
    int theme() {
        return sp.getInt("theme", 0);
    }

    void setTheme(int value) {
        sp.edit().putInt("theme", value).apply();
    }

    boolean dark() {
        return !sp.getBoolean("light_theme", false);
    }

    void setDark(boolean dark) {
        sp.edit().putBoolean("light_theme", !dark).apply();
    }

    String shortcutsJson() {
        String raw = sp.getString(SHORTCUTS, "[]");
        return raw == null || raw.isEmpty() ? "[]" : raw;
    }

    /** Returns the updated list as JSON, or null when the 20 item limit is hit. */
    String addShortcut(String name, String url) {
        try {
            JSONArray list = new JSONArray(shortcutsJson());
            for (int i = 0; i < list.length(); i++) {
                JSONObject existing = list.optJSONObject(i);
                if (existing != null && url.equals(existing.optString("url"))) {
                    return list.toString();
                }
            }
            if (list.length() >= 20) {
                return null;
            }
            JSONObject item = new JSONObject();
            item.put("name", name);
            item.put("url", url);
            list.put(item);
            String json = list.toString();
            sp.edit().putString(SHORTCUTS, json).apply();
            return json;
        } catch (Exception e) {
            return null;
        }
    }

    String removeShortcut(int index) {
        try {
            JSONArray list = new JSONArray(shortcutsJson());
            if (index < 0 || index >= list.length()) {
                return list.toString();
            }
            JSONArray next = new JSONArray();
            for (int i = 0; i < list.length(); i++) {
                if (i != index) {
                    next.put(list.get(i));
                }
            }
            String json = next.toString();
            sp.edit().putString(SHORTCUTS, json).apply();
            return json;
        } catch (Exception e) {
            return "[]";
        }
    }

    int themeStart() {
        return sp.getInt("theme_start", 0xFF0F2027);
    }

    int themeEnd() {
        return sp.getInt("theme_end", 0xFF2C5364);
    }

    void setThemeGradient(int start, int end) {
        sp.edit().putInt("theme_start", start).putInt("theme_end", end).apply();
    }

    void addDownloadId(long id) {
        String value = Long.toString(id);
        String current = sp.getString(DOWNLOAD_IDS, "");
        if (current.isEmpty()) {
            sp.edit().putString(DOWNLOAD_IDS, value).apply();
        } else if (!current.equals(value) && !current.startsWith(value + ",")
                && !current.contains("," + value + ",")
                && !current.endsWith("," + value)) {
            // Newest first.
            sp.edit().putString(DOWNLOAD_IDS, value + "," + current).apply();
        }
    }

    long[] downloadIds() {
        String raw = sp.getString(DOWNLOAD_IDS, "");
        if (raw.isEmpty()) {
            return new long[0];
        }
        String[] parts = raw.split(",");
        long[] ids = new long[parts.length];
        int count = 0;
        for (String part : parts) {
            try {
                ids[count++] = Long.parseLong(part.trim());
            } catch (NumberFormatException ignored) {
            }
        }
        if (count == ids.length) {
            return ids;
        }
        long[] trimmed = new long[count];
        System.arraycopy(ids, 0, trimmed, 0, count);
        return trimmed;
    }

    void removeDownloadId(long id) {
        long[] ids = downloadIds();
        StringBuilder out = new StringBuilder();
        for (long value : ids) {
            if (value == id) {
                continue;
            }
            if (out.length() > 0) {
                out.append(',');
            }
            out.append(value);
        }
        sp.edit().putString(DOWNLOAD_IDS, out.toString()).apply();
    }

    /** SAF tree URI chosen for media downloads; empty means Downloads/AdBerry. */
    String mediaDest() {
        return sp.getString("media_dest", "");
    }

    void setMediaDest(String uri) {
        sp.edit().putString("media_dest", uri == null ? "" : uri).apply();
    }

    boolean mediaTried() {
        return sp.getBoolean("media_hint_seen", false);
    }

    void setMediaTried() {
        sp.edit().putBoolean("media_hint_seen", true).apply();
    }
}

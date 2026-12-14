package com.samosa.minitube;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * In-memory job list backed by SharedPreferences. Progress ticks only touch
 * memory; the service persists the list once a second while work is running.
 */
final class MediaJobStore {

    private static final String PREFS = "minitube";
    private static final String KEY = "media_jobs";
    private static final int LIMIT = 60;
    private static final Object LOCK = new Object();

    private static final LinkedHashMap<String, MediaJob> CACHE = new LinkedHashMap<>();
    /**
     * IDs removed by the user. A worker that is still finishing a canceled job
     * must not be able to save it back into the list.
     */
    private static final java.util.Set<String> REMOVED =
            java.util.Collections.newSetFromMap(new java.util.concurrent.ConcurrentHashMap<>());
    private static boolean loaded;

    private MediaJobStore() {
    }

    private static SharedPreferences sp(Context context) {
        return context.getApplicationContext()
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    static void init(Context context) {
        synchronized (LOCK) {
            if (loaded) {
                return;
            }
            loaded = true;
            String raw = sp(context).getString(KEY, "[]");
            try {
                JSONArray array = new JSONArray(raw == null || raw.isEmpty() ? "[]" : raw);
                for (int i = 0; i < array.length() && CACHE.size() < LIMIT; i++) {
                    JSONObject o = array.optJSONObject(i);
                    MediaJob job = MediaJob.fromJson(o);
                    if (!job.id.isEmpty()) {
                        CACHE.put(job.id, job);
                    }
                }
            } catch (Exception ignored) {
            }
        }
    }

    static MediaJob get(Context context, String id) {
        init(context);
        synchronized (LOCK) {
            return CACHE.get(id);
        }
    }

    static List<MediaJob> all(Context context) {
        init(context);
        synchronized (LOCK) {
            return new ArrayList<>(CACHE.values());
        }
    }

    static int activeCount(Context context) {
        init(context);
        synchronized (LOCK) {
            int count = 0;
            for (MediaJob job : CACHE.values()) {
                if (job.active()) {
                    count++;
                }
            }
            return count;
        }
    }

    /** Adds or replaces a job in memory. Call {@link #persist(Context)} to store it. */
    static void upsert(Context context, MediaJob job) {
        if (job == null || job.id.isEmpty() || REMOVED.contains(job.id)) {
            return;
        }
        init(context);
        synchronized (LOCK) {
            MediaJob existing = CACHE.get(job.id);
            if (existing == null) {
                LinkedHashMap<String, MediaJob> next = new LinkedHashMap<>();
                next.put(job.id, job);
                next.putAll(CACHE);
                CACHE.clear();
                CACHE.putAll(next);
                trimLocked();
            } else {
                CACHE.put(job.id, job);
            }
        }
    }

    static void saveNow(Context context, MediaJob job) {
        upsert(context, job);
        persist(context);
    }

    static void persist(Context context) {
        init(context);
        String json;
        synchronized (LOCK) {
            JSONArray array = new JSONArray();
            for (MediaJob job : CACHE.values()) {
                array.put(job.toJson());
            }
            json = array.toString();
        }
        sp(context).edit().putString(KEY, json).apply();
    }

    static void remove(Context context, String id) {
        init(context);
        REMOVED.add(id);
        String temp = null;
        synchronized (LOCK) {
            MediaJob job = CACHE.remove(id);
            if (job != null) {
                temp = job.tempDir;
            }
        }
        persist(context);
        if (temp != null && !temp.isEmpty()) {
            deleteTree(new File(temp));
        }
    }

    static void clearFinished(Context context) {
        init(context);
        List<String> temps = new ArrayList<>();
        synchronized (LOCK) {
            List<String> remove = new ArrayList<>();
            for (Map.Entry<String, MediaJob> entry : CACHE.entrySet()) {
                if (entry.getValue().finished()) {
                    remove.add(entry.getKey());
                }
            }
            for (String id : remove) {
                MediaJob job = CACHE.remove(id);
                if (job != null && job.tempDir != null && !job.tempDir.isEmpty()) {
                    temps.add(job.tempDir);
                }
            }
        }
        persist(context);
        for (String temp : temps) {
            deleteTree(new File(temp));
        }
    }

    /** Called on cold start: anything still marked active died with the process. */
    static void recoverActive(Context context, String reason) {
        init(context);
        boolean changed = false;
        synchronized (LOCK) {
            for (MediaJob job : CACHE.values()) {
                if (job.active()) {
                    job.status = MediaJob.INTERRUPTED;
                    job.speed = 0;
                    job.etaSeconds = -1;
                    job.error = reason;
                    job.finishedAt = System.currentTimeMillis();
                    changed = true;
                }
            }
        }
        if (changed) {
            persist(context);
        }
    }

    static String json(Context context) {
        init(context);
        JSONArray array = new JSONArray();
        synchronized (LOCK) {
            for (MediaJob job : CACHE.values()) {
                JSONObject o = job.toJson();
                try {
                    o.put("statusText", job.statusText());
                    o.put("active", job.active());
                } catch (Exception ignored) {
                }
                array.put(o);
            }
        }
        return array.toString();
    }

    private static void trimLocked() {
        if (CACHE.size() <= LIMIT) {
            return;
        }
        List<String> finished = new ArrayList<>();
        for (Map.Entry<String, MediaJob> entry : CACHE.entrySet()) {
            if (entry.getValue().finished()) {
                finished.add(entry.getKey());
            }
        }
        while (CACHE.size() > LIMIT && !finished.isEmpty()) {
            CACHE.remove(finished.remove(finished.size() - 1));
        }
    }

    static void deleteTree(File file) {
        if (file == null || !file.exists()) {
            return;
        }
        try {
            File[] children = file.listFiles();
            if (children != null) {
                for (File child : children) {
                    deleteTree(child);
                }
            }
            //noinspection ResultOfMethodCallIgnored
            file.delete();
        } catch (Exception ignored) {
        }
    }
}

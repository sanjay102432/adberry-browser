package com.samosa.minitube;

import org.json.JSONObject;

/**
 * One media download handled by the yt-dlp engine. The object is shared
 * between the background service, the WebView bridge and the Downloads page,
 * so fields are intentionally package-private and mutated under the store's
 * lock.
 */
final class MediaJob {

    static final int QUEUED = 0;
    static final int RUNNING = 1;
    static final int PROCESSING = 2;
    static final int DONE = 3;
    static final int FAILED = 4;
    static final int CANCELED = 5;
    static final int INTERRUPTED = 6;

    String id = "";
    String url = "";
    String title = "";
    String uploader = "";
    String thumbnail = "";
    String extractor = "";

    /** "video" or "audio". */
    String mode = "video";
    /** Exact yt-dlp format id, or empty for the "best" selector. */
    String formatId = "";
    /** Human label such as "1080p" or "MP3". */
    String qualityLabel = "";
    /** mp4, mkv, mp3, m4a, or "original". */
    String container = "mp4";
    /** mp3 / m4a / best. Only used when mode is audio. */
    String audioFormat = "";
    /** BCP-47 language code, or empty for no subtitles. */
    String subtitleLang = "";
    boolean autoSubs;
    boolean needsAudio;

    long expectedBytes;
    int status = QUEUED;
    float progress;
    long etaSeconds = -1;
    long doneBytes;
    long totalBytes;
    double speed;
    int attempt;

    String fileUri = "";
    String fileName = "";
    String mime = "";
    String error = "";
    String destUri = "";
    String tempDir = "";

    long createdAt = System.currentTimeMillis();
    long finishedAt;

    boolean active() {
        return status == QUEUED || status == RUNNING || status == PROCESSING;
    }

    boolean finished() {
        return !active();
    }

    String statusText() {
        switch (status) {
            case QUEUED:
                return "Queued";
            case RUNNING:
                return "Downloading";
            case PROCESSING:
                return "Processing";
            case DONE:
                return "Completed";
            case FAILED:
                return "Failed";
            case CANCELED:
                return "Canceled";
            case INTERRUPTED:
                return "Interrupted";
            default:
                return "Unknown";
        }
    }

    JSONObject toJson() {
        JSONObject o = new JSONObject();
        try {
            o.put("id", id);
            o.put("url", url);
            o.put("title", title);
            o.put("uploader", uploader);
            o.put("thumbnail", thumbnail);
            o.put("extractor", extractor);
            o.put("mode", mode);
            o.put("formatId", formatId);
            o.put("quality", qualityLabel);
            o.put("container", container);
            o.put("audioFormat", audioFormat);
            o.put("subtitleLang", subtitleLang);
            o.put("autoSubs", autoSubs);
            o.put("needsAudio", needsAudio);
            o.put("expected", expectedBytes);
            o.put("status", status);
            o.put("progress", progress);
            o.put("eta", etaSeconds);
            o.put("done", doneBytes);
            o.put("total", totalBytes);
            o.put("speed", speed);
            o.put("attempt", attempt);
            o.put("fileUri", fileUri);
            o.put("fileName", fileName);
            o.put("mime", mime);
            o.put("error", error);
            o.put("destUri", destUri);
            o.put("tempDir", tempDir);
            o.put("createdAt", createdAt);
            o.put("finishedAt", finishedAt);
        } catch (Exception ignored) {
        }
        return o;
    }

    static MediaJob fromJson(JSONObject o) {
        MediaJob j = new MediaJob();
        if (o == null) {
            return j;
        }
        j.id = o.optString("id", "");
        j.url = o.optString("url", "");
        j.title = o.optString("title", "");
        j.uploader = o.optString("uploader", "");
        j.thumbnail = o.optString("thumbnail", "");
        j.extractor = o.optString("extractor", "");
        j.mode = o.optString("mode", "video");
        j.formatId = o.optString("formatId", "");
        j.qualityLabel = o.optString("quality", "");
        j.container = o.optString("container", "mp4");
        j.audioFormat = o.optString("audioFormat", "");
        j.subtitleLang = o.optString("subtitleLang", "");
        j.autoSubs = o.optBoolean("autoSubs", false);
        j.needsAudio = o.optBoolean("needsAudio", false);
        j.expectedBytes = o.optLong("expected", 0);
        j.status = o.optInt("status", QUEUED);
        j.progress = (float) o.optDouble("progress", 0);
        j.etaSeconds = o.optLong("eta", -1);
        j.doneBytes = o.optLong("done", 0);
        j.totalBytes = o.optLong("total", 0);
        j.speed = o.optDouble("speed", 0);
        j.attempt = o.optInt("attempt", 0);
        j.fileUri = o.optString("fileUri", "");
        j.fileName = o.optString("fileName", "");
        j.mime = o.optString("mime", "");
        j.error = o.optString("error", "");
        j.destUri = o.optString("destUri", "");
        j.tempDir = o.optString("tempDir", "");
        j.createdAt = o.optLong("createdAt", System.currentTimeMillis());
        j.finishedAt = o.optLong("finishedAt", 0);
        return j;
    }
}

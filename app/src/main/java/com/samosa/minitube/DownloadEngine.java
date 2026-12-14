package com.samosa.minitube;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import com.yausername.ffmpeg.FFmpeg;
import com.yausername.youtubedl_android.YoutubeDL;
import com.yausername.youtubedl_android.YoutubeDLRequest;
import com.yausername.youtubedl_android.YoutubeDLResponse;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicLong;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import kotlin.Unit;

/**
 * Thin, thread-safe wrapper around the bundled yt-dlp + FFmpeg executables.
 * All engine work happens on a private pool; callbacks are posted to the main
 * thread so WebView/UI callers never touch engine objects directly.
 */
final class DownloadEngine {

    private static final String TAG = "MiniTubeMedia";
    private static final String PROCESS_PREFIX = "adberry-";
    private static final ExecutorService POOL = Executors.newFixedThreadPool(4);
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final Object INIT_LOCK = new Object();
    private static final Set<String> CANCELED = ConcurrentHashMap.newKeySet();
    private static final CopyOnWriteArrayList<Listener> LISTENERS =
            new CopyOnWriteArrayList<>();
    private static final AtomicLong LAST_NOTIFY = new AtomicLong();

    private static final Pattern P_SIZE = Pattern.compile(
            "of\\s+~?\\s*([\\d.]+)\\s*(B|KiB|MiB|GiB|TiB)");
    private static final Pattern P_SPEED = Pattern.compile(
            "at\\s+([\\d.]+)\\s*(B|KiB|MiB|GiB|TiB)/s");
    private static final Pattern P_ETA = Pattern.compile("ETA\\s+([\\d:]+)");
    private static final Pattern P_PROCESS = Pattern.compile(
            "\\[(Merger|ExtractAudio|VideoConvertor|FixupM4a|FixupM3u8|Metadata|"
                    + "EmbedSubtitle|SubtitlesConvertor|Splitter)\\]");

    private static volatile boolean ready;
    private static volatile boolean ffmpegReady;
    private static volatile String initError;
    private static Context app;

    interface Listener {
        void onJobsChanged();
    }

    interface FetchCallback {
        void onFormats(MediaInfo info);
        void onError(String message);
    }

    interface JobCallback {
        void onChanged(MediaJob job);
    }

    interface UpdateCallback {
        void onDone(String message);
    }

    private DownloadEngine() {
    }

    static void prime(Context context) {
        if (context == null) {
            return;
        }
        app = context.getApplicationContext();
        POOL.execute(() -> {
            try {
                ensureInit();
                Log.i(TAG, "engine ready, ffmpeg=" + ffmpegReady);
            } catch (Throwable t) {
                Log.w(TAG, "engine init failed", t);
            }
            notifyListeners();
        });
    }

    static boolean isReady() {
        return ready;
    }

    static String statusText() {
        if (ready) {
            return ffmpegReady ? "yt-dlp + FFmpeg ready" : "yt-dlp ready \u00b7 FFmpeg missing";
        }
        if (initError != null) {
            return "Engine error";
        }
        return "Preparing engine\u2026";
    }

    static void addListener(Listener listener) {
        if (listener != null && !LISTENERS.contains(listener)) {
            LISTENERS.add(listener);
        }
    }

    static void removeListener(Listener listener) {
        LISTENERS.remove(listener);
    }

    private static void notifyListeners() {
        MAIN.post(() -> {
            for (Listener listener : LISTENERS) {
                try {
                    listener.onJobsChanged();
                } catch (Throwable ignored) {
                }
            }
        });
    }

    private static void ensureInit() throws Exception {
        if (ready) {
            return;
        }
        synchronized (INIT_LOCK) {
            if (ready) {
                return;
            }
            if (initError != null) {
                throw new IllegalStateException(initError);
            }
            try {
                YoutubeDL.INSTANCE.init(app);
                try {
                    FFmpeg.INSTANCE.init(app);
                    ffmpegReady = true;
                } catch (Throwable t) {
                    ffmpegReady = false;
                    Log.w(TAG, "ffmpeg init failed", t);
                }
                ready = true;
            } catch (Throwable t) {
                initError = friendly(t.getMessage());
                throw new IllegalStateException(initError, t);
            }
        }
    }

    static void retryInit() {
        synchronized (INIT_LOCK) {
            initError = null;
        }
    }

    // ---------------------------------------------------------------- formats

    static void fetchFormats(Context context, String url, FetchCallback callback) {
        app = context.getApplicationContext();
        POOL.execute(() -> {
            try {
                ensureInit();
                YoutubeDLRequest request = new YoutubeDLRequest(url);
                request.addOption("--dump-single-json");
                request.addOption("--no-playlist");
                request.addOption("--no-warnings");
                request.addOption("--no-progress");
                request.addOption("--ignore-config");
                request.addOption("--socket-timeout", "20");
                request.addOption("--retries", "3");
                request.addOption("--extractor-retries", "2");
                YoutubeDLResponse response =
                        YoutubeDL.INSTANCE.execute(request, null, false, null);
                String out = response.getOut();
                if (out == null || out.trim().isEmpty()) {
                    throw new IllegalStateException(firstError(response.getErr()));
                }
                MediaInfo info = MediaInfo.parse(out, url);
                MAIN.post(() -> callback.onFormats(info));
            } catch (Throwable t) {
                Log.w(TAG, "format fetch failed", t);
                final String message = friendly(t.getMessage());
                MAIN.post(() -> callback.onError(message));
            }
        });
    }

    // ------------------------------------------------------------------- jobs

    static void executeJob(Context context, MediaJob job, JobCallback callback) {
        app = context.getApplicationContext();
        boolean ok = false;
        try {
            ensureInit();
            if (CANCELED.contains(job.id)) {
                markCanceled(context, job, callback);
                return;
            }
            MediaJobStore.upsert(context, job);
            job.status = MediaJob.RUNNING;
            job.progress = 0;
            job.doneBytes = 0;
            job.totalBytes = 0;
            job.speed = 0;
            job.etaSeconds = -1;
            job.error = "";
            job.fileUri = "";
            job.fileName = "";
            job.mime = "";
            job.finishedAt = 0;
            job.attempt++;
            MediaJobStore.saveNow(context, job);
            notify(callback, job);

            File dir = new File(context.getCacheDir(), "media/" + job.id);
            if (!dir.exists() && !dir.mkdirs()) {
                throw new IllegalStateException("Can't create a temporary download folder.");
            }
            job.tempDir = dir.getAbsolutePath();

            if (needsFfmpeg(job) && !ffmpegReady) {
                throw new IllegalStateException(
                        "FFmpeg is unavailable, so this format can't be merged or converted. "
                                + "Pick a muxed MP4 format or retry.");
            }

            YoutubeDLRequest request = buildRequest(job, dir);
            final String processId = PROCESS_PREFIX + job.id;
            try {
                YoutubeDL.INSTANCE.destroyProcessById(processId);
            } catch (Throwable ignored) {
            }
            YoutubeDLResponse response = YoutubeDL.INSTANCE.execute(
                    request, processId, false,
                    (progress, eta, line) -> {
                        onProgress(job, progress, eta, line, callback);
                        return Unit.INSTANCE;
                    });

            if (CANCELED.contains(job.id)) {
                markCanceled(context, job, callback);
                return;
            }

            job.status = MediaJob.PROCESSING;
            job.progress = 100;
            job.speed = 0;
            job.etaSeconds = -1;
            MediaJobStore.saveNow(context, job);
            notify(callback, job);

            File primary = pickPrimary(dir);
            if (primary == null) {
                String err = response == null ? "" : firstError(response.getErr());
                throw new IllegalStateException(err.isEmpty()
                        ? "The engine finished but no media file was produced." : err);
            }
            List<File> subtitles = pickSubtitles(dir);
            MediaPublisher.Result result = MediaPublisher.publish(
                    context, job, primary, subtitles);

            job.fileUri = result.uri == null ? "" : result.uri.toString();
            job.fileName = result.name;
            job.mime = result.mime;
            job.status = MediaJob.DONE;
            job.progress = 100;
            job.speed = 0;
            job.etaSeconds = -1;
            job.finishedAt = System.currentTimeMillis();
            MediaJobStore.saveNow(context, job);
            ok = true;
            MediaJobStore.deleteTree(dir);
            notify(callback, job);
        } catch (Throwable t) {
            if (CANCELED.contains(job.id) || isCanceled(t)) {
                markCanceled(context, job, callback);
            } else if (!MediaDownloadService.isRunning()) {
                // The service was stopped mid-download; keep it retryable.
                job.status = MediaJob.INTERRUPTED;
                job.speed = 0;
                job.etaSeconds = -1;
                job.error = "Download was interrupted. Tap retry to continue.";
                job.finishedAt = System.currentTimeMillis();
                MediaJobStore.saveNow(context, job);
                notify(callback, job);
            } else {
                Log.w(TAG, "job failed: " + job.id, t);
                job.status = MediaJob.FAILED;
                job.speed = 0;
                job.etaSeconds = -1;
                job.error = friendly(t.getMessage());
                job.finishedAt = System.currentTimeMillis();
                MediaJobStore.saveNow(context, job);
                notify(callback, job);
            }
        } finally {
            if (ok || job.status == MediaJob.CANCELED) {
                CANCELED.remove(job.id);
            }
            notifyListeners();
        }
    }

    static boolean isCanceled(String id) {
        return CANCELED.contains(id);
    }

    static void clearCanceled(String id) {
        if (id != null) {
            CANCELED.remove(id);
        }
    }

    static void cancel(Context context, String id) {
        if (id == null || id.isEmpty()) {
            return;
        }
        CANCELED.add(id);
        try {
            YoutubeDL.INSTANCE.destroyProcessById(PROCESS_PREFIX + id);
        } catch (Throwable ignored) {
        }
        MediaJob job = MediaJobStore.get(context, id);
        if (job != null && job.active()) {
            job.status = MediaJob.CANCELED;
            job.speed = 0;
            job.etaSeconds = -1;
            job.error = "Canceled";
            job.finishedAt = System.currentTimeMillis();
            MediaJobStore.saveNow(context, job);
            if (job.tempDir != null && !job.tempDir.isEmpty()) {
                MediaJobStore.deleteTree(new File(job.tempDir));
            }
        }
        notifyListeners();
    }

    static void updateEngine(Context context, UpdateCallback callback) {
        app = context.getApplicationContext();
        POOL.execute(() -> {
            String message;
            try {
                ensureInit();
                YoutubeDL.INSTANCE.updateYoutubeDL(app, YoutubeDL.UpdateChannel._STABLE);
                message = "Download engine updated.";
            } catch (Throwable t) {
                message = friendly(t.getMessage());
            }
            final String text = message;
            MAIN.post(() -> callback.onDone(text));
        });
    }

    // -------------------------------------------------------------- internals

    private static YoutubeDLRequest buildRequest(MediaJob job, File dir) {
        YoutubeDLRequest request = new YoutubeDLRequest(job.url);
        request.addOption("--no-playlist");
        request.addOption("--no-mtime");
        request.addOption("--newline");
        request.addOption("--progress");
        request.addOption("--restrict-filenames");
        request.addOption("--trim-filenames", "100");
        request.addOption("--ignore-config");
        request.addOption("--no-warnings");
        request.addOption("--socket-timeout", "20");
        request.addOption("--retries", "5");
        request.addOption("--fragment-retries", "5");
        request.addOption("--concurrent-fragments", "4");
        request.addOption("--retry-sleep", "2");
        request.addOption("-o",
                new File(dir, "%(title).80B-%(id)s.%(ext)s").getAbsolutePath());

        if ("audio".equals(job.mode)) {
            request.addOption("-f", "bestaudio/best");
            String format = job.audioFormat == null ? "best" : job.audioFormat;
            if (format.equals("mp3") || format.equals("m4a")) {
                request.addOption("-x");
                request.addOption("--audio-format", format);
                request.addOption("--audio-quality", "0");
            }
        } else {
            String selector;
            if (job.formatId == null || job.formatId.isEmpty()
                    || job.formatId.startsWith("bestvideo")) {
                selector = "bestvideo*+bestaudio/best";
            } else {
                selector = job.formatId;
                if (job.needsAudio) {
                    selector += "+bestaudio[ext=m4a]/bestaudio/best";
                }
            }
            request.addOption("-f", selector);
            if (job.needsAudio || selector.contains("+")) {
                String container = job.container == null ? "mp4" : job.container;
                if (!container.equals("mp4") && !container.equals("mkv")
                        && !container.equals("webm")) {
                    container = "mkv";
                }
                request.addOption("--merge-output-format", container);
            }
        }

        if (job.subtitleLang != null && !job.subtitleLang.isEmpty()) {
            request.addOption("--write-subs");
            request.addOption("--write-auto-subs");
            request.addOption("--sub-langs", job.subtitleLang);
            request.addOption("--convert-subs", "srt");
        }
        return request;
    }

    private static boolean needsFfmpeg(MediaJob job) {
        if ("audio".equals(job.mode)) {
            return !"best".equals(job.audioFormat);
        }
        if (job.needsAudio) {
            return true;
        }
        String selector = job.formatId == null ? "" : job.formatId;
        return selector.contains("+") || selector.startsWith("bestvideo");
    }

    private static void onProgress(MediaJob job, float progress, long eta,
                                   String line, JobCallback callback) {
        if (progress >= 0) {
            if (progress + 15f < job.progress) {
                // yt-dlp restarted at 0% for the next stream (video, then audio).
                job.progress = Math.max(0, Math.min(100f, progress));
                job.doneBytes = 0;
                job.totalBytes = 0;
            } else {
                job.progress = Math.max(job.progress, Math.min(100f, progress));
            }
        }
        if (line != null) {
            if (P_PROCESS.matcher(line).find()) {
                job.status = MediaJob.PROCESSING;
            }
            Matcher size = P_SIZE.matcher(line);
            if (size.find()) {
                job.totalBytes = (long) (parseDouble(size.group(1))
                        * multiplier(size.group(2)));
            }
            Matcher speed = P_SPEED.matcher(line);
            if (speed.find()) {
                job.speed = parseDouble(speed.group(1)) * multiplier(speed.group(2));
            } else if (line.contains("ETA") && line.contains("[download]")) {
                job.speed = 0;
            }
            Matcher etaMatcher = P_ETA.matcher(line);
            if (etaMatcher.find()) {
                job.etaSeconds = parseEta(etaMatcher.group(1));
            } else if (eta > 0) {
                job.etaSeconds = eta;
            }
        }
        if (job.totalBytes > 0) {
            job.doneBytes = (long) (job.totalBytes * (job.progress / 100f));
        }
        long now = System.currentTimeMillis();
        if (now - LAST_NOTIFY.get() >= 350 || job.status == MediaJob.PROCESSING) {
            LAST_NOTIFY.set(now);
            notify(callback, job);
        }
    }

    private static void markCanceled(Context context, MediaJob job, JobCallback callback) {
        job.status = MediaJob.CANCELED;
        job.speed = 0;
        job.etaSeconds = -1;
        job.error = "Canceled";
        job.finishedAt = System.currentTimeMillis();
        MediaJobStore.saveNow(context, job);
        if (job.tempDir != null && !job.tempDir.isEmpty()) {
            MediaJobStore.deleteTree(new File(job.tempDir));
        }
        notify(callback, job);
    }

    private static void notify(JobCallback callback, MediaJob job) {
        if (callback == null) {
            return;
        }
        try {
            MAIN.post(() -> callback.onChanged(job));
        } catch (Throwable ignored) {
        }
    }

    private static File pickPrimary(File dir) {
        File[] files = dir.listFiles();
        if (files == null) {
            return null;
        }
        File best = null;
        for (File file : files) {
            if (!file.isFile() || file.length() <= 0) {
                continue;
            }
            String name = file.getName();
            String ext = MediaTypes.extensionOf(name);
            if (name.endsWith(".part") || name.endsWith(".ytdl")
                    || ext.equals("jpg") || ext.equals("png")
                    || ext.equals("webp") || ext.equals("json")) {
                continue;
            }
            if (!MediaTypes.isMedia(ext)) {
                continue;
            }
            if (best == null || file.length() > best.length()) {
                best = file;
            }
        }
        return best;
    }

    private static List<File> pickSubtitles(File dir) {
        List<File> out = new ArrayList<>();
        File[] files = dir.listFiles();
        if (files == null) {
            return out;
        }
        for (File file : files) {
            if (file.isFile() && MediaTypes.isSubtitle(MediaTypes.extensionOf(file.getName()))) {
                out.add(file);
            }
        }
        return out;
    }

    private static boolean isCanceled(Throwable t) {
        Throwable cursor = t;
        int guard = 0;
        while (cursor != null && guard++ < 8) {
            if (cursor instanceof YoutubeDL.CanceledException) {
                return true;
            }
            String name = cursor.getClass().getSimpleName();
            if (name.contains("Canceled")) {
                return true;
            }
            cursor = cursor.getCause();
        }
        return false;
    }

    static String friendly(String raw) {
        String text = raw == null ? "" : raw.trim();
        if (text.isEmpty()) {
            return "The download failed for an unknown reason.";
        }
        String lower = text.toLowerCase(Locale.ROOT);
        if (lower.contains("unsupported url")) {
            return "This site or link isn't supported by the download engine.";
        }
        if (lower.contains("drm") || lower.contains("protected by")) {
            return "This video is DRM-protected and can't be downloaded.";
        }
        if (lower.contains("sign in to confirm") || lower.contains("login required")
                || lower.contains("requires authentication")) {
            return "This video needs a signed-in account, so it can't be downloaded here.";
        }
        if (lower.contains("http error 403") || lower.contains("403 forbidden")) {
            return "The video link expired or is private. Open the page again and retry.";
        }
        if (lower.contains("ffmpeg") || lower.contains("ffprobe")) {
            return "FFmpeg couldn't process this file. Try a different format.";
        }
        if (lower.contains("http error 404") || lower.contains("not found")) {
            return "The video was removed or the link is wrong.";
        }
        if (lower.contains("private video")) {
            return "This is a private video.";
        }
        if (lower.contains("members-only") || lower.contains("premium")) {
            return "This video is members-only or premium.";
        }
        if (lower.contains("video unavailable") || lower.contains("this video is unavailable")) {
            return "This video is unavailable.";
        }
        if (lower.contains("requested format is not available")) {
            return "That quality is no longer available. Re-open the page and pick another.";
        }
        if (lower.contains("unable to extract") || lower.contains("nsig")
                || lower.contains("player response")) {
            return "The site changed its player. Update the download engine and try again.";
        }
        if (lower.contains("urlopen error") || lower.contains("timed out")
                || lower.contains("temporary failure") || lower.contains("connection reset")
                || lower.contains("network is unreachable")) {
            return "Network error. Check the connection and retry.";
        }
        if (lower.contains("no space left") || lower.contains("enospc")) {
            return "There isn't enough free storage for this download.";
        }
        String first = firstError(text);
        if (first.length() > 240) {
            first = first.substring(0, 240).trim() + "\u2026";
        }
        return first;
    }

    private static String firstError(String raw) {
        if (raw == null) {
            return "";
        }
        String[] lines = raw.split("\\r?\\n");
        for (String line : lines) {
            String value = line.trim();
            if (value.isEmpty() || value.startsWith("WARNING:")) {
                continue;
            }
            if (value.startsWith("ERROR:")) {
                value = value.substring(6).trim();
            }
            return value;
        }
        return raw.trim();
    }

    private static double parseDouble(String value) {
        try {
            return Double.parseDouble(value);
        } catch (Exception e) {
            return 0;
        }
    }

    /** Accepts "42", "01:42" or "1:02:03" and returns seconds. */
    private static long parseEta(String value) {
        if (value == null || value.isEmpty()) {
            return -1;
        }
        String[] parts = value.split(":");
        long total = 0;
        try {
            for (String part : parts) {
                total = total * 60 + Long.parseLong(part.trim());
            }
        } catch (Exception e) {
            return -1;
        }
        return total;
    }

    private static double multiplier(String unit) {
        switch (unit) {
            case "KiB":
                return 1024d;
            case "MiB":
                return 1024d * 1024d;
            case "GiB":
                return 1024d * 1024d * 1024d;
            case "TiB":
                return 1024d * 1024d * 1024d * 1024d;
            default:
                return 1d;
        }
    }
}

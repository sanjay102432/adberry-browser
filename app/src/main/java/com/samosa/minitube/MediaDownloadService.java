package com.samosa.minitube;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.util.Log;

import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Foreground service that keeps yt-dlp downloads alive while the user keeps
 * browsing (or leaves the app). Three downloads run at once; the rest queue.
 */
public class MediaDownloadService extends Service {

    static final String ACTION_START = "com.samosa.minitube.action.START_MEDIA";
    static final String EXTRA_ID = "job_id";

    private static final String CHANNEL = "media_downloads";
    private static final int SUMMARY_ID = 4201;
    private static final int RESULT_BASE = 4300;

    private static volatile boolean running;
    private static final Set<String> ACTIVE = ConcurrentHashMap.newKeySet();

    private final Handler main = new Handler(Looper.getMainLooper());
    private ExecutorService pool;
    private NotificationManager manager;
    private long lastNotification;
    private long lastPersist;

    static boolean isRunning() {
        return running;
    }

    static int activeCount() {
        return ACTIVE.size();
    }

    static void start(Context context, String jobId) {
        if (context == null || jobId == null || jobId.isEmpty()) {
            return;
        }
        Intent intent = new Intent(context, MediaDownloadService.class)
                .setAction(ACTION_START)
                .putExtra(EXTRA_ID, jobId);
        try {
            if (Build.VERSION.SDK_INT >= 26) {
                context.startForegroundService(intent);
            } else {
                context.startService(intent);
            }
        } catch (Exception e) {
            Log.w("MiniTubeMedia", "can't start download service", e);
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        running = true;
        manager = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        createChannel();
        MediaJobStore.init(this);
        DownloadEngine.prime(this);
        pool = Executors.newFixedThreadPool(3);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        startForegroundSafely();
        String id = intent == null ? null : intent.getStringExtra(EXTRA_ID);
        if (ACTION_START.equals(intent == null ? null : intent.getAction())
                && id != null && !id.isEmpty()) {
            enqueue(id);
        }
        if (ACTIVE.isEmpty()) {
            main.postDelayed(this::stopIfIdle, 1500);
        }
        return START_NOT_STICKY;
    }

    private void enqueue(final String id) {
        if (!ACTIVE.add(id)) {
            return;
        }
        pool.execute(() -> {
            MediaJob job = MediaJobStore.get(this, id);
            if (job == null) {
                ACTIVE.remove(id);
                stopIfIdle();
                return;
            }
            if (!job.active()) {
                ACTIVE.remove(id);
                stopIfIdle();
                return;
            }
            DownloadEngine.executeJob(this, job, this::onJobChanged);
            ACTIVE.remove(id);
            MediaJobStore.persist(this);
            onJobChanged(job);
            stopIfIdle();
        });
    }

    private void onJobChanged(MediaJob job) {
        if (job == null) {
            return;
        }
        long now = System.currentTimeMillis();
        if (now - lastPersist > 1200) {
            lastPersist = now;
            MediaJobStore.persist(this);
        }
        if (!job.active()) {
            notifyResult(job);
        }
        if (now - lastNotification > 800 || !job.active()) {
            lastNotification = now;
            updateSummary();
        }
    }

    private void updateSummary() {
        List<MediaJob> jobs = MediaJobStore.all(this);
        int active = 0;
        float progress = 0;
        String title = "";
        long speed = 0;
        for (MediaJob job : jobs) {
            if (!job.active()) {
                continue;
            }
            active++;
            progress += Math.max(0, Math.min(100, job.progress));
            speed += (long) job.speed;
            if (title.isEmpty()) {
                title = job.title;
            }
        }
        if (active == 0) {
            return;
        }
        progress = progress / active;
        String text;
        if (active == 1) {
            text = String.format(Locale.US, "%.0f%%", progress);
            if (speed > 0) {
                text += " \u00b7 " + speedText(speed);
            }
            if (!title.isEmpty()) {
                text = title + " \u00b7 " + text;
            }
        } else {
            text = active + " downloads \u00b7 " + String.format(Locale.US, "%.0f%%", progress);
        }
        Notification.Builder builder = builder()
                .setContentTitle(active == 1 ? "Downloading video" : "Downloading videos")
                .setContentText(text)
                .setSmallIcon(R.drawable.ic_stat_download)
                .setContentIntent(openDownloads())
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setProgress(100, Math.max(0, Math.round(progress)), false);
        try {
            manager.notify(SUMMARY_ID, builder.build());
        } catch (Exception ignored) {
        }
    }

    private void notifyResult(MediaJob job) {
        int id = RESULT_BASE + Math.abs(job.id.hashCode() % 500);
        Notification.Builder builder = builder()
                .setSmallIcon(R.drawable.ic_stat_download)
                .setContentIntent(openDownloads())
                .setAutoCancel(true)
                .setOnlyAlertOnce(true);
        if (job.status == MediaJob.DONE) {
            builder.setContentTitle("Download complete")
                    .setContentText(job.title)
                    .setStyle(new Notification.BigTextStyle().bigText(
                            job.title + "\nSaved as " + job.fileName));
            Uri uri = job.fileUri == null || job.fileUri.isEmpty()
                    ? null : Uri.parse(job.fileUri);
            if (uri != null && !job.mime.isEmpty()) {
                try {
                    Intent view = new Intent(Intent.ACTION_VIEW)
                            .setDataAndType(uri, job.mime)
                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                                    | Intent.FLAG_ACTIVITY_NEW_TASK);
                    builder.setContentIntent(PendingIntent.getActivity(this, id, view,
                            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
                } catch (Exception ignored) {
                }
            }
        } else if (job.status == MediaJob.FAILED) {
            builder.setContentTitle("Download failed")
                    .setContentText(job.error)
                    .setStyle(new Notification.BigTextStyle()
                            .bigText(job.title + "\n" + job.error));
        } else {
            return;
        }
        try {
            manager.notify(id, builder.build());
        } catch (Exception ignored) {
        }
    }

    private void startForegroundSafely() {
        Notification notification = builder()
                .setContentTitle("AdBerry downloads")
                .setContentText("Preparing the media engine\u2026")
                .setSmallIcon(R.drawable.ic_stat_download)
                .setContentIntent(openDownloads())
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .build();
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                startForeground(SUMMARY_ID, notification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
            } else {
                startForeground(SUMMARY_ID, notification);
            }
        } catch (Throwable t) {
            Log.w("MiniTubeMedia", "foreground start failed", t);
        }
    }

    private PendingIntent openDownloads() {
        Intent intent = new Intent(this, MainActivity.class)
                .putExtra("open_downloads", true)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP
                        | Intent.FLAG_ACTIVITY_NEW_TASK);
        return PendingIntent.getActivity(this, 11, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private Notification.Builder builder() {
        if (Build.VERSION.SDK_INT >= 26) {
            return new Notification.Builder(this, CHANNEL);
        }
        return new Notification.Builder(this);
    }

    private void createChannel() {
        if (Build.VERSION.SDK_INT < 26 || manager == null) {
            return;
        }
        NotificationChannel channel = new NotificationChannel(CHANNEL,
                "Media downloads", NotificationManager.IMPORTANCE_LOW);
        channel.setDescription("yt-dlp download progress");
        channel.setShowBadge(false);
        channel.setSound(null, null);
        manager.createNotificationChannel(channel);
    }

    private void stopIfIdle() {
        if (ACTIVE.isEmpty() && MediaJobStore.activeCount(this) == 0) {
            MediaJobStore.persist(this);
            try {
                if (Build.VERSION.SDK_INT >= 24) {
                    stopForeground(STOP_FOREGROUND_REMOVE);
                } else {
                    stopForeground(true);
                }
            } catch (Throwable ignored) {
            }
            stopSelf();
        }
    }

    @Override
    public void onDestroy() {
        running = false;
        if (pool != null) {
            pool.shutdownNow();
        }
        // Worker threads are interrupted, so their cleanup may never run. Drop
        // the IDs or a retry of the same job would be ignored by enqueue().
        ACTIVE.clear();
        // Anything still running died with the service: make it resumable.
        for (MediaJob job : MediaJobStore.all(this)) {
            if (job.active()) {
                job.status = MediaJob.INTERRUPTED;
                job.speed = 0;
                job.etaSeconds = -1;
                job.error = "Download was interrupted. Tap retry to continue.";
                job.finishedAt = System.currentTimeMillis();
                MediaJobStore.saveNow(this, job);
            }
        }
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    static String speedText(long bytesPerSecond) {
        double value = bytesPerSecond;
        String unit = "B/s";
        if (value >= 1024d * 1024d * 1024d) {
            value /= 1024d * 1024d * 1024d;
            unit = "GB/s";
        } else if (value >= 1024d * 1024d) {
            value /= 1024d * 1024d;
            unit = "MB/s";
        } else if (value >= 1024d) {
            value /= 1024d;
            unit = "KB/s";
        }
        return String.format(Locale.US, "%.1f %s", value, unit);
    }
}

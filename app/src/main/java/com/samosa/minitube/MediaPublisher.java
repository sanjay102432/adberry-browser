package com.samosa.minitube;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;

import androidx.core.content.FileProvider;
import androidx.documentfile.provider.DocumentFile;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.List;
import java.util.Locale;

/**
 * Moves the engine's temporary output into the user's chosen folder:
 * a SAF tree when one was picked, otherwise Downloads/AdBerry through
 * MediaStore (API 29+) or the legacy public Downloads directory.
 */
final class MediaPublisher {

    private static final String SUBFOLDER = "AdBerry";

    static final class Result {
        Uri uri;
        String name = "";
        String mime = "";
    }

    private MediaPublisher() {
    }

    static Result publish(Context context, MediaJob job, File primary,
                          List<File> subtitles) throws IOException {
        String extension = MediaTypes.extensionOf(primary.getName());
        String mime = MediaTypes.mimeFor(extension);
        if ("audio".equals(job.mode)) {
            if (extension.equals("mp4") || extension.equals("m4a")) {
                mime = "audio/mp4";
            } else if (extension.equals("webm") || extension.equals("mka")) {
                mime = "audio/webm";
            } else if (extension.equals("ogg") || extension.equals("opus")) {
                mime = "audio/ogg";
            } else if (extension.equals("mkv")) {
                mime = "audio/x-matroska";
            }
        }
        String base = baseName(job);
        String name = uniqueBase(base) + "." + extension;

        Destination destination = openDestination(context, job, mime, name);
        if (destination == null) {
            destination = openAppFolder(context, job, mime, name);
        }
        if (destination == null) {
            throw new IOException("Can't open the download folder.");
        }
        try {
            copy(primary, destination.output);
            destination.finish(true);
        } catch (IOException e) {
            destination.finish(false);
            throw e;
        }

        if (subtitles != null) {
            int index = 0;
            for (File subtitle : subtitles) {
                index++;
                String lang = subtitleLanguage(subtitle, job, index);
                String subExt = MediaTypes.extensionOf(subtitle.getName());
                if (subExt.isEmpty()) {
                    subExt = "srt";
                }
                String subName = uniqueBase(base) + "." + lang + "." + subExt;
                try {
                    Destination sub = openDestination(context, job,
                            MediaTypes.mimeFor(subExt), subName);
                    if (sub == null) {
                        continue;
                    }
                    copy(subtitle, sub.output);
                    sub.finish(true);
                } catch (Exception ignored) {
                }
            }
        }

        Result result = new Result();
        result.uri = destination.uri;
        result.name = destination.name;
        result.mime = mime;
        return result;
    }

    private static String baseName(MediaJob job) {
        String title = MediaTypes.safeName(job.title);
        if ("audio".equals(job.mode)) {
            return MediaTypes.safeName(title);
        }
        String quality = job.qualityLabel == null ? "" : job.qualityLabel;
        int dot = quality.indexOf(" \u00b7");
        if (dot > 0) {
            quality = quality.substring(0, dot);
        }
        quality = MediaTypes.safeName(quality);
        if (!quality.isEmpty() && !"video".equalsIgnoreCase(quality)
                && !"best available".equalsIgnoreCase(quality)) {
            title = title + " [" + quality + "]";
        }
        return MediaTypes.safeName(title);
    }

    private static String uniqueBase(String base) {
        return base.length() > 100 ? base.substring(0, 100).trim() : base;
    }

    private static String subtitleLanguage(File file, MediaJob job, int index) {
        String name = file.getName();
        int dot = name.lastIndexOf('.');
        String stem = dot > 0 ? name.substring(0, dot) : name;
        int last = stem.lastIndexOf('.');
        String candidate = last >= 0 ? stem.substring(last + 1) : "";
        if (candidate.length() >= 2 && candidate.length() <= 12
                && candidate.matches("[A-Za-z0-9_-]+")) {
            return candidate;
        }
        if (job.subtitleLang != null && !job.subtitleLang.isEmpty()) {
            return job.subtitleLang;
        }
        return "sub" + index;
    }

    // ------------------------------------------------------------ destinations

    private abstract static class Destination {
        Uri uri;
        String name;
        OutputStream output;

        abstract void finish(boolean success) throws IOException;
    }

    private static Destination openDestination(Context context, MediaJob job,
                                               String mime, String name) {
        if (job.destUri != null && !job.destUri.isEmpty()) {
            try {
                Destination saf = openSaf(context, Uri.parse(job.destUri), mime, name);
                if (saf != null) {
                    return saf;
                }
            } catch (Exception ignored) {
            }
        }
        if (Build.VERSION.SDK_INT >= 29) {
            try {
                Destination store = openMediaStore(context, mime, name);
                if (store != null) {
                    return store;
                }
            } catch (Exception ignored) {
            }
        }
        if (context.checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE)
                == PackageManager.PERMISSION_GRANTED) {
            try {
                Destination legacy = openPublicDownloads(context, mime, name);
                if (legacy != null) {
                    return legacy;
                }
            } catch (Exception ignored) {
            }
        }
        return null;
    }

    private static Destination openSaf(Context context, Uri treeUri,
                                       String mime, final String requestedName) {
        DocumentFile tree = DocumentFile.fromTreeUri(context, treeUri);
        if (tree == null || !tree.isDirectory() || !tree.canWrite()) {
            return null;
        }
        String name = requestedName;
        String base = requestedName;
        String extension = "";
        int dot = requestedName.lastIndexOf('.');
        if (dot > 0) {
            base = requestedName.substring(0, dot);
            extension = requestedName.substring(dot);
        }
        int suffix = 2;
        while (tree.findFile(name) != null) {
            name = base + " (" + suffix++ + ")" + extension;
        }
        final DocumentFile file = tree.createFile(mime, name);
        if (file == null) {
            return null;
        }
        final OutputStream out;
        try {
            out = context.getContentResolver().openOutputStream(file.getUri());
        } catch (Exception e) {
            file.delete();
            return null;
        }
        if (out == null) {
            file.delete();
            return null;
        }
        final String savedName = file.getName() == null ? name : file.getName();
        return new Destination() {
            {
                this.uri = file.getUri();
                this.name = savedName;
                this.output = out;
            }

            @Override
            void finish(boolean success) {
                closeQuietly(output);
                if (!success) {
                    file.delete();
                }
            }
        };
    }

    private static Destination openMediaStore(Context context, String mime,
                                              final String requestedName) {
        if (Build.VERSION.SDK_INT < 29) {
            return null;
        }
        ContentResolver resolver = context.getContentResolver();
        String relative = Environment.DIRECTORY_DOWNLOADS + "/" + SUBFOLDER;
        String name = requestedName;
        String base = requestedName;
        String extension = "";
        int dot = requestedName.lastIndexOf('.');
        if (dot > 0) {
            base = requestedName.substring(0, dot);
            extension = requestedName.substring(dot);
        }
        int suffix = 2;
        while (existsInMediaStore(resolver, name, relative)) {
            name = base + " (" + suffix++ + ")" + extension;
        }
        ContentValues values = new ContentValues();
        values.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
        values.put(MediaStore.MediaColumns.MIME_TYPE, mime);
        values.put(MediaStore.MediaColumns.RELATIVE_PATH, relative);
        values.put(MediaStore.MediaColumns.IS_PENDING, 1);
        final Uri uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
        if (uri == null) {
            return null;
        }
        final OutputStream out;
        try {
            out = resolver.openOutputStream(uri);
        } catch (Exception e) {
            resolver.delete(uri, null, null);
            return null;
        }
        if (out == null) {
            resolver.delete(uri, null, null);
            return null;
        }
        final ContentValues done = new ContentValues();
        done.put(MediaStore.MediaColumns.IS_PENDING, 0);
        final ContentResolver finalResolver = resolver;
        final String savedName = name;
        return new Destination() {
            {
                this.uri = uri;
                this.name = savedName;
                this.output = out;
            }

            @Override
            void finish(boolean success) {
                closeQuietly(output);
                if (success) {
                    try {
                        finalResolver.update(uri, done, null, null);
                    } catch (Exception ignored) {
                    }
                } else {
                    try {
                        finalResolver.delete(uri, null, null);
                    } catch (Exception ignored) {
                    }
                }
            }
        };
    }

    private static boolean existsInMediaStore(ContentResolver resolver, String name,
                                              String relative) {
        Cursor cursor = null;
        try {
            cursor = resolver.query(MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                    new String[]{MediaStore.MediaColumns._ID},
                    MediaStore.MediaColumns.DISPLAY_NAME + "=? AND "
                            + MediaStore.MediaColumns.RELATIVE_PATH + "=?",
                    new String[]{name, relative}, null);
            return cursor != null && cursor.moveToFirst();
        } catch (Exception e) {
            return false;
        } finally {
            if (cursor != null) {
                cursor.close();
            }
        }
    }

    private static Destination openPublicDownloads(Context context, String mime,
                                                   final String requestedName)
            throws IOException {
        File dir = new File(Environment.getExternalStoragePublicDirectory(
                Environment.DIRECTORY_DOWNLOADS), SUBFOLDER);
        if (!dir.exists() && !dir.mkdirs()) {
            return null;
        }
        File target = uniqueFile(dir, requestedName);
        final OutputStream out = new FileOutputStream(target);
        final File file = target;
        final String displayName = target.getName();
        final String mediaType = mime;
        final Context app = context.getApplicationContext();
        return new Destination() {
            {
                this.uri = FileProvider.getUriForFile(app, app.getPackageName() + ".files", file);
                this.name = displayName;
                this.output = out;
            }

            @Override
            void finish(boolean success) {
                closeQuietly(output);
                if (!success) {
                    //noinspection ResultOfMethodCallIgnored
                    file.delete();
                }
            }
        };
    }

    private static Destination openAppFolder(Context context, MediaJob job,
                                             String mime, final String requestedName) {
        File base = context.getExternalFilesDir(Environment.DIRECTORY_MOVIES);
        if (base == null) {
            base = new File(context.getFilesDir(), "media");
        }
        File dir = new File(base, SUBFOLDER);
        if (!dir.exists() && !dir.mkdirs()) {
            return null;
        }
        File target = uniqueFile(dir, requestedName);
        try {
            final OutputStream out = new FileOutputStream(target);
            final File file = target;
            final String finalMime = mime;
            final Context app = context.getApplicationContext();
            return new Destination() {
                {
                    this.uri = FileProvider.getUriForFile(
                            app, app.getPackageName() + ".files", file);
                    this.name = target.getName();
                    this.output = out;
                }

                @Override
                void finish(boolean success) {
                    closeQuietly(output);
                    if (!success) {
                        //noinspection ResultOfMethodCallIgnored
                        file.delete();
                    }
                }
            };
        } catch (IOException e) {
            return null;
        }
    }

    private static File uniqueFile(File dir, String requestedName) {
        File file = new File(dir, requestedName);
        if (!file.exists()) {
            return file;
        }
        String base = requestedName;
        String extension = "";
        int dot = requestedName.lastIndexOf('.');
        if (dot > 0) {
            base = requestedName.substring(0, dot);
            extension = requestedName.substring(dot);
        }
        int suffix = 2;
        while (file.exists()) {
            file = new File(dir, base + " (" + suffix++ + ")" + extension);
        }
        return file;
    }

    // ------------------------------------------------------------------ io

    private static void copy(File source, OutputStream output) throws IOException {
        try (InputStream in = new FileInputStream(source)) {
            byte[] buffer = new byte[64 * 1024];
            int read;
            while ((read = in.read(buffer)) != -1) {
                output.write(buffer, 0, read);
            }
            output.flush();
        }
    }

    private static void closeQuietly(OutputStream output) {
        if (output == null) {
            return;
        }
        try {
            output.close();
        } catch (Exception ignored) {
        }
    }

    static void delete(Context context, MediaJob job) {
        if (job == null) {
            return;
        }
        boolean deleted = false;
        String uriString = job.fileUri;
        if (uriString != null && !uriString.isEmpty()) {
            try {
                Uri uri = Uri.parse(uriString);
                if ("content".equals(uri.getScheme())) {
                    deleted = context.getContentResolver().delete(uri, null, null) > 0;
                } else if ("file".equals(uri.getScheme())) {
                    deleted = new File(uri.getPath()).delete();
                }
            } catch (Exception ignored) {
            }
        }
        // MediaStore and SAF are handled above; app-folder FileProvider URIs are not
        // deletable through the resolver, so remove the file by name instead.
        if (!deleted && job.fileName != null && !job.fileName.isEmpty()) {
            for (File dir : candidateFolders(context)) {
                File file = new File(dir, job.fileName);
                if (file.exists()) {
                    //noinspection ResultOfMethodCallIgnored
                    file.delete();
                }
            }
        }
    }

    private static File[] candidateFolders(Context context) {
        File publicDir = new File(Environment.getExternalStoragePublicDirectory(
                Environment.DIRECTORY_DOWNLOADS), SUBFOLDER);
        File external = context.getExternalFilesDir(Environment.DIRECTORY_MOVIES);
        File appDir = external == null
                ? new File(context.getFilesDir(), "media/" + SUBFOLDER)
                : new File(external, SUBFOLDER);
        return new File[]{appDir, publicDir};
    }

    static String folderLabel(Context context, String treeUri) {
        if (treeUri == null || treeUri.isEmpty()) {
            return "Downloads/" + SUBFOLDER;
        }
        try {
            DocumentFile dir = DocumentFile.fromTreeUri(context, Uri.parse(treeUri));
            String name = dir == null ? null : dir.getName();
            return name == null || name.isEmpty() ? "Selected folder" : name;
        } catch (Exception e) {
            return "Selected folder";
        }
    }

    static String lower(String value) {
        return value == null ? "" : value.toLowerCase(Locale.ROOT);
    }
}

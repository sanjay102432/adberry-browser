package com.samosa.minitube;

import java.util.Locale;

/** Small MIME/extension table shared by the downloader and the file opener. */
final class MediaTypes {

    private MediaTypes() {
    }

    static String mimeFor(String extension) {
        if (extension == null) {
            return "application/octet-stream";
        }
        switch (extension.toLowerCase(Locale.ROOT)) {
            case "mp4":
            case "m4v":
                return "video/mp4";
            case "mkv":
                return "video/x-matroska";
            case "webm":
                return "video/webm";
            case "mov":
                return "video/quicktime";
            case "avi":
                return "video/x-msvideo";
            case "3gp":
                return "video/3gpp";
            case "ts":
                return "video/mp2t";
            case "mp3":
                return "audio/mpeg";
            case "m4a":
                return "audio/mp4";
            case "aac":
                return "audio/aac";
            case "opus":
                return "audio/ogg";
            case "ogg":
            case "oga":
                return "audio/ogg";
            case "flac":
                return "audio/flac";
            case "wav":
                return "audio/wav";
            case "srt":
                return "application/x-subrip";
            case "vtt":
                return "text/vtt";
            case "ass":
                return "text/x-ssa";
            default:
                return "application/octet-stream";
        }
    }

    static boolean isMedia(String extension) {
        String mime = mimeFor(extension);
        return mime.startsWith("video/") || mime.startsWith("audio/");
    }

    static boolean isSubtitle(String extension) {
        String lower = extension == null ? "" : extension.toLowerCase(Locale.ROOT);
        return lower.equals("srt") || lower.equals("vtt") || lower.equals("ass");
    }

    static String extensionOf(String name) {
        if (name == null) {
            return "";
        }
        int dot = name.lastIndexOf('.');
        if (dot < 0 || dot == name.length() - 1) {
            return "";
        }
        return name.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    /** Removes characters that are illegal in FAT/exFAT and in MediaStore. */
    static String safeName(String raw) {
        String name = raw == null ? "" : raw;
        name = name.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", " ");
        name = name.replaceAll("\\s+", " ").trim();
        name = name.replaceAll("^\\.+", "");
        if (name.isEmpty()) {
            name = "video";
        }
        if (name.length() > 110) {
            name = name.substring(0, 110).trim();
        }
        return name;
    }
}

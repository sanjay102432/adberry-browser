package com.samosa.minitube;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Parsed subset of yt-dlp's JSON output, shaped for the native picker. */
final class MediaInfo {

    String title = "";
    String uploader = "";
    String thumbnail = "";
    String webpageUrl = "";
    String extractor = "";
    String videoId = "";
    long duration;

    final List<Video> videos = new ArrayList<>();
    final List<Audio> audios = new ArrayList<>();
    final List<Subtitle> subtitles = new ArrayList<>();

    static final class Video {
        String formatId = "";
        String label = "";
        String ext = "mp4";
        String container = "mp4";
        String vcodec = "";
        String note = "";
        int height;
        int fps;
        long size;
        boolean needsAudio;
        boolean best;
    }

    static final class Audio {
        String label = "";
        String format = "best";
        String ext = "m4a";
        long size;
        boolean converted;
    }

    static final class Subtitle {
        String code = "";
        String name = "";
        boolean auto;
    }

    static MediaInfo parse(String raw, String sourceUrl) throws Exception {
        JSONObject root = new JSONObject(raw);
        MediaInfo info = new MediaInfo();
        info.title = clean(root.optString("title",
                root.optString("fulltitle", "Video")));
        info.uploader = clean(root.optString("uploader",
                root.optString("channel", "")));
        info.thumbnail = root.optString("thumbnail", "");
        info.webpageUrl = root.optString("webpage_url", sourceUrl);
        info.extractor = root.optString("extractor_key",
                root.optString("extractor", ""));
        info.videoId = root.optString("id", "");
        info.duration = root.optLong("duration", 0);

        JSONArray formats = root.optJSONArray("formats");
        Map<Integer, Video> byHeight = new LinkedHashMap<>();
        int bestM4aAbr = -1;
        int bestAnyAbr = -1;
        Audio bestM4a = null;
        Audio bestAny = null;

        if (formats != null) {
            for (int i = 0; i < formats.length(); i++) {
                JSONObject f = formats.optJSONObject(i);
                if (f == null) {
                    continue;
                }
                String ext = f.optString("ext", "").toLowerCase(Locale.ROOT);
                if (ext.isEmpty() || ext.equals("mhtml") || ext.equals("none")) {
                    continue;
                }
                String protocol = f.optString("protocol", "").toLowerCase(Locale.ROOT);
                if (protocol.contains("mhtml") || protocol.equals("images")) {
                    continue;
                }
                String vcodec = f.optString("vcodec", "none");
                String acodec = f.optString("acodec", "none");
                boolean hasVideo = !vcodec.isEmpty() && !vcodec.equals("none");
                boolean hasAudio = !acodec.isEmpty() && !acodec.equals("none");
                int height = f.optInt("height", 0);
                String note = f.optString("format_note", "");
                if (note.toLowerCase(Locale.ROOT).contains("storyboard")) {
                    continue;
                }
                long size = f.optLong("filesize", 0);
                if (size <= 0) {
                    size = f.optLong("filesize_approx", 0);
                }

                if (hasVideo && height > 0) {
                    Video v = new Video();
                    v.formatId = f.optString("format_id", "");
                    v.ext = ext;
                    v.vcodec = vcodec;
                    v.height = height;
                    v.fps = f.optInt("fps", 0);
                    v.note = note;
                    v.size = size;
                    v.needsAudio = !hasAudio;
                    v.container = containerFor(ext, !hasAudio);
                    v.label = labelFor(height, v.fps,
                            f.optString("dynamic_range", ""));
                    Video previous = byHeight.get(height);
                    if (previous == null || score(v, hasAudio ? "x" : "")
                            > score(previous, previous.needsAudio ? "" : "x")) {
                        byHeight.put(height, v);
                    }
                }

                if (hasAudio && !hasVideo) {
                    Audio a = new Audio();
                    a.size = size;
                    a.ext = ext;
                    int abr = f.optInt("abr", 0);
                    if (abr <= 0) {
                        abr = f.optInt("tbr", 0);
                    }
                    a.converted = false;
                    if (ext.equals("m4a") || ext.equals("mp4")) {
                        if (abr > bestM4aAbr) {
                            bestM4aAbr = abr;
                            bestM4a = a;
                            a.format = "m4a";
                        }
                    }
                    if (abr > bestAnyAbr) {
                        bestAnyAbr = abr;
                        bestAny = a;
                    }
                }
            }
        }

        List<Video> ordered = new ArrayList<>(byHeight.values());
        ordered.sort((a, b) -> Integer.compare(b.height, a.height));
        boolean hasVideo = !ordered.isEmpty();
        boolean hasAudio = bestAny != null;
        if (hasVideo) {
            Video best = new Video();
            best.best = true;
            best.label = "Best available";
            best.container = "mp4";
            best.ext = "mp4";
            best.needsAudio = true;
            info.videos.add(best);
            info.videos.addAll(ordered);
        }

        long duration = Math.max(0, info.duration);
        if (hasAudio) {
            Audio mp3 = new Audio();
            mp3.label = "MP3";
            mp3.format = "mp3";
            mp3.ext = "mp3";
            mp3.converted = true;
            mp3.size = duration > 0 ? duration * 40000L : 0;
            info.audios.add(mp3);

            Audio m4a = new Audio();
            m4a.label = "M4A";
            m4a.format = "m4a";
            m4a.ext = "m4a";
            m4a.converted = bestM4a == null;
            m4a.size = bestM4a != null ? bestM4a.size
                    : (duration > 0 ? duration * 24000L : 0);
            info.audios.add(m4a);

            Audio original = new Audio();
            original.label = "Best audio (original)";
            original.format = "best";
            original.ext = bestAny.ext;
            original.size = bestAny.size;
            info.audios.add(original);
        }

        if (!hasVideo && !hasAudio) {
            throw new IllegalStateException("No downloadable formats were found for this page.");
        }

        Map<String, Subtitle> subs = new LinkedHashMap<>();
        collectSubtitles(root.optJSONObject("subtitles"), false, subs);
        collectSubtitles(root.optJSONObject("automatic_captions"), true, subs);
        info.subtitles.addAll(subs.values());
        info.subtitles.sort(Comparator
                .comparing((Subtitle s) -> s.auto)
                .thenComparing(s -> s.name));

        return info;
    }

    private static int score(Video v, String acodec) {
        int score = 0;
        if (v.ext.equals("mp4")) {
            score += 120;
        }
        if (v.vcodec.startsWith("avc") || v.vcodec.startsWith("h264")) {
            score += 60;
        }
        if (acodec != null && !acodec.isEmpty() && !acodec.equals("none")) {
            score += 30;
        }
        if (v.fps >= 50) {
            score += 8;
        }
        if (v.size > 0) {
            score += (int) Math.min(20, v.size / (50L * 1024 * 1024));
        }
        if (v.vcodec.startsWith("av01")) {
            score -= 10;
        }
        return score;
    }

    private static String containerFor(String ext, boolean merge) {
        if (!merge) {
            if (ext.equals("mp4") || ext.equals("webm") || ext.equals("mkv")) {
                return ext;
            }
            return "mkv";
        }
        if (ext.equals("mp4")) {
            return "mp4";
        }
        return "mkv";
    }

    private static String labelFor(int height, int fps, String dynamicRange) {
        String label;
        if (height >= 2160) {
            label = "2160p \u00b7 4K";
        } else if (height >= 1440) {
            label = "1440p \u00b7 2K";
        } else if (height >= 1080) {
            label = "1080p \u00b7 Full HD";
        } else if (height >= 720) {
            label = "720p \u00b7 HD";
        } else if (height >= 480) {
            label = "480p";
        } else if (height >= 360) {
            label = "360p";
        } else if (height >= 240) {
            label = "240p";
        } else {
            label = height + "p";
        }
        if (fps >= 50) {
            label += " \u00b7 " + fps + "fps";
        }
        String range = dynamicRange == null ? "" : dynamicRange.toLowerCase(Locale.ROOT);
        if (range.contains("hdr")) {
            label += " \u00b7 HDR";
        }
        return label;
    }

    private static void collectSubtitles(JSONObject source, boolean auto,
                                         Map<String, Subtitle> out) {
        if (source == null) {
            return;
        }
        Iterator<String> keys = source.keys();
        while (keys.hasNext()) {
            String code = keys.next();
            if (code == null || code.isEmpty() || code.equals("live_chat")) {
                continue;
            }
            Subtitle existing = out.get(code);
            if (existing != null && !existing.auto) {
                continue;
            }
            Subtitle subtitle = new Subtitle();
            subtitle.code = code;
            subtitle.auto = auto;
            String name = languageName(code);
            subtitle.name = auto ? name + " (auto)" : name;
            out.put(code, subtitle);
        }
    }

    private static String languageName(String code) {
        try {
            Locale locale = Locale.forLanguageTag(code.replace('_', '-'));
            String name = locale.getDisplayLanguage(Locale.ENGLISH);
            if (name != null && !name.isEmpty() && !name.equalsIgnoreCase("und")) {
                return Character.toUpperCase(name.charAt(0)) + name.substring(1);
            }
        } catch (Exception ignored) {
        }
        return code.toUpperCase(Locale.ROOT);
    }

    private static String clean(String value) {
        if (value == null) {
            return "";
        }
        return value.replace('\n', ' ').replace('\r', ' ').trim();
    }

    List<Subtitle> limitedSubtitles() {
        if (subtitles.size() <= 30) {
            return subtitles;
        }
        return Collections.unmodifiableList(subtitles.subList(0, 30));
    }
}

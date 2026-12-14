package com.samosa.minitube;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Bottom sheet with the real formats returned by yt-dlp. Nothing downloads
 * until the user picks a row and taps the Download button.
 */
final class MediaPickerDialog {

    interface Listener {
        void onDownload(MediaJob job);

        void onPickFolder();
    }

    private final Activity activity;
    private final Prefs prefs;
    private final MediaInfo info;
    private final String pageUrl;
    private final Listener listener;
    private final boolean dark;
    private final Dialog dialog;

    private final int surface;
    private final int surface2;
    private final int textColor;
    private final int dimColor;
    private final int accent;

    private final List<ChoiceRow> videoRows = new ArrayList<>();
    private final List<ChoiceRow> audioRows = new ArrayList<>();
    private MediaInfo.Video selectedVideo;
    private MediaInfo.Audio selectedAudio;
    private String subtitleCode = "";
    private String subtitleName = "None";
    private TextView folderValue;
    private TextView subtitleValue;

    MediaPickerDialog(Activity activity, Prefs prefs, MediaInfo info,
                      String pageUrl, Listener listener) {
        this.activity = activity;
        this.prefs = prefs;
        this.info = info;
        this.pageUrl = pageUrl;
        this.listener = listener;
        this.dark = prefs.dark();
        this.surface = color(dark ? R.color.surface : R.color.light_bg);
        this.surface2 = color(dark ? R.color.surface2 : R.color.light_surface2);
        this.textColor = color(dark ? R.color.text : R.color.light_text);
        this.dimColor = color(dark ? R.color.text_dim : R.color.light_text_dim);
        this.accent = color(R.color.accent);

        dialog = new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setCanceledOnTouchOutside(true);
        dialog.setContentView(build());
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            window.setGravity(Gravity.BOTTOM);
            window.addFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            android.view.WindowManager.LayoutParams attrs = window.getAttributes();
            attrs.dimAmount = 0.5f;
            window.setAttributes(attrs);
            int height = (int) (activity.getResources().getDisplayMetrics().heightPixels * 0.88f);
            window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, height);
        }

        if (!info.videos.isEmpty()) {
            selectedVideo = info.videos.get(0);
        } else if (!info.audios.isEmpty()) {
            selectedAudio = info.audios.get(0);
        }
        refreshSelection();
    }

    void show() {
        dialog.show();
    }

    void dismiss() {
        dialog.dismiss();
    }

    void refreshFolder() {
        if (folderValue != null) {
            folderValue.setText(MediaPublisher.folderLabel(activity, prefs.mediaDest()));
        }
    }

    // ------------------------------------------------------------------- ui

    private View build() {
        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(roundedTop(surface, dp(22)));
        root.setPadding(dp(18), dp(10), dp(18), dp(12));

        View handle = new View(activity);
        GradientDrawable handleBg = new GradientDrawable();
        handleBg.setColor(surface2);
        handleBg.setCornerRadius(dp(3));
        handle.setBackground(handleBg);
        LinearLayout.LayoutParams handleParams = new LinearLayout.LayoutParams(dp(42), dp(4));
        handleParams.gravity = Gravity.CENTER_HORIZONTAL;
        handleParams.topMargin = dp(2);
        handleParams.bottomMargin = dp(10);
        root.addView(handle, handleParams);

        LinearLayout header = new LinearLayout(activity);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        root.addView(header, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout titles = new LinearLayout(activity);
        titles.setOrientation(LinearLayout.VERTICAL);
        header.addView(titles, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView title = new TextView(activity);
        title.setText(info.title == null || info.title.isEmpty() ? "Video" : info.title);
        title.setTextColor(textColor);
        title.setTextSize(17);
        title.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        title.setMaxLines(2);
        title.setEllipsize(TextUtils.TruncateAt.END);
        titles.addView(title);

        TextView meta = new TextView(activity);
        StringBuilder metaText = new StringBuilder();
        if (!info.extractor.isEmpty()) {
            metaText.append(info.extractor);
        }
        if (info.duration > 0) {
            if (metaText.length() > 0) {
                metaText.append(" \u00b7 ");
            }
            metaText.append(duration(info.duration));
        }
        if (metaText.length() == 0) {
            metaText.append("Choose a format");
        }
        meta.setText(metaText);
        meta.setTextColor(dimColor);
        meta.setTextSize(12);
        meta.setPadding(0, dp(3), 0, 0);
        titles.addView(meta);

        TextView close = new TextView(activity);
        close.setText("\u2715");
        close.setTextColor(dimColor);
        close.setTextSize(18);
        close.setGravity(Gravity.CENTER);
        close.setContentDescription("Close");
        close.setOnClickListener(v -> dialog.dismiss());
        header.addView(close, new LinearLayout.LayoutParams(dp(40), dp(40)));

        ScrollView scroll = new ScrollView(activity);
        scroll.setFillViewport(false);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout content = new LinearLayout(activity);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(0, dp(8), 0, 0);
        scroll.addView(content, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        if (!info.videos.isEmpty()) {
            content.addView(section("VIDEO"));
            for (int i = 0; i < info.videos.size(); i++) {
                final MediaInfo.Video video = info.videos.get(i);
                String label = video.label;
                String detail;
                if (video.best) {
                    detail = "MP4 \u00b7 highest resolution + audio";
                } else {
                    detail = video.ext.toUpperCase(Locale.ROOT);
                    if (video.size > 0) {
                        detail += " \u00b7 " + bytes(video.size);
                    }
                    if (video.needsAudio) {
                        detail += " \u00b7 + audio";
                    }
                }
                ChoiceRow row = new ChoiceRow(label, detail, video.size, video, null);
                row.view.setOnClickListener(v -> {
                    selectedVideo = video;
                    selectedAudio = null;
                    refreshSelection();
                });
                videoRows.add(row);
                content.addView(row.view);
            }
        }

        if (!info.audios.isEmpty()) {
            content.addView(section("AUDIO"));
            for (int i = 0; i < info.audios.size(); i++) {
                final MediaInfo.Audio audio = info.audios.get(i);
                String detail;
                if ("mp3".equals(audio.format)) {
                    detail = "MP3 \u00b7 converted with FFmpeg";
                } else if ("m4a".equals(audio.format)) {
                    detail = "M4A \u00b7 AAC audio";
                } else {
                    detail = audio.ext.toUpperCase(Locale.ROOT) + " \u00b7 original stream";
                }
                ChoiceRow row = new ChoiceRow(audio.label, detail, audio.size, null, audio);
                row.view.setOnClickListener(v -> {
                    selectedAudio = audio;
                    selectedVideo = null;
                    refreshSelection();
                });
                audioRows.add(row);
                content.addView(row.view);
            }
        }

        content.addView(section("SUBTITLES"));
        LinearLayout subtitleRow = rowShell();
        LinearLayout subtitleTexts = new LinearLayout(activity);
        subtitleTexts.setOrientation(LinearLayout.VERTICAL);
        TextView subtitleTitle = new TextView(activity);
        subtitleTitle.setText("Subtitles");
        subtitleTitle.setTextColor(textColor);
        subtitleTitle.setTextSize(14);
        subtitleTexts.addView(subtitleTitle);
        TextView subtitleHint = new TextView(activity);
        subtitleHint.setText(info.subtitles.isEmpty()
                ? "Only auto-generated captions are available, if any"
                : info.subtitles.size() + " languages available");
        subtitleHint.setTextColor(dimColor);
        subtitleHint.setTextSize(11);
        subtitleHint.setPadding(0, dp(2), 0, 0);
        subtitleTexts.addView(subtitleHint);
        subtitleRow.addView(subtitleTexts, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        subtitleValue = new TextView(activity);
        subtitleValue.setText(subtitleName);
        subtitleValue.setTextColor(accent);
        subtitleValue.setTextSize(12);
        subtitleRow.addView(subtitleValue);
        subtitleRow.setOnClickListener(v -> chooseSubtitle());
        content.addView(subtitleRow);

        content.addView(section("SAVE TO"));
        LinearLayout folderRow = rowShell();
        LinearLayout folderTexts = new LinearLayout(activity);
        folderTexts.setOrientation(LinearLayout.VERTICAL);
        TextView folderTitle = new TextView(activity);
        folderTitle.setText("Download folder");
        folderTitle.setTextColor(textColor);
        folderTitle.setTextSize(14);
        folderTexts.addView(folderTitle);
        folderValue = new TextView(activity);
        folderValue.setText(MediaPublisher.folderLabel(activity, prefs.mediaDest()));
        folderValue.setTextColor(dimColor);
        folderValue.setTextSize(11);
        folderValue.setPadding(0, dp(2), 0, 0);
        folderTexts.addView(folderValue);
        folderRow.addView(folderTexts, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView change = new TextView(activity);
        change.setText("Change");
        change.setTextColor(accent);
        change.setTextSize(12);
        change.setPadding(dp(8), dp(6), dp(8), dp(6));
        folderRow.addView(change);
        folderRow.setOnClickListener(v -> listener.onPickFolder());
        content.addView(folderRow);

        TextView note = new TextView(activity);
        note.setText("Downloads keep running in the background while you browse.");
        note.setTextColor(dimColor);
        note.setTextSize(11);
        note.setPadding(dp(4), dp(12), dp(4), dp(4));
        content.addView(note);

        TextView button = new TextView(activity);
        button.setText("Download");
        button.setTextColor(Color.WHITE);
        button.setTextSize(15);
        button.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        button.setGravity(Gravity.CENTER);
        GradientDrawable buttonBg = new GradientDrawable();
        buttonBg.setColor(accent);
        buttonBg.setCornerRadius(dp(14));
        button.setBackground(buttonBg);
        button.setClickable(true);
        button.setFocusable(true);
        button.setOnClickListener(v -> startJob());
        LinearLayout.LayoutParams buttonParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(50));
        buttonParams.topMargin = dp(10);
        root.addView(button, buttonParams);

        return root;
    }

    private void chooseSubtitle() {
        List<String> labels = new ArrayList<>();
        labels.add("None");
        for (MediaInfo.Subtitle subtitle : info.limitedSubtitles()) {
            labels.add(subtitle.name);
        }
        int checked = 0;
        for (int i = 0; i < info.limitedSubtitles().size(); i++) {
            if (info.limitedSubtitles().get(i).code.equals(subtitleCode)) {
                checked = i + 1;
                break;
            }
        }
        int theme = dark ? android.R.style.Theme_Material_Dialog_Alert
                : android.R.style.Theme_Material_Light_Dialog_Alert;
        AlertDialog.Builder builder = new AlertDialog.Builder(activity, theme)
                .setTitle("Subtitles")
                .setSingleChoiceItems(labels.toArray(new String[0]), checked,
                        (dialogInterface, which) -> {
                            if (which == 0) {
                                subtitleCode = "";
                                subtitleName = "None";
                            } else {
                                MediaInfo.Subtitle subtitle = info.limitedSubtitles().get(which - 1);
                                subtitleCode = subtitle.code;
                                subtitleName = subtitle.name;
                            }
                            subtitleValue.setText(subtitleName);
                            dialogInterface.dismiss();
                        });
        AlertDialog alert = builder.create();
        alert.show();
    }

    private void startJob() {
        MediaJob job = new MediaJob();
        job.id = "m" + System.currentTimeMillis()
                + Integer.toHexString((int) (Math.random() * 0xFFFF));
        job.url = pageUrl;
        job.title = info.title == null || info.title.isEmpty() ? "Video" : info.title;
        job.uploader = info.uploader;
        job.thumbnail = info.thumbnail;
        job.extractor = info.extractor;
        job.subtitleLang = subtitleCode;
        job.destUri = prefs.mediaDest();
        job.status = MediaJob.QUEUED;

        if (selectedAudio != null) {
            job.mode = "audio";
            job.qualityLabel = selectedAudio.label;
            job.audioFormat = selectedAudio.format;
            job.formatId = "";
            job.container = selectedAudio.ext;
            job.expectedBytes = selectedAudio.size;
            if (!"best".equals(selectedAudio.format)) {
                job.needsAudio = true;
            }
        } else {
            MediaInfo.Video video = selectedVideo;
            if (video == null && !info.videos.isEmpty()) {
                video = info.videos.get(0);
            }
            if (video == null) {
                return;
            }
            job.mode = "video";
            job.qualityLabel = video.label;
            job.formatId = video.formatId;
            job.container = video.container;
            job.needsAudio = video.needsAudio || video.best;
            job.expectedBytes = video.size;
        }

        listener.onDownload(job);
        dialog.dismiss();
    }

    private void refreshSelection() {
        for (ChoiceRow row : videoRows) {
            row.setSelected(selectedVideo != null && row.matchesVideo(selectedVideo));
        }
        for (ChoiceRow row : audioRows) {
            row.setSelected(selectedAudio != null && row.matchesAudio(selectedAudio));
        }
    }

    // ------------------------------------------------------------- components

    private final class ChoiceRow {
        final View view;
        final View check;
        private final MediaInfo.Video video;
        private final MediaInfo.Audio audio;

        ChoiceRow(String title, String detail, long size,
                  MediaInfo.Video video, MediaInfo.Audio audio) {
            this.video = video;
            this.audio = audio;

            LinearLayout row = rowShell();
            check = new View(activity);
            row.addView(check, new LinearLayout.LayoutParams(dp(18), dp(18)));

            LinearLayout texts = new LinearLayout(activity);
            texts.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams textParams = new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            textParams.leftMargin = dp(12);
            row.addView(texts, textParams);

            TextView titleView = new TextView(activity);
            titleView.setText(title);
            titleView.setTextColor(textColor);
            titleView.setTextSize(14);
            texts.addView(titleView);

            TextView detailView = new TextView(activity);
            detailView.setText(detail);
            detailView.setTextColor(dimColor);
            detailView.setTextSize(11);
            detailView.setPadding(0, dp(2), 0, 0);
            texts.addView(detailView);

            if (size > 0) {
                TextView sizeView = new TextView(activity);
                sizeView.setText(bytes(size));
                sizeView.setTextColor(dimColor);
                sizeView.setTextSize(11);
                row.addView(sizeView);
            }
            view = row;
        }

        boolean matchesVideo(MediaInfo.Video other) {
            return video == other;
        }

        boolean matchesAudio(MediaInfo.Audio other) {
            return audio == other;
        }

        void setSelected(boolean selected) {
            GradientDrawable dot = new GradientDrawable();
            dot.setShape(GradientDrawable.OVAL);
            dot.setColor(selected ? accent : Color.TRANSPARENT);
            dot.setStroke(dp(2), selected ? accent : dimColor);
            check.setBackground(dot);
        }
    }

    private LinearLayout rowShell() {
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(4), dp(11), dp(4), dp(11));
        row.setBackground(activity.getDrawable(
                android.R.drawable.list_selector_background));
        row.setClickable(true);
        row.setFocusable(true);
        row.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return row;
    }

    private TextView section(String label) {
        TextView view = new TextView(activity);
        view.setText(label);
        view.setTextColor(dimColor);
        view.setTextSize(10);
        view.setLetterSpacing(0.12f);
        view.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        view.setPadding(dp(4), dp(14), dp(4), dp(3));
        return view;
    }

    private GradientDrawable roundedTop(int color, float radius) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadii(new float[]{radius, radius, radius, radius, 0, 0, 0, 0});
        return drawable;
    }

    private int color(int res) {
        return activity.getColor(res);
    }

    private int dp(float value) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP,
                value, activity.getResources().getDisplayMetrics()));
    }

    private static String duration(long seconds) {
        long hours = seconds / 3600;
        long minutes = (seconds % 3600) / 60;
        long secs = seconds % 60;
        if (hours > 0) {
            return String.format(Locale.US, "%d:%02d:%02d", hours, minutes, secs);
        }
        return String.format(Locale.US, "%d:%02d", minutes, secs);
    }

    static String bytes(long value) {
        if (value <= 0) {
            return "";
        }
        double size = value;
        String[] units = {"B", "KB", "MB", "GB", "TB"};
        int unit = 0;
        while (size >= 1024 && unit < units.length - 1) {
            size /= 1024;
            unit++;
        }
        return String.format(Locale.US, unit == 0 ? "%.0f %s" : "%.1f %s",
                size, units[unit]);
    }
}

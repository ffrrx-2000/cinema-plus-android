
package com.cinemaplus.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.pm.ActivityInfo;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

import androidx.media3.common.C;
import androidx.media3.common.Format;
import androidx.media3.common.MediaItem;
import androidx.media3.common.Player;
import androidx.media3.common.TrackSelectionOverride;
import androidx.media3.common.Tracks;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.ui.AspectRatioFrameLayout;
import androidx.media3.ui.PlayerView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.TreeMap;
import java.util.Map;

public class PlayerActivity extends Activity {

    private static final int RED = 0xFFE50914;
    private static final int DARK = 0xFF080A10;

    private static final int I_PLAY = 1;
    private static final int I_PAUSE = 2;
    private static final int I_BACK = 3;
    private static final int I_FORWARD = 4;
    private static final int I_LOCK = 5;
    private static final int I_UNLOCK = 6;
    private static final int I_VOLUME = 7;
    private static final int I_SETTINGS = 8;
    private static final int I_EPISODES = 9;
    private static final int I_FULLSCREEN = 10;
    private static final int I_CLOSE = 11;

    private ExoPlayer player;
    private PlayerView playerView;

    private FrameLayout root, lockLayer, episodeSheet, sheetContent;
    private LinearLayout topBar, bottomPanel, centerControls;
    private LinearLayout seasonTabs, episodeCards;

    private TextView titleView, timeView, sheetTitle;
    private IconView playIcon, lockIndicator;
    private SeekBar progressBar;

    private final Handler handler = new Handler(Looper.getMainLooper());

    private boolean locked = false;
    private boolean userSeeking = false;
    private boolean outsideSheetGesture = false;

    private float touchDownX, touchDownY;
    private long touchDownTime;

    private JSONArray episodes = new JSONArray();
    private final TreeMap<Integer, List<JSONObject>> seasonMap = new TreeMap<>();

    private String currentTitle = "Cinema Plus";
    private AudioManager audioManager;

    private final Runnable hideRunnable = this::hideControls;

    private final Runnable fadeLockIndicator = () -> {
        if (locked && lockIndicator != null) {
            lockIndicator.animate().alpha(0.25f).setDuration(500).start();
        }
    };

    private final Runnable progressRunnable = new Runnable() {
        @Override
        public void run() {
            if (player != null && progressBar != null) {
                long duration = player.getDuration();
                long position = player.getCurrentPosition();

                if (duration > 0) {
                    progressBar.setMax((int) Math.min(Integer.MAX_VALUE, duration));
                    if (!userSeeking) {
                        progressBar.setProgress((int) Math.min(Integer.MAX_VALUE, position));
                    }
                }
                timeView.setText(formatTime(position) + " / " + formatTime(duration));
            }
            handler.postDelayed(this, 500);
        }
    };

    private void hideControls() {
        if (!locked && episodeSheet.getVisibility() != View.VISIBLE) {
            showControls(false);
        }
    }

    @Override
    public void onCreate(Bundle state) {
        super.onCreate(state);

        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().setStatusBarColor(Color.BLACK);
        getWindow().setNavigationBarColor(Color.BLACK);
        setImmersive();

        setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);

        String mediaUrl = getIntent().getStringExtra("url");
        currentTitle = getIntent().getStringExtra("title");
        if (currentTitle == null || currentTitle.trim().isEmpty()) {
            currentTitle = "Cinema Plus";
        }

        try {
            episodes = new JSONArray(getIntent().getStringExtra("playlist") == null
                    ? "[]" : getIntent().getStringExtra("playlist"));
        } catch (Exception e) {
            episodes = new JSONArray();
        }

        groupEpisodes();

        if (mediaUrl == null || mediaUrl.trim().isEmpty()) {
            finish();
            return;
        }

        audioManager = (AudioManager) getSystemService(Context.AUDIO_SERVICE);

        buildInterface();

        player = new ExoPlayer.Builder(this).build();
        playerView.setPlayer(player);
        player.setMediaItem(MediaItem.fromUri(mediaUrl));
        resume(mediaUrl);
        player.prepare();
        player.play();

        player.addListener(new Player.Listener() {
            @Override
            public void onIsPlayingChanged(boolean playing) {
                playIcon.setIcon(playing ? I_PAUSE : I_PLAY);
            }

            @Override
            public void onPlaybackStateChanged(int state) {
                if (state == Player.STATE_ENDED) showControls(true);
            }
        });

        handler.post(progressRunnable);
        showControls(true);
        root.postDelayed(() -> root.animate().alpha(1f).setDuration(220).start(), 30);
    }

    private void groupEpisodes() {
        seasonMap.clear();

        for (int i = 0; i < episodes.length(); i++) {
            JSONObject item = episodes.optJSONObject(i);
            if (item == null) continue;

            int season = item.optInt("season", 1);
            if (season <= 0) continue;

            if (!seasonMap.containsKey(season)) {
                seasonMap.put(season, new ArrayList<>());
            }
            seasonMap.get(season).add(item);
        }

        for (Map.Entry<Integer, List<JSONObject>> entry : seasonMap.entrySet()) {
            entry.getValue().sort((a, b) ->
                    Integer.compare(a.optInt("episode", 0), b.optInt("episode", 0)));
        }
    }

    private void buildInterface() {
        root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);
        root.setAlpha(0f);

        playerView = new PlayerView(this);
        playerView.setUseController(false);
        playerView.setResizeMode(AspectRatioFrameLayout.RESIZE_MODE_FIT);
        playerView.setShowBuffering(PlayerView.SHOW_BUFFERING_ALWAYS);
        playerView.setKeepContentOnPlayerReset(true);

        root.addView(playerView, new FrameLayout.LayoutParams(-1, -1));

        topBar = new LinearLayout(this);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setPadding(dp(20), dp(6), dp(20), dp(6));
        topBar.setBackground(new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xEE080A10, 0x00080A10}));

        titleView = text(currentTitle, 16, Color.WHITE, true);
        topBar.addView(titleView, new LinearLayout.LayoutParams(0, dp(46), 1));

        FrameLayout close = iconBox(I_CLOSE, Color.WHITE);
        close.setOnClickListener(v -> finish());
        topBar.addView(close, new LinearLayout.LayoutParams(dp(48), dp(44)));

        root.addView(topBar, new FrameLayout.LayoutParams(-1, dp(58), Gravity.TOP));

        centerControls = new LinearLayout(this);
        centerControls.setGravity(Gravity.CENTER);

        FrameLayout rewind = seekButton(false);
        rewind.setOnClickListener(v -> {
            seek(-10000);
            resetHideTimer();
        });

        FrameLayout playBox = new FrameLayout(this);
        playBox.setBackground(round(RED, dp(50)));
        playBox.setElevation(dp(8));

        playIcon = new IconView(this, I_PLAY, Color.WHITE);
        playBox.addView(playIcon, new FrameLayout.LayoutParams(-1, -1));
        playBox.setOnClickListener(v -> {
            if (player != null) {
                if (player.isPlaying()) player.pause();
                else player.play();
            }
            resetHideTimer();
        });

        FrameLayout forward = seekButton(true);
        forward.setOnClickListener(v -> {
            seek(10000);
            resetHideTimer();
        });

        centerControls.addView(rewind, new LinearLayout.LayoutParams(dp(78), dp(76)));
        LinearLayout.LayoutParams pp = new LinearLayout.LayoutParams(dp(78), dp(78));
        pp.setMargins(dp(22), 0, dp(22), 0);
        centerControls.addView(playBox, pp);
        centerControls.addView(forward, new LinearLayout.LayoutParams(dp(78), dp(76)));

        root.addView(centerControls, new FrameLayout.LayoutParams(-2, dp(100), Gravity.CENTER));

        bottomPanel = new LinearLayout(this);
        bottomPanel.setOrientation(LinearLayout.VERTICAL);
        bottomPanel.setPadding(dp(18), dp(8), dp(18), dp(12));
        bottomPanel.setBackground(new GradientDrawable(
                GradientDrawable.Orientation.BOTTOM_TOP,
                new int[]{0xF2080A10, 0x00080A10}));

        LinearLayout seekRow = new LinearLayout(this);
        seekRow.setGravity(Gravity.CENTER_VERTICAL);

        timeView = text("00:00 / 00:00", 11, Color.WHITE, false);
        seekRow.addView(timeView, new LinearLayout.LayoutParams(dp(105), dp(34)));

        progressBar = new SeekBar(this);
        progressBar.setMax(1000);
        progressBar.setProgressTintList(ColorStateList.valueOf(RED));
        progressBar.setProgressBackgroundTintList(ColorStateList.valueOf(0x66FFFFFF));
        progressBar.setThumbTintList(ColorStateList.valueOf(Color.WHITE));
        seekRow.addView(progressBar, new LinearLayout.LayoutParams(0, dp(34), 1));
        bottomPanel.addView(seekRow);

        progressBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onStartTrackingTouch(SeekBar s) {
                userSeeking = true;
                handler.removeCallbacks(hideRunnable);
            }

            @Override
            public void onStopTrackingTouch(SeekBar s) {
                if (player != null && player.getDuration() > 0) {
                    player.seekTo(s.getProgress());
                }
                userSeeking = false;
                resetHideTimer();
            }

            @Override
            public void onProgressChanged(SeekBar s, int p, boolean user) {
                if (user && player != null) {
                    timeView.setText(formatTime(p) + " / " + formatTime(player.getDuration()));
                }
            }
        });

        LinearLayout actions = new LinearLayout(this);
        actions.setGravity(Gravity.CENTER);

        LinearLayout lock = bottomButton(I_LOCK, "قفل");
        lock.setOnClickListener(v -> enableLock());
        addAction(actions, lock);

        LinearLayout volume = bottomButton(I_VOLUME, "الصوت");
        volume.setOnClickListener(v -> showVolumeSheet());
        addAction(actions, volume);

        LinearLayout quality = bottomButton(I_SETTINGS, "الجودة");
        quality.setOnClickListener(v -> showQualitySheet());
        addAction(actions, quality);

        LinearLayout eps = bottomButton(I_EPISODES, "الحلقات");
        eps.setOnClickListener(v -> showEpisodesSheet());
        if (seasonMap.isEmpty()) eps.setVisibility(View.GONE);
        addAction(actions, eps);

        LinearLayout fullscreen = bottomButton(I_FULLSCREEN, "الشاشة");
        fullscreen.setOnClickListener(v -> {
            setImmersive();
            resetHideTimer();
        });
        addAction(actions, fullscreen);

        bottomPanel.addView(actions);
        root.addView(bottomPanel, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));

        buildEpisodeSheet();
        buildLockLayer();

        setContentView(root);
    }

    // تعريف واحد فقط للدالة؛ تم حذف التعريف المكرر الذي تسبب بفشل البناء.
    private FrameLayout seekButton(boolean forward) {
        FrameLayout box = new FrameLayout(this);

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setGravity(Gravity.CENTER);

        IconView arrow = new IconView(this, forward ? I_FORWARD : I_BACK, Color.WHITE);
        content.addView(arrow, new LinearLayout.LayoutParams(dp(42), dp(40)));

        TextView seconds = text("10", 11, Color.WHITE, true);
        seconds.setGravity(Gravity.CENTER);
        content.addView(seconds, new LinearLayout.LayoutParams(-1, dp(18)));

        box.addView(content, new FrameLayout.LayoutParams(-1, -1));
        return box;
    }

    private void buildEpisodeSheet() {
        episodeSheet = new FrameLayout(this);
        episodeSheet.setVisibility(View.GONE);
        episodeSheet.setBackground(round(0xF20D111B, dp(22)));
        episodeSheet.setElevation(dp(24));

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(18), dp(12), dp(18), dp(12));

        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);

        sheetTitle = text("الحلقات", 17, Color.WHITE, true);
        header.addView(sheetTitle, new LinearLayout.LayoutParams(0, dp(36), 1));

        TextView close = text("إغلاق", 12, 0xFFBBBBBB, true);
        close.setGravity(Gravity.CENTER);
        close.setPadding(dp(12), 0, dp(12), 0);
        close.setOnClickListener(v -> closeEpisodeSheet());
        header.addView(close, new LinearLayout.LayoutParams(-2, dp(34)));

        content.addView(header);

        HorizontalScrollView tabScroll = new HorizontalScrollView(this);
        tabScroll.setHorizontalScrollBarEnabled(false);

        seasonTabs = new LinearLayout(this);
        seasonTabs.setGravity(Gravity.CENTER_VERTICAL);
        seasonTabs.setPadding(0, dp(5), 0, dp(8));
        tabScroll.addView(seasonTabs);

        content.addView(tabScroll, new LinearLayout.LayoutParams(-1, dp(48)));

        HorizontalScrollView cardScroll = new HorizontalScrollView(this);
        cardScroll.setHorizontalScrollBarEnabled(false);

        episodeCards = new LinearLayout(this);
        episodeCards.setGravity(Gravity.CENTER_VERTICAL);
        episodeCards.setPadding(0, dp(3), 0, dp(4));
        cardScroll.addView(episodeCards);

        content.addView(cardScroll, new LinearLayout.LayoutParams(-1, 0, 1));

        episodeSheet.addView(content, new FrameLayout.LayoutParams(-1, -1));

        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(
                -1, dp(250), Gravity.BOTTOM);
        params.setMargins(dp(8), 0, dp(8), dp(8));
        root.addView(episodeSheet, params);
    }

    private void buildLockLayer() {
        lockLayer = new FrameLayout(this);
        lockLayer.setVisibility(View.GONE);
        lockLayer.setClickable(false);

        lockIndicator = new IconView(this, I_LOCK, Color.WHITE);
        lockIndicator.setBackground(round(0xDD151923, dp(24)));
        lockIndicator.setPadding(dp(11), dp(11), dp(11), dp(11));
        lockIndicator.setOnClickListener(v -> disableLock());

        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(
                dp(48), dp(48), Gravity.TOP | Gravity.LEFT);
        p.setMargins(dp(14), dp(14), 0, 0);

        lockLayer.addView(lockIndicator, p);
        root.addView(lockLayer, new FrameLayout.LayoutParams(-1, -1));
    }

    private void showEpisodesSheet() {
        if (seasonMap.isEmpty()) return;

        topBar.setVisibility(View.GONE);
        centerControls.setVisibility(View.GONE);
        bottomPanel.setVisibility(View.GONE);

        episodeSheet.setVisibility(View.VISIBLE);
        handler.removeCallbacks(hideRunnable);

        int firstSeason = seasonMap.firstKey();
        buildSeasonTabs(firstSeason);
        showSeason(firstSeason);
    }

    private void buildSeasonTabs(int selectedSeason) {
        seasonTabs.removeAllViews();

        for (Integer season : seasonMap.keySet()) {
            TextView tab = text("الموسم " + season, 12, Color.WHITE, true);
            tab.setGravity(Gravity.CENTER);
            tab.setPadding(dp(16), 0, dp(16), 0);
            tab.setBackground(round(
                    season == selectedSeason ? RED : 0xFF252B38, dp(18)));

            tab.setOnClickListener(v -> {
                buildSeasonTabs(season);
                showSeason(season);
            });

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, dp(36));
            lp.setMargins(dp(4), 0, dp(4), 0);
            seasonTabs.addView(tab, lp);
        }
    }

    private void showSeason(int season) {
        episodeCards.removeAllViews();

        List<JSONObject> list = seasonMap.get(season);
        if (list == null) return;

        sheetTitle.setText("الحلقات  •  الموسم " + season);

        for (JSONObject item : list) {
            String url = item.optString("url", "");
            String title = item.optString("title", "الحلقة " + item.optInt("episode"));
            String imageUrl = item.optString("poster", "");

            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(dp(4), dp(4), dp(4), dp(4));
            card.setBackground(round(0xFF191E29, dp(12)));

            ImageView image = new ImageView(this);
            image.setScaleType(ImageView.ScaleType.CENTER_CROP);
            image.setBackground(round(0xFF252B38, dp(9)));

            card.addView(image, new LinearLayout.LayoutParams(dp(164), dp(96)));

            if (!imageUrl.isEmpty()) {
                PosterCache.load(this, imageUrl, image);
            }

            TextView label = text(title, 12, Color.WHITE, true);
            label.setMaxLines(2);
            label.setGravity(Gravity.RIGHT | Gravity.CENTER_VERTICAL);
            card.addView(label, new LinearLayout.LayoutParams(dp(164), dp(42)));

            boolean available = item.optBoolean("available", !url.isEmpty() && !url.equals("#"));
            if (available && !url.isEmpty()) {
                card.setOnClickListener(v -> {
                    closeEpisodeSheet();
                    currentTitle = title;
                    titleView.setText(title);
                    savePosition();
                    player.setMediaItem(MediaItem.fromUri(url));
                    resume(url);
                    player.prepare();
                    player.play();
                    showControls(true);
                });
            } else {
                card.setAlpha(0.55f);
                TextView unavailable = text("غير متوفرة", 10, 0xFFFF7777, true);
                unavailable.setGravity(Gravity.CENTER);
                card.addView(unavailable);
            }

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            lp.setMargins(dp(5), 0, dp(5), 0);
            episodeCards.addView(card, lp);
        }
    }

    private void closeEpisodeSheet() {
        episodeSheet.setVisibility(View.GONE);
        showControls(true);
    }

    private void showQualitySheet() {
        if (player == null) return;

        List<Tracks.Group> groups = new ArrayList<>();
        List<Integer> indices = new ArrayList<>();
        List<String> labels = new ArrayList<>();

        labels.add("تلقائي  •  Auto");
        groups.add(null);
        indices.add(-1);

        for (Tracks.Group group : player.getCurrentTracks().getGroups()) {
            if (group.getType() != C.TRACK_TYPE_VIDEO) continue;

            for (int i = 0; i < group.length; i++) {
                if (!group.isTrackSupported(i)) continue;
                Format f = group.getTrackFormat(i);
                if (f.height <= 0) continue;

                String label = qualityName(f.height);
                if (!labels.contains(label)) {
                    labels.add(label);
                    groups.add(group);
                    indices.add(i);
                }
            }
        }

        if (labels.size() == 1) {
            showMessageSheet("الجودة", "المصدر الحالي لا يوفر خيارات جودة منفصلة.");
            return;
        }

        String[] options = labels.toArray(new String[0]);
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("اختيار الجودة")
                .setItems(options, (dialog, which) -> {
                    if (which == 0) {
                        player.setTrackSelectionParameters(
                                player.getTrackSelectionParameters().buildUpon()
                                        .clearOverridesOfType(C.TRACK_TYPE_VIDEO)
                                        .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, false)
                                        .build());
                    } else {
                        player.setTrackSelectionParameters(
                                player.getTrackSelectionParameters().buildUpon()
                                        .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, false)
                                        .setOverrideForType(new TrackSelectionOverride(
                                                groups.get(which).getMediaTrackGroup(),
                                                indices.get(which)))
                                        .build());
                    }
                    resetHideTimer();
                })
                .show();
    }

    private void showVolumeSheet() {
        if (audioManager == null) return;

        int max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
        SeekBar bar = new SeekBar(this);
        bar.setMax(max);
        bar.setProgress(audioManager.getStreamVolume(AudioManager.STREAM_MUSIC));
        bar.setProgressTintList(ColorStateList.valueOf(RED));
        bar.setThumbTintList(ColorStateList.valueOf(Color.WHITE));
        bar.setPadding(dp(18), dp(12), dp(18), dp(12));

        TextView title = text("مستوى الصوت", 16, Color.WHITE, true);
        title.setGravity(Gravity.CENTER);

        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(20), dp(12), dp(20), dp(12));
        panel.setBackground(round(0xFF171C27, dp(18)));
        panel.addView(title, new LinearLayout.LayoutParams(-1, dp(38)));
        panel.addView(bar, new LinearLayout.LayoutParams(-1, dp(55)));

        AlertDialog dialog = new AlertDialog.Builder(this).create();
        dialog.setView(panel);
        dialog.show();

        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
            dialog.getWindow().setLayout(dp(340), -2);
        }

        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar s, int value, boolean user) {
                if (user) {
                    audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, value, 0);
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar s) {}

            @Override
            public void onStopTrackingTouch(SeekBar s) {}
        });

        resetHideTimer();
    }

    private void showMessageSheet(String titleText, String message) {
        new AlertDialog.Builder(this)
                .setTitle(titleText)
                .setMessage(message)
                .setPositiveButton("حسناً", (d, w) -> resetHideTimer())
                .show();
    }

    private String qualityName(int height) {
        if (height <= 360) return "360p";
        if (height <= 480) return "480p";
        if (height <= 720) return "720p";
        if (height <= 1080) return "1080p";
        return height + "p";
    }

    private void seek(long delta) {
        if (player == null) return;
        long duration = player.getDuration();
        long target = Math.max(0, player.getCurrentPosition() + delta);
        if (duration > 0) target = Math.min(duration, target);
        player.seekTo(target);
    }

    private void enableLock() {
        locked = true;
        episodeSheet.setVisibility(View.GONE);
        showControls(false);
        handler.removeCallbacks(fadeLockIndicator);
        lockLayer.setVisibility(View.VISIBLE);
        lockIndicator.setAlpha(1f);
        handler.postDelayed(fadeLockIndicator, 5000);
    }

    private void disableLock() {
        locked = false;
        handler.removeCallbacks(fadeLockIndicator);
        lockLayer.setVisibility(View.GONE);
        lockIndicator.setAlpha(1f);
        showControls(true);
    }

    private void showControls(boolean show) {
        if (episodeSheet != null && episodeSheet.getVisibility() == View.VISIBLE) {
            episodeSheet.setVisibility(View.GONE);
        }

        topBar.setVisibility(show ? View.VISIBLE : View.GONE);
        centerControls.setVisibility(show ? View.VISIBLE : View.GONE);
        bottomPanel.setVisibility(show ? View.VISIBLE : View.GONE);

        topBar.animate().alpha(show ? 1f : 0f).setDuration(180).start();
        centerControls.animate().alpha(show ? 1f : 0f).setDuration(180).start();
        bottomPanel.animate().alpha(show ? 1f : 0f).setDuration(180).start();

        if (show) resetHideTimer();
        else handler.removeCallbacks(hideRunnable);
    }

    private void resetHideTimer() {
        handler.removeCallbacks(hideRunnable);
        if (!locked) handler.postDelayed(hideRunnable, 4500);
    }

    private void addAction(LinearLayout parent, LinearLayout action) {
        parent.addView(action, new LinearLayout.LayoutParams(0, dp(58), 1));
    }

    private LinearLayout bottomButton(int iconType, String label) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setPadding(dp(3), dp(3), dp(3), dp(3));

        IconView icon = new IconView(this, iconType, 0xFFFF4050);
        TextView caption = text(label, 10, Color.WHITE, false);
        caption.setGravity(Gravity.CENTER);

        box.addView(icon, new LinearLayout.LayoutParams(-1, dp(34)));
        box.addView(caption, new LinearLayout.LayoutParams(-1, dp(20)));
        box.setClickable(true);
        box.setFocusable(true);
        return box;
    }

    private FrameLayout iconBox(int iconType, int color) {
        FrameLayout box = new FrameLayout(this);
        IconView icon = new IconView(this, iconType, color);
        box.addView(icon, new FrameLayout.LayoutParams(-1, -1));
        return box;
    }

    private TextView text(String value, int size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(value);
        t.setTextSize(size);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        t.setGravity(Gravity.CENTER_VERTICAL);
        return t;
    }

    private GradientDrawable round(int color, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(radius);
        return d;
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    private String formatTime(long ms) {
        if (ms < 0 || ms == Long.MIN_VALUE) return "00:00";
        long sec = ms / 1000;

        if (sec >= 3600) {
            return String.format(Locale.US, "%d:%02d:%02d",
                    sec / 3600, (sec % 3600) / 60, sec % 60);
        }
        return String.format(Locale.US, "%02d:%02d", sec / 60, sec % 60);
    }

    private void setImmersive() {
        getWindow().getDecorView().setSystemUiVisibility(
                5894 | 1024 | 512 | 4096);
    }

    private boolean isInside(View view, float x, float y) {
        if (view == null || view.getVisibility() != View.VISIBLE) return false;

        int[] loc = new int[2];
        int[] rootLoc = new int[2];
        view.getLocationOnScreen(loc);
        root.getLocationOnScreen(rootLoc);

        float left = loc[0] - rootLoc[0];
        float top = loc[1] - rootLoc[1];

        return x >= left && x <= left + view.getWidth()
                && y >= top && y <= top + view.getHeight();
    }

    private boolean isInsideControls(float x, float y) {
        return isInside(topBar, x, y)
                || isInside(centerControls, x, y)
                || isInside(bottomPanel, x, y)
                || isInside(lockIndicator, x, y);
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent event) {
        int action = event.getActionMasked();

        if (action == MotionEvent.ACTION_DOWN) {
            touchDownX = event.getX();
            touchDownY = event.getY();
            touchDownTime = System.currentTimeMillis();

            outsideSheetGesture =
                    episodeSheet != null
                    && episodeSheet.getVisibility() == View.VISIBLE
                    && !isInside(episodeSheet, event.getX(), event.getY());

            if (outsideSheetGesture) return true;
        }

        if (action == MotionEvent.ACTION_UP) {
            float dx = Math.abs(event.getX() - touchDownX);
            float dy = Math.abs(event.getY() - touchDownY);
            boolean tap = dx < dp(18) && dy < dp(18)
                    && System.currentTimeMillis() - touchDownTime < 500;

            if (outsideSheetGesture) {
                outsideSheetGesture = false;
                closeEpisodeSheet();
                return true;
            }

            if (tap && !locked
                    && episodeSheet.getVisibility() != View.VISIBLE
                    && !isInsideControls(event.getX(), event.getY())) {
                showControls(topBar.getVisibility() != View.VISIBLE);
                return true;
            }
        }

        if (action == MotionEvent.ACTION_CANCEL) outsideSheetGesture = false;

        return super.dispatchTouchEvent(event);
    }

    private void resume(String url) {
        long position = getSharedPreferences("resume", MODE_PRIVATE).getLong(url, 0);
        if (position > 0) player.seekTo(position);
    }

    private void savePosition() {
        if (player == null || player.getCurrentMediaItem() == null
                || player.getCurrentMediaItem().localConfiguration == null) return;
        String url = player.getCurrentMediaItem().localConfiguration.uri.toString();
        long position = player.getCurrentPosition();
        long duration = player.getDuration();
        if (duration <= 0) return;
        boolean finished = position > duration * 95 / 100;
        getSharedPreferences("resume", MODE_PRIVATE).edit()
                .putLong(url, finished ? 0 : position)
                .putInt(url + "#percent", finished ? 100 : (int) (position * 100 / duration))
                .apply();
    }

    @Override
    public void onBackPressed() {
        if (episodeSheet != null && episodeSheet.getVisibility() == View.VISIBLE) {
            closeEpisodeSheet();
            return;
        }
        if (locked) {
            disableLock();
            return;
        }
        finish();
    }

    @Override
    protected void onStop() {
        savePosition();
        super.onStop();
        if (player != null) player.pause();
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        if (playerView != null) playerView.setPlayer(null);
        if (player != null) {
            player.release();
            player = null;
        }
        super.onDestroy();
    }

    private class IconView extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private int iconType;
        private final int iconColor;

        IconView(Context context, int type, int color) {
            super(context);
            iconType = type;
            iconColor = color;
            setLayerType(View.LAYER_TYPE_SOFTWARE, null);
        }

        void setIcon(int type) {
            iconType = type;
            invalidate();
        }

        private void line(Canvas c, float x1, float y1, float x2, float y2) {
            c.drawLine(x1, y1, x2, y2, paint);
        }

        private void arc(Canvas c, float l, float t, float r, float b,
                         float start, float sweep) {
            c.drawArc(new RectF(l, t, r, b), start, sweep, false, paint);
        }

        private void path(Canvas c, float... p) {
            Path path = new Path();
            path.moveTo(p[0], p[1]);
            for (int i = 2; i < p.length; i += 2) {
                path.lineTo(p[i], p[i + 1]);
            }
            c.drawPath(path, paint);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);

            float side = Math.min(getWidth(), getHeight());
            if (side <= 0) return;

            canvas.save();
            canvas.translate((getWidth() - side) / 2f, (getHeight() - side) / 2f);
            canvas.scale(side / 48f, side / 48f);

            paint.setColor(iconColor);
            paint.setStrokeWidth(2.6f);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);
            paint.setStyle(Paint.Style.STROKE);

            switch (iconType) {
                case I_PLAY:
                    paint.setStyle(Paint.Style.FILL);
                    path(canvas, 17, 10, 17, 38, 37, 24, 17, 10);
                    break;

                case I_PAUSE:
                    paint.setStyle(Paint.Style.FILL);
                    canvas.drawRoundRect(13, 11, 20, 37, 2, 2, paint);
                    canvas.drawRoundRect(28, 11, 35, 37, 2, 2, paint);
                    break;

                case I_BACK:
                    arc(canvas, 9, 8, 39, 39, 205, 275);
                    path(canvas, 8, 10, 8, 20, 18, 19);
                    break;

                case I_FORWARD:
                    arc(canvas, 9, 8, 39, 39, -25, 275);
                    path(canvas, 40, 10, 40, 20, 30, 19);
                    break;

                case I_LOCK:
                    canvas.drawRoundRect(11, 21, 37, 40, 4, 4, paint);
                    arc(canvas, 15, 7, 33, 30, 180, 180);
                    line(canvas, 24, 27, 24, 33);
                    break;

                case I_UNLOCK:
                    canvas.drawRoundRect(11, 21, 37, 40, 4, 4, paint);
                    arc(canvas, 15, 7, 33, 30, 180, 125);
                    line(canvas, 24, 27, 24, 33);
                    break;

                case I_VOLUME:
                    path(canvas, 8, 19, 16, 19, 26, 11, 26, 37,
                            16, 29, 8, 29, 8, 19);
                    arc(canvas, 19, 13, 37, 35, -65, 130);
                    arc(canvas, 19, 7, 43, 41, -65, 130);
                    break;

                case I_SETTINGS:
                    canvas.drawCircle(24, 24, 7, paint);
                    canvas.drawCircle(24, 24, 2, paint);
                    for (int i = 0; i < 8; i++) {
                        canvas.save();
                        canvas.rotate(i * 45, 24, 24);
                        line(canvas, 24, 4, 24, 10);
                        line(canvas, 24, 38, 24, 44);
                        canvas.restore();
                    }
                    break;

                case I_EPISODES:
                    canvas.drawRoundRect(8, 8, 40, 40, 5, 5, paint);
                    line(canvas, 16, 17, 33, 17);
                    line(canvas, 16, 24, 33, 24);
                    line(canvas, 16, 31, 29, 31);
                    break;

                case I_FULLSCREEN:
                    line(canvas, 8, 18, 8, 8);
                    line(canvas, 8, 8, 18, 8);
                    line(canvas, 30, 8, 40, 8);
                    line(canvas, 40, 8, 40, 18);
                    line(canvas, 8, 30, 8, 40);
                    line(canvas, 8, 40, 18, 40);
                    line(canvas, 30, 40, 40, 40);
                    line(canvas, 40, 30, 40, 40);
                    break;

                case I_CLOSE:
                    line(canvas, 15, 15, 33, 33);
                    line(canvas, 33, 15, 15, 33);
                    break;
            }

            canvas.restore();
        }
    }
}

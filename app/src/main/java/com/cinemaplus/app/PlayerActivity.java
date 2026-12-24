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

    private FrameLayout root, lockLayer, episodeSheet;
    private LinearLayout topBar, bottomPanel, centerControls;

    private TextView titleView, timeView;
    private IconView playIcon, lockIndicator;
    private SeekBar progressBar;

    private final Handler handler = new Handler(Looper.getMainLooper());

    private boolean locked = false;
    private boolean userSeeking = false;

    private float touchDownX;
    private float touchDownY;
    private long touchDownTime;

    private JSONArray episodes = new JSONArray();
    private String currentTitle = "Cinema Plus";
    private AudioManager audioManager;

    private final Runnable hideRunnable = this::hideControls;

    private final Runnable fadeLockIndicator = () -> {
        if (locked && lockIndicator != null) {
            lockIndicator.animate().alpha(0.20f).setDuration(500).start();
        }
    };

    private void hideControls() {
        if (!locked && episodeSheet != null
                && episodeSheet.getVisibility() != View.VISIBLE) {
            showControls(false);
        }
    }

    private final Runnable progressRunnable = new Runnable() {
        @Override
        public void run() {
            if (player != null && progressBar != null) {
                long duration = player.getDuration();
                long position = player.getCurrentPosition();

                if (duration > 0) {
                    int max = (int) Math.min(Integer.MAX_VALUE, duration);
                    progressBar.setMax(max);

                    if (!userSeeking) {
                        progressBar.setProgress(
                                (int) Math.min(Integer.MAX_VALUE, position)
                        );
                    }
                }

                timeView.setText(
                        formatTime(position) + " / " + formatTime(duration)
                );
            }

            handler.postDelayed(this, 500);
        }
    };

    @Override
    public void onCreate(Bundle state) {
        super.onCreate(state);

        getWindow().addFlags(
                WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
        );

        getWindow().setStatusBarColor(Color.BLACK);
        getWindow().setNavigationBarColor(Color.BLACK);

        setImmersive();

        setRequestedOrientation(
                ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        );

        String mediaUrl = getIntent().getStringExtra("url");
        currentTitle = getIntent().getStringExtra("title");

        if (currentTitle == null || currentTitle.trim().isEmpty()) {
            currentTitle = "Cinema Plus";
        }

        try {
            String json = getIntent().getStringExtra("playlist");
            episodes = new JSONArray(json == null ? "[]" : json);
        } catch (Exception ignored) {
            episodes = new JSONArray();
        }

        if (mediaUrl == null || mediaUrl.trim().isEmpty()) {
            finish();
            return;
        }

        audioManager = (AudioManager)
                getSystemService(Context.AUDIO_SERVICE);

        buildInterface();

        player = new ExoPlayer.Builder(this).build();
        playerView.setPlayer(player);

        player.setMediaItem(MediaItem.fromUri(mediaUrl));
        player.prepare();
        player.play();

        player.addListener(new Player.Listener() {
            @Override
            public void onIsPlayingChanged(boolean isPlaying) {
                playIcon.setIcon(isPlaying ? I_PAUSE : I_PLAY);
            }

            @Override
            public void onPlaybackStateChanged(int state) {
                if (state == Player.STATE_ENDED) {
                    showControls(true);
                }
            }
        });

        handler.post(progressRunnable);
        showControls(true);

        root.postDelayed(() ->
                root.animate().alpha(1f).setDuration(220).start(), 30);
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

        root.addView(playerView,
                new FrameLayout.LayoutParams(-1, -1));

        topBar = new LinearLayout(this);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setPadding(dp(20), dp(6), dp(20), dp(6));
        topBar.setBackground(new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xDD080A10, 0x00080A10}
        ));

        titleView = text(currentTitle, 16, Color.WHITE, true);

        topBar.addView(titleView,
                new LinearLayout.LayoutParams(0, dp(46), 1));

        FrameLayout closeBox = iconBox(I_CLOSE, Color.WHITE, 42);
        closeBox.setOnClickListener(v -> finish());

        topBar.addView(closeBox,
                new LinearLayout.LayoutParams(dp(48), dp(44)));

        root.addView(topBar,
                new FrameLayout.LayoutParams(-1, dp(58), Gravity.TOP));

        centerControls = new LinearLayout(this);
        centerControls.setGravity(Gravity.CENTER);
        centerControls.setOrientation(LinearLayout.HORIZONTAL);

        FrameLayout rewind = seekButton(false);
        rewind.setOnClickListener(v -> {
            seek(-10000);
            resetHideTimer();
        });

        FrameLayout playBox = new FrameLayout(this);
        playBox.setBackground(round(RED, dp(50)));
        playBox.setElevation(dp(8));

        playIcon = new IconView(this, I_PLAY, Color.WHITE);
        playBox.addView(playIcon,
                new FrameLayout.LayoutParams(-1, -1));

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

        centerControls.addView(rewind,
                new LinearLayout.LayoutParams(dp(78), dp(76)));

        LinearLayout.LayoutParams playParams =
                new LinearLayout.LayoutParams(dp(78), dp(78));
        playParams.setMargins(dp(22), 0, dp(22), 0);
        centerControls.addView(playBox, playParams);

        centerControls.addView(forward,
                new LinearLayout.LayoutParams(dp(78), dp(76)));

        root.addView(centerControls,
                new FrameLayout.LayoutParams(-2, dp(100), Gravity.CENTER));

        bottomPanel = new LinearLayout(this);
        bottomPanel.setOrientation(LinearLayout.VERTICAL);
        bottomPanel.setPadding(dp(18), dp(8), dp(18), dp(12));
        bottomPanel.setBackground(new GradientDrawable(
                GradientDrawable.Orientation.BOTTOM_TOP,
                new int[]{0xEE080A10, 0x00080A10}
        ));

        LinearLayout seekRow = new LinearLayout(this);
        seekRow.setGravity(Gravity.CENTER_VERTICAL);

        timeView = text("00:00 / 00:00", 11, Color.WHITE, false);
        seekRow.addView(timeView,
                new LinearLayout.LayoutParams(dp(105), dp(34)));

        progressBar = new SeekBar(this);
        progressBar.setMax(1000);
        progressBar.setProgressTintList(ColorStateList.valueOf(RED));
        progressBar.setProgressBackgroundTintList(
                ColorStateList.valueOf(0x66FFFFFF));
        progressBar.setThumbTintList(ColorStateList.valueOf(0xFFFF3344));

        seekRow.addView(progressBar,
                new LinearLayout.LayoutParams(0, dp(34), 1));

        bottomPanel.addView(seekRow);

        progressBar.setOnSeekBarChangeListener(
                new SeekBar.OnSeekBarChangeListener() {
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
                    public void onProgressChanged(
                            SeekBar s, int p, boolean fromUser) {
                        if (fromUser && player != null) {
                            timeView.setText(
                                    formatTime(p) + " / " +
                                    formatTime(player.getDuration())
                            );
                        }
                    }
                });

        LinearLayout actions = new LinearLayout(this);
        actions.setGravity(Gravity.CENTER);
        actions.setOrientation(LinearLayout.HORIZONTAL);

        LinearLayout lock = bottomButton(I_LOCK, "قفل");
        lock.setOnClickListener(v -> enableLock());
        addAction(actions, lock);

        LinearLayout volume = bottomButton(I_VOLUME, "الصوت");
        volume.setOnClickListener(v -> {
            showVolumeDialog();
            resetHideTimer();
        });
        addAction(actions, volume);

        LinearLayout quality = bottomButton(I_SETTINGS, "الجودة");
        quality.setOnClickListener(v -> {
            showQualityDialog();
            resetHideTimer();
        });
        addAction(actions, quality);

        LinearLayout episodesButton = bottomButton(I_EPISODES, "الحلقات");
        episodesButton.setOnClickListener(v -> showEpisodesSheet());
        if (episodes.length() == 0) {
            episodesButton.setVisibility(View.GONE);
        }
        addAction(actions, episodesButton);

        LinearLayout fullscreen = bottomButton(I_FULLSCREEN, "ملء الشاشة");
        fullscreen.setOnClickListener(v -> {
            setImmersive();
            resetHideTimer();
        });
        addAction(actions, fullscreen);

        bottomPanel.addView(actions);

        root.addView(bottomPanel,
                new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));

        buildEpisodeSheet();
        buildLockLayer();

        setContentView(root);
    }

    private FrameLayout seekButton(boolean forward) {
        FrameLayout box = new FrameLayout(this);

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setGravity(Gravity.CENTER);

        IconView arrow = new IconView(
                this, forward ? I_FORWARD : I_BACK, Color.WHITE);

        content.addView(arrow,
                new LinearLayout.LayoutParams(dp(42), dp(40)));

        TextView seconds = text("10", 11, Color.WHITE, true);
        seconds.setGravity(Gravity.CENTER);

        content.addView(seconds,
                new LinearLayout.LayoutParams(-1, dp(18)));

        box.addView(content,
                new FrameLayout.LayoutParams(-1, -1));

        return box;
    }

    private void buildEpisodeSheet() {
        episodeSheet = new FrameLayout(this);
        episodeSheet.setVisibility(View.GONE);
        episodeSheet.setBackground(round(0xF0151924, dp(20)));
        episodeSheet.setElevation(dp(18)));

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(16), dp(10), dp(16), dp(12));

        TextView heading = text("الحلقات", 17, Color.WHITE, true);
        content.addView(heading,
                new LinearLayout.LayoutParams(-1, dp(34)));

        HorizontalScrollView scroll = new HorizontalScrollView(this);
        scroll.setHorizontalScrollBarEnabled(false);

        LinearLayout cards = new LinearLayout(this);
        cards.setOrientation(LinearLayout.HORIZONTAL);
        cards.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        scroll.addView(cards);

        content.addView(scroll,
                new LinearLayout.LayoutParams(-1, 0, 1));

        episodeSheet.addView(content,
                new FrameLayout.LayoutParams(-1, -1));

        FrameLayout.LayoutParams params =
                new FrameLayout.LayoutParams(
                        -1, dp(220), Gravity.BOTTOM
                );
        params.setMargins(dp(8), 0, dp(8), dp(8));
        root.addView(episodeSheet, params);

        populateEpisodeCards(cards);
    }

    private void buildLockLayer() {
        lockLayer = new FrameLayout(this);
        lockLayer.setVisibility(View.GONE);
        lockLayer.setClickable(false);

        lockIndicator = new IconView(this, I_LOCK, Color.WHITE);
        lockIndicator.setBackground(round(0xCC151923, dp(24)));
        lockIndicator.setPadding(dp(11), dp(11), dp(11), dp(11));
        lockIndicator.setOnClickListener(v -> disableLock());

        FrameLayout.LayoutParams params =
                new FrameLayout.LayoutParams(
                        dp(46), dp(46),
                        Gravity.TOP | Gravity.LEFT
                );
        params.setMargins(dp(14), dp(14), 0, 0);

        lockLayer.addView(lockIndicator, params);

        root.addView(lockLayer,
                new FrameLayout.LayoutParams(-1, -1));
    }

    private void populateEpisodeCards(LinearLayout cards) {
        for (int i = 0; i < episodes.length(); i++) {
            JSONObject item = episodes.optJSONObject(i);
            if (item == null) continue;

            String url = item.optString("url", "");
            if (url.isEmpty()) continue;

            String title = item.optString(
                    "title", "الحلقة " + (i + 1));

            String imageUrl = item.optString(
                    "poster", item.optString("image", ""));

            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(dp(4), dp(3), dp(4), dp(3));
            card.setBackground(round(0xFF171B25, dp(10)));

            ImageView image = new ImageView(this);
            image.setScaleType(ImageView.ScaleType.CENTER_CROP);
            image.setBackground(round(0xFF252B38, dp(8)));

            card.addView(image,
                    new LinearLayout.LayoutParams(dp(156), dp(88)));

            PosterCache.load(this, imageUrl, image);

            TextView label = text(title, 12, Color.WHITE, true);
            label.setMaxLines(2);
            label.setGravity(Gravity.RIGHT | Gravity.CENTER_VERTICAL);

            card.addView(label,
                    new LinearLayout.LayoutParams(dp(156), dp(42)));

            card.setOnClickListener(v -> {
                episodeSheet.setVisibility(View.GONE);
                currentTitle = title;
                titleView.setText(title);

                player.setMediaItem(MediaItem.fromUri(url));
                player.prepare();
                player.play();

                showControls(true);
            });

            LinearLayout.LayoutParams lp =
                    new LinearLayout.LayoutParams(dp(164), -2);
            lp.setMargins(dp(5), 0, dp(5), 0);
            cards.addView(card, lp);
        }
    }

    private void showEpisodesSheet() {
        if (episodes.length() == 0) return;

        episodeSheet.setVisibility(View.VISIBLE);
        topBar.setVisibility(View.GONE);
        centerControls.setVisibility(View.GONE);
        bottomPanel.setVisibility(View.GONE);

        handler.removeCallbacks(hideRunnable);
    }

    private void showQualityDialog() {
        if (player == null) return;

        List<Tracks.Group> groups = new ArrayList<>();
        List<Integer> indices = new ArrayList<>();
        List<String> labels = new ArrayList<>();

        labels.add("تلقائي Auto");
        groups.add(null);
        indices.add(-1);

        for (Tracks.Group group :
                player.getCurrentTracks().getGroups()) {
            if (group.getType() != C.TRACK_TYPE_VIDEO) continue;

            for (int i = 0; i < group.length; i++) {
                if (!group.isTrackSupported(i)) continue;

                Format format = group.getTrackFormat(i);
                if (format.height <= 0) continue;

                String label = qualityName(format.height);
                if (!labels.contains(label)) {
                    labels.add(label);
                    groups.add(group);
                    indices.add(i);
                }
            }
        }

        if (labels.size() == 1) {
            new AlertDialog.Builder(this)
                    .setTitle("جودة الفيديو")
                    .setMessage("المصدر الحالي لا يوفر مسارات جودة منفصلة للاختيار اليدوي.")
                    .setPositiveButton("حسناً", null)
                    .show();
            return;
        }

        new AlertDialog.Builder(this)
                .setTitle("اختيار الجودة")
                .setItems(labels.toArray(new String[0]),
                        (dialog, which) -> {
                            if (which == 0) {
                                player.setTrackSelectionParameters(
                                        player.getTrackSelectionParameters()
                                                .buildUpon()
                                                .clearOverridesOfType(C.TRACK_TYPE_VIDEO)
                                                .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, false)
                                                .build()
                                );
                            } else {
                                player.setTrackSelectionParameters(
                                        player.getTrackSelectionParameters()
                                                .buildUpon()
                                                .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, false)
                                                .setOverrideForType(
                                                        new TrackSelectionOverride(
                                                                groups.get(which).getMediaTrackGroup(),
                                                                indices.get(which)
                                                        )
                                                )
                                                .build()
                                );
                            }
                            resetHideTimer();
                        })
                .show();
    }

    private String qualityName(int height) {
        if (height <= 360) return "360p";
        if (height <= 480) return "480p";
        if (height <= 720) return "720p";
        if (height <= 1080) return "1080p";
        return height + "p";
    }

    private void showVolumeDialog() {
        if (audioManager == null) return;

        int max = audioManager.getStreamMaxVolume(
                AudioManager.STREAM_MUSIC);

        SeekBar bar = new SeekBar(this);
        bar.setMax(max);
        bar.setProgress(audioManager.getStreamVolume(
                AudioManager.STREAM_MUSIC));
        bar.setProgressTintList(ColorStateList.valueOf(RED));
        bar.setThumbTintList(ColorStateList.valueOf(RED));
        bar.setPadding(dp(18), dp(16), dp(18), dp(16));

        new AlertDialog.Builder(this)
                .setTitle("مستوى الصوت")
                .setView(bar)
                .setPositiveButton("تم", null)
                .show();

        bar.setOnSeekBarChangeListener(
                new SeekBar.OnSeekBarChangeListener() {
                    @Override
                    public void onProgressChanged(
                            SeekBar s, int progress, boolean user) {
                        if (user) {
                            audioManager.setStreamVolume(
                                    AudioManager.STREAM_MUSIC,
                                    progress, 0);
                        }
                    }

                    @Override public void onStartTrackingTouch(SeekBar s) {}
                    @Override public void onStopTrackingTouch(SeekBar s) {}
                });
    }

    private void seek(long delta) {
        if (player == null) return;

        long duration = player.getDuration();
        long target = Math.max(
                0, player.getCurrentPosition() + delta);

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
        if (episodeSheet != null &&
                episodeSheet.getVisibility() == View.VISIBLE) {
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
        parent.addView(action,
                new LinearLayout.LayoutParams(0, dp(54), 1));
    }

    private LinearLayout bottomButton(int iconType, String label) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setBackgroundColor(Color.TRANSPARENT);

        IconView icon = new IconView(this, iconType, 0xFFFF3344);

        TextView caption = text(label, 10, Color.WHITE, false);
        caption.setGravity(Gravity.CENTER);

        box.addView(icon,
                new LinearLayout.LayoutParams(-1, dp(32)));
        box.addView(caption,
                new LinearLayout.LayoutParams(-1, dp(20)));

        box.setClickable(true);
        box.setFocusable(true);
        return box;
    }

    private FrameLayout iconBox(int iconType, int color, int size) {
        FrameLayout box = new FrameLayout(this);
        IconView icon = new IconView(this, iconType, color);

        box.addView(icon,
                new FrameLayout.LayoutParams(-1, -1));

        return box;
    }

    private TextView text(
            String value, int size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(value);
        t.setTextSize(size);
        t.setTextColor(color);

        if (bold) {
            t.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        }

        t.setGravity(Gravity.CENTER_VERTICAL);
        return t;
    }

    private TextView button(String value, int size) {
        TextView t = text(value, size, Color.WHITE, true);
        t.setGravity(Gravity.CENTER);
        t.setBackground(round(0x88303949, dp(14)));
        t.setClickable(true);
        t.setFocusable(true);
        return t;
    }

    private GradientDrawable round(int color, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(radius);
        return d;
    }

    private int dp(int value) {
        return (int) (value *
                getResources().getDisplayMetrics().density + 0.5f);
    }

    private String formatTime(long ms) {
        if (ms < 0 || ms == Long.MIN_VALUE) return "00:00";

        long sec = ms / 1000;

        if (sec >= 3600) {
            return String.format(Locale.US, "%d:%02d:%02d",
                    sec / 3600, (sec % 3600) / 60, sec % 60);
        }

        return String.format(Locale.US, "%02d:%02d",
                sec / 60, sec % 60);
    }

    private void setImmersive() {
        getWindow().getDecorView().setSystemUiVisibility(
                5894 | 1024 | 512 | 4096);
    }

    private boolean isInsideView(View view, float x, float y) {
        if (view == null || view.getVisibility() != View.VISIBLE) {
            return false;
        }

        int[] location = new int[2];
        int[] rootLocation = new int[2];

        view.getLocationOnScreen(location);
        root.getLocationOnScreen(rootLocation);

        float left = location[0] - rootLocation[0];
        float top = location[1] - rootLocation[1];

        return x >= left && x <= left + view.getWidth()
                && y >= top && y <= top + view.getHeight();
    }

    private boolean isInsideEpisodeSheet(float x, float y) {
        return isInsideView(episodeSheet, x, y);
    }

    private boolean isInsideControls(float x, float y) {
        return isInsideView(topBar, x, y)
                || isInsideView(centerControls, x, y)
                || isInsideView(bottomPanel, x, y)
                || isInsideView(lockIndicator, x, y);
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent event) {

        if (event.getAction() == MotionEvent.ACTION_DOWN) {
            touchDownX = event.getX();
            touchDownY = event.getY();
            touchDownTime = System.currentTimeMillis();
        }

        if (event.getAction() == MotionEvent.ACTION_UP) {
            float dx = Math.abs(event.getX() - touchDownX);
            float dy = Math.abs(event.getY() - touchDownY);

            long duration =
                    System.currentTimeMillis() - touchDownTime;

            boolean isTap =
                    dx < dp(18) &&
                    dy < dp(18) &&
                    duration < 500;

            if (isTap && episodeSheet != null
                    && episodeSheet.getVisibility() == View.VISIBLE
                    && !isInsideEpisodeSheet(event.getX(), event.getY())) {

                episodeSheet.setVisibility(View.GONE);
                showControls(true);

                return true;
            }

            if (isTap &&
                    !locked &&
                    episodeSheet.getVisibility() != View.VISIBLE &&
                    !isInsideControls(event.getX(), event.getY())) {

                showControls(!controlsVisible());
            }
        }

        return super.dispatchTouchEvent(event);
    }

    private boolean controlsVisible() {
        return topBar != null &&
                topBar.getVisibility() == View.VISIBLE;
    }

    @Override
    public void onBackPressed() {
        if (episodeSheet != null &&
                episodeSheet.getVisibility() == View.VISIBLE) {
            episodeSheet.setVisibility(View.GONE);
            showControls(true);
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
        super.onStop();
        if (player != null) player.pause();
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        handler.removeCallbacks(fadeLockIndicator);

        if (playerView != null) playerView.setPlayer(null);

        if (player != null) {
            player.release();
            player = null;
        }

        super.onDestroy();
    }

    // رسم الأيقونات مباشرة داخل التطبيق بدون صور أو إيموجي.
    private class IconView extends View {

        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private int iconType;
        private int iconColor;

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

        private void circle(Canvas c, float x, float y, float r) {
            c.drawCircle(x, y, r, paint);
        }

        private void arc(Canvas c, float l, float t, float r, float b,
                         float start, float sweep) {
            c.drawArc(new RectF(l, t, r, b), start, sweep, false, paint);
        }

        private void path(Canvas c, float... points) {
            Path p = new Path();
            p.moveTo(points[0], points[1]);
            for (int i = 2; i < points.length; i += 2) {
                p.lineTo(points[i], points[i + 1]);
            }
            c.drawPath(p, paint);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);

            float side = Math.min(getWidth(), getHeight());
            if (side <= 0) return;

            canvas.save();
            canvas.translate(
                    (getWidth() - side) / 2f,
                    (getHeight() - side) / 2f
            );
            canvas.scale(side / 48f, side / 48f);

            paint.setColor(iconColor);
            paint.setStrokeWidth(2.7f);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);
            paint.setStyle(Paint.Style.STROKE);

            switch (iconType) {

                case I_PLAY:
                    paint.setStyle(Paint.Style.FILL);
                    path(canvas, 17, 11, 17, 37, 36, 24, 17, 11);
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
                    paint.setStyle(Paint.Style.STROKE);
                    canvas.drawRoundRect(11, 21, 37, 40, 3, 3, paint);
                    arc(canvas, 15, 7, 33, 30, 180, 180);
                    line(canvas, 24, 27, 24, 33);
                    circle(canvas, 24, 27, 1.4f);
                    break;

                case I_UNLOCK:
                    canvas.drawRoundRect(11, 21, 37, 40, 3, 3, paint);
                    arc(canvas, 15, 7, 33, 30, 180, 125);
                    line(canvas, 24, 27, 24, 33);
                    break;

                case I_VOLUME:
                    path(canvas, 8, 19, 16, 19, 26, 11,
                            26, 37, 16, 29, 8, 29, 8, 19);
                    arc(canvas, 19, 13, 37, 35, -65, 130);
                    arc(canvas, 19, 7, 43, 41, -65, 130);
                    break;

                case I_SETTINGS:
                    circle(canvas, 24, 24, 6);
                    for (int i = 0; i < 8; i++) {
                        canvas.save();
                        canvas.rotate(i * 45, 24, 24);
                        line(canvas, 24, 5, 24, 11);
                        line(canvas, 24, 37, 24, 43);
                        canvas.restore();
                    }
                    break;

                case I_EPISODES:
                    canvas.drawRoundRect(8, 8, 40, 40, 4, 4, paint);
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

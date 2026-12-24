
package com.cinemaplus.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.pm.ActivityInfo;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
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

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class PlayerActivity extends Activity {

    private ExoPlayer player;
    private PlayerView playerView;

    private FrameLayout root, lockLayer, episodeSheet;
    private LinearLayout topBar, bottomPanel, centerControls;

    private TextView titleView, playButton, timeView, qualityButton;
    private SeekBar progressBar;

    private final Handler handler = new Handler(Looper.getMainLooper());

    private boolean locked = false;
    private boolean userSeeking = false;

    private JSONArray episodes = new JSONArray();
    private String currentTitle = "Cinema Plus";
    private AudioManager audioManager;

    private final Runnable hideRunnable = () -> {
        if (!locked && episodeSheet.getVisibility() != View.VISIBLE) {
            showControls(false);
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

            episodes = new JSONArray(
                    json == null ? "[]" : json
            );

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
                playButton.setText(isPlaying ? "Ⅱ" : "▶");
            }

            @Override
            public void onPlaybackStateChanged(int state) {
                if (state == Player.STATE_ENDED) {
                    showControls(true);
                }
            }

            @Override
            public void onTracksChanged(Tracks tracks) {
                qualityButton.setText(currentQualityLabel());
            }
        });

        handler.post(progressRunnable);

        showControls(true);

        root.postDelayed(
                () -> root.animate()
                        .alpha(1f)
                        .setDuration(220)
                        .start(),
                30
        );
    }

    private void buildInterface() {

        root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);
        root.setAlpha(0f);

        // VIDEO

        playerView = new PlayerView(this);

        playerView.setUseController(false);

        playerView.setResizeMode(
                AspectRatioFrameLayout.RESIZE_MODE_FIT
        );

        playerView.setShowBuffering(
                PlayerView.SHOW_BUFFERING_ALWAYS
        );

        playerView.setKeepContentOnPlayerReset(true);

        root.addView(
                playerView,
                new FrameLayout.LayoutParams(-1, -1)
        );

        playerView.setOnClickListener(v -> {
            if (!locked &&
                    episodeSheet.getVisibility() != View.VISIBLE) {

                showControls(!controlsVisible());
            }
        });

        // TOP BAR

        topBar = new LinearLayout(this);

        topBar.setGravity(Gravity.CENTER_VERTICAL);

        topBar.setPadding(
                dp(20), dp(6), dp(20), dp(6)
        );

        topBar.setBackground(
                new GradientDrawable(
                        GradientDrawable.Orientation.TOP_BOTTOM,
                        new int[]{
                                0xDD080A10,
                                0x00080A10
                        }
                )
        );

        titleView = text(
                currentTitle,
                16,
                Color.WHITE,
                true
        );

        topBar.addView(
                titleView,
                new LinearLayout.LayoutParams(
                        0, dp(46), 1
                )
        );

        TextView close = button("✕", 23);

        close.setOnClickListener(v -> finish());

        topBar.addView(
                close,
                new LinearLayout.LayoutParams(
                        dp(48), dp(44)
                )
        );

        root.addView(
                topBar,
                new FrameLayout.LayoutParams(
                        -1,
                        dp(58),
                        Gravity.TOP
                )
        );

        // CENTER PLAYBACK CONTROLS

        centerControls = new LinearLayout(this);

        centerControls.setGravity(Gravity.CENTER);

        centerControls.setOrientation(
                LinearLayout.HORIZONTAL
        );

        TextView rewind = centerButton("↶\n10", 21);

        rewind.setOnClickListener(v -> {
            seek(-10000);
            resetHideTimer();
        });

        playButton = centerButton("▶", 32);

        playButton.setBackground(
                round(0xFFFFFFFF, dp(50))
        );

        playButton.setTextColor(0xFF10131C);

        playButton.setOnClickListener(v -> {

            if (player != null) {

                if (player.isPlaying()) {
                    player.pause();
                } else {
                    player.play();
                }
            }

            resetHideTimer();
        });

        TextView forward = centerButton("↷\n10", 21);

        forward.setOnClickListener(v -> {
            seek(10000);
            resetHideTimer();
        });

        centerControls.addView(
                rewind,
                new LinearLayout.LayoutParams(
                        dp(78), dp(76)
                )
        );

        LinearLayout.LayoutParams playParams =
                new LinearLayout.LayoutParams(
                        dp(78), dp(78)
                );

        playParams.setMargins(
                dp(22), 0, dp(22), 0
        );

        centerControls.addView(
                playButton,
                playParams
        );

        centerControls.addView(
                forward,
                new LinearLayout.LayoutParams(
                        dp(78), dp(76)
                )
        );

        root.addView(
                centerControls,
                new FrameLayout.LayoutParams(
                        -2,
                        dp(100),
                        Gravity.CENTER
                )
        );

        // BOTTOM PANEL

        bottomPanel = new LinearLayout(this);

        bottomPanel.setOrientation(
                LinearLayout.VERTICAL
        );

        bottomPanel.setPadding(
                dp(18), dp(8), dp(18), dp(12)
        );

        bottomPanel.setBackground(
                new GradientDrawable(
                        GradientDrawable.Orientation.BOTTOM_TOP,
                        new int[]{
                                0xEE080A10,
                                0x00080A10
                        }
                )
        );

        // PROGRESS BAR

        LinearLayout seekRow = new LinearLayout(this);

        seekRow.setGravity(Gravity.CENTER_VERTICAL);

        timeView = text(
                "00:00 / 00:00",
                11,
                Color.WHITE,
                false
        );

        seekRow.addView(
                timeView,
                new LinearLayout.LayoutParams(
                        dp(105), dp(34)
                )
        );

        progressBar = new SeekBar(this);

        progressBar.setMax(1000);

        seekRow.addView(
                progressBar,
                new LinearLayout.LayoutParams(
                        0, dp(34), 1
                )
        );

        bottomPanel.addView(seekRow);

        progressBar.setOnSeekBarChangeListener(
                new SeekBar.OnSeekBarChangeListener() {

                    @Override
                    public void onStartTrackingTouch(SeekBar s) {
                        userSeeking = true;
                    }

                    @Override
                    public void onStopTrackingTouch(SeekBar s) {

                        if (player != null &&
                                player.getDuration() > 0) {

                            player.seekTo(s.getProgress());
                        }

                        userSeeking = false;

                        resetHideTimer();
                    }

                    @Override
                    public void onProgressChanged(
                            SeekBar s,
                            int p,
                            boolean fromUser
                    ) {

                        if (fromUser && player != null) {

                            timeView.setText(
                                    formatTime(p) +
                                    " / " +
                                    formatTime(player.getDuration())
                            );
                        }
                    }
                }
        );

        // BOTTOM BUTTONS

        LinearLayout actions = new LinearLayout(this);

        actions.setGravity(Gravity.CENTER);

        actions.setOrientation(
                LinearLayout.HORIZONTAL
        );

        LinearLayout lock = bottomButton("♙", "قفل");

        lock.setOnClickListener(v -> enableLock());

        addAction(actions, lock);

        LinearLayout volume = bottomButton("◖))", "الصوت");

        volume.setOnClickListener(v -> {
            showVolumeDialog();
            resetHideTimer();
        });

        addAction(actions, volume);

        qualityButton = new TextView(this);

        LinearLayout quality = bottomButton("⚙", "الجودة");

        quality.setOnClickListener(v -> {
            showQualityDialog();
            resetHideTimer();
        });

        addAction(actions, quality);

        LinearLayout episodesButton =
                bottomButton("▤", "الحلقات");

        episodesButton.setOnClickListener(
                v -> showEpisodesSheet()
        );

        if (episodes.length() == 0) {
            episodesButton.setVisibility(View.GONE);
        }

        addAction(actions, episodesButton);

        LinearLayout fullscreen =
                bottomButton("⛶", "ملء الشاشة");

        fullscreen.setOnClickListener(v -> {
            setImmersive();
            resetHideTimer();
        });

        addAction(actions, fullscreen);

        bottomPanel.addView(actions);

        root.addView(
                bottomPanel,
                new FrameLayout.LayoutParams(
                        -1,
                        -2,
                        Gravity.BOTTOM
                )
        );

        // EPISODES BOTTOM SHEET

        episodeSheet = new FrameLayout(this);

        episodeSheet.setVisibility(View.GONE);

        episodeSheet.setBackground(
                round(0xF0151924, dp(20))
        );

        episodeSheet.setElevation(dp(18));

        LinearLayout sheetContent = new LinearLayout(this);

        sheetContent.setOrientation(
                LinearLayout.VERTICAL
        );

        sheetContent.setPadding(
                dp(16), dp(10), dp(16), dp(12)
        );

        TextView sheetTitle = text(
                "الحلقات",
                17,
                Color.WHITE,
                true
        );

        sheetContent.addView(
                sheetTitle,
                new LinearLayout.LayoutParams(
                        -1, dp(34)
                )
        );

        HorizontalScrollView scroll =
                new HorizontalScrollView(this);

        scroll.setHorizontalScrollBarEnabled(false);

        LinearLayout cards = new LinearLayout(this);

        cards.setOrientation(
                LinearLayout.HORIZONTAL
        );

        cards.setLayoutDirection(
                View.LAYOUT_DIRECTION_RTL
        );

        scroll.addView(cards);

        sheetContent.addView(
                scroll,
                new LinearLayout.LayoutParams(
                        -1, 0, 1
                )
        );

        episodeSheet.addView(
                sheetContent,
                new FrameLayout.LayoutParams(-1, -1)
        );

        FrameLayout.LayoutParams sheetParams =
                new FrameLayout.LayoutParams(
                        -1,
                        dp(220),
                        Gravity.BOTTOM
                );

        sheetParams.setMargins(
                dp(8), 0, dp(8), dp(8)
        );

        root.addView(episodeSheet, sheetParams);

        populateEpisodeCards(cards);

        // LOCK OVERLAY

        lockLayer = new FrameLayout(this);

        lockLayer.setVisibility(View.GONE);

        lockLayer.setClickable(true);

        TextView unlock = button(
                "🔒   اضغط لفك القفل",
                15
        );

        unlock.setBackground(
                round(0xEE151923, dp(24))
        );

        unlock.setOnClickListener(
                v -> disableLock()
        );

        FrameLayout.LayoutParams unlockParams =
                new FrameLayout.LayoutParams(
                        dp(195),
                        dp(55),
                        Gravity.END | Gravity.CENTER_VERTICAL
                );

        unlockParams.setMargins(
                0, 0, dp(20), 0
        );

        lockLayer.addView(
                unlock,
                unlockParams
        );

        root.addView(
                lockLayer,
                new FrameLayout.LayoutParams(-1, -1)
        );

        setContentView(root);
    }

    // EPISODE CARDS

    private void populateEpisodeCards(LinearLayout cards) {

        for (int i = 0; i < episodes.length(); i++) {

            JSONObject item = episodes.optJSONObject(i);

            if (item == null) continue;

            String url = item.optString("url", "");

            if (url.isEmpty()) continue;

            String title = item.optString(
                    "title",
                    "الحلقة " + (i + 1)
            );

            String imageUrl = item.optString(
                    "poster",
                    item.optString("image", "")
            );

            LinearLayout card = new LinearLayout(this);

            card.setOrientation(
                    LinearLayout.VERTICAL
            );

            card.setPadding(
                    dp(4), dp(3), dp(4), dp(3)
            );

            card.setBackground(
                    round(0xFF252C39, dp(10))
            );

            ImageView image = new ImageView(this);

            image.setScaleType(
                    ImageView.ScaleType.CENTER_CROP
            );

            image.setBackground(
                    round(0xFF343B49, dp(8))
            );

            card.addView(
                    image,
                    new LinearLayout.LayoutParams(
                            dp(156), dp(88)
                    )
            );

            loadImage(image, imageUrl);

            TextView label = text(
                    title,
                    12,
                    Color.WHITE,
                    true
            );

            label.setMaxLines(2);

            label.setGravity(
                    Gravity.RIGHT | Gravity.CENTER_VERTICAL
            );

            card.addView(
                    label,
                    new LinearLayout.LayoutParams(
                            dp(156), dp(42)
                    )
            );

            card.setOnClickListener(v -> {

                episodeSheet.setVisibility(View.GONE);

                currentTitle = title;

                titleView.setText(title);

                player.setMediaItem(
                        MediaItem.fromUri(url)
                );

                player.prepare();

                player.play();

                showControls(true);
            });

            LinearLayout.LayoutParams lp =
                    new LinearLayout.LayoutParams(
                            dp(164), -2
                    );

            lp.setMargins(
                    dp(5), 0, dp(5), 0
            );

            cards.addView(card, lp);
        }
    }

    private void loadImage(
            ImageView target,
            String imageUrl
    ) {

        if (imageUrl == null ||
                !imageUrl.startsWith("http")) {
            return;
        }

        new Thread(() -> {

            HttpURLConnection connection = null;

            try {

                connection = (HttpURLConnection)
                        new URL(imageUrl).openConnection();

                connection.setConnectTimeout(7000);
                connection.setReadTimeout(7000);

                connection.connect();

                try (InputStream input =
                             connection.getInputStream()) {

                    Bitmap bitmap =
                            BitmapFactory.decodeStream(input);

                    if (bitmap != null) {

                        runOnUiThread(
                                () -> target.setImageBitmap(bitmap)
                        );
                    }
                }

            } catch (Exception ignored) {

            } finally {

                if (connection != null) {
                    connection.disconnect();
                }
            }

        }).start();
    }

    private void showEpisodesSheet() {

        if (episodes.length() == 0) return;

        episodeSheet.setVisibility(View.VISIBLE);

        topBar.setVisibility(View.GONE);
        centerControls.setVisibility(View.GONE);
        bottomPanel.setVisibility(View.GONE);

        handler.removeCallbacks(hideRunnable);
    }

    // QUALITY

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

            if (group.getType() != C.TRACK_TYPE_VIDEO) {
                continue;
            }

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
                    .setMessage(
                            "المصدر الحالي لا يوفر مسارات جودة منفصلة للاختيار اليدوي."
                    )
                    .setPositiveButton("حسناً", null)
                    .show();

            return;
        }

        new AlertDialog.Builder(this)
                .setTitle("اختيار الجودة")
                .setItems(
                        labels.toArray(new String[0]),
                        (dialog, which) -> {

                            if (which == 0) {

                                player.setTrackSelectionParameters(
                                        player.getTrackSelectionParameters()
                                                .buildUpon()
                                                .clearOverridesOfType(
                                                        C.TRACK_TYPE_VIDEO
                                                )
                                                .setTrackTypeDisabled(
                                                        C.TRACK_TYPE_VIDEO,
                                                        false
                                                )
                                                .build()
                                );

                            } else {

                                player.setTrackSelectionParameters(
                                        player.getTrackSelectionParameters()
                                                .buildUpon()
                                                .setTrackTypeDisabled(
                                                        C.TRACK_TYPE_VIDEO,
                                                        false
                                                )
                                                .setOverrideForType(
                                                        new TrackSelectionOverride(
                                                                groups.get(which)
                                                                        .getMediaTrackGroup(),
                                                                indices.get(which)
                                                        )
                                                )
                                                .build()
                                );
                            }

                            resetHideTimer();
                        }
                )
                .show();
    }

    private String currentQualityLabel() {

        if (player == null) return "الجودة";

        for (Tracks.Group group :
                player.getCurrentTracks().getGroups()) {

            if (group.getType() == C.TRACK_TYPE_VIDEO) {

                for (int i = 0; i < group.length; i++) {

                    if (group.isTrackSelected(i)) {

                        int height =
                                group.getTrackFormat(i).height;

                        return height > 0
                                ? qualityName(height)
                                : "الجودة";
                    }
                }
            }
        }

        return "تلقائي";
    }

    private String qualityName(int height) {

        if (height <= 360) return "360p";
        if (height <= 480) return "480p";
        if (height <= 720) return "720p";
        if (height <= 1080) return "1080p";

        return height + "p";
    }

    // VOLUME

    private void showVolumeDialog() {

        if (audioManager == null) return;

        int max = audioManager.getStreamMaxVolume(
                AudioManager.STREAM_MUSIC
        );

        SeekBar bar = new SeekBar(this);

        bar.setMax(max);

        bar.setProgress(
                audioManager.getStreamVolume(
                        AudioManager.STREAM_MUSIC
                )
        );

        bar.setPadding(
                dp(18), dp(16), dp(18), dp(16)
        );

        new AlertDialog.Builder(this)
                .setTitle("مستوى الصوت")
                .setView(bar)
                .setPositiveButton("تم", null)
                .show();

        bar.setOnSeekBarChangeListener(
                new SeekBar.OnSeekBarChangeListener() {

                    @Override
                    public void onProgressChanged(
                            SeekBar s,
                            int progress,
                            boolean user
                    ) {

                        if (user) {
                            audioManager.setStreamVolume(
                                    AudioManager.STREAM_MUSIC,
                                    progress,
                                    0
                            );
                        }
                    }

                    @Override
                    public void onStartTrackingTouch(SeekBar s) {}

                    @Override
                    public void onStopTrackingTouch(SeekBar s) {}
                }
        );
    }

    // SEEK

    private void seek(long delta) {

        if (player == null) return;

        long duration = player.getDuration();

        long target = Math.max(
                0,
                player.getCurrentPosition() + delta
        );

        if (duration > 0) {
            target = Math.min(duration, target);
        }

        player.seekTo(target);
    }

    // LOCK

    private void enableLock() {

        locked = true;

        episodeSheet.setVisibility(View.GONE);

        showControls(false);

        lockLayer.setVisibility(View.VISIBLE);
    }

    private void disableLock() {

        locked = false;

        lockLayer.setVisibility(View.GONE);

        showControls(true);
    }

    // CONTROL VISIBILITY

    private void showControls(boolean show) {

        if (episodeSheet != null &&
                episodeSheet.getVisibility() == View.VISIBLE) {

            episodeSheet.setVisibility(View.GONE);
        }

        topBar.setVisibility(
                show ? View.VISIBLE : View.GONE
        );

        centerControls.setVisibility(
                show ? View.VISIBLE : View.GONE
        );

        bottomPanel.setVisibility(
                show ? View.VISIBLE : View.GONE
        );

        topBar.animate()
                .alpha(show ? 1f : 0f)
                .setDuration(180)
                .start();

        centerControls.animate()
                .alpha(show ? 1f : 0f)
                .setDuration(180)
                .start();

        bottomPanel.animate()
                .alpha(show ? 1f : 0f)
                .setDuration(180)
                .start();

        if (show) {
            resetHideTimer();
        } else {
            handler.removeCallbacks(hideRunnable);
        }
    }

    private boolean controlsVisible() {
        return topBar.getVisibility() == View.VISIBLE;
    }

    private void resetHideTimer() {

        handler.removeCallbacks(hideRunnable);

        if (!locked) {
            handler.postDelayed(
                    hideRunnable,
                    4500
            );
        }
    }

    // UI HELPERS

    private void addAction(
            LinearLayout parent,
            LinearLayout action
    ) {

        parent.addView(
                action,
                new LinearLayout.LayoutParams(
                        0,
                        dp(54),
                        1
                )
        );
    }

    private LinearLayout bottomButton(
            String symbol,
            String label
    ) {

        LinearLayout box = new LinearLayout(this);

        box.setOrientation(
                LinearLayout.VERTICAL
        );

        box.setGravity(Gravity.CENTER);

        box.setBackground(
                round(0x332D3544, dp(10))
        );

        TextView icon = text(
                symbol,
                21,
                Color.WHITE,
                true
        );

        icon.setGravity(Gravity.CENTER);

        TextView caption = text(
                label,
                10,
                0xFFE0E4EC,
                false
        );

        caption.setGravity(Gravity.CENTER);

        box.addView(
                icon,
                new LinearLayout.LayoutParams(
                        -1, dp(29)
                )
        );

        box.addView(
                caption,
                new LinearLayout.LayoutParams(
                        -1, dp(20)
                )
        );

        box.setClickable(true);

        box.setFocusable(true);

        return box;
    }

    private TextView centerButton(
            String symbol,
            int size
    ) {

        TextView t = button(symbol, size);

        t.setBackground(
                round(0xB8222936, dp(40))
        );

        return t;
    }

    private TextView text(
            String value,
            int size,
            int color,
            boolean bold
    ) {

        TextView t = new TextView(this);

        t.setText(value);
        t.setTextSize(size);
        t.setTextColor(color);

        if (bold) {
            t.setTypeface(
                    Typeface.DEFAULT,
                    Typeface.BOLD
            );
        }

        t.setGravity(Gravity.CENTER_VERTICAL);

        return t;
    }

    private TextView button(
            String value,
            int size
    ) {

        TextView t = text(
                value,
                size,
                Color.WHITE,
                true
        );

        t.setGravity(Gravity.CENTER);

        t.setBackground(
                round(0x88303949, dp(14))
        );

        t.setClickable(true);
        t.setFocusable(true);

        return t;
    }

    private GradientDrawable round(
            int color,
            int radius
    ) {

        GradientDrawable d = new GradientDrawable();

        d.setColor(color);
        d.setCornerRadius(radius);

        return d;
    }

    private int dp(int value) {

        return (int)(
                value *
                getResources().getDisplayMetrics().density
                + 0.5f
        );
    }

    private String formatTime(long ms) {

        if (ms < 0 || ms == Long.MIN_VALUE) {
            return "00:00";
        }

        long sec = ms / 1000;

        if (sec >= 3600) {

            return String.format(
                    Locale.US,
                    "%d:%02d:%02d",
                    sec / 3600,
                    (sec % 3600) / 60,
                    sec % 60
            );
        }

        return String.format(
                Locale.US,
                "%02d:%02d",
                sec / 60,
                sec % 60
        );
    }

    private void setImmersive() {

        getWindow().getDecorView().setSystemUiVisibility(
                5894 | 1024 | 512 | 4096
        );
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent event) {

        if (event.getAction() == MotionEvent.ACTION_DOWN &&
                !locked &&
                topBar != null &&
                episodeSheet.getVisibility() != View.VISIBLE &&
                !controlsVisible()) {

            showControls(true);
        }

        return super.dispatchTouchEvent(event);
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

        if (player != null) {
            player.pause();
        }
    }

    @Override
    protected void onDestroy() {

        handler.removeCallbacksAndMessages(null);

        if (playerView != null) {
            playerView.setPlayer(null);
        }

        if (player != null) {
            player.release();
            player = null;
        }

        super.onDestroy();
    }
}

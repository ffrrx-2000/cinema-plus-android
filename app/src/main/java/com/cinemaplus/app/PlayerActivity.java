
package com.cinemaplus.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.pm.ActivityInfo;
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

    private ExoPlayer player;
    private PlayerView playerView;
    private FrameLayout root, lockLayer;
    private LinearLayout topBar, bottomPanel, controlRow;
    private TextView titleView, playButton, timeView, qualityButton, episodesButton, lockButton;
    private SeekBar progressBar;

    private final Handler handler = new Handler(Looper.getMainLooper());

    // Declare locked before hideRunnable to avoid illegal forward reference.
    private boolean locked = false;
    private boolean userSeeking = false;

    private final Runnable hideRunnable = () -> {
        if (!locked) showControls(false);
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

    private JSONArray episodes = new JSONArray();
    private String currentTitle = "Cinema Plus";
    private AudioManager audioManager;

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
            episodes = new JSONArray(
                getIntent().getStringExtra("playlist") == null
                    ? "[]"
                    : getIntent().getStringExtra("playlist")
            );
        } catch (Exception ignored) {
            episodes = new JSONArray();
        }

        if (mediaUrl == null || mediaUrl.trim().isEmpty()) {
            finish();
            return;
        }

        audioManager = (AudioManager) getSystemService(Context.AUDIO_SERVICE);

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
            () -> root.animate().alpha(1f).setDuration(220).start(),
            30
        );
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

        playerView.setOnClickListener(v -> {
            if (!locked) {
                showControls(!controlsVisible());
            }
        });

        topBar = new LinearLayout(this);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setPadding(dp(18), dp(8), dp(18), dp(8));
        topBar.setBackground(
            new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xCC080A10, 0x00080A10}
            )
        );

        titleView = text(currentTitle, 16, Color.WHITE, true);
        topBar.addView(titleView, new LinearLayout.LayoutParams(0, dp(44), 1));

        TextView close = button("✕", 23);
        close.setOnClickListener(v -> finish());
        topBar.addView(close, new LinearLayout.LayoutParams(dp(48), dp(44)));

        FrameLayout.LayoutParams topParams =
            new FrameLayout.LayoutParams(-1, dp(62), Gravity.TOP);

        root.addView(topBar, topParams);

        bottomPanel = new LinearLayout(this);
        bottomPanel.setOrientation(LinearLayout.VERTICAL);
        bottomPanel.setPadding(dp(16), dp(10), dp(16), dp(12));
        bottomPanel.setBackground(
            new GradientDrawable(
                GradientDrawable.Orientation.BOTTOM_TOP,
                new int[]{0xE6080A10, 0x00080A10}
            )
        );

        LinearLayout seekRow = new LinearLayout(this);
        seekRow.setGravity(Gravity.CENTER_VERTICAL);

        timeView = text("00:00 / 00:00", 11, Color.WHITE, false);
        seekRow.addView(timeView, new LinearLayout.LayoutParams(dp(105), dp(34)));

        progressBar = new SeekBar(this);
        progressBar.setMax(1000);
        seekRow.addView(progressBar, new LinearLayout.LayoutParams(0, dp(34), 1));

        bottomPanel.addView(seekRow);

        progressBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onStartTrackingTouch(SeekBar s) {
                userSeeking = true;
            }

            @Override
            public void onStopTrackingTouch(SeekBar s) {
                if (player != null) player.seekTo(s.getProgress());
                userSeeking = false;
                resetHideTimer();
            }

            @Override
            public void onProgressChanged(SeekBar s, int p, boolean fromUser) {
                if (fromUser && player != null) {
                    timeView.setText(
                        formatTime(p) + " / " + formatTime(player.getDuration())
                    );
                }
            }
        });

        controlRow = new LinearLayout(this);
        controlRow.setGravity(Gravity.CENTER);

        addControl("−10", () -> seek(-10000));

        playButton = button("Ⅱ", 25);
        playButton.setOnClickListener(v -> {
            if (player != null) {
                if (player.isPlaying()) player.pause();
                else player.play();
                resetHideTimer();
            }
        });

        controlRow.addView(playButton, new LinearLayout.LayoutParams(dp(58), dp(48)));

        addControl("+10", () -> seek(10000));

        qualityButton = button("الجودة", 13);
        qualityButton.setOnClickListener(v -> showQualityDialog());
        controlRow.addView(qualityButton, new LinearLayout.LayoutParams(dp(76), dp(44)));

        episodesButton = button("الحلقات", 13);
        episodesButton.setOnClickListener(v -> showEpisodesDialog());

        if (episodes.length() == 0) {
            episodesButton.setVisibility(View.GONE);
        }

        controlRow.addView(episodesButton, new LinearLayout.LayoutParams(dp(76), dp(44)));

        addControl("الصوت", this::showVolumeDialog);

        lockButton = button("قفل", 13);
        lockButton.setOnClickListener(v -> enableLock());
        controlRow.addView(lockButton, new LinearLayout.LayoutParams(dp(58), dp(44)));

        bottomPanel.addView(controlRow);

        FrameLayout.LayoutParams bottomParams =
            new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);

        root.addView(bottomPanel, bottomParams);

        lockLayer = new FrameLayout(this);
        lockLayer.setVisibility(View.GONE);
        lockLayer.setClickable(true);

        TextView unlock = button("🔒  اضغط لفك القفل", 15);
        unlock.setBackground(round(0xDD151923, dp(24)));
        unlock.setOnClickListener(v -> disableLock());

        FrameLayout.LayoutParams unlockParams =
            new FrameLayout.LayoutParams(dp(190), dp(52), Gravity.END | Gravity.CENTER_VERTICAL);

        unlockParams.setMargins(0, 0, dp(20), 0);
        lockLayer.addView(unlock, unlockParams);

        root.addView(lockLayer, new FrameLayout.LayoutParams(-1, -1));

        setContentView(root);
    }

    private void addControl(String label, Runnable action) {
        TextView v = button(label, 15);
        v.setOnClickListener(view -> {
            action.run();
            resetHideTimer();
        });
        controlRow.addView(v, new LinearLayout.LayoutParams(dp(58), dp(44)));
    }

    private void seek(long delta) {
        if (player != null) {
            player.seekTo(
                Math.max(0, Math.min(player.getDuration(), player.getCurrentPosition() + delta))
            );
        }
    }

    private void showQualityDialog() {
        if (player == null) return;

        List<Tracks.Group> groups = new ArrayList<>();
        List<Integer> indices = new ArrayList<>();
        List<String> labels = new ArrayList<>();

        labels.add("تلقائي (Auto)");
        groups.add(null);
        indices.add(-1);

        Tracks tracks = player.getCurrentTracks();

        for (Tracks.Group group : tracks.getGroups()) {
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
            new AlertDialog.Builder(this)
                .setTitle("جودة الفيديو")
                .setMessage("مصدر الفيديو لا يوفّر مسارات جودة منفصلة للاختيار اليدوي حالياً. جرّب التلقائي.")
                .setPositiveButton("حسناً", null)
                .show();
            return;
        }

        new AlertDialog.Builder(this)
            .setTitle("اختيار الجودة")
            .setItems(labels.toArray(new String[0]), (d, which) -> {
                if (which == 0) {
                    player.setTrackSelectionParameters(
                        player.getTrackSelectionParameters()
                            .buildUpon()
                            .clearOverridesOfType(C.TRACK_TYPE_VIDEO)
                            .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, false)
                            .build()
                    );
                } else {
                    Tracks.Group g = groups.get(which);
                    int ix = indices.get(which);

                    player.setTrackSelectionParameters(
                        player.getTrackSelectionParameters()
                            .buildUpon()
                            .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, false)
                            .setOverrideForType(
                                new TrackSelectionOverride(g.getMediaTrackGroup(), ix)
                            )
                            .build()
                    );
                }

                qualityButton.setText(labels.get(which));
                resetHideTimer();
            })
            .show();
    }

    private String currentQualityLabel() {
        if (player == null) return "الجودة";

        for (Tracks.Group g : player.getCurrentTracks().getGroups()) {
            if (g.getType() == C.TRACK_TYPE_VIDEO) {
                for (int i = 0; i < g.length; i++) {
                    if (g.isTrackSelected(i)) {
                        int h = g.getTrackFormat(i).height;
                        return h > 0 ? qualityName(h) : "الجودة";
                    }
                }
            }
        }

        return "تلقائي";
    }

    private String qualityName(int h) {
        if (h <= 360) return "360p";
        if (h <= 480) return "480p";
        if (h <= 720) return "720p";
        if (h <= 1080) return "1080p";
        return "1144p";
    }

    private void showEpisodesDialog() {
        if (episodes.length() == 0) return;

        List<String> labels = new ArrayList<>();
        List<String> urls = new ArrayList<>();
        List<String> titles = new ArrayList<>();

        for (int i = 0; i < episodes.length(); i++) {
            try {
                JSONObject o = episodes.getJSONObject(i);
                String url = o.optString("url", "");

                if (url.isEmpty()) continue;

                labels.add(o.optString("title", "حلقة"));
                urls.add(url);
                titles.add(o.optString("title", "حلقة"));
            } catch (Exception ignored) {
            }
        }

        if (labels.isEmpty()) return;

        new AlertDialog.Builder(this)
            .setTitle("الحلقات المتاحة")
            .setItems(labels.toArray(new String[0]), (d, which) -> {
                currentTitle = titles.get(which);
                titleView.setText(currentTitle);

                player.setMediaItem(MediaItem.fromUri(urls.get(which)));
                player.prepare();
                player.play();

                qualityButton.setText("الجودة");
                showControls(true);
            })
            .show();
    }

    private void showVolumeDialog() {
        if (audioManager == null) return;

        int max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
        int now = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC);

        SeekBar bar = new SeekBar(this);
        bar.setMax(max);
        bar.setProgress(now);
        bar.setPadding(dp(18), dp(16), dp(18), dp(16));

        new AlertDialog.Builder(this)
            .setTitle("مستوى الصوت")
            .setView(bar)
            .setPositiveButton("تم", null)
            .show();

        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar s, int p, boolean u) {
                if (u) {
                    audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, p, 0);
                }
            }

            public void onStartTrackingTouch(SeekBar s) {}
            public void onStopTrackingTouch(SeekBar s) {}
        });
    }

    private void enableLock() {
        locked = true;
        showControls(false);
        lockLayer.setVisibility(View.VISIBLE);
    }

    private void disableLock() {
        locked = false;
        lockLayer.setVisibility(View.GONE);
        showControls(true);
    }

    private void showControls(boolean show) {
        topBar.setVisibility(show ? View.VISIBLE : View.GONE);
        bottomPanel.setVisibility(show ? View.VISIBLE : View.GONE);

        topBar.animate().alpha(show ? 1f : 0f).setDuration(180).start();
        bottomPanel.animate().alpha(show ? 1f : 0f).setDuration(180).start();

        if (show) resetHideTimer();
        else handler.removeCallbacks(hideRunnable);
    }

    private boolean controlsVisible() {
        return topBar.getVisibility() == View.VISIBLE;
    }

    private void resetHideTimer() {
        handler.removeCallbacks(hideRunnable);

        if (!locked) {
            handler.postDelayed(hideRunnable, 4500);
        }
    }

    private TextView text(String value, int size, int color, boolean bold) {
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

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }

    private String formatTime(long ms) {
        if (ms < 0 || ms == Long.MIN_VALUE) return "00:00";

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

        return String.format(Locale.US, "%02d:%02d", sec / 60, sec % 60);
    }

    private void setImmersive() {
        getWindow().getDecorView().setSystemUiVisibility(5894 | 1024 | 512 | 4096);
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent event) {
        if (locked && lockLayer != null && lockLayer.getVisibility() == View.VISIBLE) {
            View target = getCurrentFocus();
            return super.dispatchTouchEvent(event);
        }

        return super.dispatchTouchEvent(event);
    }

    @Override
    public void onBackPressed() {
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

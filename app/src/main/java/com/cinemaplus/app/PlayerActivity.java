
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
import androidx.media3.common.TrackSelectionParameters;
import androidx.media3.common.Tracks;
import androidx.media3.datasource.DataSource;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory;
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
            // حفظ على الجهاز كل 10 ثوانٍ (يبقى حتى لو انقطعت الكهرباء)، وفي الحساب كل دقيقتين
            if (player != null && player.isPlaying() && ++ticks % 20 == 0) {
                savePosition(ticks % 240 == 0);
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

        DataSource.Factory dataSourceFactory =
                OfflineDownloadService.getPlaybackDataSourceFactory(this);

        player = new ExoPlayer.Builder(this)
                .setMediaSourceFactory(
                        new DefaultMediaSourceFactory(this)
                                .setDataSourceFactory(dataSourceFactory)
                )
                .build();
        playerView.setPlayer(player);
        player.setMediaItem(OfflineDownloadStore.playbackItem(this, mediaUrl));
        // إغلاق مشغل سابق ما زال في النافذة المصغرة
        PlayerActivity old = last == null ? null : last.get();
        if (old != null && old != this) old.finish();
        last = new java.lang.ref.WeakReference<>(this);
        resume(mediaUrl);
        syncResume(mediaUrl);
        player.prepare();
        player.play();

        player.addListener(new Player.Listener() {
            @Override
            public void onIsPlayingChanged(boolean playing) {
                showPlayState();
            }

            @Override
            public void onPlayWhenReadyChanged(boolean ready, int reason) {
                showPlayState();
            }

            @Override
            public void onPlaybackStateChanged(int state) {
                if (state == Player.STATE_ENDED) {
                    if (nextEpisode() != null) playNext();
                    else showControls(true);
                }
            }
        });

        handler.post(progressRunnable);
        buildExtras();
        handler.post(watcher);
        showControls(true);
        root.postDelayed(() -> root.animate().alpha(1f).setDuration(220).start(), 30);
    }

    private int shownSeason = 1;
    private long lastTap;
    private boolean dragging, canGesture;
    private int startVolume;
    private float startBrightness;
    private TextView hintView, skipButton, nextButton;

    private final Runnable clearHint = () -> hintView.setVisibility(View.GONE);

    private void hint(String value) {
        hintView.setText(value);
        hintView.setVisibility(View.VISIBLE);
        handler.removeCallbacks(clearHint);
        handler.postDelayed(clearHint, 800);
    }

    private TextView pill(int gravity) {
        TextView view = text("", 14, Color.WHITE, true);
        view.setPadding(dp(18), dp(10), dp(18), dp(10));
        view.setBackground(round(0xDD151923, dp(22)));
        view.setVisibility(View.GONE);
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(-2, -2, gravity);
        p.setMargins(dp(24), dp(70), dp(24), dp(130));
        root.addView(view, p);
        return view;
    }

    private void buildExtras() {
        hintView = pill(Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        skipButton = pill(Gravity.BOTTOM | Gravity.RIGHT);
        skipButton.setText("تخطي المقدمة");
        skipButton.setOnClickListener(v -> {
            seek(85000);
            dismissSkip();
        });
        nextButton = pill(Gravity.BOTTOM | Gravity.LEFT);
        nextButton.setText("الحلقة التالية");
        nextButton.setOnClickListener(v -> playNext());
    }

    private final Runnable watcher = new Runnable() {
        @Override
        public void run() {
            if (player == null) return;
            long position = player.getCurrentPosition();
            long duration = player.getDuration();
            boolean free = !locked && !isInPip();
            boolean series = episodes.length() > 0;
            String url = currentUrl();
            boolean offer = free && series && position > 5000 && position < 120000
                    && !getSharedPreferences("resume", MODE_PRIVATE)
                            .getBoolean(url + "#skip", false);
            if (offer && skipButton.getVisibility() != View.VISIBLE) {
                skipButton.setVisibility(View.VISIBLE);
                // يختفي بعد 10 ثوانٍ ولا يعود
                handler.postDelayed(hideSkip, 10000);
            } else if (!offer && skipButton.getVisibility() == View.VISIBLE) {
                dismissSkip();
            }
            nextButton.setVisibility(free && nextEpisode() != null && duration > 0
                    && duration - position < 40000 ? View.VISIBLE : View.GONE);
            handler.postDelayed(this, 500);
        }
    };

    private final Runnable hideSkip = this::dismissSkip;

    private String currentUrl() {
        if (player == null || player.getCurrentMediaItem() == null
                || player.getCurrentMediaItem().localConfiguration == null) return "";
        return player.getCurrentMediaItem().localConfiguration.uri.toString();
    }

    private void dismissSkip() {
        handler.removeCallbacks(hideSkip);
        skipButton.setVisibility(View.GONE);
        getSharedPreferences("resume", MODE_PRIVATE).edit()
                .putBoolean(currentUrl() + "#skip", true).apply();
    }

    private boolean isInPip() {
        return android.os.Build.VERSION.SDK_INT >= 24 && isInPictureInPictureMode();
    }

    private JSONObject nextEpisode() {
        if (player == null || player.getCurrentMediaItem() == null
                || player.getCurrentMediaItem().localConfiguration == null) return null;
        String url = player.getCurrentMediaItem().localConfiguration.uri.toString();
        boolean found = false;
        for (List<JSONObject> season : seasonMap.values()) {
            for (JSONObject item : season) {
                if (found && item.optBoolean("available", true)
                        && item.optString("url").startsWith("http")) return item;
                if (url.equals(item.optString("url"))) found = true;
            }
        }
        return null;
    }

    private void playNext() {
        JSONObject next = nextEpisode();
        if (next != null) playEpisode(next.optString("url"), next.optString("title"));
    }

    private void playEpisode(String url, String title) {
        handler.removeCallbacks(hideSkip);
        skipButton.setVisibility(View.GONE);
        savePosition();
        currentTitle = title;
        titleView.setText(title);
        player.setMediaItem(OfflineDownloadStore.playbackItem(this, url));
        resume(url);
        syncResume(url);
        player.prepare();
        player.play();
    }

    private String seriesName() {
        String name = getIntent().getStringExtra("series");
        return name == null || name.trim().isEmpty() ? "مسلسل" : name.trim();
    }

    private void showPlayState() {
        playIcon.setIcon(player.getPlayWhenReady()
                && player.getPlaybackState() != Player.STATE_ENDED ? I_PAUSE : I_PLAY);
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

        LinearLayout names = new LinearLayout(this);
        names.setOrientation(LinearLayout.VERTICAL);
        names.setGravity(Gravity.CENTER_VERTICAL);
        TextView brand = text("CINEMA+", 10, RED, true);
        brand.setLetterSpacing(0.15f);
        names.addView(brand);
        titleView = text(currentTitle, 16, Color.WHITE, true);
        titleView.setSingleLine(true);
        names.addView(titleView);
        topBar.addView(names, new LinearLayout.LayoutParams(0, dp(46), 1));

        FrameLayout close = iconBox(I_CLOSE, Color.WHITE);
        close.setBackground(glass(dp(22)));
        close.setPadding(dp(8), dp(8), dp(8), dp(8));
        close.setOnClickListener(v -> finish());
        topBar.addView(close, new LinearLayout.LayoutParams(dp(44), dp(44)));

        root.addView(topBar, new FrameLayout.LayoutParams(-1, dp(58), Gravity.TOP));

        centerControls = new LinearLayout(this);
        centerControls.setGravity(Gravity.CENTER);

        FrameLayout rewind = seekButton(false);
        rewind.setOnClickListener(v -> {
            seek(-10000);
            resetHideTimer();
        });

        FrameLayout playBox = new FrameLayout(this);
        GradientDrawable ring = round(RED, dp(50));
        ring.setStroke(dp(4), 0x55E50914);
        playBox.setBackground(ring);
        playBox.setElevation(dp(8));
        playBox.setPadding(dp(14), dp(14), dp(14), dp(14));

        playIcon = new IconView(this, I_PAUSE, Color.WHITE);
        playBox.addView(playIcon, new FrameLayout.LayoutParams(-1, -1));
        playBox.setOnClickListener(v -> {
            if (player != null) {
                if (player.getPlayWhenReady()) player.pause();
                else player.play();
            }
            resetHideTimer();
        });

        FrameLayout forward = seekButton(true);
        forward.setOnClickListener(v -> {
            seek(10000);
            resetHideTimer();
        });

        rewind.setBackground(glass(dp(33)));
        forward.setBackground(glass(dp(33)));
        centerControls.addView(rewind, new LinearLayout.LayoutParams(dp(66), dp(66)));
        LinearLayout.LayoutParams pp = new LinearLayout.LayoutParams(dp(80), dp(80));
        pp.setMargins(dp(34), 0, dp(34), 0);
        centerControls.addView(playBox, pp);
        centerControls.addView(forward, new LinearLayout.LayoutParams(dp(66), dp(66)));

        root.addView(centerControls, new FrameLayout.LayoutParams(-2, dp(100), Gravity.CENTER));

        bottomPanel = new LinearLayout(this);
        bottomPanel.setOrientation(LinearLayout.VERTICAL);
        bottomPanel.setPadding(dp(16), dp(8), dp(16), dp(10));
        bottomPanel.setBackground(new GradientDrawable(
                GradientDrawable.Orientation.BOTTOM_TOP,
                new int[]{0xF2080A10, 0x00080A10}));

        timeView = text("00:00 / 00:00", 12, Color.WHITE, true);
        timeView.setPadding(dp(14), 0, dp(14), 0);
        bottomPanel.addView(timeView);

        progressBar = new SeekBar(this);
        progressBar.setMax(1000);
        progressBar.setProgressTintList(ColorStateList.valueOf(RED));
        progressBar.setProgressBackgroundTintList(ColorStateList.valueOf(0x44FFFFFF));
        GradientDrawable thumb = round(RED, dp(9));
        thumb.setStroke(dp(3), Color.WHITE);
        thumb.setSize(dp(16), dp(16));
        progressBar.setThumb(thumb);
        bottomPanel.addView(progressBar, new LinearLayout.LayoutParams(-1, dp(32)));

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
            int mode = playerView.getResizeMode();
            if (mode == AspectRatioFrameLayout.RESIZE_MODE_FIT) {
                playerView.setResizeMode(AspectRatioFrameLayout.RESIZE_MODE_ZOOM);
                hint("تكبير");
            } else if (mode == AspectRatioFrameLayout.RESIZE_MODE_ZOOM) {
                playerView.setResizeMode(AspectRatioFrameLayout.RESIZE_MODE_FILL);
                hint("ملء الشاشة");
            } else {
                playerView.setResizeMode(AspectRatioFrameLayout.RESIZE_MODE_FIT);
                hint("الحجم الأصلي");
            }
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
        FrameLayout box = iconBox(forward ? I_FORWARD : I_BACK, Color.WHITE);
        box.setPadding(dp(10), dp(10), dp(10), dp(10));
        return box;
    }

    private GradientDrawable glass(int radius) {
        GradientDrawable shape = round(0x66000000, radius);
        shape.setStroke(dp(1), 0x33FFFFFF);
        return shape;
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
        TextView all = text("⬇ تنزيل الموسم", 12, Color.WHITE, true);
        all.setPadding(dp(12), 0, dp(12), 0);
        all.setFocusable(true);
        all.setOnClickListener(v -> {
            List<JSONObject> list = seasonMap.get(shownSeason);
            if (list != null) SeriesDownload.start(this, seriesName(), list);
        });
        if (!MainActivity.isTv(this)) header.addView(all, new LinearLayout.LayoutParams(-2, dp(34)));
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
        shownSeason = season;

        List<JSONObject> list = seasonMap.get(season);
        if (list == null) return;

        sheetTitle.setText("الحلقات  •  الموسم " + season);

        for (JSONObject item : list) {
            if (item.optString("title").contains("NaN")) continue;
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

            FrameLayout frame = new FrameLayout(this);
            frame.addView(image, new FrameLayout.LayoutParams(-1, -1));
            card.addView(frame, new LinearLayout.LayoutParams(dp(164), dp(96)));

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
                    Runnable play = () -> {
                        closeEpisodeSheet();
                        playEpisode(url, title);
                        showControls(true);
                    };
                    // التلفزيون يبقى كما كان: تشغيل مباشر
                    if (MainActivity.isTv(this)) {
                        play.run();
                        return;
                    }
                    View open = frame.findViewWithTag("choices");
                    if (open != null) {
                        frame.removeView(open);
                        return;
                    }
                    for (int i = 0; i < episodeCards.getChildCount(); i++) {
                        View other = episodeCards.getChildAt(i).findViewWithTag("choices");
                        if (other != null) ((FrameLayout) other.getParent()).removeView(other);
                    }
                    LinearLayout choices = new LinearLayout(this);
                    choices.setTag("choices");
                    choices.setGravity(Gravity.CENTER);
                    choices.setBackground(round(0xB30B0B0F, dp(9)));
                    ImageView start = Icons.button(this, Icons.PLAY, Ui.RED, 46);
                    start.setContentDescription("تشغيل");
                    start.setOnClickListener(x -> play.run());
                    ImageView save = Icons.button(this, Icons.DOWNLOAD, 0x55FFFFFF, 46);
                    save.setContentDescription("تحميل");
                    save.setOnClickListener(x -> {
                        frame.removeView(choices);
                        SeriesDownload.start(this, seriesName(),
                                java.util.Collections.singletonList(item));
                    });
                    LinearLayout.LayoutParams each = new LinearLayout.LayoutParams(dp(46), dp(46));
                    each.setMargins(dp(10), 0, dp(10), 0);
                    choices.addView(start, each);
                    choices.addView(save, new LinearLayout.LayoutParams(each));
                    frame.addView(choices, new FrameLayout.LayoutParams(-1, -1));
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

        int selected = 0;
        for (int i = 1; i < labels.size(); i++) {
            TrackSelectionOverride override = player.getTrackSelectionParameters()
                    .overrides.get(groups.get(i).getMediaTrackGroup());
            if (override != null && override.trackIndices.contains(indices.get(i))) selected = i;
        }
        labels.set(0, "تلقائي");
        QualityPicker.choose(this, "جودة المشاهدة", labels, selected, which -> {
            TrackSelectionParameters.Builder builder = player.getTrackSelectionParameters()
                    .buildUpon()
                    .clearOverridesOfType(C.TRACK_TYPE_VIDEO)
                    .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, false);
            if (which > 0) {
                builder.setOverrideForType(new TrackSelectionOverride(
                        groups.get(which).getMediaTrackGroup(), indices.get(which)));
            }
            player.setTrackSelectionParameters(builder.build());
            resetHideTimer();
        });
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

        AlertDialog dialog = new AlertDialog.Builder(this, R.style.CinemaDialog).create();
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
        new AlertDialog.Builder(this, R.style.CinemaDialog)
                .setTitle(titleText)
                .setMessage(message)
                .setPositiveButton("حسناً", (d, w) -> resetHideTimer())
                .show();
    }

    private String qualityName(int height) {
        return QualityPicker.qualityName(height);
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
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, dp(40), 1);
        p.setMargins(dp(4), 0, dp(4), 0);
        parent.addView(action, p);
    }

    private LinearLayout bottomButton(int iconType, String label) {
        LinearLayout box = new LinearLayout(this);
        box.setGravity(Gravity.CENTER);
        box.setBackground(glass(dp(20)));

        IconView icon = new IconView(this, iconType, 0xFFFF4050);
        TextView caption = text(label, 12, Color.WHITE, true);
        caption.setGravity(Gravity.CENTER);
        caption.setPadding(dp(6), 0, dp(6), 0);

        box.addView(icon, new LinearLayout.LayoutParams(dp(20), dp(20)));
        box.addView(caption, new LinearLayout.LayoutParams(-2, -2));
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
                || isInside(skipButton, x, y)
                || isInside(nextButton, x, y)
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

        if (action == MotionEvent.ACTION_DOWN) {
            dragging = false;
            canGesture = !locked && player != null && !outsideSheetGesture
                    && episodeSheet.getVisibility() != View.VISIBLE
                    && !isInsideControls(event.getX(), event.getY())
                    // أطراف الشاشة محجوزة لإيماءات النظام
                    && event.getY() > dp(40) && event.getY() < root.getHeight() - dp(40);
            startVolume = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC);
            float current = getWindow().getAttributes().screenBrightness;
            startBrightness = current < 0 ? 0.5f : current;
        }

        if (action == MotionEvent.ACTION_MOVE && canGesture) {
            float up = touchDownY - event.getY();
            if (!dragging && Math.abs(up) > dp(24)
                    && Math.abs(up) > 2 * Math.abs(event.getX() - touchDownX)) {
                dragging = true;
            }
            if (dragging) {
                float change = up / root.getHeight();
                if (touchDownX > root.getWidth() / 2f) {
                    int max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
                    int value = Math.max(0, Math.min(max, Math.round(startVolume + change * max * 1.4f)));
                    audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, value, 0);
                    hint("الصوت " + (value * 100 / max) + "%");
                } else {
                    float value = Math.max(0.01f, Math.min(1f, startBrightness + change * 1.4f));
                    WindowManager.LayoutParams params = getWindow().getAttributes();
                    params.screenBrightness = value;
                    getWindow().setAttributes(params);
                    hint("الإضاءة " + Math.round(value * 100) + "%");
                }
                return true;
            }
        }

        if (action == MotionEvent.ACTION_UP && dragging) {
            dragging = false;
            return true;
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
                long now = System.currentTimeMillis();
                boolean twice = now - lastTap < 300;
                lastTap = twice ? 0 : now;
                showControls(topBar.getVisibility() != View.VISIBLE);
                // نقرتان: اليمين يرجّع واليسار يقدّم
                if (twice && player != null) {
                    boolean forward = event.getX() < root.getWidth() / 2f;
                    seek(forward ? 10000 : -10000);
                    hint(forward ? "+10 ثوانٍ" : "-10 ثوانٍ");
                }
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

    private int ticks;

    private void savePosition() {
        savePosition(true);
    }

    // سجل "متابعة المشاهدة" للتلفزيون
    private void remember(String url, boolean finished) {
        try {
            android.content.SharedPreferences saved = getSharedPreferences("tvhistory", MODE_PRIVATE);
            JSONArray old = new JSONArray(saved.getString("items", "[]"));
            String playlist = getIntent().getStringExtra("playlist");
            String poster = getIntent().getStringExtra("poster");
            boolean series = playlist != null && playlist.length() > 2;
            String key = series && poster != null ? poster : url;
            JSONArray list = new JSONArray();
            if (!finished || series) {
                list.put(new JSONObject().put("key", key).put("url", url).put("title", currentTitle)
                        .put("poster", poster == null ? "" : poster)
                        .put("playlist", playlist == null ? "[]" : playlist));
            }
            for (int i = 0; i < old.length() && list.length() < 20; i++) {
                if (!old.getJSONObject(i).optString("key").equals(key)) list.put(old.getJSONObject(i));
            }
            saved.edit().putString("items", list.toString()).apply();
        } catch (Exception ignored) {
        }
    }

    private void savePosition(boolean cloud) {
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
        remember(url, finished);
        if (cloud) {
            ProgressSync.push(this, url, finished ? 0 : position,
                    finished ? 100 : (int) (position * 100 / duration));
        }
    }

    // يأخذ الموضع الأحدث من جهاز آخر
    private void syncResume(String url) {
        com.google.firebase.firestore.DocumentReference doc = ProgressSync.doc();
        if (doc == null) return;
        long start = player.getCurrentPosition();
        doc.get().addOnSuccessListener(saved -> {
            ProgressSync.pull(this, saved);
            long position = getSharedPreferences("resume", MODE_PRIVATE).getLong(url, 0);
            if (player != null && position > 0 && Math.abs(position - start) > 5000
                    && Math.abs(player.getCurrentPosition() - start) < 15000) {
                player.seekTo(position);
            }
        });
    }

    private static java.lang.ref.WeakReference<PlayerActivity> last;

    @Override
    protected void onUserLeaveHint() {
        super.onUserLeaveHint();
        if (android.os.Build.VERSION.SDK_INT >= 26 && player != null && player.isPlaying()
                && !MainActivity.isTv(this) && getPackageManager().hasSystemFeature(
                        android.content.pm.PackageManager.FEATURE_PICTURE_IN_PICTURE)) {
            try {
                enterPictureInPictureMode(new android.app.PictureInPictureParams.Builder()
                        .setAspectRatio(new android.util.Rational(16, 9)).build());
            } catch (IllegalStateException ignored) {
            }
        }
    }

    @Override
    public void onPictureInPictureModeChanged(boolean pip, android.content.res.Configuration config) {
        super.onPictureInPictureModeChanged(pip, config);
        if (pip) {
            showControls(false);
            lockLayer.setAlpha(0f);
        } else {
            lockLayer.setAlpha(1f);
            showControls(!locked);
        }
    }

    // أزرار الريموت في التلفزيون فقط
    private boolean tvReady;

    @Override
    public boolean dispatchKeyEvent(android.view.KeyEvent event) {
        if (!MainActivity.isTv(this) || player == null || locked) {
            return super.dispatchKeyEvent(event);
        }
        // قائمة الحلقات تتحرك بالأسهم، و"رجوع" يغلقها
        if (episodeSheet.getVisibility() == View.VISIBLE) {
            if (event.getKeyCode() == android.view.KeyEvent.KEYCODE_BACK) {
                if (event.getAction() == android.view.KeyEvent.ACTION_UP) closeEpisodeSheet();
                return true;
            }
            View current = getCurrentFocus();
            if (current == null || !inside(current, episodeSheet)) {
                if (event.getAction() == android.view.KeyEvent.ACTION_DOWN) focusEpisodes();
                return true;
            }
            boolean handled = super.dispatchKeyEvent(event);
            episodeSheet.post(this::focusEpisodes);
            return handled;
        }
        if (!tvReady) {
            tvReady = true;
            progressBar.setFocusable(false);
            progressBar.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
            highlight(topBar);
            highlight(centerControls);
            highlight(bottomPanel);
        }
        int key = event.getKeyCode();
        boolean down = event.getAction() == android.view.KeyEvent.ACTION_DOWN;
        View focus = getCurrentFocus();
        // هل المستخدم يتنقل بين الأزرار؟
        boolean browsing = bottomPanel.getVisibility() == View.VISIBLE
                && focus != null && focus.isShown()
                && (inside(focus, topBar) || inside(focus, centerControls) || inside(focus, bottomPanel));
        boolean media = key == android.view.KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE;
        boolean ok = key == android.view.KeyEvent.KEYCODE_DPAD_CENTER || key == android.view.KeyEvent.KEYCODE_ENTER;
        boolean left = key == android.view.KeyEvent.KEYCODE_DPAD_LEFT;
        boolean right = key == android.view.KeyEvent.KEYCODE_DPAD_RIGHT;
        boolean vertical = key == android.view.KeyEvent.KEYCODE_DPAD_UP || key == android.view.KeyEvent.KEYCODE_DPAD_DOWN;
        if (!media && (browsing || !(ok || left || right || vertical))) {
            if (browsing) resetHideTimer();
            boolean handled = super.dispatchKeyEvent(event);
            // إذا فتح زر "الحلقات" القائمة ننقل التحديد إليها
            episodeSheet.post(this::focusEpisodes);
            return handled;
        }
        if (!down) return true;
        if (vertical) {
            showControls(true);
            android.view.ViewGroup target = key == android.view.KeyEvent.KEYCODE_DPAD_DOWN ? bottomPanel : centerControls;
            target.requestFocus();
        } else if (left || right) {
            // اليسار يقدّم واليمين يرجّع
            seek(left ? 10000 : -10000);
            showControls(true);
        } else {
            if (player.getPlayWhenReady()) player.pause();
            else player.play();
            showControls(true);
        }
        return true;
    }

    private void focusEpisodes() {
        if (episodeSheet.getVisibility() != View.VISIBLE) return;
        highlight(episodeSheet);
        View current = getCurrentFocus();
        if (current == null || !inside(current, episodeSheet)) episodeCards.requestFocus();
    }

    private boolean inside(View child, View parent) {
        for (android.view.ViewParent p = child.getParent(); p != null; p = p.getParent()) {
            if (p == parent) return true;
        }
        return false;
    }

    private void highlight(View view) {
        if (view.isClickable() && view != progressBar) {
            view.setFocusable(true);
            view.setOnFocusChangeListener((v, focused) -> {
                GradientDrawable ring = round(Color.TRANSPARENT, dp(22));
                ring.setStroke(dp(3), Color.WHITE);
                v.setForeground(focused ? ring : null);
                v.animate().scaleX(focused ? 1.1f : 1f).scaleY(focused ? 1.1f : 1f).setDuration(120);
            });
        } else if (view instanceof android.view.ViewGroup) {
            android.view.ViewGroup group = (android.view.ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) highlight(group.getChildAt(i));
        }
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
                    paint.setStyle(Paint.Style.FILL_AND_STROKE);
                    paint.setStrokeWidth(5f);
                    path(canvas, 17, 11, 17, 37, 38, 24, 17, 11);
                    break;

                case I_PAUSE:
                    paint.setStyle(Paint.Style.FILL);
                    canvas.drawRoundRect(12, 9, 20, 39, 4, 4, paint);
                    canvas.drawRoundRect(28, 9, 36, 39, 4, 4, paint);
                    break;

                case I_BACK:
                case I_FORWARD:
                    boolean next = iconType == I_FORWARD;
                    arc(canvas, 6, 7, 42, 43, next ? -30 : -90, 300);
                    if (next) path(canvas, 19, 2, 25, 7, 19, 12);
                    else path(canvas, 29, 2, 23, 7, 29, 12);
                    paint.setStyle(Paint.Style.FILL);
                    paint.setTextSize(14);
                    paint.setFakeBoldText(true);
                    paint.setTextAlign(Paint.Align.CENTER);
                    canvas.drawText("10", 24, 30, paint);
                    break;

                case I_LOCK:
                case I_UNLOCK:
                    canvas.drawRoundRect(10, 21, 38, 43, 7, 7, paint);
                    arc(canvas, 15, 6, 33, 26, 180, 180);
                    line(canvas, 15, 16, 15, 21);
                    if (iconType == I_LOCK) line(canvas, 33, 16, 33, 21);
                    canvas.drawCircle(24, 30, 2.5f, paint);
                    line(canvas, 24, 32, 24, 36);
                    break;

                case I_VOLUME:
                    paint.setStyle(Paint.Style.FILL_AND_STROKE);
                    path(canvas, 6, 18, 13, 18, 23, 9, 23, 39, 13, 30, 6, 30, 6, 18);
                    paint.setStyle(Paint.Style.STROKE);
                    arc(canvas, 18, 14, 36, 34, -55, 110);
                    arc(canvas, 14, 6, 44, 42, -55, 110);
                    break;

                case I_SETTINGS:
                    line(canvas, 6, 12, 42, 12);
                    line(canvas, 6, 24, 42, 24);
                    line(canvas, 6, 36, 42, 36);
                    paint.setStyle(Paint.Style.FILL);
                    canvas.drawCircle(30, 12, 5.5f, paint);
                    canvas.drawCircle(16, 24, 5.5f, paint);
                    canvas.drawCircle(32, 36, 5.5f, paint);
                    break;

                case I_EPISODES:
                    canvas.drawRoundRect(6, 16, 42, 43, 7, 7, paint);
                    line(canvas, 11, 10, 37, 10);
                    line(canvas, 16, 4, 32, 4);
                    paint.setStyle(Paint.Style.FILL_AND_STROKE);
                    path(canvas, 20, 24, 20, 35, 30, 29.5f, 20, 24);
                    break;

                case I_FULLSCREEN:
                    path(canvas, 7, 17, 7, 7, 17, 7);
                    path(canvas, 31, 7, 41, 7, 41, 17);
                    path(canvas, 41, 31, 41, 41, 31, 41);
                    path(canvas, 17, 41, 7, 41, 7, 31);
                    break;

                case I_CLOSE:
                    line(canvas, 12, 12, 36, 36);
                    line(canvas, 36, 12, 12, 36);
                    break;
            }

            canvas.restore();
        }
    }
}

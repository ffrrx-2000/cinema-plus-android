
package com.cinemaplus.app;

import android.app.Activity;
import android.os.Bundle;
import android.webkit.*;
import android.net.Uri;
import android.content.Intent;
import android.graphics.Color;
import android.view.WindowManager;
import android.view.View;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.os.Handler;
import android.os.Looper;
import android.content.res.ColorStateList;
import android.graphics.drawable.GradientDrawable;

public class MainActivity extends Activity {

    private WebView webView;

    private static final String LIVE_SITE =
            "https://ffrrx-2000.github.io/cinema-plas-bot/";

    // شاشة البداية
    private static final int SPLASH_COLOR = Color.rgb(20, 23, 54);
    private final Handler handler = new Handler(Looper.getMainLooper());
    private FrameLayout splash;
    private ProgressBar spinner;
    private TextView retry;
    private boolean loadFailed;
    private int checks;

    private void createSplash(FrameLayout root) {
        float density = getResources().getDisplayMetrics().density;
        int width = getResources().getDisplayMetrics().widthPixels;

        splash = new FrameLayout(this);
        splash.setBackgroundColor(SPLASH_COLOR);
        splash.setClickable(true);

        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.cinema_logo);
        splash.addView(logo, new FrameLayout.LayoutParams(width, width, Gravity.CENTER));

        // دمج أطراف الصورة مع الخلفية
        int clear = SPLASH_COLOR & 0x00FFFFFF;
        GradientDrawable fade = new GradientDrawable();
        fade.setGradientType(GradientDrawable.RADIAL_GRADIENT);
        fade.setGradientRadius(width / 2f);
        fade.setColors(new int[]{clear, clear, clear, SPLASH_COLOR});
        View edges = new View(this);
        edges.setBackground(fade);
        splash.addView(edges, new FrameLayout.LayoutParams(width, width, Gravity.CENTER));

        int size = (int) (42 * density);
        FrameLayout.LayoutParams bottom = new FrameLayout.LayoutParams(
                size, size, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        bottom.bottomMargin = (int) (90 * density);
        spinner = new ProgressBar(this);
        spinner.setIndeterminateTintList(ColorStateList.valueOf(Color.rgb(229, 9, 20)));
        splash.addView(spinner, bottom);

        retry = new TextView(this);
        retry.setText("لا يوجد اتصال. اضغط للمحاولة مرة أخرى");
        retry.setTextColor(Color.WHITE);
        retry.setTextSize(16);
        retry.setGravity(Gravity.CENTER);
        retry.setVisibility(View.GONE);
        FrameLayout.LayoutParams message = new FrameLayout.LayoutParams(
                -1, (int) (60 * density), Gravity.BOTTOM);
        message.bottomMargin = (int) (80 * density);
        splash.addView(retry, message);

        retry.setOnClickListener(v -> {
            loadFailed = false;
            retry.setVisibility(View.GONE);
            spinner.setVisibility(View.VISIBLE);
            webView.loadUrl(LIVE_SITE + getIntent().getStringExtra("web"));
            waitForContent();
        });

        root.addView(splash, new FrameLayout.LayoutParams(-1, -1));
    }

    // تفحص كل ربع ثانية هل ظهرت بطاقات الأفلام
    private void waitForContent() {
        handler.removeCallbacksAndMessages(null);
        checks = 0;
        handler.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (webView == null || splash == null || loadFailed) return;
                // بعد 15 ثانية تقريباً تفتح الصفحة في كل الأحوال
                if (++checks > 60) {
                    hideSplash();
                    return;
                }
                final Runnable again = this;
                webView.evaluateJavascript(
                        "document.querySelector('.card-wrapper')!==null", found -> {
                            if (splash == null || loadFailed) return;
                            if ("true".equals(found)) hideSplash();
                            else handler.postDelayed(again, 250);
                        });
            }
        }, 1200);
    }

    private void hideSplash() {
        if (splash == null) return;
        final View old = splash;
        splash = null;
        old.animate().alpha(0f).setDuration(350).withEndAction(() -> old.setVisibility(View.GONE));
    }

    private static final String ACCOUNT_HOOK =
            "window.openAccountPanel=function(){"
            + "function g(k){return JSON.parse(localStorage.getItem(k)||'[]');}"
            + "window.CinemaNative.openAccount(JSON.stringify({favorites:g('favorites'),"
            + "watchLater:g('watchLater'),watchHistory:g('watchHistory')}));};";

    // بعض الشاشات لا تعرّف نفسها كتلفزيون، لذلك نفحص أكثر من علامة
    static boolean isTv(android.content.Context context) {
        int type = context.getResources().getConfiguration().uiMode
                & android.content.res.Configuration.UI_MODE_TYPE_MASK;
        android.content.pm.PackageManager device = context.getPackageManager();
        // إذا عُرف الجهاز مرة كتلفزيون يبقى كذلك
        if (context.getSharedPreferences("device", MODE_PRIVATE).getBoolean("tv", false)) return true;
        boolean remoteOnly = context.getResources().getConfiguration().touchscreen
                == android.content.res.Configuration.TOUCHSCREEN_NOTOUCH;
        return remoteOnly || type == android.content.res.Configuration.UI_MODE_TYPE_TELEVISION
                || device.hasSystemFeature("android.hardware.type.television")
                || device.hasSystemFeature("amazon.hardware.fire_tv")
                || device.hasSystemFeature("android.software.leanback")
                || !device.hasSystemFeature("android.hardware.touchscreen");
    }

    public class PlayerBridge {
        @JavascriptInterface
        public void openAccount(String library) {
            runOnUiThread(() -> startActivityForResult(
                    new Intent(MainActivity.this, AccountActivity.class)
                            .putExtra("library", library), 1));
        }

        @JavascriptInterface
        public void play(String url, String title, String poster, String playlistJson) {
            runOnUiThread(() -> {
                if (url == null || url.trim().isEmpty()) return;

                Intent intent = new Intent(MainActivity.this, PlayerActivity.class);
                intent.putExtra("url", url);
                intent.putExtra("title", title == null ? "Cinema Plus" : title);
                intent.putExtra("poster", poster == null ? "" : poster);
                intent.putExtra("playlist", playlistJson == null ? "[]" : playlistJson);
                intent.putExtra("series", webView == null ? "" : webView.getTitle());

                startActivity(intent);
                overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
            });
        }
    }

    @Override
    public void onCreate(Bundle state) {
        super.onCreate(state);

        // على التلفزيون نفتح واجهة التلفزيون
        if (isTv(this)) {
            startActivity(new Intent(this, TvHomeActivity.class));
            finish();
            return;
        }

        String web = getIntent().getStringExtra("web");
        if (web == null) {
            startActivity(new Intent(this, PhoneHomeActivity.class));
            finish();
            return;
        }

        getWindow().setStatusBarColor(Color.rgb(8, 10, 16));
        getWindow().setNavigationBarColor(Color.rgb(8, 10, 16));
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        webView = new WebView(this);
        webView.setBackgroundColor(Color.rgb(8, 10, 16));

        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setDatabaseEnabled(true);
        settings.setMediaPlaybackRequiresUserGesture(false);
        settings.setAllowFileAccess(true);
        settings.setAllowContentAccess(true);
        settings.setLoadsImagesAutomatically(true);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE);

        webView.addJavascriptInterface(new PlayerBridge(), "CinemaNative");

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageFinished(WebView view, String url) {
                super.onPageFinished(view, url);
                if (!loadFailed) hideSplash();
                if (url != null && url.startsWith(LIVE_SITE)) {
                    installNativePlayerHook(view);
                    // زر الحساب يفتح الصفحة الأصلية
                    view.evaluateJavascript(ACCOUNT_HOOK, null);
                }
            }

            @Override
            public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                if (splash != null && request.isForMainFrame()) {
                    loadFailed = true;
                    spinner.setVisibility(View.GONE);
                    retry.setVisibility(View.VISIBLE);
                }
            }

            // "الرئيسية" في الموقع تفتح الواجهة الأصلية
            @Override
            public void doUpdateVisitedHistory(WebView view, String url, boolean reload) {
                super.doUpdateVisitedHistory(view, url, reload);
                String page = url.split("[?#]")[0];
                if (page.equals(LIVE_SITE) || page.equals(LIVE_SITE + "index.html")) {
                    Ui.open(MainActivity.this, Ui.HOME);
                }
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri uri = request.getUrl();
                String scheme = uri.getScheme() == null ? "" : uri.getScheme();

                // زر "حسابي" في الشريط السفلي
                if ("go:1460".equals(uri.toString())) {
                    view.evaluateJavascript(ACCOUNT_HOOK + "window.openAccountPanel();", null);
                    return true;
                }

                // صفحة تفاصيل الفيلم الأصلية
                if (uri.toString().startsWith(LIVE_SITE + "movie.html")) {
                    String id = uri.getQueryParameter("tmdb");
                    if (id != null && id.matches("\\d+")) {
                        startActivityForResult(
                                new Intent(MainActivity.this, MovieDetailsActivity.class)
                                        .putExtra("tmdb", id)
                                        .putExtra("mux", uri.getQueryParameter("mux")), 1);
                        return true;
                    }
                }

                return !(scheme.equals("http") ||
                        scheme.equals("https") ||
                        scheme.equals("file"));
            }
        });

        FrameLayout root = new FrameLayout(this);
        root.addView(webView, new FrameLayout.LayoutParams(-1, -1));
        createSplash(root);
        setContentView(root);
        webView.loadUrl(LIVE_SITE + web);
        waitForContent();
    }

    private void installNativePlayerHook(WebView view) {

        String js =
            "(function(){"
          + "if(window.__cinemaNativeHook)return;"
          + "window.__cinemaNativeHook=true;"

          + "function muxUrl(value){"
          + "if(!value)return '';"
          + "value=String(value).trim();"
          + "if(/^https?:\\/\\//i.test(value))return value;"
          + "value=value.replace(/^\\/+|\\/+$/g,'');"
          + "if(value.indexOf('.m3u8')!==-1)return 'https://stream.mux.com/'+value;"
          + "return 'https://stream.mux.com/'+value+'.m3u8';"
          + "}"

          + "function getPoster(){"
          + "var v=document.querySelector('#videoPlayer');"
          + "if(v&&v.poster)return v.poster;"
          + "var m=document.querySelector('meta[property=\"og:image\"]');"
          + "if(m&&m.content)return m.content;"
          + "return '';"
          + "}"

          + "window.__cinemaEpisodePosters={};"
          + "window.__cinemaAllSeasonData={};"
          + "window.__cinemaPendingEpisodePoster='';"

          // التقاط الصور من عناصر الحلقات التي تنشئها صفحة المسلسل
          + "if(typeof window.createEpisodeElement==='function'&&!window.__cinemaCreatorWrapped){"
          + "var oldCreate=window.createEpisodeElement;"
          + "window.createEpisodeElement=function(ep,season){"
          + "var el=oldCreate.apply(this,arguments);"
          + "try{"
          + "var im=el.querySelector('img');"
          + "var key=season+'-'+ep.episode_number;"
          + "if(im)window.__cinemaEpisodePosters[key]=im.getAttribute('src')||im.src||'';"
          + "}catch(e){}"
          + "return el;"
          + "};"
          + "window.__cinemaCreatorWrapped=true;"
          + "}"

          // جلب بيانات وصور جميع المواسم عند فتح صفحة المسلسل
          + "window.__cinemaAllSeasonPromise=(async function(){"
          + "try{"
          + "if(typeof SERIES_ID==='undefined'||typeof API_KEY==='undefined')return;"
          + "var base='https://api.themoviedb.org/3/tv/'+SERIES_ID;"
          + "var detail=await fetch(base+'?api_key='+API_KEY+'&language=ar').then(r=>r.json());"
          + "if(!detail||!detail.seasons)return;"
          + "for(var s of detail.seasons){"
          + "if(!s||s.season_number<=0||!s.episode_count)continue;"
          + "try{"
          + "var data=await fetch(base+'/season/'+s.season_number+'?api_key='+API_KEY+'&language=ar').then(r=>r.json());"
          + "if(!data||!data.episodes)continue;"
          + "window.__cinemaAllSeasonData[s.season_number]=data.episodes;"
          + "data.episodes.forEach(function(ep){"
          + "if(ep.still_path){"
          + "window.__cinemaEpisodePosters[s.season_number+'-'+ep.episode_number]="
          + "'https://image.tmdb.org/t/p/w300'+ep.still_path;"
          + "}"
          + "});"
          + "}catch(e){}"
          + "}"
          + "}catch(e){}"
          + "})();"

          // قائمة الحلقات: كل موسم مع حلقاته وصوره وروابطه
          + "async function episodeList(){"
          + "try{"
          + "if(window.__cinemaAllSeasonPromise)await window.__cinemaAllSeasonPromise;"
          + "if(typeof episodeLinks==='undefined')return '[]';"
          + "var result=[];"
          + "Object.keys(episodeLinks).forEach(function(key){"
          + "var parts=key.split('-');"
          + "var season=parseInt(parts[0],10);"
          + "var number=parseInt(parts[1],10);"
          + "var ep=(window.__cinemaAllSeasonData[season]||[]).find(function(x){return x.episode_number===number;});"
          + "var poster=window.__cinemaEpisodePosters[key]||'';"
          + "result.push({"
          + "season:season,episode:number,"
          + "title:'الموسم '+season+' - الحلقة '+number,"
          + "url:muxUrl(episodeLinks[key]),"
          + "poster:poster,"
          + "available:!!(episodeLinks[key]&&episodeLinks[key]!=='#')"
          + "});"
          + "});"
          + "return JSON.stringify(result);"
          + "}catch(e){return '[]';}"
          + "}"

          // صورة الحلقة التي ضغط عليها المستخدم
          + "document.addEventListener('click',function(e){"
          + "var item=e.target.closest('.episode-item');"
          + "if(!item)return;"
          + "var im=item.querySelector('img');"
          + "if(im)window.__cinemaPendingEpisodePoster=im.currentSrc||im.src||'';"
          + "},true);"

          // اعتراض تشغيل الحلقة وفتح المشغل الأصلي للتطبيق
          + "var oldPlay=window.playEpisode;"
          + "if(typeof oldPlay==='function'){"
          + "window.playEpisode=async function(url,title){"
          + "if(!url||url==='#')return oldPlay.apply(this,arguments);"
          + "var selectedPoster=window.__cinemaPendingEpisodePoster||getPoster();"
          + "var list=await episodeList();"
          + "window.CinemaNative.play(muxUrl(url),title||document.title,selectedPoster,list);"
          + "window.__cinemaPendingEpisodePoster='';"
          + "};"
          + "}"

          // اعتراض زر تشغيل الفيلم
          + "document.addEventListener('click',function(e){"
          + "var btn=e.target.closest('#watchNowBtn');"
          + "if(!btn)return;"
          + "var params=new URLSearchParams(location.search);"
          + "var mux=params.get('mux');"
          + "if(!mux)return;"
          + "e.preventDefault();e.stopPropagation();e.stopImmediatePropagation();"
          + "var t=document.querySelector('#videoTitle')||document.querySelector('h1');"
          + "window.CinemaNative.play(muxUrl(mux),t?t.textContent.trim():document.title,getPoster(),'[]');"
          + "},true);"

          + "})();";

        view.evaluateJavascript(js, null);
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (webView != null && data != null && data.getStringExtra("js") != null) {
            webView.evaluateJavascript(data.getStringExtra("js"), null);
        }
    }

    @Override
    public void onBackPressed() {
        if (webView != null && webView.canGoBack()) {
            webView.goBack();
        } else {
            super.onBackPressed();
        }
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        if (webView != null) {
            webView.loadUrl("about:blank");
            webView.destroy();
            webView = null;
        }
        super.onDestroy();
    }
}

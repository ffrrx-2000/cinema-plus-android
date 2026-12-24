
package com.cinemaplus.app;

import android.app.Activity;
import android.os.Bundle;
import android.webkit.*;
import android.net.Uri;
import android.content.Intent;
import android.graphics.Color;
import android.view.WindowManager;

public class MainActivity extends Activity {

    private WebView webView;

    private static final String LIVE_SITE =
            "https://ffrrx-2000.github.io/cinema-plas-bot/";

    public class PlayerBridge {
        @JavascriptInterface
        public void play(String url, String title, String poster, String playlistJson) {
            runOnUiThread(() -> {
                if (url == null || url.trim().isEmpty()) return;

                Intent intent = new Intent(MainActivity.this, PlayerActivity.class);
                intent.putExtra("url", url);
                intent.putExtra("title", title == null ? "Cinema Plus" : title);
                intent.putExtra("poster", poster == null ? "" : poster);
                intent.putExtra("playlist", playlistJson == null ? "[]" : playlistJson);

                startActivity(intent);
                overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
            });
        }
    }

    @Override
    public void onCreate(Bundle state) {
        super.onCreate(state);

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
                if (url != null && url.startsWith(LIVE_SITE)) {
                    installNativePlayerHook(view);
                }
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri uri = request.getUrl();
                if (!request.isForMainFrame()) return false;
                if (openNativeMovie(uri)) return true;
                String scheme = uri.getScheme() == null ? "" : uri.getScheme();
                return !(scheme.equals("http") || scheme.equals("https") || scheme.equals("file"));
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, String url) {
                Uri uri = Uri.parse(url);
                if (openNativeMovie(uri)) return true;
                String scheme = uri.getScheme() == null ? "" : uri.getScheme();
                return !(scheme.equals("http") || scheme.equals("https") || scheme.equals("file"));
            }
        });

        setContentView(webView);
        webView.loadUrl(LIVE_SITE);
    }


    private boolean openNativeMovie(Uri uri) {
        if (uri == null) return false;
        String scheme = uri.getScheme() == null ? "" : uri.getScheme();
        String movieId = null;
        String muxId = uri.getQueryParameter("mux");

        // Existing recommendation links use go:TMDB_ID.
        if ("go".equalsIgnoreCase(scheme)) {
            movieId = uri.getSchemeSpecificPart();
            if (movieId != null) movieId = movieId.replaceAll("[^0-9]", "");
        } else {
            String path = uri.getPath() == null ? "" : uri.getPath();
            if (path.endsWith("/movie.html") || path.equals("movie.html")) {
                movieId = uri.getQueryParameter("tmdb");
            }
        }

        if (movieId == null || movieId.trim().isEmpty()) return false;
        Intent intent = new Intent(MainActivity.this, MovieDetailsActivity.class);
        intent.putExtra("tmdb", movieId);
        intent.putExtra("mux", muxId);
        startActivity(intent);
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
        return true;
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
    public void onBackPressed() {
        if (webView != null && webView.canGoBack()) {
            webView.goBack();
        } else {
            super.onBackPressed();
        }
    }

    @Override
    protected void onDestroy() {
        if (webView != null) {
            webView.loadUrl("about:blank");
            webView.destroy();
            webView = null;
        }
        super.onDestroy();
    }
}

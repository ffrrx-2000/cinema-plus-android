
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
        public void play(
                String url,
                String title,
                String poster,
                String playlistJson
        ) {
            runOnUiThread(() -> {

                if (url == null || url.trim().isEmpty()) {
                    return;
                }

                Intent intent = new Intent(
                        MainActivity.this,
                        PlayerActivity.class
                );

                intent.putExtra("url", url);
                intent.putExtra(
                        "title",
                        title == null ? "Cinema Plus" : title
                );
                intent.putExtra(
                        "poster",
                        poster == null ? "" : poster
                );
                intent.putExtra(
                        "playlist",
                        playlistJson == null ? "[]" : playlistJson
                );

                startActivity(intent);

                overridePendingTransition(
                        android.R.anim.fade_in,
                        android.R.anim.fade_out
                );
            });
        }
    }

    @Override
    public void onCreate(Bundle state) {
        super.onCreate(state);

        getWindow().setStatusBarColor(Color.rgb(8, 10, 16));
        getWindow().setNavigationBarColor(Color.rgb(8, 10, 16));

        getWindow().addFlags(
                WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
        );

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

        settings.setMixedContentMode(
                WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
        );

        webView.addJavascriptInterface(
                new PlayerBridge(),
                "CinemaNative"
        );

        webView.setWebViewClient(new WebViewClient() {

            @Override
            public void onPageFinished(WebView view, String url) {
                super.onPageFinished(view, url);

                if (url != null && url.startsWith(LIVE_SITE)) {
                    installNativePlayerHook(view);
                }
            }

            @Override
            public boolean shouldOverrideUrlLoading(
                    WebView view,
                    WebResourceRequest request
            ) {
                Uri uri = request.getUrl();

                String scheme = uri.getScheme() == null
                        ? ""
                        : uri.getScheme();

                return !(
                        scheme.equals("http") ||
                        scheme.equals("https") ||
                        scheme.equals("file")
                );
            }
        });

        setContentView(webView);
        webView.loadUrl(LIVE_SITE);
    }

    private void installNativePlayerHook(WebView view) {

        String js =
                "(function(){"

                + "if(window.__cinemaNativeHook)return;"
                + "window.__cinemaNativeHook=true;"

                // تحويل روابط Mux
                + "function muxUrl(value){"
                + "if(!value)return '';"
                + "value=String(value).trim();"
                + "if(/^https?:\\/\\//i.test(value))return value;"
                + "value=value.replace(/^\\/+|\\/+$/g,'');"
                + "if(value.indexOf('.m3u8')!==-1)"
                + "return 'https://stream.mux.com/'+value;"
                + "return 'https://stream.mux.com/'+value+'.m3u8';"
                + "}"

                // صورة الفيلم أو المسلسل
                + "function getPoster(){"
                + "var video=document.querySelector('#videoPlayer');"
                + "if(video&&video.poster)return video.poster;"

                + "var meta=document.querySelector('meta[property=\"og:image\"]');"
                + "if(meta&&meta.content)return meta.content;"

                + "var page=document.querySelector('#moviePage');"
                + "if(page){"
                + "var bg=getComputedStyle(page).backgroundImage;"
                + "var match=bg.match(/url\\([\"']?(.*?)[\"']?\\)/);"
                + "if(match)return match[1];"
                + "}"

                + "return '';"
                + "}"

                // حفظ صور الحلقات التي تُنشأ داخل صفحة المسلسل
                + "window.__cinemaEpisodePosters={};"
                + "window.__cinemaPendingEpisodePoster='';"

                + "if(typeof window.createEpisodeElement==='function'"
                + "&&!window.__cinemaEpisodeCreatorWrapped){"

                + "var originalCreate=window.createEpisodeElement;"

                + "window.createEpisodeElement=function(episode,season){"
                + "var element=originalCreate.apply(this,arguments);"

                + "try{"
                + "var image=element.querySelector('img');"
                + "var number=episode.episode_number;"
                + "var key=season+'-'+number;"

                + "if(image){"
                + "window.__cinemaEpisodePosters[key]="
                + "image.getAttribute('src')||image.src||'';"
                + "}"
                + "}catch(error){}"

                + "return element;"
                + "};"

                + "window.__cinemaEpisodeCreatorWrapped=true;"
                + "}"

                // التقاط صورة الحلقة عند الضغط عليها
                + "document.addEventListener('click',function(event){"

                + "var item=event.target.closest('.episode-item');"
                + "if(!item)return;"

                + "var image=item.querySelector('img');"

                + "if(image){"
                + "window.__cinemaPendingEpisodePoster="
                + "image.currentSrc||image.src||'';"
                + "}"

                + "},true);"

                // إنشاء قائمة الحلقات للمشغل
                + "function episodeList(){"

                + "try{"

                + "if(typeof episodeLinks==='undefined')return '[]';"

                + "return JSON.stringify("
                + "Object.keys(episodeLinks)"
                + ".filter(function(key){"
                + "return episodeLinks[key]&&episodeLinks[key]!=='#';"
                + "})"

                + ".map(function(key){"

                + "var parts=key.split('-');"
                + "var poster=window.__cinemaEpisodePosters[key]||'';"

                + "return {"
                + "season:parseInt(parts[0],10),"
                + "episode:parseInt(parts[1],10),"
                + "title:'الموسم '+parts[0]+' - الحلقة '+parts[1],"
                + "url:muxUrl(episodeLinks[key]),"
                + "poster:poster"
                + "};"

                + "})"
                + ");"

                + "}catch(error){return '[]';}"
                + "}"

                // اعتراض تشغيل حلقات المسلسلات
                + "var oldPlay=window.playEpisode;"

                + "if(typeof oldPlay==='function'){"

                + "window.playEpisode=function(url,title){"

                + "if(!url||url==='#'){"
                + "return oldPlay.apply(this,arguments);"
                + "}"

                + "var selectedPoster="
                + "window.__cinemaPendingEpisodePoster||getPoster();"

                + "window.CinemaNative.play("
                + "muxUrl(url),"
                + "title||document.title,"
                + "selectedPoster,"
                + "episodeList()"
                + ");"

                + "window.__cinemaPendingEpisodePoster='';"

                + "};"
                + "}"

                // اعتراض زر تشغيل الأفلام
                + "document.addEventListener('click',function(event){"

                + "var button=event.target.closest('#watchNowBtn');"
                + "if(!button)return;"

                + "var params=new URLSearchParams(location.search);"
                + "var mux=params.get('mux');"
                + "if(!mux)return;"

                + "event.preventDefault();"
                + "event.stopPropagation();"
                + "event.stopImmediatePropagation();"

                + "var titleElement="
                + "document.querySelector('#videoTitle')||"
                + "document.querySelector('h1');"

                + "var title=titleElement"
                + "?titleElement.textContent.trim()"
                + ":document.title;"

                + "window.CinemaNative.play("
                + "muxUrl(mux),"
                + "title,"
                + "getPoster(),"
                + "'[]'"
                + ");"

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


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

        getWindow().setStatusBarColor(
                Color.rgb(8, 10, 16)
        );

        getWindow().setNavigationBarColor(
                Color.rgb(8, 10, 16)
        );

        getWindow().addFlags(
                WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
        );

        webView = new WebView(this);

        webView.setBackgroundColor(
                Color.rgb(8, 10, 16)
        );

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
            public void onPageFinished(
                    WebView view,
                    String url
            ) {
                super.onPageFinished(view, url);

                installNativePlayerHook(view);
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

                // تحويل رابط Mux إلى رابط تشغيل
                + "function muxUrl(value){"
                + "if(!value)return '';"
                + "value=String(value).trim();"
                + "if(/^https?:\\/\\//i.test(value))return value;"
                + "value=value.replace(/^\\/+|\\/+$/g,'');"
                + "if(value.indexOf('.m3u8')!==-1)"
                + "return 'https://stream.mux.com/'+value;"
                + "return 'https://stream.mux.com/'+value+'.m3u8';"
                + "}"

                // استخراج صورة الفيلم أو المسلسل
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

                // استخراج قائمة حلقات المسلسل
                + "function episodeList(){"
                + "try{"
                + "if(typeof episodeLinks==='undefined')return '[]';"
                + "return JSON.stringify("
                + "Object.keys(episodeLinks)"
                + ".filter(function(k){"
                + "return episodeLinks[k]&&episodeLinks[k]!=='#';"
                + "})"
                + ".map(function(k){"
                + "var p=k.split('-');"
                + "return {"
                + "season:parseInt(p[0],10),"
                + "episode:parseInt(p[1],10),"
                + "title:'الموسم '+p[0]+' - الحلقة '+p[1],"
                + "url:muxUrl(episodeLinks[k])"
                + "};"
                + "})"
                + ");"
                + "}catch(e){return '[]';}"
                + "}"

                // اعتراض تشغيل حلقات المسلسلات
                + "var oldPlay=window.playEpisode;"

                + "if(typeof oldPlay==='function'){"
                + "window.playEpisode=function(url,title){"

                + "if(!url||url==='#'){"
                + "return oldPlay.apply(this,arguments);"
                + "}"

                + "window.CinemaNative.play("
                + "muxUrl(url),"
                + "title||document.title,"
                + "getPoster(),"
                + "episodeList()"
                + ");"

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

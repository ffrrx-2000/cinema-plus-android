package com.cinemaplus.app;

import android.app.Activity;
import android.os.Bundle;
import android.webkit.*;
import android.net.Uri;
import android.content.Intent;
import android.graphics.Color;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;

public class MainActivity extends Activity {
    private WebView webView;
    // Public GitHub Pages content: new catalogue changes appear without rebuilding the APK.
    private static final String LIVE_SITE = "https://ffrrx-2000.github.io/cinema-plas-bot/";

    public class PlayerBridge {
        @JavascriptInterface public void play(String url, String title, String poster) {
            runOnUiThread(() -> {
                if (url == null || url.trim().isEmpty()) return;
                Intent i = new Intent(MainActivity.this, PlayerActivity.class);
                i.putExtra("url", url);
                i.putExtra("title", title == null ? "Cinema Plus" : title);
                i.putExtra("poster", poster == null ? "" : poster);
                startActivity(i);
            });
        }
    }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(Color.rgb(8,10,16));
        getWindow().setNavigationBarColor(Color.rgb(8,10,16));
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        webView = new WebView(this);
        webView.setBackgroundColor(Color.rgb(8,10,16));
        WebSettings s = webView.getSettings();
        s.setJavaScriptEnabled(true); s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true); s.setMediaPlaybackRequiresUserGesture(false);
        s.setAllowFileAccess(true); s.setAllowContentAccess(true);
        s.setLoadsImagesAutomatically(true);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE);
        webView.addJavascriptInterface(new PlayerBridge(), "CinemaNative");
        webView.setWebViewClient(new WebViewClient() {
            @Override public void onPageFinished(WebView view, String url) {
                super.onPageFinished(view, url);
                installNativePlayerHook(view);
            }
            @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri u = request.getUrl();
                String scheme = u.getScheme() == null ? "" : u.getScheme();
                return !(scheme.equals("http") || scheme.equals("https") || scheme.equals("file"));
            }
        });
        setContentView(webView);
        webView.loadUrl(LIVE_SITE);
    }

    private void installNativePlayerHook(WebView w) {
        String js = "(function(){if(window.__cinemaNativeHook)return;window.__cinemaNativeHook=true;" +
          "function poster(){var m=document.querySelector('meta[property=\\\"og:image\\\"]');return m?m.content:'';}" +
          "function muxUrl(v){if(!v)return '';v=String(v);if(v.indexOf('http')===0)return v;if(v.indexOf('.m3u8')>-1)return 'https://stream.mux.com/'+v;return 'https://stream.mux.com/'+v+'.m3u8';}" +
          "var oldPlay=window.playEpisode; if(typeof oldPlay==='function'){window.playEpisode=function(u,t){if(u==='#')return oldPlay.apply(this,arguments);window.CinemaNative.play(muxUrl(u),t||document.title,poster());};}" +
          "document.addEventListener('click',function(e){var b=e.target.closest('#watchNowBtn');if(!b)return;var q=new URLSearchParams(location.search);var mux=q.get('mux');if(mux){e.preventDefault();e.stopImmediatePropagation();var t=(document.querySelector('#videoTitle')||document.querySelector('h1'))?.textContent||document.title;window.CinemaNative.play(muxUrl(mux),t,poster());}},true);" +
          "})();";
        w.evaluateJavascript(js, null);
    }

    @Override public void onBackPressed() {
        if (webView != null && webView.canGoBack()) webView.goBack(); else super.onBackPressed();
    }
    @Override protected void onDestroy() {
        if (webView != null) { webView.loadUrl("about:blank"); webView.destroy(); }
        super.onDestroy();
    }
}

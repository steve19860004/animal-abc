package tw.local.animalabc;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.os.Bundle;
import android.speech.tts.TextToSpeech;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;

import java.util.Locale;

/** 動物小學堂：WebView 跑遊戲畫面，聲音用手機的 TextToSpeech（WebView 本身不支援網頁語音）。 */
public class MainActivity extends Activity implements TextToSpeech.OnInitListener {
    private static final String GOOGLE_TTS = "com.google.android.tts";

    private WebView web;
    private TextToSpeech tts;
    private volatile boolean ready = false;
    private boolean warnedZh = false, warnedEn = false;
    private int seq = 0;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setStatusBarColor(Color.parseColor("#FFF4C9"));

        // 有 Google 語音服務就優先用（中文台灣口音和英文都比較自然），沒有就用手機內建的
        tts = hasPackage(GOOGLE_TTS)
                ? new TextToSpeech(this, this, GOOGLE_TTS)
                : new TextToSpeech(this, this);

        web = new WebView(this);
        web.setBackgroundColor(Color.parseColor("#FFF4C9"));
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);           // 星星和收集進度存這裡
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setTextZoom(100);                     // 不跟著系統字體放大，避免版面爆掉
        web.setWebViewClient(new WebViewClient());
        web.setWebChromeClient(new WebChromeClient());
        web.addJavascriptInterface(new Bridge(), "AndroidTTS");
        web.loadUrl("file:///android_asset/index.html");
        setContentView(web);
    }

    private boolean hasPackage(String pkg) {
        try {
            getPackageManager().getPackageInfo(pkg, 0);
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    @Override
    public void onInit(int status) {
        ready = status == TextToSpeech.SUCCESS;
        if (ready) {
            tts.setPitch(1.1f);
        } else {
            runOnUiThread(() -> Toast.makeText(this, "找不到語音引擎，請安裝「Google 語音服務」", Toast.LENGTH_LONG).show());
        }
    }

    private boolean setLang(boolean zh) {
        if (zh) {
            if (tts.setLanguage(Locale.TAIWAN) >= 0) return true;
            if (tts.setLanguage(Locale.TRADITIONAL_CHINESE) >= 0) return true;
            if (tts.setLanguage(Locale.CHINESE) >= 0) return true;
            return tts.setLanguage(Locale.SIMPLIFIED_CHINESE) >= 0;
        }
        if (tts.setLanguage(Locale.US) >= 0) return true;
        return tts.setLanguage(Locale.ENGLISH) >= 0;
    }

    private void warnMissing(boolean zh) {
        if (zh ? warnedZh : warnedEn) return;
        if (zh) warnedZh = true; else warnedEn = true;
        Toast.makeText(this, "手機沒有" + (zh ? "中文" : "英文") + "語音，請到「設定 → 文字轉語音」安裝 Google 語音服務的語音資料", Toast.LENGTH_LONG).show();
        try {
            startActivity(new Intent("com.android.settings.TTS_SETTINGS"));
        } catch (Exception ignored) { }
    }

    class Bridge {
        @JavascriptInterface
        public void speak(String text, String lang, float rate, boolean flush) {
            runOnUiThread(() -> {
                if (!ready || text == null) return;
                boolean zh = lang != null && lang.startsWith("zh");
                if (!setLang(zh)) { warnMissing(zh); return; }
                tts.setSpeechRate(rate > 0 ? rate : 0.85f);
                tts.speak(text, flush ? TextToSpeech.QUEUE_FLUSH : TextToSpeech.QUEUE_ADD, null, "u" + (seq++));
            });
        }

        @JavascriptInterface
        public void stop() {
            runOnUiThread(() -> { if (ready) tts.stop(); });
        }
    }

    @Override
    public void onBackPressed() {
        // 先讓遊戲畫面處理返回（大圖 → 圖鑑 → 其他分頁 → 圖鑑），在圖鑑首頁才離開
        web.evaluateJavascript("(window.goBack&&goBack())?'1':'0'", v -> {
            if (!"\"1\"".equals(v)) MainActivity.super.onBackPressed();
        });
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (ready) tts.stop();
    }

    @Override
    protected void onDestroy() {
        if (tts != null) tts.shutdown();
        if (web != null) web.destroy();
        super.onDestroy();
    }
}

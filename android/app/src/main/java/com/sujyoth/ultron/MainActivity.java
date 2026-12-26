package com.sujyoth.ultron;

import android.graphics.Color;
import android.os.Bundle;
import android.webkit.WebSettings;
import android.webkit.WebView;
import com.getcapacitor.BridgeActivity;

public class MainActivity extends BridgeActivity {

    private NativeVoice nativeVoice;
    private NativeNotify nativeNotify;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // Classic window layout (see variables.gradle targetSdk 35 + the
        // windowOptOutEdgeToEdgeEnforcement theme flag): the system keeps the WebView
        // between the status bar, the navigation bar and the keyboard, so the dashboard
        // renders at its real size on every Android / WebView version.
        final int bg = Color.parseColor("#0a0507");
        getWindow().getDecorView().setBackgroundColor(bg);
        WebView webView = getBridge().getWebView();
        webView.setBackgroundColor(bg);
        WebSettings settings = webView.getSettings();
        settings.setForceDark(WebSettings.FORCE_DARK_OFF);
        settings.setDomStorageEnabled(true);
        settings.setJavaScriptEnabled(true);
        settings.setMediaPlaybackRequiresUserGesture(false);

        // Native voice (SpeechRecognizer + TextToSpeech) and system notifications.
        // The dashboard detects these bridges and uses them instead of the Web Speech
        // and Notification APIs, which Android WebView does not provide.
        nativeVoice = new NativeVoice(this, webView);
        nativeNotify = new NativeNotify(this, webView);
        webView.addJavascriptInterface(nativeVoice.getBridge(), "AndroidVoice");
        webView.addJavascriptInterface(nativeNotify.getBridge(), "AndroidNotify");
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (nativeVoice != null) nativeVoice.onRequestPermissionsResult(requestCode, grantResults);
        if (nativeNotify != null) nativeNotify.onRequestPermissionsResult(requestCode, grantResults);
    }

    @Override
    public void onResume() {
        super.onResume();
        if (nativeNotify != null) nativeNotify.onResume();
    }

    @Override
    public void onDestroy() {
        if (nativeVoice != null) nativeVoice.shutdown();
        super.onDestroy();
    }
}

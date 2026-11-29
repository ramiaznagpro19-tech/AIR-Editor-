package com.air.editor;

import android.os.Bundle;
import android.webkit.WebSettings;
import android.webkit.WebView;

import com.getcapacitor.BridgeActivity;

public class MainActivity extends BridgeActivity {

    @Override
    public void onCreate(Bundle savedInstanceState) {
        // plugin local : enregistrement / partage des exports
        registerPlugin(AirSaverPlugin.class);
        super.onCreate(savedInstanceState);

        WebView wv = getBridge().getWebView();
        WebSettings s = wv.getSettings();
        // lecture audio/vidéo sans geste préalable (aperçu, export image par image)
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(true);
    }
}

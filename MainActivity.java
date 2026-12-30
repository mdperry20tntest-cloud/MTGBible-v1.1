package com.tcgbible;
import android.app.Activity;
import android.content.ContentValues;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.provider.MediaStore;
import android.webkit.*;
import org.json.JSONObject;
import java.io.OutputStream;

public class MainActivity extends Activity {
    private WebView web;
    private ValueCallback<Uri[]> picker;
    private void js(String code) { web.evaluateJavascript(code, null); }
    class Bridge {
        @JavascriptInterface public void scan() { runOnUiThread(() ->
            startActivityForResult(new Intent(MainActivity.this, ScanActivity.class), 2)); }
        @JavascriptInterface public void save(String name, String text) { runOnUiThread(() -> {
            try {
                ContentValues v = new ContentValues();
                v.put(MediaStore.Downloads.DISPLAY_NAME, name);
                v.put(MediaStore.Downloads.MIME_TYPE, name.endsWith(".json") ? "application/json" : "text/csv");
                Uri u = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v);
                try (OutputStream o = getContentResolver().openOutputStream(u)) { o.write(text.getBytes("UTF-8")); }
                js("say('Saved to Downloads')");
            } catch (Exception e) { js("say('Export failed')"); }
        }); }
    }
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        web = new WebView(this);
        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setDomStorageEnabled(true);
        web.addJavascriptInterface(new Bridge(), "Android");
        web.setWebViewClient(new WebViewClient() {
            @Override public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
                if (!"tcgbible.local".equals(r.getUrl().getHost())) return null;
                try { return new WebResourceResponse("text/html", "UTF-8", getAssets().open("index.html")); }
                catch (Exception e) { return null; }
            }
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                if ("tcgbible.local".equals(r.getUrl().getHost())) return false;
                try { startActivity(new Intent(Intent.ACTION_VIEW, r.getUrl())); } catch (Exception e) { }
                return true;
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams p) {
                if (picker != null) picker.onReceiveValue(null);
                picker = cb;
                startActivityForResult(new Intent(Intent.ACTION_GET_CONTENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), 1);
                return true;
            }
        });
        setContentView(web);
        web.loadUrl("https://tcgbible.local/");
    }
    @Override protected void onActivityResult(int req, int res, Intent data) {
        if (req == 2 && res == RESULT_OK) js("scanned(" + JSONObject.quote(data.getStringExtra("set")) + "," + JSONObject.quote(data.getStringExtra("number")) + ")");
        if (req == 1 && picker != null) {
            picker.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(res, data));
            picker = null;
        }
    }
    @Override public void onBackPressed() {
        web.evaluateJavascript("back()", r -> { if (!"true".equals(r)) finish(); });
    }
}

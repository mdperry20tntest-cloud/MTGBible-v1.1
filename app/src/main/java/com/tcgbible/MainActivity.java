package com.tcgbible;
import android.Manifest;
import android.app.Activity;
import android.content.ContentValues;
import android.content.Intent;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Bundle;
import android.provider.MediaStore;
import android.util.Base64;
import android.webkit.*;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;
import org.json.JSONObject;
import java.io.OutputStream;

public class MainActivity extends Activity {
    private WebView web;
    private ValueCallback<Uri[]> picker;
    private PermissionRequest camera;
    private TextRecognizer reader;
    private void js(String code) { web.evaluateJavascript(code, null); }
    class Bridge {
        @JavascriptInterface public void ocr(String jpeg) {
            byte[] b = Base64.decode(jpeg, Base64.DEFAULT);
            reader.process(InputImage.fromBitmap(BitmapFactory.decodeByteArray(b, 0, b.length), 0))
                .addOnSuccessListener(t -> js("scanned(" + JSONObject.quote(t.getText()) + ")"))
                .addOnFailureListener(e -> js("scanned('')"));
        }
        @JavascriptInterface public void save(String name, String text) { runOnUiThread(() -> {
            try {
                ContentValues v = new ContentValues();
                v.put(MediaStore.Downloads.DISPLAY_NAME, name);
                v.put(MediaStore.Downloads.MIME_TYPE, "text/csv");
                Uri u = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v);
                try (OutputStream o = getContentResolver().openOutputStream(u)) { o.write(text.getBytes("UTF-8")); }
                js("say('Saved to Downloads')");
            } catch (Exception e) { js("say('Export failed')"); }
        }); }
    }
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        reader = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
        web = new WebView(this);
        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setDomStorageEnabled(true);
        web.getSettings().setMediaPlaybackRequiresUserGesture(false);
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
            @Override public void onPermissionRequest(PermissionRequest r) { runOnUiThread(() -> {
                camera = r;
                if (checkSelfPermission(Manifest.permission.CAMERA) == 0) allow();
                else requestPermissions(new String[]{Manifest.permission.CAMERA}, 3);
            }); }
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
    private void allow() {
        if (camera != null) camera.grant(new String[]{PermissionRequest.RESOURCE_VIDEO_CAPTURE});
        camera = null;
    }
    @Override public void onRequestPermissionsResult(int req, String[] p, int[] result) {
        if (result.length > 0 && result[0] == 0) allow();
        else if (camera != null) { camera.deny(); camera = null; }
    }
    @Override protected void onActivityResult(int req, int res, Intent data) {
        if (req == 1 && picker != null) {
            picker.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(res, data));
            picker = null;
        }
    }
    @Override public void onBackPressed() {
        web.evaluateJavascript("back()", r -> { if (!"true".equals(r)) finish(); });
    }
}

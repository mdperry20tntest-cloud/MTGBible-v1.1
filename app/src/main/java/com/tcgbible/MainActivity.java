package com.tcgbible;
import android.app.Activity;
import android.content.ContentValues;
import android.provider.MediaStore;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;
import org.json.JSONObject;
import java.io.OutputStream;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.webkit.*;
import java.util.Scanner;

public class MainActivity extends Activity {
    private WebView web;
    private ValueCallback<Uri[]> picker;
    private Uri photo;
    private void js(String code) { web.evaluateJavascript(code, null); }
    class Bridge {
        @JavascriptInterface public void scan() { runOnUiThread(() -> {
            try {
                ContentValues v = new ContentValues();
                v.put(MediaStore.Images.Media.DISPLAY_NAME, "tcg_scan.jpg");
                v.put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg");
                photo = getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v);
                startActivityForResult(new Intent(MediaStore.ACTION_IMAGE_CAPTURE).putExtra(MediaStore.EXTRA_OUTPUT, photo), 2);
            } catch (Exception e) { js("say('Could not open the camera')"); }
        }); }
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
    private void read() {
        final Uri u = photo;
        try {
            TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS).process(InputImage.fromFilePath(this, u))
                .addOnSuccessListener(t -> js("scanned(" + JSONObject.quote(t.getText()) + ")"))
                .addOnFailureListener(e -> js("say('Could not read the photo')"))
                .addOnCompleteListener(t -> getContentResolver().delete(u, null, null));
        } catch (Exception e) { js("say('Could not read the photo')"); }
    }
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        web = new WebView(this);
        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setDomStorageEnabled(true);
        web.addJavascriptInterface(new Bridge(), "Android");
        web.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                try { startActivity(new Intent(Intent.ACTION_VIEW, r.getUrl())); } catch (Exception e) { }
                return true;
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams p) {
                if (picker != null) picker.onReceiveValue(null);
                picker = cb;
                Intent i = new Intent(Intent.ACTION_GET_CONTENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
                startActivityForResult(i, 1);
                return true;
            }
        });
        setContentView(web);
        try (Scanner s = new Scanner(getAssets().open("index.html"), "UTF-8")) {
            web.loadDataWithBaseURL("https://tcgbible.local/", s.useDelimiter("\\A").next(), "text/html", "UTF-8", null);
        } catch (Exception e) { throw new RuntimeException(e); }
    }
    @Override protected void onActivityResult(int req, int res, Intent data) {
        if (req == 2 && photo != null) {
            if (res == RESULT_OK) read(); else getContentResolver().delete(photo, null, null);
            photo = null;
        }
        if (req == 1 && picker != null) {
            picker.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(res, data));
            picker = null;
        }
    }
    @Override public void onBackPressed() {
        web.evaluateJavascript("back()", r -> { if (!"true".equals(r)) finish(); });
    }
}

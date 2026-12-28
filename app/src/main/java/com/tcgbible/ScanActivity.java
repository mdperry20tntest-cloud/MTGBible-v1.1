package com.tcgbible;
import android.Manifest;
import android.content.Intent;
import android.os.Bundle;
import android.util.Size;
import android.view.Gravity;
import android.view.MotionEvent;
import android.widget.*;
import androidx.activity.ComponentActivity;
import androidx.camera.core.*;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.view.PreviewView;
import com.google.common.util.concurrent.ListenableFuture;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;
import java.util.regex.*;

public class ScanActivity extends ComponentActivity {
    private static final Pattern SET = Pattern.compile("\\b([A-Z0-9]{3,4})\\b[^A-Za-z0-9\\n]{0,4}(?:EN|JA|DE|FR|IT|ES|PT)\\b");
    private static final Pattern[] NUMS = {
        Pattern.compile("\\b(0\\d{3})\\b"),
        Pattern.compile("\\b(\\d{1,4})\\s*/\\s*\\d{2,4}"),
        Pattern.compile("\\b[CURMLTSP]\\s?(?!(?:19|20)\\d\\d)(\\d{3,4})\\b")
    };
    private static String number(String text) {
        for (Pattern p : NUMS) { Matcher m = p.matcher(text); if (m.find()) return m.group(1); }
        return null;
    }
    private PreviewView view;
    private Camera camera;
    private boolean torch, done;
    private String previous = "";
    private TextRecognizer reader;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        reader = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
        FrameLayout root = new FrameLayout(this);
        view = new PreviewView(this);
        root.addView(view);
        Button light = new Button(this);
        light.setText("Torch");
        light.setOnClickListener(b -> { if (camera != null) camera.getCameraControl().enableTorch(torch = !torch); });
        root.addView(light, new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL));
        view.setOnTouchListener((v, e) -> {
            if (camera != null && e.getAction() == MotionEvent.ACTION_UP)
                camera.getCameraControl().startFocusAndMetering(new FocusMeteringAction.Builder(
                    view.getMeteringPointFactory().createPoint(e.getX(), e.getY())).build());
            return true;
        });
        setContentView(root);
        Toast.makeText(this, "Point at the bottom-left of the card. Tap to focus.", Toast.LENGTH_LONG).show();
        if (checkSelfPermission(Manifest.permission.CAMERA) == 0) start();
        else requestPermissions(new String[]{Manifest.permission.CAMERA}, 3);
    }
    @Override public void onRequestPermissionsResult(int req, String[] p, int[] result) {
        super.onRequestPermissionsResult(req, p, result);
        if (result.length > 0 && result[0] == 0) start(); else finish();
    }
    private void start() {
        ListenableFuture<ProcessCameraProvider> future = ProcessCameraProvider.getInstance(this);
        future.addListener(() -> {
            try {
                Preview preview = new Preview.Builder().build();
                preview.setSurfaceProvider(view.getSurfaceProvider());
                ImageAnalysis frames = new ImageAnalysis.Builder().setTargetResolution(new Size(1080, 1920)).build();
                frames.setAnalyzer(getMainExecutor(), this::read);
                camera = future.get().bindToLifecycle(this, CameraSelector.DEFAULT_BACK_CAMERA, preview, frames);
            } catch (Exception e) {
                Toast.makeText(this, "Camera could not start", Toast.LENGTH_LONG).show();
                finish();
            }
        }, getMainExecutor());
    }
    @androidx.annotation.OptIn(markerClass = ExperimentalGetImage.class)
    private void read(ImageProxy frame) {
        reader.process(InputImage.fromMediaImage(frame.getImage(), frame.getImageInfo().getRotationDegrees()))
            .addOnSuccessListener(t -> {
                Matcher s = SET.matcher(t.getText());
                String number = number(t.getText());
                if (done || !s.find() || number == null) return;
                String key = s.group(1) + " " + number;
                if (key.equals(previous)) {
                    done = true;
                    setResult(RESULT_OK, new Intent().putExtra("text", t.getText()));
                    finish();
                }
                previous = key;
            })
            .addOnCompleteListener(t -> frame.close());
    }
}

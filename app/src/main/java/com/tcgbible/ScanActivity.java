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
        Pattern.compile("\\b([0O][0-9O]{3})\\b"),
        Pattern.compile("\\b(\\d{1,4})\\s*/\\s*\\d{2,4}"),
        Pattern.compile("\\b[CURMLTSP]\\s?(?!(?:19|20)\\d\\d)(\\d{3,4})\\b")
    };
    private static String number(String text) {
        for (Pattern p : NUMS) {
            Matcher m = p.matcher(text);
            if (m.find()) return String.valueOf(Integer.parseInt(m.group(1).replace('O', '0')));
        }
        return null;
    }
    private final java.util.HashMap<String, Integer> seen = new java.util.HashMap<>();
    private TextView status;
    private final long started = System.currentTimeMillis();
    private PreviewView view;
    private Camera camera;
    private boolean torch, done;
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
        android.view.View guide = new android.view.View(this);
        android.graphics.drawable.GradientDrawable edge = new android.graphics.drawable.GradientDrawable();
        edge.setStroke(8, 0xFFC9A24A);
        edge.setCornerRadius(40);
        guide.setBackground(edge);
        int w = getResources().getDisplayMetrics().widthPixels * 4 / 5;
        root.addView(guide, new FrameLayout.LayoutParams(w, w * 7 / 5, Gravity.CENTER));
        status = new TextView(this);
        status.setTextColor(0xFFFFFFFF);
        status.setBackgroundColor(0xCC231A38);
        status.setTextSize(18);
        status.setGravity(Gravity.CENTER);
        status.setPadding(32, 32, 32, 32);
        status.setText("Starting camera…");
        root.addView(status, new FrameLayout.LayoutParams(-1, -2, Gravity.TOP));
        setContentView(root);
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
                camera.getCameraControl().setZoomRatio(1.4f);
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
                if (done) return;
                Matcher s = SET.matcher(t.getText());
                String set = s.find() ? s.group(1) : null, number = number(t.getText());
                if (set == null || number == null) {
                    if (set != null) status.setText("Found set " + set + ". Looking for the number…");
                    else if (number != null) status.setText("Found number " + number + ". Looking for the set code…");
                    else if (System.currentTimeMillis() - started > 8000) status.setText("Still looking. Try more light, tap to focus,\nor move a little further back.");
                    else status.setText("Scanning… fit the card inside the gold frame");
                    return;
                }
                String key = set + " #" + number;
                int votes = seen.merge(key, 1, Integer::sum);
                status.setText("Reading " + key + "… hold steady");
                if (votes >= 2) {
                    done = true;
                    status.setText("✓ Got " + key);
                    status.setBackgroundColor(0xFF2E9E4F);
                    view.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
                    new android.media.ToneGenerator(android.media.AudioManager.STREAM_MUSIC, 80).startTone(android.media.ToneGenerator.TONE_PROP_BEEP);
                    setResult(RESULT_OK, new Intent().putExtra("set", set).putExtra("number", number));
                    status.postDelayed(this::finish, 500);
                }
            })
            .addOnCompleteListener(t -> frame.close());
    }
}

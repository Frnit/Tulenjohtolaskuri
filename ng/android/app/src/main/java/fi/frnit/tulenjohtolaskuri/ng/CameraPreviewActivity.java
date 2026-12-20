package fi.frnit.tulenjohtolaskuri.ng;

import android.Manifest;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.Bundle;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewConfiguration;
import android.widget.Button;
import android.widget.EditText;
import android.text.InputFilter;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.FrameLayout;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.Camera;
import androidx.camera.core.CameraState;
import androidx.camera.core.Preview;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.view.PreviewView;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.lifecycle.Observer;

import com.google.common.util.concurrent.ListenableFuture;

import java.util.concurrent.ExecutionException;

public class CameraPreviewActivity extends AppCompatActivity {
    private PreviewView previewView;
    private TextView statusView;
    private Button retryButton;
    private ProcessCameraProvider cameraProvider;
    private Preview boundPreview;
    private Camera boundCamera;
    private Observer<CameraState> cameraStateObserver;
    private long lifecycleGeneration;
    private boolean active;
    private FrameLayout overlay;
    private View bottomControls;
    private View ringView;
    private Button edgeButton;
    private boolean controlsHidden;
    private boolean labelsVisible = true;
    private SharedPreferences overlayPrefs;
    private final java.util.List<TextView> labels = new java.util.ArrayList<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        overlayPrefs = getSharedPreferences("camera_overlay", MODE_PRIVATE);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.rgb(12, 24, 23));
        root.setPadding(dp(8), dp(8), dp(8), dp(8));

        previewView = new PreviewView(this);
        previewView.setScaleType(PreviewView.ScaleType.FIT_CENTER);
        previewView.setImplementationMode(PreviewView.ImplementationMode.PERFORMANCE);
        root.addView(previewView, new FrameLayout.LayoutParams(-1, -1));

        overlay = new FrameLayout(this);
        root.addView(overlay, new FrameLayout.LayoutParams(-1, -1));

        statusView = new TextView(this);
        statusView.setTextColor(Color.LTGRAY);
        statusView.setVisibility(View.GONE);
        statusView.setPadding(0, dp(10), 0, dp(10));
        FrameLayout.LayoutParams statusParams = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        statusParams.setMargins(dp(8), 0, dp(8), dp(58));
        root.addView(statusView, statusParams);

        LinearLayout controls = new LinearLayout(this);
        bottomControls = controls;
        controls.setOrientation(LinearLayout.HORIZONTAL);
        retryButton = new Button(this);
        retryButton.setText("Yritä uudelleen");
        retryButton.setVisibility(View.GONE);
        retryButton.setOnClickListener(view -> bindPreview());
        retryButton.setMinHeight(dp(48));
        controls.addView(retryButton, new LinearLayout.LayoutParams(0, -2, 1));
        Button close = new Button(this);
        close.setText("Sulje kamera");
        close.setOnClickListener(view -> finish());
        close.setMinHeight(dp(48));
        controls.addView(close, new LinearLayout.LayoutParams(0, -2, 1));
        root.addView(controls, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
        setContentView(root);
        statusView.setVisibility(View.GONE);
        retryButton.setVisibility(View.GONE);
        buildOverlay();

        ViewCompat.setOnApplyWindowInsetsListener(root, (view, insets) -> {
            WindowInsetsCompat bars = insets;
            int sides = WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout();
            Insets safe = bars.getInsets(sides);
            view.setPadding(Math.max(dp(16), safe.left), Math.max(dp(16), safe.top),
                    Math.max(dp(16), safe.right), Math.max(dp(16), safe.bottom));
            return insets;
        });
    }

    private void buildOverlay() {
        RingView ring = new RingView(this);
        ringView = ring;
        FrameLayout.LayoutParams ringParams = new FrameLayout.LayoutParams(dp(112), dp(112), Gravity.CENTER);
        overlay.addView(ring, ringParams);
        edgeButton = compact("AR");
        boolean left = "left".equals(getIntent().getStringExtra("handedness"));
        FrameLayout.LayoutParams menuParams = new FrameLayout.LayoutParams(dp(54), dp(48), left ? Gravity.START | Gravity.CENTER_VERTICAL : Gravity.END | Gravity.CENTER_VERTICAL);
        overlay.addView(edgeButton, menuParams);
        edgeButton.setOnClickListener(v -> showEdgeMenu(ring));
        overlay.setOnClickListener(v -> { });
        final float slop = ViewConfiguration.get(this).getScaledTouchSlop();
        overlay.setOnTouchListener(new View.OnTouchListener() {
            float downX, downY;
            public boolean onTouch(View view, MotionEvent event) {
                if (event.getAction() == MotionEvent.ACTION_DOWN) { downX = event.getX(); downY = event.getY(); return true; }
                if (event.getAction() == MotionEvent.ACTION_UP) {
                    if (controlsHidden) { restoreControls(); return true; }
                    if (Math.hypot(event.getX()-downX, event.getY()-downY) <= slop) { addLabel(null, event.getX(), event.getY()); view.performClick(); }
                    return true;
                }
                return true;
            }
        });
    }
    private void hideControls() { controlsHidden = true; edgeButton.setVisibility(View.GONE); ringView.setVisibility(View.GONE); bottomControls.setVisibility(View.GONE); for(TextView label:labels) label.setVisibility(View.GONE); }
    private void restoreControls() { controlsHidden = false; edgeButton.setVisibility(View.VISIBLE); ringView.setVisibility(View.VISIBLE); bottomControls.setVisibility(View.VISIBLE); for(TextView label:labels) label.setVisibility(labelsVisible?View.VISIBLE:View.GONE); }

    private void showEdgeMenu(RingView ring) {
        String[] options = {"Huone", "Renkaan tyyli", "Laput", "Piilota"};
        new AlertDialog.Builder(this).setTitle("AR-valikko").setItems(options, (dialog, which) -> {
            if (which == 0) {
                try { lifecycleGeneration++; unbindPreview(); android.content.Intent intent = new android.content.Intent(this, ArCoreActivity.class); intent.putExtra("handedness", getIntent().getStringExtra("handedness")); startActivity(intent); } catch (Exception e) { showError("AR-näkymä ei ole käytettävissä."); }
            } else if (which == 1) {
                showStyleDialog(ring);
            } else if (which == 2) {
                labelsVisible = !labelsVisible;
                for (TextView label : labels) label.setVisibility(labelsVisible ? View.VISIBLE : View.GONE);
            } else {
                hideControls();
            }
        }).show();
    }

    private void showStyleDialog(RingView ring) {
        LinearLayout choices = new LinearLayout(this); choices.setOrientation(LinearLayout.VERTICAL);
        Button color = compact("Väri: " + colorName());
        Button size = compact("Koko: " + overlayPrefs.getInt("size", 72) + " dp");
        Button opacity = compact("Opacity: " + overlayPrefs.getInt("opacity", 210));
        choices.addView(color); choices.addView(size); choices.addView(opacity);
        color.setOnClickListener(v -> { int c=overlayPrefs.getInt("color",Color.WHITE); overlayPrefs.edit().putInt("color",c==Color.WHITE?Color.CYAN:c==Color.CYAN?Color.YELLOW:Color.WHITE).apply(); color.setText("Väri: " + colorName()); ring.invalidate(); });
        size.setOnClickListener(v -> { int s=overlayPrefs.getInt("size",72); int next=s==56?72:s==72?96:56; overlayPrefs.edit().putInt("size",next).apply(); size.setText("Koko: " + next + " dp"); ring.invalidate(); });
        opacity.setOnClickListener(v -> { int o=overlayPrefs.getInt("opacity",210); int next=o==160?210:o==210?255:160; overlayPrefs.edit().putInt("opacity",next).apply(); opacity.setText("Peittävyys: " + Math.round(next*100f/255f) + "%"); ring.invalidate(); });
        opacity.setText("Peittävyys: " + Math.round(overlayPrefs.getInt("opacity",210)*100f/255f) + "%");
        new AlertDialog.Builder(this).setTitle("Renkaan tyyli").setView(choices).setPositiveButton("Valmis",null).show();
    }

    private String colorName() {
        int color = overlayPrefs.getInt("color", Color.WHITE);
        return color == Color.CYAN ? "syaani" : color == Color.YELLOW ? "keltainen" : "valkoinen";
    }

    private Button compact(String text) { Button b=new Button(this); b.setText(text); b.setTextSize(10); b.setMinHeight(dp(44)); b.setMinWidth(dp(44)); return b; }
    private void addLabel(TextView existing, float x, float y) {
        EditText input = new EditText(this);
        input.setHint("Esim. Ovi");
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(32)});
        if (existing != null) input.setText(existing.getText());
        new AlertDialog.Builder(this)
                .setTitle(existing == null ? "Lisää nimilappu" : "Muokkaa nimilappua")
                .setView(input)
                .setNegativeButton(existing == null ? "Peruuta" : "Poista", (dialog, which) -> {
                    if (existing != null) {
                        overlay.removeView(existing);
                        labels.remove(existing);
                    }
                })
                .setPositiveButton("Tallenna", (dialog, which) -> saveLabel(existing, input.getText().toString(), x, y))
                .show();
    }

    private void saveLabel(TextView existing, String rawText, float x, float y) {
        String text = rawText.trim();
        if (text.isEmpty()) return;
        TextView label = existing == null ? new TextView(this) : existing;
        label.setText(text);
        label.setTextColor(Color.WHITE);
        label.setBackgroundColor(0xB0000000);
        label.setPadding(dp(8), dp(4), dp(8), dp(4));
        label.setVisibility(labelsVisible ? View.VISIBLE : View.GONE);
        if (existing == null) {
            labels.add(label);
            label.setOnClickListener(view -> addLabel(label, label.getX(), label.getY()));
            label.setOnTouchListener(new LabelTouchListener());
            overlay.addView(label, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        label.post(() -> {
            label.setX(clamp(x, 0, overlay.getWidth() - label.getWidth()));
            label.setY(clamp(y, 0, overlay.getHeight() - label.getHeight()));
            label.bringToFront();
            edgeButton.bringToFront();
        });
    }

    private float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(value, Math.max(min, max)));
    }

    private class LabelTouchListener implements View.OnTouchListener {
        private float dx, dy, downX, downY;
        private boolean moved;
        private final float slop = ViewConfiguration.get(CameraPreviewActivity.this).getScaledTouchSlop();

        @Override public boolean onTouch(View view, MotionEvent event) {
            if (event.getAction() == MotionEvent.ACTION_DOWN) {
                dx = event.getRawX() - view.getX();
                dy = event.getRawY() - view.getY();
                downX = event.getRawX(); downY = event.getRawY(); moved = false;
                return true;
            }
            if (event.getAction() == MotionEvent.ACTION_MOVE) {
                if (Math.hypot(event.getRawX() - downX, event.getRawY() - downY) > slop) moved = true;
                if (moved) {
                    view.setX(clamp(event.getRawX() - dx, 0, overlay.getWidth() - view.getWidth()));
                    view.setY(clamp(event.getRawY() - dy, 0, overlay.getHeight() - view.getHeight()));
                }
                return true;
            }
            if (event.getAction() == MotionEvent.ACTION_UP) {
                if (!moved) view.performClick();
                return true;
            }
            return true;
        }
    }

    private class RingView extends View { private final Paint p=new Paint(1); RingView(android.content.Context c){super(c);setContentDescription("Keskirengas");} protected void onDraw(Canvas c){p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(dp(2));p.setColor(overlayPrefs.getInt("color",Color.WHITE));p.setAlpha(overlayPrefs.getInt("opacity",210));float r=Math.min(getWidth(),getHeight())*.5f-dp(4);r=Math.min(r,dp(overlayPrefs.getInt("size",72))/2f);c.drawCircle(getWidth()/2f,getHeight()/2f,r,p);} }

    @Override
    protected void onStart() {
        super.onStart();
        active = true;
        bindPreview();
    }

    @Override
    protected void onStop() {
        active = false;
        lifecycleGeneration++;
        unbindPreview();
        super.onStop();
    }

    private void bindPreview() {
        final long generation = ++lifecycleGeneration;
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
                != PackageManager.PERMISSION_GRANTED) {
            showError("Kameralupa ei ole käytettävissä. Sulje näkymä ja salli lupa Kamerasta.");
            return;
        }
        unbindPreview();
        final ListenableFuture<ProcessCameraProvider> future;
        try {
            future = ProcessCameraProvider.getInstance(this);
        } catch (RuntimeException exception) {
            showError("Kamerapalvelua ei voitu alustaa. Yritä uudelleen.");
            return;
        }
        future.addListener(() -> {
            if (!active || generation != lifecycleGeneration) return;
            try {
                ProcessCameraProvider provider = future.get();
                Preview preview = new Preview.Builder().build();
                preview.setSurfaceProvider(previewView.getSurfaceProvider());
                Camera camera = provider.bindToLifecycle(this, CameraSelector.DEFAULT_BACK_CAMERA, preview);
                cameraProvider = provider;
                boundPreview = preview;
                boundCamera = camera;
                cameraStateObserver = state -> {
                    if (!active || generation != lifecycleGeneration) return;
                    if (state.getType() == CameraState.Type.OPEN) {
                        clearError();
                    } else if (state.getError() != null) {
                        showError("Kameraa ei voitu avata. Tarkista lupa ja yritä uudelleen.");
                    }
                };
                camera.getCameraInfo().getCameraState().observe(this, cameraStateObserver);
            } catch (ExecutionException | InterruptedException | RuntimeException exception) {
                if (generation == lifecycleGeneration) {
                    showError("Kameraa ei voitu käynnistää. Tarkista lupa ja yritä uudelleen.");
                }
            }
        }, ContextCompat.getMainExecutor(this));
    }

    private void unbindPreview() {
        if (boundCamera != null && cameraStateObserver != null) {
            boundCamera.getCameraInfo().getCameraState().removeObserver(cameraStateObserver);
            cameraStateObserver = null;
        }
        if (cameraProvider != null && boundPreview != null) {
            cameraProvider.unbind(boundPreview);
            boundPreview = null;
        }
        boundCamera = null;
    }

    private void showError(String message) {
        statusView.setText(message);
        statusView.setVisibility(View.VISIBLE);
        retryButton.setVisibility(View.VISIBLE);
    }

    private void clearError() {
        statusView.setVisibility(View.GONE);
        retryButton.setVisibility(View.GONE);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}

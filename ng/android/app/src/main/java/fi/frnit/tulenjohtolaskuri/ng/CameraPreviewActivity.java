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
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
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
    private SharedPreferences overlayPrefs;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        overlayPrefs = getSharedPreferences("camera_overlay", MODE_PRIVATE);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.rgb(12, 24, 23));
        root.setPadding(dp(8), dp(8), dp(8), dp(8));

        previewView = new PreviewView(this);
        previewView.setScaleType(PreviewView.ScaleType.FIT_CENTER);
        previewView.setImplementationMode(PreviewView.ImplementationMode.PERFORMANCE);
        root.addView(previewView, new LinearLayout.LayoutParams(-1, 0, 1));

        statusView = new TextView(this);
        statusView.setTextColor(Color.LTGRAY);
        statusView.setVisibility(View.GONE);
        statusView.setPadding(0, dp(10), 0, dp(10));
        root.addView(statusView, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout controls = new LinearLayout(this);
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
        root.addView(controls, new LinearLayout.LayoutParams(-1, -2));
        setContentView(root);
        statusView.setVisibility(View.GONE);
        retryButton.setVisibility(View.GONE);
        overlay = new FrameLayout(this);
        ((ViewGroup) findViewById(android.R.id.content)).addView(overlay, new ViewGroup.LayoutParams(-1, -1));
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
        FrameLayout.LayoutParams ringParams = new FrameLayout.LayoutParams(dp(72), dp(72), Gravity.CENTER);
        overlay.addView(ring, ringParams);
        LinearLayout menu = new LinearLayout(this);
        menu.setOrientation(LinearLayout.VERTICAL);
        menu.setBackgroundColor(0xB0000000);
        Button mode = compact("Näyttö");
        Button style = compact("Tyyli");
        Button hide = compact("Piilota");
        Button ar = compact("Huone");
        menu.addView(mode); menu.addView(style); menu.addView(hide); menu.addView(ar);
        boolean left = "left".equals(getIntent().getStringExtra("handedness"));
        FrameLayout.LayoutParams menuParams = new FrameLayout.LayoutParams(dp(58), -2, left ? Gravity.START | Gravity.CENTER_VERTICAL : Gravity.END | Gravity.CENTER_VERTICAL);
        overlay.addView(menu, menuParams);
        mode.setOnClickListener(v -> addLabel(null, overlay.getWidth() / 2f, overlay.getHeight() / 2f));
        style.setOnClickListener(v -> { int c=overlayPrefs.getInt("color", Color.WHITE); int n=c==Color.WHITE?Color.CYAN:c==Color.CYAN?Color.YELLOW:Color.WHITE; overlayPrefs.edit().putInt("color",n).apply(); ring.invalidate(); });
        hide.setOnClickListener(v -> { menu.setVisibility(View.GONE); ring.setVisibility(View.GONE); overlay.setOnClickListener(x -> { menu.setVisibility(View.VISIBLE); ring.setVisibility(View.VISIBLE); overlay.setOnClickListener(null); }); });
        ar.setOnClickListener(v -> { try { startActivity(new android.content.Intent(this, ArCoreActivity.class)); } catch (Exception e) { showError("AR-näkymä ei ole käytettävissä."); } });
    }

    private Button compact(String text) { Button b=new Button(this); b.setText(text); b.setTextSize(10); b.setMinHeight(dp(44)); b.setMinWidth(dp(44)); return b; }
    private void addLabel(TextView existing, float x, float y) {
        EditText input=new EditText(this); input.setHint("Esim. Ovi"); if(existing!=null) input.setText(existing.getText());
        new AlertDialog.Builder(this).setTitle(existing==null?"Lisää nimilappu":"Muokkaa nimilappua").setView(input)
                .setNegativeButton(existing==null?"Peruuta":"Poista",(d,w)->{if(existing!=null){overlay.removeView(existing);}})
                .setPositiveButton("Tallenna",(d,w)->{String t=input.getText().toString().trim();if(t.isEmpty())return;TextView v=existing==null?new TextView(this):existing;v.setText(t);v.setTextColor(Color.WHITE);v.setBackgroundColor(0xB0000000);v.setPadding(dp(8),dp(4),dp(8),dp(4));if(existing==null){v.setOnClickListener(z->addLabel(v,v.getX(),v.getY()));overlay.addView(v);}v.setX(x);v.setY(y);}).show();
    }

    private class RingView extends View { private final Paint p=new Paint(1); RingView(android.content.Context c){super(c);setContentDescription("Keskirengas");} protected void onDraw(Canvas c){p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(dp(2));p.setColor(overlayPrefs.getInt("color",Color.WHITE));p.setAlpha(overlayPrefs.getInt("opacity",210));c.drawCircle(getWidth()/2f,getHeight()/2f,getWidth()/2f-dp(5),p);} }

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

package fi.frnit.tulenjohtolaskuri.ng;

import android.Manifest;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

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

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);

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

        ViewCompat.setOnApplyWindowInsetsListener(root, (view, insets) -> {
            WindowInsetsCompat bars = insets;
            int sides = WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout();
            Insets safe = bars.getInsets(sides);
            view.setPadding(Math.max(dp(16), safe.left), Math.max(dp(16), safe.top),
                    Math.max(dp(16), safe.right), Math.max(dp(16), safe.bottom));
            return insets;
        });
    }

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

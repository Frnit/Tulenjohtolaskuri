package fi.frnit.tulenjohtolaskuri.ng;

import android.Manifest;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Canvas;
import android.graphics.Bitmap;
import android.graphics.Matrix;
import android.graphics.PointF;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Paint;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewConfiguration;
import android.widget.Button;
import android.widget.EditText;
import android.text.InputFilter;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.text.InputType;

import android.hardware.camera2.CameraCharacteristics;
import android.util.Size;
import android.util.SizeF;

import java.lang.ref.WeakReference;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.Camera;
import androidx.camera.core.CameraState;
import androidx.camera.core.CameraControl;
import androidx.camera.core.FocusMeteringAction;
import androidx.camera.core.FocusMeteringResult;
import androidx.camera.core.MeteringPointFactory;
import androidx.camera.core.ZoomState;
import androidx.camera.core.Preview;
import androidx.camera.core.ResolutionInfo;
import androidx.camera.camera2.interop.Camera2CameraInfo;
import androidx.camera.camera2.interop.Camera2Interop;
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
import java.util.concurrent.TimeUnit;

public class CameraPreviewActivity extends AppCompatActivity {
    private PreviewView previewView;
    private TextView statusView;
    private Button retryButton;
    private ProcessCameraProvider cameraProvider;
    private Preview boundPreview;
    private Camera boundCamera;
    private CameraControl cameraControl;
    private Observer<CameraState> cameraStateObserver;
    private Observer<PreviewView.StreamState> previewStreamObserver;
    private volatile long lifecycleGeneration;
    private long cameraStartElapsed;
    private boolean streamingRecorded;
    private boolean active;
    private FrameLayout overlay;
    private View bottomControls;
    private View ringView;
    private Button edgeButton;
    private boolean controlsHidden;
    private boolean labelsVisible = true;
    private SharedPreferences overlayPrefs;
    private final java.util.List<TextView> labels = new java.util.ArrayList<>();
    private TextView zoomIndicator;
    private Button measurementButton;
    private ImageView measurementSnapshot;
    private MeasurementOverlayView measurementOverlay;
    private boolean measurementArmed;
    private boolean measurementFrozen;
    private boolean measurementFirstSelected;
    private double measurementHeightMeters;
    private Matrix measurementViewToSensor;
    private Rect measurementCropRect;
    private RectF measurementImageRect;
    private Size measurementResolution;
    private SizeF measurementSensorPhysicalSize;
    private Size measurementPixelArray;
    private float measurementFocalLengthMm;
    private volatile Float latestCapturedFocalLengthMm;
    private float measurementFirstViewX, measurementFirstViewY;
    private float measurementFirstSensorX, measurementFirstSensorY;
    private long feedbackGeneration;
    private static volatile WeakReference<CameraPreviewActivity> currentPreview = new WeakReference<>(null);

    static boolean isPreviewOpen() {
        CameraPreviewActivity current = currentPreview.get();
        return current != null && !current.isFinishing() && !current.isDestroyed();
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        currentPreview = new WeakReference<>(this);
        CameraPreviewPlugin.previewStarted();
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
        statusView.setTextColor(Color.WHITE);
        statusView.setBackgroundColor(0xD9152928);
        statusView.setVisibility(View.GONE);
        statusView.setPadding(0, dp(10), 0, dp(10));
        FrameLayout.LayoutParams statusParams = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        statusParams.setMargins(dp(8), 0, dp(8), dp(58));
        root.addView(statusView, statusParams);

        LinearLayout controls = new LinearLayout(this);
        bottomControls = controls;
        controls.setOrientation(LinearLayout.HORIZONTAL);
        retryButton = compact("Yritä uudelleen");
        retryButton.setVisibility(View.GONE);
        retryButton.setOnClickListener(view -> bindPreview());
        retryButton.setMinHeight(dp(48));
        controls.addView(retryButton, new LinearLayout.LayoutParams(-2, -2));
        measurementButton = compact("Mittaa ovi");
        measurementButton.setOnClickListener(view -> {
            if (measurementFrozen) {
                clearMeasurementSnapshot();
                measurementButton.setText("Mittaa ovi");
                bindPreview();
            } else if (measurementArmed) {
                freezeMeasurement();
            } else {
                showMeasurementHeightDialog();
            }
        });
        controls.addView(measurementButton, new LinearLayout.LayoutParams(-2, -2));
        Button close = compact("Sulje kamera");
        close.setOnClickListener(view -> finish());
        close.setMinHeight(dp(48));
        controls.addView(close, new LinearLayout.LayoutParams(-2, -2));
        controls.setBackgroundColor(0xD9152928);
        FrameLayout.LayoutParams controlsParams = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.END);
        controlsParams.setMargins(0, 0, dp(8), dp(8));
        root.addView(controls, controlsParams);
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
        zoomIndicator = compact("1,0×");
        zoomIndicator.setVisibility(View.GONE);
        FrameLayout.LayoutParams zoomParams = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        overlay.addView(zoomIndicator, zoomParams);
        final boolean[] multiTouch = {false};
        final boolean[] doubleTap = {false};
        final GestureDetector gestureDetector = new GestureDetector(this, new GestureDetector.SimpleOnGestureListener() {
            @Override public boolean onDown(MotionEvent event) { return true; }
            @Override public boolean onSingleTapConfirmed(MotionEvent event) { if (!multiTouch[0]) focusAt(event.getX(), event.getY()); return true; }
            @Override public void onLongPress(MotionEvent event) { if (active && !multiTouch[0] && !doubleTap[0]) addLabel(null, event.getX(), event.getY()); }
            @Override public boolean onDoubleTap(MotionEvent event) { if (!multiTouch[0]) { doubleTap[0] = true; resetZoom(); } return true; }
        });
        final ScaleGestureDetector scaleDetector = new ScaleGestureDetector(this, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override public boolean onScaleBegin(ScaleGestureDetector detector) { multiTouch[0] = true; return cameraControl != null; }
            @Override public boolean onScale(ScaleGestureDetector detector) { zoomBy(detector.getScaleFactor()); return true; }
        });
        scaleDetector.setQuickScaleEnabled(false);
        overlay.setMotionEventSplittingEnabled(false);
        overlay.setOnTouchListener(new View.OnTouchListener() {
            public boolean onTouch(View view, MotionEvent event) {
                if (controlsHidden) { if (event.getAction() == MotionEvent.ACTION_UP) restoreControls(); return true; }
                if (measurementFrozen) { handleMeasurementTap(event); return true; }
                if (event.getActionMasked() == MotionEvent.ACTION_DOWN) { multiTouch[0] = false; doubleTap[0] = false; }
                if (event.getActionMasked() == MotionEvent.ACTION_POINTER_DOWN) {
                    multiTouch[0] = true;
                    MotionEvent cancel = MotionEvent.obtain(event);
                    cancel.setAction(MotionEvent.ACTION_CANCEL);
                    gestureDetector.onTouchEvent(cancel);
                    cancel.recycle();
                }
                scaleDetector.onTouchEvent(event);
                if (!multiTouch[0] && event.getPointerCount() < 2 && event.getActionMasked() != MotionEvent.ACTION_POINTER_DOWN) gestureDetector.onTouchEvent(event);
                return true;
            }
        });
    }

    private void showMeasurementHeightDialog() {
        EditText input = new EditText(this);
        input.setHint("Esim. 200");
        input.setSingleLine(true);
        input.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        input.setSelectAllOnFocus(true);
        new AlertDialog.Builder(this)
                .setTitle("Mittaa tunnetun korkuinen ovi")
                .setMessage("Syötä oven todellinen korkeus senttimetreinä. Pidä puhelin pystysuorassa ja kohdista ovi kuvaan. Paina seuraavaksi Pysäytä kuva.")
                .setView(input)
                .setNegativeButton("Peruuta", null)
                .setPositiveButton("Jatka", (dialog, which) -> armMeasurement(input.getText().toString()))
                .show();
    }

    private void armMeasurement(String rawHeight) {
        try {
            double centimeters = Double.parseDouble(rawHeight.trim().replace(',', '.'));
            if (!(centimeters > 0.0) || !Double.isFinite(centimeters)) throw new NumberFormatException();
            measurementHeightMeters = centimeters / 100.0;
            measurementArmed = true;
            measurementFrozen = false;
            measurementButton.setText("Pysäytä kuva");
            showMeasurementStatus("Pidä ovi kokonaan kuvassa ja paina Pysäytä kuva. Mittaus edellyttää 1×-zoomausta.");
        } catch (NumberFormatException exception) {
            showMeasurementStatus("Anna oven korkeus senttimetreinä, esimerkiksi 200.");
        }
    }

    private void freezeMeasurement() {
        if (!active || !streamingRecorded || boundPreview == null || previewView.getWidth() <= 0 || previewView.getHeight() <= 0) {
            showMeasurementStatus("Kamerakuva ei ole vielä valmis. Yritä uudelleen.");
            return;
        }
        ZoomState zoomState = boundCamera == null ? null : boundCamera.getCameraInfo().getZoomState().getValue();
        if (zoomState == null || Math.abs(zoomState.getZoomRatio() - 1f) > 0.001f) {
            showMeasurementStatus("Aseta zoomaus 1× ennen kuvan pysäyttämistä.");
            return;
        }
        if (previewView.getPreviewStreamState().getValue() != PreviewView.StreamState.STREAMING) {
            showMeasurementStatus("Kamerakuva ei ole parhaillaan valmis. Yritä uudelleen.");
            return;
        }
        Bitmap bitmap = previewView.getBitmap();
        if (bitmap == null || bitmap.getWidth() <= 0 || bitmap.getHeight() <= 0 || !hasVisibleFrame(bitmap)) {
            showMeasurementStatus("Kuvaa ei voitu pysäyttää. Yritä uudelleen.");
            if (bitmap != null && !bitmap.isRecycled()) bitmap.recycle();
            return;
        }
        try {
            Matrix sensorToView = previewView.getSensorToViewTransform();
            Matrix inverse = new Matrix();
            if (sensorToView == null || !sensorToView.invert(inverse)) throw new IllegalStateException("Kameran kuvamuunnos puuttuu");
            ResolutionInfo resolutionInfo = boundPreview.getResolutionInfo();
            if (resolutionInfo == null || resolutionInfo.getResolution() == null) throw new IllegalStateException("Kamerakuvan koko puuttuu");
            measurementResolution = resolutionInfo.getResolution();
            measurementCropRect = resolutionInfo.getCropRect();
            if (measurementCropRect == null || measurementCropRect.isEmpty()) {
                measurementCropRect = new Rect(0, 0, measurementResolution.getWidth(), measurementResolution.getHeight());
            }
            Camera2CameraInfo camera2Info = Camera2CameraInfo.from(boundCamera.getCameraInfo());
            measurementSensorPhysicalSize = camera2Info.getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE);
            measurementPixelArray = camera2Info.getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_PIXEL_ARRAY_SIZE);
            float[] focalLengths = camera2Info.getCameraCharacteristic(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS);
            Float capturedFocalLength = latestCapturedFocalLengthMm;
            measurementFocalLengthMm = capturedFocalLength != null
                    ? capturedFocalLength : (focalLengths != null && focalLengths.length == 1 ? focalLengths[0] : 0f);
            if (measurementSensorPhysicalSize == null || measurementPixelArray == null
                    || measurementFocalLengthMm <= 0 || measurementPixelArray.getWidth() <= 0
                    || measurementPixelArray.getHeight() <= 0) {
                throw new IllegalStateException("Kameran tarvittava linssitieto puuttuu");
            }
            measurementViewToSensor = inverse;
            MeasurementViewMath.Bounds bounds = MeasurementViewMath.fitCenterBounds(previewView.getWidth(), previewView.getHeight(),
                    measurementCropRect.width(), measurementCropRect.height(), resolutionInfo.getRotationDegrees());
            measurementImageRect = new RectF(bounds.left, bounds.top, bounds.right, bounds.bottom);
            measurementSnapshot = new ImageView(this);
            measurementSnapshot.setScaleType(ImageView.ScaleType.FIT_CENTER);
            measurementSnapshot.setImageBitmap(bitmap);
            measurementSnapshot.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            overlay.addView(measurementSnapshot, 0, new FrameLayout.LayoutParams(-1, -1));
            measurementOverlay = new MeasurementOverlayView(this);
            overlay.addView(measurementOverlay, 1, new FrameLayout.LayoutParams(-1, -1));
            ringView.setVisibility(View.GONE);
            edgeButton.setVisibility(View.GONE);
            for (TextView label : labels) label.setVisibility(View.GONE);
            measurementArmed = false;
            measurementFrozen = true;
            measurementFirstSelected = false;
            measurementButton.setText("Uusi mittaus");
            lifecycleGeneration++;
            latestCapturedFocalLengthMm = null;
            unbindPreview();
            showMeasurementStatus("Kuva pysäytetty. Napauta oven yläreunaa ja sen jälkeen alareunaa.");
        } catch (RuntimeException exception) {
            if (bitmap != null && !bitmap.isRecycled()) bitmap.recycle();
            showMeasurementStatus(exception.getMessage() == null ? "Mittauksen valmistelu epäonnistui." : exception.getMessage());
        }
    }

    private void handleMeasurementTap(MotionEvent event) {
        if (event.getActionMasked() != MotionEvent.ACTION_UP || measurementViewToSensor == null) return;
        float eventX = event.getX();
        float viewX = measurementFirstSelected ? measurementFirstViewX : eventX;
        float viewY = event.getY();
        float[] sensorPoint = {viewX, viewY};
        measurementViewToSensor.mapPoints(sensorPoint);
        if (measurementImageRect == null || !measurementImageRect.contains(eventX, viewY)) {
            showMeasurementStatus("Napauta kamerakuvan sisällä, ei mustalla reunalla.");
            return;
        }
        if (!measurementFirstSelected) {
            measurementFirstSelected = true;
            measurementFirstViewX = viewX;
            measurementFirstViewY = viewY;
            measurementFirstSensorX = sensorPoint[0];
            measurementFirstSensorY = sensorPoint[1];
            measurementOverlay.setPoints(viewX, viewY, Float.NaN, Float.NaN, null);
            showMeasurementStatus("Yläreuna valittu. Napauta nyt oven alareunaa.");
            return;
        }
        if (viewY <= measurementFirstViewY + dp(8)) {
            showMeasurementStatus("Napauta seuraavaksi oven alareunaa yläreunan alapuolelta.");
            return;
        }
        try {
            double distance = DistanceMeasurementMath.distanceMeters(measurementHeightMeters,
                    measurementFocalLengthMm, measurementSensorPhysicalSize.getWidth(), measurementSensorPhysicalSize.getHeight(),
                    measurementPixelArray.getWidth(), measurementPixelArray.getHeight(),
                    measurementFirstSensorX, measurementFirstSensorY, sensorPoint[0], sensorPoint[1]);
            String result = String.format(java.util.Locale.US, "Arvioitu etäisyys %.2f m", distance).replace('.', ',');
            measurementOverlay.setPoints(measurementFirstViewX, measurementFirstViewY, viewX, viewY, result);
            measurementFirstSelected = false;
            showMeasurementStatus(result + ". Arvio linssistä oveen, suuntaa-antava. Mittaa samasta kuvasta napauttamalla yläreunaa uudelleen.");
        } catch (RuntimeException exception) {
            measurementOverlay.setPoints(measurementFirstViewX, measurementFirstViewY, viewX, viewY, null);
            showMeasurementStatus("Etäisyyttä ei voitu laskea. Valitse reunat uudelleen.");
        }
    }

    private void showMeasurementStatus(String message) {
        if (statusView == null) return;
        statusView.removeCallbacks(hideFeedbackRunnable);
        statusView.setText(message);
        statusView.setVisibility(View.VISIBLE);
    }

    private boolean hasVisibleFrame(Bitmap bitmap) {
        int samples = 0;
        int visible = 0;
        int minimum = 255;
        int maximum = 0;
        int width = bitmap.getWidth();
        int height = bitmap.getHeight();
        for (int gy = 2; gy <= 8; gy += 2) {
            for (int gx = 2; gx <= 8; gx += 2) {
                int pixel = bitmap.getPixel(Math.min(width - 1, width * gx / 10), Math.min(height - 1, height * gy / 10));
                int alpha = (pixel >>> 24) & 0xFF;
                int red = (pixel >>> 16) & 0xFF;
                int green = (pixel >>> 8) & 0xFF;
                int blue = pixel & 0xFF;
                int luminance = (red * 30 + green * 59 + blue * 11) / 100;
                samples++;
                if (alpha > 8 && luminance > 6) visible++;
                minimum = Math.min(minimum, luminance);
                maximum = Math.max(maximum, luminance);
            }
        }
        return samples > 0 && visible >= 2 && (maximum - minimum >= 4 || maximum >= 18);
    }

    private void clearMeasurementSnapshot() {
        if (measurementSnapshot != null) {
            measurementSnapshot.setImageDrawable(null);
            overlay.removeView(measurementSnapshot);
            measurementSnapshot = null;
        }
        if (measurementOverlay != null) {
            overlay.removeView(measurementOverlay);
            measurementOverlay = null;
        }
        measurementArmed = false;
        measurementFrozen = false;
        measurementFirstSelected = false;
        measurementViewToSensor = null;
        measurementCropRect = null;
        measurementImageRect = null;
        measurementResolution = null;
        measurementSensorPhysicalSize = null;
        measurementPixelArray = null;
        measurementFocalLengthMm = 0f;
        if (measurementButton != null) measurementButton.setText("Mittaa ovi");
        if (!controlsHidden) {
            ringView.setVisibility(View.VISIBLE);
            edgeButton.setVisibility(View.VISIBLE);
            for (TextView label : labels) label.setVisibility(labelsVisible ? View.VISIBLE : View.GONE);
        }
    }

    private class MeasurementOverlayView extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private float x1 = Float.NaN, y1 = Float.NaN, x2 = Float.NaN, y2 = Float.NaN;
        private String result;
        MeasurementOverlayView(android.content.Context context) { super(context); setWillNotDraw(false); }
        void setPoints(float firstX, float firstY, float secondX, float secondY, String value) {
            x1 = firstX; y1 = firstY; x2 = secondX; y2 = secondY; result = value; invalidate();
        }
        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            paint.setColor(Color.YELLOW); paint.setStrokeWidth(dp(2)); paint.setStyle(Paint.Style.STROKE);
            if (!Float.isNaN(x1)) { canvas.drawCircle(x1, y1, dp(8), paint); canvas.drawLine(0, y1, getWidth(), y1, paint); }
            if (!Float.isNaN(x2)) { canvas.drawCircle(x2, y2, dp(8), paint); canvas.drawLine(0, y2, getWidth(), y2, paint); }
            if (result != null) { paint.setStyle(Paint.Style.FILL); paint.setTextSize(dp(16)); paint.setShadowLayer(dp(4), 0, 0, Color.BLACK); canvas.drawText(result, dp(12), dp(28), paint); paint.clearShadowLayer(); }
        }
    }

    private void hideControls() { controlsHidden = true; edgeButton.setVisibility(View.GONE); ringView.setVisibility(View.GONE); bottomControls.setVisibility(View.GONE); zoomIndicator.setVisibility(View.GONE); for(TextView label:labels) label.setVisibility(View.GONE); }
    private void restoreControls() { controlsHidden = false; edgeButton.setVisibility(View.VISIBLE); ringView.setVisibility(View.VISIBLE); bottomControls.setVisibility(View.VISIBLE); for(TextView label:labels) label.setVisibility(labelsVisible?View.VISIBLE:View.GONE); }

    private void focusAt(float x, float y) {
        if (cameraControl == null || x < 0 || y < 0 || x > previewView.getWidth() || y > previewView.getHeight()) return;
        MeteringPointFactory factory = previewView.getMeteringPointFactory();
        android.graphics.PointF point = new android.graphics.PointF(x, y);
        try {
            FocusMeteringAction action = new FocusMeteringAction.Builder(factory.createPoint(point.x, point.y)).setAutoCancelDuration(3, TimeUnit.SECONDS).build();
            if (boundCamera == null || !boundCamera.getCameraInfo().isFocusMeteringSupported(action)) { showFeedback("Tarkennus ei ole käytettävissä"); return; }
            final long generation = lifecycleGeneration;
            ListenableFuture<FocusMeteringResult> future = cameraControl.startFocusAndMetering(action);
            future.addListener(() -> { if (!active || generation != lifecycleGeneration) return; try { showFeedback(future.get().isFocusSuccessful() ? "Tarkennus valmis" : "Tarkennus epäonnistui"); } catch (Exception ignored) { showFeedback("Tarkennus epäonnistui"); } }, ContextCompat.getMainExecutor(this));
            showFeedback("Tarkennetaan…");
        } catch (RuntimeException exception) {
            showFeedback("Tarkennus ei ole käytettävissä");
        }
    }

    private void zoomBy(float scaleFactor) {
        if (cameraControl == null) return;
        ZoomState state = boundCamera == null ? null : boundCamera.getCameraInfo().getZoomState().getValue();
        if (state == null) return;
        float target = CameraGestureMath.clampZoom(state.getZoomRatio(), scaleFactor, state.getMinZoomRatio(), state.getMaxZoomRatio());
        applyZoom(target);
    }

    private void resetZoom() {
        if (cameraControl == null) return;
        applyZoom(1f);
    }

    private void applyZoom(float target) {
        final long generation = lifecycleGeneration;
        cameraControl.setZoomRatio(target).addListener(() -> {
            if (!active || generation != lifecycleGeneration || boundCamera == null) return;
            ZoomState state = boundCamera.getCameraInfo().getZoomState().getValue();
            if (state != null) showZoom(state.getZoomRatio());
        }, ContextCompat.getMainExecutor(this));
    }

    private void showZoom(float ratio) {
        if (controlsHidden) return;
        zoomIndicator.setText(String.format(java.util.Locale.US, "%.1f×", ratio).replace('.', ','));
        zoomIndicator.setVisibility(View.VISIBLE);
        zoomIndicator.removeCallbacks(hideZoomRunnable);
        zoomIndicator.postDelayed(hideZoomRunnable, 1200);
    }

    private final Runnable hideZoomRunnable = () -> { if (zoomIndicator != null) zoomIndicator.setVisibility(View.GONE); };

    private void showFeedback(String message) {
        if (!active || controlsHidden) return;
        feedbackGeneration = lifecycleGeneration;
        statusView.setText(message);
        statusView.setVisibility(View.VISIBLE);
        statusView.removeCallbacks(hideFeedbackRunnable);
        statusView.postDelayed(hideFeedbackRunnable, 900);
    }

    private final Runnable hideFeedbackRunnable = () -> { if (statusView != null && active && feedbackGeneration == lifecycleGeneration) statusView.setVisibility(View.GONE); };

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

    private Button compact(String text) { Button b=new Button(this); b.setText(text); b.setTextColor(Color.WHITE); b.setPadding(dp(10),0,dp(10),0); GradientDrawable background=new GradientDrawable(); background.setColor(0xD9152928); background.setCornerRadius(dp(14)); background.setStroke(dp(1),0xFF9CF4C7); b.setBackground(background); b.setTextSize(13); b.setMinHeight(dp(44)); b.setMinWidth(dp(44)); return b; }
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
        label.setTextSize(15);
        GradientDrawable labelBackground = new GradientDrawable();
        labelBackground.setColor(0xD9152928);
        labelBackground.setCornerRadius(dp(12));
        labelBackground.setStroke(dp(1), 0xFF9CF4C7);
        label.setBackground(labelBackground);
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
        clearMeasurementSnapshot();
        lifecycleGeneration++;
        unbindPreview();
        String status = getSharedPreferences("ng_stability", MODE_PRIVATE).getString("camera_status", null);
        if (!"ERROR".equals(status) && !"PERMISSION_DENIED".equals(status)) recordStatus("STOPPED", null);
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        active = false;
        clearMeasurementSnapshot();
        lifecycleGeneration++;
        unbindPreview();
        cancelDelayedUi();
        if (currentPreview.get() == this) currentPreview = new WeakReference<>(null);
        super.onDestroy();
    }

    private void bindPreview() {
        final long generation = ++lifecycleGeneration;
        latestCapturedFocalLengthMm = null;
        cameraStartElapsed = SystemClock.elapsedRealtime();
        streamingRecorded = false;
        getSharedPreferences("ng_stability", MODE_PRIVATE).edit().remove("camera_start_ms").apply();
        recordStatus("STARTING", null);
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
                Preview.Builder previewBuilder = new Preview.Builder();
                new Camera2Interop.Extender<>(previewBuilder).setSessionCaptureCallback(
                        new android.hardware.camera2.CameraCaptureSession.CaptureCallback() {
                            @Override public void onCaptureCompleted(android.hardware.camera2.CameraCaptureSession session,
                                    android.hardware.camera2.CaptureRequest request,
                                    android.hardware.camera2.TotalCaptureResult result) {
                                Float focal = result.get(android.hardware.camera2.CaptureResult.LENS_FOCAL_LENGTH);
                                if (generation == lifecycleGeneration && focal != null && focal > 0f) {
                                    latestCapturedFocalLengthMm = focal;
                                }
                            }
                        });
                Preview preview = previewBuilder.build();
                preview.setSurfaceProvider(previewView.getSurfaceProvider());
                Camera camera = provider.bindToLifecycle(this, CameraSelector.DEFAULT_BACK_CAMERA, preview);
                cameraProvider = provider;
                boundPreview = preview;
                boundCamera = camera;
                cameraControl = camera.getCameraControl();
                previewStreamObserver = streamState -> {
                    if (!active || generation != lifecycleGeneration) return;
                    if (streamState == PreviewView.StreamState.STREAMING) {
                        if (!streamingRecorded) {
                            streamingRecorded = true;
                            int elapsed = (int) Math.min(Integer.MAX_VALUE,
                                    Math.max(0L, SystemClock.elapsedRealtime() - cameraStartElapsed));
                            recordStartMs(elapsed);
                        }
                        recordStatus("STREAMING", null);
                        clearError();
                    }
                };
                previewView.getPreviewStreamState().observe(this, previewStreamObserver);
                cameraStateObserver = state -> {
                    if (!active || generation != lifecycleGeneration) return;
                    if (state.getError() != null) {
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
        cancelDelayedUi();
        if (previewStreamObserver != null) {
            previewView.getPreviewStreamState().removeObserver(previewStreamObserver);
            previewStreamObserver = null;
        }
        if (boundCamera != null && cameraStateObserver != null) {
            boundCamera.getCameraInfo().getCameraState().removeObserver(cameraStateObserver);
            cameraStateObserver = null;
        }
        if (cameraProvider != null && boundPreview != null) {
            cameraProvider.unbind(boundPreview);
            boundPreview = null;
        }
        boundCamera = null;
        cameraControl = null;
    }

    private void cancelDelayedUi() {
        if (statusView != null) statusView.removeCallbacks(hideFeedbackRunnable);
        if (zoomIndicator != null) zoomIndicator.removeCallbacks(hideZoomRunnable);
        feedbackGeneration = lifecycleGeneration;
    }

    private void recordStatus(String status, String error) {
        SharedPreferences prefs = getSharedPreferences("ng_stability", MODE_PRIVATE);
        String oldStatus = prefs.getString("camera_status", null);
        String oldError = prefs.getString("camera_error", null);
        if ((status == null ? oldStatus != null : !status.equals(oldStatus))
                || (error == null ? oldError != null : !error.equals(oldError))) {
            SharedPreferences.Editor edit = prefs.edit();
            if (status == null) edit.remove("camera_status"); else edit.putString("camera_status", status);
            if (error == null) edit.remove("camera_error"); else edit.putString("camera_error", error);
            edit.apply();
        }
    }

    private void recordStartMs(int elapsed) {
        SharedPreferences prefs = getSharedPreferences("ng_stability", MODE_PRIVATE);
        if (prefs.getInt("camera_start_ms", Integer.MIN_VALUE) != elapsed) {
            prefs.edit().putInt("camera_start_ms", elapsed).apply();
        }
    }

    private void showError(String message) {
        recordStatus("ERROR", message);
        if (measurementButton != null) measurementButton.setVisibility(View.GONE);
        statusView.removeCallbacks(hideFeedbackRunnable);
        zoomIndicator.removeCallbacks(hideZoomRunnable);
        zoomIndicator.setVisibility(View.GONE);
        statusView.setText(message);
        statusView.setVisibility(View.VISIBLE);
        retryButton.setVisibility(View.VISIBLE);
    }

    private void clearError() {
        recordStatus("STREAMING", null);
        if (measurementButton != null && !controlsHidden) measurementButton.setVisibility(View.VISIBLE);
        statusView.setVisibility(View.GONE);
        retryButton.setVisibility(View.GONE);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}

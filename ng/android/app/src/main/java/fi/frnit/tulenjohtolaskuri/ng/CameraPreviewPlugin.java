package fi.frnit.tulenjohtolaskuri.ng;

import android.Manifest;
import android.content.Intent;

import com.getcapacitor.JSObject;
import com.getcapacitor.PermissionState;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;
import com.getcapacitor.annotation.Permission;
import com.getcapacitor.annotation.PermissionCallback;

import android.os.Handler;
import android.os.Looper;
import java.util.concurrent.atomic.AtomicBoolean;

@CapacitorPlugin(
        name = "CameraPreview",
        permissions = {
                @Permission(alias = "camera", strings = { Manifest.permission.CAMERA })
        }
)
public class CameraPreviewPlugin extends Plugin {
    private static final String CAMERA_ALIAS = "camera";
    private static final AtomicBoolean launchInProgress = new AtomicBoolean(false);
    private static final Handler launchHandler = new Handler(Looper.getMainLooper());
    private static final Runnable launchTimeout = () -> launchInProgress.set(false);

    static void previewStarted() {
        launchHandler.removeCallbacks(launchTimeout);
        launchInProgress.set(false);
    }

    @PluginMethod
    public void open(PluginCall call) {
        if (CameraPreviewActivity.isPreviewOpen()) {
            JSObject result = new JSObject();
            result.put("opened", false);
            result.put("message", "Kameranäkymä on jo auki.");
            call.resolve(result);
            return;
        }
        if (!launchInProgress.compareAndSet(false, true)) {
            JSObject result = new JSObject();
            result.put("opened", false);
            result.put("message", "Kameranäkymä on jo avautumassa.");
            call.resolve(result);
            return;
        }
        launchHandler.postDelayed(launchTimeout, 15000L);
        getContext().getSharedPreferences("ng_stability", 0).edit().remove("camera_start_ms").apply();
        PermissionState state = getPermissionState(CAMERA_ALIAS);
        if (state == PermissionState.GRANTED) {
            launchPreview(call);
        } else if (state == PermissionState.PROMPT || state == PermissionState.PROMPT_WITH_RATIONALE) {
            try {
                requestPermissionForAlias(CAMERA_ALIAS, call, "cameraPermissionCallback");
            } catch (RuntimeException exception) {
                denied(call, "Kameraluvan pyyntö keskeytyi. Yritä uudelleen.");
            }
        } else {
            denied(call, "Kameralupa on estetty. Avaa Androidin asetukset ja salli kamera.");
        }
    }

    @PermissionCallback
    private void cameraPermissionCallback(PluginCall call) {
        if (getPermissionState(CAMERA_ALIAS) == PermissionState.GRANTED) {
            launchPreview(call);
        } else {
            denied(call, "Kameralupaa ei myönnetty. Voit sallia sen Androidin asetuksista.");
        }
    }

    private void launchPreview(PluginCall call) {
        try {
            Intent intent = new Intent(getContext(), CameraPreviewActivity.class);
            intent.putExtra("handedness", call.getString("handedness", "right"));
            getActivity().startActivity(intent);
            JSObject result = new JSObject();
            result.put("opened", true);
            call.resolve(result);
        } catch (Exception exception) {
            launchHandler.removeCallbacks(launchTimeout);
            launchInProgress.set(false);
            getContext().getSharedPreferences("ng_stability", 0).edit()
                    .putString("camera_status", "ERROR")
                    .putString("camera_error", "Kameranäkymää ei voitu avata.")
                    .apply();
            JSObject result = new JSObject();
            result.put("opened", false);
            result.put("message", "Kameranäkymää ei voitu avata.");
            call.resolve(result);
        }
    }

    private void denied(PluginCall call, String message) {
        launchHandler.removeCallbacks(launchTimeout);
        launchInProgress.set(false);
        getContext().getSharedPreferences("ng_stability", 0).edit()
                .putString("camera_status", "PERMISSION_DENIED")
                .putString("camera_error", message)
                .apply();
        JSObject result = new JSObject();
        result.put("opened", false);
        result.put("permissionState", "denied");
        result.put("message", message);
        call.resolve(result);
    }
}

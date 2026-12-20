package fi.frnit.tulenjohtolaskuri.ng;

import android.Manifest;
import android.content.Context;
import android.app.ActivityManager;
import android.hardware.camera2.CameraAccessException;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.hardware.camera2.params.StreamConfigurationMap;
import android.media.MediaRecorder;
import android.os.Build;
import android.content.pm.PackageInfo;
import android.util.Range;
import android.util.Size;
import android.util.SizeF;

import com.getcapacitor.JSArray;
import com.getcapacitor.JSObject;
import com.getcapacitor.PermissionState;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;
import com.getcapacitor.annotation.Permission;
import com.getcapacitor.annotation.PermissionCallback;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;
import java.util.List;
import org.json.JSONObject;
import com.google.ar.core.ArCoreApk;

@CapacitorPlugin(
        name = "CameraDiagnostics",
        permissions = {
                @Permission(alias = "camera", strings = { Manifest.permission.CAMERA })
        }
)
public class CameraDiagnosticsPlugin extends Plugin {

    private static final String CAMERA_ALIAS = "camera";

    @PluginMethod
    public void getDiagnostics(PluginCall call) {
        // Metadata is normally readable without CAMERA permission. Never request it on launch.
        collectDiagnostics(call);
    }

    @PluginMethod
    public void refresh(PluginCall call) {
        // Refresh never opens a permission prompt; it only re-reads current metadata.
        collectDiagnostics(call);
    }

    @PluginMethod
    public void requestPermission(PluginCall call) {
        PermissionState state = getPermissionState(CAMERA_ALIAS);
        if (state == PermissionState.PROMPT || state == PermissionState.PROMPT_WITH_RATIONALE) {
            // This method is called only by the explicit permission button in the UI.
            requestPermissionForAlias(CAMERA_ALIAS, call, "cameraPermissionCallback");
            return;
        }
        collectDiagnostics(call);
    }

    @PermissionCallback
    private void cameraPermissionCallback(PluginCall call) {
        collectDiagnostics(call);
    }

    private void collectDiagnostics(PluginCall call) {
        JSObject result = new JSObject();
        result.put("generatedAt", System.currentTimeMillis());
        result.put("permissionState", permissionStateName());
        result.put("source", "Android Camera2 -laitteen ilmoittamat ominaisuudet");
        result.put("liveCapture", false);
        result.put("stability", readStabilitySnapshot());

        try {
            PackageInfo packageInfo = getContext().getPackageManager().getPackageInfo(getContext().getPackageName(), 0);
            result.put("appVersionName", packageInfo.versionName);
            result.put("appVersionCode", Build.VERSION.SDK_INT >= Build.VERSION_CODES.P
                    ? packageInfo.getLongVersionCode() : packageInfo.versionCode);
        } catch (Exception exception) {
            result.put("appVersionName", JSONObject.NULL);
            result.put("appVersionCode", JSONObject.NULL);
            result.put("appVersionReadError", "Sovellusversion lukeminen epäonnistui.");
        }

        JSObject device = new JSObject();
        device.put("manufacturer", safeDeviceValue(Build.MANUFACTURER));
        device.put("model", safeDeviceValue(Build.MODEL));
        device.put("androidVersion", safeDeviceValue(Build.VERSION.RELEASE));
        device.put("sdk", Build.VERSION.SDK_INT);
        result.put("device", device);

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.LOLLIPOP) {
            unavailable(result, "Camera2 ei ole saatavilla tässä Android-versiossa.");
            call.resolve(result);
            return;
        }

        CameraManager manager = (CameraManager) getContext().getSystemService(Context.CAMERA_SERVICE);
        if (manager == null) {
            unavailable(result, "Camera2-palvelu ei ole saatavilla tässä laitteessa.");
            call.resolve(result);
            return;
        }

        JSArray cameras = new JSArray();
        boolean hadError = false;
        try {
            String[] cameraIds = manager.getCameraIdList();
            if (cameraIds.length == 0) {
                result.put("cameras", cameras);
                result.put("cameraCount", 0);
                result.put("status", "unavailable");
                result.put("message", "Kameralaitteita ei löytynyt tästä laitteesta.");
                call.resolve(result);
                return;
            }
            for (String cameraId : cameraIds) {
                try {
                    cameras.put(readCamera(manager, cameraId));
                } catch (SecurityException exception) {
                    hadError = true;
                    cameras.put(cameraError(cameraId, "Kameratietojen luku vaatii luvan.", "permission"));
                } catch (CameraAccessException | IllegalArgumentException exception) {
                    hadError = true;
                    cameras.put(cameraError(cameraId, "Kameran tietoja ei voitu lukea.", "read"));
                }
            }
            result.put("cameras", cameras);
            result.put("cameraCount", cameraIds.length);
            if (hadError) {
                result.put("status", permissionState() == PermissionState.DENIED
                        ? "permission_denied" : "partial");
                result.put("message", permissionState() == PermissionState.DENIED
                        ? "Kameralupaa ei myönnetty; osa tiedoista jäi lukematta."
                        : "Osa kameratiedoista jäi lukematta.");
            } else {
                result.put("status", "ok");
                result.put("message", "Kameran ilmoittamat ominaisuudet luettu.");
            }
        } catch (SecurityException exception) {
            result.put("cameras", cameras);
            result.put("cameraCount", 0);
            result.put("status", "permission_required");
            result.put("message", "Kameran lisätiedot vaativat luvan. Paina Päivitä ja salli lupa tarvittaessa.");
        } catch (CameraAccessException exception) {
            unavailable(result, "Camera2 ei voinut avata kameratietoja.");
            result.put("cameras", cameras);
            result.put("cameraCount", 0);
        }
        call.resolve(result);
    }

    private JSObject readStabilitySnapshot() {
        JSObject snapshot = new JSObject();
        snapshot.put("capturedAt", System.currentTimeMillis());
        android.content.SharedPreferences prefs = getContext().getSharedPreferences("ng_stability", Context.MODE_PRIVATE);
        putStringIfPresent(snapshot, "arStatus", prefs.getString("ar_status", null));
        putStringIfPresent(snapshot, "arHit", prefs.getString("ar_hit", null));
        putStringIfPresent(snapshot, "arDepth", prefs.getString("ar_depth", null));
        putStringIfPresent(snapshot, "arTracking", prefs.getString("ar_tracking", null));
        putStringIfPresent(snapshot, "cameraStatus", prefs.getString("camera_status", null));
        putStringIfPresent(snapshot, "cameraError", prefs.getString("camera_error", null));
        if (prefs.contains("ar_vertical")) snapshot.put("arVertical", prefs.getInt("ar_vertical", 0));
        if (prefs.contains("ar_other")) snapshot.put("arOther", prefs.getInt("ar_other", 0));
        if (prefs.contains("camera_start_ms")) snapshot.put("cameraStartMs", prefs.getInt("camera_start_ms", 0));
        ActivityManager.MemoryInfo memoryInfo = new ActivityManager.MemoryInfo();
        ActivityManager activityManager = (ActivityManager) getContext().getSystemService(Context.ACTIVITY_SERVICE);
        if (activityManager != null) activityManager.getMemoryInfo(memoryInfo);
        Runtime runtime = Runtime.getRuntime();
        JSObject memory = new JSObject();
        memory.put("appHeapUsedBytes", runtime.totalMemory() - runtime.freeMemory());
        memory.put("appHeapAllocatedBytes", runtime.totalMemory());
        memory.put("appHeapMaxBytes", runtime.maxMemory());
        memory.put("deviceAvailableBytes", memoryInfo.availMem);
        memory.put("deviceLowMemory", memoryInfo.lowMemory);
        memory.put("deviceThresholdBytes", memoryInfo.threshold);
        snapshot.put("memory", memory);
        try {
            ArCoreApk.Availability availability = ArCoreApk.getInstance().checkAvailability(getContext());
            snapshot.put("arAvailability", availability == null ? "unknown" : availability.name().toLowerCase(Locale.US));
        } catch (Exception exception) {
            snapshot.put("arAvailability", "check_failed");
        }
        snapshot.put("snapshotKind", "current process and latest local events; previous events may be stale");
        return snapshot;
    }

    private void putStringIfPresent(JSObject object, String key, String value) {
        if (value != null && !value.trim().isEmpty()) object.put(key, value);
    }

    private JSObject readCamera(CameraManager manager, String cameraId) throws CameraAccessException {
        CameraCharacteristics characteristics = manager.getCameraCharacteristics(cameraId);
        JSObject camera = new JSObject();
        JSArray missingFields = new JSArray();
        camera.put("id", cameraId);
        camera.put("status", "reported");
        Integer facing = characteristics.get(CameraCharacteristics.LENS_FACING);
        camera.put("facing", facingName(facing));
        addMissingField(missingFields, characteristics, facing, "Suunta", CameraCharacteristics.LENS_FACING);
        Integer hardwareLevel = characteristics.get(CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL);
        camera.put("hardwareLevel", hardwareLevelName(hardwareLevel));
        addMissingField(missingFields, characteristics, hardwareLevel, "Kameran tukitaso", CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL);

        SizeF physicalSize = characteristics.get(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE);
        if (physicalSize == null) {
            camera.put("physicalSensorSizeMm", JSONObject.NULL);
            addMissingField(missingFields, characteristics, physicalSize, "Sensorikoko", CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE);
        } else {
            JSObject size = new JSObject();
            size.put("width", physicalSize.getWidth());
            size.put("height", physicalSize.getHeight());
            camera.put("physicalSensorSizeMm", size);
        }

        Size pixelArray = characteristics.get(CameraCharacteristics.SENSOR_INFO_PIXEL_ARRAY_SIZE);
        camera.put("pixelArray", sizeObject(pixelArray));
        addMissingField(missingFields, characteristics, pixelArray, "Kennon pikselit", CameraCharacteristics.SENSOR_INFO_PIXEL_ARRAY_SIZE);
        float[] focalLengths = characteristics.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS);
        camera.put("focalLengthsMm", floatArray(focalLengths));
        addMissingField(missingFields, characteristics, focalLengths, "Polttovälit", CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS);
        float[] apertures = characteristics.get(CameraCharacteristics.LENS_INFO_AVAILABLE_APERTURES);
        camera.put("apertures", floatArray(apertures));
        addMissingField(missingFields, characteristics, apertures, "Aukot", CameraCharacteristics.LENS_INFO_AVAILABLE_APERTURES);
        camera.put("zoomRange", zoomRange(characteristics));
        camera.put("videoResolutions", videoResolutions(characteristics));
        camera.put("frameRateRanges", frameRateRanges(characteristics));
        camera.put("missingFields", missingFields);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            Set<String> physicalIds = characteristics.getPhysicalCameraIds();
            camera.put("physicalIds", physicalIds == null
                    ? new JSArray()
                    : new JSArray(new ArrayList<>(physicalIds)));
        } else {
            camera.put("physicalIds", new JSArray());
        }
        return camera;
    }

    private <T> void addMissingField(JSArray missingFields, CameraCharacteristics characteristics, T value,
                                     String label, CameraCharacteristics.Key<T> key) {
        if (value != null) return;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && permissionState() != PermissionState.GRANTED) {
            List<CameraCharacteristics.Key<?>> keys = characteristics.getKeysNeedingPermission();
            if (keys != null) {
                for (CameraCharacteristics.Key<?> permissionKey : keys) {
                    if (permissionKey.getName().equals(key.getName())) {
                        missingFields.put(label + " (lupa puuttuu)");
                        return;
                    }
                }
            }
        }
        missingFields.put(label + " (ei saatavilla)");
    }

    private JSObject zoomRange(CameraCharacteristics characteristics) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Range<Float> range = characteristics.get(CameraCharacteristics.CONTROL_ZOOM_RATIO_RANGE);
            if (range != null) {
                return rangeObject(range.getLower(), range.getUpper(), "CONTROL_ZOOM_RATIO_RANGE");
            }
        }
        Float maxZoom = characteristics.get(CameraCharacteristics.SCALER_AVAILABLE_MAX_DIGITAL_ZOOM);
        if (maxZoom != null) {
            return rangeObject(1.0f, maxZoom, "SCALER_AVAILABLE_MAX_DIGITAL_ZOOM");
        }
        return nullObject();
    }

    private JSArray videoResolutions(CameraCharacteristics characteristics) {
        StreamConfigurationMap map = characteristics.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);
        if (map == null) {
            return new JSArray();
        }
        Size[] sizes = map.getOutputSizes(MediaRecorder.class);
        if (sizes == null) {
            return new JSArray();
        }
        JSArray result = new JSArray();
        Set<String> seen = new LinkedHashSet<>();
        for (Size size : sizes) {
            String key = size.getWidth() + "x" + size.getHeight();
            if (seen.add(key)) {
                result.put(sizeObject(size));
            }
        }
        return result;
    }

    private JSArray frameRateRanges(CameraCharacteristics characteristics) {
        Range<Integer>[] ranges = characteristics.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES);
        if (ranges == null) {
            return new JSArray();
        }
        JSArray result = new JSArray();
        for (Range<Integer> range : ranges) {
            JSObject item = new JSObject();
            item.put("min", range.getLower());
            item.put("max", range.getUpper());
            result.put(item);
        }
        return result;
    }

    private JSArray floatArray(float[] values) {
        JSArray result = new JSArray();
        if (values != null) {
            for (float value : values) {
                try {
                    result.put((double) value);
                } catch (org.json.JSONException exception) {
                    throw new IllegalStateException("Float metadata could not be serialized", exception);
                }
            }
        }
        return result;
    }

    private JSObject sizeObject(Size size) {
        if (size == null) {
            return nullObject();
        }
        JSObject result = new JSObject();
        result.put("width", size.getWidth());
        result.put("height", size.getHeight());
        return result;
    }

    private JSObject rangeObject(float lower, float upper, String source) {
        JSObject result = new JSObject();
        result.put("min", lower);
        result.put("max", upper);
        result.put("source", source);
        return result;
    }

    private JSObject cameraError(String cameraId, String message, String errorType) {
        JSObject result = new JSObject();
        result.put("id", cameraId);
        result.put("status", "unavailable");
        result.put("error", message);
        result.put("errorType", errorType);
        result.put("missingFields", new JSArray());
        return result;
    }

    private void unavailable(JSObject result, String message) {
        result.put("status", "unavailable");
        result.put("message", message);
        result.put("cameras", new JSArray());
        result.put("cameraCount", 0);
    }

    private PermissionState permissionState() {
        return getPermissionState(CAMERA_ALIAS);
    }

    private String permissionStateName() {
        PermissionState state = permissionState();
        return state == null ? "unknown" : state.name().toLowerCase(Locale.US);
    }

    private String safeDeviceValue(String value) {
        return value == null || value.trim().isEmpty() ? null : value;
    }

    private String facingName(Integer facing) {
        if (facing == null) return null;
        if (facing == CameraCharacteristics.LENS_FACING_FRONT) return "front";
        if (facing == CameraCharacteristics.LENS_FACING_BACK) return "back";
        if (facing == CameraCharacteristics.LENS_FACING_EXTERNAL) return "external";
        return String.valueOf(facing);
    }

    private String hardwareLevelName(Integer level) {
        if (level == null) return null;
        if (level == CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_LEGACY) return "legacy";
        if (level == CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_LIMITED) return "limited";
        if (level == CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_FULL) return "full";
        if (level == CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_3) return "level-3";
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N
                && level == CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_EXTERNAL) return "external";
        return String.valueOf(level);
    }

    private JSObject nullObject() {
        JSObject result = new JSObject();
        result.put("available", false);
        return result;
    }
}

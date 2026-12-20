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

@CapacitorPlugin(
        name = "CameraPreview",
        permissions = {
                @Permission(alias = "camera", strings = { Manifest.permission.CAMERA })
        }
)
public class CameraPreviewPlugin extends Plugin {
    private static final String CAMERA_ALIAS = "camera";

    @PluginMethod
    public void open(PluginCall call) {
        PermissionState state = getPermissionState(CAMERA_ALIAS);
        if (state == PermissionState.GRANTED) {
            launchPreview(call);
        } else if (state == PermissionState.PROMPT || state == PermissionState.PROMPT_WITH_RATIONALE) {
            requestPermissionForAlias(CAMERA_ALIAS, call, "cameraPermissionCallback");
        } else {
            denied(call, "Kameralupa on estetty. Avaa Androidin asetukset ja salli kamera.");
        }
    }

    @PluginMethod
    public void openAr(PluginCall call) {
        PermissionState state = getPermissionState(CAMERA_ALIAS);
        if (state == PermissionState.GRANTED) {
            try {
                Intent intent = new Intent(getContext(), ArCoreActivity.class);
                intent.putExtra("handedness", call.getString("handedness", "right"));
                getActivity().startActivity(intent);
                JSObject result = new JSObject();
                result.put("opened", true);
                call.resolve(result);
            } catch (Exception exception) {
                JSObject result = new JSObject();
                result.put("opened", false);
                result.put("message", "AR-näkymää ei voitu avata; käytä näyttötilaa.");
                call.resolve(result);
            }
        } else {
            denied(call, "AR-näkymä tarvitsee kameraluvan. Salli lupa ensin Kamerasta.");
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
            getActivity().startActivity(intent);
            JSObject result = new JSObject();
            result.put("opened", true);
            call.resolve(result);
        } catch (Exception exception) {
            JSObject result = new JSObject();
            result.put("opened", false);
            result.put("message", "Kameranäkymää ei voitu avata.");
            call.resolve(result);
        }
    }

    private void denied(PluginCall call, String message) {
        JSObject result = new JSObject();
        result.put("opened", false);
        result.put("permissionState", "denied");
        result.put("message", message);
        call.resolve(result);
    }
}

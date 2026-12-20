package fi.frnit.tulenjohtolaskuri.ng;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class CameraGestureMathTest {
    @Test public void pinchZoomIsClampedToDeviceBounds() {
        assertEquals(1.0f, CameraGestureMath.clampZoom(1.0f, 0.1f, 1.0f, 4.0f), 0.001f);
        assertEquals(4.0f, CameraGestureMath.clampZoom(3.0f, 2.0f, 1.0f, 4.0f), 0.001f);
        assertEquals(2.0f, CameraGestureMath.clampZoom(1.0f, 2.0f, 1.0f, 4.0f), 0.001f);
    }
}

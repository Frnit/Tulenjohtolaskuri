package fi.frnit.tulenjohtolaskuri.ng;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class MeasurementViewMathTest {
    @Test public void fitCenterRejectsTopAndBottomBars() {
        MeasurementViewMath.Bounds image = MeasurementViewMath.fitCenterBounds(1080, 2400, 1920, 1080, 0);
        assertEquals(0f, image.left, 0.001f);
        assertEquals(896.25f, image.top, 0.001f);
        assertTrue(image.contains(500, 1200));
        assertFalse(image.contains(500, 100));
    }

    @Test public void quarterTurnUsesSwappedAspectRatio() {
        MeasurementViewMath.Bounds image = MeasurementViewMath.fitCenterBounds(1080, 2400, 1920, 1080, 90);
        assertEquals(0f, image.left, 0.001f);
        assertEquals(240f, image.top, 0.001f);
        assertEquals(1080f, image.right, 0.001f);
        assertEquals(2160f, image.bottom, 0.001f);
    }
}

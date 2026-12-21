package fi.frnit.tulenjohtolaskuri.ng;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

public class DistanceMeasurementMathTest {
    @Test public void knownHeightUsesFullSensorPitch() {
        // 1.8 m object, 4 mm lens, 6 x 4 mm sensor, 4000 x 3000 pixels.
        // A 600-pixel sensor separation is 0.8 mm on the sensor.
        double result = DistanceMeasurementMath.distanceMeters(
                1.8, 4.0, 6.0, 4.0, 4000, 3000,
                700, 300, 700, 900);
        assertEquals(9.0, result, 0.000001);
    }

    @Test public void rotationDoesNotChangeDistanceWhenPhysicalSeparationIsSame() {
        double result = DistanceMeasurementMath.distanceMeters(
                2.0, 5.0, 6.0, 4.0, 4000, 3000,
                200, 200, 533.3333333, 200);
        assertEquals(20.0, result, 0.000001);
    }

    @Test public void ninetyDegreeAxisSwapUsesTheOtherSensorPitch() {
        // 533.333 sensor pixels on the x axis is 0.8 mm, the same as 600 y pixels above.
        double result = DistanceMeasurementMath.distanceMeters(
                1.8, 4.0, 6.0, 4.0, 4000, 3000,
                200, 200, 733.3333333, 200);
        assertEquals(9.0, result, 0.000001);
    }

    @Test public void fourMeterCaseIsStableAcrossSensorAxes() {
        double vertical = DistanceMeasurementMath.distanceMeters(
                2.0, 4.0, 6.0, 4.0, 6000, 4000,
                2000, 1000, 2000, 3000);
        double horizontal = DistanceMeasurementMath.distanceMeters(
                2.0, 4.0, 6.0, 4.0, 6000, 4000,
                1000, 2000, 3000, 2000);
        assertEquals(4.0, vertical, 0.000001);
        assertEquals(4.0, horizontal, 0.000001);
    }

    @Test public void badInputsAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> DistanceMeasurementMath.distanceMeters(
                0, 4, 6, 4, 4000, 3000, 1, 1, 1, 10));
        assertThrows(IllegalArgumentException.class, () -> DistanceMeasurementMath.distanceMeters(
                1, 4, 6, 4, 4000, 3000, 1, 1, 1, 1));
    }
}

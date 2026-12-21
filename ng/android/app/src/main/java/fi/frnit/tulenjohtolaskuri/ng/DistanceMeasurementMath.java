package fi.frnit.tulenjohtolaskuri.ng;

/** Pinhole distance calculation for a known-height object in the local demo. */
public final class DistanceMeasurementMath {
    private DistanceMeasurementMath() { }

    public static double distanceMeters(double objectHeightMeters,
                                        double focalLengthMm,
                                        double sensorWidthMm,
                                        double sensorHeightMm,
                                        int pixelArrayWidth,
                                        int pixelArrayHeight,
                                        double x1, double y1, double x2, double y2) {
        if (!(objectHeightMeters > 0) || !(focalLengthMm > 0)
                || !(sensorWidthMm > 0) || !(sensorHeightMm > 0)
                || pixelArrayWidth <= 0 || pixelArrayHeight <= 0
                ) {
            throw new IllegalArgumentException("Puuttuva kameran mittatieto");
        }
        double dxMm = (x2 - x1) * sensorWidthMm / pixelArrayWidth;
        double dyMm = (y2 - y1) * sensorHeightMm / pixelArrayHeight;
        double observedMm = Math.hypot(dxMm, dyMm);
        if (!(observedMm > 0) || !Double.isFinite(observedMm)) {
            throw new IllegalArgumentException("Valintojen välinen korkeus on nolla");
        }
        double distance = focalLengthMm * objectHeightMeters / observedMm;
        if (!(distance > 0) || !Double.isFinite(distance)) {
            throw new IllegalArgumentException("Etäisyyttä ei voitu laskea");
        }
        return distance;
    }
}

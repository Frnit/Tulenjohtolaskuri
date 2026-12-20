package fi.frnit.tulenjohtolaskuri.ng;

/** Pure gesture math kept separate so zoom bounds can be tested without a camera. */
public final class CameraGestureMath {
    private CameraGestureMath() { }

    public static float clampZoom(float current, float scaleFactor, float min, float max) {
        if (min > max) throw new IllegalArgumentException("min zoom exceeds max zoom");
        float target = current * scaleFactor;
        return Math.max(min, Math.min(max, target));
    }
}

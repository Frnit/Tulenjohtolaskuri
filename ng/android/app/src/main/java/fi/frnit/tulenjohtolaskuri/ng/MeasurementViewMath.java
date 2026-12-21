package fi.frnit.tulenjohtolaskuri.ng;

/** FIT_CENTER image bounds in the view, including the preview rotation. */
public final class MeasurementViewMath {
    public static final class Bounds {
        public final float left, top, right, bottom;
        Bounds(float left, float top, float right, float bottom) {
            this.left = left; this.top = top; this.right = right; this.bottom = bottom;
        }
        public boolean contains(float x, float y) {
            return x >= left && x <= right && y >= top && y <= bottom;
        }
    }
    private MeasurementViewMath() { }

    public static Bounds fitCenterBounds(float viewWidth, float viewHeight,
                                         float cropWidth, float cropHeight,
                                         int rotationDegrees) {
        if (!(viewWidth > 0) || !(viewHeight > 0) || !(cropWidth > 0) || !(cropHeight > 0)) {
            throw new IllegalArgumentException("Kuvan koko puuttuu");
        }
        boolean quarterTurn = rotationDegrees == 90 || rotationDegrees == 270;
        float imageWidth = quarterTurn ? cropHeight : cropWidth;
        float imageHeight = quarterTurn ? cropWidth : cropHeight;
        float fit = Math.min(viewWidth / imageWidth, viewHeight / imageHeight);
        float width = imageWidth * fit;
        float height = imageHeight * fit;
        return new Bounds((viewWidth - width) / 2f, (viewHeight - height) / 2f,
                (viewWidth + width) / 2f, (viewHeight + height) / 2f);
    }
}

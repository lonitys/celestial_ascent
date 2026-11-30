package com.celestialascent.client.fx;

/**
 * The view's frustum as plain numbers, relative to the camera (the camera at the origin): six planes {@code a x + b y +
 * c z + d >= 0} inside. The renderer fills it once per frame from the projection and view matrices, so the painters stay
 * free of game classes and their tests run without one (no view: nothing is culled).
 */
public final class FxView {
    private final double[] planes = new double[24];

    /** Sets plane {@code i} (0 to 5): inside where {@code a x + b y + c z + d >= 0} (camera relative). */
    public void plane(int i, double a, double b, double c, double d) {
        double l = Math.sqrt(a * a + b * b + c * c);
        if (l < 1e-12) l = 1;
        planes[i * 4] = a / l;
        planes[i * 4 + 1] = b / l;
        planes[i * 4 + 2] = c / l;
        planes[i * 4 + 3] = d / l;
    }

    /** Whether any of a box (camera relative) may be in view: no plane has it wholly outside. */
    public boolean sees(double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {
        for (int i = 0; i < 24; i += 4) {
            double a = planes[i], b = planes[i + 1], c = planes[i + 2];
            // the box's corner farthest along the plane's normal
            double x = a >= 0 ? maxX : minX, y = b >= 0 ? maxY : minY, z = c >= 0 ? maxZ : minZ;
            if (a * x + b * y + c * z + planes[i + 3] < 0) return false;
        }
        return true;
    }
}

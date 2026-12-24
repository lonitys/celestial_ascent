package com.celestialascent.boss;

import net.minecraft.util.Mth;

/**
 * Cuts a convex polygon along the block-column grid (Sutherland-Hodgman), for warning zones laid on uneven ground
 * (client/WarningZoneRenderer). Pure geometry, no client classes, so GameTests check it. Polygons are
 * {x[], z[], u[], alpha[]} with x and z relative to an origin; attributes are interpolated linearly at every cut, which
 * is exact for attributes that are affine over the polygon. The polygon is cut into block rows first, then each row
 * into the columns it actually reaches. Pieces with (nearly) no area are dropped, so a shape whose edge lies exactly on
 * a column edge leaves no sliver in the next column.
 */
public final class CarpetCut {
    /** Pieces smaller than this (square blocks) are dropped. */
    public static final float MIN_AREA = 1e-5f;
    /** Most corners a polygon may have: a convex quad cut by four sides has at most 8. */
    public static final int MAX_CORNERS = 16;

    /** Receives each piece: its corners (valid until the next piece), its block column and that column's sides. */
    public interface Sink {
        void piece(float[][] poly, int n, int bx, int bz, float west, float east, float north, float south);
    }

    private final float[][] row = new float[4][MAX_CORNERS], tmp = new float[4][MAX_CORNERS], cell = new float[4][MAX_CORNERS];

    /** Cuts polygon {@code poly} (n corners, relative to (originX, originZ)) into one piece per block column it covers. */
    public void cut(float[][] poly, int n, double originX, double originZ, Sink sink) {
        float minZ = poly[1][0], maxZ = poly[1][0];
        for (int i = 1; i < n; i++) {
            minZ = Math.min(minZ, poly[1][i]);
            maxZ = Math.max(maxZ, poly[1][i]);
        }
        for (int bz = Mth.floor(originZ + minZ), lastZ = Mth.floor(originZ + maxZ); bz <= lastZ; bz++) {
            float north = (float) (bz - originZ), south = north + 1;
            int r = clip(poly, n, tmp, false, north, true);
            r = clip(tmp, r, row, false, south, false);
            if (r < 3) continue;
            float lo = row[0][0], hi = row[0][0];
            for (int i = 1; i < r; i++) {
                lo = Math.min(lo, row[0][i]);
                hi = Math.max(hi, row[0][i]);
            }
            for (int bx = Mth.floor(originX + lo), lastX = Mth.floor(originX + hi); bx <= lastX; bx++) {
                float west = (float) (bx - originX), east = west + 1;
                int m = clip(row, r, tmp, true, west, true);
                m = clip(tmp, m, cell, true, east, false);
                if (m < 3 || area(cell, m) < MIN_AREA) continue;
                sink.piece(cell, m, bx, bz, west, east, north, south);
            }
        }
    }

    /**
     * One Sutherland-Hodgman step: the part of polygon {@code src} (n corners) on one side of x = bound (or z = bound)
     * into {@code dst}; returns its corner count. New corners lie exactly on the bound, so a piece's edges along its
     * column's sides can be found by comparing with the bound.
     */
    public static int clip(float[][] src, int n, float[][] dst, boolean alongX, float bound, boolean keepAbove) {
        if (n < 3) return 0;
        float[] sx = src[0], sz = src[1], su = src[2], sa = src[3], dx = dst[0], dz = dst[1], du = dst[2], da = dst[3];
        float[] axis = alongX ? sx : sz;
        int m = 0;
        for (int i = 0; i < n; i++) {
            int j = i + 1 == n ? 0 : i + 1;
            float ci = axis[i] - bound, cj = axis[j] - bound;
            if (!keepAbove) {
                ci = -ci;
                cj = -cj;
            }
            if (ci >= 0) {
                dx[m] = sx[i];
                dz[m] = sz[i];
                du[m] = su[i];
                da[m] = sa[i];
                m++;
            }
            if ((ci >= 0) != (cj >= 0)) {
                float t = ci / (ci - cj);
                dx[m] = alongX ? bound : sx[i] + (sx[j] - sx[i]) * t;
                dz[m] = alongX ? sz[i] + (sz[j] - sz[i]) * t : bound;
                du[m] = su[i] + (su[j] - su[i]) * t;
                da[m] = sa[i] + (sa[j] - sa[i]) * t;
                m++;
            }
        }
        return m;
    }

    /** Unsigned area of a polygon (shoelace). */
    public static float area(float[][] poly, int n) {
        float[] x = poly[0], z = poly[1];
        float a = 0;
        for (int i = 0; i < n; i++) {
            int j = i + 1 == n ? 0 : i + 1;
            a += x[i] * z[j] - x[j] * z[i];
        }
        return Math.abs(a) / 2;
    }
}

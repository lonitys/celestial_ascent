package com.celestialascent.client.fx;

import com.celestialascent.client.fx.FxBackend.Layer;
import com.celestialascent.client.fx.FxBackend.Sprite;
import com.celestialascent.core.Fx2;
import com.celestialascent.core.Fx2.Spec;
import com.celestialascent.core.Fx2Shapes;

/**
 * Draws debris ({@link Fx2.Kind#DEBRIS}): each piece where {@link Fx2Shapes#debris} puts it (a closed-form arc, bounces
 * and slide, tumbling), as an opaque box in {@link Layer#SOLID} (depth written, drawn before the sheets) with a piece of a
 * block texture at a block's texel size and its faces shaded by how they face the light, or a feather as a flat
 * cutout. A lava bomb glows and crusts over after it lands, trailing embers while it flies; a star fragment glows with a
 * sparkling trail; an ice shard glints. The trails and glows are additive ({@link Layer#GLOW}), at the arc's own earlier
 * points. Each quality draws a share of the pieces, the lower qualities' exactly some of the higher ones'. Version
 * independent; one instance per thread.
 */
final class DebrisPainter {
    /** Share of the spec's pieces each quality draws (nested): low, medium, high, ultra. */
    private static final float[] SHARE = {0.35f, 0.6f, 1f, 1.5f};
    /** Earlier points of a trail. */
    static final int TRAIL = 6;
    private static final float LX, LY, LZ;

    static {
        float l = (float) Math.sqrt(0.3 * 0.3 + 1 + 0.45 * 0.45);
        LX = 0.3f / l;
        LY = 1 / l;
        LZ = 0.45f / l;
    }

    private final double[] p = new double[Fx2Shapes.PIECE], e = new double[Fx2Shapes.PIECE];
    private final float[] corners = new float[24];
    private final float[] q = new float[20];
    private final int[] c = new int[4];

    /** How many pieces a quality draws. */
    static int pieces(Spec s, FxQuality quality, FxForm form) {
        double share = form == FxForm.SILHOUETTE ? 0.25 : SHARE[quality.ordinal()];
        return (int) Math.ceil(Fx2Shapes.debrisCount(s) * share - 1e-9);
    }

    /**
     * The most vertices one piece draws: a box's six faces (a feather one quad), and its glow and trail or glint; a big
     * lava bomb ({@link #BOULDER} or more: a meteor, a glob) its crust's three lumps too and a longer trail.
     */
    private static int perPiece(Spec s, Fx2.Piece piece, FxForm form) {
        boolean sil = form == FxForm.SILHOUETTE;
        return switch (piece) {
            case FEATHER -> 4;
            case LAVA_BOMB -> boulder(s) ? 24 * 4 + (sil ? 4 : 4 * (1 + TRAIL_LONG) + 4 * 3 * TRAIL_LONG) : 24 + (sil ? 4 : 4 * (1 + TRAIL));
            case STAR -> 24 + (sil ? 4 : 4 * (1 + TRAIL));
            case ICE_SHARD -> 24 + (sil ? 0 : s.color() != 0 ? 8 : 4);
            default -> 24;
        };
    }

    static int estimate(Spec s, FxQuality quality, FxForm form) {
        Fx2.Piece piece = Fx2Shapes.debrisPiece(s);
        return piece == null ? 0 : pieces(s, quality, form) * perPiece(s, piece, form);
    }

    /** A lava bomb this big (its spec's size, blocks) or more is a molten boulder: crusted lumps round its glowing core. */
    static final double BOULDER = 0.5;
    /** A boulder's trail: twice as many embers, farther apart. */
    static final int TRAIL_LONG = 12;

    private static boolean boulder(Spec s) {
        return s.inner() >= BOULDER;
    }

    /** A boulder's crust lumps: their offsets from its middle along its own axes, and their half sizes (shares of its scale). */
    private static final double[][] LUMPS = {{0.2, 0.18, -0.06, 0.3, 0.26, 0.28}, {-0.22, -0.04, 0.17, 0.27, 0.3, 0.25},
            {0.02, -0.2, -0.2, 0.29, 0.24, 0.3}};

    /** Draws the debris {@code t} ticks into it, faded by {@code fade} (pieces shrink away), in {@code light} (packed). */
    void paint(FxBackend be, Spec s, double t, float fade, FxQuality quality, FxForm form, double cx, double cy, double cz, int light) {
        Fx2.Piece piece = Fx2Shapes.debrisPiece(s);
        if (piece == null || fade <= 0.01f) return;
        boolean sil = form == FxForm.SILHOUETTE;
        int n = pieces(s, quality, form);
        Sprite glow = be.sprite(FxSprites.GLOW), spark = be.sprite(FxSprites.SPARK);
        int tint = s.color();
        for (int i = 0; i < n; i++) {
            if (!Fx2Shapes.debris(s, i, t, p)) continue;
            double scale = p[Fx2Shapes.P_SCALE] * (0.35 + 0.65 * fade);
            double h = p[Fx2Shapes.P_HASH];
            float px = (float) (p[Fx2Shapes.PX] - cx), py = (float) (p[Fx2Shapes.PY] - cy), pz = (float) (p[Fx2Shapes.PZ] - cz);
            switch (piece) {
                case FEATHER -> feather(be, px, py, pz, scale, tint != 0 ? FxBackend.FULL_BRIGHT : light, tint); // tinted: of light
                case ROCK -> {
                    if (tint == 0) {
                        box(be, px, py, pz, scale * (0.5 + 0.1 * h), scale * (0.38 + 0.08 * h), scale * (0.46 - 0.06 * h),
                                be.sprite(h < 0.55 ? FxSprites.COBBLESTONE : FxSprites.DEEPSLATE), h, 1, 1, 1, false, light);
                    } else { // a tinted rock (the Magma Titan's obsidian shards): deepslate in its colour, a little brighter
                        float r = Math.min(1, ((tint >> 16) & 255) / 255f * 1.6f), g = Math.min(1, ((tint >> 8) & 255) / 255f * 1.6f),
                                b = Math.min(1, (tint & 255) / 255f * 1.6f);
                        box(be, px, py, pz, scale * (0.5 + 0.1 * h), scale * (0.38 + 0.08 * h), scale * (0.46 - 0.06 * h),
                                be.sprite(FxSprites.DEEPSLATE), h, r, g, b, false, light);
                    }
                }
                case END_STONE -> box(be, px, py, pz, scale * (0.5 + 0.1 * h), scale * (0.4 + 0.08 * h), scale * 0.45,
                        be.sprite(FxSprites.END_STONE), h, 1, 1, 1, false, light);
                case ARMOR -> {
                    float r = tint != 0 ? ((tint >> 16) & 255) / 255f : 1, g = tint != 0 ? ((tint >> 8) & 255) / 255f : 1,
                            b = tint != 0 ? (tint & 255) / 255f : 1;
                    box(be, px, py, pz, scale * 0.5, scale * 0.09, scale * 0.38, be.sprite(FxSprites.IRON_BLOCK), h, r, g, b, false, light);
                }
                case ICE_SHARD -> {
                    if (tint != 0) { // tinted: pale ice in its own light, a soft glow round it (it reads light by day and night)
                        float r = ((tint >> 16) & 255) / 255f, g = ((tint >> 8) & 255) / 255f, b = (tint & 255) / 255f;
                        box(be, px, py, pz, scale * 0.13, scale * 0.13, scale * 0.55, be.sprite(FxSprites.PACKED_ICE), h, r, g, b, true,
                                FxBackend.FULL_BRIGHT);
                        if (!sil) flare(be, glow, px, py, pz, (float) (scale * 0.9), SheetPainter.argb(0.45f * fade, r * 0.8f, g * 0.9f, b));
                    } else {
                        box(be, px, py, pz, scale * 0.13, scale * 0.13, scale * 0.55, be.sprite(FxSprites.PACKED_ICE), h, 0.9f, 0.96f, 1f,
                                false, light);
                    }
                    if (!sil) { // now and then a glint off a face
                        double tw = Math.pow(Math.max(0, Math.sin(t * 0.7 + 11 * h)), 8);
                        if (tw > 0.02) flare(be, spark, px, py, pz, (float) (scale * 0.55), SheetPainter.argb((float) (0.85 * tw * fade), 1, 1, 1));
                    }
                }
                case LAVA_BOMB -> {
                    float heat = (float) p[Fx2Shapes.P_HEAT];
                    float r = 0.3f + 0.7f * heat, g = 0.16f + 0.84f * heat, b = 0.1f + 0.9f * heat;
                    boolean big = boulder(s);
                    double core = big ? 0.36 : 0.42;
                    box(be, px, py, pz, scale * core, scale * (core - 0.02), scale * (core + 0.02), be.sprite(FxSprites.LAVA_STILL), h, r, g, b,
                            heat > 0.45f, heat > 0.45f ? FxBackend.FULL_BRIGHT : light);
                    if (big && !sil) { // molten rock: crusted lumps of basalt round its glowing core, the lava showing between them
                        Sprite crust = be.sprite(FxSprites.DEEPSLATE);
                        for (double[] l : LUMPS) {
                            float ox = (float) (scale * (p[Fx2Shapes.P_AX] * l[0] + p[Fx2Shapes.P_AY] * l[1] + p[Fx2Shapes.P_AZ] * l[2]));
                            float oy = (float) (scale * (p[Fx2Shapes.P_AX + 1] * l[0] + p[Fx2Shapes.P_AY + 1] * l[1] + p[Fx2Shapes.P_AZ + 1] * l[2]));
                            float oz = (float) (scale * (p[Fx2Shapes.P_AX + 2] * l[0] + p[Fx2Shapes.P_AY + 2] * l[1] + p[Fx2Shapes.P_AZ + 2] * l[2]));
                            box(be, px + ox, py + oy, pz + oz, scale * l[3], scale * l[4], scale * l[5], crust, h + l[0], 0.55f, 0.42f, 0.38f,
                                    false, light);
                        }
                    }
                    glowAndTrail(be, s, i, t, glow, scale, heat, 1f, 0.5f, 0.14f, sil, cx, cy, cz, fade);
                }
                case STAR -> {
                    box(be, px, py, pz, scale * 0.32, scale * 0.32, scale * 0.32, be.sprite(FxSprites.WHITE), h, 1f, 0.96f, 0.82f, true,
                            FxBackend.FULL_BRIGHT);
                    glowAndTrail(be, s, i, t, sil ? glow : spark, scale, 1, 1f, 0.92f, 0.7f, sil, cx, cy, cz, fade);
                }
            }
        }
    }

    /**
     * A glow round a hot piece, and while it flies a trail at its arc's earlier points (each smaller and fainter),
     * additive.
     */
    private void glowAndTrail(FxBackend be, Spec s, int i, double t, Sprite sprite, double scale, float heat, float r, float g, float b,
                              boolean sil, double cx, double cy, double cz, float fade) {
        float px = (float) (p[Fx2Shapes.PX] - cx), py = (float) (p[Fx2Shapes.PY] - cy), pz = (float) (p[Fx2Shapes.PZ] - cz);
        float a = 0.55f * heat * fade;
        if (a > 0.01f) flare(be, be.sprite(FxSprites.GLOW), px, py, pz, (float) (scale * 1.4), SheetPainter.argb(a, r, g, b));
        if (sil || p[Fx2Shapes.P_LANDED] > 0) return;
        boolean big = Fx2Shapes.debrisPiece(s) == Fx2.Piece.LAVA_BOMB && boulder(s);
        if (big) streak(be, s, i, t, scale, heat, cx, cy, cz, fade);
        int trail = big ? TRAIL_LONG : TRAIL;
        double gap = big ? 1.2 : 0.9;
        for (int k = 1; k <= trail; k++) {
            if (!Fx2Shapes.debris(s, i, t - k * gap, e) || e[Fx2Shapes.P_LANDED] > 0) break;
            float fk = 1 - k / (trail + 1f);
            float ta = 0.5f * fk * heat * fade;
            if (ta < 0.01f) break;
            flare(be, sprite, (float) (e[Fx2Shapes.PX] - cx), (float) (e[Fx2Shapes.PY] - cy), (float) (e[Fx2Shapes.PZ] - cz),
                    (float) (scale * (0.25 + 0.4 * fk)), SheetPainter.argb(ta, r, g * (0.75f + 0.25f * fk), b));
        }
    }

    /** A boulder's streak: its trail's earlier points, and how wide the streak is at each (a share of the piece's size). */
    private final double[] sx = new double[TRAIL_LONG + 1], sy = new double[TRAIL_LONG + 1], sz = new double[TRAIL_LONG + 1];

    /**
     * A meteor's continuous trail (a boulder in flight): a tapered streak through its arc's earlier points, facing the
     * camera, white-hot and wide at the rock, cooling through orange and red as it narrows (additive), and a dark smoke
     * streak over its back half (blended), the embers dotted along it as before.
     */
    private void streak(FxBackend be, Spec s, int i, double t, double scale, float heat, double cx, double cy, double cz, float fade) {
        int n = 0;
        sx[0] = p[Fx2Shapes.PX];
        sy[0] = p[Fx2Shapes.PY];
        sz[0] = p[Fx2Shapes.PZ];
        for (int k = 1; k <= TRAIL_LONG; k++) {
            if (!Fx2Shapes.debris(s, i, t - k * 1.2, e) || e[Fx2Shapes.P_LANDED] > 0) break;
            sx[k] = e[Fx2Shapes.PX];
            sy[k] = e[Fx2Shapes.PY];
            sz[k] = e[Fx2Shapes.PZ];
            n = k;
        }
        Sprite white = be.sprite(FxSprites.GLOW), smoke = be.sprite(FxSprites.CLOUD);
        for (int k = 0; k < n; k++) {
            float f0 = k / (float) TRAIL_LONG, f1 = (k + 1) / (float) TRAIL_LONG;
            float w0 = (float) (scale * (0.62 * (1 - f0) + 0.08)), w1 = (float) (scale * (0.62 * (1 - f1) + 0.08));
            float a0 = heat * fade * (1 - f0), a1 = heat * fade * (1 - f1);
            int c0 = SheetPainter.argb(0.85f * a0, 1f, 0.82f - 0.5f * f0, 0.4f - 0.35f * f0), c1 = SheetPainter.argb(0.85f * a1, 1f, 0.82f - 0.5f * f1, 0.4f - 0.35f * f1);
            ribbon(be, Layer.GLOW, white, k, w0, w1, c0, c1, cx, cy, cz, FxBackend.FULL_BRIGHT);
            // and blended under it, so it keeps its fire's colour against a bright sky (additive alone went white there)
            ribbon(be, Layer.SHEET, white, k, w0 * 0.8f, w1 * 0.8f, SheetPainter.argb(0.55f * a0, 1f, 0.55f - 0.3f * f0, 0.15f),
                    SheetPainter.argb(0.55f * a1, 1f, 0.55f - 0.3f * f1, 0.15f), cx, cy, cz, FxBackend.FULL_BRIGHT);
            float s0 = fade * 0.55f * (float) Fx2Shapes.smooth(0.15, 0.5, f0) * (1 - f0), s1 = fade * 0.55f * (float) Fx2Shapes.smooth(0.15, 0.5, f1) * (1 - f1);
            ribbon(be, Layer.SHEET, smoke, k, w0 * 1.5f, w1 * 1.9f, SheetPainter.argb((float) s0, 0.22f, 0.2f, 0.19f),
                    SheetPainter.argb(s1, 0.22f, 0.2f, 0.19f), cx, cy, cz, 0xF000F0);
        }
    }

    /** One quad of a streak between its points k and k+1, facing the camera, {@code w0} and {@code w1} wide. */
    private void ribbon(FxBackend be, Layer layer, Sprite sp, int k, float w0, float w1, int c0, int c1, double cx, double cy, double cz,
                        int light) {
        double ax = sx[k] - cx, ay = sy[k] - cy, az = sz[k] - cz, bx = sx[k + 1] - cx, by = sy[k + 1] - cy, bz = sz[k + 1] - cz;
        double dx = bx - ax, dy = by - ay, dz = bz - az;
        double mx = (ax + bx) * 0.5, my = (ay + by) * 0.5, mz = (az + bz) * 0.5;
        double qx = dy * mz - dz * my, qy = dz * mx - dx * mz, qz = dx * my - dy * mx, ql = Math.sqrt(qx * qx + qy * qy + qz * qz);
        if (ql < 1e-6) return;
        qx /= ql;
        qy /= ql;
        qz /= ql;
        float u0 = sp.u(0), u1 = sp.u(1), v0 = sp.v((float) (k % 2) * 0.5f), v1 = sp.v((float) (k % 2) * 0.5f + 0.5f);
        putV(0, (float) (ax - qx * w0), (float) (ay - qy * w0), (float) (az - qz * w0), u0, v0);
        putV(1, (float) (ax + qx * w0), (float) (ay + qy * w0), (float) (az + qz * w0), u1, v0);
        putV(2, (float) (bx + qx * w1), (float) (by + qy * w1), (float) (bz + qz * w1), u1, v1);
        putV(3, (float) (bx - qx * w1), (float) (by - qy * w1), (float) (bz - qz * w1), u0, v1);
        c[0] = c[1] = c0;
        c[2] = c[3] = c1;
        be.quad(layer, q, c, light);
    }

    private void putV(int corner, float x, float y, float z, float u, float v) {
        int o = corner * 5;
        q[o] = x;
        q[o + 1] = y;
        q[o + 2] = z;
        q[o + 3] = u;
        q[o + 4] = v;
    }

    /**
     * A box of half-sizes (sx, sy, sz) along the piece's axes, a piece of {@code sprite} on each face at a block's texel
     * size (picked by the piece's number), its faces shaded by how they face the light (unless it glows).
     */
    private void box(FxBackend be, float px, float py, float pz, double sx, double sy, double sz, Sprite sprite, double h, float r,
                     float g, float b, boolean glows, int light) {
        double[] a = p;
        int ax = Fx2Shapes.P_AX, ay = Fx2Shapes.P_AY, az = Fx2Shapes.P_AZ;
        for (int k = 0; k < 8; k++) {
            double fx = (k & 1) == 0 ? -sx : sx, fy = (k & 2) == 0 ? -sy : sy, fz = (k & 4) == 0 ? -sz : sz;
            corners[k * 3] = (float) (px + a[ax] * fx + a[ay] * fy + a[az] * fz);
            corners[k * 3 + 1] = (float) (py + a[ax + 1] * fx + a[ay + 1] * fy + a[az + 1] * fz);
            corners[k * 3 + 2] = (float) (pz + a[ax + 2] * fx + a[ay + 2] * fy + a[az + 2] * fz);
        }
        // each face: its corners, its normal (an axis, signed), the two sizes across it
        for (int face = 0; face < 6; face++) {
            int[] fc = FACES[face];
            int axis = face / 2 == 0 ? ax : face / 2 == 1 ? ay : az;
            float sign = face % 2 == 0 ? -1 : 1;
            float nx = (float) a[axis] * sign, ny = (float) a[axis + 1] * sign, nz = (float) a[axis + 2] * sign;
            float shade = glows ? 1 : 0.5f + 0.5f * Math.max(0, nx * LX + ny * LY + nz * LZ);
            double w1 = face / 2 == 0 ? sy : sx, w2 = face / 2 == 2 ? sy : sz;
            float fu = (float) Math.min(1, 2 * w1), fv = (float) Math.min(1, 2 * w2);
            float ou = (float) ((1 - fu) * Fx2Shapes.hash(Double.doubleToLongBits(h), face, 1)),
                    ov = (float) ((1 - fv) * Fx2Shapes.hash(Double.doubleToLongBits(h), face, 2));
            float u0 = sprite.u(ou), u1 = sprite.u(ou + fu), v0 = sprite.v(ov), v1 = sprite.v(ov + fv);
            set(0, fc[0], u0, v0);
            set(1, fc[1], u1, v0);
            set(2, fc[2], u1, v1);
            set(3, fc[3], u0, v1);
            c[0] = c[1] = c[2] = c[3] = SheetPainter.argb(1, r * shade, g * shade, b * shade);
            be.quad(Layer.SOLID, q, c, light);
        }
    }

    /** -x, +x, -y, +y, -z, +z: corner indices (bit 0 +x, bit 1 +y, bit 2 +z) around each face. */
    private static final int[][] FACES = {{0, 2, 6, 4}, {1, 5, 7, 3}, {0, 4, 5, 1}, {2, 3, 7, 6}, {0, 1, 3, 2}, {4, 6, 7, 5}};

    /**
     * A feather: one flat quad (both sides show) along its quill and across, the sprite's cutout; white, or tinted by the
     * spec's colour ({@code tint}, then drawn full bright by the caller: a feather of light).
     */
    private void feather(FxBackend be, float px, float py, float pz, double scale, int light, int tint) {
        Sprite sprite = be.sprite(FxSprites.FEATHER);
        double hs = scale * 0.7;
        int ax = Fx2Shapes.P_AX, az = Fx2Shapes.P_AZ;
        for (int k = 0; k < 4; k++) {
            double fa = (k == 1 || k == 2) ? hs : -hs, fb = (k >= 2) ? hs : -hs;
            q[k * 5] = (float) (px + p[ax] * fa + p[az] * fb);
            q[k * 5 + 1] = (float) (py + p[ax + 1] * fa + p[az + 1] * fb);
            q[k * 5 + 2] = (float) (pz + p[ax + 2] * fa + p[az + 2] * fb);
            q[k * 5 + 3] = (k == 1 || k == 2) ? sprite.u1() : sprite.u0();
            q[k * 5 + 4] = k >= 2 ? sprite.v1() : sprite.v0();
        }
        float r = tint != 0 ? ((tint >> 16) & 255) / 255f : 0.96f, g = tint != 0 ? ((tint >> 8) & 255) / 255f : 0.96f,
                b = tint != 0 ? (tint & 255) / 255f : 0.97f;
        c[0] = c[1] = c[2] = c[3] = SheetPainter.argb(1, r, g, b);
        be.quad(Layer.SOLID, q, c, light);
    }

    /** A soft glow or sparkle facing the camera at a point (camera relative). */
    private void flare(FxBackend be, Sprite sprite, float x, float y, float z, float radius, int argb) {
        float l = (float) Math.sqrt(x * x + y * y + z * z);
        if (l < 0.2f || radius < 0.005f) return;
        float vx = x / l, vy = y / l, vz = z / l;
        float rx = -vz, rz = vx, rl = (float) Math.sqrt(rx * rx + rz * rz);
        if (rl < 1e-4f) {
            rx = 1;
            rz = 0;
            rl = 1;
        }
        rx /= rl;
        rz /= rl;
        float ux = -rz * vy, uy = rz * vx - rx * vz, uz = rx * vy;
        put(0, x - rx * radius - ux * radius, y - uy * radius, z - rz * radius - uz * radius, sprite.u0(), sprite.v0());
        put(1, x + rx * radius - ux * radius, y - uy * radius, z + rz * radius - uz * radius, sprite.u1(), sprite.v0());
        put(2, x + rx * radius + ux * radius, y + uy * radius, z + rz * radius + uz * radius, sprite.u1(), sprite.v1());
        put(3, x - rx * radius + ux * radius, y + uy * radius, z - rz * radius + uz * radius, sprite.u0(), sprite.v1());
        c[0] = c[1] = c[2] = c[3] = argb;
        be.quad(Layer.GLOW, q, c, FxBackend.FULL_BRIGHT);
    }

    private void set(int k, int corner, float u, float v) {
        put(k, corners[corner * 3], corners[corner * 3 + 1], corners[corner * 3 + 2], u, v);
    }

    private void put(int k, float x, float y, float z, float u, float v) {
        q[k * 5] = x;
        q[k * 5 + 1] = y;
        q[k * 5 + 2] = z;
        q[k * 5 + 3] = u;
        q[k * 5 + 4] = v;
    }
}

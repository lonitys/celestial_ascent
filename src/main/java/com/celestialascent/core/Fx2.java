package com.celestialascent.core;

import net.minecraft.world.phys.Vec3;

/**
 * Real effects (Fx 2.0): a boss describes an effect, every client draws it as real geometry with the vanilla textures
 * (client.fx.FxRenderer). The server never simulates it: an effect is a pure function of its {@link Spec} and the ticks
 * since it started ({@link Fx2Shapes}), so every client draws the same thing at the same moment, and a player who comes
 * along later sees it at the right point instead of from the start.
 *
 * <p>Start one from a boss with {@code CelestialBoss.fx(spec)}, which returns a {@link Handle} ({@code stop()} ends it
 * early). The specs are plain values made by the builders below:
 * <pre>{@code
 * Fx2.Handle wave = fx(Fx2.wave(from, to, 3.5, 4, 30));                // water by default
 * fx(Fx2.pool(floor(position()), 6, 80).material(Fx2.Material.LAVA));
 * fx(Fx2.bolt(sky, strike, 6).color(0xBFD8FF));
 * }</pre>
 *
 * <p>The effects only show what happens; hits stay zone based on the server. Where an effect moves (a wave's crest, a
 * jet's head) the hit logic reads the same {@link Fx2Hits} function the renderer draws with, so what players see
 * moving and what hits them cannot drift apart.
 */
public final class Fx2 {
    private Fx2() {}

    /**
     * The shapes. The first six are sheets (a deformable textured mesh), the last two lightning.
     *
     * <p><b>Append only.</b> A kind's id on the wire is its ordinal ({@code BossFxPayload}): new kinds go at the end, none
     * is ever reordered or removed. A client that gets an id it does not know drops that effect ({@link #byId} null) and
     * logs it once, so an old client never draws a new kind as an old one. Bump the payload registrar version
     * ({@code core.Net}) whenever the payload's layout changes.
     */
    public enum Kind {
        /** A wave crest that rises, travels from {@code from} to {@code to}, curls, breaks into foam and drains. */
        WAVE,
        /** A wall of the material standing along the line {@code from} to {@code to}: rises, holds, falls. */
        WALL,
        /** A spinning cone around the axis {@code from} (narrow end) to {@code to} (wide end). */
        FUNNEL,
        /** A jet along a path from {@code from} to {@code to}: its head shoots out, it holds, its tail follows. */
        TUBE,
        /** A flat disc (or ring) on the ground with ripples: spreads, holds, shrinks. */
        POOL,
        /** A dome (or a whole bubble) over {@code from}: grows with a wobble, holds, pops. */
        DOME,
        /** Branching lightning from {@code from} (the sky) to {@code to} (the strike), flickering for its few ticks. */
        BOLT,
        /** A crackling arc between two points (chain lightning, zaps, tethers): no branches, re-forms every 2 ticks. */
        ARC;

        private static final Kind[] VALUES = values();

        /** Whether it is drawn as a sheet (a deformable textured mesh): named kinds only, so a new kind is no sheet by default. */
        public boolean isSheet() {
            return switch (this) {
                case WAVE, WALL, FUNNEL, TUBE, POOL, DOME -> true;
                default -> false;
            };
        }

        /** The kind with this id (its ordinal), or null for an id this version does not know. */
        public static Kind byId(int id) {
            return id >= 0 && id < VALUES.length ? VALUES[id] : null;
        }
    }

    /**
     * What a sheet is made of (FX-2 adds the mod's own nebula and void). Bolts take only their colour.
     *
     * <p><b>Append only</b>, as {@link Kind}: the id on the wire is the ordinal; an unknown id is dropped by the client.
     */
    public enum Material {
        /** water_still / water_flow, tinted by the biome's water colour (or {@link Spec#color}), white foam band. */
        WATER,
        /** lava_still / lava_flow, full bright, with a pulsing glow and a hot band. */
        LAVA,
        /** ice, translucent, a frost band and sparkles. */
        ICE,
        /** Radiant light: full bright, additive, gold to white. */
        LIGHT;

        private static final Material[] VALUES = values();

        /** The material with this id (its ordinal), or null for an id this version does not know. */
        public static Material byId(int id) {
            return id >= 0 && id < VALUES.length ? VALUES[id] : null;
        }
    }

    // ---- flags -----------------------------------------------------------------------------------------------

    /** No foam or glow band. */
    public static final int NO_BAND = 1;
    /** A funnel spins counter-clockwise seen from above (default: clockwise). */
    public static final int COUNTER_CLOCKWISE = 1 << 1;
    /** A dome is a whole bubble, centred {@code height} above {@code from}. */
    public static final int SPHERE = 1 << 2;
    /** A bolt lights the sky near its strike (the hook is in FxRenderer; the flash itself comes with FX-2). */
    public static final int FLASH = 1 << 3;
    /**
     * A funnel is a whirlpool ({@link #whirlpool}): a wide, shallow bowl on the ground sloping into a dark eye, spiral
     * foam arms turning on it, and a spout rising from the eye as high as its axis is long (none below half a block).
     */
    public static final int VORTEX = 1 << 4;
    private static final int QUALITY_SHIFT = 8;
    private static final int QUALITY_BITS = 7 << QUALITY_SHIFT;
    /** Every flag bit a spec may carry (others are dropped by {@link Spec#sanitized}). */
    private static final int KNOWN_FLAGS = NO_BAND | COUNTER_CLOCKWISE | SPHERE | FLASH | VORTEX | QUALITY_BITS;

    /** Gap mask with every lane filled (no gaps): the default of waves and walls. */
    public static final int NO_GAPS = -1;
    /** Lanes of a gap mask across a wave (left to right, seen along its travel) or along a wall (from {@code from}). */
    public static final int LANES = 32;

    /** Longest effect a spec may describe (10 minutes). */
    public static final int MAX_TICKS = 12_000;
    /** Largest width, height or inner size, and longest distance between {@code from} and {@code to}. */
    public static final double MAX_SIZE = 64, MAX_SPAN = 128;
    /** Farthest a position may lie from the origin on any axis (the world's hard edge, Level.MAX_LEVEL_SIZE). */
    public static final double MAX_COORD = 3.0E7;

    /**
     * The description of one effect. Positions are world coordinates; sizes in blocks. What the three sizes mean
     * depends on the kind (see the builders):
     * <ul>
     *   <li>{@code width}: a wave's half-width, a wall's thickness, a funnel's top radius, a tube's start radius, a pool's
     *       or dome's radius, a bolt's glow width;</li>
     *   <li>{@code height}: a wave's or wall's height, a funnel's height (its axis is {@code from} to {@code to}), a
     *       tube's arc (how far its middle bulges up), a pool's ripple height, a dome's vertical radius;</li>
     *   <li>{@code inner}: a funnel's bottom radius, a tube's end radius (0: as at the start), a pool's inner radius (a
     *       ring), a bolt's core width.</li>
     * </ul>
     *
     * @param ticks  how long it runs: for a wave its travel (it breaks and drains in {@link Fx2Hits#WAVE_BREAK} more
     *               ticks), for every other kind its whole life
     * @param color  0xRRGGBB tint, or 0 for the material's own (water: the biome's water colour; bolts: white-blue)
     * @param seed   the noise and the bolt's branches; 0 lets {@code CelestialBoss.fx} pick one
     * @param mask   gaps of a wave or wall: bit i set means lane i (of {@link #LANES}) is filled
     * @param flags  {@link #NO_BAND}, {@link #COUNTER_CLOCKWISE}, {@link #SPHERE}, {@link #FLASH}
     */
    public record Spec(Kind kind, Material material, Vec3 from, Vec3 to, float width, float height, float inner,
                       int ticks, int color, long seed, int mask, int flags) {

        public Spec material(Material m) {
            return new Spec(kind, m, from, to, width, height, inner, ticks, color, seed, mask, flags);
        }

        /** 0xRRGGBB tint (0: the material's own colour). */
        public Spec color(int rgb) {
            return new Spec(kind, material, from, to, width, height, inner, ticks, rgb & 0xFFFFFF, seed, mask, flags);
        }

        public Spec seed(long s) {
            return new Spec(kind, material, from, to, width, height, inner, ticks, color, s, mask, flags);
        }

        public Spec width(double w) {
            return new Spec(kind, material, from, to, (float) w, height, inner, ticks, color, seed, mask, flags);
        }

        public Spec height(double h) {
            return new Spec(kind, material, from, to, width, (float) h, inner, ticks, color, seed, mask, flags);
        }

        public Spec inner(double r) {
            return new Spec(kind, material, from, to, width, height, (float) r, ticks, color, seed, mask, flags);
        }

        /** A whirlpool's spout: its axis stands {@code h} blocks up from {@code from} (below half a block: no spout). */
        public Spec spout(double h) {
            double up = Math.max(0, h);
            return new Spec(kind, material, from, from.add(0, up, 0), width, (float) up, inner, ticks, color, seed, mask, flags);
        }

        public Spec ticks(int t) {
            return new Spec(kind, material, from, to, width, height, inner, t, color, seed, mask, flags);
        }

        /** Gaps: bit i set means lane i (of {@link #LANES}, left to right along a wave's crest) has the material. */
        public Spec gaps(int laneMask) {
            return new Spec(kind, material, from, to, width, height, inner, ticks, color, seed, laneMask, flags);
        }

        public Spec with(int flag) {
            return new Spec(kind, material, from, to, width, height, inner, ticks, color, seed, mask, flags | flag);
        }

        public boolean has(int flag) {
            return (flags & flag) != 0;
        }

        /**
         * Showcase hook: draw this effect at one quality whatever the client's setting (1 low, 2 medium, 3 high, 4
         * ultra; 0: the client's setting). For side-by-side comparisons, not for bosses.
         */
        public Spec quality(int level) {
            int q = Math.max(0, Math.min(4, level));
            return new Spec(kind, material, from, to, width, height, inner, ticks, color, seed, mask,
                    (flags & ~QUALITY_BITS) | (q << QUALITY_SHIFT));
        }

        /** The forced quality (1 to 4), or 0 for the client's setting. */
        public int quality() {
            return (flags & QUALITY_BITS) >> QUALITY_SHIFT;
        }

        /** Ticks from its start until it is gone. */
        public int life() {
            return Fx2Hits.life(this);
        }

        /**
         * What is wrong with this spec, or null when it can be drawn as it is: values that are not finite, a position
         * past {@link #MAX_COORD} (the world's edge: its bounds could overflow), sizes below zero or above
         * {@link #MAX_SIZE}, a life outside 1 to {@link #MAX_TICKS}, {@code from} and {@code to} more than {@link #MAX_SPAN}
         * apart, or a kind that needs a direction (wave, wall: horizontal; funnel, tube, bolt, arc: any) without one. (The
         * boss also refuses positions outside its level's world border, {@code BossFx}.)
         */
        public String problem() {
            if (kind == null || material == null || from == null || to == null) return "missing kind, material or position";
            if (!finite(from) || !finite(to) || !Float.isFinite(width) || !Float.isFinite(height) || !Float.isFinite(inner)) {
                return "values that are not finite";
            }
            if (!inWorld(from) || !inWorld(to)) return "a position past " + MAX_COORD + " blocks from the origin";
            if (ticks < 1 || ticks > MAX_TICKS) return "ticks " + ticks + " outside 1.." + MAX_TICKS;
            if (width < 0 || height < 0 || inner < 0) return "a size below zero";
            if (width > MAX_SIZE || height > MAX_SIZE || inner > MAX_SIZE) return "a size above " + MAX_SIZE;
            if (from.distanceTo(to) > MAX_SPAN) return "from and to more than " + MAX_SPAN + " apart";
            double flat = Math.hypot(to.x - from.x, to.z - from.z);
            switch (kind) {
                case WAVE, WALL -> {
                    if (flat < 1e-3) return "no horizontal direction";
                }
                case FUNNEL, TUBE, BOLT, ARC -> {
                    if (from.distanceToSqr(to) < 1e-6 && !(kind == Kind.FUNNEL && has(VORTEX))) return "no direction";
                }
                default -> { }
            }
            return null;
        }

        /**
         * A copy that can be drawn: sizes clamped, the life clamped, unknown flags dropped, and a missing direction
         * replaced (south for waves and walls, up for funnels, one block for the rest). Values that are not finite and
         * positions past {@link #MAX_COORD} cannot be fixed: then null.
         */
        public Spec sanitized() {
            if (kind == null || material == null || from == null || to == null) return null;
            if (!finite(from) || !finite(to) || !Float.isFinite(width) || !Float.isFinite(height) || !Float.isFinite(inner)) return null;
            if (!inWorld(from) || !inWorld(to)) return null;
            Vec3 end = to;
            if (from.distanceTo(end) > MAX_SPAN) end = from.add(end.subtract(from).normalize().scale(MAX_SPAN));
            double flat = Math.hypot(end.x - from.x, end.z - from.z);
            switch (kind) {
                case WAVE, WALL -> {
                    if (flat < 1e-3) end = from.add(0, end.y - from.y, 1);
                }
                case FUNNEL -> {
                    if (from.distanceToSqr(end) < 1e-6 && (flags & VORTEX) == 0) end = from.add(0, 1, 0);
                }
                case TUBE, BOLT, ARC -> {
                    if (from.distanceToSqr(end) < 1e-6) end = from.add(0, -1, 0);
                }
                default -> { }
            }
            return new Spec(kind, material, from, end, clampSize(width), clampSize(height), clampSize(inner),
                    Math.max(1, Math.min(MAX_TICKS, ticks)), color & 0xFFFFFF, seed, mask, flags & KNOWN_FLAGS);
        }

        private static float clampSize(float v) {
            return (float) Math.max(0, Math.min(MAX_SIZE, v));
        }

        private static boolean finite(Vec3 v) {
            return Double.isFinite(v.x) && Double.isFinite(v.y) && Double.isFinite(v.z);
        }

        private static boolean inWorld(Vec3 v) {
            return Math.abs(v.x) <= MAX_COORD && Math.abs(v.y) <= MAX_COORD && Math.abs(v.z) <= MAX_COORD;
        }
    }

    /** A running effect, as {@code CelestialBoss.fx} returns it. */
    public interface Handle {
        /** The effect's number within its boss (0 for {@link #NONE}). */
        int id();

        /** The spec as it was sent (with its seed filled in). */
        Spec spec();

        /** Ticks since it started (server game time); 0 for {@link #NONE}. */
        int age();

        /** Whether it still runs: not stopped, not past its life, its boss still there. */
        boolean running();

        /** Ends it now on every client (it fades out over a few ticks); nothing if it already ended. */
        void stop();

        /** No effect: what a client-side call or a boss that is gone gets. */
        Handle NONE = new Handle() {
            @Override public int id() { return 0; }
            @Override public Spec spec() { return null; }
            @Override public int age() { return 0; }
            @Override public boolean running() { return false; }
            @Override public void stop() { }
        };
    }

    // ---- builders ---------------------------------------------------------------------------------------------

    private static Spec spec(Kind kind, Vec3 from, Vec3 to, double width, double height, double inner, int ticks) {
        return new Spec(kind, Material.WATER, from, to, (float) width, (float) height, (float) inner, ticks, 0, 0L, NO_GAPS, 0);
    }

    /**
     * A wave crest travelling along the ground from {@code from} to {@code to} in {@code ticks} (its front at
     * {@link Fx2Hits#waveFront}, at constant speed, as a line zone over the same path fills), then breaking and
     * draining in {@link Fx2Hits#WAVE_BREAK} more ticks. Water rises with a gentle back and a steep front, curls into a
     * thrown lip over a barrel toward its end, and breaks (peeling along the crest) into rolling white water and foam;
     * lava swells into a heavy, bulging, crusted nose and slumps. Its ends taper to nothing.
     *
     * @param halfWidth how far it reaches to each side of its path
     * @param height    the crest's full height
     */
    public static Spec wave(Vec3 from, Vec3 to, double halfWidth, double height, int ticks) {
        return spec(Kind.WAVE, from, to, halfWidth, height, 0, ticks);
    }

    /** A wall standing along {@code from} to {@code to}: rises, holds, falls back down within {@code ticks}. */
    public static Spec wall(Vec3 from, Vec3 to, double height, int ticks) {
        return spec(Kind.WALL, from, to, 0, height, 0, ticks);
    }

    /**
     * A spinning funnel standing on {@code base}: {@code radius} wide at the top, a fifth of that at the bottom
     * ({@link Spec#inner} changes it: a whirlpool's or gravity well's eye, a storm's eye wall nearly as wide as its top).
     */
    public static Spec funnel(Vec3 base, double radius, double height, int ticks) {
        return spec(Kind.FUNNEL, base, base.add(0, Math.max(height, 0.01), 0), radius, height, radius * 0.2, ticks);
    }

    /**
     * A whirlpool on the ground at {@code centre} ({@link #VORTEX}): a wide, shallow bowl {@code radius} across whose water
     * slopes down, ever steeper, into a dark eye ({@link Spec#inner}, a sixth of the radius), with 3 or 4 spiral foam arms
     * turning on it and spray spun up out of the eye; {@link Spec#spout} adds a narrow spinning spout rising from the eye.
     * It opens, spins and closes as a funnel: {@code Fx2Hits.funnelScale}, {@code funnelRadius} (1: the bowl's),
     * {@code funnelSpin}.
     */
    public static Spec whirlpool(Vec3 centre, double radius, int ticks) {
        return new Spec(Kind.FUNNEL, Material.WATER, centre, centre, (float) radius, 0, (float) (radius / 6), ticks, 0, 0L,
                NO_GAPS, VORTEX);
    }

    /** A jet from {@code from} to {@code to}, {@code radius} thick; {@link Spec#height} arcs it, {@link Spec#inner} tapers it. */
    public static Spec tube(Vec3 from, Vec3 to, double radius, int ticks) {
        return spec(Kind.TUBE, from, to, radius, 0, 0, ticks);
    }

    /** A pool spreading over the ground around {@code centre}; {@link Spec#inner} makes it a ring. Ripples 0.12 high. */
    public static Spec pool(Vec3 centre, double radius, int ticks) {
        return spec(Kind.POOL, centre, centre, radius, 0.12, 0, ticks);
    }

    /** A dome over {@code centre} as tall as it is wide ({@link Spec#height} changes that; {@link #SPHERE}: a bubble). */
    public static Spec dome(Vec3 centre, double radius, int ticks) {
        return spec(Kind.DOME, centre, centre, radius, radius, 0, ticks);
    }

    /** Lightning from {@code from} down to {@code to}, 2 to 8 ticks of flicker; glow 0.6 wide around a 0.12 core. */
    public static Spec bolt(Vec3 from, Vec3 to, int ticks) {
        return spec(Kind.BOLT, from, to, 0.6, 0, 0.12, ticks);
    }

    /** A crackling arc between two points; glow 0.35 wide around a 0.07 core. */
    public static Spec arc(Vec3 from, Vec3 to, int ticks) {
        return spec(Kind.ARC, from, to, 0.35, 0, 0.07, ticks);
    }
}

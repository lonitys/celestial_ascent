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
     * The shapes. The first six are sheets (a deformable textured mesh), then two kinds of lightning, then (FX-2) a
     * volume of flakes or streaks, a beam and debris.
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
        ARC,
        /**
         * A volume of flakes or streaks filling a region (a cylinder on {@code from}, or a box): blizzard snow, rain,
         * embers and ash, star dust, void motes, by its material ({@link #volume}). {@code to} is not a position: it lies
         * the wind (blocks a second) away from {@code from}.
         */
        VOLUME,
        /** A beam from {@code from} to {@code to}: a scrolling, glowing core in a coloured glow with soft ends ({@link #beam}). */
        BEAM,
        /** Chunks thrown from {@code from} on arcs, landing and bouncing around {@code to} (its height is the floor) ({@link #debris}). */
        DEBRIS;

        private static final Kind[] VALUES = values();

        /** Whether it is drawn as a sheet (a deformable textured mesh): named kinds only, so a new kind is no sheet by default. */
        public boolean isSheet() {
            return switch (this) {
                case WAVE, WALL, FUNNEL, TUBE, POOL, DOME -> true;
                default -> false;
            };
        }

        /** Whether {@code to} is a position (everything but a volume, whose {@code to} carries its wind). */
        public boolean toIsPosition() {
            return this != VOLUME;
        }

        /** The kind with this id (its ordinal), or null for an id this version does not know. */
        public static Kind byId(int id) {
            return id >= 0 && id < VALUES.length ? VALUES[id] : null;
        }
    }

    /**
     * What an effect is made of. Bolts take only their colour; a volume's material picks what fills it (ice: blizzard
     * snow, water: rain, lava: embers and ash, nebula: star dust, void: motes, light: drifting motes of light); a beam's
     * picks its core and glow; debris takes its {@link Piece}.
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
        LIGHT,
        /** Nebula: swirling violet, rose and teal gas with stars in it (the mod's own sprite), full bright, translucent. */
        NEBULA,
        /** Void: near-black violet, a faint glow at its edges, swallowing light (the mod's own sprite). */
        VOID,
        /**
         * Storm cloud (stage c, the Storm Titan): soft, nearly opaque billows of slate grey, lighter on their tops, darker
         * underneath, lit by the world (dark at night), no glint and no band: never glass or water (the mod's own sprite,
         * {@code fx_cloud}). A volume of it is rain under the cloud (as water).
         */
        CLOUD,
        /**
         * Fire (the polish pass, id 7, appended): a scrolling flame noise ({@code fx_fire}), additive, its colour a ramp
         * along a jet (white-yellow at its source, orange, red), dark smoke curling off its far end: the Magma Titan's
         * breath. A volume of it is embers.
         */
        FIRE;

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
    /** A beam pulses: its glow swells and its core brightens a few times a second. */
    public static final int PULSE = 1 << 5;
    /** A volume fills a box ({@code width} its half-size along x, {@code inner} along z) instead of a cylinder. */
    public static final int BOX = 1 << 6;
    /**
     * A pool or a dome spreads at constant speed over its whole life ({@link Fx2Hits#spreadShare}): from nothing at its
     * start to its full radius at its end, then gone; a ring pool keeps its band ({@code width - inner}) as it spreads.
     * It fades out over its last few ticks instead of shrinking or popping. For what races out at a steady speed: a
     * nova's ring, a shockwave, an expanding shell of light (the hit reads {@code Fx2Hits.poolRadius},
     * {@code poolInner} or {@code domeScale}, as the painters do).
     */
    public static final int SPREAD = 1 << 7;
    /*
     * Flag bits (the coordinator's allocation, docs/bosses2/LANE-GUIDE.md §3.10): 0-6 the base's, 7 Stars (SPREAD), 8-10
     * the forced quality, 11-12 the Titans' effects lane T2 (CLOSING, TURBULENT), 13 Empire (SHALLOW), 14 the polish pass
     * (RING, from the Empire's reserve), 15 Stars (RIM), 16 Stars (SPIRAL, the polish pass), 17 the polish pass (FADE_IN,
     * from T1's reserve), 18 T1 (reserved). Flags travel
     * as a VarInt: the high bits cost a byte at most.
     */
    private static final int QUALITY_SHIFT = 8;
    /** The forced quality's bits ({@link Spec#quality(int)}): no flag may use them. */
    public static final int QUALITY_BITS = 7 << QUALITY_SHIFT;
    /**
     * A funnel closes in ({@link Spec#closing}): it stands at its full radius from its first tick (it fades in, it does not
     * open or rise) and its radii shrink at a steady rate to a share of themselves by its end ({@code Fx2Hits.funnelScale}):
     * a storm's eye wall closing on the eye. Not for a whirlpool.
     */
    public static final int CLOSING = 1 << 11;
    /**
     * A tube churns ({@link #tube}): its radius swells and pinches along it and over time (noise, as a funnel's wobble,
     * up to a third of it) and its surface is torn into lumps: a geyser's or a fountain's jet, not a smooth rod. Looks
     * only ({@code Fx2Shapes}): {@code Fx2Hits.tubeRadius} and the jet's head and tail are unchanged.
     */
    public static final int TURBULENT = 1 << 12;
    /**
     * A whirlpool lies low ({@link #whirlpool}): its bowl's outer water stands at most {@code Fx2Shapes.SHALLOW_RIM} over its
     * eye whatever its size (a deep bowl's rim reaches 1.8 blocks at 13 wide), so creatures standing across it stay above
     * its surface: a vortex on dry ground (a gravity well, a black hole), not the Tide's whirlpool in its own water. A
     * tube ({@link #tube}) lies flat: its cross-section is level from side to side and {@code Fx2Shapes.TUBE_FLAT} as tall
     * as it is wide, and its rounded ends are blunter ({@code Fx2Shapes.TUBE_FLAT_CAP} of its radius), so a wide jet stays
     * low over the ground it pours along (the Magma Titan's breath: its drawn fire stays inside the cone it hits). Looks
     * only: {@code Fx2Hits.tubeRadius} (and any hit reading it) still reads it round, a bound over it. Bit 13 (the Empire
     * lane's, stage c; tubes since the polish pass).
     */
    public static final int SHALLOW = 1 << 13;
    /**
     * A ring pool ({@link #pool} with an {@code inner}) runs its grid round its middle and across its band, as a
     * {@link #SPREAD} ring does ({@code Fx2Shapes.ringGrid}), so a standing ring over a wide circle costs its band, not its
     * whole disc (a ring pool 18 wide cost 34.5k vertices on the square grid). Looks and cost only: its hit is still
     * {@code Fx2Hits.poolRadius} / {@code poolInner}. Bit 14 (the polish pass, from the Empire lane's reserve).
     */
    public static final int RING = 1 << 14;
    /**
     * A sheet drawn as a rim (looks only): light ({@link Material#LIGHT}) clear where it is seen face-on and white-bright
     * where it is seen edge-on (a fresnel alpha), untextured, so a big shell of light (a dome, a bubble, a nova's wall)
     * reads as light against any sky instead of a tinted glassy skin; a dome of void ({@link Material#VOID}, the polish
     * pass) clear face-on and dark edge-on with a violet glow along its silhouette, a shell of void instead of a tinted lens.
     * Any other material ignores it. Bit 16 is reserved for the Stars lane.
     */
    public static final int RIM = 1 << 15;
    /**
     * A pre-rolled sheet or volume fades in on its clients over its first ticks there ({@code FxStore.FADE_IN_TICKS})
     * instead of standing whole from its first frame: for an effect started part run only for its timing that would pop
     * in (the Tide's pre-rolled tsunami, a storm re-centred over the fight). A late joiner's re-send fades in without it;
     * a deliberate pre-roll that must stand whole at once (an instant beam, a gravity well open as it pulls, a thrown
     * disc) leaves it out. Bit 17 (the polish pass, from the Titans' lane T1's reserve).
     */
    public static final int FADE_IN = 1 << 17;
    /**
     * A funnel drawn as a whirl winding into its narrow end (looks only): its texture twists hard along it and scrolls
     * fast into the throat, and its wide rim breaks into a few ragged spiral arms instead of a clean round lip (the Nebula
     * Leviathan's devour). Its radii (and any hit reading them) are any funnel's. Bit 16 (the Stars lane's reserve).
     */
    public static final int SPIRAL = 1 << 16;
    /** Every flag constant, for the allocation check ({@code Fx2Tests.flagBitsAreDistinct}). */
    public static final int[] FLAGS = {NO_BAND, COUNTER_CLOCKWISE, SPHERE, FLASH, VORTEX, PULSE, BOX, SPREAD, CLOSING, TURBULENT, SHALLOW,
            RING, RIM, SPIRAL, FADE_IN};
    /** Every flag bit a spec may carry (others are dropped by {@link Spec#sanitized}): {@link #FLAGS} and the quality. */
    public static final int KNOWN_FLAGS = NO_BAND | COUNTER_CLOCKWISE | SPHERE | FLASH | VORTEX | PULSE | BOX | SPREAD | CLOSING
            | TURBULENT | SHALLOW | RING | RIM | SPIRAL | FADE_IN | QUALITY_BITS;

    /** Gap mask with every lane filled (no gaps): the default of waves and walls. */
    public static final int NO_GAPS = -1;
    /** Lanes of a gap mask across a wave (left to right, seen along its travel) or along a wall (from {@code from}). */
    public static final int LANES = 32;

    /** Longest effect a spec may describe (10 minutes). */
    public static final int MAX_TICKS = 12_000;
    /** Largest width, height or inner size, and longest distance between {@code from} and {@code to}. */
    public static final double MAX_SIZE = 64, MAX_SPAN = 128;
    /** Most a volume's density may be scaled ({@link Spec#density}). */
    public static final double MAX_DENSITY = 4;
    /** Most pieces of debris a spec may ask for ({@link Spec#count}). */
    public static final int MAX_PIECES = 256;

    /**
     * What a piece of {@link Kind#DEBRIS} is (its shape, texture and how it flies).
     *
     * <p><b>Append only</b>, as {@link Kind}: the id travels in the spec's {@code mask}; an id a client does not know draws
     * nothing.
     */
    public enum Piece {
        /** A shard of clear ice: a long, thin splinter, tumbling fast. */
        ICE_SHARD,
        /** A chunk of stone (cobble and deepslate), tumbling. */
        ROCK,
        /** A molten lava bomb: glowing, crusting over, trailing embers. */
        LAVA_BOMB,
        /**
         * A white feather: light, swinging down slowly on the air. {@code .color} tints it and makes it glow (feathers of
         * light, as the Astral Seraph's).
         */
        FEATHER,
        /** A plate of armour (iron, tinted by the spec's colour), flat and spinning. */
        ARMOR,
        /** A fragment of a star: a glowing crystal with a sparkling trail. */
        STAR,
        /** A chunk of end stone, tumbling. */
        END_STONE;

        private static final Piece[] VALUES = values();

        /** The piece with this id (its ordinal), or null for an id this version does not know. */
        public static Piece byId(int id) {
            return id >= 0 && id < VALUES.length ? VALUES[id] : null;
        }
    }
    /** Farthest a position may lie from the origin on any axis (the world's hard edge, Level.MAX_LEVEL_SIZE). */
    public static final double MAX_COORD = 3.0E7;

    /**
     * The description of one effect. Positions are world coordinates; sizes in blocks. What the three sizes mean
     * depends on the kind (see the builders):
     * <ul>
     *   <li>{@code width}: a wave's half-width, a wall's thickness, a funnel's top radius, a tube's start radius, a pool's
     *       or dome's radius, a bolt's glow width, a volume's radius (a box's half-size along x), a beam's glow radius,
     *       how far around {@code to} debris lands;</li>
     *   <li>{@code height}: a wave's or wall's height, a funnel's height (its axis is {@code from} to {@code to}), a
     *       tube's arc (how far its middle bulges up), a pool's ripple height, a dome's vertical radius, a volume's
     *       height, how high debris arcs above the higher of its ends;</li>
     *   <li>{@code inner}: a funnel's bottom radius, a tube's end radius (0: as at the start), a pool's inner radius (a
     *       ring), a bolt's core width, a volume's inner radius (a box's half-size along z), a beam's core radius, a
     *       piece of debris's size.</li>
     * </ul>
     *
     * @param ticks  how long it runs: for a wave its travel (it breaks and drains in {@link Fx2Hits#WAVE_BREAK} more
     *               ticks), for every other kind its whole life
     * @param color  0xRRGGBB tint, or 0 for the material's own (water: the biome's water colour; bolts: white-blue)
     * @param seed   the noise and the bolt's branches; 0 lets {@code CelestialBoss.fx} pick one
     * @param mask   gaps of a wave or wall: bit i set means lane i (of {@link #LANES}) is filled; a volume's density in per
     *               cent ({@link #NO_GAPS}: 100); debris's {@link Piece} id (low 8 bits) and count (the 16 bits above)
     * @param flags  {@link #NO_BAND}, {@link #COUNTER_CLOCKWISE}, {@link #SPHERE}, {@link #FLASH}, {@link #VORTEX},
     *               {@link #PULSE}, {@link #BOX} (bits 0-6), {@link #SPREAD} (bit 7), {@link #CLOSING} (bit 11),
     *               {@link #TURBULENT} (bit 12), {@link #SHALLOW} (bit 13), {@link #RING} (bit 14), {@link #RIM} (bit 15),
     *               {@link #SPIRAL} (bit 16), {@link #FADE_IN} (bit 17); bits 8-10 hold the forced quality; 18 is
     *               reserved (LANE-GUIDE §3.10)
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

        /** The same effect between other ends: a beam, an arc or a jet re-aimed while it runs ({@link Handle#aim}). */
        public Spec ends(Vec3 newFrom, Vec3 newTo) {
            return new Spec(kind, material, newFrom, newTo, width, height, inner, ticks, color, seed, mask, flags);
        }

        /** Gaps: bit i set means lane i (of {@link #LANES}, left to right along a wave's crest) has the material. */
        public Spec gaps(int laneMask) {
            return new Spec(kind, material, from, to, width, height, inner, ticks, color, seed, laneMask, flags);
        }

        /**
         * A volume's wind in blocks a second (added to its flakes' own fall or rise): {@code to} goes that far from
         * {@code from}. At most {@link #MAX_SPAN}.
         */
        public Spec wind(double x, double y, double z) {
            return new Spec(kind, material, from, from.add(x, y, z), width, height, inner, ticks, color, seed, mask, flags);
        }

        /** A volume's density, 1 its material's own (0 to {@link #MAX_DENSITY}, in steps of a hundredth). */
        public Spec density(double d) {
            int pc = (int) Math.round(Math.max(0, Math.min(MAX_DENSITY, d)) * 100);
            return new Spec(kind, material, from, to, width, height, inner, ticks, color, seed, pc, flags);
        }

        /** How many pieces of debris at high quality (1 to {@link #MAX_PIECES}; 0 its piece's own). */
        public Spec count(int n) {
            int c = Math.max(0, Math.min(MAX_PIECES, n));
            return new Spec(kind, material, from, to, width, height, inner, ticks, color, seed, (mask & 0xFF) | (c << 8), flags);
        }

        public Spec with(int flag) {
            return new Spec(kind, material, from, to, width, height, inner, ticks, color, seed, mask, flags | flag);
        }

        /**
         * A funnel that closes in ({@link #CLOSING}): its radii shrink at a steady rate from their full size on its first
         * tick to {@code endShare} of it on its last (0 to 1, in steps of a thousandth; kept in the mask).
         */
        public Spec closing(double endShare) {
            int pm = (int) Math.round(Math.max(0, Math.min(1, endShare)) * 1000);
            return new Spec(kind, material, from, to, width, height, inner, ticks, color, seed, pm, flags | CLOSING);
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
                case FUNNEL, TUBE, BOLT, ARC, BEAM -> {
                    if (from.distanceToSqr(to) < 1e-6 && !(kind == Kind.FUNNEL && has(VORTEX))) return "no direction";
                    if (kind == Kind.FUNNEL && has(CLOSING) && mask != NO_GAPS && (mask < 0 || mask > 1000)) {
                        return "a closing share outside 0..1";
                    }
                }
                case VOLUME -> {
                    if (mask != NO_GAPS && (mask < 0 || mask > MAX_DENSITY * 100)) return "a density outside 0.." + MAX_DENSITY;
                }
                case DEBRIS -> {
                    if (mask != NO_GAPS && (mask >>> 8 & 0xFFFF) > MAX_PIECES) return "more than " + MAX_PIECES + " pieces";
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
                case TUBE, BOLT, ARC, BEAM -> {
                    if (from.distanceToSqr(end) < 1e-6) end = from.add(0, -1, 0);
                }
                default -> { }
            }
            int m = mask;
            if (kind == Kind.VOLUME && m != NO_GAPS) m = (int) Math.max(0, Math.min(MAX_DENSITY * 100, m));
            if (kind == Kind.DEBRIS && m != NO_GAPS) m = (m & 0xFF) | (Math.min(MAX_PIECES, m >>> 8 & 0xFFFF) << 8);
            if (kind == Kind.FUNNEL && (flags & CLOSING) != 0 && m != NO_GAPS) m = Math.max(0, Math.min(1000, m));
            return new Spec(kind, material, from, end, clampSize(width), clampSize(height), clampSize(inner),
                    Math.max(1, Math.min(MAX_TICKS, ticks)), color & 0xFFFFFF, seed, m, flags & KNOWN_FLAGS);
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

        /**
         * Re-aims it while it runs: its ends move to {@code from} and {@code to}, everything else (its age, its life, its
         * sizes) stays. For what follows something that moves: a beam that tracks its target, a tether to a flying minion,
         * a low beam sweeping round. Every client eases the drawn ends from where they were to the new ones over the next
         * tick ({@code FxStore.Entry#drawn}), so a beam re-aimed every tick turns smoothly; a hit reads
         * {@link Fx2Hits#beamSweepHits} with the spec before and after, which checks that same ease. A player who starts
         * tracking the boss later gets the effect as it is aimed now. Kinds whose {@code to} is no position (a volume)
         * ignore it, and so does an effect that ended; ends that did not move send nothing.
         */
        default void aim(Vec3 from, Vec3 to) {}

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
     * A spinning funnel along any axis: its narrow end ({@code radius / 5}, {@link Spec#inner} changes it) at {@code base},
     * its wide end ({@code radius}) at {@code tip}, lying on its side or upright as the axis goes (a vortex into a maw, a
     * rift standing upright). {@code height} is the axis's length.
     */
    public static Spec funnelAlong(Vec3 base, Vec3 tip, double radius, int ticks) {
        return spec(Kind.FUNNEL, base, tip, radius, base.distanceTo(tip), radius * 0.2, ticks);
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

    // ---- FX-2: volumes, beams, debris -----------------------------------------------------------------------

    /**
     * A volume filling a cylinder {@code radius} wide and {@code height} high standing on {@code base}; its material picks
     * what fills it (see {@link #blizzard}, {@link #rain}, {@link #embers}, {@link #stardust}, {@link #motes}). Its flakes
     * are a pure function of the spec and the time, wrapping inside the region, so every client sees the same field; it
     * fades in over its first ticks and out over its last, thins out around warning zones, and wraps the camera inside it
     * in a local fog and tint (capped: the arena stays readable). {@link Spec#wind}, {@link Spec#density},
     * {@link Spec#inner} (a hollow middle), {@link #BOX} via {@link #volumeBox}.
     */
    public static Spec volume(Vec3 base, double radius, double height, int ticks) {
        return new Spec(Kind.VOLUME, Material.ICE, base, base, (float) radius, (float) height, 0, ticks, 0, 0L, NO_GAPS, 0);
    }

    /** A volume filling a box {@code 2 halfX} by {@code 2 halfZ} and {@code height} high standing on {@code base}. */
    public static Spec volumeBox(Vec3 base, double halfX, double halfZ, double height, int ticks) {
        return new Spec(Kind.VOLUME, Material.ICE, base, base, (float) halfX, (float) height, (float) halfZ, ticks, 0, 0L, NO_GAPS, BOX);
    }

    /** Blizzard snow driven by the wind (east at 11 blocks a second unless {@link Spec#wind} says otherwise), in gusts. */
    public static Spec blizzard(Vec3 base, double radius, double height, int ticks) {
        return volume(base, radius, height, ticks).material(Material.ICE).wind(11, 0, 0);
    }

    /** Rain: long thin streaks falling fast, slanted by the wind (a breeze unless {@link Spec#wind} says otherwise). */
    public static Spec rain(Vec3 base, double radius, double height, int ticks) {
        return volume(base, radius, height, ticks).material(Material.WATER).wind(2.5, 0, 1);
    }

    /** Embers and ash rising, flickering and drifting from the ground (lava). */
    public static Spec embers(Vec3 base, double radius, double height, int ticks) {
        return volume(base, radius, height, ticks).material(Material.LAVA).wind(0.4, 0, 0.2);
    }

    /** Star dust: slow, soft, sparkling motes in nebula colours. */
    public static Spec stardust(Vec3 base, double radius, double height, int ticks) {
        return volume(base, radius, height, ticks).material(Material.NEBULA);
    }

    /** Void motes: slow dark motes with a faint violet glow, drifting up. */
    public static Spec motes(Vec3 base, double radius, double height, int ticks) {
        return volume(base, radius, height, ticks).material(Material.VOID);
    }

    /**
     * A beam from {@code from} to {@code to}, its glow {@code radius} wide around a core a third of that: it shoots out
     * over its first ticks ({@code Fx2Hits.beamReach}), holds with its texture scrolling along it, and thins out over its
     * last ({@code Fx2Hits.beamScale}); its ends are soft. Light by default (a light pillar; a laser or a repair beam with
     * {@link Spec#color}); void for void rays; {@link #PULSE} pulses it. Hits: {@code Fx2Hits.beamHits}.
     */
    public static Spec beam(Vec3 from, Vec3 to, double radius, int ticks) {
        return new Spec(Kind.BEAM, Material.LIGHT, from, to, (float) radius, 0, (float) (radius / 3), ticks, 0, 0L, NO_GAPS, 0);
    }

    /**
     * Debris: pieces ({@link Spec#count}, else the piece's own number) thrown from {@code from} on arcs rising 3 blocks
     * ({@link Spec#height}) above the higher end, landing within {@code spread} of {@code landing} (whose height is the
     * floor), bouncing and fading out by the end of {@code ticks}; {@link Spec#inner} sizes the pieces. Client only and
     * deterministic: every piece's arc and bounces are closed-form in the seed and the time ({@code Fx2Shapes.debris}).
     */
    public static Spec debris(Vec3 from, Vec3 landing, double spread, Piece piece, int ticks) {
        Material m = switch (piece) {
            case LAVA_BOMB -> Material.LAVA;
            case ICE_SHARD -> Material.ICE;
            case STAR -> Material.NEBULA;
            case END_STONE -> Material.VOID;
            case FEATHER -> Material.LIGHT;
            default -> Material.WATER;
        };
        return new Spec(Kind.DEBRIS, m, from, landing, (float) spread, 3, (float) Fx2Shapes.pieceSize(piece), ticks, 0, 0L,
                piece.ordinal(), 0);
    }
}

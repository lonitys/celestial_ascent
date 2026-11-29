package com.celestialascent.client.fx;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.BossFxPayload;
import com.celestialascent.boss.WarningZone;
import com.celestialascent.core.Fx2;
import com.celestialascent.core.Fx2.Kind;
import com.celestialascent.core.Fx2.Spec;
import com.celestialascent.core.Fx2Hits;
import com.celestialascent.core.Fx2Shapes;
import com.celestialascent.core.FxClock;
import com.celestialascent.core.FxStore;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.BiomeColors;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.SequencedCollection;

/**
 * Draws the bosses' real effects (Fx 2.0) on this client: keeps what {@link BossFxPayload}s describe ({@link FxStore}:
 * effects end on their own life and with their boss's entity, timed on {@link FxClock#CLIENT}, the warning zones'
 * clock) and draws them after the translucent blocks, skipping what is outside the view. The painters and this class
 * talk only to an {@link FxBackend} (the port boundary): a port reimplements the backend.
 *
 * <p><b>Quality.</b> Once per client tick each effect gets its quality and form ({@link FxBudget}): {@code fx.quality}
 * ({@link FxQuality}), low past {@link #LOD_DISTANCE} blocks (with a band, 60 to 68, so one standing at the edge does not
 * flip), and the frame's vertex budget: the nearest keep their quality, the farthest go low, then to a silhouette
 * ({@link FxForm}); nothing is ever left out. The decision keeps until the effects together are more than 10 % over the
 * budget or more than 20 % under it ({@link FxPainters#estimate}: true upper bounds), so effects near the cut do not flip
 * from frame to frame.
 *
 * <p><b>Warning zones stay readable.</b> A zone under a sheet, or behind one from where the camera stands, draws its
 * base and fill in the entity pass as always (seen through the water) and its lines (rim, the fill's front) here, after
 * the sheets and before their depth ({@link #takesOver}), so the lines lie on top of the water or lava.
 */
@EventBusSubscriber(modid = CelestialAscent.MODID, value = Dist.CLIENT)
public final class FxRenderer {
    private FxRenderer() {}

    /** Beyond this many blocks effects are drawn in their low form (no spray or crystals): past 68 they go low, under 60 back. */
    public static final double LOD_DISTANCE = 64;
    /** Accent particles (spray, lava pops) only this close. */
    private static final double ACCENT_DISTANCE = 48;

    static final String WATER_STILL = "minecraft:block/water_still", WATER_FLOW = "minecraft:block/water_flow";
    static final String LAVA_STILL = "minecraft:block/lava_still", LAVA_FLOW = "minecraft:block/lava_flow";
    static final String SNOW = "minecraft:block/snow";
    static final String FOAM = CelestialAscent.MODID + ":block/fx_foam", WHITE = CelestialAscent.MODID + ":block/fx_white";
    static final String LIGHT = CelestialAscent.MODID + ":block/fx_light", SPARK = CelestialAscent.MODID + ":block/fx_spark";
    static final String SPRAY = CelestialAscent.MODID + ":block/fx_spray";
    static final String EMBER = CelestialAscent.MODID + ":block/fx_ember", MIST = CelestialAscent.MODID + ":block/fx_mist";
    static final String WHITEWATER = CelestialAscent.MODID + ":block/fx_whitewater";
    static final String LAVA_CRUST = CelestialAscent.MODID + ":block/fx_lava_crust", LAVA_CRACKS = CelestialAscent.MODID + ":block/fx_lava_cracks";
    static final String LAVA_BROKEN = CelestialAscent.MODID + ":block/fx_lava_crust_broken";
    static final String ICE_FX = CelestialAscent.MODID + ":block/fx_ice";

    /**
     * Called when a bolt with {@link Fx2#FLASH} shows a new stroke: where it strikes and how bright (0 to 1). FX-2 hangs
     * the sky flash here (never full-screen white, switchable).
     */
    @FunctionalInterface
    public interface FlashHook {
        void strike(Vec3 at, float strength);
    }

    public static FlashHook flashHook = (at, strength) -> { };

    /** The effects, timed on the clock the warning zones count on (never the level's game time: it jumps back). */
    private static final FxStore STORE = new FxStore(FxClock.CLIENT);
    /** The renderer's door to the game (the port boundary): made on the first frame. */
    private static FxBackend backend;
    private static final FxPainters PAINTERS = new FxPainters();
    private static final FxBudget BUDGET = new FxBudget();
    private static final FxBudget.Estimator ESTIMATE = PAINTERS::estimate;
    private static final List<FxBudget.Item> ITEMS = new ArrayList<>();
    /** This frame's sheets (where a warning zone under or behind them is drawn on top), and the zones taken over. */
    private static final List<AABB> FOOTPRINTS = new ArrayList<>();
    private static final List<Boolean> OPAQUE = new ArrayList<>();
    private static final List<WarningZone> ON_TOP = new ArrayList<>();
    private static double camX, camY, camZ;
    private static final double[] SPAN = new double[2];
    private static ClientLevel lastLevel;
    private static final double[] ACCENT_OUT = new double[Fx2Shapes.OUT];

    /**
     * Dev (showcase): time spent drawing (and its longest frame), frames, vertices drawn and estimated (what the budget
     * counted for them), effects drawn, effects drawn below their quality and as silhouettes (summed over frames).
     */
    public static long profileNanos, profileMaxNanos, profileFrames, profileVertices, profileEstimated, profileEffects, profileLowered,
            profileSilhouettes;

    /** Per effect: what is sampled once (water colour), the bolt's lines, and its quality and form as decided. */
    private static final class Cache {
        int waterColor = -1;
        final FxBudget.Item item;
        final FxPainters.Memo memo = new FxPainters.Memo();

        Cache(Spec spec) {
            item = new FxBudget.Item(spec);
        }
    }

    /** A payload arrived (main thread). */
    public static void accept(BossFxPayload msg) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return;
        if (level != lastLevel) {
            STORE.clear();
            lastLevel = level;
        }
        STORE.accept(msg);
    }

    /** The effects this client runs now (read only). */
    public static SequencedCollection<FxStore.Entry> running() {
        return STORE.entries();
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level != lastLevel) {
            STORE.clear();
            lastLevel = level;
        }
        if (level == null) return;
        // the clock counts the ticks the level's entities tick (not paused, not frozen): the warning zones' age too
        boolean runs = !mc.isPaused() && level.tickRateManager().runsNormally();
        if (runs) FxClock.CLIENT.advance();
        if (STORE.isEmpty()) return;
        STORE.tick(id -> level.getEntity(id) != null);
        decide(mc);
        if (!runs) return; // frozen: no new spray
        accents(level);
    }

    @SubscribeEvent
    public static void loggingOut(ClientPlayerNetworkEvent.LoggingOut e) {
        STORE.clear();
        lastLevel = null;
    }

    @SubscribeEvent
    public static void stage(RenderLevelStageEvent e) {
        if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_SKY) {
            prepare(e);
        } else if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) {
            draw(e);
        } else if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_LEVEL) {
            ON_TOP.clear(); // whatever stages ran this frame, no zone carries over into the next
        }
    }

    // ------------------------------------------------------------------ quality, once per client tick

    /** Each effect's quality and form for the frames until the next tick ({@link FxBudget}), from where the camera is. */
    private static void decide(Minecraft mc) {
        Camera camera = mc.gameRenderer.getMainCamera();
        Vec3 cam = camera.isInitialized() ? camera.getPosition() : mc.player != null ? mc.player.getEyePosition() : Vec3.ZERO;
        ITEMS.clear();
        for (FxStore.Entry entry : STORE.entries()) {
            FxBudget.Item it = cache(entry).item;
            it.distance = distance(entry.bounds, cam);
            it.live = !entry.stopped();
            ITEMS.add(it);
        }
        BUDGET.decide(ITEMS, FxClientConfig.effective(), ESTIMATE);
    }

    // ------------------------------------------------------------------ the frame

    /**
     * Before the entities: the sheets' boxes (and which of them hide what is behind), so a warning zone under or behind
     * one is drawn after them ({@link #takesOver}).
     */
    private static void prepare(RenderLevelStageEvent e) {
        FOOTPRINTS.clear();
        OPAQUE.clear();
        ON_TOP.clear();
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null || STORE.isEmpty()) return;
        Vec3 cam = e.getCamera().getPosition();
        camX = cam.x;
        camY = cam.y;
        camZ = cam.z;
        double now = FxClock.CLIENT.now(partialTick(e));
        for (FxStore.Entry entry : STORE.entries()) {
            double age = entry.age(now);
            if (!entry.spec.kind().isSheet() || age < 0 || age > entry.life || entry.fade(now) <= 0) continue;
            FOOTPRINTS.add(entry.bounds);
            OPAQUE.add(entry.spec.material() != Fx2.Material.LIGHT); // light is additive: it hides nothing
        }
    }

    /**
     * Whether FxRenderer draws this zone's lines this frame, after its sheets (WarningZoneRenderer asks, and then draws
     * only its base and fill in the entity pass): yes for a zone under a sheet (their boxes meet), and for one a sheet that
     * hides what is behind it (not light) stands in front of, seen from the camera (its box meets the line from the camera
     * to the zone's origin or to its middle). So a wave or a lava wall between the player and a zone never hides it.
     */
    public static boolean takesOver(WarningZone zone) {
        if (FOOTPRINTS.isEmpty()) return false;
        AABB box = zone.getBoundingBoxForCulling();
        Vec3 mid = box.getCenter();
        for (int i = 0; i < FOOTPRINTS.size(); i++) {
            AABB f = FOOTPRINTS.get(i);
            if (f.intersects(box) || OPAQUE.get(i) && (crosses(f, zone.getX(), zone.getY(), zone.getZ()) || crosses(f, mid.x, zone.getY(), mid.z))) {
                ON_TOP.add(zone);
                return true;
            }
        }
        return false;
    }

    /** Whether the line from the camera to (x, y, z) passes through the box (the slab test; render thread only). */
    private static boolean crosses(AABB b, double x, double y, double z) {
        double[] span = SPAN;
        span[0] = 0;
        span[1] = 1;
        return slab(span, camX, x - camX, b.minX, b.maxX) && slab(span, camY, y - camY, b.minY, b.maxY)
                && slab(span, camZ, z - camZ, b.minZ, b.maxZ);
    }

    /** One axis of the slab test: narrows {@code span} (the line's parameter range inside the box so far). */
    private static boolean slab(double[] span, double from, double d, double lo, double hi) {
        if (Math.abs(d) < 1e-9) return from >= lo && from <= hi;
        double ta = (lo - from) / d, tb = (hi - from) / d;
        span[0] = Math.max(span[0], Math.min(ta, tb));
        span[1] = Math.min(span[1], Math.max(ta, tb));
        return span[0] <= span[1];
    }

    private static float partialTick(RenderLevelStageEvent e) {
        return e.getPartialTick().getGameTimeDeltaPartialTick(false); // 1 while frozen, as the entities
    }

    /**
     * The frame: every effect in view at its decided quality and form ({@link #decide}; one that came since the last tick
     * gets its own now), then the stages in order (sheets, the zones on top, depth, glow). Every stage ends even when a
     * painter throws.
     */
    private static void draw(RenderLevelStageEvent e) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || (STORE.isEmpty() && ON_TOP.isEmpty())) {
            ON_TOP.clear();
            return;
        }
        long started = System.nanoTime();
        if (backend == null) backend = new VanillaFxBackend();
        FxBackend be = backend;
        Vec3 cam = e.getCamera().getPosition();
        float pt = partialTick(e);
        double now = FxClock.CLIENT.now(pt);
        int effects = 0;
        be.begin();
        try {
            for (FxStore.Entry entry : STORE.entries()) {
                double t = entry.age(now);
                if (t < 0 || t > entry.life || entry.fade(now) <= 0) continue;
                Cache c = cache(entry);
                FxBudget.Item it = c.item;
                it.visible = e.getFrustum().isVisible(entry.bounds);
                if (!it.visible) continue;
                if (it.quality() == null) { // it came since the last tick: its quality now, the budget's say waits for the tick
                    it.distance = distance(entry.bounds, cam);
                    it.first(FxClientConfig.effective());
                }
                Spec s = entry.spec;
                FxQuality q = it.quality();
                FxForm form = it.form();
                if (q.ordinal() < it.wanted().ordinal()) profileLowered++;
                if (it.silhouette()) profileSilhouettes++;
                profileEstimated += it.cost(ESTIMATE);
                int light = s.kind().isSheet() ? light(level, entry) : FxBackend.FULL_BRIGHT;
                int strike = PAINTERS.paint(be, s, t, (float) entry.fade(now), q, form, waterColor(s, c, level), c.memo,
                        cam.x, cam.y, cam.z, light);
                if (strike > c.memo.bolt.flashed && s.has(Fx2.FLASH)) { // strokes only count up: each flashes once
                    c.memo.bolt.flashed = strike;
                    flashHook.strike(s.to(), (float) Fx2Hits.boltBrightness(s, t));
                }
                effects++;
            }
        } finally {
            be.endSheets();
            try {
                for (WarningZone z : ON_TOP) {
                    if (!z.isRemoved()) be.zoneOnTop(z, z.getX() - cam.x, z.getY() - cam.y, z.getZ() - cam.z, pt);
                }
            } finally {
                ON_TOP.clear();
                be.endZones();
                be.endDepth();
                be.endGlow();
            }
        }
        long spent = System.nanoTime() - started;
        profileNanos += spent;
        profileMaxNanos = Math.max(profileMaxNanos, spent);
        profileFrames++;
        profileVertices += be.vertices();
        profileEffects += effects;
    }

    private static Cache cache(FxStore.Entry entry) {
        if (!(entry.cache instanceof Cache)) entry.cache = new Cache(entry.spec);
        return (Cache) entry.cache;
    }

    private static double distance(AABB b, Vec3 p) {
        double dx = Math.max(0, Math.max(b.minX - p.x, p.x - b.maxX));
        double dy = Math.max(0, Math.max(b.minY - p.y, p.y - b.maxY));
        double dz = Math.max(0, Math.max(b.minZ - p.z, p.z - b.maxZ));
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    /** The light the effect stands in: the brighter of its base and its middle (block and sky light each). */
    private static int light(ClientLevel level, FxStore.Entry entry) {
        Vec3 from = entry.spec.from();
        int a = LevelRenderer.getLightColor(level, BlockPos.containing(from.x, from.y + 0.5, from.z));
        int b = LevelRenderer.getLightColor(level, BlockPos.containing(entry.bounds.getCenter()));
        return Math.max(a & 0xFFFF, b & 0xFFFF) | (Math.max(a >>> 16, b >>> 16) << 16);
    }

    /** The biome's water colour where a water effect stands, sampled once per effect. */
    private static int waterColor(Spec s, Cache c, ClientLevel level) {
        if (s.material() != Fx2.Material.WATER) return FxPainters.DEFAULT_WATER;
        if (c.waterColor < 0) c.waterColor = BiomeColors.getAverageWaterColor(level, BlockPos.containing(s.from())) & 0xFFFFFF;
        return c.waterColor;
    }

    // ------------------------------------------------------------------ accents

    /** A little spray where jets land, now and then a molten drop on lava: accents, never clouds. */
    private static void accents(ClientLevel level) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        Vec3 eye = mc.player.getEyePosition();
        double now = FxClock.CLIENT.ticks();
        double[] out = ACCENT_OUT;
        var rnd = level.random;
        for (FxStore.Entry entry : STORE.entries()) {
            if (entry.stopped() || distance(entry.bounds, eye) > ACCENT_DISTANCE) continue;
            Spec s = entry.spec;
            double t = entry.age(now);
            if (t < 0 || t > entry.life) continue;
            // a wave's spray and lava's embers are SprayPainter's (deterministic); vanilla's lava pop trails black smoke
            if (s.material() == Fx2.Material.WATER && s.kind() == Kind.TUBE && Fx2Hits.tubeHead(s, t) >= 1) {
                Fx2Hits.tubePoint(s, 1, out);
                for (int i = 0; i < 2; i++) level.addParticle(ParticleTypes.SPLASH, out[0] + rnd.nextGaussian() * 0.3, out[1], out[2] + rnd.nextGaussian() * 0.3, 0, 0.2, 0);
            } else if (s.material() == Fx2.Material.LAVA && rnd.nextInt(10) == 0) {
                Fx2Shapes.surface(s, 0, t, rnd.nextDouble(), rnd.nextDouble(), out); // now and then a molten drop
                if (out[Fx2Shapes.BODY] > 0.3 && out[Fx2Shapes.CRUST] < 0.3 && Double.isFinite(out[0] + out[1] + out[2])) {
                    level.addParticle(ParticleTypes.DRIPPING_LAVA, out[0], out[1] + 0.05, out[2], 0, 0, 0);
                }
            }
        }
    }
}

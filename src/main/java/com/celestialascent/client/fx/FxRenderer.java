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
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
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
 * ({@link FxQuality}), low past {@link FxBudget#LOD_DISTANCE} blocks (with a band, 60 to 68, so one standing at the edge does not
 * flip), and the frame's vertex budget: the nearest keep their quality, the farthest go low, then to a silhouette
 * ({@link FxForm}). The decision keeps until the effects together are more than 10 % over the budget or more than 20 %
 * under it ({@link FxPainters#estimate}: true upper bounds), so effects near the cut do not flip from frame to frame.
 * Only past a hard ceiling (three budgets, a flood of effects) are the farthest left out, logged once.
 *
 * <p><b>Warning zones stay readable.</b> A zone under a sheet, or behind one from where the camera stands, draws its
 * base and fill in the entity pass as always (seen through the water) and its lines (rim, the fill's front) here, after
 * the sheets and before their depth ({@link #takesOver}), so the lines lie on top of the water or lava. Never a zone
 * lying in real water or under stained glass: that is drawn after the translucent blocks, which would hide its lines, so
 * such a zone keeps all of itself in the entity pass. Volumes thin out inside the zones near the camera ({@link FxThin}),
 * and a zone inside a volume has its lines drawn after the flakes too.
 *
 * <p><b>Fog and flash.</b> While the camera is inside a volume its local fog and tint fade in (and out when it leaves)
 * over a few ticks, capped by the volume's style and the player's {@code fx.fog}; a bolt with {@link Fx2#FLASH} that
 * strikes near (in view or just behind the camera) brightens the fog for two ticks, and a strong one the sky at most
 * once per 36 ticks ({@link #flashHook}, {@link FxFlash}; off with {@code fx.flashes} or vanilla's "Hide Lightning
 * Flashes"). Both go to the game through {@link FxBackend#fog}, {@link FxBackend#flash} and {@link FxBackend#skyFlash}.
 */
@EventBusSubscriber(modid = CelestialAscent.MODID, value = Dist.CLIENT)
public final class FxRenderer {
    private FxRenderer() {}

    /** Accent particles (spray, lava pops) only this close. */
    private static final double ACCENT_DISTANCE = 48;

    /**
     * Called when a bolt with {@link Fx2#FLASH} shows a new stroke (once per stroke): where it strikes and how bright (0
     * to 1). The sky flash hangs here.
     */
    @FunctionalInterface
    public interface FlashHook {
        void strike(Vec3 at, float strength);
    }

    /** Full within this many blocks of a strike, none past {@link #FLASH_FAR}. */
    static final double FLASH_NEAR = 24, FLASH_FAR = 96;
    /** Ticks a flash lasts (it fades over them). */
    static final double FLASH_TICKS = 2;
    private static double flashAt = -1e9, flashPower;

    /** When vanilla's own sky flash may follow a strike (strong and near, at most once per 36 ticks). */
    private static final FxFlash FLASH = new FxFlash();

    /**
     * The sky flash: a strike near the camera brightens the fog for {@link #FLASH_TICKS} ticks, fully within
     * {@link #FLASH_NEAR} blocks, none past {@link #FLASH_FAR}; a strong one ({@link FxFlash#SKY_MIN}) also asks for
     * vanilla's sky flash, at most once per {@link FxFlash#SKY_GAP} ticks (it lights the whole world: twice a second would
     * flicker). Nothing with {@code fx.flashes} off or vanilla's "Hide Lightning Flashes" on.
     */
    public static FlashHook flashHook = (at, strength) -> {
        if (!FxClientConfig.flashes()) return;
        Minecraft mc = Minecraft.getInstance();
        Camera camera = mc.gameRenderer.getMainCamera();
        Vec3 cam = camera.isInitialized() ? camera.getPosition() : mc.player != null ? mc.player.getEyePosition() : at;
        double power = strength * (1 - Fx2Shapes.smooth(FLASH_NEAR, FLASH_FAR, cam.distanceTo(at)));
        double now = FxClock.CLIENT.now(mc.getTimer().getGameTimeDeltaPartialTick(false));
        if (FLASH.sky(now, power)) backend().skyFlash();
        double left = flashPower * Math.max(0, 1 - (now - flashAt) / FLASH_TICKS);
        if (power <= left) return;
        flashAt = now;
        flashPower = power;
    };

    /** The local fog: its colour, its strength last tick and this tick (faded toward the volume's), for the frames between. */
    private static int fogRgb;
    private static float fogBefore, fogNow;
    /** The storm's gloom over the sky ({@link FxBackend#sky}), last tick and this tick, moving as the fog does. */
    private static float skyBefore, skyNow;
    /** The most the storm's gloom fogs the sky over (1 would hide it all: its zenith keeps a little of the day's blue). */
    public static final float SKY_MOST = 0.85f;
    /** How far the fog may move in one tick (it fades in and out over five). */
    static final float FOG_STEP = 0.2f;
    /** The warning zones near the camera, which volumes thin out around (filled once per client tick). */
    private static final FxThin THIN = new FxThin();
    /** Zones are gathered within this many blocks of the camera. */
    private static final double THIN_RANGE = 96;

    /** The effects, timed on the clock the warning zones count on (never the level's game time: it jumps back). */
    private static final FxStore STORE = new FxStore(FxClock.CLIENT);
    /** The renderer's door to the game (the port boundary): made on the first frame. */
    private static FxBackend backend;
    private static final FxPainters PAINTERS = new FxPainters();
    private static final FxBudget BUDGET = new FxBudget();
    /** This frame's frustum for the painters, and the matrices it comes from. */
    private static final FxView VIEW = new FxView();
    private static final org.joml.Matrix4f CLIP = new org.joml.Matrix4f();
    private static final org.joml.Vector4f PLANE = new org.joml.Vector4f();
    private static final FxBudget.Estimator ESTIMATE = PAINTERS::estimate;
    private static final List<FxBudget.Item> ITEMS = new ArrayList<>();
    /**
     * This frame's sheets as they stand now (where a warning zone under or behind them is drawn on top), whether each
     * hides what is behind it, and the zones taken over.
     */
    private static final List<AABB> FOOTPRINTS = new ArrayList<>();
    private static final List<Boolean> OPAQUE = new ArrayList<>();
    private static final List<WarningZone> ON_TOP = new ArrayList<>();
    private static double camX, camY, camZ;
    private static final double[] SPAN = new double[2];
    private static ClientLevel lastLevel;
    private static final double[] ACCENT_OUT = new double[Fx2Shapes.OUT], SAMPLE = new double[Fx2Shapes.OUT];
    /** Effects left out past the hard ceiling are logged once per run. */
    private static boolean warnedCeiling;
    private static final org.slf4j.Logger LOGGER = com.mojang.logging.LogUtils.getLogger();

    /**
     * Dev (showcase): time spent drawing (and its longest frame), frames, vertices drawn and estimated (what the budget
     * counted for them), effects drawn, effects drawn below their quality and as silhouettes (summed over frames).
     */
    public static long profileNanos, profileMaxNanos, profileFrames, profileVertices, profileEstimated, profileEffects, profileLowered,
            profileSilhouettes;
    /** Dev (showcase, the fx_perf gate): each frame's drawing time in nanoseconds, the last {@code profileSamples.length}. */
    public static final long[] profileSamples = new long[1 << 14];
    /** Dev: of the drawing time, the painters' (summed over frames) and the stages' (the buffers sorted, uploaded, drawn). */
    public static long profilePaintNanos, profileStageNanos;
    /**
     * Dev (the fx_perf gate): when on, the GPU's time on the fx stages is measured each frame (a timer query through the
     * backend) into {@link #profileGpuSamples}, the last {@code profileGpuSamples.length}, {@link #profileGpuFrames} of them
     * so far (frames whose query could not be begun are left out).
     */
    public static boolean profileGpu;
    public static final long[] profileGpuSamples = new long[1 << 14];
    public static long profileGpuFrames;

    /** Per effect: what is sampled once (water colour), the bolt's lines, and its quality and form as decided. */
    private static final class Cache {
        int waterColor = -1;
        /** Its budget item, carried over onto the new ends when the effect is re-aimed (its estimate follows its ends). */
        FxBudget.Item item;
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
        // FxClockTicker advanced the clock first (the ticks the level's entities tick: the warning zones' age too)
        fogTick(mc); // also with no effects left: the fog fades out
        if (STORE.isEmpty()) return;
        STORE.tick(id -> level.getEntity(id) != null);
        decide(mc);
        zones(mc, level);
        if (!FxClockTicker.ran()) return; // frozen: no new spray
        accents(level);
    }

    @SubscribeEvent
    public static void loggingOut(ClientPlayerNetworkEvent.LoggingOut e) {
        STORE.clear();
        lastLevel = null;
        fogBefore = fogNow = 0;
        skyBefore = skyNow = 0;
        flashPower = 0;
        FLASH.reset();
    }

    /** The start of a frame, before the level's fog is set up: this frame's local fog and sky flash to the backend. */
    @SubscribeEvent
    public static void frame(RenderFrameEvent.Pre e) {
        if (fogNow <= 0 && fogBefore <= 0 && flashPower <= 0 && skyNow <= 0 && skyBefore <= 0) {
            if (backend != null) {
                backend.fog(fogRgb, 0);
                backend.flash(0);
                backend.sky(0);
            }
            return;
        }
        float pt = e.getPartialTick().getGameTimeDeltaPartialTick(false);
        FxBackend be = backend();
        be.fog(fogRgb, fogBefore + (fogNow - fogBefore) * pt);
        be.sky(skyBefore + (skyNow - skyBefore) * pt);
        double now = FxClock.CLIENT.now(pt);
        double flash = flashPower * Math.max(0, 1 - (now - flashAt) / FLASH_TICKS);
        if (flash <= 0 && now - flashAt > FLASH_TICKS) flashPower = 0;
        be.flash(FxClientConfig.flashes() ? (float) flash : 0);
    }

    private static FxBackend backend() {
        if (backend == null) backend = new VanillaFxBackend();
        return backend;
    }

    /**
     * Once per client tick: the strongest fog of the volumes the camera stands in (its style's colour and strength,
     * deeper in it more, its life's fade, the player's {@code fx.fog}); the fog moves toward it by at most
     * {@link #FOG_STEP} a tick.
     */
    private static void fogTick(Minecraft mc) {
        Camera camera = mc.gameRenderer.getMainCamera();
        Vec3 cam = camera.isInitialized() ? camera.getPosition() : mc.player != null ? mc.player.getEyePosition() : null;
        float want = 0, sky = 0;
        if (cam != null) {
            double now = FxClock.CLIENT.ticks();
            for (FxStore.Entry entry : STORE.entries()) {
                Spec s = entry.spec;
                if (s.kind() != Kind.VOLUME) continue;
                double t = entry.age(now);
                if (t < 0 || t > entry.life) continue;
                double depth = Fx2Shapes.volumeDepth(s, cam.x, cam.y, cam.z);
                if (depth <= -1) continue;
                Fx2Shapes.VolumeStyle st = Fx2Shapes.volumeStyle(s);
                float k = (float) (st.fog() * Fx2Shapes.smooth(-1, 3, depth) * Fx2Shapes.volumeLife(s, t) * entry.fade(now)
                        * Math.min(1, Math.sqrt(Fx2Shapes.volumeDensity(s))));
                if (k > want) {
                    want = k;
                    fogRgb = st.fogRgb();
                }
                // a storm cloud's rain fogs the sky over too (it stayed bright blue over the storm), up to SKY_MOST
                if (st == Fx2Shapes.STORM_RAIN) sky = Math.max(sky, Math.min(SKY_MOST, k / st.fog()));
            }
        }
        want *= FxClientConfig.fogShare();
        sky *= FxClientConfig.fogShare();
        fogBefore = fogNow;
        fogNow += Math.max(-FOG_STEP, Math.min(FOG_STEP, want - fogNow));
        if (fogNow < 0.002f) fogNow = 0;
        skyBefore = skyNow;
        // (as fast as the fog, over its own range: the storm's fog goes to 0.5, the sky's gloom to 0.85; they reach 0 together)
        float skyStep = FOG_STEP / Fx2Shapes.STORM_RAIN.fog();
        skyNow += Math.max(-skyStep, Math.min(skyStep, sky - skyNow));
        if (skyNow < 0.002f) skyNow = 0;
    }

    /** Once per client tick: the warning zones near the camera, for the volumes to thin out around. */
    private static void zones(Minecraft mc, ClientLevel level) {
        THIN.clear();
        boolean volumes = false;
        for (FxStore.Entry entry : STORE.entries()) volumes |= entry.spec.kind() == Kind.VOLUME;
        if (!volumes || mc.player == null) {
            PAINTERS.thin(null);
            return;
        }
        Vec3 eye = mc.player.getEyePosition();
        for (var entity : level.entitiesForRendering()) {
            if (!(entity instanceof WarningZone z) || z.isRemoved() || z.distanceToSqr(eye) > THIN_RANGE * THIN_RANGE) continue;
            THIN.add(z.shape(), z.getX(), z.getY(), z.getZ(), z.yaw(), z.size(), z.length());
        }
        PAINTERS.thin(THIN.isEmpty() ? null : THIN);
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
        if (BUDGET.dropped() > 0 && !warnedCeiling) {
            warnedCeiling = true;
            LOGGER.warn("Boss effects: {} effects in view cost more than {} times the vertex budget even as silhouettes; the {} "
                    + "farthest are not drawn (logged once)", ITEMS.size(), FxBudget.CEILING, BUDGET.dropped());
        }
    }

    // ------------------------------------------------------------------ the frame

    /**
     * Before the entities: the sheets' boxes as they stand now (and which of them hide what is behind), so a warning zone
     * under or behind one is drawn after them ({@link #takesOver}).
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
            boolean volume = entry.spec.kind() == Kind.VOLUME;
            if (!entry.spec.kind().isSheet() && !volume || age < 0 || age > entry.life || entry.fade(now) <= 0) continue;
            if (!e.getFrustum().isVisible(entry.bounds) && !entry.bounds.contains(cam)) continue;
            if (volume) { // a zone inside a volume draws its lines after the flakes; the flakes hide nothing behind them
                FOOTPRINTS.add(entry.bounds);
                OPAQUE.add(false);
                continue;
            }
            AABB now1 = boundsNow(entry.drawn(now), age);
            if (now1 == null) continue;
            FOOTPRINTS.add(now1);
            OPAQUE.add(entry.spec.material() != Fx2.Material.LIGHT); // light is additive: it hides nothing
        }
    }

    /**
     * The box a sheet covers now (not its whole life's): its surface sampled on a 9 by 9 grid per part, grown by half a
     * block for what lies between the samples; null when nothing of it stands (all its samples have no body or band).
     */
    private static AABB boundsNow(Spec s, double t) {
        double[] o = SAMPLE;
        double minX = Double.MAX_VALUE, minY = Double.MAX_VALUE, minZ = Double.MAX_VALUE;
        double maxX = -Double.MAX_VALUE, maxY = -Double.MAX_VALUE, maxZ = -Double.MAX_VALUE;
        boolean any = false;
        for (int part = 0; part < Fx2Shapes.parts(s); part++) {
            for (int i = 0; i <= 8; i++) {
                for (int j = 0; j <= 8; j++) {
                    Fx2Shapes.surface(s, part, t, i / 8.0, j / 8.0, o);
                    if (o[Fx2Shapes.BODY] <= 0.01 && o[Fx2Shapes.BAND] <= 0.01) continue;
                    if (!Double.isFinite(o[0] + o[1] + o[2])) continue;
                    any = true;
                    minX = Math.min(minX, o[0]);
                    minY = Math.min(minY, o[1]);
                    minZ = Math.min(minZ, o[2]);
                    maxX = Math.max(maxX, o[0]);
                    maxY = Math.max(maxY, o[1]);
                    maxZ = Math.max(maxZ, o[2]);
                }
            }
        }
        return any ? new AABB(minX, minY, minZ, maxX, maxY, maxZ).inflate(0.5) : null;
    }

    /**
     * Whether FxRenderer draws this zone's lines this frame, after its sheets (WarningZoneRenderer asks, and then draws
     * only its base and fill in the entity pass): yes for a zone under a sheet (their boxes as they stand now meet), and
     * for one a sheet that hides what is behind it (not light) stands in front of, seen from the camera (its box meets
     * the line from the camera to the zone's origin, its middle or its far end: a long line or a cone is covered). So a
     * wave or a lava wall between the player and a zone never hides it. Never a zone in real water or under translucent
     * blocks ({@link #underTranslucent}): its lines stay in the entity pass, where the water drawn after them still lets
     * them show.
     */
    public static boolean takesOver(WarningZone zone) {
        if (FOOTPRINTS.isEmpty()) return false;
        AABB box = zone.getBoundingBoxForCulling();
        Vec3 mid = box.getCenter();
        double y = zone.getY();
        double a = Math.toRadians(Float.isNaN(zone.yaw()) ? 0 : zone.yaw());
        boolean reaches = zone.shape() == com.celestialascent.boss.Telegraph.Shape.LINE || zone.shape() == com.celestialascent.boss.Telegraph.Shape.CONE;
        double farX = reaches ? zone.getX() - Math.sin(a) * zone.length() : mid.x, farZ = reaches ? zone.getZ() + Math.cos(a) * zone.length() : mid.z;
        for (int i = 0; i < FOOTPRINTS.size(); i++) {
            AABB f = FOOTPRINTS.get(i);
            if (f.intersects(box) || OPAQUE.get(i) && (crosses(f, zone.getX(), y, zone.getZ()) || crosses(f, mid.x, y, mid.z)
                    || crosses(f, farX, y, farZ))) {
                if (underTranslucent(zone, mid.x, mid.z, farX, farZ)) return false;
                ON_TOP.add(zone);
                return true;
            }
        }
        return false;
    }

    /**
     * Whether a zone lies in real water (any fluid) or under translucent blocks (stained glass, ice, slime) at its origin,
     * its middle or its far end: from its own block up to 8 above. Lines drawn after the translucent blocks would be
     * hidden by them there. Which blocks are translucent the backend says ({@link FxBackend#translucentBlock}).
     */
    private static boolean underTranslucent(WarningZone zone, double midX, double midZ, double farX, double farZ) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return false;
        double[] xs = {zone.getX(), midX, farX}, zs = {zone.getZ(), midZ, farZ};
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        FxBackend be = backend();
        for (int k = 0; k < 3; k++) {
            for (int dy = 0; dy <= 8; dy++) {
                pos.set(xs[k], zone.getY() + 0.05 + dy, zs[k]);
                if (!level.getFluidState(pos).isEmpty()) return true;
                var state = level.getBlockState(pos);
                if (!state.isAir() && be.translucentBlock(state)) return true;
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
        FxBackend be = backend();
        Vec3 cam = e.getCamera().getPosition();
        float pt = partialTick(e);
        // the view's frustum, camera relative (the view matrix is the camera's turn alone): volumes visit only what is in it
        CLIP.set(e.getProjectionMatrix()).mul(e.getModelViewMatrix());
        for (int i = 0; i < 6; i++) {
            CLIP.frustumPlane(i, PLANE);
            VIEW.plane(i, PLANE.x, PLANE.y, PLANE.z, PLANE.w);
        }
        PAINTERS.view(VIEW);
        // one daylight for every painter (FxPainters.skyDaylight): the sky's brightness, none in a dimension without sky
        // light (the End's fixed noon under a black sky), as much as the camera sees of the sky, less in a dark fog
        PAINTERS.daylight(FxPainters.skyDaylight(level.dimensionType().hasSkyLight(), level.getSkyDarken(pt),
                level.getBrightness(LightLayer.SKY, BlockPos.containing(cam)) / 15f, fogBefore + (fogNow - fogBefore) * pt, fogRgb));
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
                if (!it.visible || it.dropped()) { // past the hard ceiling the farthest are left out
                    // a bolt just behind the camera still flashes: its strokes counted without drawing it
                    Spec s = entry.spec;
                    if (s.has(Fx2.FLASH) && (s.kind() == Kind.BOLT || s.kind() == Kind.ARC)
                            && Fx2Hits.boltBrightness(s, t) * entry.fade(now) >= 0.01) {
                        flashed(c, s, Fx2Hits.boltStrike(s, t), t);
                    }
                    continue;
                }
                if (it.quality() == null) { // it came since the last tick: its quality now, the budget's say waits for the tick
                    it.distance = distance(entry.bounds, cam);
                    it.first(FxClientConfig.effective());
                }
                Spec s = entry.drawn(now); // a re-aimed effect eases to its new ends (FxStore.Entry#drawn)
                FxQuality q = it.quality();
                FxForm form = it.form();
                if (q.ordinal() < it.wanted().ordinal()) profileLowered++;
                if (it.silhouette()) profileSilhouettes++;
                profileEstimated += it.cost(ESTIMATE);
                boolean lit = s.kind().isSheet() || s.kind() == Kind.VOLUME || s.kind() == Kind.DEBRIS;
                int light = lit ? light(level, entry) : FxBackend.FULL_BRIGHT;
                int strike = PAINTERS.paint(be, s, t, (float) entry.fade(now), q, form, waterColor(s, c, level), c.memo,
                        cam.x, cam.y, cam.z, light);
                if (s.has(Fx2.FLASH)) flashed(c, s, strike, t);
                effects++;
            }
        } finally {
            long staged = System.nanoTime();
            profilePaintNanos += staged - started;
            boolean timed = profileGpu && be.beginGpuTimer();
            be.endSolid();
            be.endSheets();
            profileStageNanos -= staged;
            try {
                for (WarningZone z : ON_TOP) {
                    if (!z.isRemoved()) be.zoneOnTop(z, z.getX() - cam.x, z.getY() - cam.y, z.getZ() - cam.z, pt);
                }
            } finally {
                ON_TOP.clear();
                be.endZones();
                be.endDepth();
                be.endGlow();
                if (timed) be.endGpuTimer();
                profileStageNanos += System.nanoTime();
            }
            for (long gpu; (gpu = be.pollGpuNanos()) >= 0; ) {
                profileGpuSamples[(int) (profileGpuFrames++ & (profileGpuSamples.length - 1))] = gpu;
            }
        }
        long spent = System.nanoTime() - started;
        profileSamples[(int) (profileFrames & (profileSamples.length - 1))] = spent;
        profileNanos += spent;
        profileMaxNanos = Math.max(profileMaxNanos, spent);
        profileFrames++;
        profileVertices += be.vertices();
        profileEffects += effects;
    }

    /** A bolt with {@link Fx2#FLASH} shows stroke {@code strike} (-1: none): each stroke flashes once (they only count up). */
    private static void flashed(Cache c, Spec s, int strike, double t) {
        if (strike <= c.memo.bolt.flashed) return;
        c.memo.bolt.flashed = strike;
        flashHook.strike(s.to(), (float) Fx2Hits.boltBrightness(s, t));
    }

    private static Cache cache(FxStore.Entry entry) {
        if (!(entry.cache instanceof Cache)) entry.cache = new Cache(entry.spec);
        Cache c = (Cache) entry.cache;
        if (c.item.spec != entry.spec) c.item = c.item.reaimed(entry.spec); // re-aimed: its decided quality kept, its cost anew
        return c;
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

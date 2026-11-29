package com.celestialascent.client.fx;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.BossFxPayload;
import com.celestialascent.boss.WarningZone;
import com.celestialascent.client.WarningZoneRenderer;
import com.celestialascent.core.Fx2;
import com.celestialascent.core.Fx2.Kind;
import com.celestialascent.core.Fx2.Spec;
import com.celestialascent.core.Fx2Shapes;
import com.celestialascent.core.FxStore;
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
import java.util.Comparator;
import java.util.List;

/**
 * Draws the bosses' real effects (Fx 2.0) on this client: keeps what {@link BossFxPayload}s describe ({@link FxStore}:
 * effects end on their own life and with their boss's entity) and draws them after the translucent blocks, nearest
 * first, skipping what is outside the view, drawing effects past {@link #LOD_DISTANCE} blocks or past the frame's vertex
 * budget at low quality ({@link FxQuality}). The painters talk only to an {@link FxBackend} (the port boundary).
 *
 * <p>Warning zones stay readable: a zone under a sheet draws its base and fill in the entity pass as always (seen
 * through the water) and its lines (rim, and the fill's front) here, after the sheets ({@link #takesOver}); the sheets'
 * depth is written only after that, so the lines lie on top of the water or lava over them.
 */
@EventBusSubscriber(modid = CelestialAscent.MODID, value = Dist.CLIENT)
public final class FxRenderer {
    private FxRenderer() {}

    /** Beyond this many blocks effects are drawn in their low form. */
    public static final double LOD_DISTANCE = 64;
    /** Accent particles (spray, lava pops) only this close. */
    private static final double ACCENT_DISTANCE = 48;

    static final String WATER_STILL = "minecraft:block/water_still", WATER_FLOW = "minecraft:block/water_flow";
    static final String LAVA_STILL = "minecraft:block/lava_still", LAVA_FLOW = "minecraft:block/lava_flow";
    static final String ICE = "minecraft:block/ice", SNOW = "minecraft:block/snow";
    static final String FOAM = CelestialAscent.MODID + ":block/fx_foam", WHITE = CelestialAscent.MODID + ":block/fx_white";
    static final String LIGHT = CelestialAscent.MODID + ":block/fx_light", SPARK = CelestialAscent.MODID + ":block/fx_spark";
    static final String FOAM_PUFF = CelestialAscent.MODID + ":block/fx_foam_puff", SPRAY = CelestialAscent.MODID + ":block/fx_spray";
    static final String EMBER = CelestialAscent.MODID + ":block/fx_ember";
    static final String LAVA_CRUST = CelestialAscent.MODID + ":block/fx_lava_crust", LAVA_CRACKS = CelestialAscent.MODID + ":block/fx_lava_cracks";

    /**
     * Called when a bolt with {@link Fx2#FLASH} shows a new stroke: where it strikes and how bright (0 to 1). FX-2 hangs
     * the sky flash here (never full-screen white, switchable).
     */
    @FunctionalInterface
    public interface FlashHook {
        void strike(Vec3 at, float strength);
    }

    public static FlashHook flashHook = (at, strength) -> { };

    private static final FxStore STORE = new FxStore();
    private static VanillaFxBackend backend;
    private static final SheetPainter SHEETS = new SheetPainter();
    private static final BoltPainter BOLTS = new BoltPainter();
    private static final SprayPainter SPRAYS = new SprayPainter();
    private static final SheetPainter.Mat MAT = new SheetPainter.Mat();
    private static final List<FxStore.Entry> ORDER = new ArrayList<>();
    /** This frame's sheets (where a warning zone under them is drawn on top), and the zones taken over. */
    private static final List<AABB> FOOTPRINTS = new ArrayList<>();
    private static final List<WarningZone> ON_TOP = new ArrayList<>();
    private static ClientLevel lastLevel;

    /** Dev (showcase): time spent drawing, frames, vertices and effects drawn, effects lowered or skipped by the budget. */
    public static long profileNanos, profileFrames, profileVertices, profileEffects, profileLowered, profileSkipped;

    /** Per effect: what is sampled once (water colour) and the bolt's lines. */
    private static final class Cache {
        int waterColor = -1;
        double distance;
        final BoltPainter.Cached bolt = new BoltPainter.Cached();
    }

    /** A payload arrived (main thread). */
    public static void accept(BossFxPayload msg) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return;
        if (level != lastLevel) {
            STORE.clear();
            lastLevel = level;
        }
        STORE.accept(msg, level.getGameTime());
    }

    /** The effects this client runs now (read only). */
    public static List<FxStore.Entry> running() {
        return STORE.entries();
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post e) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level != lastLevel) {
            STORE.clear();
            lastLevel = level;
        }
        if (level == null || STORE.isEmpty()) return;
        STORE.tick(level.getGameTime(), id -> level.getEntity(id) != null);
        if (!level.tickRateManager().runsNormally()) return; // frozen: no new spray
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
        }
    }

    /**
     * Before the entities: the sheets' boxes, so a warning zone under one is drawn after them ({@link #takesOver}).
     */
    private static void prepare(RenderLevelStageEvent e) {
        FOOTPRINTS.clear();
        ON_TOP.clear();
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null || STORE.isEmpty()) return;
        double now = level.getGameTime() + partialTick(e);
        for (FxStore.Entry entry : STORE.entries()) {
            double age = entry.age(now);
            if (entry.spec.kind().isSheet() && age >= 0 && age <= entry.life && entry.fade(now) > 0) FOOTPRINTS.add(entry.bounds);
        }
    }

    /**
     * Whether FxRenderer draws this zone's lines this frame, after its sheets (WarningZoneRenderer asks, and then draws
     * only its base and fill in the entity pass): yes for a zone under a sheet.
     */
    public static boolean takesOver(WarningZone zone) {
        if (FOOTPRINTS.isEmpty()) return false;
        AABB box = zone.getBoundingBoxForCulling();
        for (AABB f : FOOTPRINTS) {
            if (f.intersects(box)) {
                ON_TOP.add(zone);
                return true;
            }
        }
        return false;
    }

    private static float partialTick(RenderLevelStageEvent e) {
        return e.getPartialTick().getGameTimeDeltaPartialTick(false); // 1 while frozen, as the entities
    }

    private static void draw(RenderLevelStageEvent e) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || (STORE.isEmpty() && ON_TOP.isEmpty())) return;
        long started = System.nanoTime();
        if (backend == null) backend = new VanillaFxBackend();
        VanillaFxBackend be = backend;
        be.begin();
        Vec3 cam = e.getCamera().getPosition();
        float pt = partialTick(e);
        double now = level.getGameTime() + pt;
        FxQuality base = FxClientConfig.effective();
        ORDER.clear();
        for (FxStore.Entry entry : STORE.entries()) {
            double age = entry.age(now);
            if (age < 0 || age > entry.life || entry.fade(now) <= 0) continue;
            if (!e.getFrustum().isVisible(entry.bounds)) continue;
            Cache c = cache(entry);
            c.distance = distance(entry.bounds, cam);
            ORDER.add(entry);
        }
        ORDER.sort(Comparator.comparingDouble(en -> ((Cache) en.cache).distance));
        int effects = 0;
        for (FxStore.Entry entry : ORDER) {
            Spec s = entry.spec;
            Cache c = (Cache) entry.cache;
            FxQuality q = FxQuality.forced(s.quality());
            if (q == null) q = c.distance > LOD_DISTANCE ? FxQuality.LOW : base;
            int estimate = estimate(s, q);
            if (be.vertices() + estimate > base.budget && q != FxQuality.LOW) {
                q = FxQuality.LOW;
                estimate = estimate(s, q);
                profileLowered++;
            }
            if (be.vertices() + estimate > base.budget && effects > 0) {
                profileSkipped++;
                continue;
            }
            double t = entry.age(now);
            float fade = (float) entry.fade(now);
            if (s.kind().isSheet()) {
                int light = light(level, entry);
                SHEETS.paint(be, s, t, fade, q, mat(s, c, level), cam.x, cam.y, cam.z, light);
                SPRAYS.paint(be, s, t, fade, q, cam.x, cam.y, cam.z, light);
            } else {
                int strike = BOLTS.paint(be, s, t, fade, q, c.bolt, cam.x, cam.y, cam.z);
                if (strike >= 0 && s.has(Fx2.FLASH) && c.bolt.flashed != strike) {
                    c.bolt.flashed = strike;
                    flashHook.strike(s.to(), (float) Fx2Shapes.boltBrightness(s, t));
                }
            }
            effects++;
        }
        be.endEffects();
        if (!ON_TOP.isEmpty()) {
            for (WarningZone z : ON_TOP) {
                if (z.isRemoved()) continue;
                WarningZoneRenderer.renderOnTop(z, z.getX() - cam.x, z.getY() - cam.y, z.getZ() - cam.z, pt, be.buffers());
            }
            ON_TOP.clear();
            be.endZones();
        }
        be.endDepth();
        profileNanos += System.nanoTime() - started;
        profileFrames++;
        profileVertices += be.vertices();
        profileEffects += effects;
    }

    private static int estimate(Spec s, FxQuality q) {
        return s.kind().isSheet() ? SHEETS.estimate(s, q) + SPRAYS.estimate(s, q) : BoltPainter.estimate(s, q);
    }

    private static Cache cache(FxStore.Entry entry) {
        if (!(entry.cache instanceof Cache)) entry.cache = new Cache();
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

    /** The material's look for one effect this frame. */
    private static SheetPainter.Mat mat(Spec s, Cache c, ClientLevel level) {
        VanillaFxBackend be = backend;
        SheetPainter.Mat m = MAT;
        m.spark = m.deep = m.crust = m.cracks = null;
        m.pulse = m.sparkle = m.fresnel = m.rimGlow = m.water = m.facets = false;
        m.depth = true;
        m.bandTiles = m.crustTiles = 1;
        boolean still = s.kind() == Kind.POOL || s.kind() == Kind.DOME;
        m.rim = s.kind() == Kind.DOME ? 0.8f : 0;
        switch (s.material()) {
            case WATER -> {
                if (c.waterColor < 0) c.waterColor = BiomeColors.getAverageWaterColor(level, BlockPos.containing(s.from())) & 0xFFFFFF;
                m.flow = be.sprite(WATER_FLOW);
                m.still = be.sprite(WATER_STILL);
                m.flowTile = 2;
                m.stillTile = 1;
                m.bodyLayer = FxBackend.Layer.SHEET;
                m.tint = s.color() != 0 ? s.color() : c.waterColor;
                oceanColors(m, m.tint, s.color() != 0 ? 0.8f : 0.35f);
                m.baseDark = s.kind() == Kind.FUNNEL && s.has(Fx2.VORTEX) ? 0.65f : 0.22f;
                m.water = true;
                m.alpha = 1f; // times the texture's own 0.7
                m.lit = true;
                m.fresnel = true;
                m.band = be.sprite(FOAM);
                m.bandLayer = FxBackend.Layer.SHEET; // sorted with its water: foam behind a wave stays behind it
                m.bandTiles = still ? 2 : 1; // the foam's 64 pixels over 2 blocks: fine bubbles
                m.bandTint = 0xF4F9FF;
                m.bandAlpha = 0.97f;
                m.bandLit = true;
                m.deep = be.sprite(WHITE);
            }
            case LAVA -> {
                m.flow = be.sprite(LAVA_FLOW);
                m.still = be.sprite(LAVA_STILL);
                m.flowTile = 2;
                m.stillTile = 1;
                m.bodyLayer = FxBackend.Layer.SHEET;
                m.tint = s.color() != 0 ? s.color() : 0xFFFFFF;
                m.alpha = 0.97f;
                m.lit = false;
                m.pulse = true;
                m.band = be.sprite(WHITE);
                m.bandLayer = FxBackend.Layer.GLOW;
                m.bandTint = 0xFFB040;
                m.bandAlpha = 0.55f;
                m.bandLit = false;
                m.crust = be.sprite(LAVA_CRUST);
                m.cracks = be.sprite(LAVA_CRACKS);
                m.crustTiles = still ? 4 : 2; // plates a block or two across
            }
            case ICE -> {
                m.flow = m.still = be.sprite(ICE);
                m.flowTile = m.stillTile = 1.5f;
                m.bodyLayer = FxBackend.Layer.SHEET;
                m.tint = s.color() != 0 ? s.color() : 0xEAF6FF;
                m.alpha = 0.95f; // times the texture's own 0.75
                m.lit = true;
                m.fresnel = true;
                m.band = be.sprite(SNOW);
                m.bandLayer = FxBackend.Layer.SHEET_TOP;
                m.bandTint = 0xFFFFFF;
                m.bandAlpha = 0.85f;
                m.bandLit = true;
                m.sparkle = true;
                m.spark = be.sprite(SPARK);
                m.facets = true;
            }
            case LIGHT -> {
                m.flow = m.still = be.sprite(LIGHT);
                m.flowTile = m.stillTile = 2;
                m.bodyLayer = FxBackend.Layer.GLOW;
                m.tint = s.color() != 0 ? s.color() : 0xFFC24A;
                m.alpha = 0.75f;
                m.lit = false;
                m.rimGlow = true;
                m.depth = false; // a shell of light hides nothing behind it
                m.band = be.sprite(WHITE);
                m.bandLayer = FxBackend.Layer.GLOW;
                m.bandTint = 0xFFF2D0;
                m.bandAlpha = 0.5f;
                m.bandLit = false;
            }
        }
        return m;
    }

    /**
     * Water's three colours from its tint (the biome's water colour, or the spec's): pulled toward a clear ocean teal by
     * keeping {@code keep} of the tint (never navy grey), a dark teal for its thick body and a turquoise for its thin lip.
     */
    private static void oceanColors(SheetPainter.Mat m, int tint, float keep) {
        float tr = ((tint >> 16) & 255) / 255f, tg = ((tint >> 8) & 255) / 255f, tb = (tint & 255) / 255f;
        float r = keep * tr + (1 - keep) * 0.1f, g = keep * tg + (1 - keep) * 0.68f, b = keep * tb + (1 - keep) * 0.8f;
        m.body = rgb(r, g, b);
        m.thin = rgb(r + (0.5f - r) * 0.65f, g + (1f - g) * 0.65f, b + (0.93f - b) * 0.65f);
        m.dark = rgb(r * 0.3f, g * 0.55f, b * 0.62f);
    }

    private static int rgb(float r, float g, float b) {
        return (Math.round(Math.min(1, r) * 255) << 16) | (Math.round(Math.min(1, g) * 255) << 8) | Math.round(Math.min(1, b) * 255);
    }

    // ------------------------------------------------------------------ accents

    /** A little spray where waves curl and break and where jets land, pops over lava: accents, never clouds. */
    private static void accents(ClientLevel level) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        Vec3 eye = mc.player.getEyePosition();
        double now = level.getGameTime();
        double[] out = new double[Fx2Shapes.OUT];
        var rnd = level.random;
        for (FxStore.Entry entry : STORE.entries()) {
            if (entry.stopped() || distance(entry.bounds, eye) > ACCENT_DISTANCE) continue;
            Spec s = entry.spec;
            double t = entry.age(now);
            if (t < 0 || t > entry.life) continue;
            if (s.material() == Fx2.Material.WATER && s.kind() == Kind.WAVE) {
                double curl = Fx2Shapes.waveCurl(s, t), brk = Fx2Shapes.waveBreak(s, t);
                int n = (int) ((curl > 0.55 ? 2 : 0) + 4 * Math.sin(Math.PI * brk));
                for (int i = 0; i < n; i++) {
                    Fx2Shapes.surface(s, Fx2Shapes.WAVE_BODY, t, 0.1 + 0.8 * rnd.nextDouble(), 0.95, out);
                    if (out[Fx2Shapes.BODY] < 0.2) continue;
                    level.addParticle(ParticleTypes.SPLASH, out[0], out[1], out[2], 0, 0.1, 0);
                }
            } else if (s.material() == Fx2.Material.WATER && s.kind() == Kind.TUBE && Fx2Shapes.tubeHead(s, t) >= 1) {
                Vec3 end = Fx2Shapes.tubePoint(s, 1);
                for (int i = 0; i < 2; i++) level.addParticle(ParticleTypes.SPLASH, end.x + rnd.nextGaussian() * 0.3, end.y, end.z + rnd.nextGaussian() * 0.3, 0, 0.2, 0);
            } else if (s.material() == Fx2.Material.LAVA && rnd.nextInt(4) == 0) {
                for (int part = 0; part < Math.max(1, Fx2Shapes.parts(s)) && part < 2; part++) {
                    Fx2Shapes.surface(s, part, t, rnd.nextDouble(), rnd.nextDouble(), out);
                    if (out[Fx2Shapes.BODY] > 0.3) level.addParticle(ParticleTypes.LAVA, out[0], out[1] + 0.05, out[2], 0, 0, 0);
                }
            }
        }
    }
}

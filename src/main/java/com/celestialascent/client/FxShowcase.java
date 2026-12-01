package com.celestialascent.client;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.Telegraph;
import com.celestialascent.client.fx.FxClientConfig;
import com.celestialascent.client.fx.FxQuality;
import com.celestialascent.client.fx.FxRenderer;
import com.celestialascent.core.Fx;
import com.celestialascent.core.Fx2;
import com.celestialascent.core.Fx2.Material;
import com.celestialascent.core.Fx2.Spec;
import com.celestialascent.core.Fx2Hits;
import com.celestialascent.core.Fx2Shapes;
import com.celestialascent.core.Scheduler;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

import java.util.List;
import java.util.Locale;
import java.util.function.BiConsumer;

/**
 * The Fx 2.0 gallery ({@code -PshowcaseOnly='fx_gallery.*'}): every sheet in every material at several moments of its
 * life side by side, close looks at the wave from a player's eyes, bolts and arcs, a wave crest crossing its warning
 * zone (front and zone in step), the four quality levels side by side, a zone on top of a lava pool, glow behind nearer
 * sheets (hidden by them), and the renderer's cost at the client's high and low settings. Effects come from a real boss ({@link CelestialBoss#fx}, the late-start hook for the strips) hidden under the
 * floor; every shot is frozen ({@code /tick freeze}) once its effects stand where they should.
 */
@EventBusSubscriber(modid = CelestialAscent.MODID, value = Dist.CLIENT)
final class FxShowcase {
    private FxShowcase() {}

    private static final String ANCHOR = "fx_anchor";
    /** Ticks after a step's start before its effects begin: the last step's effects have faded out by then. */
    private static final int SETTLE = 8;
    /** Left to right on screen (the camera looks south: +x is on its left). */
    private static final double[] ROW = {13.5, 4.5, -4.5, -13.5};
    private static final String STRIP_CAM = "0 207 -8 0 24";

    static void build() {
        Showcase.step(60, "fx_gallery_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
            Showcase.cmd(p, "tick unfreeze");
            Showcase.cmd(p, "kill @e[type=!minecraft:player]");
            Showcase.cmd(p, "fill -24 200 -12 24 216 30 minecraft:air");
            Showcase.cmd(p, "fill -24 199 -12 24 199 30 minecraft:grass_block");
            Showcase.cmd(p, "time set 6000");
            Showcase.cmd(p, "weather clear");
            Showcase.cmd(p, "summon celestialascent:frost_titan 0 188 8 {NoAI:1b,Silent:1b,Invulnerable:1b,NoGravity:1b,IntroDone:1b,"
                    + "PersistenceRequired:1b,Tags:[\"" + ANCHOR + "\"]}");
            Showcase.cmd(p, "tp @s " + STRIP_CAM);
        });
        for (Material m : Material.values()) strips(m);
        eyeLevel();
        whirlpools();
        lavaLooks();
        closeUps();
        bolts();
        waveOverZone();
        quality();
        zoneOnLava();
        zonesInWaterAndLight();
        depthOrder();
        volumes();
        beams();
        starsLooks();
        debris();
        flashes();
        cloudsAndChurn();
        empireLooks();
        polishLooks(); // before the daylight set: its End trip leaves a "defeated" card on screen for a few seconds
        daylight();
        // the animation check's summary over every frame so far (the gallery's End trip included), before the perf gate
        Showcase.STEPS.add(new Showcase.Step(5, p -> Showcase.client(Showcase::animCheckEnd), "fx_gallery_anim_check_result", 0, 0,
                CameraType.FIRST_PERSON));
        perf();
        Showcase.step(5, null, 0, 0, "tick unfreeze", "kill @e[tag=" + ANCHOR + "]", "fill -24 200 -12 24 216 30 minecraft:air",
                "fill -24 199 -12 24 199 24 minecraft:smooth_quartz", "fill -24 199 25 24 199 30 minecraft:air", "time set 6000");
    }

    // ------------------------------------------------------------------ the steps

    /**
     * A frozen shot: after {@link #SETTLE} ticks the boss's earlier effects are gone and {@code effects} start; then the
     * game freezes (after {@code freezeAfter} more ticks: real time for the zones), and the shot is taken at the end.
     */
    private static void shot(String name, String cam, int freezeAfter, BiConsumer<ServerPlayer, CelestialBoss> effects) {
        Showcase.STEPS.add(new Showcase.Step(SETTLE + freezeAfter + 22, p -> {
            Showcase.cmd(p, "tick unfreeze");
            Showcase.cmd(p, "kill @e[type=celestialascent:warning_zone]");
            Showcase.cmd(p, "fill -12 200 10 12 200 16 minecraft:air"); // the arcs' end rods
            Showcase.cmd(p, "time set 6000"); // a shot may make it night
            Showcase.cmd(p, "tp @s " + cam);
            CelestialBoss anchor = anchor(p);
            if (anchor == null) return;
            anchor.clearFx();
            Scheduler.later(p.serverLevel(), SETTLE, () -> {
                effects.accept(p, anchor);
                if (freezeAfter <= 0) Showcase.cmd(p, "tick freeze");
                else Scheduler.later(p.serverLevel(), freezeAfter, () -> Showcase.cmd(p, "tick freeze"));
            });
        }, name, 0, 0, CameraType.FIRST_PERSON));
    }

    private static CelestialBoss anchor(ServerPlayer p) {
        List<CelestialBoss> found = p.serverLevel().getEntitiesOfClass(CelestialBoss.class, new AABB(-40, 150, -40, 40, 260, 60),
                b -> b.getTags().contains(ANCHOR));
        return found.isEmpty() ? null : found.getFirst();
    }

    private static Vec3 at(double x, double z) {
        return new Vec3(x, 200, z);
    }

    /** Four copies of each sheet in one material, each further into its life (left to right). */
    private static void strips(Material m) {
        String mat = m.name().toLowerCase(Locale.ROOT);
        // travelling toward the camera and to its right: the face, the curl and the back all show
        strip("fx_gallery_wave_" + mat, STRIP_CAM, new int[]{5, 15, 27, 36},
                x -> Fx2.wave(at(x + 3, 21), at(x - 2, 7), 3.4, 3.4, 30).material(m));
        strip("fx_gallery_wall_" + mat, "0 205 -6 0 14", new int[]{3, 14, 40, 56},
                x -> Fx2.wall(at(x - 3.5, 12), at(x + 3.5, 12), 4.5, 60).material(m));
        strip("fx_gallery_funnel_" + mat, "0 206 -8 0 16", new int[]{4, 20, 50, 76}, x -> Fx2.funnel(at(x, 12), 3.2, 6, 80).material(m));
        strip("fx_gallery_tube_" + mat, "0 206 -6 0 18", new int[]{2, 5, 20, 37},
                x -> Fx2.tube(new Vec3(x - 1.5, 205.5, 6), at(x + 1.5, 15), 0.55, 40).height(1.2).material(m));
        strip("fx_gallery_pool_" + mat, "0 211 -5 0 42", new int[]{3, 12, 40, 72}, x -> Fx2.pool(at(x, 10), 3.6, 80).material(m));
        strip("fx_gallery_dome_" + mat, "0 205 -6 0 14", new int[]{2, 7, 30, 55}, x -> Fx2.dome(at(x, 12), 3, 60).material(m));
    }

    private interface At {
        Spec spec(double x);
    }

    private static void strip(String name, String cam, int[] ages, At make) {
        shot(name, cam, 0, (p, a) -> {
            for (int i = 0; i < ROW.length; i++) a.fxStartedAgo(make.spec(ROW[i]), ages[i]);
        });
    }

    /** A camera with its eyes at (x, y, z) looking at (tx, ty, tz), as a tp argument (the feet 1.62 below the eyes). */
    private static String eyes(double x, double y, double z, double tx, double ty, double tz) {
        double dx = tx - x, dy = ty - y, dz = tz - z;
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
        return String.format(Locale.ROOT, "%.2f %.2f %.2f %.1f %.1f", x, y - 1.62, z, yaw, pitch);
    }

    /** The first seed whose wave starts to break at one end (false) or near its middle (true). */
    private static long peelSeed(boolean middle) {
        for (long seed = 1; seed < 10_000; seed++) {
            double o = Fx2Hits.wavePeelOrigin(Fx2.wave(at(0, 0), at(0, 1), 1, 1, 10).seed(seed));
            if (middle ? o > 0.4 && o < 0.6 : o < 0.2) return seed;
        }
        return 1;
    }

    /**
     * The Tide Titan's wave from a player's eyes (standing on the floor): coming at them (the rising face, the curling
     * lip, the foam on its crest), breaking in front of them (the lip crashing, white water rolling at them, the foam
     * left on the draining water); the barrel from the side and from in front of the shoulder as it curls.
     */
    private static void eyeLevel() {
        long end = peelSeed(false);
        String eye = eyes(0, 201.62, 0, 0, 202.6, 12);
        // the break peels from one end: that end rears up and pitches first while the rest still swells
        for (int k : new int[]{10, 18, 23, 26}) {
            shot("fx_gallery_wave_eye_approach_t" + k, eye, 0,
                    (p, a) -> a.fxStartedAgo(Fx2.wave(at(0, 30), at(0, 8), 10, 4.5, 30).seed(end), k));
        }
        for (int k : new int[]{29, 32, 35, 39, 44}) {
            shot("fx_gallery_wave_eye_break_t" + k, eye, 0,
                    (p, a) -> a.fxStartedAgo(Fx2.wave(at(0, 30), at(0, 8), 10, 4.5, 30).seed(end), k));
        }
        // from the side: travelling left to right across the view, the break starting at its far end
        for (int k : new int[]{22, 26, 29}) {
            shot("fx_gallery_wave_side_curl_t" + k, eyes(-8.5, 201.62, -1, -8.5, 202.2, 13), 0,
                    (p, a) -> a.fxStartedAgo(Fx2.wave(at(10, 13), at(-12, 13), 6, 4.5, 30).seed(end), k));
        }
        // from ahead of its shoulder, into the barrel
        shot("fx_gallery_wave_barrel", eyes(-4.5, 201.62, 3, 1, 202.6, 14), 0,
                (p, a) -> a.fxStartedAgo(Fx2.wave(at(10, 13), at(-3, 13), 7, 4.5, 30).seed(end), 27));
        // the peel along a long crest, from high up
        shot("fx_gallery_wave_peel", "0 210 -6 0 32", 0,
                (p, a) -> a.fxStartedAgo(Fx2.wave(at(0, 26), at(0, 12), 14, 4, 30).seed(end), 31));
    }

    /** The whirlpool: from above (spiral arms, eye), from a player's eyes (the bowl sloping into the eye), and the spout. */
    private static void whirlpools() {
        shot("fx_gallery_whirlpool_top", eyes(0, 213, 6, 0, 200, 13), 0, (p, a) -> a.fxStartedAgo(Fx2.whirlpool(at(0, 13), 6, 200), 60));
        shot("fx_gallery_whirlpool_eye", eyes(0, 201.62, 3, 0, 200.4, 13), 0, (p, a) -> a.fxStartedAgo(Fx2.whirlpool(at(0, 13), 6, 200), 60));
        shot("fx_gallery_whirlpool_close", eyes(-3, 204.5, 7, 0, 200.5, 13), 0,
                (p, a) -> a.fxStartedAgo(Fx2.whirlpool(at(0, 13), 4.5, 200), 60));
        shot("fx_gallery_whirlpool_spout", eyes(0, 202.5, 3, 0, 201.5, 13), 0,
                (p, a) -> a.fxStartedAgo(Fx2.whirlpool(at(0, 13), 5, 200).spout(3.5), 60));
        shot("fx_gallery_whirlpool_opening", eyes(0, 206, 2, 0, 200, 13), 0, (p, a) -> {
            for (int i = 0; i < 3; i++) a.fxStartedAgo(Fx2.whirlpool(at(-9 + 9 * i, 13), 3.6, 200), new int[]{4, 9, 40}[i]);
        });
    }

    /** Lava: a wave from the side and from the front by night (crust, cracks, its hot nose), a pool by night (drifting islands). */
    private static void lavaLooks() {
        for (int k : new int[]{24, 40, 52}) {
            shot("fx_gallery_lava_wave_side_t" + k, eyes(5, 202.2, 0, 5, 201.8, 13), 0,
                    (p, a) -> a.fxStartedAgo(Fx2.wave(at(-12, 13), at(10, 13), 5, 3.5, 40).material(Material.LAVA).seed(77), k));
        }
        shot("fx_gallery_lava_wave_night", eyes(0, 201.62, 0, 0, 202, 12), 0, (p, a) -> {
            Showcase.cmd(p, "time set 18000");
            a.fxStartedAgo(Fx2.wave(at(0, 26), at(0, 9), 7, 3.6, 40).material(Material.LAVA).seed(78), 34);
        });
        shot("fx_gallery_lava_pool_night", eyes(0, 206.5, 3, 0, 200, 12), 0, (p, a) -> {
            Showcase.cmd(p, "time set 18000");
            a.fxStartedAgo(Fx2.pool(at(0, 12), 6.5, 400).material(Material.LAVA).seed(79), 120);
        });
        shot("fx_gallery_lava_pool_day", eyes(0, 206.5, 3, 0, 200, 12), 0,
                (p, a) -> a.fxStartedAgo(Fx2.pool(at(0, 12), 6.5, 400).material(Material.LAVA).seed(79), 120));
    }

    /** The wave from a player's eyes: coming at them, then from the side as it passes; a few close looks at the rest. */
    private static void closeUps() {
        for (int k : new int[]{6, 16, 26, 32, 37}) {
            shot("fx_gallery_wave_close_t" + k, "0 201.62 0 0 -4", 0, (p, a) -> a.fxStartedAgo(Fx2.wave(at(0, 24), at(0, 8), 7, 4.5, 30), k));
        }
        for (int k : new int[]{14, 26, 36}) {
            shot("fx_gallery_wave_side_t" + k, "-1 202.5 0 0 8", 0, (p, a) -> a.fxStartedAgo(Fx2.wave(at(-12, 13), at(10, 13), 4, 4, 30), k));
        }
        shot("fx_gallery_wave_lava_close", "0 201.62 0 0 -2", 0,
                (p, a) -> a.fxStartedAgo(Fx2.wave(at(0, 24), at(0, 8), 7, 4.5, 30).material(Material.LAVA), 24));
        shot("fx_gallery_pool_lava_close", "0 204 4 0 45", 0, (p, a) -> a.fxStartedAgo(Fx2.pool(at(0, 10), 5, 200).material(Material.LAVA), 40));
        shot("fx_gallery_funnel_water_close", "0 203 2 0 6", 0, (p, a) -> a.fxStartedAgo(Fx2.funnel(at(0, 11), 4.5, 7, 200), 40));
        shot("fx_gallery_dome_ice_close", "0 202 3 0 6", 0, (p, a) -> a.fxStartedAgo(Fx2.dome(at(0, 10), 3.5, 200).material(Material.ICE), 40));
        shot("fx_gallery_tube_water_close", "-4 202 4 -60 12", 0,
                (p, a) -> a.fxStartedAgo(Fx2.tube(new Vec3(-2, 205, 6), at(6, 12), 0.7, 200).height(1.5), 30));
        shot("fx_gallery_dome_light_close", "0 202 3 0 6", 0, (p, a) -> a.fxStartedAgo(Fx2.dome(at(0, 10), 3.5, 200).material(Material.LIGHT), 40));
        shot("fx_gallery_dome_water_close", "0 202 3 0 6", 0, (p, a) -> a.fxStartedAgo(Fx2.dome(at(0, 10), 3.5, 200), 40));
    }

    /** Storm, Seraph and Void bolts at their first flash (day and night), one up close, and a chain of arcs. */
    private static void bolts() {
        int[] colors = {0x9FC4FF, 0xFFD36B, 0xB06BFF};
        BiConsumer<ServerPlayer, CelestialBoss> three = (p, a) -> {
            for (int i = 0; i < 3; i++) {
                double x = -10 + 10 * i;
                a.fxStartedAgo(Fx2.bolt(new Vec3(x + 3, 226, 16), at(x, 14), 8).color(colors[i]).seed(1000 + i), 0);
            }
        };
        shot("fx_gallery_bolts", "0 204 -6 0 -12", 0, three);
        shot("fx_gallery_bolts_night", "0 204 -6 0 -12", 0, (p, a) -> {
            Showcase.cmd(p, "time set 18000");
            three.accept(p, a);
        });
        shot("fx_gallery_bolt_close", "-3 202 -1 10 -20", 0, (p, a) -> a.fxStartedAgo(Fx2.bolt(new Vec3(2, 224, 9), at(0, 6), 8).seed(77), 0));
        shot("fx_gallery_arcs", "0 203 4 0 10", 0, (p, a) -> {
            Showcase.cmd(p, "time set 18000");
            Vec3[] pts = {new Vec3(-9, 201.5, 12), new Vec3(-3, 202.2, 15), new Vec3(3, 201.6, 12), new Vec3(9, 202.4, 15)};
            for (Vec3 v : pts) Showcase.cmd(p, "setblock " + (int) Math.floor(v.x) + " 200 " + (int) Math.floor(v.z) + " minecraft:end_rod");
            for (int i = 0; i + 1 < pts.length; i++) a.fxStartedAgo(Fx2.arc(pts[i], pts[i + 1], 40).color(0xB06BFF).seed(50 + i), 3);
        });
    }

    /** A wave and the line zone over its path, started together: the zone's fill and the wave's foot in step. */
    private static void waveOverZone() {
        Vec3 a = at(0, 24), b = at(0, 4);
        for (int k : new int[]{8, 16, 24}) {
            shot("fx_gallery_wave_zone_t" + k, "-11 208 10 -90 28", k, (p, boss) -> {
                Fx.warn(p.serverLevel(), Telegraph.line(a, b, 3.5), 30, CelestialBoss.accentColor("tide_titan"));
                boss.fx(Fx2.wave(a, b, 3.5, 3.2, 30));
            });
        }
        shot("fx_gallery_wave_zone_front_t16", "0 205 -4 0 25", 16, (p, boss) -> {
            Fx.warn(p.serverLevel(), Telegraph.line(a, b, 3.5), 30, CelestialBoss.accentColor("tide_titan"));
            boss.fx(Fx2.wave(a, b, 3.5, 3.2, 30));
        });
    }

    /** The same curling wave and the same bolt at low, medium, high and ultra (left to right). */
    private static void quality() {
        shot("fx_gallery_quality", STRIP_CAM, 0, (p, a) -> {
            for (int i = 0; i < 4; i++) a.fxStartedAgo(Fx2.wave(at(ROW[i], 20), at(ROW[i], 6), 3.6, 3.4, 30).seed(4242).quality(i + 1), 26);
        });
        shot("fx_gallery_quality_close", "0 203.5 1 0 14", 0, (p, a) -> {
            double[] xs = {7.5, 2.5, -2.5, -7.5};
            for (int i = 0; i < 4; i++) a.fxStartedAgo(Fx2.wave(at(xs[i], 16), at(xs[i], 9), 2.2, 2.6, 30).seed(4242).quality(i + 1), 26);
        });
        shot("fx_gallery_quality_bolt", "0 204 -6 0 -12", 0, (p, a) -> {
            for (int i = 0; i < 4; i++) {
                a.fxStartedAgo(Fx2.bolt(new Vec3(ROW[i] + 2, 224, 15), at(ROW[i], 14), 8).seed(31).quality(i + 1), 0);
            }
        });
    }

    /** Warning zones on a lava pool and across a water pool: drawn on top of the sheets. */
    private static void zoneOnLava() {
        shot("fx_gallery_zone_on_lava", "0 209 2 0 50", 20, (p, a) -> {
            a.fxStartedAgo(Fx2.pool(at(-5, 12), 5.5, 300).material(Material.LAVA), 40);
            a.fxStartedAgo(Fx2.pool(at(7, 12), 5.5, 300), 40);
            var level = p.serverLevel();
            Fx.warn(level, Telegraph.circle(at(-5, 12), 2.5), 40, CelestialBoss.accentColor("magma_titan"));
            Fx.warn(level, Telegraph.ring(at(7, 12), 1.5, 3.5), 40, CelestialBoss.accentColor("tide_titan"));
            Fx.warn(level, Telegraph.line(at(-12, 7), at(12, 7), 1.1), 40, CelestialBoss.accentColor("storm_titan"));
        });
    }

    /**
     * A zone on a flooded floor (real water) with a whirlpool and a wave near the camera: it keeps its lines in the entity
     * pass, so the water drawn after it does not hide them. Then zones under the light material (a Seraph light dome and a
     * halo disc): their rims keep their contrast through the additive gold.
     */
    private static void zonesInWaterAndLight() {
        shot("fx_gallery_zone_flooded", eyes(0, 204, 1, 0, 200.2, 12), 20, (p, a) -> {
            Showcase.cmd(p, "fill -11 200 5 11 200 21 minecraft:water");
            var level = p.serverLevel();
            a.fxStartedAgo(Fx2.whirlpool(new Vec3(-5, 200.9, 13), 4, 300), 60); // on the water's surface
            a.fxStartedAgo(Fx2.wave(new Vec3(6, 200.9, 22), new Vec3(6, 200.9, 8), 3, 3, 30), 14);
            Fx.warn(level, Telegraph.circle(at(-5, 13), 2.5), 40, CelestialBoss.accentColor("tide_titan")); // on the bed, under water
            Fx.warn(level, Telegraph.line(at(-9, 8), at(9, 8), 1.1), 40, CelestialBoss.accentColor("storm_titan"));
            Fx.warn(level, Telegraph.circle(at(6, 15), 2), 40, CelestialBoss.accentColor("magma_titan"));
        });
        Showcase.step(5, null, 0, 0, "fill -24 200 -12 24 201 30 minecraft:air"); // the water and what flowed out of it
        shot("fx_gallery_zone_under_light", eyes(0, 206, 2, 0, 200, 13), 20, (p, a) -> {
            var level = p.serverLevel();
            a.fxStartedAgo(Fx2.dome(at(-5.5, 13), 4, 300).material(Material.LIGHT).seed(61), 40);
            a.fxStartedAgo(Fx2.pool(at(6, 13), 4.5, 300).material(Material.LIGHT).seed(62), 40);
            Fx.warn(level, Telegraph.circle(at(-5.5, 13), 3), 40, CelestialBoss.accentColor("astral_seraph"));
            Fx.warn(level, Telegraph.ring(at(6, 13), 1.5, 3.5), 40, CelestialBoss.accentColor("astral_seraph"));
            Fx.warn(level, Telegraph.line(at(-12, 8), at(12, 8), 1.1), 40, CelestialBoss.accentColor("storm_titan"));
        });
        shot("fx_gallery_zone_under_light_night", eyes(0, 206, 2, 0, 200, 13), 20, (p, a) -> {
            Showcase.cmd(p, "time set 18000");
            var level = p.serverLevel();
            a.fxStartedAgo(Fx2.dome(at(-5.5, 13), 4, 300).material(Material.LIGHT).seed(61), 40);
            a.fxStartedAgo(Fx2.pool(at(6, 13), 4.5, 300).material(Material.LIGHT).seed(62), 40);
            Fx.warn(level, Telegraph.circle(at(-5.5, 13), 3), 40, CelestialBoss.accentColor("astral_seraph"));
            Fx.warn(level, Telegraph.ring(at(6, 13), 1.5, 3.5), 40, CelestialBoss.accentColor("astral_seraph"));
            Fx.warn(level, Telegraph.line(at(-12, 8), at(12, 8), 1.1), 40, CelestialBoss.accentColor("storm_titan"));
        });
    }

    /**
     * Glow is depth tested against the sheets in front of it: a bolt striking behind a wave (the wave hides its lower
     * part), a lava pool behind an ice wall by night (its cracks and embers do not shine through the ice), a lava dome and
     * an ice dome seen from close (the far side's glowing or frosted foot ring stays behind the near shell); and a zone
     * behind a lava wall keeps its outline on top.
     */
    private static void depthOrder() {
        long end = peelSeed(false);
        shot("fx_gallery_depth_bolt_behind_wave", eyes(0, 201.62, 0, 0, 204, 14), 0, (p, a) -> {
            a.fxStartedAgo(Fx2.wave(at(0, 19), at(0, 9), 8, 4.5, 30).seed(end), 20);
            a.fxStartedAgo(Fx2.bolt(new Vec3(3, 228, 25), at(0.5, 24), 8).color(0x9FC4FF).seed(1000), 0);
        });
        shot("fx_gallery_depth_lava_behind_ice", eyes(0, 202.2, 1, 0, 201.2, 14), 0, (p, a) -> {
            Showcase.cmd(p, "time set 18000");
            a.fxStartedAgo(Fx2.wall(at(-5.5, 8.5), at(5.5, 8.5), 4.5, 300).material(Material.ICE).seed(41), 40);
            a.fxStartedAgo(Fx2.pool(at(0, 14.5), 5.5, 400).material(Material.LAVA).seed(79), 120);
        });
        shot("fx_gallery_depth_domes", eyes(0, 202, 3, 0, 201.5, 12), 0, (p, a) -> {
            a.fxStartedAgo(Fx2.dome(at(-4, 11.5), 3, 200).material(Material.LAVA).seed(42), 40);
            a.fxStartedAgo(Fx2.dome(at(4, 11.5), 3, 200).material(Material.ICE).seed(43), 40);
        });
        shot("fx_gallery_depth_zone_behind_lava", eyes(0, 202.5, 0, 0, 200.5, 14), 20, (p, a) -> {
            a.fxStartedAgo(Fx2.wall(at(-6, 8), at(6, 8), 3.5, 300).material(Material.LAVA).seed(44), 40);
            Fx.warn(p.serverLevel(), Telegraph.circle(at(0, 13), 3), 40, CelestialBoss.accentColor("magma_titan"));
        });
    }

    // ------------------------------------------------------------------ FX-2: volumes, beams, debris, the flash

    private static void night(ServerPlayer p) {
        Showcase.cmd(p, "time set 18000");
    }

    /**
     * Every volume from outside and from inside (the camera in its fog), by day and by night where it matters: a driving
     * blizzard with warning zones in it (thinned around them), rain, embers over a lava pool, star dust, void motes, motes
     * of light; and four small blizzards at low, medium, high and ultra.
     */
    private static void volumes() {
        String outside = eyes(-3, 203.5, -9, 0, 206, 16), inside = eyes(0, 201.62, 9, 0, 201.8, 24);
        BiConsumer<ServerPlayer, CelestialBoss> blizzard = (p, a) -> {
            a.fxStartedAgo(Fx2.blizzard(at(0, 16), 13, 14, 2000).wind(11, -1, 3).seed(901), 100);
            var level = p.serverLevel();
            Fx.warn(level, Telegraph.circle(at(-1, 19), 3), 40, CelestialBoss.accentColor("frost_titan"));
            Fx.warn(level, Telegraph.line(at(-9, 13), at(9, 13), 1.1), 40, CelestialBoss.accentColor("frost_titan"));
        };
        shot("fx_gallery_blizzard", outside, 20, blizzard);
        shot("fx_gallery_blizzard_night", outside, 20, (p, a) -> {
            night(p);
            blizzard.accept(p, a);
        });
        shot("fx_gallery_blizzard_inside", inside, 20, blizzard);
        shot("fx_gallery_blizzard_inside_night", inside, 20, (p, a) -> {
            night(p);
            blizzard.accept(p, a);
        });
        BiConsumer<ServerPlayer, CelestialBoss> rain = (p, a) -> a.fxStartedAgo(Fx2.rain(at(0, 16), 14, 15, 2000).wind(5, 0, 2).seed(902), 100);
        shot("fx_gallery_rain", outside, 0, rain);
        shot("fx_gallery_rain_inside", inside, 0, rain);
        shot("fx_gallery_rain_night", outside, 0, (p, a) -> {
            night(p);
            rain.accept(p, a);
        });
        BiConsumer<ServerPlayer, CelestialBoss> embers = (p, a) -> {
            a.fxStartedAgo(Fx2.pool(at(0, 16), 6, 2000).material(Material.LAVA).seed(903), 100);
            a.fxStartedAgo(Fx2.embers(at(0, 16), 10, 10, 2000).seed(904), 100);
        };
        shot("fx_gallery_embers_night", outside, 0, (p, a) -> {
            night(p);
            embers.accept(p, a);
        });
        shot("fx_gallery_embers_inside_night", inside, 0, (p, a) -> {
            night(p);
            embers.accept(p, a);
        });
        BiConsumer<ServerPlayer, CelestialBoss> dust = (p, a) -> a.fxStartedAgo(Fx2.stardust(at(0, 16), 11, 12, 2000).seed(905), 100);
        shot("fx_gallery_stardust_night", outside, 0, (p, a) -> {
            night(p);
            dust.accept(p, a);
        });
        shot("fx_gallery_stardust_inside_night", inside, 0, (p, a) -> {
            night(p);
            dust.accept(p, a);
        });
        BiConsumer<ServerPlayer, CelestialBoss> motes = (p, a) -> a.fxStartedAgo(Fx2.motes(at(0, 16), 11, 12, 2000).seed(906), 100);
        shot("fx_gallery_motes", outside, 0, motes);
        shot("fx_gallery_motes_inside", inside, 0, motes);
        shot("fx_gallery_glints_night", outside, 0, (p, a) -> {
            night(p);
            a.fxStartedAgo(Fx2.volume(at(0, 16), 9, 10, 2000).material(Material.LIGHT).seed(907), 100);
        });
        shot("fx_gallery_volume_quality", eyes(0, 203.5, 3, 0, 203, 14), 0, (p, a) -> {
            for (int i = 0; i < 4; i++) {
                a.fxStartedAgo(Fx2.blizzard(at(ROW[i] * 0.75, 13), 3.6, 7, 2000).seed(908).quality(i + 1), 100);
            }
        });
        // the haze slices: a blizzard and rain (radius 10) seen from outside at 15, 25 and 35 blocks by day and night, and
        // walking in from 3 blocks outside to 3 inside (the slices hand over to the fog)
        Showcase.step(5, null, 0, 0, "fill -24 199 -40 24 199 -13 minecraft:grass_block", "fill -24 200 -40 24 216 -13 minecraft:air");
        haze("blizzard", (p, a) -> a.fxStartedAgo(Fx2.blizzard(at(0, 22), 10, 14, 2000).wind(11, -1, 3).seed(909), 100));
        haze("rain", (p, a) -> a.fxStartedAgo(Fx2.rain(at(0, 22), 10, 15, 2000).wind(5, 0, 2).seed(910), 100));
        Showcase.step(5, null, 0, 0, "fill -24 199 -40 24 199 -13 minecraft:air");
    }

    /** One volume's haze shots ({@link #volumes}): outside at 15, 25 and 35 blocks, day and night; walking in. */
    private static void haze(String name, BiConsumer<ServerPlayer, CelestialBoss> volume) {
        for (int d : new int[]{15, 25, 35}) {
            String cam = eyes(0, 201.62, 12 - d, 0, 205, 22);
            shot("fx_gallery_haze_" + name + "_" + d, cam, 0, volume);
            shot("fx_gallery_haze_" + name + "_night_" + d, cam, 0, (p, a) -> {
                night(p);
                volume.accept(p, a);
            });
        }
        for (int depth : new int[]{-3, -1, 1, 3}) {
            shot("fx_gallery_haze_" + name + "_in_" + (depth < 0 ? "m" : "p") + Math.abs(depth), eyes(0, 201.62, 12 + depth, 0, 202.5, 30), 0,
                    volume);
        }
    }

    /**
     * Beams: a light pillar, a pulsing red laser, a void ray and a green repair beam by day and by night, one up close;
     * and beams behind sheets: behind a wave (its thick body hides them, its thin lip and the sky above do not) and
     * through a water dome (a bubble's clear face lets it show).
     */
    private static void beams() {
        String cam = eyes(0, 203.5, -3, 0, 205, 14);
        BiConsumer<ServerPlayer, CelestialBoss> four = (p, a) -> {
            a.fxStartedAgo(Fx2.beam(new Vec3(-10, 224, 18), at(-10, 18), 1.5, 400).seed(911), 30);
            a.fxStartedAgo(Fx2.beam(new Vec3(-4, 204, 24), new Vec3(5, 201.2, 9), 0.42, 400).color(0xFF3A3A).with(Fx2.PULSE).seed(912), 30);
            a.fxStartedAgo(Fx2.beam(new Vec3(12, 213, 24), at(6, 13), 1.1, 400).material(Material.VOID).seed(913), 30);
            a.fxStartedAgo(Fx2.beam(new Vec3(-7, 202, 10), new Vec3(1, 204.5, 13), 0.32, 400).color(0x5CFF8A).seed(914), 30);
        };
        shot("fx_gallery_beams", cam, 0, four);
        shot("fx_gallery_beams_night", cam, 0, (p, a) -> {
            night(p);
            four.accept(p, a);
        });
        shot("fx_gallery_beam_close", eyes(-2.5, 202.5, 6, 0, 205, 12), 0,
                (p, a) -> a.fxStartedAgo(Fx2.beam(new Vec3(1, 216, 12), at(0, 11), 1.2, 400).seed(915), 30));
        long end = peelSeed(false);
        shot("fx_gallery_depth_beam_behind_wave", eyes(0, 201.62, 0, 0, 204, 14), 0, (p, a) -> {
            a.fxStartedAgo(Fx2.wave(at(0, 19), at(0, 9), 8, 4.5, 30).seed(end), 20);
            a.fxStartedAgo(Fx2.beam(new Vec3(-3, 216, 24), at(-2, 23), 1.2, 400).seed(916), 30);
            a.fxStartedAgo(Fx2.beam(new Vec3(14, 202.5, 24), new Vec3(-14, 203, 23), 0.45, 400).color(0xFF3A3A).seed(917), 30);
        });
        shot("fx_gallery_depth_beam_behind_dome", eyes(0, 202, 2, 0, 202, 12), 0, (p, a) -> {
            a.fxStartedAgo(Fx2.dome(at(0, 11), 3.5, 400).seed(918), 60);
            a.fxStartedAgo(Fx2.beam(new Vec3(-8, 202.5, 13), new Vec3(8, 202.5, 13), 0.5, 400).color(0xFF3A3A).seed(919), 30);
            a.fxStartedAgo(Fx2.beam(new Vec3(1.2, 214, 14), at(1.2, 14), 0.9, 400).seed(920), 30);
        });
    }

    /**
     * The Stars lane's looks (Bosses 2.0 stage c): beams' flares capped (pillars 0.4, 0.8, 1.5 and 2.6 wide from the sky:
     * the wide ones no longer grow a cap the size of a house over their top or a plate over their foot), and rim shells
     * ({@code Fx2.RIM}: a shell of light clear face-on, bright edge-on) beside the same shells without it, by night and by
     * day: a low spreading dome and a bubble.
     */
    private static void starsLooks() {
        String cam = eyes(0, 203.5, -3, 0, 206, 14);
        shot("fx_gallery_beam_flare_caps", cam, 0, (p, a) -> {
            night(p);
            double[] widths = {0.4, 0.8, 1.5, 2.6};
            for (int k = 0; k < 4; k++) {
                a.fxStartedAgo(Fx2.beam(new Vec3(ROW[k] * 0.8, 226, 16), at(ROW[k] * 0.8, 16), widths[k], 400).inner(widths[k] * 0.4)
                        .seed(930 + k), 30);
            }
        });
        BiConsumer<ServerPlayer, CelestialBoss> shells = (p, a) -> {
            a.fxStartedAgo(Fx2.dome(at(-7, 15), 5, 400).height(3).material(Material.LIGHT).color(0xFFF6DC).with(Fx2.RIM).seed(940), 60);
            a.fxStartedAgo(Fx2.dome(at(7, 15), 5, 400).height(3).material(Material.LIGHT).color(0xFFF6DC).seed(941), 60);
            a.fxStartedAgo(Fx2.dome(new Vec3(-3, 203, 9), 1.8, 400).height(1.8).with(Fx2.SPHERE).material(Material.LIGHT).color(0xFFF0C4)
                    .with(Fx2.RIM).seed(942), 60);
            a.fxStartedAgo(Fx2.dome(new Vec3(3, 203, 9), 1.8, 400).height(1.8).with(Fx2.SPHERE).material(Material.LIGHT).color(0xFFF0C4)
                    .seed(943), 60);
        };
        String shellCam = eyes(0, 204, -1, 0, 202.5, 12);
        shot("fx_gallery_rim_night", shellCam, 0, (p, a) -> {
            night(p);
            shells.accept(p, a);
        });
        shot("fx_gallery_rim_day", shellCam, 0, shells);
    }

    /**
     * Debris: rock, ice shards, lava bombs, armour plates and star fragments thrown up and landing (left to right), in
     * flight, bouncing and lying; by night the lava bombs and stars glow and trail; feathers swinging down.
     */
    private static void debris() {
        String cam = eyes(0, 202.6, 5, 0, 201.2, 13);
        Fx2.Piece[] pieces = {Fx2.Piece.ROCK, Fx2.Piece.ICE_SHARD, Fx2.Piece.LAVA_BOMB, Fx2.Piece.ARMOR, Fx2.Piece.STAR};
        for (int k : new int[]{8, 16, 34}) {
            shot("fx_gallery_debris_t" + k, cam, 0, (p, a) -> {
                for (int i = 0; i < pieces.length; i++) {
                    double x = 8 - 4 * i;
                    a.fxStartedAgo(Fx2.debris(new Vec3(x, 200.6, 13), new Vec3(x, 200, 13), 1.7, pieces[i], 80).height(2.2)
                            .color(i == 3 ? 0xB8C4D6 : 0).seed(930 + i), k);
                }
            });
        }
        shot("fx_gallery_debris_night_t10", eyes(0, 203, 2, 0, 203.5, 14), 0, (p, a) -> {
            night(p);
            a.fxStartedAgo(Fx2.debris(new Vec3(-4, 201, 14), new Vec3(-4, 200, 14), 4, Fx2.Piece.LAVA_BOMB, 80).height(5).seed(940), 10);
            a.fxStartedAgo(Fx2.debris(new Vec3(5, 210, 14), new Vec3(5, 200, 14), 3, Fx2.Piece.STAR, 80).height(0.5).seed(941), 10);
        });
        shot("fx_gallery_debris_feathers", eyes(0, 202.5, 6, 0, 203.2, 12), 0, (p, a) -> a.fxStartedAgo(
                Fx2.debris(new Vec3(0, 205, 12), new Vec3(0, 200, 12), 4, Fx2.Piece.FEATHER, 400).count(40).height(2).seed(942), 30));
        shot("fx_gallery_debris_end_stone", cam, 0, (p, a) -> a.fxStartedAgo(
                Fx2.debris(new Vec3(0, 202, 14), new Vec3(0, 200, 14), 6, Fx2.Piece.END_STONE, 80).count(30).height(4).seed(943), 18));
    }

    /**
     * The sky flash: a bolt with the flash striking near, by night; the same bolt without it; and with the player's
     * {@code fx.flashes} off.
     */
    private static void flashes() {
        String cam = eyes(0, 201.62, 0, 0, 205, 14);
        Spec bolt = Fx2.bolt(new Vec3(4, 232, 22), at(2, 18), 8).seed(1000);
        shot("fx_gallery_flash", cam, 0, (p, a) -> {
            night(p);
            a.fxStartedAgo(bolt.with(Fx2.FLASH), 0);
        });
        shot("fx_gallery_flash_none", cam, 0, (p, a) -> {
            night(p);
            a.fxStartedAgo(bolt, 0);
        });
        Showcase.STEPS.add(new Showcase.Step(2, p -> Showcase.client(() -> FxClientConfig.FLASHES.set(false)), null, 0, 0,
                CameraType.FIRST_PERSON));
        shot("fx_gallery_flash_off", cam, 0, (p, a) -> {
            night(p);
            a.fxStartedAgo(bolt.with(Fx2.FLASH), 0);
        });
        Showcase.STEPS.add(new Showcase.Step(2, p -> Showcase.client(() -> FxClientConfig.FLASHES.set(true)), null, 0, 0,
                CameraType.FIRST_PERSON));
    }

    /**
     * Stage c's additions: the cloud material as a closing eye wall (day, night, from inside), a cloud dome; a churning
     * jet ({@link Fx2#TURBULENT}) beside a smooth one in lava; bolts and arcs by day (the dark rim round their cores).
     */
    private static void cloudsAndChurn() {
        Spec wall = Fx2.funnel(at(0, 16), 8.5, 7, 80).inner(7.5).material(Material.CLOUD).with(Fx2.COUNTER_CLOCKWISE).closing(0.5).seed(951);
        shot("fx_gallery_cloud_wall", eyes(0, 204, -4, 0, 202, 16), 0, (p, a) -> a.fxStartedAgo(wall, 20));
        shot("fx_gallery_cloud_wall_night", eyes(0, 204, -4, 0, 202, 16), 0, (p, a) -> {
            night(p);
            a.fxStartedAgo(wall, 20);
        });
        shot("fx_gallery_cloud_wall_inside", eyes(1, 201.62, 15, 3, 203, 22), 0, (p, a) -> a.fxStartedAgo(wall, 20));
        shot("fx_gallery_cloud_dome", "0 205 -6 0 14", 0, (p, a) -> a.fxStartedAgo(Fx2.dome(at(0, 12), 3.5, 200).material(Material.CLOUD).seed(952), 40));
        shot("fx_gallery_tube_turbulent", "0 205 -2 0 10", 0, (p, a) -> {
            a.fxStartedAgo(Fx2.tube(at(-3, 12), new Vec3(-3, 205.5, 12.01), 0.85, 200).inner(0.47).material(Material.LAVA).seed(953), 30);
            a.fxStartedAgo(Fx2.tube(at(3, 12), new Vec3(3, 205.5, 12.01), 0.85, 200).inner(0.47).material(Material.LAVA).with(Fx2.TURBULENT).seed(953), 30);
        });
        shot("fx_gallery_bolts_day", "0 204 -6 0 -12", 0, (p, a) -> {
            int[] colors = {0x9FC4FF, 0xFFD36B, 0xB06BFF};
            for (int i = 0; i < 3; i++) {
                double x = -10 + 10 * i;
                a.fxStartedAgo(Fx2.bolt(new Vec3(x + 3, 226, 16), at(x, 14), 8).color(colors[i]).seed(1000 + i), 0);
            }
            a.fxStartedAgo(Fx2.arc(new Vec3(-6, 201.5, 10), new Vec3(6, 202.2, 12), 40).width(0.75).inner(0.13).color(0x9FC4FF).seed(954), 3);
        });
    }

    /**
     * The Empire lane's primitives: a whirlpool lying low ({@link Fx2#SHALLOW}, right) beside the same one as deep as its
     * size makes it (left), void on dry ground, seen from a player's eyes; and re-aiming a running effect
     * ({@code Fx2.Handle.aim}): the Sentinel's violet low beam swept round its pivot 10 degrees a tick and a violet arc whose
     * far end follows a moving point, both re-aimed every tick, 4 and 14 ticks in.
     */
    private static void empireLooks() {
        shot("fx_gallery_whirlpool_shallow", eyes(0, 201.62, -2, 0, 200.5, 12), 0, (p, a) -> {
            a.fxStartedAgo(Fx2.whirlpool(at(-7, 12), 6.5, 400).material(Material.VOID).seed(1201), 40);
            a.fxStartedAgo(Fx2.whirlpool(at(7, 12), 6.5, 400).material(Material.VOID).with(Fx2.SHALLOW).seed(1201), 40);
        });
        int violet = com.celestialascent.empire.SentinelConstruct.VIOLET;
        for (int k : new int[]{4, 14}) {
            shot("fx_gallery_reaim_t" + k, eyes(0, 204, -4, 0, 202, 12), k, (p, a) -> {
                Vec3 pivot = new Vec3(0, 201.2, 12), tail = new Vec3(-8, 203, 10);
                Fx2.Handle beam = a.fxStartedAgo(com.celestialascent.empire.SentinelConstruct.beamSpec(pivot, pivot.add(10, 0, 0), 0.3, 0.1, 400)
                        .with(Fx2.PULSE).seed(1202), 6);
                Fx2.Handle arc = a.fxStartedAgo(Fx2.arc(tail, new Vec3(-4, 201.5, 14), 400).color(violet).seed(1203), 3);
                for (int t = 1; t <= k; t++) {
                    int tick = t;
                    Scheduler.later(p.serverLevel(), tick, () -> {
                        double ang = Math.toRadians(10 * tick);
                        beam.aim(pivot, pivot.add(10 * Math.cos(ang), 0, 10 * Math.sin(ang)));
                        arc.aim(tail, new Vec3(-4 + 0.4 * tick, 201.5, 14 - 0.3 * tick));
                    });
                }
            });
        }
    }

    /** The End anchor's tag ({@link #daylight}): a boss there draws the End's shot. */
    private static final String END_ANCHOR = "fx_anchor_end";
    /** Where the End's daylight shot is taken: high over the outer void, away from the dragon's island. */
    private static final int END_X = 3000, END_Y = 120, END_Z = 3000;

    /**
     * The one daylight (FxPainters.daylight) on every lane's bolts, arcs and beams, the same mix each time: a Storm bolt,
     * the Sentinel's violet arcs and its violet laser, the Seraph's gold pillar of light and a streak of light (a light
     * tube). By day under the open sky (the day look: the bolts' dark rims tinted from their own colours, the beams' and
     * the streak's colour bands), at night, by day under a wide roof (the camera sees no sky: the night look), by day inside
     * the Storm's slate rain (its gloom: next to the night look) and outside it (the day look), and in the End (its clock
     * reads noon under a black sky: never the day look).
     */
    /**
     * The polish pass's primitives: a lava wave head on (its molten curtain and embers thrown forward), a cloud wall from
     * high above (its soft cap) and beside it, a camera inside a dome of void and inside a breath's jet (the near fade), a
     * standing ring pool on its ring grid ({@link Fx2#RING}), domes of void drawn as rims ({@link Fx2#RIM}) by night and
     * day and from a player's eyes, a blast (a {@code SPREAD} shell of light drawn as a rim and its ring at its foot), and
     * rain by day from outside.
     */
    private static void polishLooks() {
        for (int k : new int[]{6, 10, 13}) {
            shot("fx_gallery_polish_lava_lip_t" + k, "0 201.62 5 0 -3", 0,
                    (p, a) -> a.fxStartedAgo(Fx2.wave(at(0, 22), at(0, 8), 2.5, 1.8, 16).material(Material.LAVA).seed(1301), k));
        }
        shot("fx_gallery_polish_lava_lip_side", eyes(-7, 201.8, 13, 0, 201, 13), 0,
                (p, a) -> a.fxStartedAgo(Fx2.wave(at(0, 22), at(0, 8), 2.5, 1.8, 16).material(Material.LAVA).seed(1301), 10));
        Spec wall = Fx2.funnel(at(0, 16), 8.5, 7, 80).inner(7.5).material(Material.CLOUD).with(Fx2.COUNTER_CLOCKWISE).closing(0.5).seed(951);
        shot("fx_gallery_polish_cloud_top", eyes(0, 228, 0, 0, 202, 16), 0, (p, a) -> a.fxStartedAgo(wall, 20));
        shot("fx_gallery_polish_cloud_side", eyes(-14, 203, 2, 0, 204, 16), 0, (p, a) -> a.fxStartedAgo(wall, 20));
        shot("fx_gallery_polish_near_dome", eyes(0, 201.62, 12, 0, 202, 20), 0, // inside a shell of void
                (p, a) -> a.fxStartedAgo(Fx2.dome(at(0, 12.5), 5, 200).height(3.2).material(Material.VOID).with(Fx2.NO_BAND).seed(1302), 6));
        shot("fx_gallery_polish_near_jet", eyes(0, 201.62, 6, 0, 201.6, 14), 0, (p, a) -> { // standing in a breath's tongues
            for (int i = 0; i < 5; i++) {
                double side = -2 + i;
                a.fxStartedAgo(Fx2.tube(new Vec3(0, 203.5, 16), new Vec3(side, 201 + 0.3 * i, 4), 0.1, 200).inner(0.4).height(0.3)
                        .material(Material.LIGHT).color(0xC24810).with(Fx2.TURBULENT).seed(1303 + i), 30);
            }
        });
        shot("fx_gallery_polish_ring", eyes(0, 222, -8, 0, 200, 14), 0, (p, a) -> {
            a.fxStartedAgo(Fx2.pool(at(-8, 14), 7, 400).inner(5.6).material(Material.VOID).with(Fx2.RING).seed(1304), 40);
            a.fxStartedAgo(Fx2.pool(at(8, 14), 7, 400).inner(5.8).height(0.15).material(Material.LIGHT).color(0xA64DFF).with(Fx2.RING).seed(1305), 40);
        });
        Spec rim = Fx2.dome(at(-6, 14), 3, 200).height(2.5).material(Material.VOID).with(Fx2.RIM).seed(1306);
        Spec plain = Fx2.dome(at(6, 14), 3, 200).height(2.5).material(Material.VOID).with(Fx2.NO_BAND).seed(1306);
        shot("fx_gallery_polish_rim_void_night", eyes(0, 205, 2, 0, 201.5, 14), 0, (p, a) -> {
            night(p);
            a.fxStartedAgo(rim, 6);
            a.fxStartedAgo(plain, 6);
        });
        shot("fx_gallery_polish_rim_void_day", eyes(0, 205, 2, 0, 201.5, 14), 0, (p, a) -> {
            a.fxStartedAgo(rim, 6);
            a.fxStartedAgo(plain, 6);
        });
        shot("fx_gallery_polish_rim_void_eye", eyes(0, 201.62, 4, 0, 201.5, 14), 0, (p, a) -> {
            a.fxStartedAgo(rim, 6);
            a.fxStartedAgo(plain, 6);
        });
        int violet = com.celestialascent.empire.SentinelConstruct.VIOLET;
        for (int k : new int[]{3, 7}) {
            shot("fx_gallery_polish_blast_t" + k, eyes(0, 201.62, 2, 0, 201, 14), k, (p, a) -> {
                a.fx(Fx2.dome(at(0, 14), 4.5, 11).height(2.6).material(Material.LIGHT).color(violet).with(Fx2.RIM)
                        .with(Fx2.NO_BAND).seed(1307));
                a.fx(Fx2.pool(new Vec3(0, 200.03, 14), 4.8, 6).inner(3.7).height(0.12).material(Material.LIGHT).color(violet)
                        .with(Fx2.SPREAD).seed(1308));
            });
        }
        shot("fx_gallery_polish_rain_day", "0 206 -40 0 -4", 0,
                (p, a) -> a.fxStartedAgo(Fx2.rain(at(0, 10), 20, 16, 400).density(0.5).seed(1309), 60));
    }

    private static void daylight() {
        String cam = "0 204 -6 0 -8";
        BiConsumer<ServerPlayer, CelestialBoss> mix = (p, a) -> daylightMix(a, Vec3.ZERO);
        shot("fx_gallery_daylight_day", cam, 0, mix);
        shot("fx_gallery_daylight_night", cam, 0, (p, a) -> {
            night(p);
            mix.accept(p, a);
        });
        shot("fx_gallery_daylight_roof", cam, 0, (p, a) -> {
            Showcase.cmd(p, "fill -24 207 -24 24 207 8 minecraft:smooth_stone"); // the camera 15 blocks in from any open edge
            mix.accept(p, a);
        });
        Spec storm = Fx2.rain(at(0, 10), 24, 18, 400).density(1.4).material(Material.CLOUD).seed(1110);
        shot("fx_gallery_daylight_storm_inside", cam, 0, (p, a) -> {
            Showcase.cmd(p, "fill -24 207 -24 24 207 8 minecraft:air");
            a.fxStartedAgo(storm, 60);
            mix.accept(p, a);
        });
        shot("fx_gallery_daylight_storm_outside", "0 206 -40 0 -4", 0, (p, a) -> {
            a.fxStartedAgo(storm, 60);
            mix.accept(p, a);
        });
        // in the End: the player as a spectator over the outer void, a boss of its own there to draw the same mix
        Showcase.STEPS.add(new Showcase.Step(SETTLE + 70 + 22, p -> {
            Showcase.cmd(p, "tick unfreeze");
            Showcase.cmd(p, "gamemode spectator");
            Showcase.cmd(p, "execute in minecraft:the_end run tp @s " + END_X + " " + END_Y + " " + (END_Z - 6) + " 0 -8");
            Scheduler.later(p.serverLevel(), 40, () -> Showcase.cmd(p, "execute in minecraft:the_end run summon celestialascent:frost_titan "
                    + END_X + " " + (END_Y - 12) + " " + (END_Z + 8) + " {NoAI:1b,Silent:1b,Invulnerable:1b,NoGravity:1b,IntroDone:1b,"
                    + "PersistenceRequired:1b,Tags:[\"" + END_ANCHOR + "\"]}"));
            Scheduler.later(p.serverLevel(), 60 + SETTLE, () -> {
                List<CelestialBoss> found = p.serverLevel().getEntitiesOfClass(CelestialBoss.class,
                        new AABB(END_X - 40, END_Y - 60, END_Z - 40, END_X + 40, END_Y + 60, END_Z + 40), b -> b.getTags().contains(END_ANCHOR));
                if (!found.isEmpty()) daylightMix(found.getFirst(), new Vec3(END_X, END_Y - 204, END_Z));
                Showcase.cmd(p, "tick freeze");
            });
        }, "fx_gallery_daylight_end", 0, 0, CameraType.FIRST_PERSON));
        Showcase.step(20, null, 0, 0, CameraType.FIRST_PERSON, p -> {
            Showcase.cmd(p, "tick unfreeze");
            Showcase.cmd(p, "execute in minecraft:the_end run kill @e[tag=" + END_ANCHOR + "]");
            Showcase.cmd(p, "execute in minecraft:overworld run tp @s " + STRIP_CAM);
            Showcase.cmd(p, "gamemode creative");
        });
    }

    /** {@link #daylight}'s mix, its positions moved by {@code off} (the End's spot; zero over the gallery's floor). */
    private static void daylightMix(CelestialBoss a, Vec3 off) {
        a.fxStartedAgo(Fx2.bolt(new Vec3(-9, 226, 18).add(off), at(-12, 16).add(off), 8).color(0x9FC4FF).seed(1101), 0);
        int violet = com.celestialascent.empire.SentinelConstruct.VIOLET;
        Vec3[] pts = {new Vec3(-4, 201.5, 11), new Vec3(-1, 202.4, 13), new Vec3(2, 201.6, 11), new Vec3(5, 202.3, 13)};
        for (int i = 0; i + 1 < pts.length; i++) a.fxStartedAgo(Fx2.arc(pts[i].add(off), pts[i + 1].add(off), 40).color(violet).seed(1102 + i), 3);
        a.fxStartedAgo(com.celestialascent.empire.SentinelConstruct.beamSpec(new Vec3(-6, 203.5, 22).add(off), new Vec3(6, 200.6, 8).add(off),
                0.3, 0.1, 400).with(Fx2.PULSE).seed(1105), 30);
        a.fxStartedAgo(Fx2.beam(new Vec3(10, 226, 18).add(off), at(10, 18).add(off), 1.0, 400).inner(0.5)
                .color(com.celestialascent.stars.AstralSeraph.GOLD).seed(1106), 30);
        a.fxStartedAgo(Fx2.tube(new Vec3(-12, 201.5, 8).add(off), new Vec3(-4, 206, 20).add(off), 0.35, 400).height(2)
                .material(Material.LIGHT).color(com.celestialascent.stars.AstralSeraph.GOLD).seed(1107), 30);
    }

    // ------------------------------------------------------------------ cost

    private static boolean measuring, collecting;
    private static int warmupLeft;
    private static long frames, frameNanos, frameMaxNanos, lastFrame;
    /** Whole frames' times (nanoseconds) of the current measurement after its warm-up, the first {@code length}. */
    private static final long[] FRAME_SAMPLES = new long[1 << 15];
    private static int fpsBefore = -1;
    private static boolean vsyncBefore;
    private static FxQuality qualityBefore;
    /** The fx_perf gate at HIGH, the 99th percentiles after warm-up: the fx renderer's CPU time a frame may not pass this (ms). */
    static final double GATE_MS = 2.0;
    /** ... the GPU's time on the fx stages (a timer query around them, through the backend) may not pass this (ms). */
    static final double GATE_GPU_MS = 2.0;
    /** ... and the whole frame may not take more than this longer than the same view without effects (ms). */
    static final double GATE_FRAME_MS = 4.0;
    /** Client ticks left out at the start of each measurement (the quality settles, buffers grow, queries fill). */
    static final int WARMUP_TICKS = 20;
    /** The renderer's frame and GPU sample counts when the current measurement began collecting, and what it measures. */
    private static long measuredFrom, gpuFrom;
    private static String measuredWhat;
    private static double highP99 = -1, highGpuP99 = -1, highFrameP99 = -1, baseFrameP99 = -1, tideP99 = -1;
    private static long tideLowered = -1, tideFrames;
    private static boolean gpuSeen;
    private static final java.util.List<String> PERF_LINES = new java.util.ArrayList<>();
    private static final String PERF_CAM = eyes(-4, 203, 2, 2, 201.5, 16);

    /**
     * The fx_perf gate (spec 1.3): the heaviest realistic stage-3 mix from the bosses' effect lists at once (the Storm
     * Titan's eye wall, rain and bolts, the Frost Titan's blizzard and ice debris, the Tide Titan's whirlpool and waves, one
     * of them rising and breaking every 60 ticks, the Magma Titan's lava pools, embers and lava bombs, the Sentinel's
     * lasers and zaps, a light pillar), the camera inside the blizzard and the rain (their fog on), measured through the
     * client's own {@code fx.quality} at HIGH (the gate), then LOW, MEDIUM and ULTRA; the same view without effects; and
     * the Tide Titan's real stage 3 alone at HIGH (its own specs, in its own order: the sea storm of radius 32 round the
     * camera, the risen tide's surface, then its pre-rolled tsunami curling at the camera with its lip curtain, one at a
     * time, 90 ticks apart: every effect must stay at high). Each logs the fx renderer's CPU time a frame (mean, median, p99, peak), the GPU's time on its
     * stages and the whole frame's (median, p99), after {@link #WARMUP_TICKS} ticks of warm-up. The gate fails (a crash
     * report ends the run, after the shots) when at HIGH the CPU p99 passes {@link #GATE_MS}, the GPU p99
     * {@link #GATE_GPU_MS}, the whole frame's p99 the empty view's by {@link #GATE_FRAME_MS}, when the Tide mix lowers
     * anything, or when a measurement is missing.
     */
    private static void perf() {
        Showcase.STEPS.add(new Showcase.Step(60, p -> {
            Showcase.cmd(p, "tick unfreeze");
            Showcase.cmd(p, "time set 6000");
            Showcase.cmd(p, "tp @s " + PERF_CAM);
            CelestialBoss a = anchor(p);
            if (a == null) return;
            a.clearFx();
            perfScene(a);
            perfPulses(p, 60);
        }, "fx_gallery_perf", 0, 0, CameraType.FIRST_PERSON));
        FxQuality[] order = {FxQuality.HIGH, FxQuality.LOW, FxQuality.MEDIUM, FxQuality.ULTRA};
        for (FxQuality q : order) {
            Showcase.STEPS.add(new Showcase.Step(200 + WARMUP_TICKS, p -> {
                Showcase.client(() -> {
                    finish();
                    setQuality(q);
                    startMeasuring(q.name());
                });
                perfPulses(p, 200 + WARMUP_TICKS);
            }, "fx_gallery_perf_" + q.name().toLowerCase(Locale.ROOT), 0, 0, CameraType.FIRST_PERSON));
        }
        Showcase.STEPS.add(new Showcase.Step(20, p -> { // the effects fade out before the empty view is measured
            Showcase.client(() -> {
                finish();
                setQuality(FxQuality.HIGH);
            });
            CelestialBoss a = anchor(p);
            if (a != null) a.clearFx();
        }, null, 0, 0, CameraType.FIRST_PERSON));
        Showcase.STEPS.add(new Showcase.Step(100 + WARMUP_TICKS, p -> Showcase.client(() -> startMeasuring("no effects")),
                "fx_gallery_perf_base", 0, 0, CameraType.FIRST_PERSON));
        Showcase.STEPS.add(new Showcase.Step(200 + WARMUP_TICKS, p -> {
            Showcase.client(() -> {
                finish();
                startMeasuring("TIDE stage 3 at HIGH");
            });
            CelestialBoss a = anchor(p);
            if (a == null) return;
            // the Tide Titan's real stage 3 (stage c), its own specs and its own order: the sea storm round it (radius 32:
            // the camera in its rain), the risen tide's surface over its water for its TIDE_SURFACE_TICKS, then its
            // pre-rolled tsunami (a big move settles the surface first), coming at the camera so its lip curls over it and
            // its curtain hangs in front of the hollow (WaveLipPainter), and another once the first has drained: one at a time,
            // as the titan casts them
            Vec3 titan = at(-4, 30), toward = new Vec3(0, 0, -1);
            a.fx(com.celestialascent.titans.TideTitan.seaStormSpec(titan).ticks(2000).seed(822));
            // the surface still stands when the tsunami begins, and is stopped then, as the titan's settleTide does (a
            // stopped effect fades out on the clients and no longer counts in their budget)
            Fx2.Handle surface = a.fx(com.celestialascent.titans.TideTitan.tideSurfaceSpec(titan.add(0, 0.9, 0),
                    com.celestialascent.titans.TideTitan.TIDE_RADIUS + 0.4, com.celestialascent.titans.TideTitan.TIDE_SURFACE_TICKS + 20).seed(821));
            for (int k = com.celestialascent.titans.TideTitan.TIDE_SURFACE_TICKS; k < 200 + WARMUP_TICKS; k += 90) {
                int tick = k;
                Scheduler.later(p.serverLevel(), tick, () -> {
                    surface.stop();
                    CelestialBoss b = anchor(p);
                    // started as the titan starts it: TSUNAMI_PREROLL less its windup (16) and a tick into its path
                    if (b != null) b.fxStartedAgo(com.celestialascent.titans.TideTitan.tsunamiSpec(titan, toward, 2).seed(823 + tick),
                            com.celestialascent.titans.TideTitan.TSUNAMI_PREROLL - 17);
                });
            }
        }, "fx_gallery_perf_tide", 0, 0, CameraType.FIRST_PERSON));
        Showcase.STEPS.add(new Showcase.Step(5, p -> {
            CelestialBoss a = anchor(p);
            if (a != null) a.clearFx();
            Showcase.client(FxShowcase::verdict);
        }, "fx_gallery_perf_end", 0, 0, CameraType.FIRST_PERSON));
    }

    /** Ends the measurements, logs them and the gate's verdict; a failed gate ends the run with a crash report. */
    private static void verdict() {
        if (!measuring && measuredWhat == null && PERF_LINES.isEmpty()) return;
        finish();
        measuring = collecting = false;
        FxRenderer.profileGpu = false;
        Minecraft mc = Minecraft.getInstance();
        if (fpsBefore >= 0) {
            mc.options.framerateLimit().set(fpsBefore);
            mc.options.enableVsync().set(vsyncBefore);
        }
        setQuality(qualityBefore);
        var log = com.mojang.logging.LogUtils.getLogger();
        for (String line : PERF_LINES) log.info("[FxPerf] {}", line);
        java.util.List<String> fails = new java.util.ArrayList<>();
        if (highP99 < 0) fails.add("no HIGH measurement of the fx renderer");
        if (highFrameP99 < 0 || baseFrameP99 < 0) fails.add("no whole-frame measurement at HIGH or of the empty view");
        if (gpuSeen && highGpuP99 < 0) fails.add("no GPU measurement at HIGH");
        if (tideLowered < 0) fails.add("no Tide stage-3 measurement");
        if (highP99 > GATE_MS) fails.add(String.format(Locale.ROOT, "fx renderer CPU p99 %.3f ms at HIGH, over %.1f ms", highP99, GATE_MS));
        if (highGpuP99 > GATE_GPU_MS) fails.add(String.format(Locale.ROOT, "fx stages' GPU p99 %.3f ms at HIGH, over %.1f ms", highGpuP99, GATE_GPU_MS));
        if (highFrameP99 >= 0 && baseFrameP99 >= 0 && highFrameP99 - baseFrameP99 > GATE_FRAME_MS) {
            fails.add(String.format(Locale.ROOT, "whole frame p99 %.2f ms at HIGH, %.2f over the empty view's (%.2f), over %.1f ms", highFrameP99,
                    highFrameP99 - baseFrameP99, baseFrameP99, GATE_FRAME_MS));
        }
        if (tideLowered > 0) fails.add("the Tide stage-3 mix was lowered " + tideLowered + " times in " + tideFrames + " frames");
        if (!gpuSeen) log.warn("[FxPerf] no GPU timer queries on this machine: gated on the whole frame against the empty view only");
        if (fails.isEmpty()) {
            log.info("[FxPerf] PASS at HIGH: fx renderer CPU p99 {} ms (gate {}), GPU p99 {} ms (gate {}), whole frame p99 {} ms over the empty "
                            + "view's {} (gate +{}); the Tide stage-3 mix stayed at high (CPU p99 {} ms)",
                    fmt(highP99), GATE_MS, fmt(highGpuP99), GATE_GPU_MS, fmt(highFrameP99), fmt(baseFrameP99), GATE_FRAME_MS, fmt(tideP99));
        } else {
            String what = String.join("; ", fails);
            log.error("[FxPerf] FAIL: {}", what);
            mc.delayCrash(net.minecraft.CrashReport.forThrowable(new IllegalStateException("fx_perf gate: " + what), "Fx perf gate"));
        }
        PERF_LINES.clear();
        measuredWhat = null;
    }

    private static String fmt(double ms) {
        return String.format(Locale.ROOT, "%.3f", ms);
    }

    /** The stage-3 full load's lasting effects (2000 ticks: they outlive the measurements). */
    private static void perfScene(CelestialBoss a) {
        int life = 2000;
        a.fx(Fx2.funnel(at(2, 16), 15, 15, life).inner(12.5).seed(801)); // the Storm Titan's eye wall
        a.fx(Fx2.rain(at(0, 12), 24, 16, life).wind(5, 0, 2).seed(802));
        a.fx(Fx2.blizzard(at(-6, 10), 18, 15, life).wind(11, -1, 4).seed(803));
        a.fx(Fx2.whirlpool(at(10, 16), 7, life).spout(4).seed(804));
        a.fx(Fx2.wave(at(-12, 28), at(-12, 2), 5, 4, life - 20).seed(805));
        a.fx(Fx2.wave(at(14, 28), at(14, 2), 4, 3.5, life - 20).seed(806));
        for (int i = 0; i < 3; i++) a.fx(Fx2.pool(at(-16 + 14 * i, i == 1 ? 26 : 22), 4.5, life).material(Material.LAVA).seed(807 + i));
        a.fx(Fx2.embers(at(-2, 22), 12, 9, life).seed(810));
        a.fx(Fx2.beam(new Vec3(-14, 214, 18), at(-14, 18), 1.4, life).seed(811)); // a light pillar
        for (int i = 0; i < 3; i++) {
            a.fx(Fx2.beam(new Vec3(-8 + 8 * i, 203, 28), new Vec3(-4 + 6 * i, 201, 6), 0.42, life).color(0xFF3A3A).with(Fx2.PULSE).seed(812 + i));
        }
        a.fx(Fx2.beam(new Vec3(16, 210, 26), at(8, 12), 1.0, life).material(Material.VOID).seed(815));
        for (int i = 0; i < 4; i++) a.fx(Fx2.arc(new Vec3(-10 + 6 * i, 202, 12), new Vec3(-6 + 6 * i, 203, 15), life).color(0xB06BFF).seed(816 + i));
    }

    /**
     * During a measurement: two bolts every 10 ticks (the Storm Titan's strikes), debris bursts every 30 (ice, rock, lava
     * bombs), and a wave every 60 that rises, breaks and drains in its 60 ticks (its white water and spray).
     */
    private static void perfPulses(ServerPlayer p, int ticks) {
        for (int k = 0; k < ticks; k += 10) {
            int tick = k;
            Scheduler.later(p.serverLevel(), tick, () -> {
                CelestialBoss a = anchor(p);
                if (a == null) return;
                for (int j = 0; j < 2; j++) {
                    double x = -14 + ((tick / 10 * 7 + j * 13) % 28);
                    a.fx(Fx2.bolt(new Vec3(x + 3, 228, 20), at(x, 18), 8).with(Fx2.FLASH));
                }
                if (tick % 30 == 0) {
                    a.fx(Fx2.debris(new Vec3(-6, 214, 12), at(-6, 12), 6, Fx2.Piece.ICE_SHARD, 60).height(0.5));
                    a.fx(Fx2.debris(at(6, 16), at(6, 16), 5, Fx2.Piece.ROCK, 60).height(4));
                    a.fx(Fx2.debris(at(-2, 22), at(-2, 22), 6, Fx2.Piece.LAVA_BOMB, 60).height(5));
                }
                if (tick % 60 == 0) a.fx(Fx2.wave(at(-1, 30), at(-1, 14), 7, 4.5, 40).seed(850 + tick));
            });
        }
    }

    /** Ends the current measurement: its line for the report (CPU, GPU, whole frame; vertices and effects). */
    private static void finish() {
        if (!measuring || measuredWhat == null) return;
        String what = measuredWhat;
        measuredWhat = null;
        if (!collecting) {
            PERF_LINES.add(what + ": no frames after the warm-up");
            return;
        }
        long[] all = FxRenderer.profileSamples;
        long to = FxRenderer.profileFrames;
        int n = (int) Math.max(0, Math.min(all.length, to - measuredFrom));
        int nf = (int) Math.min(FRAME_SAMPLES.length, frames);
        double frameP50 = -1, frameP99 = -1;
        if (nf > 0) {
            long[] fs = java.util.Arrays.copyOf(FRAME_SAMPLES, nf);
            java.util.Arrays.sort(fs);
            frameP50 = fs[nf / 2] / 1e6;
            frameP99 = fs[Math.min(nf - 1, (int) Math.ceil(0.99 * nf) - 1)] / 1e6;
        }
        double frameMs = frames == 0 ? 0 : frameNanos / 1e6 / frames;
        String frame = String.format(Locale.ROOT, "whole frame mean %.2f ms (%.0f fps), median %.2f, p99 %.2f, peak %.2f over %d frames",
                frameMs, frameMs > 0 ? 1000 / frameMs : 0, frameP50, frameP99, frameMaxNanos / 1e6, frames);
        if ("no effects".equals(what)) baseFrameP99 = frameP99;
        if (n == 0) {
            PERF_LINES.add(what + ": fx renderer idle; " + frame);
            return;
        }
        long[] s = new long[n];
        for (int i = 0; i < n; i++) s[i] = all[(int) ((measuredFrom + i) & (all.length - 1))];
        java.util.Arrays.sort(s);
        double sum = 0;
        for (long v : s) sum += v;
        double p99 = s[Math.min(n - 1, (int) Math.ceil(0.99 * n) - 1)] / 1e6, p50 = s[n / 2] / 1e6, peak = s[n - 1] / 1e6;
        // the GPU's time on the fx stages
        long[] g = FxRenderer.profileGpuSamples;
        int ng = (int) Math.max(0, Math.min(g.length, FxRenderer.profileGpuFrames - gpuFrom));
        String gpu = "no GPU timer";
        double gpuP99 = -1;
        if (ng > 0) {
            gpuSeen = true;
            long[] gs = new long[ng];
            for (int i = 0; i < ng; i++) gs[i] = g[(int) ((gpuFrom + i) & (g.length - 1))];
            java.util.Arrays.sort(gs);
            double gsum = 0;
            for (long v : gs) gsum += v;
            gpuP99 = gs[Math.min(ng - 1, (int) Math.ceil(0.99 * ng) - 1)] / 1e6;
            gpu = String.format(Locale.ROOT, "GPU mean %.3f ms, median %.3f, p99 %.3f over %d frames", gsum / ng / 1e6, gs[ng / 2] / 1e6, gpuP99, ng);
        }
        long fxFrames = Math.max(1, n);
        PERF_LINES.add(String.format(Locale.ROOT,
                "%s: fx renderer CPU mean %.3f ms (painting %.3f, sorting, uploading and drawing %.3f), median %.3f, p99 %.3f, peak %.3f over "
                        + "%d frames (after %d warm-up ticks); %s; %s; %d vertices (%d estimated) and %d effects a frame, %.2f lowered and "
                        + "%.2f silhouettes",
                what, sum / n / 1e6, FxRenderer.profilePaintNanos / 1e6 / fxFrames, FxRenderer.profileStageNanos / 1e6 / fxFrames,
                p50, p99, peak, n, WARMUP_TICKS, gpu, frame, FxRenderer.profileVertices / fxFrames, FxRenderer.profileEstimated / fxFrames,
                FxRenderer.profileEffects / fxFrames, FxRenderer.profileLowered / (double) fxFrames, FxRenderer.profileSilhouettes / (double) fxFrames));
        if ("HIGH".equals(what)) {
            highP99 = p99;
            highGpuP99 = gpuP99;
            highFrameP99 = frameP99;
        }
        if (what.startsWith("TIDE")) {
            tideP99 = p99;
            tideLowered = FxRenderer.profileLowered + FxRenderer.profileSilhouettes;
            tideFrames = n;
        }
    }

    /** The client's own fx.quality setting (the config value a player changes), remembering the one before. */
    private static void setQuality(FxQuality q) {
        if (qualityBefore == null) qualityBefore = FxClientConfig.QUALITY.get();
        if (q != null) FxClientConfig.QUALITY.set(q);
    }

    /** Starts a measurement of {@code what}: it collects after {@link #WARMUP_TICKS} client ticks. */
    private static void startMeasuring(String what) {
        Minecraft mc = Minecraft.getInstance();
        if (fpsBefore < 0) {
            fpsBefore = mc.options.framerateLimit().get();
            vsyncBefore = mc.options.enableVsync().get();
            setQuality(null);
        }
        mc.options.framerateLimit().set(260); // unlimited
        mc.options.enableVsync().set(false);
        FxRenderer.profileGpu = true;
        measuredWhat = what;
        measuring = true;
        collecting = false;
        warmupLeft = WARMUP_TICKS;
    }

    /** The warm-up counts client ticks; then the counters start. */
    @SubscribeEvent
    public static void tick(net.neoforged.neoforge.client.event.ClientTickEvent.Post e) {
        if (!measuring || collecting || measuredWhat == null || --warmupLeft > 0) return;
        collecting = true;
        frames = frameNanos = frameMaxNanos = lastFrame = 0;
        FxRenderer.profileNanos = FxRenderer.profileVertices = FxRenderer.profileEffects = 0;
        FxRenderer.profileLowered = FxRenderer.profileSilhouettes = FxRenderer.profileMaxNanos = FxRenderer.profileEstimated = 0;
        FxRenderer.profilePaintNanos = FxRenderer.profileStageNanos = 0;
        measuredFrom = FxRenderer.profileFrames; // the samples go on counting (a ring of the last frames)
        gpuFrom = FxRenderer.profileGpuFrames;
    }

    @SubscribeEvent
    public static void frame(net.neoforged.neoforge.client.event.RenderFrameEvent.Post e) {
        if (!collecting) return;
        long now = System.nanoTime();
        if (lastFrame != 0) {
            long d = now - lastFrame;
            if (frames < FRAME_SAMPLES.length) FRAME_SAMPLES[(int) frames] = d;
            frameNanos += d;
            frameMaxNanos = Math.max(frameMaxNanos, d);
            frames++;
        }
        lastFrame = now;
    }
}

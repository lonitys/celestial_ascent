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

    // ------------------------------------------------------------------ cost

    private static boolean measuring;
    private static long frames, frameNanos, frameMaxNanos, lastFrame;
    private static int fpsBefore = -1;
    private static boolean vsyncBefore;
    private static FxQuality qualityBefore;

    /**
     * Frame time with a busy stage-3 screen of effects at the client's high setting, the same effects at the client's low
     * setting ({@code fx.quality}, as a player sets it: the renderer decides the rest on its own), then the same view
     * without them; each with its average and its longest frame.
     */
    private static void perf() {
        Showcase.STEPS.add(new Showcase.Step(40, p -> {
            Showcase.cmd(p, "tick unfreeze");
            Showcase.cmd(p, "tp @s 0 207 -8 0 24");
            CelestialBoss a = anchor(p);
            if (a == null) return;
            a.clearFx();
            perfEffects(a, 0);
        }, "fx_gallery_perf", 0, 0, CameraType.FIRST_PERSON));
        Showcase.STEPS.add(new Showcase.Step(100, p -> Showcase.client(FxShowcase::startMeasuring), "fx_gallery_perf_effects", 0, 0,
                CameraType.FIRST_PERSON));
        Showcase.STEPS.add(new Showcase.Step(100, p -> {
            Showcase.client(() -> {
                report("27 effects (4 waves, 3 funnels, 4 pools, 3 domes, 2 walls, 2 jets, 6 arcs), fx.quality HIGH");
                setQuality(FxQuality.LOW);
                startMeasuring();
            });
            CelestialBoss a = anchor(p);
            if (a == null) return;
            a.clearFx();
            perfEffects(a, 0);
        }, "fx_gallery_perf_low", 0, 0, CameraType.FIRST_PERSON));
        Showcase.STEPS.add(new Showcase.Step(100, p -> {
            Showcase.client(() -> {
                report("the same 27 effects, fx.quality LOW");
                setQuality(qualityBefore);
                startMeasuring();
            });
            CelestialBoss a = anchor(p);
            if (a != null) a.clearFx();
        }, "fx_gallery_perf_base", 0, 0, CameraType.FIRST_PERSON));
        Showcase.STEPS.add(new Showcase.Step(5, p -> Showcase.client(() -> {
            if (!measuring) return;
            report("the same view without effects");
            measuring = false;
            Minecraft mc = Minecraft.getInstance();
            mc.options.framerateLimit().set(fpsBefore);
            mc.options.enableVsync().set(vsyncBefore);
        }), "fx_gallery_perf_end", 0, 0, CameraType.FIRST_PERSON));
    }

    /** The perf screen's 27 effects, at a forced quality (0: the client's setting). */
    private static void perfEffects(CelestialBoss a, int q) {
        for (int i = 0; i < 4; i++) a.fx(Fx2.wave(at(ROW[i], 26), at(ROW[i], 2), 4, 3.6, 320).quality(q));
        for (int i = 0; i < 3; i++) a.fx(Fx2.funnel(at(-9 + 9 * i, 16), 3, 6, 400).material(i == 1 ? Material.LAVA : Material.WATER).quality(q));
        for (int i = 0; i < 4; i++) a.fx(Fx2.pool(at(ROW[i], 6), 3.5, 400).material(i % 2 == 0 ? Material.LAVA : Material.ICE).quality(q));
        for (int i = 0; i < 3; i++) a.fx(Fx2.dome(at(-9 + 9 * i, 22), 2.5, 400).material(i == 2 ? Material.LIGHT : Material.ICE).quality(q));
        a.fx(Fx2.wall(at(-16, 24), at(-8, 24), 4, 400).quality(q));
        a.fx(Fx2.wall(at(8, 24), at(16, 24), 4, 400).material(Material.LAVA).quality(q));
        a.fx(Fx2.tube(new Vec3(-4, 206, 4), at(0, 14), 0.6, 400).height(1).quality(q));
        a.fx(Fx2.tube(new Vec3(4, 206, 4), at(0, 14), 0.6, 400).height(1).material(Material.LAVA).quality(q));
        for (int i = 0; i < 6; i++) a.fx(Fx2.arc(new Vec3(-12 + 4 * i, 202, 10), new Vec3(-8 + 4 * i, 203, 12), 400).color(0xB06BFF).quality(q));
    }

    /** The client's own fx.quality setting (the config value a player changes), remembering the one before. */
    private static void setQuality(FxQuality q) {
        if (qualityBefore == null) qualityBefore = FxClientConfig.QUALITY.get();
        if (q != null) FxClientConfig.QUALITY.set(q);
    }

    private static void startMeasuring() {
        Minecraft mc = Minecraft.getInstance();
        if (fpsBefore < 0) {
            fpsBefore = mc.options.framerateLimit().get();
            vsyncBefore = mc.options.enableVsync().get();
            setQuality(null);
        }
        mc.options.framerateLimit().set(260); // unlimited
        mc.options.enableVsync().set(false);
        frames = frameNanos = frameMaxNanos = lastFrame = 0;
        FxRenderer.profileNanos = FxRenderer.profileFrames = FxRenderer.profileVertices = FxRenderer.profileEffects = 0;
        FxRenderer.profileLowered = FxRenderer.profileSilhouettes = FxRenderer.profileMaxNanos = FxRenderer.profileEstimated = 0;
        measuring = true;
    }

    private static void report(String what) {
        double frameMs = frames == 0 ? 0 : frameNanos / 1e6 / frames;
        long fxFrames = Math.max(1, frames); // per frame measured (the renderer skips frames without effects)
        com.mojang.logging.LogUtils.getLogger().info("[showcase] fx perf, {}: {} frames, {} ms per frame ({} fps), peak frame {} ms; "
                        + "fx renderer {} ms per frame, peak {} ms; {} vertices ({} estimated) and {} effects per frame, {} lowered and {} "
                        + "silhouettes per frame by the budget", what, frames,
                String.format(Locale.ROOT, "%.2f", frameMs), String.format(Locale.ROOT, "%.0f", frameMs > 0 ? 1000 / frameMs : 0),
                String.format(Locale.ROOT, "%.2f", frameMaxNanos / 1e6),
                String.format(Locale.ROOT, "%.3f", FxRenderer.profileNanos / 1e6 / fxFrames),
                String.format(Locale.ROOT, "%.3f", FxRenderer.profileMaxNanos / 1e6), FxRenderer.profileVertices / fxFrames,
                FxRenderer.profileEstimated / fxFrames,
                FxRenderer.profileEffects / fxFrames, String.format(Locale.ROOT, "%.2f", FxRenderer.profileLowered / (double) fxFrames),
                String.format(Locale.ROOT, "%.2f", FxRenderer.profileSilhouettes / (double) fxFrames));
    }

    @SubscribeEvent
    public static void frame(net.neoforged.neoforge.client.event.RenderFrameEvent.Post e) {
        if (!measuring) return;
        long now = System.nanoTime();
        if (lastFrame != 0) {
            frameNanos += now - lastFrame;
            frameMaxNanos = Math.max(frameMaxNanos, now - lastFrame);
            frames++;
        }
        lastFrame = now;
    }
}

package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.client.fx.FxBudget;
import com.celestialascent.client.fx.FxPainters;
import com.celestialascent.client.fx.FxQuality;
import com.celestialascent.core.Fx2;
import com.celestialascent.core.Fx2.Material;
import com.celestialascent.core.Fx2.Spec;
import com.celestialascent.empire.SentinelConstruct;
import com.mojang.logging.LogUtils;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The Empire lane's real stage-3 mixes (Bosses 2.0 stage c) hold at high: every effect of the heaviest moment of each
 * boss's stage 3 keeps its quality and form under the frame's vertex budget, as {@code Fx2PaintTests
 * .bossStageThreeMixesHoldAtHigh} checks for the other bosses (its own file, so the lanes' edits to that test merge
 * cleanly; the integration may fold these mixes into it).
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class EmpireFxBudgetTests {
    private EmpireFxBudgetTests() {}

    private static final Vec3 O = new Vec3(100.5, 64, -40.25);
    private static final int VIOLET = SentinelConstruct.VIOLET;

    /**
     * The Sentinel Construct's arena in stage 3: four pylons charging (a crackle over each rod) and zapping (an arc to a
     * player at each), two drones tethered to it, an idle crackle on its frame.
     */
    private static List<Spec> sentinelArena(Vec3 o) {
        List<Spec> l = new ArrayList<>();
        for (int n = 0; n < 4; n++) {
            double a = Math.PI / 4 + Math.PI / 2 * n;
            Vec3 top = o.add(Math.cos(a) * 9, 3.9, Math.sin(a) * 9);
            l.add(Fx2.arc(top, top.add(0.25, 0.9, -0.2), 20).color(VIOLET).width(0.22).inner(0.04).seed(300 + n));
            l.add(Fx2.arc(top, o.add(Math.cos(a) * 7, 1.1, Math.sin(a) * 7), 6).color(VIOLET).width(0.4).inner(0.08).seed(310 + n));
        }
        for (int n = 0; n < 2; n++) {
            l.add(Fx2.arc(o.add(3.4 * (n == 0 ? 1 : -1), 2.5, 0), o.add(0, 2.5, 0), 640).color(VIOLET).width(0.26).inner(0.05).seed(320 + n));
        }
        l.add(Fx2.arc(o.add(1, 2.5, 0), o.add(-1, 2.5, 0), 4).color(VIOLET).width(0.2).inner(0.04).seed(330));
        return l;
    }

    /** The mixes, by name: each boss's heaviest stage-3 moments (see each block). */
    static Map<String, List<Spec>> mixes() {
        Map<String, List<Spec>> mixes = new LinkedHashMap<>();
        Vec3 o = O;
        double size = 1.2, pivotY = SentinelConstruct.BEAM_HEIGHT;
        List<Spec> overload = new ArrayList<>(sentinelArena(o));
        overload.add(SentinelConstruct.beamSpec(o.add(0, pivotY, 0), o.add(SentinelConstruct.OVERLOAD_REACH, pivotY, 0),
                SentinelConstruct.LOW_GLOW, SentinelConstruct.LOW_CORE, 76).with(Fx2.PULSE).seed(338));
        overload.add(SentinelConstruct.beamSpec(o.add(0.7, 3.1, 0), o.add(2.6, pivotY, 0), SentinelConstruct.LOW_GLOW * 0.8,
                SentinelConstruct.LOW_CORE * 0.8, 76).seed(339));
        overload.add(Fx2.dome(o, 3.2 * size, 12).height(1.3).material(Material.LIGHT).color(VIOLET).with(Fx2.NO_BAND).seed(340));
        for (int n = 0; n < 2; n++) overload.add(Fx2.arc(o.add(2.5 * n - 1, 0.1, 3), o.add(0, 1.8, 0), 4).color(VIOLET).seed(341 + n));
        mixes.put("Sentinel overload", overload);
        List<Spec> salvo = new ArrayList<>(sentinelArena(o));
        for (int n = 0; n < 6; n++) { // six shells landing 4 ticks apart, each burst living ~28 ticks: all six at once
            Vec3 at = o.add(4 * (n % 3) - 4, 0, n < 3 ? 8 : 12);
            double r = SentinelConstruct.SHELL_RADIUS;
            salvo.add(Fx2.dome(at, r, 9).height(1.5).material(Material.LIGHT).color(VIOLET).with(Fx2.NO_BAND).seed(350 + n));
            salvo.add(Fx2.debris(at.add(0, 0.3, 0), at, r * 0.9, Fx2.Piece.ROCK, 28).count(9).height(1.6).inner(0.22).seed(360 + n));
            salvo.add(Fx2.debris(at.add(0, 0.4, 0), at, r * 1.2, Fx2.Piece.ARMOR, 24).count(5).height(2.0).inner(0.2).color(0x5A2A8C).seed(370 + n));
        }
        mixes.put("Sentinel salvo", salvo);
        // The Ender Colossus in stage 3: gravity_well (its funnel over the whole pull, the crush's shell and end stone) as
        // rift_storm's four rifts fire beside it; and the ender beam sweeping with the rifts out. Its ambient motes in both.
        Vec3 c = o;
        List<Spec> storm = new ArrayList<>();
        for (int n = 0; n < 4; n++) {
            double a = Math.PI / 4 + Math.PI / 2 * n;
            Vec3 at = c.add(Math.cos(a) * 7, 4, Math.sin(a) * 7);
            storm.add(com.celestialascent.empire.EnderColossus.riftSheet(at, c.subtract(at), 1.1 * 1.2, 160).seed(400 + n));
            storm.add(Fx2.pool(at.subtract(0, 0.1, 0), 0.9, 8).inner(0.5).material(Material.VOID).seed(410 + n));
        }
        Spec ambient = Fx2.motes(c, 2.85, 5.4, 60).density(0.5).wind(0, 0.6, 0).seed(420);
        List<Spec> well = new ArrayList<>(storm);
        well.addAll(List.of(ambient, com.celestialascent.empire.EnderColossus.wellSpec(c, 50).seed(421),
                Fx2.dome(c, 7, 10).height(2.2).material(Material.VOID).with(Fx2.NO_BAND).seed(422),
                Fx2.debris(c.add(0, 0.3, 0), c, 6.3, Fx2.Piece.END_STONE, 34).count(22).height(2.4).inner(0.34).seed(423)));
        mixes.put("Colossus gravity well", well);
        List<Spec> beam = new ArrayList<>(storm);
        beam.addAll(List.of(ambient, com.celestialascent.empire.EnderColossus.voidBeam(c.add(0, 1, 0), c.add(0, 1, 24), 0.5, 0.17, 48).with(Fx2.PULSE).seed(430),
                com.celestialascent.empire.EnderColossus.voidBeam(c.add(0, 4.7, 1), c.add(0, 1, 4.2), 0.425, 0.145, 48).seed(431)));
        mixes.put("Colossus ender beam", beam);
        List<Spec> inversion = new ArrayList<>(List.of(ambient, Fx2.motes(c, 16, 7, 64).density(2).wind(0, 1.8, 0).seed(440)));
        for (int n = 0; n < 4; n++) inversion.add(Fx2.pool(c.add(4 * n - 6, 0, 6), 1.4, 14).inner(0.9).material(Material.VOID).seed(441 + n));
        mixes.put("Colossus inversion", inversion);
        // The Void Sovereign in stage 3: the abyssal throne with all six trenches open (each a ring of void, the motes rising
        // out of them all) in its darkness, with a black hole pulling on the safe disk; the Unmaking's blast in the
        // darkness; void_chains on three players. Its ambient motes and the darkness (two as one is made again where it
        // stands and the old one fades) in each.
        Vec3 v = o;
        Spec vAmbient = Fx2.motes(v, 2.8, 5.0, 60).density(0.6).wind(0, 0.7, 0).seed(500);
        List<Spec> dark = List.of(vAmbient, com.celestialascent.abyss.VoidSovereign.darknessSpec(v).seed(501),
                com.celestialascent.abyss.VoidSovereign.darknessSpec(v.add(1, 0, 1)).seed(502));
        List<Spec> throne = new ArrayList<>(dark);
        throne.add(Fx2.pool(v.subtract(0, 0.97, 0), com.celestialascent.abyss.VoidSovereign.THRONE_OUTER, 300)
                .inner(com.celestialascent.abyss.VoidSovereign.THRONE_INNER).height(0.06).material(Material.VOID).seed(510));
        throne.add(Fx2.motes(v.subtract(0, 1, 0), com.celestialascent.abyss.VoidSovereign.THRONE_OUTER, 4.5, 300)
                .inner(com.celestialascent.abyss.VoidSovereign.THRONE_INNER).density(0.9).wind(0, 1.4, 0).seed(520));
        throne.add(com.celestialascent.abyss.VoidSovereign.holeSpec(v.add(2, 0, 2), 86).seed(530));
        throne.add(Fx2.dome(v.add(2, 0.7, 2), 0.8, 62).with(Fx2.SPHERE).height(0.8).material(Material.VOID).seed(531));
        mixes.put("Sovereign throne", throne);
        List<Spec> unmaking = new ArrayList<>(dark);
        unmaking.addAll(List.of(Fx2.dome(v.add(4, 0, 6), 5, 12).height(2.0).material(Material.VOID).with(Fx2.NO_BAND).seed(540),
                Fx2.debris(v.add(4, 0.3, 6), v.add(4, 0, 6), 4.5, Fx2.Piece.ROCK, 30).count(14).height(1.8).inner(0.3).seed(541),
                com.celestialascent.abyss.VoidSovereign.riftSheet(v.add(4, 2.2, 6), new Vec3(0, 0, -1), 2.2, 18).seed(542),
                com.celestialascent.abyss.VoidSovereign.riftSheet(v.add(-3, 2.2, 1), new Vec3(1, 0, 1), 2.2, 18).seed(543)));
        mixes.put("Sovereign unmaking", unmaking);
        List<Spec> chains = new ArrayList<>(dark);
        for (int n = 0; n < 3; n++) {
            chains.add(com.celestialascent.abyss.VoidSovereign.tendril(v.add(0, 3.6, 0), v.add(5 * n - 5, 1, 10), 110).seed(550 + n));
            chains.add(com.celestialascent.abyss.VoidSovereign.tendrilHalo(v.add(0, 3.6, 0), v.add(5 * n - 5, 1, 10), 110).seed(560 + n));
        }
        mixes.put("Sovereign chains", chains);
        return mixes;
    }

    @GameTest(template = CoreTests.FLOOR, batch = "empire_fx_budget")
    public static void empireStageThreeMixesHoldAtHigh(GameTestHelper h) {
        FxPainters painters = new FxPainters();
        FxBudget.Estimator est = painters::estimate;
        for (var mix : mixes().entrySet()) {
            FxBudget budget = new FxBudget();
            List<FxBudget.Item> l = new ArrayList<>();
            int k = 0;
            for (Spec spec : mix.getValue()) {
                FxBudget.Item it = new FxBudget.Item(spec);
                it.distance = spec.kind() == Fx2.Kind.VOLUME ? 0 : Math.min(6 + 3 * k++, 60); // all within the 68-block band
                l.add(it);
            }
            for (int tick = 0; tick < 3; tick++) budget.decide(l, FxQuality.HIGH, est);
            LogUtils.getLogger().info("[FxBudget] {} stage 3: {} of {} at high", mix.getKey(), budget.total(), FxQuality.HIGH.budget);
            for (FxBudget.Item it : l) {
                if (it.quality() != FxQuality.HIGH || it.silhouette()) {
                    h.fail(mix.getKey() + " stage 3: " + it.spec.kind() + " " + it.spec.material() + " at " + it.quality()
                            + (it.silhouette() ? " (silhouette)" : "") + ", the mix costs " + budget.total() + " of " + FxQuality.HIGH.budget);
                }
            }
        }
        h.succeed();
    }
}

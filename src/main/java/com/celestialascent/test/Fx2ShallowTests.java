package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.core.Fx2;
import com.celestialascent.core.Fx2.Spec;
import com.celestialascent.core.Fx2Shapes;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * A shallow whirlpool ({@code Fx2.SHALLOW}, added in stage c by the Empire lane): a vortex on dry ground (the Ender
 * Colossus's gravity well, the Void Sovereign's black hole) whose bowl stays low whatever its size, so creatures standing
 * across it stay above its surface; a whirlpool without it keeps the Tide's deep bowl.
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class Fx2ShallowTests {
    private Fx2ShallowTests() {}

    private static final Vec3 O = new Vec3(100.5, 64, 100.5);

    @GameTest(template = CoreTests.FLOOR, batch = "fx2_shallow")
    public static void shallowWhirlpoolLiesLow(GameTestHelper h) {
        Spec deep = Fx2.whirlpool(O, 16, 60).seed(7);
        Spec shallow = deep.with(Fx2.SHALLOW);
        h.assertTrue(Fx2Shapes.vortexRim(deep) > 1.5, "a 16-wide whirlpool's bowl is deep: " + Fx2Shapes.vortexRim(deep));
        CoreTests.eq(h, Fx2Shapes.SHALLOW_RIM, Fx2Shapes.vortexRim(shallow), "a shallow one's rim");
        CoreTests.eq(h, Fx2Shapes.vortexRim(Fx2.whirlpool(O, 0.5, 60)), Fx2Shapes.vortexRim(Fx2.whirlpool(O, 0.5, 60).with(Fx2.SHALLOW)),
                "a small one is low already: unchanged");
        // Across the whole bowl, while it is open, its surface stays within the rim and the ripples on it of the ground.
        double[] out = new double[Fx2Shapes.OUT];
        double most = 0;
        for (int i = 0; i <= 20; i++) {
            for (int k = 0; k < 16; k++) {
                Fx2Shapes.surface(shallow, 0, 30, k / 16.0, i / 20.0, out);
                if (Double.isFinite(out[1])) most = Math.max(most, out[1] - O.y);
            }
        }
        h.assertTrue(most <= Fx2Shapes.SHALLOW_RIM * 1.4 + 0.05, "its surface stays low: " + most + " blocks up");
        h.assertTrue(Fx2.whirlpool(O, 16, 60).with(Fx2.SHALLOW).sanitized().has(Fx2.SHALLOW), "the flag survives the sanitizing");
        h.succeed();
    }
}

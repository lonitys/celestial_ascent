package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.abyss.Abyss;
import com.celestialascent.empire.Empire;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/**
 * Animation hooks of the Empire and Abyss bosses (Bosses 2.0, phase 3 round C): the Void Sovereign's halo and chest star
 * spin on their own (StarsAnimTests.spinsOnItsOwn has the shared checks).
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class EmpireAnimTests {
    private EmpireAnimTests() {}

    @GameTest(template = CoreTests.FLOOR)
    public static void sovereignHaloAndStarSpinOnTheirOwn(GameTestHelper h) {
        StarsAnimTests.spinsOnItsOwn(h, Abyss.VOID_SOVEREIGN.get().create(h.getLevel()), List.of("halo", "chest_star"), 2.2f, 0.35f, 3.5f,
                1.5f);
        h.succeed();
    }

    /** The Empire lane's walkers: their exported walk speed is their speed in game (TitanAnimTests.walks). */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 120, batch = TitanAnimTests.WALK)
    public static void sentinelWalkSpeedIsTheTimings(GameTestHelper h) {
        TitanAnimTests.walks(h, Empire.SENTINEL.get(), 0);
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 120, batch = TitanAnimTests.WALK)
    public static void colossusWalkSpeedIsTheTimings(GameTestHelper h) {
        TitanAnimTests.walks(h, Empire.COLOSSUS.get(), 0);
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 120, batch = TitanAnimTests.WALK)
    public static void sovereignWalkSpeedIsTheTimings(GameTestHelper h) {
        TitanAnimTests.walks(h, Abyss.VOID_SOVEREIGN.get(), 0);
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 120, batch = TitanAnimTests.WALK)
    public static void sovereignStageThreeWalkSpeedIsTheTimings(GameTestHelper h) {
        TitanAnimTests.walks(h, Abyss.VOID_SOVEREIGN.get(), 2);
    }
}

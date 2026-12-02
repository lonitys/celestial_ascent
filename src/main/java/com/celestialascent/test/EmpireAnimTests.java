package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.abyss.Abyss;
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
        StarsAnimTests.spinsOnItsOwn(h, Abyss.VOID_SOVEREIGN.get().create(h.getLevel()), List.of("halo", "chest_star"));
        h.succeed();
    }
}

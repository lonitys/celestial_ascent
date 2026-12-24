package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.titans.MagmaTitan;
import com.celestialascent.titans.TitanBoss;
import com.celestialascent.titans.Titans;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * The Titans lane's animation tests (phase 3, the boss animation round).
 *
 * <p>The walk clips slide their planted feet back at the titan's ground speed, scaled by the stage's size: the timings
 * file carries that speed ({@code walk_speed}, from {@link CelestialBoss#walkSpeed}) and the stage sizes, and the art
 * scripts stride by them (tools/art/animkit/rig.py, {@code stride}, with the check that fails a stride sliding over 3 %).
 * These tests hold the exported speed to the game: a titan driven by its move control, as {@code BossChaseGoal} drives
 * it, settles at {@link CelestialBoss#walkSpeed} on the floor ({@link #walks}: the other walkers' tests use it too,
 * StarsAnimTests and EmpireAnimTests).
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class TitanAnimTests {
    private TitanAnimTests() {}

    static final String WALK = "titan_anim_walk";
    /** Where the titan starts (on the floor, its west side) and how far east its move control is sent. */
    private static final BlockPos START = new BlockPos(3, 2, 8);
    private static final double AHEAD = 40;
    /** The titan's clock ticks between which its speed is measured: well after it has settled (0.546^10 is 0.2 %). */
    private static final int FROM = 20, TO = 30;

    /**
     * A boss that walks (a titan, the Herald, the Sentinel, the Colossus, the Void) loaded into {@code phase} (no stage
     * change, no intro), its move control sent east every tick at full speed; its horizontal speed between its own ticks
     * {@link #FROM} and {@link #TO} must be {@link CelestialBoss#walkSpeed} within 1 %, and the stage's base speed must be
     * the attribute's (a stage speed-up comes from its modifier).
     */
    static void walks(GameTestHelper h, EntityType<? extends CelestialBoss> type, int phase) {
        CelestialBoss boss = type.create(h.getLevel());
        CompoundTag tag = new CompoundTag();
        tag.putInt("Phase", phase);
        tag.putBoolean("IntroDone", true);
        boss.load(tag);
        Vec3 at = h.absoluteVec(Vec3.atBottomCenterOf(START));
        boss.moveTo(at.x, at.y, at.z, -90, 0);       // facing east, where it is sent
        h.getLevel().addFreshEntity(boss);
        Vec3[] seen = new Vec3[2];
        h.onEachTick(() -> {
            if (!boss.isAlive()) return;
            boss.getMoveControl().setWantedPosition(at.x + AHEAD, at.y, at.z, 1.0);
            if (boss.tickCount == FROM) seen[0] = boss.position();
            if (boss.tickCount == TO) seen[1] = boss.position();
        });
        h.succeedWhen(() -> {
            if (seen[1] == null) throw new net.minecraft.gametest.framework.GameTestAssertException("still walking");
            double moved = Math.hypot(seen[1].x - seen[0].x, seen[1].z - seen[0].z) / (TO - FROM);
            double want = boss.walkSpeed(phase);
            double attr = boss.getAttributeValue(Attributes.MOVEMENT_SPEED) / boss.getAttributeBaseValue(Attributes.MOVEMENT_SPEED);
            String what = type.getDescriptionId() + " in phase " + phase;
            if (Math.abs(moved - want) > 0.01 * want)
                throw new net.minecraft.gametest.framework.GameTestAssertException(what + " walks " + moved + " blocks a tick, its walk_speed says " + want);
            double stage = want / boss.walkSpeed(0);
            if (Math.abs(attr * attr - stage) > 1e-6)
                throw new net.minecraft.gametest.framework.GameTestAssertException(what + ": its speed attribute is x" + attr
                        + " its base, its stage speed-up squared is " + stage);
            boss.discard();
        });
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 120, batch = WALK)
    public static void frostTitanWalkSpeedIsTheTimings(GameTestHelper h) {
        walks(h, Titans.FROST_TITAN.get(), 0);
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 120, batch = WALK)
    public static void frostTitanStageThreeWalkSpeedIsTheTimings(GameTestHelper h) {
        walks(h, Titans.FROST_TITAN.get(), 2);
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 120, batch = WALK)
    public static void tideTitanWalkSpeedIsTheTimings(GameTestHelper h) {
        walks(h, Titans.TIDE_TITAN.get(), 0);
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 120, batch = WALK)
    public static void magmaTitanWalkSpeedIsTheTimings(GameTestHelper h) {
        walks(h, Titans.MAGMA_TITAN.get(), 0);
    }

    /** Stage 3 enrages the Magma Titan ({@link MagmaTitan#ENRAGE_SPEED}): its exported stage-3 speed includes it. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 120, batch = WALK)
    public static void magmaTitanEnragedWalkSpeedIsTheTimings(GameTestHelper h) {
        walks(h, Titans.MAGMA_TITAN.get(), 2);
    }
}

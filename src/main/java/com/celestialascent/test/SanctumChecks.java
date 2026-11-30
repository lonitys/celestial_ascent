package com.celestialascent.test;

import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.ruins.RuinPlacer;
import com.celestialascent.ruins.RuinStructure;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.levelgen.structure.StructureStart;

import java.util.function.BiConsumer;

/**
 * What the three sanctums' tests share (R-2c): the boss at its altar for the arena round trip, a placed sanctum for the
 * geometry checks (the old arena kept on the ruin: the pillars, the island's rim), and the pillar count.
 */
final class SanctumChecks {
    private SanctumChecks() {}

    /** A boss at the altar's arena: intro done, home at the altar, {@code up} blocks over the floor, 7 south of the altar. */
    static <T extends CelestialBoss> T boss(ServerLevel level, EntityType<T> type, BlockPos altar, int altarAbove, double up) {
        level.getServer().setDifficulty(net.minecraft.world.Difficulty.NORMAL, true);
        T boss = type.create(level);
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("IntroDone", true);
        tag.putBoolean("PersistenceRequired", true);
        boss.load(tag);
        boss.moveTo(altar.getX() + 0.5, altar.getY() - altarAbove + up, altar.getZ() + 7.5, 180, 0);
        boss.setHome(altar);
        level.addFreshEntity(boss);
        return boss;
    }

    /** The usual drive: only what the test forces, pinned on its target, then its stage change at {@code health} of its life. */
    static RuinChecks.ArenaFight stageChange(float health) {
        return (helper, boss, target) -> {
            AiRuleTests.idle(boss);
            AiRuleTests.pin(boss, target);
            helper.onEachTick(() -> {
                if (boss.isAlive()) boss.setTarget(target);
            });
            helper.runAfterDelay(2, () -> boss.setHealth(boss.getMaxHealth() * health));
        };
    }

    /** Places the sanctum at (x, z) (its floor at its fixed_y), runs {@code check} on it with its altar, then puts the air back. */
    static void placed(GameTestHelper h, RuinChecks.Case c, int x, int z, BiConsumer<StructureStart, BlockPos> check) {
        ServerLevel level = h.getLevel();
        StructureStart start = RuinChecks.start(level, c, x, z, level.getSeed());
        var area = RuinChecks.area(start);
        RuinChecks.restore(level, area);
        RuinPlacer.place(level, start);
        BlockPos altar = c.main().findAltar(level, start);
        h.assertTrue(altar != null, "the altar stands on the core");
        try {
            check.accept(start, altar);
        } finally {
            RuinChecks.restore(level, area);
        }
    }

    /**
     * The old sanctum's six pillars round the altar, each standing (at least {@code minHigh} blocks of {@code pillar}) with
     * its star crystal on top: how many stand.
     */
    static int pillars(ServerLevel level, BlockPos altar, int altarAbove, Block pillar, int minHigh) {
        int floor = altar.getY() - altarAbove, standing = 0;
        for (int dx = -11; dx <= 11; dx++) {
            for (int dz = -11; dz <= 11; dz++) {
                double d = Math.hypot(dx, dz);
                if (d < 9 || d > 11) continue;
                BlockPos base = new BlockPos(altar.getX() + dx, floor + 1, altar.getZ() + dz);
                int h = 0;
                while (level.getBlockState(base.above(h)).is(pillar)) h++;
                if (h >= minHigh && level.getBlockState(base.above(h)).is(com.celestialascent.stars.Stars.STAR_CRYSTAL.get())) standing++;
            }
        }
        return standing;
    }

    /** Whether a position lies in any piece of the start but its core (the vault hall, a bridge, a debris island). */
    static boolean inOtherPiece(StructureStart start, BlockPos p) {
        var core = RuinStructure.core(start);
        return start.getPieces().stream().anyMatch(piece -> piece != core && piece.getBoundingBox().isInside(p));
    }
}

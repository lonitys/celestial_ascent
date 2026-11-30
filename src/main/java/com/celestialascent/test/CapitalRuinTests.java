package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.BossMinion;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.empire.Empire;
import com.celestialascent.empire.EnderColossus;
import com.celestialascent.empire.PylonBlock;
import com.celestialascent.empire.SentinelConstruct;
import com.celestialascent.ruins.RuinPlacer;
import com.celestialascent.ruins.RuinStructure;
import com.celestialascent.ruins.site.CapitalSite;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * The ruined capital's own GameTests (Ruins 2.0, R-2b): one short test per shared check ({@link RuinChecks}), both its
 * arenas (the Sentinel's plaza on the core's middle, the Colossus's throne hall), and what only the capital has: its three
 * pylons, and the hall's Imperial Barrier, which the Pylon of the Throne's restore must clear.
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class CapitalRuinTests {
    private CapitalRuinTests() {}

    static final String BATCH = "ruins_capital", ARENA_BATCH = "ruins_capital_arena", THRONE_BATCH = "ruins_capital_throne";
    /** Its spots, 500 blocks apart, far from the test grid (the capital's band: X 50000 to 53500, Z 12000). */
    static final int GEN_X = 50000, VAULT_X = 50500, DET_X = 51000, ARENA_X = 51500, THRONE_X = 52000, BARRIER_X = 52500, Z = 12000;

    static final RuinChecks.Case CAPITAL = RuinChecks.Case.of(CapitalSite.SITE, "ruins/capital/vault_gate", "ruined_capital/sigil");

    /**
     * The capital generates: the core first, the skirt after it, both arenas clear (the plaza round the Pylon of the Throne
     * at the core's middle, the throne hall round the Empty Throne), the three pylons standing in the quarter. (The bridges
     * and the vault hang below the floor: the superflat test world has no room for them under its ground; manyStarts and
     * the vault check build them.)
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 300, batch = BATCH)
    public static void capitalGeneratesWithBothArenasClear(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        RuinChecks.generates(h, CAPITAL, GEN_X, Z, names -> h.assertTrue(names.get(0).contains("ruins/capital/core_"), "the core: " + names.get(0)));
        // the three pylons, broken, read from the core's template (a second placement would only cost time)
        StructureStart start = RuinChecks.start(level, CAPITAL, GEN_X, Z);
        Set<PylonBlock.Kind> kinds = EnumSet.noneOf(PylonBlock.Kind.class);
        var template = level.getStructureManager().get(net.minecraft.resources.ResourceLocation.parse(
                com.celestialascent.ruins.RuinAudit.name(RuinStructure.core(start)))).orElseThrow();
        for (var info : template.palettes.get(0).blocks()) {
            if (info.state().getBlock() instanceof PylonBlock) {
                kinds.add(info.state().getValue(PylonBlock.KIND));
                h.assertFalse(info.state().getValue(PylonBlock.RESTORED), "a pylon stands broken");
            }
        }
        CoreTests.eq(h, EnumSet.allOf(PylonBlock.Kind.class), kinds, "the three pylons");
        h.succeed();
    }

    /** The capital's vault: the treasury gate (the sigil tablet), the spiral stair, chambers, chests, guardians that stay. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = BATCH)
    public static void capitalVaultHasChambersChestsTabletsAndGuardians(GameTestHelper h) {
        RuinChecks.vault(h, CAPITAL, VAULT_X, Z);
    }

    /** The capital comes out the same in any chunk order, on hilly land; another seed, another layout. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 300, batch = BATCH)
    public static void capitalIsTheSameInAnyChunkOrder(GameTestHelper h) {
        RuinChecks.deterministic(h, CAPITAL, DET_X, Z);
        h.succeed();
    }

    /** The capital's core turns as predicted, and the Pylon of the Throne lands on the site's middle. */
    @GameTest(template = CoreTests.FLOOR, batch = BATCH)
    public static void capitalPylonLandsWherePredicted(GameTestHelper h) {
        RuinChecks.altarWherePredicted(h, CAPITAL, GEN_X + 160, Z + 160);
        h.succeed();
    }

    /** Over many seeds every capital has its vault, the sigil tablet and its chests. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = BATCH)
    public static void capitalStartsAlwaysHaveTheirVault(GameTestHelper h) {
        RuinChecks.manyStarts(h, CAPITAL, GEN_X + 200, Z + 200, 64);
        h.succeed();
    }

    /**
     * The Imperial Barrier seals the throne hall's gate, and restoring the Pylon of the Throne (its 48-block reach) clears
     * every barrier block of the capital; the other two pylons leave it.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = BATCH)
    public static void capitalThronePylonOpensTheHall(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        // the core alone (the gate, the hall and the pylons are all in it): no skirt, no bridges
        StructureStart whole = RuinChecks.start(level, CAPITAL, BARRIER_X, Z);
        var corePiece = RuinStructure.core(whole);
        StructureStart start = new StructureStart(whole.getStructure(), whole.getChunkPos(), 0,
                new net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer(List.of(corePiece)));
        BoundingBox core = corePiece.getBoundingBox();
        BoundingBox area = new BoundingBox(core.minX() - 2, core.minY() - 20, core.minZ() - 2, core.maxX() + 2, core.maxY() + 8, core.maxZ() + 2);
        RuinChecks.restore(level, area);
        RuinPlacer.place(level, start);
        List<BlockPos> barriers = new ArrayList<>();
        BlockPos throne = null;
        List<BlockPos> others = new ArrayList<>();
        for (BlockPos p : BlockPos.betweenClosed(core.minX(), core.minY(), core.minZ(), core.maxX(), core.minY() + 14, core.maxZ())) {
            BlockState s = level.getBlockState(p);
            if (s.is(Empire.IMPERIAL_BARRIER.get())) barriers.add(p.immutable());
            if (s.getBlock() instanceof PylonBlock) {
                if (s.getValue(PylonBlock.KIND) == PylonBlock.Kind.THRONE) throne = p.immutable();
                else others.add(p.immutable());
            }
        }
        h.assertTrue(barriers.size() >= 40, "the barrier fills the hall's gate: " + barriers.size());
        h.assertTrue(throne != null && others.size() == 2, "the three pylons");
        for (BlockPos o : others) PylonBlock.restore(level, o, level.getBlockState(o));
        CoreTests.eq(h, barriers.size(), (int) barriers.stream().filter(b -> level.getBlockState(b).is(Empire.IMPERIAL_BARRIER.get())).count(),
                "barrier blocks left after the pylons of craft and trade");
        PylonBlock.restore(level, throne, level.getBlockState(throne));
        CoreTests.eq(h, 0, (int) barriers.stream().filter(b -> level.getBlockState(b).is(Empire.IMPERIAL_BARRIER.get())).count(),
                "barrier blocks left after the Pylon of the Throne");
        // the merchant and the forge the other restores brought
        RuinChecks.restore(level, area);
        h.succeed();
    }

    /**
     * The Sentinel Construct on the real plaza: home at the Pylon of the Throne, its stage change raises its four pylons on
     * the plaza (arena edits on the ruin's blocks, none refused), and once it is gone the arena is as before.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 400, batch = ARENA_BATCH)
    public static void capitalPlazaRestoresAfterTheSentinel(GameTestHelper h) {
        int settle = 2 + CelestialBoss.TRANSITION_TICKS + 20;
        RuinChecks.arenaRoundTrip(h, CAPITAL, CapitalSite.PLAZA, ARENA_X, Z, (level, pylon) -> {
            level.getServer().setDifficulty(Difficulty.NORMAL, true);
            SentinelConstruct boss = Empire.SENTINEL.get().create(level);
            CompoundTag tag = new CompoundTag();
            tag.putBoolean("IntroDone", true);
            tag.putBoolean("PersistenceRequired", true);
            boss.load(tag);
            // where the pylon calls it: three blocks south of the pylon, one over it
            boss.moveTo(pylon.getX() + 0.5, pylon.getY() - 1, pylon.getZ() + 3.5, 180, 0);
            boss.setHome(pylon);
            level.addFreshEntity(boss);
            return boss;
        }, (helper, boss, target) -> {
            AiRuleTests.idle(boss);
            AiRuleTests.pin(boss, target);
            helper.onEachTick(() -> {
                if (boss.isAlive()) boss.setTarget(target);
                for (BossMinion m : boss.minions()) m.discard(); // its drones only fly round; the pylons are what counts
            });
            helper.runAfterDelay(2, () -> boss.setHealth(boss.getMaxHealth() * 0.6f)); // stage 2: the pylons rise
        }, settle, SentinelConstruct.PYLON_COUNT * SentinelConstruct.PYLON_HEIGHT);
    }

    /**
     * The Ender Colossus in the real throne hall: home at the Empty Throne, standing where the throne calls it (7 blocks
     * before it), its stage change raises its crystal pillars in the hall (at least two: the third would rise in the gate),
     * guards step out; once it is gone the hall is as before.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 400, batch = THRONE_BATCH)
    public static void capitalThroneHallRestoresAfterTheColossus(GameTestHelper h) {
        int settle = 2 + CelestialBoss.TRANSITION_TICKS + 20;
        RuinChecks.arenaRoundTrip(h, CAPITAL, CapitalSite.THRONE_HALL, THRONE_X, Z, (level, throne) -> {
            level.getServer().setDifficulty(Difficulty.NORMAL, true);
            EnderColossus boss = Empire.COLOSSUS.get().create(level);
            CompoundTag tag = new CompoundTag();
            tag.putBoolean("IntroDone", true);
            tag.putBoolean("PersistenceRequired", true);
            boss.load(tag);
            var facing = level.getBlockState(throne).getValue(net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING);
            BlockPos spawn = throne.relative(facing, 7);
            boss.moveTo(spawn.getX() + 0.5, spawn.getY() - 1, spawn.getZ() + 0.5, facing.toYRot() + 180, 0);
            boss.setHome(throne);
            level.addFreshEntity(boss);
            return boss;
        }, (helper, boss, target) -> {
            AiRuleTests.idle(boss);
            AiRuleTests.pin(boss, target);
            helper.onEachTick(() -> {
                if (boss.isAlive()) boss.setTarget(target);
                // its guards and Riftlings stand still: the pillars are what counts (their own edits would be theirs)
                for (SentinelConstruct g : helper.getLevel().getEntitiesOfClass(SentinelConstruct.class, boss.getBoundingBox().inflate(48))) g.setNoAi(true);
                for (BossMinion m : boss.minions()) m.setNoAi(true);
            });
            helper.runAfterDelay(2, () -> boss.setHealth(boss.getMaxHealth() * 0.6f)); // stage 2: the pillars rise
        }, settle, 2 * EnderColossus.PILLAR_HEIGHT);
    }
}

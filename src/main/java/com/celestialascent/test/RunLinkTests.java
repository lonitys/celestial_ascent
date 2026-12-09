package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.abyss.Abyss;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.core.Travel;
import com.celestialascent.titans.FrostTitan;
import com.celestialascent.titans.Titans;
import com.celestialascent.trial.ArenaKind;
import com.celestialascent.trial.Rush;
import com.celestialascent.trial.RunArena;
import com.celestialascent.trial.TrialFlow;
import com.celestialascent.trial.TrialItems;
import com.celestialascent.trial.TrialRun;
import com.celestialascent.trial.TrialRuns;
import com.celestialascent.trial.TrialTimings;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.UUID;

/** B3a decisions B, D1, D4, D5: the arena dimensions, either altar, the run link, and a ZENITH run through the shared flow without a rush. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class RunLinkTests {
    private RunLinkTests() {}

    static final String LINKS = "b3a_run_links";

    /** The Zenith is an arena dimension under the starry night, as the Trial is; the overworld is neither. */
    @GameTest(template = CoreTests.FLOOR, batch = LINKS)
    public static void zenithIsAnArenaDimension(GameTestHelper h) {
        CoreTests.eq(h, CelestialAscent.MODID + ":zenith", Travel.ZENITH.location().toString(), "the key");
        h.assertTrue(Travel.arenaDimension(Travel.TRIAL) && Travel.arenaDimension(Travel.ZENITH), "both arena dimensions");
        h.assertFalse(Travel.arenaDimension(Level.OVERWORLD) || Travel.arenaDimension(Travel.FALLEN_STARS), "no other");
        h.assertTrue(Travel.starryNight(Travel.ZENITH) && Travel.starryNight(Travel.TRIAL) && Travel.starryNight(Travel.FALLEN_STARS), "starry");
        h.assertFalse(Travel.starryNight(Level.OVERWORLD), "not the overworld");
        h.succeed();
    }

    /** A run's altar is a Trial Altar or the Ascension Altar: a return stands beside either; with neither, the respawn point. */
    @GameTest(template = CoreTests.FLOOR, batch = LINKS)
    public static void eitherAltarIsARunAltar(GameTestHelper h) {
        h.assertTrue(TrialFlow.runAltar(TrialItems.TRIAL_ALTAR.get().defaultBlockState()), "a Trial Altar");
        h.assertTrue(TrialFlow.runAltar(Abyss.ASCENSION_ALTAR.get().defaultBlockState()), "the Ascension Altar");
        h.assertFalse(TrialFlow.runAltar(Blocks.STONE.defaultBlockState()), "not stone");
        GlobalPos altar = TrialTestKit.ascensionAltar(h);
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(2.5, 2, 2.5));
        h.assertTrue(TrialFlow.returnToAltar(p, altar), "brought beside the Ascension Altar");
        h.assertTrue(p.position().distanceTo(Vec3.atBottomCenterOf(altar.pos())) < 1.6, "beside it: " + p.position());
        h.setBlock(new BlockPos(8, 2, 8), Blocks.STONE.defaultBlockState());
        h.assertFalse(TrialFlow.returnToAltar(p, altar), "its altar gone: the respawn point");
        h.succeed();
    }

    /** A boss's run is its rushRun; a boss with neither link has none; the store finds the run by the link. */
    @GameTest(template = CoreTests.FLOOR, batch = LINKS)
    public static void theRunLinkIsTheRushRun(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        FrostTitan boss = Titans.FROST_TITAN.get().create(level);
        h.assertTrue(boss != null, "a boss to link");
        CoreTests.eq(h, null, TrialRuns.runLink(boss), "no link");
        UUID id = UUID.randomUUID();
        boss.setRushRun(id);
        CoreTests.eq(h, id, TrialRuns.runLink(boss), "its rush's run");
        TrialRuns runs = TrialRuns.get(level.getServer());
        CoreTests.eq(h, null, runs.runOf(boss), "a run the store does not hold");
        TrialRun run = new TrialRun(id, GlobalPos.of(TrialTestKit.NOWHERE, new BlockPos(-10, 0, 0)), TrialTestKit.NOWHERE, TrialRuns.SLOTS - 2,
                BlockPos.ZERO, Rush.STARS, AscensionTier.I, TrialTimings.FAST, UUID.randomUUID(), List.of(), List.of(), 0);
        h.assertTrue(runs.add(run), "the run is added");
        try { // the same tick: the flow never steps it
            h.assertTrue(runs.runOf(boss) == run, "the store finds it by the link");
        } finally {
            runs.remove(run);
        }
        h.succeed();
    }

    /**
     * A ZENITH run won through the flow pays no Trial rewards and sends no rush line; what it paid stays spent; after its
     * return time its player stands beside the Ascension Altar. (Until Task 6 registers the First Ascendant he is "a boss
     * no longer registered", counted as beaten at once; from Task 6 on he spawns and the kit kills him as he comes.)
     */
    @GameTest(template = CoreTests.FLOOR, batch = LINKS, timeoutTicks = 300)
    public static void aZenithRunWinsWithoutTrialRewards(GameTestHelper h) {
        GlobalPos altar = TrialTestKit.ascensionAltar(h);
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 5.5));
        TrialRun run = TrialTestKit.zenithRun(h, TrialTestKit.K_ZENITH_WIN_GUARD, altar, AscensionTier.I, TrialTimings.FAST,
                List.of(new ItemStack(Items.DIAMOND)), p);
        TrialTestKit.killBossesAsTheyCome(h, run);
        boolean[] returning = {false};
        h.onEachTick(() -> returning[0] |= run.phase() == TrialRun.Phase.RETURNING);
        h.succeedWhen(() -> {
            h.assertTrue(TrialRuns.get(h.getLevel().getServer()).byId(run.id()) == null, "the run is over");
            h.assertTrue(returning[0], "it was won (RETURNING)");
            h.assertFalse(Bosses2Tests.received(p, "trial.celestialascent.won"), "no rush line");
            h.assertFalse(Bosses2Tests.received(p, "trial.celestialascent.record"), "no best time");
            CoreTests.eq(h, 0, p.getInventory().countItem(Items.DIAMOND), "what it paid stays spent: a win is no refund");
            CoreTests.eq(h, List.of(), com.celestialascent.trial.PendingItems.get(h.getLevel().getServer()).of(p.getUUID()),
                    "and nothing owed back (a refund still owed would not show in the inventory)");
            h.assertTrue(p.level() == h.getLevel() && p.position().distanceTo(Vec3.atBottomCenterOf(altar.pos())) < 1.6,
                    "sent home beside the Ascension Altar: " + p.position());
        });
    }

    /** A ZENITH run fails and is called off with the Zenith's lines (its title, no rush); the call-off refunds what it paid. */
    @GameTest(template = CoreTests.FLOOR, batch = LINKS)
    public static void aZenithRunFailsAndAbortsWithoutARush(GameTestHelper h) {
        MinecraftServer server = h.getLevel().getServer();
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 5.5));
        TrialRuns runs = TrialRuns.get(server);
        TrialRun lost = zenithNowhere(-11, p, Items.GOLD_INGOT);
        TrialRun off = zenithNowhere(-12, p, Items.EMERALD);
        TrialTestKit.afterTest(h, () -> { // also on a failure: a refund entry for this deleted player would stay in the world for good
            runs.remove(lost);
            runs.remove(off);
            runs.takePendingReturn(p.getUUID());
            com.celestialascent.trial.PendingItems.get(server).take(p.getUUID());
        });
        h.assertTrue(runs.add(lost), "the first run is added");
        TrialFlow.fail(server, lost);
        h.assertTrue(runs.byId(lost.id()) == null, "the failed run is over");
        h.assertTrue(Bosses2Tests.received(p, "zenith.celestialascent.failed"), "the Zenith's failure line");
        h.assertFalse(Bosses2Tests.received(p, "trial.celestialascent.failed"), "not the Trial's");
        h.assertTrue(runs.add(off), "the second run is added");
        TrialFlow.abortNow(server, off);
        h.assertTrue(runs.byId(off.id()) == null, "the called-off run is over");
        h.assertTrue(Bosses2Tests.received(p, "zenith.celestialascent.aborted"), "the Zenith's call-off line");
        CoreTests.eq(h, 1, p.getInventory().countItem(Items.EMERALD), "the call-off refunds what it paid");
        CoreTests.eq(h, 0, p.getInventory().countItem(Items.GOLD_INGOT), "the failure keeps it spent");
        h.succeed();
    }

    /** A ZENITH run in a level no server has (no arena, no flow step before its end), with this player and one item paid. */
    private static TrialRun zenithNowhere(int altarX, ServerPlayer p, net.minecraft.world.item.Item paid) {
        return new TrialRun(UUID.randomUUID(), GlobalPos.of(TrialTestKit.NOWHERE, new BlockPos(altarX, 0, 0)),
                new RunArena(ArenaKind.ZENITH, TrialTestKit.NOWHERE, 0, BlockPos.ZERO), TrialRun.Kind.ZENITH, null, AscensionTier.I,
                TrialTimings.FAST, p.getUUID(), List.of(new ItemStack(paid)), List.of(p.getUUID()), 0);
    }
}

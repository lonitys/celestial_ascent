package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.ascension.AscensionAltar;
import com.celestialascent.boss.ascension.AscensionItems;
import com.celestialascent.boss.ascension.AscensionProgress;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.trial.Rush;
import com.celestialascent.trial.TrialArena;
import com.celestialascent.trial.TrialItems;
import com.celestialascent.trial.TrialRun;
import com.celestialascent.trial.TrialRuns;
import com.celestialascent.trial.TrialStart;
import com.celestialascent.trial.TrialTimings;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.Set;

/** A run of the Trial (B2b spec §3, decisions D4 to D8, D13): the start, the bosses one after another, the pause, the win, the failure. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class TrialRunTests {
    private TrialRunTests() {}

    /** Decisions D4 to D7: paid, the roster within 8 (not the far player, not the spectator), the slot, the arena, the arrival spots facing C, ARRIVING. */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_start_roster", timeoutTicks = 100)
    public static void startTakesTheRosterToItsArena(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        GlobalPos altar = TrialTestKit.altar(h);
        ServerPlayer starter = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 5.5));
        ServerPlayer friend = TrialTestKit.playerOnFloor(h, new Vec3(12.5, 2, 8.5));
        ServerPlayer far = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 18.5));
        ServerPlayer watcher = TrialTestKit.playerOnFloor(h, new Vec3(5.5, 2, 8.5));
        watcher.setGameMode(GameType.SPECTATOR);
        TrialTestKit.unlock(starter, Rush.STARS, 0);
        TrialTestKit.seals(starter, 3);
        TrialRun run = TrialTestKit.start(h, starter, altar, Rush.STARS, AscensionTier.I, TrialTestKit.K_START_ROSTER);
        h.assertTrue(run != null, "the run started");
        CoreTests.eq(h, 0, AscensionAltar.seals(starter), "three seals paid");
        h.assertTrue(TrialSaveTests.same(List.of(new ItemStack(AscensionItems.SEAL.get(), 3)), run.paid()), "what was paid is kept");
        CoreTests.eq(h, starter.getUUID(), run.starter(), "the starter");
        CoreTests.eq(h, Set.of(starter.getUUID(), friend.getUUID()), run.roster(), "the starter and the friend within 8; not the far player, not the spectator");
        CoreTests.eq(h, run.roster(), run.active(), "everyone starts active");
        CoreTests.eq(h, TrialTestKit.grid(TrialTestKit.K_START_ROSTER).centre(run.slot()), run.centre(), "the centre of its slot");
        h.assertTrue(TrialRuns.get(level.getServer()).at(altar) == run, "keyed by its altar");
        List<ServerPlayer> going = List.of(starter, friend); // the starter first, then the others (TrialStart.whoGoes)
        for (int i = 0; i < going.size(); i++) {
            ServerPlayer p = going.get(i);
            h.assertTrue(p.position().distanceTo(TrialArena.arrival(run.centre(), i)) < 0.01, "on arrival spot " + i + ": " + p.position());
            h.assertTrue(Math.abs(Mth.wrapDegrees(p.getYRot() - TrialArena.arrivalYaw(i))) < 0.01f,
                    "facing C from spot " + i + " (amendment 5): yaw " + p.getYRot() + ", not " + TrialArena.arrivalYaw(i));
        }
        h.assertTrue(Math.abs(Mth.wrapDegrees(starter.getYRot() - 180f)) < 0.01f, "the starter on the pad faces north, the arena's middle ahead");
        h.assertTrue(far.position().distanceTo(h.absoluteVec(new Vec3(8.5, 2, 18.5))) < 0.01, "the far player stays");
        h.assertTrue(level.getBlockState(run.centre().below()).is(TrialItems.TRIAL_STONE.get())
                && level.getBlockState(run.centre().offset(TrialArena.BEACON)).is(TrialItems.RETURN_BEACON.get()), "the colosseum placed");
        h.assertTrue(level.getForcedChunks().contains(ChunkPos.asLong(run.centre().getX() >> 4, run.centre().getZ() >> 4)), "its chunks force-loaded");
        CoreTests.eq(h, TrialRun.Phase.ARRIVING, run.phase(), "arriving");
        CoreTests.eq(h, level.getGameTime() + TrialTimings.FAST.arrival(), run.deadline(), "until the arrival time is up");
        h.succeed();
    }

    /** Decision D4 and D6: every refusal names why and takes nothing; one run per altar; one run per player. */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_start_refusals", timeoutTicks = 100)
    public static void refusalsTakeNothing(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        GlobalPos altar = TrialTestKit.altar(h);
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 5.5));
        h.assertTrue(TrialTestKit.start(h, p, altar, Rush.STARS, AscensionTier.I, TrialTestKit.K_START_REFUSALS) == null, "a locked rush");
        h.assertTrue(Bosses2Tests.received(p, "trial.celestialascent.refuse.locked"), "refused as locked");
        TrialTestKit.unlock(p, Rush.STARS, 0);
        h.assertTrue(TrialTestKit.start(h, p, altar, Rush.STARS, AscensionTier.III, TrialTestKit.K_START_REFUSALS) == null, "tier III, II open");
        h.assertTrue(Bosses2Tests.received(p, "trial.celestialascent.refuse.tier"), "refused for its tier");
        h.assertTrue(TrialTestKit.start(h, p, altar, Rush.STARS, AscensionTier.I, TrialTestKit.K_START_REFUSALS) == null, "no seals");
        h.assertTrue(Bosses2Tests.received(p, "trial.celestialascent.refuse.missing"), "refused for what is missing");
        h.assertTrue(TrialRuns.get(level.getServer()).at(altar) == null, "no run");
        TrialTestKit.seals(p, 3);
        TrialRun run = TrialTestKit.start(h, p, altar, Rush.STARS, AscensionTier.I, TrialTestKit.K_START_REFUSALS);
        h.assertTrue(run != null, "paid: it starts");
        ServerPlayer q = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 11.5));
        TrialTestKit.unlock(q, Rush.STARS, 0);
        TrialTestKit.seals(q, 3);
        h.assertTrue(TrialStart.tryStart(q, altar, level, Rush.STARS, AscensionTier.I, TrialTestKit.grid(TrialTestKit.K_START_REFUSALS), TrialTimings.FAST) == null,
                "one run per altar");
        h.assertTrue(Bosses2Tests.received(q, "trial.celestialascent.refuse.running"), "refused: a run is going here");
        CoreTests.eq(h, 3, AscensionAltar.seals(q), "nothing taken");
        BlockPos otherRel = new BlockPos(2, 2, 2);
        h.setBlock(otherRel, TrialItems.TRIAL_ALTAR.get().defaultBlockState());
        GlobalPos other = GlobalPos.of(level.dimension(), h.absolutePos(otherRel));
        TrialTestKit.seals(p, 3);
        h.assertTrue(TrialStart.tryStart(p, other, level, Rush.STARS, AscensionTier.I, TrialTestKit.grid(TrialTestKit.K_START_REFUSALS), TrialTimings.FAST) == null,
                "a player in a run starts no other");
        h.assertTrue(Bosses2Tests.received(p, "trial.celestialascent.refuse.in_run"), "refused: already in a Trial");
        h.assertTrue(TrialStart.tryStart(q, other, null, Rush.STARS, AscensionTier.I, TrialTestKit.grid(TrialTestKit.K_START_REFUSALS), TrialTimings.FAST) == null,
                "no trial dimension");
        h.assertTrue(Bosses2Tests.received(q, "trial.celestialascent.refuse.dimension"), "refused: no dimension");
        h.setBlock(otherRel, net.minecraft.world.level.block.Blocks.AIR);
        h.succeed();
    }

    /** Decision D4: from tier III a splitter of each boss on top of the seals; the stacks kept as paid. */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_start_tier3", timeoutTicks = 100)
    public static void tierThreeCostsASplitterOfEachBoss(GameTestHelper h) {
        GlobalPos altar = TrialTestKit.altar(h);
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 5.5));
        TrialTestKit.unlock(p, Rush.STARS, 2);
        TrialTestKit.seals(p, 3);
        for (ResourceLocation b : Rush.STARS.bosses()) p.getInventory().add(AscensionItems.splitter(b, 1));
        TrialRun run = TrialTestKit.start(h, p, altar, Rush.STARS, AscensionTier.III, TrialTestKit.K_START_TIER3);
        h.assertTrue(run != null, "started at tier III");
        CoreTests.eq(h, AscensionTier.III, run.tier(), "the run's tier");
        CoreTests.eq(h, 0, AscensionAltar.seals(p), "the seals paid");
        for (ResourceLocation b : Rush.STARS.bosses()) CoreTests.eq(h, 0, AscensionAltar.splitters(p, b), b + "'s splitter paid");
        CoreTests.eq(h, 6, run.paid().stream().mapToInt(ItemStack::getCount).sum(), "three seals and three splitters kept as paid");
        h.succeed();
    }

    /** Decision D4: a creative starter pays nothing, and the run starts. */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_start_creative", timeoutTicks = 100)
    public static void creativeStarterPaysNothing(GameTestHelper h) {
        GlobalPos altar = TrialTestKit.altar(h);
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 5.5));
        TrialTestKit.unlock(p, Rush.STARS, 4);
        p.setGameMode(GameType.CREATIVE);
        TrialRun run = TrialTestKit.start(h, p, altar, Rush.STARS, AscensionTier.V, TrialTestKit.K_START_CREATIVE);
        h.assertTrue(run != null, "started at tier V with nothing in hand");
        CoreTests.eq(h, List.of(), run.paid(), "nothing paid");
        CoreTests.eq(h, AscensionTier.V, AscensionProgress.unlocked(p, Rush.STARS.bosses().get(0)), "tier V open at each");
        h.succeed();
    }
}

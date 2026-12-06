package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.ascension.AscensionItems;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.titans.Element;
import com.celestialascent.titans.Titans;
import com.celestialascent.trial.PendingItems;
import com.celestialascent.trial.Rush;
import com.celestialascent.trial.TrialRecords;
import com.celestialascent.trial.TrialRun;
import com.celestialascent.trial.TrialRuns;
import com.celestialascent.trial.TrialTimings;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.Set;
import java.util.UUID;

/** The Trial's saves (B2b decisions D15, D16, H): best times, owed items, the rituals' stakes, their NBT. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class TrialSaveTests {
    private TrialSaveTests() {}

    static final String SAVES = "b2b_saves";

    /** Whether two lists hold the same stacks (item, count, components), in order. */
    static boolean same(List<ItemStack> a, List<ItemStack> b) {
        if (a.size() != b.size()) return false;
        for (int i = 0; i < a.size(); i++) if (!ItemStack.matches(a.get(i), b.get(i))) return false;
        return true;
    }

    /** Decision D16: the best five per rush and tier, fastest first; a place 1 to 5 or 0; ties after the earlier; NBT; the format. */
    @GameTest(template = CoreTests.FLOOR, batch = SAVES)
    public static void recordsKeepTheBestFive(GameTestHelper h) {
        TrialRecords r = new TrialRecords();
        CoreTests.eq(h, 1, r.add(Rush.STARS, AscensionTier.II, 300, List.of("Ann")), "the first time is first");
        CoreTests.eq(h, 1, r.add(Rush.STARS, AscensionTier.II, 100, List.of("Bo", "Cy")), "a faster one goes first");
        CoreTests.eq(h, 2, r.add(Rush.STARS, AscensionTier.II, 200, List.of("Di")), "a middle one second");
        CoreTests.eq(h, 3, r.add(Rush.STARS, AscensionTier.II, 200, List.of("Ed")), "a tie comes after the earlier time");
        CoreTests.eq(h, List.of(100L, 200L, 200L, 300L), r.best(Rush.STARS, AscensionTier.II).stream().map(TrialRecords.Entry::ticks).toList(), "in order");
        CoreTests.eq(h, List.of("Di"), r.best(Rush.STARS, AscensionTier.II).get(1).names(), "the earlier tie keeps its place");
        CoreTests.eq(h, 5, r.add(Rush.STARS, AscensionTier.II, 400, List.of("Fa")), "fifth");
        CoreTests.eq(h, 0, r.add(Rush.STARS, AscensionTier.II, 500, List.of("Gu")), "slower than the fifth: not listed");
        CoreTests.eq(h, 2, r.add(Rush.STARS, AscensionTier.II, 150, List.of("Ha")), "a new second");
        CoreTests.eq(h, TrialRecords.KEEP, r.best(Rush.STARS, AscensionTier.II).size(), "five kept");
        CoreTests.eq(h, 300L, r.best(Rush.STARS, AscensionTier.II).get(4).ticks(), "the old fifth fell off");
        CoreTests.eq(h, List.of(), r.best(Rush.STARS, AscensionTier.III), "each tier its own list");
        CoreTests.eq(h, List.of(), r.best(Rush.TITANS, AscensionTier.II), "each rush its own list");
        CompoundTag saved = r.save(new CompoundTag(), h.getLevel().registryAccess());
        TrialRecords back = TrialRecords.load(saved, h.getLevel().registryAccess());
        CoreTests.eq(h, r.best(Rush.STARS, AscensionTier.II), back.best(Rush.STARS, AscensionTier.II), "a round trip");
        CoreTests.eq(h, List.of(), TrialRecords.load(new CompoundTag(), h.getLevel().registryAccess()).best(Rush.STARS, AscensionTier.II), "an empty save");
        CoreTests.eq(h, "12:34.5", TrialRecords.format(20 * 754 + 10), "minutes, seconds, tenths");
        CoreTests.eq(h, "0:05.0", TrialRecords.format(100), "five seconds");
        CoreTests.eq(h, "75:00.0", TrialRecords.format(20L * 4500), "past an hour in minutes");
        h.succeed();
    }

    /** Decision D15: owed stacks are kept per player, saved, and delivered once: into the inventory, the rest at the feet. */
    @GameTest(template = CoreTests.FLOOR, batch = SAVES)
    public static void pendingItemsOwedAndDelivered(GameTestHelper h) {
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 8.5));
        ResourceLocation frost = TrialTestKit.id("frost_titan");
        PendingItems pending = new PendingItems();
        List<ItemStack> paid = List.of(new ItemStack(AscensionItems.SEAL.get(), 3), AscensionItems.splitter(frost, 2));
        pending.add(p.getUUID(), paid);
        h.assertTrue(same(paid, pending.of(p.getUUID())), "owed as paid");
        CompoundTag saved = pending.save(new CompoundTag(), h.getLevel().registryAccess());
        PendingItems back = PendingItems.load(saved, h.getLevel().registryAccess());
        h.assertTrue(same(paid, back.of(p.getUUID())), "a round trip, components and all");
        h.assertTrue(back.deliver(p), "delivered");
        CoreTests.eq(h, 3, p.getInventory().countItem(AscensionItems.SEAL.get()), "the seals in the inventory");
        CoreTests.eq(h, 2, com.celestialascent.boss.ascension.AscensionAltar.splitters(p, frost), "the splitters in the inventory");
        h.assertTrue(Bosses2Tests.received(p, "trial.celestialascent.delivered"), "with a line saying so");
        CoreTests.eq(h, List.of(), back.of(p.getUUID()), "nothing owed after");
        h.assertFalse(back.deliver(p), "nothing to deliver twice");
        // A full inventory: the rest lands at the player's feet.
        for (int i = 0; i < 36; i++) p.getInventory().setItem(i, new ItemStack(Items.DIRT, 64));
        back.add(p.getUUID(), List.of(new ItemStack(AscensionItems.SEAL.get(), 1)));
        back.deliver(p);
        List<ItemEntity> dropped = h.getLevel().getEntitiesOfClass(ItemEntity.class, p.getBoundingBox().inflate(3),
                e -> e.getItem().is(AscensionItems.SEAL.get()));
        CoreTests.eq(h, 1, dropped.size(), "the seal dropped at the feet");
        dropped.forEach(ItemEntity::discard);
        h.succeed();
    }

    /** Decision H: a ritual's stake recorded at the payment, cleared at the spawn, refunded once; nothing for a creative payer. */
    @GameTest(template = CoreTests.FLOOR, batch = SAVES)
    public static void ritualStakesAreRefundedOnce(GameTestHelper h) {
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 8.5));
        ResourceLocation frost = TrialTestKit.id("frost_titan");
        ItemStack sigil = new ItemStack(Titans.SIGILS.get(Element.FROST).get());
        h.assertTrue(same(List.of(sigil), PendingItems.ritualCost(AscensionTier.I, frost, sigil)), "tier I: the offering only");
        h.assertTrue(same(List.of(new ItemStack(AscensionItems.SEAL.get()), AscensionItems.splitter(frost, 1), sigil),
                PendingItems.ritualCost(AscensionTier.III, frost, sigil)), "tier III: a seal, a splitter, the offering");
        PendingItems pending = new PendingItems();
        UUID done = pending.ritualPaid(p, PendingItems.ritualCost(AscensionTier.II, frost, sigil));
        h.assertTrue(done != null && pending.rituals().containsKey(done), "recorded at the payment");
        pending.ritualDone(done);
        h.assertTrue(pending.rituals().isEmpty(), "cleared as its boss spawns");
        UUID open = pending.ritualPaid(p, PendingItems.ritualCost(AscensionTier.II, frost, sigil));
        PendingItems back = PendingItems.load(pending.save(new CompoundTag(), h.getLevel().registryAccess()), h.getLevel().registryAccess());
        h.assertTrue(back.rituals().containsKey(open) && back.rituals().get(open).payer().equals(p.getUUID()), "a pending ritual is saved");
        CoreTests.eq(h, 1, back.refundRituals(), "one ritual refunded");
        h.assertTrue(same(List.of(new ItemStack(AscensionItems.SEAL.get()), sigil), back.of(p.getUUID())), "its stake owed to the payer");
        CoreTests.eq(h, 0, back.refundRituals(), "nothing refunded twice");
        p.setGameMode(GameType.CREATIVE);
        h.assertTrue(back.ritualPaid(p, PendingItems.ritualCost(AscensionTier.II, frost, sigil)) == null, "a creative payer paid nothing");
        h.succeed();
    }

    private static TrialRun run(GameTestHelper h, BlockPos altar, int slot, List<UUID> roster) {
        return new TrialRun(UUID.randomUUID(), GlobalPos.of(Level.OVERWORLD, altar), Level.OVERWORLD, slot, new BlockPos(slot * 2048, 101, 0),
                Rush.STARS, AscensionTier.III, TrialTimings.FAST, roster.get(0),
                List.of(new ItemStack(AscensionItems.SEAL.get(), 3), AscensionItems.splitter(TrialTestKit.id("sun_herald"), 1)), roster, 1005);
    }

    /** A run's every field survives its NBT (decision J); a run whose rush or ids cannot be read is dropped. */
    @GameTest(template = CoreTests.FLOOR, batch = SAVES)
    public static void trialRunRoundTrip(GameTestHelper h) {
        UUID a = UUID.randomUUID(), b = UUID.randomUUID(), boss = UUID.randomUUID();
        TrialRun run = run(h, new BlockPos(10, 64, -3), 2, List.of(a, b));
        CoreTests.eq(h, TrialRun.Phase.ARRIVING, run.phase(), "a new run arrives");
        CoreTests.eq(h, Set.of(a, b), run.active(), "every rostered player starts active");
        run.fighting(boss, 1005);
        run.died(1300);
        run.pausing(1610);
        run.nextBoss();
        run.leave(b);
        CompoundTag saved = run.save(h.getLevel().registryAccess());
        TrialRun back = TrialRun.load(saved, h.getLevel().registryAccess());
        h.assertTrue(back != null, "it loads");
        CoreTests.eq(h, run.id(), back.id(), "id");
        CoreTests.eq(h, run.altar(), back.altar(), "altar");
        CoreTests.eq(h, run.level(), back.level(), "level");
        CoreTests.eq(h, List.of(2, run.centre()), List.of(back.slot(), back.centre()), "slot and centre");
        CoreTests.eq(h, List.of(Rush.STARS, AscensionTier.III, TrialTimings.FAST), List.of(back.rush(), back.tier(), back.timings()), "rush, tier, timings");
        CoreTests.eq(h, a, back.starter(), "starter");
        h.assertTrue(same(run.paid(), back.paid()), "the stacks paid, components and all");
        CoreTests.eq(h, List.of(a, b), List.copyOf(back.roster()), "roster, in order");
        CoreTests.eq(h, Set.of(a), back.active(), "the active set");
        CoreTests.eq(h, List.of(1, TrialRun.Phase.PAUSE, 1610L), List.of(back.bossIndex(), back.phase(), back.deadline()), "boss index, phase, deadline");
        CoreTests.eq(h, List.of(1005L, 1300L, -1L), List.of(back.startTick(), back.deathTick(), back.timeTicks()), "start, death and time ticks");
        CoreTests.eq(h, null, back.bossId(), "no boss in a pause");
        CoreTests.eq(h, TrialTestKit.id("nebula_leviathan"), back.bossType(), "the second boss is next");
        run.fighting(boss, 1610);
        CoreTests.eq(h, boss, TrialRun.load(run.save(h.getLevel().registryAccess()), h.getLevel().registryAccess()).bossId(), "the boss fought");
        CompoundTag broken = run.save(h.getLevel().registryAccess());
        broken.putString("Rush", "nope");
        h.assertTrue(TrialRun.load(broken, h.getLevel().registryAccess()) == null, "an unknown rush: dropped");
        h.assertTrue(TrialRun.load(new CompoundTag(), h.getLevel().registryAccess()) == null, "no ids: dropped");
        h.succeed();
    }

    /** TrialRuns: runs by altar, slots (the lowest free), pending returns, NBT; a save from before B2b has no runs (spec §4). */
    @GameTest(template = CoreTests.FLOOR, batch = SAVES)
    public static void trialRunsRoundTripAndAnOldSave(GameTestHelper h) {
        UUID a = UUID.randomUUID(), b = UUID.randomUUID(), c = UUID.randomUUID();
        TrialRuns runs = new TrialRuns();
        CoreTests.eq(h, 0, runs.freeSlot(), "the first slot");
        TrialRun first = run(h, new BlockPos(0, 64, 0), runs.freeSlot(), List.of(a));
        runs.add(first);
        TrialRun second = run(h, new BlockPos(40, 64, 0), runs.freeSlot(), List.of(b));
        runs.add(second);
        CoreTests.eq(h, List.of(0, 1), List.of(first.slot(), second.slot()), "slots in order");
        CoreTests.eq(h, 2, runs.freeSlot(), "the next free slot");
        runs.setPendingReturn(c, first.altar());
        TrialRuns back = TrialRuns.load(runs.save(new CompoundTag(), h.getLevel().registryAccess()), h.getLevel().registryAccess());
        CoreTests.eq(h, 2, back.runs().size(), "both runs");
        h.assertTrue(back.at(first.altar()) != null && back.at(first.altar()).id().equals(first.id()), "a run by its altar");
        h.assertTrue(back.byId(second.id()) != null && back.byId(second.id()).altar().equals(second.altar()), "a run by its id");
        CoreTests.eq(h, second.id(), back.runOf(b).id(), "an active player's run");
        CoreTests.eq(h, null, back.runOf(c), "no run for a player in none");
        CoreTests.eq(h, first.altar(), back.pendingReturns().get(c), "the pending return");
        CoreTests.eq(h, first.altar(), back.takePendingReturn(c), "taken once");
        CoreTests.eq(h, null, back.takePendingReturn(c), "and gone");
        back.remove(back.at(first.altar()));
        CoreTests.eq(h, 0, back.freeSlot(), "a freed slot is reused");
        TrialRuns old = TrialRuns.load(new CompoundTag(), h.getLevel().registryAccess());
        h.assertTrue(old.runs().isEmpty() && old.pendingReturns().isEmpty(), "a save from before B2b: no runs, no returns");
        h.succeed();
    }
}

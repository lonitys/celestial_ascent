package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.ascension.AscensionAltar;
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
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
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

    /** Clears the store's dirty flag, so the next assertion sees what one change did. */
    static <T extends SavedData> T clean(T data) {
        data.setDirty(false);
        return data;
    }

    /** Decision D16: the best five per rush and tier, fastest first; a place 1 to 5 or 0; ties after the earlier; NBT; the format. */
    @GameTest(template = CoreTests.FLOOR, batch = SAVES)
    public static void recordsKeepTheBestFive(GameTestHelper h) {
        TrialRecords r = new TrialRecords();
        h.assertFalse(r.isDirty(), "a new store is clean");
        CoreTests.eq(h, 1, r.add(Rush.STARS, AscensionTier.II, 300, List.of("Ann")), "the first time is first");
        h.assertTrue(r.isDirty(), "a listed time marks the store dirty");
        CoreTests.eq(h, 1, clean(r).add(Rush.STARS, AscensionTier.II, 100, List.of("Bo", "Cy")), "a faster one goes first");
        h.assertTrue(r.isDirty(), "a faster time marks it dirty");
        CoreTests.eq(h, 2, clean(r).add(Rush.STARS, AscensionTier.II, 200, List.of("Di")), "a middle one second");
        h.assertTrue(r.isDirty(), "a middle time marks it dirty");
        CoreTests.eq(h, 3, clean(r).add(Rush.STARS, AscensionTier.II, 200, List.of("Ed")), "a tie comes after the earlier time");
        h.assertTrue(r.isDirty(), "a tie marks it dirty");
        CoreTests.eq(h, List.of(100L, 200L, 200L, 300L), r.best(Rush.STARS, AscensionTier.II).stream().map(TrialRecords.Entry::ticks).toList(), "in order");
        CoreTests.eq(h, List.of("Di"), r.best(Rush.STARS, AscensionTier.II).get(1).names(), "the earlier tie keeps its place");
        CoreTests.eq(h, 5, clean(r).add(Rush.STARS, AscensionTier.II, 400, List.of("Fa")), "fifth");
        h.assertTrue(r.isDirty(), "a fifth time marks it dirty");
        CoreTests.eq(h, 0, clean(r).add(Rush.STARS, AscensionTier.II, 500, List.of("Gu")), "slower than the fifth: not listed");
        h.assertFalse(r.isDirty(), "a time not listed leaves the store clean");
        CoreTests.eq(h, 2, clean(r).add(Rush.STARS, AscensionTier.II, 150, List.of("Ha")), "a new second");
        h.assertTrue(r.isDirty(), "a time pushing the fifth out marks it dirty");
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

    /**
     * A corrupt save keeps its good times: a list without a key, a negative time and an entry without a time (it would load
     * as 0 ticks and hold first place for good) are skipped, a time without names kept.
     */
    @GameTest(template = CoreTests.FLOOR, batch = SAVES)
    public static void recordsSkipCorruptEntries(GameTestHelper h) {
        ListTag stars = new ListTag();
        stars.add(time(300, "Ann"));
        stars.add(time(-5, "Neg"));
        CompoundTag nameless = new CompoundTag();
        nameless.putLong("Ticks", 200);
        stars.add(nameless);
        CompoundTag timeless = time(0, "Notime");
        timeless.remove("Ticks");
        stars.add(timeless);
        stars.add(time(100, "Bo", "Cy"));
        ListTag keyless = new ListTag();
        keyless.add(time(50, "Nokey"));
        ListTag titans = new ListTag();
        titans.add(time(400, "Di"));
        ListTag best = new ListTag();
        best.add(recordList(Rush.STARS.key() + "/" + AscensionTier.II.number, stars));
        best.add(recordList(null, keyless));
        best.add(recordList(Rush.TITANS.key() + "/" + AscensionTier.III.number, titans));
        CompoundTag tag = new CompoundTag();
        tag.put("Best", best);
        TrialRecords back = TrialRecords.load(tag, h.getLevel().registryAccess());
        CoreTests.eq(h, List.of(new TrialRecords.Entry(100, List.of("Bo", "Cy")), new TrialRecords.Entry(200, List.of()),
                new TrialRecords.Entry(300, List.of("Ann"))), back.best(Rush.STARS, AscensionTier.II),
                "the good times kept in order, the negative one and the one without a time skipped, the one without names kept without names");
        CoreTests.eq(h, List.of(new TrialRecords.Entry(400, List.of("Di"))), back.best(Rush.TITANS, AscensionTier.III), "the list after the bad one kept");
        CoreTests.eq(h, 2, back.save(new CompoundTag(), h.getLevel().registryAccess()).getList("Best", Tag.TAG_COMPOUND).size(),
                "the list without a key skipped");
        h.assertFalse(back.isDirty(), "a loaded store is clean");
        h.succeed();
    }

    private static CompoundTag time(long ticks, String... names) {
        CompoundTag t = new CompoundTag();
        t.putLong("Ticks", ticks);
        ListTag list = new ListTag();
        for (String n : names) list.add(StringTag.valueOf(n));
        t.put("Names", list);
        return t;
    }

    private static CompoundTag recordList(@org.jetbrains.annotations.Nullable String key, ListTag entries) {
        CompoundTag t = new CompoundTag();
        if (key != null) t.putString("Key", key);
        t.put("Entries", entries);
        return t;
    }

    /** Decision D15: owed stacks are kept per player, saved, and delivered once: into the inventory, the rest at the feet. */
    @GameTest(template = CoreTests.FLOOR, batch = SAVES)
    public static void pendingItemsOwedAndDelivered(GameTestHelper h) {
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 8.5));
        ResourceLocation frost = TrialTestKit.id("frost_titan");
        PendingItems pending = new PendingItems();
        h.assertFalse(pending.isDirty(), "a new store is clean");
        List<ItemStack> paid = List.of(new ItemStack(AscensionItems.SEAL.get(), 3), AscensionItems.splitter(frost, 2));
        pending.add(p.getUUID(), paid);
        h.assertTrue(pending.isDirty(), "owing marks the store dirty");
        h.assertTrue(same(paid, pending.of(p.getUUID())), "owed as paid");
        clean(pending).add(p.getUUID(), List.of(ItemStack.EMPTY));
        h.assertFalse(pending.isDirty(), "owing only empty stacks changes nothing");
        clean(pending).add(UUID.randomUUID(), List.of());
        h.assertFalse(pending.isDirty(), "owing nothing to a new player changes nothing");
        h.assertTrue(same(paid, pending.of(p.getUUID())), "still owed as paid");
        CompoundTag saved = pending.save(new CompoundTag(), h.getLevel().registryAccess());
        PendingItems back = PendingItems.load(saved, h.getLevel().registryAccess());
        h.assertTrue(same(paid, back.of(p.getUUID())), "a round trip, components and all");
        h.assertFalse(back.isDirty(), "a loaded store is clean");
        h.assertTrue(back.deliver(p), "delivered");
        h.assertTrue(back.isDirty(), "a delivery marks the store dirty");
        CoreTests.eq(h, 3, p.getInventory().countItem(AscensionItems.SEAL.get()), "the seals in the inventory");
        CoreTests.eq(h, 2, com.celestialascent.boss.ascension.AscensionAltar.splitters(p, frost), "the splitters in the inventory");
        h.assertTrue(Bosses2Tests.received(p, "trial.celestialascent.delivered"), "with a line saying so");
        CoreTests.eq(h, List.of(), back.of(p.getUUID()), "nothing owed after");
        h.assertFalse(clean(back).deliver(p), "nothing to deliver twice");
        h.assertFalse(back.isDirty(), "a delivery of nothing leaves the store clean");
        h.assertTrue(same(paid, clean(pending).take(p.getUUID())), "take hands over what is owed");
        h.assertTrue(pending.isDirty(), "a take marks the store dirty");
        CoreTests.eq(h, List.of(), clean(pending).take(p.getUUID()), "nothing to take twice");
        h.assertFalse(pending.isDirty(), "a take of nothing leaves the store clean");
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

    /** A dead player (on the death screen, their inventory lost with the respawn) gets nothing; once alive, the delivery works. */
    @GameTest(template = CoreTests.FLOOR, batch = SAVES)
    public static void pendingItemsWaitForTheLiving(GameTestHelper h) {
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 8.5));
        PendingItems pending = new PendingItems();
        List<ItemStack> owed = List.of(new ItemStack(AscensionItems.SEAL.get(), 2));
        pending.add(p.getUUID(), owed);
        p.setHealth(0);
        h.assertTrue(p.isDeadOrDying(), "the player is dead");
        h.assertFalse(clean(pending).deliver(p), "nothing delivered to a dead player");
        h.assertTrue(same(owed, pending.of(p.getUUID())), "still owed");
        h.assertFalse(pending.isDirty(), "the store unchanged");
        CoreTests.eq(h, 0, p.getInventory().countItem(AscensionItems.SEAL.get()), "nothing in the inventory");
        p.setHealth(p.getMaxHealth()); // as at the respawn
        h.assertTrue(pending.deliver(p), "delivered once the player lives");
        CoreTests.eq(h, 2, p.getInventory().countItem(AscensionItems.SEAL.get()), "the seals in the inventory");
        CoreTests.eq(h, List.of(), pending.of(p.getUUID()), "nothing owed after");
        h.succeed();
    }

    /** A corrupt save keeps its good entries: a bad player id, an unknown item, a ritual without an id or with nothing readable are skipped. */
    @GameTest(template = CoreTests.FLOOR, batch = SAVES)
    public static void pendingItemsSkipCorruptEntries(GameTestHelper h) {
        var registries = h.getLevel().registryAccess();
        UUID good = UUID.randomUUID(), payer = UUID.randomUUID(), ritual = UUID.randomUUID();
        ItemStack seal = new ItemStack(AscensionItems.SEAL.get(), 2);
        CompoundTag unknown = new CompoundTag();
        unknown.putString("id", "celestialascent:no_such_item");
        unknown.putInt("count", 1);
        ListTag owed = new ListTag();
        CompoundTag stringPlayer = stake(seal, registries);
        stringPlayer.putString("Player", "not a uuid");
        owed.add(stringPlayer);
        CompoundTag shortPlayer = stake(seal, registries);
        shortPlayer.put("Player", new IntArrayTag(new int[] {1, 2, 3}));
        owed.add(shortPlayer);
        CompoundTag goodPlayer = stake(seal, registries);
        goodPlayer.getList("Items", Tag.TAG_COMPOUND).add(0, unknown.copy());
        goodPlayer.putUUID("Player", good);
        owed.add(goodPlayer);
        ListTag rituals = new ListTag();
        CompoundTag noId = stake(seal, registries);
        noId.putUUID("Payer", payer);
        rituals.add(noId);
        CompoundTag unreadable = new CompoundTag();
        unreadable.putUUID("Id", UUID.randomUUID());
        unreadable.putUUID("Payer", payer);
        ListTag onlyUnknown = new ListTag();
        onlyUnknown.add(unknown.copy());
        unreadable.put("Items", onlyUnknown);
        rituals.add(unreadable);
        CompoundTag goodRitual = stake(seal, registries);
        goodRitual.getList("Items", Tag.TAG_COMPOUND).add(unknown.copy());
        goodRitual.putUUID("Id", ritual);
        goodRitual.putUUID("Payer", payer);
        rituals.add(goodRitual);
        CompoundTag tag = new CompoundTag();
        tag.put("Owed", owed);
        tag.put("Rituals", rituals);
        PendingItems back = PendingItems.load(tag, registries);
        h.assertTrue(same(List.of(seal), back.of(good)), "the good entry keeps its good stack, the unknown item skipped");
        CoreTests.eq(h, 1, back.save(new CompoundTag(), registries).getList("Owed", Tag.TAG_COMPOUND).size(), "the entries with a bad player id skipped");
        CoreTests.eq(h, Set.of(ritual), back.rituals().keySet(), "the ritual without an id and the one with nothing readable skipped");
        h.assertTrue(same(List.of(seal), back.rituals().get(ritual).items()), "the good ritual keeps its good stack");
        CoreTests.eq(h, payer, back.rituals().get(ritual).payer(), "and its payer");
        CoreTests.eq(h, 1, back.refundRituals(), "only the good stake is refunded");
        h.assertTrue(same(List.of(seal), back.of(payer)), "owed to its payer");
        h.succeed();
    }

    /** An entry's "Items" holding one saved stack. */
    private static CompoundTag stake(ItemStack stack, net.minecraft.core.HolderLookup.Provider registries) {
        CompoundTag t = new CompoundTag();
        ListTag items = new ListTag();
        items.add(stack.save(registries));
        t.put("Items", items);
        return t;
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
        h.assertTrue(pending.isDirty(), "a recorded stake marks the store dirty");
        h.assertTrue(clean(pending).ritualDone(done), "the stake was pending as its boss spawned");
        h.assertTrue(pending.rituals().isEmpty(), "cleared as its boss spawns");
        h.assertTrue(pending.isDirty(), "a cleared stake marks the store dirty");
        h.assertFalse(clean(pending).ritualDone(done), "a second spawn finds nothing pending");
        h.assertFalse(pending.ritualDone(null), "nor does a creative payer's summon");
        h.assertFalse(pending.isDirty(), "nothing cleared: the store clean");
        UUID open = pending.ritualPaid(p, PendingItems.ritualCost(AscensionTier.II, frost, sigil));
        PendingItems back = PendingItems.load(pending.save(new CompoundTag(), h.getLevel().registryAccess()), h.getLevel().registryAccess());
        h.assertTrue(back.rituals().containsKey(open) && back.rituals().get(open).payer().equals(p.getUUID()), "a pending ritual is saved");
        CoreTests.eq(h, 1, clean(back).refundRituals(), "one ritual refunded");
        h.assertTrue(back.isDirty(), "a refund marks the store dirty");
        h.assertTrue(same(List.of(new ItemStack(AscensionItems.SEAL.get()), sigil), back.of(p.getUUID())), "its stake owed to the payer");
        CoreTests.eq(h, 0, clean(back).refundRituals(), "nothing refunded twice");
        h.assertFalse(back.isDirty(), "nothing refunded: the store clean");
        h.assertFalse(back.ritualDone(open), "a late spawn after the refund: its stake was no longer pending");
        p.setGameMode(GameType.CREATIVE);
        h.assertTrue(clean(back).ritualPaid(p, PendingItems.ritualCost(AscensionTier.II, frost, sigil)) == null, "a creative payer paid nothing");
        h.assertFalse(back.isDirty(), "nothing recorded: the store clean");
        h.succeed();
    }

    /**
     * Decision H: a tier IV stake is what a tier IV summon takes. A player holds exactly the cost (a seal, two splitters of
     * the boss) and the offering; {@link AscensionAltar#pay} takes the cost and leaves the offering, which the site takes
     * itself. What it took, then the offering, is {@link PendingItems#ritualCost}'s stake, stack by stack (item, count,
     * splitter boss), so a refund gives back what was paid.
     */
    @GameTest(template = CoreTests.FLOOR, batch = SAVES)
    public static void tierFourStakeIsWhatTheSummonTakes(GameTestHelper h) {
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 8.5));
        ResourceLocation frost = TrialTestKit.id("frost_titan");
        ItemStack sigil = new ItemStack(Titans.SIGILS.get(Element.FROST).get());
        Inventory inv = p.getInventory();
        inv.clearContent();
        inv.selected = 0;
        inv.setItem(0, sigil.copy()); // the offering in the main hand, as at the shrine
        inv.setItem(1, new ItemStack(AscensionItems.SEAL.get(), AscensionTier.IV.seals()));
        inv.setItem(2, AscensionItems.splitter(frost, AscensionTier.IV.splitters()));
        CoreTests.eq(h, 1, AscensionAltar.seals(p), "tier IV costs one seal");
        CoreTests.eq(h, 2, AscensionAltar.splitters(p, frost), "and two splitters of the boss");
        h.assertTrue(AscensionAltar.canPay(p, frost, AscensionTier.IV), "the player holds exactly the tier IV cost");
        List<ItemStack> before = new ArrayList<>();
        for (int i = 0; i < inv.getContainerSize(); i++) before.add(inv.getItem(i).copy());
        AscensionAltar.pay(p, frost, AscensionTier.IV);
        List<ItemStack> taken = new ArrayList<>();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack was = before.get(i), now = inv.getItem(i);
            if (was.isEmpty()) continue;
            int gone = now.isEmpty() ? was.getCount() : ItemStack.isSameItemSameComponents(was, now) ? was.getCount() - now.getCount() : was.getCount();
            if (gone > 0) taken.add(was.copyWithCount(gone));
        }
        h.assertTrue(ItemStack.matches(sigil, p.getMainHandItem()), "the offering is left for the site to take");
        CoreTests.eq(h, 0, AscensionAltar.seals(p) + AscensionAltar.splitters(p, frost), "nothing of the cost is left");
        taken.add(sigil.copy()); // what the site takes itself
        List<ItemStack> stake = PendingItems.ritualCost(AscensionTier.IV, frost, sigil);
        CoreTests.eq(h, taken.size(), stake.size(), "as many stacks staked as were taken: " + stake + " for " + taken);
        for (int i = 0; i < stake.size(); i++) {
            ItemStack s = stake.get(i), t = taken.get(i);
            CoreTests.eq(h, t.getItem(), s.getItem(), "stack " + i + ": the item");
            CoreTests.eq(h, t.getCount(), s.getCount(), "stack " + i + ": the count");
            CoreTests.eq(h, AscensionItems.bossOf(t), AscensionItems.bossOf(s), "stack " + i + ": the splitter's boss");
        }
        h.assertTrue(same(taken, stake), "the stake matches what was taken, components and all");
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
        run.spawned(1005); // its join went through: the clock starts (Task 17 fix: not at fighting, which a refused join also calls)
        run.seen(1290);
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
        CoreTests.eq(h, 1290L, back.lastSeen(), "the tick the boss was last found");
        CoreTests.eq(h, null, back.bossId(), "no boss in a pause");
        CoreTests.eq(h, TrialTestKit.id("nebula_leviathan"), back.bossType(), "the second boss is next");
        run.fighting(boss, 1610);
        CoreTests.eq(h, boss, TrialRun.load(run.save(h.getLevel().registryAccess()), h.getLevel().registryAccess()).bossId(), "the boss fought");
        run.won(2500, 3100);
        TrialRun won = TrialRun.load(run.save(h.getLevel().registryAccess()), h.getLevel().registryAccess());
        CoreTests.eq(h, List.of(TrialRun.Phase.RETURNING, 3100L, 2500L, 1610L, 1005L), List.of(won.phase(), won.deadline(), won.timeTicks(),
                won.lastSeen(), won.startTick()), "a won run: returning until its deadline, its time, last seen, its start");
        CoreTests.eq(h, null, won.bossId(), "no boss while returning");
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
        h.assertTrue(runs.add(first), "the first run added");
        TrialRun second = run(h, new BlockPos(40, 64, 0), runs.freeSlot(), List.of(b));
        h.assertTrue(runs.add(second), "the second run, at another altar, added");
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

    /** A run as cheap as it gets (no stacks, one player, no level needed), for the slot and altar tests. */
    private static TrialRun cheap(BlockPos altar, int slot) {
        UUID p = UUID.randomUUID();
        return new TrialRun(UUID.randomUUID(), GlobalPos.of(Level.OVERWORLD, altar), Level.OVERWORLD, slot, BlockPos.ZERO, Rush.STARS,
                AscensionTier.I, TrialTimings.FAST, p, List.of(), List.of(p), 0);
    }

    /** Asserts that {@code change} alone marks {@code runs} dirty. */
    private static void marks(GameTestHelper h, TrialRuns runs, String what, Runnable change) {
        clean(runs);
        change.run();
        h.assertTrue(runs.isDirty(), what + " marks the runs dirty");
    }

    /**
     * Task 5 fix: every change of a run marks its TrialRuns dirty by itself (a forgotten setDirty in the flow would let a
     * stop or crash restore a stale phase, boss index or active set), for a run added and a run loaded; a removed run
     * marks nothing.
     */
    @GameTest(template = CoreTests.FLOOR, batch = SAVES)
    public static void runChangesMarkTheirSavedData(GameTestHelper h) {
        var registries = h.getLevel().registryAccess();
        UUID a = UUID.randomUUID(), b = UUID.randomUUID(), boss = UUID.randomUUID();
        TrialRuns runs = new TrialRuns();
        TrialRun run = run(h, new BlockPos(0, 64, 0), 0, List.of(a, b));
        h.assertTrue(runs.add(run), "added");
        marks(h, runs, "fighting", () -> run.fighting(boss, 1005));
        marks(h, runs, "spawned", () -> run.spawned(1005));
        marks(h, runs, "seen", () -> run.seen(1100));
        marks(h, runs, "died", () -> run.died(1300));
        marks(h, runs, "holdWinners", () -> run.holdWinners(id -> true));
        marks(h, runs, "pausing", () -> run.pausing(1610));
        marks(h, runs, "nextBoss", run::nextBoss);
        marks(h, runs, "confirmGiveUp", () -> run.confirmGiveUp(b, 1620));
        marks(h, runs, "leave", () -> run.leave(b));
        marks(h, runs, "won", () -> run.won(3000, 3600));
        TrialRuns back = TrialRuns.load(runs.save(new CompoundTag(), registries), registries);
        h.assertFalse(back.isDirty(), "a loaded store is clean");
        TrialRun loaded = back.at(run.altar());
        marks(h, back, "a loaded run's change", () -> loaded.leave(a));
        runs.remove(run);
        clean(runs);
        run.leave(a);
        h.assertFalse(runs.isDirty(), "a removed run's change marks nothing");
        h.succeed();
    }

    /** Task 5 fix: add never overwrites the run at an altar (false, nothing added, the refused run not wired); another altar adds. */
    @GameTest(template = CoreTests.FLOOR, batch = SAVES)
    public static void addNeverOverwritesARun(GameTestHelper h) {
        TrialRuns runs = new TrialRuns();
        TrialRun first = cheap(new BlockPos(5, 64, 5), 0);
        h.assertTrue(runs.add(first), "the first run at the altar is added");
        h.assertTrue(runs.isDirty(), "an added run marks the runs dirty");
        TrialRun rival = cheap(new BlockPos(5, 64, 5), 1);
        h.assertFalse(clean(runs).add(rival), "a second run at the same altar is refused");
        h.assertFalse(runs.isDirty(), "a refused add changes nothing");
        h.assertTrue(runs.at(first.altar()) == first, "the first run keeps its altar");
        CoreTests.eq(h, List.of(first.id()), runs.runs().stream().map(TrialRun::id).toList(), "nothing added");
        rival.nextBoss();
        h.assertFalse(runs.isDirty(), "the refused run's changes mark nothing");
        runs.remove(rival);
        h.assertTrue(runs.at(first.altar()) == first, "removing the refused run leaves the first");
        h.assertTrue(runs.add(cheap(new BlockPos(6, 64, 5), 1)), "another altar takes a run of its own");
        CoreTests.eq(h, 2, runs.runs().size(), "two runs");
        h.succeed();
    }

    /** Task 5 fix: freeSlot is the lowest slot no run holds (a middle gap first) and reserves nothing; -1 with every slot taken. */
    @GameTest(template = CoreTests.FLOOR, batch = SAVES)
    public static void freeSlotFillsGapsFirstAndRunsOut(GameTestHelper h) {
        TrialRuns runs = new TrialRuns();
        for (int s : new int[] {0, 1, 3}) runs.add(cheap(new BlockPos(s, 64, 0), s));
        CoreTests.eq(h, 2, runs.freeSlot(), "the middle gap first");
        CoreTests.eq(h, 2, runs.freeSlot(), "asking again: freeSlot reserves nothing, only add takes the slot");
        h.assertTrue(runs.add(cheap(new BlockPos(2, 64, 0), runs.freeSlot())), "the gap's run added");
        CoreTests.eq(h, 4, runs.freeSlot(), "the gap filled: past the last");
        TrialRuns full = new TrialRuns();
        for (int s = 0; s < TrialRuns.SLOTS; s++) full.add(cheap(new BlockPos(s, 64, 0), s));
        CoreTests.eq(h, TrialRuns.SLOTS, full.runs().size(), "a run in every slot");
        CoreTests.eq(h, -1, full.freeSlot(), "every slot taken: none free");
        h.succeed();
    }

    /**
     * Task 5 fix: a saved run with a slot off the grid or without a level is dropped; an active player not on the roster
     * is dropped; of two runs saved at one altar the first is kept.
     */
    @GameTest(template = CoreTests.FLOOR, batch = SAVES)
    public static void loadDropsInvalidRuns(GameTestHelper h) {
        var registries = h.getLevel().registryAccess();
        UUID a = UUID.randomUUID(), b = UUID.randomUUID(), stranger = UUID.randomUUID();
        TrialRun run = run(h, new BlockPos(1, 64, 1), 7, List.of(a, b));
        CompoundTag good = run.save(registries);
        h.assertTrue(TrialRun.load(good, registries) != null, "the run as saved loads");
        for (int slot : new int[] {-1, TrialRuns.SLOTS, TrialRuns.SLOTS + 5}) {
            CompoundTag t = good.copy();
            t.putInt("Slot", slot);
            h.assertTrue(TrialRun.load(t, registries) == null, "slot " + slot + " is off the grid: dropped");
        }
        CompoundTag last = good.copy();
        last.putInt("Slot", TrialRuns.SLOTS - 1);
        h.assertTrue(TrialRun.load(last, registries) != null, "the last slot is on the grid");
        CompoundTag noLevel = good.copy();
        noLevel.remove("Level");
        h.assertTrue(TrialRun.load(noLevel, registries) == null, "no level: dropped");
        CompoundTag emptyLevel = good.copy();
        emptyLevel.putString("Level", "");
        h.assertTrue(TrialRun.load(emptyLevel, registries) == null, "an empty level key: dropped");
        CompoundTag strangers = good.copy();
        ListTag active = new ListTag();
        active.add(NbtUtils.createUUID(b));
        active.add(NbtUtils.createUUID(stranger));
        strangers.put("Active", active);
        CoreTests.eq(h, Set.of(b), TrialRun.load(strangers, registries).active(), "an active player not on the roster is dropped");
        ListTag both = new ListTag();
        both.add(good.copy());
        both.add(run(h, new BlockPos(1, 64, 1), 8, List.of(stranger)).save(registries));
        CompoundTag tag = new CompoundTag();
        tag.put("Runs", both);
        TrialRuns back = TrialRuns.load(tag, registries);
        CoreTests.eq(h, 1, back.runs().size(), "one run per altar");
        CoreTests.eq(h, run.id(), back.at(run.altar()).id(), "the first saved is kept");
        CoreTests.eq(h, null, back.runOf(stranger), "the second is dropped");
        h.succeed();
    }
}

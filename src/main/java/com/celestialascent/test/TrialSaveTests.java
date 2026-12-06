package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.ascension.AscensionItems;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.titans.Element;
import com.celestialascent.titans.Titans;
import com.celestialascent.trial.PendingItems;
import com.celestialascent.trial.Rush;
import com.celestialascent.trial.TrialRecords;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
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
}

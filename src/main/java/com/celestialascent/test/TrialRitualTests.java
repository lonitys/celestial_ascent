package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.abyss.Abyss;
import com.celestialascent.abyss.AbyssItems;
import com.celestialascent.abyss.VoidSovereign;
import com.celestialascent.boss.SummonAltarBlock;
import com.celestialascent.boss.ascension.AscensionAltar;
import com.celestialascent.boss.ascension.AscensionItems;
import com.celestialascent.boss.ascension.AscensionProgress;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.core.FacingBlock;
import com.celestialascent.empire.Empire;
import com.celestialascent.empire.EnderColossus;
import com.celestialascent.stars.AstralSeraph;
import com.celestialascent.stars.Stars;
import com.celestialascent.titans.AltarBlock;
import com.celestialascent.titans.Element;
import com.celestialascent.titans.FrostTitan;
import com.celestialascent.titans.Titans;
import com.celestialascent.trial.PendingItems;
import com.celestialascent.trial.TrialEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * The summoning rituals' stakes (B2b decision H): kept from the payment to the spawn, refunded if a stop or a crash comes
 * between. Every check runs in {@link AscensionAltarTests#afterTheBoss}, after the boss came and was discarded: a check
 * failing earlier would leave the scheduled boss to arrive after the test, in later batches. So each test only captures
 * values between the click and the boss; a step there that could throw goes through {@link #beforeTheBoss}. Each test has
 * a batch of its own: a boss is looked for 32 blocks round its site, where a neighbouring test's boss could stand.
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class TrialRitualTests {
    private TrialRitualTests() {}

    /** The shrine altar's place in the titan tests (helper coordinates). */
    static final BlockPos FROST_ALTAR = new BlockPos(8, 2, 4);

    /** This payer's pending rituals' stakes. */
    static List<List<ItemStack>> stakes(MinecraftServer server, ServerPlayer p) {
        return PendingItems.get(server).rituals().values().stream().filter(r -> r.payer().equals(p.getUUID())).map(PendingItems.Ritual::items).toList();
    }

    /**
     * The payer's pending stakes and what is owed to them go with the test (final fix), passed or failed: a stake a failed
     * test left pending would be refunded at a later test's stop or start.
     */
    static void stakesGoWithTheTest(GameTestHelper h, ServerPlayer p) {
        MinecraftServer server = h.getLevel().getServer();
        TrialTestKit.afterTest(h, () -> {
            PendingItems pending = PendingItems.get(server);
            List.copyOf(pending.rituals().entrySet()).forEach(r -> {
                if (r.getValue().payer().equals(p.getUUID())) pending.ritualDone(r.getKey());
            });
            pending.take(p.getUUID());
        });
    }

    /** The seal and the Frost sigil, a tier II titan summon's stake. */
    static List<ItemStack> frostStake() {
        return List.of(new ItemStack(AscensionItems.SEAL.get()), new ItemStack(Titans.SIGILS.get(Element.FROST).get()));
    }

    /**
     * Runs a step between the click and the boss. What it throws is kept and thrown again by the returned check, which the
     * test runs first among its checks, after the boss came and was discarded: a test that failed at once would leave the
     * scheduled boss to arrive after it.
     */
    static Runnable beforeTheBoss(Runnable step) {
        try {
            step.run();
            return () -> {};
        } catch (RuntimeException e) {
            return () -> {
                throw e;
            };
        }
    }

    /**
     * A shrine altar at {@link #FROST_ALTAR} and a player who summons the Frost Titan there at tier II (seal and sigil in
     * hand), in creative mode if {@code creative}.
     */
    static ServerPlayer summonFrost(GameTestHelper h, boolean creative) {
        BlockPos abs = h.absolutePos(FROST_ALTAR);
        h.setBlock(FROST_ALTAR, Titans.ALTARS.get(Element.FROST).get());
        TrialTestKit.afterTest(h, () -> h.setBlock(FROST_ALTAR, Blocks.AIR)); // the titan: afterTheBoss discards it
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 1.5));
        stakesGoWithTheTest(h, p);
        if (creative) p.setGameMode(GameType.CREATIVE);
        AscensionProgress.set(p, AscensionAltarTests.FROST, 1);
        ((AltarBlock.AltarBlockEntity) h.getLevel().getBlockEntity(abs)).tierSelections().set(p.getUUID(), 2);
        ItemStack sigil = new ItemStack(Titans.SIGILS.get(Element.FROST).get());
        p.setItemInHand(InteractionHand.MAIN_HAND, sigil);
        p.getInventory().add(new ItemStack(AscensionItems.SEAL.get()));
        h.getLevel().getBlockState(abs).useItemOn(sigil, h.getLevel(), p, InteractionHand.MAIN_HAND, AscensionAltarTests.hit(abs));
        return p;
    }

    /** Where a titan test's titan comes. */
    static AABB aroundFrost(GameTestHelper h) {
        return new AABB(h.absolutePos(FROST_ALTAR)).inflate(32);
    }

    /** Decision H: the stake (the seal and the sigil) is recorded at the payment and spent as the titan comes, not owed. */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_ritual_titan", timeoutTicks = 160)
    public static void titanRitualStakeClearedAtTheSpawn(GameTestHelper h) {
        MinecraftServer server = h.getLevel().getServer();
        ServerPlayer p = summonFrost(h, false);
        int seals = AscensionAltar.seals(p);
        List<List<ItemStack>> stake = stakes(server, p);
        AscensionAltarTests.afterTheBoss(h, FrostTitan.class, aroundFrost(h), "the titan came", titan -> {
            CoreTests.eq(h, 0, seals, "the seal paid");
            CoreTests.eq(h, 1, stake.size(), "one pending ritual");
            h.assertTrue(TrialSaveTests.same(frostStake(), stake.get(0)), "its stake: the seal and the sigil");
            CoreTests.eq(h, List.of(), stakes(server, p), "its stake is spent");
            CoreTests.eq(h, List.of(), PendingItems.get(server).of(p.getUUID()), "and owes nothing");
            CoreTests.eq(h, AscensionTier.II, titan.ascensionTier(), "the titan at the tier paid");
        });
    }

    /**
     * Decision H: a stop between the payment and the spawn makes the stake owed to the payer (delivered at the next login),
     * and only once: the late spawn (the test server goes on, where a stopped one drops its Scheduler) takes nothing back
     * and adds nothing, a start after it finds nothing more. A ritual still pending at a start (a crash skipped the stop)
     * is owed the same way, once. Only the stop must come before the boss; the login and the starts run among the checks.
     * Everything between the click and {@link AscensionAltarTests#afterTheBoss} (the cleanup, the captures, the stop) runs
     * in one {@link #beforeTheBoss}, so nothing there can throw before the titan's discard is registered.
     */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_ritual_refund", timeoutTicks = 160)
    public static void stopBeforeTheSpawnRefundsTheStake(GameTestHelper h) {
        MinecraftServer server = h.getLevel().getServer();
        ServerPlayer p = summonFrost(h, false);
        List<List<ItemStack>> paid = new ArrayList<>(), afterStop = new ArrayList<>();
        List<ItemStack> owed = new ArrayList<>();
        Runnable beforeBoss = beforeTheBoss(() -> {
            TrialTestKit.afterTest(h, () -> PendingItems.get(server).take(p.getUUID()));
            paid.addAll(stakes(server, p));
            TrialEvents.stopping(server); // what ServerStoppingEvent runs
            afterStop.addAll(stakes(server, p));
            owed.addAll(PendingItems.get(server).of(p.getUUID()));
        });
        AscensionAltarTests.afterTheBoss(h, FrostTitan.class, aroundFrost(h), "the titan came (the game server goes on here)", titan -> {
            beforeBoss.run();
            CoreTests.eq(h, 1, paid.size(), "a pending ritual before the stop");
            CoreTests.eq(h, List.of(), afterStop, "no pending ritual after the stop");
            h.assertTrue(TrialSaveTests.same(frostStake(), owed), "the stake owed to the payer");
            h.assertTrue(TrialSaveTests.same(frostStake(), PendingItems.get(server).of(p.getUUID())), "owed once: the late spawn changed nothing");
            TrialEvents.welcome(p); // the next login
            CoreTests.eq(h, 1, AscensionAltar.seals(p), "the seal back at the login");
            CoreTests.eq(h, 1, p.getInventory().countItem(Titans.SIGILS.get(Element.FROST).get()), "the sigil back");
            CoreTests.eq(h, List.of(), PendingItems.get(server).of(p.getUUID()), "nothing owed after the delivery");
            UUID crashed = PendingItems.get(server).ritualPaid(p, List.of(new ItemStack(AscensionItems.SEAL.get()))); // paid, then a crash
            TrialEvents.started(server); // what ServerStartedEvent runs
            h.assertFalse(PendingItems.get(server).rituals().containsKey(crashed), "a ritual found at a start is no longer pending");
            List<ItemStack> seal = List.of(new ItemStack(AscensionItems.SEAL.get()));
            h.assertTrue(TrialSaveTests.same(seal, PendingItems.get(server).of(p.getUUID())), "and is owed to its payer (a crash), the refunded stake not again");
            TrialEvents.started(server);
            h.assertTrue(TrialSaveTests.same(seal, PendingItems.get(server).of(p.getUUID())), "a second start owes nothing more");
        });
    }

    /** A creative payer pays nothing, so no stake is recorded (decision H); the titan comes all the same. */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_ritual_creative", timeoutTicks = 160)
    public static void creativeSummonRecordsNoStake(GameTestHelper h) {
        MinecraftServer server = h.getLevel().getServer();
        ServerPlayer p = summonFrost(h, true);
        List<List<ItemStack>> stake = stakes(server, p);
        int seals = AscensionAltar.seals(p), sigils = p.getMainHandItem().getCount();
        AscensionAltarTests.afterTheBoss(h, FrostTitan.class, aroundFrost(h), "the titan came for a creative player", titan -> {
            CoreTests.eq(h, List.of(), stake, "no stake: nothing was paid");
            CoreTests.eq(h, 1, seals, "the seal kept");
            CoreTests.eq(h, 1, sigils, "the sigil kept");
            CoreTests.eq(h, AscensionTier.II, titan.ascensionTier(), "at the tier chosen");
            CoreTests.eq(h, List.of(), PendingItems.get(server).of(p.getUUID()), "nothing owed");
        });
    }

    /** Decision H at a celestial altar (a SummonAltarBlock): the Seraph's stake (a seal and its Stardust) recorded and spent as it comes. */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_ritual_stars", timeoutTicks = 160)
    public static void celestialAltarStakeClearedAtTheSpawn(GameTestHelper h) {
        MinecraftServer server = h.getLevel().getServer();
        BlockPos rel = new BlockPos(8, 2, 3), abs = h.absolutePos(rel);
        h.setBlock(rel, Stars.SERAPH_ALTAR.get());
        TrialTestKit.afterTest(h, () -> h.setBlock(rel, Blocks.AIR));
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 1.5));
        stakesGoWithTheTest(h, p);
        AscensionProgress.set(p, TrialTestKit.id("astral_seraph"), 1);
        ((SummonAltarBlock.AltarEntity) h.getLevel().getBlockEntity(abs)).tierSelections().set(p.getUUID(), 2);
        ItemStack dust = new ItemStack(Stars.STARDUST.get(), 16);
        p.setItemInHand(InteractionHand.MAIN_HAND, dust);
        p.getInventory().add(new ItemStack(AscensionItems.SEAL.get()));
        h.getLevel().getBlockState(abs).useItemOn(dust, h.getLevel(), p, InteractionHand.MAIN_HAND, AscensionAltarTests.hit(abs));
        List<List<ItemStack>> stake = stakes(server, p);
        AscensionAltarTests.afterTheBoss(h, AstralSeraph.class, new AABB(abs).inflate(32), "the Seraph came", boss -> {
            CoreTests.eq(h, 1, stake.size(), "one pending ritual");
            h.assertTrue(TrialSaveTests.same(List.of(new ItemStack(AscensionItems.SEAL.get()), new ItemStack(Stars.STARDUST.get(), 16)), stake.get(0)),
                    "its stake: the seal and the Stardust");
            CoreTests.eq(h, List.of(), stakes(server, p), "its stake is spent");
        });
    }

    /** Decision H: the throne's stake (the heart, tier I) recorded and cleared as the Colossus wakes. */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_ritual_throne", timeoutTicks = 160)
    public static void throneRitualStakeClearedAtTheSpawn(GameTestHelper h) {
        MinecraftServer server = h.getLevel().getServer();
        BlockPos rel = new BlockPos(8, 2, 3), abs = h.absolutePos(rel);
        h.setBlock(rel, Empire.THRONE.get().defaultBlockState().setValue(FacingBlock.FACING, Direction.SOUTH));
        TrialTestKit.afterTest(h, () -> h.setBlock(rel, Blocks.AIR));
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 1.5));
        stakesGoWithTheTest(h, p);
        ItemStack heart = new ItemStack(Empire.DRAGON_HEART.get());
        p.setItemInHand(InteractionHand.MAIN_HAND, heart);
        h.getLevel().getBlockState(abs).useItemOn(heart, h.getLevel(), p, InteractionHand.MAIN_HAND, AscensionAltarTests.hit(abs));
        List<List<ItemStack>> stake = stakes(server, p);
        AscensionAltarTests.afterTheBoss(h, EnderColossus.class, new AABB(abs).inflate(32), "the Colossus woke", boss -> {
            CoreTests.eq(h, 1, stake.size(), "one pending ritual");
            h.assertTrue(TrialSaveTests.same(List.of(new ItemStack(Empire.DRAGON_HEART.get())), stake.get(0)), "the heart is the stake");
            CoreTests.eq(h, List.of(), stakes(server, p), "its stake is spent");
        });
    }

    /** Decision H at the Abyssal Beacon: its stake (the seal, and the beacon with its tier) recorded and spent as the Sovereign wakes. */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_ritual_beacon", timeoutTicks = 200)
    public static void beaconStakeClearedAtTheSpawn(GameTestHelper h) {
        MinecraftServer server = h.getLevel().getServer();
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 8.5));
        stakesGoWithTheTest(h, p);
        AscensionProgress.set(p, TrialTestKit.id("void_sovereign"), 1);
        ItemStack beacon = new ItemStack(Abyss.ABYSSAL_BEACON.get());
        beacon.set(AscensionItems.TIER.get(), 2);
        p.setItemInHand(InteractionHand.MAIN_HAND, beacon);
        p.getInventory().add(new ItemStack(AscensionItems.SEAL.get()));
        AABB around = new AABB(p.blockPosition()).inflate(128);
        AbyssItems.AbyssalBeacon.summon(h.getLevel(), p, InteractionHand.MAIN_HAND, beacon); // its summon path, as B2a's beacon test calls it
        List<List<ItemStack>> stake = stakes(server, p);
        AscensionAltarTests.afterTheBoss(h, VoidSovereign.class, around, "the Sovereign woke", boss -> {
            CoreTests.eq(h, 1, stake.size(), "one pending ritual");
            CoreTests.eq(h, 2, stake.get(0).size(), "its stake: the seal and the beacon");
            h.assertTrue(stake.get(0).get(0).is(AscensionItems.SEAL.get()) && stake.get(0).get(0).getCount() == 1, "the seal");
            ItemStack kept = stake.get(0).get(1);
            h.assertTrue(kept.is(Abyss.ABYSSAL_BEACON.get()) && kept.getCount() == 1 && Integer.valueOf(2).equals(kept.get(AscensionItems.TIER.get())),
                    "the beacon with its tier");
            CoreTests.eq(h, List.of(), stakes(server, p), "its stake is spent");
        });
    }

    /** The area where an Ender Colossus may not join the level while set (as another mod's join listener refuses one), or null. */
    private static volatile AABB refuseColossusIn;
    /** How many Colossus joins the listener refused in that area (final fix: the test waits for the spawn's attempt). */
    private static final AtomicInteger colossusRefused = new AtomicInteger();
    private static boolean joinHooked;

    private static void refuseColossusJoinIn(AABB area) {
        if (!joinHooked) {
            joinHooked = true;
            NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, false, EntityJoinLevelEvent.class, e -> {
                AABB in = refuseColossusIn;
                if (in != null && e.getEntity() instanceof EnderColossus && in.contains(e.getEntity().position())) {
                    e.setCanceled(true);
                    colossusRefused.incrementAndGet();
                }
            });
        }
        colossusRefused.set(0);
        refuseColossusIn = area;
    }

    /**
     * Decision H: the stake is spent only when the boss is in the level. A spawn whose join is refused (addFreshEntity
     * false) leaves it pending, so a stop or a start still refunds it. The checks wait for the refused join (final fix:
     * before the throne's spawn was tried, the stake is pending anyway, and the test passed on nothing).
     */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_ritual_join", timeoutTicks = 160)
    public static void refusedSpawnKeepsTheStake(GameTestHelper h) {
        MinecraftServer server = h.getLevel().getServer();
        BlockPos rel = new BlockPos(8, 2, 3), abs = h.absolutePos(rel);
        AABB around = new AABB(abs).inflate(32);
        h.setBlock(rel, Empire.THRONE.get().defaultBlockState().setValue(FacingBlock.FACING, Direction.SOUTH));
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 1.5));
        TrialTestKit.afterTest(h, () -> {
            refuseColossusIn = null;
            h.setBlock(rel, Blocks.AIR);
            for (EnderColossus c : h.getLevel().getEntitiesOfClass(EnderColossus.class, around)) c.discard(); // one that joined all the same
        });
        stakesGoWithTheTest(h, p); // the stake kept: it goes with the test
        refuseColossusJoinIn(around);
        ItemStack heart = new ItemStack(Empire.DRAGON_HEART.get());
        p.setItemInHand(InteractionHand.MAIN_HAND, heart);
        h.getLevel().getBlockState(abs).useItemOn(heart, h.getLevel(), p, InteractionHand.MAIN_HAND, AscensionAltarTests.hit(abs));
        List<List<ItemStack>> stake = stakes(server, p);
        h.succeedWhen(() -> { // once the throne's spawn (60 ticks on) was tried and refused
            List<EnderColossus> came = h.getLevel().getEntitiesOfClass(EnderColossus.class, around);
            for (EnderColossus c : came) c.discard(); // before any check: one that joined all the same is not left behind
            h.assertTrue(came.isEmpty(), "the Colossus's join was refused");
            h.assertTrue(colossusRefused.get() > 0, "the throne tried to spawn the Colossus");
            refuseColossusIn = null;
            CoreTests.eq(h, 1, stake.size(), "the stake recorded at the payment");
            List<List<ItemStack>> now = stakes(server, p);
            h.assertTrue(now.size() == 1 && TrialSaveTests.same(List.of(new ItemStack(Empire.DRAGON_HEART.get())), now.get(0)),
                    "still pending after the failed spawn (refundable): " + now);
        });
    }
}

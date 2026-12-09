package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.ascendant.Ascendant;
import com.celestialascent.ascendant.FirstAscendant;
import com.celestialascent.boss.ascension.AscensionAltar;
import com.celestialascent.boss.ascension.AscensionItems;
import com.celestialascent.progress.Progress;
import com.celestialascent.trial.PendingItems;
import com.celestialascent.trial.Rush;
import com.celestialascent.trial.TrialAltarBlock;
import com.celestialascent.trial.TrialEvents;
import com.celestialascent.trial.TrialFlow;
import com.celestialascent.trial.TrialItems;
import com.celestialascent.trial.TrialProgress;
import com.celestialascent.trial.TrialRecords;
import com.celestialascent.trial.TrialRun;
import com.celestialascent.trial.TrialRuns;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.UUID;

/** B3a Task 8 (decisions D4, H): a ZENITH run from arrival to return, its failure, stop, crash and logout, and his loot. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class ZenithFlowTests {
    private ZenithFlowTests() {}

    static final String FLOW = "b3a_flow";

    /** ARRIVING shows the Zenith's bar; then the knight stands on the dais facing south, linked by his run id, and the bar hides. */
    @GameTest(template = CoreTests.FLOOR, batch = FLOW, timeoutTicks = 200)
    public static void arrivalThenTheKnightOnTheDais(GameTestHelper h) {
        GlobalPos altar = TrialTestKit.ascensionAltar(h);
        ServerPlayer p = ZenithTestKit.worthy(h, new Vec3(8.5, 2, 6.5), 0);
        TrialRun run = ZenithTestKit.throneRun(h, TrialTestKit.K_Z_ARRIVAL, altar, List.of(), p);
        // The global step is safe here: at one game time it is idempotent for every run of the batch (an arrival spawns once,
        // dropTheGone repeats), so it only reads the bar a tick early.
        TrialFlow.tick(h.getLevel().getServer());
        h.assertTrue(run.bar().isVisible(), "the bar shows while arriving");
        CoreTests.eq(h, "zenith.celestialascent.bar.arrival", ZenithTestKit.key(run.bar().getName()), "the Zenith's own bar");
        h.succeedWhen(() -> {
            FirstAscendant k = ZenithTestKit.knight(h, run);
            h.assertTrue(k != null, "the knight came");
            CoreTests.eq(h, TrialRun.Phase.FIGHT, run.phase(), "the fight");
            Vec3 want = run.arena().bossSpawn();
            h.assertTrue(k.position().distanceTo(want) < 0.6, "on the dais in front of the throne: " + k.position() + " / " + want);
            h.assertTrue(Math.abs(Mth.wrapDegrees(k.getYRot())) < 0.01f, "facing south: " + k.getYRot()); // a float's rounding off 0
            CoreTests.eq(h, run.id(), k.runId(), "his own run link");
            CoreTests.eq(h, null, k.rushRun(), "no rush flag");
            h.assertFalse(run.bar().isVisible(), "the run's bar hides in the fight");
        });
    }

    /**
     * His death hands each participant still in the arena his loot once (inventory, nothing on the floor), records his kill
     * as any boss's, and pays no Trial reward (no Trial Star, no rush trophy, no best time, no rush win, no Trial line:
     * coordinator amendment); one who left the arena during his death scene gets nothing (decision H). The return counts
     * down on the action bar, the run's bar hidden, and sends them home.
     */
    @GameTest(template = CoreTests.FLOOR, batch = FLOW, timeoutTicks = 500)
    public static void winHandsTheLootOnceAndReturns(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        MinecraftServer server = level.getServer();
        GlobalPos altar = TrialTestKit.ascensionAltar(h);
        ServerPlayer a = ZenithTestKit.worthy(h, new Vec3(8.5, 2, 6.5), 0);
        ServerPlayer b = ZenithTestKit.worthy(h, new Vec3(6.5, 2, 6.5), 0);
        ServerPlayer gone = ZenithTestKit.worthy(h, new Vec3(10.5, 2, 6.5), 0);
        CompoundTag recordsBefore = TrialRecords.get(server).save(new CompoundTag(), level.registryAccess());
        TrialRun run = ZenithTestKit.throneRun(h, TrialTestKit.K_Z_WIN, altar, List.of(), a, b, gone);
        boolean[] struck = {false}, returning = {false};
        h.onEachTick(() -> {
            if (run.phase() == TrialRun.Phase.RETURNING) {
                // Checked before the return: TrialFlow.end discards whatever lies in the arena (decision D4).
                returning[0] = true;
                CoreTests.eq(h, 0, level.getEntitiesOfClass(ItemEntity.class, run.arena().box(),
                        e -> e.getItem().is(Ascendant.SPARK_OF_THE_FIRST.get())).size(), "no Spark on the floor while returning");
                h.assertFalse(run.bar().isVisible(), "the run's bar stays hidden while returning");
            }
            FirstAscendant k = ZenithTestKit.knight(h, run);
            if (struck[0] || k == null || k.tickCount < 1) return;
            struck[0] = true;
            ZenithTestKit.defeat(k, a, b, gone);
            h.assertTrue(k.isDeadOrDying(), "he fell to the blow past the break");
            h.assertTrue(k.eligiblePlayers().containsAll(List.of(a, b, gone)), "all three hold a loot share");
            // Out of the arena during his death scene: out of the run at the flow's next step, so not paid (decision H).
            gone.teleportTo(level, altar.pos().getX() + 0.5, altar.pos().getY() + 1, altar.pos().getZ() + 0.5, 0, 0);
        });
        h.succeedWhen(() -> {
            h.assertTrue(struck[0], "the knight came and fell");
            h.assertTrue(TrialRuns.get(server).byId(run.id()) == null, "the run ended after the return");
            h.assertTrue(returning[0], "the floor was checked for Sparks while returning");
            for (ServerPlayer p : List.of(a, b)) {
                String who = p.getGameProfile().getName() + " " + p.getUUID();
                CoreTests.eq(h, 1, sparks(p), who + " has one Spark of the First");
                h.assertTrue(Progress.has(p, ZenithTestKit.KNIGHT), who + ": his kill recorded as any boss's");
                h.assertTrue(ZenithTestKit.receivedOnActionBar(p, "zenith.celestialascent.return"), "the return counted down on the action bar");
                h.assertTrue(p.position().distanceTo(Vec3.atCenterOf(altar.pos())) < 4, "back beside the altar");
            }
            CoreTests.eq(h, 0, sparks(gone), "the one who left the arena before the payout has no Spark");
            CoreTests.eq(h, 0, level.getEntitiesOfClass(ItemEntity.class, new AABB(altar.pos()).inflate(8),
                    e -> e.getItem().is(Ascendant.SPARK_OF_THE_FIRST.get())).size(), "nor one at their feet");
            for (ServerPlayer p : List.of(a, b, gone)) {
                CoreTests.eq(h, List.of(), PendingItems.get(server).of(p.getUUID()), "nothing owed: no Trial reward waits either");
                CoreTests.eq(h, 0, AscensionAltar.count(p, s -> s.is(TrialItems.TRIAL_STAR.get())), "no Trial Star");
                CoreTests.eq(h, 0, AscensionAltar.count(p, s -> s.is(TrialItems.RUSH_TROPHY_ITEM.get())), "no rush trophy");
                for (Rush r : Rush.values()) h.assertFalse(TrialProgress.won(p, r), "no rush win recorded: " + r.key());
                h.assertFalse(Bosses2Tests.received(p, "trial.celestialascent.won"), "no Trial win line");
                h.assertFalse(Bosses2Tests.received(p, "trial.celestialascent.record"), "no Trial record line");
            }
            CoreTests.eq(h, recordsBefore, TrialRecords.get(server).save(new CompoundTag(), level.registryAccess()), "no best time kept");
        });
    }

    /**
     * A participant with a full inventory is owed the Spark (PendingItems; not in the inventory, nothing on the floor in the
     * arena, as decision H says); after the return, outside the arena, delivery finds the inventory still full and drops it
     * at their feet beside the altar with the delivery line (PendingItems.deliver), and nothing stays owed.
     */
    @GameTest(template = CoreTests.FLOOR, batch = FLOW, timeoutTicks = 500)
    public static void aFullInventoryIsOwedThenDelivered(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        MinecraftServer server = level.getServer();
        GlobalPos altar = TrialTestKit.ascensionAltar(h);
        ServerPlayer p = ZenithTestKit.worthy(h, new Vec3(8.5, 2, 6.5), 0);
        for (int i = 0; i < p.getInventory().items.size(); i++) p.getInventory().items.set(i, new ItemStack(Items.COBBLESTONE, 64));
        TrialRun run = ZenithTestKit.throneRun(h, TrialTestKit.K_Z_FULL_INVENTORY, altar, List.of(), p);
        boolean[] struck = {false}, returning = {false};
        h.onEachTick(() -> {
            if (run.phase() == TrialRun.Phase.RETURNING && !returning[0]) {
                returning[0] = true;
                CoreTests.eq(h, 0, sparks(p), "the Spark is not in the full inventory");
                CoreTests.eq(h, 0, level.getEntitiesOfClass(ItemEntity.class, run.arena().box(),
                        e -> e.getItem().is(Ascendant.SPARK_OF_THE_FIRST.get())).size(), "nor on the arena's floor");
                CoreTests.eq(h, 1, PendingItems.get(server).of(p.getUUID()).stream()
                        .filter(s -> s.is(Ascendant.SPARK_OF_THE_FIRST.get())).mapToInt(ItemStack::getCount).sum(), "the Spark is owed");
            }
            FirstAscendant k = ZenithTestKit.knight(h, run);
            if (struck[0] || k == null || k.tickCount < 1) return;
            struck[0] = true;
            ZenithTestKit.defeat(k, p);
            h.assertTrue(k.isDeadOrDying(), "he fell to the blow past the break");
        });
        h.succeedWhen(() -> {
            h.assertTrue(returning[0], "the owed Spark was checked while returning");
            h.assertTrue(TrialRuns.get(server).byId(run.id()) == null, "the run ended after the return");
            h.assertTrue(p.position().distanceTo(Vec3.atCenterOf(altar.pos())) < 4, "back beside the altar");
            CoreTests.eq(h, 0, sparks(p), "the inventory is still full");
            CoreTests.eq(h, List.of(), PendingItems.get(server).of(p.getUUID()), "nothing is owed any more");
            h.assertTrue(Bosses2Tests.received(p, "trial.celestialascent.delivered"), "the delivery line was sent");
            CoreTests.eq(h, 1, level.getEntitiesOfClass(ItemEntity.class, new AABB(altar.pos()).inflate(8),
                    e -> e.getItem().is(Ascendant.SPARK_OF_THE_FIRST.get())).stream().mapToInt(e -> e.getItem().getCount()).sum(),
                    "the Spark lies at their feet beside the altar");
        });
    }

    private static int sparks(ServerPlayer p) {
        return AscensionAltar.count(p, s -> s.is(Ascendant.SPARK_OF_THE_FIRST.get()));
    }

    /** Nobody left in the arena before his death: the ascent fails, he is discarded, the slot is free, the costs are spent. */
    @GameTest(template = CoreTests.FLOOR, batch = FLOW, timeoutTicks = 200)
    public static void nobodyLeftFailsTheAscent(GameTestHelper h) {
        MinecraftServer server = h.getLevel().getServer();
        GlobalPos altar = TrialTestKit.ascensionAltar(h);
        ServerPlayer p = ZenithTestKit.worthy(h, new Vec3(8.5, 2, 6.5), 0);
        List<ItemStack> paid = List.of(new ItemStack(Ascendant.ZENITH_SIGIL.get()));
        TrialRun run = ZenithTestKit.throneRun(h, TrialTestKit.K_Z_LOST, altar, paid, p);
        FirstAscendant[] k = {null};
        h.onEachTick(() -> {
            if (k[0] != null || ZenithTestKit.knight(h, run) == null) return;
            k[0] = ZenithTestKit.knight(h, run);
            p.teleportTo(h.getLevel(), altar.pos().getX() + 0.5, altar.pos().getY() + 1, altar.pos().getZ() + 0.5, 0, 0); // out of the arena
        });
        h.succeedWhen(() -> {
            h.assertTrue(k[0] != null && k[0].isRemoved(), "the knight is discarded");
            h.assertTrue(TrialRuns.get(server).byId(run.id()) == null, "the run is over");
            h.assertTrue(Bosses2Tests.received(p, "zenith.celestialascent.left_arena") || Bosses2Tests.received(p, "zenith.celestialascent.failed"),
                    "the player is told");
            CoreTests.eq(h, List.of(), PendingItems.get(server).of(p.getUUID()), "the sigil is spent");
        });
    }

    /** A knight whose run is gone (a chunk loaded after the run ended) is discarded as he joins. */
    @GameTest(template = CoreTests.FLOOR, batch = FLOW, timeoutTicks = 200)
    public static void staleKnightIsDiscarded(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        GlobalPos altar = TrialTestKit.ascensionAltar(h);
        ServerPlayer p = ZenithTestKit.worthy(h, new Vec3(8.5, 2, 6.5), 0);
        TrialRun run = ZenithTestKit.throneRun(h, TrialTestKit.K_Z_STALE, altar, List.of(), p);
        CompoundTag[] saved = {null};
        FirstAscendant[] back = {null};
        h.onEachTick(() -> {
            FirstAscendant k = ZenithTestKit.knight(h, run);
            if (saved[0] == null && k != null) {
                saved[0] = k.saveWithoutId(new CompoundTag());
                TrialFlow.fail(level.getServer(), run); // the run ends while his chunk is away
                FirstAscendant again = Ascendant.FIRST_ASCENDANT.get().create(level);
                again.load(saved[0]);
                again.setUUID(UUID.randomUUID());
                level.addFreshEntity(again);
                back[0] = again;
            }
        });
        h.succeedWhen(() -> {
            h.assertTrue(back[0] != null, "the knight came back");
            CoreTests.eq(h, run.id(), back[0].runId(), "with his old run id");
            h.assertTrue(back[0].isRemoved(), "and is discarded on join");
        });
    }

    /** A server stop during the fight: the run aborted, the knight gone, what was paid owed back once, a return at the next login. */
    @GameTest(template = CoreTests.FLOOR, batch = FLOW, timeoutTicks = 200)
    public static void stopRefundsWhatWasPaid(GameTestHelper h) {
        MinecraftServer server = h.getLevel().getServer();
        GlobalPos altar = TrialTestKit.ascensionAltar(h);
        ServerPlayer p = ZenithTestKit.worthy(h, new Vec3(8.5, 2, 6.5), 0);
        List<ItemStack> paid = List.of(new ItemStack(Ascendant.ZENITH_SIGIL.get()), new ItemStack(AscensionItems.SEAL.get()));
        TrialRun run = ZenithTestKit.throneRun(h, TrialTestKit.K_Z_STOP, altar, paid, p);
        FirstAscendant[] k = {null};
        h.onEachTick(() -> {
            if (k[0] != null || ZenithTestKit.knight(h, run) == null) return;
            k[0] = ZenithTestKit.knight(h, run);
            TrialFlow.abortAtStop(server, run);
        });
        h.succeedWhen(() -> {
            h.assertTrue(k[0] != null && k[0].isRemoved(), "the knight is gone");
            h.assertTrue(TrialRuns.get(server).byId(run.id()) == null, "the run was aborted");
            h.assertTrue(TrialSaveTests.same(paid, PendingItems.get(server).of(p.getUUID())), "the sigil and the seal owed back");
            CoreTests.eq(h, altar, TrialRuns.get(server).pendingReturns().get(p.getUUID()), "a return at the next login");
        });
    }

    /**
     * A crash: the ZENITH run saved on disk comes back at the start and is aborted there, once, with its refund; the run's
     * instance from before the restart, no longer held, is aborted no more. In its own batch: TrialEvents.started aborts
     * every run on the server (as B2b's b2b_crash).
     */
    @GameTest(template = CoreTests.FLOOR, batch = FLOW + "_crash", timeoutTicks = 200)
    public static void crashRefundsAtTheNextStart(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        MinecraftServer server = level.getServer();
        GlobalPos altar = TrialTestKit.ascensionAltar(h);
        ServerPlayer p = ZenithTestKit.worthy(h, new Vec3(8.5, 2, 6.5), 0);
        List<ItemStack> paid = List.of(new ItemStack(Ascendant.ZENITH_SIGIL.get()));
        TrialRun run = ZenithTestKit.throneRun(h, TrialTestKit.K_Z_CRASH, altar, paid, p);
        FirstAscendant[] k = {null};
        h.onEachTick(() -> {
            if (k[0] != null || ZenithTestKit.knight(h, run) == null) return;
            k[0] = ZenithTestKit.knight(h, run);
            CompoundTag saved = TrialRuns.get(server).save(new CompoundTag(), level.registryAccess());
            server.overworld().getDataStorage().set(TrialRuns.NAME, TrialRuns.load(saved, level.registryAccess()));
            TrialEvents.started(server);
            TrialEvents.started(server); // started again: nothing is left
            TrialFlow.abortAtStop(server, run); // the instance from before the restart: its store no longer holds it
        });
        h.succeedWhen(() -> {
            h.assertTrue(k[0] != null && k[0].isRemoved(), "the knight is gone");
            h.assertTrue(TrialRuns.get(server).byId(run.id()) == null, "the saved ZENITH run was found and aborted");
            CoreTests.eq(h, 1, PendingItems.get(server).of(p.getUUID()).stream().mapToInt(ItemStack::getCount).sum(), "the sigil owed back, once");
            CoreTests.eq(h, altar, TrialRuns.get(server).pendingReturns().get(p.getUUID()), "a return at the next login");
        });
    }

    /**
     * A logout inside the arena (the player list's removal fires it, as B2b's logout test does): out of the run with a
     * pending return, and the next login puts the player beside the Ascension Altar; the friend fights on.
     */
    @GameTest(template = CoreTests.FLOOR, batch = FLOW, timeoutTicks = 200)
    public static void logoutInsideReturnsToTheAltar(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        MinecraftServer server = level.getServer();
        GlobalPos altar = TrialTestKit.ascensionAltar(h);
        ServerPlayer p = ZenithTestKit.worthy(h, new Vec3(8.5, 2, 6.5), 0);
        ServerPlayer friend = ZenithTestKit.worthy(h, new Vec3(6.5, 2, 6.5), 0);
        TrialRun run = ZenithTestKit.throneRun(h, TrialTestKit.K_Z_LOGOUT, altar, List.of(), p, friend);
        GameProfile profile = p.getGameProfile();
        GlobalPos[] pending = {null};
        ServerPlayer[] again = {null};
        h.onEachTick(() -> {
            if (again[0] != null || ZenithTestKit.knight(h, run) == null) return;
            server.getPlayerList().remove(p); // the logout, in the fight
            pending[0] = TrialRuns.get(server).pendingReturns().get(profile.getId());
            again[0] = TrialTestKit.login(h, profile);
        });
        h.succeedWhen(() -> {
            h.assertTrue(again[0] != null, "the logout came in the fight");
            h.assertFalse(run.isActive(profile.getId()), "out of the run");
            CoreTests.eq(h, altar, pending[0], "a return at the next login");
            h.assertTrue(again[0].position().distanceTo(TrialAltarBlock.standBeside(level, altar.pos())) < 0.01,
                    "the login put the player beside the Ascension Altar: " + again[0].position());
            h.assertFalse(TrialRuns.get(server).pendingReturns().containsKey(profile.getId()), "the return is done");
            h.assertTrue(run.isActive(friend.getUUID()), "the friend fights on");
        });
    }
}

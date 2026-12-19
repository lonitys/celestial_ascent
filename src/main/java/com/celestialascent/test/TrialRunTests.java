package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.BossMinion;
import com.celestialascent.boss.BossScene;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.ascension.AscensionAltar;
import com.celestialascent.boss.ascension.AscensionItems;
import com.celestialascent.boss.ascension.AscensionProgress;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.core.ModConfig;
import com.celestialascent.titans.TideTitan;
import com.celestialascent.trial.PendingItems;
import com.celestialascent.trial.Rush;
import com.celestialascent.trial.TrialAltarBlock;
import com.celestialascent.trial.TrialArena;
import com.celestialascent.trial.TrialFlow;
import com.celestialascent.trial.TrialItems;
import com.celestialascent.trial.TrialRun;
import com.celestialascent.trial.TrialRuns;
import com.celestialascent.trial.TrialStart;
import com.celestialascent.trial.TrialTimings;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.ThrownTrident;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityMountEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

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

    /**
     * Decision D4 and D6: every refusal names why and takes nothing (the starter's seals stay as they were); one run per
     * altar; one run per player; a starter in another level than the altar's is refused. Every start goes
     * through the kit's (final fix), so one that started after all is ended when the test ends.
     */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_start_refusals", timeoutTicks = 100)
    public static void refusalsTakeNothing(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        GlobalPos altar = TrialTestKit.altar(h);
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 5.5));
        TrialTestKit.seals(p, 2); // two of the three a Stars run costs: every refusal below leaves both
        h.assertTrue(TrialTestKit.start(h, p, altar, Rush.STARS, AscensionTier.I, TrialTestKit.K_START_REFUSALS) == null, "a locked rush");
        h.assertTrue(Bosses2Tests.received(p, "trial.celestialascent.refuse.locked"), "refused as locked");
        CoreTests.eq(h, 2, AscensionAltar.seals(p), "the locked refusal took nothing");
        TrialTestKit.unlock(p, Rush.STARS, 0);
        h.assertTrue(TrialTestKit.start(h, p, altar, Rush.STARS, AscensionTier.III, TrialTestKit.K_START_REFUSALS) == null, "tier III, II open");
        h.assertTrue(Bosses2Tests.received(p, "trial.celestialascent.refuse.tier"), "refused for its tier");
        CoreTests.eq(h, 2, AscensionAltar.seals(p), "the tier refusal took nothing");
        h.assertTrue(TrialTestKit.start(h, p, altar, Rush.STARS, AscensionTier.I, TrialTestKit.K_START_REFUSALS) == null, "a seal short");
        h.assertTrue(Bosses2Tests.received(p, "trial.celestialascent.refuse.missing"), "refused for what is missing");
        CoreTests.eq(h, 2, AscensionAltar.seals(p), "the missing refusal took nothing");
        h.assertTrue(TrialRuns.get(level.getServer()).at(altar) == null, "no run");
        TrialTestKit.seals(p, 1);
        TrialRun run = TrialTestKit.start(h, p, altar, Rush.STARS, AscensionTier.I, TrialTestKit.K_START_REFUSALS);
        h.assertTrue(run != null, "paid: it starts");
        ServerPlayer q = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 11.5));
        TrialTestKit.unlock(q, Rush.STARS, 0);
        TrialTestKit.seals(q, 3);
        h.assertTrue(TrialTestKit.start(h, q, altar, level, Rush.STARS, AscensionTier.I, TrialTestKit.K_START_REFUSALS, TrialTimings.FAST) == null,
                "one run per altar");
        h.assertTrue(Bosses2Tests.received(q, "trial.celestialascent.refuse.running"), "refused: a run is going here");
        CoreTests.eq(h, 3, AscensionAltar.seals(q), "nothing taken");
        BlockPos otherRel = new BlockPos(2, 2, 2);
        h.setBlock(otherRel, TrialItems.TRIAL_ALTAR.get().defaultBlockState());
        GlobalPos other = GlobalPos.of(level.dimension(), h.absolutePos(otherRel));
        TrialTestKit.seals(p, 3);
        h.assertTrue(TrialTestKit.start(h, p, other, level, Rush.STARS, AscensionTier.I, TrialTestKit.K_START_REFUSALS, TrialTimings.FAST) == null,
                "a player in a run starts no other");
        h.assertTrue(Bosses2Tests.received(p, "trial.celestialascent.refuse.in_run"), "refused: already in a Trial");
        h.assertTrue(TrialTestKit.start(h, q, other, null, Rush.STARS, AscensionTier.I, TrialTestKit.K_START_REFUSALS, TrialTimings.FAST) == null,
                "no trial dimension");
        h.assertTrue(Bosses2Tests.received(q, "trial.celestialascent.refuse.dimension"), "refused: no dimension");
        q.teleportTo(level.getServer().getLevel(Level.NETHER), 0.5, 100, 0.5, 0f, 0f); // away from the altar's level
        h.assertTrue(TrialTestKit.start(h, q, other, level, Rush.STARS, AscensionTier.I, TrialTestKit.K_START_REFUSALS, TrialTimings.FAST) == null,
                "a starter in another level than the altar's");
        h.assertTrue(Bosses2Tests.received(q, "trial.celestialascent.refuse.away"), "refused: not at the altar");
        CoreTests.eq(h, 3, AscensionAltar.seals(q), "the away refusal took nothing");
        h.assertTrue(TrialRuns.get(level.getServer()).at(other) == null, "no run at the other altar");
        h.setBlock(otherRel, net.minecraft.world.level.block.Blocks.AIR);
        h.succeed();
    }

    /** Decision D17: the Trial switched off refuses the start and takes nothing. In a batch of its own: it changes the config. */
    @GameTest(template = CoreTests.FLOOR, batch = START_OFF, timeoutTicks = 100)
    public static void trialSwitchedOffRefuses(GameTestHelper h) {
        GlobalPos altar = TrialTestKit.altar(h);
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 5.5));
        TrialTestKit.unlock(p, Rush.STARS, 0);
        TrialTestKit.seals(p, 3);
        TrialRun run;
        switchBefore = ModConfig.ASCENSION_TRIAL_ENABLED.get();
        try {
            ModConfig.ASCENSION_TRIAL_ENABLED.set(false);
            run = TrialTestKit.start(h, p, altar, Rush.STARS, AscensionTier.I, TrialTestKit.K_START_OFF);
        } finally {
            restoreTrialSwitch(h.getLevel());
        }
        h.assertTrue(run == null, "no run while the Trial is off");
        h.assertTrue(Bosses2Tests.received(p, "trial.celestialascent.refuse.off"), "refused: the Trial is off");
        CoreTests.eq(h, 3, AscensionAltar.seals(p), "nothing taken");
        h.assertTrue(TrialRuns.get(h.getLevel().getServer()).at(altar) == null, "no run at the altar");
        h.succeed();
    }

    static final String START_OFF = "b2b_start_off";
    /** The switch before {@link #trialSwitchedOffRefuses} changed it, or null. */
    private static Boolean switchBefore;

    /** The switch back as it was before the test (a server that runs with the Trial off keeps it off), however the test ended. */
    @AfterBatch(batch = START_OFF)
    public static void restoreTrialSwitch(ServerLevel level) {
        if (switchBefore != null) ModConfig.ASCENSION_TRIAL_ENABLED.set(switchBefore);
        switchBefore = null;
    }

    /**
     * Decision D6: with every arena slot taken (cheap runs in no level fill the store) the start is refused and takes
     * nothing. In a batch of its own: it fills the server's run store, emptied again before the test returns.
     */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_start_full", timeoutTicks = 100)
    public static void everySlotTakenRefuses(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        GlobalPos altar = TrialTestKit.altar(h);
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 5.5));
        TrialTestKit.unlock(p, Rush.STARS, 0);
        TrialTestKit.seals(p, 3);
        TrialRuns runs = TrialRuns.get(level.getServer());
        List<TrialRun> fillers = new ArrayList<>();
        TrialTestKit.afterTest(h, () -> fillers.forEach(runs::remove)); // should the test fail midway
        TrialRun run;
        try {
            for (int slot = 0; slot < TrialRuns.SLOTS; slot++) {
                TrialRun filler = TrialTestKit.cheapRun(slot, List.of());
                if (runs.add(filler)) fillers.add(filler);
            }
            CoreTests.eq(h, -1, runs.freeSlot(), "every slot taken");
            run = TrialTestKit.start(h, p, altar, Rush.STARS, AscensionTier.I, TrialTestKit.K_START_FULL);
        } finally {
            fillers.forEach(runs::remove);
        }
        h.assertTrue(run == null, "no run with every slot taken");
        h.assertTrue(Bosses2Tests.received(p, "trial.celestialascent.refuse.full"), "refused: every arena in use");
        CoreTests.eq(h, 3, AscensionAltar.seals(p), "nothing taken");
        h.assertTrue(runs.at(altar) == null && runs.freeSlot() == 0, "no run at the altar, the store empty again");
        h.succeed();
    }

    /**
     * Decision D5: the roster leaves out a friend within 8 who is already in a run, a dead one, and one in another level
     * (the Nether) at coordinates within 8 of the altar's; each stays where they are.
     */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_start_excluded", timeoutTicks = 100)
    public static void rosterLeavesOutTheBusyTheDeadAndTheElsewhere(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        GlobalPos altar = TrialTestKit.altar(h);
        ServerPlayer starter = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 5.5));
        ServerPlayer friend = TrialTestKit.playerOnFloor(h, new Vec3(12.5, 2, 8.5));
        ServerPlayer busy = TrialTestKit.playerOnFloor(h, new Vec3(4.5, 2, 8.5));
        ServerPlayer dead = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 11.5));
        ServerPlayer elsewhere = TrialTestKit.playerOnFloor(h, new Vec3(10.5, 2, 10.5));
        Vec3 there = elsewhere.position();
        ServerLevel nether = level.getServer().getLevel(Level.NETHER);
        elsewhere.teleportTo(nether, there.x, there.y, there.z, 0f, 0f);
        h.assertTrue(elsewhere.level() == nether && elsewhere.position().distanceTo(Vec3.atCenterOf(altar.pos())) < TrialStart.ROSTER_RADIUS,
                "in the Nether within 8 of the altar's coordinates: " + elsewhere.position());
        dead.hurt(dead.damageSources().genericKill(), Float.MAX_VALUE);
        h.assertTrue(dead.isDeadOrDying(), "the dead friend is dead");
        TrialRuns runs = TrialRuns.get(level.getServer());
        TrialRun other = TrialTestKit.cheapRun(TrialRuns.SLOTS - 1, List.of(busy.getUUID()));
        h.assertTrue(runs.add(other) && runs.runOf(busy.getUUID()) == other, "the busy friend is in another run");
        TrialTestKit.afterTest(h, () -> runs.remove(other));
        Vec3 busyAt = busy.position(), deadAt = dead.position();
        TrialTestKit.unlock(starter, Rush.STARS, 0);
        TrialTestKit.seals(starter, 3);
        TrialRun run;
        try {
            run = TrialTestKit.start(h, starter, altar, Rush.STARS, AscensionTier.I, TrialTestKit.K_START_EXCLUDED);
        } finally {
            runs.remove(other);
        }
        h.assertTrue(run != null, "the run started");
        CoreTests.eq(h, Set.of(starter.getUUID(), friend.getUUID()), run.roster(), "the starter and the friend; not the busy, the dead or the one elsewhere");
        h.assertTrue(busy.level() == level && busy.position().distanceTo(busyAt) < 0.01, "the busy friend stays");
        h.assertTrue(dead.level() == level && dead.position().distanceTo(deadAt) < 0.01, "the dead friend stays");
        h.assertTrue(elsewhere.level() == nether && elsewhere.position().distanceTo(there) < 0.01, "the friend elsewhere stays");
        h.assertTrue(TrialArena.inside(run.centre(), friend.position()), "the friend went: " + friend.position());
        h.succeed();
    }

    /** The players whose dismount throws while {@link #DISMOUNT_THROWS} listens (a broken mod's listener). */
    private static final Set<UUID> THROW_ON_DISMOUNT = ConcurrentHashMap.newKeySet();
    /** One instance, so the bus can unregister it. */
    private static final Consumer<EntityMountEvent> DISMOUNT_THROWS = e -> {
        if (e.isDismounting() && THROW_ON_DISMOUNT.contains(e.getEntityMounting().getUUID())) {
            throw new IllegalStateException("a test's broken dismount listener");
        }
    };

    /**
     * A teleport that throws for one player (a broken listener on their dismount: the teleport takes them off
     * their pig first) stops neither the others' teleports nor the run, which stays registered with what was paid.
     */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_start_guarded", timeoutTicks = 100)
    public static void oneFailedTeleportStopsNothingElse(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        GlobalPos altar = TrialTestKit.altar(h);
        ServerPlayer starter = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 5.5));
        ServerPlayer rider = TrialTestKit.playerOnFloor(h, new Vec3(11.5, 2, 8.5));
        ServerPlayer friend = TrialTestKit.playerOnFloor(h, new Vec3(5.5, 2, 8.5));
        Pig pig = h.spawn(EntityType.PIG, new Vec3(11.5, 2, 8.5));
        h.assertTrue(rider.startRiding(pig, true), "the rider on the pig");
        TrialTestKit.unlock(starter, Rush.STARS, 0);
        TrialTestKit.seals(starter, 3);
        THROW_ON_DISMOUNT.add(rider.getUUID());
        NeoForge.EVENT_BUS.addListener(EventPriority.NORMAL, false, EntityMountEvent.class, DISMOUNT_THROWS);
        TrialRun run;
        try {
            run = TrialTestKit.start(h, starter, altar, Rush.STARS, AscensionTier.I, TrialTestKit.K_START_GUARDED);
        } finally {
            NeoForge.EVENT_BUS.unregister(DISMOUNT_THROWS);
            THROW_ON_DISMOUNT.clear();
        }
        h.assertTrue(run != null, "the start went through");
        CoreTests.eq(h, Set.of(starter.getUUID(), rider.getUUID(), friend.getUUID()), run.roster(), "all three on the roster");
        h.assertTrue(TrialRuns.get(level.getServer()).at(altar) == run, "the run stays registered");
        h.assertTrue(TrialSaveTests.same(List.of(new ItemStack(AscensionItems.SEAL.get(), 3)), run.paid()), "what was paid kept for a refund");
        for (ServerPlayer p : List.of(starter, friend)) h.assertTrue(TrialArena.inside(run.centre(), p.position()), "arrived in the arena: " + p.position());
        h.assertFalse(TrialArena.inside(run.centre(), rider.position()), "the rider's teleport failed: " + rider.position());
        h.succeed();
    }

    /**
     * Final fix: a start whose every teleport fails (a broken listener on each player's dismount: each rides a pig) leaves
     * nobody in the arena. The run is aborted at once with its refund (the starter, online, holds the seals again) and the
     * roster is told, instead of the next step failing it with its costs spent; the start counts as refused (null).
     */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_start_nobody", timeoutTicks = 100)
    public static void startNobodyReachedIsAbortedWithItsRefund(GameTestHelper h) {
        TrialTestKit.afterTest(h, () -> { // first of the test's cleanups: before the riders are removed (and taken off their pigs)
            NeoForge.EVENT_BUS.unregister(DISMOUNT_THROWS);
            THROW_ON_DISMOUNT.clear();
        });
        ServerLevel level = h.getLevel();
        GlobalPos altar = TrialTestKit.altar(h);
        Vec3 starterAt = new Vec3(8.5, 2, 5.5), friendAt = new Vec3(11.5, 2, 8.5);
        ServerPlayer starter = TrialTestKit.playerOnFloor(h, starterAt);
        ServerPlayer friend = TrialTestKit.playerOnFloor(h, friendAt);
        for (ServerPlayer p : List.of(starter, friend)) {
            Pig pig = h.spawn(EntityType.PIG, p == starter ? starterAt : friendAt);
            h.assertTrue(p.startRiding(pig, true), "a rider on a pig");
            THROW_ON_DISMOUNT.add(p.getUUID());
        }
        TrialTestKit.unlock(starter, Rush.STARS, 0);
        TrialTestKit.seals(starter, 3);
        BlockPos c = TrialTestKit.grid(TrialTestKit.K_NOBODY_ARRIVED).centre(TrialRuns.get(level.getServer()).freeSlot());
        TrialTestKit.afterTest(h, () -> TrialTestKit.clearArena(level, c)); // the arena was placed before the teleports
        NeoForge.EVENT_BUS.addListener(EventPriority.NORMAL, false, EntityMountEvent.class, DISMOUNT_THROWS);
        TrialRun run;
        try {
            run = TrialTestKit.start(h, starter, altar, Rush.STARS, AscensionTier.I, TrialTestKit.K_NOBODY_ARRIVED);
        } finally {
            NeoForge.EVENT_BUS.unregister(DISMOUNT_THROWS);
            THROW_ON_DISMOUNT.clear();
        }
        h.assertTrue(run == null, "no run: nobody reached its arena");
        h.assertTrue(TrialRuns.get(level.getServer()).at(altar) == null, "no run at the altar");
        CoreTests.eq(h, 3, AscensionAltar.seals(starter), "the starter, online, has the seals back at once");
        CoreTests.eq(h, List.of(), PendingItems.get(level.getServer()).of(starter.getUUID()), "nothing left owed");
        for (ServerPlayer p : List.of(starter, friend)) {
            h.assertFalse(TrialArena.inside(c, p.position()), "never in the arena: " + p.position());
            h.assertTrue(Bosses2Tests.received(p, "trial.celestialascent.aborted"), "told the run was called off");
        }
        h.assertFalse(level.getForcedChunks().contains(ChunkPos.asLong(c.getX() >> 4, c.getZ() >> 4)), "its chunks let go");
        h.succeed();
    }

    /**
     * A return that throws for one player as the flow drops them from the arena's box (a broken listener on
     * their dismount: the teleport takes them off their pig first) crashes neither the server's tick nor the others'
     * return: logged, that player out of the run all the same, the other one back at the altar, the run going on.
     */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_flow_guarded_return", timeoutTicks = 100)
    public static void oneReturnThatThrowsStopsNothingElse(GameTestHelper h) {
        TrialTestKit.afterTest(h, () -> { // first of the test's cleanups: before the rider is removed (and taken off the pig)
            NeoForge.EVENT_BUS.unregister(DISMOUNT_THROWS);
            THROW_ON_DISMOUNT.clear();
        });
        ServerLevel level = h.getLevel();
        GlobalPos altar = TrialTestKit.altar(h);
        ServerPlayer starter = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 5.5));
        ServerPlayer rider = TrialTestKit.playerOnFloor(h, new Vec3(11.5, 2, 8.5));
        ServerPlayer friend = TrialTestKit.playerOnFloor(h, new Vec3(5.5, 2, 8.5));
        TrialTestKit.unlock(starter, Rush.STARS, 0);
        TrialTestKit.seals(starter, 3);
        TrialRun run = TrialTestKit.start(h, starter, altar, Rush.STARS, AscensionTier.I, TrialTestKit.K_FLOW_GUARDED_RETURN);
        h.assertTrue(run != null && run.active().size() == 3, "all three went");
        Vec3 riderAt = h.absoluteVec(new Vec3(11.5, 2, 12.5)), friendAt = h.absoluteVec(new Vec3(5.5, 2, 12.5));
        rider.teleportTo(riderAt.x, riderAt.y, riderAt.z); // out of the arena's box (a command, say): the flow's next step drops both
        friend.teleportTo(friendAt.x, friendAt.y, friendAt.z);
        Pig pig = h.spawn(EntityType.PIG, new Vec3(11.5, 2, 12.5));
        h.assertTrue(rider.startRiding(pig, true), "the rider on the pig");
        THROW_ON_DISMOUNT.add(rider.getUUID());
        NeoForge.EVENT_BUS.addListener(EventPriority.NORMAL, false, EntityMountEvent.class, DISMOUNT_THROWS);
        h.succeedWhen(() -> {
            h.assertFalse(run.isActive(rider.getUUID()), "the rider is out of the run");
            h.assertTrue(rider.getVehicle() == pig, "still on the pig: their return threw");
            h.assertFalse(run.isActive(friend.getUUID()), "the friend is out of the run");
            h.assertTrue(friend.position().distanceTo(TrialAltarBlock.standBeside(level, altar.pos())) < 0.01, "the friend back at the altar: " + friend.position());
            h.assertTrue(run.isActive(starter.getUUID()) && TrialRuns.get(level.getServer()).byId(run.id()) != null, "the run goes on with the starter");
            NeoForge.EVENT_BUS.unregister(DISMOUNT_THROWS); // before the success removes the pig (and so dismounts the rider)
            THROW_ON_DISMOUNT.clear();
            rider.stopRiding();
        });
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

    /**
     * Decisions D7, D8, D10: the bosses come one after another in ladder order at C, each a rush boss of the run at its tier
     * with the short intro (a newcomer watching); the pause heals to half health, sweeps the arena (an item stays) and the
     * bar names the next boss; after the last boss's death the time is recorded and everyone goes back to the altar.
     */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_flow_sequence", timeoutTicks = 300)
    public static void bossesComeOneAfterAnother(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        TrialTestKit.clearBestTimes(h, Rush.STARS, AscensionTier.II); // the win enters a best time
        GlobalPos altar = TrialTestKit.altar(h);
        ServerPlayer starter = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 5.5));
        ServerPlayer friend = TrialTestKit.playerOnFloor(h, new Vec3(11.5, 2, 8.5)); // a newcomer: never defeated a Star boss
        TrialTestKit.unlock(starter, Rush.STARS, 0);
        TrialTestKit.seals(starter, 3);
        TrialRun run = TrialTestKit.start(h, starter, altar, Rush.STARS, AscensionTier.II, TrialTestKit.K_FLOW_SEQUENCE);
        h.assertTrue(run != null, "started");
        // The game time each of the run's bosses joined the level, seen by a listener of the test's own (final fix: not
        // derived from the boss's tickCount, which a boss starting late, -Dcelestialascent.test.lateBoss, holds back).
        List<Long> joins = new CopyOnWriteArrayList<>();
        JOINS.put(run.id(), joins);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, false, EntityJoinLevelEvent.class, NOTE_JOIN);
        TrialTestKit.afterTest(h, () -> {
            NeoForge.EVENT_BUS.unregister(NOTE_JOIN);
            JOINS.remove(run.id());
        });
        List<ResourceLocation> order = new ArrayList<>();
        Set<String> barKeys = new HashSet<>();
        long[] lastKill = {-1};
        long[] firstSpawn = {-1}; // the first boss's own join, seen by the test's listener (not read off the run)
        boolean[] paused = {false};
        Pig[] pig = {null};
        ItemEntity[] item = {null};
        h.onEachTick(() -> {
            if (TrialRuns.get(level.getServer()).byId(run.id()) == null) return;
            if (run.bar().isVisible() && run.bar().getName().getContents() instanceof TranslatableContents t) barKeys.add(t.getKey());
            if (run.phase() == TrialRun.Phase.PAUSE && !paused[0]) {
                paused[0] = true;
                h.assertTrue(friend.getHealth() >= friend.getMaxHealth() * TrialFlow.HEAL_SHARE - 0.01f, "healed to half: " + friend.getHealth());
                h.assertTrue(pig[0] != null && pig[0].isRemoved(), "the pause swept the mob");
                h.assertFalse(item[0].isRemoved(), "an item stays");
                item[0].discard();
            }
            if (run.phase() != TrialRun.Phase.FIGHT) return;
            h.assertFalse(run.bar().isVisible(), "the run's bar hides while a boss fights");
            CelestialBoss b = run.currentBoss(level);
            if (b == null || !b.isAlive() || b.tickCount < 2) return;
            ResourceLocation type = BuiltInRegistries.ENTITY_TYPE.getKey(b.getType());
            order.add(type);
            CoreTests.eq(h, run.id(), b.rushRun(), type + ": a rush boss of this run");
            CoreTests.eq(h, run.centre(), b.home(), type + ": its home is the arena's centre");
            CoreTests.eq(h, AscensionTier.II, b.ascensionTier(), type + ": at the run's tier");
            CoreTests.eq(h, BossScene.INTRO, b.scene(), type + " plays its intro");
            CoreTests.eq(h, CelestialBoss.INTRO_TICKS_SEEN, b.sceneLength(), type + ": the short intro, a newcomer watching");
            if (order.size() == 1) {
                h.assertFalse(joins.isEmpty(), "the first boss's join was seen");
                firstSpawn[0] = joins.get(0);
                friend.setHealth(4);
                pig[0] = EntityType.PIG.create(level);
                pig[0].moveTo(run.centre().getX() + 6.5, run.centre().getY(), run.centre().getZ() + 6.5);
                level.addFreshEntity(pig[0]);
                item[0] = new ItemEntity(level, run.centre().getX() + 4.5, run.centre().getY(), run.centre().getZ() + 4.5, new ItemStack(Items.DIAMOND));
                level.addFreshEntity(item[0]);
            }
            CoreTests.eq(h, firstSpawn[0], run.startTick(), type + ": the clock's start is still the first boss's spawn tick");
            lastKill[0] = level.getGameTime();
            b.hurt(b.damageSources().genericKill(), Float.MAX_VALUE); // its death recorded
            b.discard();                                              // its removal at once (no death scene to wait for)
        });
        h.succeedWhen(() -> {
            h.assertTrue(TrialRuns.get(level.getServer()).byId(run.id()) == null, "the run is over");
            CoreTests.eq(h, Rush.STARS.bosses(), order, "every boss once, in ladder order");
            h.assertTrue(paused[0], "a pause came between the bosses");
            CoreTests.eq(h, Set.of("trial.celestialascent.bar.first", "trial.celestialascent.bar.next", "trial.celestialascent.bar.return"), barKeys,
                    "the bar's three lines");
            h.assertTrue(firstSpawn[0] >= 0, "the first boss's spawn tick was read");
            CoreTests.eq(h, firstSpawn[0], run.startTick(), "the clock started at the first boss's own spawn tick");
            CoreTests.eq(h, lastKill[0] - firstSpawn[0], run.timeTicks(), "the time: from the first boss's spawn to the last boss's death");
            Vec3 home = TrialAltarBlock.standBeside(level, altar.pos());
            for (ServerPlayer p : List.of(starter, friend)) h.assertTrue(p.position().distanceTo(home) < 1.5, "back at the altar: " + p.position());
            h.assertFalse(level.getForcedChunks().contains(ChunkPos.asLong(run.centre().getX() >> 4, run.centre().getZ() >> 4)), "its chunks let go");
            h.assertTrue(Bosses2Tests.received(starter, "trial.celestialascent.won"), "the win's line");
        });
    }

    /**
     * Final fix: the pause's sweep spares the players' things: a trident a run's player threw (lying on the floor), one
     * whose owner is gone (a player's trident, whoever owns it now), a boat, an armor stand and an item frame; a minion and a
     * boss's projectile (a trident like the Tide Titan's, which no player may pick up) are swept.
     */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_pause_spares", timeoutTicks = 200)
    public static void pauseSparesThePlayersThings(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        GlobalPos altar = TrialTestKit.altar(h);
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 5.5));
        TrialTestKit.unlock(p, Rush.STARS, 0);
        TrialTestKit.seals(p, 3);
        TrialRun run = TrialTestKit.start(h, p, altar, Rush.STARS, AscensionTier.I, TrialTestKit.K_PAUSE_SPARES);
        h.assertTrue(run != null, "started");
        Map<String, Entity> spared = new LinkedHashMap<>(), swept = new LinkedHashMap<>();
        boolean[] paused = {false};
        h.onEachTick(() -> {
            if (paused[0]) return;
            if (run.phase() == TrialRun.Phase.PAUSE) {
                paused[0] = true;
                spared.forEach((what, e) -> h.assertFalse(e.isRemoved(), what + " stays through the pause"));
                swept.forEach((what, e) -> h.assertTrue(e.isRemoved(), what + " is swept at the pause"));
                h.succeed();
                return;
            }
            if (run.phase() != TrialRun.Phase.FIGHT || !spared.isEmpty()) return;
            CelestialBoss b = run.currentBoss(level);
            if (b == null || !b.isAlive() || b.tickCount < 1) return;
            BlockPos c = run.centre();
            ThrownTrident own = new ThrownTrident(level, p, new ItemStack(Items.TRIDENT)); // the run's player threw it
            own.moveTo(c.getX() + 5.5, c.getY(), c.getZ() + 10.5);
            ThrownTrident ownerGone = new ThrownTrident(level, p, new ItemStack(Items.TRIDENT));
            ownerGone.moveTo(c.getX() - 5.5, c.getY(), c.getZ() + 10.5);
            ownerGone.setOwner(null); // its thrower logged out, or a warded boss took it over: still a player's trident
            Boat boat = EntityType.BOAT.create(level);
            boat.moveTo(c.getX() + 10.5, c.getY(), c.getZ() + 4.5);
            ArmorStand stand = new ArmorStand(level, c.getX() - 10.5, c.getY(), c.getZ() + 4.5);
            BlockPos pillar = c.offset(TrialArena.pillars().get(0));
            ItemFrame frame = new ItemFrame(level, pillar.offset(-2, 1, 0), Direction.WEST); // on the cover pillar's west face
            h.assertTrue(frame.survives(), "the frame hangs on the pillar");
            spared.putAll(Map.of("the player's trident", own, "a trident whose owner is gone", ownerGone, "a boat", boat,
                    "an armor stand", stand, "an item frame", frame));
            BossMinion minion = b.ownMinionType().create(level); // a stray minion: no boss of its own to leave with
            minion.moveTo(c.getX() - 6.5, c.getY(), c.getZ() - 6.5);
            ThrownTrident bosses = new ThrownTrident(level, b, new ItemStack(Items.TRIDENT));
            bosses.pickup = AbstractArrow.Pickup.DISALLOWED;
            TideTitan.markTrident(bosses);
            bosses.moveTo(c.getX() + 6.5, c.getY(), c.getZ() - 6.5);
            swept.putAll(Map.of("a minion", minion, "a boss's trident", bosses));
            for (Entity e : List.of(own, ownerGone, boat, stand, frame, minion, bosses)) h.assertTrue(level.addFreshEntity(e), "added: " + e);
            b.hurt(b.damageSources().genericKill(), Float.MAX_VALUE); // the first boss beaten: the pause comes
            b.discard();
        });
    }

    /**
     * Final fix 2: the kit's cleanup of an arena (TrialTestKit.clearArena) sweeps what lies in it even once its chunks are
     * no longer tracked. When a test is its batch's last, the runner's own listener, called before the kit's, lets every
     * forced chunk go and places the next batch, whose ground it loads at once: by the time the kit's cleanup runs, the
     * arena's chunks have dropped below entity tracking, and a sweep that sees only tracked chunks missed the things left
     * there (the item frame pauseSparesThePlayersThings hangs, spared at the pause). The chunk then saved them, and the
     * next run at that slot loaded them again: an earlier run's frame on the pillar kept that test's own from hanging.
     * Here, as the runner does it: a colosseum with an item frame on its pillar and an armor stand, its chunks let go
     * and a far chunk forced (the next batch's ground), the frame then hidden from the level's lookups but still in its
     * chunk; the cleanup discards both, clears the template and lets the chunks go.
     */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_cleanup_untracked", timeoutTicks = 100)
    public static void theCleanupSweepsAnArenaItsBatchLetGo(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos c = TrialTestKit.grid(TrialTestKit.K_CLEANUP_UNTRACKED).centre(0);
        h.assertTrue(TrialArena.place(level, c), "the colosseum placed");
        TrialArena.force(level, c, true);
        CoreTests.untilTheyTick(level, c.getX() >> 4, c.getZ() >> 4, 2);
        BlockPos pillar = c.offset(TrialArena.pillars().get(0));
        ItemFrame frame = new ItemFrame(level, pillar.offset(-2, 1, 0), Direction.WEST);
        ArmorStand stand = new ArmorStand(level, c.getX() + 0.5, c.getY(), c.getZ() + 6.5);
        for (Entity e : List.of(frame, stand)) h.assertTrue(level.addFreshEntity(e), "added: " + e);
        ChunkPos next = new ChunkPos(c.getX() >> 4, (c.getZ() - 65_536) >> 4); // far from every grid (their z from 20000 up)
        TrialTestKit.afterTest(h, () -> { // should the test fail midway: the instances themselves, then the arena
            frame.discard();
            stand.discard();
            level.setChunkForced(next.x, next.z, false);
            TrialTestKit.clearArena(level, c);
        });
        // A few ticks on, the place's own temporary chunk tickets gone, as the runner does it when a batch's last test is
        // done: the arena's forced chunks let go, then the next batch's ground loaded, which applies the chunk tickets.
        h.runAfterDelay(5, () -> {
            TrialArena.force(level, c, false);
            level.setChunkForced(next.x, next.z, true);
            h.assertTrue(level.getEntities((Entity) null, TrialArena.box(c), e -> e == frame).isEmpty(),
                    "the arena's chunks no longer tracked: the frame hidden from the level's lookups");
            h.assertFalse(frame.isRemoved(), "yet still in its chunk, which would save it");
            TrialTestKit.clearArena(level, c);
            CoreTests.eq(h, Entity.RemovalReason.DISCARDED, frame.getRemovalReason(), "the frame discarded by the cleanup");
            CoreTests.eq(h, Entity.RemovalReason.DISCARDED, stand.getRemovalReason(), "the armor stand discarded by the cleanup");
            h.assertTrue(level.getBlockState(pillar).isAir(), "the template's box cleared");
            h.assertFalse(level.getForcedChunks().contains(ChunkPos.asLong(c.getX() >> 4, c.getZ() >> 4)), "its chunks let go");
            h.succeed();
        });
    }

    /** The game times the bosses of a listed run joined the level, in order, by run ({@link #NOTE_JOIN}). */
    private static final Map<UUID, List<Long>> JOINS = new ConcurrentHashMap<>();
    /** Notes a listed run's boss joining (a join no listener cancelled; not a guard). One instance, so the bus can unregister it. */
    private static final Consumer<EntityJoinLevelEvent> NOTE_JOIN = e -> {
        if (!(e.getEntity() instanceof CelestialBoss b) || !b.inRush() || b.minorBoss()) return;
        List<Long> times = JOINS.get(b.rushRun());
        if (times != null) times.add(e.getLevel().getGameTime());
    };

    /**
     * Decision D13: nobody left in the arena while bosses remain: the run fails, its boss goes, the costs are spent, the
     * roster is told. The player who stepped out of the arena's box in its level is brought back to the altar (in the
     * trial dimension, out of the box is the void).
     */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_flow_failure", timeoutTicks = 200)
    public static void runFailsWhenNobodyIsLeft(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        GlobalPos altar = TrialTestKit.altar(h);
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 5.5));
        TrialTestKit.unlock(p, Rush.STARS, 0);
        TrialTestKit.seals(p, 3);
        TrialRun run = TrialTestKit.start(h, p, altar, Rush.STARS, AscensionTier.I, TrialTestKit.K_FLOW_FAILURE);
        CelestialBoss[] boss = {null};
        h.onEachTick(() -> {
            if (boss[0] != null || run.phase() != TrialRun.Phase.FIGHT || run.currentBoss(level) == null) return;
            boss[0] = run.currentBoss(level);
            Vec3 away = h.absoluteVec(new Vec3(8.5, 2, 3.5));
            p.teleportTo(away.x, away.y, away.z); // out of the arena in the same level
        });
        h.succeedWhen(() -> {
            h.assertTrue(boss[0] != null, "the player left during a fight");
            h.assertTrue(TrialRuns.get(level.getServer()).byId(run.id()) == null, "the run failed");
            h.assertTrue(boss[0].isRemoved(), "its boss is gone");
            CoreTests.eq(h, 0, AscensionAltar.seals(p), "the costs are spent");
            CoreTests.eq(h, List.of(), PendingItems.get(level.getServer()).of(p.getUUID()), "and not refunded");
            h.assertTrue(Bosses2Tests.received(p, "trial.celestialascent.failed"), "the roster is told");
            h.assertFalse(level.getForcedChunks().contains(ChunkPos.asLong(run.centre().getX() >> 4, run.centre().getZ() >> 4)), "its chunks let go");
            h.assertTrue(p.position().distanceTo(TrialAltarBlock.standBeside(level, altar.pos())) < 0.01,
                    "out of the box in the run's level: brought back to the altar, " + p.position());
            h.assertTrue(Bosses2Tests.received(p, "trial.celestialascent.left_arena"), "told why: they left the arena (final fix)");
        });
    }

    /** A boss gone without a death (discarded) comes again after TrialFlow.MISSING_TICKS: the same boss, a new entity. */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_flow_missing", timeoutTicks = 200)
    public static void bossGoneWithoutADeathComesAgain(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        GlobalPos altar = TrialTestKit.altar(h);
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 5.5));
        TrialTestKit.unlock(p, Rush.STARS, 0);
        TrialTestKit.seals(p, 3);
        TrialRun run = TrialTestKit.start(h, p, altar, Rush.STARS, AscensionTier.I, TrialTestKit.K_FLOW_MISSING);
        UUID[] first = {null};
        long[] gone = {-1}, came = {-1};
        h.onEachTick(() -> {
            CelestialBoss b = run.currentBoss(level);
            if (first[0] != null) { // when the boss is there again (succeedWhen retries, so it cannot time this itself)
                if (came[0] < 0 && b != null && !b.getUUID().equals(first[0])) {
                    came[0] = level.getGameTime();
                    h.assertTrue(came[0] - gone[0] > TrialFlow.MISSING_TICKS, "not before the missing time: back " + (came[0] - gone[0]) + " ticks after");
                }
                return;
            }
            if (run.phase() != TrialRun.Phase.FIGHT || b == null) return;
            first[0] = b.getUUID();
            gone[0] = level.getGameTime();
            b.discard();
        });
        h.succeedWhen(() -> {
            h.assertTrue(first[0] != null, "the first boss came and went");
            CelestialBoss again = run.currentBoss(level);
            h.assertTrue(again != null && !again.getUUID().equals(first[0]), "a boss is there again");
            h.assertTrue(came[0] - gone[0] > TrialFlow.MISSING_TICKS, "not before the missing time: back " + (came[0] - gone[0]) + " ticks after");
            CoreTests.eq(h, 0, run.bossIndex(), "still the first boss of the rush");
            CoreTests.eq(h, Rush.STARS.bosses().get(0), BuiltInRegistries.ENTITY_TYPE.getKey(again.getType()), "the Astral Seraph again");
            CoreTests.eq(h, 1, level.getEntitiesOfClass(CelestialBoss.class, TrialArena.box(run.centre())).size(), "one boss in the arena, not two");
        });
    }

    /**
     * Decision F, the winners held at the last boss's death: everyone leaving the arena while it plays its death scene
     * fails nothing. The run waits for its removal and wins then, its line going to the held winner; with nobody left to
     * return, it ends.
     */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_flow_won_empty", timeoutTicks = 300)
    public static void winHeldWhenEveryoneLeavesDuringTheLastDeath(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        TrialTestKit.clearBestTimes(h, Rush.STARS, AscensionTier.I); // the win enters a best time
        GlobalPos altar = TrialTestKit.altar(h);
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 5.5));
        TrialTestKit.unlock(p, Rush.STARS, 0);
        TrialTestKit.seals(p, 3);
        TrialRun run = TrialTestKit.start(h, p, altar, Rush.STARS, AscensionTier.I, TrialTestKit.K_FLOW_WON_EMPTY);
        CelestialBoss[] last = {null};
        boolean[] waited = {false};
        h.onEachTick(() -> {
            if (last[0] != null) {
                if (waited[0] || !run.active().isEmpty()) return;
                waited[0] = true; // the player is out, the last boss dying: the run must still be there
                h.assertTrue(TrialRuns.get(level.getServer()).byId(run.id()) != null, "the run waits for the last boss's removal");
                h.assertFalse(Bosses2Tests.received(p, "trial.celestialascent.failed"), "no failure");
                CoreTests.eq(h, TrialRun.Phase.FIGHT, run.phase(), "still the last fight, its death scene playing");
                last[0].discard(); // the end of its death scene
                return;
            }
            if (run.phase() != TrialRun.Phase.FIGHT) return;
            CelestialBoss b = run.currentBoss(level);
            if (b == null || !b.isAlive() || b.tickCount < 1) return;
            b.hurt(b.damageSources().genericKill(), Float.MAX_VALUE);
            if (!run.lastBoss()) {
                b.discard();
                return;
            }
            last[0] = b; // its death scene plays; the player leaves the arena meanwhile
            h.assertTrue(b.isDeadOrDying() && !b.isRemoved(), "the last boss is dying");
            Vec3 away = h.absoluteVec(new Vec3(8.5, 2, 3.5));
            p.teleportTo(away.x, away.y, away.z);
        });
        h.succeedWhen(() -> {
            h.assertTrue(waited[0], "everyone left during the last death scene");
            h.assertTrue(TrialRuns.get(level.getServer()).byId(run.id()) == null, "the run is over");
            h.assertTrue(Bosses2Tests.received(p, "trial.celestialascent.won"), "won all the same: the line to the held winner");
            h.assertFalse(Bosses2Tests.received(p, "trial.celestialascent.failed"), "never failed");
            h.assertTrue(run.timeTicks() >= 0, "its time taken");
            h.assertFalse(level.getForcedChunks().contains(ChunkPos.asLong(run.centre().getX() >> 4, run.centre().getZ() >> 4)), "its chunks let go");
        });
    }

    /**
     * A dead boss that never goes (its death scene held: its entity never ticks it out) holds no run for good: past
     * TrialFlow.DEATH_WAIT after its death it is taken away and the pause comes, then the next boss.
     */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_flow_corpse", timeoutTicks = 400)
    public static void deadBossThatNeverGoesIsTakenAway(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        GlobalPos altar = TrialTestKit.altar(h);
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 5.5));
        TrialTestKit.unlock(p, Rush.STARS, 0);
        TrialTestKit.seals(p, 3);
        TrialRun run = TrialTestKit.start(h, p, altar, Rush.STARS, AscensionTier.I, TrialTestKit.K_FLOW_CORPSE);
        CelestialBoss[] corpse = {null};
        long[] died = {-1}, taken = {-1};
        h.onEachTick(() -> {
            if (corpse[0] != null) {
                if (!corpse[0].isRemoved()) corpse[0].deathTime = 0; // its death scene never ends by itself
                else if (taken[0] < 0) {
                    taken[0] = level.getGameTime();
                    h.assertTrue(taken[0] - died[0] > TrialFlow.DEATH_WAIT, "not before the death wait: taken " + (taken[0] - died[0]) + " ticks after its death");
                }
                return;
            }
            if (run.phase() != TrialRun.Phase.FIGHT) return;
            CelestialBoss b = run.currentBoss(level);
            if (b == null || !b.isAlive() || b.tickCount < 1) return;
            b.hurt(b.damageSources().genericKill(), Float.MAX_VALUE);
            corpse[0] = b;
            died[0] = level.getGameTime();
        });
        h.succeedWhen(() -> {
            h.assertTrue(corpse[0] != null && corpse[0].isRemoved(), "the dead boss was taken away");
            CoreTests.eq(h, 1, run.bossIndex(), "the next boss's turn");
            CelestialBoss next = run.currentBoss(level);
            h.assertTrue(next != null && next.isAlive(), "the next boss came");
            CoreTests.eq(h, Rush.STARS.bosses().get(1), BuiltInRegistries.ENTITY_TYPE.getKey(next.getType()), "the Nebula Leviathan");
            h.assertTrue(taken[0] - died[0] > TrialFlow.DEATH_WAIT, "not before the death wait: taken " + (taken[0] - died[0]) + " ticks after its death");
        });
    }

    /**
     * A boss's death noted by its run and then undone (a later listener brings it back: its health above 0 again) is
     * forgotten: the run fights it on, so neither its removal nor TrialFlow.DEATH_WAIT counts a living boss as beaten.
     */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_flow_undone", timeoutTicks = 200)
    public static void deathUndoneIsForgotten(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        GlobalPos altar = TrialTestKit.altar(h);
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 5.5));
        TrialTestKit.unlock(p, Rush.STARS, 0);
        TrialTestKit.seals(p, 3);
        TrialRun run = TrialTestKit.start(h, p, altar, Rush.STARS, AscensionTier.I, TrialTestKit.K_FLOW_UNDONE);
        CelestialBoss[] boss = {null};
        long[] undone = {-1};
        h.onEachTick(() -> {
            if (boss[0] != null) {
                if (level.getGameTime() <= undone[0]) return;
                // a server tick (TrialFlow's step) has passed since its death was noted and undone
                CoreTests.eq(h, -1L, run.deathTick(), "its death forgotten");
                CoreTests.eq(h, TrialRun.Phase.FIGHT, run.phase(), "still its fight");
                h.assertTrue(run.currentBoss(level) == boss[0] && boss[0].isAlive(), "the same boss, alive, fought on");
                CoreTests.eq(h, 0, run.bossIndex(), "no next boss");
                h.assertTrue(run.startTick() >= 0, "the clock keeps its start");
                h.succeed();
                return;
            }
            if (run.phase() != TrialRun.Phase.FIGHT) return;
            CelestialBoss b = run.currentBoss(level);
            if (b == null || !b.isAlive() || b.tickCount < 1) return;
            b.hurt(b.damageSources().genericKill(), Float.MAX_VALUE);
            h.assertTrue(run.deathTick() >= 0, "its death noted");
            b.setHealth(b.getMaxHealth()); // undone after the run noted it
            boss[0] = b;
            undone[0] = level.getGameTime();
        });
    }
}

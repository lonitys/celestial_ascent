package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.ascension.AscensionAltar;
import com.celestialascent.boss.ascension.AscensionItems;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.core.Travel;
import com.celestialascent.progress.Progress;
import com.celestialascent.trial.ArenaKind;
import com.celestialascent.trial.PendingItems;
import com.celestialascent.trial.Rush;
import com.celestialascent.trial.RunArena;
import com.celestialascent.trial.TrialAltarBlock;
import com.celestialascent.trial.TrialArena;
import com.celestialascent.trial.TrialRun;
import com.celestialascent.trial.TrialRuns;
import com.celestialascent.trial.TrialTimings;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.ThrownTrident;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityMountEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/**
 * The Great Rush's move into the Zenith when it fails (B3b spec §4.2, decision K): one player's move, every move, the
 * Zenith's level gone; and the players' pets at the move. A move is made to fail in the one test level as another mod's
 * broken listener would: the player rides a pig in the colosseum, and the dismount that every teleport starts with
 * throws once.
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class GreatRushMoveTests {
    static final String MOVE = "b3b_rush_move";

    /** The players whose next dismount throws (once each). */
    private static final Set<UUID> THROW_ONCE = ConcurrentHashMap.newKeySet();
    private static final Consumer<EntityMountEvent> THROWS = e -> {
        if (e.isDismounting() && THROW_ONCE.remove(e.getEntityMounting().getUUID())) {
            throw new IllegalStateException("a broken dismount listener (test)");
        }
    };
    /** The running tests that use {@link #THROWS} (one batch: they run together): on the bus from the first to the last. */
    private static int throwing;

    /** Whether the chunk holding {@code at} is force-loaded in {@code level}. */
    private static boolean forced(ServerLevel level, BlockPos at) {
        return level.getForcedChunks().contains(ChunkPos.asLong(at.getX() >> 4, at.getZ() >> 4));
    }

    /**
     * {@code p} on a pig where it stands, its next dismount throwing once: its move into the Zenith fails, the return to the
     * altar after it does not. The listener stays on the bus while a test of this batch needs it.
     */
    private static Pig onAPig(GameTestHelper h, ServerPlayer p) {
        Pig pig = EntityType.PIG.create(h.getLevel());
        pig.moveTo(p.getX(), p.getY(), p.getZ());
        h.getLevel().addFreshEntity(pig);
        h.assertTrue(p.startRiding(pig, true), "on the pig");
        if (throwing++ == 0) NeoForge.EVENT_BUS.addListener(EventPriority.NORMAL, false, EntityMountEvent.class, THROWS);
        THROW_ONCE.add(p.getUUID());
        TrialTestKit.afterTest(h, () -> {
            THROW_ONCE.remove(p.getUUID());
            if (--throwing == 0) NeoForge.EVENT_BUS.unregister(THROWS);
        });
        return pig;
    }

    /** The run at the Void Sovereign's pause, which ends at its next step: the move into the Zenith. */
    private static void toTheMove(GameTestHelper h, TrialRun run) {
        for (int i = 0; i < 9; i++) run.nextBoss();
        run.pausing(h.getLevel().getGameTime());
    }

    /**
     * One move fails: the friend is out of the run, back at the altar and told so once by the move's own line; the run
     * goes on with the starter in the Zenith, its chunks forced and the colosseum's let go. The colosseum is swept (the
     * pig goes), but the players' own things there are theirs still, as at every pause: the starter's thrown stack is
     * owed to them (in the Zenith, an arena, it waits for their return), the friend's trident is in the friend's hands
     * (handed over at their return), and a stack nobody threw is gone.
     */
    @GameTest(template = CoreTests.FLOOR, batch = MOVE, timeoutTicks = 200)
    public static void aFailedMoveSendsThatPlayerHome(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        GlobalPos altar = TrialTestKit.altar(h);
        ServerPlayer p = GreatRushRunTests.ready(h, "move-one");
        ServerPlayer friend = TrialTestKit.playerOnFloor(h, new Vec3(10.5, 2, 8.5));
        Progress.recordKill(friend, TrialRun.ZENITH_BOSS); // the Great Rush takes only those who have beaten him
        TrialRun run = TrialTestKit.startGreat(h, p, altar, AscensionTier.I, TrialTestKit.K_MOVE_ONE, TrialTestKit.K_MOVE_ONE_ZENITH);
        h.assertTrue(run != null && run.roster().size() == 2, "both went");
        RunArena colosseum = run.arena(), zenith = run.next();
        h.assertTrue(colosseum.inside(friend.position()), "the friend in the colosseum");
        ItemEntity thrown = new ItemEntity(level, p.getX(), p.getY() + 0.5, p.getZ(), new ItemStack(Items.GOLDEN_APPLE, 3));
        thrown.setThrower(p);
        ItemEntity loose = new ItemEntity(level, p.getX(), p.getY() + 0.5, p.getZ(), new ItemStack(Items.DIRT, 5));
        ThrownTrident trident = new ThrownTrident(level, friend, new ItemStack(Items.TRIDENT));
        trident.setPos(friend.getX() + 1, friend.getY() + 0.5, friend.getZ());
        h.assertTrue(trident.pickup == AbstractArrow.Pickup.ALLOWED, "the friend may pick their trident up");
        for (var e : List.of(thrown, loose, trident)) level.addFreshEntity(e);
        Pig pig = onAPig(h, friend);
        toTheMove(h, run);
        h.succeedWhen(() -> {
            h.assertTrue(run.arena().kind() == ArenaKind.ZENITH, "moved");
            h.assertTrue(zenith.inside(p.position()), "the starter in the Zenith: " + p.position());
            h.assertFalse(run.isActive(friend.getUUID()), "the friend out of the run");
            Vec3 home = TrialAltarBlock.standBeside(level, altar.pos());
            h.assertTrue(friend.position().distanceTo(home) < 1.5, "the friend back at the altar: " + friend.position());
            CoreTests.eq(h, 1, TrialTestKit.receivedCount(friend, "trial.celestialascent.move_failed"), "the friend told, once");
            CoreTests.eq(h, 0, TrialTestKit.receivedCount(friend, "trial.celestialascent.left_arena"), "not as one who left the arena");
            CoreTests.eq(h, 0, TrialTestKit.receivedCount(p, "trial.celestialascent.move_failed"), "the starter, moved, told nothing");
            h.assertTrue(pig.isRemoved(), "the colosseum swept");
            h.assertTrue(TrialRuns.get(level.getServer()).byId(run.id()) == run, "the run goes on");
            h.assertTrue(forced(level, zenith.centre()) && !forced(level, colosseum.centre()), "the Zenith forced, the colosseum let go");
            h.assertTrue(thrown.isRemoved() && loose.isRemoved() && trident.isRemoved(), "nothing left in the colosseum");
            List<ItemStack> owed = PendingItems.get(level.getServer()).of(p.getUUID());
            h.assertTrue(owed.size() == 1 && owed.get(0).is(Items.GOLDEN_APPLE) && owed.get(0).getCount() == 3,
                    "the starter's thrown stack owed to them, kept while they are in the Zenith: " + owed);
            CoreTests.eq(h, 1, friend.getInventory().countItem(Items.TRIDENT), "the friend's trident handed over at their return");
            h.assertTrue(PendingItems.get(level.getServer()).of(friend.getUUID()).isEmpty(), "nothing more owed to the friend");
            CoreTests.eq(h, 0, p.getInventory().countItem(Items.DIRT) + friend.getInventory().countItem(Items.DIRT), "a stack nobody threw is gone");
            PendingItems.get(level.getServer()).take(p.getUUID()); // the test's player goes: nothing kept for it
        });
    }

    /**
     * The players' pets at the move. As B2b keeps them while a run goes on (its sweeps at the arrival's end, at each pause
     * and at the win spare the roster's tamed animals), the starter's wolf, sitting in the colosseum, follows its owner
     * into the Zenith: the same wolf, beside them on the arrival's spots, still theirs and still sitting, and it stays
     * there through the arrival's clearing. The friend's wolf goes with the colosseum's sweep: its owner's move failed,
     * out of the run and back at the altar, as at a run's end. So does a wolf of nobody in the run.
     */
    @GameTest(template = CoreTests.FLOOR, batch = MOVE, timeoutTicks = 200)
    public static void aPetFollowsItsOwnerIntoTheZenith(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        GlobalPos altar = TrialTestKit.altar(h);
        ServerPlayer p = GreatRushRunTests.ready(h, "move-pet");
        ServerPlayer friend = TrialTestKit.playerOnFloor(h, new Vec3(10.5, 2, 8.5));
        Progress.recordKill(friend, TrialRun.ZENITH_BOSS); // the Great Rush takes only those who have beaten him
        TrialRun run = TrialTestKit.startGreat(h, p, altar, AscensionTier.I, TrialTestKit.K_MOVE_PET, TrialTestKit.K_MOVE_PET_ZENITH);
        h.assertTrue(run != null && run.roster().size() == 2, "both went");
        RunArena colosseum = run.arena(), zenith = run.next();
        Wolf own = wolf(h, p.getUUID(), p.position().add(1.5, 0, 0));
        Wolf friends = wolf(h, friend.getUUID(), friend.position().add(1.5, 0, 0));
        Wolf strangers = wolf(h, UUID.randomUUID(), p.position().add(-1.5, 0, 0));
        for (Wolf w : List.of(own, friends, strangers)) h.assertTrue(colosseum.inside(w.position()), "each wolf in the colosseum");
        UUID ownId = own.getUUID();
        onAPig(h, friend);
        toTheMove(h, run);
        h.succeedWhen(() -> {
            h.assertTrue(run.arena().kind() == ArenaKind.ZENITH && run.phase() == TrialRun.Phase.FIGHT, "moved, the arrival over");
            h.assertTrue(zenith.inside(p.position()), "the starter in the Zenith: " + p.position());
            Entity pet = level.getEntity(ownId);
            h.assertTrue(pet instanceof Wolf w && w.isAlive() && p.getUUID().equals(w.getOwnerUUID()) && w.isOrderedToSit(),
                    "the starter's wolf alive, still theirs and sitting: " + pet);
            h.assertTrue(zenith.inside(pet.position()) && pet.position().distanceTo(p.position()) < 1.5,
                    "in the Zenith beside its owner: " + pet.position() + ", its owner at " + p.position());
            h.assertFalse(run.isActive(friend.getUUID()), "the friend out of the run");
            h.assertTrue(friends.isRemoved(), "the friend's wolf swept with the colosseum");
            h.assertTrue(strangers.isRemoved(), "a wolf of nobody in the run swept");
        });
    }

    /**
     * A tamed wolf of {@code owner} at {@code at}, ordered to sit: only the move takes it along (in one level a pet that
     * walks would follow its owner by itself). Discarded when the test ends.
     */
    private static Wolf wolf(GameTestHelper h, UUID owner, Vec3 at) {
        Wolf w = EntityType.WOLF.create(h.getLevel());
        w.moveTo(at.x, at.y, at.z);
        w.setTame(true, false);
        w.setOwnerUUID(owner);
        w.setOrderedToSit(true);
        w.setInSittingPose(true);
        h.assertTrue(h.getLevel().addFreshEntity(w), "the wolf added");
        TrialTestKit.afterTest(h, w::discard);
        return w;
    }

    /**
     * Every move fails: nobody reached the Zenith, a technical failure and not the players' play, so the run is called off
     * with its refund: the starter back at the altar with the Great Rush's seals, told the abort's line and no other, both
     * arenas let go and the run gone.
     */
    @GameTest(template = CoreTests.FLOOR, batch = MOVE, timeoutTicks = 200)
    public static void everyMoveFailedCallsTheRunOff(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        GlobalPos altar = TrialTestKit.altar(h);
        ServerPlayer p = GreatRushRunTests.ready(h, "move-all");
        TrialRun run = TrialTestKit.startGreat(h, p, altar, AscensionTier.I, TrialTestKit.K_MOVE_ALL, TrialTestKit.K_MOVE_ALL_ZENITH);
        h.assertTrue(run != null, "started");
        CoreTests.eq(h, 0, AscensionAltar.seals(p), "its seals paid");
        RunArena colosseum = run.arena(), zenith = run.next();
        onAPig(h, p);
        toTheMove(h, run);
        h.succeedWhen(() -> {
            h.assertTrue(TrialRuns.get(level.getServer()).byId(run.id()) == null, "the run is over");
            CoreTests.eq(h, 1, TrialTestKit.receivedCount(p, "trial.celestialascent.aborted"), "called off");
            CoreTests.eq(h, 0, TrialTestKit.receivedCount(p, "trial.celestialascent.failed"), "not failed: nobody's play lost it");
            CoreTests.eq(h, 0, TrialTestKit.receivedCount(p, "trial.celestialascent.move_failed"), "the abort's line only");
            CoreTests.eq(h, Rush.GREAT.seals(), AscensionAltar.seals(p), "the refund: its seals back");
            Vec3 home = TrialAltarBlock.standBeside(level, altar.pos());
            h.assertTrue(p.position().distanceTo(home) < 1.5, "back at the altar: " + p.position());
            h.assertFalse(forced(level, zenith.centre()) || forced(level, colosseum.centre()), "both let go");
        });
    }

    /** The Zenith's level gone at the move: aborted before the swap, with its refund; both arenas let go, the run removed. */
    @GameTest(template = CoreTests.FLOOR, batch = MOVE, timeoutTicks = 200)
    public static void theZenithGoneAtTheMoveCallsTheRunOff(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        GlobalPos altar = TrialTestKit.altar(h);
        ServerPlayer p = GreatRushRunTests.ready(h, "move-gone");
        BlockPos c = TrialTestKit.grid(TrialTestKit.K_MOVE_GONE).centre(0);
        h.assertTrue(TrialArena.place(level, c), "colosseum placed");
        RunArena colosseum = new RunArena(ArenaKind.COLOSSEUM, level.dimension(), 0, c);
        RunArena gone = new RunArena(ArenaKind.ZENITH, TrialTestKit.NOWHERE, 0, BlockPos.ZERO);
        p.getInventory().clearContent();
        TrialRun run = new TrialRun(UUID.randomUUID(), altar, colosseum, TrialRun.Kind.RUSH, Rush.GREAT, AscensionTier.I, TrialTimings.FAST,
                p.getUUID(), List.of(new ItemStack(AscensionItems.SEAL.get(), Rush.GREAT.seals())), List.of(p.getUUID()), level.getGameTime(), gone);
        h.assertTrue(TrialRuns.get(level.getServer()).add(run), "added");
        colosseum.force(level, true);
        TrialTestKit.held(h, run);
        Travel.teleport(p, level, colosseum.arrival(0), 0f, 0f);
        toTheMove(h, run);
        h.succeedWhen(() -> {
            h.assertTrue(TrialRuns.get(level.getServer()).byId(run.id()) == null, "the run is over");
            CoreTests.eq(h, 1, TrialTestKit.receivedCount(p, "trial.celestialascent.aborted"), "aborted");
            CoreTests.eq(h, Rush.GREAT.seals(), AscensionAltar.seals(p), "the refund");
            Vec3 home = TrialAltarBlock.standBeside(level, altar.pos());
            h.assertTrue(p.position().distanceTo(home) < 1.5, "back at the altar: " + p.position());
            h.assertFalse(forced(level, c), "the colosseum let go");
        });
    }
}

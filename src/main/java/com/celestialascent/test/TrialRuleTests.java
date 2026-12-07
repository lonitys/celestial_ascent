package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.ascension.AscensionAltar;
import com.celestialascent.boss.ascension.AscensionItems;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.core.ModConfig;
import com.celestialascent.core.Travel;
import com.celestialascent.titans.FrostTitan;
import com.celestialascent.titans.Titans;
import com.celestialascent.trial.PendingItems;
import com.celestialascent.trial.Rush;
import com.celestialascent.trial.TrialAltarBlock;
import com.celestialascent.trial.TrialArena;
import com.celestialascent.trial.TrialEvents;
import com.celestialascent.trial.TrialFlow;
import com.celestialascent.trial.TrialRun;
import com.celestialascent.trial.TrialRuns;
import com.celestialascent.trial.TrialStash;
import com.celestialascent.trial.TrialTimings;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RespawnAnchorBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/** The Trial's rules (B2b decisions D9, D11, D12, D14, D15, D17): death, leaving, no building, the stop, the beacon, the switch. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class TrialRuleTests {
    private TrialRuleTests() {}

    /** A Stars run at tier I from the test's altar with its starter and a friend, on grid {@code k}. */
    static TrialRun runWithFriend(GameTestHelper h, GlobalPos altar, ServerPlayer starter, ServerPlayer friend, int k) {
        TrialTestKit.unlock(starter, Rush.STARS, 0);
        TrialTestKit.seals(starter, 3);
        TrialRun run = TrialTestKit.start(h, starter, altar, Rush.STARS, AscensionTier.I, k);
        h.assertTrue(run != null && run.isActive(friend.getUUID()), "the run started with the friend");
        return run;
    }

    /** Decision D11: a death in a run drops nothing, keeps every slot and the XP, respawns beside the altar; the others fight on. */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_death_keeps", timeoutTicks = 100)
    public static void deathInARunKeepsEverything(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        GlobalPos altar = TrialTestKit.altar(h);
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 5.5));
        ServerPlayer friend = TrialTestKit.playerOnFloor(h, new Vec3(11.5, 2, 8.5));
        TrialRun run = runWithFriend(h, altar, p, friend, TrialTestKit.K_DEATH);
        Inventory inv = p.getInventory();
        inv.setItem(0, new ItemStack(Items.DIAMOND_SWORD));
        inv.setItem(39, new ItemStack(Items.DIAMOND_HELMET));
        inv.setItem(40, new ItemStack(Items.SHIELD));
        p.experienceLevel = 5;
        p.totalExperience = 55;
        BlockPos died = p.blockPosition();
        p.hurt(p.damageSources().genericKill(), Float.MAX_VALUE);
        h.assertTrue(p.isDeadOrDying(), "the player died");
        h.assertTrue(inv.isEmpty(), "nothing left in the inventory to drop");
        CoreTests.eq(h, 0, level.getEntitiesOfClass(ItemEntity.class, new AABB(died).inflate(4)).size(), "nothing dropped");
        CoreTests.eq(h, 0, level.getEntitiesOfClass(ExperienceOrb.class, new AABB(died).inflate(4)).size(), "no XP dropped");
        CoreTests.eq(h, Optional.of(altar), TrialStash.get(p).altar(), "kept with the run's altar");
        h.assertFalse(run.isActive(p.getUUID()), "out of the run");
        h.assertTrue(run.isActive(friend.getUUID()) && TrialRuns.get(level.getServer()).byId(run.id()) != null, "the others fight on");
        ServerPlayer back = level.getServer().getPlayerList().respawn(p, false, Entity.RemovalReason.KILLED);
        h.assertTrue(back.level() == level && back.position().distanceTo(TrialAltarBlock.standBeside(level, altar.pos())) < 0.01,
                "respawned beside the altar: " + back.position());
        Inventory now = back.getInventory();
        h.assertTrue(now.getItem(0).is(Items.DIAMOND_SWORD) && now.getItem(39).is(Items.DIAMOND_HELMET) && now.getItem(40).is(Items.SHIELD),
                "every stack back in its own slot");
        CoreTests.eq(h, 5, back.experienceLevel, "the XP back");
        h.assertTrue(TrialStash.get(back).isEmpty(), "the stash emptied");
        h.succeed();
    }

    /** Decision D11: with the altar gone the respawn is the normal one; everything comes back all the same. */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_death_altar_gone", timeoutTicks = 100)
    public static void deathWithTheAltarGoneRespawnsAsUsual(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        GlobalPos altar = TrialTestKit.altar(h);
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 5.5));
        ServerPlayer friend = TrialTestKit.playerOnFloor(h, new Vec3(11.5, 2, 8.5));
        runWithFriend(h, altar, p, friend, TrialTestKit.K_DEATH_GONE);
        p.getInventory().setItem(0, new ItemStack(Items.DIAMOND_SWORD));
        p.hurt(p.damageSources().genericKill(), Float.MAX_VALUE);
        Vec3 beside = TrialAltarBlock.standBeside(level, altar.pos());
        h.setBlock(new BlockPos(8, 2, 8), Blocks.AIR); // the altar is gone
        ServerPlayer back = level.getServer().getPlayerList().respawn(p, false, Entity.RemovalReason.KILLED);
        h.assertTrue(back.position().distanceTo(beside) > 0.5, "the normal respawn point, not the altar's: " + back.position());
        h.assertTrue(back.getInventory().getItem(0).is(Items.DIAMOND_SWORD), "everything back all the same");
        h.succeed();
    }

    /**
     * Items owed to a player who logs in dead (they quit on the death screen) wait for the respawn: given to the dead
     * player, they would be lost with it (restoreFrom copies an inventory only under keepInventory).
     */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_leave_dead", timeoutTicks = 100)
    public static void owedItemsWaitForTheRespawn(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 5.5));
        PendingItems owed = PendingItems.get(level.getServer());
        owed.add(p.getUUID(), List.of(new ItemStack(AscensionItems.SEAL.get())));
        TrialTestKit.afterTest(h, () -> PendingItems.get(level.getServer()).take(p.getUUID()));
        p.hurt(p.damageSources().genericKill(), Float.MAX_VALUE);
        h.assertTrue(p.isDeadOrDying(), "the player is dead, as one who logs in on the death screen");
        NeoForge.EVENT_BUS.post(new PlayerEvent.PlayerLoggedInEvent(p)); // the login (TrialEvents.welcome)
        CoreTests.eq(h, 0, p.getInventory().countItem(AscensionItems.SEAL.get()), "nothing given to the dead player");
        CoreTests.eq(h, 1, owed.of(p.getUUID()).size(), "still owed");
        ServerPlayer back = level.getServer().getPlayerList().respawn(p, false, Entity.RemovalReason.KILLED);
        CoreTests.eq(h, 1, back.getInventory().countItem(AscensionItems.SEAL.get()), "handed over at the respawn");
        CoreTests.eq(h, List.of(), owed.of(p.getUUID()), "nothing owed any more");
        h.succeed();
    }

    /** Decision D12: a logout leaves the run with a pending return; the next login puts the player at the altar. */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_leave_logout", timeoutTicks = 100)
    public static void logoutReturnsToTheAltarAtTheNextLogin(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        GlobalPos altar = TrialTestKit.altar(h);
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 5.5));
        ServerPlayer friend = TrialTestKit.playerOnFloor(h, new Vec3(11.5, 2, 8.5));
        TrialRun run = runWithFriend(h, altar, p, friend, TrialTestKit.K_LOGOUT);
        GameProfile profile = friend.getGameProfile();
        level.getServer().getPlayerList().remove(friend);
        h.assertFalse(run.isActive(profile.getId()), "out of the run");
        CoreTests.eq(h, altar, TrialRuns.get(level.getServer()).pendingReturns().get(profile.getId()), "a pending return to the altar");
        h.assertTrue(TrialRuns.get(level.getServer()).byId(run.id()) != null && run.isActive(p.getUUID()), "the run goes on");
        ServerPlayer again = TrialTestKit.login(h, profile);
        h.assertTrue(again.position().distanceTo(TrialAltarBlock.standBeside(level, altar.pos())) < 0.01, "back at the altar: " + again.position());
        h.assertFalse(TrialRuns.get(level.getServer()).pendingReturns().containsKey(profile.getId()), "the return is done");
        h.assertTrue(Bosses2Tests.received(again, "trial.celestialascent.returned"), "with a line saying so");
        h.succeed();
    }

    /** Decision D12: a player who goes to another level by any means is out; the run goes on. */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_leave_level", timeoutTicks = 100)
    public static void leavingTheLevelLeavesTheRun(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        GlobalPos altar = TrialTestKit.altar(h);
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 5.5));
        ServerPlayer friend = TrialTestKit.playerOnFloor(h, new Vec3(11.5, 2, 8.5));
        TrialRun run = runWithFriend(h, altar, p, friend, TrialTestKit.K_LEVEL);
        ServerLevel nether = level.getServer().getLevel(Level.NETHER);
        friend.teleportTo(nether, 0.5, 100, 0.5, 0, 0);
        h.assertTrue(friend.level() == nether, "the friend went to the Nether");
        h.assertFalse(run.isActive(friend.getUUID()), "and is out of the run");
        h.assertTrue(run.isActive(p.getUUID()), "the starter fights on");
        h.succeed();
    }

    /** Decision D9: in an arena no survival player breaks, places or empties a bucket; outside one, or in creative, they may. */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_build", timeoutTicks = 100)
    public static void noBuildingInTheArena(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        GlobalPos altar = TrialTestKit.altar(h);
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 5.5));
        TrialTestKit.unlock(p, Rush.STARS, 0);
        TrialTestKit.seals(p, 3);
        TrialRun run = TrialTestKit.start(h, p, altar, Rush.STARS, AscensionTier.I, TrialTestKit.K_BUILD);
        BlockPos floor = run.centre().offset(3, -1, 3);
        h.assertTrue(NeoForge.EVENT_BUS.post(new BlockEvent.BreakEvent(level, floor, level.getBlockState(floor), p)).isCanceled(),
                "a survival player breaks nothing in the arena");
        h.assertTrue(NeoForge.EVENT_BUS.post(new BlockEvent.EntityPlaceEvent(BlockSnapshot.create(level.dimension(), level, floor.above()),
                level.getBlockState(floor), p)).isCanceled(), "nor places a block");
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.WATER_BUCKET));
        h.assertTrue(NeoForge.EVENT_BUS.post(new PlayerInteractEvent.RightClickItem(p, InteractionHand.MAIN_HAND)).isCanceled(), "nor empties a bucket");
        ServerPlayer outside = TrialTestKit.playerOnFloor(h, new Vec3(3.5, 2, 3.5));
        BlockPos testFloor = h.absolutePos(new BlockPos(3, 1, 3));
        h.assertFalse(NeoForge.EVENT_BUS.post(new BlockEvent.BreakEvent(level, testFloor, level.getBlockState(testFloor), outside)).isCanceled(),
                "outside every arena, building is free");
        p.setGameMode(GameType.CREATIVE);
        h.assertFalse(NeoForge.EVENT_BUS.post(new BlockEvent.BreakEvent(level, floor, level.getBlockState(floor), p)).isCanceled(), "a creative player may");
        h.succeed();
    }

    /** Players whose death {@link #SAVE_FIRST} cancels: first of all listeners, before the Trial sees it. */
    private static final Set<UUID> SAVED_FIRST = ConcurrentHashMap.newKeySet();
    /** Players whose death {@link #SAVE_LAST} cancels: last, after the Trial's own LOWEST listener took the stash. */
    private static final Set<UUID> SAVED_LAST = ConcurrentHashMap.newKeySet();
    /** As a mod that saves a dying player would (one instance each, so the bus can unregister them). */
    private static final Consumer<LivingDeathEvent> SAVE_FIRST = e -> save(e, SAVED_FIRST);
    private static final Consumer<LivingDeathEvent> SAVE_LAST = e -> save(e, SAVED_LAST);

    private static void save(LivingDeathEvent e, Set<UUID> who) {
        if (!who.contains(e.getEntity().getUUID())) return;
        e.setCanceled(true);
        e.getEntity().setHealth(10);
    }

    /**
     * Decision D11 with other listeners: a death another mod cancels before the Trial sees it changes nothing (the player
     * fights on with everything in place); one cancelled after the Trial took the stash (a listener of the same priority
     * registered later) leaves the player alive and out of the run with an empty inventory: at the next server tick they
     * get everything back and go to the altar (TrialEvents.rescueUndoneDeaths).
     */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_death_cancelled", timeoutTicks = 100)
    public static void deathAnotherListenerCancelsLosesNothing(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        GlobalPos altar = TrialTestKit.altar(h);
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 5.5));
        ServerPlayer friend = TrialTestKit.playerOnFloor(h, new Vec3(11.5, 2, 8.5));
        TrialRun run = runWithFriend(h, altar, p, friend, TrialTestKit.K_DEATH_CANCELLED);
        p.getInventory().setItem(0, new ItemStack(Items.DIAMOND_SWORD));
        p.experienceLevel = 5;
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, false, LivingDeathEvent.class, SAVE_FIRST);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, false, LivingDeathEvent.class, SAVE_LAST); // after TrialEvents' own
        try {
            SAVED_FIRST.add(p.getUUID());
            p.hurt(p.damageSources().genericKill(), Float.MAX_VALUE);
            SAVED_FIRST.clear();
            h.assertTrue(p.isAlive(), "saved before the Trial saw the death");
            h.assertTrue(p.getInventory().getItem(0).is(Items.DIAMOND_SWORD) && !p.hasData(TrialStash.TYPE), "nothing stashed, the sword in hand");
            h.assertTrue(run.isActive(p.getUUID()), "still in the run");
            SAVED_LAST.add(p.getUUID());
            p.invulnerableTime = 0; // the first hit's cooldown
            p.hurt(p.damageSources().genericKill(), Float.MAX_VALUE);
        } finally {
            SAVED_FIRST.clear();
            SAVED_LAST.clear();
            NeoForge.EVENT_BUS.unregister(SAVE_FIRST);
            NeoForge.EVENT_BUS.unregister(SAVE_LAST);
        }
        h.assertTrue(p.isAlive(), "saved after the Trial took the death");
        h.assertFalse(run.isActive(p.getUUID()), "out of the run");
        h.assertTrue(p.getInventory().isEmpty() && !TrialStash.get(p).isEmpty(), "everything waits in the stash");
        long saved = level.getGameTime();
        h.succeedWhen(() -> {
            h.assertTrue(level.getGameTime() > saved, "a server tick later");
            h.assertTrue(p.getInventory().getItem(0).is(Items.DIAMOND_SWORD), "the sword back in its slot");
            CoreTests.eq(h, 5, p.experienceLevel, "the XP back");
            h.assertFalse(p.hasData(TrialStash.TYPE), "the stash given back");
            h.assertTrue(p.position().distanceTo(TrialAltarBlock.standBeside(level, altar.pos())) < 0.01, "back at the altar: " + p.position());
            h.assertTrue(run.isActive(friend.getUUID()), "the friend fights on");
        });
    }

    static final String KEEP_RULE = "b2b_death_keep_rule";
    /** The keepInventory rule before {@link #deathWithKeepInventoryKeepsEverythingOnce} changed it, or null. */
    private static Boolean keepBefore;

    /**
     * Decision D11, for any keepInventory value: with the rule on, the respawn copies the emptied inventory and no XP, and
     * the stash brings everything back once (not twice). In a batch of its own: it changes a game rule.
     */
    @GameTest(template = CoreTests.FLOOR, batch = KEEP_RULE, timeoutTicks = 100)
    public static void deathWithKeepInventoryKeepsEverythingOnce(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        GlobalPos altar = TrialTestKit.altar(h);
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 5.5));
        ServerPlayer friend = TrialTestKit.playerOnFloor(h, new Vec3(11.5, 2, 8.5));
        runWithFriend(h, altar, p, friend, TrialTestKit.K_DEATH_KEEP_RULE);
        p.getInventory().setItem(0, new ItemStack(Items.DIAMOND_SWORD));
        p.getInventory().setItem(5, new ItemStack(Items.GOLDEN_APPLE, 3));
        p.experienceLevel = 5;
        GameRules.BooleanValue keep = level.getGameRules().getRule(GameRules.RULE_KEEPINVENTORY);
        keepBefore = keep.get();
        ServerPlayer back;
        try {
            keep.set(true, level.getServer());
            p.hurt(p.damageSources().genericKill(), Float.MAX_VALUE);
            h.assertTrue(p.isDeadOrDying() && p.getInventory().isEmpty() && p.experienceLevel == 0, "everything in the stash, keepInventory on");
            back = level.getServer().getPlayerList().respawn(p, false, Entity.RemovalReason.KILLED);
        } finally {
            restoreKeepInventory(level);
        }
        CoreTests.eq(h, 1, back.getInventory().countItem(Items.DIAMOND_SWORD), "the sword once, not twice");
        CoreTests.eq(h, 3, back.getInventory().countItem(Items.GOLDEN_APPLE), "three apples, not six");
        h.assertTrue(back.getInventory().getItem(0).is(Items.DIAMOND_SWORD) && back.getInventory().getItem(5).is(Items.GOLDEN_APPLE), "each in its own slot");
        CoreTests.eq(h, 5, back.experienceLevel, "the XP once");
        h.assertTrue(back.position().distanceTo(TrialAltarBlock.standBeside(level, altar.pos())) < 0.01, "beside the altar: " + back.position());
        h.succeed();
    }

    @AfterBatch(batch = KEEP_RULE)
    public static void restoreKeepInventory(ServerLevel level) {
        if (keepBefore != null) level.getGameRules().getRule(GameRules.RULE_KEEPINVENTORY).set(keepBefore, level.getServer());
        keepBefore = null;
    }

    /**
     * Decisions D11 and D12: a player who dies in a run and quits on the death screen leaves no pending return (the death
     * took them out of the run); the stash is saved with them, they log in dead (nothing done at that login), and their
     * respawn puts them beside the altar with everything back.
     */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_death_relog", timeoutTicks = 100)
    public static void deathThenQuitKeepsEverythingForTheRespawn(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        GlobalPos altar = TrialTestKit.altar(h);
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 5.5));
        ServerPlayer friend = TrialTestKit.playerOnFloor(h, new Vec3(11.5, 2, 8.5));
        TrialRun run = runWithFriend(h, altar, p, friend, TrialTestKit.K_DEATH_RELOG);
        p.getInventory().setItem(0, new ItemStack(Items.DIAMOND_SWORD));
        p.experienceLevel = 5;
        p.hurt(p.damageSources().genericKill(), Float.MAX_VALUE);
        GameProfile profile = p.getGameProfile();
        level.getServer().getPlayerList().remove(p); // quits on the death screen
        h.assertFalse(TrialRuns.get(level.getServer()).pendingReturns().containsKey(profile.getId()), "no pending return: the death took them out");
        ServerPlayer again = TrialTestKit.login(h, profile);
        h.assertTrue(again.isDeadOrDying(), "logged in dead, on the death screen");
        CoreTests.eq(h, Optional.of(altar), TrialStash.get(again).altar(), "the stash saved with the player");
        h.assertFalse(Bosses2Tests.received(again, "trial.celestialascent.returned"), "no return at a dead player's login");
        ServerPlayer back = level.getServer().getPlayerList().respawn(again, false, Entity.RemovalReason.KILLED);
        h.assertTrue(back.level() == level && back.position().distanceTo(TrialAltarBlock.standBeside(level, altar.pos())) < 0.01,
                "respawned beside the altar: " + back.position());
        h.assertTrue(back.getInventory().getItem(0).is(Items.DIAMOND_SWORD), "the sword back");
        CoreTests.eq(h, 5, back.experienceLevel, "the XP back");
        h.assertTrue(run.isActive(friend.getUUID()) && !run.isActive(profile.getId()), "the friend fights on, the player not again");
        h.succeed();
    }

    /**
     * Decision D11, nothing lost: a player whose spawn is a charged respawn anchor dies in a run and respawns beside the
     * altar; the charge vanilla's respawn lookup took (before the altar replaced the anchor's spot) goes back, and the
     * anchor stays their spawn.
     */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_death_anchor", timeoutTicks = 100)
    public static void deathInARunSpendsNoAnchorCharge(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ServerLevel nether = level.getServer().getLevel(Level.NETHER);
        BlockPos anchor = new BlockPos(40, 110, 40);
        Travel.platform(nether, anchor.below(), Blocks.OBSIDIAN.defaultBlockState(), 2);
        nether.setBlockAndUpdate(anchor, Blocks.RESPAWN_ANCHOR.defaultBlockState().setValue(RespawnAnchorBlock.CHARGE, 2));
        TrialTestKit.afterTest(h, () -> {
            for (BlockPos q : BlockPos.betweenClosed(anchor.offset(-2, -1, -2), anchor.offset(2, 3, 2))) nether.setBlockAndUpdate(q, Blocks.AIR.defaultBlockState());
        });
        GlobalPos altar = TrialTestKit.altar(h);
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 5.5));
        ServerPlayer friend = TrialTestKit.playerOnFloor(h, new Vec3(11.5, 2, 8.5));
        p.setRespawnPosition(Level.NETHER, anchor, 0f, false, false);
        runWithFriend(h, altar, p, friend, TrialTestKit.K_DEATH_ANCHOR);
        p.hurt(p.damageSources().genericKill(), Float.MAX_VALUE);
        ServerPlayer back = level.getServer().getPlayerList().respawn(p, false, Entity.RemovalReason.KILLED);
        h.assertTrue(back.level() == level && back.position().distanceTo(TrialAltarBlock.standBeside(level, altar.pos())) < 0.01,
                "respawned beside the altar: " + back.position());
        CoreTests.eq(h, 2, nether.getBlockState(anchor).getValue(RespawnAnchorBlock.CHARGE), "no charge spent on the anchor");
        CoreTests.eq(h, anchor, back.getRespawnPosition(), "the anchor is still their spawn");
        h.succeed();
    }

    /**
     * Decision D15: a server stop aborts the run: its boss gone, the starter's costs owed back, everyone in the arena returns
     * at the next login. Refunded once: the start after the stop finds nothing left to abort.
     */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_stop_refunds", timeoutTicks = 200)
    public static void serverStopRefundsAndReturns(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        MinecraftServer server = level.getServer();
        GlobalPos altar = TrialTestKit.altar(h);
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 5.5));
        ServerPlayer friend = TrialTestKit.playerOnFloor(h, new Vec3(11.5, 2, 8.5));
        TrialTestKit.unlock(p, Rush.STARS, 2);
        TrialTestKit.seals(p, 3);
        for (ResourceLocation b : Rush.STARS.bosses()) p.getInventory().add(AscensionItems.splitter(b, 1));
        TrialRun run = TrialTestKit.start(h, p, altar, Rush.STARS, AscensionTier.III, TrialTestKit.K_STOP);
        h.assertTrue(run != null && run.isActive(friend.getUUID()), "started at tier III with the friend");
        List<ItemStack> paid = run.paid();
        CelestialBoss[] boss = {null};
        List<List<ItemStack>> owed = new ArrayList<>();
        List<Map<UUID, GlobalPos>> returns = new ArrayList<>();
        h.onEachTick(() -> {
            if (boss[0] != null || run.phase() != TrialRun.Phase.FIGHT || run.currentBoss(level) == null) return;
            boss[0] = run.currentBoss(level);
            TrialEvents.stopping(server); // what ServerStoppingEvent runs (a GameTest cannot stop the server)
            owed.add(PendingItems.get(server).of(p.getUUID()));
            returns.add(Map.copyOf(TrialRuns.get(server).pendingReturns()));
            TrialEvents.started(server); // the next start (ServerStartedEvent): nothing left to abort
            owed.add(PendingItems.get(server).of(p.getUUID()));
            TrialEvents.welcome(p); // the starter's next login
        });
        h.succeedWhen(() -> {
            h.assertTrue(boss[0] != null, "the stop came during a fight");
            h.assertTrue(TrialRuns.get(server).byId(run.id()) == null, "the run was aborted");
            h.assertTrue(boss[0].isRemoved(), "its boss is gone");
            h.assertTrue(TrialSaveTests.same(paid, owed.get(0)), "what the starter paid was owed back");
            h.assertTrue(TrialSaveTests.same(paid, owed.get(1)), "the start after the stop owed nothing more: refunded once");
            CoreTests.eq(h, altar, returns.get(0).get(p.getUUID()), "the starter had a pending return");
            CoreTests.eq(h, altar, returns.get(0).get(friend.getUUID()), "and so had the friend");
            h.assertTrue(p.position().distanceTo(TrialAltarBlock.standBeside(level, altar.pos())) < 0.01, "the login put the starter at the altar");
            CoreTests.eq(h, 3, AscensionAltar.seals(p), "the seals back");
            for (ResourceLocation b : Rush.STARS.bosses()) CoreTests.eq(h, 1, AscensionAltar.splitters(p, b), b + "'s splitter back");
            h.assertTrue(Bosses2Tests.received(p, "trial.celestialascent.delivered"), "with a line saying so");
            CoreTests.eq(h, List.of(), PendingItems.get(server).of(p.getUUID()), "nothing owed after");
        });
    }

    /**
     * Decision D15: a crash skips the stop; the runs saved come back at the start and are aborted there the same way, once:
     * a second start finds nothing, and the run's instance from before the restart, no longer held, is aborted no more.
     */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_crash", timeoutTicks = 200)
    public static void runsFoundAtAStartAreAborted(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        MinecraftServer server = level.getServer();
        GlobalPos altar = TrialTestKit.altar(h);
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 5.5));
        TrialTestKit.unlock(p, Rush.STARS, 0);
        TrialTestKit.seals(p, 3);
        TrialRun run = TrialTestKit.start(h, p, altar, Rush.STARS, AscensionTier.I, TrialTestKit.K_CRASH);
        CelestialBoss[] boss = {null};
        h.onEachTick(() -> {
            if (boss[0] != null || run.phase() != TrialRun.Phase.FIGHT || run.currentBoss(level) == null) return;
            boss[0] = run.currentBoss(level);
            // The runs as the crash left them on disk, loaded at the restart, then the start's handler.
            CompoundTag saved = TrialRuns.get(server).save(new CompoundTag(), level.registryAccess());
            server.overworld().getDataStorage().set(TrialRuns.NAME, TrialRuns.load(saved, level.registryAccess()));
            TrialEvents.started(server);
            TrialEvents.started(server); // started again: nothing is left
            TrialFlow.abort(server, run, true); // the instance from before the restart: its store no longer holds it
        });
        h.succeedWhen(() -> {
            h.assertTrue(boss[0] != null, "the restart came during a fight");
            h.assertTrue(TrialRuns.get(server).byId(run.id()) == null, "the saved run was aborted");
            h.assertTrue(boss[0].isRemoved(), "its boss is gone");
            CoreTests.eq(h, 3, PendingItems.get(server).of(p.getUUID()).stream().mapToInt(ItemStack::getCount).sum(), "the seals owed back, once");
            CoreTests.eq(h, altar, TrialRuns.get(server).pendingReturns().get(p.getUUID()), "a return at the next login");
        });
    }

    /** Decision D15: a rush boss whose run does not run it (a crash, a chunk loaded late) is discarded as it joins. */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_stale", timeoutTicks = 60)
    public static void staleRushBossIsDiscarded(GameTestHelper h) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        FrostTitan b = Titans.FROST_TITAN.get().create(h.getLevel());
        Vec3 at = h.absoluteVec(new Vec3(8.5, 2, 8.5));
        b.moveTo(at.x, at.y, at.z, 0, 0);
        b.setRushRun(UUID.randomUUID());
        b.setNoAi(true);
        h.getLevel().addFreshEntity(b);
        h.succeedWhen(() -> h.assertTrue(b.isRemoved(), "the stale rush boss is discarded"));
    }

    /** Decision D14: the beacon's first use asks again; a second use within the window takes that player out, home; the run goes on. */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_beacon_give_up", timeoutTicks = 100)
    public static void beaconGivesUpOnTheSecondUse(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        GlobalPos altar = TrialTestKit.altar(h);
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 5.5));
        ServerPlayer friend = TrialTestKit.playerOnFloor(h, new Vec3(11.5, 2, 8.5));
        TrialRun run = runWithFriend(h, altar, p, friend, TrialTestKit.K_BEACON);
        BlockPos beacon = run.centre().offset(TrialArena.BEACON);
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(beacon), Direction.UP, beacon, false);
        level.getBlockState(beacon).useWithoutItem(level, friend, hit);
        h.assertTrue(run.isActive(friend.getUUID()), "one use: still in");
        h.assertTrue(Bosses2Tests.received(friend, "trial.celestialascent.beacon.confirm"), "asked to use it again");
        level.getBlockState(beacon).useWithoutItem(level, friend, hit);
        h.assertFalse(run.isActive(friend.getUUID()), "the second use within the window: out");
        h.assertTrue(friend.position().distanceTo(TrialAltarBlock.standBeside(level, altar.pos())) < 0.01, "back at the altar");
        h.assertTrue(run.isActive(p.getUUID()) && TrialRuns.get(level.getServer()).byId(run.id()) != null, "the run goes on with the starter");
        h.succeed();
    }

    /** Decision D14: after a win one use of the beacon returns at once; the run then ends without failing. */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_beacon_won", timeoutTicks = 200)
    public static void beaconReturnsAtOnceAfterAWin(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        GlobalPos altar = TrialTestKit.altar(h);
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 5.5));
        TrialTestKit.unlock(p, Rush.STARS, 0);
        TrialTestKit.seals(p, 3);
        TrialRun run = TrialTestKit.start(h, p, altar, Rush.STARS, AscensionTier.I, TrialTestKit.K_BEACON_WON);
        TrialTestKit.killBossesAsTheyCome(h, run);
        boolean[] used = {false};
        h.onEachTick(() -> {
            if (used[0] || run.phase() != TrialRun.Phase.RETURNING) return;
            used[0] = true;
            BlockPos beacon = run.centre().offset(TrialArena.BEACON);
            level.getBlockState(beacon).useWithoutItem(level, p, new BlockHitResult(Vec3.atCenterOf(beacon), Direction.UP, beacon, false));
            h.assertFalse(run.isActive(p.getUUID()), "one use after a win: out at once");
            h.assertTrue(p.position().distanceTo(TrialAltarBlock.standBeside(level, altar.pos())) < 0.01, "back at the altar");
        });
        h.succeedWhen(() -> {
            h.assertTrue(used[0], "the beacon was used after the win");
            h.assertTrue(TrialRuns.get(level.getServer()).byId(run.id()) == null, "the run ended with nobody left");
            h.assertFalse(Bosses2Tests.received(p, "trial.celestialascent.failed"), "a won run does not fail");
        });
    }

    /** Decision D17: off, the altar starts no run and takes nothing; a run already going goes on. */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_config_run", timeoutTicks = 200)
    public static void switchOffRefusesNewRunsOnly(GameTestHelper h) {
        TrialTestKit.afterTest(h, () -> restoreTrial(h.getLevel()));
        GlobalPos altar = TrialTestKit.altar(h);
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 5.5));
        TrialTestKit.unlock(p, Rush.STARS, 0);
        TrialTestKit.seals(p, 6);
        ModConfig.ASCENSION_TRIAL_ENABLED.set(false);
        h.assertTrue(TrialTestKit.start(h, p, altar, Rush.STARS, AscensionTier.I, TrialTestKit.K_CONFIG) == null, "off: no new run");
        h.assertTrue(Bosses2Tests.received(p, "trial.celestialascent.refuse.off"), "refused as off");
        CoreTests.eq(h, 6, AscensionAltar.seals(p), "nothing taken");
        ModConfig.ASCENSION_TRIAL_ENABLED.set(true);
        TrialRun run = TrialTestKit.start(h, p, altar, Rush.STARS, AscensionTier.I, TrialTestKit.K_CONFIG);
        h.assertTrue(run != null, "on: it starts");
        ModConfig.ASCENSION_TRIAL_ENABLED.set(false);
        h.succeedWhen(() -> CoreTests.eq(h, TrialRun.Phase.FIGHT, run.phase(), "a run already going goes on with the Trial off"));
    }

    @AfterBatch(batch = "b2b_config_run")
    public static void restoreTrial(ServerLevel level) {
        ModConfig.ASCENSION_TRIAL_ENABLED.set(true);
    }

    /**
     * Coordinator answer 6: a won run aborted while it returns (a stop after the win) owes nothing back: its costs bought
     * the win. Its players still get the return at their next login.
     */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_stop_won", timeoutTicks = 200)
    public static void wonRunStoppedWhileReturningRefundsNothing(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        MinecraftServer server = level.getServer();
        GlobalPos altar = TrialTestKit.altar(h);
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 5.5));
        TrialTestKit.unlock(p, Rush.STARS, 0);
        TrialTestKit.seals(p, 3);
        TrialRun run = TrialTestKit.start(h, p, altar, Rush.STARS, AscensionTier.I, TrialTestKit.K_STOP_WON);
        TrialTestKit.killBossesAsTheyCome(h, run);
        boolean[] stopped = {false};
        h.onEachTick(() -> {
            if (stopped[0] || run.phase() != TrialRun.Phase.RETURNING) return;
            stopped[0] = true;
            TrialEvents.stopping(server);
        });
        h.succeedWhen(() -> {
            h.assertTrue(stopped[0], "the stop came after the win, while returning");
            h.assertTrue(TrialRuns.get(server).byId(run.id()) == null, "the run was aborted");
            CoreTests.eq(h, List.of(), PendingItems.get(server).of(p.getUUID()), "nothing owed back: the costs bought the win");
            CoreTests.eq(h, altar, TrialRuns.get(server).pendingReturns().get(p.getUUID()), "a return at the next login all the same");
        });
    }

    /**
     * Coordinator amendment 4: a run's end takes the items and XP orbs left in its arena (everyone has gone home by then),
     * so its released chunks save none, and the next run at the slot starts without them. The pause's sweep spares them (D10).
     */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_end_drops", timeoutTicks = 200)
    public static void runsEndTakesTheDropsInItsArena(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        GlobalPos altar = TrialTestKit.altar(h);
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 5.5));
        TrialTestKit.unlock(p, Rush.STARS, 0);
        TrialTestKit.seals(p, 6);
        TrialRun run = TrialTestKit.start(h, p, altar, Rush.STARS, AscensionTier.I, TrialTestKit.K_END_DROPS);
        ItemEntity[] item = {null};
        ExperienceOrb[] orb = {null};
        TrialRun[] next = {null};
        h.onEachTick(() -> {
            if (item[0] == null) {
                if (run.phase() != TrialRun.Phase.FIGHT) return;
                BlockPos c = run.centre();
                item[0] = new ItemEntity(level, c.getX() + 4.5, c.getY(), c.getZ() + 4.5, new ItemStack(Items.DIAMOND));
                level.addFreshEntity(item[0]);
                orb[0] = new ExperienceOrb(level, c.getX() - 4.5, c.getY(), c.getZ() + 4.5, 7);
                level.addFreshEntity(orb[0]);
                Vec3 away = h.absoluteVec(new Vec3(8.5, 2, 3.5));
                p.teleportTo(away.x, away.y, away.z); // nobody left: the run fails and ends at the next step
                return;
            }
            if (next[0] != null || TrialRuns.get(level.getServer()).byId(run.id()) != null) return;
            h.assertTrue(item[0].getRemovalReason() == Entity.RemovalReason.DISCARDED,
                    "the item left in the arena went with the run's end: " + item[0].getRemovalReason());
            h.assertTrue(orb[0].getRemovalReason() == Entity.RemovalReason.DISCARDED, "and the XP orb: " + orb[0].getRemovalReason());
            next[0] = TrialTestKit.start(h, p, altar, Rush.STARS, AscensionTier.I, TrialTestKit.K_END_DROPS);
            h.assertTrue(next[0] != null && next[0].slot() == run.slot(), "the next run at the same slot");
            CoreTests.eq(h, 0, level.getEntitiesOfClass(ItemEntity.class, TrialArena.box(next[0].centre())).size(), "no item in the next run's arena");
            CoreTests.eq(h, 0, level.getEntitiesOfClass(ExperienceOrb.class, TrialArena.box(next[0].centre())).size(), "no XP orb in it");
        });
        h.succeedWhen(() -> h.assertTrue(next[0] != null, "the next run started at the slot"));
    }

    /**
     * A run whose level is gone (a datapack removed it) cannot go on: the flow aborts it as a stop does (Task 15 ended it
     * without the refund), its starter's costs owed back and every player still in it, offline, given the return.
     */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_abort_level_gone", timeoutTicks = 60)
    public static void runInALevelGoneIsAbortedWithItsRefund(GameTestHelper h) {
        MinecraftServer server = h.getLevel().getServer();
        UUID starter = UUID.randomUUID(), friend = UUID.randomUUID(); // offline: no player of theirs on the server
        List<ItemStack> paid = List.of(new ItemStack(AscensionItems.SEAL.get(), 3));
        TrialRun run = new TrialRun(UUID.randomUUID(), GlobalPos.of(TrialTestKit.NOWHERE, BlockPos.ZERO), TrialTestKit.NOWHERE, 0, BlockPos.ZERO,
                Rush.STARS, AscensionTier.I, TrialTimings.FAST, starter, paid, List.of(starter, friend), 0);
        h.assertTrue(TrialRuns.get(server).add(run), "the run is held");
        TrialTestKit.afterTest(h, () -> {
            TrialRuns runs = TrialRuns.get(server);
            runs.remove(run);
            for (UUID id : List.of(starter, friend)) {
                runs.takePendingReturn(id);
                PendingItems.get(server).take(id);
            }
        });
        h.succeedWhen(() -> {
            h.assertTrue(TrialRuns.get(server).byId(run.id()) == null, "the flow aborted it");
            h.assertTrue(TrialSaveTests.same(paid, PendingItems.get(server).of(starter)), "its costs owed back to the starter");
            for (UUID id : List.of(starter, friend)) {
                CoreTests.eq(h, run.altar(), TrialRuns.get(server).pendingReturns().get(id), "a player still in it returns at their next login");
            }
        });
    }

    /** Refused spawns by run (as another mod's join listener might refuse them), with how many {@link #REFUSE_JOIN} refused. */
    private static final Map<UUID, Integer> REFUSED = new ConcurrentHashMap<>();
    /** One instance, so the bus can unregister it. */
    private static final Consumer<EntityJoinLevelEvent> REFUSE_JOIN = e -> {
        if (e.getEntity() instanceof CelestialBoss b && b.inRush() && REFUSED.computeIfPresent(b.rushRun(), (id, n) -> n + 1) != null) {
            e.setCanceled(true);
        }
    };

    /**
     * Coordinator amendment 5: a boss whose spawn is refused (another mod cancels its join) is tried again after
     * TrialFlow.MISSING_TICKS; after TrialFlow.MAX_SPAWN_REFUSALS refusals in a row the run is aborted with its refund. The
     * server goes on, so the starter, online, gets the refund at once and the players in the arena go back to the altar now
     * (no return left for a later login), told why.
     */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_spawn_refused", timeoutTicks = 400)
    public static void bossRefusedAtItsSpawnAbortsTheRunAfterAFewTries(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        MinecraftServer server = level.getServer();
        GlobalPos altar = TrialTestKit.altar(h);
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 5.5));
        ServerPlayer friend = TrialTestKit.playerOnFloor(h, new Vec3(11.5, 2, 8.5));
        TrialRun run = runWithFriend(h, altar, p, friend, TrialTestKit.K_SPAWN_REFUSED);
        REFUSED.put(run.id(), 0);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, false, EntityJoinLevelEvent.class, REFUSE_JOIN);
        TrialTestKit.afterTest(h, () -> {
            NeoForge.EVENT_BUS.unregister(REFUSE_JOIN);
            REFUSED.remove(run.id());
        });
        h.succeedWhen(() -> {
            h.assertTrue(TrialRuns.get(server).byId(run.id()) == null, "the run was aborted");
            CoreTests.eq(h, TrialFlow.MAX_SPAWN_REFUSALS, REFUSED.get(run.id()), "after so many refusals in a row, and no more");
            CoreTests.eq(h, 3, AscensionAltar.seals(p), "the starter, online, got the seals back at once");
            CoreTests.eq(h, List.of(), PendingItems.get(server).of(p.getUUID()), "nothing left owed");
            Vec3 home = TrialAltarBlock.standBeside(level, altar.pos());
            for (ServerPlayer q : List.of(p, friend)) {
                h.assertTrue(q.position().distanceTo(home) < 0.01, "back at the altar now: " + q.position());
                h.assertFalse(TrialRuns.get(server).pendingReturns().containsKey(q.getUUID()), "no return left for a later login");
            }
            h.assertTrue(Bosses2Tests.received(p, "trial.celestialascent.aborted"), "told the run was called off");
        });
    }
}

package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.ascension.AscensionAltar;
import com.celestialascent.boss.ascension.AscensionItems;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.core.ModConfig;
import com.celestialascent.core.Travel;
import com.celestialascent.economy.Coins;
import com.celestialascent.empire.Empire;
import com.celestialascent.empire.SentinelConstruct;
import com.celestialascent.stars.AstralSeraph;
import com.celestialascent.stars.Stars;
import com.celestialascent.titans.FrostTitan;
import com.celestialascent.titans.StormTitan;
import com.celestialascent.titans.Titans;
import com.celestialascent.trial.PendingItems;
import com.celestialascent.trial.Rush;
import com.celestialascent.trial.TrialAltarBlock;
import com.celestialascent.trial.TrialArena;
import com.celestialascent.trial.TrialEvents;
import com.celestialascent.trial.TrialFlow;
import com.celestialascent.trial.TrialItems;
import com.celestialascent.trial.TrialProgress;
import com.celestialascent.trial.TrialRecords;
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
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.CraftingMenu;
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
import net.neoforged.neoforge.event.entity.item.ItemTossEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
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
import java.util.concurrent.CopyOnWriteArrayList;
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

    /**
     * Task 19 fix: every delivery of owed items goes through TrialFlow.deliverOwed, the login's too. A login whose return
     * leaves the player in a running arena's box (the altar gone, the respawn point the return falls back on in there; in
     * the trial dimension: a change of level another mod refused) keeps the items owed, as there what did not fit would
     * land where the run's end sweeps. Once the player is out, the next login hands them over.
     */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_leave_owed_arena", timeoutTicks = 100)
    public static void owedItemsWaitWhileALoginLeavesThePlayerInAnArena(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        MinecraftServer server = level.getServer();
        GlobalPos altar = TrialTestKit.altar(h);
        ServerPlayer starter = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 5.5));
        TrialTestKit.unlock(starter, Rush.STARS, 0);
        TrialTestKit.seals(starter, 3);
        TrialTimings noBoss = new TrialTimings(1000, 10, 10, TrialTimings.FAST.giveUpWindow());
        TrialRun run = TrialTestKit.start(h, starter, altar, Rush.STARS, AscensionTier.I, TrialTestKit.K_OWED_IN_ARENA, noBoss);
        h.assertTrue(run != null, "a run holds its arena");
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(3.5, 2, 3.5)); // in no run
        UUID id = p.getUUID();
        TrialTestKit.afterTest(h, () -> {
            PendingItems.get(server).take(id);
            TrialRuns.get(server).takePendingReturn(id);
        });
        PendingItems.get(server).add(id, List.of(new ItemStack(AscensionItems.SEAL.get(), 2)));
        TrialRuns.get(server).setPendingReturn(id, GlobalPos.of(level.dimension(), h.absolutePos(new BlockPos(3, 2, 12)))); // no altar stands there
        p.setRespawnPosition(level.dimension(), run.centre().offset(6, 0, -6), 0f, true, false); // forced, in the running arena
        NeoForge.EVENT_BUS.post(new PlayerEvent.PlayerLoggedInEvent(p)); // the login (TrialEvents.welcome)
        h.assertTrue(TrialArena.inside(run.centre(), p.position()), "the return left the player in the running arena: " + p.position());
        h.assertTrue(Bosses2Tests.received(p, "trial.celestialascent.returned_spawn"), "the return's line");
        CoreTests.eq(h, 0, p.getInventory().countItem(AscensionItems.SEAL.get()), "nothing handed over in the arena");
        CoreTests.eq(h, 2, PendingItems.get(server).of(id).stream().mapToInt(ItemStack::getCount).sum(), "the seals still owed");
        CoreTests.eq(h, 0, level.getEntitiesOfClass(ItemEntity.class, TrialArena.box(run.centre())).size(), "nothing dropped in the arena");
        h.assertFalse(Bosses2Tests.received(p, "trial.celestialascent.delivered"), "no delivery's line");
        Vec3 out = h.absoluteVec(new Vec3(3.5, 2, 3.5));
        p.teleportTo(out.x, out.y, out.z); // out of the arena
        NeoForge.EVENT_BUS.post(new PlayerEvent.PlayerLoggedInEvent(p)); // the next login
        CoreTests.eq(h, 2, p.getInventory().countItem(AscensionItems.SEAL.get()), "handed over once out");
        CoreTests.eq(h, List.of(), PendingItems.get(server).of(id), "nothing owed any more");
        h.assertTrue(Bosses2Tests.received(p, "trial.celestialascent.delivered"), "with a line saying so");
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
        h.assertFalse(Bosses2Tests.received(again, "trial.celestialascent.returned_spawn"), "not the respawn point's line");
        h.succeed();
    }

    /** Task 16 fix: a logout's return with the altar gone puts the player at their respawn point, and its line says so. */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_leave_altar_gone", timeoutTicks = 100)
    public static void logoutWithTheAltarGoneReturnsToTheRespawnPoint(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        GlobalPos altar = TrialTestKit.altar(h);
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 5.5));
        ServerPlayer friend = TrialTestKit.playerOnFloor(h, new Vec3(11.5, 2, 8.5));
        TrialRun run = runWithFriend(h, altar, p, friend, TrialTestKit.K_LOGOUT_ALTAR_GONE);
        GameProfile profile = friend.getGameProfile();
        Vec3 beside = TrialAltarBlock.standBeside(level, altar.pos());
        level.getServer().getPlayerList().remove(friend);
        CoreTests.eq(h, altar, TrialRuns.get(level.getServer()).pendingReturns().get(profile.getId()), "a pending return to the altar");
        h.setBlock(new BlockPos(8, 2, 8), Blocks.AIR); // the altar is gone before the login
        ServerPlayer again = TrialTestKit.login(h, profile);
        h.assertFalse(TrialArena.inside(run.centre(), again.position()), "out of the arena: " + again.position());
        h.assertTrue(again.position().distanceTo(beside) > 0.5, "not where the altar stood: " + again.position());
        h.assertTrue(Bosses2Tests.received(again, "trial.celestialascent.returned_spawn"), "the respawn point's line");
        h.assertFalse(Bosses2Tests.received(again, "trial.celestialascent.returned"), "not the altar's");
        h.succeed();
    }

    /**
     * Task 16 fix: a run's player who logs out with the inventory open (a stack on the cursor, more in the crafting grid)
     * loses nothing: before the save it goes into the inventory, and what finds no room there into the stash, so the menu
     * closed at the removal drops nothing in the arena; after the login it is all back (the stash's part at the next tick).
     */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_leave_open_inventory", timeoutTicks = 100)
    public static void logoutWithTheInventoryOpenDropsNothingInTheArena(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        GlobalPos altar = TrialTestKit.altar(h);
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 5.5));
        ServerPlayer friend = TrialTestKit.playerOnFloor(h, new Vec3(11.5, 2, 8.5));
        TrialRun run = runWithFriend(h, altar, p, friend, TrialTestKit.K_LOGOUT_OPEN);
        Inventory inv = friend.getInventory();
        inv.clearContent();
        for (int i = 0; i < 35; i++) inv.setItem(i, new ItemStack(Items.DIRT, 64)); // one free slot left
        friend.containerMenu.setCarried(new ItemStack(Items.DIAMOND, 3));                // into the free slot
        friend.inventoryMenu.getCraftSlots().setItem(0, new ItemStack(Items.GOLDEN_APPLE, 2)); // no room: into the stash
        friend.inventoryMenu.getCraftSlots().setItem(3, new ItemStack(Items.ARROW, 5));
        GameProfile profile = friend.getGameProfile();
        friend.disconnect(); // as the connection's end does before the removal: a menu closed now drops what it holds
        level.getServer().getPlayerList().remove(friend);
        CoreTests.eq(h, 0, level.getEntitiesOfClass(ItemEntity.class, TrialArena.box(run.centre())).size(), "nothing dropped in the arena");
        ServerPlayer again = TrialTestKit.login(h, profile);
        h.assertTrue(again.position().distanceTo(TrialAltarBlock.standBeside(level, altar.pos())) < 0.01, "back at the altar: " + again.position());
        CoreTests.eq(h, 3, again.getInventory().countItem(Items.DIAMOND), "the cursor's stack saved in the inventory");
        TrialStash kept = TrialStash.get(again);
        h.assertTrue(kept.extra().stream().anyMatch(st -> ItemStack.matches(st, new ItemStack(Items.GOLDEN_APPLE, 2)))
                && kept.extra().stream().anyMatch(st -> ItemStack.matches(st, new ItemStack(Items.ARROW, 5))), "the grid's stacks saved in the stash");
        CoreTests.eq(h, Optional.empty(), kept.altar(), "a stash of a living player: no altar to respawn at");
        for (int i = 0; i < 35; i++) again.getInventory().setItem(i, ItemStack.EMPTY); // room for them
        h.succeedWhen(() -> {
            CoreTests.eq(h, List.of(3, 2, 5), List.of(again.getInventory().countItem(Items.DIAMOND), again.getInventory().countItem(Items.GOLDEN_APPLE),
                    again.getInventory().countItem(Items.ARROW)), "everything back in the inventory, once");
            h.assertTrue(TrialStash.get(again).isEmpty(), "the stash given back");
            CoreTests.eq(h, 0, level.getEntitiesOfClass(ItemEntity.class, TrialArena.box(run.centre())).size(), "still nothing in the arena");
        });
    }

    /**
     * Task 18 fix: a run's player who logs out with another menu open (here a crafting table's: a stack on its cursor, more
     * in its grid) loses nothing. Vanilla's close drops a disconnecting player's cursor and grid where they stand (it puts
     * them back only for a connected player): the Trial closes the menu before the save and keeps those stacks (into the
     * inventory, what finds no room into the stash), so nothing lands in the arena; after the login it is all back.
     */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_leave_open_menu", timeoutTicks = 100)
    public static void logoutWithAMenuOpenDropsNothingInTheArena(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        GlobalPos altar = TrialTestKit.altar(h);
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 5.5));
        ServerPlayer friend = TrialTestKit.playerOnFloor(h, new Vec3(11.5, 2, 8.5));
        TrialRun run = runWithFriend(h, altar, p, friend, TrialTestKit.K_LOGOUT_MENU);
        Inventory inv = friend.getInventory();
        inv.clearContent();
        for (int i = 0; i < 35; i++) inv.setItem(i, new ItemStack(Items.DIRT, 64)); // one free slot left
        BlockPos at = friend.blockPosition();
        friend.openMenu(new SimpleMenuProvider((id, playerInv, who) -> new CraftingMenu(id, playerInv, ContainerLevelAccess.create(level, at)),
                Component.literal("crafting")));
        AbstractContainerMenu menu = friend.containerMenu;
        h.assertTrue(menu instanceof CraftingMenu, "the crafting menu is open: " + menu);
        menu.setCarried(new ItemStack(Items.DIAMOND, 3));               // into the free slot
        menu.getSlot(1).set(new ItemStack(Items.GOLDEN_APPLE, 2));      // no room: into the stash
        menu.getSlot(5).set(new ItemStack(Items.ARROW, 5));
        GameProfile profile = friend.getGameProfile();
        friend.disconnect(); // as the connection's end does before the removal: a menu closed now drops what it holds
        level.getServer().getPlayerList().remove(friend);
        CoreTests.eq(h, 0, level.getEntitiesOfClass(ItemEntity.class, TrialArena.box(run.centre())).size(), "nothing dropped in the arena");
        ServerPlayer again = TrialTestKit.login(h, profile);
        h.assertTrue(again.position().distanceTo(TrialAltarBlock.standBeside(level, altar.pos())) < 0.01, "back at the altar: " + again.position());
        CoreTests.eq(h, 3, again.getInventory().countItem(Items.DIAMOND), "the cursor's stack saved in the inventory");
        TrialStash kept = TrialStash.get(again);
        h.assertTrue(kept.extra().stream().anyMatch(st -> ItemStack.matches(st, new ItemStack(Items.GOLDEN_APPLE, 2)))
                && kept.extra().stream().anyMatch(st -> ItemStack.matches(st, new ItemStack(Items.ARROW, 5))), "the grid's stacks saved in the stash");
        for (int i = 0; i < 35; i++) again.getInventory().setItem(i, ItemStack.EMPTY); // room for them
        h.succeedWhen(() -> {
            CoreTests.eq(h, List.of(3, 2, 5), List.of(again.getInventory().countItem(Items.DIAMOND), again.getInventory().countItem(Items.GOLDEN_APPLE),
                    again.getInventory().countItem(Items.ARROW)), "everything back in the inventory, once");
            h.assertTrue(TrialStash.get(again).isEmpty(), "the stash given back");
            CoreTests.eq(h, 0, level.getEntitiesOfClass(ItemEntity.class, TrialArena.box(run.centre())).size(), "still nothing in the arena");
        });
    }

    /**
     * Final fix: a run's player who logs out with every main slot full and a stack on the cursor keeps their XP. The stack
     * finds no room and goes into the stash, which holds no XP; its restore after the login gives the stack back and leaves
     * the XP as the login loaded it (TrialStash.restore sets the XP only from a stash that holds some).
     */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_leave_full_xp", timeoutTicks = 100)
    public static void logoutWithAFullInventoryKeepsTheXp(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        GlobalPos altar = TrialTestKit.altar(h);
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 5.5));
        ServerPlayer friend = TrialTestKit.playerOnFloor(h, new Vec3(11.5, 2, 8.5));
        TrialRun run = runWithFriend(h, altar, p, friend, TrialTestKit.K_LOGOUT_XP);
        Inventory inv = friend.getInventory();
        inv.clearContent();
        for (int i = 0; i < 36; i++) inv.setItem(i, new ItemStack(Items.DIRT, 64)); // every main slot full
        friend.containerMenu.setCarried(new ItemStack(Items.DIAMOND, 3));          // no room: into the stash
        friend.experienceLevel = 12;
        friend.totalExperience = 250;
        friend.experienceProgress = 0.4f;
        GameProfile profile = friend.getGameProfile();
        friend.disconnect(); // as the connection's end does before the removal
        level.getServer().getPlayerList().remove(friend);
        CoreTests.eq(h, 0, level.getEntitiesOfClass(ItemEntity.class, TrialArena.box(run.centre())).size(), "nothing dropped in the arena");
        ServerPlayer again = TrialTestKit.login(h, profile);
        TrialStash kept = TrialStash.get(again);
        h.assertTrue(kept.extra().stream().anyMatch(st -> ItemStack.matches(st, new ItemStack(Items.DIAMOND, 3))), "the cursor's stack saved in the stash");
        CoreTests.eq(h, List.of(0, 0), List.of(kept.level(), kept.total()), "a stash with no XP");
        CoreTests.eq(h, List.of(12, 250), List.of(again.experienceLevel, again.totalExperience), "the XP loaded with the player");
        for (int i = 0; i < 36; i++) again.getInventory().setItem(i, ItemStack.EMPTY); // room for the stack
        h.succeedWhen(() -> {
            h.assertTrue(TrialStash.get(again).isEmpty(), "the stash given back");
            CoreTests.eq(h, 3, again.getInventory().countItem(Items.DIAMOND), "the extra stack back, once");
            CoreTests.eq(h, List.of(12, 250), List.of(again.experienceLevel, again.totalExperience), "the XP unchanged");
            h.assertTrue(Math.abs(again.experienceProgress - 0.4f) < 1e-6, "the XP bar unchanged: " + again.experienceProgress);
        });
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
        p.setXRot(90f); // looking down at the floor under their feet
        p.gameMode.useItem(p, level, p.getMainHandItem(), InteractionHand.MAIN_HAND); // the use itself, as a right click
        for (BlockPos q : BlockPos.betweenClosed(p.blockPosition().offset(-1, -1, -1), p.blockPosition().offset(1, 1, 1))) {
            h.assertTrue(level.getFluidState(q).isEmpty(), "no water poured at " + q.subtract(run.centre()) + " from C");
        }
        h.assertTrue(p.getMainHandItem().is(Items.WATER_BUCKET), "the bucket still full");
        ServerPlayer outside = TrialTestKit.playerOnFloor(h, new Vec3(3.5, 2, 3.5));
        BlockPos testFloor = h.absolutePos(new BlockPos(3, 1, 3));
        h.assertFalse(NeoForge.EVENT_BUS.post(new BlockEvent.BreakEvent(level, testFloor, level.getBlockState(testFloor), outside)).isCanceled(),
                "outside every arena, building is free");
        p.setGameMode(GameType.CREATIVE);
        h.assertFalse(NeoForge.EVENT_BUS.post(new BlockEvent.BreakEvent(level, floor, level.getBlockState(floor), p)).isCanceled(), "a creative player may");
        h.succeed();
    }

    /**
     * Final fix (Critical): the bosses' own "break it" counterplay works in the Trial. In a running arena a survival player
     * breaks what a boss raised there (its arena edits, ArenaEditData.isBossPlaced): the Astral Seraph's pillar crystals
     * (its ward is gone), a Storm Titan's lightning rod, a Sentinel Construct's pylon end rod (that pylon zaps no more); the
     * arena's own blocks (a Trial Stone floor block, a cover pillar's Trial Bricks) stay refused. The run arrives for the
     * whole test (no rush boss comes); the three bosses stand apart in its arena, home C, and their stage changes raise
     * their structures, as in their own arena tests.
     */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_build_boss_blocks", timeoutTicks = 300)
    public static void bossRaisedBlocksCanBeBrokenInTheArena(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        GlobalPos altar = TrialTestKit.altar(h);
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 5.5));
        p.getAbilities().invulnerable = true; // three bosses and the only player in the arena: no boss takes them out
        TrialTestKit.unlock(p, Rush.STARS, 0);
        TrialTestKit.seals(p, 3);
        TrialTimings noBoss = new TrialTimings(1000, 10, 10, TrialTimings.FAST.giveUpWindow());
        TrialRun run = TrialTestKit.start(h, p, altar, Rush.STARS, AscensionTier.I, TrialTestKit.K_BUILD_BOSS, noBoss);
        h.assertTrue(run != null, "a run holds its arena");
        BlockPos c = run.centre();
        AstralSeraph seraph = TrialArenaMechanicsTests.bossAt(h, Stars.SERAPH.get(), c, Vec3.atBottomCenterOf(c.offset(0, 0, -13)), 0, 0);
        StormTitan storm = TrialArenaMechanicsTests.bossAt(h, Titans.STORM_TITAN.get(), c, Vec3.atBottomCenterOf(c.offset(-12, 0, 7)), 0, 0);
        SentinelConstruct sentinel = TrialArenaMechanicsTests.bossAt(h, Empire.SENTINEL.get(), c, Vec3.atBottomCenterOf(c.offset(12, 0, 7)), 0, 0);
        storm.setSkyCalm(true);
        h.onEachTick(() -> p.setHealth(p.getMaxHealth()));
        for (CelestialBoss b : List.of(seraph, storm, sentinel)) {
            BossClock clock = BossClock.of(h, b);
            AiRuleTests.idle(b);
            TrialArenaMechanicsTests.discardMinions(h, b); // a wisp or a drone in a spot would take a rod's or a pylon's place
            TrialArenaMechanicsTests.holdInPlace(h, () -> b);
            clock.at(5, () -> b.setHealth(b.getMaxHealth() * 0.6f)); // the stage change raises its structure
        }
        BlockPos stone = c.offset(3, -1, 3), bricks = c.offset(TrialArena.pillars().get(0)).above();
        h.assertTrue(level.getBlockState(stone).is(TrialItems.TRIAL_STONE.get()) && level.getBlockState(bricks).is(TrialItems.TRIAL_BRICKS.get()),
                "the arena's own blocks: " + level.getBlockState(stone) + ", " + level.getBlockState(bricks));
        boolean[] done = {false};
        h.onEachTick(() -> {
            if (done[0]) return;
            for (int k = 0; k < AstralSeraph.PILLARS; k++) if (!seraph.pillarStands(k)) return;
            if (storm.rodTips().size() < StormRuinTests.MIN_RODS || sentinel.livePylons().size() < SentinelConstruct.PYLON_COUNT) return;
            done[0] = true; // every structure stands: the player breaks them
            for (CelestialBoss b : List.of(seraph, storm, sentinel)) AiRuleTests.idle(b);
            h.assertTrue(TrialRuns.get(level.getServer()).arenaAt(level, stone) && run.isActive(p.getUUID()), "the arena runs, the player in it");
            for (int k = 0; k < AstralSeraph.PILLARS; k++) {
                BlockPos crystal = seraph.pillarCrystal(k);
                h.assertTrue(p.gameMode.destroyBlock(crystal), "the survival player breaks pillar " + k + "'s crystal at " + crystal.subtract(c));
            }
            h.assertFalse(seraph.shielded(), "the Seraph's pillars shield it no more");
            BlockPos tip = storm.rodTips().iterator().next();
            h.assertTrue(p.gameMode.destroyBlock(tip), "the survival player breaks a Storm Titan's rod at " + tip.subtract(c));
            h.assertFalse(level.getBlockState(tip).is(Blocks.LIGHTNING_ROD), "the rod's block is gone");
            BlockPos endRod = sentinel.arena().positions(SentinelConstruct.PYLONS).stream().filter(q -> level.getBlockState(q).is(Blocks.END_ROD))
                    .findFirst().orElseThrow();
            h.assertTrue(p.gameMode.destroyBlock(endRod), "the survival player breaks a pylon's end rod at " + endRod.subtract(c));
            CoreTests.eq(h, SentinelConstruct.PYLON_COUNT - 1, sentinel.livePylons().size(), "that pylon zaps no more");
            h.assertFalse(p.gameMode.destroyBlock(stone), "the Trial Stone floor stays refused");
            h.assertFalse(p.gameMode.destroyBlock(bricks), "a cover pillar's Trial Bricks stay refused");
            h.assertTrue(level.getBlockState(stone).is(TrialItems.TRIAL_STONE.get()) && level.getBlockState(bricks).is(TrialItems.TRIAL_BRICKS.get()),
                    "both still stand");
            h.succeed();
        });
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
     * Task 16 fix, the anchor's negative case: with the altar gone the respawn is the anchor's, as in vanilla, and so is its
     * cost: the charge is spent (nothing is given back for a respawn the altar did not replace).
     */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_death_anchor_gone", timeoutTicks = 100)
    public static void deathWithTheAltarGoneSpendsTheAnchorChargeAsUsual(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ServerLevel nether = level.getServer().getLevel(Level.NETHER);
        BlockPos anchor = new BlockPos(40, 110, 56);
        Travel.platform(nether, anchor.below(), Blocks.OBSIDIAN.defaultBlockState(), 2);
        nether.setBlockAndUpdate(anchor, Blocks.RESPAWN_ANCHOR.defaultBlockState().setValue(RespawnAnchorBlock.CHARGE, 2));
        TrialTestKit.afterTest(h, () -> {
            for (BlockPos q : BlockPos.betweenClosed(anchor.offset(-2, -1, -2), anchor.offset(2, 3, 2))) nether.setBlockAndUpdate(q, Blocks.AIR.defaultBlockState());
        });
        GlobalPos altar = TrialTestKit.altar(h);
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 5.5));
        ServerPlayer friend = TrialTestKit.playerOnFloor(h, new Vec3(11.5, 2, 8.5));
        p.setRespawnPosition(Level.NETHER, anchor, 0f, false, false);
        runWithFriend(h, altar, p, friend, TrialTestKit.K_DEATH_ANCHOR_GONE);
        p.getInventory().setItem(0, new ItemStack(Items.DIAMOND_SWORD));
        p.hurt(p.damageSources().genericKill(), Float.MAX_VALUE);
        h.setBlock(new BlockPos(8, 2, 8), Blocks.AIR); // the altar is gone before the respawn
        ServerPlayer back = level.getServer().getPlayerList().respawn(p, false, Entity.RemovalReason.KILLED);
        h.assertTrue(back.level() == nether && back.position().distanceTo(Vec3.atCenterOf(anchor)) < 3, "respawned at the anchor: " + back.position());
        CoreTests.eq(h, 1, nether.getBlockState(anchor).getValue(RespawnAnchorBlock.CHARGE), "the charge spent, as in vanilla");
        h.assertTrue(back.getInventory().getItem(0).is(Items.DIAMOND_SWORD), "everything back all the same");
        h.succeed();
    }

    /** Players whose death's drops {@link #ACCESSORY_DROPS} adds to (as an accessory mod adds its slots' stacks). */
    private static final Set<UUID> WEARS_ACCESSORY = ConcurrentHashMap.newKeySet();
    /** As Curios or another accessory mod: the slots' stacks added to the death's drops, at the normal priority. One instance, so the bus can unregister it. */
    private static final Consumer<LivingDropsEvent> ACCESSORY_DROPS = e -> {
        LivingEntity dead = e.getEntity();
        if (WEARS_ACCESSORY.contains(dead.getUUID())) {
            e.getDrops().add(new ItemEntity(dead.level(), dead.getX(), dead.getY(), dead.getZ(), new ItemStack(Items.HEART_OF_THE_SEA)));
        }
    };

    /**
     * Task 16 fix: the drops another mod adds to a death in a run (an accessory mod's slots) go into the stash with the
     * rest: nothing lies on the arena's floor, and the respawn gives them back. A death outside a run drops them as usual.
     */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_death_drops", timeoutTicks = 100)
    public static void otherModsDeathDropsGoIntoTheStash(GameTestHelper h) {
        TrialTestKit.afterTest(h, () -> {
            NeoForge.EVENT_BUS.unregister(ACCESSORY_DROPS);
            WEARS_ACCESSORY.clear();
        });
        ServerLevel level = h.getLevel();
        GlobalPos altar = TrialTestKit.altar(h);
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 5.5));
        ServerPlayer friend = TrialTestKit.playerOnFloor(h, new Vec3(11.5, 2, 8.5));
        TrialRun run = runWithFriend(h, altar, p, friend, TrialTestKit.K_DEATH_DROPS);
        ServerPlayer outsider = TrialTestKit.playerOnFloor(h, new Vec3(3.5, 2, 3.5)); // in no run
        p.getInventory().setItem(0, new ItemStack(Items.DIAMOND_SWORD));
        WEARS_ACCESSORY.add(p.getUUID());
        WEARS_ACCESSORY.add(outsider.getUUID());
        NeoForge.EVENT_BUS.addListener(EventPriority.NORMAL, false, LivingDropsEvent.class, ACCESSORY_DROPS);
        p.hurt(p.damageSources().genericKill(), Float.MAX_VALUE);
        h.assertTrue(p.isDeadOrDying(), "the player died");
        CoreTests.eq(h, 0, level.getEntitiesOfClass(ItemEntity.class, TrialArena.box(run.centre())).size(), "nothing lies on the arena's floor");
        h.assertTrue(TrialStash.get(p).extra().stream().anyMatch(st -> st.is(Items.HEART_OF_THE_SEA)), "the accessory's stack in the stash");
        outsider.hurt(outsider.damageSources().genericKill(), Float.MAX_VALUE);
        List<ItemEntity> outside = level.getEntitiesOfClass(ItemEntity.class, outsider.getBoundingBox().inflate(3), e -> e.getItem().is(Items.HEART_OF_THE_SEA));
        CoreTests.eq(h, 1, outside.size(), "a death outside a run drops it as usual");
        h.assertTrue(TrialStash.get(outsider).isEmpty(), "and takes no stash");
        level.getEntitiesOfClass(ItemEntity.class, outsider.getBoundingBox().inflate(3)).forEach(ItemEntity::discard); // its drops, the Codex too
        ServerPlayer back = level.getServer().getPlayerList().respawn(p, false, Entity.RemovalReason.KILLED);
        CoreTests.eq(h, 1, back.getInventory().countItem(Items.HEART_OF_THE_SEA), "the accessory's stack back after the respawn");
        h.assertTrue(back.getInventory().getItem(0).is(Items.DIAMOND_SWORD), "the sword back in its slot");
        CoreTests.eq(h, 0, level.getEntitiesOfClass(ItemEntity.class, TrialArena.box(run.centre())).size(), "still nothing on the arena's floor");
        h.succeed();
    }

    /** How often each listed player's stack was tossed while {@link #FIRST_TOSS_THROWS} listens. */
    private static final Map<UUID, Integer> TOSSES = new ConcurrentHashMap<>();
    /** A broken mod's listener: the first toss of a listed player throws. One instance, so the bus can unregister it. */
    private static final Consumer<ItemTossEvent> FIRST_TOSS_THROWS = e -> {
        Integer n = TOSSES.computeIfPresent(e.getPlayer().getUUID(), (id, k) -> k + 1);
        if (n != null && n == 1) throw new IllegalStateException("a test's broken toss listener");
    };

    /**
     * Task 16 fix: a restore that throws midway (here a toss listener, as a stack with no room is dropped) loses nothing and
     * gives nothing twice: the player holds what was placed, the stash exactly the rest (and the XP); a later restore gives
     * the rest, once.
     */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_death_restore", timeoutTicks = 100)
    public static void restoreThatThrowsLosesAndDoublesNothing(GameTestHelper h) {
        TrialTestKit.afterTest(h, () -> {
            NeoForge.EVENT_BUS.unregister(FIRST_TOSS_THROWS);
            TOSSES.clear();
        });
        ServerLevel level = h.getLevel();
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 8.5));
        Inventory inv = p.getInventory();
        inv.clearContent();
        inv.setItem(0, new ItemStack(Items.DIAMOND_SWORD));
        inv.setItem(1, new ItemStack(Items.GOLDEN_APPLE, 3));
        inv.setItem(39, new ItemStack(Items.DIAMOND_HELMET));
        p.containerMenu.setCarried(new ItemStack(Items.ARROW, 5));
        p.experienceLevel = 5;
        p.totalExperience = 55;
        GlobalPos altar = GlobalPos.of(level.dimension(), h.absolutePos(new BlockPos(8, 2, 8)));
        TrialStash.stash(p, altar);
        for (int i = 0; i < 36; i++) inv.setItem(i, new ItemStack(Items.DIRT, 64)); // the sword's and the apples' slots taken, no room
        TOSSES.put(p.getUUID(), 0);
        NeoForge.EVENT_BUS.addListener(EventPriority.NORMAL, false, ItemTossEvent.class, FIRST_TOSS_THROWS);
        RuntimeException thrown = null;
        try {
            TrialStash.restore(p); // the helmet's slot is free: placed; the sword has no room: dropped, and the toss throws
        } catch (RuntimeException e) {
            thrown = e;
        }
        h.assertTrue(thrown != null, "the toss listener's exception went on");
        h.assertTrue(inv.getItem(39).is(Items.DIAMOND_HELMET), "the placed part: the helmet in its own slot");
        TrialStash rest = TrialStash.get(p);
        h.assertTrue(rest.items().get(0).is(Items.DIAMOND_SWORD) && ItemStack.matches(new ItemStack(Items.GOLDEN_APPLE, 3), rest.items().get(1)),
                "the sword and the apples wait in the stash, in their slots");
        h.assertTrue(rest.items().stream().anyMatch(st -> ItemStack.matches(new ItemStack(Items.ARROW, 5), st)), "the cursor's arrows wait too");
        CoreTests.eq(h, 3L, rest.items().stream().filter(st -> !st.isEmpty()).count() + rest.extra().size(), "exactly the rest: not the helmet");
        CoreTests.eq(h, List.of(5, 55), List.of(rest.level(), rest.total()), "the XP waits in the stash");
        CoreTests.eq(h, Optional.of(altar), rest.altar(), "with its altar");
        CoreTests.eq(h, 0, p.experienceLevel, "no XP given yet");
        CoreTests.eq(h, 0, level.getEntitiesOfClass(ItemEntity.class, p.getBoundingBox().inflate(3)).size(), "nothing dropped: the toss failed");
        for (int i = 0; i < 36; i++) inv.setItem(i, ItemStack.EMPTY); // room again
        h.assertTrue(TrialStash.restore(p), "a later restore");
        CoreTests.eq(h, List.of(1, 3, 1, 5), List.of(inv.countItem(Items.DIAMOND_SWORD), inv.countItem(Items.GOLDEN_APPLE),
                inv.countItem(Items.DIAMOND_HELMET), inv.countItem(Items.ARROW)), "everything once");
        h.assertTrue(inv.getItem(0).is(Items.DIAMOND_SWORD) && inv.getItem(1).is(Items.GOLDEN_APPLE), "in their own slots");
        CoreTests.eq(h, List.of(5, 55), List.of(p.experienceLevel, p.totalExperience), "the XP once");
        h.assertTrue(TrialStash.get(p).isEmpty(), "the stash given back");
        CoreTests.eq(h, 0, level.getEntitiesOfClass(ItemEntity.class, p.getBoundingBox().inflate(3)).size(), "nothing dropped");
        h.succeed();
    }

    /**
     * Gives the player a sword in slot 0, stashes everything (as a death in a run does) and fills the inventory, so the
     * rescue's restore drops the sword, and the toss listener makes that throw once: the restore's retry waits.
     */
    private static void stashWithAThrowingRestore(ServerPlayer p, GlobalPos altar) {
        Inventory inv = p.getInventory();
        inv.clearContent();
        inv.setItem(0, new ItemStack(Items.DIAMOND_SWORD));
        TrialStash.stash(p, altar);
        for (int i = 0; i < 36; i++) inv.setItem(i, new ItemStack(Items.DIRT, 64)); // no room
        TOSSES.put(p.getUUID(), 0);
    }

    /**
     * Task 18 fix: a restore that threw waits {@code RESTORE_RETRY_TICKS} before the rescue tries again, a countdown of
     * ticks rather than a deadline on the server's tick count (which starts near 0 again when a world is loaded anew); the
     * server's stop and start forget every wait (the next world starts clean) and a logout forgets the player's: so after a
     * restart or a re-login the rest comes back at once, not a whole previous session later.
     */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_death_retry", timeoutTicks = 80)
    public static void restoreRetryIsForgottenAtARestartAndALogout(GameTestHelper h) {
        TrialTestKit.afterTest(h, () -> {
            NeoForge.EVENT_BUS.unregister(FIRST_TOSS_THROWS);
            TOSSES.clear();
        });
        ServerLevel level = h.getLevel();
        MinecraftServer server = level.getServer();
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 8.5));
        UUID id = p.getUUID();
        GlobalPos altar = GlobalPos.of(level.dimension(), h.absolutePos(new BlockPos(8, 2, 8)));
        NeoForge.EVENT_BUS.addListener(EventPriority.NORMAL, false, ItemTossEvent.class, FIRST_TOSS_THROWS);
        stashWithAThrowingRestore(p, altar);
        ServerPlayer[] again = {null};
        h.startSequence()
                .thenWaitUntil(() -> CoreTests.eq(h, 1, TOSSES.get(id), "the rescue's restore threw"))
                .thenExecute(() -> {
                    h.assertFalse(TrialStash.get(p).isEmpty() || p.getInventory().countItem(Items.DIAMOND_SWORD) > 0, "the sword waits in the stash");
                    for (int i = 0; i < 36; i++) p.getInventory().setItem(i, ItemStack.EMPTY); // room again
                })
                .thenIdle(5)
                .thenExecute(() -> {
                    h.assertFalse(TrialStash.get(p).isEmpty(), "the retry waits: five ticks with room and no restore");
                    TrialEvents.stopping(server); // a restart: the stop and the start forget every wait
                    TrialEvents.started(server);
                })
                .thenWaitUntil(() -> {
                    CoreTests.eq(h, 1, p.getInventory().countItem(Items.DIAMOND_SWORD), "after the restart the sword is back at once");
                    h.assertTrue(TrialStash.get(p).isEmpty(), "the stash given back");
                })
                .thenExecute(() -> stashWithAThrowingRestore(p, altar))
                .thenWaitUntil(() -> CoreTests.eq(h, 1, TOSSES.get(id), "the rescue's restore threw again"))
                .thenExecute(() -> {
                    GameProfile profile = p.getGameProfile();
                    p.disconnect();
                    server.getPlayerList().remove(p); // the logout forgets the player's wait
                    again[0] = TrialTestKit.login(h, profile);
                    h.assertTrue(TrialStash.get(again[0]).items().get(0).is(Items.DIAMOND_SWORD), "the stash saved with the player");
                    for (int i = 0; i < 36; i++) again[0].getInventory().setItem(i, ItemStack.EMPTY); // room
                })
                .thenWaitUntil(() -> {
                    CoreTests.eq(h, 1, again[0].getInventory().countItem(Items.DIAMOND_SWORD), "after the re-login the sword is back at once");
                    h.assertTrue(TrialStash.get(again[0]).isEmpty(), "the stash given back");
                })
                .thenSucceed();
    }

    /**
     * Task 16 fix: a death in a run undone after the Trial took the stash, then a logout before the next tick (before the
     * rescue): the stash is saved with the player and comes back after the login, with the player sent to the altar.
     */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_death_undone_logout", timeoutTicks = 100)
    public static void undoneDeathThenLogoutKeepsTheStash(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        GlobalPos altar = TrialTestKit.altar(h);
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 5.5));
        ServerPlayer friend = TrialTestKit.playerOnFloor(h, new Vec3(11.5, 2, 8.5));
        TrialRun run = runWithFriend(h, altar, p, friend, TrialTestKit.K_DEATH_UNDONE_LOGOUT);
        p.getInventory().setItem(0, new ItemStack(Items.DIAMOND_SWORD));
        p.experienceLevel = 5;
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, false, LivingDeathEvent.class, SAVE_LAST); // after TrialEvents' own
        try {
            SAVED_LAST.add(p.getUUID());
            p.hurt(p.damageSources().genericKill(), Float.MAX_VALUE);
        } finally {
            SAVED_LAST.clear();
            NeoForge.EVENT_BUS.unregister(SAVE_LAST);
        }
        h.assertTrue(p.isAlive() && !run.isActive(p.getUUID()), "saved after the Trial took the death: alive, out of the run");
        h.assertTrue(p.getInventory().isEmpty() && !TrialStash.get(p).isEmpty(), "everything in the stash");
        GameProfile profile = p.getGameProfile();
        p.disconnect();
        level.getServer().getPlayerList().remove(p); // in the same tick: before the rescue
        ServerPlayer again = TrialTestKit.login(h, profile);
        CoreTests.eq(h, Optional.of(altar), TrialStash.get(again).altar(), "the stash saved with the player");
        h.assertTrue(TrialStash.get(again).items().get(0).is(Items.DIAMOND_SWORD), "the sword in it");
        h.succeedWhen(() -> {
            h.assertTrue(again.getInventory().getItem(0).is(Items.DIAMOND_SWORD), "the sword back in its slot");
            CoreTests.eq(h, 1, again.getInventory().countItem(Items.DIAMOND_SWORD), "once");
            CoreTests.eq(h, 5, again.experienceLevel, "the XP back");
            h.assertTrue(TrialStash.get(again).isEmpty(), "the stash given back");
            h.assertTrue(again.position().distanceTo(TrialAltarBlock.standBeside(level, altar.pos())) < 0.01, "sent to the altar: " + again.position());
            h.assertTrue(run.isActive(friend.getUUID()), "the friend fights on");
        });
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
            TrialFlow.abortAtStop(server, run); // the instance from before the restart: its store no longer holds it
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

    /**
     * Decision D14 and the Task 17 fix: the beacon's first use asks again; a use confirms only as a real second use, at
     * least TrialRun.MIN_GAP ticks after the use before it (the client repeats a held use key every 4 ticks) and within the
     * window from the first; a use after the window asks again. Uses 4 and 8 ticks apart, and the key held for 40 ticks
     * (a use every 4), leave the player in, asked once; uses 12 ticks apart take the player out, home; the run goes on. The
     * run arrives for the whole test: no boss comes.
     */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_beacon_give_up", timeoutTicks = 300)
    public static void beaconGivesUpOnlyOnARealSecondUse(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        GlobalPos altar = TrialTestKit.altar(h);
        ServerPlayer starter = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 5.5));
        ServerPlayer quick = TrialTestKit.playerOnFloor(h, new Vec3(11.5, 2, 8.5));   // two uses 4 ticks apart
        ServerPlayer doubled = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 11.5)); // two uses 8 ticks apart
        ServerPlayer real = TrialTestKit.playerOnFloor(h, new Vec3(5.5, 2, 8.5));     // two uses 12 ticks apart: out
        ServerPlayer late = TrialTestKit.playerOnFloor(h, new Vec3(11.5, 2, 11.5));   // after the window: asked again; then out
        ServerPlayer held = TrialTestKit.playerOnFloor(h, new Vec3(5.5, 2, 5.5));     // the use key held for 40 ticks
        TrialTestKit.unlock(starter, Rush.STARS, 0);
        TrialTestKit.seals(starter, 3);
        TrialTimings noBoss = new TrialTimings(1000, 10, 10, TrialTimings.FAST.giveUpWindow());
        TrialRun run = TrialTestKit.start(h, starter, altar, Rush.STARS, AscensionTier.I, TrialTestKit.K_BEACON, noBoss);
        h.assertTrue(run != null && run.active().size() == 6, "all six went");
        int window = run.timings().giveUpWindow();
        BlockPos beacon = run.centre().offset(TrialArena.BEACON);
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(beacon), Direction.UP, beacon, false);
        Consumer<ServerPlayer> use = p -> level.getBlockState(beacon).useWithoutItem(level, p, hit);
        long t0 = level.getGameTime();
        long again = 1 + window + 1, end = again + 12;
        h.onEachTick(() -> {
            long dt = level.getGameTime() - t0;
            if (dt == 1) for (ServerPlayer p : List.of(quick, doubled, real, late)) use.accept(p);
            if (dt >= 1 && dt <= 41 && (dt - 1) % 4 == 0) use.accept(held);
            if (dt == 5) use.accept(quick);
            if (dt == 9) use.accept(doubled);
            if (dt == 13) use.accept(real);
            if (dt == again) {
                use.accept(late);
                h.assertTrue(run.isActive(late.getUUID()), "a use after the window: still in, asked again");
            }
            if (dt == end) use.accept(late);
        });
        Map<ServerPlayer, String> in = Map.of(starter, "the starter (no use)", quick, "two uses 4 ticks apart", doubled, "two uses 8 ticks apart",
                held, "the key held for 40 ticks");
        Map<ServerPlayer, String> out = Map.of(real, "two uses 12 ticks apart", late, "asked again after the window, then a use 12 ticks on");
        h.succeedWhen(() -> {
            h.assertTrue(level.getGameTime() - t0 > end, "every use made");
            in.forEach((p, who) -> h.assertTrue(run.isActive(p.getUUID()), who + ": still in, no real second use"));
            Vec3 home = TrialAltarBlock.standBeside(level, altar.pos());
            out.forEach((p, who) -> {
                h.assertFalse(run.isActive(p.getUUID()), who + ": a real second use within the window, out");
                h.assertTrue(p.position().distanceTo(home) < 0.01, who + ": back at the altar, " + p.position());
                h.assertTrue(Bosses2Tests.received(p, "trial.celestialascent.beacon.left"), who + ": told so");
            });
            String confirm = "trial.celestialascent.beacon.confirm";
            CoreTests.eq(h, List.of(1, 1, 1, 1), List.of(TrialTestKit.receivedCount(quick, confirm), TrialTestKit.receivedCount(doubled, confirm),
                    TrialTestKit.receivedCount(held, confirm), TrialTestKit.receivedCount(real, confirm)), "asked once each: a repeat sends nothing");
            CoreTests.eq(h, 2, TrialTestKit.receivedCount(late, confirm), "asked again after the window");
            h.assertTrue(TrialRuns.get(level.getServer()).byId(run.id()) != null && run.phase() == TrialRun.Phase.ARRIVING, "the run goes on");
        });
    }

    /** Decision D14: after a win one use of the beacon returns at once; the run then ends without failing. */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_beacon_won", timeoutTicks = 200)
    public static void beaconReturnsAtOnceAfterAWin(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        TrialTestKit.clearBestTimes(h, Rush.STARS, AscensionTier.I); // the win enters a best time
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
        trialBefore = ModConfig.ASCENSION_TRIAL_ENABLED.get();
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

    /** The switch before {@link #switchOffRefusesNewRunsOnly} changed it, or null. */
    private static Boolean trialBefore;

    /** The switch back as it was before the test (a server that runs with the Trial off keeps it off), however the test ended. */
    @AfterBatch(batch = "b2b_config_run")
    public static void restoreTrial(ServerLevel level) {
        if (trialBefore != null) ModConfig.ASCENSION_TRIAL_ENABLED.set(trialBefore);
        trialBefore = null;
    }

    /**
     * Coordinator answer 6: a won run aborted while it returns (a stop after the win) owes nothing back: its costs bought
     * the win. Its players still get the return at their next login.
     */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_stop_won", timeoutTicks = 200)
    public static void wonRunStoppedWhileReturningRefundsNothing(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        MinecraftServer server = level.getServer();
        TrialTestKit.clearBestTimes(h, Rush.STARS, AscensionTier.I); // the win enters a best time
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
     * Task 19 fix, a regression guard: a stop while a won run returns, the next start, and its winners log in again (the
     * real login): each holds the win's rewards once (what did not fit at the win, owed then, handed over at the login,
     * once), nothing is refunded, both are back at the altar, and the best times list the win once.
     */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_stop_won_login", timeoutTicks = 300)
    public static void wonRunStoppedWhileReturningPaysNothingTwiceAtTheLogin(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        MinecraftServer server = level.getServer();
        TrialRecords.get(server).clear(Rush.STARS, AscensionTier.I);
        TrialTestKit.afterTest(h, () -> TrialRecords.get(server).clear(Rush.STARS, AscensionTier.I));
        GlobalPos altar = TrialTestKit.altar(h);
        ServerPlayer starter = TrialTestKit.namedPlayerOnFloor(h, "trial-starter", new Vec3(8.5, 2, 5.5));
        ServerPlayer full = TrialTestKit.namedPlayerOnFloor(h, "trial-full", new Vec3(11.5, 2, 8.5));
        TrialRun run = runWithFriend(h, altar, starter, full, TrialTestKit.K_STOP_WON_LOGIN);
        Inventory inv = full.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) inv.setItem(i, new ItemStack(Items.COBBLESTONE, 64)); // no room for the rewards
        TrialTestKit.killBossesAsTheyCome(h, run);
        List<GameProfile> profiles = List.of(starter.getGameProfile(), full.getGameProfile());
        List<ServerPlayer> again = new ArrayList<>();
        h.onEachTick(() -> {
            if (!again.isEmpty() || run.phase() != TrialRun.Phase.RETURNING) return;
            List<ItemStack> owed = PendingItems.get(server).of(full.getUUID());
            h.assertTrue(owed.stream().anyMatch(s -> s.is(TrialItems.RUSH_TROPHY_ITEM.get())), "won: the full inventory's trophy owed: " + owed);
            TrialEvents.stopping(server); // a stop while the won run returns
            TrialEvents.started(server); // and the next start
            inv.clearContent(); // room, saved with the player at the logout
            for (ServerPlayer p : List.of(starter, full)) server.getPlayerList().remove(p); // the stop logged them out
            for (GameProfile profile : profiles) again.add(TrialTestKit.login(h, profile)); // the real login
        });
        h.succeedWhen(() -> {
            h.assertTrue(again.size() == 2, "both logged in again after the stop");
            h.assertTrue(TrialRuns.get(server).byId(run.id()) == null, "the run was aborted");
            Vec3 home = TrialAltarBlock.standBeside(level, altar.pos());
            for (ServerPlayer p : again) {
                String who = p.getGameProfile().getName();
                CoreTests.eq(h, 1, TrialRewardTests.trophies(p, Rush.STARS, AscensionTier.I), who + ": the trophy once");
                CoreTests.eq(h, 1, p.getInventory().countItem(TrialItems.TRIAL_STAR.get()), who + ": the star once");
                CoreTests.eq(h, Rush.STARS.coins(), Coins.countInventory(p), who + ": the coins once");
                CoreTests.eq(h, 1 << 1, TrialProgress.firstWins(p, Rush.STARS), who + ": one first win, tier I");
                CoreTests.eq(h, 0, AscensionAltar.seals(p), who + ": nothing refunded");
                CoreTests.eq(h, List.of(), PendingItems.get(server).of(p.getUUID()), who + ": nothing owed");
                h.assertTrue(p.position().distanceTo(home) < 0.01, who + ": back at the altar: " + p.position());
                h.assertFalse(TrialRuns.get(server).pendingReturns().containsKey(p.getUUID()), who + ": the return done");
            }
            CoreTests.eq(h, 1, TrialRecords.get(server).best(Rush.STARS, AscensionTier.I).size(), "the win listed once");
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

    /** Joins of a listed run's bosses so far (as {@link #REFUSE_SOME} counts them), by run. */
    private static final Map<UUID, Integer> JOINS = new ConcurrentHashMap<>();
    /** The game time of each join {@link #REFUSE_SOME} let in, by run, in order. */
    private static final Map<UUID, List<Long>> LET_IN = new ConcurrentHashMap<>();
    /** Refuses a listed run's boss joins but every fifth (the 1st to 4th, 6th to 9th...), which it lets in. One instance, so the bus can unregister it. */
    private static final Consumer<EntityJoinLevelEvent> REFUSE_SOME = e -> {
        if (!(e.getEntity() instanceof CelestialBoss b) || !b.inRush()) return;
        Integer n = JOINS.computeIfPresent(b.rushRun(), (id, k) -> k + 1);
        if (n == null) return;
        if (n % 5 == 0) LET_IN.get(b.rushRun()).add(e.getLevel().getGameTime());
        else e.setCanceled(true);
    };

    /**
     * Task 17 fix: a refused spawn starts no clock (the run's time starts at the first boss's successful spawn), and a
     * boss that joins resets the refusals: four refusals of the first boss, its spawn, four of the second, its spawn, and
     * the run goes on (without the reset the second boss's first refusal would be the fifth in a row and call it off).
     */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_spawn_refused_reset", timeoutTicks = 600)
    public static void bossThatJoinsResetsTheRefusalsAndStartsTheClock(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        MinecraftServer server = level.getServer();
        GlobalPos altar = TrialTestKit.altar(h);
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 5.5));
        p.getAbilities().invulnerable = true; // a long fight: no boss takes the only player out
        TrialTestKit.unlock(p, Rush.STARS, 0);
        TrialTestKit.seals(p, 3);
        TrialRun run = TrialTestKit.start(h, p, altar, Rush.STARS, AscensionTier.I, TrialTestKit.K_SPAWN_RESET);
        h.assertTrue(run != null, "the run started");
        JOINS.put(run.id(), 0);
        LET_IN.put(run.id(), new CopyOnWriteArrayList<>());
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, false, EntityJoinLevelEvent.class, REFUSE_SOME);
        TrialTestKit.afterTest(h, () -> {
            NeoForge.EVENT_BUS.unregister(REFUSE_SOME);
            JOINS.remove(run.id());
            LET_IN.remove(run.id());
        });
        h.onEachTick(() -> {
            if (run.bossIndex() != 0 || run.phase() != TrialRun.Phase.FIGHT) return;
            CelestialBoss b = run.currentBoss(level);
            if (b == null || !b.isAlive() || b.tickCount < 1) return;
            CoreTests.eq(h, LET_IN.get(run.id()).get(0), run.startTick(), "the clock started at the first boss's spawn, not at its first refused one");
            b.hurt(b.damageSources().genericKill(), Float.MAX_VALUE); // the first boss beaten: the second one's turn
            b.discard();
        });
        h.succeedWhen(() -> {
            CoreTests.eq(h, 10, JOINS.get(run.id()), "ten joins: four refused, one in, four refused, one in");
            h.assertTrue(TrialRuns.get(server).byId(run.id()) != null, "the run goes on");
            CoreTests.eq(h, 1, run.bossIndex(), "the second boss's turn");
            CelestialBoss b = run.currentBoss(level);
            h.assertTrue(b != null && b.isAlive(), "the second boss came after its four refusals");
            CoreTests.eq(h, 0, run.spawnRefusals(), "its join reset the count");
            CoreTests.eq(h, LET_IN.get(run.id()).get(0), run.startTick(), "the clock's start is still the first boss's spawn");
            h.assertFalse(Bosses2Tests.received(p, "trial.celestialascent.aborted"), "never called off");
        });
    }

    /**
     * Task 17 fix: what a crashed run left at a slot (an item, an XP orb, a mob: after a crash the start found the arena's
     * entities not yet loaded, so its end's sweep found nothing) is gone when the next run's first boss comes there: the
     * arrival's end sweeps the arena and discards its drops. A stack the run's own player threw while arriving stays.
     */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_arrival_clears", timeoutTicks = 100)
    public static void arrivalClearsWhatACrashedRunLeft(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        GlobalPos altar = TrialTestKit.altar(h);
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 5.5));
        TrialTestKit.unlock(p, Rush.STARS, 0);
        TrialTestKit.seals(p, 3);
        int slot = TrialRuns.get(level.getServer()).freeSlot();
        BlockPos c = TrialTestKit.grid(TrialTestKit.K_ARRIVAL_CLEARS).centre(slot);
        TrialTestKit.afterTest(h, () -> TrialTestKit.clearArena(level, c)); // also should the test fail before the run takes the slot
        TrialArena.force(level, c, true);
        CoreTests.untilTheyTick(level, c.getX() >> 4, c.getZ() >> 4, 2);
        ItemEntity item = new ItemEntity(level, c.getX() + 4.5, c.getY() + 1, c.getZ() + 4.5, new ItemStack(Items.DIAMOND));
        ExperienceOrb orb = new ExperienceOrb(level, c.getX() - 4.5, c.getY() + 1, c.getZ() + 4.5, 7);
        Pig mob = EntityType.PIG.create(level);
        mob.moveTo(c.getX() + 6.5, c.getY() + 1, c.getZ() - 6.5);
        mob.setNoAi(true);
        for (Entity e : List.of(item, orb, mob)) level.addFreshEntity(e);
        TrialRun run = TrialTestKit.start(h, p, altar, Rush.STARS, AscensionTier.I, TrialTestKit.K_ARRIVAL_CLEARS);
        h.assertTrue(run != null && run.slot() == slot, "the run started at that slot");
        h.assertTrue(!item.isRemoved() && !orb.isRemoved() && !mob.isRemoved(), "what was left is there as the run arrives");
        ItemEntity thrown = p.drop(new ItemStack(Items.EMERALD), true); // as the drop key does: the player its thrower
        h.assertTrue(thrown != null && TrialArena.inside(run.centre(), thrown.position()), "the run's player threw a stack in the arena");
        // Task 19 fix: the run's own projectiles and pets stay as well; another's go.
        Arrow shot = new Arrow(level, p, new ItemStack(Items.ARROW), null); // the run's player shot it while arriving
        shot.moveTo(c.getX() + 3.5, c.getY() + 0.5, c.getZ() + 8.5);
        Arrow stray = new Arrow(EntityType.ARROW, level); // nobody's
        stray.moveTo(c.getX() - 3.5, c.getY() + 0.5, c.getZ() + 8.5);
        Wolf pet = EntityType.WOLF.create(level); // the run's player's own
        pet.moveTo(c.getX() + 8.5, c.getY(), c.getZ() + 3.5);
        pet.setTame(true, false);
        pet.setOwnerUUID(p.getUUID());
        Wolf strangers = EntityType.WOLF.create(level); // a player's not on the roster
        strangers.moveTo(c.getX() - 8.5, c.getY(), c.getZ() + 3.5);
        strangers.setTame(true, false);
        strangers.setOwnerUUID(UUID.randomUUID());
        for (Wolf w : List.of(pet, strangers)) w.setNoAi(true);
        for (Entity e : List.of(shot, stray, pet, strangers)) h.assertTrue(level.addFreshEntity(e), "added: " + e);
        h.succeedWhen(() -> {
            h.assertTrue(run.currentBoss(level) != null, "the first boss came");
            h.assertTrue(item.isRemoved(), "the item left there is gone");
            h.assertTrue(orb.isRemoved(), "the XP orb too");
            h.assertTrue(mob.isRemoved(), "and the mob");
            h.assertFalse(thrown.isRemoved(), "the stack the run's player threw stays");
            h.assertFalse(shot.isRemoved(), "the arrow the run's player shot stays");
            h.assertFalse(pet.isRemoved(), "the run's player's tamed wolf stays");
            h.assertTrue(stray.isRemoved(), "an arrow nobody shot goes");
            h.assertTrue(strangers.isRemoved(), "a wolf tamed by a player not on the roster goes");
        });
    }

    /**
     * Task 17 fix: the run's own boss unloaded with its chunk and loaded again (the same UUID) is no stale rush boss: the
     * join check finds its run holding it, so it fights on.
     */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_boss_reload", timeoutTicks = 100)
    public static void currentBossLoadedAgainFightsOn(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        GlobalPos altar = TrialTestKit.altar(h);
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 5.5));
        p.getAbilities().invulnerable = true;
        TrialTestKit.unlock(p, Rush.STARS, 0);
        TrialTestKit.seals(p, 3);
        TrialRun run = TrialTestKit.start(h, p, altar, Rush.STARS, AscensionTier.I, TrialTestKit.K_BOSS_RELOAD);
        CelestialBoss[] again = {null};
        long[] at = {-1};
        h.onEachTick(() -> {
            if (again[0] != null || run.phase() != TrialRun.Phase.FIGHT) return;
            CelestialBoss b = run.currentBoss(level);
            if (b == null || b.tickCount < 1) return;
            CompoundTag saved = b.saveWithoutId(new CompoundTag());
            b.remove(Entity.RemovalReason.UNLOADED_TO_CHUNK); // its chunk unloaded
            CelestialBoss copy = (CelestialBoss) b.getType().create(level);
            copy.load(saved); // as its chunk loads again: the same UUID, the same run
            h.assertTrue(copy.getUUID().equals(b.getUUID()) && level.addFreshEntity(copy), "loaded again with its UUID");
            again[0] = copy;
            at[0] = level.getGameTime();
        });
        h.succeedWhen(() -> {
            h.assertTrue(again[0] != null && level.getGameTime() > at[0] + 3, "a few ticks after it loaded again");
            h.assertFalse(again[0].isRemoved(), "not taken for a stale rush boss");
            h.assertTrue(run.currentBoss(level) == again[0], "its run fights it on");
            CoreTests.eq(h, 0, run.bossIndex(), "still the first boss");
            CoreTests.eq(h, TrialRun.Phase.FIGHT, run.phase(), "its fight goes on");
        });
    }
}

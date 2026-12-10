package com.celestialascent.trial;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.ArenaEditData;
import com.celestialascent.boss.ArenaEdits;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.core.Scheduler;
import com.celestialascent.core.Travel;
import com.mojang.logging.LogUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.HoneycombItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RespawnAnchorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.item.ItemTossEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.entity.player.PlayerRespawnPositionEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The Trial's listeners (B2b decision J): the tick, deaths, the respawn, login and logout, level changes, the no-building
 * rule and the guard on bosses' blocks (B3a: fixed edits, no change in place), the server's stop and start (decision D15:
 * refunds and returns), a stale rush boss joining. They serve every run
 * kind (the Trial's colosseum and B3a's Zenith) through the run link ({@link TrialRuns#runOf}: a player's id, or a boss's
 * rush link or {@link RunLinked} link).
 * <p>
 * How a death, a respawn, a logout and a change of level meet the flow: each takes the player out of the run's active set
 * at once, in its own event, before the flow's next step (which only drops players it finds gone: offline, elsewhere,
 * dead, out of the box), so the flow never sees a run's player dead or offline and a logout always leaves its pending
 * return. Every teleport of a run's player out of the arena (a return, the win's send-home, a respawn) comes after they
 * left the active set, so no change of level is taken for a second leaving. A death that another listener undoes after
 * this mod's took the stash is caught at the next tick ({@link #rescueUndoneDeaths}).
 */
@EventBusSubscriber(modid = CelestialAscent.MODID)
public final class TrialEvents {
    private TrialEvents() {}

    private static final Logger LOGGER = LogUtils.getLogger();
    /**
     * The players whose death in a run took a stash in this very death ({@link #onDeath}): their death's drops, which other
     * mods add at LivingDropsEvent (an accessory mod's slots), go into it too ({@link #onDrops}). A death and its drops come
     * in one call, so the set is emptied at every tick's end; a death outside a run takes its player out.
     */
    private static final Set<UUID> STASHED_NOW = ConcurrentHashMap.newKeySet();
    /**
     * A player whose restore threw waits this many more ticks before the rescue tries again (no error logged every tick).
     * A countdown, one less every tick, not a deadline on the server's tick count: that count starts near 0 again when a
     * world is loaded anew in the same game, while this static map lives on. Emptied at the server's stop and start; a
     * player's entry goes at their logout.
     */
    private static final Map<UUID, Integer> RESTORE_RETRY = new ConcurrentHashMap<>();
    /** The ticks between a restore that threw and the rescue's next try. */
    static final int RESTORE_RETRY_TICKS = 100;
    /**
     * The run's players whose open menu this mod closes at their logout ({@link #closeMenuKeepingItsDrops}): what the close
     * tosses is caught here ({@link #onToss}) instead of dropping in the arena.
     */
    private static final Map<UUID, List<ItemStack>> CLOSING = new ConcurrentHashMap<>();

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post e) {
        STASHED_NOW.clear();
        RESTORE_RETRY.replaceAll((id, left) -> left - 1);
        RESTORE_RETRY.values().removeIf(left -> left <= 0);
        rescueUndoneDeaths(e.getServer());
        TrialFlow.tick(e.getServer());
    }

    @SubscribeEvent
    public static void onStopping(ServerStoppingEvent e) {
        stopping(e.getServer());
    }

    @SubscribeEvent
    public static void onStarted(ServerStartedEvent e) {
        started(e.getServer());
    }

    /**
     * A server stop (players still online, levels loaded; the world is saved after it): the summoning rituals' pending
     * stakes owed back (decision H), then every run aborted, its costs owed back and its players' returns pending
     * (decision D15). An aborted run is gone from the saved runs, so the next start finds nothing to refund again. Public:
     * tests call it (a GameTest cannot stop the server).
     */
    public static void stopping(MinecraftServer server) {
        settle(server, "stop");
    }

    /**
     * A start: stakes and runs still saved were never settled by a stop (a crash skips ServerStoppingEvent): settled the
     * same way. No player is online yet, so an active one of a run gets the pending return. Public: tests call it.
     */
    public static void started(MinecraftServer server) {
        settle(server, "start");
    }

    private static void settle(MinecraftServer server, String when) {
        STASHED_NOW.clear(); // the static sets outlive a world: the next one starts clean
        RESTORE_RETRY.clear();
        int stakes = PendingItems.get(server).refundRituals();
        int runs = TrialRuns.get(server).runs().size();
        TrialFlow.abortAll(server);
        if (stakes > 0 || runs > 0) LOGGER.info("The Trial at the server's {}: {} runs aborted, {} summoning stakes owed back", when, runs, stakes);
    }

    /**
     * A run's boss (by either link, TrialRuns.runLink) joining a level while its run does not hold it as its current boss
     * (a chunk loaded after a crash, a run ended while it was unloaded) goes on its next tick, if it is in the level then:
     * discarded, so its remove() restores
     * its edits (decision D15). The flow's own spawn notes the boss in its run before it joins (TrialFlow.spawnBoss). A minor
     * boss is skipped (final fix): a rush Colossus's guard shares its rush (EnderColossus.callGuard) but is never its run's
     * current boss, and leaves by its own checks once its Colossus is gone.
     */
    @SubscribeEvent
    public static void onJoin(EntityJoinLevelEvent e) {
        if (!(e.getLevel() instanceof ServerLevel level) || !(e.getEntity() instanceof CelestialBoss boss) || boss.minorBoss()) return;
        UUID link = TrialRuns.runLink(boss);
        if (link == null) return;
        TrialRun run = TrialRuns.get(level.getServer()).byId(link);
        if (run != null && boss.getUUID().equals(run.bossId())) return;
        Scheduler.later(level, 1, () -> {
            if (!boss.isRemoved() && boss.isAddedToLevel()) boss.discard(); // not if its join was cancelled after this listener
        });
    }

    /**
     * Last, and only if no listener cancelled the death: a run's boss's death (by either link, TrialRuns.runLink) is noted
     * by its run; a player who dies in a
     * run keeps everything (decision D11: every slot and the XP into the stash, so nothing drops whatever keepInventory
     * says, and the drops other mods add go there too, {@link #onDrops}) and is out of it.
     */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDeath(LivingDeathEvent e) {
        if (e.getEntity() instanceof CelestialBoss boss && TrialRuns.runLink(boss) != null) {
            TrialFlow.onBossDeath(boss);
        } else if (e.getEntity() instanceof ServerPlayer p) {
            TrialRun run = TrialRuns.get(p.server).runOf(p.getUUID());
            if (run == null) {
                STASHED_NOW.remove(p.getUUID()); // a death outside a run (after an undone one this tick) drops as usual
                return;
            }
            TrialStash.stash(p, run.altar());
            STASHED_NOW.add(p.getUUID());
            TrialFlow.leave(p, false);
        }
    }

    /**
     * The drops of a death that took a stash (decision D11): other mods add theirs here (Curios and other accessory mods,
     * their slots' stacks), and in the arena the run's end would sweep them away. They go into the stash's extra stacks,
     * given back at the respawn, and the drops are cleared and cancelled. Last, so the other mods have added theirs, and
     * only if no listener cancelled the drops (a grave mod that took them keeps them). A mod registering its own LOWEST
     * listener after this one could still add drops after ours: those drop as usual.
     */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDrops(LivingDropsEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || !STASHED_NOW.remove(p.getUUID())) return;
        List<ItemStack> found = new ArrayList<>();
        for (ItemEntity drop : e.getDrops()) found.add(drop.getItem());
        e.getDrops().clear();
        e.setCanceled(true);
        TrialStash.keep(p, found);
    }

    /**
     * A death in a run that a later listener undid (one of the same LOWEST priority registered after this mod's cancelled
     * it, or brought the player back to life) leaves the player alive, out of the run, their things in the stash. A dead
     * player is skipped, and the respawn gives the stash back in the same call that copies it to the new player: so a
     * living player holds a stash only after such an undo, after a logout whose open inventory found no room
     * (TrialStash.keepOpenInventory), or after a restore that threw (the rest waits there). Every tick each one gets it
     * back at once (one whose restore threw after {@link #RESTORE_RETRY_TICKS} ticks) and, while still where they died (an
     * arena dimension, the Trial's or the Zenith's, or a running arena of any level), goes to the run's altar (or their
     * respawn point if it is gone). A stash left empty by a read is dropped.
     */
    static void rescueUndoneDeaths(MinecraftServer server) {
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (p.isDeadOrDying() || !p.hasData(TrialStash.TYPE)) continue;
            TrialStash held = TrialStash.get(p);
            if (held.isEmpty()) {
                p.removeData(TrialStash.TYPE);
                continue;
            }
            if (RESTORE_RETRY.containsKey(p.getUUID())) continue; // its restore threw: waiting for the next try
            restoreLogged(p);
            TrialRuns runs = TrialRuns.get(server);
            if (held.altar().isPresent() && runs.runOf(p.getUUID()) == null
                    && (Travel.arenaDimension(p.level().dimension()) || runs.arenaAt(p.level(), p.blockPosition()))) {
                TrialFlow.returnSafely(p, held.altar().get());
            }
        }
    }

    /**
     * Gives the stash back (TrialStash.restore). Should it throw (another mod's listener), the error is logged and what was
     * not placed waits in the stash for the rescue's next try ({@link #rescueUndoneDeaths}), so neither the respawn nor the
     * server's tick fails.
     */
    private static void restoreLogged(ServerPlayer p) {
        try {
            TrialStash.restore(p);
            RESTORE_RETRY.remove(p.getUUID());
        } catch (RuntimeException ex) {
            RESTORE_RETRY.put(p.getUUID(), RESTORE_RETRY_TICKS);
            LOGGER.error("The Trial could not give {} all their things back; the rest waits in their stash", p.getGameProfile().getName(), ex);
        }
    }

    /**
     * After a death in a run: the respawn beside the run's altar while it is still a run's altar (a Trial Altar or the
     * Ascension Altar: TrialFlow.runAltar), else the normal one (decision D11). Last, so the altar holds over another mod's
     * general respawn rule. A charge vanilla's respawn lookup took from the player's anchor before this event goes back
     * ({@link #giveBackAnchorCharge}).
     */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onRespawnPosition(PlayerRespawnPositionEvent e) {
        if (e.isFromEndFight() || !(e.getEntity() instanceof ServerPlayer p) || !p.hasData(TrialStash.TYPE)) return;
        Optional<GlobalPos> altar = TrialStash.get(p).altar();
        if (altar.isEmpty()) return;
        ServerLevel level = p.server.getLevel(altar.get().dimension());
        if (level == null || !TrialFlow.runAltar(level.getBlockState(altar.get().pos()))) return;
        Vec3 at = TrialAltarBlock.standBeside(level, altar.get().pos());
        e.setDimensionTransition(new DimensionTransition(level, at, Vec3.ZERO, p.getYRot(), 0f, DimensionTransition.DO_NOTHING));
        giveBackAnchorCharge(p, e);
    }

    /**
     * Nothing is lost in the Trial (decision D11): vanilla's respawn lookup, run before {@link PlayerRespawnPositionEvent},
     * took a charge of the player's respawn anchor although the altar's spot replaced the anchor's. It takes one exactly
     * when the spawn is an anchor, not forced, and the lookup found a spot there (the original transition misses no block):
     * that charge goes back.
     */
    private static void giveBackAnchorCharge(ServerPlayer p, PlayerRespawnPositionEvent e) {
        BlockPos spawn = p.getRespawnPosition();
        ServerLevel level = p.server.getLevel(p.getRespawnDimension());
        if (spawn == null || level == null || p.isRespawnForced() || e.getOriginalDimensionTransition().missingRespawnBlock()) return;
        BlockState s = level.getBlockState(spawn);
        if (s.getBlock() instanceof RespawnAnchorBlock && s.getValue(RespawnAnchorBlock.CHARGE) < RespawnAnchorBlock.MAX_CHARGES) {
            level.setBlock(spawn, s.setValue(RespawnAnchorBlock.CHARGE, s.getValue(RespawnAnchorBlock.CHARGE) + 1), Block.UPDATE_ALL);
        }
    }

    /**
     * The respawn: the stash goes back (the same slots where free; the respawn put the player at the altar already, so a
     * pending return from a stop meanwhile is dropped), then what a login does for a player who logged in dead. First of
     * the respawn's listeners, so each stack finds its own slot before another listener's gift takes it.
     */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || e.isEndConquered()) return;
        if (p.hasData(TrialStash.TYPE) && !TrialStash.get(p).isEmpty()) {
            TrialRuns.get(p.server).takePendingReturn(p.getUUID());
            restoreLogged(p);
        }
        welcome(p); // a pending return, the trial-dimension check, items owed
    }

    /**
     * A run's player who logs out is out, and comes back to its altar at their next login (decision D12). It runs before
     * the logout saves the player and before the flow's next step (which would drop the offline player without a return).
     * What they hold in an open menu (the cursor; the crafting grid; another menu's own grid, {@link #closeMenuKeepingItsDrops})
     * goes into their inventory first, saved with them (TrialStash.keepOpenInventory): the menu closed after the save
     * would drop it in the arena. Every logout forgets the player's wait for a restore's retry ({@link #RESTORE_RETRY}).
     */
    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p)) return;
        RESTORE_RETRY.remove(p.getUUID());
        TrialRuns runs = TrialRuns.get(p.server);
        TrialRun run = runs.runOf(p.getUUID());
        if (run == null) return;
        TrialStash.keepOpenInventory(p, closeMenuKeepingItsDrops(p));
        TrialFlow.leave(p, false);
        runs.setPendingReturn(p.getUUID(), run.altar());
    }

    /**
     * Closes a menu other than the inventory (a crafting table's, an anvil's, another mod's) of a run's player at their
     * logout, before the save, and returns what its close gave back. For a disconnecting player vanilla's close drops the
     * cursor's stack and a temporary grid's stacks where the player stands (AbstractContainerMenu.removed and
     * clearContainer put them back only for a connected, living player): those drops are the player's tosses, caught here
     * ({@link #onToss}) instead of landing in the arena. A container that keeps its items (a chest, a backpack) keeps them.
     * The limit: a mod's menu that spawns its items otherwise than as the player's toss still drops them. A close that
     * throws (another mod's listener) is logged; what it tossed before is returned all the same.
     */
    static List<ItemStack> closeMenuKeepingItsDrops(ServerPlayer p) {
        if (p.containerMenu == p.inventoryMenu) return List.of();
        List<ItemStack> caught = new ArrayList<>();
        CLOSING.put(p.getUUID(), caught);
        try {
            p.doCloseContainer(); // its client is gone: no close packet
        } catch (RuntimeException ex) {
            LOGGER.error("The Trial could not close {}'s open menu at their logout", p.getGameProfile().getName(), ex);
        } finally {
            CLOSING.remove(p.getUUID());
        }
        return caught;
    }

    /**
     * A toss while this mod closes a run's player's menu at their logout ({@link #closeMenuKeepingItsDrops}): caught and
     * cancelled, so it never lands in the arena. Last, and only if no listener cancelled it.
     */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onToss(ItemTossEvent e) {
        List<ItemStack> into = CLOSING.get(e.getPlayer().getUUID());
        if (into == null) return;
        into.add(e.getEntity().getItem().copy());
        e.setCanceled(true);
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) welcome(p);
    }

    /**
     * A login (public: tests call it as the login does): a pending return puts the player at its altar (or their respawn
     * point if it is gone), with a line saying where; a player in an arena dimension (the Trial's or the Zenith's) without a
     * run (a crash) goes to their respawn point; what is owed to them is delivered (decision D15) once they are out of every
     * arena (TrialFlow.deliverOwed, Task 19 fix: a return that left them in one keeps it owed). A player who logs in dead
     * waits: their respawn runs this ({@link #onRespawn}).
     */
    public static void welcome(ServerPlayer p) {
        if (p.isDeadOrDying()) return; // on the death screen: the respawn does it
        TrialRuns runs = TrialRuns.get(p.server);
        GlobalPos back = runs.takePendingReturn(p.getUUID());
        if (back != null) {
            boolean atAltar = TrialFlow.returnToAltar(p, back);
            p.sendSystemMessage(Component.translatable(atAltar ? "trial.celestialascent.returned" : "trial.celestialascent.returned_spawn")
                    .withStyle(ChatFormatting.GOLD));
        } else if (Travel.arenaDimension(p.level().dimension()) && runs.runOf(p.getUUID()) == null) {
            TrialFlow.toRespawnPoint(p);
        }
        TrialFlow.deliverOwed(p);
    }

    /** A run's player who goes to another level by any means is out (decision D12); the start's own teleport goes into the run's level. */
    @SubscribeEvent
    public static void onChangedDimension(PlayerEvent.PlayerChangedDimensionEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p)) return;
        TrialRun run = TrialRuns.get(p.server).runOf(p.getUUID());
        if (run != null && !e.getTo().equals(run.level())) TrialFlow.leave(p, false);
    }

    /**
     * The no-building rule (decision D9): no player but a creative one breaks or places a block, or empties a bucket, in the
     * trial or Zenith dimension (Travel.arenaDimension, B3a decision D5), nor in a running arena of any level (the
     * GameTests' overworld). Boss edits are no player actions.
     * The arena dimensions are refused on either side (the client predicts no bucket there either); a running arena is
     * known to the server only. A break of a block a boss raised is let through ({@link #onBreak}), unless the boss marked
     * it fixed. Wherever they stand, a boss's blocks are never changed in place by a player who is not creative (a tool's
     * change, honeycomb: {@link #editGuarded}).
     */
    public static boolean buildingRefused(@Nullable Entity who, LevelAccessor level, BlockPos pos) {
        if (!(who instanceof Player p) || p.isCreative() || !(level instanceof Level l)) return false;
        if (Travel.arenaDimension(l.dimension())) return true;
        return l instanceof ServerLevel sl && TrialRuns.get(sl.getServer()).arenaAt(sl, pos);
    }

    /**
     * A break the no-building rule refuses ({@link #buildingRefused}), but for a block a boss raised: one of its arena edits
     * (ArenaEditData.isBossPlaced), which the fights expect players to break (the Astral Seraph's pillar and choir crystals,
     * the Storm Titan's lightning rods, the Sentinel Construct's pylon end rods, the Tide Titan's reef). Such a block drops
     * nothing (ArenaLoot) and the edits are restored after the fight. Final fix: decision D9 had refused them too. A
     * fixed edit (ArenaEdits.fixed: the First Ascendant's realm floors and gate lamps, his Ender pillars and pylon bodies,
     * no target of his fight; his end rods are plain) is refused to every player but a creative one, in any level
     * ({@link #fixedEdit}, B3a Task 11 fix, Task 12).
     */
    @SubscribeEvent
    public static void onBreak(BlockEvent.BreakEvent e) {
        if (fixedEdit(e.getPlayer(), e.getLevel(), e.getPos())) {
            e.setCanceled(true);
            return;
        }
        if (!buildingRefused(e.getPlayer(), e.getLevel(), e.getPos())) return;
        if (e.getLevel() instanceof ServerLevel sl && ArenaEditData.get(sl).isBossPlaced(e.getPos(), e.getState())) return;
        e.setCanceled(true);
    }

    /**
     * Whether a boss's fixed edit stands at {@code pos} (ArenaEdits.isFixed of its standing tag, ArenaEditData.standingTag:
     * the block still the one placed) and {@code who} is no creative player. In any level: such an edit is a boss's floor,
     * lamp or cover, never something to break. Server only.
     */
    static boolean fixedEdit(@Nullable Player who, LevelAccessor level, BlockPos pos) {
        if (who != null && who.isCreative() || !(level instanceof ServerLevel sl)) return false;
        return ArenaEdits.isFixed(ArenaEditData.get(sl).standingTag(sl, pos));
    }

    /**
     * Whether a boss's block stands at {@code pos} (ArenaEditData.isBossPlaced: a recorded edit, still the block the boss
     * put there) and {@code who} is no creative player (null: a machine's use counts as a player's). Such a block is never
     * changed in place (B3a Task 11 fix), in any level, a running arena or not: the restore after the fight puts the
     * original back only over the boss's own block or a free place (ArenaEditData.stillTheBoss) and takes anything else for
     * a player's build, which stays while the original drops as an item. An axe's scraped or stripped block, a shovel's
     * path, a hoe's farmland or a waxed block would stay so for good, and leak the original (oxidized copper in the
     * knight's floor once leaked Zenith Stone). Server only: a client predicts the change, and the server's block update
     * after the use sets it right.
     * <p>The guard sees only what a player does. A dispenser's honeycomb waxes the block before it with a plain setBlock and
     * posts no NeoForge event, so no guard can see it. Hence the rule: no boss places a block that a tool or wax can change in place
     * (no weathering copper, nothing strippable, scrapable, tillable or waxable). ElementsRealmTests.noQuarterBlockChangesInPlace
     * holds the First Ascendant's realm floors to it, EnderRealmTests.enderMovesAndPlacesOnlyInTheirRealm his pillars,
     * pylons and end rods (Task 12).
     */
    static boolean editGuarded(@Nullable Player who, LevelAccessor level, BlockPos pos, BlockState state) {
        if (who != null && who.isCreative() || !(level instanceof ServerLevel sl)) return false;
        return ArenaEditData.get(sl).isBossPlaced(pos, state);
    }

    /**
     * A tool's change of a block in place (an axe's strip, scrape or wax-off, a shovel's path or douse, a hoe's tilling,
     * any mod tool through NeoForge's item abilities; asked or done) on a boss's block: refused ({@link #editGuarded}). The
     * tool then does nothing there.
     */
    @SubscribeEvent
    public static void onToolModify(BlockEvent.BlockToolModificationEvent e) {
        if (editGuarded(e.getPlayer(), e.getLevel(), e.getPos(), e.getState())) e.setCanceled(true);
    }

    /**
     * Honeycomb waxes with a plain setBlock and posts no event of its own (HoneycombItem.useOn): its use on a boss's block
     * is refused before the item acts ({@link #editGuarded}), with FAIL, and the honeycomb is kept.
     */
    @SubscribeEvent
    public static void onWax(PlayerInteractEvent.RightClickBlock e) {
        if (e.getItemStack().getItem() instanceof HoneycombItem
                && editGuarded(e.getEntity(), e.getLevel(), e.getPos(), e.getLevel().getBlockState(e.getPos()))) {
            e.setCanceled(true);
            e.setCancellationResult(InteractionResult.FAIL);
        }
    }

    @SubscribeEvent
    public static void onPlace(BlockEvent.EntityPlaceEvent e) {
        if (buildingRefused(e.getEntity(), e.getLevel(), e.getPos())) e.setCanceled(true);
    }

    /** NeoForge 21.1 has no bucket event: the bucket's use is refused (filled or empty, a fish bucket too). */
    @SubscribeEvent
    public static void onBucket(PlayerInteractEvent.RightClickItem e) {
        if (e.getItemStack().getItem() instanceof BucketItem && buildingRefused(e.getEntity(), e.getLevel(), e.getPos())) {
            e.setCanceled(true);
            e.setCancellationResult(InteractionResult.FAIL);
        }
    }
}

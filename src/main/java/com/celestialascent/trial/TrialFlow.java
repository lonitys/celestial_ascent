package com.celestialascent.trial;

import com.celestialascent.abyss.Abyss;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.core.Travel;
import com.mojang.logging.LogUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.ThrownTrident;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The Trial's flow (B2b spec §3, decisions D7 to D10, D13 to D15): every server tick steps every run through its phases,
 * spawns its bosses one after another, pauses between them, ends it with a win, a failure or an abort ({@link #abortAtStop}:
 * a server stop, runs found at a start after a crash; {@link #abortNow}: a run that cannot go on), keeps its boss bar, and
 * answers the Return Beacon ({@link #beacon}).
 * <p>
 * The phases: ARRIVING until its deadline, then (the arena cleared of what a crashed run left, {@link #clearLeftovers}) the
 * first boss; FIGHT until the boss's removal after its death (its death scene plays); then PAUSE until its deadline and
 * the next boss (before the Great Rush's last, ARRIVING again in its Zenith arena: {@link #moveOn}), or after the last
 * boss the win (or, with no winner online, the failure: coordinator amendment 5) and RETURNING until its deadline, then
 * everyone still in the arena back to the altar. Each step first drops the active players who are gone (offline, in
 * another level, dead, a spectator, out of the arena's box: that one, still in the level, back to the altar); with nobody
 * left the run fails, unless the last boss already died (decision F: its winners are held, so the run is won at its
 * removal) or it was won (it ends).
 * <p>
 * No run waits for good: a boss gone without a death comes again after {@link #MISSING_TICKS}, one whose spawn is refused
 * {@link #MAX_SPAWN_REFUSALS} times in a row aborts the run, a corpse is taken away after {@link #DEATH_WAIT}, and with
 * nobody left every phase ends; each way out goes through {@link #end}, which frees the slot and lets the chunks go. A
 * boss is spawned only on entering FIGHT (from ARRIVING, from PAUSE, or for a missing one), a win comes only once (FIGHT
 * to RETURNING), and a player leaves the active set before being sent anywhere.
 */
public final class TrialFlow {
    private TrialFlow() {}

    /** At a pause every active player below this share of their max health is set to it (spec §3: at least 50 %; effects stay). */
    public static final float HEAL_SHARE = 0.5f;
    /** A run's boss gone without a death (discarded) for this many ticks comes again (coordinator answer 7). */
    public static final int MISSING_TICKS = 40;
    /**
     * A dead boss still there this many ticks after its death (its death scene lasts at most {@link CelestialBoss#DEATH_TICKS})
     * is taken away, so a corpse that never goes holds no run, slot or chunks for good.
     */
    public static final int DEATH_WAIT = CelestialBoss.DEATH_TICKS + 60;
    /**
     * A boss whose spawn is refused (its join cancelled by another mod's listener) is tried again after {@link #MISSING_TICKS};
     * this many refusals in a row abort the run with its refund (coordinator amendment 5), so it never tries for good.
     */
    public static final int MAX_SPAWN_REFUSALS = 5;
    private static final Logger LOGGER = LogUtils.getLogger();

    /**
     * Whether a block is a run's altar: a Trial Altar or the Ascension Altar (B3a decision D5). Either is accepted where
     * only the altar's position is known (the death stash, the pending returns), not the run's kind.
     */
    public static boolean runAltar(BlockState s) {
        return s.getBlock() instanceof TrialAltarBlock || s.is(Abyss.ASCENSION_ALTAR.get());
    }

    /** A line of the run's kind, with the run's title: {@code trial.celestialascent.<what>} for a rush, {@code zenith.celestialascent.<what>} for an ascent. */
    static MutableComponent runLine(TrialRun run, String what) {
        String prefix = run.kind() == TrialRun.Kind.ZENITH ? "zenith.celestialascent." : "trial.celestialascent.";
        return Component.translatable(prefix + what, run.title());
    }

    /** Steps every run (TrialEvents, every server tick). */
    public static void tick(MinecraftServer server) {
        TrialRuns runs = TrialRuns.get(server);
        List<TrialRun> all = runs.runs();
        if (all.isEmpty()) return;
        for (TrialRun run : all) step(server, runs, run);
        runs.setDirty();
    }

    static void step(MinecraftServer server, TrialRuns runs, TrialRun run) {
        ServerLevel level = server.getLevel(run.level());
        if (level == null) { // its level is gone (a datapack removed): the run cannot go on, aborted with its refund
            abortNow(server, run);
            return;
        }
        long now = level.getGameTime();
        dropTheGone(server, level, run);
        if (run.active().isEmpty()) {
            if (run.phase() == TrialRun.Phase.RETURNING) { // won, and nobody left to send back
                end(server, run);
                return;
            }
            if (!lastBossDied(run)) { // bosses remain (decision D13)
                fail(server, run);
                return;
            }
            // the last boss died with its winners held (decision F): the run is won at its removal all the same (with none held, it fails there)
        }
        switch (run.phase()) {
            case ARRIVING -> {
                if (now >= run.deadline()) {
                    clearLeftovers(level, run);
                    spawnBoss(level, run, now); // FIGHT from here on, its join refused or not: the arrival ends once
                }
            }
            case FIGHT -> fight(server, level, run, now);
            case PAUSE -> {
                if (now >= run.deadline()) {
                    if (run.next() != null && run.bossIndex() + 1 == run.bosses().size() - 1) {
                        moveOn(server, level, run, now); // the Great Rush's last act: into the Zenith
                    } else {
                        run.nextBoss();
                        spawnBoss(level, run, now);
                    }
                }
            }
            case RETURNING -> {
                if (now >= run.deadline()) {
                    sendHome(server, run);
                    end(server, run);
                    return;
                }
            }
        }
        if (runs.byId(run.id()) != null) syncBar(server, run, now);
    }

    /**
     * The Great Rush's last act (B3b spec §4.2, decision K): at the pause's end before its last boss the run moves into the
     * Zenith arena it reserved and placed at the start. Who is active and in the colosseum is noted first; then the next
     * boss up and the arena swapped ({@link TrialRun#nextArena}) and the run ARRIVING again ({@link TrialRun#arriving}), all
     * before a player moves, so their change of level goes into the run's own (TrialEvents.onChangedDimension); the
     * players' own things in the colosseum handed to them as owed items ({@link #owePlayersThings}); the Zenith arena's
     * chunks kept loaded; each of them to its arrival spot (guarded, as at the start). One whose move failed (a teleport
     * that threw, or that another mod refused: both logged) is still in the colosseum, which is let go now: out of the run
     * and back to the altar, told so by a line of its own; then the colosseum swept and its drops discarded. Its chunks are
     * let go however the move ends, an exception in it too. The beacon, the clock (pauses included), death and the
     * respawn at the altar carry on.
     * <p>
     * The players' pets go with them ({@link #petsIn}, {@link #follow}). No teleport into an arena takes a pet along
     * (the start's, a player's own), but a pet can be in one: a parrot on a player's shoulder travels with them and comes
     * down there, and the flow's sweeps while a run goes on spare the roster's tamed animals (the arrival's clearing, the
     * pauses, the win: TrialArena.sweep given the roster). So at the move each tamed animal in the colosseum whose owner
     * reached the Zenith follows them to their arrival spot, before the colosseum is swept; the pets of a player whose move
     * failed go with the sweep, as every pet in an arena does at a run's end.
     * <p>
     * Nobody reaching the Zenith is a technical failure, never the players' play: the flow drops the gone before the
     * pause's end, so every mover was active and in the colosseum, and every move threw or was refused. The run is then
     * called off with its refund ({@link #abortNow}), as the start does when nobody reaches its arena; its players are
     * back at the altar already, and the abort's line is the one they get. A Zenith level that is gone aborts the run
     * before the swap, so its end still holds both arenas.
     */
    static void moveOn(MinecraftServer server, ServerLevel from, TrialRun run, long now) {
        List<ServerPlayer> moving = new ArrayList<>();
        for (ServerPlayer p : online(server, run.active())) if (inArena(server, from, run, p.getUUID())) moving.add(p);
        // No Zenith to go to (its level gone): the run cannot go on. Checked before the swap, so the abort's end still holds
        // both arenas: both are swept and let go.
        RunArena next = run.next();
        ServerLevel to = next == null ? null : server.getLevel(next.level());
        if (to == null) {
            abortNow(server, run);
            return;
        }
        RunArena left = run.nextArena();
        try {
            run.arriving(now + run.timings().arrival());
            owePlayersThings(server, from, left, run.roster()); // before anyone moves: their owners are looked up in this level
            Map<UUID, List<Entity>> pets = petsIn(from, left, moving); // as their things: before anyone moves
            run.arena().force(to, true);
            List<UUID> threw = new ArrayList<>();
            for (int i = 0; i < moving.size(); i++) {
                ServerPlayer p = moving.get(i);
                try {
                    Travel.teleport(p, to, run.arena().arrival(i), run.arena().arrivalYaw(i), 0f);
                } catch (RuntimeException e) {
                    threw.add(p.getUUID());
                    LOGGER.error("Trial run {}: the move of {} into the Zenith failed; the others go on", run.id(), p.getGameProfile().getName(), e);
                }
            }
            for (int i = 0; i < moving.size(); i++) { // each pet after its owner, where its owner arrived
                ServerPlayer p = moving.get(i);
                if (!run.isActive(p.getUUID()) || !inArena(server, to, run, p.getUUID())) continue;
                for (Entity pet : pets.getOrDefault(p.getUUID(), List.of())) follow(run, p, pet, to, run.arena().arrival(i), run.arena().arrivalYaw(i));
            }
            boolean anyoneThere = false;
            for (ServerPlayer p : moving) anyoneThere |= run.isActive(p.getUUID()) && inArena(server, to, run, p.getUUID());
            for (ServerPlayer p : moving) {
                if (!run.isActive(p.getUUID()) || inArena(server, to, run, p.getUUID())) continue; // moved, or out already
                if (!threw.contains(p.getUUID())) {
                    LOGGER.warn("Trial run {}: the move of {} into the Zenith was refused (another mod's listener); back to the altar",
                            run.id(), p.getGameProfile().getName());
                }
                run.leave(p.getUUID()); // out first: their return is no second leaving
                if (p.isAlive() && !p.isSpectator()) {
                    // With nobody there the run is called off below, and its line says so: no second line.
                    if (anyoneThere) p.sendSystemMessage(runLine(run, "move_failed").withStyle(ChatFormatting.RED));
                    returnSafely(p, run.altar());
                }
            }
            left.sweep(from);
            left.discardDrops(from);
        } finally {
            left.force(from, false); // the colosseum is the run's no more: whatever threw above, its chunks never stay forced
        }
        if (run.active().isEmpty()) { // every move refused or thrown: not the players' play (as the start's own abort)
            LOGGER.warn("Trial run {}: nobody reached the Zenith, called off with its refund", run.id());
            abortNow(server, run);
        }
    }

    /**
     * The tamed animals in {@code arena}'s box (OwnableEntity, as the sweeps that spare a roster's pets read them) whose
     * owner is one of {@code players}, by owner: the pets that follow them at the move ({@link #moveOn}).
     */
    private static Map<UUID, List<Entity>> petsIn(ServerLevel level, RunArena arena, List<ServerPlayer> players) {
        Set<UUID> owners = new HashSet<>();
        for (ServerPlayer p : players) owners.add(p.getUUID());
        Map<UUID, List<Entity>> out = new HashMap<>();
        for (Entity e : level.getEntities((Entity) null, arena.box(), e -> e instanceof OwnableEntity o && owners.contains(o.getOwnerUUID()))) {
            if (e.isAlive()) out.computeIfAbsent(((OwnableEntity) e).getOwnerUUID(), id -> new ArrayList<>()).add(e); // a dying one stays
        }
        return out;
    }

    /**
     * A pet after its owner into the Zenith: to their arrival spot, facing as they do. A teleport that throws (another
     * mod's listener) is logged, and one refused leaves the pet where it was: either way it stays in the colosseum and goes
     * with its sweep, and the move goes on.
     */
    private static void follow(TrialRun run, ServerPlayer owner, Entity pet, ServerLevel to, Vec3 at, float yaw) {
        try {
            Travel.teleport(pet, to, at, yaw, 0f);
        } catch (RuntimeException e) {
            LOGGER.error("Trial run {}: {}'s pet {} did not follow them into the Zenith", run.id(), owner.getGameProfile().getName(), pet, e);
        }
    }

    /**
     * Hands the run's players their own things in an arena the run leaves behind as items owed to them
     * ({@link PendingItems}): the stacks one of them threw (ItemEntity.getOwner) and the tridents one of them threw that
     * may be picked up (Projectile.getOwner, pickup ALLOWED), each taken from the level. What is owed is handed over once
     * its player is out of every arena ({@link #deliverOwed}: the return to the altar, a respawn, a login). Asked before
     * anyone moves: both owners are looked up in the thing's own level. Mobs, the bosses' leftovers and every other drop
     * are left to the sweep.
     */
    private static void owePlayersThings(MinecraftServer server, ServerLevel level, RunArena arena, Collection<UUID> roster) {
        PendingItems owed = PendingItems.get(server);
        for (Entity e : level.getEntities((Entity) null, arena.box(), e -> e instanceof ItemEntity || e instanceof ThrownTrident)) {
            if (e.isRemoved()) continue;
            if (e instanceof ItemEntity item) {
                Entity owner = item.getOwner();
                if (owner == null || !roster.contains(owner.getUUID()) || item.getItem().isEmpty()) continue;
                owed.add(owner.getUUID(), List.of(item.getItem().copy()));
                item.discard();
            } else if (e instanceof ThrownTrident t && t.pickup == AbstractArrow.Pickup.ALLOWED) {
                Entity owner = t.getOwner();
                if (owner == null || !roster.contains(owner.getUUID())) continue;
                owed.add(owner.getUUID(), List.of(t.getPickupItemStackOrigin().copy()));
                t.discard();
            }
        }
    }

    /**
     * Drops the run's active players who are gone: offline, in another level, dead, a spectator, or out of the arena's box.
     * One out of the box but still in the run's level, alive and playing (flown over the barriers, fallen through the floor,
     * moved by a command) is told why (final fix: "You left the arena: you are out of the Trial." or the Zenith's line, by
     * the run's kind) and brought back to the run's altar: in an arena dimension the rest of the level is the void. A return
     * that throws is logged
     * ({@link #returnSafely}): it stops neither the tick nor the others.
     */
    private static void dropTheGone(MinecraftServer server, ServerLevel level, TrialRun run) {
        for (UUID id : List.copyOf(run.active())) {
            if (inArena(server, level, run, id)) continue;
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            run.leave(id);
            if (playing(p, level)) {
                p.sendSystemMessage(runLine(run, "left_arena").withStyle(ChatFormatting.RED));
                returnSafely(p, run.altar());
            }
        }
    }

    /**
     * Whether the player is in the run's arena now: online, in the run's level, alive, no spectator, in its box. The flow's
     * drops ({@link #dropTheGone}) and the winners held at the last boss's death (coordinator amendment 4) ask it.
     */
    static boolean inArena(MinecraftServer server, ServerLevel level, TrialRun run, UUID id) {
        ServerPlayer p = server.getPlayerList().getPlayer(id);
        return playing(p, level) && run.arena().inside(p.position());
    }

    /** Online, in this level, alive and no spectator. */
    private static boolean playing(@Nullable ServerPlayer p, ServerLevel level) {
        return p != null && p.level() == level && p.isAlive() && !p.isSpectator();
    }

    /**
     * The arrival's end, before the first boss: what a crashed run left at the slot goes. After a crash the
     * runs are aborted at the start, before the arena's entities have loaded, so that run's end swept nothing, and its
     * items, XP orbs and minions came back with its chunks. By now the run's chunks have been force-loaded for the whole
     * arrival and their entities are in: every entity but a player is swept, and the items and XP orbs are discarded, but
     * for what belongs to the run's own players: the stacks they threw (one handed to a friend while
     * arriving), their projectiles (a trident thrown, an ender pearl in flight in the arrival's last tick) and the animals
     * they own (a tamed pet); and, as at the pause, every trident a player may pick up, vehicle, armor stand and hanging
     * entity (TrialArena.sweep given the roster: a crashed run's one stays until this run's end).
     */
    static void clearLeftovers(ServerLevel level, TrialRun run) {
        run.arena().sweep(level, run.roster());
        run.arena().discardDrops(level, run.roster());
    }

    /** Whether the run's last boss died (its death recorded, FIGHT until its removal): its winners are held (decision F). */
    static boolean lastBossDied(TrialRun run) {
        return run.phase() == TrialRun.Phase.FIGHT && run.lastBoss() && run.deathTick() >= 0;
    }

    /** FIGHT: wait for the boss's removal after its death (at most {@link #DEATH_WAIT}); then the pause or, after the last, the win. */
    private static void fight(MinecraftServer server, ServerLevel level, TrialRun run, long now) {
        CelestialBoss boss = run.currentBoss(level);
        if (boss != null && !boss.isRemoved()) { // fighting, or its death scene playing
            if (run.deathTick() >= 0 && !boss.isDeadOrDying()) { // a death noted, then undone (a later listener): it fights on
                LOGGER.warn("Trial run {}: boss {} lives again after its death was noted, fought on", run.id(), run.bossType());
                run.fighting(boss.getUUID(), now); // its death forgotten; the clock keeps its start
            }
            if (run.deathTick() < 0 || now - run.deathTick() <= DEATH_WAIT) {
                run.seen(now);
                return;
            }
            LOGGER.warn("Trial run {}: boss {} still there {} ticks after its death, taken away", run.id(), run.bossType(), now - run.deathTick());
            boss.discard(); // its remove() restores its edits and discards its minions
        }
        if (run.deathTick() >= 0) {
            if (!run.lastBoss()) pause(level, run, now);
            else if (online(server, run.winners()).isEmpty()) fail(server, run); // no winner, no win (coordinator amendment 5)
            else win(server, level, run, now);
        } else if (now - run.lastSeen() > MISSING_TICKS) {
            if (run.spawnRefusals() == 0) LOGGER.warn("Trial run {}: boss {} gone without a death, spawning it again", run.id(), run.bossType());
            spawnBoss(level, run, now); // gone without a death: it comes again
        }
    }

    /**
     * The boss of the run's index at its arena's boss spawn (the colosseum's C; B3a: RunArena.bossSpawn), at the run's
     * tier, a rush boss of the run with home C (decision E; in a ZENITH run a RunLinked boss carries his own link instead,
     * B3a decision D4). Its join going through starts the run's clock with the first
     * boss (TrialRun.spawned). A refused join leaves FIGHT without its boss,
     * so it is tried again after {@link #MISSING_TICKS}; the first refusal is logged, and {@link #MAX_SPAWN_REFUSALS} in a
     * row abort the run with its refund (coordinator amendment 5).
     */
    static void spawnBoss(ServerLevel level, TrialRun run, long now) {
        ResourceLocation id = run.bossType();
        Entity e = BuiltInRegistries.ENTITY_TYPE.getOptional(id).map(t -> t.create(level)).orElse(null);
        if (!(e instanceof CelestialBoss boss)) { // a boss no longer registered (a removed mod's): counted as beaten
            LOGGER.warn("Trial run {}: boss {} is not registered, counted as beaten", run.id(), id);
            run.fighting(UUID.randomUUID(), now);
            run.spawned(now); // as if it came and died at once: the first one starts the clock
            run.died(now);
            if (run.lastBoss()) run.holdWinners(p -> inArena(level.getServer(), level, run, p)); // as a death of the last boss does (onBossDeath)
            return;
        }
        BlockPos c = run.centre();
        Vec3 at = run.arena().bossSpawn();
        boss.moveTo(at.x, at.y, at.z, run.arena().bossYaw(), 0f);
        boss.setAscensionTier(run.tier());
        boss.setHome(c);
        if (run.kind() == TrialRun.Kind.ZENITH && boss instanceof RunLinked linked) linked.setRunId(run.id()); // his own link, no rush flag (decision D4)
        else {
            if (run.kind() == TrialRun.Kind.ZENITH && ZENITH_UNLINKED_WARNED.add(id)) { // once per boss type: it would lose the ascent's loot and records
                LOGGER.warn("Trial run {}: the Zenith's boss {} does not implement RunLinked, falling back to a rush link", run.id(), id);
            }
            boss.setRushRun(run.id());
        }
        run.fighting(boss.getUUID(), now); // before it joins: the join check (TrialEvents) knows it
        if (level.addFreshEntity(boss)) {
            run.spawned(now); // the clock starts at the first boss's own spawn, not at a refused one
            return;
        }
        int refusals = run.spawnRefused();
        if (refusals == 1) LOGGER.warn("Trial run {}: boss {} was refused as it spawned (its join cancelled), trying again", run.id(), id);
        if (refusals >= MAX_SPAWN_REFUSALS) {
            LOGGER.error("Trial run {}: boss {} was refused {} times in a row, the run is called off with its refund", run.id(), id, refusals);
            abortNow(level.getServer(), run);
        }
    }

    /**
     * The pause (spec §3): until now + the pause; the arena swept (decision D10), sparing the players' things (the roster's
     * projectiles and pets, their tridents, vehicles, armor stands and hanging entities: TrialArena.sweep, final fix); every
     * active player at least at half health.
     */
    static void pause(ServerLevel level, TrialRun run, long now) {
        run.pausing(now + run.timings().pause());
        run.arena().sweep(level, run.roster());
        for (ServerPlayer p : online(level.getServer(), run.active())) {
            if (p.getHealth() < p.getMaxHealth() * HEAL_SHARE) p.setHealth(p.getMaxHealth() * HEAL_SHARE);
        }
    }

    /**
     * The last boss died and is gone, with a winner online: the time (decision D8), RETURNING, the arena swept (sparing the
     * players' things, as the pause's sweep), the winners paid (decision F, {@link TrialRewards}: once, as only FIGHT
     * wins), the best times (D16), the lines. The winners are the players held at the last boss's death and online now:
     * one who died during its death scene too (all of it owed, TrialRewards.give); one who logged out meanwhile gets
     * nothing. A winner already out of the arena (who gave up by the beacon, or died and respawned at the altar, during
     * the death scene) gets what did not fit at once. A ZENITH run (B3a decision D1) pays no Trial rewards
     * and keeps no best times, and sends no rush line: it only goes to RETURNING with the arena swept and the winners'
     * leftovers delivered, as his loot was handed out at his death.
     */
    static void win(MinecraftServer server, ServerLevel level, TrialRun run, long now) {
        long ticks = Math.max(0, (run.deathTick() >= 0 ? run.deathTick() : now) - run.startTick());
        run.won(ticks, now + run.timings().returning());
        run.arena().sweep(level, run.roster()); // the players' things stay for the return's time (final fix)
        List<ServerPlayer> winners = online(server, run.winners());
        if (run.kind() == TrialRun.Kind.ZENITH) { // no Trial rewards, no best times (decision D1): his loot came with his death (decision H)
            for (ServerPlayer p : winners) deliverSafely(p, run);
            return;
        }
        for (ServerPlayer p : winners) paySafely(p, run); // the rush pays at its end (decision F)
        int place = TrialRecords.get(server).add(run.rush(), run.tier(), ticks, winners.stream().map(p -> p.getGameProfile().getName()).toList());
        Component line = Component.translatable("trial.celestialascent.won", run.rush().title(), run.tier().title(), TrialRecords.time(ticks))
                .withStyle(ChatFormatting.GOLD);
        Component record = place > 0
                ? Component.translatable("trial.celestialascent.record", place, TrialRecords.KEEP).withStyle(ChatFormatting.YELLOW) : null;
        for (ServerPlayer p : winners) {
            p.sendSystemMessage(line);
            if (record != null) p.sendSystemMessage(record);
            deliverSafely(p, run); // after the win's lines: what did not fit, at once to a winner out of the arena
        }
    }

    /**
     * One winner's pay ({@link TrialRewards#pay}) from the server's tick: an exception (another mod's listener) is logged, so
     * it neither crashes the tick, after which the run, already won, would be aborted at the next start without paying the
     * others, nor stops the others' pay.
     */
    private static void paySafely(ServerPlayer p, TrialRun run) {
        try {
            TrialRewards.pay(p, run.rush(), run.tier());
        } catch (RuntimeException e) {
            LOGGER.error("Trial run {}: paying {} its win failed", run.id(), p.getGameProfile().getName(), e);
        }
    }

    /**
     * After a winner's pay, what is owed to them handed over ({@link #deliverOwed}): at once to a winner
     * already out of the arena, who would otherwise wait for their next login, respawn or return; kept owed for one still
     * in it, until the return. An exception (another mod's listener on the drop at their feet) is logged, as in
     * {@link #paySafely}.
     */
    private static void deliverSafely(ServerPlayer p, TrialRun run) {
        try {
            deliverOwed(p);
        } catch (RuntimeException e) {
            LOGGER.error("Trial run {}: handing {} what the win owes them failed", run.id(), p.getGameProfile().getName(), e);
        }
    }

    /** Nobody is left while bosses remain (decision D13): the roster told, the run ended; the costs are spent. */
    public static void fail(MinecraftServer server, TrialRun run) {
        Component line = runLine(run, "failed").withStyle(ChatFormatting.RED);
        for (ServerPlayer p : online(server, run.roster())) p.sendSystemMessage(line);
        end(server, run);
    }

    /**
     * Ends a run: its boss discarded (its edits restored), the arena swept and its items and XP orbs discarded (its players
     * have gone home, or leave with a stop: nothing is saved with its released chunks for the next run at the slot,
     * coordinator amendment 4), its chunks let go (every arena it holds), its bar gone, its slot freed.
     */
    public static void end(MinecraftServer server, TrialRun run) {
        ServerLevel level = server.getLevel(run.level());
        if (level != null) {
            CelestialBoss boss = run.currentBoss(level);
            if (boss != null && !boss.isRemoved()) boss.discard();
        }
        for (RunArena a : run.arenas()) { // a Great Rush's waiting Zenith too
            ServerLevel l = server.getLevel(a.level());
            if (l == null) continue;
            a.sweep(l);
            a.discardDrops(l);
            a.force(l, false);
        }
        run.bar().removeAllPlayers();
        TrialRuns.get(server).remove(run);
    }

    /** After a win's return time: every active player goes back to the altar (out of the run first, so nothing sees them twice). */
    private static void sendHome(MinecraftServer server, TrialRun run) {
        for (UUID id : List.copyOf(run.active())) {
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            run.leave(id);
            if (p != null) returnSafely(p, run.altar());
        }
    }

    /**
     * Puts a player beside the run's altar while it stands (a Trial Altar or the Ascension Altar: {@link #runAltar};
     * TrialAltarBlock.standBeside), else at their respawn point; at
     * the respawn point too if the altar's spot was not reached (another mod refused the change of level). True if the
     * player is beside the altar now (so the line a login sends names the right place). What is owed to the player is
     * handed over there ({@link #deliverOwed}: a win's rewards that did not fit in the arena).
     */
    public static boolean returnToAltar(ServerPlayer p, GlobalPos altar) {
        ServerLevel level = p.server.getLevel(altar.dimension());
        if (level != null && runAltar(level.getBlockState(altar.pos()))) {
            Vec3 spot = TrialAltarBlock.standBeside(level, altar.pos());
            Travel.teleport(p, level, spot, p.getYRot(), p.getXRot());
            if (p.level() == level && p.position().distanceToSqr(spot) < 1) {
                deliverOwed(p);
                return true;
            }
        }
        toRespawnPoint(p);
        return false;
    }

    /**
     * {@link #returnToAltar} from the server's tick (the flow's drops, the win's send-home, an abort, the rescue of an
     * undone death): an exception (another mod's listener on the teleport) is logged, so it neither crashes the tick nor
     * stops the others' returns. The player has left the run before.
     */
    static void returnSafely(ServerPlayer p, GlobalPos altar) {
        try {
            returnToAltar(p, altar);
        } catch (RuntimeException e) {
            LOGGER.error("The Trial could not return {} to its altar at {}", p.getGameProfile().getName(), altar, e);
        }
    }

    /**
     * Puts a player at their respawn point (bed or anchor without using a charge, else the world's spawn); what is owed to
     * the player is handed over there ({@link #deliverOwed}).
     */
    public static void toRespawnPoint(ServerPlayer p) {
        DimensionTransition t = p.findRespawnPositionAndUseSpawnBlock(true, DimensionTransition.DO_NOTHING);
        Travel.teleport(p, t.newLevel(), t.pos(), t.yRot(), t.xRot());
        deliverOwed(p);
    }

    /**
     * Hands the player what is owed (PendingItems.deliver: into the inventory, the rest at their feet; nothing for a dead
     * player, whose respawn does it) once they are out of every arena: a player whose return failed, still in an arena
     * dimension (the Trial's or the Zenith's: Travel.arenaDimension) or a running arena, keeps it owed for their next
     * return, respawn or login, as its rest would be dropped
     * where the run's end sweeps (the once-only trophy and star with it). Every delivery of owed items goes through here:
     * the returns, the respawn point, the login (TrialEvents.welcome), a win's payout, an abort's refund, and an upgraded
     * piece's splitters for a player away from the station (core.station.StationEdits.returnSplitters).
     */
    public static void deliverOwed(ServerPlayer p) {
        if (Travel.arenaDimension(p.level().dimension()) || TrialRuns.get(p.server).arenaAt(p.level(), p.blockPosition())) return;
        PendingItems.get(p.server).deliver(p);
    }

    /**
     * A run's boss died (by either link, TrialRuns.runLink; TrialEvents, LivingDeathEvent at LOWEST, uncancelled): its run
     * notes the time, and after the last boss its winners.
     */
    public static void onBossDeath(CelestialBoss boss) {
        if (!(boss.level() instanceof ServerLevel level)) return;
        TrialRuns runs = TrialRuns.get(level.getServer());
        TrialRun run = runs.runOf(boss);
        if (run == null || run.phase() != TrialRun.Phase.FIGHT || !boss.getUUID().equals(run.bossId())) return;
        run.died(level.getGameTime());
        if (run.lastBoss()) { // decision F: those in the arena as it dies win, whatever its death scene brings (checked now: amendment 4)
            run.holdWinners(id -> inArena(level.getServer(), level, run, id));
        }
        runs.setDirty();
    }

    /**
     * The player leaves the run they are active in, if any (decisions D11, D12, D14): out of its active set first, then out
     * of its bar; {@code home}: then back at its altar. A player who leaves after the last boss's death stays among the
     * winners held then (decision F).
     */
    public static void leave(ServerPlayer p, boolean home) {
        TrialRuns runs = TrialRuns.get(p.server);
        TrialRun run = runs.runOf(p.getUUID());
        if (run == null) return;
        run.leave(p.getUUID());
        run.bar().removePlayer(p);
        runs.setDirty();
        if (home) returnToAltar(p, run.altar());
    }

    /** A server stop, or runs found at a start (a crash): every run aborted (decision D15), its players' returns pending. */
    public static void abortAll(MinecraftServer server) {
        for (TrialRun run : TrialRuns.get(server).runs()) abortAtStop(server, run);
    }

    /**
     * Aborts a run at a server stop, or one found at a start after a crash (decision D15): its refund owed for the starter's
     * next login, and every rostered player still in the arena (there and alive, or offline and still active) given a
     * pending return to the altar for their next login: the stop logs them out right after. See {@link #abort}.
     */
    public static void abortAtStop(MinecraftServer server, TrialRun run) {
        abort(server, run, true);
    }

    /**
     * Aborts a run that cannot go on while the server runs (its level is gone, its boss refused): the online players in
     * the arena go back to the altar now (out of the run first), the online roster is told, an offline active player gets
     * the pending return, and the starter, online, gets the refund now ({@link #deliverOwed}: out of every arena; dead: at
     * the respawn), else at the next login. A dead player is left to the respawn, which puts a run's dead beside its altar
     * (decision D11). See {@link #abort}.
     */
    public static void abortNow(MinecraftServer server, TrialRun run) {
        abort(server, run, false);
    }

    /**
     * Aborts a run (decision D15): the starter's paid stacks owed back ({@link PendingItems}) unless the run was already won
     * (coordinator answer 6: they bought the win), then the run ended ({@link #end}: its boss discarded, its edits
     * restored). Only a run its store still holds is aborted, so none is refunded twice (a second stop or start, an
     * instance from before a reload). {@code stopping}: {@link #abortAtStop}, else {@link #abortNow}.
     */
    private static void abort(MinecraftServer server, TrialRun run, boolean stopping) {
        TrialRuns runs = TrialRuns.get(server);
        if (runs.at(run.altar()) != run) return; // ended already: nothing is owed twice
        PendingItems owed = PendingItems.get(server);
        if (run.phase() != TrialRun.Phase.RETURNING) owed.add(run.starter(), run.paid());
        ServerLevel level = server.getLevel(run.level());
        List<ServerPlayer> home = new ArrayList<>();
        for (UUID id : run.roster()) {
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            if (p == null) {
                if (run.isActive(id)) runs.setPendingReturn(id, run.altar()); // offline and still in: back at their next login
            } else if (level != null && p.level() == level && p.isAlive() && run.arena().inside(p.position())) {
                if (stopping) runs.setPendingReturn(id, run.altar());
                else home.add(p);
            }
        }
        if (!stopping) {
            Component line = runLine(run, "aborted").withStyle(ChatFormatting.RED);
            for (ServerPlayer p : online(server, run.roster())) p.sendSystemMessage(line);
        }
        for (ServerPlayer p : home) run.leave(p.getUUID()); // out of the run before the teleport: no second leaving
        end(server, run);
        for (ServerPlayer p : home) returnSafely(p, run.altar());
        ServerPlayer starter = stopping ? null : server.getPlayerList().getPlayer(run.starter());
        if (starter != null) deliverOwed(starter);
    }

    /**
     * The Return Beacon (decision D14): a first use asks again; a real second use within the timings' window takes the
     * player out and back to the altar (TrialRun.confirmGiveUp: the repeats of a held use key are none);
     * after a win one use does. The run fails only when nobody is left (the flow's next step). A player in an arena
     * dimension (the Trial's or the Zenith's) in no run goes to their respawn point.
     */
    public static void beacon(ServerPlayer p) {
        TrialRun run = TrialRuns.get(p.server).runOf(p.getUUID());
        if (run == null) {
            if (Travel.arenaDimension(p.level().dimension())) toRespawnPoint(p);
            return;
        }
        TrialRun.GiveUp use = run.phase() == TrialRun.Phase.RETURNING ? TrialRun.GiveUp.CONFIRM
                : run.confirmGiveUp(p.getUUID(), p.serverLevel().getGameTime());
        switch (use) {
            case CONFIRM -> {
                leave(p, true);
                p.displayClientMessage(runLine(run, "beacon.left").withStyle(ChatFormatting.GOLD), true);
            }
            case ASK -> p.displayClientMessage(runLine(run, "beacon.confirm").withStyle(ChatFormatting.GOLD), true);
            case REPEAT -> {} // the held key's repeat: no second use, and no message again
        }
    }

    /**
     * The run's bar for its active players: the first boss (in a rush's Zenith arena, its last act: "The Zenith: <boss>"),
     * the next one, the return, counting down; hidden in a fight; a ZENITH run's only while arriving, its return counted
     * down on the action bar once a second.
     */
    static void syncBar(MinecraftServer server, TrialRun run, long now) {
        ServerBossEvent bar = run.bar();
        for (ServerPlayer p : List.copyOf(bar.getPlayers())) if (!run.isActive(p.getUUID())) bar.removePlayer(p);
        for (ServerPlayer p : online(server, run.active())) if (!bar.getPlayers().contains(p)) bar.addPlayer(p);
        long left = Math.max(0, run.deadline() - now);
        int seconds = (int) ((left + 19) / 20);
        if (run.kind() == TrialRun.Kind.ZENITH) { // B3a decision D4: its bar only while arriving; the return on the action bar
            if (run.phase() == TrialRun.Phase.ARRIVING) {
                show(bar, Component.translatable("zenith.celestialascent.bar.arrival",
                        Component.translatable("boss." + TrialRun.ZENITH_BOSS.getNamespace() + "." + TrialRun.ZENITH_BOSS.getPath() + ".the"), seconds),
                        left, run.timings().arrival());
            } else {
                bar.setVisible(false);
            }
            if (run.phase() == TrialRun.Phase.RETURNING && left > 0 && left % 20 == 0) {
                Component line = Component.translatable("zenith.celestialascent.return", seconds).withStyle(ChatFormatting.GOLD);
                for (ServerPlayer p : online(server, run.active())) p.displayClientMessage(line, true);
            }
            return;
        }
        switch (run.phase()) {
            case ARRIVING -> show(bar, Component.translatable(run.arena().kind() == ArenaKind.ZENITH ? "trial.celestialascent.bar.zenith"
                    : "trial.celestialascent.bar.first", bossName(run.bossType()), seconds), left, run.timings().arrival());
            case PAUSE -> {
                ResourceLocation next = run.nextBossType();
                show(bar, Component.translatable("trial.celestialascent.bar.next", bossName(next != null ? next : run.bossType()), seconds), left,
                        run.timings().pause());
            }
            case RETURNING -> show(bar, Component.translatable("trial.celestialascent.bar.return", seconds), left, run.timings().returning());
            case FIGHT -> bar.setVisible(false);
        }
    }

    private static void show(ServerBossEvent bar, Component name, long left, int total) {
        bar.setName(name);
        bar.setProgress(Mth.clamp(left / (float) Math.max(1, total), 0f, 1f));
        bar.setVisible(true);
    }

    /** The boss types of ZENITH runs already warned about for not implementing {@link RunLinked} ({@link #spawnBoss}). */
    private static final java.util.Set<ResourceLocation> ZENITH_UNLINKED_WARNED = java.util.concurrent.ConcurrentHashMap.newKeySet();

    static Component bossName(ResourceLocation boss) {
        return Component.translatable("entity." + boss.getNamespace() + "." + boss.getPath());
    }

    /** The online players among these ids. */
    static List<ServerPlayer> online(MinecraftServer server, Collection<UUID> ids) {
        List<ServerPlayer> out = new ArrayList<>();
        for (UUID id : ids) {
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            if (p != null) out.add(p);
        }
        return out;
    }
}

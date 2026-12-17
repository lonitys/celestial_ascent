package com.celestialascent.trial;

import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.core.Travel;
import com.mojang.logging.LogUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Starting a run of the Trial (B2b spec §3, decisions D4 to D7): the checks, the roster, the arena, the payment, the
 * teleport. The altar's menu calls {@link #tryStart} with the trial dimension, the default grid and timings; GameTests
 * with the test overworld, a far grid and the fast timings.
 */
public final class TrialStart {
    private TrialStart() {}

    /** Players this close to the altar, in its level, go with the starter (spec §3). */
    public static final double ROSTER_RADIUS = 8;
    private static final Logger LOGGER = LogUtils.getLogger();

    /** A rush's refusal ({@link RushTerms}): B2b's callers. */
    public static @Nullable Component refusal(ServerPlayer starter, GlobalPos altar, @Nullable ServerLevel arena, Rush rush, AscensionTier tier) {
        return refusal(starter, altar, arena, new RushTerms(rush), tier);
    }

    /**
     * Why {@code starter} cannot start this run now, or null (decisions D4, D6, D17; the kind's own checks:
     * {@link RunTerms#refusal}). A dead or dying starter, or a spectator (who could reach the altar's menu), is refused
     * ({@code refuse.dead_or_spectating}). A starter in another level than the altar's is refused ({@code refuse.away}):
     * the roster is taken round the altar, in its level.
     */
    public static @Nullable Component refusal(ServerPlayer starter, GlobalPos altar, @Nullable ServerLevel arena, RunTerms terms, AscensionTier tier) {
        TrialRuns runs = TrialRuns.get(starter.server);
        String why = terms.textPrefix() + "refuse.";
        if (terms.off()) return Component.translatable(why + "off");
        if (!starter.isAlive() || starter.isSpectator()) return Component.translatable(why + "dead_or_spectating");
        if (arena == null) return Component.translatable(why + "dimension");
        if (!altar.dimension().equals(starter.level().dimension())) return Component.translatable(why + "away");
        if (runs.at(altar) != null) return Component.translatable(why + "running");
        if (runs.runOf(starter.getUUID()) != null) return Component.translatable(why + "in_run");
        Component own = terms.refusal(starter, tier);
        if (own != null) return own;
        if (runs.freeSlot(terms.arenaKind()) < 0) return Component.translatable(why + "full");
        return null;
    }

    /** {@link #whoGoes(ServerPlayer, GlobalPos, RunTerms, List)} without terms: everyone near goes (B2b). */
    public static List<ServerPlayer> whoGoes(ServerPlayer starter, GlobalPos altar) {
        return whoGoes(starter, altar, null, null);
    }

    /**
     * The roster (decision D5): the starter, then every other player within 8 of the altar in the altar's level (read from
     * its position, not the starter's), alive, no spectator, in no run, whom the terms let go ({@link RunTerms#mayGo}); one
     * they do not is added to {@code leftOut} when given.
     */
    public static List<ServerPlayer> whoGoes(ServerPlayer starter, GlobalPos altar, @Nullable RunTerms terms, @Nullable List<ServerPlayer> leftOut) {
        TrialRuns runs = TrialRuns.get(starter.server);
        List<ServerPlayer> out = new ArrayList<>();
        out.add(starter);
        ServerLevel level = starter.server.getLevel(altar.dimension());
        if (level == null) return out;
        Vec3 c = Vec3.atCenterOf(altar.pos());
        for (ServerPlayer p : level.getEntitiesOfClass(ServerPlayer.class, new AABB(altar.pos()).inflate(ROSTER_RADIUS))) {
            if (p == starter || !p.isAlive() || p.isSpectator() || p.distanceToSqr(c) > ROSTER_RADIUS * ROSTER_RADIUS) continue;
            if (runs.runOf(p.getUUID()) != null) continue;
            if (terms != null && !terms.mayGo(p)) {
                if (leftOut != null) leftOut.add(p);
                continue;
            }
            out.add(p);
        }
        return out;
    }

    /** A rush's start ({@link RushTerms}): B2b's callers (the altar's menu, the showcase, the tests). */
    public static @Nullable TrialRun tryStart(ServerPlayer starter, GlobalPos altar, @Nullable ServerLevel arena, Rush rush, AscensionTier tier,
                                              TrialArena.Grid grid, TrialTimings timings) {
        return tryStart(starter, altar, arena, new RushTerms(rush), tier, grid, timings);
    }

    /** A rush's start with its last act's Zenith given (the tests: their own level and grid). */
    public static @Nullable TrialRun tryStart(ServerPlayer starter, GlobalPos altar, @Nullable ServerLevel arena, Rush rush, AscensionTier tier,
                                              TrialArena.Grid grid, TrialTimings timings, @Nullable ServerLevel zenith, TrialArena.Grid zenithGrid) {
        return tryStart(starter, altar, arena, new RushTerms(rush), tier, grid, timings, zenith, zenithGrid);
    }

    /**
     * {@link #tryStart(ServerPlayer, GlobalPos, ServerLevel, RunTerms, AscensionTier, TrialArena.Grid, TrialTimings, ServerLevel, TrialArena.Grid)}
     * with the server's Zenith for a last act.
     */
    public static @Nullable TrialRun tryStart(ServerPlayer starter, GlobalPos altar, @Nullable ServerLevel arena, RunTerms terms, AscensionTier tier,
                                              TrialArena.Grid grid, TrialTimings timings) {
        return tryStart(starter, altar, arena, terms, tier, grid, timings, starter.server.getLevel(Travel.ZENITH), TrialArena.Grid.DEFAULT);
    }

    /**
     * Starts a run, or shows the refusal on the starter's action bar and returns null with nothing taken. The arena of the
     * terms' kind goes at the lowest free slot of that kind on {@code grid} in {@code arena}; the starter pays (what was
     * taken is kept for a refund, decision D15); the run is added before anyone moves, and should its altar be taken after
     * all (the store refuses a second run at one altar) what was paid goes straight back and the start is refused; the
     * arena's chunks stay loaded for the run's life; the roster lands on the arrival spots, each player facing C
     * ({@link RunArena#arrivalYaw}); the run arrives until now + the arrival time (decision D7). Players near the altar whom
     * the terms do not let go are told why (RunTerms.tellLeftOut) as the run starts.
     * <p>
     * Each player's teleport is guarded: one that throws (a broken listener of another mod) is logged and stops neither the
     * others nor the run; the flow's next step drops that player, who never reached the arena's box (TrialFlow.dropTheGone).
     * Should no player of the roster be in the arena after the teleports (every one failed, or was cancelled), the run is
     * aborted at once (TrialFlow.abortNow: the refund handed to the starter, the roster told) and the start returns null
     * (final fix: the next step would have failed it, its costs spent).
     * <p>
     * A rush that holds the First Ascendant (the Great Rush, B3b decision K) also reserves the lowest free Zenith slot on
     * {@code zenithGrid} in {@code zenith} and places that arena now, for its last act: no Zenith, no free slot or a
     * template that will not place refuses it, before anything is paid, with the Zenith's own lines. It is forced only
     * from the move on (TrialFlow.moveOn); until then it waits, placed.
     */
    public static @Nullable TrialRun tryStart(ServerPlayer starter, GlobalPos altar, @Nullable ServerLevel arena, RunTerms terms, AscensionTier tier,
                                              TrialArena.Grid grid, TrialTimings timings, @Nullable ServerLevel zenith, TrialArena.Grid zenithGrid) {
        // Terms whose kind and rush disagree would take the price and then fail in TrialRun's constructor: refused first (B3a Task 7).
        if ((terms.kind() == TrialRun.Kind.RUSH) != (terms.rush() != null)) throw new IllegalStateException("terms disagree: " + terms.kind());
        TrialRuns runs = TrialRuns.get(starter.server);
        Component no = refusal(starter, altar, arena, terms, tier);
        boolean lastAct = terms.rush() != null && terms.rush().bosses().contains(TrialRun.ZENITH_BOSS);
        if (no == null && lastAct && zenith == null) no = Component.translatable("zenith.celestialascent.refuse.dimension"); // the Zenith's own line
        if (no == null && lastAct && runs.freeSlot(ArenaKind.ZENITH) < 0) no = Component.translatable("zenith.celestialascent.refuse.full"); // every throne in use
        int slot = no == null ? runs.freeSlot(terms.arenaKind()) : -1;
        if (no == null && !terms.arenaKind().place(arena, grid.centre(slot))) no = Component.translatable(terms.textPrefix() + "refuse.arena");
        int zslot = no == null && lastAct ? runs.freeSlot(ArenaKind.ZENITH) : -1;
        if (no == null && lastAct && !ArenaKind.ZENITH.place(zenith, zenithGrid.centre(zslot))) {
            no = Component.translatable("zenith.celestialascent.refuse.arena"); // the throne would not build
        }
        if (no != null) {
            refuse(starter, no);
            return null;
        }
        RunArena where = new RunArena(terms.arenaKind(), arena.dimension(), slot, grid.centre(slot));
        List<ServerPlayer> leftOut = new ArrayList<>();
        List<ServerPlayer> going = whoGoes(starter, altar, terms, leftOut);
        List<ItemStack> paid = terms.pay(starter, tier);
        List<UUID> roster = going.stream().map(Entity::getUUID).toList();
        RunArena next = lastAct ? new RunArena(ArenaKind.ZENITH, zenith.dimension(), zslot, zenithGrid.centre(zslot)) : null;
        TrialRun run = new TrialRun(UUID.randomUUID(), altar, where, terms.kind(), terms.rush(), tier, timings, starter.getUUID(), paid, roster,
                arena.getGameTime() + timings.arrival(), next);
        // Before the teleport: a change of level into the run's own is no leaving (TrialEvents). The refusal's check of this
        // altar ran in this very tick, so the store never says no here (no test can reach this branch: nothing runs between
        // that check and this add); if it does, the run already there stays and what was just paid goes back.
        if (!runs.add(run)) {
            giveBack(starter, paid);
            refuse(starter, Component.translatable(terms.textPrefix() + "refuse.running"));
            return null;
        }
        where.force(arena, true);
        for (ServerPlayer p : leftOut) terms.tellLeftOut(p);
        for (int i = 0; i < going.size(); i++) {
            ServerPlayer p = going.get(i);
            try {
                Travel.teleport(p, arena, where.arrival(i), where.arrivalYaw(i), 0f);
            } catch (RuntimeException e) {
                LOGGER.error("Trial run {}: the teleport of {} into the arena failed; the others go on", run.id(), p.getGameProfile().getName(), e);
            }
        }
        if (going.stream().noneMatch(p -> TrialFlow.inArena(starter.server, arena, run, p.getUUID()))) {
            LOGGER.warn("Trial run {}: nobody of its roster reached the arena, called off with its refund", run.id());
            TrialFlow.abortNow(starter.server, run);
            return null;
        }
        return run;
    }

    /** The refusal on the player's action bar, in red. */
    private static void refuse(ServerPlayer p, Component why) {
        p.displayClientMessage(why.copy().withStyle(ChatFormatting.RED), true);
    }

    /** What was taken, back into the player's inventory (copies); what does not fit is dropped at their feet. */
    private static void giveBack(ServerPlayer p, List<ItemStack> stacks) {
        for (ItemStack s : stacks) {
            ItemStack back = s.copy();
            p.getInventory().add(back);
            if (!back.isEmpty()) p.drop(back, false);
        }
    }
}

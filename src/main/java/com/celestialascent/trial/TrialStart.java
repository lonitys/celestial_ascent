package com.celestialascent.trial;

import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.core.Travel;
import com.mojang.logging.LogUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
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

    /**
     * Why {@code starter} cannot start this run now, or null (decisions D4, D6, D17). A dead or dying starter, or a
     * spectator (who could reach the altar's menu), is refused ({@code refuse.dead_or_spectating}). A starter in another
     * level than the altar's is refused ({@code refuse.away}): the roster is taken round the altar, in its level.
     */
    public static @Nullable Component refusal(ServerPlayer starter, GlobalPos altar, @Nullable ServerLevel arena, Rush rush, AscensionTier tier) {
        TrialRuns runs = TrialRuns.get(starter.server);
        if (!TrialConfig.enabled()) return Component.translatable("trial.celestialascent.refuse.off");
        if (!starter.isAlive() || starter.isSpectator()) return Component.translatable("trial.celestialascent.refuse.dead_or_spectating");
        if (arena == null) return Component.translatable("trial.celestialascent.refuse.dimension");
        if (!altar.dimension().equals(starter.level().dimension())) return Component.translatable("trial.celestialascent.refuse.away");
        if (runs.at(altar) != null) return Component.translatable("trial.celestialascent.refuse.running");
        if (runs.runOf(starter.getUUID()) != null) return Component.translatable("trial.celestialascent.refuse.in_run");
        if (!rush.unlocked(starter)) return Component.translatable("trial.celestialascent.refuse.locked", rush.title(), rush.condition());
        if (tier.number > rush.cap(starter).number) return Component.translatable("trial.celestialascent.refuse.tier", tier.title());
        if (!rush.canPay(starter, tier)) return Component.translatable("trial.celestialascent.refuse.missing", rush.missing(starter, tier));
        if (runs.freeSlot() < 0) return Component.translatable("trial.celestialascent.refuse.full");
        return null;
    }

    /**
     * The roster (decision D5): the starter, then every other player within 8 of the altar in the altar's level (read from
     * its position, not the starter's), alive, no spectator, in no run.
     */
    public static List<ServerPlayer> whoGoes(ServerPlayer starter, GlobalPos altar) {
        TrialRuns runs = TrialRuns.get(starter.server);
        List<ServerPlayer> out = new ArrayList<>();
        out.add(starter);
        ServerLevel level = starter.server.getLevel(altar.dimension());
        if (level == null) return out;
        Vec3 c = Vec3.atCenterOf(altar.pos());
        for (ServerPlayer p : level.getEntitiesOfClass(ServerPlayer.class, new AABB(altar.pos()).inflate(ROSTER_RADIUS))) {
            if (p == starter || !p.isAlive() || p.isSpectator() || p.distanceToSqr(c) > ROSTER_RADIUS * ROSTER_RADIUS) continue;
            if (runs.runOf(p.getUUID()) != null) continue;
            out.add(p);
        }
        return out;
    }

    /**
     * Starts a run, or shows the refusal on the starter's action bar and returns null with nothing taken. The arena goes
     * at the lowest free slot of {@code grid} in {@code arena}; the starter pays (what was taken is kept for a refund,
     * decision D15); the run is added before anyone moves, and should its altar be taken after all (the store refuses a
     * second run at one altar) what was paid goes straight back and the start is refused; the arena's chunks stay loaded
     * for the run's life; the roster lands on the arrival spots, each player facing C ({@link TrialArena#arrivalYaw}); the
     * run arrives until now + the arrival time (decision D7).
     * <p>
     * Each player's teleport is guarded: one that throws (a broken listener of another mod) is logged and stops neither the
     * others nor the run; the flow's next step drops that player, who never reached the arena's box (TrialFlow.dropTheGone).
     * Should no player of the roster be in the arena after the teleports (every one failed, or was cancelled), the run is
     * aborted at once (TrialFlow.abortNow: the refund handed to the starter, the roster told) and the start returns null
     * (final fix: the next step would have failed it, its costs spent).
     */
    public static @Nullable TrialRun tryStart(ServerPlayer starter, GlobalPos altar, @Nullable ServerLevel arena, Rush rush, AscensionTier tier,
                                              TrialArena.Grid grid, TrialTimings timings) {
        TrialRuns runs = TrialRuns.get(starter.server);
        Component no = refusal(starter, altar, arena, rush, tier);
        int slot = no == null ? runs.freeSlot() : -1;
        if (no == null && !TrialArena.place(arena, grid.centre(slot))) no = Component.translatable("trial.celestialascent.refuse.arena");
        if (no != null) {
            refuse(starter, no);
            return null;
        }
        BlockPos centre = grid.centre(slot);
        List<ServerPlayer> going = whoGoes(starter, altar);
        List<ItemStack> paid = rush.pay(starter, tier);
        List<UUID> roster = going.stream().map(Entity::getUUID).toList();
        TrialRun run = new TrialRun(UUID.randomUUID(), altar, arena.dimension(), slot, centre, rush, tier, timings, starter.getUUID(), paid, roster,
                arena.getGameTime() + timings.arrival());
        // Before the teleport: a change of level into the run's own is no leaving (TrialEvents). The refusal's check of this
        // altar ran in this very tick, so the store never says no here (no test can reach this branch: nothing runs between
        // that check and this add); if it does, the run already there stays and what was just paid goes back.
        if (!runs.add(run)) {
            giveBack(starter, paid);
            refuse(starter, Component.translatable("trial.celestialascent.refuse.running"));
            return null;
        }
        TrialArena.force(arena, centre, true);
        for (int i = 0; i < going.size(); i++) {
            ServerPlayer p = going.get(i);
            try {
                Travel.teleport(p, arena, TrialArena.arrival(centre, i), TrialArena.arrivalYaw(i), 0f);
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

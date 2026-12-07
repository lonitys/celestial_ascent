package com.celestialascent.trial;

import com.celestialascent.boss.ascension.AscensionTier;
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

    /** Why {@code starter} cannot start this run now, or null (decisions D4, D6, D17). */
    public static @Nullable Component refusal(ServerPlayer starter, GlobalPos altar, @Nullable ServerLevel arena, Rush rush, AscensionTier tier) {
        TrialRuns runs = TrialRuns.get(starter.server);
        if (!TrialConfig.enabled()) return Component.translatable("trial.celestialascent.refuse.off");
        if (arena == null) return Component.translatable("trial.celestialascent.refuse.dimension");
        if (runs.at(altar) != null) return Component.translatable("trial.celestialascent.refuse.running");
        if (runs.runOf(starter.getUUID()) != null) return Component.translatable("trial.celestialascent.refuse.in_run");
        if (!rush.unlocked(starter)) return Component.translatable("trial.celestialascent.refuse.locked", rush.title(), rush.condition());
        if (tier.number > rush.cap(starter).number) return Component.translatable("trial.celestialascent.refuse.tier", tier.title());
        if (!rush.canPay(starter, tier)) return Component.translatable("trial.celestialascent.refuse.missing", rush.missing(starter, tier));
        if (runs.freeSlot() < 0) return Component.translatable("trial.celestialascent.refuse.full");
        return null;
    }

    /** The roster (decision D5): the starter, then every other player within 8 of the altar in its level, alive, no spectator, in no run. */
    public static List<ServerPlayer> whoGoes(ServerPlayer starter, BlockPos altar) {
        TrialRuns runs = TrialRuns.get(starter.server);
        Vec3 c = Vec3.atCenterOf(altar);
        List<ServerPlayer> out = new ArrayList<>();
        out.add(starter);
        for (ServerPlayer p : starter.serverLevel().getEntitiesOfClass(ServerPlayer.class, new AABB(altar).inflate(ROSTER_RADIUS))) {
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
        List<ServerPlayer> going = whoGoes(starter, altar.pos());
        List<ItemStack> paid = rush.pay(starter, tier);
        List<UUID> roster = going.stream().map(Entity::getUUID).toList();
        TrialRun run = new TrialRun(UUID.randomUUID(), altar, arena.dimension(), slot, centre, rush, tier, timings, starter.getUUID(), paid, roster,
                arena.getGameTime() + timings.arrival());
        // Before the teleport: a change of level into the run's own is no leaving (TrialEvents). The refusal's check of this
        // altar ran in this very tick, so the store never says no here; if it does, the run already there stays.
        if (!runs.add(run)) {
            giveBack(starter, paid);
            refuse(starter, Component.translatable("trial.celestialascent.refuse.running"));
            return null;
        }
        TrialArena.force(arena, centre, true);
        for (int i = 0; i < going.size(); i++) {
            Vec3 at = TrialArena.arrival(centre, i);
            ServerPlayer p = going.get(i);
            p.teleportTo(arena, at.x, at.y, at.z, TrialArena.arrivalYaw(i), 0f);
            p.resetFallDistance();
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

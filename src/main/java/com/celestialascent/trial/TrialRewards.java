package com.celestialascent.trial;

import com.celestialascent.boss.ascension.AscensionItems;
import com.celestialascent.boss.ascension.AscensionProgress;
import com.celestialascent.boss.ascension.AscensionRewards;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.economy.Coins;
import com.celestialascent.progress.Progress;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * What a won rush pays one of its winners (B2b spec §3, decision F): progress at every boss of the rush (a win at the
 * run's tier under §2's group rule, then the kill), the rush's own progress, a rush trophy and a Trial Star on the first
 * win of this rush and tier, each boss's splitters x1.5 and the rush's coins every time (both computed by {@link Rush}).
 * No boss trophies and no single-fight splitters: the rush bosses drop nothing (CelestialBoss.inRush).
 */
public final class TrialRewards {
    private TrialRewards() {}

    /**
     * Pays and records one winner's win (TrialFlow.win, once per win); true if it was their first win of this rush and
     * tier. The items in turn (each held or owed, {@link #giveAll}); the first win's claim is spent as soon as its trophy
     * and star are held or owed, so a payment cut short later on (another mod's inventory throwing at a splitter or coin
     * stack) cannot pay them a second time at the next win (Task 21 fix), and whatever was not given is owed. The
     * progress is recorded in any case, also when the payment was cut short (the rush's own, then each boss's win and
     * kill); the exception goes on after it.
     */
    public static boolean pay(ServerPlayer p, Rush rush, AscensionTier tier) {
        boolean first = !TrialProgress.firstWon(p, rush, tier);
        List<ItemStack> items = new ArrayList<>();
        if (first) {
            items.add(TrialItems.rushTrophy(rush, tier));
            items.add(new ItemStack(TrialItems.TRIAL_STAR.get()));
        }
        int firstItems = items.size(); // the first win's items, which the claim is spent with (none on a later win)
        int n = rush.splitterReward(tier);
        if (n > 0) for (ResourceLocation boss : rush.bosses()) items.add(AscensionItems.splitter(boss, n));
        items.addAll(Coins.breakdown(rush.coins()));
        RuntimeException cut = null;
        try {
            giveAll(p, items, firstItems, () -> TrialProgress.claimFirst(p, rush, tier));
        } catch (RuntimeException e) {
            cut = e; // kept: the win is recorded all the same
        }
        try {
            TrialProgress.recordWin(p, rush, tier);
            for (ResourceLocation boss : rush.bosses()) { // in ladder order
                AscensionRewards.recordWin(p, boss, TrialFlow.bossName(boss), tier); // before the kill (AscensionRewards.recordWin's rule)
                if (Progress.recordKill(p, boss)) AscensionProgress.sync(p); // a first kill is tier I won: the Codex's front page
            }
        } finally {
            if (cut != null) throw cut;
        }
        return first;
    }

    /**
     * Each stack {@link #give}n in turn; once the first {@code claimAfter} of them (the first win's trophy and star) are held
     * or owed, {@code claim} runs (the once-only claim spent with them). Should a stack throw, every stack after it is owed
     * too, and so the first ones are all held or owed then: the claim runs if it has not (only should the owing itself fail
     * does it stay unset), and the stack's exception goes on, with the claim's, should it throw too, added as suppressed
     * (the cause kept). Public: tests call it (a claim that throws cannot be staged through a player's attachment).
     */
    public static void giveAll(ServerPlayer p, List<ItemStack> items, int claimAfter, Runnable claim) {
        boolean claimed = claimAfter == 0;
        for (int i = 0; i < items.size(); i++) {
            try {
                give(p, items.get(i));
            } catch (RuntimeException e) {
                PendingItems.get(p.server).add(p.getUUID(), items.subList(i + 1, items.size()));
                if (!claimed) { // what give did not hand over is owed, and so is everything after it
                    try {
                        claim.run();
                    } catch (RuntimeException second) {
                        e.addSuppressed(second);
                    }
                }
                throw e;
            }
            if (!claimed && i == claimAfter - 1) {
                claim.run(); // the trophy and the star held or owed
                claimed = true;
            }
        }
    }

    /**
     * Into the inventory; what does not fit, and everything for a winner who died during the last boss's death scene (a
     * dead player's inventory is not the one they respawn with), is owed (PendingItems, saved) and handed over at the
     * return to the altar or the respawn (or at once to a winner already out of the arena, TrialFlow.win): never dropped
     * in the arena, which is left after the return and swept at the run's end (the once-only trophy and star would be lost
     * with it). Should the inventory's add throw, what it did not take is owed all the same.
     */
    static void give(ServerPlayer p, ItemStack stack) {
        try {
            if (!p.isDeadOrDying()) p.getInventory().add(stack);
        } finally {
            if (!stack.isEmpty()) PendingItems.get(p.server).add(p.getUUID(), List.of(stack));
        }
    }

    /**
     * {@link #give} for code outside the Trial: the First Ascendant's loot in a Zenith run (B3a decision H): the inventory
     * first, the rest owed (PendingItems), delivered outside the arena; a dead player's all owed.
     */
    public static void giveOrOwe(ServerPlayer p, ItemStack stack) {
        give(p, stack);
    }
}

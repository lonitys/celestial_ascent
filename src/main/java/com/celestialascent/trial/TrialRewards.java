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
     * tier. The items first (each held or owed, {@link #giveAll}), then the first win's claim, then the progress: a payment
     * cut short (another mod's inventory throwing) never spends the once-only claim, so the next win at this rush and tier
     * pays the trophy and the star again (Task 19 fix), and whatever was not given is owed.
     */
    public static boolean pay(ServerPlayer p, Rush rush, AscensionTier tier) {
        boolean first = !TrialProgress.firstWon(p, rush, tier);
        List<ItemStack> items = new ArrayList<>();
        if (first) {
            items.add(TrialItems.rushTrophy(rush, tier));
            items.add(new ItemStack(TrialItems.TRIAL_STAR.get()));
        }
        int n = rush.splitterReward(tier);
        if (n > 0) for (ResourceLocation boss : rush.bosses()) items.add(AscensionItems.splitter(boss, n));
        items.addAll(Coins.breakdown(rush.coins()));
        giveAll(p, items);
        if (first) TrialProgress.claimFirst(p, rush, tier); // spent only now that its trophy and star are held or owed
        TrialProgress.recordWin(p, rush, tier);
        for (ResourceLocation boss : rush.bosses()) { // in ladder order
            AscensionRewards.recordWin(p, boss, TrialFlow.bossName(boss), tier); // before the kill (AscensionRewards.recordWin's rule)
            if (Progress.recordKill(p, boss)) AscensionProgress.sync(p); // a first kill is tier I won: the Codex's front page
        }
        return first;
    }

    /** Each stack {@link #give}n in turn; should one throw, every stack after it is owed too, and the exception goes on. */
    private static void giveAll(ServerPlayer p, List<ItemStack> items) {
        for (int i = 0; i < items.size(); i++) {
            try {
                give(p, items.get(i));
            } catch (RuntimeException e) {
                PendingItems.get(p.server).add(p.getUUID(), items.subList(i + 1, items.size()));
                throw e;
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
}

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

    /** Pays and records one winner's win (TrialFlow.win, once per win); true if it was their first win of this rush and tier. */
    public static boolean pay(ServerPlayer p, Rush rush, AscensionTier tier) {
        for (ResourceLocation boss : rush.bosses()) { // in ladder order
            AscensionRewards.recordWin(p, boss, TrialFlow.bossName(boss), tier); // before the kill (AscensionRewards.recordWin's rule)
            if (Progress.recordKill(p, boss)) AscensionProgress.sync(p); // a first kill is tier I won: the Codex's front page
        }
        boolean first = TrialProgress.claimFirst(p, rush, tier);
        TrialProgress.recordWin(p, rush, tier);
        List<ItemStack> items = new ArrayList<>();
        if (first) {
            items.add(TrialItems.rushTrophy(rush, tier));
            items.add(new ItemStack(TrialItems.TRIAL_STAR.get()));
        }
        int n = rush.splitterReward(tier);
        if (n > 0) for (ResourceLocation boss : rush.bosses()) items.add(AscensionItems.splitter(boss, n));
        items.addAll(Coins.breakdown(rush.coins()));
        for (ItemStack s : items) give(p, s);
        return first;
    }

    /**
     * Into the inventory; what does not fit, and everything for a winner who died during the last boss's death scene (a
     * dead player's inventory is not the one they respawn with), is owed (PendingItems, saved) and handed over at the
     * return to the altar or the respawn: never dropped in the arena, which is left after the return and swept at the
     * run's end (the once-only trophy and star would be lost with it).
     */
    static void give(ServerPlayer p, ItemStack stack) {
        if (!p.isDeadOrDying()) p.getInventory().add(stack);
        if (!stack.isEmpty()) PendingItems.get(p.server).add(p.getUUID(), List.of(stack));
    }
}

package com.celestialascent.boss.ascension;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * What a win at a tier pays and records (B2a spec §2). A boss's death calls both ({@code CelestialBoss.die},
 * {@code dropFromLootTable}); the boss rush (B2b) will too.
 */
public final class AscensionRewards {
    private AscensionRewards() {}

    /** The colour of the line that tells a player a new tier opened. */
    public static final int UNLOCK_COLOR = 0xFFD966;

    /**
     * What a win at {@code tier} pays one player who met the loot share: tier - 1 splitters of the boss from tier II on,
     * and its trophy if {@code trophy} (the first win at that tier). The boss's normal loot is its own. Public for B2b's rush.
     */
    public static List<ItemStack> forWin(ResourceLocation boss, AscensionTier tier, boolean trophy) {
        List<ItemStack> out = new ArrayList<>();
        if (tier.splitterReward() > 0) out.add(AscensionItems.splitter(boss, tier.splitterReward()));
        if (trophy && tier.hasTrophy()) out.add(AscensionItems.trophy(boss, tier));
        return out;
    }

    /**
     * Claims the trophy of a first win at {@code tier} for {@code p}; true if one was claimed now (tiers with a trophy
     * only, once per player, boss and tier). The boss's death and the boss rush (B2b) both call it.
     */
    public static boolean claimTrophy(ServerPlayer p, ResourceLocation boss, AscensionTier tier) {
        return tier.hasTrophy() && AscensionProgress.claimTrophy(p, boss, tier);
    }

    /**
     * One participant's win at {@code tier}: their progress under the group rule ({@link AscensionProgress#recordWin}), and
     * when their unlocked tier rises a line saying so ("Frost Titan: Tier II · Empowered unlocked"), while tiers are on.
     * Call it before the win's kill record ({@code Progress.recordKill}): a kill alone counts as tier I won, so after it a
     * first kill would seem to raise nothing. Public for B2b's rush.
     */
    public static void recordWin(ServerPlayer p, ResourceLocation boss, Component bossName, AscensionTier tier) {
        AscensionTier before = AscensionProgress.unlocked(p, boss);
        AscensionProgress.recordWin(p, boss, tier);
        AscensionTier after = AscensionProgress.unlocked(p, boss);
        if (after.number > before.number && AscensionTier.enabled()) {
            p.sendSystemMessage(Component.translatable("ascension.celestialascent.unlocked", bossName, after.title()).withColor(UNLOCK_COLOR));
        }
    }
}

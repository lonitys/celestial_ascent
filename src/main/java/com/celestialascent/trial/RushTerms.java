package com.celestialascent.trial;

import com.celestialascent.boss.ascension.AscensionTier;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * A rush's terms (B2b decisions D4, D6, D17): the Trial's switch; the rush unlocked, the tier within its cap, the cost met,
 * in that order; everyone near goes, but on the Great Rush only those who have killed the First Ascendant (B3b spec §3.6:
 * nobody meets him first in a rush; the others stay and are told why); the rush's price. The three regional rushes keep
 * exactly B2b's checks: TrialStart's old signatures start rushes through these.
 */
public record RushTerms(Rush rush) implements RunTerms {
    @Override
    public TrialRun.Kind kind() {
        return TrialRun.Kind.RUSH;
    }

    @Override
    public ArenaKind arenaKind() {
        return ArenaKind.COLOSSEUM;
    }

    @Override
    public String textPrefix() {
        return "trial.celestialascent.";
    }

    @Override
    public boolean off() {
        return !TrialConfig.enabled();
    }

    @Override
    public @Nullable Component refusal(ServerPlayer starter, AscensionTier tier) {
        if (!rush.unlocked(starter)) return Component.translatable("trial.celestialascent.refuse.locked", rush.title(), rush.condition());
        if (tier.number > rush.cap(starter).number) return Component.translatable("trial.celestialascent.refuse.tier", tier.title());
        if (!rush.canPay(starter, tier)) return Component.translatable("trial.celestialascent.refuse.missing", rush.missing(starter, tier));
        return null;
    }

    @Override
    public boolean mayGo(ServerPlayer p) {
        return rush.mayGo(p);
    }

    @Override
    public void tellLeftOut(ServerPlayer p) {
        p.displayClientMessage(Component.translatable("trial.celestialascent.refuse.left_out").withStyle(ChatFormatting.RED), true);
    }

    @Override
    public List<ItemStack> pay(ServerPlayer starter, AscensionTier tier) {
        return rush.pay(starter, tier);
    }
}

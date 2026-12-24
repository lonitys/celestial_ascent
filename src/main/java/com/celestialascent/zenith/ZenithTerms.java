package com.celestialascent.zenith;

import com.celestialascent.CelestialAscent;
import com.celestialascent.ascendant.Ascendant;
import com.celestialascent.boss.ascension.AscensionAltar;
import com.celestialascent.boss.ascension.AscensionItems;
import com.celestialascent.boss.ascension.AscensionProgress;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.progress.Progress;
import com.celestialascent.trial.ArenaKind;
import com.celestialascent.trial.Rush;
import com.celestialascent.trial.RunTerms;
import com.celestialascent.trial.TrialRun;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * The Zenith's terms (B3a decision I): never switched off (decision D6: the Trial's switch does not gate the final boss);
 * the Void Sovereign beaten, the tier unlocked, a Zenith Sigil and the tier's cost, in that order; only those who beat the
 * Void Sovereign go along; the price is one sigil plus AscensionAltar's cost for the tier, nothing in creative.
 */
public final class ZenithTerms implements RunTerms {
    public static final ZenithTerms INSTANCE = new ZenithTerms();
    public static final ResourceLocation BOSS = TrialRun.ZENITH_BOSS;
    public static final ResourceLocation SOVEREIGN = ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "void_sovereign");
    public static final String PREFIX = "zenith.celestialascent.";

    private ZenithTerms() {}

    private static boolean sigil(ItemStack s) {
        return s.is(Ascendant.ZENITH_SIGIL.get());
    }

    @Override public TrialRun.Kind kind() { return TrialRun.Kind.ZENITH; }
    @Override public @Nullable Rush rush() { return null; }
    @Override public ArenaKind arenaKind() { return ArenaKind.ZENITH; }
    @Override public String textPrefix() { return PREFIX; }
    @Override public boolean off() { return false; }

    @Override
    public @Nullable Component refusal(ServerPlayer starter, AscensionTier tier) {
        if (!Progress.has(starter, SOVEREIGN)) return Component.translatable(PREFIX + "refuse.not_worthy");
        if (tier.number > AscensionProgress.unlocked(starter, BOSS).number) return Component.translatable(PREFIX + "refuse.tier", tier.title());
        if (starter.getAbilities().instabuild) return null;
        if (AscensionAltar.count(starter, ZenithTerms::sigil) < 1) return Component.translatable(PREFIX + "refuse.sigil");
        if (!AscensionAltar.canPay(starter, BOSS, tier)) {
            int seals = Math.max(0, tier.seals() - AscensionAltar.seals(starter));
            int splitters = Math.max(0, tier.splitters() - AscensionAltar.splitters(starter, BOSS));
            return Component.translatable(PREFIX + "refuse.missing", tier.title(), AscensionTier.costText(seals, splitters));
        }
        return null;
    }

    @Override
    public boolean mayGo(ServerPlayer p) {
        return Progress.has(p, SOVEREIGN);
    }

    @Override
    public void tellLeftOut(ServerPlayer p) {
        p.displayClientMessage(Component.translatable(PREFIX + "refuse.left_out").withStyle(ChatFormatting.RED), true);
    }

    @Override
    public List<ItemStack> pay(ServerPlayer starter, AscensionTier tier) {
        if (starter.getAbilities().instabuild) return List.of();
        List<ItemStack> paid = new ArrayList<>(AscensionAltar.take(starter, ZenithTerms::sigil, 1));
        paid.addAll(AscensionAltar.take(starter, s -> s.is(AscensionItems.SEAL.get()), tier.seals()));
        paid.addAll(AscensionAltar.take(starter, s -> s.is(AscensionItems.SPLITTER.get()) && BOSS.equals(AscensionItems.bossOf(s)), tier.splitters()));
        return paid;
    }
}

package com.celestialascent.boss.ascension;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * The Ascension Splitter (B2a spec §2): one item, its boss in the component {@code celestialascent:ascension_boss}, named
 * after it ("Ascension Splitter (Frost Titan)") and tinted in its colour (client.AscensionClient). What higher tiers cost,
 * and two of one boss take a piece of that boss's set to stage IV (evolution.EvolutionCosts).
 */
public class SplitterItem extends Item {
    public SplitterItem(Properties props) {
        super(props);
    }

    /** Named after its boss; one of no boss, or of a boss no language knows (removed, another mod's), keeps the plain name. */
    @Override
    public Component getName(ItemStack stack) {
        ResourceLocation boss = AscensionItems.bossOf(stack);
        Component bossName = boss == null ? null : AscensionItems.bossName(boss);
        if (bossName == null) return super.getName(stack);
        return Component.translatable("item.celestialascent.ascension_splitter.boss", bossName);
    }

    /**
     * One name for a choice of splitters that differ only by boss (a stage IV slot), each boss named once: "Ascension
     * Splitter (Frost Titan / Tide Titan / ...)". Null unless there are two or more and every one is a splitter of a boss
     * some language names.
     */
    public static @Nullable Component nameOfAny(ItemStack[] choices) {
        if (choices.length < 2) return null;
        MutableComponent bosses = Component.empty();
        List<ResourceLocation> named = new ArrayList<>();
        for (ItemStack c : choices) {
            ResourceLocation boss = c.getItem() instanceof SplitterItem ? AscensionItems.bossOf(c) : null;
            Component name = boss == null ? null : AscensionItems.bossName(boss);
            if (name == null) return null;
            if (named.contains(boss)) continue;
            if (!named.isEmpty()) bosses.append(" / ");
            bosses.append(name);
            named.add(boss);
        }
        return Component.translatable("item.celestialascent.ascension_splitter.boss", bosses);
    }

    /** What it is for, a line each: tier III to V summons of its boss, then two of the same boss take a piece of its set to stage IV; a boss's splitter then names its socket powers (evolution.build.BuildTooltip.splitter). */
    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("tooltip.celestialascent.ascension_splitter.tiers").withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable("tooltip.celestialascent.ascension_splitter").withStyle(ChatFormatting.GRAY));
        com.celestialascent.evolution.build.BuildTooltip.splitter(stack, lines); // a boss's splitter: its two socket powers
    }
}

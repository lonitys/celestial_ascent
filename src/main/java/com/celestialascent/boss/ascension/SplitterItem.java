package com.celestialascent.boss.ascension;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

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

    /** What it is for: tier III to V summons of its boss, and two of one boss take a piece of that boss's set to stage IV. */
    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("tooltip.celestialascent.ascension_splitter").withStyle(ChatFormatting.GRAY));
    }
}

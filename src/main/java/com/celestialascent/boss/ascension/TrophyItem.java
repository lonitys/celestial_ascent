package com.celestialascent.boss.ascension;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;

/** The trophy's item: "Frost Titan Trophy (Tier IV)"; its frame tinted by its tier (client.AscensionClient). */
public class TrophyItem extends BlockItem {
    public TrophyItem(Block block, Properties props) {
        super(block, props);
    }

    @Override
    public Component getName(ItemStack stack) {
        ResourceLocation boss = AscensionItems.bossOf(stack);
        Component bossName = boss == null ? null : AscensionItems.bossName(boss);
        if (bossName == null) return super.getName(stack);
        AscensionTier tier = AscensionTier.of(Math.max(2, stack.getOrDefault(AscensionItems.TIER.get(), 2)));
        return Component.translatable("block.celestialascent.ascension_trophy.named", bossName,
                Component.translatable("ascension.celestialascent.tier_plain", tier.roman()));
    }
}

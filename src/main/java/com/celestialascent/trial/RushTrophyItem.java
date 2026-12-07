package com.celestialascent.trial;

import com.celestialascent.boss.ascension.AscensionTier;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.BlockItemStateProperties;
import net.minecraft.world.level.block.Block;

/**
 * The rush trophy's item: "Stars Rush Trophy · Tier IV", its rush and tier in the block-state component (vanilla places
 * the block with them; the loot table's copy_state writes them back).
 */
public class RushTrophyItem extends BlockItem {
    public RushTrophyItem(Block block, Properties props) {
        super(block, props);
    }

    @Override
    public Component getName(ItemStack stack) {
        BlockItemStateProperties props = stack.getOrDefault(DataComponents.BLOCK_STATE, BlockItemStateProperties.EMPTY);
        Rush rush = props.get(RushTrophyBlock.RUSH);
        if (rush == null) return super.getName(stack);
        Integer tier = props.get(RushTrophyBlock.TIER);
        return Component.translatable("block.celestialascent.rush_trophy.named",
                Component.translatable("trial.celestialascent.rush." + rush.key() + ".trophy"),
                Component.translatable("ascension.celestialascent.tier_plain", AscensionTier.of(tier == null ? 1 : tier).roman()));
    }
}

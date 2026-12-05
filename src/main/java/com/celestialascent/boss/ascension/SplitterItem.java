package com.celestialascent.boss.ascension;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * The Ascension Splitter (B2a spec §2): one item, its boss in the component {@code celestialascent:ascension_boss}, named
 * after it ("Ascension Splitter (Frost Titan)") and tinted in its colour (client.AscensionClient). What higher tiers cost
 * and what Evolution 2.0 (sub-project C) will consume; B2 only makes and drops it.
 */
public class SplitterItem extends Item {
    public SplitterItem(Properties props) {
        super(props);
    }

    @Override
    public Component getName(ItemStack stack) {
        ResourceLocation boss = AscensionItems.bossOf(stack);
        if (boss == null) return super.getName(stack);
        return Component.translatable("item.celestialascent.ascension_splitter.boss",
                Component.translatable("entity." + boss.getNamespace() + "." + boss.getPath()));
    }
}

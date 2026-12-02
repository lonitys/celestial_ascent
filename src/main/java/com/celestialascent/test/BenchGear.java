package com.celestialascent.test;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;

/** Gear for test players and the fight bench: enchanted stacks, and equipment applied as a real player's tick would. */
public final class BenchGear {
    private BenchGear() {}

    /** A stack of an item id ("namespace:path") with one enchantment at a level (level 0: none). An unknown id throws. */
    public static ItemStack enchanted(ServerLevel level, String itemId, ResourceKey<Enchantment> enchantment, int lvl) {
        ResourceLocation id = ResourceLocation.parse(itemId);
        if (!BuiltInRegistries.ITEM.containsKey(id)) throw new IllegalArgumentException("no item " + itemId);
        ItemStack s = new ItemStack(BuiltInRegistries.ITEM.get(id));
        if (lvl > 0) s.enchant(level.registryAccess().registryOrThrow(Registries.ENCHANTMENT).getHolderOrThrow(enchantment), lvl);
        return s;
    }

    /** Applies every equipped item's attribute modifiers to the player's attributes (a mock player never ticks to do it). */
    public static void applyEquipment(ServerPlayer p) {
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            ItemStack s = p.getItemBySlot(slot);
            if (s.isEmpty()) continue;
            s.forEachModifier(slot, (attr, mod) -> {
                AttributeInstance inst = p.getAttribute(attr);
                if (inst != null) inst.addOrUpdateTransientModifier(mod);
            });
        }
    }
}

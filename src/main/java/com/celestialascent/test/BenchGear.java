package com.celestialascent.test;

import com.celestialascent.armor.ArmorSets;
import com.celestialascent.boss.difficulty.BossReference;
import com.celestialascent.titans.Element;
import com.celestialascent.titans.Titans;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.WeakHashMap;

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

    /** What {@link #applyEquipment} last added to each player, to take off again before the next call. */
    private static final Map<ServerPlayer, List<Map.Entry<Holder<Attribute>, ResourceLocation>>> APPLIED = new WeakHashMap<>();

    /**
     * Applies every equipped item's attribute modifiers to the player's attributes (a mock player never ticks to do it),
     * after removing the ones this method added to the player the last time, as a real player's tick swaps old gear for
     * new. Then the full armor set's bonuses, through ArmorSets.syncBonuses with their ids, as ArmorSets' player tick
     * applies them: a full set's on, every other set's off. Modifiers applied any other way are left alone.
     */
    public static void applyEquipment(ServerPlayer p) {
        for (Map.Entry<Holder<Attribute>, ResourceLocation> old : APPLIED.getOrDefault(p, List.of())) {
            AttributeInstance inst = p.getAttribute(old.getKey());
            if (inst != null) inst.removeModifier(old.getValue());
        }
        List<Map.Entry<Holder<Attribute>, ResourceLocation>> added = new ArrayList<>();
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            ItemStack s = p.getItemBySlot(slot);
            if (s.isEmpty()) continue;
            s.forEachModifier(slot, (attr, mod) -> {
                AttributeInstance inst = p.getAttribute(attr);
                if (inst == null) return;
                inst.addOrUpdateTransientModifier(mod);
                added.add(Map.entry(attr, mod.id()));
            });
        }
        APPLIED.put(p, added);
        ArmorSets.syncBonuses(p, ArmorSets.fullSet(p));
    }

    /**
     * Gives a player a reference row's gear: its weapons on the hotbar from slot 0 (infused with the row's element, with
     * its Sharpness), slot 0 selected, its armor worn (with its Protection), and applies the equipment (a full set's
     * bonuses included). The rest of the inventory is cleared.
     */
    public static void equip(ServerPlayer p, BossReference.Row row) {
        ServerLevel level = p.serverLevel();
        p.getInventory().clearContent();
        for (int i = 0; i < row.weapons().size(); i++) {
            ItemStack s = enchanted(level, row.weapons().get(i), Enchantments.SHARPNESS, row.sharpness());
            if (row.element() != null) s.set(Titans.ELEMENT.get(), Element.valueOf(row.element().toUpperCase(Locale.ROOT)));
            p.getInventory().setItem(i, s);
        }
        p.getInventory().selected = 0;
        for (String id : row.armor()) {
            ItemStack s = enchanted(level, id, Enchantments.PROTECTION, row.protection());
            p.setItemSlot(p.getEquipmentSlotForItem(s), s);
        }
        applyEquipment(p);
    }
}

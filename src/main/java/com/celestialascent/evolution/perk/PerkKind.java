package com.celestialascent.evolution.perk;

import com.celestialascent.armor.CelestialArmorItem;
import com.celestialascent.weapons.CelestialWeapon;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;

/**
 * The nine kinds of gear with perks of their own, the same in every set (spec decision 4): the four armour pieces, worn,
 * and the five weapons, held in the main hand.
 */
public enum PerkKind {
    HELMET(EquipmentSlot.HEAD),
    CHESTPLATE(EquipmentSlot.CHEST),
    LEGGINGS(EquipmentSlot.LEGS),
    BOOTS(EquipmentSlot.FEET),
    SWORD(EquipmentSlot.MAINHAND),
    BATTLEAXE(EquipmentSlot.MAINHAND),
    MULTITOOL(EquipmentSlot.MAINHAND),
    BOW(EquipmentSlot.MAINHAND),
    CROSSBOW(EquipmentSlot.MAINHAND);

    private final EquipmentSlot slot;

    PerkKind(EquipmentSlot slot) {
        this.slot = slot;
    }

    /** "helmet", ..., "crossbow". */
    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** Where a piece of the kind acts: its armour slot, or the main hand. */
    public EquipmentSlot slot() {
        return slot;
    }

    /** The four armour kinds. */
    public boolean worn() {
        return slot != EquipmentSlot.MAINHAND;
    }

    public String nameKey() {
        return "perk.celestialascent.kind." + key();
    }

    /** The kind of an evolving armour piece or weapon; null for anything else. */
    public static @Nullable PerkKind of(Item item) {
        if (item instanceof CelestialArmorItem a) {
            return switch (a.getType()) {
                case HELMET -> HELMET;
                case CHESTPLATE -> CHESTPLATE;
                case LEGGINGS -> LEGGINGS;
                case BOOTS -> BOOTS;
                case BODY -> null;
            };
        }
        if (item instanceof CelestialWeapon w) {
            return switch (w.kind()) {
                case SWORD -> SWORD;
                case BATTLEAXE -> BATTLEAXE;
                case MULTITOOL -> MULTITOOL;
                case BOW -> BOW;
                case CROSSBOW -> CROSSBOW;
            };
        }
        return null;
    }

    public static @Nullable PerkKind of(ItemStack s) {
        return s.isEmpty() ? null : of(s.getItem());
    }
}

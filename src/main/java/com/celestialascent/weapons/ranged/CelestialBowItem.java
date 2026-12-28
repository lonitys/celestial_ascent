package com.celestialascent.weapons.ranged;

import com.celestialascent.armor.ArmorTiers;
import com.celestialascent.armor.SetId;
import com.celestialascent.evolution.build.BuildGuards;
import com.celestialascent.weapons.CelestialWeapon;
import com.celestialascent.weapons.WeaponKind;
import com.celestialascent.weapons.WeaponTier;
import com.celestialascent.weapons.WeaponTooltip;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

/**
 * Celestial bow: a vanilla bow of its tier. Its right-click is vanilla's alone: it draws, whatever the player looks at (a
 * sword's Ender Strike would carry the archer to the target instead).
 */
public class CelestialBowItem extends BowItem implements CelestialWeapon {
    private final SetId set;

    public CelestialBowItem(SetId set) {
        super(CelestialWeapon.properties(set, WeaponKind.BOW));
        this.set = set;
    }

    @Override
    public SetId set() {
        return set;
    }

    @Override
    public WeaponKind kind() {
        return WeaponKind.BOW;
    }

    @Override
    public Component getName(ItemStack stack) {
        return CelestialWeapon.name(stack, super.getName(stack));
    }

    /** The tier's (vanilla gives every bow 1). */
    @Override
    public int getEnchantmentValue() {
        return WeaponTier.of(set).enchantability();
    }

    /** The set's repair material on the anvil (vanilla's bow takes none). */
    @Override
    public boolean isValidRepairItem(ItemStack stack, ItemStack material) {
        return material.is(ArmorTiers.repairTag(set)) || super.isValidRepairItem(stack, material);
    }

    /**
     * Crafting repair builds a new stack: never for a piece above stage I or with perks or sockets (BuildGuards.repairable),
     * nor for an unbreakable one, which has nothing to repair and would lose its enchantments.
     */
    @Override
    public boolean isRepairable(ItemStack stack) {
        return super.isRepairable(stack) && stack.isDamageableItem() && BuildGuards.repairable(stack);
    }

    /** The hand dips for another weapon only, not for each point of durability or a component that changes while it is drawn. */
    @Override
    public boolean shouldCauseReequipAnimation(ItemStack before, ItemStack now, boolean slotChanged) {
        return slotChanged || !ItemStack.isSameItem(before, now);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> lines, TooltipFlag flag) {
        WeaponTooltip.append(stack, lines, flag);
        super.appendHoverText(stack, ctx, lines, flag);
    }
}

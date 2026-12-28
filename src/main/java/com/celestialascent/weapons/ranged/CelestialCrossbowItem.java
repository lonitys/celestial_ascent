package com.celestialascent.weapons.ranged;

import com.celestialascent.armor.ArmorTiers;
import com.celestialascent.armor.SetId;
import com.celestialascent.evolution.build.BuildGuards;
import com.celestialascent.weapons.CelestialWeapon;
import com.celestialascent.weapons.WeaponKind;
import com.celestialascent.weapons.WeaponTier;
import com.celestialascent.weapons.WeaponTooltip;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.ChargedProjectiles;

import java.util.List;
import java.util.function.Predicate;

/**
 * Celestial crossbow: a vanilla crossbow of its tier that loads arrows only. A firework rocket is no arrow and remembers no
 * weapon, so nothing the crossbow gives its bolts could reach it. Its right-click is vanilla's alone (CelestialBowItem).
 */
public class CelestialCrossbowItem extends CrossbowItem implements CelestialWeapon {
    private final SetId set;

    public CelestialCrossbowItem(SetId set) {
        // Vanilla's own default: without it a crossbow that has shot would differ from one that never was loaded.
        super(CelestialWeapon.properties(set, WeaponKind.CROSSBOW).component(DataComponents.CHARGED_PROJECTILES, ChargedProjectiles.EMPTY));
        this.set = set;
    }

    @Override
    public SetId set() {
        return set;
    }

    @Override
    public WeaponKind kind() {
        return WeaponKind.CROSSBOW;
    }

    /** What it loads from a hand: vanilla's crossbow takes a firework rocket there too. */
    @Override
    public Predicate<ItemStack> getSupportedHeldProjectiles() {
        return ARROW_ONLY;
    }

    @Override
    public Component getName(ItemStack stack) {
        return CelestialWeapon.name(stack, super.getName(stack));
    }

    /** The tier's (vanilla gives every crossbow 1). */
    @Override
    public int getEnchantmentValue() {
        return WeaponTier.of(set).enchantability();
    }

    /** The set's repair material on the anvil (vanilla's crossbow takes none). */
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

    /** The hand dips for another weapon only, not for each point of durability or a component that changes while it loads. */
    @Override
    public boolean shouldCauseReequipAnimation(ItemStack before, ItemStack now, boolean slotChanged) {
        return slotChanged || !ItemStack.isSameItem(before, now);
    }

    /** The loaded bolt right under the name, as vanilla shows it, then the weapon's own lines. */
    @Override
    public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> lines, TooltipFlag flag) {
        super.appendHoverText(stack, ctx, lines, flag);
        WeaponTooltip.append(stack, lines, flag);
    }
}

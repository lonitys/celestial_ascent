package com.celestialascent.weapons.ranged;

import com.celestialascent.armor.ArmorTiers;
import com.celestialascent.armor.SetId;
import com.celestialascent.evolution.build.BuildGuards;
import com.celestialascent.evolution.socket.WeaponPowers;
import com.celestialascent.weapons.CelestialWeapon;
import com.celestialascent.weapons.WeaponKind;
import com.celestialascent.weapons.WeaponTier;
import com.celestialascent.weapons.WeaponTooltip;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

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
     * Crafting repair builds a new stack: only for a plain stage I piece (BuildGuards.repairable: no element, resonance, perks
     * or sockets), and never for an unbreakable one, which has nothing to repair and would lose its enchantments.
     */
    @Override
    public boolean isRepairable(ItemStack stack) {
        return super.isRepairable(stack) && stack.isDamageableItem() && BuildGuards.repairable(stack);
    }

    /** Drawn for {@code drawTicks} it is vanilla's 20 ticks: the mod's attack speed bonuses draw it faster. */
    @Override
    public void releaseUsing(ItemStack stack, Level level, LivingEntity shooter, int timeLeft) {
        int all = getUseDuration(stack, shooter), held = all - timeLeft;
        super.releaseUsing(stack, level, shooter, all - held * 20 / RangedValues.drawTicks(shooter));
    }

    @Override
    protected Projectile createProjectile(Level level, LivingEntity shooter, ItemStack weapon, ItemStack ammo, boolean isCrit) {
        Projectile projectile = super.createProjectile(level, shooter, weapon, ammo, isCrit);
        Shot.mark(projectile, shooter, weapon);
        return projectile;
    }

    /** Vanilla's velocity is the draw's power times 3 (BowItem.releaseUsing). */
    @Override
    protected void shootProjectile(LivingEntity shooter, Projectile projectile, int index, float velocity, float inaccuracy, float angle, @Nullable LivingEntity target) {
        Shot.loose(projectile, index, velocity / 3f);
        super.shootProjectile(shooter, projectile, index, velocity, inaccuracy, angle, target);
        WeaponPowers.arrowSpeed(shooter, projectile);
        RangedAbilities.enderArrow(shooter, projectile);
    }

    @Override
    protected void shoot(ServerLevel level, LivingEntity shooter, InteractionHand hand, ItemStack weapon, List<ItemStack> ammo, float velocity, float inaccuracy, boolean isCrit, @Nullable LivingEntity target) {
        Shot.shooting(shooter, () -> super.shoot(level, shooter, hand, weapon, ammo, velocity, inaccuracy, isCrit, target));
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> lines, TooltipFlag flag) {
        WeaponTooltip.append(stack, lines, flag);
        super.appendHoverText(stack, ctx, lines, flag);
    }
}

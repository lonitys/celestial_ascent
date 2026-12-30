package com.celestialascent.weapons.ranged;

import com.celestialascent.armor.ArmorTiers;
import com.celestialascent.armor.SetId;
import com.celestialascent.evolution.build.BuildEvents;
import com.celestialascent.evolution.build.BuildGuards;
import com.celestialascent.weapons.CelestialWeapon;
import com.celestialascent.weapons.WeaponKind;
import com.celestialascent.weapons.WeaponTier;
import com.celestialascent.weapons.WeaponTooltip;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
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
        BuildEvents.arrowSpeed(shooter, projectile);
        RangedAbilities.enderArrow(shooter, projectile);
    }

    @Override
    protected void shoot(ServerLevel level, LivingEntity shooter, InteractionHand hand, ItemStack weapon, List<ItemStack> ammo, float velocity, float inaccuracy, boolean isCrit, @Nullable LivingEntity target) {
        Shot.shooting(shooter, () -> super.shoot(level, shooter, hand, weapon, ammo, velocity, inaccuracy, isCrit, target));
    }

    /**
     * Volley: an arrow to the left and one to the right of {@code own}, the full shot {@code p} has just shot, at {@code angle}
     * degrees. They leave the bow, even where an Ender Arrow has jumped ahead, as fast as {@code own} and made as it is: the
     * same arrow with its effects, the same enchantments. Each is an extra one of the same shot and weapon ({@link Shot#beside}),
     * costs no arrow and no durability, and nobody can pick it up. Only {@code own} trails vanilla's crit stars, so that the
     * archer sees the two leave: the flag is a look here, no hit of a shot of ours reads it (ShotDamage).
     */
    public static void volley(ServerPlayer p, AbstractArrow own, Shot shot, float angle) {
        ItemStack weapon = Shot.weapon(own);
        if (!(weapon.getItem() instanceof CelestialBowItem bow)) return;
        Vec3 v = own.getDeltaMovement();
        for (int side = -1; side <= 1; side += 2) {
            Projectile made = bow.createProjectile(p.level(), p, weapon, own.getPickupItemStackOrigin(), false);
            if (!(made instanceof AbstractArrow arrow)) continue;
            shot.beside(own, arrow);
            arrow.pickup = AbstractArrow.Pickup.CREATIVE_ONLY;
            Vec3 to = v.yRot(side * angle * Mth.DEG_TO_RAD);
            arrow.shoot(to.x, to.y, to.z, (float) v.length(), 0);
            p.level().addFreshEntity(arrow);
        }
    }

    @Override
    public boolean shouldCauseReequipAnimation(ItemStack before, ItemStack now, boolean slotChanged) {
        return CelestialWeapon.dips(before, now, slotChanged);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> lines, TooltipFlag flag) {
        WeaponTooltip.append(stack, lines, flag);
        super.appendHoverText(stack, ctx, lines, flag);
    }
}

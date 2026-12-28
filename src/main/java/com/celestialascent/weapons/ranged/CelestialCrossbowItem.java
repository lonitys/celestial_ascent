package com.celestialascent.weapons.ranged;

import com.celestialascent.armor.ArmorTiers;
import com.celestialascent.armor.PlayerStamps;
import com.celestialascent.armor.SetId;
import com.celestialascent.evolution.build.BuildEvents;
import com.celestialascent.evolution.build.BuildGuards;
import com.celestialascent.weapons.CelestialWeapon;
import com.celestialascent.weapons.WeaponKind;
import com.celestialascent.weapons.WeaponTier;
import com.celestialascent.weapons.WeaponTooltip;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.ChargedProjectiles;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.function.Predicate;

/**
 * Celestial crossbow: a vanilla crossbow of its tier that loads arrows only. A firework rocket is no arrow and remembers no
 * weapon, so nothing the crossbow gives its bolts could reach it. Its right-click is vanilla's alone (CelestialBowItem).
 */
public class CelestialCrossbowItem extends CrossbowItem implements CelestialWeapon {
    /** When each player's last bolt from any of the five left. */
    private static final PlayerStamps LAST_BOLT = new PlayerStamps();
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

    /**
     * A loaded one holds its bolt back until {@link RangedValues#BOLT_GAP} ticks after the player's last, whichever of ours it
     * came from: a belt of loaded crossbows is no volley. Loading is never held up.
     */
    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!level.isClientSide && isCharged(stack) && !LAST_BOLT.ready(player, level.getGameTime(), RangedValues.BOLT_GAP)) return InteractionResultHolder.fail(stack);
        return super.use(level, player, hand);
    }

    @Override
    public void performShooting(Level level, LivingEntity shooter, InteractionHand hand, ItemStack weapon, float velocity, float inaccuracy, @Nullable LivingEntity target) {
        boolean loaded = isCharged(weapon);
        super.performShooting(level, shooter, hand, weapon, velocity, inaccuracy, target);
        // Not for a shot another mod's listener refused: the bolt is still in.
        if (loaded && !isCharged(weapon) && shooter instanceof Player && !level.isClientSide) LAST_BOLT.stamp(shooter, level.getGameTime());
    }

    @Override
    protected Projectile createProjectile(Level level, LivingEntity shooter, ItemStack weapon, ItemStack ammo, boolean isCrit) {
        Projectile projectile = super.createProjectile(level, shooter, weapon, ammo, isCrit);
        Shot.mark(projectile, shooter, weapon);
        return projectile;
    }

    /** A bolt is always a full shot: a crossbow shoots only what it has loaded to the end. */
    @Override
    protected void shootProjectile(LivingEntity shooter, Projectile projectile, int index, float velocity, float inaccuracy, float angle, @Nullable LivingEntity target) {
        Shot.loose(projectile, index, 1);
        super.shootProjectile(shooter, projectile, index, velocity, inaccuracy, angle, target);
        BuildEvents.arrowSpeed(shooter, projectile);
        RangedAbilities.enderArrow(shooter, projectile);
    }

    @Override
    protected void shoot(ServerLevel level, LivingEntity shooter, InteractionHand hand, ItemStack weapon, List<ItemStack> ammo, float velocity, float inaccuracy, boolean isCrit, @Nullable LivingEntity target) {
        Shot.shooting(shooter, () -> super.shoot(level, shooter, hand, weapon, ammo, velocity, inaccuracy, isCrit, target));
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
     * Crafting repair builds a new stack: only for a plain stage I piece (BuildGuards.repairable: no element, resonance, perks
     * or sockets), and never for an unbreakable one, which has nothing to repair and would lose its enchantments.
     */
    @Override
    public boolean isRepairable(ItemStack stack) {
        return super.isRepairable(stack) && stack.isDamageableItem() && BuildGuards.repairable(stack);
    }

    @Override
    public boolean shouldCauseReequipAnimation(ItemStack before, ItemStack now, boolean slotChanged) {
        return CelestialWeapon.dips(before, now, slotChanged);
    }

    /** The loaded bolt right under the name, as vanilla shows it, then the weapon's own lines. */
    @Override
    public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> lines, TooltipFlag flag) {
        super.appendHoverText(stack, ctx, lines, flag);
        WeaponTooltip.append(stack, lines, flag);
    }
}

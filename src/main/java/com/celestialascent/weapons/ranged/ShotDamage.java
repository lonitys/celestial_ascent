package com.celestialascent.weapons.ranged;

import com.celestialascent.CelestialAscent;
import com.celestialascent.armor.ArmorStages;
import com.celestialascent.evolution.build.Build;
import com.celestialascent.evolution.perk.PerkId;
import com.celestialascent.evolution.perk.PerkValues;
import com.celestialascent.evolution.socket.PowerId;
import com.celestialascent.evolution.socket.PowerValues;
import com.celestialascent.weapons.CelestialWeapon;
import com.celestialascent.weapons.Enchants;
import com.celestialascent.weapons.WeaponKind;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import org.apache.commons.lang3.mutable.MutableFloat;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Predicate;

/**
 * The damage of a {@link Shot}: a number of its weapon, not of its speed. Vanilla's arrow deals its speed times its base
 * damage (with the enchantments' part on it), rounded up, and adds a random crit; so right before each hit the base damage
 * is set to what makes that come out at {@link #total}, and the crit flag goes. The hit itself stays vanilla's, with its
 * damage source, events, piercing, knockback and pickup.
 */
@EventBusSubscriber(modid = CelestialAscent.MODID)
public final class ShotDamage {
    private ShotDamage() {}

    /** Damage of a full shot for each level of Power (vanilla's would be 0.5 times the arrow's speed). */
    public static final float POWER = 1;
    /** Below this speed an arrow counts as this fast, so that its base damage stays a finite number. */
    private static final float LEAST_SPEED = 1e-6f;
    /** Shots that hit something this tick, and how they flew into it (into the first, of several they pierced). Server only. */
    private static final Map<AbstractArrow, Vec3> HITTING = new WeakHashMap<>();

    /**
     * What the shot deals to {@code target}, before armour and whatever else the target has against it: the weapon's number,
     * the shooter's own damage bonuses of this mod and the enchantments in sword hits (x1.45 for an arrow, x2 for a bolt),
     * Power's 1 a level; all of it by how far the bow was drawn, and three quarters for a bolt on a player. A whole number,
     * a half up, rounded once and here; at least 1.
     */
    public static float total(AbstractArrow arrow, Shot shot, ItemStack weapon, Entity target) {
        RangedValues.Bonus bonus = RangedValues.bonus(arrow.getOwner() instanceof LivingEntity shooter ? shooter : null, Attributes.ATTACK_DAMAGE);
        double sum = full(arrow.level(), source(arrow), weapon, target, bonus) * shot.power();
        if (CelestialWeapon.of(weapon).kind() == WeaponKind.CROSSBOW && target instanceof Player) sum *= RangedValues.PLAYER_BOLT;
        return (float) Math.max(1, Math.floor(sum + 0.5));
    }

    /** A full shot's damage with this bonus, not rounded. */
    private static double full(Level level, DamageSource src, ItemStack weapon, Entity target, RangedValues.Bonus bonus) {
        float factor = RangedValues.factor(CelestialWeapon.of(weapon).kind());
        double sum = CelestialWeapon.damage(weapon) + bonus.flat() * factor;
        if (level instanceof ServerLevel sl) sum += enchantments(sl, src, weapon, target, factor);
        return sum * bonus.times();
    }

    /**
     * What a full shot of {@code weapon} deals by itself, as its tooltip says it: its damage at its stage and Power's, and on
     * both what its own perks and splitters add to every shot. What takes a certain target or shooter is not in it. Any side.
     */
    public static double plain(ItemStack weapon) {
        double[] sum = {CelestialWeapon.damage(weapon)};
        EnchantmentHelper.runIterationOnItem(weapon, (enchantment, lvl) -> {
            if (enchantment.is(Enchantments.POWER)) sum[0] += POWER * lvl;
        });
        Build own = Build.ofStack(weapon, EquipmentSlot.MAINHAND);
        double more = PowerValues.ASCENDANT_DAMAGE * own.copies(PowerId.FIRST_ASCENDANT_WEAPON);
        if (own.has(PerkId.TAUT_STRING)) more += PerkValues.TAUT_STRING;
        if (own.has(PerkId.HEAVY_BOLT)) more += PerkValues.HEAVY_BOLT;
        return sum[0] * (1 + more);
    }

    /**
     * What {@code weapon} deals to {@code target} a second, full shot after full shot ({@link #total}, not rounded, times
     * {@link RangedValues#perSecond}), whether or not {@code p} holds it. {@code counted}: which of the mod's modifiers on
     * {@code p}'s attack damage and speed count.
     */
    public static double perSecond(Player p, ItemStack weapon, Entity target, Predicate<ResourceLocation> counted) {
        DamageSource src = new DamageSource(p.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(DamageTypes.ARROW), null, p);
        return full(target.level(), src, weapon, target, RangedValues.bonus(p, Attributes.ATTACK_DAMAGE, counted))
                * RangedValues.perSecond(weapon, p.getRandom(), RangedValues.bonus(p, Attributes.ATTACK_SPEED, counted));
    }

    /** What the weapon's enchantments add to a full shot: Power its own number, every other what it adds to a sword's hit, by the factor. */
    private static double enchantments(ServerLevel level, DamageSource src, ItemStack weapon, Entity target, float factor) {
        float sword = RangedValues.sword(CelestialWeapon.of(weapon).set(), Math.max(1, ArmorStages.stage(weapon)));
        // Celestial Bane leaves our shots to us (Shot.NotAShot): it is asked without the arrow.
        DamageSource handheld = new DamageSource(src.typeHolder(), null, src.getEntity());
        double[] sum = {0};
        EnchantmentHelper.runIterationOnItem(weapon, (enchantment, lvl) -> {
            if (enchantment.is(Enchantments.POWER)) {
                sum[0] += POWER * lvl;
                return;
            }
            MutableFloat hit = new MutableFloat(sword);
            enchantment.value().modifyDamage(level, lvl, weapon, target, enchantment.is(Enchants.CELESTIAL_BANE) ? handheld : src, hit);
            sum[0] += (hit.floatValue() - sword) * factor;
        });
        return sum[0];
    }

    /** The source vanilla's arrow is about to hit with (AbstractArrow.onHitEntity). */
    private static DamageSource source(AbstractArrow arrow) {
        return arrow.damageSources().arrow(arrow, arrow.getOwner() != null ? arrow.getOwner() : arrow);
    }

    /**
     * The base damage with which vanilla's formula, ceil(speed x enchantments(base)), deals {@code total} to the target. The
     * enchantments may add and multiply, so what they do to nothing and to the wanted number says what to put in. Half a
     * point under the total, so that no rounding error of the product carries it over the next whole number. Negative where the
     * enchantments alone deal more than that at this speed; no one but the hit sees it.
     */
    private static double base(ServerLevel level, AbstractArrow arrow, ItemStack weapon, Entity target, float total) {
        float want = (total - 0.5f) / Math.max((float) arrow.getDeltaMovement().length(), LEAST_SPEED);
        DamageSource src = source(arrow);
        float none = EnchantmentHelper.modifyDamage(level, weapon, target, src, 0);
        float times = (EnchantmentHelper.modifyDamage(level, weapon, target, src, want) - none) / want;
        return times > 0 ? (want - none) / times : want;
    }

    /**
     * A shot hits. Last of all listeners and only if none of them cancelled it (a ward, a dodge): the creature is marked as
     * struck, if it is the first, before anyone asks what the hit deals; then the arrow gets its damage. In a block a shot
     * ends: vanilla takes its crit and its piercing there too, and it would keep its last hit's base damage for whoever it
     * falls on when the block goes. So does one that got an owner who is no player (a boss that sends it back); one whose
     * owner is not there at the moment stays a shot.
     */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onImpact(ProjectileImpactEvent e) {
        if (!(e.getProjectile() instanceof AbstractArrow arrow) || !(arrow.level() instanceof ServerLevel level)) return;
        Shot shot = Shot.of(arrow);
        if (shot == null) return;
        Entity owner = arrow.getOwner();
        if (!(e.getRayTraceResult() instanceof EntityHitResult hit) || owner != null && !(owner instanceof Player)
                || turned(arrow, HITTING.putIfAbsent(arrow, arrow.getDeltaMovement()))) {
            Shot.forget(arrow);
            return;
        }
        shot = shot.hitting(hit.getEntity());
        shot.put(arrow);
        ItemStack weapon = Shot.weapon(arrow);
        arrow.setBaseDamage(base(level, arrow, weapon, hit.getEntity(), total(arrow, shot, weapon, hit.getEntity())));
        arrow.setCritArrow(false);
    }

    /** A creature was hurt: if by a shot's main hit, that has landed, and whom the arrow meets from now on is no main target. */
    @SubscribeEvent
    public static void landed(LivingDamageEvent.Post e) {
        AbstractArrow arrow = Shot.arrow(e.getSource());
        Shot shot = Shot.of(arrow);
        if (shot != null && !shot.landed() && shot.main(e.getEntity())) shot.hurt().put(arrow);
    }

    /** Whether the arrow no longer flies the way it flew into what it hit: the target refused the hit, or a Breeze turned it. */
    private static boolean turned(AbstractArrow arrow, @Nullable Vec3 before) {
        return before != null && arrow.getDeltaMovement().dot(before) < 0;
    }

    /**
     * After its tick: an arrow that was turned back is a shot no more, or it would deal its full damage, at any speed, to
     * whoever it falls on, its shooter first. A piercing one can meet the next target in the tick it was turned in:
     * {@link #onImpact} asks as well. Neither is one that did not move: it sticks in a block, and one whose step ended inside
     * the block sticks there without an impact.
     */
    @SubscribeEvent
    public static void afterHit(EntityTickEvent.Post e) {
        // The client's copy of an arrow equals the server's (Entity.equals): it must not take its entry.
        if (!(e.getEntity() instanceof AbstractArrow arrow) || arrow.level().isClientSide) return;
        Vec3 before = HITTING.isEmpty() ? null : HITTING.remove(arrow);
        boolean stuck = arrow.getX() == arrow.xo && arrow.getY() == arrow.yo && arrow.getZ() == arrow.zo;
        if (stuck || turned(arrow, before)) Shot.forget(arrow);
    }
}

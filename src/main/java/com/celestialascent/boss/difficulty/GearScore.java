package com.celestialascent.boss.difficulty;

import com.celestialascent.armor.ArmorStages;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.progress.Constellations;
import com.celestialascent.weapons.CelestialWeapon;
import com.celestialascent.weapons.ranged.ShotDamage;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The gear score (B1 spec §2), taken per participant: offense, the best damage per second of a weapon on the hotbar against
 * this boss (melee, or full shots of a Celestial bow or crossbow, which counts in the off hand too: it shoots from there),
 * and defense, the effective health against the boss's typical hit as the world's difficulty scales it
 * ({@link #difficultyHit}). The mod's own bonuses are left out, so a player who brings the right element or tier, or
 * has climbed the ladder, never makes a boss tougher: the weakness and resistance multipliers, Celestial Oil,
 * Starward and the stage ward (they act in damage events, not in attributes or enchantment effects), the constellations
 * (their attribute modifiers are skipped by id) and the evolution stages, earned by kills (resonance) like the
 * constellations (each item counts at stage I: {@link ArmorStages#asFirstStage}). What is intrinsic to the gear counts:
 * its base stats, its enchantments, a full armor set's bonuses and the 2-piece bonuses of every set worn in pairs
 * (ArmorSets, fixed per set), as the reference counts them.
 * Other ranged damage and magic are not in attributes (the safety net covers them).
 * <p>
 * Equipment is read from the items ({@link #withEquipment}), not from the attribute alone: a mock player never ticks, so
 * its items' modifiers are never applied, and the offense needs each hotbar item as if it were in the main hand.
 */
public final class GearScore {
    private GearScore() {}

    /**
     * At most two full melee hits a second land on a boss: bosses keep vanilla's hurt immunity (LivingEntity.hurt: 20
     * ticks after a hit, of which the first 10 take only damage above the last hit's), so a faster attack speed (the fist
     * and non-weapons stay at the base 4) adds nothing.
     */
    public static final double MAX_HITS_PER_SECOND = 2;

    /** Vanilla's attribute value (AttributeInstance.calculateValue): add, then multiply the base, then the total; sanitized. */
    public static double attributeValue(Holder<Attribute> attr, double base, Collection<AttributeModifier> mods) {
        double added = base;
        for (AttributeModifier m : mods) if (m.operation() == AttributeModifier.Operation.ADD_VALUE) added += m.amount();
        double total = added;
        for (AttributeModifier m : mods) if (m.operation() == AttributeModifier.Operation.ADD_MULTIPLIED_BASE) total += added * m.amount();
        for (AttributeModifier m : mods) if (m.operation() == AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL) total *= 1 + m.amount();
        return attr.value().sanitizeValue(total);
    }

    /** Vanilla's armor formula (CombatRules.getDamageAfterAbsorb) for a hit without a weapon: the damage left. */
    public static double afterArmor(double damage, double armor, double toughness) {
        double f = 2 + toughness / 4;
        double effective = Mth.clamp(armor - damage / f, armor * 0.2, 20);
        return damage * (1 - effective / 25);
    }

    /**
     * A hit after armor and toughness ({@link #afterArmor}), then after enchantment protection (vanilla's
     * CombatRules.getDamageAfterMagicAbsorb: capped at 20 points, 4 % each), in LivingEntity.actuallyHurt's order: the
     * damage left.
     */
    public static double afterArmorAndProtection(double damage, double armor, double toughness, double protection) {
        return afterArmor(damage, armor, toughness) * protectionFactor(protection);
    }

    /** The share of a hit that enchantment protection leaves: 4 % less per point, at most 20 points. */
    private static double protectionFactor(double protection) {
        return 1 - Mth.clamp(protection, 0, 20) / 25;
    }

    /**
     * Effective health against one hit: {@code maxHealth * hit / taken}, where {@code taken} is the hit after armor,
     * toughness and enchantment protection ({@link #afterArmorAndProtection}).
     */
    public static double effectiveHealth(double maxHealth, double armor, double toughness, double protection, double hit) {
        if (hit <= 0) return maxHealth / ((1 - Math.min(armor, 20) / 25) * protectionFactor(protection)); // the zero-hit limit of the formula below
        return maxHealth * hit / afterArmorAndProtection(hit, armor, toughness, protection);
    }

    /**
     * A hit on a player as the world's difficulty scales it, before armor: vanilla's rule (Player.hurt applies the damage
     * type's scaling function; for the vanilla scalings that is NeoForge's IScalingFunction.DEFAULT). A source that scales
     * with difficulty (DamageSource.scalesWithDifficulty) does 0 on Peaceful, {@code min(hit / 2 + 1, hit)} on Easy, the hit
     * on Normal and 1.5 times it on Hard; any other source the hit. Never below 0. In doubles: vanilla's floats differ by
     * rounding only.
     */
    public static double difficultyHit(double hit, Difficulty difficulty, boolean scalesWithDifficulty) {
        if (!scalesWithDifficulty) return Math.max(0, hit);
        return Math.max(0, switch (difficulty) {
            case PEACEFUL -> 0;
            case EASY -> Math.min(hit / 2 + 1, hit);
            case NORMAL -> hit;
            case HARD -> hit * 1.5;
        });
    }

    /**
     * {@link #difficultyHit(double, Difficulty, boolean)} for a melee hit of this boss in its world: its mobAttack source,
     * as {@link #protection} uses (the type mob_attack scales "when caused by a living non-player", so a boss's hit does).
     */
    public static double difficultyHit(CelestialBoss boss, double hit) {
        return difficultyHit(hit, boss.level().getDifficulty(), boss.damageSources().mobAttack(boss).scalesWithDifficulty());
    }

    /**
     * A score as the scaling may use it: 0 for NaN or an infinity (a broken value never scales a boss, since the scaling
     * only goes up), else at least 0.
     */
    public static double sane(double score) {
        return Double.isFinite(score) ? Math.max(0, score) : 0;
    }

    // ---- players -------------------------------------------------------------------------------

    /**
     * One attribute of an entity, prepared once: its base and its own modifiers (effects, other mods) minus those its
     * equipped items provide (by id, as the items are, their stages included) and minus the constellations, and each worn
     * item's modifiers for its slot at stage I (ItemStack.forEachModifier on {@link ArmorStages#asFirstStage}: the item's
     * attribute modifiers component or defaults for the slot group, NeoForge's ItemAttributeModifierEvent, enchantment
     * attributes). Empty stacks are skipped, as LivingEntity.collectEquipmentChanges skips them.
     * <p>
     * A real player applies equipment changes in its own tick (ServerPlayer.doTick, from the connection tick, which runs
     * after the level tick where a boss scores), so for one tick after a swap of the hotbar, the off hand or the armor the
     * old item's modifiers are still applied. Those the score never takes from the entity's own ({@link #itemOnly}: the
     * base attack damage and speed, a stage's or a build's modifiers, the player-level {@code stage_build_player_} ones
     * too, which no item provides) are dropped whatever the slot holds now; any other id of the old item is removed here
     * only if the new item uses it too (the vanilla armor ids: a piece taken off counts for that tick, its stage never).
     */
    private static final class Equipped {
        private final Holder<Attribute> attr;
        private final double base;
        private final boolean missing;
        private final Map<ResourceLocation, AttributeModifier> kept = new LinkedHashMap<>();
        private final Map<EquipmentSlot, List<AttributeModifier>> worn = new EnumMap<>(EquipmentSlot.class);

        Equipped(LivingEntity e, Holder<Attribute> attr) {
            this.attr = attr;
            AttributeInstance inst = e.getAttribute(attr);
            missing = inst == null;
            base = missing ? attr.value().getDefaultValue() : inst.getBaseValue();
            if (missing) return;
            for (AttributeModifier m : inst.getModifiers()) {
                if (!Constellations.isModifier(m.id()) && !itemOnly(m.id())) kept.put(m.id(), m);
            }
            for (EquipmentSlot slot : EquipmentSlot.values()) {
                ItemStack s = e.getItemBySlot(slot);
                // What the item applies as it is, its stage's modifiers too, comes off the entity's own; it counts at stage I.
                for (AttributeModifier m : applied(s, slot)) kept.remove(m.id());
                List<AttributeModifier> mods = modifiers(s, slot);
                worn.put(slot, mods);
                for (AttributeModifier m : mods) kept.remove(m.id());
            }
        }

        /**
         * Whether the score drops a modifier with this id from the entity's own: vanilla's base attack damage and speed
         * (weapons and tools, in vanilla, NeoForge and this mod; no effect or other system uses them), and a stage's or a
         * build's modifiers ({@link ArmorStages#isStageModifier}: an item's {@code stage_} ids, and the build's
         * player-level {@code stage_build_player_} ids, which come from no item; never counted). The current items' come
         * back through {@link #worn}.
         */
        private static boolean itemOnly(ResourceLocation id) {
            return id.equals(Item.BASE_ATTACK_DAMAGE_ID) || id.equals(Item.BASE_ATTACK_SPEED_ID) || ArmorStages.isStageModifier(id);
        }

        /** The modifiers the item applies for this attribute in {@code slot}, as it is. */
        private List<AttributeModifier> applied(ItemStack s, EquipmentSlot slot) {
            if (s.isEmpty()) return List.of();
            List<AttributeModifier> out = new ArrayList<>();
            s.forEachModifier(slot, (a, m) -> {
                if (a.value() == attr.value()) out.add(m);
            });
            return out;
        }

        /** The modifiers the score counts: the item's at stage I ({@link ArmorStages#asFirstStage}). */
        private List<AttributeModifier> modifiers(ItemStack s, EquipmentSlot slot) {
            return applied(ArmorStages.asFirstStage(s), slot);
        }

        /** The value with the worn items, one slot ({@code replaced}, may be null) holding {@code with} instead. */
        double value(@Nullable EquipmentSlot replaced, ItemStack with) {
            if (missing) return base;
            Map<ResourceLocation, AttributeModifier> mods = new LinkedHashMap<>(kept);
            for (EquipmentSlot slot : EquipmentSlot.values()) {
                for (AttributeModifier m : slot == replaced ? modifiers(with, slot) : worn.get(slot)) mods.put(m.id(), m);
            }
            return attributeValue(attr, base, mods.values());
        }
    }

    /**
     * An attribute of {@code e} with its current equipment, one slot ({@code replaced}, may be null) holding {@code with}
     * instead (see {@link Equipped}). Equal to the attribute's value for a player whose equipment is applied, as
     * LivingEntity.collectEquipmentChanges applies it, less its constellations and its items' stages.
     */
    public static double withEquipment(LivingEntity e, Holder<Attribute> attr, @Nullable EquipmentSlot replaced, ItemStack with) {
        return new Equipped(e, attr).value(replaced, with);
    }

    /**
     * Melee damage per second with {@code weapon} in the main hand against {@code boss}, as Player.attack computes a fully
     * charged hit: the attack damage the player would have (its base 1 plus the weapon's modifiers, effects such as
     * Strength included), plus the weapon's enchantment damage against this boss (ServerPlayer.getEnchantedDamage, i.e.
     * EnchantmentHelper.modifyDamage with a player attack: Sharpness, Smite, Celestial Bane), times the attack speed with
     * it, at most {@link #MAX_HITS_PER_SECOND}. Critical hits and an item's own bonus (the mace's fall damage) are left out.
     * A Celestial bow or crossbow counts with its shots instead ({@link ShotDamage#perSecond}): at stage I like every item,
     * its enchantments and the set bonuses as they count on an arrow, no constellation; effects such as Strength do nothing
     * for an arrow.
     */
    public static double offenseWith(Player p, CelestialBoss boss, ItemStack weapon) {
        return offenseWith(p, boss, weapon, new Equipped(p, Attributes.ATTACK_DAMAGE), new Equipped(p, Attributes.ATTACK_SPEED),
                p.damageSources().playerAttack(p));
    }

    private static double offenseWith(Player p, CelestialBoss boss, ItemStack weapon, Equipped damageAttr, Equipped speedAttr,
                                      DamageSource attack) {
        CelestialWeapon w = CelestialWeapon.of(weapon);
        if (w != null && w.kind().ranged()) {
            return sane(ShotDamage.perSecond(p, ArmorStages.asFirstStage(weapon), boss, id -> !Constellations.isModifier(id) && !ArmorStages.isStageModifier(id)));
        }
        double damage = damageAttr.value(EquipmentSlot.MAINHAND, weapon);
        double speed = Math.min(MAX_HITS_PER_SECOND, speedAttr.value(EquipmentSlot.MAINHAND, weapon));
        if (boss.level() instanceof ServerLevel sl) {
            damage = EnchantmentHelper.modifyDamage(sl, weapon, boss, attack, (float) damage);
        }
        return sane(damage * speed);
    }

    /**
     * Offense: the best {@link #offenseWith} over the hotbar's slots, whichever is selected (an empty slot is the fist), and
     * a bow or crossbow of ours in the off hand.
     */
    public static double offense(Player p, CelestialBoss boss) {
        Equipped damage = new Equipped(p, Attributes.ATTACK_DAMAGE), speed = new Equipped(p, Attributes.ATTACK_SPEED);
        DamageSource attack = p.damageSources().playerAttack(p);
        double best = 0;
        for (int i = 0; i < Inventory.getSelectionSize(); i++) {
            best = Math.max(best, offenseWith(p, boss, p.getInventory().getItem(i), damage, speed, attack));
        }
        CelestialWeapon off = CelestialWeapon.of(p.getOffhandItem());
        if (off != null && off.kind().ranged()) best = Math.max(best, offenseWith(p, boss, p.getOffhandItem(), damage, speed, attack));
        return best;
    }

    /** Max health with the current equipment, Health Boost included. */
    public static double maxHealth(LivingEntity e) {
        return withEquipment(e, Attributes.MAX_HEALTH, null, ItemStack.EMPTY);
    }

    /** Armor points with the current equipment, floored as vanilla's LivingEntity.getArmorValue (the value its damage uses). */
    public static double armor(LivingEntity e) {
        return Mth.floor(withEquipment(e, Attributes.ARMOR, null, ItemStack.EMPTY));
    }

    /** Armor toughness with the current equipment; not floored (vanilla passes the attribute value as it is). */
    public static double toughness(LivingEntity e) {
        return withEquipment(e, Attributes.ARMOR_TOUGHNESS, null, ItemStack.EMPTY);
    }

    /**
     * Enchantment protection points against a melee hit of this boss (EnchantmentHelper.getDamageProtection with the
     * boss's mobAttack source, read from the worn items; uncapped here, the cap of 20 is in {@link #effectiveHealth}; 0
     * off the server). Protection counts; Projectile, Fire and Blast Protection earn nothing, also against the Colossus's
     * bullets (a mobProjectile source), an accepted simplification.
     */
    public static double protection(LivingEntity e, CelestialBoss boss) {
        return boss.level() instanceof ServerLevel sl ? sane(EnchantmentHelper.getDamageProtection(sl, e, boss.damageSources().mobAttack(boss))) : 0;
    }

    /** Defense: the effective health against a hit of {@code hit} damage of this boss (0 if that is not finite). */
    public static double defense(Player p, CelestialBoss boss, double hit) {
        return sane(effectiveHealth(maxHealth(p), armor(p), toughness(p), protection(p, boss), hit));
    }

    /** The reference's defense against a hit of {@code hit}: a player in the row's gear (its max health, armor, toughness, protection). */
    public static double referenceDefense(BossReference.Row row, double hit) {
        return effectiveHealth(row.maxHealth(), row.armorPoints(), row.toughness(), row.protectionPoints(), hit);
    }
}

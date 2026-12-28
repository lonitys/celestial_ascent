package com.celestialascent.weapons;

import com.celestialascent.CelestialAscent;
import com.celestialascent.abyss.AscendantAbilities;
import com.celestialascent.armor.SetId;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.core.ModConfig;
import com.celestialascent.titans.Element;
import com.celestialascent.weapons.ranged.Shot;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Boss weaknesses and resistances. A weakness multiplies a main-hand melee hit, and an arrow or bolt of a Celestial bow
 * or crossbow ({@link #weapon}), by {@code combat.weaknessMultiplier} (1.5), a resistance by
 * {@code combat.resistanceMultiplier} (0.5); Ascendant weapons do 1.25x against every boss and nothing resists them. No
 * other projectile counts for these. For the mod's bosses all of this (plus Celestial Oil and Stage Breaker, and the Ascendant set's Crown, which counts for any hit of
 * a player near its wearer, projectiles too) is applied in {@link CelestialBoss#hurt} before its 8% cap. A player's build
 * (perks, socket powers) is none of it: its bonus counts after the boss's armor ({@link CelestialBoss#finalDamage}).
 */
@EventBusSubscriber(modid = CelestialAscent.MODID)
public final class BossCounters {
    private BossCounters() {}

    public static final float ASCENDANT_BONUS = 1.25f;
    public static final float OIL_BONUS = 1.25f;

    /** What a boss is weak to and what it resists. Elements mean titan weapons of that element. */
    public record Counter(Set<Element> weakElements, Set<SetId> weakTiers, Set<Element> resists) {}

    /** By boss id path, in ladder order. */
    public static final Map<String, Counter> COUNTERS = new LinkedHashMap<>();

    static {
        COUNTERS.put("frost_titan", new Counter(Set.of(Element.MAGMA), Set.of(), Set.of(Element.FROST)));
        COUNTERS.put("tide_titan", new Counter(Set.of(Element.STORM), Set.of(), Set.of(Element.TIDE)));
        COUNTERS.put("storm_titan", new Counter(Set.of(Element.TIDE), Set.of(), Set.of(Element.STORM)));
        COUNTERS.put("magma_titan", new Counter(Set.of(Element.FROST), Set.of(), Set.of(Element.MAGMA)));
        COUNTERS.put("sentinel_construct", new Counter(Set.of(Element.STORM), Set.of(), Set.of()));
        COUNTERS.put("ender_colossus", new Counter(Set.of(Element.STORM), Set.of(), Set.of()));
        COUNTERS.put("astral_seraph", new Counter(Set.of(), Set.of(SetId.IMPERIAL), Set.of()));
        COUNTERS.put("nebula_leviathan", new Counter(Set.of(), Set.of(SetId.IMPERIAL), Set.of()));
        COUNTERS.put("sun_herald", new Counter(Set.of(), Set.of(SetId.IMPERIAL), Set.of()));
        COUNTERS.put("void_sovereign", new Counter(Set.of(), Set.of(SetId.STELLAR), Set.of()));
    }

    static double cfg(ModConfigSpec.DoubleValue v) {
        try {
            return v.get();
        } catch (IllegalStateException notLoaded) {
            return v.getDefault();
        }
    }

    public static float weakness() {
        return (float) cfg(ModConfig.WEAKNESS_MULT);
    }

    public static float resistance() {
        return (float) cfg(ModConfig.RESISTANCE_MULT);
    }

    /**
     * The main-hand weapon of a player's own melee hit (not projectiles, thorns or magic), else empty; empty too for a punch
     * with a bow or crossbow of ours, whose element and abilities are its arrows'.
     */
    public static ItemStack meleeWeapon(DamageSource src) {
        if (!(src.getEntity() instanceof Player p) || src.getDirectEntity() != p || !src.is(DamageTypes.PLAYER_ATTACK)) return ItemStack.EMPTY;
        ItemStack held = p.getMainHandItem();
        CelestialWeapon w = CelestialWeapon.of(held);
        return w != null && w.kind().ranged() ? ItemStack.EMPTY : held;
    }

    /**
     * The weapon a hit counts for: the bow or crossbow a {@link Shot} came from, whichever hand held it and whatever its
     * shooter holds by now, or the {@link #meleeWeapon}. Empty for everything else, a vanilla bow's arrow too.
     */
    public static ItemStack weapon(DamageSource src) {
        return Shot.of(src) != null ? Shot.weapon((AbstractArrow) src.getDirectEntity()) : meleeWeapon(src);
    }

    /** Weakness, resistance and the Ascendant bonus of a weapon against a mod boss (1 if none applies). */
    public static float multiplier(String bossPath, ItemStack weapon) {
        CelestialWeapon w = CelestialWeapon.of(weapon);
        if (w == null) return 1f;
        if (w.set() == SetId.ASCENDANT) return ASCENDANT_BONUS;
        Counter c = COUNTERS.get(bossPath);
        if (c == null) return 1f;
        float m = 1f;
        Element el = CelestialWeapon.element(weapon);
        if (el != null && c.weakElements().contains(el)) m *= weakness();
        if (c.weakTiers().contains(w.set())) m *= weakness();
        if (el != null && c.resists().contains(el)) m *= resistance();
        return m;
    }

    /**
     * Everything that scales a hit on a mod boss before the 8% cap: on a hit of a player's {@link #weapon} (melee, or an arrow
     * of ours) weakness/resistance/Ascendant, Celestial Oil and Stage Breaker; on any hit of a player near a wearer (melee, projectile or magic) the Ascendant set's
     * Crown (abyss.AscendantAbilities.crownFactor). Not a build's bonus: that one counts after the armor
     * ({@link CelestialBoss#finalDamage}). 1 for damage that bypasses invulnerability.
     */
    public static float bossHit(CelestialBoss boss, DamageSource src) {
        if (src.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return 1f;
        // An Ascendant set's Crown: another player near its wearer hits harder, any hit, still under the cap.
        float crown = AscendantAbilities.crownFactor(src);
        ItemStack weapon = weapon(src);
        if (weapon.isEmpty()) return crown;
        float m = multiplier(boss.bossId().getPath(), weapon);
        if (Consumables.oiled(weapon, boss.level().getGameTime())) m *= OIL_BONUS;
        m *= Enchants.stageBreaker(boss, weapon);
        return m * crown;
    }

    /** The Ender Dragon and the Wither (and other tagged bosses): Celestial Oil and the Ascendant bonus. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void otherBosses(LivingIncomingDamageEvent e) {
        LivingEntity target = e.getEntity();
        if (target instanceof CelestialBoss || !target.getType().is(Weapons.BOSSES)) return;
        ItemStack weapon = weapon(e.getSource());
        if (weapon.isEmpty()) return;
        float m = 1f;
        CelestialWeapon w = CelestialWeapon.of(weapon);
        if (w != null && w.set() == SetId.ASCENDANT) m *= ASCENDANT_BONUS;
        if (Consumables.oiled(weapon, target.level().getGameTime())) m *= OIL_BONUS;
        if (m != 1f) e.setAmount(e.getAmount() * m);
    }

    // ------------------------------------------------------------------ display

    /** Boss ids (paths) this weapon is strong against, in ladder order. */
    public static List<String> strongAgainst(ItemStack weapon) {
        List<String> out = new ArrayList<>();
        CelestialWeapon w = CelestialWeapon.of(weapon);
        if (w == null || w.set() == SetId.ASCENDANT) return out;
        Element el = CelestialWeapon.element(weapon);
        COUNTERS.forEach((boss, c) -> {
            if ((el != null && c.weakElements().contains(el)) || c.weakTiers().contains(w.set())) out.add(boss);
        });
        return out;
    }

    /** Boss ids (paths) that resist this weapon. */
    public static List<String> resistedBy(ItemStack weapon) {
        List<String> out = new ArrayList<>();
        Element el = CelestialWeapon.element(weapon);
        if (el == null) return out;
        COUNTERS.forEach((boss, c) -> {
            if (c.resists().contains(el)) out.add(boss);
        });
        return out;
    }

    public static ResourceLocation bossId(String path) {
        return ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, path);
    }
}

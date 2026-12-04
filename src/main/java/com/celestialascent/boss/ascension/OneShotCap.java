package com.celestialascent.boss.ascension;

import com.celestialascent.CelestialAscent;
import com.celestialascent.abyss.Abyss;
import com.celestialascent.abyss.VoidWraith;
import com.celestialascent.boss.BossMinion;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.difficulty.BossReference;
import com.celestialascent.boss.difficulty.GearScore;
import com.celestialascent.titans.TideTitan;
import com.celestialascent.titans.Titans;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * No one-shot (B2a spec §1): on no combination of tier and preset may a single boss hit kill a player in the boss's
 * reference armor (its {@link BossReference} row) at full health. Each hit that goes through the boss's damage path (the
 * boss, its adds, its projectiles, its hazards) is capped before armor so that, after that armor, it takes at most
 * {@link #SHARE} of the row's full health: 16 of 20. The cap is the same at every tier; R1 to R3 hold at tier I, and the
 * tiers scale every hit evenly up to it. The listener ({@link #cap}) applies it on the victim's side, so every path is
 * covered by the one place.
 */
@EventBusSubscriber(modid = CelestialAscent.MODID)
public final class OneShotCap {
    private OneShotCap() {}

    /** The most a single hit may take after the reference armor, as a share of the reference's full health. */
    public static final double SHARE = 0.8;

    /** Each row's cap, worked out once (the rows are constants; keyed by the whole row, so a changed row is a new key). */
    private static final Map<BossReference.Row, Double> CAPS = new ConcurrentHashMap<>();

    /** The most a single hit may take after the row's gear: {@link #SHARE} of its max health. */
    public static double limit(BossReference.Row row) {
        return SHARE * row.maxHealth();
    }

    /**
     * What a hit of {@code hit} (after the world's difficulty, before armor) takes from a player in the row's gear: its
     * armor, toughness and enchantment protection as {@code LivingEntity.actuallyHurt} applies them
     * ({@link GearScore#afterArmorAndProtection}).
     */
    public static double afterReferenceArmor(BossReference.Row row, double hit) {
        return GearScore.afterArmorAndProtection(hit, row.armorPoints(), row.toughness(), row.protectionPoints());
    }

    /**
     * The largest hit before armor that the row's gear takes down to at most {@link #limit}: a bisection, as the armor
     * formula is non-decreasing in the hit (its effective armor only falls as the hit grows).
     */
    public static double preArmorCap(BossReference.Row row) {
        double limit = limit(row), lo = 0, hi = 1;
        while (afterReferenceArmor(row, hi) <= limit && hi < 1e6) hi *= 2;
        for (int i = 0; i < 100; i++) {
            double mid = (lo + hi) / 2;
            if (afterReferenceArmor(row, mid) <= limit) lo = mid;
            else hi = mid;
        }
        return lo;
    }

    /** {@link #preArmorCap}, worked out once per row. */
    public static double capOf(BossReference.Row row) {
        return CAPS.computeIfAbsent(row, OneShotCap::preArmorCap);
    }

    /**
     * Caps a boss's hit on its victim (any living victim, a player's pet too: the cap is the boss's row's, not the victim's)
     * before armor, after the world's difficulty ({@code Player.hurt} scaled it already): at priority LOW, after the
     * listeners that cut a hit or scale it (Steadfast, Starward, armor abilities; the Tide Titan's trident factor at
     * HIGHEST), before the attack survey's recorder (LOWEST). Damage that bypasses invulnerability (the void, /kill, also
     * with a boss named as its cause) is never capped. Server side.
     */
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void cap(LivingIncomingDamageEvent e) {
        if (e.getEntity().level().isClientSide()) return;
        if (e.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return;
        BossReference.Row row = rowOf(e.getSource());
        if (row == null) return;
        float cap = (float) capOf(row);
        if (e.getAmount() > cap) e.setAmount(cap);
    }

    /**
     * The reference row of the boss a hit belongs to, or null for a hit of no boss: the source's entity (a projectile's
     * owner, a hazard's boss) is a boss, a minion (its boss, or while that is not loaded its boss's type), a Sovereign's
     * wraith, or a Tide Titan's marked trident whose titan is gone (vanilla then makes the trident itself the attacker;
     * its hit still goes through the Tide Titan type's tuning, {@link TideTitan.Tridents}).
     */
    public static @Nullable BossReference.Row rowOf(DamageSource src) {
        String path = bossPath(src.getEntity());
        return path == null ? null : BossReference.row(path);
    }

    private static @Nullable String bossPath(@Nullable Entity by) {
        if (by instanceof CelestialBoss b) return b.bossId().getPath();
        if (by instanceof BossMinion m) {
            CelestialBoss b = m.boss();
            return b != null ? b.bossId().getPath() : m.bossType();
        }
        if (by instanceof VoidWraith w && w.fightsForBoss()) return Abyss.VOID_SOVEREIGN.getId().getPath();
        if (TideTitan.isTitanTrident(by)) return Titans.TIDE_TITAN.getId().getPath();
        return null;
    }
}

package com.celestialascent.boss.ascension;

import com.celestialascent.CelestialAscent;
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
 * {@link #SHARE} of a full health without set bonuses ({@link #limit}): 16 of 20. The cap is the same at every tier; R1 to R3 hold at tier I, and the
 * tiers scale every hit evenly up to it. The listener ({@link #cap}) applies it on the victim's side, so every path is
 * covered by the one place. It comes first among the hit's changes (priority HIGH; only the Tide Titan's trident factor,
 * at HIGHEST, scales the hit before it, so that factor is capped too): the player's defences (Steadfast, Starward, the
 * stage ward, the armor abilities) then cut the capped hit, so they still count at tier V. A backstop at LOWEST ({@link #capBackstop})
 * caps the hit again in case another mod raised it after the cap.
 */
@EventBusSubscriber(modid = CelestialAscent.MODID)
public final class OneShotCap {
    private OneShotCap() {}

    /** The most a single hit may take after the reference armor, as a share of a full health without set bonuses ({@link #limit}). */
    public static final double SHARE = 0.8;

    /** Each row's cap, worked out once (the rows are constants; keyed by the whole row, so a changed row is a new key). */
    private static final Map<BossReference.Row, Double> CAPS = new ConcurrentHashMap<>();

    /**
     * The most a single hit may take after the row's gear: {@link #SHARE} of a full health without set bonuses
     * ({@link BossReference#BASE_HEALTH}), 16 for every row (B2a spec §1: 8 hearts, as the Codex says). The ten rows of B2a
     * have exactly that health; the First Ascendant's reference set adds 24 (the full set's 20, B3a, and its 2-piece's 4),
     * which the cap does not follow.
     */
    public static double limit(BossReference.Row row) {
        return SHARE * BossReference.BASE_HEALTH;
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
     * Caps a boss's hit on its victim (any living victim but a boss, a player's pet too: the cap is the boss's row's, not
     * the victim's) before armor, after the world's difficulty ({@code Player.hurt} scaled it already). At priority HIGH
     * it is the first of the hit's changes, after only the Tide Titan's trident factor (HIGHEST), which it thus caps:
     * the player's defences at NORMAL (Steadfast's cut of an ultimate, Starward, the stage ward, the armor abilities)
     * then cut the capped hit, so a defence still counts where the cap bites (tier V under Finale) instead of being wiped
     * out by it. The attack survey's recorder (LOWEST) records the capped, cut hit. See {@link #rowToCap} for the hits it
     * leaves alone.
     */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void cap(LivingIncomingDamageEvent e) {
        BossReference.Row row = rowToCap(e);
        if (row == null) return;
        float cap = (float) capOf(row);
        if (e.getAmount() > cap) e.setAmount(cap);
    }

    /**
     * The backstop: caps the hit again, to the same {@link #capOf}, at priority LOWEST. With this mod alone it never
     * changes anything, since after {@link #cap} every listener of this mod only cuts a boss's hit on its victim. It bites
     * only when another mod raised the hit after the cap. Same hits as {@link #cap} ({@link #rowToCap}). Its order against
     * the attack survey's recorder, also at LOWEST, does not matter: nothing raises the hit in the survey.
     */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void capBackstop(LivingIncomingDamageEvent e) {
        BossReference.Row row = rowToCap(e);
        if (row == null) return;
        float cap = (float) capOf(row);
        if (e.getAmount() > cap) e.setAmount(cap);
    }

    /**
     * The row whose cap the hit gets, or null for a hit left alone: on the client; on a boss as the victim (the cap keeps
     * a player from a one-shot, it never touches a boss's health; allies refuse each other's hits anyway); damage that
     * bypasses invulnerability (the void, /kill, also with a boss named as its cause); a hit of no boss ({@link #rowOf}).
     */
    private static @Nullable BossReference.Row rowToCap(LivingIncomingDamageEvent e) {
        if (e.getEntity().level().isClientSide()) return null;
        if (e.getEntity() instanceof CelestialBoss) return null;
        if (e.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return null;
        return rowOf(e.getSource());
    }

    /**
     * The reference row of the boss a hit belongs to, or null for a hit of no boss: the source's entity (a projectile's
     * owner, a hazard's boss) is a boss, a minion (its boss, or while that is not loaded its boss's type), a boss's wraith
     * (its owner's row: a Sovereign's, or the First Ascendant's Void echo's), or a Tide Titan's marked trident whose titan
     * is gone (vanilla then makes the trident itself the attacker; its hit still goes through the Tide Titan type's tuning,
     * {@link TideTitan.Tridents}).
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
        if (by instanceof VoidWraith w && w.fightsForBoss()) return w.ownerPath();
        if (TideTitan.isTitanTrident(by)) return Titans.TIDE_TITAN.getId().getPath();
        return null;
    }
}

package com.celestialascent.boss.difficulty;

import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.ascension.AscensionTier;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The text of {@code /celestialascent boss info} (B1 spec §3): plain English for operators, except the Ascension tier's
 * line (B2a), which names the tier as players read it ("Tier IV · Besieging") in the reader's language.
 */
public final class BossInfo {
    private BossInfo() {}

    public static List<Component> lines(CelestialBoss boss) {
        List<String> out = new ArrayList<>();
        BossTuning t = boss.tuning();
        out.add(String.format(Locale.ROOT, "%s at %d %d %d", boss.bossId(), boss.getBlockX(), boss.getBlockY(), boss.getBlockZ()));
        if (boss.minorBoss()) {
            out.add("minor boss: no safety net, no gear scaling");
            out.add(String.format(Locale.ROOT, "preset: %s | damage factor x%.2f", t.preset().id, boss.damageFactor()));
            return withTier(out, out.size(), boss);
        }
        out.add(String.format(Locale.ROOT, "preset: %s | health x%.2f, damage x%.2f, attack pace x%.2f",
                t.preset().id, t.health(), t.damage(), t.attackPace()));
        int tierAt = out.size();
        out.add(String.format(Locale.ROOT, "gear scaling %.2f, min fight %.0f%%, reference gear x%.2f, +%.0f%% health per added player",
                t.gearScaling(), t.minFightShare() * 100, t.referenceGear(), t.perPlayer() * 100));
        GearScaling.Multipliers m = boss.gearMultipliers();
        out.add(String.format(Locale.ROOT, "max health %.1f (effective %.1f), damage factor x%.2f | gear: health x%.2f, damage x%.2f",
                boss.getMaxHealth(), boss.effectiveMaxHealth(), boss.damageFactor(), m.health(), m.damage()));
        BossReference.Row row = BossReference.row(boss.bossId().getPath());
        if (row != null) {
            double hit = GearScore.difficultyHit(boss, row.typicalHit() * t.damage());
            double ref = t.referenceGear();
            boolean any = false;
            for (Player p : boss.participants()) {
                any = true;
                if (p.isCreative()) {
                    out.add(String.format(Locale.ROOT, "player %s: creative, not scored", p.getScoreboardName()));
                    continue;
                }
                GearScaling.Ratios r = boss.gearRatios(p); // before the reference gear, as the scaling takes it
                GearScaling.Ratios best = boss.gearBest(p.getUUID());
                out.add(String.format(Locale.ROOT, "player %s: offense %.1f (x%s of the boss's reference), defense %.1f (x%s)",
                        p.getScoreboardName(), GearScore.offense(p, boss), r == null ? "?" : String.format(Locale.ROOT, "%.2f", r.offense()),
                        GearScore.defense(p, boss, hit), r == null ? "?" : String.format(Locale.ROOT, "%.2f", r.defense())));
                if (ref != 1.0 && r != null) {
                    out.add(String.format(Locale.ROOT, "    against its reference gear x%.2f: offense x%.2f, defense x%.2f (counted as at least x1 in the mean)",
                            ref, r.offense() / ref, r.defense() / ref));
                }
                out.add(best == null ? "    best this fight: not seen" : String.format(Locale.ROOT,
                        "    best this fight (before reference gear): offense x%.2f, defense x%.2f", best.offense(), best.defense()));
            }
            if (!any) out.add("no players near");
        }
        double share = boss.paceWindowShare();
        out.add(Double.isInfinite(share) ? "safety net: off"
                : String.format(Locale.ROOT, "safety net: lost %.1f%% of max health in the last %d ticks; it lets through %.1f%% per window, %.1f%% left now (min fight %d of target %d ticks)",
                        boss.paceLost() * 100, FightPace.WINDOW, share * 100, Math.max(0, share - boss.paceLost()) * 100,
                        boss.minFightTicks(), row == null ? 0 : row.targetTicks()));
        return withTier(out, tierAt, boss);
    }

    /** The plain lines, with the tier's line at {@code at}: right after the preset line. */
    private static List<Component> withTier(List<String> out, int at, CelestialBoss boss) {
        List<Component> lines = new ArrayList<>();
        for (String line : out) lines.add(Component.literal(line));
        lines.add(at, tierLine(boss));
        return lines;
    }

    /**
     * The tier that acts, with its name ("ascension: Tier IV · Besieging"; the preset line's values carry it). While tiers
     * are off ({@code ascension.enabled}) the boss fights at tier I but keeps its own: then both.
     */
    static Component tierLine(CelestialBoss boss) {
        AscensionTier active = boss.activeTier(), set = boss.ascensionTier();
        return active == set ? Component.translatable("message.celestialascent.boss_info_tier", active.title())
                : Component.translatable("message.celestialascent.boss_info_tier_off", active.title(), set.title());
    }
}

package com.celestialascent.test;

import com.celestialascent.abyss.VoidSovereign;
import com.celestialascent.abyss.VoidWraith;
import com.celestialascent.armor.ArmorSets;
import com.celestialascent.armor.ArmorStages;
import com.celestialascent.boss.BossMinion;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.boss.difficulty.BossTuning;
import com.celestialascent.boss.difficulty.Preset;
import com.celestialascent.empire.EnderColossus;
import com.celestialascent.empire.HealingCrystal;
import com.celestialascent.empire.SentinelConstruct;
import com.celestialascent.stars.AstralSeraph;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The 2.0 side of the fight bench: the intro skipped, a preset through {@code retune}, scenes as the time the boss can't be
 * hurt, the chores a group does in a real fight, and what the bench reads of B1 (the safety net, staggers, the gear
 * scaling). Everything {@link BossBench}, {@link BenchGear}, {@link BenchTests} and {@code BossReference} need that 1.1.0
 * lacks or has otherwise is here: Task 22 swaps this file for the 1.1.0 one in the old code, the rest compiles there as it is.
 */
final class BenchCompat {
    private BenchCompat() {}

    static final String VERSION = "2.0";

    static List<String> presets() {
        return List.of("relaxed", "standard", "finale");
    }

    /** The tier bench's presets (B2a): {@code "standard_t2"} to {@code "standard_t5"}, Standard at that tier ({@link #prepare}). */
    static final String TIER_MARK = "_t";
    /** A tier preset's whole name: a preset, then {@link #TIER_MARK} and the tier's digit (2 to 5) at its end. */
    private static final Pattern TIER_PRESET = Pattern.compile("(.+)" + Pattern.quote(TIER_MARK) + "([2-5])");

    static String tierPreset(AscensionTier t) {
        return "standard" + TIER_MARK + t.number;
    }

    /**
     * The tier of a tier preset ({@link #tierPreset}), or null for any other name. The whole name must match, so a preset
     * whose name only contains {@link #TIER_MARK} ("hard_tough", say) stays a plain preset: nothing is parsed mid-fight.
     */
    static AscensionTier tierOf(String preset) {
        Matcher m = TIER_PRESET.matcher(preset);
        return m.matches() ? AscensionTier.of(Integer.parseInt(m.group(2))) : null;
    }

    /**
     * After the attackers stand: no intro, and the preset, which rescales at once (players and their gear). Only this boss
     * gets the bench's preset: the Ender Colossus's guards are bosses of their own type and take their tuning from the
     * config (preset and the sentinel_construct section), as in a real fight. A tier preset ({@link #tierPreset}, B2a)
     * also puts the boss at its tier and every attacker's evolving gear at the stage a player realistically has there
     * ({@link AscensionBenchTests#gearStage}); the stages stay out of the gear score, so the boss's gear scaling stays x1.
     */
    static void prepare(CelestialBoss boss, String preset) {
        boss.skipIntro();
        AscensionTier tier = tierOf(preset);
        if (tier != null) {
            int stage = AscensionBenchTests.gearStage(tier);
            for (Player p : boss.participants()) if (p instanceof ServerPlayer sp) stageGear(sp, stage);
            boss.setAscensionTier(tier);
            preset = preset.substring(0, preset.lastIndexOf(TIER_MARK)); // the name ends in the mark and one digit
        }
        boss.retune(BossTuning.forPreset(Preset.byName(preset)));
    }

    /**
     * A bench attacker's worn and hotbar items that evolve, at an evolution stage through the real STAGE component (whose
     * bonuses ArmorStages and Weapons add as the item's modifiers), and its equipment applied again. The hotbar is staged
     * too, but only what is worn or held (the selected slot and the off-hand) carries its modifiers: a weapon's stage
     * damage counts in the main hand, an armor piece's bonuses where it is worn.
     */
    static void stageGear(ServerPlayer p, int stage) {
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            ItemStack s = p.getItemBySlot(slot);
            if (ArmorStages.evolves(s)) s.set(ArmorStages.STAGE.get(), stage);
        }
        for (int i = 0; i < 9; i++) {
            ItemStack s = p.getInventory().getItem(i);
            if (ArmorStages.evolves(s)) s.set(ArmorStages.STAGE.get(), stage);
        }
        BenchGear.applyEquipment(p);
    }

    static boolean canBeHurt(CelestialBoss boss) {
        return !boss.inScene() && !boss.isDeadOrDying();
    }

    /** The fight's ground beyond the floor: a failed neighbour's cleanup leaves it alone, the bench's own failure sweeps it. */
    static void holdGround(GameTestHelper h, AABB area) {
        FailedTestCleanup.holdGround(h, area);
    }

    /** A full armor set's bonuses on, every other set's off, as ArmorSets' player tick does ({@link BenchGear#applyEquipment}). */
    static void syncBonuses(ServerPlayer p) {
        ArmorSets.syncBonuses(p);
    }

    /** Star crystals standing (the Seraph's pillars and choir), by "boss uuid/kind/position": the bench tick each was first seen. */
    private static final Map<String, Integer> CRYSTAL_SEEN = new HashMap<>();

    /**
     * What a group deals with in a real fight, {@link BossBench#REACTION} ticks after it appears: the boss's minions die
     * (the Sentinel's shield drones and the Colossus's Riftlings among them), and so do the Void Sovereign's wraiths, the
     * Ender Colossus's healing crystals shatter, the Astral Seraph's pillar crystals (its ward) and choir crystals (they
     * heal it) break. The Colossus's guards are adds the attackers leave alone (they hit the boss only).
     */
    static void chores(CelestialBoss boss, int tick) {
        ServerLevel level = (ServerLevel) boss.level();
        for (BossMinion m : boss.minions()) if (m.tickCount >= BossBench.REACTION) m.kill();
        if (boss instanceof VoidSovereign v) {
            for (VoidWraith w : v.wraiths()) if (w.tickCount >= BossBench.REACTION) w.kill();
        }
        if (boss instanceof EnderColossus c) {
            for (HealingCrystal crystal : c.healingCrystals()) if (crystal.tickCount >= BossBench.REACTION) crystal.shatter();
        }
        if (boss instanceof AstralSeraph s) {
            List<BlockPos> pillars = new ArrayList<>();
            for (int k = 0; k < AstralSeraph.PILLARS; k++) {
                BlockPos crystal = s.pillarCrystal(k);
                if (crystal != null) pillars.add(crystal);
            }
            breakCrystals(level, s.getStringUUID() + "/pillar/", pillars, tick);
            breakCrystals(level, s.getStringUUID() + "/choir/", s.choirCrystals(), tick);
        }
    }

    /** Breaks each standing crystal {@link BossBench#REACTION} ticks after it was first seen; forgets those gone. */
    private static void breakCrystals(ServerLevel level, String owner, List<BlockPos> standing, int tick) {
        Set<String> now = new HashSet<>();
        for (BlockPos c : standing) {
            String key = owner + c.asLong();
            now.add(key);
            int seen = CRYSTAL_SEEN.computeIfAbsent(key, x -> tick);
            if (tick - seen >= BossBench.REACTION) level.destroyBlock(c, false);
        }
        CRYSTAL_SEEN.keySet().removeIf(k -> k.startsWith(owner) && !now.contains(k));
    }

    /** Forgets what {@link #chores} noted of this boss (the fight is over). */
    static void done(CelestialBoss boss) {
        String id = boss.getStringUUID() + "/";
        CRYSTAL_SEEN.keySet().removeIf(k -> k.startsWith(id));
    }

    /** Adds alive now: its minions, the Void Sovereign's wraiths and, for the Ender Colossus, its guards (minor bosses). */
    static int adds(CelestialBoss boss) {
        AABB around = boss.getBoundingBox().inflate(64);
        int guards = boss.level().getEntitiesOfClass(SentinelConstruct.class, around, g -> g != boss && g.minorBoss() && g.isAlive()).size();
        int wraiths = boss instanceof VoidSovereign v ? v.wraiths().size() : 0;
        return boss.minionCount() + guards + wraiths;
    }

    /** Whether the boss is staggered (exhausted) now. */
    static boolean staggered(CelestialBoss boss) {
        return boss.isStaggered();
    }

    /** What the safety net has held back so far, in shares of the boss's max health. */
    static double netHeld(CelestialBoss boss) {
        return boss.netHeld();
    }

    /** How often the safety net's shimmer showed (at most once every 10 ticks). */
    static int shimmers(CelestialBoss boss) {
        return boss.absorbShimmers();
    }

    /** The gear scaling's health multiplier now (x1 at reference gear: the attackers' ratios are 1). */
    static double gearHealth(CelestialBoss boss) {
        return boss.gearMultipliers().health();
    }

    /** The gear scaling's damage multiplier now. */
    static double gearDamage(CelestialBoss boss) {
        return boss.gearMultipliers().damage();
    }
}

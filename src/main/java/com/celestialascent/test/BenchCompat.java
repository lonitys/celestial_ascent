package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.abyss.VoidSovereign;
import com.celestialascent.abyss.VoidWraith;
import com.celestialascent.armor.ArmorSets;
import com.celestialascent.armor.ArmorStages;
import com.celestialascent.ascendant.FirstAscendant;
import com.celestialascent.boss.BossMinion;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.boss.difficulty.BossReference;
import com.celestialascent.boss.difficulty.BossTuning;
import com.celestialascent.boss.difficulty.Preset;
import com.celestialascent.empire.EnderColossus;
import com.celestialascent.empire.HealingCrystal;
import com.celestialascent.empire.SentinelConstruct;
import com.celestialascent.evolution.perk.PerkKind;
import com.celestialascent.evolution.perk.PerkOption;
import com.celestialascent.evolution.perk.Perks;
import com.celestialascent.evolution.socket.Sockets;
import com.celestialascent.stars.AstralSeraph;
import com.celestialascent.titans.Element;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The 2.0 side of the fight bench: the intro skipped, a preset through {@code retune}, scenes as the time the boss can't be
 * hurt, the chores a group does in a real fight, and what the bench reads of B1 (the safety net, staggers, the gear
 * scaling). Everything {@link BossBench}, {@link BenchGear}, {@link BenchTests} and {@code BossReference} need that 1.1.0
 * lacks or has otherwise is here: the bench's 1.1.0 copy swaps this file for its own in the old code, the rest compiles there as it is
 * (its copy answers {@link #side} with null: no boss of 1.1.0 has targets besides itself). The tier bench's reference
 * build of C2 ({@link #buildPreset}, {@link #buildGear}) lives here too, so those four files stay free of perks and sockets.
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

    /** The mark of the tier bench's reference build (C2): a tier preset, then this ({@link #buildPreset}). */
    static final String BUILD_MARK = "_build";

    /** Standard at a tier with gear at its stage and the reference build on it ({@link #buildGear}): {@code "standard_t5_build"}. */
    static String buildPreset(AscensionTier t) {
        return tierPreset(t) + BUILD_MARK;
    }

    /** Whether a preset asks for the reference build: a whole tier preset, then {@link #BUILD_MARK}. */
    static boolean isBuild(String preset) {
        return preset.endsWith(BUILD_MARK) && tierOf(withoutBuild(preset)) != null;
    }

    /** The preset without its build mark (any other name as it is). */
    static String withoutBuild(String preset) {
        return preset.endsWith(BUILD_MARK) ? preset.substring(0, preset.length() - BUILD_MARK.length()) : preset;
    }

    /**
     * After the attackers stand: no intro, and the preset, which rescales at once (players and their gear). Only this boss
     * gets the bench's preset: the Ender Colossus's guards are bosses of their own type and take their tuning from the
     * config (preset and the sentinel_construct section), as in a real fight. A tier preset ({@link #tierPreset}, B2a)
     * also puts the boss at its tier and every attacker's evolving gear at the stage a player realistically has there
     * ({@link AscensionBenchTests#gearStage}); a titan's row first changes into Titan gear of a neutral element
     * ({@link #titanGear}, C1). The stages stay out of the gear score, so they leave the boss's gear scaling as it is; the
     * Titan gear itself is scored as any gear (a titan sword over a row's netherite raises the boss's health a little).
     * The build preset ({@link #buildPreset}, C2) then puts the reference build on that gear ({@link #buildGear}), which
     * the gear score leaves out as well.
     */
    static void prepare(CelestialBoss boss, String preset) {
        boss.skipIntro();
        boolean build = isBuild(preset);
        if (build) preset = withoutBuild(preset);
        AscensionTier tier = tierOf(preset);
        if (tier != null) {
            int stage = AscensionBenchTests.gearStage(tier);
            String path = boss.bossId().getPath();
            Element neutral = neutralElement(path);
            for (Player p : boss.participants()) {
                if (!(p instanceof ServerPlayer sp)) continue;
                if (neutral != null) titanGear(sp, BossReference.row(path), neutral);
                stageGear(sp, stage);
                if (build) buildGear(sp, buildSplitter(path));
            }
            boss.setAscensionTier(tier);
            preset = preset.substring(0, preset.lastIndexOf(TIER_MARK)); // the name ends in the mark and one digit
        }
        boss.retune(BossTuning.forPreset(Preset.byName(preset)));
    }

    /**
     * A titan's element neutral for it (neither its weakness nor its resistance, BossCounters.COUNTERS): the element its row
     * fights in on Titan gear from tier II (C1 amendment 3); null for a boss that is no titan.
     */
    static Element neutralElement(String boss) {
        return switch (boss) {
            case "frost_titan", "magma_titan" -> Element.TIDE;
            case "tide_titan", "storm_titan" -> Element.FROST;
            default -> null;
        };
    }

    /**
     * A titan row's gear from tier II on (C1 amendment 3): the Titan set and a titan sword and battleaxe, all of the neutral
     * element, with the row's Sharpness and Protection (the gear its own drops build); the stage comes after
     * ({@link #stageGear}). The row handed to {@link BenchGear#equip} keeps the reference row's numbers (offense, armor,
     * toughness, health, typical hit, target: a netherite row's, for the Frost and Tide Titans) while its gear is Titan:
     * equip reads only the gear, its Sharpness and its Protection, and the boss's gear scaling and target still read the
     * reference row itself.
     */
    static void titanGear(ServerPlayer p, BossReference.Row row, Element element) {
        List<BossReference.Gear> weapons = List.of(new BossReference.Gear("celestialascent:titan_sword", element),
                new BossReference.Gear("celestialascent:titan_battleaxe", element));
        List<BossReference.Gear> armor = new ArrayList<>();
        for (String piece : List.of("helmet", "chestplate", "leggings", "boots")) armor.add(new BossReference.Gear("celestialascent:titan_" + piece, element));
        BenchGear.equip(p, new BossReference.Row(row.boss(), weapons, row.sharpness(), armor, row.protection(), row.offense(), row.armorPoints(),
                row.toughness(), row.protectionPoints(), row.maxHealth(), row.typicalHit(), row.targetTicks()));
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

    /**
     * The splitter of a row's reference build (C2, decision K.2): the Frost and Magma Titans' rows (tide gear) the Tide
     * Titan's, the Tide and Storm Titans' (frost gear) and the Sentinel Construct's and Ender Colossus's (Titan gear,
     * frost weapons) the Frost Titan's, the Imperial rows' (Seraph, Leviathan, Herald) the Sentinel Construct's, the Void
     * Sovereign's (Stellar) the Astral Seraph's, the First Ascendant's his own.
     */
    static ResourceLocation buildSplitter(String boss) {
        String splitter = switch (boss) {
            case "frost_titan", "magma_titan" -> "tide_titan";
            case "tide_titan", "storm_titan", "sentinel_construct", "ender_colossus" -> "frost_titan";
            case "astral_seraph", "nebula_leviathan", "sun_herald" -> "sentinel_construct";
            case "void_sovereign" -> "astral_seraph";
            case "first_ascendant" -> "first_ascendant";
            default -> throw new IllegalArgumentException("no bench row for " + boss);
        };
        return Sockets.id(splitter);
    }

    /**
     * C2's reference build on a tier attacker (decision K.2), after its stage ({@link #stageGear}): every evolving piece it
     * wears and the weapon it holds (the row's sword, hotbar slot 0) get the A perk of every stage they have reached (II to
     * their stage) and {@code splitter}'s splitter in every socket their stage opens (1, 2, 3 at stages III, IV, V); the
     * rest of the hotbar (the battleaxe) stays without, since only the held weapon acts. Then the equipment again: the
     * build's item modifiers (item-kind ids), and its player modifiers with the set bonuses ({@link #syncBonuses},
     * player-kind ids).
     */
    static void buildGear(ServerPlayer p, ResourceLocation splitter) {
        List<ItemStack> pieces = new ArrayList<>();
        for (EquipmentSlot slot : List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET)) pieces.add(p.getItemBySlot(slot));
        pieces.add(p.getMainHandItem());
        for (ItemStack s : pieces) {
            if (!ArmorStages.evolves(s) || PerkKind.of(s) == null) continue;
            for (int stage = Perks.FIRST_STAGE; stage <= ArmorStages.stage(s); stage++) Perks.set(s, stage, PerkOption.A);
            for (int free = Sockets.free(s); free > 0; free--) Sockets.insert(s, splitter);
        }
        BenchGear.applyEquipment(p);
    }

    /**
     * Whether the bench may hit the boss now: not in a scene, not dying. The First Ascendant's break is a scene: no fight
     * tick. His Last Ascension brings two biases (B3b decision M), both toward a shorter fight than a real group's; its
     * charge of 160 ticks and blast of 14 come once every 900-tick cooldown, the first at 400 ascended ticks, so about 19 %
     * of his ascended time:
     * <ul>
     * <li><b>Reach.</b> The bench hits without a reach check, and its ring stands at his height (BossBench's
     * {@code place}): through the charge, 20 blocks above the central island, it lands what its ring can swing, as a
     * group of fliers would; a group on the islands reaches him there only with bows.</li>
     * <li><b>The seals.</b> While his seals stand, the attackers' swings go to them, not to him ({@link #side},
     * BenchSeals): a full-strength hit as soon as the weapon allows (10 ticks with his reference set) and the flight
     * between them, straight and at creative flight's speed. Those ticks are fight ticks, as a group spends them. A real
     * group, which misses, turns and climbs slower than it flies, takes longer at them.</li>
     * </ul>
     */
    static boolean canBeHurt(CelestialBoss boss) {
        return !boss.inScene() && !boss.isDeadOrDying();
    }

    /**
     * What a fight's attackers swing at before the boss ({@code BossBench.Fight.swing}): the First Ascendant's realm seals
     * while they stand and count ({@link BenchSeals}). Null for every other boss, whose fights swing at it alone, exactly
     * as before.
     */
    static Side side(CelestialBoss boss, List<ServerPlayer> attackers, String preset, int run) {
        return boss instanceof FirstAscendant k ? new BenchSeals(k, attackers, preset, run) : null;
    }

    /** A fight's targets besides its boss ({@link #side}). */
    interface Side {
        /**
         * This tick's swings: {@code tick} the fight's bench tick, {@code ready} each attacker's next swing tick (a swing
         * sets it to {@code tick + interval}). True if they went to the side's targets, so none goes to the boss this tick.
         */
        boolean swing(int tick, int[] ready, int interval);

        /** The fight is over, or its test is: what was measured is logged, once. */
        void done();
    }

    /** The bosses whose bench tests have sky access ({@link #benchTest}). */
    static final Set<String> SKY_ACCESS = Set.of("first_ascendant");

    /**
     * A bench test of one boss (a fight, a tier fight or a survey) on the bench's floor. The First Ascendant's has sky
     * access: his finale is the 9-block giant in flight, hovering above his target and rising 20 blocks for the Last
     * Ascension, and the template's barrier ceiling (11 up) would hold him. Every other boss's is built exactly as before,
     * without it.
     */
    static TestFunction benchTest(String name, String bossId, int timeoutTicks, Consumer<GameTestHelper> run) {
        String floor = CelestialAscent.MODID + ":" + CoreTests.FLOOR;
        if (!SKY_ACCESS.contains(bossId)) return new TestFunction(name, name, floor, timeoutTicks, 0, true, run);
        return new TestFunction(name, name, floor, Rotation.NONE, timeoutTicks, 0, true, false, 1, 1, true, run);
    }

    /** The fight's ground beyond the floor: a failed neighbour's cleanup leaves it alone, the bench's own failure sweeps it. */
    static void holdGround(GameTestHelper h, AABB area) {
        FailedTestCleanup.holdGround(h, area);
    }

    /**
     * A full armor set's bonuses on, every other set's off, as ArmorSets' player tick does ({@link BenchGear#applyEquipment});
     * with them a build's player modifiers (ArmorSets.syncBonuses runs Build.syncPlayer, under the player-kind ids
     * Build.playerModifierId: the capped armour powers' health and speed), so the attackers, which never tick, have them.
     */
    static void syncBonuses(ServerPlayer p) {
        ArmorSets.syncBonuses(p);
    }

    /** Star crystals standing (the Seraph's pillars and choir), by "boss uuid/kind/position": the bench tick each was first seen. */
    private static final Map<String, Integer> CRYSTAL_SEEN = new HashMap<>();

    /**
     * What a group deals with in a real fight, {@link BossBench#REACTION} ticks after it appears: the boss's minions die
     * (the Sentinel's shield drones and the Colossus's Riftlings among them), and so do the Void Sovereign's wraiths, the
     * Ender Colossus's healing crystals shatter, the Astral Seraph's pillar crystals (its ward) and choir crystals (they
     * heal it) break. The Colossus's guards are adds the attackers leave alone (they hit the boss only). The First
     * Ascendant's realm seals are no chore: the attackers' own swings break them ({@link #side}).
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

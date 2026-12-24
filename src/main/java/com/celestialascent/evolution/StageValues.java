package com.celestialascent.evolution;

import com.celestialascent.armor.SetId;
import net.minecraft.util.Mth;

import java.util.EnumMap;
import java.util.Map;

/**
 * What a stage adds, read from the STAGE component by the attribute handlers (armor.ArmorStages.attributes,
 * weapons.Weapons.attributes), never baked into a stack. Index = stage - 1; stage I adds nothing.
 */
public final class StageValues {
    private StageValues() {}

    /** Armour per piece. */
    private static final double[] ARMOR = {0, 1, 2, 3, 4};
    /** Armour toughness per piece. */
    private static final double[] TOUGHNESS = {0, 0.5, 1, 1.5, 2};
    /** Knockback resistance per piece. */
    private static final double[] KNOCKBACK = {0, 0, 0.05, 0.10, 0.15};
    /**
     * The stage ward per piece: the share of a player's incoming damage it takes off, summed over the worn pieces
     * (StageWard; a full set: 8 % at IV, 16 % at V). It exists because of the caps: vanilla caps armour at 30, toughness
     * at 20 and knockback resistance at 1, which every full set reaches by stage III (Stellar, Void and Ascendant at stage
     * I already), so the armour and toughness stages IV and V add (still counted below the caps, as in mixed sets) give a
     * full set nothing. The ward is no attribute and has no cap.
     */
    private static final double[] WARD = {0, 0, 0, 0.02, 0.04};
    /**
     * A sword's or battleaxe's attack damage, per weapon family (the tier it belongs to: titan, imperial, stellar, void,
     * ascendant). Stages I to III add the same in every family; IV and V may differ per family (the tier bench tunes them,
     * decision D.2), each family rising (III < IV < V, V at most {@link #WEAPON_DAMAGE_CAP}), and a later family's weapon
     * at stage V never dealing less than an earlier family's (its base damage plus this). The values: imperial +4 / +6,
     * which brings the Celestials' tier V fights to the bench's goal, stellar +4 / +5, so that a stellar weapon still deals
     * at least an imperial one, void +4 / +5, so that a void weapon at stage V deals more than both (a sword 17, a
     * battleaxe 19; no bench row fights with one), and the spec's +3 / +4 for titan and ascendant.
     */
    private static final Map<SetId, int[]> WEAPON_DAMAGE = new EnumMap<>(Map.of(
            SetId.TITAN, new int[]{0, 1, 2, 3, 4},
            SetId.IMPERIAL, new int[]{0, 1, 2, 4, 6},
            SetId.STELLAR, new int[]{0, 1, 2, 4, 5},
            SetId.VOID, new int[]{0, 1, 2, 4, 5},
            SetId.ASCENDANT, new int[]{0, 1, 2, 3, 4}));
    /** The most stage V may add to a weapon's damage (decision D.2's bound). */
    public static final int WEAPON_DAMAGE_CAP = 8;

    private static int i(int stage) {
        return Mth.clamp(stage, 1, Stages.MAX_STAGE) - 1;
    }

    public static double armor(int stage) {
        return ARMOR[i(stage)];
    }

    public static double toughness(int stage) {
        return TOUGHNESS[i(stage)];
    }

    public static double knockback(int stage) {
        return KNOCKBACK[i(stage)];
    }

    /** The share of incoming damage a piece at this stage takes off (0 below stage IV; {@link #WARD}). */
    public static double ward(int stage) {
        return WARD[i(stage)];
    }

    /** What each set stage leaves of a recast cooldown (the blink's, the dash's): a fifth less a stage (spec §2.3). */
    public static final double RECAST_FACTOR = 0.8;

    /**
     * A recast cooldown at a set stage: {@code base} at set stage I, times {@link #RECAST_FACTOR} for every stage above it,
     * rounded, never below {@code floor} (ticks). Set stage 0 (no full set) reads as I.
     */
    public static int recast(int base, int floor, int setStage) {
        return Math.max(floor, (int) Math.round(base * Math.pow(RECAST_FACTOR, Math.max(0, setStage - 1))));
    }

    /** What a stage adds to a sword's or battleaxe's attack damage in a weapon family (the weapon's tier, CelestialWeapon.set). */
    public static int weaponDamage(SetId family, int stage) {
        return WEAPON_DAMAGE.get(family)[i(stage)];
    }
}

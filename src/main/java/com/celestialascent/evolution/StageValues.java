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
     * A sword's or battleaxe's attack damage, per weapon family (the tier it belongs to: titan, imperial, stellar, void,
     * ascendant). Stages I to III add the same in every family; IV and V may differ per family (the tier bench tunes them,
     * decision D.2), each family rising (III < IV < V, V at most {@link #WEAPON_DAMAGE_CAP}), and a later family's weapon
     * at stage V never dealing less than an earlier family's (its base damage plus this).
     */
    private static final Map<SetId, int[]> WEAPON_DAMAGE = new EnumMap<>(Map.of(
            SetId.TITAN, new int[]{0, 1, 2, 3, 4},
            SetId.IMPERIAL, new int[]{0, 1, 2, 3, 4},
            SetId.STELLAR, new int[]{0, 1, 2, 3, 4},
            SetId.VOID, new int[]{0, 1, 2, 3, 4},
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

    /** What a stage adds to a sword's or battleaxe's attack damage in a weapon family (the weapon's tier, CelestialWeapon.set). */
    public static int weaponDamage(SetId family, int stage) {
        return WEAPON_DAMAGE.get(family)[i(stage)];
    }
}

package com.celestialascent.weapons;

import com.celestialascent.armor.ArmorTiers;
import com.celestialascent.armor.SetId;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Tier;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.block.Block;

import java.util.EnumMap;
import java.util.Map;

/**
 * Weapon and tool stats of one ladder tier (the spec's table). Mines what netherite mines; repaired with the
 * armor set's repair material (tag celestialascent:repairs/&lt;set&gt;).
 *
 * @param swordDamage total sword damage shown in the tooltip (battleaxe +2, multitool -2; an arrow's and a bolt's come from
 *                    it too: weapons.ranged.RangedValues)
 * @param durability  0 = unbreakable
 */
public record WeaponTier(SetId set, int swordDamage, float speed, int durability, int enchantability) implements Tier {
    public static final Map<SetId, WeaponTier> ALL = new EnumMap<>(SetId.class);

    static {
        ALL.put(SetId.TITAN, new WeaponTier(SetId.TITAN, 9, 10f, 2600, 18));
        ALL.put(SetId.IMPERIAL, new WeaponTier(SetId.IMPERIAL, 10, 11f, 3000, 20));
        ALL.put(SetId.STELLAR, new WeaponTier(SetId.STELLAR, 11, 12f, 3600, 25));
        ALL.put(SetId.VOID, new WeaponTier(SetId.VOID, 12, 13f, 4400, 25));
        ALL.put(SetId.ASCENDANT, new WeaponTier(SetId.ASCENDANT, 14, 15f, 0, 30));
    }

    public static WeaponTier of(SetId set) {
        return ALL.get(set);
    }

    /** Total damage of a melee kind of this tier at stage I; throws for a ranged kind (weapons.ranged.RangedValues has its damage). */
    public int damage(WeaponKind kind) {
        if (kind.ranged()) throw new IllegalArgumentException(kind.key + ": a ranged kind's damage is RangedValues'");
        return swordDamage + kind.damageOffset;
    }

    @Override
    public int getUses() {
        // Unbreakable items still need a positive max damage component; the Unbreakable component stops wear.
        return durability > 0 ? durability : 4400;
    }

    @Override
    public float getSpeed() {
        return speed;
    }

    @Override
    public float getAttackDamageBonus() {
        return 0; // attributes are built from the totals directly
    }

    @Override
    public TagKey<Block> getIncorrectBlocksForDrops() {
        return BlockTags.INCORRECT_FOR_NETHERITE_TOOL;
    }

    @Override
    public int getEnchantmentValue() {
        return enchantability;
    }

    @Override
    public Ingredient getRepairIngredient() {
        return Ingredient.of(ArmorTiers.repairTag(set));
    }
}

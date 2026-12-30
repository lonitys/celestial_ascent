package com.celestialascent.weapons;

import com.celestialascent.armor.SetId;
import com.celestialascent.titans.Element;
import com.celestialascent.titans.Titans;
import com.celestialascent.weapons.ranged.RangedValues;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.component.Unbreakable;
import org.jetbrains.annotations.Nullable;

/**
 * One of the 25 weapons and tools: a sword, battleaxe, multitool, bow or crossbow of a ladder tier. The five item
 * classes share their behaviour through these static helpers.
 */
public interface CelestialWeapon {
    SetId set();

    WeaponKind kind();

    @Nullable
    static CelestialWeapon of(ItemStack s) {
        return s.getItem() instanceof CelestialWeapon w ? w : null;
    }

    /** Whether {@code s} is a bow or crossbow of ours. */
    static boolean ranged(ItemStack s) {
        CelestialWeapon w = of(s);
        return w != null && w.kind().ranged();
    }

    /** Titan weapons carry an element; the titan multitool and later tiers do not. */
    static boolean infusable(ItemStack s) {
        CelestialWeapon w = of(s);
        return w != null && w.set() == SetId.TITAN && w.kind().fights();
    }

    /** The element of a titan weapon, or null (the multitool has none). */
    @Nullable
    static Element element(ItemStack s) {
        return infusable(s) ? s.get(Titans.ELEMENT.get()) : null;
    }

    /**
     * Whether the hand dips as {@code now} takes the place of {@code before} in it: for a weapon that looks another, by its item,
     * stage or element. Nothing else that changes on a held weapon counts (its wear, resonance, loaded bolts, oil and the like),
     * or it would dip in the middle of a draw. A stage and an element change in a station only, never in the hand.
     */
    static boolean dips(ItemStack before, ItemStack now, boolean slotChanged) {
        return slotChanged || !ItemStack.isSameItem(before, now) || element(before) != element(now)
                || com.celestialascent.evolution.Stages.stage(before) != com.celestialascent.evolution.Stages.stage(now);
    }

    /**
     * The weapon's own attack damage at its evolution stage, as its tooltip shows it: the tier's damage for its kind and,
     * for a sword or battleaxe, the stage's bonus (evolution.StageValues, the total Weapons.attributes writes; the multitool
     * gets mining speed instead); for a bow or crossbow, which has no attack damage, a full shot's (RangedValues.damage). No
     * enchantment, no set bonus, no effect: what a perk's extra hit is a share of. 0 for anything that is no CelestialWeapon.
     */
    static float damage(ItemStack s) {
        CelestialWeapon w = of(s);
        if (w == null) return 0;
        int stage = Math.max(1, com.celestialascent.armor.ArmorStages.stage(s));
        if (w.kind().ranged()) return RangedValues.damage(w.set(), w.kind(), stage);
        int bonus = w.kind().fights() ? com.celestialascent.evolution.StageValues.weaponDamage(w.set(), stage) : 0;
        return WeaponTier.of(w.set()).damage(w.kind()) + bonus;
    }

    /**
     * Item properties: rarity of the set, fire resistant, unbreakable at the top; the tier's damage and speed for the hand.
     * A ranged kind has no attributes at all, and gets its durability here (with it a stack of one, and the enchanting
     * table): the melee kinds' item classes take theirs from the tier.
     */
    static Item.Properties properties(SetId set, WeaponKind kind) {
        WeaponTier tier = WeaponTier.of(set);
        Item.Properties p = new Item.Properties().rarity(set.rarity).fireResistant();
        p = kind.ranged() ? p.durability(tier.getUses()) : p.attributes(attributes(tier.damage(kind), kind.attackSpeed));
        if (tier.durability() == 0) p = p.component(DataComponents.UNBREAKABLE, new Unbreakable(true));
        return p;
    }

    /** Main-hand modifiers for a total damage and attack speed as the tooltip shows them (a player's base is 1 and 4). */
    static ItemAttributeModifiers attributes(double totalDamage, float attackSpeed) {
        return ItemAttributeModifiers.builder()
                .add(Attributes.ATTACK_DAMAGE, new AttributeModifier(Item.BASE_ATTACK_DAMAGE_ID, totalDamage - 1, AttributeModifier.Operation.ADD_VALUE),
                        EquipmentSlotGroup.MAINHAND)
                .add(Attributes.ATTACK_SPEED, new AttributeModifier(Item.BASE_ATTACK_SPEED_ID, attackSpeed - 4, AttributeModifier.Operation.ADD_VALUE),
                        EquipmentSlotGroup.MAINHAND)
                .build();
    }

    /** "Frost-Infused Titan Sword" for an infused titan weapon, the plain name otherwise. */
    static Component name(ItemStack stack, Component plain) {
        Element e = element(stack);
        if (e == null) return plain;
        return Component.translatable("item.celestialascent.titan_infused", Component.translatable("element.celestialascent." + e.key), plain).withColor(e.color);
    }
}

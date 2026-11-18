package com.celestialascent.weapons;

import com.celestialascent.armor.SetId;
import com.celestialascent.titans.Element;
import com.celestialascent.titans.Titans;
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
 * One of the 15 weapons and tools: a sword, battleaxe or multitool of a ladder tier. The three item classes
 * share their behaviour through these static helpers.
 */
public interface CelestialWeapon {
    SetId set();

    WeaponKind kind();

    @Nullable
    static CelestialWeapon of(ItemStack s) {
        return s.getItem() instanceof CelestialWeapon w ? w : null;
    }

    /** Titan swords and battleaxes carry an element; the titan multitool and later tiers do not. */
    static boolean infusable(ItemStack s) {
        CelestialWeapon w = of(s);
        return w != null && w.set() == SetId.TITAN && w.kind().fights();
    }

    /** The element of a titan sword or battleaxe, or null. */
    @Nullable
    static Element element(ItemStack s) {
        return infusable(s) ? s.get(Titans.ELEMENT.get()) : null;
    }

    /** Item properties: rarity of the set, fire resistant, the tier's damage and speed, unbreakable at the top. */
    static Item.Properties properties(SetId set, WeaponKind kind) {
        WeaponTier tier = WeaponTier.of(set);
        Item.Properties p = new Item.Properties().rarity(set.rarity).fireResistant().attributes(attributes(tier.damage(kind), kind.attackSpeed));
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

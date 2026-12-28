package com.celestialascent.weapons;

import com.celestialascent.armor.SetId;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

import java.util.List;

/** Celestial sword: a vanilla sword (sweeps, cobwebs) with its tier's abilities. */
public class CelestialSwordItem extends SwordItem implements CelestialWeapon {
    private final SetId set;

    public CelestialSwordItem(SetId set) {
        super(WeaponTier.of(set), CelestialWeapon.properties(set, WeaponKind.SWORD));
        this.set = set;
    }

    @Override
    public SetId set() {
        return set;
    }

    @Override
    public WeaponKind kind() {
        return WeaponKind.SWORD;
    }

    @Override
    public Component getName(ItemStack stack) {
        return CelestialWeapon.name(stack, super.getName(stack));
    }

    /**
     * The sweep's box (Player.attack): vanilla's, grown by the sword's Scythe perk once its stage has reached it
     * (evolution.perk.SwordPerks.sweepBox); Player.attack's reach check still decides each victim.
     */
    @Override
    public AABB getSweepHitBox(ItemStack stack, Player player, Entity target) {
        return com.celestialascent.evolution.perk.SwordPerks.sweepBox(stack, super.getSweepHitBox(stack, player, target));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        InteractionResultHolder<ItemStack> r = WeaponAbilities.use(level, player, hand);
        return r != null ? r : super.use(level, player, hand);
    }

    /** Crafting repair builds a new stack: never for a piece above stage I or with perks or sockets (BuildGuards.repairable). */
    @Override
    public boolean isRepairable(ItemStack stack) {
        return super.isRepairable(stack) && com.celestialascent.evolution.build.BuildGuards.repairable(stack);
    }

    @Override
    public boolean shouldCauseReequipAnimation(ItemStack before, ItemStack now, boolean slotChanged) {
        return CelestialWeapon.dips(before, now, slotChanged);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> lines, TooltipFlag flag) {
        WeaponTooltip.append(stack, lines, flag);
        super.appendHoverText(stack, ctx, lines, flag);
    }
}

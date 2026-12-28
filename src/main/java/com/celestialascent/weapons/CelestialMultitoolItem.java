package com.celestialascent.weapons;

import com.celestialascent.armor.ArmorStages;
import com.celestialascent.armor.SetId;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DiggerItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.ItemAbilities;
import net.neoforged.neoforge.common.ItemAbility;

import java.util.List;

/**
 * Pickaxe, axe and shovel in one (block tag celestialascent:mineable/multitool). Right-click strips logs like an
 * axe or makes paths like a shovel; from Imperial on, sneak + right-click in the air toggles 3x3 mining.
 */
public class CelestialMultitoolItem extends DiggerItem implements CelestialWeapon {
    private final SetId set;

    public CelestialMultitoolItem(SetId set) {
        super(WeaponTier.of(set), Weapons.MULTITOOL_MINEABLE, CelestialWeapon.properties(set, WeaponKind.MULTITOOL));
        this.set = set;
    }

    @Override
    public SetId set() {
        return set;
    }

    @Override
    public WeaponKind kind() {
        return WeaponKind.MULTITOOL;
    }

    @Override
    public Component getName(ItemStack stack) {
        return CelestialWeapon.name(stack, super.getName(stack));
    }

    /** Each evolution stage adds one to the mining speed (on blocks it is the right tool for). */
    @Override
    public float getDestroySpeed(ItemStack stack, BlockState state) {
        float base = super.getDestroySpeed(stack, state);
        return base > 1f ? base + Math.max(0, ArmorStages.stage(stack) - 1) : base;
    }

    // Neo: the tool actions of a pickaxe, an axe and a shovel (stripping, scraping, paths, enchantment checks).
    @Override
    public boolean canPerformAction(ItemStack stack, ItemAbility ability) {
        return ItemAbilities.DEFAULT_PICKAXE_ACTIONS.contains(ability) || ItemAbilities.DEFAULT_AXE_ACTIONS.contains(ability)
                || ItemAbilities.DEFAULT_SHOVEL_ACTIONS.contains(ability);
    }

    /** Axe first (strip, scrape, wax off), then shovel (path, douse); both read the abilities above from the held stack. */
    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        InteractionResult r = Items.NETHERITE_AXE.useOn(ctx);
        return r != InteractionResult.PASS ? r : Items.NETHERITE_SHOVEL.useOn(ctx);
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

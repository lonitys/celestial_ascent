package com.celestialascent.client;

import com.celestialascent.CelestialAscent;
import com.celestialascent.weapons.ranged.CelestialBowItem;
import com.celestialascent.weapons.ranged.CelestialCrossbowItem;
import com.celestialascent.weapons.ranged.RangedValues;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ComputeFovModifierEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;

/**
 * What the game does for its own bow and crossbow by item and not by class, for ours: the item properties that pick the draw
 * and load looks, the zoom of a drawn bow, and the other hand, which is out of sight while one of them is used or loaded.
 */
@EventBusSubscriber(modid = CelestialAscent.MODID, value = Dist.CLIENT)
public final class RangedLook {
    private RangedLook() {}

    /** How much a full draw narrows the view, as vanilla's bow does (AbstractClientPlayer.getFieldOfViewModifier). */
    private static final float ZOOM = 0.15f;

    /** The item properties of a bow or crossbow of ours, by vanilla's names and with vanilla's meaning (ItemProperties). */
    static void properties(Item item) {
        if (item instanceof CelestialBowItem) {
            ItemProperties.register(item, vanilla("pull"), (stack, level, entity, seed) -> uses(entity, stack) ? entity.getTicksUsingItem() / fullDraw(entity) : 0);
            ItemProperties.register(item, vanilla("pulling"), (stack, level, entity, seed) -> uses(entity, stack) ? 1 : 0);
        } else if (item instanceof CelestialCrossbowItem) {
            ItemProperties.register(item, vanilla("pull"), (stack, level, entity, seed) -> loads(entity, stack)
                    ? entity.getTicksUsingItem() / (float) CrossbowItem.getChargeDuration(stack, entity) : 0);
            ItemProperties.register(item, vanilla("pulling"), (stack, level, entity, seed) -> loads(entity, stack) ? 1 : 0);
            ItemProperties.register(item, vanilla("charged"), (stack, level, entity, seed) -> CrossbowItem.isCharged(stack) ? 1 : 0);
        }
    }

    private static ResourceLocation vanilla(String property) {
        return ResourceLocation.withDefaultNamespace(property);
    }

    private static boolean uses(LivingEntity entity, ItemStack stack) {
        return entity != null && entity.isUsingItem() && entity.getUseItem() == stack;
    }

    private static boolean loads(LivingEntity entity, ItemStack stack) {
        return uses(entity, stack) && !CrossbowItem.isCharged(stack);
    }

    /** Ticks of a full draw. */
    private static float fullDraw(LivingEntity shooter) {
        return RangedValues.drawTicks(shooter);
    }

    @SubscribeEvent
    public static void zoom(ComputeFovModifierEvent e) {
        var player = e.getPlayer();
        if (!player.isUsingItem() || !(player.getUseItem().getItem() instanceof CelestialBowItem)) return;
        float pull = Math.min(1, player.getTicksUsingItem() / fullDraw(player));
        float zoom = 1 - pull * pull * ZOOM;
        e.setNewFovModifier(e.getNewFovModifier() * Mth.lerp(Minecraft.getInstance().options.fovEffectScale().get().floatValue(), 1, zoom));
    }

    /** ItemInHandRenderer.evaluateWhichHandsToRender for ours. */
    @SubscribeEvent
    public static void hand(RenderHandEvent e) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player != null && hidden(player, e.getHand())) e.setCanceled(true);
    }

    private static boolean hidden(LocalPlayer player, InteractionHand hand) {
        if (!player.isUsingItem()) return hand == InteractionHand.OFF_HAND && loaded(player.getMainHandItem());
        InteractionHand used = player.getUsedItemHand();
        Item item = player.getUseItem().getItem();
        if (item instanceof CelestialBowItem || item instanceof CelestialCrossbowItem) return hand != used;
        return hand == InteractionHand.OFF_HAND && used == InteractionHand.MAIN_HAND && loaded(player.getOffhandItem());
    }

    private static boolean loaded(ItemStack stack) {
        return stack.getItem() instanceof CelestialCrossbowItem && CrossbowItem.isCharged(stack);
    }
}

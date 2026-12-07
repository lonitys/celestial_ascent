package com.celestialascent.client;

import com.celestialascent.CelestialAscent;
import com.celestialascent.trial.Rush;
import com.celestialascent.trial.RushTrophyBlock;
import com.celestialascent.trial.TrialItems;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.BlockItemStateProperties;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;

/**
 * The Trial's client side (B2b): the rush trophy's frame (its rim, its band, its medallion's bezel) in its tier's colour,
 * its item's model by its rush (the item property celestialascent:rush, the rush's ordinal, as the weapons' stage).
 */
@EventBusSubscriber(modid = CelestialAscent.MODID, value = Dist.CLIENT)
public final class TrialClient {
    private TrialClient() {}

    public static final ResourceLocation RUSH = ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "rush");

    private static BlockItemStateProperties props(ItemStack stack) {
        return stack.getOrDefault(DataComponents.BLOCK_STATE, BlockItemStateProperties.EMPTY);
    }

    @SubscribeEvent
    public static void setup(FMLClientSetupEvent e) {
        e.enqueueWork(() -> ItemProperties.register(TrialItems.RUSH_TROPHY_ITEM.get(), RUSH, (stack, level, entity, seed) -> {
            Rush r = props(stack).get(RushTrophyBlock.RUSH);
            return r == null ? 0 : r.ordinal();
        }));
    }

    @SubscribeEvent
    public static void itemColors(RegisterColorHandlersEvent.Item e) {
        e.register((stack, tint) -> {
            if (tint != 0) return 0xFFFFFFFF;
            Integer tier = props(stack).get(RushTrophyBlock.TIER);
            return 0xFF000000 | RushTrophyBlock.frameColor(tier == null ? 1 : tier);
        }, TrialItems.RUSH_TROPHY_ITEM.get());
    }

    @SubscribeEvent
    public static void blockColors(RegisterColorHandlersEvent.Block e) {
        e.register((state, level, pos, tint) -> tint == 0 ? RushTrophyBlock.frameColor(state.getValue(RushTrophyBlock.TIER)) : -1,
                TrialItems.RUSH_TROPHY.get());
    }
}

package com.celestialascent.client;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.ascension.AscensionItems;
import com.celestialascent.boss.ascension.TrophyBlock;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;

/**
 * The Ascension items' client side (B2a): each splitter's crystal in its boss's colour, each trophy's frame in its tier's,
 * and the trophy's boss in miniature ({@link TrophyRenderer}).
 */
@EventBusSubscriber(modid = CelestialAscent.MODID, value = Dist.CLIENT)
public final class AscensionClient {
    private AscensionClient() {}

    @SubscribeEvent
    public static void itemColors(RegisterColorHandlersEvent.Item e) {
        e.register((stack, tint) -> tint == 1 ? 0xFF000000 | splitterColor(stack) : 0xFFFFFFFF, AscensionItems.SPLITTER.get());
        e.register((stack, tint) -> tint == 0 ? 0xFF000000 | TrophyBlock.frameColor(stack.getOrDefault(AscensionItems.TIER.get(), 2)) : 0xFFFFFFFF,
                AscensionItems.TROPHY_ITEM.get());
    }

    @SubscribeEvent
    public static void renderers(EntityRenderersEvent.RegisterRenderers e) {
        e.registerBlockEntityRenderer(AscensionItems.TROPHY_BE.get(), TrophyRenderer::new);
    }

    @SubscribeEvent
    public static void blockColors(RegisterColorHandlersEvent.Block e) {
        e.register((state, level, pos, tint) -> tint == 0 ? TrophyBlock.frameColor(state.getValue(TrophyBlock.TIER)) : -1,
                AscensionItems.TROPHY.get());
    }

    /** A splitter's crystal: its boss's accent colour (CelestialBoss.accentColor), white for one of no boss. */
    static int splitterColor(ItemStack stack) {
        ResourceLocation boss = AscensionItems.bossOf(stack);
        return boss == null ? 0xFFFFFF : CelestialBoss.accentColor(boss.getPath());
    }
}

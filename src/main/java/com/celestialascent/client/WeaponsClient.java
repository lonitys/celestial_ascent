package com.celestialascent.client;

import com.celestialascent.CelestialAscent;
import com.celestialascent.armor.ArmorStages;
import com.celestialascent.titans.Element;
import com.celestialascent.weapons.CelestialWeapon;
import com.celestialascent.weapons.Consumables;
import com.celestialascent.weapons.Weapons;
import com.celestialascent.weapons.ranged.CelestialBowItem;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

/**
 * Weapon looks: the item property celestialascent:stage picks the stage's sprite or 3D model (model overrides), titan weapons
 * tint their gems and crystals with the element colour, and oiled weapons show how long the oil lasts. What a bow or crossbow
 * needs beyond that (its draw, the zoom, the other hand) is {@link RangedLook}'s.
 */
@EventBusSubscriber(modid = CelestialAscent.MODID, value = Dist.CLIENT)
public final class WeaponsClient {
    private WeaponsClient() {}

    public static final ResourceLocation STAGE = ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "stage");
    /** Gem colour of a titan weapon that has no element yet (shard blue-white). */
    public static final int NEUTRAL_GEM = 0xCFE8FF;

    @SubscribeEvent
    public static void setup(FMLClientSetupEvent e) {
        e.enqueueWork(() -> {
            for (Item item : Weapons.all()) {
                ItemProperties.register(item, STAGE, (stack, level, entity, seed) -> Math.max(1, ArmorStages.stage(stack)));
                RangedLook.properties(item);
            }
        });
    }

    @SubscribeEvent
    public static void hands(RegisterClientExtensionsEvent e) {
        for (Item item : Weapons.all()) if (item instanceof CelestialBowItem) e.registerItem(RangedLook.HAND, item);
    }

    @SubscribeEvent
    public static void colors(RegisterColorHandlersEvent.Item e) {
        for (Item item : Weapons.all()) {
            if (!CelestialWeapon.infusable(new ItemStack(item))) continue;
            boolean ranged = ((CelestialWeapon) item).kind().ranged();
            e.register((stack, tint) -> {
                if (tint != 1) return 0xFFFFFFFF;
                Element el = CelestialWeapon.element(stack);
                return 0xFF000000 | (ranged ? crystal(el) : gem(el));
            }, item);
        }
    }

    /** What the gem of a titan sword or battleaxe is tinted with. */
    static int gem(Element el) {
        return el == null ? NEUTRAL_GEM : el.color;
    }

    /**
     * What the crystals of a titan bow or crossbow are tinted with: the titan armour's crystals. A tint only darkens what is
     * painted, so {@link Element#color}, which is made for text and particles, would leave these large faces pale.
     */
    static int crystal(Element el) {
        return switch (el) {
            case null -> NEUTRAL_GEM;
            case FROST -> 0x6AC8FF;
            case TIDE -> 0x2FD0C4;
            case STORM -> 0xF6CF45;
            case MAGMA -> 0xFF6A1C;
        };
    }

    @EventBusSubscriber(modid = CelestialAscent.MODID, value = Dist.CLIENT)
    public static final class GameEvents {
        private GameEvents() {}

        /** "Celestial Oil: 4:32" on any oiled weapon or tool, vanilla ones included. */
        @SubscribeEvent
        public static void tooltip(ItemTooltipEvent e) {
            Long until = e.getItemStack().get(Consumables.OIL.get());
            var level = Minecraft.getInstance().level;
            if (until == null || level == null) return;
            long left = until - level.getGameTime();
            if (left <= 0) return;
            long secs = left / 20;
            Component time = Component.literal(String.format("%d:%02d", secs / 60, secs % 60));
            e.getToolTip().add(Math.min(1, e.getToolTip().size()),
                    Component.translatable("tooltip.celestialascent.oiled", time).withStyle(ChatFormatting.GOLD));
        }

        /** The stones past the cap of 3 are marked while the local player wears or holds the piece (BuildTooltip.markOverCap). */
        @SubscribeEvent
        public static void overCap(ItemTooltipEvent e) {
            if (e.getEntity() != null) com.celestialascent.evolution.build.BuildTooltip.markOverCap(e.getEntity(), e.getItemStack(), e.getToolTip());
        }
    }
}

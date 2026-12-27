package com.celestialascent.client;

import com.celestialascent.CelestialAscent;
import com.celestialascent.armor.AbilityKey;
import com.celestialascent.core.station.StationLayout;
import com.celestialascent.economy.Economy;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientChatReceivedEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

@EventBusSubscriber(modid = CelestialAscent.MODID, value = Dist.CLIENT)
public final class ClientSetup {
    private ClientSetup() {}

    public static final KeyMapping ABILITY = new KeyMapping("key.celestialascent.ability", InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_H, "key.categories.celestialascent");
    public static final KeyMapping TOGGLE = new KeyMapping("key.celestialascent.toggle", InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_G, "key.categories.celestialascent");

    @SubscribeEvent
    public static void setup(net.neoforged.fml.event.lifecycle.FMLClientSetupEvent e) {
        // Which boss animations exist, so missing ones fall back (stagger to phase) instead of failing.
        com.celestialascent.boss.BossAnimations.install(BossAnimationLookup.INSTANCE);
        // Coin amounts on the client's screens and tooltips read in the client's selected language (Coins.format).
        com.celestialascent.economy.Coins.localLanguage = () -> net.minecraft.client.Minecraft.getInstance().getLanguageManager().getSelected();
    }

    @SubscribeEvent
    public static void keys(RegisterKeyMappingsEvent e) {
        e.register(ABILITY);
        e.register(TOGGLE);
    }

    @SubscribeEvent
    public static void screens(RegisterMenuScreensEvent e) {
        e.register(Economy.BANK_MENU.get(), BankScreen::new);
        e.register(Economy.SHOP_MENU.get(), ShopScreen::new);
        e.register(com.celestialascent.core.station.Stations.MENU.get(), StationScreen::new);
        e.register(Economy.QUEST_MENU.get(), QuestScreen::new);
        e.register(com.celestialascent.trial.TrialItems.MENU.get(), TrialAltarScreen::new); // B2b
    }

    @SubscribeEvent
    public static void blockEntityRenderers(EntityRenderersEvent.RegisterRenderers e) {
        e.registerBlockEntityRenderer(Economy.SHOP_STALL_BE.get(), ShopStallRenderer::new);
        e.registerBlockEntityRenderer(com.celestialascent.titans.Titans.ALTAR_BE.get(), FloatingRenderer::new);
        e.registerBlockEntityRenderer(com.celestialascent.boss.SummonAltarBlock.BE.get(), FloatingRenderer::new);
        e.registerBlockEntityRenderer(com.celestialascent.empire.Empire.PYLON_BE.get(), FloatingRenderer::new);
        e.registerBlockEntityRenderer(com.celestialascent.core.station.Stations.BE.get(), FloatingRenderer::new);
        e.registerBlockEntityRenderer(com.celestialascent.core.DisplayBlockEntity.TYPE.get(), FloatingRenderer::new);
    }

    @SubscribeEvent
    public static void models(net.neoforged.neoforge.client.event.ModelEvent.RegisterAdditional e) {
        FloatingRenderer.models().forEach(e::register);
    }

    @EventBusSubscriber(modid = CelestialAscent.MODID, value = Dist.CLIENT)
    public static final class GameEvents {
        private GameEvents() {}

        @SubscribeEvent
        public static void abilityKeys(ClientTickEvent.Post e) {
            while (ABILITY.consumeClick()) PacketDistributor.sendToServer(new AbilityKey(0));
            while (TOGGLE.consumeClick()) PacketDistributor.sendToServer(new AbilityKey(1));
        }

        /**
         * A station's refusal on the action bar (StationEdits; StationLayout.echoed) while a station screen is open: the
         * screen shows it in its own box, as the action bar lies under the screen's dimming and the panel. The action bar's
         * copy is cancelled, and the narrator still says it (a cancelled line skips vanilla's narration). Any other line,
         * and this one without a station screen, stays on the action bar.
         */
        @SubscribeEvent
        public static void stationRefusal(ClientChatReceivedEvent.System e) {
            Minecraft mc = Minecraft.getInstance();
            if (!e.isOverlay() || !(mc.screen instanceof StationScreen screen)) return;
            if (!(e.getMessage().getContents() instanceof TranslatableContents t) || !StationLayout.echoed(t.getKey())) return;
            screen.showRefusal(e.getMessage());
            e.setCanceled(true);
            mc.getNarrator().say(e.getMessage());
        }
    }
}

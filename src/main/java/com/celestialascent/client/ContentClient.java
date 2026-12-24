package com.celestialascent.client;

import com.celestialascent.CelestialAscent;
import com.celestialascent.titans.Titans;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.resources.PlayerSkin;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/** Entity renderers for ladder content, and the player layer of the Ascendant set's Four Seals. */
@EventBusSubscriber(modid = CelestialAscent.MODID, value = Dist.CLIENT)
public final class ContentClient {
    private ContentClient() {}

    @SubscribeEvent
    public static void entityRenderers(EntityRenderersEvent.RegisterRenderers e) {
        e.registerEntityRenderer(Titans.FROST_TITAN.get(), ctx -> new BossRenderer<>(ctx, "frost_titan", 1.4f));
        e.registerEntityRenderer(Titans.TIDE_TITAN.get(), ctx -> new BossRenderer<>(ctx, "tide_titan", 1.4f));
        e.registerEntityRenderer(Titans.STORM_TITAN.get(), ctx -> new BossRenderer<>(ctx, "storm_titan", 1.2f));
        e.registerEntityRenderer(Titans.MAGMA_TITAN.get(), ctx -> new BossRenderer<>(ctx, "magma_titan", 1.6f));
        e.registerEntityRenderer(Titans.FROST_SHARDLING.get(), ctx -> new MinionRenderer<>(ctx, "frost_shardling", 0.5f, true));
        e.registerEntityRenderer(Titans.BRINE_CRAWLER.get(), ctx -> new MinionRenderer<>(ctx, "brine_crawler", 0.55f));
        e.registerEntityRenderer(Titans.TIDE_BUBBLE.get(), net.minecraft.client.renderer.entity.NoopRenderer::new);
        e.registerEntityRenderer(Titans.STORM_WISP.get(), ctx -> new MinionRenderer<>(ctx, "storm_wisp", 0.3f));
        e.registerEntityRenderer(Titans.MAGMA_BROOD.get(), ctx -> new MinionRenderer<>(ctx, "magma_brood", 0.5f));
        e.registerEntityRenderer(com.celestialascent.empire.Empire.SENTINEL.get(), ctx -> new BossRenderer<>(ctx, "sentinel_construct", 1.0f));
        e.registerEntityRenderer(com.celestialascent.empire.Empire.COLOSSUS.get(), ctx -> new BossRenderer<>(ctx, "ender_colossus", 2.0f));
        e.registerEntityRenderer(com.celestialascent.empire.Empire.SHIELD_DRONE.get(), ctx -> new MinionRenderer<>(ctx, "shield_drone", 0.35f));
        e.registerEntityRenderer(com.celestialascent.empire.Empire.RIFTLING.get(), ctx -> new MinionRenderer<>(ctx, "riftling", 0.4f));
        e.registerEntityRenderer(com.celestialascent.empire.Empire.HEALING_CRYSTAL.get(), HealingCrystalRenderer::new);
        e.registerEntityRenderer(com.celestialascent.empire.Empire.ALLIED_SENTINEL.get(), AlliedSentinelRenderer::new);
        e.registerEntityRenderer(com.celestialascent.empire.Empire.AFTERIMAGE.get(), net.minecraft.client.renderer.entity.NoopRenderer::new);
        e.registerEntityRenderer(com.celestialascent.stars.Stars.SERAPH.get(), ctx -> new BossRenderer<>(ctx, "astral_seraph", 1.2f));
        e.registerEntityRenderer(com.celestialascent.stars.Stars.CRYSTAL_WARDEN.get(), ctx -> new MinionRenderer<>(ctx, "crystal_warden", 0.4f));
        e.registerEntityRenderer(com.celestialascent.stars.Stars.LEVIATHAN.get(), ctx -> new BossRenderer<>(ctx, "nebula_leviathan", 1.2f));
        e.registerEntityRenderer(com.celestialascent.stars.Stars.STARLING.get(), ctx -> new MinionRenderer<>(ctx, "starling", 0.4f));
        e.registerEntityRenderer(com.celestialascent.stars.Stars.HERALD.get(), ctx -> new BossRenderer<>(ctx, "sun_herald", 1.2f));
        e.registerEntityRenderer(com.celestialascent.stars.Stars.EMBER_ACOLYTE.get(), ctx -> new MinionRenderer<>(ctx, "ember_acolyte", 0.4f));
        e.registerEntityRenderer(com.celestialascent.abyss.Abyss.VOID_SOVEREIGN.get(), ctx -> new BossRenderer<>(ctx, "void_sovereign", 2.0f));
        e.registerEntityRenderer(com.celestialascent.ascendant.Ascendant.FIRST_ASCENDANT.get(), ctx -> new BossRenderer<>(ctx, "first_ascendant", 0.7f, false));
        e.registerEntityRenderer(com.celestialascent.ascendant.Ascendant.REALM_SEAL.get(), RealmSealRenderer::new);
        e.registerEntityRenderer(com.celestialascent.abyss.Abyss.VOID_WRAITH.get(), VoidWraithRenderer::new);
        e.registerEntityRenderer(com.celestialascent.core.CAReg.WARNING_ZONE.get(), WarningZoneRenderer::new);
    }

    /** The Ascendant set's Four Seals on both player models. */
    @SubscribeEvent
    public static void playerLayers(EntityRenderersEvent.AddLayers e) {
        for (PlayerSkin.Model skin : e.getSkins()) {
            if (e.getSkin(skin) instanceof PlayerRenderer r) r.addLayer(new FourSealsLayer(r));
        }
    }
}

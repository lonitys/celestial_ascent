package com.celestialascent;

import com.celestialascent.armor.ArmorTiers;
import com.celestialascent.core.CAReg;
import com.celestialascent.core.ModConfig;
import com.celestialascent.progress.Progress;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;

@Mod(CelestialAscent.MODID)
public final class CelestialAscent {
    public static final String MODID = "celestialascent";

    public CelestialAscent(IEventBus modBus, ModContainer container) {
        container.registerConfig(net.neoforged.fml.config.ModConfig.Type.COMMON, ModConfig.SPEC);
        // scalePerPlayer's old default 0.5 moves to 0.2 once (ModConfig.migratePerPlayer); the file loads after this constructor.
        modBus.addListener(ModConfig::onLoading);
        modBus.addListener(ModConfig::onReloading);
        if (net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) {
            container.registerConfig(net.neoforged.fml.config.ModConfig.Type.CLIENT, com.celestialascent.client.fx.FxClientConfig.SPEC);
        }
        // Load content classes so their static registrations are queued before the registers fire.
        Progress.TYPE.getClass();
        com.celestialascent.boss.ascension.AscensionProgress.TYPE.getClass();
        com.celestialascent.trial.TrialProgress.TYPE.getClass();
        com.celestialascent.trial.TrialStash.TYPE.getClass();
        ArmorTiers.init();
        com.celestialascent.economy.Economy.init();
        com.celestialascent.titans.Titans.init();
        com.celestialascent.empire.Empire.init();
        com.celestialascent.stars.Stars.init();
        com.celestialascent.abyss.Abyss.init();
        com.celestialascent.boss.ascension.AscensionItems.init();
        com.celestialascent.trial.TrialItems.init();
        com.celestialascent.zenith.ZenithBlocks.init();
        com.celestialascent.ascendant.Ascendant.init();
        com.celestialascent.weapons.Weapons.init();
        com.celestialascent.weapons.Consumables.init();
        com.celestialascent.weapons.Enchants.init();
        com.celestialascent.effects.GroundedEffect.init();
        com.celestialascent.guide.Guide.init();
        com.celestialascent.ruins.Ruins.init();
        com.celestialascent.core.DisplayBlockEntity.TYPE.getClass();
        com.celestialascent.retrogen.Retrogen.MOVED.getClass();
        com.celestialascent.armor.ArmorStages.STAGE.getClass();
        com.celestialascent.evolution.perk.Perks.PERKS.getClass();
        com.celestialascent.evolution.socket.Sockets.SOCKETS.getClass();
        com.celestialascent.evolution.build.Parts.init();
        com.celestialascent.boss.ArenaLoot.init();
        CAReg.register(modBus);
    }
}

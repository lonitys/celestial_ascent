package com.celestialascent.core;

import com.celestialascent.CelestialAscent;
import com.celestialascent.armor.AbilityKey;
import com.celestialascent.progress.ProgressSync;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

@EventBusSubscriber(modid = CelestialAscent.MODID)
public final class Net {
    private Net() {}

    @SubscribeEvent
    public static void register(RegisterPayloadHandlersEvent e) {
        // Bump on any payload layout or decode change, so mismatched client and server refuse to connect instead of
        // misreading each other. 2: BossFxPayload drops unknown effect kinds and materials (Fx 2.0). 3: FX-2's kinds
        // (volume, beam, debris), materials (nebula, void) and what a volume's or debris's mask carries. 4: BossFxPayload's
        // AIM (a running effect re-aimed, stage c). 5 on the ruins branch: the ruins' Lore.Sync joins them (the
        // Ruins 2.0 merge; the ruins branch registered it under 1). 5 on the boss branch: BossFxPayload's late flag (an
        // effect re-sent to a late joiner fades in: the polish pass). 6: both together (the second boss base merge into
        // the ruins), so neither branch's 5 connects to the merged build. 7: BossStagePayload's flags byte and finale (B1).
        // 8: B2a, the Ascension tiers: AscensionSync, and the tier and rage of BossStagePayload and BossScenePayload.
        // 9: C2, the boots' Double Jump (DoubleJump, client to server). 10: D1, a fast arrow's true motion (ArrowMotion).
        PayloadRegistrar r = e.registrar("10");
        r.playToClient(ProgressSync.TYPE, ProgressSync.STREAM_CODEC, ProgressSync::handle);
        r.playToClient(com.celestialascent.boss.ascension.AscensionSync.TYPE, com.celestialascent.boss.ascension.AscensionSync.STREAM_CODEC,
                com.celestialascent.boss.ascension.AscensionSync::handle);
        r.playToServer(AbilityKey.TYPE, AbilityKey.STREAM_CODEC, AbilityKey::handle);
        r.playToServer(com.celestialascent.evolution.perk.DoubleJump.TYPE, com.celestialascent.evolution.perk.DoubleJump.STREAM_CODEC,
                com.celestialascent.evolution.perk.DoubleJump::handle);
        r.playToClient(com.celestialascent.boss.BossStagePayload.TYPE, com.celestialascent.boss.BossStagePayload.STREAM_CODEC,
                com.celestialascent.boss.BossStagePayload::handle);
        r.playToClient(com.celestialascent.boss.BossScenePayload.TYPE, com.celestialascent.boss.BossScenePayload.STREAM_CODEC,
                com.celestialascent.boss.BossScenePayload::handle);
        r.playToClient(com.celestialascent.ruins.Lore.Sync.TYPE, com.celestialascent.ruins.Lore.Sync.STREAM_CODEC, com.celestialascent.ruins.Lore.Sync::handle);
        r.playToClient(com.celestialascent.weapons.ranged.ArrowMotion.TYPE, com.celestialascent.weapons.ranged.ArrowMotion.STREAM_CODEC,
                com.celestialascent.weapons.ranged.ArrowMotion::handle);
        r.playToClient(com.celestialascent.boss.BossFxPayload.TYPE, com.celestialascent.boss.BossFxPayload.STREAM_CODEC,
                com.celestialascent.boss.BossFxPayload::handle);
    }
}

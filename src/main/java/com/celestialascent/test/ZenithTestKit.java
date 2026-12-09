package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.ascendant.Ascendant;
import com.celestialascent.boss.ascension.AscensionAltar;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.progress.Progress;
import com.celestialascent.trial.TrialRun;
import com.celestialascent.trial.TrialTimings;
import com.celestialascent.zenith.ZenithStart;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/** B3a: helpers for the Zenith's tests (players who may ascend, sigils, starts held by the test). */
final class ZenithTestKit {
    private ZenithTestKit() {}

    static final ResourceLocation KNIGHT = TrialRun.ZENITH_BOSS;
    static final ResourceLocation SOVEREIGN = ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "void_sovereign");

    /** A survival player standing at {@code rel} who has beaten the Void Sovereign, with {@code sigils} Zenith Sigils. */
    static ServerPlayer worthy(GameTestHelper h, Vec3 rel, int sigils) {
        ServerPlayer p = TrialTestKit.playerOnFloor(h, rel);
        Progress.recordKill(p, SOVEREIGN);
        if (sigils > 0) p.getInventory().add(new ItemStack(Ascendant.ZENITH_SIGIL.get(), sigils));
        return p;
    }

    static int sigils(ServerPlayer p) {
        return AscensionAltar.count(p, s -> s.is(Ascendant.ZENITH_SIGIL.get()));
    }

    /** A Zenith start from {@code altar} at test {@code k}'s grid in the test level (ZENITH_FAST), held by the test if it starts. */
    static @Nullable TrialRun start(GameTestHelper h, int k, ServerPlayer starter, GlobalPos altar, AscensionTier tier) {
        TrialRun run = ZenithStart.start(starter, altar, h.getLevel(), tier, TrialTestKit.grid(k), TrialTimings.ZENITH_FAST);
        if (run != null) TrialTestKit.held(h, run);
        return run;
    }

    /** The translation key of a component (a refusal), or "" for a literal one. */
    static String key(@Nullable Component c) {
        return c != null && c.getContents() instanceof TranslatableContents t ? t.getKey() : "";
    }
}

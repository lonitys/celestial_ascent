package com.celestialascent.zenith;

import com.celestialascent.boss.ascension.AscensionAltar;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.core.Travel;
import com.celestialascent.trial.TrialArena;
import com.celestialascent.trial.TrialRun;
import com.celestialascent.trial.TrialStart;
import com.celestialascent.trial.TrialTimings;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

/** Starting an ascent (B3a decision I): a ZENITH run through TrialStart with the Zenith's terms. */
public final class ZenithStart {
    private ZenithStart() {}

    /** From the Ascension Altar at {@code altarPos}: the Zenith dimension, its grid, its timings, the tier the starter chose there. */
    public static @Nullable TrialRun start(ServerPlayer starter, BlockPos altarPos) {
        return startAtAltar(starter, altarPos, starter.server.getLevel(Travel.ZENITH), TrialArena.Grid.DEFAULT, TrialTimings.ZENITH);
    }

    /** The altar path in any arena level, grid and timings (the tests' seam): the tier is read from the altar's Holder, as in play. */
    public static @Nullable TrialRun startAtAltar(ServerPlayer starter, BlockPos altarPos, @Nullable ServerLevel arenaLevel,
                                                  TrialArena.Grid grid, TrialTimings timings) {
        ServerLevel here = starter.serverLevel();
        AscensionTier tier = here.getBlockEntity(altarPos) instanceof AscensionAltar.Holder holder
                ? AscensionAltar.selected(holder.tierSelections(), starter, ZenithTerms.BOSS) : AscensionTier.I;
        return start(starter, GlobalPos.of(here.dimension(), altarPos), arenaLevel, tier, grid, timings);
    }

    /** The start in any level and grid (the tests use the test level); tier I whenever tiers are off. */
    public static @Nullable TrialRun start(ServerPlayer starter, GlobalPos altar, @Nullable ServerLevel arena, AscensionTier tier,
                                           TrialArena.Grid grid, TrialTimings timings) {
        return TrialStart.tryStart(starter, altar, arena, ZenithTerms.INSTANCE, AscensionTier.enabled() ? tier : AscensionTier.I, grid, timings);
    }
}

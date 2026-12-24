package com.celestialascent.trial;

import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * A boss linked to its run by its own field, not by CelestialBoss.rushRun (B3a decisions D4, E9): rushRun is also the
 * rush's no-loot, no-records flag, and the First Ascendant in a ZENITH run keeps his loot and records. The boss saves it.
 * {@link TrialRuns#runLink} answers for both links.
 */
public interface RunLinked {
    @Nullable UUID runId();

    void setRunId(@Nullable UUID run);
}

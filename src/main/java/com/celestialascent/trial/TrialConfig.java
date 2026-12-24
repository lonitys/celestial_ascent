package com.celestialascent.trial;

import com.celestialascent.core.ModConfig;

/** The Trial's switch (B2b decision D17), read like AscensionTier.enabled(). */
public final class TrialConfig {
    private TrialConfig() {}

    /** Whether the Trial is on ({@code ascension.trialEnabled}); on before the config has loaded. Off: no new runs, runs going on finish. */
    public static boolean enabled() {
        return !ModConfig.SPEC.isLoaded() || ModConfig.ASCENSION_TRIAL_ENABLED.get();
    }
}

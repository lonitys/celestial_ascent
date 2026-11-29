package com.celestialascent.client.fx;

import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.neoforged.neoforge.common.ModConfigSpec;

/** Client tunables (config/celestialascent-client.toml). Registered on the client only (CelestialAscent). */
public final class FxClientConfig {
    private FxClientConfig() {}

    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.EnumValue<FxQuality> QUALITY;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        b.push("fx");
        QUALITY = b.comment("How finely boss effects (waves, lava, lightning, ...) are drawn: LOW, MEDIUM, HIGH or ULTRA.",
                        "Every level shows every effect; lower levels use coarser meshes and fewer bolt branches, and LOW",
                        "leaves out the spray and ice crystals.",
                        "\"Particles: Minimal\" in the video settings lowers it one more step.")
                .defineEnum("quality", FxQuality.HIGH);
        b.pop();
        SPEC = b.build();
    }

    /** The quality to draw with now: the setting, one step lower with minimal particles. */
    public static FxQuality effective() {
        FxQuality q;
        try {
            q = QUALITY.get();
        } catch (IllegalStateException notLoaded) {
            q = FxQuality.HIGH;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.options != null && mc.options.particles().get() == ParticleStatus.MINIMAL) q = q.lower();
        return q;
    }
}

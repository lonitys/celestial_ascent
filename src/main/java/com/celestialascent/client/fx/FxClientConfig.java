package com.celestialascent.client.fx;

import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.neoforged.neoforge.common.ModConfigSpec;

/** Client tunables (config/celestialascent-client.toml). Registered on the client only (CelestialAscent). */
public final class FxClientConfig {
    private FxClientConfig() {}

    /** How strong the local fog of blizzards, embers and the void gets ({@code fx.fog}). */
    public enum Fog {
        /** As designed: a blizzard closes in to 24 blocks, never nearer. */
        FULL(1),
        /** Two fifths of it: a tint and a little haze. */
        REDUCED(0.4f),
        /** None at all (the flakes still fly). */
        OFF(0);

        /** The share of a volume's fog strength this setting lets through. */
        public final float share;

        Fog(float share) {
            this.share = share;
        }
    }

    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.EnumValue<FxQuality> QUALITY;
    public static final ModConfigSpec.BooleanValue FLASHES;
    public static final ModConfigSpec.EnumValue<Fog> FOG;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        b.push("fx");
        QUALITY = b.comment("How finely boss effects (waves, lava, lightning, snow, beams, debris, ...) are drawn: LOW, MEDIUM, HIGH or ULTRA.",
                        "Every level shows every effect; lower levels use coarser meshes, fewer bolt branches, thinner snow and rain",
                        "and fewer pieces of debris, and LOW leaves out the spray and ice crystals.",
                        "\"Particles: Minimal\" in the video settings lowers it one more step.")
                .defineEnum("quality", FxQuality.HIGH);
        FLASHES = b.comment("Accessibility: whether lightning strikes near you briefly brighten the sky and the fog (never to white).",
                        "false turns the sky flash off entirely. Vanilla's \"Hide Lightning Flashes\" turns it off too.")
                .define("flashes", true);
        FOG = b.comment("Accessibility: how strong the local fog gets while you stand in a blizzard, in embers or in the void.",
                        "FULL: as designed (a whiteout closes in to 24 blocks, never nearer); REDUCED: about two fifths of it, a tint",
                        "and a little haze; OFF: no fog at all (the snow and embers still fly).")
                .defineEnum("fog", Fog.FULL);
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

    /**
     * Whether the sky flashes for nearby strikes: {@code fx.flashes} (true before the config loads) and vanilla's "Hide
     * Lightning Flashes" off ({@link FxFlash#allowed}).
     */
    public static boolean flashes() {
        boolean setting;
        try {
            setting = FLASHES.get();
        } catch (IllegalStateException notLoaded) {
            setting = true;
        }
        Minecraft mc = Minecraft.getInstance();
        return FxFlash.allowed(setting, mc.options != null && mc.options.hideLightningFlash().get());
    }

    /** The share of a volume's fog to apply ({@code fx.fog}; full before the config loads). */
    public static float fogShare() {
        try {
            return FOG.get().share;
        } catch (IllegalStateException notLoaded) {
            return 1;
        }
    }
}

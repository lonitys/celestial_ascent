package com.celestialascent.client.fx;

import com.celestialascent.CelestialAscent;

/**
 * The block-atlas sprites the painters draw with (vanilla's and the mod's own {@code fx_*}, made by
 * {@code tools/art/fx/gen_fx_textures.py}). Plain constants with no game classes behind them, so the painters, the budget
 * and their server-side tests ({@code Fx2PaintTests}) never load {@link FxRenderer} or any other client class.
 */
public final class FxSprites {
    private FxSprites() {}

    public static final String WATER_STILL = "minecraft:block/water_still", WATER_FLOW = "minecraft:block/water_flow";
    public static final String LAVA_STILL = "minecraft:block/lava_still", LAVA_FLOW = "minecraft:block/lava_flow";
    public static final String SNOW = "minecraft:block/snow";
    public static final String FOAM = CelestialAscent.MODID + ":block/fx_foam", WHITE = CelestialAscent.MODID + ":block/fx_white";
    public static final String LIGHT = CelestialAscent.MODID + ":block/fx_light", SPARK = CelestialAscent.MODID + ":block/fx_spark";
    public static final String SPRAY = CelestialAscent.MODID + ":block/fx_spray";
    public static final String EMBER = CelestialAscent.MODID + ":block/fx_ember", MIST = CelestialAscent.MODID + ":block/fx_mist";
    public static final String WHITEWATER = CelestialAscent.MODID + ":block/fx_whitewater";
    public static final String LAVA_CRUST = CelestialAscent.MODID + ":block/fx_lava_crust", LAVA_CRACKS = CelestialAscent.MODID + ":block/fx_lava_cracks";
    public static final String LAVA_BROKEN = CelestialAscent.MODID + ":block/fx_lava_crust_broken";
    public static final String ICE_FX = CelestialAscent.MODID + ":block/fx_ice";
    // FX-2: volumes, beams, debris, the nebula and void materials
    public static final String NEBULA = CelestialAscent.MODID + ":block/fx_nebula", VOID = CelestialAscent.MODID + ":block/fx_void";
    public static final String FLAKE = CelestialAscent.MODID + ":block/fx_flake", GLOW = CelestialAscent.MODID + ":block/fx_glow";
    public static final String BEAM = CelestialAscent.MODID + ":block/fx_beam", FEATHER = CelestialAscent.MODID + ":block/fx_feather";
    public static final String SNOW_VEIL = CelestialAscent.MODID + ":block/fx_snow_veil", RAIN_VEIL = CelestialAscent.MODID + ":block/fx_rain_veil";
    public static final String SNOW_CLUMP = CelestialAscent.MODID + ":block/fx_snow_clump", RAIN_CLUMP = CelestialAscent.MODID + ":block/fx_rain_clump";
    public static final String SNOW_HAZE = CelestialAscent.MODID + ":block/fx_snow_haze", RAIN_HAZE = CelestialAscent.MODID + ":block/fx_rain_haze";
    public static final String COBBLESTONE = "minecraft:block/cobblestone", DEEPSLATE = "minecraft:block/deepslate";
    public static final String PACKED_ICE = "minecraft:block/packed_ice", END_STONE = "minecraft:block/end_stone";
    public static final String IRON_BLOCK = "minecraft:block/iron_block";
    /** Stage c (the Storm Titan): the cloud material's billows. */
    public static final String CLOUD = CelestialAscent.MODID + ":block/fx_cloud";
    /** The polish pass (the Magma Titan's breath): the fire material's flame tongues. */
    public static final String FIRE = CelestialAscent.MODID + ":block/fx_fire";
}

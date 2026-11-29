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
}

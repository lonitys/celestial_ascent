package com.celestialascent.zenith;

import com.celestialascent.core.Content;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.neoforge.registries.DeferredBlock;

/**
 * The Zenith's arena blocks (B3a decision C): breakable as the trial's (the realms edit the floor; ArenaEdits refuses
 * unbreakable blocks), never broken by players there (the no-building rule), dropping themselves, no EMC.
 */
public final class ZenithBlocks {
    private ZenithBlocks() {}

    private static BlockBehaviour.Properties arena(MapColor color) {
        return BlockBehaviour.Properties.of().mapColor(color).strength(2.0f, 1200f).sound(SoundType.DEEPSLATE_BRICKS);
    }

    /** The floor's top on the islands and gates: natural ground, so the realms freeze, flood and crack it. */
    public static final DeferredBlock<Block> ZENITH_STONE = Content.block("zenith_stone", () -> new Block(arena(MapColor.TERRACOTTA_WHITE)));
    /** The floor's top on the seams, a little cracked: where the islands will break apart (B3b). Natural ground too. */
    public static final DeferredBlock<Block> ZENITH_SEAM_STONE = Content.block("zenith_seam_stone", () -> new Block(arena(MapColor.TERRACOTTA_WHITE)));
    public static final DeferredBlock<Block> ZENITH_BRICKS = Content.block("zenith_bricks", () -> new Block(arena(MapColor.TERRACOTTA_YELLOW)));
    public static final DeferredBlock<ZenithLampBlock> ZENITH_LAMP = Content.block("zenith_lamp",
            () -> new ZenithLampBlock(arena(MapColor.GOLD).lightLevel(s -> s.getValue(ZenithLampBlock.LIT) ? 15 : 4)));

    public static void init() {}
}

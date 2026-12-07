package com.celestialascent.trial;

import com.celestialascent.compat.Emc;
import com.celestialascent.core.Content;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;

/** The Trial's blocks and items (B2b decisions C, F, G). */
public final class TrialItems {
    private TrialItems() {}

    /** The arena's blocks: breakable (the bosses edit the floor; ArenaEdits refuses unbreakable blocks), never broken by players there (decision D9). */
    private static BlockBehaviour.Properties arena(MapColor color) {
        return BlockBehaviour.Properties.of().mapColor(color).strength(2.0f, 1200f).sound(SoundType.DEEPSLATE_BRICKS);
    }

    /** The arena floor's top (decision A1): natural ground, so the Frost Titan freezes it and the Magma Titan cracks it. */
    public static final DeferredBlock<Block> TRIAL_STONE = Content.block("trial_stone", () -> new Block(arena(MapColor.COLOR_BLUE)));
    public static final DeferredBlock<Block> TRIAL_BRICKS = Content.block("trial_bricks", () -> new Block(arena(MapColor.COLOR_BLUE)));
    public static final DeferredBlock<Block> TRIAL_LAMP = Content.block("trial_lamp", () -> new Block(arena(MapColor.GOLD).lightLevel(s -> 15)));
    /** The arena's way out (decision D14): no piston moves it, as the altar. */
    public static final DeferredBlock<ReturnBeaconBlock> RETURN_BEACON = Content.block("return_beacon",
            () -> new ReturnBeaconBlock(arena(MapColor.COLOR_LIGHT_BLUE).lightLevel(s -> 10).noOcclusion().pushReaction(PushReaction.BLOCK)));
    /** The Trial Altar (decision G): obsidian-like (a diamond pickaxe; no piston moves it: a run is keyed by its position). */
    public static final DeferredBlock<TrialAltarBlock> TRIAL_ALTAR = Content.block("trial_altar",
            () -> new TrialAltarBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BLACK).strength(50f, 1200f)
                    .requiresCorrectToolForDrops().sound(SoundType.STONE).noOcclusion().pushReaction(PushReaction.BLOCK)),
            new Item.Properties().rarity(Rarity.RARE));
    /** The Trial Star (decision F): the rare material Evolution 2.0's highest stage needs; a first win per rush and tier pays one. */
    public static final DeferredItem<Item> TRIAL_STAR = Content.item("trial_star", () -> new Item(new Item.Properties().rarity(Rarity.EPIC).fireResistant()));

    static {
        Emc.set(TRIAL_STAR, 500_000_000L); // a reward's fixed value, above the Void Heart's (250,000,000)
    }

    /** Loads the class (its registrations): from the mod's constructor. */
    public static void init() {}
}

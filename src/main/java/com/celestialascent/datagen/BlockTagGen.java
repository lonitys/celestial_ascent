package com.celestialascent.datagen;

import com.celestialascent.CelestialAscent;
import com.celestialascent.economy.Economy;
import com.celestialascent.titans.Titans;
import net.minecraft.core.HolderLookup;
import net.minecraft.data.PackOutput;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.common.data.BlockTagsProvider;
import net.neoforged.neoforge.common.data.ExistingFileHelper;

import java.util.concurrent.CompletableFuture;

public class BlockTagGen extends BlockTagsProvider {
    public BlockTagGen(PackOutput out, CompletableFuture<HolderLookup.Provider> lookup, ExistingFileHelper files) {
        super(out, lookup, CelestialAscent.MODID, files);
    }

    @Override
    protected void addTags(HolderLookup.Provider lookup) {
        tag(BlockTags.MINEABLE_WITH_AXE).add(Economy.BANK_COUNTER.get(), Economy.SHOP_STALL.get(), Economy.QUEST_BOARD.get());
        tag(BlockTags.MINEABLE_WITH_PICKAXE).add(Economy.TITAN_ANVIL.get(), Economy.RELIC_PEDESTAL.get(), Economy.CELESTIAL_CRYSTAL.get(), Titans.TITAN_FORGE.get());
        tag(BlockTags.NEEDS_IRON_TOOL).add(Economy.TITAN_ANVIL.get(), Economy.RELIC_PEDESTAL.get());
        tag(BlockTags.NEEDS_DIAMOND_TOOL).add(Titans.TITAN_FORGE.get());
        tag(BlockTags.MINEABLE_WITH_PICKAXE).add(com.celestialascent.stars.Stars.STARSTONE.get(), com.celestialascent.stars.Stars.STARLIT_STARSTONE.get(), com.celestialascent.stars.Stars.STARSTONE_BRICKS.get(),
                com.celestialascent.stars.Stars.STARDUST_ORE.get(), com.celestialascent.stars.Stars.STAR_CRYSTAL.get(), com.celestialascent.stars.Stars.SKY_ALTAR.get(), com.celestialascent.abyss.Abyss.ABYSSAL_STONE.get(), com.celestialascent.abyss.Abyss.VOID_ESSENCE_ORE.get(),
                com.celestialascent.abyss.Abyss.VOID_INFUSER.get(), com.celestialascent.abyss.Abyss.ASCENSION_ALTAR.get(), com.celestialascent.empire.Empire.IMPERIAL_FORGE.get());
        tag(BlockTags.NEEDS_DIAMOND_TOOL).add(com.celestialascent.stars.Stars.STARDUST_ORE.get(), com.celestialascent.abyss.Abyss.VOID_ESSENCE_ORE.get(), com.celestialascent.stars.Stars.SKY_ALTAR.get(),
                com.celestialascent.abyss.Abyss.VOID_INFUSER.get(), com.celestialascent.abyss.Abyss.ASCENSION_ALTAR.get(), com.celestialascent.empire.Empire.IMPERIAL_FORGE.get());
        tag(BlockTags.DRAGON_IMMUNE).add(com.celestialascent.empire.Empire.PYLON.get(), com.celestialascent.empire.Empire.IMPERIAL_BARRIER.get(), com.celestialascent.empire.Empire.THRONE.get(), com.celestialascent.stars.Stars.STAR_GATE_FRAME.get(),
                com.celestialascent.stars.Stars.STAR_GATE_PEDESTAL.get(), com.celestialascent.stars.Stars.STAR_PORTAL.get());
        // Ruins 2.0: the lore tablet, and what the ruins' decay (block_rot) may take away: trims, never walls or floors.
        tag(BlockTags.MINEABLE_WITH_PICKAXE).add(com.celestialascent.ruins.Ruins.LORE_TABLET.get());
        tag(BlockTags.NEEDS_IRON_TOOL).add(com.celestialascent.ruins.Ruins.LORE_TABLET.get());
        // B2a: the Ascension trophy breaks fastest with a pickaxe, and with any tool or none it drops itself.
        tag(BlockTags.MINEABLE_WITH_PICKAXE).add(com.celestialascent.boss.ascension.AscensionItems.TROPHY.get());
        // B2b: the Trial's blocks break fastest with a pickaxe; the altar wants a diamond one, as obsidian.
        tag(BlockTags.MINEABLE_WITH_PICKAXE).add(com.celestialascent.trial.TrialItems.TRIAL_ALTAR.get(), com.celestialascent.trial.TrialItems.TRIAL_STONE.get(),
                com.celestialascent.trial.TrialItems.TRIAL_BRICKS.get(), com.celestialascent.trial.TrialItems.TRIAL_LAMP.get(),
                com.celestialascent.trial.TrialItems.RETURN_BEACON.get(), com.celestialascent.trial.TrialItems.RUSH_TROPHY.get());
        tag(BlockTags.NEEDS_DIAMOND_TOOL).add(com.celestialascent.trial.TrialItems.TRIAL_ALTAR.get());
        tag(BlockTags.MINEABLE_WITH_PICKAXE).add(com.celestialascent.zenith.ZenithBlocks.ZENITH_STONE.get(), com.celestialascent.zenith.ZenithBlocks.ZENITH_SEAM_STONE.get(),
                com.celestialascent.zenith.ZenithBlocks.ZENITH_BRICKS.get(), com.celestialascent.zenith.ZenithBlocks.ZENITH_LAMP.get()); // B3a
        // What block_rot may take from a ruin: rails and bars, never stairs or slabs (roofs, arches and landings are built of
        // them, and one rotted stair would leave the rest of its row hanging). tools/ruins/checks.py reads this tag.
        tag(com.celestialascent.ruins.Ruins.FRAGILE).addTags(BlockTags.WALLS)
                .add(Blocks.IRON_BARS, Blocks.CHAIN, Blocks.GLASS_PANE);
        // What a ruin's skirt may cut and copy (RuinSkirtPiece): the ground the world generates, never what is built or grown
        // on it. Powder snow and ice are copied as snow blocks, ores as their stone; suspicious sand has a block entity and is
        // left alone anyway.
        tag(com.celestialascent.ruins.Ruins.SKIRT_GROUND)
                .addTags(BlockTags.DIRT, BlockTags.SAND, BlockTags.BASE_STONE_OVERWORLD, BlockTags.BASE_STONE_NETHER, BlockTags.NYLIUM,
                        BlockTags.TERRACOTTA, BlockTags.ICE, BlockTags.COAL_ORES, BlockTags.IRON_ORES, BlockTags.COPPER_ORES, BlockTags.GOLD_ORES,
                        BlockTags.REDSTONE_ORES, BlockTags.EMERALD_ORES, BlockTags.LAPIS_ORES, BlockTags.DIAMOND_ORES,
                        net.neoforged.neoforge.common.Tags.Blocks.SANDS, net.neoforged.neoforge.common.Tags.Blocks.GRAVELS)
                .add(Blocks.GRAVEL, Blocks.CLAY, Blocks.CALCITE, Blocks.SNOW_BLOCK, Blocks.POWDER_SNOW, Blocks.SANDSTONE, Blocks.RED_SANDSTONE,
                        Blocks.SMOOTH_BASALT, Blocks.DRIPSTONE_BLOCK, Blocks.SOUL_SAND, Blocks.SOUL_SOIL, Blocks.END_STONE, Blocks.MAGMA_BLOCK,
                        Blocks.NETHER_QUARTZ_ORE);
        Titans.ALTARS.values().forEach(a -> tag(BlockTags.DRAGON_IMMUNE).add(a.get()));
        Titans.ALTARS.values().forEach(a -> tag(BlockTags.WITHER_IMMUNE).add(a.get()));

        // Blocks no boss ever changes with an arena edit (spec 1.7): what the wither cannot break (bedrock, end portals,
        // barriers, command and structure blocks, ...), portals, spawners, respawn anchors and lodestones (players' own
        // anchors), and every altar, pedestal, gate and shrine core of ours. Not the dragon's list: bosses may change end
        // stone, obsidian and iron bars (ArenaEdits keeps obsidian beside a portal). Unbreakable blocks and blocks with a
        // block entity are refused anyway.
        var arena = tag(com.celestialascent.boss.ArenaEdits.PROTECTED)
                .addTags(BlockTags.WITHER_IMMUNE, BlockTags.PORTALS)
                .add(Blocks.SPAWNER, Blocks.TRIAL_SPAWNER, Blocks.VAULT, Blocks.REINFORCED_DEEPSLATE, Blocks.END_PORTAL_FRAME,
                        Blocks.RESPAWN_ANCHOR, Blocks.LODESTONE,
                        com.celestialascent.stars.Stars.STAR_GATE_FRAME.get(), com.celestialascent.stars.Stars.STAR_GATE_PEDESTAL.get(),
                        com.celestialascent.stars.Stars.STAR_PORTAL.get(), com.celestialascent.stars.Stars.SKY_ALTAR.get(),
                        com.celestialascent.abyss.Abyss.ASCENSION_ALTAR.get(), com.celestialascent.empire.Empire.PYLON.get(),
                        com.celestialascent.empire.Empire.IMPERIAL_BARRIER.get(), com.celestialascent.empire.Empire.THRONE.get(),
                        Economy.RELIC_PEDESTAL.get());
        Titans.ALTARS.values().forEach(a -> arena.add(a.get())); // the titans' shrine cores
        com.celestialascent.boss.SummonAltarBlock.ALL.forEach(a -> arena.add(a.get())); // the Seraph, Leviathan and Herald altars
        arena.add(com.celestialascent.trial.TrialItems.TRIAL_ALTAR.get(), com.celestialascent.trial.TrialItems.RETURN_BEACON.get()); // B2b

        // Ground a push or a descent must never come down on (SafePush): it burns whoever lands there. Campfires count only
        // while lit (SafePush checks). The framework names no lane's block: the Sun Herald's sun fire is added here.
        tag(com.celestialascent.boss.SafePush.UNSAFE_LANDING)
                .addTags(BlockTags.FIRE, BlockTags.CAMPFIRES)
                .add(Blocks.LAVA, Blocks.MAGMA_BLOCK, com.celestialascent.stars.Stars.SUN_FIRE.get());
        // What the Ender Colossus's dodge never steps into or onto (ArmorPowers): all of that, and what hurts or holds whoever
        // only touches it. The pushes keep the list above: they may end beside a cactus.
        tag(com.celestialascent.evolution.socket.ArmorPowers.UNSAFE_STEP)
                .addTag(com.celestialascent.boss.SafePush.UNSAFE_LANDING)
                .add(Blocks.SWEET_BERRY_BUSH, Blocks.CACTUS, Blocks.WITHER_ROSE, Blocks.POWDER_SNOW, Blocks.COBWEB, Blocks.END_PORTAL);

        // What the Tide Titan's tide may wash over (its water or reef wall go there as edits and come back after it): low,
        // single-block natural plants and the snow layer. Not BlockTags.REPLACEABLE or FLOWERS: they hold water, lava,
        // fire, light, waterloggables, leaves and tall plants (the edit refuses a two-block half, which would take the
        // whole layer to the field). Anything else in the way shrinks the pool.
        tag(com.celestialascent.titans.TideTitan.WASHABLE)
                .addTag(BlockTags.SMALL_FLOWERS)
                .add(Blocks.SHORT_GRASS, Blocks.FERN, Blocks.DEAD_BUSH, Blocks.SNOW);

        // Natural ground a boss may cover or replace as the top of its arena (the Frost Titan's freeze, ...): what the
        // world generates as its surface. Terracotta and sandstone are left out, as they are common in builds; plain
        // stone or dirt someone built with still counts (it is restored after the fight like every edit). Blocks with a
        // block entity (suspicious sand) are refused by the arena edit anyway.
        tag(com.celestialascent.boss.ArenaEdits.NATURAL_GROUND)
                .addTags(BlockTags.DIRT, BlockTags.SAND, BlockTags.BASE_STONE_OVERWORLD, BlockTags.BASE_STONE_NETHER, BlockTags.NYLIUM)
                .add(Blocks.GRAVEL, Blocks.CLAY, Blocks.CALCITE, Blocks.SNOW_BLOCK, Blocks.SOUL_SAND, Blocks.SOUL_SOIL, Blocks.END_STONE);
        // B2b (decision A1): the Trial's floor top is natural ground, so the Frost Titan's freeze and the Magma Titan's cracks act
        // on it there. Starstone stays out (it is the Fallen Stars' building stone). B3a (decision C): the Zenith's stone and seam
        // stone likewise, so the realms act on its floor; its bricks and lamps do not.
        tag(com.celestialascent.boss.ArenaEdits.NATURAL_GROUND).add(com.celestialascent.trial.TrialItems.TRIAL_STONE.get(),
                com.celestialascent.zenith.ZenithBlocks.ZENITH_STONE.get(), com.celestialascent.zenith.ZenithBlocks.ZENITH_SEAM_STONE.get());

        // The multitool mines what a pickaxe, an axe and a shovel mine; our ores count as ores (ore sense, mods).
        tag(com.celestialascent.weapons.Weapons.MULTITOOL_MINEABLE).addTags(BlockTags.MINEABLE_WITH_PICKAXE, BlockTags.MINEABLE_WITH_AXE, BlockTags.MINEABLE_WITH_SHOVEL);
        tag(Tags.Blocks.ORES).add(com.celestialascent.stars.Stars.STARDUST_ORE.get(), com.celestialascent.abyss.Abyss.VOID_ESSENCE_ORE.get());

        // Blocks that only exist where someone built (or inside structures): the retrogen never builds over them.
        tag(com.celestialascent.retrogen.SiteCheck.PLAYER_MADE)
                .addTags(BlockTags.BEDS, BlockTags.PLANKS, BlockTags.WOOL, BlockTags.WOOL_CARPETS, BlockTags.DOORS, BlockTags.TRAPDOORS,
                        BlockTags.FENCES, BlockTags.FENCE_GATES, BlockTags.ALL_SIGNS, BlockTags.BANNERS, BlockTags.RAILS, BlockTags.SHULKER_BOXES,
                        BlockTags.CANDLES, BlockTags.BUTTONS, BlockTags.PRESSURE_PLATES, BlockTags.SLABS, BlockTags.STAIRS, BlockTags.WALLS,
                        BlockTags.CAULDRONS, BlockTags.FLOWER_POTS, BlockTags.ANVIL, BlockTags.CAMPFIRES,
                        Tags.Blocks.GLASS_BLOCKS, Tags.Blocks.GLASS_PANES, Tags.Blocks.CHESTS, Tags.Blocks.BARRELS, Tags.Blocks.CONCRETES,
                        Tags.Blocks.GLAZED_TERRACOTTAS)
                .add(Blocks.CRAFTING_TABLE, Blocks.CRAFTER, Blocks.FURNACE, Blocks.BLAST_FURNACE, Blocks.SMOKER, Blocks.ENCHANTING_TABLE,
                        Blocks.BOOKSHELF, Blocks.CHISELED_BOOKSHELF, Blocks.BREWING_STAND, Blocks.HOPPER, Blocks.DROPPER, Blocks.DISPENSER,
                        Blocks.OBSERVER, Blocks.PISTON, Blocks.STICKY_PISTON, Blocks.REDSTONE_WIRE, Blocks.REDSTONE_TORCH, Blocks.REDSTONE_WALL_TORCH,
                        Blocks.REPEATER, Blocks.COMPARATOR, Blocks.LEVER, Blocks.TARGET, Blocks.DAYLIGHT_DETECTOR, Blocks.TNT, Blocks.TORCH,
                        Blocks.WALL_TORCH, Blocks.SOUL_TORCH, Blocks.SOUL_WALL_TORCH, Blocks.LANTERN, Blocks.SOUL_LANTERN, Blocks.FARMLAND,
                        Blocks.BEACON, Blocks.JUKEBOX, Blocks.NOTE_BLOCK, Blocks.LOOM, Blocks.CARTOGRAPHY_TABLE, Blocks.FLETCHING_TABLE,
                        Blocks.SMITHING_TABLE, Blocks.GRINDSTONE, Blocks.STONECUTTER, Blocks.COMPOSTER, Blocks.LECTERN, Blocks.BELL,
                        Blocks.RESPAWN_ANCHOR, Blocks.LODESTONE, Blocks.SCAFFOLDING, Blocks.LADDER, Blocks.IRON_BARS, Blocks.CHAIN, Blocks.END_ROD,
                        Blocks.ENDER_CHEST, Blocks.CAKE, Blocks.BRICKS, Blocks.STONE_BRICKS, Blocks.MOSSY_STONE_BRICKS, Blocks.CRACKED_STONE_BRICKS,
                        Blocks.NETHER_BRICKS, Blocks.RED_NETHER_BRICKS, Blocks.PURPUR_BLOCK, Blocks.PURPUR_PILLAR, Blocks.END_STONE_BRICKS,
                        Blocks.SMOOTH_STONE, Blocks.POLISHED_ANDESITE, Blocks.POLISHED_DIORITE, Blocks.POLISHED_GRANITE, Blocks.POLISHED_DEEPSLATE,
                        Blocks.POLISHED_BLACKSTONE, Blocks.POLISHED_BLACKSTONE_BRICKS, Blocks.QUARTZ_BLOCK, Blocks.SMOOTH_QUARTZ, Blocks.SEA_LANTERN,
                        Blocks.IRON_BLOCK, Blocks.GOLD_BLOCK, Blocks.DIAMOND_BLOCK, Blocks.EMERALD_BLOCK, Blocks.NETHERITE_BLOCK, Blocks.LAPIS_BLOCK,
                        Blocks.REDSTONE_BLOCK,
                        Economy.BANK_COUNTER.get(), Economy.SHOP_STALL.get(), Economy.QUEST_BOARD.get(), Economy.TITAN_ANVIL.get(),
                        Economy.RELIC_PEDESTAL.get(), Titans.TITAN_FORGE.get(), com.celestialascent.empire.Empire.IMPERIAL_FORGE.get(),
                        com.celestialascent.stars.Stars.SKY_ALTAR.get(), com.celestialascent.abyss.Abyss.VOID_INFUSER.get(),
                        com.celestialascent.abyss.Abyss.ASCENSION_ALTAR.get());
    }
}

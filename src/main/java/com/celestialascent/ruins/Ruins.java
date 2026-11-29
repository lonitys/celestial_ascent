package com.celestialascent.ruins;

import com.celestialascent.core.CAReg;
import com.celestialascent.core.Content;
import com.mojang.serialization.Codec;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorType;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;

/**
 * Ruins 2.0: the boss ruins as complexes. Registers the ruin structure type ({@link RuinStructure}), its processors
 * ({@link FoundationProcessor}, {@link CoverProcessor}, {@link StepsProcessor}), the lore tablet ({@link LoreTabletBlock})
 * and the per-player inscriptions ({@link Lore}). The ruins themselves are data, written by tools/ruins.
 */
@EventBusSubscriber(modid = com.celestialascent.CelestialAscent.MODID)
public final class Ruins {
    private Ruins() {}

    public static void init() {}

    public static final DeferredHolder<StructureType<?>, StructureType<RuinStructure>> RUIN =
            CAReg.STRUCTURE_TYPES.register("ruin", () -> () -> RuinStructure.CODEC);

    public static final DeferredHolder<StructureProcessorType<?>, StructureProcessorType<FoundationProcessor>> FOUNDATION =
            CAReg.STRUCTURE_PROCESSORS.register("foundation", () -> () -> FoundationProcessor.CODEC);
    public static final DeferredHolder<StructureProcessorType<?>, StructureProcessorType<CoverProcessor>> COVER =
            CAReg.STRUCTURE_PROCESSORS.register("cover", () -> () -> CoverProcessor.CODEC);
    /** The terrain skirt of a ruin's start ({@link RuinSkirtPiece}), saved with the chunk like any structure piece. */
    public static final DeferredHolder<net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType, net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType> SKIRT_PIECE =
            CAReg.STRUCTURE_PIECES.register("ruin_skirt", () -> (net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType.ContextlessType) RuinSkirtPiece::new);

    public static final DeferredHolder<StructureProcessorType<?>, StructureProcessorType<StepsProcessor>> STEPS =
            CAReg.STRUCTURE_PROCESSORS.register("terrain_steps", () -> () -> StepsProcessor.CODEC);

    /** What a ruin's decay (vanilla block_rot in the processor lists) may take away: walls (rails), bars, chains, panes. Never stairs or slabs. */
    public static final net.minecraft.tags.TagKey<net.minecraft.world.level.block.Block> FRAGILE = net.minecraft.tags.TagKey.create(
            net.minecraft.core.registries.Registries.BLOCK, net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(com.celestialascent.CelestialAscent.MODID, "ruin_fragile"));

    /** A lore tablet item's inscription id (kept when mined, set again when placed). */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<String>> LORE =
            CAReg.COMPONENTS.registerComponentType("lore", b -> b.persistent(Codec.STRING).networkSynchronized(ByteBufCodecs.STRING_UTF8));

    public static final DeferredBlock<LoreTabletBlock> LORE_TABLET = Content.block("lore_tablet", () -> new LoreTabletBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.DEEPSLATE).strength(25f, 1200f).requiresCorrectToolForDrops()
                    .sound(SoundType.DEEPSLATE_BRICKS).noOcclusion().lightLevel(s -> 5).pushReaction(PushReaction.BLOCK)));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<LoreTabletBlockEntity>> LORE_TABLET_BE =
            CAReg.BLOCK_ENTITIES.register("lore_tablet", () -> BlockEntityType.Builder.of(LoreTabletBlockEntity::new, LORE_TABLET.get()).build(null));

    static {
        Lore.TYPE.getClass();
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent e) {
        if (e.getEntity() instanceof ServerPlayer sp) Lore.sync(sp, "");
    }

    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent e) {
        if (e.getEntity() instanceof ServerPlayer sp) Lore.sync(sp, "");
    }
}

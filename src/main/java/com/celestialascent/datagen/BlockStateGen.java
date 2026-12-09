package com.celestialascent.datagen;

import com.celestialascent.CelestialAscent;
import com.celestialascent.abyss.Abyss;
import com.celestialascent.abyss.AbyssalStoneBlock;
import com.celestialascent.core.Content;
import com.celestialascent.core.FacingBlock;
import com.celestialascent.empire.Empire;
import com.celestialascent.empire.PylonBlock;
import com.celestialascent.stars.StarGatePedestalBlock;
import com.celestialascent.stars.Stars;
import com.celestialascent.titans.Titans;
import com.celestialascent.trial.TrialItems;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.data.PackOutput;
import net.minecraft.world.level.block.AmethystClusterBlock;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.client.model.generators.BlockStateProvider;
import net.neoforged.neoforge.client.model.generators.ConfiguredModel;
import net.neoforged.neoforge.client.model.generators.ModelFile;
import net.neoforged.neoforge.common.data.ExistingFileHelper;

import java.util.Set;

/** Blockstates. Shaped block models are authored by tools/art; simple cubes are generated here. */
public class BlockStateGen extends BlockStateProvider {
    /** Blocks skipped in lenient mode (their item models are skipped too). */
    public static final java.util.Set<String> SKIPPED = new java.util.HashSet<>();

    public BlockStateGen(PackOutput out, ExistingFileHelper files) {
        super(out, CelestialAscent.MODID, files);
    }

    private static String name(Block b) {
        return BuiltInRegistries.BLOCK.getKey(b).getPath();
    }

    private ModelFile existing(String name) {
        return models().getExistingFile(modLoc("block/" + name));
    }

    /** Blocks whose decorative top floats: the blockstate uses the model without it (tools/split_floating.py). */
    private static final Set<String> FLOATING = Set.of("frost_altar", "tide_altar", "storm_altar", "magma_altar", "seraph_altar",
            "leviathan_altar", "herald_altar", "sky_altar", "void_infuser", "ascension_altar", "relic_pedestal", "celestial_crystal");

    private ModelFile placed(String name) {
        return existing(FLOATING.contains(name) ? name + "_base" : name);
    }

    /** -Dcelestialascent.datagen.lenient=true skips blocks whose art is not finished yet. */
    static final boolean LENIENT = Boolean.getBoolean("celestialascent.datagen.lenient");

    private boolean ready(String model, String... textures) {
        if (!LENIENT) return true;
        var files = models().existingFileHelper;
        if (model != null && !files.exists(modLoc("block/" + model), net.minecraft.server.packs.PackType.CLIENT_RESOURCES, ".json", "models")) return false;
        for (String t : textures) {
            if (!files.exists(modLoc("block/" + t), net.minecraft.server.packs.PackType.CLIENT_RESOURCES, ".png", "textures")) return false;
        }
        return true;
    }

    @Override
    protected void registerStatesAndModels() {
        Set<Block> cubes = Set.of(Stars.STARSTONE.get(), Stars.STARLIT_STARSTONE.get(), Stars.STARSTONE_BRICKS.get(), Stars.STARDUST_ORE.get(),
                Stars.STAR_GATE_FRAME.get(), Abyss.VOID_ESSENCE_ORE.get());
        for (var holder : Content.BLOCKS) {
            Block block = holder.get();
            String name = name(block);
            boolean generated = cubes.contains(block) || block == Empire.IMPERIAL_BARRIER.get() || block instanceof AmethystClusterBlock;
            if (block instanceof AbyssalStoneBlock ? !ready(null, name, name + "_crack1", name + "_crack2", name + "_crack3")
                    : generated ? !ready(null, name)
                    : block instanceof PylonBlock ? !ready(name) || !ready(name + "_restored")
                    : block instanceof StarGatePedestalBlock ? !ready(name) || !ready(name + "_head")
                    : block instanceof com.celestialascent.trial.RushTrophyBlock ? !ready(name + "_titans")
                    : block instanceof com.celestialascent.zenith.ZenithLampBlock ? !ready(null, name + "_elements_on")
                    : !ready(name)) {
                SKIPPED.add(name);
                continue;
            }
            if (cubes.contains(block)) {
                simpleBlock(block);
            } else if (block == Empire.IMPERIAL_BARRIER.get()) {
                simpleBlock(block, models().cubeAll(name, modLoc("block/" + name)).renderType("translucent"));
            } else if (block instanceof PylonBlock) {
                ModelFile broken = existing(name), restored = existing(name + "_restored_base");
                getVariantBuilder(block).forAllStates(st -> ConfiguredModel.builder().modelFile(st.getValue(PylonBlock.RESTORED) ? restored : broken).build());
            } else if (block instanceof StarGatePedestalBlock) {
                ModelFile plain = existing(name), head = existing(name + "_head_base");
                getVariantBuilder(block).forAllStates(st -> ConfiguredModel.builder()
                        .modelFile(st.getValue(StarGatePedestalBlock.HEAD) ? head : plain)
                        .rotationY(((int) st.getValue(FacingBlock.FACING).toYRot() + 180) % 360).build());
            } else if (block instanceof AbyssalStoneBlock) {
                ModelFile[] stages = new ModelFile[4];
                for (int i = 0; i < 4; i++) {
                    String n = i == 0 ? name : name + "_crack" + i;
                    stages[i] = models().cubeAll(n, modLoc("block/" + n));
                }
                getVariantBuilder(block).forAllStates(st -> ConfiguredModel.builder().modelFile(stages[st.getValue(AbyssalStoneBlock.CRACK)]).build());
            } else if (block instanceof AmethystClusterBlock) {
                ModelFile cross = models().cross(name, modLoc("block/" + name)).renderType("cutout");
                getVariantBuilder(block).forAllStatesExcept(st -> {
                    Direction d = st.getValue(AmethystClusterBlock.FACING);
                    int x = d == Direction.DOWN ? 180 : d == Direction.UP ? 0 : 90;
                    int y = switch (d) { case EAST -> 90; case SOUTH -> 180; case WEST -> 270; default -> 0; };
                    return ConfiguredModel.builder().modelFile(cross).rotationX(x).rotationY(y).build();
                }, AmethystClusterBlock.WATERLOGGED);
            } else if (block instanceof com.celestialascent.trial.RushTrophyBlock) {
                // B2b: one model per rush (its emblem), turned with its facing; the tier is the frame's tint (client.TrialClient).
                getVariantBuilder(block).forAllStates(st -> ConfiguredModel.builder()
                        .modelFile(existing(name + "_" + st.getValue(com.celestialascent.trial.RushTrophyBlock.RUSH).key()))
                        .rotationY(((int) st.getValue(FacingBlock.FACING).toYRot() + 180) % 360).build());
            } else if (block instanceof com.celestialascent.zenith.ZenithLampBlock) {
                // B3a: one model per realm, dark or lit (a gate's lamp lights with its realm, decision E8); the item shows the Elements' lamp lit
                models().cubeAll(name, modLoc("block/" + name + "_elements_on"));
                getVariantBuilder(block).forAllStates(st -> {
                    String n = name + "_" + st.getValue(com.celestialascent.zenith.ZenithLampBlock.REALM).getSerializedName()
                            + (st.getValue(com.celestialascent.zenith.ZenithLampBlock.LIT) ? "_on" : "");
                    return ConfiguredModel.builder().modelFile(models().cubeAll(n, modLoc("block/" + n))).build();
                });
            } else if (block instanceof FacingBlock) {
                horizontalBlock(block, placed(name));
            } else if (block == TrialItems.TRIAL_STONE.get()) {
                // the arena floor: one model in four turns (vanilla's random variant list), so its tiling does not repeat
                ModelFile stone = placed(name);
                simpleBlock(block, ConfiguredModel.builder().modelFile(stone)
                        .nextModel().modelFile(stone).rotationY(90)
                        .nextModel().modelFile(stone).rotationY(180)
                        .nextModel().modelFile(stone).rotationY(270).build());
            } else {
                simpleBlock(block, placed(name));
            }
        }
        simpleBlock(Titans.COOLED_MAGMA.get(), models().cubeAll("cooled_magma", mcLoc("block/magma")));
        if (ready("star_portal")) simpleBlock(Stars.STAR_PORTAL.get(), existing("star_portal"));
    }
}

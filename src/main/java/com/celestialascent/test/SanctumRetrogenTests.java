package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.retrogen.OldSanctums;
import com.celestialascent.ruins.RuinPlacer;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer;
import net.minecraft.world.level.levelgen.structure.pools.StructurePoolElement;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;
import net.minecraft.world.level.levelgen.structure.templatesystem.LiquidSettings;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.HashMap;
import java.util.List;

/**
 * The sanctums in old worlds (R-2c): the retrogen builds no new sanctum (the shared {@code fallen_sanctums} set) into
 * explored land where an old one (its own old set's grid, the legacy {@code stars/<name>} pieces) stands within a cell.
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class SanctumRetrogenTests {
    private SanctumRetrogenTests() {}

    /**
     * A synthetic old seraph sanctum's start on its old grid near X 64000, Z 12000: a new cell whose spot lies within 11
     * chunks of it is skipped, one 13 away is not, and a start of the new templates in the same chunk keeps nothing off.
     */
    @GameTest(template = CoreTests.FLOOR, batch = "retrogen")
    public static void newSanctumCellsKeepOffOldSanctums(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        long seed = level.getSeed();
        OldSanctums.Old old = OldSanctums.OLD.get(0);
        int s = old.placement().spacing();
        ChunkPos o = old.placement().getPotentialStructureChunk(seed, Math.floorDiv(64000 >> 4, s) * s, Math.floorDiv(12000 >> 4, s) * s);
        Structure seraph = RuinPlacer.structure(level, old.structure()).orElseThrow().value();
        LevelChunk chunk = level.getChunk(o.x, o.z);
        var before = new HashMap<>(chunk.getAllStarts());
        try {
            chunk.setStartForStructure(seraph, start(level, seraph, o, "celestialascent:stars/seraph_sanctum"));
            CoreTests.eq(h, o, OldSanctums.near(level, seed, o), "the old sanctum's own chunk");
            CoreTests.eq(h, o, OldSanctums.near(level, seed, new ChunkPos(o.x + 11, o.z - 7)), "a new spot 11 chunks away: within a cell");
            CoreTests.eq(h, null, OldSanctums.near(level, seed, new ChunkPos(o.x - 13, o.z)), "a new spot 13 chunks away");
            chunk.setStartForStructure(seraph, start(level, seraph, o, "celestialascent:ruins/seraph/core_a"));
            CoreTests.eq(h, null, OldSanctums.near(level, seed, o), "a new sanctum's start is no old sanctum");
        } finally {
            chunk.setAllStarts(before);
        }
        h.succeed();
    }

    private static StructureStart start(ServerLevel level, Structure structure, ChunkPos at, String template) {
        StructurePoolElement element = StructurePoolElement.single(template).apply(StructureTemplatePool.Projection.RIGID);
        BlockPos pos = at.getWorldPosition().atY(120);
        var piece = new PoolElementStructurePiece(level.getStructureManager(), element, pos, 0, Rotation.NONE,
                new BoundingBox(pos.getX(), 100, pos.getZ(), pos.getX() + 24, 140, pos.getZ() + 24), LiquidSettings.APPLY_WATERLOGGING);
        return new StructureStart(structure, at, 0, new PiecesContainer(List.of(piece)));
    }
}

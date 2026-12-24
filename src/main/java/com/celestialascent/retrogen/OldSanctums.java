package com.celestialascent.retrogen;

import com.celestialascent.ruins.RuinAudit;
import com.celestialascent.ruins.RuinPlacer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadType;

import java.util.List;

/**
 * The sanctums of worlds made before Ruins 2.0 (R-2c). Each sanctum had its own structure set (spacing 18, separation 7);
 * now the three share {@code fallen_sanctums} (spacing 11), whose cells in explored Fallen Stars land the retrogen would fill
 * with new floating sanctums, also where an old one stands (buried in the starstone at y 100 to 140, its pieces the legacy
 * {@code stars/<name>} templates). A new cell is skipped when an old sanctum's start lies within one of its cells
 * ({@link #CHUNKS} chunks) of its spot: found on the old sets' grids (their placement is known), in chunks that exist.
 */
public final class OldSanctums {
    private OldSanctums() {}

    /** The new set whose cells this guards. */
    public static final ResourceLocation SET = ResourceLocation.fromNamespaceAndPath("celestialascent", "fallen_sanctums");

    /** How near (chunks, Chebyshev: one of the new set's cells) an old sanctum keeps a new one off. */
    public static final int CHUNKS = 11;

    /** An old sanctum's structure and its old set's placement. */
    public record Old(String structure, RandomSpreadStructurePlacement placement) {}

    public static final List<Old> OLD = List.of(
            new Old("seraph_sanctum", new RandomSpreadStructurePlacement(18, 7, RandomSpreadType.LINEAR, 715263101)),
            new Old("leviathan_sanctum", new RandomSpreadStructurePlacement(18, 7, RandomSpreadType.LINEAR, 715263102)),
            new Old("herald_sanctum", new RandomSpreadStructurePlacement(18, 7, RandomSpreadType.LINEAR, 715263103)));

    /**
     * Where an old sanctum's start stands within {@link #CHUNKS} chunks of {@code origin} (a chunk on an old set's grid that
     * exists and holds that sanctum's start built of legacy pieces), or null if none does. {@code seed}: the world's.
     */
    public static ChunkPos near(ServerLevel level, long seed, ChunkPos origin) {
        for (Old old : OLD) {
            var structure = RuinPlacer.structure(level, old.structure()).orElse(null);
            if (structure == null) continue;
            int s = old.placement().spacing();
            for (int cx = Math.floorDiv(origin.x - CHUNKS, s); cx <= Math.floorDiv(origin.x + CHUNKS, s); cx++) {
                for (int cz = Math.floorDiv(origin.z - CHUNKS, s); cz <= Math.floorDiv(origin.z + CHUNKS, s); cz++) {
                    ChunkPos o = old.placement().getPotentialStructureChunk(seed, cx * s, cz * s);
                    if (Math.max(Math.abs(o.x - origin.x), Math.abs(o.z - origin.z)) > CHUNKS) continue;
                    if (Retrogen.chunkState(level, o) == Retrogen.ChunkState.MISSING) continue; // never generated: nothing old there
                    ChunkAccess chunk = level.getChunk(o.x, o.z, ChunkStatus.STRUCTURE_STARTS, true); // from disk
                    if (chunk == null) continue;
                    StructureStart start = chunk.getStartForStructure(structure.value());
                    if (start != null && start.isValid() && legacy(start)) return o;
                }
            }
        }
        return null;
    }

    /** Whether a start is built of the old one-piece templates ({@code celestialascent:stars/...}). */
    static boolean legacy(StructureStart start) {
        for (StructurePiece p : start.getPieces()) if (RuinAudit.name(p).contains(":stars/")) return true;
        return false;
    }
}

package com.celestialascent.ruins;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.LongArrayTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;

import java.util.ArrayList;
import java.util.List;

/**
 * The terrain skirt of a ruin ({@code "skirt"} in the ruin's structure JSON, {@link RuinStructure.SkirtRules}): it blends
 * the land into the ruin's rigid surface pieces, so no bank, cliff or cut face is left at their edges, and no square
 * outline either. It stands right after the core in the start's piece list, so it runs after the core and before the
 * paths (which follow the blended land) and the outer buildings (which stand on the pads it levels).
 *
 * <p>Every rigid surface piece (the core, and every building attached to a path) has a <em>footprint</em>: the columns its
 * template fills on its bottom layer (the core's footprint is irregular, so the blend has no square outline). Inside a
 * footprint the land is set to the piece's floor; outside, each footprint pulls the land toward its floor with a weight
 * that falls from 1 to 0 with the distance ({@link #pull}: over a span that grows with the height to make up, so the slope
 * stays under {@link #SLOPE} where the margin allows), and the column moves toward the floors by the strongest pull. A column is cut (its top block moved down) or filled (with the block under its top, then the
 * top block), so the blended land keeps the local surface: snow, grass, sand or stone. Columns under water are only ever
 * filled above the water, and nothing is cut below sea level, so no dry pit opens next to water.
 *
 * <p>Inside the core's footprint the core's own blocks are already in place: there the skirt only removes natural land
 * still standing above the core's ground layer in columns where the template has nothing above that layer (the
 * foundation processor fills below it).
 *
 * <p>Each column is computed from that column alone, so the result does not depend on the order chunks generate in. In
 * world generation the skirt also updates the chunk's world generation heightmaps, which placement does not (vanilla
 * features read them later); paths re-project themselves onto the land ({@link StepsProcessor}).
 */
public final class RuinSkirtPiece extends StructurePiece {
    /**
     * One rigid piece's footprint: the column box, the template's floor height, the blend margin, whether it is the core,
     * the footprint bits and (core only) the columns with template blocks above the bottom layer.
     */
    public record Footprint(int minX, int minZ, int sizeX, int sizeZ, int floorY, int margin, boolean core, long[] mask, long[] built) {
        public boolean inside(int x, int z) {
            return x >= minX && z >= minZ && x < minX + sizeX && z < minZ + sizeZ;
        }

        private static boolean bit(long[] bits, int i) {
            return (bits[i >> 6] >>> (i & 63) & 1L) != 0;
        }

        public boolean filled(int x, int z) {
            return inside(x, z) && bit(mask, (x - minX) * sizeZ + (z - minZ));
        }

        public boolean builtAbove(int x, int z) {
            return built.length > 0 && inside(x, z) && bit(built, (x - minX) * sizeZ + (z - minZ));
        }

        Footprint movedY(int dy) {
            return new Footprint(minX, minZ, sizeX, sizeZ, floorY + dy, margin, core, mask, built);
        }
    }

    /**
     * Block flags for the skirt's changes: clients told, no neighbour shape updates (a wall beside a cut column keeps its
     * shape, whichever chunk is placed first) and no neighbour updates (no sand falls, no water flows: world generation).
     */
    static final int FLAGS = net.minecraft.world.level.block.Block.UPDATE_CLIENTS | net.minecraft.world.level.block.Block.UPDATE_KNOWN_SHAPE;

    private List<Footprint> footprints;
    private final int maxCut, maxFill;
    /** Per footprint, the distance to it over its box grown by its margin (computed once, when first placed). */
    private float[][] weights;

    public RuinSkirtPiece(List<Footprint> footprints, int maxCut, int maxFill) {
        super(Ruins.SKIRT_PIECE.get(), 0, box(footprints, maxCut, maxFill));
        this.footprints = List.copyOf(footprints);
        this.maxCut = maxCut;
        this.maxFill = maxFill;
    }

    public RuinSkirtPiece(CompoundTag tag) {
        super(Ruins.SKIRT_PIECE.get(), tag);
        this.maxCut = tag.getInt("MaxCut");
        this.maxFill = tag.getInt("MaxFill");
        List<Footprint> out = new ArrayList<>();
        for (Tag t : tag.getList("Footprints", Tag.TAG_COMPOUND)) {
            CompoundTag f = (CompoundTag) t;
            out.add(new Footprint(f.getInt("X"), f.getInt("Z"), f.getInt("SX"), f.getInt("SZ"), f.getInt("Floor"), f.getInt("Margin"),
                    f.getBoolean("Core"), f.getLongArray("Mask"), f.getLongArray("Built")));
        }
        this.footprints = List.copyOf(out);
    }

    @Override
    protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
        tag.putInt("MaxCut", maxCut);
        tag.putInt("MaxFill", maxFill);
        ListTag list = new ListTag();
        for (Footprint f : footprints) {
            CompoundTag t = new CompoundTag();
            t.putInt("X", f.minX());
            t.putInt("Z", f.minZ());
            t.putInt("SX", f.sizeX());
            t.putInt("SZ", f.sizeZ());
            t.putInt("Floor", f.floorY());
            t.putInt("Margin", f.margin());
            t.putBoolean("Core", f.core());
            t.put("Mask", new LongArrayTag(f.mask()));
            t.put("Built", new LongArrayTag(f.built()));
            list.add(t);
        }
        tag.put("Footprints", list);
    }

    public List<Footprint> footprints() {
        return footprints;
    }

    private static BoundingBox box(List<Footprint> fps, int maxCut, int maxFill) {
        int minX = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
        int minY = Integer.MAX_VALUE, maxY = Integer.MIN_VALUE;
        for (Footprint f : fps) {
            minX = Math.min(minX, f.minX() - f.margin());
            minZ = Math.min(minZ, f.minZ() - f.margin());
            maxX = Math.max(maxX, f.minX() + f.sizeX() - 1 + f.margin());
            maxZ = Math.max(maxZ, f.minZ() + f.sizeZ() - 1 + f.margin());
            minY = Math.min(minY, f.floorY() - maxFill);
            maxY = Math.max(maxY, f.floorY() + maxCut);
        }
        return new BoundingBox(minX, minY, minZ, maxX, maxY, maxZ);
    }

    /**
     * The footprint of a rigid piece: the columns its template fills on its bottom layer, turned and placed like the
     * piece; for the core also the columns with template blocks above that layer.
     */
    public static Footprint footprint(StructureTemplateManager templates, PoolElementStructurePiece piece, int margin, boolean core) {
        StructureTemplate template = templates.get(ResourceLocation.parse(RuinAudit.name(piece))).orElse(null);
        if (template == null || template.palettes.isEmpty()) return null;
        BoundingBox b = piece.getBoundingBox();
        int sx = b.getXSpan(), sz = b.getZSpan();
        long[] mask = new long[(sx * sz + 63) >> 6], built = core ? new long[mask.length] : new long[0];
        int floor = Integer.MAX_VALUE;
        for (var info : template.palettes.get(0).blocks()) {
            if (info.state().isAir() || info.state().is(Blocks.STRUCTURE_VOID)) continue;
            BlockPos at = StructureTemplate.transform(info.pos(), Mirror.NONE, piece.getRotation(), BlockPos.ZERO).offset(piece.getPosition());
            int i = (at.getX() - b.minX()) * sz + (at.getZ() - b.minZ());
            if (i < 0 || i >= sx * sz) continue;
            if (info.pos().getY() == 0) {
                mask[i >> 6] |= 1L << (i & 63);
                floor = Math.min(floor, at.getY());
            } else if (core) {
                built[i >> 6] |= 1L << (i & 63);
            }
        }
        if (floor == Integer.MAX_VALUE) return null;
        return new Footprint(b.minX(), b.minZ(), sx, sz, floor, margin, core, mask, built);
    }

    /** Moves the core's footprint up or down with the core (retrogen lifts or lowers only the core to the real ground). */
    public void shiftCore(int dy) {
        List<Footprint> out = new ArrayList<>();
        for (Footprint f : footprints) out.add(f.core() ? f.movedY(dy) : f);
        footprints = List.copyOf(out);
        weights = null;
    }

    // ------------------------------------------------------------------ weights

    static float smoothstep(float t) {
        t = Math.max(0, Math.min(1, t));
        return t * t * (3 - 2 * t);
    }

    /** The distance (blocks) from every column around a footprint, out to its margin, to the footprint (chamfer, close to Euclidean). */
    static float[] distances(Footprint f) {
        int m = f.margin(), w = f.sizeX() + 2 * m, d = f.sizeZ() + 2 * m;
        final int INF = Integer.MAX_VALUE / 4;
        int[] dist = new int[w * d];
        for (int x = 0; x < w; x++) {
            for (int z = 0; z < d; z++) dist[x * d + z] = f.filled(f.minX() - m + x, f.minZ() - m + z) ? 0 : INF;
        }
        // Two-pass chamfer transform: 5 straight, 7 diagonal (in fifths of a block).
        for (int x = 0; x < w; x++) {
            for (int z = 0; z < d; z++) {
                int v = dist[x * d + z];
                if (x > 0) v = Math.min(v, dist[(x - 1) * d + z] + 5);
                if (z > 0) v = Math.min(v, dist[x * d + z - 1] + 5);
                if (x > 0 && z > 0) v = Math.min(v, dist[(x - 1) * d + z - 1] + 7);
                if (x > 0 && z < d - 1) v = Math.min(v, dist[(x - 1) * d + z + 1] + 7);
                dist[x * d + z] = v;
            }
        }
        for (int x = w - 1; x >= 0; x--) {
            for (int z = d - 1; z >= 0; z--) {
                int v = dist[x * d + z];
                if (x < w - 1) v = Math.min(v, dist[(x + 1) * d + z] + 5);
                if (z < d - 1) v = Math.min(v, dist[x * d + z + 1] + 5);
                if (x < w - 1 && z < d - 1) v = Math.min(v, dist[(x + 1) * d + z + 1] + 7);
                if (x < w - 1 && z > 0) v = Math.min(v, dist[(x + 1) * d + z - 1] + 7);
                dist[x * d + z] = v;
            }
        }
        float[] out = new float[w * d];
        for (int i = 0; i < out.length; i++) out[i] = dist[i] >= INF ? Float.MAX_VALUE : dist[i] / 5f;
        return out;
    }

    /**
     * The steepest the blend itself makes the land where the margin allows (blocks per block): with the land's own slope
     * on top it stays under 1, so no column ends up two blocks above its neighbour.
     */
    static final float SLOPE = 0.6f;

    /**
     * How strongly a footprint pulls a column {@code d} blocks from it whose land stands {@code rise} blocks above (or
     * below) the footprint's floor: 1 on the footprint, falling to 0 over a span that grows with the rise so the slope
     * stays at {@link #SLOPE} at most, up to the margin. The curve is a smoothstep where there is room and turns into a
     * straight ramp as the rise nears the margin (a rise over the margin's slope gets a ramp of rise over margin).
     */
    static float pull(float d, int rise, int margin) {
        if (d <= 0) return 1;
        int h = Math.abs(rise);
        if (h == 0) return d >= 1 ? 0 : 1;
        float span = Math.max(2, Math.min(margin, 1.5f / SLOPE * h + 1));
        if (d >= span) return 0;
        float t = d / span;
        // The mix's steepest slope is h / span * (1 + a / 2): a = 1 is a smoothstep, a = 0 a straight ramp.
        float a = Math.max(0, Math.min(1, 2 * (SLOPE * span / h - 1)));
        return 1 - ((1 - a) * t + a * smoothstep(t));
    }

    private float distance(int k, int x, int z) {
        Footprint f = footprints.get(k);
        int m = f.margin(), lx = x - (f.minX() - m), lz = z - (f.minZ() - m), d = f.sizeZ() + 2 * m;
        if (lx < 0 || lz < 0 || lx >= f.sizeX() + 2 * m || lz >= d) return Float.MAX_VALUE;
        return weights[k][lx * d + lz];
    }

    /**
     * The height (first free block above the ground) a column should get from the footprints' pull, given its own height
     * {@code h0}; NaN where no footprint reaches.
     */
    public double target(int x, int z, int h0) {
        if (weights == null) {
            float[][] w = new float[footprints.size()][];
            for (int k = 0; k < w.length; k++) w[k] = distances(footprints.get(k));
            weights = w;
        }
        // Where skirts overlap, the strongest pull decides how far the land moves (a sum would double the slope between two
        // footprints), toward the floors' mix weighted by their pulls.
        double total = 0, sum = 0, strongest = 0;
        for (int k = 0; k < footprints.size(); k++) {
            Footprint f = footprints.get(k);
            float d = distance(k, x, z);
            if (d >= f.margin()) continue;
            float w = pull(d, h0 - (f.floorY() + 1), f.margin());
            if (w <= 0) continue;
            total += w;
            sum += w * (f.floorY() + 1);
            strongest = Math.max(strongest, w);
        }
        if (total <= 0) return Double.NaN;
        return strongest * (sum / total) + (1 - strongest) * h0;
    }

    // ------------------------------------------------------------------ placing

    /** What the skirt sees of a column: its ground height (first free block), surface (water's top) and its top blocks. */
    record Column(int ground, int surface, BlockState top, BlockState filler) {
        boolean water() {
            return surface > ground;
        }
    }

    /** Blocks the skirt looks through for the ground: air, plants, snow layers, leaves and logs (not fluids). */
    static boolean open(BlockState s) {
        return s.isAir() || (s.canBeReplaced() && s.getFluidState().isEmpty()) || s.is(BlockTags.LEAVES) || s.is(BlockTags.LOGS);
    }

    static Column column(WorldGenLevel level, int x, int z) {
        int min = level.getMinBuildHeight();
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(x, level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - 1, z);
        while (p.getY() > min && open(level.getBlockState(p))) p.move(0, -1, 0);
        int surface = p.getY() + 1;
        while (p.getY() > min && !level.getBlockState(p).getFluidState().isEmpty()) p.move(0, -1, 0);
        int ground = p.getY() + 1;
        BlockState top = level.getBlockState(p), filler = level.getBlockState(p.move(0, -1, 0));
        if (!filler.isCollisionShapeFullBlock(level, p)) filler = top;
        return new Column(ground, surface, top, filler);
    }

    @Override
    public void postProcess(WorldGenLevel level, StructureManager structureManager, ChunkGenerator generator, RandomSource random, BoundingBox box,
                            ChunkPos chunkPos, BlockPos pivot) {
        int sea = generator.getSeaLevel();
        boolean worldgen = !(level instanceof ServerLevel);
        BlockState air = Blocks.AIR.defaultBlockState();
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        int x0 = Math.max(box.minX(), boundingBox.minX()), x1 = Math.min(box.maxX(), boundingBox.maxX());
        int z0 = Math.max(box.minZ(), boundingBox.minZ()), z1 = Math.min(box.maxZ(), boundingBox.maxZ());
        Footprint core = footprints.isEmpty() || !footprints.get(0).core() ? null : footprints.get(0);
        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) {
                int top = level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z);
                if (core != null && core.filled(x, z)) {
                    // The core is in place: only natural land above its ground layer goes, where its template has nothing there.
                    if (core.builtAbove(x, z) || top <= core.floorY() + 1) continue;
                    int from = core.floorY() + 1;
                    for (int y = top - 1; y >= from; y--) {
                        if (open(level.getBlockState(p.set(x, y, z))) || level.getBlockState(p).hasBlockEntity()) continue;
                        level.setBlock(p, air, FLAGS);
                    }
                    if (worldgen) updateWorldgenHeightmaps(level, x, z, top - 1, from, air, null);
                    continue;
                }
                Column c = column(level, x, z);
                double want = target(x, z, c.ground());
                if (Double.isNaN(want)) continue;
                int target = (int) Math.round(want);
                target = Math.max(c.ground() - maxCut, Math.min(c.ground() + maxFill, target));
                if (c.water()) {
                    if (target <= c.surface()) continue; // under water: left alone
                    fill(level, p, x, z, c.ground(), target, c);
                    if (worldgen) updateWorldgenHeightmaps(level, x, z, c.surface(), target, null, c.top());
                } else if (target < c.ground()) {
                    if (c.ground() > sea) target = Math.max(target, sea); // never below sea level: no dry pit beside water
                    if (target >= c.ground()) continue;
                    for (int y = top - 1; y >= target; y--) {
                        if (!level.getBlockState(p.set(x, y, z)).isAir()) level.setBlock(p, air, FLAGS);
                    }
                    level.setBlock(p.set(x, target - 1, z), c.top(), FLAGS);
                    if (worldgen) updateWorldgenHeightmaps(level, x, z, top - 1, target, air, c.top());
                } else if (target > c.ground()) {
                    fill(level, p, x, z, c.ground(), target, c);
                    if (worldgen) updateWorldgenHeightmaps(level, x, z, c.ground(), target, null, c.top());
                }
            }
        }
    }

    private static void fill(WorldGenLevel level, BlockPos.MutableBlockPos p, int x, int z, int ground, int target, Column c) {
        for (int y = ground - 1; y < target - 1; y++) level.setBlock(p.set(x, y, z), c.filler(), 2);
        level.setBlock(p.set(x, target - 1, z), c.top(), FLAGS);
        // Plants or snow that stood on the old top would now be buried: they were replaced by the fill above.
    }

    /**
     * Placement updates only a proto chunk's final heightmaps; the world generation ones (which features after the
     * structures read, and terrain matching pieces) are brought up to date here: lowered after a cut (from {@code from}
     * down), raised to {@code target} after a fill.
     */
    private static void updateWorldgenHeightmaps(WorldGenLevel level, int x, int z, int from, int target, BlockState cut, BlockState top) {
        ChunkAccess chunk = level.getChunk(x >> 4, z >> 4);
        for (Heightmap.Types type : new Heightmap.Types[]{Heightmap.Types.WORLD_SURFACE_WG, Heightmap.Types.OCEAN_FLOOR_WG}) {
            Heightmap hm = chunk.getOrCreateHeightmapUnprimed(type);
            if (cut != null) {
                for (int y = from; y >= target; y--) hm.update(x & 15, y, z & 15, cut);
            }
            if (top != null) hm.update(x & 15, target - 1, z & 15, top);
        }
    }
}

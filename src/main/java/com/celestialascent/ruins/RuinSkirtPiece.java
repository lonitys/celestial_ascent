package com.celestialascent.ruins;

import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.LongArrayTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.SnowyDirtBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import org.slf4j.Logger;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The terrain skirt of a ruin ({@code "skirt"} in the ruin's structure JSON, {@link RuinStructure.SkirtRules}): it blends
 * the land into the ruin's rigid surface pieces, so no bank, cliff or cut face is left at their edges, and no square
 * outline either. It stands right after the core in the start's piece list, so it runs after the core and before the
 * paths (which follow the blended land) and the outer buildings (which stand on the pads it levels).
 *
 * <p>Every rigid surface piece (the core, and every building attached to a path) has a <em>footprint</em>: the columns its
 * template fills on its bottom layer (the core's footprint is irregular, so the blend has no square outline). On a
 * footprint the land is set to that piece's floor (its pad). Outside, each footprint pulls the land toward its floor with
 * a weight that falls from 1 to 0 with the distance ({@link #pull}: over a span that grows with the height to make up, so
 * the slope stays under {@link #SLOPE} where the margin allows), and the column moves toward the floors by the strongest
 * pull. Where several footprints reach, the floor it moves toward is their mix weighted by pull over distance squared, so
 * next to a building its own floor counts, not the core's. The span wanders a little with the angle around each footprint,
 * the distance is warped by a smooth noise in the middle of the band and the height is dithered, so the blend reads as a
 * natural slope, not as concentric terraces.
 *
 * <p>What it changes, and what not:
 * <ul>
 *   <li>It cuts and copies only natural ground ({@code #celestialascent:skirt_ground}: dirt, stone, sand, gravel, snow,
 *       terracotta, netherrack, ...). Powder snow and ice are copied as snow blocks, ores as their stone. A column whose
 *       top is anything else (a crop, a block entity, a build) is left alone, and so is every column inside another
 *       structure's pieces. A cut stops above a buried block that is neither natural ground nor cave air (a chest, a build,
 *       water), covering it; it cuts on over a cave and lays a lid of filler under its new top ({@link #CAVE_LID}).</li>
 *   <li>Ice with water under it is water. Columns under water are only ever filled above the water; nothing is cut below
 *       sea level, so no dry pit opens beside water. Under a building and within {@link #SHORE_BAND} of it the water is
 *       filled up to its pad with the local shore, even where the pad is the water's own height (a building at a path's
 *       end never stands in a lake), unless the building stands in the water by design ({@link Footprint#shore}: the
 *       skirt's {@code no_shore} names it). The
 *       core's water stays (the tide shrine's pool needs it), and so does open water elsewhere.</li>
 *   <li>A fill reaches at most {@code max_fill} minus the distance to the nearest footprint above the old ground, and
 *       never higher than the blend still reaches beyond the column, so a ravine at the edge is plugged near the ruin and
 *       slopes down along itself, a block per block at most, never a free-standing plug.</li>
 *   <li>Trees: a column with a trunk (or a bush's leaves) standing on it is cut only in a live world (retrogen, /place),
 *       and then the whole natural tree goes (logs, and the leaves no other log holds; {@link #removeTree}). Logs
 *       without leaves of their own, stripped logs, bark blocks or a player's leaves beside them are a build and stay with
 *       their column, as does a tree touching a block entity or a player-made block, reaching over the scanned height or
 *       beyond the skirt's box plus the player-build scan's reach, or touching a chunk that is not loaded. World
 *       generation places trees after structures, so it rarely meets one; it leaves a trunk's column as it is. Natural
 *       leaves lying on the ground go and the column is cut: in a live world those no log holds, in world generation any
 *       (whatever put them there: a neighbouring chunk's bush, a tree's crown; R-2a: such a column stood as a lone 1 x 1
 *       column once the land round it was cut; {@link #clearTree}). Leaves overhanging a column stay: their tree still
 *       holds them.</li>
 *   <li>Within {@link #SNOW_FREE} blocks of a footprint ({@link #SNOW_FREE_ICE_SPIKES} in the ice_spikes biome) no snow
 *       block is left on top, also where the land keeps its height (vanilla's ice spikes start on snow blocks and would
 *       grow against the walls): snowy grass with a snow layer instead.</li>
 *   <li>Nothing above {@link #CAP_ABOVE} blocks over the skirt's box changes (the retrogen's player-build scan reaches
 *       that high).</li>
 *   <li>In dimensions with a ceiling (the Nether, the Abyss) it does nothing: the surface heightmap is the roof there.</li>
 *   <li>Columns the core's template occupies above its bottom layer only (arches, bridges, island rims) are left alone.</li>
 * </ul>
 *
 * <p>Inside the core's footprint the core's own blocks are already in place: there the skirt only removes natural land
 * still standing above the core's ground layer in columns where the template has nothing above that layer (the
 * foundation processor fills below it); water there stays.
 *
 * <p>Each column is computed from that column alone (and the chunk's structure references), so the result does not
 * depend on the order chunks generate in, with one exception in world generation: tree parts that a neighbouring chunk's
 * features put on the ground (the edge of a 2x2 trunk; a bush's leaves are cleared, so their column is cut in any order).
 * Whether they are there when a column is placed depends on which chunk was decorated first, so such a column is left
 * alone in one order and cut in the other (at most a bump of a column or two; a chunk's own trees come after its
 * structures). In a live world (retrogen, /place, tests)
 * there is no exception: every chunk of the start is loaded before it is placed ({@code RuinPlacer}, {@code Retrogen}),
 * and a tree (or a bush, from its leaves) is taken whole across chunk borders whichever chunk comes first, so the same
 * trees go in any order (the GameTest's chunk orders run over trees at chunk borders). In world generation the skirt also updates the chunk's world generation
 * heightmaps, which placement does not (vanilla features read them later); paths re-project themselves onto the land
 * ({@link StepsProcessor}). Its distance fields are computed when the piece is made or loaded, never lazily: several
 * world generation threads share a start.
 */
public final class RuinSkirtPiece extends StructurePiece {
    private static final Logger LOG = LogUtils.getLogger();

    /**
     * One rigid piece's footprint: the column box, the template's floor height, the blend margin, whether it is the core,
     * the footprint bits, (core only) the columns with template blocks above the floor layer, and (buildings) whether it
     * gets a shore: solid ground under and round it where it stands at the water's edge ({@link #SHORE_BAND}). A building
     * standing in the water by design (a pier, named in the skirt's {@code no_shore}) gets none.
     */
    public record Footprint(int minX, int minZ, int sizeX, int sizeZ, int floorY, int margin, boolean core, long[] mask, long[] built, boolean shore) {
        public Footprint(int minX, int minZ, int sizeX, int sizeZ, int floorY, int margin, boolean core, long[] mask, long[] built) {
            this(minX, minZ, sizeX, sizeZ, floorY, margin, core, mask, built, false);
        }

        public Footprint withShore(boolean shore) {
            return new Footprint(minX, minZ, sizeX, sizeZ, floorY, margin, core, mask, built, shore);
        }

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
            return new Footprint(minX, minZ, sizeX, sizeZ, floorY + dy, margin, core, mask, built, shore);
        }
    }

    /**
     * Block flags for the skirt's changes: clients told, no neighbour shape updates (a wall beside a cut column keeps its
     * shape, whichever chunk is placed first) and no neighbour updates (no sand falls, no water flows: world generation).
     */
    static final int FLAGS = net.minecraft.world.level.block.Block.UPDATE_CLIENTS | net.minecraft.world.level.block.Block.UPDATE_KNOWN_SHAPE;
    /** How far above its box the skirt may change blocks (the retrogen's player-build scan reaches 6 over the start's box). */
    static final int CAP_ABOVE = 6;
    /**
     * No snow block stays on top within this many blocks of a footprint (vanilla's ice spikes start on snow blocks and
     * would grow against the walls), and within the second distance in the ice_spikes biome (its big spikes are wider and
     * lean: one reached a vault hall's wall from 7 blocks).
     */
    public static final float SNOW_FREE = 6, SNOW_FREE_ICE_SPIKES = 12;

    private volatile List<Footprint> footprints;
    private final int maxCut, maxFill;
    /** Per footprint, the distance to it over its box grown by its margin: computed when made or loaded (shared by threads). */
    private final float[][] weights;
    /** Seeds the blend's noise: from the core's position, so every chunk of a start sees the same noise. */
    private final long seed;

    public RuinSkirtPiece(List<Footprint> footprints, int maxCut, int maxFill) {
        super(Ruins.SKIRT_PIECE.get(), 0, box(footprints, maxCut, maxFill));
        this.footprints = List.copyOf(footprints);
        this.maxCut = maxCut;
        this.maxFill = maxFill;
        this.weights = weights(this.footprints);
        this.seed = seed(this.footprints);
    }

    public RuinSkirtPiece(CompoundTag tag) {
        super(Ruins.SKIRT_PIECE.get(), tag);
        this.maxCut = tag.getInt("MaxCut");
        this.maxFill = tag.getInt("MaxFill");
        List<Footprint> out = new ArrayList<>();
        for (Tag t : tag.getList("Footprints", Tag.TAG_COMPOUND)) {
            CompoundTag f = (CompoundTag) t;
            out.add(new Footprint(f.getInt("X"), f.getInt("Z"), f.getInt("SX"), f.getInt("SZ"), f.getInt("Floor"), f.getInt("Margin"),
                    f.getBoolean("Core"), f.getLongArray("Mask"), f.getLongArray("Built"), f.getBoolean("Shore")));
        }
        this.footprints = List.copyOf(out);
        this.weights = weights(this.footprints);
        this.seed = seed(this.footprints);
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
            t.putBoolean("Shore", f.shore());
            list.add(t);
        }
        tag.put("Footprints", list);
    }

    public List<Footprint> footprints() {
        return footprints;
    }

    /** Whether the distance fields are in place (tests: they are computed eagerly, never on first use). */
    public boolean ready() {
        return weights != null && weights.length == footprints.size();
    }

    private static float[][] weights(List<Footprint> fps) {
        float[][] w = new float[fps.size()][];
        for (int k = 0; k < w.length; k++) w[k] = distances(fps.get(k));
        return w;
    }

    private static long seed(List<Footprint> fps) {
        if (fps.isEmpty()) return 0;
        Footprint f = fps.get(0);
        return mix(((long) f.minX() << 32) ^ (f.minZ() & 0xffffffffL) ^ 0x5C1A7L);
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
     * The footprint of a rigid piece: the columns its template fills on its floor layer ({@code layer}: the core's
     * {@code ground_level}, the layer that lies at the site's ground height; 0 for buildings), turned and placed like the
     * piece, its pad at that layer's height; for the core also the columns with template blocks above that layer. Layers
     * under the floor layer (a foundation, an island's underside) are not part of it: they are in the ground.
     */
    public static Footprint footprint(StructureTemplateManager templates, PoolElementStructurePiece piece, int margin, boolean core, int layer) {
        StructureTemplate template = templates.get(ResourceLocation.parse(RuinAudit.name(piece))).orElse(null);
        if (template == null || template.palettes.isEmpty()) return null;
        return footprint(template.palettes.get(0).blocks(), piece.getRotation(), piece.getPosition(), piece.getBoundingBox(), margin, core, layer);
    }

    /** The footprint of template blocks placed with this rotation at {@code at}, inside box {@code b}, on floor layer {@code layer}. */
    public static Footprint footprint(List<StructureTemplate.StructureBlockInfo> blocks, net.minecraft.world.level.block.Rotation rotation, BlockPos at,
                               BoundingBox b, int margin, boolean core, int layer) {
        int sx = b.getXSpan(), sz = b.getZSpan();
        long[] mask = new long[(sx * sz + 63) >> 6], built = core ? new long[mask.length] : new long[0];
        int floor = Integer.MAX_VALUE;
        for (var info : blocks) {
            if (info.state().isAir() || info.state().is(Blocks.STRUCTURE_VOID)) continue;
            BlockPos p = StructureTemplate.transform(info.pos(), Mirror.NONE, rotation, BlockPos.ZERO).offset(at);
            int i = (p.getX() - b.minX()) * sz + (p.getZ() - b.minZ());
            if (i < 0 || i >= sx * sz) continue;
            if (info.pos().getY() == layer) {
                mask[i >> 6] |= 1L << (i & 63);
                floor = Math.min(floor, p.getY());
            } else if (core && info.pos().getY() > layer) {
                built[i >> 6] |= 1L << (i & 63);
            }
        }
        if (floor == Integer.MAX_VALUE) return null;
        return new Footprint(b.minX(), b.minZ(), sx, sz, floor, margin, core, mask, built);
    }

    /**
     * Moves the core's footprint up or down with the core (retrogen lifts or lowers only the core to the real ground). The
     * distance fields stay (they do not depend on the floors); the box follows.
     */
    public void shiftCore(int dy) {
        List<Footprint> out = new ArrayList<>();
        for (Footprint f : footprints) out.add(f.core() ? f.movedY(dy) : f);
        footprints = List.copyOf(out);
        boundingBox = box(footprints, maxCut, maxFill);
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
     * The span's wander with the angle (a share of it), the share of the margin an unstretched span may take (so the wander
     * can lengthen it too, also for big rises, where the terraces show), and the steepest a shortened span may make the
     * blend.
     */
    static final float STRETCH = 0.2f, BASE_CAP = 0.88f, STEEPEST = 0.9f;
    /**
     * How far (blocks) round a building's footprint the land stays at its pad (a level apron): the blend starts beyond it.
     * Without it the land rose two blocks within three of a vault hall's wall on an uphill side (frost_1). The core has
     * none: its irregular edge is its apron.
     */
    public static final int BUILDING_APRON = 2;
    /** The dither's height (blocks) before rounding, and its noise cell. */
    static final float DITHER = 0.4f;
    static final int DITHER_CELL = 5;
    /**
     * How far (blocks) the distance to a footprint is warped by a smooth noise in the middle of its band (none at the
     * footprint or the margin), and the noise cell: the slope's steps meander instead of running round the ruin in rings.
     */
    static final float WARP = 1.5f;
    static final int WARP_CELL = 10;

    /**
     * How strongly a footprint pulls a column {@code d} blocks from it whose land stands {@code rise} blocks above (or
     * below) the footprint's floor: 1 on the footprint, falling to 0 over a span that grows with the rise so the slope
     * stays at {@link #SLOPE} at most, up to the margin. The curve is a smoothstep where there is room and turns into a
     * straight ramp as the rise nears the margin (a rise over the margin's slope gets a ramp of rise over margin).
     */
    static float pull(float d, int rise, int margin) {
        return pull(d, rise, margin, 1, false);
    }

    /**
     * {@link #pull(float, int, int)} with the span stretched by {@code stretch} (the angle noise; {@code noisy}: the
     * unstretched span takes at most {@link #BASE_CAP} of the margin): never past the margin, and never shortened below
     * what keeps the blend at {@link #STEEPEST}.
     */
    static float pull(float d, int rise, int margin, float stretch, boolean noisy) {
        if (d <= 0) return 1;
        int h = Math.abs(rise);
        if (h == 0) return d >= 1 ? 0 : 1;
        float span = span(h, margin, stretch, noisy);
        if (d >= span) return 0;
        float t = d / span;
        // The mix's steepest slope is h / span * (1 + a / 2): a = 1 is a smoothstep, a = 0 a straight ramp.
        float a = Math.max(0, Math.min(1, 2 * (SLOPE * span / h - 1)));
        return 1 - ((1 - a) * t + a * smoothstep(t));
    }

    /** The span (blocks) over which a footprint's pull falls to 0 for a rise of {@code h} (see {@link #pull}). */
    static float span(int h, int margin, float stretch, boolean noisy) {
        float base = Math.max(2, Math.min(noisy ? margin * BASE_CAP : margin, 1.5f / SLOPE * h + 1));
        return Math.max(Math.min(margin, base * stretch), Math.min(base, h / STEEPEST));
    }

    private float distance(int k, int x, int z) {
        Footprint f = footprints.get(k);
        int m = f.margin(), lx = x - (f.minX() - m), lz = z - (f.minZ() - m), d = f.sizeZ() + 2 * m;
        if (lx < 0 || lz < 0 || lx >= f.sizeX() + 2 * m || lz >= d) return Float.MAX_VALUE;
        return weights[k][lx * d + lz];
    }

    /** The span's stretch for footprint {@code k} at a column: a smooth noise over the angle around the footprint. */
    private float stretch(int k, int x, int z) {
        Footprint f = footprints.get(k);
        double cx = f.minX() + f.sizeX() / 2.0, cz = f.minZ() + f.sizeZ() / 2.0;
        double r = Math.max(f.sizeX(), f.sizeZ()) / 2.0 + f.margin() / 2.0;
        int n = (int) Math.max(5, Math.min(16, Math.round(2 * Math.PI * r / 14)));
        return 1 + STRETCH * angleNoise(seed + 31L * k, Math.atan2(z + 0.5 - cz, x + 0.5 - cx), n);
    }

    /**
     * The blend at a column: the height it should get (NaN where no footprint reaches), the nearest footprint's distance,
     * and how far the blend still reaches beyond the column (blocks: the longest span left of a pulling footprint), which
     * bounds a fill so that it never falls faster than a block per block toward the blend's end.
     */
    record Blend(double height, float nearest, float reach, float shore, int shorePad) {
        Blend(double height, float nearest, float reach) {
            this(height, nearest, reach, Float.MAX_VALUE, Integer.MIN_VALUE);
        }
    }

    /**
     * The height (first free block above the ground) a column should get from the footprints' pull, given its own height
     * {@code h0}; NaN where no footprint reaches. On a footprint it is that piece's floor plus one.
     */
    public double target(int x, int z, int h0) {
        return blend(x, z, h0, true).height();
    }

    /** {@link #target(int, int, int)}, without the noise if {@code noise} is false (tests: what the noise changes). */
    public double target(int x, int z, int h0, boolean noise) {
        return blend(x, z, h0, noise).height();
    }

    Blend blend(int x, int z, int h0, boolean noise) {
        List<Footprint> fps = footprints;
        for (Footprint f : fps) {
            if (f.filled(x, z)) return new Blend(f.floorY() + 1, 0, Float.MAX_VALUE, f.shore() ? 0 : Float.MAX_VALUE, f.floorY() + 1); // its own pad
        }
        // The strongest pull decides how far the land moves (a sum would double the slope between two footprints); the
        // floor it moves toward is the floors' mix, each weighted by its pull over its distance squared.
        double total = 0, sum = 0, strongest = 0;
        float nearest = Float.MAX_VALUE, reach = 0, shore = Float.MAX_VALUE;
        int shorePad = Integer.MIN_VALUE;
        for (int k = 0; k < fps.size(); k++) {
            Footprint f = fps.get(k);
            float d = distance(k, x, z);
            nearest = Math.min(nearest, d);
            if (f.shore() && d < shore) {
                shore = d;
                shorePad = f.floorY() + 1;
            }
            if (d >= f.margin()) continue;
            if (noise) {
                float t = d / f.margin();
                d = Math.max(0.5f, d + WARP * 4 * t * (1 - t) * noise(seed ^ (0x5A17L + k), x, z, WARP_CELL));
            }
            int rise = h0 - (f.floorY() + 1);
            float stretch = noise ? stretch(k, x, z) : 1;
            // A building keeps a level apron at its pad; its blend starts beyond it and still ends by the margin.
            int apron = f.core() ? 0 : BUILDING_APRON;
            float w = d <= apron ? 1 : pull(d - apron, rise, f.margin() - apron, stretch, noise);
            if (w <= 0) continue;
            reach = Math.max(reach, apron + span(Math.abs(rise), f.margin() - apron, stretch, noise) - d);
            double share = w / (d * (double) d + 0.25);
            total += share;
            sum += share * (f.floorY() + 1);
            strongest = Math.max(strongest, w);
        }
        if (total <= 0) return new Blend(Double.NaN, nearest, 0, shore, shorePad);
        double h = strongest * (sum / total) + (1 - strongest) * h0;
        // The dither: a smooth noise before rounding, so the steps' edges wander (none right at a footprint).
        if (noise) h += DITHER * strongest * Math.min(1, nearest / 3) * noise(seed ^ 0xD17E5L, x, z, DITHER_CELL);
        return new Blend(h, nearest, reach, shore, shorePad);
    }

    // ------------------------------------------------------------------ noise

    static long mix(long h) {
        h ^= h >>> 33;
        h *= 0xff51afd7ed558ccdL;
        h ^= h >>> 33;
        h *= 0xc4ceb9fe1a85ec53L;
        return h ^ (h >>> 33);
    }

    private static float lattice(long seed, long x, long z) {
        return (mix(seed ^ x * 0x9E3779B97F4A7C15L ^ z * 0xC2B2AE3D27D4EB4FL) >>> 40) / (float) (1 << 23) - 1;
    }

    /** Smooth value noise in [-1, 1]: hashed values every {@code cell} blocks, blended with a smoothstep. */
    static float noise(long seed, int x, int z, int cell) {
        int gx = Math.floorDiv(x, cell), gz = Math.floorDiv(z, cell);
        float fx = smoothstep((x - gx * cell) / (float) cell), fz = smoothstep((z - gz * cell) / (float) cell);
        float a = lattice(seed, gx, gz), b = lattice(seed, gx + 1, gz), c = lattice(seed, gx, gz + 1), d = lattice(seed, gx + 1, gz + 1);
        return (a + (b - a) * fx) * (1 - fz) + (c + (d - c) * fx) * fz;
    }

    /** Smooth noise in [-1, 1] over an angle (radians), with {@code n} values round the circle. */
    static float angleNoise(long seed, double angle, int n) {
        double u = (angle / (2 * Math.PI) + 1) * n;
        int i = (int) Math.floor(u);
        float f = smoothstep((float) (u - i));
        float a = lattice(seed, Math.floorMod(i, n), 7), b = lattice(seed, Math.floorMod(i + 1, n), 7);
        return a + (b - a) * f;
    }

    // ------------------------------------------------------------------ what a column holds

    /**
     * What the skirt sees of a column: its ground height (first free block above the natural ground), its surface (the
     * water's top, or the ice over it), its top and filler blocks, whether a tree (or bush) stands on it, how many plants
     * stand on it, and the snow layer on it (or null).
     */
    record Column(int ground, int surface, BlockState top, BlockState filler, boolean tree, int plants, BlockState snow) {
        boolean water() {
            return surface > ground;
        }
    }

    /** Plants and the like standing on the ground: grass, flowers, ferns, snow layers, cacti, sugar cane, bamboo. */
    static boolean vegetation(BlockState s) {
        if (s.isAir() || !s.getFluidState().isEmpty()) return false;
        return s.canBeReplaced() || s.getBlock() instanceof BushBlock || s.getBlock() instanceof SnowLayerBlock || s.is(Blocks.CACTUS)
                || s.is(Blocks.SUGAR_CANE) || s.is(Blocks.BAMBOO) || s.is(Blocks.BAMBOO_SAPLING) || s.is(Blocks.MOSS_CARPET)
                || s.is(Blocks.PUMPKIN) || s.is(Blocks.MELON);
    }

    /** Parts of a tree: logs, leaves, huge mushrooms, mangrove roots, cocoa. */
    static boolean treePart(BlockState s) {
        return s.is(BlockTags.LOGS) || s.is(BlockTags.LEAVES) || s.is(Blocks.MUSHROOM_STEM) || s.is(Blocks.BROWN_MUSHROOM_BLOCK)
                || s.is(Blocks.RED_MUSHROOM_BLOCK) || s.is(Blocks.MANGROVE_ROOTS) || s.is(Blocks.COCOA);
    }

    /** Blocks the skirt (and the path steps) look through for the ground: air, plants, snow layers and tree parts (not fluids). */
    static boolean open(BlockState s) {
        return s.isAir() || vegetation(s) || treePart(s);
    }

    /** Natural ground the skirt may cut and copy: the tag, without block entities (suspicious sand). */
    static boolean natural(BlockState s) {
        return s.is(Ruins.SKIRT_GROUND) && !s.hasBlockEntity();
    }

    /** Ice (of any kind) floating on water or lava: a frozen lake's top, which counts as water. */
    static boolean iceOverWater(BlockGetter level, BlockPos.MutableBlockPos p, BlockState s) {
        if (!s.is(BlockTags.ICE)) return false;
        boolean wet = !level.getBlockState(p.move(Direction.DOWN)).getFluidState().isEmpty();
        p.move(Direction.UP);
        return wet;
    }

    /**
     * The column at (x, z), or null when the skirt must leave it alone: something that is neither natural ground, a
     * plant, a tree part, air nor fluid stands over the ground (a crop, a block entity, a build), or no ground is found.
     */
    static Column column(BlockGetter level, int x, int z, int top, int min) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(x, top - 1, z);
        int surface = Integer.MIN_VALUE;
        while (true) {
            if (p.getY() <= min) return null;
            BlockState s = level.getBlockState(p);
            if (s.hasBlockEntity()) return null;
            if (!s.getFluidState().isEmpty() || iceOverWater(level, p, s)) {
                if (surface == Integer.MIN_VALUE) surface = p.getY() + 1;
            } else if (natural(s)) {
                break;
            } else if (!open(s)) {
                return null;
            }
            p.move(Direction.DOWN);
        }
        int ground = p.getY() + 1;
        BlockState topState = level.getBlockState(p);
        BlockState filler = level.getBlockState(p.move(Direction.DOWN));
        if (!natural(filler) || !filler.isCollisionShapeFullBlock(level, p)) filler = topState;
        if (surface < ground) surface = ground;
        p.set(x, ground, z);
        BlockState on = level.getBlockState(p);
        boolean tree = surface == ground && treePart(on);
        BlockState snow = on.getBlock() instanceof SnowLayerBlock ? on : null;
        int plants = 0;
        while (plants < 4 && surface == ground && vegetation(level.getBlockState(p.set(x, ground + plants, z)))) plants++;
        return new Column(ground, surface, topState, filler, tree, plants, snow);
    }

    /** What the skirt lays when it copies a block: powder snow and ice become snow blocks, ores their stone. */
    static BlockState copy(BlockState s) {
        if (s.is(Blocks.POWDER_SNOW) || s.is(BlockTags.ICE)) return Blocks.SNOW_BLOCK.defaultBlockState();
        if (s.is(net.neoforged.neoforge.common.Tags.Blocks.ORES)) {
            if (s.is(net.neoforged.neoforge.common.Tags.Blocks.ORES_IN_GROUND_DEEPSLATE)) return Blocks.DEEPSLATE.defaultBlockState();
            if (s.is(net.neoforged.neoforge.common.Tags.Blocks.ORES_IN_GROUND_NETHERRACK)) return Blocks.NETHERRACK.defaultBlockState();
            return Blocks.STONE.defaultBlockState();
        }
        return s;
    }

    // ------------------------------------------------------------------ placing

    private static boolean warnedCeiling;

    @Override
    public void postProcess(WorldGenLevel level, StructureManager structureManager, ChunkGenerator generator, RandomSource random, BoundingBox box,
                            ChunkPos chunkPos, BlockPos pivot) {
        if (level.dimensionType().hasCeiling()) {
            // The surface heightmap is the roof there: a skirt would blend the land into the ceiling. RuinStructure logs it
            // at server start too; ruins under a ceiling use fixed_y and rigid causeways.
            if (!warnedCeiling) {
                warnedCeiling = true;
                LOG.error("A ruin's skirt in a dimension with a ceiling ({}) does nothing: remove \"skirt\" from its structure JSON", chunkPos);
            }
            return;
        }
        int x0 = Math.max(box.minX(), boundingBox.minX()), x1 = Math.min(box.maxX(), boundingBox.maxX());
        int z0 = Math.max(box.minZ(), boundingBox.minZ()), z1 = Math.min(box.maxZ(), boundingBox.maxZ());
        if (x0 > x1 || z0 > z1) return;
        int sea = generator.getSeaLevel(), min = level.getMinBuildHeight();
        int cap = boundingBox.maxY() + CAP_ABOVE;
        boolean worldgen = !(level instanceof ServerLevel);
        List<BoundingBox> foreign = foreign(structureManager, chunkPos, x0, z0, x1, z1);
        List<Footprint> fps = footprints;
        Footprint core = fps.isEmpty() || !fps.get(0).core() ? null : fps.get(0);
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        int skipped = 0;
        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) {
                if (core != null && core.builtAbove(x, z) && !core.filled(x, z)) continue; // the core's overhang: protected
                int top = level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z);
                Column c = column(level, x, z, top, min);
                if (c == null || inside(foreign, x, z, c.ground() - maxCut - 2, c.ground() + maxFill + 2)) {
                    skipped++;
                    continue;
                }
                if (core != null && core.filled(x, z)) {
                    // The core is in place: only natural land above its ground layer goes, where its template has nothing there.
                    if (core.builtAbove(x, z) || c.water() || c.ground() <= core.floorY() + 1 || c.ground() + c.plants() - 1 > cap) continue;
                    if (c.tree() && !clearTree(level, p, x, z, c, cap, boundingBox, worldgen)) continue;
                    cut(level, p, x, z, c, core.floorY() + 1, null, null, null, cap, worldgen);
                    continue;
                }
                Blend b = blend(x, z, c.ground(), true);
                // A building at the water's edge stands on land: its pad and the water within SHORE_BAND of it are filled.
                if (c.water() && b.shore() <= SHORE_BAND && shore(level, p, x, z, c, b.shorePad(), cap, worldgen)) continue;
                boolean snowFree = b.nearest() < SNOW_FREE || b.nearest() < SNOW_FREE_ICE_SPIKES
                        && level.getBiome(p.set(x, c.ground(), z)).is(net.minecraft.world.level.biome.Biomes.ICE_SPIKES);
                BlockState topBlock = laid(copy(c.top()), snowFree, true), filler = laid(copy(c.filler()), snowFree, false);
                BlockState snow = c.snow() != null ? c.snow() : snowFree && copy(c.top()).is(Blocks.SNOW_BLOCK) ? Blocks.SNOW.defaultBlockState() : null;
                if (Double.isNaN(b.height())) { // no footprint moves this column (flat at a floor's height, or out of reach)
                    if (snowFree) relay(level, p, x, z, c, topBlock, filler, snow, cap, worldgen);
                    continue;
                }
                int target = (int) Math.floor(b.height() + 0.5);
                // A fill reaches less far the farther it lies from the ruin, and never higher than the blend still reaches
                // beyond it: a ravine is plugged near the ruin and slopes away at a block per block at most.
                int fillCap = Math.max(0, Math.min(maxFill - (int) b.nearest(), (int) b.reach()));
                target = Math.max(c.ground() - maxCut, Math.min(c.ground() + fillCap, target));
                target = Math.min(target, cap + 1);
                if (c.water()) {
                    if (target <= c.surface()) continue; // under water: left alone
                    fill(level, p, x, z, c, target, topBlock, filler, snow, worldgen);
                } else if (target < c.ground()) {
                    if (c.ground() > sea) target = Math.max(target, sea); // never below sea level: no dry pit beside water
                    if (target >= c.ground() || c.ground() + c.plants() - 1 > cap) {
                        relay(level, p, x, z, c, topBlock, filler, snow, cap, worldgen);
                        continue;
                    }
                    if (c.tree() && !clearTree(level, p, x, z, c, cap, boundingBox, worldgen)) continue;
                    cut(level, p, x, z, c, target, topBlock, filler, snow, cap, worldgen);
                } else if (target > c.ground()) {
                    fill(level, p, x, z, c, target, topBlock, filler, snow, worldgen);
                } else {
                    relay(level, p, x, z, c, topBlock, filler, snow, cap, worldgen);
                }
            }
        }
        if (skipped > 0 && LOG.isDebugEnabled()) LOG.debug("Ruin skirt in {}: {} columns left alone (not natural ground, or another structure)", chunkPos, skipped);
    }

    /** The top or filler the skirt lays: near a footprint a snow block becomes snowy grass on top and dirt below (no ice spikes there). */
    private static BlockState laid(BlockState s, boolean snowFree, boolean top) {
        if (!snowFree || !s.is(Blocks.SNOW_BLOCK)) return s;
        return top ? Blocks.GRASS_BLOCK.defaultBlockState().setValue(SnowyDirtBlock.SNOWY, true) : Blocks.DIRT.defaultBlockState();
    }

    /**
     * The pieces of other structures over this chunk's columns (their boxes): the skirt leaves their columns alone. The
     * ruin's own start (the one holding this skirt) is not one of them.
     */
    private List<BoundingBox> foreign(StructureManager structures, ChunkPos chunk, int x0, int z0, int x1, int z1) {
        List<BoundingBox> out = new ArrayList<>();
        try {
            for (StructureStart s : structures.startsForStructure(chunk, st -> true)) {
                if (!s.isValid() || s.getPieces().contains(this)) continue;
                for (StructurePiece piece : s.getPieces()) {
                    BoundingBox b = piece.getBoundingBox();
                    if (b.maxX() >= x0 && b.minX() <= x1 && b.maxZ() >= z0 && b.minZ() <= z1) out.add(b);
                }
            }
        } catch (RuntimeException e) {
            LOG.debug("Ruin skirt in {}: no structure references to read ({})", chunk, e.toString());
        }
        return out;
    }

    private static boolean inside(List<BoundingBox> boxes, int x, int z, int y0, int y1) {
        for (BoundingBox b : boxes) {
            if (x >= b.minX() && x <= b.maxX() && z >= b.minZ() && z <= b.maxZ() && b.maxY() >= y0 && b.minY() <= y1) return true;
        }
        return false;
    }

    /** Whether the skirt may cut this block: natural ground, no block entity. */
    private static boolean cuttable(BlockState s) {
        return natural(s);
    }

    /** How many blocks of filler a cut lays under its new top where a cave lies right under it (the cave stays covered). */
    static final int CAVE_LID = 2;

    /** What a lid over a cave is made of: the filler, but nothing that falls (sand: sandstone, gravel: stone) and no powder snow. */
    static BlockState lid(BlockState filler) {
        if (filler.is(Blocks.POWDER_SNOW)) return Blocks.SNOW_BLOCK.defaultBlockState();
        if (!(filler.getBlock() instanceof net.minecraft.world.level.block.FallingBlock)) return filler;
        if (filler.is(Blocks.RED_SAND)) return Blocks.RED_SANDSTONE.defaultBlockState();
        return filler.is(BlockTags.SAND) ? Blocks.SANDSTONE.defaultBlockState() : Blocks.STONE.defaultBlockState();
    }

    /**
     * Cuts a column down to {@code target} (the first free block after the cut), taking the plants on its old top along.
     * The cut goes through natural ground and cave air: a buried block that is neither (a chest, another build, water)
     * stops it one block above, keeping it covered. A cave the cut reaches, or that lies right under the new top, keeps a
     * lid: {@link #CAVE_LID} blocks of filler under the top (the cut used to stop above the cave and leave the land up to
     * three blocks high on a one-block lid: a bank). With {@code top} null (inside the core) nothing is laid at the bottom
     * of the cut.
     */
    private void cut(WorldGenLevel level, BlockPos.MutableBlockPos p, int x, int z, Column c, int target, BlockState top, BlockState filler,
                     BlockState snow, int cap, boolean worldgen) {
        int stop = target;
        for (int y = c.ground() - 1; y >= target - (top == null ? 0 : 1); y--) {
            BlockState s = level.getBlockState(p.set(x, y, z));
            if (!cuttable(s) && !s.isAir()) {
                stop = Math.max(stop, y + (top == null ? 1 : 2));
                break;
            }
        }
        if (stop >= c.ground()) return;
        BlockState air = Blocks.AIR.defaultBlockState();
        int from = c.ground() + c.plants() - 1;
        for (int y = from; y >= stop; y--) {
            if (!level.getBlockState(p.set(x, y, z)).isAir()) level.setBlock(p, air, FLAGS);
        }
        if (top != null) {
            level.setBlock(p.set(x, stop - 1, z), top, FLAGS);
            settle(level, p, x, stop - 1, z, filler);
            BlockState lid = lid(filler);
            for (int k = 1; k <= CAVE_LID; k++) if (level.getBlockState(p.set(x, stop - 1 - k, z)).isAir()) level.setBlock(p, lid, FLAGS);
            if (snow != null && stop <= cap) level.setBlock(p.set(x, stop, z), snow, FLAGS);
        }
        if (worldgen) updateWorldgenHeightmaps(level, x, z, from, stop, air, top, snow != null && top != null ? snow : null);
    }

    /**
     * Fills a column up to {@code target} with its filler and top (over water and ice too), burying what stood on it;
     * plants that would stand on the new top's side go.
     */
    private void fill(WorldGenLevel level, BlockPos.MutableBlockPos p, int x, int z, Column c, int target, BlockState top, BlockState filler,
                      BlockState snow, boolean worldgen) {
        settle(level, p, x, c.ground() - 1, z, filler);
        for (int y = c.ground() - 1; y < target - 1; y++) level.setBlock(p.set(x, y, z), filler, FLAGS);
        level.setBlock(p.set(x, target - 1, z), top, FLAGS);
        BlockState air = Blocks.AIR.defaultBlockState();
        for (int y = target; y < c.ground() + c.plants(); y++) level.setBlock(p.set(x, y, z), air, FLAGS); // a tall plant's upper half
        if (snow != null && level.getBlockState(p.set(x, target, z)).isAir()) level.setBlock(p, snow, FLAGS);
        if (worldgen) updateWorldgenHeightmaps(level, x, z, Math.max(c.surface(), c.ground() + c.plants()) - 1, target, air, top, snow);
    }

    /** Lays the skirt's top where the height stays (only near a footprint, where a snow block gives way to snowy grass). */
    private void relay(WorldGenLevel level, BlockPos.MutableBlockPos p, int x, int z, Column c, BlockState top, BlockState filler, BlockState snow,
                       int cap, boolean worldgen) {
        if (c.water() || !top.is(Blocks.GRASS_BLOCK) || c.top().is(Blocks.GRASS_BLOCK) || c.ground() - 1 > cap) return;
        level.setBlock(p.set(x, c.ground() - 1, z), top, FLAGS);
        settle(level, p, x, c.ground() - 1, z, filler);
        if (snow != null && c.ground() <= cap && level.getBlockState(p.set(x, c.ground(), z)).isAir()) level.setBlock(p, snow, FLAGS);
        if (worldgen) updateWorldgenHeightmaps(level, x, z, c.ground() - 1, c.ground(), null, top, snow);
    }

    /** How far (blocks) round a building's footprint the water is filled up to its pad (a shore). */
    public static final float SHORE_BAND = 2.5f;

    /**
     * Fills a water column (a frozen lake's too) by a building up to its pad with the local shore: sand on a sandy
     * shore (beaches, deserts), else grass over dirt, snowy with a snow layer where it is cold enough to snow. Not where the
     * water's top lies more than a block over the pad (the building stands in the water), the fill would be deeper than
     * {@code max_fill} or the pad lies over the height cap. Returns whether it filled.
     */
    private boolean shore(WorldGenLevel level, BlockPos.MutableBlockPos p, int x, int z, Column c, int pad, int cap, boolean worldgen) {
        int want = Math.max(pad, c.surface());
        if (c.surface() > pad + 1 || want - c.ground() > maxFill || want - 1 > cap) return false;
        BlockPos at = new BlockPos(x, want, z);
        var biome = level.getBiome(at);
        boolean sandy = biome.is(net.neoforged.neoforge.common.Tags.Biomes.IS_SANDY) || biome.is(net.minecraft.tags.BiomeTags.IS_BEACH);
        boolean cold = biome.value().coldEnoughToSnow(at);
        BlockState top, filler;
        if (sandy) {
            BlockState bed = copy(c.top());
            top = filler = bed.is(BlockTags.SAND) ? bed : Blocks.SAND.defaultBlockState();
        } else {
            top = Blocks.GRASS_BLOCK.defaultBlockState().setValue(SnowyDirtBlock.SNOWY, cold);
            filler = Blocks.DIRT.defaultBlockState();
        }
        // A plant on the old water's top (a lily pad) would stand on the new ground: it goes.
        if (vegetation(level.getBlockState(p.set(x, c.surface(), z)))) level.setBlock(p, Blocks.AIR.defaultBlockState(), FLAGS);
        fill(level, p, x, z, c, want, top, filler, cold ? Blocks.SNOW.defaultBlockState() : null, worldgen);
        return true;
    }

    /** Powder snow right under a laid top becomes the filler: no trap hidden under a lid. */
    private static void settle(WorldGenLevel level, BlockPos.MutableBlockPos p, int x, int y, int z, BlockState filler) {
        BlockState fill = filler.is(Blocks.POWDER_SNOW) ? Blocks.SNOW_BLOCK.defaultBlockState() : filler;
        for (int k = 1; k <= 4 && level.getBlockState(p.set(x, y - k, z)).is(Blocks.POWDER_SNOW); k++) level.setBlock(p, fill, FLAGS);
    }

    /**
     * Placement updates only a proto chunk's final heightmaps; the world generation ones (which features after the
     * structures read, and terrain matching pieces) are brought up to date here: lowered after a cut (from {@code from}
     * down to {@code target}), raised to {@code target} after a fill, with the snow layer on top if one was laid.
     */
    private static void updateWorldgenHeightmaps(LevelAccessor level, int x, int z, int from, int target, BlockState cut, BlockState top,
                                                 BlockState snow) {
        ChunkAccess chunk = level.getChunk(x >> 4, z >> 4);
        for (Heightmap.Types type : new Heightmap.Types[]{Heightmap.Types.WORLD_SURFACE_WG, Heightmap.Types.OCEAN_FLOOR_WG}) {
            Heightmap hm = chunk.getOrCreateHeightmapUnprimed(type);
            if (cut != null) {
                for (int y = from; y >= target; y--) hm.update(x & 15, y, z & 15, cut);
            }
            if (top != null) hm.update(x & 15, target - 1, z & 15, top);
            if (snow != null) hm.update(x & 15, target, z & 15, snow);
        }
    }

    // ------------------------------------------------------------------ trees (live worlds only)

    /** At most this many logs make one tree, and this far it reaches from its trunk. */
    static final int TREE_MAX = 400, TREE_REACH = 10;
    /**
     * How far beyond the skirt's box a tree it removes may reach: as far as the retrogen's player-build scan looks round
     * a start ({@code SiteCheck.BLEND + 2}), so nothing it takes lies where no check has looked.
     */
    public static final int TREE_BEYOND = 8;

    /**
     * Whether the skirt may move a column with a tree part on its ground, clearing what stands there: in a live world the
     * natural tree goes whole ({@link #removeTree}), or the leaves lying there go when no log holds them (their tree is
     * gone; every chunk within their reach loaded); in world generation any natural leaves lying there go (up to 3 high),
     * whether a log holds them or not (a neighbouring chunk's bush, a tree's crown: cleared, the column comes out the same
     * whichever chunk was decorated first; the log, on its own column, stays). A trunk and a player's leaves keep their
     * column, and so do, in a live world, the leaves of a tree that stays (R-2a fix round: a leaf column left alone stood
     * 2 over the land cut round it, a lone 1 x 1 column).
     */
    private static boolean clearTree(WorldGenLevel level, BlockPos.MutableBlockPos p, int x, int z, Column c, int cap, BoundingBox box, boolean worldgen) {
        BlockPos base = new BlockPos(x, c.ground(), z);
        if (!worldgen && removeTree(level, base, cap, box)) return true;
        BlockState on = level.getBlockState(base);
        if (!(on.getBlock() instanceof LeavesBlock) || on.getValue(LeavesBlock.PERSISTENT)) return false;
        int r = LeavesBlock.DECAY_DISTANCE + 1;
        if (!worldgen && (!level.hasChunksAt(x - r, base.getY() - r, z - r, x + r, base.getY() + r, z + r) || trunkOf(level, base) != null)) return false;
        for (int y = c.ground(); y < c.ground() + 3; y++) {
            BlockState s = level.getBlockState(p.set(x, y, z));
            if (!(s.getBlock() instanceof LeavesBlock) || s.getValue(LeavesBlock.PERSISTENT)) break;
            level.setBlock(p, Blocks.AIR.defaultBlockState(), FLAGS);
        }
        return true;
    }

    /**
     * {@link #clearTree} on the column at (x, z) as the skirt sees it (tests: its world generation branch, which a live
     * world never takes, run on a live level): false when the column holds no tree part on its ground or must keep it.
     */
    public static boolean clearTreeAt(WorldGenLevel level, int x, int z, int cap, BoundingBox box, boolean worldgen) {
        Column c = column(level, x, z, level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z), level.getMinBuildHeight());
        return c != null && c.tree() && clearTree(level, new BlockPos.MutableBlockPos(), x, z, c, cap, box, worldgen);
    }

    /**
     * Removes the tree standing at {@code base} (its trunk on a column the skirt cuts, or a bush's leaves lying there) in a
     * live world: its logs (26-connected) and the leaves no other log holds (their distance is as far as from these
     * logs). Only a natural tree goes: it must hold at least one leaf block at distance 1 that no player placed, and have
     * no stripped log or bark block. It removes nothing and returns false when it is a build (a palisade of logs without
     * leaves, stripped logs, bark blocks, a player's leaves beside it), touches a block entity or a player-made block,
     * reaches over {@code cap} (the scanned height) or beyond {@code skirtBox} plus {@link #TREE_BEYOND}, is too big, or
     * touches a chunk that is not loaded (every position is checked before it is read, so it never loads or generates a
     * chunk on the server thread).
     */
    public static boolean removeTree(LevelAccessor level, BlockPos base, int cap, BoundingBox skirtBox) {
        BoundingBox allowed = new BoundingBox(skirtBox.minX() - TREE_BEYOND, Integer.MIN_VALUE / 2, skirtBox.minZ() - TREE_BEYOND,
                skirtBox.maxX() + TREE_BEYOND, cap, skirtBox.maxZ() + TREE_BEYOND);
        if (!level.hasChunkAt(base)) return false;
        BlockPos start = base.immutable();
        if (level.getBlockState(start).getBlock() instanceof LeavesBlock) {
            start = trunkOf(level, start); // a bush's leaves on the ground: its log stands on a neighbouring column
            if (start == null) return false;
        }
        if (!wood(level.getBlockState(start))) return false;
        Set<BlockPos> wood = new HashSet<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        wood.add(start);
        queue.add(start);
        boolean leafy = false;
        while (!queue.isEmpty()) {
            BlockPos q = queue.poll();
            for (int dx = -1; dx <= 1; dx++) {
                for (int dy = -1; dy <= 1; dy++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        BlockPos n = q.offset(dx, dy, dz);
                        if (wood.contains(n) || n.getY() < start.getY()) continue;
                        if (!level.hasChunkAt(n)) return false;
                        BlockState s = level.getBlockState(n);
                        if (s.hasBlockEntity() || s.is(com.celestialascent.retrogen.SiteCheck.PLAYER_MADE) || crafted(s)) return false;
                        if (s.getBlock() instanceof LeavesBlock) {
                            if (s.getValue(LeavesBlock.PERSISTENT)) return false; // a player's leaves beside it: a hedge, a build
                            if (s.getValue(LeavesBlock.DISTANCE) == 1) leafy = true;
                            continue;
                        }
                        if (!wood(s)) continue;
                        if (!allowed.isInside(n) || Math.abs(n.getX() - start.getX()) > TREE_REACH || Math.abs(n.getZ() - start.getZ()) > TREE_REACH
                                || wood.size() >= TREE_MAX) return false;
                        wood.add(n);
                        queue.add(n);
                    }
                }
            }
        }
        if (!leafy) return false; // logs without leaves of their own: a palisade, a build
        // The leaves this tree holds: reached from its logs at the distance their own count says (no other log is nearer).
        Map<BlockPos, Integer> leaves = new HashMap<>();
        ArrayDeque<BlockPos> front = new ArrayDeque<>(wood);
        Map<BlockPos, Integer> depth = new HashMap<>();
        for (BlockPos w : front) depth.put(w, 0);
        while (!front.isEmpty()) {
            BlockPos q = front.poll();
            int d = depth.get(q) + 1;
            if (d > LeavesBlock.DECAY_DISTANCE) continue;
            for (Direction dir : Direction.values()) {
                BlockPos n = q.relative(dir);
                if (depth.containsKey(n)) continue;
                if (!level.hasChunkAt(n)) return false;
                BlockState s = level.getBlockState(n);
                if (!(s.getBlock() instanceof LeavesBlock) || s.getValue(LeavesBlock.PERSISTENT)) continue;
                depth.put(n, d);
                if (s.getValue(LeavesBlock.DISTANCE) < d) continue; // another log is nearer: that tree keeps it
                if (!allowed.isInside(n)) return false;
                leaves.put(n, d);
                front.add(n);
            }
        }
        BlockState air = Blocks.AIR.defaultBlockState();
        for (BlockPos l : leaves.keySet()) level.setBlock(l, air, FLAGS);
        for (BlockPos w : wood) level.setBlock(w, air, FLAGS);
        return true;
    }

    /**
     * The bottom log of the trunk that holds the (natural) leaf block at {@code leaf}: followed through leaves of falling
     * distance to a log, then down the trunk. Null when none is found, a leaf was placed by a player or a chunk on the
     * way is not loaded.
     */
    static BlockPos trunkOf(LevelAccessor level, BlockPos leaf) {
        BlockPos q = leaf;
        for (int steps = 0; steps <= LeavesBlock.DECAY_DISTANCE; steps++) {
            BlockState s = level.getBlockState(q);
            if (!(s.getBlock() instanceof LeavesBlock) || s.getValue(LeavesBlock.PERSISTENT)) return null;
            int d = s.getValue(LeavesBlock.DISTANCE);
            BlockPos next = null;
            for (Direction dir : Direction.values()) {
                BlockPos n = q.relative(dir);
                if (!level.hasChunkAt(n)) return null;
                BlockState ns = level.getBlockState(n);
                if (d == 1 && wood(ns) && !crafted(ns)) {
                    BlockPos log = n;
                    for (int k = 0; k < TREE_REACH && level.hasChunkAt(log.below()) && wood(level.getBlockState(log.below())); k++) log = log.below();
                    return log;
                }
                if (ns.getBlock() instanceof LeavesBlock && !ns.getValue(LeavesBlock.PERSISTENT) && ns.getValue(LeavesBlock.DISTANCE) == d - 1) next = n;
            }
            if (next == null) return null;
            q = next;
        }
        return null;
    }

    /** Parts of a tree's wood: logs (not stripped ones or bark blocks), mangrove roots and cocoa on the trunk. */
    private static boolean wood(BlockState s) {
        return s.is(BlockTags.LOGS) && !crafted(s) || s.is(Blocks.MANGROVE_ROOTS) || s.is(Blocks.COCOA);
    }

    /** Stripped logs and bark blocks ({@code *_wood}, {@code *_hyphae}): wood a player made, never part of a natural tree. */
    private static boolean crafted(BlockState s) {
        if (!s.is(BlockTags.LOGS)) return false;
        String path = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath();
        return path.startsWith("stripped_") || path.endsWith("_wood") || path.endsWith("_hyphae");
    }
}

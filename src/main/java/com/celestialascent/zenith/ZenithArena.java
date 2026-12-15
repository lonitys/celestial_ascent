package com.celestialascent.zenith;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.ArenaEditData;
import com.celestialascent.trial.TrialArena;
import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.Clearable;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * The Zenith's throne arena (B3a decision C), relative to its centre C, the air block above the floor's centre: a disc of
 * radius 30.5 on column centres (61 columns across), three blocks thick (its top at C.y - 1), seven islands planned in it,
 * four realm gates on the rim, the dais and throne on the north island, the arrival pad and the return beacon on the south
 * one, open sky above. Slots lie on the Trial's grid ({@code TrialArena.Grid}) in the Zenith's own dimension. The template
 * is {@code data/celestialascent/structure/zenith/throne.nbt}, written by {@code tools/make_zenith_arena.py}, whose
 * constants mirror these (see the note on {@link #ARRIVAL_PAD}).
 * <p>Kept parallel to {@code TrialArena}: a fix to one belongs in the other.
 */
public final class ZenithArena {
    private ZenithArena() {}

    private static final Logger LOGGER = LogUtils.getLogger();

    public static final ResourceLocation TEMPLATE = ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "zenith/throne");
    /** The disc's radius (a column belongs to it when its centre is within this of C's column centre). */
    public static final double FLOOR_RADIUS = 30.5;
    /** The template's half width: x and z from -30 to 30 round C. */
    public static final int HALF = 30;
    public static final int FLOOR_THICK = 3, CLEAR = 56;
    /** The template's corner relative to C, and its size: 61 x 60 x 61, from the floor's bottom to C + {@link #CLEAR}. */
    public static final BlockPos OFFSET = new BlockPos(-HALF, -FLOOR_THICK, -HALF);
    public static final Vec3i SIZE = new Vec3i(2 * HALF + 1, FLOOR_THICK + CLEAR + 1, 2 * HALF + 1);
    /** The clear pass before a placement: everything over the disc from C up to C + this goes. */
    public static final int CLEAR_PASS_TOP = 12;
    /**
     * The arena's box (inside, the sweep, leaving the area): radius 46 round C's column (decision E: room for his aerial
     * finale past the disc's 30.5), from the floor - 24 to C + 72.
     */
    public static final double BOX_RADIUS = 46;
    /** His ascended form's soft edge: a flier more than this (flat) from C is pushed back (FirstAscendant's Finale). */
    public static final double SOFT_EDGE = 40;
    public static final int BOX_BELOW = 25, TOP = 72;
    /** The fall rescue's line (decision G): a player below C.y - this (the floor - 12) is rescued. Above the box's bottom. */
    public static final int RESCUE_BELOW = 13;
    /**
     * The floor's top in the Zenith dimension (decision C): C.y - 1 of every slot on TrialArena.Grid.DEFAULT, read from it,
     * so the no-run fallback's line ({@code FLOOR_TOP - RESCUE_BELOW + 1}) stays the runs' ({@code C.y - RESCUE_BELOW}).
     */
    public static final int FLOOR_TOP = TrialArena.Grid.DEFAULT.origin().getY() - 1;
    /**
     * Relative to C: the arrival pad (a floor block), the return beacon, the throne, the knight's spawn on the dais.
     * Mirrored in tools/make_zenith_arena.py (PAD, BEACON_Z, THRONE_Z, the dais, and the disc's, islands' and gates'
     * numbers above and below): change both; ZenithWorldTests.templateMatchesTheGeometry fails on drift.
     */
    public static final BlockPos ARRIVAL_PAD = new BlockPos(0, -1, 20), BEACON = new BlockPos(0, 0, 24),
            THRONE = new BlockPos(0, 1, -23), BOSS_SPAWN = new BlockPos(0, 1, -21);
    /** The knight faces south (+z), towards the arrival, as he rises from the throne. */
    public static final float BOSS_YAW = 0f;
    /** Arrival spots relative to C's centre: columns 1.5 apart round the pad's axis, rows from the pad towards C, all on the south island. */
    private static final double[] ARRIVAL_X = {0, -1.5, 1.5, -3, 3, -4.5, 4.5};
    private static final double[] ARRIVAL_Z = {20, 18.5, 17, 15.5, 14};
    /** How many players arrive on spots of their own; a larger roster shares them from the first again. */
    public static final int ARRIVAL_SPOTS = ARRIVAL_X.length * ARRIVAL_Z.length;
    /** {@link #island}'s answers other than an island index. */
    public static final int SEAM = -1, OUTSIDE = -2, GATE = -3;
    /** The central island's radius; the six outer islands' radius and their centres' distance from C. */
    public static final int CENTRAL_RADIUS = 9, OUTER_RADIUS = 8, OUTER_DISTANCE = 19;
    /** A gate's pillars: 6 high from C.y; the lintel over them at C.y + 6, 9 wide at radial 29; the lamp in its middle. */
    public static final int GATE_PILLAR_HEIGHT = 6;

    /**
     * What the floor column at (dx, dz) from C is (decision C): beyond the disc (radius 30.5) {@link #OUTSIDE}; a gate
     * pillar's footprint {@link #GATE} (not a seam: the gates stay as ruins in B3b); the central island (radius 9) 0; an outer
     * island (radius 8, centred 19 from C at 60 k degrees from south towards east) k + 1, so 1 is south, 4 north (the
     * throne's); any other column of the disc a {@link #SEAM}. tools/make_zenith_arena.py computes the same.
     */
    public static int island(int dx, int dz) {
        int d2 = dx * dx + dz * dz;
        if (d2 > FLOOR_RADIUS * FLOOR_RADIUS) return OUTSIDE;
        if (gateFootprint(dx, dz)) return GATE;
        if (d2 <= CENTRAL_RADIUS * CENTRAL_RADIUS) return 0;
        for (int k = 0; k < 6; k++) {
            double a = Math.toRadians(60 * k);
            double ex = dx - OUTER_DISTANCE * Math.sin(a), ez = dz - OUTER_DISTANCE * Math.cos(a);
            if (ex * ex + ez * ez <= OUTER_RADIUS * OUTER_RADIUS + EDGE) return k + 1;
        }
        return SEAM;
    }

    /**
     * The tolerance on an outer island's edge: a column exactly at radius 8 belongs to it, whatever the last bit of sin and
     * cos say (sin 180 degrees is not 0 in doubles), the same in Java and Python, so both sides agree and the islands are
     * mirror images of each other.
     */
    static final double EDGE = 1e-6;

    /** Whether a column is a gate pillar's footprint: tangential 3 or 4 off the gate's axis, radial 28 to 30, at any of the four gates. */
    public static boolean gateFootprint(int dx, int dz) {
        for (Realm r : Realm.values()) {
            int[] tr = local(r.gate(), dx, dz);
            int t = Math.abs(tr[0]);
            if ((t == 3 || t == 4) && tr[1] >= 28 && tr[1] <= 30) return true;
        }
        return false;
    }

    /** The islands: the central one (0) and the six round it (1 to 6, from the south towards the east). */
    public static final int ISLANDS = 7;

    /**
     * Island {@code k}'s centre relative to C's column centre (y 0): C itself, or {@link #OUTER_DISTANCE} out at
     * 60 (k - 1) degrees from south towards east, as {@link #island} places it.
     */
    public static Vec3 islandCentre(int k) {
        if (k == 0) return Vec3.ZERO;
        double a = Math.toRadians(60 * (k - 1));
        return new Vec3(OUTER_DISTANCE * Math.sin(a), 0, OUTER_DISTANCE * Math.cos(a));
    }

    /** Island {@code k}'s radius: the central one's 9, an outer one's 8. */
    public static int islandRadius(int k) {
        return k == 0 ? CENTRAL_RADIUS : OUTER_RADIUS;
    }

    /**
     * The island whose disc lies nearest a point (dx, dz from C's column centre): its own island for a point over one, the
     * nearest disc's edge for a point over a seam or the void (a flier's island). Ties go to the lower index.
     */
    public static int islandOf(double dx, double dz) {
        int best = 0;
        double bestD = Double.MAX_VALUE;
        for (int k = 0; k < ISLANDS; k++) {
            Vec3 c = islandCentre(k);
            double d = Math.hypot(dx - c.x, dz - c.z) - islandRadius(k);
            if (d < bestD - 1e-9) {
                bestD = d;
                best = k;
            }
        }
        return best;
    }

    /**
     * A floor column relative to C's column (dx east, dz south). Immutable, so the lists built once below are handed out
     * as they are: no caller can change the geometry for another.
     */
    public record Column(int dx, int dz) {}

    private static List<Column> edges, seams;

    /**
     * The island columns next (4-adjacent) to a seam (gates' pillars excluded): where the islands end once the seams are
     * gone. 312 on the template; listed with x, then z, from -30 up. Pure, from {@link #island}; built once.
     */
    public static synchronized List<Column> islandEdges() {
        if (edges == null) {
            List<Column> out = new ArrayList<>();
            for (int dx = -HALF; dx <= HALF; dx++) {
                for (int dz = -HALF; dz <= HALF; dz++) {
                    if (island(dx, dz) < 0) continue;
                    if (island(dx + 1, dz) == SEAM || island(dx - 1, dz) == SEAM || island(dx, dz + 1) == SEAM || island(dx, dz - 1) == SEAM) {
                        out.add(new Column(dx, dz));
                    }
                }
            }
            edges = List.copyOf(out);
        }
        return edges;
    }

    /** Island {@code k}'s edge columns ({@link #islandEdges}). */
    public static List<Column> islandEdges(int k) {
        return islandEdges().stream().filter(e -> island(e.dx(), e.dz()) == k).toList();
    }

    /** The island edge columns by flat distance from column (dx, dz), nearest first (ties in {@link #islandEdges}' order). */
    public static List<Column> edgesNearest(int dx, int dz) {
        List<Column> out = new ArrayList<>(islandEdges());
        out.sort(Comparator.comparingInt(e -> (e.dx() - dx) * (e.dx() - dx) + (e.dz() - dz) * (e.dz() - dz)));
        return out;
    }

    /** The island edge column nearest column (dx, dz) ({@link #edgesNearest}). */
    public static Column nearestIslandEdge(int dx, int dz) {
        return edgesNearest(dx, dz).get(0);
    }

    /**
     * Every {@link #SEAM} column (1406 on the template), from C outward: by distance, then by atan2(dx, dz), so each ring
     * runs from just west of north through west, south and east back to north. The order his break takes them in. Pure;
     * built once.
     */
    public static synchronized List<Column> seamsOutward() {
        if (seams == null) {
            List<Column> out = new ArrayList<>();
            for (int dx = -HALF; dx <= HALF; dx++) {
                for (int dz = -HALF; dz <= HALF; dz++) if (island(dx, dz) == SEAM) out.add(new Column(dx, dz));
            }
            out.sort(Comparator.<Column>comparingInt(s -> s.dx() * s.dx() + s.dz() * s.dz()).thenComparingDouble(s -> Math.atan2(s.dx(), s.dz())));
            seams = List.copyOf(out);
        }
        return seams;
    }

    /** A column's gate-local (tangential, radial) coordinates for the gate on {@code side}. */
    static int[] local(Direction side, int dx, int dz) {
        return switch (side) {
            case SOUTH -> new int[]{dx, dz};
            case EAST -> new int[]{dz, dx};
            case NORTH -> new int[]{dx, -dz};
            case WEST -> new int[]{dz, -dx};
            default -> throw new IllegalArgumentException("no gate on " + side);
        };
    }

    /** The block at gate-local (t, y, r) of a realm's gate, relative to C. */
    public static BlockPos gateBlock(Realm realm, int t, int y, int r) {
        return switch (realm.gate()) {
            case SOUTH -> new BlockPos(t, y, r);
            case EAST -> new BlockPos(r, y, t);
            case NORTH -> new BlockPos(t, y, -r);
            case WEST -> new BlockPos(-r, y, t);
            default -> throw new IllegalArgumentException("no gate on " + realm.gate());
        };
    }

    /** A realm's gate lamp relative to C: the lintel's middle, C.y + 6 at radial 29. */
    public static BlockPos lamp(Realm realm) {
        return gateBlock(realm, 0, GATE_PILLAR_HEIGHT, 29);
    }

    /** Whether a column is the arrival pad's (3 x 3 bricks in the floor's top round C + (0, -1, 20)). */
    public static boolean onPad(int dx, int dz) {
        return Math.abs(dx - ARRIVAL_PAD.getX()) <= 1 && Math.abs(dz - ARRIVAL_PAD.getZ()) <= 1;
    }

    /**
     * Places the arena with C at {@code centre}: the chunks it covers loaded, stale arena-edit records in its footprint
     * forgotten, the clear pass, then the template; false without the template. The same steps as the colosseum's
     * ({@code TrialArena.place}).
     */
    public static boolean place(ServerLevel level, BlockPos centre) {
        StructureTemplate t = level.getStructureManager().get(TEMPLATE).orElse(null);
        if (t == null) return false;
        for (ChunkPos c : chunks(centre)) level.getChunk(c.x, c.z);
        int stale = ArenaEditData.get(level).forgetIn(footprint(centre));
        if (stale > 0) LOGGER.info("Zenith arena at {}: forgot {} stale arena-edit records in its slot", centre, stale);
        clear(level, centre);
        BlockPos origin = centre.offset(OFFSET);
        return t.placeInWorld(level, origin, origin, new StructurePlaceSettings(), level.getRandom(), Block.UPDATE_CLIENTS);
    }

    /** The template's whole box round C. */
    public static BoundingBox footprint(BlockPos centre) {
        BlockPos from = centre.offset(OFFSET);
        return BoundingBox.fromCorners(from, from.offset(SIZE.getX() - 1, SIZE.getY() - 1, SIZE.getZ() - 1));
    }

    /** The clear pass: every non-air block and fluid over the disc from C to C + {@link #CLEAR_PASS_TOP}, to air without drops. */
    static void clear(ServerLevel level, BlockPos c) {
        BlockState air = Blocks.AIR.defaultBlockState();
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int dx = -HALF; dx <= HALF; dx++) {
            for (int dz = -HALF; dz <= HALF; dz++) {
                if (dx * dx + dz * dz > FLOOR_RADIUS * FLOOR_RADIUS) continue;
                for (int y = 0; y <= CLEAR_PASS_TOP; y++) {
                    p.set(c.getX() + dx, c.getY() + y, c.getZ() + dz);
                    BlockState s = level.getBlockState(p);
                    if (s.isAir() && s.getFluidState().isEmpty()) continue;
                    if (s.hasBlockEntity()) Clearable.tryClear(level.getBlockEntity(p));
                    level.setBlock(p, air, Block.UPDATE_CLIENTS);
                }
            }
        }
    }

    /** The chunks the template covers. */
    public static List<ChunkPos> chunks(BlockPos centre) {
        int x0 = (centre.getX() + OFFSET.getX()) >> 4, x1 = (centre.getX() + OFFSET.getX() + SIZE.getX() - 1) >> 4;
        int z0 = (centre.getZ() + OFFSET.getZ()) >> 4, z1 = (centre.getZ() + OFFSET.getZ() + SIZE.getZ() - 1) >> 4;
        List<ChunkPos> out = new ArrayList<>();
        for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) out.add(new ChunkPos(x, z));
        return out;
    }

    /** Force-loads the covered chunks for a run's life, or lets them go (a set, not a counter). */
    public static void force(ServerLevel level, BlockPos centre, boolean on) {
        for (ChunkPos c : chunks(centre)) level.setChunkForced(c.x, c.z, on);
    }

    /** The arena's box: radius {@link #BOX_RADIUS} round C's column, from C.y - {@link #BOX_BELOW} (the floor - 24) to C + {@link #TOP}. */
    public static AABB box(BlockPos centre) {
        return new AABB(centre.getX() - BOX_RADIUS, centre.getY() - BOX_BELOW, centre.getZ() - BOX_RADIUS,
                centre.getX() + 1 + BOX_RADIUS, centre.getY() + TOP, centre.getZ() + 1 + BOX_RADIUS);
    }

    /** Whether a position is in the arena: within {@link #BOX_RADIUS} of C's column, between C.y - {@link #BOX_BELOW} and C + {@link #TOP}. */
    public static boolean inside(BlockPos centre, Vec3 at) {
        return Math.hypot(at.x - (centre.getX() + 0.5), at.z - (centre.getZ() + 0.5)) <= BOX_RADIUS
                && at.y >= centre.getY() - BOX_BELOW && at.y <= centre.getY() + TOP;
    }

    /** The {@code index}th arriving player's spot: on the south island round the pad, the rows towards C; past the last, round again. */
    public static Vec3 arrival(BlockPos centre, int index) {
        Vec3 at = spot(index);
        return new Vec3(centre.getX() + 0.5 + at.x, centre.getY(), centre.getZ() + 0.5 + at.z);
    }

    /** The yaw from the {@code index}th spot towards C (Minecraft's: 0 south, 180 north): the pad's player faces north. */
    public static float arrivalYaw(int index) {
        Vec3 at = spot(index);
        return (float) Math.toDegrees(Math.atan2(at.x, -at.z));
    }

    private static Vec3 spot(int index) {
        int i = Math.floorMod(index, ARRIVAL_SPOTS);
        return new Vec3(ARRIVAL_X[i % ARRIVAL_X.length], 0, ARRIVAL_Z[i / ARRIVAL_X.length]);
    }

    /** Where the knight spawns: standing on the dais in front of the throne, C + {@link #BOSS_SPAWN}, at the block's centre. */
    public static Vec3 bossSpawn(BlockPos centre) {
        return new Vec3(centre.getX() + BOSS_SPAWN.getX() + 0.5, centre.getY() + BOSS_SPAWN.getY(), centre.getZ() + BOSS_SPAWN.getZ() + 0.5);
    }

    /**
     * The nearest standing spot of the arena (decision G): a solid top under two blocks of air, from the floor's top up to
     * six above, searched outward from C in square rings (the central island first), lowest first in each column; null if
     * the arena has none (it was never placed). Never the top of a block a boss raised into free space (Task 12: the
     * First Ascendant's Ender pillars and pylons, ArenaEditData.raisedByBoss): the rescue lands on the arena's own ground.
     * A floor block a realm reskinned in place (the Elements quarters, the star glass) is still the floor and counts.
     * The rescue itself lands near the fall ({@link #safeFloorNear}); this is its fallback.
     */
    public static @Nullable Vec3 safeFloor(ServerLevel l, BlockPos centre) {
        ArenaEditData edits = ArenaEditData.get(l);
        for (int r = 0; r <= HALF; r++) {
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != r) continue;
                    for (int dy = 0; dy <= 6; dy++) {
                        BlockPos feet = centre.offset(dx, dy, dz);
                        if (standable(l, edits, feet)) return Vec3.atBottomCenterOf(feet);
                    }
                }
            }
        }
        return null;
    }

    /** A standing spot with its feet at {@code feet}: a solid top under two blocks of air, not the top of a block a boss raised. */
    private static boolean standable(ServerLevel l, ArenaEditData edits, BlockPos feet) {
        BlockPos under = feet.below();
        return l.getBlockState(under).isFaceSturdy(l, under, Direction.UP) && l.getBlockState(feet).isAir()
                && l.getBlockState(feet.above()).isAir() && !edits.raisedByBoss(l, under);
    }

    /**
     * The nearest standing spot of the arena to a fall at (x, z) (the final review's M6): a solid top under two blocks of
     * air ({@link #standable}), from the floor's top up to six above (lowest first in each column), within the disc, never
     * a gate's pillar top, never the top of a block a boss raised (as {@link #safeFloor}), and never where a player
     * standing there would touch {@code avoid} (the boss's body grown by 1.5). With {@code skipSeams} never on a seam column
     * either (the First Ascendant's stage 5 before his seams have settled: a standing seam is about to break). Nearest by
     * the flat distance between the columns: the square rings round the fall's column are walked outward along their
     * edges only, and the walk stops at the first ring that cannot hold a nearer column than the best found. Ties go to the
     * column walked first. With none, {@link #safeFloor} from C.
     */
    public static @Nullable Vec3 safeFloorNear(ServerLevel l, BlockPos centre, double x, double z, @Nullable AABB avoid, boolean skipSeams) {
        ArenaEditData edits = ArenaEditData.get(l);
        int fx = Mth.floor(x), fz = Mth.floor(z);
        Vec3 best = null;
        int bestD2 = Integer.MAX_VALUE;
        for (int r = 0; r <= 2 * HALF && r * r < bestD2; r++) {
            for (int dx = -r; dx <= r; dx++) {
                int step = dx == -r || dx == r ? 1 : 2 * r; // a ring's two sides in full, between them its two ends
                for (int dz = -r; dz <= r; dz += step) {
                    int d2 = dx * dx + dz * dz;
                    if (d2 >= bestD2) continue;
                    int cx = fx + dx - centre.getX(), cz = fz + dz - centre.getZ();
                    if (cx * cx + cz * cz > FLOOR_RADIUS * FLOOR_RADIUS) continue;
                    int column = island(cx, cz);
                    if (column == GATE) continue; // a gate's pillar: a ruin out of the islands' reach once the seams are gone
                    if (skipSeams && column == SEAM) continue;
                    for (int dy = 0; dy <= 6; dy++) {
                        BlockPos feet = new BlockPos(fx + dx, centre.getY() + dy, fz + dz);
                        if (!standable(l, edits, feet)) continue;
                        Vec3 spot = Vec3.atBottomCenterOf(feet);
                        if (avoid != null && avoid.intersects(new AABB(spot.x - 0.3, spot.y, spot.z - 0.3, spot.x + 0.3, spot.y + 1.8, spot.z + 0.3))) continue;
                        best = spot;
                        bestD2 = d2;
                        break;
                    }
                }
            }
        }
        return best != null ? best : safeFloor(l, centre);
    }
}

package com.celestialascent.trial;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.ArenaEditData;
import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Clearable;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.decoration.HangingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ThrownTrident;
import net.minecraft.world.entity.vehicle.VehicleEntity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * The Trial's colosseum (B2b decision C): one structure template ({@link #TEMPLATE}, tools/make_trial_arena.py), placed
 * fresh at every run's start on a fixed grid ({@link Grid}, one slot per run), force-loaded for the run's life, swept
 * between bosses (decision D10). Every boss's home is the arena's centre C, the air block over the floor's middle. The
 * constants here match the template's script.
 * <p>Kept parallel to {@code ZenithArena}: a fix to one belongs in the other.
 */
public final class TrialArena {
    private TrialArena() {}

    private static final Logger LOGGER = LogUtils.getLogger();

    public static final ResourceLocation TEMPLATE = ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "trial/colosseum");
    /** The fight floor's radius (81 across); the wall's outer radius (the floor runs under the wall). */
    public static final double FLOOR_RADIUS = 40.5, WALL_RADIUS = 42.5;
    /** The floor's thickness, the wall's height, the clear height over the floor (the barriers reach C + CLEAR). */
    public static final int FLOOR_THICK = 3, WALL_HEIGHT = 8, CLEAR = 56;
    /** The cover pillars: how many, their radius, their height (the last block a lamp). */
    public static final int PILLARS = 8, PILLAR_RADIUS = 24, PILLAR_HEIGHT = 7;
    /** The template's corner relative to C, and its size. */
    public static final BlockPos OFFSET = new BlockPos(-42, -FLOOR_THICK, -42);
    public static final Vec3i SIZE = new Vec3i(85, FLOOR_THICK + CLEAR + 1, 85);
    /** The Return Beacon relative to C; the arrival pad's distance south of C. */
    public static final BlockPos BEACON = new BlockPos(0, 0, 36);
    public static final int ARRIVAL_Z = 30;
    /**
     * The arrival arcs south of C (Task 10 fix), their radii in the order they fill: the pad's, then 3 outside it, then 3
     * inside it. A spot every {@link #ARRIVAL_STEP} blocks along an arc, at most {@link #ARRIVAL_HALF_ANGLE} degrees either
     * side of the south axis, none within {@link #ARRIVAL_CLEARANCE} of the beacon or a pillar.
     */
    public static final List<Double> ARRIVAL_RINGS = List.of((double) ARRIVAL_Z, ARRIVAL_Z + 3.0, ARRIVAL_Z - 3.0);
    public static final double ARRIVAL_STEP = 1.5, ARRIVAL_HALF_ANGLE = 75, ARRIVAL_CLEARANCE = 1.5;
    /** Coordinator answer 11: the clear pass's top over C (C is the floor's top + 1). */
    public static final int CLEAR_PASS_TOP = 12;
    /** The sweep's (and a player's "in the arena") radius round C. */
    public static final double SWEEP_RADIUS = 48;
    /**
     * The arena box's top over C: 16 over the barriers' top (C + {@link #CLEAR}, final fix; it was C + 64), so a player a
     * boss throws or a jump carries over the barriers inside the ring is not out of the run at once.
     */
    public static final int TOP = CLEAR + 16;
    /** Blocks between two slots' centres, and slots per row. */
    public static final int GRID_STEP = 2048, GRID_ROW = 32;

    /** Where a level's arenas go: slot i at the origin + ((i mod 32) x 2048, 0, (i div 32) x 2048); the origin is slot 0's C. */
    public record Grid(BlockPos origin) {
        /** The trial dimension's grid: C at y 101, the floor's top at 100. */
        public static final Grid DEFAULT = new Grid(new BlockPos(0, 101, 0));

        public BlockPos centre(int slot) {
            return origin.offset((slot % GRID_ROW) * GRID_STEP, 0, (slot / GRID_ROW) * GRID_STEP);
        }
    }

    /**
     * Places the colosseum with its centre at {@code centre}: every covered chunk loaded first; then the arena-edit records
     * in its {@link #footprint} forgotten (Task 12 fix, {@link ArenaEditData#forgetIn}: a slot is placed only for a new run,
     * so a record there is a crashed run's, and would refuse the new boss those positions); then the clear pass (what a run
     * left over the floor), then the template, which puts the pillars and the beacon back; false without its template.
     */
    public static boolean place(ServerLevel level, BlockPos centre) {
        StructureTemplate t = level.getStructureManager().get(TEMPLATE).orElse(null);
        if (t == null) return false;
        for (ChunkPos c : chunks(centre)) level.getChunk(c.x, c.z);
        int stale = ArenaEditData.get(level).forgetIn(footprint(centre));
        if (stale > 0) LOGGER.info("Trial arena at {}: forgot {} stale arena-edit records in its slot", centre, stale);
        clear(level, centre);
        BlockPos origin = centre.offset(OFFSET);
        return t.placeInWorld(level, origin, origin, new StructurePlaceSettings(), level.getRandom(), Block.UPDATE_CLIENTS);
    }

    /** The template's whole box round C ({@link #OFFSET}, {@link #SIZE}): 85 x 85, from the floor's bottom to C + {@link #CLEAR}. */
    public static BoundingBox footprint(BlockPos centre) {
        BlockPos from = centre.offset(OFFSET);
        return BoundingBox.fromCorners(from, from.offset(SIZE.getX() - 1, SIZE.getY() - 1, SIZE.getZ() - 1));
    }

    /**
     * The clear pass (coordinator answer 11): every non-air block and every fluid within {@link #FLOOR_RADIUS} of C's column,
     * from C (the floor's top + 1) up to C + {@link #CLEAR_PASS_TOP}, set to air without drops: a block or water a run left
     * behind (an edit no removal restored) never stays for the next run. A block entity's contents are cleared first (Task 10
     * fix), so a container spills nothing into the arena.
     */
    static void clear(ServerLevel level, BlockPos c) {
        BlockState air = Blocks.AIR.defaultBlockState();
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int dx = -40; dx <= 40; dx++) {
            for (int dz = -40; dz <= 40; dz++) {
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

    /**
     * Force-loads the covered chunks for a run's life ({@code on}), or lets them go. Forced chunks are a set, not a counter:
     * forcing twice or letting go twice is harmless, and one release lets a chunk go whoever else forced it. The run manager
     * forces them at a run's start and lets them go at its end (Tasks 14 to 17).
     */
    public static void force(ServerLevel level, BlockPos centre, boolean on) {
        for (ChunkPos c : chunks(centre)) level.setChunkForced(c.x, c.z, on);
    }

    /** The cover pillars' centres relative to C: radius 24, 22.5 degrees off the axes, every 45 degrees. */
    public static List<BlockPos> pillars() {
        List<BlockPos> out = new ArrayList<>();
        for (int k = 0; k < PILLARS; k++) {
            double a = Math.toRadians(22.5 + 45 * k);
            out.add(new BlockPos((int) Math.round(PILLAR_RADIUS * Math.cos(a)), 0, (int) Math.round(PILLAR_RADIUS * Math.sin(a))));
        }
        return out;
    }

    /** The arrival spots relative to C's centre (x and z), arc after arc; the first two arcs' (radius 30 and 33) alone. */
    private static final List<Vec3> ARRIVALS = arcs(ARRIVAL_RINGS), OUTER_ARRIVALS = arcs(ARRIVAL_RINGS.subList(0, 2));
    /** How many players arrive on spots of their own: a larger roster shares the outer arcs' spots. */
    public static final int ARRIVAL_SPOTS = ARRIVALS.size();

    /**
     * The {@code index}th arriving player's spot (Task 10 fix): on arcs south of C, never nearer C than 27, where the first
     * boss spawns. The first on the pad, 30 south of C; then along the pad's arc, a spot every 1.5 blocks, alternately east
     * and west of the axis up to 75 degrees from it; then the arc of radius 33, then that of 27 ({@link #ARRIVAL_RINGS}).
     * Spots within 1.5 of the beacon or a pillar are left out (the floor's lamps are flush with it, walkable floor). Past
     * the last of the {@link #ARRIVAL_SPOTS} spots a roster shares the two outer arcs' spots (players standing in each other
     * come to no harm). So no roster size puts anyone in the beacon, the wall or a pillar. Each player faces C from their
     * spot ({@link #arrivalYaw}, TrialStart's teleport): the pad's faces north, a spot east of the axis faces west of north.
     */
    public static Vec3 arrival(BlockPos centre, int index) {
        Vec3 at = spot(index);
        return new Vec3(centre.getX() + 0.5 + at.x, centre.getY(), centre.getZ() + 0.5 + at.z);
    }

    /**
     * The yaw the {@code index}th arriving player faces (Task 12 fix 2): from their {@link #arrival} spot towards C, so
     * the players on the arcs face the centre, where the first boss comes, not all north. Minecraft's yaw: 0 faces south
     * (+z), 90 west, 180 north; the pad's spot, due south of C, faces 180.
     */
    public static float arrivalYaw(int index) {
        Vec3 at = spot(index); // C's centre seen from here: (-at.x, -at.z), and a yaw faces (-sin, cos)
        return (float) Math.toDegrees(Math.atan2(at.x, -at.z));
    }

    /** The {@code index}th arrival spot relative to C's centre (x and z): a spot of its own, or past them a shared outer one. */
    private static Vec3 spot(int index) {
        int n = ARRIVALS.size(), i = Math.max(0, index);
        return i < n ? ARRIVALS.get(i) : OUTER_ARRIVALS.get((i - n) % OUTER_ARRIVALS.size());
    }

    /** The spots of these arcs in order, relative to C's centre: on each, the axis first, then alternately east and west of it. */
    private static List<Vec3> arcs(List<Double> radii) {
        List<Vec3> out = new ArrayList<>();
        for (double r : radii) {
            double step = ARRIVAL_STEP / r;
            int most = (int) (Math.toRadians(ARRIVAL_HALF_ANGLE) / step);
            for (int k = 0; k <= 2 * most; k++) {
                double a = (k + 1) / 2 * (k % 2 == 1 ? step : -step); // 0, +1, -1, +2, -2, ... steps
                Vec3 at = new Vec3(r * Math.sin(a), 0, r * Math.cos(a));
                if (clearOfCover(at)) out.add(at);
            }
        }
        return List.copyOf(out);
    }

    /** Whether a spot (relative to C's centre) keeps {@link #ARRIVAL_CLEARANCE} from the beacon's block and every pillar's 3 x 3. */
    private static boolean clearOfCover(Vec3 at) {
        if (gap(at, BEACON, 0.5) < ARRIVAL_CLEARANCE) return false;
        for (BlockPos p : pillars()) {
            if (gap(at, p, 1.5) < ARRIVAL_CLEARANCE) return false;
        }
        return true;
    }

    /** The horizontal distance from a spot to the square of half-width {@code half} round a block's centre (both relative to C). */
    private static double gap(Vec3 at, BlockPos block, double half) {
        return Math.hypot(Math.max(Math.abs(at.x - block.getX()) - half, 0), Math.max(Math.abs(at.z - block.getZ()) - half, 0));
    }

    /** The arena's box: radius 48 round C, from 8 under the floor's bottom to C + {@link #TOP}. */
    public static AABB box(BlockPos centre) {
        return new AABB(centre.getX() - SWEEP_RADIUS, centre.getY() - FLOOR_THICK - 8, centre.getZ() - SWEEP_RADIUS,
                centre.getX() + 1 + SWEEP_RADIUS, centre.getY() + TOP, centre.getZ() + 1 + SWEEP_RADIUS);
    }

    /** Whether a position is in the arena (within 48 of C's column, between 8 under the floor and C + {@link #TOP}). */
    public static boolean inside(BlockPos centre, Vec3 at) {
        return Math.hypot(at.x - (centre.getX() + 0.5), at.z - (centre.getZ() + 0.5)) <= SWEEP_RADIUS
                && at.y >= centre.getY() - FLOOR_THICK - 8 && at.y <= centre.getY() + TOP;
    }

    /**
     * Discards every entity in the arena's box that is no player, item or XP orb (decision D10); how many. That takes pets,
     * vehicles and placed things too: a run's end (TrialFlow.end), when its players have gone home, so nothing is saved with
     * its released chunks for the next run at the slot.
     */
    public static int sweep(ServerLevel level, BlockPos centre) {
        return sweep(level, centre, Set.of());
    }

    /**
     * {@link #sweep} while a run's players are in the arena, given its roster: what belongs to the players stays. Their
     * projectiles (Projectile.getOwner, one of them in the level: an arrow, an ender pearl in flight) and the animals they
     * own (OwnableEntity: a tamed pet), Task 19 fix; and (final fix) every trident a player may pick up (pickup not
     * DISALLOWED: a player's trident whoever owns it now, its thrower logged out or dead, a warded boss's reflection),
     * vehicles (boats, minecarts with what they carry), armor stands and hanging entities (item frames, paintings). Bosses,
     * minions, the bosses' projectiles (a Tide Titan's trident, which no player may pick up), warning zones and effects go.
     * The arrival's clearing (TrialFlow.clearLeftovers), the pause and the win pass the run's roster.
     */
    public static int sweep(ServerLevel level, BlockPos centre, Collection<UUID> spareOwnedBy) {
        return sweep(level, box(centre), spareOwnedBy);
    }

    /** {@link #sweep(ServerLevel, BlockPos, Collection)} in any arena's box (B3a: every arena kind's {@code RunArena}). */
    public static int sweep(ServerLevel level, AABB box, Collection<UUID> spareOwnedBy) {
        boolean spare = !spareOwnedBy.isEmpty();
        List<Entity> gone = level.getEntities((Entity) null, box, e -> !(e instanceof Player) && !(e instanceof ItemEntity)
                && !(e instanceof ExperienceOrb) && !(spare && (ownedBy(e, spareOwnedBy) || playersThing(e))));
        for (Entity e : gone) e.discard();
        return gone.size();
    }

    /** Whether the entity is a projectile of one of these players or an animal one of them owns. */
    private static boolean ownedBy(Entity e, Collection<UUID> players) {
        if (e instanceof Projectile p) return p.getOwner() != null && players.contains(p.getOwner().getUUID());
        return e instanceof OwnableEntity o && o.getOwnerUUID() != null && players.contains(o.getOwnerUUID());
    }

    /** Whether the entity is a player's thing whoever owns it: a trident a player may pick up, a vehicle, an armor stand, a hanging entity. */
    private static boolean playersThing(Entity e) {
        return e instanceof ThrownTrident t && t.pickup != AbstractArrow.Pickup.DISALLOWED
                || e instanceof VehicleEntity || e instanceof ArmorStand || e instanceof HangingEntity;
    }

    /**
     * Discards every item and XP orb in the arena's box (the sweep spares them, decision D10); how many. At a run's end
     * (TrialFlow.end, coordinator amendment 4): its players have gone home, so nothing is saved with its released chunks
     * and loaded into the next run at that slot.
     */
    public static int discardDrops(ServerLevel level, BlockPos centre) {
        return discardDrops(level, centre, Set.of());
    }

    /**
     * {@link #discardDrops}, sparing the items these players threw (their thrower, ItemEntity.getOwner, one of them in the
     * level): the arrival's clearing (TrialFlow.clearLeftovers) keeps a stack a run's player handed a friend.
     */
    public static int discardDrops(ServerLevel level, BlockPos centre, Collection<UUID> spareThrownBy) {
        return discardDrops(level, box(centre), spareThrownBy);
    }

    /** {@link #discardDrops(ServerLevel, BlockPos, Collection)} in any arena's box. */
    public static int discardDrops(ServerLevel level, AABB box, Collection<UUID> spareThrownBy) {
        List<Entity> gone = level.getEntities((Entity) null, box, e -> e instanceof ExperienceOrb
                || e instanceof ItemEntity item && !(item.getOwner() != null && spareThrownBy.contains(item.getOwner().getUUID())));
        for (Entity e : gone) e.discard();
        return gone.size();
    }
}

package com.celestialascent.trial;

import com.celestialascent.CelestialAscent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * The Trial's colosseum (B2b decision C): one structure template ({@link #TEMPLATE}, tools/make_trial_arena.py), placed
 * fresh at every run's start on a fixed grid ({@link Grid}, one slot per run), force-loaded for the run's life, swept
 * between bosses (decision D10). Every boss's home is the arena's centre C, the air block over the floor's middle. The
 * constants here match the template's script.
 */
public final class TrialArena {
    private TrialArena() {}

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
    /** Rows of arrival spots, three abreast, 1.5 apart from the pad toward C (z 30.5 down to 5); more players share spots. */
    public static final int ARRIVAL_ROWS = 18;
    /** Coordinator answer 11: the clear pass's top over C (C is the floor's top + 1). */
    public static final int CLEAR_PASS_TOP = 12;
    /** The sweep's (and a player's "in the arena") radius round C. */
    public static final double SWEEP_RADIUS = 48;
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
     * Places the colosseum with its centre at {@code centre}: every covered chunk loaded first, then the clear pass (what a
     * run left over the floor), then the template, which puts the pillars and the beacon back; false without its template.
     */
    public static boolean place(ServerLevel level, BlockPos centre) {
        StructureTemplate t = level.getStructureManager().get(TEMPLATE).orElse(null);
        if (t == null) return false;
        for (ChunkPos c : chunks(centre)) level.getChunk(c.x, c.z);
        clear(level, centre);
        BlockPos origin = centre.offset(OFFSET);
        return t.placeInWorld(level, origin, origin, new StructurePlaceSettings(), level.getRandom(), Block.UPDATE_CLIENTS);
    }

    /**
     * The clear pass (coordinator answer 11): every non-air block and every fluid within {@link #FLOOR_RADIUS} of C's column,
     * from C (the floor's top + 1) up to C + {@link #CLEAR_PASS_TOP}, set to air without drops: a block or water a run left
     * behind (an edit no removal restored) never stays for the next run.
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
                    if (!s.isAir() || !s.getFluidState().isEmpty()) level.setBlock(p, air, Block.UPDATE_CLIENTS);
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

    /** Force-loads the covered chunks for a run's life ({@code on}), or lets them go. */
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

    /**
     * The {@code index}th arriving player's spot, from the pad 30 south of C: three abreast (the first in the middle), further
     * rows 1.5 apart toward C ({@link #ARRIVAL_ROWS}, down to 5 south of C); a larger roster shares spots (players standing in
     * each other come to no harm). So no roster size puts anyone in the beacon, the wall or a pillar.
     */
    public static Vec3 arrival(BlockPos centre, int index) {
        int spot = index % (3 * ARRIVAL_ROWS);
        int col = spot % 3;
        double dx = col == 0 ? 0 : col == 1 ? -1.5 : 1.5;
        return new Vec3(centre.getX() + 0.5 + dx, centre.getY(), centre.getZ() + ARRIVAL_Z + 0.5 - (spot / 3) * 1.5);
    }

    /** The arena's box: radius 48 round C, from 8 under the floor's bottom to C + 64. */
    public static AABB box(BlockPos centre) {
        return new AABB(centre.getX() - SWEEP_RADIUS, centre.getY() - FLOOR_THICK - 8, centre.getZ() - SWEEP_RADIUS,
                centre.getX() + 1 + SWEEP_RADIUS, centre.getY() + 64, centre.getZ() + 1 + SWEEP_RADIUS);
    }

    /** Whether a position is in the arena (within 48 of C's column, between 8 under the floor and C + 64). */
    public static boolean inside(BlockPos centre, Vec3 at) {
        return Math.hypot(at.x - (centre.getX() + 0.5), at.z - (centre.getZ() + 0.5)) <= SWEEP_RADIUS
                && at.y >= centre.getY() - FLOOR_THICK - 8 && at.y <= centre.getY() + 64;
    }

    /** Discards every entity in the arena's box that is no player, item or XP orb (decision D10); how many. */
    public static int sweep(ServerLevel level, BlockPos centre) {
        List<Entity> gone = level.getEntities((Entity) null, box(centre),
                e -> !(e instanceof Player) && !(e instanceof ItemEntity) && !(e instanceof ExperienceOrb));
        for (Entity e : gone) e.discard();
        return gone.size();
    }
}

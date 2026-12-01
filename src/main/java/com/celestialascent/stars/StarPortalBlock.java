package com.celestialascent.stars;

import com.celestialascent.core.Scheduler;
import com.celestialascent.core.Travel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The Star Gate's portal surface. From the End it leads to the Fallen Stars (building an arrival
 * platform with a return portal if needed); from the Fallen Stars it leads back where you came from.
 */
public class StarPortalBlock extends Block {
    private static final VoxelShape SHAPE = Shapes.box(0, 0.375, 0, 1, 0.75, 1);

    public StarPortalBlock(Properties props) {
        super(props);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return SHAPE;
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return Shapes.empty();
    }

    @Override
    protected void entityInside(BlockState state, Level level, BlockPos pos, Entity entity) {
        if (!(level instanceof ServerLevel sl) || !(entity instanceof ServerPlayer p) || p.isOnPortalCooldown() || p.isPassenger()) return;
        p.setPortalCooldown(100);
        Scheduler.later(sl, 1, () -> travel(sl, p));
    }

    private static void travel(ServerLevel from, ServerPlayer p) {
        if (from.dimension() == Travel.FALLEN_STARS) {
            Travel.sendBack(p);
            return;
        }
        ServerLevel stars = from.getServer().getLevel(Travel.FALLEN_STARS);
        if (stars == null) return;
        Travel.rememberReturn(p);
        BlockPos stand = arrive(stars, p.getBlockX(), p.getBlockZ());
        Travel.teleport(p, stars, Vec3.atBottomCenterOf(stand));
        p.setPortalCooldown(100);
        stars.playSound(null, stand, SoundEvents.END_PORTAL_SPAWN, SoundSource.PLAYERS, 0.8f, 1.5f);
    }

    /** Where an arrival stands and where its return portal goes ({@link #arrival}). */
    public record Arrival(BlockPos stand, BlockPos portal) {}

    /** How far from the gate's column {@link #arrival} looks for a clear spot (blocks). */
    public static final int ARRIVAL_SEARCH = 48;

    /** Where the fallback platform goes over the void with no ground near: over the plain (184 to 193), not in the sponge. */
    public static final int FALLBACK_Y = 196;

    /**
     * Takes an arrival from the gate at (x, z) to the Fallen Stars: finds its spot ({@link #arrival}), turns the natural
     * starstone there into the return portal (or reuses the one an earlier trip from the same gate made), and returns where
     * the traveller stands. Over the void with no ground near (no spot found) a small platform of starstone bricks at
     * {@link #FALLBACK_Y} carries both.
     */
    public static BlockPos arrive(ServerLevel stars, int x, int z) {
        return arrive(stars, x, z, arrival(stars, x, z));
    }

    /** {@link #arrive(ServerLevel, int, int)} with the arrival found already (null: the platform). */
    public static BlockPos arrive(ServerLevel stars, int x, int z, Arrival a) {
        if (a == null) {
            BlockPos stand = Travel.platform(stars, new BlockPos(x, FALLBACK_Y, z), Stars.STARSTONE_BRICKS.get().defaultBlockState(), 3);
            stars.setBlockAndUpdate(new BlockPos(x + 3, FALLBACK_Y, z), Stars.STAR_PORTAL.get().defaultBlockState());
            return stand;
        }
        if (!stars.getBlockState(a.portal()).is(Stars.STAR_PORTAL.get())) {
            stars.setBlockAndUpdate(a.portal(), Stars.STAR_PORTAL.get().defaultBlockState());
        }
        return a.stand();
    }

    /**
     * Where an arrival from the gate at (x, z) stands in the Fallen Stars (R-2c): on the terrain itself, its height taken
     * from the generator (a sanctum floating over the column does not count: arrivals used to land on its pillars, its
     * bridges or its fight floor), on natural starstone, with room to stand, in a column no structure piece reaches into
     * within 3 blocks over the ground; and the return portal 3 blocks east of it on natural starstone too (never a structure's
     * block), at most 2 higher or lower. The column at (x, z) if it qualifies, else the nearest one found in rings out to
     * {@link #ARRIVAL_SEARCH} blocks; null if none does (over the void).
     */
    public static Arrival arrival(ServerLevel stars, int x, int z) {
        return arrival(stars, x, z, s -> s.is(Stars.STARSTONE.get()) || s.is(Stars.STARLIT_STARSTONE.get()));
    }

    /**
     * {@link #arrival(ServerLevel, int, int)} in any level, {@code natural} telling its natural ground (the GameTests: the test
     * server has no Fallen Stars, so they run it in its End, on end stone).
     */
    public static Arrival arrival(ServerLevel level, int x, int z, java.util.function.Predicate<BlockState> natural) {
        for (int r = 0; r <= ARRIVAL_SEARCH; r += 2) {
            for (int dx = -r; dx <= r; dx += 2) {
                for (int dz = -r; dz <= r; dz += 2) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != r) continue;
                    Arrival a = arrivalAt(level, x + dx, z + dz, natural);
                    if (a != null) return a;
                }
            }
        }
        return null;
    }

    private static Arrival arrivalAt(ServerLevel level, int x, int z, java.util.function.Predicate<BlockState> natural) {
        BlockPos ground = naturalGround(level, x, z, natural);
        if (ground == null) return null;
        // the portal's column: natural ground, or the return portal an earlier trip from this column made (reused: repeated
        // trips do not scatter portals)
        BlockPos portal = naturalGround(level, x + 3, z, natural.or(st -> st.is(Stars.STAR_PORTAL.get())));
        if (portal == null || Math.abs(portal.getY() - ground.getY()) > 2) return null;
        return new Arrival(ground.above(), portal);
    }

    /**
     * The terrain's top block at (x, z) (the generator's height), if it is natural ground with two blocks of room over it
     * and no structure piece in it or within 3 blocks over it; else null.
     */
    private static BlockPos naturalGround(ServerLevel stars, int x, int z, java.util.function.Predicate<BlockState> natural) {
        stars.getChunk(x >> 4, z >> 4); // generated in full: structures and features are placed
        var gen = stars.getChunkSource().getGenerator();
        int y = gen.getBaseHeight(x, z, net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, stars,
                stars.getChunkSource().randomState());
        if (y <= stars.getMinBuildHeight() + 1) return null;
        BlockPos top = new BlockPos(x, y - 1, z);
        if (!natural.test(stars.getBlockState(top))) return null;
        for (int dy = 1; dy <= 2; dy++) {
            if (!stars.getBlockState(top.above(dy)).getCollisionShape(stars, top.above(dy)).isEmpty()) return null;
        }
        for (int dy = 0; dy <= 4; dy++) {
            if (stars.structureManager().getStructureWithPieceAt(top.above(dy), s -> true).isValid()) return null;
        }
        return top;
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource r) {
        for (int i = 0; i < 2; i++) {
            level.addParticle(ParticleTypes.END_ROD, pos.getX() + r.nextFloat(), pos.getY() + 0.8, pos.getZ() + r.nextFloat(), 0, 0.04 + r.nextFloat() * 0.05, 0);
        }
        if (r.nextInt(4) == 0) level.addParticle(ParticleTypes.REVERSE_PORTAL, pos.getX() + r.nextFloat(), pos.getY() + 0.8, pos.getZ() + r.nextFloat(), 0, 0.1, 0);
    }
}

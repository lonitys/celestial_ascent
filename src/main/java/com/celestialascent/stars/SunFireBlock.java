package com.celestialascent.stars;

import com.celestialascent.boss.ArenaEditData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/**
 * Sun fire: the Sun Herald's burning ground (Bosses 2.0), the mod's own stand-in for fire, which a boss may never place
 * (lane guide rule 4.3: vanilla fire spreads outside the arena record and burns bases). It exists only as the Herald's
 * arena edit ({@link com.celestialascent.boss.ArenaEdits}), so the record always takes it back: at its edit's expiry,
 * at the end of the fight, or by the safety sweep.
 *
 * <p>Harmless to the world: it never spreads (no fire tick, it is no {@code BaseFireBlock} and not in
 * {@code #minecraft:fire}), never burns a block (it is no fire to any flammability check) or an item lying in it, and
 * never sets anything alight. It has no collision and no outline (nothing to hit or stand on), is replaceable (a player
 * may smother it with a block, which then wins over the edit as every player's block does), drops nothing and has no
 * item (it cannot be obtained). Its light is {@value #LIGHT}: ice and snow layers next to it never melt (they melt in
 * block light above 11, minus a block of light lost entering them), so it makes no water outside the record. It needs
 * sturdy ground under it and goes out without it.
 *
 * <p>It burns whoever stands in it only through its Herald: the Herald's own tick burns every enemy standing in its
 * sun fire ({@code SunHerald.SUN_FIRE_DAMAGE} every {@code SunHerald.SUN_FIRE_EVERY} ticks), as its boss damage of its
 * own type ({@link SunFireDamage}: no knockback, past shields, no fire damage), and only while it is there. Left without its Herald (unloaded, gone), its sun fire is only light until the record takes it
 * back.
 *
 * <p>It never outlives the record: every {@value #CHECK_TICKS} ticks (a scheduled tick from the moment it is placed, and
 * random ticks as a backstop) it checks that it still stands as a boss's recorded edit ({@link
 * ArenaEditData#isBossPlaced}), and goes out (air) where it does not: copied by a structure block or a clone, set by a
 * command, or its record lost.
 */
public class SunFireBlock extends Block {
    /** Light level: as bright as it may be without melting ice or snow layers next to it. */
    public static final int LIGHT = 11;
    /** Ticks between its checks that it is still a recorded arena edit. */
    public static final int CHECK_TICKS = 100;

    public SunFireBlock(Properties props) {
        super(props);
    }

    /** No outline: the crosshair passes through to the ground under it (it cannot be hit or picked). */
    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return Shapes.empty();
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return Shapes.empty();
    }

    /** It burns on sturdy ground only. */
    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        BlockPos below = pos.below();
        return level.getBlockState(below).isFaceSturdy(level, below, Direction.UP);
    }

    /** Its ground broken away: it goes out (the record then puts the original back there, as for any broken edit). */
    @Override
    protected BlockState updateShape(BlockState state, Direction dir, BlockState neighbour, LevelAccessor level, BlockPos pos, BlockPos neighbourPos) {
        return dir == Direction.DOWN && !canSurvive(state, level, pos) ? Blocks.AIR.defaultBlockState() : state;
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moving) {
        if (!level.isClientSide && !old.is(this)) level.scheduleTick(pos, this, CHECK_TICKS);
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (goOutUnlessRecorded(level, pos, state)) return;
        level.scheduleTick(pos, this, CHECK_TICKS);
    }

    @Override
    protected boolean isRandomlyTicking(BlockState state) {
        return true;
    }

    @Override
    protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        goOutUnlessRecorded(level, pos, state);
    }

    /**
     * Whether sun fire at {@code pos} stands as a boss's recorded arena edit (the record's top layer there is sun fire):
     * the only way it may stand.
     */
    public static boolean recorded(ServerLevel level, BlockPos pos, BlockState state) {
        return ArenaEditData.get(level).isBossPlaced(pos, state);
    }

    /** Goes out (air) unless it is a recorded edit; true if it went out. */
    private static boolean goOutUnlessRecorded(ServerLevel level, BlockPos pos, BlockState state) {
        if (recorded(level, pos, state)) return false;
        level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        return true;
    }

    /** Mobs keep out of it, as out of fire. */
    @Override
    public @Nullable PathType getBlockPathType(BlockState state, BlockGetter level, BlockPos pos, @Nullable Mob mob) {
        return PathType.DAMAGE_FIRE;
    }

    @Override
    public @Nullable PathType getAdjacentBlockPathType(BlockState state, BlockGetter level, BlockPos pos, @Nullable Mob mob, PathType originalType) {
        return PathType.DANGER_FIRE;
    }

    /** A few golden sparks rising from it, and now and then a soft crackle (client). */
    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (random.nextInt(4) == 0) {
            level.addParticle(ParticleTypes.SMALL_FLAME, pos.getX() + random.nextDouble(), pos.getY() + 0.2 + random.nextDouble() * 0.5,
                    pos.getZ() + random.nextDouble(), 0, 0.02, 0);
        }
        if (random.nextInt(48) == 0) {
            level.playLocalSound(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, SoundEvents.FIRE_AMBIENT, SoundSource.BLOCKS,
                    0.4f + random.nextFloat() * 0.3f, 1.3f + random.nextFloat() * 0.3f, false);
        }
    }
}

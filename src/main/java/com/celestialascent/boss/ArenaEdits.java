package com.celestialascent.boss;

import com.celestialascent.CelestialAscent;
import com.celestialascent.core.ModConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.fml.loading.FMLEnvironment;

import java.util.UUID;

/**
 * Arena edits (spec 1.7): the only way a boss changes blocks during its fight ({@link CelestialBoss#arena()}). Every
 * change is recorded in the level's {@link ArenaEditData} under the boss's UUID, so it survives restarts, and restored
 * afterwards: at the end of the DEATH scene (after the loot), right away when the boss is removed in any other way
 * except a chunk unload (discard, despawn), and by the safety sweep for a boss not seen for 30 minutes of game time.
 *
 * <p>Rules for boss code:
 * <ul>
 * <li>Change blocks only through {@link #set}. When it returns false (refused, or {@code fights.arenaChanges} is off),
 *     fall back to a damage zone shown with a warning zone.</li>
 * <li>Fluids: place source blocks only into air. Flowing fluid that physics spreads from them is not recorded, and it
 *     dries up once the sources are restored (the restore wakes the fluids beside each position).</li>
 * <li>Never place gravity blocks (sand, gravel, concrete powder, anvils): they would fall out of the record, so set
 *     refuses them. Don't take away the block under a gravity block either: it would fall on the next update.</li>
 * <li>Blocks with a block entity are never replaced, and never placed.</li>
 * </ul>
 * Edits and restores use {@link ArenaEditData#FLAGS}: clients see them, neighbours are not updated, nothing drops.
 */
public final class ArenaEdits {
    /** Edits are allowed within this many blocks (horizontally) of the boss's home. */
    public static final int RADIUS = 32;
    /** A loaded boss tells its arena data it is still around every this many ticks (scenes included). */
    public static final int HEARTBEAT = 100;
    /** Blocks no boss ever changes: bedrock, portals, command blocks, spawners, our altars, pedestals and gates. */
    public static final TagKey<Block> PROTECTED = TagKey.create(Registries.BLOCK,
            ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "arena_protected"));
    private static final org.slf4j.Logger LOGGER = com.mojang.logging.LogUtils.getLogger();

    private final CelestialBoss boss;

    ArenaEdits(CelestialBoss boss) {
        this.boss = boss;
    }

    /** Whether bosses may change their arena ({@code fights.arenaChanges}; the default before the config loads). */
    public static boolean enabled() {
        try {
            return ModConfig.ARENA_CHANGES.get();
        } catch (IllegalStateException notLoaded) {
            return ModConfig.ARENA_CHANGES.getDefault();
        }
    }

    /** Whether a position lies within {@link #RADIUS} blocks of home, measured horizontally (any height). */
    public static boolean withinReach(BlockPos home, BlockPos pos) {
        long dx = pos.getX() - home.getX(), dz = pos.getZ() - home.getZ();
        return dx * dx + dz * dz <= (long) RADIUS * RADIUS;
    }

    /**
     * Puts {@code state} at {@code pos} for this boss's fight, recording the original the first time the position
     * changes (and what the boss put there). Refused, with false and no change, when:
     * <ul>
     * <li>arena changes are off in the config, or this is not the server, or the boss is gone;</li>
     * <li>the position lies more than {@link #RADIUS} blocks (horizontally) from the boss's home, or in an unloaded
     *     chunk or outside the build height;</li>
     * <li>the block there has a block entity (a chest, a spawner), is in {@link #PROTECTED} or cannot be broken;</li>
     * <li>the block there holds a fluid the boss did not place (water, lava, a waterlogged block);</li>
     * <li>another boss has changed that position;</li>
     * <li>{@code state} has a block entity or is a gravity block (a programming error: it throws in development).</li>
     * </ul>
     * A block a player put over this boss's edit becomes the ground: the old record goes, and the player's block is what
     * is restored there. Putting a position's original back drops its record.
     *
     * @return true if the block at {@code pos} is now {@code state}
     */
    public boolean set(BlockPos pos, BlockState state) {
        if (!(boss.level() instanceof ServerLevel level) || boss.isRemoved() || !enabled()) return false;
        if (!placeable(state)) return false;
        if (!withinReach(boss.home(), pos) || !level.isLoaded(pos)) return false;
        ArenaEditData data = ArenaEditData.get(level);
        UUID id = boss.getUUID();
        long key = pos.asLong();
        UUID owner = data.owner(key);
        if (owner != null && !owner.equals(id)) return false;
        BlockState now = level.getBlockState(pos);
        ArenaEditData.Edit edit = owner == null ? null : data.edit(id, key);
        if (edit != null && !ArenaEditData.stillTheBoss(now, edit)) {
            data.forget(id, key); // a player built here: their block is the ground now
            edit = null;
        }
        if (edit == null && !changeable(level, pos, now)) return false;
        if (now == state) return true;
        BlockState original = edit == null ? now : edit.original();
        if (!level.setBlock(pos, state, ArenaEditData.FLAGS)) return false;
        if (state == original) data.forget(id, key);
        else data.put(id, key, new ArenaEditData.Edit(original, state), level.getGameTime());
        return true;
    }

    /** Whether a boss may change a block it has not changed yet: no block entity, not protected, breakable, no fluid. */
    private static boolean changeable(ServerLevel level, BlockPos pos, BlockState now) {
        return !now.hasBlockEntity() && !now.is(PROTECTED) && now.getDestroySpeed(level, pos) >= 0
                && now.getFluidState().isEmpty();
    }

    /** A boss never places a block with a block entity or a gravity block: it fails in development, logs in production. */
    private boolean placeable(BlockState state) {
        String why = state.hasBlockEntity() ? "has a block entity" : state.getBlock() instanceof FallingBlock ? "falls" : null;
        if (why == null) return true;
        String what = "arena edit of " + boss.bossId() + ": " + state + " " + why + " and could not be restored safely";
        LOGGER.warn(what);
        if (!FMLEnvironment.production) throw new IllegalArgumentException(what);
        return false;
    }

    /**
     * Restores every edit of this boss in loaded chunks, from the top down: where the boss's block still stands or the
     * place is free again (a player broke it, ice melted), the original comes back; a block a player put there stays.
     * The records go either way. Edits in unloaded chunks stay recorded (see {@link ArenaEditData#restore}).
     */
    public void restoreAll() {
        if (boss.level() instanceof ServerLevel level) ArenaEditData.get(level).restore(level, boss.getUUID(), p -> true);
    }

    /** Number of positions this boss has changed that are not restored yet. */
    public int count() {
        return boss.level() instanceof ServerLevel level ? ArenaEditData.get(level).count(boss.getUUID()) : 0;
    }

    /** The boss is loaded: its edits are not swept. */
    void heartbeat() {
        if (boss.level() instanceof ServerLevel level) ArenaEditData.get(level).seen(boss.getUUID(), level.getGameTime());
    }

    /** The boss is removed for good: restores what can be restored now, and the rest goes when its chunks load. */
    void restoreForGood() {
        if (!(boss.level() instanceof ServerLevel level)) return;
        ArenaEditData data = ArenaEditData.get(level);
        data.restore(level, boss.getUUID(), p -> true);
        data.release(boss.getUUID());
    }
}

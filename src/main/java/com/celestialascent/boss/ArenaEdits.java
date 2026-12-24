package com.celestialascent.boss;

import com.celestialascent.CelestialAscent;
import com.celestialascent.core.ModConfig;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Fallable;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.PointedDripstoneBlock;
import net.minecraft.world.level.block.piston.MovingPistonBlock;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.piston.PistonHeadBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import net.neoforged.neoforge.event.EventHooks;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

/**
 * Arena edits (spec 1.7): the only way a boss changes blocks during its fight ({@link CelestialBoss#arena()}). Every
 * change is recorded in the level's {@link ArenaEditData} under the boss's UUID, so it survives restarts, and restored
 * afterwards: at the end of the DEATH scene (after the loot), right away when the boss is removed in any other way
 * except a chunk unload (discard, despawn), and by the safety sweep for a boss not seen for 30 minutes of game time.
 * While recorded, a boss-placed block drops nothing and no piston moves it ({@link ArenaLoot}, {@link ArenaEditData}).
 *
 * <p>Rules for boss code:
 * <ul>
 * <li>Change blocks only through {@link #set}. When it returns false (refused, {@code fights.arenaChanges} off, or mob
 *     griefing not allowed there), fall back to a damage zone shown with a warning zone. A block of the boss's own arena
 *     that only shows the fight's state (a lamp lit) may go through {@link #signal}, which those switches do not refuse:
 *     only how a block looks, never the ground (the same block, fluid and collision shape, {@link #sameGround}).</li>
 * <li>Fluids: place water sources only into air. Flowing water that physics spreads from them is not recorded, and it
 *     dries up once the sources are taken back or restored (both wake the fluids around). set refuses water, ice and
 *     frosted ice next to lava, and any opening lava beside or above could pour into. Keep water sources and ice well
 *     away from lava: their flow (and the water of ice that a light source melts) is not checked, and where it meets
 *     lava it makes cobblestone or obsidian outside the record.</li>
 * <li>No fire and no lava, ever: their spread changes blocks outside the record and can burn player bases, so set
 *     refuses them. Burning ground is a warning zone with a damage zone, or the planned non-spreading sun fire block.</li>
 * <li>No gravity blocks (sand, gravel, concrete powder, anvils, pointed dripstone): they would fall out of the record.
 *     set refuses them, and refuses to take away the support of one (sand above, a stalactite below).</li>
 * <li>Blocks with a block entity and parts of two-block things (doors, tall plants, beds, extended pistons) are never
 *     replaced, and never placed.</li>
 * </ul>
 * Edits and restores use {@link ArenaEditData#FLAGS}: clients see them, neighbours are not updated, nothing drops.
 */
public final class ArenaEdits {
    /** Edits are allowed within this many blocks (horizontally) of the boss's home. */
    public static final int RADIUS = 32;
    /** A loaded boss tells its arena data it is still around every this many ticks (scenes included). */
    public static final int HEARTBEAT = 100;
    /**
     * Blocks no boss ever changes: what the wither cannot break (bedrock, end portals, barriers, command and structure
     * blocks, ...), portals, spawners, respawn anchors, lodestones, and our altars, pedestals and gates.
     */
    public static final TagKey<Block> PROTECTED = TagKey.create(Registries.BLOCK,
            ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "arena_protected"));
    /**
     * Natural ground of the three dimensions that a boss may cover or replace as the top of its arena (the Frost Titan's
     * freeze, cracks, crumbling floors): soil, sand, gravel, clay, natural stone, snow, nether and end ground. Terracotta
     * and sandstone, common in builds, are left out; plain stone or dirt that someone built with can still count, and is
     * restored after the fight like every edit. Whatever a boss does with it still goes through {@link #set}, which keeps
     * every other rule.
     */
    public static final TagKey<Block> NATURAL_GROUND = TagKey.create(Registries.BLOCK,
            ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "arena_natural_ground"));
    /**
     * The mark of a fixed tag ({@link #fixed}): its edits are no target of the fight, a boss's floor reskin or a lamp it
     * lit (B3a: the First Ascendant's realm floors and gate lamps, and his Ender cover, the pillars and pylon bodies), so
     * no player but a creative one breaks them, in any level (TrialEvents.onBreak): a break would only dig a pit or open
     * a hole until the restore. Every other edit stays as breakable as before (in a running arena a boss's rods, crystals
     * and reefs: decision D9's final fix). Carried in the tag itself, so it holds after a reload with no change to the
     * saved data.
     */
    public static final String FIXED = "fixed/";
    private static final org.slf4j.Logger LOGGER = com.mojang.logging.LogUtils.getLogger();

    /** {@code tag} marked fixed ({@link #FIXED}): players who are not creative do not break its edits. */
    public static String fixed(String tag) {
        return FIXED + tag;
    }

    /** Whether a tag is fixed ({@link #fixed}); false for none. */
    public static boolean isFixed(@org.jetbrains.annotations.Nullable String tag) {
        return tag != null && tag.startsWith(FIXED);
    }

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

    /**
     * Whether this boss may change its arena at all now: arena changes are on and mob griefing is allowed where it is.
     * Claims are asked per position ({@link #set}), so a true here can still meet refusals.
     */
    public boolean allowed() {
        return boss.level() instanceof ServerLevel level && !boss.isRemoved() && enabled() && EventHooks.canEntityGrief(level, boss);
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
     * <li>arena changes are off in the config, mob griefing is not allowed there (the {@code mobGriefing} game rule, or a
     *     claim mod protecting the land), this is not the server, or the boss is gone;</li>
     * <li>the position lies more than {@link #RADIUS} blocks (horizontally) from the boss's home, or in an unloaded
     *     chunk or outside the build height;</li>
     * <li>the block there has a block entity (a chest, a spawner), is in {@link #PROTECTED}, cannot be broken, is part
     *     of a two-block thing (a door, a tall plant, an extended piston), or is obsidian next to a portal (its frame);</li>
     * <li>the block there holds a fluid the boss did not place (water, lava, a waterlogged block);</li>
     * <li>{@code state} would leave a gravity block without support (sand above it, a stalactite below it);</li>
     * <li>lava beside or above could pour in ({@code state} lets fluid through on that side), or {@code state} holds
     *     water, or is ice or frosted ice (which lava's light melts), and touches lava (it would make cobblestone or
     *     obsidian outside the record);</li>
     * <li>a land-claim mod refuses the boss's {@link net.neoforged.neoforge.event.entity.living.LivingDestroyBlockEvent}
     *     for the block there, or its {@link net.neoforged.neoforge.event.level.BlockEvent.EntityPlaceEvent} for the new
     *     one (both asked before anything changes);</li>
     * <li>another boss has changed that position;</li>
     * <li>{@code state} has a block entity, falls, burns or is lava, or is part of a two-block thing (a programming error:
     *     it throws in development).</li>
     * </ul>
     * A block a player put over this boss's edit becomes the ground: the old record goes, and the player's block is what
     * is restored there. Putting a position's original back drops its record. When a fluid is involved (the block
     * replaced, the new one or the recorded original), the fluids around are woken, so flow from a water source the boss
     * takes back dries up; otherwise they are left alone, so no fluid pours into an opening the boss makes.
     *
     * @return true if the block at {@code pos} is now {@code state}
     */
    public boolean set(BlockPos pos, BlockState state) {
        return set(pos, state, null, ArenaEditData.FOREVER);
    }

    /**
     * {@link #set(BlockPos, BlockState)} as a layer with a {@code tag} (or null) and an expiry: at game time
     * {@code expiresAt} ({@link ArenaEditData#FOREVER}: with the fight) the layer ends by itself, and the block becomes
     * what was under it, the boss's earlier edit there (frozen ground under a wall) or the original. Tag and expiry are
     * saved with the level, and the level's own tick ends the layer, so it ends on time with the boss unloaded and after a
     * restart; in an unloaded chunk it ends as the chunk loads. Find a group again with {@link #positions(String)} (after
     * a reload too) and end it early with {@link #expire(String)}. Same rules and refusals as the plain set; a set that
     * changes nothing (the state is there already) records nothing.
     */
    public boolean set(BlockPos pos, BlockState state, @org.jetbrains.annotations.Nullable String tag, long expiresAt) {
        if (!(boss.level() instanceof ServerLevel level) || boss.isRemoved() || !enabled()) return false;
        if (!EventHooks.canEntityGrief(level, boss)) return false;
        return put(level, pos, state, tag, expiresAt, false);
    }

    /**
     * A signal of the fight on the boss's own arena (B3a: the First Ascendant's gate lamp, lit for his standing realm):
     * the block at {@code pos} turned into {@code state}, another state of the same block, as a layer with a {@code tag}
     * and an expiry. It is recorded, and restored, as every edit of {@link #set}: at its expiry or {@link #expire}, at the
     * end of the DEATH scene, when the boss is removed, by the safety sweep, and from the saved record after a restart.
     * Unlike set it asks neither switch nor claim (arena changes off, mob griefing off, a claim mod): it neither takes a
     * block away nor puts another there, it only shows the fight's state, so it stands where the arena refuses every other
     * change. Refused, with false, where {@code state} would change the ground ({@link #sameGround}: another block than the
     * one there, another fluid, as a waterlogged block's, or another collision shape, as a trapdoor opened or a slab made
     * double), and by set's other rules (the server, the boss still there, reach, a loaded chunk, another boss's position,
     * a block a boss may not change).
     *
     * @return true if the block at {@code pos} is now {@code state}
     */
    public boolean signal(BlockPos pos, BlockState state, String tag, long expiresAt) {
        if (!(boss.level() instanceof ServerLevel level) || boss.isRemoved()) return false;
        return put(level, pos, state, tag, expiresAt, true);
    }

    /**
     * {@link #set} and {@link #signal} once their switches are passed: {@code signal} keeps the ground what it is (only
     * how the block looks may change, {@link #sameGround}) and asks no claim; everything else is the same.
     */
    private boolean put(ServerLevel level, BlockPos pos, BlockState state, @org.jetbrains.annotations.Nullable String tag, long expiresAt,
                        boolean signal) {
        if (!placeable(state)) return false;
        if (!withinReach(boss.home(), pos) || !level.isLoaded(pos)) return false;
        ArenaEditData data = ArenaEditData.get(level);
        UUID id = boss.getUUID();
        long key = pos.asLong();
        UUID owner = data.owner(key);
        if (owner != null && !owner.equals(id)) return false;
        BlockState now = level.getBlockState(pos);
        if (signal && !sameGround(level, pos, now, state)) return false;
        ArenaEditData.Edit edit = owner == null ? null : data.edit(id, key);
        if (edit != null && !ArenaEditData.stillTheBoss(now, edit)) {
            data.forget(id, key); // a player built here: their block is the ground now
            edit = null;
        }
        if (edit == null && !changeable(level, pos, now)) return false;
        if (now == state) return true;
        if (!keepsGravityBlocksUp(level, pos, state) || lavaWouldReach(level, pos, state)) return false;
        if (!signal && !claimAllows(level, pos, now, state)) return false;
        BlockState original = edit == null ? now : edit.original();
        if (!level.setBlock(pos, state, ArenaEditData.FLAGS)) return false;
        ArenaEditData.Layer layer = new ArenaEditData.Layer(state, tag, expiresAt);
        // An ordinary edit putting the original back ends the record, unless tagged or timed layers are kept there.
        if (state == original && layer.plain() && (edit == null || edit.plain())) data.forget(id, key);
        else data.push(id, key, original, layer, level.getGameTime());
        if (ArenaEditData.anyFluid(now, state, original)) ArenaEditData.wakeFluids(level, pos);
        return true;
    }

    /**
     * Whether a {@link #signal} may turn {@code now} at {@code pos} into {@code state}: only how the block looks changes. The
     * same block, the same fluid and the same collision shape, so it neither takes ground away nor puts any there. A lamp
     * lit is a signal; waterlogging (a water source), a trapdoor opened, a slab made double or another layer of snow
     * changes the ground, and goes through {@link #set} like every other change.
     */
    private static boolean sameGround(BlockGetter level, BlockPos pos, BlockState now, BlockState state) {
        return state.is(now.getBlock())
                && state.getFluidState().equals(now.getFluidState())
                && !Shapes.joinIsNotEmpty(now.getCollisionShape(level, pos), state.getCollisionShape(level, pos), BooleanOp.NOT_SAME);
    }

    /**
     * Asks land-claim mods first, before anything changes, the way they are asked about any mob changing a block: taking
     * a block away (the block there is not air) posts the {@link net.neoforged.neoforge.event.entity.living.LivingDestroyBlockEvent}
     * for it, and putting one there (the new state is not air) the
     * {@link net.neoforged.neoforge.event.level.BlockEvent.EntityPlaceEvent}, whose snapshot holds the block it replaces.
     * Either refusal refuses the edit, so nothing has to be put back. Because the place event is asked before the change,
     * its {@code getPlacedBlock()} (for an entity other than a player, the snapshot's state) reports the old block, not
     * the new one, as for an enderman putting down its block: claim mods decide by the position and the entity.
     */
    private boolean claimAllows(ServerLevel level, BlockPos pos, BlockState now, BlockState state) {
        if (!now.isAir() && !EventHooks.onEntityDestroyBlock(boss, pos, now)) return false;
        if (state.isAir()) return true;
        BlockSnapshot replaced = BlockSnapshot.create(level.dimension(), level, pos, ArenaEditData.FLAGS);
        return !EventHooks.onBlockPlace(boss, replaced, Direction.UP);
    }

    /**
     * Whether putting {@code state} at {@code pos} would let lava in or meet it: lava beside or above, and {@code state}
     * lets fluid through on that side (free, {@link FallingBlock#isFree}, or that face not sturdy); or {@code state}
     * holds water, or is ice or frosted ice (the lava's light melts them into water), and lava touches it on any side,
     * below too (water flowing onto lava turns it into obsidian or cobblestone). A side in an unloaded chunk counts as
     * lava.
     */
    private static boolean lavaWouldReach(ServerLevel level, BlockPos pos, BlockState state) {
        boolean free = FallingBlock.isFree(state);
        boolean water = state.getFluidState().is(FluidTags.WATER) || state.is(Blocks.ICE) || state.is(Blocks.FROSTED_ICE);
        BlockPos.MutableBlockPos n = new BlockPos.MutableBlockPos();
        for (Direction d : Direction.values()) {
            boolean pourSide = d != Direction.DOWN;
            if (!water && !pourSide) continue;
            n.setWithOffset(pos, d);
            if (!level.isLoaded(n)) return true;
            if (!level.getFluidState(n).is(FluidTags.LAVA)) continue;
            if (water || free || !state.isFaceSturdy(level, pos, d)) return true;
        }
        return false;
    }

    /**
     * Whether a boss may change a block it has not changed yet: no block entity, not protected, breakable, no fluid, not
     * part of a two-block thing, and not obsidian next to a portal.
     */
    private static boolean changeable(ServerLevel level, BlockPos pos, BlockState now) {
        return !now.hasBlockEntity() && !now.is(PROTECTED) && now.getDestroySpeed(level, pos) >= 0
                && now.getFluidState().isEmpty() && !multiPart(now) && !portalFrame(level, pos, now);
    }

    /**
     * Part of a thing that spans two blocks or more: a door or tall plant half, a bed part, a piston head or a moving
     * piston, an extended piston. Changing one part would split it (and breaking the rest could duplicate it).
     */
    static boolean multiPart(BlockState s) {
        Block b = s.getBlock();
        return s.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF) || s.hasProperty(BlockStateProperties.BED_PART)
                || b instanceof PistonHeadBlock || b instanceof MovingPistonBlock
                || (b instanceof PistonBaseBlock && s.getValue(PistonBaseBlock.EXTENDED));
    }

    /** Obsidian or crying obsidian touching a portal block: a portal's frame, never broken (an unloaded side counts). */
    private static boolean portalFrame(ServerLevel level, BlockPos pos, BlockState now) {
        if (!now.is(Blocks.OBSIDIAN) && !now.is(Blocks.CRYING_OBSIDIAN)) return false;
        BlockPos.MutableBlockPos n = new BlockPos.MutableBlockPos();
        for (Direction d : Direction.values()) {
            n.setWithOffset(pos, d);
            if (!level.isLoaded(n) || level.getBlockState(n).is(BlockTags.PORTALS)) return true;
        }
        return false;
    }

    /**
     * Whether putting {@code state} at {@code pos} leaves the gravity blocks around supported: a falling block above
     * needs something under it ({@link FallingBlock#isFree}), a stalactite below needs a sturdy face above it.
     */
    private static boolean keepsGravityBlocksUp(ServerLevel level, BlockPos pos, BlockState state) {
        if (level.getBlockState(pos.above()).getBlock() instanceof Fallable && FallingBlock.isFree(state)) return false;
        BlockState below = level.getBlockState(pos.below());
        return !(below.getBlock() instanceof PointedDripstoneBlock
                && below.getValue(PointedDripstoneBlock.TIP_DIRECTION) == Direction.DOWN
                && !state.isFaceSturdy(level, pos, Direction.DOWN));
    }

    /**
     * A boss never places a block with a block entity, a gravity block, fire or lava (any lava: source, flowing, or a
     * block holding it), or part of a two-block thing: it fails in development, logs in production.
     */
    private boolean placeable(BlockState state) {
        String why = state.hasBlockEntity() ? "has a block entity"
                : state.getBlock() instanceof Fallable ? "falls"
                : state.getBlock() instanceof BaseFireBlock ? "is fire, which spreads"
                : state.is(Blocks.LAVA) || state.getFluidState().is(FluidTags.LAVA) ? "is lava, which spreads and burns"
                : multiPart(state) ? "is part of a two-block thing"
                : null;
        if (why == null) return true;
        String what = "arena edit of " + boss.bossId() + ": " + state + " " + why + " and could not be restored safely";
        LOGGER.warn(what);
        if (!FMLEnvironment.production) throw new IllegalArgumentException(what);
        return false;
    }

    /**
     * Restores every edit of this boss in loaded chunks, from the top down: where the boss's block still stands or the
     * place is free again (a player broke it, ice melted), the original comes back; a block a player put there stays,
     * and the original drops as an item. The records go either way. Edits in unloaded chunks stay recorded (see
     * {@link ArenaEditData#restore}).
     */
    public void restoreAll() {
        if (boss.level() instanceof ServerLevel level) ArenaEditData.get(level).restore(level, boss.getUUID(), p -> true);
    }

    /**
     * Restores this boss's edits at these positions now, the way the end of the fight does ({@link #restoreAll}): for a
     * timed part of the arena that goes before the fight ends (an ice wall that melts, a pillar that sinks). Positions
     * it has not edited, or that are restored already, are skipped; edits in unloaded chunks stay recorded until the end.
     *
     * @return the number of edits restored
     */
    public int restore(Collection<BlockPos> positions) {
        if (positions.isEmpty() || !(boss.level() instanceof ServerLevel level)) return 0;
        LongOpenHashSet keys = new LongOpenHashSet(positions.size());
        for (BlockPos p : positions) keys.add(p.asLong());
        return ArenaEditData.get(level).restore(level, boss.getUUID(), keys::contains);
    }

    /**
     * A group of edits sharing a tag and an expiry (a wall, a set of pillars): {@code arena().group("frost", now + 600)}
     * then {@code .set(pos, state)} for each block. See {@link #set(BlockPos, BlockState, String, long)}.
     */
    public Group group(String tag, long expiresAt) {
        return new Group(tag, expiresAt);
    }

    /** Edits sharing a tag and an expiry ({@link #group}). */
    public final class Group {
        private final String tag;
        private final long expiresAt;

        private Group(String tag, long expiresAt) {
            this.tag = tag;
            this.expiresAt = expiresAt;
        }

        public boolean set(BlockPos pos, BlockState state) {
            return ArenaEdits.this.set(pos, state, tag, expiresAt);
        }

        public String tag() {
            return tag;
        }

        public long expiresAt() {
            return expiresAt;
        }
    }

    /**
     * Where this boss's edits with that tag stand now (loaded chunks): the top layer there has the tag and its block was
     * not broken or built over. Read from the saved record, so it finds a group after a reload too.
     */
    public List<BlockPos> positions(String tag) {
        return boss.level() instanceof ServerLevel level ? ArenaEditData.get(level).positions(level, boss.getUUID(), tag) : List.of();
    }

    /**
     * The tag of this boss's edit standing at {@code pos} ({@link ArenaEditData#standingTag}: its top layer's, the block
     * still the one put there), or null: no edit of this boss there (none, or another boss's), an untagged one, broken or
     * built over, or an unloaded chunk. Read from the saved record, so it answers after a reload too.
     */
    @org.jetbrains.annotations.Nullable
    public String standingTag(BlockPos pos) {
        if (!(boss.level() instanceof ServerLevel level)) return null;
        ArenaEditData data = ArenaEditData.get(level);
        return boss.getUUID().equals(data.owner(pos.asLong())) ? data.standingTag(level, pos) : null;
    }

    /**
     * Ends this boss's edits with that tag now, as their expiry would: each block becomes what was under that layer.
     * Shatter bursting the walls, a pillar sinking early. In unloaded chunks they end as their chunk loads
     * ({@link ArenaEditData#expire}).
     *
     * @return the number of positions that changed now
     */
    public int expire(String tag) {
        if (!(boss.level() instanceof ServerLevel level)) return 0;
        return ArenaEditData.get(level).expire(level, boss.getUUID(), tag);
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

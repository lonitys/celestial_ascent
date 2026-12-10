package com.celestialascent.boss;

import com.celestialascent.CelestialAscent;
import com.celestialascent.core.Scheduler;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongArrays;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongPredicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Fallable;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.piston.PistonStructureResolver;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.level.PistonEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The arena edits of every boss in one level ({@link ArenaEdits}, spec 1.7): per boss UUID, the state each position had
 * before the boss first changed it and the state the boss put there, and the game time the boss was last seen. Saved
 * with the level ({@code data/celestialascent_arena_edits.dat}), so edits survive restarts. A position belongs to one
 * boss at a time.
 *
 * <p>Safety sweep: when a chunk loads, the edits in it of every boss that has not been seen for {@link #SWEEP_AFTER}
 * game ticks and is not loaded in this level are restored ({@link #sweep}); a boss removed for good is "released" and
 * its edits left in unloaded chunks go as soon as those load. Entities load after their chunk's blocks, so the sweep can
 * also run around a boss that is coming back after more than 30 minutes away, before the boss itself is loaded: that
 * only resets its arena early (the restore is the same as at the end of a fight, and the boss fights on without it).
 *
 * <p>While a position is recorded, its boss-placed block drops nothing when broken or blown up ({@link ArenaLoot}), and
 * no piston may move it, destroy it or push something into it ({@link #onPiston}): boss blocks cannot be farmed or
 * carried out of the record.
 *
 * <p>Layers: a boss's changes at one position stack ({@link Edit}, {@link Layer}). A layer may carry a tag (to find or end
 * a group of edits) and an expiry; timed layers end in this data's own level tick ({@link #onLevelTick}), so they end on
 * time with the boss unloaded and after a restart. A timed layer due in an unloaded chunk waits for that chunk to load,
 * as every edit there does. When a layer ends, the block becomes the layer under it, or the original once none is left.
 *
 * <p>Save size: a palette of block states per boss, then arrays (position, original, top state, and per layer its state,
 * tag and expiry): about 30 bytes per edit before compression, about 90 KB for 3000 edits.
 */
@EventBusSubscriber(modid = CelestialAscent.MODID)
public final class ArenaEditData extends SavedData {
    public static final String NAME = "celestialascent_arena_edits";
    /** Game ticks (30 minutes) after which a boss that is not loaded counts as gone: its edits go as their chunks load. */
    public static final long SWEEP_AFTER = 36_000;
    /** lastSeen of a boss removed for good: what is left of its edits (in unloaded chunks) goes when those chunks load. */
    static final long RELEASED = Long.MIN_VALUE / 2;
    /** How far up a living thing a restored block traps is moved to find room (blocks). */
    static final int UNSTICK_UP = 8;
    /**
     * Block flags of every edit and every restore: send to clients (2) and skip the neighbours' shape updates (16).
     * Without neighbour updates (1) and shape updates nothing attached pops off and drops, and redstone is not woken.
     */
    static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    /** Expiry of a layer that never ends by itself: it lasts until the fight ends. */
    public static final long FOREVER = Long.MAX_VALUE;

    /**
     * One change a boss made at a position, stacked over its earlier ones there: the state it put there, an optional tag
     * (to find or end a group of edits: {@link ArenaEdits#positions(String)}, {@link ArenaEdits#expire(String)}) and the
     * game time it ends by itself ({@link #FOREVER}: with the fight).
     */
    public record Layer(BlockState placed, @Nullable String tag, long expiresAt) {
        public boolean timed() {
            return expiresAt != FOREVER;
        }

        /** No tag and no expiry: an ordinary edit, which a later ordinary edit of the boss there replaces. */
        boolean plain() {
            return tag == null && !timed();
        }
    }

    /**
     * One position a boss changed: the state before its first change there, and its changes there as a stack of layers,
     * the top one standing there now ({@link #placed}). When a layer ends, the block becomes the layer under it, or the
     * original once none is left: a glacier wall over frozen ground melts back to the snow, not to the grass.
     */
    public static final class Edit {
        private final BlockState original;
        private final List<Layer> layers;

        Edit(BlockState original, List<Layer> layers) {
            if (layers.isEmpty()) throw new IllegalArgumentException("an edit needs a layer");
            this.original = original;
            this.layers = new ArrayList<>(layers);
        }

        public BlockState original() {
            return original;
        }

        /** What the boss has standing there now: the top layer's state. */
        public BlockState placed() {
            return top().placed();
        }

        public Layer top() {
            return layers.get(layers.size() - 1);
        }

        public List<Layer> layers() {
            return java.util.Collections.unmodifiableList(layers);
        }

        boolean timed() {
            for (Layer l : layers) {
                if (l.timed()) return true;
            }
            return false;
        }

        boolean plain() {
            for (Layer l : layers) {
                if (!l.plain()) return false;
            }
            return true;
        }
    }

    private static final class Entry {
        long lastSeen;
        final Long2ObjectOpenHashMap<Edit> edits = new Long2ObjectOpenHashMap<>();
        /** Number of edits per chunk ({@link ChunkPos#toLong}), so a chunk load finds its edits without a scan. */
        final Long2IntOpenHashMap chunks = new Long2IntOpenHashMap();
        /** Positions with a timed layer, for the expiry. */
        final LongOpenHashSet timed = new LongOpenHashSet();
    }

    private final Map<UUID, Entry> entries = new HashMap<>();
    /**
     * When {@link #onLevelTick} next runs {@link #expireDue} (Long.MAX_VALUE: never): the earliest expiry among the timed
     * layers, recomputed when the timed layers changed ({@link #expiryDirty}) and after each run.
     */
    private long nextExpiry = Long.MAX_VALUE;
    /** The timed layers changed (one added or gone) since {@link #nextExpiry} was computed. */
    private boolean expiryDirty;
    /** The boss that edited each position. */
    private final Long2ObjectOpenHashMap<UUID> owners = new Long2ObjectOpenHashMap<>();

    private static final Factory<ArenaEditData> FACTORY = new Factory<>(ArenaEditData::new, ArenaEditData::load, null);

    public static ArenaEditData get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(FACTORY, NAME);
    }

    private static long chunkOf(long pos) {
        return ChunkPos.asLong(BlockPos.getX(pos) >> 4, BlockPos.getZ(pos) >> 4);
    }

    // ---- records ---------------------------------------------------------------------------------

    /** The boss whose edit this position is, or null. */
    @Nullable
    UUID owner(long pos) {
        return owners.get(pos);
    }

    /** The boss's edit at this position, or null. */
    @Nullable
    Edit edit(UUID boss, long pos) {
        Entry e = entries.get(boss);
        return e == null ? null : e.edits.get(pos);
    }

    /**
     * Whether {@code broken} is the block a boss placed at this recorded position (whatever its properties): then it drops
     * nothing ({@link ArenaLoot}). A player's own different block there drops as usual. Counts while the position is
     * recorded, also while its boss is unloaded.
     */
    public boolean isBossPlaced(BlockPos pos, BlockState broken) {
        long key = pos.asLong();
        UUID boss = owners.get(key);
        Edit edit = boss == null ? null : edit(boss, key);
        return edit != null && broken.is(edit.placed().getBlock());
    }

    /**
     * The tag of the edit standing at this position (its top layer's), or null: no boss's edit there, an untagged one, or
     * the block is no longer the one placed (broken, built over). Read from the record, so it answers also while the
     * boss that made it is unloaded (the Storm Titan's RodGuard asks it of a natural bolt's strike position). Null in an
     * unloaded chunk: the block there cannot be read without loading it.
     */
    @Nullable
    public String standingTag(ServerLevel level, BlockPos pos) {
        if (!level.isLoaded(pos)) return null;
        long key = pos.asLong();
        UUID boss = owners.get(key);
        Edit edit = boss == null ? null : edit(boss, key);
        if (edit == null) return null;
        Layer top = edit.top();
        return level.getBlockState(pos).is(top.placed().getBlock()) ? top.tag() : null;
    }

    /**
     * Whether the block at this position is one a boss raised into free space: its edit stands there (the block still the
     * one placed, as {@link #standingTag} reads it) and the position's original had no collision (air, or a cover such as
     * grass or a snow layer). A block a boss changed in place is not (a floor block reskinned: its original was the
     * floor). B3a's fall rescue lands on a reskinned floor, never on a pillar or a pylon the First Ascendant raised
     * (ZenithArena.safeFloor, Task 12). Read from the record, so it answers while the boss is unloaded; false in an
     * unloaded chunk.
     */
    public boolean raisedByBoss(ServerLevel level, BlockPos pos) {
        if (!level.isLoaded(pos)) return false;
        long key = pos.asLong();
        UUID boss = owners.get(key);
        Edit edit = boss == null ? null : edit(boss, key);
        return edit != null && level.getBlockState(pos).is(edit.placed().getBlock())
                && edit.original().getCollisionShape(level, pos).isEmpty();
    }

    /** Records (or updates) the boss's edit at a position; the boss is seen now. */
    void put(UUID boss, long pos, Edit edit, long now) {
        Entry e = entries.computeIfAbsent(boss, k -> new Entry());
        if (e.edits.put(pos, edit) == null) {
            e.chunks.addTo(chunkOf(pos), 1);
            owners.put(pos, boss);
        }
        indexTimed(e, pos, edit);
        e.lastSeen = now;
        setDirty();
    }

    /**
     * Records a change of the boss at a position (the boss is seen now): a new record with {@code original} under it, or
     * over the boss's own edit there a new top layer. A plain layer (no tag, no expiry) over a plain top replaces it, so a
     * boss changing its own block again does not stack up.
     */
    void push(UUID boss, long pos, BlockState original, Layer layer, long now) {
        Edit edit = edit(boss, pos);
        if (edit == null) edit = new Edit(original, List.of(layer));
        else if (layer.plain() && edit.top().plain()) edit.layers.set(edit.layers.size() - 1, layer);
        else edit.layers.add(layer);
        put(boss, pos, edit, now);
    }

    /** Keeps only {@code kept} (not empty) of an edit's layers; the boss is not seen by this. */
    private void relayer(Entry e, long pos, Edit edit, List<Layer> kept) {
        edit.layers.clear();
        edit.layers.addAll(kept);
        indexTimed(e, pos, edit);
        setDirty();
    }

    /**
     * Keeps the position in the boss's timed index while one of its layers is timed. The expiry is recomputed only when
     * the timed layers may have changed (the edit has one, or had one): plain edits, the bulk of a fight (a freeze, an
     * opening), never cause a recompute.
     */
    private void indexTimed(Entry e, long pos, Edit edit) {
        if (edit.timed()) {
            e.timed.add(pos);
            expiryDirty = true; // a timed layer came, or its stack changed
        } else if (e.timed.remove(pos)) {
            expiryDirty = true; // its last timed layer went
        }
    }

    /** Forgets the boss's edit at a position, and the boss once it has none left. */
    void forget(UUID boss, long pos) {
        Entry e = entries.get(boss);
        if (e == null || e.edits.remove(pos) == null) return;
        owners.remove(pos);
        if (e.timed.remove(pos)) expiryDirty = true;
        long chunk = chunkOf(pos);
        if (e.chunks.addTo(chunk, -1) <= 1) e.chunks.remove(chunk);
        if (e.edits.isEmpty()) entries.remove(boss);
        setDirty();
    }

    /**
     * Forgets every recorded position inside {@code box}, whichever boss owns it (its original and its layers go with it),
     * and every boss left with no edit; no block changes. For a structure about to be rewritten (B2b: the Trial's slots,
     * {@code TrialArena.place}, whose clear pass and template put back every block a fight there edits): no live fight
     * uses the box, so each record in it is stale (a crash saved it, its boss never came back), and left there it would
     * refuse a new boss those positions until the safety sweep ({@link #SWEEP_AFTER}). The caller's rewrite restores the
     * blocks; edits of the same bosses outside the box stay recorded.
     * <p>
     * Never call it on a box where a fight runs: its boss's records there would vanish, and with them every restore, so its
     * edits would stay for good. The Trial calls it only as it places a slot no live run holds ({@code TrialArena.place},
     * from {@code TrialStart.tryStart} at {@code TrialRuns.freeSlot}).
     *
     * @return the number of positions forgotten
     */
    public int forgetIn(BoundingBox box) {
        LongArrayList inside = new LongArrayList();
        for (LongIterator it = owners.keySet().iterator(); it.hasNext(); ) {
            long p = it.nextLong();
            if (box.isInside(BlockPos.getX(p), BlockPos.getY(p), BlockPos.getZ(p))) inside.add(p);
        }
        for (LongIterator it = inside.iterator(); it.hasNext(); ) {
            long p = it.nextLong();
            forget(owners.get(p), p);
        }
        return inside.size();
    }

    /**
     * Where the boss's edits with that tag stand now, in loaded chunks: the top layer there has the tag and the block is
     * still the one it put (not broken, not built over).
     */
    public List<BlockPos> positions(ServerLevel level, UUID boss, String tag) {
        Entry e = entries.get(boss);
        if (e == null) return List.of();
        List<BlockPos> out = new ArrayList<>();
        for (Long2ObjectMap.Entry<Edit> en : e.edits.long2ObjectEntrySet()) {
            Layer top = en.getValue().top();
            if (!tag.equals(top.tag())) continue;
            BlockPos p = BlockPos.of(en.getLongKey());
            if (level.isLoaded(p) && level.getBlockState(p).is(top.placed().getBlock())) out.add(p);
        }
        return out;
    }

    /** Number of positions the boss has changed and that are not restored yet. */
    public int count(UUID boss) {
        Entry e = entries.get(boss);
        return e == null ? 0 : e.edits.size();
    }

    /** The heartbeat of a loaded boss: it is seen now (nothing for a boss without edits). */
    void seen(UUID boss, long now) {
        Entry e = entries.get(boss);
        if (e == null || e.lastSeen == now) return;
        e.lastSeen = now;
        setDirty();
    }

    /**
     * The boss is removed for good: its edits still recorded (in unloaded chunks) go as soon as their chunks load, without
     * the 30 minutes' wait. Public as a test hook too.
     */
    public void release(UUID boss) {
        Entry e = entries.get(boss);
        if (e == null) return;
        e.lastSeen = RELEASED;
        setDirty();
    }

    /** Test hook: the game time the boss was last seen, or null without edits. */
    @Nullable
    public Long lastSeen(UUID boss) {
        Entry e = entries.get(boss);
        return e == null ? null : e.lastSeen;
    }

    /** Test hook: pretends the boss was last seen at that game time. */
    public void setLastSeen(UUID boss, long gameTime) {
        Entry e = entries.get(boss);
        if (e == null) return;
        e.lastSeen = gameTime;
        setDirty();
    }

    // ---- restoring -------------------------------------------------------------------------------

    /**
     * Whether the state now at an edited position still counts as the boss's: its own block (the same block; properties
     * may have changed, e.g. a powered lightning rod), a free place (a replaceable state: air, a fluid, fire, grass,
     * a snow layer), where a player broke the boss's block, its ice melted or broke into water, or snow fell, or its water
     * frozen ({@link #frozenWater}). Anything else is a block a player put there.
     */
    static boolean stillTheBoss(BlockState now, Edit edit) {
        return now.is(edit.placed().getBlock()) || now.canBeReplaced() || frozenWater(now, edit.placed());
    }

    /**
     * Ice or frosted ice where the boss put water: the cold froze it (vanilla's precipitation tick freezes edge sources in
     * cold biomes) or a player's Frost Walker crossed it. Still the boss's, so its restore or expiry puts the original back;
     * counted as a player's block, the ice stayed, the record went, and it later melted into a water source no record knew.
     */
    private static boolean frozenWater(BlockState now, BlockState placed) {
        return placed.is(Blocks.WATER) && (now.is(Blocks.ICE) || now.is(Blocks.FROSTED_ICE));
    }

    /**
     * Restores the edits of {@code boss} that {@code which} selects and lie in loaded chunks, from the top down so a
     * gravity block never lands on a place still to be restored:
     * <ul>
     * <li>where the boss's block still stands or the place is free ({@link #stillTheBoss}), the original comes back with
     *     {@link #FLAGS} (no drops, no neighbour updates). A restored gravity block (sand) keeps no scheduled tick, so
     *     sand that floated before floats again;</li>
     * <li>where a player built something else, the player's block stays, and the original drops as an item there (its
     *     drops with no tool; nothing for air): nothing is lost, also when a player rebuilt cover the boss broke. Where
     *     the boss had put water and the player's block took it in (a slab or fence put into the boss's water is
     *     waterlogged by it), that water goes with the record ({@link #takeBackWater}): the block would pour it out for
     *     ever.</li>
     * </ul>
     * Either way the record goes. Where a fluid is involved (the block replaced, the original or what the boss placed),
     * the fluids next to the position are woken, so flow the boss's water spread dries up; otherwise they are left alone,
     * so no lava pours into a restored opening. Afterwards living things a restored solid block traps are moved out
     * ({@link #unstick}). Edits in unloaded chunks stay recorded: a chunk is never loaded for them.
     *
     * @return the number of records that went
     */
    int restore(ServerLevel level, UUID boss, LongPredicate which) {
        return take(level, boss, which, l -> true);
    }

    /**
     * Takes away the layers {@code which} selects of the boss's edits at the positions {@code where} selects, in loaded
     * chunks, from the top down (so a gravity block never lands on a place still to change). Where the top layer goes,
     * the block becomes the layer under it, or the original once no layer is left (the record goes), if the boss's
     * block still stands there or the place is free ({@link #stillTheBoss}); where a player built over the boss's block,
     * the player's block stays, the record goes and the original drops, as in {@link #restore}. A layer under the top
     * only leaves the stack: nothing in the world changes. Living things a restored solid block traps are moved out.
     *
     * @return the number of positions whose record changed
     */
    int take(ServerLevel level, UUID boss, LongPredicate where, java.util.function.Predicate<Layer> which) {
        Entry e = entries.get(boss);
        if (e == null) return 0;
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        LongArrayList todo = new LongArrayList();
        for (Long2ObjectMap.Entry<Edit> en : e.edits.long2ObjectEntrySet()) {
            long p = en.getLongKey();
            if (!where.test(p) || !level.isLoaded(at.set(p))) continue;
            for (Layer l : en.getValue().layers) {
                if (which.test(l)) {
                    todo.add(p);
                    break;
                }
            }
        }
        long[] order = todo.toLongArray();
        LongArrays.quickSort(order, (a, b) -> Integer.compare(BlockPos.getY(b), BlockPos.getY(a)));
        LongArrayList solid = new LongArrayList();
        for (long p : order) {
            Edit edit = e.edits.get(p);
            at.set(p);
            BlockPos pos = at.immutable();
            Layer top = edit.top();
            List<Layer> kept = new ArrayList<>();
            for (Layer l : edit.layers) {
                if (!which.test(l)) kept.add(l);
            }
            if (!which.test(top)) {
                relayer(e, p, edit, kept); // a layer under the top: nothing changes in the world
                continue;
            }
            BlockState now = level.getBlockState(pos);
            BlockState original = edit.original();
            BlockState to = kept.isEmpty() ? original : kept.get(kept.size() - 1).placed();
            boolean bossStill = stillTheBoss(now, edit);
            // First: the original's drops below are no boss block's.
            if (kept.isEmpty() || !bossStill) forget(boss, p);
            else relayer(e, p, edit, kept);
            if (bossStill) {
                level.setBlock(pos, to, FLAGS);
                if (to.getBlock() instanceof Fallable) level.getBlockTicks().clearArea(new BoundingBox(pos));
                if (anyFluid(now, to, top.placed())) wakeFluids(level, pos);
                if (!to.getCollisionShape(level, pos).isEmpty()) solid.add(p);
            } else {
                if (!original.isAir() && original.getFluidState().isEmpty()) {
                    for (ItemStack drop : Block.getDrops(original, level, pos, null)) {
                        Block.popResource(level, pos, drop);
                    }
                }
                takeBackWater(level, pos, now, top.placed());
            }
        }
        unstick(level, boss, solid);
        return order.length;
    }

    /**
     * A player's block standing where the boss had put water, waterlogged by that water (a slab, stairs or a fence put
     * into it takes the water in): it keeps its block and loses the water, which was the boss's (left in, it would pour
     * out for ever once the boss's water around it is gone). Its neighbours' fluids are woken, so what it fed dries up.
     * Works from the record alone: also when the boss is unloaded or gone as its water ends.
     * <p>
     * The record cannot tell whose water a waterlogged block holds. In one rare case it is the player's own: a player
     * scoops the boss's water up with a bucket (the place is free, still the boss's), puts a slab there and waterlogs it
     * with other water (a bucket of their own). The expiry or restore dries that slab too; the player keeps the slab and
     * loses one bucket of water. Accepted: water is renewable, and a waterlogged block left where the boss's water was
     * could otherwise keep the boss's water for ever.
     */
    static void takeBackWater(ServerLevel level, BlockPos pos, BlockState now, BlockState placed) {
        if (!placed.is(Blocks.WATER) || !now.hasProperty(BlockStateProperties.WATERLOGGED)
                || !now.getValue(BlockStateProperties.WATERLOGGED)) return;
        level.setBlock(pos, now.setValue(BlockStateProperties.WATERLOGGED, false), FLAGS);
        wakeFluids(level, pos);
    }

    /**
     * Ends the boss's edits with that tag now, as their expiry would: in loaded chunks at once ({@link #take}); in
     * unloaded chunks they are made due now, so they end as their chunk loads ({@link #onChunkLoad}) and not at their own
     * later time: a tide drained early must not stand on in a chunk that was away, its reef wall gone beside it.
     *
     * @return the number of positions that changed now
     */
    public int expire(ServerLevel level, UUID boss, String tag) {
        int changed = take(level, boss, p -> true, l -> tag.equals(l.tag()));
        Entry e = entries.get(boss);
        if (e == null) return changed;
        long now = level.getGameTime();
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        for (Long2ObjectMap.Entry<Edit> en : e.edits.long2ObjectEntrySet()) {
            if (level.isLoaded(at.set(en.getLongKey()))) continue;
            Edit edit = en.getValue();
            boolean due = false;
            for (int i = 0; i < edit.layers.size(); i++) {
                Layer l = edit.layers.get(i);
                if (!tag.equals(l.tag()) || l.expiresAt() <= now) continue;
                edit.layers.set(i, new Layer(l.placed(), l.tag(), now));
                due = true;
            }
            if (due) {
                indexTimed(e, en.getLongKey(), edit);
                expiryDirty = true;
                setDirty();
            }
        }
        return changed;
    }

    // ---- expiry ----------------------------------------------------------------------------------

    /**
     * The level ticks: timed layers whose time has come end now (in loaded chunks).
     *
     * <p>After a change to the timed layers the next expiry is recomputed from every timed layer, those due now or
     * before included ({@link #recomputeExpiry}{@code (Long.MIN_VALUE)}). A change comes after the level's tick (a boss's
     * attack, a restore, a GameTest), so a layer due on the next tick is due by the time the recompute runs: counting
     * only the expiries still to come dropped it, and it stood until some other expiry or the end of the fight (the old
     * flake of {@code ArenaTimedTests.layersStack} and {@code timedEditExpires}: a neighbouring test's edit one tick
     * before their expiry). A layer already due in an unloaded chunk then costs one {@link #expireDue} that takes nothing
     * for it; after a run, {@link #nextExpiry} counts only what is still to come again.
     */
    @SubscribeEvent
    public static void onLevelTick(net.neoforged.neoforge.event.tick.LevelTickEvent.Post e) {
        if (!(e.getLevel() instanceof ServerLevel level)) return;
        ArenaEditData data = get(level);
        long now = level.getGameTime();
        if (data.expiryDirty) data.recomputeExpiry(Long.MIN_VALUE);
        if (now >= data.nextExpiry) data.expireDue(level);
    }

    /**
     * Ends every timed layer whose expiry has come, in loaded chunks ({@link #take}); one in an unloaded chunk stays due
     * and ends as its chunk loads ({@link #onChunkLoad}).
     *
     * @return the number of positions whose record changed
     */
    public int expireDue(ServerLevel level) {
        long now = level.getGameTime();
        int changed = 0;
        for (UUID boss : new ArrayList<>(entries.keySet())) {
            Entry e = entries.get(boss);
            if (e == null || e.timed.isEmpty()) continue;
            LongOpenHashSet due = new LongOpenHashSet();
            for (LongIterator it = e.timed.iterator(); it.hasNext(); ) {
                long p = it.nextLong();
                if (dueBy(e.edits.get(p), now)) due.add(p);
            }
            if (!due.isEmpty()) changed += take(level, boss, due::contains, l -> l.expiresAt() <= now);
        }
        recomputeExpiry(now);
        return changed;
    }

    private static boolean dueBy(Edit edit, long now) {
        for (Layer l : edit.layers) {
            if (l.expiresAt() <= now) return true;
        }
        return false;
    }

    /**
     * The earliest expiry after {@code after}: after a run of {@link #expireDue} ({@code after} = now) the expiries still
     * to come, since the due layers left then lie in unloaded chunks and wait for their chunk ({@link #onChunkLoad});
     * after a change to the timed layers ({@code after} = Long.MIN_VALUE) every timed layer, so one due by now is never
     * skipped (see {@link #onLevelTick}).
     */
    private void recomputeExpiry(long after) {
        expiryDirty = false;
        long next = Long.MAX_VALUE;
        for (Entry e : entries.values()) {
            for (LongIterator it = e.timed.iterator(); it.hasNext(); ) {
                for (Layer l : e.edits.get(it.nextLong()).layers) {
                    if (l.timed() && l.expiresAt() > after) next = Math.min(next, l.expiresAt());
                }
            }
        }
        nextExpiry = next;
    }

    /**
     * Whether a timed layer in that chunk is due (its chunk was unloaded when its time came). A scan of every timed
     * position, only on chunk loads in a level with arena records: a fight leaves a few hundred timed positions at most
     * (three glacier walls are about 200), a few microseconds per load, so it keeps no per-chunk index of its own.
     */
    private boolean dueIn(long chunk, long now) {
        for (Entry e : entries.values()) {
            for (LongIterator it = e.timed.iterator(); it.hasNext(); ) {
                long p = it.nextLong();
                if (chunkOf(p) == chunk && dueBy(e.edits.get(p), now)) return true;
            }
        }
        return false;
    }

    /** Whether any of the states holds a fluid (water, lava, a waterlogged block): only then are the fluids around woken. */
    static boolean anyFluid(BlockState... states) {
        for (BlockState s : states) {
            if (!s.getFluidState().isEmpty()) return true;
        }
        return false;
    }

    /** Schedules a fluid tick for every fluid beside {@code at} (in loaded chunks): it then flows or dries up. */
    static void wakeFluids(ServerLevel level, BlockPos at) {
        BlockPos.MutableBlockPos n = new BlockPos.MutableBlockPos();
        for (Direction d : Direction.values()) {
            n.setWithOffset(at, d);
            if (!level.isLoaded(n)) continue;
            FluidState f = level.getFluidState(n);
            if (!f.isEmpty()) level.scheduleTick(n.immutable(), f.getType(), f.getType().getTickDelay(level));
        }
    }

    /**
     * After a restore, once: every living thing (players too, not spectators, not the restoring boss) that a restored
     * solid block now overlaps is moved straight up onto the first free and safe space of its height ({@link #roomAbove}),
     * at most {@link #UNSTICK_UP} blocks up (a player by teleport). Without one it is nudged once toward the nearest open
     * side ({@code moveTowardsClosestSpace}, the push items get). Repeating the nudge in the same tick would change
     * nothing, since it only sets a velocity: if every side is closed too, the entity stays buried and suffocates like any
     * entity in a block until it digs out or is freed.
     */
    private static void unstick(ServerLevel level, UUID boss, LongArrayList solid) {
        if (solid.isEmpty()) return;
        LongOpenHashSet restored = new LongOpenHashSet(solid);
        int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
        for (LongIterator it = solid.iterator(); it.hasNext(); ) {
            long p = it.nextLong();
            minX = Math.min(minX, BlockPos.getX(p));
            minY = Math.min(minY, BlockPos.getY(p));
            minZ = Math.min(minZ, BlockPos.getZ(p));
            maxX = Math.max(maxX, BlockPos.getX(p));
            maxY = Math.max(maxY, BlockPos.getY(p));
            maxZ = Math.max(maxZ, BlockPos.getZ(p));
        }
        AABB area = new AABB(minX, minY, minZ, maxX + 1, maxY + 1, maxZ + 1);
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, area,
                e -> e.isAlive() && !e.isSpectator() && !e.getUUID().equals(boss))) {
            if (!overlaps(level, restored, e.getBoundingBox().deflate(1.0E-4))) continue;
            double y = roomAbove(level, e);
            if (!Double.isNaN(y)) {
                e.teleportTo(e.getX(), y, e.getZ()); // a ServerPlayer's teleportTo moves its client too
            } else {
                AABB box = e.getBoundingBox();
                e.moveTowardsClosestSpace(e.getX(), (box.minY + box.maxY) / 2, e.getZ());
                e.hurtMarked = true; // a player's client gets the push
            }
        }
    }

    /** Whether the box overlaps the collision shape of one of the restored positions. */
    private static boolean overlaps(ServerLevel level, LongOpenHashSet restored, AABB box) {
        for (BlockPos p : BlockPos.betweenClosed(Mth.floor(box.minX), Mth.floor(box.minY), Mth.floor(box.minZ),
                Mth.floor(box.maxX), Mth.floor(box.maxY), Mth.floor(box.maxZ))) {
            if (!restored.contains(p.asLong())) continue;
            VoxelShape shape = level.getBlockState(p).getCollisionShape(level, p);
            for (AABB part : shape.toAabbs()) {
                if (part.move(p).intersects(box)) return true;
            }
        }
        return false;
    }

    /**
     * The lowest whole-block height above the entity, at most {@link #UNSTICK_UP} up and within the build height, where
     * its box is free and holds nothing harmful ({@link #harmful}); or NaN.
     */
    private static double roomAbove(ServerLevel level, LivingEntity e) {
        AABB box = e.getBoundingBox();
        for (int i = 1; i <= UNSTICK_UP; i++) {
            double y = Math.floor(e.getY()) + i;
            AABB spot = box.move(0, y - e.getY(), 0);
            if (spot.maxY > level.getMaxBuildHeight()) break;
            if (level.noCollision(e, spot) && level.getBlockStates(spot).noneMatch(ArenaEditData::harmful)) return y;
        }
        return Double.NaN;
    }

    /** No place to set a trapped creature down in: lava, fire, cobwebs, sweet berry bushes, powder snow. */
    private static boolean harmful(BlockState s) {
        return s.getFluidState().is(FluidTags.LAVA) || s.is(BlockTags.FIRE) || s.is(Blocks.COBWEB) || s.is(Blocks.SWEET_BERRY_BUSH)
                || s.is(Blocks.POWDER_SNOW);
    }

    // ---- pistons ---------------------------------------------------------------------------------

    /**
     * No piston moves or destroys a recorded position, pushes something into one, or extends its head into one: a boss
     * block pushed out of its position would leave the record (a copy to farm, a block never restored). Slime and honey
     * chains count with everything they would carry. A plain piston's retraction moves nothing and is never stopped;
     * only a sticky piston's pull is checked ({@link #pulled}).
     */
    @SubscribeEvent
    public static void onPiston(PistonEvent.Pre e) {
        if (!(e.getLevel() instanceof ServerLevel level)) return;
        ArenaEditData data = get(level);
        if (data.owners.isEmpty()) return;
        List<BlockPos> touched = new ArrayList<>();
        if (e.getPistonMoveType().isExtend) {
            touched.add(e.getFaceOffsetPos());
            PistonStructureResolver moved = e.getStructureHelper();
            if (moved != null && moved.resolve()) {
                for (BlockPos p : moved.getToPush()) {
                    touched.add(p);
                    touched.add(p.relative(e.getDirection()));
                }
                touched.addAll(moved.getToDestroy());
            }
        } else if (e.getState().is(Blocks.STICKY_PISTON)) {
            for (BlockPos p : pulled(level, e.getPos(), e.getDirection())) {
                touched.add(p);
                touched.add(p.relative(e.getDirection().getOpposite()));
            }
        }
        for (BlockPos p : touched) {
            if (data.owners.containsKey(p.asLong())) {
                e.setCanceled(true);
                return;
            }
        }
    }

    /**
     * What a sticky piston's retraction would move, worked out here because the piston's own resolver fails while its head
     * is still in place, and the event comes before the head goes. Like the resolver ({@link PistonStructureResolver}):
     * <ul>
     * <li>the block two in front, if a piston can pull it ({@link PistonBaseBlock#isPushable});</li>
     * <li>through every slime or honey block that moves, each neighbour that really sticks to it (slime and honey do not
     *     stick to each other) and that a piston can pull;</li>
     * <li>ahead of every moving block, the line of blocks it pushes in the pull direction, up to the first air (a block
     *     that breaks when pushed ends the line).</li>
     * </ul>
     * At most {@link PistonStructureResolver#MAX_PUSH_DEPTH} blocks, as vanilla moves, and one more to be sure. Generous:
     * it may count a block a real pull would leave behind (a contraption too big to move), which only matters next to a
     * recorded position. The caller checks each block and the place it moves to.
     */
    static List<BlockPos> pulled(ServerLevel level, BlockPos piston, Direction facing) {
        Direction pull = facing.getOpposite();
        BlockPos head = piston.relative(facing), start = piston.relative(facing, 2);
        List<BlockPos> out = new ArrayList<>();
        if (!level.isLoaded(start)) return out;
        BlockState first = level.getBlockState(start);
        if (first.isAir() || !PistonBaseBlock.isPushable(first, level, start, pull, false, facing)) return out;
        java.util.ArrayDeque<BlockPos> queue = new java.util.ArrayDeque<>(List.of(start));
        java.util.Set<BlockPos> seen = new java.util.HashSet<>(List.of(start, piston, head));
        while (!queue.isEmpty() && out.size() <= PistonStructureResolver.MAX_PUSH_DEPTH) {
            BlockPos p = queue.poll();
            BlockState s = level.getBlockState(p);
            out.add(p);
            if (s.getPistonPushReaction() == PushReaction.DESTROY) continue; // broken on the way: it pushes and carries nothing
            // The blocks it pushes ahead of it.
            BlockPos.MutableBlockPos ahead = p.mutable();
            for (int i = 0; i < PistonStructureResolver.MAX_PUSH_DEPTH; i++) {
                ahead.move(pull);
                if (ahead.equals(head) || ahead.equals(piston) || !level.isLoaded(ahead)) break;
                BlockState a = level.getBlockState(ahead);
                if (a.isAir() || !PistonBaseBlock.isPushable(a, level, ahead, pull, true, facing)) break;
                BlockPos at = ahead.immutable();
                if (seen.add(at)) queue.add(at);
                if (a.getPistonPushReaction() == PushReaction.DESTROY) break;
            }
            if (!s.isStickyBlock()) continue;
            // The blocks stuck to it.
            for (Direction d : Direction.values()) {
                BlockPos n = p.relative(d);
                if (seen.contains(n) || !level.isLoaded(n)) continue;
                BlockState ns = level.getBlockState(n);
                if (ns.isAir() || !s.canStickTo(ns) || !ns.canStickTo(s) || !PistonBaseBlock.isPushable(ns, level, n, pull, false, facing)) continue;
                seen.add(n);
                queue.add(n);
            }
        }
        return out;
    }

    // ---- safety sweep ----------------------------------------------------------------------------

    /** Bosses with edits in that chunk that were last seen more than {@link #SWEEP_AFTER} ago and are not loaded here. */
    private List<UUID> goneWithEditsIn(ServerLevel level, long chunk) {
        long now = level.getGameTime();
        List<UUID> out = new ArrayList<>();
        entries.forEach((boss, e) -> {
            if (now - e.lastSeen > SWEEP_AFTER && e.chunks.containsKey(chunk) && level.getEntity(boss) == null) out.add(boss);
        });
        return out;
    }

    /**
     * The safety sweep for one loaded chunk: restores the edits in it of every boss gone for {@link #SWEEP_AFTER} game
     * ticks (or released) that is not loaded in this level, and forgets them; a boss with no edits left is forgotten.
     * (A boss coming back after more than 30 minutes may not be loaded yet when its chunks are: see the class notes.)
     *
     * @return the number of records that went
     */
    public int sweep(ServerLevel level, ChunkPos chunk) {
        long c = chunk.toLong();
        int restored = 0;
        for (UUID boss : goneWithEditsIn(level, c)) restored += restore(level, boss, p -> chunkOf(p) == c);
        return restored;
    }

    /**
     * A chunk loads: if a gone boss has edits in it, they are swept on the next tick. Not right away: the event comes
     * while the chunk is still being promoted to a full chunk, and changing its blocks then can deadlock chunk loading.
     */
    @SubscribeEvent
    public static void onChunkLoad(ChunkEvent.Load e) {
        if (!(e.getLevel() instanceof ServerLevel level) || !(e.getChunk() instanceof LevelChunk chunk)) return;
        ArenaEditData data = get(level);
        if (data.entries.isEmpty()) return;
        ChunkPos pos = chunk.getPos();
        boolean sweep = !data.goneWithEditsIn(level, pos.toLong()).isEmpty();
        boolean due = data.dueIn(pos.toLong(), level.getGameTime());
        if (!sweep && !due) return;
        Scheduler.later(level, 1, () -> {
            if (!level.hasChunk(pos.x, pos.z)) return;
            ArenaEditData d = get(level);
            if (sweep) d.sweep(level, pos);
            if (due) d.expireDue(level);
        });
    }

    // ---- saving ----------------------------------------------------------------------------------

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider lookup) {
        ListTag bosses = new ListTag();
        entries.forEach((boss, e) -> {
            Map<BlockState, Integer> index = new HashMap<>();
            ListTag palette = new ListTag();
            long[] pos = new long[e.edits.size()];
            int[] original = new int[pos.length], placed = new int[pos.length], layerCount = new int[pos.length];
            List<Integer> layerState = new ArrayList<>(), layerTag = new ArrayList<>();
            List<Long> layerExpires = new ArrayList<>();
            Map<String, Integer> tagIndex = new HashMap<>();
            ListTag tags = new ListTag();
            int i = 0;
            for (Long2ObjectMap.Entry<Edit> en : e.edits.long2ObjectEntrySet()) {
                Edit edit = en.getValue();
                pos[i] = en.getLongKey();
                original[i] = paletteIndex(index, palette, edit.original());
                placed[i] = paletteIndex(index, palette, edit.placed());
                layerCount[i] = edit.layers.size();
                for (Layer l : edit.layers) {
                    layerState.add(paletteIndex(index, palette, l.placed()));
                    layerTag.add(l.tag() == null ? -1 : tagIndex.computeIfAbsent(l.tag(), k -> {
                        tags.add(net.minecraft.nbt.StringTag.valueOf(k));
                        return tags.size() - 1;
                    }));
                    layerExpires.add(l.expiresAt());
                }
                i++;
            }
            CompoundTag t = new CompoundTag();
            t.putUUID("Boss", boss);
            t.putLong("LastSeen", e.lastSeen);
            t.put("Palette", palette);
            t.putLongArray("Pos", pos);
            t.putIntArray("Original", original);
            t.putIntArray("Placed", placed);
            t.putIntArray("LayerCount", layerCount);
            t.putIntArray("LayerState", layerState.stream().mapToInt(Integer::intValue).toArray());
            t.putIntArray("LayerTag", layerTag.stream().mapToInt(Integer::intValue).toArray());
            t.putLongArray("LayerExpires", layerExpires.stream().mapToLong(Long::longValue).toArray());
            t.put("Tags", tags);
            bosses.add(t);
        });
        tag.put("Bosses", bosses);
        return tag;
    }

    private static int paletteIndex(Map<BlockState, Integer> index, ListTag palette, BlockState state) {
        return index.computeIfAbsent(state, s -> {
            palette.add(NbtUtils.writeBlockState(s));
            return palette.size() - 1;
        });
    }

    /** Reads the data back (public for the reload test). Broken entries are skipped; a position keeps its first boss. */
    public static ArenaEditData load(CompoundTag tag, HolderLookup.Provider lookup) {
        ArenaEditData d = new ArenaEditData();
        HolderGetter<Block> blocks = lookup.lookupOrThrow(Registries.BLOCK);
        for (Tag raw : tag.getList("Bosses", Tag.TAG_COMPOUND)) {
            CompoundTag t = (CompoundTag) raw;
            if (!t.hasUUID("Boss")) continue;
            UUID boss = t.getUUID("Boss");
            long lastSeen = t.getLong("LastSeen");
            ListTag pal = t.getList("Palette", Tag.TAG_COMPOUND);
            BlockState[] palette = new BlockState[pal.size()];
            for (int i = 0; i < palette.length; i++) palette[i] = NbtUtils.readBlockState(blocks, pal.getCompound(i));
            long[] pos = t.getLongArray("Pos");
            int[] original = t.getIntArray("Original"), placed = t.getIntArray("Placed");
            int n = Math.min(pos.length, Math.min(original.length, placed.length));
            // Layers (since timed edits): per edit a count, then each layer's state, tag and expiry. Without them (older
            // saves, or arrays that do not add up) each edit is one plain layer of its top state.
            int[] count = t.getIntArray("LayerCount"), lState = t.getIntArray("LayerState"), lTag = t.getIntArray("LayerTag");
            long[] lExpires = t.getLongArray("LayerExpires");
            ListTag tagList = t.getList("Tags", Tag.TAG_STRING);
            boolean layered = count.length == pos.length && lState.length == lTag.length && lState.length == lExpires.length
                    && java.util.Arrays.stream(count).sum() == lState.length;
            int next = 0;
            for (int i = 0; i < n; i++) {
                int o = original[i], p = placed[i];
                List<Layer> layers = new ArrayList<>();
                if (layered) {
                    for (int k = 0; k < count[i]; k++, next++) {
                        int s = lState[next], g = lTag[next];
                        if (s < 0 || s >= palette.length) continue;
                        String tagName = g >= 0 && g < tagList.size() ? tagList.getString(g) : null;
                        layers.add(new Layer(palette[s], tagName, lExpires[next]));
                    }
                } else if (p >= 0 && p < palette.length) {
                    layers.add(new Layer(palette[p], null, FOREVER));
                }
                if (o < 0 || o >= palette.length || layers.isEmpty() || d.owners.containsKey(pos[i])) continue;
                d.put(boss, pos[i], new Edit(palette[o], layers), lastSeen);
            }
        }
        d.setDirty(false);
        return d;
    }
}

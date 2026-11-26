package com.celestialascent.boss;

import com.celestialascent.CelestialAscent;
import com.celestialascent.core.Scheduler;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongArrays;
import it.unimi.dsi.fastutil.longs.LongIterator;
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
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.ChunkEvent;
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
 * its edits left in unloaded chunks go as soon as those load.
 *
 * <p>Save size: a palette of block states per boss, then three arrays (position, original, placed): 16 bytes per edit
 * before compression, about 50 KB for 3000 edits.
 */
@EventBusSubscriber(modid = CelestialAscent.MODID)
public final class ArenaEditData extends SavedData {
    public static final String NAME = "celestialascent_arena_edits";
    /** Game ticks (30 minutes) after which a boss that is not loaded counts as gone: its edits go as their chunks load. */
    public static final long SWEEP_AFTER = 36_000;
    /** lastSeen of a boss removed for good: what is left of its edits (in unloaded chunks) goes when those chunks load. */
    static final long RELEASED = Long.MIN_VALUE / 2;
    /**
     * Block flags of every edit and every restore: send to clients (2) and skip the neighbours' shape updates (16).
     * Without neighbour updates (1) and shape updates nothing attached pops off and drops, and redstone is not woken.
     */
    static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    /** One position a boss changed: the state before its first change there, and the state it put there last. */
    public record Edit(BlockState original, BlockState placed) {}

    private static final class Entry {
        long lastSeen;
        final Long2ObjectOpenHashMap<Edit> edits = new Long2ObjectOpenHashMap<>();
        /** Number of edits per chunk ({@link ChunkPos#toLong}), so a chunk load finds its edits without a scan. */
        final Long2IntOpenHashMap chunks = new Long2IntOpenHashMap();
    }

    private final Map<UUID, Entry> entries = new HashMap<>();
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

    /** Records (or updates) the boss's edit at a position; the boss is seen now. */
    void put(UUID boss, long pos, Edit edit, long now) {
        Entry e = entries.computeIfAbsent(boss, k -> new Entry());
        if (e.edits.put(pos, edit) == null) {
            e.chunks.addTo(chunkOf(pos), 1);
            owners.put(pos, boss);
        }
        e.lastSeen = now;
        setDirty();
    }

    /** Forgets the boss's edit at a position, and the boss once it has none left. */
    void forget(UUID boss, long pos) {
        Entry e = entries.get(boss);
        if (e == null || e.edits.remove(pos) == null) return;
        owners.remove(pos);
        long chunk = chunkOf(pos);
        if (e.chunks.addTo(chunk, -1) <= 1) e.chunks.remove(chunk);
        if (e.edits.isEmpty()) entries.remove(boss);
        setDirty();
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

    /** The boss is removed for good: its edits still recorded (in unloaded chunks) go as soon as their chunks load. */
    void release(UUID boss) {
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
     * may have changed, e.g. a powered lightning rod), or a free place (a replaceable state: air, a fluid, fire, grass,
     * a snow layer), where a player broke the boss's block, its ice melted or broke into water, or snow fell. Anything
     * else is a block a player put there.
     */
    static boolean stillTheBoss(BlockState now, Edit edit) {
        return now.is(edit.placed().getBlock()) || now.canBeReplaced();
    }

    /**
     * Restores the edits of {@code boss} that {@code which} selects and lie in loaded chunks, from the top down so a
     * gravity block never lands on a place still to be restored. Where the boss's block still stands or the place is
     * free ({@link #stillTheBoss}), the original comes back with {@link #FLAGS} (no drops, no neighbour updates); where
     * a player built something else, the player's block stays. Either way the record goes. Fluids next to a restored
     * position are woken, so flow the boss's fluid spread dries up and water beside a removed wall flows back. Edits in
     * unloaded chunks stay recorded: a chunk is never loaded for them.
     *
     * @return the number of records that went
     */
    int restore(ServerLevel level, UUID boss, LongPredicate which) {
        Entry e = entries.get(boss);
        if (e == null) return 0;
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        LongArrayList todo = new LongArrayList();
        for (LongIterator it = e.edits.keySet().iterator(); it.hasNext(); ) {
            long p = it.nextLong();
            if (which.test(p) && level.isLoaded(at.set(p))) todo.add(p);
        }
        long[] order = todo.toLongArray();
        LongArrays.quickSort(order, (a, b) -> Integer.compare(BlockPos.getY(b), BlockPos.getY(a)));
        for (long p : order) {
            Edit edit = e.edits.get(p);
            at.set(p);
            if (stillTheBoss(level.getBlockState(at), edit)) {
                level.setBlock(at, edit.original(), FLAGS);
                wakeFluids(level, at);
            }
            forget(boss, p);
        }
        return order.length;
    }

    /** Schedules a fluid tick for every fluid beside {@code at} (in loaded chunks): it then flows or dries up. */
    private static void wakeFluids(ServerLevel level, BlockPos at) {
        BlockPos.MutableBlockPos n = new BlockPos.MutableBlockPos();
        for (Direction d : Direction.values()) {
            n.setWithOffset(at, d);
            if (!level.isLoaded(n)) continue;
            FluidState f = level.getFluidState(n);
            if (!f.isEmpty()) level.scheduleTick(n.immutable(), f.getType(), f.getType().getTickDelay(level));
        }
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
        if (data.goneWithEditsIn(level, pos.toLong()).isEmpty()) return;
        Scheduler.later(level, 1, () -> {
            if (level.hasChunk(pos.x, pos.z)) get(level).sweep(level, pos);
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
            int[] original = new int[pos.length], placed = new int[pos.length];
            int i = 0;
            for (Long2ObjectMap.Entry<Edit> en : e.edits.long2ObjectEntrySet()) {
                pos[i] = en.getLongKey();
                original[i] = paletteIndex(index, palette, en.getValue().original());
                placed[i] = paletteIndex(index, palette, en.getValue().placed());
                i++;
            }
            CompoundTag t = new CompoundTag();
            t.putUUID("Boss", boss);
            t.putLong("LastSeen", e.lastSeen);
            t.put("Palette", palette);
            t.putLongArray("Pos", pos);
            t.putIntArray("Original", original);
            t.putIntArray("Placed", placed);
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
            for (int i = 0; i < n; i++) {
                int o = original[i], p = placed[i];
                if (o < 0 || o >= palette.length || p < 0 || p >= palette.length || d.owners.containsKey(pos[i])) continue;
                d.put(boss, pos[i], new Edit(palette[o], palette[p]), lastSeen);
            }
        }
        d.setDirty(false);
        return d;
    }
}

package com.celestialascent.retrogen;

import com.celestialascent.CelestialAscent;
import com.celestialascent.ruins.RuinStructure;
import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureCheckResult;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * Finds the nearest structure of a tag without stalling the server, for shrine maps and the star compass. It walks the
 * structure grid in rings around the origin like vanilla's map search ({@code ChunkGenerator.findNearestMapStructure}),
 * but a cell at a time within a time budget, and a ruin's costly site search ({@link RuinStructure#prefetch}) runs on
 * the background executor before the walk reaches its cell; the walk itself only asks the structure check, which then
 * finds the site in the ruin's cache. Each ring is walked to its end and the nearest structure in it wins (with "skip
 * known", only that one is referenced). Retrogen's moved structures count too ({@link Retrogen#nearestWithMoved}).
 *
 * <p>The budget is shared: the running surveys take a cell each in turn, from where the last tick stopped, while the
 * budget lasts, and over budget the whole set gets one cell a tick (a cell can generate a start chunk on the spot).
 *
 * <p>One survey per dimension, tag, origin chunk and "skip known" flag. A finished survey drops its walk at once and is
 * forgotten {@link #EVICT_TICKS} later (at most {@link #MAX_DONE} are kept); what a "skip known" survey found is saved
 * with the world ({@link Results}), so every map of a villager points at the same place, also after a restart, when the
 * structure it found is already referenced and a new walk would skip it.
 */
@EventBusSubscriber(modid = CelestialAscent.MODID)
public final class StructureSurvey {
    private StructureSurvey() {}

    private static final Logger LOG = LogUtils.getLogger();

    /**
     * How many grid rings a survey walks before it gives up (vanilla maps: 100). A frost shrine's grid is 24 chunks, so
     * 32 rings reach about 12000 blocks.
     */
    public static final int MAX_RINGS = 32;
    /** Server thread time all surveys together may take per tick. */
    static final long BUDGET_NANOS = 2_000_000L;
    /** How many cells ahead of the walk the site searches run. */
    static final int PREFETCH_AHEAD = 24;
    /** A finished survey is forgotten this long after it finished (five minutes), and at most this many are kept. */
    public static final int EVICT_TICKS = 6000, MAX_DONE = 256;

    public record Key(ResourceKey<Level> dimension, TagKey<Structure> tag, long origin, boolean skipKnown, int rings) {
        String id() {
            return dimension.location() + "|" + tag.location() + "|" + origin + "|" + skipKnown + "|" + rings;
        }
    }

    private record Placement(RandomSpreadStructurePlacement placement, List<Holder<Structure>> structures) {}

    /** One cell of the walk: a placement's potential chunk, or (tests) a made-up target found there at once. */
    record Cell(Placement placement, ChunkPos chunk, BlockPos fake) {}

    /** A made-up cell that holds nothing (tests). */
    private static final BlockPos NOTHING = new BlockPos(Integer.MIN_VALUE, 0, 0);

    /** What a cell holds: the structure's target and its start (referenced only if it is the one chosen), or none. */
    record Found(BlockPos target, StructureStart start) {}

    /** A running or finished search. */
    public static final class Survey {
        final Key key;
        final ServerLevel level;
        final BlockPos from;
        final List<Placement> placements = new ArrayList<>();
        final List<Consumer<Optional<BlockPos>>> waiting = new ArrayList<>();
        List<Cell> cells = List.of();
        int ring = -1, next;
        boolean done;
        BlockPos result;
        /** The nearest structure found in the current ring so far, and its start. */
        Found best;
        final long started = System.nanoTime();
        long serverNanos;
        int ticks, cellsChecked, lastTick = -1;
        long finishedAt = -1;
        /** Tests: made-up rings (the targets of ring k), each cell moving the fake clock on by this much. */
        java.util.function.IntFunction<List<BlockPos>> fakeRings;
        long fakeNanos;
        FakeClock fakeClock;
        final List<BlockPos> chosen = new ArrayList<>();

        Survey(Key key, ServerLevel level, BlockPos from) {
            this.key = key;
            this.level = level;
            this.from = from;
        }

        public boolean done() {
            return done;
        }

        /** Server thread time spent so far (nanoseconds) and the ticks it was spread over. */
        public long serverNanos() {
            return serverNanos;
        }

        public int ticks() {
            return ticks;
        }

        /** Cells checked so far (tests: fairness). */
        public int cellsChecked() {
            return cellsChecked;
        }

        /** How many cells of its walk it still holds (tests: none once done). */
        public int cellsHeld() {
            return cells.size();
        }

        /** The targets it referenced as found ("skip known"; tests: only the chosen one). */
        public List<BlockPos> chosen() {
            return chosen;
        }

        /** The structure found (a ruin's core middle), or empty: none within reach, or not done yet. */
        public Optional<BlockPos> result() {
            return Optional.ofNullable(result);
        }

        /** Runs {@code then} with the result once done (right away if it is), on the server thread. */
        public void whenDone(Consumer<Optional<BlockPos>> then) {
            if (done) then.accept(result());
            else waiting.add(then);
        }
    }

    private static final Map<Key, Survey> SURVEYS = new LinkedHashMap<>();

    /** The survey for these arguments: the finished one, the running one, or a new one (server thread). */
    public static Survey request(ServerLevel level, TagKey<Structure> tag, BlockPos from, boolean skipKnown) {
        return request(level, tag, from, skipKnown, MAX_RINGS);
    }

    /** As {@link #request(ServerLevel, TagKey, BlockPos, boolean)}, walking at most {@code rings} rings. */
    public static Survey request(ServerLevel level, TagKey<Structure> tag, BlockPos from, boolean skipKnown, int rings) {
        Key key = new Key(level.dimension(), tag, ChunkPos.asLong(from.getX() >> 4, from.getZ() >> 4), skipKnown, rings);
        return SURVEYS.computeIfAbsent(key, k -> start(k, level, from));
    }

    private static Survey start(Key key, ServerLevel level, BlockPos from) {
        Survey s = new Survey(key, level, from);
        // Found before (this session or another): the same target again, never the next one (its start is referenced). Read
        // means used: it moves to the newest end of the eviction order, so the targets maps still ask for are kept longest.
        Long saved = key.skipKnown() ? Results.get(level.getServer()).touch(key.id()) : null;
        if (saved != null) {
            s.result = BlockPos.of(saved);
            s.done = true;
            s.finishedAt = level.getServer().getTickCount();
            return s;
        }
        var state = level.getChunkSource().getGeneratorState();
        Map<RandomSpreadStructurePlacement, List<Holder<Structure>>> by = new LinkedHashMap<>();
        for (Holder<Structure> h : level.registryAccess().registryOrThrow(Registries.STRUCTURE).getTagOrEmpty(key.tag())) {
            for (var placement : state.getPlacementsForStructure(h)) {
                if (placement instanceof RandomSpreadStructurePlacement rs) by.computeIfAbsent(rs, p -> new ArrayList<>()).add(h);
            }
        }
        by.forEach((p, hs) -> s.placements.add(new Placement(p, hs)));
        if (s.placements.isEmpty()) finish(s, null);
        return s;
    }

    /** The cells of ring {@code k} for every placement, in vanilla's order. */
    private static List<Cell> ring(Survey s, int k) {
        List<Cell> out = new ArrayList<>();
        if (s.fakeRings != null) {
            for (BlockPos p : s.fakeRings.apply(k)) out.add(new Cell(null, ChunkPos.ZERO, p == null ? NOTHING : p));
            return out;
        }
        long seed = s.level.getChunkSource().getGeneratorState().getLevelSeed();
        int cx = SectionPos.blockToSectionCoord(s.from.getX()), cz = SectionPos.blockToSectionCoord(s.from.getZ());
        for (Placement p : s.placements) {
            int spacing = p.placement().spacing();
            for (int j = -k; j <= k; j++) {
                boolean edgeJ = j == -k || j == k;
                for (int l = -k; l <= k; l++) {
                    if (!edgeJ && l != -k && l != k) continue;
                    out.add(new Cell(p, p.placement().getPotentialStructureChunk(seed, cx + spacing * j, cz + spacing * l), null));
                }
            }
        }
        return out;
    }

    /** Whether the cell's ruins know their sites (each unknown search starts off the server thread now). */
    private static boolean known(Survey s, Cell c) {
        if (c.fake() != null) return true;
        boolean known = true;
        for (Holder<Structure> h : c.placement().structures()) {
            if (h.value() instanceof RuinStructure ruin) known &= ruin.prefetch(s.level, c.chunk());
        }
        return known;
    }

    /** Starts the site searches of the next {@link #PREFETCH_AHEAD} cells (on into the next ring) off the server thread. */
    private static void prefetchAhead(Survey s) {
        List<Cell> ahead = new ArrayList<>(s.cells.subList(Math.min(s.next, s.cells.size()), Math.min(s.next + PREFETCH_AHEAD, s.cells.size())));
        if (ahead.size() < PREFETCH_AHEAD && s.ring + 1 <= s.key.rings()) {
            List<Cell> more = ring(s, s.ring + 1);
            ahead.addAll(more.subList(0, Math.min(more.size(), PREFETCH_AHEAD - ahead.size())));
        }
        for (Cell c : ahead) known(s, c);
    }

    /** Checks one cell like vanilla's {@code getStructureGeneratingAt} (without referencing what it finds), or null. */
    private static Found check(Survey s, Cell c) {
        if (c.fake() != null) {
            if (s.fakeClock != null) s.fakeClock.advance(s.fakeNanos); // its cost, on the test's clock (no busy wait)
            return c.fake() == NOTHING ? null : new Found(c.fake(), null);
        }
        StructureManager sm = s.level.structureManager();
        for (Holder<Structure> h : c.placement().structures()) {
            StructureCheckResult r = sm.checkStructurePresence(c.chunk(), h.value(), c.placement().placement(), s.key.skipKnown());
            if (r == StructureCheckResult.START_NOT_PRESENT) continue;
            ChunkAccess chunk = s.level.getChunk(c.chunk().x, c.chunk().z, ChunkStatus.STRUCTURE_STARTS);
            StructureStart start = sm.getStartForStructure(SectionPos.bottomOf(chunk), h.value(), chunk);
            if (start == null || !start.isValid()) continue;
            if (s.key.skipKnown() && !start.canBeReferenced()) continue;
            return new Found(Retrogen.targetOf(start), start);
        }
        return null;
    }

    /**
     * Walks a survey on by one cell (through ring ends): true if it checked one, false if it is done or a ruin's site is
     * not known yet (it waits for the next tick).
     */
    static boolean advance(Survey s) {
        try {
            while (!s.done) {
                if (s.next >= s.cells.size()) {
                    if (s.ring >= 0 && s.best != null) { // the ring is walked: its nearest wins
                        finish(s, s.best.target());
                        return false;
                    }
                    if (++s.ring > s.key.rings()) {
                        finish(s, null);
                        return false;
                    }
                    s.cells = ring(s, s.ring);
                    s.next = 0;
                    continue;
                }
                if (s.next % 8 == 0) prefetchAhead(s);
                if (!known(s, s.cells.get(s.next))) { // its site is being searched off the thread: go on next tick
                    prefetchAhead(s);
                    return false;
                }
                Found found = check(s, s.cells.get(s.next++));
                s.cellsChecked++;
                if (found != null && (s.best == null || found.target().distSqr(s.from) < s.best.target().distSqr(s.from))) s.best = found;
                return true;
            }
        } catch (RuntimeException e) {
            LOG.error("Structure survey for {} failed", s.key.tag().location(), e);
            finish(s, null);
        }
        return false;
    }

    /** Where the next tick's round starts (round-robin over the running surveys). */
    private static int roundStart;

    /**
     * One tick's work for these surveys: a cell each in turn, starting one further than last tick, while the budget
     * lasts ({@code deadline} on {@code clock}: the server's {@code System::nanoTime}, a fake one in tests); at least one
     * cell for the whole set (not one per survey), so over budget they take turns tick by tick.
     */
    static void round(List<Survey> surveys, long deadline, int tick, java.util.function.LongSupplier clock) {
        int n = surveys.size();
        if (n == 0) return;
        int first = Math.floorMod(roundStart++, n);
        boolean any = false, progress = true;
        while (progress) {
            progress = false;
            for (int i = 0; i < n; i++) {
                if (any && clock.getAsLong() >= deadline) return;
                Survey s = surveys.get((first + i) % n);
                if (s.done) continue;
                long t0 = clock.getAsLong();
                if (s.lastTick != tick) {
                    s.lastTick = tick;
                    s.ticks++;
                }
                boolean worked = advance(s);
                s.serverNanos += clock.getAsLong() - t0;
                if (worked) {
                    any = true;
                    progress = true;
                }
            }
        }
    }

    private static void finish(Survey s, BlockPos found) {
        s.result = Retrogen.nearestWithMoved(s.level, s.key.tag(), s.from, found);
        s.done = true;
        s.finishedAt = s.level.getServer().getTickCount();
        if (s.best != null && s.result != null && s.result.equals(s.best.target())) {
            // "skip known": only the structure chosen is referenced, not every one the ring held.
            if (s.key.skipKnown() && s.best.start() != null) s.level.structureManager().addReference(s.best.start());
            s.chosen.add(s.result);
        }
        if (s.key.skipKnown() && s.result != null) Results.get(s.level.getServer()).put(s.key.id(), s.result);
        s.cells = List.of();
        s.best = null;
        s.placements.clear();
        LOG.info("[ruins] survey {} from {}: {} after {} ms ({} ms on the server thread over {} ticks, {} cells)", s.key.tag().location(),
                s.from.toShortString(), s.result == null ? "none" : s.result.toShortString(), (System.nanoTime() - s.started) / 1_000_000,
                s.serverNanos / 1_000_000, s.ticks, s.cellsChecked);
        List<Consumer<Optional<BlockPos>>> then = new ArrayList<>(s.waiting);
        s.waiting.clear();
        for (var c : then) c.accept(s.result());
    }

    /** Forgets finished surveys {@link #EVICT_TICKS} after they finished, and the oldest beyond {@link #MAX_DONE}. */
    static void evict(int now) {
        int finished = 0;
        for (Survey s : SURVEYS.values()) if (s.done) finished++;
        Iterator<Survey> it = SURVEYS.values().iterator();
        while (it.hasNext()) {
            Survey s = it.next();
            if (!s.done) continue;
            if (now - s.finishedAt >= EVICT_TICKS || finished > MAX_DONE) {
                it.remove();
                finished--;
            }
        }
    }

    @SubscribeEvent
    public static void tick(ServerTickEvent.Post e) {
        if (SURVEYS.isEmpty()) return;
        int now = e.getServer().getTickCount();
        evict(now);
        List<Survey> running = new ArrayList<>();
        for (Survey s : SURVEYS.values()) if (!s.done) running.add(s);
        round(running, System.nanoTime() + BUDGET_NANOS, now, System::nanoTime);
    }

    @SubscribeEvent
    public static void stopping(ServerStoppingEvent e) {
        SURVEYS.clear();
    }

    /** The survey for a key, if one was requested (tests). */
    public static Survey get(Key key) {
        return SURVEYS.get(key);
    }

    /** Finishes a running survey with this result as if the walk had found it (tests: the test world has no structures). */
    public static void finishNow(Survey s, BlockPos found) {
        if (!s.done) finish(s, found);
    }

    /** Forgets every survey in memory (tests; what the world saved stays, as after a restart). */
    public static void clear() {
        SURVEYS.clear();
    }

    /** Forgets what the world saved too (tests). */
    public static void clearSaved(MinecraftServer server) {
        Results r = Results.get(server);
        r.found.clear();
        r.setDirty();
    }

    /** The saved targets' keys, oldest first (tests: the eviction order). */
    public static List<String> savedKeysForTest(MinecraftServer server) {
        return new ArrayList<>(Results.get(server).found.keySet());
    }

    /** The targets that saved data like {@code tag} loads to (tests: broken entries are skipped). */
    public static Map<String, Long> loadSavedForTest(CompoundTag tag, HolderLookup.Provider lookup) {
        return Results.load(tag, lookup).found;
    }

    /** A survey key's id, as the saved targets are keyed (tests). */
    public static String idForTest(Key key) {
        return key.id();
    }

    /** Whether the survey for these arguments is in memory (tests: eviction). */
    public static boolean held(Survey s) {
        return SURVEYS.get(s.key) == s;
    }

    /** A clock for tests: its time moves only when a made-up cell is checked ({@link #fake}). */
    public static final class FakeClock implements java.util.function.LongSupplier {
        private long now;

        public void advance(long nanos) {
            now += nanos;
        }

        @Override
        public long getAsLong() {
            return now;
        }
    }

    /** A made-up survey whose cells cost nothing (tests). */
    public static Survey fake(ServerLevel level, BlockPos from, int maxRings, java.util.function.IntFunction<List<BlockPos>> rings) {
        return fake(level, from, maxRings, rings, 0, new FakeClock());
    }

    /**
     * A survey over made-up rings (tests, not registered: {@link #round} and {@link #advance} drive it): ring k holds the
     * targets {@code rings.apply(k)} (null: a cell with nothing), each cell moving {@code clock} on by {@code nanosPerCell}.
     */
    public static Survey fake(ServerLevel level, BlockPos from, int maxRings, java.util.function.IntFunction<List<BlockPos>> rings, long nanosPerCell,
                              FakeClock clock) {
        Key key = new Key(level.dimension(), TagKey.create(Registries.STRUCTURE, net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "test_survey")),
                ChunkPos.asLong(from.getX() >> 4, from.getZ() >> 4), false, maxRings);
        Survey s = new Survey(key, level, from);
        s.fakeRings = rings;
        s.fakeNanos = nanosPerCell;
        s.fakeClock = clock;
        return s;
    }

    /** Puts a made-up survey into the registry (tests: eviction). */
    public static void hold(Survey s) {
        SURVEYS.put(s.key, s);
    }

    /** {@link #round} for tests: these surveys, a budget of {@code budgetNanos} on {@code clock}. */
    public static void roundForTest(List<Survey> surveys, long budgetNanos, int tick, java.util.function.LongSupplier clock) {
        round(surveys, clock.getAsLong() + budgetNanos, tick, clock);
    }

    /** {@link #advance} for tests: one cell of a survey's walk. */
    public static boolean advanceForTest(Survey s) {
        return advance(s);
    }

    /** {@link #evict} for tests. */
    public static void evictForTest(int now) {
        evict(now);
    }

    /**
     * What the "skip known" surveys found, saved with the world (on the overworld): survey key to target. At most
     * {@link #MAX_SAVED} are kept (the oldest go first); a map whose survey was forgotten finds its target here.
     */
    static final class Results extends SavedData {
        static final int MAX_SAVED = 2048;
        final LinkedHashMap<String, Long> found = new LinkedHashMap<>();

        private static final Factory<Results> FACTORY = new Factory<>(Results::new, Results::load, null);

        static Results get(MinecraftServer server) {
            return server.overworld().getDataStorage().computeIfAbsent(FACTORY, "celestialascent_surveys");
        }

        /** The saved target for a key (or null), moved to the newest end of the eviction order when found. */
        Long touch(String key) {
            Long at = found.remove(key);
            if (at != null) {
                found.put(key, at);
                setDirty();
            }
            return at;
        }

        void put(String key, BlockPos target) {
            found.remove(key);
            found.put(key, target.asLong());
            while (found.size() > MAX_SAVED) found.remove(found.keySet().iterator().next());
            setDirty();
        }

        @Override
        public CompoundTag save(CompoundTag tag, HolderLookup.Provider lookup) {
            net.minecraft.nbt.ListTag list = new net.minecraft.nbt.ListTag();
            found.forEach((k, v) -> {
                CompoundTag t = new CompoundTag();
                t.putString("Key", k);
                t.putLong("At", v);
                list.add(t);
            });
            tag.put("Found", list);
            return tag;
        }

        private static Results load(CompoundTag tag, HolderLookup.Provider lookup) {
            Results r = new Results();
            for (net.minecraft.nbt.Tag t : tag.getList("Found", net.minecraft.nbt.Tag.TAG_COMPOUND)) {
                CompoundTag c = (CompoundTag) t;
                // An entry without its target (broken or hand-edited data) is skipped: read as 0 it would chart a map at 0 0.
                if (c.getString("Key").isEmpty() || !c.contains("At", net.minecraft.nbt.Tag.TAG_LONG)) continue;
                r.found.put(c.getString("Key"), c.getLong("At"));
            }
            return r;
        }
    }
}

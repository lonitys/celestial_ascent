package com.celestialascent.retrogen;

import com.celestialascent.CelestialAscent;
import com.celestialascent.ruins.RuinStructure;
import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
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
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * Finds the nearest structure of a tag without stalling the server, for shrine maps and the star compass. It walks the
 * structure grid in rings around the origin like vanilla's map search ({@code ChunkGenerator.findNearestMapStructure}),
 * but a few cells per tick within a time budget, and a ruin's costly site search ({@link RuinStructure#prefetch}) runs on
 * the background executor before the walk reaches its cell; the walk itself only asks the structure check, which then
 * finds the site in the ruin's cache. Retrogen's moved structures count too ({@link Retrogen#nearestWithMoved}).
 *
 * <p>One survey per dimension, tag, origin chunk and "skip known" flag; done surveys keep their result until the server
 * stops, so every map of a villager points at the same place.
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

    public record Key(ResourceKey<Level> dimension, TagKey<Structure> tag, long origin, boolean skipKnown, int rings) {}

    private record Placement(RandomSpreadStructurePlacement placement, List<Holder<Structure>> structures) {}

    private record Cell(Placement placement, ChunkPos chunk) {}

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
        final long started = System.nanoTime();
        long serverNanos;
        int ticks, cellsChecked;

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
        long seed = s.level.getChunkSource().getGeneratorState().getLevelSeed();
        int cx = SectionPos.blockToSectionCoord(s.from.getX()), cz = SectionPos.blockToSectionCoord(s.from.getZ());
        for (Placement p : s.placements) {
            int spacing = p.placement().spacing();
            for (int j = -k; j <= k; j++) {
                boolean edgeJ = j == -k || j == k;
                for (int l = -k; l <= k; l++) {
                    if (!edgeJ && l != -k && l != k) continue;
                    out.add(new Cell(p, p.placement().getPotentialStructureChunk(seed, cx + spacing * j, cz + spacing * l)));
                }
            }
        }
        return out;
    }

    /** Whether the cell's ruins know their sites (each unknown search starts off the server thread now). */
    private static boolean known(Survey s, Cell c) {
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

    /** Checks one cell like vanilla's {@code getStructureGeneratingAt}; the target, or null. */
    private static BlockPos check(Survey s, Cell c) {
        StructureManager sm = s.level.structureManager();
        for (Holder<Structure> h : c.placement().structures()) {
            StructureCheckResult r = sm.checkStructurePresence(c.chunk(), h.value(), c.placement().placement(), s.key.skipKnown());
            if (r == StructureCheckResult.START_NOT_PRESENT) continue;
            ChunkAccess chunk = s.level.getChunk(c.chunk().x, c.chunk().z, ChunkStatus.STRUCTURE_STARTS);
            StructureStart start = sm.getStartForStructure(SectionPos.bottomOf(chunk), h.value(), chunk);
            if (start == null || !start.isValid()) continue;
            if (s.key.skipKnown()) {
                if (!start.canBeReferenced()) continue;
                sm.addReference(start);
            }
            return Retrogen.targetOf(start);
        }
        return null;
    }

    /** Walks the survey on until its budget is spent, a ruin's site is not known yet, or it is done. */
    static void step(Survey s, long deadline) {
        long t0 = System.nanoTime();
        s.ticks++;
        try {
            boolean first = true; // every running survey gets at least one cell a tick
            while (!s.done && (first || System.nanoTime() < deadline)) {
                first = false;
                if (s.next >= s.cells.size()) {
                    if (s.ring >= 0 && s.result != null) {
                        finish(s, s.result);
                        break;
                    }
                    if (++s.ring > s.key.rings()) {
                        finish(s, null);
                        break;
                    }
                    s.cells = ring(s, s.ring);
                    s.next = 0;
                    continue;
                }
                if (s.next % 8 == 0) prefetchAhead(s);
                if (!known(s, s.cells.get(s.next))) { // its site is being searched off the thread: go on next tick
                    prefetchAhead(s);
                    break;
                }
                BlockPos found = check(s, s.cells.get(s.next++));
                s.cellsChecked++;
                if (found != null && (s.result == null || found.distSqr(s.from) < s.result.distSqr(s.from))) s.result = found;
                if (found != null) s.next = s.cells.size(); // like vanilla: the first one in the ring
            }
        } catch (RuntimeException e) {
            LOG.error("Structure survey for {} failed", s.key.tag().location(), e);
            finish(s, null);
        }
        s.serverNanos += System.nanoTime() - t0;
    }

    private static void finish(Survey s, BlockPos found) {
        s.result = Retrogen.nearestWithMoved(s.level, s.key.tag(), s.from, found);
        s.done = true;
        LOG.info("[ruins] survey {} from {}: {} after {} ms ({} ms on the server thread over {} ticks, {} cells)", s.key.tag().location(),
                s.from.toShortString(), s.result == null ? "none" : s.result.toShortString(), (System.nanoTime() - s.started) / 1_000_000,
                s.serverNanos / 1_000_000, s.ticks, s.cellsChecked);
        List<Consumer<Optional<BlockPos>>> then = new ArrayList<>(s.waiting);
        s.waiting.clear();
        for (var c : then) c.accept(s.result());
    }

    @SubscribeEvent
    public static void tick(ServerTickEvent.Post e) {
        if (SURVEYS.isEmpty()) return;
        long deadline = System.nanoTime() + BUDGET_NANOS;
        for (Survey s : List.copyOf(SURVEYS.values())) {
            if (s.done) continue;
            step(s, deadline);
        }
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

    /** Forgets every survey (tests). */
    public static void clear() {
        SURVEYS.clear();
    }
}

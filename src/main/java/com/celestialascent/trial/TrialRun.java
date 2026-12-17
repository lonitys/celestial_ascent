package com.celestialascent.trial;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.ascension.AscensionTier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * One run of the Trial (B2b spec §3, decisions D5 to D8, J): who went (the roster) and who is still in (the active set),
 * its kind (a rush, or B3a's ascent to the Zenith) and rush, tier and timings, where its arena is (one {@link RunArena}:
 * kind, level, slot, centre; the Great Rush also holds the Zenith arena of its last act, {@link #next}) and which altar it
 * came from (its key and where its players go back), what the starter paid (refunded if a stop aborts it), and where the
 * flow is: the boss index, the phase and its deadline, the first boss's spawn tick, the current boss and its death tick,
 * a win's time. Saved in {@link TrialRuns}; the boss bar, the beacon's first uses and the refusals of a boss's spawn are
 * not saved. Every change of a run marks its {@link TrialRuns} dirty by itself ({@link #onChange}), so a stop or a crash
 * never restores a stale phase, boss index or active set.
 */
public final class TrialRun {
    /** Decision D7: arriving, a boss fought (its death scene included), the pause before the next, returning after a win. */
    public enum Phase { ARRIVING, FIGHT, PAUSE, RETURNING }

    /**
     * What a run is (B3a decision D1): a rush of the Trial, or an ascent to the Zenith (one boss, the First Ascendant, at
     * the Ascension Altar). Saved; a save without it is a rush.
     */
    public enum Kind { RUSH, ZENITH }

    /** The Zenith's one boss. */
    public static final ResourceLocation ZENITH_BOSS = ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "first_ascendant");

    /** What a use of the Return Beacon means for its player (decision D14, {@link #confirmGiveUp}). */
    public enum GiveUp {
        /** A first use, or one after the window: the player is asked to use it again. */
        ASK,
        /** A use within {@link #MIN_GAP} of the use before (the use key held, or pressed twice at once): nothing, and no message. */
        REPEAT,
        /** A real second use within the window: the player gives up. */
        CONFIRM
    }

    /**
     * The fewest ticks between a use of the beacon and the use before it for that use to count as a second one (Task 17
     * fix): the client repeats a block's use every 4 ticks while the use key is held, so a press of a fifth of a second
     * would otherwise be both uses, and the player out before reading "use again".
     */
    public static final int MIN_GAP = 10;

    private static final Runnable NO_CHANGE_HOOK = () -> {};

    private final UUID id;
    private final GlobalPos altar;
    /** The arena the run fights in now (B3b: the Great Rush's last act moves it into the Zenith, {@link #nextArena}). */
    private RunArena arena;
    /** The arena of the run's last act, reserved and placed at the start (the Great Rush's Zenith), or null. */
    private @Nullable RunArena next;
    private final Kind kind;
    /** The rush of a RUSH run; null for a ZENITH run (every reader checks the kind first). */
    private final @Nullable Rush rush;
    private final AscensionTier tier;
    private final TrialTimings timings;
    private final UUID starter;
    private final List<ItemStack> paid;
    private final LinkedHashSet<UUID> roster;
    private final LinkedHashSet<UUID> active;
    private int bossIndex;
    private Phase phase = Phase.ARRIVING;
    private long deadline;
    private long startTick = -1;
    private long deathTick = -1;
    private long lastSeen;
    private long timeTicks = -1;
    @Nullable
    private UUID bossId;
    @Nullable
    private ServerBossEvent bar;
    /** A beacon's ask: the game time of its first use (the window's start) and of the latest use. */
    private record Ask(long first, long last) {}

    private final Map<UUID, Ask> giveUp = new HashMap<>();
    /** The players active as the last boss died (decision F: the winners), held for the payout at its removal; not saved. */
    @Nullable
    private Set<UUID> winners;
    /** Refusals in a row of the current boss's spawn (its join cancelled, TrialFlow.spawnBoss); not saved. */
    private int spawnRefusals;
    /** Called after every change of this run: TrialRuns marks itself dirty while it holds the run; nothing otherwise. */
    private Runnable onChange = NO_CHANGE_HOOK;

    /** A run of one arena (B3a's constructor). */
    public TrialRun(UUID id, GlobalPos altar, RunArena arena, Kind kind, @Nullable Rush rush, AscensionTier tier, TrialTimings timings,
                    UUID starter, List<ItemStack> paid, Collection<UUID> roster, long arrivalEnds) {
        this(id, altar, arena, kind, rush, tier, timings, starter, paid, roster, arrivalEnds, null);
    }

    public TrialRun(UUID id, GlobalPos altar, RunArena arena, Kind kind, @Nullable Rush rush, AscensionTier tier, TrialTimings timings,
                    UUID starter, List<ItemStack> paid, Collection<UUID> roster, long arrivalEnds, @Nullable RunArena next) {
        if ((kind == Kind.RUSH) != (rush != null)) throw new IllegalArgumentException("a " + kind + " run with rush " + rush);
        this.id = id;
        this.altar = altar;
        this.arena = arena;
        this.next = next;
        this.kind = kind;
        this.rush = rush;
        this.tier = tier;
        this.timings = timings;
        this.starter = starter;
        this.paid = paid.stream().map(ItemStack::copy).toList();
        this.roster = new LinkedHashSet<>(roster);
        this.active = new LinkedHashSet<>(roster);
        this.deadline = arrivalEnds;
    }

    /** A rush in a colosseum (B2b's constructor): its arena from the loose level, slot and centre. */
    public TrialRun(UUID id, GlobalPos altar, ResourceKey<Level> level, int slot, BlockPos centre, Rush rush, AscensionTier tier,
                    TrialTimings timings, UUID starter, List<ItemStack> paid, Collection<UUID> roster, long arrivalEnds) {
        this(id, altar, new RunArena(ArenaKind.COLOSSEUM, level, slot, centre), Kind.RUSH, rush, tier, timings, starter, paid, roster,
                arrivalEnds);
    }

    public UUID id() { return id; }
    public GlobalPos altar() { return altar; }
    public RunArena arena() { return arena; }

    /** The last act's arena while it waits (the Great Rush's Zenith before the move), or null. */
    public @Nullable RunArena next() { return next; }

    /** Every arena the run holds: the current, then the next (TrialRuns' slots and no-building rule, TrialFlow.end). */
    public List<RunArena> arenas() {
        return next == null ? List.of(arena) : List.of(arena, next);
    }
    public Kind kind() { return kind; }
    public ResourceKey<Level> level() { return arena.level(); }
    public int slot() { return arena.slot(); }
    public BlockPos centre() { return arena.centre(); }
    /** The rush of a RUSH run, null for a ZENITH run. */
    public @Nullable Rush rush() { return rush; }

    /** The run's bosses in order: the rush's, or the Zenith's one. */
    public List<ResourceLocation> bosses() {
        return kind == Kind.ZENITH ? List.of(ZENITH_BOSS) : rush.bosses();
    }

    /** What the run's lines call it: the rush's title, or the Zenith's boss by name. */
    public MutableComponent title() {
        return kind == Kind.ZENITH ? TrialFlow.bossName(ZENITH_BOSS).copy() : rush.title();
    }

    public AscensionTier tier() { return tier; }
    public TrialTimings timings() { return timings; }
    public UUID starter() { return starter; }
    /** What the starter paid (copies). */
    public List<ItemStack> paid() { return paid.stream().map(ItemStack::copy).toList(); }
    public Set<UUID> roster() { return Collections.unmodifiableSet(roster); }
    public Set<UUID> active() { return Collections.unmodifiableSet(active); }
    public boolean isActive(UUID player) { return active.contains(player); }
    public int bossIndex() { return bossIndex; }
    public Phase phase() { return phase; }
    /** Game time the running phase ends (ARRIVING, PAUSE, RETURNING). */
    public long deadline() { return deadline; }
    /** Game time the first boss spawned (the clock's start, decision D8), or -1. */
    public long startTick() { return startTick; }
    /** Game time the current boss died, or -1. */
    public long deathTick() { return deathTick; }
    /** Game time the current boss was last found. */
    public long lastSeen() { return lastSeen; }
    /** A win's time in ticks (the last boss's death minus the first boss's spawn), or -1. */
    public long timeTicks() { return timeTicks; }
    public @Nullable UUID bossId() { return bossId; }

    /** Whether the boss now (or last) fought is the rush's last. */
    public boolean lastBoss() {
        return bossIndex >= bosses().size() - 1;
    }

    /** The boss (its id) of the boss index: fought now, or next after a pause. */
    public ResourceLocation bossType() {
        return bosses().get(Math.min(bossIndex, bosses().size() - 1));
    }

    /** The boss after the current one, or null after the last. */
    public @Nullable ResourceLocation nextBossType() {
        int n = bossIndex + 1;
        return n < bosses().size() ? bosses().get(n) : null;
    }

    /** The boss fought now, if it is loaded in {@code level}. */
    public @Nullable CelestialBoss currentBoss(ServerLevel level) {
        return bossId != null && level.getEntity(bossId) instanceof CelestialBoss b ? b : null;
    }

    /**
     * What to call after every change of this run (TrialRuns: its own {@code setDirty} while it holds the run; null: nothing).
     * Package-private: only TrialRuns wires a run, as it adds or loads it, and unwires it as it removes it.
     */
    void onChange(@Nullable Runnable hook) {
        onChange = hook != null ? hook : NO_CHANGE_HOOK;
    }

    private void changed() {
        onChange.run();
    }

    // ---- the flow's transitions (TrialFlow); each one marks the run's TrialRuns dirty by itself

    /**
     * A boss of the run is about to join (noted before its join, so the join check knows it; TrialFlow.spawnBoss): FIGHT.
     * The clock does not start here: a join can be refused ({@link #spawned} starts it).
     */
    public void fighting(UUID boss, long now) {
        phase = Phase.FIGHT;
        bossId = boss;
        deathTick = -1;
        lastSeen = now;
        changed();
    }

    public void seen(long now) {
        lastSeen = now;
        changed();
    }

    /** How many times in a row the current boss's spawn was refused (0 once a boss joined). */
    public int spawnRefusals() {
        return spawnRefusals;
    }

    /** The boss's spawn was refused (its join cancelled): how many times in a row now. */
    public int spawnRefused() {
        spawnRefusals++;
        changed(); // not saved, marked anyway: every change of a run marks its store
        return spawnRefusals;
    }

    /**
     * A boss joined (its spawn went through): the clock starts with the first (decision D8; Task 17 fix: the first boss's
     * refused spawns add nothing to the time), and the refusals count from zero again.
     */
    public void spawned(long now) {
        if (spawnRefusals == 0 && startTick >= 0) return;
        spawnRefusals = 0;
        if (startTick < 0) startTick = now;
        changed();
    }

    public void died(long now) {
        deathTick = now;
        changed();
    }

    /**
     * At the last boss's death: who is active now and {@code inArena} (TrialFlow.inArena, checked now: the active set is
     * cleaned only at the flow's next step, so one who died or left the box in this very tick is still in it; coordinator
     * amendment 4) wins (decision F), whatever happens during its death scene.
     */
    public void holdWinners(Predicate<UUID> inArena) {
        LinkedHashSet<UUID> held = new LinkedHashSet<>();
        for (UUID id : active) if (inArena.test(id)) held.add(id);
        winners = Collections.unmodifiableSet(held);
        changed(); // not saved (see winners()), marked anyway: every change of a run marks its store
    }

    /** The winners held at the last boss's death; the active players if none were held (a run loaded after a restart). */
    public Set<UUID> winners() {
        return winners != null ? winners : active();
    }

    /** The pause before the next boss, until {@code until}. */
    public void pausing(long until) {
        phase = Phase.PAUSE;
        bossId = null;
        deadline = until;
        changed();
    }

    public void nextBoss() {
        bossIndex = Math.min(bossIndex + 1, bosses().size() - 1);
        changed();
    }

    /**
     * The move into the last act's arena (B3b decision K): the next boss up and the next arena the current one, in one
     * step and before any player moves (a change of level into the run's own is no leaving, TrialEvents). Returns the
     * arena left (for the caller to clear), or null when the run holds no next one.
     */
    public @Nullable RunArena nextArena() {
        if (next == null) return null;
        RunArena left = arena;
        bossIndex = Math.min(bossIndex + 1, bosses().size() - 1);
        arena = next;
        next = null;
        changed();
        return left;
    }

    /** ARRIVING again until {@code until} (the last act): no boss yet, and the last boss's death behind it (a new act). */
    public void arriving(long until) {
        phase = Phase.ARRIVING;
        bossId = null;
        deathTick = -1;
        deadline = until;
        changed();
    }

    /** The last boss died: the time, and RETURNING until {@code until}. */
    public void won(long ticks, long until) {
        phase = Phase.RETURNING;
        bossId = null;
        timeTicks = ticks;
        deadline = until;
        changed();
    }

    /** The player is out of the run (died, left, gave up, logged out). */
    public void leave(UUID player) {
        active.remove(player);
        giveUp.remove(player);
        changed();
    }

    /**
     * A use of the beacon (decision D14, Task 17 fix). One within {@link #MIN_GAP} of the player's use before is a
     * {@link GiveUp#REPEAT}: the client repeats the use every 4 ticks while the key is held, so it is no second use; it
     * keeps the window's start and only moves the latest use on, so a key held for any time gives up nothing. A use at
     * least {@link #MIN_GAP} after the one before (the key let go between) and within the timings' window from the first
     * is a {@link GiveUp#CONFIRM}. Any other use (the first, or one after the window) asks again and starts the window.
     */
    public GiveUp confirmGiveUp(UUID player, long now) {
        Ask ask = giveUp.get(player);
        GiveUp answer;
        if (ask != null && now - ask.last() < MIN_GAP) {
            giveUp.put(player, new Ask(ask.first(), now));
            answer = GiveUp.REPEAT;
        } else if (ask != null && now - ask.first() <= timings.giveUpWindow()) {
            giveUp.remove(player);
            answer = GiveUp.CONFIRM;
        } else {
            giveUp.put(player, new Ask(now, now));
            answer = GiveUp.ASK;
        }
        changed(); // the window is not saved, marked anyway: every change of a run marks its store
        return answer;
    }

    /** The run's own vanilla boss bar (decision D7: arrival, pause, return; no custom payload). */
    public ServerBossEvent bar() {
        if (bar == null) bar = new ServerBossEvent(Component.empty(), BossEvent.BossBarColor.PURPLE, BossEvent.BossBarOverlay.PROGRESS);
        return bar;
    }

    // ---- NBT

    public CompoundTag save(HolderLookup.Provider registries) {
        CompoundTag t = new CompoundTag();
        t.putUUID("Id", id);
        t.put("Altar", writePos(altar));
        arena.save(t);
        if (next != null) { // only a run that holds one: every other run's tag as before
            CompoundTag n = new CompoundTag();
            next.save(n);
            t.put("Next", n);
        }
        t.putString("Kind", kind.name());
        if (rush != null) t.putString("Rush", rush.key());
        t.putInt("Tier", tier.number);
        t.putIntArray("Timings", timings.toArray());
        t.putUUID("Starter", starter);
        t.put("Paid", PendingItems.writeStacks(paid, registries));
        t.put("Roster", writeUuids(roster));
        t.put("Active", writeUuids(active));
        t.putInt("BossIndex", bossIndex);
        t.putString("Phase", phase.name());
        t.putLong("Deadline", deadline);
        t.putLong("StartTick", startTick);
        t.putLong("DeathTick", deathTick);
        t.putLong("LastSeen", lastSeen);
        t.putLong("TimeTicks", timeTicks);
        if (bossId != null) t.putUUID("Boss", bossId);
        return t;
    }

    /**
     * A saved run, or null when its ids, altar, arena (kind, level, slot, centre: RunArena.load) or kind cannot be read, or
     * a RUSH run's rush cannot. Its active set keeps only players on its roster. A {@code Next} that cannot be read loads as
     * none; its throne was never forced, so it needs no release. Every loaded run is aborted at the server's start
     * (TrialEvents.started, TrialFlow.abortAll), so what is loaded here only feeds that abort and its end.
     */
    public static @Nullable TrialRun load(CompoundTag t, HolderLookup.Provider registries) {
        if (!t.hasUUID("Id") || !t.hasUUID("Starter")) return null;
        RunArena arena = RunArena.load(t);
        GlobalPos altar = readPos(t.getCompound("Altar"));
        if (arena == null || altar == null) return null;
        Kind kind;
        try {
            kind = t.contains("Kind") ? Kind.valueOf(t.getString("Kind")) : Kind.RUSH;
        } catch (IllegalArgumentException e) {
            return null; // a kind no code knows
        }
        Rush rush = kind == Kind.RUSH ? Rush.byKey(t.getString("Rush")) : null;
        if (kind == Kind.RUSH && rush == null) return null;
        TrialRun run = new TrialRun(t.getUUID("Id"), altar, arena, kind, rush, AscensionTier.of(t.getInt("Tier")),
                TrialTimings.of(t.getIntArray("Timings")), t.getUUID("Starter"),
                PendingItems.readStacks(t.getList("Paid", Tag.TAG_COMPOUND), registries), readUuids(t.getList("Roster", Tag.TAG_INT_ARRAY)),
                t.getLong("Deadline"), t.contains("Next", Tag.TAG_COMPOUND) ? RunArena.load(t.getCompound("Next")) : null);
        run.active.clear();
        run.active.addAll(readUuids(t.getList("Active", Tag.TAG_INT_ARRAY)));
        run.active.retainAll(run.roster); // no one is in a run without having gone
        run.bossIndex = Mth.clamp(t.getInt("BossIndex"), 0, run.bosses().size() - 1);
        try {
            run.phase = Phase.valueOf(t.getString("Phase"));
        } catch (IllegalArgumentException e) {
            run.phase = Phase.ARRIVING;
        }
        run.startTick = t.contains("StartTick") ? t.getLong("StartTick") : -1;
        run.deathTick = t.contains("DeathTick") ? t.getLong("DeathTick") : -1;
        run.lastSeen = t.getLong("LastSeen");
        run.timeTicks = t.contains("TimeTicks") ? t.getLong("TimeTicks") : -1;
        run.bossId = t.hasUUID("Boss") ? t.getUUID("Boss") : null;
        return run;
    }

    static CompoundTag writePos(GlobalPos p) {
        CompoundTag t = new CompoundTag();
        t.putString("Dim", p.dimension().location().toString());
        t.put("Pos", NbtUtils.writeBlockPos(p.pos()));
        return t;
    }

    static @Nullable GlobalPos readPos(CompoundTag t) {
        ResourceLocation dim = ResourceLocation.tryParse(t.getString("Dim"));
        BlockPos pos = NbtUtils.readBlockPos(t, "Pos").orElse(null);
        return dim == null || pos == null ? null : GlobalPos.of(ResourceKey.create(Registries.DIMENSION, dim), pos);
    }

    private static ListTag writeUuids(Collection<UUID> ids) {
        ListTag list = new ListTag();
        for (UUID u : ids) list.add(NbtUtils.createUUID(u));
        return list;
    }

    /** The UUIDs of a list; an entry that is not a UUID's four ints is skipped (NbtUtils.loadUUID would throw on it). */
    private static List<UUID> readUuids(ListTag list) {
        List<UUID> out = new ArrayList<>();
        for (Tag t : list) if (t instanceof IntArrayTag a && a.size() == 4) out.add(NbtUtils.loadUUID(t));
        return out;
    }
}

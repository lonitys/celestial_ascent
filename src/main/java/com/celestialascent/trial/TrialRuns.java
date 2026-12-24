package com.celestialascent.trial;

import com.celestialascent.boss.CelestialBoss;
import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Every running Trial (B2b decisions D6, D12, J), overworld data {@value #NAME}: the runs by their altar (one run per
 * altar; many altars run at once, one arena slot each), the slots (the lowest free one of each arena kind, B3a;
 * {@link #SLOTS} on each kind's grid), and the pending returns (a player who logged out of a run, or was in an arena a
 * server stop ended: their run's altar, for their next login). The start is TrialStart's, the per-tick step TrialFlow's.
 * A save from before B2b has no runs.
 */
public final class TrialRuns extends SavedData {
    public static final String NAME = "celestialascent_trial_runs";
    /** Arena slots: the grid's 32 x 32 (TrialArena.Grid). */
    public static final int SLOTS = 1024;
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Factory<TrialRuns> FACTORY = new Factory<>(TrialRuns::new, TrialRuns::load, null);

    private final Map<GlobalPos, TrialRun> runs = new LinkedHashMap<>();
    private final Map<UUID, GlobalPos> pendingReturns = new LinkedHashMap<>();

    public static TrialRuns get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(FACTORY, NAME);
    }

    /** Every run (a copy: the flow may remove runs while it steps them). */
    public List<TrialRun> runs() {
        return List.copyOf(runs.values());
    }

    public @Nullable TrialRun at(GlobalPos altar) {
        return runs.get(altar);
    }

    public @Nullable TrialRun byId(@Nullable UUID id) {
        if (id == null) return null;
        for (TrialRun r : runs.values()) if (r.id().equals(id)) return r;
        return null;
    }

    /** The run this player is active in, or null (a player's id: the run they are active in; for a boss see {@link #runOf(CelestialBoss)}). */
    public @Nullable TrialRun runOf(UUID player) {
        for (TrialRun r : runs.values()) if (r.isActive(player)) return r;
        return null;
    }

    /** The id of the run a boss belongs to: its rush's (CelestialBoss.rushRun) or its own link (RunLinked), or null (B3a decision D4). */
    public static @Nullable UUID runLink(CelestialBoss boss) {
        if (boss.rushRun() != null) return boss.rushRun();
        return boss instanceof RunLinked linked ? linked.runId() : null;
    }

    /** The run this store holds for a boss's link ({@link #runLink}), or null. B3b's Great Rush asks it for the First Ascendant too. */
    public @Nullable TrialRun runOf(CelestialBoss boss) {
        return byId(runLink(boss));
    }

    /**
     * Adds a run at its altar and takes its slot. Never overwrites: false, with nothing added and the store unchanged, when
     * a run already holds that altar (one run per altar); true otherwise. From here on every change of the run marks this
     * store dirty by itself ({@link TrialRun}'s change hook).
     */
    public boolean add(TrialRun run) {
        if (runs.putIfAbsent(run.altar(), run) != null) return false;
        run.onChange(this::setDirty);
        setDirty();
        return true;
    }

    /** Removes the run (only this very run, at its altar), frees its slot, and unhooks it: its later changes mark nothing. */
    public void remove(TrialRun run) {
        if (runs.remove(run.altar(), run)) {
            run.onChange(null);
            setDirty();
        }
    }

    /** The lowest free colosseum slot ({@link #freeSlot(ArenaKind)}): B2b's callers start rushes. */
    public int freeSlot() {
        return freeSlot(ArenaKind.COLOSSEUM);
    }

    /**
     * The lowest slot of this arena kind no run holds, or -1 when all {@link #SLOTS} are taken (B3a decision D2: each kind
     * has its own grid in its own dimension, so a Zenith run never blocks a colosseum). It reserves nothing: a slot is
     * taken only by {@link #add}ing the run that holds it (every arena it holds: a Great Rush's Zenith from its start), so
     * call {@code add} before the next {@code freeSlot} (TrialStart does both in one tick).
     */
    public int freeSlot(ArenaKind kind) {
        Set<Integer> used = new HashSet<>();
        for (TrialRun r : runs.values()) {
            for (RunArena a : r.arenas()) if (a.kind() == kind) used.add(a.slot()); // a Great Rush's waiting Zenith too
        }
        for (int i = 0; i < SLOTS; i++) if (!used.contains(i)) return i;
        return -1;
    }

    /**
     * Whether a position lies in a running arena of that level (the box of any arena a run holds, RunArena.inside: a Great
     * Rush's waiting Zenith too): the no-building rule (decision D9).
     */
    public boolean arenaAt(Level level, BlockPos pos) {
        Vec3 at = Vec3.atCenterOf(pos);
        for (TrialRun r : runs.values()) {
            for (RunArena a : r.arenas()) if (a.level().equals(level.dimension()) && a.inside(at)) return true;
        }
        return false;
    }

    public Map<UUID, GlobalPos> pendingReturns() {
        return Collections.unmodifiableMap(pendingReturns);
    }

    public void setPendingReturn(UUID player, GlobalPos altar) {
        pendingReturns.put(player, altar);
        setDirty();
    }

    /** The player's pending return, taken out of the store, or null. */
    public @Nullable GlobalPos takePendingReturn(UUID player) {
        GlobalPos p = pendingReturns.remove(player);
        if (p != null) setDirty();
        return p;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        for (TrialRun r : runs.values()) list.add(r.save(registries));
        tag.put("Runs", list);
        ListTag returns = new ListTag();
        pendingReturns.forEach((player, altar) -> {
            CompoundTag t = new CompoundTag();
            t.putUUID("Player", player);
            t.put("Altar", TrialRun.writePos(altar));
            returns.add(t);
        });
        tag.put("PendingReturns", returns);
        return tag;
    }

    /** Public for the reload tests. A run that cannot be read is dropped; of two saved at one altar the first is kept. */
    public static TrialRuns load(CompoundTag tag, HolderLookup.Provider registries) {
        TrialRuns out = new TrialRuns();
        for (Tag t : tag.getList("Runs", Tag.TAG_COMPOUND)) {
            TrialRun r = TrialRun.load((CompoundTag) t, registries);
            if (r == null) {
                LOGGER.warn("A saved Trial run could not be read and is dropped: {}", t);
            } else if (out.runs.putIfAbsent(r.altar(), r) != null) {
                LOGGER.warn("A second saved Trial run {} at the altar {} is dropped (the first, {}, is kept)", r.id(), r.altar(),
                        out.runs.get(r.altar()).id());
            } else {
                r.onChange(out::setDirty);
            }
        }
        for (Tag t : tag.getList("PendingReturns", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) t;
            GlobalPos altar = TrialRun.readPos(c.getCompound("Altar"));
            if (c.hasUUID("Player") && altar != null) out.pendingReturns.put(c.getUUID("Player"), altar);
        }
        return out;
    }
}

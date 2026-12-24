package com.celestialascent.trial;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.Set;
import java.util.UUID;

/**
 * A run's arena (B3a decision D2): its kind, the level it stands in, its slot on that kind's grid and its centre C. A run
 * fights in one at a time; the Great Rush also holds its last act's Zenith arena from its start (TrialRun.next). Saved
 * flat in the run's tag ({@link #save}), so a B2b save's loose {@code Level}/{@code Slot}/{@code Centre} load into one
 * ({@link #load}); the waiting one under its own {@code Next} compound.
 */
public record RunArena(ArenaKind kind, ResourceKey<Level> level, int slot, BlockPos centre) {
    public RunArena {
        centre = centre.immutable();
    }

    public AABB box() {
        return kind.box(centre);
    }

    public boolean inside(Vec3 at) {
        return kind.inside(centre, at);
    }

    public boolean place(ServerLevel l) {
        return kind.place(l, centre);
    }

    public void force(ServerLevel l, boolean on) {
        kind.force(l, centre, on);
    }

    public Vec3 arrival(int index) {
        return kind.arrival(centre, index);
    }

    public float arrivalYaw(int index) {
        return kind.arrivalYaw(index);
    }

    public Vec3 bossSpawn() {
        return kind.bossSpawn(centre);
    }

    public float bossYaw() {
        return kind.bossYaw();
    }

    /** {@link TrialArena#sweep(ServerLevel, AABB, Collection)} in this arena's box, sparing nothing of the players'. */
    public int sweep(ServerLevel l) {
        return TrialArena.sweep(l, box(), Set.of());
    }

    /** The sweep while a run's players are here: their things stay. */
    public int sweep(ServerLevel l, Collection<UUID> spareOwnedBy) {
        return TrialArena.sweep(l, box(), spareOwnedBy);
    }

    public int discardDrops(ServerLevel l) {
        return TrialArena.discardDrops(l, box(), Set.of());
    }

    public int discardDrops(ServerLevel l, Collection<UUID> spareThrownBy) {
        return TrialArena.discardDrops(l, box(), spareThrownBy);
    }

    /** Writes the arena into a run's tag: {@code Arena} (its kind's key), and {@code Level}, {@code Slot}, {@code Centre} as B2b wrote them. */
    public void save(CompoundTag t) {
        t.putString("Arena", kind.key());
        t.putString("Level", level.location().toString());
        t.putInt("Slot", slot);
        t.put("Centre", NbtUtils.writeBlockPos(centre));
    }

    /**
     * The arena of a run's tag, or null when its kind is unknown, its level is missing or empty, its slot lies off the grid
     * ([0, {@link TrialRuns#SLOTS})) or its centre cannot be read. A tag without {@code Arena} (a B2b save) is a colosseum.
     */
    public static @Nullable RunArena load(CompoundTag t) {
        ArenaKind kind = t.contains("Arena") ? ArenaKind.byKey(t.getString("Arena")) : ArenaKind.COLOSSEUM;
        if (kind == null) return null;
        int slot = t.getInt("Slot");
        if (slot < 0 || slot >= TrialRuns.SLOTS) return null;
        ResourceLocation level = ResourceLocation.tryParse(t.getString("Level"));
        if (level == null || level.getPath().isEmpty()) return null; // missing or empty: tryParse reads "" as "minecraft:"
        BlockPos centre = NbtUtils.readBlockPos(t, "Centre").orElse(null);
        if (centre == null) return null;
        return new RunArena(kind, ResourceKey.create(Registries.DIMENSION, level), slot, centre);
    }
}

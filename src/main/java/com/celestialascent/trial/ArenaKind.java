package com.celestialascent.trial;

import com.celestialascent.zenith.ZenithArena;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * The kinds of arena a run places (B3a decision D2): the rushes' colosseum ({@link TrialArena}) and the Zenith's throne
 * ({@link ZenithArena}). Each has its own template, box, arrival spots and boss spawn; both lie on the Trial's grid
 * ({@link TrialArena.Grid#DEFAULT}) in their own dimension, and slots are counted per kind (TrialRuns.freeSlot). Saved by
 * its template id ({@link #key()}).
 */
public enum ArenaKind {
    COLOSSEUM, ZENITH;

    public ResourceLocation template() {
        return switch (this) {
            case COLOSSEUM -> TrialArena.TEMPLATE;
            case ZENITH -> ZenithArena.TEMPLATE;
        };
    }

    /** The saved form: the template's id. */
    public String key() {
        return template().toString();
    }

    /** The kind of a saved key, or null for one no code knows. */
    public static @Nullable ArenaKind byKey(String key) {
        for (ArenaKind k : values()) if (k.key().equals(key)) return k;
        return null;
    }

    /** The template's corner relative to C. */
    public Vec3i templateOffset() {
        return switch (this) {
            case COLOSSEUM -> TrialArena.OFFSET;
            case ZENITH -> ZenithArena.OFFSET;
        };
    }

    /** The template's size. */
    public Vec3i templateSize() {
        return switch (this) {
            case COLOSSEUM -> TrialArena.SIZE;
            case ZENITH -> ZenithArena.SIZE;
        };
    }

    public boolean place(ServerLevel level, BlockPos centre) {
        return switch (this) {
            case COLOSSEUM -> TrialArena.place(level, centre);
            case ZENITH -> ZenithArena.place(level, centre);
        };
    }

    public void force(ServerLevel level, BlockPos centre, boolean on) {
        Runnable forced = switch (this) { // an expression: a third kind without a case does not compile
            case COLOSSEUM -> () -> TrialArena.force(level, centre, on);
            case ZENITH -> () -> ZenithArena.force(level, centre, on);
        };
        forced.run();
    }

    public AABB box(BlockPos centre) {
        return switch (this) {
            case COLOSSEUM -> TrialArena.box(centre);
            case ZENITH -> ZenithArena.box(centre);
        };
    }

    public boolean inside(BlockPos centre, Vec3 at) {
        return switch (this) {
            case COLOSSEUM -> TrialArena.inside(centre, at);
            case ZENITH -> ZenithArena.inside(centre, at);
        };
    }

    public Vec3 arrival(BlockPos centre, int index) {
        return switch (this) {
            case COLOSSEUM -> TrialArena.arrival(centre, index);
            case ZENITH -> ZenithArena.arrival(centre, index);
        };
    }

    public float arrivalYaw(int index) {
        return switch (this) {
            case COLOSSEUM -> TrialArena.arrivalYaw(index);
            case ZENITH -> ZenithArena.arrivalYaw(index);
        };
    }

    /** Where a run's boss spawns: the colosseum's C (B2b decision E), the throne's dais. */
    public Vec3 bossSpawn(BlockPos centre) {
        return switch (this) {
            case COLOSSEUM -> new Vec3(centre.getX() + 0.5, centre.getY(), centre.getZ() + 0.5);
            case ZENITH -> ZenithArena.bossSpawn(centre);
        };
    }

    /** The spawned boss's yaw: 0 (south) for both. */
    public float bossYaw() {
        return switch (this) {
            case COLOSSEUM -> 0f;
            case ZENITH -> ZenithArena.BOSS_YAW;
        };
    }
}

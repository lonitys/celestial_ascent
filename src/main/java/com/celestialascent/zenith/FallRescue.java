package com.celestialascent.zenith;

import com.celestialascent.ascendant.FirstAscendant;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.core.Travel;
import com.celestialascent.trial.ArenaKind;
import com.celestialascent.trial.TrialFlow;
import com.celestialascent.trial.TrialRun;
import com.celestialascent.trial.TrialRuns;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The Zenith's fall rescue (B3a decision G): a player active in a run whose arena is a Zenith one (his own fight, or the
 * Great Rush's last act), inside its box, below the floor - 12, goes to the arena's safe floor nearest the fall
 * (ZenithArena.safeFloorNear, never in the boss's body, never on a seam about to break) and pays
 * {@code min(maxHealth / 5, health - 1)} of {@code zenith_fall}: never a death (and ZenithEvents.neverKills holds that
 * against any amplifier). Not twice within {@link #GUARD} ticks. A player in the
 * Zenith dimension outside any run (a stale chunk, a command), neither creative nor spectator, goes to their respawn
 * point instead (planner's open question 8). A run's player outside its box is not that: the run's own step drops them
 * in the same tick (TrialFlow.dropTheGone: the "left the arena" line, back to the run's altar). It runs in the
 * player's tick, before the run's step (ZenithEvents), far above the void and the armor sets' void rescue. Pets and
 * items are not rescued.
 */
public final class FallRescue {
    private FallRescue() {}

    /** Ticks after a rescue in which the same player is not rescued again. */
    public static final int GUARD = 10;
    private static final Map<UUID, Long> LAST = new ConcurrentHashMap<>();

    /** One check of a player; true if it rescued them now. */
    public static boolean tick(ServerPlayer p) {
        return tick(p, Travel.ZENITH);
    }

    /**
     * One check of a player, with the level the no-run fallback watches given (the tests' seam: the GameTest server has no
     * Zenith, so they pass the test level's key); true if it rescued them now.
     */
    public static boolean tick(ServerPlayer p, ResourceKey<Level> zenith) {
        if (!p.isAlive() || p.isSpectator()) return false;
        ServerLevel level = p.serverLevel();
        long now = level.getGameTime();
        Long last = LAST.get(p.getUUID());
        if (last != null && now - last <= GUARD && now >= last) return false;
        TrialRun run = TrialRuns.get(p.server).runOf(p.getUUID()); // only a run the player is active in
        if (run != null && run.arena().kind() == ArenaKind.ZENITH && level.dimension().equals(run.arena().level())
                && run.arena().inside(p.position())) {
            if (p.getY() >= run.centre().getY() - ZenithArena.RESCUE_BELOW) return false;
            // The nearest safe floor to where they fell (the final review's M6), never in the boss's body grown by 1.5, and
            // never on a seam about to break (his stage 5 before his seams have settled).
            CelestialBoss boss = run.currentBoss(level);
            AABB avoid = boss == null || !boss.isAlive() ? null : boss.getBoundingBox().inflate(1.5);
            Vec3 to = ZenithArena.safeFloorNear(level, run.centre(), p.getX(), p.getZ(), avoid, seamsBreaking(boss));
            if (to == null) return false;
            LAST.put(p.getUUID(), now);
            p.teleportTo(level, to.x, to.y, to.z, p.getYRot(), p.getXRot());
            p.setDeltaMovement(Vec3.ZERO);
            p.fallDistance = 0;
            p.hurtMarked = true;
            pay(p);
            return true;
        }
        // Outside every run only: a run's player out of its box is the run's (dropTheGone); a creative one explores freely.
        if (run == null && !p.isCreative() && zenith.equals(level.dimension()) && p.getY() < ZenithArena.FLOOR_TOP - ZenithArena.RESCUE_BELOW + 1) {
            LAST.put(p.getUUID(), now);
            TrialFlow.toRespawnPoint(p);
            return true;
        }
        return false;
    }

    /**
     * Whether the run's boss is the First Ascendant in his stage 5 before his seams have settled (his break takes them,
     * or a knight that came past it takes them all on his next step): a standing seam then is about to break, and the
     * rescue lands on an island.
     */
    private static boolean seamsBreaking(@Nullable CelestialBoss boss) {
        return boss instanceof FirstAscendant k && k.phase() >= FirstAscendant.ASCENDED && !k.finale().seams().settled();
    }

    /**
     * The rescue's cost: a fifth of the max health, never the last point (ZenithEvents.neverKills, whatever amplifies it).
     * Also what a void zone costs, a hole where the arena refuses it (FirstAscendant's Void realm): the fall it stands for.
     */
    public static void pay(LivingEntity p) {
        float cost = Math.min(p.getMaxHealth() / 5f, p.getHealth() - 1f);
        if (cost <= 0) return;
        p.invulnerableTime = 0;
        p.hurt(ZenithFallDamage.of(p.level()), cost);
    }

    /** Forgets a player (logout). */
    public static void forget(UUID id) {
        LAST.remove(id);
    }
}

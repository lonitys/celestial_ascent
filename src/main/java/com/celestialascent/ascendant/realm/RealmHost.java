package com.celestialascent.ascendant.realm;

import com.celestialascent.ascendant.KnightMotion;
import com.celestialascent.boss.ArenaEdits;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.DotGate;
import com.celestialascent.boss.Hazard;
import com.celestialascent.boss.Telegraph;
import com.celestialascent.boss.WarningZone;
import com.celestialascent.core.Fx2;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * What a realm ({@link KnightRealm}) asks of its knight, the First Ascendant, who implements it: the services his realms
 * use, and no more. The first group is the framework's (CelestialBoss and the entity), the second his own hits and body,
 * the third the realm machinery every realm shares; FirstAscendant documents each of his.
 */
public interface RealmHost {
    /** One attack run: who any of its hits landed on, and whether its storm jump was spent. */
    final class Strikes {
        public final Set<UUID> struck = new HashSet<>();
        public boolean jumped;
    }

    /** What one hit of his did ({@link #land}). */
    enum Landing {
        /** Not struck: the pattern had struck the victim already, its damage immunity swallowed the hit, or it was refused. */
        MISSED,
        /** Struck, but a raised shield blocked it (FirstAscendant.blockedByShield): marked, no rider, no push of his own. */
        BLOCKED,
        /**
         * Struck and landed: marked; a landed blow carries the blade's element (FirstAscendant.afterHit), a hazard never
         * does.
         */
        LANDED
    }

    // ---- the framework's (CelestialBoss, the entity) ----------------------------------------

    /** He himself, for the framework's helpers that take the boss (a Hazard, the DotGate, a LineWall, a collision check). */
    CelestialBoss boss();

    Level level();

    Vec3 position();

    double getX();

    double getY();

    double getZ();

    AABB getBoundingBox();

    Vec3 getLookAngle();

    RandomSource getRandom();

    int phase();

    BlockPos home();

    void teleportTo(double x, double y, double z);

    void setDeltaMovement(Vec3 motion);

    void resetFallDistance();

    void playSound(SoundEvent sound, float volume, float pitch);

    void hint(String key);

    ArenaEdits arena();

    WarningZone telegraph(Telegraph t, int color);

    WarningZone telegraph(Telegraph t, int color, int ticks);

    @Nullable WarningZone arenaZone(Telegraph t, int color, int ticks);

    void laterUnlessDead(int ticks, Runnable r);

    boolean strike(LivingEntity e, float damage);

    boolean strikeHazard(LivingEntity e, float damage);

    List<LivingEntity> enemiesIn(Telegraph t);

    List<LivingEntity> enemiesIn(Vec3 center, double radius);

    List<LivingEntity> enemiesInColumn(Telegraph zone, double up);

    /** {@link #enemiesInColumn(Telegraph, double)} from {@code down} under the zone, not its usual reach (Telegraph.HEIGHT_RANGE). */
    List<LivingEntity> enemiesInColumn(Telegraph zone, double down, double up);

    boolean isEnemy(LivingEntity e);

    List<Player> playersNear(double radius);

    Vec3 groundUnder(LivingEntity e);

    Vec3 floor(Vec3 p);

    void holdFacing(Vec3 p);

    Fx2.Handle fx(Fx2.Spec spec);

    int hazardTicks(int ticks);

    // ---- his hits and his body (FirstAscendant) ---------------------------------------------

    void freshStrikes();

    /** The running attack's record ({@link #freshStrikes} makes a new one). */
    Strikes strikes();

    boolean hit(LivingEntity e, float damage, Set<UUID> pattern);

    boolean hit(LivingEntity e, float damage, Set<UUID> pattern, boolean hazard);

    Landing land(LivingEntity e, float damage, Set<UUID> pattern, boolean hazard);

    int hitAll(Telegraph zone, float damage);

    int hitAll(Telegraph zone, float damage, boolean hazard);

    DotGate dot();

    @Nullable ElementsRealm.Element element();

    @Nullable Vec3 pendingLanding();

    KnightMotion motion();

    void dust(Vec3 at, int colour, int count, double spread);

    void particles(ParticleOptions type, Vec3 at, int count, double spread);

    // ---- the realm machinery (FirstAscendant) -----------------------------------------------

    @Nullable BlockPos throne();

    long realmTicks();

    /** The standing realm's epoch: a beat a realm schedules checks it, so none outlives its realm. */
    int realmEpoch();

    /**
     * A warning of the standing realm's own, owned by no attack, discarded at its teardown with the rest (the list stays
     * the knight's: a realm adds, only the teardown clears); a null (no zone shown) adds nothing.
     */
    void addRealmZone(@Nullable WarningZone zone);

    /** A lingering zone of the standing realm, discarded at its teardown with the rest (the list stays the knight's). */
    void addRealmHazard(Hazard hazard);

    void spreadOverFloor(BlockPos c, double inner, double outer, Consumer<BlockPos> place);

    /**
     * The shadow's line on the action bars near him, once a fight for each player: each call shows it to the players near
     * who have not seen it yet, and to nobody twice (the fight's state, which the knight keeps, not the Void realm's).
     */
    void hintFirstShadow();

    /**
     * Whether the running attack took a Shadow Echo charge as it started (his ascended form): its hit patterns then leave
     * shadows as the Void realm's do ({@link VoidRealm#leaveShadow}). False in every realm.
     */
    boolean shadowedRun();
}

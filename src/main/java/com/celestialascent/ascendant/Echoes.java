package com.celestialascent.ascendant;

import com.celestialascent.abyss.Abyss;
import com.celestialascent.abyss.VoidWraith;
import com.celestialascent.boss.BossMinion;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.EchoCapable;
import com.celestialascent.boss.ZoneGround;
import com.celestialascent.empire.Empire;
import com.celestialascent.stars.Stars;
import com.celestialascent.titans.Titans;
import com.celestialascent.zenith.Realm;
import com.celestialascent.zenith.ZenithArena;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * The First Ascendant's echoes (spec §2.2, decision E10): the existing minions of each realm with the echo flag
 * ({@link EchoCapable}): its colour as their tint, half their health, no loot and no XP. 2 or 3 arrive with a realm, at
 * most {@link FirstAscendant#echoCap()} alive, each for {@link #LIFETIME} ticks or until killed. They vanish (discarded:
 * no death) with their realm, at his death (B3a's break, spec §2.3) and as he is removed. None come while boss minions
 * are off (fights.bossMinions), as no boss calls minions then. They fight as his minions: their own melee, a blow from the
 * echo, through his damage factor (BossTuning) and his row in the per-hit cap.
 */
public final class Echoes {
    private Echoes() {}

    /** An echo's life in ticks (decision E10). */
    public static final int LIFETIME = 400;
    /**
     * Where an echo appears: 3 to 6 blocks from him (flat), on the ground under that point at most SPOT_DEPTH blocks below
     * his feet ({@link ZoneGround#groundUnder}: never over the void, a hole or the rim's drop, never on a pillar's top),
     * with room for its body; SPOT_TRIES tries.
     */
    static final double SPOT_MIN = 3, SPOT_MAX = 6;
    static final int SPOT_DEPTH = 6, SPOT_TRIES = 16;
    /** How far over the ground a Void Wraith, a flier, appears. */
    static final double WRAITH_LIFT = 1.5;
    /**
     * How far round him his echoes are looked for, wherever he stands ({@link #reach}). Alone it does not cover a throne:
     * the arena's box ({@link ZenithArena#box}) reaches {@link ZenithArena#BOX_RADIUS} (46) blocks round C's column,
     * 46.5 from C's centre along each axis, and his own moves take him as far as KnightMotion's leash allows
     * ({@link CelestialBoss#HOME_LEASH}, 48, less 4: 44 blocks from his home, C), so an echo at the far side of the box
     * may be well over this from him.
     */
    static final double RANGE = 48;

    /** The minions of a realm phase (spec §2.2), one picked at random for each echo. */
    static List<EntityType<?>> types(int realm) {
        return switch (realm) {
            case 0 -> List.of(Titans.FROST_SHARDLING.get(), Titans.BRINE_CRAWLER.get(), Titans.STORM_WISP.get(), Titans.MAGMA_BROOD.get());
            case 1 -> List.of(Empire.SHIELD_DRONE.get(), Empire.RIFTLING.get());
            case 2 -> List.of(Stars.STARLING.get(), Stars.CRYSTAL_WARDEN.get());
            default -> List.of(Abyss.VOID_WRAITH.get());
        };
    }

    /** His echoes alive where they are looked for ({@link #reach}). Server only: none on the client. */
    public static List<LivingEntity> of(FirstAscendant k) {
        if (k.level().isClientSide) return List.of();
        return k.level().getEntitiesOfClass(LivingEntity.class, reach(k),
                e -> e.isAlive() && e instanceof EchoCapable c && c.isEcho() && ownedBy(e, k));
    }

    /**
     * Where his echoes are looked for: {@link #RANGE} round him, and on a throne its whole arena box as well
     * ({@link ZenithArena#box}), so an echo anywhere on the throne is his wherever he stands on it: it counts toward his
     * cap and vanishes with him and his realm.
     */
    static AABB reach(FirstAscendant k) {
        AABB round = k.getBoundingBox().inflate(RANGE);
        BlockPos c = k.throne();
        return c != null ? round.minmax(ZenithArena.box(c)) : round;
    }

    /** Whether he has as many echoes alive as his cap allows ({@link FirstAscendant#echoCap()}): no more come then. */
    public static boolean atCap(FirstAscendant k) {
        return of(k).size() >= k.echoCap();
    }

    /** Whether {@code e} is his: a minion of his, or a wraith he owns. */
    static boolean ownedBy(Entity e, FirstAscendant k) {
        if (e instanceof BossMinion m) return k.getUUID().equals(m.bossId());
        if (e instanceof VoidWraith w) return k.getUUID().equals(w.sovereignId());
        return false;
    }

    /** A realm's arrival: 2 or 3 echoes of realm phase {@code realm}, never past his cap; none with boss minions off. How many came. */
    public static int arrive(FirstAscendant k, int realm) {
        if (!CelestialBoss.minionsEnabled()) return 0;
        int want = 2 + k.getRandom().nextInt(2), came = 0;
        for (int i = 0; i < want; i++) if (spawn(k, realm) != null) came++;
        return came;
    }

    /**
     * One echo of realm phase {@code realm} 3 to 6 blocks from him ({@link #spot}), facing his target (or away from him),
     * set on his target, a minion playing its spawn; or null at his cap ({@link #atCap}), while he is dying or gone, with
     * no spot for it, or when the level refuses it (another mod cancels its joining).
     */
    public static @Nullable LivingEntity spawn(FirstAscendant k, int realm) {
        if (!(k.level() instanceof ServerLevel sl) || k.isRemoved() || k.isDeadOrDying() || atCap(k)) return null;
        List<EntityType<?>> types = types(realm);
        Entity made = types.get(k.getRandom().nextInt(types.size())).create(sl);
        if (!(made instanceof LivingEntity e) || !(made instanceof EchoCapable echo)) return null;
        Vec3 at = spot(k, e);
        if (at == null) return null;
        Player target = k.getTarget() instanceof Player p && p.isAlive() ? p : null;
        Vec3 look = target != null ? target.position() : at.add(at.subtract(k.position()));
        float yaw = (float) (Mth.atan2(look.z - at.z, look.x - at.x) * Mth.RAD_TO_DEG) - 90f;
        e.moveTo(at.x, at.y, at.z, yaw, 0);
        e.setYHeadRot(yaw);
        e.setYBodyRot(yaw);
        echo.makeEcho(Realm.byPhase(realm).colour(), LIFETIME);
        if (e instanceof BossMinion m) {
            m.setBoss(k);
            if (target != null) m.setTarget(target);
            m.startEmerging();
        } else if (e instanceof VoidWraith w) {
            w.setBoss(k);
            if (target != null) w.setTarget(target);
        }
        return sl.addFreshEntity(e) ? e : null;
    }

    /**
     * A spot for echo {@code e} 3 to 6 blocks from him: on the ground under a point there, at most {@link #SPOT_DEPTH}
     * below his feet, with room for its body ({@link #WRAITH_LIFT} up for a wraith); null after {@link #SPOT_TRIES} tries.
     */
    private static @Nullable Vec3 spot(FirstAscendant k, LivingEntity e) {
        double lift = e instanceof VoidWraith ? WRAITH_LIFT : 0;
        for (int i = 0; i < SPOT_TRIES; i++) {
            double a = k.getRandom().nextDouble() * Math.PI * 2, d = SPOT_MIN + k.getRandom().nextDouble() * (SPOT_MAX - SPOT_MIN);
            double x = k.getX() + Math.sin(a) * d, z = k.getZ() + Math.cos(a) * d;
            double y = ZoneGround.groundUnder(k.level(), x, z, k.getY(), SPOT_DEPTH);
            if (Double.isNaN(y)) continue;
            Vec3 at = new Vec3(x, y + lift, z);
            if (k.level().noCollision(e, e.getDimensions(e.getPose()).makeBoundingBox(at))) return at;
        }
        return null;
    }

    /** His echoes go without a death, without loot or XP (the realm's end, his death, his removal). */
    public static void vanish(FirstAscendant k) {
        for (LivingEntity e : of(k)) e.discard();
    }
}

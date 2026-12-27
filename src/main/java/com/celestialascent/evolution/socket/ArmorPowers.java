package com.celestialascent.evolution.socket;

import com.celestialascent.CelestialAscent;
import com.celestialascent.abyss.AscendantAbilities;
import com.celestialascent.armor.AbilityTargets;
import com.celestialascent.armor.PlayerFx;
import com.celestialascent.armor.PlayerStamps;
import com.celestialascent.boss.BossHazardDamage;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.SafePush;
import com.celestialascent.boss.Telegraph;
import com.celestialascent.boss.WarningZone;
import com.celestialascent.core.CAReg;
import com.celestialascent.core.Fx2;
import com.celestialascent.effects.GroundedEffect;
import com.celestialascent.evolution.build.Build;
import com.celestialascent.stars.Stars;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityEvent;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ShulkerBullet;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import org.jetbrains.annotations.Nullable;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * The boss powers a splitter gives in an armour piece's socket (spec §4.2; decisions F, B.4-B.6, B.12, B.13, B.15): each
 * acts from every worn piece, its copies counted over the whole build (at most Build.MAX_COPIES) and every value times
 * that count (decision B.5). The Storm Titan's speed, the Void Sovereign's health and the First Ascendant's health and
 * speed are the table's player modifiers (PowerId.playerModifiers, answer Q1), so the Storm and the Void have no entry
 * here. A power never slows a boss; fire may burn one (spec §4.3). A dodge (the Nebula's, the Colossus's) is rolled once
 * per hit and never lets a boss hazard, a fixed cost or what a warning zone announced miss (decision B.15).
 */
public final class ArmorPowers {
    private ArmorPowers() {}

    /** How far the Ender Colossus's dodge steps its wearer sideways, in blocks. */
    public static final double DODGE_STEP = 2;
    /** The Nebula's mist and the Colossus's step: how long each look lasts, in ticks (PlayerFx.MAX_LIFE at most). */
    public static final int MIST_TICKS = 16, STEP_TICKS = 12;
    /**
     * How long a boss's zone still bars a dodge past its impact and past its attack's active part, whichever came later, in
     * ticks (its delayed hits land after it is gone: {@link CelestialBoss#zoneCovers}).
     */
    public static final int ZONE_GRACE = 2;
    /**
     * How long a dodged blow counts for its attacker's further tries of it, in ticks: as long as the damage immunity of a
     * hit that landed would have swallowed them (the next one lands {@value} ticks later, and is rolled anew).
     */
    public static final int DODGE_HOLDS = 10;

    /**
     * {@code celestialascent:unsafe_step}: blocks the step never ends in or on, all of {@link SafePush#UNSAFE_LANDING} and what
     * hurts or holds whoever only touches it (berries, a cactus, a wither rose, powder snow, a cobweb, an end portal). A tag
     * of its own: a push may well come down beside a cactus.
     */
    public static final TagKey<Block> UNSAFE_STEP = TagKey.create(Registries.BLOCK,
            ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "unsafe_step"));

    /** Each wearer's last heal by the Tide Titan's and by the Sun Herald's power. */
    private static final PlayerStamps TIDE_HEALED = new PlayerStamps(), HERALD_HEALED = new PlayerStamps();

    /**
     * Each wearer's Nebula answers of this tick, one a hit (its damage source, by identity): vanilla asks invulnerableTo more
     * than once a hit, and a hit another hit's listener deals in between never makes the outer one roll again. Emptied at
     * the end of every tick, so it holds no attacker past it.
     */
    private static final Map<UUID, Map<DamageSource, Boolean>> NEBULA_ROLLS = new HashMap<>();

    /** The last blow of an attacker a wearer dodged: its attack run (a boss's, {@link CelestialBoss#attackRun}; else 0) and when. */
    private record Dodged(int run, long at) {}

    /** Each wearer's dodged blows by their attacker's entity id; one older than {@link #DODGE_HOLDS} goes as they are read. */
    private static final Map<UUID, Map<Integer, Dodged>> DODGED = new HashMap<>();

    /**
     * On a projectile: each wearer it reached and whether that wearer dodged it. A dodged projectile flies on and may reach
     * the same wearer again on its next tick, which keeps the answer (decision F: per projectile). It goes with the
     * projectile; never saved.
     */
    private static final Supplier<AttachmentType<Map<UUID, Boolean>>> DODGES = CAReg.ATTACHMENTS.register("colossus_dodges",
            () -> AttachmentType.<Map<UUID, Boolean>>builder(() -> new HashMap<>()).build());

    static {
        Build.onForget(id -> {
            NEBULA_ROLLS.remove(id);
            DODGED.remove(id);
        });
    }

    /** Forgets every wearer's Nebula answers: the tick whose hits they were for is over (BuildEvents). */
    public static void forgetRolls() {
        NEBULA_ROLLS.clear();
    }

    /** The armour powers that have hooks. */
    public static Map<PowerId, SocketPower> powers() {
        EnumMap<PowerId, SocketPower> out = new EnumMap<>(PowerId.class);
        out.put(PowerId.FROST_TITAN_ARMOR, new SocketPower() {
            @Override
            public void postDamage(ServerPlayer p, LivingDamageEvent.Post e, int n) {
                LivingEntity a = attacker(p, e);
                if (a != null && !AbilityTargets.boss(a)) { // never a boss (decision B.12)
                    a.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, PowerValues.FROST_ARMOR_TICKS * n, 0), p);
                }
            }
        });
        out.put(PowerId.TIDE_TITAN_ARMOR, new SocketPower() {
            @Override
            public void tick(ServerPlayer p, int n) {
                if (p.isInWaterOrRain()) heal(p, TIDE_HEALED, PowerValues.TIDE_HEAL_EVERY, PowerValues.TIDE_HEAL * n);
            }
        });
        out.put(PowerId.MAGMA_TITAN_ARMOR, new SocketPower() {
            @Override
            public void postDamage(ServerPlayer p, LivingDamageEvent.Post e, int n) {
                LivingEntity a = attacker(p, e);
                if (a != null && !a.fireImmune()) a.igniteForSeconds(PowerValues.MAGMA_ARMOR_SECONDS * n); // a boss too (spec §4.3)
            }
        });
        out.put(PowerId.SENTINEL_CONSTRUCT_ARMOR, new SocketPower() {
            @Override
            public float ward(ServerPlayer p, DamageSource source, int n) {
                return PowerValues.SENTINEL_WARD * n;
            }
        });
        out.put(PowerId.ENDER_COLOSSUS_ARMOR, new SocketPower() {
            @Override
            public void projectileImpact(ServerPlayer p, ProjectileImpactEvent e, int n) {
                Projectile shot = e.getProjectile();
                if (e.isCanceled() || shot.getOwner() == p) return;
                Map<UUID, Boolean> rolls = shot.getData(DODGES);
                Boolean dodged = rolls.get(p.getUUID());
                // Never in a warning zone (B.15), a dodge kept from an earlier impact neither; the zones are looked for last.
                if (dodged == null) {
                    dodged = p.getRandom().nextFloat() < PowerValues.COLOSSUS_DODGE * n && !inWarningZone(p) && step(p, shot);
                    rolls.put(p.getUUID(), dodged);
                } else if (dodged && inWarningZone(p)) {
                    return;
                }
                if (!dodged) return;
                e.setCanceled(true);
                // A homing bullet (a shulker's, the Ender Colossus's, whose own impact handler a cancel here skips) would
                // turn back for the wearer: it bursts instead.
                if (shot instanceof ShulkerBullet) {
                    shot.playSound(SoundEvents.SHULKER_BULLET_HIT, 1f, 1f);
                    p.serverLevel().sendParticles(ParticleTypes.REVERSE_PORTAL, shot.getX(), shot.getY(), shot.getZ(), 5, 0.1, 0.1, 0.1, 0.08);
                    shot.discard();
                }
            }
        });
        out.put(PowerId.ASTRAL_SERAPH_ARMOR, new SocketPower() {
            @Override
            public void fall(ServerPlayer p, LivingFallEvent e, int n) {
                if (p.hasEffect(GroundedEffect.GROUNDED)) return; // decision B.13: Grounded's landing keeps its damage
                e.setDamageMultiplier(e.getDamageMultiplier() * Math.max(0, 1 - PowerValues.SERAPH_FALL * n));
            }
        });
        out.put(PowerId.NEBULA_LEVIATHAN_ARMOR, new SocketPower() {
            @Override
            public boolean invulnerableTo(ServerPlayer p, DamageSource source, int n) {
                if (!dodgeable(p, source)) return false;
                if (inCooldown(p, source) && !answered(p, source) && !triesAgain(p, source.getEntity())) return false;
                return dodges(p, source, n);
            }

            @Override
            public boolean dodgesInCooldown(ServerPlayer p, DamageSource source, int n) {
                return dodgeable(p, source) && dodges(p, source, n);
            }
        });
        out.put(PowerId.SUN_HERALD_ARMOR, new SocketPower() {
            @Override
            public void tick(ServerPlayer p, int n) {
                if (daylight(p)) heal(p, HERALD_HEALED, PowerValues.HERALD_HEAL_EVERY, PowerValues.HERALD_HEAL * n);
            }
        });
        out.put(PowerId.FIRST_ASCENDANT_ARMOR, new SocketPower() {
            @Override
            public float ward(ServerPlayer p, DamageSource source, int n) {
                return PowerValues.ASCENDANT_WARD * n;
            }
        });
        return out;
    }

    /**
     * The Nebula's answer to a blow that would land (one it may dodge at all, {@link #dodgeable}), {@code n} copies counted: the
     * one it has given this tick, else a roll, else the dodge of the same attacker's last blow ({@link #triesAgain}); never
     * against what was announced (B.15, B.24: looked for last, only for a blow that would miss). A new dodge is kept
     * ({@link #DODGED}) and shows its mist. The one roll for a blow outside the hurt cooldown and for a stronger one in it.
     */
    private static boolean dodges(ServerPlayer p, DamageSource source, int n) {
        Entity attacker = source.getEntity();
        Map<DamageSource, Boolean> rolls = NEBULA_ROLLS.computeIfAbsent(p.getUUID(), id -> new IdentityHashMap<>());
        Boolean answered = rolls.get(source);
        if (answered != null) return answered;
        boolean again = triesAgain(p, attacker);
        boolean dodged = (again || p.getRandom().nextFloat() < PowerValues.NEBULA_DODGE * n) && !announced(p, attacker);
        rolls.put(source, dodged);
        if (dodged && !again) {
            DODGED.computeIfAbsent(p.getUUID(), id -> new HashMap<>()).put(attacker.getId(), new Dodged(run(attacker), p.level().getGameTime()));
            mist(p);
        }
        return dodged;
    }

    /** Whether the Nebula has answered for this very hit this tick. */
    private static boolean answered(ServerPlayer p, DamageSource source) {
        Map<DamageSource, Boolean> rolls = NEBULA_ROLLS.get(p.getUUID());
        return rolls != null && rolls.containsKey(source);
    }

    /**
     * Whether an attacker's blow is the one the wearer dodged, tried again: a boss's move that marks its target only once
     * its strike landed reads a dodged blow as swallowed and strikes again on its next ticks, and a slime strikes on every
     * tick it touches. One dodge counts for them all: the same attacker's (a boss's of the same attack run) for
     * {@link #DODGE_HOLDS} ticks. Drops the wearer's older ones, and one from later than now (a clock set back), as
     * PlayerStamps counts such a stamp as none.
     */
    private static boolean triesAgain(ServerPlayer p, Entity attacker) {
        Map<Integer, Dodged> dodged = DODGED.get(p.getUUID());
        if (dodged == null) return false;
        long now = p.level().getGameTime();
        dodged.values().removeIf(d -> now < d.at() || now - d.at() >= DODGE_HOLDS);
        Dodged last = dodged.get(attacker.getId());
        return last != null && last.run() == run(attacker);
    }

    /** A boss's attack run ({@link CelestialBoss#attackRun}), 0 for any other attacker. */
    private static int run(Entity attacker) {
        return attacker instanceof CelestialBoss b ? b.attackRun() : 0;
    }

    /**
     * Whether a blow comes in the wearer's hurt cooldown (vanilla's own check in LivingEntity.hurt), which swallows it unless it
     * is stronger than the hit it holds. Its amount is not known when {@code isInvulnerableTo} is asked, so nothing is rolled
     * there (ruling B.24): a blow that never lands leaves nothing to dodge. A stronger one, which lands for the difference,
     * gets its roll once its amount is known (ruling B.28, {@link SocketPower#dodgesInCooldown}).
     */
    private static boolean inCooldown(ServerPlayer p, DamageSource src) {
        return p.invulnerableTime > AscendantAbilities.HURT_COOLDOWN && !src.is(DamageTypeTags.BYPASSES_COOLDOWN);
    }

    /** Whether the blow was announced: the wearer stands in a warning zone, or the boss says so of the blow (its chains' yank). */
    private static boolean announced(ServerPlayer p, Entity attacker) {
        return attacker instanceof CelestialBoss b && b.announced(p) || inWarningZone(p);
    }

    /**
     * The living attacker of a blow that landed (it dealt the hit itself: no projectile's shooter), or null; never the
     * wearer. A boss's hazard ({@link BossHazardDamage}) names its boss but is no blow of it, and a hit a shield blocked
     * whole did not land; one the wearer's absorption took did, as for vanilla's Thorns.
     */
    private static @Nullable LivingEntity attacker(ServerPlayer p, LivingDamageEvent.Post e) {
        DamageSource src = e.getSource();
        if (src.is(BossHazardDamage.TYPE)) return null;
        if (e.getNewDamage() <= 0 && e.getReduction(DamageContainer.Reduction.ABSORPTION) <= 0) return null;
        return src.getEntity() instanceof LivingEntity a && a != p && src.getDirectEntity() == a && a.isAlive() ? a : null;
    }

    /** Heals a hurt wearer {@code amount} at most every {@code every} ticks; an unhurt one keeps its turn. */
    private static void heal(ServerPlayer p, PlayerStamps last, int every, float amount) {
        if (!p.isHurt()) return;
        long now = p.level().getGameTime();
        if (!last.ready(p, now, every)) return;
        last.stamp(p, now);
        p.heal(amount);
    }

    /**
     * Daylight under the open sky (the Sun Herald's power): a dimension with a sky and a day (no fixed time), the clock's day
     * (outside Stars.nightSky's hours), nothing over the wearer's head (the Stellar set's open sky).
     */
    public static boolean daylight(ServerPlayer p) {
        ServerLevel level = p.serverLevel();
        return level.dimensionType().hasSkyLight() && !level.dimensionType().hasFixedTime() && !Stars.nightSky(level)
                && level.canSeeSky(p.blockPosition().above());
    }

    /**
     * A blow the Nebula's mist may dodge (decision B.15): a melee hit of a living attacker ({@code mob_attack}, its
     * no-aggro form, a player's attack) with the attacker as its direct entity, so a boss's blows too (CelestialBoss.strike);
     * never a boss's hazard (CelestialBoss.strikeHazard), a projectile (the Colossus's dodge) or magic. The fixed costs
     * never reach a dodge: the dispatch asks no part for damage that bypasses effects or invulnerability. The roll hangs on
     * vanilla's question {@code isInvulnerableTo}, so another mod that asks it for such a source outside a hit rolls, and
     * may see a dodge, too.
     */
    public static boolean dodgeable(ServerPlayer p, DamageSource src) {
        if (src.is(BossHazardDamage.TYPE) || src.is(DamageTypeTags.IS_PROJECTILE)) return false;
        if (!src.is(DamageTypes.MOB_ATTACK) && !src.is(DamageTypes.MOB_ATTACK_NO_AGGRO) && !src.is(DamageTypes.PLAYER_ATTACK)) return false;
        return src.getEntity() instanceof LivingEntity a && a != p && src.getDirectEntity() == a;
    }

    /** {@link #inWarningZone(ServerPlayer, Vec3)} where the wearer stands. */
    public static boolean inWarningZone(ServerPlayer p) {
        return inWarningZone(p, p.position());
    }

    /**
     * Whether {@code at} lies in a warning zone this tick, where no dodge works and none steps to (decision B.15, the
     * coordinator's rulings): a zone shown now (any boss's, an arena's), or a boss's zone whose impact has come, until its
     * attack's recovery begins (or the attack ends) and {@link #ZONE_GRACE} ticks more: a zone discards itself on its
     * impact tick, before all it announced has struck (CelestialBoss.zoneCovers keeps the record). By its outline alone,
     * at any height, as some blows strike a zone's whole column. So a dodge never works against what a zone announced; now
     * and then one is refused that nothing announced (a blow high over a zone, a sweep's part already passed): the safe
     * side. A blow or a projectile nothing announced may still be dodged. Both scans reach Telegraph.MAX_REACH (a zone's
     * farthest edge from its origin; a boss's zones lie in its arena); a dodge asks only once its roll came up.
     */
    public static boolean inWarningZone(ServerPlayer p, Vec3 at) {
        AABB reach = new AABB(at, at).inflate(Telegraph.MAX_REACH);
        for (WarningZone z : p.level().getEntitiesOfClass(WarningZone.class, reach)) {
            if (z.telegraph().containsFlat(at)) return true;
        }
        for (CelestialBoss b : p.level().getEntitiesOfClass(CelestialBoss.class, reach)) {
            if (b.zoneCovers(at, ZONE_GRACE)) return true;
        }
        return false;
    }

    /** The mist's pool of nebula gas round the wearer's feet, in blocks. */
    private static final double MIST_POOL_RADIUS = 1.4;
    /** The glowing spot the Colossus's step leaves where the wearer stood, in blocks. */
    private static final double STEP_SPOT_RADIUS = 0.7;

    /**
     * The Nebula's mist, in the Leviathan's colour: a pool of glowing nebula gas round the wearer's feet, a haze the blow
     * passed through (filled, as the Leviathan's own pools: no ring, so it never reads as a landing's or a shockwave's
     * ring; no shell round the body, which would read as a shield). Star dust was too thin at this size to show (a few
     * motes in a body's volume).
     */
    private static void mist(ServerPlayer p) {
        Vec3 at = p.position();
        PlayerFx.send(p, Fx2.pool(at.add(0, 0.05, 0), MIST_POOL_RADIUS, MIST_TICKS).material(Fx2.Material.NEBULA)
                .color(PowerId.NEBULA_LEVIATHAN_ARMOR.color()));
        p.serverLevel().playSound(null, p.blockPosition(), SoundEvents.ILLUSIONER_MIRROR_MOVE, SoundSource.PLAYERS, 0.8f, 1.4f);
    }

    /**
     * A short step sideways, across the projectile's flight, to a safe spot (one side, else the other): whether it stepped.
     * Never for a rider, a mount carrying a passenger, a sleeper or a glider (near the ground it would be set down on it
     * and stopped): no dodge then.
     */
    private static boolean step(ServerPlayer p, Projectile shot) {
        if (p.isPassenger() || p.isVehicle() || p.isSleeping() || p.isFallFlying()) return false; // a rider's vehicle would put it back
        Vec3 flight = shot.getDeltaMovement();
        Vec3 side = new Vec3(-flight.z, 0, flight.x);
        if (side.lengthSqr() < 1e-6) side = Vec3.directionFromRotation(0, p.getYRot() + 90); // straight down: the wearer's side
        side = side.normalize();
        if (p.getRandom().nextBoolean()) side = side.reverse();
        Vec3 from = p.position();
        for (Vec3 dir : List.of(side, side.reverse())) {
            if (stepTo(p, from, from.add(dir.scale(DODGE_STEP)))) {
                stepLook(p, from, p.position());
                return true;
            }
        }
        return false;
    }

    /**
     * Steps to {@code to} (at the height of {@code from}) if it is safe: inside the world border, safe ground there
     * (SafePush.safeGround: no void, lava, fire or magma), the way there free for the body and a spot to stand on at its end
     * ({@link #landing}), nothing that hurts and no liquid at that spot ({@link #harmless}), in no warning zone. The look of
     * vanilla's random teleport goes with it (its particles). Everything is asked first, so a refused side never moves the
     * wearer (a teleport there and back would stop the client's movement).
     */
    private static boolean stepTo(ServerPlayer p, Vec3 from, Vec3 to) {
        ServerLevel level = p.serverLevel();
        if (!level.getWorldBorder().isWithinBounds(to.x, to.z) || !SafePush.safeGround(level, to.x, to.z, from.y)) return false;
        Vec3 spot = landing(p, to.subtract(from));
        if (spot == null || !harmless(p, spot) || inWarningZone(p, spot)) return false;
        p.teleportTo(spot.x, spot.y, spot.z);
        level.broadcastEntityEvent(p, EntityEvent.TELEPORT);
        return true;
    }

    /** How far under the feet ground still carries the wearer, in blocks: what lies in it is touched too ({@link #harmless}). */
    private static final double CARRIED = 0.05;

    /**
     * Where a step {@code way} (level) of the wearer comes down (ruling B.27), or null where it can't go: level, if its body
     * gets there and something carries it; over what is low in its way (a carpet, snow, a slab) raised by as little as it
     * takes ({@link #rise}); and only from where nothing carries it down to the first thing that does, at most
     * SafePush.GROUND_DROP blocks under the block its feet are in. Found with the body itself, as it would really fall:
     * a floor lower than a full block (bottom slabs, closed trapdoors, soul sand, a dirt path) lies in the feet's own block,
     * where a search from the block below, as vanilla's random teleport makes it, misses it and goes on into the room under
     * it. SafePush.safeGround alone does not tell either: it looks from two blocks over the feet and takes the first ground
     * it meets, which for a push is the wall it runs into, but for a step under a low ceiling (a tunnel's, leaves) the
     * ceiling, with fire or a drop below it.
     */
    private static @Nullable Vec3 landing(ServerPlayer p, Vec3 way) {
        double up = rise(p, way);
        if (Double.isNaN(up)) return null;
        double reach = up + p.getY() - Mth.floor(p.getY()) + SafePush.GROUND_DROP;
        AABB over = p.getBoundingBox().move(way.x, up, way.z);
        double down = -Entity.collideBoundingBox(p, new Vec3(0, -reach - CARRIED, 0), over, p.level(), List.of()).y;
        return down > reach + 1e-6 ? null : p.position().add(way.x, up - down, way.z);
    }

    /**
     * How far the wearer's body must be raised to get through a level step {@code way}: 0 if it is free ({@link #wayFree}); else
     * the lowest top of a block in it, at most the wearer's own step height, over which it is; NaN if none is (a wall, a
     * fence, no room under a ceiling, an entity in the way).
     */
    private static double rise(ServerPlayer p, Vec3 way) {
        if (wayFree(p, way, 0)) return 0;
        AABB body = p.getBoundingBox();
        TreeSet<Double> tops = new TreeSet<>();
        for (VoxelShape s : p.level().getBlockCollisions(p, body.minmax(body.move(way)))) {
            for (double y : s.getCoords(Direction.Axis.Y)) if (y > body.minY && y <= body.minY + p.maxUpStep()) tops.add(y - body.minY);
        }
        for (double up : tops) if (wayFree(p, way, up)) return up;
        return Double.NaN;
    }

    /**
     * Whether nothing collides with the wearer's body anywhere on a step {@code way}, raised by {@code up}: its box at every
     * half of its own width along it (raised, where it stands too), so no fence, wall or pane in between is stepped through
     * (they stand under the eyes).
     */
    private static boolean wayFree(ServerPlayer p, Vec3 way, double up) {
        int parts = Mth.ceil(way.length() / (p.getBbWidth() / 2));
        for (int i = up > 0 ? 0 : 1; i <= parts; i++) {
            if (!p.level().noCollision(p, p.getBoundingBox().move(way.scale((double) i / parts).add(0, up, 0)))) return false;
        }
        return true;
    }

    /**
     * Whether the wearer may stand at {@code spot}: room for its body (no entity there either), no liquid, and neither the
     * ground under it nor any block it touches is one of {@link #UNSAFE_STEP}.
     */
    private static boolean harmless(ServerPlayer p, Vec3 spot) {
        ServerLevel level = p.serverLevel();
        AABB there = p.getBoundingBox().move(spot.subtract(p.position()));
        return level.noCollision(p, there) && !level.containsAnyLiquid(there)
                && BlockPos.betweenClosedStream(there.expandTowards(0, -CARRIED, 0).deflate(1e-7)).noneMatch(at -> SafePush.unsafe(level, at, UNSAFE_STEP));
    }

    /**
     * The step's look, in the Colossus's colour: a crackling arc from where the wearer stood to where it stands, at chest
     * height, and a spot of light on the ground it left (vanilla's teleport particles trail between the two, the entity
     * event's of a random teleport); an Enderman's teleport.
     */
    private static void stepLook(ServerPlayer p, Vec3 from, Vec3 to) {
        int color = PowerId.ENDER_COLOSSUS_ARMOR.color();
        double chest = p.getBbHeight() * 0.55;
        PlayerFx.send(p, Fx2.arc(from.add(0, chest, 0), to.add(0, chest, 0), STEP_TICKS).color(color));
        PlayerFx.send(p, Fx2.pool(from.add(0, 0.03, 0), STEP_SPOT_RADIUS, STEP_TICKS).material(Fx2.Material.LIGHT).color(color));
        p.serverLevel().playSound(null, from.x, from.y, from.z, SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.8f, 1.3f);
    }
}

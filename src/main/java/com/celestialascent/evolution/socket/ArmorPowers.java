package com.celestialascent.evolution.socket;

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
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ShulkerBullet;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import org.jetbrains.annotations.Nullable;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * The boss powers a splitter gives in an armour piece's socket (spec §4.2; decisions F, B.4-B.6, B.12, B.13, B.15): each
 * acts from every worn piece, its copies counted over the whole build (at most Build.MAX_COPIES) and every value times
 * that count (decision B.5). The Storm Titan's speed, the Void Sovereign's health and the First Ascendant's health and
 * speed are the table's player modifiers (PowerId.playerModifiers, answer Q1), so the Storm and the Void have no entry
 * here. A power never slows a boss; fire may burn one (spec §4.3). A dodge (the Nebula's, the Colossus's) is rolled once
 * per hit and never lets a boss hazard or a fixed cost miss (decision B.15).
 */
public final class ArmorPowers {
    private ArmorPowers() {}

    /** How far the Ender Colossus's dodge steps its wearer sideways, in blocks. */
    public static final double DODGE_STEP = 2;
    /** The Nebula's mist and the Colossus's step: how long each look lasts, in ticks (PlayerFx.MAX_LIFE at most). */
    public static final int MIST_TICKS = 16, STEP_TICKS = 12;
    /** How long after a boss zone's impact its area still bars a dodge, in ticks (its delayed hits land after it is gone). */
    public static final int ZONE_GRACE = 2;

    /** Each wearer's last heal by the Tide Titan's and by the Sun Herald's power. */
    private static final PlayerStamps TIDE_HEALED = new PlayerStamps(), HERALD_HEALED = new PlayerStamps();

    /** A wearer's last Nebula roll: the hit's source and tick, and the answer (vanilla asks invulnerableTo more than once a hit). */
    private record Roll(DamageSource source, long tick, boolean dodged) {}

    private static final Map<UUID, Roll> NEBULA_ROLLS = new HashMap<>();

    /**
     * On a projectile: each wearer it reached and whether that wearer dodged it. A dodged projectile flies on and may reach
     * the same wearer again on its next tick, which keeps the answer (decision F: per projectile). It goes with the
     * projectile; never saved.
     */
    private static final Supplier<AttachmentType<Map<UUID, Boolean>>> DODGES = CAReg.ATTACHMENTS.register("colossus_dodges",
            () -> AttachmentType.<Map<UUID, Boolean>>builder(() -> new HashMap<>()).build());

    static {
        Build.onForget(NEBULA_ROLLS::remove);
    }

    /** The armour powers that have hooks. */
    public static Map<PowerId, SocketPower> powers() {
        EnumMap<PowerId, SocketPower> out = new EnumMap<>(PowerId.class);
        out.put(PowerId.FROST_TITAN_ARMOR, new SocketPower() {
            @Override
            public void postDamage(ServerPlayer p, LivingDamageEvent.Post e, int n) {
                LivingEntity a = attacker(p, e.getSource());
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
                LivingEntity a = attacker(p, e.getSource());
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
                if (e.isCanceled() || shot.getOwner() == p || inWarningZone(p)) return; // never in a warning zone (B.15)
                Map<UUID, Boolean> rolls = shot.getData(DODGES);
                Boolean dodged = rolls.get(p.getUUID());
                if (dodged == null) {
                    dodged = p.getRandom().nextFloat() < PowerValues.COLOSSUS_DODGE * n && step(p, shot);
                    rolls.put(p.getUUID(), dodged);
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
                long now = p.level().getGameTime();
                Roll last = NEBULA_ROLLS.get(p.getUUID());
                if (last != null && last.source() == source && last.tick() == now) return last.dodged();
                // never in a warning zone (B.15); asked once a hit, the answer kept with the roll
                boolean dodged = !inWarningZone(p) && p.getRandom().nextFloat() < PowerValues.NEBULA_DODGE * n;
                NEBULA_ROLLS.put(p.getUUID(), new Roll(source, now, dodged));
                if (dodged) mist(p);
                return dodged;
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

    /** The living attacker of a blow (it dealt the hit itself: no projectile's shooter), or null; never the wearer. */
    private static @Nullable LivingEntity attacker(ServerPlayer p, DamageSource src) {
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
     * never reach a dodge: the dispatch asks no part for damage that bypasses effects or invulnerability.
     */
    public static boolean dodgeable(ServerPlayer p, DamageSource src) {
        if (src.is(BossHazardDamage.TYPE) || src.is(DamageTypeTags.IS_PROJECTILE)) return false;
        if (!src.is(DamageTypes.MOB_ATTACK) && !src.is(DamageTypes.MOB_ATTACK_NO_AGGRO) && !src.is(DamageTypes.PLAYER_ATTACK)) return false;
        return src.getEntity() instanceof LivingEntity a && a != p && src.getDirectEntity() == a;
    }

    /**
     * Whether the wearer stands in a warning zone this tick, where no dodge works (decision B.15, the coordinator's ruling):
     * a zone shown now whose area covers it (any boss's, an arena's), or a boss's zone whose impact came at most
     * {@link #ZONE_GRACE} ticks ago (a zone discards itself on its impact tick, before the delayed hits it announced land:
     * CelestialBoss.zoneCovers keeps the record). A blow or a projectile nothing announced may still be dodged. Both scans
     * reach Telegraph.MAX_REACH (a zone's farthest edge from its origin; a boss's zones lie in its arena); the Nebula asks
     * once a hit (its roll's memo keeps the answer).
     */
    public static boolean inWarningZone(ServerPlayer p) {
        Vec3 at = p.position();
        for (WarningZone z : p.level().getEntitiesOfClass(WarningZone.class, p.getBoundingBox().inflate(Telegraph.MAX_REACH))) {
            if (z.telegraph().contains(at)) return true;
        }
        for (CelestialBoss b : p.level().getEntitiesOfClass(CelestialBoss.class, p.getBoundingBox().inflate(Telegraph.MAX_REACH))) {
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
     * Never for a rider, a mount carrying a passenger or a sleeper (no dodge then); a glider finds no safe ground below.
     */
    private static boolean step(ServerPlayer p, Projectile shot) {
        if (p.isPassenger() || p.isVehicle() || p.isSleeping()) return false; // a rider's vehicle would put it back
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
     * Steps to {@code to} if it is safe: inside the world border, safe ground there (SafePush.safeGround: no void, lava,
     * fire or magma), nothing between the eyes' heights, then vanilla's random teleport (ground below, no collision, no
     * liquid; else it stays where it was).
     */
    private static boolean stepTo(ServerPlayer p, Vec3 from, Vec3 to) {
        ServerLevel level = p.serverLevel();
        if (!level.getWorldBorder().isWithinBounds(to.x, to.z) || !SafePush.safeGround(level, to.x, to.z, from.y)) return false;
        Vec3 eye = new Vec3(0, p.getEyeHeight(), 0);
        if (level.clip(new ClipContext(from.add(eye), to.add(eye), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p)).getType()
                != HitResult.Type.MISS) return false;
        return p.randomTeleport(to.x, from.y, to.z, true);
    }

    /**
     * The step's look, in the Colossus's colour: a crackling arc from where the wearer stood to where it stands, at chest
     * height, and a spot of light on the ground it left (vanilla's teleport particles trail between the two, the random
     * teleport's own); an Enderman's teleport.
     */
    private static void stepLook(ServerPlayer p, Vec3 from, Vec3 to) {
        int color = PowerId.ENDER_COLOSSUS_ARMOR.color();
        double chest = p.getBbHeight() * 0.55;
        PlayerFx.send(p, Fx2.arc(from.add(0, chest, 0), to.add(0, chest, 0), STEP_TICKS).color(color));
        PlayerFx.send(p, Fx2.pool(from.add(0, 0.03, 0), STEP_SPOT_RADIUS, STEP_TICKS).material(Fx2.Material.LIGHT).color(color));
        p.serverLevel().playSound(null, from.x, from.y, from.z, SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.8f, 1.3f);
    }
}

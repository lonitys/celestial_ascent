package com.celestialascent.boss;

import com.celestialascent.CelestialAscent;
import com.celestialascent.core.Fx;
import com.celestialascent.core.Scheduler;
import com.celestialascent.effects.GroundedEffect;
import com.celestialascent.weapons.ranged.Shot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.AbstractHurtingProjectile;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ThrowableProjectile;
import net.minecraft.world.entity.projectile.ThrownEnderpearl;
import net.minecraft.world.entity.projectile.ThrownTrident;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/**
 * AI rules (spec 1.8): how a boss answers a fight played around its moveset. One per boss ({@link CelestialBoss#ai()}),
 * run from the boss's AI step after its scene and stagger guards, so nothing here runs during a scene or while the boss
 * is exhausted. The rules look every {@link #CHECK_EVERY} ticks, follow the boss's current target (a new target starts
 * every timer afresh) and never react to a target in creative or spectator mode.
 * <ul>
 * <li><b>Ranged cheese:</b> at least {@link #RANGED_SHARE} of the damage the boss took in the last {@link #WINDOW}
 *     ticks came from projectiles (at least {@link #RANGED_MIN_HITS} of them), and the target is more than
 *     {@link #RANGED_DISTANCE} blocks away. The boss starts its gap closer ({@link BossAttack#gapCloser()}) if it could
 *     start now; otherwise it raises its projectile ward ({@link #raiseWard}) for {@link #WARD_TICKS} ticks, which
 *     reflects projectiles back at the shooter, at most once per {@link #WARD_COOLDOWN} ticks after the last one. Either
 *     answer forgets the damage seen so far, so the next one needs fresh evidence.</li>
 * <li><b>Flying target:</b> the target glides with an elytra or flies ({@code abilities.flying}), or has been more than
 *     {@link #FLY_HEIGHT} blocks above the ground for {@link #HIGH_TICKS} ticks (not while it levitates: a boss's own
 *     attacks, like the Ender Colossus's shulker barrage, lift players). A ground boss answers with its anti-air
 *     move ({@link BossAttack#antiAir()}), whose hit calls {@link #groundTarget}; a boss without one in the stage its
 *     lists come from ({@link CelestialBoss#attackPhase()}) uses the framework's {@link #GROUNDING_PULSE}. Flying
 *     bosses ({@code canFlyToTarget}) skip this rule: they chase.</li>
 * <li><b>Hiding:</b> no line of sight to a target within {@link #HIDDEN_RANGE} blocks for {@link #HIDDEN_TICKS} ticks
 *     calls the boss's {@link CelestialBoss#onTargetHidden} (by default it teleports next to the target; bosses may
 *     {@link #breakCover} instead) once the boss is free, if the target is still hidden then.</li>
 * </ul>
 * An answer a rule asks for never cuts the running attack short (an ultimate's windup must not be cancelled by arrows):
 * it waits, and comes as soon as the boss is free, before anything else. The rule looks again on each check, so a
 * request that no longer applies (the target landed, came close, came into sight) is dropped. Only the ward rises at
 * once: it is no attack.
 *
 * <p>Allies ({@link CelestialBoss#isAlly}: the boss, its minions and the projectiles they own) are no evidence: their
 * damage counts neither for the ranged rule nor for poise (a minion's never reaches the boss at all), and the ward does
 * not reflect their projectiles.
 */
@EventBusSubscriber(modid = CelestialAscent.MODID)
public final class BossAi {
    /** The rules look this often (AI ticks); their timers count in these steps. */
    public static final int CHECK_EVERY = 10;
    /** Ticks of damage the ranged rule looks back on (10 s). */
    public static final int WINDOW = 200;
    /** Share of that damage from projectiles that counts as ranged cheese. */
    public static final float RANGED_SHARE = 0.7f;
    /** Projectile hits in the window it takes at least, so one stray arrow is no cheese. */
    public static final int RANGED_MIN_HITS = 2;
    /** The target must be farther than this (blocks) for the ranged rule. */
    public static final double RANGED_DISTANCE = 12;
    /** Ticks the projectile ward lasts (3 s). */
    public static final int WARD_TICKS = 60;
    /** Ticks after a ward drops before the next one can rise (10 s): it is never permanent. */
    public static final int WARD_COOLDOWN = 200;
    /** Blocks above the ground a target may stay for a while. */
    public static final double FLY_HEIGHT = 6;
    /** How far down (blocks) {@link #heightAboveGround} looks for the ground. */
    static final int GROUND_SCAN = 16;
    /** Ticks a target more than {@link #FLY_HEIGHT} above the ground may stay there (3 s). */
    public static final int HIGH_TICKS = 60;
    /** Ticks of {@link GroundedEffect} an anti-air hit gives (5 s). */
    public static final int GROUNDED_TICKS = 100;
    /** An anti-air hit pulls its target down at this speed (blocks per tick), and this fast toward the boss. */
    public static final double PULL_DOWN = 1.4, PULL_IN = 0.5;
    /**
     * Blocks around a grounded flier where {@link #groundTarget} looks for safe ground to bring it down on, when its pull
     * would bring it down in lava or the void.
     */
    public static final int RESCUE_RADIUS = 12;
    /** The fastest such a flier is steered toward that ground (blocks per tick): with Slow Falling, about 13 blocks. */
    public static final double RESCUE_SPEED = 1.2;
    /**
     * Ticks of Slow Falling (and Grounded) such a flier gets when no safe ground is in reach (5 s). Grounded renews both
     * while it is still in the air ({@link GroundedEffect}), and takes the Slow Falling away as it lands.
     */
    public static final int RESCUE_SLOW_FALLING = 100;
    /** Ticks of Slow Falling such a flier gets on top of the descent its steer was fitted to (2 s). */
    public static final int RESCUE_MARGIN = 40;
    /** Ticks without line of sight to the target before the hiding rule answers (4 s). */
    public static final int HIDDEN_TICKS = 80;
    /** The hiding rule watches targets within this many blocks. */
    public static final double HIDDEN_RANGE = 24;
    /** {@link #breakCover} opens at most this many blocks. */
    public static final int COVER_MAX_BLOCKS = 12;
    /** The fallback pulse's warning before it lands (ticks), its cooldown and its reach (blocks). */
    public static final int PULSE_WINDUP = 15, PULSE_COOLDOWN = 160;
    public static final double PULSE_RANGE = 40;
    /** Entity event: a projectile bounced off the ward (the client's shell flashes). */
    static final byte WARD_HIT_EVENT = 101;
    /**
     * A reflected trident's thrower, kept on the trident so its loyalty brings it back to them, not to the boss, once it
     * has hit something.
     */
    private static final String THROWER = CelestialAscent.MODID + ":reflected_thrower";

    /**
     * The framework's anti-air move, for ground bosses whose moveset has no {@link BossAttack#antiAir()} attack in their
     * current phase yet (each boss gets its own later). A short warning (a rising hum, and an action-bar hint for the
     * target), then an accent-coloured tether from the boss to the target ({@link Fx#bolt}, no particles) that grounds it
     * and pulls it down ({@link #groundTarget}). It needs line of sight and reach ({@link #PULSE_RANGE}) when it lands. Not part of
     * any moveset: only the flying rule starts it. It plays "attack.grounding_pulse", else the boss's "phase".
     */
    public static final BossAttack GROUNDING_PULSE = BossAttack.of("grounding_pulse").windup(PULSE_WINDUP).active(1).recovery(10)
            .cooldown(PULSE_COOLDOWN).antiAir()
            .onStart((b, t, i) -> {
                b.playSound(SoundEvents.BEACON_POWER_SELECT, 2.5f, 1.7f);
                // The warning goes to the one it is aimed at, not to everyone on the ground.
                if (t instanceof Player p) {
                    p.displayClientMessage(Component.translatable("message.celestialascent.hint.grounding_pulse").withColor(b.stageColor()), true);
                }
            })
            .onImpact((b, t, i) -> pulse(b, t));

    static {
        GROUNDING_PULSE.validate();
    }

    private final CelestialBoss boss;
    /** Damage taken per game tick, projectile and other, a ring over the last {@link #WINDOW} ticks (slot gameTime % window). */
    private final float[] projectileDamage = new float[WINDOW], otherDamage = new float[WINDOW];
    private final int[] projectileHits = new int[WINDOW];
    /** Game time each slot holds; a slot from an older round of the ring counts as empty. */
    private final long[] slotTime = new long[WINDOW];
    private int checkTimer;
    /** Ticks the target has been in the air (flying rule) and out of sight (hiding rule), in steps of {@link #CHECK_EVERY}. */
    private int airTicks, hiddenTicks;
    private int wardTicks, wardCooldown;
    /** The target the timers belong to. */
    private UUID targetId;
    /** The attack a rule asked for, waiting for the running attack to end; null when none. */
    private BossAttack pending;
    /** How often the hiding rule has called the boss's hook (GameTest hook). */
    private int hiddenAnswers;
    /** The hiding rule's answer waits for the running attack to end. */
    private boolean hideRequested;

    BossAi(CelestialBoss boss) {
        this.boss = boss;
        forgetDamage();
    }

    // ---- damage record -------------------------------------------------------------------------

    /**
     * Records health the boss lost for the ranged rule: from a projectile ({@code src.getDirectEntity()}), or from any
     * other attacker. Damage without an attacker (lava, fire, a fall) and an ally's ({@link CelestialBoss#isAlly}: its
     * own reflected arrow; its minions' never get this far) count for nothing.
     */
    void recordDamage(DamageSource src, float lost) {
        if (lost <= 0) return;
        boolean projectile = src.getDirectEntity() instanceof Projectile;
        Entity attacker = src.getEntity();
        if ((!projectile && attacker == null) || (attacker != null && boss.isAlly(attacker))) return;
        long now = boss.level().getGameTime();
        int slot = (int) Math.floorMod(now, (long) WINDOW);
        if (slotTime[slot] != now) {
            slotTime[slot] = now;
            projectileDamage[slot] = 0;
            otherDamage[slot] = 0;
            projectileHits[slot] = 0;
        }
        if (projectile) {
            projectileDamage[slot] += lost;
            projectileHits[slot]++;
        } else {
            otherDamage[slot] += lost;
        }
    }

    /** Share (0 to 1) of the damage taken in the last {@link #WINDOW} ticks that came from projectiles; 0 without any. */
    public float projectileShare() {
        long now = boss.level().getGameTime();
        float projectile = 0, all = 0;
        for (int i = 0; i < WINDOW; i++) {
            if (now - slotTime[i] >= WINDOW) continue;
            projectile += projectileDamage[i];
            all += projectileDamage[i] + otherDamage[i];
        }
        return all <= 0 ? 0 : projectile / all;
    }

    /** Projectile hits that hurt the boss in the last {@link #WINDOW} ticks. */
    public int projectileHits() {
        long now = boss.level().getGameTime();
        int n = 0;
        for (int i = 0; i < WINDOW; i++) {
            if (now - slotTime[i] < WINDOW) n += projectileHits[i];
        }
        return n;
    }

    private void forgetDamage() {
        Arrays.fill(slotTime, Long.MIN_VALUE / 2);
    }

    // ---- the rules -----------------------------------------------------------------------------

    /**
     * One AI tick, after the boss's scene and stagger guards: the ward's time and cooldown, and every
     * {@link #CHECK_EVERY} ticks the rules against the current target.
     */
    void tick(@Nullable LivingEntity target) {
        if (wardTicks > 0 && --wardTicks == 0) endWard();
        else if (wardCooldown > 0) wardCooldown--;
        if (target == null || ignored(target)) {
            forgetTarget();
            return;
        }
        if (!target.getUUID().equals(targetId)) {
            forgetTarget();
            targetId = target.getUUID();
        }
        if (++checkTimer < CHECK_EVERY) return;
        checkTimer = 0;
        pending = null; // asked afresh: a request that no longer applies goes
        checkFlying(target);
        checkRanged(target);
        checkHidden(target);
    }

    /** No target, or a new one: every timer starts afresh, and a waiting request goes. */
    private void forgetTarget() {
        targetId = null;
        airTicks = 0;
        hiddenTicks = 0;
        pending = null;
        hideRequested = false;
    }

    /** Creative and spectator players: no rule ever reacts to them. */
    static boolean ignored(LivingEntity t) {
        return t instanceof Player p && (p.isCreative() || p.isSpectator());
    }

    private void checkRanged(LivingEntity t) {
        if (projectileHits() < RANGED_MIN_HITS || projectileShare() < RANGED_SHARE || boss.distanceTo(t) <= RANGED_DISTANCE) return;
        if (pending == null) {
            for (BossAttack a : boss.moveset()) {
                if (a.isGapCloser() && boss.canStart(a, t)) {
                    pending = a;
                    return;
                }
            }
        }
        if (raiseWard()) forgetDamage();
    }

    private void checkFlying(LivingEntity t) {
        if (boss.canFlyToTarget()) {
            airTicks = 0;
            return;
        }
        boolean flying = t.isFallFlying() || (t instanceof Player p && p.getAbilities().flying);
        // Height alone does not count while the target levitates (a boss's own attack may have lifted it).
        boolean airborne = flying || (!t.hasEffect(MobEffects.LEVITATION) && heightAboveGround(t) > FLY_HEIGHT);
        airTicks = airborne ? airTicks + CHECK_EVERY : 0;
        if (flying || airTicks >= HIGH_TICKS) pending = antiAirAttack(t);
    }

    /**
     * The boss's anti-air answer now: one of its own {@link BossAttack#antiAir()} attacks that could start; if it has
     * some for the stage its lists come from but none can start, none (it waits for one); without any for the stage its
     * lists come from, the {@link #GROUNDING_PULSE} when off cooldown.
     */
    @Nullable
    private BossAttack antiAirAttack(LivingEntity t) {
        boolean own = false;
        for (BossAttack a : boss.moveset()) {
            // the stage its lists come from: an anti-air move is a threat, so tier III draws the next stage's (B2a); the
            // same rule as canStart's (phaseFor), so a move counted here is one canStart may allow
            if (!a.isAntiAir() || !a.allowedIn(boss.phaseFor(a))) continue;
            own = true;
            if (boss.canStart(a, t)) return a;
        }
        if (own) return null;
        return boss.cooldownLeft(GROUNDING_PULSE) == 0 ? GROUNDING_PULSE : null;
    }

    /**
     * Counts the time the target is out of sight; once it reaches {@link #HIDDEN_TICKS}, the answer waits for the boss
     * to be free ({@link #startPending}). The timer stops there, so a waiting answer is never doubled; the target coming
     * into sight drops it.
     */
    private void checkHidden(LivingEntity t) {
        if (!hidden(t)) {
            hiddenTicks = 0;
            hideRequested = false;
            return;
        }
        if (hiddenTicks < HIDDEN_TICKS) hiddenTicks += CHECK_EVERY;
        if (hiddenTicks >= HIDDEN_TICKS) hideRequested = true;
    }

    /** Whether the target is within {@link #HIDDEN_RANGE} blocks and out of the boss's sight. */
    private boolean hidden(LivingEntity t) {
        return boss.distanceTo(t) <= HIDDEN_RANGE && !boss.hasLineOfSight(t);
    }

    /**
     * The boss is free (no attack runs): first the hiding rule's waiting answer, if the target is still hidden
     * ({@link CelestialBoss#onTargetHidden}; one that could not answer, e.g. found no spot to teleport to, leaves the
     * timer where it is, so the next check asks again), then the attack a rule asked for, if any and still off cooldown,
     * before the boss picks one of its own. True if an attack started (the hook's own included).
     */
    boolean startPending(LivingEntity target) {
        if (hideRequested) {
            hideRequested = false;
            if (hidden(target)) {
                hiddenAnswers++;
                if (boss.onTargetHidden(target)) hiddenTicks = 0;
                if (boss.currentAttack() != null) return true; // the hook started an attack of its own
            } else {
                hiddenTicks = 0;
            }
        }
        BossAttack a = pending;
        if (a == null) return false;
        pending = null;
        if (boss.cooldownLeft(a) > 0 || !boss.startAttackInternal(a, target)) return false;
        if (a.isGapCloser()) forgetDamage();
        if (a.isAntiAir()) airTicks = 0;
        return true;
    }

    /** A stagger or a scene begins: the ward drops, and a waiting request goes (the rules ask again afterwards). */
    void interrupt() {
        endWard();
        pending = null;
        hideRequested = false;
    }

    /** The boss teleported (next to its target): the hiding rule counts afresh. */
    void teleported() {
        hiddenTicks = 0;
    }

    /**
     * Height of an entity's feet above what it would land on: the top of the first block with a collision shape or
     * fluid in the column under it, at most {@link #GROUND_SCAN} blocks down (farther counts as infinitely high). 0 on
     * the ground, in water or lava, or on a ladder.
     */
    public static double heightAboveGround(LivingEntity t) {
        if (t.onGround() || t.isInWater() || t.isInLava() || t.onClimbable()) return 0;
        Level level = t.level();
        BlockPos.MutableBlockPos p = BlockPos.containing(t.getX(), t.getY(), t.getZ()).mutable();
        for (int i = 0; i <= GROUND_SCAN && p.getY() >= level.getMinBuildHeight(); i++, p.move(Direction.DOWN)) {
            BlockState s = level.getBlockState(p);
            double top = Double.NEGATIVE_INFINITY;
            VoxelShape shape = s.getCollisionShape(level, p);
            if (!shape.isEmpty()) top = p.getY() + shape.max(Direction.Axis.Y);
            if (!s.getFluidState().isEmpty()) top = Math.max(top, p.getY() + s.getFluidState().getHeight(level, p));
            if (top <= t.getY() + 1.0E-6 && top > Double.NEGATIVE_INFINITY) return t.getY() - top;
        }
        return Double.POSITIVE_INFINITY;
    }

    // ---- the projectile ward -------------------------------------------------------------------

    /**
     * Raises the projectile ward for {@link #WARD_TICKS} ticks: projectiles that hit the boss bounce back at the shooter,
     * now the boss's own ({@link #onImpact}), and the client draws a thin shell in the boss's accent colour. A stagger or
     * a scene takes it down at once. Refused (false) while it is up, during its {@link #WARD_COOLDOWN} after the last one,
     * on the client, and for a dead boss. Public as a GameTest and screenshot hook too.
     */
    public boolean raiseWard() {
        if (boss.isWarded() || wardCooldown > 0 || boss.level().isClientSide() || boss.isDeadOrDying()) return false;
        wardTicks = WARD_TICKS;
        boss.setWarded(true);
        boss.playSound(SoundEvents.BEACON_ACTIVATE, 2f, 1.8f);
        return true;
    }

    /** Takes the ward down (its time is up, a stagger, a scene); its cooldown starts. Nothing when it is not up. */
    void endWard() {
        wardTicks = 0;
        if (!boss.isWarded()) return;
        wardCooldown = WARD_COOLDOWN;
        boss.setWarded(false);
        boss.playSound(SoundEvents.BEACON_DEACTIVATE, 1.5f, 1.8f);
    }

    /** Ticks of the ward left, or 0. */
    public int wardTicksLeft() {
        return wardTicks;
    }

    /** Ticks until the ward can rise again, or 0. */
    public int wardCooldownLeft() {
        return wardCooldown;
    }

    /**
     * A projectile hits a warded boss: the impact is cancelled, the projectile flies back the way it came at the same
     * speed and belongs to the boss now, so it hurts the shooter as the boss's (an arrow without its bow: no Punch), and
     * its knockback, its explosion's too, is made safe ({@link BossKnockback}). Reflected: arrows and tridents, fireballs
     * and wind charges, thrown items (snowballs, potions). Not reflected: ender pearls (they would teleport the boss),
     * fishing hooks and anything else, nor an ally's projectiles ({@link CelestialBoss#isAlly}: its own, its minions'). A trident keeps
     * its thrower, so its loyalty brings it home once it has hit something; with its thrower offline or in another
     * dimension it gets no owner at all and lies where it landed (anyone may pick it up), instead of flying back to the
     * boss and hovering there.
     */
    @SubscribeEvent
    public static void onImpact(ProjectileImpactEvent e) {
        Projectile proj = e.getProjectile();
        if (proj.level().isClientSide()) return;
        if (e.getRayTraceResult() instanceof EntityHitResult hit && hit.getEntity() instanceof CelestialBoss boss && boss.isWarded()
                && !(proj.getOwner() != null && boss.isAlly(proj.getOwner())) && reflectable(proj)) {
            e.setCanceled(true);
            reflect(boss, proj);
            return;
        }
        // A reflected trident hits something (the shooter, the ground): its loyalty belongs to its thrower again.
        if (proj instanceof ThrownTrident trident && trident.getPersistentData().hasUUID(THROWER) && proj.level() instanceof ServerLevel sl) {
            UUID thrower = trident.getPersistentData().getUUID(THROWER);
            trident.getPersistentData().remove(THROWER);
            Scheduler.later(sl, 1, () -> {
                if (!trident.isRemoved()) trident.setOwner(sl.getEntity(thrower)); // null: offline or elsewhere
            });
        }
    }

    private static boolean reflectable(Projectile p) {
        return p instanceof AbstractArrow || p instanceof AbstractHurtingProjectile
                || (p instanceof ThrowableProjectile && !(p instanceof ThrownEnderpearl));
    }

    /** Sends a projectile back the way it came, as the boss's own, with a ping and a flash of the shell. */
    private static void reflect(CelestialBoss boss, Projectile proj) {
        Entity thrower = proj.getOwner();
        Vec3 v = proj.getDeltaMovement().scale(-1);
        proj.setDeltaMovement(v);
        double horizontal = v.horizontalDistance();
        proj.setYRot((float) (Mth.atan2(v.x, v.z) * Mth.RAD_TO_DEG));
        proj.setXRot((float) (Mth.atan2(v.y, horizontal) * Mth.RAD_TO_DEG));
        proj.yRotO = proj.getYRot();
        proj.xRotO = proj.getXRot();
        if (proj instanceof ThrownTrident && thrower != null && !proj.getPersistentData().hasUUID(THROWER)) {
            proj.getPersistentData().putUUID(THROWER, thrower.getUUID());
        }
        proj.setOwner(boss);
        // The shooter's bow goes with it: its Punch is a raw push in vanilla's arrow hit (no knockback event), and the
        // arrow's knockback is now the boss's, made safe (BossKnockback). A shot of our own bows and crossbows is one no
        // more, or it would come back with the base damage its last hit needed, and no faster than vanilla's.
        if (proj instanceof AbstractArrow arrow) {
            Shot.sentBack(arrow);
            arrow.firedFromWeapon = null;
        }
        proj.hasImpulse = true;
        boss.level().playSound(null, proj.getX(), proj.getY(), proj.getZ(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.HOSTILE, 1.6f, 1.6f);
        boss.level().broadcastEntityEvent(boss, WARD_HIT_EVENT);
    }

    // ---- anti-air ------------------------------------------------------------------------------

    /**
     * The hit of an anti-air move (the boss's own or the {@link #GROUNDING_PULSE}): {@link GroundedEffect} for
     * {@link #GROUNDED_TICKS} ticks (no gliding, no flight; Slow Falling goes; no particles, the icon shows; any longer
     * Grounded the target already has is cut back to that, whatever gave it, an earlier descent's or not), and a pull
     * down and toward the boss. The fall starts afresh here, and while the effect lasts it never counts for more than
     * {@link GroundedEffect#MAX_FALL} blocks, so the landing hurts but does not kill. Creative and spectator players are
     * left alone.
     * <p>
     * The pull never brings anyone down in lava, fire, on magma or into the void (a flier near the Magma Titan's lava sea,
     * over an End or Fallen Stars arena): where it would come down there ({@link SafePush#descent}, followed all the way
     * down), the target gets, instead of the pull, a steer with no downward part toward the nearest safe ground within
     * {@link #RESCUE_RADIUS} blocks, fitted to bring it down there ({@link #safeDescent}), and Slow Falling for that
     * descent and {@link #RESCUE_MARGIN} more ticks, which Grounded leaves on ({@link GroundedEffect#allowSlowFalling});
     * Grounded lasts at least as long, and both are renewed while it is still in the air. With no safe ground in reach it
     * is not pulled at all and floats down with Slow Falling ({@link #RESCUE_SLOW_FALLING} ticks, renewed while it is in
     * the air: {@link GroundedEffect#allowFloating}), but Grounded keeps its normal time, so it can glide or fly away once
     * that ends: never kill through the void. Its Slow Falling is taken away as it lands; a floating descent also ends
     * when it glides or flies again. A target that never falls ({@link SafePush#falls}: a Ghast, anything without
     * gravity) would never land: where its pull is unsafe it gets no descent and no pull at all. Over safe ground the
     * pull is as it always was. Call it once per hit, not every tick: each call decides afresh.
     */
    public static void groundTarget(CelestialBoss boss, LivingEntity t) {
        if (ignored(t) || !t.isAlive()) return;
        GroundedEffect.endSafeDescent(t); // a new hit decides afresh
        MobEffectInstance earlier = t.getEffect(GroundedEffect.GROUNDED);
        if (earlier != null && earlier.getDuration() > GROUNDED_TICKS) t.removeEffect(GroundedEffect.GROUNDED); // any longer one: afresh too
        t.addEffect(new MobEffectInstance(GroundedEffect.GROUNDED, GROUNDED_TICKS, 0, false, false, true), boss);
        t.resetFallDistance();
        if (t instanceof Player p && p.isFallFlying()) p.stopFallFlying();
        Vec3 in = new Vec3(boss.getX() - t.getX(), 0, boss.getZ() - t.getZ());
        in = in.lengthSqr() > 1.0E-4 ? in.normalize().scale(PULL_IN) : Vec3.ZERO;
        Vec3 pull = new Vec3(in.x, -PULL_DOWN, in.z);
        if (SafePush.descent(t, pull, false) == null) {
            if (!SafePush.falls(t)) {
                pull = Vec3.ZERO; // it never comes down: no descent (it would never end), and no pull toward the lava or void
            } else {
                Descent d = safeDescent(boss, t);
                pull = d.steer();
                if (d.ticks() < 0) {
                    GroundedEffect.allowFloating(t); // Grounded keeps its normal time: it may glide away once that ends
                    t.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, RESCUE_SLOW_FALLING, 0, false, false, true), boss);
                } else {
                    int ticks = d.ticks() + RESCUE_MARGIN;
                    GroundedEffect.allowSlowFalling(t);
                    t.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, ticks, 0, false, false, true), boss);
                    if (ticks > GROUNDED_TICKS) t.addEffect(new MobEffectInstance(GroundedEffect.GROUNDED, ticks, 0, false, false, true), boss);
                }
            }
        }
        t.setDeltaMovement(pull);
        t.hasImpulse = true;
        t.hurtMarked = true; // a player's client gets the pull
    }

    /**
     * The steer of a grounded flier whose pull would bring it down off safe ground: flat (no downward part), toward the
     * centre of the nearest block column within {@link #RESCUE_RADIUS} blocks that has safe ground under it
     * ({@link SafePush#fallGround}; of two as near, the one nearer the boss), as fast as brings it down there with Slow
     * Falling (it floats down from rest, keeping {@link SafePush#AIR_DRAG} of its speed a tick) and at most
     * {@link #RESCUE_SPEED}, checked with {@link SafePush#descent}; with the ticks that descent takes. No steer and -1
     * ticks when no column in reach will do, or when the flier does not fall at all ({@link SafePush#falls}).
     */
    public static Descent safeDescent(CelestialBoss boss, LivingEntity t) {
        if (!SafePush.falls(t)) return new Descent(Vec3.ZERO, -1);
        Level level = t.level();
        int cx = Mth.floor(t.getX()), cz = Mth.floor(t.getZ());
        List<int[]> columns = new ArrayList<>();
        for (int dx = -RESCUE_RADIUS; dx <= RESCUE_RADIUS; dx++) {
            for (int dz = -RESCUE_RADIUS; dz <= RESCUE_RADIUS; dz++) {
                if (dx * dx + dz * dz <= RESCUE_RADIUS * RESCUE_RADIUS) columns.add(new int[]{cx + dx, cz + dz});
            }
        }
        columns.sort(Comparator.<int[]>comparingDouble(c -> sq(c, t.getX(), t.getZ())).thenComparingDouble(c -> sq(c, boss.getX(), boss.getZ())));
        for (int[] c : columns) {
            double ground = SafePush.fallGround(level, c[0], c[1], t.getY());
            if (Double.isNaN(ground) || ground > t.getY()) continue;
            Vec3 to = new Vec3(c[0] + 0.5 - t.getX(), 0, c[1] + 0.5 - t.getZ());
            int ticks = floatDownTicks(t, ground);
            double speed = to.length() * (1 - SafePush.AIR_DRAG) / (1 - Math.pow(SafePush.AIR_DRAG, ticks));
            if (speed > RESCUE_SPEED) continue;
            Vec3 steer = to.lengthSqr() < 1.0E-8 ? Vec3.ZERO : to.normalize().scale(speed);
            if (SafePush.descent(t, steer, true) != null) return new Descent(steer, ticks);
        }
        return new Descent(Vec3.ZERO, -1);
    }

    /** A grounded flier's steer to safe ground ({@link #safeDescent}) and the ticks its descent takes (-1: none in reach). */
    public record Descent(Vec3 steer, int ticks) {}

    /** Squared distance from the centre of a block column to x, z. */
    private static double sq(int[] c, double x, double z) {
        double dx = c[0] + 0.5 - x, dz = c[1] + 0.5 - z;
        return dx * dx + dz * dz;
    }

    /** Ticks {@code t} takes to float down from rest to the height {@code ground} with Slow Falling (each one a move). */
    private static int floatDownTicks(LivingEntity t, double ground) {
        double g = SafePush.gravity(t), falling = Math.min(g, SafePush.SLOW_FALLING_GRAVITY), y = t.getY(), vy = 0;
        int ticks = 0;
        while (ticks < SafePush.DESCENT_TICKS) {
            double pull = vy <= 0 ? falling : g;
            y += vy;
            ticks++;
            if (y <= ground) break;
            vy = (vy - pull) * SafePush.VERTICAL_DRAG;
        }
        return ticks;
    }

    /** The {@link #GROUNDING_PULSE} lands: a tether to the target that follows its fall, then it is grounded. */
    private static void pulse(CelestialBoss b, LivingEntity t) {
        if (!(b.level() instanceof ServerLevel sl) || !t.isAlive() || t.level() != b.level() || ignored(t)) return;
        if (b.distanceTo(t) > PULSE_RANGE || !b.hasLineOfSight(t)) return;
        int color = b.stageColor();
        Fx.bolt(sl, tetherFrom(b), t.position().add(0, t.getBbHeight() * 0.55, 0), color, 6);
        b.playSound(SoundEvents.TRIDENT_THUNDER.value(), 1.6f, 1.5f);
        groundTarget(b, t);
        b.later(6, () -> {
            if (t.isAlive() && t.level() == b.level()) Fx.bolt(sl, tetherFrom(b), t.position().add(0, t.getBbHeight() * 0.55, 0), color, 6);
        });
    }

    /** Where a tether leaves the boss: in front of its chest. */
    private static Vec3 tetherFrom(CelestialBoss b) {
        return b.front(b.getBbWidth() * 0.45, 0.72);
    }

    // ---- hiding --------------------------------------------------------------------------------

    /** How often the hiding rule has called the boss's {@link CelestialBoss#onTargetHidden} (GameTest hook). */
    public int hiddenAnswers() {
        return hiddenAnswers;
    }

    /** Ticks the target has been out of sight, in steps of {@link #CHECK_EVERY} (GameTest hook). */
    public int hiddenTicks() {
        return hiddenTicks;
    }

    /** Ticks the target has been in the air, in steps of {@link #CHECK_EVERY} (GameTest hook). */
    public int airTicks() {
        return airTicks;
    }

    /** Whether the hiding rule's answer waits for the boss to be free (GameTest hook). */
    public boolean hideRequested() {
        return hideRequested;
    }

    /** The attack a rule asked for, still waiting for the running one to end, or null (GameTest hook). */
    @Nullable
    public BossAttack pendingAttack() {
        return pending;
    }

    /**
     * For a boss's {@link CelestialBoss#onTargetHidden}: opens the cover between it and its target, a tunnel along the line
     * from the boss's eyes to the target's (what line of sight looks along), through {@link CelestialBoss#arena()}, so it
     * is restored losslessly after the fight. At most {@link #COVER_MAX_BLOCKS} blocks. If the cover is thicker, or an
     * edit is refused (a protected block, a claim, mob griefing off, arena changes off), the boss teleports next to the
     * target instead ({@link CelestialBoss#teleportNear}); blocks already opened stay open until the restore.
     *
     * @return true if it answered (the line is open, or the boss teleported), false if neither was possible (no free
     *     spot next to the target either)
     */
    public static boolean breakCover(CelestialBoss boss, LivingEntity target) {
        List<BlockPos> cover = coverBetween(boss, target);
        boolean open = cover != null;
        for (int i = 0; open && i < cover.size(); i++) open = boss.arena().set(cover.get(i), Blocks.AIR.defaultBlockState());
        if (!open) return boss.teleportNear(target);
        if (!cover.isEmpty()) boss.playSound(SoundEvents.GENERIC_EXPLODE.value(), 1.2f, 1.4f);
        return true;
    }

    /**
     * The blocks whose collision shapes cut the line from the boss's eyes to the target's, nearest first; null if there
     * are more than {@link #COVER_MAX_BLOCKS}.
     */
    @Nullable
    static List<BlockPos> coverBetween(CelestialBoss boss, LivingEntity target) {
        Level level = boss.level();
        Vec3 from = boss.getEyePosition(), to = target.getEyePosition();
        ClipContext ctx = new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, boss);
        List<BlockPos> out = new ArrayList<>();
        boolean tooThick = Boolean.TRUE.equals(BlockGetter.traverseBlocks(from, to, ctx, (c, pos) -> {
            BlockState s = level.getBlockState(pos);
            VoxelShape shape = c.getBlockShape(s, level, pos);
            BlockHitResult hit = shape.isEmpty() ? null : level.clipWithInteractionOverride(from, to, pos, shape, s);
            if (hit == null) return null;
            out.add(pos.immutable());
            return out.size() > COVER_MAX_BLOCKS ? Boolean.TRUE : null;
        }, c -> Boolean.FALSE));
        return tooThick ? null : out;
    }
}

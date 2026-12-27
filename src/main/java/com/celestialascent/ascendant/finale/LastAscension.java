package com.celestialascent.ascendant.finale;

import com.celestialascent.ascendant.Ascendant;
import com.celestialascent.ascendant.AscendantDamage;
import com.celestialascent.ascendant.FirstAscendant;
import com.celestialascent.boss.BossAttack;
import com.celestialascent.boss.SafePush;
import com.celestialascent.boss.Telegraph;
import com.celestialascent.zenith.ZenithArena;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static com.celestialascent.ascendant.KnightMotion.flat;

/**
 * The Last Ascension, his ultimate (spec §2.4; decisions G, B5): he rises to the zenith and charges, four realm seals
 * orbiting him ({@link RealmSeal}), then a blast in two waves over the whole arena, scaled by the seals left intact. The
 * waves are a hazard, aimed at no one: no shield answers them, the seals do. His poise cannot stagger it away at any
 * point of it (FirstAscendant.poiseLocked); the framework staggers him when it completes, as after every ultimate. It
 * takes no Shadow Echo charge and leaves no shadow. Paced by its cooldown and by his ascended form's age
 * ({@link Finale#ascendedTicks}), as no ultimate of the ten waits for a weakened player.
 */
public final class LastAscension extends FinaleMoves {
    public LastAscension(FinaleHost host) {
        super(host);
    }

    public static final String ID = "final_ascension";
    /**
     * He rises over RISE ticks, then charges CHARGE (its windup, WINDUP); the first wave on its impact, the second WAVE_GAP
     * ticks later (past vanilla's 10 ticks of damage immunity, so it lands in full), then RECOVERY.
     */
    public static final int RISE = 20, CHARGE = 160, WINDUP = RISE + CHARGE, WAVE_GAP = 12, ACTIVE = WAVE_GAP + 2, RECOVERY = 30;
    /** Not before this many ticks of his ascended form; its cooldown. */
    public static final int NOT_BEFORE = 400, COOLDOWN = 900;
    /** His seals, one per realm. */
    public static final int SEALS = 4;
    /** The push of a wave with no seal left, away from him: a flier PUSH_AIR, a grounded player PUSH_GROUND with LIFT (made safe). */
    public static final double PUSH_AIR = 0.9, PUSH_GROUND = 1.2, LIFT = 0.4;

    /** The running ultimate: where he rose from, the zenith, and its waves' circle over the arena's floor. */
    private Vec3 riseFrom = Vec3.ZERO, zenith = Vec3.ZERO;
    private Telegraph arena = Telegraph.circle(Vec3.ZERO, 1);

    @Override
    public void registerMoves(List<BossAttack> attacks) {
        // He rises to the zenith and charges, his four seals orbiting him; then a blast over the whole arena, a hazard (no
        // shield blocks it), his ultimate's damage: 3.5 m in two waves with every seal intact, a quarter less for each one
        // broken.
        attacks.add(BossAttack.of(ID).phases(FirstAscendant.ASCENDED, FirstAscendant.ASCENDED)
                .ultimate().persists().range(0, 64).cooldown(COOLDOWN).weight(10)
                .windup(WINDUP).active(ACTIVE).recovery(RECOVERY)
                .when((b, t) -> host.finale().ascendedTicks() >= NOT_BEFORE)
                .onStart((b, t, i) -> {
                    begin(i, false); // the ultimate takes no Shadow Echo charge
                    BlockPos c = host.finale().centre();
                    riseFrom = host.position();
                    zenith = host.finale().motion().clamp(Vec3.atBottomCenterOf(c).add(0, FinaleMotion.ZENITH_HEIGHT, 0));
                    arena = Telegraph.circle(ground(Vec3.atBottomCenterOf(c)), ZenithArena.BOX_RADIUS);
                    host.telegraph(arena, FirstAscendant.GOLD); // standing, filling, to the first wave
                    raiseSeals();
                    host.playSound(SoundEvents.BEACON_POWER_SELECT, 3f, 0.5f);
                })
                .onTick((b, t, i) -> {
                    if (i < RISE) toward(riseFrom.lerp(zenith, Finale.smooth((i + 1) / (double) RISE)));
                    if (i == RISE) host.hint("seals");
                    if (i < WINDUP && i % 10 == 0) chargeFx(i);
                    if (i == WINDUP + WAVE_GAP) wave();
                })
                .onImpact((b, t, i) -> {
                    host.telegraph(arena, FirstAscendant.GOLD, untilHitAt(WINDUP + WAVE_GAP)); // the second wave's
                    wave();
                })
                .onEnd((b, t, i) -> host.finale().letSealsGo())); // however it ends: a stagger, a scene, his death
    }

    /** Four seals round him, one per realm, each with a seal's health for him ({@link RealmSeal#healthFor}), kept by him. */
    private void raiseSeals() {
        if (!(host.level() instanceof ServerLevel sl) || !(host.boss() instanceof FirstAscendant k)) return;
        host.finale().letSealsGo();
        float health = RealmSeal.healthFor(k);
        for (int j = 0; j < SEALS; j++) {
            RealmSeal s = Ascendant.REALM_SEAL.get().create(sl);
            if (s == null) continue;
            s.setUp(k, j, health);
            Vec3 at = RealmSeal.orbitSpot(k, j, 0, s.getBbHeight());
            s.moveTo(at.x, at.y, at.z, 0, 0);
            host.finale().keepSeal(s.getUUID());
            sl.addFreshEntity(s);
        }
    }

    /** His seals still alive (each worth a quarter of the blast). */
    public int sealsIntact() {
        if (!(host.level() instanceof ServerLevel sl)) return 0;
        int n = 0;
        for (UUID id : host.finale().seals()) if (sl.getEntity(id) instanceof RealmSeal s && s.isAlive()) n++;
        return n;
    }

    /**
     * One wave: every enemy in the arena's box (a throne's; off one, its radius round his home, its depth and height),
     * fliers included, once: {@link AscendantDamage#blast} of the seals alive, his ultimate's damage, as a hazard (a blast
     * over the whole arena, aimed at no one: no shield blocks it and it knocks nobody back; its source is still he, so
     * Steadfast and the one-shot cap apply as to every hit of his); with none alive, no damage, a push away from him (in
     * full for a flier, made safe on the ground).
     */
    private void wave() {
        float damage = AscendantDamage.blast(sealsIntact());
        Set<UUID> pattern = new HashSet<>();
        for (LivingEntity e : inArena()) {
            if (damage > 0) host.ultimateHit(() -> host.hit(e, damage, pattern, true));
            else push(e);
        }
        Vec3 chest = host.position().add(0, host.boss().getBbHeight() / 2, 0);
        host.particles(ParticleTypes.FLASH, chest, 1, 0);
        host.particles(ParticleTypes.END_ROD, chest, 60, 6);
        host.playSound(SoundEvents.GENERIC_EXPLODE.value(), 4f, 0.4f);
    }

    /** The enemies in the arena's box, within its round radius (not in its square's corners). */
    private List<LivingEntity> inArena() {
        BlockPos c = host.finale().centre();
        List<LivingEntity> out = host.boss().enemiesIn(ZenithArena.box(c));
        out.removeIf(e -> !ZenithArena.inside(c, e.position()));
        return out;
    }

    /**
     * A wave with no seal left: away from him, a flier in full (cut by its build alone, SafePush.factored), a grounded
     * player cut and made safe (SafePush.of), never down.
     */
    private void push(LivingEntity e) {
        Vec3 away = flat(host.position(), e.position());
        if (FinaleMotion.aloft(e)) e.setDeltaMovement(SafePush.factored(e, new Vec3(away.x * PUSH_AIR, Math.max(e.getDeltaMovement().y, 0.1), away.z * PUSH_AIR)));
        else e.setDeltaMovement(SafePush.of(e, new Vec3(away.x * PUSH_GROUND, LIFT, away.z * PUSH_GROUND)));
        e.hasImpulse = true;
        e.hurtMarked = true;
    }

    /** The charge's tell every 10 ticks: light round his chest, a resonance rising in pitch, a beacon's hum over its last 20 ticks. */
    private void chargeFx(int i) {
        Vec3 chest = host.position().add(0, host.boss().getBbHeight() * 0.6, 0);
        host.particles(ParticleTypes.END_ROD, chest, 12, 3);
        host.playSound(i >= WINDUP - 20 ? SoundEvents.BEACON_AMBIENT : SoundEvents.AMETHYST_BLOCK_RESONATE, 2f, 0.5f + i / (float) WINDUP);
    }
}

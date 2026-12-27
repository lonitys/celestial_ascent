package com.celestialascent.evolution.perk;

import com.celestialascent.armor.AbilityTargets;
import com.celestialascent.armor.PlayerStamps;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.SafePush;
import com.celestialascent.evolution.build.Build;
import com.celestialascent.evolution.build.BuildStamps;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.food.FoodData;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingKnockBackEvent;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The leggings' perks (spec §3.2; decisions E, B.6, B.9; answer Q3).
 *
 * <p>The speeds (Charge, Nimble, Hunting Fever) are player-level modifiers, a share of the total speed, kept in step by
 * the player sync every tick, so the client follows one round trip later. Firm Stance and Roots act on knockback
 * events, and both give SafePush its victim factor (Firm Stance always, Roots while sneaking: the coordinator's ruling
 * B.17, as knockback resistance multiplies after the knockback event and a stage V set's reaches 1). Rock and Roots are
 * wards in the build's one sum. Breakthrough and Endurance work from the tick.
 */
public final class LeggingsPerks {
    private LeggingsPerks() {}

    /** Breakthrough: each wearer's last shove. */
    private static final PlayerStamps SHOVE = new PlayerStamps();
    /** Nimble: each wearer's last hit taken (a respawn forgets it). */
    private static final BuildStamps STRUCK = new BuildStamps();
    /** Endurance: each wearer's food state at its last tick (cleared at logout and respawn through Build.onForget). */
    private static final Map<UUID, Food> LAST = new HashMap<>();

    /** A wearer's exhaustion level, saturation and food level, as Endurance last saw them. */
    private record Food(float exhaustion, float saturation, int level) {}

    static {
        Build.onForget(LAST::remove);
    }

    /** The leggings' perks that have a behaviour (all eight), for evolution.build.Parts. */
    public static Map<PerkId, Perk> perks() {
        Map<PerkId, Perk> m = new EnumMap<>(PerkId.class);
        m.put(PerkId.CHARGE, new Perk() {
            @Override
            public void playerModifiers(ServerPlayer p, int n, Build.Modifiers out) {
                if (p.isSprinting()) speed(out, PerkId.CHARGE, PerkValues.CHARGE);
            }
        });
        m.put(PerkId.FIRM_STANCE, new Perk() {
            @Override
            public void knockback(ServerPlayer p, LivingKnockBackEvent e, boolean byBoss, int n) {
                e.setStrength(e.getStrength() * (1 - PerkValues.FIRM_STANCE));
            }

            @Override
            public double pushFactor(ServerPlayer p, int n) {
                return 1 - PerkValues.FIRM_STANCE;
            }
        });
        m.put(PerkId.BREAKTHROUGH, new Perk() {
            @Override
            public void tick(ServerPlayer p, int n) {
                breakthrough(p);
            }
        });
        m.put(PerkId.ENDURANCE, new Perk() {
            @Override
            public void tick(ServerPlayer p, int n) {
                endurance(p);
            }

            @Override
            public void unequip(ServerPlayer p) {
                LAST.remove(p.getUUID());
            }
        });
        m.put(PerkId.NIMBLE, new Perk() {
            @Override
            public void postDamage(ServerPlayer p, LivingDamageEvent.Post e, int n) {
                if (e.getNewDamage() > 0 && e.getSource().getEntity() != null) STRUCK.stamp(p, p.level().getGameTime());
            }

            @Override
            public void playerModifiers(ServerPlayer p, int n, Build.Modifiers out) {
                if (STRUCK.within(p, p.level().getGameTime(), PerkValues.NIMBLE_TICKS)) speed(out, PerkId.NIMBLE, PerkValues.NIMBLE);
            }
        });
        m.put(PerkId.ROCK, new Perk() {
            @Override
            public float ward(ServerPlayer p, DamageSource source, int n) {
                return p.isShiftKeyDown() ? PerkValues.ROCK : 0;
            }
        });
        m.put(PerkId.HUNTING_FEVER, new Perk() {
            @Override
            public void playerModifiers(ServerPlayer p, int n, Build.Modifiers out) {
                if (bossFightsNear(p)) speed(out, PerkId.HUNTING_FEVER, PerkValues.HUNTING_FEVER);
            }
        });
        m.put(PerkId.ROOTS, new Perk() {
            @Override
            public void knockback(ServerPlayer p, LivingKnockBackEvent e, boolean byBoss, int n) {
                if (p.isShiftKeyDown()) e.setCanceled(true);
            }

            /** A boss's push halved while sneaking (Build.pushFactor keeps the whole build's factor at half or more). */
            @Override
            public double pushFactor(ServerPlayer p, int n) {
                return p.isShiftKeyDown() ? PerkValues.ROOTS_PUSH : 1;
            }

            @Override
            public float ward(ServerPlayer p, DamageSource source, int n) {
                return p.isShiftKeyDown() ? PerkValues.ROOTS : 0;
            }
        });
        return m;
    }

    /** A perk's speed: {@code share} of the total movement speed (as vanilla's sprint and Speed), under {@code <perk>_speed}. */
    private static void speed(Build.Modifiers out, PerkId perk, double share) {
        out.add(Attributes.MOVEMENT_SPEED, perk.key() + "_speed", share, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
    }

    /**
     * Breakthrough: while the server sees a sprint, every {@link PerkValues#BREAKTHROUGH_EVERY} ticks, each monster within
     * {@link PerkValues#BREAKTHROUGH_RADIUS} blocks gets a sideways speed of {@link PerkValues#BREAKTHROUGH_PUSH} (decision
     * E's 0.6, a speed: about 1.3 blocks on the ground, as the Titan set's tide touch). Only a small one counts (its hitbox
     * at most BREAKTHROUGH_MAX_WIDTH wide and BREAKTHROUGH_MAX_HEIGHT tall) and never a boss. The push is square to the
     * wearer's facing and away from its path, on top of the monster's own velocity, horizontal and made safe (SafePush,
     * R12); one that flies takes it whole ({@link SafePush#flies}, ruling B.20).
     */
    private static void breakthrough(ServerPlayer p) {
        if (!p.isSprinting()) return;
        long now = p.level().getGameTime();
        if (!SHOVE.ready(p, now, PerkValues.BREAKTHROUGH_EVERY)) return;
        SHOVE.stamp(p, now);
        Vec3 ahead = Vec3.directionFromRotation(0, p.getYRot());
        Vec3 left = new Vec3(ahead.z, 0, -ahead.x);
        for (LivingEntity e : AbilityTargets.monstersNear(p, p.position(), PerkValues.BREAKTHROUGH_RADIUS)) {
            if (AbilityTargets.boss(e) || e.getBbWidth() > PerkValues.BREAKTHROUGH_MAX_WIDTH || e.getBbHeight() > PerkValues.BREAKTHROUGH_MAX_HEIGHT) continue;
            double side = new Vec3(e.getX() - p.getX(), 0, e.getZ() - p.getZ()).dot(left) >= 0 ? 1 : -1;
            Vec3 push = left.scale(side * PerkValues.BREAKTHROUGH_PUSH);
            Vec3 pushed = e.getDeltaMovement().add(push.x, 0, push.z);
            e.setDeltaMovement(SafePush.flies(e) ? pushed : SafePush.of(e, pushed));
            e.hasImpulse = true;
            e.hurtMarked = true;
        }
    }

    /**
     * Endurance: a {@link PerkValues#ENDURANCE} share of each tick's rise of the exhaustion level comes back. FoodData.tick
     * takes 4 off (and a point of saturation or food) once the level passes 4, at most once a tick: a level below the last
     * one, or less saturation or food than the last tick's (only that wrap takes them), is the wrap, and the rise is then
     * the level plus 4 less the last. The saturation and food tell a wrap whose tick also raised the level by 4 or more
     * (a regeneration's heal adds up to 6 after the wrap's check). The first tick worn only looks. Never below 0. A
     * creative player has no exhaustion.
     */
    private static void endurance(ServerPlayer p) {
        if (p.isCreative()) return;
        FoodData food = p.getFoodData();
        float now = food.getExhaustionLevel();
        Food last = LAST.get(p.getUUID());
        if (last != null) {
            boolean wrapped = now < last.exhaustion() || food.getSaturationLevel() < last.saturation() || food.getFoodLevel() < last.level();
            float rise = wrapped ? now + 4 - last.exhaustion() : now - last.exhaustion();
            if (rise > 0) {
                now = Math.max(0, now - rise * PerkValues.ENDURANCE);
                food.setExhaustion(now);
            }
        }
        LAST.put(p.getUUID(), new Food(now, food.getSaturationLevel(), food.getFoodLevel()));
    }

    /**
     * Hunting Fever: whether the wearer is a participant of a living boss outside a scene. That is a CelestialBoss (minor
     * bosses and guards too) whose bounding box, grown by its participant radius, reaches the wearer: the box
     * CelestialBoss.participants reads.
     *
     * <p>Its cost, once a tick for each wearer: one entity query over that box (the wearer's own grown by 64 every way),
     * which walks the non-empty entity sections it covers and looks at their CelestialBoss buckets only, and stops at the
     * first boss that counts. Each boss runs the mirror query for its participants.
     */
    private static boolean bossFightsNear(ServerPlayer p) {
        List<CelestialBoss> found = new ArrayList<>(1);
        p.level().getEntities(EntityTypeTest.forClass(CelestialBoss.class), p.getBoundingBox().inflate(CelestialBoss.PARTICIPANT_RADIUS),
                b -> b.isAlive() && !b.isDeadOrDying() && !b.inScene(), found, 1);
        return !found.isEmpty();
    }
}

package com.celestialascent.ascendant.realm;

import com.celestialascent.ascendant.AscendantDamage;
import com.celestialascent.ascendant.FirstAscendant;
import com.celestialascent.ascendant.realm.RealmHost.Landing;
import com.celestialascent.ascendant.realm.RealmHost.Strikes;
import com.celestialascent.boss.ArenaEditData;
import com.celestialascent.boss.ArenaEdits;
import com.celestialascent.boss.BossAttack;
import com.celestialascent.boss.BossKnockback;
import com.celestialascent.boss.Hazard;
import com.celestialascent.boss.Telegraph;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Predicate;
import java.util.UUID;

import static com.celestialascent.ascendant.FirstAscendant.GOLD;
import static com.celestialascent.ascendant.FirstAscendant.TAG_ELEMENTS;
import static com.celestialascent.ascendant.FirstAscendant.untilHit;
import static com.celestialascent.ascendant.KnightMotion.flat;

/**
 * The Elements realm, his first (spec §2.2 phase 1; decisions E7, E8): on a throne the floor within 26 of C turns to the
 * quarters of the blade's four elements, the blade takes the next element every 240 ticks from the realm's setup, and
 * what its element does rides on every blow he lands while the realm stands ({@link #bladeRider}). Its moves: Fourfold
 * Cascade and Elemental Wave.
 */
public final class ElementsRealm extends KnightRealm {
    public ElementsRealm(RealmHost host) {
        super(host, "Elements");
    }

    /**
     * The blade's four elements in their order, with their colour and their quarter's block: themed, harmless (none falls,
     * holds water or has a block entity), and none changes in place, so the restore always finds the block it put there.
     * No tool turns one into another block (an axe's scrape or strip, a shovel's path, a hoe's tilling), none weathers or
     * takes wax (oxidized copper would do both). Packed ice never melts, by light or anything else, and breaking it
     * leaves no water (plain ice does both). The storm's "storm stone" (spec §2.2) is chiseled tuff bricks, grey tiles
     * that read apart from the ice, the prismarine, the black bricks and the cream Zenith floor round them.
     */
    public enum Element {
        FROST(0x9ED8FF, Blocks.PACKED_ICE), TIDE(0x2FB6B0, Blocks.PRISMARINE), STORM(0xF5E26B, Blocks.CHISELED_TUFF_BRICKS),
        MAGMA(0xFF7A2E, Blocks.CRACKED_POLISHED_BLACKSTONE_BRICKS);

        public final int colour;
        private final Block floor;

        Element(int colour, Block floor) {
            this.colour = colour;
            this.floor = floor;
        }

        public BlockState floor() {
            return floor.defaultBlockState();
        }

        /**
         * The quarter of a column (dx, dz from C): south frost, east tide, north storm, west magma. The diagonals
         * (|dx| = |dz|) go to the south and north quarters: frost takes both southern ones and C itself, storm both
         * northern ones, so tide and magma hold only the columns strictly inside their quarter. Cosmetic: frost's and
         * storm's quarters are each one diagonal line larger.
         */
        public static Element quarter(int dx, int dz) {
            if (dz >= Math.abs(dx)) return FROST;
            if (dx > Math.abs(dz)) return TIDE;
            if (-dz >= Math.abs(dx)) return STORM;
            return MAGMA;
        }
    }

    public static final List<String> ELEMENTS_MOVES = List.of("elemental_cascade", "elemental_wave");
    /** The quarters' reach from C. */
    public static final double ELEMENTS_RADIUS = 26;
    /** Decision E7: 12 seconds an element, frost first. */
    public static final int ELEMENT_TICKS = 240;
    /** Frost's slowness (Slowness II, 3 s), tide's throw, storm's jump reach, magma's patch (6 s, 3 x 3). */
    public static final int FROST_TICKS = 60, MAGMA_TICKS = 120;
    public static final double TIDE_KNOCKBACK = 1.8, STORM_REACH = 6, MAGMA_HALF = 1.5;
    /** Fourfold Cascade: four circles, one every 8 ticks from the impact, at the target and 5 blocks round it. */
    public static final int CASCADE_WINDUP = 20, CASCADE_EVERY = 8, CASCADE_ACTIVE = 26, CASCADE_RECOVERY = 12;
    public static final double CASCADE_RADIUS = 3.5, CASCADE_OFFSET = 5;
    /** Elemental Wave: a cone of the blade's element. */
    public static final int WAVE_WINDUP = 18, WAVE_ACTIVE = 6, WAVE_RECOVERY = 14;
    public static final double WAVE_HALF_ANGLE = 35, WAVE_REACH = 14;
    /**
     * Where his blade hangs while no attack of his runs, in blocks in his body's frame: x to his right, y up from his feet,
     * z ahead of him (less than 0: behind). From the blade's root by the guard to its point: his rest grip
     * (first_ascendant.py's REST), which his Elements idle holds to within 0.1 of a block and his walk to within 0.25
     * (first_ascendant_anims' held_blade). The server plays no clip, so this is its best estimate of the blade.
     */
    public static final Vec3 BLADE_ROOT = new Vec3(0.78, 1.05, 0.15), BLADE_POINT = new Vec3(1.96, 0.13, -0.98);
    /** The element's dust along his blade: every DUST_EVERY ticks, DUST_MOTES single motes at random points of it. */
    public static final int DUST_EVERY = 5, DUST_MOTES = 2;
    /** How far a mote of that dust strays from the blade (sendParticles' spread). */
    public static final double DUST_SPREAD = 0.05;

    /** The running move's flat direction, held while it runs. */
    private Vec3 aim = new Vec3(0, 0, 1);
    private final Vec3[] cascade = new Vec3[4];

    /** The element at {@code ticks} after the realm's setup. */
    public static Element elementAt(long ticks) {
        return Element.values()[(int) ((ticks / ELEMENT_TICKS) % 4)];
    }

    /** The burning patches' life: 6 s, x1.5 from tier IV on (decision E7). */
    public int magmaTicks() {
        return host.hazardTicks(MAGMA_TICKS);
    }

    /** The four quarters within 26 of C, spreading out from C ({@link FirstAscendant#spreadOverFloor}). */
    @Override
    public void setUp(@Nullable CompoundTag saved) {
        BlockPos c = host.throne();
        if (c == null) return;
        ArenaEdits.Group g = host.arena().group(TAG_ELEMENTS, ArenaEditData.FOREVER);
        host.spreadOverFloor(c, 0, ELEMENTS_RADIUS, pos -> g.set(pos, Element.quarter(pos.getX() - c.getX(), pos.getZ() - c.getZ()).floor()));
    }

    /**
     * The hint at each element's turn, and the element's colour as a sparse dust along his blade ({@link #bladeAt}), so it
     * reads in a fight without hiding him (the blade itself takes the colour, FirstAscendant.boneTint). None while an
     * attack of his runs, nor while he reels from a stagger: their clips swing the blade where the server cannot follow it.
     */
    @Override
    public void tick(@Nullable LivingEntity target) {
        long t = host.realmTicks();
        Element el = elementAt(t);
        if (t % ELEMENT_TICKS == 0) host.hint("blade_" + el.name().toLowerCase(Locale.ROOT));
        if (t % DUST_EVERY == 0 && host.boss().currentAttack() == null && !host.boss().isStaggered()) {
            for (int i = 0; i < DUST_MOTES; i++) {
                host.dust(bladeAt(host.position(), host.boss().yBodyRot, host.getRandom().nextDouble()), el.colour, 1, DUST_SPREAD);
            }
        }
    }

    /**
     * A point of his blade in the world, {@code f} of the way from its root (0) to its point (1), for a knight standing at
     * {@code feet} with his body turned to {@code bodyYaw} (degrees, as {@code yBodyRot}: 0 faces south, +z; his right is
     * then west, -x).
     */
    public static Vec3 bladeAt(Vec3 feet, float bodyYaw, double f) {
        Vec3 b = BLADE_ROOT.lerp(BLADE_POINT, f);
        double yaw = Math.toRadians(bodyYaw), sin = Math.sin(yaw), cos = Math.cos(yaw);
        // His right: (-cos, 0, -sin); ahead: (-sin, 0, cos).
        return feet.add(-cos * b.x - sin * b.z, b.y, -sin * b.x + cos * b.z);
    }

    /** The blade's element riding on a blow he landed on {@code e} (spec §2.2): the tide throws away from him. */
    public void bladeRider(Element el, LivingEntity e, float damage) {
        elementOn(el, e, damage, host.position());
    }

    /**
     * What element {@code el} does to {@code e}, struck by {@code damage}: frost slows, the tide throws back hard away from
     * {@code from} (measured flat; away from him for one standing right on it), the storm jumps on to the nearest other
     * player, magma leaves a burning patch at the feet. The blade's rider throws away from him; a cascade circle's
     * element, the move's own effect, throws out of its circle. His giant cascade's circles carry their element through
     * it too (GiantMoves).
     * <p>The storm's jump is once an attack and never to a player the attack has struck, read from the running attack's
     * record ({@link RealmHost#strikes}): the caller's attack must have made a fresh record as it started
     * ({@link RealmHost#freshStrikes}), or the last attack's spent jump suppresses this one's.
     */
    public void elementOn(Element el, LivingEntity e, float damage, Vec3 from) {
        elementOn(el, e, damage, from, p -> true);
    }

    /**
     * {@link #elementOn(Element, LivingEntity, float, Vec3)}, the storm jumping only to a player {@code jumpTo} accepts
     * (his giant cascade's: one standing in a circle whose warning still stands).
     */
    public void elementOn(Element el, LivingEntity e, float damage, Vec3 from, Predicate<? super Player> jumpTo) {
        switch (el) {
            case FROST -> e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, FROST_TICKS, 1), host.boss());
            case TIDE -> {
                double dx = from.x - e.getX(), dz = from.z - e.getZ();
                if (dx * dx + dz * dz < 1e-4) {
                    dx = host.getX() - e.getX();
                    dz = host.getZ() - e.getZ();
                }
                BossKnockback.knockback(e, TIDE_KNOCKBACK, dx, dz);
            }
            case STORM -> stormJump(e, damage, jumpTo);
            case MAGMA -> magmaPatch(e.position());
        }
    }

    /**
     * Storm (spec §2.2): once an attack, to the nearest other player within 6 the attack has not hit (and {@code jumpTo}
     * accepts), at half (never under 12, R1's floor).
     */
    private void stormJump(LivingEntity from, float damage, Predicate<? super Player> jumpTo) {
        Strikes strikes = host.strikes();
        if (strikes.jumped) return;
        Player next = null;
        double best = STORM_REACH * STORM_REACH;
        for (Player p : host.level().players()) {
            if (p == from || !host.isEnemy(p) || strikes.struck.contains(p.getUUID()) || !jumpTo.test(p)) continue;
            double d = p.distanceToSqr(from);
            if (d <= best) {
                best = d;
                next = p;
            }
        }
        if (next == null) return;
        strikes.jumped = true;
        strikes.struck.add(next.getUUID());
        if (host.strike(next, AscendantDamage.stormJump(damage))) {
            Vec3 a = from.position().add(0, 1, 0), b = next.position().add(0, 1, 0);
            for (int s = 0; s <= 8; s++) host.particles(ParticleTypes.ELECTRIC_SPARK, a.lerp(b, s / 8.0), 2, 0.05);
        }
    }

    /**
     * Magma (spec §2.2): a burning 3 x 3 patch at the victim's feet for 6 s, drawn in magma's orange, pulsing once a second
     * on the one damage-over-time clock (R3), six times ({@link #pulsedFor}).
     */
    private void magmaPatch(Vec3 at) {
        Telegraph patch = Telegraph.square(host.floor(at), new Vec3(0, 0, 1), MAGMA_HALF);
        int epoch = host.realmEpoch();
        host.addRealmHazard(Hazard.start(host.boss(), patch, pulsedFor(magmaTicks()), AscendantDamage.DOT_GATE, Element.MAGMA.colour, v -> {
            if (epoch == host.realmEpoch()) host.dot().strike(host.boss(), v, AscendantDamage.MAGMA_PULSE);
        }));
        host.particles(ParticleTypes.LAVA, host.floor(at).add(0, 0.2, 0), 6, 0.8);
    }

    @Override
    public void registerMoves(List<BossAttack> attacks) {
        // Four warning circles strike one after another, one per element, each with its rider.
        attacks.add(BossAttack.of("elemental_cascade").phases(0, 0).range(0, 20).cooldown(140).weight(10)
                .windup(CASCADE_WINDUP).active(CASCADE_ACTIVE).recovery(CASCADE_RECOVERY)
                .onStart((b, t, i) -> {
                    host.freshStrikes();
                    aim = flat(host.position(), t.position());
                    Vec3 at = host.floor(t.position());
                    cascade[0] = at;
                    for (int k = 1; k < 4; k++) cascade[k] = host.floor(at.add(aim.yRot((float) Math.toRadians(90 * k)).scale(CASCADE_OFFSET)));
                    for (int k = 0; k < 4; k++) {
                        host.telegraph(Telegraph.circle(cascade[k], CASCADE_RADIUS), Element.values()[k].colour, untilHit(i, CASCADE_WINDUP + k * CASCADE_EVERY));
                    }
                })
                .onImpact((b, t, i) -> cascadeCircle(0, new HashSet<>()))
                .onTick((b, t, i) -> {
                    int k = i - CASCADE_WINDUP;
                    if (k > 0 && k % CASCADE_EVERY == 0 && k / CASCADE_EVERY < 4) cascadeCircle(k / CASCADE_EVERY, null);
                }));

        // A wave of the blade's element along a cone.
        attacks.add(BossAttack.of("elemental_wave").phases(0, 0).range(0, WAVE_REACH).cooldown(120).weight(10)
                .windup(WAVE_WINDUP).active(WAVE_ACTIVE).recovery(WAVE_RECOVERY)
                .onStart((b, t, i) -> {
                    host.freshStrikes();
                    aim = flat(host.position(), t.position());
                    Element el = host.element();
                    host.telegraph(Telegraph.cone(host.floor(host.position()), aim, WAVE_HALF_ANGLE, WAVE_REACH), el != null ? el.colour : GOLD);
                })
                .onTick((b, t, i) -> host.holdFacing(host.position().add(aim)))
                .onImpact((b, t, i) -> {
                    host.hitAll(Telegraph.cone(host.floor(host.position()), aim, WAVE_HALF_ANGLE, WAVE_REACH), AscendantDamage.WAVE);
                    Element el = host.element();
                    for (int s = 2; s <= (int) WAVE_REACH; s += 2) {
                        for (int a = -30; a <= 30; a += 15) {
                            host.dust(host.position().add(aim.yRot((float) Math.toRadians(a)).scale(s)).add(0, 0.5, 0), el != null ? el.colour : GOLD, 1, 0.1);
                        }
                    }
                    host.playSound(SoundEvents.GENERIC_SPLASH, 2f, 0.6f);
                }));
    }

    /** The running cascade's pattern: each player once over all four circles. */
    private Set<UUID> cascadeHits = new HashSet<>();

    /**
     * Cascade circle k: its element erupts from the floor in the circle, a hazard (it rises from below, out of a circle
     * drawn on the floor, not from his blade): past every shield, no knockback from him, and the blade's own element
     * never rides on it. The circle's element is the move's own effect (spec §2.2: "each with its rider"): it comes with
     * every hit the circle lands, its tide throwing out of the circle ({@link #elementOn}).
     */
    private void cascadeCircle(int k, @Nullable Set<UUID> fresh) {
        if (fresh != null) cascadeHits = fresh;
        Element el = Element.values()[k];
        for (LivingEntity e : host.enemiesIn(Telegraph.circle(cascade[k], CASCADE_RADIUS))) {
            if (host.land(e, AscendantDamage.CASCADE, cascadeHits, true) == Landing.LANDED) elementOn(el, e, AscendantDamage.CASCADE, cascade[k]);
        }
        host.dust(cascade[k].add(0, 0.3, 0), el.colour, 30, CASCADE_RADIUS * 0.5);
    }
}

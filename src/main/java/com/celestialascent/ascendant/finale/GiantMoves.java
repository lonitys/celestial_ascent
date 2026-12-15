package com.celestialascent.ascendant.finale;

import com.celestialascent.ascendant.AscendantDamage;
import com.celestialascent.ascendant.FirstAscendant;
import com.celestialascent.ascendant.realm.ElementsRealm.Element;
import com.celestialascent.ascendant.realm.RealmHost;
import com.celestialascent.boss.BossAttack;
import com.celestialascent.boss.Telegraph;
import com.celestialascent.zenith.Realm;
import com.celestialascent.zenith.ZenithArena;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static com.celestialascent.ascendant.KnightMotion.flat;

/**
 * His giant variants of his realms' moves (spec §2.4): each its own attack, made for the islands and the giant (decision
 * G). On a throne they read the islands' geometry (ZenithArena); off one, positions round his target (decision F).
 */
public final class GiantMoves extends FinaleMoves {
    public GiantMoves(FinaleHost host) {
        super(host);
    }

    /**
     * Fourfold Cascade, giant: four circles of an island's size (the target's island and the three nearest it; off a
     * throne the target and three spots OUTER_DISTANCE round it, OUTER_RADIUS each), frost, tide, storm, magma, one every
     * CASCADE_EVERY ticks from the impact.
     */
    public static final int CASCADE_WINDUP = 24, CASCADE_EVERY = 10, CASCADE_ACTIVE = 32, CASCADE_RECOVERY = 14;
    /**
     * Starfall, giant: STARFALL_WAVES waves, one every STARFALL_EVERY ticks from the impact; a circle of STARFALL_RADIUS
     * under each enemy player within STARFALL_REACH over the target's island or the two nearest it (off a throne: every
     * one), STARFALL_SCATTER more at random on each of those islands; its stars fall through STARFALL_HEIGHT of air.
     */
    public static final int STARFALL_WINDUP = 18, STARFALL_EVERY = 14, STARFALL_ACTIVE = 30, STARFALL_RECOVERY = 14, STARFALL_WAVES = 3, STARFALL_SCATTER = 2;
    public static final double STARFALL_RADIUS = 3, STARFALL_HEIGHT = 24, STARFALL_REACH = 40;

    /** The running cascade's four circles (centre, radius) and whom it struck (each player once over all four). */
    private final Vec3[] cascade = new Vec3[4];
    private final double[] cascadeRadius = new double[4];
    private Set<UUID> cascadeHits = new HashSet<>();
    /** The running starfall: its islands (none off a throne), its next wave's spots and the waves it has struck. */
    private List<Integer> starIslands = List.of();
    private final List<Vec3> starfallSpots = new ArrayList<>();
    private int starfallWaves;

    /** The {@code n} islands nearest island {@code k} by their centres (k left out), nearest first, ties to the lower index. */
    public static List<Integer> nearestIslands(int k, int n) {
        Vec3 o = ZenithArena.islandCentre(k);
        List<Integer> others = new ArrayList<>();
        for (int j = 0; j < ZenithArena.ISLANDS; j++) if (j != k) others.add(j);
        others.sort(Comparator.<Integer>comparingLong(j -> Math.round(ZenithArena.islandCentre(j).distanceTo(o) * 1000)).thenComparingInt(j -> j));
        return List.copyOf(others.subList(0, Math.min(n, others.size())));
    }

    @Override
    public void registerMoves(List<BossAttack> attacks) {
        // Four island-sized circles strike one after another, one per element, each with its rider: what erupts from the
        // floor, a hazard (a flier above the island is out of its reach).
        attacks.add(BossAttack.of("elemental_cascade_giant").phases(FirstAscendant.ASCENDED, FirstAscendant.ASCENDED)
                .range(0, 48).cooldown(220).weight(8).persists().noAnimation()
                .windup(CASCADE_WINDUP).active(CASCADE_ACTIVE).recovery(CASCADE_RECOVERY)
                .onStart((b, t, i) -> {
                    begin(i);
                    cascadeHits = new HashSet<>();
                    placeCascade(t);
                    for (int j = 0; j < 4; j++) {
                        host.telegraph(Telegraph.circle(cascade[j], cascadeRadius[j]), Element.values()[j].colour, untilHitAt(CASCADE_WINDUP + j * CASCADE_EVERY));
                    }
                    host.playSound(SoundEvents.EVOKER_PREPARE_SUMMON, 2f, 0.7f);
                })
                .onImpact((b, t, i) -> cascadeCircle(0))
                .onTick((b, t, i) -> {
                    int k = i - CASCADE_WINDUP;
                    if (k > 0 && k % CASCADE_EVERY == 0 && k / CASCADE_EVERY < 4) cascadeCircle(k / CASCADE_EVERY);
                }));

        // Stars fall into circles over his target's island and its neighbours, one following each player there, three
        // waves: what falls from the sky, a hazard, through the air as onto the floor.
        attacks.add(BossAttack.of("starfall_giant").phases(FirstAscendant.ASCENDED, FirstAscendant.ASCENDED)
                .range(0, 48).cooldown(200).weight(8).persists().noAnimation()
                .windup(STARFALL_WINDUP).active(STARFALL_ACTIVE).recovery(STARFALL_RECOVERY)
                .onStart((b, t, i) -> {
                    begin(i);
                    starfallWaves = 0;
                    starIslands = starIslands(t);
                    markStarfall(STARFALL_WINDUP);
                })
                .onImpact((b, t, i) -> starfallWave())
                .onTick((b, t, i) -> {
                    int k = i - STARFALL_WINDUP;
                    if (k > 0 && k % STARFALL_EVERY == 0 && k / STARFALL_EVERY < STARFALL_WAVES) starfallWave();
                }));
    }

    /** The island under a creature on a throne (its disc's nearest for one over air), -1 off one. */
    private int islandOf(LivingEntity e) {
        if (!host.finale().onThrone()) return -1;
        BlockPos c = host.finale().centre();
        return ZenithArena.islandOf(e.getX() - (c.getX() + 0.5), e.getZ() - (c.getZ() + 0.5));
    }

    /** Island k's centre on the throne's floor (C.y). */
    private Vec3 islandFloor(int k) {
        BlockPos c = host.finale().centre();
        Vec3 o = ZenithArena.islandCentre(k);
        return new Vec3(c.getX() + 0.5 + o.x, c.getY(), c.getZ() + 0.5 + o.z);
    }

    /** The cascade's four circles: the target's island and the three nearest it; off a throne round the target. */
    private void placeCascade(LivingEntity t) {
        int k0 = islandOf(t);
        if (k0 >= 0) {
            List<Integer> islands = new ArrayList<>(List.of(k0));
            islands.addAll(nearestIslands(k0, 3));
            for (int j = 0; j < 4; j++) {
                cascade[j] = islandFloor(islands.get(j));
                cascadeRadius[j] = ZenithArena.islandRadius(islands.get(j));
            }
            return;
        }
        Vec3 at = ground(t.position()), aim = flat(host.position(), t.position());
        cascade[0] = at;
        cascadeRadius[0] = ZenithArena.OUTER_RADIUS;
        for (int j = 1; j < 4; j++) {
            cascade[j] = ground(at.add(aim.yRot((float) Math.toRadians(90 * j)).scale(ZenithArena.OUTER_DISTANCE)));
            cascadeRadius[j] = ZenithArena.OUTER_RADIUS;
        }
    }

    /**
     * Cascade circle j: its element erupts from the floor (a hazard), each player once over the four, the element riding
     * on each hit that lands (out of the circle for the tide); the last circle is the shadow a charged run leaves.
     */
    private void cascadeCircle(int j) {
        Element el = Element.values()[j];
        Telegraph circle = Telegraph.circle(cascade[j], cascadeRadius[j]);
        float damage = shadowed() ? AscendantDamage.CASCADE_GIANT_SHADOWED : AscendantDamage.CASCADE_GIANT;
        for (LivingEntity e : host.enemiesIn(circle)) {
            if (host.land(e, damage, cascadeHits, true) == RealmHost.Landing.LANDED) host.elementOn(el, e, damage, cascade[j]);
        }
        host.dust(cascade[j].add(0, 0.3, 0), el.colour, 40, cascadeRadius[j] * 0.5);
        host.playSound(SoundEvents.GENERIC_EXPLODE.value(), 2f, 1.2f);
        if (j == 3) host.leaveShadow(circle, damage, true, 0);
    }

    /** The starfall's islands: the target's and the two nearest it; none off a throne (then every player near is followed). */
    private List<Integer> starIslands(LivingEntity t) {
        int k0 = islandOf(t);
        if (k0 < 0) return List.of();
        List<Integer> out = new ArrayList<>(List.of(k0));
        out.addAll(nearestIslands(k0, 2));
        return List.copyOf(out);
    }

    /**
     * The next wave's circles, their warning standing to its fall on attack tick {@code hit}: one under each enemy player
     * near (over the starfall's islands, on a throne), and on a throne a few at random on each of those islands.
     */
    private void markStarfall(int hit) {
        starfallSpots.clear();
        for (Player p : host.playersNear(STARFALL_REACH)) {
            if (!host.isEnemy(p)) continue;
            if (!starIslands.isEmpty() && !starIslands.contains(islandOf(p))) continue;
            starfallSpots.add(ground(p.position()));
        }
        for (int k : starIslands) {
            Vec3 o = islandFloor(k);
            double room = ZenithArena.islandRadius(k) - STARFALL_RADIUS;
            for (int n = 0; n < STARFALL_SCATTER; n++) {
                double a = host.getRandom().nextDouble() * Math.PI * 2, r = Math.sqrt(host.getRandom().nextDouble()) * room;
                starfallSpots.add(new Vec3(o.x + Math.sin(a) * r, o.y, o.z + Math.cos(a) * r));
            }
        }
        for (Vec3 s : starfallSpots) host.telegraph(Telegraph.circle(s, STARFALL_RADIUS), Realm.STARS.colour(), untilHitAt(hit));
    }

    /**
     * One wave: the stars fall through the column over each marked circle, each player once a wave (a hazard); then the
     * next wave is marked where the players stand now. The last wave's circles are one pattern, the shadow a charged run
     * leaves.
     */
    private void starfallWave() {
        float damage = shadowed() ? AscendantDamage.STARFALL_GIANT_SHADOWED : AscendantDamage.STARFALL_GIANT;
        Set<UUID> pattern = new HashSet<>();
        List<Telegraph> wave = new ArrayList<>();
        for (Vec3 s : starfallSpots) {
            Telegraph circle = Telegraph.circle(s, STARFALL_RADIUS);
            wave.add(circle);
            for (LivingEntity e : host.enemiesInColumn(circle, STARFALL_HEIGHT)) host.hit(e, damage, pattern, true);
            host.particles(ParticleTypes.END_ROD, s.add(0, 3, 0), 10, 0.6);
        }
        host.playSound(SoundEvents.FIREWORK_ROCKET_BLAST, 3f, 0.7f);
        if (++starfallWaves < STARFALL_WAVES) markStarfall(STARFALL_WINDUP + starfallWaves * STARFALL_EVERY);
        else host.leaveShadow(wave, damage, true, STARFALL_HEIGHT);
    }
}

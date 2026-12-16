package com.celestialascent.ascendant.finale;

import com.celestialascent.ascendant.AscendantDamage;
import com.celestialascent.ascendant.FirstAscendant;
import com.celestialascent.ascendant.realm.ElementsRealm.Element;
import com.celestialascent.ascendant.realm.RealmHost;
import com.celestialascent.boss.BossAttack;
import com.celestialascent.boss.SafePush;
import com.celestialascent.boss.Telegraph;
import com.celestialascent.boss.WarningZone;
import com.celestialascent.zenith.Realm;
import com.celestialascent.zenith.ZenithArena;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static com.celestialascent.ascendant.KnightMotion.flat;

/**
 * His giant variants of his realms' moves (spec §2.4): Fourfold Cascade, Starfall, Blink Chain and Void Grasp, each its
 * own attack, made for the islands and the giant (decision G). On a throne they read the islands' geometry
 * (ZenithArena); off one, positions round his target (decision F). The islands a move takes beside its target's are
 * {@link #islandsBeside}: for a target on the central island those nearest the target's own spot, so no side of the
 * islands is always spared.
 * <p>Every hit lands inside a warning that stands on its tick, the cascade's storm jump too: it jumps only to a player
 * standing in one of the cascade's circles whose warning still stands (the storm's own or the magma's after it). At
 * the giant's scale the next island lies 3 blocks off, within the storm's reach of 6, and B3a's free jump would strike
 * a player there under no warning; B3a's own cascade keeps it.
 */
public final class GiantMoves extends FinaleMoves {
    public GiantMoves(FinaleHost host) {
        super(host);
    }

    /**
     * Fourfold Cascade, giant: CASCADE_CIRCLES circles, one per element (frost, tide, storm, magma), one every
     * CASCADE_EVERY ticks from the impact, each an island's size: the target's island and the three beside it
     * ({@link #islandsBeside}), each circle its island's radius and CASCADE_RIM more (an island's outermost blocks
     * reach half a block past its radius, a column counting by its centre, so the warning covers all of its top); off a
     * throne the target and three spots OUTER_DISTANCE round it, OUTER_RADIUS each.
     */
    public static final int CASCADE_WINDUP = 24, CASCADE_EVERY = 10, CASCADE_ACTIVE = 32, CASCADE_RECOVERY = 14, CASCADE_CIRCLES = 4;
    public static final double CASCADE_RIM = 0.5;
    /**
     * Starfall, giant: STARFALL_WAVES waves, one every STARFALL_EVERY ticks from the impact; a circle of STARFALL_RADIUS
     * under each enemy player its stars can reach: on a throne each in the arena over the target's island or the two
     * beside it ({@link #islandsBeside}), STARFALL_SCATTER more at random on each of those islands; off a throne each
     * within STARFALL_REACH of him. Its stars fall through STARFALL_HEIGHT of air: a flier higher over the floor gets no
     * circle, as none could strike them.
     */
    public static final int STARFALL_WINDUP = 18, STARFALL_EVERY = 14, STARFALL_ACTIVE = 30, STARFALL_RECOVERY = 14, STARFALL_WAVES = 3, STARFALL_SCATTER = 2;
    public static final double STARFALL_RADIUS = 3, STARFALL_HEIGHT = 24, STARFALL_REACH = 40;
    /**
     * Blink Chain, giant: BLINKS blinks, one every BLINK_EVERY ticks from the impact, to points at his hover height over
     * the target's island (its spot nearest the target) and the two islands beside it (off a throne: over the target and
     * BLINK_SPREAD to either side of it, across his aim), each cutting the warned ground line from where he was (BLINK_HALF
     * to each side), up his body. The chain runs only as far as his body fits at its points when it is planned.
     */
    public static final int BLINK_WINDUP = 20, BLINK_EVERY = 10, BLINK_ACTIVE = 24, BLINK_RECOVERY = 18, BLINKS = 3;
    public static final double BLINK_HALF = 1.5, BLINK_SPREAD = 10;
    /**
     * Void Grasp, giant: GRASP_PULL ticks of pull from the impact, then the slash, a circle of GRASP_RADIUS round its
     * centre, up his body. Its centre is the floor under him as it begins, on a throne on the nearest island
     * ({@link #graspCentre}). The pull takes every enemy standing within GRASP_REACH (flat) of the centre, the drawn
     * ring's reach, and every flier within GRASP_REACH of his body. The pull a tick ({@link #graspPull}) is the
     * sprintable pull of GRASP_LAND_PULL ({@link SafePush#sprintablePull}): on most ground it settles at 0.1127, between a
     * walk's push (0.098) and a sprint's (0.127); a flier's settles at 0.9 of its own sprinting flight; a glider is not
     * pulled.
     */
    public static final int GRASP_WINDUP = 14, GRASP_PULL = 60, GRASP_ACTIVE = 62, GRASP_RECOVERY = 16;
    public static final double GRASP_REACH = 20, GRASP_RADIUS = 9, GRASP_LAND_PULL = 0.0937;
    /** The shares of a grounded victim's velocity the grasp tries in turn, the whole first ({@link #keptOnGround}). */
    private static final double[] KEPT_SHARES = {1, 0.75, 0.5, 0.3, 0.15};

    /** The running cascade's circles (centre, radius) and whom it struck (each player once over all of them). */
    private final Vec3[] cascade = new Vec3[CASCADE_CIRCLES];
    private final double[] cascadeRadius = new double[CASCADE_CIRCLES];
    private Set<UUID> cascadeHits = new HashSet<>();
    /** The running starfall: its islands (none off a throne), its next wave's spots and the waves it has struck. */
    private List<Integer> starIslands = List.of();
    private final List<Vec3> starfallSpots = new ArrayList<>();
    private int starfallWaves;
    /**
     * The running blink chain: his start and its three points, its three cuts and their warnings, how far up each cut's
     * column reaches (his body as it passes), how many cuts it planned (the points his body fit at when it was planned,
     * up to the first that did not) and whether the chain has broken off.
     */
    private final Vec3[] blinkTo = new Vec3[BLINKS + 1];
    private final Telegraph[] blinkCuts = new Telegraph[BLINKS];
    private final WarningZone[] blinkWarnings = new WarningZone[BLINKS];
    private final double[] blinkUp = new double[BLINKS];
    private int blinkPlanned;
    private boolean blinkStopped;
    /** The running grasp's centre ({@link #graspCentre}), fixed as it began. */
    private Vec3 grasp = Vec3.ZERO;

    /** The {@code n} islands nearest island {@code k} by their centres (k left out), nearest first, ties to the lower index. */
    public static List<Integer> nearestIslands(int k, int n) {
        Vec3 o = ZenithArena.islandCentre(k);
        List<Integer> others = new ArrayList<>();
        for (int j = 0; j < ZenithArena.ISLANDS; j++) if (j != k) others.add(j);
        others.sort(Comparator.<Integer>comparingLong(j -> Math.round(ZenithArena.islandCentre(j).distanceTo(o) * 1000)).thenComparingInt(j -> j));
        return List.copyOf(others.subList(0, Math.min(n, others.size())));
    }

    /**
     * The {@code n} islands a giant move takes beside island {@code k}, its target's, for a target at (dx, dz) from C's
     * column centre: an outer island's nearest ({@link #nearestIslands}); the central island's the outer islands nearest
     * the target's own spot, ties (all six lie OUTER_DISTANCE from C) broken at random by {@code random}, so neither a
     * target at C nor one anywhere on the central island leaves the same islands always spared. Nearest first.
     */
    public static List<Integer> islandsBeside(int k, int n, double dx, double dz, RandomSource random) {
        if (k != 0) return nearestIslands(k, n);
        List<Integer> outer = new ArrayList<>();
        for (int j = 1; j < ZenithArena.ISLANDS; j++) outer.add(j);
        for (int i = outer.size() - 1; i > 0; i--) Collections.swap(outer, i, random.nextInt(i + 1));
        // A stable sort: ties keep the shuffled order.
        outer.sort(Comparator.comparingLong(j -> Math.round(Math.hypot(dx - ZenithArena.islandCentre(j).x, dz - ZenithArena.islandCentre(j).z) * 1000)));
        return List.copyOf(outer.subList(0, Math.min(n, outer.size())));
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
                    for (int j = 0; j < CASCADE_CIRCLES; j++) {
                        host.telegraph(Telegraph.circle(cascade[j], cascadeRadius[j]), Element.values()[j].colour, untilHitAt(CASCADE_WINDUP + j * CASCADE_EVERY));
                    }
                    host.playSound(SoundEvents.EVOKER_PREPARE_SUMMON, 2f, 0.7f);
                })
                .onImpact((b, t, i) -> cascadeCircle(0))
                .onTick((b, t, i) -> {
                    int k = i - CASCADE_WINDUP;
                    if (k > 0 && k % CASCADE_EVERY == 0 && k / CASCADE_EVERY < CASCADE_CIRCLES) cascadeCircle(k / CASCADE_EVERY);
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

        // Three blinks from island to island, each cutting a warned line along his way: his body passing, a blow.
        attacks.add(BossAttack.of("blink_chain_giant").phases(FirstAscendant.ASCENDED, FirstAscendant.ASCENDED)
                .range(0, 48).cooldown(200).weight(8).noAnimation()
                .windup(BLINK_WINDUP).active(BLINK_ACTIVE).recovery(BLINK_RECOVERY)
                .onStart((b, t, i) -> {
                    begin(i);
                    placeBlinks(t);
                    blinkStopped = false;
                    double height = host.boss().getBbHeight();
                    for (int k = 0; k < BLINKS; k++) {
                        blinkCuts[k] = Telegraph.line(ground(blinkTo[k]), ground(blinkTo[k + 1]), BLINK_HALF);
                        blinkUp[k] = Math.max(blinkTo[k].y, blinkTo[k + 1].y) - blinkCuts[k].origin().y + height + 1;
                        // only the cuts to the points he can reach are warned
                        blinkWarnings[k] = k < blinkPlanned ? host.telegraph(blinkCuts[k], Realm.ENDER.colour(), untilHitAt(BLINK_WINDUP + k * BLINK_EVERY)) : null;
                    }
                })
                .onImpact((b, t, i) -> blink(0))
                .onTick((b, t, i) -> {
                    int k = i - BLINK_WINDUP;
                    if (k > 0 && k % BLINK_EVERY == 0 && k / BLINK_EVERY < BLINKS) blink(k / BLINK_EVERY);
                }));

        // He pulls every player near toward him, fliers too, for 3 seconds, then slashes round him, up his body.
        attacks.add(BossAttack.of("void_grasp_giant").phases(FirstAscendant.ASCENDED, FirstAscendant.ASCENDED)
                .range(0, GRASP_REACH).cooldown(240).weight(8).noAnimation()
                .windup(GRASP_WINDUP).active(GRASP_ACTIVE).recovery(GRASP_RECOVERY)
                .onStart((b, t, i) -> {
                    begin(i);
                    grasp = graspCentre();
                    host.telegraph(Telegraph.ring(grasp, GRASP_REACH - 0.4, GRASP_REACH), Realm.VOID.colour());
                    host.hint("void_grasp");
                })
                // The slash's circle stands, filling, over the 3 s of the pull until the slash.
                .onImpact((b, t, i) -> host.telegraph(graspCircle(), Realm.VOID.colour(), untilHitAt(GRASP_WINDUP + GRASP_PULL)))
                .onTick((b, t, i) -> {
                    int k = i - GRASP_WINDUP;
                    if (k >= 0 && k < GRASP_PULL) graspPullTick();
                    else if (k == GRASP_PULL) graspSlash();
                }));
    }

    /** {@link #islandsBeside} island {@code k0} for target {@code t}, ties broken by his random source. */
    private List<Integer> beside(int k0, int n, LivingEntity t) {
        BlockPos c = host.finale().centre();
        return islandsBeside(k0, n, t.getX() - (c.getX() + 0.5), t.getZ() - (c.getZ() + 0.5), host.getRandom());
    }

    /** The cascade's circles: the target's island and the three beside it, past each island's rim; off a throne round the target. */
    private void placeCascade(LivingEntity t) {
        int k0 = islandOf(t);
        if (k0 >= 0) {
            List<Integer> islands = new ArrayList<>(List.of(k0));
            islands.addAll(beside(k0, CASCADE_CIRCLES - 1, t));
            for (int j = 0; j < CASCADE_CIRCLES; j++) {
                cascade[j] = islandFloor(islands.get(j));
                cascadeRadius[j] = ZenithArena.islandRadius(islands.get(j)) + CASCADE_RIM;
            }
            return;
        }
        Vec3 at = ground(t.position()), aim = flat(host.position(), t.position());
        cascade[0] = at;
        cascadeRadius[0] = ZenithArena.OUTER_RADIUS;
        for (int j = 1; j < CASCADE_CIRCLES; j++) {
            cascade[j] = ground(at.add(aim.yRot((float) Math.toRadians(90 * j)).scale(ZenithArena.OUTER_DISTANCE)));
            cascadeRadius[j] = ZenithArena.OUTER_RADIUS;
        }
    }

    /**
     * Cascade circle j: its element erupts from the floor (a hazard), each player once over all the circles, the element
     * riding on each hit that lands (out of the circle for the tide; the storm's jump only into a circle still warned:
     * {@link #inWarnedCircle}); the last circle is the shadow a charged run leaves.
     */
    private void cascadeCircle(int j) {
        Element el = Element.values()[j];
        Telegraph circle = Telegraph.circle(cascade[j], cascadeRadius[j]);
        float damage = shadowed() ? AscendantDamage.CASCADE_GIANT_SHADOWED : AscendantDamage.CASCADE_GIANT;
        for (LivingEntity e : host.enemiesIn(circle)) {
            if (host.land(e, damage, cascadeHits, true) == RealmHost.Landing.LANDED) host.elementOn(el, e, damage, cascade[j], p -> inWarnedCircle(p, j));
        }
        host.dust(cascade[j].add(0, 0.3, 0), el.colour, 40, cascadeRadius[j] * 0.5);
        host.playSound(SoundEvents.GENERIC_EXPLODE.value(), 2f, 1.2f);
        if (j == CASCADE_CIRCLES - 1) host.leaveShadow(circle, damage, true, 0);
    }

    /**
     * Whether {@code p} stands in a cascade circle whose warning still stands on circle {@code j}'s tick: circle j's own
     * (it stands on its hit) or a later one's (each stands to its own hit); an earlier circle's has gone.
     */
    private boolean inWarnedCircle(Player p, int j) {
        for (int i = j; i < CASCADE_CIRCLES; i++) if (Telegraph.circle(cascade[i], cascadeRadius[i]).contains(p.position())) return true;
        return false;
    }

    /** The starfall's islands: the target's and the two beside it; none off a throne (then every player near is followed). */
    private List<Integer> starIslands(LivingEntity t) {
        int k0 = islandOf(t);
        if (k0 < 0) return List.of();
        List<Integer> out = new ArrayList<>(List.of(k0));
        out.addAll(beside(k0, 2, t));
        return List.copyOf(out);
    }

    /**
     * The next wave's circles, their warning standing to its fall on attack tick {@code hit}: one under each enemy player
     * its stars can reach ({@link #starsReach}): on a throne each in the arena over the starfall's islands, however far
     * from him, and a few at random on each of those islands; off a throne each within STARFALL_REACH of him.
     */
    private void markStarfall(int hit) {
        starfallSpots.clear();
        List<Player> players = host.finale().onThrone() ? host.finale().playersInArena() : host.playersNear(STARFALL_REACH);
        for (Player p : players) {
            if (!host.isEnemy(p)) continue;
            if (!starIslands.isEmpty() && !starIslands.contains(islandOf(p))) continue;
            Vec3 under = ground(p.position());
            if (starsReach(p, under)) starfallSpots.add(under);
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
     * Whether the stars falling into a circle on {@code under} can reach {@code p} there: the column a wave strikes
     * (CelestialBoss.enemiesInColumn), from Telegraph.HEIGHT_RANGE under the floor to STARFALL_HEIGHT over it. A flier
     * above it gets no circle, a warning that could never strike (flying that high is a fair dodge).
     */
    private static boolean starsReach(Player p, Vec3 under) {
        double dy = p.getY() - under.y;
        return dy >= -Telegraph.HEIGHT_RANGE && dy < STARFALL_HEIGHT;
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

    /**
     * The chain's points, at his hover height ({@link FinaleMotion#HOVER_HEIGHT}) inside his bounds: over the target's
     * island (its spot nearest the target, {@link Finale#islandSpot}) and the two islands beside it ({@link #islandsBeside}),
     * over their centres; off a throne over the target and {@link #BLINK_SPREAD} to either side of it, across his aim.
     * As the knight's chain is planned, the chain runs only to the points his body fits at now: it is shortened at the
     * first that does not (a pillar off a throne, a block built on a throne), and only the cuts to the points before it
     * are warned and made ({@link #blinkPlanned}).
     */
    private void placeBlinks(LivingEntity t) {
        FinaleMotion m = host.finale().motion();
        blinkTo[0] = host.position();
        int k0 = islandOf(t);
        if (k0 >= 0) {
            List<Integer> next = beside(k0, 2, t);
            blinkTo[1] = m.clamp(host.finale().islandSpot(k0, t.position()).add(0, FinaleMotion.HOVER_HEIGHT, 0));
            blinkTo[2] = m.clamp(islandFloor(next.get(0)).add(0, FinaleMotion.HOVER_HEIGHT, 0));
            blinkTo[3] = m.clamp(islandFloor(next.get(1)).add(0, FinaleMotion.HOVER_HEIGHT, 0));
        } else {
            Vec3 at = ground(t.position()), aim = flat(host.position(), t.position()), across = new Vec3(-aim.z, 0, aim.x);
            blinkTo[1] = m.clamp(at.add(0, FinaleMotion.HOVER_HEIGHT, 0));
            blinkTo[2] = m.clamp(at.add(across.scale(BLINK_SPREAD)).add(0, FinaleMotion.HOVER_HEIGHT, 0));
            blinkTo[3] = m.clamp(at.subtract(across.scale(BLINK_SPREAD)).add(0, FinaleMotion.HOVER_HEIGHT, 0));
        }
        blinkPlanned = 0;
        while (blinkPlanned < BLINKS && bodyFitsAt(blinkTo[blinkPlanned + 1])) blinkPlanned++;
    }

    /** Whether his body, as it is now, fits with its feet at {@code to}: nothing that collides in its box there. */
    private boolean bodyFitsAt(Vec3 to) {
        return host.level().noCollision(host.boss(), host.getBoundingBox().move(to.subtract(host.position())));
    }

    /**
     * Blink k (announced: CelestialBoss.teleportTo), one of the cuts the chain planned: where his body fits at the next
     * point he appears there and cuts the line from where he was, each enemy in its column up his body once (a blow); its
     * last planned line is the shadow a charged run leaves. Where it does not fit (a block put there since the warning),
     * the chain breaks off where he is: no blink and no cut, this one or any after it (each would cut a line from a point
     * he never reached), and the warnings of the cuts that will not come are taken away.
     */
    private void blink(int k) {
        if (blinkStopped || k >= blinkPlanned) return;
        Vec3 to = blinkTo[k + 1];
        if (!bodyFitsAt(to)) {
            blinkStopped = true;
            for (int j = k; j < BLINKS; j++) {
                if (blinkWarnings[j] != null && !blinkWarnings[j].isRemoved()) blinkWarnings[j].discard();
            }
            host.dust(host.position().add(0, host.boss().getBbHeight() / 2, 0), Realm.ENDER.colour(), 20, 1.0);
            host.playSound(SoundEvents.FIRE_EXTINGUISH, 1f, 0.6f);
            return;
        }
        host.particles(ParticleTypes.REVERSE_PORTAL, host.position().add(0, host.boss().getBbHeight() / 2, 0), 30, 1.0);
        host.teleportTo(to.x, to.y, to.z);
        host.setDeltaMovement(Vec3.ZERO);
        float damage = shadowed() ? AscendantDamage.BLINK_GIANT_SHADOWED : AscendantDamage.BLINK_GIANT;
        Set<UUID> pattern = new HashSet<>();
        for (LivingEntity e : host.enemiesInColumn(blinkCuts[k], blinkUp[k])) host.hit(e, damage, pattern, false);
        host.playSound(SoundEvents.ENDERMAN_TELEPORT, 2f, 0.6f);
        if (k == blinkPlanned - 1) host.leaveShadow(blinkCuts[k], damage, false, blinkUp[k]);
    }

    private Telegraph graspCircle() {
        return Telegraph.circle(grasp, GRASP_RADIUS);
    }

    /**
     * The grasp's centre as it begins: the floor under him; on a throne the nearest island's floor to that point
     * ({@link Finale#islandSpot} on the island whose disc lies nearest it), so it never lies over a seam or the void
     * (LANE-GUIDE trap 10: a pull's centre must not), wherever he hovers.
     */
    private Vec3 graspCentre() {
        Vec3 under = ground(host.position());
        int k = islandAt(under);
        return k >= 0 ? host.finale().islandSpot(k, under) : under;
    }

    /**
     * One tick of the giant grasp's pull ({@link #graspPull}) on every player and mob it reaches: standing, within
     * {@link #GRASP_REACH} (flat) of its centre, in its ring's zone over the floor (the drawn ring is the exact reach on the
     * floor, however high he hovers); flying, within {@link #GRASP_REACH} of his body. A flier is pushed. A grounded one's
     * whole velocity with the pull is kept on its ground ({@link #keptOnGround}) and set.
     */
    private void graspPullTick() {
        Vec3 body = host.position().add(0, host.boss().getBbHeight() / 2, 0);
        List<LivingEntity> reached = new ArrayList<>();
        for (LivingEntity e : host.enemiesIn(Telegraph.circle(grasp, GRASP_REACH))) if (!FinaleMotion.aloft(e)) reached.add(e);
        for (LivingEntity e : host.enemiesIn(body, GRASP_REACH)) if (FinaleMotion.aloft(e)) reached.add(e);
        for (LivingEntity e : reached) {
            if (!(e instanceof Player) && !(e instanceof Mob)) continue;
            Vec3 v = graspPull(e, body, grasp);
            if (v.lengthSqr() < 1e-10) continue;
            if (FinaleMotion.aloft(e)) {
                e.push(v.x, v.y, v.z);
            } else {
                Vec3 u = e.getDeltaMovement(), kept = keptOnGround(e, new Vec3(u.x + v.x, 0, u.z + v.z));
                e.setDeltaMovement(kept.x, u.y, kept.z);
                e.hasImpulse = true;
            }
            e.hurtMarked = true;
        }
    }

    /**
     * A grounded victim's whole velocity across, its own drift and this tick's pull ({@code v}), kept on its ground
     * (LANE-GUIDE trap 10 and its rule for a push after a hit: judge the velocity the push lands on, not the push alone):
     * {@code v} itself where the drift comes to rest on safe ground ({@link SafePush#safeGround}), judged {@code v / (1 - f)}
     * ahead with its friction f ({@link SafePush#pullFriction}; the drag lets it carry no farther), else the first of 3/4,
     * 1/2, 0.3 and 0.15 of it that does, else none. A pull judged one tick of itself ahead slides a player standing at an
     * island's edge off it once the server judges where their client stood two ticks ago (a round trip of 100 ms), riding
     * the drift the pull has built; judged so, they stay on their island with a round trip of three ticks (150 ms).
     */
    private static Vec3 keptOnGround(LivingEntity e, Vec3 v) {
        double f = Mth.clamp(SafePush.pullFriction(e), SafePush.MIN_PULL_FRICTION, SafePush.MAX_PULL_FRICTION);
        for (double s : KEPT_SHARES) {
            Vec3 w = v.scale(s);
            if (SafePush.safeGround(e.level(), e.getX() + w.x / (1 - f), e.getZ() + w.z / (1 - f), e.getY())) return w;
        }
        return Vec3.ZERO;
    }

    /**
     * The giant grasp's pull on {@code e} this tick (decision G: a sprinter escapes, a walker does not): the sprintable
     * pull of {@link #GRASP_LAND_PULL} ({@link SafePush#sprintablePull}, LANE-GUIDE trap 10: a pull a tick settles at
     * {@code p f / (1 - f)} with the victim's friction; on most ground at 0.1127, between a walk's push and a sprint's;
     * never past 0.9 of the victim's own sprinting push where it is, so on ice, in water, in a jump a sprinter still gets
     * away). A flier: toward his {@code body}, up or down too; across, its sprinting flight gets away and its plain flight
     * does not, while a flier straight above or below him gets away with its plain flight: creative flight keeps only 0.6
     * of its vertical speed a tick, so the pull's vertical part settles at 1.5 times itself, at most 0.013 a tick, under a
     * tenth of a flier's own climb or dive (0.15). On the ground: toward {@code ground} (the grasp's centre, on an island's
     * floor), this tick's pull made safe ({@link SafePush#of}); the pull's tick then keeps the victim's whole velocity on
     * its ground ({@link #keptOnGround}), so it never draws a standing player off solid ground. None for a glider or a
     * passenger (its vehicle is pulled), nor within 1.5 of the centre. Public for the tests.
     */
    public static Vec3 graspPull(LivingEntity e, Vec3 body, Vec3 ground) {
        double s = SafePush.sprintablePull(e, GRASP_LAND_PULL);
        if (s <= 0) return Vec3.ZERO;
        if (FinaleMotion.aloft(e)) {
            Vec3 to = body.subtract(e.position().add(0, e.getBbHeight() / 2, 0));
            return to.lengthSqr() < 1.5 * 1.5 ? Vec3.ZERO : to.normalize().scale(s);
        }
        Vec3 to = new Vec3(ground.x - e.getX(), 0, ground.z - e.getZ());
        if (to.lengthSqr() < 1.5 * 1.5) return Vec3.ZERO;
        Vec3 v = SafePush.of(e, to.normalize().scale(s));
        return new Vec3(v.x, 0, v.z);
    }

    /** The slash round the grasp's centre (its circle), up his body (28 once, a blow), and the shadow a charged run leaves. */
    private void graspSlash() {
        Telegraph circle = graspCircle();
        double up = host.getY() - grasp.y + host.boss().getBbHeight();
        float damage = shadowed() ? AscendantDamage.GRASP_GIANT_SHADOWED : AscendantDamage.GRASP_GIANT;
        Set<UUID> pattern = new HashSet<>();
        for (LivingEntity e : host.enemiesInColumn(circle, up)) host.hit(e, damage, pattern, false);
        host.leaveShadow(circle, damage, false, up);
        for (int a = 0; a < 360; a += 12) {
            host.dust(grasp.add(new Vec3(0, 0, GRASP_RADIUS).yRot((float) Math.toRadians(a))).add(0, 1, 0), Realm.VOID.colour(), 2, 0.1);
        }
        host.playSound(SoundEvents.WARDEN_ATTACK_IMPACT, 3f, 0.5f);
    }
}

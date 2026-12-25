package com.celestialascent.ascendant.finale;

import com.celestialascent.ascendant.AscendantDamage;
import com.celestialascent.ascendant.FirstAscendant;
import com.celestialascent.ascendant.realm.RealmHost;
import com.celestialascent.boss.BossAttack;
import com.celestialascent.boss.SafePush;
import com.celestialascent.boss.Telegraph;
import com.celestialascent.core.Fx2;
import com.celestialascent.core.Fx2Hits;
import com.celestialascent.zenith.Realm;
import com.celestialascent.zenith.ZenithArena;
import com.celestialascent.zenith.ZenithBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static com.celestialascent.ascendant.KnightMotion.flat;

/**
 * His ascended form's own moves (spec §2.4): Wing Gale and Crown Dive, and their combo {@link #COMBO}; Shadow Echo, which
 * charges his next three attacks to leave shadows ({@link Finale#startRun}); Four Realm Beam, a sweep across the islands
 * and the air above them, its warning running ahead of it.
 */
public final class AscendedMoves extends FinaleMoves {
    public AscendedMoves(FinaleHost host) {
        super(host);
    }

    public static final List<String> SKY_MOVES = List.of("wing_gale", "crown_dive");
    /** Wing Gale, then Crown Dive (spec §2.4). */
    public static final String COMBO = "ascended_onslaught";

    /**
     * Wing Gale: a cone of {@link #GALE_HALF_ANGLE} and reach {@link #GALE_REACH} on the ground under him toward his target;
     * started at a target within GALE_START (his hover spot lies about 9.4 off), its cone's reach and a little more, as the
     * target may close in during the windup.
     */
    public static final int GALE_WINDUP = 16, GALE_ACTIVE = 4, GALE_RECOVERY = 16;
    public static final double GALE_REACH = 14, GALE_HALF_ANGLE = 40, GALE_START = GALE_REACH + 2;
    /**
     * Its push on a player it lands on, away from him: a flier or glider GALE_PUSH_AIR a tick (it keeps 0.91 of it a tick in
     * the air: some 10 blocks); a grounded one GALE_PUSH_GROUND with a lift of GALE_LIFT (some 10 blocks over a flat floor),
     * shortened by SafePush to land on ground.
     */
    public static final double GALE_PUSH_AIR = 0.9, GALE_PUSH_GROUND = 1.35, GALE_LIFT = 0.45;
    /**
     * Crown Dive: he rises {@link #DIVE_RISE_HEIGHT} over its first DIVE_RISE ticks, holds, and plunges in the last
     * DIVE_PLUNGE ticks of its windup; a circle of DIVE_RADIUS, its hits DIVE_UP above the floor; a landing within
     * DIVE_LAND of its goal strikes, a farther one fizzles (a block kept him from it, or his bounds did). He stays low
     * through its long recovery.
     */
    public static final int DIVE_WINDUP = 28, DIVE_RISE = 14, DIVE_PLUNGE = 6, DIVE_ACTIVE = 4, DIVE_RECOVERY = 24;
    public static final double DIVE_RADIUS = 6, DIVE_RISE_HEIGHT = 4, DIVE_UP = 6, DIVE_LAND = 1.5;
    /** Shadow Echo: three charges, not cast while one is left. */
    public static final int ECHO_WINDUP = 16, ECHO_ACTIVE = 4, ECHO_RECOVERY = 12, ECHO_CHARGES = 3;
    /**
     * Four Realm Beam: its foot runs BEAM_SWEEP ticks along a path 2 x BEAM_HALF_PATH long through his target's spot,
     * across his aim from his right to his left, as his blade sweeps it (the clip's forehand,
     * tools/art/bosses/first_ascendant_anims.py anim_four_realm_beam); each tick's warning line (BEAM_WARN_HALF to each
     * side) is drawn BEAM_LEAD ticks ahead, the path's opening (the first BEAM_LEAD + 1 lines) as the move starts, so each
     * spot is warned at least BEAM_LEAD ticks and the sweep's start from the move's first tick; a body within BEAM_RADIUS
     * of the beam is struck; the beam leaves his chest at BEAM_CHEST of his height; a quarter of the sweep in each realm's
     * colour.
     */
    public static final int BEAM_WINDUP = 20, BEAM_SWEEP = 40, BEAM_RECOVERY = 20, BEAM_LEAD = 14, BEAM_QUARTER = 10;
    public static final double BEAM_HALF_PATH = 16, BEAM_RADIUS = 1.0, BEAM_WARN_HALF = 1.5, BEAM_CHEST = 0.7;
    /**
     * A sweep tick's warning line runs from his column to the foot only while they lie at least this far apart (flat), well
     * above the shortest line a warning zone takes (0.1); nearer, it runs along the path through the foot ({@link #warnBeam}).
     */
    public static final double BEAM_LINE_MIN = 0.5;
    /**
     * The drawn beam ({@link #drawnBeam}): its glow BEAM_GLOW wide, so its hit radius as drawn (its core and half its
     * glow, Fx2Hits.beamRadius) is the hit's own, BEAM_RADIUS, and the glow reaches no wider than the warning line.
     * Each quarter's beam is started whole (BEAM_FX_AGO ticks old: shot out to its end and swollen to its width), and
     * lives 10 ticks longer than the longest quarter's hits, so it thins only after them (it is stopped before).
     */
    public static final double BEAM_GLOW = BEAM_RADIUS * 1.5;
    public static final int BEAM_FX_AGO = 6, BEAM_FX_TICKS = BEAM_FX_AGO + BEAM_QUARTER + 1 + 10;

    /** The running move's flat direction, held while it runs. */
    private Vec3 aim = new Vec3(0, 0, 1);
    /** The running gale's cone, as its warning was drawn. */
    private Telegraph gale = Telegraph.circle(Vec3.ZERO, 1);
    /**
     * The running dive: its island (-1 off a throne), its spot and circle, his start, his height and his landing, and
     * whether his bounds keep that landing from its spot ({@link #clampedDive}: only off a throne).
     */
    private int diveIsland = -1;
    private Vec3 diveSpot = Vec3.ZERO, diveFrom = Vec3.ZERO, diveHigh = Vec3.ZERO, diveLanding = Vec3.ZERO;
    private boolean diveClamped;
    /**
     * The running beam: his column on its path's plane (where its warning lines start), its path's ends, his chest, each
     * sweep tick's warning line, whom it struck.
     */
    private Vec3 beamApex = Vec3.ZERO, beamFrom = Vec3.ZERO, beamTo = Vec3.ZERO, beamChest = Vec3.ZERO;
    private final Telegraph[] beamLines = new Telegraph[BEAM_SWEEP + 1];
    private Set<UUID> beamHits = new HashSet<>();
    private Fx2.Handle beamFx = Fx2.Handle.NONE;

    @Override
    public void registerMoves(List<BossAttack> attacks) {
        // A gale from his wings: a cone toward his target, its column to his head (on a throne under the islands too, its
        // cone drawn over their gaps, and up to the ceiling's hold); a blow, and a push away from him.
        attacks.add(BossAttack.of("wing_gale").phases(FirstAscendant.ASCENDED, FirstAscendant.ASCENDED)
                .range(0, GALE_START).cooldown(100).weight(12)
                .windup(GALE_WINDUP).active(GALE_ACTIVE).recovery(GALE_RECOVERY)
                .onStart((b, t, i) -> {
                    begin(i);
                    aim = flat(host.position(), t.position());
                    gale = column(Telegraph.cone(ground(host.position()), aim, GALE_HALF_ANGLE, GALE_REACH));
                    host.telegraph(gale, FirstAscendant.GOLD);
                    host.playSound(SoundEvents.ENDER_DRAGON_FLAP, 2f, 0.6f);
                })
                .onTick((b, t, i) -> {
                    if (i < GALE_WINDUP) host.holdFacing(host.position().add(aim));
                })
                .onImpact((b, t, i) -> galeStrike()));

        // He picks his target's island, rises, and dives onto it: a large circle on its floor; the island shakes.
        attacks.add(BossAttack.of("crown_dive").phases(FirstAscendant.ASCENDED, FirstAscendant.ASCENDED)
                .range(0, 48).cooldown(160).weight(10)
                .windup(DIVE_WINDUP).active(DIVE_ACTIVE).recovery(DIVE_RECOVERY)
                // Not picked for a spot his bounds keep him from (only off a throne): he would spend the move on nothing.
                .when((b, t) -> !clampedDive(diveSpot(t, islandOf(t))))
                .onStart((b, t, i) -> {
                    begin(i);
                    diveIsland = islandOf(t);
                    diveSpot = diveSpot(t, diveIsland);
                    diveFrom = host.position();
                    diveHigh = host.finale().motion().clamp(diveFrom.add(0, DIVE_RISE_HEIGHT, 0));
                    diveLanding = diveLandingFor(diveSpot);
                    // A forced dive or a combo's link may still start at such a spot: it fizzles where his bounds stop
                    // him, so no circle is drawn for it.
                    diveClamped = clampedDive(diveSpot);
                    if (!diveClamped) host.telegraph(Telegraph.circle(diveSpot, DIVE_RADIUS), FirstAscendant.GOLD);
                    host.playSound(SoundEvents.PHANTOM_FLAP, 2f, 0.5f);
                })
                .onTick((b, t, i) -> {
                    int plunge = DIVE_WINDUP - DIVE_PLUNGE;
                    if (i < DIVE_RISE) toward(diveFrom.lerp(diveHigh, Finale.smooth((i + 1) / (double) DIVE_RISE)));
                    else if (i >= plunge && i < DIVE_WINDUP) toward(diveHigh.lerp(diveLanding, (i - plunge + 1) / (double) DIVE_PLUNGE));
                    if (i < DIVE_WINDUP) host.holdFacing(diveSpot);
                })
                .onImpact((b, t, i) -> diveImpact()));

        // A self-buff: his next three attacks each leave a shadow that strikes again 40 ticks later (the Void realm's trail).
        attacks.add(BossAttack.of("shadow_echo").phases(FirstAscendant.ASCENDED, FirstAscendant.ASCENDED)
                .range(0, 48).cooldown(500).weight(6)
                .windup(ECHO_WINDUP).active(ECHO_ACTIVE).recovery(ECHO_RECOVERY)
                .when((b, t) -> host.finale().shadowCharges() == 0)
                .onStart((b, t, i) -> {
                    begin(i, false);
                    host.playSound(SoundEvents.WARDEN_SONIC_CHARGE, 2f, 0.7f);
                })
                .onImpact((b, t, i) -> {
                    host.finale().chargeShadows(ECHO_CHARGES);
                    double r = host.boss().getBbWidth() / 2 + 0.8;
                    for (int a = 0; a < 360; a += 30) {
                        Vec3 at = host.position().add(new Vec3(0, 0, r).yRot((float) Math.toRadians(a))).add(0, host.boss().getBbHeight() * 0.3, 0);
                        host.particles(ParticleTypes.SQUID_INK, at, 3, 0.2);
                    }
                    host.playSound(SoundEvents.WARDEN_SONIC_BOOM, 1.5f, 0.6f);
                }));

        // A beam in the four realms' colours sweeps across the islands, a warning line running ahead of it: a hazard (it
        // sweeps a path, aimed at no player), through the air as on the floor.
        attacks.add(BossAttack.of("four_realm_beam").phases(FirstAscendant.ASCENDED, FirstAscendant.ASCENDED)
                .range(0, 48).cooldown(200).weight(9).persists()
                .windup(BEAM_WINDUP).active(BEAM_SWEEP + 1).recovery(BEAM_RECOVERY)
                .onStart((b, t, i) -> {
                    begin(i);
                    aim = flat(host.position(), t.position());
                    // The path lies level on his target's floor, through its spot: on a throne that is every island's
                    // floor (C.y); off one the ground 16 blocks aside would tilt it into or above the floor it crosses.
                    // Its warning lines lie on that plane too, from his column, where a player near the path sees them.
                    // It runs from his right (across his aim: facing south, +z, his right is west) to his left, with the
                    // blade's forehand sweep.
                    Vec3 spot = ground(t.position()), right = new Vec3(-aim.z, 0, aim.x);
                    beamApex = new Vec3(host.getX(), spot.y, host.getZ());
                    beamFrom = spot.add(right.scale(BEAM_HALF_PATH));
                    beamTo = spot.subtract(right.scale(BEAM_HALF_PATH));
                    Arrays.fill(beamLines, null);
                    beamHits = new HashSet<>();
                    for (int k = 0; k <= BEAM_LEAD; k++) warnBeam(k); // the path's opening, from the first tick
                    host.playSound(SoundEvents.BEACON_ACTIVATE, 3f, 0.6f);
                })
                .onTick((b, t, i) -> {
                    int ahead = i - (BEAM_WINDUP - BEAM_LEAD); // the sweep tick whose line is drawn now, BEAM_LEAD ahead
                    if (ahead > BEAM_LEAD && ahead <= BEAM_SWEEP) warnBeam(ahead);
                    int k = i - BEAM_WINDUP;
                    if (k >= 0 && k <= BEAM_SWEEP) sweep(k);
                    if (i < BEAM_WINDUP) host.holdFacing(host.position().add(aim));
                })
                .onEnd((b, t, i) -> {
                    beamFx.stop();
                    beamFx = Fx2.Handle.NONE;
                }));
    }

    /**
     * The gale: each enemy in the cone's column once (a blow), from {@link #columnDepth} under the floor (on a throne the
     * rescue's line: the gaps under the islands too, its cone drawn over them) up to his head (on a throne at least
     * C + {@link #COLUMN_TOP}, {@link #columnUp}); each it lands on is pushed away.
     */
    private void galeStrike() {
        Telegraph cone = gale;
        double up = columnUp(cone, host.getY() + host.boss().getBbHeight() - cone.origin().y), down = columnDepth();
        Set<UUID> pattern = new HashSet<>();
        for (LivingEntity e : host.enemiesInColumn(cone, down, up)) {
            if (host.land(e, galeDamage(), pattern, false) == RealmHost.Landing.LANDED) galePush(e, cone.origin());
        }
        host.leaveShadow(cone, galeDamage(), false, down, up); // a shadowed run's: its cone's column again, as it was
        for (int s = 2; s <= (int) GALE_REACH; s += 3) {
            for (int a = -30; a <= 30; a += 15) {
                Vec3 at = cone.origin().add(aim.yRot((float) Math.toRadians(a)).scale(s)).add(0, 1, 0);
                host.particles(ParticleTypes.CLOUD, at, 2, 0.3);
            }
        }
        host.playSound(SoundEvents.ENDER_DRAGON_FLAP, 3f, 0.8f);
    }

    /** The gale's hit on one player: 24, shadowed or not (its shadow 24 more: 48). */
    private float galeDamage() {
        return AscendantDamage.GALE;
    }

    /**
     * The gale's push on {@code e}, away from {@code from} (flat): a flier its full push in the air (cut by its build alone,
     * SafePush.factored); a grounded player its push and lift, cut by its build and shortened by SafePush until it lands on
     * ground (never off an island over the void). On purpose the
     * push is the whole throw, the move itself: it replaces the blow's knockback rather than adding to it (so SafePush
     * judges the velocity the player really leaves with), and it ignores knockback resistance.
     */
    private void galePush(LivingEntity e, Vec3 from) {
        Vec3 away = flat(from, e.position());
        if (FinaleMotion.aloft(e)) {
            e.setDeltaMovement(SafePush.factored(e, new Vec3(away.x * GALE_PUSH_AIR, Math.max(e.getDeltaMovement().y, 0.1), away.z * GALE_PUSH_AIR)));
        } else {
            e.setDeltaMovement(SafePush.of(e, new Vec3(away.x * GALE_PUSH_GROUND, GALE_LIFT, away.z * GALE_PUSH_GROUND)));
        }
        e.hasImpulse = true;
        e.hurtMarked = true;
    }

    /**
     * The dive's spot: on island {@code k}'s floor, the point nearest the target a block inside its edge
     * ({@link Finale#islandSpot}); off a throne the ground under the target ({@link #ground}).
     */
    private Vec3 diveSpot(LivingEntity t, int k) {
        return k < 0 ? ground(t.position()) : host.finale().islandSpot(k, t.position());
    }

    /** Where his bounds let him come down for a dive onto {@code spot}: FLIGHT_FLOOR above it, brought inside them. */
    private Vec3 diveLandingFor(Vec3 spot) {
        return host.finale().motion().clamp(spot.add(0, FinaleMotion.FLIGHT_FLOOR, 0));
    }

    /**
     * Whether his bounds keep a dive from {@code spot} ({@link #diveLandingFor} short of its goal, FLIGHT_FLOOR over the
     * spot): flat, a landing more than {@link #DIVE_LAND} from the goal (a spot beyond his flight's reach of home); up
     * and down, his flight's floor holding his feet more than {@link #DIVE_UP} over the spot (a spot so far below his
     * home that his impact, its hits up to DIVE_UP, would strike far below him), or his ceiling holding them more than
     * DIVE_LAND under the goal (a spot so high above his home that he would come down below its floor). Never on a
     * throne: every island's spot lies within 26 (flat) of C, on its floor, C.y, so the goal lies inside his bounds.
     */
    private boolean clampedDive(Vec3 spot) {
        Vec3 landing = diveLandingFor(spot), goal = spot.add(0, FinaleMotion.FLIGHT_FLOOR, 0);
        return Math.hypot(landing.x - goal.x, landing.z - goal.z) > DIVE_LAND
                || landing.y - spot.y > DIVE_UP
                || goal.y - landing.y > DIVE_LAND;
    }

    /**
     * The dive's impact: where he reached his landing (within {@link #DIVE_LAND}), each enemy in the circle's column up to
     * {@link #DIVE_UP} above the floor once (a blow), and the island shakes; where a block kept him from it, or his bounds
     * kept the landing from its goal ({@link #diveClamped}: no circle, no hit far from where he came down), it fizzles.
     */
    private void diveImpact() {
        if (diveClamped || host.position().distanceTo(diveLanding) > DIVE_LAND) {
            host.dust(host.position().add(0, 1, 0), FirstAscendant.GOLD, 16, 0.8);
            host.playSound(SoundEvents.FIRE_EXTINGUISH, 1f, 0.6f);
            return;
        }
        Telegraph circle = Telegraph.circle(diveSpot, DIVE_RADIUS);
        Set<UUID> pattern = new HashSet<>();
        for (LivingEntity e : host.enemiesInColumn(circle, DIVE_UP)) host.hit(e, diveDamage(), pattern, false);
        host.leaveShadow(circle, diveDamage(), false, DIVE_UP);
        shake();
        host.playSound(SoundEvents.GENERIC_EXPLODE.value(), 3f, 0.5f);
        host.playSound(SoundEvents.ANVIL_LAND, 2f, 0.5f);
    }

    /** The dive's hit on one player: 30, or 26 in a run that leaves a shadow (its shadow 26 more: 52, within R2). */
    private float diveDamage() {
        return shadowed() ? AscendantDamage.DIVE_SHADOWED : AscendantDamage.DIVE;
    }

    /** The island shakes: stone dust along its edge (on a throne), else round the circle; no block changes. */
    private void shake() {
        BlockParticleOption stone = new BlockParticleOption(ParticleTypes.BLOCK, ZenithBlocks.ZENITH_STONE.get().defaultBlockState());
        if (diveIsland >= 0) {
            BlockPos c = host.finale().centre();
            List<ZenithArena.Column> edges = ZenithArena.islandEdges(diveIsland);
            for (int n = 0; n < edges.size(); n += 2) host.particles(stone, Vec3.atBottomCenterOf(c.offset(edges.get(n).dx(), 0, edges.get(n).dz())), 3, 0.3);
            return;
        }
        for (int a = 0; a < 360; a += 20) {
            host.particles(stone, diveSpot.add(new Vec3(0, 0, DIVE_RADIUS).yRot((float) Math.toRadians(a))), 3, 0.3);
        }
    }

    /** Where the beam's foot is at sweep tick k: along its path from his right end to his left. */
    private Vec3 beamAt(int k) {
        return beamFrom.lerp(beamTo, Math.max(0, Math.min(BEAM_SWEEP, k)) / (double) BEAM_SWEEP);
    }

    /** Sweep tick k's realm: a quarter of the sweep each, Elements, Ender, Stars, then Void. */
    static int beamColour(int k) {
        return Realm.values()[Math.min(3, k / BEAM_QUARTER)].colour();
    }

    /**
     * Sweep tick k's warning: the line on the path's plane from his column to the foot's spot at k, standing until two
     * ticks after its own (the last lines until the sweep's last tick): the next tick's hit reads this line's column too
     * ({@link #sweep}), and on the client a newer line takes over from it only in its last tick
     * (WarningZone.takesOverFrom), so it is drawn through its own hit tick. A foot within {@link #BEAM_LINE_MIN} (flat) of
     * his column (the beam straight down: his target right under him as the move started, as a dive leaves him) has no
     * line from his column worth the name, so its warning is a line along the path through the foot, BEAM_WARN_HALF to
     * each side of it.
     */
    private void warnBeam(int k) {
        Telegraph line = beamLine(beamApex, beamAt(k), beamTo.subtract(beamFrom));
        beamLines[k] = line;
        host.telegraph(line.moving(), beamColour(k), untilHitAt(BEAM_WINDUP + Math.min(BEAM_SWEEP, k + 2)));
    }

    /**
     * A sweep tick's warning line ({@link #warnBeam}): from his column {@code apex} to the {@code foot}, BEAM_WARN_HALF to
     * each side; with the foot within {@link #BEAM_LINE_MIN} (flat) of his column, along the path's direction
     * {@code path} through the foot instead, BEAM_WARN_HALF to each side of it (facing south should the path have no flat
     * length, so the line never has none). Public for the tests.
     */
    public static Telegraph beamLine(Vec3 apex, Vec3 foot, Vec3 path) {
        if (Math.hypot(foot.x - apex.x, foot.z - apex.z) >= BEAM_LINE_MIN) return Telegraph.line(apex, foot, BEAM_WARN_HALF);
        Vec3 along = flat(Vec3.ZERO, path).scale(BEAM_WARN_HALF);
        return Telegraph.line(foot.subtract(along), foot.add(along), BEAM_WARN_HALF);
    }

    /**
     * The beam as drawn for the quarter from sweep tick k: from his chest to the foot, its glow {@link #BEAM_GLOW}, in the
     * quarter's realm's colour, {@link #BEAM_FX_TICKS} long, started {@link #BEAM_FX_AGO} ticks ago (whole). Public for
     * the tests.
     */
    public static Fx2.Spec drawnBeam(Vec3 chest, Vec3 foot, int k) {
        return Fx2.beam(chest, foot, BEAM_GLOW, BEAM_FX_TICKS).color(beamColour(k));
    }

    /**
     * Sweep tick k: the drawn beam re-aimed (a new one, whole, in its realm's colour, as each quarter starts:
     * {@link #drawnBeam}), then each creature in the column of this tick's warning line or the last one's whom the
     * beam's segment touched on its way from the foot's last spot to this one (Fx2Hits.segmentBoxDistanceSq, in steps of
     * a quarter block) takes the beam once, a hazard; at its last tick a shadowed run leaves that line as a shadow, up to
     * his chest, and the drawn beam fades out.
     */
    private void sweep(int k) {
        if (k == 0) beamChest = host.position().add(0, host.boss().getBbHeight() * BEAM_CHEST, 0);
        Vec3 now = beamAt(k), before = beamAt(k - 1);
        if (k % BEAM_QUARTER == 0 && k < BEAM_SWEEP) {
            beamFx.stop();
            beamFx = host.fxStartedAgo(drawnBeam(beamChest, now, k), BEAM_FX_AGO);
        } else {
            beamFx.aim(beamChest, now);
        }
        double up = beamChest.y - beamApex.y + 1;
        Set<LivingEntity> near = new LinkedHashSet<>();
        for (int j = Math.max(0, k - 1); j <= k; j++) if (beamLines[j] != null) near.addAll(host.enemiesInColumn(beamLines[j], up));
        int steps = Math.max(1, (int) Math.ceil(before.distanceTo(now) / Fx2Hits.BEAM_SWEEP_STEP));
        for (LivingEntity e : near) {
            if (beamHits.contains(e.getUUID())) continue;
            for (int s = 0; s <= steps; s++) {
                Vec3 foot = before.lerp(now, s / (double) steps);
                if (Fx2Hits.segmentBoxDistanceSq(beamChest, foot, e.getBoundingBox()) <= BEAM_RADIUS * BEAM_RADIUS) {
                    host.hit(e, AscendantDamage.REALM_BEAM, beamHits, true);
                    break;
                }
            }
        }
        if (k % 4 == 0) host.particles(ParticleTypes.END_ROD, now.add(0, 0.3, 0), 4, 0.3);
        if (k == BEAM_SWEEP && beamLines[k] != null) host.leaveShadow(beamLines[k], AscendantDamage.REALM_BEAM, true, up);
        if (k == BEAM_SWEEP) {
            beamFx.stop();
            beamFx = Fx2.Handle.NONE;
        }
    }
}

package com.celestialascent.ascendant.realm;

import com.celestialascent.ascendant.AscendantDamage;
import com.celestialascent.ascendant.FirstAscendant;
import com.celestialascent.ascendant.FirstAscendant.Line;
import com.celestialascent.boss.ArenaEditData;
import com.celestialascent.boss.ArenaEdits;
import com.celestialascent.boss.BossAttack;
import com.celestialascent.boss.DotGate;
import com.celestialascent.boss.Hazard;
import com.celestialascent.boss.SafePush;
import com.celestialascent.boss.Telegraph;
import com.celestialascent.boss.ZoneGround;
import com.celestialascent.zenith.FallRescue;
import com.celestialascent.zenith.Realm;
import com.celestialascent.zenith.ZenithArena;
import com.celestialascent.zenith.ZenithBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static com.celestialascent.ascendant.FirstAscendant.REALM_SPREAD_TICKS;
import static com.celestialascent.ascendant.FirstAscendant.TAG_CRACKS;
import static com.celestialascent.ascendant.FirstAscendant.TAG_HOLES;
import static com.celestialascent.ascendant.FirstAscendant.zenithFloor;
import static com.celestialascent.ascendant.KnightMotion.flat;

/**
 * The Void realm, his fourth (spec §2.2 phase 4; decisions E5, E7): on a throne the outer ring cracks and hole patterns
 * open in it on their clock (void zones where the arena refuses them, or away from a throne), a fall of his through a
 * hole ends on his home ({@link #voidFallGuard}), and in its phase his hit patterns strike again as shadows
 * ({@link #leaveShadow}). Its moves: Void Grasp and Rift of the Void. Saved under {@code Void}: the holes in flight
 * ({@link #save}).
 */
public final class VoidRealm extends KnightRealm {
    public VoidRealm(RealmHost host) {
        super(host, "Void");
    }

    public static final List<String> VOID_MOVES = List.of("void_grasp", "void_rift");
    /** The outer ring that cracks: from 22 to 30 blocks of C. */
    public static final double CRACKS_INNER = 22, CRACKS_OUTER = 30;
    /**
     * The cracked ring: cracked deepslate tiles, dark against the cream floor. It never changes in place (no tool's change,
     * no wax: VoidRealmTests checks it), as TrialEvents.editGuarded requires of every block a boss places.
     */
    public static final BlockState CRACKS = Blocks.CRACKED_DEEPSLATE_TILES.defaultBlockState();
    /** Decision E7: a pattern every 120 ticks, the first 40 ticks in; four holes, warned 40, open 120 (tier IV 180). */
    public static final int HOLES_FIRST = 40, HOLES_EVERY = 120, HOLE_WARNING = 40, HOLE_OPEN = 120, HOLES_PER_PATTERN = 4;
    /**
     * A hole resumed after a reload opens again only for at least this many ticks ({@link #resumeHoles}): the one clock's
     * gap, {@link AscendantDamage#DOT_GATE}, so a hole that opens again burns at least once ({@link #pulsedFor}).
     */
    static final int RESUMED_MIN_OPEN = AscendantDamage.DOT_GATE;
    /** A hole 3 x 3; its burning edge 5 x 5; a pattern's hole centres in the ring 23 to 27. */
    public static final double HOLE_HALF = 1.5, HOLE_EDGE_HALF = 2.5, HOLE_RING_INNER = 23, HOLE_RING_OUTER = 27;
    /**
     * No hole takes a floor column whose middle lies within LANDING_KEEP (flat) of a pending Verdict's landing
     * ({@link FirstAscendant#pendingLanding()}), nor within HOME_KEEP of his home, where a fall of his ends
     * ({@link #voidFallGuard}).
     */
    public static final double LANDING_KEEP = 2, HOME_KEEP = 1.5;
    /** Shadow Trail: 40 ticks after its hit, in a dark violet. */
    public static final int SHADOW_DELAY = 40, SHADOW_COLOUR = 0x2B1C44;
    /** Void Grasp: 2 s of pull from the impact, then the ring slash. */
    public static final int GRASP_WINDUP = 12, GRASP_PULL = 40, GRASP_ACTIVE = 42, GRASP_RECOVERY = 14;
    public static final double GRASP_RADIUS = 7, GRASP_REACH = 16, GRASP_LAND_PULL = 0.09;
    /** Rift of the Void: its windup, its active ticks (the line opening) and its recovery; its first hole 2 blocks out. */
    public static final int RIFT_WINDUP = 20, RIFT_ACTIVE = 4, RIFT_RECOVERY = 16, RIFT_FIRST_HOLE = 2;
    /**
     * Rift of the Void's line: on a throne, and only in the Void realm's phase, it opens holes along it from
     * {@link #RIFT_FIRST_HOLE} blocks out (never under him) to a block short of its end ({@link #riftColumns}).
     */
    public static final double RIFT_LENGTH = 16;
    /**
     * The rift line's half width: a player whose box lies over the columns the rift opened always stands under its
     * warning, though on a slanted line a column's corner may reach a little past the warning's side. That holds for every
     * direction only with this at about 0.986 or more: narrower, a player could drop through a hole from beside the drawn
     * line (VoidRealmTests pins it on a 45 degree line).
     */
    public static final double RIFT_HALF_WIDTH = 1.0;

    /**
     * A void hole of a pattern in flight, warned or open: its middle column (floor level: the air block over the floor's
     * top; its 3 x 3 columns round it) and the game times it opens and closes at. Saved with the realm ({@link #save}).
     */
    private record VoidHole(BlockPos centre, long opensAt, long closesAt) {}

    /** What a floor column did as a hole opened ({@link #openColumn}). */
    private enum Column {
        /** Its floor taken, through the three layers. */
        OPENED,
        /** The arena refused it, or he is off a throne: a void zone's column ({@link #voidBurst}). */
        REFUSED,
        /** Spared ({@link #keepsFloor}), or no floor of the throne to take there (open already, beyond the disc). */
        KEPT
    }

    /** The standing Void realm's pattern holes in flight (warned or open), pruned as they close. */
    private final List<VoidHole> voidHoles = new ArrayList<>();
    /** The running Void Grasp's centre, the ground under him at its start, as its warnings were drawn. */
    private Vec3 grasp = Vec3.ZERO;
    /** The running move's flat direction, held while it runs. */
    private Vec3 aim = new Vec3(0, 0, 1);
    /** The running Rift of the Void's line, as its warning was drawn. */
    private Line rift = new Line(Vec3.ZERO, new Vec3(0, 0, 1), RIFT_LENGTH, RIFT_HALF_WIDTH);

    /** The open holes' life: 6 s, x1.5 from tier IV on (decision E7). */
    public int holeOpenTicks() {
        return host.hazardTicks(HOLE_OPEN);
    }

    /**
     * The Void realm's arena (spec §2.2 phase 4). On a throne whose arena lets him the outer ring, 22 to 30 from C, cracks,
     * spreading out from its inner edge ({@link FirstAscendant#spreadOverFloor}), a fixed edit
     * ({@link FirstAscendant#TAG_CRACKS}), and his hole patterns open there ({@link #tick}). Where the arena refuses every
     * change, or away from a throne, nothing cracks and every hole is a void zone instead ({@link #openHole}), and the
     * hint says so. After a reload {@code saved} (the realm's saved state, {@link #save}) brings back the holes in flight
     * ({@link #resumeHoles}).
     */
    @Override
    public void setUp(@Nullable CompoundTag saved) {
        voidHoles.clear();
        BlockPos c = host.throne();
        boolean opens = c != null && host.arena().allowed();
        if (opens) {
            ArenaEdits.Group g = host.arena().group(TAG_CRACKS, ArenaEditData.FOREVER);
            host.spreadOverFloor(c, CRACKS_INNER, CRACKS_OUTER, pos -> g.set(pos, CRACKS));
        }
        host.hint(opens ? "void_holes" : "void_marked");
        if (saved != null) resumeHoles(saved);
    }

    /**
     * The hole patterns' clock (decision E7, from the realm's setup): {@link #HOLES_FIRST} ticks in, then every
     * {@link #HOLES_EVERY}, four holes in the ring 23 to 27 round the throne's C (away from a throne round his home), one
     * in each quarter of the ring, at random.
     */
    @Override
    public void tick(@Nullable LivingEntity target) {
        long t = host.realmTicks() - HOLES_FIRST;
        if (t < 0 || t % HOLES_EVERY != 0) return;
        BlockPos c = host.throne() != null ? host.throne() : host.home();
        List<BlockPos> centres = new ArrayList<>();
        double base = host.getRandom().nextDouble() * 90;
        for (int k = 0; k < HOLES_PER_PATTERN; k++) {
            double a = Math.toRadians(base + 90 * k + host.getRandom().nextDouble() * 40 - 20);
            double r = HOLE_RING_INNER + host.getRandom().nextDouble() * (HOLE_RING_OUTER - HOLE_RING_INNER);
            centres.add(c.offset((int) Math.round(Math.sin(a) * r), 0, (int) Math.round(Math.cos(a) * r)));
        }
        openHoles(centres);
    }

    /**
     * A hole pattern at {@code centres} (each floor level, the air block over the floor's top): each hole warned 40 ticks,
     * then opened for {@link #holeOpenTicks} ({@link #warnHole}). Public for tests.
     */
    public void openHoles(List<BlockPos> centres) {
        for (BlockPos centre : centres) warnHole(centre, HOLE_WARNING, holeOpenTicks());
    }

    /**
     * Hole {@code centre} warned: its 3 x 3 square filling for {@code warning} ticks in the Void's colour, the realm's own
     * zone ({@link RealmHost#addRealmZone}), so a teardown takes it away and the hole never opens (the realm's epoch).
     * Then it opens for {@code open} ticks ({@link #openHole}). It is among the holes in flight until it closes.
     */
    private void warnHole(BlockPos centre, int warning, int open) {
        Vec3 middle = holeMiddle(centre);
        host.addRealmZone(host.arenaZone(holeSquare(middle, HOLE_HALF), Realm.VOID.colour(), warning));
        long now = host.level().getGameTime();
        VoidHole hole = new VoidHole(centre, now + warning, now + warning + open);
        voidHoles.removeIf(v -> v.closesAt() <= now); // closed: the list keeps only those in flight
        voidHoles.add(hole);
        int epoch = host.realmEpoch();
        host.laterUnlessDead(warning, () -> {
            if (epoch == host.realmEpoch()) openHole(hole, middle, open);
        });
    }

    private static Telegraph holeSquare(Vec3 middle, double half) {
        return Telegraph.square(middle, new Vec3(0, 0, 1), half);
    }

    /**
     * Where a hole lies: on a throne the floor's top round its centre; away from one the ground there, looked for from his
     * feet down ({@link ZoneGround#groundUnder}: a ledge a block or two over his feet is never taken), or his feet's
     * height where there is none.
     */
    private Vec3 holeMiddle(BlockPos centre) {
        Vec3 m = Vec3.atBottomCenterOf(centre);
        if (host.throne() != null) return m;
        double y = ZoneGround.groundUnder(host.level(), m.x, m.z, host.getY(), 16);
        return new Vec3(m.x, Double.isNaN(y) ? host.getY() : y, m.z);
    }

    /**
     * Hole {@code hole} opens for {@code open} ticks: each of its 3 x 3 columns through the floor's three layers
     * ({@link #openColumn}), as arena edits that expire by themselves (decision E7). Round a hole that opened, its 5 x 5
     * edge burns 6 a pulse on the one clock while it is open, a hazard ({@link DotGate}), {@link #pulsedFor} so that it
     * pulses once a second. A column the arena refuses, and every column away from a throne (where no block changes), is
     * a void zone's instead ({@link #voidBurst}): the warning stood as a hole's does, and the players on it pay what the
     * fall would cost. A hole of which nothing opened has no edge and leaves the holes in flight.
     */
    private void openHole(VoidHole hole, Vec3 middle, int open) {
        BlockPos c = host.throne();
        long until = host.level().getGameTime() + open;
        Set<Long> refused = new HashSet<>();
        boolean opened = false;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                BlockPos column = hole.centre().offset(dx, 0, dz);
                Column did = c == null ? Column.REFUSED : openColumn(column, until);
                if (did == Column.OPENED) opened = true;
                else if (did == Column.REFUSED) refused.add(flatKey(column.getX(), column.getZ()));
            }
        }
        if (!refused.isEmpty()) voidBurst(middle, refused);
        if (!opened) {
            voidHoles.remove(hole);
            return;
        }
        int epoch = host.realmEpoch();
        Telegraph edge = holeSquare(middle, HOLE_EDGE_HALF);
        host.addRealmHazard(Hazard.start(host.boss(), edge, pulsedFor(open), AscendantDamage.DOT_GATE, Realm.VOID.colour(), v -> {
            if (epoch == host.realmEpoch()) host.dot().strike(host.boss(), v, AscendantDamage.HOLE_EDGE);
        }));
        host.particles(ParticleTypes.REVERSE_PORTAL, middle, 30, 1.2);
    }

    /**
     * A floor column at {@code column} (floor level) opened until game time {@code until}: its top (the cracked ring, the
     * floor's stone) and the two brick layers under it set to air, {@link FirstAscendant#TAG_HOLES} edits that expire by
     * themselves. KEPT where {@link #keepsFloor} spares it or its top is no floor to take ({@link #holeable}); REFUSED
     * where the arena refuses its top (arena changes off, no mob griefing there, a claim).
     */
    private Column openColumn(BlockPos column, long until) {
        BlockPos top = column.below();
        if (keepsFloor(column) || !holeable(host.level().getBlockState(top))) return Column.KEPT;
        if (!host.arena().set(top, Blocks.AIR.defaultBlockState(), TAG_HOLES, until)) return Column.REFUSED;
        for (int y = 2; y <= ZenithArena.FLOOR_THICK; y++) {
            BlockPos pos = column.below(y);
            if (holeable(host.level().getBlockState(pos))) host.arena().set(pos, Blocks.AIR.defaultBlockState(), TAG_HOLES, until);
        }
        return Column.OPENED;
    }

    /**
     * Whether a hole spares the floor column at {@code column} (floor level): something stands on the floor there (the
     * dais, the Return Beacon, a gate's pillar, a block a player put down), so no hole leaves it hanging over the void; a
     * Verdict is pending and its landing lies within {@link #LANDING_KEEP} (flat) of the column's middle; or his home lies
     * within {@link #HOME_KEEP}, where a fall of his ends ({@link #voidFallGuard}).
     */
    private boolean keepsFloor(BlockPos column) {
        if (!host.level().getBlockState(column).isAir()) return true;
        double x = column.getX() + 0.5, z = column.getZ() + 0.5;
        Vec3 landing = host.pendingLanding();
        if (landing != null && Math.hypot(x - landing.x, z - landing.z) <= LANDING_KEEP) return true;
        Vec3 h = Vec3.atBottomCenterOf(host.home());
        return Math.hypot(x - h.x, z - h.z) <= HOME_KEEP;
    }

    /**
     * A block a hole takes: the Zenith floor's stone and seam stone, the cracked ring over them, and the bricks of its two
     * lower layers (and of the arrival pad's top). Holes reach only the floor's three layers under C.y.
     */
    static boolean holeable(BlockState s) {
        return zenithFloor(s) || s.is(CRACKS.getBlock()) || s.is(ZenithBlocks.ZENITH_BRICKS.get());
    }

    /**
     * A void zone at the moment its hole would open (the arena refused it, or he is off a throne): each player standing on
     * one of its refused {@code columns} (by the column under their feet) pays what the fall through it would cost, the
     * fall rescue's {@code zenith_fall} ({@link FallRescue#pay}: a fifth of their max health, never their last point). No
     * boss damage: outside R1 to R3 and BossTuning, as the rescue is (decision G).
     */
    private void voidBurst(Vec3 middle, Set<Long> columns) {
        for (LivingEntity e : host.enemiesIn(holeSquare(middle, HOLE_HALF))) {
            if (e instanceof Player p && columns.contains(flatKey(Mth.floor(p.getX()), Mth.floor(p.getZ())))) FallRescue.pay(p);
        }
        host.particles(ParticleTypes.REVERSE_PORTAL, middle.add(0, 0.3, 0), 30, 1.2);
        host.playSound(SoundEvents.ENDERMAN_TELEPORT, 1f, 0.5f);
    }

    private static long flatKey(int x, int z) {
        return BlockPos.asLong(x, 0, z);
    }

    /**
     * The Void realm's state for the save ({@link FirstAscendant#addAdditionalSaveData}): {@code Holes}, its pattern holes
     * in flight, each its centre ({@code X}, {@code Y}, {@code Z}) and the ticks from the save until it opens
     * ({@code Opens}, 0 or less once open) and closes ({@code Closes}).
     */
    @Override
    public CompoundTag save() {
        long now = host.level().getGameTime();
        ListTag holes = new ListTag();
        for (VoidHole v : voidHoles) {
            if (v.closesAt() <= now) continue;
            CompoundTag t = new CompoundTag();
            t.putInt("X", v.centre().getX());
            t.putInt("Y", v.centre().getY());
            t.putInt("Z", v.centre().getZ());
            t.putLong("Opens", v.opensAt() - now);
            t.putLong("Closes", v.closesAt() - now);
            holes.add(t);
        }
        CompoundTag t = new CompoundTag();
        t.put("Holes", holes);
        return t;
    }

    /**
     * The holes in flight at the save, after a reload. The reload's setup took their floor back
     * (FirstAscendant.setUpRealm), so each is warned again, never for less than the cracks take to rise
     * ({@link FirstAscendant#REALM_SPREAD_TICKS}): a hole warned at the save for what was left of its warning, one open at
     * the save for those 12 ticks. Then it opens until it would have closed. One left with less than
     * {@link #RESUMED_MIN_OPEN} ticks of that is not opened again, since it would only flicker open for a tick or two: its
     * floor stays as the setup restored it. No hole opens without its warning standing over it.
     */
    private void resumeHoles(CompoundTag saved) {
        for (Tag e : saved.getList("Holes", Tag.TAG_COMPOUND)) {
            CompoundTag t = (CompoundTag) e;
            int warning = (int) Math.max(REALM_SPREAD_TICKS, t.getLong("Opens"));
            long open = t.getLong("Closes") - warning;
            if (open >= RESUMED_MIN_OPEN) warnHole(new BlockPos(t.getInt("X"), t.getInt("Y"), t.getInt("Z")), warning, (int) open);
        }
    }

    /**
     * How far under the floor's top of a throne his feet may be before he counts as fallen into a hole
     * ({@link #voidFallGuard}): on a throne there is no ground under its top but a hole's.
     */
    static final double FALL_GUARD_DEPTH = 0.5;

    /**
     * He fell into a hole on the throne {@code c} (his feet more than {@link #FALL_GUARD_DEPTH} under its floor's top), or
     * his body is in blocks (a hole's columns closed on him as he fell through their top layers; the restore lifts every
     * creature out of a closing hole but the boss whose edits they are): he is put back on his home, C, whose floor no hole
     * takes ({@link #HOME_KEEP}). Nothing off a throne. Every AI tick while the Void realm stands, and once as it is torn
     * down, after its floor is restored (FirstAscendant.tearDownRealm), so no teardown leaves him in his own floor.
     */
    public void voidFallGuard(@Nullable BlockPos c) {
        if (c == null) return;
        if (host.getY() >= c.getY() - FALL_GUARD_DEPTH && host.level().noBlockCollision(host.boss(), host.getBoundingBox().deflate(1e-3))) return;
        host.teleportTo(c.getX() + 0.5, c.getY(), c.getZ() + 0.5);
        host.setDeltaMovement(Vec3.ZERO);
        host.resetFallDistance();
    }

    /**
     * Whether he stands in the Void realm's own phase ({@link FirstAscendant#VOID}): the one gate of what the realm adds
     * to a move, its shadow ({@link #leaveShadow}) and the rift's holes ({@link #riftHoles}), so the two never drift
     * apart. At tier III a Void move may run in the Stars realm (FirstAscendant's phaseFor); there it is a move only. In
     * his ascended form a run with a Shadow Echo charge leaves shadows too ({@link #leaveShadow}); the rift's holes stay
     * this phase's alone.
     */
    private boolean inOwnPhase() {
        return host.phase() == FirstAscendant.VOID;
    }

    /**
     * Shadow Trail (spec §2.2 phase 4): in the Void realm a hit pattern strikes again 40 ticks later in the same place and
     * facing, with that hit's damage and its class, a blow as a blow and a hazard as a hazard
     * ({@link FirstAscendant#hit}), each player once, whether the pattern struck them or not: it counts as part of its
     * attack (decision E5), and phase 4's numbers keep the attack and its shadow within R2. {@code zone} is the pattern's
     * own record as it struck (a cone, a line, a ring), never the running attack's aim, which the next attack overwrites.
     * Shown dark meanwhile: a filling warning that stands until it strikes, the realm's own zone, so a teardown takes it
     * away and cancels the hit. A shadow brings the shadow's line to each player near who has not seen it this fight
     * ({@link RealmHost#hintFirstShadow}): the first shadow to everyone near, a later one only to who missed it. Its gate
     * and its strike: {@link #leaveShadow(Telegraph, float, boolean, double)} with the zone's own reach.
     */
    public void leaveShadow(Telegraph zone, float damage, boolean hazard) {
        leaveShadow(zone, damage, hazard, 0);
    }

    /** {@link #leaveShadow(List, float, boolean, double)} of one zone. */
    public void leaveShadow(Telegraph zone, float damage, boolean hazard, double up) {
        leaveShadow(List.of(zone), damage, hazard, up);
    }

    /**
     * {@link #leaveShadow(Telegraph, float, boolean)} of a pattern of several zones (a giant starfall's wave): each shown
     * dark, all striking again 40 ticks later as one pattern, each player once however many cover them, reaching
     * {@code up} blocks over them ({@link RealmHost#enemiesInColumn}; 0: each zone's own reach). In the Void realm's
     * phase, or in a run of his ascended form that took a Shadow Echo charge ({@link RealmHost#shadowedRun}).
     */
    public void leaveShadow(List<Telegraph> zones, float damage, boolean hazard, double up) {
        leaveShadow(zones, damage, hazard, Telegraph.HEIGHT_RANGE, up);
    }

    /**
     * {@link #leaveShadow(List, float, boolean, double)}, its column ({@code up} over 0) reaching {@code down} under each
     * zone instead of the zone's usual reach below (Telegraph.HEIGHT_RANGE): the shadow of a hit whose own column went
     * deeper (his ascended form's over the gaps under the islands) strikes that column again.
     */
    public void leaveShadow(List<Telegraph> zones, float damage, boolean hazard, double down, double up) {
        if (zones.isEmpty() || (!inOwnPhase() && !host.shadowedRun())) return;
        host.hintFirstShadow();
        for (Telegraph zone : zones) host.addRealmZone(host.arenaZone(zone, SHADOW_COLOUR, SHADOW_DELAY));
        int epoch = host.realmEpoch();
        List<Telegraph> pattern = List.copyOf(zones);
        host.laterUnlessDead(SHADOW_DELAY, () -> {
            if (epoch != host.realmEpoch()) return;
            Set<UUID> struck = new HashSet<>();
            for (Telegraph zone : pattern) {
                for (LivingEntity e : up > 0 ? host.enemiesInColumn(zone, down, up) : host.enemiesIn(zone)) host.hit(e, damage, struck, hazard);
                host.particles(ParticleTypes.SQUID_INK, zone.origin().add(0, 0.6, 0), 20, 1.0);
            }
        });
    }

    @Override
    public void registerMoves(List<BossAttack> attacks) {
        // He pulls every player near towards him for 2 seconds, then slashes round him: the pull deals nothing, the slash
        // is his blade's, a blow.
        attacks.add(BossAttack.of("void_grasp").phases(FirstAscendant.VOID, FirstAscendant.VOID)
                .range(0, GRASP_REACH).cooldown(160).weight(10)
                .windup(GRASP_WINDUP).active(GRASP_ACTIVE).recovery(GRASP_RECOVERY)
                .onStart((b, t, i) -> {
                    host.freshStrikes();
                    grasp = host.floor(host.position());
                    host.telegraph(Telegraph.ring(grasp, GRASP_REACH - 0.4, GRASP_REACH), Realm.VOID.colour());
                    host.hint("void_grasp");
                })
                // The slash's circle stands, filling, over the 2 s of the pull until the slash.
                .onImpact((b, t, i) -> host.telegraph(graspCircle(), Realm.VOID.colour(), GRASP_PULL))
                .onTick((b, t, i) -> {
                    int k = i - GRASP_WINDUP;
                    if (k >= 0 && k < GRASP_PULL) pull();
                    else if (k == GRASP_PULL) graspSlash();
                }));

        // A line of the void runs across the floor from him outward, shown by a warning line: the ground caves in along it,
        // a hazard (the floor's, aimed at no one), and on a throne in the Void realm's phase its floor opens as a line
        // of holes.
        attacks.add(BossAttack.of("void_rift").phases(FirstAscendant.VOID, FirstAscendant.VOID)
                .range(0, RIFT_LENGTH).cooldown(120).weight(10)
                .windup(RIFT_WINDUP).active(RIFT_ACTIVE).recovery(RIFT_RECOVERY)
                .onStart((b, t, i) -> {
                    host.freshStrikes();
                    aim = flat(host.position(), t.position());
                    rift = new Line(host.floor(host.position()), aim, RIFT_LENGTH, RIFT_HALF_WIDTH);
                    host.telegraph(rift.zone(), Realm.VOID.colour());
                })
                .onTick((b, t, i) -> {
                    if (i < RIFT_WINDUP) host.holdFacing(host.position().add(aim));
                })
                .onImpact((b, t, i) -> {
                    Telegraph line = rift.zone();
                    host.hitAll(line, AscendantDamage.RIFT, true);
                    leaveShadow(line, AscendantDamage.RIFT, true);
                    riftHoles(rift);
                    host.playSound(SoundEvents.END_PORTAL_SPAWN, 1.5f, 1.4f);
                }));
    }

    private Telegraph graspCircle() {
        return Telegraph.circle(grasp, GRASP_RADIUS);
    }

    /**
     * One tick of the grasp's pull on every creature within 16 (not an armour stand) not at his feet already, towards
     * him: a sprinter gets away, a walker is drawn in ({@link SafePush#sprintablePull}), and none is pulled off solid
     * ground ({@link SafePush#pull}). It deals nothing.
     */
    private void pull() {
        for (LivingEntity e : host.enemiesIn(grasp, GRASP_REACH)) {
            if (!(e instanceof Player) && !(e instanceof Mob)) continue;
            Vec3 to = new Vec3(grasp.x - e.getX(), 0, grasp.z - e.getZ());
            if (to.lengthSqr() < 1.5 * 1.5) continue;
            Vec3 v = SafePush.pull(e, to.normalize().scale(SafePush.sprintablePull(e, GRASP_LAND_PULL)));
            e.push(v.x, 0, v.z);
            e.hurtMarked = true;
        }
    }

    /** The ring slash round the grasp's centre (26 once, a blow), and its shadow. */
    private void graspSlash() {
        Telegraph circle = graspCircle();
        host.hitAll(circle, AscendantDamage.GRASP);
        leaveShadow(circle, AscendantDamage.GRASP, false);
        for (int a = 0; a < 360; a += 15) {
            host.dust(grasp.add(new Vec3(0, 0, 1).yRot((float) Math.toRadians(a)).scale(GRASP_RADIUS)).add(0, 1, 0), Realm.VOID.colour(), 2, 0.1);
        }
        host.playSound(SoundEvents.WARDEN_ATTACK_IMPACT, 2f, 0.6f);
    }

    /**
     * The rift's holes on a throne: each column of {@link #riftColumns} opened through the three layers for as long as a
     * pattern's holes ({@link #openColumn}, so never where something stands on the floor, by a pending landing or by his
     * home). The ground caving in is the rift's own hit: a column the arena refuses stays whole, with no void zone of its
     * own. Not saved: a reload takes them back, as it ends an attack in flight. Only in the Void realm's phase, as its
     * shadow ({@link #leaveShadow}): the holes are its arena change, and at tier III the rift also runs while the Stars
     * realm stands (FirstAscendant's phaseFor), whose floor stays its own (spec §3.4: arena changes stay in their own
     * phase). The star glass alone would not keep it whole: the arrival pad's bricks and the floor beyond the glass's 26
     * blocks are holeable, and his fall guard ({@link #voidFallGuard}) runs only while the Void realm stands.
     */
    private void riftHoles(Line line) {
        BlockPos c = host.throne();
        if (c == null || !inOwnPhase()) return;
        long until = host.level().getGameTime() + holeOpenTicks();
        for (BlockPos column : riftColumns(line, c.getY())) {
            if (openColumn(column, until) == Column.OPENED) host.particles(ParticleTypes.REVERSE_PORTAL, Vec3.atBottomCenterOf(column), 4, 0.3);
        }
    }

    /**
     * The floor columns a rift along {@code line} takes (at floor level {@code y}, the air block over the floor's top): the
     * column under each whole block of the line from {@link #RIFT_FIRST_HOLE} out to the last whose column still ends
     * within the line, so a block short of its end (2 to 15 of its 16); a column met twice is taken once. None beyond the
     * warning: an axis column reaches up to a block past its point, so the column under the line's end point would reach
     * past its drawn end, where a player outside every warning would drop. A player whose box lies over these columns
     * always stands in the line (within a block of a point 2 to 15 out on it), for every direction while
     * {@link #RIFT_HALF_WIDTH} is about 0.986 or more; on a slanted line a column's corner may still reach a little past
     * the warning's side, where no one can drop. Pure: tests check it on any line.
     */
    public static List<BlockPos> riftColumns(Line line, int y) {
        List<BlockPos> out = new ArrayList<>();
        for (int s = RIFT_FIRST_HOLE; s + 1 <= line.length(); s++) {
            Vec3 at = line.from().add(line.dir().scale(s));
            BlockPos column = BlockPos.containing(at.x, y, at.z);
            if (!out.contains(column)) out.add(column);
        }
        return out;
    }
}

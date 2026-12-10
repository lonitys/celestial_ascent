package com.celestialascent.ascendant.realm;

import com.celestialascent.ascendant.AscendantDamage;
import com.celestialascent.ascendant.FirstAscendant;
import com.celestialascent.ascendant.FirstAscendant.Line;
import com.celestialascent.ascendant.KnightMotion;
import com.celestialascent.boss.ArenaEditData;
import com.celestialascent.boss.ArenaEdits;
import com.celestialascent.boss.BossAttack;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.Hazard;
import com.celestialascent.boss.LineWall;
import com.celestialascent.boss.Telegraph;
import com.celestialascent.boss.WarningZone;
import com.celestialascent.boss.ZoneGround;
import com.celestialascent.core.Fx2;
import com.celestialascent.zenith.Realm;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EndRodBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.List;

import static com.celestialascent.ascendant.FirstAscendant.PYLON_COUNT;
import static com.celestialascent.ascendant.FirstAscendant.TAG_PILLARS;
import static com.celestialascent.ascendant.FirstAscendant.VERDICT_DEPTH;
import static com.celestialascent.ascendant.FirstAscendant.VERDICT_HEIGHT;
import static com.celestialascent.ascendant.FirstAscendant.pylonTag;
import static com.celestialascent.ascendant.FirstAscendant.rodTag;
import static com.celestialascent.ascendant.FirstAscendant.untilHit;
import static com.celestialascent.ascendant.KnightMotion.flat;

/**
 * The Ender realm, his second (spec §2.2 phase 2; decisions E7, E8): on a throne four broken pillars rise as cover and
 * two pylons on the rim fire beams on their clock until both end rods of a pylon are broken; where the arena refuses a
 * pylon, or away from a throne, a marked spot fires in its place. Its moves: Blink Chain and Imperial Lance. Saved
 * under {@code Ender}: the rods and the marked spots ({@link #save}).
 */
public final class EnderRealm extends KnightRealm {
    public EnderRealm(RealmHost host) {
        super(host, "Ender");
    }

    public static final List<String> ENDER_MOVES = List.of("blink_chain", "imperial_lance");
    /** The four broken pillars (cover, spec §2.2): (dx, dz) of a 2 x 2 column's north-west corner from C, and its height. */
    public static final int[][] PILLARS = {{11, 0, 4}, {-12, 0, 5}, {0, 11, 3}, {0, -12, 4}};
    /** The two pylons on the rim: (dx, dz) from C; a column of 4 purpur, two end rods on top. */
    public static final int[][] PYLONS = {{24, 0}, {-24, 0}};
    /** A pylon's purpur rows, and the ticks between two rows as the pillars and the pylons rise (LineWall). */
    public static final int PYLON_HEIGHT = 4, ROW_DELAY = 3;
    /**
     * Ticks from the Ender realm's setup until all of it stands: the end rods come then, after every pillar's and pylon's
     * last row (a 5-high pillar's top row rises at 12).
     */
    public static final int ENDER_RISE_TICKS = PYLON_HEIGHT * ROW_DELAY + 2;
    /**
     * The Ender realm's upkeep, every this many ticks while it stands ({@link #enderUpkeep}): a pillar column or a pylon
     * that could not rise for a creature in its way rises once the way is free, and a pylon gets its rods then.
     */
    public static final int ENDER_UPKEEP_TICKS = 20;
    /**
     * What the Ender realm raises: purpur pillar (the pillars), purpur (the pylons' bodies), end rods standing up. None
     * changes in place (no tool's change, no wax: EnderRealmTests checks it), as TrialEvents.editGuarded requires of every
     * block a boss places.
     */
    public static final BlockState PILLAR_STATE = Blocks.PURPUR_PILLAR.defaultBlockState(), PYLON_STATE = Blocks.PURPUR_BLOCK.defaultBlockState(),
            ROD_STATE = Blocks.END_ROD.defaultBlockState().setValue(EndRodBlock.FACING, Direction.UP);
    /** Decision E7: a beam every 160 ticks a pylon (the second half a beat later), warned 30 ticks, the first 40 ticks in. */
    public static final int BEAM_FIRST = 40, BEAM_EVERY = 160, BEAM_WARNING = 30;
    /**
     * The beam's line (its length and half width) and the height of its ray over the floor: chest high, so the pillars
     * block it. 56 long, measured from its pylon: from either pylon it reaches every floor column of the throne to its far
     * corner, the rim and the gates too (the farthest some 55 off), so silencing one pylon leaves no spot out of the
     * other's reach.
     */
    public static final double BEAM_LENGTH = 56, BEAM_HALF_WIDTH = 1.0, BEAM_HEIGHT = 1.2;
    /** The beam as it is seen: one Fx2 beam this wide, for this many ticks. */
    private static final double BEAM_GLOW = 0.35;
    private static final int BEAM_FX_TICKS = 10;
    /** A stand-in's column of light ({@link #markColumn}): shown every this many ticks to the players within MARK_SEEN of it. */
    private static final int MARK_EVERY = 10;
    private static final double MARK_SEEN = 64;
    /**
     * Blink Chain: three points, a blink every 10 ticks from the impact. Not sooner: a player's damage immunity lasts 10
     * ticks after a hit and swallows an equal one, so a player where two cuts meet takes both (18 each, decision E5).
     */
    public static final int BLINK_WINDUP = 24, BLINK_EVERY = 10, BLINK_ACTIVE = 22, BLINK_RECOVERY = 16;
    public static final double BLINK_STEP = 6, BLINK_HALF_WIDTH = 1.0;
    /** Imperial Lance: three rings 3 wide round its spot, one every 12 ticks from the impact. */
    public static final int LANCE_WINDUP = 18, LANCE_EVERY = 12, LANCE_ACTIVE = 26, LANCE_RECOVERY = 12;
    public static final double LANCE_RING = 3;

    /**
     * An Imperial Lance as it was thrown: the spot where it sticks in the floor. Its three rings come from it (as a
     * lunge's hits from its {@link Line}), so a pattern can be replayed from it.
     */
    public record Lance(Vec3 at) {
        /** Ring k (0 to 2) round the spot: the circle of 3 first, then 3 to 6, then 6 to 9. */
        public Telegraph ring(int k) {
            return k == 0 ? Telegraph.circle(at, LANCE_RING) : Telegraph.ring(at, LANCE_RING * k, LANCE_RING * (k + 1));
        }
    }

    /** The running move's flat direction, held while it runs. */
    private Vec3 aim = new Vec3(0, 0, 1);
    /** The running Blink Chain's three points, where his body rests at each (a point that did not fit: the one before). */
    private final Vec3[] blink = new Vec3[3];
    /** Its three cuts as their warnings were drawn: from where he stood to the first point, then point to point; null for none. */
    private final Line[] blinkCuts = new Line[3];
    /** The warnings of its cuts (null for none): a chain that breaks off takes those still to come away. */
    private final WarningZone[] blinkWarnings = new WarningZone[3];
    /** Whether the running Blink Chain has ended early: a point that no longer fit when he got to it. */
    private boolean blinkStopped;
    private Lance lance = new Lance(Vec3.ZERO);

    /** Every pylon's bit ({@link #markedPylons}) and every rod's ({@link #rodsToPlace}). */
    private static final int ALL_PYLONS = (1 << PYLON_COUNT) - 1, ALL_RODS = (1 << 2 * PYLON_COUNT) - 1;
    /** Where each pylon's beam starts, floor level at its centre (a real pylon's or a marked spot's); set at the setup. */
    private final Vec3[] pylonAt = new Vec3[PYLON_COUNT];
    /**
     * The end rods still to place while the Ender realm stands, bit 2k + r for rod r (0 the lower) of pylon k. A rod
     * leaves it as it is placed, so none is ever placed twice: a rod a player broke stays broken. A pylon with none left
     * is armed ({@link #armed}). After a reload it holds the rods that stood at the save and those not placed yet.
     */
    private int rodsToPlace = ALL_RODS;
    /**
     * The marked spots, bit k for pylon k (the framework's stand-in, as the Sentinel Construct's marked pylons): a pylon
     * the arena refused (arena changes off, mob griefing, a claim), or every pylon away from a Zenith throne; never one
     * already armed. A marked spot fires on the pylons' clock with the same warning and beam; it has no rods, so nothing
     * silences it.
     */
    private int markedPylons;

    /** A pylon's end rods standing now (boss-placed blocks; broken ones are gone from the list). */
    public List<BlockPos> rods(int k) {
        return host.arena().positions(rodTag(k));
    }

    /** Whether pylon k is armed (while the Ender realm stands): every rod it gets is placed, and none comes back. */
    public boolean armed(int k) {
        return (rodsToPlace >> 2 * k & 3) == 0;
    }

    /** Whether pylon k is a marked spot (while the Ender realm stands): it fires with no pylon and no rods. */
    public boolean marked(int k) {
        return (markedPylons >> k & 1) != 0;
    }

    /**
     * Whether pylon k fires from its spot with no rod to break (while the Ender realm stands): a marked spot, or a pylon
     * not armed yet with no rod standing, kept down by a creature parked on its spot (an armor stand too) or still rising.
     * That stand-in fires at its beat as a marked spot does, its column of light shown ({@link #showsColumn}), until the
     * pylon has risen and been armed; from then on its rods decide ({@link #fires}). So no creature on a spot keeps a beam
     * off.
     */
    private boolean standIn(int k) {
        return marked(k) || !armed(k) && rods(k).isEmpty();
    }

    /**
     * Whether pylon k fires at its beat: a stand-in ({@link #standIn}) or a pylon with a rod standing. An armed pylon with
     * both its rods broken is silent for the rest of the phase: silenced means silent.
     */
    private boolean fires(int k) {
        return standIn(k) || !rods(k).isEmpty();
    }

    /** The beam's afterglow: 40 ticks, x1.5 from tier IV on (decision E7). */
    public int afterglowTicks() {
        return host.hazardTicks(AscendantDamage.AFTERGLOW_TICKS);
    }

    private static BlockPos pylonBase(BlockPos c, int k) {
        return c.offset(PYLONS[k][0], 0, PYLONS[k][1]);
    }

    /** The bottom blocks of a pillar's four columns. */
    private static List<BlockPos> pillarBases(BlockPos c, int[] s) {
        return List.of(c.offset(s[0], 0, s[1]), c.offset(s[0] + 1, 0, s[1]), c.offset(s[0], 0, s[1] + 1), c.offset(s[0] + 1, 0, s[1] + 1));
    }

    /**
     * The Ender realm's arena (spec §2.2 phase 2). On a throne the four broken pillars and the two pylons rise row by row
     * ({@link LineWall#raise}: each row on its row below, into free space only), then each pylon's two end rods,
     * {@link #ENDER_RISE_TICKS} after the setup, on a pylon whose top row stands ({@link #armPylon}). The pillars and the
     * pylons' bodies are fixed edits ({@link FirstAscendant#TAG_PILLARS}, {@link FirstAscendant#pylonTag}); the rods are
     * plain, there to be broken. A teardown while they rise stops the rest: a row rises only on its row below, which the
     * teardown restored, and the rods check the epoch. What a creature kept from rising rises later
     * ({@link #enderUpkeep}).
     * <p>
     * Where the arena refuses a pylon, it becomes a marked spot ({@link #markedPylons}), decided pylon by pylon: one that
     * rose stays a real pylon. Away from a Zenith throne no block changes and the pylons are marked spots, measured from
     * his home, on the ground there looked for from his feet down ({@link ZoneGround#groundUnder}: a ledge a block or two
     * over his feet is never taken), or at the height of his feet where there is none in reach, so the line and the column
     * are never drawn in the void and the beam can hit. Where the arena refuses every change (arena changes off, no mob
     * griefing there) that is decided at once: every pylon not armed is a marked spot, their hint goes out now, and no
     * pillar is tried, then or later. The hint says which: marked spots when there is one. A pylon a creature keeps from
     * rising fires from its spot meanwhile ({@link #standIn}).
     * <p>
     * Realms are set up only outside attacks (after a scene, after a reload, or a knight loaded straight into a phase):
     * LineWall's rows are the running attack's laters ({@link CelestialBoss#later}), so a setup during an attack that was
     * then cut short would stop every row still to rise. The upkeep raises those too. After a reload {@code saved} (the
     * realm's saved state, {@link #save}) keeps the marked spots and the rods: a rod a player broke stays broken, so a
     * silenced pylon stays silent, and it never becomes a marked spot, refused or not (it is armed: nothing of it is left to
     * place).
     */
    @Override
    public void setUp(@Nullable CompoundTag saved) {
        boolean restored = saved != null && saved.contains("Rods");
        rodsToPlace = restored ? saved.getByte("Rods") & ALL_RODS : ALL_RODS;
        markedPylons = restored ? saved.getByte("Marked") & ALL_PYLONS : 0;
        BlockPos c = host.throne();
        BlockPos centre = c != null ? c : host.home();
        for (int k = 0; k < PYLON_COUNT; k++) {
            BlockPos base = pylonBase(centre, k);
            Vec3 foot = Vec3.atBottomCenterOf(base);
            if (c == null) {
                double y = ZoneGround.groundUnder(host.level(), base.getX() + .5, base.getZ() + .5, host.getY(), 16);
                foot = new Vec3(foot.x, Double.isNaN(y) ? host.getY() : y, foot.z);
            }
            pylonAt[k] = foot;
        }
        if (c == null || !host.arena().allowed()) {
            // Nothing rises: away from a throne no block changes, and where the arena refuses every change no pillar is
            // tried. Every pylon not armed is a marked spot at once; a silenced one stays silent.
            for (int k = 0; k < PYLON_COUNT; k++) if (!armed(k)) markedPylons |= 1 << k;
            host.hint(markedPylons != 0 ? "ender_marked" : "ender_pylons");
            return;
        }
        ArenaEdits.Group pillars = host.arena().group(TAG_PILLARS, ArenaEditData.FOREVER);
        for (int[] s : PILLARS) LineWall.raise(host.boss(), pillarBases(c, s), s[2], r -> PILLAR_STATE, ROW_DELAY, pillars);
        for (int k = 0; k < PYLON_COUNT; k++) {
            if (marked(k)) continue;
            LineWall body = LineWall.raise(host.boss(), List.of(pylonBase(c, k)), PYLON_HEIGHT, r -> PYLON_STATE, ROW_DELAY,
                    host.arena().group(pylonTag(k), ArenaEditData.FOREVER));
            if (body.refused() && !armed(k)) markedPylons |= 1 << k; // armed: nothing left to place, a silenced pylon stays silent
        }
        int epoch = host.realmEpoch();
        host.laterUnlessDead(ENDER_RISE_TICKS, () -> {
            if (epoch != host.realmEpoch()) return;
            for (int k = 0; k < PYLON_COUNT; k++) armPylon(c, k);
        });
        enderUpkeep(c, epoch);
        host.hint(markedPylons != 0 ? "ender_marked" : "ender_pylons");
    }

    /**
     * The Ender realm's upkeep on the throne {@code c}, every {@link #ENDER_UPKEEP_TICKS} while the realm of {@code epoch}
     * stands: the missing rows of every pillar column and of every pylon not yet armed, one row a beat, bottom up, into
     * free space only (never into a creature: one standing on a spot holds that column back, an armor stand for good, and
     * a pylon held back fires from its spot meanwhile, {@link #standIn}), then, once its top row stands, that pylon's rods
     * ({@link #armPylon}). An armed pylon is left as it is, so rods a player broke never come back. A pylon row the arena
     * refuses makes that pylon a marked spot; a pillar's refused row leaves its column as it is.
     */
    private void enderUpkeep(BlockPos c, int epoch) {
        host.laterUnlessDead(ENDER_UPKEEP_TICKS, () -> {
            if (epoch != host.realmEpoch()) return;
            ArenaEdits.Group pillars = host.arena().group(TAG_PILLARS, ArenaEditData.FOREVER);
            for (int[] s : PILLARS) {
                for (BlockPos base : pillarBases(c, s)) raiseMissing(base, s[2], TAG_PILLARS, PILLAR_STATE, pillars);
            }
            for (int k = 0; k < PYLON_COUNT; k++) {
                if (marked(k) || armed(k)) continue;
                int stood = raiseMissing(pylonBase(c, k), PYLON_HEIGHT, pylonTag(k), PYLON_STATE, host.arena().group(pylonTag(k), ArenaEditData.FOREVER));
                if (stood == -2) markPylon(k);
                else if (stood == PYLON_HEIGHT) armPylon(c, k);
            }
            enderUpkeep(c, epoch);
        });
    }

    /**
     * A column's next missing row: the lowest row whose own edit ({@code tag}) does not stand is set where the space is
     * free ({@link LineWall#free}: no block, no creature), one row a call, so a column held back rises row by row once it
     * is free, as at the setup, not all at once. How many rows stand now from the bottom, the whole column at
     * {@code height}; -2 when the arena refused a free row.
     */
    private int raiseMissing(BlockPos base, int height, String tag, BlockState state, ArenaEdits.Group group) {
        boolean raised = false;
        for (int r = 0; r < height; r++) {
            BlockPos at = base.above(r);
            if (tag.equals(host.arena().standingTag(at))) continue;
            if (raised || !LineWall.free(host.level(), at)) return r;
            if (!group.set(at, state)) return -2;
            raised = true;
        }
        return height;
    }

    /**
     * Pylon k's end rods on the throne {@code c}, once its top row stands as his own edit: each rod still to place
     * ({@link #rodsToPlace}), the lower first, into free space only; a creature or a block in the way leaves the rest for
     * the next try ({@link #enderUpkeep}). A rod placed leaves the list for good. A rod the arena refuses makes the pylon
     * a marked spot. Nothing for an armed pylon or a marked spot.
     */
    private void armPylon(BlockPos c, int k) {
        if (armed(k) || marked(k)) return;
        BlockPos base = pylonBase(c, k);
        if (!pylonTag(k).equals(host.arena().standingTag(base.above(PYLON_HEIGHT - 1)))) return;
        ArenaEdits.Group rods = host.arena().group(rodTag(k), ArenaEditData.FOREVER);
        for (int r = 0; r < 2; r++) {
            int bit = 1 << 2 * k + r;
            if ((rodsToPlace & bit) == 0) continue;
            BlockPos at = base.above(PYLON_HEIGHT + r);
            if (!LineWall.free(host.level(), at)) return;
            if (!rods.set(at, ROD_STATE)) {
                markPylon(k);
                return;
            }
            rodsToPlace &= ~bit;
        }
    }

    /** Pylon k becomes a marked spot (the arena refused it), and the players near hear how to answer it. */
    private void markPylon(int k) {
        if (marked(k)) return;
        markedPylons |= 1 << k;
        host.hint("ender_marked");
    }

    /**
     * The Ender realm's state for the save ({@link FirstAscendant#addAdditionalSaveData}): {@code Rods}, the rods the
     * setup after the reload places (bit 2k + r: those standing now and those not placed yet; a silenced pylon, armed with
     * none standing, has none, so it stays silent), and {@code Marked}, the marked spots.
     */
    @Override
    public CompoundTag save() {
        int rods = rodsToPlace;
        BlockPos c = host.throne();
        if (c != null) {
            for (int k = 0; k < PYLON_COUNT; k++) {
                BlockPos base = pylonBase(c, k);
                for (BlockPos rod : rods(k)) {
                    int r = rod.getY() - base.getY() - PYLON_HEIGHT;
                    if (r >= 0 && r < 2) rods |= 1 << 2 * k + r;
                }
            }
        }
        CompoundTag t = new CompoundTag();
        t.putByte("Rods", (byte) rods);
        t.putByte("Marked", (byte) markedPylons);
        return t;
    }

    /**
     * The pylons' clock (decision E7, from the realm's setup): pylon k fires {@link #BEAM_FIRST} + k x 80 ticks in, then
     * every {@link #BEAM_EVERY}, unless it is silenced ({@link #fires}: a marked spot, a pylon not armed yet as its
     * stand-in, a pylon with a rod left), at {@link #beamTarget}. A spot that fires in place of a pylon shows its column
     * of light meanwhile ({@link #showsColumn}).
     */
    @Override
    public void tick(@Nullable LivingEntity target) {
        long t = host.realmTicks();
        for (int k = 0; k < PYLON_COUNT; k++) {
            Vec3 from = pylonAt[k];
            if (from == null) continue;
            long since = t - BEAM_FIRST - (long) k * (BEAM_EVERY / 2);
            if (t % MARK_EVERY == 0 && showsColumn(k, since)) markColumn(from);
            if (since < 0 || since % BEAM_EVERY != 0 || !fires(k)) continue;
            LivingEntity at = beamTarget(from, target);
            if (at != null) beam(from, flat(from, at.position()));
        }
    }

    /**
     * Whether pylon k's column of light shows now, {@code since} ticks after its first beat on its clock (negative before
     * it): only where a spot really fires in place of a pylon, since the column is a signal. A marked spot's always. A
     * pylon kept down's (not armed, no rod: {@link #standIn}) from {@link #MARK_EVERY} before its first beat on, so it
     * shows before the first beam it fires from its spot; never an ordinary pylon's while it rises in the realm's first
     * ticks, to be armed long before its first beat.
     */
    private boolean showsColumn(int k, long since) {
        return marked(k) || standIn(k) && since >= -MARK_EVERY;
    }

    /**
     * Whom a beam from {@code from} aims at: his target, if it is an enemy within {@link #BEAM_LENGTH} of the pylon
     * (measured flat), else the enemy player nearest the pylon within that reach; null for none.
     */
    private @Nullable LivingEntity beamTarget(Vec3 from, @Nullable LivingEntity target) {
        if (target != null && host.isEnemy(target) && Math.hypot(target.getX() - from.x, target.getZ() - from.z) <= BEAM_LENGTH) return target;
        LivingEntity best = null;
        double nearest = BEAM_LENGTH;
        for (Player p : host.level().getEntitiesOfClass(Player.class, new AABB(from, from).inflate(BEAM_LENGTH, 16, BEAM_LENGTH), host::isEnemy)) {
            double d = Math.hypot(p.getX() - from.x, p.getZ() - from.z);
            if (d <= nearest) {
                nearest = d;
                best = p;
            }
        }
        return best;
    }

    /**
     * A stand-in's column of light over {@code foot} (a marked spot's, or a pylon's kept down: {@link #standIn}), so the
     * players see where its beam comes from: seen across the throne.
     */
    private void markColumn(Vec3 foot) {
        if (!(host.level() instanceof ServerLevel sl)) return;
        for (ServerPlayer sp : sl.players()) {
            if (sp.distanceToSqr(foot) <= MARK_SEEN * MARK_SEEN) {
                sl.sendParticles(sp, ParticleTypes.END_ROD, true, foot.x, foot.y + 2.5, foot.z, 8, 0.12, 1.2, 0.12, 0);
            }
        }
    }

    /**
     * A pylon's beam from {@code from} (floor level at the pylon's centre, or a marked spot's) along the flat unit
     * {@code dir}: a warning line for 30 ticks, then 20 to each enemy on the line whom a chest-high ray from just outside
     * the pylon reaches (a pillar, or any block, between them blocks it: {@link #clearShot}), and an afterglow on the line,
     * 8 a pulse on the one clock for those the ray reaches, for 40 ticks (tier IV 60), twice (three times:
     * {@link #pulsedFor}). Both are hazards from the pylon, not blows of his ({@link CelestialBoss#strikeHazard}): a shield
     * raised toward him does not stop a beam from a pylon behind its holder, and nobody is knocked away from him. An arena
     * zone, owned by no attack; a teardown meanwhile (the realm's epoch) cancels the beam, takes its warning away and ends
     * its afterglow. Public for tests.
     */
    public void beam(Vec3 from, Vec3 dir) {
        Telegraph line = Telegraph.line(from, from.add(dir.scale(BEAM_LENGTH)), BEAM_HALF_WIDTH);
        WarningZone warning = host.arenaZone(line, Realm.ENDER.colour(), BEAM_WARNING);
        host.realmZones().removeIf(WarningZone::isRemoved); // run out: the list keeps only the standing ones
        if (warning != null) host.realmZones().add(warning);
        int epoch = host.realmEpoch();
        host.laterUnlessDead(BEAM_WARNING, () -> {
            if (epoch != host.realmEpoch()) return;
            Vec3 eye = from.add(dir).add(0, BEAM_HEIGHT, 0);
            for (LivingEntity e : host.enemiesIn(line)) if (clearShot(eye, e)) host.strikeHazard(e, AscendantDamage.BEAM);
            host.realmHazards().removeIf(Hazard::gone); // burnt out: the list keeps only the standing ones
            host.realmHazards().add(Hazard.start(host.boss(), line, pulsedFor(afterglowTicks()), AscendantDamage.DOT_GATE, Realm.ENDER.colour(), v -> {
                if (epoch == host.realmEpoch() && clearShot(eye, v)) host.dot().strike(host.boss(), v, AscendantDamage.AFTERGLOW);
            }));
            // The ray as it is seen: one beam up to the first block in its way, a pillar's shadow left dark.
            BlockHitResult stop = host.level().clip(new ClipContext(eye, eye.add(dir.scale(BEAM_LENGTH)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, host.boss()));
            double reach = stop.getType() == HitResult.Type.MISS ? BEAM_LENGTH : stop.getLocation().distanceTo(eye);
            if (reach > 0.5) host.fx(Fx2.beam(eye, eye.add(dir.scale(reach)), BEAM_GLOW, BEAM_FX_TICKS).color(Realm.ENDER.colour()));
            host.playSound(SoundEvents.BEACON_DEACTIVATE, 2f, 1.6f);
        });
    }

    /** Whether a chest-high ray from {@code eye} reaches {@code e} (chest high too) without a block between. */
    private boolean clearShot(Vec3 eye, LivingEntity e) {
        Vec3 to = e.position().add(0, BEAM_HEIGHT, 0);
        return host.level().clip(new ClipContext(eye, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, host.boss())).getType() == HitResult.Type.MISS;
    }

    @Override
    public void registerMoves(List<BossAttack> attacks) {
        // He marks three points with warning lines, then blinks through all three, cutting along the lines.
        attacks.add(BossAttack.of("blink_chain").phases(1, 1).range(0, 24).cooldown(140).weight(10)
                .windup(BLINK_WINDUP).active(BLINK_ACTIVE).recovery(BLINK_RECOVERY)
                .onStart((b, t, i) -> {
                    host.freshStrikes();
                    planBlinks(t);
                    for (int k = 0; k < 3; k++) {
                        blinkWarnings[k] = blinkCuts[k] == null ? null
                                : host.telegraph(blinkCuts[k].zone(), Realm.ENDER.colour(), untilHit(i, BLINK_WINDUP + k * BLINK_EVERY));
                    }
                })
                .onImpact((b, t, i) -> blinkTo(0))
                .onTick((b, t, i) -> {
                    int k = i - BLINK_WINDUP;
                    if (k > 0 && k % BLINK_EVERY == 0 && k / BLINK_EVERY < 3) blinkTo(k / BLINK_EVERY);
                    else if (k < 0) host.holdFacing(host.position().add(aim));
                }));

        // He throws a spear of ender energy into the floor; three warning rings pulse round it.
        attacks.add(BossAttack.of("imperial_lance").phases(1, 1).range(0, 24).cooldown(120).weight(10)
                .windup(LANCE_WINDUP).active(LANCE_ACTIVE).recovery(LANCE_RECOVERY)
                .onStart((b, t, i) -> {
                    host.freshStrikes();
                    lance = new Lance(host.floor(t.position()));
                    for (int k = 0; k < 3; k++) host.telegraph(lance.ring(k), Realm.ENDER.colour(), untilHit(i, LANCE_WINDUP + k * LANCE_EVERY));
                })
                .onImpact((b, t, i) -> lancePulse(0))
                .onTick((b, t, i) -> {
                    int k = i - LANCE_WINDUP;
                    if (k >= 0 && k % 4 == 0) for (int y = 0; y < 3; y++) host.particles(ParticleTypes.END_ROD, lance.at().add(0, y, 0), 1, 0);
                    if (k > 0 && k % LANCE_EVERY == 0 && k / LANCE_EVERY < 3) lancePulse(k / LANCE_EVERY);
                }));
    }

    /**
     * Blink Chain's points and cuts: the first point on the ground under his target, the next two {@link #BLINK_STEP} on
     * each, turned 60 degrees to one side and then back (a zigzag through the target). Each where his body rests
     * ({@link KnightMotion#restAt}: its ground looked for from the point before, the first from the target's feet, as
     * Verdict's landing is), at most Verdict's leap height ({@link FirstAscendant#VERDICT_HEIGHT}) off the point before
     * (he himself for the first), inside the leash. Where his body does not fit at the first point (a target hugging a
     * pillar's face), the point is pulled back half a block at a time towards him, as Verdict's landing is
     * ({@link KnightMotion#restToward}). A later point where his body does not fit (a pillar, the rim, a hole, a wall), or
     * a first one with no spot at all, is no blink: he stays at the point before, and that cut is neither drawn nor made.
     * The cuts run from where he stands to the first point, then on from point to point, as lines
     * {@link #BLINK_HALF_WIDTH} to each side.
     */
    private void planBlinks(LivingEntity t) {
        aim = flat(host.position(), t.position());
        Vec3[] raw = new Vec3[3];
        raw[0] = t.position();
        raw[1] = raw[0].add(aim.yRot((float) Math.toRadians(60)).scale(BLINK_STEP));
        raw[2] = raw[1].add(aim.yRot((float) Math.toRadians(-60)).scale(BLINK_STEP));
        blinkStopped = false;
        Vec3 prev = host.position(), cutFrom = host.floor(host.position());
        for (int k = 0; k < 3; k++) {
            Vec3 at;
            if (k == 0) {
                at = host.motion().restToward(t, Double.MAX_VALUE);
            } else {
                Vec3 p = raw[k];
                double h = host.motion().inLeash(p) ? host.motion().restAt(p, prev.y, VERDICT_DEPTH) : Double.NaN;
                at = Double.isNaN(h) || Math.abs(h - prev.y) > VERDICT_HEIGHT ? null : new Vec3(p.x, h, p.z);
            }
            if (at == null) {
                blink[k] = prev;
                blinkCuts[k] = null;
                continue;
            }
            blink[k] = at;
            blinkCuts[k] = Line.between(cutFrom, at, BLINK_HALF_WIDTH);
            prev = at;
            cutFrom = at;
        }
    }

    /**
     * The k-th blink (announced: CelestialBoss.teleportTo) and its cut, each player once a cut. The point is checked again
     * as he takes it, as Verdict's landing is ({@link KnightMotion#restAt}: a hole opened, a block put there since the
     * warning): one that no longer fits ends the chain where he stands, with no cut, this one or any after it (the warning
     * is the contract: no hit beyond where he got), and takes the warnings of the cuts that will not come away.
     */
    private void blinkTo(int k) {
        Line cut = blinkCuts[k];
        if (blinkStopped || cut == null) return;
        Vec3 to = blink[k];
        double h = host.motion().inLeash(to) ? host.motion().restAt(to, to.y, VERDICT_DEPTH) : Double.NaN;
        if (Double.isNaN(h) || Math.abs(h - host.getY()) > VERDICT_HEIGHT) {
            blinkStopped = true;
            for (int j = k; j < 3; j++) {
                if (blinkWarnings[j] != null && !blinkWarnings[j].isRemoved()) blinkWarnings[j].discard();
            }
            host.dust(host.position().add(0, 1.2, 0), Realm.ENDER.colour(), 12, 0.6); // the chain breaks off: dust, no cut
            return;
        }
        host.particles(ParticleTypes.PORTAL, host.position().add(0, 1.5, 0), 20, 0.5);
        host.teleportTo(to.x, h, to.z);
        host.hitAll(cut.zone(), AscendantDamage.BLINK);
        host.playSound(SoundEvents.ENDERMAN_TELEPORT, 1.5f, 0.8f);
    }

    /**
     * Ring k's pulse: each player in it once. A hazard: the rings pulse out from the spear planted in the floor, aimed at
     * no one, not from him (the spear itself strikes nobody as it lands), so they pass shields and knock nobody back.
     */
    private void lancePulse(int k) {
        host.hitAll(lance.ring(k), AscendantDamage.LANCE, true);
        for (int a = 0; a < 360; a += 20) {
            Vec3 d = new Vec3(0, 0, 1).yRot((float) Math.toRadians(a));
            host.dust(lance.at().add(d.scale(LANCE_RING * (k + 1))).add(0, 0.3, 0), Realm.ENDER.colour(), 1, 0.05);
        }
        host.playSound(SoundEvents.AMETHYST_BLOCK_RESONATE, 2f, 0.6f + 0.2f * k);
    }
}

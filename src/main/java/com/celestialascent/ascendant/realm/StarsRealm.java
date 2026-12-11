package com.celestialascent.ascendant.realm;

import com.celestialascent.ascendant.AscendantDamage;
import com.celestialascent.ascendant.Constellation;
import com.celestialascent.ascendant.FirstAscendant;
import com.celestialascent.ascendant.FirstAscendant.Line;
import com.celestialascent.ascendant.StarsSky;
import com.celestialascent.boss.ArenaEditData;
import com.celestialascent.boss.ArenaEdits;
import com.celestialascent.boss.BossAttack;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.Telegraph;
import com.celestialascent.zenith.Realm;
import com.celestialascent.zenith.ZenithBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;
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

import static com.celestialascent.ascendant.FirstAscendant.TAG_STARS;
import static com.celestialascent.ascendant.KnightMotion.flat;

/**
 * The Stars realm, his third (spec §2.2 phase 3; decision E7): on a throne star glass over the floor within 26 of C, the
 * Zenith's sky dark on the client ({@link StarsSky}), and constellations igniting round his home on their clock. Its
 * moves: Starfall and Light Crescent.
 */
public final class StarsRealm extends KnightRealm {
    public StarsRealm(RealmHost host) {
        super(host, "Stars");
    }

    public static final List<String> STARS_MOVES = List.of("starfall", "star_crescent");
    /** The star glass's reach from C. */
    public static final double STARS_RADIUS = 26;
    /**
     * The star glass and its stars below: black stained glass over the floor, a sea lantern in the brick layer under it.
     * Neither changes in place (no tool's change, no wax: StarsRealmTests checks it), as TrialEvents.editGuarded requires
     * of every block a boss places.
     */
    public static final BlockState STAR_GLASS = Blocks.BLACK_STAINED_GLASS.defaultBlockState(), STAR_LANTERN = Blocks.SEA_LANTERN.defaultBlockState();
    /** Decision E7: a constellation every 300 ticks, the first 60 ticks in; warned 60, 5 less each, never under 40. */
    public static final int CONSTELLATION_FIRST = 60, CONSTELLATION_EVERY = 300, CONSTELLATION_WARNING = 60, CONSTELLATION_MIN_WARNING = 40;
    /** A constellation's stars ({@link Constellation}) on the ring 6 to 22 from his home, at least 6 apart; its lines 1.5 wide; a star's own circle. */
    public static final double CONSTELLATION_INNER = 6, CONSTELLATION_REACH = 22, STAR_SPACING = 6, CONSTELLATION_HALF_WIDTH = 0.75, STAR_RADIUS = 1.0;
    /** Starfall: STARFALL_WAVES (three) waves, one every 14 ticks from the impact, a circle following each player. */
    public static final int STARFALL_WINDUP = 16, STARFALL_EVERY = 14, STARFALL_ACTIVE = 30, STARFALL_RECOVERY = 12, STARFALL_WAVES = 3;
    /** A wave's circle, the players it follows (within 32 of him), and the column over a circle its stars fall through. */
    public static final double STARFALL_RADIUS = 2.5, STARFALL_REACH = 32, STARFALL_HEIGHT = 24;
    /**
     * Light Crescent: from the impact it flies out along its line to the tip in CRESCENT_BACK / 2 ticks and back to him in
     * as many, home CRESCENT_BACK ticks after the impact ({@link #crescentAt}).
     */
    public static final int CRESCENT_WINDUP = 16, CRESCENT_BACK = 16, CRESCENT_ACTIVE = 18, CRESCENT_RECOVERY = 12;
    public static final double CRESCENT_LENGTH = 18, CRESCENT_HALF_WIDTH = 1.5;

    /** The n-th constellation's warning: 60, 5 less each, never under 40. */
    public static int constellationWarning(int n) {
        return Math.max(CONSTELLATION_MIN_WARNING, CONSTELLATION_WARNING - 5 * n);
    }

    /** The running Starfall's next circles (one on the ground under each player it follows) and the waves it has struck. */
    private final List<Vec3> starfallSpots = new ArrayList<>();
    private int starfallWaves;
    /** The running move's flat direction, held while it runs. */
    private Vec3 aim = new Vec3(0, 0, 1);
    /** The running Light Crescent's line, as its warning was drawn: both its passes sweep it. */
    private Line crescent = new Line(Vec3.ZERO, new Vec3(0, 0, 1), CRESCENT_LENGTH, CRESCENT_HALF_WIDTH);
    /** Whom the running Light Crescent struck on its way out, and on its way back: each player once a pass. */
    private Set<UUID> crescentOut = new HashSet<>(), crescentBack = new HashSet<>();
    /** The constellation drawn last since the realm's setup, or null: what its warning shows. */
    private @Nullable Constellation drawn;

    /**
     * The constellation drawn last since the realm's setup ({@link #constellation}), or null for none yet: what its
     * warning shows. Read only (the arena proof of its gaps reads it through FirstAscendant.lastConstellation, which
     * answers null while the Stars realm does not stand).
     */
    public @Nullable Constellation lastConstellation() {
        return drawn;
    }

    /**
     * How far along its line the Light Crescent flies {@code k} ticks after the impact: out to its tip
     * ({@link #CRESCENT_LENGTH}) over the first {@link #CRESCENT_BACK} / 2 ticks, back to him over the next as many; 0
     * before the impact and from its return on.
     */
    public static double crescentAt(int k) {
        int half = CRESCENT_BACK / 2;
        if (k <= 0 || k >= CRESCENT_BACK) return 0;
        return CRESCENT_LENGTH * (k <= half ? k : CRESCENT_BACK - k) / half;
    }

    /**
     * The Stars realm's arena (spec §2.2 phase 3, on a throne only): the Zenith floor's top within 26 of C turns to star
     * glass, spreading outward ring by ring ({@link FirstAscendant#spreadOverFloor}), with a sea lantern in the brick
     * layer under every eleventh column as the stars below. Both are fixed edits ({@link FirstAscendant#TAG_STARS}); a
     * teardown restores them at once. The sky darkens on the client from his synced phase ({@link StarsSky}). The hint
     * comes on every preset and anywhere: constellations change no blocks, so it does not wait for a throne.
     */
    @Override
    public void setUp(@Nullable CompoundTag saved) {
        drawn = null;
        host.hint("stars_constellation");
        BlockPos c = host.throne();
        if (c == null) return;
        ArenaEdits.Group g = host.arena().group(TAG_STARS, ArenaEditData.FOREVER);
        host.spreadOverFloor(c, 0, STARS_RADIUS, pos -> {
            g.set(pos, STAR_GLASS);
            int dx = pos.getX() - c.getX(), dz = pos.getZ() - c.getZ();
            // The lantern goes into the brick layer under the floor's top (the template's two layers under it are bricks).
            if (Math.floorMod(dx * 7 + dz * 13, 11) == 0 && host.level().getBlockState(pos.below()).is(ZenithBlocks.ZENITH_BRICKS.get())) {
                g.set(pos.below(), STAR_LANTERN);
            }
        });
    }

    /**
     * The constellations' clock (decision E7, from the realm's setup): the n-th (0 first) {@link #CONSTELLATION_FIRST} +
     * n x {@link #CONSTELLATION_EVERY} ticks in, warned {@link #constellationWarning}(n) ticks.
     */
    @Override
    public void tick(@Nullable LivingEntity target) {
        long t = host.realmTicks() - CONSTELLATION_FIRST;
        if (t < 0 || t % CONSTELLATION_EVERY != 0) return;
        int n = (int) (t / CONSTELLATION_EVERY);
        constellation(Constellation.draw(host.getRandom().nextLong(), n), constellationWarning(n));
    }

    /**
     * A constellation round his home's middle, on every preset and anywhere (it changes no blocks): its lines and stars
     * warned for {@code warning} ticks as the realm's own zones ({@link RealmHost#addRealmZone}), then 22 once to each
     * enemy under any of them (decision E5); a player in its gaps takes nothing. The lines ignite over the platform aimed
     * at no one: a hazard ({@link CelestialBoss#strikeHazard}), so a shield raised toward him stops nothing and nobody is
     * knocked away from him. A teardown meanwhile (the realm's epoch) takes its warnings away and cancels the hit. Public
     * for tests.
     */
    public void constellation(Constellation k, int warning) {
        drawn = k;
        Vec3 middle = Vec3.atBottomCenterOf(host.home());
        List<Telegraph> zones = k.zones(middle);
        for (Telegraph z : zones) host.addRealmZone(host.arenaZone(z, Realm.STARS.colour(), warning));
        int epoch = host.realmEpoch();
        host.laterUnlessDead(warning, () -> {
            if (epoch != host.realmEpoch()) return;
            // One pattern over all its lines and stars: a player is marked only where a strike struck, as hit() marks.
            Set<UUID> pattern = new HashSet<>();
            for (Telegraph z : zones) {
                for (LivingEntity e : host.enemiesIn(z)) if (!pattern.contains(e.getUUID()) && host.strikeHazard(e, AscendantDamage.CONSTELLATION)) pattern.add(e.getUUID());
            }
            for (Vec3 s : k.stars()) host.particles(ParticleTypes.FIREWORK, middle.add(s).add(0, 0.5, 0), 8, 0.3);
            host.playSound(SoundEvents.FIREWORK_ROCKET_TWINKLE, 2f, 1f);
        });
    }

    @Override
    public void registerMoves(List<BossAttack> attacks) {
        // Stars fall into warning circles, one following each player near, three waves.
        attacks.add(BossAttack.of("starfall").phases(2, 2).range(0, STARFALL_REACH).cooldown(140).weight(10).persists()
                .windup(STARFALL_WINDUP).active(STARFALL_ACTIVE).recovery(STARFALL_RECOVERY)
                .onStart((b, t, i) -> {
                    host.freshStrikes();
                    starfallWaves = 0;
                    markStarfall(true);
                })
                .onImpact((b, t, i) -> starfallWave())
                .onTick((b, t, i) -> {
                    int k = i - STARFALL_WINDUP;
                    if (k > 0 && k % STARFALL_EVERY == 0 && k / STARFALL_EVERY < STARFALL_WAVES) starfallWave();
                }));

        // A crescent of starlight flies out along its warning line and comes back along it, sweeping it both ways. His
        // slash, thrown: a blow, so a shield raised toward him blocks it.
        attacks.add(BossAttack.of("star_crescent").phases(2, 2).range(0, CRESCENT_LENGTH).cooldown(110).weight(10)
                .windup(CRESCENT_WINDUP).active(CRESCENT_ACTIVE).recovery(CRESCENT_RECOVERY)
                .onStart((b, t, i) -> {
                    host.freshStrikes();
                    aim = flat(host.position(), t.position());
                    crescent = new Line(host.floor(host.position()), aim, CRESCENT_LENGTH, CRESCENT_HALF_WIDTH);
                    crescentOut = new HashSet<>();
                    crescentBack = new HashSet<>();
                    host.telegraph(crescent.zone(), Realm.STARS.colour());
                })
                .onImpact((b, t, i) -> {
                    // The whole line stays warned, filling, until the crescent is home: every hit of both passes lands
                    // while it stands.
                    host.telegraph(crescent.zone(), Realm.STARS.colour(), CRESCENT_BACK);
                    host.playSound(SoundEvents.AMETHYST_BLOCK_CHIME, 2f, 1.4f);
                })
                .onTick((b, t, i) -> {
                    int k = i - CRESCENT_WINDUP;
                    if (k < 0) {
                        host.holdFacing(host.position().add(aim));
                        return;
                    }
                    crescentPass(k);
                    host.dust(crescent.from().add(crescent.dir().scale(crescentAt(k))).add(0, 1.2, 0), Realm.STARS.colour(), 4, 0.4);
                    if (k == CRESCENT_BACK) host.playSound(SoundEvents.AMETHYST_BLOCK_CHIME, 2f, 1.0f);
                }));
    }

    /**
     * The Light Crescent {@code k} ticks after the impact, sweeping its line as the lunge sweeps his: on its way out the
     * stretch from him to where it flies now ({@link #crescentAt}), on its way back the stretch from where it flies now to
     * its tip, each player once a pass ({@link FirstAscendant#hit}: one the victim's damage immunity swallowed is tried
     * again while they stay in the stretch swept so far). Nobody is hit before the crescent reaches them. It crosses a
     * player 10 ticks apart or more, past vanilla's 10-tick damage immunity, only up to some 6.5 blocks out. From some 7
     * to 13.5 blocks out both hits still land: the return passes within the immunity, and {@link FirstAscendant#hit} tries
     * it again once the immunity ends, at most 6 ticks after it passed and never later than k = 16, its home. Beyond 13.5
     * blocks the immunity swallows the return's equal hit.
     */
    private void crescentPass(int k) {
        int half = CRESCENT_BACK / 2;
        if (k >= 1 && k <= half) {
            for (LivingEntity e : host.enemiesIn(crescent.zone(crescentAt(k)))) host.hit(e, AscendantDamage.CRESCENT, crescentOut);
        }
        if (k >= half && k <= CRESCENT_BACK) {
            for (LivingEntity e : host.enemiesIn(crescent.zone(crescentAt(k), CRESCENT_LENGTH))) host.hit(e, AscendantDamage.CRESCENT, crescentBack);
        }
    }

    /**
     * The next wave's circles, one on the ground under each enemy player near ({@link FirstAscendant#groundUnder}): in the
     * windup a warning full at the impact, after a wave one full on the next wave, {@link #STARFALL_EVERY} ticks later.
     * Each stands, filling, until its stars fall, and goes with the attack if it is cut short.
     */
    private void markStarfall(boolean windup) {
        starfallSpots.clear();
        for (Player p : host.playersNear(STARFALL_REACH)) {
            if (!host.isEnemy(p)) continue;
            Vec3 spot = host.groundUnder(p);
            starfallSpots.add(spot);
            Telegraph circle = Telegraph.circle(spot, STARFALL_RADIUS);
            if (windup) host.telegraph(circle, Realm.STARS.colour());
            else host.telegraph(circle, Realm.STARS.colour(), STARFALL_EVERY);
        }
    }

    /**
     * One wave: the stars fall through the column over each marked circle ({@link FirstAscendant#enemiesInColumn}, as
     * every boss's falling stars do), each player struck once a wave; then the next wave is marked where the players stand
     * now. What falls from the sky is a hazard: it passes shields and knocks nobody away from him.
     */
    private void starfallWave() {
        Set<UUID> pattern = new HashSet<>();
        for (Vec3 spot : starfallSpots) {
            for (LivingEntity e : host.enemiesInColumn(Telegraph.circle(spot, STARFALL_RADIUS), STARFALL_HEIGHT)) host.hit(e, AscendantDamage.STARFALL, pattern, true);
            host.particles(ParticleTypes.END_ROD, spot.add(0, 3, 0), 10, 0.4);
        }
        host.playSound(SoundEvents.FIREWORK_ROCKET_BLAST, 2f, 0.8f);
        if (++starfallWaves < STARFALL_WAVES) markStarfall(false);
    }
}

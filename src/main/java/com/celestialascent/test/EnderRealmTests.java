package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.ascendant.Ascendant;
import com.celestialascent.ascendant.AscendantDamage;
import com.celestialascent.ascendant.FirstAscendant;
import com.celestialascent.ascendant.realm.EnderRealm;
import com.celestialascent.boss.ArenaEdits;
import com.celestialascent.boss.BossHazardDamage;
import com.celestialascent.boss.Telegraph;
import com.celestialascent.boss.WarningZone;
import com.celestialascent.boss.difficulty.BossTuning;
import com.celestialascent.zenith.Realm;
import com.celestialascent.zenith.ZenithArena;
import com.celestialascent.zenith.ZenithLampBlock;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** B3a Task 12: the Ender realm (spec §2.2 phase 2; decisions E7, E8), and its amendment. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class EnderRealmTests {
    static final String ENDER = "b3a_ender";
    /** The marked spots' test: a batch of its own, since it turns arena changes off for the whole server while it runs. */
    static final String ENDER_REFUSED = "b3a_ender_refused";
    private static final int START = AscendantKitTests.START;
    /** The four columns of a pillar, from its north-west corner (a block's four corners too). */
    private static final int[][] COLUMNS = {{0, 0}, {1, 0}, {0, 1}, {1, 1}};

    /** A sturdy survival player standing still at C + (dx, 0, dz), on the throne's floor; removed when the test ends. */
    private static ServerPlayer onThrone(GameTestHelper h, BlockPos c, double dx, double dz) {
        ServerPlayer p = TrialTestKit.player(h, new Vec3(c.getX() + dx, c.getY(), c.getZ() + dz));
        TrialArenaMechanicsTests.sturdy(p);
        TrialArenaMechanicsTests.stand(p);
        return p;
    }

    /** Pylon k's spot on the throne round {@code c}: floor level at its centre, where its beam and its column start. */
    private static Vec3 pylonSpot(BlockPos c, int k) {
        return Vec3.atBottomCenterOf(c.offset(EnderRealm.PYLONS[k][0], 0, EnderRealm.PYLONS[k][1]));
    }

    /**
     * How often a test player was shown the column of light over {@code spot} so far (its end rod particles, sent over
     * the spot's centre: the connection keeps every packet), the signal of a spot that fires in place of a pylon.
     */
    private static int columnsShown(ServerPlayer p, Vec3 spot) {
        if (!(p.connection.getConnection().channel() instanceof EmbeddedChannel channel)) return 0;
        int n = 0;
        for (Object o : channel.outboundMessages()) {
            if (o instanceof ClientboundLevelParticlesPacket pk && pk.getParticle().getType() == ParticleTypes.END_ROD
                    && Math.abs(pk.getX() - spot.x) < 1e-3 && Math.abs(pk.getZ() - spot.z) < 1e-3) n++;
        }
        return n;
    }

    /**
     * On a placed throne the four pillars and the two pylons rise, every block of them, each pylon with its two end rods,
     * the Ender lamp lights and the pylons' hint reaches a player near. The amendment: the pillars and the pylons' bodies
     * are fixed edits (TAG_PILLARS, pylonTag), the rods plain (rodTag), so a survival player's break of a pillar block or a
     * pylon block is refused and that of a rod let through (the pylon keeps its other rod); the fall rescue never lands on
     * a pillar, even searched from a pillar's own top (its nearest candidate). His realm runs from its setup (its clock
     * set right after it, PINNED): while the pylons rise, and on to pylon 0's first beat, no column of light (the
     * signal of a spot that fires in place of a pylon) shows over either pylon's spot. At BEAM_FIRST pylon 0 fires on his
     * clock, once: its warning, then 20 to the player in the open, the real pylon's own column not in the ray's way. At
     * the next stage change (a fresh beam warned just before it) every block of them is restored, no edit of his is left,
     * no zone of the realm either (the afterglow, the fresh warning whose hit never comes), and the lamp goes dark.
     */
    @GameTest(template = CoreTests.FLOOR, batch = ENDER, timeoutTicks = 200)
    public static void pylonsAndPillarsRise(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos c = TrialTestKit.zenithArena(h, TrialTestKit.K_REALM_ENDER);
        ServerPlayer p = onThrone(h, c, 6.5, 8.5); // in the open, a clear line to pylon 0 (east), past every pillar
        FirstAscendant k = AscendantKitTests.knightOnThrone(h, c, 1);
        k.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0); // he holds C
        pinClock(h, k); // his realm's clock runs from just after its setup, through the rise
        float[] onP = TrialArenaMechanicsTests.tracker(h, k, p);
        int risen = 5 + EnderRealm.ENDER_RISE_TICKS; // his first tick sets the realm up; the rods last, with a margin
        h.runAfterDelay(risen, () -> {
            for (int q = 0; q < FirstAscendant.PYLON_COUNT; q++) CoreTests.eq(h, 0, columnsShown(p, pylonSpot(c, q)), "no column over pylon " + q + " as it rose");
            CoreTests.eq(h, 1, k.realmUp(), "the Ender realm stands");
            for (int[] s : EnderRealm.PILLARS) {
                for (int[] d : COLUMNS) {
                    for (int y = 0; y < s[2]; y++) {
                        BlockPos at = c.offset(s[0] + d[0], y, s[1] + d[1]);
                        h.assertTrue(level.getBlockState(at).is(Blocks.PURPUR_PILLAR), "pillar block at C + " + at.subtract(c) + ": " + level.getBlockState(at));
                    }
                    h.assertTrue(level.getBlockState(c.offset(s[0] + d[0], s[2], s[1] + d[1])).isAir(), "a pillar " + s[2] + " high at " + s[0] + "," + s[1]);
                }
            }
            for (int q = 0; q < FirstAscendant.PYLON_COUNT; q++) {
                BlockPos base = c.offset(EnderRealm.PYLONS[q][0], 0, EnderRealm.PYLONS[q][1]);
                for (int y = 0; y < EnderRealm.PYLON_HEIGHT; y++) h.assertTrue(level.getBlockState(base.above(y)).is(Blocks.PURPUR_BLOCK), "pylon " + q + " row " + y);
                CoreTests.eq(h, 2, k.rods(q).size(), "pylon " + q + " carries two rods");
                h.assertTrue(level.getBlockState(base.above(EnderRealm.PYLON_HEIGHT)).is(Blocks.END_ROD)
                        && level.getBlockState(base.above(EnderRealm.PYLON_HEIGHT + 1)).is(Blocks.END_ROD), "pylon " + q + "'s rods on its top");
            }
            h.assertTrue(level.getBlockState(c.offset(ZenithArena.lamp(Realm.ENDER))).getValue(ZenithLampBlock.LIT), "the Ender lamp is lit");
            h.assertTrue(ZenithTestKit.receivedOnActionBar(p, "message.celestialascent.hint.ender_pylons"), "the pylons' hint reached the player");

            // The cover is fixed, the rods are not (the amendment).
            BlockPos pillar = c.offset(EnderRealm.PILLARS[0][0], 1, EnderRealm.PILLARS[0][1]);
            BlockPos pylon = c.offset(EnderRealm.PYLONS[0][0], 1, EnderRealm.PYLONS[0][1]);
            CoreTests.eq(h, FirstAscendant.TAG_PILLARS, k.arena().standingTag(pillar), "a pillar block's tag");
            CoreTests.eq(h, FirstAscendant.pylonTag(0), k.arena().standingTag(pylon), "a pylon block's tag");
            CoreTests.eq(h, FirstAscendant.rodTag(1), k.arena().standingTag(k.rods(1).get(0)), "a rod's tag");
            h.assertFalse(p.gameMode.destroyBlock(pillar), "the survival player breaks no pillar block");
            h.assertFalse(p.gameMode.destroyBlock(pylon), "nor a pylon block");
            h.assertTrue(level.getBlockState(pillar).is(Blocks.PURPUR_PILLAR) && level.getBlockState(pylon).is(Blocks.PURPUR_BLOCK), "both still stand");
            BlockPos rod = k.rods(1).get(0);
            h.assertTrue(p.gameMode.destroyBlock(rod), "the survival player breaks a rod of pylon 1: let through");
            h.assertTrue(level.getBlockState(rod).isAir(), "the rod is gone");
            CoreTests.eq(h, 1, k.rods(1).size(), "pylon 1 keeps its other rod");
            h.assertTrue(ArenaEdits.isFixed(FirstAscendant.TAG_PILLARS) && ArenaEdits.isFixed(FirstAscendant.pylonTag(0))
                    && ArenaEdits.isFixed(FirstAscendant.pylonTag(1)), "the pillars and both pylons' bodies are fixed");
            h.assertFalse(ArenaEdits.isFixed(FirstAscendant.rodTag(0)) || ArenaEdits.isFixed(FirstAscendant.rodTag(1)), "the rods are not");

            // The fall rescue never lands on a pillar (the amendment): not from C, nor searched from a pillar's own top.
            CoreTests.eq(h, Vec3.atBottomCenterOf(c), ZenithArena.safeFloor(level, c), "from C the rescue lands on C");
            for (int[] s : EnderRealm.PILLARS) {
                Vec3 spot = ZenithArena.safeFloor(level, c.offset(s[0], s[2], s[1]));
                BlockState under = spot == null ? Blocks.AIR.defaultBlockState() : level.getBlockState(BlockPos.containing(spot).below());
                h.assertFalse(under.is(Blocks.PURPUR_PILLAR) || under.is(Blocks.PURPUR_BLOCK),
                        "searched from the top of the pillar at " + s[0] + "," + s[1] + " the rescue lands on a block he raised: " + spot);
            }
        });
        int fire = EnderRealm.BEAM_FIRST + 1; // his AI step on tick T reads T - 1 (pinClock): on tick 41 BEAM_FIRST, and pylon 0 fires
        h.runAfterDelay(fire + EnderRealm.BEAM_WARNING - 2, () -> AscendantKitTests.near(h, 0, onP[0], "nothing during the warning"));
        h.runAfterDelay(fire + EnderRealm.BEAM_WARNING + 3, () -> {
            for (int q = 0; q < FirstAscendant.PYLON_COUNT; q++) {
                CoreTests.eq(h, 0, columnsShown(p, pylonSpot(c, q)), "no column over pylon " + q + " up to its beam: it rose and was armed");
            }
            AscendantKitTests.near(h, AscendantDamage.BEAM, onP[0], "pylon 0's beam on his clock, once");
            h.assertFalse(level.getEntitiesOfClass(WarningZone.class, ZenithArena.box(c)).isEmpty(), "the beam's afterglow lies on its line");
            k.quiet(true);
            Vec3 from = Vec3.atBottomCenterOf(c.offset(EnderRealm.PYLONS[0][0], 0, EnderRealm.PYLONS[0][1]));
            k.beam(from, new Vec3(p.getX() - from.x, 0, p.getZ() - from.z).normalize()); // a fresh warning, its hit still to come
            k.setHealth(k.getMaxHealth() * 0.65f);
        });
        h.runAfterDelay(fire + EnderRealm.BEAM_WARNING + 7, () -> {
            CoreTests.eq(h, 2, k.phase(), "stage 3 began");
            CoreTests.eq(h, -1, k.realmUp(), "torn down at the TRANSITION's start");
            for (int[] s : EnderRealm.PILLARS) {
                for (int[] d : COLUMNS) {
                    for (int y = 0; y < s[2]; y++) h.assertTrue(level.getBlockState(c.offset(s[0] + d[0], y, s[1] + d[1])).isAir(), "pillar gone at " + s[0] + "," + s[1] + " row " + y);
                }
            }
            for (int q = 0; q < FirstAscendant.PYLON_COUNT; q++) {
                BlockPos base = c.offset(EnderRealm.PYLONS[q][0], 0, EnderRealm.PYLONS[q][1]);
                for (int y = 0; y < EnderRealm.PYLON_HEIGHT + 2; y++) h.assertTrue(level.getBlockState(base.above(y)).isAir(), "pylon " + q + " and its rods gone, row " + y);
            }
            CoreTests.eq(h, 0, k.arena().count(), "no edit of his left behind");
            CoreTests.eq(h, List.of(), level.getEntitiesOfClass(WarningZone.class, ZenithArena.box(c)),
                    "no zone of his realm left: the afterglow and the fresh beam's warning went with it");
            h.assertFalse(level.getBlockState(c.offset(ZenithArena.lamp(Realm.ENDER))).getValue(ZenithLampBlock.LIT), "the Ender lamp went dark");
            h.succeed();
        });
    }

    /**
     * A beam: warned 30 ticks, then 20 to a player in the open on its line; one behind a pillar takes nothing. Its
     * afterglow then pulses on the one clock, 20 and 40 ticks after the beam, and no more at tier I: 20 + 2 x 8 = 36, as
     * decision E5's table counts it.
     */
    @GameTest(template = CoreTests.FLOOR, batch = ENDER, timeoutTicks = 200)
    public static void beamHitsInTheOpenAndPillarsBlockIt(GameTestHelper h) {
        FirstAscendant k = AscendantKitTests.knight(h, AscendantKitTests.AT, 1);
        for (int y = 2; y <= 4; y++) h.setBlock(new BlockPos(6, y, 4), Blocks.STONE);
        ServerPlayer open = AscendantKitTests.victim(h, new Vec3(4.5, 2, 4.5));
        ServerPlayer behind = AscendantKitTests.victim(h, new Vec3(10.5, 2, 4.5));
        float[] onOpen = TrialArenaMechanicsTests.tracker(h, k, open);
        float[] onBehind = TrialArenaMechanicsTests.tracker(h, k, behind);
        int gate = AscendantDamage.DOT_GATE;
        h.runAfterDelay(START, () -> k.beam(h.absoluteVec(new Vec3(2.5, 2, 4.5)), new Vec3(1, 0, 0)));
        h.runAfterDelay(START + EnderRealm.BEAM_WARNING - 2, () -> AscendantKitTests.near(h, 0, onOpen[0], "nothing during the warning"));
        h.runAfterDelay(START + EnderRealm.BEAM_WARNING + 3, () -> {
            AscendantKitTests.near(h, AscendantDamage.BEAM, onOpen[0], "the beam in the open");
            AscendantKitTests.near(h, 0, onBehind[0], "the pillar blocks it");
        });
        h.runAfterDelay(START + EnderRealm.BEAM_WARNING + 2 * gate + 3, () -> AscendantKitTests.near(h,
                AscendantDamage.BEAM + 2 * AscendantDamage.AFTERGLOW, onOpen[0], "the beam and the afterglow's two pulses, at 20 and 40"));
        h.runAfterDelay(START + EnderRealm.BEAM_WARNING + 3 * gate + 3, () -> {
            AscendantKitTests.near(h, AscendantDamage.BEAM + 2 * AscendantDamage.AFTERGLOW, onOpen[0], "no third pulse at tier I");
            AscendantKitTests.near(h, 0, onBehind[0], "the pillar keeps the afterglow off too");
            h.succeed();
        });
    }

    /**
     * The beam is a hazard from its pylon, not a blow of his: a player whose raised shield faces him, the pylon behind
     * them, still takes its 20, the boss's hazard damage, and the shield takes nothing. A stone column past the player
     * stops the ray short of the tests beyond.
     */
    @GameTest(template = CoreTests.FLOOR, batch = ENDER, timeoutTicks = 200)
    public static void aShieldTowardHimDoesNotStopTheBeam(GameTestHelper h) {
        FirstAscendant k = AscendantKitTests.knight(h, AscendantKitTests.AT, 1);
        for (int y = 2; y <= 4; y++) h.setBlock(new BlockPos(7, y, 4), Blocks.STONE);
        ServerPlayer s = AscendantKitTests.victim(h, new Vec3(4.5, 2, 4.5));
        float[] onS = TrialArenaMechanicsTests.tracker(h, k, s);
        h.runAfterDelay(START, () -> {
            Bosses2Tests.raiseShield(h, s, k); // toward him, south-east of the player; the pylon is west of them, behind
            k.beam(h.absoluteVec(new Vec3(0.5, 2, 4.5)), new Vec3(1, 0, 0));
        });
        h.runAfterDelay(START + EnderRealm.BEAM_WARNING + 3, () -> {
            h.assertTrue(s.isBlocking(), "the shield is still raised toward him");
            AscendantKitTests.near(h, AscendantDamage.BEAM, onS[0], "the beam from the pylon behind passes the shield");
            DamageSource src = s.getLastDamageSource();
            h.assertTrue(src != null && src.is(BossHazardDamage.TYPE) && src.getEntity() == k, "his hazard, not a blow: " + src);
            CoreTests.eq(h, 0, s.getOffhandItem().getDamageValue(), "the shield took nothing");
            h.succeed();
        });
    }

    /**
     * Blink Chain: he blinks through three marked points; a player at the first point is cut by the two lines meeting
     * there, each once (10 ticks apart: past the player's damage immunity), and he ends at the third point, his body clear.
     * Every cut's warning, drawn as the attack starts, stands, filling, on the tick before its cut: over the middle of
     * each line, where no other cut's line reaches.
     */
    @GameTest(template = CoreTests.FLOOR, batch = ENDER, timeoutTicks = 200)
    public static void blinkChainCutsEachLineOnce(GameTestHelper h) {
        FirstAscendant k = AscendantKitTests.knight(h, AscendantKitTests.AT, 1);
        k.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0); // only his blinks move him
        ServerPlayer p = AscendantKitTests.victim(h, new Vec3(8.5, 2, 8.5));
        AscendantKitTests.target(h, k, p);
        float[] dealt = TrialArenaMechanicsTests.tracker(h, k, p);
        h.runAfterDelay(START, () -> k.forceAttack("blink_chain", p));
        // Forced at START, his attack's tick 0 comes on START + 1: cut n on START + 1 + BLINK_WINDUP + n x BLINK_EVERY.
        Vec3[] points = blinkPoints();
        Vec3[] middles = {new Vec3(8.5, 2, 10.5), points[0].add(points[1]).scale(0.5), points[1].add(points[2]).scale(0.5)}; // from him (12.5) to point 0 first
        for (int n = 0; n < 3; n++) {
            int cut = n;
            h.runAfterDelay(START + EnderRealm.BLINK_WINDUP + n * EnderRealm.BLINK_EVERY,
                    () -> AscendantKitTests.standsOnTheHit(h, h.absoluteVec(middles[cut]), Realm.ENDER.colour(), "cut " + cut + "'s warning"));
        }
        h.runAfterDelay(START + 70, () -> {
            AscendantKitTests.near(h, 2 * AscendantDamage.BLINK, dealt[0], "the line to the first point and the line from it");
            h.assertTrue(k.position().distanceTo(p.position()) > 4, "he blinked on through: " + h.relativeVec(k.position()));
            AscendantKitTests.clearBody(h, k, "at the chain's last point");
            h.succeed();
        });
    }

    /**
     * Imperial Lance: three rings pulse round its spot; a player at the spot, one 4 blocks off and one 7.5 off (in the
     * third ring, 6 to 9) each take one ring (16). Every ring's warning, drawn as the attack starts, stands, filling, on
     * the tick before its pulse.
     */
    @GameTest(template = CoreTests.FLOOR, batch = ENDER, timeoutTicks = 200)
    public static void imperialLancePulsesThreeRings(GameTestHelper h) {
        FirstAscendant k = AscendantKitTests.knight(h, AscendantKitTests.AT, 1);
        ServerPlayer a = AscendantKitTests.victim(h, new Vec3(8.5, 2, 6.5));
        ServerPlayer b = AscendantKitTests.victim(h, new Vec3(8.5, 2, 2.5));
        double off = 7.5 / Math.sqrt(2); // 7.5 from the spot, to the south-west: on the floor
        ServerPlayer c = AscendantKitTests.victim(h, new Vec3(8.5 - off, 2, 6.5 + off));
        AscendantKitTests.target(h, k, a);
        float[] onA = TrialArenaMechanicsTests.tracker(h, k, a);
        float[] onB = TrialArenaMechanicsTests.tracker(h, k, b);
        float[] onC = TrialArenaMechanicsTests.tracker(h, k, c);
        h.runAfterDelay(START, () -> k.forceAttack("imperial_lance", a));
        // Forced at START, his attack's tick 0 comes on START + 1: ring n pulses on START + 1 + LANCE_WINDUP + n x LANCE_EVERY.
        ServerPlayer[] inRing = {a, b, c};
        for (int n = 0; n < 3; n++) {
            int ring = n;
            h.runAfterDelay(START + EnderRealm.LANCE_WINDUP + n * EnderRealm.LANCE_EVERY,
                    () -> AscendantKitTests.standsOnTheHit(h, inRing[ring].position(), Realm.ENDER.colour(), "ring " + ring + "'s warning"));
        }
        h.runAfterDelay(START + 70, () -> {
            AscendantKitTests.near(h, AscendantDamage.LANCE, onA[0], "the first ring at the spot");
            AscendantKitTests.near(h, AscendantDamage.LANCE, onB[0], "the second ring, 4 blocks off");
            AscendantKitTests.near(h, AscendantDamage.LANCE, onC[0], "the third ring, 7.5 blocks off");
            h.succeed();
        });
    }

    /**
     * The realm's moves only in its phase; the pillars inside the platform, the pylons on its rim, none on a gate. What he
     * raises never changes in place (TrialEvents.editGuarded's rule: no tool's change, no wax). From either pylon the
     * beam (BEAM_LENGTH, measured from the pylon) reaches every floor column of the throne to its far corner, the rim and
     * the gates too: silencing one pylon leaves no spot out of the other's reach.
     */
    @GameTest(template = CoreTests.FLOOR, batch = ENDER)
    public static void enderMovesAndPlacesOnlyInTheirRealm(GameTestHelper h) {
        FirstAscendant k = com.celestialascent.ascendant.Ascendant.FIRST_ASCENDANT.get().create(h.getLevel());
        for (String id : EnderRealm.ENDER_MOVES) {
            for (int p = 0; p <= 4; p++) CoreTests.eq(h, p == 1, k.attack(id).allowedIn(p), id + " in phase " + p);
        }
        for (int[] s : EnderRealm.PILLARS) {
            for (int[] d : COLUMNS) {
                int x = s[0] + d[0], z = s[1] + d[1];
                h.assertTrue(x * x + z * z <= 14 * 14, "pillars inside the platform: " + x + "," + z);
                h.assertTrue(ZenithArena.island(x, z) != ZenithArena.OUTSIDE && ZenithArena.island(x, z) != ZenithArena.GATE, "on the floor: " + x + "," + z);
            }
        }
        for (int[] p : EnderRealm.PYLONS) {
            double r = Math.sqrt(p[0] * p[0] + p[1] * p[1]);
            h.assertTrue(r >= 20 && r <= 26, "a pylon on the rim: " + r);
            h.assertTrue(ZenithArena.island(p[0], p[1]) != ZenithArena.OUTSIDE && ZenithArena.island(p[0], p[1]) != ZenithArena.GATE, "on the floor");
            double worst = 0;
            int edge = (int) Math.ceil(ZenithArena.FLOOR_RADIUS);
            for (int x = -edge; x <= edge; x++) {
                for (int z = -edge; z <= edge; z++) {
                    if (ZenithArena.island(x, z) == ZenithArena.OUTSIDE) continue;
                    for (int[] d : COLUMNS) worst = Math.max(worst, Math.hypot(x + d[0] - (p[0] + 0.5), z + d[1] - (p[1] + 0.5)));
                }
            }
            h.assertTrue(worst > 52 && worst <= EnderRealm.BEAM_LENGTH, "the beam from the pylon at " + p[0] + "," + p[1]
                    + " reaches the farthest floor corner, " + worst + " off");
        }
        for (BlockState s : List.of(EnderRealm.PILLAR_STATE, EnderRealm.PYLON_STATE, EnderRealm.ROD_STATE)) {
            ElementsRealmTests.assertNoChangeInPlace(h, s, "the Ender realm's " + s.getBlock());
        }
        k.discard();
        h.succeed();
    }

    /**
     * The amendment (Task 10's moves are collision-safe since its fixes): his movement never ends inside a pillar. On a
     * placed throne, his lunge east from C, its line across the 2 x 2 pillar 11 out, ends short of it and he stops before
     * its face, his body clear, the player behind it unhit. His Verdict on a player right at another pillar's face (where
     * his body would reach into the pillar) lands him beside that player, his body clear of the pillar (the slam lands: no
     * fizzle).
     */
    @GameTest(template = CoreTests.FLOOR, batch = ENDER, timeoutTicks = 200)
    public static void hisMovesNeverEndInsideAPillar(GameTestHelper h) {
        BlockPos c = TrialTestKit.zenithArena(h, TrialTestKit.K_REALM_PILLAR_MOVES);
        ServerPlayer behind = onThrone(h, c, 16.5, 0.5); // east, behind the pillar at x 11 to 12, z 0 to 1
        // A tenth of a block off the north face (z 11) of the pillar at x 0 to 1, z 11 to 12: touching it, the player's box
        // would reach into that column by a rounding error, and the pillar would rise without it (LineWall rises round a creature).
        ServerPlayer beside = onThrone(h, c, 0.5, 10.6);
        FirstAscendant k = AscendantKitTests.knightOnThrone(h, c, 1);
        k.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0); // only his moves move him
        float[] onBehind = TrialArenaMechanicsTests.tracker(h, k, behind);
        float[] onBeside = TrialArenaMechanicsTests.tracker(h, k, beside);
        double half = k.getBbWidth() / 2;
        // From 0.8, not C's block centre: his half-block steps then reach a spot (10.8) with his centre over the floor and
        // his body in the pillar, which only the check of his body refuses (from 0.5 they would stop at its face anyway).
        double startX = 0.8;
        h.runAfterDelay(START, () -> {
            h.assertTrue(h.getLevel().getBlockState(c.offset(11, 0, 0)).is(Blocks.PURPUR_PILLAR)
                    && h.getLevel().getBlockState(c.offset(0, 0, 11)).is(Blocks.PURPUR_PILLAR), "both pillars stand");
            k.moveTo(c.getX() + startX, c.getY(), c.getZ() + 0.5, 0, 0);
            k.forceAttack("ascendant_lunge", behind);
        });
        h.runAfterDelay(START + FirstAscendant.LUNGE_WINDUP + FirstAscendant.LUNGE_ACTIVE + 4, () -> { // his recovery
            double x = k.getX() - c.getX();
            h.assertTrue(k.lungeLength() > 0 && k.lungeLength() <= 11 - half - startX + 1e-6, "his line ends short of the pillar: " + k.lungeLength());
            h.assertTrue(x <= 11 - half + 0.01 && x > 5, "he stopped before the pillar's face (x 11), not in it or past it: x " + x);
            AscendantKitTests.clearBody(h, k, "before the pillar");
            AscendantKitTests.near(h, 0, onBehind[0], "the player behind the pillar takes nothing");
        });
        int verdict = START + 40;
        h.runAfterDelay(verdict, () -> {
            k.moveTo(c.getX() + 0.5, c.getY(), c.getZ() + 5.5, 0, 0); // 5 south of C, the pillar's face 5.5 ahead
            k.forceAttack("verdict", beside);
        });
        h.runAfterDelay(verdict + FirstAscendant.VERDICT_WINDUP + FirstAscendant.VERDICT_ACTIVE + 4, () -> { // his recovery
            AscendantKitTests.clearBody(h, k, "where he landed, beside the pillar");
            double z = k.getZ() - c.getZ();
            h.assertTrue(z <= 11 - half + 0.01, "his body short of the pillar's face (z 11): z " + z);
            h.assertTrue(Math.hypot(k.getX() - beside.getX(), k.getZ() - beside.getZ()) < 1.5, "he landed beside his target: " + k.position().subtract(Vec3.atLowerCornerOf(c)));
            AscendantKitTests.near(h, AscendantDamage.VERDICT_SLAM, onBeside[0], "the slam on the target beside the pillar");
            h.succeed();
        });
    }

    /**
     * Blink Chain's three points for a knight at AscendantKitTests.AT (helper (8.5, 1, 12.5)) on a target at helper
     * (8.5, 2, 8.5), as planBlinks draws them on open floor: the target's spot, then 6 on at 60 degrees to one side, then 6
     * on turned back (his aim is north).
     */
    private static Vec3[] blinkPoints() {
        Vec3 aim = new Vec3(0, 0, -1);
        Vec3 p0 = new Vec3(8.5, 2, 8.5);
        Vec3 p1 = p0.add(aim.yRot((float) Math.toRadians(60)).scale(EnderRealm.BLINK_STEP));
        Vec3 p2 = p1.add(aim.yRot((float) Math.toRadians(-60)).scale(EnderRealm.BLINK_STEP));
        return new Vec3[]{p0, p1, p2};
    }

    /** The warning lines drawn from inside this test's own area (a beam of another test may reach across it). */
    private static int lineWarnings(GameTestHelper h) {
        AABB own = h.getBounds();
        return h.getLevel().getEntitiesOfClass(WarningZone.class, own, z -> z.shape() == Telegraph.Shape.LINE && own.contains(z.position())).size();
    }

    /** The knight's position, relative to the test, is {@code at} (flat, within a fifth of a block). */
    private static void standsAt(GameTestHelper h, FirstAscendant k, Vec3 at, String what) {
        Vec3 rel = h.relativeVec(k.position());
        h.assertTrue(Math.hypot(rel.x - at.x, rel.z - at.z) < 0.2, what + ": he stands at " + rel + ", not " + at);
    }

    /**
     * Blink Chain's points must fit his body when it is planned: with a stone column on point 1, that cut is neither
     * drawn (two warning lines, not three) nor made (a player on its line takes nothing); the chain goes on from point 0
     * to point 2, so the target at point 0 is cut twice (to it and from it), and he ends at point 2, his body clear.
     */
    @GameTest(template = CoreTests.FLOOR, batch = ENDER, timeoutTicks = 200)
    public static void blinkSkipsAPointHisBodyDoesNotFit(GameTestHelper h) {
        Vec3[] points = blinkPoints();
        BlockPos onPoint1 = BlockPos.containing(points[1]);
        AscendantKitTests.build(h, onPoint1, onPoint1.above(2));
        FirstAscendant k = AscendantKitTests.knight(h, AscendantKitTests.AT, 1);
        k.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0); // only his blinks move him
        ServerPlayer a = AscendantKitTests.victim(h, points[0]);
        ServerPlayer b = AscendantKitTests.victim(h, points[0].add(points[1]).scale(0.5)); // on cut 1's line
        AscendantKitTests.target(h, k, a);
        float[] onA = TrialArenaMechanicsTests.tracker(h, k, a);
        float[] onB = TrialArenaMechanicsTests.tracker(h, k, b);
        h.runAfterDelay(START, () -> k.forceAttack("blink_chain", a));
        h.runAfterDelay(START + 3, () -> CoreTests.eq(h, 2, lineWarnings(h), "two cuts warned: the one to point 1, in the column, is not drawn"));
        h.runAfterDelay(START + 70, () -> {
            AscendantKitTests.near(h, 2 * AscendantDamage.BLINK, onA[0], "cut 0 to the target and cut 2 from it to point 2");
            AscendantKitTests.near(h, 0, onB[0], "cut 1 is not made");
            standsAt(h, k, points[2], "the chain ends at point 2");
            AscendantKitTests.clearBody(h, k, "at point 2");
            h.succeed();
        });
    }

    /**
     * Blink Chain's points are checked again as he blinks: a stone column put on point 2 after its warning was drawn ends
     * the chain at point 1, with no cut to point 2 (a player on its line takes nothing); the target at point 0 takes the
     * two cuts that came, and he stays at point 1, his body clear.
     */
    @GameTest(template = CoreTests.FLOOR, batch = ENDER, timeoutTicks = 200)
    public static void blinkStopsAtAPointTakenAfterItsWarning(GameTestHelper h) {
        Vec3[] points = blinkPoints();
        BlockPos onPoint2 = BlockPos.containing(points[2]);
        FirstAscendant k = AscendantKitTests.knight(h, AscendantKitTests.AT, 1);
        k.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0); // only his blinks move him
        ServerPlayer a = AscendantKitTests.victim(h, points[0]);
        ServerPlayer c = AscendantKitTests.victim(h, points[1].add(points[2]).scale(0.5)); // on cut 2's line
        AscendantKitTests.target(h, k, a);
        float[] onA = TrialArenaMechanicsTests.tracker(h, k, a);
        float[] onC = TrialArenaMechanicsTests.tracker(h, k, c);
        h.runAfterDelay(START, () -> k.forceAttack("blink_chain", a));
        h.runAfterDelay(START + 3, () -> {
            CoreTests.eq(h, 3, lineWarnings(h), "all three cuts warned");
            AscendantKitTests.build(h, onPoint2, onPoint2.above(2)); // then point 2 is taken
        });
        h.runAfterDelay(START + 70, () -> {
            AscendantKitTests.near(h, 2 * AscendantDamage.BLINK, onA[0], "cuts 0 and 1 meet at the target");
            AscendantKitTests.near(h, 0, onC[0], "the chain broke off at point 2: no cut to it");
            standsAt(h, k, points[1], "he stays at point 1");
            AscendantKitTests.clearBody(h, k, "at point 1");
            h.succeed();
        });
    }

    /**
     * Blink Chain's first point is pulled back from a column its target hugs, not dropped: with a stone column just north
     * of the target (helper block z 7, its south face at z 8) and the target at z 8.3, his body does not fit on the
     * target's spot, so point 0 is pulled back half a block towards him (to about z 8.8). All three cuts are warned, and
     * the target, half a block from point 0, takes cut 1 from it, once (18). Dropped, point 0 would leave two cuts, both
     * some 2.5 from the target, and it would take nothing. He stands on the floor, 4.2 blocks south of the target, as a
     * knight on his feet does: the points after a dropped one are judged from his own height.
     */
    @GameTest(template = CoreTests.FLOOR, batch = ENDER, timeoutTicks = 200)
    public static void blinkPullsItsFirstPointBackFromAColumn(GameTestHelper h) {
        AscendantKitTests.build(h, new BlockPos(8, 2, 7), new BlockPos(8, 4, 7));
        FirstAscendant k = AscendantKitTests.standing(h, new BlockPos(8, 2, 12), 1);
        k.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0); // only his blinks move him
        ServerPlayer a = AscendantKitTests.victim(h, new Vec3(8.5, 2, 8.3)); // hugging the column from his side
        AscendantKitTests.target(h, k, a);
        float[] onA = TrialArenaMechanicsTests.tracker(h, k, a);
        h.runAfterDelay(START, () -> {
            k.setNoAi(false);
            k.forceAttack("blink_chain", a);
        });
        h.runAfterDelay(START + 3, () -> CoreTests.eq(h, 3, lineWarnings(h), "three cuts warned: point 0 pulled back beside the column, not dropped"));
        h.runAfterDelay(START + 70, () -> {
            AscendantKitTests.near(h, AscendantDamage.BLINK, onA[0], "cut 1, from the pulled-back point 0, cuts the target once");
            AscendantKitTests.clearBody(h, k, "at the chain's last point");
            h.succeed();
        });
    }

    /**
     * A pylon or a pillar column a player stands on at the setup does not rise into them; once they step away, the
     * realm's upkeep raises it row by row, one row each ENDER_UPKEEP_TICKS (its bottom row at the next upkeep, not the
     * whole column at once), the pylon with its rods (armed) once its top row stands, and that pylon fires on its clock.
     * With both its rods broken it is never armed again: its rods never come back.
     */
    @GameTest(template = CoreTests.FLOOR, batch = ENDER, timeoutTicks = 260)
    public static void aBlockedPylonRisesOnceItsSpotIsFree(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos c = TrialTestKit.zenithArena(h, TrialTestKit.K_REALM_BLOCKED);
        int[] pylon = EnderRealm.PYLONS[0], pillar = EnderRealm.PILLARS[0];
        ServerPlayer p = onThrone(h, c, pylon[0] + 0.5, pylon[1] + 0.5); // on pylon 0's spot
        ServerPlayer q = onThrone(h, c, pillar[0] + 0.5, pillar[1] + 0.5); // in the north-west column of pillar 0
        FirstAscendant k = AscendantKitTests.knightOnThrone(h, c, 1);
        k.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0); // he holds C
        AscendantKitTests.target(h, k, p); // the beam aims at his target first: p, not q
        float[] onP = TrialArenaMechanicsTests.tracker(h, k, p);
        BlockPos base = c.offset(pylon[0], 0, pylon[1]), column = c.offset(pillar[0], 0, pillar[1]);
        int risen = 5 + EnderRealm.ENDER_RISE_TICKS; // his first tick sets the realm up; the rods last, with a margin
        h.runAfterDelay(risen, () -> {
            for (int y = 0; y < EnderRealm.PYLON_HEIGHT + 2; y++) h.assertTrue(level.getBlockState(base.above(y)).isAir(), "pylon 0 does not rise into the player, row " + y);
            h.assertFalse(k.armed(0), "pylon 0 is not armed");
            CoreTests.eq(h, 0, k.rods(0).size(), "nor has it rods");
            CoreTests.eq(h, 2, k.rods(1).size(), "pylon 1 rose and carries its rods");
            for (int y = 0; y < pillar[2]; y++) {
                h.assertTrue(level.getBlockState(column.above(y)).isAir(), "the column does not rise into the player, row " + y);
                h.assertTrue(level.getBlockState(column.east().above(y)).is(Blocks.PURPUR_PILLAR), "the pillar's other columns rose, row " + y);
            }
            p.moveTo(c.getX() + 6.5, c.getY(), c.getZ() + 8.5); // both step away, into the open
            q.moveTo(c.getX() - 6.5, c.getY(), c.getZ() - 8.5);
        });
        h.runAfterDelay(risen + EnderRealm.ENDER_UPKEEP_TICKS + 1, () -> { // the next upkeep came, a second may have
            h.assertTrue(level.getBlockState(base).is(Blocks.PURPUR_BLOCK), "pylon 0's bottom row rose at the next upkeep");
            h.assertTrue(level.getBlockState(base.above(EnderRealm.PYLON_HEIGHT - 1)).isAir(), "its top row not yet: it rises row by row");
            h.assertFalse(k.armed(0), "not armed before its top row stands");
            h.assertTrue(level.getBlockState(column).is(Blocks.PURPUR_PILLAR) && level.getBlockState(column.above(pillar[2] - 1)).isAir(),
                    "the column rises row by row too");
        });
        int upkept = risen + Math.max(EnderRealm.PYLON_HEIGHT, pillar[2]) * EnderRealm.ENDER_UPKEEP_TICKS + 1; // a row an upkeep
        h.runAfterDelay(upkept, () -> {
            for (int y = 0; y < EnderRealm.PYLON_HEIGHT; y++) h.assertTrue(level.getBlockState(base.above(y)).is(Blocks.PURPUR_BLOCK), "pylon 0 rose, row " + y);
            CoreTests.eq(h, 2, k.rods(0).size(), "then its two rods");
            h.assertTrue(k.armed(0), "pylon 0 is armed");
            for (int y = 0; y < pillar[2]; y++) h.assertTrue(level.getBlockState(column.above(y)).is(Blocks.PURPUR_PILLAR), "the column rose, row " + y);
            k.realmClock(EnderRealm.BEAM_FIRST - 1); // his next AI step reads BEAM_FIRST: pylon 0 fires
            k.quiet(false);
        });
        h.runAfterDelay(upkept + EnderRealm.BEAM_WARNING - 1, () -> AscendantKitTests.near(h, 0, onP[0], "nothing during the warning"));
        int hit = upkept + 1 + EnderRealm.BEAM_WARNING + 3;
        h.runAfterDelay(hit, () -> {
            AscendantKitTests.near(h, AscendantDamage.BEAM, onP[0], "the risen pylon 0 fires on its clock");
            k.quiet(true);
            for (BlockPos rod : k.rods(0)) h.assertTrue(p.gameMode.destroyBlock(rod), "the survival player breaks pylon 0's rod at " + rod.subtract(c));
            CoreTests.eq(h, 0, k.rods(0).size(), "both rods broken: pylon 0 is silenced");
        });
        h.runAfterDelay(hit + 2 * EnderRealm.ENDER_UPKEEP_TICKS + 2, () -> {
            CoreTests.eq(h, 0, k.rods(0).size(), "two upkeeps later its rods are still broken");
            for (int y = 0; y < 2; y++) h.assertTrue(level.getBlockState(base.above(EnderRealm.PYLON_HEIGHT + y)).isAir(), "no rod came back, row " + y);
            h.assertTrue(k.armed(0), "an armed pylon is never armed again");
            h.succeed();
        });
    }

    /**
     * A pylon kept down for the whole phase still fires: an armor stand parked on pylon 0's spot keeps it from rising (no
     * row, no rods: never armed, and no marked spot, since it may still rise), and pylon 0 fires from its spot as its
     * stand-in, as a marked spot does. Its column of light, the signal of a spot that fires in place of a pylon, shows over
     * the spot only from just before its first beat on, not while the pylons rise: none on his clock's 20, the first on
     * its 30 (MARK_EVERY before BEAM_FIRST); the risen pylon 1 shows none. At BEAM_FIRST its warning line starts at the
     * spot, then its beam hits the player in the open with 20 on his clock; the stand is still parked there and pylon 0
     * has still not risen. His clock runs from just after his setup (PINNED).
     */
    @GameTest(template = CoreTests.FLOOR, batch = ENDER, timeoutTicks = 200)
    public static void aPylonKeptDownFiresFromItsSpot(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos c = TrialTestKit.zenithArena(h, TrialTestKit.K_REALM_KEPT_DOWN);
        BlockPos base = c.offset(EnderRealm.PYLONS[0][0], 0, EnderRealm.PYLONS[0][1]);
        Vec3 spot = Vec3.atBottomCenterOf(base);
        ArmorStand stand = parkStand(h, base);
        ServerPlayer p = onThrone(h, c, 6.5, 8.5); // in the open, a clear line to pylon 0's spot (east), past every pillar
        FirstAscendant k = AscendantKitTests.knightOnThrone(h, c, 1);
        k.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0); // he holds C
        pinClock(h, k); // his realm's clock runs from just after its setup, through the rise
        float[] onP = TrialArenaMechanicsTests.tracker(h, k, p);
        h.runAfterDelay(5 + EnderRealm.ENDER_RISE_TICKS, () -> {
            CoreTests.eq(h, 0, columnsShown(p, spot), "no column over pylon 0's spot while the pylons rise");
            CoreTests.eq(h, 1, k.realmUp(), "the Ender realm stands");
            for (int y = 0; y < EnderRealm.PYLON_HEIGHT + 2; y++) h.assertTrue(level.getBlockState(base.above(y)).isAir(), "pylon 0 does not rise into the stand, row " + y);
            h.assertFalse(k.armed(0) || k.marked(0), "pylon 0 is neither armed nor a marked spot");
            CoreTests.eq(h, 2, k.rods(1).size(), "pylon 1 rose and carries its rods");
        });
        // His AI step on tick T reads T - 1 (pinClock): the column's beats at 20 and 30 come on ticks 21 and 31.
        h.runAfterDelay(26, () -> CoreTests.eq(h, 0, columnsShown(p, spot), "no column over pylon 0's spot on his clock's 20"));
        h.runAfterDelay(36, () -> CoreTests.eq(h, 1, columnsShown(p, spot), "pylon 0's spot shows its first column on his clock's 30"));
        int fire = EnderRealm.BEAM_FIRST + 1; // on tick 41 his AI step reads BEAM_FIRST, and pylon 0 fires
        h.runAfterDelay(fire + 2, () -> {
            h.assertFalse(level.getEntitiesOfClass(WarningZone.class, ZenithArena.box(c),
                    z -> z.shape() == Telegraph.Shape.LINE && z.telegraph().origin().distanceTo(spot) < 1e-3).isEmpty(),
                    "pylon 0 warns its beam with a line from its spot");
            h.assertTrue(columnsShown(p, spot) > 0, "pylon 0's spot shows its column of light by its first beat");
            CoreTests.eq(h, 0, columnsShown(p, pylonSpot(c, 1)), "the risen and armed pylon 1 shows none");
        });
        h.runAfterDelay(fire + EnderRealm.BEAM_WARNING - 2, () -> AscendantKitTests.near(h, 0, onP[0], "nothing during the warning"));
        h.runAfterDelay(fire + EnderRealm.BEAM_WARNING + 3, () -> {
            AscendantKitTests.near(h, AscendantDamage.BEAM, onP[0], "pylon 0's beam from its spot, on his clock");
            k.quiet(true);
            h.assertTrue(stand.isAlive() && stand.blockPosition().equals(base), "the stand is still parked on the spot");
            for (int y = 0; y < EnderRealm.PYLON_HEIGHT + 2; y++) h.assertTrue(level.getBlockState(base.above(y)).isAir(), "pylon 0 has still not risen, row " + y);
            h.assertFalse(k.armed(0), "nor been armed");
            h.succeed();
        });
    }

    /**
     * Pylon 1 kept down for the whole phase (an armor stand parked on its spot) shows its column of light from its own
     * clock: MARK_EVERY before its own first beat (at BEAM_FIRST + 80, so from 110 on), not from pylon 0's (30). None over
     * its spot by his clock's 100, the first on its 110. His clock runs from just after his setup (PINNED).
     */
    @GameTest(template = CoreTests.FLOOR, batch = ENDER, timeoutTicks = 200)
    public static void aPylonKeptDownShowsItsColumnOnItsOwnClock(GameTestHelper h) {
        BlockPos c = TrialTestKit.zenithArena(h, TrialTestKit.K_REALM_KEPT_DOWN_1);
        parkStand(h, c.offset(EnderRealm.PYLONS[1][0], 0, EnderRealm.PYLONS[1][1]));
        Vec3 spot1 = pylonSpot(c, 1);
        ServerPlayer p = onThrone(h, c, 6.5, 8.5); // on the throne, within sight of both pylons' spots
        FirstAscendant k = AscendantKitTests.knightOnThrone(h, c, 1);
        k.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0); // he holds C
        pinClock(h, k); // his realm's clock runs from just after its setup
        h.runAfterDelay(5 + EnderRealm.ENDER_RISE_TICKS, () -> {
            h.assertFalse(k.armed(1) || k.marked(1), "pylon 1 is neither armed nor a marked spot: kept down");
            CoreTests.eq(h, 2, k.rods(0).size(), "pylon 0 rose and carries its rods");
        });
        // His AI step on tick T reads T - 1 (pinClock): the column's beats at 100 and 110 come on ticks 101 and 111.
        h.runAfterDelay(106, () -> CoreTests.eq(h, 0, columnsShown(p, spot1), "no column over pylon 1's spot by his clock's 100: not from pylon 0's 30"));
        h.runAfterDelay(116, () -> {
            CoreTests.eq(h, 1, columnsShown(p, spot1), "pylon 1's spot shows its first column on his clock's 110");
            CoreTests.eq(h, 0, columnsShown(p, pylonSpot(c, 0)), "the risen and armed pylon 0 shows none");
            h.succeed();
        });
    }

    /**
     * The tick his held realm (AscendantKitTests.knightOnThrone) is let go on, right after his setup (his first AI tick,
     * tick 1), its clock set to {@code PINNED - 1}: from then on his AI step on tick T reads T - 1, wherever in his first
     * ticks the setup came, as if the clock had run from a setup on tick 1. So a test lets the clock run through the
     * pylons' rise, knows each beat's tick, and never forces the clock a second time (a setup a tick earlier would then
     * fire a beat twice). Held through the setup, the realm brings no echoes (EchoTests has them): no echo's hit on the
     * test's player comes between it and a beam.
     */
    private static final int PINNED = 3;

    /** His realm let go on tick PINNED with its clock set, after asserting that the realm stands by then. */
    private static void pinClock(GameTestHelper h, FirstAscendant k) {
        h.runAfterDelay(PINNED, () -> {
            CoreTests.eq(h, 1, k.realmUp(), "the Ender realm stands by tick " + PINNED);
            k.realmClock(PINNED - 1);
            k.quiet(false);
        });
    }

    /** An armor stand parked on {@code at} (absolute: a pylon's spot), discarded when the test ends, however it ends. */
    private static ArmorStand parkStand(GameTestHelper h, BlockPos at) {
        ArmorStand stand = EntityType.ARMOR_STAND.create(h.getLevel());
        Vec3 foot = Vec3.atBottomCenterOf(at);
        stand.moveTo(foot.x, foot.y, foot.z, 0, 0);
        h.getLevel().addFreshEntity(stand);
        TrialTestKit.afterTest(h, stand::discard);
        return stand;
    }

    /** The blocks of a throne's disc, from its floor's top to its gates' lintels (the lamps), by position. */
    private static Map<BlockPos, BlockState> throneBlocks(ServerLevel level, BlockPos c) {
        Map<BlockPos, BlockState> out = new HashMap<>();
        for (BlockPos p : BlockPos.betweenClosed(c.offset(-ZenithArena.HALF, -1, -ZenithArena.HALF), c.offset(ZenithArena.HALF, ZenithArena.GATE_PILLAR_HEIGHT + 1, ZenithArena.HALF))) {
            out.put(p.immutable(), level.getBlockState(p));
        }
        return out;
    }

    /**
     * Where the arena refuses his changes (fights.arenaChanges off), the pylons become marked spots: no block changes but
     * the Ender gate's lamp (no pillar, no pylon, no rod: his edits are refused; the lamp, the throne's own signal of his
     * realm, is lit all the same, his one edit recorded), the realm sets up two marked spots and
     * sends their own hint, not the pylons'; let go at BEAM_FIRST, marked spot 0 warns its beam on the pylons' clock and
     * then hits the player in the open with 20. The refusal is decided at once, not row by row: an armor stand parked on
     * pylon 1's spot, where no row could be tried, does not keep pylon 1 from being a marked spot. In a batch of its own,
     * since the config is the server's; restored after the batch, however it ends.
     */
    @GameTest(template = CoreTests.FLOOR, batch = ENDER_REFUSED, timeoutTicks = 200)
    public static void refusedPylonsBecomeMarkedSpots(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos c = TrialTestKit.zenithArena(h, TrialTestKit.K_REALM_MARKED);
        TrialTestKit.refuseArenaChanges();
        Map<BlockPos, BlockState> throne = throneBlocks(level, c);
        parkStand(h, c.offset(EnderRealm.PYLONS[1][0], 0, EnderRealm.PYLONS[1][1]));
        ServerPlayer p = onThrone(h, c, 6.5, 8.5); // in the open, a clear line to marked spot 0 (east)
        FirstAscendant k = AscendantKitTests.knightOnThrone(h, c, 1);
        k.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0); // he holds C
        float[] onP = TrialArenaMechanicsTests.tracker(h, k, p);
        h.runAfterDelay(5 + EnderRealm.ENDER_RISE_TICKS, () -> {
            CoreTests.eq(h, 1, k.realmUp(), "the Ender realm stands");
            for (int q = 0; q < FirstAscendant.PYLON_COUNT; q++) {
                h.assertTrue(k.marked(q), "pylon " + q + " is a marked spot");
                CoreTests.eq(h, 0, k.rods(q).size(), "marked spot " + q + " has no rods");
            }
            h.assertTrue(ZenithTestKit.receivedOnActionBar(p, "message.celestialascent.hint.ender_marked"), "the marked spots' hint reached the player");
            h.assertFalse(ZenithTestKit.receivedOnActionBar(p, "message.celestialascent.hint.ender_pylons"), "not the pylons' hint");
        });
        int fire = 41; // the clock at BEAM_FIRST - 1 on tick 40: his AI step on tick 41 reads BEAM_FIRST
        h.runAfterDelay(fire - 1, () -> {
            k.realmClock(EnderRealm.BEAM_FIRST - 1);
            k.quiet(false);
        });
        h.runAfterDelay(fire + 2, () -> h.assertFalse(level.getEntitiesOfClass(WarningZone.class, ZenithArena.box(c),
                z -> z.shape() == Telegraph.Shape.LINE).isEmpty(), "marked spot 0 warns its beam with a line"));
        h.runAfterDelay(fire + EnderRealm.BEAM_WARNING - 2, () -> AscendantKitTests.near(h, 0, onP[0], "nothing during the warning"));
        h.runAfterDelay(fire + EnderRealm.BEAM_WARNING + 3, () -> {
            AscendantKitTests.near(h, AscendantDamage.BEAM, onP[0], "marked spot 0's beam hits the player in the open");
            k.quiet(true);
            List<BlockPos> changed = new ArrayList<>();
            for (Map.Entry<BlockPos, BlockState> e : throne.entrySet()) {
                if (level.getBlockState(e.getKey()) != e.getValue()) changed.add(e.getKey().subtract(c));
            }
            CoreTests.eq(h, List.of(ZenithArena.lamp(Realm.ENDER)), changed, "blocks of the throne that changed with arena changes refused: the lamp alone");
            h.assertTrue(level.getBlockState(c.offset(ZenithArena.lamp(Realm.ENDER))).getValue(ZenithLampBlock.LIT), "the Ender lamp lit");
            CoreTests.eq(h, 1, k.arena().count(), "one edit of his recorded: the lamp");
            h.succeed();
        });
    }

    /**
     * The Ender realm's saved state ({@code Realm.Ender}) with pylon 1 silenced (both its rods broken: armed, none
     * standing) and pylon 0 armed with both its rods: Rods holds pylon 0's two rods (bits 0 and 1) and none of pylon 1's,
     * no marked spot. A real save holds exactly this (aReloadKeepsTheRealm checks it).
     */
    private static CompoundTag pylon1Silenced() {
        CompoundTag ender = new CompoundTag();
        ender.putByte("Rods", (byte) 0b0011);
        ender.putByte("Marked", (byte) 0);
        return ender;
    }

    /**
     * After the refused batch, however its tests ended (a timeout too): arena changes are back as they were. Its tests turn
     * them off through TrialTestKit.refuseArenaChanges, which takes their value once for the batch: they run side by side,
     * so a later one would see them off already, and a restore of its own could switch them back while a sibling still
     * runs, or leave them off for good.
     */
    @AfterBatch(batch = ENDER_REFUSED)
    public static void restoreArenaChanges(ServerLevel level) {
        TrialTestKit.restoreBatchConfig();
    }

    /**
     * A silenced pylon stays silent through a reload where the arena refuses: a knight loaded on a throne from a save of
     * the Ender realm with pylon 1 silenced (pylon1Silenced) and the clock at 100, arena changes off. His setup raises
     * nothing: pylon 0, its rods still to place, becomes a marked spot, and pylon 1, armed with nothing of it left to
     * place, does not. Let go, pylon 1's next beat (at 120) passes with no warning line from its spot and no beam on the
     * player in the open, while marked spot 0 shows its column of light on that beat too (his realm ran through it). The
     * clock is let go only on tick 40, so a beam at that beat would land some 90 ticks in, past the player's first 60
     * ticks, when nothing can hurt him: the damage check has teeth. In the refused batch, since the config is the
     * server's (its tests run side by side); restored after the batch.
     */
    @GameTest(template = CoreTests.FLOOR, batch = ENDER_REFUSED, timeoutTicks = 200)
    public static void aSilencedPylonStaysSilentThroughARefusedReload(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos c = TrialTestKit.zenithArena(h, TrialTestKit.K_REALM_MARKED_RELOAD);
        TrialTestKit.refuseArenaChanges();
        ServerPlayer p = onThrone(h, c, 6.5, 8.5); // in the open, a clear line to both pylons
        long saved = 100; // pylon 1's next beat at 120, pylon 0's at 200
        CompoundTag realm = new CompoundTag(); // his save's Realm compound, waiting for his setup
        realm.putInt("Phase", 1);
        realm.putLong("Ticks", saved);
        realm.put("Ender", pylon1Silenced());
        FirstAscendant k = AscendantKitTests.knightOnThrone(h, c, 1, realm); // held from the start: the clock his setup takes back stands still
        k.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0); // he holds C
        float[] dealt = TrialArenaMechanicsTests.tracker(h, k, p);
        Vec3 spot0 = pylonSpot(c, 0), spot1 = pylonSpot(c, 1);
        BlockPos silenced = c.offset(EnderRealm.PYLONS[1][0], 0, EnderRealm.PYLONS[1][1]);
        h.runAfterDelay(5, () -> { // his first tick set the realm up from the save
            CoreTests.eq(h, 1, k.realmUp(), "the Ender realm stands again");
            CoreTests.eq(h, saved, k.realmTicks(), "its clock goes on from where it stood");
            h.assertTrue(k.marked(0), "pylon 0, its rods still to place, is a marked spot where the arena refuses");
            h.assertFalse(k.marked(1), "the silenced pylon 1 is no marked spot");
            h.assertTrue(k.armed(1), "pylon 1 is armed: nothing of it is left to place");
            CoreTests.eq(h, 0, k.rods(1).size(), "no rod on pylon 1");
            for (int y = 0; y < EnderRealm.PYLON_HEIGHT + 2; y++) h.assertTrue(level.getBlockState(silenced.above(y)).isAir(), "nothing of pylon 1 rose, row " + y);
        });
        int again = 40; // the clock let go: a beam at pylon 1's beat would land past the player's first 60 ticks
        h.runAfterDelay(again, () -> {
            CoreTests.eq(h, saved, k.realmTicks(), "held at 100 until let go");
            k.quiet(false); // the clock runs on from 100: pylon 1's beat at 120
        });
        int beat = again + 20; // his AI step reads 120 about then
        h.runAfterDelay(beat + EnderRealm.BEAM_WARNING - 2, () -> h.assertTrue(p.tickCount > 60,
                "a beam at pylon 1's beat would land past the player's first 60 ticks: " + p.tickCount));
        h.runAfterDelay(beat + 5, () -> {
            h.assertTrue(level.getEntitiesOfClass(WarningZone.class, ZenithArena.box(c),
                    z -> z.shape() == Telegraph.Shape.LINE && z.telegraph().origin().distanceTo(spot1) < 1e-3).isEmpty(),
                    "no warning line from pylon 1's spot at its beat");
            h.assertTrue(columnsShown(p, spot0) >= 2, "marked spot 0 showed its column at 110 and on the beat at 120: his realm ran through it");
            CoreTests.eq(h, 0, columnsShown(p, spot1), "no column over the silenced pylon 1's spot");
        });
        h.runAfterDelay(beat + EnderRealm.BEAM_WARNING + 5, () -> {
            AscendantKitTests.near(h, 0, dealt[0], "no beam from the silenced pylon 1 at its beat");
            h.succeed();
        });
    }

    /**
     * The realm survives a reload (the knight saved and loaded again, as a chunk unload and load do: the same UUID, his
     * edits kept): saved mid-realm with pylon 1 silenced (both rods broken) and the clock at 500, he sets the realm up
     * again with the clock at 500 (held by quiet for the check), pylon 0 with its two rods, pylon 1's body without any
     * (armed, silent). Let go, the clock runs on from 500: pylon 0 fires at 520, 20 ticks later (its beam and the
     * afterglow's two pulses reach the player), and the silenced pylon 1 stays silent at 600.
     */
    @GameTest(template = CoreTests.FLOOR, batch = ENDER, timeoutTicks = 240)
    public static void aReloadKeepsTheRealm(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos c = TrialTestKit.zenithArena(h, TrialTestKit.K_REALM_RELOAD);
        ServerPlayer p = onThrone(h, c, 6.5, 8.5); // in the open, a clear line to both pylons
        FirstAscendant k = AscendantKitTests.knightOnThrone(h, c, 1);
        k.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0); // he holds C
        FirstAscendant[] now = {k};
        float[] dealt = {0};
        h.onEachTick(() -> { // TrialArenaMechanicsTests.tracker, for the knight before the reload and after it
            float lost = p.getMaxHealth() - p.getHealth();
            DamageSource src = p.getLastDamageSource();
            if (lost > 0 && src != null && src.getEntity() instanceof FirstAscendant) dealt[0] += lost;
            p.setHealth(p.getMaxHealth());
        });
        long saved = 500;
        BlockPos silenced = c.offset(EnderRealm.PYLONS[1][0], 0, EnderRealm.PYLONS[1][1]);
        int risen = 5 + EnderRealm.ENDER_RISE_TICKS; // his first tick sets the realm up; the rods last, with a margin
        h.runAfterDelay(risen, () -> {
            h.assertTrue(k.armed(0) && k.armed(1), "both pylons armed");
            for (BlockPos rod : k.rods(1)) h.assertTrue(p.gameMode.destroyBlock(rod), "the survival player breaks pylon 1's rod at " + rod.subtract(c));
            CoreTests.eq(h, 0, k.rods(1).size(), "pylon 1 is silenced");
            k.realmClock(saved);
            CompoundTag tag = k.saveWithoutId(new CompoundTag());
            CoreTests.eq(h, pylon1Silenced(), tag.getCompound("Realm").getCompound("Ender"), "the save: pylon 0's two rods, none of the silenced pylon 1's, no marked spot");
            k.setRemoved(Entity.RemovalReason.UNLOADED_TO_CHUNK); // as a chunk unload does: remove() is not called, his edits stay
            FirstAscendant back = Ascendant.FIRST_ASCENDANT.get().create(level);
            back.load(tag);
            back.retune(BossTuning.legacy().withPerPlayer(0));
            back.quiet(true); // held from the start: the clock his setup takes back stands still for the check
            h.assertTrue(level.addFreshEntity(back), "the knight is loaded again");
            AiRuleTests.idle(back);
            back.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0);
            TrialTestKit.afterTest(h, back::discard);
            now[0] = back;
        });
        int again = risen + 3 + EnderRealm.ENDER_RISE_TICKS; // his first tick sets the realm up again; the rods last
        h.runAfterDelay(again, () -> {
            FirstAscendant back = now[0];
            CoreTests.eq(h, k.getUUID(), back.getUUID(), "the same knight");
            CoreTests.eq(h, 1, back.realmUp(), "the Ender realm stands again");
            CoreTests.eq(h, saved, back.realmTicks(), "its clock goes on from where it stood");
            CoreTests.eq(h, 2, back.rods(0).size(), "pylon 0 carries its two rods again");
            for (int y = 0; y < EnderRealm.PYLON_HEIGHT; y++) h.assertTrue(level.getBlockState(silenced.above(y)).is(Blocks.PURPUR_BLOCK), "pylon 1's body stands again, row " + y);
            CoreTests.eq(h, 0, back.rods(1).size(), "pylon 1's broken rods stay broken");
            for (int y = 0; y < 2; y++) h.assertTrue(level.getBlockState(silenced.above(EnderRealm.PYLON_HEIGHT + y)).isAir(), "no rod on pylon 1, row " + y);
            h.assertTrue(back.armed(1) && !back.marked(1), "pylon 1 is armed, silent, no marked spot");
            back.quiet(false); // the clock runs on from 500: pylon 0 fires at 520, pylon 1 would at 600
        });
        int beam0 = again + 20 + EnderRealm.BEAM_WARNING; // pylon 0's hit
        h.runAfterDelay(beam0 - 2, () -> AscendantKitTests.near(h, 0, dealt[0], "nothing before pylon 0's beam"));
        h.runAfterDelay(beam0 + 3, () -> AscendantKitTests.near(h, AscendantDamage.BEAM, dealt[0], "pylon 0 fires at 520 on the kept clock"));
        h.runAfterDelay(again + 100 + EnderRealm.BEAM_WARNING + 5, () -> {
            AscendantKitTests.near(h, AscendantDamage.BEAM + 2 * AscendantDamage.AFTERGLOW, dealt[0],
                    "pylon 0's beam and its afterglow's two pulses, and nothing from the silenced pylon 1 at 600");
            h.succeed();
        });
    }
}

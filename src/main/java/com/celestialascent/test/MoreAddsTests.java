package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.abyss.Abyss;
import com.celestialascent.abyss.VoidSovereign;
import com.celestialascent.abyss.VoidWraith;
import com.celestialascent.boss.BossMinion;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.boss.difficulty.BossReference;
import com.celestialascent.empire.Empire;
import com.celestialascent.empire.EnderColossus;
import com.celestialascent.empire.SentinelConstruct;
import com.celestialascent.stars.Stars;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Tier IV's more adds (B2a spec §1): every add cap x1.5, rounded down, the strict-cap logic on the larger number. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class MoreAddsTests {
    private MoreAddsTests() {}

    static final String ADDS = "b2a_adds";
    /** The Colossus's real stage change at tier IV (its AI runs): a batch of its own, as B1's crowd tests. */
    static final String ADDS_DISMISS = "b2a_adds_dismiss";

    /** A boss loaded in a stage (no stage change), without AI, at {@code at} (helper y 2 stands on the floor, y 1 sinks in it). */
    static <T extends CelestialBoss> T inStage(GameTestHelper h, EntityType<T> type, int stage, BlockPos at) {
        T b = type.create(h.getLevel());
        CompoundTag tag = new CompoundTag();
        tag.putInt("Phase", stage);
        tag.putBoolean("IntroDone", true);
        b.load(tag);
        Vec3 pos = h.absoluteVec(Vec3.atBottomCenterOf(at));
        b.moveTo(pos.x, pos.y, pos.z, 180, 0);
        b.setNoAi(true);
        h.getLevel().addFreshEntity(b);
        return b;
    }

    /** Every boss with minions: four at tier III, six at tier IV (the Colossus too: no guards hold a slot). */
    @GameTest(template = CoreTests.FLOOR, batch = ADDS, timeoutTicks = 100)
    public static void everyBossMinionCapAtItsTier(GameTestHelper h) {
        for (String boss : BossReference.BOSSES) {
            EntityType<?> type = EarlierMovesTests.type(boss);
            @SuppressWarnings("unchecked")
            CelestialBoss b = inStage(h, (EntityType<CelestialBoss>) type, 0, new BlockPos(8, 2, 8));
            try {
                if (b instanceof com.celestialascent.ascendant.FirstAscendant k) {
                    CoreTests.eq(h, null, b.ownMinionType(), "the First Ascendant calls no boss minions: his echoes");
                    b.setAscensionTier(AscensionTier.III);
                    CoreTests.eq(h, 3, k.echoCap(), "his echo cap at III (decision E10)");
                    b.setAscensionTier(AscensionTier.IV);
                    CoreTests.eq(h, 4, k.echoCap(), "his echo cap at IV: x1.5, rounded down");
                    continue;
                }
                if (b.ownMinionType() == null) {
                    CoreTests.eq(h, "void_sovereign", boss, "only the Void Sovereign has no minions");
                    continue;
                }
                b.setAscensionTier(AscensionTier.III);
                CoreTests.eq(h, 4, b.maxMinions(), boss + " cap at III");
                CoreTests.eq(h, 4, b.summonMinions(10), boss + ": minions at III");
                for (BossMinion m : b.minions()) m.discard();
                b.setAscensionTier(AscensionTier.IV);
                CoreTests.eq(h, 6, b.maxMinions(), boss + " cap at IV");
                CoreTests.eq(h, 6, b.summonMinions(10), boss + ": minions at IV");
                CoreTests.eq(h, 0, b.summonMinions(2), boss + ": none past the cap");
            } finally {
                for (BossMinion m : b.minions()) m.discard();
                b.discard();
            }
        }
        h.succeed();
    }

    /** The summon attacks' gates follow the cap: with four minions alive they may still call at tier IV, not at tier I. */
    @GameTest(template = CoreTests.FLOOR, batch = ADDS, timeoutTicks = 100)
    public static void summonGatesFollowTheCap(GameTestHelper h) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 2.5));
        try {
            Object[][] cases = {{Stars.SERAPH.get(), "crystal_wardens"}, {Stars.LEVIATHAN.get(), "starspawn"}, {Empire.SENTINEL.get(), "shield_drones"}};
            for (Object[] c : cases) {
                @SuppressWarnings("unchecked")
                CelestialBoss b = inStage(h, (EntityType<CelestialBoss>) c[0], 1, new BlockPos(8, 2, 8));
                try {
                    String id = (String) c[1];
                    b.setAscensionTier(AscensionTier.IV);
                    CoreTests.eq(h, 4, b.summonMinions(4), id + ": four minions");
                    h.assertTrue(b.canStart(b.attack(id), p), id + ": may call with four alive at tier IV");
                    b.setAscensionTier(AscensionTier.I);
                    h.assertFalse(b.canStart(b.attack(id), p), id + ": not with four alive at tier I");
                } finally {
                    for (BossMinion m : b.minions()) m.discard();
                    b.discard();
                }
            }
        } finally {
            CoreTests.removePlayers(h, p);
        }
        h.succeed();
    }

    /**
     * The Colossus at tier IV: four guards leave five of its nine add slots, so it calls four Riftlings (two at tier I),
     * then one more, and none past nine.
     */
    @GameTest(template = CoreTests.FLOOR, batch = ADDS, timeoutTicks = 100)
    public static void colossusCrowdAtTierFour(GameTestHelper h) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        EnderColossus c = h.spawn(Empire.COLOSSUS.get(), new BlockPos(8, 1, 8)); // the middle: room round it for five Riftlings
        List<SentinelConstruct> guards = new ArrayList<>();
        try {
            c.setNoAi(true);
            c.skipIntro();
            c.setAscensionTier(AscensionTier.IV);
            CoreTests.eq(h, 9, c.addCap(), "ADD_CAP at IV");
            for (int k = 0; k < 4; k++) {
                SentinelConstruct g = h.spawn(Empire.SENTINEL.get(), new BlockPos(2 + 4 * k, 2, 2));
                g.setNoAi(true);
                g.setMinorBoss(true);
                g.setGuardOf(c);
                guards.add(g);
            }
            CoreTests.eq(h, 4, c.summonMinions(4), "four Riftlings beside four guards at IV (two at tier I)");
            h.assertTrue(c.minionCount() + guards.size() <= c.addCap(), "adds alive within the cap: " + (c.minionCount() + guards.size()));
            CoreTests.eq(h, 1, c.summonMinions(4), "then one more: nine adds");
            CoreTests.eq(h, 0, c.summonMinions(4), "none past nine");
            CoreTests.eq(h, 9, c.minionCount() + guards.size(), "adds alive: the cap at IV");
        } finally {
            for (var m : c.minions()) m.discard();
            for (SentinelConstruct g : guards) g.discard();
            c.discard();
        }
        h.succeed();
    }

    /** The Sovereign at tier IV calls while it has five wraiths, not with six; at tier I not with four. */
    @GameTest(template = CoreTests.FLOOR, batch = ADDS, timeoutTicks = 100)
    public static void sovereignWraithCapAtTierFour(GameTestHelper h) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 6.5)); // wraiths need a player of the test nearby
        VoidSovereign boss = inStage(h, Abyss.VOID_SOVEREIGN.get(), 1, new BlockPos(8, 1, 11));
        List<VoidWraith> wraiths = new ArrayList<>();
        try {
            boss.setAscensionTier(AscensionTier.IV);
            CoreTests.eq(h, 6, boss.wraithCap(), "WRAITH_CAP at IV");
            for (int k = 0; k < 6; k++) {
                if (k == 4) {
                    boss.setAscensionTier(AscensionTier.I);
                    h.assertFalse(boss.canStart(boss.attack("wraith_call"), p), "four wraiths fill tier I's cap");
                    boss.setAscensionTier(AscensionTier.IV);
                }
                if (k == 5) h.assertTrue(boss.canStart(boss.attack("wraith_call"), p), "five of six at tier IV: it may call");
                VoidWraith w = Abyss.VOID_WRAITH.get().create(h.getLevel());
                w.moveTo(h.absoluteVec(new Vec3(2.5 + 2 * k, 4, 3.5)));
                w.setNoAi(true);
                h.getLevel().addFreshEntity(w);
                w.setSovereign(boss);
                wraiths.add(w);
            }
            CoreTests.eq(h, 6, boss.wraithCount(), "six wraiths counted");
            h.assertFalse(boss.canStart(boss.attack("wraith_call"), p), "six fill tier IV's cap");
        } finally {
            for (VoidWraith w : wraiths) w.discard();
            CoreTests.cleanUp(h, boss, p);
        }
        h.succeed();
    }

    /**
     * Wraiths the Sovereign forgot (a long unload), back at tier IV while it has five of its six: the first to check is
     * taken back (at tier I it would leave), the other leaves at its check. B1's rule ({@code reportWraith}) on the larger
     * number: never one over the cap. They are loaded from saved data, as after an unload (they know their Sovereign,
     * which does not track them). The checks wait until every wraith has made its check, on its own ticks (entities can
     * start ticking late).
     */
    @GameTest(template = CoreTests.FLOOR, batch = ADDS, timeoutTicks = 160)
    public static void sovereignTakesBackOneReturningWraithAtTierFour(GameTestHelper h) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 6.5)); // wraiths need a player of the test nearby
        VoidSovereign boss = h.spawn(Abyss.VOID_SOVEREIGN.get(), DifficultyWiringTests.AT);
        boss.setNoAi(true);
        boss.skipIntro();
        boss.setAscensionTier(AscensionTier.IV);
        List<VoidWraith> tracked = new ArrayList<>(), back = new ArrayList<>();
        for (int k = 0; k < 7; k++) {
            VoidWraith w = Abyss.VOID_WRAITH.get().create(h.getLevel());
            if (k >= 5) {
                CompoundTag tag = new CompoundTag();
                tag.putUUID("Sovereign", boss.getUUID());
                w.readAdditionalSaveData(tag);
            }
            w.moveTo(h.absoluteVec(new Vec3(2.5 + 2 * k, 4, 3.5)));
            w.setNoAi(true);
            h.getLevel().addFreshEntity(w);
            if (k < 5) {
                w.setSovereign(boss);
                tracked.add(w);
            } else {
                back.add(w);
            }
        }
        h.runAfterDelay(2, () -> {
            CoreTests.eq(h, 5, boss.wraithCount(), "five tracked");
            for (VoidWraith w : back) h.assertFalse(w.isRemoved(), "a returning wraith has not checked yet");
        });
        h.succeedWhen(() -> {
            for (VoidWraith w : tracked) h.assertTrue(w.isRemoved() || w.tickCount > VoidWraith.CHECK_TICKS, "a tracked wraith has checked");
            for (VoidWraith w : back) h.assertTrue(w.isRemoved() || w.tickCount > VoidWraith.CHECK_TICKS, "a returning wraith has checked");
            CoreTests.eq(h, 1, (int) back.stream().filter(w -> !w.isRemoved()).count(), "one returning wraith taken back, one sent away");
            CoreTests.eq(h, 6, boss.wraithCount(), "six: the cap at IV");
            for (VoidWraith w : tracked) h.assertFalse(w.isRemoved(), "a tracked wraith stays");
            for (VoidWraith w : tracked) w.discard();
            for (VoidWraith w : back) if (!w.isRemoved()) w.discard();
            CoreTests.cleanUp(h, boss, p);
        });
    }

    /**
     * The Colossus at tier IV, stage 2's leftovers: four guards and five Riftlings (nine, its cap at IV) when stage 3 brings
     * three more guards and no Riftling (the pending guards hold their slots). Each guard over nine sends the youngest
     * Riftling back into its rift: never more than nine adds, all seven guards arrive, the two older Riftlings stay (at
     * tier I none would). B1's rule ({@code dismissSurplusRiftlings}) on the larger number. Timed by the Colossus's clock:
     * its stage change and its guards' arrival run on its own ticks.
     */
    @GameTest(template = CoreTests.FLOOR, batch = ADDS_DISMISS, timeoutTicks = 220)
    public static void colossusDismissesTheYoungestRiftlingsOverItsCapAtTierFour(GameTestHelper h) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        EnderColossus c = h.spawn(Empire.COLOSSUS.get(), DifficultyWiringTests.AT);
        BossClock clock = BossClock.of(h, c);
        c.skipIntro();
        c.setAscensionTier(AscensionTier.IV);
        for (int k = 0; k < 4; k++) {
            SentinelConstruct g = h.spawn(Empire.SENTINEL.get(), new BlockPos(2 + 4 * k, 2, 2));
            g.setNoAi(true);
            g.setMinorBoss(true);
            g.setGuardOf(c);
        }
        Set<UUID> older = new HashSet<>();
        clock.at(2, () -> {
            CoreTests.eq(h, 2, c.summonMinions(2), "the two older Riftlings");
            for (var m : c.minions()) older.add(m.getUUID());
        });
        clock.at(12, () -> {
            CoreTests.eq(h, 3, c.summonMinions(3), "three younger Riftlings: nine adds");
            c.setHealth(c.getMaxHealth() * 0.1f); // stage 3: three more guards, no new Riftling
        });
        for (int t = 14; t <= 110; t += 2) {
            clock.at(t, () -> h.assertTrue(guardsOf(h, c) + c.minionCount() <= c.addCap(),
                    "adds alive: " + guardsOf(h, c) + " guards + " + c.minionCount() + " Riftlings"));
        }
        clock.at(120, () -> {
            var left = c.minions();
            CoreTests.eq(h, 7, guardsOf(h, c), "all seven guards arrived");
            CoreTests.eq(h, 2, left.size(), "two Riftlings stay");
            for (var m : left) h.assertTrue(older.contains(m.getUUID()), "the older Riftlings stay, the younger went");
            for (var m : left) m.discard();
            for (SentinelConstruct g : h.getLevel().getEntitiesOfClass(SentinelConstruct.class, c.getBoundingBox().inflate(64))) g.discard();
            c.discard();
            h.succeed();
        });
    }

    /** The Colossus's guards alive within 64 blocks (its guard reach), as its cap counts them. */
    private static int guardsOf(GameTestHelper h, EnderColossus c) {
        return h.getLevel().getEntitiesOfClass(SentinelConstruct.class, c.getBoundingBox().inflate(EnderColossus.GUARD_REACH),
                g -> g.isAlive() && c.getUUID().equals(g.guardOf())).size();
    }
}

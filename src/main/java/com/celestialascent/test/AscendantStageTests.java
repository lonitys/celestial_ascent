package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.abyss.AscendantAbilities;
import com.celestialascent.abyss.VoidAbilities;
import com.celestialascent.armor.ArmorSets;
import com.celestialascent.armor.PlayerFx;
import com.celestialascent.boss.ascension.OneShotCap;
import com.celestialascent.boss.difficulty.BossReference;
import com.celestialascent.core.Fx2;
import com.celestialascent.empire.Afterimage;
import com.celestialascent.empire.AlliedSentinel;
import com.celestialascent.empire.Empire;
import com.celestialascent.empire.SentinelConstruct;
import com.celestialascent.titans.TitanAbilities;
import com.celestialascent.weapons.BossCounters;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The Ascendant set's stage IV and V abilities (spec §2.2): the Crown and the Four Seals, and only these (amendment 2). */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class AscendantStageTests {
    private AscendantStageTests() {}

    static final String CROWN = "c1_crown", CROWN_CAP = "c1_crown_cap", SEALS = "c1_seals";

    static void tick(ServerPlayer p) {
        ArmorSets.onTick(new PlayerTickEvent.Post(p));
    }

    static Zombie zombie(GameTestHelper h, int x, int z) {
        Zombie z1 = h.spawn(EntityType.ZOMBIE, new BlockPos(x, 2, z));
        z1.setNoAi(true);
        return z1;
    }

    /**
     * Crown (set stage IV): another player within 8 blocks of the wearer deals +10 % (11 for 10, as magic past armour), and
     * the boosted hit sparks at its target, at most once a second per ally (the coordinator's answer Q4); the wearer's own
     * hits stay 10; a player 9 blocks off gets nothing; set stage III has no Crown and no spark.
     */
    @GameTest(template = CoreTests.FLOOR, batch = CROWN)
    public static void crownBoostsOtherPlayersNotTheWearer(GameTestHelper h) {
        ServerPlayer wearer = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 4.5));
        ServerPlayer ally = Bosses2Tests.survivalPlayer(h, new Vec3(9.5, 2, 4.5));
        ServerPlayer far = Bosses2Tests.survivalPlayer(h, new Vec3(13.5, 2, 4.5));
        Zombie a = zombie(h, 9, 8), b = zombie(h, 4, 8), c = zombie(h, 13, 8), d = zombie(h, 9, 12), e = zombie(h, 4, 12);
        try {
            TitanStageTests.wearAscendant(wearer, 3);
            ArmorSets.syncBonuses(wearer);
            int sparks = PlayerFx.sentBy(wearer).size();
            d.hurt(ally.damageSources().indirectMagic(ally, ally), 10);
            GearScoreTests.near(h, 10, d.getHealth(), 1e-4, "set stage III: no Crown");
            CoreTests.eq(h, sparks, PlayerFx.sentBy(wearer).size(), "no Crown, no spark");
            TitanStageTests.wearAscendant(wearer, 4);
            a.hurt(ally.damageSources().indirectMagic(ally, ally), 10);
            GearScoreTests.near(h, 9, a.getHealth(), 1e-4, "an ally within 8 blocks: 11");
            CoreTests.eq(h, sparks + 1, PlayerFx.sentBy(wearer).size(), "the boosted hit's spark, under the wearer (a mock player has no channel: logged, nothing thrown)");
            e.hurt(ally.damageSources().indirectMagic(ally, ally), 10);
            GearScoreTests.near(h, 9, e.getHealth(), 1e-4, "boosted again");
            CoreTests.eq(h, sparks + 1, PlayerFx.sentBy(wearer).size(), "at most one spark a second per ally");
            b.hurt(wearer.damageSources().indirectMagic(wearer, wearer), 10);
            GearScoreTests.near(h, 10, b.getHealth(), 1e-4, "the wearer's own hit: 10");
            c.hurt(far.damageSources().indirectMagic(far, far), 10);
            GearScoreTests.near(h, 10, c.getHealth(), 1e-4, "9 blocks off: 10");
        } finally {
            CoreTests.removePlayers(h, wearer, ally, far);
            a.discard();
            b.discard();
            c.discard();
            d.discard();
            e.discard();
        }
        h.succeed();
    }

    /** Decision C.5: on a mod boss the Crown is part of bossHit, before the 8 % cap: an ally's blow is x1.1 there, and capped after. */
    @GameTest(template = CoreTests.FLOOR, batch = CROWN_CAP)
    public static void crownStaysUnderTheBossCap(GameTestHelper h) {
        ServerPlayer wearer = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 4.5));
        ServerPlayer ally = Bosses2Tests.survivalPlayer(h, new Vec3(6.5, 2, 4.5));
        SentinelConstruct boss = h.spawn(Empire.SENTINEL.get(), new BlockPos(8, 2, 10));
        try {
            boss.setNoAi(true);
            boss.skipIntro();
            TitanStageTests.wearAscendant(wearer, 4);
            GearScoreTests.near(h, 1.1, BossCounters.bossHit(boss, ally.damageSources().indirectMagic(ally, ally)), 1e-6, "the ally's hit x1.1 in bossHit");
            GearScoreTests.near(h, 1.0, BossCounters.bossHit(boss, wearer.damageSources().indirectMagic(wearer, wearer)), 1e-6, "the wearer's x1");
            float before = boss.getHealth();
            boss.hurt(ally.damageSources().indirectMagic(ally, ally), 100_000);
            h.assertTrue(before - boss.getHealth() <= boss.getMaxHealth() * 0.08f + 1e-2, "and the 8 % cap after it");
        } finally {
            CoreTests.cleanUp(h, boss, wearer);
            CoreTests.removePlayers(h, ally);
        }
        h.succeed();
    }

    /**
     * Four Seals (set stage V): four hits absorbed whole (a boss's capped one too, up to its cap), the fifth lands. Decision
     * C.9's pin: vanilla's hurt path runs on for a hit a seal takes whole, so it knocks back while the armour's attributes
     * are not on (a mock player never ticks); once they are (as a real tick applies them), the full set's knockback
     * resistance takes it all.
     */
    @GameTest(template = CoreTests.FLOOR, batch = SEALS)
    public static void fourSealsAbsorbHits(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 8.5));
        Zombie zombie = zombie(h, 6, 8);
        SentinelConstruct boss = Empire.SENTINEL.get().create(h.getLevel());
        try {
            Bosses2Tests.hurtable(p);
            BossReference.Row row = BossReference.row("sentinel_construct");
            GearScoreTests.near(h, OneShotCap.capOf(row), AscendantAbilities.absorbs(p.damageSources().mobAttack(boss), 1e6f), 1e-3, "a boss's hit: at most its cap");
            GearScoreTests.near(h, 1e6, AscendantAbilities.absorbs(p.damageSources().mobAttack(zombie), 1e6f), 1e-3, "any other: the whole hit");
            TitanStageTests.wearAscendant(p, 5);
            ArmorSets.syncBonuses(p);
            float full = p.getHealth();
            p.setDeltaMovement(Vec3.ZERO);
            p.hurt(p.damageSources().mobAttack(zombie), 5);
            CoreTests.eq(h, full, p.getHealth(), "the first seal took the zombie's blow");
            h.assertTrue(p.getDeltaMovement().horizontalDistance() > 0.05,
                    "vanilla's path runs on: the armour's attributes not applied, the absorbed blow still knocks back: " + p.getDeltaMovement());
            BenchGear.applyEquipment(p); // the armour's own attributes, as a real tick applies them
            p.setDeltaMovement(Vec3.ZERO);
            p.invulnerableTime = 0;
            p.hurt(p.damageSources().mobAttack(zombie), 5);
            CoreTests.eq(h, full, p.getHealth(), "the second seal took the next blow");
            h.assertTrue(p.getDeltaMovement().horizontalDistance() < 1e-6, "in play the full set's knockback resistance takes it all: " + p.getDeltaMovement());
            p.invulnerableTime = 0;
            p.hurt(p.damageSources().mobAttack(zombie), 5);
            p.invulnerableTime = 0;
            p.hurt(p.damageSources().mobAttack(boss), 1000);
            CoreTests.eq(h, full, p.getHealth(), "the fourth took a boss's blow, capped first and then whole");
            p.invulnerableTime = 0;
            p.hurt(p.damageSources().mobAttack(zombie), 5);
            h.assertTrue(p.getHealth() < full, "the fifth hit lands");
        } finally {
            CoreTests.removePlayers(h, p);
            zombie.discard();
            boss.discard();
        }
        h.succeed();
    }

    /** The synced mask of a player's ready seals, 0 when the player holds no attachment (it exists only while seals are ready). */
    static int seals(ServerPlayer p) {
        return p.getExistingData(AscendantAbilities.FOUR_SEALS).orElse(0);
    }

    /**
     * Each seal recharges 30 s after it was spent; the synced mask shows the ready ones; off with the set, and then the
     * player holds no attachment at all (the coordinator's decision R4: NeoForge's initial sync sends whatever a player holds).
     * The cleanup runs however the test ends.
     */
    @GameTest(template = CoreTests.FLOOR, batch = SEALS, timeoutTicks = 700)
    public static void fourSealsRechargeAndShow(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 8.5));
        Zombie zombie = zombie(h, 6, 8);
        TrialTestKit.afterTest(h, () -> {
            CoreTests.removePlayers(h, p);
            zombie.discard();
        });
        Bosses2Tests.hurtable(p);
        TitanStageTests.wearAscendant(p, 4);
        tick(p);
        h.assertFalse(p.hasData(AscendantAbilities.FOUR_SEALS), "set stage IV: no seals, no attachment");
        TitanStageTests.wearAscendant(p, 5);
        tick(p);
        CoreTests.eq(h, 0b1111, seals(p), "four seals ready");
        p.hurt(p.damageSources().mobAttack(zombie), 5);
        CoreTests.eq(h, 0b1110, seals(p), "the first spent");
        CoreTests.eq(h, 600, AscendantAbilities.SEAL_RECHARGE, "30 s");
        h.runAfterDelay(AscendantAbilities.SEAL_RECHARGE + 1, () -> {
            tick(p);
            CoreTests.eq(h, 0b1111, seals(p), "back after 30 s");
            p.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
            tick(p);
            CoreTests.eq(h, 0, seals(p), "no full set: no seals");
            h.assertFalse(p.hasData(AscendantAbilities.FOUR_SEALS), "and no attachment left");
            h.succeed();
        });
    }

    /**
     * Amendment 2: an Ascendant wearer at set stage V has the Crown and the seals but none of the lower sets' stage IV/V
     * abilities: a sprinting landing does nothing (no Titan Stride), G toggles night vision (no Primal Force, no Imperial
     * Command), H blinks (no Supernova, no Afterimage), sneak + H dashes (no rift). The near zombie (2 blocks off, inside
     * the stride's 3) is checked before any H, whose stage III blink shockwave may strike it; the far one (5 blocks off:
     * outside the shockwave's 3 and the dash's reach, inside Primal Force's and the Supernova's 6) after.
     */
    @GameTest(template = CoreTests.FLOOR, batch = SEALS)
    public static void anAscendantWearerGetsOnlyItsOwn(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 8.5));
        Zombie near = zombie(h, 6, 8), far = zombie(h, 3, 8);
        try {
            TitanStageTests.wearAscendant(p, 5);
            ArmorSets.syncBonuses(p);
            // An Ascendant wearer flies (the set's creative flight): vanilla sends a flier's landing no LivingFallEvent, so the stride's gate is asked directly.
            p.setSprinting(true);
            TitanAbilities.onLand(new LivingFallEvent(p, 1.25f, 1f));
            ArmorSets.onKey(p, 1); // G: night vision
            CoreTests.eq(h, 20f, near.getHealth(), "no Titan Stride, no Primal Force");
            CoreTests.eq(h, 20f, far.getHealth(), "no Primal Force");
            h.assertTrue(h.getLevel().getEntitiesOfClass(AlliedSentinel.class, new AABB(p.blockPosition()).inflate(16)).isEmpty(), "no Imperial Command");
            int fx = PlayerFx.sentBy(p).size();
            p.setXRot(90);
            ArmorSets.onKey(p, 0); // H: the blink (its stage III shockwave may strike the near zombie)
            p.setShiftKeyDown(true);
            ArmorSets.onKey(p, 0); // sneak + H: the dash
            p.setShiftKeyDown(false);
            CoreTests.eq(h, 20f, far.getHealth(), "no Supernova");
            h.assertFalse(PlayerFx.sentBy(p).subList(fx, PlayerFx.sentBy(p).size()).stream().anyMatch(s -> s.spec().kind() == Fx2.Kind.DOME), "no Supernova's dome");
            h.assertTrue(VoidAbilities.riftAt(p) == null, "no Void Rift");
            h.assertTrue(h.getLevel().getEntitiesOfClass(Afterimage.class, new AABB(p.blockPosition()).inflate(16)).isEmpty(), "no Afterimage");
        } finally {
            CoreTests.removePlayers(h, p);
            near.discard();
            far.discard();
        }
        h.succeed();
    }
}

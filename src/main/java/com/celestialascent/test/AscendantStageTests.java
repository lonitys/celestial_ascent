package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.abyss.AscendantAbilities;
import com.celestialascent.abyss.VoidAbilities;
import com.celestialascent.armor.ArmorSets;
import com.celestialascent.armor.PlayerFx;
import com.celestialascent.armor.PlayerStamps;
import com.celestialascent.armor.SetId;
import com.celestialascent.boss.ascension.OneShotCap;
import com.celestialascent.boss.difficulty.BossReference;
import com.celestialascent.core.Fx2;
import com.celestialascent.core.Fx2Hits;
import com.celestialascent.empire.Afterimage;
import com.celestialascent.empire.AlliedSentinel;
import com.celestialascent.empire.Empire;
import com.celestialascent.empire.SentinelConstruct;
import com.celestialascent.evolution.StageWard;
import com.celestialascent.titans.TitanAbilities;
import com.celestialascent.weapons.BossCounters;
import com.celestialascent.weapons.WeaponKind;
import com.celestialascent.weapons.Weapons;
import com.celestialascent.zenith.FallRescue;
import com.celestialascent.zenith.ZenithFallDamage;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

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
     * hits stay 10; a player 9 blocks off gets nothing; set stage III has no Crown and no spark. A18's rules: an ally's
     * arrow is boosted too (11 on a zombie without armour); damage that bypasses invulnerability is not, nor a hit on a
     * player; the spark comes again {@link AscendantAbilities#SPARK_GAP} ticks after the last, not a tick before; with a
     * second wearer near, the Crown still counts once (11, not 12.1), and the first wearer's own hit takes the second's.
     * The spark is a crown of five points of gold light and a gold core, each a tube of light (no rim: a rim of light turns
     * white by day) living 12 ticks, on its target's head. A fake player (NeoForge's FakePlayer: a machine's) beside the
     * wearer gets no Crown and sends no spark.
     */
    @GameTest(template = CoreTests.FLOOR, batch = CROWN)
    public static void crownBoostsOtherPlayersNotTheWearer(GameTestHelper h) {
        ServerPlayer wearer = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 4.5));
        ServerPlayer ally = Bosses2Tests.survivalPlayer(h, new Vec3(9.5, 2, 4.5));
        ServerPlayer far = Bosses2Tests.survivalPlayer(h, new Vec3(13.5, 2, 4.5));
        ServerPlayer second = Bosses2Tests.survivalPlayer(h, new Vec3(9.5, 2, 1.5));
        Zombie a = zombie(h, 9, 8), b = zombie(h, 4, 8), c = zombie(h, 13, 8), d = zombie(h, 9, 12), e = zombie(h, 4, 12);
        Zombie killed = zombie(h, 1, 14), shot = zombie(h, 4, 14), early = zombie(h, 7, 14), gap = zombie(h, 10, 14),
                twice = zombie(h, 13, 14), own = zombie(h, 14, 11), byFake = zombie(h, 1, 11);
        int spark = AscendantAbilities.SPARK_POINTS + 1; // the sends of one spark: its points and its core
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
            CoreTests.eq(h, sparks + spark, PlayerFx.sentBy(wearer).size(), "the boosted hit's spark, under the wearer (a mock player has no channel: logged, nothing thrown)");
            List<Fx2.Spec> shape = PlayerFx.sentBy(wearer).subList(sparks, sparks + spark).stream().map(PlayerFx.Sent::spec).toList();
            double head = a.getY() + a.getBbHeight();
            CoreTests.eq(h, 5L, shape.stream().filter(s -> s.to().y - s.from().y > 0.3).count(), "the spark: a crown of five points");
            h.assertTrue(shape.stream().allMatch(s -> s.kind() == Fx2.Kind.TUBE && s.material() == Fx2.Material.LIGHT && !s.has(Fx2.RIM)
                    && Fx2Hits.life(s) == 12 && Math.min(s.from().y, s.to().y) >= head),
                    "each part a tube of light (no rim, which turns white by day), 12 ticks, on the target's head: " + shape);
            h.assertTrue(shape.stream().allMatch(s -> gold(s.color())), "gold: " + Integer.toHexString(shape.get(0).color()));
            e.hurt(ally.damageSources().indirectMagic(ally, ally), 10);
            GearScoreTests.near(h, 9, e.getHealth(), 1e-4, "boosted again");
            CoreTests.eq(h, sparks + spark, PlayerFx.sentBy(wearer).size(), "at most one spark a second per ally");
            b.hurt(wearer.damageSources().indirectMagic(wearer, wearer), 10);
            GearScoreTests.near(h, 10, b.getHealth(), 1e-4, "the wearer's own hit: 10");
            c.hurt(far.damageSources().indirectMagic(far, far), 10);
            GearScoreTests.near(h, 10, c.getHealth(), 1e-4, "9 blocks off: 10");
            FakePlayer fake = FakePlayerFactory.get(h.getLevel(), new GameProfile(UUID.nameUUIDFromBytes("c1-crown-fake".getBytes(StandardCharsets.UTF_8)),
                    "c1-crown-fake"));
            fake.moveTo(h.absoluteVec(new Vec3(9.5, 2, 4.5))); // where the ally stands, 5 blocks from the wearer
            int beforeFake = PlayerFx.sentBy(wearer).size();
            byFake.hurt(fake.damageSources().indirectMagic(fake, fake), 10);
            GearScoreTests.near(h, 10, byFake.getHealth(), 1e-4, "a fake player (a machine's) beside the wearer: 10, no Crown");
            CoreTests.eq(h, beforeFake, PlayerFx.sentBy(wearer).size(), "and no spark");

            Arrow arrow = new Arrow(EntityType.ARROW, h.getLevel());
            arrow.setOwner(ally);
            shot.getAttribute(Attributes.ARMOR).setBaseValue(0);
            shot.hurt(ally.damageSources().arrow(arrow, ally), 10);
            GearScoreTests.near(h, 9, shot.getHealth(), 1e-4, "an ally's arrow: 11");
            killed.hurt(ally.damageSources().source(DamageTypes.GENERIC_KILL, ally), 10);
            GearScoreTests.near(h, 10, killed.getHealth(), 1e-4, "damage that bypasses invulnerability: 10");
            LivingIncomingDamageEvent onPlayer = new LivingIncomingDamageEvent(far, new DamageContainer(ally.damageSources().indirectMagic(ally, ally), 10));
            AscendantAbilities.crown(onPlayer);
            GearScoreTests.near(h, 10, onPlayer.getAmount(), 1e-6,
                    "never on a player (the listener asked directly: the test server allows no PvP, which refuses a player's hit on a player before any listener)");
            long now = h.getLevel().getGameTime();
            AscendantAbilities.sparkedAt(ally, now - AscendantAbilities.SPARK_GAP + 1);
            early.hurt(ally.damageSources().indirectMagic(ally, ally), 10);
            GearScoreTests.near(h, 9, early.getHealth(), 1e-4, "boosted");
            CoreTests.eq(h, sparks + spark, PlayerFx.sentBy(wearer).size(), "a tick before the gap is up: no spark");
            AscendantAbilities.sparkedAt(ally, now - AscendantAbilities.SPARK_GAP);
            gap.hurt(ally.damageSources().indirectMagic(ally, ally), 10);
            CoreTests.eq(h, sparks + 2 * spark, PlayerFx.sentBy(wearer).size(), "the gap up: the next spark");

            TitanStageTests.wearAscendant(second, 4);
            twice.hurt(ally.damageSources().indirectMagic(ally, ally), 10);
            GearScoreTests.near(h, 9, twice.getHealth(), 1e-4, "two wearers near the ally: still 11, the Crown counts once");
            own.hurt(wearer.damageSources().indirectMagic(wearer, wearer), 10);
            GearScoreTests.near(h, 9, own.getHealth(), 1e-4, "the first wearer's own hit takes the second wearer's Crown: 11");
        } finally {
            CoreTests.removePlayers(h, wearer, ally, far, second);
            for (Zombie z : List.of(a, b, c, d, e, killed, shot, early, gap, twice, own, byFake)) z.discard();
        }
        h.succeed();
    }

    /**
     * Whether a colour is a deep gold: red full, green well under it, blue low. White, a pale yellow and the first spark's
     * light gold (0xFFD24A, which turned pale by day) are not.
     */
    static boolean gold(int rgb) {
        int r = rgb >> 16 & 255, g = rgb >> 8 & 255, b = rgb & 255;
        return r >= 0xE0 && g >= 0x90 && g <= 0xC8 && b <= 0x40;
    }

    /**
     * Decision C.5: on a mod boss the Crown is part of bossHit, before the 8 % cap: an ally's blow is x1.1 there, and capped
     * after. A melee hit's weapon factor and the Crown's multiply (an Ascendant sword's 1.25 x 1.1).
     */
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
            for (ServerPlayer q : List.of(ally, wearer)) q.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Weapons.get(SetId.ASCENDANT, WeaponKind.SWORD).get()));
            GearScoreTests.near(h, BossCounters.ASCENDANT_BONUS * AscendantAbilities.CROWN_FACTOR, BossCounters.bossHit(boss, ally.damageSources().playerAttack(ally)), 1e-6,
                    "the ally's melee hit with an Ascendant sword: its 1.25 times the Crown's 1.1");
            GearScoreTests.near(h, BossCounters.ASCENDANT_BONUS, BossCounters.bossHit(boss, wearer.damageSources().playerAttack(wearer)), 1e-6, "the wearer's: the sword's alone");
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
     * resistance takes it all. A seal spends nothing vanilla would drop: three more zombies' blows in the tick of the first
     * (vanilla's hurt cooldown open) spend none and land nothing, a bigger blow then lands only its excess; a raised
     * shield's block spends none; in the cooldown a hit the seals let through opened (a Zenith fall rescue's fixed cost),
     * a blow no bigger than it spends none either, and vanilla drops it. What a seal takes (the coordinator's decision
     * R17): a hit from another entity, an attacker's blow or arrow; never a hit of no one (poison, a fall), the wearer's
     * own arrow, a 0-amount hit, damage that bypasses invulnerability or effects (a Zenith fall rescue's fixed cost: still
     * a fifth of the max health). The seals run at LOW: after the one-shot cap (HIGH: the boss's blow is capped first,
     * then taken whole) and the stage ward (NORMAL), before the cap's backstop (LOWEST). The fourth seal spent, the player
     * holds no attachment, its set still worn. Each "spends none" hit but those in a cooldown comes with the hurt cooldown
     * over, which would drop it unspent anyway. The seals' record never outlives its cooldown: a cost landing inside a
     * seal's cooldown starts vanilla's anew, and a bigger spell there is a seal's again; a seal spent in that cooldown
     * leaves a later spell its excess over the seal's, as vanilla would land it; vanilla's helmet cut (a falling block)
     * counts before the comparison with its last hit, and in the seals' record (kept as vanilla compares): a falling block
     * after a seal's spell lands what vanilla would let through, and a spell after a seal's falling block its excess over
     * the cut blow. Asked directly: a boss's blow above its cap leaves a later hit only the cap's loss, and a 0-amount hit
     * out of a cooldown ends the record.
     */
    @GameTest(template = CoreTests.FLOOR, batch = SEALS)
    public static void fourSealsAbsorbHits(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 8.5));
        Zombie zombie = zombie(h, 6, 8);
        List<Zombie> herd = List.of(zombie(h, 11, 8), zombie(h, 8, 5), zombie(h, 8, 11));
        SentinelConstruct boss = Empire.SENTINEL.get().create(h.getLevel());
        // a zombie's spell: of another entity, and no armour cuts what lands of it once the armour's attributes are on
        DamageSource spell = p.damageSources().indirectMagic(zombie, zombie);
        try {
            Bosses2Tests.hurtable(p);
            EventPriority seals = GuideTests.priority(AscendantAbilities.class, "seals");
            h.assertTrue(GuideTests.priority(OneShotCap.class, "cap").ordinal() < seals.ordinal()
                    && GuideTests.priority(StageWard.class, "onIncomingDamage").ordinal() < seals.ordinal()
                    && seals.ordinal() < GuideTests.priority(OneShotCap.class, "capBackstop").ordinal(),
                    "the seals (" + seals + ") after the one-shot cap and the stage ward, before the cap's backstop");
            BossReference.Row row = BossReference.row("sentinel_construct");
            GearScoreTests.near(h, OneShotCap.capOf(row), AscendantAbilities.absorbs(p.damageSources().mobAttack(boss), 1e6f), 1e-3, "a boss's hit: at most its cap");
            GearScoreTests.near(h, 1e6, AscendantAbilities.absorbs(p.damageSources().mobAttack(zombie), 1e6f), 1e-3, "any other: the whole hit");
            TitanStageTests.wearAscendant(p, 5);
            ArmorSets.syncBonuses(p);
            tick(p);
            CoreTests.eq(h, 0b1111, seals(p), "four seals ready");
            float full = p.getHealth();
            FallRescue.pay(p); // a fixed cost the seals let through: vanilla's hurt cooldown opens with it as its last hit
            float paid = full - p.getHealth();
            h.assertTrue(paid > 0, "the fall rescue costs something: " + paid);
            p.hurt(p.damageSources().mobAttack(zombie), paid);
            CoreTests.eq(h, 0b1111, seals(p), "a zombie's blow no bigger than the cost, in the cooldown the cost opened, spends no seal");
            CoreTests.eq(h, full - paid, p.getHealth(), "and vanilla drops it");
            p.setHealth(full);
            p.invulnerableTime = 0;
            p.setDeltaMovement(Vec3.ZERO);
            p.hurt(p.damageSources().mobAttack(zombie), 5);
            CoreTests.eq(h, full, p.getHealth(), "the first seal took the zombie's blow");
            h.assertTrue(p.getDeltaMovement().horizontalDistance() > 0.05,
                    "vanilla's path runs on: the armour's attributes not applied, the absorbed blow still knocks back: " + p.getDeltaMovement());
            for (Zombie z : herd) p.hurt(p.damageSources().mobAttack(z), 5);
            CoreTests.eq(h, 0b1110, seals(p), "three more zombies' blows in the same tick, vanilla's hurt cooldown open: four blows, one seal");
            CoreTests.eq(h, full, p.getHealth(), "and none of them lands, as vanilla drops a blow no bigger than the one it took");
            p.hurt(p.damageSources().mobAttack(zombie), 8);
            CoreTests.eq(h, 0b1110, seals(p), "a bigger blow in the hurt cooldown spends none");
            GearScoreTests.near(h, (8 - 5) * (1 - StageWard.ward(p)), full - p.getHealth(), 1e-3,
                    "and lands only its excess over the blow the seal took (both cut by the stage ward first)");
            p.setHealth(full);
            BenchGear.applyEquipment(p); // the armour's own attributes, as a real tick applies them
            p.setDeltaMovement(Vec3.ZERO);
            p.invulnerableTime = 0;
            p.hurt(p.damageSources().mobAttack(zombie), 5);
            CoreTests.eq(h, full, p.getHealth(), "the second seal took the next blow");
            h.assertTrue(p.getDeltaMovement().horizontalDistance() < 1e-6, "in play the full set's knockback resistance takes it all: " + p.getDeltaMovement());
            CoreTests.eq(h, 0b1100, seals(p), "two seals spent");

            LivingIncomingDamageEvent zero = new LivingIncomingDamageEvent(p, new DamageContainer(p.damageSources().mobAttack(zombie), 0));
            AscendantAbilities.seals(zero);
            CoreTests.eq(h, 0b1100, seals(p), "a 0-amount hit spends none (the listener asked directly: Player.hurt refuses one before any listener)");
            for (DamageSource passes : List.of(p.damageSources().source(DamageTypes.GENERIC_KILL, zombie),
                    p.damageSources().source(ZenithFallDamage.TYPE, zombie), p.damageSources().magic())) {
                p.invulnerableTime = 0;
                float at = p.getHealth();
                p.hurt(passes, 1);
                h.assertTrue(p.getHealth() < at, passes.getMsgId() + " lands");
                CoreTests.eq(h, 0b1100, seals(p), passes.getMsgId() + " spends no seal (bypassing invulnerability, a fixed cost bypassing effects, though named after the zombie; a poison tick, of no one)");
                p.setHealth(full);
            }
            float before = p.getHealth();
            FallRescue.pay(p);
            GearScoreTests.near(h, Math.min(p.getMaxHealth() / 5, before - 1), before - p.getHealth(), 1e-3, "the Zenith fall rescue still costs a fifth of the max health");
            CoreTests.eq(h, 0b1100, seals(p), "and spends no seal");
            p.setHealth(full);
            p.invulnerableTime = 0;
            h.assertFalse(p.hurt(p.damageSources().fall(), 3), "a fall: the set refuses it");
            LivingIncomingDamageEvent fall = new LivingIncomingDamageEvent(p, new DamageContainer(p.damageSources().fall(), 3));
            AscendantAbilities.seals(fall);
            GearScoreTests.near(h, 3, fall.getAmount(), 1e-6,
                    "a fall is no seal's, of no one (the listener asked directly: the set's immunity refuses a fall before any listener)");
            CoreTests.eq(h, 0b1100, seals(p), "and it spends no seal");
            p.invulnerableTime = 0;
            Arrow own = new Arrow(EntityType.ARROW, h.getLevel());
            own.setOwner(p);
            LivingIncomingDamageEvent ownShot = new LivingIncomingDamageEvent(p, new DamageContainer(p.damageSources().arrow(own, p), 5));
            AscendantAbilities.seals(ownShot);
            GearScoreTests.near(h, 5, ownShot.getAmount(), 1e-6,
                    "the wearer's own arrow is no seal's (the listener asked directly: the test server allows no PvP, which refuses a player's own arrow before any listener)");
            CoreTests.eq(h, 0b1100, seals(p), "and it spends none");
            Bosses2Tests.raiseShield(h, p, zombie);
            p.invulnerableTime = 0;
            before = p.getHealth();
            p.hurt(p.damageSources().mobAttack(zombie), 5);
            CoreTests.eq(h, 0b1100, seals(p), "a blow the raised shield blocks spends no seal");
            CoreTests.eq(h, before, p.getHealth(), "the shield took it");
            p.stopUsingItem();
            p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);

            Arrow shot = new Arrow(EntityType.ARROW, h.getLevel());
            shot.setOwner(zombie);
            p.setHealth(full);
            p.invulnerableTime = 0;
            p.hurt(p.damageSources().arrow(shot, zombie), 5);
            CoreTests.eq(h, full, p.getHealth(), "an attacker's arrow is a seal's: the third");
            CoreTests.eq(h, 0b1000, seals(p), "three spent");
            p.invulnerableTime = 0;
            p.hurt(p.damageSources().mobAttack(boss), 1000);
            CoreTests.eq(h, full, p.getHealth(), "the fourth took a boss's blow, capped first and then whole");
            h.assertFalse(p.hasData(AscendantAbilities.FOUR_SEALS), "no seal left: no attachment");
            CoreTests.eq(h, SetId.ASCENDANT, ArmorSets.fullSet(p), "while the set is still worn");
            p.invulnerableTime = 0;
            p.hurt(p.damageSources().mobAttack(zombie), 5);
            h.assertTrue(p.getHealth() < full, "the fifth hit lands");

            PlayerStamps.stampEverywhere(p, h.getLevel().getGameTime() + 1); // every stamp later than now counts as none
            tick(p);
            CoreTests.eq(h, 0b1111, seals(p), "the four seals ready again");
            p.setHealth(full);
            p.invulnerableTime = 0;
            p.hurt(spell, 20);
            CoreTests.eq(h, 0b1110, seals(p), "a seal took a spell of 20");
            CoreTests.eq(h, full, p.getHealth(), "whole");
            FallRescue.pay(p); // inside the seal's cooldown: vanilla's starts anew, the cost its last hit
            float cost = full - p.getHealth(), left = 1 - (float) StageWard.ward(p);
            h.assertTrue((21 - 20) * left <= cost && (24 - 21) * left <= cost && cost < 21 * left,
                    "the cost (" + cost + ") at least the spells' steps after the stage ward, below a spell of 21");
            p.hurt(spell, 21);
            CoreTests.eq(h, 0b1100, seals(p),
                    "a spell of 21, bigger than the cost, in the cooldown the cost opened anew is a seal's: the record of the 20 ended with its cooldown");
            CoreTests.eq(h, full - cost, p.getHealth(), "taken whole");
            p.hurt(spell, 24);
            GearScoreTests.near(h, (24 - 21) * left, full - cost - p.getHealth(), 1e-3,
                    "a spell of 24 there lands its excess over the 21, as vanilla would after the 21 (it still holds the cost: the seal recorded the 21 less the cost)");
            CoreTests.eq(h, 0b1100, seals(p), "and spends none");
            p.setHealth(full);
            FallRescue.pay(p);
            cost = full - p.getHealth();
            FallingBlockEntity block = new FallingBlockEntity(EntityType.FALLING_BLOCK, h.getLevel());
            p.hurt(p.damageSources().fallingBlock(block), cost * 1.2f / left);
            CoreTests.eq(h, 0b1100, seals(p),
                    "in the cooldown a cost opened, a falling block's hit bigger than it after the stage ward, but not after vanilla's helmet cut (0.75), spends none");
            CoreTests.eq(h, full - cost, p.getHealth(), "and vanilla drops it");

            // the record is kept as vanilla compares: after its helmet cut
            p.setHealth(full);
            p.invulnerableTime = 0;
            p.hurt(spell, 10);
            CoreTests.eq(h, 0b1000, seals(p), "a seal took a spell of 10");
            p.hurt(p.damageSources().fallingBlock(block), 12);
            CoreTests.eq(h, full, p.getHealth(),
                    "a falling block's 12 in the spell's cooldown lands nothing, as vanilla would drop it after the 10 (12 x 0.75 = 9)");
            p.invulnerableTime = 0;
            p.hurt(p.damageSources().fallingBlock(block), 12);
            CoreTests.eq(h, 0, seals(p), "the last seal took a falling block's 12");
            CoreTests.eq(h, full, p.getHealth(), "whole");
            p.hurt(spell, 11);
            GearScoreTests.near(h, (11 - 12 * 0.75f) * left, full - p.getHealth(), 1e-3,
                    "a spell of 11 there lands its excess over the 12 after the helmet cut (9), as vanilla would after the 12");

            // the listener asked directly, vanilla's hurt cooldown set by hand as vanilla's hurt sets it
            PlayerStamps.stampEverywhere(p, h.getLevel().getGameTime() + 1);
            tick(p);
            CoreTests.eq(h, 0b1111, seals(p), "the four seals ready again, once more");
            float cap = (float) OneShotCap.capOf(row);
            p.invulnerableTime = 0;
            LivingIncomingDamageEvent big = new LivingIncomingDamageEvent(p, new DamageContainer(p.damageSources().mobAttack(boss), cap + 10));
            AscendantAbilities.seals(big);
            GearScoreTests.near(h, 10, big.getAmount(), 1e-3,
                    "a boss's blow above its cap (no listener raised it after the cap's own): a seal takes the cap, the rest goes on");
            p.invulnerableTime = 20; // the cooldown vanilla opens with the 10 that landed
            p.lastHurt = 10;
            LivingIncomingDamageEvent next = new LivingIncomingDamageEvent(p, new DamageContainer(spell, cap + 15));
            AscendantAbilities.seals(next);
            GearScoreTests.near(h, 15, next.getAmount(), 1e-3,
                    "a later spell there loses only what the seal took, the cap, so vanilla lands its excess over the whole blow (5)");
            p.invulnerableTime = 0;
            AscendantAbilities.seals(new LivingIncomingDamageEvent(p, new DamageContainer(spell, 0)));
            p.invulnerableTime = 20; // the cooldown vanilla opens anew with that 0-amount hit
            p.lastHurt = 0;
            LivingIncomingDamageEvent after = new LivingIncomingDamageEvent(p, new DamageContainer(spell, 7));
            AscendantAbilities.seals(after);
            CoreTests.eq(h, 0b1100, seals(p), "a 0-amount hit out of a cooldown ends the record: a spell of 7 in the cooldown it opened spends a seal");
            GearScoreTests.near(h, 0, after.getAmount(), 1e-6, "and is taken whole");
        } finally {
            CoreTests.removePlayers(h, p);
            zombie.discard();
            for (Zombie z : herd) z.discard();
            boss.discard();
        }
        h.succeed();
    }

    /** The synced mask of a player's ready seals, 0 when the player holds no attachment (it exists only while seals are ready). */
    static int seals(ServerPlayer p) {
        return p.getExistingData(AscendantAbilities.FOUR_SEALS).orElse(0);
    }

    /**
     * Each seal recharges 30 s after it was spent, not a tick before; the synced mask shows the ready ones; off with the
     * set, and then the player holds no attachment at all (the coordinator's decision R4: NeoForge's initial sync sends
     * whatever a player holds). A test player with ready seals changes dimension: its seals come off first (that sync would
     * throw for its connection, which has no attachment channel), and its next tick sets them again. One flat schedule,
     * registered at setup; the cleanup runs however the test ends.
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
        Vec3 home = p.position();
        p.teleportTo(h.getLevel().getServer().getLevel(Level.NETHER), 0.5, 100, 0.5, 0f, 0f);
        CoreTests.eq(h, Level.NETHER, p.level().dimension(), "with ready seals to the Nether, nothing thrown");
        h.assertFalse(p.hasData(AscendantAbilities.FOUR_SEALS), "the seals came off before the change");
        p.teleportTo(h.getLevel(), home.x, home.y, home.z, 0f, 0f);
        CoreTests.eq(h, h.getLevel().dimension(), p.level().dimension(), "and back");
        p.hasChangedDimension(); // what a client's first move in the new level ends: until then a player refuses every hit

        tick(p);
        CoreTests.eq(h, 0b1111, seals(p), "its next tick sets them again");
        long spent = h.getLevel().getGameTime();
        p.hurt(p.damageSources().mobAttack(zombie), 5);
        CoreTests.eq(h, 0b1110, seals(p), "the first spent");
        CoreTests.eq(h, 600, AscendantAbilities.SEAL_RECHARGE, "30 s");
        h.runAfterDelay(AscendantAbilities.SEAL_RECHARGE - 1, () -> {
            tick(p);
            CoreTests.eq(h, spent + AscendantAbilities.SEAL_RECHARGE - 1, h.getLevel().getGameTime(), "30 s less a tick after it was spent");
            CoreTests.eq(h, 0b1110, seals(p), "not back yet");
        });
        h.runAfterDelay(AscendantAbilities.SEAL_RECHARGE, () -> {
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

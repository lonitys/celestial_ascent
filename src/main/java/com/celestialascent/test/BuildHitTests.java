package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.armor.AbilityTargets;
import com.celestialascent.armor.SetId;
import com.celestialascent.ascendant.Ascendant;
import com.celestialascent.ascendant.finale.RealmSeal;
import com.celestialascent.empire.Empire;
import com.celestialascent.empire.SentinelConstruct;
import com.celestialascent.evolution.Resonance;
import com.celestialascent.evolution.Stages;
import com.celestialascent.evolution.build.Build;
import com.celestialascent.evolution.build.Hit;
import com.celestialascent.evolution.build.HitCounter;
import com.celestialascent.evolution.build.SideHits;
import com.celestialascent.weapons.BossCounters;
import com.celestialascent.weapons.WeaponKind;
import com.celestialascent.weapons.Weapons;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.entity.player.CriticalHitEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/**
 * The build's hits (decisions C.4, C.5, C.8, G.1, G.2; answers Q5, Q6): which hit is a main target, the crit and charge
 * marks, a side hit that keeps the target's hurt cooldown and meets a boss's cap, and the caps' arithmetic and place.
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class BuildHitTests {
    private BuildHitTests() {}

    static final String HITS = "c2_hits";
    /** A boss on the floor: a batch of its own (the other tests' players would stand in its participant radius). */
    static final String HITS_BOSS = "c2_hits_boss";

    /**
     * Answer Q6: a real swing's target is the main target of its tick; a sweep victim hurt in that tick is not, nor an
     * ability's hit (the blink shockwave, the dash tear) even on the swing's target, nor magic; a bare hurt(playerAttack)
     * with no swing that tick is (the tests', the bench's hits). A counter counts per target, a new target starts again,
     * a logout forgets it; the next tick the swing's mark is gone.
     */
    @GameTest(template = CoreTests.FLOOR, batch = HITS)
    public static void onlyARealSwingsTargetIsTheMainTarget(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 4.5));
        ServerPlayer q = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 10.5));
        Zombie a = zombie(h, new BlockPos(6, 2, 4)), b = zombie(h, new BlockPos(6, 2, 6));
        Runnable cleanUp = () -> {
            a.discard();
            b.discard();
            CoreTests.removePlayers(h, p, q);
        };
        try {
            DamageSource src = p.damageSources().playerAttack(p);
            BuildTestKit.swing(p, a);
            h.assertTrue(Build.swung(p, a) && Build.mainTarget(p, a, src), "a real swing: its target is the main target");
            h.assertFalse(Build.mainTarget(p, b, src), "a sweep victim, hurt in the swing's tick: not");
            boolean[] inside = {true};
            Build.abilityHits(() -> inside[0] = Build.mainTarget(p, a, src));
            h.assertFalse(inside[0], "an ability's hit: not, even on the swing's target");
            h.assertFalse(Build.inAbilityHits(), "the ability's scope ends with it");
            h.assertFalse(Build.mainTarget(p, a, p.damageSources().indirectMagic(p, p)), "magic is no melee hit");
            h.assertFalse(Build.mainTarget(p, a, q.damageSources().playerAttack(q)), "another player's hit is not p's");
            DamageSource qs = q.damageSources().playerAttack(q);
            h.assertTrue(Build.mainTarget(q, b, qs), "a bare hurt with no swing this tick: the main target");
            Hit hit = Build.hitOf(q, b, qs);
            h.assertTrue(hit.melee() && hit.main() && !hit.crit() && !hit.charged() && !hit.sneaking() && !hit.boss(),
                    "its hit: melee, main, no crit, no charge, no boss: " + hit);
            Build.abilityHits(() -> inside[0] = Build.mainTarget(q, b, qs));
            h.assertFalse(inside[0], "but not inside an ability's hits");
            HitCounter counter = new HitCounter();
            CoreTests.eq(h, 1, counter.bump(q, a), "the first hit on a");
            CoreTests.eq(h, 2, counter.bump(q, a), "the second");
            CoreTests.eq(h, 1, counter.bump(q, b), "a new target starts again");
            CoreTests.eq(h, 0, counter.count(q, a), "the old target's count is gone");
            Build.forget(q.getUUID());
            CoreTests.eq(h, 0, counter.count(q, b), "a logout forgets it");
        } catch (RuntimeException e) {
            cleanUp.run();
            throw e;
        }
        h.runAfterDelay(1, () -> {
            try {
                h.assertFalse(Build.swung(p, a), "a swing marks its own tick only");
                h.assertTrue(Build.mainTarget(p, b, p.damageSources().playerAttack(p)), "the next tick a bare hurt is a main target again");
            } finally {
                cleanUp.run();
            }
            h.succeed();
        });
    }

    /**
     * Decision C.5: a final crit marks its target for the tick (a hit the event leaves no crit marks nothing); a swing is
     * fully charged when the attack strength is over 0.9 (Player.attack's own test), and its mark says whether the player
     * sneaked; both show in the main-target hit's Hit.
     */
    @GameTest(template = CoreTests.FLOOR, batch = HITS)
    public static void aCriticalHitAndAFullChargeAreMarked(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 4.5));
        Zombie a = zombie(h, new BlockPos(6, 2, 4)), b = zombie(h, new BlockPos(6, 2, 6));
        try {
            BuildTestKit.crit(p, a);
            h.assertTrue(Build.crit(p, a) && !Build.crit(p, b), "a final crit marks its target");
            h.assertTrue(Build.hitOf(p, a, p.damageSources().playerAttack(p)).crit(), "the hit on it is a crit");
            NeoForge.EVENT_BUS.post(new CriticalHitEvent(p, b, 1f, false));
            h.assertFalse(Build.crit(p, b), "a hit the event leaves no crit: no mark");
            BuildTestKit.swing(p, a);
            h.assertFalse(Build.charged(p, a), "a fresh player's swing is no full charge");
            BuildTestKit.charge(p);
            p.setShiftKeyDown(true);
            BuildTestKit.swing(p, a);
            h.assertTrue(Build.charged(p, a), "after 25 ticks: fully charged");
            h.assertTrue(Build.sneakSwing(p, a), "and sneaking");
            Hit hit = Build.hitOf(p, a, p.damageSources().playerAttack(p));
            h.assertTrue(hit.main() && hit.charged() && hit.sneaking(), "the swing's hit carries both: " + hit);
            h.assertFalse(Build.hitOf(p, b, p.damageSources().playerAttack(p)).charged(), "a sweep victim's does not");
        } finally {
            a.discard();
            b.discard();
            CoreTests.removePlayers(h, p);
        }
        h.succeed();
    }

    /**
     * Decision C.8, answer Q5: a side hit is the player's own damage type (no melee hit, no knockback, through the hurt
     * cooldown, armour applies), the player its cause and no direct entity (no shield faces it, the kill is the player's);
     * it lands inside a real hit's cooldown and leaves that cooldown and its last hurt as they were, so a smaller real hit
     * still lands nothing; on a boss it goes through its hurt and its 8 % cap; an area's targets leave out the one already
     * struck. Its guards: on the target whose afterHit runs it throws in development (a part's mistake) and deals nothing;
     * a player gone from the server, or a target in another level than the player's, takes or deals nothing. A kill by a
     * side hit resonates the held weapon (Resonance: the side hit names no direct entity).
     */
    @GameTest(template = CoreTests.FLOOR, batch = HITS_BOSS)
    public static void aSideHitKeepsTheTargetsHurtCooldown(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 4.5));
        ServerPlayer gone = Bosses2Tests.survivalPlayer(h, new Vec3(2.5, 2, 4.5));
        Zombie z = zombie(h, new BlockPos(6, 2, 4));
        Zombie other = zombie(h, new BlockPos(7, 2, 5));
        Zombie weak = zombie(h, new BlockPos(4, 2, 7));
        ServerLevel otherLevel = null;
        for (ServerLevel l : h.getLevel().getServer().getAllLevels()) if (l != h.getLevel()) otherLevel = l;
        Zombie elsewhere = otherLevel == null ? null : EntityType.ZOMBIE.create(otherLevel); // made there, never added
        SentinelConstruct boss = h.spawn(Empire.SENTINEL.get(), new BlockPos(11, 2, 11));
        try {
            boss.setNoAi(true);
            boss.skipIntro();
            DamageSource side = SideHits.source(p);
            h.assertTrue(SideHits.is(side) && side.getEntity() == p && !side.is(DamageTypes.PLAYER_ATTACK),
                    "the player's own side-hit type, no player attack");
            h.assertTrue(side.getDirectEntity() == null && side.getSourcePosition() == null,
                    "no direct entity, no source position: a raised shield neither blocks it nor is disabled by it");
            h.assertTrue(side.is(DamageTypeTags.BYPASSES_COOLDOWN) && side.is(DamageTypeTags.NO_KNOCKBACK) && !side.is(DamageTypeTags.BYPASSES_ARMOR),
                    "its tags: through the cooldown, no knockback, armour applies");
            h.assertFalse(Build.melee(p, side), "no melee hit for the build");
            z.hurt(p.damageSources().playerAttack(p), 5);
            int cooldown = z.invulnerableTime;
            float last = z.lastHurt;
            CoreTests.eq(h, 20, cooldown, "a real hit starts the hurt cooldown");
            float before = z.getHealth();
            z.setDeltaMovement(Vec3.ZERO);
            h.assertTrue(SideHits.hit(p, z, 2), "a side hit lands inside the cooldown");
            h.assertTrue(z.getHealth() < before, "and takes health");
            CoreTests.eq(h, cooldown, z.invulnerableTime, "the cooldown as the real hit left it");
            CoreTests.eq(h, last, z.lastHurt, "and its last hurt");
            GearScoreTests.near(h, 0, z.getDeltaMovement().horizontalDistance(), 1e-9, "no knockback");
            float mid = z.getHealth();
            z.hurt(p.damageSources().playerAttack(p), 4);
            CoreTests.eq(h, mid, z.getHealth(), "a smaller real hit in the cooldown still lands nothing");
            float bossBefore = boss.getHealth();
            SideHits.hit(p, boss, 100_000);
            float lost = bossBefore - boss.getHealth();
            h.assertTrue(lost > 0 && lost <= boss.getMaxHealth() * 0.08f + 1e-2, "on a boss: its hurt and its 8 % cap: " + lost);
            h.assertTrue(SideHits.hit(p, other, 1) && other.getKillCredit() == p, "the credit of a kill: the player, its causing entity");
            List<LivingEntity> around = SideHits.around(p, z.position(), 3, z);
            h.assertTrue(around.contains(other) && !around.contains(z), "an area's targets: the monster near, not the one struck: " + around);

            float zHealth = z.getHealth();
            boolean[] threw = {false};
            SideHits.during(z, () -> {
                try {
                    SideHits.hit(p, z, 1);
                } catch (IllegalStateException ex) {
                    threw[0] = true;
                }
            });
            h.assertTrue(threw[0], "a side hit on the target whose afterHit runs: a part's mistake, thrown in development");
            CoreTests.eq(h, zHealth, z.getHealth(), "and nothing dealt");
            h.assertTrue(SideHits.hit(p, z, 1) && z.getHealth() < zHealth, "once its afterHit is over, the target takes a side hit again");
            CoreTests.removePlayers(h, gone);
            float zNow = z.getHealth();
            h.assertTrue(!SideHits.hit(gone, z, 1) && z.getHealth() == zNow, "a player gone from the server (logged out) deals nothing");
            h.assertTrue(elsewhere != null && !SideHits.hit(p, elsewhere, 1) && elsewhere.getHealth() == elsewhere.getMaxHealth(),
                    "a target in another level (its player changed dimension) takes nothing");

            ItemStack sword = new ItemStack(Weapons.get(SetId.IMPERIAL, WeaponKind.SWORD).get());
            BuildTestKit.hold(p, sword);
            weak.setHealth(1);
            h.assertTrue(SideHits.hit(p, weak, 5) && weak.isDeadOrDying(), "a side hit kills the weak zombie");
            CoreTests.eq(h, Resonance.worth(weak), Stages.resonance(p.getMainHandItem()), "the kill resonates the held weapon");
        } finally {
            z.discard();
            other.discard();
            weak.discard();
            if (elsewhere != null) elsewhere.discard();
            CoreTests.removePlayers(h, gone);
            CoreTests.cleanUp(h, boss, p);
        }
        h.succeed();
    }

    /**
     * Decisions G.1 and G.2: the caps' arithmetic (+30 % on a boss, the sum as it is otherwise, never below x1; 5 % lifesteal
     * of a boss's damage), and their place: a player without a build hits at x1 in bossHit (C1's pins stay) and anywhere
     * else; a boss is AbilityTargets', and the First Ascendant's realm seals are capped as bosses; no build pushes back a
     * push; a FakePlayer has no build.
     */
    @GameTest(template = CoreTests.FLOOR, batch = HITS)
    public static void theBossFactorKeepsUnderItsCaps(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 4.5));
        SentinelConstruct boss = Empire.SENTINEL.get().create(h.getLevel());
        RealmSeal seal = Ascendant.REALM_SEAL.get().create(h.getLevel());
        Zombie z = zombie(h, new BlockPos(6, 2, 4));
        try {
            CoreTests.eq(h, 0.30f, Build.BOSS_PERCENT_CAP, "+30 % against a boss");
            CoreTests.eq(h, 0.05f, Build.BOSS_LIFESTEAL_CAP, "5 % lifesteal against a boss");
            GearScoreTests.near(h, 1.30, Build.capped(0.45f, true), 1e-6, "on a boss the sum stops at +30 %");
            GearScoreTests.near(h, 1.45, Build.capped(0.45f, false), 1e-6, "elsewhere it is as it is");
            GearScoreTests.near(h, 1.10, Build.capped(0.10f, true), 1e-6, "under the cap, as it is");
            GearScoreTests.near(h, 0.5, Build.lifestealHeal(0.09f, 10, true), 1e-6, "lifesteal on a boss: at most 5 % of 10");
            GearScoreTests.near(h, 0.9, Build.lifestealHeal(0.09f, 10, false), 1e-6, "elsewhere all 9 %");
            GearScoreTests.near(h, 0.3, Build.lifestealHeal(0.03f, 10, true), 1e-6, "under the cap, as it is");
            GearScoreTests.near(h, 1, Build.capped(-0.2f, false), 1e-9, "a sum below 0 never makes a hit weaker than without a build");
            GearScoreTests.near(h, 1, Build.capped(-0.2f, true), 1e-9, "on a boss neither");
            GearScoreTests.near(h, 0, Build.lifestealHeal(0.09f, -1, true), 1e-9, "never from nothing");
            DamageSource hit = p.damageSources().playerAttack(p);
            GearScoreTests.near(h, 1, Build.bossFactor(boss, hit), 1e-9, "no build: x1 on a boss");
            GearScoreTests.near(h, 1, Build.bossFactor(z, hit), 1e-9, "and on a zombie");
            GearScoreTests.near(h, 1, BossCounters.bossHit(boss, hit), 1e-9, "bossHit with an empty hand and no build: x1, as before");
            GearScoreTests.near(h, 0, Build.percent(p, z, hit), 1e-9, "no build, no sum");
            // A side hit and magic are asked for no sum (the melee gate; it bites once a part has a percentage: the sword's Edge).
            GearScoreTests.near(h, 0, Build.percent(p, z, SideHits.source(p)), 1e-9, "a side hit is asked for no sum");
            GearScoreTests.near(h, 0, Build.percent(p, z, p.damageSources().indirectMagic(p, p)), 1e-9, "nor is magic");
            h.assertTrue(Build.hitOf(p, boss, hit).boss() && !Build.hitOf(p, z, hit).boss(), "a boss is AbilityTargets' boss");
            // The First Ascendant's realm seals: a skill check of three capped hits each, so a build's sum meets the boss caps.
            h.assertTrue(Build.capsAsBoss(seal) && !AbilityTargets.boss(seal), "a realm seal is capped as a boss, though it is none to the abilities");
            h.assertTrue(Build.hitOf(p, seal, hit).boss(), "a hit on it carries the boss caps");
            GearScoreTests.near(h, 1.30, Build.capped(0.45f, Build.capsAsBoss(seal)), 1e-6, "a build above +30 % hits a seal at x1.30 of a perk-free hit");
            GearScoreTests.near(h, 1, Build.bossFactor(seal, hit), 1e-9, "and without a build at x1");
            GearScoreTests.near(h, 1, Build.pushFactor(p), 1e-9, "no build, no change to a push");
            GearScoreTests.near(h, 1, Build.pushFactor(z), 1e-9, "a zombie has none");
            GearScoreTests.near(h, 1, Build.clampPushFactor(2), 1e-9, "a part's factor of 2: a boss's push as it is, never stronger");
            GearScoreTests.near(h, Build.PUSH_FACTOR_FLOOR, Build.clampPushFactor(0.3), 1e-9, "a product under the floor: half");
            GearScoreTests.near(h, 0.75, Build.clampPushFactor(0.75), 1e-9, "one in between: as it is");
            h.assertTrue(Build.player(FakePlayerFactory.getMinecraft(h.getLevel())) == null && Build.player(p) == p && Build.player(z) == null,
                    "a FakePlayer and a zombie have no build");
        } finally {
            boss.discard();
            seal.discard();
            z.discard();
            CoreTests.removePlayers(h, p);
        }
        h.succeed();
    }

    /** A zombie that stands still. */
    private static Zombie zombie(GameTestHelper h, BlockPos rel) {
        Zombie z = h.spawn(EntityType.ZOMBIE, rel);
        z.setNoAi(true);
        return z;
    }
}

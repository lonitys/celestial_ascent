package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.armor.ArmorSets;
import com.celestialascent.armor.PlayerFx;
import com.celestialascent.armor.SetId;
import com.celestialascent.ascendant.Ascendant;
import com.celestialascent.ascendant.finale.RealmSeal;
import com.celestialascent.core.Fx2;
import com.celestialascent.empire.Empire;
import com.celestialascent.empire.SentinelConstruct;
import com.celestialascent.evolution.build.Build;
import com.celestialascent.evolution.build.Parts;
import com.celestialascent.evolution.build.SideHits;
import com.celestialascent.evolution.perk.BleedingEffect;
import com.celestialascent.evolution.perk.PerkId;
import com.celestialascent.evolution.perk.PerkKind;
import com.celestialascent.evolution.perk.PerkOption;
import com.celestialascent.evolution.perk.PerkValues;
import com.celestialascent.evolution.perk.SwordPerks;
import com.celestialascent.weapons.CelestialWeapon;
import com.celestialascent.weapons.WeaponKind;
import com.celestialascent.weapons.Weapons;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;

/**
 * The sword's perks (spec §3.2; decisions E "Sword", C.4, C.5, C.8, B.11, G.1, G.4): Edge, Flow, Keen Edge, Bleed,
 * Execution, Scythe, Star Blade, Soul Harvest, each on its own, held in the main hand at the stage that reached it.
 * Husks stand in for monsters: the sun does not burn them, and their armour is taken off so a hit's damage reads as dealt.
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class SwordPerkTests {
    private SwordPerkTests() {}

    static final String SWORD = "c2_sword";
    /** The Bleed test's own batch: it spawns a boss, whose participants would be every other test's players nearby. */
    static final String SWORD_BOSS = "c2_sword_boss";

    /**
     * Edge: +5 % on every melee hit of the sword (a bare hit too: the bench's), inside the +30 % against a boss; a real hit
     * on a bare husk takes 5 % more. The dispatch asks a share only of melee hits: a side hit, the player's arrow and magic get
     * x1, and a side hit on a bare husk takes its amount alone. A sword without it and a pending pick add nothing. Every
     * sword perk acts through its kind's hooks or through the table's item modifier.
     */
    @GameTest(template = CoreTests.FLOOR, batch = SWORD)
    public static void edgeAddsFivePercentToMeleeHits(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 1, 4.5));
        Husk husk = bare(h, new Vec3(6.5, 1, 4.5)), sided = bare(h, new Vec3(6.5, 1, 6.5));
        SentinelConstruct boss = Empire.SENTINEL.get().create(h.getLevel());
        Arrow arrow = EntityType.ARROW.create(h.getLevel());
        try {
            for (PerkId id : PerkId.of(PerkKind.SWORD)) {
                h.assertTrue(Parts.hasBehaviour(id) || id.itemModifier() != null, "the sword's " + id + " acts");
            }
            DamageSource hit = p.damageSources().playerAttack(p);
            BuildTestKit.hold(p, BuildTestKit.piece(sword(), 2, PerkId.EDGE));
            GearScoreTests.near(h, PerkValues.EDGE, Build.percent(p, husk, hit), 1e-6, "+5 % on a melee hit");
            GearScoreTests.near(h, 1 + PerkValues.EDGE, Build.bossFactor(boss, hit), 1e-6, "on a boss, inside the +30 %");
            GearScoreTests.near(h, 1, Build.bossFactor(boss, SideHits.source(p)), 1e-9, "a side hit: x1");
            GearScoreTests.near(h, 1, Build.bossFactor(boss, p.damageSources().arrow(arrow, p)), 1e-9, "the player's arrow: x1");
            GearScoreTests.near(h, 0, Build.percent(p, husk, p.damageSources().arrow(arrow, p)), 1e-9, "no share on an arrow");
            GearScoreTests.near(h, 0, Build.percent(p, husk, p.damageSources().indirectMagic(p, p)), 1e-9, "none on magic");
            float before = husk.getHealth();
            BuildTestKit.meleeHit(p, husk, 10);
            GearScoreTests.near(h, 10 * (1 + PerkValues.EDGE), before - husk.getHealth(), 1e-4, "a real hit: 10 x 1.05");
            SideHits.hit(p, sided, 2);
            GearScoreTests.near(h, 18, sided.getHealth(), 1e-4, "a side hit on a bare husk: its 2 alone");
            BuildTestKit.hold(p, BuildTestKit.at(sword(), 2));
            GearScoreTests.near(h, 0, Build.percent(p, husk, hit), 1e-9, "a sword without it");
            BuildTestKit.hold(p, BuildTestKit.perks(BuildTestKit.at(sword(), 1), PerkOption.A));
            GearScoreTests.near(h, 0, Build.percent(p, husk, hit), 1e-9, "a pending pick acts not");
        } finally {
            husk.discard();
            sided.discard();
            boss.discard();
            arrow.discard();
            CoreTests.removePlayers(h, p);
        }
        h.succeed();
    }

    /** Flow: the table's +5 % attack speed (of the total) as the sword's main-hand modifier; in the off hand nothing. */
    @GameTest(template = CoreTests.FLOOR, batch = SWORD)
    public static void flowSpeedsTheSwordInTheMainHand(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 1, 4.5));
        try {
            ItemStack plain = BuildTestKit.at(sword(), 2), flow = BuildTestKit.piece(sword(), 2, PerkId.FLOW);
            BuildTestKit.hold(p, plain);
            BuildTestKit.apply(p);
            double base = p.getAttributeValue(Attributes.ATTACK_SPEED);
            BuildTestKit.hold(p, flow);
            BuildTestKit.apply(p);
            GearScoreTests.near(h, base * (1 + PerkValues.FLOW), p.getAttributeValue(Attributes.ATTACK_SPEED), 1e-6,
                    "+5 % of the total attack speed");
            List<AttributeModifier> mods = new ArrayList<>();
            flow.forEachModifier(EquipmentSlot.MAINHAND, (attr, m) -> {
                if (m.id().equals(Build.modifierId("flow_speed"))) mods.add(m);
            });
            h.assertTrue(mods.size() == 1 && mods.get(0).operation() == AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL,
                    "one main-hand modifier of the total: " + mods);
            BuildTestKit.hold(p, plain);
            p.setItemSlot(EquipmentSlot.OFFHAND, flow);
            BuildTestKit.apply(p);
            GearScoreTests.near(h, base, p.getAttributeValue(Attributes.ATTACK_SPEED), 1e-6, "in the off hand: nothing");
        } finally {
            CoreTests.removePlayers(h, p);
        }
        h.succeed();
    }

    /**
     * Keen Edge (decision C.5): +15 % on a hit whose final crit marked its target, nothing without one, nothing on another
     * target of the tick; the crit's hit takes 15 % more; on a boss inside the +30 %.
     */
    @GameTest(template = CoreTests.FLOOR, batch = SWORD)
    public static void keenEdgeAddsToCriticalHits(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 1, 4.5));
        Husk a = bare(h, new Vec3(6.5, 1, 4.5)), b = bare(h, new Vec3(6.5, 1, 6.5));
        SentinelConstruct boss = Empire.SENTINEL.get().create(h.getLevel());
        try {
            BuildTestKit.hold(p, BuildTestKit.piece(sword(), 3, PerkId.KEEN_EDGE));
            DamageSource hit = p.damageSources().playerAttack(p);
            GearScoreTests.near(h, 0, Build.percent(p, a, hit), 1e-9, "no crit: nothing");
            BuildTestKit.crit(p, a);
            GearScoreTests.near(h, PerkValues.KEEN_EDGE, Build.percent(p, a, hit), 1e-6, "a final crit: +15 %");
            GearScoreTests.near(h, 0, Build.percent(p, b, hit), 1e-9, "another target of the tick has no crit of its own");
            float before = a.getHealth();
            BuildTestKit.meleeHit(p, a, 10);
            GearScoreTests.near(h, 10 * (1 + PerkValues.KEEN_EDGE), before - a.getHealth(), 1e-4, "the crit's hit takes 15 % more");
            BuildTestKit.crit(p, boss);
            GearScoreTests.near(h, 1 + PerkValues.KEEN_EDGE, Build.bossFactor(boss, hit), 1e-6, "a crit on a boss, inside the +30 %");
        } finally {
            a.discard();
            b.discard();
            boss.discard();
            CoreTests.removePlayers(h, p);
        }
        h.succeed();
    }

    /**
     * Bleed (decisions E, C.8, B.11, G.4): a main-target hit wounds its target with Bleeding, its player kept; it bleeds 1
     * a second as that player's side hit, at the wound's first tick and then every second, 3 times in its 3 s; a
     * main-target hit while it bleeds makes it last 3 s again and keeps the rhythm (no extra bleed at the new hit); the
     * bleeds leave the real hit's last hurt as it was; a sweep victim does not bleed, nor does a main target whose
     * absorption took the hit whole (no health taken, no wound); a boss bleeds too, through its hurt. The wound belongs to
     * its Bleeding: a target that refuses effects (a realm seal) keeps none, and once the bleeding ran out a Bleeding with
     * no attacker (as a command gives it) bleeds as no player; a wound taken off with its Bleeding (milk, /effect clear)
     * goes with it.
     * Timed by the husk's own ticks: the steps start once the husk and the boss tick. The cleanup runs however the test
     * ends (TrialTestKit.afterTest), a timeout too.
     */
    @GameTest(template = CoreTests.FLOOR, batch = SWORD_BOSS, timeoutTicks = 300)
    public static void bleedWoundsTheMainTarget(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 1, 4.5));
        Husk wounded = bare(h, new Vec3(6.5, 1, 4.5)), sweep = bare(h, new Vec3(6.5, 1, 6.5)), guarded = bare(h, new Vec3(2.5, 1, 6.5));
        guarded.getAttribute(Attributes.MAX_ABSORPTION).setBaseValue(20);
        guarded.setAbsorptionAmount(20);
        SentinelConstruct boss = h.spawn(Empire.SENTINEL.get(), new BlockPos(12, 1, 12));
        boss.setNoAi(true);
        boss.skipIntro();
        BuildTestKit.hold(p, BuildTestKit.piece(sword(), 3, PerkId.BLEED));
        RealmSeal seal = Ascendant.REALM_SEAL.get().create(h.getLevel()); // takes no effect; never added to the level
        BleedingEffect.bleed(seal, p);
        h.assertFalse(seal.hasEffect(BleedingEffect.BLEEDING) || BleedingEffect.wounded(seal), "a target that refuses effects keeps no wound");
        float[] bossShare = {0};
        TrialTestKit.afterTest(h, () -> { // passed, failed or timed out
            wounded.discard();
            sweep.discard();
            guarded.discard();
            CoreTests.cleanUp(h, boss, p);
        });
        h.startSequence()
                .thenWaitUntil(() -> h.assertTrue(wounded.tickCount > 1 && boss.tickCount > 1, "the husk and the boss tick"))
                .thenExecute(() -> {
                    BuildTestKit.meleeHit(p, boss, 4); // no swing this tick yet: the boss is a main target
                    bossShare[0] = boss.getHealth() / boss.getMaxHealth();
                    BuildTestKit.swing(p, wounded);
                    BuildTestKit.meleeHit(p, wounded, 4);
                    BuildTestKit.meleeHit(p, sweep, 4); // the swing's tick, another target: a sweep victim
                    h.assertTrue(wounded.hasEffect(BleedingEffect.BLEEDING), "the main target bleeds");
                    h.assertTrue(BleedingEffect.attacker(wounded) == p, "from its player");
                    h.assertFalse(sweep.hasEffect(BleedingEffect.BLEEDING), "a sweep victim does not");
                    h.assertTrue(boss.hasEffect(BleedingEffect.BLEEDING), "a boss bleeds too");
                    CoreTests.eq(h, 16f, wounded.getHealth(), "the hit's 4");
                })
                .thenExecuteAfter(30, () -> {
                    CoreTests.eq(h, 14f, wounded.getHealth(), "two bleeds in the first 1.5 s: at its first tick and a second later");
                    wounded.invulnerableTime = 0;
                    BuildTestKit.meleeHit(p, wounded, 4);
                    CoreTests.eq(h, PerkValues.BLEED_TICKS, wounded.getEffect(BleedingEffect.BLEEDING).getDuration(),
                            "a new main-target hit: 3 s again");
                    BuildTestKit.meleeHit(p, guarded, 4); // no swing this tick: a main target too
                    h.assertTrue(guarded.getHealth() == guarded.getMaxHealth() && guarded.getAbsorptionAmount() < 20,
                            "the absorption took that hit whole");
                    h.assertFalse(guarded.hasEffect(BleedingEffect.BLEEDING), "a hit that took no health leaves no wound");
                })
                .thenExecuteAfter(5, () -> CoreTests.eq(h, 10f, wounded.getHealth(), "the rhythm kept: no bleed at the new hit, the third at 2 s"))
                .thenWaitUntil(() -> h.assertFalse(wounded.hasEffect(BleedingEffect.BLEEDING) || boss.hasEffect(BleedingEffect.BLEEDING),
                        "the bleeds ran out"))
                .thenExecute(() -> {
                    CoreTests.eq(h, 7f, wounded.getHealth(), "two hits of 4 and five bleeds of 1 (3 s from the second hit)");
                    CoreTests.eq(h, 4f, wounded.lastHurt, "the bleeds left the real hit's last hurt");
                    CoreTests.eq(h, 16f, sweep.getHealth(), "the sweep victim: its hit alone");
                    h.assertTrue(boss.getHealth() / boss.getMaxHealth() < bossShare[0], "the boss lost to its bleeds");
                    h.assertFalse(BleedingEffect.wounded(wounded), "the wound ended with its Bleeding");
                    wounded.addEffect(new MobEffectInstance(BleedingEffect.BLEEDING, PerkValues.BLEED_TICKS, 0)); // as /effect gives it
                })
                .thenExecuteAfter(25, () -> {
                    h.assertTrue(BleedingEffect.attacker(wounded) == null, "a Bleeding with no attacker names none");
                    CoreTests.eq(h, 7f, wounded.getHealth(), "and bleeds as no player, never as the one before");
                    BleedingEffect.bleed(wounded, p);
                    h.assertTrue(BleedingEffect.wounded(wounded), "a new wound");
                    wounded.removeEffect(BleedingEffect.BLEEDING);
                    h.assertFalse(BleedingEffect.wounded(wounded), "Bleeding taken off (milk, /effect clear): its wound goes with it");
                })
                .thenSucceed();
    }

    /**
     * Execution (decisions E, G.1): +20 % on a melee hit of a target under 25 % of its health (strictly), +10 % against a
     * boss (inside the +30 %); a healthy target, magic and a boss at half health: nothing.
     */
    @GameTest(template = CoreTests.FLOOR, batch = SWORD)
    public static void executionFinishesWoundedTargets(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 1, 4.5));
        Husk husk = bare(h, new Vec3(6.5, 1, 4.5));
        SentinelConstruct boss = Empire.SENTINEL.get().create(h.getLevel());
        try {
            BuildTestKit.hold(p, BuildTestKit.piece(sword(), 4, PerkId.EXECUTION));
            DamageSource hit = p.damageSources().playerAttack(p);
            GearScoreTests.near(h, 0, Build.percent(p, husk, hit), 1e-9, "a healthy target: nothing");
            husk.setHealth(husk.getMaxHealth() * PerkValues.EXECUTION_BELOW);
            GearScoreTests.near(h, 0, Build.percent(p, husk, hit), 1e-9, "at 25 % exactly: nothing yet");
            husk.setHealth(husk.getMaxHealth() * 0.2f);
            GearScoreTests.near(h, PerkValues.EXECUTION, Build.percent(p, husk, hit), 1e-6, "under 25 %: +20 %");
            GearScoreTests.near(h, 0, Build.percent(p, husk, p.damageSources().indirectMagic(p, p)), 1e-9, "never on magic");
            boss.setHealth(boss.getMaxHealth() * 0.2f);
            GearScoreTests.near(h, PerkValues.EXECUTION_BOSS, Build.percent(p, boss, hit), 1e-6, "a boss under 25 %: +10 %");
            GearScoreTests.near(h, 1 + PerkValues.EXECUTION_BOSS, Build.bossFactor(boss, hit), 1e-6, "inside the +30 %");
            boss.setHealth(boss.getMaxHealth() * 0.5f);
            GearScoreTests.near(h, 0, Build.percent(p, boss, hit), 1e-9, "a boss at half health: nothing");
        } finally {
            husk.discard();
            boss.discard();
            CoreTests.removePlayers(h, p);
        }
        h.succeed();
    }

    /**
     * Scythe (decision E): the sword's sweep box grows by sqrt(1.5) in x and z (+50 % area, its height as it was); a real
     * fully charged swing on the ground sweeps a husk beside the target that vanilla's box misses; a husk behind the
     * target, inside the grown box but past the player's reach, is not swept (Player.attack's reach check still holds).
     */
    @GameTest(template = CoreTests.FLOOR, batch = SWORD)
    public static void scytheWidensTheSweepWithinReach(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 1, 3.0));
        Husk target = bare(h, new Vec3(4.5, 1, 4.5));    // 1.5 ahead of the player
        Husk side = bare(h, new Vec3(6.25, 1, 4.5));     // 1.75 beside the target, 2.30 from the player
        Husk behind = bare(h, new Vec3(4.5, 1, 6.25));   // 1.75 behind the target, 3.25 from the player: past the reach of 3
        try {
            ItemStack plain = BuildTestKit.at(sword(), 4), scythe = BuildTestKit.piece(sword(), 4, PerkId.SCYTHE);
            AABB vanilla = plain.getSweepHitBox(p, target), grown = scythe.getSweepHitBox(p, target);
            GearScoreTests.near(h, vanilla.getXsize() * Math.sqrt(1 + PerkValues.SCYTHE), grown.getXsize(), 1e-6, "x by the root of 1.5");
            GearScoreTests.near(h, vanilla.getZsize() * Math.sqrt(1 + PerkValues.SCYTHE), grown.getZsize(), 1e-6, "z by the root of 1.5");
            GearScoreTests.near(h, vanilla.getYsize(), grown.getYsize(), 1e-9, "the height as it was");
            GearScoreTests.near(h, (1 + PerkValues.SCYTHE) * vanilla.getXsize() * vanilla.getZsize(), grown.getXsize() * grown.getZsize(), 1e-6,
                    "+50 % area");
            GearScoreTests.near(h, vanilla.getCenter().x, grown.getCenter().x, 1e-9, "about the same middle");
            h.assertFalse(vanilla.intersects(side.getBoundingBox()), "vanilla's box misses the husk beside the target");
            h.assertTrue(grown.intersects(side.getBoundingBox()) && grown.intersects(behind.getBoundingBox()), "the grown box reaches both");
            BuildTestKit.hold(p, scythe);
            BuildTestKit.charge(p);
            h.assertTrue(p.onGround() && p.getAttackStrengthScale(0.5f) > Build.CHARGED_SCALE, "on the ground and fully charged, as a sweep needs");
            p.attack(target);
            h.assertTrue(target.getHealth() < target.getMaxHealth(), "the target is hit");
            h.assertTrue(side.getHealth() < side.getMaxHealth(), "the sweep reaches the husk the grown box adds");
            CoreTests.eq(h, behind.getMaxHealth(), behind.getHealth(), "one past the reach is not swept");
        } finally {
            target.discard();
            side.discard();
            behind.discard();
            CoreTests.removePlayers(h, p);
        }
        h.succeed();
    }

    /**
     * Star Blade (decisions E, C.4, C.8, B.11): main-target hits on one target are counted (bare hits too: the bench's); the
     * 4th sends a streak of light 6 blocks ahead along the player's yaw that strikes every monster whose feet stand in the
     * 1.5-block lane for half the sword's own damage, as a side hit (its hurt cooldown left as it was), never the target
     * struck, nothing beside the lane or past its end. An ability's playerAttack hit is no main-target hit (its
     * Build.abilityHits wrap): after three hits the Imperial blink's shockwave (set stage III) strikes the target but brings
     * no wave; the next real hit does. Two players, each with its own husks, far from the other's (the shockwave reaches 3).
     */
    @GameTest(template = CoreTests.FLOOR, batch = SWORD)
    public static void starBladeSendsAWaveEveryFourthHit(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(2.5, 1, 1.5));
        ServerPlayer q = Bosses2Tests.survivalPlayer(h, new Vec3(12.5, 1, 3.5));
        p.moveTo(p.getX(), p.getY(), p.getZ(), 0, 0);   // facing +z
        q.moveTo(q.getX(), q.getY(), q.getZ(), 0, 90);  // facing +z, looking at the floor: its blink lands about a block above where
        // it stands (ImperialAbilities.blinkTarget), the husks still within its shockwave and the lane
        Husk struck = bare(h, new Vec3(2.5, 1, 3.0)), inLane = bare(h, new Vec3(2.5, 1, 5.5));
        Husk aside = bare(h, new Vec3(5.0, 1, 4.0)), beyond = bare(h, new Vec3(2.5, 1, 9.0));
        Husk qStruck = bare(h, new Vec3(12.5, 1, 5.0)), qLane = bare(h, new Vec3(12.5, 1, 7.5));
        try {
            float wave = PerkValues.STAR_BLADE * CelestialWeapon.damage(BuildTestKit.piece(sword(), 5, PerkId.STAR_BLADE));
            GearScoreTests.near(h, 8, wave, 1e-6, "half the Imperial sword's 16 at stage V");
            // CelestialWeapon.damage is the item's own attack damage (its main-hand base modifier plus the player's 1), for
            // every set, melee kind and stage: no enchantment, set bonus or effect on these stacks. A bow or crossbow has no
            // attack damage (RangedItemTests).
            for (SetId set : SetId.values()) for (WeaponKind kind : WeaponKind.values()) for (int stage = 1; stage <= 5; stage++) {
                if (kind.ranged()) continue;
                ItemStack s = BuildTestKit.at(Weapons.get(set, kind).get(), stage);
                double[] base = {Double.NaN};
                s.forEachModifier(EquipmentSlot.MAINHAND, (attr, m) -> {
                    if (attr.value() == Attributes.ATTACK_DAMAGE.value() && m.id().equals(Item.BASE_ATTACK_DAMAGE_ID)) base[0] = m.amount();
                });
                GearScoreTests.near(h, 1 + base[0], CelestialWeapon.damage(s), 1e-6, set + " " + kind + " at stage " + stage
                        + ": CelestialWeapon.damage is the item's own attack damage");
            }
            BuildTestKit.hold(p, BuildTestKit.piece(sword(), 5, PerkId.STAR_BLADE));
            threeHits(p, struck);
            CoreTests.eq(h, 20f, inLane.getHealth(), "three hits: no wave yet");
            CoreTests.eq(h, 0L, streaks(p), "and no streak");
            struck.invulnerableTime = 0;
            BuildTestKit.meleeHit(p, struck, 1);
            GearScoreTests.near(h, 20 - wave, inLane.getHealth(), 1e-4, "the 4th hit: the wave strikes the husk in the lane");
            CoreTests.eq(h, 0, inLane.invulnerableTime, "a side hit: that husk's hurt cooldown as it was");
            CoreTests.eq(h, 16f, struck.getHealth(), "never the target struck: its four hits alone");
            CoreTests.eq(h, 20f, aside.getHealth(), "a husk beside the lane: untouched");
            CoreTests.eq(h, 20f, beyond.getHealth(), "a husk past the lane's 6 blocks: untouched");
            CoreTests.eq(h, 1L, streaks(p), "one streak of light");
            // The sword out of the main hand forgets the count (its unequip): the first tick records the hand, the second
            // sees it empty. Three hits before, one after: no wave.
            threeHits(p, struck);
            p.doTick();
            p.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
            p.doTick();
            BuildTestKit.hold(p, BuildTestKit.piece(sword(), 5, PerkId.STAR_BLADE));
            struck.invulnerableTime = 0;
            BuildTestKit.meleeHit(p, struck, 1);
            GearScoreTests.near(h, 20 - wave, inLane.getHealth(), 1e-4, "three hits, the sword away and back, one hit: no wave");
            CoreTests.eq(h, 1L, streaks(p), "and no second streak");

            ImperialStageTests.wearImperial(q, 3);
            BuildTestKit.hold(q, BuildTestKit.piece(sword(), 5, PerkId.STAR_BLADE));
            threeHits(q, qStruck);
            float before = qStruck.getHealth();
            ArmorSets.onKey(q, 0); // H: the blink, its stage III shockwave
            h.assertTrue(qStruck.getHealth() < before, "the blink's shockwave struck the husk");
            CoreTests.eq(h, 20f, qLane.getHealth(), "the blink's shockwave is no main-target hit: no wave yet");
            qStruck.invulnerableTime = 0;
            BuildTestKit.meleeHit(q, qStruck, 1);
            GearScoreTests.near(h, 20 - wave, qLane.getHealth(), 1e-4, "after the shockwave the next real hit is the 4th: the wave");
        } finally {
            for (Husk k : List.of(struck, inLane, aside, beyond, qStruck, qLane)) k.discard();
            CoreTests.removePlayers(h, p, q);
        }
        h.succeed();
    }

    /** Soul Harvest: a kill by the sword's player heals 4; a death the player did not deal, and a pending pick, heal nothing. */
    @GameTest(template = CoreTests.FLOOR, batch = SWORD)
    public static void soulHarvestHealsOnAKill(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 1, 4.5));
        Husk a = bare(h, new Vec3(6.5, 1, 4.5)), b = bare(h, new Vec3(6.5, 1, 6.5)), c = bare(h, new Vec3(2.5, 1, 4.5));
        try {
            BuildTestKit.hold(p, BuildTestKit.piece(sword(), 5, PerkId.SOUL_HARVEST));
            p.setHealth(10);
            BuildTestKit.meleeHit(p, a, 1000);
            h.assertTrue(a.isDeadOrDying(), "the husk is killed");
            CoreTests.eq(h, 10 + PerkValues.SOUL_HARVEST, p.getHealth(), "a kill heals 4");
            b.hurt(h.getLevel().damageSources().magic(), 1000);
            CoreTests.eq(h, 10 + PerkValues.SOUL_HARVEST, p.getHealth(), "a death the player did not deal: nothing");
            BuildTestKit.hold(p, BuildTestKit.perks(BuildTestKit.at(sword(), 4), PerkOption.NONE, PerkOption.NONE, PerkOption.NONE, PerkOption.B));
            BuildTestKit.meleeHit(p, c, 1000);
            CoreTests.eq(h, 10 + PerkValues.SOUL_HARVEST, p.getHealth(), "a pending pick: nothing");
        } finally {
            a.discard();
            b.discard();
            c.discard();
            CoreTests.removePlayers(h, p);
        }
        h.succeed();
    }

    /** The Imperial sword (Ender Strike on right click only: no ability of its own touches these hits). */
    private static Item sword() {
        return Weapons.get(SetId.IMPERIAL, WeaponKind.SWORD).get();
    }

    /** A husk that stands still (the sun does not burn it), its armour taken off: a hit's damage is what it loses. */
    private static Husk bare(GameTestHelper h, Vec3 rel) {
        Husk k = h.spawn(EntityType.HUSK, rel);
        k.setNoAi(true);
        k.getAttribute(Attributes.ARMOR).setBaseValue(0);
        return k;
    }

    /** Three bare main-target hits of 1 on {@code target} (its hurt cooldown cleared before each). */
    private static void threeHits(ServerPlayer p, Husk target) {
        for (int i = 1; i <= 3; i++) {
            target.invulnerableTime = 0;
            BuildTestKit.meleeHit(p, target, 1);
        }
    }

    /** Star Blade's streaks the player sent: their blue bands (light tubes of the streak's colour; each has a white core too). */
    private static long streaks(ServerPlayer p) {
        return PlayerFx.sentBy(p).stream().filter(s -> s.spec().kind() == Fx2.Kind.TUBE && s.spec().material() == Fx2.Material.LIGHT
                && s.spec().color() == SwordPerks.STAR_BLADE_COLOR).count();
    }
}

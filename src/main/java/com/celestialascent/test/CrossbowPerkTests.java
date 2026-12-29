package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.armor.PlayerFx;
import com.celestialascent.armor.SetId;
import com.celestialascent.ascendant.Ascendant;
import com.celestialascent.ascendant.finale.RealmSeal;
import com.celestialascent.core.Fx2;
import com.celestialascent.empire.Empire;
import com.celestialascent.empire.SentinelConstruct;
import com.celestialascent.evolution.perk.PerkId;
import com.celestialascent.evolution.perk.Perks;
import com.celestialascent.weapons.WeaponAbilities;
import com.celestialascent.weapons.WeaponKind;
import com.celestialascent.weapons.ranged.RangedValues;
import com.celestialascent.weapons.ranged.Shot;
import com.celestialascent.weapons.ranged.ShotDamage;
import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.entity.monster.Slime;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.PlayerTeam;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** The crossbow's eight perks on real loads and shots, with what each leaves alone. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class CrossbowPerkTests {
    private CrossbowPerkTests() {}

    private static final Logger LOG = LogUtils.getLogger();
    private static final String CROSSBOW = "d1_crossbow", BOSS = "d1_crossbow_boss";
    private static final Vec3 AT = new Vec3(7.5, 2, 7.5), FLIES = new Vec3(0, 0, 3);

    /** A Titan crossbow at the stage without an element, so without an ability of its own, with these perks. */
    private static ItemStack at(int stage, PerkId... perks) {
        ItemStack s = ShotTests.weapon(SetId.TITAN, WeaponKind.CROSSBOW, stage);
        for (PerkId id : perks) Perks.set(s, id.stage, id.option);
        return s;
    }

    private static ItemStack crossbow(PerkId... perks) {
        return at(5, perks);
    }

    /** What a bolt of {@link #crossbow} deals without a perk. */
    private static float plain() {
        return RangedValues.damage(SetId.TITAN, WeaponKind.CROSSBOW, 5);
    }

    private static List<AbstractArrow> shoot(GameTestHelper h, ServerPlayer p, ItemStack s, InteractionHand hand) {
        return ShotTestKit.shoot(h, p, s, hand, ShotTestKit.fullTicks(p, s), new ItemStack(Items.ARROW));
    }

    private static AbstractArrow shoot(GameTestHelper h, ServerPlayer p, ItemStack s) {
        return ShotTestKit.shoot(h, p, s);
    }

    private static AbstractArrow offHand(GameTestHelper h, ServerPlayer p, ItemStack s) {
        AbstractArrow a = shoot(h, p, s, InteractionHand.OFF_HAND).get(0);
        p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        return a;
    }

    private static float lost(LivingEntity e) {
        return e.getMaxHealth() - e.getHealth();
    }

    // ------------------------------------------------------------------ II: Heavy Bolt, Quick Crank

    /** Heavy Bolt: +5 % on every bolt, whatever its shooter holds when it lands; none from the off hand. */
    @GameTest(template = CoreTests.FLOOR, batch = CROSSBOW)
    public static void heavyBoltOnEveryBolt(GameTestHelper h) {
        ServerPlayer p = ShotTestKit.archer(h);
        LivingEntity target = ShotTestKit.dummy(h, AT);
        try {
            List<AbstractArrow> three = shoot(h, p, ShotTestKit.enchant(h, crossbow(PerkId.HEAVY_BOLT), Enchantments.MULTISHOT, 1), InteractionHand.MAIN_HAND);
            CoreTests.eq(h, 3, three.size(), "Multishot's bolts");
            BuildTestKit.hold(p, new ItemStack(Items.STICK));
            for (AbstractArrow a : three) GearScoreTests.near(h, 1.05 * plain(), ShotTestKit.damage(a, target), 1e-3, "each: +5 %");
            BuildTestKit.hold(p, crossbow(PerkId.HEAVY_BOLT));
            GearScoreTests.near(h, plain(), ShotTestKit.damage(offHand(h, p, crossbow(PerkId.HEAVY_BOLT)), target), 1e-3, "from the off hand: none");
        } finally {
            target.discard();
            ShotTestKit.done(h, p);
        }
        h.succeed();
    }

    /** The ticks the game takes the crossbow to load in the main hand, which is where it is loaded for real: a tick less leaves it empty. */
    private static int loads(GameTestHelper h, ServerPlayer p, ItemStack s) {
        BuildTestKit.hold(p, s);
        BuildTestKit.apply(p);
        p.getInventory().setItem(9, new ItemStack(Items.ARROW, 64));
        int ticks = CrossbowItem.getChargeDuration(s, p);
        CoreTests.eq(h, List.of(ticks, ticks + 3), List.of(RangedValues.loadTicks(s, p), s.getUseDuration(p)), "the server, the picture and the use agree");
        for (int held = ticks - 1; held <= ticks; held++) {
            s.use(h.getLevel(), p, InteractionHand.MAIN_HAND);
            for (int i = 0; i < held; i++) p.doTick();
            CoreTests.eq(h, held, p.getTicksUsingItem(), "ticks of loading");
            p.releaseUsingItem();
            CoreTests.eq(h, held == ticks, CrossbowItem.isCharged(s), "loaded after " + held + " of " + ticks + " ticks");
        }
        return ticks;
    }

    /**
     * Quick Crank: 5 % off the load after Quick Charge and the attack speed, rounded, at least a tick; for its own crossbow in
     * the main hand alone, from the stage that brings it. The shortest load there is, Quick Charge III in Ascendant armour,
     * stays longer than the gap between two bolts. The gear score does not count it.
     */
    @GameTest(template = CoreTests.FLOOR, batch = CROSSBOW)
    public static void quickCrankLoadsFaster(GameTestHelper h) {
        ServerPlayer p = ShotTestKit.archer(h);
        LivingEntity target = ShotTestKit.dummy(h, AT);
        try {
            CoreTests.eq(h, 30, loads(h, p, at(1, PerkId.QUICK_CRANK)), "its stage not reached");
            ItemStack off = crossbow(PerkId.QUICK_CRANK);
            BuildTestKit.hold(p, crossbow(PerkId.QUICK_CRANK));
            p.setItemInHand(InteractionHand.OFF_HAND, off);
            BuildTestKit.apply(p);
            CoreTests.eq(h, List.of(28, 30), List.of(CrossbowItem.getChargeDuration(p.getMainHandItem(), p), CrossbowItem.getChargeDuration(off, p)), "main hand, off hand");
            p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
            int[][] ticks = {{30, 28}, {27, 26}, {25, 24}, {22, 21}, {24, 23}, {18, 17}};
            for (int i = 0; i < 6; i++) {
                if (i == 4) ShotTests.ascend(p);
                int charge = i < 4 ? i : i == 5 ? 3 : 0;
                for (int crank = 0; crank < 2; crank++) {
                    ItemStack s = crank == 0 ? crossbow(PerkId.HEAVY_BOLT) : crossbow(PerkId.QUICK_CRANK);
                    if (charge > 0) ShotTestKit.enchant(h, s, Enchantments.QUICK_CHARGE, charge);
                    CoreTests.eq(h, ticks[i][crank], loads(h, p, s), "Quick Charge " + charge + (i < 4 ? "" : " in Ascendant armour") + (crank == 0 ? "" : ", Quick Crank"));
                    if (i < 4) CoreTests.eq(h, ticks[i][crank], RangedValues.loadTicks(s, null), "without a shooter");
                    GearScoreTests.near(h, ShotDamage.perSecond(p, crossbow(), target, id -> true),
                            ShotDamage.perSecond(p, crank == 0 ? crossbow() : crossbow(PerkId.QUICK_CRANK), target, id -> true), 1e-9, "the gear score");
                }
            }
            h.assertTrue(ticks[5][1] > RangedValues.BOLT_GAP, "the shortest load is longer than the gap");
        } finally {
            target.discard();
            ShotTestKit.done(h, p);
        }
        h.succeed();
    }

    // ------------------------------------------------------------------ III: Armor Piercer, Nail Bolt

    /** Armor Piercer: every bolt ignores 10 % of what the target's armour takes; at a boss it is +10 % in the sum instead. */
    @GameTest(template = CoreTests.FLOOR, batch = BOSS)
    public static void armorPiercerAsTheCleaver(GameTestHelper h) {
        ServerPlayer p = ShotTestKit.archer(h);
        LivingEntity target = ShotTestKit.dummy(h, AT);
        SentinelConstruct boss = boss(h, new BlockPos(10, 2, 9));
        float[] took = new float[2];
        try {
            target.getAttribute(Attributes.ARMOR).setBaseValue(20);
            target.getAttribute(Attributes.ARMOR_TOUGHNESS).setBaseValue(8);
            for (int i = 0; i < 2; i++) {
                ItemStack s = i == 0 ? crossbow() : crossbow(PerkId.ARMOR_PIERCER);
                AbstractArrow[] a = {shoot(h, p, s), shoot(h, p, s)};
                float dealt = ShotTestKit.damage(a[0], target);
                if (i == 1) GearScoreTests.near(h, plain() - 0.9 * (plain() - took[0]), dealt, 1e-3, "10 % of the armour's share ignored");
                took[0] = dealt;
                dealt = struck(a[1], boss);
                if (i == 1) GearScoreTests.near(h, 1.10, dealt / took[1], 2e-3, "a boss: +10 %");
                took[1] = dealt;
            }
        } finally {
            target.discard();
            ShotTestKit.arrows(h, p).forEach(Entity::discard);
            CoreTests.cleanUp(h, boss, p);
        }
        h.succeed();
    }

    /** A boss without armour and with so much health that no bolt meets its 8 % cap. */
    private static SentinelConstruct boss(GameTestHelper h, BlockPos at) {
        SentinelConstruct boss = h.spawn(Empire.SENTINEL.get(), at);
        boss.setNoAi(true);
        boss.skipIntro();
        boss.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1024);
        boss.getAttribute(Attributes.ARMOR).setBaseValue(0);
        boss.getAttribute(Attributes.ARMOR_TOUGHNESS).setBaseValue(0);
        return boss;
    }

    /** What the boss loses to the bolt. */
    private static float struck(AbstractArrow a, SentinelConstruct boss) {
        boss.setHealth(1000);
        boss.invulnerableTime = 0;
        ShotTestKit.hit(a, boss, FLIES);
        return 1000 - boss.getHealth();
    }

    private static boolean slowed(LivingEntity e) {
        MobEffectInstance slow = e.getEffect(MobEffects.MOVEMENT_SLOWDOWN);
        return slow != null && slow.getAmplifier() == 6 && slow.getDuration() == 20;
    }

    /** Whether a jump lifts it off the ground now. */
    private static boolean jumps(LivingEntity e) {
        e.setDeltaMovement(Vec3.ZERO);
        e.jumpFromGround();
        boolean up = e.getDeltaMovement().y > 0;
        e.setDeltaMovement(Vec3.ZERO);
        return up;
    }

    /**
     * Nail Bolt: a monster hit by a shot's main bolt has Slowness VII and cannot jump for 20 ticks, a slime neither; whatever
     * its shooter holds when it lands. The same one is nailed again only 100 ticks later, whoever shoots.
     */
    @GameTest(template = CoreTests.FLOOR, batch = CROSSBOW, timeoutTicks = 160)
    public static void nailBoltHoldsAMonster(GameTestHelper h) {
        ServerPlayer p = ShotTestKit.archer(h), other = ShotTestKit.archer(h);
        LivingEntity target = ShotTestKit.dummy(h, AT);
        Slime slime = ShotTestKit.dummy(h.spawnWithNoFreeWill(EntityType.SLIME, new Vec3(3.5, 2, 9.5)));
        h.assertTrue(jumps(target) && jumps(slime), "they can jump");
        ItemStack s = crossbow(PerkId.NAIL_BOLT);
        AbstractArrow at = shoot(h, p, s), again = shoot(h, p, s);
        BuildTestKit.hold(p, new ItemStack(Items.STICK));
        int fx = PlayerFx.sentBy(p).size();
        for (LivingEntity e : List.of(target, slime)) {
            e.setOnGround(e == target);
            ShotTestKit.damage(e == target ? at : again, e);
            h.assertTrue(slowed(e) && e.getAttributeValue(Attributes.MOVEMENT_SPEED) == 0, "Slowness VII for a second: no step");
            h.assertFalse(jumps(e), "nor a jump: " + e.getType());
        }
        List<PlayerFx.Sent> spots = PlayerFx.sentBy(p).subList(fx, PlayerFx.sentBy(p).size());
        h.assertTrue(spots.size() == 1 && spots.get(0).spec().kind() == Fx2.Kind.POOL && spots.get(0).spec().ticks() == 20 && spots.get(0).spec().from().distanceTo(target.position()) < 0.1,
                "a spot under the one that stands, for as long, none under the one in the air: " + spots);
        h.runAfterDelay(19, () -> h.assertTrue(target.hasEffect(MobEffects.MOVEMENT_SLOWDOWN) && !jumps(target), "19 ticks: still"));
        h.runAfterDelay(20, () -> h.assertTrue(!target.hasEffect(MobEffects.MOVEMENT_SLOWDOWN) && jumps(target) && jumps(slime), "20 ticks: free"));
        h.runAfterDelay(99, () -> {
            ShotTestKit.damage(shoot(h, other, s.copy()), target);
            h.assertTrue(!target.hasEffect(MobEffects.MOVEMENT_SLOWDOWN) && jumps(target), "another archer's, 99 ticks after the first: not again");
        });
        h.runAfterDelay(100, () -> {
            try {
                ShotTestKit.damage(shoot(h, other, s.copy()), target);
                h.assertTrue(slowed(target) && !jumps(target), "100 ticks: again");
            } finally {
                target.discard();
                slime.discard();
                ShotTestKit.done(h, p, other);
            }
            h.succeed();
        });
    }

    /** Nail Bolt nails no boss, realm seal, player, pet, villager or fellow, nobody pierced or hit by an extra bolt, and nobody a bolt took nothing from. */
    @GameTest(template = CoreTests.FLOOR, batch = BOSS)
    public static void nailBoltSpares(GameTestHelper h) {
        ServerPlayer p = ShotTestKit.archer(h), q = Bosses2Tests.survivalPlayer(h, new Vec3(3.5, 2, 4.5));
        SentinelConstruct boss = boss(h, new BlockPos(10, 2, 9));
        LivingEntity villager = h.spawnWithNoFreeWill(EntityType.VILLAGER, new Vec3(2.5, 2, 7.5)), target = ShotTestKit.dummy(h, AT),
                fellow = ShotTestKit.dummy(h, new Vec3(2.5, 2, 11.5)), shielded = ShotTestKit.dummy(h, new Vec3(5.5, 2, 11.5));
        Wolf pet = h.spawnWithNoFreeWill(EntityType.WOLF, new Vec3(12.5, 2, 5.5));
        pet.tame(q);
        RealmSeal seal = Ascendant.REALM_SEAL.get().create(h.getLevel());
        Vec3 to = h.absoluteVec(new Vec3(12.5, 2, 12.5));
        seal.moveTo(to.x, to.y, to.z);
        h.getLevel().addFreshEntity(seal);
        PlayerTeam team = h.getLevel().getScoreboard().addPlayerTeam("ca_nail_bolt");
        try {
            WeaponPowerTests.ready(h, q, new Vec3(3.5, 2, 4.5));
            shielded.getAttribute(Attributes.MAX_ABSORPTION).setBaseValue(1000);
            shielded.setAbsorptionAmount(1000);
            ItemStack s = crossbow(PerkId.NAIL_BOLT);
            for (LivingEntity e : List.of(boss, seal, villager, pet, shielded)) {
                AbstractArrow a = shoot(h, p, s);
                e.invulnerableTime = 0;
                ShotTestKit.hit(a, e, FLIES);
                h.assertTrue(Shot.of(a) == null || Shot.of(a).main(e), "it hit " + e.getType());
                h.assertFalse(e.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "spared: " + e.getType());
            }
            AbstractArrow a = shoot(h, p, s);
            ShotTestKit.withPvp(h, () -> ShotTestKit.hit(a, q, FLIES));
            h.assertTrue(lost(q) > 0 && !q.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "spared: a player");

            for (AbstractArrow each : shoot(h, p, ShotTestKit.enchant(h, crossbow(PerkId.NAIL_BOLT), Enchantments.MULTISHOT, 1), InteractionHand.MAIN_HAND)) {
                if (Shot.of(each).extra()) ShotTestKit.damage(each, target);
            }
            h.assertTrue(lost(target) > 0 && !target.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "an extra bolt nails nobody");
            AbstractArrow through = shoot(h, p, ShotTestKit.enchant(h, crossbow(PerkId.NAIL_BOLT), Enchantments.PIERCING, 4));
            ShotTestKit.damage(through, boss, FLIES);
            ShotTestKit.damage(through, target, FLIES);
            h.assertTrue(lost(target) > 0 && !target.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "one pierced after another is not nailed");
            ShotTestKit.damage(offHand(h, p, s), target);
            h.assertFalse(target.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "nor from the off hand");

            h.getLevel().getScoreboard().addPlayerToTeam(p.getScoreboardName(), team);
            h.getLevel().getScoreboard().addPlayerToTeam(fellow.getScoreboardName(), team);
            team.setAllowFriendlyFire(true);
            ShotTestKit.damage(shoot(h, p, s), fellow);
            h.assertFalse(fellow.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "spared: a fellow");
        } finally {
            h.getLevel().getScoreboard().removePlayerTeam(team);
            for (Entity e : List.of(villager, target, fellow, shielded, pet, seal)) e.discard();
            ShotTestKit.arrows(h, p).forEach(Entity::discard);
            CoreTests.removePlayers(h, q);
            CoreTests.cleanUp(h, boss, p);
        }
        h.succeed();
    }

    /**
     * A monster that hunts a player: the bolt that nails it does not throw it back, so it stands where it was hit for 20 ticks
     * and then walks on. A second bolt throws it as any other does, and so does a plain one.
     */
    @GameTest(template = CoreTests.FLOOR, batch = CROSSBOW, timeoutTicks = 160)
    public static void aNailedMonsterStandsStill(GameTestHelper h) {
        ServerPlayer p = ShotTestKit.archer(h);
        Husk[] hunts = {h.spawn(EntityType.HUSK, new Vec3(4.5, 2, 12.5)), h.spawn(EntityType.HUSK, new Vec3(10.5, 2, 12.5))};
        for (Husk e : hunts) {
            e.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);
            e.setHealth(1000);
            e.setTarget(p);
        }
        Vec3[][] way = new Vec3[2][25];
        h.runAfterDelay(20, () -> {
            for (int i = 0; i < 2; i++) ShotTestKit.damage(shoot(h, p, i == 0 ? crossbow() : crossbow(PerkId.NAIL_BOLT)), hunts[i], new Vec3(0, 0, 3));
        });
        for (int t = 0; t < 25; t++) {
            int at = t;
            h.runAfterDelay(20 + t, () -> {
                for (int i = 0; i < 2; i++) way[i][at] = hunts[i].position();
            });
        }
        h.runAfterDelay(45, () -> {
            try {
                for (int t = 0; t < 20; t++) {
                    double moved = way[1][t].distanceTo(way[1][0]);
                    h.assertTrue(moved < 0.25, "nailed, after " + t + " ticks: " + moved); // the step it was in the middle of
                }
                h.assertTrue(way[1][24].z < way[1][19].z - 0.1, "and then it walks on");
                h.assertTrue(way[0][5].z > way[0][0].z + 0.5 && way[0][5].y > way[0][0].y, "a plain bolt throws it");
                Vec3 stands = hunts[1].position();
                ShotTestKit.damage(shoot(h, p, crossbow(PerkId.NAIL_BOLT)), hunts[1], new Vec3(0, 0, 3));
                h.assertTrue(hunts[1].position().equals(stands) && hunts[1].getDeltaMovement().y > 0.3 && hunts[1].getDeltaMovement().z > 0, "a second one within 100 ticks too");
            } finally {
                for (Husk e : hunts) e.discard();
                ShotTestKit.done(h, p);
            }
            h.succeed();
        });
    }

    /**
     * The Tide weapon power's push comes with the hit but in no knockback event: three splitters do not push a monster with the
     * bolt that nails it, and show no wave. The next bolt, which nails no more, throws it as one without the perk does.
     */
    @GameTest(template = CoreTests.FLOOR, batch = CROSSBOW, timeoutTicks = 160)
    public static void aNailedMonsterStandsAgainstTide(GameTestHelper h) {
        ServerPlayer p = ShotTestKit.archer(h);
        Husk[] pair = {h.spawnWithNoFreeWill(EntityType.HUSK, new Vec3(4.5, 2, 4.5)), h.spawnWithNoFreeWill(EntityType.HUSK, new Vec3(10.5, 2, 4.5))}; // without the perk, with it
        ItemStack[] bows = {crossbow(), crossbow(PerkId.NAIL_BOLT)};
        Vec3[] stood = new Vec3[2];
        double[][] most = new double[2][2];
        for (int i = 0; i < 2; i++) {
            pair[i].getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);
            BuildTestKit.sockets(bows[i], "tide_titan", "tide_titan", "tide_titan");
        }
        for (int round = 0; round < 2; round++) {
            int r = round, at = 10 + 30 * r;
            h.runAfterDelay(at, () -> {
                for (int i = 0; i < 2; i++) {
                    stood[i] = h.absoluteVec(new Vec3(4.5 + 6 * i, 2, 4.5));
                    pair[i].moveTo(stood[i]);
                    pair[i].setDeltaMovement(Vec3.ZERO);
                    pair[i].setOnGround(true);
                    int fx = PlayerFx.sentBy(p).size();
                    ShotTestKit.damage(shoot(h, p, bows[i]), pair[i], FLIES);
                    boolean wave = PlayerFx.sentBy(p).stream().skip(fx).anyMatch(f -> f.spec().kind() == Fx2.Kind.WAVE);
                    CoreTests.eq(h, r == 1 || i == 0, wave, "round " + r + ", crossbow " + i + ": a wave");
                }
            });
            for (int t = 1; t <= 20; t++) h.runAfterDelay(at + t, () -> {
                for (int i = 0; i < 2; i++) most[r][i] = Math.max(most[r][i], pair[i].position().distanceTo(stood[i]));
            });
        }
        h.runAfterDelay(62, () -> {
            try {
                String all = Arrays.deepToString(most);
                h.assertTrue(most[0][0] > 3, "three splitters throw a monster: " + all);
                h.assertTrue(most[0][1] < 0.2, "not the one they nail: " + all);
                h.assertTrue(Math.abs(most[1][1] - most[1][0]) < 0.5 && most[1][1] > 3, "the next bolt throws both: " + all);
            } finally {
                for (Husk e : pair) e.discard();
                ShotTestKit.done(h, p);
            }
            h.succeed();
        });
    }

    /**
     * The falling star a bolt calls lands 10 ticks after it, as a hit of its own: it hurts the monster that very bolt nailed,
     * and does not push it. It throws whoever stands beside, and a star some other hit called throws a nailed one as well,
     * whether that hit came in the nail's tick or later.
     */
    @GameTest(template = CoreTests.FLOOR, batch = CROSSBOW)
    public static void aNailedMonsterStandsUnderItsStar(GameTestHelper h) {
        ServerPlayer p = ShotTestKit.archer(h);
        ItemStack stars = ShotTests.weapon(SetId.ASCENDANT, WeaponKind.CROSSBOW, 5);
        Perks.set(stars, PerkId.NAIL_BOLT.stage, PerkId.NAIL_BOLT.option);
        // under its own bolt's star; under another one called in the same tick; under one called 3 ticks later; beside the first
        Husk[] all = new Husk[4];
        Vec3[] stood = new Vec3[4];
        float[] left = new float[4];
        double[] most = new double[4];
        AbstractArrow[] shot = {null};
        for (int i = 0; i < 4; i++) {
            Vec3 at = i == 3 ? new Vec3(2.5, 2, 8) : new Vec3(2.5 + 5 * i, 2, 6.5);
            all[i] = h.spawnWithNoFreeWill(EntityType.HUSK, at);
            all[i].getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);
            all[i].setHealth(1000);
            stood[i] = h.absoluteVec(at);
        }
        h.runAfterDelay(10, () -> {
            for (int i = 0; i < 3; i++) {
                ShotTestKit.forget(p);
                shot[0] = shoot(h, p, i == 0 ? stars : crossbow(PerkId.NAIL_BOLT));
                ShotTestKit.damage(shot[0], all[i], FLIES);
                h.assertTrue(all[i].getEffect(MobEffects.MOVEMENT_SLOWDOWN).getAmplifier() == 6, i + " is nailed");
            }
            WeaponAbilities.starfall(p, all[1].position(), 12);
        });
        h.runAfterDelay(13, () -> { // the star of a later full shot on it, without that shot's own push
            ShotTestKit.forget(p);
            WeaponAbilities.star(p, all[2], stars, shot[0]);
        });
        h.runAfterDelay(19, () -> {
            for (int i = 0; i < 4; i++) {
                left[i] = all[i].getHealth();
                h.assertTrue(all[i].position().distanceTo(stood[i]) < 0.2, i + " stands before the star");
            }
        });
        for (int t = 1; t <= 18; t++) h.runAfterDelay(10 + t, () -> {
            for (int i = 0; i < 4; i++) most[i] = Math.max(most[i], all[i].position().distanceTo(stood[i]));
        });
        h.runAfterDelay(30, () -> {
            try {
                String moved = Arrays.toString(most);
                for (int i = 0; i < 4; i++) h.assertTrue(all[i].getHealth() < left[i] - 5, i + ": a star has hurt it");
                h.assertTrue(most[0] < 0.2, "the star of the bolt that nailed it leaves it where it is: " + moved);
                for (int i = 1; i < 4; i++) h.assertTrue(most[i] > 0.5, i + " is thrown by a star that is not its own: " + moved);
            } finally {
                for (Husk e : all) e.discard();
                ShotTestKit.done(h, p);
            }
            h.succeed();
        });
    }

    /** What flies stands on no ground: a Phantom, a Vex and a Ghast are thrown back as by a plain bolt, one that nails or not; a Husk is not. */
    @GameTest(template = CoreTests.FLOOR, batch = CROSSBOW)
    public static void nailBoltThrowsWhatFlies(GameTestHelper h) {
        ServerPlayer p = ShotTestKit.archer(h);
        try {
            for (EntityType<? extends Mob> type : List.of(EntityType.PHANTOM, EntityType.VEX, EntityType.GHAST, EntityType.HUSK)) {
                double[] thrown = new double[2]; // without the perk, with it
                for (int i = 0; i < 2; i++) {
                    Mob e = h.spawnWithNoFreeWill(type, new Vec3(7.5, type == EntityType.HUSK ? 2 : 6, 9.5));
                    e.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);
                    ShotTestKit.damage(shoot(h, p, i == 0 ? crossbow() : crossbow(PerkId.NAIL_BOLT)), e, FLIES);
                    thrown[i] = e.getDeltaMovement().horizontalDistance();
                    e.discard();
                }
                h.assertTrue(thrown[0] > 0.3, type + ": a plain bolt throws it: " + thrown[0]);
                GearScoreTests.near(h, type == EntityType.HUSK ? 0 : thrown[0], thrown[1], 0.01, type + ": Nail Bolt");
            }
        } finally {
            ShotTestKit.done(h, p);
        }
        h.succeed();
    }

    // ------------------------------------------------------------------ IV: Blast Bolt, Running Reload

    /**
     * Blast Bolt: every main hit bursts: the other monsters within 2.5 blocks of the target take 35 % of the shot's damage; not
     * the target itself, one farther off, a villager, a pet, a player or a realm seal. An extra bolt bursts nothing, and one that
     * pierces only at its main target. Whatever its shooter holds when it lands.
     */
    @GameTest(template = CoreTests.FLOOR, batch = CROSSBOW)
    public static void blastBoltBurstsAtEveryHit(GameTestHelper h) {
        ServerPlayer p = ShotTestKit.archer(h), q = Bosses2Tests.survivalPlayer(h, AT.add(-1.5, 0, 0));
        Bosses2Tests.hurtable(q);
        q.setHealth(q.getMaxHealth());
        LivingEntity target = ShotTestKit.dummy(h, AT), near = ShotTestKit.dummy(h, AT.add(2, 0, 0)), edge = ShotTestKit.dummy(h, AT.add(0, 0, 2.7)),
                far = ShotTestKit.dummy(h, AT.add(0, 0, 3.1)), alone = ShotTestKit.dummy(h, new Vec3(1.5, 2, 13.5));
        LivingEntity villager = h.spawnWithNoFreeWill(EntityType.VILLAGER, AT.add(1.5, 0, 1.5));
        Wolf pet = h.spawnWithNoFreeWill(EntityType.WOLF, AT.add(-1.5, 0, 1.5));
        pet.tame(p);
        RealmSeal seal = Ascendant.REALM_SEAL.get().create(h.getLevel());
        Vec3 at = h.absoluteVec(AT.add(0, 0, -2));
        seal.moveTo(at.x, at.y, at.z);
        seal.setNoGravity(true);
        h.getLevel().addFreshEntity(seal);
        float sealed = seal.getHealth();
        List<LivingEntity> spared = List.of(far, villager, pet, q, alone);
        try {
            for (int round = 0; round < 3; round++) {
                AbstractArrow a = shoot(h, p, crossbow(PerkId.BLAST_BOLT));
                if (round == 2) BuildTestKit.hold(p, new ItemStack(Items.STICK));
                int fx = PlayerFx.sentBy(p).size();
                near.invulnerableTime = 20; // it comes through the hurt cooldown
                CoreTests.eq(h, plain(), ShotTestKit.damage(a, target), "the target: the bolt alone");
                for (LivingEntity e : List.of(near, edge)) {
                    GearScoreTests.near(h, 0.35 * plain(), lost(e), 1e-3, "35 % of it to a monster within 2.5 blocks");
                    h.assertFalse(e.isOnFire(), "no fire");
                    e.setHealth(1000);
                }
                for (LivingEntity e : spared) CoreTests.eq(h, 0f, lost(e), "spared: " + e.getType());
                CoreTests.eq(h, sealed, seal.getHealth(), "a realm seal");
                List<PlayerFx.Sent> sent = PlayerFx.sentBy(p).subList(fx, PlayerFx.sentBy(p).size());
                CoreTests.eq(h, List.of(Fx2.Kind.DOME, Fx2.Kind.DEBRIS), sent.stream().map(e -> e.spec().kind()).toList(), "a bubble and splinters");
                h.assertTrue((sent.get(1).spec().mask() >>> 8 & 0xFFFF) < 12 && sent.get(0).spec().ticks() == 6 && sent.get(0).spec().has(Fx2.RIM), "fewer, quicker and thinner than the comet's");
            }
            for (AbstractArrow a : shoot(h, p, ShotTestKit.enchant(h, crossbow(PerkId.BLAST_BOLT), Enchantments.MULTISHOT, 1), InteractionHand.MAIN_HAND)) {
                if (Shot.of(a).extra()) ShotTestKit.damage(a, target);
            }
            ShotTestKit.damage(offHand(h, p, crossbow(PerkId.BLAST_BOLT)), target);
            AbstractArrow through = shoot(h, p, ShotTestKit.enchant(h, crossbow(PerkId.BLAST_BOLT), Enchantments.PIERCING, 4));
            ShotTestKit.damage(through, alone, FLIES);
            ShotTestKit.damage(through, target, FLIES);
            h.assertTrue(lost(target) > 0 && lost(near) == 0 && lost(edge) == 0, "no burst of an extra bolt, one from the off hand, or at one pierced after the main target");
            LivingEntity aside = h.spawnWithNoFreeWill(EntityType.ENDERMAN, new Vec3(1.5, 2, 10.5));
            AbstractArrow dodged = shoot(h, p, ShotTestKit.enchant(h, crossbow(PerkId.BLAST_BOLT), Enchantments.PIERCING, 4));
            CoreTests.eq(h, 0f, ShotTestKit.damage(dodged, aside, FLIES), "an Enderman steps aside");
            aside.discard();
            ShotTestKit.damage(dodged, target, FLIES);
            GearScoreTests.near(h, 0.35 * plain(), lost(near), 1e-3, "one that pierces still bursts at whom it hurts first");
        } finally {
            for (Entity e : List.of(target, near, edge, far, alone, villager, pet, seal)) e.discard();
            ShotTestKit.done(h, p, q);
        }
        h.succeed();
    }

    /**
     * Running Reload: loading the crossbow in the main hand leaves the whole walking speed in every direction; a rider's input
     * stays; nothing changes in the off hand, with a pick for a stage not reached yet, or for one only held.
     */
    @GameTest(template = CoreTests.FLOOR, batch = CROSSBOW)
    public static void runningReloadWalksAtFullSpeed(GameTestHelper h) {
        ServerPlayer p = ShotTestKit.archer(h);
        Entity horse = h.spawnWithNoFreeWill(EntityType.HORSE, new Vec3(12.5, 2, 5.5));
        try {
            p.getInventory().setItem(9, new ItemStack(Items.ARROW, 5));
            for (InteractionHand hand : InteractionHand.values()) for (int stage : new int[]{5, 1}) {
                ItemStack s = at(stage, PerkId.RUNNING_RELOAD);
                p.setItemInHand(hand, s);
                CoreTests.eq(h, 1f, RangedValues.walkFactor(p, 0, 1), "only held in " + hand);
                s.use(h.getLevel(), p, hand);
                h.assertTrue(p.isUsingItem(), "loading in " + hand);
                boolean runs = stage == 5 && hand == InteractionHand.MAIN_HAND;
                for (float[] keys : new float[][]{{1, 0}, {0, 1}, {0, -1}, {1, 1}, {-1, 1}, {0.3f, 0.3f}}) { // the last: sneaking
                    double length = Math.hypot(keys[0], keys[1]);
                    GearScoreTests.near(h, runs ? Math.min(1, length) : 0.2 * length, length * RangedValues.walkFactor(p, keys[0], keys[1]) * 0.2, 1e-6,
                            hand + ", stage " + stage + ", the input " + keys[0] + ", " + keys[1]);
                }
                if (runs) {
                    h.assertTrue(p.startRiding(horse, true), "in the saddle");
                    CoreTests.eq(h, 1f, RangedValues.walkFactor(p, 1, 1), "a rider's input");
                    p.stopRiding();
                }
                p.stopUsingItem();
                p.setItemInHand(hand, ItemStack.EMPTY);
            }
        } finally {
            horse.discard();
            ShotTestKit.done(h, p);
        }
        h.succeed();
    }

    // ------------------------------------------------------------------ V: Siege Bolt, Cover

    /** Siege Bolt: +25 % on every bolt shot while sneaking, whatever the shooter does when it lands. */
    @GameTest(template = CoreTests.FLOOR, batch = CROSSBOW)
    public static void siegeBoltAsksTheShot(GameTestHelper h) {
        ServerPlayer p = ShotTestKit.archer(h);
        LivingEntity target = ShotTestKit.dummy(h, AT);
        try {
            for (boolean sneaks : new boolean[]{true, false}) {
                p.setShiftKeyDown(sneaks);
                List<AbstractArrow> three = shoot(h, p, ShotTestKit.enchant(h, crossbow(PerkId.SIEGE_BOLT), Enchantments.MULTISHOT, 1), InteractionHand.MAIN_HAND);
                p.setShiftKeyDown(!sneaks);
                for (AbstractArrow a : three) GearScoreTests.near(h, (sneaks ? 1.25 : 1) * plain(), ShotTestKit.damage(a, target), 1e-3, sneaks ? "shot sneaking" : "shot standing");
            }
        } finally {
            p.setShiftKeyDown(false);
            target.discard();
            ShotTestKit.done(h, p);
        }
        h.succeed();
    }

    /**
     * Cover: 20 % off a hit while the crossbow loads in the main hand, together with the armour's wards; from the first tick
     * until it is wound up, not while the button is only held on, nor once it is let go. Not the off hand's, a bow's or another
     * crossbow's load, and never off a fixed cost.
     */
    @GameTest(template = CoreTests.FLOOR, batch = CROSSBOW)
    public static void coverWhileLoading(GameTestHelper h) {
        ServerPlayer p = ShotTestKit.archer(h);
        try {
            Bosses2Tests.hurtable(p);
            p.getInventory().setItem(9, new ItemStack(Items.ARROW, 64));
            ItemStack s = crossbow(PerkId.COVER);
            BuildTestKit.hold(p, s);
            GearScoreTests.near(h, 10, took(p), 1e-4, "only held");
            for (int round = 0; round < 2; round++) {
                s.use(h.getLevel(), p, InteractionHand.MAIN_HAND);
                GearScoreTests.near(h, 8, took(p), 1e-4, "loading: -20 %");
                for (int i = 1; i < 30; i++) p.doTick();
                GearScoreTests.near(h, 8, took(p), 1e-4, "its last tick");
                GearScoreTests.near(h, 10, ArmorPerkKit.lost(p, p.damageSources().genericKill(), 10), 1e-4, "a fixed cost");
                if (round == 0) {
                    p.stopUsingItem();
                    GearScoreTests.near(h, 10, took(p), 1e-4, "broken off");
                    continue;
                }
                p.doTick();
                h.assertTrue(p.isUsingItem() && !CrossbowItem.isCharged(s), "wound up, the button still held");
                GearScoreTests.near(h, 10, took(p), 1e-4, "no loading any more");
                p.releaseUsingItem();
                h.assertTrue(CrossbowItem.isCharged(s), "loaded");
                GearScoreTests.near(h, 10, took(p), 1e-4, "loaded");
            }
            for (ItemStack each : List.of(crossbow(), at(1, PerkId.COVER), ShotTests.weapon(SetId.TITAN, WeaponKind.BOW, 5))) {
                BuildTestKit.hold(p, each);
                each.use(h.getLevel(), p, InteractionHand.MAIN_HAND);
                h.assertTrue(p.isUsingItem(), "it loads or draws");
                GearScoreTests.near(h, 10, took(p), 1e-4, "without the perk: " + each);
                p.stopUsingItem();
            }
            ItemStack off = crossbow(PerkId.COVER);
            BuildTestKit.hold(p, crossbow(PerkId.COVER));
            p.setItemInHand(InteractionHand.OFF_HAND, off);
            off.use(h.getLevel(), p, InteractionHand.OFF_HAND);
            GearScoreTests.near(h, 10, took(p), 1e-4, "loading the off hand's, with one in the main hand");
        } finally {
            p.stopUsingItem();
            ShotTestKit.done(h, p);
        }
        h.succeed();
    }

    /** What a hit of 10 takes from the player, who wears nothing. */
    private static float took(ServerPlayer p) {
        return ArmorPerkKit.lost(p, p.damageSources().magic(), 10);
    }

    // ------------------------------------------------------------------ all of them

    /**
     * Both whole builds with three First Ascendant splitters, a sneaking archer: what a bolt takes from a monster, a boss and a
     * player beside one without a perk, and from a group of five. The A side comes to +45 % (at a boss +55 %) and counts +30 %
     * there and on a player.
     */
    @GameTest(template = CoreTests.FLOOR, batch = BOSS)
    public static void theCapCoversTheCrossbowsPerks(GameTestHelper h) {
        ServerPlayer p = ShotTestKit.archer(h), struck = Bosses2Tests.survivalPlayer(h, new Vec3(3.5, 2, 4.5));
        SentinelConstruct boss = boss(h, new BlockPos(11, 2, 4));
        LivingEntity target = ShotTestKit.dummy(h, new Vec3(7.5, 2, 10.5));
        List<LivingEntity> group = new ArrayList<>(List.of(target));
        for (Vec3 at : List.of(new Vec3(1.5, 0, 0), new Vec3(-1.5, 0, 0), new Vec3(0, 0, 1.5), new Vec3(1.2, 0, 1.2))) group.add(ShotTestKit.dummy(h, new Vec3(7.5, 2, 10.5).add(at)));
        PerkId[][] builds = {{}, {PerkId.HEAVY_BOLT, PerkId.ARMOR_PIERCER, PerkId.BLAST_BOLT, PerkId.SIEGE_BOLT}, {PerkId.QUICK_CRANK, PerkId.NAIL_BOLT, PerkId.RUNNING_RELOAD, PerkId.COVER}};
        double[] monster = {1, 1.45, 1.15}, capped = {1, 1.30, 1.15}, all = {1, 1.45 + 4 * 0.35, 1.15};
        float bossPlain = 0;
        try {
            p.setShiftKeyDown(true);
            for (int i = 0; i < 3; i++) {
                ItemStack s = crossbow(builds[i]);
                if (i > 0) BuildTestKit.sockets(s, "first_ascendant", "first_ascendant", "first_ascendant");
                AbstractArrow[] a = {shoot(h, p, s), shoot(h, p, s), shoot(h, p, s)};
                for (LivingEntity e : group) e.setHealth(1000);
                float one = ShotTestKit.damage(a[0], target);
                GearScoreTests.near(h, plain() * monster[i], one, 1e-3, "a monster: the whole sum, build " + i);
                float sum = 0;
                for (LivingEntity e : group) sum += lost(e);
                GearScoreTests.near(h, plain() * all[i], sum, 1e-2, "a group of five, build " + i);
                float atBoss = struck(a[1], boss);
                if (i == 0) bossPlain = atBoss;
                GearScoreTests.near(h, capped[i], atBoss / bossPlain, 2e-3, "a boss, build " + i);
                WeaponPowerTests.ready(h, struck, new Vec3(3.5, 2, 4.5));
                AbstractArrow third = a[2];
                ShotTestKit.withPvp(h, () -> ShotTestKit.hit(third, struck, FLIES));
                float atPlayer = 100 - struck.getHealth();
                GearScoreTests.near(h, Math.round(RangedValues.PLAYER_BOLT * plain()) * capped[i], atPlayer, 1e-3, "a player, build " + i);
                LOG.info("Titan V crossbow, build {}: monster {}, five monsters {}, boss {}, player {}", i, one, sum, atBoss, atPlayer);
            }
        } finally {
            p.setShiftKeyDown(false);
            group.forEach(Entity::discard);
            ShotTestKit.arrows(h, p).forEach(Entity::discard);
            CoreTests.removePlayers(h, struck);
            CoreTests.cleanUp(h, boss, p);
        }
        h.succeed();
    }

    /** A burst at a boss reaches the monsters beside it, and one at a monster the boss beside it: a hit of its own, under its 8 % cap. */
    @GameTest(template = CoreTests.FLOOR, batch = BOSS)
    public static void blastBoltReachesABoss(GameTestHelper h) {
        ServerPlayer p = ShotTestKit.archer(h);
        SentinelConstruct boss = boss(h, new BlockPos(9, 2, 9));
        LivingEntity target = ShotTestKit.dummy(h, new Vec3(6.7, 2, 9.5));
        try {
            boss.setHealth(1000);
            ShotTestKit.damage(shoot(h, p, crossbow(PerkId.BLAST_BOLT)), target);
            h.assertTrue(boss.getHealth() < 1000 && 1000 - boss.getHealth() <= 0.35f * plain() + 1e-3, "the boss beside the target: " + (1000 - boss.getHealth()));
            target.setHealth(1000);
            struck(shoot(h, p, crossbow(PerkId.BLAST_BOLT)), boss);
            GearScoreTests.near(h, 0.35 * plain(), lost(target), 1e-3, "at a boss: 35 % of the shot's damage before its armour");
        } finally {
            target.discard();
            ShotTestKit.arrows(h, p).forEach(Entity::discard);
            CoreTests.cleanUp(h, boss, p);
        }
        h.succeed();
    }
}

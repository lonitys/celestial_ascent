package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.armor.PlayerFx;
import com.celestialascent.armor.PlayerStamps;
import com.celestialascent.armor.SetId;
import com.celestialascent.ascendant.Ascendant;
import com.celestialascent.ascendant.finale.RealmSeal;
import com.celestialascent.core.Fx2;
import com.celestialascent.empire.Empire;
import com.celestialascent.empire.SentinelConstruct;
import com.celestialascent.evolution.build.Build;
import com.celestialascent.evolution.build.Parts;
import com.celestialascent.evolution.build.SideHits;
import com.celestialascent.evolution.perk.ArmorBrokenEffect;
import com.celestialascent.evolution.perk.PerkId;
import com.celestialascent.evolution.perk.PerkKind;
import com.celestialascent.evolution.perk.PerkOption;
import com.celestialascent.evolution.perk.PerkValues;
import com.celestialascent.weapons.CelestialWeapon;
import com.celestialascent.weapons.WeaponKind;
import com.celestialascent.weapons.Weapons;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.EffectCures;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * The battleaxe's perks (spec §3.2; decisions E "Battleaxe", B.7, B.10–B.12, B.14, C.4, C.5, C.8, G.1): Heft, Woodcutter,
 * Cleaver, Concussion, Quake, Armorbreaker, Executioner's Axe, Whirlwind, each on its own, held in the main hand at the
 * stage that reached it. Husks stand in for monsters (the sun does not burn them); "bare" ones have their armour taken off.
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class BattleaxePerkTests {
    private BattleaxePerkTests() {}

    static final String AXE = "c2_axe";
    /** The Concussion and Armorbreaker tests' own batch: each spawns a boss, whose participants would be other tests' players. */
    static final String AXE_BOSS = "c2_axe_boss";

    /**
     * Heft: +5 % on every melee hit of the battleaxe (a bare hit too), inside the +30 % against a boss, x1 for a side hit; a
     * real hit on a bare husk takes 5 % more; an axe without it adds nothing. Every battleaxe perk acts through its kind's
     * hooks or the table's item modifier.
     */
    @GameTest(template = CoreTests.FLOOR, batch = AXE)
    public static void heftAddsFivePercentToMeleeHits(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 1, 4.5));
        Husk husk = bare(h, new Vec3(6.5, 1, 4.5));
        SentinelConstruct boss = Empire.SENTINEL.get().create(h.getLevel());
        try {
            for (PerkId id : PerkId.of(PerkKind.BATTLEAXE)) {
                h.assertTrue(Parts.hasBehaviour(id) || id.itemModifier() != null, "the battleaxe's " + id + " acts");
            }
            DamageSource hit = p.damageSources().playerAttack(p);
            BuildTestKit.hold(p, BuildTestKit.piece(axe(), 2, PerkId.HEFT));
            GearScoreTests.near(h, PerkValues.HEFT, Build.percent(p, husk, hit), 1e-6, "+5 % on a melee hit");
            GearScoreTests.near(h, 1 + PerkValues.HEFT, Build.bossFactor(boss, hit), 1e-6, "on a boss, inside the +30 %");
            GearScoreTests.near(h, 1, Build.bossFactor(boss, SideHits.source(p)), 1e-9, "a side hit: x1");
            float before = husk.getHealth();
            BuildTestKit.meleeHit(p, husk, 10);
            GearScoreTests.near(h, 10 * (1 + PerkValues.HEFT), before - husk.getHealth(), 1e-4, "a real hit: 10 x 1.05");
            BuildTestKit.hold(p, BuildTestKit.at(axe(), 2));
            GearScoreTests.near(h, 0, Build.percent(p, husk, hit), 1e-9, "an axe without it");
        } finally {
            husk.discard();
            boss.discard();
            CoreTests.removePlayers(h, p);
        }
        h.succeed();
    }

    /**
     * Woodcutter (decision B.7): +50 % mining speed on logs and wood (#minecraft:logs, stripped ones too) through the
     * break-speed hook; stone as it was; a pending pick changes nothing.
     */
    @GameTest(template = CoreTests.FLOOR, batch = AXE)
    public static void woodcutterSpeedsUpLogsAndWood(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 1, 4.5));
        BlockState log = Blocks.OAK_LOG.defaultBlockState(), wood = Blocks.STRIPPED_SPRUCE_WOOD.defaultBlockState();
        BlockState stone = Blocks.STONE.defaultBlockState();
        try {
            BuildTestKit.hold(p, BuildTestKit.at(axe(), 2));
            float logPlain = p.getDestroySpeed(log), woodPlain = p.getDestroySpeed(wood), stonePlain = p.getDestroySpeed(stone);
            BuildTestKit.hold(p, BuildTestKit.piece(axe(), 2, PerkId.WOODCUTTER));
            GearScoreTests.near(h, logPlain * (1 + PerkValues.WOODCUTTER), p.getDestroySpeed(log), 1e-4, "+50 % on a log");
            GearScoreTests.near(h, woodPlain * (1 + PerkValues.WOODCUTTER), p.getDestroySpeed(wood), 1e-4, "and on stripped wood");
            GearScoreTests.near(h, stonePlain, p.getDestroySpeed(stone), 1e-6, "stone as it was");
            BuildTestKit.hold(p, BuildTestKit.perks(BuildTestKit.at(axe(), 1), PerkOption.B));
            GearScoreTests.near(h, logPlain, p.getDestroySpeed(log), 1e-6, "a pending pick: as it was");
        } finally {
            CoreTests.removePlayers(h, p);
        }
        h.succeed();
    }

    /**
     * Cleaver (decision B.14): on a monster no share of the sum, 10 % of its armour's reduction ignored instead (a 10 hit
     * on armour 10: 8.2 dealt, not 8); on a boss +10 % inside the +30 %.
     */
    @GameTest(template = CoreTests.FLOOR, batch = AXE)
    public static void cleaverIgnoresArmorOrAddsAgainstBosses(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 1, 4.5));
        Husk a = armoured(h, new Vec3(6.5, 1, 4.5)), b = armoured(h, new Vec3(6.5, 1, 6.5));
        SentinelConstruct boss = Empire.SENTINEL.get().create(h.getLevel());
        try {
            DamageSource hit = p.damageSources().playerAttack(p);
            BuildTestKit.hold(p, BuildTestKit.piece(axe(), 3, PerkId.CLEAVER));
            GearScoreTests.near(h, 0, Build.percent(p, a, hit), 1e-9, "on a monster no share of the sum: its armour is pierced");
            GearScoreTests.near(h, 1 + PerkValues.CLEAVER, Build.bossFactor(boss, hit), 1e-6, "on a boss: +10 % inside the +30 %");
            BuildTestKit.meleeHit(p, a, 10);
            float cleaved = 20 - a.getHealth();
            BuildTestKit.hold(p, BuildTestKit.at(axe(), 3));
            BuildTestKit.meleeHit(p, b, 10);
            float plain = 20 - b.getHealth();
            GearScoreTests.near(h, 8, plain, 1e-4, "armour 10 takes 2 of a 10 hit");
            GearScoreTests.near(h, 10 - (10 - plain) * (1 - PerkValues.CLEAVER), cleaved, 1e-4, "Cleaver: 10 % of that ignored");
        } finally {
            a.discard();
            b.discard();
            boss.discard();
            CoreTests.removePlayers(h, p);
        }
        h.succeed();
    }

    /**
     * Concussion (decisions E, B.12): Slowness I for 1 s on the main target; never on a boss, never on a sweep victim, never
     * on a main target whose absorption took the hit whole (a hit that dealt nothing, as Bleed's rule).
     */
    @GameTest(template = CoreTests.FLOOR, batch = AXE_BOSS)
    public static void concussionSlowsTheMainTargetButNoBoss(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 1, 4.5));
        Husk a = bare(h, new Vec3(6.5, 1, 4.5)), b = bare(h, new Vec3(6.5, 1, 6.5)), guarded = guarded(h, new Vec3(2.5, 1, 6.5));
        SentinelConstruct boss = h.spawn(Empire.SENTINEL.get(), new BlockPos(12, 1, 12));
        try {
            boss.setNoAi(true);
            boss.skipIntro();
            BuildTestKit.hold(p, BuildTestKit.piece(axe(), 3, PerkId.CONCUSSION));
            BuildTestKit.meleeHit(p, boss, 2); // no swing this tick yet: the boss is a main target
            h.assertFalse(boss.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "a boss is never slowed");
            BuildTestKit.meleeHit(p, a, 2);
            MobEffectInstance slow = a.getEffect(MobEffects.MOVEMENT_SLOWDOWN);
            h.assertTrue(slow != null && slow.getAmplifier() == 0 && slow.getDuration() == PerkValues.CONCUSSION_TICKS,
                    "Slowness I for 1 s: " + slow);
            BuildTestKit.meleeHit(p, guarded, 2); // no swing this tick yet: a main target too
            h.assertTrue(guarded.getHealth() == guarded.getMaxHealth() && guarded.getAbsorptionAmount() < 20, "the absorption took that hit whole");
            h.assertFalse(guarded.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "a hit that dealt nothing: no slow");
            BuildTestKit.swing(p, a);
            BuildTestKit.meleeHit(p, b, 2); // the swing's tick, another target: a sweep victim
            h.assertFalse(b.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "a sweep victim: not");
        } finally {
            a.discard();
            b.discard();
            guarded.discard();
            CoreTests.cleanUp(h, boss, p);
        }
        h.succeed();
    }

    /**
     * Quake (decisions E, C.5, C.8, B.11): a main-target hit with a final crit sends a shockwave of 30 % of the axe's own
     * damage to every monster within 3 blocks of the target, as side hits (their hurt cooldown as it was), never the target
     * struck; a ring of dust and rocks; a hit with no crit, nothing. Its centre is the target's feet, not the player's: a
     * husk behind the player (2.2 from the player's body, 4.2 from the struck one) stays untouched, and so does one 3.2
     * from the struck husk's feet to its body (3 blocks, not 4).
     */
    @GameTest(template = CoreTests.FLOOR, batch = AXE)
    public static void quakeShakesTheTargetsNeighboursOnACrit(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 1, 4.5));
        Husk struck = bare(h, new Vec3(4.5, 1, 6.5)), close = bare(h, new Vec3(6.5, 1, 6.5)), far = bare(h, new Vec3(8.0, 1, 6.5));
        Husk behind = bare(h, new Vec3(4.5, 1, 2.0));
        try {
            ItemStack axe = BuildTestKit.piece(axe(), 4, PerkId.QUAKE);
            BuildTestKit.hold(p, axe);
            float shock = PerkValues.QUAKE * CelestialWeapon.damage(axe);
            GearScoreTests.near(h, 4.8, shock, 1e-5, "30 % of the Imperial battleaxe's 16 at stage IV");
            BuildTestKit.meleeHit(p, struck, 2);
            CoreTests.eq(h, 20f, close.getHealth(), "no crit: no shockwave");
            CoreTests.eq(h, 0L, rings(p), "and no ring");
            struck.invulnerableTime = 0;
            BuildTestKit.crit(p, struck);
            BuildTestKit.meleeHit(p, struck, 2);
            GearScoreTests.near(h, 20 - shock, close.getHealth(), 1e-4, "a crit: the shockwave strikes the husk 2 blocks off");
            CoreTests.eq(h, 0, close.invulnerableTime, "a side hit: that husk's hurt cooldown as it was");
            CoreTests.eq(h, 16f, struck.getHealth(), "never the target struck: its two hits alone");
            CoreTests.eq(h, 20f, far.getHealth(), "3.5 blocks off the struck husk (3.2 to its body): untouched");
            CoreTests.eq(h, 20f, behind.getHealth(), "the husk behind the player: untouched (the target's feet are the centre)");
            CoreTests.eq(h, 1L, rings(p), "one ring of dust");
            h.assertTrue(PlayerFx.sentBy(p).stream().anyMatch(s -> s.spec().kind() == Fx2.Kind.DEBRIS), "and its rocks");
        } finally {
            struck.discard();
            close.discard();
            far.discard();
            behind.discard();
            CoreTests.removePlayers(h, p);
        }
        h.succeed();
    }

    /**
     * Armorbreaker (decisions E, B.14): each main-target hit on a monster lays one more stack of Armor Broken (−2 armour a
     * stack, at most 3, 5 s from the last), no share of the sum; milk's path takes the effect off and gives the armour back
     * exactly, and a stack runs out after its 5 s; a main-target hit that dealt nothing (the absorption took it whole)
     * lays no stack, and a target that refuses the effect has none (shred answers so). On a boss no effect and its armour
     * as it was, but the attacker's own stacks there add 2 % each to the sum from the next hit on, at most 3, for 5 s from
     * the last; another boss starts again, and a respawn forgets them. The cleanup runs however the test ends
     * (TrialTestKit.afterTest), a timeout too.
     */
    @GameTest(template = CoreTests.FLOOR, batch = AXE_BOSS, timeoutTicks = 200)
    public static void armorbreakerShredsUpToThreeStacks(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 1, 4.5));
        Husk husk = armoured(h, new Vec3(6.5, 1, 4.5)), guarded = guarded(h, new Vec3(2.5, 1, 6.5));
        SentinelConstruct boss = h.spawn(Empire.SENTINEL.get(), new BlockPos(12, 1, 12));
        SentinelConstruct other = Empire.SENTINEL.get().create(h.getLevel());
        TrialTestKit.afterTest(h, () -> { // passed, failed or timed out
            husk.discard();
            guarded.discard();
            other.discard();
            CoreTests.cleanUp(h, boss, p);
        });
        boss.setNoAi(true);
        boss.skipIntro();
        BuildTestKit.hold(p, BuildTestKit.piece(axe(), 4, PerkId.ARMORBREAKER));
        DamageSource hit = p.damageSources().playerAttack(p);
        double[] armour = {8, 6, 4, 4};
        for (int i = 0; i < 4; i++) {
            husk.invulnerableTime = 0;
            BuildTestKit.meleeHit(p, husk, 1);
            GearScoreTests.near(h, armour[i], husk.getAttributeValue(Attributes.ARMOR), 1e-9,
                    "after hit " + (i + 1) + ": 2 armour a stack, at most 3 stacks");
        }
        MobEffectInstance broken = husk.getEffect(ArmorBrokenEffect.ARMOR_BROKEN);
        h.assertTrue(broken != null && broken.getDuration() == PerkValues.ARMORBREAKER_TICKS, "5 s from the last hit: " + broken);
        CoreTests.eq(h, PerkValues.ARMORBREAKER_MAX, ArmorBrokenEffect.stacks(husk), "three stacks");
        GearScoreTests.near(h, 0, Build.percent(p, husk, hit), 1e-9, "on a monster no share: its armour is shredded instead");
        husk.removeEffectsCuredBy(EffectCures.MILK);
        GearScoreTests.near(h, 10, husk.getAttributeValue(Attributes.ARMOR), 1e-9, "milk: the armour back exactly");
        h.assertTrue(husk.getAttribute(Attributes.ARMOR).getModifier(ArmorBrokenEffect.MODIFIER) == null, "and no modifier left behind");
        husk.invulnerableTime = 0;
        BuildTestKit.meleeHit(p, husk, 1);
        CoreTests.eq(h, 1, ArmorBrokenEffect.stacks(husk), "a hit after the milk: one stack again");
        BuildTestKit.meleeHit(p, guarded, 1); // no swing this tick: a main target too
        h.assertTrue(guarded.getHealth() == guarded.getMaxHealth() && guarded.getAbsorptionAmount() < 20, "the absorption took that hit whole");
        CoreTests.eq(h, 0, ArmorBrokenEffect.stacks(guarded), "a hit that dealt nothing: no stack");
        RealmSeal seal = Ascendant.REALM_SEAL.get().create(h.getLevel()); // takes no effect; never added to the level
        CoreTests.eq(h, 0, ArmorBrokenEffect.shred(seal, p), "a target that refuses the effect: shred answers the stacks it has, none");
        double bossArmour = boss.getAttributeValue(Attributes.ARMOR);
        GearScoreTests.near(h, 0, Build.percent(p, boss, hit), 1e-9, "a boss not hit yet: nothing");
        float[] share = {0.02f, 0.04f, 0.06f, 0.06f};
        for (int i = 0; i < 4; i++) {
            boss.invulnerableTime = 0;
            BuildTestKit.meleeHit(p, boss, 1);
            GearScoreTests.near(h, share[i], Build.percent(p, boss, hit), 1e-6, "a boss after hit " + (i + 1) + ": +2 % a stack, at most 3");
        }
        h.assertFalse(boss.hasEffect(ArmorBrokenEffect.ARMOR_BROKEN), "never the effect on a boss");
        GearScoreTests.near(h, bossArmour, boss.getAttributeValue(Attributes.ARMOR), 1e-9, "a boss's armour as it was");
        GearScoreTests.near(h, 0, Build.percent(p, other, hit), 1e-9, "another boss starts again: no stacks on it");
        long laid = h.getLevel().getGameTime();
        h.startSequence()
                .thenExecuteAfter(PerkValues.ARMORBREAKER_TICKS - 10, () -> {
                    CoreTests.eq(h, 1, ArmorBrokenEffect.stacks(husk), "half a second before its 5 s: the husk's stack holds");
                    GearScoreTests.near(h, 0.06, Build.percent(p, boss, hit), 1e-6, "and so do the boss stacks");
                })
                .thenWaitUntil(() -> h.assertTrue(h.getLevel().getGameTime() - laid >= PerkValues.ARMORBREAKER_TICKS
                        && !husk.hasEffect(ArmorBrokenEffect.ARMOR_BROKEN), "5 s on: the husk's stack runs out"))
                .thenExecute(() -> {
                    GearScoreTests.near(h, 10, husk.getAttributeValue(Attributes.ARMOR), 1e-9, "its 5 s over: the armour back exactly");
                    GearScoreTests.near(h, 0, Build.percent(p, boss, hit), 1e-9, "5 s after the last boss hit: its stacks are gone");
                    boss.invulnerableTime = 0;
                    BuildTestKit.meleeHit(p, boss, 1);
                    GearScoreTests.near(h, 0.02, Build.percent(p, boss, hit), 1e-6, "the next hit starts again at one stack");
                    NeoForge.EVENT_BUS.post(new PlayerEvent.PlayerRespawnEvent(p, false));
                    GearScoreTests.near(h, 0, Build.percent(p, boss, hit), 1e-9, "a respawn forgets the boss stacks");
                })
                .thenSucceed();
    }

    /**
     * Executioner's Axe (decisions E, C.4): +25 % on the hit of a fully charged swing (its mark: Player.attack's own
     * "over 0.9"); a bare hit with no swing (the bench's) and a fresh swing are no full charge; on a boss inside the +30 %.
     */
    @GameTest(template = CoreTests.FLOOR, batch = AXE)
    public static void executionersAxeRewardsAFullCharge(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 1, 4.5));
        Husk husk = bare(h, new Vec3(6.5, 1, 4.5));
        SentinelConstruct boss = Empire.SENTINEL.get().create(h.getLevel());
        try {
            BuildTestKit.hold(p, BuildTestKit.piece(axe(), 5, PerkId.EXECUTIONERS_AXE));
            DamageSource hit = p.damageSources().playerAttack(p);
            GearScoreTests.near(h, 0, Build.percent(p, husk, hit), 1e-9, "a bare hit with no swing (the bench's): no charge");
            BuildTestKit.swing(p, husk);
            GearScoreTests.near(h, 0, Build.percent(p, husk, hit), 1e-9, "a fresh swing: not fully charged");
            BuildTestKit.charge(p);
            BuildTestKit.swing(p, husk);
            GearScoreTests.near(h, PerkValues.EXECUTIONERS_AXE, Build.percent(p, husk, hit), 1e-6, "a fully charged swing: +25 %");
            BuildTestKit.swing(p, boss);
            GearScoreTests.near(h, 1 + PerkValues.EXECUTIONERS_AXE, Build.bossFactor(boss, hit), 1e-6, "on a boss, inside the +30 %");
        } finally {
            husk.discard();
            boss.discard();
            CoreTests.removePlayers(h, p);
        }
        h.succeed();
    }

    /**
     * Whirlwind (decisions E, B.10, B.11, C.8): a sneaking swing at a target spins: 60 % of the axe's own damage to every
     * monster within 3 blocks of the player, as side hits (their hurt cooldown as it was), never the target struck; a
     * spinning wall of dust; a standing swing, nothing; again only after 6 s. Its centre is the player's feet, not the
     * target's: a husk behind the player (2.2 from the player, 3.7 from the struck husk) takes the spin, one 3.2 from the
     * player's feet to its body does not (3 blocks, not 4).
     */
    @GameTest(template = CoreTests.FLOOR, batch = AXE)
    public static void whirlwindSpinsOnASneakingHit(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(6.5, 1, 6.5));
        Husk struck = bare(h, new Vec3(6.5, 1, 8.0)), left = bare(h, new Vec3(9.0, 1, 6.5)), right = bare(h, new Vec3(4.5, 1, 8.0));
        Husk far = bare(h, new Vec3(3.0, 1, 6.5)), behind = bare(h, new Vec3(6.5, 1, 4.0));
        try {
            ItemStack axe = BuildTestKit.piece(axe(), 5, PerkId.WHIRLWIND);
            BuildTestKit.hold(p, axe);
            float spin = PerkValues.WHIRLWIND * CelestialWeapon.damage(axe);
            GearScoreTests.near(h, 10.8, spin, 1e-5, "60 % of the Imperial battleaxe's 18 at stage V");
            BuildTestKit.swing(p, struck);
            CoreTests.eq(h, 20f, left.getHealth(), "a swing standing: no spin");
            p.setShiftKeyDown(true);
            BuildTestKit.swing(p, struck);
            GearScoreTests.near(h, 20 - spin, left.getHealth(), 1e-4, "a sneaking swing: the spin strikes the husks within 3 blocks");
            GearScoreTests.near(h, 20 - spin, right.getHealth(), 1e-4, "on every side");
            GearScoreTests.near(h, 20 - spin, behind.getHealth(), 1e-4, "the husk behind the player too (the player's feet are the centre)");
            CoreTests.eq(h, 0, left.invulnerableTime, "a side hit: that husk's hurt cooldown as it was");
            CoreTests.eq(h, 20f, struck.getHealth(), "never the target struck");
            CoreTests.eq(h, 20f, far.getHealth(), "3.5 blocks off the player (3.2 to its body): untouched");
            CoreTests.eq(h, 1L, spins(p), "one spin of dust");
            BuildTestKit.swing(p, struck);
            GearScoreTests.near(h, 20 - spin, left.getHealth(), 1e-4, "again at once: the 6 s are not over");
            PlayerStamps.stampEverywhere(p, h.getLevel().getGameTime() - PerkValues.WHIRLWIND_COOLDOWN);
            BuildTestKit.swing(p, struck);
            h.assertTrue(left.isDeadOrDying(), "after 6 s it spins again");
            CoreTests.eq(h, 2L, spins(p), "a second spin");
        } finally {
            struck.discard();
            left.discard();
            right.discard();
            far.discard();
            behind.discard();
            CoreTests.removePlayers(h, p);
        }
        h.succeed();
    }

    /** The Imperial battleaxe (Ender Strike on right click only: no ability of its own touches these hits). */
    private static Item axe() {
        return Weapons.get(SetId.IMPERIAL, WeaponKind.BATTLEAXE).get();
    }

    /** A husk that stands still (the sun does not burn it), its armour taken off. */
    private static Husk bare(GameTestHelper h, Vec3 rel) {
        Husk k = h.spawn(EntityType.HUSK, rel);
        k.setNoAi(true);
        k.getAttribute(Attributes.ARMOR).setBaseValue(0);
        return k;
    }

    /** A husk that stands still with 10 armour (no toughness): a 10 hit loses 2 to it. */
    private static Husk armoured(GameTestHelper h, Vec3 rel) {
        Husk k = h.spawn(EntityType.HUSK, rel);
        k.setNoAi(true);
        k.getAttribute(Attributes.ARMOR).setBaseValue(10);
        return k;
    }

    /** A bare husk behind 20 absorption: a small hit takes no health (it deals nothing, newDamage 0). */
    private static Husk guarded(GameTestHelper h, Vec3 rel) {
        Husk k = bare(h, rel);
        k.getAttribute(Attributes.MAX_ABSORPTION).setBaseValue(20);
        k.setAbsorptionAmount(20);
        return k;
    }

    /** Quake's rings the player sent (each a ring of dust, and the same of light). */
    private static long rings(ServerPlayer p) {
        return PlayerFx.sentBy(p).stream().filter(s -> s.spec().kind() == Fx2.Kind.POOL && s.spec().material() == Fx2.Material.CLOUD).count();
    }

    /** Whirlwind's spins the player sent (each a funnel of dust, and the same of light). */
    private static long spins(ServerPlayer p) {
        return PlayerFx.sentBy(p).stream().filter(s -> s.spec().kind() == Fx2.Kind.FUNNEL && s.spec().material() == Fx2.Material.CLOUD).count();
    }
}

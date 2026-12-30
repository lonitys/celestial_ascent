package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.armor.SetId;
import com.celestialascent.ascendant.FirstAscendant;
import com.celestialascent.evolution.build.SideHits;
import com.celestialascent.evolution.perk.BleedingEffect;
import com.celestialascent.evolution.perk.PerkId;
import com.celestialascent.stars.StellarAbilities;
import com.celestialascent.weapons.WeaponKind;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.stream.IntStream;

/**
 * Whom the First Ascendant's riposte answers: a player who strikes him while his window is open, and nobody whose earlier hit
 * still hurts him then, nor whose arrow was in the air before. AscendantKitTests has the window and the counter themselves.
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class RiposteTests {
    private RiposteTests() {}

    private static final int START = AscendantKitTests.START;
    /** The test tick that finds the window open for the first time, and the last one that does. */
    private static final int OPEN = START + FirstAscendant.RIPOSTE_WINDUP + 1, LAST = OPEN + FirstAscendant.RIPOSTE_WINDOW - 2;

    private static FirstAscendant stance(GameTestHelper h, ServerPlayer target) {
        FirstAscendant k = AscendantKitTests.knight(h, AscendantKitTests.AT, 0);
        AscendantKitTests.target(h, k, target);
        h.runAfterDelay(START, () -> k.forceAttack("riposte_stance", target));
        h.runAfterDelay(OPEN - 1, () -> h.assertFalse(k.riposteOpen(), "not open yet"));
        h.runAfterDelay(OPEN, () -> h.assertTrue(k.riposteOpen(), "open"));
        h.runAfterDelay(LAST, () -> h.assertTrue(k.riposteOpen(), "still open"));
        return k;
    }

    /**
     * {@code blow}, {@code at} ticks after the stance began (negative: before), is the player's last: what it left behind hurts
     * him in the window ({@code late}, asked at its end: whether it did), and nobody is recorded for it nor hit by the counter.
     * Then {@code after}.
     */
    private static void holdsBack(GameTestHelper h, FirstAscendant k, ServerPlayer p, int at, Runnable blow, BooleanSupplier late, Runnable after) {
        float[] taken = TrialArenaMechanicsTests.tracker(h, k, p), health = {0};
        h.runAfterDelay(START + at, blow);
        h.runAfterDelay(OPEN, () -> {
            health[0] = k.getHealth();
            taken[0] = 0; // his own blow before it is none of the counter's
        });
        h.runAfterDelay(LAST, () -> {
            h.assertTrue(late.getAsBoolean(), "the earlier hit's late damage came in the window");
            AscendantKitTests.near(h, health[0], k.getHealth(), "and was refused");
            CoreTests.eq(h, Set.of(), k.riposteHitters(), "nobody struck him in the window");
        });
        h.runAfterDelay(LAST + 5, () -> {
            h.assertFalse(k.riposteOpen(), "the window closed");
            AscendantKitTests.near(h, 0, taken[0], "no counter for a player who held back");
            after.run();
        });
    }

    /** A husk beside him, whom a star falling onto him strikes too; whether one did, in the window. */
    private static BooleanSupplier star(GameTestHelper h) {
        LivingEntity husk = ShotTestKit.dummy(h, new Vec3(9.4, 2, 12.5));
        float[] before = {0};
        h.runAfterDelay(OPEN - 1, () -> before[0] = husk.getHealth());
        return () -> husk.getHealth() < before[0];
    }

    private static void shotHoldsBack(GameTestHelper h, WeaponKind kind, int at) {
        ServerPlayer p = AscendantKitTests.victim(h, AscendantKitTests.FRONT);
        FirstAscendant k = stance(h, p);
        ItemStack weapon = ShotTests.weapon(SetId.ASCENDANT, kind, 5);
        holdsBack(h, k, p, at, () -> {
            float before = k.getHealth();
            ShotTestKit.hit(ShotTestKit.shoot(h, p, weapon), k, new Vec3(0, -3, 0)); // from above: he stands in the floor
            ShotTestKit.arrows(h, p).forEach(Entity::discard);
            h.assertTrue(k.getHealth() < before, "the shot hit him before the window");
        }, star(h), h::succeed);
    }

    /** The falling star of an Ascendant bow's shot that hit him a tick before his stance. */
    @GameTest(template = CoreTests.FLOOR, batch = AscendantKitTests.KIT, timeoutTicks = 200)
    public static void riposteSparesTheStarOfAnEarlierArrow(GameTestHelper h) {
        shotHoldsBack(h, WeaponKind.BOW, -1);
    }

    /** The falling star of an Ascendant crossbow's bolt that hit him in his windup. */
    @GameTest(template = CoreTests.FLOOR, batch = AscendantKitTests.KIT, timeoutTicks = 200)
    public static void riposteSparesTheStarOfABoltInItsWindup(GameTestHelper h) {
        shotHoldsBack(h, WeaponKind.CROSSBOW, 4);
    }

    private static void swordHoldsBack(GameTestHelper h, ItemStack sword, int at, FirstAscendant k, ServerPlayer p, BooleanSupplier late) {
        holdsBack(h, k, p, at, () -> {
            float before = k.getHealth();
            BuildTestKit.hold(p, sword);
            BuildTestKit.apply(p);
            BuildTestKit.swing(p, k);
            BuildTestKit.crit(p, k);
            BuildTestKit.meleeHit(p, k, 20);
            h.assertTrue(k.getHealth() < before, "the blow hit him before the window");
        }, late, h::succeed);
    }

    /** The falling star of an Ascendant sword's critical hit a tick before his stance. */
    @GameTest(template = CoreTests.FLOOR, batch = AscendantKitTests.KIT, timeoutTicks = 200)
    public static void riposteSparesTheStarOfAnEarlierCrit(GameTestHelper h) {
        ServerPlayer p = AscendantKitTests.victim(h, AscendantKitTests.FRONT);
        swordHoldsBack(h, ShotTests.weapon(SetId.ASCENDANT, WeaponKind.SWORD, 5), -1, stance(h, p), p, star(h));
    }

    /** The wound of a sword's Bleed, half a second before his stance: it bleeds on into the window. */
    @GameTest(template = CoreTests.FLOOR, batch = AscendantKitTests.KIT, timeoutTicks = 200)
    public static void riposteSparesABleedingWound(GameTestHelper h) {
        ServerPlayer p = AscendantKitTests.victim(h, AscendantKitTests.FRONT);
        FirstAscendant k = stance(h, p);
        boolean[] bled = {true};
        // It bleeds every second, so once in any second of the window through which it lasts.
        for (int t = 0; t <= BleedingEffect.EVERY; t++) h.runAfterDelay(OPEN + t, () -> bled[0] &= BleedingEffect.attacker(k) == p);
        swordHoldsBack(h, BuildTestKit.piece(RangedItemTests.item(SetId.TITAN, WeaponKind.SWORD), 5, PerkId.BLEED), -10, k, p, () -> bled[0]);
    }

    /**
     * The star the Stellar armour calls onto whoever hurts its wearer: they did nothing but take his blow. The next one falls
     * when his window is long closed, and hurts him.
     */
    @GameTest(template = CoreTests.FLOOR, batch = AscendantKitTests.KIT, timeoutTicks = 300)
    public static void riposteSparesTheStarOfTheStellarArmour(GameTestHelper h) {
        ServerPlayer p = AscendantKitTests.victim(h, AscendantKitTests.FRONT);
        FirstAscendant k = stance(h, p);
        StellarStageTests.wearStellar(p, 4);
        Runnable struck = () -> {
            p.invulnerableTime = 0;
            h.assertTrue(p.hurt(p.damageSources().mobAttack(k), 1), "his blow landed");
        };
        int fall = 10;
        holdsBack(h, k, p, 1, struck, () -> START + 1 + fall >= OPEN, () -> {
            float before = k.getHealth();
            h.runAfterDelay(StellarAbilities.STAR_GAP_DAY, struck);
            h.runAfterDelay(StellarAbilities.STAR_GAP_DAY + fall + 1, () -> {
                h.assertTrue(k.getHealth() < before, "outside his window the star hurts him");
                h.succeed();
            });
        });
    }

    /**
     * An arrow counts by when it was loosed: one loosed a tick before the window opens lands in it and is refused, but its
     * archer is not recorded; one loosed the moment it has opened is.
     */
    @GameTest(template = CoreTests.FLOOR, batch = AscendantKitTests.KIT, timeoutTicks = 200)
    public static void riposteCountsAnArrowByWhenItWasLoosed(GameTestHelper h) {
        ServerPlayer before = AscendantKitTests.victim(h, new Vec3(8.2, 2, 1.5)), inside = AscendantKitTests.victim(h, new Vec3(8.8, 2, 1.5));
        FirstAscendant k = stance(h, before);
        AbstractArrow[] arrows = {null, null};
        long[] landed = {-1, -1};
        float[] health = {0};
        h.onEachTick(() -> {
            for (int i = 0; i < 2; i++) if (arrows[i] != null && landed[i] < 0 && arrows[i].getDeltaMovement().z <= 0) landed[i] = h.getTick();
        });
        h.runAfterDelay(OPEN - 1, () -> arrows[0] = shot(h, before));
        h.runAfterDelay(OPEN, () -> {
            health[0] = k.getHealth();
            arrows[1] = shot(h, inside);
        });
        h.runAfterDelay(LAST, () -> {
            for (long at : landed) h.assertTrue(at > OPEN && at < LAST, "each arrow bounced off him in the window: " + landed[0] + " and " + landed[1]);
            AscendantKitTests.near(h, health[0], k.getHealth(), "both refused");
            CoreTests.eq(h, Set.of(inside.getUUID()), k.riposteHitters(), "only the one loosed in the window is recorded");
            h.succeed();
        });
    }

    /** A Titan bow's full shot (no star) at him, 11 blocks away and with only his upper third above the floor. */
    private static AbstractArrow shot(GameTestHelper h, ServerPlayer p) {
        p.moveTo(p.getX(), p.getY(), p.getZ(), 0, 4);
        p.setYHeadRot(0);
        return ShotTestKit.shoot(h, p, ShotTests.weapon(SetId.TITAN, WeaponKind.BOW, 1));
    }

    /**
     * Every damage of a player is refused in the window. What strikes him now is recorded, the player's own magic as a blow;
     * what an earlier hit left behind is not: a side hit, a falling star, Thorns.
     */
    @GameTest(template = CoreTests.FLOOR, batch = AscendantKitTests.KIT, timeoutTicks = 200)
    public static void riposteAnswersBlowsAndNotWhatTheyLeftBehind(GameTestHelper h) {
        List<ServerPlayer> all = IntStream.range(0, 5).mapToObj(i -> AscendantKitTests.victim(h, new Vec3(3.5 + 2 * i, 2, 9.5))).toList();
        FirstAscendant k = stance(h, all.get(0));
        h.runAfterDelay(OPEN, () -> {
            ServerPlayer blow = all.get(0), magic = all.get(1), side = all.get(2), star = all.get(3), thorns = all.get(4);
            float before = k.getHealth();
            for (DamageSource src : List.of(blow.damageSources().playerAttack(blow), magic.damageSources().indirectMagic(magic, magic),
                    SideHits.source(side), SideHits.star(star), star.damageSources().source(DamageTypes.THORNS, thorns, thorns))) {
                k.invulnerableTime = 0;
                h.assertFalse(k.hurt(src, 10), src.getMsgId() + " is refused");
            }
            AscendantKitTests.near(h, before, k.getHealth(), "no health lost");
            CoreTests.eq(h, Set.of(blow.getUUID(), magic.getUUID()), k.riposteHitters(), "the blow and the player's own magic, nothing left behind");
            h.succeed();
        });
    }
}

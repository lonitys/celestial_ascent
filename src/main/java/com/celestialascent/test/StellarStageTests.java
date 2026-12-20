package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.armor.ArmorSets;
import com.celestialascent.armor.PlayerFx;
import com.celestialascent.core.Fx2;
import com.celestialascent.empire.Empire;
import com.celestialascent.empire.SentinelConstruct;
import com.celestialascent.evolution.Stages;
import com.celestialascent.stars.StellarAbilities;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/** The Stellar set's stage IV and V abilities (spec §2.2): Daylight Stars and Supernova, and their limits. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class StellarStageTests {
    private StellarStageTests() {}

    static final String STELLAR = "c1_stellar";

    static void wearStellar(ServerPlayer p, int stage) {
        for (String piece : List.of("helmet", "chestplate", "leggings", "boots")) {
            ItemStack s = BenchGear.enchanted(p.serverLevel(), "celestialascent:stellar_" + piece, null, 0);
            s.set(Stages.STAGE.get(), stage);
            p.setItemSlot(p.getEquipmentSlotForItem(s), s);
        }
    }

    /**
     * Daylight Stars (set stage IV): the test sets noon (the template's barrier ceiling lets the sky light through, so the
     * night sky is the time of day's), so no night sky reaches the player: set stage III calls no star; IV calls one onto
     * the attacker (8 after 10 ticks), then none for 80 ticks (a second hit 45 ticks later, past the night's 40, calls
     * none), then one again. The attacker is a husk, which the sun does not burn. One flat schedule, registered at setup.
     */
    @GameTest(template = CoreTests.FLOOR, batch = STELLAR, timeoutTicks = 160)
    public static void daylightStarsStrikeByDayAtHalfTheRate(GameTestHelper h) {
        long time = h.getLevel().getDayTime();
        h.getLevel().setDayTime(6000);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 8.5));
        Bosses2Tests.hurtable(p);
        Husk zombie = h.spawn(EntityType.HUSK, new BlockPos(6, 2, 8));
        zombie.setNoAi(true);
        h.assertFalse(StellarAbilities.underNightSky(p), "noon: no night sky");
        wearStellar(p, 3);
        p.hurt(p.damageSources().mobAttack(zombie), 1);
        h.runAfterDelay(12, () -> {
            CoreTests.eq(h, 20f, zombie.getHealth(), "set stage III: no star by day");
            wearStellar(p, 4);
            p.invulnerableTime = 0;
            p.hurt(p.damageSources().mobAttack(zombie), 1);
        });
        h.runAfterDelay(24, () -> GearScoreTests.near(h, 12, zombie.getHealth(), 1e-4, "set stage IV: a star by day, 8"));
        h.runAfterDelay(57, () -> {
            p.invulnerableTime = 0;
            p.hurt(p.damageSources().mobAttack(zombie), 1);
        });
        h.runAfterDelay(69, () -> GearScoreTests.near(h, 12, zombie.getHealth(), 1e-4, "45 ticks later: none (by day every 80)"));
        h.runAfterDelay(99, () -> {
            p.invulnerableTime = 0;
            p.hurt(p.damageSources().mobAttack(zombie), 1);
        });
        h.runAfterDelay(111, () -> {
            GearScoreTests.near(h, 4, zombie.getHealth(), 1e-4, "past 80 ticks: the next star");
            CoreTests.removePlayers(h, p);
            zombie.discard();
            h.getLevel().setDayTime(time);
            h.succeed();
        });
    }

    /**
     * Supernova (H at set stage V): 6 to every monster within 6 blocks, 3 s of Blindness and no target, none taken meanwhile;
     * a LIGHT ring of starlight; 40 s of cooldown; nothing at IV.
     */
    @GameTest(template = CoreTests.FLOOR, batch = STELLAR, timeoutTicks = 100)
    public static void supernovaBlindsTheMonstersAround(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 8.5));
        Zombie near = h.spawn(EntityType.ZOMBIE, new BlockPos(5, 2, 8)), far = h.spawn(EntityType.ZOMBIE, new BlockPos(0, 2, 8));
        near.setNoAi(true);
        far.setNoAi(true);
        near.setTarget(p);
        wearStellar(p, 4);
        ArmorSets.onKey(p, 0);
        CoreTests.eq(h, 20f, near.getHealth(), "set stage IV: H does nothing");
        wearStellar(p, 5);
        int fx = PlayerFx.sentBy(p).size();
        ArmorSets.onKey(p, 0);
        GearScoreTests.near(h, 14, near.getHealth(), 1e-4, "6 within 6 blocks");
        CoreTests.eq(h, 20f, far.getHealth(), "8 blocks off: untouched");
        h.assertTrue(near.hasEffect(MobEffects.BLINDNESS) && near.getTarget() == null, "blinded: Blindness, no target");
        near.setTarget(p);
        h.assertTrue(near.getTarget() == null, "no new target while blinded");
        h.assertTrue(PlayerFx.sentBy(p).subList(fx, PlayerFx.sentBy(p).size()).stream()
                .anyMatch(s -> s.spec().material() == Fx2.Material.LIGHT && s.spec().kind() == Fx2.Kind.DOME), "a dome of starlight");
        int after = PlayerFx.sentBy(p).size();
        near.invulnerableTime = 0;
        ArmorSets.onKey(p, 0);
        GearScoreTests.near(h, 14, near.getHealth(), 1e-4, "cooldown: no second nova");
        CoreTests.eq(h, after, PlayerFx.sentBy(p).size(), "and no second look");
        CoreTests.eq(h, 800, StellarAbilities.NOVA_COOLDOWN, "40 s");
        h.runAfterDelay(StellarAbilities.NOVA_BLIND + 1, () -> {
            near.setTarget(p);
            CoreTests.eq(h, p, near.getTarget(), "after 3 s it may target again");
            CoreTests.removePlayers(h, p);
            near.discard();
            far.discard();
            h.succeed();
        });
    }

    /**
     * The limits: a boss takes the nova's damage through its hurt, under its 8 % cap (at 50 health the cap is 4, under the
     * nova's 6), but is never blinded and keeps its target; no nova for an Ascendant wearer.
     */
    @GameTest(template = CoreTests.FLOOR, batch = STELLAR)
    public static void supernovaNeverBlindsABoss(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 8.5));
        ServerPlayer asc = Bosses2Tests.survivalPlayer(h, new Vec3(11.5, 2, 11.5));
        SentinelConstruct boss = h.spawn(Empire.SENTINEL.get(), new BlockPos(4, 2, 8));
        try {
            boss.setNoAi(true);
            boss.skipIntro();
            boss.getAttribute(Attributes.MAX_HEALTH).setBaseValue(50);
            boss.setHealth(50);
            CoreTests.eq(h, 50f, boss.getMaxHealth(), "a boss of 50 health: its cap is 4");
            boss.setTarget(p);
            wearStellar(p, 5);
            float before = boss.getHealth();
            ArmorSets.onKey(p, 0);
            float lost = before - boss.getHealth();
            h.assertTrue(lost > 0 && lost <= boss.getMaxHealth() * 0.08f + 1e-3, "the boss took the nova through its hurt, under its cap: " + lost);
            h.assertFalse(boss.hasEffect(MobEffects.BLINDNESS), "never blinded");
            CoreTests.eq(h, p, boss.getTarget(), "and keeps its target");
            TitanStageTests.wearAscendant(asc, 5);
            asc.setXRot(90);
            int fx = PlayerFx.sentBy(asc).size();
            ArmorSets.onKey(asc, 0);
            h.assertFalse(PlayerFx.sentBy(asc).subList(fx, PlayerFx.sentBy(asc).size()).stream()
                    .anyMatch(s -> s.spec().kind() == Fx2.Kind.DOME), "an Ascendant wearer's H blinks, no nova (amendment 2)");
        } finally {
            CoreTests.cleanUp(h, boss, p);
            CoreTests.removePlayers(h, asc);
        }
        h.succeed();
    }
}

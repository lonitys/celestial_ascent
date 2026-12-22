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
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.monster.hoglin.Hoglin;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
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

    static Husk husk(GameTestHelper h, int x, int z) {
        Husk k = h.spawn(EntityType.HUSK, new BlockPos(x, 2, z));
        k.setNoAi(true);
        return k;
    }

    /**
     * Daylight Stars (set stage IV): the test sets noon (the template's barrier ceiling lets the sky light through, so the
     * night sky is the time of day's), so no night sky reaches the player: set stage III calls no star; IV calls one onto
     * the attacker (8 after 10 ticks), then none for 80 ticks (a second hit 45 ticks later, past the night's 40, calls
     * none), then one again. A wearer under a roof calls none by day: the stars ask the wearer's open sky, by day as by
     * night. Then midnight: the night's rate is unchanged at set stages III and IV, a star and the next 45 ticks later (two
     * more wearers, whose stamps the day's stars left alone). The attackers are husks, which the sun does not burn. One
     * flat schedule, registered at setup; the cleanup (players, husks, the time of day) runs however the test ends.
     */
    @GameTest(template = CoreTests.FLOOR, batch = STELLAR, timeoutTicks = 200)
    public static void daylightStarsStrikeByDayAtHalfTheRate(GameTestHelper h) {
        long time = h.getLevel().getDayTime();
        h.getLevel().setDayTime(6000);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 8.5));
        ServerPlayer roofed = Bosses2Tests.survivalPlayer(h, new Vec3(13.5, 2, 2.5));
        ServerPlayer night3 = Bosses2Tests.survivalPlayer(h, new Vec3(2.5, 2, 13.5));
        ServerPlayer night4 = Bosses2Tests.survivalPlayer(h, new Vec3(13.5, 2, 13.5));
        Husk zombie = husk(h, 6, 8), underRoof = husk(h, 13, 5), byNight3 = husk(h, 2, 11), byNight4 = husk(h, 13, 11);
        TrialTestKit.afterTest(h, () -> {
            CoreTests.removePlayers(h, p, roofed, night3, night4);
            for (Husk k : List.of(zombie, underRoof, byNight3, byNight4)) k.discard();
            h.getLevel().setDayTime(time);
        });
        for (ServerPlayer q : List.of(p, roofed, night3, night4)) Bosses2Tests.hurtable(q);
        h.setBlock(new BlockPos(13, 4, 2), Blocks.STONE); // a roof over the roofed wearer's head
        h.assertFalse(StellarAbilities.underNightSky(p), "noon: no night sky");
        wearStellar(p, 3);
        wearStellar(roofed, 4);
        wearStellar(night3, 3);
        wearStellar(night4, 4);
        p.hurt(p.damageSources().mobAttack(zombie), 1);
        h.runAfterDelay(12, () -> {
            CoreTests.eq(h, 20f, zombie.getHealth(), "set stage III: no star by day");
            wearStellar(p, 4);
            p.invulnerableTime = 0;
            p.hurt(p.damageSources().mobAttack(zombie), 1);
            h.assertFalse(h.getLevel().canSeeSky(roofed.blockPosition().above()), "the roof keeps the sky off");
            roofed.hurt(roofed.damageSources().mobAttack(underRoof), 1);
        });
        h.runAfterDelay(24, () -> {
            GearScoreTests.near(h, 12, zombie.getHealth(), 1e-4, "set stage IV: a star by day, 8");
            CoreTests.eq(h, 20f, underRoof.getHealth(), "set stage IV under a roof: no star by day");
        });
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
            h.getLevel().setDayTime(18000);
            h.assertTrue(StellarAbilities.underNightSky(night3) && StellarAbilities.underNightSky(night4), "midnight: the night sky");
            night3.hurt(night3.damageSources().mobAttack(byNight3), 1);
            night4.hurt(night4.damageSources().mobAttack(byNight4), 1);
        });
        h.runAfterDelay(123, () -> {
            GearScoreTests.near(h, 12, byNight3.getHealth(), 1e-4, "set stage III by night: a star");
            GearScoreTests.near(h, 12, byNight4.getHealth(), 1e-4, "set stage IV by night: a star");
        });
        h.runAfterDelay(156, () -> {
            for (ServerPlayer q : List.of(night3, night4)) q.invulnerableTime = 0;
            night3.hurt(night3.damageSources().mobAttack(byNight3), 1);
            night4.hurt(night4.damageSources().mobAttack(byNight4), 1);
        });
        h.runAfterDelay(168, () -> {
            GearScoreTests.near(h, 4, byNight3.getHealth(), 1e-4, "set stage III, 45 ticks later: the next star (by night every 40)");
            GearScoreTests.near(h, 4, byNight4.getHealth(), 1e-4, "set stage IV, 45 ticks later: the next star (by night every 40, as at III)");
            h.succeed();
        });
    }

    /**
     * Supernova (H at set stage V): 6 to every monster within 6 blocks, 3 s of Blindness and no target, none taken meanwhile
     * (a blinded mob's target may still be dropped; a mob the nova missed takes one as ever); a herd of two hoglins (their AI
     * running; each one's brain's attack target, and the herd its sensor sees, set by hand) loses its targets too, though a
     * hoglin's hurt sets its brain's target and the herd's on whoever hurt it (HoglinAi: the nova hurts every monster first,
     * then blinds), and takes none for the 3 s, also when the player hits one again (its hurt writes its brain's target past
     * every target event; the blind's hold erases it before the hoglin's next tick); a LIGHT ring of starlight; 40 s of
     * cooldown; nothing at IV. One flat schedule, registered at setup; the cleanup runs however the test ends.
     */
    @GameTest(template = CoreTests.FLOOR, batch = STELLAR, timeoutTicks = 100)
    public static void supernovaBlindsTheMonstersAround(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 8.5));
        Zombie near = h.spawn(EntityType.ZOMBIE, new BlockPos(5, 2, 8)), far = h.spawn(EntityType.ZOMBIE, new BlockPos(0, 2, 8));
        Hoglin hoglin = h.spawn(EntityType.HOGLIN, new BlockPos(11, 2, 8)), herd = h.spawn(EntityType.HOGLIN, new BlockPos(12, 2, 11));
        List<Hoglin> hoglins = List.of(hoglin, herd);
        TrialTestKit.afterTest(h, () -> {
            CoreTests.removePlayers(h, p);
            near.discard();
            far.discard();
            for (Hoglin g : hoglins) g.discard();
        });
        near.setNoAi(true);
        far.setNoAi(true);
        near.setTarget(p);
        for (Hoglin g : hoglins) {
            g.setImmuneToZombification(true);
            g.getBrain().setMemory(MemoryModuleType.ATTACK_TARGET, p); // its target is its brain's (Mob.getTargetFromBrain)
        }
        // The herd each one's sensor sees: a hoglin's hurt calls it in on its attacker (HoglinAi.broadcastAttackTarget).
        hoglin.getBrain().setMemory(MemoryModuleType.NEAREST_VISIBLE_ADULT_HOGLINS, List.of(herd));
        herd.getBrain().setMemory(MemoryModuleType.NEAREST_VISIBLE_ADULT_HOGLINS, List.of(hoglin));
        CoreTests.eq(h, p, hoglin.getTarget(), "the hoglin targets the player");
        wearStellar(p, 4);
        ArmorSets.onKey(p, 0);
        CoreTests.eq(h, 20f, near.getHealth(), "set stage IV: H does nothing");
        wearStellar(p, 5);
        int fx = PlayerFx.sentBy(p).size();
        ArmorSets.onKey(p, 0);
        GearScoreTests.near(h, 14, near.getHealth(), 1e-4, "6 within 6 blocks");
        CoreTests.eq(h, 20f, far.getHealth(), "8 blocks off: untouched");
        h.assertTrue(near.hasEffect(MobEffects.BLINDNESS) && near.getTarget() == null, "blinded: Blindness, no target");
        for (Hoglin g : hoglins) {
            h.assertTrue(g.hasEffect(MobEffects.BLINDNESS) && g.getTarget() == null,
                    "both hoglins of the herd blinded too, their brain's attack targets dropped after every hurt: " + g.getTarget());
        }
        near.setTarget(p);
        h.assertTrue(near.getTarget() == null, "no new target while blinded");
        h.assertFalse(CommonHooks.onLivingChangeTarget(near, null, LivingChangeTargetEvent.LivingTargetType.MOB_TARGET).isCanceled(),
                "a blinded mob's target may still be dropped");
        far.setTarget(p);
        CoreTests.eq(h, p, far.getTarget(), "a mob the nova did not blind takes a target as ever");
        h.assertTrue(PlayerFx.sentBy(p).subList(fx, PlayerFx.sentBy(p).size()).stream()
                .anyMatch(s -> s.spec().material() == Fx2.Material.LIGHT && s.spec().kind() == Fx2.Kind.DOME), "a dome of starlight");
        int after = PlayerFx.sentBy(p).size();
        near.invulnerableTime = 0;
        ArmorSets.onKey(p, 0);
        GearScoreTests.near(h, 14, near.getHealth(), 1e-4, "cooldown: no second nova");
        CoreTests.eq(h, after, PlayerFx.sentBy(p).size(), "and no second look");
        CoreTests.eq(h, 800, StellarAbilities.NOVA_COOLDOWN, "40 s");
        h.runAfterDelay(20, () -> {
            for (Hoglin g : hoglins) h.assertTrue(g.getTarget() == null, "1 s on: no hoglin's brain took a new target: " + g.getTarget());
            hoglin.invulnerableTime = 0;
            hoglin.hurt(p.damageSources().playerAttack(p), 1);
            CoreTests.eq(h, p, hoglin.getTarget(), "the player hits a blinded hoglin again: its hurt writes its brain's target");
        });
        h.runAfterDelay(21, () -> {
            for (Hoglin g : hoglins) h.assertTrue(g.getTarget() == null, "a tick later the blind holds, for the herd too: " + g.getTarget());
        });
        h.runAfterDelay(StellarAbilities.NOVA_BLIND - 1, () -> {
            for (Hoglin g : hoglins) h.assertTrue(g.getTarget() == null, "nor during the whole 3 s: " + g.getTarget());
        });
        h.runAfterDelay(StellarAbilities.NOVA_BLIND + 1, () -> {
            near.setTarget(p);
            CoreTests.eq(h, p, near.getTarget(), "after 3 s it may target again");
            h.succeed();
        });
    }

    /**
     * The limits: a boss takes the nova's damage through its hurt, under its 8 % cap (at 50 health the cap is 4, under the
     * nova's 6), but is never blinded and keeps its target; no nova for an Ascendant wearer (amendment 2), by both gates:
     * its own key routing (its H blinks and never reaches its Stellar part) and the nova's own worn-set check (the Stellar
     * set's key handler, asked directly for the Ascendant wearer, as a later forward of H would ask it).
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
            new StellarAbilities().onKey(asc, 0);
            h.assertFalse(PlayerFx.sentBy(asc).subList(fx, PlayerFx.sentBy(asc).size()).stream()
                    .anyMatch(s -> s.spec().kind() == Fx2.Kind.DOME), "the nova's own check of the worn set: none for an Ascendant wearer");
        } finally {
            CoreTests.cleanUp(h, boss, p);
            CoreTests.removePlayers(h, asc);
        }
        h.succeed();
    }
}

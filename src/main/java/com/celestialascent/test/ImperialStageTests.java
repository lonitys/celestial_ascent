package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.armor.AbilityTargets;
import com.celestialascent.armor.ArmorSets;
import com.celestialascent.armor.PlayerFx;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.difficulty.BossReference;
import com.celestialascent.empire.Afterimage;
import com.celestialascent.empire.AlliedSentinel;
import com.celestialascent.empire.Empire;
import com.celestialascent.empire.ImperialAbilities;
import com.celestialascent.empire.SentinelConstruct;
import com.celestialascent.empire.ShieldDrone;
import com.celestialascent.evolution.Stages;
import com.celestialascent.weapons.WeaponAbilities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;

/** The Imperial set's stage IV and V abilities (spec §2.2): the Afterimage, Imperial Command, and their limits. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class ImperialStageTests {
    private ImperialStageTests() {}

    static final String IMPERIAL = "c1_imperial";

    static void wearImperial(ServerPlayer p, int stage) {
        for (String piece : List.of("helmet", "chestplate", "leggings", "boots")) {
            ItemStack s = BenchGear.enchanted(p.serverLevel(), "celestialascent:imperial_" + piece, null, 0);
            s.set(Stages.STAGE.get(), stage);
            p.setItemSlot(p.getEquipmentSlotForItem(s), s);
        }
    }

    static List<AlliedSentinel> sentinelsOf(GameTestHelper h, ServerPlayer p) {
        return h.getLevel().getEntitiesOfClass(AlliedSentinel.class, new AABB(p.blockPosition()).inflate(16), s -> p.getUUID().equals(s.allyOwner()));
    }

    static List<Afterimage> imagesOf(GameTestHelper h, ServerPlayer p) {
        return h.getLevel().getEntitiesOfClass(Afterimage.class, new AABB(p.blockPosition()).inflate(16), s -> p.getUUID().equals(s.allyOwner()));
    }

    /**
     * Afterimage (set stage IV): a blink leaves an image at its start; a monster that targets the player targets the image
     * from its next tick, for 3 s; the image is not saved and leaves its look through PlayerFx. The steps are registered
     * at setup, one flat schedule (LANE-GUIDE §8: never a callback registered inside a callback).
     */
    @GameTest(template = CoreTests.FLOOR, batch = IMPERIAL, timeoutTicks = 160)
    public static void afterimageLuresMonstersForThreeSeconds(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 8.5));
        Zombie zombie = h.spawn(EntityType.ZOMBIE, new BlockPos(3, 2, 3));
        zombie.setNoAi(true);
        wearImperial(p, 3);
        p.setXRot(90); // looking at the floor: the blink lands about where it starts
        ArmorSets.onKey(p, 0);
        h.assertTrue(imagesOf(h, p).isEmpty(), "set stage III: no image");
        wearImperial(p, 4);
        zombie.setTarget(p);
        int fx = PlayerFx.sentBy(p).size(), blink = ImperialAbilities.cooldown(3) + 1; // the stage III blink's cooldown waited out
        Afterimage[] image = {null};
        h.runAfterDelay(blink, () -> {
            ArmorSets.onKey(p, 0);
            List<Afterimage> images = imagesOf(h, p);
            CoreTests.eq(h, 1, images.size(), "set stage IV: one image");
            h.assertFalse(Empire.AFTERIMAGE.get().canSerialize(), "never saved");
            h.assertTrue(PlayerFx.sentBy(p).size() > fx, "its look");
            image[0] = images.get(0);
        });
        h.runAfterDelay(blink + 2, () -> CoreTests.eq(h, image[0], zombie.getTarget(), "the zombie targets the image"));
        h.runAfterDelay(blink + 2 + Afterimage.LIFE, () -> {
            h.assertTrue(image[0].isRemoved(), "gone after 3 s");
            h.assertFalse(zombie.getTarget() instanceof Afterimage && zombie.getTarget().isAlive(), "the zombie lost it");
            CoreTests.removePlayers(h, p);
            zombie.discard();
            h.succeed();
        });
    }

    /**
     * The coordinator's answer Q2: a boss's minion is a monster, no boss (decision C.5): it takes the image as its target,
     * and its target goals keep it (canAttack); its boss keeps its own; an allied sentinel is no decoy, so no minion takes it.
     */
    @GameTest(template = CoreTests.FLOOR, batch = IMPERIAL)
    public static void aBossMinionTakesTheAfterimage(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 8.5));
        SentinelConstruct boss = h.spawn(Empire.SENTINEL.get(), new BlockPos(3, 2, 12));
        boss.setNoAi(true);
        boss.skipIntro();
        ShieldDrone minion = Empire.SHIELD_DRONE.get().create(h.getLevel());
        minion.setBoss(boss);
        minion.moveTo(h.absoluteVec(new Vec3(4.5, 2, 4.5)));
        h.getLevel().addFreshEntity(minion);
        minion.setNoAi(true);
        wearImperial(p, 4);
        boss.setTarget(p);
        minion.setTarget(p);
        Afterimage image = Afterimage.leave(p);
        h.assertTrue(minion.canAttack(image), "its target goals keep the image (canAttack)");
        h.runAfterDelay(2, () -> {
            CoreTests.eq(h, image, minion.getTarget(), "the minion targets the image");
            CoreTests.eq(h, p, boss.getTarget(), "its boss keeps its target");
            minion.setTarget(null);
            minion.setTarget(Empire.ALLIED_SENTINEL.get().create(h.getLevel()));
            h.assertTrue(minion.getTarget() == null, "an allied sentinel is no decoy");
            minion.discard();
            image.discard();
            CoreTests.cleanUp(h, boss, p);
            h.succeed();
        });
    }

    /** The limits: a boss keeps its target; the image is no ally the owner can strike; an Ascendant wearer's blink leaves none. */
    @GameTest(template = CoreTests.FLOOR, batch = IMPERIAL)
    public static void afterimageNeverFoolsABoss(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 8.5));
        ServerPlayer asc = Bosses2Tests.survivalPlayer(h, new Vec3(10.5, 2, 10.5));
        SentinelConstruct boss = h.spawn(Empire.SENTINEL.get(), new BlockPos(3, 2, 12));
        boss.setNoAi(true);
        boss.skipIntro();
        wearImperial(p, 4);
        boss.setTarget(p);
        Afterimage image = Afterimage.leave(p);
        TitanStageTests.wearAscendant(asc, 5);
        asc.setXRot(90);
        ArmorSets.onKey(asc, 0);
        h.runAfterDelay(2, () -> {
            CoreTests.eq(h, p, boss.getTarget(), "the boss keeps its target");
            h.assertFalse(WeaponAbilities.strikeable(p, image), "the owner's Ender Strike never picks the image");
            h.assertFalse(image.hurt(p.damageSources().mobAttack(boss), 50), "nothing hurts the image");
            h.assertFalse(image.attackable(), "no Wither picks the image (its target selector asks attackable)");
            h.assertTrue(imagesOf(h, asc).isEmpty(), "an Ascendant wearer's blink leaves no image (amendment 2)");
            CoreTests.cleanUp(h, boss, p);
            CoreTests.removePlayers(h, asc);
            image.discard();
            h.succeed();
        });
    }

    /**
     * Imperial Command (G at set stage V): two allied sentinels beside the owner, its own, never saved; 90 s of cooldown;
     * each lives 20 s; one goes when its owner dies (its own tick sees it), one at once when its owner logs out (the
     * logout listener). A flat schedule, registered at setup.
     */
    @GameTest(template = CoreTests.FLOOR, batch = IMPERIAL)
    public static void imperialCommandCallsTwoSentinels(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 8.5));
        Bosses2Tests.hurtable(p);
        wearImperial(p, 4);
        ArmorSets.onKey(p, 1);
        h.assertTrue(sentinelsOf(h, p).isEmpty(), "set stage IV: G calls none");
        wearImperial(p, 5);
        ArmorSets.onKey(p, 1);
        List<AlliedSentinel> two = sentinelsOf(h, p);
        CoreTests.eq(h, 2, two.size(), "two sentinels");
        ArmorSets.onKey(p, 1);
        CoreTests.eq(h, 2, sentinelsOf(h, p).size(), "cooldown: no more");
        CoreTests.eq(h, 1800, ImperialAbilities.COMMAND_COOLDOWN, "90 s");
        CoreTests.eq(h, 400, AlliedSentinel.LIFE, "20 s");
        h.assertFalse(Empire.ALLIED_SENTINEL.get().canSerialize(), "never saved");
        h.assertTrue(two.get(0).getBbHeight() < 1.3f, "about 1.2 blocks tall");
        two.get(0).setLifeLeft(1);
        h.runAfterDelay(3, () -> {
            h.assertTrue(two.get(0).isRemoved(), "its life over, it goes");
            h.assertFalse(two.get(1).isRemoved(), "the other one still fights");
            p.hurt(p.damageSources().genericKill(), Float.MAX_VALUE); // dead, not logged out: the sentinel's own tick sees it
        });
        h.runAfterDelay(6, () -> {
            h.assertTrue(two.get(1).isRemoved(), "its owner dead, it goes");
            ServerPlayer q = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 4.5));
            AlliedSentinel s = Empire.ALLIED_SENTINEL.get().create(h.getLevel());
            s.setUp(q);
            s.moveTo(q.getX(), q.getY(), q.getZ());
            h.getLevel().addFreshEntity(s);
            CoreTests.removePlayers(h, p, q);
            h.assertTrue(s.isRemoved(), "its owner logged out: gone at once (the logout listener)");
            h.succeed();
        });
    }

    /**
     * The sentinel fights for its owner: a monster that targets the owner is a threat, the last mob that hurt the owner
     * comes first, and its target goal takes that one; never a player; no XP; its blow on a boss goes through the boss's
     * hurt; it is no participant of a boss's fight (the boss's group health stays as it was).
     */
    @GameTest(template = CoreTests.FLOOR, batch = IMPERIAL, timeoutTicks = 100)
    public static void theSentinelsDefendTheirOwner(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 8.5));
        Zombie zombie = h.spawn(EntityType.ZOMBIE, new BlockPos(4, 2, 8)), attacker = h.spawn(EntityType.ZOMBIE, new BlockPos(8, 2, 12));
        zombie.setNoAi(true);
        attacker.setNoAi(true);
        zombie.setTarget(p);
        SentinelConstruct boss = h.spawn(Empire.SENTINEL.get(), new BlockPos(12, 2, 12));
        boss.setNoAi(true);
        boss.skipIntro();
        boss.rescaleNow();
        float groupHealth = boss.getMaxHealth();
        AlliedSentinel s = Empire.ALLIED_SENTINEL.get().create(h.getLevel());
        s.setUp(p);
        s.moveTo(p.getX() + 1, p.getY(), p.getZ());
        h.getLevel().addFreshEntity(s);
        s.setTarget(p);
        h.assertTrue(s.getTarget() == null && !s.canAttack(p), "never a player");
        h.assertFalse(s.shouldDropExperience(), "no XP");
        CoreTests.eq(h, zombie, s.threat(), "a monster that targets its owner is a threat");
        p.setLastHurtByMob(attacker);
        CoreTests.eq(h, attacker, s.threat(), "what last hurt its owner comes first");
        float before = boss.getHealth();
        s.doHurtTarget(boss);
        float lost = before - boss.getHealth();
        h.assertTrue(lost > 0 && lost <= boss.getMaxHealth() * 0.08f + 1e-3, "its blow on a boss, through the boss's hurt: " + lost);
        boss.rescaleNow();
        GearScoreTests.near(h, groupHealth, boss.getMaxHealth(), 1e-4, "no participant of the fight: the boss's group health as it was");
        h.succeedWhen(() -> {
            CoreTests.eq(h, attacker, s.getTarget(), "it takes on what attacked its owner");
            CoreTests.cleanUp(h, boss, p);
            zombie.discard();
            attacker.discard();
            s.discard();
        });
    }

    /** Decision C.6: every boss of the ladder refuses a player's ally as its target (sentinel and image alike). */
    @GameTest(template = CoreTests.FLOOR, batch = IMPERIAL)
    public static void bossesNeverTargetAnAlly(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 8.5));
        AlliedSentinel s = Empire.ALLIED_SENTINEL.get().create(h.getLevel());
        s.setUp(p);
        Afterimage image = Empire.AFTERIMAGE.get().create(h.getLevel());
        image.setUp(p);
        List<String> problems = new ArrayList<>();
        int checked = 0;
        for (String id : BossReference.BOSSES) {
            var type = BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, id));
            if (!(type.create(h.getLevel()) instanceof CelestialBoss boss)) {
                problems.add(id + ": no boss");
                continue;
            }
            if (boss.canAttack(s) || boss.canAttack(image)) problems.add(id + " may attack an ally");
            boss.setTarget(s);
            boss.setTarget(image);
            if (boss.getTarget() != null) problems.add(id + " took an ally as its target");
            boss.discard();
            checked++;
        }
        CoreTests.eq(h, List.of(), problems, "bosses and allies");
        CoreTests.eq(h, 11, checked, "every boss of the ladder");
        CoreTests.removePlayers(h, p);
        s.discard();
        image.discard();
        h.succeed();
    }

    /** The owner's own abilities never hit its sentinel (decision C.6); a boss's blow may (its zone attacks hit allies). */
    @GameTest(template = CoreTests.FLOOR, batch = IMPERIAL, timeoutTicks = 60)
    public static void playersNeverHitTheSentinels(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 8.5));
        SentinelConstruct boss = Empire.SENTINEL.get().create(h.getLevel());
        AlliedSentinel s = Empire.ALLIED_SENTINEL.get().create(h.getLevel());
        s.setUp(p);
        s.moveTo(h.absoluteVec(new Vec3(4.5, 2, 4.5)));
        s.setNoAi(true); // it stays in the star's spot: its FollowOwner goal would walk it toward its owner
        h.getLevel().addFreshEntity(s);
        h.assertFalse(AbilityTargets.monster(p, s), "no monster to the abilities");
        h.assertFalse(WeaponAbilities.strikeable(p, s), "no Ender Strike target");
        h.assertFalse(s.hurt(p.damageSources().playerAttack(p), 5), "a player's blow is refused");
        WeaponAbilities.starfall(p, s.position(), 12);
        h.runAfterDelay(15, () -> {
            CoreTests.eq(h, s.getMaxHealth(), s.getHealth(), "a falling star spares it");
            h.assertTrue(s.hurt(p.damageSources().mobAttack(boss), 5), "a boss's blow lands");
            CoreTests.removePlayers(h, p);
            s.discard();
            boss.discard();
            h.succeed();
        });
    }
}

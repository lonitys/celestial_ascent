package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.armor.AbilityTargets;
import com.celestialascent.armor.ArmorSets;
import com.celestialascent.armor.PlayerAlly;
import com.celestialascent.armor.PlayerFx;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.difficulty.BossReference;
import com.celestialascent.core.Fx2;
import com.celestialascent.core.Fx2Hits;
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
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.monster.hoglin.Hoglin;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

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

    /** The player's allies of one kind (sentinels, images) within 16 blocks of it. */
    static <T extends Entity & PlayerAlly> List<T> alliesOf(GameTestHelper h, Class<T> type, ServerPlayer p) {
        return h.getLevel().getEntitiesOfClass(type, new AABB(p.blockPosition()).inflate(16), a -> p.getUUID().equals(a.allyOwner()));
    }

    /** Sets a block of the test, keeping the first state it had in {@code before}, for the cleanup to put back. */
    static void set(GameTestHelper h, Map<BlockPos, BlockState> before, BlockPos pos, Block block) {
        before.putIfAbsent(pos, h.getBlockState(pos));
        h.setBlock(pos, block);
    }

    /**
     * Afterimage (set stage IV): a blink leaves an image at its start; a monster that targets the player targets the image
     * from its next tick, for 3 s, and so does a mob that keeps its target in its brain (a hoglin, its AI running: its
     * brain keeps the image); the image is not saved and leaves its look through PlayerFx, three sends (its pillar of light,
     * the dust round it, its ground ring) each lasting its whole life. One image every 5 s
     * (ImperialAbilities.IMAGE_GAP): a blink 60 ticks after the image works but leaves none; a blink 100 ticks after one
     * leaves one (a second wearer: the first one's blink 60 ticks on keeps its blink cooling past 100). The steps are
     * registered at setup, one flat schedule (LANE-GUIDE §8: never a callback registered inside a callback); the cleanup
     * runs however the test ends.
     */
    @GameTest(template = CoreTests.FLOOR, batch = IMPERIAL, timeoutTicks = 200)
    public static void afterimageLuresMonstersForThreeSeconds(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 8.5));
        ServerPlayer q = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 12.5));
        Zombie zombie = h.spawn(EntityType.ZOMBIE, new BlockPos(3, 2, 3));
        zombie.setNoAi(true);
        Hoglin hoglin = h.spawn(EntityType.HOGLIN, new BlockPos(13, 2, 3));
        hoglin.setNoAi(true);
        hoglin.setImmuneToZombification(true);
        Afterimage[] image = {null, null};
        TrialTestKit.afterTest(h, () -> {
            CoreTests.removePlayers(h, p, q);
            zombie.discard();
            hoglin.discard();
            for (Afterimage i : image) if (i != null) i.discard();
        });
        wearImperial(p, 3);
        p.setXRot(90); // looking at the floor: the blink lands about where it starts
        ArmorSets.onKey(p, 0);
        h.assertTrue(alliesOf(h, Afterimage.class, p).isEmpty(), "set stage III: no image");
        wearImperial(p, 4);
        wearImperial(q, 4);
        q.setXRot(90);
        zombie.setTarget(p);
        int fx = PlayerFx.sentBy(p).size(), blink = ImperialAbilities.cooldown(3) + 1; // the stage III blink's cooldown waited out
        h.runAfterDelay(blink, () -> {
            hoglin.setNoAi(false); // its brain runs from here on
            hoglin.getBrain().setMemory(MemoryModuleType.ATTACK_TARGET, p); // its target is its brain's (Mob.getTargetFromBrain)
            CoreTests.eq(h, p, hoglin.getTarget(), "the hoglin targets the player");
            ArmorSets.onKey(p, 0);
            List<Afterimage> images = alliesOf(h, Afterimage.class, p);
            CoreTests.eq(h, 1, images.size(), "set stage IV: one image");
            h.assertFalse(Empire.AFTERIMAGE.get().canSerialize(), "never saved");
            List<Fx2.Spec> look = PlayerFx.sentBy(p).subList(fx, PlayerFx.sentBy(p).size()).stream().map(PlayerFx.Sent::spec).toList();
            CoreTests.eq(h, List.of(Fx2.Kind.BEAM, Fx2.Kind.VOLUME, Fx2.Kind.POOL), look.stream().map(Fx2.Spec::kind).toList(),
                    "its look, three sends: the pillar of light, the nebula dust round it, the ring on the ground");
            h.assertTrue(look.stream().allMatch(s -> Fx2Hits.life(s) == Afterimage.LIFE), "each as long as the image lives");
            image[0] = images.get(0);
            ArmorSets.onKey(q, 0);
            CoreTests.eq(h, 1, alliesOf(h, Afterimage.class, q).size(), "the second wearer's image");
            image[1] = alliesOf(h, Afterimage.class, q).get(0);
        });
        h.runAfterDelay(blink + 2, () -> {
            CoreTests.eq(h, image[0], zombie.getTarget(), "the zombie targets the image");
            CoreTests.eq(h, image[0], hoglin.getTarget(), "the hoglin targets the image: its brain's attack target replaced, and kept");
            hoglin.discard();
        });
        h.runAfterDelay(blink + 60, () -> {
            p.fallDistance = 5;
            ArmorSets.onKey(p, 0);
            h.assertTrue(p.fallDistance == 0, "60 ticks after the image: the blink itself works (it ends the fall)");
            h.assertTrue(alliesOf(h, Afterimage.class, p).stream().allMatch(i -> i == image[0]), "but leaves no image: one every 5 s");
        });
        h.runAfterDelay(blink + 2 + Afterimage.LIFE, () -> {
            h.assertTrue(image[0].isRemoved(), "gone after 3 s");
            h.assertFalse(zombie.getTarget() instanceof Afterimage && zombie.getTarget().isAlive(), "the zombie lost it");
        });
        h.runAfterDelay(blink + ImperialAbilities.IMAGE_GAP, () -> {
            ArmorSets.onKey(q, 0);
            List<Afterimage> images = alliesOf(h, Afterimage.class, q);
            h.assertTrue(images.size() == 1 && images.get(0) != image[1], "100 ticks after an image, a blink leaves one again: " + images);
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

    /**
     * The limits: a boss keeps its target, and so does the Wither, whose own code takes any target it is given (only the
     * lure's boss filter keeps it); the image is no ally the owner can strike; an Ascendant wearer's blink leaves none; the
     * image goes when its owner goes to another level (its tick finds no owner in its own). The cleanup (players, the boss,
     * the Wither and its boss bar, the image) runs however the test ends.
     */
    @GameTest(template = CoreTests.FLOOR, batch = IMPERIAL)
    public static void afterimageNeverFoolsABoss(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 8.5));
        ServerPlayer asc = Bosses2Tests.survivalPlayer(h, new Vec3(10.5, 2, 10.5));
        SentinelConstruct boss = h.spawn(Empire.SENTINEL.get(), new BlockPos(3, 2, 12));
        boss.setNoAi(true);
        boss.skipIntro();
        WitherBoss wither = EntityType.WITHER.create(h.getLevel());
        wither.moveTo(h.absoluteVec(new Vec3(13.5, 2, 4.5)));
        wither.setNoAi(true); // no skulls, no broken blocks, no heads picking targets of their own
        h.getLevel().addFreshEntity(wither);
        wearImperial(p, 4);
        boss.setTarget(p);
        wither.setTarget(p);
        Afterimage image = Afterimage.leave(p);
        TrialTestKit.afterTest(h, () -> {
            CoreTests.cleanUp(h, boss, p);
            CoreTests.removePlayers(h, asc);
            wither.discard();
            image.discard();
        });
        TitanStageTests.wearAscendant(asc, 5);
        asc.setXRot(90);
        ArmorSets.onKey(asc, 0);
        h.runAfterDelay(2, () -> {
            CoreTests.eq(h, p, boss.getTarget(), "the boss keeps its target");
            CoreTests.eq(h, p, wither.getTarget(), "the Wither keeps its target (the lure passes over every boss)");
            h.assertFalse(WeaponAbilities.strikeable(p, image), "the owner's Ender Strike never picks the image");
            h.assertFalse(image.hurt(p.damageSources().mobAttack(boss), 50), "nothing hurts the image");
            h.assertFalse(image.attackable(), "no Wither picks the image (its target selector asks attackable)");
            h.assertTrue(alliesOf(h, Afterimage.class, asc).isEmpty(), "an Ascendant wearer's blink leaves no image (amendment 2)");
            h.assertFalse(image.isRemoved(), "the image still there");
            p.teleportTo(h.getLevel().getServer().getLevel(Level.NETHER), 0.5, 100, 0.5, 0f, 0f); // its owner to another level
        });
        h.runAfterDelay(4, () -> {
            h.assertTrue(image.isRemoved(), "its owner in another level: the image goes");
            h.succeed();
        });
    }

    /**
     * Imperial Command (G at set stage V): two allied sentinels beside the owner, its own, never saved; 90 s of cooldown;
     * 30 blocks off their owner (more than 24) they come over, each to a free spot of its own beside it, never into the
     * wall that stands one block off the owner on both sides. Each to a spot of its own also when both draw the same random
     * columns (their random sources seeded alike: the second passes over the first one's spot). With the owner boxed in
     * (no free spot 2 to 3 blocks off it) one 30 blocks off stays where it is and walks: it paths to its owner. Each lives
     * 20 s; one goes when its owner dies (its own tick sees it), one at once when its owner logs out (the logout listener),
     * and its image with it. A flat schedule, registered at setup; the cleanup (players, sentinels, blocks) runs however
     * the test ends.
     */
    @GameTest(template = CoreTests.FLOOR, batch = IMPERIAL)
    public static void imperialCommandCallsTwoSentinels(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 8.5));
        Bosses2Tests.hurtable(p);
        ServerPlayer[] late = {null};
        List<AlliedSentinel> two = new ArrayList<>();
        Map<BlockPos, BlockState> before = new HashMap<>();
        TrialTestKit.afterTest(h, () -> {
            CoreTests.removePlayers(h, p);
            if (late[0] != null) CoreTests.removePlayers(h, late[0]);
            for (AlliedSentinel s : two) s.discard();
            before.forEach(h::setBlock);
        });
        for (int x = 9; x <= 10; x++) { // where a sentinel set down one block off on x and z would stand
            for (int y = 1; y <= 3; y++) {
                for (int z = 9; z <= 10; z++) set(h, before, new BlockPos(x, y, z), Blocks.STONE);
            }
        }
        wearImperial(p, 4);
        ArmorSets.onKey(p, 1);
        h.assertTrue(alliesOf(h, AlliedSentinel.class, p).isEmpty(), "set stage IV: G calls none");
        wearImperial(p, 5);
        ArmorSets.onKey(p, 1);
        two.addAll(alliesOf(h, AlliedSentinel.class, p));
        CoreTests.eq(h, 2, two.size(), "two sentinels");
        ArmorSets.onKey(p, 1);
        CoreTests.eq(h, 2, alliesOf(h, AlliedSentinel.class, p).size(), "cooldown: no more");
        CoreTests.eq(h, 1800, ImperialAbilities.COMMAND_COOLDOWN, "90 s");
        CoreTests.eq(h, 400, AlliedSentinel.LIFE, "20 s");
        h.assertFalse(Empire.ALLIED_SENTINEL.get().canSerialize(), "never saved");
        h.assertTrue(two.get(0).getBbHeight() < 1.3f, "about 1.2 blocks tall");
        for (AlliedSentinel s : two) s.moveTo(s.getX(), s.getY() + 30, s.getZ()); // 30 blocks off their owner
        Vec3 pad = h.absoluteVec(new Vec3(2.5, 32, 2.5)); // 30 blocks over the floor, on a block of its own
        h.runAfterDelay(10, () -> {
            for (AlliedSentinel s : two) {
                h.assertTrue(s.distanceTo(p) < 5, "30 blocks off, it came over beside its owner: " + s.position());
                h.assertTrue(h.getLevel().noCollision(s), "into free space, not into the wall: " + s.position());
            }
            h.assertFalse(two.get(0).getBoundingBox().intersects(two.get(1).getBoundingBox()), "each to a spot of its own");
            for (AlliedSentinel s : two) {
                s.moveTo(s.getX(), s.getY() + 30, s.getZ());
                s.getRandom().setSeed(SPOT_SEED); // both draw the same columns, in the same order
            }
            h.assertTrue(two.get(0).comeOver(p) && two.get(1).comeOver(p), "with the same columns drawn, both find a spot");
            h.assertFalse(two.get(0).getBoundingBox().intersects(two.get(1).getBoundingBox()),
                    "the second passes over the first one's spot: " + two.get(0).position() + ", " + two.get(1).position());
            two.get(0).setLifeLeft(1);
        });
        h.runAfterDelay(13, () -> {
            h.assertTrue(two.get(0).isRemoved(), "its life over, it goes");
            h.assertFalse(two.get(1).isRemoved(), "the other one still fights");
            AlliedSentinel s = two.get(1);
            set(h, before, BlockPos.containing(h.relativeVec(pad)).below(), Blocks.STONE);
            s.moveTo(pad.x, pad.y, pad.z);
            BlockPos at = BlockPos.containing(h.relativeVec(p.position()));
            for (int dx = -3; dx <= 3; dx++) { // the owner boxed in: every spot 2 to 3 blocks off, two high
                for (int dz = -3; dz <= 3; dz++) {
                    if (Math.abs(dx) < 2 && Math.abs(dz) < 2) continue;
                    for (int dy = 0; dy <= 1; dy++) set(h, before, at.offset(dx, dy, dz), Blocks.STONE);
                }
            }
            h.assertFalse(s.comeOver(p), "boxed in: no spot beside its owner");
            h.assertTrue(s.position().distanceTo(pad) < 1e-6, "so it stays where it is");
        });
        h.runAfterDelay(13 + 2 * AlliedSentinel.REPATH + 2, () -> {
            AlliedSentinel s = two.get(1);
            h.assertTrue(s.position().distanceTo(pad) < 0.1 && s.distanceTo(p) > AlliedSentinel.CATCH_UP,
                    "no spot, no coming over: still 30 blocks off, " + s.position());
            CoreTests.eq(h, p.blockPosition(), s.getNavigation().getTargetPos(), "it walks: it paths to its owner");
            p.hurt(p.damageSources().genericKill(), Float.MAX_VALUE); // dead, not logged out: the sentinel's own tick sees it
        });
        h.runAfterDelay(13 + 2 * AlliedSentinel.REPATH + 5, () -> {
            h.assertTrue(two.get(1).isRemoved(), "its owner dead, it goes");
            ServerPlayer q = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 4.5));
            late[0] = q;
            AlliedSentinel s = Empire.ALLIED_SENTINEL.get().create(h.getLevel());
            s.setUp(q);
            s.moveTo(q.getX(), q.getY(), q.getZ());
            h.getLevel().addFreshEntity(s);
            two.add(s);
            Afterimage image = Afterimage.leave(q);
            CoreTests.removePlayers(h, p, q);
            h.assertTrue(s.isRemoved(), "its owner logged out: gone at once (the logout listener)");
            h.assertTrue(image.isRemoved(), "and its image with it");
            h.succeed();
        });
    }

    /** The seed both sentinels draw their spots with in {@link #imperialCommandCallsTwoSentinels}. */
    static final long SPOT_SEED = 20261220L;

    /**
     * The sentinel fights for its owner: a monster that targets the owner is a threat, so is one its owner's image lured,
     * a wolf after its owner is none (no monster); the last monster that hurt the owner comes first, and its target goal
     * takes that one; never a player; no XP; its blow on a boss goes through the boss's hurt, under its 8 % cap (a blow of
     * 20 on a boss of 50 health: at most 4); it is no participant of a boss's fight (the boss's group health stays as it was).
     */
    @GameTest(template = CoreTests.FLOOR, batch = IMPERIAL, timeoutTicks = 100)
    public static void theSentinelsDefendTheirOwner(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 8.5));
        Zombie zombie = h.spawn(EntityType.ZOMBIE, new BlockPos(4, 2, 8)), attacker = h.spawn(EntityType.ZOMBIE, new BlockPos(8, 2, 12));
        zombie.setNoAi(true);
        attacker.setNoAi(true);
        zombie.setTarget(p);
        Wolf wolf = h.spawn(EntityType.WOLF, new BlockPos(11, 2, 6));
        wolf.setNoAi(true);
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
        Afterimage image = Afterimage.leave(p);
        zombie.setTarget(image);
        CoreTests.eq(h, zombie, s.threat(), "so is one its owner's image lured (still after the owner)");
        image.discard();
        zombie.setTarget(null);
        wolf.setTarget(p);
        h.assertTrue(s.threat() == null, "a wolf after its owner is no monster: no threat");
        wolf.discard();
        zombie.setTarget(p);
        p.setLastHurtByMob(attacker);
        CoreTests.eq(h, attacker, s.threat(), "what last hurt its owner comes first");
        boss.getAttribute(Attributes.MAX_HEALTH).setBaseValue(50);
        boss.setHealth(50);
        CoreTests.eq(h, 50f, boss.getMaxHealth(), "a boss of 50 health: its cap is 4");
        s.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(20); // a blow far above the cap
        float before = boss.getHealth();
        s.doHurtTarget(boss);
        float lost = before - boss.getHealth();
        h.assertTrue(lost > 0 && lost <= 50 * 0.08f + 1e-3, "its blow of 20 on a boss, through the boss's hurt: held to the cap of 4: " + lost);
        s.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(AlliedSentinel.DAMAGE);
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

package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.BossAi;
import com.celestialascent.boss.BossAttack;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.effects.GroundedEffect;
import com.celestialascent.stars.Stars;
import com.celestialascent.titans.Titans;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.entity.projectile.ThrownTrident;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * AI rules (boss overhaul, spec 1.8): ranged cheese (gap closer or projectile ward), flying targets (grounded) and hiding
 * (the hook, breaking cover). The test floor's stone is at y 1; bosses stand in it (they cannot path there), players on it
 * at y 2 or in the air above. The GameTest mock player always reports creative, so the rules' targets are real survival
 * players ({@link Bosses2Tests#survivalPlayer}).
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class AiRuleTests {
    private AiRuleTests() {}

    private static final String BATCH = "boss_ai_rules";

    /**
     * The one target each boss of these tests may have. The tests of a batch run side by side, and a boss would turn to
     * the nearest survival player, which can be another test's.
     */
    private static final Map<Entity, LivingEntity> PINNED = new ConcurrentHashMap<>();

    /** Keeps a pinned boss on its target: any other target change is cancelled. */
    @EventBusSubscriber(modid = CelestialAscent.MODID)
    public static final class Pins {
        private Pins() {}

        @SubscribeEvent
        public static void onTarget(LivingChangeTargetEvent e) {
            LivingEntity pinned = PINNED.get(e.getEntity());
            if (pinned != null && e.getNewAboutToBeSetTarget() != pinned) e.setCanceled(true);
        }
    }

    /** Keeps a boss on one target for the rest of its test (FrostTitanTests uses it too); {@link #unpin} at the end. */
    static void pin(Entity boss, LivingEntity target) {
        PINNED.put(boss, target);
    }

    static void unpin(Entity boss) {
        PINNED.remove(boss);
    }

    /** A boss without an intro at {@code at}, whose only target is {@code p} (which stays healthy). */
    private static CelestialBoss boss(GameTestHelper h, EntityType<? extends CelestialBoss> type, BlockPos at, ServerPlayer p) {
        CelestialBoss boss = h.spawn(type, at);
        boss.skipIntro();
        pin(boss, p);
        boss.setTarget(p);
        h.onEachTick(() -> {
            p.setHealth(p.getMaxHealth());
            p.clearFire();
            p.setTicksFrozen(0);
            if (boss.isAlive()) boss.setTarget(p);
        });
        return boss;
    }

    /**
     * Puts every attack of the boss's own on a long cooldown, so only what a test starts (or a rule asks for) runs. Its
     * anti-air moves stay free: the flying rule asks for them, and their own check keeps them for targets in the air.
     */
    static void idle(CelestialBoss boss) {
        for (BossAttack a : boss.moveset()) {
            if (!a.isAntiAir()) boss.setCooldown(a, 100_000);
        }
    }

    /** An arrow of {@code owner} at a position relative to the test, flying along {@code dir} at 2 blocks a tick. */
    private static Arrow arrow(GameTestHelper h, net.minecraft.world.entity.LivingEntity owner, Vec3 relative, Vec3 dir, ItemStack weapon) {
        Arrow a = new Arrow(h.getLevel(), owner, new ItemStack(Items.ARROW), weapon);
        a.setPos(h.absoluteVec(relative));
        a.shoot(dir.x, dir.y, dir.z, 2.0f, 0);
        h.getLevel().addFreshEntity(a);
        return a;
    }

    /** A survival player flying ({@code abilities.flying}) at {@code relative}. */
    private static ServerPlayer flyer(GameTestHelper h, Vec3 relative) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, relative);
        p.getAbilities().mayfly = true;
        p.getAbilities().flying = true;
        p.onUpdateAbilities();
        return p;
    }

    /** The player shoots the boss: an arrow's damage, past the boss's hurt cooldown. */
    private static void arrowHit(CelestialBoss boss, ServerPlayer p, float damage) {
        Arrow arrow = new Arrow(boss.level(), p, new ItemStack(Items.ARROW), null);
        boss.invulnerableTime = 0;
        boss.hurt(boss.damageSources().arrow(arrow, p), damage);
    }

    /** Five arrows from the player, one per tick from tick {@code from}: little damage, far from a stagger. */
    private static void volley(GameTestHelper h, CelestialBoss boss, ServerPlayer p, int from) {
        for (int i = 0; i < 5; i++) {
            int n = i;
            h.runAfterDelay(from + n, () -> arrowHit(boss, p, 2f));
        }
    }

    /** The end of a test: the boss is unpinned and discarded, the player leaves. */
    private static void done(GameTestHelper h, CelestialBoss boss, ServerPlayer p) {
        unpin(boss);
        CoreTests.cleanUp(h, boss, p);
    }

    private static boolean grounded(ServerPlayer p) {
        return p.hasEffect(GroundedEffect.GROUNDED);
    }

    private static void clearDrops(GameTestHelper h, AABB around) {
        for (ItemEntity d : h.getLevel().getEntitiesOfClass(ItemEntity.class, around)) d.discard();
        for (ExperienceOrb o : h.getLevel().getEntitiesOfClass(ExperienceOrb.class, around)) o.discard();
    }

    // ------------------------------------------------------------------ ranged cheese

    /**
     * A survival player 16 blocks away hits the boss with 5 arrows: within 40 ticks the boss answers. Its gap closers are
     * on cooldown, so the answer is its projectile ward (FrostTitanTests has the gap closer's answer). One arrow alone is
     * no cheese.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 80, batch = BATCH)
    public static void rangedCheeseTriggersAnswer(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(1.5, 2, 2.5));
        CelestialBoss boss = boss(h, Titans.FROST_TITAN.get(), new BlockPos(13, 1, 13), p);
        for (BossAttack a : boss.moveset()) {
            if (a.isGapCloser()) boss.setCooldown(a, 100_000);
        }
        long[] answered = {-1};
        h.onEachTick(() -> {
            BossAttack a = boss.currentAttack();
            if (answered[0] < 0 && (boss.isWarded() || (a != null && a.isGapCloser()))) answered[0] = h.getTick();
        });
        h.runAfterDelay(2, () -> {
            h.assertTrue(boss.distanceTo(p) > 15.5, "the player is 16 blocks away, was " + boss.distanceTo(p));
            arrowHit(boss, p, 2f);
        });
        h.runAfterDelay(25, () -> h.assertFalse(boss.isWarded(), "one arrow alone raises no ward"));
        volley(h, boss, p, 30);
        h.runAfterDelay(74, () -> {
            h.assertTrue(answered[0] >= 30 && answered[0] <= 74, "the boss answered within 40 ticks of the volley, at tick " + answered[0]);
            h.assertTrue(boss.isWarded() || boss.ai().wardCooldownLeft() > 0, "with its gap closer on cooldown, the boss raised its ward");
            done(h, boss, p);
            h.succeed();
        });
    }

    /**
     * A boss with a gap closer uses it rather than the ward, but never cuts its running attack short for it: the gap
     * closer waits until that attack is over, then comes first.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 120, batch = BATCH)
    public static void rangedCheeseWaitsForTheRunningAttack(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(1.5, 2, 2.5));
        CelestialBoss boss = boss(h, Titans.FROST_TITAN.get(), new BlockPos(13, 1, 13), p);
        List<String> started = new ArrayList<>();
        int[] longEnded = {-1};
        BossAttack lunge = BossAttack.of("test_lunge").gapCloser().range(0, 64).cooldown(200).windup(5).active(1).noAnimation()
                .onStart((b, t, i) -> started.add("test_lunge@" + h.getTick()));
        BossAttack slow = BossAttack.of("test_slow").windup(50).active(1).noAnimation()
                .onEnd((b, t, i) -> longEnded[0] = (int) h.getTick());
        for (BossAttack a : boss.moveset()) {
            if (a.isGapCloser()) boss.setCooldown(a, 100_000); // the boss's own (frozen_grasp): the test's lunge answers
        }
        boss.addAttack(lunge);
        h.runAfterDelay(1, () -> boss.forceAttack(slow, p));
        volley(h, boss, p, 3);
        h.runAfterDelay(30, () -> {
            h.assertTrue(boss.currentAttack() == slow, "the running attack goes on, was " + boss.currentAttack());
            CoreTests.eq(h, List.of(), started, "gap closer starts while the attack runs");
            h.assertTrue(boss.ai().pendingAttack() == lunge, "the gap closer waits, was " + boss.ai().pendingAttack());
        });
        h.runAfterDelay(70, () -> {
            h.assertTrue(longEnded[0] > 0, "the long attack ended");
            CoreTests.eq(h, List.of("test_lunge@" + (longEnded[0] + 1)), started, "gap closer starts");
            h.assertFalse(boss.isWarded(), "no ward when the gap closer could answer");
            done(h, boss, p);
            h.succeed();
        });
    }

    /**
     * The projectile ward reflects: an arrow shot at a warded boss flies back the way it came and belongs to the boss,
     * which takes no damage. The ward lasts 60 ticks, then cannot rise again during its cooldown.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 160, batch = BATCH)
    public static void wardReflectsArrows(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(3.5, 2, 3.5)); // out of the arrow's way back
        CelestialBoss boss = boss(h, Titans.FROST_TITAN.get(), new BlockPos(12, 1, 13), p);
        BossClock clock = BossClock.of(h, boss);
        Arrow[] arrow = {null};
        Vec3[] shot = {null};
        float[] health = {0};
        clock.at(2, () -> {
            h.assertTrue(boss.ai().raiseWard(), "the ward rises");
            h.assertTrue(boss.isWarded(), "warded");
            h.assertFalse(boss.ai().raiseWard(), "a second ward while it is up");
            health[0] = boss.getHealth();
            Vec3 from = new Vec3(boss.getX() - 6, boss.getY() + boss.getBbHeight() * 0.5, boss.getZ());
            Arrow a = new Arrow(h.getLevel(), p, new ItemStack(Items.ARROW), null);
            a.setPos(from);
            a.shoot(1, 0, 0, 2.0f, 0);
            shot[0] = a.getDeltaMovement();
            h.getLevel().addFreshEntity(a);
            arrow[0] = a;
        });
        clock.at(9, () -> {
            Arrow a = arrow[0];
            h.assertTrue(a.getOwner() == boss, "the reflected arrow belongs to the boss, owner " + a.getOwner());
            h.assertTrue(a.getDeltaMovement().x < 0, "it flies back, velocity " + a.getDeltaMovement() + " (shot " + shot[0] + ")");
            h.assertTrue(a.getX() < boss.getX() - boss.getBbWidth() / 2, "it is outside the boss again, at " + a.position());
            CoreTests.eq(h, health[0], boss.getHealth(), "the boss's health");
            a.discard();
        });
        clock.at(2 + BossAi.WARD_TICKS + 4, () -> {
            h.assertFalse(boss.isWarded(), "the ward drops after " + BossAi.WARD_TICKS + " ticks");
            h.assertTrue(boss.ai().wardCooldownLeft() > 0, "its cooldown runs");
            h.assertFalse(boss.ai().raiseWard(), "no new ward during the cooldown");
            done(h, boss, p);
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ flying targets

    /**
     * A survival player flying 8 blocks above the floor: within 120 ticks the ground boss grounds it with an anti-air
     * move (the Frost Titan's own icicle volley). Flight goes off, Slow Falling goes.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 140, batch = BATCH, skyAccess = true)
    public static void flyingTargetGetsGrounded(GameTestHelper h) {
        ServerPlayer p = flyer(h, new Vec3(8.5, 10, 3.5));
        p.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 2000));
        CelestialBoss boss = boss(h, Titans.FROST_TITAN.get(), new BlockPos(8, 1, 13), p);
        boolean[] antiAir = {false};
        h.onEachTick(() -> {
            if (boss.currentAttack() != null && boss.currentAttack().isAntiAir()) antiAir[0] = true;
        });
        h.succeedWhen(() -> {
            h.assertTrue(grounded(p), "grounded");
            h.assertTrue(antiAir[0], "by an anti-air move");
            h.assertFalse(p.getAbilities().flying, "no longer flying");
            h.assertFalse(p.hasEffect(MobEffects.SLOW_FALLING), "Slow Falling is gone");
            h.assertTrue(h.getTick() <= 120, "within 120 ticks, at " + h.getTick());
            done(h, boss, p);
        });
    }

    /**
     * A ground boss without an anti-air move of its own answers a flier with the framework's grounding pulse: the AI's
     * flying rule chooses it, nothing forces it. Every boss of the mod has its own anti-air move now, so the boss is a
     * {@link TestBoss} (a ground boss with one short melee attack and no anti-air, registered nowhere).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = BATCH, skyAccess = true)
    public static void groundingPulseWithoutOwnAntiAir(GameTestHelper h) {
        ServerPlayer p = flyer(h, new Vec3(8.5, 10, 3.5));
        TestBoss boss = new TestBoss(h.getLevel());
        Vec3 at = h.absoluteVec(Vec3.atBottomCenterOf(new BlockPos(8, 1, 13)));
        boss.moveTo(at.x, at.y, at.z, 180, 0);
        boss.skipIntro();
        h.getLevel().addFreshEntity(boss);
        h.assertTrue(boss.moveset().stream().noneMatch(BossAttack::isAntiAir), "the test boss has no anti-air move");
        pin(boss, p);
        boss.setTarget(p);
        h.onEachTick(() -> {
            p.setHealth(p.getMaxHealth());
            if (boss.isAlive()) boss.setTarget(p);
        });
        boolean[] pulsed = {false};
        int[] firstTick = {-1};
        h.onEachTick(() -> {
            if (firstTick[0] < 0 && boss.tickCount > 0) firstTick[0] = (int) h.getTick();
            if (boss.currentAttack() == BossAi.GROUNDING_PULSE) pulsed[0] = true;
        });
        h.succeedWhen(() -> {
            h.assertTrue(grounded(p), "grounded");
            h.assertTrue(pulsed[0], "by the grounding pulse");
            h.assertFalse(p.getAbilities().flying, "no longer flying");
            // Within 120 of the boss's own ticks: it may start ticking late (a fresh chunk's entities load in wall time).
            h.assertTrue(h.getTick() - firstTick[0] <= 120, "within 120 boss ticks, at " + (h.getTick() - firstTick[0]));
            done(h, boss, p);
        });
    }

    /** A player more than 6 blocks up without flying counts as airborne only after 60 ticks there. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 160, batch = BATCH, skyAccess = true)
    public static void highTargetGroundedAfterThreeSeconds(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 10, 3.5));
        CelestialBoss boss = boss(h, Titans.FROST_TITAN.get(), new BlockPos(8, 1, 13), p);
        h.runAfterDelay(2, () -> near(h, 8, BossAi.heightAboveGround(p), "height above the floor"));
        h.runAfterDelay(50, () -> {
            h.assertFalse(grounded(p), "not grounded before 60 ticks up there");
            h.assertTrue(boss.ai().pendingAttack() == null && boss.currentAttack() != BossAi.GROUNDING_PULSE, "no anti-air yet");
        });
        h.runAfterDelay(52, () -> h.succeedWhen(() -> {
            h.assertTrue(grounded(p), "grounded after 60 ticks up there");
            done(h, boss, p);
        }));
    }

    /** A flying boss does not ground a flying target: it chases instead. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 80, batch = BATCH, skyAccess = true)
    public static void flyingBossChasesInstead(GameTestHelper h) {
        ServerPlayer p = flyer(h, new Vec3(8.5, 10, 3.5));
        CelestialBoss boss = boss(h, Stars.SERAPH.get(), new BlockPos(8, 3, 13), p);
        h.runAfterDelay(70, () -> {
            h.assertFalse(grounded(p), "the seraph did not ground the flier");
            CoreTests.eq(h, 0, boss.ai().airTicks(), "its air timer");
            done(h, boss, p);
            h.succeed();
        });
    }

    /**
     * Grounded stops a survival player's glide on the next tick and switches off flight; a creative player keeps
     * gliding. Without the effect the glide goes on (the test player has no client to land it).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 20, batch = BATCH, skyAccess = true)
    public static void groundedStopsGliding(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 9, 4.5));
        ServerPlayer creative = h.makeMockServerPlayerInLevel();
        creative.moveTo(h.absoluteVec(new Vec3(10.5, 9, 4.5)));
        for (ServerPlayer s : List.of(p, creative)) {
            s.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.ELYTRA));
            s.startFallFlying();
        }
        h.runAfterDelay(3, () -> {
            h.assertTrue(p.isFallFlying() && creative.isFallFlying(), "both glide without the effect");
            for (ServerPlayer s : List.of(p, creative)) {
                s.addEffect(new MobEffectInstance(GroundedEffect.GROUNDED, BossAi.GROUNDED_TICKS));
            }
        });
        h.runAfterDelay(4, () -> {
            h.assertFalse(p.isFallFlying(), "the grounded player stopped gliding on the next tick");
            h.assertTrue(creative.isFallFlying(), "the creative player is not affected");
            p.getAbilities().mayfly = true;
            p.getAbilities().flying = true;
        });
        h.runAfterDelay(5, () -> {
            h.assertFalse(p.getAbilities().flying, "flight goes off while grounded");
            for (ServerPlayer s : List.of(p, creative)) h.getLevel().getServer().getPlayerList().remove(s);
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ hiding

    /** A survival player walled in: the hiding rule calls the boss's hook within 100 ticks. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 120, batch = BATCH)
    public static void hiddenTargetTriggersHook(GameTestHelper h) {
        for (int x = 1; x <= 3; x++) {
            for (int z = 1; z <= 3; z++) {
                for (int y = 2; y <= 4; y++) {
                    if (x != 2 || z != 2 || y == 4) h.setBlock(new BlockPos(x, y, z), Blocks.STONE);
                }
            }
        }
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(2.5, 2, 2.5));
        CelestialBoss boss = boss(h, Titans.FROST_TITAN.get(), new BlockPos(12, 1, 12), p);
        idle(boss); // the answer waits for a running attack (hidingWaitsForTheRunningAttack)
        h.runAfterDelay(3, () -> h.assertFalse(boss.hasLineOfSight(p), "the walls hide the player"));
        h.succeedWhen(() -> {
            h.assertTrue(boss.ai().hiddenAnswers() >= 1, "the hook fired");
            h.assertTrue(h.getTick() <= 100, "within 100 ticks, at " + h.getTick());
            done(h, boss, p);
        });
    }

    /**
     * breakCover opens the wall between the boss and its target through arena edits (line of sight is back), and the
     * wall comes back, block for block, when the boss dies.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 220, batch = BATCH)
    public static void breakCoverIsRestored(GameTestHelper h) {
        List<BlockPos> wall = new ArrayList<>();
        for (int z = 5; z <= 11; z++) {
            for (int y = 2; y <= 7; y++) {
                BlockPos at = new BlockPos(7, y, z);
                h.setBlock(at, Blocks.STONE_BRICKS);
                wall.add(h.absolutePos(at));
            }
        }
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(2.5, 2, 8.5));
        CelestialBoss boss = boss(h, Titans.FROST_TITAN.get(), new BlockPos(12, 1, 8), p);
        ServerLevel level = h.getLevel();
        h.runAfterDelay(2, () -> {
            Vec3 bossAt = boss.position();
            h.assertFalse(boss.hasLineOfSight(p), "the wall hides the player");
            h.assertTrue(boss.breakCover(p), "the cover breaks");
            h.assertTrue(boss.hasLineOfSight(p), "line of sight is back");
            h.assertTrue(boss.arena().count() >= 1 && boss.arena().count() <= BossAi.COVER_MAX_BLOCKS,
                    "a short tunnel through arena edits, " + boss.arena().count() + " blocks");
            h.assertTrue(boss.position().distanceTo(bossAt) < 0.01, "the boss did not teleport");
            long open = wall.stream().filter(w -> level.getBlockState(w).isAir()).count();
            CoreTests.eq(h, (long) boss.arena().count(), open, "wall blocks opened");
            boss.kill();
        });
        h.runAfterDelay(5 + CelestialBoss.DEATH_TICKS, () -> {
            h.assertTrue(boss.isRemoved(), "the death scene is over");
            for (BlockPos w : wall) h.assertTrue(level.getBlockState(w).is(Blocks.STONE_BRICKS), "the wall is back at " + w);
            clearDrops(h, new AABB(h.absolutePos(BlockPos.ZERO)).inflate(24));
            int quiet = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
            for (BlockPos w : wall) level.setBlock(w, Blocks.AIR.defaultBlockState(), quiet);
            done(h, boss, p);
            h.succeed();
        });
    }

    /** When the cover cannot be broken (bedrock is protected), breakCover teleports the boss next to the target instead. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 20, batch = BATCH)
    public static void breakCoverFallsBackToTeleport(GameTestHelper h) {
        List<BlockPos> wall = new ArrayList<>();
        for (int z = 5; z <= 11; z++) {
            for (int y = 2; y <= 7; y++) {
                BlockPos at = new BlockPos(7, y, z);
                h.setBlock(at, Blocks.BEDROCK);
                wall.add(h.absolutePos(at));
            }
        }
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(2.5, 2, 8.5));
        CelestialBoss boss = boss(h, Titans.FROST_TITAN.get(), new BlockPos(12, 1, 8), p);
        h.runAfterDelay(2, () -> {
            h.assertTrue(boss.breakCover(p), "it answered");
            CoreTests.eq(h, 0, boss.arena().count(), "edits: bedrock cannot be opened");
            h.assertTrue(boss.distanceTo(p) < 5, "the boss teleported next to the player, " + boss.distanceTo(p) + " away");
            for (BlockPos w : wall) h.assertTrue(h.getLevel().getBlockState(w).is(Blocks.BEDROCK), "the wall stands at " + w);
            int quiet = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
            for (BlockPos w : wall) h.getLevel().setBlock(w, Blocks.AIR.defaultBlockState(), quiet);
            done(h, boss, p);
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ who and when

    /**
     * A creative player is far away, shoots the boss, flies 8 blocks up and hides behind a wall, all at once: no rule
     * reacts (no ward, no grounding, no hook, no teleport, no timers).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 140, batch = BATCH, skyAccess = true)
    public static void creativeIsIgnored(GameTestHelper h) {
        for (int z = 4; z <= 11; z++) {
            for (int y = 5; y <= 9; y++) h.setBlock(new BlockPos(7, y, z), Blocks.STONE);
        }
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        p.moveTo(h.absoluteVec(new Vec3(1.5, 10, 2.5)));
        p.getAbilities().flying = true;
        CelestialBoss boss = boss(h, Titans.FROST_TITAN.get(), new BlockPos(13, 1, 13), p);
        Vec3[] bossAt = {null};
        List<String> problems = new ArrayList<>();
        h.onEachTick(() -> {
            if (boss.isWarded()) problems.add("warded at " + h.getTick());
            if (boss.currentAttack() == BossAi.GROUNDING_PULSE) problems.add("grounding pulse at " + h.getTick());
            if (boss.ai().pendingAttack() != null) problems.add("pending " + boss.ai().pendingAttack().id + " at " + h.getTick());
            if (boss.ai().airTicks() > 0 || boss.ai().hiddenTicks() > 0) problems.add("timers running at " + h.getTick());
        });
        h.runAfterDelay(3, () -> {
            bossAt[0] = boss.position();
            h.assertTrue(p.isCreative(), "the mock player is creative");
            h.assertFalse(boss.hasLineOfSight(p), "the wall hides the player");
            h.assertTrue(boss.distanceTo(p) > 12, "the player is far away");
        });
        volley(h, boss, p, 5);
        volley(h, boss, p, 40);
        h.runAfterDelay(130, () -> {
            CoreTests.eq(h, List.of(), problems, "reactions to a creative player");
            h.assertFalse(grounded(p), "not grounded");
            h.assertTrue(p.getAbilities().flying, "still flying");
            CoreTests.eq(h, 0, boss.ai().hiddenAnswers(), "hiding hook calls");
            // Horizontally: a boss stands in the test floor and settles into it over its first ticks.
            h.assertTrue(boss.position().subtract(bossAt[0]).horizontalDistance() < 0.5,
                    "the boss did not teleport, moved from " + bossAt[0] + " to " + boss.position());
            for (int z = 4; z <= 11; z++) {
                for (int y = 5; y <= 9; y++) h.setBlock(new BlockPos(7, y, z), Blocks.AIR);
            }
            done(h, boss, p);
            h.succeed();
        });
    }

    /**
     * The rules wait during a scene and while the boss is staggered: one boss changes stage (TRANSITION), another is
     * staggered (which also drops its ward), each with a survival player flying 8 blocks up. Neither rule's timer runs,
     * nothing is asked for and no one is grounded until the pause is over; afterwards both players are grounded.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 300, batch = BATCH, skyAccess = true)
    public static void aiPausedInScenesAndStagger(GameTestHelper h) {
        ServerPlayer pa = flyer(h, new Vec3(3.5, 10, 2.5)), pb = flyer(h, new Vec3(12.5, 10, 2.5));
        CelestialBoss scene = boss(h, Titans.FROST_TITAN.get(), new BlockPos(3, 1, 13), pa);
        CelestialBoss staggered = boss(h, Titans.FROST_TITAN.get(), new BlockPos(12, 1, 13), pb);
        staggered.getAttribute(Attributes.ARMOR).setBaseValue(0);
        staggered.getAttribute(Attributes.ARMOR_TOUGHNESS).setBaseValue(0);
        BossClock clock = new BossClock(h, () -> scene.tickCount <= staggered.tickCount ? scene : staggered);
        List<String> problems = new ArrayList<>();
        int[] paused = {0, 0};
        h.onEachTick(() -> {
            Object[][] pairs = {{scene, pa, scene.inScene(), 0}, {staggered, pb, staggered.isStaggered(), 1}};
            for (Object[] pair : pairs) {
                CelestialBoss b = (CelestialBoss) pair[0];
                ServerPlayer p = (ServerPlayer) pair[1];
                if (!(Boolean) pair[2]) continue;
                paused[(Integer) pair[3]]++;
                String who = b == scene ? "in the scene" : "while staggered";
                if (b.ai().airTicks() > 0) problems.add("air timer " + who + " at " + h.getTick());
                if (b.ai().pendingAttack() != null) problems.add("request " + who + " at " + h.getTick());
                if (b.currentAttack() != null) problems.add("attack " + b.currentAttack().id + " " + who + " at " + h.getTick());
                if (grounded(p)) problems.add("grounded " + who + " at " + h.getTick());
                if (b.isWarded()) problems.add("warded " + who + " at " + h.getTick());
            }
        });
        clock.at(1, () -> {
            scene.setHealth(scene.getMaxHealth() * 0.6f); // its next AI tick begins the stage change
            h.assertTrue(staggered.ai().raiseWard(), "the second boss raises its ward");
            staggered.invulnerableTime = 0;
            staggered.hurt(staggered.damageSources().playerAttack(pb), (float) (0.09 * staggered.effectiveMaxHealth()));
            staggered.addPoise(CelestialBoss.POISE_SHARE);
        });
        clock.at(4, () -> {
            h.assertTrue(scene.inScene(), "the first boss is changing stage");
            h.assertTrue(staggered.isStaggered(), "the second boss is staggered");
            h.assertFalse(staggered.isWarded(), "the stagger dropped the ward");
        });
        clock.at(210, () -> {
            h.assertTrue(paused[0] >= CelestialBoss.TRANSITION_TICKS - 2, "watched the scene, " + paused[0] + " ticks");
            h.assertTrue(paused[1] >= CelestialBoss.STAGGER_TICKS - 2, "watched the stagger, " + paused[1] + " ticks");
            CoreTests.eq(h, List.of(), problems, "the rules during the pauses");
            h.assertTrue(grounded(pa), "the first player is grounded after the scene");
            h.assertTrue(grounded(pb), "the second player is grounded after the stagger");
            unpin(scene);
            scene.discard();
            done(h, staggered, pa);
            h.getLevel().getServer().getPlayerList().remove(pb);
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ review fixes

    /**
     * Levitation (a boss's own attack may lift a player, like the Ender Colossus's shulker barrage) is no flight: a
     * levitating player 8 blocks up is not grounded, and its air timer does not run. Flight still counts at once.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = BATCH, skyAccess = true)
    public static void levitationIsNoFlight(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 10, 3.5));
        p.addEffect(new MobEffectInstance(MobEffects.LEVITATION, 1000));
        CelestialBoss boss = boss(h, Titans.FROST_TITAN.get(), new BlockPos(8, 1, 13), p);
        idle(boss);
        List<String> problems = new ArrayList<>();
        h.onEachTick(() -> {
            if (h.getTick() > 100) return;
            if (grounded(p)) problems.add("grounded at " + h.getTick());
            if (boss.ai().airTicks() > 0) problems.add("air timer at " + h.getTick());
            if (boss.currentAttack() == BossAi.GROUNDING_PULSE) problems.add("grounding pulse at " + h.getTick());
        });
        h.runAfterDelay(100, () -> {
            CoreTests.eq(h, List.of(), problems, "reactions to a levitating player");
            p.getAbilities().mayfly = true;
            p.getAbilities().flying = true;
        });
        h.runAfterDelay(101, () -> h.succeedWhen(() -> {
            h.assertTrue(grounded(p), "a levitating player who flies is grounded");
            h.assertTrue(h.getTick() <= 140, "soon, at " + h.getTick());
            done(h, boss, p);
        }));
    }

    /**
     * Pulled out of the sky, nothing dies of the fall: a pig grounded 22 blocks up lands with at most the capped damage
     * (8 of its 10 health; its fall starts afresh at the pull), while the same fall without the effect kills a pig.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 100, batch = BATCH, skyAccess = true)
    public static void groundedFallIsNotLethal(GameTestHelper h) {
        CelestialBoss boss = h.spawn(Titans.FROST_TITAN.get(), new BlockPos(3, 1, 8));
        boss.skipIntro();
        Pig pulled = h.spawn(EntityType.PIG, new Vec3(12.5, 24, 8.5)), free = h.spawn(EntityType.PIG, new Vec3(12.5, 24, 3.5));
        float cap = GroundedEffect.MAX_FALL - 3;
        CoreTests.eq(h, 8f, cap, "the capped landing damage (4 hearts)");
        h.runAfterDelay(1, () -> {
            pulled.fallDistance = 20;
            BossAi.groundTarget(boss, pulled);
            CoreTests.eq(h, 0f, pulled.fallDistance, "the fall starts afresh at the pull");
            h.assertTrue(pulled.getDeltaMovement().y < -1, "pulled down, " + pulled.getDeltaMovement());
        });
        h.runAfterDelay(70, () -> {
            h.assertTrue(pulled.onGround(), "the pulled pig landed, at " + pulled.position());
            h.assertTrue(pulled.isAlive() && pulled.getHealth() >= pulled.getMaxHealth() - cap,
                    "the pulled pig lost at most " + cap + ", has " + pulled.getHealth() + " of " + pulled.getMaxHealth());
            h.assertTrue(!free.isAlive() || free.getHealth() < pulled.getMaxHealth() - cap, "the same fall without the effect hurts more");
            boss.discard();
            pulled.discard();
            free.discard();
            clearDrops(h, new AABB(h.absolutePos(BlockPos.ZERO)).inflate(24));
            h.succeed();
        });
    }

    /**
     * The hiding rule's answer waits for the running attack: the target is hidden for long enough during a long attack,
     * yet the hook fires only on the tick after it ends, and once.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 180, batch = BATCH)
    public static void hidingWaitsForTheRunningAttack(GameTestHelper h) {
        for (int x = 1; x <= 3; x++) {
            for (int z = 1; z <= 3; z++) {
                for (int y = 2; y <= 4; y++) {
                    if (x != 2 || z != 2 || y == 4) h.setBlock(new BlockPos(x, y, z), Blocks.STONE);
                }
            }
        }
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(2.5, 2, 2.5));
        CelestialBoss boss = boss(h, Titans.FROST_TITAN.get(), new BlockPos(12, 1, 12), p);
        idle(boss);
        long[] ended = {-1}, answered = {-1};
        int[] answersAtEnd = {-1};
        BossAttack slow = BossAttack.of("test_slow").windup(119).active(1).noAnimation().onEnd((b, t, i) -> {
            ended[0] = h.getTick();
            answersAtEnd[0] = b.ai().hiddenAnswers();
        });
        h.runAfterDelay(1, () -> boss.forceAttack(slow, p));
        h.onEachTick(() -> {
            if (answered[0] < 0 && boss.ai().hiddenAnswers() > 0) answered[0] = h.getTick();
        });
        h.runAfterDelay(110, () -> {
            h.assertTrue(boss.currentAttack() == slow, "the long attack still runs");
            CoreTests.eq(h, 0, boss.ai().hiddenAnswers(), "hook calls during the attack");
            h.assertTrue(boss.ai().hideRequested(), "the answer waits");
            CoreTests.eq(h, BossAi.HIDDEN_TICKS, boss.ai().hiddenTicks(), "the hidden timer stops at the threshold");
        });
        h.runAfterDelay(140, () -> {
            h.assertTrue(ended[0] > 0, "the long attack ended");
            CoreTests.eq(h, 0, answersAtEnd[0], "hook calls up to the attack's end");
            // The boss's next tick answers. The per-tick poll runs before the entities tick, so it may see it a tick late.
            h.assertTrue(answered[0] - ended[0] >= 1 && answered[0] - ended[0] <= 2,
                    "the hook fired right after the attack: ended at " + ended[0] + ", seen at " + answered[0]);
            CoreTests.eq(h, 1, boss.ai().hiddenAnswers(), "hook calls");
            done(h, boss, p);
            h.succeed();
        });
    }

    /**
     * A loyalty trident reflected by the ward belongs to the boss on its way back, then to its thrower again once it has
     * hit something (here a wall behind the throw), and its loyalty draws it back to them, not to the boss. Thrown
     * gently, with the wall well inside the floor: a trident stuck in a wall keeps its speed, and as its loyalty frees it,
     * it coasts on through the wall before it turns; a fast one left the floor into a chunk that need not tick (where it
     * froze, by the test's place in the grid).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 100, batch = BATCH)
    public static void loyaltyTridentReturnsToThrower(GameTestHelper h) {
        for (int z = 6; z <= 11; z++) {
            for (int y = 2; y <= 6; y++) h.setBlock(new BlockPos(6, y, z), Blocks.STONE);
        }
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(6.5, 2, 3.5));
        CelestialBoss boss = boss(h, Titans.FROST_TITAN.get(), new BlockPos(13, 1, 8), p);
        idle(boss);
        ThrownTrident[] trident = {null};
        h.runAfterDelay(2, () -> {
            h.assertTrue(boss.ai().raiseWard(), "the ward rises");
            ItemStack stack = new ItemStack(Items.TRIDENT);
            stack.enchant(h.getLevel().registryAccess().registryOrThrow(Registries.ENCHANTMENT).getHolderOrThrow(Enchantments.LOYALTY), 3);
            ThrownTrident t = new ThrownTrident(h.getLevel(), p, stack);
            t.setPos(h.absoluteVec(new Vec3(10, 3.5, 8.5)));
            t.shoot(1, 0, 0, 1.2f, 0);
            h.getLevel().addFreshEntity(t);
            trident[0] = t;
        });
        h.runAfterDelay(7, () -> {
            h.assertTrue(trident[0].getOwner() == boss, "on its way back it is the boss's, owner " + trident[0].getOwner());
            h.assertTrue(trident[0].getDeltaMovement().x < 0, "it flies back, " + trident[0].getDeltaMovement());
        });
        // Loyalty pulls a returning trident toward its owner's eyes; the test player never picks it up (it does not tick
        // like a client's player), so it swings around them. Its first approach shows where it is drawn.
        double[] returning = {-1, 0, Double.MAX_VALUE}; // first tick seen returning, distance then, closest since
        h.onEachTick(() -> {
            ThrownTrident t = trident[0];
            if (t == null || !t.isNoPhysics()) return;
            double d = t.position().distanceTo(p.getEyePosition());
            if (returning[0] < 0) {
                returning[0] = h.getTick();
                returning[1] = d;
            }
            returning[2] = Math.min(returning[2], d);
        });
        h.runAfterDelay(6, () -> h.succeedWhen(() -> {
            ThrownTrident t = trident[0];
            h.assertTrue(t.getOwner() == p, "it is the thrower's again, owner " + t.getOwner());
            h.assertTrue(t.isNoPhysics(), "its loyalty brings it back");
            h.assertTrue(returning[0] > 0 && h.getTick() >= returning[0] + 10, "returning for 10 ticks");
            h.assertTrue(returning[2] < returning[1] - 2, "it closed in on the thrower: from " + returning[1] + " to " + returning[2]);
            t.discard();
            for (int z = 6; z <= 11; z++) {
                for (int y = 2; y <= 6; y++) h.setBlock(new BlockPos(6, y, z), Blocks.AIR);
            }
            done(h, boss, p);
        }));
    }

    /**
     * The boss's own projectile (one the ward sent back, coming home) is an ally's: the ward lets it through, and its
     * damage adds neither poise nor ranged evidence.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 100, batch = BATCH)
    public static void ownProjectileAddsNoPoise(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(3.5, 2, 3.5));
        CelestialBoss boss = boss(h, Titans.FROST_TITAN.get(), new BlockPos(12, 1, 8), p);
        BossClock clock = BossClock.of(h, boss);
        idle(boss);
        boss.getAttribute(Attributes.ARMOR).setBaseValue(0);
        float[] health = {0};
        Arrow[] arrow = {null};
        clock.at(2, () -> {
            h.assertTrue(boss.isAlly(boss) && !boss.isAlly(p), "the boss is its own ally, the player is not");
            h.assertTrue(boss.ai().raiseWard(), "the ward rises");
            health[0] = boss.getHealth();
            arrow[0] = arrow(h, boss, new Vec3(6.5, 3.5, 8.5), new Vec3(1, 0, 0), null);
            h.assertTrue(boss.isAlly(arrow[0]), "its own arrow is an ally");
        });
        clock.at(10, () -> {
            h.assertTrue(boss.getHealth() < health[0], "its own arrow went through the ward and hit it");
            CoreTests.eq(h, 0f, boss.poise(), "poise from its own arrow");
            CoreTests.eq(h, 0, boss.ai().projectileHits(), "ranged evidence from its own arrow");
            arrow[0].discard();
            done(h, boss, p);
            h.succeed();
        });
    }

    /** Piercing arrows and a multishot volley bounce off the ward like any arrow: all reversed, all the boss's, no damage. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 100, batch = BATCH)
    public static void wardReflectsPiercingAndMultishot(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(3.5, 2, 3.5));
        CelestialBoss boss = boss(h, Titans.FROST_TITAN.get(), new BlockPos(12, 1, 8), p);
        BossClock clock = BossClock.of(h, boss);
        idle(boss);
        List<Arrow> arrows = new ArrayList<>();
        float[] health = {0};
        clock.at(2, () -> {
            h.assertTrue(boss.ai().raiseWard(), "the ward rises");
            health[0] = boss.getHealth();
            ItemStack crossbow = new ItemStack(Items.CROSSBOW);
            crossbow.enchant(h.getLevel().registryAccess().registryOrThrow(Registries.ENCHANTMENT).getHolderOrThrow(Enchantments.PIERCING), 4);
            Arrow piercing = arrow(h, p, new Vec3(6.5, 3.5, 8.5), new Vec3(1, 0, 0), crossbow);
            h.assertTrue(piercing.getPierceLevel() > 0, "the crossbow's arrow pierces");
            arrows.add(piercing);
            for (double dz : new double[]{-0.08, 0, 0.08}) arrows.add(arrow(h, p, new Vec3(6.5, 3, 8.5), new Vec3(1, 0, dz), null));
        });
        clock.at(9, () -> {
            for (Arrow a : arrows) {
                h.assertTrue(a.getOwner() == boss, "a reflected arrow is the boss's, owner " + a.getOwner());
                h.assertTrue(a.getDeltaMovement().x < 0, "it flies back, " + a.getDeltaMovement());
                a.discard();
            }
            CoreTests.eq(h, health[0], boss.getHealth(), "the boss's health");
            done(h, boss, p);
            h.succeed();
        });
    }

    private static void near(GameTestHelper h, double expected, double actual, String what) {
        if (Math.abs(expected - actual) > 1e-4) h.fail(what + ": expected " + expected + " but was " + actual);
    }
}

package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.abyss.Abyss;
import com.celestialascent.armor.ArmorSets;
import com.celestialascent.armor.PlayerFx;
import com.celestialascent.armor.PlayerStamps;
import com.celestialascent.ascendant.SkyBinding;
import com.celestialascent.boss.BossKnockback;
import com.celestialascent.boss.SafePush;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.effects.GroundedEffect;
import com.celestialascent.empire.Empire;
import com.celestialascent.empire.SentinelConstruct;
import com.celestialascent.evolution.build.Build;
import com.celestialascent.evolution.build.Parts;
import com.celestialascent.evolution.perk.BootsPerks;
import com.celestialascent.evolution.perk.PerkId;
import com.celestialascent.evolution.perk.PerkValues;
import com.celestialascent.evolution.perk.Perks;
import com.celestialascent.trial.TrialRun;
import com.celestialascent.trial.TrialTimings;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.vehicle.Minecart;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.ScaffoldingBlock;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * The boots' perks (spec §3.2, §3.3; decisions E, B.13, C.6, C.7, G.5; answer Q2), each on its own. The common mixins
 * are proven on this server's own travel and cobweb; Double Jump through its payload's server method (mock players
 * have no channel); both air perks under a bound sky (the seam, and one real Zenith run) and while Grounded.
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class BootsPerkTests {
    private BootsPerkTests() {}

    static final String BOOTS = "c2_boots";
    /** A real Zenith run's arena on its own far grid (182). */
    static final String BOOTS_ZENITH = "c2_boots_zenith";

    /** Imperial boots at {@code stage} with these perks chosen. */
    private static ItemStack boots(int stage, PerkId... perks) {
        return BuildTestKit.piece(Empire.BOOTS.get(), stage, perks);
    }

    /** The health {@code p} loses to a fall of {@code blocks} from full health (vanilla's landing: LivingFallEvent, then the damage). */
    private static float fall(ServerPlayer p, float blocks) {
        p.setHealth(p.getMaxHealth());
        p.invulnerableTime = 0;
        float before = p.getHealth();
        p.causeFallDamage(blocks, 1f, p.damageSources().fall());
        return before - p.getHealth();
    }

    /** The landing event of a fall of {@code blocks}, as the build's listeners leave it. */
    private static LivingFallEvent landing(ServerPlayer p, float blocks) {
        return NeoForge.EVENT_BUS.post(new LivingFallEvent(p, blocks, 1f));
    }

    /** A client's first move off the ground: one tick of gravity down. */
    private static final double FIRST_FALL = -SafePush.GRAVITY * SafePush.VERTICAL_DRAG;

    /** {@code p} stands on the ground one tick and falls off it the next, as the server's ticks see a step off an edge. */
    private static void stepOff(ServerPlayer p) {
        stands(p);
        p.setKnownMovement(new Vec3(0, FIRST_FALL, 0));
        p.setDeltaMovement(0, FIRST_FALL, 0);
        falls(p);
        nextTick(p);
    }

    /** A tick of {@code p} on the ground, its fall forgotten, as after its client's packet from there. */
    private static void stands(ServerPlayer p) {
        p.setOnGround(true);
        p.resetFallDistance();
        nextTick(p);
    }

    /** {@code p}'s client has reported its first fall off the ground. */
    private static void falls(ServerPlayer p) {
        p.setOnGround(false);
        p.fallDistance = (float) -FIRST_FALL;
    }

    /** A real tick's order: the tracker has sent the last one's motion and taken its mark back, then {@code p} ticks. */
    private static void nextTick(ServerPlayer p) {
        p.hurtMarked = false;
        BuildTestKit.tick(p);
    }

    /** Whether {@code p}'s gravity is 0, Air Step's hover, or {@code plain}. */
    private static void hovers(GameTestHelper h, ServerPlayer p, boolean want, double plain, String what) {
        GearScoreTests.near(h, want ? 0 : plain, p.getAttributeValue(Attributes.GRAVITY), 1e-9, what);
    }

    private static void moves(GameTestHelper h, ServerPlayer p, Vec3 want, String what) {
        h.assertTrue(p.getDeltaMovement().distanceTo(want) < 1e-6, what + ": " + p.getDeltaMovement() + ", not " + want);
    }

    /**
     * The height of a jump with {@code speed}, as LivingEntity.travel flies it: each tick it moves by its speed, then the
     * speed loses the gravity and keeps the vertical drag.
     */
    private static double apex(double speed) {
        double y = 0, top = 0;
        for (int t = 0; t < 60; t++) {
            y += speed;
            top = Math.max(top, y);
            speed = (speed - SafePush.GRAVITY) * SafePush.VERTICAL_DRAG;
        }
        return top;
    }

    /** Light Foot (decision C.9): +0.5 step height from the table's item modifier, a full block; the other option none. */
    @GameTest(template = CoreTests.FLOOR, batch = BOOTS)
    public static void lightFootRaisesTheStepHeight(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 4.5));
        try {
            double base = p.getAttributeValue(Attributes.STEP_HEIGHT);
            BuildTestKit.wear(p, boots(2, PerkId.LIGHT_FOOT));
            BuildTestKit.apply(p);
            GearScoreTests.near(h, base + PerkValues.LIGHT_FOOT, p.getAttributeValue(Attributes.STEP_HEIGHT), 1e-9, "+0.5 step height");
            h.assertTrue(p.getAttributeValue(Attributes.STEP_HEIGHT) >= 1, "the wearer walks up a full block");
            h.assertFalse(Parts.hasBehaviour(PerkId.LIGHT_FOOT), "the table's item modifier alone");
            BuildTestKit.wear(p, boots(2, PerkId.SOFT_LANDING));
            BuildTestKit.apply(p);
            GearScoreTests.near(h, base, p.getAttributeValue(Attributes.STEP_HEIGHT), 1e-9, "the stage's other option: none");
        } finally {
            CoreTests.removePlayers(h, p);
        }
        h.succeed();
    }

    /**
     * Soft Landing (decision B.13): a landing's damage multiplier halved, its distance as it was. A 13-block fall takes 5
     * instead of 10. While Grounded nothing: Grounded's landing keeps its damage.
     */
    @GameTest(template = CoreTests.FLOOR, batch = BOOTS)
    public static void softLandingHalvesFallDamage(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 4.5));
        Bosses2Tests.hurtable(p);
        try {
            BuildTestKit.wear(p, boots(2, PerkId.LIGHT_FOOT));
            GearScoreTests.near(h, 10, fall(p, 13), 1e-4, "without it: a 13-block fall takes 10");
            BuildTestKit.wear(p, boots(2, PerkId.SOFT_LANDING));
            LivingFallEvent e = landing(p, 13);
            GearScoreTests.near(h, PerkValues.SOFT_LANDING, e.getDamageMultiplier(), 1e-6, "half the fall damage");
            GearScoreTests.near(h, 13, e.getDistance(), 1e-6, "the fall as it was");
            GearScoreTests.near(h, 5, fall(p, 13), 1e-4, "a 13-block fall takes 5");
            p.addEffect(new MobEffectInstance(GroundedEffect.GROUNDED, 100));
            GearScoreTests.near(h, 1, landing(p, 13).getDamageMultiplier(), 1e-9, "Grounded: nothing");
        } finally {
            p.removeEffect(GroundedEffect.GROUNDED);
            CoreTests.removePlayers(h, p);
        }
        h.succeed();
    }

    /**
     * Spring (adaptation P7): vanilla's jump flown as LivingEntity.travel flies it reaches 1.25 blocks; with +0.163 jump
     * strength one block higher. The boots' jump strength is the player's plus that, from the table's item modifier.
     */
    @GameTest(template = CoreTests.FLOOR, batch = BOOTS)
    public static void springJumpsOneBlockHigher(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 4.5));
        try {
            double base = p.getAttributeBaseValue(Attributes.JUMP_STRENGTH);
            GearScoreTests.near(h, 1.25, apex(base), 0.01, "a plain jump: 1.25 blocks (the ballistic's check)");
            GearScoreTests.near(h, PerkValues.SPRING_BLOCKS, apex(base + PerkValues.SPRING) - apex(base), 0.01, "+0.163: one block higher");
            BuildTestKit.wear(p, boots(3, PerkId.LIGHT_FOOT, PerkId.SPRING));
            BuildTestKit.apply(p);
            GearScoreTests.near(h, base + PerkValues.SPRING, p.getAttributeValue(Attributes.JUMP_STRENGTH), 1e-9, "the boots' jump strength");
            GearScoreTests.near(h, apex(base) + PerkValues.SPRING_BLOCKS, apex(p.getAttributeValue(Attributes.JUMP_STRENGTH)), 0.01,
                    "the wearer jumps a block higher");
            h.assertFalse(Parts.hasBehaviour(PerkId.SPRING), "the table's item modifier alone");
        } finally {
            CoreTests.removePlayers(h, p);
        }
        h.succeed();
    }

    /**
     * Sure Footing (decision C.6): movement efficiency 1.0 (soul sand, honey). Ground no more slippery than plain ground,
     * for a wearer only. A cobweb holds no wearer, while a berry bush and powder snow still do. Both common mixins work on
     * this server: on ice the wearer slows as on plain ground, and a cobweb leaves the wearer's fall as it was (the slide
     * comes first: a cobweb's hold would stop the plain player's next move).
     */
    @GameTest(template = CoreTests.FLOOR, batch = BOOTS)
    public static void sureFootingIgnoresIceAndCobwebs(GameTestHelper h) {
        for (int x = 2; x <= 10; x++) {
            h.setBlock(new BlockPos(x, 0, 4), Blocks.ICE);
            h.setBlock(new BlockPos(x, 0, 10), Blocks.ICE);
        }
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 1, 4.5));
        ServerPlayer q = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 1, 10.5));
        Zombie z = ArmorPerkKit.zombie(h, new BlockPos(12, 1, 7));
        try {
            BuildTestKit.wear(p, boots(3, PerkId.LIGHT_FOOT, PerkId.SURE_FOOTING));
            BuildTestKit.wear(q, boots(3, PerkId.LIGHT_FOOT, PerkId.SPRING));
            BuildTestKit.apply(p);
            BuildTestKit.apply(q);
            GearScoreTests.near(h, PerkValues.SURE_FOOTING_EFFICIENCY, p.getAttributeValue(Attributes.MOVEMENT_EFFICIENCY), 1e-9,
                    "soul sand and honey: full movement efficiency");
            GearScoreTests.near(h, PerkValues.SURE_FOOTING_FRICTION, BootsPerks.friction(p, 0.98f), 1e-6, "ice no more slippery than plain ground");
            GearScoreTests.near(h, 0.6, BootsPerks.friction(p, 0.6f), 1e-6, "plain ground as it is");
            GearScoreTests.near(h, 0.98, BootsPerks.friction(q, 0.98f), 1e-6, "without the perk: ice");
            GearScoreTests.near(h, 0.98, BootsPerks.friction(z, 0.98f), 1e-6, "a zombie: ice");
            h.assertTrue(BootsPerks.ignoresStuck(p, Blocks.COBWEB.defaultBlockState()), "a cobweb holds no wearer");
            h.assertFalse(BootsPerks.ignoresStuck(p, Blocks.SWEET_BERRY_BUSH.defaultBlockState()), "a berry bush still does");
            h.assertFalse(BootsPerks.ignoresStuck(p, Blocks.POWDER_SNOW.defaultBlockState()), "powder snow still does");
            h.assertFalse(BootsPerks.ignoresStuck(q, Blocks.COBWEB.defaultBlockState()), "without the perk: the cobweb holds");
            // The slide first: a cobweb's hold (Entity.stuckSpeedMultiplier) stops the next move dead, so the plain player
            // must not have been in one before it slides.
            for (ServerPlayer s : List.of(p, q)) {
                s.setOnGround(true);
                s.setDeltaMovement(0.3, 0, 0);
                s.doTick(); // vanilla's travel on the server: the ground's friction slows the slide
            }
            double wearer = p.getDeltaMovement().x, plain = q.getDeltaMovement().x;
            h.assertTrue(plain > 0.2, "on ice a plain player keeps sliding: " + plain);
            GearScoreTests.near(h, PerkValues.SURE_FOOTING_FRICTION / 0.98, wearer / plain, 0.02,
                    "the friction mixin: the wearer slows on ice as on plain ground (" + wearer + " against " + plain + ")");
            p.fallDistance = 5;
            p.makeStuckInBlock(Blocks.COBWEB.defaultBlockState(), new Vec3(0.25, 0.05, 0.25));
            GearScoreTests.near(h, 5, p.fallDistance, 1e-6, "the web mixin: a cobweb leaves the wearer as it was");
            q.fallDistance = 5;
            q.makeStuckInBlock(Blocks.COBWEB.defaultBlockState(), new Vec3(0.25, 0.05, 0.25));
            GearScoreTests.near(h, 0, q.fallDistance, 1e-6, "without the perk: stuck (its fall reset)");
        } finally {
            z.discard();
            CoreTests.removePlayers(h, p, q);
        }
        h.succeed();
    }

    /**
     * Stomper (decisions E, C.8): a landing from under 4 blocks does nothing. From 6.5 blocks it strikes each monster
     * within 3 blocks for 3 (a block beyond 3), a boss too through its hurt, never one farther off, and shows its ring and
     * its dust. It deals at most 8, and strikes while the wearer is Grounded too.
     */
    @GameTest(template = CoreTests.FLOOR, batch = BOOTS)
    public static void stomperStrikesMonstersOnALanding(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 8.5));
        Zombie near = ArmorPerkKit.zombie(h, new BlockPos(10, 2, 8)), side = ArmorPerkKit.zombie(h, new BlockPos(6, 2, 7));
        Zombie far = ArmorPerkKit.zombie(h, new BlockPos(14, 2, 14));
        SentinelConstruct boss = ArmorPerkKit.boss(h, new BlockPos(8, 2, 11));
        try {
            BuildTestKit.wear(p, boots(4, PerkId.LIGHT_FOOT, PerkId.SPRING, PerkId.STOMPER));
            int fx = PlayerFx.sentBy(p).size();
            landing(p, 3.9f);
            GearScoreTests.near(h, 20, near.getHealth(), 1e-6, "a fall under 4 blocks strikes nothing");
            CoreTests.eq(h, fx, PlayerFx.sentBy(p).size(), "and shows nothing");
            float bossBefore = boss.getHealth();
            landing(p, 6.5f);
            GearScoreTests.near(h, 17, near.getHealth(), 1e-4, "6.5 blocks: 3 damage (a block beyond 3)");
            GearScoreTests.near(h, 17, side.getHealth(), 1e-4, "every monster within 3 blocks");
            GearScoreTests.near(h, 20, far.getHealth(), 1e-6, "one beyond 3 blocks: nothing");
            h.assertTrue(boss.getHealth() < bossBefore, "a boss too, through its hurt");
            h.assertTrue(PlayerFx.sentBy(p).size() >= fx + 2, "the ring and its dust");
            near.setHealth(20);
            landing(p, 30);
            GearScoreTests.near(h, 20 - PerkValues.STOMPER_MAX, near.getHealth(), 1e-4, "at most 8");
            p.addEffect(new MobEffectInstance(GroundedEffect.GROUNDED, 100));
            landing(p, 6.5f);
            GearScoreTests.near(h, 20 - PerkValues.STOMPER_MAX - 3, near.getHealth(), 1e-4, "Grounded: 3 more all the same (B.13 names the fall perks only)");
        } finally {
            near.discard();
            side.discard();
            far.discard();
            p.removeEffect(GroundedEffect.GROUNDED);
            CoreTests.cleanUp(h, boss, p);
        }
        h.succeed();
    }

    /**
     * Featherfall (decision B.13; answer Q2): 5 blocks off a landing's distance, never below 0. A fall of 8 blocks takes
     * nothing, one of 9 something. While Grounded, nothing. A full Titan set at stage IV with Featherfall boots: the
     * sprinting jump's landing still strides (TitanAbilities.onLand at NORMAL sees the real fall before the build's fall
     * at LOW shortens it), and Featherfall still shortens a landing on those boots.
     */
    @GameTest(template = CoreTests.FLOOR, batch = BOOTS)
    public static void featherfallTakesFiveBlocksOffAFall(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 4.5));
        Bosses2Tests.hurtable(p);
        Husk husk = ArmorPerkKit.husk(h, new BlockPos(6, 2, 4));
        try {
            BuildTestKit.wear(p, boots(4, PerkId.LIGHT_FOOT, PerkId.SPRING, PerkId.FEATHERFALL));
            GearScoreTests.near(h, 10 - PerkValues.FEATHERFALL, landing(p, 10).getDistance(), 1e-6, "5 blocks off the fall");
            GearScoreTests.near(h, 0, landing(p, 3).getDistance(), 1e-9, "never below 0");
            GearScoreTests.near(h, 0, fall(p, PerkValues.FEATHERFALL_SAFE), 1e-9, "a fall of 8 blocks: no damage");
            h.assertTrue(fall(p, PerkValues.FEATHERFALL_SAFE + 1) > 0, "a fall of 9 hurts");
            p.addEffect(new MobEffectInstance(GroundedEffect.GROUNDED, 100));
            GearScoreTests.near(h, 10, landing(p, 10).getDistance(), 1e-6, "Grounded: nothing");
            p.removeEffect(GroundedEffect.GROUNDED);
            TitanStageTests.wearTitan(p, 4); // un-infused: the Stride's plain ring
            ItemStack feet = p.getItemBySlot(EquipmentSlot.FEET);
            for (PerkId id : List.of(PerkId.LIGHT_FOOT, PerkId.SPRING, PerkId.FEATHERFALL)) Perks.set(feet, id.stage, id.option);
            p.setHealth(p.getMaxHealth());
            p.setSprinting(true);
            int fx = PlayerFx.sentBy(p).size();
            TitanStageTests.land(p); // a sprinting jump's landing, 1.25 blocks, through the bus
            h.assertTrue(PlayerFx.sentBy(p).size() > fx && husk.getHealth() < husk.getMaxHealth(),
                    "a Titan set at IV with Featherfall boots: the sprinting landing's Stride fires (its ring; the husk at " + husk.getHealth() + ")");
            GearScoreTests.near(h, Math.max(0, 1.25f - PerkValues.FEATHERFALL), landing(p, 1.25f).getDistance(), 1e-9,
                    "Featherfall still shortens the landing on the Titan boots"); // the Stride's 1 s gap: no second stride
        } finally {
            husk.discard();
            p.removeEffect(GroundedEffect.GROUNDED);
            CoreTests.removePlayers(h, p);
        }
        h.succeed();
    }

    /**
     * Double Jump (decisions E, C.7): the payload's server method. On the ground it does nothing. In the air it sends the
     * wearer up at 0.5 on its client's own last movement (to its client: hurtMarked) and forgets the fall so far, at most
     * every 3 s. It refuses a creative player, a spectator, flight, a glide, a ride, the right to fly (the Ascendant
     * flight wins), water, and boots without the perk.
     */
    @GameTest(template = CoreTests.FLOOR, batch = BOOTS)
    public static void doubleJumpChecksEverythingOnTheServer(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 6, 8.5));
        Minecart cart = h.spawn(EntityType.MINECART, new BlockPos(2, 1, 2));
        try {
            BuildTestKit.wear(p, boots(5, PerkId.LIGHT_FOOT, PerkId.SPRING, PerkId.STOMPER, PerkId.DOUBLE_JUMP));
            p.setOnGround(true);
            h.assertFalse(BootsPerks.doubleJump(p), "on the ground: no");
            p.setOnGround(false);
            p.setKnownMovement(new Vec3(0.2, -0.3, -0.1));
            p.fallDistance = 6;
            h.assertTrue(BootsPerks.doubleJump(p), "in the air: a second jump");
            Vec3 v = p.getDeltaMovement();
            h.assertTrue(Math.abs(v.x - 0.2) < 1e-9 && Math.abs(v.y - PerkValues.DOUBLE_JUMP_SPEED) < 1e-9 && Math.abs(v.z + 0.1) < 1e-9,
                    "up at 0.5, on its client's own movement: " + v);
            h.assertTrue(p.hurtMarked, "sent to its client");
            GearScoreTests.near(h, 0, p.fallDistance, 1e-9, "the fall so far forgotten");
            h.assertFalse(BootsPerks.doubleJump(p), "at most every 3 s");
            PlayerStamps.stampEverywhere(p, h.getLevel().getGameTime() - PerkValues.DOUBLE_JUMP_COOLDOWN);
            p.setGameMode(GameType.CREATIVE);
            h.assertFalse(BootsPerks.doubleJump(p), "creative: no");
            p.setGameMode(GameType.SPECTATOR);
            h.assertFalse(BootsPerks.doubleJump(p), "a spectator: no");
            p.setGameMode(GameType.SURVIVAL);
            p.getAbilities().flying = true;
            h.assertFalse(BootsPerks.doubleJump(p), "flying: no");
            p.getAbilities().flying = false;
            p.getAbilities().mayfly = true;
            h.assertFalse(BootsPerks.doubleJump(p), "free to fly (the Ascendant flight wins): no");
            p.getAbilities().mayfly = false;
            p.startFallFlying();
            h.assertFalse(BootsPerks.doubleJump(p), "gliding: no");
            p.stopFallFlying();
            p.startRiding(cart, true);
            h.assertFalse(BootsPerks.doubleJump(p), "riding: no");
            p.stopRiding();
            p.moveTo(h.absoluteVec(new Vec3(8.5, 6, 8.5)));
            p.setOnGround(false);
            h.setBlock(new BlockPos(8, 6, 8), Blocks.WATER);
            p.baseTick(); // the water state, as a tick reads it
            h.assertFalse(BootsPerks.doubleJump(p), "in water: no");
            h.setBlock(new BlockPos(8, 6, 8), Blocks.AIR);
            p.baseTick();
            p.setOnGround(false);
            BuildTestKit.wear(p, boots(5, PerkId.LIGHT_FOOT, PerkId.SPRING, PerkId.STOMPER, PerkId.AIR_STEP));
            h.assertFalse(BootsPerks.doubleJump(p), "boots without the perk: no");
            BuildTestKit.wear(p, boots(5, PerkId.LIGHT_FOOT, PerkId.SPRING, PerkId.STOMPER, PerkId.DOUBLE_JUMP));
            h.assertTrue(BootsPerks.doubleJump(p), "all clear again: it jumps");
        } finally {
            cart.discard();
            CoreTests.removePlayers(h, p);
        }
        h.succeed();
    }

    /**
     * Air Step (decisions E, P5): off an edge without a jump, the wearer's gravity is 0 (the build's player modifier) for
     * 10 ticks; a landing ends it; leaving the ground by a jump gives none; a step down a block is no edge; 0.5 s on the
     * hover is over, and the same fall gives no second one. It starts once the client has reported a fall, never on the
     * packet of a landing, with the speed down at 0 and the speed across as the wearer's client has it, both sent: its last
     * movement, slowed by the ground it stood on, or a push from the ground it has yet to answer. Every push or hit on the way
     * ends it (ruling B.31): upwards, across, and a knockback whose mark is gone by the wearer's tick (a player's swing, the
     * scheduler's); one pushed or thrown up at the edge gets none, nor on its way down. A push on the hovering wearer is judged
     * by the gravity it falls with after, and it is no flier. Then the same with a client at the other end
     * ({@link #airStepLanes}).
     */
    @GameTest(template = CoreTests.FLOOR, batch = BOOTS, timeoutTicks = 100)
    public static void airStepHoversOncePastAnEdge(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 6, 8.5)); // open air below it
        Vec3 high = p.position(), low = h.absoluteVec(new Vec3(4.5, 2, 4.5)); // low: the floor a block below
        double plain = p.getAttributeValue(Attributes.GRAVITY);
        Runnable cleanUp = () -> CoreTests.removePlayers(h, p);
        Runnable judgeLanes = airStepLanes(h);
        try {
            BuildTestKit.wear(p, boots(5, PerkId.LIGHT_FOOT, PerkId.SPRING, PerkId.STOMPER, PerkId.AIR_STEP));
            stands(p);
            hovers(h, p, false, plain, "on the ground: its gravity");
            p.setKnownMovement(new Vec3(0.5, FIRST_FALL, 0.1));
            p.setDeltaMovement(0.01, -0.3, 0);
            p.setOnGround(false);
            nextTick(p);
            hovers(h, p, false, plain, "the packet of a landing moves down too, but its client stands (no fall distance): no hover, though the server's own move is off the edge");
            p.hasImpulse = false;
            falls(p);
            nextTick(p);
            hovers(h, p, true, plain, "off an edge without a jump: no gravity, a hover");
            moves(h, p, new Vec3(0.5, 0, 0.1).scale(Blocks.STONE.getFriction() * 0.91F), "the fall gone, the speed across as its client has it");
            h.assertTrue(p.hurtMarked && p.hasImpulse, "the motion is sent, with the gravity");
            h.assertTrue(p.getAttribute(Attributes.GRAVITY).getModifier(Build.playerModifierId("air_step_gravity")) != null,
                    "under the build's player id");
            nextTick(p);
            hovers(h, p, true, plain, "it holds");
            pushedWhileItHovers(h, p);
            stands(p);
            hovers(h, p, false, plain, "a landing ends it");
            stepOff(p);
            hovers(h, p, true, plain, "the next leave of the ground: a hover again");
            p.setDeltaMovement(-0.2, 0.4, 0.1);
            nextTick(p);
            hovers(h, p, false, plain, "a push upwards on the way ends it");
            stepOff(p);
            p.setDeltaMovement(-0.6, 0, 0);
            p.hurtMarked = true; // set in the level's tick, still to be sent
            BuildTestKit.tick(p);
            hovers(h, p, false, plain, "a push without a lift ends it too");
            nextTick(p);
            hovers(h, p, false, plain, "for good");
            moves(h, p, new Vec3(-0.6, 0, 0), "and keeps its speed");
            stepOff(p);
            hovers(h, p, true, plain, "a hover once more");
            p.knockback(0.4, 1, 0);
            nextTick(p); // its mark is gone: a player's swing takes it back, the tracker takes the scheduler's
            hovers(h, p, false, plain, "a knockback without its mark ends it");
            stands(p);
            p.setDeltaMovement(-0.2, -0.1, 0.1);
            falls(p);
            p.hurtMarked = true;
            BuildTestKit.tick(p);
            nextTick(p);
            hovers(h, p, false, plain, "pushed off the edge: no hover");
            moves(h, p, new Vec3(-0.2, -0.1, 0.1), "the push is left to it");
            stands(p);
            falls(p);
            p.knockback(0.4, 1, 0);
            nextTick(p);
            hovers(h, p, false, plain, "nor knocked off it, the mark gone");
            stands(p);
            p.setDeltaMovement(-0.2, 0.4, 0.1);
            falls(p);
            nextTick(p);
            moves(h, p, new Vec3(-0.2, 0.4, 0.1), "thrown up at the edge: its rise is left to it");
            p.setDeltaMovement(-0.2, -0.1, 0.1);
            nextTick(p);
            hovers(h, p, false, plain, "no hover on the way down either");
            stands(p);
            p.setDeltaMovement(-0.9, 0, 0); // a push from the ground, sent: its client has yet to answer, faster than its last movement
            falls(p);
            nextTick(p);
            moves(h, p, new Vec3(-0.9, 0, 0), "a push on its way to the client is kept");
            stands(p);
            NeoForge.EVENT_BUS.post(new LivingEvent.LivingJumpEvent(p));
            falls(p);
            nextTick(p);
            hovers(h, p, false, plain, "off the ground by a jump: no hover");
        } catch (RuntimeException e) {
            cleanUp.run();
            throw e;
        }
        h.runAfterDelay(3, () -> {
            try {
                stepOff(p);
                GearScoreTests.near(h, plain, p.getAttributeValue(Attributes.GRAVITY), 1e-9, "a jump three ticks back: no hover yet");
            } catch (RuntimeException e) {
                cleanUp.run();
                throw e;
            }
        });
        h.runAfterDelay(4, () -> { // past the jump's window
            try {
                p.moveTo(low.x, low.y, low.z);
                stepOff(p);
                GearScoreTests.near(h, plain, p.getAttributeValue(Attributes.GRAVITY), 1e-9, "a step down a block is no edge");
                p.moveTo(high.x, high.y, high.z);
                stepOff(p);
                GearScoreTests.near(h, 0, p.getAttributeValue(Attributes.GRAVITY), 1e-9, "off a real edge: a hover");
            } catch (RuntimeException e) {
                cleanUp.run();
                throw e;
            }
        });
        h.runAfterDelay(4 + PerkValues.AIR_STEP_TICKS, () -> {
            try {
                nextTick(p);
                GearScoreTests.near(h, plain, p.getAttributeValue(Attributes.GRAVITY), 1e-9, "0.5 s on: over, and no second hover in the same fall");
            } finally {
                cleanUp.run();
            }
        });
        h.runAfterDelay(LANE_TICKS + 2, () -> {
            judgeLanes.run();
            h.succeed();
        });
    }

    /**
     * A push on {@code p}, which hovers: it ends the hover, so it must come down on ground by the gravity {@code p} falls with
     * then. Ground so far off that only a flight without gravity gets there does not let it pass.
     */
    private static void pushedWhileItHovers(GameTestHelper h, ServerPlayer p) {
        Vec3 at = p.position(), push = new Vec3(0.6, 0.4, 0), high = h.absoluteVec(new Vec3(1.5, 24, 8.5));
        double far = push.x / (1 - SafePush.AIR_DRAG); // where a flight that never comes down ends
        BlockPos shore = new BlockPos((int) (1.5 + far), 23, 8);
        try {
            p.moveTo(high.x, high.y, high.z);
            h.setBlock(shore, Blocks.STONE);
            Vec3 land = SafePush.landing(p.position(), push);
            h.assertTrue(land.x - high.x < far - 1.5 && !SafePush.landsOnGround(h.getLevel(), high, push), "the push comes down in the gap: " + land);
            CoreTests.eq(h, new Vec3(0, push.y, 0), SafePush.of(p, push), "no push across, as for one that falls");
            h.assertTrue(SafePush.falls(p) && !SafePush.flies(p), "a hover is no flight");
        } finally {
            h.setBlock(shore, Blocks.AIR);
            p.moveTo(at.x, at.y, at.z);
        }
    }

    // ---- Air Step with a client at the other end

    /** The lanes' west edge (relative x): what stands on them walks west. */
    private static final int LANE_EDGE = 8;
    /** Ticks every lane runs. */
    private static final int LANE_TICKS = 45;

    /**
     * Air Step on the real path: each {@link MovingClient} on a lane of its own, high over the test, a round trip of 2 ticks
     * (single player) unless its name says 4. Walking and sprinting off an edge, once with a packet late: one hover, level,
     * the speed across kept. A jump on the client's last tick of ground, when the server has it in the air already: the whole
     * jump, no hover, also under a roof it bumps its head on, and the same right after a landing on the last bit of ground
     * with the key held, at round trips of 1 to 4 ({@link #jumpsOn}). Pushed in the hover or as it starts, over a ledge with
     * the void behind it ({@link #pushedOverALedge}): it lands on the ledge, as without the perk. Under Slow Falling: no
     * hover. Launches from flat ground (the Void set's dash, looking steeply up, and the Tide Titan's spout): as high as
     * without the perk. A landing on the way ends the hover (a round trip of 7: its client has not heard of the hover yet).
     * Down a ladder or scaffolding: none. A blink into the air out of a run: no drift; it may hover once where it comes out
     * (to the server it left the ground a moment ago and falls), which does no harm. Returns the check of them all, for when
     * {@link #LANE_TICKS} have passed.
     */
    private static Runnable airStepLanes(GameTestHelper h) {
        List<MovingClient> lanes = new ArrayList<>();
        List<Runnable> checks = new ArrayList<>();
        List<ServerPlayer> strikers = new ArrayList<>();
        TrialTestKit.afterTest(h, () -> {
            CoreTests.removePlayers(h, lanes.stream().map(c -> c.p).toArray(ServerPlayer[]::new));
            CoreTests.removePlayers(h, strikers.toArray(ServerPlayer[]::new));
            for (BlockPos p : BlockPos.betweenClosed(0, laneY(0) - 9, 0, 15, laneY(lanes.size() - 1) + 4, 15)) {
                if (!h.getBlockState(p).isAir()) h.getLevel().setBlock(h.absolutePos(p), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            }
        });
        for (int trip : new int[]{2, 4}) {
            for (boolean sprints : new boolean[]{false, true}) {
                MovingClient c = lane(h, lanes, Blocks.STONE, sprints ? 12.5 : 11, trip, sprints);
                checks.add(() -> hovered(h, c, trip == 2 ? 0.25 : 0.8, (sprints ? "sprinting" : "walking") + " off an edge, round trip " + trip));
            }
            MovingClient jumps = lane(h, lanes, Blocks.STONE, 12.5, trip, true);
            jumps.keys = c -> c.jumps = c.past(LANE_EDGE);
            checks.add(() -> {
                CoreTests.eq(h, 0, jumps.hovers, "a sprint jump on the last tick of ground, round trip " + trip + ": no hover");
                GearScoreTests.near(h, apex(jumps.p.getAttributeValue(Attributes.JUMP_STRENGTH)), jumps.apex, 1e-3, "and the whole jump");
            });
        }
        MovingClient roofed = lane(h, lanes, Blocks.STONE, 12.5, 2, true);
        for (int x = 2; x <= 15; x++) h.setBlock(new BlockPos(x, laneY(lanes.size() - 1) + 3, laneZ(lanes.size() - 1)), Blocks.STONE);
        roofed.keys = c -> c.jumps = c.past(LANE_EDGE);
        checks.add(() -> {
            h.assertTrue(roofed.apex > 0.19 && roofed.apex < 0.21, "a jump on the last tick of ground under a roof: up to the roof: " + roofed.apex);
            CoreTests.eq(h, 0, roofed.hovers, "a jump on the last tick of ground under a roof: no hover on its way down");
        });

        MovingClient lateGround = lane(h, lanes, Blocks.STONE, 12.5, 2, true);
        lateGround.late = c -> c.ground && c.past(LANE_EDGE);
        checks.add(() -> hovered(h, lateGround, 0.25, "the last packet on the ground late, with the first fall"));
        MovingClient lateFall = lane(h, lanes, Blocks.STONE, 12.5, 2, true);
        lateFall.late = c -> !c.ground && c.height() > 2 * FIRST_FALL && c.height() < 0;
        checks.add(() -> hovered(h, lateFall, 0.5, "the first fall late, with the second"));
        MovingClient ice = lane(h, lanes, Blocks.ICE, 12.5, 2, true);
        checks.add(() -> hovered(h, ice, 0.25, "sprinting off ice with Sure Footing"));

        MovingClient lands = lane(h, lanes, Blocks.STONE, 12.5, 7, true);
        for (int x = 0; x < LANE_EDGE; x++) h.setBlock(new BlockPos(x, laneY(lanes.size() - 1) - 1, laneZ(lanes.size() - 1)), Blocks.STONE_SLAB);
        long[] landed = {-1, -1}; // the tick its landing reaches the server, the tick the hover is over
        checks.add(() -> {
            h.assertTrue(lands.hovers == 1 && landed[0] > lands.hoverAt && landed[0] < lands.hoverAt + PerkValues.AIR_STEP_TICKS, "it lands on the way: " + landed[0] + " after " + lands.hoverAt);
            CoreTests.eq(h, landed[0], landed[1], "a landing during the hover ends it that tick");
        });

        MovingClient ladder = lane(h, lanes, Blocks.STONE, 11, 2, false);
        BlockPos rung = new BlockPos(LANE_EDGE - 1, laneY(lanes.size() - 1), laneZ(lanes.size() - 1));
        for (int y = 0; y > -8; y--) {
            h.setBlock(rung.offset(1, y, 0), Blocks.STONE);
            h.setBlock(rung.offset(0, y, 0), Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.WEST));
        }
        ladder.keys = c -> {
            if (!c.past(LANE_EDGE - 3 / 16.0)) return; // the rungs' depth
            c.walks = false;
            c.vx = 0;
        };
        checks.add(() -> climbed(h, ladder, "off an edge onto a ladder"));
        MovingClient scaffold = lane(h, lanes, Blocks.STONE, 12.5, 2, false);
        BlockPos pole = new BlockPos(12, laneY(lanes.size() - 1), laneZ(lanes.size() - 1));
        h.setBlock(pole.below(8), Blocks.STONE);
        for (int y = -7; y <= 0; y++) h.setBlock(pole.offset(0, y, 0), Blocks.SCAFFOLDING.defaultBlockState().setValue(ScaffoldingBlock.DISTANCE, 0));
        scaffold.walks = false;
        scaffold.keys = c -> c.p.setShiftKeyDown(c.t >= 5);
        checks.add(() -> climbed(h, scaffold, "sneaking down through scaffolding"));

        for (int trip = 1; trip <= 4; trip++) jumpsOn(h, lanes, checks, trip);
        for (Push push : Push.values()) for (int below : new int[]{2, 3}) pushedOverALedge(h, lanes, strikers, checks, push, below);
        MovingClient floats = lane(h, lanes, Blocks.STONE, 11, 2, false);
        floats.p.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 200));
        checks.add(() -> {
            CoreTests.eq(h, 0, floats.hovers, "off an edge under Slow Falling: no hover, it falls slowly already");
            h.assertTrue(floats.height() < -1 && floats.height() > -5, "and it does: " + floats.height());
        });

        MovingClient[] dash = new MovingClient[2], spout = new MovingClient[2];
        for (int i = 0; i < 2; i++) { // with the perk, without it
            PerkId last = i == 0 ? PerkId.AIR_STEP : PerkId.DOUBLE_JUMP;
            MovingClient d = dash[i] = lane(h, lanes, Blocks.STONE, 12.5, 2, false), s = spout[i] = lane(h, lanes, Blocks.STONE, 12.5, 2, false);
            BuildTestKit.wear(d.p, BuildTestKit.at(Abyss.VOID_HELMET.get(), 5), BuildTestKit.at(Abyss.VOID_CHESTPLATE.get(), 5), BuildTestKit.at(Abyss.VOID_LEGGINGS.get(), 5),
                    BuildTestKit.piece(Abyss.VOID_BOOTS.get(), 5, PerkId.SOFT_LANDING, PerkId.SURE_FOOTING, PerkId.FEATHERFALL, last));
            BuildTestKit.wear(s.p, boots(5, PerkId.SOFT_LANDING, PerkId.SURE_FOOTING, PerkId.FEATHERFALL, last));
            d.walks = s.walks = false;
            d.server = c -> {
                if (c.t != 5) return;
                c.p.moveTo(c.p.getX(), c.p.getY(), c.p.getZ(), 90, -70);
                ArmorSets.onKey(c.p, 0);
                c.send(1); // a key's motion goes out before the player's own tick
            };
            s.server = c -> {
                if (c.t != 5) return;
                c.p.setDeltaMovement(0.55, 1.05, 0); // TideTitan.onTargetHidden's
                c.p.hasImpulse = c.p.hurtMarked = true;
            };
        }
        checks.add(() -> {
            h.assertTrue(dash[1].apex > 9 && spout[1].apex > 5, "the launches themselves: " + dash[1].apex + ", " + spout[1].apex);
            GearScoreTests.near(h, dash[1].apex, dash[0].apex, 1e-6, "the Void dash up from flat ground: as high as without the perk");
            GearScoreTests.near(h, spout[1].apex, spout[0].apex, 1e-6, "the Tide Titan's spout: as high as without the perk");
        });

        MovingClient blinks = lane(h, lanes, Blocks.STONE, 14.5, 2, true);
        Vec3 to = new Vec3(4.5, laneY(lanes.size() - 1) + 4, laneZ(lanes.size() - 1) + 0.5);
        blinks.server = c -> {
            if (c.t != 12) return;
            c.walks = false;
            c.teleport(to);
        };
        checks.add(() -> {
            GearScoreTests.near(h, h.absoluteVec(to).x, blinks.x, 1e-6, "a blink into the air out of a run: no drift");
            h.assertTrue(blinks.hovers <= 1, "at most one hover, where it comes out (harmless): " + blinks.hovers);
        });

        h.onEachTick(() -> {
            for (MovingClient c : lanes) if (c.t < LANE_TICKS) c.tick();
            if (landed[0] < 0 && lands.ground && lands.height() < -1) landed[0] = lands.t - 1;
            if (landed[1] < 0 && lands.hovers == 1 && lands.p.getAttributeValue(Attributes.GRAVITY) > 0) landed[1] = lands.t - 1;
        });
        return () -> checks.forEach(Runnable::run);
    }

    /**
     * Sprint jumps with the key held, with the perk and without it: the first comes down on the last 0.3 blocks of the
     * platform and the next leaves from there. The packet of that landing still moves down, and the server's own move is past
     * the edge already: it must not take it for a fall. The jump is as high as without the perk, and nothing hovers.
     */
    private static void jumpsOn(GameTestHelper h, List<MovingClient> lanes, List<Runnable> checks, int roundTrip) {
        MovingClient[] pair = new MovingClient[2];
        boolean[] last = new boolean[2]; // whether it jumped from the last bit
        for (int i = 0; i < 2; i++) {
            int one = i;
            MovingClient c = pair[i] = lane(h, lanes, Blocks.STONE, 11.3, roundTrip, true);
            if (i == 1) BuildTestKit.wear(c.p, withoutAirStep());
            c.keys = k -> {
                k.jumps = k.ground && k.t >= 2;
                if (!k.jumps || !k.past(LANE_EDGE)) return;
                last[one] = true;
                k.apex = 0; // of this jump alone
            };
        }
        String what = "a jump right after a landing on the last bit of ground, round trip " + roundTrip;
        checks.add(() -> {
            h.assertTrue(last[0] && last[1], what + ": the lanes come down there");
            CoreTests.eq(h, 0, pair[0].hovers, what + ": no hover");
            GearScoreTests.near(h, pair[1].apex, pair[0].apex, 1e-6, what + ": as high as without the perk");
        });
    }

    /**
     * How a lane's wearer is pushed west, without a lift: by a boss's knockback or a push made safe ({@link SafePush#of}) in the
     * level's tick, by that knockback from the scheduler (after the players' ticks: the tracker sends it and takes its mark
     * back before the next), by a player's swing (Player.attack does both itself), and by a push in the tick its hover would
     * start.
     */
    private enum Push { KNOCKBACK, SAFE_PUSH, SCHEDULED, SWING, AT_THE_EDGE }

    /**
     * A walker off an edge, a ledge 3 wide {@code below} its ground and the void behind that, pushed on the tick after its
     * client's first fall, when it hovers ({@link Push#AT_THE_EDGE}: on that fall's own tick), its keys let go; with the perk
     * and without it. The hover ends with the push, so both come down on the ledge.
     */
    private static void pushedOverALedge(GameTestHelper h, List<MovingClient> lanes, List<ServerPlayer> strikers, List<Runnable> checks, Push push, int below) {
        MovingClient[] pair = new MovingClient[2];
        for (int i = 0; i < 2; i++) {
            MovingClient c = pair[i] = lane(h, lanes, Blocks.STONE, 11, 2, false);
            if (i == 1) BuildTestKit.wear(c.p, withoutAirStep());
            int lane = lanes.size() - 1;
            for (int x = LANE_EDGE - 3; x < LANE_EDGE; x++) h.setBlock(new BlockPos(x, laneY(lane) - below, laneZ(lane)), Blocks.STONE);
            ServerPlayer by = push == Push.SWING ? Bosses2Tests.survivalPlayer(h, new Vec3(14.5, laneY(lane) + 1, laneZ(lane) + 0.5)) : null;
            if (by != null) {
                strikers.add(by);
                Bosses2Tests.hurtable(c.p);
            }
            int[] fell = {0}; // ticks its client has been in the air
            Consumer<MovingClient> now = k -> {
                k.walks = false;
                switch (push) {
                    case KNOCKBACK, SCHEDULED -> BossKnockback.knockback(k.p, 0.4, 1, 0);
                    case SAFE_PUSH, AT_THE_EDGE -> {
                        k.p.setDeltaMovement(SafePush.of(k.p, new Vec3(-0.6, k.p.getDeltaMovement().y, 0)));
                        k.p.hasImpulse = k.p.hurtMarked = true;
                    }
                    case SWING -> k.struck(() -> {
                        by.moveTo(k.p.getX() + 1.5, k.p.getY(), k.p.getZ(), 90, 0);
                        WeaponPowerTests.pvp(h, () -> by.attack(k.p));
                    });
                }
            };
            if (push == Push.SCHEDULED) {
                c.keys = k -> {
                    if (k.ground || ++fell[0] != 1) return;
                    now.accept(k);
                    k.send(1);
                };
            } else {
                int at = push == Push.AT_THE_EDGE ? 1 : 2;
                c.server = k -> {
                    if (!k.ground && ++fell[0] == at) now.accept(k);
                };
            }
        }
        String what = "pushed over a ledge " + below + " below (" + push + ")";
        checks.add(() -> {
            CoreTests.eq(h, push == Push.AT_THE_EDGE ? 0 : 1, pair[0].hovers, what + ": the hovers it begins");
            for (int i = 1; i >= 0; i--) {
                h.assertTrue(pair[i].ground && Math.abs(pair[i].height() + below) < 1e-6,
                        what + (i == 0 ? ": on the ledge, as without the perk: " : ", without the perk: on the ledge: ") + pair[i].height());
            }
        });
    }

    /** The lanes' boots with stage V's other perk. */
    private static ItemStack withoutAirStep() {
        return boots(5, PerkId.SOFT_LANDING, PerkId.SURE_FOOTING, PerkId.FEATHERFALL, PerkId.DOUBLE_JUMP);
    }

    /** One hover, its client at most {@code under} below the edge as it begins, level all along and as fast across as before it. */
    private static void hovered(GameTestHelper h, MovingClient c, double under, String what) {
        CoreTests.eq(h, 1, c.hovers, what + ": one hover");
        CoreTests.eq(h, PerkValues.AIR_STEP_TICKS + 1, c.level, what + ": level moves (in the last its gravity is back, and acts on the next)");
        h.assertTrue(c.hoverHeight < 0 && c.hoverHeight > -under, what + ": close under the edge: " + c.hoverHeight);
        h.assertTrue(Math.abs(c.after - c.before) < 0.03, what + ": the speed across kept: " + c.before + " -> " + c.after);
    }

    /** No hover, and on its way down. */
    private static void climbed(GameTestHelper h, MovingClient c, String what) {
        CoreTests.eq(h, 0, c.hovers, what + ": no hover");
        h.assertTrue(c.height() < -3, what + ": it climbs down: " + c.height());
    }

    /** A client on a lane of {@code floor} of its own at {@code x}, in boots with Air Step. */
    private static MovingClient lane(GameTestHelper h, List<MovingClient> lanes, Block floor, double x, int roundTrip, boolean sprints) {
        int i = lanes.size();
        for (int at = LANE_EDGE; at <= 15; at++) h.setBlock(new BlockPos(at, laneY(i), laneZ(i)), floor);
        MovingClient c = new MovingClient(h, new Vec3(x, laneY(i) + 1, laneZ(i) + 0.5), floor, roundTrip, sprints);
        BuildTestKit.wear(c.p, boots(5, PerkId.SOFT_LANDING, PerkId.SURE_FOOTING, PerkId.FEATHERFALL, PerkId.AIR_STEP));
        lanes.add(c);
        return c;
    }

    /** The height of a lane's floor blocks: eight lanes a storey, high over the test's roof; the launches are on the last. */
    private static int laneY(int i) {
        return 40 + 14 * (i / 8);
    }

    private static int laneZ(int i) {
        return 2 * (i % 8);
    }

    /**
     * Spec §3.3, decisions B.13 and G.5: under a bound sky (the seam, after the creative check) neither Double Jump nor
     * Air Step lifts the wearer, and neither does while Grounded. A free sky gives both again; Grounded or a sky bound
     * during a hover ends it.
     */
    @GameTest(template = CoreTests.FLOOR, batch = BOOTS)
    public static void neitherLiftsUnderABoundSkyOrGrounded(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 6, 8.5));
        ServerPlayer c = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 6, 4.5));
        UUID id = p.getUUID();
        try {
            c.setGameMode(GameType.CREATIVE);
            SkyBinding.BOUND_FOR_TESTS.add(c.getUUID());
            h.assertFalse(SkyBinding.bound(c), "the seam never binds a creative player (its check comes first)");
            BuildTestKit.wear(p, boots(5, PerkId.LIGHT_FOOT, PerkId.SPRING, PerkId.STOMPER, PerkId.DOUBLE_JUMP));
            p.setOnGround(false);
            SkyBinding.BOUND_FOR_TESTS.add(id);
            h.assertTrue(SkyBinding.bound(p), "the seam binds the player's sky");
            h.assertFalse(BootsPerks.doubleJump(p), "no Double Jump under a bound sky");
            SkyBinding.BOUND_FOR_TESTS.remove(id);
            p.addEffect(new MobEffectInstance(GroundedEffect.GROUNDED, 100));
            h.assertFalse(BootsPerks.doubleJump(p), "nor while Grounded");
            p.removeEffect(GroundedEffect.GROUNDED);
            h.assertTrue(BootsPerks.doubleJump(p), "a free sky, not Grounded: it jumps");
            BuildTestKit.wear(p, boots(5, PerkId.LIGHT_FOOT, PerkId.SPRING, PerkId.STOMPER, PerkId.AIR_STEP));
            double plain = p.getAttributeValue(Attributes.GRAVITY);
            SkyBinding.BOUND_FOR_TESTS.add(id);
            stepOff(p);
            GearScoreTests.near(h, plain, p.getAttributeValue(Attributes.GRAVITY), 1e-9, "no Air Step under a bound sky");
            SkyBinding.BOUND_FOR_TESTS.remove(id);
            p.addEffect(new MobEffectInstance(GroundedEffect.GROUNDED, 100));
            stepOff(p);
            GearScoreTests.near(h, plain, p.getAttributeValue(Attributes.GRAVITY), 1e-9, "nor while Grounded");
            p.removeEffect(GroundedEffect.GROUNDED);
            stepOff(p);
            GearScoreTests.near(h, 0, p.getAttributeValue(Attributes.GRAVITY), 1e-9, "a free sky, not Grounded: a hover");
            p.addEffect(new MobEffectInstance(GroundedEffect.GROUNDED, 100));
            nextTick(p);
            GearScoreTests.near(h, plain, p.getAttributeValue(Attributes.GRAVITY), 1e-9, "Grounded during the hover ends it");
            p.removeEffect(GroundedEffect.GROUNDED);
            stepOff(p);
            GearScoreTests.near(h, 0, p.getAttributeValue(Attributes.GRAVITY), 1e-9, "a new leave of the ground: a hover again");
            SkyBinding.BOUND_FOR_TESTS.add(id);
            nextTick(p);
            GearScoreTests.near(h, plain, p.getAttributeValue(Attributes.GRAVITY), 1e-9, "a sky bound during the hover ends it");
        } finally {
            SkyBinding.BOUND_FOR_TESTS.remove(id);
            SkyBinding.BOUND_FOR_TESTS.remove(c.getUUID());
            p.removeEffect(GroundedEffect.GROUNDED);
            CoreTests.removePlayers(h, p, c);
        }
        h.succeed();
    }

    /**
     * Decision G.5: one real Zenith run (grid 182, no seam). In its arena the sky is bound: no Double Jump, no Air Step.
     * Out of the arena's box the sky is free and both work.
     */
    @GameTest(template = CoreTests.FLOOR, batch = BOOTS_ZENITH, timeoutTicks = 100)
    public static void aRealBoundSkyStopsBoth(GameTestHelper h) {
        GlobalPos altar = TrialTestKit.ascensionAltar(h);
        ServerPlayer p = ZenithTestKit.worthy(h, new Vec3(8.5, 2, 6.5), 0);
        BuildTestKit.wear(p, boots(5, PerkId.LIGHT_FOOT, PerkId.SPRING, PerkId.STOMPER, PerkId.DOUBLE_JUMP));
        TrialRun run = TrialTestKit.zenithRun(h, TrialTestKit.K_C2_SKY_RUN, altar, AscensionTier.I, TrialTimings.ZENITH_FAST, List.of(), p);
        h.assertTrue(run != null && SkyBinding.bound(p), "in the Zenith's arena: a bound sky");
        p.setOnGround(false);
        h.assertFalse(BootsPerks.doubleJump(p), "no Double Jump there");
        BuildTestKit.wear(p, boots(5, PerkId.LIGHT_FOOT, PerkId.SPRING, PerkId.STOMPER, PerkId.AIR_STEP));
        double plain = p.getAttributeValue(Attributes.GRAVITY);
        stepOff(p);
        GearScoreTests.near(h, plain, p.getAttributeValue(Attributes.GRAVITY), 1e-9, "no Air Step there");
        Vec3 in = p.position();
        p.teleportTo(h.getLevel(), in.x + 60, in.y + 10, in.z, 0, 0);
        h.assertFalse(SkyBinding.bound(p), "out of the arena's box: a free sky");
        stepOff(p);
        GearScoreTests.near(h, 0, p.getAttributeValue(Attributes.GRAVITY), 1e-9, "and Air Step hovers");
        BuildTestKit.wear(p, boots(5, PerkId.LIGHT_FOOT, PerkId.SPRING, PerkId.STOMPER, PerkId.DOUBLE_JUMP));
        p.setOnGround(false);
        h.assertTrue(BootsPerks.doubleJump(p), "and Double Jump jumps");
        CoreTests.removePlayers(h, p);
        h.succeed();
    }
}

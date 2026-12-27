package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.armor.PlayerFx;
import com.celestialascent.armor.PlayerStamps;
import com.celestialascent.ascendant.SkyBinding;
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
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.vehicle.Minecart;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.UUID;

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

    /** {@code p} stands on the ground one tick and is off it the next, as the server's ticks see a step off an edge. */
    private static void stepOff(ServerPlayer p) {
        p.setOnGround(true);
        BuildTestKit.tick(p);
        p.setOnGround(false);
        BuildTestKit.tick(p);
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
     * hover is over, and the same fall gives no second one. It starts with the speed up or down at 0 and the speed across
     * as the wearer's client has it, both sent: its last movement, slowed by the stone it stood on; a push of the same tick
     * instead (thrown up and off the edge, it does not rise), and one it has yet to answer. A push upwards on the way ends it.
     */
    @GameTest(template = CoreTests.FLOOR, batch = BOOTS, timeoutTicks = 60)
    public static void airStepHoversOncePastAnEdge(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 6, 8.5)); // open air below it
        Vec3 high = p.position(), low = h.absoluteVec(new Vec3(4.5, 2, 4.5)); // low: the floor a block below
        double plain = p.getAttributeValue(Attributes.GRAVITY);
        Runnable cleanUp = () -> CoreTests.removePlayers(h, p);
        try {
            BuildTestKit.wear(p, boots(5, PerkId.LIGHT_FOOT, PerkId.SPRING, PerkId.STOMPER, PerkId.AIR_STEP));
            h.setBlock(new BlockPos(7, 5, 8), Blocks.STONE); // the ledge its last movement left
            p.setOnGround(true);
            BuildTestKit.tick(p);
            GearScoreTests.near(h, plain, p.getAttributeValue(Attributes.GRAVITY), 1e-9, "on the ground: its gravity");
            p.setKnownMovement(new Vec3(0.5, 0, 0.1));
            p.setDeltaMovement(0.01, -0.3, 0);
            p.hurtMarked = p.hasImpulse = false;
            p.setOnGround(false);
            BuildTestKit.tick(p);
            GearScoreTests.near(h, 0, p.getAttributeValue(Attributes.GRAVITY), 1e-9, "off an edge without a jump: no gravity, a hover");
            moves(h, p, new Vec3(0.5, 0, 0.1).scale(Blocks.STONE.getFriction() * 0.91F), "the fall gone, the speed across as its client has it");
            h.assertTrue(p.hurtMarked && p.hasImpulse, "the motion is sent, with the gravity");
            h.assertTrue(p.getAttribute(Attributes.GRAVITY).getModifier(Build.playerModifierId("air_step_gravity")) != null,
                    "under the build's player id");
            BuildTestKit.tick(p);
            GearScoreTests.near(h, 0, p.getAttributeValue(Attributes.GRAVITY), 1e-9, "it holds");
            p.setOnGround(true);
            BuildTestKit.tick(p);
            GearScoreTests.near(h, plain, p.getAttributeValue(Attributes.GRAVITY), 1e-9, "a landing ends it");
            p.setDeltaMovement(-0.2, 0.4, 0.1);
            p.hurtMarked = true; // a blow's push, still to be sent, slower than its run and the other way
            p.setOnGround(false);
            BuildTestKit.tick(p);
            moves(h, p, new Vec3(-0.2, 0, 0.1), "thrown off the edge: the push across, no rise");
            p.setDeltaMovement(-0.2, 0.4, 0.1);
            BuildTestKit.tick(p);
            GearScoreTests.near(h, plain, p.getAttributeValue(Attributes.GRAVITY), 1e-9, "a push upwards on the way ends it");
            p.setOnGround(true);
            BuildTestKit.tick(p);
            p.setDeltaMovement(-0.9, 0, 0);
            p.hurtMarked = false; // a push sent, its client has yet to answer: faster than its last movement
            p.setOnGround(false);
            BuildTestKit.tick(p);
            moves(h, p, new Vec3(-0.9, 0, 0), "a push on its way to the client is kept");
            p.setOnGround(true);
            BuildTestKit.tick(p);
            NeoForge.EVENT_BUS.post(new LivingEvent.LivingJumpEvent(p));
            p.setOnGround(false);
            BuildTestKit.tick(p);
            GearScoreTests.near(h, plain, p.getAttributeValue(Attributes.GRAVITY), 1e-9, "off the ground by a jump: no hover");
        } catch (RuntimeException e) {
            cleanUp.run();
            throw e;
        }
        h.runAfterDelay(3, () -> { // the jump three ticks back: past its window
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
        h.runAfterDelay(3 + PerkValues.AIR_STEP_TICKS, () -> {
            try {
                BuildTestKit.tick(p);
                GearScoreTests.near(h, plain, p.getAttributeValue(Attributes.GRAVITY), 1e-9, "0.5 s on: over, and no second hover in the same fall");
            } finally {
                cleanUp.run();
            }
            h.succeed();
        });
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
            BuildTestKit.tick(p);
            GearScoreTests.near(h, plain, p.getAttributeValue(Attributes.GRAVITY), 1e-9, "Grounded during the hover ends it");
            p.removeEffect(GroundedEffect.GROUNDED);
            stepOff(p);
            GearScoreTests.near(h, 0, p.getAttributeValue(Attributes.GRAVITY), 1e-9, "a new leave of the ground: a hover again");
            SkyBinding.BOUND_FOR_TESTS.add(id);
            BuildTestKit.tick(p);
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

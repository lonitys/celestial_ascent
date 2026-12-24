package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.SafePush;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * {@link SafePush#walkablePull}: a pull tuned on land stays one its victim can walk out of in every medium. Trap 10: the
 * server sets a pulled player's velocity every tick from the pull and the drag alone, {@code u' = (u + p) f}, so the
 * velocity settles at {@code p f / (1 - f)} and the player's own push counts one tick only: it walks out while the
 * settled velocity is below its own push. The tests run that model with vanilla's numbers written out here, apart from
 * SafePush ({@code LivingEntity.travel}): f is the block's friction times 0.91 on the ground (0.546 on stone), 0.8 in
 * water, 0.5 in lava, 0.91 in the air; the own push is the walk's movement speed times the input's 0.98 times
 * 0.216 / friction^3 on the ground, 0.02 times 0.98 in water, lava and the air. {@link SafePush#sprintablePull}, a pull to
 * sprint out of, is the same with a sprinter's own push: its movement speed with the sprint's 0.3 on the ground, a
 * player's 0.026 in the air, the swim's 0.02 in water (the sprint-swimmer keeping 0.9 of its speed).
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class WalkablePullTests {
    private WalkablePullTests() {}

    private static final String BATCH = "walkable_pull";
    /** Height of the blocks the tests build; the victims stand one higher. */
    private static final int Y = 20;
    private static final double TOP = Y + 1;
    /** The land pulls the bosses use (Colossus, black hole edge to middle, Leviathan, Storm Titan's eye), and one more. */
    private static final double[] LAND_PULLS = {0.03, 0.045, 0.06, 0.07, 0.072};
    /** A player's walk on stone: movement speed 0.1, times the input's 0.98 (friction 0.6: 0.216 / 0.6^3 is 1). */
    private static final double WALK = 0.1 * 0.98F * (0.21600002F / (0.6F * 0.6F * 0.6F));
    /** Land's friction (stone: 0.6 times 0.91). */
    private static final double LAND = 0.6F * 0.91F;
    /** A player's sprint on stone: movement speed 0.13 (0.1 and the sprint's 0.3), times the input's 0.98. */
    private static final double SPRINT = WALK * 1.3F;

    /**
     * On stone a land pull is unchanged (all the bosses' pulls up to 0.072), walking or sprinting: the sprint is no
     * part of the walk the cap protects. A pull that would settle above 0.9 of the walk (above 0.0733 a tick) is cut to
     * that.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 20, batch = BATCH, skyAccess = true)
    public static void landPullIsUnchanged(GameTestHelper h) {
        Rig rig = new Rig(h);
        rig.block(2, 2, Blocks.STONE);
        ServerPlayer p = rig.player(new Vec3(2.5, TOP, 2.5), true);
        try {
            for (boolean sprinting : new boolean[]{false, true}) {
                p.setSprinting(sprinting);
                for (double pull : LAND_PULLS) {
                    double got = SafePush.walkablePull(p, pull);
                    h.assertTrue(Math.abs(got - pull) < 1e-6 * pull, "on stone " + pull + " stays " + pull + " (sprinting " + sprinting + "), " + got);
                }
                double cap = 0.9 * WALK * (1 - LAND) / LAND;
                h.assertTrue(cap > 0.0733 && cap < 0.0734, "the largest land pull kept is 0.0733, " + cap);
                double cut = SafePush.walkablePull(p, 0.09);
                h.assertTrue(Math.abs(cut - cap) < 1e-6, "0.09 is cut to it (sprinting " + sprinting + "), " + cut);
            }
        } finally {
            rig.cleanUp();
        }
        h.succeed();
    }

    /**
     * On ice, in water, in lava and in the air the pull is cut until its settled velocity stays below the victim's own
     * push there (at 0.9 of it): the land pulls as they are would settle far above it (in the air 0.06 settles at 0.61,
     * the walk there is 0.0196). Players stand on packed ice and in the air; pigs (whose fluid state vanilla works out
     * as they tick) swim in water and lava.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 20, batch = BATCH, skyAccess = true)
    public static void pullsStayWalkableInEveryMedium(GameTestHelper h) {
        Rig rig = new Rig(h);
        rig.block(2, 2, Blocks.PACKED_ICE);
        ServerPlayer onIce = rig.player(new Vec3(2.5, TOP, 2.5), true);
        ServerPlayer inAir = rig.player(new Vec3(6.5, TOP + 3, 2.5), false);
        Pig inWater = rig.pigIn(2, 8, Blocks.WATER);
        Pig inLava = rig.pigIn(8, 8, Blocks.LAVA);
        h.runAfterDelay(2, () -> {
            try {
                h.assertTrue(inWater.isInWater(), "the pig swims in the water");
                h.assertTrue(inLava.isInLava(), "the pig swims in the lava");
                float ice = 0.98F;
                rig.assertWalkable(onIce, "on ice", ice * 0.91F, 0.1 * 0.98F * (0.21600002F / (ice * ice * ice)));
                rig.assertWalkable(inWater, "in water", 0.8F, 0.02F * 0.98F);
                rig.assertWalkable(inLava, "in lava", 0.5, 0.02F * 0.98F);
                rig.assertWalkable(inAir, "in the air", 0.91F, 0.02F * 0.98F);
            } finally {
                rig.cleanUp();
            }
            h.succeed();
        });
    }

    /**
     * Slow Falling and the gravity attribute only change how a victim falls, not how much of its speed it keeps across
     * nor its push: in the air the pull is the same with them, and stays walkable.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 20, batch = BATCH, skyAccess = true)
    public static void slowFallingAndGravityChangeNothing(GameTestHelper h) {
        Rig rig = new Rig(h);
        ServerPlayer plain = rig.player(new Vec3(2.5, TOP + 3, 2.5), false);
        ServerPlayer slow = rig.player(new Vec3(5.5, TOP + 3, 2.5), false);
        ServerPlayer light = rig.player(new Vec3(8.5, TOP + 3, 2.5), false);
        slow.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 200));
        light.getAttribute(Attributes.GRAVITY).setBaseValue(0.02);
        try {
            for (double pull : LAND_PULLS) {
                double base = SafePush.walkablePull(plain, pull);
                h.assertTrue(SafePush.walkablePull(slow, pull) == base, "Slow Falling changes nothing (" + pull + ")");
                h.assertTrue(SafePush.walkablePull(light, pull) == base, "nor a lighter gravity (" + pull + ")");
            }
            rig.assertWalkable(slow, "in the air with Slow Falling", 0.91F, 0.02F * 0.98F);
            rig.assertWalkable(light, "in the air, light", 0.91F, 0.02F * 0.98F);
        } finally {
            rig.cleanUp();
        }
        h.succeed();
    }

    /**
     * The swims vanilla moves differently: sprint-swimming keeps 0.9 of its speed (not 0.8), Depth Strider brings the
     * water's 0.8 toward land's 0.546 and the push toward the walk (by its water movement efficiency, halved off the
     * bottom), Dolphin's Grace keeps 0.96. Pigs in water, the pull walkable for each.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 20, batch = BATCH, skyAccess = true)
    public static void everySwimStaysWalkable(GameTestHelper h) {
        Rig rig = new Rig(h);
        Pig sprinting = rig.pigIn(2, 2, Blocks.WATER), strider = rig.pigIn(8, 2, Blocks.WATER), dolphin = rig.pigIn(2, 8, Blocks.WATER);
        strider.getAttribute(Attributes.WATER_MOVEMENT_EFFICIENCY).setBaseValue(1);
        dolphin.addEffect(new MobEffectInstance(MobEffects.DOLPHINS_GRACE, 200));
        h.runAfterDelay(2, () -> {
            try {
                sprinting.setSprinting(true);
                h.assertTrue(sprinting.isInWater() && strider.isInWater() && dolphin.isInWater(), "the pigs swim");
                rig.assertWalkable(sprinting, "sprint-swimming", 0.9F, 0.02F * 0.98F);
                float eff = strider.onGround() ? 1 : 0.5F;
                double walk = strider.getAttributeValue(Attributes.MOVEMENT_SPEED);
                rig.assertWalkable(strider, "with Depth Strider", 0.8F + (0.54600006F - 0.8F) * eff, (0.02F + (walk - 0.02F) * eff) * 0.98F);
                rig.assertWalkable(dolphin, "with Dolphin's Grace", 0.96F, 0.02F * 0.98F);
            } finally {
                rig.cleanUp();
            }
            h.succeed();
        });
    }

    /**
     * Gliding (0.99 kept, no push of its own) is not pulled; creative flight pushes with its flying speed (0.05 a tick,
     * times 0.98) and keeps 0.91, and its pull is walkable; a passenger is not pulled (its vehicle is).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 20, batch = BATCH, skyAccess = true)
    public static void glidersFliersAndPassengers(GameTestHelper h) {
        Rig rig = new Rig(h);
        ServerPlayer glider = rig.player(new Vec3(2.5, TOP + 3, 2.5), false);
        ServerPlayer flier = rig.player(new Vec3(6.5, TOP + 3, 2.5), false);
        ServerPlayer rider = rig.player(new Vec3(10.5, TOP + 1, 2.5), false);
        Pig mount = h.spawnWithNoFreeWill(EntityType.PIG, new Vec3(10.5, TOP + 1, 2.5));
        try {
            glider.startFallFlying();
            flier.getAbilities().mayfly = true;
            flier.getAbilities().flying = true;
            h.assertTrue(rider.startRiding(mount, true), "the rider mounts");
            for (double pull : LAND_PULLS) {
                CoreTests.eq(h, 0.0, SafePush.walkablePull(glider, pull), "a glider is not pulled (" + pull + ")");
                CoreTests.eq(h, 0.0, SafePush.walkablePull(rider, pull), "a passenger is not pulled (" + pull + ")");
            }
            rig.assertWalkable(flier, "in creative flight", 0.91F, flier.getAbilities().getFlyingSpeed() * 0.98F);
        } finally {
            rider.stopRiding();
            mount.discard();
            rig.cleanUp();
        }
        h.succeed();
    }

    /**
     * {@link SafePush#sprintablePull} on stone, a pull to sprint out of (the Tide Titan's undertow, 0.09): a land pull is
     * unchanged up to 0.0953, walking or sprinting (its cap is the sprint's whether the victim sprints now or not), a
     * stronger one is cut to that; 0.09 settles above the walk (0.098) and below the sprint (0.127).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 20, batch = BATCH, skyAccess = true)
    public static void sprintablePullOnLand(GameTestHelper h) {
        Rig rig = new Rig(h);
        rig.block(2, 2, Blocks.STONE);
        ServerPlayer p = rig.player(new Vec3(2.5, TOP, 2.5), true);
        try {
            double cap = 0.9 * SPRINT * (1 - LAND) / LAND;
            h.assertTrue(cap > 0.0953 && cap < 0.0954, "the largest land pull kept is 0.0953, " + cap);
            for (boolean sprinting : new boolean[]{false, true}) {
                p.setSprinting(sprinting);
                for (double pull : new double[]{0.03, 0.072, 0.09}) {
                    double got = SafePush.sprintablePull(p, pull);
                    h.assertTrue(Math.abs(got - pull) < 1e-6 * pull, "on stone " + pull + " stays " + pull + " (sprinting " + sprinting + "), " + got);
                }
                double cut = SafePush.sprintablePull(p, 0.12);
                h.assertTrue(Math.abs(cut - cap) < 1e-6, "0.12 is cut to it (sprinting " + sprinting + "), " + cut);
            }
            double settled = 0.09 * LAND / (1 - LAND);
            h.assertTrue(settled > WALK && settled < SPRINT, "0.09 settles at " + settled + ", between the walk " + WALK + " and the sprint " + SPRINT);
        } finally {
            rig.cleanUp();
        }
        h.succeed();
    }

    /**
     * {@link SafePush#sprintablePull} away from land: cut until it settles at 0.9 of a sprinter's own push there (on
     * packed ice 1.3 times the walk's, in the air a player's 0.026 for 0.02, in water and lava the swim's 0.02, a
     * sprint-swimmer keeping 0.9 of its speed for 0.8). On ice and in the air that is above a walker's push: a pull to
     * sprint out of there too. A glider is not pulled.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 20, batch = BATCH, skyAccess = true)
    public static void sprintablePullStaysSprintableInEveryMedium(GameTestHelper h) {
        Rig rig = new Rig(h);
        rig.block(2, 2, Blocks.PACKED_ICE);
        ServerPlayer onIce = rig.player(new Vec3(2.5, TOP, 2.5), true);
        ServerPlayer inAir = rig.player(new Vec3(6.5, TOP + 3, 2.5), false);
        ServerPlayer glider = rig.player(new Vec3(10.5, TOP + 3, 2.5), false);
        Pig inWater = rig.pigIn(2, 8, Blocks.WATER), inLava = rig.pigIn(8, 8, Blocks.LAVA), sprintSwimming = rig.pigIn(8, 13, Blocks.WATER);
        h.runAfterDelay(2, () -> {
            try {
                sprintSwimming.setSprinting(true);
                glider.startFallFlying();
                h.assertTrue(inWater.isInWater() && sprintSwimming.isInWater(), "the pigs swim in the water");
                h.assertTrue(inLava.isInLava(), "the pig swims in the lava");
                float ice = 0.98F;
                double iceF = ice * 0.91F, walkIce = 0.1 * 0.98F * (0.21600002F / (ice * ice * ice)), airWalk = 0.02F * 0.98F;
                rig.assertSprintable(onIce, "on ice", iceF, walkIce * 1.3F);
                rig.assertSprintable(inAir, "in the air", 0.91F, 0.025999999F * 0.98F);
                rig.assertSprintable(inWater, "in water", 0.8F, 0.02F * 0.98F);
                rig.assertSprintable(sprintSwimming, "sprint-swimming", 0.9F, 0.02F * 0.98F);
                rig.assertSprintable(inLava, "in lava", 0.5, 0.02F * 0.98F);
                double iceSettled = SafePush.sprintablePull(onIce, 0.09) * iceF / (1 - iceF);
                double airSettled = SafePush.sprintablePull(inAir, 0.09) * 0.91F / (1 - 0.91F);
                h.assertTrue(iceSettled > walkIce, "on ice 0.09 settles at " + iceSettled + ", above the walk " + walkIce);
                h.assertTrue(airSettled > airWalk, "in the air 0.09 settles at " + airSettled + ", above the walk " + airWalk);
                CoreTests.eq(h, 0.0, SafePush.sprintablePull(glider, 0.09), "a glider is not pulled");
            } finally {
                rig.cleanUp();
            }
            h.succeed();
        });
    }

    private static final class Rig {
        private final GameTestHelper h;
        private final Map<BlockPos, BlockState> before = new LinkedHashMap<>();
        private final List<LivingEntity> victims = new ArrayList<>();

        Rig(GameTestHelper h) {
            this.h = h;
        }

        private void set(BlockPos rel, Block block) {
            before.putIfAbsent(rel, h.getBlockState(rel));
            h.setBlock(rel, block);
        }

        /** One block at {@link #Y}. */
        void block(int x, int z, Block block) {
            set(new BlockPos(x, Y, z), block);
        }

        /** A mock survival player at a test position, on the ground or in the air (mock players have no physics). */
        ServerPlayer player(Vec3 rel, boolean onGround) {
            ServerPlayer p = h.makeMockServerPlayerInLevel();
            p.setGameMode(GameType.SURVIVAL);
            p.moveTo(h.absoluteVec(rel));
            p.setOnGround(onGround);
            victims.add(p);
            return p;
        }

        /** A pig without free will in a 3 by 3 pool of {@code fluid} (in a basin), its middle at x, z. */
        Pig pigIn(int x, int z, Block fluid) {
            for (int dx = -2; dx <= 2; dx++) {
                for (int dz = -2; dz <= 2; dz++) {
                    set(new BlockPos(x + dx, Y, z + dz), Blocks.STONE);
                    set(new BlockPos(x + dx, Y + 1, z + dz), Math.abs(dx) == 2 || Math.abs(dz) == 2 ? Blocks.STONE : fluid);
                }
            }
            Pig pig = h.spawnWithNoFreeWill(EntityType.PIG, new Vec3(x + 0.5, TOP + 0.1, z + 0.5));
            victims.add(pig);
            return pig;
        }

        /**
         * Trap 10 with vanilla's {@code f} and own push {@code own} for where {@code v} is: for each land pull (and 0.09),
         * {@link SafePush#walkablePull}'s pull settles below its own push (at most 0.9 of it), while the land pull as it is
         * would not, for the strongest.
         */
        void assertWalkable(LivingEntity v, String where, double f, double own) {
            for (double land : new double[]{0.03, 0.06, 0.072, 0.09}) {
                double p = SafePush.walkablePull(v, land), u = 0;
                h.assertTrue(p >= 0 && Double.isFinite(p), where + ": a pull, finite and toward the centre, " + p);
                for (int t = 0; t < 400; t++) u = (u + p) * f;
                h.assertTrue(u < own && u <= 0.9 * own + 1e-9, where + ": " + land + " (as " + p + ") settles at " + u + ", below its push " + own);
            }
            double naive = 0.072 * f / (1 - f);
            h.assertTrue(naive > own, where + ": as it is, 0.072 would settle at " + naive + ", above its push " + own);
        }

        /**
         * {@link #assertWalkable} for {@link SafePush#sprintablePull}, with a sprinter's own push {@code sprint} where
         * {@code v} is: for each land pull (the undertow's 0.09 and one past the land cap) it settles below the sprint's
         * push (at most 0.9 of it), while 0.09 as it is would not.
         */
        void assertSprintable(LivingEntity v, String where, double f, double sprint) {
            for (double land : new double[]{0.03, 0.06, 0.09, 0.12}) {
                double p = SafePush.sprintablePull(v, land), u = 0;
                h.assertTrue(p >= 0 && Double.isFinite(p), where + ": a pull, finite and toward the centre, " + p);
                for (int t = 0; t < 400; t++) u = (u + p) * f;
                h.assertTrue(u < sprint && u <= 0.9 * sprint * (1 + 1e-6), where + ": " + land + " (as " + p + ") settles at " + u + ", below the sprint " + sprint);
            }
            double naive = 0.09 * f / (1 - f);
            h.assertTrue(naive > sprint, where + ": as it is, 0.09 would settle at " + naive + ", above the sprint " + sprint);
        }

        void cleanUp() {
            for (LivingEntity v : victims) {
                if (v instanceof ServerPlayer p) h.getLevel().getServer().getPlayerList().remove(p);
                else v.discard();
            }
            List<Map.Entry<BlockPos, BlockState>> blocks = new ArrayList<>(before.entrySet());
            for (int i = blocks.size() - 1; i >= 0; i--) h.setBlock(blocks.get(i).getKey(), blocks.get(i).getValue());
        }
    }
}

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
 * 0.216 / friction^3 on the ground, 0.02 times 0.98 in water, lava and the air.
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
                for (int t = 0; t < 400; t++) u = (u + p) * f;
                h.assertTrue(u < own && u <= 0.9 * own + 1e-9, where + ": " + land + " (as " + p + ") settles at " + u + ", below its push " + own);
            }
            double naive = 0.072 * f / (1 - f);
            h.assertTrue(naive > own, where + ": as it is, 0.072 would settle at " + naive + ", above its push " + own);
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

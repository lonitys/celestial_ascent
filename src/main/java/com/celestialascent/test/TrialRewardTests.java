package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.boss.ascension.TrophyBlock;
import com.celestialascent.trial.Rush;
import com.celestialascent.trial.RushTrophyBlock;
import com.celestialascent.trial.TrialItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.BlockItemStateProperties;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/** The Trial's rewards (B2b decision F): the rush trophy; what a win pays, once and every time; the best times. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class TrialRewardTests {
    private TrialRewardTests() {}

    static final String TROPHY = "b2b_trophy";

    /** The rush and tier a rush trophy's stack carries. */
    static BlockItemStateProperties props(ItemStack s) {
        return s.getOrDefault(DataComponents.BLOCK_STATE, BlockItemStateProperties.EMPTY);
    }

    /** Placed from its item it takes its rush and tier and faces the player; pick-block and breaking, even in a blast, give it back with both. */
    @GameTest(template = CoreTests.FLOOR, batch = TROPHY)
    public static void rushTrophyPlacedAndBroken(GameTestHelper h) {
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 1.5));
        ItemStack stack = TrialItems.rushTrophy(Rush.STARS, AscensionTier.IV);
        BlockPos floor = h.absolutePos(new BlockPos(8, 1, 6));
        BlockPlaceContext ctx = new BlockPlaceContext(h.getLevel(), p, InteractionHand.MAIN_HAND, stack,
                new BlockHitResult(Vec3.atCenterOf(floor).add(0, 0.5, 0), Direction.UP, floor, false));
        ((BlockItem) stack.getItem()).place(ctx);
        BlockPos at = floor.above();
        BlockState state = h.getLevel().getBlockState(at);
        h.assertTrue(state.is(TrialItems.RUSH_TROPHY.get()), "placed");
        CoreTests.eq(h, 4, state.getValue(RushTrophyBlock.TIER), "its tier in the block state");
        CoreTests.eq(h, Rush.STARS, state.getValue(RushTrophyBlock.RUSH), "its rush in the block state");
        CoreTests.eq(h, Direction.NORTH, state.getValue(RushTrophyBlock.FACING), "facing the player who placed it (north of it)");
        CoreTests.eq(h, 1200f, state.getBlock().getExplosionResistance(), "blast resistance 1200");
        ItemStack picked = state.getBlock().getCloneItemStack(h.getLevel(), at, state);
        h.assertTrue(picked.is(TrialItems.RUSH_TROPHY_ITEM.get()) && props(picked).get(RushTrophyBlock.RUSH) == Rush.STARS
                && Integer.valueOf(4).equals(props(picked).get(RushTrophyBlock.TIER)), "pick-block gives it with its rush and tier");
        for (int i = 0; i < 20; i++) {
            List<ItemStack> drops = state.getDrops(new LootParams.Builder(h.getLevel()).withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(at))
                    .withParameter(LootContextParams.TOOL, ItemStack.EMPTY).withParameter(LootContextParams.EXPLOSION_RADIUS, 100f));
            h.assertTrue(drops.size() == 1 && drops.get(0).is(TrialItems.RUSH_TROPHY_ITEM.get()), "it drops itself, also in a blast");
            CoreTests.eq(h, 4, props(drops.get(0)).get(RushTrophyBlock.TIER), "with its tier");
            CoreTests.eq(h, Rush.STARS, props(drops.get(0)).get(RushTrophyBlock.RUSH), "with its rush");
        }
        h.getLevel().setBlockAndUpdate(at, Blocks.AIR.defaultBlockState());
        h.succeed();
    }

    /** Its name (rush and tier), fire-resistant, and its frame per tier: starstone at I, then B2a's bronze, silver, gold, starlight. */
    @GameTest(template = CoreTests.FLOOR, batch = TROPHY)
    public static void rushTrophyNameAndFrames(GameTestHelper h) {
        ItemStack s = TrialItems.rushTrophy(Rush.GREAT, AscensionTier.II);
        TranslatableContents name = (TranslatableContents) s.getHoverName().getContents();
        CoreTests.eq(h, "block.celestialascent.rush_trophy.named", name.getKey(), "named after rush and tier");
        h.assertTrue(s.has(DataComponents.FIRE_RESISTANT), "fire-resistant, as B2a's trophy");
        CoreTests.eq(h, "trial.celestialascent.rush.great.trophy", ((TranslatableContents) ((net.minecraft.network.chat.Component) name.getArgs()[0])
                .getContents()).getKey(), "the Great Rush's trophy");
        CoreTests.eq(h, RushTrophyBlock.STARSTONE, RushTrophyBlock.frameColor(1), "tier I: a plain starstone frame");
        for (int t = 2; t <= AscensionTier.MAX; t++) CoreTests.eq(h, TrophyBlock.frameColor(t), RushTrophyBlock.frameColor(t), "tier " + t + " as B2a's trophy");
        h.succeed();
    }
}

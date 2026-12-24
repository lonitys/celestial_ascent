package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.abyss.Abyss;
import com.celestialascent.boss.ascension.AscensionItems;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.boss.ascension.TrophyBlock;
import com.celestialascent.boss.ascension.TrophyBlockEntity;
import com.celestialascent.boss.difficulty.BossReference;
import com.celestialascent.compat.Emc;
import com.celestialascent.core.CAReg;
import com.celestialascent.empire.Empire;
import com.celestialascent.stars.Stars;
import com.celestialascent.titans.Element;
import com.celestialascent.titans.Titans;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/** The Ascension items (B2a spec §2, Items): the seal and its recipe, the cores' tag, the splitter of each boss, the trophy. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class AscensionItemsTests {
    private AscensionItemsTests() {}

    static final String ITEMS = "b2a_items";

    static List<Item> cores() {
        List<Item> out = new ArrayList<>();
        for (Element e : Element.values()) out.add(Titans.CORES.get(e).get());
        out.add(Empire.COLOSSUS_CORE.get());
        out.add(Stars.DORMANT_STAR_CORE.get());
        out.add(Abyss.VOID_HEART.get());
        return out;
    }

    private static CraftingInput grid(ItemStack... items) {
        List<ItemStack> all = new ArrayList<>(List.of(items));
        while (all.size() < 9) all.add(ItemStack.EMPTY);
        return CraftingInput.of(3, 3, all);
    }

    /** One boss core and four gold ingots, shapeless, make a seal; a Sentinel drop or three gold do not. */
    @GameTest(template = CoreTests.FLOOR, batch = ITEMS)
    public static void sealFromAnyCoreAndFourGold(GameTestHelper h) {
        var found = h.getLevel().getRecipeManager().byKey(ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "ascension_seal"));
        h.assertTrue(found.isPresent(), "the seal's recipe");
        RecipeHolder<?> holder = found.get();
        h.assertTrue(holder.value() instanceof CraftingRecipe, "a crafting recipe");
        CraftingRecipe recipe = (CraftingRecipe) holder.value();
        ItemStack gold = new ItemStack(Items.GOLD_INGOT);
        for (Item core : cores()) {
            CraftingInput in = grid(gold, new ItemStack(core), gold.copy(), gold.copy(), gold.copy());
            h.assertTrue(recipe.matches(in, h.getLevel()), "a seal from " + BuiltInRegistries.ITEM.getKey(core));
            h.assertTrue(recipe.assemble(in, h.getLevel().registryAccess()).is(AscensionItems.SEAL.get()), "makes a seal");
        }
        h.assertFalse(recipe.matches(grid(new ItemStack(Empire.IMPERIAL_PLATING.get()), gold, gold.copy(), gold.copy(), gold.copy()),
                h.getLevel()), "not from the Sentinel's plating");
        h.assertFalse(recipe.matches(grid(new ItemStack(Titans.CORES.get(Element.FROST).get()), gold, gold.copy(), gold.copy()),
                h.getLevel()), "not with three gold");
        h.succeed();
    }

    @GameTest(template = CoreTests.FLOOR, batch = ITEMS)
    public static void coresTagHoldsTheSevenCores(GameTestHelper h) {
        for (Item core : cores()) h.assertTrue(new ItemStack(core).is(AscensionItems.ASCENSION_CORES), BuiltInRegistries.ITEM.getKey(core) + " is a core");
        h.assertFalse(new ItemStack(Empire.IMPERIAL_PLATING.get()).is(AscensionItems.ASCENSION_CORES), "the Sentinel's plating is no core");
        h.assertFalse(new ItemStack(Empire.ENDER_GEAR.get()).is(AscensionItems.ASCENSION_CORES), "nor its gears");
        CoreTests.eq(h, 7, BuiltInRegistries.ITEM.getTag(AscensionItems.ASCENSION_CORES).map(t -> t.size()).orElse(0), "seven cores");
        h.succeed();
    }

    /** A splitter carries its boss and is named after it; the plain item keeps its own name. */
    @GameTest(template = CoreTests.FLOOR, batch = ITEMS)
    public static void splitterOfABoss(GameTestHelper h) {
        ResourceLocation frost = ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "frost_titan");
        ItemStack s = AscensionItems.splitter(frost, 3);
        CoreTests.eq(h, 3, s.getCount(), "count");
        CoreTests.eq(h, frost, AscensionItems.bossOf(s), "its boss");
        TranslatableContents name = (TranslatableContents) s.getHoverName().getContents();
        CoreTests.eq(h, "item.celestialascent.ascension_splitter.boss", name.getKey(), "named after its boss");
        CoreTests.eq(h, "entity.celestialascent.frost_titan", ((TranslatableContents) ((net.minecraft.network.chat.Component) name.getArgs()[0])
                .getContents()).getKey(), "the boss's name");
        TranslatableContents plain = (TranslatableContents) new ItemStack(AscensionItems.SPLITTER.get()).getHoverName().getContents();
        CoreTests.eq(h, "item.celestialascent.ascension_splitter", plain.getKey(), "a splitter of no boss");
        h.assertTrue(AscensionItems.bossOf(new ItemStack(AscensionItems.SPLITTER.get())) == null, "no boss");
        // A boss no language knows (removed, or another mod's id): the plain name, not the raw entity key.
        TranslatableContents gone = (TranslatableContents) AscensionItems.splitter(
                ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "gone"), 1).getHoverName().getContents();
        CoreTests.eq(h, "item.celestialascent.ascension_splitter", gone.getKey(), "a splitter of an unknown boss");
        // Splitters of one boss stack; a frost and a void splitter do not.
        ResourceLocation voidId = ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "void_sovereign");
        h.assertTrue(ItemStack.isSameItemSameComponents(AscensionItems.splitter(frost, 1), AscensionItems.splitter(frost, 2)),
                "two frost splitters stack");
        h.assertFalse(ItemStack.isSameItemSameComponents(AscensionItems.splitter(frost, 1), AscensionItems.splitter(voidId, 1)),
                "a frost and a void splitter do not");
        CoreTests.eq(h, 10_000_000L, Emc.VALUES.get(AscensionItems.SPLITTER), "a splitter's EMC");
        h.succeed();
    }

    /** The creative tab (and so JEI) shows a splitter per boss, in ladder order, right after the plain one. */
    @GameTest(template = CoreTests.FLOOR, batch = ITEMS)
    public static void tabShowsTheTenSplitters(GameTestHelper h) {
        List<Supplier<ItemStack>> extras = CAReg.TAB_EXTRAS.get(AscensionItems.SPLITTER);
        h.assertTrue(extras != null, "variants after the splitter");
        CoreTests.eq(h, BossReference.BOSSES.size(), extras.size(), "one per boss");
        for (int i = 0; i < BossReference.BOSSES.size(); i++) {
            CoreTests.eq(h, ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, BossReference.BOSSES.get(i)),
                    AscensionItems.bossOf(extras.get(i).get()), "variant " + i);
        }
        h.succeed();
    }

    /** A trophy broken drops itself with its boss and tier. */
    @GameTest(template = CoreTests.FLOOR, batch = ITEMS)
    public static void trophyKeepsItsBossAndTierWhenBroken(GameTestHelper h) {
        ResourceLocation frost = ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "frost_titan");
        BlockPos rel = new BlockPos(4, 2, 4), abs = h.absolutePos(rel);
        BlockState state = AscensionItems.TROPHY.get().defaultBlockState().setValue(TrophyBlock.TIER, 4);
        h.setBlock(rel, state);
        h.assertTrue(h.getLevel().getBlockEntity(abs) instanceof TrophyBlockEntity, "a trophy has its block entity");
        TrophyBlockEntity be = (TrophyBlockEntity) h.getLevel().getBlockEntity(abs);
        be.setBoss(frost);
        List<ItemStack> drops = Block.getDrops(h.getLevel().getBlockState(abs), h.getLevel(), abs, be);
        CoreTests.eq(h, 1, drops.size(), "one drop");
        ItemStack drop = drops.get(0);
        h.assertTrue(drop.is(AscensionItems.TROPHY_ITEM.get()), "the trophy itself");
        CoreTests.eq(h, frost, AscensionItems.bossOf(drop), "its boss");
        CoreTests.eq(h, 4, drop.get(AscensionItems.TIER.get()), "its tier");
        h.setBlock(rel, net.minecraft.world.level.block.Blocks.AIR);
        h.succeed();
    }

    /** A trophy comes once: lava and fire can't destroy it as an item (the void still does), as a netherite item. */
    @GameTest(template = CoreTests.FLOOR, batch = ITEMS)
    public static void trophyItemIsFireResistant(GameTestHelper h) {
        ItemStack trophy = AscensionItems.trophy(ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "frost_titan"),
                com.celestialascent.boss.ascension.AscensionTier.II);
        var sources = h.getLevel().damageSources();
        h.assertFalse(trophy.canBeHurtBy(sources.lava()), "lava spares a trophy");
        h.assertFalse(trophy.canBeHurtBy(sources.inFire()), "fire spares a trophy");
        h.assertTrue(trophy.canBeHurtBy(sources.fellOutOfWorld()), "the void does not");
        h.succeed();
    }

    /** Pick-block (creative, without Ctrl) gives the trophy as it stands; one without a boss gives the plain trophy. */
    @GameTest(template = CoreTests.FLOOR, batch = ITEMS)
    @SuppressWarnings("deprecation") // the three-argument getCloneItemStack is what NeoForge's pick-block hook calls
    public static void trophyPickBlockKeepsBossAndTier(GameTestHelper h) {
        ResourceLocation frost = ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "frost_titan");
        BlockPos rel = new BlockPos(4, 2, 4), abs = h.absolutePos(rel);
        h.setBlock(rel, AscensionItems.TROPHY.get().defaultBlockState().setValue(TrophyBlock.TIER, 4));
        BlockState state = h.getLevel().getBlockState(abs);
        ItemStack empty = state.getBlock().getCloneItemStack(h.getLevel(), abs, state);
        h.assertTrue(empty.is(AscensionItems.TROPHY_ITEM.get()), "a trophy without a boss picks the trophy");
        h.assertTrue(AscensionItems.bossOf(empty) == null, "the plain trophy");
        ((TrophyBlockEntity) h.getLevel().getBlockEntity(abs)).setBoss(frost);
        ItemStack picked = state.getBlock().getCloneItemStack(h.getLevel(), abs, state);
        h.assertTrue(picked.is(AscensionItems.TROPHY_ITEM.get()), "the trophy itself");
        CoreTests.eq(h, frost, AscensionItems.bossOf(picked), "its boss");
        CoreTests.eq(h, 4, picked.get(AscensionItems.TIER.get()), "its tier");
        h.setBlock(rel, net.minecraft.world.level.block.Blocks.AIR);
        h.succeed();
    }

    /** A trophy's boss survives a save and a load (the chunk on disk), and the client's update tag carries it. */
    @GameTest(template = CoreTests.FLOOR, batch = ITEMS)
    public static void trophyBossSurvivesSaveAndSync(GameTestHelper h) {
        ResourceLocation seraph = ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "astral_seraph");
        var registries = h.getLevel().registryAccess();
        BlockPos at = h.absolutePos(new BlockPos(4, 2, 4));
        BlockState state = AscensionItems.TROPHY.get().defaultBlockState().setValue(TrophyBlock.TIER, 3);
        TrophyBlockEntity saved = new TrophyBlockEntity(at, state);
        saved.setBoss(seraph);
        TrophyBlockEntity loaded = new TrophyBlockEntity(at, state);
        loaded.loadWithComponents(saved.saveWithFullMetadata(registries), registries);
        CoreTests.eq(h, seraph, loaded.boss(), "the boss after a save and a load");
        CoreTests.eq(h, seraph.toString(), saved.getUpdateTag(registries).getString("Boss"), "the update tag's boss");
        TrophyBlockEntity none = new TrophyBlockEntity(at, state);
        none.loadWithComponents(new TrophyBlockEntity(at, state).saveWithFullMetadata(registries), registries);
        h.assertTrue(none.boss() == null, "no boss saved, none loaded");
        h.assertFalse(new TrophyBlockEntity(at, state).getUpdateTag(registries).contains("Boss"), "no boss, none in the update tag");
        h.succeed();
    }

    /** A trophy placed from its item takes its tier into the block state and its boss into the block entity. */
    @GameTest(template = CoreTests.FLOOR, batch = ITEMS)
    public static void trophyPlacedFromItsItem(GameTestHelper h) {
        ResourceLocation voidId = ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "void_sovereign");
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 1.5));
        ItemStack stack = AscensionItems.trophy(voidId, AscensionTier.V);
        BlockPos floor = h.absolutePos(new BlockPos(8, 1, 6));
        BlockPlaceContext ctx = new BlockPlaceContext(h.getLevel(), p, InteractionHand.MAIN_HAND, stack,
                new BlockHitResult(Vec3.atCenterOf(floor).add(0, 0.5, 0), Direction.UP, floor, false));
        ((BlockItem) stack.getItem()).place(ctx);
        BlockPos at = floor.above();
        BlockState state = h.getLevel().getBlockState(at);
        h.assertTrue(state.is(AscensionItems.TROPHY.get()), "placed");
        CoreTests.eq(h, 5, state.getValue(TrophyBlock.TIER), "its tier in the block state");
        h.assertTrue(h.getLevel().getBlockEntity(at) instanceof TrophyBlockEntity be && voidId.equals(be.boss()), "its boss in the block entity");
        CoreTests.eq(h, Direction.NORTH, state.getValue(TrophyBlock.FACING), "facing the player, who looks south");
        // North is also the default facing, so a second trophy is placed with the player looking west: it faces east.
        p.setYRot(90);
        ItemStack second = AscensionItems.trophy(voidId, AscensionTier.II);
        BlockPos floor2 = h.absolutePos(new BlockPos(10, 1, 6));
        ((BlockItem) second.getItem()).place(new BlockPlaceContext(h.getLevel(), p, InteractionHand.MAIN_HAND, second,
                new BlockHitResult(Vec3.atCenterOf(floor2).add(0, 0.5, 0), Direction.UP, floor2, false)));
        BlockState state2 = h.getLevel().getBlockState(floor2.above());
        h.assertTrue(state2.is(AscensionItems.TROPHY.get()), "the second one placed");
        CoreTests.eq(h, Direction.EAST, state2.getValue(TrophyBlock.FACING), "facing the player, who looks west");
        h.getLevel().setBlockAndUpdate(floor2.above(), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
        h.getLevel().setBlockAndUpdate(at, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
        CoreTests.removePlayers(h, p);
        h.succeed();
    }

    /** The trophy item: named after its boss and tier, its frame's colour per tier. */
    @GameTest(template = CoreTests.FLOOR, batch = ITEMS)
    public static void trophyNameAndFrames(GameTestHelper h) {
        ItemStack s = AscensionItems.trophy(ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "sun_herald"), AscensionTier.III);
        TranslatableContents name = (TranslatableContents) s.getHoverName().getContents();
        CoreTests.eq(h, "block.celestialascent.ascension_trophy.named", name.getKey(), "named after boss and tier");
        CoreTests.eq(h, 3, s.get(AscensionItems.TIER.get()), "tier III");
        int[] want = {0xCD7F32, 0xC9D1D9, 0xF2C53D, 0xBDE6FF};
        for (int t = 2; t <= 5; t++) CoreTests.eq(h, want[t - 2], TrophyBlock.frameColor(t), "frame of tier " + t);
        CoreTests.eq(h, 2, AscensionItems.trophy(ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "sun_herald"), AscensionTier.I)
                .get(AscensionItems.TIER.get()), "a trophy is at least tier II");
        // As the splitter: a boss no language knows keeps the plain name.
        TranslatableContents gone = (TranslatableContents) AscensionItems.trophy(
                ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "gone"), AscensionTier.IV).getHoverName().getContents();
        CoreTests.eq(h, "block.celestialascent.ascension_trophy", gone.getKey(), "a trophy of an unknown boss");
        h.succeed();
    }
}

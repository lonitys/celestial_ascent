package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.abyss.Abyss;
import com.celestialascent.boss.ascension.AscensionItems;
import com.celestialascent.boss.difficulty.BossReference;
import com.celestialascent.core.CAReg;
import com.celestialascent.empire.Empire;
import com.celestialascent.stars.Stars;
import com.celestialascent.titans.Element;
import com.celestialascent.titans.Titans;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/** The Ascension items (B2a spec §2, Items): the seal and its recipe, the cores' tag, the splitter of each boss. */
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
        h.succeed();
    }

    /** The creative tab (and so JEI) shows the ten splitters, in ladder order, right after the plain one. */
    @GameTest(template = CoreTests.FLOOR, batch = ITEMS)
    public static void tabShowsTheTenSplitters(GameTestHelper h) {
        List<Supplier<ItemStack>> extras = CAReg.TAB_EXTRAS.get(AscensionItems.SPLITTER);
        h.assertTrue(extras != null, "variants after the splitter");
        CoreTests.eq(h, 10, extras.size(), "one per boss");
        for (int i = 0; i < 10; i++) {
            CoreTests.eq(h, ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, BossReference.BOSSES.get(i)),
                    AscensionItems.bossOf(extras.get(i).get()), "variant " + i);
        }
        h.succeed();
    }
}

package com.celestialascent.compat.jei;

import com.celestialascent.CelestialAscent;
import com.celestialascent.armor.ArmorStages;
import com.celestialascent.boss.BossSummons;
import com.celestialascent.boss.ascension.AscensionItems;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.core.CAReg;
import com.celestialascent.core.station.StationBlock;
import com.celestialascent.core.station.StationButtons;
import com.celestialascent.core.station.StationMenu;
import com.celestialascent.core.station.StationRecipe;
import com.celestialascent.core.station.StationType;
import com.celestialascent.core.station.Stations;
import com.celestialascent.economy.CoinTier;
import com.celestialascent.economy.Economy;
import com.celestialascent.economy.Professions;
import com.celestialascent.empire.Empire;
import com.celestialascent.evolution.perk.PerkKind;
import com.celestialascent.guide.Guide;
import com.celestialascent.stars.Stars;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.ingredients.subtypes.ISubtypeInterpreter;
import mezz.jei.api.ingredients.subtypes.UidContext;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.transfer.IRecipeTransferError;
import mezz.jei.api.recipe.transfer.IRecipeTransferHandlerHelper;
import mezz.jei.api.recipe.transfer.IRecipeTransferInfo;
import mezz.jei.api.registration.IGuiHandlerRegistration;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import mezz.jei.api.registration.IRecipeTransferRegistration;
import mezz.jei.api.registration.ISubtypeRegistration;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Block;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/**
 * JEI support. Only JEI loads this class (through {@link JeiPlugin}); nothing else in the mod refers to
 * the {@code compat.jei} package except the dev-only showcase behind a mod-loaded check.
 */
@JeiPlugin
public final class CelestialJeiPlugin implements IModPlugin {
    private static final ResourceLocation UID = ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "jei");

    /** A profession with its workstation, for the trade categories. */
    private record Profession(String name, Supplier<VillagerProfession> profession, Supplier<? extends ItemLike> workstation) {}

    private static List<Profession> professions() {
        return List.of(new Profession("banker", Professions.BANKER, Economy.BANK_COUNTER),
                new Profession("titansmith", Professions.TITANSMITH, Economy.TITAN_ANVIL),
                new Profession("relic_dealer", Professions.RELIC_DEALER, Economy.RELIC_PEDESTAL));
    }

    /** Each station type with the block that hosts it. */
    private static Map<StationType, Block> stationBlocks() {
        Map<StationType, Block> out = new LinkedHashMap<>();
        for (var holder : Stations.BLOCKS) {
            StationBlock block = holder.get();
            out.putIfAbsent(block.type(), block);
        }
        return out;
    }

    @Override
    public ResourceLocation getPluginUid() {
        return UID;
    }

    @Override
    public void registerCategories(IRecipeCategoryRegistration registration) {
        IGuiHelper gui = registration.getJeiHelpers().getGuiHelper();
        stationBlocks().forEach((type, block) -> registration.addRecipeCategories(new StationCategory(gui, type, block)));
        registration.addRecipeCategories(new SummonCategory(gui));
        registration.addRecipeCategories(new AscensionCategory(gui));
        registration.addRecipeCategories(new SocketsCategory(gui)); // C2: each boss's splitter and its two socket powers
        for (Profession p : professions()) registration.addRecipeCategories(new TradeCategory(gui, p.name(), p.workstation().get()));
    }

    @Override
    public void registerRecipes(IRecipeRegistration registration) {
        for (StationType type : stationBlocks().keySet()) {
            List<StationRecipe.Example> examples = new ArrayList<>();
            for (StationRecipe r : type.recipes) examples.addAll(r.examples().get());
            // Upgrades first, then armor evolutions (the modules add their recipes in no fixed order).
            examples.sort(Comparator.comparing(e -> ArmorStages.stage(e.base()) > 0 && ArmorStages.ready(e.base())));
            registration.addRecipes(StationCategory.type(type), examples);
        }
        registration.addRecipes(SummonCategory.TYPE, BossSummons.all());
        registration.addRecipes(AscensionCategory.TYPE, AscensionCategory.recipes());
        // C2: a page for each ladder boss's splitter in a socket; a perk page for each kind of gear, on every piece of it
        registration.addRecipes(SocketsCategory.TYPE, SocketsLayout.PAGES);
        for (PerkKind kind : PerkKind.values()) {
            registration.addItemStackInfo(PerkPages.items(kind).stream().map(ItemStack::new).toList(), PerkPages.page(kind).toArray(Component[]::new));
        }
        for (Profession p : professions()) registration.addRecipes(TradeCategory.type(p.name()), Professions.displays(p.profession()));

        info(registration, Economy.COINS.values().stream().map(c -> new ItemStack(c.get())).toList(), "coins");
        info(registration, List.of(new ItemStack(Empire.DRAGON_HEART.get())), "dragon_heart");
        info(registration, List.of(new ItemStack(Stars.DORMANT_STAR_CORE.get())), "dormant_star_core");
        info(registration, List.of(new ItemStack(Economy.SHOP_STALL.get())), "shop_stall");
        info(registration, List.of(new ItemStack(Economy.QUEST_BOARD.get())), "quest_board");
        info(registration, List.of(new ItemStack(Economy.BANK_COUNTER.get())), "bank_counter");
        info(registration, List.of(new ItemStack(Guide.CODEX.get())), "codex");
        info(registration, ArmorStages.pieces().stream().map(ItemStack::new).toList(), "armor");
        List<ItemStack> weapons = com.celestialascent.weapons.Weapons.all().stream().map(ItemStack::new).toList();
        for (PerkKind kind : List.of(PerkKind.BOW, PerkKind.CROSSBOW)) info(registration, PerkPages.items(kind).stream().map(ItemStack::new).toList(), kind.key());
        info(registration, weapons, "weapons");
        info(registration, weapons, "weaknesses");
        info(registration, List.of(new ItemStack(com.celestialascent.weapons.Consumables.CELESTIAL_OIL.get())), "celestial_oil");
        info(registration, List.of(
                net.minecraft.world.item.alchemy.PotionContents.createItemStack(Items.POTION, com.celestialascent.weapons.Consumables.STEADFAST_POTION),
                net.minecraft.world.item.alchemy.PotionContents.createItemStack(Items.POTION, com.celestialascent.weapons.Consumables.LONG_STEADFAST_POTION),
                net.minecraft.world.item.alchemy.PotionContents.createItemStack(Items.SPLASH_POTION, com.celestialascent.weapons.Consumables.STEADFAST_POTION),
                net.minecraft.world.item.alchemy.PotionContents.createItemStack(Items.LINGERING_POTION, com.celestialascent.weapons.Consumables.STEADFAST_POTION)),
                "steadfast");
        // B2a: the Ascension items. Each boss's splitter and each boss and tier's trophy is an item of its own to JEI
        // (registerItemSubtypes), so every one of them carries its page, the plain ones too.
        info(registration, List.of(new ItemStack(AscensionItems.SEAL.get())), "ascension_seal");
        List<ItemStack> splitters = new ArrayList<>();
        splitters.add(new ItemStack(AscensionItems.SPLITTER.get()));
        splitters.addAll(AscensionCategory.splitters(1));
        info(registration, splitters, "ascension_splitter");
        List<ItemStack> trophies = new ArrayList<>();
        trophies.add(new ItemStack(AscensionItems.TROPHY_ITEM.get()));
        for (AscensionTier t : AscensionCategory.recipes()) trophies.addAll(AscensionCategory.trophies(t));
        info(registration, trophies, "ascension_trophy");
        // B2b: the Trial's items. Each rush trophy (rush and tier) is an item of its own to JEI (registerItemSubtypes), so
        // every one carries the page, the plain one too; the Trial Altar's recipe shows by itself.
        info(registration, List.of(new ItemStack(com.celestialascent.trial.TrialItems.TRIAL_STAR.get())), "trial_star");
        // C1: the Spark of the First, stage V's cost.
        info(registration, List.of(new ItemStack(com.celestialascent.ascendant.Ascendant.SPARK_OF_THE_FIRST.get())), "spark_of_the_first");
        List<ItemStack> rushTrophies = new ArrayList<>();
        rushTrophies.add(new ItemStack(com.celestialascent.trial.TrialItems.RUSH_TROPHY_ITEM.get()));
        for (com.celestialascent.trial.Rush r : com.celestialascent.trial.Rush.values()) {
            for (AscensionTier t : AscensionTier.values()) rushTrophies.add(com.celestialascent.trial.TrialItems.rushTrophy(r, t));
        }
        info(registration, rushTrophies, "rush_trophy");
        info(registration, List.of(new ItemStack(com.celestialascent.trial.TrialItems.TRIAL_ALTAR.get())), "trial_altar");
        // B3a: the Zenith Sigil (its recipe shows by itself).
        info(registration, List.of(new ItemStack(com.celestialascent.ascendant.Ascendant.ZENITH_SIGIL.get())), "zenith_sigil");
        // The Celestial Crystal belongs to the trade city update; look it up so this builds without it.
        Optional<Item> crystal = BuiltInRegistries.ITEM.getOptional(ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "celestial_crystal"));
        crystal.ifPresent(item -> info(registration, List.of(new ItemStack(item)), "celestial_crystal"));
    }

    private static void info(IRecipeRegistration registration, List<ItemStack> stacks, String key) {
        registration.addItemStackInfo(stacks, Component.translatable("jei.celestialascent.info." + key));
    }

    @Override
    public void registerRecipeCatalysts(IRecipeCatalystRegistration registration) {
        stationBlocks().forEach((type, block) -> registration.addRecipeCatalyst(block, StationCategory.type(type)));
        // The summoning blocks (BossSummons.summoningBlocks: the beacon is the Void Sovereign's, the Ascension Altar the
        // First Ascendant's) serve the summon page and, as a tier is chosen there, the ascension page.
        for (ItemLike block : BossSummons.summoningBlocks()) {
            registration.addRecipeCatalyst(block, SummonCategory.TYPE);
            registration.addRecipeCatalyst(block, AscensionCategory.TYPE);
        }
        registration.addRecipeCatalyst(AscensionItems.SEAL.get(), AscensionCategory.TYPE);
        stationBlocks().values().forEach(block -> registration.addRecipeCatalyst(block, SocketsCategory.TYPE)); // where splitters go in and out
        for (Profession p : professions()) registration.addRecipeCatalyst(p.workstation().get(), TradeCategory.type(p.name()));
    }

    /**
     * Each boss's splitter, and each boss and tier's trophy, as an item of its own (B2a): JEI lists the splitters the
     * creative tab shows, one per boss, and a lookup on one finds its own boss's pages. A plain splitter or trophy (no
     * boss) is the item.
     * B2b: each rush trophy too, by the rush and tier its block-state component carries (the 20 the creative tab shows).
     */
    @Override
    public void registerItemSubtypes(ISubtypeRegistration registration) {
        ISubtypeInterpreter<ItemStack> byBoss = new ISubtypeInterpreter<>() {
            @Override
            public Object getSubtypeData(ItemStack stack, UidContext context) {
                ResourceLocation boss = AscensionItems.bossOf(stack);
                if (boss == null) return null;
                Integer tier = stack.get(AscensionItems.TIER.get());
                return tier == null ? boss.toString() : boss + "/" + tier;
            }

            @Override
            public String getLegacyStringSubtypeInfo(ItemStack stack, UidContext context) {
                Object data = getSubtypeData(stack, context);
                return data == null ? "" : data.toString();
            }
        };
        registration.registerSubtypeInterpreter(AscensionItems.SPLITTER.get(), byBoss);
        registration.registerSubtypeInterpreter(AscensionItems.TROPHY_ITEM.get(), byBoss);
        // B2b: a rush trophy's rush and tier (its block-state component); one without a rush is the plain item.
        registration.registerSubtypeInterpreter(com.celestialascent.trial.TrialItems.RUSH_TROPHY_ITEM.get(), new ISubtypeInterpreter<>() {
            @Override
            public Object getSubtypeData(ItemStack stack, UidContext context) {
                var props = stack.get(net.minecraft.core.component.DataComponents.BLOCK_STATE);
                if (props == null) return null;
                com.celestialascent.trial.Rush rush = props.get(com.celestialascent.trial.RushTrophyBlock.RUSH);
                Integer tier = props.get(com.celestialascent.trial.RushTrophyBlock.TIER);
                return rush == null ? null : rush.key() + "/" + (tier == null ? 1 : tier);
            }

            @Override
            public String getLegacyStringSubtypeInfo(ItemStack stack, UidContext context) {
                Object data = getSubtypeData(stack, context);
                return data == null ? "" : data.toString();
            }
        });
    }

    @Override
    public void registerRecipeTransferHandlers(IRecipeTransferRegistration registration) {
        for (StationType type : stationBlocks().keySet()) registration.addRecipeTransferHandler(new StationTransfer(type, registration.getTransferHelper()));
    }

    /** The station screen's tabs and its Evolve card lie outside the panel: JEI's overlays keep off them (StationScreen.extraAreas). */
    @Override
    public void registerGuiHandlers(IGuiHandlerRegistration registration) {
        registration.addGuiContainerHandler(com.celestialascent.client.StationScreen.class, new StationGuiHandler());
    }

    /**
     * The + button: base and materials go into the station's slots (menu order: base, materials, output, inventory), from
     * the Evolve tab only (decision D.1: the Perks and Sockets tabs hide the materials, and the server's menu refuses them
     * there); from another tab the button says so.
     */
    private record StationTransfer(StationType station, IRecipeTransferHandlerHelper helper) implements IRecipeTransferInfo<StationMenu, StationRecipe.Example> {
        @Override
        public Class<? extends StationMenu> getContainerClass() {
            return StationMenu.class;
        }

        @Override
        public Optional<MenuType<StationMenu>> getMenuType() {
            return Optional.of(Stations.MENU.get());
        }

        @Override
        public RecipeType<StationRecipe.Example> getRecipeType() {
            return StationCategory.type(station);
        }

        @Override
        public boolean canHandle(StationMenu menu, StationRecipe.Example recipe) {
            return menu.type == station && menu.tab() == StationButtons.TAB_EVOLVE; // every station shares one menu type
        }

        /** This station's menu in another tab: the + button is greyed and says where it works. */
        @Override
        public @Nullable IRecipeTransferError getHandlingError(StationMenu menu, StationRecipe.Example recipe) {
            return menu.type == station ? helper.createUserErrorWithTooltip(Component.translatable("gui.celestialascent.station.jei_evolve_only")) : null;
        }

        @Override
        public List<Slot> getRecipeSlots(StationMenu menu, StationRecipe.Example recipe) {
            return menu.slots.subList(0, 1 + station.mats.length);
        }

        @Override
        public List<Slot> getInventorySlots(StationMenu menu, StationRecipe.Example recipe) {
            return menu.slots.subList(station.size(), station.size() + 36);
        }

        /**
         * Complete sets cap every slot at the smallest stack limit among them: the armor piece (1) would
         * leave a single shard. Each slot gets the count the recipe shows instead.
         */
        @Override
        public boolean requireCompleteSets(StationMenu menu, StationRecipe.Example recipe) {
            return false;
        }
    }

    @Override
    public void onRuntimeAvailable(IJeiRuntime runtime) {
        JeiShowcase.runtime = runtime;
        // Technical blocks (cooled magma, the star portal) have no item. Hide anything else of ours that the
        // creative tab leaves out, so the JEI list matches the tab.
        Set<Item> inTab = CAReg.TAB_ORDER.stream().map(s -> s.get().asItem()).collect(Collectors.toSet());
        List<ItemStack> hidden = CAReg.ITEMS.getEntries().stream().map(h -> h.get()).filter(i -> !inTab.contains(i) && i != Items.AIR)
                .map(ItemStack::new).toList();
        if (!hidden.isEmpty()) runtime.getIngredientManager().removeIngredientsAtRuntime(VanillaTypes.ITEM_STACK, hidden);
    }

    @Override
    public void onRuntimeUnavailable() {
        JeiShowcase.runtime = null;
    }
}

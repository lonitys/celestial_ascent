package com.celestialascent.trial;

import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.compat.Emc;
import com.celestialascent.core.CAReg;
import com.celestialascent.core.Content;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.BlockItemStateProperties;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/** The Trial's blocks and items (B2b decisions C, F, G). */
public final class TrialItems {
    private TrialItems() {}

    /** The arena's blocks: breakable (the bosses edit the floor; ArenaEdits refuses unbreakable blocks), never broken by players there (decision D9). */
    private static BlockBehaviour.Properties arena(MapColor color) {
        return BlockBehaviour.Properties.of().mapColor(color).strength(2.0f, 1200f).sound(SoundType.DEEPSLATE_BRICKS);
    }

    /** The arena floor's top (decision A1): natural ground, so the Frost Titan freezes it and the Magma Titan cracks it. */
    public static final DeferredBlock<Block> TRIAL_STONE = Content.block("trial_stone", () -> new Block(arena(MapColor.COLOR_BLUE)));
    public static final DeferredBlock<Block> TRIAL_BRICKS = Content.block("trial_bricks", () -> new Block(arena(MapColor.COLOR_BLUE)));
    public static final DeferredBlock<Block> TRIAL_LAMP = Content.block("trial_lamp", () -> new Block(arena(MapColor.GOLD).lightLevel(s -> 15)));
    /** The arena's way out (decision D14): no piston moves it, as the altar. */
    public static final DeferredBlock<ReturnBeaconBlock> RETURN_BEACON = Content.block("return_beacon",
            () -> new ReturnBeaconBlock(arena(MapColor.COLOR_LIGHT_BLUE).lightLevel(s -> 10).noOcclusion().pushReaction(PushReaction.BLOCK)));
    /** The Trial Altar (decision G): obsidian-like (a diamond pickaxe; no piston moves it: a run is keyed by its position). */
    public static final DeferredBlock<TrialAltarBlock> TRIAL_ALTAR = Content.block("trial_altar",
            () -> new TrialAltarBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BLACK).strength(50f, 1200f)
                    .requiresCorrectToolForDrops().sound(SoundType.STONE).noOcclusion().pushReaction(PushReaction.BLOCK)),
            new Item.Properties().rarity(Rarity.RARE));
    /** The Trial Star (decision F): with a Spark of the First it takes a piece of gear to stage V at the Ascension Altar; a first win per rush and tier pays one. */
    public static final DeferredItem<Item> TRIAL_STAR = Content.item("trial_star", () -> new TrialStar(new Item.Properties().rarity(Rarity.EPIC).fireResistant()));
    /**
     * The rush trophy (decision F): its rush and tier in its block state and its item's block-state component. Blast
     * resistance 1200 and dropped by whatever breaks it (its loot table), no piston moves it, as B2a's trophy.
     */
    public static final DeferredBlock<RushTrophyBlock> RUSH_TROPHY = CAReg.BLOCKS.register("rush_trophy", () -> new RushTrophyBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.STONE).strength(1.5f, 1200f).sound(SoundType.STONE).noOcclusion()
                    .pushReaction(PushReaction.BLOCK)));
    public static final DeferredItem<RushTrophyItem> RUSH_TROPHY_ITEM = CAReg.ITEMS.register("rush_trophy",
            () -> new RushTrophyItem(RUSH_TROPHY.get(), new Item.Properties().stacksTo(1).rarity(Rarity.EPIC).fireResistant())); // once only: lava spares it
    /** The Trial Altar's menu (decision G): its state as extra data. */
    public static final DeferredHolder<MenuType<?>, MenuType<TrialAltarMenu>> MENU =
            CAReg.MENUS.register("trial_altar", () -> IMenuTypeExtension.create(TrialAltarMenu::client));

    static {
        Emc.set(TRIAL_STAR, 500_000_000L); // a reward's fixed value, above the Void Heart's (250,000,000)
        Content.BLOCKS.add(RUSH_TROPHY); // its blockstate, item model and loot table come from datagen like every block's
        CAReg.TAB_ORDER.add(RUSH_TROPHY_ITEM);
        // The creative tab, and JEI with it, show all 20 rush trophies after the plain one (as the splitters): Titans to
        // Great, tiers I to V each.
        List<Supplier<ItemStack>> trophies = new ArrayList<>();
        for (Rush rush : Rush.values()) {
            for (AscensionTier tier : AscensionTier.values()) trophies.add(() -> rushTrophy(rush, tier));
        }
        CAReg.TAB_EXTRAS.put(RUSH_TROPHY_ITEM, List.copyOf(trophies));
    }

    /** The trophy of a rush and tier. */
    public static ItemStack rushTrophy(Rush rush, AscensionTier tier) {
        ItemStack s = new ItemStack(RUSH_TROPHY_ITEM.get());
        s.set(DataComponents.BLOCK_STATE, BlockItemStateProperties.EMPTY.with(RushTrophyBlock.TIER, tier.number).with(RushTrophyBlock.RUSH, rush));
        return s;
    }

    /** Loads the class (its registrations): from the mod's constructor. */
    public static void init() {}

    /** The Trial Star: one tooltip line on what it is for (stage V of a piece of gear). */
    public static final class TrialStar extends Item {
        public TrialStar(Properties props) {
            super(props);
        }

        @Override
        public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> lines, TooltipFlag flag) {
            lines.add(Component.translatable("tooltip.celestialascent.trial_star").withStyle(ChatFormatting.GRAY));
        }
    }
}

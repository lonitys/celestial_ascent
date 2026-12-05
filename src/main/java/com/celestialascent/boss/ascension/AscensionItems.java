package com.celestialascent.boss.ascension;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.difficulty.BossReference;
import com.celestialascent.compat.Emc;
import com.celestialascent.core.CAReg;
import com.celestialascent.core.Content;
import com.mojang.serialization.Codec;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/** The Ascension tiers' items and components (B2a spec §2, Items). */
public final class AscensionItems {
    private AscensionItems() {}

    /** Whose a splitter or a trophy is: the boss's id (its entity type's id). */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<ResourceLocation>> BOSS =
            CAReg.COMPONENTS.registerComponentType("ascension_boss", b -> b.persistent(ResourceLocation.CODEC).networkSynchronized(ResourceLocation.STREAM_CODEC));
    /** A trophy's tier (2 to 5), and the tier selected on an Abyssal Beacon (2 to 5; none: I). */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> TIER =
            CAReg.COMPONENTS.registerComponentType("ascension_tier", b -> b.persistent(Codec.intRange(1, AscensionTier.MAX)).networkSynchronized(ByteBufCodecs.VAR_INT));

    /** The boss cores a seal is made from: the four titan cores, the Colossus Core, the Dormant Star Core, the Void Heart. */
    public static final TagKey<Item> ASCENSION_CORES = TagKey.create(Registries.ITEM,
            ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "ascension_cores"));

    /** What every summon from tier II on costs (one), crafted from a boss core and four gold ingots. */
    public static final DeferredItem<Item> SEAL = Content.item("ascension_seal", () -> new Item(new Item.Properties().rarity(Rarity.RARE)));
    /** Each boss's splitter (its boss in {@link #BOSS}): won from tier II on, spent from tier III on. */
    public static final DeferredItem<SplitterItem> SPLITTER = Content.customItem("ascension_splitter",
            () -> new SplitterItem(new Item.Properties().rarity(Rarity.RARE)));

    static {
        // The creative tab, and JEI with it, show the ten bosses' splitters after the plain one.
        List<Supplier<ItemStack>> variants = new ArrayList<>();
        for (String boss : BossReference.BOSSES) {
            ResourceLocation id = ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, boss);
            variants.add(() -> splitter(id, 1));
        }
        CAReg.TAB_EXTRAS.put(SPLITTER, List.copyOf(variants));
        Emc.set(SPLITTER, 10_000_000); // a dropped item, as the cores (the seal takes its value from its recipe)
    }

    /** Loads the class (its registrations) and the attachment: from the mod's constructor. */
    public static void init() {
        AscensionProgress.TYPE.getClass();
    }

    /** {@code count} splitters of a boss. */
    public static ItemStack splitter(ResourceLocation boss, int count) {
        ItemStack s = new ItemStack(SPLITTER.get(), count);
        s.set(BOSS.get(), boss);
        return s;
    }

    /** Whose a splitter or a trophy is, or null. */
    public static @Nullable ResourceLocation bossOf(ItemStack s) {
        return s.get(BOSS.get());
    }
}

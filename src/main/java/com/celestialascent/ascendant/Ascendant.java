package com.celestialascent.ascendant;

import com.celestialascent.CelestialAscent;
import com.celestialascent.ascendant.finale.RealmSeal;
import com.celestialascent.compat.Emc;
import com.celestialascent.core.CAReg;
import com.celestialascent.core.Content;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

import java.util.List;

/** B3: the First Ascendant, the Zenith Sigil that opens his ascent and the Spark of the First he drops. */
@EventBusSubscriber(modid = CelestialAscent.MODID)
public final class Ascendant {
    private Ascendant() {}

    /** The cost of one ascent (spec §1.1): crafted from the four realms' materials, used up at the start. */
    public static final DeferredItem<Item> ZENITH_SIGIL = Content.item("zenith_sigil", () -> new Item(new Item.Properties().rarity(Rarity.RARE)));
    /** His main drop (spec §3.5): with a Trial Star it takes a piece of gear to stage V at the Ascension Altar (evolution.EvolutionCosts). */
    public static final DeferredItem<Spark> SPARK_OF_THE_FIRST = Content.item("spark_of_the_first",
            () -> new Spark(new Item.Properties().rarity(Rarity.EPIC).fireResistant()));

    public static final DeferredHolder<EntityType<?>, EntityType<FirstAscendant>> FIRST_ASCENDANT = CAReg.ENTITIES.register("first_ascendant",
            () -> EntityType.Builder.of(FirstAscendant::new, MobCategory.MONSTER).sized(0.9f, 3.0f).fireImmune().clientTrackingRange(12)
                    .build("first_ascendant"));
    /** A realm seal of his Last Ascension (spec §2.4): orbits him as he charges; players break it. Never saved, never summoned. */
    public static final DeferredHolder<EntityType<?>, EntityType<RealmSeal>> REALM_SEAL = CAReg.ENTITIES.register("realm_seal",
            () -> EntityType.Builder.<RealmSeal>of(RealmSeal::new, MobCategory.MISC).sized(1.0f, 1.0f).noSave().noSummon().fireImmune()
                    .clientTrackingRange(12).updateInterval(1).build("realm_seal"));

    @SubscribeEvent
    public static void attributes(EntityAttributeCreationEvent e) {
        e.put(FIRST_ASCENDANT.get(), FirstAscendant.attributes().build());
        e.put(REALM_SEAL.get(), RealmSeal.attributes().build());
    }

    /** Loads the registry entries (from the mod's constructor) and sets the Spark's EMC above the Trial Star's (decision F). */
    public static void init() {
        Emc.set(SPARK_OF_THE_FIRST, 600_000_000L);
    }

    /** The Spark of the First: one tooltip line on what it is for. */
    public static final class Spark extends Item {
        public Spark(Properties props) {
            super(props);
        }

        @Override
        public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> lines, TooltipFlag flag) {
            lines.add(Component.translatable("tooltip.celestialascent.spark_of_the_first").withStyle(ChatFormatting.GRAY));
        }
    }
}

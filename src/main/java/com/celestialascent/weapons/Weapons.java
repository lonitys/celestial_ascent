package com.celestialascent.weapons;

import com.celestialascent.CelestialAscent;
import com.celestialascent.abyss.Abyss;
import com.celestialascent.armor.ArmorStages;
import com.celestialascent.armor.SetId;
import com.celestialascent.core.CAReg;
import com.celestialascent.core.Content;
import com.celestialascent.core.station.StationRecipe;
import com.celestialascent.core.station.StationType;
import com.celestialascent.empire.Empire;
import com.celestialascent.evolution.Stages;
import com.celestialascent.stars.Stars;
import com.celestialascent.titans.Element;
import com.celestialascent.titans.Titans;
import com.celestialascent.weapons.ranged.ArrowMotion;
import com.celestialascent.weapons.ranged.CelestialBowItem;
import com.celestialascent.weapons.ranged.CelestialCrossbowItem;
import com.celestialascent.weapons.ranged.Shot;
import com.mojang.serialization.Codec;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Block;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.event.ItemAttributeModifierEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Weapons and tools: a sword, a battleaxe, a multitool, a bow and a crossbow for each of the five tiers. They are forged at
 * the tier's station like the armor (netherite, or a plain bow or crossbow -> titan -> imperial -> stellar -> void ->
 * ascendant, each step costing what that tier's helmet costs) and evolve like it (ArmorStages).
 */
@EventBusSubscriber(modid = CelestialAscent.MODID)
public final class Weapons {
    private Weapons() {}

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, path);
    }

    // ---- tags ------------------------------------------------------------------------------
    /** All 25 weapons and tools (enchantments use it). */
    public static final TagKey<Item> WEAPONS = TagKey.create(Registries.ITEM, id("weapons"));
    /** Items the weapon enchantments (Celestial Bane, Stage Breaker) go on: swords, axes and these weapons. */
    public static final TagKey<Item> WEAPON_ENCHANTABLE = TagKey.create(Registries.ITEM, id("enchantable/celestial_weapon"));
    /** Items Resonance goes on: armor and these weapons. */
    public static final TagKey<Item> RESONANCE_ENCHANTABLE = TagKey.create(Registries.ITEM, id("enchantable/resonance"));
    /** What a multitool mines: everything a pickaxe, an axe or a shovel mines. */
    public static final TagKey<Block> MULTITOOL_MINEABLE = TagKey.create(Registries.BLOCK, id("mineable/multitool"));
    /** Every boss: the mod's, the Ender Dragon and the Wither (Celestial Bane). */
    public static final TagKey<EntityType<?>> BOSSES = TagKey.create(Registries.ENTITY_TYPE, id("bosses"));

    // ---- components ------------------------------------------------------------------------
    /** Multitool 3x3 mining switched on (sneak + right-click in the air). */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Boolean>> AREA_MINING =
            CAReg.COMPONENTS.registerComponentType("area_mining", b -> b.persistent(Codec.BOOL).networkSynchronized(ByteBufCodecs.BOOL));

    // ---- items -----------------------------------------------------------------------------
    private static final Map<SetId, Map<WeaponKind, DeferredItem<Item>>> ITEMS = new EnumMap<>(SetId.class);

    static {
        Map<SetId, Supplier<? extends Item>> after = Map.of(SetId.TITAN, Titans.BOOTS, SetId.IMPERIAL, Empire.BOOTS, SetId.STELLAR, Stars.BOOTS,
                SetId.VOID, Abyss.VOID_BOOTS, SetId.ASCENDANT, Abyss.ASC_BOOTS);
        for (SetId set : SetId.values()) {
            Map<WeaponKind, DeferredItem<Item>> kinds = new EnumMap<>(WeaponKind.class);
            for (WeaponKind kind : WeaponKind.values()) {
                Supplier<Item> make = switch (kind) {
                    case SWORD -> () -> new CelestialSwordItem(set);
                    case BATTLEAXE -> () -> new CelestialBattleaxeItem(set);
                    case MULTITOOL -> () -> new CelestialMultitoolItem(set);
                    case BOW -> () -> new CelestialBowItem(set);
                    case CROSSBOW -> () -> new CelestialCrossbowItem(set);
                };
                // In the creative tab each tier's weapons follow its armor.
                kinds.put(kind, Content.customItemAfter(set.key + "_" + kind.key, make, after.get(set)));
            }
            ITEMS.put(set, kinds);
        }
    }

    public static DeferredItem<Item> get(SetId set, WeaponKind kind) {
        return ITEMS.get(set).get(kind);
    }

    /** All 25 items in tier order (sword, battleaxe, multitool, bow, crossbow per tier). */
    public static List<Item> all() {
        List<Item> out = new ArrayList<>();
        for (SetId set : SetId.values()) for (WeaponKind kind : WeaponKind.values()) out.add(get(set, kind).get());
        return out;
    }

    // ---- station recipes --------------------------------------------------------------------

    @SubscribeEvent
    public static void setup(FMLCommonSetupEvent e) {
        e.enqueueWork(Weapons::recipes);
    }

    private static StationRecipe.Mat mat(ItemLike item, int count) {
        return new StationRecipe.Mat(Ingredient.of(item), count);
    }

    /** A titan core of any element (the titan multitool has no element of its own). */
    public static Ingredient anyCore() {
        return Ingredient.of(Titans.CORES.values().stream().map(c -> (ItemLike) c.get()).toArray(ItemLike[]::new));
    }

    /** The vanilla item each kind starts from: its netherite one, or, as no netherite bow or crossbow exists, the plain one. */
    public static Item base(WeaponKind kind) {
        return switch (kind) {
            case SWORD -> Items.NETHERITE_SWORD;
            case BATTLEAXE -> Items.NETHERITE_AXE;
            case MULTITOOL -> Items.NETHERITE_PICKAXE;
            case BOW -> Items.BOW;
            case CROSSBOW -> Items.CROSSBOW;
        };
    }

    /** What each tier's step costs: the same as that tier's helmet. */
    public static List<StationRecipe.Mat> upgradeMats(SetId set) {
        return switch (set) {
            case TITAN -> List.of(new StationRecipe.Mat(anyCore(), 1), mat(Titans.TITAN_SHARD.get(), 4));
            case IMPERIAL -> List.of(mat(Empire.IMPERIAL_PLATING.get(), 4), mat(Empire.ENDER_GEAR.get(), 2));
            case STELLAR -> List.of(mat(Stars.STAR_CORE.get(), 1), mat(Stars.STARDUST.get(), 16));
            case VOID -> List.of(mat(Abyss.VOID_ESSENCE.get(), 8), mat(Stars.STARDUST.get(), 8));
            case ASCENDANT -> List.of(mat(Abyss.PRIMORDIAL_CORE.get(), 1), mat(Stars.STAR_CORE.get(), 1), mat(Abyss.VOID_ESSENCE.get(), 16));
        };
    }

    public static StationType station(SetId set) {
        return switch (set) {
            case TITAN -> Titans.FORGE;
            case IMPERIAL -> Empire.FORGE;
            case STELLAR -> Stars.SKY_ALTAR_TYPE;
            case VOID -> Abyss.INFUSER;
            case ASCENDANT -> Abyss.ASCENSION;
        };
    }

    public static void recipes() {
        SetId[] sets = SetId.values();
        for (WeaponKind kind : WeaponKind.values()) {
            Item titan = get(SetId.TITAN, kind).get(), base = base(kind);
            if (kind.fights()) {
                for (Element el : Element.values()) {
                    // The vanilla item + core + 4 shards -> infused titan weapon (keeps enchantments and name), like titan armor.
                    Titans.FORGE.add(StationRecipe.of(s -> s.is(base), List.of(mat(Titans.CORES.get(el).get(), 1), mat(Titans.TITAN_SHARD.get(), 4)),
                            s -> infuse(s, titan, el), () -> List.of(new ItemStack(base))));
                    // Re-infuse with another element: core + 2 shards.
                    Element other = Element.values()[(el.ordinal() + 1) % Element.values().length];
                    Titans.FORGE.add(StationRecipe.of(s -> s.is(titan) && CelestialWeapon.element(s) != el,
                            List.of(mat(Titans.CORES.get(el).get(), 1), mat(Titans.TITAN_SHARD.get(), 2)),
                            s -> infuse(s, titan, el), () -> List.of(infuse(new ItemStack(base), titan, other))));
                }
            } else {
                Titans.FORGE.add(StationRecipe.of(s -> s.is(base), upgradeMats(SetId.TITAN), s -> upgrade(s, titan), () -> List.of(new ItemStack(base))));
            }
            for (int i = 1; i < sets.length; i++) {
                Item from = get(sets[i - 1], kind).get(), to = get(sets[i], kind).get();
                station(sets[i]).add(StationRecipe.of(s -> s.is(from), upgradeMats(sets[i]), s -> upgrade(s, to), () -> List.of(new ItemStack(from))));
            }
        }
    }

    /** The vanilla item (or another titan weapon) -> titan weapon of an element: components carry over, repaired. */
    public static ItemStack infuse(ItemStack base, Item result, Element e) {
        ItemStack out = new ItemStack(result.builtInRegistryHolder(), 1, base.getComponentsPatch());
        Stages.repair(out);
        out.set(Titans.ELEMENT.get(), e);
        return out;
    }

    /** Next tier: enchantments and name carry over, repaired, evolution starts over; only titan weapons keep an element. */
    public static ItemStack upgrade(ItemStack base, Item result) {
        ItemStack out = Empire.upgrade(base, result);
        out.remove(Titans.ELEMENT.get());
        return out;
    }

    // ---- stats -------------------------------------------------------------------------------

    /**
     * Evolution stages add damage (evolution.StageValues, per weapon family: II +1, III +2; the multitool gets mining speed
     * instead), Tide adds knockback. Nothing for a bow or crossbow: these are attributes of a melee hit, and replaceModifier
     * would add the damage to an item that has none.
     */
    @SubscribeEvent
    public static void attributes(ItemAttributeModifierEvent e) {
        ItemStack s = e.getItemStack();
        CelestialWeapon w = CelestialWeapon.of(s);
        if (w == null || w.kind().ranged()) return;
        int stage = ArmorStages.stage(s);
        if (stage >= 2 && w.kind().fights()) {
            double total = WeaponTier.of(w.set()).damage(w.kind()) + com.celestialascent.evolution.StageValues.weaponDamage(w.set(), stage);
            e.replaceModifier(Attributes.ATTACK_DAMAGE, new AttributeModifier(Item.BASE_ATTACK_DAMAGE_ID, total - 1, AttributeModifier.Operation.ADD_VALUE),
                    EquipmentSlotGroup.MAINHAND);
        }
        if (CelestialWeapon.element(s) == Element.TIDE) {
            e.addModifier(Attributes.ATTACK_KNOCKBACK, new AttributeModifier(id("tide_knockback"), WeaponAbilities.tideKnockback(Math.max(1, stage)),
                    AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND);
        }
    }

    public static void init() {
        Shot.init();
        ArrowMotion.init();
        // Weapons are made at stations and take their EMC from those recipes (see compat.Emc), so no fixed values here.
    }
}

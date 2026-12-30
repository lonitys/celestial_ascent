package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.abyss.Abyss;
import com.celestialascent.armor.ArmorTiers;
import com.celestialascent.armor.SetId;
import com.celestialascent.compat.jei.PerkPages;
import com.celestialascent.core.station.StationBlockEntity;
import com.celestialascent.core.station.StationRecipe;
import com.celestialascent.core.station.StationType;
import com.celestialascent.empire.Empire;
import com.celestialascent.evolution.EvolutionCosts;
import com.celestialascent.evolution.Stages;
import com.celestialascent.evolution.build.BuildTooltip;
import com.celestialascent.evolution.perk.PerkId;
import com.celestialascent.evolution.perk.PerkKind;
import com.celestialascent.evolution.perk.PerkOption;
import com.celestialascent.evolution.perk.Perks;
import com.celestialascent.evolution.socket.Sockets;
import com.celestialascent.titans.Element;
import com.celestialascent.titans.Titans;
import com.celestialascent.weapons.CelestialWeapon;
import com.celestialascent.weapons.Enchants;
import com.celestialascent.weapons.WeaponKind;
import com.celestialascent.weapons.WeaponTier;
import com.celestialascent.weapons.Weapons;
import com.celestialascent.weapons.ranged.RangedValues;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.GrindstoneMenu;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.EnchantedBookItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ProjectileWeaponItem;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.ChargedProjectiles;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RepairItemRecipe;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * The ten bows and crossbows as items: what their set gives them, that they are no melee weapons, their tags and
 * enchantments, how they are made, infused, upgraded and evolved, and that they shoot as vanilla's do.
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class RangedItemTests {
    private RangedItemTests() {}

    static final String ITEMS = "d1_items";
    static final List<WeaponKind> RANGED = List.of(WeaponKind.BOW, WeaponKind.CROSSBOW);

    static Item item(SetId set, WeaponKind kind) {
        return Weapons.get(set, kind).get();
    }

    /** Every element a weapon of the set can have: the four of a titan one, else none (null). */
    private static Element[] elements(SetId set) {
        return set == SetId.TITAN ? Element.values() : new Element[]{null};
    }

    private static boolean takes(GameTestHelper h, ResourceKey<Enchantment> key, ItemStack s) {
        return h.getLevel().registryAccess().registryOrThrow(Registries.ENCHANTMENT).getHolderOrThrow(key).value().canEnchant(s);
    }

    private static int level(GameTestHelper h, ResourceKey<Enchantment> key, ItemStack s) {
        return s.getEnchantmentLevel(h.getLevel().registryAccess().registryOrThrow(Registries.ENCHANTMENT).getHolderOrThrow(key));
    }

    private static void enchant(GameTestHelper h, ItemStack s, ResourceKey<Enchantment> key, int level) {
        s.enchant(h.getLevel().registryAccess().registryOrThrow(Registries.ENCHANTMENT).getHolderOrThrow(key), level);
    }

    /** Spectral and tipped bolts, as a Multishot crossbow could hold them. */
    private static ChargedProjectiles bolts() {
        return ChargedProjectiles.of(List.of(new ItemStack(Items.SPECTRAL_ARROW), new ItemStack(Items.TIPPED_ARROW), new ItemStack(Items.ARROW)));
    }

    /** The stack worn by 50, named "Whisper", with Unbreaking III and Celestial Bane II, a crossbow loaded too. */
    private static ItemStack kept(GameTestHelper h, ItemStack s) {
        s.setDamageValue(50);
        s.set(DataComponents.CUSTOM_NAME, Component.literal("Whisper"));
        enchant(h, s, Enchantments.UNBREAKING, 3);
        enchant(h, s, Enchants.CELESTIAL_BANE, 2);
        if (s.getItem() instanceof CrossbowItem) s.set(DataComponents.CHARGED_PROJECTILES, bolts());
        return s;
    }

    /** What a station must leave on {@link #kept}: the name, the enchantments and the loaded bolts, on a repaired piece that still wears. */
    private static void checkKept(GameTestHelper h, ItemStack s, String what) {
        h.assertTrue(s.has(DataComponents.CUSTOM_NAME) && s.get(DataComponents.CUSTOM_NAME).getString().equals("Whisper"), what + ": the name");
        CoreTests.eq(h, 3, level(h, Enchantments.UNBREAKING, s), what + ": Unbreaking");
        CoreTests.eq(h, 2, level(h, Enchants.CELESTIAL_BANE, s), what + ": Celestial Bane");
        if (s.getItem() instanceof CrossbowItem) CoreTests.eq(h, bolts(), s.get(DataComponents.CHARGED_PROJECTILES), what + ": the loaded bolts");
        CoreTests.eq(h, 0, s.getDamageValue(), what + ": repaired");
        CoreTests.eq(h, CelestialWeapon.of(s).set() != SetId.ASCENDANT, s.isDamageableItem(), what + ": it wears, an Ascendant one does not");
    }

    /** What a station's recipe for these materials (each slot's first listed one) makes of {@code base}; empty when it refuses them. */
    private static ItemStack made(StationType station, ItemStack base, List<StationRecipe.Mat> mats) {
        return StageFiveTests.resultAt(station, base, mats.stream().map(m -> m.ingredient().getItems()[0].copyWithCount(m.count())).toArray(ItemStack[]::new));
    }

    // ------------------------------------------------------------------ the item

    /**
     * Durability, enchantability, rarity, fire resistance and repair material are the set's; an Ascendant one never breaks.
     * Each is a stack of one that the enchanting table takes (ItemStack.isEnchantable asks for a maximum damage, so an
     * unbreakable one has it too), and wears by one a use below Ascendant.
     */
    @GameTest(template = CoreTests.FLOOR, batch = ITEMS)
    public static void eachHasItsSetsProperties(GameTestHelper h) {
        int[] durability = {2600, 3000, 3600, 4400, 0}, enchantability = {18, 20, 25, 25, 30};
        List<Item> materials = List.of(Titans.TITAN_SHARD.get(), Empire.IMPERIAL_PLATING.get(), com.celestialascent.stars.Stars.STARDUST.get(), Abyss.VOID_ESSENCE.get());
        for (SetId set : SetId.values()) for (WeaponKind kind : RANGED) {
            String what = set.key + "_" + kind.key;
            ItemStack s = new ItemStack(item(set, kind));
            boolean unbreakable = durability[set.ordinal()] == 0;
            h.assertTrue(kind == WeaponKind.BOW ? s.getItem() instanceof BowItem : s.getItem() instanceof CrossbowItem, what + ": vanilla's class");
            h.assertTrue(CelestialWeapon.of(s) != null && CelestialWeapon.of(s).set() == set && CelestialWeapon.of(s).kind() == kind, what + ": its set and kind");
            if (!unbreakable) CoreTests.eq(h, durability[set.ordinal()], s.getMaxDamage(), what + ": durability");
            CoreTests.eq(h, unbreakable, s.has(DataComponents.UNBREAKABLE), what + ": unbreakable");
            s.hurtAndBreak(1, h.getLevel(), null, i -> {});
            CoreTests.eq(h, unbreakable ? 0 : 1, s.getDamageValue(), what + ": wear of one use");
            s = new ItemStack(item(set, kind));
            CoreTests.eq(h, 1, s.getMaxStackSize(), what + ": a stack of one");
            h.assertTrue(s.isEnchantable(), what + ": the enchanting table takes it");
            CoreTests.eq(h, enchantability[set.ordinal()], s.getEnchantmentValue(), what + ": enchantability");
            CoreTests.eq(h, set.rarity, s.getRarity(), what + ": rarity");
            h.assertTrue(s.has(DataComponents.FIRE_RESISTANT), what + ": fire resistant");
            for (int m = 0; m < materials.size(); m++) {
                CoreTests.eq(h, m == set.ordinal(), s.getItem().isValidRepairItem(s, new ItemStack(materials.get(m))), what + " repaired with " + materials.get(m));
            }
            h.assertTrue(new ItemStack(materials.get(0)).is(ArmorTiers.repairTag(SetId.TITAN)), "the repair tags are loaded");
        }
        CoreTests.eq(h, 25, Weapons.all().size(), "five kinds in five sets");
        h.succeed();
    }

    /**
     * A full shot's damage by set and stage, from the sword's at the same stage: 1.45 of it for an arrow, a half up, twice it
     * for a bolt; CelestialWeapon.damage of the item says the same.
     */
    @GameTest(template = CoreTests.FLOOR, batch = ITEMS)
    public static void theDamageTable(GameTestHelper h) {
        Map<SetId, List<Integer>> arrow = Map.of(SetId.TITAN, List.of(13, 15, 16, 17, 19), SetId.IMPERIAL, List.of(15, 16, 17, 20, 23),
                SetId.STELLAR, List.of(16, 17, 19, 22, 23), SetId.VOID, List.of(17, 19, 20, 23, 25), SetId.ASCENDANT, List.of(20, 22, 23, 25, 26));
        Map<SetId, List<Integer>> bolt = Map.of(SetId.TITAN, List.of(18, 20, 22, 24, 26), SetId.IMPERIAL, List.of(20, 22, 24, 28, 32),
                SetId.STELLAR, List.of(22, 24, 26, 30, 32), SetId.VOID, List.of(24, 26, 28, 32, 34), SetId.ASCENDANT, List.of(28, 30, 32, 34, 36));
        for (SetId set : SetId.values()) for (int stage = 1; stage <= 5; stage++) {
            for (WeaponKind kind : RANGED) {
                int want = (kind == WeaponKind.BOW ? arrow : bolt).get(set).get(stage - 1);
                CoreTests.eq(h, want, RangedValues.damage(set, kind, stage), set.key + " " + kind.key + " at stage " + stage);
                CoreTests.eq(h, (float) want, CelestialWeapon.damage(BuildTestKit.at(item(set, kind), stage)), set.key + " " + kind.key + " at stage " + stage + ", the item's");
            }
        }
        CoreTests.eq(h, 1.45f, RangedValues.factor(WeaponKind.BOW), "a bow's factor");
        CoreTests.eq(h, 2f, RangedValues.factor(WeaponKind.CROSSBOW), "a crossbow's factor");
        CoreTests.eq(h, List.of(false, false, false, true, true), java.util.Arrays.stream(WeaponKind.values()).map(WeaponKind::ranged).toList(), "bow and crossbow are ranged");
        h.succeed();
    }

    /**
     * No melee weapon: no attribute of any kind in any slot, at every stage and in every element (Tide's knockback is a melee
     * hit's), so who holds one strikes with the bare hand's 1 damage and 4 hits a second.
     */
    @GameTest(template = CoreTests.FLOOR, batch = ITEMS)
    public static void noneCarriesMeleeDamage(GameTestHelper h) {
        List<String> found = new ArrayList<>();
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 4.5));
        try {
            for (SetId set : SetId.values()) for (WeaponKind kind : RANGED) for (Element el : elements(set)) for (int stage = 1; stage <= 5; stage++) {
                ItemStack s = BuildTestKit.at(item(set, kind), stage);
                if (el != null) s.set(Titans.ELEMENT.get(), el);
                String what = set.key + " " + kind.key + (el == null ? "" : " of " + el.key) + " at stage " + stage;
                for (EquipmentSlot slot : EquipmentSlot.values()) s.forEachModifier(slot, (attr, mod) -> found.add(what + ", " + slot + ": " + mod));
                BuildTestKit.hold(p, s);
                BuildTestKit.apply(p);
                if (p.getAttributeValue(Attributes.ATTACK_DAMAGE) != 1 || p.getAttributeValue(Attributes.ATTACK_SPEED) != 4
                        || p.getAttributeValue(Attributes.ATTACK_KNOCKBACK) != 0) found.add(what + ": its holder strikes harder than a bare hand");
            }
        } finally {
            CoreTests.removePlayers(h, p);
        }
        CoreTests.eq(h, List.of(), found, "attributes of the bows and crossbows");
        h.succeed();
    }

    /**
     * The tags: the mod's weapons, vanilla's bow or crossbow and durability enchantables, the common ones of other mods; no
     * sword and no axe. So each takes its own vanilla enchantments, Unbreaking, Mending and the mod's three for weapons, and
     * none of a sword's or of the other kind's.
     */
    @GameTest(template = CoreTests.FLOOR, batch = ITEMS)
    public static void theirTagsOpenTheRightEnchantments(GameTestHelper h) {
        List<ResourceKey<Enchantment>> bow = List.of(Enchantments.POWER, Enchantments.PUNCH, Enchantments.FLAME, Enchantments.INFINITY),
                crossbow = List.of(Enchantments.QUICK_CHARGE, Enchantments.MULTISHOT, Enchantments.PIERCING),
                both = List.of(Enchantments.UNBREAKING, Enchantments.MENDING, Enchantments.VANISHING_CURSE, Enchants.CELESTIAL_BANE, Enchants.STAGE_BREAKER, Enchants.RESONANCE),
                none = List.of(Enchantments.SHARPNESS, Enchantments.LOOTING, Enchantments.FIRE_ASPECT, Enchantments.EFFICIENCY, Enchantments.PROTECTION, Enchants.STARWARD);
        for (SetId set : SetId.values()) for (WeaponKind kind : RANGED) {
            ItemStack s = new ItemStack(item(set, kind));
            String what = set.key + "_" + kind.key;
            boolean isBow = kind == WeaponKind.BOW;
            h.assertTrue(s.is(Weapons.WEAPONS) && s.is(ItemTags.DURABILITY_ENCHANTABLE) && s.is(Tags.Items.RANGED_WEAPON_TOOLS), what + ": the shared tags");
            h.assertTrue(isBow == s.is(ItemTags.BOW_ENCHANTABLE) && isBow == s.is(Tags.Items.TOOLS_BOW), what + ": the bow tags");
            h.assertTrue(isBow != s.is(ItemTags.CROSSBOW_ENCHANTABLE) && isBow != s.is(Tags.Items.TOOLS_CROSSBOW), what + ": the crossbow tags");
            h.assertFalse(s.is(ItemTags.SWORDS) || s.is(ItemTags.AXES) || s.is(Tags.Items.MELEE_WEAPON_TOOLS), what + ": no melee weapon's tag");
            for (var key : bow) CoreTests.eq(h, isBow, takes(h, key, s), what + " takes " + key.location());
            for (var key : crossbow) CoreTests.eq(h, !isBow, takes(h, key, s), what + " takes " + key.location());
            for (var key : both) CoreTests.eq(h, true, takes(h, key, s), what + " takes " + key.location());
            for (var key : none) CoreTests.eq(h, false, takes(h, key, s), what + " takes " + key.location());
        }
        h.succeed();
    }

    /** Every one has a name in both languages, the German one in its set's scheme. */
    @GameTest(template = CoreTests.FLOOR, batch = ITEMS)
    public static void theirNames(GameTestHelper h) {
        Map<String, String> en = GuideTests.langFile("en_us"), de = GuideTests.langFile("de_de");
        for (SetId set : SetId.values()) {
            String key = "item.celestialascent." + set.key + "_";
            String enSet = en.get(key + "sword").replace("Sword", ""), deSet = de.get(key + "sword").replace("Schwert", "");
            CoreTests.eq(h, enSet + "Bow", en.get(key + "bow"), set.key + " bow, English");
            CoreTests.eq(h, enSet + "Crossbow", en.get(key + "crossbow"), set.key + " crossbow, English");
            CoreTests.eq(h, deSet + "Bogen", de.get(key + "bow"), set.key + " bow, German");
            CoreTests.eq(h, deSet + "Armbrust", de.get(key + "crossbow"), set.key + " crossbow, German");
        }
        h.succeed();
    }

    // ------------------------------------------------------------------ the stations

    /**
     * A plain bow or crossbow becomes the titan one at the Titan Forge, in any of the four elements, for one core and 4
     * shards, and is re-infused for one core and 2 shards; name, enchantments and loaded bolts stay, and the piece is
     * repaired and wears on. Not without the shards, and not with another station's materials.
     */
    @GameTest(template = CoreTests.FLOOR, batch = ITEMS)
    public static void infusedAtTheTitanForge(GameTestHelper h) {
        for (WeaponKind kind : RANGED) for (Element el : Element.values()) {
            String what = kind.key + " of " + el.key;
            ItemStack plain = kept(h, new ItemStack(kind == WeaponKind.BOW ? Items.BOW : Items.CROSSBOW));
            ItemStack core = new ItemStack(Titans.CORES.get(el).get());
            CoreTests.eq(h, true, StageFiveTests.resultAt(Titans.FORGE, plain, core, new ItemStack(Titans.TITAN_SHARD.get(), 3)).isEmpty(), what + ": 3 shards are not enough");
            ItemStack s = StageFiveTests.resultAt(Titans.FORGE, plain, core, new ItemStack(Titans.TITAN_SHARD.get(), 4));
            h.assertTrue(s.is(item(SetId.TITAN, kind)), what + ": the titan one: " + s);
            CoreTests.eq(h, el, CelestialWeapon.element(s), what + ": its element");
            checkKept(h, s, what);
            Element next = Element.values()[(el.ordinal() + 1) % 4];
            s.setDamageValue(50);
            ItemStack again = StageFiveTests.resultAt(Titans.FORGE, s, new ItemStack(Titans.CORES.get(next).get()), new ItemStack(Titans.TITAN_SHARD.get(), 2));
            CoreTests.eq(h, next, CelestialWeapon.element(again), what + ": re-infused");
            checkKept(h, again, what + ", re-infused");
            again.remove(DataComponents.CUSTOM_NAME);
            h.assertTrue(again.getHoverName().getContents() instanceof TranslatableContents t && t.getKey().equals("item.celestialascent.titan_infused"), what + ": named by its element");
        }
        h.succeed();
    }

    /**
     * From set to set at each set's own station for its usual materials: name, enchantments and loaded bolts carry over, the
     * evolution starts over, the element goes.
     */
    @GameTest(template = CoreTests.FLOOR, batch = ITEMS)
    public static void upgradesKeepWhatTheStackCarries(GameTestHelper h) {
        for (WeaponKind kind : RANGED) for (int i = 1; i < SetId.values().length; i++) {
            SetId from = SetId.values()[i - 1], to = SetId.values()[i];
            ItemStack base = kept(h, BuildTestKit.at(item(from, kind), 3));
            base.set(Stages.RESONANCE.get(), 100);
            if (from == SetId.TITAN) base.set(Titans.ELEMENT.get(), Element.STORM);
            ItemStack up = made(Weapons.station(to), base, Weapons.upgradeMats(to));
            String what = to.key + "_" + kind.key;
            h.assertTrue(up.is(item(to, kind)), what + " from the set before: " + up);
            checkKept(h, up, what);
            CoreTests.eq(h, List.of(1, 0), List.of(Stages.stage(up), Stages.resonance(up)), what + ": the evolution starts over");
            h.assertFalse(up.has(Titans.ELEMENT.get()), what + ": no element");
        }
        h.succeed();
    }

    /**
     * Every bow and crossbow (a titan one in each element) evolves from I to V: with full resonance, never before; at its
     * set's station up to IV, at the Ascension Altar to V; what the stack carries stays through all four steps.
     */
    @GameTest(template = CoreTests.FLOOR, batch = ITEMS)
    public static void eachEvolvesToStageFive(GameTestHelper h) {
        for (SetId set : SetId.values()) for (WeaponKind kind : RANGED) for (Element el : elements(set)) {
            ItemStack s = kept(h, new ItemStack(item(set, kind)));
            if (el != null) s.set(Titans.ELEMENT.get(), el);
            for (int stage = 1; stage < 5; stage++) {
                String what = set.key + "_" + kind.key + (el == null ? "" : " of " + el.key) + " to stage " + (stage + 1);
                EvolutionCosts.Step step = EvolutionCosts.step(s);
                h.assertTrue(step != null && step.station() == (stage == 4 ? Abyss.ASCENSION : StageFiveTests.STATION.get(set)), what + ": its station");
                h.assertFalse(step.mats().isEmpty(), what + ": it costs something");
                s.set(Stages.RESONANCE.get(), Stages.required(s) - 1);
                h.assertTrue(made(step.station(), s, step.mats()).isEmpty(), what + ": not before its resonance is full");
                s.set(Stages.RESONANCE.get(), Stages.required(s));
                s.setDamageValue(50);
                s = made(step.station(), s, step.mats());
                CoreTests.eq(h, stage + 1, Stages.stage(s), what);
                h.assertTrue(s.is(item(set, kind)) && CelestialWeapon.element(s) == el, what + ": the same weapon in its element: " + s);
                checkKept(h, s, what);
            }
        }
        h.succeed();
    }

    /**
     * The crafting grid repairs two worn ones at stage I, and refuses one above it, an infused one or one with resonance
     * (BuildGuards.repairable; the grid would lose all of it) and the unbreakable ones; so does the grindstone with one in its
     * bottom slot, and with an infused one on top.
     */
    @GameTest(template = CoreTests.FLOOR, batch = ITEMS)
    public static void craftingRepairOnlyAtStageOne(GameTestHelper h) {
        for (SetId set : SetId.values()) for (WeaponKind kind : RANGED) {
            String what = set.key + "_" + kind.key;
            ItemStack a = worn(new ItemStack(item(set, kind))), b = a.copy();
            CoreTests.eq(h, set != SetId.ASCENDANT, gridRepairs(h, a, b), what + ": two worn ones");
            CoreTests.eq(h, set != SetId.ASCENDANT, !ground(h, a, b).isEmpty(), what + ": two worn ones in the grindstone");
            for (int stage = 2; stage <= 5; stage++) {
                b.set(Stages.STAGE.get(), stage);
                h.assertFalse(gridRepairs(h, a, b), what + " at stage " + stage + ": refused");
            }
            for (int resonance : new int[]{1, 599}) {
                ItemStack resonating = a.copy();
                resonating.set(Stages.RESONANCE.get(), resonance);
                h.assertFalse(gridRepairs(h, a, resonating) || gridRepairs(h, resonating, resonating.copy()), what + " with " + resonance + " resonance: refused");
                h.assertTrue(ground(h, a, resonating).isEmpty(), what + " with " + resonance + " resonance: not the grindstone's bottom piece");
            }
        }
        for (WeaponKind kind : RANGED) for (Element el : Element.values()) {
            String what = kind.key + " of " + el.key;
            ItemStack infused = worn(Weapons.infuse(new ItemStack(kind == WeaponKind.BOW ? Items.BOW : Items.CROSSBOW), item(SetId.TITAN, kind), el));
            h.assertTrue(CelestialWeapon.element(infused) == el && infused.isDamageableItem(), what + ": forged, it wears: " + infused.getComponentsPatch());
            h.assertFalse(gridRepairs(h, infused, infused.copy()), what + ": two forged ones are refused");
            h.assertTrue(ground(h, infused, infused.copy()).isEmpty(), what + ": nor does the grindstone merge them");
            h.assertTrue(ground(h, infused, worn(new ItemStack(item(SetId.TITAN, kind)))).isEmpty(), what + ": nor one on top of a plain one");
        }
        h.succeed();
    }

    /**
     * An anvil uses up its right-hand item, and a bow or crossbow wears, so it takes a second one there: never an evolved one
     * (above stage I, perks, sockets). A stage I one repairs an evolved one on the left; an enchanted book and the set's
     * material work on an evolved one as on any.
     */
    @GameTest(template = CoreTests.FLOOR, batch = ITEMS)
    public static void theAnvilRefusesAnEvolvedRightItem(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 4.5));
        p.giveExperienceLevels(100);
        try {
            for (WeaponKind kind : RANGED) {
                Item item = item(SetId.IMPERIAL, kind);
                ItemStack plain = worn(new ItemStack(item));
                for (int stage = 2; stage <= 5; stage++) {
                    h.assertTrue(forged(p, plain, worn(BuildTestKit.at(item, stage))).isEmpty(), kind.key + " at stage " + stage + " on the right: refused");
                }
                h.assertTrue(forged(p, plain, worn(BuildTestKit.perks(new ItemStack(item), PerkOption.B))).isEmpty(), kind.key + " with a perk on the right: refused");
                h.assertTrue(forged(p, plain, worn(BuildTestKit.sockets(new ItemStack(item), "sun_herald"))).isEmpty(), kind.key + " with a socket on the right: refused");
                ItemStack evolved = worn(BuildTestKit.sockets(BuildTestKit.perks(BuildTestKit.at(item, 4), PerkOption.B), "sun_herald"));
                ItemStack second = forged(p, evolved, plain.copy());
                h.assertTrue(second.is(item) && second.getDamageValue() < evolved.getDamageValue(), kind.key + ": a stage I one repairs an evolved one: " + second);
                ItemStack book = EnchantedBookItem.createForEnchantment(new EnchantmentInstance(
                        h.getLevel().registryAccess().registryOrThrow(Registries.ENCHANTMENT).getHolderOrThrow(Enchantments.UNBREAKING), 3));
                ItemStack read = forged(p, evolved, book);
                h.assertTrue(read.is(item) && read.isEnchanted(), kind.key + ": a book: " + read);
                ItemStack mended = forged(p, evolved, h.getLevel().registryAccess().registryOrThrow(Registries.ITEM).getTag(ArmorTiers.repairTag(SetId.IMPERIAL))
                        .orElseThrow().get(0).value().getDefaultInstance());
                h.assertTrue(mended.is(item) && mended.getDamageValue() < evolved.getDamageValue(), kind.key + ": the set's material: " + mended);
                for (ItemStack s : List.of(second, read, mended)) {
                    h.assertTrue(Stages.stage(s) == 4 && Perks.has(s) && Sockets.has(s), kind.key + ": the left one's build stays: " + s.getComponentsPatch());
                }
            }
        } finally {
            CoreTests.removePlayers(h, p);
        }
        h.succeed();
    }

    private static ItemStack worn(ItemStack s) {
        s.setDamageValue(50);
        return s;
    }

    private static boolean gridRepairs(GameTestHelper h, ItemStack a, ItemStack b) {
        return new RepairItemRecipe(CraftingBookCategory.MISC).matches(CraftingInput.of(2, 1, List.of(a, b)), h.getLevel());
    }

    /** What a grindstone gives for {@code top} and {@code bottom}. */
    private static ItemStack ground(GameTestHelper h, ItemStack top, ItemStack bottom) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        try {
            GrindstoneMenu menu = new GrindstoneMenu(0, p.getInventory());
            menu.getSlot(0).set(top.copy());
            menu.getSlot(1).set(bottom.copy());
            return menu.getSlot(2).getItem();
        } finally {
            CoreTests.removePlayers(h, p);
        }
    }

    /** What an anvil gives {@code p} for {@code left} and {@code right}. */
    private static ItemStack forged(ServerPlayer p, ItemStack left, ItemStack right) {
        AnvilMenu menu = new AnvilMenu(0, p.getInventory());
        menu.getSlot(0).set(left.copy());
        menu.getSlot(1).set(right.copy());
        return menu.getSlot(2).getItem();
    }

    /** The tier's own table is the melee kinds'; a ranged kind's damage is asked of the weapon (CelestialWeapon.damage). */
    @GameTest(template = CoreTests.FLOOR, batch = ITEMS)
    public static void theTiersTableIsForMeleeKinds(GameTestHelper h) {
        for (SetId set : SetId.values()) for (WeaponKind kind : WeaponKind.values()) {
            String what = set.key + "_" + kind.key;
            boolean threw = false;
            try {
                WeaponTier.of(set).damage(kind);
            } catch (IllegalArgumentException e) {
                threw = true;
            }
            CoreTests.eq(h, kind.ranged(), threw, what + ": no answer from the melee table");
            h.assertTrue(CelestialWeapon.damage(new ItemStack(item(set, kind))) > 0, what + ": the weapon answers");
        }
        h.succeed();
    }

    /**
     * A bow and a crossbow evolve as every weapon does: the station's stage-up waits for the pick of the stage it reaches and
     * runs once it is made; a tooltip has a second page from stage II on, a loaded bolt still under the name; JEI's page of
     * the kind lists the weapon of every set. A piece whose kind has no perks would wait for no pick.
     */
    @GameTest(template = CoreTests.FLOOR, batch = ITEMS)
    public static void aBowsStageUpWaitsForItsPick(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 4.5));
        StationBlockEntity be = StationTestKit.station(h, Empire.IMPERIAL_FORGE.get(), new BlockPos(2, 1, 2));
        try {
            for (WeaponKind kind : RANGED) {
                Item item = item(SetId.IMPERIAL, kind);
                PerkKind perks = PerkKind.of(item);
                CoreTests.eq(h, kind == WeaponKind.BOW ? PerkKind.BOW : PerkKind.CROSSBOW, perks, kind.key + "'s perks");
                ItemStack base = EvolutionCosts.sample(item, null, 1);
                List<StationRecipe.Mat> mats = EvolutionCosts.matsFor(base);
                be.items.clearContent();
                be.items.setItem(0, base);
                for (int i = 0; i < mats.size(); i++) be.items.setItem(i + 1, mats.get(i).ingredient().getItems()[0].copyWithCount(mats.get(i).count()));
                StationTestKit.runTicks(h, be, 1);
                CoreTests.eq(h, StationBlockEntity.WAIT_PICK, be.waitReason(), kind.key + ": its stage-up waits for its pick");
                StationTestKit.runTicks(h, be, be.type.processTicks);
                h.assertTrue(be.items.getItem(be.outputSlot()).isEmpty(), kind.key + ": and does not run");
                Perks.set(base, 2, PerkOption.B);
                StationTestKit.runTicks(h, be, 1);
                CoreTests.eq(h, StationBlockEntity.WAIT_NONE, be.waitReason(), kind.key + ": picked, it waits no more");
                StationTestKit.runTicks(h, be, be.type.processTicks);
                ItemStack out = be.items.getItem(be.outputSlot());
                h.assertTrue(out.is(item) && Stages.stage(out) == 2, kind.key + " evolved at the station: " + out);
                CoreTests.eq(h, List.of(PerkId.of(perks, 2, PerkOption.B)), Perks.reachedPerks(out), kind.key + ": with the perk picked");
                for (int stage = 1; stage <= 5; stage++) {
                    ItemStack s = BuildTestKit.at(item, stage);
                    if (kind == WeaponKind.CROSSBOW) s.set(DataComponents.CHARGED_PROJECTILES, bolts());
                    CoreTests.eq(h, stage > 1, BuildTooltip.paged(s), kind.key + " at stage " + stage + ": a second page");
                    List<Component> lines = s.getTooltipLines(Item.TooltipContext.of(h.getLevel()), p, TooltipFlag.NORMAL);
                    h.assertTrue(lines.size() > 3, kind.key + " at stage " + stage + ": its tooltip: " + lines);
                    if (kind == WeaponKind.CROSSBOW) h.assertTrue(lines.get(1).getContents() instanceof TranslatableContents t
                            && t.getKey().equals("item.minecraft.crossbow.projectile"), "the loaded bolt under the name: " + lines.get(1));
                }
            }
            for (PerkKind kind : PerkKind.values()) {
                WeaponKind ranged = kind == PerkKind.BOW ? WeaponKind.BOW : kind == PerkKind.CROSSBOW ? WeaponKind.CROSSBOW : null;
                Set<Item> of = new HashSet<>();
                if (ranged != null) for (SetId set : SetId.values()) of.add(item(set, ranged));
                CoreTests.eq(h, of, PerkPages.items(kind).stream().filter(i -> i instanceof ProjectileWeaponItem).collect(Collectors.toSet()), "the bows on the JEI page of " + kind);
            }
            for (PerkOption picked : PerkOption.values()) {
                h.assertFalse(StationBlockEntity.waitsForPick(null, picked), "a kind without perks waits for no pick: " + picked);
                CoreTests.eq(h, picked == PerkOption.NONE, StationBlockEntity.waitsForPick(PerkKind.BOW, picked), "a bow's: " + picked);
            }
        } finally {
            be.items.clearContent();
            CoreTests.removePlayers(h, p);
        }
        h.succeed();
    }

    // ------------------------------------------------------------------ shooting

    /** One shot of {@code s} from the main hand after {@code held} ticks: the arrows it sent, taken out of the world again. */
    private static List<AbstractArrow> shoot(GameTestHelper h, ServerPlayer p, ItemStack s, int held) {
        BuildTestKit.hold(p, s);
        h.assertTrue(s.use(h.getLevel(), p, InteractionHand.MAIN_HAND).getResult().consumesAction() && p.isUsingItem(), s + ": the right-click draws or loads");
        s.releaseUsing(h.getLevel(), p, s.getUseDuration(p) - held);
        p.stopUsingItem();
        if (s.getItem() instanceof CrossbowItem) {
            h.assertTrue(CrossbowItem.isCharged(s), s + ": loaded");
            ShotTestKit.forget(p);
            s.use(h.getLevel(), p, InteractionHand.MAIN_HAND);
            h.assertFalse(CrossbowItem.isCharged(s) || p.isUsingItem(), s + ": the next right-click shoots");
        }
        List<AbstractArrow> arrows = h.getLevel().getEntitiesOfClass(AbstractArrow.class, p.getBoundingBox().inflate(6), a -> a.getOwner() == p);
        arrows.forEach(AbstractArrow::discard);
        return arrows;
    }

    /**
     * Each shoots as vanilla's: the same speed, full or half drawn, the same crit flag, base damage and pickup, one arrow and
     * one use a shot, nothing else left on the weapon; the arrow remembers the weapon it came from.
     */
    @GameTest(template = CoreTests.FLOOR, batch = ITEMS)
    public static void eachShootsAsVanillas(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(7.5, 2, 7.5));
        try {
            p.moveTo(p.getX(), p.getY(), p.getZ(), 0, -30);
            for (WeaponKind kind : RANGED) {
                for (int held : kind == WeaponKind.BOW ? List.of(20, 10) : List.of(30)) {
                    List<ItemStack> all = new ArrayList<>(List.of(new ItemStack(kind == WeaponKind.BOW ? Items.BOW : Items.CROSSBOW)));
                    for (SetId set : SetId.values()) all.add(new ItemStack(item(set, kind)));
                    List<Object> vanilla = null;
                    double speed = 0;
                    for (ItemStack s : all) {
                        p.getInventory().clearContent();
                        ItemStack ammo = new ItemStack(Items.ARROW, 5);
                        p.getInventory().setItem(9, ammo);
                        List<AbstractArrow> arrows = shoot(h, p, s, held);
                        String what = s + " after " + held + " ticks";
                        CoreTests.eq(h, 1, arrows.size(), what + ": one arrow");
                        AbstractArrow a = arrows.get(0);
                        List<Object> shot = List.of(a.isCritArrow(), a.getBaseDamage(), a.pickup, a.getPierceLevel(), p.getInventory().getItem(9).getCount());
                        if (vanilla == null) {
                            vanilla = shot;
                            speed = a.getDeltaMovement().length();
                            GearScoreTests.near(h, kind == WeaponKind.BOW ? 3 * BowItem.getPowerForTime(held) : 3.15, speed, 0.15, what + ": its speed");
                        }
                        CoreTests.eq(h, vanilla, shot, what + ": crit, base damage, pickup, pierce, arrows left");
                        GearScoreTests.near(h, speed, a.getDeltaMovement().length(), 0.2, what + ": vanilla's speed");
                        h.assertTrue(a.getWeaponItem() != null && a.getWeaponItem().is(s.getItem()), what + ": the arrow knows its weapon");
                        CoreTests.eq(h, s.isDamageableItem() ? 1 : 0, s.getDamageValue(), what + ": one use");
                        s.setDamageValue(0);
                        h.assertTrue(ItemStack.matches(s, new ItemStack(s.getItem())), what + ": but for its wear as a new one: " + s.getComponentsPatch());
                    }
                }
            }
        } finally {
            CoreTests.removePlayers(h, p);
        }
        h.succeed();
    }

    /** The right-click is the bow's alone: with a target in the Ender Strike's reach the Imperial and the Ascendant one draw, and carry nobody anywhere. */
    @GameTest(template = CoreTests.FLOOR, batch = ITEMS)
    public static void theRightClickNeverDashes(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(7.5, 1, 4.5));
        Husk husk = h.spawnWithNoFreeWill(EntityType.HUSK, new Vec3(7.5, 1, 8.5));
        try {
            p.moveTo(p.getX(), p.getY(), p.getZ(), 0, 0); // facing +z
            CoreTests.eq(h, husk, com.celestialascent.weapons.WeaponAbilities.lookTarget(p, 6), "the husk stands in the strike's reach");
            Vec3 at = p.position();
            for (SetId set : List.of(SetId.IMPERIAL, SetId.ASCENDANT)) for (WeaponKind kind : RANGED) {
                ItemStack s = new ItemStack(item(set, kind));
                p.getInventory().clearContent();
                p.getInventory().setItem(9, new ItemStack(Items.ARROW, 5));
                BuildTestKit.hold(p, s);
                s.use(h.getLevel(), p, InteractionHand.MAIN_HAND);
                h.assertTrue(p.isUsingItem() && p.position().equals(at), set.key + " " + kind.key + ": draws where the player stands");
                h.assertFalse(p.getCooldowns().isOnCooldown(s.getItem()), set.key + " " + kind.key + ": no cooldown");
                p.stopUsingItem();
            }
            CoreTests.eq(h, 20f, husk.getHealth(), "the husk is unhurt");
        } finally {
            CoreTests.removePlayers(h, p);
        }
        h.succeed();
    }

    /**
     * The crossbow takes arrows alone: with a firework rocket in either hand and no arrow it loads nothing, and with an arrow
     * in the inventory it loads that, where vanilla's takes the rocket first.
     */
    @GameTest(template = CoreTests.FLOOR, batch = ITEMS)
    public static void theCrossbowRefusesARocket(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(7.5, 2, 7.5));
        ItemStack rocket = new ItemStack(Items.FIREWORK_ROCKET, 3);
        try {
            for (SetId set : SetId.values()) {
                ItemStack s = new ItemStack(item(set, WeaponKind.CROSSBOW));
                CrossbowItem crossbow = (CrossbowItem) s.getItem();
                CoreTests.eq(h, ProjectileWeaponItem.ARROW_ONLY, crossbow.getSupportedHeldProjectiles(), set.key + ": from a hand");
                CoreTests.eq(h, ProjectileWeaponItem.ARROW_ONLY, crossbow.getAllSupportedProjectiles(), set.key + ": from the inventory");
                p.getInventory().clearContent();
                p.setItemInHand(InteractionHand.OFF_HAND, rocket.copy());
                BuildTestKit.hold(p, s);
                h.assertFalse(s.use(h.getLevel(), p, InteractionHand.MAIN_HAND).getResult().consumesAction() || p.isUsingItem(), set.key + ": a rocket is no ammunition");
                p.getInventory().setItem(9, new ItemStack(Items.ARROW, 2));
                CoreTests.eq(h, 1, shoot(h, p, s, 30).size(), set.key + ": it shoots the arrow");
                CoreTests.eq(h, 3, p.getOffhandItem().getCount(), set.key + ": the rockets stay");
            }
            h.assertTrue(h.getLevel().getEntitiesOfClass(FireworkRocketEntity.class, p.getBoundingBox().inflate(6)).isEmpty(), "no rocket flew");
        } finally {
            CoreTests.removePlayers(h, p);
        }
        h.succeed();
    }
}

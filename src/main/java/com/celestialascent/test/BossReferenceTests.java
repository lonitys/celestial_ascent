package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.armor.ArmorSets;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.difficulty.BossReference;
import com.celestialascent.boss.difficulty.GearScore;
import com.celestialascent.titans.Element;
import com.celestialascent.titans.Titans;
import com.celestialascent.weapons.BossCounters;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.enchantment.Enchantments;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** The reference gear table (B1 spec §2) against the real items: it fails when an item's stats drift from its row. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class BossReferenceTests {
    private BossReferenceTests() {}

    static CelestialBoss create(GameTestHelper h, String boss) {
        return (CelestialBoss) BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, boss))
                .create(h.getLevel());
    }

    private static void check(List<String> problems, String what, double row, double computed) {
        if (!(Math.abs(row - computed) <= 1e-3)) problems.add(what + ": row " + row + ", items " + computed); // NaN drifts too
    }

    /**
     * Each row's numbers, computed from its items on a player (the computed value is the truth when they differ), and a
     * player in exactly the row's gear scores 1.0 against it: offense, and defense against the row's typical hit.
     */
    @GameTest(template = CoreTests.FLOOR, batch = GearScoreTests.ITEMS)
    public static void referenceRowsMatchTheRealItems(GameTestHelper h) {
        List<String> problems = new ArrayList<>();
        for (BossReference.Row row : BossReference.ROWS) {
            ServerPlayer p = h.makeMockServerPlayerInLevel();
            BenchGear.equip(p, row);
            CelestialBoss boss = create(h, row.boss());
            check(problems, row.boss() + " offense", row.offense(), GearScore.offense(p, boss));
            check(problems, row.boss() + " armor", row.armorPoints(), GearScore.armor(p));
            check(problems, row.boss() + " toughness", row.toughness(), GearScore.toughness(p));
            check(problems, row.boss() + " protection", row.protectionPoints(), GearScore.protection(p, boss));
            check(problems, row.boss() + " health", row.maxHealth(), GearScore.maxHealth(p));
            double hit = row.typicalHit();
            check(problems, row.boss() + " defense ratio", 1, GearScore.defense(p, boss, hit) / GearScore.referenceDefense(row, hit));
            h.getLevel().getServer().getPlayerList().remove(p);
        }
        CoreTests.eq(h, List.of(), problems, "reference rows that drifted from their items");
        h.succeed();
    }

    /** One row per boss in ladder order; every item and boss it names exists; an element only on titan items. */
    @GameTest(template = CoreTests.FLOOR, batch = GearScoreTests.ITEMS)
    public static void referenceCoversTheTenBosses(GameTestHelper h) {
        CoreTests.eq(h, List.of("frost_titan", "tide_titan", "storm_titan", "magma_titan", "sentinel_construct", "ender_colossus",
                "astral_seraph", "nebula_leviathan", "sun_herald", "void_sovereign"), BossReference.BOSSES, "the ladder");
        CoreTests.eq(h, BossReference.BOSSES, BossReference.ROWS.stream().map(BossReference.Row::boss).toList(), "one row each, in order");
        for (BossReference.Row row : BossReference.ROWS) {
            h.assertTrue(BuiltInRegistries.ENTITY_TYPE.containsKey(ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, row.boss())),
                    "a boss " + row.boss());
            for (BossReference.Gear g : gearOf(row)) {
                h.assertTrue(BuiltInRegistries.ITEM.containsKey(ResourceLocation.parse(g.id())), "an item " + g.id());
                if (g.element() == null) continue;
                h.assertTrue(Arrays.stream(Element.values()).anyMatch(e -> e.key.equals(g.element())), "an element " + g.element());
                h.assertTrue(g.id().startsWith("celestialascent:titan_"), "only titan items carry an element: " + g.id());
            }
            CoreTests.eq(h, 4, row.armor().size(), row.boss() + " wears four pieces");
            h.assertTrue(row.typicalHit() > 0 && row.targetTicks() > 0, row.boss() + " has a typical hit and a target length");
        }
        h.assertTrue(BossReference.row("no_such_boss") == null, "no row for an unknown boss");
        h.succeed();
    }

    /** A row's weapons and armor. */
    private static List<BossReference.Gear> gearOf(BossReference.Row row) {
        List<BossReference.Gear> out = new ArrayList<>(row.weapons());
        out.addAll(row.armor());
        return out;
    }

    /**
     * No reference item carries an element its row's boss is weak to or resists (BossCounters), so the fight bench
     * measures neutral fights; the Empire's Titan kit carries one on every item, so the bench sees its abilities.
     */
    @GameTest(template = CoreTests.FLOOR, batch = TuningTests.PURE)
    public static void referenceElementsAreNeutral(GameTestHelper h) {
        List<String> problems = new ArrayList<>();
        for (BossReference.Row row : BossReference.ROWS) {
            BossCounters.Counter counter = BossCounters.COUNTERS.get(row.boss());
            h.assertTrue(counter != null, row.boss() + " has weaknesses and resistances");
            for (BossReference.Gear g : gearOf(row)) {
                if (g.element() == null) continue;
                Element e = Arrays.stream(Element.values()).filter(x -> x.key.equals(g.element())).findFirst().orElse(null);
                if (e == null) problems.add(row.boss() + ": " + g.id() + " names no element: " + g.element());
                else if (counter.weakElements().contains(e)) problems.add(row.boss() + " is weak to " + g.id() + " (" + e.key + ")");
                else if (counter.resists().contains(e)) problems.add(row.boss() + " resists " + g.id() + " (" + e.key + ")");
            }
        }
        CoreTests.eq(h, List.of(), problems, "reference items on a weakness or resistance");
        for (String boss : List.of("sentinel_construct", "ender_colossus")) {
            h.assertTrue(gearOf(BossReference.row(boss)).stream().allMatch(g -> g.element() != null), boss + ": every Titan item infused");
        }
        h.succeed();
    }

    private static BossReference.Gear gear(String id, String element) {
        return new BossReference.Gear(id, element);
    }

    /** A row of one celestial tier's sword and full armor set (Protection IV, the given Sharpness), its numbers left at 0. */
    private static BossReference.Row setRow(String set, int sharpness) {
        List<BossReference.Gear> armor = new ArrayList<>();
        for (String piece : List.of("helmet", "chestplate", "leggings", "boots")) armor.add(gear("celestialascent:" + set + "_" + piece, null));
        return new BossReference.Row("void_sovereign", List.of(gear("celestialascent:" + set + "_sword", null)), sharpness, armor, 4,
                0, 0, 0, 0, 0, 12.0, 1);
    }

    /** Whether the player's attribute carries the modifier of this id (a set bonus: ArmorSets.bonus's "set_<set>_<name>"). */
    private static boolean has(ServerPlayer p, Holder<Attribute> attr, String id) {
        return p.getAttribute(attr).getModifier(ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, id)) != null;
    }

    private static boolean ascendantBonuses(ServerPlayer p) {
        return has(p, Attributes.MAX_HEALTH, "set_ascendant_health") && has(p, Attributes.ATTACK_DAMAGE, "set_ascendant_damage")
                && has(p, Attributes.ATTACK_SPEED, "set_ascendant_attack_speed");
    }

    /**
     * Full armor set bonuses come from the gear and count (B1 spec §2): BenchGear applies them through ArmorSets with its
     * ids, as a real player's tick does, so the score of a row in a full set includes them; the next equip without the
     * set takes them off. Void: +4 health. Ascendant: +20 health, +6 attack damage, +25 % attack speed (1.6 x 1.25 = 2,
     * exactly the 2 hits a second that count). Armor caps at 30 and toughness at 20 (the attributes' ranges).
     */
    @GameTest(template = CoreTests.FLOOR, batch = GearScoreTests.ITEMS)
    public static void fullSetBonusesCount(GameTestHelper h) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        CelestialBoss boss = create(h, "void_sovereign");
        BenchGear.equip(p, setRow("void", 5));
        h.assertTrue(has(p, Attributes.MAX_HEALTH, "set_void_health"), "the Void set's health bonus, by ArmorSets' id");
        GearScoreTests.near(h, 24, p.getAttributeValue(Attributes.MAX_HEALTH), 1e-9, "Void: the bonus is on the attribute");
        GearScoreTests.near(h, 24, GearScore.maxHealth(p), 1e-9, "Void: 20 + 4");
        GearScoreTests.near(h, 24, GearScore.offense(p, boss), 1e-3, "Void sword with Sharpness V: (12 + 3) x 1.6");
        GearScoreTests.near(h, 30, GearScore.armor(p), 1e-9, "Void armor: 5 + 9 + 11 + 5");
        GearScoreTests.near(h, 20, GearScore.toughness(p), 1e-9, "Void toughness: 4 x 7 = 28, capped at 20");
        GearScoreTests.near(h, GearScore.effectiveHealth(24, 30, 20, 16, 12), GearScore.defense(p, boss, 12), 1e-9,
                "Void defense with the bonus health");

        BenchGear.equip(p, setRow("ascendant", 5));
        h.assertFalse(has(p, Attributes.MAX_HEALTH, "set_void_health"), "the Void bonus is off with another set");
        h.assertTrue(ascendantBonuses(p), "the Ascendant set's bonuses, by ArmorSets' ids");
        GearScoreTests.near(h, 40, GearScore.maxHealth(p), 1e-9, "Ascendant: 20 + 20");
        GearScoreTests.near(h, 46, GearScore.offense(p, boss), 1e-3, "Ascendant sword: (14 + 6 + 3) x (1.6 x 1.25 = 2)");
        GearScoreTests.near(h, 30, GearScore.armor(p), 1e-9, "Ascendant armor: 6 + 9 + 12 + 6 = 33, capped at 30");
        GearScoreTests.near(h, 20, GearScore.toughness(p), 1e-9, "Ascendant toughness: 4 x 10 = 40, capped at 20");

        // Three pieces are no set: swapping the boots for Stellar ones takes the bonuses off.
        p.setItemSlot(EquipmentSlot.FEET, BenchGear.enchanted(h.getLevel(), "celestialascent:stellar_boots", Enchantments.PROTECTION, 4));
        BenchGear.applyEquipment(p);
        h.assertFalse(has(p, Attributes.MAX_HEALTH, "set_ascendant_health") || has(p, Attributes.ATTACK_DAMAGE, "set_ascendant_damage")
                || has(p, Attributes.ATTACK_SPEED, "set_ascendant_attack_speed"), "no set, no bonus");
        GearScoreTests.near(h, 20, GearScore.maxHealth(p), 1e-9, "no set: 20");
        GearScoreTests.near(h, 27.2, GearScore.offense(p, boss), 1e-3, "no set: (14 + 3) x 1.6");

        // A reference row: the Stellar set has no bonus the score counts.
        BenchGear.equip(p, BossReference.row("void_sovereign"));
        GearScoreTests.near(h, 20, GearScore.maxHealth(p), 1e-9, "Stellar: 20");
        h.getLevel().getServer().getPlayerList().remove(p);
        h.succeed();
    }

    /**
     * Tiers mix within a row, as the in-region upgrades make them: a Frost Titan sword beside the netherite axe, a Tide
     * Titan chestplate among netherite pieces. Each item carries its own element, the score reads each piece's own stats,
     * and three netherite pieces with a titan one are no set.
     */
    @GameTest(template = CoreTests.FLOOR, batch = GearScoreTests.ITEMS)
    public static void mixedTiersAreEquipped(GameTestHelper h) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        CelestialBoss boss = create(h, "magma_titan");
        BossReference.Row row = new BossReference.Row("magma_titan",
                List.of(gear("celestialascent:titan_sword", "frost"), gear("minecraft:netherite_axe", null)), 4,
                List.of(gear("minecraft:netherite_helmet", null), gear("celestialascent:titan_chestplate", "tide"),
                        gear("minecraft:netherite_leggings", null), gear("minecraft:netherite_boots", null)), 4,
                0, 0, 0, 0, 0, 13.0, 1);
        BenchGear.equip(p, row);
        CoreTests.eq(h, Element.FROST, p.getInventory().getItem(0).get(Titans.ELEMENT.get()), "the sword's element");
        CoreTests.eq(h, null, p.getInventory().getItem(1).get(Titans.ELEMENT.get()), "the netherite axe has none");
        CoreTests.eq(h, Element.TIDE, p.getItemBySlot(EquipmentSlot.CHEST).get(Titans.ELEMENT.get()), "the chestplate's element");
        CoreTests.eq(h, null, ArmorSets.fullSet(p), "no full set");
        GearScoreTests.near(h, 18.4, GearScore.offense(p, boss), 1e-3, "the Titan sword with Sharpness IV: (9 + 2.5) x 1.6");
        GearScoreTests.near(h, 21, GearScore.armor(p), 1e-9, "3 + 9 + 6 + 3");
        GearScoreTests.near(h, 13, GearScore.toughness(p), 1e-9, "3 + 4 + 3 + 3");
        GearScoreTests.near(h, 16, GearScore.protection(p, boss), 1e-9, "Protection IV on all four");
        GearScoreTests.near(h, 20, GearScore.maxHealth(p), 1e-9, "no set bonus");
        h.getLevel().getServer().getPlayerList().remove(p);
        h.succeed();
    }
}

package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.difficulty.BossReference;
import com.celestialascent.boss.difficulty.GearScore;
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

    /** One row per boss in ladder order; every item and boss it names exists. */
    @GameTest(template = CoreTests.FLOOR, batch = GearScoreTests.ITEMS)
    public static void referenceCoversTheTenBosses(GameTestHelper h) {
        CoreTests.eq(h, List.of("frost_titan", "tide_titan", "storm_titan", "magma_titan", "sentinel_construct", "ender_colossus",
                "astral_seraph", "nebula_leviathan", "sun_herald", "void_sovereign"), BossReference.BOSSES, "the ladder");
        CoreTests.eq(h, BossReference.BOSSES, BossReference.ROWS.stream().map(BossReference.Row::boss).toList(), "one row each, in order");
        for (BossReference.Row row : BossReference.ROWS) {
            h.assertTrue(BuiltInRegistries.ENTITY_TYPE.containsKey(ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, row.boss())),
                    "a boss " + row.boss());
            for (String id : row.weapons()) h.assertTrue(BuiltInRegistries.ITEM.containsKey(ResourceLocation.parse(id)), "an item " + id);
            for (String id : row.armor()) h.assertTrue(BuiltInRegistries.ITEM.containsKey(ResourceLocation.parse(id)), "an item " + id);
            h.assertTrue(row.typicalHit() > 0 && row.targetTicks() > 0, row.boss() + " has a typical hit and a target length");
        }
        h.assertTrue(BossReference.row("no_such_boss") == null, "no row for an unknown boss");
        h.succeed();
    }

    /** A row of one celestial tier's sword and full armor set (Protection IV, the given Sharpness), its numbers left at 0. */
    private static BossReference.Row setRow(String set, int sharpness) {
        List<String> armor = new ArrayList<>();
        for (String piece : List.of("helmet", "chestplate", "leggings", "boots")) armor.add("celestialascent:" + set + "_" + piece);
        return new BossReference.Row("void_sovereign", List.of("celestialascent:" + set + "_sword"), null, sharpness, armor, 4,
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
}

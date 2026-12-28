package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.armor.SetId;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.difficulty.BossReference;
import com.celestialascent.empire.Empire;
import com.celestialascent.evolution.build.Attr;
import com.celestialascent.evolution.build.Parts;
import com.celestialascent.evolution.build.Shown;
import com.celestialascent.evolution.perk.PerkId;
import com.celestialascent.evolution.perk.PerkKind;
import com.celestialascent.evolution.perk.PerkOption;
import com.celestialascent.evolution.perk.Perks;
import com.celestialascent.evolution.socket.PowerId;
import com.celestialascent.titans.Titans;
import com.celestialascent.weapons.WeaponKind;
import com.celestialascent.weapons.Weapons;
import net.minecraft.core.Holder;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL;
import static net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE;

/**
 * The builds' table (spec §3.2, §4.2; decisions B.7–B.9, E, F): two perks a stage and kind, the 22 powers in ladder order,
 * the declared modifiers, a piece's chosen perks; and every name and text in both languages, the names within 90 px, the
 * texts showing their numbers in their language's style.
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class BuildTableTests {
    private BuildTableTests() {}

    static final String TABLE = "c2_table";

    /**
     * Spec §3.2: each of the nine kinds has an A and a B perk at each stage II to V (72 in all, with lower-case keys and
     * their name and text keys); §4.2: each ladder boss an armour and a weapon power, in BossReference.BOSSES order. Only
     * the eight unconditional perks declare an item modifier, only the Colossus weapon power one, only the Storm, Void and
     * First Ascendant armour powers player modifiers (answer Q1), each with its attribute, name, operation and amount, and
     * no owner with one name twice. A kind's eight in stage order, A before B. A piece's chosen perks read by stage.
     */
    @GameTest(template = CoreTests.FLOOR, batch = TABLE)
    public static void everyKindHasTwoPerksAtEveryStage(GameTestHelper h) {
        CoreTests.eq(h, 72, PerkId.values().length, "72 perks");
        Set<String> keys = new HashSet<>();
        for (PerkKind kind : PerkKind.values()) {
            CoreTests.eq(h, 8, PerkId.of(kind).size(), kind + ": 8 perks");
            for (int stage = 2; stage <= 5; stage++) {
                for (PerkOption o : List.of(PerkOption.A, PerkOption.B)) {
                    PerkId id = PerkId.of(kind, stage, o);
                    h.assertTrue(id != null && id.kind == kind && id.stage == stage && id.option == o, kind + " " + stage + " " + o);
                    CoreTests.eq(h, PerkId.of(kind, stage, o.other()), id.other(), id + ": its stage's other option");
                }
            }
            h.assertTrue(PerkId.of(kind, 1, PerkOption.A) == null && PerkId.of(kind, 6, PerkOption.B) == null
                    && PerkId.of(kind, 2, PerkOption.NONE) == null, kind + ": no perk outside II to V, none for NONE");
            CoreTests.eq(h, kind.name().toLowerCase(Locale.ROOT), kind.key(), kind + "'s key");
            CoreTests.eq(h, kind.ordinal() < 4, kind.worn(), kind + " worn");
            List<PerkId> ofKind = PerkId.of(kind);
            for (int i = 0; i < ofKind.size(); i++) {
                CoreTests.eq(h, PerkId.of(kind, Perks.FIRST_STAGE + i / 2, i % 2 == 0 ? PerkOption.A : PerkOption.B), ofKind.get(i),
                        kind + "'s perk " + i + ": stage order, A before B");
            }
        }
        for (PerkId id : PerkId.values()) {
            h.assertTrue(keys.add(id.key()), "one key each: " + id);
            CoreTests.eq(h, id.name().toLowerCase(Locale.ROOT), id.key(), id + "'s key");
            CoreTests.eq(h, "perk.celestialascent." + id.key(), id.nameKey(), id + "'s name key");
            CoreTests.eq(h, id.nameKey() + ".desc", id.descKey(), id + "'s text key");
        }
        CoreTests.eq(h, PerkKind.HELMET, PerkKind.of(Empire.HELMET.get()), "an Imperial helmet");
        CoreTests.eq(h, PerkKind.BOOTS, PerkKind.of(Titans.BOOTS.get()), "Titan boots");
        CoreTests.eq(h, PerkKind.BATTLEAXE, PerkKind.of(Weapons.get(SetId.STELLAR, WeaponKind.BATTLEAXE).get()), "a Stellar battleaxe");
        CoreTests.eq(h, PerkKind.MULTITOOL, PerkKind.of(Weapons.get(SetId.TITAN, WeaponKind.MULTITOOL).get()), "a Titan multitool");
        CoreTests.eq(h, PerkKind.BOW, PerkKind.of(Weapons.get(SetId.VOID, WeaponKind.BOW).get()), "a Void bow");
        CoreTests.eq(h, PerkKind.CROSSBOW, PerkKind.of(Weapons.get(SetId.ASCENDANT, WeaponKind.CROSSBOW).get()), "an Ascendant crossbow");
        h.assertTrue(PerkKind.of(Items.DIAMOND_SWORD) == null && PerkKind.of(Items.BOW) == null && PerkKind.of(ItemStack.EMPTY) == null, "vanilla gear has no perks");
        CoreTests.eq(h, EquipmentSlot.FEET, PerkKind.BOOTS.slot(), "boots on the feet");
        CoreTests.eq(h, EquipmentSlot.MAINHAND, PerkKind.SWORD.slot(), "a sword in the main hand");
        Set<PerkId> items = EnumSet.noneOf(PerkId.class);
        for (PerkId id : PerkId.values()) if (id.itemModifier() != null) items.add(id);
        CoreTests.eq(h, EnumSet.of(PerkId.PADDING, PerkId.UNBENDING, PerkId.LIGHT_FOOT, PerkId.SPRING, PerkId.SURE_FOOTING, PerkId.FLOW,
                PerkId.EFFICIENCY, PerkId.LONG_REACH), items, "the eight unconditional item modifiers");
        pin(h, "Padding", PerkId.PADDING.itemModifier(), Attributes.MAX_HEALTH, "health", ADD_VALUE, 2);
        pin(h, "Unbending", PerkId.UNBENDING.itemModifier(), Attributes.MAX_HEALTH, "health", ADD_VALUE, 4);
        pin(h, "Light Foot", PerkId.LIGHT_FOOT.itemModifier(), Attributes.STEP_HEIGHT, "step", ADD_VALUE, 0.5);
        pin(h, "Spring", PerkId.SPRING.itemModifier(), Attributes.JUMP_STRENGTH, "jump", ADD_VALUE, 0.163);
        pin(h, "Sure Footing", PerkId.SURE_FOOTING.itemModifier(), Attributes.MOVEMENT_EFFICIENCY, "efficiency", ADD_VALUE, 1.0);
        pin(h, "Flow", PerkId.FLOW.itemModifier(), Attributes.ATTACK_SPEED, "speed", ADD_MULTIPLIED_TOTAL, 0.05);
        pin(h, "Quick Hands", PerkId.EFFICIENCY.itemModifier(), Attributes.BLOCK_BREAK_SPEED, "speed", ADD_MULTIPLIED_TOTAL, 0.15);
        pin(h, "Long Reach", PerkId.LONG_REACH.itemModifier(), Attributes.BLOCK_INTERACTION_RANGE, "reach", ADD_VALUE, 1);

        CoreTests.eq(h, 22, PowerId.values().length, "22 powers");
        for (int i = 0; i < BossReference.BOSSES.size(); i++) {
            String boss = BossReference.BOSSES.get(i);
            PowerId armor = PowerId.values()[2 * i], weapon = PowerId.values()[2 * i + 1];
            h.assertTrue(armor.bossPath.equals(boss) && armor.side == PowerId.Side.ARMOR, boss + "'s armour power: " + armor);
            h.assertTrue(weapon.bossPath.equals(boss) && weapon.side == PowerId.Side.WEAPON, boss + "'s weapon power: " + weapon);
            CoreTests.eq(h, armor, PowerId.of(armor.boss(), PowerId.Side.ARMOR), boss + " by id and side");
            CoreTests.eq(h, weapon, armor.other(), boss + ": the other side");
            CoreTests.eq(h, "socket.celestialascent." + boss + ".weapon", weapon.lineKey(), boss + "'s weapon line key");
            CoreTests.eq(h, CelestialBoss.accentColor(boss), armor.color(), boss + "'s colour");
        }
        h.assertTrue(PowerId.of(ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "removed_boss"), PowerId.Side.ARMOR) == null,
                "an unknown boss has no power");
        Set<PowerId> players = EnumSet.noneOf(PowerId.class), held = EnumSet.noneOf(PowerId.class);
        for (PowerId id : PowerId.values()) {
            if (!id.playerModifiers().isEmpty()) players.add(id);
            if (id.itemModifier() != null) held.add(id);
        }
        CoreTests.eq(h, EnumSet.of(PowerId.STORM_TITAN_ARMOR, PowerId.VOID_SOVEREIGN_ARMOR, PowerId.FIRST_ASCENDANT_ARMOR), players,
                "the armour powers with player modifiers");
        CoreTests.eq(h, EnumSet.of(PowerId.ENDER_COLOSSUS_WEAPON), held, "the weapon power with an item modifier");
        pin(h, "the Colossus weapon", PowerId.ENDER_COLOSSUS_WEAPON.itemModifier(), Attributes.ENTITY_INTERACTION_RANGE, "reach", ADD_VALUE, 0.5);
        List<Attr> storm = PowerId.STORM_TITAN_ARMOR.playerModifiers(), voids = PowerId.VOID_SOVEREIGN_ARMOR.playerModifiers(),
                ascendant = PowerId.FIRST_ASCENDANT_ARMOR.playerModifiers();
        CoreTests.eq(h, 1, storm.size(), "the Storm armour: one player modifier");
        pin(h, "the Storm armour", storm.get(0), Attributes.MOVEMENT_SPEED, "speed", ADD_MULTIPLIED_TOTAL, 0.05);
        CoreTests.eq(h, 1, voids.size(), "the Void armour: one player modifier");
        pin(h, "the Void armour", voids.get(0), Attributes.MAX_HEALTH, "health", ADD_VALUE, 2);
        CoreTests.eq(h, 2, ascendant.size(), "the First Ascendant armour: two player modifiers");
        pin(h, "the First Ascendant armour's health", ascendant.get(0), Attributes.MAX_HEALTH, "health", ADD_VALUE, 1);
        pin(h, "the First Ascendant armour's speed", ascendant.get(1), Attributes.MOVEMENT_SPEED, "speed", ADD_MULTIPLIED_TOTAL, 0.03);
        // A modifier's id is its owner's key and its name: one owner's names must differ.
        for (PerkId id : PerkId.values()) unique(h, id + "", id.itemModifier(), List.of());
        for (PowerId id : PowerId.values()) unique(h, id + "", id.itemModifier(), id.playerModifiers());

        ItemStack helmet = BuildTestKit.perks(BuildTestKit.at(Empire.HELMET.get(), 3), PerkOption.B, PerkOption.A, PerkOption.B);
        CoreTests.eq(h, List.of(PerkId.CLEAR_HEAD, PerkId.HEADHUNTER), Perks.reachedPerks(helmet), "stage III: II B and III A");
        CoreTests.eq(h, PerkId.IRON_WILL, Perks.pendingPerk(helmet), "IV B is pending");
        h.assertTrue(Perks.perk(helmet, 5) == null, "nothing at V");
        CoreTests.eq(h, List.of(), Perks.reachedPerks(BuildTestKit.at(Empire.HELMET.get(), 5)), "no choices: no perks");

        CoreTests.eq(h, "10%%", Shown.pct(0.1f).en(), "a share in English source form");
        CoreTests.eq(h, "10 %%", Shown.pct(0.1f).de(), "and in German");
        CoreTests.eq(h, "1,25 %%", Shown.pct(0.0125f).de(), "two decimals in German");
        CoreTests.eq(h, "0.5", Shown.num(0.5).en(), "a plain number");
        CoreTests.eq(h, "0,5", Shown.num(0.5).de(), "with a comma in German");
        CoreTests.eq(h, "5", Shown.secs(100).en(), "seconds from ticks");
        h.succeed();
    }

    /** The crossbow's perks: their names, texts and picks are there, what they do is not. */
    private static final Set<PerkId> PENDING = EnumSet.of(PerkId.HEAVY_BOLT, PerkId.QUICK_CRANK, PerkId.ARMOR_PIERCER, PerkId.NAIL_BOLT, PerkId.BLAST_BOLT,
            PerkId.RUNNING_RELOAD, PerkId.SIEGE_BOLT, PerkId.COVER);
    /** Perks that act where neither a hook nor a modifier is asked: the client's glow, the second jump's key, the multitool's mining. */
    private static final Set<PerkId> ELSEWHERE = EnumSet.of(PerkId.HUNTERS_SIGHT, PerkId.DOUBLE_JUMP, PerkId.TUNNELER, PerkId.LUMBERJACK, PerkId.VEIN_FINDER);

    /** Every perk of every kind does something: it has a behaviour or an item modifier, or acts elsewhere (its own test says how). */
    @GameTest(template = CoreTests.FLOOR, batch = TABLE)
    public static void everyPerkActs(GameTestHelper h) {
        Set<PerkId> idle = EnumSet.noneOf(PerkId.class);
        for (PerkId id : PerkId.values()) if (!Parts.hasBehaviour(id) && id.itemModifier() == null && !ELSEWHERE.contains(id)) idle.add(id);
        CoreTests.eq(h, PENDING, idle, "the perks that do nothing");
        h.succeed();
    }

    /**
     * Every perk's name and text and every power's line exists in English and German (the German of its own), each name
     * within 90 px of the vanilla font (PerkId.NAME_MAX_WIDTH), each text showing the numbers of its table entry in its
     * language's style (English 10%% and 0.5, German 10 %% and 0,5) as whole numbers and in the table's order, none ending
     * in a period, no German number with a decimal point or a percent sign without its space, no English one with a decimal
     * comma or a space before %. Lumberjack's text names a grown tree, the only one it fells.
     */
    @GameTest(template = CoreTests.FLOOR, batch = TABLE)
    public static void perkAndPowerTextsInBothLanguages(GameTestHelper h) {
        Map<String, String> en = GuideTests.langFile("en_us"), de = GuideTests.langFile("de_de");
        h.assertTrue(en.containsKey(PerkId.EDGE.nameKey()), "the language files have the perks (run runData?)");
        List<String> problems = new ArrayList<>();
        Set<String> names = new HashSet<>();
        for (PerkId id : PerkId.values()) {
            String n = en.get(id.nameKey()), nd = de.get(id.nameKey()), d = en.get(id.descKey()), dd = de.get(id.descKey());
            if (n == null || nd == null || d == null || dd == null) {
                problems.add("missing: " + id);
                continue;
            }
            if (!names.add("en:" + n) || !names.add("de:" + nd)) problems.add("a name twice: " + id);
            if (FontWidths.width(n) > PerkId.NAME_MAX_WIDTH) problems.add(id + " EN name " + FontWidths.width(n) + " px");
            if (FontWidths.width(nd) > PerkId.NAME_MAX_WIDTH) problems.add(id + " DE name " + FontWidths.width(nd) + " px");
            text(problems, id + "", d, dd, id.shown());
        }
        for (PowerId id : PowerId.values()) {
            String d = en.get(id.lineKey()), dd = de.get(id.lineKey());
            if (d == null || dd == null) {
                problems.add("missing: " + id);
                continue;
            }
            text(problems, id + "", d, dd, id.shown());
            text(problems, id + " on a bow", en.getOrDefault(id.rangedLineKey(), ""), de.getOrDefault(id.rangedLineKey(), ""), id.rangedShown());
        }
        for (PerkKind k : PerkKind.values()) {
            if (en.getOrDefault(k.nameKey(), "").isBlank() || de.getOrDefault(k.nameKey(), "").isBlank()) problems.add("kind name: " + k);
        }
        // Lumberjack fells a grown tree only (its logs touch leaves that grew): the texts must say so.
        if (!en.getOrDefault(PerkId.LUMBERJACK.descKey(), "").contains("grown")) problems.add("LUMBERJACK EN: a grown tree");
        if (!de.getOrDefault(PerkId.LUMBERJACK.descKey(), "").contains("gewachsen")) problems.add("LUMBERJACK DE: ein gewachsener Baum");
        List<String> self = new ArrayList<>();
        shows(self, "the check itself", "5.5%%, 5,5 %%, 50%%, 15%%", List.of("5"));
        h.assertTrue(self.size() == 1, "the number check finds no whole 5 in 5.5, 5,5, 50 or 15: " + self);
        h.assertTrue(problems.isEmpty(), problems.size() + " problems: " + String.join("; ", problems));
        h.succeed();
    }

    private static void text(List<String> problems, String what, String en, String de, List<Shown> shown) {
        if (en.equals(de)) problems.add(what + ": German of its own");
        if (en.endsWith(".") || de.endsWith(".")) problems.add(what + ": ends with a period");
        shows(problems, what + " EN", en, shown.stream().map(Shown::en).toList());
        shows(problems, what + " DE", de, shown.stream().map(Shown::de).toList());
        if (de.matches("(?s).*\\d\\.\\d.*") || de.matches("(?s).*\\d%.*")) problems.add(what + ": German number style: " + de);
        if (en.matches("(?s).*\\d,\\d.*") || en.matches("(?s).*\\d %.*")) problems.add(what + ": English number style: " + en);
    }

    /**
     * Whether a text shows each number as a whole number, in the order of the table's list: "5%%" is no part of "15%%" or
     * "2.5%%", "128" no part of "1280", "5" no part of "5.5" or "5,5". One search, its start moving past each number found.
     */
    private static void shows(List<String> problems, String what, String text, List<String> numbers) {
        int from = 0;
        for (String n : numbers) {
            Matcher m = Pattern.compile("(?<![\\d.,])" + Pattern.quote(n) + "(?!\\d|[.,]\\d)").matcher(text);
            if (!m.find(from)) {
                problems.add(what + " shows " + n + (from > 0 ? " after " + text.substring(0, from) : ""));
                return;
            }
            from = m.end();
        }
    }

    /** The names of one owner's declared modifiers (its item modifier and its player modifiers) differ from each other. */
    private static void unique(GameTestHelper h, String owner, @Nullable Attr item, List<Attr> player) {
        Set<String> names = new HashSet<>();
        if (item != null) names.add(item.name());
        for (Attr a : player) h.assertTrue(names.add(a.name()), owner + ": the modifier name " + a.name() + " twice");
    }

    /** A declared modifier as the table must hold it. */
    private static void pin(GameTestHelper h, String what, @Nullable Attr a, Holder<Attribute> attribute, String name,
                            AttributeModifier.Operation op, double amount) {
        h.assertTrue(a != null, what + ": declares a modifier");
        CoreTests.eq(h, attribute, a.attribute(), what + "'s attribute");
        CoreTests.eq(h, name, a.name(), what + "'s name");
        CoreTests.eq(h, op, a.operation(), what + "'s operation");
        GearScoreTests.near(h, amount, a.amount(), 1e-9, what + "'s amount");
    }
}

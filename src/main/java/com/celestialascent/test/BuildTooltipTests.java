package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.armor.ArmorStages;
import com.celestialascent.armor.SetId;
import com.celestialascent.boss.ascension.AscensionItems;
import com.celestialascent.datagen.LangGenDe;
import com.celestialascent.empire.Empire;
import com.celestialascent.evolution.build.Build;
import com.celestialascent.evolution.build.BuildTooltip;
import com.celestialascent.evolution.perk.PerkId;
import com.celestialascent.evolution.perk.PerkKind;
import com.celestialascent.evolution.perk.PerkOption;
import com.celestialascent.evolution.socket.PowerId;
import com.celestialascent.evolution.socket.PowerValues;
import com.celestialascent.evolution.socket.Sockets;
import com.celestialascent.titans.Element;
import com.celestialascent.titans.TitanArmorItem;
import com.celestialascent.titans.Titans;
import com.celestialascent.weapons.WeaponKind;
import com.celestialascent.weapons.Weapons;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.contents.PlainTextContents;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * The builds' tooltips (decisions J.1, J.2, J.5; ruling B.23): from stage II on two pages, the piece with its perks and
 * sockets after its stage lines, and with Shift held its set or a weapon's abilities; both fit the screen at the default
 * GUI scale. Equal stones share a line, in their boss's colour, the copies over the cap marked in Build.SLOTS order for the
 * gear worn and held; a boss splitter's two powers after C1's two lines; every line in both languages, none ending with a
 * period.
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class BuildTooltipTests {
    private BuildTooltipTests() {}

    static final String TOOLTIP = "c2_tooltip";
    static final String K = "tooltip.celestialascent.";
    /** Every C2 tooltip key (BuildLang's tooltip section). */
    static final List<String> KEYS = List.of(K + "perk.chosen", K + "perk.empty", K + "perk.empty_many", K + "perk.pending", K + "socket.line",
            K + "socket.each", K + "socket.empty", K + "socket.empty_many", K + "socket.unknown", K + "socket.over_cap", K + "socket.some_over_cap",
            K + "socket.splitter", K + "socket.on_armor", K + "socket.on_weapon", K + "socket.on_ranged", K + "page.armor", K + "page.weapon", K + "stage_ward_short", K + "set_name.titan",
            K + "set_name.imperial", K + "set_name.stellar", K + "set_name.void", K + "set_name.ascendant");

    /**
     * Decision J.1, ruling B.23. A helmet at stage IV with II A and III B chosen, IV left empty and V B picked shows its
     * set's name with the hint beside it ("Imperial Set · Shift: set bonuses", ruling B.26), its stage, its stage ward,
     * then "Perks: Hunter's Sight · Vigilance", "Choose at a station: perk IV", "Next perk (V): Presence of Mind", its Frost
     * Titan stone (the boss's colour, its name, the armour power's line) and one empty socket of its two; with Shift held its
     * set's lines, the 2-piece line and the set stages alone. A sword at stage V: its four perks, two equal stones on one line
     * with the weapon power, a removed boss's splitter as one without a power, and the hint, as it has no set line; with
     * Shift held its abilities and its bosses. A titan sword without an element has nothing behind Shift and no hint. At full
     * resonance the stage's line has the station and the materials for its bar, at stage V an armour piece's ward. Three Colossus splitters show their reach as one attribute line
     * with its sum. Stage I has one page with everything, Shift or not, in its old order, a pending pick after it.
     * Decision J.2: a Frost Titan splitter adds both its powers after C1's two lines; a plain splitter keeps its two.
     * Every key in both languages, the same arguments, no final period; both pages fit the screen ({@link #thePagesFit}).
     */
    @GameTest(template = CoreTests.FLOOR, batch = TOOLTIP)
    public static void aPiecesTooltipShowsItsPerksAndStones(GameTestHelper h) {
        ItemStack helmet = BuildTestKit.sockets(BuildTestKit.perks(BuildTestKit.at(Empire.HELMET.get(), 4), PerkOption.A, PerkOption.B, PerkOption.NONE,
                PerkOption.B), "frost_titan");
        List<Component> lines = tooltip(helmet);
        CoreTests.eq(h, List.of(K + "set_name.imperial", K + "stage", K + "resonance_hint", K + "stage_ward", K + "perk.chosen", K + "perk.empty",
                K + "perk.pending", K + "socket.line", K + "socket.empty"), firstKeys(lines),
                "the piece's page: its set, its stage and ward; II and III chosen, IV empty, V pending; one stone, one empty socket of two last");
        CoreTests.eq(h, List.of(K + "set_name.imperial", K + "page.armor"), keys(lines.get(0)), "the set's name and the hint share the first line");
        CoreTests.eq(h, List.of(GOLD, DARK_GRAY, DARK_GRAY), lines.get(0).toFlatList().stream().map(c -> c.getStyle().getColor().getValue()).toList(),
                "the name gold, the dot and the hint dark grey: " + lines.get(0).toFlatList());
        CoreTests.eq(h, List.of(K + "stage", K + "resonance"), keys(lines.get(1)), "the stage and its resonance share a line");
        List<Component> build = buildLines(lines);
        CoreTests.eq(h, List.of(K + "perk.chosen", PerkId.HUNTERS_SIGHT.nameKey(), PerkId.VIGILANCE.nameKey()), keys(build.get(0)),
                "Perks: Hunter's Sight, Vigilance, in stage order");
        CoreTests.eq(h, "IV", args(build.get(1))[0], "the empty stage's numeral");
        CoreTests.eq(h, List.of(K + "perk.pending", PerkId.PRESENCE_OF_MIND.nameKey()), keys(build.get(2)), "Next perk (V): Presence of Mind");
        CoreTests.eq(h, List.of(K + "socket.line", "entity.celestialascent.frost_titan", PowerId.FROST_TITAN_ARMOR.lineKey()), keys(build.get(3)),
                "the Frost Titan's stone: its name and its armour power");
        CoreTests.eq(h, List.of(new Stones("◆", PowerId.FROST_TITAN_ARMOR.color(), false)), stones(build.get(3)), "the stone in the boss's colour");
        CoreTests.eq(h, BuildTooltip.powerLine(PowerId.FROST_TITAN_ARMOR, 1, 0), build.get(3), "the line powerLine gives (the client's mark finds it)");
        CoreTests.eq(h, List.of(K + "set.imperial", K + "set.imperial.1", K + "set.imperial.2", K + "set2.imperial", K + "set_stage.imperial.2",
                K + "set_stage.imperial.3", K + "set_stage.imperial.4", K + "set_stage.imperial.5"), firstKeys(tooltip(helmet, BuildTestKit.SHIFT)),
                "with Shift held: the set, its lines, the 2-piece line, the set stages");

        ItemStack sword = BuildTestKit.sockets(BuildTestKit.perks(BuildTestKit.at(Weapons.get(SetId.IMPERIAL, WeaponKind.SWORD).get(), 5),
                PerkOption.A, PerkOption.A, PerkOption.A, PerkOption.A), "storm_titan", "removed_boss", "storm_titan");
        List<Component> swordLines = tooltip(sword);
        CoreTests.eq(h, List.of(K + "stage", K + "perk.chosen", K + "socket.each", K + "socket.unknown", K + "page.weapon"),
                firstKeys(swordLines), "a sword's page: its perks, no pending one at V; two equal stones, a removed boss's splitter; the hint");
        CoreTests.eq(h, List.of(K + "stage", K + "max_stage"), keys(swordLines.get(0)), "the last stage: fully evolved, on one line");
        CoreTests.eq(h, 5, keys(swordLines.get(1)).size(), "four perks on one line");
        CoreTests.eq(h, List.of(K + "socket.each", "entity.celestialascent.storm_titan", PowerId.STORM_TITAN_WEAPON.lineKey()), keys(swordLines.get(2)),
                "a weapon's stones: the weapon power, each");
        CoreTests.eq(h, List.of(new Stones("◆◆", PowerId.STORM_TITAN_WEAPON.color(), false)), stones(swordLines.get(2)), "the two stones together");
        CoreTests.eq(h, List.of(K + "ability.ender_strike", K + "strong_against"), firstKeys(tooltip(sword, BuildTestKit.SHIFT)),
                "with Shift held: its ability and the bosses it is strong against");
        CoreTests.eq(h, List.of(K + "ability.frost", K + "strong_against", K + "resisted_by"), firstKeys(tooltip(StageFiveTests.titanAt(
                Weapons.get(SetId.TITAN, WeaponKind.SWORD).get(), Element.FROST, 2, 0), BuildTestKit.SHIFT)), "and those that resist it");
        CoreTests.eq(h, List.of(K + "element", K + "stage", K + "resonance_hint_weapon", K + "perk.empty", K + "page.weapon"),
                firstKeys(tooltip(StageFiveTests.titanAt(Weapons.get(SetId.TITAN, WeaponKind.SWORD).get(), Element.FROST, 2, 0))),
                "a titan sword's page starts with its element");
        CoreTests.eq(h, List.of(), tooltip(BuildTestKit.at(Weapons.get(SetId.TITAN, WeaponKind.SWORD).get(), 2), BuildTestKit.SHIFT), "one without an element: nothing behind Shift");
        CoreTests.eq(h, List.of(K + "no_element", K + "stage", K + "resonance_hint_weapon", K + "perk.empty"),
                firstKeys(tooltip(BuildTestKit.at(Weapons.get(SetId.TITAN, WeaponKind.SWORD).get(), 2))), "so no hint at it");
        List<Component> last = tooltip(BuildTestKit.at(Empire.HELMET.get(), 5));
        CoreTests.eq(h, List.of(K + "stage", K + "max_stage", K + "stage_ward_short"), keys(last.get(1)), "stage V: the stage, that it is the last, the ward on one line");
        CoreTests.eq(h, 4L, args(last.get(1).getSiblings().getLast())[0], "the piece's 4 %");
        CoreTests.eq(h, List.of(K + "set_name.imperial", K + "stage", K + "perk.empty_many", K + "socket.empty_many"), firstKeys(last), "and no line of its own for it");
        List<Component> titan = tooltip(StageFiveTests.titanAt(Titans.HELMET.get(), Element.FROST, 2, 4000));
        CoreTests.eq(h, List.of(K + "set_name.titan", K + "element", "element.celestialascent.frost", K + "page.armor"), keys(titan.get(0)), "a titan piece's set, element and hint share a line");
        List<String> ready = keys(titan.get(1));
        h.assertTrue(ready.subList(0, 2).equals(List.of(K + "stage", K + "ready")) && ready.size() > 4 && !ready.contains(K + "resonance")
                && firstKeys(titan).equals(List.of(K + "set_name.titan", K + "stage", K + "perk.empty")),
                "at full resonance the stage, the station and every material share a line, without the bar: " + ready + " in " + firstKeys(titan));
        CoreTests.eq(h, List.of(K + "perk.empty_many", K + "socket.empty_many"), firstKeys(buildLines(tooltip(BuildTestKit.at(Empire.HELMET.get(), 5)))).subList(0, 2),
                "stage V without a perk or a stone: a line each");
        CoreTests.eq(h, "II, III, IV, V", args(buildLines(tooltip(BuildTestKit.at(Empire.HELMET.get(), 5))).get(0))[0], "the four stages to choose for");
        h.assertTrue(buildLines(tooltip(BuildTestKit.at(Empire.HELMET.get(), 5))).get(1).getString().startsWith(" ◇◇◇ "), "the three empty sockets");

        // three Colossus splitters: the reach is one attribute line for all copies, not one a socket (each keeps its stone)
        ItemStack reach = BuildTestKit.sockets(BuildTestKit.at(Weapons.get(SetId.IMPERIAL, WeaponKind.SWORD).get(), 5), "ender_colossus", "ender_colossus",
                "ender_colossus");
        List<Component> reachLines = reach.getTooltipLines(Item.TooltipContext.of(h.getLevel()), null, TooltipFlag.NORMAL);
        List<Component> ranges = reachLines.stream().filter(l -> keys(l).contains("attribute.name.player.entity_interaction_range")).toList();
        CoreTests.eq(h, 1, ranges.size(), "one line for the copies' reach: " + ranges);
        // NeoForge wraps the amount in a component of its own (neoforge.value.flat)
        CoreTests.eq(h, ItemAttributeModifiers.ATTRIBUTE_MODIFIER_FORMAT.format(3 * PowerValues.COLOSSUS_REACH),
                String.valueOf(args((Component) args(ranges.get(0))[0])[0]), "their sum");
        List<Component> reachStones = reachLines.stream().filter(l -> keys(l).contains(PowerId.ENDER_COLOSSUS_WEAPON.lineKey())).toList();
        CoreTests.eq(h, 1, reachStones.size(), "the three stones on one line");
        CoreTests.eq(h, List.of(new Stones("◆◆◆", PowerId.ENDER_COLOSSUS_WEAPON.color(), false)), stones(reachStones.get(0)), "a stone a socket");

        // stage I: one page, Shift or not, the set in full before the stage; a pending pick after it, no hint
        List<String> fresh = List.of(K + "no_element", K + "set.titan", K + "set.titan.1", K + "set.titan.2", K + "set.titan.3", K + "set.titan.4",
                K + "set.titan.5", K + "set2.titan", K + "set_stage.titan.2", K + "set_stage.titan.3", K + "set_stage.titan.4", K + "set_stage.titan.5",
                K + "stage", K + "resonance", K + "resonance_hint");
        List<String> freshSword = List.of(K + "ability.ender_strike", K + "strong_against", K + "stage", K + "resonance",
                K + "resonance_hint_weapon");
        for (TooltipFlag flag : List.of(TooltipFlag.NORMAL, BuildTestKit.SHIFT)) {
            CoreTests.eq(h, fresh, firstKeys(tooltip(new ItemStack(Titans.CHESTPLATE.get()), flag)), "a fresh piece's one page, as before");
            CoreTests.eq(h, freshSword, firstKeys(tooltip(new ItemStack(Weapons.get(SetId.IMPERIAL, WeaponKind.SWORD).get()), flag)), "a fresh sword's");
            List<String> picked = new ArrayList<>(fresh);
            picked.add(K + "perk.pending");
            CoreTests.eq(h, picked, firstKeys(tooltip(BuildTestKit.perks(new ItemStack(Titans.CHESTPLATE.get()), PerkOption.A), flag)),
                    "a fresh piece with a pending pick: its line after them");
        }
        CoreTests.eq(h, List.of(K + "perk.empty"), firstKeys(buildLines(tooltip(BuildTestKit.at(Empire.HELMET.get(), 2)))),
                "stage II without a choice: its empty stage alone (no socket opens before III)");

        List<Component> frost = new ArrayList<>();
        AscensionItems.SPLITTER.get().appendHoverText(AscensionItems.splitter(BuildTestKit.boss("frost_titan"), 1), Item.TooltipContext.EMPTY, frost,
                TooltipFlag.NORMAL);
        CoreTests.eq(h, List.of("tooltip.celestialascent.ascension_splitter.tiers", "tooltip.celestialascent.ascension_splitter", K + "socket.splitter",
                K + "socket.on_armor", K + "socket.on_weapon"), firstKeys(frost), "a boss's splitter: C1's two lines, then its powers");
        CoreTests.eq(h, PowerId.FROST_TITAN_ARMOR.lineKey(), keys(frost.get(3)).get(1), "its armour power");
        CoreTests.eq(h, PowerId.FROST_TITAN_WEAPON.lineKey(), keys(frost.get(4)).get(1), "its weapon power");
        List<Component> plain = new ArrayList<>();
        AscensionItems.SPLITTER.get().appendHoverText(new ItemStack(AscensionItems.SPLITTER.get()), Item.TooltipContext.EMPTY, plain, TooltipFlag.NORMAL);
        CoreTests.eq(h, List.of("tooltip.celestialascent.ascension_splitter.tiers", "tooltip.celestialascent.ascension_splitter"), firstKeys(plain),
                "a plain splitter: C1's two lines alone");

        Map<String, String> en = GuideTests.langFile("en_us"), de = GuideTests.langFile("de_de");
        for (String key : KEYS) {
            String e = en.getOrDefault(key, ""), d = de.getOrDefault(key, "");
            h.assertFalse(e.isBlank() || d.isBlank(), "both languages have " + key + " (run runData?)");
            CoreTests.eq(h, LangGenDe.argCount(e), LangGenDe.argCount(d), "the same arguments: " + key);
            h.assertFalse(e.endsWith(".") || d.endsWith("."), "no final period: " + key);
        }
        List<String> shift = de.entrySet().stream().filter(e -> e.getKey().contains("celestialascent") && e.getValue().contains("Shift")).map(Map.Entry::getKey).toList();
        CoreTests.eq(h, List.of(), shift, "the German texts call the key Umschalt everywhere");
        thePagesFit(h);
        h.succeed();
    }

    /**
     * Rulings B.23 and B.26: at the default GUI scale a tooltip has 270 pixels of height at 1080p (the screen is 480 wide)
     * and 240 at 1440p and 4K (427 wide), and vanilla cuts a taller one off at the top. For every set and kind at stages II
     * to V, a titan piece uninfused and in each element, its open sockets holding different bosses with the longest texts,
     * whatever perks are chosen, below full resonance and at it (with the station and the materials in it), in both
     * languages, wrapped as NeoForge wraps: with the mouse on the inventory's left column (an armour slot) the piece's page
     * fits 480x270 with four enchantments and 427x240 without, where its first line, the set's name and the hint, does not
     * wrap, and the page behind Shift fits 480x270 without; and the piece's page without enchantments fits 480x270 in every
     * column, gear lying in the inventory: in the middle the wrap is narrowest. All of it holds with every stone marked as over
     * the cap, too.
     */
    private static void thePagesFit(GameTestHelper h) {
        Language en = Language.getInstance();
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 8.5));
        var enchantments = h.getLevel().registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
        PerkOption a = PerkOption.A, b = PerkOption.B, none = PerkOption.NONE;
        List<String> tall = new ArrayList<>();
        int pages = 0;
        try {
            for (String lang : List.of("en_us", "de_de")) {
                Language.inject(language(en, GuideTests.langFile(lang)));
                for (Item item : BuiltInRegistries.ITEM) {
                    PerkKind kind = PerkKind.of(item);
                    if (kind == null) continue;
                    List<PowerId> longest = new ArrayList<>(PowerId.of(kind.worn() ? PowerId.Side.ARMOR : PowerId.Side.WEAPON));
                    longest.sort(Comparator.comparingInt((PowerId id) -> FontWidths.width(BuildTooltip.powerLine(id, 1, 0).getString())).reversed());
                    List<Element> elements = new ArrayList<>();
                    elements.add(null);
                    if (item instanceof TitanArmorItem) elements.addAll(List.of(Element.values()));
                    for (Element element : elements) for (int stage = 2; stage <= 5; stage++) {
                        for (PerkOption[] perks : List.of(new PerkOption[]{a, a, a, a}, new PerkOption[]{b, b, b, b}, new PerkOption[]{none, a, none, b})) {
                            ItemStack s = BuildTestKit.perks(BuildTestKit.at(item, stage), Arrays.copyOf(perks, Math.min(4, stage)));
                            if (element != null) s.set(Titans.ELEMENT.get(), element);
                            BuildTestKit.sockets(s, longest.stream().limit(Sockets.open(s)).map(id -> id.bossPath).toArray(String[]::new));
                            for (boolean full : stage < 5 ? new boolean[]{false, true} : new boolean[]{false}) {
                                if (full) s.set(ArmorStages.RESONANCE.get(), ArmorStages.required(s));
                                String what = lang + " " + item + " " + element + " " + stage + " " + Arrays.toString(perks) + (full ? " at full resonance" : "");
                                ItemStack enchanted = s.copy();
                                for (var e : List.of(Enchantments.PROTECTION, Enchantments.THORNS, Enchantments.UNBREAKING, Enchantments.MENDING)) {
                                    enchanted.enchant(enchantments.getOrThrow(e), 1);
                                }
                                int set = height(texts(s, p, BuildTestKit.SHIFT, List.of()), 480, 0);
                                if (set > 270) tall.add(what + ", Shift held, 480x270: " + set);
                                for (List<PowerId> over : List.of(List.<PowerId>of(), longest)) {
                                    String which = what + (over.isEmpty() ? "" : ", every stone over the cap");
                                    List<String> page = texts(s, p, TooltipFlag.NORMAL, over);
                                    int small = height(page, 427, 0), large = height(texts(enchanted, p, TooltipFlag.NORMAL, over), 480, 0);
                                    if (large > 270) tall.add(which + ", four enchantments, 480x270: " + large);
                                    if (small > 240) tall.add(which + ", 427x240: " + small);
                                    if (kind.worn() && FontWidths.lines(page.get(1), wrap(page, 427, 0)) > 1) tall.add(which + ", its first line wraps at 427: " + page.get(1));
                                    for (int column = 0; column < 9; column++) {
                                        int there = height(page, 480, column);
                                        if (there > 270) tall.add(which + ", column " + column + ", 480x270: " + there);
                                    }
                                    pages++;
                                }
                            }
                        }
                    }
                }
            }
        } finally {
            Language.inject(en);
            CoreTests.removePlayers(h, p);
        }
        h.assertTrue(pages == 2 * (35 + 4 * 4) * 3 * 7 * 2, "every set's four pieces, the titan ones in every element, and three weapons were measured: " + pages);
        h.assertTrue(tall.isEmpty(), tall.size() + " pages taller than the screen: " + tall.stream().limit(5).toList());
    }

    /** A tooltip's lines as they read, the single stones of the powers {@code over} marked as past the cap (as the client's event does). */
    private static List<String> texts(ItemStack s, ServerPlayer p, TooltipFlag flag, List<PowerId> over) {
        List<Component> lines = new ArrayList<>(s.getTooltipLines(Item.TooltipContext.of(p.level()), p, flag));
        for (PowerId id : over) lines.replaceAll(l -> l.equals(BuildTooltip.powerLine(id, 1, 0)) ? BuildTooltip.powerLine(id, 1, 1) : l);
        return lines.stream().map(Component::getString).toList();
    }

    /**
     * The width a tooltip's lines wrap at on a screen {@code gui} wide, the mouse on the inventory's {@code column} (0 to 8),
     * as NeoForge does it (ClientHooks.gatherTooltipComponents): none wraps while the widest line fits on a side of the
     * mouse; else the room on the mouse's right in the screen's left half, on its left in the right half.
     */
    private static int wrap(List<String> lines, int gui, int column) {
        int width = lines.stream().mapToInt(FontWidths::width).max().orElse(0), mouse = (gui - 176) / 2 + 16 + 18 * column;
        if (mouse + 12 + width + 4 <= gui || mouse - 16 - width >= 4) return width;
        return mouse > gui / 2 ? mouse - 20 : gui - 16 - mouse;
    }

    /** The pixels a tooltip needs there: its rows at 10 each, the gap under the name and the 3 pixels vanilla keeps under it. */
    private static int height(List<String> lines, int gui, int column) {
        int width = wrap(lines, gui, column), rows = 0;
        for (String line : lines) rows += line.isEmpty() ? 1 : FontWidths.lines(line, width);
        return rows * 10 + 2 + 3;
    }

    /** {@code texts} over the game's own language: the mod's texts of a language the server does not load. */
    private static Language language(Language base, Map<String, String> texts) {
        return new Language() {
            @Override
            public String getOrDefault(String key, String fallback) {
                String text = texts.get(key);
                return text != null ? text : base.getOrDefault(key, fallback);
            }

            @Override
            public boolean has(String key) {
                return texts.containsKey(key) || base.has(key);
            }

            @Override
            public boolean isDefaultRightToLeft() {
                return false;
            }

            @Override
            public FormattedCharSequence getVisualOrder(FormattedText text) {
                return base.getVisualOrder(text);
            }

            @Override
            public Map<String, String> getLanguageData() {
                return base.getLanguageData();
            }
        };
    }

    /**
     * Spec §4.1, decision J.1: copies are counted feet, legs, chest, head, then the main hand (Build.SLOTS), a piece's
     * sockets in order; of six Sentinel armour splitters (boots 2, leggings 1, chestplate 1 beside a Frost one, helmet 2)
     * the chestplate's and the helmet's are the fourth to sixth, marked (the stones and the boss dark grey and struck through,
     * then in red "over the cap of 3, no effect" and no text of a power that does nothing); the boots' and the leggings' are not; the held sword's three are the weapon power, counted apart; the
     * same helmet not worn (a copy) is never marked; the mark changes only the stones' line, and with one of two equal
     * stones over the cap it is the last, the line's text left as it is and "1 over the cap of 3" after it.
     */
    @GameTest(template = CoreTests.FLOOR, batch = TOOLTIP)
    public static void copiesOverTheCapAreMarkedInSlotOrder(GameTestHelper h) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        try {
            String s = "sentinel_construct";
            ItemStack boots = BuildTestKit.sockets(BuildTestKit.at(Empire.BOOTS.get(), 5), s, s);
            ItemStack legs = BuildTestKit.sockets(BuildTestKit.at(Empire.LEGGINGS.get(), 5), s);
            ItemStack chest = BuildTestKit.sockets(BuildTestKit.at(Empire.CHESTPLATE.get(), 5), s, "frost_titan");
            ItemStack helmet = BuildTestKit.sockets(BuildTestKit.at(Empire.HELMET.get(), 5), s, s);
            ItemStack sword = BuildTestKit.sockets(BuildTestKit.at(Weapons.get(SetId.IMPERIAL, WeaponKind.SWORD).get(), 5), s, s, s);
            BuildTestKit.wear(p, helmet, chest, legs, boots);
            BuildTestKit.hold(p, sword);
            CoreTests.eq(h, List.of(EquipmentSlot.FEET, EquipmentSlot.LEGS, EquipmentSlot.CHEST, EquipmentSlot.HEAD, EquipmentSlot.MAINHAND), Build.SLOTS,
                    "the count's order: feet, legs, chest, head, the main hand");
            CoreTests.eq(h, 6, Build.of(p).rawCopies(PowerId.SENTINEL_CONSTRUCT_ARMOR), "six Sentinel copies worn");
            CoreTests.eq(h, List.of(), BuildTooltip.overCap(p, boots), "the boots': the first and the second");
            CoreTests.eq(h, List.of(), BuildTooltip.overCap(p, legs), "the leggings': the third");
            CoreTests.eq(h, List.of(0), BuildTooltip.overCap(p, chest), "the chestplate's: the fourth (its Frost one is another power)");
            CoreTests.eq(h, List.of(0, 1), BuildTooltip.overCap(p, helmet), "the helmet's: the fifth and the sixth");
            CoreTests.eq(h, List.of(), BuildTooltip.overCap(p, sword), "the sword's three: the weapon power, counted apart");
            CoreTests.eq(h, List.of(), BuildTooltip.overCap(p, helmet.copy()), "the same helmet, not worn: no mark");
            // the helmet's stones share a line, all of it past the cap: dark grey, struck through, "no effect"
            List<Component> lines = tooltip(helmet), before = List.copyOf(lines);
            int at = lines.indexOf(BuildTooltip.powerLine(PowerId.SENTINEL_CONSTRUCT_ARMOR, 2, 0));
            BuildTooltip.markOverCap(p, helmet, lines);
            CoreTests.eq(h, before.size(), lines.size(), "no line added or taken");
            for (int i = 0; i < lines.size(); i++) h.assertTrue(i == at || lines.get(i).equals(before.get(i)), "the mark changes the stones' line alone: " + i);
            Component mark = lines.get(at);
            CoreTests.eq(h, List.of(new Stones("◆◆", DARK_GRAY, true)), stones(mark), "both of the helmet's stones are marked, their colour gone");
            CoreTests.eq(h, List.of("socket.line: " + DARK_GRAY), texts(mark), "one text after them");
            CoreTests.eq(h, List.of("entity.celestialascent." + s + ": " + DARK_GRAY + " struck", K + "socket.over_cap: " + ChatFormatting.RED.getColor()), overParts(mark),
                    "the boss struck through too, the reason in red, the power's text gone");
            CoreTests.eq(h, Build.MAX_COPIES, args((Component) args(mark.getSiblings().getLast())[1])[0], "over the cap of 3");
            List<Component> chestLines = tooltip(chest);
            int frost = chestLines.indexOf(BuildTooltip.powerLine(PowerId.FROST_TITAN_ARMOR, 1, 0));
            BuildTooltip.markOverCap(p, chest, chestLines);
            CoreTests.eq(h, overParts(mark), overParts(chestLines.get(frost - 1)), "the chestplate's one Sentinel stone: the same words");
            CoreTests.eq(h, BuildTooltip.powerLine(PowerId.FROST_TITAN_ARMOR, 1, 0), chestLines.get(frost), "its Frost stone stays");
            List<Component> bootLines = tooltip(boots), bootBefore = List.copyOf(bootLines);
            BuildTooltip.markOverCap(p, boots, bootLines);
            CoreTests.eq(h, bootBefore, bootLines, "the boots count first: unmarked");
            List<Component> set = tooltip(helmet, BuildTestKit.SHIFT), setBefore = List.copyOf(set);
            BuildTooltip.markOverCap(p, helmet, set);
            CoreTests.eq(h, setBefore, set, "the page behind Shift has no stones to mark");
            // of two equal stones only the second is over the cap: the line keeps the first and its text, and counts the other
            p.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
            p.setItemSlot(EquipmentSlot.LEGS, ItemStack.EMPTY);
            CoreTests.eq(h, List.of(1), BuildTooltip.overCap(p, helmet), "boots and helmet alone: the helmet's second is the fourth");
            List<Component> one = tooltip(helmet);
            BuildTooltip.markOverCap(p, helmet, one);
            CoreTests.eq(h, List.of(new Stones("◆", PowerId.SENTINEL_CONSTRUCT_ARMOR.color(), false), new Stones("◆", DARK_GRAY, true)), stones(one.get(at)),
                    "the first stone counts, the second, after it, is struck through");
            CoreTests.eq(h, List.of("socket.each: " + ChatFormatting.GRAY.getColor(), "socket.some_over_cap: " + ChatFormatting.RED.getColor()), texts(one.get(at)),
                    "the power still acts: its text as ever, then how many stones are over");
            CoreTests.eq(h, List.of(1, Build.MAX_COPIES), List.of(args(one.get(at).getSiblings().getLast())), "1 over the cap of 3");
        } finally {
            CoreTests.removePlayers(h, p);
        }
        h.succeed();
    }

    // ---- helpers

    /** A piece's tooltip as its item writes it: the first page, or the one page there is. */
    private static List<Component> tooltip(ItemStack piece) {
        return tooltip(piece, TooltipFlag.NORMAL);
    }

    private static List<Component> tooltip(ItemStack piece, TooltipFlag flag) {
        List<Component> lines = new ArrayList<>();
        piece.getItem().appendHoverText(piece, Item.TooltipContext.EMPTY, lines, flag);
        return lines;
    }

    /** The lines whose first key is a C2 tooltip key (a perk's, a socket's, the hint), in order. */
    private static List<Component> buildLines(List<Component> lines) {
        List<Component> out = new ArrayList<>();
        for (Component l : lines) {
            List<String> k = keys(l);
            if (!k.isEmpty() && (k.get(0).startsWith(K + "perk.") || k.get(0).startsWith(K + "socket.") || k.get(0).startsWith(K + "page."))) out.add(l);
        }
        return out;
    }

    private static List<String> firstKeys(List<Component> lines) {
        return lines.stream().map(l -> keys(l).isEmpty() ? "" : keys(l).get(0)).toList();
    }

    /** The keys of a line's translatable parts, depth first (a part's arguments before its siblings). */
    static List<String> keys(Component line) {
        List<String> out = new ArrayList<>();
        collect(line, out);
        return out;
    }

    private static void collect(Component c, List<String> out) {
        if (c.getContents() instanceof TranslatableContents t) {
            out.add(t.getKey());
            for (Object a : t.getArgs()) if (a instanceof Component ac) collect(ac, out);
        }
        for (Component s : c.getSiblings()) collect(s, out);
    }

    /** The arguments of a line's first translatable part. */
    private static Object[] args(Component line) {
        if (line.getContents() instanceof TranslatableContents t) return t.getArgs();
        for (Component s : line.getSiblings()) {
            Object[] a = args(s);
            if (a.length > 0) return a;
        }
        return new Object[0];
    }

    /** A run of stones of a socket line: the characters, their colour, whether they are struck through. */
    private record Stones(String text, int color, boolean struck) {}

    private static final int DARK_GRAY = ChatFormatting.DARK_GRAY.getColor(), GOLD = ChatFormatting.GOLD.getColor();

    /** A socket line's runs of stones ("◆"), in order. */
    private static List<Stones> stones(Component line) {
        List<Stones> out = new ArrayList<>();
        for (Component s : line.getSiblings()) {
            if (s.getContents() instanceof PlainTextContents.LiteralContents lit && lit.text().startsWith(BuildTooltip.STONE)) {
                out.add(new Stones(lit.text(), s.getStyle().getColor() == null ? -1 : s.getStyle().getColor().getValue(), s.getStyle().isStrikethrough()));
            }
        }
        return out;
    }

    /** The parts of a line whose every stone is over the cap (its boss, the reason), each as its key, its colour and "struck" if it is. */
    private static List<String> overParts(Component line) {
        List<String> out = new ArrayList<>();
        for (Object a : args(line.getSiblings().getLast())) {
            Component c = (Component) a;
            out.add(((TranslatableContents) c.getContents()).getKey() + ": " + c.getStyle().getColor().getValue() + (c.getStyle().isStrikethrough() ? " struck" : ""));
        }
        return out;
    }

    /** A socket line's translated parts, each as its key (without the tooltip's prefix), its colour and "struck" if it is. */
    private static List<String> texts(Component line) {
        List<String> out = new ArrayList<>();
        for (Component s : line.getSiblings()) {
            if (s.getContents() instanceof TranslatableContents tc) {
                out.add(tc.getKey().replace(K, "") + ": " + s.getStyle().getColor().getValue() + (s.getStyle().isStrikethrough() ? " struck" : ""));
            }
        }
        return out;
    }
}

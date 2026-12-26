package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.armor.SetId;
import com.celestialascent.boss.ascension.AscensionItems;
import com.celestialascent.datagen.LangGenDe;
import com.celestialascent.empire.Empire;
import com.celestialascent.evolution.build.Build;
import com.celestialascent.evolution.build.BuildTooltip;
import com.celestialascent.evolution.perk.PerkId;
import com.celestialascent.evolution.perk.PerkOption;
import com.celestialascent.evolution.socket.PowerId;
import com.celestialascent.evolution.socket.PowerValues;
import com.celestialascent.weapons.WeaponKind;
import com.celestialascent.weapons.WeaponTooltip;
import com.celestialascent.weapons.Weapons;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.PlainTextContents;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * The builds' tooltips (decisions J.1, J.2, J.5): a piece's perks and sockets after its stage lines, the stones in their
 * bosses' colours with each power's line, the copies over the cap marked in Build.SLOTS order for the gear worn and held,
 * a boss splitter's two powers after C1's two lines; every line in both languages, none ending with a period.
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class BuildTooltipTests {
    private BuildTooltipTests() {}

    static final String TOOLTIP = "c2_tooltip";
    static final String K = "tooltip.celestialascent.";
    /** Every C2 tooltip key (BuildLang's tooltip section). */
    static final List<String> KEYS = List.of(K + "perk.chosen", K + "perk.empty", K + "perk.pending", K + "socket.line", K + "socket.empty",
            K + "socket.unknown", K + "socket.over_cap", K + "socket.splitter", K + "socket.on_armor", K + "socket.on_weapon");

    /**
     * Decision J.1: a helmet at stage IV with II A and III B chosen, IV left empty and V B picked shows, after its stage's
     * lines and its stage ward, "Perk II: Hunter's Sight", "Perk III: Vigilance", "Perk IV: choose one at a station",
     * "Next perk (V): Presence of Mind", its Frost Titan stone (the boss's colour, its name, the armour power's line) and
     * one empty socket of its two; a sword at stage V its four perks and its stones with the weapon power's line, a removed
     * boss's splitter as one without a power; three Colossus splitters show their reach as one attribute line with its sum;
     * stage I shows nothing, stage II without a choice its empty stage alone.
     * Decision J.2: a Frost Titan splitter adds both its powers after C1's two lines; a plain splitter keeps its two.
     * Every key in both languages, the same arguments, no final period.
     */
    @GameTest(template = CoreTests.FLOOR, batch = TOOLTIP)
    public static void aPiecesTooltipShowsItsPerksAndStones(GameTestHelper h) {
        ItemStack helmet = BuildTestKit.sockets(BuildTestKit.perks(BuildTestKit.at(Empire.HELMET.get(), 4), PerkOption.A, PerkOption.B, PerkOption.NONE,
                PerkOption.B), "frost_titan");
        List<Component> lines = new ArrayList<>();
        Empire.HELMET.get().appendHoverText(helmet, Item.TooltipContext.EMPTY, lines, TooltipFlag.NORMAL);
        List<Component> build = buildLines(lines);
        int stageAt = indexOf(lines, K + "stage"), wardAt = indexOf(lines, K + "stage_ward"), firstAt = lines.indexOf(build.get(0));
        h.assertTrue(stageAt >= 0 && wardAt > stageAt && firstAt > wardAt, "after the stage (" + stageAt + ") and its ward (" + wardAt + "): " + firstAt);
        CoreTests.eq(h, List.of(K + "perk.chosen", K + "perk.chosen", K + "perk.empty", K + "perk.pending", K + "socket.line", K + "socket.empty"),
                firstKeys(build), "II and III chosen, IV empty, V pending; one stone, one empty socket of two");
        CoreTests.eq(h, List.of(K + "perk.chosen", PerkId.HUNTERS_SIGHT.nameKey()), keys(build.get(0)), "Perk II: Hunter's Sight");
        CoreTests.eq(h, "II", args(build.get(0))[0], "its numeral");
        CoreTests.eq(h, List.of(K + "perk.chosen", PerkId.VIGILANCE.nameKey()), keys(build.get(1)), "Perk III: Vigilance");
        CoreTests.eq(h, "IV", args(build.get(2))[0], "the empty stage's numeral");
        CoreTests.eq(h, List.of(K + "perk.pending", PerkId.PRESENCE_OF_MIND.nameKey()), keys(build.get(3)), "Next perk (V): Presence of Mind");
        CoreTests.eq(h, List.of(K + "socket.line", "entity.celestialascent.frost_titan", PowerId.FROST_TITAN_ARMOR.lineKey()), keys(build.get(4)),
                "the Frost Titan's stone: its name and its armour power");
        CoreTests.eq(h, PowerId.FROST_TITAN_ARMOR.color(), stoneColor(build.get(4)), "the stone in the boss's colour");
        CoreTests.eq(h, BuildTooltip.socketLine(helmet, 0), build.get(4), "the line socketLine gives (the client's mark finds it)");

        ItemStack sword = BuildTestKit.sockets(BuildTestKit.perks(BuildTestKit.at(Weapons.get(SetId.IMPERIAL, WeaponKind.SWORD).get(), 5),
                PerkOption.A, PerkOption.A, PerkOption.A, PerkOption.A), "storm_titan", "storm_titan", "removed_boss");
        List<Component> swordLines = new ArrayList<>();
        WeaponTooltip.append(sword, swordLines);
        List<Component> sb = buildLines(swordLines);
        h.assertTrue(swordLines.indexOf(sb.get(0)) > indexOf(swordLines, K + "max_stage"), "a weapon's: after its stage's lines");
        CoreTests.eq(h, List.of(K + "perk.chosen", K + "perk.chosen", K + "perk.chosen", K + "perk.chosen", K + "socket.line", K + "socket.line",
                K + "socket.unknown"), firstKeys(sb), "four perks, no pending one at V; two stones and a removed boss's splitter");
        CoreTests.eq(h, PowerId.STORM_TITAN_WEAPON.lineKey(), keys(sb.get(4)).get(2), "a weapon's stone: the weapon power");

        // three Colossus splitters: the reach is one attribute line for all copies, not one a socket (each keeps its stone)
        ItemStack reach = BuildTestKit.sockets(BuildTestKit.at(Weapons.get(SetId.IMPERIAL, WeaponKind.SWORD).get(), 5), "ender_colossus", "ender_colossus",
                "ender_colossus");
        List<Component> reachLines = reach.getTooltipLines(Item.TooltipContext.of(h.getLevel()), null, TooltipFlag.NORMAL);
        List<Component> ranges = reachLines.stream().filter(l -> keys(l).contains("attribute.name.player.entity_interaction_range")).toList();
        CoreTests.eq(h, 1, ranges.size(), "one line for the copies' reach: " + ranges);
        // NeoForge wraps the amount in a component of its own (neoforge.value.flat)
        CoreTests.eq(h, ItemAttributeModifiers.ATTRIBUTE_MODIFIER_FORMAT.format(3 * PowerValues.COLOSSUS_REACH),
                String.valueOf(args((Component) args(ranges.get(0))[0])[0]), "their sum");
        CoreTests.eq(h, 3L, reachLines.stream().filter(l -> keys(l).contains(PowerId.ENDER_COLOSSUS_WEAPON.lineKey())).count(), "a stone a socket");

        CoreTests.eq(h, List.of(), buildLines(tooltip(BuildTestKit.at(Empire.HELMET.get(), 1))), "stage I with nothing chosen: no line");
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
        h.succeed();
    }

    /**
     * Spec §4.1, decision J.1: copies are counted feet, legs, chest, head, then the main hand (Build.SLOTS), a piece's
     * sockets in order; of six Sentinel armour splitters (boots 2, leggings 1, chestplate 1 beside a Frost one, helmet 2)
     * the chestplate's and the helmet's are the fourth to sixth, marked (struck through, "over the cap of 3"); the
     * boots' and the leggings' are not; the held sword's three are the weapon power, counted apart; the same helmet not
     * worn (a copy) is never marked; the mark changes only the stones' lines, and of two equal ones the last.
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
            List<Component> lines = tooltip(helmet), before = List.copyOf(lines);
            BuildTooltip.markOverCap(p, helmet, lines);
            CoreTests.eq(h, before.size(), lines.size(), "no line added or taken");
            int marked = 0;
            for (int i = 0; i < lines.size(); i++) {
                if (lines.get(i).equals(before.get(i))) continue;
                marked++;
                List<String> k = keys(lines.get(i));
                h.assertTrue(k.contains(K + "socket.line") && k.contains(K + "socket.over_cap"), "a changed line is a marked stone: " + k);
                h.assertTrue(lines.get(i).getSiblings().get(0).getStyle().isStrikethrough(), "struck through");
            }
            CoreTests.eq(h, 2, marked, "both of the helmet's stones are marked");
            Component mark = lines.stream().filter(l -> keys(l).contains(K + "socket.over_cap")).findFirst().orElseThrow();
            CoreTests.eq(h, Build.MAX_COPIES, args(mark.getSiblings().get(2))[0], "over the cap of 3");
            List<Component> bootLines = tooltip(boots), bootBefore = List.copyOf(bootLines);
            BuildTooltip.markOverCap(p, boots, bootLines);
            CoreTests.eq(h, bootBefore, bootLines, "the boots count first: unmarked");
            // of two equal stones only the second is over the cap: its line, the lower one, is the marked one
            p.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
            p.setItemSlot(EquipmentSlot.LEGS, ItemStack.EMPTY);
            CoreTests.eq(h, List.of(1), BuildTooltip.overCap(p, helmet), "boots and helmet alone: the helmet's second is the fourth");
            List<Component> one = tooltip(helmet);
            int upper = one.indexOf(BuildTooltip.socketLine(helmet, 0));
            BuildTooltip.markOverCap(p, helmet, one);
            CoreTests.eq(h, before.get(upper), one.get(upper), "the first stone's line stays");
            h.assertTrue(keys(one.get(upper + 1)).contains(K + "socket.over_cap"), "the second's is marked");
        } finally {
            CoreTests.removePlayers(h, p);
        }
        h.succeed();
    }

    // ---- helpers

    /** An armour piece's tooltip as its item writes it. */
    private static List<Component> tooltip(ItemStack piece) {
        List<Component> lines = new ArrayList<>();
        piece.getItem().appendHoverText(piece, Item.TooltipContext.EMPTY, lines, TooltipFlag.NORMAL);
        return lines;
    }

    /** The lines whose first key is a C2 tooltip key (a perk's or a socket's), in order. */
    private static List<Component> buildLines(List<Component> lines) {
        List<Component> out = new ArrayList<>();
        for (Component l : lines) {
            List<String> k = keys(l);
            if (!k.isEmpty() && (k.get(0).startsWith(K + "perk.") || k.get(0).startsWith(K + "socket."))) out.add(l);
        }
        return out;
    }

    private static List<String> firstKeys(List<Component> lines) {
        return lines.stream().map(l -> keys(l).isEmpty() ? "" : keys(l).get(0)).toList();
    }

    /** The index of the first line with a translatable part of that key, or -1. */
    private static int indexOf(List<Component> lines, String key) {
        for (int i = 0; i < lines.size(); i++) if (keys(lines.get(i)).contains(key)) return i;
        return -1;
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

    /** The colour of a line's stone (its "◆" part), or -1. */
    private static int stoneColor(Component line) {
        for (Component s : line.getSiblings()) {
            if (s.getContents() instanceof PlainTextContents.LiteralContents lit && lit.text().equals(BuildTooltip.STONE) && s.getStyle().getColor() != null) {
                return s.getStyle().getColor().getValue();
            }
        }
        return -1;
    }
}

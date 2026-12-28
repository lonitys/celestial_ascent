package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.armor.ArmorStages;
import com.celestialascent.boss.difficulty.BossReference;
import com.celestialascent.compat.jei.PerkPages;
import com.celestialascent.compat.jei.SocketsLayout;
import com.celestialascent.datagen.LangGenDe;
import com.celestialascent.evolution.Numerals;
import com.celestialascent.evolution.perk.PerkId;
import com.celestialascent.evolution.perk.PerkKind;
import com.celestialascent.evolution.socket.PowerId;
import com.celestialascent.weapons.CelestialWeapon;
import com.celestialascent.weapons.Weapons;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * JEI's builds (spec §5.3; decision J.4): the Sockets pages fit in both languages, and every piece of gear carries its
 * kind's perk page, built from the perks' own keys. Pure: no JEI class is loaded (SocketsLayout and PerkPages have none).
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class BuildJeiTests {
    private BuildJeiTests() {}

    static final String JEI = "c2_jei";

    /**
     * Decision J.4: the Sockets pages are the 11 ladder bosses' armour powers in BossReference.BOSSES order; on each, in
     * English and German, the boss's name fits beside the slot and the small text (its armour power, its weapon power, that
     * one's own line for a bow or crossbow where it has one, the note, wrapped as Font.split wraps) ends inside the page
     * (SocketsLayout). Every evolving armour piece and weapon (but the bows and crossbows, which have no perks) has exactly one
     * kind's perk page: its first line the kind's own key, an empty row, then the kind's 8 perks in stage order, each its
     * numeral, its name key and its text key. Every key in both languages with the same arguments.
     */
    @GameTest(template = CoreTests.FLOOR, batch = JEI)
    public static void jeiSocketPagesFitAndPerkPagesListEveryPerk(GameTestHelper h) {
        CoreTests.eq(h, BossReference.BOSSES, SocketsLayout.PAGES.stream().map(id -> id.bossPath).toList(), "a page a ladder boss, in order");
        h.assertTrue(SocketsLayout.PAGES.stream().allMatch(id -> id.side == PowerId.Side.ARMOR), "each page's power: the armour one (the weapon one is other())");
        int nameWidth = SocketsLayout.nameWidth(), wrap = SocketsLayout.textWrap();
        Map<String, Float> bottoms = new LinkedHashMap<>();
        List<String> keys = new ArrayList<>(List.of("jei.celestialascent.sockets", SocketsLayout.RANGED_KEY, SocketsLayout.NOTE_KEY, PerkPages.ENTRY));
        for (PerkKind kind : PerkKind.values()) keys.add(PerkPages.PREFIX + kind.key());
        for (String lang : List.of("en_us", "de_de")) {
            Map<String, String> text = GuideTests.langFile(lang);
            h.assertTrue(text.containsKey(SocketsLayout.NOTE_KEY), lang + " has " + SocketsLayout.NOTE_KEY + " (run runData?)");
            float worst = 0;
            for (PowerId armor : SocketsLayout.PAGES) {
                String name = text.get("entity.celestialascent." + armor.bossPath);
                h.assertTrue(FontWidths.width(name) <= nameWidth, lang + " \"" + name + "\" (" + FontWidths.width(name) + " px) fits beside the slot (" + nameWidth + ")");
                String a = String.format(Locale.ROOT, text.get(SocketsLayout.ARMOR_KEY), plain(text.get(armor.lineKey())));
                String w = String.format(Locale.ROOT, text.get(SocketsLayout.WEAPON_KEY), plain(text.get(armor.other().lineKey())));
                String note = String.format(Locale.ROOT, text.get(SocketsLayout.NOTE_KEY));
                PowerId weapon = armor.other();
                String r = weapon.rangedLineKey().equals(weapon.lineKey()) ? null : String.format(Locale.ROOT, text.get(SocketsLayout.RANGED_KEY), plain(text.get(weapon.rangedLineKey())));
                int first = FontWidths.lines(a, wrap), second = FontWidths.lines(w, wrap), last = FontWidths.lines(note, wrap);
                worst = Math.max(worst, r == null ? SocketsLayout.textBottom(first, second, last) : SocketsLayout.textBottom(first, second, FontWidths.lines(r, wrap), last));
            }
            bottoms.put(lang, worst);
            for (String key : keys) h.assertFalse(text.getOrDefault(key, "").isBlank(), lang + " has " + key);
        }
        for (float bottom : bottoms.values()) {
            h.assertTrue(bottom <= SocketsLayout.HEIGHT, "the longest Sockets page ends at " + bottoms + " of " + SocketsLayout.HEIGHT + " pixels");
        }
        Map<String, String> en = GuideTests.langFile("en_us"), de = GuideTests.langFile("de_de");
        for (String key : keys) CoreTests.eq(h, LangGenDe.argCount(en.get(key)), LangGenDe.argCount(de.get(key)), "the same arguments: " + key);

        Set<Item> paged = new HashSet<>();
        for (PerkKind kind : PerkKind.values()) {
            List<Item> items = PerkPages.items(kind);
            h.assertFalse(items.isEmpty(), kind + ": its pieces have the page");
            for (Item item : items) {
                CoreTests.eq(h, kind, PerkKind.of(item), item + " is a " + kind);
                h.assertTrue(paged.add(item), item + " has one perk page");
            }
            List<Component> page = PerkPages.page(kind);
            List<PerkId> ids = PerkId.of(kind);
            CoreTests.eq(h, 2 + ids.size(), page.size(), kind + ": its first line, an empty row and its 8 perks");
            CoreTests.eq(h, PerkPages.PREFIX + kind.key(), ((TranslatableContents) page.get(0).getContents()).getKey(), kind + "'s first line");
            String gap = page.get(1).getString();
            h.assertTrue(gap.isBlank() && !gap.isEmpty(), kind + ": the empty row holds a space (JEI drops a component without text)");
            for (int i = 0; i < ids.size(); i++) {
                TranslatableContents t = (TranslatableContents) page.get(i + 2).getContents();
                Object[] args = t.getArgs();
                CoreTests.eq(h, PerkPages.ENTRY, t.getKey(), ids.get(i) + "'s entry");
                CoreTests.eq(h, Numerals.roman(ids.get(i).stage), args[0], ids.get(i) + "'s numeral");
                CoreTests.eq(h, ids.get(i).nameKey(), ((TranslatableContents) ((Component) args[1]).getContents()).getKey(), ids.get(i) + "'s name key");
                CoreTests.eq(h, ids.get(i).descKey(), ((TranslatableContents) ((Component) args[2]).getContents()).getKey(), ids.get(i) + "'s text key");
            }
        }
        long weapons = Weapons.all().stream().filter(i -> !(((CelestialWeapon) i).kind().ranged())).count();
        CoreTests.eq(h, ArmorStages.pieces().size() + (int) weapons, paged.size(), "every evolving piece and weapon with perks has its kind's page");
        h.succeed();
    }

    /** A language file's text as the game shows it inside another line: its %% a single %. */
    private static String plain(String s) {
        return s.replace("%%", "%");
    }
}

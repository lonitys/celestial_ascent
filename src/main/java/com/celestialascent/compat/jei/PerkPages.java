package com.celestialascent.compat.jei;

import com.celestialascent.armor.ArmorStages;
import com.celestialascent.evolution.Numerals;
import com.celestialascent.evolution.perk.PerkId;
import com.celestialascent.evolution.perk.PerkKind;
import com.celestialascent.weapons.Weapons;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;

import java.util.ArrayList;
import java.util.List;

/**
 * JEI's perk pages (decision J.4): one information page a kind of gear, on every piece of that kind, built from the
 * perks' own name and text keys (the station's, the tooltip's and the Codex's), so its only text of its own is the first
 * line. No client or JEI class: BuildJeiTests reads it.
 */
public final class PerkPages {
    private PerkPages() {}

    public static final String PREFIX = "jei.celestialascent.info.perks.";
    /** A perk's entry: its stage's numeral, its name, its text. */
    public static final String ENTRY = PREFIX + "entry";

    /** The kind's evolving items: its armour pieces or its weapons, in registry order. */
    public static List<Item> items(PerkKind kind) {
        List<Item> out = new ArrayList<>();
        for (Item item : ArmorStages.pieces()) if (PerkKind.of(item) == kind) out.add(item);
        for (Item item : Weapons.all()) if (PerkKind.of(item) == kind) out.add(item);
        return out;
    }

    /** An empty row on JEI's page. A space: JEI drops a component without any text. */
    public static final Component EMPTY_ROW = Component.literal(" ");

    /** The page: what the kind's perks are, an empty row, then each of its eight perks in stage order. */
    public static List<Component> page(PerkKind kind) {
        List<Component> out = new ArrayList<>();
        out.add(Component.translatable(PREFIX + kind.key()));
        out.add(EMPTY_ROW);
        for (PerkId id : PerkId.of(kind)) {
            out.add(Component.translatable(ENTRY, Numerals.roman(id.stage), Component.translatable(id.nameKey()), Component.translatable(id.descKey())));
        }
        return out;
    }
}

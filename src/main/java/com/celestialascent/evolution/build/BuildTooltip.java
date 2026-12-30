package com.celestialascent.evolution.build;

import com.celestialascent.evolution.Numerals;
import com.celestialascent.evolution.Stages;
import com.celestialascent.evolution.perk.PerkId;
import com.celestialascent.evolution.perk.PerkKind;
import com.celestialascent.evolution.perk.Perks;
import com.celestialascent.evolution.socket.PowerId;
import com.celestialascent.evolution.socket.Sockets;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The builds' tooltip lines (decisions J.1, J.2; ruling B.23). From the stage at which a piece has build lines (II) its
 * tooltip has two pages ({@link #paged}), as one with the set's lines and the build's is taller than the screen at the
 * default GUI scale: the piece itself (its stage, its ward, its perks and sockets: {@link #append}), and with Shift held
 * its set or, for a weapon, its abilities. What Shift shows ({@link #hint}) stands beside an armour piece's set name, which
 * is its page's first line (ruling B.26: no row of its own), and is a weapon's last line, if it has such a page. Perks share a line, and so do equal stones: the stones in
 * the boss's colour, the boss, the power the piece's side gives (on a bow or crossbow in its own words, where it does
 * something else there). A boss's splitter names its two powers. Copies over the
 * cap are marked by the client's tooltip event with the local player's gear ({@link #markOverCap}): counted in
 * {@link Build#SLOTS} order, a piece's sockets in socket order. No line ends with a period.
 */
public final class BuildTooltip {
    private BuildTooltip() {}

    /** A socket's stone (a splitter in it) and an open socket left empty. */
    public static final String STONE = "◆", EMPTY_STONE = "◇";
    private static final String K = "tooltip.celestialascent.";
    /** Between two perks, or two texts, of a line. */
    private static final String DOT = " · ";

    /**
     * Whether a piece's tooltip has two pages: gear with perks at stage II and up, which always has a build line (its
     * reached stages' perks, or that they are still to choose). Stage I gear and everything else has the one page with all.
     */
    public static boolean paged(ItemStack s) {
        return PerkKind.of(s) != null && Stages.evolves(s) && Stages.stage(s) >= Perks.FIRST_STAGE;
    }

    /** What the page behind Shift holds: on an armour piece's page beside the set's name, on a weapon's the last line. */
    public static Component hint(ItemStack s) {
        PerkKind kind = PerkKind.of(s);
        return Component.translatable(K + (kind != null && kind.worn() ? "page.armor" : "page.weapon")).withStyle(ChatFormatting.DARK_GRAY);
    }

    /** Two texts on one line, each in its own colour, a dark grey dot between them. */
    public static Component beside(Component first, Component second) {
        return Component.empty().append(first).append(Component.literal(DOT).withStyle(ChatFormatting.DARK_GRAY)).append(second);
    }

    /**
     * A piece's perk and socket lines (nothing for gear with neither): the reached stages' perks in stage order on one
     * line, the reached stages without one together on the next, the next stage's pending pick; then a line a power, its
     * stones together ({@link #powerLine}), each splitter of an unknown boss, and the open sockets left empty on one line.
     */
    public static void append(ItemStack s, List<Component> lines) {
        EquipmentSlot slot = Build.slot(s);
        if (slot == null || !Stages.evolves(s)) return;
        if (PerkKind.of(s) != null) perks(s, lines);
        powers(s).forEach((power, sockets) -> lines.add(powerLine(s, power, sockets.size(), 0)));
        for (ResourceLocation boss : Sockets.of(s)) {
            if (PowerId.of(boss, PowerId.Side.of(slot)) != null) continue;
            lines.add(Component.literal(" " + STONE + " ").append(Component.translatable(K + "socket.unknown")).withStyle(ChatFormatting.DARK_GRAY));
        }
        int empty = Sockets.open(s) - Sockets.of(s).size();
        if (empty > 0) {
            lines.add(Component.literal(" " + EMPTY_STONE.repeat(empty) + " ")
                    .append(Component.translatable(K + (empty == 1 ? "socket.empty" : "socket.empty_many"))).withStyle(ChatFormatting.DARK_GRAY));
        }
    }

    /** The perks' lines of {@link #append}. */
    private static void perks(ItemStack s, List<Component> lines) {
        MutableComponent chosen = Component.empty();
        List<String> open = new ArrayList<>();
        for (int st = Perks.FIRST_STAGE; st <= Stages.stage(s); st++) {
            PerkId id = Perks.perk(s, st);
            if (id == null) {
                open.add(Numerals.roman(st));
            } else {
                if (!chosen.getSiblings().isEmpty()) chosen.append(DOT);
                chosen.append(Component.translatable(id.nameKey()));
            }
        }
        if (!chosen.getSiblings().isEmpty()) lines.add(line("perk.chosen", ChatFormatting.GOLD, chosen));
        if (!open.isEmpty()) lines.add(line(open.size() == 1 ? "perk.empty" : "perk.empty_many", ChatFormatting.YELLOW, String.join(", ", open)));
        PerkId next = Perks.pendingPerk(s);
        if (next != null) lines.add(line("perk.pending", ChatFormatting.DARK_AQUA, Numerals.roman(next.stage), Component.translatable(next.nameKey())));
    }

    /** A piece's powers in the order of their first stones, each with the indices of its sockets. */
    private static Map<PowerId, List<Integer>> powers(ItemStack s) {
        Map<PowerId, List<Integer>> out = new LinkedHashMap<>();
        EquipmentSlot slot = Build.slot(s);
        if (slot == null) return out;
        List<ResourceLocation> sockets = Sockets.of(s);
        for (int i = 0; i < sockets.size(); i++) {
            PowerId power = PowerId.of(sockets.get(i), PowerId.Side.of(slot));
            if (power != null) out.computeIfAbsent(power, p -> new ArrayList<>()).add(i);
        }
        return out;
    }

    /**
     * The line of a power's {@code stones} equal stones on a piece, the last {@code over} of them past the cap: the stones
     * in the boss's colour, the boss (with several stones "each", as the text gives one copy's numbers) and the power's
     * text. The stones past the cap are dark grey and struck through, and the line ends with how many they are; with every
     * stone past it so is the boss, and why ("over the cap of 3, no effect") stands in the place of the text of a power that
     * does nothing.
     */
    public static Component powerLine(ItemStack piece, PowerId power, int stones, int over) {
        return powerLine(power, power.lineKey(piece), stones, over);
    }

    /** {@link #powerLine(ItemStack, PowerId, int, int)} on armour, a melee weapon or the multitool. */
    public static Component powerLine(PowerId power, int stones, int over) {
        return powerLine(power, power.lineKey(), stones, over);
    }

    private static Component powerLine(PowerId power, String text, int stones, int over) {
        MutableComponent boss = Component.translatable("entity.celestialascent." + power.bossPath), line = Component.literal(" ");
        if (over >= stones) {
            Component why = Component.translatable(K + "socket.over_cap", Build.MAX_COPIES).withStyle(ChatFormatting.RED);
            return line.append(past(Component.literal(STONE.repeat(stones)))).append(" ")
                    .append(Component.translatable(K + "socket.line", past(boss), why).withStyle(ChatFormatting.DARK_GRAY));
        }
        line.append(Component.literal(STONE.repeat(stones - over)).withColor(power.color()));
        if (over > 0) line.append(past(Component.literal(STONE.repeat(over))));
        line.append(" ").append(Component.translatable(K + (stones == 1 ? "socket.line" : "socket.each"), boss, Component.translatable(text))
                .withStyle(ChatFormatting.GRAY));
        if (over > 0) line.append(" ").append(Component.translatable(K + "socket.some_over_cap", over, Build.MAX_COPIES).withStyle(ChatFormatting.RED));
        return line;
    }

    /** What the cap leaves without effect: dark grey, struck through. */
    private static MutableComponent past(MutableComponent text) {
        return text.withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.STRIKETHROUGH);
    }

    /**
     * A boss's splitter: where it goes and its two powers (after its two lines), and what the weapon's is on a bow or crossbow
     * where that is something else; nothing for a plain splitter.
     */
    public static void splitter(ItemStack splitter, List<Component> lines) {
        ResourceLocation boss = Sockets.bossOf(splitter);
        PowerId armor = boss == null ? null : PowerId.of(boss, PowerId.Side.ARMOR);
        if (armor == null) return;
        PowerId weapon = armor.other();
        lines.add(Component.translatable(K + "socket.splitter").withStyle(ChatFormatting.GRAY));
        lines.add(stoned(armor, Component.translatable(K + "socket.on_armor", Component.translatable(armor.lineKey()))));
        lines.add(stoned(weapon, Component.translatable(K + "socket.on_weapon", Component.translatable(weapon.lineKey()))));
        if (!weapon.rangedLineKey().equals(weapon.lineKey())) {
            lines.add(stoned(weapon, Component.translatable(K + "socket.on_ranged", Component.translatable(weapon.rangedLineKey()))));
        }
    }

    /**
     * The socket indices of {@code s} whose copies are past {@link Build#MAX_COPIES}: every power's copies counted over the
     * player's slots in {@link Build#SLOTS} order (only a piece where it acts: an armour piece worn, a weapon in the main
     * hand), a piece's sockets in order. Empty unless {@code s} is itself (the same stack) in a slot where it acts.
     */
    public static List<Integer> overCap(Player p, ItemStack s) {
        EquipmentSlot at = null;
        for (EquipmentSlot slot : Build.SLOTS) {
            if (p.getItemBySlot(slot) == s) {
                at = slot;
                break;
            }
        }
        if (at == null || s.isEmpty() || !Sockets.has(s)) return List.of();
        List<Integer> out = new ArrayList<>();
        Map<PowerId, Integer> seen = new EnumMap<>(PowerId.class);
        for (EquipmentSlot slot : Build.SLOTS) {
            ItemStack piece = p.getItemBySlot(slot);
            if (Build.slot(piece) == slot) {
                List<ResourceLocation> sockets = Sockets.of(piece);
                for (int i = 0; i < sockets.size(); i++) {
                    PowerId power = PowerId.of(sockets.get(i), PowerId.Side.of(slot));
                    if (power != null && seen.merge(power, 1, Integer::sum) > Build.MAX_COPIES && slot == at) out.add(i);
                }
            }
            if (slot == at) break;
        }
        return out;
    }

    /** Marks the over-cap stones of {@code s} in its tooltip (the client's tooltip event, with the local player). */
    public static void markOverCap(Player p, ItemStack s, List<Component> lines) {
        List<Integer> over = overCap(p, s);
        if (over.isEmpty()) return;
        powers(s).forEach((power, sockets) -> {
            int past = (int) sockets.stream().filter(over::contains).count();
            int at = past == 0 ? -1 : lines.indexOf(powerLine(s, power, sockets.size(), 0)); // not on the page behind Shift
            if (at >= 0) lines.set(at, powerLine(s, power, sockets.size(), past));
        });
    }

    private static Component line(String key, ChatFormatting style, Object... args) {
        return Component.literal(" ").append(Component.translatable(K + key, args)).withStyle(style);
    }

    /** " ◆ " in the power's colour, then {@code text} in grey. */
    private static MutableComponent stoned(PowerId power, MutableComponent text) {
        return Component.literal(" ").append(Component.literal(STONE).withColor(power.color())).append(" ").append(text.withStyle(ChatFormatting.GRAY));
    }
}

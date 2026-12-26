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
import java.util.List;
import java.util.Map;

/**
 * The builds' tooltip lines (decisions J.1, J.2): after a piece's stage lines, its perks (each reached stage's choice; a
 * reached stage without one, to choose at a station; the pending pick of the next stage) and its sockets (a stone in the
 * boss's colour, the boss, the power the piece's side gives; an open socket left empty); a boss's splitter names its two
 * powers. A copy over the cap is marked by the client's tooltip event with the local player's gear ({@link #markOverCap}):
 * the copies counted in {@link Build#SLOTS} order, a piece's sockets in socket order. No line ends with a period.
 */
public final class BuildTooltip {
    private BuildTooltip() {}

    /** A socket's stone (a splitter in it) and an open socket left empty. */
    public static final String STONE = "◆", EMPTY_STONE = "◇";
    private static final String K = "tooltip.celestialascent.";

    /** A piece's perk and socket lines (nothing for gear without perks). */
    public static void append(ItemStack s, List<Component> lines) {
        PerkKind kind = PerkKind.of(s);
        if (kind == null || !Stages.evolves(s)) return;
        int stage = Stages.stage(s);
        for (int st = Perks.FIRST_STAGE; st <= stage; st++) {
            PerkId id = Perks.perk(s, st);
            lines.add(id == null ? line("perk.empty", ChatFormatting.YELLOW, Numerals.roman(st))
                    : line("perk.chosen", ChatFormatting.GOLD, Numerals.roman(st), Component.translatable(id.nameKey())));
        }
        PerkId next = Perks.pendingPerk(s);
        if (next != null) lines.add(line("perk.pending", ChatFormatting.DARK_AQUA, Numerals.roman(next.stage), Component.translatable(next.nameKey())));
        int socketed = Sockets.of(s).size();
        for (int i = 0; i < socketed; i++) lines.add(socketLine(s, i));
        for (int i = socketed; i < Sockets.open(s); i++) {
            lines.add(Component.literal(" " + EMPTY_STONE + " ").append(Component.translatable(K + "socket.empty")).withStyle(ChatFormatting.DARK_GRAY));
        }
    }

    /** Socket {@code index}'s line: the stone in the boss's colour, the boss, the power the piece's side gives. */
    public static Component socketLine(ItemStack s, int index) {
        ResourceLocation boss = Sockets.of(s).get(index);
        PerkKind kind = PerkKind.of(s);
        PowerId power = kind == null ? null : PowerId.of(boss, kind.worn() ? PowerId.Side.ARMOR : PowerId.Side.WEAPON);
        if (power == null) {
            return Component.literal(" " + STONE + " ").append(Component.translatable(K + "socket.unknown")).withStyle(ChatFormatting.DARK_GRAY);
        }
        return stoned(power, Component.translatable(K + "socket.line", Component.translatable("entity.celestialascent." + power.bossPath),
                Component.translatable(power.lineKey())));
    }

    /** A boss's splitter: where it goes and its two powers (after its two lines); nothing for a plain splitter. */
    public static void splitter(ItemStack splitter, List<Component> lines) {
        ResourceLocation boss = Sockets.bossOf(splitter);
        PowerId armor = boss == null ? null : PowerId.of(boss, PowerId.Side.ARMOR);
        if (armor == null) return;
        PowerId weapon = armor.other();
        lines.add(Component.translatable(K + "socket.splitter").withStyle(ChatFormatting.GRAY));
        lines.add(stoned(armor, Component.translatable(K + "socket.on_armor", Component.translatable(armor.lineKey()))));
        lines.add(stoned(weapon, Component.translatable(K + "socket.on_weapon", Component.translatable(weapon.lineKey()))));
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
            PerkKind kind = PerkKind.of(piece);
            if (kind != null && kind.slot() == slot) {
                PowerId.Side side = kind.worn() ? PowerId.Side.ARMOR : PowerId.Side.WEAPON;
                List<ResourceLocation> sockets = Sockets.of(piece);
                for (int i = 0; i < sockets.size(); i++) {
                    PowerId power = PowerId.of(sockets.get(i), side);
                    if (power != null && seen.merge(power, 1, Integer::sum) > Build.MAX_COPIES && slot == at) out.add(i);
                }
            }
            if (slot == at) break;
        }
        return out;
    }

    /** Marks the over-cap stones of {@code s} in its tooltip (the client's tooltip event, with the local player). */
    public static void markOverCap(Player p, ItemStack s, List<Component> lines) {
        // from the last on: a power's copies over the cap are its last ones on the piece, their lines like its others'
        for (int i : overCap(p, s).reversed()) {
            Component line = socketLine(s, i);
            int at = lines.lastIndexOf(line);
            if (at >= 0) lines.set(at, overCapLine(line));
        }
    }

    /** A stone's line struck through, "over the cap of 3: no effect" after it. */
    private static Component overCapLine(Component line) {
        return Component.empty().append(line.copy().withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.STRIKETHROUGH)).append(" ")
                .append(Component.translatable(K + "socket.over_cap", Build.MAX_COPIES).withStyle(ChatFormatting.RED));
    }

    private static Component line(String key, ChatFormatting style, Object... args) {
        return Component.literal(" ").append(Component.translatable(K + key, args)).withStyle(style);
    }

    /** " ◆ " in the power's colour, then {@code text} in grey. */
    private static MutableComponent stoned(PowerId power, MutableComponent text) {
        return Component.literal(" ").append(Component.literal(STONE).withColor(power.color())).append(" ").append(text.withStyle(ChatFormatting.GRAY));
    }
}

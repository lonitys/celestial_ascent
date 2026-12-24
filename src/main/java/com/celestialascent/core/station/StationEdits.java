package com.celestialascent.core.station;

import com.celestialascent.abyss.Abyss;
import com.celestialascent.armor.SetId;
import com.celestialascent.economy.Coins;
import com.celestialascent.evolution.EvolutionCosts;
import com.celestialascent.evolution.Stages;
import com.celestialascent.evolution.perk.PerkOption;
import com.celestialascent.evolution.perk.Perks;
import com.celestialascent.weapons.Weapons;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * What a station's buttons change on the piece in its base slot (decisions B.1, B.2, D.5–D.7; answer Q9), checked again
 * on the server for every press: the menu still valid (the player beside a standing station), the tab the button belongs
 * to, a piece of evolving gear, the station, the stage, the cost. A refusal is a red line on the action bar naming its
 * reason ({@code message.celestialascent.station.<reason>}; a cost the player cannot pay: Coins.shortfallMessage) and
 * changes nothing. Every edit is made on the slot's own stack, then {@code items.setChanged()} syncs it to every viewer
 * and to the floating item; the clicking player pays. The station's condition (the Sky Altar's night sky) gates its
 * recipes and stage-ups only, never an edit.
 */
public final class StationEdits {
    private StationEdits() {}

    /**
     * Whether perks and sockets of {@code piece} may be changed at a station of type {@code here} (decision D.5): at the
     * station of the piece's own set (Weapons.station) and at the Ascension Altar. The station's condition does not count.
     */
    public static boolean mayEdit(StationType here, ItemStack piece) {
        SetId set = Stages.setOf(piece);
        return set != null && Stages.evolves(piece) && (here == Weapons.station(set) || here == Abyss.ASCENSION);
    }

    /** The station of the piece's own set, where (besides the Ascension Altar) its perks and sockets are changed; null for other items. */
    public static @Nullable StationType home(ItemStack piece) {
        SetId set = Stages.setOf(piece);
        return set == null ? null : Weapons.station(set);
    }

    /** Whether a station of type {@code here} takes the pick of the piece's next stage: it is the station that does that stage-up (decision D.5). */
    public static boolean picksHere(StationType here, ItemStack piece) {
        if (Perks.nextStage(piece) < Perks.FIRST_STAGE) return false;
        EvolutionCosts.Step step = EvolutionCosts.step(piece);
        return step != null && step.station() == here;
    }

    /** A press of a button other than a tab, on the server: checked, then applied; false (and a line on the action bar) when refused. */
    public static boolean click(ServerPlayer p, StationMenu menu, StationBlockEntity be, StationButtons.Button b) {
        Component no = refusalOrEdit(p, menu, be, b);
        if (no != null) {
            p.displayClientMessage(no, true);
            return false;
        }
        be.items.setChanged();
        return true;
    }

    /** The refusal of a press, or null once its edit is made. */
    private static @Nullable Component refusalOrEdit(ServerPlayer p, StationMenu menu, StationBlockEntity be, StationButtons.Button b) {
        if (!menu.stillValid(p)) return refuse("away");
        if (b.needsTab() != menu.tab()) return refuse("wrong_tab");
        ItemStack piece = be.items.getItem(0);
        if (!Stages.evolves(piece)) return refuse("no_piece");
        return switch (b.kind()) {
            case PICK -> pick(be, piece, b.option());
            case CHOOSE -> choose(be, piece, b.stage(), b.option());
            case RECHOOSE -> rechoose(p, be, piece, b.stage(), b.option());
            case TAB, INSERT, REMOVE, CONFIRM_UPGRADE -> refuse("wrong_tab");
        };
    }

    /** The Evolve tab's pick of the next stage's perk (decision B.1): stored at once as that stage's choice; free, changeable. */
    private static @Nullable Component pick(StationBlockEntity be, ItemStack piece, PerkOption option) {
        int next = Perks.nextStage(piece);
        if (next < Perks.FIRST_STAGE) return refuse("no_next_stage");
        if (!picksHere(be.type, piece)) {
            EvolutionCosts.Step step = EvolutionCosts.step(piece);
            return step == null ? refuse("no_next_stage") : refuse("pick_elsewhere", stationName(step.station()));
        }
        Perks.set(piece, next, option);
        return null;
    }

    /** The free choice of a reached stage without one (decision B.2). */
    private static @Nullable Component choose(StationBlockEntity be, ItemStack piece, int stage, PerkOption option) {
        if (!mayEdit(be.type, piece)) return wrongStation(piece);
        if (!Perks.reached(piece, stage)) return refuse("not_reached");
        if (Perks.choice(piece, stage) != PerkOption.NONE) return refuse("already_chosen");
        Perks.set(piece, stage, option);
        return null;
    }

    /** Replacing a reached stage's choice by the other option, for that stage's coins (spec §3.1; decision I.2). */
    private static @Nullable Component rechoose(ServerPlayer p, StationBlockEntity be, ItemStack piece, int stage, PerkOption option) {
        if (!mayEdit(be.type, piece)) return wrongStation(piece);
        if (!Perks.reached(piece, stage)) return refuse("not_reached");
        PerkOption now = Perks.choice(piece, stage);
        if (now == PerkOption.NONE) return refuse("not_chosen");
        if (now == option) return refuse("same_perk");
        long cost = Perks.rechooseCost(stage);
        if (!Coins.canPay(p, cost) || !Coins.charge(p, cost)) return Coins.shortfallMessage(p, cost);
        Perks.set(piece, stage, option);
        return null;
    }

    /** The refusal of an edit at a station of another set, naming the piece's own. */
    static Component wrongStation(ItemStack piece) {
        StationType home = home(piece);
        return refuse("wrong_station", home == null ? Component.literal("?") : stationName(home));
    }

    /** A station's name, as its menu's title. */
    static Component stationName(StationType type) {
        return Component.translatable("container.celestialascent." + type.id);
    }

    static Component refuse(String reason, Object... args) {
        return Component.translatable("message.celestialascent.station." + reason, args).withStyle(ChatFormatting.RED);
    }
}

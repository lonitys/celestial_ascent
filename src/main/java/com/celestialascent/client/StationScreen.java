package com.celestialascent.client;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.core.station.StationBlockEntity;
import com.celestialascent.core.station.StationButtons;
import com.celestialascent.core.station.StationEdits;
import com.celestialascent.core.station.StationLayout;
import com.celestialascent.core.station.StationMenu;
import com.celestialascent.core.station.StationType;
import com.celestialascent.economy.Coins;
import com.celestialascent.evolution.EvolutionCosts;
import com.celestialascent.evolution.Numerals;
import com.celestialascent.evolution.Stages;
import com.celestialascent.evolution.perk.PerkId;
import com.celestialascent.evolution.perk.PerkKind;
import com.celestialascent.evolution.perk.PerkOption;
import com.celestialascent.evolution.perk.Perks;
import com.celestialascent.evolution.socket.PowerId;
import com.celestialascent.evolution.socket.Sockets;
import com.celestialascent.trial.TrialAltarLayout;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * A station's screen: the panel and its three tabs above it (decision D.1; every place is StationLayout's). Evolve is
 * C1's (the slots, the next cost's ghosts, the corner's notes) with a card left of the panel: the next stage's two perks
 * to pick from, free to change, and the note while the stage-up waits for the pick (decision B.1); or, for an upgrade into
 * the next set of a piece with a build, the note that its perks are cleared and its splitters come back, and the confirm
 * (decision B.3). Perks lays an overlay over the machine area (the base slot stays): the stages II to V with two perks
 * each, a reached stage's chosen one highlighted, its other one a re-choice to click and then confirm with the button
 * showing the cost, an empty reached stage chosen with one click, the next stage's pending pick marked, every unreached
 * stage greyed; hovering shows a perk's name, text and state (decision D.3). Sockets shows the piece's open frames: a
 * boss's stone in its colour, its name and Remove with its cost (a boss off the ladder as "Unknown boss", a grey stone,
 * no power, its Remove as any other's); the first empty frame takes the carried splitter on a click, as the sockets fill
 * in order; a frame not open yet says from which stage (decision D.4). A station of another set shows where the piece
 * is edited (decision D.5). Every press is a menu button (StationButtons) the server checks again; the screen reddens what it knows
 * the player cannot pay (the carried coins and the bank, each alone; creative pays nothing), the server decides. An edit
 * press waits for the server's answer (no second edit goes out for the same piece until the piece changed, a refusal came
 * or a second passed), and on the place of the edit before it (StationLayout.EditPlace) for StationLayout.EDIT_GAP_MS
 * after that edit, so a double click sends one press at any latency (a double click on Remove would pay twice; the server
 * refuses a stale removal too), while a quick press on another place goes out once the answer came. A press of the screen's
 * own is no slot click: its release does nothing, and hasClickedOutside counts the tab strip and the card as inside, so a
 * carried stack is never thrown by them; a slot under the card (a narrow screen) still takes its click. A refusal the
 * server sends for a press (on the action bar, which lies under the screen's dimming and the panel) shows in a box of the
 * screen's own for four seconds (ClientSetup.GameEvents hands it over; StationLayout.refusalBox places it). The box is
 * solid to the mouse while it shows: no slot under it is hovered (no highlight, tooltip, click or hotbar key), and a click
 * on it is the screen's own press that dismisses it. A refusal that came just before the screen closed goes to the
 * action bar.
 */
public class StationScreen extends AbstractContainerScreen<StationMenu> {
    private static final ResourceLocation TABS = ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "textures/gui/station_tabs.png");
    private static final int TEXT = 0xFFF2E6C9, HEAD = 0xFFBFB49A, DIM = 0xFF8A8A8A, GOLD = 0xFFFFD966, AMBER = 0xFFFFC060, RED = 0xFFFF8080,
            CYAN = 0xFF9FD8FF;
    /** The stone and name of a socketed boss off the ladder (0xRRGGBB). */
    private static final int UNKNOWN = 0x9A9A9A;
    /** The client's language, as StationLayout's lines take it. */
    private static final TrialAltarLayout.Texts TEXTS = I18n::get;
    private static final int TIP_WIDTH = 180;

    /** The Evolve tab's card: the next stage's pick, or an upgrade's confirm. */
    private enum Card { PICK, CONFIRM }

    /** A perk cell's state in the Perks tab. */
    private enum Cell { CHOSEN, OTHER, FREE, PENDING, LOCKED }

    /** A reached stage's other perk, clicked once: the re-choice the band's button sends (this screen's own, never the server's). */
    private record Candidate(int stage, PerkOption option) {}

    private @Nullable Candidate candidate;
    /** The base as the candidate was clicked for: a change of the piece drops the candidate. */
    private ItemStack candidateBase = ItemStack.EMPTY;
    /** A press this screen took itself (a tab, a cell, the card): its release is no slot click. */
    private boolean ownPress;
    /**
     * The piece as an edit press was sent for: a second edit waits until the server's answer changes it or refuses the
     * press (at most a second).
     */
    private ItemStack sentFor = ItemStack.EMPTY;
    private int sentAge;
    /** When the last edit press went out (Util.getMillis), or StationLayout.NO_EDIT: the next on its place waits StationLayout.EDIT_GAP_MS. */
    private long lastEdit = StationLayout.NO_EDIT;
    /** Where the last edit press went, or null before the first. */
    private @Nullable StationLayout.EditPlace lastPlace;
    /** The last refusal the server sent for a press on this screen, shown in its box until it is REFUSAL_TICKS old; null for none. */
    private @Nullable Component refusal;
    private int refusalAge;
    /** The shown refusal's lines, wrapped to its box once as it came. */
    private List<String> refusalLines = List.of();

    public StationScreen(StationMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        imageWidth = StationLayout.WIDTH;
        imageHeight = menu.type.imageHeight;
        inventoryLabelY = imageHeight - 94;
    }

    private ItemStack base() {
        return menu.getSlot(0).getItem();
    }

    private int theme() {
        return StationLayout.theme(menu.type.id);
    }

    private int cardX() {
        return StationLayout.cardX(leftPos);
    }

    /** The Evolve tab's card: an upgrade's confirm while one waits, else the next stage's pick where that stage is made. */
    private @Nullable Card card() {
        if (menu.tab() != StationButtons.TAB_EVOLVE) return null;
        int wait = menu.waitReason();
        if (wait == StationBlockEntity.WAIT_CONFIRM || wait == StationBlockEntity.WAIT_CONFIRMED) return Card.CONFIRM;
        if (resetsStage()) return null; // an upgrade into the next set runs: no next-stage pick to make (Empire.upgrade clears it)
        return PerkKind.of(base()) != null && StationEdits.picksHere(menu.type, base()) ? Card.PICK : null;
    }

    /**
     * What this screen draws outside its panel, for JEI's overlays to keep off: the tabs' strip and the Evolve card while
     * shown. The refusal box is not among them: JEI gives these areas only to its grids beside the panel (the ingredient
     * list, the bookmarks and their histories), which the box never reaches, and places its centred search bar from the
     * panel's rectangle alone, so an area for the box would move nothing.
     */
    public List<Rect2i> extraAreas() {
        List<Rect2i> out = new ArrayList<>();
        out.add(new Rect2i(leftPos + StationLayout.TAB_X, topPos + StationLayout.TAB_Y, StationLayout.tabsWidth(), StationLayout.TAB_H));
        Card c = card();
        if (c != null) out.add(new Rect2i(leftPos + cardX(), topPos + StationLayout.CARD_Y, StationLayout.CARD_W, StationLayout.cardHeight(c == Card.CONFIRM)));
        return out;
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        if (candidate != null && !ItemStack.matches(candidateBase, base())) candidate = null; // the piece changed under it
        if (!sentFor.isEmpty() && (++sentAge > 20 || !ItemStack.matches(sentFor, base()))) sentFor = ItemStack.EMPTY; // answered, or lost
        if (refusal != null && ++refusalAge >= StationLayout.REFUSAL_TICKS) refusal = null;
    }

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
        g.blit(menu.type.gui, leftPos, topPos, 0, 0, imageWidth, imageHeight, 256, 256);
        drawTabs(g);
        if (menu.tab() == StationButtons.TAB_EVOLVE) {
            int w = Math.round(24 * menu.progress());
            if (w > 0) {
                g.blit(menu.type.gui, leftPos + menu.type.arrow[0], topPos + menu.type.arrow[1], 176, 0, w, 16, 256, 256);
            }
            // Under the slots: the hover highlight, drawn with them, stays on top of a ghost.
            drawGhosts(g);
            drawCard(g, mouseX, mouseY);
            return;
        }
        drawOverlay(g);
        if (menu.tab() == StationButtons.TAB_PERKS) drawPerks(g, mouseX, mouseY);
        else drawSockets(g, mouseX, mouseY);
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        g.drawString(font, title, titleLabelX, titleLabelY, 0xF2E6C9, false);
        g.drawString(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, 0xBFB49A, false);
        if (menu.tab() != StationButtons.TAB_EVOLVE) return; // the overlays take the machine area
        // One note at a time in the corner: an unmet condition first (nothing runs without it), else the upgrade's warning.
        if (!menu.conditionOk() && menu.type.conditionKey() != null) drawNote(g, Component.translatable(menu.type.conditionKey()), 0xFF8080);
        else if (resetsStage()) drawNote(g, Component.translatable("gui.celestialascent.resets_stage"), 0xFFC060);
    }

    // ---- the tabs

    private void drawTabs(GuiGraphics g) {
        int v = theme() * StationLayout.ART_ROW;
        for (int t = 0; t < StationLayout.TABS; t++) {
            int x = leftPos + StationLayout.tabX(t);
            boolean on = t == menu.tab();
            if (on) g.blit(TABS, x, topPos + StationLayout.TAB_ON_Y, StationLayout.ART_TAB_ON_U, v, StationLayout.TAB_W, StationLayout.TAB_ON_H, 256, 256);
            else g.blit(TABS, x, topPos + StationLayout.TAB_OFF_Y, StationLayout.ART_TAB_OFF_U, v, StationLayout.TAB_W, StationLayout.TAB_OFF_H, 256, 256);
            String label = TrialAltarLayout.fit(I18n.get(StationLayout.tabKey(t)), StationLayout.tabTextWidth(), font::width);
            g.drawString(font, label, x + (StationLayout.TAB_W - font.width(label)) / 2,
                    topPos + (on ? StationLayout.TAB_ON_TEXT_Y : StationLayout.TAB_OFF_TEXT_Y), on ? TEXT : DIM, false);
        }
    }

    private void switchTab(int tab) {
        if (tab == menu.tab() || minecraft == null || minecraft.player == null) return;
        int id = StationButtons.tab(tab);
        menu.clickMenuButton(minecraft.player, id); // this screen's menu follows at once
        send(id);                                   // and the server's
        candidate = null;
    }

    // ---- Evolve: the card

    private void drawCard(GuiGraphics g, int mouseX, int mouseY) {
        Card c = card();
        if (c == null) return;
        boolean confirm = c == Card.CONFIRM;
        int th = theme(), x = leftPos + cardX(), y0 = topPos + StationLayout.CARD_Y, h = StationLayout.cardHeight(confirm);
        g.fill(x, y0, x + StationLayout.CARD_W, y0 + h, StationLayout.panelColor(th));
        g.renderOutline(x, y0, StationLayout.CARD_W, h, StationLayout.edgeColor(th));
        int tx = x + StationLayout.CARD_PAD, tw = StationLayout.cardTextWidth(), headY = topPos + StationLayout.cardHeadingY();
        StationLayout.Hit over = StationLayout.cardAt(mouseX - leftPos, mouseY - topPos, cardX(), confirm);
        if (!confirm) {
            ItemStack base = base();
            int next = Perks.nextStage(base);
            g.drawString(font, StationLayout.pickHeading(TEXTS, next), tx, headY, GOLD, false);
            PerkKind kind = PerkKind.of(base);
            PerkOption chosen = Perks.choice(base, next);
            for (int i = 0; i < 2; i++) {
                PerkOption o = StationLayout.OPTIONS.get(i);
                PerkId id = PerkId.of(kind, next, o);
                if (id == null) continue;
                int cy = topPos + StationLayout.pickCellY(i);
                boolean hover = over != null && over.part() == StationLayout.Part.PICK && over.option() == o;
                cell(g, tx, cy, tw, StationLayout.CARD_CELL_H, chosen == o ? Cell.CHOSEN : Cell.OTHER, false, hover);
                g.drawString(font, TrialAltarLayout.fit(I18n.get(id.nameKey()), StationLayout.cardCellTextWidth(), font::width), tx + 3, cy + 2,
                        chosen == o ? TEXT : HEAD, false);
            }
            boolean waits = menu.waitReason() == StationBlockEntity.WAIT_PICK;
            String note = I18n.get(chosen == PerkOption.NONE ? "gui.celestialascent.station.pick_wait" : "gui.celestialascent.station.pick_free");
            lines(g, note, tx, topPos + StationLayout.pickNoteY(), tw, StationLayout.CARD_NOTE_LINES, waits ? AMBER : DIM);
            return;
        }
        g.drawString(font, I18n.get("gui.celestialascent.station.upgrade"), tx, headY, AMBER, false);
        lines(g, I18n.get("gui.celestialascent.station.confirm_note"), tx, topPos + StationLayout.confirmNoteY(), tw, StationLayout.CARD_CONFIRM_LINES, TEXT);
        boolean confirmed = menu.waitReason() == StationBlockEntity.WAIT_CONFIRMED;
        int by = topPos + StationLayout.confirmButtonY();
        boolean hover = !confirmed && over != null && over.part() == StationLayout.Part.CONFIRM;
        g.fill(tx, by, tx + tw, by + StationLayout.CARD_BUTTON_H, confirmed ? 0x22FFFFFF : hover ? 0x88C9A54C : 0x55C9A54C);
        g.renderOutline(tx, by, tw, StationLayout.CARD_BUTTON_H, confirmed ? 0xFF6A6A6A : 0xFFF2D27A);
        String label = TrialAltarLayout.fit(I18n.get(confirmed ? "gui.celestialascent.station.confirmed" : "gui.celestialascent.station.confirm"),
                StationLayout.cardCellTextWidth(), font::width);
        g.drawString(font, label, tx + (tw - font.width(label)) / 2, by + 3, confirmed ? DIM : TEXT, false);
    }

    private boolean clickCard(double x, double y) {
        Card c = card();
        if (c == null) return false;
        boolean confirm = c == Card.CONFIRM;
        StationLayout.Hit hit = StationLayout.cardAt(x, y, cardX(), confirm);
        if (hit == null) return StationLayout.inCard(x, y, cardX(), confirm); // the card's face: taken, and nothing thrown
        if (hit.part() == StationLayout.Part.PICK) {
            if (Perks.choice(base(), Perks.nextStage(base())) != hit.option()) sendEdit(StationButtons.pick(hit.option()), hit);
        } else if (menu.waitReason() == StationBlockEntity.WAIT_CONFIRM) {
            send(StationButtons.CONFIRM_UPGRADE);
        }
        return true;
    }

    private @Nullable List<FormattedCharSequence> cardTip(double x, double y) {
        if (card() != Card.PICK) return null;
        StationLayout.Hit hit = StationLayout.cardAt(x, y, cardX(), false);
        if (hit == null) return null;
        ItemStack base = base();
        PerkId id = PerkId.of(PerkKind.of(base), Perks.nextStage(base), hit.option());
        return id == null ? null : perkLines(id, null);
    }

    // ---- Perks and Sockets: the overlay

    private void drawOverlay(GuiGraphics g) {
        int th = theme(), x = leftPos + StationLayout.OVERLAY_X, y = topPos + StationLayout.OVERLAY_Y;
        g.fill(x, y, x + StationLayout.OVERLAY_W, y + StationLayout.OVERLAY_H, StationLayout.panelColor(th));
        g.renderOutline(x, y, StationLayout.OVERLAY_W, StationLayout.OVERLAY_H, StationLayout.edgeColor(th));
        g.blit(TABS, leftPos + StationLayout.BASE_FRAME_X, topPos + StationLayout.BASE_FRAME_Y, StationLayout.ART_FRAME_U, th * StationLayout.ART_ROW,
                StationLayout.FRAME, StationLayout.FRAME, 256, 256);
    }

    /** The overlay's note instead of its rows: no piece of evolving gear, or a station of another set. Null when the piece is edited here. */
    private @Nullable Component editNote(ItemStack base) {
        if (!Stages.evolves(base) || PerkKind.of(base) == null) return Component.translatable("gui.celestialascent.station.no_piece");
        StationType home = StationEdits.home(base);
        if (home != null && !StationEdits.mayEdit(menu.type, base)) return Component.literal(StationLayout.editHere(TEXTS, home.id));
        return null;
    }

    private void drawOverlayNote(GuiGraphics g, Component note) {
        lines(g, note.getString(), leftPos + StationLayout.NOTE_X, topPos + StationLayout.NOTE_Y, StationLayout.NOTE_W, StationLayout.NOTE_LINES, HEAD);
    }

    // ---- Perks

    private static Cell cellState(ItemStack base, int stage, PerkOption o) {
        PerkOption chosen = Perks.choice(base, stage);
        if (Perks.reached(base, stage)) return chosen == PerkOption.NONE ? Cell.FREE : chosen == o ? Cell.CHOSEN : Cell.OTHER;
        return stage == Perks.nextStage(base) && chosen == o ? Cell.PENDING : Cell.LOCKED;
    }

    private void drawPerks(GuiGraphics g, int mouseX, int mouseY) {
        ItemStack base = base();
        Component note = editNote(base);
        if (note != null) {
            drawOverlayNote(g, note);
            return;
        }
        PerkKind kind = PerkKind.of(base);
        StationLayout.Hit over = StationLayout.perksAt(mouseX - leftPos, mouseY - topPos);
        boolean free = false;
        for (int stage = Perks.FIRST_STAGE; stage <= Stages.MAX_STAGE; stage++) {
            int y = topPos + StationLayout.rowY(stage);
            small(g, Numerals.roman(stage), leftPos + StationLayout.NUMERAL_X, y + 1, Perks.reached(base, stage) ? HEAD : DIM);
            for (PerkOption o : StationLayout.OPTIONS) {
                PerkId id = PerkId.of(kind, stage, o);
                if (id == null) continue;
                Cell state = cellState(base, stage, o);
                free |= state == Cell.FREE;
                boolean cand = candidate != null && candidate.stage() == stage && candidate.option() == o;
                boolean hover = over != null && over.part() == StationLayout.Part.CELL && over.stage() == stage && over.option() == o;
                int x = leftPos + StationLayout.cellX(o);
                cell(g, x, y, StationLayout.CELL_W, StationLayout.ROW_H, state, cand, hover);
                small(g, TrialAltarLayout.fit(I18n.get(id.nameKey()), StationLayout.cellTextWidth(), font::width), x + StationLayout.CELL_TEXT_DX, y + 1, textColor(state, cand));
            }
        }
        int mx = leftPos + StationLayout.MID_X, my = topPos + StationLayout.MID_Y;
        if (candidate != null) {
            long cost = Perks.rechooseCost(candidate.stage());
            boolean hover = over != null && over.part() == StationLayout.Part.RECHOOSE;
            g.fill(mx, my, mx + StationLayout.MID_W, my + StationLayout.MID_H, hover ? 0x557FE6F5 : 0x337FE6F5);
            g.renderOutline(mx, my, StationLayout.MID_W, StationLayout.MID_H, 0xFF7FE6F5);
            String label = TrialAltarLayout.fit(StationLayout.rechooseLabel(TEXTS, Coins.localLanguage.get(), candidate.stage()), StationLayout.midTextWidth(), font::width);
            g.drawString(font, label, mx + (StationLayout.MID_W - font.width(label)) / 2, my + 4, canPay(cost) ? TEXT : RED, false);
        } else {
            smallLines(g, I18n.get(free ? "gui.celestialascent.station.choose_free" : "gui.celestialascent.station.perks_hint"), mx, my + 1,
                    StationLayout.midSmallWidth(), StationLayout.MID_LINES, DIM);
        }
    }

    private boolean clickPerks(double x, double y) {
        ItemStack base = base();
        StationLayout.Hit hit = StationLayout.perksAt(x, y);
        if (hit == null || editNote(base) != null) return false;
        if (hit.part() == StationLayout.Part.RECHOOSE) {
            if (candidate == null) return false;
            // a press the floor drops keeps the candidate: only a sent press, a tab change or a new piece clears it
            if (sendEdit(StationButtons.rechoose(candidate.stage(), candidate.option()),
                    StationLayout.EditPlace.rechoose(candidate.stage(), candidate.option()))) {
                candidate = null;
            }
            return true;
        }
        switch (cellState(base, hit.stage(), hit.option())) {
            case FREE -> sendEdit(StationButtons.choose(hit.stage(), hit.option()), hit);
            case OTHER -> {
                Candidate c = new Candidate(hit.stage(), hit.option());
                candidate = c.equals(candidate) ? null : c;
                candidateBase = base.copy();
            }
            case CHOSEN -> {
                if (candidate != null && candidate.stage() == hit.stage()) candidate = null;
            }
            default -> {
            }
        }
        return true;
    }

    private @Nullable List<FormattedCharSequence> perkTip(double x, double y) {
        ItemStack base = base();
        if (editNote(base) != null) return null;
        StationLayout.Hit hit = StationLayout.perksAt(x, y);
        if (hit == null || hit.part() != StationLayout.Part.CELL) return null;
        PerkId id = PerkId.of(PerkKind.of(base), hit.stage(), hit.option());
        return id == null ? null : perkLines(id, stateLine(base, hit.stage(), hit.option()));
    }

    private static Component stateLine(ItemStack base, int stage, PerkOption o) {
        return switch (cellState(base, stage, o)) {
            case CHOSEN -> Component.translatable("gui.celestialascent.station.state.chosen").withStyle(ChatFormatting.YELLOW);
            case FREE -> Component.translatable("gui.celestialascent.station.state.free").withStyle(ChatFormatting.GREEN);
            case OTHER -> Component.translatable("gui.celestialascent.station.state.rechoose", StationLayout.keepCoins(Coins.format(Perks.rechooseCost(stage))))
                    .withStyle(ChatFormatting.AQUA); // the tooltip wraps it: the amount's "✦" stays with it
            case PENDING -> Component.translatable("gui.celestialascent.station.state.pending", Numerals.roman(stage)).withStyle(ChatFormatting.BLUE);
            case LOCKED -> Component.translatable("gui.celestialascent.station.state.locked", Numerals.roman(stage)).withStyle(ChatFormatting.DARK_GRAY);
        };
    }

    /** A perk's tooltip: its name, its text, then its cell's state when it has one. */
    private List<FormattedCharSequence> perkLines(PerkId id, @Nullable Component state) {
        List<FormattedCharSequence> out = new ArrayList<>();
        out.add(Component.translatable(id.nameKey()).withStyle(ChatFormatting.GOLD).getVisualOrderText());
        out.addAll(font.split(Component.translatable(id.descKey()).withStyle(ChatFormatting.GRAY), TIP_WIDTH));
        if (state != null) out.addAll(font.split(state, TIP_WIDTH));
        return out;
    }

    // ---- Sockets

    private void drawSockets(GuiGraphics g, int mouseX, int mouseY) {
        ItemStack base = base();
        Component note = editNote(base);
        if (note == null && Sockets.open(base) == 0) note = Component.translatable("gui.celestialascent.station.sockets_closed");
        if (note != null) {
            drawOverlayNote(g, note);
            return;
        }
        List<ResourceLocation> filled = Sockets.of(base);
        int open = Sockets.open(base), th = theme();
        StationLayout.Hit over = StationLayout.socketsAt(mouseX - leftPos, mouseY - topPos, filled.size());
        boolean carrying = Sockets.bossOf(menu.getCarried()) != null;
        for (int f = 0; f < Sockets.MAX; f++) {
            int y = topPos + StationLayout.socketY(f), fx = leftPos + StationLayout.SOCKET_FRAME_X, tx = leftPos + StationLayout.SOCKET_TEXT_X;
            g.blit(TABS, fx, y, StationLayout.ART_FRAME_U, th * StationLayout.ART_ROW, StationLayout.FRAME, StationLayout.FRAME, 256, 256);
            if (f >= open) g.fill(fx, y, fx + StationLayout.FRAME, y + StationLayout.FRAME, StationLayout.panelColor(th) & 0xA0FFFFFF); // not open yet: dimmed
            boolean hoverRow = over != null && over.index() == f;
            if (f < filled.size()) {
                ResourceLocation boss = filled.get(f);
                int colour = bossColor(boss);
                g.setColor(((colour >> 16) & 0xFF) / 255f, ((colour >> 8) & 0xFF) / 255f, (colour & 0xFF) / 255f, 1);
                g.blit(TABS, fx + (StationLayout.FRAME - StationLayout.GEM) / 2, y + (StationLayout.FRAME - StationLayout.GEM) / 2, StationLayout.ART_GEM_U,
                        StationLayout.ART_GEM_V, StationLayout.GEM, StationLayout.GEM, 256, 256);
                g.setColor(1, 1, 1, 1);
                small(g, TrialAltarLayout.fit(bossName(boss), StationLayout.socketTextWidth(), font::width), tx, y + 2, 0xFF000000 | colour);
                int ry = y + StationLayout.REMOVE_Y;
                boolean hover = hoverRow && over.part() == StationLayout.Part.REMOVE;
                g.fill(tx, ry, tx + StationLayout.REMOVE_W, ry + StationLayout.REMOVE_H, hover ? 0x44FFFFFF : 0x22FFFFFF);
                small(g, StationLayout.removeLabel(TEXTS, Coins.localLanguage.get()), tx + StationLayout.REMOVE_TEXT_DX, ry + 1, canPay(Sockets.REMOVE_COST) ? TEXT : RED);
            } else if (f == filled.size() && f < open) {
                // the first empty socket, where a splitter goes (Sockets.insert appends): it lights up under a carried splitter
                if (hoverRow && carrying) g.fill(fx + 1, y + 1, fx + StationLayout.FRAME - 1, y + StationLayout.FRAME - 1, 0x55FFFFFF);
                smallLines(g, I18n.get("gui.celestialascent.station.socket_empty"), tx, y + 2, StationLayout.socketTextWidth(), StationLayout.SOCKET_TEXT_LINES,
                        carrying ? TEXT : DIM);
            } else if (f < open) {
                // a later empty socket: the sockets stay filled in order, so it takes no click of its own
                smallLines(g, I18n.get("gui.celestialascent.station.socket_next"), tx, y + 2, StationLayout.socketTextWidth(), StationLayout.SOCKET_TEXT_LINES, DIM);
            } else {
                small(g, StationLayout.lockedLine(TEXTS, f), tx, y + 2, DIM);
            }
        }
    }

    private boolean clickSockets(double x, double y) {
        ItemStack base = base();
        List<ResourceLocation> socketed = Sockets.of(base);
        StationLayout.Hit hit = StationLayout.socketsAt(x, y, socketed.size());
        if (hit == null || editNote(base) != null) return false;
        int f = hit.index(), filled = socketed.size();
        if (f < filled) {
            if (hit.part() != StationLayout.Part.REMOVE) return false;
            // the boss shown there and the sockets seen filled: the server refuses the id once a removal moved them
            sendEdit(StationButtons.remove(f, socketed.get(f), filled), hit);
            return true;
        }
        if (f == filled && f < Sockets.open(base) && !menu.getCarried().isEmpty()) {
            sendEdit(StationButtons.insert(f), hit); // the first empty socket alone, where Sockets.insert puts it
            return true;
        }
        return false;
    }

    private @Nullable List<FormattedCharSequence> socketTip(double x, double y) {
        ItemStack base = base();
        if (editNote(base) != null || Sockets.open(base) == 0) return null;
        List<ResourceLocation> filled = Sockets.of(base);
        StationLayout.Hit hit = StationLayout.socketsAt(x, y, filled.size());
        if (hit == null) return null;
        int f = hit.index();
        List<FormattedCharSequence> out = new ArrayList<>();
        if (f < filled.size()) {
            ResourceLocation boss = filled.get(f);
            out.add(Component.literal(bossName(boss)).withColor(bossColor(boss)).getVisualOrderText());
            PerkKind kind = PerkKind.of(base);
            PowerId power = PowerId.of(boss, kind != null && kind.worn() ? PowerId.Side.ARMOR : PowerId.Side.WEAPON);
            if (power != null) out.addAll(font.split(Component.translatable(power.lineKey()).withStyle(ChatFormatting.GRAY), TIP_WIDTH));
            else out.add(Component.literal(boss.toString()).withStyle(ChatFormatting.DARK_GRAY).getVisualOrderText()); // no power: its id
        } else if (f < Sockets.open(base)) {
            String key = f == filled.size() ? "gui.celestialascent.station.socket_empty" : "gui.celestialascent.station.socket_next";
            out.addAll(font.split(Component.translatable(key).withStyle(ChatFormatting.GRAY), TIP_WIDTH));
        } else {
            out.add(Component.literal(StationLayout.lockedLine(TEXTS, f)).withStyle(ChatFormatting.DARK_GRAY).getVisualOrderText());
        }
        return out;
    }

    /** A socketed boss's name: its entity's for a ladder boss, else "Unknown boss" (a boss no longer on the ladder). */
    private static String bossName(ResourceLocation boss) {
        String key = "entity." + boss.getNamespace() + "." + boss.getPath();
        return Sockets.known(boss) && I18n.exists(key) ? I18n.get(key) : I18n.get("gui.celestialascent.station.unknown_boss");
    }

    /** A socketed boss's colour (CelestialBoss.accentColor) for its stone and name; grey for a boss off the ladder. */
    private static int bossColor(ResourceLocation boss) {
        return Sockets.known(boss) ? CelestialBoss.accentColor(boss.getPath()) : UNKNOWN;
    }

    // ---- shared drawing

    /** A perk cell or a card cell: its fill and outline by state; the candidate outlined in cyan; hovered, brighter. */
    private static void cell(GuiGraphics g, int x, int y, int w, int h, Cell state, boolean candidate, boolean hover) {
        int fill = switch (state) {
            case CHOSEN -> 0x66C9A54C;
            case FREE -> 0x3380C070;
            case PENDING -> 0x335CA0FF;
            case OTHER -> 0x22FFFFFF;
            case LOCKED -> 0;
        };
        if (fill != 0) g.fill(x, y, x + w, y + h, fill);
        if (hover && state != Cell.LOCKED && state != Cell.PENDING) g.fill(x, y, x + w, y + h, 0x22FFFFFF);
        int edge = candidate ? 0xFF7FE6F5 : switch (state) {
            case CHOSEN -> 0xFFF2D27A;
            case FREE -> 0xFF80C070;
            case PENDING -> 0xFF5CA0FF;
            default -> 0;
        };
        if (edge != 0) g.renderOutline(x, y, w, h, edge);
    }

    private static int textColor(Cell state, boolean candidate) {
        if (candidate) return 0xFFFFFFFF;
        return switch (state) {
            case CHOSEN, FREE -> TEXT;
            case OTHER -> HEAD;
            case PENDING -> CYAN;
            case LOCKED -> DIM;
        };
    }

    /** Text at StationLayout's small scale, its top left at (x, y) on the screen. */
    private void small(GuiGraphics g, String text, int x, int y, int color) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(StationLayout.SMALL, StationLayout.SMALL, 1);
        g.drawString(font, text, 0, 0, color, false);
        g.pose().popPose();
    }

    /** Text wrapped to {@code width} pixels, at most {@code maxLines} lines; the last line shown of a text that goes on ends with "…". */
    private List<String> wrap(String text, int width, int maxLines) {
        List<String> out = new ArrayList<>();
        for (FormattedText line : font.getSplitter().splitLines(text, width, Style.EMPTY)) out.add(line.getString());
        if (out.size() > maxLines) {
            out.subList(maxLines, out.size()).clear();
            out.set(maxLines - 1, TrialAltarLayout.cut(out.get(maxLines - 1), width, font::width));
        }
        return out;
    }

    private void lines(GuiGraphics g, String text, int x, int y, int width, int maxLines, int color) {
        List<String> out = wrap(text, width, maxLines);
        for (int i = 0; i < out.size(); i++) g.drawString(font, out.get(i), x, y + i * StationLayout.LINE, color, false);
    }

    /** Small text wrapped to {@code width} unscaled pixels, at most {@code maxLines} lines. */
    private void smallLines(GuiGraphics g, String text, int x, int y, int width, int maxLines, int color) {
        List<String> out = wrap(text, width, maxLines);
        for (int i = 0; i < out.size(); i++) small(g, out.get(i), x, y + i * StationLayout.SMALL_LINE, color);
    }

    /** Whether the viewer pays {@code cost} as Coins.pay takes it: creative, or the carried coins alone, or the bank alone (the menu's data). */
    private boolean canPay(long cost) {
        var p = minecraft == null ? null : minecraft.player;
        return p == null || p.getAbilities().instabuild || Coins.countInventory(p) >= cost || menu.bank() >= cost;
    }

    private void send(int id) {
        if (minecraft != null && minecraft.gameMode != null) minecraft.gameMode.handleInventoryButtonClick(menu.containerId, id);
    }

    /** {@link #sendEdit(int, StationLayout.EditPlace)} at the place the hit {@code at} names. */
    private boolean sendEdit(int id, StationLayout.Hit at) {
        return sendEdit(id, StationLayout.EditPlace.of(at));
    }

    /**
     * Sends an edit press made at {@code place} unless one is still on its way for this very piece, or the last one went to
     * the same place less than StationLayout.EDIT_GAP_MS ago (StationLayout.mayEdit): a double click on Remove would pay
     * twice, even when the first press's answer came before the second click. Whether it went out.
     */
    private boolean sendEdit(int id, StationLayout.EditPlace place) {
        long now = Util.getMillis();
        if (!StationLayout.mayEdit(now, lastEdit, !sentFor.isEmpty() && ItemStack.matches(sentFor, base()), place.equals(lastPlace))) return false;
        lastEdit = now;
        lastPlace = place;
        sentFor = base().copy();
        sentAge = 0;
        send(id);
        return true;
    }

    // ---- a refusal, echoed

    /**
     * Shows a refusal the server sent for a press on this screen (StationEdits sends it to the action bar, which lies under
     * the screen's dimming): in a box of its own, below the panel, above the tabs or over the inventory
     * (StationLayout.refusalBox), for REFUSAL_TICKS, fading over the last REFUSAL_FADE. A new one replaces the old one. It
     * is the server's answer to the press, so the next edit need not wait for another (the time between two edits on one
     * place still holds).
     */
    public void showRefusal(Component message) {
        refusal = message;
        refusalAge = 0;
        // wrapped to the box (at most REFUSAL_LINES, the last one cut with "…" past them; an amount's "✦" kept with it)
        refusalLines = wrap(StationLayout.keepCoins(message.getString()), StationLayout.refusalTextWidth(), StationLayout.REFUSAL_LINES);
        sentFor = ItemStack.EMPTY;
    }

    /** The refusal box while it shows, in the panel's coordinates; null without a refusal. */
    private @Nullable StationLayout.RefusalBox shownBox() {
        return refusal == null ? null : StationLayout.refusalBox(topPos, imageHeight, height, refusalLines.size());
    }

    /** Whether the refusal box shows and covers this point of the screen. */
    private boolean onBox(double mouseX, double mouseY) {
        StationLayout.RefusalBox box = shownBox();
        return box != null && box.contains(mouseX - leftPos, mouseY - topPos);
    }

    /** The box: the station's dark fill, a red frame, the refusal's own red text centred; it fades out by alpha. */
    private void drawRefusal(GuiGraphics g, float partialTick) {
        if (refusal == null) return;
        float left = StationLayout.REFUSAL_TICKS - refusalAge - partialTick;
        int a = Math.round(255 * Mth.clamp(left / StationLayout.REFUSAL_FADE, 0f, 1f));
        if (a < 8) return; // the font draws a colour with an alpha below 4 opaque
        List<String> lines = refusalLines;
        StationLayout.RefusalBox box = StationLayout.refusalBox(topPos, imageHeight, height, lines.size());
        int x = leftPos, y = topPos + box.y(), w = StationLayout.WIDTH;
        TextColor colour = refusal.getStyle().getColor();
        int rgb = colour == null ? 0xFF5555 : colour.getValue();
        g.pose().pushPose();
        // over the slots, their items and their counts (a slot's 100 and the counts' 200: 300, the text a hair above it);
        // under the carried stack (232 and its item's 150) and the tooltips (400)
        g.pose().translate(0, 0, 350);
        g.fill(x, y, x + w, y + box.height(), (a << 24) | (StationLayout.panelColor(theme()) & 0xFFFFFF));
        g.renderOutline(x, y, w, box.height(), (a << 24) | (StationLayout.REFUSAL_FRAME & 0xFFFFFF));
        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i);
            g.drawString(font, line, x + (w - font.width(line)) / 2, y + StationLayout.REFUSAL_PAD + i * StationLayout.LINE, (a << 24) | (rgb & 0xFFFFFF), false);
        }
        g.pose().popPose();
    }

    // ---- the mouse

    /** The refusal box is solid while it shows: a slot under it is not hovered (no highlight, no tooltip, no click, no hotbar key). */
    @Override
    protected boolean isHovering(int x, int y, int width, int height, double mouseX, double mouseY) {
        return !onBox(mouseX, mouseY) && super.isHovering(x, y, width, height, mouseX, mouseY);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (onBox(mouseX, mouseY)) {
            // the box's own press, any button: it moves no stack under it and dismisses the box; its release throws nothing
            refusal = null;
            ownPress = true;
            return true;
        }
        if (button == 0 && clickOwn(mouseX - leftPos, mouseY - topPos)) {
            ownPress = true;
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    private boolean clickOwn(double x, double y) {
        StationLayout.Hit tab = StationLayout.tabAt(x, y);
        if (tab != null) {
            switchTab(tab.index());
            return true;
        }
        if (hoveredSlot != null) return false; // a slot under the card (a narrow screen) takes its own click
        return switch (menu.tab()) {
            case StationButtons.TAB_EVOLVE -> clickCard(x, y);
            case StationButtons.TAB_PERKS -> clickPerks(x, y);
            default -> clickSockets(x, y);
        };
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (ownPress) {
            ownPress = false;
            return true; // the press was this screen's own: its release is no slot click (nor a throw of the carried stack)
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    /** The tab strip (its gaps too, as JEI's extra area) and the Evolve card lie outside the panel: a click there is inside the screen, never a throw. */
    @Override
    protected boolean hasClickedOutside(double mouseX, double mouseY, int guiLeft, int guiTop, int button) {
        double x = mouseX - guiLeft, y = mouseY - guiTop;
        if (StationLayout.inTabStrip(x, y)) return false;
        // the refusal box too, while it shows: a click on it dismisses it and throws nothing
        if (onBox(mouseX, mouseY)) return false;
        Card c = card();
        if (c != null && StationLayout.inCard(x, y, cardX(), c == Card.CONFIRM)) return false;
        return super.hasClickedOutside(mouseX, mouseY, guiLeft, guiTop, button);
    }

    // ---- C1's Evolve tab: the reset warning, the corner's note, the next cost's ghosts

    /** Whether the recipe the slots now match would take the base piece back to stage I (EvolutionCosts.resetsStage). */
    private boolean resetsStage() {
        ItemStack base = menu.getSlot(0).getItem();
        if (base.isEmpty()) return false;
        List<ItemStack> slots = new ArrayList<>();
        for (int i = 1; i <= menu.type.mats.length; i++) slots.add(menu.getSlot(i).getItem());
        return EvolutionCosts.resetsStage(base, menu.type.find(base, slots));
    }

    /**
     * A note (an unmet condition, "Needs the open night sky"; the upgrade's reset warning) in the free corner below the
     * output: right of the lowest material slot, centred, wrapped and ending on the inventory label's line. The GUI art
     * keeps that corner free of specks (tools/art/wave2/gen_guis.py). The title row has no room for it next to the title.
     */
    private void drawNote(GuiGraphics g, Component text, int color) {
        int left = 0;
        for (int[] m : menu.type.mats) left = Math.max(left, m[0] + 18 + 2);
        int right = imageWidth - 8;
        List<FormattedCharSequence> lines = font.split(text, right - left);
        int y = inventoryLabelY - (lines.size() - 1) * StationLayout.LINE;
        for (FormattedCharSequence line : lines) {
            g.drawString(font, line, (left + right - font.width(line)) / 2, y, color, false);
            y += StationLayout.LINE;
        }
    }

    /** What each material slot shows of the next stage's cost now (EvolutionCosts.ghosts), one entry per slot. */
    private List<ItemStack> ghosts() {
        if (minecraft == null || minecraft.level == null) return List.of();
        List<ItemStack> slots = new ArrayList<>();
        for (int i = 1; i <= menu.type.mats.length; i++) slots.add(menu.getSlot(i).getItem());
        return EvolutionCosts.ghosts(menu.type, menu.getSlot(0).getItem(), slots, minecraft.level.getGameTime());
    }

    /**
     * The next stage's cost (EvolutionCosts.ghosts): each still-empty material slot shows what it takes, dimmed, with its
     * count, so a player sees what to bring; the choices of a slot (any listed boss's splitters) take turns. Hovering one
     * names it ({@link #render}).
     */
    private void drawGhosts(GuiGraphics g) {
        List<ItemStack> ghosts = ghosts();
        for (int i = 0; i < ghosts.size(); i++) {
            ItemStack s = ghosts.get(i);
            if (s.isEmpty()) continue;
            int x = leftPos + menu.type.mats[i][0], y = topPos + menu.type.mats[i][1];
            g.renderFakeItem(s, x, y);
            g.pose().pushPose();
            g.pose().translate(0, 0, 200);
            g.fill(x, y, x + 16, y + 16, 0x99403A30);           // dimmed: a cost, not an item in the slot
            if (s.getCount() > 1) {
                String n = String.valueOf(s.getCount());
                g.drawString(font, n, x + 17 - font.width(n), y + 9, 0xFFE0D6B8, true);
            }
            g.pose().popPose();
        }
    }

    /** A refusal younger than StationLayout.REFUSAL_YOUNG goes to the action bar as the screen closes, so it is still read. */
    @Override
    public void removed() {
        super.removed();
        if (refusal != null && refusalAge < StationLayout.REFUSAL_YOUNG && minecraft != null) minecraft.gui.setOverlayMessage(refusal, false);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        drawRefusal(g, partialTick);
        renderTooltip(g, mouseX, mouseY);
        if (!menu.getCarried().isEmpty()) return;
        double x = mouseX - leftPos, y = mouseY - topPos;
        List<FormattedCharSequence> tip;
        if (menu.tab() == StationButtons.TAB_EVOLVE) {
            // A hovered empty material slot showing a ghost: the ghost's own tooltip, as the recipe book names its ghosts.
            if (hoveredSlot != null && !hoveredSlot.hasItem()) {
                List<ItemStack> ghosts = ghosts();
                for (int i = 0; i < ghosts.size(); i++) {
                    if (menu.getSlot(i + 1) == hoveredSlot && !ghosts.get(i).isEmpty()) g.renderTooltip(font, ghosts.get(i), mouseX, mouseY);
                }
            }
            tip = cardTip(x, y);
        } else if (menu.tab() == StationButtons.TAB_PERKS) {
            tip = perkTip(x, y);
        } else {
            tip = socketTip(x, y);
        }
        if (tip != null) g.renderTooltip(font, tip, mouseX, mouseY);
    }
}

package com.celestialascent.client;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.trial.Rush;
import com.celestialascent.trial.TrialAltarLayout;
import com.celestialascent.trial.TrialAltarMenu;
import com.celestialascent.trial.TrialRecords;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static com.celestialascent.trial.TrialAltarLayout.*;

/**
 * The Trial Altar's screen (B2b decision G): choose a rush and a tier, see the cost, the rewards and the best times,
 * start. The four rushes are buttons (a locked one greyed, its condition as its tooltip, and in the cost's place while it
 * is the one shown: with every rush locked the screen opens on the first); the chosen one is outlined in gold. The tier
 * goes from I to the rush's cap. The cost (red when the inventory cannot pay it) and the splitters come from {@link Rush}
 * on the client, the coins, first wins and best times from the menu's data. Start sends the rush and tier as a menu
 * button; the server checks everything again, so the screen greys it only for what it knows: the Trial off, a run going
 * at this altar, a locked rush. Places and line counts are {@link TrialAltarLayout}'s, and so is the composition of the
 * cost, first-win, each-win and best-time lines (the fit test measures the same strings); a line too long for its place
 * ends with "…", and a best time whose names were cut shows them all as its tooltip. The menu's data is a snapshot taken
 * when the menu opened (TrialAltarMenu.Data): the screen does not follow later changes, the server checks Start again.
 */
public class TrialAltarScreen extends AbstractContainerScreen<TrialAltarMenu> {
    private static final ResourceLocation BG = ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "textures/gui/trial_altar.png");
    private static final int TEXT = 0xF2E6C9, DIM = 0x9A9A9A, GOLD = 0xFFD966, HEAD = 0xBFB49A, RED = 0xFF8080, OUTLINE = 0xFFF2D27A;
    private Button left, right, start;
    private Rush rush = Rush.TITANS;
    private int tier = 1;
    /** The full names of each best time shown cut this frame (null where they fit), for the tooltip. */
    private final String[] cutNames = new String[TrialRecords.KEEP];

    public TrialAltarScreen(TrialAltarMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        imageWidth = WIDTH;
        imageHeight = HEIGHT;
        for (Rush r : Rush.values()) {
            if (menu.data.rush(r).unlocked()) {
                rush = r;
                break;
            }
        }
    }

    @Override
    protected void init() {
        super.init();
        for (Rush r : Rush.values()) {
            Button b = Button.builder(r.title(), btn -> select(r)).bounds(leftPos + rushX(r), topPos + rushY(r), RUSH_W, RUSH_H).build();
            TrialAltarMenu.RushInfo info = menu.data.rush(r);
            if (!info.unlocked()) {
                b.active = false;
                b.setTooltip(Tooltip.create(info.condition()));
            }
            addRenderableWidget(b);
        }
        left = addRenderableWidget(Button.builder(Component.literal("<"), btn -> setTier(tier - 1))
                .bounds(leftPos + TIER_X, topPos + TIER_Y, ARROW_W, ARROW_H).build());
        right = addRenderableWidget(Button.builder(Component.literal(">"), btn -> setTier(tier + 1))
                .bounds(leftPos + TIER_X + TIER_W - ARROW_W, topPos + TIER_Y, ARROW_W, ARROW_H).build());
        start = addRenderableWidget(Button.builder(Component.translatable("trial.celestialascent.menu.start"), btn -> {
            if (minecraft != null && minecraft.gameMode != null) {
                minecraft.gameMode.handleInventoryButtonClick(menu.containerId, TrialAltarMenu.button(rush, AscensionTier.of(tier)));
            }
        }).bounds(leftPos + START_X, topPos + START_Y, START_W, START_H).build());
        updateButtons();
    }

    /** The highest tier the player may choose for the shown rush (at least I). */
    private int cap() {
        return Math.max(1, menu.data.rush(rush).cap());
    }

    private void select(Rush r) {
        rush = r;
        setTier(tier);
    }

    /** The tier within I to the shown rush's cap. */
    private void setTier(int t) {
        tier = Math.max(1, Math.min(cap(), t));
        updateButtons();
    }

    /**
     * The arrows within I to the cap; Start greyed for what the screen knows refuses it (the server checks the rest).
     * Called when the rush or the tier changes: the menu's data is the snapshot taken at the opening, so nothing else
     * changes what these show (no per-tick update).
     */
    private void updateButtons() {
        left.active = tier > 1;
        right.active = tier < cap();
        start.active = menu.data.enabled() && !menu.data.running() && menu.data.rush(rush).unlocked();
    }

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
        g.blit(BG, leftPos, topPos, 0, 0, imageWidth, imageHeight, 256, 256);
        g.renderOutline(leftPos + rushX(rush) - 1, topPos + rushY(rush) - 1, RUSH_W + 2, RUSH_H + 2, OUTLINE); // the chosen rush
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        g.drawString(font, title, titleLabelX, titleLabelY, TEXT, false);
        AscensionTier t = AscensionTier.of(tier);
        Component tierLine = t.title();
        g.drawString(font, tierLine, TIER_X + TIER_W / 2 - font.width(tierLine) / 2, TIER_Y + 3, TEXT, false);
        TrialAltarMenu.RushInfo info = menu.data.rush(rush);
        // The best times of the chosen tier, on the right (also with the Trial off: they stay the server's records). The
        // heading names the tier by its numeral only: "Bestzeiten (Stufe IV · Bedrängend)" would not fit the column.
        small(g, Component.translatable("trial.celestialascent.menu.best", Component.translatable("ascension.celestialascent.tier_plain", t.roman())),
                RIGHT_X, bestY(-1), HEAD, 1);
        List<TrialRecords.Entry> best = info.best().size() >= t.number ? info.best().get(t.number - 1) : List.of();
        if (best.isEmpty()) small(g, Component.translatable("trial.celestialascent.menu.best_none"), RIGHT_X, bestY(0), DIM, 1);
        Arrays.fill(cutNames, null);
        for (int i = 0; i < Math.min(best.size(), TrialRecords.KEEP); i++) {
            TrialRecords.Entry e = best.get(i);
            String line = TrialAltarLayout.bestLine(TEXTS, i + 1, TrialRecords.time(e.ticks()).getString(), e.names(), smallTextWidth(), font::width);
            if (line.endsWith(TrialAltarLayout.ELLIPSIS)) cutNames[i] = String.join(", ", e.names()); // its names cut: all of them on hover
            small(g, Component.literal(line), RIGHT_X, bestY(i), TEXT, 1);
        }
        if (!menu.data.enabled()) {
            small(g, Component.translatable("trial.celestialascent.menu.off"), LEFT_X, TEXT_Y, RED, OFF_LINES);
            return;
        }
        if (info.unlocked()) {
            boolean pays = minecraft == null || minecraft.player == null || rush.canPay(minecraft.player, t);
            small(g, Component.literal(TrialAltarLayout.costLine(TEXTS, rush, t)), LEFT_X, TEXT_Y, pays ? TEXT : RED, COST_LINES);
        } else { // every rush locked: the first is shown, with what opens it
            small(g, info.condition(), LEFT_X, TEXT_Y, RED, CONDITION_LINES);
        }
        boolean won = (info.firstWins() & (1 << t.number)) != 0;
        small(g, won ? Component.translatable("trial.celestialascent.menu.first_done") : Component.literal(TrialAltarLayout.firstLine(TEXTS, rush)),
                LEFT_X, firstY(), won ? DIM : GOLD, FIRST_LINES);
        small(g, Component.literal(TrialAltarLayout.eachLine(TEXTS, com.celestialascent.economy.Coins.localLanguage.get(), rush, t, info.coins())), LEFT_X, eachY(), TEXT, EACH_LINES);
        if (menu.data.running()) { // across the screen: the German line is wider than a column
            small(g, Component.translatable("trial.celestialascent.menu.running"), LEFT_X, runningY(), GOLD, 1, wideTextWidth());
        }
    }

    /** The client's language, as TrialAltarLayout's lines take it. */
    private static final TrialAltarLayout.Texts TEXTS = I18n::get;

    /** Small text wrapped to a column, at most {@code maxLines} lines. */
    private void small(GuiGraphics g, Component text, int x, int y, int color, int maxLines) {
        small(g, text, x, y, color, maxLines, smallTextWidth());
    }

    /**
     * Small text wrapped to {@code width} unscaled pixels, at most {@code maxLines} lines; the last line shown of a text
     * that goes on ends with "…" (a modded language's longer text is never cut silently), as does a single line too long.
     */
    private void small(GuiGraphics g, Component text, int x, int y, int color, int maxLines, int width) {
        List<String> lines = new ArrayList<>();
        if (maxLines == 1) {
            lines.add(TrialAltarLayout.fit(text.getString(), width, font::width));
        } else {
            for (FormattedText line : font.getSplitter().splitLines(text, width, Style.EMPTY)) lines.add(line.getString());
            if (lines.size() > maxLines) {
                lines.subList(maxLines, lines.size()).clear();
                lines.set(maxLines - 1, TrialAltarLayout.cut(lines.get(maxLines - 1), width, font::width));
            }
        }
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(SMALL, SMALL, 1);
        for (int i = 0; i < lines.size(); i++) g.drawString(font, lines.get(i), 0, i * font.lineHeight, color, false);
        g.pose().popPose();
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        renderTooltip(g, mouseX, mouseY);
        int x = mouseX - leftPos - RIGHT_X;
        for (int i = 0; i < cutNames.length; i++) { // a best time whose names were cut: all of them
            int y = mouseY - topPos - bestY(i);
            if (cutNames[i] != null && x >= 0 && x < COLUMN_W && y >= 0 && y < SMALL_LINE) {
                g.renderTooltip(font, font.split(Component.literal(cutNames[i]), 200), mouseX, mouseY);
            }
        }
    }
}

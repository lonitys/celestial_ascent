package com.celestialascent.client;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.economy.Coins;
import com.celestialascent.trial.Rush;
import com.celestialascent.trial.TrialAltarMenu;
import com.celestialascent.trial.TrialRecords;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.player.Inventory;

import java.util.List;

import static com.celestialascent.trial.TrialAltarLayout.*;

/**
 * The Trial Altar's screen (B2b decision G): choose a rush and a tier, see the cost, the rewards and the best times,
 * start. The four rushes are buttons (a locked one greyed, its condition as its tooltip, and in the cost's place while it
 * is the one shown: with every rush locked the screen opens on the first); the chosen one is outlined in gold. The tier
 * goes from I to the rush's cap. The cost (red when the inventory cannot pay it) and the splitters come from {@link Rush}
 * on the client, the coins, first wins and best times from the menu's data. Start sends the rush and tier as a menu
 * button; the server checks everything again, so the screen greys it only for what it knows: the Trial off, a run going
 * at this altar, a locked rush. Places and line counts are {@link com.celestialascent.trial.TrialAltarLayout}'s.
 */
public class TrialAltarScreen extends AbstractContainerScreen<TrialAltarMenu> {
    private static final ResourceLocation BG = ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "textures/gui/trial_altar.png");
    private static final int TEXT = 0xF2E6C9, DIM = 0x9A9A9A, GOLD = 0xFFD966, HEAD = 0xBFB49A, RED = 0xFF8080, OUTLINE = 0xFFF2D27A;
    private Button left, right, start;
    private Rush rush = Rush.TITANS;
    private int tier = 1;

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
        left = addRenderableWidget(Button.builder(Component.literal("<"), btn -> tier = Math.max(1, tier - 1))
                .bounds(leftPos + TIER_X, topPos + TIER_Y, ARROW_W, ARROW_H).build());
        right = addRenderableWidget(Button.builder(Component.literal(">"), btn -> tier = Math.min(cap(), tier + 1))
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
        tier = Math.min(tier, cap());
        updateButtons();
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        updateButtons();
    }

    /** The arrows within I to the cap; Start greyed for what the screen knows refuses it (the server checks the rest). */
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
        for (int i = 0; i < Math.min(best.size(), TrialRecords.KEEP); i++) {
            TrialRecords.Entry e = best.get(i);
            small(g, Component.translatable("trial.celestialascent.menu.best_line", i + 1, TrialRecords.time(e.ticks()), String.join(", ", e.names())),
                    RIGHT_X, bestY(i), TEXT, 1);
        }
        if (!menu.data.enabled()) {
            small(g, Component.translatable("trial.celestialascent.menu.off"), LEFT_X, TEXT_Y, RED, OFF_LINES);
            return;
        }
        if (info.unlocked()) {
            boolean pays = minecraft == null || minecraft.player == null || rush.canPay(minecraft.player, t);
            small(g, Component.translatable("trial.celestialascent.menu.cost", costText(t)), LEFT_X, TEXT_Y, pays ? TEXT : RED, COST_LINES);
        } else { // every rush locked: the first is shown, with what opens it
            small(g, info.condition(), LEFT_X, TEXT_Y, RED, CONDITION_LINES);
        }
        boolean won = (info.firstWins() & (1 << t.number)) != 0;
        small(g, won ? Component.translatable("trial.celestialascent.menu.first_done")
                : Component.translatable("trial.celestialascent.menu.first", Component.translatable("trial.celestialascent.rush." + rush.key() + ".trophy"),
                Component.translatable("item.celestialascent.trial_star")), LEFT_X, firstY(), won ? DIM : GOLD, FIRST_LINES);
        small(g, Component.translatable("trial.celestialascent.menu.each", eachText(t, info)), LEFT_X, eachY(), TEXT, EACH_LINES);
        if (menu.data.running()) { // across the screen: the German line is wider than a column
            small(g, Component.translatable("trial.celestialascent.menu.running"), LEFT_X, runningY(), GOLD, 1, wideTextWidth());
        }
    }

    /** "10 Ascension Seals, 3 splitters of each boss" (Rush's cost, on the client). */
    private MutableComponent costText(AscensionTier t) {
        MutableComponent out = Component.translatable("trial.celestialascent.cost.seals", rush.seals());
        int each = rush.splittersPerBoss(t);
        if (each > 0) out.append(", ").append(splitters(each));
        return out;
    }

    /** "3 splitters of each boss, 585,000 ✦"; tier I the coins only. */
    private MutableComponent eachText(AscensionTier t, TrialAltarMenu.RushInfo info) {
        int each = rush.splitterReward(t);
        MutableComponent out = Component.empty();
        if (each > 0) out.append(splitters(each)).append(", ");
        return out.append(Coins.format(info.coins()));
    }

    private static Component splitters(int n) {
        return n == 1 ? Component.translatable("trial.celestialascent.menu.each_splitter") : Component.translatable("trial.celestialascent.menu.each_splitters", n);
    }

    /** Small text wrapped to a column, at most {@code maxLines} lines (the last cut to fit). */
    private void small(GuiGraphics g, Component text, int x, int y, int color, int maxLines) {
        small(g, text, x, y, color, maxLines, smallTextWidth());
    }

    /** Small text wrapped to {@code width} unscaled pixels, at most {@code maxLines} lines (one line: cut to fit). */
    private void small(GuiGraphics g, Component text, int x, int y, int color, int maxLines, int width) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(SMALL, SMALL, 1);
        List<FormattedCharSequence> lines = font.split(maxLines == 1 ? font.substrByWidth(text, width) : text, width);
        for (int i = 0; i < Math.min(maxLines, lines.size()); i++) g.drawString(font, lines.get(i), 0, i * font.lineHeight, color, false);
        g.pose().popPose();
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        renderTooltip(g, mouseX, mouseY);
    }
}

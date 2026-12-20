package com.celestialascent.client;

import com.celestialascent.core.station.StationMenu;
import com.celestialascent.evolution.EvolutionCosts;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

public class StationScreen extends AbstractContainerScreen<StationMenu> {
    public StationScreen(StationMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        imageWidth = 176;
        imageHeight = menu.type.imageHeight;
        inventoryLabelY = imageHeight - 94;
    }

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
        g.blit(menu.type.gui, leftPos, topPos, 0, 0, imageWidth, imageHeight, 256, 256);
        int w = Math.round(24 * menu.progress());
        if (w > 0) {
            g.blit(menu.type.gui, leftPos + menu.type.arrow[0], topPos + menu.type.arrow[1], 176, 0, w, 16, 256, 256);
        }
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        g.drawString(font, title, titleLabelX, titleLabelY, 0xF2E6C9, false);
        g.drawString(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, 0xBFB49A, false);
        // One note at a time in the corner: an unmet condition first (nothing runs without it), else the upgrade's warning.
        if (!menu.conditionOk() && menu.type.conditionKey() != null) drawNote(g, Component.translatable(menu.type.conditionKey()), 0xFF8080);
        else if (resetsStage()) drawNote(g, Component.translatable("gui.celestialascent.resets_stage"), 0xFFC060);
        drawGhosts(g);
    }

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
        int y = inventoryLabelY - (lines.size() - 1) * LINE;
        for (FormattedCharSequence line : lines) {
            g.drawString(font, line, (left + right - font.width(line)) / 2, y, color, false);
            y += LINE;
        }
    }

    /**
     * The next stage's cost (EvolutionCosts.ghosts): each still-empty material slot shows what it takes, dimmed, with its
     * count, so a player sees what to bring; the choices of a slot (any listed boss's splitters) take turns.
     */
    private void drawGhosts(GuiGraphics g) {
        if (minecraft == null || minecraft.level == null) return;
        List<ItemStack> slots = new ArrayList<>();
        for (int i = 1; i <= menu.type.mats.length; i++) slots.add(menu.getSlot(i).getItem());
        List<ItemStack> ghosts = EvolutionCosts.ghosts(menu.type, menu.getSlot(0).getItem(), slots, minecraft.level.getGameTime());
        for (int i = 0; i < ghosts.size(); i++) {
            ItemStack s = ghosts.get(i);
            if (s.isEmpty()) continue;
            int x = menu.type.mats[i][0], y = menu.type.mats[i][1];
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

    private static final int LINE = 9;

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        renderTooltip(g, mouseX, mouseY);
    }
}

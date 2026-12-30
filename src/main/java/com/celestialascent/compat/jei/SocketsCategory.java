package com.celestialascent.compat.jei;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.ascension.AscensionItems;
import com.celestialascent.evolution.build.BuildTooltip;
import com.celestialascent.evolution.socket.PowerId;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import java.util.List;

/**
 * JEI's "Sockets" (spec §5.3, decision J.4): one page a ladder boss ({@link SocketsLayout}): its splitter as the input (a
 * looked-up splitter finds its boss's page: the splitters are JEI subtypes by boss), its stone and name, what it gives in
 * an armour piece's socket and in a weapon's (a bow's or crossbow's apart where it differs), a note on sockets. The five
 * stations are its catalysts (the plugin).
 */
final class SocketsCategory implements IRecipeCategory<PowerId> {
    static final RecipeType<PowerId> TYPE = RecipeType.create(CelestialAscent.MODID, "sockets", PowerId.class);

    private static final int TEXT = 0xFF404040, NOTE = 0xFF606060;
    private static final float SMALL = SocketsLayout.SMALL;

    private final IDrawable icon;
    private final Component title = Component.translatable("jei.celestialascent.sockets");

    SocketsCategory(IGuiHelper gui) {
        this.icon = gui.createDrawableItemLike(AscensionItems.SPLITTER.get());
    }

    @Override
    public RecipeType<PowerId> getRecipeType() {
        return TYPE;
    }

    @Override
    public Component getTitle() {
        return title;
    }

    @Override
    public IDrawable getIcon() {
        return icon;
    }

    @Override
    public int getWidth() {
        return SocketsLayout.WIDTH;
    }

    @Override
    public int getHeight() {
        return SocketsLayout.HEIGHT;
    }

    @Override
    public void setRecipe(IRecipeLayoutBuilder builder, PowerId armor, IFocusGroup focuses) {
        builder.addSlot(RecipeIngredientRole.INPUT, SocketsLayout.SLOT_X, SocketsLayout.SLOT_Y).setStandardSlotBackground()
                .addItemStack(AscensionItems.splitter(armor.boss(), 1));
    }

    @Override
    public void draw(PowerId armor, IRecipeSlotsView slots, GuiGraphics g, double mouseX, double mouseY) {
        Font font = Minecraft.getInstance().font;
        g.drawString(font, BuildTooltip.STONE, SocketsLayout.STONE_X, SocketsLayout.NAME_Y, 0xFF000000 | armor.color(), true);
        g.drawString(font, Component.translatable("entity.celestialascent." + armor.bossPath), SocketsLayout.NAME_X, SocketsLayout.NAME_Y, TEXT, false);
        int wrap = SocketsLayout.textWrap();
        float y = block(g, font, Component.translatable(SocketsLayout.ARMOR_KEY, Component.translatable(armor.lineKey())), SocketsLayout.TEXT_TOP, wrap, TEXT);
        PowerId weapon = armor.other();
        y = block(g, font, Component.translatable(SocketsLayout.WEAPON_KEY, Component.translatable(weapon.lineKey())), y + SocketsLayout.GAP * SMALL, wrap, TEXT);
        if (!weapon.rangedLineKey().equals(weapon.lineKey())) {
            y = block(g, font, Component.translatable(SocketsLayout.RANGED_KEY, Component.translatable(weapon.rangedLineKey())), y + SocketsLayout.GAP * SMALL, wrap, TEXT);
        }
        block(g, font, Component.translatable(SocketsLayout.NOTE_KEY), y + SocketsLayout.GAP * SMALL, wrap, NOTE);
    }

    /** A block of small text from (TEXT_X, y), wrapped at {@code wrap} font pixels; where it ends. */
    private static float block(GuiGraphics g, Font font, Component text, float y, int wrap, int color) {
        List<FormattedCharSequence> lines = font.split(text, wrap);
        g.pose().pushPose();
        g.pose().translate(SocketsLayout.TEXT_X, y, 0);
        g.pose().scale(SMALL, SMALL, 1);
        int dy = 0;
        for (FormattedCharSequence line : lines) {
            g.drawString(font, line, 0, dy, color, false);
            dy += font.lineHeight;
        }
        g.pose().popPose();
        return y + lines.size() * font.lineHeight * SMALL;
    }
}

package com.celestialascent.compat.jei;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.ascension.AscensionItems;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.boss.difficulty.BossReference;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.builder.ITooltipBuilder;
import mezz.jei.api.gui.builder.IRecipeSlotBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * JEI's "Ascension Tiers" (B2a spec §4): one page per tier II to V ({@link AscensionLayout}). Left, what a summon costs on
 * top of its offering (the seal; from tier III the boss's splitters); right, what a win pays (the splitters each win, the
 * trophy the first time). The boss slots cycle through every boss of the ladder together, so one page shows one boss's
 * splitters and trophy at a time (a looked-up splitter or trophy holds them on its boss). Between them the tier's name over
 * JEI's arrow; below, its health and damage (the shipped table, as the Codex: never the server's config) and what it adds.
 */
final class AscensionCategory implements IRecipeCategory<AscensionTier> {
    static final RecipeType<AscensionTier> TYPE = RecipeType.create(CelestialAscent.MODID, "ascension", AscensionTier.class);

    private static final int WIDTH = AscensionLayout.WIDTH, HEIGHT = AscensionLayout.HEIGHT;
    private static final int TEXT = 0xFF404040;
    /** What the tier adds: a dark red, as the summon page's fight lines. */
    private static final int ADDS = 0xFF7A2E2E;
    private static final float SMALL = AscensionLayout.SMALL;

    private final IDrawable icon, arrow;
    private final Component title = Component.translatable("jei.celestialascent.ascension");

    AscensionCategory(IGuiHelper gui) {
        this.icon = gui.createDrawableItemLike(AscensionItems.SEAL.get());
        this.arrow = gui.getRecipeArrow();
    }

    /** The pages: tiers II to V. */
    static List<AscensionTier> recipes() {
        return AscensionLayout.TIERS;
    }

    /** Each boss's splitter, {@code count} of it, in ladder order (also the plugin's info page). */
    static List<ItemStack> splitters(int count) {
        List<ItemStack> out = new ArrayList<>();
        for (String boss : BossReference.BOSSES) out.add(AscensionItems.splitter(ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, boss), count));
        return out;
    }

    /** Each boss's trophy of a tier, in ladder order (also the plugin's info page). */
    static List<ItemStack> trophies(AscensionTier t) {
        List<ItemStack> out = new ArrayList<>();
        for (String boss : BossReference.BOSSES) out.add(AscensionItems.trophy(ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, boss), t));
        return out;
    }

    @Override
    public RecipeType<AscensionTier> getRecipeType() {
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
        return WIDTH;
    }

    @Override
    public int getHeight() {
        return HEIGHT;
    }

    @Override
    public void setRecipe(IRecipeLayoutBuilder builder, AscensionTier t, IFocusGroup focuses) {
        Component cost = Component.translatable("jei.celestialascent.ascension.cost").withStyle(ChatFormatting.GOLD);
        builder.addSlot(RecipeIngredientRole.INPUT, AscensionLayout.LEFT_X, AscensionLayout.ROW0).setStandardSlotBackground()
                .addItemStack(new ItemStack(AscensionItems.SEAL.get(), t.seals()))
                .addRichTooltipCallback((view, tooltip) -> tooltip.add(cost));
        List<IRecipeSlotBuilder> bosses = new ArrayList<>();
        if (t.splitters() > 0) {
            bosses.add(builder.addSlot(RecipeIngredientRole.INPUT, AscensionLayout.LEFT_X, AscensionLayout.ROW1).setStandardSlotBackground()
                    .addItemStacks(splitters(t.splitters()))
                    .addRichTooltipCallback((view, tooltip) -> tooltip.add(cost)));
        }
        bosses.add(builder.addSlot(RecipeIngredientRole.OUTPUT, AscensionLayout.RIGHT_X, AscensionLayout.ROW0).setStandardSlotBackground()
                .addItemStacks(splitters(t.splitterReward()))
                .addRichTooltipCallback((view, tooltip) -> tooltip.add(
                        Component.translatable("jei.celestialascent.ascension.each_win").withStyle(ChatFormatting.GOLD))));
        bosses.add(builder.addSlot(RecipeIngredientRole.OUTPUT, AscensionLayout.RIGHT_X, AscensionLayout.ROW1).setStandardSlotBackground()
                .addItemStacks(trophies(t))
                .addRichTooltipCallback((view, tooltip) -> tooltip.add(
                        Component.translatable("jei.celestialascent.ascension.first_win").withStyle(ChatFormatting.GOLD))));
        // One boss at a time on every boss slot (each holds every boss of the ladder in the same order).
        builder.createFocusLink(bosses.toArray(IRecipeSlotBuilder[]::new));
    }

    /** Hovering the stats line says they are the shipped defaults (a server's config may change them). */
    @Override
    public void getTooltip(ITooltipBuilder tooltip, AscensionTier t, IRecipeSlotsView slots, double mouseX, double mouseY) {
        Font font = Minecraft.getInstance().font;
        int lines = font.split(stats(t), AscensionLayout.textWrap()).size();
        if (AscensionLayout.overStats(mouseX, mouseY, lines)) tooltip.add(Component.translatable("jei.celestialascent.ascension.defaults"));
    }

    private static Component stats(AscensionTier t) {
        int i = t.number - 2;
        return Component.translatable("jei.celestialascent.ascension.stats",
                Math.round(AscensionTier.DEFAULT_HEALTH.get(i) * 100), Math.round(AscensionTier.DEFAULT_DAMAGE.get(i) * 100));
    }

    @Override
    public void draw(AscensionTier t, IRecipeSlotsView slots, GuiGraphics g, double mouseX, double mouseY) {
        Font font = Minecraft.getInstance().font;
        int middle = AscensionLayout.middleWidth(), wrap = AscensionLayout.textWrap();
        Component name = t.title();
        g.drawString(font, name, AscensionLayout.MIDDLE_X0 + (middle - font.width(name)) / 2, AscensionLayout.TITLE_Y, TEXT, false);
        arrow.draw(g, AscensionLayout.ARROW_X, AscensionLayout.ARROW_Y);
        // Below the slots: its health and damage, then what it adds, each reinforcement a little apart (AscensionLayout.textBottom).
        List<FormattedCharSequence> lines = font.split(stats(t), wrap);
        small(g, font, lines, AscensionLayout.TEXT_X, AscensionLayout.TEXT_TOP, wrap, TEXT);
        float y = AscensionLayout.TEXT_TOP + lines.size() * font.lineHeight * SMALL;
        for (String key : AscensionLayout.addsKeys(t)) {
            y += AscensionLayout.GAP * SMALL;
            lines = font.split(Component.translatable(key), wrap);
            small(g, font, lines, AscensionLayout.TEXT_X, y, wrap, ADDS);
            y += lines.size() * font.lineHeight * SMALL;
        }
    }

    /** Lines in small text, each centred in a column {@code wrap} font pixels wide that starts at (x, y). */
    private static void small(GuiGraphics g, Font font, List<FormattedCharSequence> lines, float x, float y, int wrap, int color) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(SMALL, SMALL, 1);
        int dy = 0;
        for (FormattedCharSequence line : lines) {
            g.drawString(font, line, (wrap - font.width(line)) / 2, dy, color, false);
            dy += font.lineHeight;
        }
        g.pose().popPose();
    }
}

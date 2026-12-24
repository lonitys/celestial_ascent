package com.celestialascent.compat.jei;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.BossDrops;
import com.celestialascent.boss.BossSummons;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.stars.Stars;
import com.mojang.logging.LogUtils;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.builder.ITooltipBuilder;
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
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.slf4j.Logger;

import java.util.List;
import java.util.Optional;

/**
 * Boss summoning: the altar or throne and the offering on the left, the boss turning slowly in the
 * middle (its tooltip gives health and where to find it), its drops on the right. Below its name: where to
 * go, then how the fight goes (the minions that come with it, and what exhausts it).
 */
final class SummonCategory implements IRecipeCategory<BossSummons.Summon> {
    static final RecipeType<BossSummons.Summon> TYPE = RecipeType.create(CelestialAscent.MODID, "summon", BossSummons.Summon.class);

    /** The layout's numbers ({@link SummonLayout}: GuideTests checks the longest page fits). */
    private static final int WIDTH = SummonLayout.WIDTH, HEIGHT = SummonLayout.HEIGHT;
    private static final int BOX_X0 = SummonLayout.BOX_X0, BOX_X1 = SummonLayout.BOX_X1, BOX_Y0 = SummonLayout.BOX_Y0, BOX_Y1 = SummonLayout.BOX_Y1;
    private static final int TEXT = 0xFF404040;
    /** The fight lines (minions, exhaustion): a dark red, set apart from where to go. */
    private static final int FIGHT = 0xFF7A2E2E;
    private static final float SMALL = SummonLayout.SMALL;
    private static final Logger LOGGER = LogUtils.getLogger();

    private final IDrawable icon;
    private final Component title = Component.translatable("jei.celestialascent.summon");

    SummonCategory(IGuiHelper gui) {
        this.icon = gui.createDrawableItemLike(Stars.SERAPH_ALTAR.get());
    }

    @Override
    public RecipeType<BossSummons.Summon> getRecipeType() {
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
    public void setRecipe(IRecipeLayoutBuilder builder, BossSummons.Summon s, IFocusGroup focuses) {
        for (int i = 0; i < s.inputs().size(); i++) {
            builder.addSlot(RecipeIngredientRole.INPUT, 4, 10 + i * 20).setStandardSlotBackground().addItemStack(s.inputs().get(i).get());
        }
        List<BossDrops.Drop> drops = BossSummons.drops(s);
        for (int i = 0; i < drops.size(); i++) {
            BossDrops.Drop d = drops.get(i);
            builder.addSlot(RecipeIngredientRole.OUTPUT, WIDTH - 37 + (i % 2) * 18, 4 + (i / 2) * 18).setStandardSlotBackground()
                    .addItemStack(new ItemStack(d.item().get(), d.max()))
                    .addRichTooltipCallback((view, tooltip) -> {
                        String count = d.min() == d.max() ? String.valueOf(d.min()) : d.min() + "–" + d.max();
                        tooltip.add(Component.translatable("jei.celestialascent.drop_count", count).withStyle(ChatFormatting.GOLD));
                        if (d.looting()) tooltip.add(Component.translatable("jei.celestialascent.drop_looting").withStyle(ChatFormatting.GRAY));
                    });
        }
        BossDrops.Book book = BossSummons.book(s);
        if (book != null) {
            int i = drops.size();
            // One book per enchantment at the highest level this boss can roll; JEI cycles through them.
            List<ItemStack> books = new java.util.ArrayList<>();
            for (var key : com.celestialascent.weapons.Enchants.ALL) {
                ItemStack b = com.celestialascent.weapons.Enchants.displayBook(key, com.celestialascent.weapons.Enchants.lootMaxLevel(key, book.lowerHalf()));
                if (!b.isEmpty()) books.add(b);
            }
            if (!books.isEmpty()) {
                // Below the drops while they fit in three rows, otherwise under the inputs (clear of the name).
                int bx = i < 6 ? WIDTH - 37 + (i % 2) * 18 : 4, by = i < 6 ? 4 + (i / 2) * 18 : 10 + s.inputs().size() * 20;
                builder.addSlot(RecipeIngredientRole.OUTPUT, bx, by).setStandardSlotBackground()
                        .addItemStacks(books)
                        .addRichTooltipCallback((view, tooltip) -> {
                            tooltip.add(Component.translatable("jei.celestialascent.drop_book", Math.round(book.chance() * 100)).withStyle(ChatFormatting.GOLD));
                            tooltip.add(Component.translatable(book.lowerHalf() ? "jei.celestialascent.drop_book_low" : "jei.celestialascent.drop_book_high")
                                    .withStyle(ChatFormatting.GRAY));
                        });
            }
        }
    }

    @Override
    public void draw(BossSummons.Summon s, IRecipeSlotsView slots, GuiGraphics g, double mouseX, double mouseY) {
        Font font = Minecraft.getInstance().font;
        entity(s.type().get()).ifPresent(e -> renderBoss(g, e));
        Component name = s.type().get().getDescription();
        g.drawString(font, name, (WIDTH - font.width(name)) / 2, BOX_Y1 + 3, TEXT, false);
        // Where to go, then (for this mod's bosses) the fight lines, in small text over the full width.
        int width = SummonLayout.wrapWidth();
        List<FormattedCharSequence> lines = font.split(Component.translatable(s.whereKey()), width);
        List<FormattedCharSequence> fight = new java.util.ArrayList<>();
        if (entity(s.type().get()).orElse(null) instanceof CelestialBoss boss) {
            // One kind at a time, a second each, as JEI cycles a slot's ingredients: the First Ascendant's echoes, realm by
            // realm, share the one line the page has room for.
            List<EntityType<?>> minions = boss.shownMinions();
            if (!minions.isEmpty()) {
                EntityType<?> minion = minions.get((int) (System.currentTimeMillis() / 1000L % minions.size()));
                fight.addAll(font.split(Component.translatable("jei.celestialascent.minions", minion.getDescription()), width));
            }
            fight.addAll(font.split(Component.translatable("jei.celestialascent.exhaustion"), width));
        }
        g.pose().pushPose();
        g.pose().translate(0, SummonLayout.TEXT_TOP, 0);
        g.pose().scale(SMALL, SMALL, 1);
        int y = 0;
        for (FormattedCharSequence line : lines) {
            g.drawString(font, line, (width - font.width(line)) / 2, y, TEXT, false);
            y += font.lineHeight;
        }
        y += SummonLayout.GAP; // a little apart from where to go
        for (FormattedCharSequence line : fight) {
            g.drawString(font, line, (width - font.width(line)) / 2, y, FIGHT, false);
            y += font.lineHeight;
        }
        g.pose().popPose();
    }

    @Override
    public void getTooltip(ITooltipBuilder tooltip, BossSummons.Summon s, IRecipeSlotsView slots, double mouseX, double mouseY) {
        if (mouseX < BOX_X0 || mouseX >= BOX_X1 || mouseY < BOX_Y0 || mouseY >= BOX_Y1 + 12) return;
        tooltip.add(s.type().get().getDescription());
        entity(s.type().get()).ifPresent(e -> tooltip.add(
                Component.translatable("jei.celestialascent.health", Mth.ceil(e.getMaxHealth())).withStyle(ChatFormatting.RED)));
        if (s.type().get() != EntityType.ENDER_DRAGON) {
            tooltip.add(Component.translatable("jei.celestialascent.drop_each").withStyle(ChatFormatting.GRAY));
        }
    }

    /** One display copy per boss type, made in the current client level (empty if it cannot be made). */
    private Optional<LivingEntity> entity(EntityType<?> type) {
        return com.celestialascent.client.BossPreview.entity(type);
    }

    /** Draws the boss standing in its box, scaled to fit and turning slowly. */
    private void renderBoss(GuiGraphics g, LivingEntity e) {
        float boxW = BOX_X1 - BOX_X0, boxH = BOX_Y1 - BOX_Y0;
        boolean dragon = e instanceof EnderDragon;
        float[] size = com.celestialascent.client.BossPreview.visualSize(e.getType());
        float scale;
        if (dragon) scale = boxW / 15f; // seen from above, its wings span about 13 blocks
        else if (size != null) scale = Math.min(boxH * 0.95f / size[1], boxW * 0.95f / size[0]);
        else scale = Math.min(boxH * 0.92f / e.getBbHeight(), boxW * 0.62f / e.getBbWidth());
        // Facing the viewer, turned by the pose (the dragon's renderer ignores the entity's yaw).
        float spin = (System.currentTimeMillis() % 14400L) / 40f * Mth.DEG_TO_RAD;
        e.yBodyRot = e.yBodyRotO = 180f;
        e.setYRot(180f);
        e.yRotO = 180f;
        e.yHeadRot = e.yHeadRotO = 180f;
        e.setXRot(0);
        e.xRotO = 0;
        Quaternionf tilt = new Quaternionf().rotateX((dragon ? -28f : -8f) * Mth.DEG_TO_RAD);
        Quaternionf pose = new Quaternionf().rotateZ(Mth.PI).mul(tilt).rotateY(spin);
        float feet = dragon ? BOX_Y1 - 14 : BOX_Y1 - 2 - (size != null ? size[2] * scale : 0);
        // Wings and tails must not cover the slots or the text: clip to the box (scissor works in screen space).
        Matrix4f m = g.pose().last().pose();
        Vector4f lo = m.transform(new Vector4f(BOX_X0, BOX_Y0, 0, 1)), hi = m.transform(new Vector4f(BOX_X1, BOX_Y1, 0, 1));
        g.enableScissor(Mth.floor(lo.x), Mth.floor(lo.y), Mth.ceil(hi.x), Mth.ceil(hi.y));
        // The level's time as the copy's clock (GeckoLib's idle loop runs on its tick count), as the Ascension trophy
        // draws the same copy (TrophyRenderer): one clock, never running backwards between the two, so a trophy on screen
        // does not hold this page's idle loop on its first frame. Given back afterwards.
        int age = e.tickCount;
        if (Minecraft.getInstance().level != null) e.tickCount = (int) Minecraft.getInstance().level.getGameTime();
        try {
            InventoryScreen.renderEntityInInventory(g, (BOX_X0 + BOX_X1) / 2f, feet, scale, new Vector3f(), pose, tilt, e);
        } catch (RuntimeException ex) {
            LOGGER.warn("JEI: cannot render {}", e.getType(), ex);
            com.celestialascent.client.BossPreview.broken(e.getType());
        } finally {
            g.disableScissor();
            e.tickCount = age;
        }
    }
}

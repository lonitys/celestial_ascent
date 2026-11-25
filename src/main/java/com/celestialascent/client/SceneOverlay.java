package com.celestialascent.client;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.BossScene;
import com.celestialascent.boss.BossScenePayload;
import com.celestialascent.boss.CelestialBoss;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.ChatFormatting;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

import java.util.Locale;

/**
 * A boss scene on screen ({@link BossScenePayload}): letterbox bars that slide in and out, and a title card in the
 * stage banner's style (BossBarOverlay): the boss's name with its epithet (INTRO), the new stage (TRANSITION) or
 * "Defeated" (DEATH), in the boss's accent colour between gold lines. The camera stays the player's own; the bars lie
 * under the HUD, so the boss bar, hotbar and hearts stay visible on them.
 */
@EventBusSubscriber(modid = CelestialAscent.MODID, value = Dist.CLIENT)
public final class SceneOverlay {
    private SceneOverlay() {}

    /** Share of the screen height each letterbox bar covers. */
    static final float BAR_SHARE = 0.12f;
    /** Ticks the bars take to slide in, and to slide out at the scene's end. */
    static final int SLIDE = 10;
    /** Vertical centre of the title card, as a share of the screen height: the lower third, below the boss. */
    private static final float CARD_Y = 0.69f;

    private static BossScene scene = BossScene.NONE;
    private static ResourceLocation boss;
    private static int entity = -1, stage, length;
    /** Client level game time when the scene arrived (it pauses with the game). */
    private static long start;

    public static void accept(BossScenePayload m) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || m.sceneType() == BossScene.NONE || m.length() <= 0) {
            scene = BossScene.NONE;
            return;
        }
        scene = m.sceneType();
        boss = m.boss();
        entity = m.entity();
        stage = m.stage();
        length = m.length();
        start = mc.level.getGameTime();
        if (scene == BossScene.DEATH) {
            mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1f, 0.7f));
        } else {
            mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.ELDER_GUARDIAN_CURSE, 0.8f, 0.5f)); // the banner's
        }
    }

    /** The scene on screen now, or NONE (screenshot checks). */
    public static BossScene current() {
        return scene;
    }

    @SubscribeEvent
    public static void loggedOut(ClientPlayerNetworkEvent.LoggingOut e) {
        scene = BossScene.NONE;
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post e) {
        if (scene == BossScene.NONE) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            scene = BossScene.NONE;
            return;
        }
        long age = mc.level.getGameTime() - start;
        if (age < 0 || age >= length) {
            scene = BossScene.NONE;
            return;
        }
        // The boss left (out of sight, removed) before its scene's end: the bars slide out now. A dying boss is
        // removed right at the end of its scene anyway.
        if (scene != BossScene.DEATH && mc.level.getEntity(entity) == null && length - age > SLIDE) length = (int) age + SLIDE;
    }

    @SubscribeEvent
    public static void layers(RegisterGuiLayersEvent e) {
        e.registerAbove(VanillaGuiLayers.CAMERA_OVERLAYS, ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "scene_letterbox"), SceneOverlay::letterbox);
        e.registerAbove(VanillaGuiLayers.BOSS_OVERLAY, ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "scene_card"), SceneOverlay::card);
    }

    /** Ticks since the scene arrived, with the partial tick, or -1 without a scene. */
    private static float age(DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (scene == BossScene.NONE || mc.level == null) return -1;
        float age = mc.level.getGameTime() - start + delta.getGameTimeDeltaPartialTick(false);
        return age < 0 || age >= length ? -1 : age;
    }

    private static float smooth(float t) {
        t = Mth.clamp(t, 0, 1);
        return t * t * (3 - 2 * t);
    }

    // ------------------------------------------------------------------ letterbox

    private static void letterbox(GuiGraphics g, DeltaTracker delta) {
        float age = age(delta);
        if (age < 0) return;
        float t = smooth(Math.min(age / SLIDE, (length - age) / SLIDE));
        int w = g.guiWidth(), h = g.guiHeight();
        int bar = Math.round(h * BAR_SHARE * t);
        if (bar <= 0) return;
        g.fill(0, 0, w, bar, 0xFF000000);
        g.fill(0, h - bar, w, h, 0xFF000000);
        // A hairline of the boss's colour along the inner edges.
        int line = ((int) (t * 90) << 24) | (CelestialBoss.accentColor(boss.getPath()) & 0xFFFFFF);
        g.fill(0, bar, w, bar + 1, line);
        g.fill(0, h - bar - 1, w, h - bar, line);
    }

    // ------------------------------------------------------------------ title card

    private static void card(GuiGraphics g, DeltaTracker delta) {
        float age = age(delta);
        if (age < 0) return;
        // After the bars are in, the card fades in, holds and fades out before they leave.
        float from = Math.min(8, length / 8f), until = length - Math.min(SLIDE, length / 6f);
        float fadeIn = Math.min(14, length / 4f), fadeOut = Math.min(16, length / 4f);
        float in = Mth.clamp((age - from) / fadeIn, 0, 1), out = Mth.clamp((until - age) / fadeOut, 0, 1);
        float a = Math.min(in, out);
        if (a <= 0.02f) return;
        float ease = 1 - (1 - in) * (1 - in);

        Font font = Minecraft.getInstance().font;
        int w = g.guiWidth(), h = g.guiHeight(), cx = w / 2;
        int color = CelestialBoss.accentColor(boss.getPath()) & 0xFFFFFF;
        int cy = Math.round(h * CARD_Y + (1 - ease) * 10); // rises into place

        String ns = boss.getNamespace(), path = boss.getPath();
        Component name = Component.translatable("entity." + ns + "." + path);
        Component above = null, main, below = null;
        switch (scene) {
            case INTRO -> {
                main = upper(name);
                below = Component.translatable("boss." + ns + "." + path + ".epithet");
            }
            case TRANSITION -> {
                above = name;
                main = Component.translatable("boss.celestialascent.banner", BossBarOverlay.roman(stage + 1));
                below = Component.translatable("boss." + ns + "." + path + ".stage" + (stage + 1));
            }
            default -> {
                above = name;
                main = upper(Component.translatable("boss.celestialascent.defeated"));
            }
        }
        main = main.copy().withStyle(ChatFormatting.BOLD);

        RenderSystem.enableBlend();
        BossBarOverlay.band(g, cx, cy - 28, cy + (below == null ? 20 : 38), Math.min(cx, 190), a);
        int ta = Math.max(4, (int) (a * 255)) << 24;

        // The main line, large and spaced, between gold lines that grow out of it.
        int tracking = 1;
        int mainW = trackedWidth(font, main, tracking);
        float scale = Math.min(3, w * 0.86f / (mainW + 4));
        drawTracked(g, font, main, cx, cy - 4 * scale, scale, tracking, ta | color);
        int gap = Math.round(mainW * scale / 2) + 10;
        int len = Math.min(70, cx - gap - 8);
        if (len > 4) {
            int grown = Math.round(len * ease), lineY = cy;
            g.fill(cx - gap - grown, lineY, cx - gap, lineY + 1, ta | BossBarOverlay.GOLD);
            g.fill(cx + gap, lineY, cx + gap + grown, lineY + 1, ta | BossBarOverlay.GOLD);
            // A small gold diamond at each line's outer end.
            diamond(g, cx - gap - grown, lineY, ta | BossBarOverlay.GOLD);
            diamond(g, cx + gap + grown, lineY, ta | BossBarOverlay.GOLD);
        }
        if (above != null) {
            g.drawString(font, above, cx - font.width(above) / 2, Math.round(cy - 4 * scale) - 13, ta | 0xB8B8B8, true);
        }
        if (below != null) {
            float s = Math.min(2, w * 0.9f / Math.max(1, font.width(below)));
            g.pose().pushPose();
            g.pose().translate(cx, cy + 4 * scale + 4, 0);
            g.pose().scale(s, s, 1);
            g.drawString(font, below, -font.width(below) / 2, 0, ta | 0xF4F4F4, true);
            g.pose().popPose();
        }
        RenderSystem.disableBlend();
    }

    private static Component upper(Component c) {
        return Component.literal(c.getString().toUpperCase(Locale.ROOT)).withStyle(c.getStyle());
    }

    /** A 5 px diamond centred on (x, y). */
    private static void diamond(GuiGraphics g, int x, int y, int argb) {
        for (int r = -2; r <= 2; r++) {
            int half = 2 - Math.abs(r);
            g.fill(x - half, y + r, x + half + 1, y + r + 1, argb);
        }
    }

    /** Width of a one-style text with {@code tracking} extra pixels between its letters. */
    private static int trackedWidth(Font font, Component text, int tracking) {
        String s = text.getString();
        Style style = text.getStyle();
        int w = 0, n = 0;
        for (int i = 0; i < s.length(); ) {
            int cp = s.codePointAt(i);
            w += font.width(Component.literal(new String(Character.toChars(cp))).withStyle(style));
            i += Character.charCount(cp);
            n++;
        }
        return w + Math.max(0, n - 1) * tracking;
    }

    /** Draws a one-style text centred on {@code cx}, its top at {@code y}, scaled, with extra space between letters. */
    private static void drawTracked(GuiGraphics g, Font font, Component text, float cx, float y, float scale, int tracking, int argb) {
        String s = text.getString();
        Style style = text.getStyle();
        g.pose().pushPose();
        g.pose().translate(cx, y, 0);
        g.pose().scale(scale, scale, 1);
        int x = -trackedWidth(font, text, tracking) / 2;
        for (int i = 0; i < s.length(); ) {
            int cp = s.codePointAt(i);
            Component ch = Component.literal(new String(Character.toChars(cp))).withStyle(style);
            g.drawString(font, ch, x, 0, argb, true);
            x += font.width(ch) + tracking;
            i += Character.charCount(cp);
        }
        g.pose().popPose();
    }
}

package com.celestialascent.client;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.BossScene;
import com.celestialascent.boss.BossScenePayload;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.SceneLines;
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
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

import java.util.List;
import java.util.Locale;

/**
 * A boss scene on screen ({@link BossScenePayload}): letterbox bars that slide in and out, and a title card in the
 * stage banner's style (BossBarOverlay): the boss's name with its epithet (INTRO), the new stage (TRANSITION) or
 * "Defeated" (DEATH), in the boss's accent colour between gold lines. A boss that speaks (SceneLines) has its line in
 * italics under the card, wrapped at the band's width. The camera stays the player's own; the bars lie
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
    /**
     * The card's band ends at least this far above the screen's bottom, clear of the HUD at every GUI scale: the action
     * bar (68 above the bottom), the held item's name (59), hearts, armor and the hotbar.
     */
    private static final int HUD_CLEARANCE = 74;

    private static BossScene scene = BossScene.NONE;
    private static ResourceLocation boss;
    private static int entity = -1, stage, length;
    /**
     * The scene's whole length as it started: the boss's synced one once its data shows the scene (it may arrive a tick
     * after the payload), the payload's time left until then. The intro's line is shown only in a full intro (SceneLines).
     */
    private static int wholeLength;
    /** The boss's Ascension tier (1 to 5): the intro card names it from II on (B2a). */
    private static int tier = 1;
    /** Client ticks the scene has been on screen, counted here (paused with the game), so server time jumps do not matter. */
    private static int ticks;
    /** How far the bars were in (0 to 1 of their slide) when this scene arrived: a scene right after another keeps them. */
    private static float barsFrom;
    /**
     * Set once the boss entity's synced data shows a scene (it may arrive a tick after the payload): from then on, its
     * scene turning NONE means the scene is over, whatever the client's tick count says (server lag, /tick freeze).
     */
    private static boolean bossShowedScene;

    public static void accept(BossScenePayload m) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || m.sceneType() == BossScene.NONE || m.length() <= 0) {
            scene = BossScene.NONE;
            return;
        }
        barsFrom = scene == BossScene.NONE ? 0 : barsAt(ticks);
        scene = m.sceneType();
        boss = m.boss();
        entity = m.entity();
        stage = m.stage();
        length = m.length();
        wholeLength = m.length();
        tier = m.tier();
        ticks = 0;
        bossShowedScene = false;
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
        if (!mc.isPaused()) ticks++;
        if (ticks >= length) {
            scene = BossScene.NONE;
            return;
        }
        // The boss left (out of sight, removed) before its scene's end: the bars slide out now. A dying boss is
        // removed right at the end of its scene anyway.
        Entity shown = mc.level.getEntity(entity);
        if (scene != BossScene.DEATH && shown == null && length - ticks > SLIDE) length = ticks + SLIDE;
        // The boss's own scene is over (its synced state went back to NONE) before the counted end: slide out now too.
        if (shown instanceof CelestialBoss b) {
            if (b.inScene()) {
                bossShowedScene = true;
                wholeLength = b.sceneLength();
            } else if (bossShowedScene && length - ticks > SLIDE) length = ticks + SLIDE;
        }
    }

    @SubscribeEvent
    public static void layers(RegisterGuiLayersEvent e) {
        e.registerAbove(VanillaGuiLayers.CAMERA_OVERLAYS, ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "scene_letterbox"), SceneOverlay::letterbox);
        e.registerAbove(VanillaGuiLayers.BOSS_OVERLAY, ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "scene_card"), SceneOverlay::card);
    }

    /** Ticks since the scene arrived, with the partial tick (frozen while paused), or -1 without a scene. */
    private static float age(DeltaTracker delta) {
        if (scene == BossScene.NONE || Minecraft.getInstance().level == null) return -1;
        float age = ticks + Mth.clamp(delta.getGameTimeDeltaPartialTick(false), 0, 1);
        return age >= length ? -1 : age;
    }

    /** How far the bars are in (0 to 1 of their slide, before easing) at that age of the current scene. */
    private static float barsAt(float age) {
        return Mth.clamp(Math.min(barsFrom + age / SLIDE, (length - age) / SLIDE), 0, 1);
    }

    private static float smooth(float t) {
        t = Mth.clamp(t, 0, 1);
        return t * t * (3 - 2 * t);
    }

    // ------------------------------------------------------------------ letterbox

    private static void letterbox(GuiGraphics g, DeltaTracker delta) {
        float age = age(delta);
        if (age < 0) return;
        float t = smooth(barsAt(age));
        int w = g.guiWidth(), h = g.guiHeight();
        int bar = Math.round(h * BAR_SHARE * t);
        if (bar <= 0) return;
        // A hairline of the boss's colour along the inner edges.
        int line = ((int) (t * 90) << 24) | (CelestialBoss.accentColor(boss.getPath()) & 0xFFFFFF);
        g.drawManaged(() -> {
            g.fill(0, 0, w, bar, 0xFF000000);
            g.fill(0, h - bar, w, h, 0xFF000000);
            g.fill(0, bar, w, bar + 1, line);
            g.fill(0, h - bar - 1, w, h - bar, line);
        });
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

        String ns = boss.getNamespace(), path = boss.getPath();
        Component name = Component.translatable("entity." + ns + "." + path);
        Component above = null, main, below = null;
        switch (scene) {
            case INTRO -> {
                // Its Ascension tier above its name from II on, in the full intro and the veterans' short one (B2a).
                if (tier >= 2) above = com.celestialascent.boss.ascension.AscensionTier.of(tier).title();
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
        // The boss's spoken line for this scene, if it has one (SceneLines): a fourth row under the card.
        String lineKey = SceneLines.key(boss, scene, stage, wholeLength);
        Component line = lineKey == null ? null : Component.translatable(lineKey).withStyle(ChatFormatting.ITALIC);
        Component above0 = above, main0 = main, below0 = below;

        RenderSystem.enableBlend();
        g.drawManaged(() -> drawCard(g, above0, main0, below0, line, a, ease));
        RenderSystem.disableBlend();
    }

    /**
     * The card's lines at alpha {@code a}, risen into place by {@code ease} (0 to 1); {@code line}, the boss's spoken line
     * (or null), in rows under them, wrapped at the band's width ({@link SceneLines#wrapWidth}), the band grown for them.
     */
    private static void drawCard(GuiGraphics g, Component above, Component main, Component below, Component line, float a, float ease) {
        Font font = Minecraft.getInstance().font;
        int w = g.guiWidth(), h = g.guiHeight(), cx = w / 2;
        int color = CelestialBoss.accentColor(boss.getPath()) & 0xFFFFFF;
        int half = SceneLines.half(w); // the band's reach to each side: half the GUI, at most SceneLines.MAX_HALF
        List<FormattedCharSequence> rows = line == null ? List.of() : font.split(line, SceneLines.wrapWidth(half));
        int bandBottom = (below == null ? 20 : 38) + (rows.isEmpty() ? 0 : 2 + rows.size() * SceneLines.ROW); // below the centre line
        // In the lower third, risen into place, and always clear of the HUD at the bottom.
        int cy = Math.min(Math.round(h * CARD_Y + (1 - ease) * 10), h - HUD_CLEARANCE - bandBottom);

        BossBarOverlay.band(g, cx, cy - 28, cy + bandBottom, half, a);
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
        float rowY = cy + 4 * scale + 6; // under the main line; under the third row where there is one
        if (below != null) {
            float s = Math.min(2, w * 0.9f / Math.max(1, font.width(below)));
            g.pose().pushPose();
            g.pose().translate(cx, cy + 4 * scale + 4, 0);
            g.pose().scale(s, s, 1);
            g.drawString(font, below, -font.width(below) / 2, 0, ta | 0xF4F4F4, true);
            g.pose().popPose();
            rowY = cy + 4 * scale + 4 + 9 * s + 6;
        }
        for (FormattedCharSequence row : rows) {
            g.drawString(font, row, cx - font.width(row) / 2, Math.round(rowY), ta | 0xD8D2C0, true);
            rowY += SceneLines.ROW;
        }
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

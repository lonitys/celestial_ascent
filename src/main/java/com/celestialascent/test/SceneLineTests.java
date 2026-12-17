package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.ascendant.FirstAscendant;
import com.celestialascent.boss.BossScene;
import com.celestialascent.boss.SceneLines;
import com.celestialascent.boss.difficulty.BossReference;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.Map;

/** His lines under the scene card and the ascended hint (spec §2.6; decision I). */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class SceneLineTests {
    static final String TEXTS = "b3b_texts";
    static final ResourceLocation HIM = ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "first_ascendant");
    static final String ASCENDED_HINT = "message.celestialascent.hint.ascended";

    private static String line(int n) {
        return "boss.celestialascent.first_ascendant.line." + n;
    }

    /**
     * The table: his intro line 1 (whatever the stage: the veterans' and a rush's short intros too), the change into
     * Ender, Stars, Void and his break lines 2 to 5, his death line 6, nothing else (no line for a TRANSITION into stage
     * index 0 or past his fifth, none outside a scene); no other boss speaks. Each of his six in both languages.
     */
    @GameTest(template = CoreTests.FLOOR, batch = TEXTS)
    public static void hisLinesByScene(GameTestHelper h) {
        CoreTests.eq(h, line(1), SceneLines.key(HIM, BossScene.INTRO, 0), "the intro");
        for (int stage = 1; stage <= FirstAscendant.ASCENDED; stage++) {
            CoreTests.eq(h, line(stage + 1), SceneLines.key(HIM, BossScene.TRANSITION, stage), "the change into stage index " + stage);
        }
        CoreTests.eq(h, line(6), SceneLines.key(HIM, BossScene.DEATH, FirstAscendant.ASCENDED), "the death in stage 5");
        CoreTests.eq(h, line(6), SceneLines.key(HIM, BossScene.DEATH, 0), "a death anywhere");
        h.assertTrue(SceneLines.key(HIM, BossScene.TRANSITION, 0) == null, "no change into stage index 0");
        h.assertTrue(SceneLines.key(HIM, BossScene.TRANSITION, 5) == null, "no stage past his fifth");
        h.assertTrue(SceneLines.key(HIM, BossScene.NONE, 0) == null, "no line outside a scene");
        for (String id : BossReference.BOSSES) {
            if (id.equals("first_ascendant")) continue;
            ResourceLocation other = ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, id);
            for (BossScene s : BossScene.values()) {
                for (int stage = 0; stage <= 4; stage++) h.assertTrue(SceneLines.key(other, s, stage) == null, id + " speaks no line");
            }
        }
        Map<String, String> en = GuideTests.langFile("en_us"), de = GuideTests.langFile("de_de");
        for (int n = 1; n <= 6; n++) {
            h.assertFalse(en.getOrDefault(line(n), "").isBlank() || de.getOrDefault(line(n), "").isBlank(), "line " + n + " in both languages");
        }
        h.succeed();
    }

    /**
     * Every line, in both languages, takes at most MAX_ROWS rows at the narrowest card (a GUI 320 wide), measured with the
     * default font's own widths as Font.split wraps (FontWidths): the band grows by those rows and never more.
     */
    @GameTest(template = CoreTests.FLOOR, batch = TEXTS)
    public static void hisLinesFitTheCard(GameTestHelper h) {
        CoreTests.eq(h, 2 * 160 - 24, SceneLines.MIN_WRAP, "the narrowest card: half 160 a side, less the padding");
        CoreTests.eq(h, SceneLines.MIN_WRAP, SceneLines.wrapWidth(160), "the overlay's wrap there");
        Map<String, String> en = GuideTests.langFile("en_us"), de = GuideTests.langFile("de_de");
        for (int n = 1; n <= 6; n++) {
            for (Map<String, String> lang : java.util.List.of(en, de)) {
                String text = lang.get(line(n));
                int rows = FontWidths.lines(text, SceneLines.MIN_WRAP);
                h.assertTrue(rows >= 1 && rows <= SceneLines.MAX_ROWS, "line " + n + " takes " + rows + " rows: " + text);
            }
        }
        h.succeed();
    }

    /**
     * After his break the players near him are told how to reach him, once: not during the break's scene, on its end;
     * not again later. With sky access: he lifts and grows to the giant (9 blocks) over the template, whose barrier
     * ceiling (11 up) would not leave room for him.
     */
    @GameTest(template = CoreTests.FLOOR, batch = TEXTS, timeoutTicks = 300, skyAccess = true)
    public static void theAscendedHintFollowsTheBreak(GameTestHelper h) {
        FirstAscendant k = AscendantKitTests.knight(h, AscendantKitTests.AT, FirstAscendant.VOID);
        ServerPlayer p = AscendantKitTests.victim(h, AscendantKitTests.FRONT);
        AscendantKitTests.target(h, k, p);
        long[] ended = {-1};
        boolean[] began = {false};
        h.runAfterDelay(3, () -> k.setHealth(k.getMaxHealth() * 0.39f));
        h.onEachTick(() -> {
            if (BreakTests.breakTick(k) >= 0) {
                began[0] = true;
                CoreTests.eq(h, 0, TrialTestKit.receivedCount(p, ASCENDED_HINT, true), "no hint during the break");
            } else if (began[0] && ended[0] < 0) {
                ended[0] = h.getTick();
            }
            if (ended[0] >= 0 && h.getTick() == ended[0] + 5) {
                CoreTests.eq(h, 1, TrialTestKit.receivedCount(p, ASCENDED_HINT, true), "the hint after the break");
            }
            if (ended[0] >= 0 && h.getTick() == ended[0] + 60) {
                CoreTests.eq(h, 1, TrialTestKit.receivedCount(p, ASCENDED_HINT, true), "once");
                h.succeed();
            }
        });
    }
}

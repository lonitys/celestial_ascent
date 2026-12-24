package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.ascendant.FirstAscendant;
import com.celestialascent.ascendant.finale.Finale;
import com.celestialascent.boss.BossScene;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.SceneLines;
import com.celestialascent.boss.difficulty.BossReference;
import com.celestialascent.zenith.ZenithArena;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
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
     * The table: his intro line 1 (whatever the stage), the change into Ender, Stars, Void and his break lines 2 to 5,
     * his death line 6, nothing else (no line for a TRANSITION into stage index 0 or past his fifth, none outside a
     * scene); no other boss speaks. By the scene's length as it started: line 1 in the full intro only, none in the
     * veterans' or a rush's short one (too short to read it in); his other lines whatever their scene's length. Each of
     * his six in both languages.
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
        CoreTests.eq(h, line(1), SceneLines.key(HIM, BossScene.INTRO, 0, CelestialBoss.INTRO_TICKS), "the full intro picks line 1");
        h.assertTrue(SceneLines.key(HIM, BossScene.INTRO, 0, CelestialBoss.INTRO_TICKS_SEEN) == null, "a short intro (the veterans', a rush's) picks none");
        h.assertTrue(SceneLines.key(HIM, BossScene.INTRO, 0, CelestialBoss.INTRO_TICKS - 1) == null, "nor one a tick short of the full one");
        CoreTests.eq(h, line(2), SceneLines.key(HIM, BossScene.TRANSITION, 1, 30), "a plain change into Ender keeps its line");
        CoreTests.eq(h, line(5), SceneLines.key(HIM, BossScene.TRANSITION, FirstAscendant.ASCENDED, FirstAscendant.BREAK_TICKS_PLAIN), "the plain break keeps its line");
        CoreTests.eq(h, line(6), SceneLines.key(HIM, BossScene.DEATH, FirstAscendant.ASCENDED, 1), "the death keeps its line, whatever its length");
        for (String id : BossReference.BOSSES) {
            if (id.equals("first_ascendant")) continue;
            ResourceLocation other = ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, id);
            for (BossScene s : BossScene.values()) {
                for (int stage = 0; stage <= 4; stage++) {
                    h.assertTrue(SceneLines.key(other, s, stage) == null, id + " speaks no line");
                    h.assertTrue(SceneLines.key(other, s, stage, CelestialBoss.INTRO_TICKS) == null, id + " speaks no line, in a full intro neither");
                }
            }
        }
        Map<String, String> en = GuideTests.langFile("en_us"), de = GuideTests.langFile("de_de");
        for (int n = 1; n <= 6; n++) {
            h.assertFalse(en.getOrDefault(line(n), "").isBlank() || de.getOrDefault(line(n), "").isBlank(), "line " + n + " in both languages");
        }
        h.succeed();
    }

    /**
     * Every line, in both languages, takes at most MAX_ROWS rows at the narrowest card (a GUI 320 wide, its band as the
     * overlay draws it: SceneLines.half), measured with the default font's own widths as Font.split wraps (FontWidths):
     * the band grows by those rows and never more.
     */
    @GameTest(template = CoreTests.FLOOR, batch = TEXTS)
    public static void hisLinesFitTheCard(GameTestHelper h) {
        CoreTests.eq(h, 160, SceneLines.half(SceneLines.MIN_GUI_WIDTH), "the narrowest card: the overlay's band 160 to each side");
        CoreTests.eq(h, 190, SceneLines.half(1920), "the band's reach capped on a wide GUI");
        CoreTests.eq(h, SceneLines.wrapWidth(SceneLines.half(SceneLines.MIN_GUI_WIDTH)), SceneLines.MIN_WRAP, "the overlay's wrap there");
        CoreTests.eq(h, 2 * 160 - 24, SceneLines.MIN_WRAP, "half 160 a side, less the padding");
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
     * After his break on a throne everyone the sky line reaches is told how to reach him, once: not during the break's
     * scene, never sooner than {@link Finale#HINT_AFTER_SKY} ticks after the line "The sky is free" (here, cinematic, the
     * scene's end), not again later; a player on a far island more than 48 blocks from him too (he is moved to the
     * centre's far side once grown, where he could be after it). Off a throne there are no islands to leap between: a
     * knight who breaks on the test's floor tells the player before him nothing. With sky access: that knight lifts and
     * grows to the giant (9 blocks) over the template, whose barrier ceiling (11 up) would not leave room for him.
     */
    @GameTest(template = CoreTests.FLOOR, batch = TEXTS, timeoutTicks = 300, skyAccess = true)
    public static void theAscendedHintFollowsTheBreak(GameTestHelper h) {
        FirstAscendant off = AscendantKitTests.knight(h, AscendantKitTests.AT, FirstAscendant.VOID);
        ServerPlayer near = AscendantKitTests.victim(h, AscendantKitTests.FRONT);
        AscendantKitTests.target(h, off, near);
        BlockPos c = TrialTestKit.zenithArena(h, TrialTestKit.K_HINT_ISLANDS);
        FirstAscendant k = AscendantKitTests.knightOnThrone(h, c, FirstAscendant.VOID);
        ServerPlayer far = AscendantKitTests.victim(h, new Vec3(2.5, 2, 2.5));
        CoreTests.eq(h, 2, ZenithArena.island(24, 9), "column (24, 9): island 2's far side");
        far.teleportTo(h.getLevel(), c.getX() + 24.5, c.getY(), c.getZ() + 9.5, 0, 0);
        long[] ended = {-1}, skyAt = {-1}, hintAt = {-1};
        boolean[] began = {false};
        h.runAfterDelay(3, () -> {
            off.setHealth(off.getMaxHealth() * 0.39f);
            k.setHealth(k.getMaxHealth() * 0.39f);
        });
        h.onEachTick(() -> {
            long now = h.getLevel().getGameTime();
            if (skyAt[0] < 0 && ZenithTestKit.receivedOnActionBar(far, "message.celestialascent.zenith.sky_free")) skyAt[0] = now;
            int hints = TrialTestKit.receivedCount(far, ASCENDED_HINT, true);
            if (hints > 0 && hintAt[0] < 0) {
                hintAt[0] = now;
                h.assertTrue(skyAt[0] >= 0 && now - skyAt[0] >= Finale.HINT_AFTER_SKY,
                        "the hint no sooner than " + Finale.HINT_AFTER_SKY + " ticks after the sky line: " + (skyAt[0] < 0 ? "none" : now - skyAt[0]));
                // the hint step leaves him where he was, at most a drift of his flight since (0.35)
                h.assertFalse(k.getBoundingBox().inflate(48).intersects(far.getBoundingBox()), "the far player more than 48 from him");
            }
            long t = BreakTests.breakTick(k);
            if (t == Finale.SKY_FREE + 20) {
                // grown and the sky free: to the centre's far side, inside his flight's bounds (27 flat from C, 12 up)
                k.teleportTo(c.getX() + 0.5 - 27, c.getY() + 12, c.getZ() + 0.5);
            }
            if (t >= 0) {
                began[0] = true;
                CoreTests.eq(h, 0, hints, "no hint during the break");
            } else if (began[0] && ended[0] < 0) {
                ended[0] = h.getTick();
            }
            if (ended[0] >= 0 && h.getTick() == ended[0] + 5) {
                h.assertTrue(skyAt[0] >= 0, "the sky line reached the far island");
                CoreTests.eq(h, 1, hints, "the hint after the break, on the far island too");
            }
            if (ended[0] >= 0 && h.getTick() == ended[0] + 60) {
                CoreTests.eq(h, 1, hints, "once");
                h.assertTrue(off.finale().ascended() && !off.inScene(), "the knight off a throne past his break");
                CoreTests.eq(h, 0, TrialTestKit.receivedCount(near, ASCENDED_HINT, true), "no hint off a throne: no islands");
                h.succeed();
            }
        });
    }
}

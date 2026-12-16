package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.ascendant.Ascendant;
import com.celestialascent.ascendant.FirstAscendant;
import com.celestialascent.ascendant.realm.ElementsRealm.Element;
import com.celestialascent.boss.BossAi;
import com.celestialascent.boss.BossAnimations;
import com.celestialascent.boss.BossAttack;
import com.celestialascent.boss.BossClips;
import com.celestialascent.boss.BossScene;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.titans.Titans;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import javax.imageio.ImageIO;

/** The First Ascendant's model, his realm look and his clips (decision E4c; B3b decision H). */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class AscendantLookTests {
    static final String ART = "b3a_art";
    static final String ASSETS = "/assets/" + CelestialAscent.MODID + "/";

    private static InputStream open(GameTestHelper h, String path) {
        InputStream in = AscendantLookTests.class.getResourceAsStream(path);
        h.assertTrue(in != null, path + " exists");
        return in;
    }

    private static JsonObject json(GameTestHelper h, String path) {
        try (InputStream in = open(h, path)) {
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** A PNG's width and height, from its IHDR chunk (bytes 16 to 23, big-endian). */
    private static List<Integer> pngSize(GameTestHelper h, String path) {
        try (InputStream in = open(h, path)) {
            byte[] b = in.readNBytes(24);
            h.assertTrue(b.length == 24 && b[12] == 'I' && b[13] == 'H' && b[14] == 'D' && b[15] == 'R', path + " is a PNG");
            int w = ((b[16] & 0xFF) << 24) | ((b[17] & 0xFF) << 16) | ((b[18] & 0xFF) << 8) | (b[19] & 0xFF);
            int ht = ((b[20] & 0xFF) << 24) | ((b[21] & 0xFF) << 16) | ((b[22] & 0xFF) << 8) | (b[23] & 0xFF);
            return List.of(w, ht);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /**
     * His model: every bone the Java side and the clips name (the gems, the plates B3b breaks off, B3b's wings and halo, the
     * sword and its blade, the cape), the head without a rest turn; the blade a child of the sword with no turn of its own
     * and the sword's pivot, so it moves exactly as the sword (only its colour is its own); an HD texture (an atlas of 128
     * or more, drawn at twice its size) and its glowmask, which masks every lit gem's front face and every texel the
     * riposte's glow shows (BossRenderer's glow layer then draws it full-bright).
     */
    @GameTest(template = CoreTests.FLOOR, batch = ART)
    public static void modelCarriesHisBonesAndTexture(GameTestHelper h) {
        JsonObject g = json(h, ASSETS + "geo/entity/first_ascendant.geo.json").getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject();
        Set<String> bones = new HashSet<>();
        Map<String, JsonObject> byName = new java.util.HashMap<>();
        for (JsonElement b : g.getAsJsonArray("bones")) {
            JsonObject o = b.getAsJsonObject();
            bones.add(o.get("name").getAsString());
            byName.put(o.get("name").getAsString(), o);
            if (o.get("name").getAsString().equals("head")) h.assertFalse(o.has("rotation"), "the head has no rest rotation");
        }
        JsonObject blade = byName.get(FirstAscendant.BLADE), sword = byName.get(FirstAscendant.SWORD);
        h.assertTrue(blade != null && sword != null, "the sword and its blade are bones of his");
        CoreTests.eq(h, FirstAscendant.SWORD, blade.get("parent").getAsString(), "the blade hangs from the sword");
        CoreTests.eq(h, sword.get("pivot"), blade.get("pivot"), "the blade turns about the sword's pivot");
        h.assertFalse(blade.has("rotation"), "the blade has no turn of its own");
        h.assertTrue(blade.has("cubes") && sword.has("cubes"), "the blade and the hilt both have cubes");
        List<String> want = new ArrayList<>(List.of("root", "body", "torso", "neck", "head", "crown", FirstAscendant.SWORD,
                FirstAscendant.BLADE, "cape", "cape_low",
                "right_arm", "right_forearm", "right_hand", "left_arm", "left_forearm", "left_hand",
                "right_leg", "right_shin", "right_foot", "left_leg", "left_shin", "left_foot",
                "plate_chest", "plate_back", "right_pauldron", "left_pauldron", "right_tasset", "left_tasset"));
        want.addAll(FirstAscendant.GEMS);
        want.addAll(FirstAscendant.B3B_BONES);
        want.addAll(FirstAscendant.PLATES);
        want.add(FirstAscendant.BLADE_GLOW);
        List<String> missing = new ArrayList<>();
        for (String b : want) if (!bones.contains(b)) missing.add(b);
        CoreTests.eq(h, List.of(), missing, "bones his model lacks");
        int tw = g.getAsJsonObject("description").get("texture_width").getAsInt();
        int th = g.getAsJsonObject("description").get("texture_height").getAsInt();
        h.assertTrue(tw >= 128 && th >= 128, "an HD atlas: " + tw + " x " + th);
        CoreTests.eq(h, List.of(2 * tw, 2 * th), pngSize(h, ASSETS + "textures/entity/first_ascendant.png"), "the texture at twice the atlas");
        CoreTests.eq(h, List.of(2 * tw, 2 * th), pngSize(h, ASSETS + "textures/entity/first_ascendant_glowmask.png"), "the glowmask too");
        CoreTests.eq(h, List.of(), unlitGems(h, g), "gems whose front face does not glow");
        int[] glow = unlitGlow(h, g);
        h.assertTrue(glow[0] > 0, "the riposte's glow shows texels");
        CoreTests.eq(h, 0, glow[1], "texels of the riposte's glow (of " + glow[0] + " shown) the glowmask leaves unlit");
        h.succeed();
    }

    private static BufferedImage png(GameTestHelper h, String path) {
        try (InputStream in = open(h, path)) {
            return ImageIO.read(in);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /**
     * The riposte's glow ({@link FirstAscendant#BLADE_GLOW}) on the texture: of every cube's box-UV rect (k (u .. u + 2d +
     * 2w) by k (v .. v + d + h), drawn at k times the atlas) the texels the texture shows (alpha > 0), and how many of them
     * the glowmask leaves transparent: those would be lit by the world, not full-bright. {shown, unlit}.
     */
    private static int[] unlitGlow(GameTestHelper h, JsonObject geo) {
        BufferedImage tex = png(h, ASSETS + "textures/entity/first_ascendant.png");
        BufferedImage glow = png(h, ASSETS + "textures/entity/first_ascendant_glowmask.png");
        int k = tex.getWidth() / geo.getAsJsonObject("description").get("texture_width").getAsInt();
        int shown = 0, unlit = 0;
        for (JsonElement b : geo.getAsJsonArray("bones")) {
            JsonObject o = b.getAsJsonObject();
            if (!FirstAscendant.BLADE_GLOW.equals(o.get("name").getAsString())) continue;
            for (JsonElement c : o.getAsJsonArray("cubes")) {
                JsonObject cube = c.getAsJsonObject();
                int u = cube.getAsJsonArray("uv").get(0).getAsInt(), v = cube.getAsJsonArray("uv").get(1).getAsInt();
                int w = Math.round(cube.getAsJsonArray("size").get(0).getAsFloat());
                int ht = Math.round(cube.getAsJsonArray("size").get(1).getAsFloat());
                int d = Math.round(cube.getAsJsonArray("size").get(2).getAsFloat());
                for (int x = k * u; x < k * (u + 2 * d + 2 * w); x++) {
                    for (int y = k * v; y < k * (v + d + ht); y++) {
                        if ((tex.getRGB(x, y) >>> 24) == 0) continue;
                        shown++;
                        if ((glow.getRGB(x, y) >>> 24) == 0) unlit++;
                    }
                }
            }
        }
        return new int[]{shown, unlit};
    }

    /**
     * The lit gems whose front face (box UV: the north face at u + depth, v + depth, width by height) has a transparent
     * pixel in the glowmask (drawn at twice the atlas), as "bone (x, y)": a gem there would show its realm unlit.
     */
    private static List<String> unlitGems(GameTestHelper h, JsonObject geo) {
        BufferedImage glow = png(h, ASSETS + "textures/entity/first_ascendant_glowmask.png");
        int k = glow.getWidth() / geo.getAsJsonObject("description").get("texture_width").getAsInt();
        List<String> unlit = new ArrayList<>();
        int gems = 0;
        for (JsonElement b : geo.getAsJsonArray("bones")) {
            JsonObject o = b.getAsJsonObject();
            if (!FirstAscendant.GEMS.contains(o.get("name").getAsString())) continue;
            for (JsonElement c : o.getAsJsonArray("cubes")) {
                gems++;
                JsonObject cube = c.getAsJsonObject();
                int u = cube.getAsJsonArray("uv").get(0).getAsInt(), v = cube.getAsJsonArray("uv").get(1).getAsInt();
                int w = (int) Math.floor(cube.getAsJsonArray("size").get(0).getAsFloat() + 1e-6);
                int ht = (int) Math.floor(cube.getAsJsonArray("size").get(1).getAsFloat() + 1e-6);
                int d = (int) Math.floor(cube.getAsJsonArray("size").get(2).getAsFloat() + 1e-6);
                for (int x = k * (u + d); x < k * (u + d + w); x++) {
                    for (int y = k * (v + d); y < k * (v + d + ht); y++) {
                        if ((glow.getRGB(x, y) >>> 24) == 0) unlit.add(o.get("name").getAsString() + " (" + x + ", " + y + ")");
                    }
                }
            }
        }
        CoreTests.eq(h, FirstAscendant.GEMS.size(), gems, "one gem cube per realm");
        return unlit;
    }

    /**
     * The gem of a realm shows only in that realm's phase (none in stage 5); his plates show in the four realms and are
     * gone in stage 5, B3b's wings and halo show only there (the break between them: AscendedLookTests); the riposte's
     * glow only in its window.
     */
    @GameTest(template = CoreTests.FLOOR, batch = ART)
    public static void gemsShowOnlyTheirRealm(GameTestHelper h) {
        for (int p = 0; p <= FirstAscendant.ASCENDED; p++) {
            FirstAscendant k = (FirstAscendant) EarlierMovesTests.loaded(h, Ascendant.FIRST_ASCENDANT.get(), p, AscensionTier.I);
            h.assertTrue(k.toggledBones().containsAll(FirstAscendant.GEMS) && k.toggledBones().containsAll(FirstAscendant.B3B_BONES)
                    && k.toggledBones().containsAll(FirstAscendant.PLATES) && k.toggledBones().contains(FirstAscendant.BLADE_GLOW),
                    "the gems, his plates, B3b's bones and the riposte's glow are toggled");
            boolean ascended = p == FirstAscendant.ASCENDED;
            for (int g = 0; g < FirstAscendant.GEMS.size(); g++) {
                CoreTests.eq(h, g == p ? 1f : 0f, k.boneShown(FirstAscendant.GEMS.get(g), 0f), FirstAscendant.GEMS.get(g) + " in phase " + p);
            }
            for (String b : FirstAscendant.PLATES) CoreTests.eq(h, ascended ? 0f : 1f, k.boneShown(b, 0f), b + " in phase " + p);
            for (String b : FirstAscendant.B3B_BONES) CoreTests.eq(h, ascended ? 1f : 0f, k.boneShown(b, 0f), b + " in phase " + p);
            CoreTests.eq(h, 0f, k.boneShown(FirstAscendant.BLADE_GLOW, 0f), "no riposte, no glow, in phase " + p);
            k.discard();
        }
        h.succeed();
    }

    /**
     * The blade's colour shows the element (spec §2.2 phase 1): his AI step syncs the element of the standing Elements realm
     * to the clients, and his blade, no other bone (his sword's hilt neither), takes its colour; the realm torn down at the
     * next TRANSITION takes the colour with it.
     */
    @GameTest(template = CoreTests.FLOOR, batch = ART)
    public static void bladeTakesTheElementsColour(GameTestHelper h) {
        FirstAscendant k = AscendantKitTests.knight(h, new BlockPos(1, 2, 1), 0);
        var seq = h.startSequence().thenWaitUntil(() -> h.assertTrue(k.realmUp() == 0 && k.bladeElement() == Element.FROST,
                "the Elements realm stands, its blade frost as the clients see it"));
        for (Element e : Element.values()) {
            seq = seq.thenExecute(() -> k.forceElement(e)).thenIdle(1).thenExecute(() -> {
                CoreTests.eq(h, e, k.bladeElement(), "the blade's element synced");
                CoreTests.eq(h, e.colour, k.boneTint(FirstAscendant.BLADE), "the blade in " + e + "'s colour");
                for (String other : List.of(FirstAscendant.SWORD, "body", "right_hand", "crown", FirstAscendant.GEMS.getFirst())) {
                    CoreTests.eq(h, -1, k.boneTint(other), other + " untinted");
                }
            });
        }
        seq.thenExecute(() -> k.setHealth(k.getMaxHealth() * 0.80f)).thenIdle(2).thenExecute(() -> {
            h.assertTrue(k.phase() == 1 && k.inScene(), "the Ender TRANSITION runs");
            h.assertTrue(k.bladeElement() == null, "no element without the Elements realm");
            CoreTests.eq(h, -1, k.boneTint(FirstAscendant.BLADE), "the blade as drawn again");
        }).thenSucceed();
    }

    /**
     * A knight killed in the Elements realm lets his blade's colour go at his death: dying, he takes no AI step that would
     * sync it, so without that his blade would hold the element through his DEATH scene.
     */
    @GameTest(template = CoreTests.FLOOR, batch = ART)
    public static void aDyingKnightsBladeLetsItsColourGo(GameTestHelper h) {
        FirstAscendant k = AscendantKitTests.knight(h, new BlockPos(1, 2, 1), 0);
        h.startSequence().thenWaitUntil(() -> h.assertTrue(k.realmUp() == 0 && k.bladeElement() == Element.FROST,
                "the Elements realm stands, its blade frost as the clients see it")).thenExecute(() -> {
            k.forceElement(Element.MAGMA);
        }).thenIdle(1).thenExecute(() -> {
            CoreTests.eq(h, Element.MAGMA.colour, k.boneTint(FirstAscendant.BLADE), "the blade in magma's colour");
            k.kill();
            h.assertTrue(k.isDeadOrDying(), "he is dying");
            h.assertTrue(k.bladeElement() == null, "no element on a dying knight's blade");
            CoreTests.eq(h, -1, k.boneTint(FirstAscendant.BLADE), "the blade as drawn");
        }).thenIdle(5).thenExecute(() -> {
            h.assertTrue(k.isDeadOrDying() && k.realmUp() == 0, "his DEATH scene runs, the realm still standing");
            h.assertTrue(k.bladeElement() == null, "still no element on his blade");
        }).thenSucceed();
    }

    /**
     * His four realm looks and his ascended form's (decision E4c; B3b decision H): a loop per look, "phase4" for the
     * change into the Void realm and "phase5" for his break, his 2.0 set with them, the fallbacks; every other boss keeps
     * three looks and its set exactly as before.
     */
    @GameTest(template = CoreTests.FLOOR, batch = ART)
    public static void realmLoopsAndTransitions(GameTestHelper h) {
        FirstAscendant k = (FirstAscendant) EarlierMovesTests.loaded(h, Ascendant.FIRST_ASCENDANT.get(), 3, AscensionTier.I);
        CoreTests.eq(h, 5, k.lookStages(), "four realm looks and his ascended form's");
        CoreTests.eq(h, List.of("idle", "idle_p2", "idle_p3", "idle_p4", "idle_p5", "idle_p5"), List.of(k.stageLoop("idle", 0),
                k.stageLoop("idle", 1), k.stageLoop("idle", 2), k.stageLoop("idle", 3), k.stageLoop("idle", 4), k.stageLoop("idle", 5)),
                "his idle per look, capped at the fifth");
        CoreTests.eq(h, List.of("phase2", "phase3", "phase4", "phase5"), List.of(k.transitionClip(1), k.transitionClip(2),
                k.transitionClip(3), k.transitionClip(4)), "his realm changes and his break");
        CoreTests.eq(h, List.of("idle", "idle_p2", "idle_p3", "idle_p4", "idle_p5", "walk", "walk_p2", "walk_p3", "walk_p4", "walk_p5",
                "intro", "phase2", "phase3", "phase4", "phase5", "death", "stagger"), k.fullAnimationNames(), "his 2.0 set");
        CoreTests.eq(h, List.of("idle_p5", "idle"), k.animationChain("idle_p5"), "his ascended idle falls back to idle");
        CoreTests.eq(h, List.of("walk_p5", "walk"), k.animationChain("walk_p5"), "his flight to walk");
        CoreTests.eq(h, List.of("phase5", "phase"), k.animationChain("phase5"), "his break to phase");
        CoreTests.eq(h, List.of("idle_p4", "idle"), k.animationChain("idle_p4"), "the Void realm's idle falls back to idle");
        CoreTests.eq(h, List.of("walk_p4", "walk"), k.animationChain("walk_p4"), "its walk to walk");
        CoreTests.eq(h, List.of("phase4", "phase"), k.animationChain("phase4"), "its change to phase");
        // The server's length of his change into the Void realm (the scene's speed is fitted to it): phase4's, his own.
        Map<String, Float> clips = BossClips.read("first_ascendant");
        CoreTests.eq(h, "phase4", BossAnimations.pick(k.animationChain(k.transitionClip(k.phase())), clips::containsKey),
                "his change into the Void realm plays phase4");
        // sceneClipTicks resolves through transitionClip(phase()): the name pins it (every candidate, phase2 to phase4 and
        // phase, is 70 ticks long, so the length alone would pass through any of them).
        CoreTests.eq(h, "phase4", k.transitionClip(k.phase()), "the clip his change into the Void realm resolves through");
        CoreTests.eq(h, (double) clips.get(k.transitionClip(k.phase())), k.sceneClipTicks(BossScene.TRANSITION),
                "its length, the scene's clip ticks");
        // His break plays phase5, 140 ticks long (the scene's own length, transitionByStage), at speed 1 in its cinematic scene.
        FirstAscendant k5 = (FirstAscendant) EarlierMovesTests.loaded(h, Ascendant.FIRST_ASCENDANT.get(), FirstAscendant.ASCENDED, AscensionTier.I);
        CoreTests.eq(h, "phase5", k5.transitionClip(k5.phase()), "his break resolves through phase5");
        CoreTests.eq(h, (double) clips.get("phase5"), k5.sceneClipTicks(BossScene.TRANSITION), "its length, the break's clip ticks");
        CoreTests.eq(h, 140.0, (double) clips.get("phase5"), "140 ticks");
        k5.discard();
        CelestialBoss titan = Titans.FROST_TITAN.get().create(h.getLevel());
        CoreTests.eq(h, 3, titan.lookStages(), "every other boss: three looks");
        CoreTests.eq(h, List.of("idle", "idle_p2", "idle_p3", "walk", "walk_p2", "walk_p3", "intro", "phase2", "phase3", "death", "stagger"),
                titan.fullAnimationNames(), "the ten's set unchanged");
        CoreTests.eq(h, "idle_p3", titan.stageLoop("idle", 3), "capped at its third look, as phaseVariant");
        CoreTests.eq(h, "phase3", titan.transitionClip(3), "no fourth change for the ten");
        CoreTests.eq(h, List.of("phase4"), titan.animationChain("phase4"), "phase4 is nothing of theirs");
        // Every other boss of the mod looks its clips up exactly as before his fourth and fifth looks: three looks, the
        // names of the three-look phaseVariant, the same fallbacks.
        int others = 0;
        for (EntityType<?> type : BuiltInRegistries.ENTITY_TYPE) {
            if (!EntityType.getKey(type).getNamespace().equals(CelestialAscent.MODID)) continue;
            if (!(type.create(h.getLevel()) instanceof CelestialBoss b) || b instanceof FirstAscendant) continue;
            others++;
            String move = b.moveAnimationName(), id = EntityType.getKey(type).getPath();
            CoreTests.eq(h, 3, b.lookStages(), id + ": three looks");
            List<String> set = new ArrayList<>();
            for (int p = 0; p < 3; p++) set.add(CelestialBoss.phaseVariant("idle", p));
            for (int p = 0; p < 3; p++) set.add(CelestialBoss.phaseVariant(move, p));
            set.addAll(List.of("intro", "phase2", "phase3", "death", "stagger"));
            CoreTests.eq(h, set, b.fullAnimationNames(), id + ": its 2.0 set");
            for (int p = 0; p <= FirstAscendant.ASCENDED; p++) {
                CoreTests.eq(h, CelestialBoss.phaseVariant("idle", p), b.stageLoop("idle", p), id + ": idle in stage index " + p);
                CoreTests.eq(h, CelestialBoss.phaseVariant(move, p), b.stageLoop(move, p), id + ": move in stage index " + p);
                CoreTests.eq(h, "phase" + (Math.min(Math.max(p, 1), 2) + 1), b.transitionClip(p), id + ": change into " + p);
            }
            for (String n : List.of("idle_p2", "idle_p3", move + "_p2", move + "_p3", "phase2", "phase3")) {
                CoreTests.eq(h, List.of(n, n.startsWith("phase") ? "phase" : n.substring(0, n.length() - 3)), b.animationChain(n),
                        id + ": " + n + "'s fallback");
            }
            for (String n : List.of("idle_p4", move + "_p4", "phase4", "idle_p5", move + "_p5", "phase5")) CoreTests.eq(h, List.of(n), b.animationChain(n), id + ": no " + n);
            b.discard();
        }
        h.assertTrue(others >= 10, "the ten other bosses checked, was " + others);
        k.discard();
        titan.discard();
        h.succeed();
    }

    /**
     * Out of a clip cut short, every other boss blends exactly as before: no class of theirs below CelestialBoss declares
     * cutBlendTicks (his alone does), and the default answers the normal length (for every state, a sample of clips). He
     * pops into the loop after an attack that ended early, also on a frame where his state still says ATTACK (the stop
     * arrives before the state), and after his grounding pulse (its clip "phase" outlasts it), and into the scenes his
     * CUT_POPS name for an attack clip, the stagger or "phase", and blends into every other scene at his normal length.
     */
    @GameTest(template = CoreTests.FLOOR, batch = ART)
    public static void cutClipsBlendAsBeforeButHis(GameTestHelper h) {
        int others = 0;
        List<String> overrides = new ArrayList<>();
        for (EntityType<?> type : BuiltInRegistries.ENTITY_TYPE) {
            if (!EntityType.getKey(type).getNamespace().equals(CelestialAscent.MODID)) continue;
            if (!(type.create(h.getLevel()) instanceof CelestialBoss b) || b instanceof FirstAscendant) continue;
            others++;
            String id = EntityType.getKey(type).getPath();
            for (Class<?> c = b.getClass(); c != CelestialBoss.class; c = c.getSuperclass()) {
                if (declaresCutBlendTicks(c)) overrides.add(id + ": " + c.getName());
            }
            List<String> cuts = new ArrayList<>(b.moveset().stream().map(BossAttack::animationName).toList());
            cuts.add("stagger");
            cuts.add(null);
            for (CelestialBoss.AnimState next : CelestialBoss.AnimState.values()) {
                for (String cut : cuts) {
                    for (String into : List.of("idle", "walk", "stagger", "death", "phase2", "phase3", "intro")) {
                        CoreTests.eq(h, b.mainBlendTicks(), b.cutBlendTicks(cut, next, into), id + ": " + cut + " cut into " + next + " " + into);
                    }
                }
            }
            b.discard();
        }
        h.assertTrue(others >= 10, "the ten other bosses checked, was " + others);
        CoreTests.eq(h, List.of(), overrides, "classes but his that declare cutBlendTicks");
        h.assertTrue(declaresCutBlendTicks(FirstAscendant.class), "his class declares cutBlendTicks");
        FirstAscendant k = Ascendant.FIRST_ASCENDANT.get().create(h.getLevel());
        h.assertTrue(k.mainBlendTicks() != FirstAscendant.CUT_BLEND, "his pop is shorter than his blend");
        List<String> cuts = new ArrayList<>(k.moveset().stream().map(BossAttack::animationName).toList());
        String pulse = BossAnimations.pick(k.animationChain(BossAi.GROUNDING_PULSE.animationName()), BossClips.read("first_ascendant")::containsKey);
        CoreTests.eq(h, "phase", pulse, "his grounding pulse plays phase");
        cuts.add(pulse);
        for (String cut : cuts) {
            for (CelestialBoss.AnimState loop : List.of(CelestialBoss.AnimState.IDLE, CelestialBoss.AnimState.MOVE, CelestialBoss.AnimState.ATTACK)) {
                CoreTests.eq(h, FirstAscendant.CUT_BLEND, k.cutBlendTicks(cut, loop, "idle_p2"), cut + ": an early end pops into the loop (" + loop + ")");
            }
        }
        cuts.add("stagger");
        for (String cut : cuts) {
            List<String> pops = FirstAscendant.CUT_POPS.getOrDefault(cut, List.of());
            for (String scene : List.of("stagger", "death", "phase2", "phase3", "phase4", "phase5")) {
                CelestialBoss.AnimState next = scene.equals("stagger") ? CelestialBoss.AnimState.STAGGER
                        : scene.equals("death") ? CelestialBoss.AnimState.DEATH : CelestialBoss.AnimState.TRANSITION;
                CoreTests.eq(h, pops.contains(scene) ? FirstAscendant.CUT_BLEND : k.mainBlendTicks(), k.cutBlendTicks(cut, next, scene),
                        cut + " cut into " + scene);
            }
        }
        for (String cut : FirstAscendant.CUT_POPS.keySet()) h.assertTrue(cuts.contains(cut), "CUT_POPS names his clip " + cut);
        k.discard();
        h.succeed();
    }

    /** Whether a class itself declares (overrides) cutBlendTicks. */
    private static boolean declaresCutBlendTicks(Class<?> c) {
        try {
            c.getDeclaredMethod("cutBlendTicks", String.class, CelestialBoss.AnimState.class, String.class);
            return true;
        } catch (NoSuchMethodException e) {
            return false;
        }
    }

    /** Converted: his file has every clip of his 2.0 set, the 1.x "phase", and each attack's own clip as long as its attack. */
    @GameTest(template = CoreTests.FLOOR, batch = ART)
    public static void everyClipOfHisSetIsThere(GameTestHelper h) {
        FirstAscendant k = Ascendant.FIRST_ASCENDANT.get().create(h.getLevel());
        h.assertTrue(k.fullAnimationSet(), "converted (the full 2.0 set)");
        Map<String, Float> clips = BossClips.read("first_ascendant");
        List<String> missing = new ArrayList<>();
        for (String n : k.fullAnimationNames()) if (!clips.containsKey(n)) missing.add(n);
        if (!clips.containsKey("phase")) missing.add("phase");
        int unanimated = 0;
        for (BossAttack a : k.moveset()) {
            if (!a.isAnimated()) {
                // a move of his ascended form whose clip is not made yet: stage 5 only, and it plays none
                h.assertTrue(a.allowedIn(FirstAscendant.ASCENDED) && !a.allowedIn(FirstAscendant.VOID), a.id + " plays no clip: a stage-5 move only");
                unanimated++;
                continue;
            }
            Float ticks = clips.get("attack." + a.id);
            if (ticks == null || Math.round(ticks) != a.duration()) missing.add("attack." + a.id + " (" + ticks + " for " + a.duration() + ")");
        }
        CoreTests.eq(h, List.of(), missing, "his clips");
        CoreTests.eq(h, 17, k.moveset().size() - unanimated, "his seventeen animated attacks, each with its own clip");
        k.discard();
        h.succeed();
    }
}

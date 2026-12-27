package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.weapons.CelestialWeapon;
import com.celestialascent.weapons.WeaponKind;
import com.celestialascent.weapons.Weapons;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

/** The weapons' look at stages IV and V (spec §1.6): a sprite per stage, the titan blades' gem layers, the models' overrides. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class WeaponLookTests {
    private WeaponLookTests() {}

    /** The Stellar sword's stage III star (gen_weapons' ornament, white on the blade) and the set's gold it takes from IV. */
    static final int STAR_X = 12, STAR_Y = 4, STAR_WHITE = 0xFFFFFFFF, STAR_GOLD = 0xFFF0CC60;

    /**
     * Every one of the 15 melee weapons and tools has a 16 by 16 sprite for each of the five stages (the titan sword and
     * battleaxe, the only two, a gem layer too), and its item model overrides stage 2, 3, 4 and 5 in that order (the last
     * match wins), each with its stage's model, which draws that stage's own sprite (and gem layer); stage I is the base
     * model's. Stages IV and V each add something: a weapon's look (its layers together) differs from the stage before.
     * Stage III's features stay: the Stellar sword's stage III star is still drawn at stages IV and V, where it lies on the
     * glowing edge line in the set's gold. The ten bows and crossbows look like vanilla's: their models have only that
     * parent.
     */
    @GameTest(template = CoreTests.FLOOR, batch = ArmorLookTests.LOOK)
    public static void everyWeaponHasItsFiveSprites(GameTestHelper h) {
        List<String> problems = new ArrayList<>(), gems = new ArrayList<>();
        int weapons = 0, ranged = 0;
        for (Item item : Weapons.all()) {
            String id = BuiltInRegistries.ITEM.getKey(item).getPath();
            WeaponKind kind = ((CelestialWeapon) item).kind();
            if (kind.ranged()) {
                CoreTests.eq(h, "{\"parent\":\"minecraft:item/" + kind.key + "\"}", json(h, ArmorLookTests.ASSETS + "models/item/" + id + ".json").toString(), id + "'s model");
                ranged++;
                continue;
            }
            boolean gem = CelestialWeapon.infusable(new ItemStack(item));
            if (gem) gems.add(id);
            JsonObject model = json(h, ArmorLookTests.ASSETS + "models/item/" + id + ".json");
            List<Integer> stages = new ArrayList<>();
            for (JsonElement o : model.getAsJsonArray("overrides")) {
                JsonObject ov = o.getAsJsonObject();
                int st = ov.getAsJsonObject("predicate").get(CelestialAscent.MODID + ":stage").getAsInt();
                stages.add(st);
                if (!ov.get("model").getAsString().equals(CelestialAscent.MODID + ":item/" + id + "_stage" + st)) problems.add(id + ": stage " + st + "'s model");
            }
            if (!stages.equals(List.of(2, 3, 4, 5))) problems.add(id + ": overrides " + stages);
            for (int st = 1; st <= 5; st++) {
                JsonObject textures = (st == 1 ? model : json(h, ArmorLookTests.ASSETS + "models/item/" + id + "_stage" + st + ".json"))
                        .getAsJsonObject("textures");
                String layer0 = texture(textures, "layer0"), layer1 = texture(textures, "layer1");
                if (!SPRITES.concat(id + "_" + st).equals(layer0)) problems.add(id + " at stage " + st + ": layer0 is " + layer0);
                if (!Objects.equals(gem ? SPRITES.concat(id + "_gem_" + st) : null, layer1)) problems.add(id + " at stage " + st + ": layer1 is " + layer1);
                for (String layer : layers(id, st, gem)) {
                    BufferedImage im = ArmorLookTests.png(h, ArmorLookTests.ASSETS + "textures/item/weapons/" + layer + ".png");
                    if (im.getWidth() != 16 || im.getHeight() != 16) problems.add(layer + ": not 16 by 16");
                }
            }
            for (int st = 4; st <= 5; st++) {
                if (Arrays.equals(look(h, id, st - 1, gem), look(h, id, st, gem))) problems.add(id + ": stage " + st + " looks like stage " + (st - 1));
            }
            weapons++;
        }
        CoreTests.eq(h, List.of("titan_battleaxe", "titan_sword"), gems.stream().sorted().toList(), "the weapons with a gem layer");
        for (int st = 3; st <= 5; st++) {
            BufferedImage im = ArmorLookTests.png(h, ArmorLookTests.ASSETS + "textures/item/weapons/stellar_sword_" + st + ".png");
            int want = st == 3 ? STAR_WHITE : STAR_GOLD;
            if (im.getRGB(STAR_X, STAR_Y) != want) {
                problems.add("stellar_sword_" + st + ": the stage III star at (" + STAR_X + ", " + STAR_Y + ") is " + Integer.toHexString(im.getRGB(STAR_X, STAR_Y))
                        + ", not " + Integer.toHexString(want));
            }
        }
        CoreTests.eq(h, List.of(), problems, "the weapons' sprites and models");
        CoreTests.eq(h, 15, weapons, "the 15 melee weapons and tools");
        CoreTests.eq(h, 10, ranged, "the ten bows and crossbows");
        h.succeed();
    }

    /** Where a weapon model's textures point: the weapon sprites' folder. */
    static final String SPRITES = CelestialAscent.MODID + ":item/weapons/";

    static JsonObject json(GameTestHelper h, String path) {
        try (InputStream in = ArmorLookTests.open(h, path)) {
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** A model's texture by its key, or null. */
    static String texture(JsonObject textures, String key) {
        return textures.has(key) ? textures.get(key).getAsString() : null;
    }

    /** A weapon's sprites at a stage: its own, and its gem layer for the two that have one. */
    static List<String> layers(String id, int stage, boolean gem) {
        return gem ? List.of(id + "_" + stage, id + "_gem_" + stage) : List.of(id + "_" + stage);
    }

    /** A weapon's look at a stage: every pixel of its layers, one after the other. */
    static int[] look(GameTestHelper h, String id, int stage, boolean gem) {
        List<String> layers = layers(id, stage, gem);
        int[] px = new int[16 * 16 * layers.size()];
        for (int i = 0; i < layers.size(); i++) {
            ArmorLookTests.png(h, ArmorLookTests.ASSETS + "textures/item/weapons/" + layers.get(i) + ".png").getRGB(0, 0, 16, 16, px, i * 256, 16);
        }
        return px;
    }
}

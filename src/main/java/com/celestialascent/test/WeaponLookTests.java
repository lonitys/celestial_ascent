package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.weapons.CelestialWeapon;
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
import java.util.List;

/** The weapons' look at stages IV and V (spec §1.6): a sprite per stage, the titan blades' gem layers, the models' overrides. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class WeaponLookTests {
    private WeaponLookTests() {}

    /** The Stellar sword's stage III star (gen_weapons' ornament, white on the blade) and the set's gold it takes from IV. */
    static final int STAR_X = 12, STAR_Y = 4, STAR_WHITE = 0xFFFFFFFF, STAR_GOLD = 0xFFF0CC60;

    /**
     * Every one of the 15 weapons has a 16 by 16 sprite for each of the five stages (the titan sword and battleaxe a gem
     * layer too), and its item model overrides stage 2, 3, 4 and 5 in that order (the last match wins), each with its
     * stage's model. Stage III's features stay: the Stellar sword's stage III star is still drawn at stages IV and V, where
     * it lies on the glowing edge line in the set's gold.
     */
    @GameTest(template = CoreTests.FLOOR, batch = ArmorLookTests.LOOK)
    public static void everyWeaponHasItsFiveSprites(GameTestHelper h) {
        List<String> problems = new ArrayList<>();
        int weapons = 0;
        for (Item item : Weapons.all()) {
            String id = BuiltInRegistries.ITEM.getKey(item).getPath();
            boolean gem = CelestialWeapon.infusable(new ItemStack(item));
            JsonObject model;
            try (InputStream in = ArmorLookTests.open(h, ArmorLookTests.ASSETS + "models/item/" + id + ".json")) {
                model = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            List<Integer> stages = new ArrayList<>();
            for (JsonElement o : model.getAsJsonArray("overrides")) {
                JsonObject ov = o.getAsJsonObject();
                int st = ov.getAsJsonObject("predicate").get(CelestialAscent.MODID + ":stage").getAsInt();
                stages.add(st);
                if (!ov.get("model").getAsString().equals(CelestialAscent.MODID + ":item/" + id + "_stage" + st)) problems.add(id + ": stage " + st + "'s model");
            }
            if (!stages.equals(List.of(2, 3, 4, 5))) problems.add(id + ": overrides " + stages);
            for (int st = 1; st <= 5; st++) {
                for (String layer : gem ? List.of(id + "_" + st, id + "_gem_" + st) : List.of(id + "_" + st)) {
                    BufferedImage im = ArmorLookTests.png(h, ArmorLookTests.ASSETS + "textures/item/weapons/" + layer + ".png");
                    if (im.getWidth() != 16 || im.getHeight() != 16) problems.add(layer + ": not 16 by 16");
                }
            }
            weapons++;
        }
        for (int st = 3; st <= 5; st++) {
            BufferedImage im = ArmorLookTests.png(h, ArmorLookTests.ASSETS + "textures/item/weapons/stellar_sword_" + st + ".png");
            int want = st == 3 ? STAR_WHITE : STAR_GOLD;
            if (im.getRGB(STAR_X, STAR_Y) != want) {
                problems.add("stellar_sword_" + st + ": the stage III star at (" + STAR_X + ", " + STAR_Y + ") is " + Integer.toHexString(im.getRGB(STAR_X, STAR_Y))
                        + ", not " + Integer.toHexString(want));
            }
        }
        CoreTests.eq(h, List.of(), problems, "the weapons' sprites and models");
        CoreTests.eq(h, 15, weapons, "the 15 weapons");
        h.succeed();
    }
}

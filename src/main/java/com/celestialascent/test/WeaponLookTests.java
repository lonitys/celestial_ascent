package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.evolution.Stages;
import com.celestialascent.evolution.perk.PerkChoices;
import com.celestialascent.evolution.perk.PerkOption;
import com.celestialascent.evolution.perk.Perks;
import com.celestialascent.evolution.socket.Sockets;
import com.celestialascent.titans.Element;
import com.celestialascent.titans.Titans;
import com.celestialascent.weapons.CelestialWeapon;
import com.celestialascent.weapons.Consumables;
import com.celestialascent.weapons.WeaponKind;
import com.celestialascent.weapons.Weapons;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ChargedProjectiles;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.stream.Stream;

/**
 * The weapons' look at every stage: the 3D models of every kind, their icons and the bows' and crossbows' draws, and the
 * sprites of the weapons that have no 3D look yet ({@link #FLAT}).
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class WeaponLookTests {
    private WeaponLookTests() {}

    /** The Stellar sword's stage III star (gen_weapons' ornament, white on the blade) and the set's gold it takes from IV. */
    static final int STAR_X = 12, STAR_Y = 4, STAR_WHITE = 0xFFFFFFFF, STAR_GOLD = 0xFFF0CC60;

    /**
     * The melee weapons and tools that have no 3D look yet and show a flat sprite, all of them: a set that is drawn leaves this
     * list, and any other weapon without its models fails the test below.
     */
    static final Set<String> FLAT = Set.of("imperial_sword", "imperial_battleaxe", "imperial_multitool", "stellar_sword", "stellar_battleaxe", "stellar_multitool",
            "void_sword", "void_battleaxe", "void_multitool", "ascendant_sword", "ascendant_battleaxe", "ascendant_multitool");

    /**
     * Every one of the {@link #FLAT} weapons and tools has a 16 by 16 sprite for each of the five stages, and its item model
     * overrides stage 2, 3, 4 and 5 in that order (the last match wins), each with its stage's model, which draws that stage's
     * own sprite and nothing else; stage I is the base model's. Stages IV and V each add something: a weapon's look differs from
     * the stage before. Stage III's features stay: the Stellar sword's stage III star is still drawn at stages IV and V, where it
     * lies on the glowing edge line in the set's gold.
     */
    @GameTest(template = CoreTests.FLOOR, batch = ArmorLookTests.LOOK)
    public static void everyFlatWeaponHasItsFiveSprites(GameTestHelper h) {
        List<String> problems = new ArrayList<>();
        Set<String> weapons = new TreeSet<>();
        for (Item item : Weapons.all()) {
            String id = BuiltInRegistries.ITEM.getKey(item).getPath();
            if (!FLAT.contains(id)) continue;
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
                if (layer1 != null) problems.add(id + " at stage " + st + ": layer1 is " + layer1);
                BufferedImage im = ArmorLookTests.png(h, ArmorLookTests.ASSETS + "textures/item/weapons/" + id + "_" + st + ".png");
                if (im.getWidth() != 16 || im.getHeight() != 16) problems.add(id + "_" + st + ": not 16 by 16");
            }
            for (int st = 4; st <= 5; st++) {
                if (Arrays.equals(look(h, id, st - 1, false), look(h, id, st, false))) problems.add(id + ": stage " + st + " looks like stage " + (st - 1));
            }
            weapons.add(id);
        }
        for (int st = 3; st <= 5; st++) {
            BufferedImage im = ArmorLookTests.png(h, ArmorLookTests.ASSETS + "textures/item/weapons/stellar_sword_" + st + ".png");
            int want = st == 3 ? STAR_WHITE : STAR_GOLD;
            if (im.getRGB(STAR_X, STAR_Y) != want) {
                problems.add("stellar_sword_" + st + ": the stage III star at (" + STAR_X + ", " + STAR_Y + ") is " + Integer.toHexString(im.getRGB(STAR_X, STAR_Y))
                        + ", not " + Integer.toHexString(want));
            }
        }
        CoreTests.eq(h, List.of(), problems, "the flat weapons' sprites and models");
        CoreTests.eq(h, new TreeSet<>(FLAT), weapons, "the flat weapons");
        h.succeed();
    }

    /** What a weapon is seen doing: its geometry's name for it, and the item properties at that moment. */
    private record Shown(String state, float pulling, float pull, float charged) {}

    /** On both sides of each of vanilla's marks (its bow.json and crossbow.json). */
    private static final List<Shown> BOW = List.of(new Shown("idle", 0, 0, 0), new Shown("pull0", 1, 0, 0), new Shown("pull0", 1, 0.64f, 0),
            new Shown("pull1", 1, 0.65f, 0), new Shown("pull1", 1, 0.89f, 0), new Shown("pull2", 1, 0.9f, 0), new Shown("pull2", 1, 1.5f, 0));
    private static final List<Shown> CROSSBOW = List.of(new Shown("idle", 0, 0, 0), new Shown("pull0", 1, 0, 0), new Shown("pull0", 1, 0.57f, 0),
            new Shown("pull1", 1, 0.58f, 0), new Shown("pull1", 1, 0.99f, 0), new Shown("pull2", 1, 1, 0), new Shown("arrow", 0, 0, 1));

    /** A sword, battleaxe or multitool looks the same whatever it does. */
    private static final List<Shown> MELEE = List.of(new Shown("idle", 0, 0, 0));

    private static List<Shown> shown(WeaponKind kind) {
        return switch (kind) {
            case BOW -> BOW;
            case CROSSBOW -> CROSSBOW;
            case SWORD, BATTLEAXE, MULTITOOL -> MELEE;
        };
    }

    /**
     * Each of the 25 weapons shows, at each of the five stages and at each moment of a bow's or crossbow's draw, that stage's own
     * look: the last of its model's overrides that fits, as the game picks it. A look is the 3D geometry of its stage and
     * draw, with what glows on it drawn without shade, and in the inventory the stage's 32 by 32 icon (a loaded crossbow's
     * shows its bolt). An icon has a gem layer if the weapon takes an element, and only then. Each stage's icon differs from
     * the stage before, and a loaded crossbow's from the unloaded one's. Only a melee weapon may have no geometry, and it is one of
     * the {@link #FLAT} ones then.
     */
    @GameTest(template = CoreTests.FLOOR, batch = ArmorLookTests.LOOK)
    public static void everyWeaponShowsItsStageAndDraw(GameTestHelper h) {
        List<String> problems = new ArrayList<>();
        int weapons = 0;
        for (Item item : Weapons.all()) {
            WeaponKind kind = ((CelestialWeapon) item).kind();
            weapons++;
            String id = BuiltInRegistries.ITEM.getKey(item).getPath();
            boolean flat = !Files.exists(assets("models", "item", "weapon3d", id));
            if (!kind.ranged() && flat != FLAT.contains(id)) problems.add(id + (flat ? " has no 3D look" : " has a 3D look and is still one of the flat weapons"));
            if (flat && !kind.ranged()) continue;
            JsonObject model = json(h, ArmorLookTests.ASSETS + "models/item/" + id + ".json");
            if (!model.has("overrides")) {
                problems.add(id + ": one look for all its stages and draws");
                continue;
            }
            boolean gem = CelestialWeapon.infusable(new ItemStack(item));
            for (int st = 1; st <= Stages.MAX_STAGE; st++) {
                for (Shown s : shown(kind)) {
                    String where = id + " at stage " + st + ", " + s, name = picked(model, id, st, s);
                    JsonObject look = json(h, ArmorLookTests.ASSETS + "models/item/" + name + ".json");
                    String geometry = GEOMETRY + id + "/" + st + "_" + s.state();
                    if (!inHand(geometry).equals(look.get("base"))) problems.add(where + ": " + name + " is not " + geometry + " in a hand");
                    String icon = st + (s.state().equals("arrow") ? "_arrow" : "");
                    if (!look.has("perspectives")) continue;
                    JsonObject sprites = look.getAsJsonObject("perspectives").getAsJsonObject("gui").getAsJsonObject("textures");
                    if (!SPRITES.concat(id + "_" + icon).equals(texture(sprites, "layer0"))) problems.add(where + ": layer0 is " + texture(sprites, "layer0"));
                    if (!Objects.equals(gem ? SPRITES.concat(id + "_gem_" + icon) : null, texture(sprites, "layer1"))) problems.add(where + ": layer1 is " + texture(sprites, "layer1"));
                    for (JsonElement layer : sprites.asMap().values()) {
                        BufferedImage im = ArmorLookTests.png(h, file("textures", layer.getAsString(), ".png"));
                        if (im.getWidth() != 32 || im.getHeight() != 32) problems.add(layer + ": not 32 by 32");
                    }
                }
                if (st > 1 && Arrays.equals(look(h, id, st - 1, gem), look(h, id, st, gem))) problems.add(id + ": stage " + st + "'s icon looks like stage " + (st - 1) + "'s");
                if (kind == WeaponKind.CROSSBOW && Arrays.equals(look(h, id, st, gem), look(h, layers(id, st + "_arrow", gem)))) problems.add(id + ": stage " + st + "'s loaded icon looks unloaded");
            }
        }
        CoreTests.eq(h, List.of(), problems, "the weapons' looks");
        CoreTests.eq(h, 25, weapons, "the 25 weapons");
        h.succeed();
    }

    /** The model a weapon shows: of its overrides whose every value is reached the last, or its own (ItemOverrides). */
    private static String picked(JsonObject model, String id, int stage, Shown s) {
        Map<String, Float> now = Map.of(CelestialAscent.MODID + ":stage", (float) stage, "minecraft:pulling", s.pulling(), "minecraft:pull", s.pull(),
                "minecraft:charged", s.charged());
        String name = id;
        for (JsonElement o : model.getAsJsonArray("overrides")) {
            boolean fits = o.getAsJsonObject().getAsJsonObject("predicate").entrySet().stream()
                    .allMatch(p -> now.getOrDefault(p.getKey(), Float.NEGATIVE_INFINITY) >= p.getValue().getAsFloat());
            if (fits) name = o.getAsJsonObject().get("model").getAsString().replace(CelestialAscent.MODID + ":item/", "");
        }
        return name;
    }

    /** What a look's base must be: the geometry's display, its body, and what glows on it. */
    private static JsonObject inHand(String geometry) {
        return JsonParser.parseString("""
                {"parent": "%1$s", "loader": "neoforge:composite", "item_render_order": ["body", "glow"],
                 "children": {"body": {"parent": "%1$s"}, "glow": {"parent": "%1$s_glow", "render_type": "celestialascent:weapon_glow"}}}
                """.formatted(geometry)).getAsJsonObject();
    }

    /**
     * How many elements and faces a 3D weapon may have, what glows on it included (an element whose faces glow in part lies in
     * both files and counts once). The last stage may have more.
     */
    static final int ELEMENTS = 125, FACES = 650, LAST_ELEMENTS = 140, LAST_FACES = 720;

    /** Wherever a 3D weapon is shown in 3D; in the inventory it is the flat icon. */
    private static final Set<String> VIEWS = Set.of("thirdperson_righthand", "thirdperson_lefthand", "firstperson_righthand", "firstperson_lefthand",
            "head", "ground", "fixed");

    /**
     * Every geometry file of a 3D weapon (whatever lies in models/item/weapon3d) is one the game can load and keeps to the
     * budget. Every bow and crossbow has them all: each stage, each draw, and for each what glows on it, none of them empty; so has
     * any other weapon that has one. A tinted face has the index the game tints (1), and there are some on every weapon that takes
     * an element, on no other. All files of a stage have the same pose for each view, and draw with that stage's own texture, 128
     * by 128 with something on it. Each draw's shape (body and glow together) differs from the draw before, and from the same draw
     * a stage before.
     */
    @GameTest(template = CoreTests.FLOOR, batch = ArmorLookTests.LOOK)
    public static void everyWeaponGeometryIsWholeAndWithinTheBudget(GameTestHelper h) {
        List<String> problems = new ArrayList<>();
        Set<String> want = new TreeSet<>(), tinted = new TreeSet<>(), takesElement = new TreeSet<>();
        List<String[]> pairs = new ArrayList<>();
        for (Item item : Weapons.all()) {
            String id = BuiltInRegistries.ITEM.getKey(item).getPath();
            WeaponKind kind = ((CelestialWeapon) item).kind();
            if (!Files.exists(assets("models", "item", "weapon3d", id))) {
                if (kind.ranged()) problems.add(id + ": no 3D look");
                continue;
            }
            List<String> states = shown(kind).stream().map(Shown::state).distinct().toList();
            for (int st = 1; st <= Stages.MAX_STAGE; st++) {
                for (int i = 0; i < states.size(); i++) {
                    String name = id + "/" + st + "_" + states.get(i);
                    for (String part : List.of("", "_glow")) want.add(name + part);
                    if (i > 0) pairs.add(new String[]{name, id + "/" + st + "_" + states.get(i - 1)});
                    if (st > 1) pairs.add(new String[]{name, id + "/" + (st - 1) + "_" + states.get(i)});
                }
                BufferedImage im = ArmorLookTests.png(h, file("textures", GEOMETRY + id + "_" + st, ".png"));
                if (im.getWidth() != 128 || im.getHeight() != 128) problems.add(id + "_" + st + ": its texture is not 128 by 128");
                if (Arrays.stream(im.getRGB(0, 0, im.getWidth(), im.getHeight(), null, 0, im.getWidth())).allMatch(p -> p >>> 24 == 0)) problems.add(id + "_" + st + ": its texture is empty");
            }
            if (CelestialWeapon.infusable(new ItemStack(item))) takesElement.add(id);
        }
        Map<String, Set<String>> elements = new TreeMap<>();
        Map<String, Integer> faces = new TreeMap<>();
        Map<String, JsonObject> poses = new TreeMap<>();
        Set<String> found = new TreeSet<>();
        for (String path : files("models", "item", "weapon3d")) {
            String name = path.replaceFirst("\\.json$", "");
            found.add(name);
            JsonObject model = json(h, ArmorLookTests.ASSETS + "models/item/weapon3d/" + path);
            String whole = name.replaceFirst("_glow$", ""), stage = whole.replaceFirst("_[^_]*$", "");
            String views = views(model.getAsJsonObject("display"));
            if (views != null) problems.add(name + ": " + views);
            else if (!model.get("display").equals(poses.computeIfAbsent(stage, k -> model.getAsJsonObject("display")))) problems.add(name + ": not posed as its stage's other files");
            for (var t : model.getAsJsonObject("textures").entrySet()) {
                if (!t.getValue().getAsString().equals(GEOMETRY + stage.replace('/', '_'))) problems.add(name + ": " + t.getKey() + " is " + t.getValue());
            }
            if (model.getAsJsonArray("elements").isEmpty()) problems.add(name + ": empty");
            for (JsonElement e : model.getAsJsonArray("elements")) {
                JsonObject element = e.getAsJsonObject();
                String wrong = wrong(element, model.getAsJsonObject("textures"), name.endsWith("_glow"));
                if (wrong != null) problems.add(name + ": " + wrong + " in " + e);
                elements.computeIfAbsent(whole, k -> new TreeSet<>()).add(element.get("from") + " " + element.get("to") + " " + element.get("rotation"));
                faces.merge(whole, element.getAsJsonObject("faces").size(), Integer::sum);
                if (element.getAsJsonObject("faces").asMap().values().stream().anyMatch(f -> f.getAsJsonObject().has("tintindex"))) tinted.add(whole.substring(0, whole.indexOf('/')));
            }
        }
        elements.forEach((name, all) -> {
            boolean last = name.contains("/" + Stages.MAX_STAGE + "_");
            if (all.size() > (last ? LAST_ELEMENTS : ELEMENTS) || faces.get(name) > (last ? LAST_FACES : FACES)) problems.add(name + ": " + all.size() + " elements, " + faces.get(name) + " faces");
        });
        for (String[] p : pairs) {
            if (elements.containsKey(p[0]) && elements.get(p[0]).equals(elements.get(p[1]))) problems.add(p[0] + ": the shape of " + p[1]);
        }
        for (String name : want) if (!found.contains(name)) problems.add(name + ": missing");
        for (String name : found) if (!want.contains(name)) problems.add(name + ": no weapon's");
        CoreTests.eq(h, List.of(), problems, "the 3D weapons' geometry");
        CoreTests.eq(h, takesElement, tinted, "the 3D weapons with tinted faces");
        h.succeed();
    }

    /** What is wrong with a geometry file's poses (null: it has none), or null: one for each of the {@link #VIEWS}, none of size 0. */
    private static String views(JsonObject display) {
        if (display == null || !display.keySet().equals(VIEWS)) return "poses for " + (display == null ? "nothing" : display.keySet());
        for (var view : display.entrySet()) {
            JsonObject pose = view.getValue().getAsJsonObject();
            for (String part : List.of("rotation", "translation", "scale")) {
                if (!pose.has(part) || pose.getAsJsonArray(part).size() != 3) return view.getKey() + " has no " + part;
            }
            for (JsonElement scale : pose.getAsJsonArray("scale")) if (scale.getAsFloat() <= 0) return view.getKey() + " has scale " + scale;
        }
        return null;
    }

    /** What the game would refuse, or draw wrongly, in an element of a geometry file, or null. */
    private static String wrong(JsonObject element, JsonObject textures, boolean glow) {
        for (int i = 0; i < 3; i++) {
            float from = element.getAsJsonArray("from").get(i).getAsFloat(), to = element.getAsJsonArray("to").get(i).getAsFloat();
            if (from < -16 || to > 32 || from > to) return "coordinates";
        }
        if (element.has("rotation")) {
            JsonObject turn = element.getAsJsonObject("rotation");
            float angle = Math.abs(turn.get("angle").getAsFloat());
            if (angle != 0 && angle != 22.5f && angle != 45 || !List.of("x", "y", "z").contains(turn.get("axis").getAsString())) return "rotation";
        }
        if (glow != (element.has("light_emission") && element.get("light_emission").getAsInt() == 15)) return "light";
        if (element.getAsJsonObject("faces").isEmpty()) return "no face";
        for (JsonElement f : element.getAsJsonObject("faces").asMap().values()) {
            JsonObject face = f.getAsJsonObject();
            for (JsonElement uv : face.getAsJsonArray("uv")) if (uv.getAsFloat() < 0 || uv.getAsFloat() > 16) return "uv";
            if (!textures.has(face.get("texture").getAsString().substring(1))) return "texture";
            if (face.has("tintindex") && face.get("tintindex").getAsInt() != 1) return "tint";
        }
        return null;
    }

    /**
     * The hand dips when another weapon comes into it, one of the same kind at another stage or of another element too: their
     * models look different, and without the dip one would turn into the other in the hand. It does not for what changes on a
     * weapon while it is held, swung, drawn or loaded; stage I is the same with its component and without.
     */
    @GameTest(template = CoreTests.FLOOR, batch = ArmorLookTests.LOOK)
    public static void theHandDipsForAnotherLookOnly(GameTestHelper h) {
        Map<String, Consumer<ItemStack>> changes = Map.of("wear", s -> s.setDamageValue(s.getDamageValue() + 1), "a loaded bolt",
                s -> s.set(DataComponents.CHARGED_PROJECTILES, ChargedProjectiles.of(new ItemStack(Items.ARROW))), "resonance", s -> s.set(Stages.RESONANCE.get(), 7),
                "oil", s -> s.set(Consumables.OIL.get(), 1200L), "a perk", s -> s.set(Perks.PERKS.get(), new PerkChoices(PerkOption.A, PerkOption.NONE, PerkOption.NONE, PerkOption.NONE)),
                "a socket", s -> s.set(Sockets.SOCKETS.get(), List.of(ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "frost_titan"))),
                "an enchantment's glint", s -> s.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true), "a name", s -> s.set(DataComponents.CUSTOM_NAME, Component.literal("Whisper")));
        List<String> problems = new ArrayList<>();
        int weapons = 0;
        for (Item item : Weapons.all()) {
            weapons++;
            boolean element = CelestialWeapon.infusable(new ItemStack(item));
            if (dips(new ItemStack(item), look(item, 1, null))) problems.add(item + ": dips for stage I's component");
            for (int st = 1; st <= Stages.MAX_STAGE; st++) {
                ItemStack held = look(item, st, element ? Element.FROST : null);
                String what = item + " at stage " + st;
                if (dips(held, held.copy())) problems.add(what + ": dips for its own copy");
                if (!held.getItem().shouldCauseReequipAnimation(held, held.copy(), true)) problems.add(what + ": no dip for another slot");
                changes.forEach((name, change) -> {
                    ItemStack now = held.copy();
                    change.accept(now);
                    h.assertTrue(!ItemStack.matches(held, now), what + ": " + name + " changes it");
                    if (dips(held, now)) problems.add(what + ": dips for " + name);
                });
                for (int other = 1; other <= Stages.MAX_STAGE; other++) {
                    if (other != st && !dips(held, look(item, other, element ? Element.FROST : null))) problems.add(what + ": no dip for stage " + other);
                }
                if (element && (!dips(held, look(item, st, Element.MAGMA)) || !dips(held, look(item, st, null)))) problems.add(what + ": no dip for another element, or none");
                for (Item other : Weapons.all()) {
                    if (other != item && !dips(look(item, st, null), look(other, st, null))) problems.add(what + ": no dip for " + other);
                }
            }
        }
        CoreTests.eq(h, List.of(), problems, "when the hand dips");
        CoreTests.eq(h, 25, weapons, "the 25 weapons");
        h.succeed();
    }

    private static boolean dips(ItemStack before, ItemStack now) {
        return before.getItem().shouldCauseReequipAnimation(before, now, false);
    }

    private static ItemStack look(Item item, int stage, Element element) {
        ItemStack s = new ItemStack(item);
        s.set(Stages.STAGE.get(), stage);
        if (element != null) s.set(Titans.ELEMENT.get(), element);
        return s;
    }

    /** Every model file of the mod names only models and textures of the mod's that exist (vanilla's are not looked for). */
    @GameTest(template = CoreTests.FLOOR, batch = ArmorLookTests.LOOK)
    public static void everyModelNamesFilesThatExist(GameTestHelper h) {
        Set<String> missing = new TreeSet<>();
        int[] named = new int[1];
        for (String path : files("models")) {
            named(json(h, ArmorLookTests.ASSETS + "models/" + path), (folder, name) -> {
                named[0]++;
                String file = folder.equals("models") ? file(folder, name, ".json") : file(folder, name, ".png");
                if (WeaponLookTests.class.getResource(file) == null) missing.add(path + ": " + file);
            });
        }
        CoreTests.eq(h, Set.of(), missing, "files that a model names and that do not exist");
        h.assertTrue(named[0] > 1000, "the models name " + named[0] + " models and textures");
        h.succeed();
    }

    /** Every model and texture of the mod's that a model file names, at any depth: (models or textures, its name). */
    private static void named(JsonElement in, BiConsumer<String, String> out) {
        if (in.isJsonArray()) in.getAsJsonArray().forEach(e -> named(e, out));
        if (!in.isJsonObject()) return;
        for (var e : in.getAsJsonObject().entrySet()) {
            boolean model = (e.getKey().equals("parent") || e.getKey().equals("model")) && e.getValue().isJsonPrimitive();
            if (model && ours(e.getValue())) out.accept("models", e.getValue().getAsString());
            if (e.getKey().equals("textures")) {
                e.getValue().getAsJsonObject().asMap().values().stream().filter(WeaponLookTests::ours).forEach(t -> out.accept("textures", t.getAsString()));
            } else {
                named(e.getValue(), out);
            }
        }
    }

    private static boolean ours(JsonElement name) {
        return name.getAsString().startsWith(CelestialAscent.MODID + ":");
    }

    /** The file of a model or texture of the mod's, by its full name. */
    private static String file(String folder, String name, String type) {
        return ArmorLookTests.ASSETS + folder + "/" + name.substring(name.indexOf(':') + 1) + type;
    }

    /** A file or folder of the mod's assets. */
    private static Path assets(String... path) {
        return ModList.get().getModFileById(CelestialAscent.MODID).getFile()
                .findResource(Stream.concat(Stream.of("assets", CelestialAscent.MODID), Stream.of(path)).toArray(String[]::new));
    }

    /** Every file below a folder of the mod's assets, by its path from there. */
    private static List<String> files(String... folder) {
        Path root = assets(folder);
        try (Stream<Path> all = Files.walk(root)) {
            return all.filter(Files::isRegularFile).map(p -> root.relativize(p).toString().replace('\\', '/')).sorted().toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Where a weapon model's textures point: the weapon sprites' folder. */
    static final String SPRITES = CelestialAscent.MODID + ":item/weapons/";
    /** Where a 3D weapon's geometry points for its texture, and its item model for its geometry. */
    private static final String GEOMETRY = CelestialAscent.MODID + ":item/weapon3d/";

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

    /** A weapon's sprites at a stage: its own, and its gem layer if it has one. */
    static List<String> layers(String id, int stage, boolean gem) {
        return layers(id, String.valueOf(stage), gem);
    }

    /** The same by the sprites' name ending: the stage, for a loaded crossbow with {@code _arrow}. */
    private static List<String> layers(String id, String ending, boolean gem) {
        return gem ? List.of(id + "_" + ending, id + "_gem_" + ending) : List.of(id + "_" + ending);
    }

    /** A weapon's look at a stage: every pixel of its layers, one after the other. */
    static int[] look(GameTestHelper h, String id, int stage, boolean gem) {
        return look(h, layers(id, stage, gem));
    }

    private static int[] look(GameTestHelper h, List<String> layers) {
        return layers.stream().map(layer -> ArmorLookTests.png(h, ArmorLookTests.ASSETS + "textures/item/weapons/" + layer + ".png"))
                .flatMapToInt(im -> Arrays.stream(im.getRGB(0, 0, im.getWidth(), im.getHeight(), null, 0, im.getWidth()))).toArray();
    }
}

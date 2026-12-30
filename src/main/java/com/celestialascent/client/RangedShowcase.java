package com.celestialascent.client;

import com.celestialascent.CelestialAscent;
import com.celestialascent.armor.ArmorStages;
import com.celestialascent.evolution.Stages;
import com.celestialascent.titans.Element;
import com.celestialascent.titans.Titans;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.Rotations;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ChargedProjectiles;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.IntFunction;
import java.util.function.Supplier;
import java.util.stream.IntStream;

import static com.celestialascent.client.Showcase.CLEAR;
import static com.celestialascent.client.Showcase.STEPS;
import static com.celestialascent.client.Showcase.client;
import static com.celestialascent.client.Showcase.cmd;

/**
 * Showcase steps for the bows and crossbows (dev only, part of {@link Showcase}; frames {@code d1_*}, a filter that starts
 * with {@code d1_} runs them alone): each draw and load state in the first person with either main hand and from outside,
 * vanilla's in the same poses, in frames, on the ground, in the inventory, with the enchantments' glint, at night, and the
 * four elements. The frames {@code d1_stage_*} (alone under a filter that starts with it) show the five evolution stages in the
 * same poses, and the last one's elements. {@link MeleeShowcase} poses its weapons with the same steps.
 */
final class RangedShowcase {
    private RangedShowcase() {}

    /** The stage shown where one stage stands for all. */
    private static final int STAGE = 3;
    /** Whose weapons and armour are shown (the environment variable {@code CA_RANGED_SET}); the ids below name the Titan's. */
    private static final String SET = System.getenv().getOrDefault("CA_RANGED_SET", "titan");
    static final String[] ELEMENTS = {"frost", "tide", "storm", "magma"};
    private static final double Z = 0.5;

    /** A step that only prepares the next ones' frames has no name (and runs under any filter). */
    static final String SETUP = null;

    /** A lawn high in the air by day, a wall of bricks behind it. */
    static void ground() {
        add(100, SETUP, CameraType.FIRST_PERSON, p -> {
            cmd(p, "gamemode creative");
            cmd(p, "tp @s 0.5 210 0.5 0 0");
            p.getAbilities().flying = true;
            p.onUpdateAbilities();
        });
        add(40, SETUP, CameraType.FIRST_PERSON, p -> {
            for (String c : List.of("weather clear", "gamerule doDaylightCycle false", "gamerule doMobSpawning false", "gamerule doWeatherCycle false",
                    "gamerule sendCommandFeedback false", "gamerule doEntityDrops false", "kill @e[type=!player]", "fill -24 200 -12 24 212 24 minecraft:air",
                    "fill -24 199 -12 24 199 24 minecraft:grass_block", "fill -10 200 14 10 203 14 minecraft:stone_bricks",
                    "fill -10 204 14 10 204 14 minecraft:stone_brick_slab", "fill -9 200 13 -9 204 13 minecraft:spruce_log",
                    "fill 9 200 13 9 204 13 minecraft:spruce_log", "clear @s")) cmd(p, c);
            p.getAbilities().flying = false;
            p.onUpdateAbilities();
        });
        day(true);
    }

    /** {@code stagesOnly}: nothing but the five evolution stages. */
    static void build(boolean stagesOnly) {
        ground();
        stages();
        if (stagesOnly) return;
        for (HumanoidArm arm : new HumanoidArm[]{HumanoidArm.RIGHT, HumanoidArm.LEFT}) {
            String side = arm == HumanoidArm.RIGHT ? "right" : "left";
            mainHand(arm);
            firstPerson("d1_first_" + side + "_titan", () -> weapon("titan_bow", "frost"), () -> weapon("titan_crossbow", "frost"));
            firstPerson("d1_first_" + side + "_vanilla", () -> new ItemStack(Items.BOW), () -> new ItemStack(Items.CROSSBOW));
        }
        around("d1_third_left_titan_bow_3_full", () -> weapon("titan_bow", "frost"), true);
        around("d1_third_left_titan_crossbow_4_loaded", () -> loaded(weapon("titan_crossbow", "frost")), false);
        mainHand(HumanoidArm.RIGHT);
        otherHand();
        for (String el : ELEMENTS) {
            hold("d1_first_element_" + el + "_bow", () -> weapon("titan_bow", el), 32);
            hold("d1_first_element_" + el + "_crossbow", () -> weapon("titan_crossbow", el), 0);
        }
        hold("d1_first_glint_bow", () -> glint(weapon("titan_bow", "frost")), 16);
        hold("d1_first_glint_crossbow", () -> glint(weapon("titan_crossbow", "frost")), 0);
        thirdPerson("d1_third_titan", "titan_bow", "titan_crossbow");
        thirdPerson("d1_third_vanilla", null, null);
        frames();
        dropped();
        stands();
        day(false);
        hold("d1_night_first_bow_idle", () -> weapon("titan_bow", "frost"), 0);
        hold("d1_night_first_bow_full", () -> weapon("titan_bow", "magma"), 32);
        hold("d1_night_first_crossbow", () -> weapon("titan_crossbow", "frost"), 0);
        add(20, "d1_night_stands", CameraType.FIRST_PERSON, p -> standRow(p, 0, STAGE, true));
        day(true);
        inventory();
    }

    /** Every stage of both weapons in the same poses; the last one in the four elements, at night and with its armour. */
    private static void stages() {
        for (int n = 1; n <= Stages.MAX_STAGE; n++) {
            int st = n;
            hold("d1_stage_first_bow_idle_" + st, () -> weapon("titan_bow", "frost", st), 0);
            hold("d1_stage_first_bow_full_" + st, () -> weapon("titan_bow", "frost", st), 34);
            hold("d1_stage_first_crossbow_idle_" + st, () -> weapon("titan_crossbow", "frost", st), 0);
            hold("d1_stage_first_crossbow_loaded_" + st, () -> loaded(weapon("titan_crossbow", "frost", st)), 0);
            around("d1_stage_third_bow_" + st, () -> weapon("titan_bow", "frost", st), true, FRONT_RIGHT);
            around("d1_stage_third_crossbow_" + st, () -> weapon("titan_crossbow", "frost", st), false, FRONT_RIGHT);
        }
        mainHand(HumanoidArm.LEFT);
        for (int n = 1; n <= Stages.MAX_STAGE; n++) {
            int st = n;
            hold("d1_stage_left_bow_idle_" + st, () -> weapon("titan_bow", "frost", st), 0);
            hold("d1_stage_left_bow_full_" + st, () -> weapon("titan_bow", "frost", st), 34);
            hold("d1_stage_left_crossbow_idle_" + st, () -> weapon("titan_crossbow", "frost", st), 0);
            hold("d1_stage_left_crossbow_loaded_" + st, () -> loaded(weapon("titan_crossbow", "frost", st)), 0);
        }
        mainHand(HumanoidArm.RIGHT);
        for (int n = 1; n <= Stages.MAX_STAGE; n++) {
            int st = n;
            hold("d1_stage_glint_bow_" + st, () -> glint(weapon("titan_bow", "frost", st)), 0);
            hold("d1_stage_glint_crossbow_" + st, () -> glint(weapon("titan_crossbow", "frost", st)), 0);
        }
        drop("d1_stage_ground_bow", () -> each(st -> weapon("titan_bow", "frost", st)));
        drop("d1_stage_ground_crossbow", () -> each(st -> weapon("titan_crossbow", "frost", st)));
        int last = Stages.MAX_STAGE;
        around("d1_stage_last_bow_idle", () -> weapon("titan_bow", "frost", last), false, EYES);
        around("d1_stage_last_crossbow_loaded", () -> loaded(weapon("titan_crossbow", "frost", last)), false, EYES);
        around("d1_stage_last_crossbow_loading", () -> weapon("titan_crossbow", "frost", last), true, EYES);
        add(20, "d1_stage_elements_bow", CameraType.FIRST_PERSON, p -> standRow(p, 1, last, false));
        add(20, "d1_stage_elements_crossbow", CameraType.FIRST_PERSON, p -> standRow(p, 2, last, false));
        add(20, "d1_stage_armour", CameraType.FIRST_PERSON, p -> {
            take(p, ItemStack.EMPTY, ItemStack.EMPTY);
            stand(p, 2.1, 3.6, 175, -55, weapon("titan_crossbow", "frost", last), "frost", last);
            stand(p, -1.1, 3.6, 145, -80, weapon("titan_bow", "frost", last), "frost", last);
            cmd(p, "tp @s 0.5 200 0 0 3");
        });
        add(20, "d1_stage_frames", CameraType.FIRST_PERSON, p -> {
            take(p, ItemStack.EMPTY, ItemStack.EMPTY);
            for (int st = 1; st <= last; st++) {
                frame(p, 3 - st, 203, item("celestialascent:titan_bow", "frost", "", st));
                frame(p, 3 - st, 202, item("celestialascent:titan_crossbow", "frost", "", st));
                frame(p, 3 - st, 201, item("celestialascent:titan_crossbow", "frost", "," + BOLT, st));
            }
            cmd(p, "tp @s 0.5 200.8 10.6 0 0");
        });
        day(false);
        add(20, "d1_stage_night", CameraType.FIRST_PERSON, p -> standRow(p, 0, last, false));
        day(true);
        openInventory("d1_stage_icons", inv -> {
            for (int st = 1; st <= last; st++) {
                inv.setItem(17 + st, weapon("titan_bow", "frost", st));
                inv.setItem(26 + st, weapon("titan_crossbow", "frost", st));
                inv.setItem(st - 1, loaded(weapon("titan_crossbow", "frost", st)));
            }
            for (int i = 0; i < 4; i++) {
                inv.setItem(9 + i, weapon("titan_bow", ELEMENTS[i], last));
                inv.setItem(14 + i, weapon("titan_crossbow", ELEMENTS[i], last));
            }
            inv.setItem(24, new ItemStack(Items.BOW));
            inv.setItem(33, new ItemStack(Items.CROSSBOW));
            inv.setItem(6, loaded(new ItemStack(Items.CROSSBOW)));
        });
        dark();
    }

    /**
     * The last stage at night, in the first person and from outside. With a shader pack on (Iris and a pack in the run folder)
     * these and the day's show whether the glow is still drawn ({@link WeaponGlow}).
     */
    private static void dark() {
        int last = Stages.MAX_STAGE;
        day(false);
        hold("d1_stage_dark_first_bow_idle", () -> weapon("titan_bow", "frost", last), 0);
        hold("d1_stage_dark_first_bow_full", () -> weapon("titan_bow", "frost", last), 34);
        hold("d1_stage_dark_first_crossbow_idle", () -> weapon("titan_crossbow", "frost", last), 0);
        hold("d1_stage_dark_first_crossbow_loaded", () -> loaded(weapon("titan_crossbow", "frost", last)), 0);
        around("d1_stage_dark_third_bow", () -> weapon("titan_bow", "frost", last), true, FRONT_RIGHT);
        around("d1_stage_dark_third_crossbow", () -> weapon("titan_crossbow", "frost", last), false, FRONT_RIGHT);
        backgrounds("d1_stage_dark");
        day(true);
        backgrounds("d1_stage_day");
    }

    /** The last stage's four elements before nothing but the sky, before nothing but grass, and Magma in the first person. */
    private static void backgrounds(String shot) {
        int last = Stages.MAX_STAGE;
        for (int k = 1; k <= 2; k++) {
            int kinds = k;
            String of = kinds == 1 ? "_bow" : "_crossbow";
            add(20, shot + "_sky" + of, CameraType.FIRST_PERSON, p -> {
                standRow(p, kinds, last, false);
                cmd(p, "execute as @e[type=armor_stand] at @s run tp @s ~ ~4 ~");
                cmd(p, "tp @s 0.5 200 -0.5 0 -34");
            });
            add(20, shot + "_grass" + of, CameraType.FIRST_PERSON, p -> {
                standRow(p, kinds, last, false);
                cmd(p, "setblock 0 203 1 minecraft:barrier");
                cmd(p, "tp @s 0.5 204 1.5 0 58");
            });
            add(1, SETUP, CameraType.FIRST_PERSON, p -> cmd(p, "setblock 0 203 1 minecraft:air"));
        }
        hold(shot + "_magma_bow_full", () -> weapon("titan_bow", "magma", last), 34);
        hold(shot + "_magma_crossbow_loaded", () -> loaded(weapon("titan_crossbow", "magma", last)), 0);
    }

    // ------------------------------------------------------------------ steps

    static void add(int ticks, String shot, CameraType camera, Consumer<ServerPlayer> action) {
        STEPS.add(new Showcase.Step(ticks, action, shot, 0, 0, camera));
    }

    static void day(boolean day) {
        add(30, SETUP, CameraType.FIRST_PERSON, p -> cmd(p, "time set " + (day ? 6000 : 18000)));
    }

    private static ItemStack weapon(String id, String element) {
        return weapon(id, element, STAGE);
    }

    static ItemStack weapon(String id, String element, int stage) {
        ItemStack s = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, id.replace("titan_", SET + "_"))));
        s.set(ArmorStages.STAGE.get(), stage);
        if (element != null && SET.equals("titan")) s.set(Titans.ELEMENT.get(), Element.valueOf(element.toUpperCase(java.util.Locale.ROOT)));
        return s;
    }

    private static ItemStack loaded(ItemStack s) {
        s.set(DataComponents.CHARGED_PROJECTILES, ChargedProjectiles.of(new ItemStack(Items.ARROW)));
        return s;
    }

    static ItemStack glint(ItemStack s) {
        s.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
        return s;
    }

    /** The local player stands at the stage's middle and looks at the wall, the weapon in the main hand; the use key is up. */
    static void take(ServerPlayer p, ItemStack main, ItemStack off) {
        cmd(p, CLEAR);
        cmd(p, "kill @e[type=arrow]");
        cmd(p, "tp @s 0.5 200 " + Z + " 0 4");
        p.getInventory().clearContent();
        p.setItemInHand(InteractionHand.MAIN_HAND, main);
        p.setItemInHand(InteractionHand.OFF_HAND, off);
        p.getInventory().setItem(20, new ItemStack(Items.ARROW, 64));
        key(false);
        eye(null);
    }

    static void mainHand(HumanoidArm arm) {
        add(10, SETUP, CameraType.FIRST_PERSON, p -> client(() -> {
            Minecraft.getInstance().options.mainHand().set(arm);
            Minecraft.getInstance().options.broadcastOptions();
        }));
    }

    private static void key(boolean down) {
        client(() -> Minecraft.getInstance().options.keyUse.setDown(down));
    }

    /** What the picture is taken from: an entity, or the player (null). */
    private static void eye(Entity from) {
        client(() -> {
            Minecraft mc = Minecraft.getInstance();
            Entity e = from == null || mc.level == null ? null : mc.level.getEntity(from.getId());
            mc.setCameraEntity(e == null ? mc.player : e);
        });
    }

    /** The first person needs the HUD on: the game draws no hand without it. */
    static void hand() {
        client(() -> Minecraft.getInstance().options.hideGui = false);
    }

    /** A weapon in the main hand in the first person, the use key held for some ticks (0: only held). */
    static void hold(String shot, Supplier<ItemStack> weapon, int use) {
        add(14, SETUP, CameraType.FIRST_PERSON, p -> take(p, weapon.get(), ItemStack.EMPTY));
        add(use == 0 ? 6 : use, shot, CameraType.FIRST_PERSON, p -> {
            hand();
            if (use > 0) key(true);
        });
    }

    private static void firstPerson(String shot, Supplier<ItemStack> bow, Supplier<ItemStack> crossbow) {
        hold(shot + "_bow_0_idle", bow, 0);
        hold(shot + "_bow_1_start", bow, 9);
        hold(shot + "_bow_2_half", bow, 17);
        hold(shot + "_bow_3_full", bow, 34);
        hold(shot + "_crossbow_0_idle", crossbow, 0);
        hold(shot + "_crossbow_1_loading", crossbow, 10);
        hold(shot + "_crossbow_2_loading", crossbow, 22);
        hold(shot + "_crossbow_3_drawn", crossbow, 40);
        // the key goes up: it is loaded
        add(14, shot + "_crossbow_4_loaded", CameraType.FIRST_PERSON, p -> {
            hand();
            key(false);
        });
    }

    /** A torch in the other hand: seen beside an idle weapon, out of sight while it is drawn or loaded; and the weapon there. */
    private static void otherHand() {
        ItemStack torch = new ItemStack(Items.TORCH);
        for (String kind : new String[]{"bow", "crossbow"}) {
            add(14, SETUP, CameraType.FIRST_PERSON, p -> take(p, weapon("titan_" + kind, "frost"), torch.copy()));
            add(6, "d1_offhand_" + kind + "_idle_torch_seen", CameraType.FIRST_PERSON, p -> hand());
            add(17, "d1_offhand_" + kind + "_used_torch_hidden", CameraType.FIRST_PERSON, p -> {
                hand();
                key(true);
            });
        }
        add(14, SETUP, CameraType.FIRST_PERSON, p -> take(p, loaded(weapon("titan_crossbow", "frost")), torch.copy()));
        add(6, "d1_offhand_crossbow_loaded_torch_hidden", CameraType.FIRST_PERSON, p -> hand());
        add(14, SETUP, CameraType.FIRST_PERSON, p -> take(p, torch.copy(), weapon("titan_bow", "frost")));
        add(6, "d1_offhand_bow_in_it", CameraType.FIRST_PERSON, p -> hand());
    }

    // ------------------------------------------------------------------ from outside

    /** Where the pictures of the player are taken from: name, x and z from the player, yaw. */
    record Eye(String name, double x, double z, float yaw) {}

    private static final List<Eye> EYES = List.of(new Eye("front", 0, 2.7, 180), new Eye("right", -2.7, 0.6, -90), new Eye("left", 2.7, 0.6, 90),
            new Eye("back", 0, -2.7, 0), new Eye("front_right", -1.9, 2.2, -140));
    static final List<Eye> FRONT_RIGHT = EYES.subList(4, 5);

    /** Every state from every side; {@code bow} null: vanilla's. */
    private static void thirdPerson(String shot, String bow, String crossbow) {
        Supplier<ItemStack> b = () -> bow == null ? new ItemStack(Items.BOW) : weapon(bow, "frost");
        Supplier<ItemStack> x = () -> crossbow == null ? new ItemStack(Items.CROSSBOW) : weapon(crossbow, "frost");
        around(shot + "_bow_0_idle", b, false);
        around(shot + "_bow_3_full", b, true);
        around(shot + "_crossbow_0_idle", x, false);
        around(shot + "_crossbow_3_loading", x, true);
        around(shot + "_crossbow_4_loaded", () -> loaded(x.get()), false);
    }

    private static void around(String shot, Supplier<ItemStack> weapon, boolean use) {
        around(shot, weapon, use, EYES);
    }

    static void around(String shot, Supplier<ItemStack> weapon, boolean use, List<Eye> eyes) {
        add(14, SETUP, CameraType.FIRST_PERSON, p -> take(p, weapon.get(), ItemStack.EMPTY));
        add(use ? 34 : 4, SETUP, CameraType.FIRST_PERSON, p -> {
            if (use) key(true);
        });
        look(shot, eyes);
    }

    /** Pictures of the player as they are now; the only one's name needs no side. */
    static void look(String shot, List<Eye> eyes) {
        for (Eye eye : eyes) {
            add(8, eyes.size() == 1 ? shot : shot + "_" + eye.name(), CameraType.FIRST_PERSON, p -> {
                ArmorStand stand = EntityType.ARMOR_STAND.create(p.serverLevel());
                stand.setInvisible(true);
                stand.setNoGravity(true);
                stand.moveTo(0.5 + eye.x(), 199.55, Z + eye.z(), eye.yaw(), 4);
                stand.setYHeadRot(eye.yaw());
                stand.setYBodyRot(eye.yaw());
                p.serverLevel().addFreshEntity(stand);
                com.celestialascent.core.Scheduler.later(p.serverLevel(), 3, () -> eye(stand));
            });
        }
    }

    // ------------------------------------------------------------------ frames, the ground, stands, the inventory

    private static String item(String id, String element, String more) {
        return item(id, element, more, STAGE);
    }

    static String item(String id, String element, String more, int stage) {
        return "{id:\"" + id.replace("titan_", SET + "_") + "\",count:1,components:{" + (id.startsWith("minecraft") ? "" : "\"celestialascent:armor_stage\":" + stage
                + (element == null || !SET.equals("titan") ? "" : ",\"celestialascent:element\":\"" + element + "\"")) + more + "}}";
    }

    private static final String BOLT = "\"minecraft:charged_projectiles\":[{id:\"minecraft:arrow\",count:1}]";

    private static void frame(ServerPlayer p, int x, int y, String item) {
        cmd(p, "summon item_frame " + x + " " + y + " 13 {Facing:2b,Fixed:1b,Item:" + item + "}");
    }

    private static void frames() {
        add(20, "d1_frames", CameraType.FIRST_PERSON, p -> {
            take(p, ItemStack.EMPTY, ItemStack.EMPTY);
            for (int i = 0; i < 4; i++) {
                frame(p, 3 - i, 203, item("celestialascent:titan_bow", ELEMENTS[i], ""));
                frame(p, 3 - i, 202, item("celestialascent:titan_crossbow", ELEMENTS[i], ""));
                frame(p, 3 - i, 201, item("celestialascent:titan_crossbow", ELEMENTS[i], "," + BOLT));
            }
            frame(p, -1, 203, item("celestialascent:titan_bow", null, ""));
            frame(p, -1, 202, item("celestialascent:titan_crossbow", null, ""));
            frame(p, -1, 201, item("celestialascent:titan_bow", "frost", ",\"minecraft:enchantment_glint_override\":true"));
            frame(p, -2, 203, item("minecraft:bow", null, ""));
            frame(p, -2, 202, item("minecraft:crossbow", null, ""));
            frame(p, -2, 201, item("minecraft:bow", null, "\"minecraft:enchantment_glint_override\":true"));
            frame(p, -3, 203, item("celestialascent:titan_sword", "frost", ""));
            cmd(p, "tp @s 1 200.8 9.4 0 0");
        });
    }

    private static void dropped() {
        drop("d1_ground", () -> List.of(weapon("titan_bow", "frost"), weapon("titan_crossbow", "frost"), loaded(weapon("titan_crossbow", "magma")),
                new ItemStack(Items.BOW), new ItemStack(Items.CROSSBOW), weapon("titan_sword", "frost")));
    }

    /** Items side by side on the ground, at two moments of their turn. */
    static void drop(String shot, Supplier<List<ItemStack>> items) {
        add(20, shot + "_a", CameraType.FIRST_PERSON, p -> {
            take(p, ItemStack.EMPTY, ItemStack.EMPTY);
            int i = 0;
            for (ItemStack s : items.get()) {
                ItemEntity e = new ItemEntity(p.serverLevel(), 3 - i++, 200, 3.4, s, 0, 0, 0);
                e.setNeverPickUp();
                p.serverLevel().addFreshEntity(e);
            }
            cmd(p, "tp @s 0.5 200 0.2 0 24");
        });
        add(16, shot + "_b", CameraType.FIRST_PERSON, p -> {});
    }

    static List<ItemStack> each(IntFunction<ItemStack> ofStage) {
        return IntStream.rangeClosed(1, Stages.MAX_STAGE).mapToObj(ofStage).toList();
    }

    private static final String[] PIECES = {"boots", "leggings", "chestplate", "helmet"};
    private static final EquipmentSlot[] SLOTS = {EquipmentSlot.FEET, EquipmentSlot.LEGS, EquipmentSlot.CHEST, EquipmentSlot.HEAD};

    /** A stand for each element, the weapon raised before it; {@code kinds}: 0 both in turn, 1 bows, 2 loaded crossbows. */
    private static void standRow(ServerPlayer p, int kinds, int stage, boolean armoured) {
        take(p, ItemStack.EMPTY, ItemStack.EMPTY);
        for (int i = 0; i < 4; i++) {
            boolean bow = kinds == 0 ? i % 2 == 0 : kinds == 1;
            stand(p, 3.2 - i * 1.8, 4.4, 160, -80, bow ? weapon("titan_bow", ELEMENTS[i], stage) : loaded(weapon("titan_crossbow", ELEMENTS[i], stage)),
                    armoured ? ELEMENTS[i] : null, stage);
        }
        cmd(p, "tp @s 0.5 200 0 0 3");
    }

    /** One stand, its right arm raised by {@code arm} degrees; {@code armour}: the element of its armour, or null. */
    static void stand(ServerPlayer p, double x, double z, float yaw, float arm, ItemStack weapon, String armour, int stage) {
        ArmorStand s = EntityType.ARMOR_STAND.create(p.serverLevel());
        s.setShowArms(true);
        s.setNoBasePlate(true);
        s.setNoGravity(true);
        s.moveTo(x, 200, z, yaw, 0);
        s.setRightArmPose(new Rotations(arm, -30, 0));
        s.setLeftArmPose(new Rotations(-10, 0, -10));
        if (armour != null) {
            for (int k = 0; k < 4; k++) s.setItemSlot(SLOTS[k], weapon("titan_" + PIECES[k], armour, stage));
        }
        s.setItemSlot(EquipmentSlot.MAINHAND, weapon);
        p.serverLevel().addFreshEntity(s);
    }

    private static void stands() {
        add(20, "d1_elements_bows", CameraType.FIRST_PERSON, p -> standRow(p, 1, STAGE, true));
        add(20, "d1_elements_crossbows", CameraType.FIRST_PERSON, p -> standRow(p, 2, STAGE, true));
    }

    private static void inventory() {
        openInventory("d1_inventory", inv -> {
            for (int i = 0; i < 4; i++) {
                inv.setItem(9 + i, weapon("titan_bow", ELEMENTS[i]));
                inv.setItem(18 + i, weapon("titan_crossbow", ELEMENTS[i]));
                inv.setItem(27 + i, loaded(weapon("titan_crossbow", ELEMENTS[i])));
            }
            inv.setItem(17, weapon("titan_bow", null));
            inv.setItem(26, weapon("titan_crossbow", null));
            inv.setItem(31, glint(weapon("titan_bow", "frost")));
            inv.setItem(14, new ItemStack(Items.BOW));
            inv.setItem(23, new ItemStack(Items.CROSSBOW));
            inv.setItem(32, loaded(new ItemStack(Items.CROSSBOW)));
            inv.setItem(15, weapon("titan_sword", "frost"));
            inv.setItem(24, weapon("titan_battleaxe", "frost"));
            inv.setItem(33, weapon("titan_multitool", null));
            inv.setItem(16, weapon("titan_helmet", "frost"));
            inv.setItem(1, weapon("titan_crossbow", "frost"));
            inv.setItem(2, loaded(weapon("titan_crossbow", "frost")));
        });
    }

    /** The open inventory at two sizes. Slot 13 stays empty: the mouse rests there and a tooltip would cover the rest. */
    static void openInventory(String shot, Consumer<Inventory> fill) {
        for (int scale : new int[]{2, 4}) {
            add(16, SETUP, CameraType.FIRST_PERSON, p -> {
                take(p, weapon("titan_bow", "frost"), ItemStack.EMPTY);
                cmd(p, "gamemode survival");
                fill.accept(p.getInventory());
                client(() -> {
                    Minecraft.getInstance().options.guiScale().set(scale);
                    Minecraft.getInstance().resizeDisplay();
                });
            });
            add(12, shot + "_scale" + scale, CameraType.FIRST_PERSON, p -> client(() -> {
                Minecraft mc = Minecraft.getInstance();
                mc.options.hideGui = false;
                mc.setScreen(new InventoryScreen(mc.player));
            }));
            add(4, SETUP, CameraType.FIRST_PERSON, p -> client(() -> Minecraft.getInstance().setScreen(null)));
        }
        add(6, SETUP, CameraType.FIRST_PERSON, p -> {
            p.getInventory().clearContent();
            cmd(p, "gamemode creative");
            client(() -> {
                Minecraft.getInstance().options.guiScale().set(0);
                Minecraft.getInstance().resizeDisplay();
            });
        });
    }
}

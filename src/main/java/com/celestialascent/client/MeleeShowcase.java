package com.celestialascent.client;

import com.celestialascent.evolution.Stages;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import static com.celestialascent.client.RangedShowcase.ELEMENTS;
import static com.celestialascent.client.RangedShowcase.FRONT_RIGHT;
import static com.celestialascent.client.RangedShowcase.SETUP;
import static com.celestialascent.client.RangedShowcase.add;
import static com.celestialascent.client.RangedShowcase.around;
import static com.celestialascent.client.RangedShowcase.day;
import static com.celestialascent.client.RangedShowcase.drop;
import static com.celestialascent.client.RangedShowcase.each;
import static com.celestialascent.client.RangedShowcase.glint;
import static com.celestialascent.client.RangedShowcase.hand;
import static com.celestialascent.client.RangedShowcase.item;
import static com.celestialascent.client.RangedShowcase.look;
import static com.celestialascent.client.RangedShowcase.mainHand;
import static com.celestialascent.client.RangedShowcase.openInventory;
import static com.celestialascent.client.RangedShowcase.stand;
import static com.celestialascent.client.RangedShowcase.take;
import static com.celestialascent.client.RangedShowcase.weapon;
import static com.celestialascent.client.Showcase.client;
import static com.celestialascent.client.Showcase.cmd;

/**
 * Showcase steps for the swords, battleaxes and multitools (dev only, part of {@link Showcase}; frames {@code d2_*}, a filter that
 * starts with {@code d2_} runs them alone), on {@link RangedShowcase}'s ground and in its poses: the five evolution stages in both
 * hands and from outside, vanilla's in the same place, a swing in five frames, the glint, at night, in frames beside the bow and
 * crossbow of the same stage, on the ground, with the stage V armour, in the four elements and in the inventory.
 */
final class MeleeShowcase {
    private MeleeShowcase() {}

    private static final List<String> KINDS = List.of("sword", "battleaxe", "multitool");
    private static final Map<String, Item> VANILLA = Map.of("sword", Items.NETHERITE_SWORD, "battleaxe", Items.NETHERITE_AXE, "multitool", Items.NETHERITE_PICKAXE);
    /** A swing takes this long under the mining fatigue that {@link #swing} gives, instead of 6 ticks: long enough to stop at. */
    private static final int SWING = 66;
    private static final int LAST = Stages.MAX_STAGE;

    static void build() {
        RangedShowcase.ground();
        for (HumanoidArm arm : new HumanoidArm[]{HumanoidArm.RIGHT, HumanoidArm.LEFT}) {
            mainHand(arm);
            String side = arm == HumanoidArm.RIGHT ? "right" : "left";
            for (String kind : KINDS) {
                for (int st = 1; st <= LAST; st++) {
                    held("d2_" + side + "_" + kind + "_" + st, at(kind, st));
                }
                held("d2_" + side + "_" + kind + "_vanilla", () -> new ItemStack(VANILLA.get(kind)));
            }
        }
        mainHand(HumanoidArm.RIGHT);
        for (String kind : KINDS) {
            for (int st : new int[]{3, LAST}) swing("d2_swing_" + kind + "_" + st, at(kind, st));
            swing("d2_swing_" + kind + "_vanilla", () -> new ItemStack(VANILLA.get(kind)));
            for (int st = 1; st <= LAST; st++) around("d2_third_" + kind + "_" + st, at(kind, st), false, FRONT_RIGHT);
            held("d2_glint_" + kind + "_1", () -> glint(at(kind, 1).get()));
            held("d2_glint_" + kind + "_" + LAST, () -> glint(at(kind, LAST).get()));
        }
        // with a bow or a shield in the other hand
        for (Supplier<ItemStack> other : List.<Supplier<ItemStack>>of(() -> weapon("titan_bow", "frost", LAST), () -> new ItemStack(Items.SHIELD))) {
            add(18, SETUP, CameraType.FIRST_PERSON, p -> take(p, at("sword", LAST).get(), other.get()));
            look("d2_other_hand_" + (other.get().is(Items.SHIELD) ? "shield" : "bow"), FRONT_RIGHT);
        }
        family();
        for (String kind : KINDS) drop("d2_ground_" + kind, () -> each(st -> at(kind, st).get()));
        add(20, "d2_armour", CameraType.FIRST_PERSON, p -> {
            take(p, ItemStack.EMPTY, ItemStack.EMPTY);
            for (int i = 0; i < 3; i++) stand(p, 2.9 - 2.4 * i, 3.8, 160, -70, at(KINDS.get(i), LAST).get(), "frost", LAST);
            cmd(p, "tp @s 0.5 200 -0.2 0 3");
        });
        for (String kind : KINDS.subList(0, 2)) {
            add(20, "d2_elements_" + kind, CameraType.FIRST_PERSON, p -> {
                take(p, ItemStack.EMPTY, ItemStack.EMPTY);
                for (int i = 0; i < 4; i++) stand(p, 3.2 - i * 1.8, 4.4, 160, -80, weapon("titan_" + kind, ELEMENTS[i], LAST), null, LAST);
                cmd(p, "tp @s 0.5 200 0 0 3");
            });
        }
        day(false);
        for (String kind : KINDS) held("d2_night_" + kind, at(kind, LAST));
        around("d2_night_third_sword", at("sword", LAST), false, FRONT_RIGHT);
        day(true);
        openInventory("d2_icons", inv -> {
            // the mouse rests on the middle of the first row: that slot stays empty, or its tooltip covers half of the others
            for (int st = 1; st <= LAST; st++) {
                inv.setItem(st - 1, at("sword", st).get());
                inv.setItem(17 + st, at("battleaxe", st).get());
                inv.setItem(26 + st, at("multitool", st).get());
            }
            for (int i = 0; i < 3; i++) {
                inv.setItem(9 + i, new ItemStack(VANILLA.get(KINDS.get(i))));
                inv.setItem(5 + i, weapon("titan_sword", ELEMENTS[i + 1], LAST));
                inv.setItem(23 + i, weapon("titan_battleaxe", ELEMENTS[i + 1], LAST));
                inv.setItem(14 + i, weapon("titan_bow", "frost", 1 + 2 * i));
            }
        });
    }

    private static Supplier<ItemStack> at(String kind, int stage) {
        return () -> weapon("titan_" + kind, element(kind), stage);
    }

    /** The multitool takes no element. */
    private static String element(String kind) {
        return kind.equals("multitool") ? null : "frost";
    }

    /** A weapon in the main hand in the first person, once the hand is up again (an axe's takes a second after another item). */
    private static void held(String shot, Supplier<ItemStack> weapon) {
        add(28, SETUP, CameraType.FIRST_PERSON, p -> take(p, weapon.get(), ItemStack.EMPTY));
        add(4, shot, CameraType.FIRST_PERSON, p -> hand());
    }

    /**
     * Five moments of one swing in the first person: under a strong mining fatigue it lasts {@value #SWING} ticks. The effect slows
     * the attacks too, and with them the hand on its way up: that half of it is taken off again.
     */
    private static void swing(String shot, Supplier<ItemStack> weapon) {
        int n = 0;
        for (double t : new double[]{.08, .22, .4, .6, .82}) {
            add(28, SETUP, CameraType.FIRST_PERSON, p -> {
                take(p, weapon.get(), ItemStack.EMPTY);
                cmd(p, "effect give @s minecraft:mining_fatigue 60 " + (SWING / 2 - 4) + " true");
                cmd(p, "attribute @s minecraft:generic.attack_speed modifier remove minecraft:effect.mining_fatigue");
            });
            add((int) Math.round(t * SWING), shot + "_" + ++n, CameraType.FIRST_PERSON, p -> {
                hand();
                client(() -> Minecraft.getInstance().player.swing(InteractionHand.MAIN_HAND));
            });
        }
        add(4, SETUP, CameraType.FIRST_PERSON, p -> cmd(p, "effect clear @s"));
    }

    /** The five weapons of a set in frames on a plain wall: a row for each stage, all of them and each row close. */
    private static void family() {
        add(20, SETUP, CameraType.FIRST_PERSON, p -> {
            take(p, ItemStack.EMPTY, ItemStack.EMPTY);
            cmd(p, "fill -10 200 14 10 206 14 minecraft:light_gray_concrete");
            fly(p, true);
        });
        add(24, "d2_family", CameraType.FIRST_PERSON, p -> {
            for (int st = 1; st <= LAST; st++) row(p, st, 206 - st);
            cmd(p, "tp @s 1.5 201.9 10.0 0 0");
        });
        for (int n = 1; n <= LAST; n++) {
            int st = n;
            add(12, "d2_row_" + st, CameraType.FIRST_PERSON, p -> cmd(p, "tp @s 1.5 " + (206.5 - st - 1.62) + " 12.0 0 0"));
        }
        add(10, SETUP, CameraType.FIRST_PERSON, p -> {
            cmd(p, "fill -10 200 14 10 206 14 minecraft:stone_bricks");
            fly(p, false);
        });
    }

    private static void fly(ServerPlayer p, boolean on) {
        p.getAbilities().flying = on;
        p.onUpdateAbilities();
    }

    private static void row(ServerPlayer p, int stage, int y) {
        int x = 3;
        for (String kind : List.of("sword", "battleaxe", "multitool", "bow", "crossbow")) {
            cmd(p, "summon item_frame " + x-- + " " + y + " 13 {Facing:2b,Fixed:1b,Invisible:1b,Item:" + item("celestialascent:titan_" + kind, element(kind), "", stage) + "}");
        }
    }
}

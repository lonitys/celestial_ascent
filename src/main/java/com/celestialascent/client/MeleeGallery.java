package com.celestialascent.client;

import com.celestialascent.armor.SetId;
import com.celestialascent.client.RangedGallery.Place;
import com.celestialascent.client.RangedGallery.Spot;
import com.celestialascent.core.Scheduler;
import com.celestialascent.titans.Element;
import com.celestialascent.titans.Titans;
import com.celestialascent.weapons.WeaponKind;
import com.mojang.authlib.GameProfile;
import com.mojang.blaze3d.platform.Window;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Rotations;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.function.Consumer;

import static com.celestialascent.client.RangedGallery.archer;
import static com.celestialascent.client.RangedGallery.at;
import static com.celestialascent.client.RangedGallery.camera;
import static com.celestialascent.client.RangedGallery.clean;
import static com.celestialascent.client.RangedGallery.frame;
import static com.celestialascent.client.RangedGallery.label;
import static com.celestialascent.client.RangedGallery.light;
import static com.celestialascent.client.RangedGallery.setup;
import static com.celestialascent.client.RangedGallery.show;
import static com.celestialascent.client.RangedGallery.size;
import static com.celestialascent.client.RangedGallery.specks;
import static com.celestialascent.client.RangedGallery.v;
import static com.celestialascent.client.RangedGallery.wear;
import static com.celestialascent.client.Showcase.client;
import static com.celestialascent.client.Showcase.cmd;

/**
 * Showcase steps for the gallery's frames of the swords, battleaxes and multitools (dev only, part of {@link Showcase}; frames
 * {@code d2_*}), in {@link RangedGallery}'s places and with its camera; and the frames that lay all five sets side by side
 * ({@code d2_sets_*}).
 */
final class MeleeGallery {
    private MeleeGallery() {}

    private static final WeaponKind[] KINDS = {WeaponKind.SWORD, WeaponKind.BATTLEAXE, WeaponKind.MULTITOOL};
    private static final WeaponKind[] ALL = {WeaponKind.SWORD, WeaponKind.BATTLEAXE, WeaponKind.MULTITOOL, WeaponKind.BOW, WeaponKind.CROSSBOW};
    private static final SetId[] SETS = SetId.values();
    private static final int DAY = 6000, NIGHT = 18000, LAST = 5;
    private static final Element FROST = Element.FROST, MAGMA = Element.MAGMA, STORM = Element.STORM;
    /** A swing takes this long under the mining fatigue that {@link #swinging} gives, instead of 6 ticks: long enough to stop at. */
    private static final int SWING = 66;

    static void build() {
        setup(5, p -> client(() -> {
            Window w = Minecraft.getInstance().getWindow();
            RangedGallery.sizeBefore = new int[]{w.getWidth(), w.getHeight()};
            size(3840, 2160);
        }));
        at(Place.ZENITH, MeleeGallery::sets);
        at(Place.FROST, MeleeGallery::frost);
        at(Place.CAPITAL, MeleeGallery::capital);
        at(Place.SANCTUM, MeleeGallery::sanctum);
        at(Place.CITADEL, MeleeGallery::citadel);
        at(Place.ZENITH, MeleeGallery::zenith);
        setup(20, RangedGallery::leave);
    }

    private static void frost() {
        lit(new Spot(0.4, 0, 21, 180));
        hand("titan", new Spot(0.4, 0, 21, 180), SetId.TITAN, WeaponKind.SWORD, MAGMA, DAY);
        worn("titan", new Spot(-2, 0, 14, 180), SetId.TITAN, Element.TIDE, WeaponKind.BATTLEAXE, Element.TIDE, 50, 0.5, DAY);
        worn("void_day", new Spot(-2, 0, 14, 180), SetId.VOID, null, WeaponKind.BATTLEAXE, null, 50, 0.5, DAY); // for a shader pack
        stages("titan", new Spot(0, 4, 10, 180), SetId.TITAN, FROST, NIGHT);
        elements(new Spot(0, 4, 10, 180));
        swing("titan", new Spot(19, 0, 3, 180), SetId.TITAN, STORM, WeaponKind.BATTLEAXE, STORM, DAY);
    }

    private static void capital() {
        hand("imperial", new Spot(15, 0, 0, 90), SetId.IMPERIAL, WeaponKind.BATTLEAXE, null, NIGHT);
        worn("imperial", new Spot(13, 0, 0, 90), SetId.IMPERIAL, null, WeaponKind.BATTLEAXE, null, 50, 0.5, NIGHT);
        stages("imperial", new Spot(-2, 4.5, 12, -101), SetId.IMPERIAL, null, NIGHT);
        boss("ender_colossus", new Spot(16, 0, 0, 90), SetId.TITAN, MAGMA, WeaponKind.BATTLEAXE, MAGMA, 9);
    }

    private static void sanctum() {
        hand("stellar", new Spot(3, 0, 11, 160), SetId.STELLAR, WeaponKind.BATTLEAXE, null, NIGHT);
        worn("stellar", new Spot(0, 0, 8, 150), SetId.STELLAR, null, WeaponKind.MULTITOOL, null, 50, 0.5, NIGHT);
        stages("stellar", new Spot(-6, 9, 6, 125), SetId.STELLAR, null, NIGHT);
        swing("stellar", new Spot(0, 0, 8, -135), SetId.STELLAR, null, WeaponKind.SWORD, null, NIGHT);
        boss("astral_seraph", new Spot(2, 0, 12.5, 187), SetId.IMPERIAL, null, WeaponKind.SWORD, null, 6.5);
    }

    private static void citadel() {
        hand("void", new Spot(0, 0, 14, 180), SetId.VOID, WeaponKind.SWORD, null, NIGHT);
        worn("void", new Spot(0, 0, 13, 180), SetId.VOID, null, WeaponKind.BATTLEAXE, null, 50, 0.5, NIGHT);
        stages("void", new Spot(0, 0, 14, 180), SetId.VOID, null, NIGHT);
    }

    private static void zenith() {
        hand("ascendant", new Spot(0, 0, 8, 160), SetId.ASCENDANT, WeaponKind.SWORD, null, NIGHT);
        worn("ascendant", new Spot(0, 0, 4, 135), SetId.ASCENDANT, null, WeaponKind.BATTLEAXE, null, 50, 0.5, NIGHT);
        stages("ascendant", new Spot(0, 0, 0, 135), SetId.ASCENDANT, null, NIGHT);
        swing("ascendant", new Spot(0, 0, 6, -135), SetId.ASCENDANT, null, WeaponKind.SWORD, null, NIGHT);
        wall(new Spot(0, 0, 0, -45));
        icons();
    }

    // ------------------------------------------------------------------ all sets side by side

    /** All sets beside one another, in the same light: the last stage, every stage, and everyone and everything that can hold a weapon. */
    private static void sets() {
        Spot s = new Spot(0, 0, 0, -45);
        frame("d2_sets_last", 30, p -> {
            empty(p, s, NIGHT);
            backdrop(p, s, 9, 8.4);
            for (int i = 0; i < 5; i++) for (int k = 0; k < 5; k++) show(p, weapon(SETS[i], ALL[k], LAST, null), s.at((k - 2) * 1.75, 7.2 - i * 1.42, 0), s.yaw() + 180, 0, 1.15f);
            camera(p, s.at(0, 4.4, -12.8), s.at(0, 4.4, 0), 36);
        });
        frame("d2_sets_stages", 30, p -> {
            empty(p, s, NIGHT);
            backdrop(p, s, 17, 8.4);
            for (int i = 0; i < 5; i++) for (int k = 0; k < 3; k++) for (int st = 1; st <= LAST; st++) {
                show(p, weapon(SETS[i], KINDS[k], st, null), s.at((k - 1) * 4.95 + (st - 3) * 0.95, 7.2 - i * 1.42, 0), s.yaw() + 180, 0, 1f);
            }
            camera(p, s.at(0, 4.4, -13.4), s.at(0, 4.4, 0), 36);
        });
        for (boolean behind : new boolean[]{false, true}) {
            frame("d2_sets_frame" + (behind ? "_behind" : ""), 30, p -> {
                empty(p, s, NIGHT);
                Spot f = new Spot(0, 0, 0, 0); // a frame hangs along the axes
                for (int i = 0; i < 5; i++) for (int k = 0; k < 3; k++) framed(p, f.at((i - 2) * 2, 5.5 - k * 2, 0), weapon(SETS[i], KINDS[k], LAST, null));
                camera(p, f.at(behind ? 2.5 : -2.5, 3.5, behind ? 9.6 : -9.6), f.at(0, 3.3, 0), 36);
            });
        }
        frame("d2_sets_mobs", 30, p -> {
            empty(p, s, NIGHT);
            List<EntityType<? extends Mob>> mobs = List.of(EntityType.HUSK, EntityType.VINDICATOR, EntityType.PIGLIN_BRUTE, EntityType.WITHER_SKELETON, EntityType.SKELETON);
            for (int i = 0; i < 5; i++) {
                Mob m = mobs.get(i).create(p.serverLevel());
                m.setNoAi(true);
                m.setSilent(true);
                m.setPersistenceRequired();
                m.setAggressive(true);
                if (m instanceof net.minecraft.world.entity.monster.piglin.AbstractPiglin g) g.setImmuneToZombification(true);
                put(p, m, s, (i - 2) * 1.6, 25);
                m.setItemSlot(EquipmentSlot.MAINHAND, weapon(SETS[i], KINDS[(i + 1) % 3], LAST, null));
            }
            camera(p, s.at(0, 1.6, -7.5), s.at(0, 1.2, 0), 36);
        });
        setup(14, p -> {
            empty(p, s, NIGHT);
            Vec3[] at = new Vec3[5];
            for (int i = 0; i < 5; i++) at[i] = s.at((i - 2) * 1.6, 0, 0);
            client(() -> {
                var level = Minecraft.getInstance().level;
                for (int i = 0; i < 5; i++) {
                    RemotePlayer o = new RemotePlayer(level, new GameProfile(new UUID(7, i), "Other" + i));
                    o.setId(-70 - i);
                    float yaw = s.yaw() + 180 + 25;
                    o.moveTo(at[i].x, at[i].y, at[i].z, yaw, 0);
                    o.setYHeadRot(yaw);
                    o.setYBodyRot(yaw);
                    o.setOldPosAndRot();
                    o.setItemSlot(EquipmentSlot.MAINHAND, weapon(SETS[i], KINDS[(i + 2) % 3], LAST, null));
                    level.addEntity(o);
                }
            });
        });
        frame("d2_sets_others", 30, p -> camera(p, s.at(0, 1.6, -7.5), s.at(0, 1.1, 0), 36));
        setup(2, p -> client(() -> {
            for (int i = 0; i < 5; i++) Minecraft.getInstance().level.removeEntity(-70 - i, net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
        }));
        for (int i = 0; i < 5; i++) {
            SetId set = SETS[i];
            frame("d2_sets_trio_" + set.key, 30, p -> {
                empty(p, s, NIGHT);
                backdrop(p, s, 9, 5);
                for (int k = 0; k < 3; k++) show(p, weapon(set, KINDS[k], LAST, null), s.at((k - 1) * 1.7, 2.2, 0), s.yaw() + 200, 45, 1.7f);
                camera(p, s.at(0, 2.2, -5.2), s.at(0, 2.2, 0), 36);
            });
        }
    }

    /** By day and by night, in the light of the place (for a shader pack too): every weapon in the first person at rest, and every set's armour with each of them. */
    private static void lit(Spot s) {
        for (int time : new int[]{DAY, NIGHT}) {
            String at = time == DAY ? "_day" : "_night";
            for (WeaponKind kind : KINDS) {
                for (SetId set : SETS) {
                    String shot = "d2_sets_hand_" + set.key + "_" + kind.name().toLowerCase(Locale.ROOT) + at;
                    if (!Showcase.shoots(shot)) continue;
                    setup(30, p -> {
                        clean(p);
                        cmd(p, "time set " + time);
                        specks(false);
                        archer(p, s, v(0, 0, 0), v(0, 1.62, 10), 0, weapon(set, kind, LAST, null));
                    });
                    frame(shot, 4, p -> client(RangedGallery::hand));
                }
                frame("d2_sets_worn_" + kind.name().toLowerCase(Locale.ROOT) + at, 30, p -> {
                    empty(p, s, time);
                    Spot open = new Spot(s.x(), s.y(), s.z() - 5, s.yaw());
                    for (int i = 0; i < 5; i++) stand(p, open, (i - 2) * 1.75, SETS[i], kind);
                    camera(p, open.at(0, 1.6, -7.8), open.at(0, 1.1, 0), 36);
                });
            }
        }
    }

    /** A plain grey wall behind the spot, as wide and high as given. */
    private static void backdrop(ServerPlayer p, Spot s, double wide, double high) {
        Vec3 c = s.at(-wide / 2 - 1, 0, 2.5);
        cmd(p, String.format(Locale.ROOT, "summon minecraft:block_display %.3f %.3f %.3f {block_state:{Name:\"minecraft:gray_concrete\"},brightness:{sky:15,block:15},Rotation:[%.1ff,0f],"
                + "transformation:{translation:[%.2ff,0f,0f],scale:[%.2ff,%.2ff,0.1f],left_rotation:[0f,0f,0f,1f],right_rotation:[0f,0f,0f,1f]}}", c.x, c.y, c.z, s.yaw(), -wide - 2, wide + 2, high));
    }

    /** In an item frame that needs no wall, facing north. */
    private static void framed(ServerPlayer p, Vec3 at, ItemStack weapon) {
        BlockPos b = BlockPos.containing(at);
        cmd(p, String.format(Locale.ROOT, "summon minecraft:item_frame %d %d %d {Facing:2b,Fixed:1b,Item:%s}", b.getX(), b.getY(), b.getZ(), weapon.save(p.registryAccess())));
    }

    private static void stand(ServerPlayer p, Spot s, double x, SetId set, WeaponKind kind) {
        ArmorStand a = EntityType.ARMOR_STAND.create(p.serverLevel());
        a.setShowArms(true);
        a.setNoGravity(true);
        put(p, a, s, x, -50);
        a.setRightArmPose(new Rotations(-55, -10, 0));
        a.setLeftArmPose(new Rotations(-10, 0, -10));
        String[] pieces = {"boots", "leggings", "chestplate", "helmet"};
        EquipmentSlot[] slots = {EquipmentSlot.FEET, EquipmentSlot.LEGS, EquipmentSlot.CHEST, EquipmentSlot.HEAD};
        for (int i = 0; i < 4; i++) {
            ItemStack piece = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("celestialascent", set.key + "_" + pieces[i])));
            piece.set(com.celestialascent.evolution.Stages.STAGE.get(), LAST);
            if (set == SetId.TITAN) piece.set(com.celestialascent.titans.Titans.ELEMENT.get(), FROST);
            a.setItemSlot(slots[i], piece);
        }
        a.setItemSlot(EquipmentSlot.MAINHAND, weapon(set, kind, LAST, null));
    }

    private static void put(ServerPlayer p, LivingEntity e, Spot s, double x, float turn) {
        Vec3 at = s.at(x, 0, 0);
        float yaw = s.yaw() + 180 + turn;
        e.moveTo(at.x, at.y, at.z, yaw, 0);
        e.setYHeadRot(yaw);
        e.setYBodyRot(yaw);
        p.serverLevel().addFreshEntity(e);
    }

    /** The place without anyone, the player behind what will be the camera. */
    private static void empty(ServerPlayer p, Spot spot, int time) {
        clean(p);
        cmd(p, "time set " + time);
        specks(false);
        RangedGallery.away(p, spot);
    }

    // ------------------------------------------------------------------ the weapons

    /** The fifteen at the last stage: a trophy for each set, the sword upright between the battleaxe and the multitool. */
    private static void wall(Spot spot) {
        frame("d2_wall", 30, p -> {
            empty(p, spot, NIGHT);
            for (int i = 0; i < 3; i++) trophy(p, spot, (i - 1) * 3.1, 0.75, SETS[i], 1.5f);
            for (int i = 3; i < 5; i++) trophy(p, spot, (i - 3.5) * 3.1, 3.35, SETS[i], 1.5f);
            camera(p, spot.at(0, 1.6, -9.6), spot.at(0, 3.05, 0), 36);
        });
    }

    private static void trophy(ServerPlayer p, Spot spot, double x, double y, SetId set, float scale) {
        WeaponKind[] kinds = {WeaponKind.BATTLEAXE, WeaponKind.SWORD, WeaponKind.MULTITOOL};
        for (int k = 0; k < 3; k++) {
            double a = Math.toRadians((k - 1) * 40), far = (k == 1 ? 1.0 : 0.72) * scale / 1.35;
            show(p, weapon(set, kinds[k], LAST, null), spot.at(x + far * Math.sin(a), y + far * Math.cos(a), k == 1 ? -0.25 : 0), spot.yaw() + 180, 45 - (k - 1) * 40, scale);
        }
    }

    private static final int[] SHOWN = {1, 3, 5};
    private static final String[] NUMERALS = {"I", "III", "V"};

    /** Sword, battleaxe and multitool of a set at the first, the third and the last stage. */
    private static void stages(String name, Spot spot, SetId set, @Nullable Element element, int time) {
        frame("d2_stages_" + name, 30, p -> {
            empty(p, spot, time);
            RangedGallery.dark = set == SetId.VOID;
            if (RangedGallery.dark) cmd(p, "effect clear @s");
            double[][] where = {{-4.72, -3.9, -3.08}, {-2.1, -1.1, -0.1}, {1.1, 2.5, 4.0}}; // they grow with the stages
            WeaponKind[] row = {WeaponKind.BATTLEAXE, WeaponKind.SWORD, WeaponKind.MULTITOOL}; // the slim one between the broad ones
            for (int i = 0; i < 3; i++) {
                label(p, NUMERALS[i], spot.at(where[i][1], 0.4, 0), spot.yaw() + 180, 1.6f);
                for (int k = 0; k < 3; k++) show(p, weapon(set, row[k], SHOWN[i], element), spot.at(where[i][k], 1.9, 0), spot.yaw() + 200, 45, 1.3f);
            }
            camera(p, spot.at(-0.08, 0.9, -9.4), spot.at(-0.08, 1.8, 0), 35);
        });
    }

    /** The Titan sword in its four elements. */
    private static void elements(Spot spot) {
        frame("d2_titan_elements", 30, p -> {
            empty(p, spot, NIGHT);
            for (int i = 0; i < 4; i++) show(p, weapon(SetId.TITAN, WeaponKind.SWORD, LAST, Element.values()[i]), spot.at((i - 1.5) * 1.75, 2.0, 0), spot.yaw() + 200, 45, 1.9f);
            camera(p, spot.at(0, 0.9, -7.6), spot.at(0, 1.9, 0), 35);
        });
    }

    /** A weapon in the first person, the hand and nothing of the HUD: early in a swing, which brings all of it into the picture. */
    private static void hand(String name, Spot spot, SetId set, WeaponKind kind, @Nullable Element element, int time) {
        String shot = "d2_hand_" + name;
        if (!Showcase.shoots(shot)) return;
        setup(30, p -> {
            clean(p);
            cmd(p, "time set " + time);
            specks(false);
            archer(p, spot, v(0, 0, 0), v(0, 2.62, 10), 0, weapon(set, kind, LAST, element));
        });
        swinging(0.06, 4);
        frame(shot, 4, p -> client(RangedGallery::hand));
    }

    /** The player in the set's armour at the last stage with its weapon, {@code r} degrees past the camera. */
    private static void worn(String name, Spot back, SetId set, @Nullable Element armour, WeaponKind kind, @Nullable Element element, int r, double swing, int time) {
        String shot = "d2_worn_" + name;
        if (!Showcase.shoots(shot)) return;
        double a = Math.toRadians(r), right = Math.sin(a), forward = Math.cos(a);
        Spot spot = new Spot(back.x(), back.y(), back.z(), back.yaw() - 180 - r);
        setup(24, p -> {
            clean(p);
            specks(false);
            cmd(p, "time set " + time);
            wear(p, set, armour);
            archer(p, spot, v(0, 0, 0), v(0, 1.75, 10), 0, weapon(set, kind, LAST, element));
        });
        if (swing > 0) swinging(swing, 10);
        frame(shot, 10, p -> {
            light(p, spot, v(right * 3 + 1.5, 3, forward * 3), v(right * 3, 1, forward * 3 + 1.5));
            camera(p, spot.at(right * 4.6, 1.2, forward * 4.6 + 0.3), spot.at(0, 1.42, 0.3), 40);
        });
    }

    /** The middle of a swing in front of three monsters, from the side of the weapon's hand. */
    private static void swing(String name, Spot s, SetId set, @Nullable Element armour, WeaponKind kind, @Nullable Element element, int time) {
        String shot = "d2_swing_" + name;
        if (!Showcase.shoots(shot)) return;
        setup(24, p -> {
            clean(p);
            specks(false);
            cmd(p, "time set " + time);
            wear(p, set, armour);
            RangedGallery.husks(p, s, v(-1.2, 0, 4.2), v(-3.6, 0, 3.6), v(-3.6, 0, 5.6));
            cmd(p, "execute as @e[type=minecraft:husk] run data merge entity @s {NoAI:1b}"); // they look at the player
            archer(p, s, v(0, 0, 0), v(0, 1.4, 3), 0, weapon(set, kind, LAST, element));
        });
        swinging(0.36, 10);
        frame(shot, 10, p -> {
            light(p, s, v(3, 3, 3), v(2, 3, -2), v(2, 1, 1));
            camera(p, s.at(2.9, 1.5, 0.15), s.at(-0.1, 1.5, 1.35), 48);
        });
    }

    /** The player's arm on its way: {@code t} of a swing will be over when the next step's picture is taken, {@code ticks} later. */
    private static void swinging(double t, int ticks) {
        setup(Math.max(1, (int) Math.round(t * SWING) - ticks + 4), p -> {
            cmd(p, "effect give @s minecraft:mining_fatigue 60 " + (SWING / 2 - 4) + " true");
            cmd(p, "attribute @s minecraft:generic.attack_speed modifier remove minecraft:effect.mining_fatigue");
            Scheduler.later(p.serverLevel(), 4, () -> client(() -> Minecraft.getInstance().player.swing(InteractionHand.MAIN_HAND)));
        });
    }

    /** A fighter before a boss: beside them, the boss before them. */
    private static void boss(String id, Spot spot, SetId set, @Nullable Element armour, WeaponKind kind, @Nullable Element element, double far) {
        String shot = "d2_boss_" + id;
        if (!Showcase.shoots(shot)) return;
        setup(30, p -> {
            clean(p);
            cmd(p, "time set " + DAY);
            Vec3 w = spot.at(0, 0, far);
            cmd(p, String.format(Locale.ROOT, "summon celestialascent:%s %.2f %.2f %.2f {NoAI:1b,IntroDone:1b,PersistenceRequired:1b,Silent:1b,Rotation:[%.1ff,0f]}", id, w.x, w.y, w.z, spot.yaw() + 180));
            light(p, spot, v(3, 4, far - 3), v(3, 2, 0), v(2, 6, far - 4), v(-3, 3, far - 3), v(4, 3, far - 1));
            wear(p, set, armour);
            archer(p, spot, v(0, 0, 0), v(0, 3, far), 20, weapon(set, kind, LAST, element));
        });
        swinging(0.16, 10);
        frame(shot, 10, p -> camera(p, spot.at(4.2, 1.2, -3.0), spot.at(0.2, 2.0, far * 0.4), 50));
    }

    /** A chest with the fifteen icons at the last stage above and at the first below. */
    private static void icons() {
        String shot = "d2_inventory";
        if (!Showcase.shoots(shot)) return;
        setup(20, p -> {
            clean(p);
            cmd(p, "gamemode survival");
            archer(p, new Spot(0, 0, 8, 160), v(0, 0, 0), v(0, 1.62, 10), 0, ItemStack.EMPTY);
            p.getInventory().clearContent();
            client(() -> Showcase.inGerman(() -> {}));
        });
        setup(10, p -> {
            SimpleContainer c = new SimpleContainer(54);
            for (int k = 0; k < 3; k++) for (int i = 0; i < 5; i++) {
                c.setItem(9 * k + 2 + i, weapon(SETS[i], KINDS[k], LAST, null));
                c.setItem(9 * (k + 3) + 2 + i, weapon(SETS[i], KINDS[k], 1, null));
            }
            p.openMenu(new SimpleMenuProvider((id, inv, pl) -> ChestMenu.sixRows(id, inv, c), Component.translatable("container.chestDouble")));
        });
        frame(shot, 6, p -> client(() -> {
            // drawn by a screen that is no container's, so that JEI puts nothing beside it; larger than the options allow,
            // and with a height that brings the chest's own rows into the picture and leaves the player's below it
            Minecraft mc = Minecraft.getInstance();
            if (!(mc.screen instanceof ContainerScreen chest)) return;
            mc.getWindow().setGuiScale(16);
            mc.setScreen(new Screen(Component.empty()) {
                @Override
                protected void init() {
                    chest.init(mc, width, 236);
                }

                @Override
                public void render(GuiGraphics g, int x, int y, float t) {
                    chest.render(g, -1, -1, t);
                }
            });
        }));
        setup(5, p -> {
            p.closeContainer();
            client(() -> size(3840, 2160)); // and the scale of the options
        });
    }

    private static ItemStack weapon(SetId set, WeaponKind kind, int stage, @Nullable Element element) {
        ItemStack s = RangedGallery.weapon(set, kind, stage, element);
        if (kind == WeaponKind.MULTITOOL) s.remove(Titans.ELEMENT.get()); // it takes none
        return s;
    }
}

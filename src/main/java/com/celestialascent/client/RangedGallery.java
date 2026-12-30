package com.celestialascent.client;

import com.celestialascent.armor.SetId;
import com.celestialascent.ascendant.FirstAscendant;
import com.celestialascent.compat.jei.JeiShowcase;
import com.celestialascent.core.Scheduler;
import com.celestialascent.core.Travel;
import com.celestialascent.core.station.StationButtons;
import com.celestialascent.core.station.StationLayout;
import com.celestialascent.empire.Empire;
import com.celestialascent.evolution.EvolutionCosts;
import com.celestialascent.evolution.Stages;
import com.celestialascent.evolution.perk.PerkId;
import com.celestialascent.evolution.perk.PerkOption;
import com.celestialascent.evolution.perk.Perks;
import com.celestialascent.titans.Element;
import com.celestialascent.titans.Titans;
import com.celestialascent.trial.TrialArena;
import com.celestialascent.weapons.WeaponAbilities;
import com.celestialascent.weapons.WeaponKind;
import com.celestialascent.weapons.Weapons;
import com.celestialascent.zenith.ZenithArena;
import com.mojang.blaze3d.platform.Window;
import com.mojang.logging.LogUtils;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ChargedProjectiles;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

import static com.celestialascent.client.Showcase.STEPS;
import static com.celestialascent.client.Showcase.client;
import static com.celestialascent.client.Showcase.cmd;

/**
 * The bows' and crossbows' frames for the mod's gallery (dev only, part of {@link Showcase}): {@code d1_row_*}, {@code d1_stages_*},
 * {@code d1_draw_*}, {@code d1_worn_*}, {@code d1_ability_*}, {@code d1_perk_*} and {@code d1_boss_*} in the mod's own places,
 * {@code d1_text_*} in German. The player is the archer; what stands beside them takes the picture ({@link #camera}). The scenes are
 * drawn at twice the size they are shown at (halved afterwards: smooth edges), the texts at 1920x1080.
 */
final class RangedGallery {
    private RangedGallery() {}

    /** Where the frames are taken: a ruin of the tour ({@link RuinTour}), or the Zenith. */
    enum Place {
        FROST("frost"), CAPITAL("capital"), SANCTUM("seraph"), CITADEL("citadel"), ZENITH(null);

        final @Nullable String ruin;

        Place(@Nullable String ruin) {
            this.ruin = ruin;
        }
    }

    /**
     * Where a frame stands in its place and which way it looks: its own axes are right, up and forward, so a whole frame can be
     * moved and turned by this line alone. {@code x} and {@code z} from the middle of the place's main arena, {@code y} above the ground there.
     */
    record Spot(double x, double y, double z, float yaw) {
        Vec3 at(double right, double up, double forward) {
            double a = Math.toRadians(yaw), sin = Math.sin(a), cos = Math.cos(a);
            return new Vec3(middle.x + x - right * cos - forward * sin, ground() + y + up, middle.z + z - right * sin + forward * cos);
        }

        /** The top of the ground under the spot, from a little above the middle's height down. */
        private double ground() {
            BlockPos.MutableBlockPos b = BlockPos.containing(middle.x + x, middle.y + 3, middle.z + z).mutable();
            while (b.getY() > middle.y - 12 && land.getBlockState(b).getCollisionShape(land, b).isEmpty()) b.move(0, -1, 0);
            return b.getY() + land.getBlockState(b).getCollisionShape(land, b).max(Direction.Axis.Y);
        }

        Vec3 at(Vec3 v) {
            return at(v.x, v.y, v.z);
        }
    }

    /** The middle of the place's main arena: its altar's block, or the Zenith's middle (server thread). */
    private static Vec3 middle = Vec3.ZERO;
    /** The place's world (server thread). */
    private static ServerLevel land;
    /** The unseen blocks put up for the frame that is being taken: light, and a hold in the air (server thread). */
    private static final List<BlockPos> UNSEEN = new ArrayList<>();
    /** While true a frame in the Abyss does without night vision (server thread). */
    static boolean dark;
    /** The window's size before the gallery's. */
    static int[] sizeBefore;

    private static final int DAY = 6000, NIGHT = 18000;
    private static final Element MAGMA = Element.MAGMA, FROST = Element.FROST, STORM = Element.STORM;
    private static final PerkOption A = PerkOption.A, B = PerkOption.B, NONE = PerkOption.NONE;

    static void build() {
        setup(5, p -> client(() -> {
            Window w = Minecraft.getInstance().getWindow();
            sizeBefore = new int[]{w.getWidth(), w.getHeight()};
            size(3840, 2160);
        }));
        at(Place.FROST, RangedGallery::frost);
        at(Place.CAPITAL, RangedGallery::capital);
        at(Place.SANCTUM, RangedGallery::sanctum);
        at(Place.CITADEL, RangedGallery::citadel);
        at(Place.ZENITH, RangedGallery::zenith);
        at(Place.ZENITH, RangedGallery::texts);
        setup(20, RangedGallery::leave);
    }

    private static void frost() {
        draw("titan", new Spot(0.4, 0, 21, 180), SetId.TITAN, MAGMA);
        worn("titan", new Spot(-2, 0, 17, 180), SetId.TITAN, MAGMA, MAGMA, WeaponKind.BOW, 72, DAY);
        stages("titan", new Spot(0, 4, 10, 180), SetId.TITAN, FROST, NIGHT);
        titanShot("storm", new Spot(19, 0, 0, 180), STORM, 6);
        titanShot("magma", new Spot(19, 0, 0, 180), MAGMA, 14);
        volley(new Spot(19, 0, 0, 180), 3);
        boss("frost_titan", new Spot(21, 0, 0, 90), SetId.TITAN, MAGMA, 8);
    }

    private static void capital() {
        draw("imperial", new Spot(15, 0, 0, 90), SetId.IMPERIAL, null);
        worn("imperial", new Spot(13, 0, 0, 90), SetId.IMPERIAL, null, null, WeaponKind.CROSSBOW, 45, NIGHT);
        stages("imperial", new Spot(-2, 4.5, 12, -101), SetId.IMPERIAL, null, NIGHT);
        ender(new Spot(10, 0, -10, -45), 2);
        nail(new Spot(14, 0, 0, 180));
    }

    private static void sanctum() {
        draw("stellar", new Spot(3, 0, 11, 160), SetId.STELLAR, null);
        worn("stellar", new Spot(0, 0, 8, 150), SetId.STELLAR, null, null, WeaponKind.BOW, 68, NIGHT);
        stages("stellar", new Spot(-6, 9, 6, 125), SetId.STELLAR, null, NIGHT);
        comet(new Spot(0, 0, 8, -135), 7);
    }

    private static void citadel() {
        draw("void", new Spot(0, 0, 14, 180), SetId.VOID, null);
        worn("void", new Spot(0, 0, 13, 180), SetId.VOID, null, null, WeaponKind.CROSSBOW, 38, NIGHT);
        stages("void", new Spot(0, 0, 14, 180), SetId.VOID, null, NIGHT);
        blast(new Spot(0, 0, 13, -90), 6);
        boss("void_sovereign", new Spot(0, 0, 16, 180), SetId.STELLAR, null, 8);
    }

    private static void zenith() {
        draw("ascendant", new Spot(0, 0, 8, 160), SetId.ASCENDANT, null);
        worn("ascendant", new Spot(0, 0, 4, 135), SetId.ASCENDANT, null, null, WeaponKind.BOW, 60, NIGHT);
        stages("ascendant", new Spot(0, 0, 0, 135), SetId.ASCENDANT, null, NIGHT);
        row("row_bows", new Spot(0, 0, 0, -45), WeaponKind.BOW);
        row("row_crossbows", new Spot(0, 0, 0, -45), WeaponKind.CROSSBOW);
        star(new Spot(0, 0, 6, -135), 10);
        skyhunter(new Spot(0, 0, 0, -135));
        boss("first_ascendant", new Spot(0, 0, 6, -135), SetId.ASCENDANT, null, 13);
    }

    // ------------------------------------------------------------------ the weapons

    /** A bow at full draw in the first person: the hand and nothing of the HUD. */
    private static void draw(String name, Spot spot, SetId set, @Nullable Element element) {
        String shot = "d1_draw_" + name;
        if (!Showcase.shoots(shot)) return;
        setup(30, p -> {
            clean(p);
            specks(false);
            archer(p, spot, v(0, 0, 0), v(0, 2.62, 10), 0, weapon(set, WeaponKind.BOW, 5, element));
        });
        frame(shot, 34, p -> client(() -> {
            hand();
            Minecraft.getInstance().options.keyUse.setDown(true);
        }));
    }

    /** The player in the set's armour at the last stage, the bow drawn or the loaded crossbow raised; the camera looks {@code back}'s way, and they aim {@code r} degrees past it. */
    private static void worn(String name, Spot back, SetId set, @Nullable Element armour, @Nullable Element element, WeaponKind kind, int r, int time) {
        String shot = "d1_worn_" + name;
        if (!Showcase.shoots(shot)) return;
        boolean bow = kind == WeaponKind.BOW;
        double a = Math.toRadians(r), right = Math.sin(a), forward = Math.cos(a);
        Spot spot = new Spot(back.x, back.y, back.z, back.yaw - 180 - r);
        setup(14, p -> {
            clean(p);
            specks(false);
            cmd(p, "time set " + time);
            wear(p, set, armour);
            ItemStack w = weapon(set, kind, 5, element);
            archer(p, spot, v(0, 0, 0), v(0, 1.75, 10), 45, bow ? w : loaded(w));
        });
        setup(28, p -> key(bow));
        frame(shot, 10, p -> {
            light(p, spot, v(right * 3 + 1.5, 3, forward * 3), v(right * 3, 1, forward * 3 + 1.5));
            camera(p, spot.at(right * 4 + 0.2, bow ? 0.95 : 2.3, forward * 4 + 0.3), spot.at(0.05, bow ? 1.12 : 1.15, 0.3), 38);
        });
    }

    private static final int[] SHOWN = {1, 3, 5};
    private static final String[] NUMERALS = {"I", "III", "V"};

    /** The player out of the picture, behind what will be the camera. */
    static void away(ServerPlayer p, Spot spot) {
        archer(p, spot, v(0, 0, -14), v(0, 1.62, 0), 0, ItemStack.EMPTY);
    }

    /** Bow and crossbow of a set at the first, the third and the last stage. */
    private static void stages(String name, Spot spot, SetId set, @Nullable Element element, int time) {
        frame("d1_stages_" + name, 20, p -> {
            clean(p);
            cmd(p, "time set " + time);
            specks(false);
            dark = set == SetId.VOID;
            if (dark) cmd(p, "effect clear @s");
            away(p, spot);
            double[] x = {-2.75, -0.15, 2.65};
            for (int i = 0; i < 3; i++) {
                label(p, NUMERALS[i], spot.at(x[i], 0.45, 0), spot.yaw + 180, 1.6f);
                show(p, weapon(set, WeaponKind.BOW, SHOWN[i], element), spot.at(x[i] - 0.68, 1.95, 0), spot.yaw + 200, 45, 1.2f);
                show(p, loaded(weapon(set, WeaponKind.CROSSBOW, SHOWN[i], element)), spot.at(x[i] + 0.62, 1.85, 0), spot.yaw + 200, -45, 1.05f);
            }
            camera(p, spot.at(0, 0.9, -7.9), spot.at(0, 1.75, 0), 35);
        });
    }

    /** All five sets' weapon of a kind at the last stage, side by side. */
    private static void row(String shot, Spot spot, WeaponKind kind) {
        frame("d1_" + shot, 20, p -> {
            clean(p);
            cmd(p, "time set " + NIGHT);
            specks(false);
            away(p, spot);
            boolean bow = kind == WeaponKind.BOW;
            for (int i = 0; i < 5; i++) {
                ItemStack w = weapon(SetId.values()[i], kind, 5, null);
                show(p, bow ? w : loaded(w), spot.at((i - 2) * 1.62, 2.0, 0), spot.yaw + 200, bow ? 45 : -45, bow ? 1.45f : 1.15f);
            }
            camera(p, spot.at(0, 0.9, -7.6), spot.at(0, 1.9, 0), 35);
        });
    }

    // ------------------------------------------------------------------ abilities and perks

    /** The archer in armour, aiming at {@code aim}, and the camera, before a shot; the next step shoots. */
    private static void ready(Spot spot, int time, SetId set, @Nullable Element element, ItemStack weapon, double back, Vec3 aim, Vec3 from, Vec3 to, int fov, Consumer<ServerPlayer> more) {
        setup(20, p -> {
            clean(p);
            cmd(p, "time set " + time);
            wear(p, set, element);
            archer(p, spot, v(0, 0, -back), aim, 40, weapon.copy());
            more.accept(p);
        });
        setup(30, p -> {
            camera(p, spot.at(from), spot.at(to), fov);
            key(weapon.getItem() instanceof BowItem);
        });
    }

    /** The archer's shot, and the world held still {@code after} ticks later: they draw the next arrow meanwhile, as players still move. */
    private static void shoot(ServerPlayer p, int after) {
        ArrowShowcase.shoot(p, p.getMainHandItem());
        if (p.getMainHandItem().getItem() instanceof BowItem) p.startUsingItem(InteractionHand.MAIN_HAND);
        if (after > 0) Scheduler.later(p.serverLevel(), after, () -> cmd(p, "tick freeze"));
    }

    /** Targets that stand still, are not thrown back and outlive every shot. */
    static void husks(ServerPlayer p, Spot spot, Vec3... at) {
        for (Vec3 a : at) {
            Vec3 w = spot.at(a);
            cmd(p, String.format(Locale.ROOT, "summon minecraft:husk %.2f %.2f %.2f {PersistenceRequired:1b,Rotation:[%.1ff,0f],Silent:1b}", w.x, w.y, w.z, spot.yaw + 180));
        }
        for (String a : new String[]{"movement_speed base set 0", "max_health base set 1000", "knockback_resistance base set 1"}) {
            cmd(p, "execute as @e[type=minecraft:husk] run attribute @s minecraft:generic." + a);
        }
        cmd(p, "execute as @e[type=minecraft:husk] run data merge entity @s {Health:1000f}");
    }

    /** A Titan bow's shot with its element's ability: the storm's arc to those beside the target, or the magma's fire. */
    private static void titanShot(String name, Spot s, Element element, int after) {
        String shot = "d1_ability_" + name;
        if (!Showcase.shoots(shot)) return;
        boolean arc = element == STORM;
        ready(s, NIGHT, SetId.TITAN, element, weapon(SetId.TITAN, WeaponKind.BOW, 5, element), 2.5, v(0, 1.3, 2.5), arc ? v(4.6, 1.7, 2.9) : v(4.6, 1.5, 3.4), arc ? v(-0.6, 1.3, 0.75) : v(-0.4, 1.35, 0.5), 41, p -> {
            husks(p, s, v(0, 0, 2.5));
            if (arc) husks(p, s, v(-2.2, 0, 4.4), v(-2.6, 0, 1.0));
            light(p, s, v(3, 3, 3), v(2, 3, -3));
        });
        frame(shot, after + 10, p -> {
            WeaponAbilities.alwaysArc = arc;
            shoot(p, after);
            Scheduler.later(p.serverLevel(), after, () -> WeaponAbilities.alwaysArc = false);
        });
    }

    /** The Ender Arrow: the trail of its jump, from the bow to the target. */
    private static void ender(Spot s, int after) {
        String shot = "d1_ability_ender_arrow";
        if (!Showcase.shoots(shot)) return;
        ready(s, NIGHT, SetId.IMPERIAL, null, weapon(SetId.IMPERIAL, WeaponKind.BOW, 5, null), 3, v(0, 1.3, 3.5), v(5.6, 0.7, 0.5), v(0, 1.4, 0.35), 43, p -> {
            husks(p, s, v(0, 0, 3.5));
            light(p, s, v(3, 3, -3), v(3, 3, 3));
        });
        frame(shot, after + 10, p -> shoot(p, after));
    }

    /** The star that an Ascendant bow's shot calls down on its target. */
    private static void star(Spot s, int after) {
        String shot = "d1_ability_falling_star";
        if (!Showcase.shoots(shot)) return;
        ready(s, NIGHT, SetId.ASCENDANT, null, weapon(SetId.ASCENDANT, WeaponKind.BOW, 5, null), 2.5, v(0, 1.3, 2.5), v(5.0, 0.8, 1.6), v(0, 2.1, 0.3), 58, p -> husks(p, s, v(0, 0, 2.5)));
        frame(shot, after + 10, p -> shoot(p, after));
    }

    /** Volley (stage IV): every fourth shot sends three arrows. */
    private static void volley(Spot s, int after) {
        String shot = "d1_perk_volley";
        if (!Showcase.shoots(shot)) return;
        ready(s, DAY, SetId.TITAN, FROST, weapon(SetId.TITAN, WeaponKind.BOW, 5, MAGMA, NONE, NONE, A), 3, v(0, 1.62, 10), v(4.0, 4.0, 1.4), v(0, 1.15, 0.0), 40, p -> {});
        for (int i = 0; i < 3; i++) {
            setup(24, p -> {
                ArrowShowcase.shoot(p, p.getMainHandItem());
                p.serverLevel().getEntitiesOfClass(AbstractArrow.class, p.getBoundingBox().inflate(64)).forEach(Entity::discard);
            });
        }
        frame(shot, after + 10, p -> shoot(p, after));
    }

    /** Comet Arrow (stage V): the fifth hit in a row bursts. */
    private static void comet(Spot s, int after) {
        String shot = "d1_perk_comet";
        if (!Showcase.shoots(shot)) return;
        ready(s, NIGHT, SetId.STELLAR, null, weapon(SetId.STELLAR, WeaponKind.BOW, 5, null, NONE, NONE, NONE, A), 3, v(0, 1.3, 3), v(6.0, 1.9, 1.8), v(0, 1.55, 0.55), 47,
                p -> husks(p, s, v(0, 0, 3), v(-1.8, 0, 4.4), v(-1.6, 0, 1.6)));
        for (int i = 0; i < 4; i++) setup(24, p -> ArrowShowcase.shoot(p, p.getMainHandItem()));
        frame(shot, after + 10, p -> shoot(p, after));
    }

    /** Blast Bolt (stage IV): a bolt that bursts among them. */
    private static void blast(Spot s, int after) {
        String shot = "d1_perk_blast_bolt";
        if (!Showcase.shoots(shot)) return;
        ready(s, NIGHT, SetId.VOID, null, loaded(weapon(SetId.VOID, WeaponKind.CROSSBOW, 5, null, NONE, NONE, A)), 3, v(0, 1.3, 2.5), v(5.6, 1.7, 1.8), v(0, 1.45, 0.4), 46, p -> {
            husks(p, s, v(0, 0, 2.5), v(-1.8, 0, 3.6), v(-1.3, 0, 1.0));
            light(p, s, v(2, 3, -3), v(3, 3, 4));
        });
        frame(shot, after + 10, p -> shoot(p, after));
    }

    /** Nail Bolt (stage III): the spot under a target that holds it. */
    private static void nail(Spot s) {
        String shot = "d1_perk_nail_bolt";
        if (!Showcase.shoots(shot)) return;
        ready(s, NIGHT, SetId.IMPERIAL, null, loaded(weapon(SetId.IMPERIAL, WeaponKind.CROSSBOW, 5, null, NONE, B)), 2, v(0, 1.3, 2.2), v(3.6, 2.2, 4.2), v(-0.35, 0.95, 0.95), 39, p -> {
            husks(p, s, v(0, 0, 2.2));
            light(p, s, v(2, 3, -3), v(3, 3, 4));
        });
        frame(shot, 16, p -> shoot(p, 6));
    }

    /** Skyhunter (stage V): the slow fall with the bow drawn, high above the ground. */
    private static void skyhunter(Spot s) {
        String shot = "d1_perk_skyhunter";
        if (!Showcase.shoots(shot)) return;
        setup(14, p -> {
            clean(p);
            specks(false);
            cmd(p, "time set " + NIGHT);
            wear(p, SetId.STELLAR, null);
            BlockPos hold = BlockPos.containing(s.at(0, 7.5, 0)); // an unseen block under their feet until the shot
            UNSEEN.add(hold);
            p.serverLevel().setBlockAndUpdate(hold, Blocks.BARRIER.defaultBlockState());
            archer(p, s, v(0, 8, 0), v(-7, 1, 11), 40, weapon(SetId.STELLAR, WeaponKind.BOW, 5, null, NONE, NONE, NONE, B));
            husks(p, s, v(-7, 0, 11));
        });
        setup(24, p -> {
            camera(p, s.at(3.8, 7.2, 1.7), s.at(0, 6.6, 1.55), 60);
            key(true);
        });
        frame(shot, 8, RangedGallery::clearUnseen);
    }

    /** An archer against a boss: over their shoulder, the boss before them; the ascended giant from the side. */
    private static void boss(String id, Spot spot, SetId set, @Nullable Element element, double far) {
        String shot = "d1_boss_" + id;
        if (!Showcase.shoots(shot)) return;
        boolean giant = id.equals("first_ascendant");
        setup(30, p -> {
            clean(p);
            specks(!giant); // the Zenith's motes pass close to the camera
            cmd(p, "time set " + DAY);
            Vec3 w = spot.at(0, 0, far);
            cmd(p, String.format(Locale.ROOT, "summon celestialascent:%s %.2f %.2f %.2f {NoAI:1b,IntroDone:1b,PersistenceRequired:1b,Silent:1b,Rotation:[%.1ff,0f]}", id, w.x, w.y, w.z, spot.yaw + 180));
            p.serverLevel().getEntitiesOfClass(FirstAscendant.class, p.getBoundingBox().inflate(64)).forEach(FirstAscendant::ascendNow);
            light(p, spot, v(3, 4, far - 3), v(3, 2, 0), v(2, 6, far - 4));
            wear(p, set, element);
            archer(p, spot, v(0, 0, 0), v(0, 3, far), 40, weapon(set, WeaponKind.BOW, 5, element));
        });
        setup(28, p -> key(true));
        frame(shot, 10, p -> {
            if (giant) camera(p, spot.at(4.6, 0.9, -1.0), spot.at(0, 2.6, 3.1), 60);
            else camera(p, spot.at(4.6, 0.9, -2.0), spot.at(0, 2.1, far * 0.45), 48);
        });
    }

    // ------------------------------------------------------------------ the texts, in German

    private static void texts() {
        setup(5, p -> client(() -> size(1920, 1080)));
        Spot s = new Spot(0, 0, 14, 180);
        setup(40, p -> {
            clean(p);
            cmd(p, "gamemode survival");
            cmd(p, "effect give @s minecraft:resistance infinite 4 true");
            wear(p, SetId.ASCENDANT, null);
            archer(p, s, v(0, 0, 0), v(0, 1.62, 10), 0, ItemStack.EMPTY);
            client(() -> Showcase.inGerman(() -> {}));
        });
        setup(200, p -> cmd(p, "reload")); // JEI words its pages again
        setup(10, p -> {
            p.getInventory().clearContent();
            wear(p, SetId.ASCENDANT, null);
            ItemStack bow = Showcase.c2Socketed(Showcase.c2Built(Weapons.get(SetId.ASCENDANT, WeaponKind.BOW).get(), 5, PerkId.TAUT_STRING, PerkId.EAGLE_EYE, PerkId.VOLLEY,
                    PerkId.COMET_ARROW), "first_ascendant", "nebula_leviathan", "sentinel_construct");
            p.getInventory().setItem(9, bow);
            p.getInventory().setItem(0, bow.copy());
        });
        setup(15, p -> client(() -> JeiShowcase.search("bogen")));
        setup(10, p -> client(Showcase::c2Inventory));
        setup(8, p -> client(() -> Showcase.c2HoverSlot(9)));
        frame("d1_text_tooltip", 3, p -> {});
        setup(10, p -> client(Showcase::c2InventoryShifted));
        setup(8, p -> client(() -> Showcase.c2HoverSlot(9)));
        frame("d1_text_tooltip_shift", 3, p -> {});
        setup(10, p -> Showcase.station(p, BlockPos.containing(s.at(0, 0.5, 2)), "imperial_forge", EvolutionCosts.sample(Weapons.get(SetId.IMPERIAL, WeaponKind.CROSSBOW).get(), null, 3),
                Showcase.c2Splitters("sentinel_construct", 2), new ItemStack(Empire.COLOSSUS_CORE.get()), new ItemStack(Empire.IMPERIAL_PLATING.get(), 3)));
        setup(15, p -> client(() -> {
            JeiShowcase.search("");
            Showcase.b2bMouse(0, 0);
        }));
        setup(10, p -> client(() -> JeiShowcase.search("armbrust")));
        frame("d1_text_station_evolve", 3, p -> {});
        setup(10, p -> Showcase.station(p, BlockPos.containing(s.at(0, 0.5, 2)), "ascension_altar", weapon(SetId.ASCENDANT, WeaponKind.BOW, 5, null, A, B, B, A)));
        setup(10, p -> client(() -> {
            JeiShowcase.search("bogen");
            Showcase.c2ClickTab(StationButtons.TAB_PERKS);
        }));
        setup(8, p -> client(() -> Showcase.c2Mouse(StationLayout.cellX(A) + 20, StationLayout.rowY(5) + 6)));
        frame("d1_text_station_perks", 3, p -> {});
        setup(10, p -> {
            p.closeContainer();
            p.serverLevel().setBlockAndUpdate(BlockPos.containing(s.at(0, 0.5, 2)), Blocks.AIR.defaultBlockState());
            cmd(p, "kill @e[type=minecraft:item]"); // the bow it held
            client(() -> Showcase.b2bMouse(0, 0));
        });
        frame("d1_text_codex_damage", 15, p -> client(() -> GuideScreen.openSpread("weapons", 7)));
        frame("d1_text_codex_perks", 15, p -> client(() -> GuideScreen.openSpread("builds", 10)));
        frame("d1_text_jei_info", 20, p -> client(() -> JeiShowcase.showInfo(new ItemStack(Weapons.get(SetId.IMPERIAL, WeaponKind.BOW).get()))));
        frame("d1_text_jei_station", 20, p -> client(() -> {
            JeiShowcase.search("armbrust");
            Item crossbow = Weapons.get(SetId.IMPERIAL, WeaponKind.CROSSBOW).get();
            JeiShowcase.showStationExamples(Empire.FORGE, e -> e.base().is(crossbow) || e.result().is(crossbow));
        }));
        setup(10, p -> client(() -> Minecraft.getInstance().setScreen(null)));
    }

    // ------------------------------------------------------------------ steps

    static void setup(int ticks, Consumer<ServerPlayer> action) {
        STEPS.add(new Showcase.Step(ticks, action, null, 0, 0, CameraType.FIRST_PERSON));
    }

    static void frame(String shot, int ticks, Consumer<ServerPlayer> action) {
        STEPS.add(new Showcase.Step(ticks, action, shot, 0, 0, CameraType.FIRST_PERSON));
    }

    /** The frames of one place, with the way there; nothing of it if the filter wants none of them. */
    static void at(Place place, Runnable frames) {
        int from = STEPS.size();
        setup(60, p -> go(p, place));
        setup(40, RangedGallery::arrived);
        int first = STEPS.size();
        frames.run();
        if (STEPS.subList(first, STEPS.size()).stream().noneMatch(s -> s.shot() != null && Showcase.shoots(s.shot()))) STEPS.subList(from, STEPS.size()).clear();
    }

    /** On the client: the size the game draws at, whatever its window's. */
    static void size(int w, int h) {
        Minecraft mc = Minecraft.getInstance();
        mc.getWindow().setWidth(w);
        mc.getWindow().setHeight(h);
        mc.resizeDisplay();
    }

    // ------------------------------------------------------------------ places

    /** To a place, the world made still: no weather, no time, no mobs of its own. */
    private static void go(ServerPlayer p, Place place) {
        eye(null);
        key(false);
        UNSEEN.clear();
        p.getInventory().clearContent(); // Stellar armour takes the night vision with it as it comes off: not in the next place's first frame
        for (String c : new String[]{"tick unfreeze", "gamemode spectator", "weather clear", "time set 6000", "gamerule doDaylightCycle false", "gamerule doMobSpawning false",
                "gamerule doWeatherCycle false", "gamerule sendCommandFeedback false", "gamerule doEntityDrops false", "gamerule doMobLoot false", "gamerule mobGriefing false",
                "gamerule randomTickSpeed 0"}) cmd(p, c);
        if (place.ruin != null) {
            BlockPos altar = RuinTour.visit(p, place.ruin, 0);
            if (altar != null) middle = Vec3.atBottomCenterOf(altar);
            land = p.serverLevel();
        } else {
            ServerLevel zenith = p.server.getLevel(Travel.ZENITH);
            BlockPos c = TrialArena.Grid.DEFAULT.origin();
            ZenithArena.place(zenith, c);
            middle = Vec3.atBottomCenterOf(c);
            land = zenith;
            p.teleportTo(zenith, middle.x, middle.y + 20, middle.z + 20, 180, 30);
        }
    }

    /** Down to the ground, everything alive away, and on once the land round it is drawn. */
    private static void arrived(ServerPlayer p) {
        cmd(p, "effect clear @s");
        cmd(p, "tp @s " + middle.x + " " + (middle.y + 3) + " " + (middle.z + 8));
        cmd(p, "kill @e[type=!minecraft:player]");
        LogUtils.getLogger().info("[Showcase] gallery: {} at {}", p.level().dimension().location(), middle);
        int[] seen = {0, 0};
        client(() -> Showcase.await(() -> {
            Minecraft mc = Minecraft.getInstance();
            int loaded = mc.level.getChunkSource().getLoadedChunksCount();
            boolean still = loaded == seen[0] && mc.levelRenderer.hasRenderedAllSections();
            seen[0] = loaded;
            seen[1] = still ? seen[1] + 1 : 0;
            return seen[1] > 60;
        }, 2400));
    }

    /** The gallery's end: the player and the client as the steps after it expect them. */
    static void leave(ServerPlayer p) {
        clean(p);
        for (String c : new String[]{"gamerule doEntityDrops true", "gamerule doMobLoot true", "gamerule mobGriefing true", "gamerule randomTickSpeed 3", "time set 6000",
                "execute in minecraft:overworld run tp @s 0 200 0 0 0"}) cmd(p, c);
        client(() -> {
            JeiShowcase.search("");
            Showcase.c2LanguageBack();
            size(sizeBefore[0], sizeBefore[1]);
        });
    }

    /** An unseen block of light: none of these places is lit for a portrait. */
    static void light(ServerPlayer p, Spot spot, Vec3... at) {
        for (Vec3 v : at) {
            BlockPos b = BlockPos.containing(spot.at(v));
            if (!p.serverLevel().getBlockState(b).isAir()) continue;
            p.serverLevel().setBlockAndUpdate(b, Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, 15));
            UNSEEN.add(b);
        }
    }

    private static void clearUnseen(ServerPlayer p) {
        for (BlockPos b : UNSEEN) p.serverLevel().setBlockAndUpdate(b, Blocks.AIR.defaultBlockState());
        UNSEEN.clear();
    }

    // ------------------------------------------------------------------ what stands in them

    static Vec3 v(double x, double y, double z) {
        return new Vec3(x, y, z);
    }

    static ItemStack weapon(SetId set, WeaponKind kind, int stage, @Nullable Element element, PerkOption... fromTwo) {
        ItemStack s = new ItemStack(Weapons.get(set, kind).get());
        s.set(Stages.STAGE.get(), stage);
        if (set == SetId.TITAN) s.set(Titans.ELEMENT.get(), element == null ? Element.FROST : element);
        for (int i = 0; i < fromTwo.length; i++) Perks.set(s, 2 + i, fromTwo[i]);
        return s;
    }

    private static ItemStack loaded(ItemStack s) {
        s.set(DataComponents.CHARGED_PROJECTILES, ChargedProjectiles.of(new ItemStack(Items.ARROW)));
        return s;
    }

    static void wear(ServerPlayer p, SetId set, @Nullable Element element) {
        if (set == SetId.TITAN) Showcase.c1Wear(p, set.key, 5, (element == null ? Element.FROST : element).name());
        else Showcase.c1Wear(p, set.key, 5);
    }

    /** A weapon in the open: an item display in full light, turned to {@code yaw} and by {@code roll} in its own plane. */
    static void show(ServerPlayer p, ItemStack s, Vec3 at, float yaw, float roll, float scale) {
        double half = Math.toRadians(roll) / 2;
        cmd(p, String.format(Locale.ROOT, "summon minecraft:item_display %.3f %.3f %.3f {item:%s,item_display:\"fixed\",brightness:{sky:15,block:15},Rotation:[%.1ff,0f],"
                        + "transformation:{translation:[0f,0f,0f],scale:[%.2ff,%.2ff,%.2ff],left_rotation:[0f,0f,%.5ff,%.5ff],right_rotation:[0f,0f,0f,1f]}}",
                at.x, at.y, at.z, s.save(p.registryAccess()), yaw, scale, scale, scale, Math.sin(half), Math.cos(half)));
    }

    /** A golden word in the open, turned to {@code yaw}. */
    static void label(ServerPlayer p, String text, Vec3 at, float yaw, float scale) {
        cmd(p, String.format(Locale.ROOT, "summon minecraft:text_display %.3f %.3f %.3f {text:'{\"text\":\"%s\",\"color\":\"gold\",\"bold\":true}',background:0,shadow:1b,brightness:{sky:15,block:15},"
                + "Rotation:[%.1ff,0f],transformation:{translation:[0f,0f,0f],scale:[%.2ff,%.2ff,%.2ff],left_rotation:[0f,0f,0f,1f],right_rotation:[0f,0f,0f,1f]}}",
                at.x, at.y, at.z, text, yaw, scale, scale, scale));
    }

    /** The place as it was: everything alive or shown away, no light of ours, the player as they came. */
    static void clean(ServerPlayer p) {
        eye(null);
        key(false);
        specks(true);
        dark = false;
        p.stopUsingItem();
        cmd(p, "tick unfreeze");
        List<Entity> all = new ArrayList<>();
        p.serverLevel().getAllEntities().forEach(all::add);
        for (Entity e : all) if (!(e instanceof ServerPlayer)) e.discard();
        clearUnseen(p);
        p.getInventory().clearContent();
        cmd(p, "effect clear @s");
        if (p.level().dimension() == Travel.ABYSS) cmd(p, "effect give @s minecraft:night_vision infinite 0 true");
        cmd(p, "gamemode creative");
    }

    /** The player as the archer: where they stand and aim, the body turned {@code turn} degrees off the aim. */
    static void archer(ServerPlayer p, Spot spot, Vec3 feet, Vec3 aim, float turn, ItemStack main) {
        Vec3 at = spot.at(feet), d = spot.at(aim).subtract(at.add(0, 1.62, 0));
        float yaw = yaw(d);
        p.getAbilities().flying = false;
        p.onUpdateAbilities();
        p.teleportTo(p.serverLevel(), at.x, at.y, at.z, yaw, pitch(d));
        p.getInventory().selected = 0;
        p.setItemInHand(InteractionHand.MAIN_HAND, main);
        p.getInventory().setItem(20, new ItemStack(Items.ARROW, 64));
        Scheduler.later(p.serverLevel(), 5, () -> client(() -> {
            var pl = Minecraft.getInstance().player;
            pl.yBodyRot = pl.yBodyRotO = yaw + turn;
        }));
    }

    private static float yaw(Vec3 way) {
        return (float) Math.toDegrees(Math.atan2(-way.x, way.z));
    }

    private static float pitch(Vec3 way) {
        return (float) -Math.toDegrees(Math.atan2(way.y, way.horizontalDistance()));
    }

    // ------------------------------------------------------------------ the camera

    /** The picture is taken from {@code from} toward {@code to}, whatever the player does: from a marker stand's eye, which has no height. */
    static void camera(ServerPlayer p, Vec3 from, Vec3 to, int fov) {
        Vec3 d = to.subtract(from);
        ArmorStand stand = EntityType.ARMOR_STAND.create(p.serverLevel());
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("Marker", true);
        stand.readAdditionalSaveData(tag);
        stand.setInvisible(true);
        stand.setNoGravity(true);
        stand.moveTo(from.x, from.y, from.z, yaw(d), pitch(d));
        stand.setYHeadRot(yaw(d));
        stand.setYBodyRot(yaw(d));
        p.serverLevel().addFreshEntity(stand);
        Scheduler.later(p.serverLevel(), 3, () -> eye(stand));
        if (p.level().dimension() == Travel.ABYSS && !dark) cmd(p, "effect give @s minecraft:night_vision infinite 0 true");
        client(() -> Minecraft.getInstance().options.fov().set(fov));
    }

    /** What the picture is taken from: an entity, or the player (null). */
    private static void eye(@Nullable Entity from) {
        client(() -> {
            Minecraft mc = Minecraft.getInstance();
            Entity e = from == null || mc.level == null ? null : mc.level.getEntity(from.getId());
            mc.setCameraEntity(e == null ? mc.player : e);
        });
    }

    /** The motes a place has in its air: they pass right before the camera, so the weapons' portraits do without. */
    static void specks(boolean on) {
        client(() -> {
            Minecraft mc = Minecraft.getInstance();
            mc.options.particles().set(on ? ParticleStatus.ALL : ParticleStatus.MINIMAL);
            if (!on) mc.particleEngine.setLevel(mc.level); // those already in the air go too
        });
    }

    /** The use key held or let go: a held bow is drawn. */
    private static void key(boolean down) {
        client(() -> Minecraft.getInstance().options.keyUse.setDown(down));
    }

    /** On the client: the first person's hand, without the HUD. */
    static void hand() {
        Minecraft.getInstance().options.hideGui = false;
        Showcase.handOnly = true;
    }
}

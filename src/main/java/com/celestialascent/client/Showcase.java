package com.celestialascent.client;

import com.celestialascent.CelestialAscent;
import com.celestialascent.ascendant.FirstAscendant;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.Telegraph;
import com.celestialascent.boss.ascension.AscensionProgress;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.core.Content;
import com.celestialascent.core.Fx;
import com.celestialascent.core.Travel;
import com.celestialascent.core.station.StationButtons;
import com.celestialascent.core.station.StationLayout;
import com.celestialascent.evolution.perk.PerkId;
import com.celestialascent.evolution.perk.PerkOption;
import com.celestialascent.evolution.perk.Perks;
import com.celestialascent.evolution.socket.Sockets;
import com.celestialascent.progress.Constellations;
import com.celestialascent.progress.Progress;
import com.celestialascent.trial.Rush;
import com.celestialascent.trial.TrialAltarBlock;
import com.celestialascent.trial.TrialAltarMenu;
import com.celestialascent.trial.TrialArena;
import com.celestialascent.trial.TrialFlow;
import com.celestialascent.trial.TrialItems;
import com.celestialascent.trial.TrialProgress;
import com.celestialascent.trial.TrialRecords;
import com.celestialascent.trial.TrialRun;
import com.celestialascent.trial.TrialRuns;
import com.celestialascent.trial.TrialStart;
import com.celestialascent.trial.TrialTimings;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.util.ObfuscationReflectionHelper;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Development-only visual verification: with -Dcelestialascent.showcase=true the client runs a
 * scripted tour of the mod's content in singleplayer and saves screenshots to screenshots/ca_*.png.
 */
@EventBusSubscriber(modid = CelestialAscent.MODID, value = Dist.CLIENT)
public final class Showcase {
    private Showcase() {}

    private static final boolean ENABLED = Boolean.getBoolean("celestialascent.showcase");
    private static final String ONLY = System.getProperty("celestialascent.showcase.only", "");

    record Step(int ticks, Consumer<ServerPlayer> server, String shot, float yaw, float pitch, CameraType camera) {}

    static final List<Step> STEPS = new ArrayList<>();
    private static int index = -1, timer = 0, startDelay = 100;

    /** What the tour waits for before it counts the running step's ticks ({@link #await}), and for how many ticks at most. */
    private static java.util.function.BooleanSupplier until;
    private static int patience;
    /**
     * While true the HUD stays off, though {@code hideGui} is not set: the first person's hand alone (the game draws none with
     * the GUI hidden). Every step starts without it.
     */
    static boolean handOnly;

    /** From a step's action, on the client: its ticks count only once {@code done} says so, or after {@code most} ticks. */
    static void await(java.util.function.BooleanSupplier done, int most) {
        until = done;
        patience = most;
    }

    @SubscribeEvent
    public static void noHud(net.neoforged.neoforge.client.event.RenderGuiEvent.Pre e) {
        if (handOnly) e.setCanceled(true);
    }

    static void cmd(ServerPlayer p, String c) {
        MinecraftServer s = p.server;
        s.getCommands().performPrefixedCommand(p.createCommandSourceStack().withPermission(4).withSuppressedOutput(), c);
    }

    static void step(int wait, String shot, float yaw, float pitch, String... commands) {
        STEPS.add(new Step(wait, p -> { for (String c : commands) cmd(p, c); }, shot, yaw, pitch, CameraType.FIRST_PERSON));
    }

    static void step(int wait, String shot, float yaw, float pitch, CameraType cam, Consumer<ServerPlayer> action) {
        STEPS.add(new Step(wait, action, shot, yaw, pitch, cam));
    }

    /** Whether a step with this shot runs under the filter ({@code -PshowcaseOnly}): a filtered-out step runs nothing. */
    static boolean shoots(String shot) {
        return ONLY.isEmpty() || shot.matches(ONLY);
    }

    private static String stand(int x, String set, String element) {
        String comp = element == null ? "" : ",components:{\"celestialascent:element\":\"" + element + "\"}";
        String[] pieces = {"boots", "leggings", "chestplate", "helmet"};
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 4; i++) {
            if (i > 0) sb.append(',');
            sb.append("{id:\"celestialascent:").append(set).append('_').append(pieces[i]).append("\",count:1").append(comp).append('}');
        }
        return "summon armor_stand " + x + " 201 6 {ShowArms:1b,NoBasePlate:1b,NoGravity:1b,Rotation:[180f,0f],ArmorItems:[" + sb + "]}";
    }

    /** An armor stand wearing a full set at an evolution stage (front view). */
    private static String stagedStand(double x, String set, String element, int stage) {
        String comp = ",components:{\"celestialascent:armor_stage\":" + stage + (element == null ? "" : ",\"celestialascent:element\":\"" + element + "\"") + "}";
        String[] pieces = {"boots", "leggings", "chestplate", "helmet"};
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 4; i++) {
            if (i > 0) sb.append(',');
            sb.append("{id:\"celestialascent:").append(set).append('_').append(pieces[i]).append("\",count:1").append(comp).append('}');
        }
        return "summon armor_stand " + x + " 200 -5 {ShowArms:1b,NoBasePlate:1b,NoGravity:1b,Rotation:[180f,0f],ArmorItems:[" + sb + "]}";
    }

    private static String boss(String id, double x, double y, double z) {
        return "summon celestialascent:" + id + " " + x + " " + y + " " + z + " {NoAI:1b,Rotation:[180f,0f],PersistenceRequired:1b}";
    }

    static final String CLEAR = "tp @e[type=!player] 0 -500 0";

    private static void build() {
        if (ONLY.startsWith("d1_") && !ONLY.startsWith("d1_ender")) { // the bows and crossbows (d1_*) build their own stage: alone they need nothing of the rest
            RangedShowcase.build(ONLY.startsWith("d1_stage") && !ONLY.startsWith("d1_stages"));
            if (STEPS.stream().noneMatch(s -> s.shot() != null && s.shot().matches(ONLY))) STEPS.clear(); // only the gallery's
            RangedGallery.build();
            return;
        }
        if (ONLY.startsWith("d2_")) { // the swords, battleaxes and multitools (d2_*) likewise
            MeleeShowcase.build();
            if (STEPS.stream().noneMatch(s -> s.shot() != null && s.shot().matches(ONLY))) STEPS.clear();
            MeleeGallery.build();
            return;
        }
        String stage = "fill -24 199 -12 24 199 24 minecraft:smooth_quartz";
        // Go there first and hover so the chunks load before the stage is built.
        STEPS.add(new Step(120, p -> {
            cmd(p, "gamemode creative");
            cmd(p, "tp @s 0 210 -8 0 0");
            p.getAbilities().flying = true;
            p.onUpdateAbilities();
        }, null, 0, 0, CameraType.FIRST_PERSON));
        step(40, null, 0, 0, "time set 6000", "weather clear", "gamerule doDaylightCycle false",
                "gamerule doMobSpawning false", "gamerule doWeatherCycle false", "gamerule sendCommandFeedback false",
                "gamerule doEntityDrops false", "gamerule doMobLoot false",
                "fill -24 200 -12 24 212 24 minecraft:air", stage, "tp @s 0 200 -8 0 0");
        warningZones();
        // Titans
        step(80, "titans", 0, 8, CLEAR, boss("frost_titan", -9, 200, 8), boss("tide_titan", -3, 200, 8),
                boss("storm_titan", 3, 200, 8), boss("magma_titan", 9, 200, 8), "tp @s 0 202 -10 0 8");
        for (String t : new String[]{"frost_titan", "tide_titan", "storm_titan", "magma_titan"}) {
            step(50, t, 0, 0, CLEAR, boss(t, 0, 200, 2), "tp @s 0 202.5 -6 0 0");
        }
        // Later bosses
        step(80, "bosses", 0, 6, CLEAR, boss("sentinel_construct", -11, 200, 8), boss("ender_colossus", -5, 200, 10),
                boss("sun_herald", 1, 200, 8), boss("void_sovereign", 7, 200, 10), boss("astral_seraph", 12, 203, 8),
                boss("nebula_leviathan", 0, 208, 14), "tp @s 0 203 -12 0 6");
        for (String t : new String[]{"sentinel_construct", "ender_colossus", "astral_seraph", "nebula_leviathan", "sun_herald", "void_sovereign"}) {
            boolean big = t.equals("ender_colossus") || t.equals("void_sovereign");
            step(50, t, 0, big ? -10 : 0, CLEAR, boss(t, 0, t.equals("astral_seraph") || t.equals("nebula_leviathan") ? 202 : 200, 3),
                    "tp @s 0 " + (big ? "203" : "202.5") + " " + (big ? "-9" : "-6") + " 0 0");
        }
        // Armor evolution: each set at stage I, II and III
        for (String[] set : new String[][]{{"titan", "frost"}, {"imperial", null}, {"stellar", null}, {"void", null}, {"ascendant", null}}) {
            step(40, "armor_stages_" + set[0], 0, 8, CLEAR, stagedStand(-2.2, set[0], set[1], 1), stagedStand(0, set[0], set[1], 2),
                    stagedStand(2.2, set[0], set[1], 3), "tp @s 0 201.3 -8.6 0 8");
            step(25, "armor_stages_" + set[0] + "_back", 180, 8, "tp @s 0 201.3 -1.4 180 8");
        }
        // Gallery for the CurseForge page: clean platform, night (glow shows), no chat
        step(60, "gallery_setup", 0, 0, "kill @e[type=!minecraft:player]", "fill -24 200 -12 24 212 24 minecraft:air",
                "fill -24 199 -12 24 199 24 minecraft:polished_deepslate", "time set 18000", "tp @s 0 202 -8 0 0");
        Object[][] trios = {{"astral_seraph", 6, 11, 202}, {"void_sovereign", 6, 12, 200}, {"frost_titan", 5, 10, 200}, {"sun_herald", 5, 10, 200},
                {"ender_colossus", 6, 13, 200}};
        for (Object[] t : trios) {
            String id = (String) t[0];
            int gap = (Integer) t[1], dist = (Integer) t[2], y = (Integer) t[3];
            step(60, "gallery_" + id, 0, 4, CLEAR,
                    "summon celestialascent:" + id + " " + gap + " " + y + " 4 {NoAI:1b,Rotation:[180f,0f],PersistenceRequired:1b,Phase:0}",
                    "summon celestialascent:" + id + " 0 " + y + " 4 {NoAI:1b,Rotation:[180f,0f],PersistenceRequired:1b,Phase:1}",
                    "summon celestialascent:" + id + " " + (-gap) + " " + y + " 4 {NoAI:1b,Rotation:[180f,0f],PersistenceRequired:1b,Phase:2}",
                    "tp @s 0 " + (y + 2.5) + " " + (4 - dist) + " 0 4");
        }
        step(50, "gallery_armor_ascendant", 180, 6, CLEAR, stagedStand(-2.2, "ascendant", null, 1), stagedStand(0, "ascendant", null, 2),
                stagedStand(2.2, "ascendant", null, 3), "tp @s 0 201.5 2.4 180 7");
        step(30, "gallery_armor_titan", 0, 6, CLEAR, stagedStand(-2.2, "titan", "frost", 1), stagedStand(0, "titan", "frost", 2),
                stagedStand(2.2, "titan", "frost", 3), "tp @s 0 201.5 -12.4 0 7");
        STEPS.add(new Step(60, p -> {
            cmd(p, CLEAR);
            String[] row = {"frost_altar", "tide_altar", "storm_altar", "magma_altar", "seraph_altar", "leviathan_altar", "herald_altar"};
            for (int i = 0; i < row.length; i++) cmd(p, "setblock " + (-9 + i * 3) + " 200 8 celestialascent:" + row[i] + "[facing=south]");
            String[] row2 = {"relic_pedestal[facing=south]", "imperial_pylon[restored=true]", "star_gate_pedestal[facing=south,head=true]",
                    "sky_altar[facing=south]", "void_infuser[facing=south]", "ascension_altar[facing=south]"};
            for (int i = 0; i < row2.length; i++) cmd(p, "setblock " + (-8 + i * 3) + " 200 4 celestialascent:" + row2[i]);
            if (p.serverLevel().getBlockEntity(new BlockPos(1, 200, 4)) instanceof com.celestialascent.core.station.StationBlockEntity st) {
                st.items.setItem(0, new net.minecraft.world.item.ItemStack(com.celestialascent.abyss.Abyss.ASC_CHESTPLATE.get()));
            }
            cmd(p, "tp @s 0 203 -3 0 24");
        }, "gallery_altars", 0, 24, CameraType.FIRST_PERSON));
        step(90, "gallery_cleanup", 0, 0, "kill @e[type=!minecraft:player]", "fill -24 200 -12 24 212 24 minecraft:air",
                "fill -24 199 -12 24 199 24 minecraft:smooth_quartz", "time set 6000");
        STEPS.add(new Step(60, p -> {
            cmd(p, "summon celestialascent:magma_titan 0 200 9 {Rotation:[180f,0f],PersistenceRequired:1b,IntroDone:1b}");
            cmd(p, "tp @s 0 202 -4 0 4");
        }, "hud_gallery_bar", 0, 4, CameraType.FIRST_PERSON));
        step(30, "hud_gallery_banner", 0, 4, "data merge entity @e[type=celestialascent:magma_titan,limit=1] {Health:340f}");
        step(10, "gallery_end", 0, 0, "kill @e[type=!minecraft:player]");
        // HUD: the custom boss bar and the stage change's title card (a real stage change: the titan loses health; its
        // card, shown 30 ticks in, takes the place of the stage banner for players near the boss)
        // Earlier shots leave bosses whose bars would fill the screen (named so it only runs with the HUD shots).
        step(90, "hud_clear", 0, 0, "kill @e[type=!minecraft:player]", "fill -24 200 -12 24 212 24 minecraft:air");
        STEPS.add(new Step(50, p -> {
            cmd(p, "summon celestialascent:frost_titan 0 200 10 {Rotation:[180f,0f],PersistenceRequired:1b,IntroDone:1b}");
            cmd(p, "tp @s 0 202 -3 0 5");
        }, "hud_bar", 0, 5, CameraType.FIRST_PERSON));
        step(30, "hud_banner", 0, 5, "data merge entity @e[type=celestialascent:frost_titan,limit=1] {Health:220f}");
        step(80, "hud_stage2", 0, 5, "tp @s 0 202 -3 0 5");
        step(30, "hud_banner3", 0, 5, "data merge entity @e[type=celestialascent:frost_titan,limit=1] {Health:110f}");
        step(80, "hud_stage3", 0, 5, "tp @s 0 202 -3 0 5");
        // Exhaustion: a 7% hit with the poise topped up (one hit alone never breaks it) staggers a fresh titan; its bar
        // shows the "Exhausted" tag (and the titan the "phase" pose until it has its own "stagger" animation). The killed
        // stage-3 titan's bar is gone after its death scene (140 ticks). Only damage with an attacker counts toward poise,
        // so the hit is the player's: magic, which its armor does not reduce.
        step(150, "hud_boss2_stagger_clear", 0, 0, "kill @e[type=!minecraft:player]");
        step(40, "hud_boss2_stagger_bar", 0, 5, "summon celestialascent:frost_titan 0 200 10 {Rotation:[180f,0f],PersistenceRequired:1b,IntroDone:1b}",
                "tp @s 0 202 -3 0 5");
        step(12, "hud_boss2_stagger", 0, 5, CameraType.FIRST_PERSON, p -> {
            for (CelestialBoss b : p.serverLevel().getEntitiesOfClass(CelestialBoss.class, p.getBoundingBox().inflate(32))) {
                b.hurt(b.damageSources().indirectMagic(p, p), (float) (0.07 * b.effectiveMaxHealth())); // magic: past its armor
                b.addPoise(CelestialBoss.POISE_SHARE);
            }
        });
        // Boss scenes: the intro, a stage change and the death of a fresh titan, each with its letterbox and title card,
        // in English and in German (longer words). The creative player is no target, so the titan stands still.
        sceneShots("");
        sceneHudShots();
        sceneShots("_de");
        STEPS.add(new Step(10, p -> client(() -> {
            if (languageBefore != null) language(languageBefore);
            languageBefore = null;
        }), null, 0, 0, CameraType.FIRST_PERSON));
        aiShots();
        minionShots();
        animationShots();
        frostShots();
        tideShots();
        stormShots();
        magmaShots();
        seraphShots();
        leviathanShots();
        heraldShots();
        sentinelShots();
        colossusShots();
        sovereignShots();
        motionShots();
        b1Shots();
        b2aShots();
        b2bShots();
        b3aShots();
        b3bShots();
        // C1's steps without a shot set up its frames for any filter: a filter that picks none of its frames skips them all
        int c1From = STEPS.size();
        c1Shots();
        if (!ONLY.isEmpty() && STEPS.subList(c1From, STEPS.size()).stream().noneMatch(s -> s.shot() != null && s.shot().matches(ONLY))) {
            STEPS.subList(c1From, STEPS.size()).clear();
        }
        // C2's steps without a shot set up its frames for any filter: a filter that picks none of its frames skips them all
        int c2From = STEPS.size();
        c2Shots();
        if (!ONLY.isEmpty() && STEPS.subList(c2From, STEPS.size()).stream().noneMatch(s -> s.shot() != null && s.shot().matches(ONLY))) {
            STEPS.subList(c2From, STEPS.size()).clear();
        }
        ArrowShowcase.build(); // the bows' and crossbows' abilities (d1_ender_*)
        if (ONLY.isEmpty()) { // the bows and crossbows (d1_*) and the other weapons (d2_*), each with their frames for the gallery
            RangedShowcase.build(false);
            RangedGallery.build();
            MeleeShowcase.build();
            MeleeGallery.build();
        }
        FxShowcase.build(); // Fx 2.0: the real effects gallery (fx_gallery_*)
        // Evolution: each boss in its three stages side by side (stage textures, growth)
        Object[][] stages = {{"frost_titan", 5, 12, 200}, {"tide_titan", 5, 12, 200}, {"storm_titan", 5, 12, 200}, {"magma_titan", 5, 12, 200},
                {"sentinel_construct", 4, 10, 200}, {"ender_colossus", 7, 17, 200}, {"astral_seraph", 5, 12, 202},
                {"nebula_leviathan", 8, 18, 204}, {"sun_herald", 5, 12, 200}, {"void_sovereign", 7, 16, 200}};
        for (Object[] st : stages) {
            String id = (String) st[0];
            int gap = (Integer) st[1], dist = (Integer) st[2], y = (Integer) st[3];
            String[] cmds = new String[5];
            cmds[0] = CLEAR;
            for (int k = 0; k < 3; k++) {
                cmds[k + 1] = "summon celestialascent:" + id + " " + ((1 - k) * gap) + " " + y + " 4 {NoAI:1b,Rotation:[180f,0f],PersistenceRequired:1b,Phase:" + k + "}";
            }
            cmds[4] = "tp @s 0 " + (y + 2.5) + " " + (4 - dist) + " 0 4";
            step(50, "stages_" + id, 0, 4, cmds);
        }
        // Armor on stands
        step(60, "armor", 0, 10, CLEAR, stand(-8, "titan", null), stand(-6, "titan", "frost"), stand(-4, "titan", "tide"),
                stand(-2, "titan", "storm"), stand(0, "titan", "magma"), stand(2, "imperial", null), stand(4, "stellar", null),
                stand(6, "void", null), stand(8, "ascendant", null), "tp @s 0 202 -2 0 10");
        step(40, "armor_close_titan", 0, 10, "tp @s -5 202 2.5 0 10");
        step(40, "armor_close_late", 0, 10, "tp @s 5 202 2.5 0 10");
        step(40, "armor_back", 180, 10, "tp @s 0 202 12 180 10");
        step(60, "player_ascendant", 0, 0, CameraType.THIRD_PERSON_FRONT, p -> {
            cmd(p, CLEAR);
            cmd(p, "item replace entity @s armor.head with celestialascent:ascendant_helmet");
            cmd(p, "item replace entity @s armor.chest with celestialascent:ascendant_chestplate");
            cmd(p, "item replace entity @s armor.legs with celestialascent:ascendant_leggings");
            cmd(p, "item replace entity @s armor.feet with celestialascent:ascendant_boots");
            cmd(p, "tp @s 0 200 0 180 15");
        });
        step(30, null, 0, 0, "clear @s");
        // Weapons and tools: lineups, element tints, abilities in action, tooltips, oil and potion
        WeaponShowcase.build();
        // Every block on a shelf
        STEPS.add(new Step(60, p -> {
            cmd(p, CLEAR);
            cmd(p, "fill -24 200 -12 24 212 24 minecraft:air");
            int i = 0;
            for (var b : Content.BLOCKS) {
                var id = BuiltInRegistries.BLOCK.getKey(b.get());
                int x = -15 + (i % 16) * 2, z = 4 + (i / 16) * 3;
                p.serverLevel().setBlockAndUpdate(new BlockPos(x, 200, z), b.get().defaultBlockState());
                i++;
            }
            cmd(p, "tp @s -8 202.2 1 0 20");
        }, "blocks", 0, 20, CameraType.FIRST_PERSON));
        step(30, "blocks_2", 0, 20, "tp @s 8 202.2 1 0 20");
        step(30, "blocks_3", 0, 25, "tp @s 0 202.6 4 0 25");
        // Floating tops: every animated block in a row, a restored pylon, the gate pedestal with its head, a station with an item
        STEPS.add(new Step(60, p -> {
            cmd(p, CLEAR);
            cmd(p, "fill -12 199 0 12 199 12 minecraft:smooth_stone");
            cmd(p, "fill -12 200 0 12 210 12 minecraft:air");
            String[] row = {"frost_altar", "tide_altar", "storm_altar", "magma_altar", "seraph_altar", "leviathan_altar", "herald_altar"};
            for (int i = 0; i < row.length; i++) cmd(p, "setblock " + (-9 + i * 3) + " 200 8 celestialascent:" + row[i] + "[facing=south]");
            String[] row2 = {"relic_pedestal[facing=south]", "imperial_pylon[restored=true]", "star_gate_pedestal[facing=south,head=true]",
                    "sky_altar[facing=south]", "void_infuser[facing=south]", "ascension_altar[facing=south]"};
            for (int i = 0; i < row2.length; i++) cmd(p, "setblock " + (-8 + i * 3) + " 200 4 celestialascent:" + row2[i]);
            if (p.serverLevel().getBlockEntity(new BlockPos(1, 200, 4)) instanceof com.celestialascent.core.station.StationBlockEntity st) {
                st.items.setItem(0, new net.minecraft.world.item.ItemStack(com.celestialascent.empire.Empire.CHESTPLATE.get()));
            }
            cmd(p, "time set 6000");
            cmd(p, "tp @s 0 203 -4 0 22");
        }, "floating", 0, 22, CameraType.FIRST_PERSON));
        step(13, "floating_later", 0, 22, "tp @s 0 203 -4 0 22");
        step(30, "floating_close", 0, 25, "tp @s -3 201.8 1.5 0 25");
        // GUIs
        String[][] guis = {{"bank_counter", "gui_bank"}, {"shop_stall", "gui_shop"}, {"titan_forge", "gui_titan_forge"},
                {"quest_board", "gui_quest_board"}, {"imperial_forge", "gui_imperial_forge"}, {"sky_altar", "gui_sky_altar"},
                {"void_infuser", "gui_void_infuser"}, {"ascension_altar", "gui_ascension_altar"}};
        for (String[] g : guis) {
            STEPS.add(new Step(30, p -> openGui(p, g[0]), g[1], 0, 30, CameraType.FIRST_PERSON));
        }
        // The Sky Altar's condition line (daytime: "Needs the open night sky") in German, where it is longest: the
        // client switches language for the shot and the next step switches back. At night under open sky it is gone.
        STEPS.add(new Step(40, p -> {
            cmd(p, "time set 6000");
            openGui(p, "sky_altar");
            client(() -> {
                languageBefore = Minecraft.getInstance().options.languageCode;
                language("de_de");
            });
        }, "gui_sky_altar_de", 0, 30, CameraType.FIRST_PERSON));
        STEPS.add(new Step(10, p -> client(() -> {
            if (languageBefore != null) language(languageBefore);
            languageBefore = null;
        }), null, 0, 0, CameraType.FIRST_PERSON));
        STEPS.add(new Step(30, p -> {
            cmd(p, "time set 18000");
            openGui(p, "sky_altar");
        }, "gui_sky_altar_night", 0, 30, CameraType.FIRST_PERSON));
        STEPS.add(new Step(10, p -> {
            p.closeContainer();
            cmd(p, "time set 6000");
        }, null, 0, 0, CameraType.FIRST_PERSON));
        // JEI pages (only in runs with JEI; the JEI classes are only touched from jeiSteps)
        if (net.neoforged.fml.ModList.get().isLoaded("jei")) jeiSteps();
        // The codex: front page at two stages of progress, then one spread per chapter section
        codex("codex_front", List.of("celestialascent:frost_titan", "celestialascent:tide_titan"), null, null);
        codex("codex_front_late", Constellations.ALL.stream().map(c -> c.boss().toString()).toList(), null, null);
        // The contents continued on its own spread, as it will be once more chapters come: today's chapters with at most
        // 8 rows a page (front: 8, the next spread's left page: the rest).
        STEPS.add(new Step(25, p -> client(() -> {
            GuideScreen.Contents.maxRowsForShowcase = 8;
            GuideScreen.open(null, null);
        }), "codex_front_paged", 0, 30, CameraType.FIRST_PERSON));
        STEPS.add(new Step(25, p -> client(() -> {
            GuideScreen.Contents.maxRowsForShowcase = 8;
            GuideScreen.openFrontSpread(1);
        }), "codex_front_paged_2", 0, 30, CameraType.FIRST_PERSON));
        STEPS.add(new Step(5, p -> client(() -> GuideScreen.Contents.maxRowsForShowcase = 0), null, 0, 0, CameraType.FIRST_PERSON));
        String[][] spreads = {{"intro", null}, {"economy", null}, {"titans", "titans"}, {"titans", "titan_fight"}, {"titans", "titan_armor"}, {"dragon", null},
                {"empire", "empire"}, {"empire", "imperial_armor"}, {"stargate", null}, {"stars", "celestials"}, {"stars", "stellar_armor"},
                {"abyss", "abyss"}, {"abyss", "void_armor"}, {"ascendant", null}, {"evolution", null}, {"builds", null}, {"builds", "evolution_sockets"}, {"weapons", null}, {"weapons", "forge"}, {"weapons", "counters"}, {"constellations", null}, {"projecte", null}};
        for (String[] sp : spreads) codex("codex_" + sp[0] + (sp[1] == null ? "" : "_" + sp[1]), null, sp[0], sp[1]);
        // The boss fights chapter page by page, in English and in German (longer words: other line breaks, more pages);
        // a spread past its end repeats the last one (the log names the count).
        bossFightSpreads("");
        germanCodex("codex_front_de", () -> GuideScreen.open(null, null));
        bossFightSpreads("_de");
        germanCodex("codex_titans_titan_fight_de", () -> GuideScreen.open("titans", "titan_fight"));
        STEPS.add(new Step(10, p -> client(() -> {
            if (languageBefore != null) language(languageBefore);
            languageBefore = null;
        }), null, 0, 0, CameraType.FIRST_PERSON));
        STEPS.add(new Step(10, p -> Minecraft.getInstance().execute(() -> Minecraft.getInstance().setScreen(null)), null, 0, 0, CameraType.FIRST_PERSON));
        // Constellations
        STEPS.add(new Step(80, p -> {
            for (var c : Constellations.ALL) Progress.recordKill(p, c.boss());
            cmd(p, "time set 18000");
            cmd(p, "tp @s 0 200 0 30 -55");
        }, "constellations_1", 30, -55, CameraType.FIRST_PERSON));
        step(30, "constellations_2", 200, -50, "tp @s 0 200 0 200 -50");
        step(30, "constellations_3", 300, -70, "tp @s 0 200 0 300 -70");
        // Dimensions and structures, seen as a spectator from above
        // (R-2c: over every sanctum's ruins, which reach 250; the sanctums float over the plain since Ruins 2.0)
        step(200, "fallen_stars", 0, 15, "gamemode spectator", "time set 6000",
                "execute in celestialascent:fallen_stars run tp @s 0 253 0 0 15");
        step(40, "fallen_stars_sky", 0, -35, "execute in celestialascent:fallen_stars run tp @s 0 253 0 135 -35");
        STEPS.add(new Step(200, p -> {
            // The nearest sanctum from the middle of the dimension, seen from 44 out and 20 over its floor.
            var stars = p.server.getLevel(com.celestialascent.core.Travel.FALLEN_STARS);
            var registry = stars.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.STRUCTURE);
            var sanctums = net.minecraft.core.HolderSet.direct(java.util.stream.Stream.of("seraph_sanctum", "leviathan_sanctum", "herald_sanctum")
                    .map(id -> registry.getHolderOrThrow(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.STRUCTURE,
                            net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, id)))).toList());
            var found = stars.getChunkSource().getGenerator().findNearestMapStructure(stars, sanctums, BlockPos.ZERO, 50, false);
            BlockPos at = found == null ? new BlockPos(0, 228, 0) : found.getFirst();
            int floor = found == null ? 228 : ((com.celestialascent.ruins.RuinStructure) found.getSecond().value()).site().fixedY().orElse(228);
            cmd(p, "execute in celestialascent:fallen_stars run tp @s " + at.getX() + " " + (floor + 20) + " " + (at.getZ() - 44) + " 0 22");
        }, "sanctum", 0, 22, CameraType.FIRST_PERSON));
        STEPS.add(new Step(200, p -> {
            var abyss = p.server.getLevel(com.celestialascent.core.Travel.ABYSS);
            BlockPos at = com.celestialascent.abyss.Abyss.cavePos(abyss, 0, 0);
            cmd(p, "effect give @s night_vision 999 0 true");
            cmd(p, "execute in celestialascent:abyss run tp @s " + at.getX() + " " + (at.getY() + 1) + " " + at.getZ() + " 0 10");
        }, "abyss", 0, 10, CameraType.FIRST_PERSON));
        // Structure locations on the devworld seed (from /celestialascent verify)
        step(300, "trade_city", 0, 40, "effect clear @s", "execute in minecraft:overworld run tp @s -343 105 -380 0 40");
        step(300, "frost_shrine_view", 0, 38, "execute in minecraft:overworld run tp @s -1152 140 470 0 38");
        step(300, "tide_shrine", 0, 35, "execute in minecraft:overworld run tp @s -160 95 10 0 35");
        step(300, "storm_shrine_view", 0, 40, "execute in minecraft:overworld run tp @s -256 190 505 0 40");
        step(300, "magma_shrine_view", 0, 15, "execute in minecraft:the_nether run tp @s -336 40 176 0 15");
        // the ruined capital nearest the old one (Ruins 2.0 sites: /celestialascent ruins find ruined_capital -1316 60 gives
        // core_b with its Pylon of the Throne at -1684, 59, 54; checked again with the end-city box margin of 16: the end
        // city 5 chunks east keeps its box farther off, the capital stands, audit 0 floating), from the south, high over its
        // quarter (a spectator: run alone, -PshowcaseOnly=ruined_capital, the steps before that make one are skipped, and the
        // void is below)
        step(300, "ruined_capital", 180, 30, "gamemode spectator", "execute in minecraft:the_end run tp @s -1684 105 140 180 30");
        step(300, "star_gate", 0, 35, "execute in minecraft:the_end run tp @s -1052 75 -725 0 35");
        cityTour();
        RuinTour.add();
        // -PshowcaseAt='x y z yaw pitch': one shot from there (for example a structure the retrogen built)
        String at = System.getProperty("celestialascent.showcase.at", "");
        if (!at.isBlank()) {
            String[] a = at.trim().split(" +");
            step(500, "look_at", Float.parseFloat(a[3]), Float.parseFloat(a[4]), "effect clear @s", "time set 6000",
                    "execute in minecraft:overworld run tp @s " + a[0] + " " + a[1] + " " + a[2] + " " + a[3] + " " + a[4]);
            step(120, "look_at_2", Float.parseFloat(a[3]), Float.parseFloat(a[4]), "tp @s ~ ~ ~ " + a[3] + " " + a[4]);
        }
    }

    // ------------------------------------------------------------------ boss overhaul

    /** Life of the showcase warning zones, and the tick they are frozen on (/tick freeze) for most shots: about 60 % full. */
    private static final int ZONE_LIFE = 100, ZONE_FREEZE = 60;

    /**
     * The three boss scenes on one frost titan, shot mid-card, plus a shot after the intro and after the death (no bars
     * left). {@code "_de"} switches the client to German first: the resource reload pauses the tour (not the server), so
     * it happens before the titan appears; the step after both runs switches back.
     */
    private static void sceneShots(String suffix) {
        STEPS.add(new Step(150, p -> {
            cmd(p, "kill @e[type=!minecraft:player]");
            cmd(p, "fill -24 200 -12 24 212 24 minecraft:air");
            cmd(p, "time set 6000");
            cmd(p, "tp @s 0 202 -3 0 5");
            if (suffix.equals("_de")) client(() -> {
                if (languageBefore == null) languageBefore = Minecraft.getInstance().options.languageCode;
                language("de_de");
            });
        }, "hud_boss2_scene_clear" + suffix, 0, 5, CameraType.FIRST_PERSON));
        // Intro (120 ticks): the card holds from tick 22 to 94. The player's Frost Titan kill is forgotten first, or
        // (having defeated every boss) it would get the 40-tick veterans' intro without a card.
        step(45, "hud_boss2_scene_intro" + suffix, 0, 5, CameraType.FIRST_PERSON, p -> {
            forgetKill(p, "frost_titan");
            cmd(p, "summon celestialascent:frost_titan 0 200 10 {Rotation:[180f,0f],PersistenceRequired:1b}");
            cmd(p, "tp @s 0 202 -3 0 5");
        });
        step(85, "hud_boss2_scene_intro_end" + suffix, 0, 5, "tp @s 0 202 -3 0 5");
        STEPS.add(new Step(1, Showcase::restoreKills, null, 0, 0, CameraType.FIRST_PERSON)); // the kill back
        // Stage change (70 ticks): the card holds from tick 22 to 44.
        step(30, "hud_boss2_scene_transition" + suffix, 0, 5, "data merge entity @e[type=celestialascent:frost_titan,limit=1] {Health:220f}");
        step(60, "hud_boss2_scene_transition_end" + suffix, 0, 5, "tp @s 0 202 -3 0 5");
        // Death (140 ticks): the card holds from tick 22 to 114; the titan is removed at 140. A fresh titan in the open
        // (the stage change's ice spikes hide the first one).
        step(20, "hud_boss2_scene_death_setup" + suffix, 0, 5, CameraType.FIRST_PERSON, p -> {
            discardBosses(p); // no death scene: gone at once, with its bar
            cmd(p, "summon celestialascent:frost_titan 0 200 10 {Rotation:[180f,0f],PersistenceRequired:1b,IntroDone:1b}");
            cmd(p, "tp @s 0 202 -3 0 5");
        });
        step(50, "hud_boss2_scene_death" + suffix, 0, 5, "kill @e[type=celestialascent:frost_titan,distance=..40]");
        step(100, "hud_boss2_scene_death_end" + suffix, 0, 5, "tp @s 0 202 -3 0 5");
        // The widest title and the longest epithets must fit too.
        for (String[] b : new String[][]{{"sentinel_construct", "200"}, {"nebula_leviathan", "204"}}) {
            step(45, "hud_boss2_scene_long_" + b[0] + suffix, 0, 5, CameraType.FIRST_PERSON, p -> {
                discardBosses(p);
                cmd(p, "summon celestialascent:" + b[0] + " 0 " + b[1] + " 12 {Rotation:[180f,0f],PersistenceRequired:1b}");
                cmd(p, "tp @s 0 202 -3 0 5");
            });
        }
        step(5, "hud_boss2_scene_long_end" + suffix, 0, 5, CameraType.FIRST_PERSON, Showcase::discardBosses);
    }

    /**
     * Two checks of the scene overlay: a player who comes within 64 blocks during an intro gets its card within 10
     * ticks; and the card stays clear of the survival HUD (armor, hearts, the action bar, the held item's name) at the
     * largest GUI scale the window allows.
     */
    private static void sceneHudShots() {
        step(20, "hud_boss2_scene_late_setup", 0, 5, CameraType.FIRST_PERSON, p -> {
            discardBosses(p);
            cmd(p, "tp @s 0 202 -80 0 5"); // 90 blocks away: it sees the boss, but no scene
            cmd(p, "summon celestialascent:frost_titan 0 200 10 {Rotation:[180f,0f],PersistenceRequired:1b}");
        });
        step(35, "hud_boss2_scene_late", 0, 5, "tp @s 0 202 -3 0 5");
        step(30, "hud_boss2_scene_hud_setup", 0, 5, CameraType.FIRST_PERSON, p -> {
            discardBosses(p);
            cmd(p, "gamemode survival");
            cmd(p, "effect give @s minecraft:resistance 60 255 true");
            for (String[] a : new String[][]{{"head", "iron_helmet"}, {"chest", "iron_chestplate"}, {"legs", "iron_leggings"}, {"feet", "iron_boots"}}) {
                cmd(p, "item replace entity @s armor." + a[0] + " with minecraft:" + a[1]);
            }
            cmd(p, "item replace entity @s hotbar.1 with minecraft:diamond_sword");
            cmd(p, "tp @s 0 202 -3 0 5");
            cmd(p, "summon celestialascent:frost_titan 0 200 10 {Rotation:[180f,0f],PersistenceRequired:1b}");
        });
        step(15, "hud_boss2_scene_hud", 0, 5, CameraType.FIRST_PERSON, p -> {
            cmd(p, "title @s actionbar {\"text\":\"The action bar stays clear\"}");
            client(() -> { // the held item's name shows when the slot changes
                Minecraft mc = Minecraft.getInstance();
                if (mc.player == null || mc.getConnection() == null) return;
                mc.player.getInventory().selected = 1;
                mc.getConnection().send(new net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket(1));
            });
        });
        step(5, "hud_boss2_scene_hud_end", 0, 5, CameraType.FIRST_PERSON, p -> {
            discardBosses(p);
            for (String slot : new String[]{"armor.head", "armor.chest", "armor.legs", "armor.feet", "hotbar.1"}) {
                cmd(p, "item replace entity @s " + slot + " with minecraft:air");
            }
            cmd(p, "effect clear @s");
            cmd(p, "gamemode creative");
            client(() -> {
                Minecraft mc = Minecraft.getInstance();
                if (mc.player == null || mc.getConnection() == null) return;
                mc.player.getInventory().selected = 0;
                mc.getConnection().send(new net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket(0));
            });
        });
    }

    /**
     * AI rules: the projectile ward's shell on a Frost Titan by day and on a Void Sovereign by night, every boss warded
     * (the shell's size on each), the grounding pulse's tether at its visible moment (frozen right after it lands on a
     * flier, an armour stand with an elytra 7 blocks up), and the Grounded icon on the HUD. The bosses stand without AI,
     * so their wards stay up; the pulse's boss has AI and its stand as target.
     */
    private static void aiShots() {
        step(60, "boss2_ai_ward", 0, 6, CameraType.FIRST_PERSON, p -> {
            aiStage(p, "smooth_quartz", 6000);
            cmd(p, "summon celestialascent:frost_titan 0 200 6 {NoAI:1b,Rotation:[180f,0f],PersistenceRequired:1b,IntroDone:1b}");
            cmd(p, "tp @s 0 202.5 -1.5 0 6");
            ward(p);
        });
        // The same under Fabulous graphics (the shell then draws into the item/entity target with its own depth): it must
        // still show over the body. The graphics mode is restored by the next, unnamed step.
        step(90, "boss2_ai_ward_fabulous", 0, 6, CameraType.FIRST_PERSON, p -> {
            client(() -> graphics(net.minecraft.client.GraphicsStatus.FABULOUS));
            aiStage(p, "smooth_quartz", 6000);
            cmd(p, "summon celestialascent:frost_titan 0 200 6 {NoAI:1b,Rotation:[180f,0f],PersistenceRequired:1b,IntroDone:1b}");
            cmd(p, "tp @s 0 202.5 -1.5 0 6");
            ward(p);
        });
        STEPS.add(new Step(40, p -> client(() -> graphics(null)), null, 0, 0, CameraType.FIRST_PERSON));
        step(60, "boss2_ai_ward_side", -55, 8, CameraType.FIRST_PERSON, p -> {
            aiStage(p, "grass_block", 6000);
            cmd(p, "summon celestialascent:frost_titan 0 200 6 {NoAI:1b,Rotation:[180f,0f],PersistenceRequired:1b,IntroDone:1b}");
            cmd(p, "tp @s -6.5 203 1.5 -55 8");
            ward(p);
        });
        step(60, "boss2_ai_ward_leviathan", 30, 10, CameraType.FIRST_PERSON, p -> {
            aiStage(p, "smooth_quartz", 6000);
            cmd(p, "summon celestialascent:nebula_leviathan 0 203 6 {NoAI:1b,Rotation:[120f,0f],PersistenceRequired:1b,IntroDone:1b}");
            cmd(p, "tp @s -6 206 -6 -30 14");
            ward(p);
        });
        step(20, "boss2_ai_ward_leviathan_top", 0, 90, "tp @s 0 216 6 0 90");
        step(60, "boss2_ai_ward_night", 0, 4, CameraType.FIRST_PERSON, p -> {
            aiStage(p, "polished_deepslate", 18000);
            cmd(p, "summon celestialascent:void_sovereign 0 200 8 {NoAI:1b,Rotation:[180f,0f],PersistenceRequired:1b,IntroDone:1b}");
            cmd(p, "tp @s 0 202.5 -5 0 4");
            ward(p);
        });
        step(70, "boss2_ai_ward_titans", 0, 8, CameraType.FIRST_PERSON, p -> {
            aiStage(p, "smooth_quartz", 6000);
            String[] titans = {"frost_titan", "tide_titan", "storm_titan", "magma_titan"};
            for (int i = 0; i < titans.length; i++) {
                cmd(p, "summon celestialascent:" + titans[i] + " " + (-10.5 + i * 7) + " 200 8 {NoAI:1b,Rotation:[180f,0f],PersistenceRequired:1b,IntroDone:1b}");
            }
            cmd(p, "tp @s 0 203 -11 0 8");
            ward(p);
        });
        step(70, "boss2_ai_ward_bosses", 0, 4, CameraType.FIRST_PERSON, p -> {
            aiStage(p, "smooth_quartz", 6000);
            Object[][] bosses = {{"sentinel_construct", -15, 200, 8}, {"ender_colossus", -7, 200, 12}, {"sun_herald", 1.5, 200, 8},
                    {"void_sovereign", 9.5, 200, 12}, {"astral_seraph", 17, 203, 8}, {"nebula_leviathan", 0, 209, 20}};
            for (Object[] b : bosses) {
                cmd(p, "summon celestialascent:" + b[0] + " " + b[1] + " " + b[2] + " " + b[3] + " {NoAI:1b,Rotation:[180f,0f],PersistenceRequired:1b,IntroDone:1b}");
            }
            cmd(p, "tp @s 0 204 -15 0 4");
            ward(p);
        });
        // Ambient particles of the bosses above are gone before the tether shot.
        step(60, "boss2_ai_antiair_clear", 0, 0, CameraType.FIRST_PERSON, p -> aiStage(p, "smooth_quartz", 6000));
        step(45, "boss2_ai_antiair", 0, -8, CameraType.FIRST_PERSON, p -> {
            aiStage(p, "smooth_quartz", 6000);
            cmd(p, "summon celestialascent:frost_titan 3 200 10 {Rotation:[180f,0f],PersistenceRequired:1b,IntroDone:1b}");
            cmd(p, "summon armor_stand -4 207 4 {NoGravity:1b,ShowArms:1b,Rotation:[150f,0f],Pose:{LeftArm:[-20f,0f,-30f],RightArm:[-20f,0f,30f]},"
                    + "ArmorItems:[{id:\"minecraft:iron_boots\",count:1},{id:\"minecraft:iron_leggings\",count:1},{id:\"minecraft:elytra\",count:1},"
                    + "{id:\"minecraft:iron_helmet\",count:1}]}");
            cmd(p, "tp @s 0 202 -6 0 -8");
            var level = p.serverLevel();
            var stand = level.getEntitiesOfClass(net.minecraft.world.entity.decoration.ArmorStand.class, p.getBoundingBox().inflate(32)).stream().findFirst().orElse(null);
            for (CelestialBoss b : level.getEntitiesOfClass(CelestialBoss.class, p.getBoundingBox().inflate(32))) {
                if (stand == null) continue;
                b.setTarget(stand);
                b.forceAttack(com.celestialascent.boss.BossAi.GROUNDING_PULSE, stand);
            }
            // The pulse lands 16 ticks after it starts; frozen 2 ticks later, the tether shows.
            cmd(p, "tick freeze");
            cmd(p, "tick step " + (com.celestialascent.boss.BossAi.PULSE_WINDUP + 3));
        });
        step(5, null, 0, 0, CameraType.FIRST_PERSON, p -> {
            cmd(p, "tick unfreeze");
            aiStage(p, "smooth_quartz", 6000);
        });
        // As an anti-air hit gives it: no particles, the icon shows.
        step(20, "hud_boss2_grounded", 0, 6, CameraType.FIRST_PERSON, p -> {
            p.addEffect(new net.minecraft.world.effect.MobEffectInstance(com.celestialascent.effects.GroundedEffect.GROUNDED, 600, 0, false, false, true));
            cmd(p, "tp @s 0 202 -4 0 6");
        });
        step(5, null, 0, 0, "effect clear @s");
    }

    /** The graphics mode before {@link #graphics} changed it, or null. */
    private static net.minecraft.client.GraphicsStatus graphicsBefore;

    /**
     * Client thread: switches the graphics mode (and rebuilds the level renderer, as the video settings do), remembering
     * the one before; {@code null} restores that one, if it was changed.
     */
    private static void graphics(net.minecraft.client.GraphicsStatus mode) {
        Minecraft mc = Minecraft.getInstance();
        if (mode == null) {
            if (graphicsBefore == null) return;
            mode = graphicsBefore;
            graphicsBefore = null;
        } else if (graphicsBefore == null) {
            graphicsBefore = mc.options.graphicsMode().get();
        }
        mc.options.graphicsMode().set(mode);
        mc.levelRenderer.allChanged();
        com.mojang.logging.LogUtils.getLogger().info("[showcase] graphics {}, shader transparency {}", mode, Minecraft.useShaderTransparency());
    }

    // ------------------------------------------------------------------ boss minions

    /**
     * Boss minions: the Frost Shardling up close in a front three-quarter view at its own eye level (a spectator camera,
     * low over the floor), three of them beside a Frost Titan for scale, and its spawn, swing and shatter in game, caught
     * mid-way. Every minion belongs to a titan (else it leaves within a second): the close-ups' titan stands behind the
     * camera. Nothing has AI, so the poses stay; the swing and the death are started by hand.
     */
    private static void minionShots() {
        step(60, "boss2_minion_frost_shardling", 0, 10, CameraType.FIRST_PERSON, p -> {
            aiStage(p, "snow_block", 6000);
            CelestialBoss titan = showTitan(p, 0.5, 200, -24, 0);
            showShardling(p, titan, 0.5, 200, 4.5, 158, false);
            cmd(p, "gamemode spectator");
            cmd(p, "tp @s 0.5 199.6 2.75 0 10");
        });
        step(60, "boss2_minion_frost_shardling_group", 0, 7, CameraType.FIRST_PERSON, p -> {
            aiStage(p, "snow_block", 6000);
            CelestialBoss titan = showTitan(p, 0.5, 200, 9.5, 180);
            showShardling(p, titan, -2.6, 200, 5.4, 200, false);
            showShardling(p, titan, 3.2, 200, 4.9, 158, false);
            showShardling(p, titan, 1.0, 200, 3.2, 176, false);
            cmd(p, "gamemode spectator");
            cmd(p, "tp @s 0.5 200.7 -3.2 0 7");
        });
        // Spawn: added already appearing, shot about 0.25 s in (it rises out of the floor, its shards flying in).
        step(5, "boss2_minion_frost_shardling_spawn", 0, 8, CameraType.FIRST_PERSON, p -> {
            aiStage(p, "snow_block", 6000);
            CelestialBoss titan = showTitan(p, 0.5, 200, -24, 0);
            showShardling(p, titan, 0.5, 200, 4.5, 160, true);
            cmd(p, "gamemode spectator");
            cmd(p, "tp @s 0.5 199.55 1.9 0 8");
        });
        // The swing at its tell (the shard high over its head), then at the impact. The waits allow for the trigger's
        // way to the client (about two ticks).
        step(30, "boss2_minion_frost_shardling_swing_setup", 0, 8, CameraType.FIRST_PERSON, p -> {
            aiStage(p, "snow_block", 6000);
            CelestialBoss titan = showTitan(p, 0.5, 200, -24, 0);
            showShardling(p, titan, 0.5, 200, 4.5, 145, false);
            cmd(p, "gamemode spectator");
            cmd(p, "tp @s 0.5 199.55 2.0 0 8");
        });
        step(8, "boss2_minion_frost_shardling_swing", 0, 8, CameraType.FIRST_PERSON,
                p -> forShardlings(p, m -> m.triggerAnim("attack", "attack")));
        step(30, "boss2_minion_frost_shardling_swing_end", 0, 8, CameraType.FIRST_PERSON, p -> {});
        step(11, "boss2_minion_frost_shardling_swing_impact", 0, 8, CameraType.FIRST_PERSON,
                p -> forShardlings(p, m -> m.triggerAnim("attack", "attack")));
        // The shatter, about 0.4 s after the killing blow (pieces flying apart).
        step(30, "boss2_minion_frost_shardling_shatter_setup", 0, 8, CameraType.FIRST_PERSON, p -> {
            aiStage(p, "snow_block", 6000);
            CelestialBoss titan = showTitan(p, 0.5, 200, -24, 0);
            showShardling(p, titan, 0.5, 200, 4.5, 145, false);
            cmd(p, "gamemode spectator");
            cmd(p, "tp @s 0.5 199.55 2.0 0 8");
        });
        step(10, "boss2_minion_frost_shardling_shatter", 0, 8, CameraType.FIRST_PERSON, p -> forShardlings(p, m -> m.kill()));
        // Last (the sky takes a moment to follow a time change), night: the glow (heart, its fractures, the visor, the
        // shard's vein) beside the titan's.
        step(60, "boss2_minion_frost_shardling_night", 0, 7, CameraType.FIRST_PERSON, p -> {
            aiStage(p, "snow_block", 18000);
            CelestialBoss titan = showTitan(p, 0.5, 200, 9.5, 180);
            showShardling(p, titan, -2.6, 200, 5.4, 200, false);
            showShardling(p, titan, 3.2, 200, 4.9, 158, false);
            showShardling(p, titan, 1.0, 200, 3.2, 176, false);
            cmd(p, "gamemode spectator");
            cmd(p, "tp @s 0.5 200.7 -3.2 0 7");
        });

        STEPS.add(new Step(5, p -> {
            discardBosses(p);
            cmd(p, "gamemode creative");
            p.getAbilities().flying = true;
            p.onUpdateAbilities();
        }, null, 0, 0, CameraType.FIRST_PERSON));
    }

    // ------------------------------------------------------------------ boss animations

    /**
     * Boss animations (the main controller and the hurt flinch): a Frost Titan standing in stage 1 and stage 3 (until it
     * is converted, stage 3 falls back to the plain idle), walking across the view in stage 1 and 3 (it has AI and walks
     * to a point; the creative player is no target), a slam on the attack controller just before its impact, and the
     * flinch: a side view before a hit from in front of it and
     * 2, 3, 5 and 10 ticks after (it leans back, then settles), a front view of the camera's own hit, a hit from its
     * right seen from the front (it leans to its left), and an Ender Colossus, whose legs hang from its body: it tilts
     * its torso ({@link CelestialBoss#flinchBones()}), so its feet stay planted. A long attack after its clip keeps the idle.
     */
    private static void animationShots() {
        step(60, "boss2_anim_idle", 0, 6, CameraType.FIRST_PERSON, p -> {
            aiStage(p, "smooth_quartz", 6000);
            cmd(p, "summon celestialascent:frost_titan -4 200 8 {NoAI:1b,Rotation:[180f,0f],PersistenceRequired:1b,IntroDone:1b}");
            cmd(p, "summon celestialascent:frost_titan 4 200 8 {NoAI:1b,Rotation:[180f,0f],PersistenceRequired:1b,IntroDone:1b,Phase:2}");
            cmd(p, "tp @s 0 202.5 -6 0 6");
        });
        // It needs ground under it to find a path: it is told where to go once it has landed.
        for (String[] w : new String[][]{{"boss2_anim_walk", ""}, {"boss2_anim_walk_p3", ",Phase:2"}}) {
            step(10, w[0] + "_setup", 0, 6, CameraType.FIRST_PERSON, p -> {
                aiStage(p, "smooth_quartz", 6000);
                cmd(p, "summon celestialascent:frost_titan -12 200 8 {Rotation:[-90f,0f],PersistenceRequired:1b,IntroDone:1b" + w[1] + "}");
                cmd(p, "tp @s 0 202.5 -6 0 6");
            });
            step(30, w[0], 0, 6, CameraType.FIRST_PERSON, p -> {
                for (CelestialBoss b : p.serverLevel().getEntitiesOfClass(CelestialBoss.class, p.getBoundingBox().inflate(48))) {
                    b.getNavigation().moveTo(14, 200, 8, 1.0);
                }
            });
            step(6, w[0] + "_2", 0, 6, CameraType.FIRST_PERSON, p -> {});
        }
        // An attack still plays on its own controller: the slam just before its impact (an armour stand as its target).
        step(20, "boss2_anim_attack_setup", 0, 6, CameraType.FIRST_PERSON, p -> {
            aiStage(p, "smooth_quartz", 6000);
            cmd(p, "summon celestialascent:frost_titan 0 200 8 {Rotation:[180f,0f],PersistenceRequired:1b,IntroDone:1b}");
            cmd(p, "summon armor_stand 0 200 4 {Rotation:[0f,0f]}");
            cmd(p, "tp @s -7 202.5 1 -60 6");
        });
        step(16, "boss2_anim_attack", -60, 6, CameraType.FIRST_PERSON, p -> {
            var stand = p.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.decoration.ArmorStand.class, p.getBoundingBox().inflate(32))
                    .stream().findFirst().orElse(null);
            for (CelestialBoss b : p.serverLevel().getEntitiesOfClass(CelestialBoss.class, p.getBoundingBox().inflate(48))) {
                if (stand == null) continue;
                b.setTarget(stand);
                b.forceAttack("slam", stand);
            }
        });
        step(5, null, 0, 0, "kill @e[type=minecraft:armor_stand]");
        // The end of the slam's 38-tick clip, as long as the attack: "main" takes over again and blends from the clip's
        // last pose into its idle, started afresh, with no cut and no rest pose in between.
        step(20, "boss2_anim_attack_end_setup", -60, 6, CameraType.FIRST_PERSON, p -> {
            aiStage(p, "smooth_quartz", 6000);
            cmd(p, "summon celestialascent:frost_titan 0 200 8 {Rotation:[180f,0f],PersistenceRequired:1b,IntroDone:1b}");
            cmd(p, "summon armor_stand 0 200 4 {Rotation:[0f,0f]}");
            cmd(p, "tp @s -7 202.5 1 -60 6");
        });
        step(35, "boss2_anim_attack_end_t35", -60, 6, CameraType.FIRST_PERSON, p -> {
            var stand = p.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.decoration.ArmorStand.class, p.getBoundingBox().inflate(32))
                    .stream().findFirst().orElse(null);
            for (CelestialBoss b : p.serverLevel().getEntitiesOfClass(CelestialBoss.class, p.getBoundingBox().inflate(48))) {
                if (stand == null) continue;
                b.setTarget(stand);
                b.forceAttack("slam", stand);
            }
        });
        for (int[] t : new int[][]{{2, 37}, {2, 39}, {2, 41}, {3, 44}, {6, 50}}) {
            step(t[0], "boss2_anim_attack_end_t" + t[1], -60, 6, CameraType.FIRST_PERSON, p -> {});
        }
        step(5, null, 0, 0, "kill @e[type=minecraft:armor_stand]");
        // The boss2_anim_attack_long_* steps (an attack running on past its clip, "main" keeping the idle loop under it)
        // are retired: every boss has the full 2.0 set now, whose attack clips are each exactly as long as their attack
        // (AnimationTests.animationSetsComplete checks it strictly, validate.py's contract too), so no attack outlasts
        // its clip any more (the Sentinel's overload, the last stand-in, has had its own 96-tick clip since stage b).
        // Side view: it faces north (to the camera's right); the hit comes from in front of it.
        step(40, "boss2_anim_flinch_rest", 90, 4, CameraType.FIRST_PERSON, p -> {
            aiStage(p, "smooth_quartz", 6000);
            cmd(p, "summon celestialascent:frost_titan 0 200 6 {NoAI:1b,Rotation:[180f,0f],PersistenceRequired:1b,IntroDone:1b}");
            cmd(p, "tp @s 9 202.2 6.5 90 4");
        });
        step(2, "boss2_anim_flinch_t2", 90, 4, CameraType.FIRST_PERSON, p -> hitFrom(p, new Vec3(0.5, 202, -2)));
        step(1, "boss2_anim_flinch_t3", 90, 4, CameraType.FIRST_PERSON, p -> {});
        step(2, "boss2_anim_flinch_t5", 90, 4, CameraType.FIRST_PERSON, p -> {});
        step(5, "boss2_anim_flinch_t10", 90, 4, CameraType.FIRST_PERSON, p -> {});
        // Front view: the camera's own hit (magic from the player), and a hit from its right (east, the camera's left).
        step(30, "boss2_anim_flinch_front_rest", 0, 6, CameraType.FIRST_PERSON, p -> {
            aiStage(p, "smooth_quartz", 6000);
            cmd(p, "summon celestialascent:frost_titan 0 200 6 {NoAI:1b,Rotation:[180f,0f],PersistenceRequired:1b,IntroDone:1b}");
            cmd(p, "tp @s 0 202.5 -1.5 0 6");
        });
        step(3, "boss2_anim_flinch_front", 0, 6, CameraType.FIRST_PERSON, p -> {
            for (CelestialBoss b : p.serverLevel().getEntitiesOfClass(CelestialBoss.class, p.getBoundingBox().inflate(48))) {
                b.invulnerableTime = 0;
                b.hurt(b.damageSources().indirectMagic(p, p), (float) (0.01 * b.effectiveMaxHealth()));
            }
        });
        step(20, null, 0, 6, CameraType.FIRST_PERSON, p -> {});
        step(3, "boss2_anim_flinch_side_hit", 0, 6, CameraType.FIRST_PERSON, p -> hitFrom(p, new Vec3(8, 202, 6.5)));
        step(30, "boss2_anim_flinch_colossus_rest", 90, 2, CameraType.FIRST_PERSON, p -> {
            aiStage(p, "smooth_quartz", 6000);
            cmd(p, "summon celestialascent:ender_colossus 0 200 6 {NoAI:1b,Rotation:[180f,0f],PersistenceRequired:1b,IntroDone:1b}");
            cmd(p, "tp @s 13 203 6.5 90 2");
        });
        step(3, "boss2_anim_flinch_colossus", 90, 2, CameraType.FIRST_PERSON, p -> hitFrom(p, new Vec3(0.5, 203, -4)));
        STEPS.add(new Step(5, Showcase::discardBosses, null, 0, 0, CameraType.FIRST_PERSON));
    }

    // ------------------------------------------------------------------ the Frost Titan (boss overhaul pilot)

    /** Where the Frost Titan stands in its shots, facing north (-z); its target stands north of it. */
    private static final double FT_X = 0, FT_Y = 200, FT_Z = 10;

    /**
     * Frames are frozen on server ticks, and what a clip shows then comes from the titan's own leads, never from offsets
     * kept here: its attack clips are baked {@link CelestialBoss#attackClipLead()} ticks early (tools/art: Retime), so an
     * attack frozen on its impact tick shows the impact pose; a scene's clip tick shows on
     * {@link CelestialBoss#sceneTickOf} (the lag behind the scene, the speed of a short scene), the stagger's
     * {@link CelestialBoss#clipLag()} after it starts. Each step waits at most this many ticks more than the clip tick.
     */
    private static final int FROZEN_MARGIN = 20;

    /** The Frost Titan near the camera player (the shots summon one at a time), or null. */
    private static com.celestialascent.titans.FrostTitan frostTitan(ServerPlayer p) {
        return p.serverLevel().getEntitiesOfClass(com.celestialascent.titans.FrostTitan.class, p.getBoundingBox().inflate(48))
                .stream().findFirst().orElse(null);
    }
    /** The camera of the scene shots: in front of the titan to its right, above it, the titan clear of the title card. */
    private static void frostClose(ServerPlayer p) {
        look(p, -4.5, 204, 3.2, 0, 199.5, 10);
    }

    /** The camera of the pose shots: where a player fighting it stands, at a player's eye height, in front to its right. */
    private static void frostEye(ServerPlayer p) {
        look(p, -4.2, 200, 4.6, 0, 201.3, 10);
    }

    /** The latest impact tick of a Frost Titan attack, so a frozen shot waits long enough for its /tick step. */
    private static final int FT_LATEST_IMPACT = 24;

    /**
     * The Frost Titan's full tour (the 2.0 pilot, with its own animations):
     * <ul>
     *   <li>the intro with its letterbox and title card, in English and German ({@code hud_boss2_frost_titan_intro}),
     *       then the intro animation frozen at its moments (in the shell, cracking, the burst, rising, the roar, the
     *       glare);</li>
     *   <li>every attack frozen two ticks before its impact (the zones nearly full), on its impact tick ({@code _t0}),
     *       and at moments after it where the attack goes on;</li>
     *   <li>both stage changes at their transformation moments, the stagger, the death early, mid (the armour cracking
     *       off) and late (the shatter);</li>
     *   <li>the stand and walk loops of each stage, the anti-air volley from the side and the minion;</li>
     *   <li>the arena before, during (frozen ground and glacier walls) and after the fight, which must match before.</li>
     * </ul>
     * Every step is named boss2_frost_titan_* or hud_boss2_frost_titan_*, so
     * -PshowcaseOnly="(hud_)?boss2_frost_titan.*" runs exactly these.
     */
    private static void frostShots() {
        frostIntroShots();
        // {attack, phase, target (stand, pig or flier), frames to freeze at: ticks after the impact (negative: before)}
        // Wide frames (the zones): 2 ticks before the impact and moments after it. Close frames ("_impact", and named
        // ones): that many ticks after the impact (the impact itself: 0); the clips lead by the blend, so the frame
        // frozen on the server's impact tick is the clip's impact pose.
        Object[][] attacks = {
                {"slam", 0, "stand", new int[]{-2, 8}, new int[]{0}},
                {"slam_triple", 2, "stand", new int[]{-2, 13, 26}, new int[]{0, 13, 26}},
                {"ice_spikes", 0, "stand_far", new int[]{-2, 12}, new int[]{0}},
                {"frost_breath", 0, "stand", new int[]{-2, 18}, new int[]{0}},
                {"frozen_grasp", 0, "pig_live", new int[]{-2, 10, 20}, new int[]{0, 10, 19, 22}}, // in the hand; before and after the throw
                {"icicle_volley", 0, "flier", new int[]{-2, 3}, new int[]{0}},
                {"blizzard", 1, "pig", new int[]{-2, 19}, new int[]{0}}, // a creature: the storm's spikes come under it
                {"glacier_wall", 1, "stand_far", new int[]{-2, 8}, new int[]{0}},
                {"avalanche", 1, "stand_far", new int[]{-2}, new int[]{0}},
                {"absolute_zero", 2, "stand", new int[]{-2, 20}, new int[]{0, 20}},
                {"shatter", 2, "stand_far", new int[]{-2}, new int[]{0}},
        };
        for (Object[] a : attacks) {
            for (int frame : (int[]) a[3]) frostAttackShot((String) a[0], (Integer) a[1], (String) a[2], frame, false);
            for (int frame : (int[]) a[4]) frostAttackShot((String) a[0], (Integer) a[1], (String) a[2], frame, true);
        }
        frostSceneShots();
        frostBlendShots();
        frostLoopShots();
        frostArenaShots();
        frostFxShots();
        animCheckShots();
        STEPS.add(new Step(5, p -> {
            cmd(p, "tick unfreeze");
            discardBosses(p);
        }, null, 0, 0, CameraType.FIRST_PERSON));
    }

    /**
     * An automated check of the bosses' animation controllers: run {@code -PshowcaseOnly="anim_check.*"} (or add
     * {@code |anim_check.*} to any tour's filter) and look for "[AnimCheck]" in the log. {@link AnimCheck} watches every
     * boss in every frame of the whole run, not only these steps, so a lane's own tour is checked as well; the result step
     * reports the run so far. The steps themselves: Frost Titans with their AI frozen and stepped a tick at a time as an
     * attack starts and as it ends (vanilla's freeze frame ran GeckoLib's time back there, and a controller that lost its
     * animation left the titan in the model's rest pose), and a 1.x boss (the Magma Titan) attacking while the camera
     * looks away, looked at once the attack is over (its finished attack replayed).
     */
    private static void animCheckShots() {
        STEPS.add(new Step(5, p -> { }, "anim_check_begin", 0, 0, CameraType.FIRST_PERSON));
        for (int i = 0; i < 3; i++) {
            frostSequence("anim_check_start" + i, 2, true, p -> frostForce(p, "slam_triple"), 0, new int[]{1, 2, 3, 4, 5, 6});
        }
        for (int i = 0; i < 2; i++) {
            frostSequence("anim_check_finish" + i, 2, true, p -> frostForce(p, "slam_triple"), 62, new int[]{64, 65, 66, 68, 70});
        }
        step(30, "anim_check_ghost_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
            cmd(p, "tick unfreeze");
            aiStage(p, "grass_block", 6000);
            cmd(p, "summon celestialascent:magma_titan 0 200 10 {Rotation:[180f,0f],PersistenceRequired:1b,IntroDone:1b}");
            cmd(p, "summon armor_stand 0 200 7 {Rotation:[0f,0f],NoGravity:1b}");
            look(p, -4.2, 200, 0, 0, 201.3, 10);
        });
        step(20, "anim_check_ghost_away", 0, 0, CameraType.FIRST_PERSON, p -> look(p, -4.2, 200, 0, -4.2, 201, -20));
        step(45, "anim_check_ghost_attack", 0, 0, CameraType.FIRST_PERSON, p -> { // eruption: 36 ticks, unseen
            var stand = p.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.decoration.ArmorStand.class,
                    p.getBoundingBox().inflate(48)).stream().findFirst().orElse(null);
            for (CelestialBoss b : p.serverLevel().getEntitiesOfClass(CelestialBoss.class, p.getBoundingBox().inflate(48))) {
                if (stand == null) break;
                b.setTarget(stand);
                b.forceAttack("eruption", stand);
            }
        });
        step(10, "anim_check_ghost_over", 0, 0, CameraType.FIRST_PERSON, p -> { // and no next attack
            cmd(p, "kill @e[type=minecraft:armor_stand]");
            for (CelestialBoss b : p.serverLevel().getEntitiesOfClass(CelestialBoss.class, p.getBoundingBox().inflate(48))) b.setTarget(null);
        });
        step(30, "anim_check_ghost_back", 0, 0, CameraType.FIRST_PERSON, p -> look(p, -4.2, 200, 0, 0, 201.3, 10));
        STEPS.add(new Step(5, p -> {
            discardBosses(p);
            client(AnimCheck::end);
        }, "anim_check_result", 0, 0, CameraType.FIRST_PERSON));
    }

    @SubscribeEvent
    public static void animCheckFrame(net.neoforged.neoforge.client.event.RenderFrameEvent.Post e) {
        if (ENABLED && index >= 0) AnimCheck.frame();
    }

    /**
     * The animation check's watch (client thread), every frame of the showcase run, for every living boss near the
     * player that GeckoLib animated since the frame before: its animation time does not go back (client.HeadLookModel's
     * handleAnimations); "main" is not stopped without an animation for two such frames in a row, unless it stands aside
     * for an attack clip (CelestialBoss's self-heal); an attack clip that starts while the boss is not attacking is
     * followed by the attack within 3 ticks (the trigger comes a tick before the synced state; else it is a finished
     * attack replayed); and some controller keys the rotation of at least one of its bones: a boss none of whose bones any
     * animation turned for {@link #REST_TICKS} ticks of its animation time is easing into, or holding, the model's rest
     * pose, whatever the cause. Each failure is logged once as "[AnimCheck] FAIL ...", the result step logs "[AnimCheck] PASS ..." or the
     * count so far.
     */
    private static final class AnimCheck {
        /** Ticks of animation time a boss may go with no bone keyed (a clip's end hands over in a frame or two). */
        private static final double REST_TICKS = 2;
        private static int frames, failures;
        private static final java.util.Map<Integer, Double> time = new java.util.HashMap<>();
        private static final java.util.Map<Integer, Integer> stopped = new java.util.HashMap<>();
        private static final java.util.Map<Integer, Boolean> clip = new java.util.HashMap<>();
        private static final java.util.Map<Integer, Integer> clipWithoutAttack = new java.util.HashMap<>();
        /** Since when (animation time) no bone of the boss has been keyed; NaN once reported, until one is again. */
        private static final java.util.Map<Integer, Double> unkeyedSince = new java.util.HashMap<>();
        /**
         * The client entity last seen under each id (its identity hash): a boss tracked again (out of range and back, or
         * the player back from another dimension) is a new client entity whose GeckoLib clock starts over, not one whose
         * time went back.
         */
        private static final java.util.Map<Integer, Integer> instance = new java.util.HashMap<>();

        static void end() {
            if (failures == 0) com.mojang.logging.LogUtils.getLogger().info("[AnimCheck] PASS: {} frames watched", frames);
            else com.mojang.logging.LogUtils.getLogger().error("[AnimCheck] {} failures in {} frames", failures, frames);
        }

        /** Drops what was watched of the boss under this id (a new client entity took it over). */
        private static void forget(int id) {
            time.remove(id);
            stopped.remove(id);
            clip.remove(id);
            clipWithoutAttack.remove(id);
            unkeyedSince.remove(id);
        }

        private static void fail(CelestialBoss b, String what) {
            failures++;
            com.mojang.logging.LogUtils.getLogger().error("[AnimCheck] FAIL {} #{} at tick {}: {}",
                    BuiltInRegistries.ENTITY_TYPE.getKey(b.getType()), b.getId(), b.tickCount, what);
        }

        static void frame() {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null || mc.player == null) return;
            frames++;
            for (var e : mc.level.entitiesForRendering()) {
                if (!(e instanceof CelestialBoss b) || !b.isAlive() || b.distanceTo(mc.player) > 64) continue;
                Integer was = instance.put(b.getId(), System.identityHashCode(b));
                if (was != null && was != System.identityHashCode(b)) forget(b.getId());
                var manager = b.getAnimatableInstanceCache().getManagerForId(b.getId());
                if (manager.isFirstTick()) continue; // not animated yet
                double t = manager.getLastUpdateTime();
                Double before = time.put(b.getId(), t);
                if (before != null && t < before) fail(b, "GeckoLib's animation time went back from " + before + " to " + t);
                if (before != null && t == before) continue; // not animated since the last frame
                var main = manager.getAnimationControllers().get("main");
                var attack = manager.getAnimationControllers().get("attack");
                if (main == null || attack == null) continue;
                // Rotation only: StageBones sets the stage parts' scale every frame, which keeps GeckoLib from ever closing
                // a scale key of theirs.
                boolean keyed = false;
                for (var snapshot : manager.getBoneSnapshotCollection().values()) keyed |= snapshot.isRotAnimInProgress();
                Double since = keyed ? null : unkeyedSince.get(b.getId());
                if (keyed) unkeyedSince.remove(b.getId());
                else if (since == null) unkeyedSince.put(b.getId(), t);
                else if (!since.isNaN() && t - since >= REST_TICKS) {
                    fail(b, "no animation keys its bones (the rest pose), " + (t - since) + " ticks, \"main\" " + main.getAnimationState()
                            + " " + (main.getCurrentAnimation() == null ? "-" : main.getCurrentAnimation().animation().name()));
                    unkeyedSince.put(b.getId(), Double.NaN);
                }
                boolean standsAside = b.isAttacking() && attack.getTriggeredAnimation() != null;
                boolean noAnimation = !standsAside && main.getCurrentAnimation() == null
                        && main.getAnimationState() == software.bernie.geckolib.animation.AnimationController.State.STOPPED;
                if (noAnimation && stopped.merge(b.getId(), 1, Integer::sum) == 2) fail(b, "\"main\" stopped without an animation");
                if (!noAnimation) stopped.remove(b.getId());
                var trigger = attack.getTriggeredAnimation();
                boolean playing = trigger != null && attack.getCurrentRawAnimation() == trigger;
                if (playing && Boolean.FALSE.equals(clip.get(b.getId())) && !b.isAttacking()) clipWithoutAttack.put(b.getId(), b.tickCount);
                clip.put(b.getId(), playing);
                Integer clipSince = clipWithoutAttack.get(b.getId());
                if (clipSince != null && (b.isAttacking() || !playing)) {
                    clipWithoutAttack.remove(b.getId());
                } else if (clipSince != null && b.tickCount - clipSince > 3) {
                    fail(b, "attack clip " + trigger.getAnimationStages().get(0).animationName() + " plays while it does not attack");
                    clipWithoutAttack.remove(b.getId());
                }
            }
        }
    }

    /** The animation check's summary over every frame watched so far ("[AnimCheck] PASS ..." or the failures). */
    static void animCheckEnd() {
        AnimCheck.end();
    }

    /** Kills {@link #forgetKill} took from the player, until {@link #restoreKills} gives them back. */
    private static final java.util.Set<net.minecraft.resources.ResourceLocation> FORGOTTEN = new java.util.LinkedHashSet<>();

    /**
     * Forgets that this player defeated that boss, so its next intro is the full one with the title card; a step after
     * the intro shots gives the kill back ({@link #restoreKills}).
     */
    private static void forgetKill(ServerPlayer p, String boss) {
        net.minecraft.resources.ResourceLocation id = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, boss);
        List<net.minecraft.resources.ResourceLocation> kills = new ArrayList<>(Progress.get(p).kills());
        if (!kills.remove(id)) return;
        FORGOTTEN.add(id);
        setKills(p, kills);
    }

    /** Gives back the kills {@link #forgetKill} took (nothing if none): the world's player is as it was. */
    private static void restoreKills(ServerPlayer p) {
        if (FORGOTTEN.isEmpty()) return;
        List<net.minecraft.resources.ResourceLocation> kills = new ArrayList<>(Progress.get(p).kills());
        for (var id : FORGOTTEN) if (!kills.contains(id)) kills.add(id);
        FORGOTTEN.clear();
        setKills(p, kills);
    }

    private static void setKills(ServerPlayer p, List<net.minecraft.resources.ResourceLocation> kills) {
        p.setData(Progress.TYPE, new Progress(kills));
        Constellations.apply(p);
        Progress.sync(p);
    }

    /**
     * The intro: the showcase world's player has defeated every boss, which would make it the 40-tick veterans' intro
     * without a card, so the player's Frost Titan kill is forgotten first. The HUD shot comes 46 ticks in: the titan has
     * burst out of its shell and risen, the card is fully in. Then the animation, frozen ({@code /tick freeze}) a few
     * ticks after the summon: the intro starts on the titan's first tick.
     */
    private static void frostIntroShots() {
        for (String sfx : new String[]{"", "_de"}) {
            step(40, "hud_boss2_frost_titan_intro" + sfx + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
                cmd(p, "tick unfreeze");
                aiStage(p, "grass_block", 6000);
                cmd(p, "kill @e[type=celestialascent:warning_zone]");
                forgetKill(p, "frost_titan");
                if (sfx.equals("_de")) client(() -> {
                    if (languageBefore == null) languageBefore = Minecraft.getInstance().options.languageCode;
                    language("de_de");
                });
                look(p, 0, 204.5, -2, 0, 199.6, 10);
            });
            step(56, "hud_boss2_frost_titan_intro" + sfx, 0, 0, CameraType.FIRST_PERSON, p -> {
                cmd(p, "summon celestialascent:frost_titan " + FT_X + " " + FT_Y + " " + FT_Z + " {Rotation:[180f,0f],PersistenceRequired:1b}");
                look(p, 0, 204.5, -2, 0, 199.6, 10);
            });
        }
        STEPS.add(new Step(10, p -> client(() -> {
            if (languageBefore != null) language(languageBefore);
            languageBefore = null;
        }), null, 0, 0, CameraType.FIRST_PERSON));
        for (int t : new int[]{4, 12, 16, 20, 28, 40, 60, 100}) {
            step(20, "boss2_frost_titan_intro_t" + t + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
                cmd(p, "tick unfreeze");
                aiStage(p, "grass_block", 6000);
                forgetKill(p, "frost_titan");
                frostClose(p);
            });
            step(t + FROZEN_MARGIN, "boss2_frost_titan_intro_t" + t, 0, 0, CameraType.FIRST_PERSON, p -> {
                cmd(p, "summon celestialascent:frost_titan " + FT_X + " " + FT_Y + " " + FT_Z + " {Rotation:[180f,0f],PersistenceRequired:1b}");
                cmd(p, "tick freeze");
                var titan = frostTitan(p);
                // The intro starts on the titan's first tick; its clip tick t shows sceneTickOf(INTRO, t) ticks later.
                if (titan != null) cmd(p, "tick step " + (1 + titan.sceneTickOf(com.celestialascent.boss.BossScene.INTRO, t)));
            });
        }
        STEPS.add(new Step(5, Showcase::restoreKills, null, 0, 0, CameraType.FIRST_PERSON)); // the kill back
    }

    /**
     * One attack frame: a fresh stage (grass), the titan in {@code phase} and its target, then the attack forced and the
     * game frozen {@code frame} ticks after its impact (2 before: the zones nearly full). Shatter first gets frost to burst:
     * glacier walls and a stage-3 spike line.
     */
    private static void frostAttackShot(String id, int phase, String target, int frame, boolean close) {
        String shot = "boss2_frost_titan_" + id + (close ? (frame == 0 ? "_impact" : "_pose_t" + frame) : frame < 0 ? "" : "_t" + frame);
        boolean shatter = id.equals("shatter");
        step(shatter ? 30 : 40, shot + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
            cmd(p, "tick unfreeze");
            aiStage(p, "grass_block", 6000);
            cmd(p, "kill @e[type=celestialascent:warning_zone]");
            cmd(p, "kill @e[type=minecraft:pig]");
            cmd(p, "summon celestialascent:frost_titan " + FT_X + " " + FT_Y + " " + FT_Z
                    + " {Rotation:[180f,0f],PersistenceRequired:1b,IntroDone:1b,Phase:" + phase + "}");
            switch (target) {
                case "pig" -> cmd(p, "summon pig 0 200 1 {NoAI:1b,PersistenceRequired:1b}");
                // A pig that cannot walk but has physics (a NoAI pig ignores the throw's velocity).
                case "pig_live" -> cmd(p, "summon pig 0 200 1 {PersistenceRequired:1b,attributes:[{id:\"minecraft:generic.movement_speed\",base:0.0d}]}");
                case "flier" -> cmd(p, "summon armor_stand -3 207 3 {NoGravity:1b,ShowArms:1b,Rotation:[150f,0f],"
                        + "ArmorItems:[{id:\"minecraft:iron_boots\",count:1},{id:\"minecraft:iron_leggings\",count:1},"
                        + "{id:\"minecraft:elytra\",count:1},{id:\"minecraft:iron_helmet\",count:1}]}");
                case "stand_far" -> cmd(p, "summon armor_stand 0 200 0 {Rotation:[0f,0f]}");
                default -> cmd(p, "summon armor_stand 0 200 4 {Rotation:[0f,0f]}");
            }
            boolean high = id.equals("glacier_wall") || shatter || id.equals("blizzard") || id.equals("avalanche") || id.equals("absolute_zero");
            boolean walls = id.equals("glacier_wall") || shatter; // glacier walls would stand between the eye and the titan
            // The grasp skates to z 3.5 and turns from north through east to south: the grab in profile from the west, the
            // hold from the east (it faces there by then), the throw (south) from the south-east.
            if (close && id.equals("frozen_grasp")) {
                if (frame == 0) look(p, -8, 202.3, 3.5, 0, 201.5, 3.5);
                else if (frame < 15) look(p, 7, 203.5, 6, 0, 201.5, 3.5);
                else look(p, 5.5, 203.5, 11, 0, 201.5, 4);
            }
            else if (close && frame == 0 && shatter) look(p, -7, 206, 1, 0, 201.5, 10); // over its walls, onto its crush
            else if (close && frame == 0 && !walls) frostEye(p);
            else if (close) frostClose(p); // over the walls, or (later frames) over the spikes the impact raised
            else if (id.equals("icicle_volley")) look(p, -12, 205, 0, -1, 203, 6);
            else if (high) look(p, -15, 216, -7, 0, 200, 8);
            else look(p, -11, 207, -1, 0, 200, 6);
        });
        if (shatter) {
            step(48, shot + "_setup_walls", 0, 0, CameraType.FIRST_PERSON, p -> frostForce(p, "glacier_wall"));
            step(56, shot + "_setup_spikes", 0, 0, CameraType.FIRST_PERSON, p -> frostForce(p, "ice_spikes"));
        }
        step(Math.max(25, FT_LATEST_IMPACT + 1 + frame + 10), shot, 0, 0, CameraType.FIRST_PERSON, p -> {
            CelestialBoss titan = frostForce(p, id);
            if (titan == null) return;
            cmd(p, "tick freeze");
            cmd(p, "tick step " + (titan.attack(id).impactTick() + 1 + frame));
        });
    }

    /**
     * The Frost Titan's real effects (Bosses 2.0 stage c, Fx 2.0), shot where players meet them: the blizzard as a wall of
     * snow from outside (by day and by night), from inside (the whiteout), and from above; the frost breath's jet of ice
     * from the side and from in front; the ice spikes' crystals racing out; the glacier walls' crystal ice up close; the
     * avalanche landing; absolute zero's diamond dust and the crystals closing in on a still zone, the frozen encased;
     * shatter bursting the frost into shards; the slam's frost and shards; the triple slam's rings of crystals; the volley's
     * frost trails; the grasp's shards. Every step is named boss2_frost_titan_fx_*, so
     * -PshowcaseOnly="boss2_frost_titan_fx.*" runs exactly these (the scenes: the tour's own scene shots).
     */
    private static void frostFxShots() {
        frostFxShot("blizzard_outside_t20", "blizzard", 1, "pig", 20, 6000, p -> look(p, -4, 200, -26, 0, 205, FT_Z));
        frostFxShot("blizzard_outside_night_t20", "blizzard", 1, "pig", 20, 18000, p -> look(p, -4, 200, -26, 0, 205, FT_Z));
        frostFxShot("blizzard_inside_t24", "blizzard", 1, "pig", 24, 6000, p -> look(p, -3, 200, 3, 0, 201.5, FT_Z));
        frostFxShot("blizzard_high_t30", "blizzard", 1, "pig", 30, 6000, p -> look(p, -18, 218, -12, 0, 200, FT_Z));
        frostFxShot("blizzard_windup_m6", "blizzard", 1, "pig", -6, 6000, p -> look(p, -4, 200, -24, 0, 205, FT_Z));
        frostFxShot("frost_breath_side_t10", "frost_breath", 0, "stand", 10, 6000, p -> look(p, -10, 202, 6, 0, 201, 6));
        frostFxShot("frost_breath_eye_t14", "frost_breath", 0, "stand", 14, 6000, p -> look(p, 2.5, 200, -2, 0, 202.5, FT_Z));
        frostFxShot("frost_breath_lead_m3", "frost_breath", 0, "stand", -3, 6000, p -> look(p, -10, 202, 6, 0, 201, 6));
        for (int f : new int[]{4, 12, 22}) {
            frostFxShot("ice_spikes_t" + f, "ice_spikes", 0, "stand_far", f, 6000, p -> look(p, -9, 204, -4, 0, 200.5, 4));
        }
        frostFxShot("ice_spikes_eye_t14", "ice_spikes", 2, "stand_far", 14, 6000, p -> look(p, 1.5, 200, -6, 0, 201.5, FT_Z));
        frostFxShot("glacier_wall_t8", "glacier_wall", 1, "stand_far", 8, 6000, p -> look(p, -15, 214, -7, 0, 200, 8));
        frostFxShot("glacier_wall_close_t12", "glacier_wall", 1, "stand_far", 12, 6000, p -> look(p, -6, 201, -1, 0, 201.5, 6));
        frostFxShot("avalanche_t1", "avalanche", 1, "stand_far", 1, 6000, p -> look(p, -12, 206, -6, 0, 200, 2));
        frostFxShot("avalanche_t8", "avalanche", 1, "stand_far", 8, 6000, p -> look(p, -12, 206, -6, 0, 200, 2));
        for (int f : new int[]{-8, 2, 24}) {
            frostFxShot("absolute_zero_" + (f < 0 ? "m" + (-f) : "t" + f), "absolute_zero", 2, "stand", f, 6000,
                    p -> look(p, -12, 205, -6, 0, 200.5, 6));
        }
        frostFxShot("absolute_zero_eye_t10", "absolute_zero", 2, "stand", 10, 6000, p -> look(p, -3, 200, -3, 0, 202, FT_Z));
        frostFxShot("slam_t2", "slam", 0, "stand", 2, 6000, p -> look(p, -8, 203, 0, 0, 200.5, FT_Z));
        frostFxShot("slam_triple_t14", "slam_triple", 2, "stand", 14, 6000, p -> look(p, -11, 208, -2, 0, 200, FT_Z));
        frostFxShot("slam_triple_t28", "slam_triple", 2, "stand", 28, 6000, p -> look(p, -11, 208, -2, 0, 200, FT_Z));
        frostFxShot("icicle_volley_t3", "icicle_volley", 0, "flier", 3, 6000, p -> look(p, -12, 205, 0, -1, 203, 6));
        frostFxShot("frozen_grasp_t2", "frozen_grasp", 0, "pig_live", 2, 6000, p -> look(p, -8, 202.3, 3.5, 0, 201.5, 3.5));
        // the stage-3 change's ring of frost and the crystals at the frost's edge, still standing once the scene is over
        frostFxSetup("boss2_frost_titan_fx_stage3_after", 1, "none", 6000, p -> look(p, -9, 205, -4, 0, 200.5, FT_Z));
        step(CelestialBoss.TRANSITION_TICKS + 18, "boss2_frost_titan_fx_stage3_after", 0, 0,
                "data merge entity @e[type=celestialascent:frost_titan,limit=1] {Health:110f}");
        // its ambient accent: ice shards breaking off its crown, close up
        step(40, "boss2_frost_titan_fx_accent_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
            cmd(p, "tick unfreeze");
            aiStage(p, "grass_block", 6000);
            cmd(p, "summon celestialascent:frost_titan " + FT_X + " " + FT_Y + " " + FT_Z
                    + " {Rotation:[180f,0f],PersistenceRequired:1b,IntroDone:1b,Phase:0}");
            look(p, -2.5, 201, FT_Z - 5, 0, 203, FT_Z);
        });
        // its accent starts every ACCENT_EVERY ticks of its life: freeze 8 ticks into the next one, twice (another place)
        step(45, "boss2_frost_titan_fx_accent", 0, 0, CameraType.FIRST_PERSON,
                p -> freezeOnAccent(p, com.celestialascent.titans.FrostTitan.class, com.celestialascent.titans.FrostTitan.ACCENT_EVERY, 8));
        step(20, "boss2_frost_titan_fx_accent_2_setup", 0, 0, CameraType.FIRST_PERSON, p -> cmd(p, "tick unfreeze"));
        step(45, "boss2_frost_titan_fx_accent_2", 0, 0, CameraType.FIRST_PERSON,
                p -> freezeOnAccent(p, com.celestialascent.titans.FrostTitan.class, com.celestialascent.titans.FrostTitan.ACCENT_EVERY, 8));
        // shatter: walls and a stage-3 spike line first, then the burst
        for (int f : new int[]{-2, 1, 6}) {
            String shot = "boss2_frost_titan_fx_shatter_" + (f < 0 ? "m" + (-f) : "t" + f);
            frostFxSetup(shot, 2, "stand_far", 6000, p -> look(p, -14, 210, -6, 0, 200, 6));
            step(48, shot + "_setup_walls", 0, 0, CameraType.FIRST_PERSON, p -> frostForce(p, "glacier_wall"));
            step(56, shot + "_setup_spikes", 0, 0, CameraType.FIRST_PERSON, p -> frostForce(p, "ice_spikes"));
            step(Math.max(25, FT_LATEST_IMPACT + 1 + f + 10), shot, 0, 0, CameraType.FIRST_PERSON, p -> {
                CelestialBoss titan = frostForce(p, "shatter");
                if (titan == null) return;
                cmd(p, "tick freeze");
                cmd(p, "tick step " + (titan.attack("shatter").impactTick() + 1 + f));
            });
        }
    }

    /** The setup step of a Frost Titan effect shot: a fresh grass stage, the titan in {@code phase}, its target, the camera. */
    private static void frostFxSetup(String shot, int phase, String target, int time, Consumer<ServerPlayer> camera) {
        step(40, shot + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
            cmd(p, "tick unfreeze");
            aiStage(p, "grass_block", time);
            cmd(p, "kill @e[type=celestialascent:warning_zone]");
            cmd(p, "kill @e[type=minecraft:pig]");
            cmd(p, "summon celestialascent:frost_titan " + FT_X + " " + FT_Y + " " + FT_Z
                    + " {Rotation:[180f,0f],PersistenceRequired:1b,IntroDone:1b,Phase:" + phase + "}");
            switch (target) {
                case "pig" -> cmd(p, "summon pig 0 200 1 {NoAI:1b,PersistenceRequired:1b}");
                case "pig_live" -> cmd(p, "summon pig 0 200 1 {PersistenceRequired:1b,attributes:[{id:\"minecraft:generic.movement_speed\",base:0.0d}]}");
                case "flier" -> cmd(p, "summon armor_stand -3 207 3 {NoGravity:1b,ShowArms:1b,Rotation:[150f,0f],"
                        + "ArmorItems:[{id:\"minecraft:iron_boots\",count:1},{id:\"minecraft:iron_leggings\",count:1},"
                        + "{id:\"minecraft:elytra\",count:1},{id:\"minecraft:iron_helmet\",count:1}]}");
                case "stand_far" -> cmd(p, "summon armor_stand 0 200 0 {Rotation:[0f,0f]}");
                case "none" -> { }
                default -> cmd(p, "summon armor_stand 0 200 4 {Rotation:[0f,0f]}");
            }
            camera.accept(p);
        });
    }

    /** One frozen effect shot of the Frost Titan: {@link #frostFxSetup}, then the attack forced and frozen {@code frame} ticks after its impact. */
    private static void frostFxShot(String name, String id, int phase, String target, int frame, int time, Consumer<ServerPlayer> camera) {
        String shot = "boss2_frost_titan_fx_" + name;
        frostFxSetup(shot, phase, target, time, camera);
        step(Math.max(25, FT_LATEST_IMPACT + 1 + frame + 10), shot, 0, 0, CameraType.FIRST_PERSON, p -> {
            CelestialBoss titan = frostForce(p, id);
            if (titan == null) return;
            cmd(p, "tick freeze");
            cmd(p, "tick step " + (titan.attack(id).impactTick() + 1 + frame));
        });
    }

    /** Forces one of the Frost Titan's attacks on its target (the stand, pig or flier around it); the titan, or null. */
    /**
     * Freezes the world {@code age} ticks into the titan's next ambient accent (a titan with AI starts one every
     * {@code every} ticks of its life, outside scenes: FrostTitan#crownAccent, TideTitan#dripAccent), so the shot
     * catches it.
     */
    private static void freezeOnAccent(ServerPlayer p, Class<? extends CelestialBoss> type, int every, int age) {
        CelestialBoss titan = p.serverLevel().getEntitiesOfClass(type, p.getBoundingBox().inflate(48)).stream().findFirst().orElse(null);
        if (titan == null) return;
        cmd(p, "tick freeze");
        cmd(p, "tick step " + ((every - titan.tickCount % every) % every + age));
    }

    static CelestialBoss frostForce(ServerPlayer p, String id) {
        var level = p.serverLevel();
        CelestialBoss titan = level.getEntitiesOfClass(com.celestialascent.titans.FrostTitan.class, p.getBoundingBox().inflate(48))
                .stream().findFirst().orElse(null);
        net.minecraft.world.entity.LivingEntity target = level.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class,
                p.getBoundingBox().inflate(48), e -> e instanceof net.minecraft.world.entity.decoration.ArmorStand
                        || e instanceof net.minecraft.world.entity.animal.Pig).stream().findFirst().orElse(null);
        if (titan == null || target == null) return null;
        titan.setTarget(target);
        titan.forceAttack(id, target);
        return titan;
    }

    /** A Frost Titan for the scene shots: stage {@code phase}, no intro, facing the camera at eye height in front. */
    private static void frostSceneSetup(ServerPlayer p, int phase, boolean ai) {
        frostSceneSetup(p, phase, ai, false);
    }

    /** {@link #frostSceneSetup(ServerPlayer, int, boolean)}, seen from a player's eye height with {@code eye} (no card). */
    private static void frostSceneSetup(ServerPlayer p, int phase, boolean ai, boolean eye) {
        cmd(p, "tick unfreeze");
        aiStage(p, "grass_block", 6000);
        cmd(p, "kill @e[type=celestialascent:warning_zone]");
        cmd(p, "summon celestialascent:frost_titan " + FT_X + " " + FT_Y + " " + FT_Z + " {Rotation:[180f,0f],PersistenceRequired:1b,IntroDone:1b,Phase:"
                + phase + (ai ? "" : ",NoAI:1b") + "}");
        if (eye) frostEye(p);
        else frostClose(p);
    }

    /**
     * The scenes and states, frozen at their moments, in clip ticks (frozen on the scene tick that shows them,
     * {@link CelestialBoss#sceneTickOf}): each stage change
     * (stage 2 at 10, 18 and 56: doubled over as the crown grows, the roar, settling; stage 3 at 8, 14 and 26: slammed
     * forward by the erupting spikes, rearing up, the crouched roar; earlier frames are hidden by the stage change's
     * burst), the stagger (rocked, slumped, heaving, rising) and the death
     * (death_1 on its knee, death_2 the armour cracking apart, death_3 the shatter). The health change or hit takes effect
     * on the titan's next tick, hence one tick more of /tick step.
     */
    private static void frostSceneShots() {
        // The camera is a spectator here: the stage change's shockwave pushes every other player back.
        int[][] stages = {{1, 10}, {1, 18}, {1, 56}, {2, 8}, {2, 14}, {2, 26}};
        for (int[] st : stages) {
            int to = st[0], t = st[1];
            String shot = "boss2_frost_titan_phase" + (to + 1) + "_t" + t;
            step(30, shot + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
                frostSceneSetup(p, to - 1, true);
                cmd(p, "gamemode spectator");
            });
            step(t + FROZEN_MARGIN, shot, 0, 0, CameraType.FIRST_PERSON, p -> {
                cmd(p, "data merge entity @e[type=celestialascent:frost_titan,limit=1] {Health:" + (to == 1 ? 240 : 110) + "f}");
                cmd(p, "tick freeze");
                var titan = frostTitan(p);
                if (titan != null) cmd(p, "tick step " + (1 + titan.sceneTickOf(com.celestialascent.boss.BossScene.TRANSITION, t)));
            });
        }
        step(5, null, 0, 0, "gamemode creative");
        for (int t : new int[]{4, 12, 26, 42}) {
            String shot = "boss2_frost_titan_stagger" + (t == 12 ? "" : "_t" + t);
            step(30, shot + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> frostSceneSetup(p, 0, true, true));
            step(t + FROZEN_MARGIN, shot, 0, 0, CameraType.FIRST_PERSON, p -> {
                int lag = 0;
                for (CelestialBoss b : p.serverLevel().getEntitiesOfClass(CelestialBoss.class, p.getBoundingBox().inflate(32))) {
                    b.hurt(b.damageSources().indirectMagic(p, p), (float) (0.07 * b.effectiveMaxHealth())); // past its armor
                    b.addPoise(CelestialBoss.POISE_SHARE);
                    lag = b.clipLag();
                }
                cmd(p, "tick freeze");
                cmd(p, "tick step " + (t + 1 + lag));
            });
        }
        frostDeathShots("");
        // The plain death (fights.cinematicScenes off: 80 ticks): the same clip ticks, played faster to fit (sceneSpeed),
        // the shatter (clip tick 100) well before the titan is removed. The config is put back right after.
        STEPS.add(new Step(5, p -> {
            if (scenesBefore == null) scenesBefore = com.celestialascent.core.ModConfig.CINEMATIC_SCENES.get();
            com.celestialascent.core.ModConfig.CINEMATIC_SCENES.set(false);
        }, null, 0, 0, CameraType.FIRST_PERSON));
        frostDeathShots("_plain");
        STEPS.add(new Step(5, p -> {
            cmd(p, "tick unfreeze");
            if (scenesBefore != null) com.celestialascent.core.ModConfig.CINEMATIC_SCENES.set(scenesBefore);
            scenesBefore = null;
        }, null, 0, 0, CameraType.FIRST_PERSON));
    }

    /** The cinematic-scenes setting before the plain death's shots turned it off, until they put it back. */
    private static Boolean scenesBefore;

    /**
     * The death at clip ticks 28 (on its knee), 56 (the armour cracking apart) and 100 (the shatter), each frozen on the
     * DEATH tick that shows it ({@link CelestialBoss#sceneTickOf}: the lag behind the scene, and in the plain 80-tick
     * death the faster clip): {@code suffix} "" with cinematic scenes, "_plain" without.
     */
    private static void frostDeathShots(String suffix) {
        String[] deaths = {"death_1", "death_2", "death_3"};
        int[] at = {28, 56, 100};
        for (int k = 0; k < 3; k++) {
            int t = at[k];
            String shot = "boss2_frost_titan_" + deaths[k] + suffix;
            step(30, shot + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> frostSceneSetup(p, 0, true));
            step(t + FROZEN_MARGIN, shot, 0, 0, CameraType.FIRST_PERSON, p -> {
                var titan = frostTitan(p);
                cmd(p, "kill @e[type=celestialascent:frost_titan]");
                cmd(p, "tick freeze");
                if (titan != null) cmd(p, "tick step " + titan.sceneTickOf(com.celestialascent.boss.BossScene.DEATH, t));
            });
        }
    }

    /**
     * The blends, frame by frame, where a pop would show, each sequence one titan frozen and stepped a tick at a time
     * (consecutive frames of the same animation, from where a fighter stands): a stage-3 attack starting from the crouched
     * idle_p3 (slam_triple starts and ends on idle_p3's base pose) at 0 (still idle) to 6 ticks after it is forced; its
     * end back into the idle from its last tick to 6 after; and the head as a stagger starts, the head turned to the camera
     * (the look fades out over 5 ticks while the stagger clip takes the head over), 0 to 7 ticks.
     */
    private static void frostBlendShots() {
        frostSequence("boss2_frost_titan_blend_start", 2, true, p -> frostForce(p, "slam_triple"), 0, new int[]{1, 2, 3, 4, 5, 6});
        frostSequence("boss2_frost_titan_blend_end", 2, true, p -> frostForce(p, "slam_triple"), 62, new int[]{64, 65, 66, 68, 70});
        frostSequence("boss2_frost_titan_blend_stagger", 0, false, p -> {
            for (CelestialBoss b : p.serverLevel().getEntitiesOfClass(CelestialBoss.class, p.getBoundingBox().inflate(32))) {
                b.hurt(b.damageSources().indirectMagic(p, p), (float) (0.07 * b.effectiveMaxHealth())); // past its armor
                b.addPoise(CelestialBoss.POISE_SHARE);
            }
        }, 0, new int[]{1, 2, 3, 4, 5, 7});
    }

    /**
     * One titan (stage {@code phase}, with its AI, the camera where a fighter stands; with {@code stand} an armour stand to
     * aim at) frozen idle ({@code <name>_t0}), then {@code start} and the game stepped to each of {@code frames} (ticks
     * after the start), a shot at each: {@code <name>_t<k>}. With {@code skip} > 0 the first frame comes after that many
     * ticks without a shot (the end of a long attack).
     */
    private static void frostSequence(String name, int phase, boolean stand, Consumer<ServerPlayer> start, int skip, int[] frames) {
        step(40, name + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
            frostSceneSetup(p, phase, true, true);
            if (stand) cmd(p, "summon armor_stand 0 200 4 {Rotation:[0f,0f]}");
        });
        step(10, skip > 0 ? null : name + "_t0", 0, 0, CameraType.FIRST_PERSON, p -> cmd(p, "tick freeze"));
        int[] at = {0};
        for (int k : frames) {
            int from = at[0];
            at[0] = k;
            step(10 + (from == 0 ? skip : 0), name + "_t" + k, 0, 0, CameraType.FIRST_PERSON, p -> {
                if (from == 0) start.accept(p);
                cmd(p, "tick step " + (k - from));
            });
        }
        STEPS.add(new Step(5, p -> cmd(p, "tick unfreeze"), null, 0, 0, CameraType.FIRST_PERSON));
    }

    /**
     * The base loops: the three stand loops side by side (stage 1, 2, 3 from left to right), each stage's alone, and
     * each stage's walk across the view (it has AI and walks to a point; the creative player is no target). The volley
     * from the side (anti-air: icicles in flight to the flier) and the minion beside its titan.
     */
    private static void frostLoopShots() {
        step(50, "boss2_frost_titan_idles", 0, 4, CameraType.FIRST_PERSON, p -> {
            cmd(p, "tick unfreeze");
            aiStage(p, "grass_block", 6000);
            for (int k = 0; k < 3; k++) {
                cmd(p, "summon celestialascent:frost_titan " + ((k - 1) * 6) + " 200 8 {NoAI:1b,Rotation:[180f,0f],PersistenceRequired:1b,IntroDone:1b,Phase:" + k + "}");
            }
            cmd(p, "tp @s 0 202.5 -8 0 4");
        });
        for (int k = 0; k < 3; k++) {
            int phase = k;
            step(40, "boss2_frost_titan_idle_p" + (k + 1), 0, 0, CameraType.FIRST_PERSON, p -> frostSceneSetup(p, phase, false, true));
        }
        for (int k = 0; k < 3; k++) {
            int phase = k;
            String shot = "boss2_frost_titan_walk_p" + (k + 1);
            step(10, shot + "_setup", 0, 6, CameraType.FIRST_PERSON, p -> {
                cmd(p, "tick unfreeze");
                aiStage(p, "grass_block", 6000);
                cmd(p, "summon celestialascent:frost_titan -12 200 8 {Rotation:[-90f,0f],PersistenceRequired:1b,IntroDone:1b,Phase:" + phase + "}");
                look(p, -3.5, 202, 1, -7.5, 201.8, 8);
            });
            step(36, shot, 0, 6, CameraType.FIRST_PERSON, p -> {
                for (CelestialBoss b : p.serverLevel().getEntitiesOfClass(CelestialBoss.class, p.getBoundingBox().inflate(48))) {
                    b.getNavigation().moveTo(16, 200, 8, 1.0);
                }
            });
            step(6, shot + "_2", 0, 6, CameraType.FIRST_PERSON, p -> {});
        }
        // Anti-air: the volley 3 ticks after its fling, from the side, the flier 7 blocks up.
        step(40, "boss2_frost_titan_antiair_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
            cmd(p, "tick unfreeze");
            aiStage(p, "grass_block", 6000);
            cmd(p, "summon celestialascent:frost_titan " + FT_X + " " + FT_Y + " " + FT_Z + " {Rotation:[180f,0f],PersistenceRequired:1b,IntroDone:1b}");
            cmd(p, "summon armor_stand 0 207 3 {NoGravity:1b,ShowArms:1b,Rotation:[180f,0f],"
                    + "ArmorItems:[{id:\"minecraft:iron_boots\",count:1},{id:\"minecraft:iron_leggings\",count:1},"
                    + "{id:\"minecraft:elytra\",count:1},{id:\"minecraft:iron_helmet\",count:1}]}");
            look(p, -9.5, 203, 5.5, 0, 204.2, 6.5);
        });
        step(26, "boss2_frost_titan_antiair", 0, 0, CameraType.FIRST_PERSON, p -> {
            CelestialBoss titan = frostForce(p, "icicle_volley");
            if (titan == null) return;
            cmd(p, "tick freeze");
            cmd(p, "tick step " + (titan.attack("icicle_volley").impactTick() + 1 + 3));
        });
        step(60, "boss2_frost_titan_minion", 0, 6, CameraType.FIRST_PERSON, p -> {
            cmd(p, "tick unfreeze");
            aiStage(p, "grass_block", 6000);
            CelestialBoss titan = showTitan(p, 0.5, 200, 10.5, 180);
            showShardling(p, titan, -3.0, 200, 6.0, 200, false);
            showShardling(p, titan, 3.6, 200, 5.6, 158, false);
            cmd(p, "tp @s 0.5 202 -4 0 6");
        });
    }

    /** Puts the camera at (x, y, z), looking at (tx, ty, tz). */
    private static void look(ServerPlayer p, double x, double y, double z, double tx, double ty, double tz) {
        double dx = tx - x, dy = ty - y, dz = tz - z;
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
        cmd(p, "tp @s " + x + " " + y + " " + z + " " + yaw + " " + pitch);
    }

    /**
     * Puts the camera player in the Fallen Stars (the Stars bosses' own dimension: its sky, its fixed night) or back in
     * the overworld, before a Stars effect shot's stage is built where the player is; entering, the dimension's own
     * islands round the stage and its cameras are taken away (the showcase world is a copy).
     */
    static void fxWorld(ServerPlayer p, boolean fallen) {
        if ((p.level().dimension() == com.celestialascent.core.Travel.FALLEN_STARS) == fallen) return;
        // The bosses and stands of the world it leaves go first: none waits there to turn up in a later shot, nor is sent
        // to the client again under its old id once the camera comes back (the animation check would see its clock go back).
        discardBosses(p);
        cmd(p, "kill @e[type=minecraft:armor_stand,distance=..48]");
        cmd(p, "execute in " + (fallen ? "celestialascent:fallen_stars" : "minecraft:overworld") + " run tp @s 0 206 -12");
        if (!fallen) return;
        cmd(p, "fill -30 213 -22 0 226 26 minecraft:air");
        cmd(p, "fill 1 213 -22 30 226 26 minecraft:air");
        cmd(p, "fill -30 199 -22 30 212 -13 minecraft:air");
    }

    /**
     * The arena: grass with two stone patches (one within 8 blocks of the titan, one between 8 and 16), seen from above
     * before, frozen at stage 2 (snow on the grass, packed ice on the stone within 8), at stage 3 (within 16), during the
     * fight (stage 3 frozen and glacier walls standing), and after the death scene (it must match "before"); then a stage
     * change from in front at eye height, about 1 s in (the frost has reached its edge, where its small spikes stand, well
     * clear of the titan).
     */
    private static void frostArenaShots() {
        String titan = "summon celestialascent:frost_titan " + FT_X + " " + FT_Y + " " + FT_Z + " {Rotation:[180f,0f],PersistenceRequired:1b,IntroDone:1b}";
        step(40, "boss2_frost_titan_arena_before", 0, 0, CameraType.FIRST_PERSON, p -> {
            cmd(p, "tick unfreeze");
            aiStage(p, "grass_block", 6000);
            cmd(p, "kill @e[type=celestialascent:warning_zone]");
            cmd(p, "fill -6 199 4 -2 199 8 minecraft:stone");
            cmd(p, "fill 4 199 18 9 199 22 minecraft:stone");
            cmd(p, titan);
            look(p, -20, 222, -12, 0, 199, 10);
        });
        step(40, "boss2_frost_titan_arena_phase2", 0, 0, "data merge entity @e[type=celestialascent:frost_titan,limit=1] {Health:240f}");
        step(80, "boss2_frost_titan_arena_phase3", 0, 0, "data merge entity @e[type=celestialascent:frost_titan,limit=1] {Health:110f}");
        // During: glacier walls across the frozen arena (a stand to aim at, taken away again before the end).
        step(40, "boss2_frost_titan_arena_during", 0, 0, CameraType.FIRST_PERSON, p -> {
            cmd(p, "summon armor_stand 0 200 -2 {Rotation:[0f,0f]}");
            frostForce(p, "glacier_wall");
        });
        step(165, "boss2_frost_titan_arena_after", 0, 0, CameraType.FIRST_PERSON, p -> {
            cmd(p, "kill @e[type=minecraft:armor_stand]");
            cmd(p, "kill @e[type=celestialascent:frost_titan]");
        });
        step(30, "boss2_frost_titan_stage_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
            aiStage(p, "grass_block", 6000);
            cmd(p, "kill @e[type=celestialascent:warning_zone]");
            cmd(p, titan);
            look(p, 0, 202, -5, 0, 202, 10);
        });
        step(22, "boss2_frost_titan_stage2", 0, 0, "data merge entity @e[type=celestialascent:frost_titan,limit=1] {Health:240f}");
        step(80, "boss2_frost_titan_stage2_end", 0, 0, CameraType.FIRST_PERSON, p -> {});
        step(22, "boss2_frost_titan_stage3", 0, 0, "data merge entity @e[type=celestialascent:frost_titan,limit=1] {Health:110f}");
    }

    // ------------------------------------------------------------------ the Tide Titan (Titans lane)

    /** Where the Tide Titan stands in its shots, facing north (-z); its target stands north of it. */
    private static final double TT_X = 0, TT_Y = 200, TT_Z = 12;
    /** The floor of its shots: sand-coloured, so the blue zones, the water and the reef wall read on it. */
    private static final String TT_FLOOR = "smooth_sandstone";
    /** The latest impact tick of a Tide Titan attack, so a frozen shot waits long enough for its /tick step. */
    private static final int TT_LATEST_IMPACT = 16;

    /**
     * The Tide Titan's full tour (Bosses 2.0, its own animations):
     * <ul>
     *   <li>the intro with its letterbox and title card, in English and German ({@code hud_boss2_tide_titan_intro}),
     *       then the intro frozen at its moments (crouched in the whirl of water, the surge, rising, the roar, the slam);</li>
     *   <li>every attack frozen two ticks before its impact (the zones nearly full), on its impact tick ({@code _impact},
     *       from a player's eye height), named poses ({@code _pose_t<k>}) and moments after it where the attack goes on;</li>
     *   <li>both stage changes at their moments (the tide surging on the trident's strike), the stagger, the death early,
     *       mid and late (dissolving) with cinematic scenes and without, the blends around an attack start, its end and
     *       a stagger start;</li>
     *   <li>the stand and walk loops of each stage, the anti-air volley from the side, the minion beside its titan;</li>
     *   <li>the tide beside what it must not wet, the arena before, at each stage, during the fight and after (it must
     *       match before), and the Brine Crawler.</li>
     * </ul>
     * Every step is named boss2_tide_titan_*, hud_boss2_tide_titan_* or boss2_minion_brine_crawler*, so
     * -PshowcaseOnly="(hud_)?boss2_(tide_titan|minion_brine_crawler).*" runs exactly these.
     */
    private static void tideShots() {
        tideIntroShots();
        // {attack, phase, target, wide frames (ticks after the impact; -2: the zones nearly full), close frames}
        Object[][] attacks = {
                {"trident_throw", 0, "stand", new int[]{-2, 4}, new int[]{-4, 0}},
                {"tidal_wave", 0, "stand_far", new int[]{-2, 6}, new int[]{-4, 0}},
                {"whirlpool", 0, "stand", new int[]{-2, 12}, new int[]{0, 10}},
                {"riptide_lunge", 0, "stand_far", new int[]{-2, 3, 8}, new int[]{-3, 0}},
                {"trident_volley", 0, "flier", new int[]{-2, 3}, new int[]{0}},
                {"water_jet", 1, "stand", new int[]{-2, 10}, new int[]{0}},
                {"bubble_prison", 1, "pig", new int[]{-2, 6}, new int[]{0, 6}},
                {"rising_tide", 1, "stand_far", new int[]{-2, 8}, new int[]{-4, 0}},
                {"tsunami", 2, "stand_far", new int[]{-2, 12, 30}, new int[]{-4, 0, 20}},
                {"undertow", 2, "stand", new int[]{-2, 18, 34}, new int[]{0, 20, 40}},
        };
        for (Object[] a : attacks) {
            for (int frame : (int[]) a[3]) tideAttackShot((String) a[0], (Integer) a[1], (String) a[2], frame, false);
            for (int frame : (int[]) a[4]) tideAttackShot((String) a[0], (Integer) a[1], (String) a[2], frame, true);
        }
        tideSceneShots();
        tideBlendShots();
        tideLoopShots();
        tideWaterShots();
        tideArenaShots();
        tideMinionShots();
        tideFxShots();
        STEPS.add(new Step(5, p -> {
            cmd(p, "tick unfreeze");
            discardBosses(p);
        }, null, 0, 0, CameraType.FIRST_PERSON));
    }

    /** {@link #aiStage}, and nothing earlier shots left: tridents, dropped items, bubbles, zones. */
    private static void tideStage(ServerPlayer p, int time) {
        aiStage(p, TT_FLOOR, time);
        cmd(p, "kill @e[type=minecraft:trident]");
        cmd(p, "kill @e[type=minecraft:item]");
        cmd(p, "kill @e[type=celestialascent:tide_bubble]");
        cmd(p, "kill @e[type=celestialascent:warning_zone]");
    }

    private static String tideSummon(int phase, boolean ai) {
        return "summon celestialascent:tide_titan " + TT_X + " " + TT_Y + " " + TT_Z + " {Rotation:[180f,0f],PersistenceRequired:1b,IntroDone:1b,Phase:"
                + phase + (ai ? "" : ",NoAI:1b") + "}";
    }

    /** One attack frame of the Tide Titan: a fresh stage, the titan in {@code phase} and its target, the attack forced, frozen. */
    private static void tideAttackShot(String id, int phase, String target, int frame, boolean close) {
        // close: the impact, a pose before it in the windup (_windup_t<k>: k ticks before) or after it (_pose_t<k>)
        String shot = "boss2_tide_titan_" + id + (close ? (frame == 0 ? "_impact" : frame < 0 ? "_windup_t" + (-frame) : "_pose_t" + frame)
                : frame < 0 ? "" : "_t" + frame);
        step(40, shot + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
            cmd(p, "tick unfreeze");
            tideStage(p, 6000);
            cmd(p, "kill @e[type=minecraft:pig]");
            cmd(p, tideSummon(phase, true));
            double z = TT_Z;
            switch (target) {
                case "pig" -> cmd(p, "summon pig 0 200 " + (z - 6) + " {NoAI:1b,PersistenceRequired:1b,Rotation:[0f,0f]}");
                case "flier" -> cmd(p, "summon armor_stand -3 207 " + (z - 7) + " {NoGravity:1b,ShowArms:1b,Rotation:[150f,0f],"
                        + "ArmorItems:[{id:\"minecraft:iron_boots\",count:1},{id:\"minecraft:iron_leggings\",count:1},"
                        + "{id:\"minecraft:elytra\",count:1},{id:\"minecraft:iron_helmet\",count:1}]}");
                case "stand_far" -> cmd(p, "summon armor_stand 0 200 " + (z - 10) + " {Rotation:[0f,0f]}");
                default -> cmd(p, "summon armor_stand 0 200 " + (z - 6) + " {Rotation:[0f,0f]}");
            }
            boolean high = !id.equals("trident_throw") && !id.equals("trident_volley") && !id.equals("bubble_prison");
            if (close && id.equals("bubble_prison")) look(p, -3.5, 201.5, z - 9, 0, 201, z - 6);       // the pig in its bubble
            else if (close) look(p, -4.2, 200, z - 5.4, 0, 201.3, z);                                  // a player's eye height
            else if (id.equals("trident_volley")) look(p, -12, 205, z - 10, -1, 203, z - 4);
            else if (id.equals("bubble_prison")) look(p, -9, 205, z - 10, 0, 200.5, z - 4);
            else if (high) look(p, -15, 216, z - 17, 0, 200, z - 4);
            else look(p, -11, 207, z - 11, 0, 200, z - 4);
        });
        step(Math.max(25, TT_LATEST_IMPACT + 1 + frame + 10), shot, 0, 0, CameraType.FIRST_PERSON, p -> {
            CelestialBoss titan = tideForce(p, id);
            if (titan == null) return;
            cmd(p, "tick freeze");
            cmd(p, "tick step " + (titan.attack(id).impactTick() + 1 + frame));
        });
    }

    /**
     * The tide beside what it must not wet, and the pulls over it. A row of fences, a slab and a fence on a one-block
     * step stand inside the stage-3 tide's reach, with a torch: the pool shrinks away from each (a waterloggable block
     * beside it would be waterlogged and pour its water once the tide drained), its reef wall closes round them; seen
     * from above and at the stepped fence. Then the whirlpool and the undertow over the risen tide (two blocks).
     */
    private static void tideWaterShots() {
        step(40, "boss2_tide_titan_tide_fence_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
            cmd(p, "tick unfreeze");
            tideStage(p, 6000);
            cmd(p, "fill -6 200 9 -6 200 13 minecraft:oak_fence");
            cmd(p, "setblock 5 200 10 minecraft:smooth_stone_slab");
            cmd(p, "setblock 3 200 4 minecraft:stone");
            cmd(p, "setblock 3 201 4 minecraft:oak_fence");
            cmd(p, "setblock -3 200 17 minecraft:torch");
            cmd(p, tideSummon(2, true));
            cmd(p, "summon armor_stand 0 200 " + (TT_Z - 6) + " {Rotation:[0f,0f]}");
            look(p, -14, 214, TT_Z - 16, 0, 200, TT_Z - 1);
        });
        // Shot in rising_tide's recovery (both layers up from tick 23): later the titan picks an attack of its own.
        step(32, "boss2_tide_titan_tide_fence", 0, 0, CameraType.FIRST_PERSON, p -> tideForce(p, "rising_tide"));
        step(10, "boss2_tide_titan_tide_fence_close", 0, 0, CameraType.FIRST_PERSON, p -> look(p, -0.5, 204, 0.5, 3.5, 201, 4.5));
        step(10, "boss2_tide_titan_tide_fence_row", 0, 0, CameraType.FIRST_PERSON, p -> look(p, -11, 205, 8, -6, 200.5, 11));
        for (Object[] a : new Object[][]{{"whirlpool", 12}, {"undertow", 18}}) {
            String id = (String) a[0];
            int frame = (Integer) a[1];
            String shot = "boss2_tide_titan_" + id + "_tide_t" + frame;
            step(40, shot + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
                cmd(p, "tick unfreeze");
                tideStage(p, 6000);
                cmd(p, tideSummon(2, true));
                cmd(p, "summon armor_stand 0 200 " + (TT_Z - 6) + " {Rotation:[0f,0f]}");
                look(p, -15, 216, TT_Z - 17, 0, 200, TT_Z - 4);
            });
            step(45, shot + "_rise", 0, 0, CameraType.FIRST_PERSON, p -> tideForce(p, "rising_tide"));
            step(TT_LATEST_IMPACT + 1 + frame + 10, shot, 0, 0, CameraType.FIRST_PERSON, p -> {
                CelestialBoss titan = tideForce(p, id);
                if (titan == null) return;
                cmd(p, "tick freeze");
                cmd(p, "tick step " + (titan.attack(id).impactTick() + 1 + frame));
            });
        }
    }

    /**
     * The Tide Titan's real effects (Bosses 2.0 stage c, Fx 2.0), shot where players meet them: the tsunami seen exactly
     * head on from a player's eyes all along its approach and its break (the curling wall: the lip's curtain and the spray
     * thrown forward), from the side at eye height, and rolling through the stage-3 tide; the tidal wave head on and from
     * the side; the undertow's waves closing in and its crash; the jet from the side; the volley's trails; the bubble;
     * the risen tide's surface and surge; the whirlpool from a player's eyes; the stage-3 sea storm by day and by night.
     * Every step is named boss2_tide_titan_fx_*, so -PshowcaseOnly="boss2_tide_titan_fx.*" runs exactly these. The titan
     * stands 8 blocks further back than in the tour (z 20), so the tsunami's whole path lies on the floor.
     */
    private static void tideFxShots() {
        double tz = TT_Z + 8, far = tz - 10;
        // the tsunami exactly head on, from a player's eyes a block past its zone's end (26.4)
        for (int f : new int[]{4, 14, 24, 32, 38, 42, 46, 50, 56}) {
            tideFxShot("tsunami_eye_t" + f, "tsunami", 2, tz, false, f, 6000, p -> look(p, 0, 200, tz - 27.6, 0, 203.2, tz));
        }
        for (int f : new int[]{30, 40, 47}) { // from the side at eye height: the curl's profile
            tideFxShot("tsunami_side_t" + f, "tsunami", 2, tz, false, f, 6000, p -> look(p, -15, 200, tz - 20, 0, 202.5, tz - 20));
        }
        for (int f : new int[]{20, 40}) { // through the risen stage-3 tide, head on
            tideFxShot("tsunami_tide_t" + f, "tsunami", 2, tz, true, f, 6000, p -> look(p, 0, 201, tz - 27.6, 0, 204, tz));
        }
        tideFxShot("tsunami_night_t40", "tsunami", 2, tz, false, 40, 18000, p -> look(p, 0, 200, tz - 27.6, 0, 203.2, tz));
        tideFxShot("tsunami_high_t36", "tsunami", 2, tz, false, 36, 6000, p -> look(p, -16, 214, tz - 30, 0, 200, tz - 12));
        // the tidal wave head on and from the side
        for (int f : new int[]{3, 7, 10, 14, 20}) {
            tideFxShot("tidal_wave_eye_t" + f, "tidal_wave", 0, tz, false, f, 6000, p -> look(p, 0, 200, tz - 15.5, 0, 202, tz));
        }
        for (int f : new int[]{8, 12}) {
            tideFxShot("tidal_wave_side_t" + f, "tidal_wave", 0, tz, false, f, 6000, p -> look(p, -9, 200, tz - 9, 0, 201.5, tz - 9));
        }
        // the undertow's waves closing in, its crash
        for (int f : new int[]{8, 22, 36, 42, 48}) {
            tideFxShot("undertow_t" + f, "undertow", 2, tz, false, f, 6000, p -> look(p, -16, 212, tz - 20, 0, 200, tz));
        }
        tideFxShot("undertow_eye_t30", "undertow", 2, tz, false, 30, 6000, p -> look(p, 1.5, 200, tz - 8, 0, 201, tz));
        // the jet from the side, and from beside its line at eye height
        tideFxShot("water_jet_side_t4", "water_jet", 1, tz, false, 4, 6000, p -> look(p, -11, 202, tz - 9, 0, 201.5, tz - 9));
        tideFxShot("water_jet_lead_m4", "water_jet", 1, tz, false, -4, 6000, p -> look(p, -11, 202, tz - 9, 0, 201.5, tz - 9));
        tideFxShot("water_jet_eye_t10", "water_jet", 1, tz, false, 10, 6000, p -> look(p, 3.5, 200, tz - 16, 0, 201.5, tz - 4));
        // the lunge's riptide, the volley's trails, the bubble round its pig
        tideFxShot("riptide_lunge_t3", "riptide_lunge", 0, tz, false, 3, 6000, p -> look(p, -12, 204, tz - 8, 0, 200.5, tz - 7));
        tideFxShot("riptide_lunge_t8", "riptide_lunge", 0, tz, false, 8, 6000, p -> look(p, -12, 204, tz - 8, 0, 200.5, tz - 7));
        tideFxShot("trident_volley_t2", "trident_volley", 0, tz, false, 2, 6000, p -> look(p, -12, 205, tz - 10, -1, 203, tz - 4));
        tideFxShot("bubble_prison_t6", "bubble_prison", 1, tz, false, 6, 6000, p -> look(p, -3.5, 200.5, tz - 9.5, 0, 201, tz - 6));
        // the risen tide: its surface spreading and the surge racing out, then settled
        for (int f : new int[]{2, 8, 30}) {
            tideFxShot("rising_tide_t" + f, "rising_tide", 2, tz, false, f, 6000, p -> look(p, -14, 208, tz - 14, 0, 200, tz));
        }
        tideFxShot("whirlpool_eye_t14", "whirlpool", 0, tz, false, 14, 6000, p -> look(p, 0, 200, tz - 13, 0, 199.5, tz));
        tideFxShot("whirlpool_tide_t14", "whirlpool", 2, tz, true, 14, 6000, p -> look(p, -11, 206, tz - 13, 0, 200, tz));
        // the stage-3 sea storm, by day and by night (the titan stands; the rain is its own)
        for (int time : new int[]{6000, 18000}) {
            String shot = "boss2_tide_titan_fx_storm" + (time == 6000 ? "_day" : "_night");
            step(40, shot + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
                cmd(p, "tick unfreeze");
                tideStage(p, time);
                cmd(p, "summon celestialascent:tide_titan 0 200 " + tz + " {Rotation:[180f,0f],PersistenceRequired:1b,IntroDone:1b,Phase:2,NoAI:1b}");
                look(p, -6, 201, tz - 24, 0, 203, tz);
            });
            step(30, shot, 0, 0, CameraType.FIRST_PERSON, p -> {});
        }
        step(30, "boss2_tide_titan_fx_storm_inside", 0, 0, CameraType.FIRST_PERSON, p -> look(p, -3, 200, tz - 8, 0, 203, tz));
        // the stage-3 change's ring of water still lapping round it once the scene and its card are over
        step(40, "boss2_tide_titan_fx_stage3_after_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
            cmd(p, "tick unfreeze");
            tideStage(p, 6000);
            cmd(p, "summon celestialascent:tide_titan 0 200 " + tz + " {Rotation:[180f,0f],PersistenceRequired:1b,IntroDone:1b,Phase:1}");
            look(p, -9, 205, tz - 13, 0, 200.5, tz);
        });
        step(CelestialBoss.TRANSITION_TICKS + 18, "boss2_tide_titan_fx_stage3_after", 0, 0,
                "data merge entity @e[type=celestialascent:tide_titan,limit=1] {Health:130f}");
        // its ambient accent: water dripping off its body (a stream to the ground and a splash ring), close up
        step(40, "boss2_tide_titan_fx_accent_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
            cmd(p, "tick unfreeze");
            tideStage(p, 6000);
            cmd(p, "summon celestialascent:tide_titan 0 200 " + tz + " {Rotation:[180f,0f],PersistenceRequired:1b,IntroDone:1b,Phase:0}");
            look(p, -2.5, 200, tz - 5, 0, 202, tz);
        });
        // its accent starts every ACCENT_EVERY ticks of its life: freeze 6 ticks into the next one, twice (another place)
        step(45, "boss2_tide_titan_fx_accent", 0, 0, CameraType.FIRST_PERSON,
                p -> freezeOnAccent(p, com.celestialascent.titans.TideTitan.class, com.celestialascent.titans.TideTitan.ACCENT_EVERY, 6));
        step(20, "boss2_tide_titan_fx_accent_2_setup", 0, 0, CameraType.FIRST_PERSON, p -> cmd(p, "tick unfreeze"));
        step(45, "boss2_tide_titan_fx_accent_2", 0, 0, CameraType.FIRST_PERSON,
                p -> freezeOnAccent(p, com.celestialascent.titans.TideTitan.class, com.celestialascent.titans.TideTitan.ACCENT_EVERY, 6));
    }

    /**
     * One frozen effect shot of the Tide Titan: a fresh stage, the titan at z {@code tz} in {@code phase} (its target, an
     * armor stand or a pig, 10 or 6 blocks before it), with {@code tide} the tide risen first; then the attack forced and
     * frozen {@code frame} ticks after its impact (negative: before it), the camera set by {@code camera}.
     */
    private static void tideFxShot(String name, String id, int phase, double tz, boolean tide, int frame, int time,
                                   Consumer<ServerPlayer> camera) {
        String shot = "boss2_tide_titan_fx_" + name;
        step(40, shot + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
            cmd(p, "tick unfreeze");
            tideStage(p, time);
            cmd(p, "kill @e[type=minecraft:pig]");
            cmd(p, "summon celestialascent:tide_titan 0 200 " + tz + " {Rotation:[180f,0f],PersistenceRequired:1b,IntroDone:1b,Phase:"
                    + phase + "}");
            if (id.equals("bubble_prison")) cmd(p, "summon pig 0 200 " + (tz - 6) + " {NoAI:1b,PersistenceRequired:1b,Rotation:[0f,0f]}");
            else if (id.equals("trident_volley")) cmd(p, "summon armor_stand -3 207 " + (tz - 7) + " {NoGravity:1b,ShowArms:1b,Rotation:[150f,0f],"
                    + "ArmorItems:[{id:\"minecraft:iron_boots\",count:1},{id:\"minecraft:iron_leggings\",count:1},"
                    + "{id:\"minecraft:elytra\",count:1},{id:\"minecraft:iron_helmet\",count:1}]}");
            else cmd(p, "summon armor_stand 0 200 " + (tz - (id.equals("tsunami") || id.equals("tidal_wave") || id.equals("riptide_lunge") ? 10 : 6))
                    + " {Rotation:[0f,0f]}");
            camera.accept(p);
        });
        if (tide) step(45, shot + "_rise", 0, 0, CameraType.FIRST_PERSON, p -> tideForce(p, "rising_tide"));
        step(Math.max(25, TT_LATEST_IMPACT + 1 + frame + 10), shot, 0, 0, CameraType.FIRST_PERSON, p -> {
            CelestialBoss titan = tideForce(p, id);
            if (titan == null) return;
            cmd(p, "tick freeze");
            cmd(p, "tick step " + (titan.attack(id).impactTick() + 1 + frame));
        });
    }

    /** Forces one of the Tide Titan's attacks on its target (the stand, pig or flier around it); the titan, or null. */
    private static CelestialBoss tideForce(ServerPlayer p, String id) {
        var level = p.serverLevel();
        CelestialBoss titan = level.getEntitiesOfClass(com.celestialascent.titans.TideTitan.class, p.getBoundingBox().inflate(48))
                .stream().findFirst().orElse(null);
        net.minecraft.world.entity.LivingEntity target = level.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class,
                p.getBoundingBox().inflate(48), e -> e instanceof net.minecraft.world.entity.decoration.ArmorStand
                        || e instanceof net.minecraft.world.entity.animal.Pig).stream().findFirst().orElse(null);
        if (titan == null || target == null) return null;
        titan.setTarget(target);
        titan.forceAttack(id, target);
        return titan;
    }

    /**
     * The arena: the sandstone floor with a grass patch (a poppy and grass on it) and a torch, seen from above before,
     * at stage 2 (two Brine Crawlers came out, the tide stands one block high in its reef wall, over the plants), at stage
     * 3 (the old tide drained as the change began, more crawlers, the tide two blocks high), during the fight (the
     * tsunami rolling over the flooded arena), and after the death scene (it must match before); then a stage change
     * from in front at eye height.
     */
    private static void tideArenaShots() {
        step(40, "boss2_tide_titan_arena_before", 0, 0, CameraType.FIRST_PERSON, p -> {
            cmd(p, "tick unfreeze");
            tideStage(p, 6000);
            cmd(p, "fill 2 199 4 5 199 7 minecraft:grass_block");
            cmd(p, "setblock 3 200 5 minecraft:poppy");
            cmd(p, "setblock 4 200 6 minecraft:short_grass");
            cmd(p, "setblock -4 200 8 minecraft:torch");
            cmd(p, tideSummon(0, true));
            look(p, -20, 222, TT_Z - 22, 0, 199, TT_Z);
        });
        step(60, "boss2_tide_titan_arena_phase2", 0, 0, "data merge entity @e[type=celestialascent:tide_titan,limit=1] {Health:270f}");
        step(80, "boss2_tide_titan_arena_phase3", 0, 0, "data merge entity @e[type=celestialascent:tide_titan,limit=1] {Health:130f}");
        step(40, "boss2_tide_titan_arena_during", 0, 0, CameraType.FIRST_PERSON, p -> {
            cmd(p, "summon armor_stand 0 200 " + (TT_Z - 10) + " {Rotation:[0f,0f]}");
            tideForce(p, "tsunami");
        });
        step(170, "boss2_tide_titan_arena_after", 0, 0, CameraType.FIRST_PERSON, p -> {
            cmd(p, "kill @e[type=minecraft:armor_stand]");
            cmd(p, "kill @e[type=celestialascent:tide_titan]");
        });
        step(30, "boss2_tide_titan_stage_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
            tideStage(p, 6000);
            cmd(p, tideSummon(0, true));
            look(p, 0, 202, TT_Z - 15, 0, 202, TT_Z);
        });
        step(30, "boss2_tide_titan_stage2", 0, 0, "data merge entity @e[type=celestialascent:tide_titan,limit=1] {Health:270f}");
        step(80, "boss2_tide_titan_stage2_end", 0, 0, CameraType.FIRST_PERSON, p -> {});
        step(34, "boss2_tide_titan_stage3", 0, 0, "data merge entity @e[type=celestialascent:tide_titan,limit=1] {Health:130f}");
    }

    /** A Tide Titan without AI (no intro, it stands) for crawlers to belong to. */
    private static CelestialBoss showTide(ServerPlayer p, double x, double y, double z, float yaw) {
        CelestialBoss t = com.celestialascent.titans.Titans.TIDE_TITAN.get().create(p.serverLevel());
        t.moveTo(x, y, z, yaw, 0);
        t.setYHeadRot(yaw);
        t.setYBodyRot(yaw);
        t.setNoAi(true);
        t.skipIntro();
        t.setPersistenceRequired();
        p.serverLevel().addFreshEntity(t);
        return t;
    }

    /** A Brine Crawler of that titan without AI, facing {@code yaw}; {@code emerging}: it appears, playing its spawn. */
    private static void showCrawler(ServerPlayer p, CelestialBoss titan, double x, double y, double z, float yaw, boolean emerging) {
        var m = com.celestialascent.titans.Titans.BRINE_CRAWLER.get().create(p.serverLevel());
        m.moveTo(x, y, z, yaw, 0);
        m.setYHeadRot(yaw);
        m.setYBodyRot(yaw);
        m.setNoAi(true);
        m.setBoss(titan);
        if (emerging) m.startEmerging();
        p.serverLevel().addFreshEntity(m);
    }

    /**
     * The Brine Crawler: up close in a front three-quarter view at its own height, three beside a Tide Titan for scale,
     * its spawn, the snap's tell and impact, its death caught mid-way, and at night (its eyes and gill slits glow). The
     * close-ups' titan stands behind the camera. Nothing has AI; the swing and the death are started by hand.
     */
    private static void tideMinionShots() {
        step(60, "boss2_minion_brine_crawler", 0, 13, CameraType.FIRST_PERSON, p -> {
            tideStage(p, 6000);
            CelestialBoss titan = showTide(p, 0.5, 200, -24, 0);
            showCrawler(p, titan, 0.5, 200, 4.5, 155, false);
            cmd(p, "gamemode spectator");
            cmd(p, "tp @s 0.5 199.2 2.4 0 13");
        });
        step(60, "boss2_minion_brine_crawler_group", 0, 7, CameraType.FIRST_PERSON, p -> {
            tideStage(p, 6000);
            CelestialBoss titan = showTide(p, 0.5, 200, 9.5, 180);
            showCrawler(p, titan, -2.6, 200, 5.4, 200, false);
            showCrawler(p, titan, 3.2, 200, 4.9, 158, false);
            showCrawler(p, titan, 1.0, 200, 3.2, 176, false);
            cmd(p, "gamemode spectator");
            cmd(p, "tp @s 0.5 200.7 -3.2 0 7");
        });
        step(5, "boss2_minion_brine_crawler_spawn", 0, 13, CameraType.FIRST_PERSON, p -> {
            tideStage(p, 6000);
            CelestialBoss titan = showTide(p, 0.5, 200, -24, 0);
            showCrawler(p, titan, 0.5, 200, 4.5, 160, true);
            cmd(p, "gamemode spectator");
            cmd(p, "tp @s 0.5 199.2 2.4 0 13");
        });
        step(30, "boss2_minion_brine_crawler_swing_setup", 0, 13, CameraType.FIRST_PERSON, p -> {
            tideStage(p, 6000);
            CelestialBoss titan = showTide(p, 0.5, 200, -24, 0);
            showCrawler(p, titan, 0.5, 200, 4.5, 145, false);
            cmd(p, "gamemode spectator");
            cmd(p, "tp @s 0.5 199.2 2.4 0 13");
        });
        step(8, "boss2_minion_brine_crawler_swing", 0, 13, CameraType.FIRST_PERSON,
                p -> forShardlings(p, m -> m.triggerAnim("attack", "attack")));
        step(30, "boss2_minion_brine_crawler_swing_end", 0, 13, CameraType.FIRST_PERSON, p -> {});
        step(11, "boss2_minion_brine_crawler_swing_impact", 0, 13, CameraType.FIRST_PERSON,
                p -> forShardlings(p, m -> m.triggerAnim("attack", "attack")));
        step(30, "boss2_minion_brine_crawler_death_setup", 0, 13, CameraType.FIRST_PERSON, p -> {
            tideStage(p, 6000);
            CelestialBoss titan = showTide(p, 0.5, 200, -24, 0);
            showCrawler(p, titan, 0.5, 200, 4.5, 145, false);
            cmd(p, "gamemode spectator");
            cmd(p, "tp @s 0.5 199.2 2.4 0 13");
        });
        step(10, "boss2_minion_brine_crawler_death", 0, 13, CameraType.FIRST_PERSON, p -> forShardlings(p, m -> m.kill()));
        step(60, "boss2_minion_brine_crawler_night", 0, 7, CameraType.FIRST_PERSON, p -> {
            tideStage(p, 18000);
            CelestialBoss titan = showTide(p, 0.5, 200, 9.5, 180);
            showCrawler(p, titan, -2.6, 200, 5.4, 200, false);
            showCrawler(p, titan, 3.2, 200, 4.9, 158, false);
            showCrawler(p, titan, 1.0, 200, 3.2, 176, false);
            cmd(p, "gamemode spectator");
            cmd(p, "tp @s 0.5 200.7 -3.2 0 7");
        });
        STEPS.add(new Step(5, p -> {
            discardBosses(p);
            cmd(p, "time set 6000");
            cmd(p, "gamemode creative");
            p.getAbilities().flying = true;
            p.onUpdateAbilities();
        }, null, 0, 0, CameraType.FIRST_PERSON));
    }

    /** The Tide Titan near the camera player (the shots summon one at a time), or null. */
    private static com.celestialascent.titans.TideTitan tideTitan(ServerPlayer p) {
        return p.serverLevel().getEntitiesOfClass(com.celestialascent.titans.TideTitan.class, p.getBoundingBox().inflate(48))
                .stream().findFirst().orElse(null);
    }

    /** The camera of the Tide Titan's scene shots: in front of it to its right, above it, the titan clear of the title card. */
    private static void tideClose(ServerPlayer p) {
        look(p, -4.5, 204, TT_Z - 6.8, 0, 199.5, TT_Z);
    }

    /** The camera of its pose shots: where a player fighting it stands, at a player's eye height, in front to its right. */
    private static void tideEye(ServerPlayer p) {
        look(p, -4.2, 200, TT_Z - 5.4, 0, 201.3, TT_Z);
    }

    /** A Tide Titan for the scene shots: stage {@code phase}, no intro, facing the camera; seen from the eye with {@code eye}. */
    private static void tideSceneSetup(ServerPlayer p, int phase, boolean ai, boolean eye) {
        cmd(p, "tick unfreeze");
        tideStage(p, 6000);
        cmd(p, tideSummon(phase, ai));
        if (eye) tideEye(p);
        else tideClose(p);
    }

    /**
     * The intro: the player's Tide Titan kill is forgotten first (the showcase player has defeated every boss: the
     * 40-tick veterans' intro, no card), given back after. The HUD shot comes 56 ticks in (the titan has surged out of its
     * whirl and risen, the card is in). Then the intro frozen at its clip ticks ({@link CelestialBoss#sceneTickOf}): in the
     * whirl (4, 12), the surge (16, 20: the water flying apart), rising (28), risen (40), the roar (60), the slam (88),
     * the glare (100).
     */
    private static void tideIntroShots() {
        String summon = "summon celestialascent:tide_titan " + TT_X + " " + TT_Y + " " + TT_Z + " {Rotation:[180f,0f],PersistenceRequired:1b}";
        for (String sfx : new String[]{"", "_de"}) {
            step(40, "hud_boss2_tide_titan_intro" + sfx + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
                cmd(p, "tick unfreeze");
                tideStage(p, 6000);
                forgetKill(p, "tide_titan");
                if (sfx.equals("_de")) client(() -> {
                    if (languageBefore == null) languageBefore = Minecraft.getInstance().options.languageCode;
                    language("de_de");
                });
                look(p, 0, 204.5, TT_Z - 12, 0, 199.6, TT_Z);
            });
            step(56, "hud_boss2_tide_titan_intro" + sfx, 0, 0, CameraType.FIRST_PERSON, p -> {
                cmd(p, summon);
                look(p, 0, 204.5, TT_Z - 12, 0, 199.6, TT_Z);
            });
        }
        STEPS.add(new Step(10, p -> client(() -> {
            if (languageBefore != null) language(languageBefore);
            languageBefore = null;
        }), null, 0, 0, CameraType.FIRST_PERSON));
        for (int t : new int[]{4, 12, 16, 20, 28, 40, 60, 88, 100}) {
            step(20, "boss2_tide_titan_intro_t" + t + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
                cmd(p, "tick unfreeze");
                tideStage(p, 6000);
                forgetKill(p, "tide_titan");
                tideClose(p);
            });
            step(t + FROZEN_MARGIN, "boss2_tide_titan_intro_t" + t, 0, 0, CameraType.FIRST_PERSON, p -> {
                cmd(p, summon);
                cmd(p, "tick freeze");
                var titan = tideTitan(p);
                // The intro starts on the titan's first tick; its clip tick t shows sceneTickOf(INTRO, t) ticks later.
                if (titan != null) cmd(p, "tick step " + (1 + titan.sceneTickOf(com.celestialascent.boss.BossScene.INTRO, t)));
            });
        }
        STEPS.add(new Step(5, Showcase::restoreKills, null, 0, 0, CameraType.FIRST_PERSON)); // the kill back
    }

    /** The cinematic-scenes setting before the Tide Titan's plain death shots turned it off, until they put it back. */
    private static Boolean tideScenesBefore;

    /**
     * The scenes, frozen at their clip ticks ({@link CelestialBoss#sceneTickOf}): each stage change (6 the jolt, 14 the
     * trident's strike as the tide surges, 22 the water up, 40 the roar), the stagger (rocked, slumped over its trident,
     * heaving, rising) and the death with cinematic scenes and without (the faster plain clip).
     */
    private static void tideSceneShots() {
        // The camera is a spectator here: the stage change's shockwave pushes every other player back.
        int[][] stages = {{1, 6}, {1, 14}, {1, 22}, {1, 40}, {2, 6}, {2, 14}, {2, 24}, {2, 40}};
        for (int[] st : stages) {
            int to = st[0], t = st[1];
            String shot = "boss2_tide_titan_phase" + (to + 1) + "_t" + t;
            step(30, shot + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
                tideSceneSetup(p, to - 1, true, false);
                cmd(p, "gamemode spectator");
            });
            step(t + FROZEN_MARGIN, shot, 0, 0, CameraType.FIRST_PERSON, p -> {
                cmd(p, "data merge entity @e[type=celestialascent:tide_titan,limit=1] {Health:" + (to == 1 ? 270 : 130) + "f}");
                cmd(p, "tick freeze");
                var titan = tideTitan(p);
                if (titan != null) cmd(p, "tick step " + (1 + titan.sceneTickOf(com.celestialascent.boss.BossScene.TRANSITION, t)));
            });
        }
        step(5, null, 0, 0, "gamemode creative");
        for (int t : new int[]{4, 12, 26, 42}) {
            String shot = "boss2_tide_titan_stagger" + (t == 12 ? "" : "_t" + t);
            step(30, shot + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> tideSceneSetup(p, 0, true, true));
            step(t + FROZEN_MARGIN, shot, 0, 0, CameraType.FIRST_PERSON, p -> {
                int lag = 0;
                for (CelestialBoss b : p.serverLevel().getEntitiesOfClass(CelestialBoss.class, p.getBoundingBox().inflate(32))) {
                    b.hurt(b.damageSources().indirectMagic(p, p), (float) (0.07 * b.effectiveMaxHealth())); // past its armor
                    b.addPoise(CelestialBoss.POISE_SHARE);
                    lag = b.clipLag();
                }
                cmd(p, "tick freeze");
                cmd(p, "tick step " + (t + 1 + lag));
            });
        }
        tideDeathShots("");
        // The plain death (fights.cinematicScenes off: 80 ticks): the same clip ticks, the faster clip; put back right after.
        STEPS.add(new Step(5, p -> {
            if (tideScenesBefore == null) tideScenesBefore = com.celestialascent.core.ModConfig.CINEMATIC_SCENES.get();
            com.celestialascent.core.ModConfig.CINEMATIC_SCENES.set(false);
        }, null, 0, 0, CameraType.FIRST_PERSON));
        tideDeathShots("_plain");
        STEPS.add(new Step(5, p -> {
            cmd(p, "tick unfreeze");
            if (tideScenesBefore != null) com.celestialascent.core.ModConfig.CINEMATIC_SCENES.set(tideScenesBefore);
            tideScenesBefore = null;
        }, null, 0, 0, CameraType.FIRST_PERSON));
    }

    /**
     * The death at clip ticks 36 (on its knees, the trident running off as water), 80 (collapsed onto its hands) and 102
     * (dissolving, the ring of water rising round it), frozen on the DEATH tick that shows each: {@code suffix} "" with
     * cinematic scenes, "_plain" without.
     */
    private static void tideDeathShots(String suffix) {
        String[] deaths = {"death_1", "death_2", "death_3"};
        int[] at = {36, 80, 102};
        for (int k = 0; k < 3; k++) {
            int t = at[k];
            String shot = "boss2_tide_titan_" + deaths[k] + suffix;
            step(30, shot + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> tideSceneSetup(p, 0, true, false));
            step(t + FROZEN_MARGIN, shot, 0, 0, CameraType.FIRST_PERSON, p -> {
                var titan = tideTitan(p);
                cmd(p, "kill @e[type=celestialascent:tide_titan]");
                cmd(p, "tick freeze");
                if (titan != null) cmd(p, "tick step " + titan.sceneTickOf(com.celestialascent.boss.BossScene.DEATH, t));
            });
        }
    }

    /**
     * The blends, frame by frame, from where a fighter stands: undertow (a stage-3 attack, from idle_p3's crouch) starting
     * (0 = still idle, then 1 to 6 ticks), its end back into the idle (its last tick to 6 after), and the head as a stagger
     * starts (the look fades out while the stagger clip takes the head over).
     */
    private static void tideBlendShots() {
        int undertow = 76;
        tideSequence("boss2_tide_titan_blend_start", 2, true, p -> tideForce(p, "undertow"), 0, new int[]{1, 2, 3, 4, 5, 6});
        tideSequence("boss2_tide_titan_blend_end", 2, true, p -> tideForce(p, "undertow"), undertow - 2,
                new int[]{undertow, undertow + 1, undertow + 2, undertow + 4, undertow + 6});
        tideSequence("boss2_tide_titan_blend_stagger", 0, false, p -> {
            for (CelestialBoss b : p.serverLevel().getEntitiesOfClass(CelestialBoss.class, p.getBoundingBox().inflate(32))) {
                b.hurt(b.damageSources().indirectMagic(p, p), (float) (0.07 * b.effectiveMaxHealth())); // past its armor
                b.addPoise(CelestialBoss.POISE_SHARE);
            }
        }, 0, new int[]{1, 2, 3, 4, 5, 7});
    }

    /**
     * As {@link #frostSequence}, for the Tide Titan (its stand where its attacks aim), with its AI on throughout. Its look
     * goals turn an idle titan to the camera player now and then, and as an attack starts its body turns to where its
     * head looks within a tick: seen head-on, the stage-3 idle (a crouch toward the viewer, the trident held forward)
     * reads as the model's rest pose, though the clips play (logged and checked by anim_check). So as the frames freeze
     * the titan faces its stand again ({@link #tideFaceStand}), and every frame is seen from the same angle.
     */
    private static void tideSequence(String name, int phase, boolean stand, Consumer<ServerPlayer> start, int skip, int[] frames) {
        step(40, name + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
            tideSceneSetup(p, phase, true, true);
            if (stand) cmd(p, "summon armor_stand 0 200 " + (TT_Z - 6) + " {Rotation:[0f,0f]}");
        });
        step(10, skip > 0 ? null : name + "_t0", 0, 0, CameraType.FIRST_PERSON, p -> {
            cmd(p, "tick freeze");
            tideFaceStand(p);
        });
        int[] at = {0};
        for (int k : frames) {
            int from = at[0];
            at[0] = k;
            step(10 + (from == 0 ? skip : 0), name + "_t" + k, 0, 0, CameraType.FIRST_PERSON, p -> {
                if (from == 0) start.accept(p);
                cmd(p, "tick step " + (k - from));
            });
        }
        STEPS.add(new Step(5, p -> cmd(p, "tick unfreeze"), null, 0, 0, CameraType.FIRST_PERSON));
    }

    /**
     * Turns the Tide Titan back to where it was summoned facing (its stand straight ahead), head and body, on the server
     * and on the client: the body yaw is never sent, and a frozen client entity does not turn on its own.
     */
    private static void tideFaceStand(ServerPlayer p) {
        for (var t : p.serverLevel().getEntitiesOfClass(com.celestialascent.titans.TideTitan.class, p.getBoundingBox().inflate(48))) {
            t.setYRot(180);
            t.setYHeadRot(180);
            t.setYBodyRot(180);
        }
        client(() -> {
            for (var e : Minecraft.getInstance().level.entitiesForRendering()) {
                if (!(e instanceof com.celestialascent.titans.TideTitan t)) continue;
                t.setYRot(180);
                t.yRotO = 180;
                t.setYHeadRot(180);
                t.yHeadRotO = 180;
                t.setYBodyRot(180);
                t.yBodyRotO = 180;
            }
        });
    }

    /**
     * The base loops: the three stand loops side by side (stage 1, 2, 3 from left to right), each stage's alone, each
     * stage's walk across the view; the volley from the side (anti-air: the spears in flight to the flier, 3 ticks after
     * the thrust) and the minion beside its titan.
     */
    private static void tideLoopShots() {
        step(50, "boss2_tide_titan_idles", 0, 4, CameraType.FIRST_PERSON, p -> {
            cmd(p, "tick unfreeze");
            tideStage(p, 6000);
            for (int k = 0; k < 3; k++) {
                cmd(p, "summon celestialascent:tide_titan " + ((k - 1) * 6) + " 200 8 {NoAI:1b,Rotation:[180f,0f],PersistenceRequired:1b,IntroDone:1b,Phase:" + k + "}");
            }
            cmd(p, "tp @s 0 202.5 -8 0 4");
        });
        for (int k = 0; k < 3; k++) {
            int phase = k;
            step(40, "boss2_tide_titan_idle_p" + (k + 1), 0, 0, CameraType.FIRST_PERSON, p -> tideSceneSetup(p, phase, false, true));
        }
        for (int k = 0; k < 3; k++) {
            int phase = k;
            String shot = "boss2_tide_titan_walk_p" + (k + 1);
            step(10, shot + "_setup", 0, 6, CameraType.FIRST_PERSON, p -> {
                cmd(p, "tick unfreeze");
                tideStage(p, 6000);
                cmd(p, "summon celestialascent:tide_titan -12 200 8 {Rotation:[-90f,0f],PersistenceRequired:1b,IntroDone:1b,Phase:" + phase + "}");
                look(p, -3.5, 202, 1, -7.5, 201.8, 8);
            });
            step(36, shot, 0, 6, CameraType.FIRST_PERSON, p -> {
                for (CelestialBoss b : p.serverLevel().getEntitiesOfClass(CelestialBoss.class, p.getBoundingBox().inflate(48))) {
                    b.getNavigation().moveTo(16, 200, 8, 1.0);
                }
            });
            step(6, shot + "_2", 0, 6, CameraType.FIRST_PERSON, p -> {});
        }
        step(40, "boss2_tide_titan_antiair_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
            cmd(p, "tick unfreeze");
            tideStage(p, 6000);
            cmd(p, tideSummon(0, true));
            cmd(p, "summon armor_stand 0 207 " + (TT_Z - 7) + " {NoGravity:1b,ShowArms:1b,Rotation:[180f,0f],"
                    + "ArmorItems:[{id:\"minecraft:iron_boots\",count:1},{id:\"minecraft:iron_leggings\",count:1},"
                    + "{id:\"minecraft:elytra\",count:1},{id:\"minecraft:iron_helmet\",count:1}]}");
            look(p, -10.5, 203, TT_Z - 4.5, 0, 204.2, TT_Z - 3.5);
        });
        step(26, "boss2_tide_titan_antiair", 0, 0, CameraType.FIRST_PERSON, p -> {
            CelestialBoss titan = tideForce(p, "trident_volley");
            if (titan == null) return;
            cmd(p, "tick freeze");
            cmd(p, "tick step " + (titan.attack("trident_volley").impactTick() + 1 + 3));
        });
        step(60, "boss2_tide_titan_minion", 0, 6, CameraType.FIRST_PERSON, p -> {
            cmd(p, "tick unfreeze");
            tideStage(p, 6000);
            CelestialBoss titan = showTide(p, 0.5, 200, 10.5, 180);
            showCrawler(p, titan, -3.0, 200, 6.0, 200, false);
            showCrawler(p, titan, 3.6, 200, 5.6, 158, false);
            cmd(p, "tp @s 0.5 202 -4 0 6");
        });
    }

    // ------------------------------------------------------------------ the Astral Seraph (Bosses 2.0, stage a)

    /** Where the seraph hovers for its shots: over the stage's middle, five blocks up (about where it flies in a fight). */
    private static final double AS_X = 0, AS_Y = 205, AS_Z = 10;
    /** The latest impact tick of a seraph attack, so a frozen shot waits long enough for its /tick step. */
    private static final int AS_LATEST_IMPACT = 20;

    /**
     * The Astral Seraph's mechanics (stage a; its 1.x clips stay until stage b): every attack frozen two ticks before its
     * impact (the zones nearly full), on its impact tick and at moments after it (lance waves, the disc at the end of its
     * lane, the nova's ring, feather volleys, beam strikes, the dive's skim, the choir's crystals); the arena before, at
     * stage 2 (the crystal pillars), at stage 3, during (pillars and choir crystals) and after the death (it must match
     * "before"); the stage change at eye height; and the Crystal Warden up close, beside the seraph, spawning, ramming and
     * shattering. Every step is named boss2_astral_seraph_* or boss2_minion_crystal_warden*, so
     * -PshowcaseOnly="boss2_(astral_seraph|minion_crystal_warden).*" runs exactly these.
     */
    private static void seraphShots() {
        // {attack, phase, target, wide frames (ticks after the impact; -2: the zones), close frames}
        Object[][] attacks = {
                {"light_lances", 0, "stand", new int[]{-2, 12}, new int[]{0, 8}},
                {"wing_gust", 0, "stand", new int[]{-2, 1}, new int[]{0, -4}},
                {"dive", 0, "stand_far", new int[]{-2, 4}, new int[]{0, 4}},
                {"halo_disc", 0, "stand_far", new int[]{-2, 4, 9}, new int[]{0, 10, 20}},
                {"radiant_nova", 1, "stand", new int[]{-2, 8, 16}, new int[]{0, -6}},
                {"feather_storm", 1, "stand", new int[]{-2, 4, 16}, new int[]{0, 12}},
                {"crystal_wardens", 1, "stand", new int[]{-2, 8}, new int[]{0, -4}},
                {"judgement_beam", 2, "stand", new int[]{-2, 1, 13}, new int[]{0, 8}},
                {"crystal_choir", 2, "stand", new int[]{-2, 4}, new int[]{0, -6}},
        };
        for (Object[] a : attacks) {
            for (int frame : (int[]) a[3]) seraphAttackShot((String) a[0], (Integer) a[1], (String) a[2], frame, false);
            for (int frame : (int[]) a[4]) seraphAttackShot((String) a[0], (Integer) a[1], (String) a[2], frame, true);
        }
        // A flier (a floating stand 8 blocks up): the lances' circle at its height and their crystal shattering on it, the
        // gust as a cone in the air at it, the dive skimming at its height.
        seraphAttackShot("light_lances", 0, "flier", -2, false, "_flier");
        seraphAttackShot("light_lances", 0, "flier", 0, false, "_flier");
        seraphAttackShot("wing_gust", 0, "flier", 1, false, "_flier");
        seraphAttackShot("dive", 0, "flier", 4, false, "_flier");
        // The halo at the far end of its lane (a stand 15.5 blocks along it): there on its way out, then turning back.
        seraphAttackShot("halo_disc", 0, "stand_end", 8, false, "_far");
        seraphAttackShot("halo_disc", 0, "stand_end", 12, false, "_far");
        // The choir's burst warning, two ticks before the burst (steady circles round the crystals).
        seraphAttackShot("crystal_choir", 2, "stand", com.celestialascent.stars.AstralSeraph.CHOIR_TICKS - 30, false, "_warn");
        seraphAttackShot("crystal_choir", 2, "stand", com.celestialascent.stars.AstralSeraph.CHOIR_TICKS - 2, false, "_warn");
        seraphArenaShots();
        seraphMinionShots();
        // Stage b: the intro, the scenes, the death (cinematic and plain), the blends and the loops.
        seraphIntroShots();
        seraphSceneShots();
        seraphBlendShots();
        seraphLoopShots();
        seraphFxShots(); // stage c: its real effects
        STEPS.add(new Step(5, p -> {
            cmd(p, "tick unfreeze");
            discardBosses(p);
        }, null, 0, 0, CameraType.FIRST_PERSON));
    }

    // ------------------------------------------------------------------ the Astral Seraph's real effects (Bosses 2.0, stage c)

    /**
     * The seraph's real effects (Fx 2.0), mostly at night on a starstone island over the void (the leviathan's), where its
     * light has to glow against the stars: each attack at its key moments (the aim, the pillar landing, the shatter; the
     * nova's ring racing out; the gust's rays and feathers; the dive's and the disc's streaks; the choir's glows, pulses
     * and burst), a few from a fighter's eyes and a few by day; the stage change's ring and burst; the radiant wells
     * (arena edits refused); the death's dissolve. Every step is named boss2_astral_seraph_fx_*, so
     * -PshowcaseOnly="boss2_astral_seraph_fx.*" runs exactly these.
     */
    private static void seraphFxShots() {
        double[] wide = {-14, 204, -10, 0, 207, 4}, eye = {-4, 200, -3, 0, 203.5, 4}, above = {-22, 222, -14, 0, 199, 6};
        double[] side = {-12, 203, -2, 0, 203, 3}, lane = {-14, 210, -8, 0, 201, 0};
        seraphFxShot("lances_aim", "light_lances", 0, "stand", -4, true, wide);
        seraphFxShot("lances_fall", "light_lances", 0, "stand", -1, true, wide);
        seraphFxShot("lances_land", "light_lances", 0, "stand", 0, true, wide);
        seraphFxShot("lances_shatter", "light_lances", 0, "stand", 4, true, wide);
        seraphFxShot("lances_eye", "light_lances", 0, "stand", 0, true, eye);
        seraphFxShot("lances_day", "light_lances", 0, "stand", 0, false, wide);
        seraphFxShot("judgement_aim", "judgement_beam", 2, "stand", -5, true, wide);
        seraphFxShot("judgement_strike", "judgement_beam", 2, "stand", 0, true, wide);
        seraphFxShot("judgement_next", "judgement_beam", 2, "stand", 5, true, wide);
        seraphFxShot("judgement_eye", "judgement_beam", 2, "stand", 0, true, eye);
        seraphFxShot("judgement_day", "judgement_beam", 2, "stand", 0, false, wide);
        seraphFxShot("nova_gather", "radiant_nova", 1, "stand", -6, true, above);
        seraphFxShot("nova_t4", "radiant_nova", 1, "stand", 4, true, above);
        seraphFxShot("nova_t12", "radiant_nova", 1, "stand", 12, true, above);
        seraphFxShot("nova_t22", "radiant_nova", 1, "stand", 22, true, above);
        seraphFxShot("nova_eye", "radiant_nova", 1, "stand", 7, true, eye);
        seraphFxShot("nova_day", "radiant_nova", 1, "stand", 10, false, above);
        seraphFxShot("gust_t1", "wing_gust", 0, "stand", 1, true, side);
        seraphFxShot("gust_t6", "wing_gust", 0, "stand", 6, true, side);
        seraphFxShot("feathers_t2", "feather_storm", 1, "stand", 2, true, side);
        seraphFxShot("feathers_t14", "feather_storm", 1, "stand", 14, true, side);
        seraphFxShot("feathers_day", "feather_storm", 1, "stand", 6, false, side);
        seraphFxShot("dive_t3", "dive", 0, "stand_far", 3, true, lane);
        seraphFxShot("dive_t9", "dive", 0, "stand_far", 9, true, lane);
        seraphFxShot("disc_t4", "halo_disc", 0, "stand_far", 4, true, lane);
        seraphFxShot("disc_t9", "halo_disc", 0, "stand_far", 9, true, lane);
        seraphFxShot("disc_t15", "halo_disc", 0, "stand_far", 15, true, lane);
        seraphFxShot("wardens_t2", "crystal_wardens", 1, "stand", 2, true, side);
        seraphFxShot("choir_t3", "crystal_choir", 2, "stand", 3, true, above);
        seraphFxShot("choir_t41", "crystal_choir", 2, "stand", 41, true, wide);
        seraphFxShot("choir_burst", "crystal_choir", 2, "stand", com.celestialascent.stars.AstralSeraph.CHOIR_TICKS + 1, true, above);
        // In the Fallen Stars, its own dimension (its sky, its fixed night): the nova racing out; the lances at eye level.
        seraphFxShot("fallen_nova_t12", "radiant_nova", 1, "stand", 12, true, above, true);
        seraphFxShot("fallen_lances_eye", "light_lances", 0, "stand", 0, true, eye, true);
        // The stage change from in front and below (the card's camera), at night: the ring under it as it begins, then
        // its burst on the clip's beat (phase2 16, phase3 20) with the harmless lances falling round the camera.
        int[][] stages = {{1, 4}, {1, com.celestialascent.stars.AstralSeraph.PHASE2_BURST + 3}, {2, com.celestialascent.stars.AstralSeraph.PHASE3_BEAT + 3}};
        for (int[] st : stages) {
            int to = st[0], t = st[1];
            String shot = "boss2_astral_seraph_fx_phase" + (to + 1) + "_t" + t;
            step(30, shot + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
                cmd(p, "tick unfreeze");
                seraphFxStage(p, true);
                cmd(p, "summon celestialascent:astral_seraph " + AS_X + " " + AS_Y + " " + AS_Z
                        + " {Rotation:[180f,0f],PersistenceRequired:1b,IntroDone:1b,Phase:" + (to - 1) + "}");
                look(p, -5, 201, -3, 0, 204.5, AS_Z);
                cmd(p, "gamemode spectator");
            });
            step(t + FROZEN_MARGIN, shot, 0, 0, CameraType.FIRST_PERSON, p -> {
                cmd(p, "data merge entity @e[type=celestialascent:astral_seraph,limit=1] {Health:" + (to == 1 ? 600 : 300) + "f}");
                cmd(p, "tick freeze");
                var s = seraph(p);
                if (s != null) cmd(p, "tick step " + (1 + s.sceneTickOf(com.celestialascent.boss.BossScene.TRANSITION, t)));
            });
        }
        step(5, null, 0, 0, "gamemode creative");
        // Arena edits refused (mob griefing off): the stage change's pillars are radiant wells, pools of light.
        step(30, "boss2_astral_seraph_fx_wells_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
            cmd(p, "tick unfreeze");
            seraphFxStage(p, true);
            cmd(p, "gamerule mobGriefing false");
            cmd(p, "summon celestialascent:astral_seraph " + AS_X + " " + AS_Y + " " + AS_Z + " {Rotation:[180f,0f],PersistenceRequired:1b,IntroDone:1b}");
            look(p, -20, 220, -12, 0, 199, 8);
        });
        step(60, "boss2_astral_seraph_fx_wells", 0, 0, "data merge entity @e[type=celestialascent:astral_seraph,limit=1] {Health:600f}");
        step(5, null, 0, 0, "gamerule mobGriefing true");
        // The death's dissolve at night, under its card (from below and in front), on the clip's dissolve and after.
        for (int t : new int[]{com.celestialascent.stars.AstralSeraph.DEATH_DISSOLVE + 2, com.celestialascent.stars.AstralSeraph.DEATH_DISSOLVE + 10}) {
            String shot = "boss2_astral_seraph_fx_death_t" + t;
            step(30, shot + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
                cmd(p, "tick unfreeze");
                seraphFxStage(p, true);
                cmd(p, "summon celestialascent:astral_seraph " + AS_X + " " + AS_Y + " " + AS_Z + " {Rotation:[180f,0f],PersistenceRequired:1b,IntroDone:1b}");
                seraphCard(p);
            });
            step(t + FROZEN_MARGIN, shot, 0, 0, CameraType.FIRST_PERSON, p -> {
                var s = seraph(p);
                cmd(p, "kill @e[type=celestialascent:astral_seraph]");
                cmd(p, "tick freeze");
                if (s != null) cmd(p, "tick step " + s.sceneTickOf(com.celestialascent.boss.BossScene.DEATH, t));
            });
        }
        step(5, null, 0, 0, CameraType.FIRST_PERSON, p -> {
            cmd(p, "tick unfreeze");
            fxWorld(p, false);
            cmd(p, "time set 6000");
        });
    }

    /** The stage of the seraph's effect shots: the starstone island over the void, at night or by day. */
    private static void seraphFxStage(ServerPlayer p, boolean night) {
        seraphFxStage(p, night, false);
    }

    /** {@link #seraphFxStage(ServerPlayer, boolean)} in the Fallen Stars ({@link #fxWorld}) or in the overworld. */
    private static void seraphFxStage(ServerPlayer p, boolean night, boolean fallen) {
        fxWorld(p, fallen);
        leviathanIsland(p);
        cmd(p, "kill @e[type=celestialascent:crystal_warden]");
        cmd(p, "time set " + (night ? 18000 : 6000));
    }

    /**
     * One seraph attack frozen {@code frame} ticks after its impact (negative: before it) on the island, at night or by
     * day, seen from {@code cam} (the feet, then the point looked at); its target an armour stand ("stand": 7 blocks in
     * front of it; "stand_far": 11).
     */
    private static void seraphFxShot(String tag, String id, int phase, String target, int frame, boolean night, double[] cam) {
        seraphFxShot(tag, id, phase, target, frame, night, cam, false);
    }

    /** {@link #seraphFxShot(String, String, int, String, int, boolean, double[])} in the Fallen Stars if {@code fallen}. */
    private static void seraphFxShot(String tag, String id, int phase, String target, int frame, boolean night, double[] cam, boolean fallen) {
        String shot = "boss2_astral_seraph_fx_" + tag;
        step(40, shot + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
            cmd(p, "tick unfreeze");
            seraphFxStage(p, night, fallen);
            cmd(p, "summon celestialascent:astral_seraph " + AS_X + " " + AS_Y + " " + AS_Z
                    + " {Rotation:[180f,0f],PersistenceRequired:1b,IntroDone:1b,Phase:" + phase + "}");
            cmd(p, "summon armor_stand 0 200 " + (target.equals("stand_far") ? "-1" : "3") + " {Rotation:[0f,0f]}");
            look(p, cam[0], cam[1], cam[2], cam[3], cam[4], cam[5]);
        });
        step(Math.max(25, AS_LATEST_IMPACT + 1 + frame + 10 + Math.max(0, frame) / 5), shot, 0, 0, CameraType.FIRST_PERSON, p -> {
            CelestialBoss s = seraphForce(p, id);
            if (s == null) return;
            cmd(p, "tick freeze");
            cmd(p, "tick step " + (s.attack(id).impactTick() + 1 + frame));
        });
    }

    /** The seraph near the camera player, or null. */
    private static com.celestialascent.stars.AstralSeraph seraph(ServerPlayer p) {
        return p.serverLevel().getEntitiesOfClass(com.celestialascent.stars.AstralSeraph.class, p.getBoundingBox().inflate(48))
                .stream().findFirst().orElse(null);
    }

    /**
     * Forces one of the seraph's attacks on the armour stand around it, its other attacks on a long cooldown (so a frame
     * long after the impact shows that attack alone); the seraph, or null.
     */
    private static CelestialBoss seraphForce(ServerPlayer p, String id) {
        var s = seraph(p);
        var target = p.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.decoration.ArmorStand.class, p.getBoundingBox().inflate(48))
                .stream().findFirst().orElse(null);
        if (s == null || target == null) return null;
        for (var a : s.moveset()) s.setCooldown(a, 100_000);
        s.setTarget(target);
        s.forceAttack(id, target);
        return s;
    }

    /**
     * One seraph attack frame: a fresh stage (grass), the seraph in {@code phase} hovering over it and an armour stand to
     * aim at, then the attack forced and the game frozen {@code frame} ticks after its impact (2 before: the zones
     * nearly full).
     */
    private static void seraphAttackShot(String id, int phase, String target, int frame, boolean close) {
        seraphAttackShot(id, phase, target, frame, close, "");
    }

    /**
     * {@link #seraphAttackShot(String, int, String, int, boolean)} with a tag in the shot's name; targets "flier" (a
     * floating stand with an elytra 8 blocks up) and "stand_end" (at the far end of the halo's lane) too.
     */
    private static void seraphAttackShot(String id, int phase, String target, int frame, boolean close, String tag) {
        String shot = "boss2_astral_seraph_" + id + tag + (close ? (frame == 0 ? "_impact" : frame < 0 ? "_pose_m" + -frame : "_pose_t" + frame)
                : frame < 0 ? "" : "_t" + frame);
        step(40, shot + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
            cmd(p, "tick unfreeze");
            aiStage(p, "grass_block", 6000);
            cmd(p, "kill @e[type=celestialascent:warning_zone]");
            cmd(p, "kill @e[type=celestialascent:crystal_warden]");
            cmd(p, "summon celestialascent:astral_seraph " + AS_X + " " + AS_Y + " " + AS_Z
                    + " {Rotation:[180f,0f],PersistenceRequired:1b,IntroDone:1b,Phase:" + phase + "}");
            switch (target) {
                case "stand_far" -> cmd(p, "summon armor_stand 0 200 -1 {Rotation:[0f,0f]}");
                case "stand_end" -> cmd(p, "summon armor_stand 0 200 -7.5 {Rotation:[0f,0f]}");
                case "flier" -> cmd(p, "summon armor_stand 0 208 2 {NoGravity:1b,ShowArms:1b,Rotation:[180f,0f],"
                        + "ArmorItems:[{id:\"minecraft:iron_boots\",count:1},{id:\"minecraft:iron_leggings\",count:1},"
                        + "{id:\"minecraft:elytra\",count:1},{id:\"minecraft:iron_helmet\",count:1}]}");
                default -> cmd(p, "summon armor_stand 0 200 3 {Rotation:[0f,0f]}");
            }
            boolean big = id.equals("radiant_nova") || id.equals("crystal_choir") || id.equals("crystal_wardens");
            if (target.equals("flier") && id.equals("dive")) look(p, -10, 210, 0, 0, 208.5, 0); // the skim up at its height
            else if (target.equals("flier")) look(p, -15, 212, -8, 0, 206, 5);
            else if (target.equals("stand_end")) look(p, -15, 214, -10, 0, 200, -3);
            else if (close && id.equals("dive")) look(p, -9, 202, 0, 0, 201.5, 1);        // the swoop and skim in profile
            else if (close) look(p, -6, 201.6, 1, 0, 204.5, AS_Z);               // a fighter's eye, up at it
            else if (big) look(p, -20, 222, -12, 0, 200, 8);
            else if (id.equals("dive") || id.equals("halo_disc")) look(p, -16, 214, -4, 0, 200, 3);
            else look(p, -14, 213, -6, 0, 201, 6);
        });
        // A long /tick step can run behind the client's count: a fifth of the frame more for frames long after the impact.
        step(Math.max(25, AS_LATEST_IMPACT + 1 + frame + 10 + Math.max(0, frame) / 5), shot, 0, 0, CameraType.FIRST_PERSON, p -> {
            CelestialBoss s = seraphForce(p, id);
            if (s == null) return;
            cmd(p, "tick freeze");
            cmd(p, "tick step " + (s.attack(id).impactTick() + 1 + frame));
        });
    }

    /**
     * The arena: grass, seen from above, before the fight, at stage 2 (three crystal pillars round the seraph), at stage 3,
     * during (the pillars and the choir's crystals) and after the death scene (it must match "before"); then a stage
     * change from in front at eye height about a second in (the pillars rising, clear of the seraph). The seraph's
     * attribute health is capped at 1024 (the rest is damage resistance), so 600 and 300 are its stages 2 and 3.
     */
    private static void seraphArenaShots() {
        String seraph = "summon celestialascent:astral_seraph " + AS_X + " " + AS_Y + " " + AS_Z + " {Rotation:[180f,0f],PersistenceRequired:1b,IntroDone:1b}";
        step(40, "boss2_astral_seraph_arena_before", 0, 0, CameraType.FIRST_PERSON, p -> {
            cmd(p, "tick unfreeze");
            aiStage(p, "grass_block", 6000);
            cmd(p, "kill @e[type=celestialascent:warning_zone]");
            cmd(p, "kill @e[type=celestialascent:crystal_warden]");
            cmd(p, seraph);
            look(p, -20, 224, -12, 0, 199, 10);
        });
        step(60, "boss2_astral_seraph_arena_phase2", 0, 0, "data merge entity @e[type=celestialascent:astral_seraph,limit=1] {Health:600f}");
        step(90, "boss2_astral_seraph_arena_phase3", 0, 0, "data merge entity @e[type=celestialascent:astral_seraph,limit=1] {Health:300f}");
        step(50, "boss2_astral_seraph_arena_during", 0, 0, CameraType.FIRST_PERSON, p -> {
            cmd(p, "summon armor_stand 0 200 2 {Rotation:[0f,0f]}");
            seraphForce(p, "crystal_choir");
        });
        step(175, "boss2_astral_seraph_arena_after", 0, 0, CameraType.FIRST_PERSON, p -> {
            cmd(p, "kill @e[type=minecraft:armor_stand]");
            cmd(p, "kill @e[type=celestialascent:astral_seraph]");
        });
        step(30, "boss2_astral_seraph_stage_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
            aiStage(p, "grass_block", 6000);
            cmd(p, "kill @e[type=celestialascent:warning_zone]");
            cmd(p, "kill @e[type=celestialascent:crystal_warden]");
            cmd(p, seraph);
            look(p, 0, 202, -5, 0, 204, 10);
        });
        step(22, "boss2_astral_seraph_stage2", 0, 0, "data merge entity @e[type=celestialascent:astral_seraph,limit=1] {Health:600f}");
        step(80, "boss2_astral_seraph_stage2_end", 0, 0, CameraType.FIRST_PERSON, p -> {});
    }

    // ------------------------------------------------------------------ the Astral Seraph's full tour (Bosses 2.0, stage b)

    /** The camera of the seraph's close shots: in front of it, a little to its right, at its chest (it hovers at AS_Y). */
    private static void seraphClose(ServerPlayer p) {
        look(p, -3.5, 207.0, 2.5, 0, 206.6, AS_Z);
    }

    /**
     * The camera of the seraph's shots under a title card (the intro, the stage changes, the death): in front of it,
     * lower and looking a little below it, so the seraph hovers in the upper part of the view, clear of the card (and its
     * fall stays in view).
     */
    private static void seraphCard(ServerPlayer p) {
        look(p, -3, 203.4, -0.5, 0, 202.4, AS_Z);
    }

    /** A seraph for the scene shots: stage {@code phase}, no intro, hovering at its place facing the camera. */
    private static void seraphSceneSetup(ServerPlayer p, int phase, boolean ai) {
        cmd(p, "tick unfreeze");
        aiStage(p, "grass_block", 6000);
        cmd(p, "kill @e[type=celestialascent:warning_zone]");
        cmd(p, "kill @e[type=celestialascent:crystal_warden]");
        cmd(p, "summon celestialascent:astral_seraph " + AS_X + " " + AS_Y + " " + AS_Z + " {Rotation:[180f,0f],PersistenceRequired:1b,IntroDone:1b,Phase:"
                + phase + (ai ? "" : ",NoAI:1b") + "}");
        seraphClose(p);
    }

    /**
     * The intro: the player's Astral Seraph kill is forgotten first (else the showcase player, who defeated every boss,
     * gets the 40-tick veterans' intro without a card). The HUD shots come 56 ticks in (the card fully in, the seraph
     * risen into its proclamation), from below and in front, so the seraph hovers clear above the card; then the intro
     * frozen at clip ticks 4 to 100 ({@code sceneTickOf(INTRO, t)}): in its cocoon of wings, trembling, the cocoon opening
     * (its feathers flying off), settling, back near its hover where the veterans' intro ends (40), rising and proclaiming.
     */
    private static void seraphIntroShots() {
        for (String sfx : new String[]{"", "_de"}) {
            step(40, "hud_boss2_astral_seraph_intro" + sfx + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
                cmd(p, "tick unfreeze");
                aiStage(p, "grass_block", 6000);
                cmd(p, "kill @e[type=celestialascent:warning_zone]");
                forgetKill(p, "astral_seraph");
                if (sfx.equals("_de")) client(() -> {
                    if (languageBefore == null) languageBefore = Minecraft.getInstance().options.languageCode;
                    language("de_de");
                });
                seraphCard(p);
            });
            step(56, "hud_boss2_astral_seraph_intro" + sfx, 0, 0, CameraType.FIRST_PERSON, p -> {
                cmd(p, "summon celestialascent:astral_seraph " + AS_X + " " + AS_Y + " " + AS_Z + " {Rotation:[180f,0f],PersistenceRequired:1b}");
                seraphCard(p);
            });
        }
        STEPS.add(new Step(10, p -> client(() -> {
            if (languageBefore != null) language(languageBefore);
            languageBefore = null;
        }), null, 0, 0, CameraType.FIRST_PERSON));
        for (int t : new int[]{4, 12, 17, 24, 40, 60, 80, 100}) {
            step(20, "boss2_astral_seraph_intro_t" + t + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
                cmd(p, "tick unfreeze");
                aiStage(p, "grass_block", 6000);
                forgetKill(p, "astral_seraph");
                seraphCard(p);
            });
            step(t + FROZEN_MARGIN, "boss2_astral_seraph_intro_t" + t, 0, 0, CameraType.FIRST_PERSON, p -> {
                cmd(p, "summon celestialascent:astral_seraph " + AS_X + " " + AS_Y + " " + AS_Z + " {Rotation:[180f,0f],PersistenceRequired:1b}");
                cmd(p, "tick freeze");
                var s = seraph(p);
                // The intro starts on the seraph's first tick; its clip tick t shows sceneTickOf(INTRO, t) ticks later.
                if (s != null) cmd(p, "tick step " + (1 + s.sceneTickOf(com.celestialascent.boss.BossScene.INTRO, t)));
            });
        }
        STEPS.add(new Step(5, Showcase::restoreKills, null, 0, 0, CameraType.FIRST_PERSON)); // the kill back
    }

    /**
     * The scenes, frozen at their moments in clip ticks ({@link CelestialBoss#sceneTickOf}; earlier frames are hidden by
     * the stage change's burst), seen from below its card: stage 2 at 10 (curled in its wings as the veil wings grow), 18
     * (burst open), 30 (a beat) and 56 (settling); stage 3 at 10 (rearing up), 16 (arms to the sky), 24 (commanding) and
     * 34 (a great beat); the stagger at 4,
     * 12, 26 and 42; the death at 24 (shuddering), 60 (its wings failed), 99 (dissolving) and, cinematic only, 46 (the
     * middle pair failing) and 84 (fallen); then the same three with cinematic scenes off (the plain 80-tick death plays
     * the clip at 1.75). The health change or hit takes effect on the seraph's next tick, hence one tick more of /tick step.
     * The seraph hovers 5 blocks up: its fall stays clear of the ground.
     */
    private static void seraphSceneShots() {
        // The camera is a spectator here: the stage change's shockwave pushes every other player back.
        int[][] stages = {{1, 10}, {1, 18}, {1, 30}, {1, 56}, {2, 10}, {2, 16}, {2, 24}, {2, 34}};
        for (int[] st : stages) {
            int to = st[0], t = st[1];
            String shot = "boss2_astral_seraph_phase" + (to + 1) + "_t" + t;
            step(30, shot + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
                seraphSceneSetup(p, to - 1, true);
                seraphCard(p);
                cmd(p, "gamemode spectator");
            });
            step(t + FROZEN_MARGIN, shot, 0, 0, CameraType.FIRST_PERSON, p -> {
                cmd(p, "data merge entity @e[type=celestialascent:astral_seraph,limit=1] {Health:" + (to == 1 ? 600 : 300) + "f}");
                cmd(p, "tick freeze");
                var s = seraph(p);
                if (s != null) cmd(p, "tick step " + (1 + s.sceneTickOf(com.celestialascent.boss.BossScene.TRANSITION, t)));
            });
        }
        step(5, null, 0, 0, "gamemode creative");
        for (int t : new int[]{4, 12, 26, 42}) {
            String shot = "boss2_astral_seraph_stagger" + (t == 12 ? "" : "_t" + t);
            step(30, shot + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> seraphSceneSetup(p, 0, true));
            step(t + FROZEN_MARGIN, shot, 0, 0, CameraType.FIRST_PERSON, p -> {
                int lag = 0;
                for (CelestialBoss b : p.serverLevel().getEntitiesOfClass(CelestialBoss.class, p.getBoundingBox().inflate(32))) {
                    b.hurt(b.damageSources().indirectMagic(p, p), (float) (0.07 * b.effectiveMaxHealth())); // past its armor
                    b.addPoise(CelestialBoss.POISE_SHARE);
                    lag = b.clipLag();
                }
                cmd(p, "tick freeze");
                cmd(p, "tick step " + (t + 1 + lag));
            });
        }
        seraphDeathShots("", new String[]{"death_1", "death_2", "death_3", "death_t46", "death_t84"}, new int[]{24, 60, 99, 46, 84});
        STEPS.add(new Step(5, p -> {
            if (scenesBefore == null) scenesBefore = com.celestialascent.core.ModConfig.CINEMATIC_SCENES.get();
            com.celestialascent.core.ModConfig.CINEMATIC_SCENES.set(false);
        }, null, 0, 0, CameraType.FIRST_PERSON));
        seraphDeathShots("_plain", new String[]{"death_1", "death_2", "death_3"}, new int[]{24, 60, 99});
        STEPS.add(new Step(5, p -> {
            cmd(p, "tick unfreeze");
            if (scenesBefore != null) com.celestialascent.core.ModConfig.CINEMATIC_SCENES.set(scenesBefore);
            scenesBefore = null;
        }, null, 0, 0, CameraType.FIRST_PERSON));
        // Stage 3 from in front at eye height, as the stage-2 shots in seraphArenaShots: the crown wings and the crystal
        // halo growing in, then settled.
        step(30, "boss2_astral_seraph_stage3_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
            seraphSceneSetup(p, 1, true);
            look(p, 0, 202, -5, 0, 204, AS_Z);
        });
        step(22, "boss2_astral_seraph_stage3", 0, 0, "data merge entity @e[type=celestialascent:astral_seraph,limit=1] {Health:300f}");
        step(80, "boss2_astral_seraph_stage3_end", 0, 0, CameraType.FIRST_PERSON, p -> {});
    }

    /** The death at these clip ticks, each frozen on the DEATH tick that shows it ({@link CelestialBoss#sceneTickOf}). */
    private static void seraphDeathShots(String suffix, String[] names, int[] at) {
        for (int k = 0; k < names.length; k++) {
            int t = at[k];
            String shot = "boss2_astral_seraph_" + names[k] + suffix;
            step(30, shot + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
                seraphSceneSetup(p, 0, true);
                seraphCard(p); // under the DEFEATED card, its fall in view
            });
            step(t + FROZEN_MARGIN, shot, 0, 0, CameraType.FIRST_PERSON, p -> {
                var s = seraph(p);
                cmd(p, "kill @e[type=celestialascent:astral_seraph]");
                cmd(p, "tick freeze");
                if (s != null) cmd(p, "tick step " + s.sceneTickOf(com.celestialascent.boss.BossScene.DEATH, t));
            });
        }
    }

    /**
     * The blends, frame by frame, where a pop would show (the seraph's "main" blends 5 ticks, its halo spinning in the
     * renderer; a clip should still start and end on its neighbours' pose): a stage-3 attack (judgement_beam) starting from
     * idle_p3, 0 (still idle) to 6 ticks after it
     * is forced (the "attack" controller blends 4 ticks); its end back into the loop (72 ticks: from its last ticks to 6
     * after); and the stagger starting, the head turned to the camera (the look fades out over 5 ticks while the stagger
     * clip takes the head over), 0 to 7 ticks.
     */
    private static void seraphBlendShots() {
        seraphSequence("boss2_astral_seraph_blend_start", 2, true, p -> seraphForce(p, "judgement_beam"), 0, new int[]{1, 2, 3, 4, 5, 6});
        seraphSequence("boss2_astral_seraph_blend_end", 2, true, p -> seraphForce(p, "judgement_beam"), 68, new int[]{70, 72, 73, 74, 76, 78});
        seraphSequence("boss2_astral_seraph_blend_stagger", 0, false, p -> {
            for (CelestialBoss b : p.serverLevel().getEntitiesOfClass(CelestialBoss.class, p.getBoundingBox().inflate(32))) {
                b.hurt(b.damageSources().indirectMagic(p, p), (float) (0.07 * b.effectiveMaxHealth())); // past its armor
                b.addPoise(CelestialBoss.POISE_SHARE);
            }
        }, 0, new int[]{1, 2, 3, 4, 5, 7});
        // A stagger and its stage change cutting into light_lances 12 ticks in (its arms raised to the sky).
        Consumer<ServerPlayer> setup = p -> {
            seraphSceneSetup(p, 0, true);
            cmd(p, "summon armor_stand 0 200 3 {Rotation:[0f,0f]}");
        };
        cutSequence("boss2_astral_seraph_blend_stagger_attack", setup, p -> seraphForce(p, "light_lances"), 12, Showcase::staggerHit, false,
                new int[]{1, 2, 3, 4, 6, 8});
        cutSequence("boss2_astral_seraph_blend_scene_attack", setup, p -> seraphForce(p, "light_lances"), 12, Showcase::nextStage, true,
                new int[]{1, 2, 3, 4, 6, 8});
    }

    /**
     * A cut into a running attack, frame by frame (phase 3 round C: the bosses whose halos spin in the renderer blend
     * "main" 5 ticks now): {@code setup} puts the boss (with its AI) and its target in place, the game freezes,
     * {@code force} starts an attack and the game steps {@code mid} ticks into it ({@code <name>_t0}: the attack's pose),
     * then {@code cut} staggers it or starts its stage change; the game steps a tick at a time until the boss is
     * staggered or in its scene ({@code scene}), and {@code <name>_t<k>} are the frames {@code k} ticks after that (its
     * stagger or scene clip shows {@link CelestialBoss#clipLag} after it began, "main" blending from the attack's pose).
     */
    private static void cutSequence(String name, Consumer<ServerPlayer> setup, Consumer<ServerPlayer> force, int mid,
                                    Consumer<ServerPlayer> cut, boolean scene, int[] frames) {
        step(40, name + "_setup", 0, 0, CameraType.FIRST_PERSON, setup);
        step(10, name + "_hold", 0, 0, CameraType.FIRST_PERSON, p -> cmd(p, "tick freeze"));
        step(mid + 12, name + "_t0", 0, 0, CameraType.FIRST_PERSON, p -> {
            force.accept(p);
            cmd(p, "tick step " + mid);
            cutArmed = true;
        });
        int[] stepped = {0};
        step(6, null, 0, 0, CameraType.FIRST_PERSON, p -> { // unnamed: armed by _t0, so a run without these shots cuts nothing
            if (!cutArmed) return;
            cutArmed = false;
            cut.accept(p);
            cutAwait = true;
            stepped[0] = 0;
        });
        for (int i = 0; i < STAGGER_PROBES; i++) {
            STEPS.add(new Step(3, p -> {
                if (!cutAwait) return;
                CelestialBoss b = p.serverLevel().getEntitiesOfClass(CelestialBoss.class, p.getBoundingBox().inflate(48)).stream()
                        .findFirst().orElse(null);
                if (b == null || (scene ? b.inScene() : b.isStaggered())) {
                    cutAwait = false;
                    com.mojang.logging.LogUtils.getLogger().info("[showcase] {}: cut {} ticks after the call", name, stepped[0]);
                } else {
                    cmd(p, "tick step 1");
                    stepped[0]++;
                }
            }, null, 0, 0, CameraType.FIRST_PERSON));
        }
        int[] at = {0};
        for (int k : frames) {
            int from = at[0];
            at[0] = k;
            step(10, name + "_t" + k, 0, 0, CameraType.FIRST_PERSON, p -> {
                cutAwait = false;
                cmd(p, "tick step " + (k - from));
            });
        }
        STEPS.add(new Step(5, p -> cmd(p, "tick unfreeze"), null, 0, 0, CameraType.FIRST_PERSON));
    }

    /** Set by a cut: the probe steps after it step the game a tick at a time until the stagger or the scene begins. */
    private static boolean cutAwait;
    /** Set by a cut sequence's {@code _t0} shot: its unnamed cut step acts only then. */
    private static boolean cutArmed;

    /** A stagger's hit, past the boss's armour (as the blend_stagger shots'). */
    private static void staggerHit(ServerPlayer p) {
        for (CelestialBoss b : p.serverLevel().getEntitiesOfClass(CelestialBoss.class, p.getBoundingBox().inflate(48))) {
            b.setNoAi(false);
            b.hurt(b.damageSources().indirectMagic(p, p), (float) (0.07 * b.effectiveMaxHealth()));
            b.addPoise(CelestialBoss.POISE_SHARE);
        }
    }

    /** The boss's health set into its next stage (by share, whatever its maximum is scaled to): its stage change follows. */
    private static void nextStage(ServerPlayer p) {
        for (CelestialBoss b : p.serverLevel().getEntitiesOfClass(CelestialBoss.class, p.getBoundingBox().inflate(48))) {
            b.setNoAi(false);
            b.setHealth(b.getMaxHealth() * (b.phase() == 0 ? 0.6f : 0.28f));
        }
    }

    /** {@link #frostSequence} for the seraph: one seraph (stage {@code phase}, with its AI) frozen, started, stepped. */
    private static void seraphSequence(String name, int phase, boolean stand, Consumer<ServerPlayer> start, int skip, int[] frames) {
        step(40, name + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
            seraphSceneSetup(p, phase, true);
            if (stand) cmd(p, "summon armor_stand 0 200 3 {Rotation:[0f,0f]}");
        });
        step(10, skip > 0 ? null : name + "_t0", 0, 0, CameraType.FIRST_PERSON, p -> cmd(p, "tick freeze"));
        int[] at = {0};
        for (int k : frames) {
            int from = at[0];
            at[0] = k;
            step(10 + (from == 0 ? skip : 0), name + "_t" + k, 0, 0, CameraType.FIRST_PERSON, p -> {
                if (from == 0) start.accept(p);
                cmd(p, "tick step " + (k - from));
            });
        }
        STEPS.add(new Step(5, p -> cmd(p, "tick unfreeze"), null, 0, 0, CameraType.FIRST_PERSON));
    }

    /**
     * The loops: the three hovers side by side (stage 1, 2, 3 from left to right), each stage's hover alone (with their AI
     * and no target they hover in place, turned to the camera: a seraph without AI keeps its body turned away), and each
     * stage's glide: a seraph circling an armour stand (its attacks on a long cooldown), frozen mid-flight and seen from
     * its side.
     */
    private static void seraphLoopShots() {
        step(50, "boss2_astral_seraph_idles", 0, 0, CameraType.FIRST_PERSON, p -> {
            cmd(p, "tick unfreeze");
            aiStage(p, "grass_block", 6000);
            for (int k = 0; k < 3; k++) {
                // The camera looks south (+z), so its left is +x: stage 1 on the left.
                cmd(p, "summon celestialascent:astral_seraph " + ((1 - k) * 7) + " 203 12 {Rotation:[180f,0f],PersistenceRequired:1b,IntroDone:1b,Phase:" + k + "}");
            }
            look(p, 0, 205, -2, 0, 204.8, 12);
        });
        for (int k = 0; k < 3; k++) {
            int phase = k;
            step(40, "boss2_astral_seraph_idle_p" + (k + 1), 0, 0, CameraType.FIRST_PERSON, p -> seraphSceneSetup(p, phase, true));
        }
        for (int k = 0; k < 3; k++) {
            int phase = k;
            String shot = "boss2_astral_seraph_fly_p" + (k + 1);
            step(10, shot + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
                seraphSceneSetup(p, phase, true);
                cmd(p, "summon armor_stand 0 200 10 {Rotation:[0f,0f]}");
                look(p, 0, 212, -14, 0, 205, 10);
            });
            step(60, null, 0, 0, CameraType.FIRST_PERSON, p -> {
                var s = seraph(p);
                var target = p.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.decoration.ArmorStand.class, p.getBoundingBox().inflate(48))
                        .stream().findFirst().orElse(null);
                if (s == null || target == null) return;
                for (var a : s.moveset()) s.setCooldown(a, 100_000);
                s.setTarget(target);
            });
            step(10, shot, 0, 0, CameraType.FIRST_PERSON, p -> {
                cmd(p, "tick freeze");
                var s = seraph(p);
                if (s == null) return;
                Vec3 v = s.getDeltaMovement();
                Vec3 flat = new Vec3(v.x, 0, v.z).lengthSqr() < 1e-4 ? new Vec3(0, 0, 1) : new Vec3(v.x, 0, v.z).normalize();
                Vec3 side = new Vec3(-flat.z, 0, flat.x);
                double y = s.getY() + 1.7;
                look(p, s.getX() + side.x * 8 + flat.x * 2, y + 0.8, s.getZ() + side.z * 8 + flat.z * 2, s.getX(), y, s.getZ());
            });
            STEPS.add(new Step(5, q -> cmd(q, "tick unfreeze"), null, 0, 0, CameraType.FIRST_PERSON));
        }
    }

    /** An Astral Seraph without AI (no intro), hovering, for Crystal Wardens to belong to. */
    private static CelestialBoss showSeraph(ServerPlayer p, double x, double y, double z, float yaw) {
        CelestialBoss s = com.celestialascent.stars.Stars.SERAPH.get().create(p.serverLevel());
        s.moveTo(x, y, z, yaw, 0);
        s.setYHeadRot(yaw);
        s.setYBodyRot(yaw);
        s.setNoAi(true);
        s.skipIntro();
        s.setPersistenceRequired();
        p.serverLevel().addFreshEntity(s);
        return s;
    }

    /** A Crystal Warden of that seraph without AI, facing {@code yaw}; {@code emerging}: it appears, playing its spawn. */
    private static void showWarden(ServerPlayer p, CelestialBoss seraph, double x, double y, double z, float yaw, boolean emerging) {
        var m = com.celestialascent.stars.Stars.CRYSTAL_WARDEN.get().create(p.serverLevel());
        m.moveTo(x, y, z, yaw, 0);
        m.setYHeadRot(yaw);
        m.setYBodyRot(yaw);
        m.setNoAi(true);
        m.setBoss(seraph);
        if (emerging) m.startEmerging();
        p.serverLevel().addFreshEntity(m);
    }

    /**
     * The Crystal Warden: up close in a front three-quarter view at its own height (a spectator camera, low over the
     * floor), three of them under the seraph for scale, and its spawn, ram and shatter caught mid-way, then at night (its
     * glow). Each belongs to a seraph without AI (else it leaves within a second): the close-ups' seraph hovers behind
     * the camera.
     */
    private static void seraphMinionShots() {
        step(60, "boss2_minion_crystal_warden", 0, 10, CameraType.FIRST_PERSON, p -> {
            aiStage(p, "smooth_quartz", 6000);
            CelestialBoss s = showSeraph(p, 0.5, 205, -24, 0);
            showWarden(p, s, 0.5, 200, 4.5, 158, false);
            cmd(p, "gamemode spectator");
            cmd(p, "tp @s 0.5 200.2 2.4 0 4");
        });
        step(60, "boss2_minion_crystal_warden_group", 0, 7, CameraType.FIRST_PERSON, p -> {
            aiStage(p, "smooth_quartz", 6000);
            CelestialBoss s = showSeraph(p, 0.5, 203, 10.5, 180);
            showWarden(p, s, -2.6, 200, 5.4, 200, false);
            showWarden(p, s, 3.2, 200, 4.9, 158, false);
            showWarden(p, s, 1.0, 200, 3.2, 176, false);
            cmd(p, "gamemode spectator");
            cmd(p, "tp @s 0.5 201.6 -4.2 0 2");
        });
        // Spawn: added already appearing, shot about 0.3 s and 0.6 s in.
        for (int t : new int[]{6, 12}) {
            step(t, "boss2_minion_crystal_warden_spawn_t" + t, 0, 8, CameraType.FIRST_PERSON, p -> {
                aiStage(p, "smooth_quartz", 6000);
                CelestialBoss s = showSeraph(p, 0.5, 205, -24, 0);
                showWarden(p, s, 0.5, 200, 4.5, 160, true);
                cmd(p, "gamemode spectator");
                cmd(p, "tp @s 0.5 200.2 2.2 0 4");
            });
        }
        // The ram at its tell (drawn back), then at the impact. The waits allow for the trigger's way to the client.
        step(30, "boss2_minion_crystal_warden_swing_setup", 0, 8, CameraType.FIRST_PERSON, p -> {
            aiStage(p, "smooth_quartz", 6000);
            CelestialBoss s = showSeraph(p, 0.5, 205, -24, 0);
            showWarden(p, s, 0.5, 200, 4.5, 125, false);
            cmd(p, "gamemode spectator");
            cmd(p, "tp @s 0.5 200.2 2.0 0 4");
        });
        step(8, "boss2_minion_crystal_warden_swing", 0, 8, CameraType.FIRST_PERSON,
                p -> forShardlings(p, m -> m.triggerAnim("attack", "attack")));
        step(30, "boss2_minion_crystal_warden_swing_end", 0, 8, CameraType.FIRST_PERSON, p -> {});
        step(11, "boss2_minion_crystal_warden_swing_impact", 0, 8, CameraType.FIRST_PERSON,
                p -> forShardlings(p, m -> m.triggerAnim("attack", "attack")));
        // The shatter, about 0.4 s after the killing blow.
        step(30, "boss2_minion_crystal_warden_shatter_setup", 0, 8, CameraType.FIRST_PERSON, p -> {
            aiStage(p, "smooth_quartz", 6000);
            CelestialBoss s = showSeraph(p, 0.5, 205, -24, 0);
            showWarden(p, s, 0.5, 200, 4.5, 145, false);
            cmd(p, "gamemode spectator");
            cmd(p, "tp @s 0.5 200.2 2.0 0 4");
        });
        step(9, "boss2_minion_crystal_warden_shatter", 0, 8, CameraType.FIRST_PERSON, p -> forShardlings(p, m -> m.kill()));
        step(60, "boss2_minion_crystal_warden_night", 0, 7, CameraType.FIRST_PERSON, p -> {
            aiStage(p, "smooth_quartz", 18000);
            CelestialBoss s = showSeraph(p, 0.5, 203, 10.5, 180);
            showWarden(p, s, -2.6, 200, 5.4, 200, false);
            showWarden(p, s, 3.2, 200, 4.9, 158, false);
            showWarden(p, s, 1.0, 200, 3.2, 176, false);
            cmd(p, "gamemode spectator");
            cmd(p, "tp @s 0.5 201.6 -4.2 0 2");
        });
        STEPS.add(new Step(5, p -> {
            cmd(p, "gamemode creative");
            cmd(p, "time set 6000");
            discardBosses(p);
        }, null, 0, 0, CameraType.FIRST_PERSON));
    }

    // ------------------------------------------------------------------ the Nebula Leviathan (Bosses 2.0, stage a)

    /** Where the leviathan hovers for its shots: over the stage, four blocks up (its hover height over its target). */
    private static final double LV_X = 0, LV_Y = 204, LV_Z = 10;
    /** The latest impact tick of a leviathan attack (devour), so a frozen shot waits long enough for its /tick step. */
    private static final int LV_LATEST_IMPACT = 50;
    /** The arena shots' island: its middle (x, z), the y of its top, its radius. */
    private static final int LV_ISLAND_X = 0, LV_ISLAND_Z = 6, LV_ISLAND_TOP = 199;
    private static final double LV_ISLAND_R = 13;

    /**
     * The Nebula Leviathan's mechanics and its full tour (stage b: {@link #leviathanTour}): every attack frozen two ticks before
     * its impact (the zones nearly full), on its impact tick and at moments after it (the breath's pulses, the coil's lap,
     * star waves, the burrow under the ground and its burst, the devour's inhale, the tide's waves); at a flier (a
     * floating stand 8 blocks up); the arena on a floating island like its sanctum, before, at stage 2, at stage 3 (its
     * rim broken away), during and after the death (it must match "before"), the stage change to stage 3 at eye height,
     * and the rim's rifts without arena edits; and the Starling up close, under the leviathan, spawning, biting and dying.
     * Every step is named boss2_nebula_leviathan_* or boss2_minion_starling*, so
     * -PshowcaseOnly="boss2_(nebula_leviathan|minion_starling).*" runs exactly these.
     */
    private static void leviathanShots() {
        // {attack, phase, target, wide frames (ticks after the impact; -2: the zones), close frames}
        Object[][] attacks = {
                {"void_bite", 0, "stand", new int[]{-2, 2}, new int[]{0, -4, -8}},
                {"nebula_breath", 0, "stand", new int[]{-2, 6, 18}, new int[]{0, -4, 12}},
                {"coil", 0, "stand", new int[]{-2, 6, 18}, new int[]{0, -8, 12}},
                {"tail_whip", 0, "stand", new int[]{-2, 1}, new int[]{0, -6, 2}},
                {"star_rain", 1, "stand", new int[]{-2, 1, 13}, new int[]{0, -12}},
                {"burrow_dive", 1, "stand_far", new int[]{-12, -2, 1, 4}, new int[]{0, -24, 4}},
                {"starspawn", 1, "stand", new int[]{-2, 8}, new int[]{0, -4}},
                {"devour", 2, "stand", new int[]{-30, -2, 1}, new int[]{0, -20, 3}},
                {"gravity_tide", 2, "stand", new int[]{-2, 10, 30, 49}, new int[]{0, 19, 28}},
        };
        for (Object[] a : attacks) {
            for (int frame : (int[]) a[3]) leviathanAttackShot((String) a[0], (Integer) a[1], (String) a[2], frame, false, "");
            for (int frame : (int[]) a[4]) leviathanAttackShot((String) a[0], (Integer) a[1], (String) a[2], frame, true, "");
        }
        // A flier (a floating stand 8 blocks up): the bite's circle at its height and the lunge up to it, the breath's
        // cone in the air at it, the burrow bursting up through a circle at its height.
        leviathanAttackShot("void_bite", 0, "flier", -2, false, "_flier");
        leviathanAttackShot("void_bite", 0, "flier", 0, false, "_flier");
        leviathanAttackShot("nebula_breath", 0, "flier", 6, false, "_flier");
        leviathanAttackShot("coil", 0, "flier", 6, false, "_flier");
        leviathanAttackShot("burrow_dive", 1, "flier", 1, false, "_flier");
        leviathanArenaShots();
        leviathanMinionShots();
        // Stage b: the intro, the scenes, the death (cinematic and plain), the blends and the loops.
        leviathanTour();
        leviathanFxShots(); // stage c: its real effects
        STEPS.add(new Step(5, p -> {
            cmd(p, "tick unfreeze");
            cmd(p, "gamerule mobGriefing true");
            discardBosses(p);
        }, null, 0, 0, CameraType.FIRST_PERSON));
    }

    // ------------------------------------------------------------------ the Nebula Leviathan's real effects (Bosses 2.0, stage c)

    /**
     * The leviathan's real effects (Fx 2.0), at night on its island over the void (a few by day): each attack at its key
     * moments (the bite's snap; the breath's jet and cloud; the coil's wall and squeezes; the tail's sweep; the stars'
     * streaks, landing and fragments; the burrow's plunge and burst; the devour's vortex and swallow; the tide's pull,
     * push and crush), a few from a fighter's eyes; the stage change to stage 3 (its ring, its flare, the rim's rock
     * falling into the void); the rifts (arena edits refused); the death's stardust. Every step is named
     * boss2_nebula_leviathan_fx_*, so -PshowcaseOnly="boss2_nebula_leviathan_fx.*" runs exactly these.
     */
    private static void leviathanFxShots() {
        double[] wide = {-15, 211, -9, 0, 202, 6}, eye = {-5, 200, -2, 0, 202.5, 6}, above = {-21, 224, -14, 0, 199, 6};
        double[] tideCam = {-16, 214, -10, 0, 200, 8}, low = {-11, 203.5, -4, 0, 201.5, 4};
        leviathanFxShot("bite_t0", "void_bite", 0, "stand", 0, true, wide);
        leviathanFxShot("bite_eye", "void_bite", 0, "stand", 1, true, eye);
        leviathanFxShot("breath_m2", "nebula_breath", 0, "stand", -2, true, low);
        leviathanFxShot("breath_t6", "nebula_breath", 0, "stand", 6, true, low);
        leviathanFxShot("breath_t20", "nebula_breath", 0, "stand", 20, true, wide);
        leviathanFxShot("breath_eye", "nebula_breath", 0, "stand", 8, true, eye);
        leviathanFxShot("coil_m4", "coil", 0, "stand", -4, true, wide);
        leviathanFxShot("coil_t1", "coil", 0, "stand", 1, true, wide);
        leviathanFxShot("coil_eye", "coil", 0, "stand", 13, true, eye);
        leviathanFxShot("tail_t1", "tail_whip", 0, "stand", 1, true, wide);
        leviathanFxShot("stars_m3", "star_rain", 1, "stand", -3, true, above);
        leviathanFxShot("stars_t0", "star_rain", 1, "stand", 0, true, above);
        leviathanFxShot("stars_t3", "star_rain", 1, "stand", 3, true, wide);
        leviathanFxShot("stars_eye", "star_rain", 1, "stand", -1, true, eye);
        leviathanFxShot("stars_day", "star_rain", 1, "stand", 0, false, wide);
        leviathanFxShot("burrow_plunge", "burrow_dive", 1, "stand_far", -22, true, wide);
        leviathanFxShot("burrow_t0", "burrow_dive", 1, "stand_far", 0, true, wide);
        leviathanFxShot("burrow_t4", "burrow_dive", 1, "stand_far", 4, true, eye);
        leviathanFxShot("starspawn_t2", "starspawn", 1, "stand", 2, true, wide);
        leviathanFxShot("devour_m36", "devour", 2, "stand", -36, true, wide);
        leviathanFxShot("devour_m10", "devour", 2, "stand", -10, true, wide);
        leviathanFxShot("devour_t1", "devour", 2, "stand", 1, true, wide);
        leviathanFxShot("devour_eye", "devour", 2, "stand", -14, true, eye);
        leviathanFxShot("tide_t4", "gravity_tide", 2, "stand", 4, true, tideCam);
        leviathanFxShot("tide_t20", "gravity_tide", 2, "stand", 20, true, tideCam);
        leviathanFxShot("tide_t26", "gravity_tide", 2, "stand", 26, true, tideCam);
        leviathanFxShot("tide_eye", "gravity_tide", 2, "stand", 8, true, eye);
        leviathanFxShot("tide_day", "gravity_tide", 2, "stand", 26, false, tideCam);
        // In the Fallen Stars, its own dimension (its sky, its fixed night): the stars falling; at eye level.
        leviathanFxShot("fallen_stars_t0", "star_rain", 1, "stand", 0, true, above, true);
        leviathanFxShot("fallen_stars_eye", "star_rain", 1, "stand", -1, true, eye, true);
        // The change to stage 3 at night, from above (the island's rim breaking away) and under the card.
        int[][] stages = {{4, 0}, {com.celestialascent.stars.NebulaLeviathan.PHASE_FLARE + 4, 1}, {com.celestialascent.stars.NebulaLeviathan.RIM_START + 6, 0},
                {com.celestialascent.stars.NebulaLeviathan.RIM_START + 12, 0}};
        for (int[] st : stages) {
            int t = st[0];
            boolean card = st[1] == 1;
            String shot = "boss2_nebula_leviathan_fx_phase3_t" + t + (card ? "_card" : "");
            step(30, shot + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
                cmd(p, "tick unfreeze");
                leviathanFxStage(p, true);
                cmd(p, "summon celestialascent:nebula_leviathan " + LV_X + " 204 " + LV_Z + " {Rotation:[180f,0f],PersistenceRequired:1b,IntroDone:1b,Phase:1}");
                if (card) leviathanCard(p);
                else if (t >= com.celestialascent.stars.NebulaLeviathan.RIM_START) look(p, -20, 204, -16, 0, 186, 6); // the island high in
                    // the frame, its rim's rock breaking off over the stage card
                else look(p, -22, 222, -16, 0, 199, 6);
                cmd(p, "gamemode spectator");
            });
            step(t + FROZEN_MARGIN, shot, 0, 0, CameraType.FIRST_PERSON, p -> {
                cmd(p, "data merge entity @e[type=celestialascent:nebula_leviathan,limit=1] {Health:300f}");
                cmd(p, "tick freeze");
                var s = p.serverLevel().getEntitiesOfClass(com.celestialascent.stars.NebulaLeviathan.class, p.getBoundingBox().inflate(48))
                        .stream().findFirst().orElse(null);
                if (s != null) cmd(p, "tick step " + (1 + s.sceneTickOf(com.celestialascent.boss.BossScene.TRANSITION, t)));
            });
        }
        step(5, null, 0, 0, "gamemode creative");
        // Arena edits refused (mob griefing off): the rim's rifts, swirls of nebula on its edge.
        step(30, "boss2_nebula_leviathan_fx_rifts_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
            cmd(p, "tick unfreeze");
            leviathanFxStage(p, true);
            cmd(p, "gamerule mobGriefing false");
            cmd(p, "summon celestialascent:nebula_leviathan " + LV_X + " 204 " + LV_Z + " {Rotation:[180f,0f],PersistenceRequired:1b,IntroDone:1b,Phase:1}");
            look(p, -21, 224, -14, 0, 199, 6);
        });
        step(100, "boss2_nebula_leviathan_fx_rifts", 0, 0, "data merge entity @e[type=celestialascent:nebula_leviathan,limit=1] {Health:300f}");
        step(5, null, 0, 0, "gamerule mobGriefing true");
        // The death's stardust at night, under its card, as its parts unravel and as its head goes.
        int[] unravel = {com.celestialascent.stars.NebulaLeviathan.DEATH_UNRAVEL.get(3) + 2, com.celestialascent.stars.NebulaLeviathan.DEATH_UNRAVEL.getLast() + 3};
        for (int t : unravel) {
            String shot = "boss2_nebula_leviathan_fx_death_t" + t;
            step(30, shot + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
                cmd(p, "tick unfreeze");
                leviathanFxStage(p, true);
                cmd(p, "summon celestialascent:nebula_leviathan " + LV_X + " 204 " + LV_Z + " {Rotation:[180f,0f],PersistenceRequired:1b,IntroDone:1b}");
                leviathanCard(p);
            });
            step(t + FROZEN_MARGIN, shot, 0, 0, CameraType.FIRST_PERSON, p -> {
                var s = p.serverLevel().getEntitiesOfClass(com.celestialascent.stars.NebulaLeviathan.class, p.getBoundingBox().inflate(48))
                        .stream().findFirst().orElse(null);
                cmd(p, "kill @e[type=celestialascent:nebula_leviathan]");
                cmd(p, "tick freeze");
                if (s != null) cmd(p, "tick step " + s.sceneTickOf(com.celestialascent.boss.BossScene.DEATH, t));
            });
        }
        step(5, null, 0, 0, CameraType.FIRST_PERSON, p -> {
            cmd(p, "tick unfreeze");
            fxWorld(p, false);
            cmd(p, "time set 6000");
        });
    }

    /** The stage of the leviathan's effect shots: its island over the void, at night or by day. */
    private static void leviathanFxStage(ServerPlayer p, boolean night) {
        leviathanFxStage(p, night, false);
    }

    /** {@link #leviathanFxStage(ServerPlayer, boolean)} in the Fallen Stars ({@link #fxWorld}) or in the overworld. */
    private static void leviathanFxStage(ServerPlayer p, boolean night, boolean fallen) {
        fxWorld(p, fallen);
        leviathanIsland(p);
        cmd(p, "time set " + (night ? 18000 : 6000));
    }

    /**
     * One leviathan attack frozen {@code frame} ticks after its impact (negative: before it) on its island, at night or
     * by day, seen from {@code cam} (the feet, then the point looked at); its target an armour stand ("stand": 7 blocks in
     * front of it; "stand_far": 11).
     */
    private static void leviathanFxShot(String tag, String id, int phase, String target, int frame, boolean night, double[] cam) {
        leviathanFxShot(tag, id, phase, target, frame, night, cam, false);
    }

    /** {@link #leviathanFxShot(String, String, int, String, int, boolean, double[])} in the Fallen Stars if {@code fallen}. */
    private static void leviathanFxShot(String tag, String id, int phase, String target, int frame, boolean night, double[] cam, boolean fallen) {
        String shot = "boss2_nebula_leviathan_fx_" + tag;
        step(40, shot + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
            cmd(p, "tick unfreeze");
            leviathanFxStage(p, night, fallen);
            cmd(p, "summon celestialascent:nebula_leviathan " + LV_X + " " + LV_Y + " " + LV_Z
                    + " {Rotation:[180f,0f],PersistenceRequired:1b,IntroDone:1b,Phase:" + phase + "}");
            cmd(p, "summon armor_stand 0 200 " + (target.equals("stand_far") ? "-1" : "3") + " {Rotation:[0f,0f]}");
            look(p, cam[0], cam[1], cam[2], cam[3], cam[4], cam[5]);
        });
        step(Math.max(25, LV_LATEST_IMPACT + 1 + frame + 10 + Math.max(0, frame) / 5), shot, 0, 0, CameraType.FIRST_PERSON, p -> {
            CelestialBoss s = leviathanForce(p, id);
            if (s == null) return;
            cmd(p, "tick freeze");
            cmd(p, "tick step " + (s.attack(id).impactTick() + 1 + frame));
        });
    }

    /**
     * Forces one of the leviathan's attacks on the armour stand around it, its other attacks on a long cooldown (so a frame
     * long after the impact shows that attack alone); the leviathan, or null.
     */
    private static CelestialBoss leviathanForce(ServerPlayer p, String id) {
        var s = p.serverLevel().getEntitiesOfClass(com.celestialascent.stars.NebulaLeviathan.class, p.getBoundingBox().inflate(48))
                .stream().findFirst().orElse(null);
        var target = p.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.decoration.ArmorStand.class, p.getBoundingBox().inflate(48))
                .stream().findFirst().orElse(null);
        if (s == null || target == null) return null;
        for (var a : s.moveset()) s.setCooldown(a, 100_000);
        s.setTarget(target);
        s.forceAttack(id, target);
        return s;
    }

    /**
     * One leviathan attack frame: a fresh stage (grass), the leviathan in {@code phase} hovering over it and an armour
     * stand to aim at ("stand", "stand_far" farther away, "flier": a floating stand with an elytra 8 blocks up), then the
     * attack forced and the game frozen {@code frame} ticks after its impact (2 before: the zones nearly full).
     */
    private static void leviathanAttackShot(String id, int phase, String target, int frame, boolean close, String tag) {
        String shot = "boss2_nebula_leviathan_" + id + tag + (close ? (frame == 0 ? "_impact" : frame < 0 ? "_pose_m" + -frame : "_pose_t" + frame)
                : frame < 0 ? (frame == -2 ? "" : "_m" + -frame) : "_t" + frame);
        step(40, shot + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
            cmd(p, "tick unfreeze");
            aiStage(p, "grass_block", 6000);
            cmd(p, "kill @e[type=celestialascent:warning_zone]");
            cmd(p, "kill @e[type=celestialascent:starling]");
            cmd(p, "summon celestialascent:nebula_leviathan " + LV_X + " " + LV_Y + " " + LV_Z
                    + " {Rotation:[180f,0f],PersistenceRequired:1b,IntroDone:1b,Phase:" + phase + "}");
            switch (target) {
                case "stand_far" -> cmd(p, "summon armor_stand 0 200 -1 {Rotation:[0f,0f]}");
                case "flier" -> cmd(p, "summon armor_stand 0 208 2 {NoGravity:1b,ShowArms:1b,Rotation:[180f,0f],"
                        + "ArmorItems:[{id:\"minecraft:iron_boots\",count:1},{id:\"minecraft:iron_leggings\",count:1},"
                        + "{id:\"minecraft:elytra\",count:1},{id:\"minecraft:iron_helmet\",count:1}]}");
                default -> cmd(p, "summon armor_stand 0 200 3 {Rotation:[0f,0f]}");
            }
            boolean big = id.equals("star_rain") || id.equals("starspawn");
            if (target.equals("flier")) look(p, -16, 213, -8, 0, 206, 5);
            else if (!close && (id.equals("devour") || id.equals("gravity_tide"))) look(p, -13, 211, -5, 0, 200, 8); // within the particles' 32 blocks
            else if (id.equals("burrow_dive") && !close) look(p, -18, 212, -12, 0, 199, 4);   // the ground it swims under
            else if (close && id.equals("burrow_dive")) look(p, -9, 201.6, -2, 0, 200.5, 3);
            else if (close) look(p, -7, 201.6, 1, 0, 203.5, LV_Z);                // a fighter's eye, up at it
            else if (big) look(p, -20, 222, -12, 0, 200, 8);
            else look(p, -15, 213, -7, 0, 201, 6);
        });
        // A long /tick step can run behind the client's count: a fifth of the frame more for frames long after the impact.
        step(Math.max(25, LV_LATEST_IMPACT + 1 + frame + 10 + Math.max(0, frame) / 5), shot, 0, 0, CameraType.FIRST_PERSON, p -> {
            CelestialBoss s = leviathanForce(p, id);
            if (s == null) return;
            cmd(p, "tick freeze");
            cmd(p, "tick step " + (s.attack(id).impactTick() + 1 + frame));
        });
    }

    /**
     * A floating island like the leviathan's sanctum in the air over the stage (which is taken away): a disc of radius
     * {@link #LV_ISLAND_R}, its top of starstone bricks with rings of purple glass, a rim of starlit starstone, an amethyst
     * dais in the middle; under it an upturned cone of starstone, 3 blocks thick at the rim, 11 in the middle.
     */
    private static void leviathanIsland(ServerPlayer p) {
        cmd(p, "tick unfreeze");                               // after a frozen attack frame (a filtered run starts here)
        discardBosses(p);
        cmd(p, "kill @e[type=minecraft:armor_stand]");
        cmd(p, "kill @e[type=celestialascent:warning_zone]");
        cmd(p, "kill @e[type=celestialascent:starling]");
        cmd(p, "fill -24 199 -12 24 212 24 minecraft:air");    // the stage (a fill takes at most 32768 blocks)
        cmd(p, "fill -14 170 -8 14 198 20 minecraft:air");     // the void under the island
        var level = p.serverLevel();
        int r = (int) Math.ceil(LV_ISLAND_R);
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                double d = Math.hypot(dx, dz);
                if (d > LV_ISLAND_R + 0.5) continue;
                int thick = 3 + (int) (Math.pow(Math.max(0, 1 - d / (LV_ISLAND_R + 1)), 0.7) * 8);
                net.minecraft.world.level.block.state.BlockState top = d > LV_ISLAND_R - 1
                        ? com.celestialascent.stars.Stars.STARLIT_STARSTONE.get().defaultBlockState()
                        : ((int) d % 5 == 0 && d > 2.5) ? net.minecraft.world.level.block.Blocks.PURPLE_STAINED_GLASS.defaultBlockState()
                        : com.celestialascent.stars.Stars.STARSTONE_BRICKS.get().defaultBlockState();
                if (Math.abs(dx) <= 2 && Math.abs(dz) <= 2) top = net.minecraft.world.level.block.Blocks.AMETHYST_BLOCK.defaultBlockState();
                for (int k = 0; k < thick; k++) {
                    net.minecraft.core.BlockPos at = new net.minecraft.core.BlockPos(LV_ISLAND_X + dx, LV_ISLAND_TOP - k, LV_ISLAND_Z + dz);
                    level.setBlock(at, k == 0 ? top : com.celestialascent.stars.Stars.STARSTONE.get().defaultBlockState(), 2);
                }
            }
        }
        cmd(p, "time set 6000");
    }

    /**
     * The arena on the island, from above: before the fight, at stage 2, at stage 3 (its rim broken away into the void),
     * during (the tide forced on a stand) and after the death scene (it must match "before"); then the change to stage 3
     * from in front at eye height, about a second in (the rim falling away); and the rim's rifts when arena edits are
     * refused (mob griefing off). The leviathan's attribute health is capped at 1024 (the rest is damage resistance), so
     * 600 and 300 are its stages 2 and 3.
     */
    private static void leviathanArenaShots() {
        String lev = "summon celestialascent:nebula_leviathan " + LV_ISLAND_X + " 204 " + LV_ISLAND_Z
                + " {Rotation:[180f,0f],PersistenceRequired:1b,IntroDone:1b}";
        step(50, "boss2_nebula_leviathan_arena_before", 0, 0, CameraType.FIRST_PERSON, p -> {
            cmd(p, "tick unfreeze");
            leviathanIsland(p);
            cmd(p, lev);
            look(p, -26, 226, -22, 0, 196, 6);
        });
        step(60, "boss2_nebula_leviathan_arena_phase2", 0, 0, "data merge entity @e[type=celestialascent:nebula_leviathan,limit=1] {Health:600f}");
        step(90, "boss2_nebula_leviathan_arena_phase3", 0, 0, "data merge entity @e[type=celestialascent:nebula_leviathan,limit=1] {Health:300f}");
        step(60, "boss2_nebula_leviathan_arena_during", 0, 0, CameraType.FIRST_PERSON, p -> {
            cmd(p, "summon armor_stand 0 200 2 {Rotation:[0f,0f]}");
            leviathanForce(p, "gravity_tide");
        });
        step(175, "boss2_nebula_leviathan_arena_after", 0, 0, CameraType.FIRST_PERSON, p -> {
            cmd(p, "kill @e[type=minecraft:armor_stand]");
            cmd(p, "kill @e[type=celestialascent:nebula_leviathan]");
        });
        step(40, "boss2_nebula_leviathan_stage3_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
            leviathanIsland(p);
            cmd(p, lev);
            look(p, -3, 202.8, 0, 2, 200.5, 18);                     // on the island, toward its far rim
        });
        step(24, "boss2_nebula_leviathan_stage3", 0, 0, "data merge entity @e[type=celestialascent:nebula_leviathan,limit=1] {Health:300f}");
        step(60, "boss2_nebula_leviathan_stage3_end", 0, 0, CameraType.FIRST_PERSON, p -> {});
        step(40, "boss2_nebula_leviathan_rifts_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
            leviathanIsland(p);
            cmd(p, "gamerule mobGriefing false");
            cmd(p, lev);
            look(p, -26, 226, -22, 0, 196, 6);
        });
        step(40, "boss2_nebula_leviathan_arena_rifts", 0, 0, "data merge entity @e[type=celestialascent:nebula_leviathan,limit=1] {Health:300f}");
        step(40, "boss2_nebula_leviathan_arena_rifts_close", 0, 0, CameraType.FIRST_PERSON, p -> {
            cmd(p, "gamerule mobGriefing true");
            look(p, -12, 205, -10, -6, 199, -2);
        });
        STEPS.add(new Step(5, p -> {
            discardBosses(p);
            cmd(p, "fill -14 170 -8 14 198 20 minecraft:air");
        }, null, 0, 0, CameraType.FIRST_PERSON));
    }

    // ------------------------------------------------------------------ the Nebula Leviathan's full tour (Bosses 2.0, stage b)

    /** The leviathan near the camera player, or null. */
    private static com.celestialascent.stars.NebulaLeviathan leviathan(ServerPlayer p) {
        return p.serverLevel().getEntitiesOfClass(com.celestialascent.stars.NebulaLeviathan.class, p.getBoundingBox().inflate(48))
                .stream().findFirst().orElse(null);
    }

    /** The camera of the leviathan's close shots: in front of it, to its right, at its head's height (it hovers at LV_Y). */
    private static void leviathanClose(ServerPlayer p) {
        look(p, -6.5, 206.0, 1.5, 0, 205.0, LV_Z + 1);
    }

    /**
     * The camera of the leviathan's shots under a title card (the intro, the stage changes, the death): in front of it,
     * lower and looking a little below it, so it hovers in the upper part of the view, clear of the card, its long body
     * seen at an angle.
     */
    private static void leviathanCard(ServerPlayer p) {
        look(p, -9, 201.0, 1.0, 0, 202.0, LV_Z + 2);
    }

    /**
     * The leviathan's yaw for the shots of its whole body: turned 70 degrees (about 65 degrees from the card camera, its
     * body reaching away to the right), so the cameras see its flank; a leviathan that looks at the camera player (its
     * AI on) turns its body to face it head-on, its long body hidden behind its head.
     */
    private static final String LV_ANGLED = "Rotation:[70f,0f]";

    /**
     * Where the camera player stands for a moment as an intro begins, so the leviathan, which turns to face the players
     * as its intro starts, takes the yaw of {@link #LV_ANGLED} (10 blocks along it); the camera then moves to its card
     * position.
     */
    private static void leviathanDecoy(ServerPlayer p) {
        look(p, LV_X - 9.4, LV_Y, LV_Z + 3.4, LV_X, LV_Y, LV_Z);
    }

    /**
     * A leviathan for the scene shots: stage {@code phase}, no intro, hovering at its place. With {@code ai} it faces the
     * camera (it looks at the player); without, it is turned at an angle ({@link #LV_ANGLED}) and keeps that until a step
     * turns its AI on as it starts a scene (the scene then holds its yaw).
     */
    private static void leviathanSceneSetup(ServerPlayer p, int phase, boolean ai) {
        cmd(p, "tick unfreeze");
        aiStage(p, "grass_block", 6000);
        cmd(p, "kill @e[type=celestialascent:warning_zone]");
        cmd(p, "kill @e[type=celestialascent:starling]");
        cmd(p, "summon celestialascent:nebula_leviathan " + LV_X + " " + LV_Y + " " + LV_Z + " {" + (ai ? "Rotation:[180f,0f]" : LV_ANGLED)
                + ",PersistenceRequired:1b,IntroDone:1b,Phase:" + phase + (ai ? "" : ",NoAI:1b") + "}");
        leviathanClose(p);
    }

    /**
     * Stage b: the intro, the scenes, the death (cinematic and plain), the blends and the loops. Every step is named
     * boss2_nebula_leviathan_* (or hud_boss2_nebula_leviathan_*), so -PshowcaseOnly="(hud_)?boss2_nebula_leviathan.*" runs
     * them with the stage-a steps.
     */
    private static void leviathanTour() {
        leviathanIntroShots();
        leviathanSceneShots();
        leviathanBlendShots();
        leviathanLoopShots();
    }

    /**
     * The intro: the player's Nebula Leviathan kill is forgotten first (else the showcase player, who defeated every boss,
     * gets the 40-tick veterans' intro without a card). The HUD shots come 62 ticks in (the card fully in, the leviathan
     * roaring), from below and in front; then the intro frozen at clip ticks 4 to 110 ({@code sceneTickOf(INTRO, t)}):
     * coiled in its rift, uncoiling out of it, the rift closing, settled where the veterans' intro ends (40), rearing and
     * roaring, sweeping, settled.
     */
    private static void leviathanIntroShots() {
        for (String sfx : new String[]{"", "_de"}) {
            step(40, "hud_boss2_nebula_leviathan_intro" + sfx + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
                cmd(p, "tick unfreeze");
                aiStage(p, "grass_block", 6000);
                cmd(p, "kill @e[type=celestialascent:warning_zone]");
                forgetKill(p, "nebula_leviathan");
                if (sfx.equals("_de")) client(() -> {
                    if (languageBefore == null) languageBefore = Minecraft.getInstance().options.languageCode;
                    language("de_de");
                });
                leviathanCard(p);
            });
            step(3, null, 0, 0, CameraType.FIRST_PERSON, p -> {
                leviathanDecoy(p); // it turns to face the camera player as its intro begins
                cmd(p, "summon celestialascent:nebula_leviathan " + LV_X + " " + LV_Y + " " + LV_Z + " {" + LV_ANGLED + ",PersistenceRequired:1b}");
            });
            step(59, "hud_boss2_nebula_leviathan_intro" + sfx, 0, 0, CameraType.FIRST_PERSON, Showcase::leviathanCard);
        }
        STEPS.add(new Step(10, p -> client(() -> {
            if (languageBefore != null) language(languageBefore);
            languageBefore = null;
        }), null, 0, 0, CameraType.FIRST_PERSON));
        for (int t : new int[]{4, 12, 16, 20, 26, 31, 40, 60, 90, 110}) {
            step(20, "boss2_nebula_leviathan_intro_t" + t + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
                cmd(p, "tick unfreeze");
                aiStage(p, "grass_block", 6000);
                forgetKill(p, "nebula_leviathan");
                leviathanCard(p);
            });
            // The intro starts on the leviathan's first tick, facing the camera player (at the decoy spot then); its clip
            // tick t shows sceneTickOf(INTRO, t) ticks later. The first 2 ticks with the camera at the decoy, the rest at
            // the card position.
            step(4, null, 0, 0, CameraType.FIRST_PERSON, p -> {
                leviathanDecoy(p);
                cmd(p, "summon celestialascent:nebula_leviathan " + LV_X + " " + LV_Y + " " + LV_Z + " {" + LV_ANGLED + ",PersistenceRequired:1b}");
                cmd(p, "tick freeze");
                cmd(p, "tick step 2");
            });
            step(t + FROZEN_MARGIN, "boss2_nebula_leviathan_intro_t" + t, 0, 0, CameraType.FIRST_PERSON, p -> {
                leviathanCard(p);
                var s = leviathan(p);
                if (s != null) cmd(p, "tick step " + (1 + s.sceneTickOf(com.celestialascent.boss.BossScene.INTRO, t) - 2));
            });
        }
        STEPS.add(new Step(5, Showcase::restoreKills, null, 0, 0, CameraType.FIRST_PERSON)); // the kill back
    }

    /**
     * The scenes, frozen at their moments in clip ticks ({@link CelestialBoss#sceneTickOf}), seen from below its card:
     * stage 2 at 10 (coiled in), 16 (the flare: its scales blaze), 24 and 56 (settling); stage 3 at 12, 16, 30 and 56;
     * the stagger at 4, 12, 26 and 42; the death at 30 (throes), 80 (slack), 96 (unravelling) and, cinematic only, 106
     * and 112 (its body and head going); then the same three with cinematic scenes off (the plain 80-tick death plays the
     * clip at 1.75). The health change or hit takes effect on the leviathan's next tick, hence one tick more of /tick step.
     * The camera is a spectator for the stage changes: the shockwave pushes every other player back.
     */
    private static void leviathanSceneShots() {
        int[][] stages = {{1, 10}, {1, 16}, {1, 24}, {1, 56}, {2, 12}, {2, 16}, {2, 30}, {2, 56}};
        for (int[] st : stages) {
            int to = st[0], t = st[1];
            String shot = "boss2_nebula_leviathan_phase" + (to + 1) + "_t" + t;
            step(30, shot + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
                leviathanSceneSetup(p, to - 1, false);
                leviathanCard(p);
                cmd(p, "gamemode spectator");
            });
            step(t + FROZEN_MARGIN, shot, 0, 0, CameraType.FIRST_PERSON, p -> {
                cmd(p, "data merge entity @e[type=celestialascent:nebula_leviathan,limit=1] {NoAI:0b,Health:" + (to == 1 ? 600 : 300) + "f}");
                cmd(p, "tick freeze");
                var s = leviathan(p);
                if (s != null) cmd(p, "tick step " + (1 + s.sceneTickOf(com.celestialascent.boss.BossScene.TRANSITION, t)));
            });
        }
        step(5, null, 0, 0, "gamemode creative");
        for (int t : new int[]{4, 12, 26, 42}) {
            String shot = "boss2_nebula_leviathan_stagger" + (t == 12 ? "" : "_t" + t);
            step(30, shot + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
                leviathanSceneSetup(p, 0, false);
                leviathanCard(p);
            });
            step(t + FROZEN_MARGIN, shot, 0, 0, CameraType.FIRST_PERSON, p -> {
                int lag = 0;
                for (CelestialBoss b : p.serverLevel().getEntitiesOfClass(CelestialBoss.class, p.getBoundingBox().inflate(32))) {
                    b.setNoAi(false); // the stagger starts on its next AI tick
                    b.hurt(b.damageSources().indirectMagic(p, p), (float) (0.07 * b.effectiveMaxHealth())); // past its armor
                    b.addPoise(CelestialBoss.POISE_SHARE);
                    lag = b.clipLag();
                }
                cmd(p, "tick freeze");
                cmd(p, "tick step " + (t + 1 + lag));
            });
        }
        leviathanDeathShots("", new String[]{"death_1", "death_2", "death_3", "death_t106", "death_t112"}, new int[]{30, 80, 96, 106, 112});
        STEPS.add(new Step(5, p -> {
            if (scenesBefore == null) scenesBefore = com.celestialascent.core.ModConfig.CINEMATIC_SCENES.get();
            com.celestialascent.core.ModConfig.CINEMATIC_SCENES.set(false);
        }, null, 0, 0, CameraType.FIRST_PERSON));
        leviathanDeathShots("_plain", new String[]{"death_1", "death_2", "death_3"}, new int[]{30, 80, 96});
        STEPS.add(new Step(5, p -> {
            cmd(p, "tick unfreeze");
            if (scenesBefore != null) com.celestialascent.core.ModConfig.CINEMATIC_SCENES.set(scenesBefore);
            scenesBefore = null;
        }, null, 0, 0, CameraType.FIRST_PERSON));
        // Stage 2 from in front at eye height (its spines growing in, then settled; stage 3 is in the arena shots).
        step(30, "boss2_nebula_leviathan_stage2_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
            leviathanSceneSetup(p, 0, true);
            look(p, 0, 203, -6, 0, 204.5, LV_Z);
        });
        step(22, "boss2_nebula_leviathan_stage2", 0, 0, "data merge entity @e[type=celestialascent:nebula_leviathan,limit=1] {Health:600f}");
        step(80, "boss2_nebula_leviathan_stage2_end", 0, 0, CameraType.FIRST_PERSON, p -> {});
    }

    /** The death at these clip ticks, each frozen on the DEATH tick that shows it ({@link CelestialBoss#sceneTickOf}). */
    private static void leviathanDeathShots(String suffix, String[] names, int[] at) {
        for (int k = 0; k < names.length; k++) {
            int t = at[k];
            String shot = "boss2_nebula_leviathan_" + names[k] + suffix;
            step(30, shot + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
                leviathanSceneSetup(p, 0, false); // turned at an angle: its whole body in view as it unravels
                leviathanCard(p); // under the DEFEATED card
            });
            step(t + FROZEN_MARGIN, shot, 0, 0, CameraType.FIRST_PERSON, p -> {
                var s = leviathan(p);
                cmd(p, "kill @e[type=celestialascent:nebula_leviathan]");
                cmd(p, "tick freeze");
                if (s != null) cmd(p, "tick step " + s.sceneTickOf(com.celestialascent.boss.BossScene.DEATH, t));
            });
        }
    }

    /**
     * The blends, frame by frame, where a pop would show ("main" blends 5 ticks, "attack" 4): a stage-3 attack (devour)
     * starting from idle_p3, 1 to 6 ticks after it is forced; its end back into the loop (74 ticks: from its last ticks
     * to 4 after); and the stagger starting from the stage-1 hover, 1 to 7 ticks.
     */
    private static void leviathanBlendShots() {
        leviathanSequence("boss2_nebula_leviathan_blend_start", 2, true, p -> leviathanForce(p, "devour"), 0, new int[]{1, 2, 3, 4, 5, 6});
        leviathanSequence("boss2_nebula_leviathan_blend_end", 2, true, p -> leviathanForce(p, "devour"), 70, new int[]{72, 74, 75, 76, 78, 80});
        leviathanSequence("boss2_nebula_leviathan_blend_stagger", 0, false, p -> {
            for (CelestialBoss b : p.serverLevel().getEntitiesOfClass(CelestialBoss.class, p.getBoundingBox().inflate(32))) {
                b.hurt(b.damageSources().indirectMagic(p, p), (float) (0.07 * b.effectiveMaxHealth())); // past its armor
                b.addPoise(CelestialBoss.POISE_SHARE);
            }
        }, 0, new int[]{1, 2, 3, 4, 5, 7});
    }

    /** {@link #frostSequence} for the leviathan: one leviathan (stage {@code phase}, with its AI) frozen, started, stepped. */
    private static void leviathanSequence(String name, int phase, boolean stand, Consumer<ServerPlayer> start, int skip, int[] frames) {
        step(40, name + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
            leviathanSceneSetup(p, phase, true);
            if (stand) cmd(p, "summon armor_stand 0 200 3 {Rotation:[0f,0f]}");
        });
        step(10, skip > 0 ? null : name + "_t0", 0, 0, CameraType.FIRST_PERSON, p -> cmd(p, "tick freeze"));
        int[] at = {0};
        for (int k : frames) {
            int from = at[0];
            at[0] = k;
            step(10 + (from == 0 ? skip : 0), name + "_t" + k, 0, 0, CameraType.FIRST_PERSON, p -> {
                if (from == 0) start.accept(p);
                cmd(p, "tick step " + (k - from));
            });
        }
        STEPS.add(new Step(5, p -> cmd(p, "tick unfreeze"), null, 0, 0, CameraType.FIRST_PERSON));
    }

    /**
     * The loops: the three hovers side by side (stage 1, 2, 3 from left to right), each stage's hover alone (with its AI
     * and no target it hovers in place, turned to the camera), and each stage's swim: a leviathan circling an armour
     * stand (its attacks on a long cooldown), frozen mid-flight and seen from its side.
     */
    private static void leviathanLoopShots() {
        step(50, "boss2_nebula_leviathan_idles", 0, 0, CameraType.FIRST_PERSON, p -> {
            cmd(p, "tick unfreeze");
            aiStage(p, "grass_block", 6000);
            cmd(p, "kill @e[type=celestialascent:starling]");
            for (int k = 0; k < 3; k++) {
                // The camera looks south (+z), so its left is +x: stage 1 on the left; each turned at an angle, no AI.
                cmd(p, "summon celestialascent:nebula_leviathan " + ((1 - k) * 13) + " 203 16 {" + LV_ANGLED + ",NoAI:1b,PersistenceRequired:1b,IntroDone:1b,Phase:" + k + "}");
            }
            look(p, 2, 207, -10, 2, 204.0, 18);
        });
        for (int k = 0; k < 3; k++) {
            int phase = k;
            step(40, "boss2_nebula_leviathan_idle_p" + (k + 1), 0, 0, CameraType.FIRST_PERSON, p -> {
                leviathanSceneSetup(p, phase, false);
                look(p, -7, 205.5, 2.0, 1.0, 204.8, LV_Z + 2);
            });
        }
        for (int k = 0; k < 3; k++) {
            int phase = k;
            String shot = "boss2_nebula_leviathan_fly_p" + (k + 1);
            step(10, shot + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
                leviathanSceneSetup(p, phase, true);
                cmd(p, "summon armor_stand 0 200 10 {Rotation:[0f,0f]}");
                look(p, 0, 214, -16, 0, 205, 10);
            });
            step(60, null, 0, 0, CameraType.FIRST_PERSON, p -> {
                var s = leviathan(p);
                var target = p.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.decoration.ArmorStand.class, p.getBoundingBox().inflate(48))
                        .stream().findFirst().orElse(null);
                if (s == null || target == null) return;
                for (var a : s.moveset()) s.setCooldown(a, 100_000);
                s.setTarget(target);
            });
            step(10, shot, 0, 0, CameraType.FIRST_PERSON, p -> {
                cmd(p, "tick freeze");
                var s = leviathan(p);
                if (s == null) return;
                // From its side (by its body's yaw: it faces its target as it circles it), level with the middle of its
                // body (2.5 blocks behind its hitbox): its whole length in view.
                float yaw = s.yBodyRot * net.minecraft.util.Mth.DEG_TO_RAD;
                Vec3 flat = new Vec3(-net.minecraft.util.Mth.sin(yaw), 0, net.minecraft.util.Mth.cos(yaw));
                Vec3 side = new Vec3(-flat.z, 0, flat.x);
                double y = s.getY() + 1.2;
                look(p, s.getX() + side.x * 11 - flat.x * 2.5, y + 1.5, s.getZ() + side.z * 11 - flat.z * 2.5, s.getX() - flat.x * 2.5, y, s.getZ() - flat.z * 2.5);
            });
            STEPS.add(new Step(5, q -> cmd(q, "tick unfreeze"), null, 0, 0, CameraType.FIRST_PERSON));
        }
    }

    /** The Starling shots' stage: unfrozen (after a frozen attack frame), smooth quartz, the time of day. */
    private static void starlingStage(ServerPlayer p, int time) {
        cmd(p, "tick unfreeze");
        aiStage(p, "smooth_quartz", time);
    }

    /** A Nebula Leviathan without AI (no intro), hovering, for Starlings to belong to. */
    private static CelestialBoss showLeviathan(ServerPlayer p, double x, double y, double z, float yaw) {
        CelestialBoss s = com.celestialascent.stars.Stars.LEVIATHAN.get().create(p.serverLevel());
        s.moveTo(x, y, z, yaw, 0);
        s.setYHeadRot(yaw);
        s.setYBodyRot(yaw);
        s.setNoAi(true);
        s.skipIntro();
        s.setPersistenceRequired();
        p.serverLevel().addFreshEntity(s);
        return s;
    }

    /** A Starling of that leviathan without AI, facing {@code yaw}; {@code emerging}: it appears, playing its spawn. */
    private static void showStarling(ServerPlayer p, CelestialBoss leviathan, double x, double y, double z, float yaw, boolean emerging) {
        var m = com.celestialascent.stars.Stars.STARLING.get().create(p.serverLevel());
        m.moveTo(x, y, z, yaw, 0);
        m.setYHeadRot(yaw);
        m.setYBodyRot(yaw);
        m.setNoAi(true);
        m.setBoss(leviathan);
        if (emerging) m.startEmerging();
        p.serverLevel().addFreshEntity(m);
    }

    /**
     * The Starling: up close in a front three-quarter view at its own height (a spectator camera, low over the floor),
     * three of them under the leviathan for scale, its spawn caught mid-way, its bite at the tell and the snap, its death,
     * then at night (its glow). Each belongs to a leviathan without AI (else it leaves within a second): the close-ups'
     * leviathan hovers behind the camera.
     */
    private static void leviathanMinionShots() {
        step(60, "boss2_minion_starling", 0, 10, CameraType.FIRST_PERSON, p -> {
            starlingStage(p, 6000);
            CelestialBoss s = showLeviathan(p, 0.5, 205, -24, 0);
            showStarling(p, s, 0.5, 200, 4.5, 150, false);
            cmd(p, "gamemode spectator");
            cmd(p, "tp @s 0.5 201.0 1.2 0 12");
        });
        step(60, "boss2_minion_starling_group", 0, 7, CameraType.FIRST_PERSON, p -> {
            starlingStage(p, 6000);
            CelestialBoss s = showLeviathan(p, 0.5, 203.5, 11.5, 180);
            showStarling(p, s, -2.6, 200, 5.4, 210, false);
            showStarling(p, s, 3.2, 200, 4.9, 150, false);
            showStarling(p, s, 1.0, 200, 3.2, 176, false);
            cmd(p, "gamemode spectator");
            cmd(p, "tp @s 0.5 201.8 -4.6 0 4");
        });
        // Spawn: added already appearing, shot about 0.3 s and 0.6 s in.
        for (int t : new int[]{6, 12}) {
            step(t, "boss2_minion_starling_spawn_t" + t, 0, 8, CameraType.FIRST_PERSON, p -> {
                starlingStage(p, 6000);
                CelestialBoss s = showLeviathan(p, 0.5, 205, -24, 0);
                showStarling(p, s, 0.5, 200, 4.5, 150, true);
                cmd(p, "gamemode spectator");
                cmd(p, "tp @s 0.5 201.0 1.2 0 12");
            });
        }
        // The bite at its tell (drawn back), then at the snap. The waits allow for the trigger's way to the client.
        step(30, "boss2_minion_starling_swing_setup", 0, 8, CameraType.FIRST_PERSON, p -> {
            starlingStage(p, 6000);
            CelestialBoss s = showLeviathan(p, 0.5, 205, -24, 0);
            showStarling(p, s, 0.5, 200, 4.5, 110, false);
            cmd(p, "gamemode spectator");
            cmd(p, "tp @s 0.5 201.0 1.2 0 12");
        });
        step(8, "boss2_minion_starling_swing", 0, 8, CameraType.FIRST_PERSON,
                p -> forShardlings(p, m -> m.triggerAnim("attack", "attack")));
        step(30, "boss2_minion_starling_swing_end", 0, 8, CameraType.FIRST_PERSON, p -> {});
        step(10, "boss2_minion_starling_swing_impact", 0, 8, CameraType.FIRST_PERSON,
                p -> forShardlings(p, m -> m.triggerAnim("attack", "attack")));
        // The death, about 0.35 s and 0.6 s after the killing blow.
        for (int t : new int[]{7, 12}) {
            step(30, "boss2_minion_starling_death_setup_t" + t, 0, 8, CameraType.FIRST_PERSON, p -> {
                starlingStage(p, 6000);
                CelestialBoss s = showLeviathan(p, 0.5, 205, -24, 0);
                showStarling(p, s, 0.5, 200, 4.5, 130, false);
                cmd(p, "gamemode spectator");
                cmd(p, "tp @s 0.5 201.0 1.2 0 12");
            });
            step(t, "boss2_minion_starling_death_t" + t, 0, 8, CameraType.FIRST_PERSON, p -> forShardlings(p, m -> m.kill()));
        }
        step(60, "boss2_minion_starling_night", 0, 7, CameraType.FIRST_PERSON, p -> {
            starlingStage(p, 18000);
            CelestialBoss s = showLeviathan(p, 0.5, 203.5, 11.5, 180);
            showStarling(p, s, -2.6, 200, 5.4, 210, false);
            showStarling(p, s, 3.2, 200, 4.9, 150, false);
            showStarling(p, s, 1.0, 200, 3.2, 176, false);
            cmd(p, "gamemode spectator");
            cmd(p, "tp @s 0.5 201.8 -4.6 0 4");
        });
        STEPS.add(new Step(5, p -> {
            cmd(p, "gamemode creative");
            cmd(p, "time set 6000");
            discardBosses(p);
        }, null, 0, 0, CameraType.FIRST_PERSON));
    }

    // ------------------------------------------------------------------ the Sun Herald (Bosses 2.0, stage a)

    /** Where the herald stands for its shots: on the stage, facing north (-z) toward its target. */
    private static final double HD_X = 0, HD_Y = 200, HD_Z = 10;
    /** The latest impact tick of a herald attack (supernova), so a frozen shot waits long enough for its /tick step. */
    private static final int HD_LATEST_IMPACT = 60;
    /** The arena shots' island, like its sanctum: its middle (x, z), the y of its top, its radius. */
    private static final int HD_ISLAND_X = 0, HD_ISLAND_Z = 6, HD_ISLAND_TOP = 199;
    private static final double HD_ISLAND_R = 13;

    /**
     * The Sun Herald's mechanics (stage a): every attack frozen two ticks before its impact (the zones nearly full), on
     * its impact tick from a fighter's eye, and at moments after it (the beam following, the ring racing out, the second
     * and third sweeps, the eclipse's strikes, the spears landing one after another, the solar wind's throw, the
     * supernova, the rise, its rain and its landing); its anti-air at a flier (a floating stand 8 blocks up); sun fire up
     * close; the arena on a floating island like its sanctum, before, at stage 2 and stage 3 (sun fire kindled), during
     * (its rain), after the death (it must match "before"), and its sun fire's stand-in without arena edits; and the Ember
     * Acolyte up close, before the herald, spawning, searing and dying. Every step is named boss2_sun_herald_* or
     * boss2_minion_ember_acolyte*, so -PshowcaseOnly="boss2_(sun_herald|minion_ember_acolyte).*" runs exactly these.
     */
    private static void heraldShots() {
        // {attack, phase, target, wide frames (ticks after the impact; -2: the zones), close frames}
        Object[][] attacks = {
                {"solar_flare", 0, "stand", new int[]{-2, 4, 20}, new int[]{0, -5}},
                {"sunburst", 0, "near", new int[]{-2, 1}, new int[]{0, -4}},
                {"corona_ring", 0, "stand", new int[]{-2, 8, 22}, new int[]{0, -6}},
                {"dawn_blade", 0, "near", new int[]{-2, 1, 11, 26}, new int[]{0, 13, 26}},
                {"skyward_spears", 0, "flier", new int[]{-2, 3}, new int[]{0}},
                {"eclipse", 1, "stand", new int[]{-2, 8, 15}, new int[]{0, -5}},
                {"sunspear_volley", 1, "stand", new int[]{-2, 4, 12}, new int[]{0, -8, 6}},
                {"solar_wind", 1, "mob", new int[]{-2, 2, 6}, new int[]{0, -4}},
                {"supernova", 2, "stand", new int[]{-30, -2, 1}, new int[]{0, -12}},
                {"heliacal_rise", 2, "stand", new int[]{-6, 8, 30, com.celestialascent.stars.SunHerald.LAND_ZONE_AT + 2,
                        com.celestialascent.stars.SunHerald.LAND_AT + 2}, new int[]{0, 22}},
        };
        for (Object[] a : attacks) {
            for (int frame : (int[]) a[3]) heraldAttackShot((String) a[0], (Integer) a[1], (String) a[2], frame, false);
            for (int frame : (int[]) a[4]) heraldAttackShot((String) a[0], (Integer) a[1], (String) a[2], frame, true);
        }
        // The eclipse's circle under a stand in a low glass hut: on its floor, not on its roof.
        heraldAttackShot("eclipse", "_hut", 1, "stand", -2, false, p -> {
            cmd(p, "fill -2 199 1 2 202 5 minecraft:glass hollow");
            look(p, -6, 205, -3, 0, 200, 3);
        });
        // A wall in the way of the landing's glide: it comes straight down where it rose (its circle there), not onto the wall.
        for (int frame : new int[]{com.celestialascent.stars.SunHerald.LAND_ZONE_AT + 2, com.celestialascent.stars.SunHerald.LAND_AT + 2}) {
            heraldAttackShot("heliacal_rise", "_wall", 2, "stand", frame, false, p -> {
                cmd(p, "fill -4 200 6 4 202 7 minecraft:stone_bricks");
                look(p, -17, 207, 7, 0, 202, 7);
            });
        }
        heraldFireShots();
        heraldArenaShots();
        heraldMinionShots();
        // Stage b: the intro, the scenes, the death (cinematic and plain), the blends and the loops.
        heraldTour();
        heraldFxShots(); // stage c: its real effects
        STEPS.add(new Step(5, p -> {
            cmd(p, "tick unfreeze");
            cmd(p, "kill @e[type=minecraft:pig]");
            cmd(p, "gamerule mobGriefing true");
            discardBosses(p);
        }, null, 0, 0, CameraType.FIRST_PERSON));
    }

    // ------------------------------------------------------------------ the Sun Herald, stage b: the full tour

    /** The camera of the herald's whole-body scene shots: in front of it, a little to its side, level with its chest. */
    private static void heraldFull(ServerPlayer p) {
        look(p, -4.5, 202.4, 2.5, 0, 201.7, HD_Z);
    }

    /**
     * The camera of the herald's shots under a title card (the intro, the stage changes, the death): farther and higher,
     * looking down at its feet, so it stands in the middle of the view, its halo clear of the card above.
     */
    private static void heraldCard(ServerPlayer p) {
        look(p, 0, 204.5, -2, 0, 199.8, HD_Z);
    }

    /**
     * A herald for the scene shots: stage {@code phase}, no intro, on its place facing the camera. Without {@code ai} it
     * keeps that yaw until a step turns its AI on as it starts a scene (the scene then holds its yaw).
     */
    private static void heraldSceneSetup(ServerPlayer p, int phase, boolean ai) {
        cmd(p, "tick unfreeze");
        aiStage(p, "smooth_stone", 6000);
        cmd(p, "kill @e[type=celestialascent:warning_zone]");
        cmd(p, "kill @e[type=celestialascent:ember_acolyte]");
        cmd(p, "kill @e[type=minecraft:pig]");
        cmd(p, "summon celestialascent:sun_herald " + HD_X + " " + HD_Y + " " + HD_Z + " {Rotation:[180f,0f]"
                + ",PersistenceRequired:1b,IntroDone:1b,Phase:" + phase + (ai ? "" : ",NoAI:1b") + "}");
        heraldFull(p);
    }

    /**
     * Stage b: the intro, the scenes, the death (cinematic and plain), the blends and the loops. Every step is named
     * boss2_sun_herald_* (or hud_boss2_sun_herald_*), so -PshowcaseOnly="(hud_)?boss2_sun_herald.*" runs them with the
     * stage-a steps.
     */
    private static void heraldTour() {
        heraldIntroShots();
        heraldSceneShots();
        heraldBlendShots();
        heraldLoopShots();
    }

    /**
     * The intro: the player's Sun Herald kill is forgotten first (else the showcase player, who defeated every boss, gets
     * the 40-tick veterans' intro without a card). The HUD shots come 72 ticks in (the card fully in, the herald
     * proclaiming); then the intro frozen at clip ticks 4 to 110 ({@code sceneTickOf(INTRO, t)}): kneeling in its eclipse,
     * the dawn, rising, the staff strike, standing where the veterans' intro ends (40), raising its staff, proclaiming,
     * lowering it.
     */
    private static void heraldIntroShots() {
        for (String sfx : new String[]{"", "_de"}) {
            step(40, "hud_boss2_sun_herald_intro" + sfx + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
                cmd(p, "tick unfreeze");
                aiStage(p, "smooth_stone", 6000);
                cmd(p, "kill @e[type=celestialascent:warning_zone]");
                forgetKill(p, "sun_herald");
                if (sfx.equals("_de")) client(() -> {
                    if (languageBefore == null) languageBefore = Minecraft.getInstance().options.languageCode;
                    language("de_de");
                });
                heraldCard(p);
            });
            step(72, "hud_boss2_sun_herald_intro" + sfx, 0, 0, CameraType.FIRST_PERSON, p -> {
                cmd(p, "summon celestialascent:sun_herald " + HD_X + " " + HD_Y + " " + HD_Z + " {Rotation:[180f,0f],PersistenceRequired:1b}");
                heraldCard(p);
            });
        }
        STEPS.add(new Step(10, p -> client(() -> {
            if (languageBefore != null) language(languageBefore);
            languageBefore = null;
        }), null, 0, 0, CameraType.FIRST_PERSON));
        for (int t : new int[]{4, 13, 16, 22, 30, 40, 60, 72, 104}) {
            step(20, "boss2_sun_herald_intro_t" + t + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
                cmd(p, "tick unfreeze");
                aiStage(p, "smooth_stone", 6000);
                forgetKill(p, "sun_herald");
                heraldCard(p); // the intro's title card sits across the middle of the view: the herald stands above it
            });
            step(t + FROZEN_MARGIN, "boss2_sun_herald_intro_t" + t, 0, 0, CameraType.FIRST_PERSON, p -> {
                cmd(p, "summon celestialascent:sun_herald " + HD_X + " " + HD_Y + " " + HD_Z + " {Rotation:[180f,0f],PersistenceRequired:1b}");
                cmd(p, "tick freeze");
                var s = herald(p);
                // The intro starts on the herald's first tick; its clip tick t shows sceneTickOf(INTRO, t) ticks later.
                if (s != null) cmd(p, "tick step " + (1 + s.sceneTickOf(com.celestialascent.boss.BossScene.INTRO, t)));
            });
        }
        STEPS.add(new Step(5, Showcase::restoreKills, null, 0, 0, CameraType.FIRST_PERSON)); // the kill back
    }

    /**
     * The scenes, frozen at their moments in clip ticks ({@link CelestialBoss#sceneTickOf}): stage 2 at 10 (gathered), 16
     * (the burst), 30 and 56 (settling); stage 3 at 6 (struck), 11 (rearing, spread wide), 16 (the slam) and 30; the
     * stagger at 4, 12, 26 and 42; the death at 44 (knelt), 66 (the eclipse), 98 (burning out: its halo gone, its arms
     * still whole, about to go) and, cinematic only, 92 and 106; then the first three with cinematic scenes off (the plain
     * 80-tick death plays the clip at 1.75), the third at 99 there: a frozen frame draws a whole tick on (the partial tick
     * is 1 while frozen), which the plain death's 1.75 makes clip tick 101.5, its arms about half burnt away. The health change or hit takes effect on the herald's next tick, hence one tick more of /tick
     * step. The camera is a spectator for the stage changes: the shockwave pushes every other player back.
     */
    private static void heraldSceneShots() {
        int[][] stages = {{1, 10}, {1, 16}, {1, 30}, {1, 56}, {2, 6}, {2, 11}, {2, 16}, {2, 30}};
        for (int[] st : stages) {
            int to = st[0], t = st[1];
            String shot = "boss2_sun_herald_phase" + (to + 1) + "_t" + t;
            step(30, shot + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
                heraldSceneSetup(p, to - 1, false);
                heraldCard(p);
                cmd(p, "gamemode spectator");
            });
            step(t + FROZEN_MARGIN, shot, 0, 0, CameraType.FIRST_PERSON, p -> {
                cmd(p, "data merge entity @e[type=celestialascent:sun_herald,limit=1] {NoAI:0b,Health:" + (to == 1 ? 600 : 300) + "f}");
                cmd(p, "tick freeze");
                var s = herald(p);
                if (s != null) cmd(p, "tick step " + (1 + s.sceneTickOf(com.celestialascent.boss.BossScene.TRANSITION, t)));
            });
        }
        step(5, null, 0, 0, "gamemode creative");
        for (int t : new int[]{4, 12, 26, 42}) {
            String shot = "boss2_sun_herald_stagger" + (t == 12 ? "" : "_t" + t);
            step(30, shot + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> heraldSceneSetup(p, 0, false));
            step(t + FROZEN_MARGIN, shot, 0, 0, CameraType.FIRST_PERSON, p -> {
                int lag = 0;
                for (CelestialBoss b : p.serverLevel().getEntitiesOfClass(CelestialBoss.class, p.getBoundingBox().inflate(32))) {
                    b.setNoAi(false); // the stagger starts on its next AI tick
                    b.hurt(b.damageSources().indirectMagic(p, p), (float) (0.07 * b.effectiveMaxHealth())); // past its armor
                    b.addPoise(CelestialBoss.POISE_SHARE);
                    lag = b.clipLag();
                }
                cmd(p, "tick freeze");
                cmd(p, "tick step " + (t + 1 + lag));
            });
        }
        heraldDeathShots("", new String[]{"death_1", "death_2", "death_3", "death_t92", "death_t106"}, new int[]{44, 66, 98, 92, 106});
        STEPS.add(new Step(5, p -> {
            if (scenesBefore == null) scenesBefore = com.celestialascent.core.ModConfig.CINEMATIC_SCENES.get();
            com.celestialascent.core.ModConfig.CINEMATIC_SCENES.set(false);
        }, null, 0, 0, CameraType.FIRST_PERSON));
        heraldDeathShots("_plain", new String[]{"death_1", "death_2", "death_3"}, new int[]{44, 66, 99});
        STEPS.add(new Step(5, p -> {
            cmd(p, "tick unfreeze");
            if (scenesBefore != null) com.celestialascent.core.ModConfig.CINEMATIC_SCENES.set(scenesBefore);
            scenesBefore = null;
        }, null, 0, 0, CameraType.FIRST_PERSON));
        // Stage 3 from in front at eye height (its wings and crown growing in, then settled; stage 2 is in the arena shots).
        step(30, "boss2_sun_herald_stage3_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
            heraldSceneSetup(p, 1, true);
            heraldCard(p);
            cmd(p, "gamemode spectator"); // the shockwave pushes every other player back
        });
        step(30, "boss2_sun_herald_stage3", 0, 0, "data merge entity @e[type=celestialascent:sun_herald,limit=1] {Health:300f}");
        step(70, "boss2_sun_herald_stage3_end", 0, 0, CameraType.FIRST_PERSON, p -> {});
        step(5, null, 0, 0, "gamemode creative");
    }

    /** The death at these clip ticks, each frozen on the DEATH tick that shows it ({@link CelestialBoss#sceneTickOf}). */
    private static void heraldDeathShots(String suffix, String[] names, int[] at) {
        for (int k = 0; k < names.length; k++) {
            int t = at[k];
            String shot = "boss2_sun_herald_" + names[k] + suffix;
            step(30, shot + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
                heraldSceneSetup(p, 0, false);
                heraldCard(p); // under the DEFEATED card
            });
            step(t + FROZEN_MARGIN, shot, 0, 0, CameraType.FIRST_PERSON, p -> {
                var s = herald(p);
                cmd(p, "kill @e[type=celestialascent:sun_herald]");
                cmd(p, "tick freeze");
                if (s != null) cmd(p, "tick step " + s.sceneTickOf(com.celestialascent.boss.BossScene.DEATH, t));
            });
        }
    }

    /**
     * The blends, frame by frame, where a pop would show ("main" does not blend for the herald, "attack" blends 4): a
     * stage-3 attack (supernova) starting from idle_p3, 1 to 6 ticks after it is forced; its end back into the loop (84
     * ticks: from its last ticks to 4 after); and the stagger starting from the stage-1 stand, 1 to 7 ticks.
     */
    private static void heraldBlendShots() {
        heraldSequence("boss2_sun_herald_blend_start", 2, true, true, p -> heraldForce(p, "supernova"), 0, new int[]{1, 2, 3, 4, 5, 6});
        heraldSequence("boss2_sun_herald_blend_end", 2, true, true, p -> heraldForce(p, "supernova"), 80, new int[]{82, 84, 85, 86, 88, 90});
        // Without its AI until the hit, so it faces the camera (with it, it turned away before the hit).
        heraldSequence("boss2_sun_herald_blend_stagger", 0, false, false, p -> {
            for (CelestialBoss b : p.serverLevel().getEntitiesOfClass(CelestialBoss.class, p.getBoundingBox().inflate(32))) {
                b.setNoAi(false); // the stagger starts on its next AI tick
                b.hurt(b.damageSources().indirectMagic(p, p), (float) (0.07 * b.effectiveMaxHealth())); // past its armor
                b.addPoise(CelestialBoss.POISE_SHARE);
            }
        }, 0, new int[]{1, 2, 3, 4, 5, 7});
        // A stagger and its stage change cutting into dawn_blade 12 ticks in (the staff swung up over its shoulder).
        Consumer<ServerPlayer> setup = p -> {
            heraldSceneSetup(p, 0, true);
            cmd(p, "summon armor_stand 0 200 3 {Rotation:[0f,0f]}");
        };
        cutSequence("boss2_sun_herald_blend_stagger_attack", setup, p -> heraldForce(p, "dawn_blade"), 12, Showcase::staggerHit, false,
                new int[]{1, 2, 3, 4, 6, 8});
        cutSequence("boss2_sun_herald_blend_scene_attack", setup, p -> heraldForce(p, "dawn_blade"), 12, Showcase::nextStage, true,
                new int[]{1, 2, 3, 4, 6, 8});
    }

    /** {@link #frostSequence} for the herald: one herald (stage {@code phase}, with its AI if {@code ai}) frozen, started, stepped. */
    private static void heraldSequence(String name, int phase, boolean stand, boolean ai, Consumer<ServerPlayer> start, int skip, int[] frames) {
        step(40, name + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
            heraldSceneSetup(p, phase, ai);
            if (stand) cmd(p, "summon armor_stand 0 200 3 {Rotation:[0f,0f]}");
        });
        step(10, skip > 0 ? null : name + "_t0", 0, 0, CameraType.FIRST_PERSON, p -> cmd(p, "tick freeze"));
        int[] at = {0};
        for (int k : frames) {
            int from = at[0];
            at[0] = k;
            step(10 + (from == 0 ? skip : 0), name + "_t" + k, 0, 0, CameraType.FIRST_PERSON, p -> {
                if (from == 0) start.accept(p);
                cmd(p, "tick step " + (k - from));
            });
        }
        STEPS.add(new Step(5, p -> cmd(p, "tick unfreeze"), null, 0, 0, CameraType.FIRST_PERSON));
    }

    /**
     * The loops: the three stands side by side (stage 1, 2, 3 from left to right), each stage's stand alone (with no AI,
     * facing the camera), and each stage's walk: a herald sent walking along the stage, seen from its side, two frames.
     */
    private static void heraldLoopShots() {
        step(50, "boss2_sun_herald_idles", 0, 0, CameraType.FIRST_PERSON, p -> {
            cmd(p, "tick unfreeze");
            aiStage(p, "smooth_stone", 6000);
            cmd(p, "kill @e[type=celestialascent:ember_acolyte]");
            for (int k = 0; k < 3; k++) {
                // The camera looks south (+z), so its left is +x: stage 1 on the left.
                cmd(p, "summon celestialascent:sun_herald " + ((1 - k) * 8) + " 200 14 {Rotation:[180f,0f],NoAI:1b,PersistenceRequired:1b,IntroDone:1b,Phase:" + k + "}");
            }
            look(p, 0, 203.5, -4, 0, 202.0, 14);
        });
        for (int k = 0; k < 3; k++) {
            int phase = k;
            step(40, "boss2_sun_herald_idle_p" + (k + 1), 0, 0, CameraType.FIRST_PERSON, p -> heraldSceneSetup(p, phase, false));
        }
        for (int k = 0; k < 3; k++) {
            int phase = k;
            String shot = "boss2_sun_herald_walk_p" + (k + 1);
            step(10, shot + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
                cmd(p, "tick unfreeze");
                aiStage(p, "smooth_stone", 6000);
                cmd(p, "kill @e[type=celestialascent:ember_acolyte]");
                cmd(p, "summon celestialascent:sun_herald -14 200 8 {Rotation:[-90f,0f],PersistenceRequired:1b,IntroDone:1b,Phase:" + phase + "}");
                look(p, -4, 202.2, -1, -8, 201.9, 8);
            });
            // Sent walking along the stage (as the Frost Titan's walk shots), seen from its side: two frames 6 ticks apart.
            step(36, shot, 0, 0, CameraType.FIRST_PERSON, p -> {
                for (CelestialBoss b : p.serverLevel().getEntitiesOfClass(CelestialBoss.class, p.getBoundingBox().inflate(48))) {
                    b.getNavigation().moveTo(16, 200, 8, 1.0);
                }
            });
            step(6, shot + "_2", 0, 0, CameraType.FIRST_PERSON, p -> {});
        }
    }

    /** The herald near the camera player, or null. */
    private static com.celestialascent.stars.SunHerald herald(ServerPlayer p) {
        return p.serverLevel().getEntitiesOfClass(com.celestialascent.stars.SunHerald.class, p.getBoundingBox().inflate(48))
                .stream().findFirst().orElse(null);
    }

    /** Forces one of the herald's attacks on the armour stand around it, its other attacks on a long cooldown; the herald, or null. */
    private static CelestialBoss heraldForce(ServerPlayer p, String id) {
        var s = herald(p);
        var target = p.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, p.getBoundingBox().inflate(48),
                e -> e instanceof net.minecraft.world.entity.decoration.ArmorStand || e instanceof net.minecraft.world.entity.animal.Pig)
                .stream().findFirst().orElse(null);
        if (s == null || target == null) return null;
        for (var a : s.moveset()) s.setCooldown(a, 100_000);
        s.setTarget(target);
        s.forceAttack(id, target);
        return s;
    }

    /**
     * One herald attack frame: a fresh stage (smooth stone), the herald in {@code phase} on it and an armour stand to aim
     * at ("stand" 7 blocks off, "near" 3 blocks off, "mob" a pig 3 blocks off, which a throw moves where a stand or a mob
     * without AI would not, "flier": a floating stand with an elytra 8 blocks up), then the
     * attack forced and the game frozen {@code frame} ticks after its impact (2 before: the zones nearly full).
     */
    private static void heraldAttackShot(String id, int phase, String target, int frame, boolean close) {
        heraldAttackShot(id, "", phase, target, frame, close, null);
    }

    /** As above, its shot named {@code id + variant}, with {@code extra} setting the stage up further (blocks, camera). */
    private static void heraldAttackShot(String id, String variant, int phase, String target, int frame, boolean close,
                                         java.util.function.Consumer<ServerPlayer> extra) {
        String shot = "boss2_sun_herald_" + id + variant + (close ? (frame == 0 ? "_impact" : frame < 0 ? "_pose_m" + -frame : "_pose_t" + frame)
                : frame < 0 ? (frame == -2 ? "" : "_m" + -frame) : "_t" + frame);
        step(40, shot + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
            cmd(p, "tick unfreeze");
            aiStage(p, "smooth_stone", 6000);
            cmd(p, "kill @e[type=celestialascent:warning_zone]");
            cmd(p, "kill @e[type=celestialascent:ember_acolyte]");
            cmd(p, "kill @e[type=minecraft:pig]");
            cmd(p, "summon celestialascent:sun_herald " + HD_X + " " + HD_Y + " " + HD_Z
                    + " {Rotation:[180f,0f],PersistenceRequired:1b,IntroDone:1b,Phase:" + phase + "}");
            switch (target) {
                case "near" -> cmd(p, "summon armor_stand 0 200 7 {Rotation:[0f,0f]}");
                case "mob" -> cmd(p, "summon pig 0 200 7 {Silent:1b,PersistenceRequired:1b,Rotation:[0f,0f]}");
                case "flier" -> cmd(p, "summon armor_stand 0 208 3 {NoGravity:1b,ShowArms:1b,Rotation:[180f,0f],"
                        + "ArmorItems:[{id:\"minecraft:iron_boots\",count:1},{id:\"minecraft:iron_leggings\",count:1},"
                        + "{id:\"minecraft:elytra\",count:1},{id:\"minecraft:iron_helmet\",count:1}]}");
                default -> cmd(p, "summon armor_stand 0 200 3 {Rotation:[0f,0f]}");
            }
            boolean big = id.equals("corona_ring") || id.equals("eclipse") || id.equals("supernova");
            if (target.equals("flier")) look(p, -9, 207, -2, 0, 205.5, 6);
            else if (close) look(p, -5, 201.6, 3, 0, 202.5, HD_Z);                 // a fighter's eye, up at it
            else if (id.equals("heliacal_rise")) look(p, -18, 216, -10, 0, 203, 6);
            else if (big) look(p, -18, 220, -10, 0, 200, 7);
            else look(p, -13, 211, -5, 0, 200.5, 7);
            if (extra != null) extra.accept(p);
        });
        // A long /tick step can run behind the client's count: a fifth of the frame more for frames long after the impact.
        step(Math.max(25, HD_LATEST_IMPACT + 1 + frame + 10 + Math.max(0, frame) / 5), shot, 0, 0, CameraType.FIRST_PERSON, p -> {
            CelestialBoss s = heraldForce(p, id);
            if (s == null) return;
            cmd(p, "tick freeze");
            cmd(p, "tick step " + (s.attack(id).impactTick() + 1 + frame));
        });
    }

    // ------------------------------------------------------------------ the Sun Herald's real effects (Bosses 2.0, stage c)

    /**
     * The herald's real effects (Fx 2.0), at night on its island over the void (a few by day): each attack at its key
     * moments (the flare's beam from its staff's sun; the sunburst's shell; the corona's ring racing out; the dawn
     * blade's slashes; the spears of light; the eclipse's sky and pillars; the solar wind's front; the supernova's charge,
     * shell and rays, with a wall for cover; the rise's rain and landing), a few from a fighter's eyes; the stage change
     * (its ring, its sunburst, its patches and the heat over its arena); the death's burning out. Every step is named
     * boss2_sun_herald_fx_*, so -PshowcaseOnly="boss2_sun_herald_fx.*" runs exactly these.
     */
    private static void heraldFxShots() {
        double[] wide = {-13, 209, -5, 0, 201, 7}, eye = {-4, 200, 0, 0, 202, 8}, above = {-20, 222, -12, 0, 199, 6};
        double[] low = {-9, 203, -1, 0, 202, 6}, flier = {-9, 207, -2, 0, 205.5, 6}, rise = {-18, 216, -10, 0, 203, 6};
        // The flare aimed east (its line clear of the dais), seen from the south-west over the dais and from a fighter's
        // eyes beside its line.
        double[] flareCam = {-4, 205, -3, 6, 201.5, 9}, flareEye = {7, 201.6, 2, 2, 202.5, 9};
        heraldFxShot("flare_t0", "solar_flare", 0, "east", 0, true, flareCam);
        heraldFxShot("flare_t12", "solar_flare", 0, "east", 12, true, wide);
        heraldFxShot("flare_eye", "solar_flare", 0, "east", 4, true, flareEye);
        heraldFxShot("flare_day", "solar_flare", 0, "east", 4, false, flareCam);
        heraldFxShot("sunburst_t1", "sunburst", 0, "near", 1, true, wide);
        heraldFxShot("sunburst_t3", "sunburst", 0, "near", 3, true, eye);
        heraldFxShot("corona_t6", "corona_ring", 0, "stand", 6, true, above);
        heraldFxShot("corona_t20", "corona_ring", 0, "stand", 20, true, above);
        heraldFxShot("corona_eye", "corona_ring", 0, "stand", 8, true, eye);
        heraldFxShot("dawn_t1", "dawn_blade", 0, "near", 1, true, wide);
        heraldFxShot("dawn_t14", "dawn_blade", 0, "near", 14, true, wide);
        heraldFxShot("sky_t3", "skyward_spears", 0, "flier", 3, true, flier);
        heraldFxShot("sky_t7", "skyward_spears", 0, "flier", 7, true, flier);
        heraldFxShot("eclipse_m4", "eclipse", 1, "stand", -4, true, above);
        heraldFxShot("eclipse_t1", "eclipse", 1, "stand", 1, true, wide);
        heraldFxShot("eclipse_eye", "eclipse", 1, "stand", 1, true, eye);
        heraldFxShot("eclipse_day", "eclipse", 1, "stand", 1, false, wide);
        heraldFxShot("spears_m2", "sunspear_volley", 1, "stand", -2, true, wide);
        heraldFxShot("spears_t7", "sunspear_volley", 1, "stand", 7, true, wide);
        heraldFxShot("wind_t2", "solar_wind", 1, "mob", 2, true, wide);
        heraldFxShot("supernova_m30", "supernova", 2, "stand", -30, true, wide);
        heraldFxShot("supernova_m4", "supernova", 2, "stand", -4, true, eye);
        heraldFxShot("supernova_t2", "supernova", 2, "stand", 2, true, above);
        heraldFxShot("supernova_t5", "supernova", 2, "stand", 5, true, above);
        heraldFxShot("rise_t8", "heliacal_rise", 2, "stand", 8, true, rise);
        heraldFxShot("rise_t16", "heliacal_rise", 2, "stand", 16, true, rise);
        heraldFxShot("rise_land", "heliacal_rise", 2, "stand", com.celestialascent.stars.SunHerald.LAND_AT + 2, true, rise);
        // In the Fallen Stars, its own dimension (its sky, its fixed night): the supernova's shell racing out; the eclipse at
        // eye level.
        heraldFxShot("fallen_supernova_t2", "supernova", 2, "stand", 2, true, above, true);
        heraldFxShot("fallen_eclipse_eye", "eclipse", 1, "stand", 1, true, eye, true);
        // The supernova's cover rule: a stand in the open (a ray of light reaches it) and one behind a wall (its ray stops
        // on the wall), seen from the side.
        for (int frame : new int[]{1, 4}) {
            String shot = "boss2_sun_herald_fx_supernova_cover_t" + frame;
            step(40, shot + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
                cmd(p, "tick unfreeze");
                heraldFxStage(p, true);
                cmd(p, "summon celestialascent:sun_herald " + HD_X + " " + HD_Y + " " + HD_Z + " {Rotation:[180f,0f],PersistenceRequired:1b,IntroDone:1b,Phase:2}");
                cmd(p, "fill 2 200 2 6 203 2 minecraft:polished_deepslate");
                cmd(p, "summon armor_stand 4 200 0 {Rotation:[0f,0f]}");
                cmd(p, "summon armor_stand -5 200 2 {Rotation:[0f,0f]}");
                look(p, -16, 205, -6, 1, 201.5, 5);
            });
            step(Math.max(25, HD_LATEST_IMPACT + 1 + frame + 10), shot, 0, 0, CameraType.FIRST_PERSON, p -> {
                CelestialBoss s = heraldForce(p, "supernova");
                if (s == null) return;
                cmd(p, "tick freeze");
                cmd(p, "tick step " + (s.attack("supernova").impactTick() + 1 + frame));
            });
        }
        // The stage change at night: its ring as it begins, its sunburst on the clip's burst (from below, under the card),
        // its patches kindling and the heat over its arena (from above).
        int[][] stages = {{4, 1}, {com.celestialascent.stars.SunHerald.PHASE_BURST + 3, 1}, {com.celestialascent.stars.SunHerald.PATCH_DELAY + 10, 0}};
        for (int[] st : stages) {
            int t = st[0];
            boolean card = st[1] == 1;
            String shot = "boss2_sun_herald_fx_phase2_t" + t + (card ? "_card" : "");
            step(30, shot + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
                cmd(p, "tick unfreeze");
                heraldFxStage(p, true);
                cmd(p, "summon celestialascent:sun_herald " + HD_X + " " + HD_Y + " " + HD_Z + " {Rotation:[180f,0f],PersistenceRequired:1b,IntroDone:1b,Phase:0}");
                if (card) heraldCard(p);
                else look(p, -20, 222, -12, 0, 199, 6);
                cmd(p, "gamemode spectator");
            });
            step(t + FROZEN_MARGIN, shot, 0, 0, CameraType.FIRST_PERSON, p -> {
                cmd(p, "data merge entity @e[type=celestialascent:sun_herald,limit=1] {Health:600f}");
                cmd(p, "tick freeze");
                var s = herald(p);
                if (s != null) cmd(p, "tick step " + (1 + s.sceneTickOf(com.celestialascent.boss.BossScene.TRANSITION, t)));
            });
        }
        step(5, null, 0, 0, "gamemode creative");
        // Its death burning out at night, under its card: its halo going out, its parts burning away into embers.
        for (int t : new int[]{com.celestialascent.stars.SunHerald.DEATH_ECLIPSE + 3, com.celestialascent.stars.SunHerald.DEATH_BURNOUT.get(2) + 3,
                com.celestialascent.stars.SunHerald.DEATH_BURNOUT.getLast() + 4}) {
            String shot = "boss2_sun_herald_fx_death_t" + t;
            step(30, shot + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
                cmd(p, "tick unfreeze");
                heraldFxStage(p, true);
                cmd(p, "summon celestialascent:sun_herald " + HD_X + " " + HD_Y + " " + HD_Z + " {Rotation:[180f,0f],PersistenceRequired:1b,IntroDone:1b}");
                heraldCard(p);
            });
            step(t + FROZEN_MARGIN, shot, 0, 0, CameraType.FIRST_PERSON, p -> {
                var s = herald(p);
                cmd(p, "kill @e[type=celestialascent:sun_herald]");
                cmd(p, "tick freeze");
                if (s != null) cmd(p, "tick step " + s.sceneTickOf(com.celestialascent.boss.BossScene.DEATH, t));
            });
        }
        step(5, null, 0, 0, CameraType.FIRST_PERSON, p -> {
            cmd(p, "tick unfreeze");
            fxWorld(p, false);
            cmd(p, "time set 6000");
        });
    }

    /** The stage of the herald's effect shots: its island over the void, at night or by day. */
    private static void heraldFxStage(ServerPlayer p, boolean night) {
        heraldFxStage(p, night, false);
    }

    /** {@link #heraldFxStage(ServerPlayer, boolean)} in the Fallen Stars ({@link #fxWorld}) or in the overworld. */
    private static void heraldFxStage(ServerPlayer p, boolean night, boolean fallen) {
        fxWorld(p, fallen);
        heraldIsland(p);
        cmd(p, "kill @e[type=minecraft:pig]");
        cmd(p, "time set " + (night ? 18000 : 6000));
    }

    /**
     * One herald attack frozen {@code frame} ticks after its impact (negative: before it) on its island, at night or by
     * day, seen from {@code cam} (the feet, then the point looked at); its target "stand" (7 blocks off), "near" (3),
     * "mob" (a pig 3 off) or "flier" (a floating stand 8 up).
     */
    private static void heraldFxShot(String tag, String id, int phase, String target, int frame, boolean night, double[] cam) {
        heraldFxShot(tag, id, phase, target, frame, night, cam, false);
    }

    /**
     * {@link #heraldFxShot(String, String, int, String, int, boolean, double[])} in the Fallen Stars if {@code fallen};
     * target "east" too (a stand 8 east of it: a line clear of the dais).
     */
    private static void heraldFxShot(String tag, String id, int phase, String target, int frame, boolean night, double[] cam, boolean fallen) {
        String shot = "boss2_sun_herald_fx_" + tag;
        step(40, shot + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
            cmd(p, "tick unfreeze");
            heraldFxStage(p, night, fallen);
            cmd(p, "summon celestialascent:sun_herald " + HD_X + " " + HD_Y + " " + HD_Z
                    + " {Rotation:[180f,0f],PersistenceRequired:1b,IntroDone:1b,Phase:" + phase + "}");
            switch (target) {
                case "east" -> cmd(p, "summon armor_stand 8 200 9 {Rotation:[90f,0f]}");
                case "near" -> cmd(p, "summon armor_stand 0 200 7 {Rotation:[0f,0f]}");
                case "mob" -> cmd(p, "summon pig 0 200 7 {Silent:1b,PersistenceRequired:1b,Rotation:[0f,0f]}");
                case "flier" -> cmd(p, "summon armor_stand 0 208 3 {NoGravity:1b,ShowArms:1b,Rotation:[180f,0f],"
                        + "ArmorItems:[{id:\"minecraft:iron_boots\",count:1},{id:\"minecraft:iron_leggings\",count:1},"
                        + "{id:\"minecraft:elytra\",count:1},{id:\"minecraft:iron_helmet\",count:1}]}");
                default -> cmd(p, "summon armor_stand 0 200 3 {Rotation:[0f,0f]}");
            }
            look(p, cam[0], cam[1], cam[2], cam[3], cam[4], cam[5]);
        });
        step(Math.max(25, HD_LATEST_IMPACT + 1 + frame + 10 + Math.max(0, frame) / 5), shot, 0, 0, CameraType.FIRST_PERSON, p -> {
            CelestialBoss s = heraldForce(p, id);
            if (s == null) return;
            cmd(p, "tick freeze");
            cmd(p, "tick step " + (s.attack(id).impactTick() + 1 + frame));
        });
    }

    /** Sun fire up close: two patches on the stage at a fighter's eye, by day and by night. */
    private static void heraldFireShots() {
        for (int[] when : new int[][]{{6000, 0}, {18000, 1}}) {
            String shot = "boss2_sun_herald_sun_fire" + (when[1] == 1 ? "_night" : "");
            step(50, shot, 0, 0, CameraType.FIRST_PERSON, p -> {
                cmd(p, "tick unfreeze");
                aiStage(p, "smooth_stone", when[0]);
                cmd(p, "kill @e[type=celestialascent:warning_zone]");
                cmd(p, "summon celestialascent:sun_herald 0 200 14 {Rotation:[180f,0f],PersistenceRequired:1b,IntroDone:1b,NoAI:1b}");
                var s = herald(p);
                if (s != null) {
                    s.ignite(new Vec3(0.5, 200, 5.5), 1.5, 2000);
                    s.ignite(new Vec3(-3.5, 200, 8.5), 1.0, 2000);
                }
                look(p, -3, 201.62, 0.5, 0, 200.2, 6.5);
            });
        }
        STEPS.add(new Step(5, p -> discardBosses(p), null, 0, 0, CameraType.FIRST_PERSON));
    }

    /**
     * A floating island like the herald's sanctum in the air over the stage (which is taken away): a disc of radius
     * {@link #HD_ISLAND_R}, its top of starstone bricks with rings of orange glass, a rim of starlit starstone, a raw gold
     * dais; six gold pillars round it (its cover from the supernova); under it an upturned cone of starstone.
     */
    private static void heraldIsland(ServerPlayer p) {
        cmd(p, "tick unfreeze");
        discardBosses(p);
        cmd(p, "kill @e[type=minecraft:armor_stand]");
        cmd(p, "kill @e[type=celestialascent:warning_zone]");
        cmd(p, "kill @e[type=celestialascent:ember_acolyte]");
        cmd(p, "fill -24 199 -12 24 212 24 minecraft:air");
        cmd(p, "fill -14 170 -8 14 198 20 minecraft:air");
        var level = p.serverLevel();
        int r = (int) Math.ceil(HD_ISLAND_R);
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                double d = Math.hypot(dx, dz);
                if (d > HD_ISLAND_R + 0.5) continue;
                int thick = 3 + (int) (Math.pow(Math.max(0, 1 - d / (HD_ISLAND_R + 1)), 0.7) * 8);
                net.minecraft.world.level.block.state.BlockState top = d > HD_ISLAND_R - 1
                        ? com.celestialascent.stars.Stars.STARLIT_STARSTONE.get().defaultBlockState()
                        : ((int) d % 5 == 0 && d > 2.5) ? net.minecraft.world.level.block.Blocks.ORANGE_STAINED_GLASS.defaultBlockState()
                        : com.celestialascent.stars.Stars.STARSTONE_BRICKS.get().defaultBlockState();
                for (int k = 0; k < thick; k++) {
                    net.minecraft.core.BlockPos at = new net.minecraft.core.BlockPos(HD_ISLAND_X + dx, HD_ISLAND_TOP - k, HD_ISLAND_Z + dz);
                    level.setBlock(at, k == 0 ? top : com.celestialascent.stars.Stars.STARSTONE.get().defaultBlockState(), 2);
                }
            }
        }
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                level.setBlock(new net.minecraft.core.BlockPos(HD_ISLAND_X + dx, HD_ISLAND_TOP + 1, HD_ISLAND_Z + dz),
                        net.minecraft.world.level.block.Blocks.RAW_GOLD_BLOCK.defaultBlockState(), 2);
            }
        }
        for (int i = 0; i < 6; i++) {
            double a = Math.PI * 2 * i / 6 + 0.3;
            int x = (int) Math.round(HD_ISLAND_X + Math.cos(a) * 10), z = (int) Math.round(HD_ISLAND_Z + Math.sin(a) * 10);
            for (int y = 1; y <= 3 + i % 3; y++) {
                level.setBlock(new net.minecraft.core.BlockPos(x, HD_ISLAND_TOP + y, z), net.minecraft.world.level.block.Blocks.GOLD_BLOCK.defaultBlockState(), 2);
            }
        }
        cmd(p, "time set 6000");
    }

    /**
     * The arena on the island, from above: before the fight, at stage 2 and stage 3 (sun fire kindled round it, sparing
     * where anyone stands), during (its rain of fire, forced on a stand), and after the death scene (it must match
     * "before"); then the stage-2 kindling from in front at eye height; and the patches' stand-in when arena edits are
     * refused (mob griefing off): steady zones. Its attribute health is capped at 1024, so 600 and 300 are its stages 2
     * and 3.
     */
    private static void heraldArenaShots() {
        String herald = "summon celestialascent:sun_herald " + HD_ISLAND_X + " 201 " + HD_ISLAND_Z
                + " {Rotation:[180f,0f],PersistenceRequired:1b,IntroDone:1b}";
        step(50, "boss2_sun_herald_arena_before", 0, 0, CameraType.FIRST_PERSON, p -> {
            heraldIsland(p);
            cmd(p, herald);
            look(p, -15, 215, -11, 0, 199, 6);
        });
        step(60, "boss2_sun_herald_arena_phase2", 0, 0, "data merge entity @e[type=celestialascent:sun_herald,limit=1] {Health:600f}");
        step(90, "boss2_sun_herald_arena_phase3", 0, 0, "data merge entity @e[type=celestialascent:sun_herald,limit=1] {Health:300f}");
        step(70, "boss2_sun_herald_arena_during", 0, 0, CameraType.FIRST_PERSON, p -> {
            cmd(p, "kill @e[type=celestialascent:ember_acolyte]");
            cmd(p, "summon armor_stand 4 200 0 {Rotation:[0f,0f]}");
            heraldForce(p, "heliacal_rise");
        });
        step(180, "boss2_sun_herald_arena_after", 0, 0, CameraType.FIRST_PERSON, p -> {
            cmd(p, "kill @e[type=minecraft:armor_stand]");
            cmd(p, "kill @e[type=celestialascent:sun_herald]");
        });
        step(40, "boss2_sun_herald_stage2_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
            heraldIsland(p);
            cmd(p, herald);
            look(p, -2, 201.62, -4, 0, 201, 6);
        });
        step(34, "boss2_sun_herald_stage2", 0, 0, "data merge entity @e[type=celestialascent:sun_herald,limit=1] {Health:600f}");
        step(60, "boss2_sun_herald_stage2_end", 0, 0, CameraType.FIRST_PERSON, p -> {});
        step(40, "boss2_sun_herald_fallback_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
            heraldIsland(p);
            cmd(p, "gamerule mobGriefing false");
            cmd(p, herald);
            look(p, -15, 215, -11, 0, 199, 6);
        });
        step(40, "boss2_sun_herald_arena_fallback", 0, 0, "data merge entity @e[type=celestialascent:sun_herald,limit=1] {Health:600f}");
        step(20, "boss2_sun_herald_arena_fallback_close", 0, 0, CameraType.FIRST_PERSON, p -> {
            cmd(p, "gamerule mobGriefing true");
            look(p, -12, 207, -10, 0, 200, 4);
        });
        STEPS.add(new Step(5, p -> {
            discardBosses(p);
            cmd(p, "kill @e[type=celestialascent:ember_acolyte]");
            cmd(p, "fill -14 170 -8 14 198 20 minecraft:air");
        }, null, 0, 0, CameraType.FIRST_PERSON));
    }

    /** A Sun Herald without AI (no intro), for Ember Acolytes to belong to. */
    private static CelestialBoss showHerald(ServerPlayer p, double x, double y, double z, float yaw) {
        CelestialBoss s = com.celestialascent.stars.Stars.HERALD.get().create(p.serverLevel());
        s.moveTo(x, y, z, yaw, 0);
        s.setYHeadRot(yaw);
        s.setYBodyRot(yaw);
        s.setNoAi(true);
        s.skipIntro();
        s.setPersistenceRequired();
        p.serverLevel().addFreshEntity(s);
        return s;
    }

    /** An Ember Acolyte of that herald without AI, facing {@code yaw}; {@code emerging}: it appears, playing its spawn. */
    private static void showAcolyte(ServerPlayer p, CelestialBoss herald, double x, double y, double z, float yaw, boolean emerging) {
        var m = com.celestialascent.stars.Stars.EMBER_ACOLYTE.get().create(p.serverLevel());
        m.moveTo(x, y, z, yaw, 0);
        m.setYHeadRot(yaw);
        m.setYBodyRot(yaw);
        m.setNoAi(true);
        m.setBoss(herald);
        if (emerging) m.startEmerging();
        p.serverLevel().addFreshEntity(m);
    }

    /** The acolyte shots' stage: unfrozen, smooth quartz, the time of day, a herald behind the camera. */
    private static CelestialBoss acolyteStage(ServerPlayer p, int time) {
        cmd(p, "tick unfreeze");
        aiStage(p, "smooth_quartz", time);
        cmd(p, "kill @e[type=minecraft:pig]");
        return showHerald(p, 0.5, 200, -24, 0);
    }

    /**
     * The Ember Acolyte: up close in a front three-quarter view at its own height, three of them before the herald for
     * scale, its spawn caught mid-way, its searing touch at the tell and the thrust, its death, then at night (its glow).
     */
    private static void heraldMinionShots() {
        String cam = "tp @s 0.5 201.2 1.0 0 10";
        step(60, "boss2_minion_ember_acolyte", 0, 10, CameraType.FIRST_PERSON, p -> {
            CelestialBoss s = acolyteStage(p, 6000);
            showAcolyte(p, s, 0.5, 200, 4.5, 150, false);
            cmd(p, "gamemode spectator");
            cmd(p, cam);
        });
        step(60, "boss2_minion_ember_acolyte_group", 0, 7, CameraType.FIRST_PERSON, p -> {
            cmd(p, "tick unfreeze");
            aiStage(p, "smooth_quartz", 6000);
            CelestialBoss s = showHerald(p, 0.5, 200, 10.5, 180);
            showAcolyte(p, s, -2.6, 200, 5.4, 210, false);
            showAcolyte(p, s, 3.2, 200, 4.9, 150, false);
            showAcolyte(p, s, 1.0, 200, 3.2, 176, false);
            cmd(p, "gamemode spectator");
            cmd(p, "tp @s 0.5 202.4 -4.6 0 6");
        });
        for (int t : new int[]{6, 12}) {
            step(t, "boss2_minion_ember_acolyte_spawn_t" + t, 0, 8, CameraType.FIRST_PERSON, p -> {
                CelestialBoss s = acolyteStage(p, 6000);
                showAcolyte(p, s, 0.5, 200, 4.5, 150, true);
                cmd(p, "gamemode spectator");
                cmd(p, cam);
            });
        }
        step(30, "boss2_minion_ember_acolyte_swing_setup", 0, 8, CameraType.FIRST_PERSON, p -> {
            CelestialBoss s = acolyteStage(p, 6000);
            showAcolyte(p, s, 0.5, 200, 4.5, 120, false);
            cmd(p, "gamemode spectator");
            cmd(p, cam);
        });
        step(8, "boss2_minion_ember_acolyte_swing", 0, 8, CameraType.FIRST_PERSON,
                p -> forShardlings(p, m -> m.triggerAnim("attack", "attack")));
        step(30, "boss2_minion_ember_acolyte_swing_end", 0, 8, CameraType.FIRST_PERSON, p -> {});
        step(12, "boss2_minion_ember_acolyte_swing_impact", 0, 8, CameraType.FIRST_PERSON,
                p -> forShardlings(p, m -> m.triggerAnim("attack", "attack")));
        for (int t : new int[]{7, 12}) {
            step(30, "boss2_minion_ember_acolyte_death_setup_t" + t, 0, 8, CameraType.FIRST_PERSON, p -> {
                CelestialBoss s = acolyteStage(p, 6000);
                showAcolyte(p, s, 0.5, 200, 4.5, 140, false);
                cmd(p, "gamemode spectator");
                cmd(p, cam);
            });
            step(t, "boss2_minion_ember_acolyte_death_t" + t, 0, 8, CameraType.FIRST_PERSON, p -> forShardlings(p, m -> m.kill()));
        }
        step(60, "boss2_minion_ember_acolyte_night", 0, 7, CameraType.FIRST_PERSON, p -> {
            cmd(p, "tick unfreeze");
            aiStage(p, "smooth_quartz", 18000);
            CelestialBoss s = showHerald(p, 0.5, 200, 10.5, 180);
            showAcolyte(p, s, -2.6, 200, 5.4, 210, false);
            showAcolyte(p, s, 3.2, 200, 4.9, 150, false);
            showAcolyte(p, s, 1.0, 200, 3.2, 176, false);
            cmd(p, "gamemode spectator");
            cmd(p, "tp @s 0.5 202.4 -4.6 0 6");
        });
        STEPS.add(new Step(5, p -> {
            cmd(p, "gamemode creative");
            cmd(p, "time set 6000");
            discardBosses(p);
        }, null, 0, 0, CameraType.FIRST_PERSON));
    }

    // ------------------------------------------------------------------ Sentinel Construct (empire lane)

    private static final double SC_X = 0, SC_Y = 200, SC_Z = 10;
    /** The latest impact tick of a Sentinel Construct attack, so a frozen shot waits long enough for its /tick step. */
    private static final int SC_LATEST_IMPACT = 20;

    /**
     * The Sentinel Construct's full tour (its 2.0 set):
     * <ul>
     *   <li>the intro with its letterbox and title card, in English and German ({@code hud_boss2_sentinel_construct_intro}),
     *       then the intro animation frozen at its moments (powered down, the surges, coming online, risen, scanning, the
     *       guard);</li>
     *   <li>every attack frozen two ticks before its impact (its zone) and at moments after it (beams, shells, the dash,
     *       the drones), on its impact tick from where a fighter stands ({@code _impact}, the clip's impact pose) and at
     *       named poses ({@code _pose_t<k>}); the laser's sight line from its target's own eyes as it flares
     *       ({@code _laser_sight});</li>
     *   <li>both stage changes, the stagger, the death early, mid and late, also with cinematic scenes off;</li>
     *   <li>the blends around an attack's start and end and a stagger's start;</li>
     *   <li>the stand and walk loops of each stage, the anti-air move from the side, the minion beside it;</li>
     *   <li>the arena (its pylons) before, as they rise, during the fight (a zap warning), at stage 3 and after it (it
     *       must match before), and its Shield Drone close up, appearing, shielding the Construct and breaking apart.</li>
     * </ul>
     * Every step is named boss2_sentinel_construct_*, hud_boss2_sentinel_construct_* or boss2_minion_shield_drone*, so
     * -PshowcaseOnly="(hud_)?boss2_(sentinel_construct|minion_shield_drone).*" runs exactly these.
     */
    private static void sentinelShots() {
        sentinelIntroShots();
        // {attack, phase, target, wide frames and close frames: ticks after the impact (negative: before)}
        Object[][] attacks = {
                {"laser", 0, "stand", new int[]{-2, 6}, new int[]{0, 12}},
                {"stomp", 0, "stand_near", new int[]{-2, 1}, new int[]{0}},
                {"sweep_laser", 0, "stand", new int[]{-2, 5, 12}, new int[]{0, 10}},
                {"mortar_salvo", 0, "stand_far", new int[]{1, 12, 21}, new int[]{0}},
                {"tracking_laser", 0, "flier", new int[]{-2, 2}, new int[]{0}},
                {"charge", 1, "stand_far", new int[]{-2, 6}, new int[]{0}},
                {"shield_drones", 1, "stand", new int[]{44}, new int[]{0}}, // wide: its spawn over, the drones on their orbit
                {"overload", 2, "stand", new int[]{-2, 15, 40}, new int[]{0, 20}},
                {"self_repair", 2, "stand", new int[]{20}, new int[]{0, 30}},
        };
        for (Object[] a : attacks) {
            for (int frame : (int[]) a[3]) sentinelAttackShot((String) a[0], (Integer) a[1], (String) a[2], frame, false);
            for (int frame : (int[]) a[4]) sentinelAttackShot((String) a[0], (Integer) a[1], (String) a[2], frame, true);
        }
        sentinelSightShot();
        sentinelSceneShots();
        sentinelBlendShots();
        sentinelLoopShots();
        sentinelArenaShots();
        sentinelMinionShots();
        sentinelFxShots();
        STEPS.add(new Step(5, p -> {
            cmd(p, "tick unfreeze");
            discardBosses(p);
            cmd(p, "gamemode creative");
            p.getAbilities().flying = true;
            p.onUpdateAbilities();
        }, null, 0, 0, CameraType.FIRST_PERSON));
    }

    /**
     * One attack frame: a fresh stage, the Construct in {@code phase} and its target, the attack frozen {@code frame} ticks
     * after its impact; {@code close}: from where a fighter stands, at a player's eye height ({@code _impact} on the impact
     * tick, the clip's impact pose; {@code _pose_t<k>} after it).
     */
    private static void sentinelAttackShot(String id, int phase, String target, int frame, boolean close) {
        String shot = "boss2_sentinel_construct_" + id + (close ? (frame == 0 ? "_impact" : "_pose_t" + frame) : frame < 0 ? "" : "_t" + frame);
        step(40, shot + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
            cmd(p, "tick unfreeze");
            aiStage(p, "grass_block", 6000);
            cmd(p, "kill @e[type=celestialascent:warning_zone]");
            cmd(p, "kill @e[type=celestialascent:shield_drone]");
            cmd(p, "summon celestialascent:sentinel_construct " + SC_X + " " + SC_Y + " " + SC_Z
                    + " {Rotation:[180f,0f],PersistenceRequired:1b,IntroDone:1b,Phase:" + phase + "}");
            switch (target) {
                case "flier" -> cmd(p, "summon armor_stand -3 207 3 {NoGravity:1b,ShowArms:1b,Rotation:[150f,0f],"
                        + "ArmorItems:[{id:\"minecraft:iron_boots\",count:1},{id:\"minecraft:iron_leggings\",count:1},"
                        + "{id:\"minecraft:elytra\",count:1},{id:\"minecraft:iron_helmet\",count:1}]}");
                case "stand_far" -> cmd(p, "summon armor_stand 0 200 0 {Rotation:[0f,0f]}");
                case "stand_near" -> cmd(p, "summon armor_stand 0 200 7 {Rotation:[0f,0f]}");
                default -> cmd(p, "summon armor_stand 0 200 4 {Rotation:[0f,0f]}");
            }
            boolean high = id.equals("mortar_salvo") || id.equals("overload") || id.equals("sweep_laser") || id.equals("charge");
            if (close && id.equals("charge")) look(p, -6, 200, 3.5, 0, 201.2, 8); // from its side as it bursts off
            else if (close && id.equals("tracking_laser")) look(p, -5, 200, 4, 0, 202.2, 10);
            else if (close && id.equals("self_repair")) look(p, -1.4, 200, 4.4, 0, 200.9, 10); // from the front: both plates and their beams
            else if (close) sentinelEye(p);
            else if (id.equals("tracking_laser")) look(p, -12, 205, 0, -1, 203, 6);
            else if (id.equals("shield_drones") || id.equals("self_repair")) look(p, -6.5, 203.5, 3.5, 0, 201.5, 10);
            else if (high) look(p, -15, 216, -7, 0, 200, 7);
            else look(p, -11, 207, -1, 0, 200, 6);
        });
        step(Math.max(25, SC_LATEST_IMPACT + 1 + frame + 10), shot, 0, 0, CameraType.FIRST_PERSON, p -> {
            CelestialBoss boss = sentinelForce(p, id);
            if (boss == null) return;
            cmd(p, "tick freeze");
            cmd(p, "tick step " + (boss.attack(id).impactTick() + 1 + frame));
        });
    }

    /** The Sentinel Construct near the camera player (the shots summon one at a time), or null. */
    private static com.celestialascent.empire.SentinelConstruct sentinel(ServerPlayer p) {
        return p.serverLevel().getEntitiesOfClass(com.celestialascent.empire.SentinelConstruct.class, p.getBoundingBox().inflate(48))
                .stream().findFirst().orElse(null);
    }

    /**
     * The camera of the scenes with a title card (the intro, the stage changes, the death): 8 blocks out at eye height,
     * looking down past its feet, so the whole Construct stands above the card in the lower middle of the screen.
     */
    private static void sentinelCard(ServerPlayer p) {
        look(p, -2.8, 200, 2.5, 0, 199.7, 10);
    }

    /** The camera of the pose shots: where a player fighting it stands, at a player's eye height, in front to its right. */
    private static void sentinelEye(ServerPlayer p) {
        look(p, -3.4, 200, 5.2, 0, 201.5, 10);
    }

    private static String sentinelSummon(int phase, boolean ai) {
        return "summon celestialascent:sentinel_construct " + SC_X + " " + SC_Y + " " + SC_Z + " {Rotation:[180f,0f],PersistenceRequired:1b,"
                + "IntroDone:1b,Phase:" + phase + (ai ? "" : ",NoAI:1b") + "}";
    }

    /**
     * The intro: the showcase player's Sentinel Construct kill is forgotten first (else the 40-tick veterans' intro, without
     * a card). The HUD shot comes 46 ticks in: it has come online and risen, the card is fully in. Then the animation,
     * frozen at its clip ticks ({@link CelestialBoss#sceneTickOf}: the intro starts on the Construct's first tick).
     */
    private static void sentinelIntroShots() {
        for (String sfx : new String[]{"", "_de"}) {
            step(40, "hud_boss2_sentinel_construct_intro" + sfx + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
                cmd(p, "tick unfreeze");
                aiStage(p, "grass_block", 6000);
                cmd(p, "kill @e[type=celestialascent:warning_zone]");
                forgetKill(p, "sentinel_construct");
                if (sfx.equals("_de")) client(() -> {
                    if (languageBefore == null) languageBefore = Minecraft.getInstance().options.languageCode;
                    language("de_de");
                });
                look(p, 0, 200, 2, 0, 199.7, 10); // looking down past its feet: it stands above the card
            });
            step(56, "hud_boss2_sentinel_construct_intro" + sfx, 0, 0, CameraType.FIRST_PERSON, p -> {
                cmd(p, "summon celestialascent:sentinel_construct " + SC_X + " " + SC_Y + " " + SC_Z + " {Rotation:[180f,0f],PersistenceRequired:1b}");
                look(p, 0, 200, 2, 0, 199.7, 10); // looking down past its feet: it stands above the card
            });
        }
        STEPS.add(new Step(10, p -> client(() -> {
            if (languageBefore != null) language(languageBefore);
            languageBefore = null;
        }), null, 0, 0, CameraType.FIRST_PERSON));
        for (int t : new int[]{4, 9, 15, 22, 30, 40, 54, 70, 92}) {
            step(20, "boss2_sentinel_construct_intro_t" + t + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
                cmd(p, "tick unfreeze");
                aiStage(p, "grass_block", 6000);
                forgetKill(p, "sentinel_construct");
                sentinelCard(p);
            });
            step(t + FROZEN_MARGIN, "boss2_sentinel_construct_intro_t" + t, 0, 0, CameraType.FIRST_PERSON, p -> {
                cmd(p, "summon celestialascent:sentinel_construct " + SC_X + " " + SC_Y + " " + SC_Z + " {Rotation:[180f,0f],PersistenceRequired:1b}");
                cmd(p, "tick freeze");
                var boss = sentinel(p);
                if (boss != null) cmd(p, "tick step " + (1 + boss.sceneTickOf(com.celestialascent.boss.BossScene.INTRO, t)));
            });
        }
        STEPS.add(new Step(5, Showcase::restoreKills, null, 0, 0, CameraType.FIRST_PERSON));
    }

    /**
     * The laser's sight line from its target's own eyes in the windup's last ticks (it widens over the last
     * {@link com.celestialascent.empire.SentinelConstruct#SIGHT_FLARE}): early in the windup (thin) and the tick before
     * it fires (flared).
     */
    private static void sentinelSightShot() {
        for (int before : new int[]{8, 1}) {
            String shot = "boss2_sentinel_construct_laser_sight" + (before == 1 ? "" : "_early");
            step(40, shot + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
                cmd(p, "tick unfreeze");
                aiStage(p, "grass_block", 6000);
                cmd(p, "kill @e[type=celestialascent:warning_zone]");
                cmd(p, sentinelSummon(0, true));
                cmd(p, "summon armor_stand 0 200 0 {Rotation:[0f,0f],Invisible:1b}");
                look(p, 0.4, 200, -0.6, 0, 202.4, 10); // the stand's eyes, a little to its side
            });
            step(SC_LATEST_IMPACT + 12, shot, 0, 0, CameraType.FIRST_PERSON, p -> {
                CelestialBoss boss = sentinelForce(p, "laser");
                if (boss == null) return;
                cmd(p, "tick freeze");
                cmd(p, "tick step " + (boss.attack("laser").impactTick() + 1 - before));
            });
        }
    }

    /**
     * The scenes frozen at their clip ticks ({@link CelestialBoss#sceneTickOf}): each stage change (stage 2 at 10, 18 and
     * 40: hunched as the cannons grow, rearing up, the hold; stage 3 at 4, 14 and 24: slammed forward, rearing up with
     * its plates spinning, the crouch), the stagger (rocked, kneeling, twitching, rising) and the death (death_1 kneeling
     * with its plates dropped, death_2 slumped onto its fists, death_3 flying apart), the death also with cinematic scenes
     * off. The health change or hit takes effect on its next tick, hence one tick more of /tick step.
     */
    private static void sentinelSceneShots() {
        int[][] stages = {{1, 10}, {1, 18}, {1, 40}, {2, 4}, {2, 14}, {2, 24}};
        for (int[] st : stages) {
            int to = st[0], t = st[1];
            String shot = "boss2_sentinel_construct_phase" + (to + 1) + "_t" + t;
            step(30, shot + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
                cmd(p, "tick unfreeze");
                aiStage(p, "grass_block", 6000);
                cmd(p, "kill @e[type=celestialascent:warning_zone]");
                cmd(p, sentinelSummon(to - 1, true));
                sentinelCard(p);
                cmd(p, "gamemode spectator"); // the stage change's shockwave pushes every other player back
            });
            step(t + FROZEN_MARGIN, shot, 0, 0, CameraType.FIRST_PERSON, p -> {
                cmd(p, "data merge entity @e[type=celestialascent:sentinel_construct,limit=1] {Health:" + (to == 1 ? 180 : 80) + "f}");
                cmd(p, "tick freeze");
                var boss = sentinel(p);
                if (boss != null) cmd(p, "tick step " + (1 + boss.sceneTickOf(com.celestialascent.boss.BossScene.TRANSITION, t)));
            });
        }
        step(5, null, 0, 0, "gamemode creative");
        for (int t : new int[]{4, 12, 26, 42}) {
            String shot = "boss2_sentinel_construct_stagger" + (t == 12 ? "" : "_t" + t);
            step(30, shot + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
                cmd(p, "tick unfreeze");
                aiStage(p, "grass_block", 6000);
                cmd(p, sentinelSummon(0, true));
                sentinelEye(p);
            });
            step(t + FROZEN_MARGIN, shot, 0, 0, CameraType.FIRST_PERSON, p -> {
                int lag = 0;
                for (CelestialBoss b : p.serverLevel().getEntitiesOfClass(CelestialBoss.class, p.getBoundingBox().inflate(32))) {
                    b.hurt(b.damageSources().indirectMagic(p, p), (float) (0.07 * b.effectiveMaxHealth())); // past its armor
                    b.addPoise(CelestialBoss.POISE_SHARE);
                    lag = b.clipLag();
                }
                cmd(p, "tick freeze");
                cmd(p, "tick step " + (t + 1 + lag));
            });
        }
        sentinelDeathShots("");
        sentinelShortShots();
        STEPS.add(new Step(5, p -> {
            if (scenesBefore == null) scenesBefore = com.celestialascent.core.ModConfig.CINEMATIC_SCENES.get();
            com.celestialascent.core.ModConfig.CINEMATIC_SCENES.set(false);
        }, null, 0, 0, CameraType.FIRST_PERSON));
        sentinelDeathShots("_plain");
        STEPS.add(new Step(5, p -> {
            cmd(p, "tick unfreeze");
            if (scenesBefore != null) com.celestialascent.core.ModConfig.CINEMATIC_SCENES.set(scenesBefore);
            scenesBefore = null;
        }, null, 0, 0, CameraType.FIRST_PERSON));
    }

    /**
     * The death's last two short circuits (the masts', the head's), frozen on the DEATH tick their sparks fly
     * ({@code SentinelConstruct.DEATH_SHORTS} + 2, as its deathFx): they must spring from the knelt Construct's masts and
     * chin, not above them.
     */
    private static void sentinelShortShots() {
        String[] parts = {"masts", "head"};
        int[] at = {com.celestialascent.empire.SentinelConstruct.DEATH_SHORTS.get(2) + 2, com.celestialascent.empire.SentinelConstruct.DEATH_SHORTS.get(3) + 2};
        for (int k = 0; k < 2; k++) {
            int t = at[k];
            String shot = "boss2_sentinel_construct_death_short_" + parts[k];
            step(30, shot + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
                cmd(p, "tick unfreeze");
                aiStage(p, "grass_block", 6000);
                cmd(p, sentinelSummon(0, true));
                // Looking down past its knees, so it kneels above the death's card: the masts from behind it, to its
                // left; the head from in front, to its left.
                if (t == at[0]) look(p, -4.0, 200, 14.5, 0, 199.2, 10.4);
                else look(p, -2.5, 200, 5.5, 0, 199.3, 9.6);
            });
            step(t + FROZEN_MARGIN, shot, 0, 0, CameraType.FIRST_PERSON, p -> {
                var boss = sentinel(p);
                cmd(p, "kill @e[type=celestialascent:sentinel_construct]");
                cmd(p, "tick freeze");
                if (boss != null) cmd(p, "tick step " + boss.sceneTickOf(com.celestialascent.boss.BossScene.DEATH, t));
            });
        }
    }

    /** The death at clip ticks 36, 80 and 100 on the DEATH tick that shows each ({@code suffix} "_plain": scenes off). */
    private static void sentinelDeathShots(String suffix) {
        String[] deaths = {"death_1", "death_2", "death_3"};
        int[] at = {36, 80, 100};
        for (int k = 0; k < 3; k++) {
            int t = at[k];
            String shot = "boss2_sentinel_construct_" + deaths[k] + suffix;
            step(30, shot + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
                cmd(p, "tick unfreeze");
                aiStage(p, "grass_block", 6000);
                cmd(p, sentinelSummon(0, true));
                sentinelCard(p); // the death has its card too
            });
            step(t + FROZEN_MARGIN, shot, 0, 0, CameraType.FIRST_PERSON, p -> {
                var boss = sentinel(p);
                cmd(p, "kill @e[type=celestialascent:sentinel_construct]");
                cmd(p, "tick freeze");
                if (boss != null) cmd(p, "tick step " + boss.sceneTickOf(com.celestialascent.boss.BossScene.DEATH, t));
            });
        }
    }

    /**
     * The blends where a pop would show, frame by frame: the overload forced from the stage-3 idle (it starts and ends on
     * idle_p3's base pose), 0 (still idle) to 6 ticks; its end back into the idle; and the head as a stagger starts (the
     * look fades while the stagger clip takes the head over).
     */
    private static void sentinelBlendShots() {
        sentinelSequence("boss2_sentinel_construct_blend_start", 2, true, p -> sentinelForce(p, "overload"), 0, new int[]{1, 2, 3, 4, 5, 6});
        sentinelSequence("boss2_sentinel_construct_blend_end", 2, true, p -> sentinelForce(p, "overload"), 94, new int[]{96, 97, 98, 100, 102});
        sentinelSequence("boss2_sentinel_construct_blend_stagger", 0, false, p -> {
            for (CelestialBoss b : p.serverLevel().getEntitiesOfClass(CelestialBoss.class, p.getBoundingBox().inflate(32))) {
                b.hurt(b.damageSources().indirectMagic(p, p), (float) (0.07 * b.effectiveMaxHealth())); // past its armor
                b.addPoise(CelestialBoss.POISE_SHARE);
            }
        }, 0, new int[]{1, 2, 3, 4, 5, 7});
    }

    /**
     * One Construct frozen idle ({@code <name>_t0}), then {@code start} and a shot at each of {@code frames} (as frostSequence).
     * With the {@code stand} as its target it waits without AI, facing the stand straight ahead, until {@code start}
     * forces the attack ({@link #sentinelForce} turns the AI on): idle goals would have turned it away, and the frames
     * would show it turning back instead of the pose blend.
     */
    private static void sentinelSequence(String name, int phase, boolean stand, Consumer<ServerPlayer> start, int skip, int[] frames) {
        step(40, name + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
            cmd(p, "tick unfreeze");
            aiStage(p, "grass_block", 6000);
            cmd(p, "kill @e[type=celestialascent:warning_zone]");
            cmd(p, sentinelSummon(phase, !stand));
            if (stand) cmd(p, "summon armor_stand 0 200 4 {Rotation:[0f,0f]}");
            sentinelEye(p);
        });
        step(10, skip > 0 ? null : name + "_t0", 0, 0, CameraType.FIRST_PERSON, p -> cmd(p, "tick freeze"));
        int[] at = {0};
        for (int k : frames) {
            int from = at[0];
            at[0] = k;
            step(10 + (from == 0 ? skip : 0), name + "_t" + k, 0, 0, CameraType.FIRST_PERSON, p -> {
                if (from == 0) start.accept(p);
                cmd(p, "tick step " + (k - from));
            });
        }
        STEPS.add(new Step(5, p -> cmd(p, "tick unfreeze"), null, 0, 0, CameraType.FIRST_PERSON));
    }

    /**
     * The base loops: the three stand loops side by side (stage 1, 2, 3 from left to right), each stage's alone, each
     * stage's walk across the view; the tracking laser from the side (anti-air: the beam on the flier) and a drone beside
     * the Construct.
     */
    private static void sentinelLoopShots() {
        step(50, "boss2_sentinel_construct_idles", 0, 4, CameraType.FIRST_PERSON, p -> {
            cmd(p, "tick unfreeze");
            aiStage(p, "grass_block", 6000);
            for (int k = 0; k < 3; k++) {
                cmd(p, "summon celestialascent:sentinel_construct " + ((1 - k) * 4) + " 200 8 {NoAI:1b,Rotation:[180f,0f],PersistenceRequired:1b,IntroDone:1b,Phase:" + k + "}");
            }
            cmd(p, "tp @s 0 201.6 -3.5 0 4");
        });
        for (int k = 0; k < 3; k++) {
            int phase = k;
            step(40, "boss2_sentinel_construct_idle_p" + (k + 1), 0, 0, CameraType.FIRST_PERSON, p -> {
                cmd(p, "tick unfreeze");
                aiStage(p, "grass_block", 6000);
                cmd(p, sentinelSummon(phase, false));
                sentinelEye(p);
            });
        }
        for (int k = 0; k < 3; k++) {
            int phase = k;
            String shot = "boss2_sentinel_construct_walk_p" + (k + 1);
            step(10, shot + "_setup", 0, 6, CameraType.FIRST_PERSON, p -> {
                cmd(p, "tick unfreeze");
                aiStage(p, "grass_block", 6000);
                cmd(p, "summon celestialascent:sentinel_construct -10 200 8 {Rotation:[-90f,0f],PersistenceRequired:1b,IntroDone:1b,Phase:" + phase + "}");
                look(p, 2.5, 200, 2.0, -4.5, 201.2, 8); // it walks east, toward the camera
            });
            step(36, shot, 0, 6, CameraType.FIRST_PERSON, p -> {
                for (CelestialBoss b : p.serverLevel().getEntitiesOfClass(CelestialBoss.class, p.getBoundingBox().inflate(48))) {
                    b.getNavigation().moveTo(16, 200, 8, 1.0);
                }
            });
            step(6, shot + "_2", 0, 6, CameraType.FIRST_PERSON, p -> {});
        }
        step(40, "boss2_sentinel_construct_antiair_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
            cmd(p, "tick unfreeze");
            aiStage(p, "grass_block", 6000);
            cmd(p, sentinelSummon(0, true));
            cmd(p, "summon armor_stand 0 207 3 {NoGravity:1b,ShowArms:1b,Rotation:[180f,0f],"
                    + "ArmorItems:[{id:\"minecraft:iron_boots\",count:1},{id:\"minecraft:iron_leggings\",count:1},"
                    + "{id:\"minecraft:elytra\",count:1},{id:\"minecraft:iron_helmet\",count:1}]}");
            look(p, -9.5, 203, 5.5, 0, 204.2, 6.5);
        });
        step(26, "boss2_sentinel_construct_antiair", 0, 0, CameraType.FIRST_PERSON, p -> {
            CelestialBoss boss = sentinelForce(p, "tracking_laser");
            if (boss == null) return;
            cmd(p, "tick freeze");
            cmd(p, "tick step " + (boss.attack("tracking_laser").impactTick() + 1 + 2));
        });
        step(60, "boss2_sentinel_construct_minion", 0, 6, CameraType.FIRST_PERSON, p -> {
            cmd(p, "tick unfreeze");
            aiStage(p, "grass_block", 6000);
            CelestialBoss boss = showSentinel(p, 0.5, 200, 10.5, 180);
            showDrone(p, boss, -2.5, 201.2, 6.5, 200, false, -1);
            showDrone(p, boss, 3.2, 201.6, 6.0, 158, false, -1);
            cmd(p, "tp @s 0.5 200.4 3.0 0 6");
        });
    }

    /** Forces one of the Sentinel Construct's attacks on the stand around it; the Construct, or null. */
    private static CelestialBoss sentinelForce(ServerPlayer p, String id) {
        var level = p.serverLevel();
        CelestialBoss boss = level.getEntitiesOfClass(com.celestialascent.empire.SentinelConstruct.class, p.getBoundingBox().inflate(48))
                .stream().findFirst().orElse(null);
        net.minecraft.world.entity.LivingEntity target = level.getEntitiesOfClass(net.minecraft.world.entity.decoration.ArmorStand.class,
                p.getBoundingBox().inflate(48)).stream().findFirst().orElse(null);
        if (boss == null || target == null) return null;
        // Nothing of its own after the forced attack: a frame past its end shows what that attack left (its drones).
        for (com.celestialascent.boss.BossAttack a : boss.moveset()) boss.setCooldown(a, 10_000);
        boss.setNoAi(false); // a Construct that waited facing the stand (sentinelSequence)
        boss.setTarget(target);
        boss.forceAttack(id, target);
        return boss;
    }

    /**
     * The arena from above: before, the pylons risen during the stage change (about 1.5 s in), the fight going on with
     * the pylons' warning circles out (a zap 1 s later), and after the death scene (it must match before).
     */
    private static void sentinelArenaShots() {
        String boss = "summon celestialascent:sentinel_construct " + SC_X + " " + SC_Y + " " + SC_Z
                + " {Rotation:[180f,0f],PersistenceRequired:1b,IntroDone:1b}";
        step(40, "boss2_sentinel_construct_arena_before", 0, 0, CameraType.FIRST_PERSON, p -> {
            cmd(p, "tick unfreeze");
            aiStage(p, "grass_block", 6000);
            cmd(p, "kill @e[type=celestialascent:warning_zone]");
            cmd(p, "kill @e[type=celestialascent:shield_drone]");
            cmd(p, "fill -6 199 4 -2 199 8 minecraft:stone");
            cmd(p, boss);
            look(p, -20, 222, -12, 0, 199, 10);
        });
        step(30, "boss2_sentinel_construct_arena_phase2", 0, 0,
                "data merge entity @e[type=celestialascent:sentinel_construct,limit=1] {Health:180f}");
        // The scene runs 70 ticks; 60 ticks after it the pylons show their warning circles, for 20 ticks.
        step(108, "boss2_sentinel_construct_arena_during", 0, 0, CameraType.FIRST_PERSON, p -> {});
        step(40, "boss2_sentinel_construct_arena_phase3", 0, 0,
                "data merge entity @e[type=celestialascent:sentinel_construct,limit=1] {Health:80f}");
        step(165, "boss2_sentinel_construct_arena_after", 0, 0, CameraType.FIRST_PERSON,
                p -> cmd(p, "kill @e[type=celestialascent:sentinel_construct]"));
        step(30, "boss2_sentinel_construct_pylon_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
            aiStage(p, "grass_block", 6000);
            cmd(p, "kill @e[type=celestialascent:warning_zone]");
            cmd(p, boss);
            look(p, 0, 202, -5, 0, 202, 10);
        });
        step(30, "boss2_sentinel_construct_stage2", 0, 0,
                "data merge entity @e[type=celestialascent:sentinel_construct,limit=1] {Health:180f}");
        step(80, "boss2_sentinel_construct_stage2_end", 0, 0, CameraType.FIRST_PERSON, p -> {});
        step(30, "boss2_sentinel_construct_stage3", 0, 0,
                "data merge entity @e[type=celestialascent:sentinel_construct,limit=1] {Health:80f}");
    }

    /**
     * Its real effects (Fx 2.0, stage c) at their key moments, beyond the tour's attack frames: each attack frozen
     * {@code frame} ticks after its impact (negative: in the windup) from the side, from above or at a player's eye height
     * in front of it, by day and by night ({@code boss2_sentinel_construct_fx_<attack>_t<k>[_eye|_high][_night]}); the
     * stage change's own burst early in its scene; a pylon's charge and zap on a stand beside it.
     */
    private static void sentinelFxShots() {
        // {attack, phase, target, frame, camera (0 side, 1 high, 2 eye), night}
        Object[][] shots = {
                {"laser", 0, "stand", -2, 0, false}, {"laser", 0, "stand", 3, 0, false}, {"laser", 0, "stand", 3, 0, true},
                {"laser", 0, "stand", 3, 2, false},
                {"stomp", 0, "stand_near", 2, 0, false}, {"stomp", 0, "stand_near", 5, 2, false},
                {"sweep_laser", 0, "stand", 4, 1, false}, {"sweep_laser", 0, "stand", 9, 2, false}, {"sweep_laser", 0, "stand", 9, 1, true},
                {"sweep_laser", 0, "stand", 15, 0, false},
                {"mortar_salvo", 0, "stand_far", 9, 1, false}, {"mortar_salvo", 0, "stand_far", 23, 1, false},
                {"mortar_salvo", 0, "stand_far", 25, 2, true}, {"mortar_salvo", 0, "stand_far", 30, 0, false},
                {"mortar_salvo", 0, "stand_far", 12, 0, false}, {"mortar_salvo", 0, "stand_far", 12, 0, true},
                {"tracking_laser", 0, "flier", 1, 0, false}, {"tracking_laser", 0, "flier", 1, 0, true},
                {"charge", 1, "stand_far", 2, 0, false}, {"charge", 1, "stand_far", 6, 0, false}, {"charge", 1, "stand_far", 6, 1, false},
                {"shield_drones", 1, "stand", 2, 0, false}, {"shield_drones", 1, "stand", 30, 2, true}, {"shield_drones", 1, "stand", 30, 0, false},
                {"overload", 2, "stand", -6, 2, false}, {"overload", 2, "stand", -2, 0, true}, {"overload", 2, "stand", 1, 1, false},
                {"overload", 2, "stand", 20, 1, false}, {"overload", 2, "stand", 25, 1, true}, {"overload", 2, "stand", 25, 2, false},
                {"self_repair", 2, "stand", 25, 2, true}, {"self_repair", 2, "stand", 25, 0, false},
        };
        for (Object[] a : shots) sentinelFxShot((String) a[0], (Integer) a[1], (String) a[2], (Integer) a[3], (Integer) a[4], (Boolean) a[5]);
        // self_repair broken off: enough damage in its channel, the burst of dark motes out of its core (3 ticks after).
        String broken = "boss2_sentinel_construct_fx_self_repair_break";
        step(40, broken + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
            cmd(p, "tick unfreeze");
            aiStage(p, "grass_block", 6000);
            cmd(p, "kill @e[type=celestialascent:warning_zone]");
            cmd(p, "kill @e[type=celestialascent:shield_drone]");
            cmd(p, "summon celestialascent:sentinel_construct " + SC_X + " " + SC_Y + " " + SC_Z
                    + " {Rotation:[180f,0f],PersistenceRequired:1b,IntroDone:1b,Phase:2,Health:180f}");
            cmd(p, "summon armor_stand 0 200 4 {Rotation:[0f,0f]}");
            look(p, -9, 203, 3, 0, 202, 10);
        });
        step(Math.max(25, SC_LATEST_IMPACT + 1 + 6 + 10), broken + "_t0", 0, 0, CameraType.FIRST_PERSON, p -> {
            CelestialBoss boss = sentinelForce(p, "self_repair");
            if (boss == null) return;
            cmd(p, "tick freeze");
            cmd(p, "tick step " + (boss.attack("self_repair").impactTick() + 1 + 6));
        });
        step(14, broken + "_t3", 0, 0, CameraType.FIRST_PERSON, p -> {
            for (CelestialBoss boss : p.serverLevel().getEntitiesOfClass(com.celestialascent.empire.SentinelConstruct.class,
                    p.getBoundingBox().inflate(48))) {
                boss.hurt(p.serverLevel().damageSources().fellOutOfWorld(), boss.getMaxHealth() * 0.2f);
            }
            cmd(p, "tick step 3");
        });
        // The stage change's own burst: early in the scene, from the card's camera (it must stand clear above the card).
        for (int t : new int[]{2, 5, 9}) {
            String shot = "boss2_sentinel_construct_fx_stage2_s" + t;
            step(30, shot + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
                cmd(p, "tick unfreeze");
                aiStage(p, "grass_block", 6000);
                cmd(p, "kill @e[type=celestialascent:warning_zone]");
                cmd(p, sentinelSummon(0, true));
                sentinelCard(p);
                cmd(p, "gamemode spectator");
            });
            step(t + FROZEN_MARGIN, shot, 0, 0, CameraType.FIRST_PERSON, p -> {
                cmd(p, "data merge entity @e[type=celestialascent:sentinel_construct,limit=1] {Health:180f}");
                cmd(p, "tick freeze");
                cmd(p, "tick step " + (1 + t));
            });
        }
        step(5, null, 0, 0, "gamemode creative");
        // A pylon's charge (a crackle over its end rod while its warning fills) and its zap (an arc to the stand beside it):
        // the stage-2 scene, then the pylons' first cycle, frozen every 3 ticks through its warning and zap.
        step(40, "boss2_sentinel_construct_fx_zap_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
            cmd(p, "tick unfreeze");
            aiStage(p, "grass_block", 18000);
            cmd(p, "kill @e[type=celestialascent:warning_zone]");
            cmd(p, sentinelSummon(0, true));
            cmd(p, husk(5, 15, 225, false)); // it stands by a pylon (invulnerable: the zaps show, it stays)
            look(p, -1, 201, 8, 6.5, 201.5, 16.5);
        });
        step(150, "boss2_sentinel_construct_fx_zap_t0", 0, 0, CameraType.FIRST_PERSON, p -> {
            for (CelestialBoss b : p.serverLevel().getEntitiesOfClass(CelestialBoss.class, p.getBoundingBox().inflate(32))) {
                for (com.celestialascent.boss.BossAttack a : b.moveset()) b.setCooldown(a, 10_000); // it stands, the pylons work
            }
            cmd(p, "data merge entity @e[type=celestialascent:sentinel_construct,limit=1] {Health:180f}");
            cmd(p, "tick freeze");
            cmd(p, "tick step 128");
        });
        for (int k = 1; k <= 10; k++) step(12, "boss2_sentinel_construct_fx_zap_t" + 3 * k, 0, 0, CameraType.FIRST_PERSON, p -> {
            cmd(p, "kill @e[type=celestialascent:shield_drone]"); // its stage-change drones would draw the husk off
            cmd(p, "tp @e[type=minecraft:husk] 5 200 15"); // back by its pylon (the stage change's shockwave pushed it off)
            cmd(p, "tick step 3");
        });
        step(5, null, 0, 0, "tick unfreeze");
        step(5, null, 0, 0, "kill @e[type=minecraft:husk]");
    }

    /** One effect frame ({@link #sentinelFxShots}). */
    private static void sentinelFxShot(String id, int phase, String target, int frame, int camera, boolean night) {
        String shot = "boss2_sentinel_construct_fx_" + id + "_t" + frame + (camera == 1 ? "_high" : camera == 2 ? "_eye" : "")
                + (night ? "_night" : "");
        step(40, shot + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
            cmd(p, "tick unfreeze");
            aiStage(p, "grass_block", night ? 18000 : 6000);
            cmd(p, "kill @e[type=celestialascent:warning_zone]");
            cmd(p, "kill @e[type=celestialascent:shield_drone]");
            cmd(p, "summon celestialascent:sentinel_construct " + SC_X + " " + SC_Y + " " + SC_Z
                    + " {Rotation:[180f,0f],PersistenceRequired:1b,IntroDone:1b,Phase:" + phase + "}");
            switch (target) {
                case "flier" -> cmd(p, "summon armor_stand -3 207 3 {NoGravity:1b,ShowArms:1b,Rotation:[150f,0f],"
                        + "ArmorItems:[{id:\"minecraft:iron_boots\",count:1},{id:\"minecraft:iron_leggings\",count:1},"
                        + "{id:\"minecraft:elytra\",count:1},{id:\"minecraft:iron_helmet\",count:1}]}");
                case "stand_far" -> cmd(p, "summon armor_stand 0 200 0 {Rotation:[0f,0f]}");
                case "stand_near" -> cmd(p, "summon armor_stand 0 200 7 {Rotation:[0f,0f]}");
                default -> cmd(p, "summon armor_stand 0 200 4 {Rotation:[0f,0f]}");
            }
            if (camera == 1) look(p, -15, 216, -7, 0, 200, 7);
            else if (camera == 2) look(p, 2.2, 200, 1.0, 0, 201.2, 10); // where a player fighting it stands, eye height
            else if (id.equals("tracking_laser")) look(p, -12, 205, 0, -1, 203, 6);
            else look(p, -11, 204, 1, 0, 201, 7);
        });
        boolean moving = id.equals("charge"); // frozen, a client draws a moving body ticks behind: stop it, let it catch up
        step(Math.max(25, SC_LATEST_IMPACT + 1 + frame + 10), moving ? shot + "_moving" : shot, 0, 0, CameraType.FIRST_PERSON, p -> {
            CelestialBoss boss = sentinelForce(p, id);
            if (boss == null) return;
            cmd(p, "tick freeze");
            cmd(p, "tick step " + (boss.attack(id).impactTick() + 1 + frame));
        });
        if (moving) step(12, shot, 0, 0, CameraType.FIRST_PERSON, p -> {
            cmd(p, "data merge entity @e[type=celestialascent:sentinel_construct,limit=1] {NoAI:1b}");
            cmd(p, "tick step 3");
        });
    }

    /** A Sentinel Construct without AI (no intro, it stands) for drones to belong to. */
    private static CelestialBoss showSentinel(ServerPlayer p, double x, double y, double z, float yaw) {
        CelestialBoss t = com.celestialascent.empire.Empire.SENTINEL.get().create(p.serverLevel());
        t.moveTo(x, y, z, yaw, 0);
        t.setYHeadRot(yaw);
        t.setYBodyRot(yaw);
        t.setNoAi(true);
        t.skipIntro();
        t.setPersistenceRequired();
        p.serverLevel().addFreshEntity(t);
        return t;
    }

    /** A Shield Drone of that Construct without AI, facing {@code yaw}; {@code emerging}: it appears; {@code orbit}: linked, at that phase. */
    private static void showDrone(ServerPlayer p, CelestialBoss boss, double x, double y, double z, float yaw, boolean emerging, float orbit) {
        var m = com.celestialascent.empire.Empire.SHIELD_DRONE.get().create(p.serverLevel());
        m.moveTo(x, y, z, yaw, 0);
        m.setYHeadRot(yaw);
        m.setYBodyRot(yaw);
        m.setNoAi(true);
        m.setBoss(boss);
        if (orbit >= 0) m.linkShield(true, orbit);
        if (emerging) m.startEmerging();
        p.serverLevel().addFreshEntity(m);
    }

    /**
     * The Shield Drone: close up, hovering; two of them shielding the Construct (their tethers); appearing (about 0.3 s
     * in: it unfolds on the ground); and breaking apart (about 0.6 s after the killing blow).
     */
    private static void sentinelMinionShots() {
        step(50, "boss2_minion_shield_drone", 0, 10, CameraType.FIRST_PERSON, p -> {
            cmd(p, "tick unfreeze");
            aiStage(p, "grass_block", 6000);
            CelestialBoss boss = showSentinel(p, 0.5, 200, -24, 0);
            showDrone(p, boss, 0.5, 201.0, 4.5, 158, false, -1);
            cmd(p, "gamemode spectator");
            cmd(p, "tp @s 0.5 200.13 2.6 0 9"); // the eye (1.62 above) a little over the drone's core
        });
        step(50, "boss2_minion_shield_drone_shield", 0, 6, CameraType.FIRST_PERSON, p -> {
            cmd(p, "tick unfreeze");
            aiStage(p, "grass_block", 6000);
            CelestialBoss boss = showSentinel(p, 0.5, 200, 9.5, 180);
            showDrone(p, boss, -2.9, 202.1, 9.5, 180, false, 180);
            showDrone(p, boss, 3.9, 202.1, 9.5, 180, false, 0);
            cmd(p, "gamemode spectator");
            cmd(p, "tp @s 0.5 202.2 2.0 0 6");
        });
        step(6, "boss2_minion_shield_drone_spawn", 0, 8, CameraType.FIRST_PERSON, p -> {
            cmd(p, "tick unfreeze");
            aiStage(p, "grass_block", 6000);
            CelestialBoss boss = showSentinel(p, 0.5, 200, -24, 0);
            showDrone(p, boss, 0.5, 200, 4.5, 160, true, -1);
            cmd(p, "gamemode spectator");
            cmd(p, "tp @s 0.5 199.4 2.4 0 15");
        });
        step(30, "boss2_minion_shield_drone_death_setup", 0, 8, CameraType.FIRST_PERSON, p -> {
            cmd(p, "tick unfreeze");
            aiStage(p, "grass_block", 6000);
            CelestialBoss boss = showSentinel(p, 0.5, 200, -24, 0);
            showDrone(p, boss, 0.5, 201.0, 4.5, 145, false, -1);
            cmd(p, "gamemode spectator");
            cmd(p, "tp @s 0.5 199.9 2.4 0 12");
        });
        // 12 ticks: past the killing blow's red flash, its fins and antennas flying off.
        step(12, "boss2_minion_shield_drone_death", 0, 8, CameraType.FIRST_PERSON,
                p -> forShardlings(p, m -> m.kill()));
    }

    /** Every boss around the player takes a small magic hit (1% of its health, no stagger) coming from {@code from}. */
    private static void hitFrom(ServerPlayer p, Vec3 from) {
        var magic = p.serverLevel().registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.DAMAGE_TYPE)
                .getHolderOrThrow(net.minecraft.world.damagesource.DamageTypes.MAGIC);
        for (CelestialBoss b : p.serverLevel().getEntitiesOfClass(CelestialBoss.class, p.getBoundingBox().inflate(48))) {
            b.invulnerableTime = 0;
            b.hurt(new net.minecraft.world.damagesource.DamageSource(magic, from), (float) (0.01 * b.effectiveMaxHealth()));
        }
    }

    /** A Frost Titan without AI (no intro, it stands) for minions to belong to. */
    private static CelestialBoss showTitan(ServerPlayer p, double x, double y, double z, float yaw) {
        CelestialBoss t = com.celestialascent.titans.Titans.FROST_TITAN.get().create(p.serverLevel());
        t.moveTo(x, y, z, yaw, 0);
        t.setYHeadRot(yaw);
        t.setYBodyRot(yaw);
        t.setNoAi(true);
        t.skipIntro();
        t.setPersistenceRequired();
        p.serverLevel().addFreshEntity(t);
        return t;
    }

    /** A Frost Shardling of that titan without AI, facing {@code yaw}; {@code emerging}: it appears, playing its spawn. */
    private static void showShardling(ServerPlayer p, CelestialBoss titan, double x, double y, double z, float yaw, boolean emerging) {
        var m = com.celestialascent.titans.Titans.FROST_SHARDLING.get().create(p.serverLevel());
        m.moveTo(x, y, z, yaw, 0);
        m.setYHeadRot(yaw);
        m.setYBodyRot(yaw);
        m.setNoAi(true);
        m.setBoss(titan);
        if (emerging) m.startEmerging();
        p.serverLevel().addFreshEntity(m);
    }

    private static void forShardlings(ServerPlayer p, Consumer<com.celestialascent.boss.BossMinion> action) {
        for (var m : p.serverLevel().getEntitiesOfClass(com.celestialascent.boss.BossMinion.class, p.getBoundingBox().inflate(32))) action.accept(m);
    }

    /** A clean stage for the AI shots: no bosses or stands, a fresh floor, the time of day. */
    private static void aiStage(ServerPlayer p, String floor, int time) {
        discardBosses(p);
        cmd(p, "kill @e[type=minecraft:armor_stand]");
        cmd(p, "fill -24 200 -12 24 212 24 minecraft:air");
        cmd(p, "fill -24 199 -12 24 199 24 minecraft:" + floor);
        cmd(p, "time set " + time);
    }

    /** Raises the projectile ward of every boss around the player. */
    private static void ward(ServerPlayer p) {
        for (CelestialBoss b : p.serverLevel().getEntitiesOfClass(CelestialBoss.class, p.getBoundingBox().inflate(48))) b.ai().raiseWard();
    }

    /** Removes the bosses (and effect displays) around the player at once, without a death scene. */
    private static void discardBosses(ServerPlayer p) {
        for (var e : p.serverLevel().getEntities((net.minecraft.world.entity.Entity) null, p.getBoundingBox().inflate(48),
                e -> e instanceof CelestialBoss || e instanceof net.minecraft.world.entity.Display)) {
            e.discard();
        }
    }

    /**
     * Warning zones: one of each shape, frozen at about 60 % fill, on grass (plus a close-up, and one frozen 3 ticks
     * before the hit: nearly full, rim pulsing), snow, dark abyssal stone at night, sand / end stone, uneven ground
     * (crater, terrace, roof, slabs) with a steady hazard, sweeps (moving zones next to steady ones, frozen on three
     * consecutive ticks), and the renderer's cost on bumpy ground. Each ground gets the
     * accent colours that are hardest to read on it.
     * Everything happens in the named steps (skipped by other -PshowcaseOnly runs); the last, unnamed step unfreezes
     * and restores the stage.
     */
    private static void warningZones() {
        String[] grass = {"frost_titan", "sun_herald", "void_sovereign", "magma_titan", "storm_titan"};
        zoneShot("boss2_warning_shapes", 6000, "grass_block", null, ZONE_FREEZE, p -> warningShapes(p, grass));
        step(15, "boss2_warning_close", 0, 34, "tp @s -6 204 -11 0 34");
        zoneShot("boss2_warning_end", 6000, "grass_block", null, ZONE_LIFE - 3, p -> warningShapes(p, grass));
        // Real snow cover: one layer (no collision, drawn 2 px high), two layers on the left half; zone origins as a boss
        // places them, on top of the snow (the ring sits across both), plus two small zones placed on the grass under it.
        zoneShot("boss2_warning_snow_layer", 6000, "grass_block", null, ZONE_FREEZE, p -> {
            cmd(p, "fill -24 200 -12 24 200 24 minecraft:snow[layers=1]");
            cmd(p, "fill 0 200 -12 24 200 24 minecraft:snow[layers=2]");
            warningShapes(p, new String[]{"frost_titan", "astral_seraph", "tide_titan", "storm_titan", "sentinel_construct"}, true);
            // Small zones whose origin is the grass top under the snow (not from boss.ground): lifted on top when drawn.
            Fx.warn(p.serverLevel(), Telegraph.circle(new Vec3(-15, 200, 2), 1.5), ZONE_LIFE, CelestialBoss.accentColor("frost_titan"));
            Fx.warn(p.serverLevel(), Telegraph.square(new Vec3(15, 200, 2), null, 1.2), ZONE_LIFE, CelestialBoss.accentColor("tide_titan"));
        });
        zoneShot("boss2_warning_snow", 6000, "snow_block", null, ZONE_FREEZE,
                p -> warningShapes(p, new String[]{"frost_titan", "astral_seraph", "tide_titan", "storm_titan", "sentinel_construct"}));
        zoneShot("boss2_warning_dark", 18000, "celestialascent:abyssal_stone", null, ZONE_FREEZE,
                p -> warningShapes(p, new String[]{"void_sovereign", "ender_colossus", "nebula_leviathan", "frost_titan", "magma_titan"}));
        zoneShot("boss2_warning_sand_end", 6000, "sand", "end_stone", ZONE_FREEZE,
                p -> warningShapes(p, new String[]{"astral_seraph", "sun_herald", "ender_colossus", "storm_titan", "sentinel_construct"}));
        zoneShot("boss2_warning_drape", 6000, "grass_block", null, ZONE_FREEZE, Showcase::drapedZones);
        movingZoneShots();
        perfShots();
        step(5, null, 0, 0, "tick unfreeze", "kill @e[type=celestialascent:warning_zone]", "fill -24 200 -12 24 212 24 minecraft:air",
                "fill -24 199 -12 24 199 24 minecraft:smooth_quartz", "fill -24 197 -12 24 198 24 minecraft:air", "time set 6000");
    }

    /**
     * New ground ({@code floor}, and {@code floor2} on the screen's left half, +x), the zones, then frozen exactly
     * {@code freezeAt} ticks later: /tick freeze right away, then /tick step.
     */
    private static void zoneShot(String shot, int time, String floor, String floor2, int freezeAt, Consumer<ServerPlayer> zones) {
        STEPS.add(new Step(freezeAt + 20, p -> {
            cmd(p, "tick unfreeze");
            cmd(p, "kill @e[type=celestialascent:warning_zone]");
            cmd(p, "fill -24 200 -12 24 205 24 minecraft:air");
            cmd(p, "fill -24 198 -12 24 198 24 minecraft:barrier"); // holds up sand
            cmd(p, "fill -24 199 -12 24 199 24 " + floor);
            if (floor2 != null) cmd(p, "fill 0 199 -12 24 199 24 " + floor2);
            cmd(p, "time set " + time);
            cmd(p, "tp @s 0 212 -9 0 50");
            zones.accept(p);
            cmd(p, "tick freeze");
            cmd(p, "tick step " + freezeAt);
        }, shot, 0, 50, CameraType.FIRST_PERSON));
    }

    /** Back row: circle, ring, square (turned); front row: cone and line, both angled. One accent colour each. */
    private static void warningShapes(ServerPlayer p, String[] bosses) {
        warningShapes(p, bosses, false);
    }

    /** The five shapes; with {@code onGround} each one's origin sits on the ground there, as a boss places it (boss.ground). */
    private static void warningShapes(ServerPlayer p, String[] bosses, boolean onGround) {
        var level = p.serverLevel();
        int[] c = java.util.Arrays.stream(bosses).mapToInt(com.celestialascent.boss.CelestialBoss::accentColor).toArray();
        java.util.function.BiFunction<Double, Double, Vec3> at = (x, z) -> {
            double y = onGround ? com.celestialascent.boss.ZoneGround.groundY(level, Mth.floor(x), Mth.floor(z), 200, 16) : 200;
            return new Vec3(x, Double.isNaN(y) ? 200 : y, z);
        };
        Vec3 lineFrom = at.apply(4.0, -5.0);
        Fx.warn(level, Telegraph.circle(at.apply(-9.0, 9.0), 3), ZONE_LIFE, c[0]);
        Fx.warn(level, Telegraph.ring(at.apply(0.0, 9.0), 1.6, 3.5), ZONE_LIFE, c[1]);
        Fx.warn(level, Telegraph.square(at.apply(9.0, 9.0), new Vec3(0.3, 0, 1), 2.6), ZONE_LIFE, c[2]);
        Fx.warn(level, Telegraph.cone(at.apply(-6.0, -5.0), new Vec3(-0.35, 0, 1), 30, 8), ZONE_LIFE, c[3]);
        Fx.warn(level, Telegraph.line(lineFrom, lineFrom.add(new Vec3(0.35, 0, 1).normalize().scale(10)), 1.1), ZONE_LIFE, c[4]);
    }

    /**
     * Uneven ground (the zone is laid on the block columns): a 5x5, 2-deep crater; a 1-block terrace at the back; a
     * glass roof on 3-high pillars half over a zone, which must stay on the ground; a 40-block line over a slab patch,
     * a bump, a dip and the terrace; a steady hazard on slabs, overhanging their edge; a square on the terrace edge.
     */
    private static void drapedZones(ServerPlayer p) {
        cmd(p, "fill -24 200 15 24 200 24 minecraft:grass_block");
        cmd(p, "fill 4 197 5 10 198 11 minecraft:dirt"); // crater walls and floor below the barrier layer
        cmd(p, "fill 5 198 6 9 199 10 minecraft:air");
        for (int[] c : new int[][]{{11, -2}, {17, -2}, {11, 4}, {17, 4}}) cmd(p, "fill " + c[0] + " 200 " + c[1] + " " + c[0] + " 202 " + c[1] + " minecraft:oak_log");
        cmd(p, "fill 11 203 -2 17 203 4 minecraft:glass");
        cmd(p, "fill -17 200 -3 -11 200 1 minecraft:smooth_stone_slab[type=bottom]");
        cmd(p, "fill -12 200 2 -6 200 3 minecraft:stone");
        cmd(p, "fill -5 199 9 0 199 10 minecraft:air");
        cmd(p, "fill -5 198 9 0 198 10 minecraft:dirt");
        cmd(p, "fill -14 200 5 -9 200 11 minecraft:smooth_stone_slab[type=bottom]");
        var level = p.serverLevel();
        Fx.warn(level, Telegraph.circle(new Vec3(7, 200, 8), 4.5), ZONE_LIFE, CelestialBoss.accentColor("magma_titan"));
        Fx.warn(level, Telegraph.circle(new Vec3(14, 200, 1), 4), ZONE_LIFE, CelestialBoss.accentColor("frost_titan"));
        Fx.warn(level, Telegraph.line(new Vec3(-16, 200, -4), new Vec3(12, 200, 24), 1.1), ZONE_LIFE, CelestialBoss.accentColor("storm_titan"));
        Fx.warn(level, Telegraph.square(new Vec3(-10, 200, 17), new Vec3(0.3, 0, 1), 3), ZONE_LIFE, CelestialBoss.accentColor("void_sovereign"));
        Fx.warn(level, Telegraph.circle(new Vec3(-11, 200, 8), 3.2).steady(), ZONE_LIFE, CelestialBoss.accentColor("sun_herald"));
    }

    /** The tick the moving-zone shots first freeze on: a new ring is made on it (see {@link #movingZones}). */
    private static final int MOVING_FREEZE = 10;

    /**
     * Sweeps ({@link Telegraph#moving()}): a ring closing in like the Storm Titan's eye wall, re-made every 3 ticks with
     * a 4-tick life, on the left (+x), and the same ring made of plain steady zones on the right; in front, a wall
     * sweeping outward, re-made every tick with a 2-tick life, moving on the left and steady on the right. Frozen on the
     * tick a new ring is made, while the one before lives its last tick ({@code _new}: only the new one may show), and
     * on the two ticks after it. The moving zones must show at full strength, once each, in all three; the steady ones
     * barely show (they fade in over 3 ticks and out over their last 5).
     */
    private static void movingZoneShots() {
        String[] phase = {"new", "mid", "late"};
        for (int i = 0; i < phase.length; i++) {
            int freezeAt = MOVING_FREEZE + i;
            zoneShot("boss2_warning_moving_" + phase[i], 6000, "grass_block", null, freezeAt, p -> movingZones(p, freezeAt));
        }
        // Live, not frozen: the same sweeps for MOVING_LIVE ticks, shot halfway, while MovingCheck watches every frame.
        STEPS.add(new Step(MOVING_LIVE / 2, p -> {
            cmd(p, "tick unfreeze");
            cmd(p, "kill @e[type=celestialascent:warning_zone]");
            cmd(p, "fill -24 199 -12 24 199 24 minecraft:grass_block");
            cmd(p, "tp @s 0 212 -9 0 50");
            client(MovingCheck::begin);
            movingZones(p, MOVING_LIVE);
        }, "boss2_warning_moving_live", 0, 50, CameraType.FIRST_PERSON));
        STEPS.add(new Step(MOVING_LIVE / 2 + 10, p -> { }, "boss2_warning_moving_live_end", 0, 50, CameraType.FIRST_PERSON));
        STEPS.add(new Step(1, p -> client(MovingCheck::end), "boss2_warning_moving_live_result", 0, 50, CameraType.FIRST_PERSON));
    }

    /** How long the live moving-zone step runs its sweeps, in ticks. */
    private static final int MOVING_LIVE = 24;

    @SubscribeEvent
    public static void movingCheckFrame(net.neoforged.neoforge.client.event.RenderFrameEvent.Post e) {
        if (ENABLED) MovingCheck.frame();
    }

    /**
     * The live moving-zone check (client thread), every frame of the live step: per sweep (accent colour), the moving
     * zones the renderer draws (not handed over, not past their life): never two at once, and no frame without one
     * between the sweep's first drawn step and its last (a flicker). Logs "[MovingCheck] PASS ..." or each failure.
     */
    private static final class MovingCheck {
        private static boolean on;
        private static int frames, failures;
        /** Per sweep: frames in a row without a drawn step since one was drawn, and the steps (zone ids) drawn. */
        private static final java.util.Map<Integer, Integer> gap = new java.util.HashMap<>();
        private static final java.util.Map<Integer, java.util.Set<Integer>> steps = new java.util.HashMap<>();

        static void begin() {
            on = true;
            frames = failures = 0;
            gap.clear();
            steps.clear();
        }

        static void frame() {
            Minecraft mc = Minecraft.getInstance();
            if (!on || mc.level == null) return;
            frames++;
            java.util.Map<Integer, Integer> drawn = new java.util.HashMap<>();
            for (var e : mc.level.entitiesForRendering()) {
                if (e instanceof com.celestialascent.boss.WarningZone z && z.isMoving() && z.age() <= z.life() + 3 && !z.handedOver()) {
                    drawn.merge(z.color(), 1, Integer::sum);
                    steps.computeIfAbsent(z.color(), c -> new java.util.HashSet<>()).add(z.getId());
                }
            }
            for (int color : steps.keySet()) {
                int n = drawn.getOrDefault(color, 0), missing = gap.getOrDefault(color, 0);
                if (n > 1) fail(String.format("sweep %06X: %d steps drawn at once", color, n));
                if (n > 0 && missing > 0) fail(String.format("sweep %06X: no step drawn for %d frames (flicker)", color, missing));
                gap.put(color, n > 0 ? 0 : missing + 1);
            }
        }

        private static void fail(String what) {
            failures++;
            com.mojang.logging.LogUtils.getLogger().error("[MovingCheck] FAIL {}", what);
        }

        static void end() {
            on = false;
            StringBuilder seen = new StringBuilder();
            steps.forEach((c, ids) -> seen.append(String.format(" %06X: %d steps", c, ids.size())));
            if (failures == 0) com.mojang.logging.LogUtils.getLogger().info("[MovingCheck] PASS: {} frames,{}", frames, seen);
            else com.mojang.logging.LogUtils.getLogger().error("[MovingCheck] {} failures in {} frames,{}", failures, frames, seen);
        }
    }

    /**
     * The sweeps of {@link #movingZoneShots}, one step per server tick from the next tick on, up to tick {@code until}
     * (the freeze: nothing is left scheduled for the shots after it). The ring covers the stretch it sweeps until the
     * next one, as the eye wall's does; a ring is made on ticks 1, 4, 7, 10.
     */
    private static void movingZones(ServerPlayer p, int until) {
        var level = p.serverLevel();
        int ring = CelestialBoss.accentColor("storm_titan"), wall = CelestialBoss.accentColor("magma_titan");
        for (int t = 0; t < until; t++) {
            int k = t;
            com.celestialascent.core.Scheduler.later(level, 1 + t, () -> {
                if (k % 3 == 0) {
                    double outer = 7.5 - 0.25 * k + 0.6, inner = 7.5 - 0.25 * (k + 2) - 0.6;
                    Fx.warn(level, Telegraph.ring(new Vec3(7, 200, 6), inner, outer).moving(), 4, ring);
                    Fx.warn(level, Telegraph.ring(new Vec3(-7, 200, 6), inner, outer).steady(), 4, ring);
                }
                double x = 1.5 + 0.6 * k;
                Fx.warn(level, Telegraph.line(new Vec3(x, 200, -5), new Vec3(x, 200, -1.5), 0.5).moving(), 2, wall);
                Fx.warn(level, Telegraph.line(new Vec3(-x, 200, -5), new Vec3(-x, 200, -1.5), 0.5).steady(), 2, wall);
            });
        }
    }

    // ---- dev: renderer cost (perf shots) ----
    private static boolean measuring;
    private static long lastFrame, frameNanos, frames;
    private static int fpsBefore = -1;
    private static boolean vsyncBefore;

    /**
     * Renderer cost: 20 zones of radius 4 and one of radius 12 on bumpy ground (blocks, slabs, dips everywhere: every
     * zone is laid as a carpet). Frame time and the warning-zone renderer's share are logged over 100 ticks with the
     * zones and 100 without, frame rate unlocked.
     */
    private static void perfShots() {
        zoneShot("boss2_warning_perf", 6000, "grass_block", null, ZONE_FREEZE, Showcase::perfZones);
        STEPS.add(new Step(100, p -> client(() -> {
            measureSampling();
            startMeasuring();
        }), "boss2_warning_perf_zones", 0, 50, CameraType.FIRST_PERSON));
        STEPS.add(new Step(100, p -> {
            client(() -> {
                report("21 carpet zones (20 r=4, one r=12) on bumpy ground");
                startMeasuring();
            });
            cmd(p, "kill @e[type=celestialascent:warning_zone]");
        }, "boss2_warning_perf_base", 0, 50, CameraType.FIRST_PERSON));
        STEPS.add(new Step(5, p -> client(() -> {
            if (!measuring) return;
            report("the same view without zones");
            measuring = false;
            Minecraft mc = Minecraft.getInstance();
            mc.options.framerateLimit().set(fpsBefore);
            mc.options.enableVsync().set(vsyncBefore);
        }), null, 0, 0, CameraType.FIRST_PERSON));
    }

    private static void perfZones(ServerPlayer p) {
        var level = p.serverLevel();
        for (int x = -22; x <= 22; x++) {
            for (int z = -10; z <= 24; z++) {
                int k = Math.floorMod(x * 73 + z * 151 + x * z * 7, 11);
                BlockPos at = new BlockPos(x, 200, z);
                if (k < 2) level.setBlock(at, net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(), 2);
                else if (k < 4) level.setBlock(at, net.minecraft.world.level.block.Blocks.SMOOTH_STONE_SLAB.defaultBlockState(), 2);
                else if (k < 5) {
                    level.setBlock(at.below(), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 2);
                    level.setBlock(at.below(2), net.minecraft.world.level.block.Blocks.DIRT.defaultBlockState(), 2);
                }
            }
        }
        String[] bosses = {"frost_titan", "tide_titan", "storm_titan", "magma_titan", "sentinel_construct", "ender_colossus",
                "astral_seraph", "nebula_leviathan", "sun_herald", "void_sovereign"};
        int i = 0;
        for (int gx = 0; gx < 5; gx++) {
            for (int gz = 0; gz < 4; gz++) {
                Fx.warn(level, Telegraph.circle(new Vec3(-16 + gx * 8, 200, -4 + gz * 8), 4), ZONE_LIFE,
                        CelestialBoss.accentColor(bosses[i++ % bosses.length]));
            }
        }
        Fx.warn(level, Telegraph.circle(new Vec3(0, 200, 8), 12), ZONE_LIFE, CelestialBoss.accentColor("void_sovereign"));
    }

    /** One refresh of the ground under a 40-block line and an r=12 circle on the bumpy ground, on the client level. */
    private static void measureSampling() {
        var level = Minecraft.getInstance().level;
        if (level == null) return;
        Telegraph[] zones = {Telegraph.line(new Vec3(-16, 200, -8), new Vec3(16, 200, 16), 1.1), Telegraph.circle(new Vec3(0, 200, 8), 12)};
        for (Telegraph t : zones) {
            var ground = new com.celestialascent.boss.ZoneGround(t);
            for (int i = 0; i < 5; i++) ground.sample(level, 0);
            int runs = 40;
            long started = System.nanoTime();
            for (int i = 0; i < runs; i++) ground.sample(level, 0);
            double micros = (System.nanoTime() - started) / 1e3 / runs;
            com.mojang.logging.LogUtils.getLogger().info("[showcase] warning zone ground refresh, {} (reach {}): {} columns, {} us",
                    t.shape(), String.format("%.1f", t.reach()), ground.columns(), String.format("%.0f", micros));
        }
    }

    private static void startMeasuring() {
        Minecraft mc = Minecraft.getInstance();
        if (fpsBefore < 0) {
            fpsBefore = mc.options.framerateLimit().get();
            vsyncBefore = mc.options.enableVsync().get();
        }
        mc.options.framerateLimit().set(260); // unlimited
        mc.options.enableVsync().set(false);
        lastFrame = frameNanos = frames = 0;
        WarningZoneRenderer.profileNanos = 0;
        WarningZoneRenderer.profileZones = 0;
        measuring = true;
    }

    private static void report(String what) {
        double frameMs = frames == 0 ? 0 : frameNanos / 1e6 / frames;
        double zoneMs = frames == 0 ? 0 : WarningZoneRenderer.profileNanos / 1e6 / frames;
        double zones = frames == 0 ? 0 : WarningZoneRenderer.profileZones / (double) frames;
        com.mojang.logging.LogUtils.getLogger().info("[showcase] warning zone perf, {}: {} frames, {} ms per frame ({} fps), "
                        + "zone renderer {} ms per frame for {} zones ({} ms per zone)", what, frames, String.format("%.2f", frameMs),
                String.format("%.0f", frameMs > 0 ? 1000 / frameMs : 0), String.format("%.3f", zoneMs), String.format("%.1f", zones),
                String.format("%.4f", zones > 0 ? zoneMs / zones : 0));
    }

    @SubscribeEvent
    public static void frame(net.neoforged.neoforge.client.event.RenderFrameEvent.Post e) {
        if (!measuring) return;
        long now = System.nanoTime();
        if (lastFrame != 0) {
            frameNanos += now - lastFrame;
            frames++;
        }
        lastFrame = now;
    }

    // ------------------------------------------------------------------ Ender Colossus (empire lane)

    /** Where the Ender Colossus stands in its shots, facing north (-z); its target stands north of it. */
    private static final double EC_X = 0, EC_Y = 200, EC_Z = 12;
    /** Ticks a frozen attack shot waits beyond its frame: past the latest impact (gravity_well's, 46) with a margin. */
    private static final int EC_WAIT = 62;

    /**
     * The Ender Colossus's stage-a tour (its mechanics; its 1.x clips, borrowed ones for the new attacks):
     * <ul>
     *   <li>every attack frozen two ticks before its impact (its zone) and at moments after it (the beam's sweep, the
     *       rift and the grab, the bullets on their way, the crystals, the floating and the slam, the pull, the rifts);</li>
     *   <li>the arena from above: before, its pillars risen during the stage change (its guards stepping out), the
     *       crystals on them, and after the death scene (it must match before);</li>
     *   <li>its Riftling close up, appearing and breaking apart, and beside the Colossus.</li>
     * </ul>
     * Every step is named boss2_ender_colossus_* or boss2_minion_riftling*, so
     * -PshowcaseOnly="boss2_(ender_colossus|minion_riftling).*" runs exactly these.
     */
    private static void colossusShots() {
        // {attack, phase, target, frames: ticks after the impact (negative: before)}
        Object[][] attacks = {
                {"void_slam", 0, "stand_near", new int[]{-2, 1}},
                {"ender_beam", 0, "stand", new int[]{-2, 6, 24}},
                {"rift_blink", 0, "stand_far", new int[]{-6, -2, 1}},
                {"portal_ambush", 0, "husk_far", new int[]{-16, -2, 8}},
                {"sky_inversion", 0, "flier", new int[]{-2, 1}},
                {"shulker_barrage", 1, "stand_far", new int[]{7, 26}},
                {"healing_crystals", 1, "stand", new int[]{-2, 12}},
                {"inversion", 1, "husks", new int[]{-2, 20, 41}},
                {"gravity_well", 2, "husks", new int[]{-16, -2, 1}},
                {"rift_storm", 2, "stand_far", new int[]{-2, 4, 40}},
        };
        for (Object[] a : attacks) {
            for (int frame : (int[]) a[3]) colossusAttackShot((String) a[0], (Integer) a[1], (String) a[2], frame);
        }
        // Stage b, the clips: {attack, phase, target, close frames: ticks after the impact (negative: before)}
        Object[][] poses = {
                {"void_slam", 0, "stand_near", new int[]{-6, 0}},
                {"ender_beam", 0, "stand", new int[]{0, 16}},
                {"rift_blink", 0, "stand_far", new int[]{-7, 0}},
                {"portal_ambush", 0, "husk_far", new int[]{0, 10, 21}},
                {"sky_inversion", 0, "flier", new int[]{-4, 0}},
                {"shulker_barrage", 1, "stand_far", new int[]{0, 6}},
                {"healing_crystals", 1, "stand", new int[]{0}},
                {"inversion", 1, "husks", new int[]{0, 20, 40}},
                {"gravity_well", 2, "husks", new int[]{-24, -12, 0}},
                {"rift_storm", 2, "stand_far", new int[]{0}},
        };
        colossusIntroShots();
        for (Object[] a : poses) {
            for (int frame : (int[]) a[3]) colossusPoseShot((String) a[0], (Integer) a[1], (String) a[2], frame);
        }
        colossusSceneShots();
        colossusBlendShots();
        colossusLoopShots();
        colossusArenaShots();
        colossusMinionShots();
        colossusFxShots();
        STEPS.add(new Step(5, p -> {
            cmd(p, "tick unfreeze");
            discardBosses(p);
            cmd(p, "kill @e[type=minecraft:husk]");
            cmd(p, "kill @e[type=minecraft:shulker_bullet]");
            cmd(p, "gamemode creative");
            p.getAbilities().flying = true;
            p.onUpdateAbilities();
        }, null, 0, 0, CameraType.FIRST_PERSON));
        // The animation check's summary once the tour is over ("anim_check_result" comes with the Frost Titan's steps,
        // before this tour): "[AnimCheck] PASS ..." covers every frame of the run up to here.
        STEPS.add(new Step(5, p -> client(AnimCheck::end), "boss2_ender_colossus_anim_check_result", 0, 0, CameraType.FIRST_PERSON));
    }

    /**
     * Its real effects (Fx 2.0, stage c) at their key moments, beyond the tour's frames: each attack frozen {@code frame}
     * ticks after its impact (negative: in the windup) from the side, from above or at a player's eye height, by day and by
     * night ({@code boss2_ender_colossus_fx_<attack>_t<k>[_high|_eye][_night]}); the intro's rift, the stage change's
     * burst and the death's void at their beats.
     */
    private static void colossusFxShots() {
        // {attack, phase, target, frame, camera (0 side, 1 high, 2 eye), night}
        Object[][] shots = {
                {"void_slam", 0, "stand_near", 2, 0, false}, {"void_slam", 0, "stand_near", 4, 2, true},
                {"ender_beam", 0, "stand", 4, 1, false}, {"ender_beam", 0, "stand", 14, 2, false}, {"ender_beam", 0, "stand", 14, 1, true},
                {"ender_beam", 0, "stand", 10, 0, false}, {"ender_beam", 0, "stand", 10, 0, true},
                {"rift_blink", 0, "stand_far", -14, 0, false}, {"rift_blink", 0, "stand_far", -4, 0, false}, {"rift_blink", 0, "stand_far", -4, 2, true},
                {"rift_blink", 0, "stand_far", -12, 3, false}, {"rift_blink", 0, "stand_far", -12, 4, false},
                {"rift_blink", 0, "stand_far", 2, 0, false},
                {"portal_ambush", 0, "husk_far", -20, 1, false}, {"portal_ambush", 0, "husk_far", -12, 0, false},
                {"sky_inversion", 0, "flier", -3, 0, false}, {"sky_inversion", 0, "flier", 1, 0, true},
                {"inversion", 1, "husks", 10, 1, false}, {"inversion", 1, "husks", 20, 2, true}, {"inversion", 1, "husks", 41, 0, false},
                {"inversion", 1, "husks", 20, 2, false},
                {"gravity_well", 2, "husks", -36, 1, false}, {"gravity_well", 2, "husks", -12, 1, false}, {"gravity_well", 2, "husks", -12, 2, true},
                {"gravity_well", 2, "husks", 1, 1, false}, {"gravity_well", 2, "husks", 2, 2, false},
                {"rift_storm", 2, "stand_far", 6, 1, false}, {"rift_storm", 2, "stand_far", 30, 2, true}, {"rift_storm", 2, "stand_far", 30, 0, false},
        };
        for (Object[] a : shots) colossusFxShot((String) a[0], (Integer) a[1], (String) a[2], (Integer) a[3], (Integer) a[4], (Boolean) a[5]);
        // the intro's rift (it climbs out of it), the stage change's own burst, the death's void and collapse
        for (int t : new int[]{3, 14, 28}) {
            String shot = "boss2_ender_colossus_fx_intro_s" + t;
            step(30, shot + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
                colossusStage(p);
                // from above, looking down past it: the rift at its feet stands over the title card
                look(p, 0, 207, 1, 0, 197, 8);
            });
            step(t + FROZEN_MARGIN, shot, 0, 0, CameraType.FIRST_PERSON, p -> {
                cmd(p, "summon celestialascent:ender_colossus " + EC_X + " " + EC_Y + " " + EC_Z + " {Rotation:[180f,0f],PersistenceRequired:1b}");
                cmd(p, "tick freeze");
                cmd(p, "tick step " + (1 + t));
            });
        }
        STEPS.add(new Step(5, Showcase::restoreKills, null, 0, 0, CameraType.FIRST_PERSON));
        for (int t : new int[]{2, 6}) {
            String shot = "boss2_ender_colossus_fx_stage2_s" + t;
            step(30, shot + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
                colossusStage(p);
                cmd(p, colossusSummon(0, true));
                look(p, -5, 200, -3, 0, 201, 10);
                cmd(p, "gamemode spectator");
            });
            step(t + FROZEN_MARGIN, shot, 0, 0, CameraType.FIRST_PERSON, p -> {
                cmd(p, "data merge entity @e[type=celestialascent:ender_colossus,limit=1] {Health:590f}");
                cmd(p, "tick freeze");
                cmd(p, "tick step " + (1 + t));
            });
        }
        step(5, null, 0, 0, "gamemode creative");
        for (int[] d : new int[][]{{80, 0}, {100, 0}, {104, 1}}) {
            int t = d[0];
            boolean night = d[1] == 1;
            String shot = "boss2_ender_colossus_fx_death_t" + t + (night ? "_night" : "");
            step(30, shot + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
                colossusStage(p);
                if (night) cmd(p, "time set 18000");
                cmd(p, colossusSummon(0, true));
                look(p, -6, 201, -4, 0, 201, 10);
            });
            step(t + FROZEN_MARGIN, shot, 0, 0, CameraType.FIRST_PERSON, p -> {
                var boss = colossus(p);
                cmd(p, "kill @e[type=celestialascent:ender_colossus]");
                cmd(p, "tick freeze");
                if (boss != null) cmd(p, "tick step " + boss.sceneTickOf(com.celestialascent.boss.BossScene.DEATH, t));
            });
        }
        step(5, null, 0, 0, "tick unfreeze");
    }

    /** One effect frame ({@link #colossusFxShots}). */
    private static void colossusFxShot(String id, int phase, String target, int frame, int camera, boolean night) {
        String shot = "boss2_ender_colossus_fx_" + id + "_t" + frame + (camera == 1 ? "_high" : camera == 2 ? "_eye" : camera == 3 ? "_edge"
                : camera == 4 ? "_near" : "") + (night ? "_night" : "");
        step(40, shot + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
            colossusStage(p);
            if (night) cmd(p, "time set 18000");
            cmd(p, colossusSummon(phase, true));
            switch (target) {
                case "flier" -> cmd(p, "summon armor_stand -4 208 4 {NoGravity:1b,ShowArms:1b,Rotation:[150f,0f],"
                        + "ArmorItems:[{id:\"minecraft:iron_boots\",count:1},{id:\"minecraft:iron_leggings\",count:1},"
                        + "{id:\"minecraft:elytra\",count:1},{id:\"minecraft:iron_helmet\",count:1}]}");
                case "stand_far" -> cmd(p, "summon armor_stand 0 200 0 {Rotation:[0f,0f]}");
                case "stand_near" -> cmd(p, "summon armor_stand 0 200 8 {Rotation:[0f,0f]}");
                case "husk_far" -> cmd(p, husk(0.5, 1.5, 0, false));
                case "husks" -> {
                    cmd(p, husk(-3.5, 6.5, 20, true));
                    cmd(p, husk(3.5, 7.5, -20, true));
                }
                default -> cmd(p, "summon armor_stand 0 200 4 {Rotation:[0f,0f]}");
            }
            if (camera == 1) look(p, -20, 220, -10, 0, 200, 10);
            else if (camera == 2) look(p, 2.5, 200, -1.5, 0, 202, 12); // where a player fighting it stands, eye height
            else if (camera == 3) look(p, -7, 200.2, -3.2, 0, 201.8, -3.0); // edge-on to the rift behind its target
            else if (camera == 4) look(p, 0.4, 200.2, -1.7, 0, 201.8, -3.0); // right at the rift behind its target
            else if (id.equals("sky_inversion")) look(p, -16, 206, -2, -1, 204, 8);
            else look(p, -14, 205, -2, 0, 202, 9);
        });
        step(Math.max(25, EC_WAIT + frame), shot, 0, 0, CameraType.FIRST_PERSON, p -> {
            CelestialBoss boss = colossusForce(p, id);
            if (boss == null) return;
            cmd(p, "tick freeze");
            cmd(p, "tick step " + (boss.attack(id).impactTick() + 1 + frame));
        });
    }

    /** A clean End stage for the Colossus: {@link #aiStage} on end stone, without its leftovers (bullets, husks, Riftlings). */
    private static void colossusStage(ServerPlayer p) {
        cmd(p, "tick unfreeze");
        aiStage(p, "end_stone", 6000);
        cmd(p, "kill @e[type=celestialascent:warning_zone]");
        cmd(p, "kill @e[type=celestialascent:riftling]");
        cmd(p, "kill @e[type=celestialascent:sentinel_construct]");
        cmd(p, "kill @e[type=minecraft:shulker_bullet]");
        cmd(p, "kill @e[type=minecraft:husk]");
        cmd(p, "kill @e[type=minecraft:item]");
    }

    private static String colossusSummon(int phase, boolean ai) {
        return "summon celestialascent:ender_colossus " + EC_X + " " + EC_Y + " " + EC_Z + " {Rotation:[180f,0f],PersistenceRequired:1b,"
                + "IntroDone:1b,Phase:" + phase + (ai ? "" : ",NoAI:1b") + "}";
    }

    /** A husk to aim at (it does not burn by day); {@code ai}: it moves (an effect that lifts or pulls it shows). */
    private static String husk(double x, double z, float yaw, boolean ai) {
        return "summon husk " + x + " 200 " + z + " {" + (ai ? "" : "NoAI:1b,") + "Silent:1b,PersistenceRequired:1b,Invulnerable:1b,Rotation:[" + yaw + "f,0f]}";
    }

    /** One frozen frame of an attack: {@code frame} ticks after its impact (negative: before; its zone fills). */
    private static void colossusAttackShot(String id, int phase, String target, int frame) {
        String shot = "boss2_ender_colossus_" + id + (frame == -2 ? "" : frame < 0 ? "_m" + (-frame) : "_t" + frame);
        step(40, shot + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
            colossusStage(p);
            cmd(p, colossusSummon(phase, true));
            switch (target) {
                case "flier" -> cmd(p, "summon armor_stand -4 208 4 {NoGravity:1b,ShowArms:1b,Rotation:[150f,0f],"
                        + "ArmorItems:[{id:\"minecraft:iron_boots\",count:1},{id:\"minecraft:iron_leggings\",count:1},"
                        + "{id:\"minecraft:elytra\",count:1},{id:\"minecraft:iron_helmet\",count:1}]}");
                case "stand_far" -> cmd(p, "summon armor_stand 0 200 0 {Rotation:[0f,0f]}");
                case "stand_near" -> cmd(p, "summon armor_stand 0 200 8 {Rotation:[0f,0f]}");
                case "husk_far" -> cmd(p, husk(0.5, 1.5, 0, false));
                case "husks" -> {
                    cmd(p, husk(-3.5, 6.5, 20, true));
                    cmd(p, husk(3.5, 7.5, -20, true));
                }
                default -> cmd(p, "summon armor_stand 0 200 4 {Rotation:[0f,0f]}");
            }
            if (id.equals("inversion") && frame > 0) look(p, -15, 200.5, 6, 0, 202, 7); // low from its side: they float
            else if (id.equals("shulker_barrage")) look(p, -9, 203, 1, 0, 201.5, 6);      // the bullets on their way
            else switch (id) {
                case "sky_inversion" -> look(p, -16, 206, -2, -1, 204, 8);
                case "healing_crystals", "rift_storm", "ender_beam", "inversion", "gravity_well" -> look(p, -20, 220, -10, 0, 200, 10);
                case "portal_ambush" -> look(p, -12, 206, -8, 0, 200, 4);
                default -> look(p, -13, 208, -2, 0, 200, 7);
            }
        });
        step(Math.max(25, EC_WAIT + frame), shot, 0, 0, CameraType.FIRST_PERSON, p -> {
            CelestialBoss boss = colossusForce(p, id);
            if (boss == null) return;
            cmd(p, "tick freeze");
            cmd(p, "tick step " + (boss.attack(id).impactTick() + 1 + frame));
        });
    }

    /** Forces one of the Colossus's attacks on the target around it (a husk first, else a stand); the Colossus, or null. */
    private static CelestialBoss colossusForce(ServerPlayer p, String id) {
        var level = p.serverLevel();
        CelestialBoss boss = colossus(p);
        net.minecraft.world.entity.LivingEntity target = level.getEntitiesOfClass(net.minecraft.world.entity.monster.Husk.class,
                p.getBoundingBox().inflate(48)).stream().min(java.util.Comparator.comparingDouble(h -> h.getZ())).orElse(null);
        if (target == null) {
            target = level.getEntitiesOfClass(net.minecraft.world.entity.decoration.ArmorStand.class, p.getBoundingBox().inflate(48))
                    .stream().findFirst().orElse(null);
        }
        if (boss == null || target == null) return null;
        // Nothing of its own after the forced attack: a frame past its end shows what that attack left.
        for (com.celestialascent.boss.BossAttack a : boss.moveset()) boss.setCooldown(a, 10_000);
        boss.setNoAi(false); // a Colossus that waited facing its target (colossusSequence)
        boss.setTarget(target);
        boss.forceAttack(id, target);
        return boss;
    }

    /** The Ender Colossus near the camera player (the shots summon one at a time), or null. */
    private static com.celestialascent.empire.EnderColossus colossus(ServerPlayer p) {
        return p.serverLevel().getEntitiesOfClass(com.celestialascent.empire.EnderColossus.class, p.getBoundingBox().inflate(48))
                .stream().findFirst().orElse(null);
    }

    /**
     * The camera of the scenes with a title card (the intro, the stage changes, the death): 12 blocks out in front of it
     * at eye height, looking down past its feet, so the whole Colossus stands above the card.
     */
    private static void colossusCard(ServerPlayer p) {
        look(p, -2.6, 200, 0.3, EC_X, 200.4, EC_Z);
    }

    /**
     * The camera of the intro (its card on): 15 blocks out in front of it, a little to its left, its eye 6 blocks up,
     * looking 23 degrees down, so the portal's pool, its frames and the fists on its rim lie above the title card's band
     * (some 3 degrees below the middle of the view; its title from some 6.6) and the whole Colossus, its raised arms
     * included, stands below the top letterbox bar (some 28 degrees above it).
     */
    private static void colossusIntroCam(ServerPlayer p) {
        double dx = 3.0, dz = 14.7; // from the camera to the Colossus
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        cmd(p, "tp @s " + (EC_X - dx) + " " + (EC_Y + 6.0 - 1.62) + " " + (EC_Z - dz) + " " + yaw + " 23");
    }

    /** Where the camera of the stand-still shots stands (x, z): in front of the Colossus to its left. */
    private static final double EC_FRONT_X = -4.5, EC_FRONT_Z = 3.5;

    /** The camera of the stand-still shots (loops, stagger, blends): in front of it to its left, at a player's eye height. */
    private static void colossusFront(ServerPlayer p) {
        look(p, EC_FRONT_X, 200, EC_FRONT_Z, EC_X, 202.5, EC_Z);
    }

    /** From the Colossus toward the camera of {@link #colossusFront} (flat, unit). */
    private static Vec3 colossusFrontDir() {
        return new Vec3(EC_FRONT_X - EC_X, 0, EC_FRONT_Z - EC_Z).normalize();
    }

    /**
     * The camera of the pose shots, set on the Colossus where it stands now (a rift moves it): where a player fighting it
     * stands, at a player's eye height, in front of it to its left, looking at its chest.
     */
    private static void colossusEye(ServerPlayer p) {
        CelestialBoss boss = colossus(p);
        if (boss == null) return;
        Vec3 f = Vec3.directionFromRotation(0, boss.yBodyRot);
        Vec3 left = new Vec3(f.z, 0, -f.x);
        Vec3 at = boss.position().add(f.scale(8.5)).add(left.scale(3.5));
        look(p, at.x, boss.getY(), at.z, boss.getX(), boss.getY() + 3.0, boss.getZ());
    }

    /** The target of a shot: an armour stand, a flier (an elytra stand high up), a husk far off, or two husks with AI. */
    private static void colossusTarget(ServerPlayer p, String target) {
        switch (target) {
            case "flier" -> cmd(p, "summon armor_stand -4 208 4 {NoGravity:1b,ShowArms:1b,Rotation:[150f,0f],"
                    + "ArmorItems:[{id:\"minecraft:iron_boots\",count:1},{id:\"minecraft:iron_leggings\",count:1},"
                    + "{id:\"minecraft:elytra\",count:1},{id:\"minecraft:iron_helmet\",count:1}]}");
            case "stand_far" -> cmd(p, "summon armor_stand 0 200 0 {Rotation:[0f,0f]}");
            case "stand_near" -> cmd(p, "summon armor_stand 0 200 8 {Rotation:[0f,0f]}");
            case "husk_far" -> cmd(p, husk(0.5, 1.5, 0, false));
            case "husks" -> {
                cmd(p, husk(-3.5, 6.5, 20, true));
                cmd(p, husk(3.5, 7.5, -20, true));
            }
            default -> cmd(p, "summon armor_stand 0 200 4 {Rotation:[0f,0f]}");
        }
    }

    /**
     * The camera of the death's close beats: in front of it to its left, 9.5 blocks out at a player's eye height, looking
     * 6.7 degrees down (at a point half a block up its body), so the whole Sovereign, its crown too, lies between the top
     * letterbox bar and the DEFEATED card (sovereignEye's camera looked up at its chest: the card hid its legs and hips).
     */
    private static void sovereignDeathEye(ServerPlayer p) {
        CelestialBoss boss = sovereign(p);
        if (boss == null) return;
        Vec3 f = Vec3.directionFromRotation(0, boss.yBodyRot);
        Vec3 left = new Vec3(f.z, 0, -f.x);
        Vec3 at = boss.position().add(f.scale(9.0)).add(left.scale(3.0));
        look(p, at.x, boss.getY(), at.z, boss.getX(), boss.getY() + 0.5, boss.getZ());
    }

    /**
     * One pose of an attack's clip from where a fighter stands (stage b): a fresh stage, the Colossus in {@code phase}
     * and its target, the attack frozen {@code frame} ticks after its impact ({@code _impact} on the impact tick, the
     * clip's impact pose; {@code _pose_t<k>} after it, {@code _pose_m<k>} before it), the camera then set on the
     * Colossus where it stands (rift_blink and portal_ambush step elsewhere).
     */
    private static void colossusPoseShot(String id, int phase, String target, int frame) {
        String shot = "boss2_ender_colossus_" + id + (frame == 0 ? "_impact" : frame > 0 ? "_pose_t" + frame : "_pose_m" + (-frame));
        step(40, shot + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
            colossusStage(p);
            cmd(p, colossusSummon(phase, true));
            colossusTarget(p, target);
            colossusCard(p);
        });
        step(Math.max(25, EC_WAIT + frame), shot + "_step", 0, 0, CameraType.FIRST_PERSON, p -> {
            CelestialBoss boss = colossusForce(p, id);
            if (boss == null) return;
            cmd(p, "tick freeze");
            cmd(p, "tick step " + (boss.attack(id).impactTick() + 1 + frame));
        });
        step(6, shot, 0, 0, CameraType.FIRST_PERSON, Showcase::colossusEye);
    }

    private static String colossusIntroSummon() {
        return "summon celestialascent:ender_colossus " + EC_X + " " + EC_Y + " " + EC_Z + " {Rotation:[180f,0f],PersistenceRequired:1b}";
    }

    /**
     * The intro, from its own camera ({@link #colossusIntroCam}: the climb out of the portal reads above the card): the
     * showcase player's Colossus kill is forgotten first (else the 40-tick veterans' intro, without a card). The HUD
     * shot comes 56 ticks in: it has climbed out of its portal and stands, the card is fully in. Then the clip, frozen
     * at its clip ticks ({@link CelestialBoss#sceneTickOf}: the intro starts on the Colossus's first tick): under the
     * ground, the crown and fists rising out of the portal, the grip on the rim, the haul, the steps out, the portal
     * closing, the look about, the roar.
     */
    private static void colossusIntroShots() {
        for (String sfx : new String[]{"", "_de"}) {
            step(40, "hud_boss2_ender_colossus_intro" + sfx + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
                colossusStage(p);
                forgetKill(p, "ender_colossus");
                if (sfx.equals("_de")) client(() -> {
                    if (languageBefore == null) languageBefore = Minecraft.getInstance().options.languageCode;
                    language("de_de");
                });
                colossusIntroCam(p);
            });
            step(56, "hud_boss2_ender_colossus_intro" + sfx, 0, 0, CameraType.FIRST_PERSON, p -> {
                cmd(p, colossusIntroSummon());
                colossusIntroCam(p);
            });
        }
        STEPS.add(new Step(10, p -> client(() -> {
            if (languageBefore != null) language(languageBefore);
            languageBefore = null;
        }), null, 0, 0, CameraType.FIRST_PERSON));
        for (int t : new int[]{2, 8, 12, 17, 22, 27, 31, 36, 52, 66, 84}) {
            step(20, "boss2_ender_colossus_intro_t" + t + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
                colossusStage(p);
                forgetKill(p, "ender_colossus");
                colossusIntroCam(p);
            });
            step(t + FROZEN_MARGIN, "boss2_ender_colossus_intro_t" + t, 0, 0, CameraType.FIRST_PERSON, p -> {
                cmd(p, colossusIntroSummon());
                cmd(p, "tick freeze");
                var boss = colossus(p);
                if (boss != null) cmd(p, "tick step " + (1 + boss.sceneTickOf(com.celestialascent.boss.BossScene.INTRO, t)));
            });
        }
        STEPS.add(new Step(5, Showcase::restoreKills, null, 0, 0, CameraType.FIRST_PERSON));
    }

    /**
     * The scenes frozen at their clip ticks ({@link CelestialBoss#sceneTickOf}): each stage change (stage 2: jolted, the
     * gather, the surge, the hold; stage 3: doubled over, the arms up, the surge, the hold) and each from the card camera
     * a second in ({@code _stage2}, {@code _stage3}: the ring of void at its feet, its guards stepping out behind it), the
     * stagger (rocked, kneeling, twitching, rising) and the death (death_1 kneeling after its cracks, death_2 kneeling over
     * the open void as its core flares, death_3 collapsing into it), also with cinematic scenes off, and two cracks frozen
     * as they flash.
     */
    private static void colossusSceneShots() {
        int[][] stages = {{1, 4}, {1, 12}, {1, 16}, {1, 32}, {2, 4}, {2, 13}, {2, 18}, {2, 32}};
        for (int[] st : stages) {
            int to = st[0], t = st[1];
            String shot = "boss2_ender_colossus_phase" + (to + 1) + "_t" + t;
            step(30, shot + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
                colossusStage(p);
                cmd(p, colossusSummon(to - 1, true));
                colossusCard(p);
                cmd(p, "gamemode spectator"); // the stage change's shockwave pushes every other player back
            });
            step(t + FROZEN_MARGIN, shot, 0, 0, CameraType.FIRST_PERSON, p -> {
                cmd(p, "data merge entity @e[type=celestialascent:ender_colossus,limit=1] {Health:" + (to == 1 ? 530 : 250) + "f}");
                cmd(p, "tick freeze");
                var boss = colossus(p);
                if (boss != null) cmd(p, "tick step " + (1 + boss.sceneTickOf(com.celestialascent.boss.BossScene.TRANSITION, t)));
            });
        }
        for (int to : new int[]{1, 2}) {
            String shot = "boss2_ender_colossus_stage" + (to + 1);
            step(30, shot + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
                colossusStage(p);
                cmd(p, colossusSummon(to - 1, true));
                colossusCard(p);
                cmd(p, "gamemode spectator");
            });
            step(24, shot, 0, 0, "data merge entity @e[type=celestialascent:ender_colossus,limit=1] {Health:" + (to == 1 ? 530 : 250) + "f}");
        }
        STEPS.add(new Step(5, p -> {
            cmd(p, "tick unfreeze");
            cmd(p, "gamemode creative");
        }, null, 0, 0, CameraType.FIRST_PERSON));
        for (int t : new int[]{4, 12, 26, 42}) {
            String shot = "boss2_ender_colossus_stagger" + (t == 12 ? "" : "_t" + t);
            step(30, shot + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
                colossusStage(p);
                cmd(p, colossusSummon(0, true));
                colossusFront(p);
            });
            step(t + FROZEN_MARGIN, shot, 0, 0, CameraType.FIRST_PERSON, p -> {
                colossusEye(p); // from in front of it, however its idle turned it
                int lag = 0;
                for (CelestialBoss b : p.serverLevel().getEntitiesOfClass(CelestialBoss.class, p.getBoundingBox().inflate(32))) {
                    b.hurt(b.damageSources().indirectMagic(p, p), (float) (0.07 * b.effectiveMaxHealth())); // past its armor
                    b.addPoise(CelestialBoss.POISE_SHARE);
                    lag = b.clipLag();
                }
                cmd(p, "tick freeze");
                cmd(p, "tick step " + (t + 1 + lag));
            });
        }
        colossusDeathShots("");
        colossusCrowdDeathShots();
        colossusCrackShots();
        STEPS.add(new Step(5, p -> {
            if (scenesBefore == null) scenesBefore = com.celestialascent.core.ModConfig.CINEMATIC_SCENES.get();
            com.celestialascent.core.ModConfig.CINEMATIC_SCENES.set(false);
        }, null, 0, 0, CameraType.FIRST_PERSON));
        colossusDeathShots("_plain");
        STEPS.add(new Step(5, p -> {
            cmd(p, "tick unfreeze");
            if (scenesBefore != null) com.celestialascent.core.ModConfig.CINEMATIC_SCENES.set(scenesBefore);
            scenesBefore = null;
        }, null, 0, 0, CameraType.FIRST_PERSON));
    }

    /** The death at clip ticks 50, 92 and 102 on the DEATH tick that shows each ({@code suffix} "_plain": scenes off). */
    private static void colossusDeathShots(String suffix) {
        String[] deaths = {"death_1", "death_2", "death_3"};
        int[] at = {50, 92, 102};
        for (int k = 0; k < 3; k++) {
            int t = at[k];
            String shot = "boss2_ender_colossus_" + deaths[k] + suffix;
            step(30, shot + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
                colossusStage(p);
                cmd(p, colossusSummon(0, true));
                colossusCard(p); // the death has its card too
            });
            step(t + FROZEN_MARGIN, shot, 0, 0, CameraType.FIRST_PERSON, p -> {
                var boss = colossus(p);
                if (boss != null) boss.faceTowards(p.position()); // its idle may have turned it: it dies facing the card camera
                cmd(p, "kill @e[type=celestialascent:ender_colossus]");
                cmd(p, "tick freeze");
                if (boss != null) cmd(p, "tick step " + boss.sceneTickOf(com.celestialascent.boss.BossScene.DEATH, t));
            });
        }
    }

    /**
     * Stage 3's crowd at its death, from the card camera: two real stage changes bring its five guards (behind it, away
     * from the camera) and its Riftlings (up to four); then it dies, they die with it, and the death must still read under
     * the card: {@code _death_crowd_1} kneeling at clip tick 50 (the guards crumbling round it), {@code _death_crowd_3}
     * the collapse at 102 (the guards' 80-tick deaths are over by then).
     */
    private static void colossusCrowdDeathShots() {
        String shot = "boss2_ender_colossus_death_crowd";
        step(30, shot + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
            colossusStage(p);
            cmd(p, colossusSummon(0, true));
            colossusCard(p);
            cmd(p, "gamemode spectator"); // the stage change's shockwave pushes every other player back; nobody's target
        });
        step(80, shot + "_stage2", 0, 0, "data merge entity @e[type=celestialascent:ender_colossus,limit=1] {Health:530f}");
        step(90, shot + "_stage3", 0, 0, "data merge entity @e[type=celestialascent:ender_colossus,limit=1] {Health:250f}");
        int[] at = {0};
        for (int t : new int[]{50, 102}) {
            int from = at[0];
            at[0] = t;
            step(t - from + FROZEN_MARGIN, shot + (t == 50 ? "_1" : "_3"), 0, 0, CameraType.FIRST_PERSON, p -> {
                var boss = colossus(p);
                if (boss == null) return;
                if (from == 0) {
                    colossusCard(p);
                    boss.faceTowards(p.position()); // it dies facing the card camera
                    cmd(p, "kill @e[type=celestialascent:ender_colossus]");
                    cmd(p, "tick freeze");
                    cmd(p, "tick step " + boss.sceneTickOf(com.celestialascent.boss.BossScene.DEATH, t));
                } else {
                    cmd(p, "tick step " + (boss.sceneTickOf(com.celestialascent.boss.BossScene.DEATH, t)
                            - boss.sceneTickOf(com.celestialascent.boss.BossScene.DEATH, from)));
                }
            });
        }
        STEPS.add(new Step(5, p -> {
            cmd(p, "tick unfreeze");
            cmd(p, "gamemode creative");
        }, null, 0, 0, CameraType.FIRST_PERSON));
    }

    /**
     * The death's first and last cracks, frozen on the DEATH tick their end stone flies ({@code EnderColossus.DEATH_CRACKS}
     * + 2, as its deathFx): they must spring from the pauldron and the crown as the clip shows them flying off.
     */
    private static void colossusCrackShots() {
        String[] parts = {"pauldron", "crown"};
        int[] at = {com.celestialascent.empire.EnderColossus.DEATH_CRACKS.get(0) + 2, com.celestialascent.empire.EnderColossus.DEATH_CRACKS.get(2) + 2};
        for (int k = 0; k < 2; k++) {
            int t = at[k];
            String shot = "boss2_ender_colossus_death_crack_" + parts[k];
            step(30, shot + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
                colossusStage(p);
                cmd(p, colossusSummon(0, true));
                look(p, -5.0, 200, 4.0, EC_X, 203.5, EC_Z);
            });
            step(t + FROZEN_MARGIN, shot, 0, 0, CameraType.FIRST_PERSON, p -> {
                var boss = colossus(p);
                colossusEye(p); // from in front of it, however its idle turned it
                cmd(p, "kill @e[type=celestialascent:ender_colossus]");
                cmd(p, "tick freeze");
                if (boss != null) cmd(p, "tick step " + boss.sceneTickOf(com.celestialascent.boss.BossScene.DEATH, t));
            });
        }
    }

    /**
     * The blends where a pop would show, frame by frame, every one at one angle (it faces the camera throughout): inversion
     * forced from the stage-2 idle (it starts and ends on idle_p2's base pose), 0 (still idle) to 6 ticks; its end back
     * into the idle; and the head as a stagger starts (the look fades while the stagger clip takes the head over): the
     * hit, then the game stepped a tick at a time until the stagger has begun (the tick after the hit), the frames counted
     * from there, a tick apart around where its clip comes on screen ({@link CelestialBoss#clipLag}: 6 ticks later).
     */
    private static void colossusBlendShots() {
        colossusSequence("boss2_ender_colossus_blend_start", 1, p -> colossusForce(p, "inversion"), 0, new int[]{1, 2, 3, 4, 5, 6});
        colossusSequence("boss2_ender_colossus_blend_end", 1, p -> colossusForce(p, "inversion"), 74, new int[]{76, 77, 78, 80, 82});
        colossusSequence("boss2_ender_colossus_blend_stagger", 0, p -> {
            CelestialBoss b = colossus(p);
            if (b == null) return;
            for (com.celestialascent.boss.BossAttack a : b.moveset()) b.setCooldown(a, 10_000);
            b.setNoAi(false); // the stagger comes on its next AI tick
            b.hurt(b.damageSources().indirectMagic(p, p), (float) (0.07 * b.effectiveMaxHealth())); // past its armor
            b.addPoise(CelestialBoss.POISE_SHARE);
        }, 0, new int[]{1, 4, 5, 6, 7, 8, 10}, true); // its clip shows clipLag (6) ticks after the stagger began
    }

    /** Set by a blend_stagger hit: the probe steps after it step the game a tick at a time until the stagger begins. */
    private static boolean colossusAwaitStagger;
    /** At most this many probe steps (a tick each) wait for the stagger after the hit. */
    private static final int STAGGER_PROBES = 12;

    /**
     * One Colossus frozen idle ({@code <name>_t0}), then {@code start} and a shot at each of {@code frames} (as
     * sentinelSequence, from {@link #colossusFront}): it waits without AI, facing the camera, its target (a stand) right
     * behind the camera, until {@code start} forces the attack ({@link #colossusForce} turns the AI on) or hits it; it
     * cannot walk (no speed), so neither the attack's start nor its end nor the hit turns or walks it, and the frames
     * compare the pose blend at one angle.
     */
    private static void colossusSequence(String name, int phase, Consumer<ServerPlayer> start, int skip, int[] frames) {
        colossusSequence(name, phase, start, skip, frames, false);
    }

    /**
     * As above; with {@code awaitStagger} the hit ({@code start}) gets a shot of its own ({@code <name>_hit}), the game is
     * then stepped a tick at a time (unnamed probe steps, so no shots) until the Colossus is staggered, and the frames
     * count from the tick its stagger began: the stagger comes on its next AI tick, not with the hit.
     */
    private static void colossusSequence(String name, int phase, Consumer<ServerPlayer> start, int skip, int[] frames,
                                         boolean awaitStagger) {
        step(40, name + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
            colossusStage(p);
            Vec3 toCam = colossusFrontDir();
            float yaw = (float) Math.toDegrees(Math.atan2(-toCam.x, toCam.z));
            cmd(p, "summon celestialascent:ender_colossus " + EC_X + " " + EC_Y + " " + EC_Z + " {Rotation:[" + yaw
                    + "f,0f],PersistenceRequired:1b,IntroDone:1b,NoAI:1b,Phase:" + phase
                    + ",attributes:[{id:\"minecraft:generic.movement_speed\",base:0.0d}]}");
            Vec3 stand = new Vec3(EC_X, EC_Y, EC_Z).add(toCam.scale(14)); // behind the camera, out of the view
            cmd(p, "summon armor_stand " + stand.x + " 200 " + stand.z + " {Rotation:[0f,0f]}");
            colossusFront(p);
        });
        step(10, skip > 0 ? name + "_hold" : name + "_t0", 0, 0, CameraType.FIRST_PERSON, p -> cmd(p, "tick freeze"));
        if (awaitStagger) {
            int[] stepped = {0};
            step(10, name + "_hit", 0, 0, CameraType.FIRST_PERSON, p -> {
                start.accept(p);
                colossusAwaitStagger = true;
                stepped[0] = 0;
            });
            for (int i = 0; i < STAGGER_PROBES; i++) {
                STEPS.add(new Step(3, p -> {
                    if (!colossusAwaitStagger) return;
                    CelestialBoss b = colossus(p);
                    if (b == null || b.isStaggered()) {
                        colossusAwaitStagger = false;
                        com.mojang.logging.LogUtils.getLogger().info("[showcase] {}: staggered {} ticks after the hit", name, stepped[0]);
                    } else {
                        cmd(p, "tick step 1");
                        stepped[0]++;
                    }
                }, null, 0, 0, CameraType.FIRST_PERSON));
            }
        }
        int[] at = {0};
        for (int k : frames) {
            int from = at[0];
            at[0] = k;
            step(10 + (from == 0 ? skip : 0), name + "_t" + k, 0, 0, CameraType.FIRST_PERSON, p -> {
                if (from == 0 && !awaitStagger) start.accept(p);
                if (from == 0 && colossusAwaitStagger) {
                    colossusAwaitStagger = false;
                    com.mojang.logging.LogUtils.getLogger().error("[showcase] {}: no stagger after {} ticks", name, STAGGER_PROBES);
                }
                cmd(p, "tick step " + (k - from));
            });
        }
        STEPS.add(new Step(5, p -> cmd(p, "tick unfreeze"), null, 0, 0, CameraType.FIRST_PERSON));
    }

    /**
     * The base loops: the three stand loops side by side (stage 1, 2, 3 from left to right), each stage's alone, each
     * stage's walk across the view; sky_inversion from the side (anti-air: the tether on the flier, it slammed down).
     */
    private static void colossusLoopShots() {
        step(50, "boss2_ender_colossus_idles", 0, 0, CameraType.FIRST_PERSON, p -> {
            colossusStage(p);
            for (int k = 0; k < 3; k++) {
                cmd(p, "summon celestialascent:ender_colossus " + ((1 - k) * 6) + " 200 12 {NoAI:1b,Rotation:[180f,0f],PersistenceRequired:1b,IntroDone:1b,Phase:" + k + "}");
            }
            look(p, 0, 200, -2.5, 0, 203.2, 12);
        });
        for (int k = 0; k < 3; k++) {
            int phase = k;
            step(40, "boss2_ender_colossus_idle_p" + (k + 1), 0, 0, CameraType.FIRST_PERSON, p -> {
                colossusStage(p);
                cmd(p, colossusSummon(phase, false));
                colossusFront(p);
            });
        }
        for (int k = 0; k < 3; k++) {
            int phase = k;
            String shot = "boss2_ender_colossus_walk_p" + (k + 1);
            step(10, shot + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
                colossusStage(p);
                cmd(p, "summon celestialascent:ender_colossus -12 200 12 {Rotation:[-90f,0f],PersistenceRequired:1b,IntroDone:1b,Phase:" + phase + "}");
                look(p, -1.0, 200, 3.0, -7.0, 202.6, 12); // it walks east, toward the camera
            });
            step(36, shot, 0, 0, CameraType.FIRST_PERSON, p -> {
                for (CelestialBoss b : p.serverLevel().getEntitiesOfClass(CelestialBoss.class, p.getBoundingBox().inflate(48))) {
                    b.getNavigation().moveTo(18, 200, 12, 1.0);
                }
            });
            step(8, shot + "_2", 0, 0, CameraType.FIRST_PERSON, p -> {});
        }
        step(40, "boss2_ender_colossus_antiair_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
            colossusStage(p);
            cmd(p, colossusSummon(0, true));
            cmd(p, "summon armor_stand 0 208 4 {NoGravity:1b,ShowArms:1b,Rotation:[180f,0f],"
                    + "ArmorItems:[{id:\"minecraft:iron_boots\",count:1},{id:\"minecraft:iron_leggings\",count:1},"
                    + "{id:\"minecraft:elytra\",count:1},{id:\"minecraft:iron_helmet\",count:1}]}");
            look(p, -14, 203, 8, 0, 205, 8);
        });
        step(30, "boss2_ender_colossus_antiair", 0, 0, CameraType.FIRST_PERSON, p -> {
            CelestialBoss boss = colossusForce(p, "sky_inversion");
            if (boss == null) return;
            cmd(p, "tick freeze");
            cmd(p, "tick step " + (boss.attack("sky_inversion").impactTick() + 1 + 2));
        });
        STEPS.add(new Step(5, p -> cmd(p, "tick unfreeze"), null, 0, 0, CameraType.FIRST_PERSON));
    }

    /**
     * The arena from above: before; its pillars risen during the stage change (about 1.5 s in), its guards stepping out
     * of their rifts; a crystal on each pillar; after the death scene (it must match before; its guards died with it,
     * dropping nothing; its own loot taken away).
     */
    private static void colossusArenaShots() {
        step(40, "boss2_ender_colossus_arena_before", 0, 0, CameraType.FIRST_PERSON, p -> {
            colossusStage(p);
            cmd(p, colossusSummon(0, true));
            cmd(p, "summon armor_stand 0 200 2 {Rotation:[0f,0f]}");
            look(p, -22, 224, -12, 0, 199, 12);
        });
        step(32, "boss2_ender_colossus_arena_phase2", 0, 0,
                "data merge entity @e[type=celestialascent:ender_colossus,limit=1] {Health:530f}");
        step(60, "boss2_ender_colossus_arena_guards", 0, 0, CameraType.FIRST_PERSON, p -> {});
        step(40, "boss2_ender_colossus_arena_crystals", 0, 0, CameraType.FIRST_PERSON, p -> {
            CelestialBoss boss = p.serverLevel().getEntitiesOfClass(com.celestialascent.empire.EnderColossus.class, p.getBoundingBox().inflate(48))
                    .stream().findFirst().orElse(null);
            if (boss == null) return;
            var stand = p.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.decoration.ArmorStand.class,
                    p.getBoundingBox().inflate(48)).stream().findFirst().orElse(null);
            if (stand == null) return;
            for (com.celestialascent.boss.BossAttack a : boss.moveset()) boss.setCooldown(a, 10_000);
            boss.setTarget(stand);
            boss.forceAttack("healing_crystals", stand);
        });
        // Its guards die with it (no loot): the after shot shows none of theirs, nor their arena edits.
        step(165, null, 0, 0, CameraType.FIRST_PERSON, p -> cmd(p, "kill @e[type=celestialascent:ender_colossus]"));
        step(10, "boss2_ender_colossus_arena_after", 0, 0, CameraType.FIRST_PERSON, p -> {
            cmd(p, "kill @e[type=minecraft:item]");
            cmd(p, "kill @e[type=minecraft:experience_orb]");
        });
    }

    /** A Riftling of that Colossus without AI, facing {@code yaw}; {@code emerging}: it climbs out of its rift. */
    private static void showRiftling(ServerPlayer p, CelestialBoss boss, double x, double y, double z, float yaw, boolean emerging) {
        var m = com.celestialascent.empire.Empire.RIFTLING.get().create(p.serverLevel());
        m.moveTo(x, y, z, yaw, 0);
        m.setYHeadRot(yaw);
        m.setYBodyRot(yaw);
        m.setNoAi(true);
        m.setBoss(boss);
        if (emerging) m.startEmerging();
        p.serverLevel().addFreshEntity(m);
    }

    /** An Ender Colossus without AI (no intro, it stands) for Riftlings to belong to. */
    private static CelestialBoss showColossus(ServerPlayer p, double x, double y, double z, float yaw) {
        CelestialBoss t = com.celestialascent.empire.Empire.COLOSSUS.get().create(p.serverLevel());
        t.moveTo(x, y, z, yaw, 0);
        t.setYHeadRot(yaw);
        t.setYBodyRot(yaw);
        t.setNoAi(true);
        t.skipIntro();
        t.setPersistenceRequired();
        p.serverLevel().addFreshEntity(t);
        return t;
    }

    /**
     * The Riftling: close up; two beside the Colossus; climbing out of its rift (about 0.3 s in: its claws first); and
     * breaking apart (about 0.6 s after the killing blow).
     */
    private static void colossusMinionShots() {
        step(50, "boss2_minion_riftling", 0, 12, CameraType.FIRST_PERSON, p -> {
            colossusStage(p);
            CelestialBoss boss = showColossus(p, 0.5, 200, -24, 0);
            showRiftling(p, boss, 0.5, 200, 4.5, 158, false);
            cmd(p, "gamemode spectator");
            cmd(p, "tp @s 0.5 199.6 2.2 0 12");
        });
        step(50, "boss2_ender_colossus_minion", 0, 6, CameraType.FIRST_PERSON, p -> {
            colossusStage(p);
            CelestialBoss boss = showColossus(p, 0.5, 200, 12.5, 180);
            showRiftling(p, boss, -3.5, 200, 7.5, 200, false);
            showRiftling(p, boss, 4.0, 200, 8.0, 160, false);
            cmd(p, "gamemode spectator");
            cmd(p, "tp @s 0.5 201.6 -1.5 0 6");
        });
        step(6, "boss2_minion_riftling_spawn", 0, 12, CameraType.FIRST_PERSON, p -> {
            colossusStage(p);
            CelestialBoss boss = showColossus(p, 0.5, 200, -24, 0);
            showRiftling(p, boss, 0.5, 200, 4.5, 160, true);
            cmd(p, "gamemode spectator");
            cmd(p, "tp @s 0.5 199.6 2.2 0 15");
        });
        step(30, "boss2_minion_riftling_death_setup", 0, 12, CameraType.FIRST_PERSON, p -> {
            colossusStage(p);
            CelestialBoss boss = showColossus(p, 0.5, 200, -24, 0);
            showRiftling(p, boss, 0.5, 200, 4.5, 145, false);
            cmd(p, "gamemode spectator");
            cmd(p, "tp @s 0.5 199.6 2.2 0 12");
        });
        // 12 ticks: past the killing blow's red flash, its crest and claws flying off.
        step(12, "boss2_minion_riftling_death", 0, 12, CameraType.FIRST_PERSON,
                p -> forShardlings(p, m -> m.kill()));
        STEPS.add(new Step(5, p -> cmd(p, "gamemode creative"), null, 0, 0, CameraType.FIRST_PERSON));
    }

    // ------------------------------------------------------------------ the Void Sovereign (Empire and Abyss lane)

    /** Where the Sovereign's attack shots summon it; the arena shots' middle; ticks a frozen attack shot waits past its frame. */
    private static final double VS_X = 0, VS_Y = 200, VS_Z = 12, VS_ARENA_Z = 6;
    private static final int VS_WAIT = 40;

    /**
     * The Void Sovereign's stage-a tour (its mechanics; its 1.x clips, borrowed ones for the new attacks):
     * <ul>
     *   <li>every attack frozen two ticks before its impact (its zone) and at moments after it (the meteors falling and
     *       landing, the pull on two husks, the shadow step's smoke and cleave, the snare on a flier, the wraiths, the
     *       collapse's pit, a chain yanking a stand back, the Unmaking's blinks);</li>
     *   <li>the arena from above: before, the abyssal throne with two rings gone, with all six gone, from the ground on
     *       what remains, and after the death scene (it must match before);</li>
     *   <li>its Void Wraith close up, two beside it, arriving and dying.</li>
     * </ul>
     * Its stage is a floor of abyssal stone on deepslate (two blocks thick, so the floor can crumble a block deep); the
     * second layer is cleared again at the end (the sky was there). Every step is named boss2_void_sovereign_* or
     * boss2_minion_void_wraith*, so -PshowcaseOnly="boss2_(void_sovereign|minion_void_wraith).*" runs exactly these.
     */
    private static void sovereignShots() {
        // {attack, phase, target, frames: ticks after the impact (negative: before)}
        Object[][] attacks = {
                {"void_cleave", 0, "stand_near", new int[]{-2, 1}},
                {"void_meteors", 0, "stand", new int[]{1, 9, 21}},
                {"black_hole", 0, "husks", new int[]{-2, 12, 40}},
                {"abyssal_rend", 0, "stand", new int[]{-2, 1}},
                {"shadow_step", 0, "stand_far", new int[]{-8, -5, -2, 1}}, // -5: a tick after the step (it snaps, never slides)
                {"void_snare", 0, "flier", new int[]{-2, 1}},
                {"wraith_call", 1, "stand", new int[]{2, 24}},
                {"collapse", 1, "stand", new int[]{-2, 2}},
                {"void_chains", 1, "stand_far", new int[]{-2, 3, 20}},
                {"unmaking", 2, "stand", new int[]{-2, 8, 14, 32}},
                {"abyssal_throne", 2, "stand", new int[]{-2}},
        };
        for (Object[] a : attacks) {
            for (int frame : (int[]) a[3]) sovereignAttackShot((String) a[0], (Integer) a[1], (String) a[2], frame);
        }
        // Stage b, the clips: {attack, phase, target, close frames: ticks after the impact (negative: before)}
        Object[][] poses = {
                {"void_cleave", 0, "stand_near", new int[]{-5, 0}},
                {"void_meteors", 0, "stand", new int[]{0, 18}},
                {"black_hole", 0, "husks", new int[]{-3, 0, 30}},
                {"abyssal_rend", 0, "stand", new int[]{-4, 0}},
                {"shadow_step", 0, "stand_far", new int[]{-7, -5, 0}},
                {"void_snare", 0, "flier", new int[]{-4, 0}},
                {"wraith_call", 1, "stand", new int[]{0}},
                {"collapse", 1, "stand", new int[]{-5, 0}},
                {"void_chains", 1, "stand_far", new int[]{-4, 0, 20}},
                {"unmaking", 2, "stand", new int[]{0, 6, 14}},
                {"abyssal_throne", 2, "stand", new int[]{-4, 0}},
        };
        sovereignIntroShots();
        for (Object[] a : poses) {
            for (int frame : (int[]) a[3]) sovereignPoseShot((String) a[0], (Integer) a[1], (String) a[2], frame);
        }
        sovereignSceneShots();
        sovereignBlendShots();
        sovereignLoopShots();
        sovereignArenaShots();
        sovereignMinionShots();
        sovereignFxShots();
        STEPS.add(new Step(5, p -> {
            cmd(p, "tick unfreeze");
            discardBosses(p);
            cmd(p, "kill @e[type=minecraft:husk]");
            cmd(p, "kill @e[type=celestialascent:void_wraith]");
            cmd(p, "kill @e[type=celestialascent:warning_zone]");
            cmd(p, "fill -24 198 -12 24 198 24 minecraft:air"); // the stage's second layer (the sky was there)
            cmd(p, "gamemode creative");
            p.getAbilities().flying = true;
            p.onUpdateAbilities();
        }, null, 0, 0, CameraType.FIRST_PERSON));
        // The animation check's summary once the tour is over: "[AnimCheck] PASS ..." covers every frame of the run.
        STEPS.add(new Step(5, p -> client(AnimCheck::end), "boss2_void_sovereign_anim_check_result", 0, 0, CameraType.FIRST_PERSON));
    }

    /**
     * Its real effects (Fx 2.0, stage c) in the dark (night on its abyssal stone; a few by day), at their key moments: each
     * attack frozen {@code frame} ticks after its impact (negative: in the windup) from the side, from above or at a
     * player's eye height ({@code boss2_void_sovereign_fx_<attack>_t<k>[_high|_eye][_day]}); its stage-3 darkness; the
     * throne's trenches as void; the intro's rift, the stage change's burst and the death's implosion.
     */
    private static void sovereignFxShots() {
        // {attack, phase, target, frame, camera (0 side, 1 high, 2 eye), day}
        Object[][] shots = {
                {"void_cleave", 0, "stand_near", 1, 0, false}, {"void_cleave", 0, "stand_near", 2, 2, false},
                {"void_cleave", 0, "stand_near", 0, 0, false}, {"void_cleave", 0, "stand_near", 2, 1, false}, {"void_cleave", 0, "stand_near", 1, 0, true},
                {"void_meteors", 0, "stand", 12, 1, false}, {"void_meteors", 0, "stand", 22, 0, false}, {"void_meteors", 0, "stand", 22, 0, true},
                {"void_meteors", 0, "stand", 8, 0, false}, {"void_meteors", 0, "stand", 8, 0, true},
                {"black_hole", 0, "husks", -4, 1, false}, {"black_hole", 0, "husks", 20, 1, false}, {"black_hole", 0, "husks", 20, 2, false},
                {"black_hole", 0, "husks", 20, 1, true},
                {"abyssal_rend", 0, "stand", 2, 0, false}, {"abyssal_rend", 0, "stand", 4, 2, false}, {"abyssal_rend", 0, "stand", 2, 1, true},
                {"shadow_step", 0, "stand_far", -12, 0, false}, {"shadow_step", 0, "stand_far", -5, 0, false}, {"shadow_step", 0, "stand_far", 1, 2, false},
                {"shadow_step", 0, "stand_far", -12, 3, false},
                {"void_snare", 0, "flier", -3, 0, false}, {"void_snare", 0, "flier", 1, 0, false},
                {"wraith_call", 1, "stand", 2, 0, false},
                {"collapse", 1, "stand", 3, 1, false}, {"collapse", 1, "stand", 30, 2, false},
                {"void_chains", 1, "stand_far", -6, 0, false}, {"void_chains", 1, "stand_far", 20, 0, false}, {"void_chains", 1, "stand_far", 20, 2, false},
                {"void_chains", 1, "stand_far", 20, 0, true}, {"void_chains", 1, "stand_far", 20, 2, true},
                {"unmaking", 2, "stand", -8, 0, false}, {"unmaking", 2, "stand", 15, 1, false}, {"unmaking", 2, "stand", 15, 2, false},
                {"unmaking", 2, "stand", -8, 0, true},
        };
        for (Object[] a : shots) sovereignFxShot((String) a[0], (Integer) a[1], (String) a[2], (Integer) a[3], (Integer) a[4], (Boolean) a[5]);
        // the stage-3 darkness round it, from outside and from inside it
        for (int inside = 0; inside < 2; inside++) {
            boolean in = inside == 1;
            String shot = "boss2_void_sovereign_fx_darkness" + (in ? "_inside" : "");
            step(30, shot + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
                sovereignStage(p);
                cmd(p, "time set 18000");
                cmd(p, sovereignSummon(2, VS_Z, true));
                cmd(p, "summon armor_stand 0 200 4 {Rotation:[0f,0f]}");
                if (in) look(p, 3, 200, 4, 0, 201.5, 10);
                else look(p, -16, 205, -10, 0, 202, 9);
            });
            step(60, shot, 0, 0, CameraType.FIRST_PERSON, p -> {
                CelestialBoss boss = sovereign(p);
                if (boss == null) return;
                for (com.celestialascent.boss.BossAttack a : boss.moveset()) boss.setCooldown(a, 10_000);
            });
        }
        // the throne's trenches as void: two rings gone, from above and from the ground
        step(40, "boss2_void_sovereign_fx_throne_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
            sovereignStage(p);
            cmd(p, "time set 18000");
            cmd(p, sovereignSummon(2, VS_Z, true));
            cmd(p, "summon armor_stand 0 200 4 {Rotation:[0f,0f]}");
            look(p, -24, 222, -14, 0, 199, 10);
        });
        step(31 + 40 + 72 + 10, "boss2_void_sovereign_fx_throne", 0, 0, CameraType.FIRST_PERSON, p -> sovereignForce(p, "abyssal_throne"));
        step(12, "boss2_void_sovereign_fx_throne_ground", 0, 0, CameraType.FIRST_PERSON, p -> look(p, 2, 200, 3, 9, 199, 18));
        // the intro's rift and its star kindling, the stage change's burst, the death's implosion
        for (int t : new int[]{4, 18, 29}) {
            String shot = "boss2_void_sovereign_fx_intro_s" + t;
            step(30, shot + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
                sovereignStage(p);
                cmd(p, "time set 18000");
                // from above, looking down past it: the rift at its feet stands over the title card
                look(p, 0, 207, 1, 0, 197, 8);
            });
            step(t + FROZEN_MARGIN, shot, 0, 0, CameraType.FIRST_PERSON, p -> {
                cmd(p, "summon celestialascent:void_sovereign " + VS_X + " " + VS_Y + " " + VS_Z + " {Rotation:[180f,0f],PersistenceRequired:1b}");
                cmd(p, "tick freeze");
                cmd(p, "tick step " + (1 + t));
            });
        }
        STEPS.add(new Step(5, Showcase::restoreKills, null, 0, 0, CameraType.FIRST_PERSON));
        for (int t : new int[]{2, 24}) {
            String shot = "boss2_void_sovereign_fx_stage2_s" + t;
            step(30, shot + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
                sovereignStage(p);
                cmd(p, "time set 18000");
                cmd(p, sovereignSummon(0, VS_Z, true));
                look(p, -4, 200, 2, 0, 201.5, 12);
                cmd(p, "gamemode spectator");
            });
            step(t + FROZEN_MARGIN, shot, 0, 0, CameraType.FIRST_PERSON, p -> {
                cmd(p, "data merge entity @e[type=celestialascent:void_sovereign,limit=1] {Health:1900f}");
                cmd(p, "tick freeze");
                cmd(p, "tick step " + (1 + t));
            });
        }
        step(5, null, 0, 0, "gamemode creative");
        for (int t : new int[]{32, 97, 113}) {
            String shot = "boss2_void_sovereign_fx_death_t" + t;
            step(30, shot + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
                sovereignStage(p);
                cmd(p, "time set 18000");
                cmd(p, sovereignSummon(0, VS_Z, true));
                look(p, -4, 200, 3, 0, 201.5, 12);
            });
            step(t + FROZEN_MARGIN, shot, 0, 0, CameraType.FIRST_PERSON, p -> {
                var boss = sovereign(p);
                cmd(p, "kill @e[type=celestialascent:void_sovereign]");
                cmd(p, "tick freeze");
                if (boss != null) cmd(p, "tick step " + boss.sceneTickOf(com.celestialascent.boss.BossScene.DEATH, t));
            });
        }
        step(5, null, 0, 0, "tick unfreeze");
    }

    /** One effect frame ({@link #sovereignFxShots}): at night unless {@code day}. */
    private static void sovereignFxShot(String id, int phase, String target, int frame, int camera, boolean day) {
        String shot = "boss2_void_sovereign_fx_" + id + "_t" + frame + (camera == 1 ? "_high" : camera == 2 ? "_eye" : camera == 3 ? "_edge" : "")
                + (day ? "_day" : "");
        step(40, shot + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
            sovereignStage(p);
            if (!day) cmd(p, "time set 18000");
            cmd(p, sovereignSummon(phase, VS_Z, true));
            switch (target) {
                case "flier" -> cmd(p, "summon armor_stand -4 208 4 {NoGravity:1b,ShowArms:1b,Rotation:[150f,0f],"
                        + "ArmorItems:[{id:\"minecraft:iron_boots\",count:1},{id:\"minecraft:iron_leggings\",count:1},"
                        + "{id:\"minecraft:elytra\",count:1},{id:\"minecraft:iron_helmet\",count:1}]}");
                case "stand_far" -> cmd(p, "summon armor_stand 0 200 1 {Rotation:[0f,0f]}");
                case "stand_near" -> cmd(p, "summon armor_stand 0 200 8 {Rotation:[0f,0f]}");
                case "husks" -> {
                    cmd(p, husk(-4.5, 4.5, 20, true));
                    cmd(p, husk(4.5, 3.5, -20, true));
                }
                default -> cmd(p, "summon armor_stand 0 200 4 {Rotation:[0f,0f]}");
            }
            if (camera == 1) look(p, -18, 218, -8, 0, 200, 7);
            else if (camera == 2) look(p, 2.5, 200, 0, 0, 201.8, 12); // where a player fighting it stands, eye height
            else if (camera == 3) look(p, -7, 200.2, -1.7, 0, 201.7, -1.5); // edge-on to the rift behind its target
            else if (id.equals("void_snare")) look(p, -16, 206, -2, -1, 204, 8);
            else look(p, -13, 205, -1, 0, 201.5, 8);
        });
        step(Math.max(25, VS_WAIT + frame), shot, 0, 0, CameraType.FIRST_PERSON, p -> {
            CelestialBoss boss = sovereignForce(p, id);
            if (boss == null) return;
            cmd(p, "tick freeze");
            cmd(p, "tick step " + (boss.attack(id).impactTick() + 1 + frame));
        });
    }

    /** A clean stage for the Sovereign: abyssal stone on deepslate, without its leftovers (wraiths, husks, zones). */
    private static void sovereignStage(ServerPlayer p) {
        cmd(p, "tick unfreeze");
        aiStage(p, "deepslate", 6000);
        cmd(p, "fill -24 199 -12 24 199 24 celestialascent:abyssal_stone");
        cmd(p, "fill -24 198 -12 24 198 24 minecraft:deepslate");
        cmd(p, "kill @e[type=celestialascent:warning_zone]");
        cmd(p, "kill @e[type=celestialascent:void_wraith]");
        cmd(p, "kill @e[type=minecraft:husk]");
        cmd(p, "kill @e[type=minecraft:item]");
        cmd(p, "kill @e[type=minecraft:experience_orb]");
    }

    private static String sovereignSummon(int phase, double z, boolean ai) {
        return "summon celestialascent:void_sovereign " + VS_X + " " + VS_Y + " " + z + " {Rotation:[180f,0f],PersistenceRequired:1b,"
                + "IntroDone:1b,Phase:" + phase + (ai ? "" : ",NoAI:1b") + "}";
    }

    /** One frozen frame of an attack: {@code frame} ticks after its impact (negative: before; its zone fills). */
    private static void sovereignAttackShot(String id, int phase, String target, int frame) {
        String shot = "boss2_void_sovereign_" + id + (frame == -2 ? "" : frame < 0 ? "_m" + (-frame) : "_t" + frame);
        step(40, shot + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
            sovereignStage(p);
            cmd(p, sovereignSummon(phase, VS_Z, true));
            switch (target) {
                case "flier" -> cmd(p, "summon armor_stand -4 208 4 {NoGravity:1b,ShowArms:1b,Rotation:[150f,0f],"
                        + "ArmorItems:[{id:\"minecraft:iron_boots\",count:1},{id:\"minecraft:iron_leggings\",count:1},"
                        + "{id:\"minecraft:elytra\",count:1},{id:\"minecraft:iron_helmet\",count:1}]}");
                case "stand_far" -> cmd(p, "summon armor_stand 0 200 1 {Rotation:[0f,0f]}");
                case "stand_near" -> cmd(p, "summon armor_stand 0 200 8 {Rotation:[0f,0f]}");
                case "husks" -> {
                    cmd(p, husk(-4.5, 4.5, 20, true));
                    cmd(p, husk(4.5, 3.5, -20, true));
                }
                default -> cmd(p, "summon armor_stand 0 200 4 {Rotation:[0f,0f]}");
            }
            switch (id) {
                case "void_snare" -> look(p, -16, 206, -2, -1, 204, 8);
                case "void_meteors", "black_hole", "unmaking", "void_chains", "collapse" -> look(p, -18, 218, -8, 0, 200, 7);
                case "wraith_call" -> look(p, -7, 204.5, 3, 0, 203, 11); // close: the wraiths are small
                case "shadow_step" -> look(p, -12, 207, -9, 0, 200, 3);
                case "abyssal_throne" -> look(p, -14, 206, 0, 0, 202, 11);
                default -> look(p, -13, 208, -2, 0, 200, 7);
            }
        });
        step(Math.max(25, VS_WAIT + frame), shot, 0, 0, CameraType.FIRST_PERSON, p -> {
            CelestialBoss boss = sovereignForce(p, id);
            if (boss == null) return;
            cmd(p, "tick freeze");
            cmd(p, "tick step " + (boss.attack(id).impactTick() + 1 + frame));
        });
    }

    /** Forces one of the Sovereign's attacks on the target around it (a husk first, else a stand); the Sovereign, or null. */
    private static CelestialBoss sovereignForce(ServerPlayer p, String id) {
        var level = p.serverLevel();
        CelestialBoss boss = sovereign(p);
        net.minecraft.world.entity.LivingEntity target = level.getEntitiesOfClass(net.minecraft.world.entity.monster.Husk.class,
                p.getBoundingBox().inflate(48)).stream().min(java.util.Comparator.comparingDouble(h -> h.getZ())).orElse(null);
        if (target == null) {
            target = level.getEntitiesOfClass(net.minecraft.world.entity.decoration.ArmorStand.class, p.getBoundingBox().inflate(48))
                    .stream().findFirst().orElse(null);
        }
        if (boss == null || target == null) return null;
        // Nothing of its own after the forced attack: a frame past its end shows what that attack left.
        for (com.celestialascent.boss.BossAttack a : boss.moveset()) boss.setCooldown(a, 10_000);
        boss.setNoAi(false);
        boss.setTarget(target);
        boss.forceAttack(id, target);
        return boss;
    }

    /** The Void Sovereign near the camera player (the shots summon one at a time), or null. */
    private static com.celestialascent.abyss.VoidSovereign sovereign(ServerPlayer p) {
        return p.serverLevel().getEntitiesOfClass(com.celestialascent.abyss.VoidSovereign.class, p.getBoundingBox().inflate(48))
                .stream().findFirst().orElse(null);
    }

    /**
     * The arena from above (the whole of the throne's reach): before; the abyssal throne with its two outer rings gone
     * (the third one's warning on its way); with all six gone, round the floor within 6 blocks of where it stood; the
     * same from the ground, on what remains; and after the death scene (it must match before).
     */
    private static void sovereignArenaShots() {
        step(40, "boss2_void_sovereign_arena_before", 0, 0, CameraType.FIRST_PERSON, p -> {
            sovereignStage(p);
            cmd(p, sovereignSummon(2, VS_ARENA_Z, true));
            cmd(p, "summon armor_stand 0 200 0 {Rotation:[0f,0f]}");
            look(p, -26, 232, -18, 0, 199, VS_ARENA_Z);
        });
        // The throne's impact is 31 ticks after it is forced; ring k goes 40 + 72 k ticks after the impact.
        step(31 + 40 + 72 + 6, "boss2_void_sovereign_arena_during", 0, 0, CameraType.FIRST_PERSON, p -> {
            CelestialBoss boss = sovereign(p);
            if (boss == null) return;
            var stand = p.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.decoration.ArmorStand.class,
                    p.getBoundingBox().inflate(48)).stream().findFirst().orElse(null);
            if (stand == null) return;
            for (com.celestialascent.boss.BossAttack a : boss.moveset()) boss.setCooldown(a, 10_000);
            boss.setTarget(stand);
            boss.forceAttack("abyssal_throne", stand);
        });
        step(72 * 4 + 4, "boss2_void_sovereign_arena_throne", 0, 0, CameraType.FIRST_PERSON, p -> {});
        step(10, "boss2_void_sovereign_arena_ground", 0, 0, CameraType.FIRST_PERSON, p ->
                look(p, 2.5, 200.4, VS_ARENA_Z - 4.5, -4, 200, VS_ARENA_Z - 14));
        step(165, null, 0, 0, CameraType.FIRST_PERSON, p -> {
            look(p, -26, 232, -18, 0, 199, VS_ARENA_Z);
            cmd(p, "kill @e[type=celestialascent:void_sovereign]");
        });
        step(10, "boss2_void_sovereign_arena_after", 0, 0, CameraType.FIRST_PERSON, p -> {
            cmd(p, "kill @e[type=minecraft:item]");
            cmd(p, "kill @e[type=minecraft:experience_orb]");
            cmd(p, "kill @e[type=minecraft:armor_stand]");
        });
    }

    /** A Void Wraith without AI, facing {@code yaw}, of that Sovereign. */
    private static void showWraith(ServerPlayer p, CelestialBoss boss, double x, double y, double z, float yaw) {
        var w = com.celestialascent.abyss.Abyss.VOID_WRAITH.get().create(p.serverLevel());
        w.moveTo(x, y, z, yaw, 0);
        w.setYHeadRot(yaw);
        w.setYBodyRot(yaw);
        w.setNoAi(true);
        w.setPersistenceRequired();
        if (boss instanceof com.celestialascent.abyss.VoidSovereign s) w.setSovereign(s);
        p.serverLevel().addFreshEntity(w);
    }

    /** A Void Sovereign without AI (no intro, it stands) for wraiths to belong to. */
    private static CelestialBoss showSovereign(ServerPlayer p, double x, double y, double z, float yaw) {
        CelestialBoss t = com.celestialascent.abyss.Abyss.VOID_SOVEREIGN.get().create(p.serverLevel());
        t.moveTo(x, y, z, yaw, 0);
        t.setYHeadRot(yaw);
        t.setYBodyRot(yaw);
        t.setNoAi(true);
        t.skipIntro();
        t.setPersistenceRequired();
        p.serverLevel().addFreshEntity(t);
        return t;
    }

    /**
     * The Void Wraith: close up; two beside the Sovereign; arriving with wraith_call (2 ticks after its impact, in their
     * soul fire); and dying (half a second after the killing blow).
     */
    private static void sovereignMinionShots() {
        step(50, "boss2_minion_void_wraith", 0, 10, CameraType.FIRST_PERSON, p -> {
            sovereignStage(p);
            CelestialBoss boss = showSovereign(p, 0.5, 200, -24, 0);
            showWraith(p, boss, 0.5, 201.2, 4.5, 180);
            cmd(p, "gamemode spectator");
            cmd(p, "tp @s 0.5 200.4 2.4 0 10");
        });
        step(50, "boss2_void_sovereign_minion", 0, 6, CameraType.FIRST_PERSON, p -> {
            sovereignStage(p);
            CelestialBoss boss = showSovereign(p, 0.5, 200, 10.5, 180);
            showWraith(p, boss, -3.0, 203, 7.0, 200);
            showWraith(p, boss, 4.0, 202.5, 7.5, 160);
            cmd(p, "gamemode spectator");
            cmd(p, "tp @s 0.5 201.6 -2.5 0 2");
        });
        step(40, "boss2_minion_void_wraith_spawn_setup", 0, 6, CameraType.FIRST_PERSON, p -> {
            sovereignStage(p);
            cmd(p, sovereignSummon(1, 10.5, true));
            cmd(p, "summon armor_stand 0 200 2 {Rotation:[0f,0f]}");
            cmd(p, "gamemode spectator");
            cmd(p, "tp @s 0.5 201.6 -2.5 0 2");
        });
        step(VS_WAIT, "boss2_minion_void_wraith_spawn", 0, 6, CameraType.FIRST_PERSON, p -> {
            CelestialBoss boss = sovereignForce(p, "wraith_call");
            if (boss == null) return;
            cmd(p, "tick freeze");
            cmd(p, "tick step " + (boss.attack("wraith_call").impactTick() + 1 + 2));
        });
        step(30, "boss2_minion_void_wraith_death_setup", 0, 10, CameraType.FIRST_PERSON, p -> {
            sovereignStage(p);
            CelestialBoss boss = showSovereign(p, 0.5, 200, -24, 0);
            showWraith(p, boss, 0.5, 201.2, 4.5, 170);
            cmd(p, "gamemode spectator");
            cmd(p, "tp @s 0.5 200.4 2.4 0 10");
        });
        step(10, "boss2_minion_void_wraith_death", 0, 10, "kill @e[type=celestialascent:void_wraith]");
        STEPS.add(new Step(5, p -> {
            cmd(p, "tick unfreeze");
            cmd(p, "gamemode creative");
        }, null, 0, 0, CameraType.FIRST_PERSON));
    }

    // ------------------------------------------------------------------ Void Sovereign, stage b: the clips

    /** The target of a Sovereign shot: an armour stand (near, far), a flier (an elytra stand high up), two husks with AI. */
    private static void sovereignTarget(ServerPlayer p, String target) {
        switch (target) {
            case "flier" -> cmd(p, "summon armor_stand -4 208 4 {NoGravity:1b,ShowArms:1b,Rotation:[150f,0f],"
                    + "ArmorItems:[{id:\"minecraft:iron_boots\",count:1},{id:\"minecraft:iron_leggings\",count:1},"
                    + "{id:\"minecraft:elytra\",count:1},{id:\"minecraft:iron_helmet\",count:1}]}");
            case "stand_far" -> cmd(p, "summon armor_stand 0 200 1 {Rotation:[0f,0f]}");
            case "stand_near" -> cmd(p, "summon armor_stand 0 200 8 {Rotation:[0f,0f]}");
            case "husks" -> {
                cmd(p, husk(-4.5, 4.5, 20, true));
                cmd(p, husk(4.5, 3.5, -20, true));
            }
            default -> cmd(p, "summon armor_stand 0 200 4 {Rotation:[0f,0f]}");
        }
    }

    /**
     * The camera of the scenes with a title card (the stage changes, the death): 12 blocks out in front of it at eye
     * height, looking down past its feet (to a point 0.8 under its ground), so the whole Sovereign, kneeling too, stands
     * above the card and its stage name.
     */
    private static void sovereignCard(ServerPlayer p) {
        look(p, -2.6, 200, 0.3, VS_X, 199.2, VS_Z);
    }

    /**
     * The camera of the intro (its card on): 10 blocks out in front of it, a little to its left, its eye 4.4 blocks up,
     * looking 21 degrees down, so the kneeling Sovereign and the crown's shards on the floor round it lie above the
     * card's band and the roaring Sovereign stays below the top letterbox bar.
     */
    private static void sovereignIntroCam(ServerPlayer p) {
        double dx = 2.2, dz = 9.8; // from the camera to the Sovereign
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        cmd(p, "tp @s " + (VS_X - dx) + " " + (VS_Y + 4.4 - 1.62) + " " + (VS_Z - dz) + " " + yaw + " 21");
    }

    /** Where the camera of the stand-still shots stands (x, z): in front of the Sovereign to its left. */
    private static final double VS_FRONT_X = -4.5, VS_FRONT_Z = 3.0;

    /** The camera of the stand-still shots (loops, stagger, blends): in front of it to its left, at a player's eye height. */
    private static void sovereignFront(ServerPlayer p) {
        look(p, VS_FRONT_X, 200, VS_FRONT_Z, VS_X, 202.6, VS_Z);
    }

    /**
     * {@link #sovereignFront}'s camera looking a little down (at a point 0.8 up its body), so the whole Sovereign lies
     * above the death's DEFEATED card.
     */
    private static void sovereignFrontLow(ServerPlayer p) {
        look(p, VS_FRONT_X, 200, VS_FRONT_Z, VS_X, 200.8, VS_Z);
    }

    /** From the Sovereign toward the camera of {@link #sovereignFront} (flat, unit). */
    private static Vec3 sovereignFrontDir() {
        return new Vec3(VS_FRONT_X - VS_X, 0, VS_FRONT_Z - VS_Z).normalize();
    }

    /**
     * The camera of the pose shots, set on the Sovereign where it stands now (shadow_step and the Unmaking move it): where
     * a player fighting it stands, at a player's eye height, in front of it to its left, looking at its chest.
     */
    private static void sovereignEye(ServerPlayer p) {
        CelestialBoss boss = sovereign(p);
        if (boss == null) return;
        Vec3 f = Vec3.directionFromRotation(0, boss.yBodyRot);
        Vec3 left = new Vec3(f.z, 0, -f.x);
        Vec3 at = boss.position().add(f.scale(8.5)).add(left.scale(3.5));
        look(p, at.x, boss.getY(), at.z, boss.getX(), boss.getY() + 2.8, boss.getZ());
    }

    /**
     * One pose of an attack's clip from where a fighter stands (stage b): a fresh stage, the Sovereign in {@code phase} and
     * its target, the attack frozen {@code frame} ticks after its impact ({@code _impact} on the impact tick, the clip's
     * impact pose; {@code _pose_t<k>} after it, {@code _pose_m<k>} before it), the camera then set on the Sovereign where
     * it stands.
     */
    private static void sovereignPoseShot(String id, int phase, String target, int frame) {
        String shot = "boss2_void_sovereign_" + id + (frame == 0 ? "_impact" : frame > 0 ? "_pose_t" + frame : "_pose_m" + (-frame));
        step(40, shot + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
            sovereignStage(p);
            cmd(p, sovereignSummon(phase, VS_Z, true));
            sovereignTarget(p, target);
            sovereignCard(p);
        });
        step(Math.max(25, VS_WAIT + frame), shot + "_step", 0, 0, CameraType.FIRST_PERSON, p -> {
            CelestialBoss boss = sovereignForce(p, id);
            if (boss == null) return;
            cmd(p, "tick freeze");
            cmd(p, "tick step " + (boss.attack(id).impactTick() + 1 + frame));
        });
        step(6, shot, 0, 0, CameraType.FIRST_PERSON, Showcase::sovereignEye);
    }

    private static String sovereignIntroSummon() {
        return "summon celestialascent:void_sovereign " + VS_X + " " + VS_Y + " " + VS_Z + " {Rotation:[180f,0f],PersistenceRequired:1b}";
    }

    /**
     * The intro, from its own camera ({@link #sovereignIntroCam}): the showcase player's Sovereign kill is forgotten first
     * (else the 40-tick veterans' intro, without a card). The HUD shot comes 56 ticks in: it stands, the card fully in.
     * Then the clip, frozen at its clip ticks ({@link CelestialBoss#sceneTickOf}): kneeling with its shards on the floor,
     * the shards rising, the star kindling ("ignite"), rising off its knees, standing ("stand"), the look about, the
     * gather, the roar, the hold.
     */
    private static void sovereignIntroShots() {
        for (String sfx : new String[]{"", "_de"}) {
            step(40, "hud_boss2_void_sovereign_intro" + sfx + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
                sovereignStage(p);
                forgetKill(p, "void_sovereign");
                if (sfx.equals("_de")) client(() -> {
                    if (languageBefore == null) languageBefore = Minecraft.getInstance().options.languageCode;
                    language("de_de");
                });
                sovereignIntroCam(p);
            });
            step(56, "hud_boss2_void_sovereign_intro" + sfx, 0, 0, CameraType.FIRST_PERSON, p -> {
                cmd(p, sovereignIntroSummon());
                sovereignIntroCam(p);
            });
        }
        STEPS.add(new Step(10, p -> client(() -> {
            if (languageBefore != null) language(languageBefore);
            languageBefore = null;
        }), null, 0, 0, CameraType.FIRST_PERSON));
        for (int t : new int[]{2, 12, 20, 23, 28, com.celestialascent.abyss.VoidSovereign.INTRO_STAND, 52, 66, 72, 86, 104}) {
            step(20, "boss2_void_sovereign_intro_t" + t + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
                sovereignStage(p);
                forgetKill(p, "void_sovereign");
                sovereignIntroCam(p);
            });
            step(t + FROZEN_MARGIN, "boss2_void_sovereign_intro_t" + t, 0, 0, CameraType.FIRST_PERSON, p -> {
                cmd(p, sovereignIntroSummon());
                cmd(p, "tick freeze");
                var boss = sovereign(p);
                if (boss != null) cmd(p, "tick step " + (1 + boss.sceneTickOf(com.celestialascent.boss.BossScene.INTRO, t)));
            });
        }
        STEPS.add(new Step(5, Showcase::restoreKills, null, 0, 0, CameraType.FIRST_PERSON));
        // the veterans' 40-tick intro (the kill remembered) on the tick that shows "stand": standing before the cut
        step(20, "boss2_void_sovereign_intro_veteran_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
            sovereignStage(p);
            sovereignIntroCam(p);
        });
        step(com.celestialascent.abyss.VoidSovereign.INTRO_STAND + FROZEN_MARGIN, "boss2_void_sovereign_intro_veteran", 0, 0,
                CameraType.FIRST_PERSON, p -> {
            cmd(p, sovereignIntroSummon());
            cmd(p, "tick freeze");
            var boss = sovereign(p);
            if (boss != null) cmd(p, "tick step " + (1 + boss.sceneTickOf(com.celestialascent.boss.BossScene.INTRO,
                    com.celestialascent.abyss.VoidSovereign.INTRO_STAND)));
        });
        STEPS.add(new Step(5, p -> cmd(p, "tick unfreeze"), null, 0, 0, CameraType.FIRST_PERSON));
    }

    /**
     * The scenes frozen at their clip ticks ({@link CelestialBoss#sceneTickOf}): each stage change (jolted or doubled
     * over, the gather, the surge, the hold) and each from the card camera a second in ({@code _stage2}, {@code _stage3}:
     * the ring of void at its feet), the stagger (rocked, kneeling, twitching, rising) and the death (death_1 on its knees
     * as its shards land, death_2 as its star flares a last time, death_3 as it fades after the implosion), also with
     * cinematic scenes off.
     */
    private static void sovereignSceneShots() {
        int[][] stages = {{1, 4}, {1, 12}, {1, 17}, {1, 32}, {2, 4}, {2, 12}, {2, 17}, {2, 32}};
        for (int[] st : stages) {
            int to = st[0], t = st[1];
            String shot = "boss2_void_sovereign_phase" + (to + 1) + "_t" + t;
            step(30, shot + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
                sovereignStage(p);
                cmd(p, sovereignSummon(to - 1, VS_Z, true));
                sovereignCard(p);
                cmd(p, "gamemode spectator"); // the stage change's shockwave pushes every other player back
            });
            step(t + FROZEN_MARGIN, shot, 0, 0, CameraType.FIRST_PERSON, p -> {
                var boss = sovereign(p);
                if (boss == null) return;
                sovereignToStage(boss, to);
                cmd(p, "tick freeze");
                cmd(p, "tick step " + (1 + boss.sceneTickOf(com.celestialascent.boss.BossScene.TRANSITION, t)));
            });
        }
        for (int to : new int[]{1, 2}) {
            String shot = "boss2_void_sovereign_stage" + (to + 1);
            step(30, shot + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
                sovereignStage(p);
                cmd(p, sovereignSummon(to - 1, VS_Z, true));
                sovereignCard(p);
                cmd(p, "gamemode spectator");
            });
            step(24, shot, 0, 0, CameraType.FIRST_PERSON, p -> {
                var boss = sovereign(p);
                if (boss != null) sovereignToStage(boss, to);
            });
        }
        STEPS.add(new Step(5, p -> {
            cmd(p, "tick unfreeze");
            cmd(p, "gamemode creative");
        }, null, 0, 0, CameraType.FIRST_PERSON));
        for (int t : new int[]{4, 12, 26, 42}) {
            String shot = "boss2_void_sovereign_stagger" + (t == 12 ? "" : "_t" + t);
            step(30, shot + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
                sovereignStage(p);
                cmd(p, sovereignSummon(0, VS_Z, true));
                sovereignFront(p);
            });
            step(t + FROZEN_MARGIN, shot, 0, 0, CameraType.FIRST_PERSON, p -> {
                sovereignEye(p); // from in front of it, however its idle turned it
                int lag = 0;
                for (CelestialBoss b : p.serverLevel().getEntitiesOfClass(CelestialBoss.class, p.getBoundingBox().inflate(32))) {
                    b.hurt(b.damageSources().indirectMagic(p, p), (float) (0.07 * b.effectiveMaxHealth())); // past its armor
                    b.addPoise(CelestialBoss.POISE_SHARE);
                    lag = b.clipLag();
                }
                cmd(p, "tick freeze");
                cmd(p, "tick step " + (t + 1 + lag));
            });
        }
        sovereignDeathShots("");
        STEPS.add(new Step(5, p -> {
            if (scenesBefore == null) scenesBefore = com.celestialascent.core.ModConfig.CINEMATIC_SCENES.get();
            com.celestialascent.core.ModConfig.CINEMATIC_SCENES.set(false);
        }, null, 0, 0, CameraType.FIRST_PERSON));
        sovereignDeathShots("_plain");
        STEPS.add(new Step(5, p -> {
            cmd(p, "tick unfreeze");
            if (scenesBefore != null) com.celestialascent.core.ModConfig.CINEMATIC_SCENES.set(scenesBefore);
            scenesBefore = null;
        }, null, 0, 0, CameraType.FIRST_PERSON));
    }

    /**
     * The death at clip ticks 56, 92 and 110 on the DEATH tick that shows each ({@code suffix} "_plain": scenes off), from
     * the card camera, and two of its beats from in front of it ({@code _halo}: the halo shattering, the cinematic one only;
     * {@code _collapse}: the star's implosion, in both modes, its flash on its chest; {@link #sovereignDeathEye}, so the
     * DEFEATED card lies under its feet).
     */
    private static void sovereignDeathShots(String suffix) {
        String[] deaths = {"death_1", "death_2", "death_3", "death_halo", "death_collapse"};
        int[] at = {56, 92, 110, com.celestialascent.abyss.VoidSovereign.DEATH_HALO + 2, com.celestialascent.abyss.VoidSovereign.DEATH_COLLAPSE};
        for (int k = 0; k < 5; k++) {
            if (!suffix.isEmpty() && k == 3) continue; // the halo: the cinematic one only
            int t = at[k];
            boolean close = k >= 3;
            String shot = "boss2_void_sovereign_" + deaths[k] + suffix;
            step(30, shot + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
                sovereignStage(p);
                cmd(p, sovereignSummon(0, VS_Z, true));
                if (close) sovereignFront(p);
                else sovereignCard(p); // the death has its card too
            });
            step(t + FROZEN_MARGIN, shot, 0, 0, CameraType.FIRST_PERSON, p -> {
                var boss = sovereign(p);
                if (boss != null) {
                    if (close) sovereignDeathEye(p);
                    else boss.faceTowards(p.position()); // its idle may have turned it: it dies facing the card camera
                }
                cmd(p, "kill @e[type=celestialascent:void_sovereign]");
                cmd(p, "tick freeze");
                if (boss != null) cmd(p, "tick step " + boss.sceneTickOf(com.celestialascent.boss.BossScene.DEATH, t));
            });
        }
        // the implosion's flash mid-life (its 3rd and 5th scene ticks: grown to full size, the trunk arching under it),
        // from in front, in this mode: the sphere round its chest
        for (int f : new int[]{3, 5}) {
            String shot = "boss2_void_sovereign_death_flash_t" + f + suffix;
            step(30, shot + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
                sovereignStage(p);
                cmd(p, sovereignSummon(0, VS_Z, true));
                sovereignFront(p);
            });
            step(com.celestialascent.abyss.VoidSovereign.DEATH_COLLAPSE + f + FROZEN_MARGIN, shot, 0, 0, CameraType.FIRST_PERSON, p -> {
                var boss = sovereign(p);
                if (boss != null) sovereignDeathEye(p);
                cmd(p, "kill @e[type=celestialascent:void_sovereign]");
                cmd(p, "tick freeze");
                if (boss != null) cmd(p, "tick step " + (boss.sceneTickOf(com.celestialascent.boss.BossScene.DEATH,
                        com.celestialascent.abyss.VoidSovereign.DEATH_COLLAPSE) + f));
            });
        }
    }

    /**
     * Brings the Sovereign into stage {@code to} (1: the second, 2: the third) by its share of health, whatever its
     * maximum is scaled to here (an absolute health would miss a scaled one).
     */
    private static void sovereignToStage(CelestialBoss boss, int to) {
        boss.setHealth(boss.getMaxHealth() * (to == 1 ? 0.6f : 0.28f));
    }

    /**
     * The blends where a pop would show, frame by frame, at one angle (it faces the camera throughout): an attack forced
     * from the stage-2 idle (it starts and ends on the base pose), 0 to 4 ticks (the attack's 4-tick blend); its end back
     * into the idle ("main" blends 0: the clip must end on the idle's first frame), collapse's (a quiet one: its circles
     * and cracks lie under the target behind the camera; abyssal_rend's and void_cleave's cones of void still filled the
     * view at their ends); and "main"'s cuts out of the stage-3 idle at the middle of its loop (where the old
     * idle crouched deepest): into the stagger (its clip comes on screen {@link CelestialBoss#clipLag} ticks after the
     * stagger began: 1 for the Sovereign), into the death (which always starts from stage 3), and into the walk
     * (walk_p3's first frame: the feet together). abyssal_rend for the start, from the stage-2 idle: a move that neither
     * draws its target in (void_chains yanked the stand in front of the camera) nor casts a beam across the view.
     */
    private static void sovereignBlendShots() {
        sovereignSequence("boss2_void_sovereign_blend_start", 1, p -> sovereignForce(p, "abyssal_rend"), 0, new int[]{1, 2, 3, 4, 6});
        sovereignSequence("boss2_void_sovereign_blend_end", 1, p -> sovereignForce(p, "collapse"), 36, new int[]{38, 39, 40, 41, 43});
        sovereignSequence("boss2_void_sovereign_blend_stagger", 2, p -> {
            CelestialBoss b = sovereign(p);
            if (b == null) return;
            for (com.celestialascent.boss.BossAttack a : b.moveset()) b.setCooldown(a, 10_000);
            b.setNoAi(false); // the stagger comes on its next AI tick
            b.hurt(b.damageSources().indirectMagic(p, p), (float) (0.07 * b.effectiveMaxHealth())); // past its armor
            b.addPoise(CelestialBoss.POISE_SHARE);
        }, 0, new int[]{1, 2, 3, 4, 6}, true, SEEK_STAGGER, false, Showcase::sovereignFront);
        sovereignSequence("boss2_void_sovereign_blend_death", 2, p -> {
            CelestialBoss b = sovereign(p);
            if (b != null) b.hurt(b.damageSources().genericKill(), Float.MAX_VALUE);
        }, 0, new int[]{1, 2, 3, 4, 6}, false, SEEK_DEATH, false, Showcase::sovereignFrontLow);
        sovereignSequence("boss2_void_sovereign_blend_walk", 2, p -> {
            CelestialBoss b = sovereign(p);
            if (b == null) return;
            Vec3 toCam = sovereignFrontDir();
            Vec3 to = b.position().add(new Vec3(-toCam.z, 0, toCam.x).scale(12)); // across the view
            b.getNavigation().moveTo(to.x, to.y, to.z, 1.0);
        }, 0, new int[]{1, 2, 3, 4, 5, 6, 8}, false, SEEK_WALK, true, Showcase::sovereignFront);
        // A stagger and its stage change cutting into abyssal_rend 16 ticks in (its claws raised high over its head), from
        // the stage-2 stance: it faces the camera, its target behind the camera.
        Consumer<ServerPlayer> setup = p -> {
            sovereignStage(p);
            Vec3 toCam = sovereignFrontDir();
            float yaw = (float) Math.toDegrees(Math.atan2(-toCam.x, toCam.z));
            cmd(p, "summon celestialascent:void_sovereign " + VS_X + " " + VS_Y + " " + VS_Z + " {Rotation:[" + yaw
                    + "f,0f],PersistenceRequired:1b,IntroDone:1b,Phase:1,NoAI:1b,attributes:[{id:\"minecraft:generic.movement_speed\",base:0.0d}]}");
            Vec3 stand = new Vec3(VS_X, VS_Y, VS_Z).add(toCam.scale(14));
            cmd(p, "summon armor_stand " + stand.x + " 200 " + stand.z + " {Rotation:[0f,0f]}");
            sovereignFront(p);
        };
        cutSequence("boss2_void_sovereign_blend_stagger_attack", setup, p -> sovereignForce(p, "abyssal_rend"), 16, Showcase::staggerHit, false,
                new int[]{1, 2, 3, 4, 6, 8});
        cutSequence("boss2_void_sovereign_blend_scene_attack", setup, p -> sovereignForce(p, "abyssal_rend"), 16, Showcase::nextStage, true,
                new int[]{1, 2, 3, 4, 6, 8});
    }

    /**
     * Where the cuts out of the stage-3 idle start, in ticks of its 48-tick loop: the idle's frame as the hit, the kill
     * or the walk begins, so that the last idle frame before the cut is about its middle (24): the stagger shows a tick
     * after the AI's next tick, the death a tick after the kill, the walk once the client sees it moving.
     */
    private static final double SEEK_STAGGER = 22, SEEK_DEATH = 23, SEEK_WALK = 21;
    /** At most this many single ticks to reach a frame of a loop (the longest idle loop is 80 ticks). */
    private static final int SEEK_PROBES = 82;

    /** Set by a blend_stagger hit: the probe steps after it step the game a tick at a time until the stagger begins. */
    private static boolean sovereignAwaitStagger;
    /** Set by a seeking step: the probe steps after it step the game a tick at a time until "main" shows the frame. */
    private static boolean sovereignSeeking;
    /** Set by a sequence's setup, so its unnamed log steps log only while it runs. */
    private static boolean sovereignLogging;

    /** What "main" shows on the client's copy of the Sovereign: its clip, the frame (ticks into its loop), the clip's length. */
    private record MainFrame(String clip, double frame, double length) {}

    /**
     * What "main" shows now on the client's copy of the Sovereign near the camera (the frame: GeckoLib's animation time
     * less the controller's start, its protected tickOffset read by reflection, the showcase only), or null before it
     * plays.
     */
    private static MainFrame sovereignMain() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return null;
        for (var e : mc.level.entitiesForRendering()) {
            if (!(e instanceof com.celestialascent.abyss.VoidSovereign b) || b.distanceTo(mc.player) > 48) continue;
            var manager = b.getAnimatableInstanceCache().getManagerForId(b.getId());
            if (manager.isFirstTick()) return null;
            var main = manager.getAnimationControllers().get("main");
            if (main == null || main.getCurrentAnimation() == null) return null;
            try {
                java.lang.reflect.Field f = software.bernie.geckolib.animation.AnimationController.class.getDeclaredField("tickOffset");
                f.setAccessible(true);
                var clip = main.getCurrentAnimation().animation();
                return new MainFrame(clip.name(), manager.getLastUpdateTime() - f.getDouble(main), clip.length());
            } catch (ReflectiveOperationException ex) {
                return null;
            }
        }
        return null;
    }

    /**
     * Steps that step the frozen game a tick at a time (at most {@link #SEEK_PROBES}) until "main" on the client shows
     * {@code frame} of its loop (within half a tick); armed by {@link #sovereignSeeking}, so where its named step is left
     * out of a run (-PshowcaseOnly) they do nothing.
     */
    private static void sovereignSeek(String name, double frame) {
        int[] stepped = {0};
        for (int i = 0; i < SEEK_PROBES; i++) {
            STEPS.add(new Step(3, p -> {
                if (!sovereignSeeking) return;
                MainFrame m = sovereignMain();
                if (m != null && m.frame() >= frame - 0.5 && m.frame() < frame + 0.5) {
                    sovereignSeeking = false;
                    com.mojang.logging.LogUtils.getLogger().info("[showcase] {}: main on {} at {} of {} after {} ticks", name, m.clip(),
                            String.format("%.2f", m.frame()), m.length(), stepped[0]);
                    stepped[0] = 0;
                    return;
                }
                cmd(p, "tick step 1");
                stepped[0]++;
            }, null, 0, 0, CameraType.FIRST_PERSON));
        }
        STEPS.add(new Step(1, p -> {
            if (!sovereignSeeking) return;
            sovereignSeeking = false;
            stepped[0] = 0;
            com.mojang.logging.LogUtils.getLogger().error("[showcase] {}: main never showed frame {}", name, frame);
        }, null, 0, 0, CameraType.FIRST_PERSON));
    }

    /** Logs what "main" showed on the client at the shot just taken (an unnamed step: it logs only while its sequence runs). */
    private static void sovereignLogShot(String shot) {
        STEPS.add(new Step(1, p -> {
            MainFrame m = sovereignLogging ? sovereignMain() : null;
            if (m != null) {
                com.mojang.logging.LogUtils.getLogger().info("[showcase] {}: main on {} at {}", shot, m.clip(), String.format("%.2f", m.frame()));
            }
        }, null, 0, 0, CameraType.FIRST_PERSON));
    }

    /**
     * One Sovereign frozen idle ({@code <name>_t0}), then {@code start} and a shot at each of {@code frames} (as
     * colossusSequence, from {@link #sovereignFront}): it waits without AI, facing the camera, its target right behind
     * the camera, until {@code start} forces the attack or hits it; it cannot walk (no speed).
     */
    private static void sovereignSequence(String name, int phase, Consumer<ServerPlayer> start, int skip, int[] frames) {
        sovereignSequence(name, phase, start, skip, frames, false, Double.NaN, false, Showcase::sovereignFront);
    }

    /**
     * {@link #sovereignSequence(String, int, Consumer, int, int[])}, and: with {@code awaitStagger} the frames count from
     * the tick its stagger began; with {@code seek} a number the frozen game is first stepped until "main" shows that frame
     * of the idle's loop ({@link #sovereignSeek}), then {@code _t0} is shot and {@code start} comes; a {@code walker} keeps
     * its AI and its speed and has no target (it walks where {@code start} sends it); {@code camera} sets the camera. What
     * "main" shows on the client at each shot is logged.
     */
    private static void sovereignSequence(String name, int phase, Consumer<ServerPlayer> start, int skip, int[] frames,
                                          boolean awaitStagger, double seek, boolean walker, Consumer<ServerPlayer> camera) {
        step(40, name + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
            sovereignStage(p);
            Vec3 toCam = sovereignFrontDir();
            float yaw = (float) Math.toDegrees(Math.atan2(-toCam.x, toCam.z));
            cmd(p, "summon celestialascent:void_sovereign " + VS_X + " " + VS_Y + " " + VS_Z + " {Rotation:[" + yaw
                    + "f,0f],PersistenceRequired:1b,IntroDone:1b,Phase:" + phase
                    + (walker ? "" : ",NoAI:1b,attributes:[{id:\"minecraft:generic.movement_speed\",base:0.0d}]") + "}");
            if (!walker) {
                Vec3 stand = new Vec3(VS_X, VS_Y, VS_Z).add(toCam.scale(14)); // behind the camera, out of the view
                cmd(p, "summon armor_stand " + stand.x + " 200 " + stand.z + " {Rotation:[0f,0f]}");
            }
            camera.accept(p);
            sovereignLogging = true;
        });
        if (Double.isNaN(seek)) {
            step(10, skip > 0 ? name + "_hold" : name + "_t0", 0, 0, CameraType.FIRST_PERSON, p -> cmd(p, "tick freeze"));
        } else {
            step(10, name + "_freeze", 0, 0, CameraType.FIRST_PERSON, p -> {
                cmd(p, "tick freeze");
                sovereignSeeking = true;
            });
            sovereignSeek(name, seek);
            step(6, name + "_t0", 0, 0, CameraType.FIRST_PERSON, p -> {});
        }
        sovereignLogShot(name + (skip > 0 && Double.isNaN(seek) ? "_hold" : "_t0"));
        if (awaitStagger) {
            int[] stepped = {0};
            step(10, name + "_hit", 0, 0, CameraType.FIRST_PERSON, p -> {
                start.accept(p);
                sovereignAwaitStagger = true;
                stepped[0] = 0;
            });
            for (int i = 0; i < STAGGER_PROBES; i++) {
                STEPS.add(new Step(3, p -> {
                    if (!sovereignAwaitStagger) return;
                    CelestialBoss b = sovereign(p);
                    if (b == null || b.isStaggered()) {
                        sovereignAwaitStagger = false;
                        com.mojang.logging.LogUtils.getLogger().info("[showcase] {}: staggered {} ticks after the hit", name, stepped[0]);
                    } else {
                        cmd(p, "tick step 1");
                        stepped[0]++;
                    }
                }, null, 0, 0, CameraType.FIRST_PERSON));
            }
        }
        int[] at = {0};
        for (int k : frames) {
            int from = at[0];
            at[0] = k;
            step(10 + (from == 0 ? skip : 0), name + "_t" + k, 0, 0, CameraType.FIRST_PERSON, p -> {
                if (from == 0 && !awaitStagger) start.accept(p);
                if (from == 0 && sovereignAwaitStagger) {
                    sovereignAwaitStagger = false;
                    com.mojang.logging.LogUtils.getLogger().error("[showcase] {}: no stagger after {} ticks", name, STAGGER_PROBES);
                }
                cmd(p, "tick step " + (k - from));
            });
            sovereignLogShot(name + "_t" + k);
        }
        STEPS.add(new Step(5, p -> {
            cmd(p, "tick unfreeze");
            sovereignLogging = false;
        }, null, 0, 0, CameraType.FIRST_PERSON));
    }

    /**
     * The base loops: the three stand loops side by side (stage 1, 2, 3 from left to right), each stage's alone at its
     * breath's deepest (frozen on that frame of its loop: 40 of 80, 16 of 64, 12 of 48), each stage's walk across the
     * view; void_snare from the side (anti-air: the chain hauling the flier down).
     */
    private static void sovereignLoopShots() {
        step(50, "boss2_void_sovereign_idles", 0, 0, CameraType.FIRST_PERSON, p -> {
            sovereignStage(p);
            for (int k = 0; k < 3; k++) {
                cmd(p, "summon celestialascent:void_sovereign " + ((1 - k) * 6) + " 200 12 {NoAI:1b,Rotation:[180f,0f],PersistenceRequired:1b,IntroDone:1b,Phase:" + k + "}");
            }
            look(p, 0, 200, -2.5, 0, 203.2, 12);
        });
        int[] deepest = {40, 16, 12};
        for (int k = 0; k < 3; k++) {
            int phase = k;
            String shot = "boss2_void_sovereign_idle_p" + (k + 1);
            step(40, shot + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
                sovereignStage(p);
                cmd(p, sovereignSummon(phase, VS_Z, false));
                sovereignFront(p);
            });
            step(4, shot + "_freeze", 0, 0, CameraType.FIRST_PERSON, p -> {
                cmd(p, "tick freeze");
                sovereignSeeking = true;
            });
            sovereignSeek(shot, deepest[k]);
            step(6, shot, 0, 0, CameraType.FIRST_PERSON, p -> {});
            STEPS.add(new Step(2, p -> cmd(p, "tick unfreeze"), null, 0, 0, CameraType.FIRST_PERSON));
        }
        for (int k = 0; k < 3; k++) {
            int phase = k;
            String shot = "boss2_void_sovereign_walk_p" + (k + 1);
            step(10, shot + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
                sovereignStage(p);
                cmd(p, "summon celestialascent:void_sovereign -12 200 12 {Rotation:[-90f,0f],PersistenceRequired:1b,IntroDone:1b,Phase:" + phase + "}");
                look(p, -1.0, 200, 3.0, -7.0, 202.6, 12); // it walks east, toward the camera
            });
            step(36, shot, 0, 0, CameraType.FIRST_PERSON, p -> {
                for (CelestialBoss b : p.serverLevel().getEntitiesOfClass(CelestialBoss.class, p.getBoundingBox().inflate(48))) {
                    b.getNavigation().moveTo(18, 200, 12, 1.0);
                }
            });
            step(8, shot + "_2", 0, 0, CameraType.FIRST_PERSON, p -> {});
        }
        step(40, "boss2_void_sovereign_antiair_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
            sovereignStage(p);
            cmd(p, sovereignSummon(0, VS_Z, true));
            cmd(p, "summon armor_stand 0 208 4 {NoGravity:1b,ShowArms:1b,Rotation:[180f,0f],"
                    + "ArmorItems:[{id:\"minecraft:iron_boots\",count:1},{id:\"minecraft:iron_leggings\",count:1},"
                    + "{id:\"minecraft:elytra\",count:1},{id:\"minecraft:iron_helmet\",count:1}]}");
            look(p, -14, 203, 8, 0, 205, 8);
        });
        step(30, "boss2_void_sovereign_antiair", 0, 0, CameraType.FIRST_PERSON, p -> {
            CelestialBoss boss = sovereignForce(p, "void_snare");
            if (boss == null) return;
            cmd(p, "tick freeze");
            cmd(p, "tick step " + (boss.attack("void_snare").impactTick() + 1 + 2));
        });
        STEPS.add(new Step(5, p -> cmd(p, "tick unfreeze"), null, 0, 0, CameraType.FIRST_PERSON));
    }

    // ------------------------------------------------------------------ trade cities

    /** Core centre and ground height of the city found by the last {@link #findCity} step. */
    private static BlockPos cityAt;
    /** How the jigsaw turned the core: camera offsets are given for an unturned core and turned with it. */
    private static net.minecraft.world.level.block.Rotation cityRot = net.minecraft.world.level.block.Rotation.NONE;

    /**
     * Finds the nearest trade city of one biome style in fresh land far from spawn (so it is generated by the
     * current code), then photographs it from above, from the south-east, at the north gate and on the plaza.
     */
    private static void cityTour() {
        Object[][] tour = {{"trade_city", 56000, 56000}, {"trade_city_desert", -72000, 72000}, {"trade_city_savanna", 56000, -56000},
                {"trade_city_taiga", -56000, -56000}, {"trade_city_snowy", 0, -70000}};
        for (Object[] c : tour) {
            String id = (String) c[0];
            String v = id.equals("trade_city") ? "plains" : id.substring("trade_city_".length());
            // Named (not null) so -PshowcaseOnly can pick one city; its shot is the first look from above.
            STEPS.add(new Step(1400, p -> findCity(p, id, (Integer) c[1], (Integer) c[2]), "city_" + v + "_find", 0, 90, CameraType.FIRST_PERSON));
            step(400, "city_" + v + "_top", 0, 90, CameraType.FIRST_PERSON, p -> cityTp(p, 0, 130, 0, 0, 90));
            step(250, "city_" + v + "_aerial", 135, 30, CameraType.FIRST_PERSON, p -> cityTp(p, 62, 48, 62, 135, 30));
            step(200, "city_" + v + "_road", 180, 25, CameraType.FIRST_PERSON, p -> cityTp(p, 0, 30, 85, 180, 25));
            step(150, "city_" + v + "_gate", 0, 4, CameraType.FIRST_PERSON, p -> cityTp(p, 0, 4, -48, 0, 4));
            step(150, "city_" + v + "_plaza", 0, -6, CameraType.FIRST_PERSON, p -> cityTp(p, 0, 2, -15, 0, -6));
            step(120, "city_" + v + "_market", -90, 6, CameraType.FIRST_PERSON, p -> cityTp(p, 5, 2, 17, -90, 6));
        }
    }

    private static void findCity(ServerPlayer p, String id, int ox, int oz) {
        cmd(p, "effect clear @s");
        cmd(p, "time set 6000");
        cityAt = null;
        var level = p.server.overworld();
        var reg = level.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.STRUCTURE);
        var holder = reg.getHolder(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.STRUCTURE,
                net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, id)));
        if (holder.isEmpty()) return;
        var found = level.getChunkSource().getGenerator().findNearestMapStructure(level, net.minecraft.core.HolderSet.direct(holder.get()),
                new BlockPos(ox, 100, oz), 160, false);
        if (found == null) {
            com.mojang.logging.LogUtils.getLogger().warn("[showcase] no {} near {} {}", id, ox, oz);
            return;
        }
        BlockPos at = found.getFirst();
        var start = level.getChunk(at.getX() >> 4, at.getZ() >> 4, net.minecraft.world.level.chunk.status.ChunkStatus.STRUCTURE_STARTS)
                .getStartForStructure(holder.get().value());
        if (start == null || start.getPieces().isEmpty()) return;
        var corePiece = start.getPieces().get(0);
        var core = corePiece.getBoundingBox();
        cityRot = corePiece instanceof net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece pe ? pe.getRotation()
                : net.minecraft.world.level.block.Rotation.NONE;
        cityAt = new BlockPos(core.getCenter().getX(), core.minY() + 5, core.getCenter().getZ());
        com.mojang.logging.LogUtils.getLogger().info("[showcase] {} core {} whole {} pieces {}", id, core, start.getBoundingBox(), start.getPieces().size());
        cityTp(p, 0, 95, 0, 0, 90);
    }

    private static void cityTp(ServerPlayer p, int dx, int dy, int dz, float yaw, float pitch) {
        if (cityAt == null) return;
        for (int i = 0; i < cityRot.ordinal(); i++) { // each clockwise quarter turn: (x, z) -> (-z, x), view turns with it
            int t = dx;
            dx = -dz;
            dz = t;
            yaw += 90;
        }
        cmd(p, "execute in minecraft:overworld run tp @s " + (cityAt.getX() + dx + 0.5) + " " + (cityAt.getY() + dy) + " "
                + (cityAt.getZ() + dz + 0.5) + " " + yaw + " " + pitch);
    }

    /** Runs on the client thread. */
    static void client(Runnable r) {
        Minecraft.getInstance().execute(r);
    }

    /** JEI recipe pages, opened like pressing R or U, plus the + button on a station. Only called with JEI loaded. */
    private static void jeiSteps() {
        STEPS.add(new Step(40, p -> client(() -> com.celestialascent.compat.jei.JeiShowcase.showStationRecipes(com.celestialascent.titans.Titans.FORGE,
                new net.minecraft.world.item.ItemStack(com.celestialascent.titans.Titans.HELMET.get()))), "jei_titan_forge", 0, 30, CameraType.FIRST_PERSON));
        // R on a drop shows its boss (the frost core like a player would press it, the others on the summoning tab)
        STEPS.add(new Step(40, p -> client(() -> com.celestialascent.compat.jei.JeiShowcase.showRecipes(new net.minecraft.world.item.ItemStack(
                com.celestialascent.titans.Titans.CORES.get(com.celestialascent.titans.Element.FROST).get()))), "jei_summon_frost", 0, 30, CameraType.FIRST_PERSON));
        STEPS.add(new Step(40, p -> client(() -> com.celestialascent.compat.jei.JeiShowcase.showSummonsOf(new net.minecraft.world.item.ItemStack(
                com.celestialascent.stars.Stars.STARDUST.get()))), "jei_summon_stardust", 0, 30, CameraType.FIRST_PERSON));
        // Every boss, two per page (ladder order: four titans, dragon, sentinel, colossus, seraph, leviathan, herald, sovereign)
        for (int i = 0; i < 11; i += 2) {
            int first = i;
            STEPS.add(new Step(40, p -> client(() -> com.celestialascent.compat.jei.JeiShowcase.showSummons(first, first + 1)),
                    "jei_summon_" + (i / 2 + 1), 0, 30, CameraType.FIRST_PERSON));
        }
        // The Frost Titan's page in German, its longest: five lines of where to go, its minions and its exhaustion. The
        // setup switches language (JEI reloads with the resources), the shot opens the page, the step after switches back.
        STEPS.add(new Step(20, p -> client(() -> {
            Minecraft mc = Minecraft.getInstance();
            mc.setScreen(null);
            if (!"de_de".equals(mc.options.languageCode)) {
                if (languageBefore == null) languageBefore = mc.options.languageCode;
                language("de_de");
            }
        }), "jei_summon_1_de_setup", 0, 30, CameraType.FIRST_PERSON));
        STEPS.add(new Step(40, p -> client(() -> com.celestialascent.compat.jei.JeiShowcase.showSummons(0, 1)),
                "jei_summon_1_de", 0, 30, CameraType.FIRST_PERSON));
        STEPS.add(new Step(10, p -> client(() -> {
            if (languageBefore != null) language(languageBefore);
            languageBefore = null;
        }), null, 0, 0, CameraType.FIRST_PERSON));
        STEPS.add(new Step(40, p -> client(() -> com.celestialascent.compat.jei.JeiShowcase.showUses(new net.minecraft.world.item.ItemStack(
                com.celestialascent.titans.Titans.CORES.get(com.celestialascent.titans.Element.STORM).get()))), "jei_uses_storm_core", 0, 30, CameraType.FIRST_PERSON));
        STEPS.add(new Step(40, p -> client(() -> com.celestialascent.compat.jei.JeiShowcase.showStation(com.celestialascent.stars.Stars.SKY_ALTAR_TYPE)),
                "jei_sky_altar", 0, 30, CameraType.FIRST_PERSON));
        // An upgrade and an evolution (night sky and resonance in the footer)
        STEPS.add(new Step(40, p -> client(() -> com.celestialascent.compat.jei.JeiShowcase.showStationRecipes(com.celestialascent.stars.Stars.SKY_ALTAR_TYPE,
                new net.minecraft.world.item.ItemStack(com.celestialascent.stars.Stars.CHESTPLATE.get()))), "jei_sky_altar_evolution", 0, 30, CameraType.FIRST_PERSON));
        STEPS.add(new Step(40, p -> client(() -> com.celestialascent.compat.jei.JeiShowcase.showStation(com.celestialascent.abyss.Abyss.ASCENSION)),
                "jei_ascension_altar", 0, 30, CameraType.FIRST_PERSON));
        STEPS.add(new Step(40, p -> client(() -> com.celestialascent.compat.jei.JeiShowcase.showTrades("titansmith")),
                "jei_trades_titansmith", 0, 30, CameraType.FIRST_PERSON));
        STEPS.add(new Step(40, p -> client(() -> com.celestialascent.compat.jei.JeiShowcase.showInfo(new net.minecraft.world.item.ItemStack(
                com.celestialascent.economy.Economy.coin(com.celestialascent.economy.CoinTier.GOLD)))), "jei_info_coin", 0, 30, CameraType.FIRST_PERSON));
        STEPS.add(new Step(40, p -> client(() -> com.celestialascent.compat.jei.JeiShowcase.showRecipes(new net.minecraft.world.item.ItemStack(
                com.celestialascent.economy.Economy.CELESTIAL_CRYSTAL.get()))), "jei_crystal", 0, 30, CameraType.FIRST_PERSON));
        // B2a: the Ascension Tiers tab for the Frost Titan's splitter (tier II first, its boss on every boss slot) and for its
        // tier V trophy (that page alone), the seal's, the splitter's and a trophy's info pages, and tiers IV and V (the
        // longest) in German. Info pages are not shot in German: JEI words them once, at its start, before a language switch.
        net.minecraft.resources.ResourceLocation frost = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "frost_titan");
        STEPS.add(new Step(40, p -> client(() -> com.celestialascent.compat.jei.JeiShowcase.showAscensionOf(
                com.celestialascent.boss.ascension.AscensionItems.splitter(frost, 1))), "jei_b2a_splitter", 0, 30, CameraType.FIRST_PERSON));
        STEPS.add(new Step(40, p -> client(() -> com.celestialascent.compat.jei.JeiShowcase.showAscensionOf(com.celestialascent.boss.ascension.AscensionItems.trophy(
                frost, com.celestialascent.boss.ascension.AscensionTier.V))), "jei_b2a_trophy", 0, 30, CameraType.FIRST_PERSON));
        STEPS.add(new Step(40, p -> client(() -> com.celestialascent.compat.jei.JeiShowcase.showInfo(new net.minecraft.world.item.ItemStack(
                com.celestialascent.boss.ascension.AscensionItems.SEAL.get()))), "jei_b2a_info_seal", 0, 30, CameraType.FIRST_PERSON));
        STEPS.add(new Step(40, p -> client(() -> com.celestialascent.compat.jei.JeiShowcase.showInfo(
                com.celestialascent.boss.ascension.AscensionItems.splitter(frost, 1))), "jei_b2a_info_splitter", 0, 30, CameraType.FIRST_PERSON));
        STEPS.add(new Step(40, p -> client(() -> com.celestialascent.compat.jei.JeiShowcase.showInfo(com.celestialascent.boss.ascension.AscensionItems.trophy(
                frost, com.celestialascent.boss.ascension.AscensionTier.IV))), "jei_b2a_info_trophy", 0, 30, CameraType.FIRST_PERSON));
        // B3a: the First Ascendant's summon page (the Ascension Altar and a Zenith Sigil, the Ascension Altar among the catalysts
        // on the left), the same page a second later (its Minions line on the next of his nine echo kinds), and the Zenith
        // Sigil's info page.
        STEPS.add(new Step(20, p -> client(() -> com.celestialascent.compat.jei.JeiShowcase.showSummonsOf(new net.minecraft.world.item.ItemStack(
                com.celestialascent.ascendant.Ascendant.SPARK_OF_THE_FIRST.get()))), "jei_b3a_summon_open", 0, 30, CameraType.FIRST_PERSON));
        // The mouse off the page once it is open (opening a screen centres the mouse, over his figure): no tooltip over his drops.
        STEPS.add(new Step(20, p -> client(() -> b2bMouse(0, 0)), "jei_b3a_summon", 0, 30, CameraType.FIRST_PERSON));
        STEPS.add(new Step(25, p -> {}, "jei_b3a_summon_next", 0, 30, CameraType.FIRST_PERSON));
        STEPS.add(new Step(40, p -> client(() -> com.celestialascent.compat.jei.JeiShowcase.showInfo(new net.minecraft.world.item.ItemStack(
                com.celestialascent.ascendant.Ascendant.ZENITH_SIGIL.get()))), "jei_b3a_info_sigil", 0, 30, CameraType.FIRST_PERSON));
        // Its last two paragraphs: the page's text box scrolled down, as the mouse wheel over it does.
        STEPS.add(new Step(20, p -> client(() -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.screen == null) return;
            double x = mc.getWindow().getGuiScaledWidth() / 2.0, y = mc.getWindow().getGuiScaledHeight() * 0.6;
            b2bMouse(x, y);
            mc.screen.mouseScrolled(x, y, 0, -100); // to its end
        }), "jei_b3a_info_sigil_more", 0, 30, CameraType.FIRST_PERSON));
        STEPS.add(new Step(20, p -> client(() -> {
            Minecraft mc = Minecraft.getInstance();
            mc.setScreen(null);
            if (!"de_de".equals(mc.options.languageCode)) {
                if (languageBefore == null) languageBefore = mc.options.languageCode;
                language("de_de");
            }
        }), "jei_b2a_de_setup", 0, 30, CameraType.FIRST_PERSON));
        STEPS.add(new Step(40, p -> client(() -> com.celestialascent.compat.jei.JeiShowcase.showAscension(4, 5)), "jei_b2a_tiers_de", 0, 30, CameraType.FIRST_PERSON));
        STEPS.add(new Step(10, p -> client(() -> {
            if (languageBefore != null) language(languageBefore);
            languageBefore = null;
        }), null, 0, 0, CameraType.FIRST_PERSON));
        STEPS.add(new Step(10, p -> client(() -> Minecraft.getInstance().setScreen(null)), null, 0, 0, CameraType.FIRST_PERSON));
        // The + button: open a Titan Forge with the materials in the inventory, then let JEI move them in.
        STEPS.add(new Step(30, p -> {
            cmd(p, "clear @s");
            cmd(p, "give @s minecraft:netherite_helmet");
            cmd(p, "give @s celestialascent:frost_core 2");
            cmd(p, "give @s celestialascent:titan_shard 9");
            BlockPos at = new BlockPos(0, 200, 2);
            p.serverLevel().setBlockAndUpdate(at, com.celestialascent.titans.Titans.TITAN_FORGE.get().defaultBlockState());
            if (p.serverLevel().getBlockEntity(at) instanceof com.celestialascent.core.station.StationBlockEntity st) st.items.clearContent();
            cmd(p, "tp @s 0 200 0 0 30");
            p.serverLevel().getBlockState(at).useWithoutItem(p.serverLevel(), p, new BlockHitResult(Vec3.atCenterOf(at), Direction.NORTH, at, false));
        }, "jei_transfer_before", 0, 30, CameraType.FIRST_PERSON));
        STEPS.add(new Step(30, p -> client(() -> {
            boolean ok = com.celestialascent.compat.jei.JeiShowcase.transfer(com.celestialascent.titans.Titans.FORGE,
                    ex -> ex.base().is(net.minecraft.world.item.Items.NETHERITE_HELMET)
                            && ex.mats().getFirst().is(com.celestialascent.titans.Titans.CORES.get(com.celestialascent.titans.Element.FROST).get()));
            com.mojang.logging.LogUtils.getLogger().info("Showcase: JEI transfer into the Titan Forge {}", ok ? "succeeded" : "FAILED");
        }), "jei_transfer", 0, 30, CameraType.FIRST_PERSON));
        STEPS.add(new Step(10, p -> {
            p.closeContainer();
            cmd(p, "clear @s");
        }, null, 0, 0, CameraType.FIRST_PERSON));
    }

    /** Places one of our blocks in front of the player and opens its GUI. */
    private static void openGui(ServerPlayer p, String block) {
        p.closeContainer();
        BlockPos at = new BlockPos(0, 200, 2);
        var b = BuiltInRegistries.BLOCK.get(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, block));
        p.serverLevel().setBlockAndUpdate(at, b.defaultBlockState());
        if (p.serverLevel().getBlockEntity(at) instanceof com.celestialascent.economy.ShopStallBlockEntity be) be.setOwner(p);
        cmd(p, "tp @s 0 200 0 0 30");
        p.serverLevel().getBlockState(at).useWithoutItem(p.serverLevel(), p, new BlockHitResult(Vec3.atCenterOf(at), Direction.NORTH, at, false));
    }

    /** The language before the German Sky Altar shot, restored right after it (null when that shot was skipped). */
    private static String languageBefore;

    /** Switches the client language. The resource reload shows an overlay, and the tour waits until it is gone. */
    private static java.util.concurrent.CompletableFuture<Void> language(String code) {
        Minecraft mc = Minecraft.getInstance();
        mc.options.languageCode = code;
        mc.getLanguageManager().setSelected(code);
        return mc.reloadResourcePacks();
    }

    /** Opens the codex on the client; {@code kills} (if given) replaces the player's progress first. */
    static void codex(String shot, List<String> kills, String chapter, String anchor) {
        STEPS.add(new Step(25, p -> {
            // No closeContainer() here: its packet can arrive after the screen opens and close it again.
            if (kills != null) {
                p.setData(Progress.TYPE, new Progress(kills.stream().map(net.minecraft.resources.ResourceLocation::parse).toList()));
                Progress.sync(p);
            }
            Minecraft.getInstance().execute(() -> GuideScreen.open(chapter, anchor));
        }, shot, 0, 30, CameraType.FIRST_PERSON));
    }

    /** Spreads of the boss fights chapter shot one by one ({@code suffix} "_de" for the German run). */
    private static final int BOSS_FIGHT_SPREADS = 7;

    private static void bossFightSpreads(String suffix) {
        for (int i = 0; i < BOSS_FIGHT_SPREADS; i++) {
            int spread = i;
            Runnable open = () -> GuideScreen.openSpread("boss_fights", spread);
            String shot = "codex_boss_fights" + suffix + "_" + (i + 1);
            if (suffix.equals("_de")) germanCodex(shot, open);
            else STEPS.add(new Step(25, p -> client(open), shot, 0, 30, CameraType.FIRST_PERSON));
        }
    }

    /**
     * A codex shot in German: the client switches language first if it is not German yet (the resource reload pauses the
     * tour), so each such shot also works on its own with -PshowcaseOnly; the codex opens once the reload is done, with
     * the German text laid out. The step after the German shots switches back.
     */
    private static void germanCodex(String shot, Runnable open) {
        STEPS.add(new Step(25, p -> client(() -> inGerman(open)), shot, 0, 30, CameraType.FIRST_PERSON));
    }

    /**
     * On the client thread: runs {@code open} in German, at once if the client is German already, else once the language
     * switch's resource reload is done (the tour waits for it); the language before is kept for the step that switches back.
     */
    static void inGerman(Runnable open) {
        Minecraft mc = Minecraft.getInstance();
        if ("de_de".equals(mc.options.languageCode)) {
            open.run();
            return;
        }
        if (languageBefore == null) languageBefore = mc.options.languageCode;
        language("de_de").thenRun(() -> mc.execute(open));
    }

    @SubscribeEvent
    public static void showcaseTick(ClientTickEvent.Post e) {
        if (!ENABLED) return;
        MotionCheck.tick();
        Minecraft mc = Minecraft.getInstance();
        // The dev world was made by the dedicated server, so NeoForge asks once about experimental settings.
        if (mc.screen instanceof net.minecraft.client.gui.screens.BackupConfirmScreen screen) {
            for (var child : screen.children()) {
                if (child instanceof net.minecraft.client.gui.components.Button b
                        && b.getMessage().getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents tc
                        && tc.getKey().equals("selectWorld.backupJoinSkipButton")) {
                    b.onPress();
                    return;
                }
            }
        }
        if (mc.screen instanceof net.minecraft.client.gui.screens.DeathScreen && mc.player != null) {
            mc.player.respawn();
            mc.setScreen(null);
        }
        if (mc.player == null || mc.getSingleplayerServer() == null) return;
        if (STEPS.isEmpty()) build();
        if (startDelay-- > 0) return;
        if (mc.getOverlay() != null) return; // resources reloading (a language switch): the tour waits
        if (until != null) {
            if (patience-- > 0 && !until.getAsBoolean()) return;
            until = null;
        }
        if (index >= 0 && --timer > 0) return;
        if (index >= 0) {
            Step done = STEPS.get(index);
            if (done.shot() != null && (ONLY.isEmpty() || done.shot().matches(ONLY))) {
                Screenshot.grab(mc.gameDirectory, "ca_" + done.shot() + ".png", mc.getMainRenderTarget(), msg -> {});
            }
        }
        index++;
        if (index >= STEPS.size()) {
            mc.stop();
            return;
        }
        Step s = STEPS.get(index);
        while (s.shot() != null && !ONLY.isEmpty() && !s.shot().matches(ONLY)) {
            if (++index >= STEPS.size()) {
                mc.stop();
                return;
            }
            s = STEPS.get(index);
        }
        Step step = s;
        MotionCheck.begin(step.shot());
        mc.getToasts().clear(); // advancement and recipe toasts would cover the shots
        mc.options.hideGui = step.shot() == null || !step.shot().startsWith("hud_"); // HUD shots keep the HUD
        handOnly = false;
        mc.options.chatVisibility().set(net.minecraft.world.entity.player.ChatVisiblity.HIDDEN); // no chat in screenshots
        mc.options.fov().set(step.shot() != null && step.shot().startsWith("gallery_") ? 45 : 70); // gallery: tighter framing
        mc.options.setCameraType(step.camera());
        timer = step.ticks();
        MinecraftServer server = mc.getSingleplayerServer();
        var uuid = mc.player.getUUID();
        server.execute(() -> {
            ServerPlayer p = server.getPlayerList().getPlayer(uuid);
            if (p != null) step.server().accept(p);
        });
    }

    // ------------------------------------------------------------------ the client's moves (phase 3)

    /**
     * Steps named {@code boss2_motion_*}: how a boss moves on the client, tick by tick, while the game runs (no freeze).
     * Each client tick it logs every nearby boss's move since the last tick ({@code [MotionCheck]}), and at the step's end
     * its largest one-tick move and how many ticks it moved: a slide spreads a fast move over consecutive ticks (the
     * Storm dash, about 3 blocks a tick), a blink puts it there in one tick ({@code CelestialBoss.BLINK_EVENT}).
     */
    private static final class MotionCheck {
        private static String shot;
        private static final java.util.Map<Integer, Vec3> last = new java.util.HashMap<>();
        private static final java.util.Map<Integer, double[]> stats = new java.util.HashMap<>(); // largest, moving ticks

        static void begin(String next) {
            if (shot != null) {
                stats.forEach((id, st) -> com.mojang.logging.LogUtils.getLogger().info("[MotionCheck] {} boss #{}: largest one-tick move {}, moving ticks {}",
                        shot, id, String.format(java.util.Locale.ROOT, "%.2f", st[0]), (int) st[1]));
            }
            shot = next != null && next.startsWith("boss2_motion_") && !next.endsWith("_setup") ? next : null;
            last.clear();
            stats.clear();
        }

        static void tick() {
            Minecraft mc = Minecraft.getInstance();
            if (shot == null || mc.level == null || mc.player == null) return;
            for (var e : mc.level.entitiesForRendering()) {
                if (!(e instanceof CelestialBoss b) || b.distanceTo(mc.player) > 64) continue;
                Vec3 before = last.put(b.getId(), b.position());
                if (before == null) continue;
                double d = b.position().subtract(before).horizontalDistance();
                if (d < 0.01) continue;
                double[] st = stats.computeIfAbsent(b.getId(), k -> new double[2]);
                st[0] = Math.max(st[0], d);
                st[1]++;
                com.mojang.logging.LogUtils.getLogger().info("[MotionCheck] {} boss #{} tick {}: moved {}", shot, b.getId(), b.tickCount,
                        String.format(java.util.Locale.ROOT, "%.2f", d));
            }
        }
    }

    /**
     * The blink check in a running game: the Storm Titan's dash slides (about 3 blocks a tick, spread over consecutive
     * ticks, though the server sends its position only every 3 ticks), the Void Sovereign's shadow step snaps (one tick).
     * Each shot is taken while it moves, unfrozen; {@link MotionCheck} logs the moves.
     */
    private static void motionShots() {
        step(40, "boss2_motion_storm_dash_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
            cmd(p, "tick unfreeze");
            stormStage(p, 6000);
            cmd(p, stormSummon(1, true));
            cmd(p, "summon armor_stand 0 200 " + (ST_Z - 10) + " {Rotation:[0f,0f]}");
            look(p, -14, 206, ST_Z - 5, 0, 201, ST_Z - 5);
        });
        step(11 + 3, "boss2_motion_storm_dash", 0, 0, CameraType.FIRST_PERSON, p -> stormForce(p, "storm_dash"));
        step(20, "boss2_motion_storm_dash_end", 0, 0, CameraType.FIRST_PERSON, p -> {});
        step(40, "boss2_motion_shadow_step_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
            cmd(p, "tick unfreeze");
            discardBosses(p);
            sovereignStage(p);
            cmd(p, sovereignSummon(0, VS_Z, true));
            cmd(p, "summon armor_stand 0 200 1 {Rotation:[0f,0f]}");
            look(p, -12, 207, -9, 0, 200, 3);
        });
        step(com.celestialascent.abyss.VoidSovereign.STEP_AT + 8, "boss2_motion_shadow_step", 0, 0, CameraType.FIRST_PERSON,
                p -> sovereignForce(p, "shadow_step"));
        step(20, "boss2_motion_shadow_step_end", 0, 0, CameraType.FIRST_PERSON, p -> {});
        STEPS.add(new Step(5, Showcase::discardBosses, null, 0, 0, CameraType.FIRST_PERSON));
    }

    // ------------------------------------------------------------------ B1: boss difficulty

    /** Whether the B1 shots put the camera player in survival with gear (the step after them gives creative mode back). */
    private static boolean b1Geared;

    /**
     * B1: a boss adapting to strong gear (the chat line) with the Modpack Finale star on its bar, in English and in German,
     * and the safety net's shimmer. A creative player's gear is not scored ({@code CelestialBoss.scaleToGear}), so the
     * chat shots play in survival (resistance on, the titan without AI) on a fresh stage, and the step after them gives
     * creative mode back. Every step hides the chat: the chat shots show it again, cleared first, so each shows its own
     * line. Bosses are discarded, not killed: a death scene would keep its bar up into the next shot.
     */
    private static void b1Shots() {
        for (String suffix : new String[]{"", "_de"}) {
            STEPS.add(new Step(40, p -> {
                cmd(p, "tick unfreeze");
                discardBosses(p);
                cmd(p, "kill @e[type=!minecraft:player]");
                cmd(p, "fill -24 200 -12 24 212 24 minecraft:air");
                cmd(p, "fill -24 199 -12 24 199 24 minecraft:smooth_quartz");
                cmd(p, "time set 6000");
                cmd(p, "gamemode survival");
                cmd(p, "effect give @s minecraft:resistance 60 255 true");
                b1Geared = true;
                p.getInventory().clearContent();
                p.getInventory().setItem(0, com.celestialascent.test.BenchGear.enchanted(p.serverLevel(), "celestialascent:ascendant_sword",
                        net.minecraft.world.item.enchantment.Enchantments.SHARPNESS, 5));
                p.getInventory().selected = 0;
                for (String piece : new String[]{"helmet", "chestplate", "leggings", "boots"}) {
                    net.minecraft.world.item.ItemStack s = com.celestialascent.test.BenchGear.enchanted(p.serverLevel(),
                            "celestialascent:ascendant_" + piece, net.minecraft.world.item.enchantment.Enchantments.PROTECTION, 4);
                    p.setItemSlot(p.getEquipmentSlotForItem(s), s);
                }
                cmd(p, "tp @s 0 200 -3 0 5"); // on the stage: a survival player does not hover
                client(() -> {
                    Minecraft.getInstance().gui.getChat().clearMessages(false);
                    if (suffix.equals("_de")) {
                        if (languageBefore == null) languageBefore = Minecraft.getInstance().options.languageCode;
                        language("de_de");
                    }
                });
            }, "hud_b1_setup" + suffix, 0, 5, CameraType.FIRST_PERSON));
            step(60, "hud_b1_finale_chat" + suffix, 0, 5, CameraType.FIRST_PERSON, p -> {
                cmd(p, "summon celestialascent:frost_titan 0 200 10 {Rotation:[180f,0f],PersistenceRequired:1b,IntroDone:1b,NoAI:1b}");
                for (CelestialBoss b : p.serverLevel().getEntitiesOfClass(CelestialBoss.class, p.getBoundingBox().inflate(32))) {
                    b.retune(com.celestialascent.boss.difficulty.BossTuning.forPreset(com.celestialascent.boss.difficulty.Preset.FINALE));
                }
                client(() -> Minecraft.getInstance().options.chatVisibility().set(net.minecraft.world.entity.player.ChatVisiblity.FULL));
            });
        }
        STEPS.add(new Step(10, p -> {
            if (b1Geared) {
                b1Geared = false;
                discardBosses(p);
                p.getInventory().clearContent();
                cmd(p, "effect clear @s");
                cmd(p, "gamemode creative");
                p.getAbilities().flying = true;
                p.onUpdateAbilities();
            }
            client(() -> {
                if (languageBefore != null) language(languageBefore);
                languageBefore = null;
            });
        }, null, 0, 0, CameraType.FIRST_PERSON));
        // The safety net's shimmer: a Frost Titan whose window a first hit filled takes a second one 3 ticks before the shot.
        step(40, "hud_b1_shimmer_setup", 0, 5, "kill @e[type=!minecraft:player]",
                "summon celestialascent:frost_titan 0 200 10 {Rotation:[180f,0f],PersistenceRequired:1b,IntroDone:1b,NoAI:1b}",
                "tp @s 0 202 -3 0 5");
        step(3, "hud_b1_shimmer", 0, 5, CameraType.FIRST_PERSON, p -> {
            for (CelestialBoss b : p.serverLevel().getEntitiesOfClass(CelestialBoss.class, p.getBoundingBox().inflate(32))) {
                int target = com.celestialascent.boss.difficulty.BossReference.row(b.bossId().getPath()).targetTicks();
                b.retune(com.celestialascent.boss.difficulty.BossTuning.DEFAULT.withGearScaling(0).withMinFightShare(2000.0 / target));
                b.hurt(b.damageSources().magic(), (float) (0.05 * b.effectiveMaxHealth()));
                b.invulnerableTime = 0;
                b.hurt(b.damageSources().magic(), (float) (0.03 * b.effectiveMaxHealth()));
            }
        });
        STEPS.add(new Step(5, Showcase::discardBosses, null, 0, 0, CameraType.FIRST_PERSON));
    }

    // ------------------------------------------------------------------ B2a: Ascension tiers

    /** Where the B2a altar shots put a Frost Titan's shrine altar, in front of the camera. */
    private static final BlockPos B2A_ALTAR = new BlockPos(0, 200, 2);
    /** The camera player's stored highest Frost Titan tier before the altar shots, given back after them; -1: not taken. */
    private static int b2aFrostBefore = -1;
    /**
     * The camera player's inventory, game mode and flying before the B2a shots ({@link #b2aTake}), given back after them
     * ({@link #b2aGiveBack}); null: not taken.
     */
    private static List<net.minecraft.world.item.ItemStack> b2aInventoryBefore;
    private static net.minecraft.world.level.GameType b2aModeBefore;
    private static boolean b2aFlyingBefore;

    /**
     * B2a, in English and German: the boss bar with the tier after the Finale star ("Frost Titan ✦ IV"), the intro card's
     * tier line ("Tier IV · Besieging"), the altar's action bar after a sneak click (tier IV selected, its cost), its
     * refusal without the cost and its confirmation of a paid summon, and the Abyssal Beacon's tier in its tooltip. Then
     * the rage (the red burst, the red bar) and four trophies, one per frame (bronze, silver, gold, starlight, left to
     * right), the Leviathan's set diagonally, and one up close. The camera player's hands are empty throughout, everything
     * it had given back at the end. Bosses are discarded, not killed: a death scene would keep its bar up into the next
     * shot.
     */
    private static void b2aShots() {
        net.minecraft.resources.ResourceLocation frost = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "frost_titan");
        for (String suffix : new String[]{"", "_de"}) {
            STEPS.add(new Step(40, p -> {
                cmd(p, "tick unfreeze");
                b2aTake(p);
                discardBosses(p);
                cmd(p, "kill @e[type=!minecraft:player]");
                cmd(p, "fill -24 200 -12 24 212 24 minecraft:air");
                cmd(p, "fill -24 199 -12 24 199 24 minecraft:smooth_quartz");
                cmd(p, "time set 6000");
                cmd(p, "tp @s 0 202 -3 0 5");
                if (suffix.equals("_de")) client(() -> {
                    if (languageBefore == null) languageBefore = Minecraft.getInstance().options.languageCode;
                    language("de_de");
                });
            }, "hud_b2a_setup" + suffix, 0, 5, CameraType.FIRST_PERSON));
            // The bar: tier IV under Finale.
            step(40, "hud_b2a_bar" + suffix, 0, 5, CameraType.FIRST_PERSON, p -> {
                cmd(p, "summon celestialascent:frost_titan 0 200 10 {Rotation:[180f,0f],PersistenceRequired:1b,IntroDone:1b,NoAI:1b,AscensionTier:4}");
                for (CelestialBoss b : p.serverLevel().getEntitiesOfClass(CelestialBoss.class, p.getBoundingBox().inflate(32))) {
                    b.retune(com.celestialascent.boss.difficulty.BossTuning.forPreset(com.celestialascent.boss.difficulty.Preset.FINALE));
                }
            });
            // The intro card (120 ticks; the card holds from tick 22 to 94). The kill is forgotten first, or (having
            // defeated every boss) the player would get the veterans' 40-tick intro; it comes back after. The camera
            // stands on the stage: from there the titan rises above the card, not behind its tier line.
            step(45, "hud_b2a_intro" + suffix, 0, 5, CameraType.FIRST_PERSON, p -> {
                discardBosses(p);
                forgetKill(p, "frost_titan");
                cmd(p, "summon celestialascent:frost_titan 0 200 10 {Rotation:[180f,0f],PersistenceRequired:1b,AscensionTier:4}");
                cmd(p, "tp @s 0 200 -3 0 5");
            });
            step(85, "hud_b2a_intro_end" + suffix, 0, 5, "tp @s 0 200 -3 0 5");
            STEPS.add(new Step(1, Showcase::restoreKills, null, 0, 0, CameraType.FIRST_PERSON)); // the kill back
            // The altar's action bar: a frost altar, tier IV unlocked, the selection cycled from III to IV (as a sneak
            // click does: AscensionAltar.sneakCycle calls cycle). A dark floor, so the light line reads on it, and no hand
            // for the long German lines to cross (given back after the altar's shots).
            step(30, "hud_b2a_altar" + suffix, 0, 20, CameraType.FIRST_PERSON, p -> {
                client(() -> Minecraft.getInstance().gameRenderer.setRenderHand(false));
                discardBosses(p);
                cmd(p, "fill -24 199 -12 24 199 24 minecraft:polished_deepslate");
                p.serverLevel().setBlock(B2A_ALTAR, com.celestialascent.titans.Titans.ALTARS.get(com.celestialascent.titans.Element.FROST).get()
                        .defaultBlockState(), 3);
                if (b2aFrostBefore < 0) b2aFrostBefore = com.celestialascent.boss.ascension.AscensionProgress.get(p).entry(frost).highest();
                com.celestialascent.boss.ascension.AscensionProgress.set(p, frost, 3);
                if (p.serverLevel().getBlockEntity(B2A_ALTAR) instanceof com.celestialascent.boss.ascension.AscensionAltar.Holder holder) {
                    holder.tierSelections().set(p.getUUID(), 3);
                    com.celestialascent.boss.ascension.AscensionAltar.cycle(holder.tierSelections(), p, frost);
                }
                cmd(p, "tp @s 0 200 -0.5 0 20");
            });
            // The altar's answers at a summon (its own call, AscensionAltar.payFor on its selections), in survival (a
            // creative player pays nothing): with empty hands the refusal in red, nothing taken; with a seal and two
            // splitters the paid tier confirmed, the cost taken. The step after gives the game mode back.
            step(30, "hud_b2a_altar_refused" + suffix, 0, 20, CameraType.FIRST_PERSON, p -> {
                client(() -> Minecraft.getInstance().gameRenderer.setRenderHand(false));
                b2aTake(p);
                p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
                b2aSummonAnswer(p, frost);
            });
            step(30, "hud_b2a_altar_paid" + suffix, 0, 20, CameraType.FIRST_PERSON, p -> {
                client(() -> Minecraft.getInstance().gameRenderer.setRenderHand(false));
                b2aTake(p);
                p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
                p.getInventory().add(new net.minecraft.world.item.ItemStack(com.celestialascent.boss.ascension.AscensionItems.SEAL.get()));
                p.getInventory().add(com.celestialascent.boss.ascension.AscensionItems.splitter(frost, 2));
                b2aSummonAnswer(p, frost);
            });
            STEPS.add(new Step(5, p -> {
                b2aMode(p);
                client(() -> Minecraft.getInstance().gameRenderer.setRenderHand(true));
            }, null, 0, 0, CameraType.FIRST_PERSON));
            // The Abyssal Beacon keeps its tier and names it in its tooltip (no line at tier I).
            STEPS.add(new Step(15, p -> client(() -> Minecraft.getInstance().setScreen(new WeaponShowcase.TooltipBoard(List.of(
                    b2aBeacon(1), b2aBeacon(3), b2aBeacon(5))))), "hud_b2a_beacon" + suffix, 0, 0, CameraType.FIRST_PERSON));
            STEPS.add(new Step(5, p -> client(() -> Minecraft.getInstance().setScreen(null)), null, 0, 0, CameraType.FIRST_PERSON));
        }
        STEPS.add(new Step(10, p -> {
            discardBosses(p);
            cmd(p, "fill -24 200 -12 24 212 24 minecraft:air");
            cmd(p, "fill -24 199 -12 24 199 24 minecraft:smooth_quartz");
            b2aMode(p);
            if (b2aFrostBefore >= 0) {
                com.celestialascent.boss.ascension.AscensionProgress.set(p, frost, b2aFrostBefore);
                b2aFrostBefore = -1;
            }
            client(() -> {
                Minecraft.getInstance().setScreen(null);
                Minecraft.getInstance().gameRenderer.setRenderHand(true);
                if (languageBefore != null) language(languageBefore);
                languageBefore = null;
            });
        }, null, 0, 0, CameraType.FIRST_PERSON));
        // The rage: a tier V Frost Titan in its last stage (no stage-change card covers the shot), nicked below a quarter
        // as RageTests.nick does, without the safety net to hold the nick back; 8 ticks later the burst, 40 ticks later
        // the red bar on its own. Only its AI step moves the bar's fill, so its AI runs from the nick to the burst's shot,
        // then it is held again, facing the camera.
        step(40, "hud_b2a_rage_setup", 0, 5, CameraType.FIRST_PERSON, p -> {
            b2aTake(p);
            discardBosses(p);
            cmd(p, "summon celestialascent:frost_titan 0 200 10 {Rotation:[180f,0f],PersistenceRequired:1b,IntroDone:1b,NoAI:1b,Phase:2,AscensionTier:5}");
            cmd(p, "tp @s 0 202 -3 0 5");
        });
        step(8, "hud_b2a_rage", 0, 5, CameraType.FIRST_PERSON, p -> {
            for (CelestialBoss b : p.serverLevel().getEntitiesOfClass(CelestialBoss.class, p.getBoundingBox().inflate(32))) {
                b.retune(com.celestialascent.boss.difficulty.BossTuning.legacy().withPerPlayer(0));
                b.setHealth(b.getMaxHealth() * 0.26f);
                b.invulnerableTime = 0;
                b.hurt(b.damageSources().generic(), (float) (b.effectiveMaxHealth() * 0.02));
                b.setNoAi(false);
            }
        });
        step(40, "hud_b2a_rage_after", 0, 5, CameraType.FIRST_PERSON, p -> {
            for (CelestialBoss b : p.serverLevel().getEntitiesOfClass(CelestialBoss.class, p.getBoundingBox().inflate(32))) {
                b.setNoAi(true);
                b.setYRot(180f);
                b.setYBodyRot(180f);
                b.setYHeadRot(180f);
            }
            cmd(p, "tp @s 0 202 -3 0 5");
        });
        // The trophies: one per frame, bronze to starlight from left to right (facing south, +x is on the left), facing
        // the camera (north), the Leviathan's set diagonally (a long model); then the Void Sovereign's up close. Without
        // the HUD: no hotbar or crosshair over the plinths.
        step(40, "hud_b2a_trophies", 0, 14, CameraType.FIRST_PERSON, p -> {
            b2aTake(p);
            discardBosses(p);
            String[][] row = {{"3", "2", "frost_titan"}, {"1", "3", "nebula_leviathan"}, {"-1", "4", "astral_seraph"}, {"-3", "5", "void_sovereign"}};
            for (String[] t : row) {
                cmd(p, "setblock " + t[0] + " 200 3 celestialascent:ascension_trophy[facing=north,tier=" + t[1]
                        + "]{Boss:\"celestialascent:" + t[2] + "\"}");
            }
            cmd(p, "tp @s 0.5 200.5 -0.5 0 14");
            client(() -> Minecraft.getInstance().options.hideGui = true);
        });
        step(30, "hud_b2a_trophy_close", 0, 40, CameraType.FIRST_PERSON, p -> {
            cmd(p, "tp @s -2.5 200.2 2 0 40");
            client(() -> Minecraft.getInstance().options.hideGui = true);
        });
        STEPS.add(new Step(5, p -> {
            cmd(p, "fill -4 200 3 4 200 3 minecraft:air");
            b2aGiveBack(p);
        }, null, 0, 0, CameraType.FIRST_PERSON));
    }

    /**
     * The first call keeps the camera player's inventory, game mode and flying, then empties its inventory: no item in
     * its hand over the HUD, no seal it happened to carry to pay with. Every call puts it back in that mode, flying if it
     * may (the camera hovers where a shot puts it).
     */
    private static void b2aTake(ServerPlayer p) {
        if (b2aInventoryBefore == null) {
            b2aInventoryBefore = new ArrayList<>();
            for (int i = 0; i < p.getInventory().getContainerSize(); i++) b2aInventoryBefore.add(p.getInventory().getItem(i).copy());
            b2aModeBefore = p.gameMode.getGameModeForPlayer();
            b2aFlyingBefore = p.getAbilities().flying;
            p.getInventory().clearContent();
        }
        b2aMode(p);
    }

    /** Back in the game mode {@link #b2aTake} kept, flying if it may (after the survival shots, or a shot on the stage). */
    private static void b2aMode(ServerPlayer p) {
        if (b2aModeBefore == null) return;
        p.setGameMode(b2aModeBefore);
        p.getAbilities().flying = p.getAbilities().mayfly;
        p.onUpdateAbilities();
    }

    /** Gives back the inventory, game mode and flying {@link #b2aTake} kept (nothing if it kept none). */
    private static void b2aGiveBack(ServerPlayer p) {
        if (b2aInventoryBefore == null) return;
        for (int i = 0; i < b2aInventoryBefore.size(); i++) p.getInventory().setItem(i, b2aInventoryBefore.get(i));
        p.setGameMode(b2aModeBefore);
        p.getAbilities().flying = b2aFlyingBefore && p.getAbilities().mayfly;
        p.onUpdateAbilities();
        b2aInventoryBefore = null;
        b2aModeBefore = null;
    }

    /** The shrine altar's own call at a summon ({@code AltarBlock.useItemOn}): the player's selection there, paid or refused. */
    private static void b2aSummonAnswer(ServerPlayer p, net.minecraft.resources.ResourceLocation boss) {
        if (p.serverLevel().getBlockEntity(B2A_ALTAR) instanceof com.celestialascent.boss.ascension.AscensionAltar.Holder holder) {
            com.celestialascent.boss.ascension.AscensionAltar.payFor(p, holder.tierSelections(), boss);
        }
    }

    /** An Abyssal Beacon with a tier selected on it, as sneak + use leaves it (none for tier I). */
    private static net.minecraft.world.item.ItemStack b2aBeacon(int tier) {
        net.minecraft.world.item.ItemStack s = new net.minecraft.world.item.ItemStack(com.celestialascent.abyss.Abyss.ABYSSAL_BEACON.get());
        if (tier > 1) s.set(com.celestialascent.boss.ascension.AscensionItems.TIER.get(), tier);
        return s;
    }

    // ------------------------------------------------------------------ B2b: the Trial

    /** Where the B2b shots put the Trial Altar on the stage (B2a's altar spot), facing north: the camera stands north of it. */
    private static final BlockPos B2B_ALTAR = new BlockPos(0, 200, 2);
    /**
     * The showcase run's arrival time (ticks from its start to its first boss), and how far into the first boss's short
     * intro (40 ticks) the fight shot comes: the card is at full strength from tick 15 to about 23 (SceneOverlay.card).
     */
    private static final int B2B_ARRIVAL = 200, B2B_CARD = 19;
    /** The ticks of the steps from the run's start to the fight shot's step: the arrival's, the overview's, the walk back. */
    private static final int B2B_BEFORE_FIGHT = 80 + 50 + 50;
    /** What {@link #b2bGrant} changed, kept by its first call and given back by {@link #b2bGiveBack}; null: nothing taken. */
    private static List<ResourceLocation> b2bKillsBefore;
    private static Map<ResourceLocation, Integer> b2bTiersBefore;
    private static Map<Rush, Integer> b2bTrialBefore;
    private static List<TrialRecords.Entry> b2bRecordsBefore;
    /** The three regional rushes: their kills open them, their wins the Great Rush. */
    private static final List<Rush> B2B_REGIONAL = List.of(Rush.TITANS, Rush.EMPIRE_ABYSS, Rush.STARS);

    /**
     * B2b, in English and German: the Trial Altar's menu with the Great Rush locked (its condition as the tooltip of its
     * greyed button), then with every rush open (the Titans chosen, tier I, the cost and rewards, the best times); then a
     * real run in the trial dimension: the arrival with the run's bar, the colosseum from above, the first boss's short
     * intro with its tier on the card, its own bar, the pause's bar after its death, the Return Beacon with its confirm
     * line; the Trial Star and three rush trophies with their names. Then the dev-world check of a login in the trial
     * dimension without a run, four rush trophies (tiers I, II, IV, V; the four emblems) and one up close. The arrival logs
     * the dev-world checks a GameTest cannot make (the trial level is loaded, its sky is the Fallen Stars', the weapons and
     * the Stellar set see a starry sky there).
     */
    private static void b2bShots() {
        for (String suffix : new String[]{"", "_de"}) {
            // The stage: the altar on quartz, the camera north of it facing it; the grants for the shots without the
            // regional rushes' wins (the Great Rush stays locked); the altar's menu opened, as a click on it opens it.
            STEPS.add(new Step(40, p -> {
                cmd(p, "tick unfreeze");
                b2aTake(p);
                discardBosses(p);
                cmd(p, "execute in minecraft:overworld run tp @s 0.5 200 -0.5 0 20");
                cmd(p, "kill @e[type=!minecraft:player]");
                cmd(p, "fill -24 200 -12 24 212 24 minecraft:air");
                cmd(p, "fill -24 199 -12 24 199 24 minecraft:smooth_quartz");
                cmd(p, "time set 6000");
                b2bGrant(p, false);
                p.server.overworld().setBlock(B2B_ALTAR, TrialItems.TRIAL_ALTAR.get().defaultBlockState()
                        .setValue(TrialAltarBlock.FACING, Direction.NORTH), 3);
                ServerLevel trial = p.server.getLevel(Travel.TRIAL);
                com.mojang.logging.LogUtils.getLogger().info("[Showcase] b2b: the trial dimension is loaded: {}", trial != null);
                if (suffix.equals("_de")) client(() -> {
                    if (languageBefore == null) languageBefore = Minecraft.getInstance().options.languageCode;
                    language("de_de");
                });
                p.inventoryMenu.broadcastChanges(); // the emptied hotbar reaches the client before the menu (which syncs no inventory)
                TrialAltarMenu.open(p, B2B_ALTAR);
            }, "hud_b2b_setup" + suffix, 0, 20, CameraType.FIRST_PERSON));
            // The menu with the Great Rush locked: the mouse over its greyed button shows what opens it; the Titans are
            // chosen (the first rush open).
            step(20, "hud_b2b_menu_locked" + suffix, 0, 20, CameraType.FIRST_PERSON, p -> client(Showcase::b2bHoverLocked));
            // Every rush open (the regional rushes' wins and his kill granted, the menu opened again: its data is a snapshot):
            // the Titans chosen, tier I, its cost and rewards, the three best times. The mouse off the panel: no button hovered.
            step(30, "hud_b2b_menu" + suffix, 0, 20, CameraType.FIRST_PERSON, p -> {
                client(() -> b2bMouse(0, 0));
                if (b2bKillsBefore == null) return;
                b2bGrant(p, true);
                TrialAltarMenu.open(p, B2B_ALTAR);
            });
            // The run, started as the menu's Start does (the menu closed first): tier III, slot 0 of the default grid in
            // the trial dimension. The camera lands on the arrival pad facing north; the run's bar counts down to the
            // first boss ("First: Frost Titan - 6 s"). The dev-world checks go to the log. No hand in the arena's shots: the
            // long German lines would cross it (given back after the shots).
            step(80, "hud_b2b_arrival" + suffix, 180, 0, CameraType.FIRST_PERSON, p -> {
                client(() -> Minecraft.getInstance().gameRenderer.setRenderHand(false));
                p.closeContainer();
                ServerLevel trial = p.server.getLevel(Travel.TRIAL);
                TrialRun run = TrialStart.tryStart(p, GlobalPos.of(p.server.overworld().dimension(), B2B_ALTAR), trial,
                        Rush.TITANS, AscensionTier.III, TrialArena.Grid.DEFAULT, new TrialTimings(B2B_ARRIVAL, 300, 600, 100));
                var log = com.mojang.logging.LogUtils.getLogger();
                if (run == null) log.warn("[Showcase] b2b: the run did not start (the refusal is on the action bar)");
                if (trial == null) return;
                log.info("[Showcase] b2b: starry sky in the trial: weapons {}, Stellar set {}",
                        com.celestialascent.weapons.WeaponAbilities.starrySky(trial), com.celestialascent.stars.StellarAbilities.underNightSky(p));
                ServerLevel stars = p.server.getLevel(Travel.FALLEN_STARS);
                log.info("[Showcase] b2b: the trial's sky: effects {}, fixed time {} (the Fallen Stars': effects {}, fixed time {}); the camera in {} at {}",
                        trial.dimensionType().effectsLocation(), trial.dimensionType().fixedTime(),
                        stars == null ? null : stars.dimensionType().effectsLocation(), stars == null ? null : stars.dimensionType().fixedTime(),
                        p.level().dimension().location(), p.position());
            });
            // The colosseum from above, inside the run's box (within 48 of C's column, below C + 72): the floor, the
            // pillars, the wall and its lamps, the pad and the beacon under the starry sky.
            step(50, "hud_b2b_overview" + suffix, 180, 48, CameraType.FIRST_PERSON, p -> b2bLook(p, 0.5, 52, 46.5, 180, 48));
            // Back on the pad, facing the middle, where the first boss comes.
            STEPS.add(new Step(50, p -> b2bLook(p, 0.5, 0, 30.5, 180, -5), null, 0, 0, CameraType.FIRST_PERSON));
            // The first boss's short intro: the card with "Tier III - Unbound" over "Frost Titan".
            step(B2B_ARRIVAL + B2B_CARD - B2B_BEFORE_FIGHT, "hud_b2b_fight" + suffix, 180, -5, CameraType.FIRST_PERSON, p -> {});
            // Its own bar ("Frost Titan III"); the run's bar is hidden while a boss fights.
            step(60, "hud_b2b_fight_bar" + suffix, 180, -5, CameraType.FIRST_PERSON, p -> {});
            // Its death noted as the death event would (no die(): no DEATH scene, whose card would cover the shot), the boss
            // discarded; then the pause: "Next: Tide Titan - 10 s".
            step(100, "hud_b2b_pause" + suffix, 180, 0, CameraType.FIRST_PERSON, p -> {
                TrialRun run = b2bRun(p);
                ServerLevel level = run == null ? null : p.server.getLevel(run.level());
                CelestialBoss boss = level == null ? null : run.currentBoss(level);
                if (boss != null) {
                    TrialFlow.onBossDeath(boss);
                    boss.discard();
                }
                b2bLook(p, 0.5, 0, 30.5, 180, 0);
            });
            // The Return Beacon up close (36 south of C, behind the pad), used once as a player uses it (ReturnBeaconBlock):
            // its confirm line on the action bar ("Use the beacon again to give up the Trial."), the pause's bar above.
            step(30, "hud_b2b_beacon" + suffix, 0, 20, CameraType.FIRST_PERSON, p -> {
                b2bLook(p, 0.5, 0, 33.5, 0, 20);
                TrialRun run = b2bRun(p);
                if (run == null || !(p.level() instanceof ServerLevel level) || !level.dimension().equals(run.level())) return;
                BlockPos beacon = run.centre().offset(TrialArena.BEACON);
                level.getBlockState(beacon).useWithoutItem(level, p, new BlockHitResult(Vec3.atCenterOf(beacon), Direction.NORTH, beacon, false));
            });
            // The run ends (the arena swept, its chunks let go, the bar gone, the slot free); the camera back at the altar.
            STEPS.add(new Step(40, p -> {
                TrialRun run = b2bRun(p);
                if (run == null) return;
                TrialFlow.end(p.server, run);
                TrialFlow.returnToAltar(p, run.altar());
            }, null, 0, 0, CameraType.FIRST_PERSON));
            // The Trial Star and three rush trophies (Titans I, Stars IV, Great Rush V) with their names.
            STEPS.add(new Step(25, p -> client(() -> Minecraft.getInstance().setScreen(new WeaponShowcase.TooltipBoard(List.of(
                    new net.minecraft.world.item.ItemStack(TrialItems.TRIAL_STAR.get()), TrialItems.rushTrophy(Rush.TITANS, AscensionTier.I),
                    TrialItems.rushTrophy(Rush.STARS, AscensionTier.IV), TrialItems.rushTrophy(Rush.GREAT, AscensionTier.V))))),
                    "hud_b2b_items" + suffix, 0, 0, CameraType.FIRST_PERSON));
            STEPS.add(new Step(5, p -> client(() -> Minecraft.getInstance().setScreen(null)), null, 0, 0, CameraType.FIRST_PERSON));
        }
        // The dev-world check of a login in the trial dimension without a run (a GameTest has no trial level): the camera
        // put on slot 0's floor (its run has ended), then the login event a real login posts; TrialEvents.welcome sends it
        // to its respawn point. Only after the shots' setup ran (else the camera stays where it is).
        STEPS.add(new Step(40, p -> {
            ServerLevel trial = p.server.getLevel(Travel.TRIAL);
            if (b2bKillsBefore == null || trial == null || b2bRun(p) != null) return;
            BlockPos c = TrialArena.Grid.DEFAULT.centre(0);
            p.teleportTo(trial, c.getX() + 0.5, c.getY(), c.getZ() + 30.5, 180, 0);
            String in = p.level().dimension().location().toString();
            NeoForge.EVENT_BUS.post(new PlayerEvent.PlayerLoggedInEvent(p));
            com.mojang.logging.LogUtils.getLogger().info("[Showcase] b2b: a login in {} without a run: now in {} at {}",
                    in, p.level().dimension().location(), p.blockPosition());
        }, null, 0, 0, CameraType.FIRST_PERSON));
        STEPS.add(new Step(10, p -> {
            b2bGiveBack(p);
            b2aMode(p);
            client(() -> {
                Minecraft.getInstance().setScreen(null);
                Minecraft.getInstance().gameRenderer.setRenderHand(true);
                if (languageBefore != null) language(languageBefore);
                languageBefore = null;
            });
        }, null, 0, 0, CameraType.FIRST_PERSON));
        // The rush trophies, facing the camera (north; facing south, +x is on the left): from left to right the Titans' at
        // tier I (plain starstone), Empire & Abyss at II (bronze), the Stars at IV (gold), the Great Rush at V
        // (starlight); then the Great Rush's medallion up close. Without the HUD: no hotbar or crosshair over them.
        step(40, "hud_b2b_trophies", 0, 14, CameraType.FIRST_PERSON, p -> {
            b2aTake(p);
            discardBosses(p);
            cmd(p, "execute in minecraft:overworld run tp @s 0.5 200.5 -0.5 0 14");
            String[][] row = {{"3", "1", "titans"}, {"1", "2", "empire_abyss"}, {"-1", "4", "stars"}, {"-3", "5", "great"}};
            for (String[] t : row) {
                cmd(p, "setblock " + t[0] + " 200 3 celestialascent:rush_trophy[facing=north,tier=" + t[1] + ",rush=" + t[2] + "]");
            }
            client(() -> Minecraft.getInstance().options.hideGui = true);
        });
        step(30, "hud_b2b_trophy_close", 0, 40, CameraType.FIRST_PERSON, p -> {
            cmd(p, "tp @s -2.5 200.2 2 0 40");
            client(() -> Minecraft.getInstance().options.hideGui = true);
        });
        STEPS.add(new Step(5, p -> {
            cmd(p, "fill -4 200 3 4 200 3 minecraft:air");
            b2aGiveBack(p);
        }, null, 0, 0, CameraType.FIRST_PERSON));
    }

    /** The camera player's run, or null (none started, or a filter skipped the start). */
    private static TrialRun b2bRun(ServerPlayer p) {
        return TrialRuns.get(p.server).runOf(p.getUUID());
    }

    /** Puts the camera at C + (dx, dy, dz) of its run's arena, facing {@code yaw} and {@code pitch}; nothing without a run. */
    private static void b2bLook(ServerPlayer p, double dx, double dy, double dz, float yaw, float pitch) {
        TrialRun run = b2bRun(p);
        ServerLevel level = run == null ? null : p.server.getLevel(run.level());
        if (level == null) return;
        BlockPos c = run.centre();
        p.teleportTo(level, c.getX() + dx, c.getY() + dy, c.getZ() + dz, yaw, pitch);
        p.resetFallDistance();
    }

    /**
     * For the shots: the three regional rushes' kills (they open), tier III unlocked at the four titans (the run's tier),
     * three best times of the Titans at tier I in place of the server's (the menu's list), and if {@code wins} the regional
     * rushes' wins with the First Ascendant's kill, which the Great Rush asks for too (it opens), else no wins (it stays
     * locked). The first call keeps what it changes; {@link #b2bGiveBack} gives it back.
     */
    private static void b2bGrant(ServerPlayer p, boolean wins) {
        TrialRecords records = TrialRecords.get(p.server);
        if (b2bKillsBefore == null) {
            b2bKillsBefore = new ArrayList<>(Progress.get(p).kills());
            b2bTiersBefore = new HashMap<>();
            for (ResourceLocation boss : Rush.TITANS.bosses()) b2bTiersBefore.put(boss, AscensionProgress.highest(p, boss));
            b2bTrialBefore = new EnumMap<>(Rush.class);
            for (Rush r : B2B_REGIONAL) b2bTrialBefore.put(r, TrialProgress.highest(p, r));
            b2bRecordsBefore = List.copyOf(records.best(Rush.TITANS, AscensionTier.I));
        }
        List<ResourceLocation> kills = new ArrayList<>(Progress.get(p).kills());
        for (Rush r : B2B_REGIONAL) {
            for (ResourceLocation boss : r.bosses()) if (!kills.contains(boss)) kills.add(boss);
        }
        if (wins && !kills.contains(TrialRun.ZENITH_BOSS)) kills.add(TrialRun.ZENITH_BOSS);
        setKills(p, kills);
        for (ResourceLocation boss : Rush.TITANS.bosses()) AscensionProgress.set(p, boss, Math.max(2, b2bTiersBefore.get(boss)));
        for (Rush r : B2B_REGIONAL) TrialProgress.set(p, r, wins ? Math.max(1, b2bTrialBefore.get(r)) : 0);
        records.clear(Rush.TITANS, AscensionTier.I);
        records.add(Rush.TITANS, AscensionTier.I, 7452, List.of(p.getGameProfile().getName())); // 6:12.6
        records.add(Rush.TITANS, AscensionTier.I, 8013, List.of("Alex", "Steve"));             // 6:40.6
        records.add(Rush.TITANS, AscensionTier.I, 9640, List.of("Kai"));                       // 8:02.0
    }

    /** Gives back what {@link #b2bGrant} changed and takes the altar away (nothing if it changed nothing). */
    private static void b2bGiveBack(ServerPlayer p) {
        if (b2bKillsBefore == null) return;
        setKills(p, b2bKillsBefore);
        b2bTiersBefore.forEach((boss, highest) -> AscensionProgress.set(p, boss, highest));
        b2bTrialBefore.forEach((r, highest) -> TrialProgress.set(p, r, highest));
        TrialRecords records = TrialRecords.get(p.server);
        records.clear(Rush.TITANS, AscensionTier.I);
        for (TrialRecords.Entry e : b2bRecordsBefore) records.add(Rush.TITANS, AscensionTier.I, e.ticks(), e.names());
        p.server.overworld().setBlock(B2B_ALTAR, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
        b2bKillsBefore = null;
        b2bTiersBefore = null;
        b2bTrialBefore = null;
        b2bRecordsBefore = null;
    }

    /**
     * The mouse over the Trial Altar screen's first locked rush (client thread): its greyed button shows its condition as
     * its tooltip, as for a player hovering it. Nothing without that screen or a locked rush.
     */
    private static void b2bHoverLocked() {
        if (!(Minecraft.getInstance().screen instanceof TrialAltarScreen screen)) return;
        for (Rush r : Rush.values()) {
            if (screen.getMenu().data.rush(r).unlocked()) continue;
            for (var child : screen.children()) {
                if (child instanceof net.minecraft.client.gui.components.Button b && b.getMessage().equals(r.title())) {
                    b2bMouse(b.getX() + b.getWidth() / 2.0, b.getY() + b.getHeight() / 2.0);
                    return;
                }
            }
        }
    }

    /**
     * Puts the mouse at these GUI coordinates (client thread): the mouse handler keeps window pixels, which the game
     * renderer scales to the GUI's for the screen's hover and tooltips. Only a real move of the mouse over the window
     * changes it again.
     */
    static void b2bMouse(double guiX, double guiY) {
        Minecraft mc = Minecraft.getInstance();
        var w = mc.getWindow();
        double x = guiX * w.getScreenWidth() / w.getGuiScaledWidth(), y = guiY * w.getScreenHeight() / w.getGuiScaledHeight();
        try {
            ObfuscationReflectionHelper.setPrivateValue(MouseHandler.class, mc.mouseHandler, x, "xpos");
            ObfuscationReflectionHelper.setPrivateValue(MouseHandler.class, mc.mouseHandler, y, "ypos");
        } catch (RuntimeException e) {
            com.mojang.logging.LogUtils.getLogger().warn("[Showcase] b2b: the mouse could not be moved", e);
        }
    }

    // ------------------------------------------------------------------ B3a: the Zenith and the knight

    /** Where the B3a shots put the Ascension Altar on the stage (the B2b altar's spot): the camera stands north of it, facing it. */
    private static final BlockPos B3A_ALTAR = new BlockPos(0, 200, 2);
    /** The altar's start runs on TrialTimings.ZENITH: the ticks from the start to the knight on the dais. */
    private static final int B3A_ARRIVAL = TrialTimings.ZENITH.arrival();
    /**
     * From the start to the arrival shot (the bar and the bound sky's line, still at full strength: the action bar holds a
     * line 60 ticks and fades it over the last 20), late enough for the throne's far chunks to reach the client; and from his
     * spawn to the intro shot (the card).
     */
    private static final int B3A_ARRIVAL_SHOT = 35, B3A_CARD = 50;
    /** The health each push leaves him at: past the Elements', the Ender and the Stars thresholds (0.85, 0.70, 0.55). */
    private static final float[] B3A_PUSH = {0.80f, 0.65f, 0.50f};
    /**
     * From a push to its card's shot (35, the TRANSITION's middle), and from there to the realm's shot: the TRANSITION ends
     * 71 ticks after the push, the realm is set up on his next step, its floor spreads for 12 ticks and its echoes rise for
     * 20, so the realm shot comes some 23 ticks after the setup, before its first signature beat (40 ticks in).
     */
    private static final int B3A_CARD_SHOT = 35, B3A_REALM_SHOT = 60;
    /** From a push to the card's framing: his next AI step's shockwave has thrown the camera by then. */
    private static final int B3A_PUSH_TICKS = 2;
    /** From his intro cut short to the hint's shot: the realm is set up and its first hint sent on his next AI step. */
    private static final int B3A_HINT_SHOT = 15;
    /** From the marked spots' push to their shot: the TRANSITION (71 ticks), the Ender realm's setup, then some 40 ticks of columns. */
    private static final int B3A_MARKS_SHOT = 110;
    /** How long a frozen attack shot waits: past the latest impact tick of his attacks plus a shadow's half, so its /tick step is done. */
    private static final int B3A_FROZEN_WAIT = 70;
    /**
     * The ticks from an attack's frame before its blow to its hit frame: the impact, and enough for his clients to show where
     * the impact moved him (a landing, a slide's start, a blink): the move reaches them with his tracker's next update and
     * is eased in over a few of their ticks, which are stepped too.
     */
    private static final int B3A_HIT_STEPS = 8;
    /** His four realms' keys, in phase order (zenith.Realm). */
    private static final String[] B3A_REALMS = {"elements", "ender", "stars", "void"};
    /** What b3aGrant changed, kept by its first call and given back by b3aGiveBack; null: nothing taken. */
    private static List<ResourceLocation> b3aKillsBefore;
    private static Integer b3aTierBefore;
    /** The mobGriefing rule before the marked spots' shot turned it off ({@link #b3aMarked}); null: not touched. */
    private static Boolean b3aGriefingBefore;
    /**
     * The doMobLoot rule before his death turned it on ({@link #b3aDeath}): the tour's start turns it off for every shot,
     * and his loot (the Spark in the return's hotbar) is a boss's drop. Null: not touched.
     */
    private static Boolean b3aMobLootBefore;
    /** The blocks the fizzle's shot put on his landing ({@link #b3aFizzle}), taken away after it. */
    private static final List<BlockPos> b3aPlaced = new ArrayList<>();

    /**
     * B3a, in the real Zenith through the real start. In English and German: the Ascension Altar on the stage with a Zenith
     * Sigil in hand; the ascent started as the altar's use starts it (ZenithStart.start); the arrival on the pad with the
     * Zenith's bar and the bound sky's line; the knight rising on the dais with his card; the items. In English, without
     * the HUD (the creative camera flies, nothing targets it, so he stands still and every shot forces what he does): each
     * realm from above the rim across from its gate, its lamp lit on the far side, after its floor's spread, with the echoes
     * it brought; one of those echoes beside him, tinted; the knight up close with his realm's gem lit; the Elements blade
     * in its four elements; every attack of his frozen on its impact tick; a Verdict that fizzles; each realm's signature
     * (the pylon beam, a constellation, the void holes, a shadow); in the Stars realm the sky's stars are dimmed (the client
     * fades them once he is in it, and the Stars shots come long after the fade); the three realm changes with their cards
     * (HUD); the break and his death; the return line (HUD); the throne after the fight. In German, after his card, the
     * blade's first hint on a survival camera's HUD, then the marked spots' columns of light (no text in that shot). The
     * arrival logs the dev-world checks a GameTest cannot make: the Zenith level is loaded, its sky, the starry sky for the
     * weapons and the Stellar set, the sigil paid, the sky bound on the camera. Every step is named b3a_* or hud_b3a_*, so
     * -PshowcaseOnly="(hud_)?b3a_.*" runs exactly these.
     */
    private static void b3aShots() {
        for (String suffix : new String[]{"", "_de"}) {
            b3aArrival("b3a", suffix);
            if (suffix.isEmpty()) b3aTour();
            else {
                b3aHint();
                b3aMarked();
            }
            b3aEndRun("b3a", suffix);
            ResourceLocation knight = ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "first_ascendant");
            STEPS.add(new Step(25, p -> client(() -> Minecraft.getInstance().setScreen(new WeaponShowcase.TooltipBoard(List.of(
                    new net.minecraft.world.item.ItemStack(com.celestialascent.ascendant.Ascendant.ZENITH_SIGIL.get()),
                    new net.minecraft.world.item.ItemStack(com.celestialascent.ascendant.Ascendant.SPARK_OF_THE_FIRST.get()),
                    com.celestialascent.boss.ascension.AscensionItems.splitter(knight, 1),
                    com.celestialascent.boss.ascension.AscensionItems.trophy(knight, AscensionTier.II))))),
                    "hud_b3a_items" + suffix, 0, 0, CameraType.FIRST_PERSON));
            STEPS.add(new Step(5, p -> client(() -> Minecraft.getInstance().setScreen(null)), "b3a_items_closed" + suffix, 0, 0,
                    CameraType.FIRST_PERSON));
            if (suffix.isEmpty()) b3aTrophies();
        }
        STEPS.add(new Step(10, p -> {
            b3aGiveBack(p);
            b2aGiveBack(p);
            client(() -> {
                Minecraft.getInstance().setScreen(null);
                Minecraft.getInstance().gameRenderer.setRenderHand(true);
                if (languageBefore != null) language(languageBefore);
                languageBefore = null;
            });
        }, "b3a_give_back", 0, 0, CameraType.FIRST_PERSON));
    }

    /**
     * His trophies placed on the stage (the item draws only the pedestal; the block draws his miniature on it, B2a's
     * TrophyRenderer): tiers II, III, IV and V from left to right, facing the camera, then the tier V one up close. No HUD.
     */
    private static void b3aTrophies() {
        step(40, "b3a_trophies", 0, 14, CameraType.FIRST_PERSON, p -> {
            p.server.overworld().setBlock(B3A_ALTAR, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3); // the German ascent's setup puts it back
            String[][] row = {{"3", "2"}, {"1", "3"}, {"-1", "4"}, {"-3", "5"}};
            for (String[] t : row) {
                cmd(p, "setblock " + t[0] + " 200 3 celestialascent:ascension_trophy[facing=north,tier=" + t[1]
                        + "]{Boss:\"celestialascent:first_ascendant\"}");
            }
            cmd(p, "execute in minecraft:overworld run tp @s 0.5 200.5 -0.5 0 14");
        });
        step(30, "b3a_trophy_close", 0, 40, CameraType.FIRST_PERSON, p -> cmd(p, "tp @s -2.5 200.2 2 0 40"));
        step(5, "b3a_trophies_cleanup", 0, 0, CameraType.FIRST_PERSON, p -> cmd(p, "fill -4 200 3 4 200 3 minecraft:air"));
    }

    // ------------------------------------------------------------------ B3b: the break and the ascended form

    /** From the push past 40 % to the break's shots (cinematic: 140 ticks): the plates, its card, the wings, the sky's line, the giant. */
    private static final int B3B_PLATES = 20, B3B_CARD = 35, B3B_WINGS = 70, B3B_SKY = 103, B3B_AFTER = 150;
    /** A realm change's scene (70 ticks) and a little: the next push waits for it. */
    private static final int B3B_CHANGE = 80;
    /** How long a frozen ascended move waits: past his moves' latest impact tick but the Last Ascension's (the dive's 28). */
    private static final int B3B_FROZEN_WAIT = 45;
    /** Eight of his nine ascended moves: the ninth, the Last Ascension, comes last with shots of its own. */
    private static final String[] B3B_MOVES = {"wing_gale", "crown_dive", "four_realm_beam", "shadow_echo", "elemental_cascade_giant",
            "starfall_giant", "blink_chain_giant", "void_grasp_giant"};
    /**
     * Crown Dive's frame in its windup, the ticks stepped to it: his attack's tick 18, the blade held up overhead between
     * his rise (to 14) and his plunge (from 22), the pose the Last Ascension's bursts are told apart from.
     */
    private static final int B3B_DIVE_HOLD = com.celestialascent.ascendant.finale.AscendedMoves.DIVE_RISE + 5;
    /**
     * The Last Ascension's frames: its seals 60 ticks into the charge (the ticks stepped to it), the tick before its first
     * wave (the circle full), then B3B_BURST_STEPS on: the wave's burst (his pose snaps to it on the wave's tick).
     */
    private static final int B3B_SEALS_AT = com.celestialascent.ascendant.finale.LastAscension.RISE + 60, B3B_BURST_STEPS = 3;
    /** The Great Rush's run for the camera: arrivals of 100 ticks, pauses of 40 (the last one's bar is shot before the move). */
    private static final TrialTimings B3B_RUSH = new TrialTimings(100, 40, 200, 100);
    /** Into the last pause for its bar's shot ("Next: First Ascendant · 2 s"); into the Zenith's arrival for its bar's ("· 3 s"). */
    private static final int B3B_PAUSE_SHOT = 20, B3B_ZENITH_SHOT = 50;
    /**
     * The ticks of his veterans' intro in the rush (CelestialBoss.INTRO_TICKS_SEEN, 40) shot: its card fades in to tick 15,
     * holds to about 23 and fades out to about 33 (SceneOverlay.card).
     */
    private static final int[] B3B_RUSH_INTRO = {10, 19, 28};
    /** From the death's blow to the shot of him in the air: his DEATH scene's card faded out (at 130), the scene (140) not over. */
    private static final int B3B_DEATH_AIR = 133;
    /** A 1080p window at GUI scale 4 has a GUI of 480 x 270; so has a window of 1440 x 810 at its own scale, 3. */
    private static final int B3B_GUI4_WIDTH = 1440, B3B_GUI4_HEIGHT = 810;
    /** The window's size before {@link #b3bGuiScale4} changed it; null: not changed. */
    private static int[] b3bWindowBefore;

    /**
     * B3b, in the real Zenith through the real start (B3a's arrival and end, under b3b names). In English and German, with
     * the HUD: his intro card with line 1 under it, the change into the Ender realm with line 2, his break's card with
     * line 5, the sky's line on the action bar as the break frees it, his death's card with line 6; in German his intro
     * card also as a 1080p window at GUI scale 4 lays it out (its line in two rows). In both, without the HUD: the break at
     * its beats; in English then the islands from above, the giant up close, each ascended move frozen on its impact tick
     * (Crown Dive also in its windup), the Last Ascension's seals, its first wave and the wave's burst; his death in the
     * air. Then, in English, his Codex chapter, and the Great Rush's last act: its bar before the move and after it in the
     * Zenith, his veterans' intro there with line 1. The camera is the arrival's survival camera up to the break (and in
     * the German death), hovering where a shot puts it ({@link #b3bHover}). Every step is named b3b_* or hud_b3b_*, so
     * -PshowcaseOnly="(hud_)?b3b_.*" runs exactly these.
     */
    private static void b3bShots() {
        for (String suffix : new String[]{"", "_de"}) {
            b3aArrival("b3b", suffix);
            if (!suffix.isEmpty()) b3bGuiScale4(suffix);
            b3bToTheBreak(suffix);
            b3bBreak(suffix);
            if (suffix.isEmpty()) b3bTour();
            b3bDeath(suffix);
            b3aEndRun("b3b", suffix);
            step(5, "b3b_hover_off" + suffix, 0, 0, CameraType.FIRST_PERSON, p -> b3bHover(p, false));
        }
        // English again for the chapter and the rush (the German ascent's setup switched the language; the reload pauses the tour).
        step(10, "b3b_english", 0, 0, CameraType.FIRST_PERSON, p -> client(() -> {
            if (languageBefore != null) language(languageBefore);
            languageBefore = null;
        }));
        codex("b3b_codex_finale", null, "ascendant_finale", null);
        b3bGreatRush();
        STEPS.add(new Step(10, p -> {
            b3bHover(p, false);
            b2bGiveBack(p);
            b3aGiveBack(p);
            b2aGiveBack(p);
            client(() -> {
                Minecraft.getInstance().setScreen(null);
                Minecraft.getInstance().gameRenderer.setRenderHand(true);
                if (languageBefore != null) language(languageBefore);
                languageBefore = null;
            });
        }, "b3b_give_back", 0, 0, CameraType.FIRST_PERSON));
    }

    /**
     * His intro card in the German ascent as a 1080p window at GUI scale 4 lays it out (decision I: its line in two rows
     * there, the card mid-screen): the window put at 1440 x 810, whose GUI at its own scale is that GUI, 480 x 270, the
     * same layout in fewer pixels; shot 20 ticks after the intro's (its card still full), then the window put back.
     */
    private static void b3bGuiScale4(String suffix) {
        step(20, "hud_b3b_intro_gui4" + suffix, 180, -2, CameraType.FIRST_PERSON, p -> client(() -> {
            var w = Minecraft.getInstance().getWindow();
            if (b3bWindowBefore == null) b3bWindowBefore = new int[]{w.getScreenWidth(), w.getScreenHeight()};
            w.setWindowed(B3B_GUI4_WIDTH, B3B_GUI4_HEIGHT);
        }));
        // Logged as the shot is taken (a step's action runs at its start, after the shot before it): what it showed.
        step(10, "b3b_gui4_back" + suffix, 0, 0, CameraType.FIRST_PERSON, p -> client(() -> {
            var w = Minecraft.getInstance().getWindow();
            com.mojang.logging.LogUtils.getLogger().info("[Showcase] b3b: the 1080p GUI at scale 4: the window {} x {}, its GUI {} x {} at scale {}",
                    w.getWidth(), w.getHeight(), w.getGuiScaledWidth(), w.getGuiScaledHeight(), w.getGuiScale());
            if (b3bWindowBefore != null) w.setWindowed(b3bWindowBefore[0], b3bWindowBefore[1]);
            b3bWindowBefore = null;
        }));
    }

    /**
     * Through the realms to the Void: the change into the Ender realm shot with its card and line 2 (HUD, 35 ticks in, as
     * B3a's realm cards), 7 before him after its shockwave; then, once that scene is over (80 after the push), the pushes
     * into the Stars and the Void realm, each after the scene before it. A step's action runs as it begins; its shot is
     * taken when its wait is over.
     */
    private static void b3bToTheBreak(String suffix) {
        step(B3A_PUSH_TICKS, "b3b_change_push" + suffix, 180, -2, CameraType.FIRST_PERSON, p -> {
            FirstAscendant k = b3aKnight(p);
            if (k == null) return;
            if (k.inScene()) k.skipIntro();
            b3aHome(k);
            k.setHealth(k.getMaxHealth() * B3A_PUSH[0]);
        });
        step(B3A_CARD_SHOT - B3A_PUSH_TICKS, "hud_b3b_change" + suffix, 0, 0, CameraType.FIRST_PERSON, p -> {
            FirstAscendant k = b3aKnight(p);
            if (k != null) b3bFront(p, k, 7, 2.5);
        });
        // The Ender scene runs out; the camera on its feet through the realms (his blows would carry a hovering one far).
        step(B3B_CHANGE - B3A_CARD_SHOT, "b3b_change_wait" + suffix, 0, 0, CameraType.FIRST_PERSON, p -> b3bHover(p, false));
        for (int r = 1; r <= 2; r++) {
            int push = r;
            step(B3B_CHANGE, "b3b_push_" + B3A_REALMS[r + 1] + suffix, 0, 0, CameraType.FIRST_PERSON, p -> {
                FirstAscendant k = b3aKnight(p);
                if (k == null) return;
                b3aHome(k);
                k.setHealth(k.getMaxHealth() * B3A_PUSH[push]);
            });
        }
    }

    /**
     * His break, cinematic (140 ticks), seen from the south island: a blow past 40 % once the Void realm's scene is over
     * (the push before it waited 80), the Void realm's hint taken off the camera's action bar; the plates bursting (20),
     * the card with line 5 (35, HUD), the wings and the halo half grown as he is (70), the sky's line on the action bar
     * (103, HUD: the camera is a survival player in the run), the giant flying after it (150). The scene's letterbox and
     * card are drawn in every shot of it, with the HUD or not, its card over the middle of the screen: for the plates, the
     * card and the wings the camera hovers low on the floor, looking a little under him, so he stands above the card; the
     * wings from behind him, as they grow folded back behind him.
     */
    private static void b3bBreak(String suffix) {
        step(1, "b3b_break_push" + suffix, 180, 0, CameraType.FIRST_PERSON, p -> {
            FirstAscendant k = b3aKnight(p);
            if (k == null) return;
            b3aHome(k);
            b3bAim(p, 0.5, 3, 16.5, 0.5, 6, 0.5);
            p.displayClientMessage(net.minecraft.network.chat.Component.empty(), true);
            k.setHealth(k.getMaxHealth() * (FirstAscendant.BREAK - 0.01f));
        });
        step(B3B_PLATES - 1, "b3b_break_plates" + suffix, 180, 0, CameraType.FIRST_PERSON, p -> b3bAim(p, 0.5, 1.7, 12.5, 0.5, 0.45, 0.5));
        step(B3B_CARD - B3B_PLATES, "hud_b3b_break" + suffix, 180, 0, CameraType.FIRST_PERSON, p -> b3bAim(p, 0.5, 1.7, 14.5, 0.5, 1.1, 0.5));
        // From behind him, a little to his right (he faces south): the wings grow folded back behind him, and the halo, a
        // plane facing his front, shows its back (from his side it would stand edge-on).
        step(B3B_WINGS - B3B_CARD, "b3b_break_wings" + suffix, 180, 0, CameraType.FIRST_PERSON, p -> b3bAim(p, 8.5, 1.7, -19.5, 0.5, 0.85, 0.5));
        step(B3B_SKY - B3B_WINGS, "hud_b3b_sky" + suffix, 180, 0, CameraType.FIRST_PERSON, p -> b3bAim(p, 0.5, 6, 22.5, 0.5, 12, 0.5));
        step(B3B_AFTER - B3B_SKY, "b3b_break_after" + suffix, 180, 0, CameraType.FIRST_PERSON, p -> {
            FirstAscendant k = b3aKnight(p);
            com.mojang.logging.LogUtils.getLogger().info("[Showcase] b3b: after the break: stage {}, flies {}, scale {}, the sky free {}, the sky bound on the camera {}",
                    k == null ? -1 : k.phase(), k != null && k.flies(), k == null ? 0 : k.formScale(), k != null && k.skyFree(),
                    com.celestialascent.ascendant.SkyBinding.bound(p));
            if (k != null) b3bFront(p, k, 18, 8);
        });
    }

    /** In English, the camera creative and flying: the islands, the giant up close, his moves, the Last Ascension. */
    private static void b3bTour() {
        step(20, "b3b_islands", 0, 90, CameraType.FIRST_PERSON, p -> {
            b2aMode(p);
            b3bHover(p, false); // a creative camera flies
            b3aAim(p, 0.5, 64, 0.6, 0.5, 0, 0.5); // straight down over C: the seven islands, the seams gone
        });
        // Over C facing the camera, shot soon after (with no target his head looks round, his halo with it).
        step(10, "b3b_giant", 0, 0, CameraType.FIRST_PERSON, p -> {
            FirstAscendant k = b3aKnight(p);
            if (k == null) return;
            k.setTarget(null);
            b3bHome(k);
            b3aFront(p, k, 16, 6);
        });
        for (String id : B3B_MOVES) b3bAttack(id);
        b3bUltimate();
    }

    /**
     * One ascended move frozen on its impact tick: a stand on the central island 8 south of C as its target, he over C at
     * his hover height ({@link #b3bHome}; the move before may have left him anywhere, the dive right over the stand), the
     * camera south-west of it and high enough to frame the giant above it and the warning zone on the floor; then the hit.
     * Crown Dive also in its windup ({@link #B3B_DIVE_HOLD}), before that.
     */
    private static void b3bAttack(String id) {
        step(15, "b3b_attack_" + id + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
            cmd(p, "tick unfreeze");
            b3aClearStands(p);
            FirstAscendant k = b3aKnight(p);
            if (k != null) b3bHome(k); // as his flight keeps him for a target 8 south of C, never over it
            b3aStand(p, 0, 8);
            b3aAim(p, -18.5, 12, 26.5, 0.5, 4, 6.5);
        });
        boolean windup = id.equals("crown_dive");
        if (windup) step(B3B_FROZEN_WAIT, "b3b_attack_" + id + "_windup", 0, 0, CameraType.FIRST_PERSON, p -> b3bForce(p, id, B3B_DIVE_HOLD));
        step(B3B_FROZEN_WAIT, "b3b_attack_" + id, 0, 0, CameraType.FIRST_PERSON, p -> {
            FirstAscendant k = b3aKnight(p);
            if (k == null) return;
            if (windup) cmd(p, "tick step " + (k.attack(id).impactTick() - B3B_DIVE_HOLD));
            else b3bForce(p, id, k.attack(id).impactTick());
        });
        step(10, "b3b_attack_" + id + "_hit", 0, 0, CameraType.FIRST_PERSON, p -> cmd(p, "tick step " + B3A_HIT_STEPS));
    }

    /** Forces his attack {@code id} on the stand ({@link #b3aTarget}), the game frozen, and steps {@code steps} ticks of it. */
    private static void b3bForce(ServerPlayer p, String id, int steps) {
        FirstAscendant k = b3aKnight(p);
        net.minecraft.world.entity.LivingEntity target = b3aTarget(p);
        if (k == null || target == null) return;
        k.setTarget(target);
        k.forceAttack(id, target);
        cmd(p, "tick freeze");
        cmd(p, "tick step " + steps);
    }

    /**
     * The Last Ascension, frozen: he rises over C and charges; 60 ticks into the charge his four seals circle him (the
     * camera south of C, some 11 under his chest, looking up); the tick before its first wave, its gold circle round the arena full; the
     * wave's burst {@link #B3B_BURST_STEPS} ticks on.
     */
    private static void b3bUltimate() {
        step(15, "b3b_ultimate_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
            cmd(p, "tick unfreeze");
            b3aClearStands(p);
            b3aStand(p, 0, 8);
            b3aAim(p, 0.5, 14, 14.5, 0.5, 25, 0.5); // under his zenith's height, looking up at his chest and the seals' orbit
        });
        step(B3B_SEALS_AT + 20, "b3b_ultimate_seals", 0, -60, CameraType.FIRST_PERSON,
                p -> b3bForce(p, com.celestialascent.ascendant.finale.LastAscension.ID, B3B_SEALS_AT));
        int toWave = com.celestialascent.ascendant.finale.LastAscension.WINDUP - B3B_SEALS_AT;
        step(toWave + 20, "b3b_ultimate_wave", 0, -30, CameraType.FIRST_PERSON, p -> {
            FirstAscendant k = b3aKnight(p);
            com.mojang.logging.LogUtils.getLogger().info("[Showcase] b3b: the Last Ascension: running {}, seals {}",
                    k != null && k.isAttacking(), k == null ? 0 : k.finale().seals().size());
            b3aAim(p, -16.5, 6, 24.5, 0.5, 14, 0.5);
            cmd(p, "tick step " + toWave);
        });
        step(10, "b3b_ultimate_wave_hit", 0, -30, CameraType.FIRST_PERSON, p -> cmd(p, "tick step " + B3B_BURST_STEPS));
        step(30, "b3b_ultimate_after", 0, 0, CameraType.FIRST_PERSON, p -> cmd(p, "tick unfreeze"));
    }

    /**
     * His death in the air: the camera's share (B1's net off for the blow, as B3a's death), a blow at 4 %; the camera
     * before him at his feet's height, looking a little under them ({@link #b3bBelow}), so he hangs above the scene's
     * card; its card with line 6 (HUD); then, the card faded (by 130 of the scene's 140), him hanging still in the air;
     * the throne after it.
     */
    private static void b3bDeath(String suffix) {
        step(40, "b3b_death_push" + suffix, 0, 0, CameraType.FIRST_PERSON, p -> {
            cmd(p, "tick unfreeze");
            b3aClearStands(p);
            FirstAscendant k = b3aKnight(p);
            if (k == null) return;
            b3bBelow(p, k, 24);
            k.retune(com.celestialascent.boss.difficulty.BossTuning.legacy().withPerPlayer(0));
            var mobLoot = p.server.getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_DOMOBLOOT);
            if (b3aMobLootBefore == null) b3aMobLootBefore = mobLoot.get();
            mobLoot.set(true, p.server);
            k.setHealth(k.getMaxHealth() * 0.04f); // a capped blow takes about 4.6 % through his armor
            for (int i = 0; i < 3 && !k.isDeadOrDying(); i++) {
                k.invulnerableTime = 0;
                k.hurt(p.damageSources().playerAttack(p), 1e6f);
            }
        });
        step(B3A_CARD_SHOT, "hud_b3b_death" + suffix, 0, 0, CameraType.FIRST_PERSON, p -> {});
        step(B3B_DEATH_AIR - 40 - B3A_CARD_SHOT, "b3b_death_air" + suffix, 0, 0, CameraType.FIRST_PERSON, p -> {});
        step(60, "b3b_zenith_after" + suffix, 180, 50, CameraType.FIRST_PERSON, p -> {
            b3aFeetAt(p, 0.5, 34, 30.5, 180, 50); // the islands joined again: the seams restored with him
            b3bHover(p, true);
            b3aMobLootBack(p);
        });
    }

    /**
     * The Great Rush's last act (decision K): a Great Rush started for the camera at a Trial Altar on the stage (every rush
     * open: b2bGrant with the regional wins and his kill; its seals given), its arrivals of 100 ticks and pauses of 40;
     * each of its ten colosseum bosses noted dead and taken away as it comes, as B2b's pause shot does (no death scene;
     * each step takes the boss that came during the step before: eleven steps for ten bosses); the last pause's bar in the
     * colosseum before the move ("Next: First Ascendant · 2 s", HUD); after it the run moves into a Zenith arena: its
     * arrival about 50 ticks in (HUD: the bar "The Zenith: First Ascendant · 3 s", across the change of dimension); then
     * his veterans' intro there (a rush boss's) with line 1 under its card, as it fades in, at full strength and as it
     * fades out (HUD); the run ended after it.
     */
    private static void b3bGreatRush() {
        step(40, "hud_b3b_rush_setup", 0, 20, CameraType.FIRST_PERSON, p -> {
            cmd(p, "tick unfreeze");
            client(() -> Minecraft.getInstance().setScreen(null)); // the chapter's
            discardBosses(p);
            cmd(p, "execute in minecraft:overworld run tp @s 0.5 200 -0.5 0 20");
            b2bGrant(p, true);
            p.getInventory().add(new net.minecraft.world.item.ItemStack(com.celestialascent.boss.ascension.AscensionItems.SEAL.get(), Rush.GREAT.seals()));
            p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
            p.getAbilities().invulnerable = true;
            p.onUpdateAbilities();
            p.server.overworld().setBlock(B3A_ALTAR, TrialItems.TRIAL_ALTAR.get().defaultBlockState(), 3);
            TrialRun run = TrialStart.tryStart(p, GlobalPos.of(net.minecraft.world.level.Level.OVERWORLD, B3A_ALTAR),
                    p.server.getLevel(Travel.TRIAL), Rush.GREAT, AscensionTier.I, TrialArena.Grid.DEFAULT, B3B_RUSH);
            com.mojang.logging.LogUtils.getLogger().info("[Showcase] b3b: the Great Rush started: {}, its Zenith {}", run != null,
                    run == null ? null : run.next());
        });
        for (int i = 0; i < 10; i++) {
            step(i == 0 ? B3B_RUSH.arrival() + 10 : B3B_RUSH.pause() + 10, "b3b_rush_boss_" + i, 0, 0, CameraType.FIRST_PERSON, Showcase::b3bRushTake);
        }
        // The Void Sovereign, the colosseum's last, taken; the pause's bar before the move, in the colosseum.
        step(B3B_PAUSE_SHOT, "hud_b3b_rush_before_move", 180, 0, CameraType.FIRST_PERSON, Showcase::b3bRushTake);
        step(B3B_RUSH.pause() + 1 - B3B_PAUSE_SHOT + B3B_ZENITH_SHOT, "hud_b3b_rush_zenith", 180, 0, CameraType.FIRST_PERSON,
                p -> b3bRushLog(p, "the last pause"));
        int[] at = B3B_RUSH_INTRO;
        String[] names = {"hud_b3b_rush_intro_in", "hud_b3b_rush_intro", "hud_b3b_rush_intro_out"};
        for (int j = 0; j < at.length; j++) {
            // His intro begins on his first step, the tick after the arrival's end.
            int wait = j == 0 ? B3B_RUSH.arrival() - B3B_ZENITH_SHOT + 1 + at[0] : at[j] - at[j - 1];
            boolean first = j == 0;
            step(wait, names[j], 180, 0, CameraType.FIRST_PERSON, p -> {
                if (first) b3bRushLog(p, "the last act");
            });
        }
        step(20, "b3b_rush_end", 0, 0, CameraType.FIRST_PERSON, p -> {
            TrialRun run = b2bRun(p);
            if (run == null) return;
            TrialFlow.end(p.server, run);
            TrialFlow.returnToAltar(p, run.altar());
            p.server.overworld().setBlock(B3A_ALTAR, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
        });
    }

    /** The camera's rush: its boss now, if one stands, noted dead as its death event would note it and taken away. */
    private static void b3bRushTake(ServerPlayer p) {
        TrialRun run = b2bRun(p);
        ServerLevel level = run == null ? null : p.server.getLevel(run.level());
        CelestialBoss b = level == null ? null : run.currentBoss(level);
        if (b == null || b.isRemoved()) return;
        TrialFlow.onBossDeath(b);
        b.discard();
    }

    /** The camera's rush as its shot before showed it ({@code what}): its arena, phase and next boss, its bar, the camera's level. */
    private static void b3bRushLog(ServerPlayer p, String what) {
        TrialRun run = b2bRun(p);
        com.mojang.logging.LogUtils.getLogger().info("[Showcase] b3b: {}: arena {}, phase {}, next boss {}, the bar \"{}\" shown {} to the camera {}; the camera in {}",
                what, run == null ? null : run.arena().kind(), run == null ? null : run.phase(),
                run == null ? null : run.phase() == TrialRun.Phase.PAUSE ? run.nextBossType() : run.bossType(),
                run == null ? null : run.bar().getName().getString(), run != null && run.bar().isVisible(),
                run != null && run.bar().getPlayers().contains(p), p.level().dimension().location());
    }

    /** {@link #b3aAim}, the camera hovering there ({@link #b3bHover}). */
    private static void b3bAim(ServerPlayer p, double dx, double dy, double dz, double tx, double ty, double tz) {
        b3aAim(p, dx, dy, dz, tx, ty, tz);
        b3bHover(p, true);
    }

    /**
     * The camera {@code dist} before him at his feet's height, looking at the point 2 under his feet, hovering there
     * ({@link #b3bHover}): the giant (some 10 high with his halo) stands in the screen's upper half, above a scene's card.
     */
    private static void b3bBelow(ServerPlayer p, FirstAscendant k, double dist) {
        double yaw = Math.toRadians(k.getYRot());
        b3aEyeAt(p, k.getX() - Math.sin(yaw) * dist, k.getY(), k.getZ() + Math.cos(yaw) * dist, k.getX(), k.getY() - 2, k.getZ());
        b3bHover(p, true);
    }

    /** Puts the giant over his home (C) at his hover height, facing south, still. */
    private static void b3bHome(FirstAscendant k) {
        BlockPos c = k.home();
        k.moveTo(c.getX() + 0.5, c.getY() + com.celestialascent.ascendant.finale.FinaleMotion.HOVER_HEIGHT, c.getZ() + 0.5, 0, 0);
        k.setYHeadRot(0);
        k.setYBodyRot(0);
        k.setDeltaMovement(Vec3.ZERO);
    }

    /** {@link #b3aFront}, the camera hovering there ({@link #b3bHover}). */
    private static void b3bFront(ServerPlayer p, FirstAscendant k, double dist, double up) {
        b3aFront(p, k, dist, up);
        b3bHover(p, true);
    }

    /**
     * The camera hovers where a shot put it ({@code on}): no gravity, its motion stopped. A survival camera (his ascent's,
     * bound to the ground, unhurtable) would fall from every spot above the floor before its shot; the flag reaches its
     * client with the player's data, and the integrated server allows flight. Off again after each ascent.
     */
    private static void b3bHover(ServerPlayer p, boolean on) {
        p.setNoGravity(on);
        p.setDeltaMovement(Vec3.ZERO);
        p.hurtMarked = true;
    }

    /**
     * The stage, the start, the arrival and the intro card (decisions I, D4, G): one ascent per language. {@code prefix}:
     * the shots' and the log's name (b3a, b3b).
     */
    private static void b3aArrival(String prefix, String suffix) {
        // The stage: the Ascension Altar on quartz, the camera north of it facing it, in survival (the sigil is paid) but
        // unhurtable, a Zenith Sigil in its hand; the Void Sovereign's kill (who may ascend), not the knight's (his full
        // intro with its card).
        STEPS.add(new Step(40, p -> {
            cmd(p, "tick unfreeze");
            b2aTake(p);
            p.getInventory().clearContent(); // the English ascent's payout gone (b2aTake kept the player's own inventory at its first call)
            discardBosses(p);
            cmd(p, "execute in minecraft:overworld run tp @s 0.5 200 -0.5 0 20");
            cmd(p, "kill @e[type=!minecraft:player]");
            cmd(p, "fill -24 200 -12 24 212 24 minecraft:air");
            cmd(p, "fill -24 199 -12 24 199 24 minecraft:smooth_quartz");
            cmd(p, "time set 6000");
            b3aGrant(p);
            p.server.overworld().setBlock(B3A_ALTAR, com.celestialascent.abyss.Abyss.ASCENSION_ALTAR.get().defaultBlockState(), 3);
            p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
            p.getAbilities().invulnerable = true; // his blows leave the camera be
            p.onUpdateAbilities();
            p.getInventory().setItem(p.getInventory().selected,
                    new net.minecraft.world.item.ItemStack(com.celestialascent.ascendant.Ascendant.ZENITH_SIGIL.get()));
            p.inventoryMenu.broadcastChanges();
            client(() -> {
                Minecraft.getInstance().gameRenderer.setRenderHand(true);
                if (suffix.equals("_de")) {
                    if (languageBefore == null) languageBefore = Minecraft.getInstance().options.languageCode;
                    language("de_de");
                }
            });
        }, "hud_" + prefix + "_setup" + suffix, 0, 20, CameraType.FIRST_PERSON));
        // The start, as the altar's use with a sigil starts it: the camera lands on the pad facing the throne; the Zenith's
        // bar counts down to the knight ("The First Ascendant · 4 s"), the bound sky's line on the action bar. No hand in
        // the Zenith's shots (given back at the end). The dev-world checks go to the log.
        step(B3A_ARRIVAL_SHOT, "hud_" + prefix + "_arrival" + suffix, 180, 0, CameraType.FIRST_PERSON, p -> {
            client(() -> Minecraft.getInstance().gameRenderer.setRenderHand(false));
            var log = com.mojang.logging.LogUtils.getLogger();
            ServerLevel zenith = p.server.getLevel(Travel.ZENITH);
            log.info("[Showcase] " + prefix + ": the Zenith is loaded: {}", zenith != null);
            TrialRun run = com.celestialascent.zenith.ZenithStart.start(p, B3A_ALTAR);
            if (run == null) {
                log.warn("[Showcase] " + prefix + ": the ascent did not start (the refusal is on the action bar)");
                return;
            }
            log.info("[Showcase] " + prefix + ": the ascent started: kind {}, arena {} at {}; the sigil paid: {}", run.kind(), run.arena().kind(),
                    run.centre(), p.getInventory().countItem(com.celestialascent.ascendant.Ascendant.ZENITH_SIGIL.get()) == 0);
            if (zenith == null) return;
            log.info("[Showcase] " + prefix + ": the Zenith's sky: effects {}, fixed time {}, sky light {}; starry sky for the weapons {}, the Stellar set {}; the camera in {} at {}",
                    zenith.dimensionType().effectsLocation(), zenith.dimensionType().fixedTime(), zenith.dimensionType().hasSkyLight(),
                    com.celestialascent.weapons.WeaponAbilities.starrySky(zenith), com.celestialascent.stars.StellarAbilities.underNightSky(p),
                    p.level().dimension().location(), p.position());
        });
        // He rises from the throne on the dais: his intro, 50 ticks in (the card "FIRST ASCENDANT" over "Fallen Crown of
        // the Four Realms"); the camera a few steps up the south island. The bound sky checked on the camera (survival).
        step(B3A_ARRIVAL - B3A_ARRIVAL_SHOT + B3A_CARD, "hud_" + prefix + "_intro" + suffix, 180, -2, CameraType.FIRST_PERSON, p -> {
            b2bLook(p, 0.5, 0, 12.5, 180, -2);
            var flight = p.getAttribute(net.neoforged.neoforge.common.NeoForgeMod.CREATIVE_FLIGHT);
            com.mojang.logging.LogUtils.getLogger().info("[Showcase] " + prefix + ": the sky bound on the camera: {} (the modifier {}, may fly {})",
                    com.celestialascent.ascendant.SkyBinding.bound(p),
                    flight != null && flight.getModifier(com.celestialascent.ascendant.SkyBinding.MODIFIER) != null, p.getAbilities().mayfly);
        });
    }

    /** His fight on the throne, in English: the camera creative and flying, so neither he nor his echoes target it. */
    private static void b3aTour() {
        // The intro over, the knight on his home (the middle) facing south; his realm's beats and echoes free to come.
        step(20, "b3a_tour_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
            b2aMode(p);
            FirstAscendant k = b3aKnight(p);
            if (k == null) return;
            if (k.inScene()) k.skipIntro();
            k.quiet(false);
            b3aHome(k);
        });
        for (int r = 0; r < B3A_REALMS.length; r++) {
            int realm = r;
            String key = B3A_REALMS[r];
            if (r > 0) {
                // A push past the threshold: his realm torn down, the TRANSITION (70 ticks) with its card, 35 ticks in. The
                // stage change's shockwave (on his next AI step) throws every player within some 8.5 of him away, a
                // creative flier too: the camera is framed only after it, 7 before him, its motion stopped.
                step(B3A_PUSH_TICKS, "b3a_transition_" + key + "_push", 0, 0, CameraType.FIRST_PERSON, p -> {
                    cmd(p, "tick unfreeze");
                    b3aClearStands(p);
                    FirstAscendant k = b3aKnight(p);
                    if (k == null) return;
                    k.quiet(false); // the next realm brings its echoes
                    b3aHome(k);
                    k.setHealth(k.getMaxHealth() * B3A_PUSH[realm - 1]);
                });
                step(B3A_CARD_SHOT - B3A_PUSH_TICKS, "hud_b3a_transition_" + key, 0, 0, CameraType.FIRST_PERSON, p -> {
                    FirstAscendant k = b3aKnight(p);
                    // The camera's distance to him before the reframe (the server's view of a client's motion says nothing).
                    com.mojang.logging.LogUtils.getLogger().info("[Showcase] b3a: the push into realm {}: his TRANSITION runs {}, the camera {} from him",
                            realm, k != null && k.inScene(), k != null ? String.format(java.util.Locale.ROOT, "%.1f", p.distanceTo(k)) : "-");
                    p.setDeltaMovement(Vec3.ZERO);
                    p.hurtMarked = true;
                    if (k != null) b3aFront(p, k, 7, 2.5);
                });
            }
            // The realm from above the rim across from its gate, inside the run's box, after its floor's spread: its floor,
            // its lamp lit on the far rim, the echoes it brought. Before his first beam, holes or constellation (40 ticks
            // in or later); the Stars sky faded by then.
            step(r == 0 ? 40 : B3A_REALM_SHOT, "b3a_realm_" + key, 0, 50, CameraType.FIRST_PERSON, p -> {
                cmd(p, "tick unfreeze");
                b3aRealmView(p, realm);
            });
            // Up close at his crown's height: the gem of his realm lit, his realm's idle. His scheduled beats held from here,
            // so the shots below show only what they force.
            step(20, "b3a_knight_" + key, 0, 0, CameraType.FIRST_PERSON, p -> {
                if (realm == FirstAscendant.STARS) client(() -> com.mojang.logging.LogUtils.getLogger().info(
                        "[Showcase] b3a: the star field in the Stars realm: {} (StarsSky.DIM {})", ZenithSky.factor(),
                        com.celestialascent.ascendant.StarsSky.DIM));
                FirstAscendant k = b3aKnight(p);
                if (k == null) return;
                k.quiet(true);
                b3aHome(k);
                b3aFront(p, k, 4.5, 2.6);
            });
            // One of its echoes beside him, held still, up close: its realm's tint, translucent, its glow in that colour.
            // After his close-up, which leaves him settled facing the camera (a client keeps a still mob's body up to 75
            // degrees off its head until it settles). The realm's echoes go at its first signature shot.
            step(8, "b3a_echo_" + key, 0, 0, CameraType.FIRST_PERSON, p -> b3aEcho(p));
            switch (realm) {
                case 0 -> b3aBlades();
                case 1 -> b3aBeam();
                case 2 -> b3aConstellation();
                default -> b3aVoid();
            }
            for (String id : b3aMoves(realm)) b3aAttack(id);
            if (realm == 0) b3aFizzle(); // in the Elements realm (case 0 above)
        }
        b3aDeath();
    }

    /** The moves of a realm phase: the base kit with the Elements' pair in the first, then each realm's own pair. */
    private static List<String> b3aMoves(int realm) {
        return switch (realm) {
            case 0 -> {
                List<String> moves = new ArrayList<>(FirstAscendant.BASE_KIT);
                moves.addAll(com.celestialascent.ascendant.realm.ElementsRealm.ELEMENTS_MOVES);
                yield moves;
            }
            case 1 -> com.celestialascent.ascendant.realm.EnderRealm.ENDER_MOVES;
            case 2 -> com.celestialascent.ascendant.realm.StarsRealm.STARS_MOVES;
            default -> com.celestialascent.ascendant.realm.VoidRealm.VOID_MOVES;
        };
    }

    /** Realm {@code r} from 34 over the rim across from its gate, looking over the throne to its gate and its lamp. */
    private static void b3aRealmView(ServerPlayer p, int r) {
        Direction gate = com.celestialascent.zenith.Realm.byPhase(r).gate();
        b3aFeetAt(p, 0.5 - 30 * gate.getStepX(), 34, 0.5 - 30 * gate.getStepZ(), gate.toYRot(), 50);
    }

    /**
     * One echo of his standing realm beside him (spec §2.2, decision E10), held still (no AI: it goes with the realm's
     * echoes at the next shot, {@link #b3aSendEchoesOff}) so it stands where it is put, facing the camera: on his left as
     * the camera sees him, a wraith at its flying height; the camera in front of both.
     */
    private static void b3aEcho(ServerPlayer p) {
        FirstAscendant k = b3aKnight(p);
        if (k == null) return;
        k.quiet(true);
        b3aHome(k);
        List<net.minecraft.world.entity.LivingEntity> echoes = com.celestialascent.ascendant.Echoes.of(k);
        com.mojang.logging.LogUtils.getLogger().info("[Showcase] b3a: echoes of realm {}: {}", k.phase(),
                echoes.stream().map(e -> BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getPath()).toList());
        BlockPos c = k.home();
        double cx = c.getX() + 0.5, cz = c.getZ() + 0.5;
        double camX = cx + 1.3, camY = c.getY() + 2.2, camZ = cz + 7.0;
        if (!echoes.isEmpty()) {
            var e = echoes.getFirst();
            double x = cx + 2.6, z = cz + 1.2, y = c.getY() + (e instanceof com.celestialascent.abyss.VoidWraith ? 1.5 : 0);
            float yaw = (float) Math.toDegrees(Math.atan2(-(camX - x), camZ - z));
            if (e instanceof net.minecraft.world.entity.Mob m) m.setNoAi(true);
            e.moveTo(x, y, z, yaw, 0);
            e.setYHeadRot(yaw);
            e.setYBodyRot(yaw);
            e.setDeltaMovement(Vec3.ZERO);
        }
        b3aEyeAt(p, camX, camY, camZ, cx + 1.3, c.getY() + 1.4, cz + 0.6);
    }

    /**
     * The Elements realm's blade in each of its four elements (spec §2.2 phase 1): the knight up close at his sword's height,
     * his realm let go for each shot, so its tick shows the element's colour at his blade.
     */
    private static void b3aBlades() {
        for (com.celestialascent.ascendant.realm.ElementsRealm.Element e : com.celestialascent.ascendant.realm.ElementsRealm.Element.values()) {
            step(15, "b3a_blade_" + e.name().toLowerCase(java.util.Locale.ROOT), 0, 0, CameraType.FIRST_PERSON, p -> {
                if (e.ordinal() == 0) b3aSendEchoesOff(p);
                FirstAscendant k = b3aKnight(p);
                if (k == null) return;
                k.quiet(false);
                k.forceElement(e);
                b3aHome(k);
                b3aFront(p, k, 4, 1.6);
            });
        }
    }

    /**
     * The Ender realm's pylon beam (spec §2.2 phase 2): from the east pylon at a stand in the open, frozen halfway through
     * its warning (the line), then two ticks after it fires (the beam and its afterglow), seen from behind the stand.
     */
    private static void b3aBeam() {
        step(15, "b3a_ender_beam_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
            cmd(p, "tick unfreeze");
            b3aSendEchoesOff(p);
            b3aStand(p, 6, 8);
            b3aAim(p, 4.5, 5, 20.5, 20, 1, 2);
        });
        int warning = com.celestialascent.ascendant.realm.EnderRealm.BEAM_WARNING;
        step(warning + 15, "b3a_ender_beam_warning", 0, 0, CameraType.FIRST_PERSON, p -> {
            FirstAscendant k = b3aKnight(p);
            TrialRun run = b2bRun(p);
            if (k == null || run == null) return;
            BlockPos c = run.centre();
            int[] pylon = com.celestialascent.ascendant.realm.EnderRealm.PYLONS[0];
            Vec3 from = new Vec3(c.getX() + pylon[0] + 0.5, c.getY(), c.getZ() + pylon[1] + 0.5);
            Vec3 to = new Vec3(c.getX() + 6.5, c.getY(), c.getZ() + 8.5);
            k.beam(from, to.subtract(from).normalize());
            cmd(p, "tick freeze");
            cmd(p, "tick step " + warning / 2);
        });
        step(warning + 15, "b3a_ender_beam", 0, 0, CameraType.FIRST_PERSON, p -> cmd(p, "tick step " + (warning - warning / 2 + 2)));
    }

    /**
     * The Stars realm's constellation (spec §2.2 phase 3): its stars and lines from high above, halfway through its warning,
     * under the dimmed sky. A later one of the realm (its fifth: draw's n 4), whose lines have chords across its loop
     * (the first three are bare loops).
     */
    private static void b3aConstellation() {
        int warning = com.celestialascent.ascendant.realm.StarsRealm.CONSTELLATION_WARNING;
        step(15, "b3a_stars_constellation_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
            cmd(p, "tick unfreeze");
            b3aSendEchoesOff(p);
            b3aFeetAt(p, 0.5, 44, 22.5, 180, 62);
        });
        step(warning / 2 + 15, "b3a_stars_constellation", 180, 62, CameraType.FIRST_PERSON, p -> {
            FirstAscendant k = b3aKnight(p);
            if (k == null) return;
            k.constellation(com.celestialascent.ascendant.Constellation.draw(7L, 4), warning);
            cmd(p, "tick freeze");
            cmd(p, "tick step " + warning / 2);
        });
    }

    /**
     * The Void realm (spec §2.2 phase 4): two holes in the cracked outer ring, frozen 3 ticks after they open; then a
     * shadow: Verdict on a stand, frozen halfway between its slam and its shadow, the ring's shadow dark where the wave ran.
     */
    private static void b3aVoid() {
        int holeWarning = com.celestialascent.ascendant.realm.VoidRealm.HOLE_WARNING;
        step(15, "b3a_void_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
            cmd(p, "tick unfreeze");
            b3aSendEchoesOff(p);
            b3aFeetAt(p, 0.5, 20, 36.5, 180, 40);
        });
        step(holeWarning + 20, "b3a_void_holes", 180, 40, CameraType.FIRST_PERSON, p -> {
            FirstAscendant k = b3aKnight(p);
            TrialRun run = b2bRun(p);
            if (k == null || run == null) return;
            BlockPos c = run.centre();
            k.openHoles(List.of(c.offset(-12, 0, 21), c.offset(12, 0, 21))); // in the cracked ring, clear of the south gate
            cmd(p, "tick freeze");
            cmd(p, "tick step " + (holeWarning + 3));
        });
        step(15, "b3a_void_shadow_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
            cmd(p, "tick unfreeze");
            FirstAscendant k = b3aKnight(p);
            if (k == null) return;
            b3aHome(k);
            b3aStand(p, 0, 6);
            b3aFeetAt(p, 0.5, 18, 22.5, 180, 50);
        });
        step(B3A_FROZEN_WAIT, "b3a_void_shadow", 180, 50, CameraType.FIRST_PERSON, p -> {
            FirstAscendant k = b3aKnight(p);
            var stand = b3aTarget(p);
            if (k == null || stand == null) return;
            k.setTarget(stand);
            k.forceAttack("verdict", stand);
            cmd(p, "tick freeze");
            cmd(p, "tick step " + (k.attack("verdict").impactTick() + 1 + com.celestialascent.ascendant.realm.VoidRealm.SHADOW_DELAY / 2));
        });
    }

    /**
     * One attack of his frozen at its impact (LANE-GUIDE §7: the timing from the boss), at a stand 6 blocks in front of him,
     * seen from a three-quarter view at a little over a player's eye height, in two frames: on the tick before the blow,
     * his windup's end with its warnings full (a warning drawn for the windup goes with the impact's tick, so a frame
     * after it would show none), then {@link #B3A_HIT_STEPS} ticks on, the blow landed ({@code _hit}).
     */
    private static void b3aAttack(String id) {
        // Starfall marks its circles under the players near him who are no creative (StarsRealm.markStarfall), never under
        // a stand: its target is the camera player itself, in survival and unhurtable, standing 7 before him and facing him,
        // seen from behind (third person), its circle round its feet.
        boolean onCamera = id.equals("starfall");
        CameraType camera = onCamera ? CameraType.THIRD_PERSON_BACK : CameraType.FIRST_PERSON;
        step(15, "b3a_attack_" + id + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
            cmd(p, "tick unfreeze");
            b2aMode(p); // creative again after the starfall's survival
            FirstAscendant k = b3aKnight(p);
            if (k == null) return;
            k.quiet(true);
            b3aHome(k);
            if (onCamera) {
                b3aClearStands(p);
                b3aFeetAt(p, 0.5, 0, 7.5, 180, 22);
            } else {
                b3aStand(p, 0, 6);
                b3aAim(p, -8.5, 3.5, 11.5, 0.5, 1.5, 3);
            }
        });
        step(B3A_FROZEN_WAIT, "b3a_attack_" + id, 0, 0, camera, p -> {
            FirstAscendant k = b3aKnight(p);
            net.minecraft.world.entity.LivingEntity target = onCamera ? p : b3aTarget(p);
            if (k == null || target == null) return;
            if (onCamera) {
                p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
                p.getAbilities().invulnerable = true; // his stars leave the camera be
                p.onUpdateAbilities();
                b3aFeetAt(p, 0.5, 0, 7.5, 180, 22);
            }
            k.setTarget(target);
            k.forceAttack(id, target);
            cmd(p, "tick freeze");
            cmd(p, "tick step " + k.attack(id).impactTick());
        });
        step(10, "b3a_attack_" + id + "_hit", 0, 0, camera, p -> cmd(p, "tick step " + B3A_HIT_STEPS));
    }

    /**
     * A Verdict that fizzles (its landing checked again at the impact): a stand 12 blocks before him, so he leaps the 8 of
     * his reach towards it; a column of cobblestone put on that landing in the windup, so his body no longer fits there.
     * Frozen on the tick before the blow (the warning full round the column), then the impact: no slam and no ring hit, he
     * still stands at home in his gold dust ({@code _hit}).
     */
    private static void b3aFizzle() {
        step(15, "b3a_verdict_fizzle_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
            cmd(p, "tick unfreeze");
            FirstAscendant k = b3aKnight(p);
            if (k == null) return;
            k.quiet(true);
            b3aHome(k);
            b3aStand(p, 0, 12);
            b3aAim(p, -9.5, 4.5, 13.5, 0.5, 1, 5);
        });
        step(B3A_FROZEN_WAIT, "b3a_verdict_fizzle", 0, 0, CameraType.FIRST_PERSON, p -> {
            FirstAscendant k = b3aKnight(p);
            var stand = b3aTarget(p);
            if (k == null || stand == null) return;
            k.setTarget(stand);
            k.forceAttack("verdict", stand);
            Vec3 landing = k.pendingLanding();
            if (landing != null) {
                BlockPos at = BlockPos.containing(landing);
                for (int y = 0; y < 3; y++) {
                    p.serverLevel().setBlock(at.above(y), net.minecraft.world.level.block.Blocks.COBBLESTONE.defaultBlockState(), 3);
                    b3aPlaced.add(at.above(y));
                }
            }
            cmd(p, "tick freeze");
            cmd(p, "tick step " + k.attack("verdict").impactTick());
        });
        step(10, "b3a_verdict_fizzle_hit", 0, 0, CameraType.FIRST_PERSON, p -> cmd(p, "tick step " + B3A_HIT_STEPS));
        step(5, "b3a_verdict_fizzle_cleanup", 0, 0, CameraType.FIRST_PERSON, p -> {
            cmd(p, "tick unfreeze");
            b3aTakePlaced(p);
            b3aClearStands(p);
        });
    }

    /**
     * His death in his ascended form (loaded as his break leaves him, as ZenithTestKit.defeat), his DEATH scene and his
     * loot; the return; the throne after.
     */
    private static void b3aDeath() {
        step(40, "b3a_death", 0, 0, CameraType.FIRST_PERSON, p -> {
            cmd(p, "tick unfreeze");
            b3aClearStands(p);
            FirstAscendant k = b3aKnight(p);
            if (k == null) return;
            b3aHome(k);
            // 7 before him (he faces south), aimed at his feet: he stands above the scene's card, which holds most of it.
            b3aEyeAt(p, k.getX(), k.getY() + 2.2, k.getZ() + 7, k.getX(), k.getY() + 0.3, k.getZ());
            // As ZenithTestKit.defeat: B1's safety net off for the blow, whose share (all he had left) is the camera's loot
            // share.
            k.retune(com.celestialascent.boss.difficulty.BossTuning.legacy().withPerPlayer(0));
            var mobLoot = p.server.getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_DOMOBLOOT);
            if (b3aMobLootBefore == null) b3aMobLootBefore = mobLoot.get();
            mobLoot.set(true, p.server); // his payout at the scene's end is a loot drop; given back after it
            // As the break leaves him (as ZenithTestKit.ascended does), then a blow at 4 %: his death in stage 5.
            k.ascendNow();
            k.setHealth(k.getMaxHealth() * 0.04f);
            for (int i = 0; i < 3 && !k.isDeadOrDying(); i++) {
                k.invulnerableTime = 0;
                k.hurt(p.damageSources().playerAttack(p), 1e6f);
            }
        });
        // Late in his DEATH scene, its card gone: kneeling over his planted blade.
        step(70, "b3a_death_kneel", 0, 0, CameraType.FIRST_PERSON, p -> {});
        // After his DEATH scene (140 ticks) and the payout: the Spark in the camera's hotbar, the return on the action bar.
        // The payout unlocks recipes, whose toast would cover the shot: a step's start clears the toasts, so the shot is a
        // step of its own after the payout (some 15 ticks after it), long enough for the client to draw its HUD again.
        step(45, "b3a_return_wait", 180, 0, CameraType.FIRST_PERSON, p -> b3aFeetAt(p, 0.5, 0, 14.5, 180, 0));
        step(5, "hud_b3a_return", 180, 0, CameraType.FIRST_PERSON, p -> client(() -> Minecraft.getInstance().getToasts().clear()));
        // The throne after the fight, as before it: the Void realm's cracks gone, every lamp dark, no echo left.
        step(20, "b3a_zenith_after", 180, 50, CameraType.FIRST_PERSON, p -> {
            b3aFeetAt(p, 0.5, 34, 30.5, 180, 50);
            TrialRun run = b2bRun(p);
            com.mojang.logging.LogUtils.getLogger().info(
                    "[Showcase] b3a: after the payout: the run {}, the camera active {}, a winner {}, inside {}; Sparks in its inventory {}, owed {}",
                    run == null ? null : run.phase(), run != null && run.isActive(p.getUUID()), run != null && run.winners().contains(p.getUUID()),
                    run != null && run.arena().inside(p.position()),
                    p.getInventory().countItem(com.celestialascent.ascendant.Ascendant.SPARK_OF_THE_FIRST.get()),
                    com.celestialascent.trial.PendingItems.get(p.server).of(p.getUUID()).size());
            b3aMobLootBack(p);
        });
    }

    /**
     * A hint on the HUD, in the German ascent after his card: hints go to the players near him who are not creative, so
     * the camera is still the arrival's survival camera (unhurtable). His intro cut short, his next AI step sets the
     * Elements realm up, and its first tick sends the blade's first hint ("blade_frost") to the action bar in the stage's
     * colour; the shot a little later, the line at full strength. The camera stays where the intro put it.
     */
    private static void b3aHint() {
        step(B3A_HINT_SHOT, "hud_b3a_hint_de", 180, -2, CameraType.FIRST_PERSON, p -> {
            FirstAscendant k = b3aKnight(p);
            if (k == null) return;
            if (k.inScene()) k.skipIntro();
            b2bLook(p, 0.5, 0, 12.5, 180, -2);
        });
    }

    /**
     * Marked spots (spec §2.2 phase 2), in the German ascent after his hint (no text in the shot): with mob griefing off
     * the arena refuses every change, so the Ender realm raises nothing and both pylons fire from marked spots, each shown
     * by its column of END_ROD light; its gate's lamp, the throne's own signal of his realm, is lit all the same
     * (ArenaEdits.signal). A push past the Elements' threshold: the Elements realm the hint set up is torn down, the Ender
     * realm set up after the TRANSITION; the east spot seen from the throne's middle ground, its gate and lamp behind it.
     * The rule is given back after the shot.
     */
    private static void b3aMarked() {
        step(20, "b3a_marked_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
            b2aMode(p);
            FirstAscendant k = b3aKnight(p);
            if (k == null) return;
            var rule = p.server.getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_MOBGRIEFING);
            if (b3aGriefingBefore == null) b3aGriefingBefore = rule.get();
            rule.set(false, p.server);
            if (k.inScene()) k.skipIntro();
            b3aHome(k);
            k.setHealth(k.getMaxHealth() * B3A_PUSH[0]);
        });
        step(B3A_MARKS_SHOT, "b3a_ender_marked", 0, 0, CameraType.FIRST_PERSON, p -> b3aAim(p, 16.5, 3, 7.5, 24.5, 2.6, 0.5));
        // Logged after the shot (a step's action runs at its start): what the shot showed.
        step(5, "b3a_marked_cleanup", 0, 0, CameraType.FIRST_PERSON, p -> {
            FirstAscendant k = b3aKnight(p);
            com.mojang.logging.LogUtils.getLogger().info("[Showcase] b3a: the Ender realm stands: {}; marked spots: {}, {} (the arena allowed: {})",
                    k != null && k.realmUp() == 1, k != null && k.marked(0), k != null && k.marked(1), k != null && k.arena().allowed());
            b3aGriefingBack(p);
        });
    }

    /** Gives the doMobLoot rule back as {@link #b3aDeath} found it (nothing if it did not touch it). */
    private static void b3aMobLootBack(ServerPlayer p) {
        if (b3aMobLootBefore == null) return;
        p.server.getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_DOMOBLOOT).set(b3aMobLootBefore, p.server);
        b3aMobLootBefore = null;
    }

    /** Gives the mobGriefing rule back as {@link #b3aMarked} found it (nothing if it did not touch it). */
    private static void b3aGriefingBack(ServerPlayer p) {
        if (b3aGriefingBefore == null) return;
        p.server.getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_MOBGRIEFING).set(b3aGriefingBefore, p.server);
        b3aGriefingBefore = null;
    }

    /**
     * The ascent ends (the arena swept, his edits restored, its chunks let go, the slot free); the camera back beside the
     * altar. {@code prefix}: the shot's and the log's name (b3a, b3b).
     */
    private static void b3aEndRun(String prefix, String suffix) {
        step(40, prefix + "_end" + suffix, 0, 20, CameraType.FIRST_PERSON, p -> {
            cmd(p, "tick unfreeze");
            TrialRun run = b2bRun(p);
            if (run == null) return;
            TrialFlow.end(p.server, run);
            TrialFlow.returnToAltar(p, run.altar());
            com.mojang.logging.LogUtils.getLogger().info("[Showcase] " + prefix + ": the ascent ended; the camera in {} at {}, the sky bound: {}",
                    p.level().dimension().location(), p.position(), com.celestialascent.ascendant.SkyBinding.bound(p));
        });
    }

    /** The camera player's run's knight, or null (no run, or not yet on the dais). */
    private static FirstAscendant b3aKnight(ServerPlayer p) {
        TrialRun run = b2bRun(p);
        ServerLevel level = run == null ? null : p.server.getLevel(run.level());
        return level != null && run.currentBoss(level) instanceof FirstAscendant k ? k : null;
    }

    /** Puts the knight on his home (the arena's middle), facing south, still. */
    private static void b3aHome(FirstAscendant k) {
        BlockPos c = k.home();
        k.moveTo(c.getX() + 0.5, c.getY(), c.getZ() + 0.5, 0, 0);
        k.setYHeadRot(0);
        k.setYBodyRot(0);
        k.setDeltaMovement(Vec3.ZERO);
    }

    /** The camera {@code dist} blocks in front of the knight, {@code up} over his feet, looking at his chest. */
    private static void b3aFront(ServerPlayer p, FirstAscendant k, double dist, double up) {
        double yaw = Math.toRadians(k.getYRot());
        double x = k.getX() - Math.sin(yaw) * dist, z = k.getZ() + Math.cos(yaw) * dist;
        b3aEyeAt(p, x, k.getY() + up, z, k.getX(), k.getY() + k.getBbHeight() * 0.7, k.getZ());
    }

    /** The camera at C + (dx, dy, dz) of its run's arena, looking at C + (tx, ty, tz). */
    private static void b3aAim(ServerPlayer p, double dx, double dy, double dz, double tx, double ty, double tz) {
        TrialRun run = b2bRun(p);
        if (run == null) return;
        BlockPos c = run.centre();
        b3aEyeAt(p, c.getX() + dx, c.getY() + dy, c.getZ() + dz, c.getX() + tx, c.getY() + ty, c.getZ() + tz);
    }

    /**
     * The camera's EYE at (x, y, z) of its own level, looking at (tx, ty, tz) (as {@link #look}, in any level, but for the
     * eye: a teleport puts the feet there, so they go its eye height lower). {@link #b3aFeetAt} places the feet instead.
     */
    private static void b3aEyeAt(ServerPlayer p, double x, double y, double z, double tx, double ty, double tz) {
        double dx = tx - x, dy = ty - y, dz = tz - z;
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
        p.teleportTo(p.serverLevel(), x, y - p.getEyeHeight(), z, yaw, pitch);
        p.resetFallDistance();
        b3aFly(p);
    }

    /**
     * The camera's FEET at C + (dx, dy, dz) of its run's arena, turned to {@code yaw} and {@code pitch} ({@link #b2bLook}),
     * then hovering there ({@link #b3aFly}). {@link #b3aEyeAt} places the eye instead.
     */
    private static void b3aFeetAt(ServerPlayer p, double dx, double dy, double dz, float yaw, float pitch) {
        b2bLook(p, dx, dy, dz, yaw, pitch);
        b3aFly(p);
    }

    /**
     * A creative camera flies where it was just put (after the teleport, so its client is off the ground): it came into
     * the Zenith in survival and stood on the floor when it became creative, and a client stops a creative player's flight
     * on the ground (LocalPlayer.aiStep), so without this it would fall from every shot's spot. Nothing for a camera in
     * survival (the bound sky's shots).
     */
    private static void b3aFly(ServerPlayer p) {
        if (!p.isCreative()) return;
        p.getAbilities().mayfly = true;
        p.getAbilities().flying = true;
        p.onUpdateAbilities();
    }

    /**
     * After a realm's echoes were shown (its view, one beside him, his close-up), they go as they would at his realm's end
     * ({@link com.celestialascent.ascendant.Echoes#vanish}), so none stands in the warnings of the shots after.
     */
    private static void b3aSendEchoesOff(ServerPlayer p) {
        FirstAscendant k = b3aKnight(p);
        if (k != null) com.celestialascent.ascendant.Echoes.vanish(k);
    }

    /** A plain armor stand at C + (dx, 0, dz), facing north (his target); the one before it is removed. */
    private static void b3aStand(ServerPlayer p, double dx, double dz) {
        TrialRun run = b2bRun(p);
        if (run == null) return;
        b3aClearStands(p);
        ServerLevel level = p.serverLevel();
        BlockPos c = run.centre();
        var stand = net.minecraft.world.entity.EntityType.ARMOR_STAND.create(level);
        if (stand == null) return;
        stand.moveTo(c.getX() + dx + 0.5, c.getY(), c.getZ() + dz + 0.5, 180, 0);
        level.addFreshEntity(stand);
    }

    /** Every stand {@link #b3aStand} put up removed, and the knight's target with it (no attack of his own on it). */
    private static void b3aClearStands(ServerPlayer p) {
        TrialRun run = b2bRun(p);
        if (run == null) return;
        for (var old : p.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.decoration.ArmorStand.class,
                new net.minecraft.world.phys.AABB(run.centre()).inflate(40))) old.discard();
        FirstAscendant k = b3aKnight(p);
        if (k != null) k.setTarget(null);
    }

    /** The stand {@link #b3aStand} put up, or null. */
    private static net.minecraft.world.entity.decoration.ArmorStand b3aTarget(ServerPlayer p) {
        TrialRun run = b2bRun(p);
        if (run == null) return null;
        return p.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.decoration.ArmorStand.class,
                new net.minecraft.world.phys.AABB(run.centre()).inflate(40)).stream().findFirst().orElse(null);
    }

    /** The blocks the fizzle's shot put down, taken away again (air, as the throne had there). */
    private static void b3aTakePlaced(ServerPlayer p) {
        TrialRun run = b2bRun(p);
        ServerLevel level = run == null ? null : p.server.getLevel(run.level());
        if (level != null) for (BlockPos at : b3aPlaced) level.setBlock(at, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
        b3aPlaced.clear();
    }

    /**
     * For the shots: the Void Sovereign's kill (who may ascend) without the First Ascendant's (his full intro and card), his
     * highest tier as before the shots. The first call keeps what it changes; every call sets it again (the first ascent's
     * win records his kill). {@link #b3aGiveBack} gives it back.
     */
    private static void b3aGrant(ServerPlayer p) {
        ResourceLocation sovereign = ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "void_sovereign");
        ResourceLocation knight = ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "first_ascendant");
        if (b3aKillsBefore == null) {
            b3aKillsBefore = new ArrayList<>(Progress.get(p).kills());
            b3aTierBefore = AscensionProgress.highest(p, knight);
        }
        List<ResourceLocation> kills = new ArrayList<>(b3aKillsBefore);
        kills.remove(knight);
        if (!kills.contains(sovereign)) kills.add(sovereign);
        setKills(p, kills);
        AscensionProgress.set(p, knight, b3aTierBefore);
    }

    /** Gives back what {@link #b3aGrant}, {@link #b3aMarked} and {@link #b3aDeath} changed and takes the altar away (nothing if they changed nothing). */
    private static void b3aGiveBack(ServerPlayer p) {
        b3aGriefingBack(p);
        b3aMobLootBack(p);
        if (b3aKillsBefore == null) return;
        setKills(p, b3aKillsBefore);
        AscensionProgress.set(p, ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "first_ascendant"), b3aTierBefore);
        p.server.overworld().setBlock(B3A_ALTAR, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
        b3aKillsBefore = null;
        b3aTierBefore = null;
    }

    // ------------------------------------------------------------------ C1: stages IV and V, set bonuses 2.0

    /** The five sets of the C1 shots (titan pieces in one element, frost). */
    private static final String[][] C1_SETS = {{"titan", "frost"}, {"imperial", null}, {"stellar", null}, {"void", null}, {"ascendant", null}};

    /** The armour slots, helmet first: where c1Wear puts its pieces, and what the C1 cleanup empties. */
    private static final net.minecraft.world.entity.EquipmentSlot[] C1_SLOTS = {net.minecraft.world.entity.EquipmentSlot.HEAD,
            net.minecraft.world.entity.EquipmentSlot.CHEST, net.minecraft.world.entity.EquipmentSlot.LEGS, net.minecraft.world.entity.EquipmentSlot.FEET};
    /** Where the C1 station shots set their station: in front of the player at 0 200 0. */
    private static final BlockPos C1_STATION = new BlockPos(0, 200, 2);

    /** The player's own armour: a full set at a stage (titan pieces infused with one element each, helmet first). */
    static void c1Wear(ServerPlayer p, String set, int stage, String... elements) {
        String[] pieces = {"helmet", "chestplate", "leggings", "boots"};
        for (int i = 0; i < 4; i++) {
            net.minecraft.world.item.ItemStack s = new net.minecraft.world.item.ItemStack(BuiltInRegistries.ITEM.get(
                    ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, set + "_" + pieces[i])));
            s.set(com.celestialascent.evolution.Stages.STAGE.get(), stage);
            if (elements.length > 0) {
                s.set(com.celestialascent.titans.Titans.ELEMENT.get(), com.celestialascent.titans.Element.valueOf(elements[i % elements.length].toUpperCase(java.util.Locale.ROOT)));
            }
            p.setItemSlot(C1_SLOTS[i], s);
        }
    }

    /**
     * Three still husks (a zombie the sun does not burn) just behind the player of the ability shots, who stands at 0 200 -6
     * facing north: within 3 blocks of it, the Titan Stride's reach.
     */
    private static void c1Husks(ServerPlayer p) {
        for (int k = -1; k <= 1; k++) cmd(p, "summon husk " + (k * 1.8) + " 200 -4 {NoAI:1b,Rotation:[180f,0f],PersistenceRequired:1b}");
    }

    /** The Crown shot's second player while it is on the server ({@link #c1Ally} makes it, {@link #c1AllyGone} removes it). */
    private static ServerPlayer c1Ally;

    /**
     * A second player for the Crown shot, made as the GameTests make theirs (a ServerPlayer on a connection to nowhere,
     * placed through the player list): in the level's players, so the Crown counts it, and drawn on the client. Not a
     * FakePlayer, whose hits the Crown leaves alone. Its old copy goes first.
     */
    private static ServerPlayer c1Ally(ServerPlayer p) {
        c1AllyGone(p);
        var profile = new com.mojang.authlib.GameProfile(java.util.UUID.nameUUIDFromBytes("c1_crown_ally".getBytes(java.nio.charset.StandardCharsets.UTF_8)),
                "c1_crown_ally");
        var cookie = net.minecraft.server.network.CommonListenerCookie.createInitial(profile, false);
        ServerPlayer ally = new ServerPlayer(p.server, p.serverLevel(), profile, cookie.clientInformation());
        var connection = new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND);
        new io.netty.channel.embedded.EmbeddedChannel(connection);
        p.server.getPlayerList().placeNewPlayer(connection, ally, cookie);
        ally.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        c1Ally = ally;
        return ally;
    }

    /** The Crown shot's second player off the server again, if it is on. */
    private static void c1AllyGone(ServerPlayer p) {
        if (c1Ally != null && p.server.getPlayerList().getPlayer(c1Ally.getUUID()) == c1Ally) p.server.getPlayerList().remove(c1Ally);
        c1Ally = null;
    }

    /** The husks of the ability shots near the player. */
    private static List<net.minecraft.world.entity.monster.Zombie> c1Targets(ServerPlayer p) {
        return p.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.monster.Zombie.class, p.getBoundingBox().inflate(12));
    }

    /**
     * The camera player's body turned to {@code bodyYaw} on the client (client thread), the head and the view as they are:
     * within 50 degrees of the head a standing player's body stays where it is put (LivingEntity.tickHeadTurn). Logged with
     * the player's age, which turns the Four Seals' orbit 3 degrees a tick.
     */
    private static void c1Body(float bodyYaw, String shot) {
        var pl = Minecraft.getInstance().player;
        if (pl == null) return;
        pl.yBodyRot = bodyYaw;
        pl.yBodyRotO = bodyYaw;
        com.mojang.logging.LogUtils.getLogger().info("[Showcase] c1 {}: body yaw {}, head yaw {}, age {}", shot, bodyYaw, pl.getYHeadRot(), pl.tickCount);
    }

    /** Opens a station set in front of the player (as openGui does) with these stacks in its slots: the base first, then the materials. */
    private static void c1Station(ServerPlayer p, String block, net.minecraft.world.item.ItemStack... stacks) {
        cmd(p, "tp @s 0 200 0 0 30");
        station(p, C1_STATION, block, stacks);
    }

    /** Opens a station set at a block near the player, with these stacks in its slots. */
    static void station(ServerPlayer p, BlockPos at, String block, net.minecraft.world.item.ItemStack... stacks) {
        p.closeContainer();
        cmd(p, "clear @s");
        if (p.serverLevel().getBlockEntity(at) instanceof com.celestialascent.core.station.StationBlockEntity old) old.items.clearContent(); // no drop
        p.serverLevel().setBlockAndUpdate(at, BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, block)).defaultBlockState());
        if (p.serverLevel().getBlockEntity(at) instanceof com.celestialascent.core.station.StationBlockEntity st) {
            st.items.clearContent();
            for (int i = 0; i < stacks.length; i++) st.items.setItem(i, stacks[i]);
        }
        p.serverLevel().getBlockState(at).useWithoutItem(p.serverLevel(), p, new BlockHitResult(Vec3.atCenterOf(at), Direction.NORTH, at, false));
    }

    /** The mouse over the open station screen's first material slot (client thread): its ghost's tooltip and hover highlight. */
    private static void c1HoverFirstMaterial() {
        if (!(Minecraft.getInstance().screen instanceof StationScreen screen)) return;
        int[] slot = screen.getMenu().type.mats[0];
        b2bMouse(screen.getGuiLeft() + slot[0] + 8, screen.getGuiTop() + slot[1] + 8);
    }

    /**
     * C1: every set at stages III, IV and V, front and back, by day and at night (the stage V glow), the titan's four
     * elements at V, and the Void helmet's shard ring up close at two moments of its turn; the ten new set abilities on
     * the player (the Crown's spark from a second player's hit; the Four Seals at the chest, their orbit in world space
     * while the body turns, a spent seal's flash); a station's next cost (the ghosts, a slot's choices in turn, a ghost's
     * tooltip), the upgrade's reset warning and JEI's stage IV page; the weapons at stages III to V and the wall of every
     * sprite at every stage; the Codex's evolution, weapons and set stage pages in English and German, each anchor's
     * spread and the next (the paragraphs run on). Every shot is named c1_*, so -PshowcaseOnly="c1_.*" runs exactly these.
     * Each frame can be shot alone (-PshowcaseOnly with its name): what it shows is set up in its own step or in steps
     * without a shot before it, which run in every tour, never in another frame's step (in a whole tour a frame after
     * another keeps its timing).
     */
    private static void c1Shots() {
        // The stage: back in the Overworld over the platform first (its chunks load), then the platform cleared and laid in
        // deepslate, longer to the north, where the Imperial blink and the Void dash land.
        STEPS.add(new Step(60, p -> {
            cmd(p, "tick unfreeze");
            cmd(p, "gamemode creative");
            cmd(p, "execute in minecraft:overworld run tp @s 0 202 -8 0 0");
            p.getAbilities().flying = true;
            p.onUpdateAbilities();
        }, null, 0, 0, CameraType.FIRST_PERSON));
        step(40, null, 0, 0, "kill @e[type=!minecraft:player]", "fill -24 200 -32 24 212 -13 minecraft:air", "fill -24 200 -12 24 212 24 minecraft:air",
                "fill -24 199 -32 24 199 24 minecraft:polished_deepslate", "effect clear @s", "clear @s", "time set 6000", "weather clear", "tp @s 0 202 -8 0 0");
        // Every set at stages III, IV and V, front and back, by day and at night (the stage V glow)
        for (String time : new String[]{"6000", "18000"}) {
            String suffix = time.equals("6000") ? "" : "_night";
            for (String[] set : C1_SETS) {
                step(39, null, 0, 8, CLEAR, "time set " + time, stagedStand(-2.2, set[0], set[1], 3),
                        stagedStand(0, set[0], set[1], 4), stagedStand(2.2, set[0], set[1], 5), "tp @s 0 201.3 -8.6 0 8");
                step(1, "c1_armor_" + set[0] + "_345" + suffix, 0, 8);
                step(25, "c1_armor_" + set[0] + "_345_back" + suffix, 180, 8, "tp @s 0 201.3 -1.4 180 8");
            }
            // the titan's four elements at stage V
            step(40, "c1_armor_titan_elements_5" + suffix, 0, 8, CLEAR, "time set " + time, stagedStand(-3.3, "titan", "frost", 5),
                    stagedStand(-1.1, "titan", "tide", 5), stagedStand(1.1, "titan", "storm", 5), stagedStand(3.3, "titan", "magma", 5),
                    "tp @s 0 201.3 -9.4 0 8");
        }
        // The Void helmet's spinning shard ring up close, from behind, 2 blocks off and a little above it (the ring passes
        // through the crown's shards on purpose), at two moments 4 ticks apart: the ring turns once in 3 s, 24 degrees in
        // 4 ticks, about half the 45 degrees between two shards.
        step(29, null, 142.4f, 6, CLEAR, "time set 6000", stagedStand(0, "void", null, 5), "tp @s 1.22 200.38 -3.42 142.4 6");
        step(1, "c1_armor_void_ring_1", 142.4f, 6);
        step(4, "c1_armor_void_ring_2", 142.4f, 6, "tp @s 1.22 200.38 -3.42 142.4 6");
        // The ten abilities, each on the player (third person, from the front), by day but for the Four Seals
        step(20, null, 0, 0, CLEAR, "time set 6000", "gamemode survival", "effect give @s minecraft:resistance 600 4 true", "tp @s 0 200 -6 180 10");
        step(30, null, 0, 0, CameraType.THIRD_PERSON_FRONT, p -> {
            c1Wear(p, "titan", 4, "frost", "tide", "storm", "magma");
            c1Husks(p);
        });
        step(4, "c1_ability_titan_stride", 180, 10, CameraType.THIRD_PERSON_FRONT, p -> {
            p.setSprinting(true);
            p.causeFallDamage(1.25f, 1f, p.damageSources().fall()); // a sprinting jump's landing (LivingFallEvent)
        });
        step(6, "c1_ability_primal_force", 180, 10, CameraType.THIRD_PERSON_FRONT, p -> {
            c1Wear(p, "titan", 5, "frost", "tide", "storm", "magma");
            com.celestialascent.armor.ArmorSets.onKey(p, 1);
        });
        step(20, null, 0, 0, CameraType.THIRD_PERSON_FRONT, p -> {
            cmd(p, CLEAR);
            cmd(p, "effect clear @s minecraft:resistance"); // a hit must land from here on (the Daylight Stars come from one)
            cmd(p, "tp @s 0 200 -6 180 10");
            c1Wear(p, "imperial", 4);
            c1Husks(p);
            for (var z : c1Targets(p)) z.setTarget(p);
        });
        step(3, null, 0, 0, CameraType.THIRD_PERSON_FRONT, p -> {
            p.setXRot(13); // the floor about 7 blocks ahead: the image stays at the start, the player lands beyond it
            com.celestialascent.armor.ArmorSets.onKey(p, 0);
            p.setXRot(10);
        });
        // the view turned 35 degrees and raised (the camera in front of the face goes up): the image at the blink's start
        // no longer stands hidden right behind the player
        step(6, "c1_ability_afterimage", 145, -15, CameraType.THIRD_PERSON_FRONT, p -> cmd(p, "tp @s ~ ~ ~ 145 -15"));
        step(14, "c1_ability_imperial_command", 180, 10, CameraType.THIRD_PERSON_FRONT, p -> {
            c1Wear(p, "imperial", 5);
            com.celestialascent.armor.ArmorSets.onKey(p, 1);
        });
        step(20, null, 0, 0, CameraType.THIRD_PERSON_FRONT, p -> {
            cmd(p, CLEAR);
            cmd(p, "tp @s 0 200 -6 180 10");
            c1Wear(p, "stellar", 4);
            c1Husks(p);
        });
        step(7, "c1_ability_daylight_stars", 180, 10, CameraType.THIRD_PERSON_FRONT, p ->
                c1Targets(p).stream().findFirst().ifPresent(z -> p.hurt(p.damageSources().mobAttack(z), 1)));
        step(4, "c1_ability_supernova", 180, 10, CameraType.THIRD_PERSON_FRONT, p -> {
            c1Wear(p, "stellar", 5);
            com.celestialascent.armor.ArmorSets.onKey(p, 0);
        });
        step(20, null, 0, 0, CameraType.THIRD_PERSON_FRONT, p -> {
            cmd(p, CLEAR);
            cmd(p, "tp @s 0 200 -6 180 10");
            cmd(p, "effect give @s minecraft:resistance 600 4 true");
            c1Wear(p, "void", 4);
            c1Husks(p);
        });
        step(8, null, 0, 0, CameraType.THIRD_PERSON_FRONT, p -> {
            p.setXRot(-10);
            com.celestialascent.armor.ArmorSets.onKey(p, 0);
        });
        // the dash landed: the view turned and raised, so the rift at its start (and the husks it pulls) show beside the player
        step(5, "c1_ability_void_rift", 140, -25, CameraType.THIRD_PERSON_FRONT, p -> cmd(p, "tp @s ~ ~ ~ 140 -25"));
        step(11, null, 0, 0, CameraType.THIRD_PERSON_FRONT, p -> {
            cmd(p, "tp @s 0 200 -6 180 10");
            c1Wear(p, "void", 5);
            com.celestialascent.armor.ArmorSets.syncBonuses(p);
            p.removeEffect(net.minecraft.world.effect.MobEffects.DAMAGE_RESISTANCE);
            p.getPersistentData().getCompound(net.minecraft.world.entity.player.Player.PERSISTED_NBT_TAG).remove(com.celestialascent.abyss.VoidAbilities.SHROUD_KEY);
            p.hurt(p.damageSources().generic(), 1000);
        });
        step(1, "c1_ability_void_shroud", 180, 10, CameraType.THIRD_PERSON_FRONT, p -> {});
        step(18, "c1_ability_void_shroud_2", 180, 10, CameraType.THIRD_PERSON_FRONT, p -> {});
        // 40 ticks: the Void Rift (2 s, where the player stands again) is closed by the Crown's shot. The Shroud's 30 % of
        // the health made full again. The Crown's second player (c1Ally) joins here, beside the wearer on the right of the
        // view and clear of the husks' heads, facing the husk nearest it: the camera's client tracks and draws it by the shot.
        step(40, null, 0, 0, CameraType.THIRD_PERSON_FRONT, p -> {
            cmd(p, CLEAR);
            cmd(p, "tp @s 0 200 -6 180 10");
            p.setHealth(p.getMaxHealth());
            c1Wear(p, "ascendant", 4);
            c1Husks(p);
            ServerPlayer ally = c1Ally(p);
            Vec3 spot = p.position().add(-2.7, 0, 0.8);
            Vec3 husk = c1Targets(p).stream().map(net.minecraft.world.entity.Entity::position)
                    .min(java.util.Comparator.comparingDouble(at -> at.distanceToSqr(spot))).orElse(spot.add(0, 0, 1));
            float yaw = (float) Math.toDegrees(Math.atan2(-(husk.x - spot.x), husk.z - spot.z)); // facing the husk nearest it
            ally.teleportTo(p.serverLevel(), spot.x, spot.y, spot.z, yaw, 0);
            ally.setYHeadRot(yaw);
        });
        // The Crown: the second player hits the husk nearest it; the gold spark, a small crown, shows on the husk's head 5
        // ticks on, fully risen (sent under the wearer, whom the camera's client tracks).
        step(5, "c1_ability_crown", 180, 10, CameraType.THIRD_PERSON_FRONT, p -> {
            ServerPlayer ally = c1Ally;
            if (ally == null) return;
            var z = c1Targets(p).stream().min(java.util.Comparator.comparingDouble(t -> t.distanceToSqr(ally))).orElse(null);
            float factor = com.celestialascent.abyss.AscendantAbilities.crownFactor(ally.damageSources().playerAttack(ally));
            boolean hit = z != null && z.hurt(ally.damageSources().playerAttack(ally), 4);
            com.mojang.logging.LogUtils.getLogger().info("[Showcase] c1 c1_ability_crown: ally at {}, target {}, Crown x{}, hit {}, sends {}",
                    ally.position(), z == null ? null : z.position(), factor, hit, com.celestialascent.armor.PlayerFx.sentBy(p).size());
        });
        // The Four Seals at night: at the chest; then their orbit in world space, the view held while the body turns 45
        // degrees (the seals move on by the orbit's pace only, 18 degrees in the 6 ticks between the frames); then a husk's
        // blow spends one: its flash, and 8 ticks on three seals left.
        step(29, null, 0, 0, CameraType.THIRD_PERSON_FRONT, p -> {
            c1AllyGone(p);
            cmd(p, "time set 18000");
            cmd(p, "tp @s 0 200 -6 180 10");
            p.removeEffect(net.minecraft.world.effect.MobEffects.DAMAGE_RESISTANCE); // the husk's blow is a seal's to take
            c1Wear(p, "ascendant", 5);
        });
        step(1, "c1_ability_four_seals", 180, 10, CameraType.THIRD_PERSON_FRONT, p -> {});
        step(10, "c1_ability_four_seals_world_1", 180, 10, CameraType.THIRD_PERSON_FRONT, p -> client(() -> c1Body(180, "c1_ability_four_seals_world_1 (shot 10 ticks on)")));
        step(6, "c1_ability_four_seals_world_2", 180, 10, CameraType.THIRD_PERSON_FRONT, p -> client(() -> c1Body(135, "c1_ability_four_seals_world_2 (shot 6 ticks on)")));
        step(2, null, 0, 0, CameraType.THIRD_PERSON_FRONT, p -> {
            client(() -> c1Body(180, "c1_ability_four_seals_hit"));
            c1Targets(p).stream().findFirst().ifPresent(z -> p.hurt(p.damageSources().mobAttack(z), 5));
        });
        step(1, "c1_ability_four_seals_hit", 180, 10, CameraType.THIRD_PERSON_FRONT, p -> {});
        step(8, "c1_ability_four_seals_hit_2", 180, 10, CameraType.THIRD_PERSON_FRONT, p -> {});
        // The cleanup: the armour off, the platform's north extension gone (the later shots look past it), creative again
        step(10, null, 0, 0, CameraType.FIRST_PERSON, p -> {
            c1AllyGone(p);
            cmd(p, CLEAR);
            for (net.minecraft.world.entity.EquipmentSlot slot : C1_SLOTS) p.setItemSlot(slot, net.minecraft.world.item.ItemStack.EMPTY);
            cmd(p, "fill -24 199 -32 24 199 -13 minecraft:air");
            cmd(p, "gamemode creative");
            cmd(p, "effect clear @s");
            cmd(p, "time set 6000");
            p.getAbilities().flying = true;
            p.onUpdateAbilities();
        });
        // A station's next cost: an Imperial chestplate at stage III, ready, in the Imperial Forge with its material slots
        // empty: stage IV's cost dimmed with its counts, the splitter slot showing each listed boss's in turn (a second
        // frame a second later), then the mouse over that slot: the ghost's tooltip, the hover highlight over the ghost.
        STEPS.add(new Step(10, p -> c1Station(p, "imperial_forge", com.celestialascent.evolution.EvolutionCosts.sample(
                com.celestialascent.empire.Empire.CHESTPLATE.get(), null, 3)), null, 0, 30, CameraType.FIRST_PERSON));
        // the mouse off the screen once it is open (opening a screen centres the mouse)
        STEPS.add(new Step(19, p -> client(() -> b2bMouse(0, 0)), null, 0, 30, CameraType.FIRST_PERSON));
        STEPS.add(new Step(1, p -> {}, "c1_station_ghosts_1", 0, 30, CameraType.FIRST_PERSON));
        STEPS.add(new Step(20, p -> {}, "c1_station_ghosts_2", 0, 30, CameraType.FIRST_PERSON));
        STEPS.add(new Step(9, p -> client(Showcase::c1HoverFirstMaterial), null, 0, 30, CameraType.FIRST_PERSON));
        STEPS.add(new Step(1, p -> {}, "c1_station_ghost_tooltip", 0, 30, CameraType.FIRST_PERSON));
        STEPS.add(new Step(20, p -> {}, "c1_station_ghost_tooltip_2", 0, 30, CameraType.FIRST_PERSON));
        // The upgrade's warning: a Void helmet at stage IV in the Ascension Altar with the Void to Ascendant upgrade's
        // materials (the piece would start over at stage I): the amber line under the slots.
        STEPS.add(new Step(10, p -> {
            net.minecraft.world.item.ItemStack helmet = new net.minecraft.world.item.ItemStack(com.celestialascent.abyss.Abyss.VOID_HELMET.get());
            helmet.set(com.celestialascent.evolution.Stages.STAGE.get(), 4);
            c1Station(p, "ascension_altar", helmet, new net.minecraft.world.item.ItemStack(com.celestialascent.abyss.Abyss.PRIMORDIAL_CORE.get()),
                    new net.minecraft.world.item.ItemStack(com.celestialascent.stars.Stars.STAR_CORE.get()),
                    new net.minecraft.world.item.ItemStack(com.celestialascent.abyss.Abyss.VOID_ESSENCE.get(), 16));
        }, null, 0, 30, CameraType.FIRST_PERSON));
        STEPS.add(new Step(20, p -> client(() -> b2bMouse(0, 0)), "c1_station_reset_warning", 0, 30, CameraType.FIRST_PERSON));
        STEPS.add(new Step(10, p -> {
            p.closeContainer(); // before its 30 s run the upgrade would make
            if (p.serverLevel().getBlockEntity(C1_STATION) instanceof com.celestialascent.core.station.StationBlockEntity st) st.items.clearContent(); // no drop
            p.serverLevel().setBlockAndUpdate(C1_STATION, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
            cmd(p, "clear @s");
        }, null, 0, 0, CameraType.FIRST_PERSON));
        // JEI's page of the Imperial Forge's stage IV evolution (the chestplate's): its splitter slot cycles the listed bosses
        if (net.neoforged.fml.ModList.get().isLoaded("jei")) c1Jei();
        // The weapons' stages III to V and the wall of every stage
        WeaponShowcase.c1Build();
        // The Codex, English then German
        for (String[] sp : new String[][]{{"evolution", null}, {"evolution", "evolution_costs"}, {"evolution", "evolution_pairs"}, {"evolution", "evolution_sets"},
                {"weapons", "weapon_evolution"}, {"titans", "titan_stages"}, {"empire", "imperial_stages"}, {"stars", "stellar_stages"},
                {"abyss", "void_stages"}, {"ascendant", "ascendant_stages"}}) {
            c1Codex("c1_codex_" + (sp[1] == null ? sp[0] : sp[1]), sp[0], sp[1], false);
        }
        for (String[] sp : new String[][]{{"evolution", null}, {"evolution", "evolution_costs"}, {"evolution", "evolution_pairs"}, {"evolution", "evolution_sets"},
                {"weapons", "weapon_evolution"}, {"ascendant", "ascendant_stages"}}) {
            c1Codex("c1_codex_" + (sp[1] == null ? sp[0] : sp[1]) + "_de", sp[0], sp[1], true);
        }
        STEPS.add(new Step(10, p -> client(() -> {
            if (languageBefore != null) language(languageBefore);
            languageBefore = null;
        }), null, 0, 0, CameraType.FIRST_PERSON));
        STEPS.add(new Step(10, p -> Minecraft.getInstance().execute(() -> Minecraft.getInstance().setScreen(null)), null, 0, 0, CameraType.FIRST_PERSON));
    }

    /** The Codex sections whose paragraphs run over two more spreads: the costs list and the set stages. */
    private static final java.util.Set<String> C1_LONG = java.util.Set.of("evolution_costs", "evolution_sets");

    /**
     * A Codex section's frames: its spread ({@code shot}), then the next ({@code shot_next}) and, for a section in
     * {@link #C1_LONG}, the one after ({@code shot_next_2}), each 25 ticks after the last. The section opens, in German
     * first if {@code german} (the client switches language if it is not German yet, and the resource reload pauses the
     * tour), and each next spread turns (the right arrow key) in a step without a shot: each frame can be shot alone.
     */
    private static void c1Codex(String shot, String chapter, String anchor, boolean german) {
        Runnable open = () -> GuideScreen.open(chapter, anchor);
        STEPS.add(new Step(24, p -> client(() -> {
            if (german) inGerman(open);
            else open.run();
        }), null, 0, 30, CameraType.FIRST_PERSON));
        STEPS.add(new Step(1, p -> {}, shot, 0, 30, CameraType.FIRST_PERSON));
        int spreads = anchor != null && C1_LONG.contains(anchor) ? 2 : 1;
        for (int k = 1; k <= spreads; k++) {
            STEPS.add(new Step(24, p -> client(() -> {
                if (Minecraft.getInstance().screen instanceof GuideScreen g) g.keyPressed(org.lwjgl.glfw.GLFW.GLFW_KEY_RIGHT, 0, 0);
            }), null, 0, 30, CameraType.FIRST_PERSON));
            STEPS.add(new Step(1, p -> {}, shot + (k == 1 ? "_next" : "_next_" + k), 0, 30, CameraType.FIRST_PERSON));
        }
    }

    /**
     * JEI's page of the Imperial Forge's stage IV evolution (the Imperial chestplate's, from stage III), its splitter slot
     * cycling the two listed bosses' splitters: two frames a second apart, the mouse off the page. Only called with JEI loaded.
     */
    private static void c1Jei() {
        STEPS.add(new Step(20, p -> client(() -> com.celestialascent.compat.jei.JeiShowcase.showStationExamples(com.celestialascent.empire.Empire.FORGE,
                ex -> ex.base().is(com.celestialascent.empire.Empire.CHESTPLATE.get()) && com.celestialascent.evolution.Stages.stage(ex.base()) == 3)),
                null, 0, 30, CameraType.FIRST_PERSON));
        STEPS.add(new Step(19, p -> client(() -> b2bMouse(0, 0)), null, 0, 30, CameraType.FIRST_PERSON));
        STEPS.add(new Step(1, p -> {}, "c1_jei_imperial_forge_iv_1", 0, 30, CameraType.FIRST_PERSON));
        STEPS.add(new Step(20, p -> {}, "c1_jei_imperial_forge_iv_2", 0, 30, CameraType.FIRST_PERSON));
        STEPS.add(new Step(10, p -> client(() -> Minecraft.getInstance().setScreen(null)), null, 0, 0, CameraType.FIRST_PERSON));
    }

    // ------------------------------------------------------------------ C2: the builds

    /**
     * C2: the station's tabs in English, then in German: the Evolve tab's card waiting for the next stage's pick and after
     * it; the Perks tab (stages chosen, free, pending and greyed; a re-choice's cost after its first click; a free stage's
     * tooltip; a re-choice the player cannot pay for, its refusal in the screen's box); the Sockets tab (a socket with its stone, its boss and the Remove cost, an empty one, one not open yet; a
     * socket's tooltip with its power); the upgrade's confirm before and after it; the edit note at a station of another
     * set. Every station shot is named c2_station_* (_de in German), so -PshowcaseOnly='c2_station.*' runs exactly these;
     * each frame can be shot alone: what it shows is set up in steps without a shot before it. C2's other frames come
     * after the station's, before the last cleanup step.
     */
    private static void c2Shots() {
        STEPS.add(new Step(60, p -> {
            cmd(p, "tick unfreeze");
            cmd(p, "gamemode creative");
            cmd(p, "execute in minecraft:overworld run tp @s 0 202 -8 0 0");
            p.getAbilities().flying = true;
            p.onUpdateAbilities();
        }, null, 0, 0, CameraType.FIRST_PERSON));
        step(40, null, 0, 0, "kill @e[type=!minecraft:player]", "fill -24 200 -12 24 212 24 minecraft:air",
                "fill -24 199 -12 24 199 24 minecraft:polished_deepslate", "effect clear @s", "clear @s", "time set 6000", "weather clear");
        c2StationFrames("");
        // the server learns the language too (as the options screen tells it): it writes its lines, a refusal's coins among
        // them, in the reader's language (Coins.format)
        STEPS.add(new Step(10, p -> client(() -> {
            if (languageBefore == null) languageBefore = Minecraft.getInstance().options.languageCode;
            language("de_de");
            Minecraft.getInstance().options.broadcastOptions();
        }), null, 0, 0, CameraType.FIRST_PERSON));
        c2StationFrames("_de");
        STEPS.add(new Step(10, p -> client(() -> {
            if (languageBefore != null) language(languageBefore);
            languageBefore = null;
            Minecraft.getInstance().options.broadcastOptions();
        }), null, 0, 0, CameraType.FIRST_PERSON));
        c2BootsFrames();
        c2StarBladeFrames();
        c2BattleaxeFrames();
        c2ArmorPowerFrames();
        c2WeaponPowerFrames();
        c2Rest(); // the armour perks' looks, the tooltips, the moves, the Codex, JEI
        STEPS.add(new Step(10, p -> {
            p.closeContainer();
            if (p.serverLevel().getBlockEntity(C1_STATION) instanceof com.celestialascent.core.station.StationBlockEntity st) st.items.clearContent(); // no drop
            p.serverLevel().setBlockAndUpdate(C1_STATION, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
            cmd(p, "clear @s");
        }, null, 0, 0, CameraType.FIRST_PERSON));
    }

    /** One language's station frames ({@code suffix} "" or "_de"; c2Shots switches the language around them). */
    private static void c2StationFrames(String suffix) {
        // Evolve: an Imperial chestplate at stage III, ready, with stage IV's cost in its slots: the card asks for the pick
        STEPS.add(new Step(10, p -> c1Station(p, "imperial_forge", com.celestialascent.evolution.EvolutionCosts.sample(com.celestialascent.empire.Empire.CHESTPLATE.get(), null, 3),
                c2Splitters("sentinel_construct", 2), new ItemStack(com.celestialascent.empire.Empire.COLOSSUS_CORE.get()),
                new ItemStack(com.celestialascent.empire.Empire.IMPERIAL_PLATING.get(), 3)), null, 0, 30, CameraType.FIRST_PERSON));
        STEPS.add(new Step(19, p -> client(() -> b2bMouse(0, 0)), null, 0, 30, CameraType.FIRST_PERSON));
        STEPS.add(new Step(1, p -> {}, "c2_station_evolve_pick" + suffix, 0, 30, CameraType.FIRST_PERSON));
        // ... picked (A, as the card's cell sends it): the note says it stays free to change, the arrow runs
        STEPS.add(new Step(5, p -> c2Press(p, StationButtons.pick(PerkOption.A)), null, 0, 30, CameraType.FIRST_PERSON));
        STEPS.add(new Step(20, p -> {}, "c2_station_evolve_picked" + suffix, 0, 30, CameraType.FIRST_PERSON));
        // Perks: an Imperial helmet at stage IV, II and III chosen, IV empty (a free choice), V picked; then II's other perk
        // clicked (the button with the re-choice's cost); then the mouse over IV's first perk (its tooltip)
        STEPS.add(new Step(10, p -> c1Station(p, "imperial_forge", c2Piece(com.celestialascent.empire.Empire.HELMET.get(), 4, PerkOption.A, PerkOption.B,
                PerkOption.NONE, PerkOption.B)), null, 0, 30, CameraType.FIRST_PERSON));
        STEPS.add(new Step(10, p -> client(() -> {
            c2ClickTab(StationButtons.TAB_PERKS);
            b2bMouse(0, 0);
        }), null, 0, 30, CameraType.FIRST_PERSON));
        STEPS.add(new Step(1, p -> {}, "c2_station_perks" + suffix, 0, 30, CameraType.FIRST_PERSON));
        STEPS.add(new Step(5, p -> client(() -> {
            c2Click(StationLayout.cellX(PerkOption.B) + StationLayout.CELL_W / 2.0, StationLayout.rowY(2) + StationLayout.ROW_H / 2.0);
            b2bMouse(0, 0);
        }), null, 0, 30, CameraType.FIRST_PERSON));
        STEPS.add(new Step(1, p -> {}, "c2_station_perks_rechoose" + suffix, 0, 30, CameraType.FIRST_PERSON));
        // the candidate clicked again, as a player drops it (no band, no cyan outline left), then the mouse over IV's first perk
        STEPS.add(new Step(5, p -> client(() -> {
            c2Click(StationLayout.cellX(PerkOption.B) + StationLayout.CELL_W / 2.0, StationLayout.rowY(2) + StationLayout.ROW_H / 2.0);
            c2Mouse(StationLayout.cellX(PerkOption.A) + StationLayout.CELL_W / 2.0, StationLayout.rowY(4) + StationLayout.ROW_H / 2.0);
        }), null, 0, 30, CameraType.FIRST_PERSON));
        STEPS.add(new Step(1, p -> {}, "c2_station_perks_tooltip" + suffix, 0, 30, CameraType.FIRST_PERSON));
        // The refusal box: II's other perk and its Re-choose pressed on the screen by a survival player who cannot pay (no
        // coins carried, the bank emptied for the press): the server refuses it on the action bar, and the screen shows the
        // shortfall in its box. Then creative again, flying, and the bank as it was, so the later frames are unchanged.
        STEPS.add(new Step(5, p -> {
            var bank = com.celestialascent.economy.Bank.get(p.server);
            c2BankBefore = bank.balance(p.getUUID());
            if (c2BankBefore > 0) bank.withdraw(p.getUUID(), c2BankBefore);
            cmd(p, "gamemode survival");
        }, null, 0, 30, CameraType.FIRST_PERSON));
        STEPS.add(new Step(10, p -> client(() -> {
            c2Click(StationLayout.cellX(PerkOption.B) + StationLayout.CELL_W / 2.0, StationLayout.rowY(2) + StationLayout.ROW_H / 2.0);
            c2Click(StationLayout.MID_X + StationLayout.MID_W / 2.0, StationLayout.MID_Y + StationLayout.MID_H / 2.0);
            b2bMouse(0, 0);
        }), null, 0, 30, CameraType.FIRST_PERSON));
        STEPS.add(new Step(1, p -> {}, "c2_station_refusal" + suffix, 0, 30, CameraType.FIRST_PERSON));
        STEPS.add(new Step(5, p -> {
            cmd(p, "gamemode creative");
            p.getAbilities().flying = true;
            p.onUpdateAbilities();
            if (c2BankBefore > 0) com.celestialascent.economy.Bank.get(p.server).deposit(p.getUUID(), c2BankBefore);
            c2BankBefore = 0;
        }, null, 0, 30, CameraType.FIRST_PERSON));
        // Sockets: an Imperial chestplate at stage IV with a Sentinel Construct splitter: a filled socket with its Remove cost,
        // an empty one, the third not open yet; then the mouse over the filled one (its armour power)
        STEPS.add(new Step(10, p -> c1Station(p, "imperial_forge", c2Socketed(c2Piece(com.celestialascent.empire.Empire.CHESTPLATE.get(), 4, PerkOption.A, PerkOption.B),
                "sentinel_construct")), null, 0, 30, CameraType.FIRST_PERSON));
        STEPS.add(new Step(10, p -> client(() -> {
            c2ClickTab(StationButtons.TAB_SOCKETS);
            b2bMouse(0, 0);
        }), null, 0, 30, CameraType.FIRST_PERSON));
        STEPS.add(new Step(1, p -> {}, "c2_station_sockets" + suffix, 0, 30, CameraType.FIRST_PERSON));
        STEPS.add(new Step(5, p -> client(() -> c2Mouse(StationLayout.SOCKET_TEXT_X + 20, StationLayout.socketY(0) + 4)), null, 0, 30, CameraType.FIRST_PERSON));
        STEPS.add(new Step(1, p -> {}, "c2_station_sockets_tooltip" + suffix, 0, 30, CameraType.FIRST_PERSON));
        // Sockets with a splitter on the cursor: two tab clicks keep it (the screen's own presses throw nothing; logged), and
        // the first empty frame lights up under the mouse (a click there inserts it)
        STEPS.add(new Step(5, p -> {
            p.containerMenu.setCarried(c2Splitters("tide_titan", 1));
            p.containerMenu.broadcastChanges();
        }, null, 0, 30, CameraType.FIRST_PERSON));
        STEPS.add(new Step(5, p -> client(() -> {
            c2ClickTab(StationButtons.TAB_PERKS);
            c2ClickTab(StationButtons.TAB_SOCKETS);
            c2Mouse(StationLayout.SOCKET_FRAME_X + StationLayout.FRAME / 2.0, StationLayout.socketY(1) + StationLayout.FRAME / 2.0);
        }), null, 0, 30, CameraType.FIRST_PERSON));
        STEPS.add(new Step(5, p -> com.mojang.logging.LogUtils.getLogger().info("[Showcase] c2 carried after two tab clicks: {}",
                p.containerMenu.getCarried()), null, 0, 30, CameraType.FIRST_PERSON));
        STEPS.add(new Step(1, p -> {}, "c2_station_sockets_carried" + suffix, 0, 30, CameraType.FIRST_PERSON));
        // The upgrade's confirm: a Frost Titan helmet at stage III with two perks and a Frost Titan splitter, with the Imperial
        // helmet's materials: the card waits for the confirm; then confirmed (as its button sends it), the arrow running
        STEPS.add(new Step(10, p -> {
            ItemStack helmet = c2Socketed(c2Piece(com.celestialascent.titans.Titans.HELMET.get(), 3, PerkOption.A, PerkOption.B), "frost_titan");
            helmet.set(com.celestialascent.titans.Titans.ELEMENT.get(), com.celestialascent.titans.Element.FROST);
            c1Station(p, "imperial_forge", helmet, new ItemStack(com.celestialascent.empire.Empire.IMPERIAL_PLATING.get(), 4),
                    new ItemStack(com.celestialascent.empire.Empire.ENDER_GEAR.get(), 2));
        }, null, 0, 30, CameraType.FIRST_PERSON));
        STEPS.add(new Step(19, p -> client(() -> b2bMouse(0, 0)), null, 0, 30, CameraType.FIRST_PERSON));
        STEPS.add(new Step(1, p -> {}, "c2_station_confirm" + suffix, 0, 30, CameraType.FIRST_PERSON));
        STEPS.add(new Step(5, p -> c2Press(p, StationButtons.CONFIRM_UPGRADE), null, 0, 30, CameraType.FIRST_PERSON));
        STEPS.add(new Step(10, p -> {}, "c2_station_confirmed" + suffix, 0, 30, CameraType.FIRST_PERSON));
        // At a station of another set: an Imperial chestplate in the Titan Forge; its Perks tab says where it is edited
        STEPS.add(new Step(10, p -> c1Station(p, "titan_forge", c2Piece(com.celestialascent.empire.Empire.CHESTPLATE.get(), 3, PerkOption.A)), null, 0, 30,
                CameraType.FIRST_PERSON));
        STEPS.add(new Step(10, p -> client(() -> {
            c2ClickTab(StationButtons.TAB_PERKS);
            b2bMouse(0, 0);
        }), null, 0, 30, CameraType.FIRST_PERSON));
        STEPS.add(new Step(1, p -> {}, "c2_station_wrong_station" + suffix, 0, 30, CameraType.FIRST_PERSON));
    }

    /**
     * Stomper (a boots perk), by day: a player in Imperial boots at stage IV with Stomper lands from 7 blocks with three
     * still husks within its 3 blocks behind it. The frame 5 ticks after the landing shows the ring of dust out at the
     * husks and the stones thrown up. The player is in survival (a creative player's landing sends no fall event), and the
     * landing's damage multiplier is 0: the fall event fires with its 7 blocks, so Stomper strikes, but the landing hurts
     * nothing (no red flash, no tilt of the hurt camera). It stands at the south end of the floor facing north, so the
     * station block lies behind the camera. Its setup closes the station screen the station frames left open, and its
     * last step puts back what c2Shots' setup made (creative, flying, the start).
     */
    private static void c2BootsFrames() {
        step(20, null, 0, 0, CameraType.THIRD_PERSON_FRONT, p -> {
            p.closeContainer();
            cmd(p, "kill @e[type=!minecraft:player]");
            cmd(p, "time set 6000");
            cmd(p, "gamemode survival");
            cmd(p, "tp @s 0 200 14 180 10");
            p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.FEET,
                    c2Piece(com.celestialascent.empire.Empire.BOOTS.get(), 4, PerkOption.A, PerkOption.A, PerkOption.A)); // Light Foot, Spring, Stomper
            for (int k = -1; k <= 1; k++) cmd(p, "summon husk " + (k * 1.8) + " 200 16 {NoAI:1b,Rotation:[180f,0f],PersistenceRequired:1b}");
        });
        step(5, "c2_stomper", 180, 10, CameraType.THIRD_PERSON_FRONT,
                p -> p.causeFallDamage(7f, 0f, p.damageSources().fall())); // a 7-block landing (LivingFallEvent): 4 to each husk, none to the player
        step(10, null, 0, 0, CameraType.FIRST_PERSON, p -> {
            cmd(p, "kill @e[type=minecraft:husk]");
            cmd(p, "effect clear @s");
            cmd(p, "clear @s");
            cmd(p, "gamemode creative");
            cmd(p, "tp @s 0 202 -8 0 0");
            p.getAbilities().flying = true;
            p.onUpdateAbilities();
        });
    }

    /** The showcase player's bank balance while the refusal frame has it emptied (given back right after it). */
    private static long c2BankBefore;

    /** A button pressed on the server's open station menu, as a client's press reaches it (the menu's changes sent). */
    private static void c2Press(ServerPlayer p, int id) {
        if (p.containerMenu instanceof com.celestialascent.core.station.StationMenu m && m.clickMenuButton(p, id)) m.broadcastChanges();
    }

    /** A left click on the open station screen at a place of its panel (StationLayout's coordinates; client thread). */
    private static void c2Click(double x, double y) {
        if (!(Minecraft.getInstance().screen instanceof StationScreen screen)) return;
        double sx = screen.getGuiLeft() + x, sy = screen.getGuiTop() + y;
        screen.mouseClicked(sx, sy, 0);
        screen.mouseReleased(sx, sy, 0);
    }

    /** A click on a tab of the open station screen (client thread): the screen's own switch, its menu and the server's. */
    static void c2ClickTab(int tab) {
        c2Click(StationLayout.tabX(tab) + StationLayout.TAB_W / 2.0, StationLayout.TAB_Y + StationLayout.TAB_H / 2.0);
    }

    /** The mouse over a place of the open station screen's panel (client thread). */
    static void c2Mouse(double x, double y) {
        if (Minecraft.getInstance().screen instanceof StationScreen screen) b2bMouse(screen.getGuiLeft() + x, screen.getGuiTop() + y);
    }

    /** A piece at {@code stage} with these choices from stage II on (NONE leaves a stage empty). */
    private static ItemStack c2Piece(Item item, int stage, PerkOption... fromStageTwo) {
        ItemStack s = new ItemStack(item);
        s.set(com.celestialascent.evolution.Stages.STAGE.get(), stage);
        for (int i = 0; i < fromStageTwo.length; i++) Perks.set(s, Perks.FIRST_STAGE + i, fromStageTwo[i]);
        return s;
    }

    /** {@code s} with these bosses' splitters in its open sockets, in order. */
    static ItemStack c2Socketed(ItemStack s, String... bosses) {
        for (String b : bosses) Sockets.insert(s, Sockets.id(b));
        return s;
    }

    static ItemStack c2Splitters(String boss, int n) {
        return com.celestialascent.boss.ascension.AscensionItems.splitter(Sockets.id(boss), n);
    }

    /**
     * The armour socket powers' looks by day, on a perk frame's ground (c2PerkStage), each frame shootable alone: the
     * Nebula Leviathan's mist round a wearer of three of its splitters whose husk's blow it dodged (the blow asked again
     * until a roll dodges it: no hit, so no hurt flash), and the Ender Colossus's step away from an arrow (arrows posted at
     * the wearer from behind until one is dodged: the step goes east or west, across the flight). The wearer stands at
     * 0 200 -6 facing north, its husk 1.5 ahead; each frame from behind the player and above, the view turned off the
     * husk, so the mist shows round the wearer and the step's two spots lie across the view.
     */
    private static void c2ArmorPowerFrames() {
        step(20, null, 0, 0, CameraType.THIRD_PERSON_BACK, p -> {
            c2PerkStage(p, 40, ItemStack.EMPTY, new double[]{0, -7.5});
            p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, c2Socketed(c2Piece(com.celestialascent.empire.Empire.HELMET.get(), 5),
                    "nebula_leviathan", "nebula_leviathan", "nebula_leviathan"));
            p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, c2Socketed(c2Piece(com.celestialascent.empire.Empire.CHESTPLATE.get(), 5),
                    "ender_colossus", "ender_colossus", "ender_colossus"));
            cmd(p, "tp @s 0 200 -6 150 40");
        });
        step(6, "c2_nebula_mist", 0, 0, CameraType.THIRD_PERSON_BACK, p -> {
            var husk = c2Nearest(p);
            for (int i = 0; husk != null && i < 400; i++) {
                if (p.isInvulnerableTo(p.damageSources().mobAttack(husk))) break; // a dodge sends the mist
            }
        });
        step(20, null, 0, 0, CameraType.THIRD_PERSON_BACK, p -> {
            cmd(p, CLEAR);
            cmd(p, "tp @s 0 200 -6 160 35");
        });
        step(4, "c2_colossus_teleport", 0, 0, CameraType.THIRD_PERSON_BACK, p -> {
            for (int i = 0; i < 200; i++) {
                var arrow = new net.minecraft.world.entity.projectile.Arrow(p.serverLevel(), p.getX(), p.getY() + 1, p.getZ() + 3,
                        new ItemStack(net.minecraft.world.item.Items.ARROW), null);
                arrow.setDeltaMovement(0, 0, -1); // from behind, flying north at the wearer: the step goes east or west
                boolean dodged = net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.entity.ProjectileImpactEvent(arrow,
                        new net.minecraft.world.phys.EntityHitResult(p))).isCanceled();
                arrow.discard();
                if (dodged) break;
            }
        });
        step(10, null, 0, 0, CameraType.FIRST_PERSON, p -> {
            for (var slot : C1_SLOTS) p.setItemSlot(slot, ItemStack.EMPTY);
            c2PerkFramesDone(p);
        });
    }

    /**
     * The weapon socket powers' looks, by day, each frame shootable alone: the Storm bolt (the roll forced, as the
     * showcase forces the Storm weapon's arc) and the Tide wave, each from a hit of an Imperial sword with the splitters
     * on a still husk north of the player, who then steps aside (first person, so nothing stands before it): the bolt comes down
     * on the husk from above, the wave runs over it, away from where the player struck.
     */
    private static void c2WeaponPowerFrames() {
        step(60, null, 0, 0, CameraType.THIRD_PERSON_BACK, p -> c2PerkStage(p, 0, ItemStack.EMPTY, new double[]{0, -9.5})); // long enough for the particles of a frame before it to fade
        step(3, "c2_storm_bolt", 0, 0, CameraType.FIRST_PERSON, p -> {
            c2Hold(p, "storm_titan");
            com.celestialascent.evolution.socket.WeaponPowers.alwaysStorm = true;
            var husk = c2Nearest(p);
            if (husk != null) husk.hurt(p.damageSources().playerAttack(p), 1); // the bolt comes the next tick, its first flash surely lit until 2 after it
            cmd(p, "tp @s 3 200 -1 160 -6");
        });
        step(20, null, 0, 0, CameraType.THIRD_PERSON_BACK, p -> {
            com.celestialascent.evolution.socket.WeaponPowers.alwaysStorm = false;
            cmd(p, CLEAR);
            c2PerkStage(p, 0, ItemStack.EMPTY, new double[]{0, -9.5});
        });
        step(8, "c2_tide_wave", 0, 0, CameraType.FIRST_PERSON, p -> {
            c2Hold(p, "tide_titan", "tide_titan");
            var husk = c2Nearest(p);
            if (husk != null) husk.hurt(p.damageSources().playerAttack(p), 1);
            cmd(p, "tp @s 3.8 200 -8.2 118 20");
        });
        step(10, null, 0, 0, CameraType.FIRST_PERSON, p -> {
            com.celestialascent.evolution.socket.WeaponPowers.alwaysStorm = false;
            c2PerkFramesDone(p);
        });
    }

    /** An Imperial sword at stage V with these splitters in the player's selected hotbar slot. */
    private static void c2Hold(ServerPlayer p, String... bosses) {
        ItemStack sword = c2Socketed(c2Piece(com.celestialascent.weapons.Weapons.get(com.celestialascent.armor.SetId.IMPERIAL,
                com.celestialascent.weapons.WeaponKind.SWORD).get(), 5), bosses);
        p.getInventory().setItem(p.getInventory().selected, sword);
    }

    /**
     * Star Blade's streak by day: the player, an Imperial sword at stage V with Star Blade, faces north among
     * four husks: one 1.5 ahead (the one struck), two further on in the lane, one beside it. Four bare hits of the held sword
     * on the first (its cooldown cleared before each, as the GameTest deals them): the 4th sends the wave north. Two frames,
     * 3 and 6 ticks after it (the streak whole: its head arrives in 2.5 ticks, its tail follows from 7.5), from behind and
     * above the player with its view turned off the lane (35 degrees west, then 40 east and higher), so the streak shows
     * its length beside the player, over the struck husks (red) and past the one beside the lane. Each frame can be shot
     * alone: the hits and the first view are in a step without a shot.
     */
    private static void c2StarBladeFrames() {
        Item sword = com.celestialascent.weapons.Weapons.get(com.celestialascent.armor.SetId.IMPERIAL, com.celestialascent.weapons.WeaponKind.SWORD).get();
        step(20, null, 0, 0, CameraType.THIRD_PERSON_BACK, p -> c2PerkStage(p, 20,
                c2Piece(sword, 5, PerkOption.NONE, PerkOption.NONE, PerkOption.NONE, PerkOption.A),
                new double[]{0, -7.5}, new double[]{0, -10}, new double[]{0.3, -11.5}, new double[]{2.5, -9}));
        step(2, null, 0, 0, CameraType.THIRD_PERSON_BACK, p -> {
            var struck = c2Nearest(p);
            if (struck == null) return;
            for (int i = 0; i < 4; i++) {
                struck.invulnerableTime = 0;
                struck.hurt(p.damageSources().playerAttack(p), 1);
            }
            cmd(p, "tp @s 0 200 -6 145 40"); // the wave went north: the view turns 35 degrees west of the lane, from above
        });
        step(1, "c2_perk_star_blade", 0, 0, CameraType.THIRD_PERSON_BACK, p -> {});
        step(3, "c2_perk_star_blade_2", 0, 0, CameraType.THIRD_PERSON_BACK, p -> cmd(p, "tp @s 0 200 -6 220 50")); // east of it
        step(5, null, 0, 0, CameraType.FIRST_PERSON, Showcase::c2PerkFramesDone);
    }

    /**
     * A perk's frames' ground, by day: the screen closed, the floor's entities gone, the player in survival (Resistance V,
     * no other effect, not sneaking) at 0 200 -6 facing north, {@code pitch} down, holding {@code weapon}, and a still husk
     * facing it at each {x, z} of {@code husks} on the floor.
     */
    private static void c2PerkStage(ServerPlayer p, float pitch, ItemStack weapon, double[]... husks) {
        p.closeContainer();
        p.setShiftKeyDown(false);
        cmd(p, CLEAR);
        cmd(p, "clear @s");
        cmd(p, "effect clear @s");
        cmd(p, "time set 6000");
        cmd(p, "weather clear");
        cmd(p, "gamemode survival");
        cmd(p, "effect give @s minecraft:resistance 600 4 true");
        cmd(p, "tp @s 0 200 -6 180 " + pitch);
        for (double[] at : husks) cmd(p, "summon husk " + at[0] + " 200 " + at[1] + " {NoAI:1b,Rotation:[0f,0f],PersistenceRequired:1b}");
        p.getInventory().setItem(p.getInventory().selected, weapon);
    }

    /** The husk of a perk's frames nearest the player (the one it strikes), or null. */
    private static net.minecraft.world.entity.monster.Zombie c2Nearest(ServerPlayer p) {
        return c1Targets(p).stream().min(java.util.Comparator.comparingDouble(t -> t.distanceToSqr(p))).orElse(null);
    }

    /** After a perk's frames: the husks gone, the inventory and the effects cleared, the player back in creative flight. */
    private static void c2PerkFramesDone(ServerPlayer p) {
        p.setShiftKeyDown(false);
        cmd(p, CLEAR);
        cmd(p, "clear @s");
        cmd(p, "effect clear @s");
        cmd(p, "gamemode creative");
        cmd(p, "tp @s 0 202 -8 0 0");
        p.getAbilities().flying = true;
        p.onUpdateAbilities();
    }

    /**
     * Quake's shockwave and Whirlwind's spin by day, each on its own ground (c2PerkStage). An Imperial battleaxe at stage IV
     * with Quake: a final crit marked on the husk 1.5 ahead, then a bare hit of the axe on it; the two husks within 3
     * blocks of it take the shockwave (red), its front races out from the struck husk's feet and clods of earth fly up.
     * Its two frames come 4 and 6 ticks after the hit, while the front is on its way (it lasts 7). Then one at stage V
     * with Whirlwind: a sneaking real swing at the husk ahead; the three round the player take the spin, the wall of dust
     * turns round its feet; its frames 5 and 9 ticks after. Each from behind the player and above, the view turned off the
     * struck husk (the player's body would hide the effect's middle): first to the north-west, then to the north-east and
     * higher. Each frame can be shot alone: the hits and the first view are in steps without a shot.
     */
    private static void c2BattleaxeFrames() {
        Item axe = com.celestialascent.weapons.Weapons.get(com.celestialascent.armor.SetId.IMPERIAL, com.celestialascent.weapons.WeaponKind.BATTLEAXE).get();
        step(20, null, 0, 0, CameraType.THIRD_PERSON_BACK, p -> c2PerkStage(p, 25, c2Piece(axe, 4, PerkOption.NONE, PerkOption.NONE, PerkOption.A),
                new double[]{0, -7.5}, new double[]{-1.8, -8.5}, new double[]{1.8, -8.5}));
        step(3, null, 0, 0, CameraType.THIRD_PERSON_BACK, p -> {
            var struck = c2Nearest(p);
            if (struck == null) return;
            com.celestialascent.evolution.build.Build.markCrit(p, struck); // a final crit on it this tick, as CriticalHitEvent marks it
            struck.hurt(p.damageSources().playerAttack(p), 1);
            cmd(p, "tp @s 0 200 -6 145 45"); // the view off the struck husk, to the north-west and from above
        });
        step(1, "c2_perk_quake", 0, 0, CameraType.THIRD_PERSON_BACK, p -> {});
        step(2, "c2_perk_quake_2", 0, 0, CameraType.THIRD_PERSON_BACK, p -> cmd(p, "tp @s 0 200 -6 215 50")); // north-east of it
        step(20, null, 0, 0, CameraType.THIRD_PERSON_BACK, p -> c2PerkStage(p, 35,
                c2Piece(axe, 5, PerkOption.NONE, PerkOption.NONE, PerkOption.NONE, PerkOption.B),
                new double[]{0, -7.5}, new double[]{-2, -6}, new double[]{2, -6}, new double[]{0, -4}));
        step(4, null, 0, 0, CameraType.THIRD_PERSON_BACK, p -> {
            var target = c2Nearest(p);
            if (target == null) return;
            p.setShiftKeyDown(true); // a sneaking swing (its AttackEntityEvent marks it so)
            p.attack(target);
            p.swing(net.minecraft.world.InteractionHand.MAIN_HAND, true);
            cmd(p, "tp @s 0 200 -6 150 45");
        });
        step(1, "c2_perk_whirlwind", 0, 0, CameraType.THIRD_PERSON_BACK, p -> {});
        step(4, "c2_perk_whirlwind_2", 0, 0, CameraType.THIRD_PERSON_BACK, p -> cmd(p, "tp @s 0 200 -6 210 55"));
        step(5, null, 0, 0, CameraType.FIRST_PERSON, Showcase::c2PerkFramesDone);
    }

    // ---- C2's other frames: the looks, the tooltips, the moves, the Codex and JEI

    /** The window's size before the tooltip frames, put back after them (null outside them). */
    private static int[] c2WindowBefore;

    /** A stack of an item at a stage (no stage component at stage I) with each of these perks chosen at its own stage (reached or pending). */
    static ItemStack c2Built(Item item, int stage, PerkId... perks) {
        ItemStack s = new ItemStack(item);
        if (stage > 1) s.set(com.celestialascent.evolution.Stages.STAGE.get(), stage);
        for (PerkId id : perks) Perks.set(s, id.stage, id.option);
        return s;
    }

    /** The Imperial item of a perk kind (JEI's perk page for that kind). */
    private static Item c2KindItem(com.celestialascent.evolution.perk.PerkKind kind) {
        return switch (kind) {
            case HELMET -> com.celestialascent.empire.Empire.HELMET.get();
            case CHESTPLATE -> com.celestialascent.empire.Empire.CHESTPLATE.get();
            case LEGGINGS -> com.celestialascent.empire.Empire.LEGGINGS.get();
            case BOOTS -> com.celestialascent.empire.Empire.BOOTS.get();
            case SWORD -> c2Imperial(com.celestialascent.weapons.WeaponKind.SWORD);
            case BATTLEAXE -> c2Imperial(com.celestialascent.weapons.WeaponKind.BATTLEAXE);
            case MULTITOOL -> c2Imperial(com.celestialascent.weapons.WeaponKind.MULTITOOL);
            case BOW -> c2Imperial(com.celestialascent.weapons.WeaponKind.BOW);
            case CROSSBOW -> c2Imperial(com.celestialascent.weapons.WeaponKind.CROSSBOW);
        };
    }

    /** An Imperial weapon of a kind. */
    private static Item c2Imperial(com.celestialascent.weapons.WeaponKind kind) {
        return com.celestialascent.weapons.Weapons.get(com.celestialascent.armor.SetId.IMPERIAL, kind).get();
    }

    /** A step without a shot that runs on the client thread. */
    private static void c2Client(int ticks, Runnable r) {
        STEPS.add(new Step(ticks, p -> client(r), null, 0, 0, CameraType.FIRST_PERSON));
    }

    /** A frame of a screen or a view that the steps before it set up. */
    private static void c2Frame(String shot, CameraType camera) {
        STEPS.add(new Step(1, p -> {}, shot, 0, 0, camera));
    }

    /** On the client: the language back to the one before the German frames. */
    static void c2LanguageBack() {
        if (languageBefore != null) language(languageBefore);
        languageBefore = null;
    }

    /** On the client: the player's own inventory (a survival player's: a creative one gets the creative screen). */
    static void c2Inventory() {
        Minecraft mc = Minecraft.getInstance();
        mc.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player));
    }

    /**
     * On the client: the player's own inventory with its tooltips as Shift held shows them. The key itself cannot be held
     * here (the game asks the window for it), so this screen, the showcase's own, asks the item for the page.
     */
    static void c2InventoryShifted() {
        Minecraft mc = Minecraft.getInstance();
        mc.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player) {
            @Override
            protected List<net.minecraft.network.chat.Component> getTooltipFromContainerItem(ItemStack stack) {
                return stack.getTooltipLines(Item.TooltipContext.of(mc.level), mc.player,
                        new net.neoforged.neoforge.client.ClientTooltipFlag(false, false, true, false, false));
            }
        });
    }

    /** On the client: the mouse over a slot of the open inventory (its tooltip). */
    static void c2HoverSlot(int index) {
        if (!(Minecraft.getInstance().screen instanceof net.minecraft.client.gui.screens.inventory.InventoryScreen s)) return;
        var slot = s.getMenu().slots.get(index);
        b2bMouse(s.getGuiLeft() + slot.x + 8, s.getGuiTop() + slot.y + 8);
    }

    /** On the client: the jump key held or let go, as the keyboard does it. */
    private static void c2Jump(boolean down) {
        Minecraft.getInstance().options.keyJump.setDown(down);
    }

    /** Logs where the player is at a move's frame (its height tells a second jump from a first, a hover from a fall). */
    private static void c2Height(ServerPlayer p, String shot) {
        com.mojang.logging.LogUtils.getLogger().info("[Showcase] c2 {}: player at {} {} {}, on the ground {}", shot,
                String.format(java.util.Locale.ROOT, "%.2f", p.getX()), String.format(java.util.Locale.ROOT, "%.2f", p.getY()),
                String.format(java.util.Locale.ROOT, "%.2f", p.getZ()), p.onGround());
    }

    /**
     * C2's frames after the station's and the hits': Hunter's Sight's glow and Second Skin's barrier; the two pages of a
     * piece's tooltip and a splitter's, and the two effects' icons; Double Jump, Air Step and the Magma splitters' fire; the
     * Codex's contents, its perks and sockets, and the weapons' pointer to them; JEI's Sockets category and each kind's
     * perk page. Every frame is set up in steps without a shot before it, so each can be shot alone. Nothing here lies
     * south of the player's view: the station block still stands there.
     */
    private static void c2Rest() {
        c2Looks();
        c2Tooltips();
        c2Moves();
        STEPS.add(new Step(10, Showcase::c2PerkFramesDone, null, 0, 0, CameraType.FIRST_PERSON));
        // The Codex, English then German: the contents' second spread with the chapter's row, every spread of the chapter's
        // two sections (the counts are the log's), the weapons chapter's spread with its pointer to them
        for (boolean german : new boolean[]{false, true}) {
            String suffix = german ? "_de" : "";
            c2Codex("c2_codex_contents" + suffix, german, 0, () -> GuideScreen.openFrontSpread(1));
            c2Codex("c2_codex_perks" + suffix, german, german ? 9 : 8, () -> GuideScreen.open("builds", "evolution_perks"));
            c2Codex("c2_codex_sockets" + suffix, german, german ? 5 : 4, () -> GuideScreen.open("builds", "evolution_sockets"));
            c2Codex("c2_codex_weapon_pointer" + suffix, german, 0, () -> GuideScreen.openSpread("weapons", 6));
        }
        c2Client(10, () -> {
            c2LanguageBack();
            Minecraft.getInstance().setScreen(null);
        });
        if (c2JeiLoaded()) c2Jei();
    }

    /**
     * Two armour perks by day. Hunter's Sight (an Imperial helmet at stage II): the wearer looks at a husk 8 blocks ahead,
     * then turns 20 degrees off it, so the frame from behind shows both: the husk it looked at keeps its white outline, the
     * one beside, never under the crosshair, has none. Second Skin (an Imperial chestplate at stage IV): the barrier's two
     * yellow hearts over the health bar, HUD on.
     */
    private static void c2Looks() {
        STEPS.add(new Step(20, p -> {
            c2PerkStage(p, 0, ItemStack.EMPTY, new double[]{8.5, -9.5}, new double[]{13.1, -8});
            p.setItemSlot(EquipmentSlot.HEAD, c2Built(com.celestialascent.empire.Empire.HELMET.get(), 2, PerkId.HUNTERS_SIGHT));
            cmd(p, "tp @s 8.5 200 -1.5 180 5");
        }, null, 0, 0, CameraType.THIRD_PERSON_BACK));
        STEPS.add(new Step(10, p -> cmd(p, "tp @s 8.5 200 -1.5 200 12"), null, 0, 0, CameraType.THIRD_PERSON_BACK));
        c2Frame("c2_hunters_sight", CameraType.THIRD_PERSON_BACK);
        STEPS.add(new Step(30, p -> {
            c2PerkStage(p, 10, ItemStack.EMPTY);
            p.setItemSlot(EquipmentSlot.CHEST, c2Built(com.celestialascent.empire.Empire.CHESTPLATE.get(), 4, PerkId.PADDING, PerkId.BULWARK,
                    PerkId.SECOND_SKIN)); // its tick makes the room (+4 max absorption) and fills it
        }, null, 0, 0, CameraType.FIRST_PERSON));
        c2Frame("hud_c2_second_skin", CameraType.FIRST_PERSON);
    }

    /**
     * The builds' tooltips in the player's own inventory, in a window of 1920x1080, whose "Auto" GUI scale leaves 480x270
     * pixels: the smallest screen most players have. A worn Imperial helmet at stage IV, II and III chosen, IV still open, V
     * picked, with two Sentinel Construct splitters: the boots hold two more and come first in the count, so its first is
     * the third copy and its second past the cap; its own page, then (in English) its set's as Shift shows it. A Frost
     * Titan splitter with its two powers. Then the Bleeding and Armor Broken icons beside the inventory, the window as before.
     */
    private static void c2Tooltips() {
        STEPS.add(new Step(10, p -> {
            c2PerkStage(p, 10, ItemStack.EMPTY);
            cmd(p, "effect clear @s"); // no effect beside the inventory
            p.setItemSlot(EquipmentSlot.HEAD, c2Socketed(c2Built(com.celestialascent.empire.Empire.HELMET.get(), 4, PerkId.HUNTERS_SIGHT, PerkId.VIGILANCE,
                    PerkId.FOCUS), "sentinel_construct", "sentinel_construct"));
            p.setItemSlot(EquipmentSlot.FEET, c2Socketed(c2Built(com.celestialascent.empire.Empire.BOOTS.get(), 4), "sentinel_construct", "sentinel_construct"));
            p.getInventory().setItem(0, c2Splitters("frost_titan", 1));
        }, null, 0, 0, CameraType.FIRST_PERSON));
        c2Client(10, () -> {
            var window = Minecraft.getInstance().getWindow();
            if (c2WindowBefore == null) c2WindowBefore = new int[]{window.getScreenWidth(), window.getScreenHeight()};
            window.setWindowed(1920, 1080);
        });
        int helmet = net.minecraft.world.inventory.InventoryMenu.ARMOR_SLOT_START, splitter = net.minecraft.world.inventory.InventoryMenu.USE_ROW_SLOT_START;
        c2Client(10, () -> {
            c2Inventory();
            var window = Minecraft.getInstance().getWindow();
            com.mojang.logging.LogUtils.getLogger().info("[Showcase] c2 tooltips: window {}x{}, GUI scale {} (option {}), {}x{} GUI pixels", window.getWidth(),
                    window.getHeight(), window.getGuiScale(), Minecraft.getInstance().options.guiScale().get(), window.getGuiScaledWidth(), window.getGuiScaledHeight());
        });
        c2Client(9, () -> c2HoverSlot(helmet));
        c2Frame("c2_tooltip_stones", CameraType.FIRST_PERSON);
        c2Client(9, () -> c2HoverSlot(splitter));
        c2Frame("c2_tooltip_splitter", CameraType.FIRST_PERSON);
        c2Client(10, Showcase::c2InventoryShifted);
        c2Client(9, () -> c2HoverSlot(helmet));
        c2Frame("c2_tooltip_set", CameraType.FIRST_PERSON);
        c2Client(10, () -> inGerman(Showcase::c2Inventory));
        c2Client(9, () -> c2HoverSlot(helmet));
        c2Frame("c2_tooltip_stones_de", CameraType.FIRST_PERSON);
        c2Client(9, () -> c2HoverSlot(splitter));
        c2Frame("c2_tooltip_splitter_de", CameraType.FIRST_PERSON);
        c2Client(10, () -> {
            Minecraft.getInstance().setScreen(null);
            c2LanguageBack();
            if (c2WindowBefore != null) Minecraft.getInstance().getWindow().setWindowed(c2WindowBefore[0], c2WindowBefore[1]);
            c2WindowBefore = null;
        });
        STEPS.add(new Step(10, p -> {
            c2PerkStage(p, 10, ItemStack.EMPTY);
            cmd(p, "effect clear @s");
            cmd(p, "effect give @s celestialascent:bleeding 30 0 true");
            cmd(p, "effect give @s celestialascent:armor_broken 30 2 true");
        }, null, 0, 0, CameraType.FIRST_PERSON));
        c2Client(10, () -> {
            c2EffectNames = true;
            if (c2JeiLoaded()) c2SearchBefore = com.celestialascent.compat.jei.JeiShowcase.search("~");
            c2Inventory();
        });
        c2Client(9, () -> b2bMouse(0, 0));
        c2Frame("hud_c2_perk_effects", CameraType.FIRST_PERSON);
        c2Client(5, () -> {
            Minecraft.getInstance().setScreen(null);
            c2EffectNames = false;
            if (c2JeiLoaded() && c2SearchBefore != null) com.celestialascent.compat.jei.JeiShowcase.search(c2SearchBefore);
            c2SearchBefore = null;
        });
    }

    /** Whether the inventory shows its effects with their names (JEI shrinks them to their icons beside its item list). */
    private static boolean c2EffectNames;
    /** The search text of JEI's item list before the effects' frame, which empties the list (null outside it). */
    private static String c2SearchBefore;

    private static boolean c2JeiLoaded() {
        return net.neoforged.fml.ModList.get().isLoaded("jei");
    }

    /** After JEI's listener: the effects in full for the frame that shows them. */
    @SubscribeEvent(priority = net.neoforged.bus.api.EventPriority.LOWEST)
    public static void showcaseEffects(net.neoforged.neoforge.client.event.ScreenEvent.RenderInventoryMobEffects e) {
        if (ENABLED && c2EffectNames) e.setCompact(false);
    }

    /**
     * Two boots perks and a weapon power by day, from behind the player. Double Jump (Imperial boots at stage V, with
     * Spring): the jump key pressed on the floor, then again near the top, so the client sends its payload and the server
     * jumps; the frame near the second jump's top, the feet over a wall of 3 blocks that a single jump with Spring (2.25)
     * does not clear. Air Step: pushed west off a ledge of 3 blocks without a jump, seen from the side while it hovers past the
     * edge. The Magma Titan's splitters (three in a sword): a husk struck by a real swing burns, its red flash gone.
     */
    private static void c2Moves() {
        STEPS.add(new Step(20, p -> {
            c2PerkStage(p, 26, ItemStack.EMPTY);
            cmd(p, "fill -3 200 -7 3 202 -7 minecraft:polished_andesite");
            cmd(p, "fill -3 201 -7 3 201 -7 minecraft:smooth_quartz");
            cmd(p, "tp @s 0.5 200 -5.6 180 26");
            p.setItemSlot(EquipmentSlot.FEET, c2Built(com.celestialascent.empire.Empire.BOOTS.get(), 5, PerkId.LIGHT_FOOT, PerkId.SPRING, PerkId.STOMPER,
                    PerkId.DOUBLE_JUMP));
        }, null, 0, 0, CameraType.THIRD_PERSON_BACK));
        STEPS.add(new Step(3, p -> client(() -> c2Jump(true)), null, 0, 0, CameraType.THIRD_PERSON_BACK)); // from the floor
        STEPS.add(new Step(4, p -> client(() -> c2Jump(false)), null, 0, 0, CameraType.THIRD_PERSON_BACK));
        STEPS.add(new Step(3, p -> client(() -> c2Jump(true)), null, 0, 0, CameraType.THIRD_PERSON_BACK)); // in the air
        STEPS.add(new Step(3, p -> client(() -> c2Jump(false)), null, 0, 0, CameraType.THIRD_PERSON_BACK));
        STEPS.add(new Step(1, p -> c2Height(p, "c2_double_jump"), "c2_double_jump", 0, 0, CameraType.THIRD_PERSON_BACK));
        STEPS.add(new Step(30, p -> {
            cmd(p, "fill -3 200 -7 3 202 -7 minecraft:air");
            c2PerkStage(p, 12, ItemStack.EMPTY);
            cmd(p, "fill 3 200 -9 6 202 -3 minecraft:polished_andesite");
            p.setItemSlot(EquipmentSlot.FEET, c2Built(com.celestialascent.empire.Empire.BOOTS.get(), 5, PerkId.LIGHT_FOOT, PerkId.SPRING, PerkId.STOMPER,
                    PerkId.AIR_STEP));
            cmd(p, "tp @s 3.4 203 -6 180 12");
        }, null, 0, 0, CameraType.THIRD_PERSON_BACK));
        STEPS.add(new Step(8, p -> {
            p.setDeltaMovement(-0.5, 0, 0);
            p.hurtMarked = true; // the motion goes to the client, which moves the player off the edge
        }, null, 0, 0, CameraType.THIRD_PERSON_BACK));
        STEPS.add(new Step(1, p -> c2Height(p, "c2_air_step"), "c2_air_step", 0, 0, CameraType.THIRD_PERSON_BACK));
        STEPS.add(new Step(20, p -> {
            cmd(p, "fill 3 200 -9 6 202 -3 minecraft:air");
            c2PerkStage(p, 20, ItemStack.EMPTY, new double[]{0, -7.7});
            c2Hold(p, "magma_titan", "magma_titan", "magma_titan");
        }, null, 0, 0, CameraType.THIRD_PERSON_BACK));
        STEPS.add(new Step(14, p -> {
            var husk = c2Nearest(p);
            if (husk == null) return;
            p.attack(husk);
            p.swing(net.minecraft.world.InteractionHand.MAIN_HAND, true);
            cmd(p, "tp @s 0 200 -6 132 22"); // the view off the struck husk, to the north-west and from above
        }, null, 0, 0, CameraType.THIRD_PERSON_BACK));
        c2Frame("c2_magma_fire", CameraType.THIRD_PERSON_BACK);
    }

    /**
     * A C2 Codex section's frames: the spread {@code open} opens ({@code shot}), then the {@code more} after it
     * ({@code shot_next}, {@code shot_next_2}, ...), in German first if {@code german}. Each frame logs the spread it shows
     * (GuideScreen.showcasePlace), so the counts can be checked against the Codex; every page turn is a step without a shot.
     */
    private static void c2Codex(String shot, boolean german, int more, Runnable open) {
        c2Client(24, () -> {
            if (german) inGerman(open);
            else open.run();
        });
        STEPS.add(new Step(1, p -> c2Where(shot), shot, 0, 0, CameraType.FIRST_PERSON));
        for (int k = 1; k <= more; k++) {
            String next = shot + (k == 1 ? "_next" : "_next_" + k);
            c2Client(24, () -> {
                if (Minecraft.getInstance().screen instanceof GuideScreen g) g.keyPressed(org.lwjgl.glfw.GLFW.GLFW_KEY_RIGHT, 0, 0);
            });
            STEPS.add(new Step(1, p -> c2Where(next), next, 0, 0, CameraType.FIRST_PERSON));
        }
    }

    /** Logs the Codex spread a C2 frame shows, with the language. */
    private static void c2Where(String shot) {
        client(() -> com.mojang.logging.LogUtils.getLogger().info("[Showcase] c2 {}: codex {} ({})", shot, GuideScreen.showcasePlace(),
                Minecraft.getInstance().options.languageCode));
    }

    /**
     * JEI's Sockets category (each boss's splitter with its two powers) in English and German, and each item kind's perk
     * page on its Imperial item, the sword's in German too; the mouse off the page. JEI reads its information pages' text
     * once, when it starts: a reload of the server's data starts it anew in the language of the moment. Only called with
     * JEI loaded.
     */
    private static void c2Jei() {
        c2JeiFrame("c2_jei_sockets", com.celestialascent.compat.jei.JeiShowcase::showSockets);
        for (var kind : com.celestialascent.evolution.perk.PerkKind.values()) c2JeiFrame("c2_jei_perks_" + kind.key(), () -> c2PerkPage(kind));
        c2Client(20, () -> inGerman(() -> {}));
        STEPS.add(new Step(60, p -> cmd(p, "reload"), null, 0, 0, CameraType.FIRST_PERSON));
        c2JeiFrame("c2_jei_sockets_de", com.celestialascent.compat.jei.JeiShowcase::showSockets);
        c2JeiFrame("c2_jei_perks_sword_de", () -> c2PerkPage(com.celestialascent.evolution.perk.PerkKind.SWORD));
        c2Client(10, () -> {
            Minecraft.getInstance().setScreen(null);
            c2LanguageBack();
        });
        STEPS.add(new Step(60, p -> cmd(p, "reload"), null, 0, 0, CameraType.FIRST_PERSON));
    }

    private static void c2JeiFrame(String shot, Runnable open) {
        c2Client(20, open);
        c2Client(19, () -> b2bMouse(0, 0));
        c2Frame(shot, CameraType.FIRST_PERSON);
    }

    /** On the client: JEI's information page of a kind's Imperial item. */
    private static void c2PerkPage(com.celestialascent.evolution.perk.PerkKind kind) {
        com.celestialascent.compat.jei.JeiShowcase.showInfo(new ItemStack(c2KindItem(kind)));
    }

    // ------------------------------------------------------------------ the Storm Titan (Titans lane)

    /** Where the Storm Titan stands in its shots, facing north (-z); its target stands north of it. */
    private static final double ST_X = 0, ST_Y = 200, ST_Z = 12;
    /** The floor of its shots: dark, so the yellow zones and the white lightning read on it. */
    private static final String ST_FLOOR = "polished_deepslate";
    /** The latest impact tick of a Storm Titan attack, so a frozen shot waits long enough for its /tick step. */
    private static final int ST_LATEST_IMPACT = 25;

    /**
     * The Storm Titan's full tour (Bosses 2.0, guide section 7):
     * <ul>
     *   <li>the intro with its card, EN and DE, and frozen at its clip ticks ({@link #stormIntroShots});</li>
     *   <li>every attack frozen two ticks before its impact (the zones nearly full), on its impact tick ({@code _impact},
     *       from a player's eye height), at named poses before it ({@code _windup_t<k>}) and after it ({@code _pose_t<k>}),
     *       and moments after it ({@code _t<k>}): the bolts, the gust, the spear in flight and
     *       its burst, the dash, the chain's leaps between three pigs, the static fields' pulse, the tempest's ring with
     *       its gaps, the eye's closing wall;</li>
     *   <li>the stage changes, the stagger and the death (cinematic and plain) at their clip ticks, the blends round an
     *       attack and a stagger, the hover and glide loops per stage, the anti-air bolt ({@link #stormSceneShots},
     *       {@link #stormBlendShots}, {@link #stormLoopShots});</li>
     *   <li>the arena before, at stage 2 (the lightning rods have grown), at stage 3, during the fight (the rods' warning
     *       circles before a strike) and after (it must match before), and the stage change from in front;</li>
     *   <li>the Storm Wisp: up close, three beside the titan, its spawn, its zap (tell and impact), its death, at night.</li>
     * </ul>
     * Every step is named boss2_storm_titan_* or boss2_minion_storm_wisp*, so
     * -PshowcaseOnly="boss2_(storm_titan|minion_storm_wisp).*" runs exactly these.
     */
    private static void stormShots() {
        stormIntroShots();
        // {attack, phase, target, wide frames (ticks after the impact; -2: the zones nearly full), close frames (0: the
        // impact; -k: k ticks before it, the windup's pose; +k: after it)}
        Object[][] attacks = {
                {"lightning_call", 0, "stand", new int[]{-2, 2}, new int[]{-7, 0}},
                {"wind_gust", 0, "stand", new int[]{-2, 2}, new int[]{-3, 0}},
                {"thunder_clap", 0, "stand_near", new int[]{-2, 2}, new int[]{-4, 0}},
                {"thunder_spear", 0, "stand_far", new int[]{-2, 4, 8}, new int[]{-3, 0, 8}},
                {"sky_bolt", 0, "flier", new int[]{-2, 1}, new int[]{-5, 0}},
                {"storm_dash", 1, "stand_far", new int[]{-2, 3, 6}, new int[]{-2, 0, 9}},
                {"chain_lightning", 1, "pigs", new int[]{-2, 1, 16, 31}, new int[]{-3, 0, 15}}, // a tick after each leap (CHAIN_HOP 15)
                {"static_field", 1, "stand", new int[]{-2, 20}, new int[]{-5, 0}},
                {"tempest", 2, "stand_far", new int[]{-2, 12, 30}, new int[]{-2, 0, 20}},
                {"eye_of_storm", 2, "stand_far", new int[]{-2, 10, 30}, new int[]{-3, 0, 30}},
        };
        for (Object[] a : attacks) {
            for (int frame : (int[]) a[3]) stormAttackShot((String) a[0], (Integer) a[1], (String) a[2], frame, false);
            for (int frame : (int[]) a[4]) stormAttackShot((String) a[0], (Integer) a[1], (String) a[2], frame, true);
        }
        stormSceneShots();
        stormBlendShots();
        stormLoopShots();
        stormArenaShots();
        stormFxShots();
        stormMinionShots();
        STEPS.add(new Step(5, p -> {
            cmd(p, "tick unfreeze");
            cmd(p, "weather clear");
            discardBosses(p);
        }, null, 0, 0, CameraType.FIRST_PERSON));
    }

    /** {@link #aiStage}, clear weather (its stage change starts a storm), and nothing earlier shots left. */
    private static void stormStage(ServerPlayer p, int time) {
        aiStage(p, ST_FLOOR, time);
        cmd(p, "weather clear");
        cmd(p, "kill @e[type=minecraft:pig]");
        cmd(p, "kill @e[type=minecraft:item]");
        cmd(p, "kill @e[type=minecraft:lightning_bolt]");
        cmd(p, "kill @e[type=celestialascent:warning_zone]");
        cmd(p, "kill @e[type=celestialascent:storm_wisp]");
    }

    private static String stormSummon(int phase, boolean ai) {
        return "summon celestialascent:storm_titan " + ST_X + " " + ST_Y + " " + ST_Z + " {Rotation:[180f,0f],PersistenceRequired:1b,IntroDone:1b,Phase:"
                + phase + (ai ? "" : ",NoAI:1b") + "}";
    }

    /** One attack frame of the Storm Titan: a fresh stage, the titan in {@code phase} and its target, the attack forced, frozen. */
    private static void stormAttackShot(String id, int phase, String target, int frame, boolean close) {
        String shot = "boss2_storm_titan_" + id + (close ? (frame == 0 ? "_impact" : frame < 0 ? "_windup_t" + (-frame) : "_pose_t" + frame)
                : frame < 0 ? "" : "_t" + frame);
        step(40, shot + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
            cmd(p, "tick unfreeze");
            stormStage(p, 6000);
            cmd(p, stormSummon(phase, true));
            double z = ST_Z;
            switch (target) {
                case "pigs" -> {
                    cmd(p, "summon pig 0 200 " + (z - 6) + " {NoAI:1b,PersistenceRequired:1b,Rotation:[0f,0f]}");
                    cmd(p, "summon pig 5 200 " + (z - 9) + " {NoAI:1b,PersistenceRequired:1b,Rotation:[30f,0f]}");
                    cmd(p, "summon pig 9 200 " + (z - 13) + " {NoAI:1b,PersistenceRequired:1b,Rotation:[60f,0f]}");
                }
                case "flier" -> cmd(p, "summon armor_stand -3 207 " + (z - 7) + " {NoGravity:1b,ShowArms:1b,Rotation:[150f,0f],"
                        + "ArmorItems:[{id:\"minecraft:iron_boots\",count:1},{id:\"minecraft:iron_leggings\",count:1},"
                        + "{id:\"minecraft:elytra\",count:1},{id:\"minecraft:iron_helmet\",count:1}]}");
                case "stand_far" -> cmd(p, "summon armor_stand 0 200 " + (z - 10) + " {Rotation:[0f,0f]}");
                case "stand_near" -> cmd(p, "summon armor_stand 0 200 " + (z - 4) + " {Rotation:[0f,0f]}");
                default -> cmd(p, "summon armor_stand 0 200 " + (z - 6) + " {Rotation:[0f,0f]}");
            }
            boolean huge = id.equals("tempest") || id.equals("eye_of_storm");
            boolean high = id.equals("lightning_call") || id.equals("static_field") || id.equals("chain_lightning") || id.equals("storm_dash");
            if (close && id.equals("sky_bolt")) look(p, -9, 203, z - 12, -2, 205, z - 6);
            else if (close && id.equals("storm_dash") && frame > 0) look(p, -7.5, 201.5, z - 6, 0, 202.5, z - 12); // where it ends
            else if (close) stormEye(p);                                                              // a player's eye height
            else if (id.equals("sky_bolt")) look(p, -12, 205, z - 10, -1, 203, z - 4);
            else if (huge) look(p, -20, 226, z - 24, 0, 199, z);
            else if (high) look(p, -15, 216, z - 17, 0, 200, z - 4);
            else look(p, -11, 207, z - 11, 0, 200, z - 4);
        });
        step(Math.max(25, ST_LATEST_IMPACT + 1 + frame + 10), shot, 0, 0, CameraType.FIRST_PERSON, p -> {
            CelestialBoss titan = stormForce(p, id);
            if (titan == null) return;
            cmd(p, "tick freeze");
            cmd(p, "tick step " + (titan.attack(id).impactTick() + 1 + frame));
        });
    }

    /** Forces one of the Storm Titan's attacks on its target (the stand, pig or flier nearest it); the titan, or null. */
    private static CelestialBoss stormForce(ServerPlayer p, String id) {
        var level = p.serverLevel();
        CelestialBoss titan = level.getEntitiesOfClass(com.celestialascent.titans.StormTitan.class, p.getBoundingBox().inflate(48))
                .stream().findFirst().orElse(null);
        if (titan == null) return null;
        net.minecraft.world.entity.LivingEntity target = level.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class,
                        p.getBoundingBox().inflate(48), e -> e instanceof net.minecraft.world.entity.decoration.ArmorStand
                                || e instanceof net.minecraft.world.entity.animal.Pig)
                .stream().min(java.util.Comparator.comparingDouble(e -> e.distanceToSqr(titan))).orElse(null);
        if (target == null) return null;
        titan.setTarget(target);
        titan.forceAttack(id, target);
        return titan;
    }

    /**
     * The arena: the dark floor with a grass patch (short grass and a poppy on it) and a torch, seen from above before,
     * at stage 2 (six lightning rods have grown in a ring round the titan, two Storm Wisps came out), at stage 3, during
     * the fight (the rods' warning circles before a strike) and after the death scene (it must match before); then the
     * stage change from in front at eye height (the rods growing, each with a bolt).
     */
    private static void stormArenaShots() {
        step(40, "boss2_storm_titan_arena_before", 0, 0, CameraType.FIRST_PERSON, p -> {
            cmd(p, "tick unfreeze");
            stormStage(p, 6000);
            cmd(p, "fill -8 199 9 -5 199 15 minecraft:grass_block");
            cmd(p, "fill -8 200 9 -5 200 15 minecraft:short_grass");
            cmd(p, "setblock -6 200 12 minecraft:poppy");
            cmd(p, "setblock 6 200 4 minecraft:torch");
            cmd(p, stormSummon(0, true));
            look(p, -20, 222, ST_Z - 22, 0, 199, ST_Z);
        });
        step(60, "boss2_storm_titan_arena_phase2", 0, 0, "data merge entity @e[type=celestialascent:storm_titan,limit=1] {Health:320f}");
        step(80, "boss2_storm_titan_arena_phase3", 0, 0, "data merge entity @e[type=celestialascent:storm_titan,limit=1] {Health:150f}");
        // During: the rods' warning circles before a strike (its own attacks on hold, its wisps gone).
        step(5, "boss2_storm_titan_arena_during_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
            cmd(p, "kill @e[type=celestialascent:storm_wisp]");
            cmd(p, "weather clear");
            var titan = p.serverLevel().getEntitiesOfClass(com.celestialascent.titans.StormTitan.class, p.getBoundingBox().inflate(48))
                    .stream().findFirst().orElse(null);
            if (titan == null) return;
            for (var a : titan.moveset()) titan.setCooldown(a, 10_000);
            titan.strikeRodsIn(30); // the warning circles show from 10 ticks on
        });
        step(18, "boss2_storm_titan_arena_during", 0, 0, CameraType.FIRST_PERSON, p -> {});
        step(170, "boss2_storm_titan_arena_after", 0, 0, CameraType.FIRST_PERSON, p -> {
            cmd(p, "kill @e[type=celestialascent:storm_titan]");
            cmd(p, "kill @e[type=celestialascent:storm_wisp]");
            cmd(p, "weather clear");
        });
        step(30, "boss2_storm_titan_stage_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
            stormStage(p, 6000);
            cmd(p, stormSummon(0, true));
            look(p, 0, 202, ST_Z - 15, 0, 202, ST_Z);
        });
        step(16, "boss2_storm_titan_stage2", 0, 0, "data merge entity @e[type=celestialascent:storm_titan,limit=1] {Health:320f}");
        step(60, "boss2_storm_titan_stage2_end", 0, 0, CameraType.FIRST_PERSON, p -> cmd(p, "weather clear"));
        step(30, "boss2_storm_titan_stage3_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
            stormStage(p, 6000);
            cmd(p, stormSummon(1, true));
            look(p, 0, 202, ST_Z - 15, 0, 202, ST_Z);
        });
        step(26, "boss2_storm_titan_stage3", 0, 0, "data merge entity @e[type=celestialascent:storm_titan,limit=1] {Health:150f}");
        step(60, "boss2_storm_titan_stage3_end", 0, 0, CameraType.FIRST_PERSON, p -> cmd(p, "weather clear"));
    }

    // ------------------------------------------------------------------ the Storm Titan's effects (stage c, Fx 2.0)

    /**
     * Its drawn lightning (stage c): every attack's effect at its key moments (the windup, the impact, the peak), from
     * above and from a player's eyes, by day and by night where the light matters; the sky's strikes, the rods charging
     * and struck, its storm over the arena (the rain, from outside and inside), the stage-change
     * burst. Named boss2_storm_titan_fx_*: {@code -PshowcaseOnly="boss2_storm_titan_fx.*"} runs exactly these.
     */
    private static void stormFxShots() {
        double z = ST_Z;
        Consumer<ServerPlayer> wide = p -> look(p, -15, 216, z - 17, 0, 200, z - 4);
        Consumer<ServerPlayer> huge = p -> look(p, -20, 226, z - 24, 0, 199, z);
        Consumer<ServerPlayer> eye = p -> look(p, -6, 200, z - 10, 0, 202.5, z - 3);           // a fighter's eyes
        Consumer<ServerPlayer> close = p -> look(p, -4.6, 200, z - 6.2, 0, 202.4, z);
        stormFx("lightning_call_windup", "lightning_call", 0, "stand", -4, false, wide);
        stormFx("lightning_call", "lightning_call", 0, "stand", 1, false, wide);
        stormFx("lightning_call_night", "lightning_call", 0, "stand", 1, true, wide);
        stormFx("lightning_call_eye", "lightning_call", 0, "stand", 1, false, eye);
        stormFx("wind_gust", "wind_gust", 0, "stand", 1, false, p -> look(p, -9, 205, z - 9, 0, 201, z - 6));
        stormFx("wind_gust_t4", "wind_gust", 0, "stand", 4, false, p -> look(p, -9, 205, z - 9, 0, 201, z - 6));
        stormFx("wind_gust_eye", "wind_gust", 0, "stand", 2, false, p -> look(p, 1.5, 200, z - 13, 0, 202, z));
        stormFx("thunder_clap", "thunder_clap", 0, "stand_near", 1, false, p -> look(p, -10, 206, z - 10, 0, 200, z));
        stormFx("thunder_clap_t4", "thunder_clap", 0, "stand_near", 4, false, p -> look(p, -10, 206, z - 10, 0, 200, z));
        stormFx("thunder_clap_night", "thunder_clap", 0, "stand_near", 2, true, close);
        stormFx("thunder_spear_burst", "thunder_spear", 0, "stand_far", 8, false, wide);
        stormFx("thunder_spear_burst_night", "thunder_spear", 0, "stand_far", 9, true, eye);
        stormFx("sky_bolt", "sky_bolt", 0, "flier", 1, false, p -> look(p, -12, 205, z - 10, -1, 203, z - 4));
        stormFx("sky_bolt_night", "sky_bolt", 0, "flier", 1, true, p -> look(p, -12, 205, z - 10, -1, 203, z - 4));
        stormFx("storm_dash_t2", "storm_dash", 1, "stand_far", 2, false, wide);
        stormFx("storm_dash_t5", "storm_dash", 1, "stand_far", 5, true, eye);
        stormFx("chain_lightning", "chain_lightning", 1, "pigs", 1, false, wide);
        stormFx("chain_lightning_t16", "chain_lightning", 1, "pigs", 16, true, wide);
        stormFx("chain_lightning_t31_eye", "chain_lightning", 1, "pigs", 31, true, p -> look(p, -8, 200, z - 3, 4, 201, z - 10));
        stormFx("static_field", "static_field", 1, "stand", 2, false, wide);
        stormFx("static_field_pulse", "static_field", 1, "stand", 20, false, close);
        stormFx("static_field_night", "static_field", 1, "stand", 41, true, wide);
        stormFx("tempest_windup", "tempest", 2, "stand_far", -4, true, huge);
        stormFx("tempest_t6", "tempest", 2, "stand_far", 6, false, huge);
        stormFx("tempest_t24", "tempest", 2, "stand_far", 24, false, huge);
        stormFx("tempest_t44_night", "tempest", 2, "stand_far", 44, true, huge);
        stormFx("tempest_t20_eye", "tempest", 2, "stand_far", 20, false, p -> look(p, 0, 200, z - 14, 0, 201.5, z));
        stormFx("eye_of_storm_windup", "eye_of_storm", 2, "stand_far", -5, false, huge);
        stormFx("eye_of_storm_t2", "eye_of_storm", 2, "stand_far", 2, false, huge);
        stormFx("eye_of_storm_t20", "eye_of_storm", 2, "stand_far", 20, false, huge);
        stormFx("eye_of_storm_t40_night", "eye_of_storm", 2, "stand_far", 40, true, huge);
        stormFx("eye_of_storm_t14_outside", "eye_of_storm", 2, "stand_far", 14, false, p -> look(p, -2, 200, z - 19, 0, 203, z));
        stormFx("eye_of_storm_t30_inside", "eye_of_storm", 2, "stand_far", 30, false, p -> look(p, -2.5, 200, z - 2.5, 4, 203, z - 10));
        // The sky's strike and the rods: stage 2, a strike called at a spot, then a rods' cycle (warning: charging; struck).
        for (boolean night : new boolean[]{false, true}) {
            String sfx = night ? "_night" : "";
            step(60, "boss2_storm_titan_fx_rods" + sfx + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
                cmd(p, "tick unfreeze");
                stormStage(p, night ? 18000 : 6000);
                cmd(p, stormSummon(0, true));
                look(p, -14, 210, z - 16, 0, 200, z);
            });
            step(70, null, 0, 0, "data merge entity @e[type=celestialascent:storm_titan,limit=1] {Health:320f}");
            step(4, null, 0, 0, CameraType.FIRST_PERSON, p -> {
                cmd(p, "kill @e[type=celestialascent:storm_wisp]");
                var titan = stormTitan(p);
                if (titan == null) return;
                for (var a : titan.moveset()) titan.setCooldown(a, 10_000);
                titan.setSkyCalm(true);
                titan.strikeRodsIn(ST_ROD_WARN + 12);
                titan.skyStrikeAt(new Vec3(-4.5, 200, z - 7.5));
            });
            // From the call: the rods warn on tick 12 (charging), the sky's strike falls on 20, the rods strike on 32.
            step(12, "boss2_storm_titan_fx_rods_charging" + sfx, 0, 0, CameraType.FIRST_PERSON, p -> {});
            step(5, "boss2_storm_titan_fx_sky_strike" + sfx, 0, 0, CameraType.FIRST_PERSON, p -> {});
            step(12, "boss2_storm_titan_fx_rods_struck" + sfx, 0, 0, CameraType.FIRST_PERSON, p -> {});
        }
        // Its storm over the arena from stage 2: from outside, from a fighter's eyes inside, by day and night.
        step(40, "boss2_storm_titan_fx_storm_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
            cmd(p, "tick unfreeze");
            stormStage(p, 6000);
            cmd(p, stormSummon(0, true)); // with its AI (a stage change runs in its AI tick), its moves held
            look(p, 0, 202, z - 15, 0, 202, z);
        });
        step(3, null, 0, 0, CameraType.FIRST_PERSON, p -> {
            var titan = stormTitan(p);
            if (titan == null) return;
            for (var a : titan.moveset()) titan.setCooldown(a, 10_000);
            titan.setSkyCalm(true);
        });
        step(3, "boss2_storm_titan_fx_stage2_burst_t2", 0, 0, "data merge entity @e[type=celestialascent:storm_titan,limit=1] {Health:320f}");
        step(4, "boss2_storm_titan_fx_stage2_burst_t6", 0, 0, CameraType.FIRST_PERSON, p -> {});
        step(80, null, 0, 0, CameraType.FIRST_PERSON, p -> cmd(p, "kill @e[type=celestialascent:storm_wisp]"));
        step(25, "boss2_storm_titan_fx_storm_inside", 0, 0, CameraType.FIRST_PERSON, p -> look(p, -5, 200, z - 8, 0, 203, z));
        step(25, "boss2_storm_titan_fx_storm_outside", 0, 0, CameraType.FIRST_PERSON, p -> look(p, -2, 203, z - 48, 0, 206, z));
        step(25, "boss2_storm_titan_fx_storm_high", 0, 0, CameraType.FIRST_PERSON, p -> look(p, -30, 232, z - 40, 0, 205, z));
        step(25, "boss2_storm_titan_fx_storm_inside_night", 0, 0, CameraType.FIRST_PERSON, p -> {
            cmd(p, "time set 18000");
            look(p, -5, 200, z - 8, 0, 203, z);
        });
        step(25, "boss2_storm_titan_fx_storm_outside_night", 0, 0, CameraType.FIRST_PERSON, p -> look(p, -2, 203, z - 48, 0, 206, z));
        step(5, null, 0, 0, CameraType.FIRST_PERSON, p -> {
            cmd(p, "time set 6000");
            discardBosses(p);
        });
    }

    /** The rods' warning (StormTitan.ROD_WARN), for the rods' frames above. */
    private static final int ST_ROD_WARN = com.celestialascent.titans.StormTitan.ROD_WARN;

    /**
     * One frame of an attack's effect: a fresh stage (by night with {@code night}), the titan in {@code phase} and its
     * target, the camera, then the attack forced and frozen {@code frame} ticks after its impact (negative: before it).
     */
    private static void stormFx(String name, String id, int phase, String target, int frame, boolean night, Consumer<ServerPlayer> cam) {
        String shot = "boss2_storm_titan_fx_" + name;
        step(40, shot + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
            cmd(p, "tick unfreeze");
            stormStage(p, night ? 18000 : 6000);
            cmd(p, stormSummon(phase, true));
            double z = ST_Z;
            switch (target) {
                case "pigs" -> {
                    cmd(p, "summon pig 0 200 " + (z - 6) + " {NoAI:1b,PersistenceRequired:1b,Rotation:[0f,0f]}");
                    cmd(p, "summon pig 5 200 " + (z - 9) + " {NoAI:1b,PersistenceRequired:1b,Rotation:[30f,0f]}");
                    cmd(p, "summon pig 9 200 " + (z - 13) + " {NoAI:1b,PersistenceRequired:1b,Rotation:[60f,0f]}");
                }
                case "flier" -> cmd(p, "summon armor_stand -3 207 " + (z - 7) + " {NoGravity:1b,ShowArms:1b,Rotation:[150f,0f],"
                        + "ArmorItems:[{id:\"minecraft:iron_boots\",count:1},{id:\"minecraft:iron_leggings\",count:1},"
                        + "{id:\"minecraft:elytra\",count:1},{id:\"minecraft:iron_helmet\",count:1}]}");
                case "stand_far" -> cmd(p, "summon armor_stand 0 200 " + (z - 10) + " {Rotation:[0f,0f]}");
                case "stand_near" -> cmd(p, "summon armor_stand 0 200 " + (z - 4) + " {Rotation:[0f,0f]}");
                default -> cmd(p, "summon armor_stand 0 200 " + (z - 6) + " {Rotation:[0f,0f]}");
            }
            cam.accept(p);
        });
        step(Math.max(25, ST_LATEST_IMPACT + 1 + frame + 10), shot, 0, 0, CameraType.FIRST_PERSON, p -> {
            CelestialBoss titan = stormForce(p, id);
            if (titan == null) return;
            if (titan instanceof com.celestialascent.titans.StormTitan st) st.setSkyCalm(true);
            cmd(p, "tick freeze");
            cmd(p, "tick step " + (titan.attack(id).impactTick() + 1 + frame));
        });
    }

    // ------------------------------------------------------------------ the Storm Titan's stage-b tour

    private static com.celestialascent.titans.StormTitan stormTitan(ServerPlayer p) {
        return p.serverLevel().getEntitiesOfClass(com.celestialascent.titans.StormTitan.class, p.getBoundingBox().inflate(48))
                .stream().findFirst().orElse(null);
    }

    /**
     * The camera of the Storm Titan's scene shots: in front of it to its right and above it, aimed at its feet, so the
     * titan stands in the upper half of the view, above the title card (aimed at its chest, the card covered it).
     */
    private static void stormClose(ServerPlayer p) {
        look(p, -5.5, 205, ST_Z - 9.5, 0, 199.4, ST_Z);
    }

    /** The camera of its pose shots: where a player fighting it stands, at a player's eye height, in front to its right. */
    private static void stormEye(ServerPlayer p) {
        look(p, -4.6, 200, ST_Z - 6.2, 0, 202.4, ST_Z);
    }

    /** A Storm Titan for the scene shots: stage {@code phase}, no intro, facing the camera; seen from the eye with {@code eye}. */
    private static void stormSceneSetup(ServerPlayer p, int phase, boolean ai, boolean eye) {
        cmd(p, "tick unfreeze");
        stormStage(p, 6000);
        cmd(p, stormSummon(phase, ai));
        if (eye) stormEye(p);
        else stormClose(p);
    }

    /**
     * The intro: the player's Storm Titan kill is forgotten first (the showcase player has defeated every boss: the
     * 40-tick veterans' intro, no card), given back after. The HUD shot comes 56 ticks in (it has burst out of its knot
     * of storm and risen, the card is in). Then the intro frozen at its clip ticks ({@link CelestialBoss#sceneTickOf}):
     * asleep in the knot (4), struck (12: the bolt), bursting out (16, 20: the cloud flying apart), rising (30), risen
     * (40), gathering the storm (60), the clap (84: bolts round it), the glare (100).
     */
    private static void stormIntroShots() {
        String summon = "summon celestialascent:storm_titan " + ST_X + " " + ST_Y + " " + ST_Z + " {Rotation:[180f,0f],PersistenceRequired:1b}";
        for (String sfx : new String[]{"", "_de"}) {
            step(40, "hud_boss2_storm_titan_intro" + sfx + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
                cmd(p, "tick unfreeze");
                stormStage(p, 6000);
                forgetKill(p, "storm_titan");
                if (sfx.equals("_de")) client(() -> {
                    if (languageBefore == null) languageBefore = Minecraft.getInstance().options.languageCode;
                    language("de_de");
                });
                look(p, 0, 204.5, ST_Z - 14, 0, 201, ST_Z);
            });
            step(56, "hud_boss2_storm_titan_intro" + sfx, 0, 0, CameraType.FIRST_PERSON, p -> {
                cmd(p, summon);
                look(p, 0, 204.5, ST_Z - 14, 0, 201, ST_Z);
            });
        }
        STEPS.add(new Step(10, p -> client(() -> {
            if (languageBefore != null) language(languageBefore);
            languageBefore = null;
        }), null, 0, 0, CameraType.FIRST_PERSON));
        for (int t : new int[]{4, 12, 16, 20, 30, 40, 60, 84, 100}) {
            step(20, "boss2_storm_titan_intro_t" + t + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
                cmd(p, "tick unfreeze");
                stormStage(p, 6000);
                forgetKill(p, "storm_titan");
                stormClose(p);
            });
            step(t + FROZEN_MARGIN, "boss2_storm_titan_intro_t" + t, 0, 0, CameraType.FIRST_PERSON, p -> {
                cmd(p, summon);
                cmd(p, "tick freeze");
                var titan = stormTitan(p);
                // The intro starts on the titan's first tick; its clip tick t shows sceneTickOf(INTRO, t) ticks later.
                if (titan != null) cmd(p, "tick step " + (1 + titan.sceneTickOf(com.celestialascent.boss.BossScene.INTRO, t)));
            });
        }
        STEPS.add(new Step(5, Showcase::restoreKills, null, 0, 0, CameraType.FIRST_PERSON)); // the kill back
    }

    /** The cinematic-scenes setting before the Storm Titan's plain death shots turned it off, until they put it back. */
    private static Boolean stormScenesBefore;

    /**
     * The scenes, frozen at their clip ticks ({@link CelestialBoss#sceneTickOf}): each stage change (6 curling in, 14 the
     * call to the sky as the rods rise or the bolts strike round it, 22, 40 the roar), the stagger (rocked, slumped with
     * its vortex sputtering, heaving, rising) and the death with cinematic scenes and without (the faster plain clip).
     */
    private static void stormSceneShots() {
        // The camera is a spectator here: the stage change's shockwave pushes every other player back.
        int[][] stages = {{1, 6}, {1, 14}, {1, 22}, {1, 40}, {2, 6}, {2, 14}, {2, 24}, {2, 40}};
        for (int[] st : stages) {
            int to = st[0], t = st[1];
            String shot = "boss2_storm_titan_phase" + (to + 1) + "_t" + t;
            step(30, shot + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
                stormSceneSetup(p, to - 1, true, false);
                cmd(p, "gamemode spectator");
            });
            step(t + FROZEN_MARGIN, shot, 0, 0, CameraType.FIRST_PERSON, p -> {
                cmd(p, "data merge entity @e[type=celestialascent:storm_titan,limit=1] {Health:" + (to == 1 ? 320 : 150) + "f}");
                cmd(p, "tick freeze");
                var titan = stormTitan(p);
                if (titan != null) cmd(p, "tick step " + (1 + titan.sceneTickOf(com.celestialascent.boss.BossScene.TRANSITION, t)));
            });
        }
        step(5, null, 0, 0, "gamemode creative");
        for (int t : new int[]{4, 12, 26, 42}) {
            String shot = "boss2_storm_titan_stagger" + (t == 12 ? "" : "_t" + t);
            step(30, shot + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> stormSceneSetup(p, 0, true, true));
            step(t + FROZEN_MARGIN, shot, 0, 0, CameraType.FIRST_PERSON, p -> {
                int lag = 0;
                for (CelestialBoss b : p.serverLevel().getEntitiesOfClass(CelestialBoss.class, p.getBoundingBox().inflate(32))) {
                    b.hurt(b.damageSources().indirectMagic(p, p), (float) (0.07 * b.effectiveMaxHealth())); // past its armor
                    b.addPoise(CelestialBoss.POISE_SHARE);
                    lag = b.clipLag();
                }
                cmd(p, "tick freeze");
                cmd(p, "tick step " + (t + 1 + lag));
            });
        }
        stormDeathShots("");
        // The plain death (fights.cinematicScenes off: 80 ticks): the same clip ticks, the faster clip; put back right after.
        STEPS.add(new Step(5, p -> {
            if (stormScenesBefore == null) stormScenesBefore = com.celestialascent.core.ModConfig.CINEMATIC_SCENES.get();
            com.celestialascent.core.ModConfig.CINEMATIC_SCENES.set(false);
        }, null, 0, 0, CameraType.FIRST_PERSON));
        stormDeathShots("_plain");
        STEPS.add(new Step(5, p -> {
            cmd(p, "tick unfreeze");
            if (stormScenesBefore != null) com.celestialascent.core.ModConfig.CINEMATIC_SCENES.set(stormScenesBefore);
            stormScenesBefore = null;
        }, null, 0, 0, CameraType.FIRST_PERSON));
    }

    /**
     * The death at clip ticks 25 (lightning arcing out of it into the ground), 81 (the last bolt striking it, its arms
     * flung up) and 100 (blown apart: its rings flung out, its cloud flying off), frozen on the DEATH tick that shows
     * each: {@code suffix} "" with cinematic scenes, "_plain" without.
     */
    private static void stormDeathShots(String suffix) {
        // 94: gathered for the burst; 104: the arms flung off, tumbling (phase 3's animation round)
        String[] deaths = {"death_1", "death_2", "death_gather", "death_3", "death_burst"};
        int[] at = {25, 81, 94, 100, 104};
        for (int k = 0; k < deaths.length; k++) {
            int t = at[k];
            String shot = "boss2_storm_titan_" + deaths[k] + suffix;
            step(30, shot + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> stormSceneSetup(p, 0, true, false));
            step(t + FROZEN_MARGIN, shot, 0, 0, CameraType.FIRST_PERSON, p -> {
                var titan = stormTitan(p);
                cmd(p, "kill @e[type=celestialascent:storm_titan]");
                cmd(p, "tick freeze");
                if (titan != null) cmd(p, "tick step " + titan.sceneTickOf(com.celestialascent.boss.BossScene.DEATH, t));
            });
        }
    }

    /**
     * The blends, frame by frame, from where a fighter stands: the tempest (a stage-3 attack, from idle_p3's hunch)
     * starting (0 = still idle, then 1 to 6 ticks), its end back into the idle (its last tick to 6 after), and the head
     * as a stagger starts (the look fades out while the stagger clip takes the head over). The vortex rings spin on
     * through every frame (the renderer's spin, StormTitan.spinningBones).
     */
    private static void stormBlendShots() {
        int tempest = 96;
        stormSequence("boss2_storm_titan_blend_start", 2, true, p -> stormForce(p, "tempest"), 0, new int[]{1, 2, 3, 4, 5, 6});
        stormSequence("boss2_storm_titan_blend_end", 2, true, p -> stormForce(p, "tempest"), tempest - 2,
                new int[]{tempest, tempest + 1, tempest + 2, tempest + 4, tempest + 6});
        stormSequence("boss2_storm_titan_blend_stagger", 0, false, p -> {
            for (CelestialBoss b : p.serverLevel().getEntitiesOfClass(CelestialBoss.class, p.getBoundingBox().inflate(32))) {
                b.hurt(b.damageSources().indirectMagic(p, p), (float) (0.07 * b.effectiveMaxHealth())); // past its armor
                b.addPoise(CelestialBoss.POISE_SHARE);
            }
        }, 0, new int[]{1, 2, 3, 4, 5, 7});
    }

    /** As {@link #tideSequence}, for the Storm Titan: its AI on, turned back to its stand as the frames freeze. */
    private static void stormSequence(String name, int phase, boolean stand, Consumer<ServerPlayer> start, int skip, int[] frames) {
        step(40, name + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
            stormSceneSetup(p, phase, true, true);
            if (stand) cmd(p, "summon armor_stand 0 200 " + (ST_Z - 10) + " {Rotation:[0f,0f]}");
        });
        step(10, skip > 0 ? null : name + "_t0", 0, 0, CameraType.FIRST_PERSON, p -> {
            cmd(p, "tick freeze");
            stormFaceStand(p);
        });
        int[] at = {0};
        for (int k : frames) {
            int from = at[0];
            at[0] = k;
            step(10 + (from == 0 ? skip : 0), name + "_t" + k, 0, 0, CameraType.FIRST_PERSON, p -> {
                if (from == 0) start.accept(p);
                cmd(p, "tick step " + (k - from));
            });
        }
        STEPS.add(new Step(5, p -> cmd(p, "tick unfreeze"), null, 0, 0, CameraType.FIRST_PERSON));
    }

    /** As {@link #tideFaceStand}, for the Storm Titan: turned back to where it was summoned facing, server and client. */
    private static void stormFaceStand(ServerPlayer p) {
        for (var t : p.serverLevel().getEntitiesOfClass(com.celestialascent.titans.StormTitan.class, p.getBoundingBox().inflate(48))) {
            t.setYRot(180);
            t.setYHeadRot(180);
            t.setYBodyRot(180);
        }
        client(() -> {
            for (var e : Minecraft.getInstance().level.entitiesForRendering()) {
                if (!(e instanceof com.celestialascent.titans.StormTitan t)) continue;
                t.setYRot(180);
                t.yRotO = 180;
                t.setYHeadRot(180);
                t.yHeadRotO = 180;
                t.setYBodyRot(180);
                t.yBodyRotO = 180;
            }
        });
    }

    /**
     * The base loops: the three hover loops side by side (stage 1, 2, 3 from left to right), each stage's alone, each
     * stage's glide across the view; the sky bolt from the side (anti-air: the bolt on the flier, a tick after the
     * thrust) and the minion beside its titan.
     */
    private static void stormLoopShots() {
        step(50, "boss2_storm_titan_idles", 0, 4, CameraType.FIRST_PERSON, p -> {
            cmd(p, "tick unfreeze");
            stormStage(p, 6000);
            for (int k = 0; k < 3; k++) {
                // looking south (+z), +x is on the left: stage 1 at +x
                cmd(p, "summon celestialascent:storm_titan " + ((1 - k) * 7) + " 200 8 {NoAI:1b,Rotation:[180f,0f],PersistenceRequired:1b,IntroDone:1b,Phase:" + k + "}");
            }
            cmd(p, "tp @s 0 203 -6 0 4");
        });
        for (int k = 0; k < 3; k++) {
            int phase = k;
            step(40, "boss2_storm_titan_idle_p" + (k + 1), 0, 0, CameraType.FIRST_PERSON, p -> stormSceneSetup(p, phase, false, true));
        }
        for (int k = 0; k < 3; k++) {
            int phase = k;
            String shot = "boss2_storm_titan_walk_p" + (k + 1);
            step(10, shot + "_setup", 0, 6, CameraType.FIRST_PERSON, p -> {
                cmd(p, "tick unfreeze");
                stormStage(p, 6000);
                cmd(p, "summon celestialascent:storm_titan -12 200 8 {Rotation:[-90f,0f],PersistenceRequired:1b,IntroDone:1b,Phase:" + phase + "}");
                look(p, -3.5, 202.5, -1, -7.5, 202.4, 8);
            });
            step(36, shot, 0, 6, CameraType.FIRST_PERSON, p -> {
                for (CelestialBoss b : p.serverLevel().getEntitiesOfClass(CelestialBoss.class, p.getBoundingBox().inflate(48))) {
                    b.getNavigation().moveTo(16, 200, 8, 1.0);
                }
            });
            step(6, shot + "_2", 0, 6, CameraType.FIRST_PERSON, p -> {});
        }
        step(40, "boss2_storm_titan_antiair_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
            cmd(p, "tick unfreeze");
            stormStage(p, 6000);
            cmd(p, stormSummon(0, true));
            cmd(p, "summon armor_stand 0 207 " + (ST_Z - 7) + " {NoGravity:1b,ShowArms:1b,Rotation:[180f,0f],"
                    + "ArmorItems:[{id:\"minecraft:iron_boots\",count:1},{id:\"minecraft:iron_leggings\",count:1},"
                    + "{id:\"minecraft:elytra\",count:1},{id:\"minecraft:iron_helmet\",count:1}]}");
            look(p, -11.5, 203.5, ST_Z - 4.5, 0, 205, ST_Z - 3.5);
        });
        step(36, "boss2_storm_titan_antiair", 0, 0, CameraType.FIRST_PERSON, p -> {
            CelestialBoss titan = stormForce(p, "sky_bolt");
            if (titan == null) return;
            cmd(p, "tick freeze");
            cmd(p, "tick step " + (titan.attack("sky_bolt").impactTick() + 1 + 1));
        });
        step(60, "boss2_storm_titan_minion", 0, 6, CameraType.FIRST_PERSON, p -> {
            cmd(p, "tick unfreeze");
            stormStage(p, 6000);
            CelestialBoss titan = showStorm(p, 0.5, 200, 10.5, 180);
            showWisp(p, titan, -3.0, 201.0, 6.0, 200, false);
            showWisp(p, titan, 3.6, 201.4, 5.6, 158, false);
            cmd(p, "tp @s 0.5 202.5 0 0 8");
        });
    }

    /** A Storm Titan without AI (no intro, it stands) for wisps to belong to. */
    private static CelestialBoss showStorm(ServerPlayer p, double x, double y, double z, float yaw) {
        CelestialBoss t = com.celestialascent.titans.Titans.STORM_TITAN.get().create(p.serverLevel());
        t.moveTo(x, y, z, yaw, 0);
        t.setYHeadRot(yaw);
        t.setYBodyRot(yaw);
        t.setNoAi(true);
        t.skipIntro();
        t.setPersistenceRequired();
        p.serverLevel().addFreshEntity(t);
        return t;
    }

    /** A Storm Wisp of that titan without AI (it hangs where put), facing {@code yaw}; {@code emerging}: it appears. */
    private static void showWisp(ServerPlayer p, CelestialBoss titan, double x, double y, double z, float yaw, boolean emerging) {
        var m = com.celestialascent.titans.Titans.STORM_WISP.get().create(p.serverLevel());
        m.moveTo(x, y, z, yaw, 0);
        m.setYHeadRot(yaw);
        m.setYBodyRot(yaw);
        m.setNoAi(true);
        m.setNoGravity(true);
        m.setBoss(titan);
        if (emerging) m.startEmerging();
        p.serverLevel().addFreshEntity(m);
    }

    /**
     * The Storm Wisp: up close in a front three-quarter view at its own height, three beside a Storm Titan for scale,
     * its spawn (out of the ground), the zap's tell and impact, its death caught mid-burst, and at night (its core, eye
     * and the tips of its slivers glow). The close-ups' titan stands behind the camera. Nothing has AI.
     */
    private static void stormMinionShots() {
        step(60, "boss2_minion_storm_wisp", 0, 6, CameraType.FIRST_PERSON, p -> {
            stormStage(p, 6000);
            CelestialBoss titan = showStorm(p, 0.5, 200, -24, 0);
            showWisp(p, titan, 0.5, 200.5, 4.5, 155, false);
            cmd(p, "gamemode spectator");
            cmd(p, "tp @s 0.5 199.4 2.2 0 6");
        });
        step(60, "boss2_minion_storm_wisp_group", 0, 4, CameraType.FIRST_PERSON, p -> {
            stormStage(p, 6000);
            CelestialBoss titan = showStorm(p, 0.5, 200, 9.5, 180);
            showWisp(p, titan, -2.6, 201.2, 5.4, 200, false);
            showWisp(p, titan, 3.2, 200.8, 4.9, 158, false);
            showWisp(p, titan, 1.0, 201.6, 3.2, 176, false);
            cmd(p, "gamemode spectator");
            cmd(p, "tp @s 0.5 200.7 -3.2 0 4");
        });
        // The stage first (its fills take the server a while), then the wisp, caught as it sparks up.
        step(30, "boss2_minion_storm_wisp_spawn_setup", 0, 10, CameraType.FIRST_PERSON, p -> {
            stormStage(p, 6000);
            showStorm(p, 0.5, 200, -24, 0);
            cmd(p, "gamemode spectator");
            cmd(p, "tp @s 0.5 199.4 2.2 0 10");
        });
        step(8, "boss2_minion_storm_wisp_spawn", 0, 10, CameraType.FIRST_PERSON, p -> {
            var titan = p.serverLevel().getEntitiesOfClass(com.celestialascent.titans.StormTitan.class, p.getBoundingBox().inflate(48))
                    .stream().findFirst().orElse(null);
            if (titan != null) showWisp(p, titan, 0.5, 200, 4.5, 160, true);
        });
        step(30, "boss2_minion_storm_wisp_swing_setup", 0, 6, CameraType.FIRST_PERSON, p -> {
            stormStage(p, 6000);
            CelestialBoss titan = showStorm(p, 0.5, 200, -24, 0);
            showWisp(p, titan, 0.5, 200.5, 4.5, 145, false);
            cmd(p, "gamemode spectator");
            cmd(p, "tp @s 0.5 199.4 2.2 0 6");
        });
        step(7, "boss2_minion_storm_wisp_swing", 0, 6, CameraType.FIRST_PERSON,
                p -> forShardlings(p, m -> m.triggerAnim("attack", "attack")));
        step(30, "boss2_minion_storm_wisp_swing_end", 0, 6, CameraType.FIRST_PERSON, p -> {});
        step(10, "boss2_minion_storm_wisp_swing_impact", 0, 6, CameraType.FIRST_PERSON,
                p -> forShardlings(p, m -> m.triggerAnim("attack", "attack")));
        step(30, "boss2_minion_storm_wisp_death_setup", 0, 6, CameraType.FIRST_PERSON, p -> {
            stormStage(p, 6000);
            CelestialBoss titan = showStorm(p, 0.5, 200, -24, 0);
            showWisp(p, titan, 0.5, 200.5, 4.5, 145, false);
            cmd(p, "gamemode spectator");
            cmd(p, "tp @s 0.5 199.4 2.2 0 6");
        });
        step(13, "boss2_minion_storm_wisp_death", 0, 6, CameraType.FIRST_PERSON, p -> forShardlings(p, m -> m.kill()));
        step(60, "boss2_minion_storm_wisp_night", 0, 4, CameraType.FIRST_PERSON, p -> {
            stormStage(p, 18000);
            CelestialBoss titan = showStorm(p, 0.5, 200, 9.5, 180);
            showWisp(p, titan, -2.6, 201.2, 5.4, 200, false);
            showWisp(p, titan, 3.2, 200.8, 4.9, 158, false);
            showWisp(p, titan, 1.0, 201.6, 3.2, 176, false);
            cmd(p, "gamemode spectator");
            cmd(p, "tp @s 0.5 200.7 -3.2 0 4");
        });
        STEPS.add(new Step(5, p -> {
            discardBosses(p);
            cmd(p, "time set 6000");
            cmd(p, "gamemode creative");
            p.getAbilities().flying = true;
            p.onUpdateAbilities();
        }, null, 0, 0, CameraType.FIRST_PERSON));
    }

    // ------------------------------------------------------------------ the Magma Titan (Titans lane)

    /** Where the Magma Titan stands in its shots, facing north (-z); its target stands north of it. */
    private static final double MG_X = 0, MG_Y = 200, MG_Z = 12;
    /** The floor of its shots: its shrine's floor (polished blackstone bricks: it cracks near home), dark under orange zones. */
    private static final String MG_FLOOR = "polished_blackstone_bricks";
    /** The latest impact tick of a Magma Titan attack, so a frozen shot waits long enough for its /tick step. */
    private static final int MG_LATEST_IMPACT = 20;

    /**
     * The Magma Titan's stage-a tour (Bosses 2.0 mechanics; the clips are still the 1.x ones and borrowed ones):
     * <ul>
     *   <li>every attack frozen two ticks before its impact (the zones nearly full), on its impact tick ({@code _impact},
     *       from a player's eye height) and moments after it ({@code _t<k>}): the meteors' volleys, the eruption, the
     *       breath's cone, the charge, punch and crack line, the fire geyser on a flier, a lava pool, the obsidian shell's
     *       plates, the geysers, the cataclysm's two sets, the molten rain;</li>
     *   <li>the arena before (with a netherrack patch and a torch), at stage 2 (the magma cracks), at stage 3 (the lava
     *       streams), during the fight (the streams' zones) and after (it must match before), and the stage change from
     *       in front;</li>
     *   <li>the Magma Brood: up close, three beside the titan, its spawn, its bite (tell and impact), its death, at night.</li>
     * </ul>
     * Every step is named boss2_magma_titan_* or boss2_minion_magma_brood*, so
     * -PshowcaseOnly="boss2_(magma_titan|minion_magma_brood).*" runs exactly these.
     */
    private static void magmaShots() {
        magmaIntroShots();
        // {attack, phase, target, wide frames (ticks after the impact; -2: the zones nearly full), close frames (0: the
        // impact; -k: k ticks before it, the windup's pose; +k: after it)}
        Object[][] attacks = {
                {"meteor", 0, "stand", new int[]{-2, 1, 13}, new int[]{-12, 0, 12}},
                {"eruption", 0, "stand_near", new int[]{-2, 4}, new int[]{-4, 0}},
                {"flame_breath", 0, "stand", new int[]{-2, 6}, new int[]{-3, 0, 12}},
                {"magma_fist", 0, "stand_far", new int[]{-2, 3, 7, 12}, new int[]{-4, 0, 6}},
                {"fire_geyser", 0, "flier", new int[]{-2, 1}, new int[]{-5, 0}},
                {"lava_pool", 1, "stand", new int[]{-2, 12}, new int[]{-4, 0}},
                {"obsidian_shell", 1, "stand", new int[]{-2}, new int[]{-5, 0, 10}},
                {"lava_geysers", 1, "stand", new int[]{-2, 1}, new int[]{-6, 0}},
                {"cataclysm", 2, "stand_far", new int[]{-2, 1, 14, 31}, new int[]{-4, 0, 12, 30}},
                {"molten_rain", 2, "stand_far", new int[]{-2, 10, 30}, new int[]{-3, 0, 28}},
        };
        for (Object[] a : attacks) {
            for (int frame : (int[]) a[3]) magmaAttackShot((String) a[0], (Integer) a[1], (String) a[2], frame, false);
            for (int frame : (int[]) a[4]) magmaAttackShot((String) a[0], (Integer) a[1], (String) a[2], frame, true);
        }
        magmaSceneShots();
        magmaBlendShots();
        magmaLoopShots();
        magmaArenaShots();
        magmaFxShots();
        magmaMinionShots();
        STEPS.add(new Step(5, p -> {
            cmd(p, "tick unfreeze");
            discardBosses(p);
        }, null, 0, 0, CameraType.FIRST_PERSON));
    }

    /** {@link #aiStage} on its floor, and nothing earlier shots left. */
    private static void magmaStage(ServerPlayer p, int time) {
        aiStage(p, MG_FLOOR, time);
        cmd(p, "kill @e[type=minecraft:item]");
        cmd(p, "kill @e[type=celestialascent:warning_zone]");
        cmd(p, "kill @e[type=celestialascent:magma_brood]");
    }

    private static String magmaSummon(int phase, boolean ai) {
        return "summon celestialascent:magma_titan " + MG_X + " " + MG_Y + " " + MG_Z + " {Rotation:[180f,0f],PersistenceRequired:1b,IntroDone:1b,Phase:"
                + phase + (ai ? "" : ",NoAI:1b") + "}";
    }

    /** One attack frame of the Magma Titan: a fresh stage, the titan in {@code phase} and its target, the attack forced, frozen. */
    private static void magmaAttackShot(String id, int phase, String target, int frame, boolean close) {
        String shot = "boss2_magma_titan_" + id + (close ? (frame == 0 ? "_impact" : frame < 0 ? "_windup_t" + (-frame) : "_pose_t" + frame)
                : frame < 0 ? "" : "_t" + frame);
        step(40, shot + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
            cmd(p, "tick unfreeze");
            magmaStage(p, 6000);
            cmd(p, magmaSummon(phase, true));
            double z = MG_Z;
            switch (target) {
                case "flier" -> cmd(p, "summon armor_stand -3 207 " + (z - 7) + " {NoGravity:1b,ShowArms:1b,Rotation:[150f,0f],"
                        + "ArmorItems:[{id:\"minecraft:iron_boots\",count:1},{id:\"minecraft:iron_leggings\",count:1},"
                        + "{id:\"minecraft:elytra\",count:1},{id:\"minecraft:iron_helmet\",count:1}]}");
                case "stand_far" -> cmd(p, "summon armor_stand 0 200 " + (z - 10) + " {Rotation:[0f,0f]}");
                case "stand_near" -> cmd(p, "summon armor_stand 0 200 " + (z - 4) + " {Rotation:[0f,0f]}");
                default -> cmd(p, "summon armor_stand 0 200 " + (z - 6) + " {Rotation:[0f,0f]}");
            }
            boolean huge = id.equals("cataclysm") || id.equals("molten_rain");
            boolean high = id.equals("meteor") || id.equals("lava_geysers") || id.equals("lava_pool") || id.equals("magma_fist");
            if (close && id.equals("fire_geyser")) look(p, -9, 203, z - 12, -2, 205, z - 6);
            else if (close && id.equals("obsidian_shell")) look(p, -5.5, 202, z - 6, 0, 202, z);           // the shell up close
            else if (close && id.equals("magma_fist") && frame > 0) look(p, -7.5, 201.5, z - 10, 0, 201.5, z - 5); // where it ends
            else if (close && id.equals("cataclysm") && frame > 0) look(p, -8, 206.5, z - 11, 0, 201, z);    // over the fissures' spikes
            else if (close && (id.equals("meteor") || id.equals("molten_rain") || id.equals("cataclysm"))) magmaEye(p, true); // arms high
            else if (close) magmaEye(p, false);                                                               // a player's eye height
            else if (id.equals("fire_geyser")) look(p, -12, 205, z - 10, -1, 203, z - 4);
            else if (huge) look(p, -20, 226, z - 24, 0, 199, z - 3);
            else if (high) look(p, -15, 216, z - 17, 0, 200, z - 4);
            else look(p, -11, 207, z - 11, 0, 200, z - 4);
        });
        step(Math.max(25, MG_LATEST_IMPACT + 1 + frame + 10), shot, 0, 0, CameraType.FIRST_PERSON, p -> {
            CelestialBoss titan = magmaForce(p, id);
            if (titan == null) return;
            cmd(p, "tick freeze");
            cmd(p, "tick step " + (titan.attack(id).impactTick() + 1 + frame));
        });
    }

    /**
     * Its drawn lava (stage c): every attack's effect at its key moments (the windup, the impact, the peak), from above
     * and from a player's eyes, by day and by night where the glow matters; the obsidian shell (its plates as parts of the
     * model, rising, a plate knocked off, broken), the arena's cracks and streams with their heat, its heat aura, the
     * stage-change burst. Named boss2_magma_titan_fx_*: {@code -PshowcaseOnly="boss2_magma_titan_fx.*"} runs exactly these.
     */
    private static void magmaFxShots() {
        double z = MG_Z;
        Consumer<ServerPlayer> wide = p -> look(p, -15, 216, z - 17, 0, 200, z - 4);
        Consumer<ServerPlayer> huge = p -> look(p, -20, 226, z - 24, 0, 199, z - 3);
        Consumer<ServerPlayer> eye = p -> look(p, -6, 200, z - 10, 0, 201.5, z - 3);
        Consumer<ServerPlayer> close = p -> look(p, -4.6, 200, z - 6.2, 0, 201.3, z);
        magmaFx("meteor_falling", "meteor", 0, "stand", -8, false, p -> look(p, -9, 201, z - 18, 0, 207, z - 6)); // its trail in view
        magmaFx("meteor_impact", "meteor", 0, "stand", 1, false, p -> look(p, -7, 203, z - 13, 0, 200.5, z - 6));
        magmaFx("meteor_night", "meteor", 0, "stand", 3, true, wide);
        magmaFx("eruption", "eruption", 0, "stand_near", 2, false, p -> look(p, -10, 206, z - 10, 0, 200, z));
        magmaFx("eruption_t7", "eruption", 0, "stand_near", 7, false, p -> look(p, -10, 206, z - 10, 0, 200, z));
        magmaFx("eruption_night", "eruption", 0, "stand_near", 9, true, eye);
        magmaFx("flame_breath", "flame_breath", 0, "stand", 1, false, p -> look(p, -8, 204, z - 8, 0, 201, z - 5));
        magmaFx("flame_breath_night", "flame_breath", 0, "stand", 12, true, p -> look(p, -8, 204, z - 8, 0, 201, z - 5));
        magmaFx("flame_breath_eye", "flame_breath", 0, "stand", 6, false, p -> look(p, 2, 200, z - 12, 0, 201.5, z));
        magmaFx("magma_fist_punch", "magma_fist", 0, "stand_far", 7, false, wide);
        magmaFx("magma_fist_surge_t11", "magma_fist", 0, "stand_far", 11, false, p -> look(p, -7, 202, z - 8, 0, 200.5, z - 15));
        magmaFx("magma_fist_surge_head_on", "magma_fist", 0, "stand_far", 12, false, p -> look(p, 0.5, 200, z - 23, 0, 201, z - 10));
        magmaFx("magma_fist_surge_night", "magma_fist", 0, "stand_far", 14, true, p -> look(p, -7, 202, z - 8, 0, 200.5, z - 15));
        magmaFx("magma_fist_embers_t40", "magma_fist", 0, "stand_far", 40, true, wide);
        magmaFx("fire_geyser_tell", "fire_geyser", 0, "flier", -4, false, p -> look(p, -12, 205, z - 10, -1, 203, z - 4));
        magmaFx("fire_geyser", "fire_geyser", 0, "flier", 1, false, p -> look(p, -12, 205, z - 10, -1, 203, z - 4));
        magmaFx("fire_geyser_night", "fire_geyser", 0, "flier", 2, true, p -> look(p, -12, 205, z - 10, -1, 203, z - 4));
        magmaFx("lava_pool", "lava_pool", 1, "stand", 4, false, wide);
        magmaFx("lava_pool_t40", "lava_pool", 1, "stand", 40, false, p -> look(p, -4, 203.5, z - 11, 0, 200, z - 6));
        magmaFx("lava_pool_night", "lava_pool", 1, "stand", 60, true, p -> look(p, -4, 203.5, z - 11, 0, 200, z - 6));
        magmaFx("obsidian_shell_rising", "obsidian_shell", 1, "stand", 3, false, close);
        magmaFx("obsidian_shell", "obsidian_shell", 1, "stand", 14, false, close);
        magmaFx("obsidian_shell_back", "obsidian_shell", 1, "stand", 14, false, p -> look(p, 4, 201, z + 6, 0, 202, z));
        magmaFx("lava_geysers_bubble", "lava_geysers", 1, "stand", -6, false, wide);
        magmaFx("lava_geysers", "lava_geysers", 1, "stand", 1, false, wide);
        magmaFx("lava_geysers_eye", "lava_geysers", 1, "stand", 2, true, p -> look(p, -10, 200, z - 15, 0, 202.5, z - 4));
        magmaFx("cataclysm_seams", "cataclysm", 2, "stand_far", -8, true, huge);
        magmaFx("cataclysm_walls", "cataclysm", 2, "stand_far", 1, false, huge);
        magmaFx("cataclysm_walls_eye", "cataclysm", 2, "stand_far", 2, false, p -> look(p, -3, 200, z - 18, 0, 201.5, z));
        magmaFx("cataclysm_second_night", "cataclysm", 2, "stand_far", 31, true, huge);
        magmaFx("molten_rain_t8", "molten_rain", 2, "stand_far", 8, false, huge);
        magmaFx("molten_rain_t17", "molten_rain", 2, "stand_far", 17, false, p -> look(p, -8, 200, z - 15, 0, 202.5, z - 4));
        magmaFx("molten_rain_night", "molten_rain", 2, "stand_far", 33, true, huge);
        // The shell knocked about: a plate falls off, then it breaks (the titan staggers).
        step(40, "boss2_magma_titan_fx_shell_hit_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
            cmd(p, "tick unfreeze");
            magmaStage(p, 6000);
            cmd(p, magmaSummon(1, true));
            cmd(p, "summon armor_stand 0 200 " + (z - 6) + " {Rotation:[0f,0f]}");
            close.accept(p);
        });
        step(30, null, 0, 0, CameraType.FIRST_PERSON, p -> magmaForce(p, "obsidian_shell"));
        step(3, "boss2_magma_titan_fx_shell_plate_off", 0, 0, CameraType.FIRST_PERSON, p -> {
            var t = magmaTitan(p);
            if (t != null) t.hurt(t.damageSources().indirectMagic(p, p), t.shellHealth() * 0.3f + 1);
        });
        step(3, "boss2_magma_titan_fx_shell_broken", 0, 0, CameraType.FIRST_PERSON, p -> {
            var t = magmaTitan(p);
            if (t != null) t.hurt(t.damageSources().indirectMagic(p, p), t.shellHealth() * 3 + 10);
        });
        step(6, "boss2_magma_titan_fx_shell_broken_t9", 0, 0, CameraType.FIRST_PERSON, p -> {});
        // The arena: stage 2's cracks running out (the surges, then the heat over them), stage 3's streams flowing, the heat.
        step(40, "boss2_magma_titan_fx_arena_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
            cmd(p, "tick unfreeze");
            magmaStage(p, 6000);
            cmd(p, magmaSummon(0, true));
            look(p, -16, 214, z - 18, 0, 199, z);
        });
        step(5, null, 0, 0, CameraType.FIRST_PERSON, p -> {
            var titan = magmaTitan(p);
            if (titan != null) for (var a : titan.moveset()) titan.setCooldown(a, 10_000);
        });
        step(3, "boss2_magma_titan_fx_stage2_burst_t2", 0, 0, "data merge entity @e[type=celestialascent:magma_titan,limit=1] {Health:380f}");
        step(23, "boss2_magma_titan_fx_cracks_surge", 0, 0, CameraType.FIRST_PERSON, p -> {});
        // the same surges framed clear of the stage card (the titan and its cracks in the screen's upper left, over the card)
        step(2, "boss2_magma_titan_fx_cracks_surge_framed", 0, 0, CameraType.FIRST_PERSON, p -> look(p, -14, 230, z - 30, -6, 199, z - 14));
        step(1, null, 0, 0, CameraType.FIRST_PERSON, p -> look(p, -16, 214, z - 18, 0, 199, z));
        step(70, "boss2_magma_titan_fx_cracks_heat", 0, 0, CameraType.FIRST_PERSON, p -> {
            cmd(p, "kill @e[type=celestialascent:magma_brood]");
            var titan = magmaTitan(p);
            if (titan != null) for (var a : titan.moveset()) titan.setCooldown(a, 10_000);
        });
        step(40, "boss2_magma_titan_fx_cracks_heat_night", 0, 0, CameraType.FIRST_PERSON, p -> cmd(p, "time set 18000"));
        step(5, null, 0, 0, CameraType.FIRST_PERSON, p -> cmd(p, "time set 6000"));
        step(30, "boss2_magma_titan_fx_streams_flowing", 0, 0, "data merge entity @e[type=celestialascent:magma_titan,limit=1] {Health:170f}");
        step(70, "boss2_magma_titan_fx_streams", 0, 0, CameraType.FIRST_PERSON, p -> {
            cmd(p, "kill @e[type=celestialascent:magma_brood]");
            var titan = magmaTitan(p);
            if (titan != null) for (var a : titan.moveset()) titan.setCooldown(a, 10_000);
        });
        step(25, "boss2_magma_titan_fx_streams_eye", 0, 0, CameraType.FIRST_PERSON, p -> look(p, -9, 200, z - 9, 0, 200.5, z));
        step(25, "boss2_magma_titan_fx_heat_inside", 0, 0, CameraType.FIRST_PERSON, p -> look(p, -2.5, 200, z - 2.5, 3, 201.5, z - 8));
        step(25, "boss2_magma_titan_fx_streams_night", 0, 0, CameraType.FIRST_PERSON, p -> {
            cmd(p, "time set 18000");
            look(p, -16, 214, z - 18, 0, 199, z);
        });
        step(5, null, 0, 0, CameraType.FIRST_PERSON, p -> {
            cmd(p, "time set 6000");
            discardBosses(p);
        });
    }

    /**
     * One frame of a Magma Titan attack's effect: a fresh stage (by night with {@code night}), the titan in {@code phase}
     * and its target, the camera, then the attack forced and frozen {@code frame} ticks after its impact (negative: before).
     */
    private static void magmaFx(String name, String id, int phase, String target, int frame, boolean night, Consumer<ServerPlayer> cam) {
        String shot = "boss2_magma_titan_fx_" + name;
        step(40, shot + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
            cmd(p, "tick unfreeze");
            magmaStage(p, night ? 18000 : 6000);
            cmd(p, magmaSummon(phase, true));
            double z = MG_Z;
            switch (target) {
                case "flier" -> cmd(p, "summon armor_stand -3 207 " + (z - 7) + " {NoGravity:1b,ShowArms:1b,Rotation:[150f,0f],"
                        + "ArmorItems:[{id:\"minecraft:iron_boots\",count:1},{id:\"minecraft:iron_leggings\",count:1},"
                        + "{id:\"minecraft:elytra\",count:1},{id:\"minecraft:iron_helmet\",count:1}]}");
                case "stand_far" -> cmd(p, "summon armor_stand 0 200 " + (z - 10) + " {Rotation:[0f,0f]}");
                case "stand_near" -> cmd(p, "summon armor_stand 0 200 " + (z - 4) + " {Rotation:[0f,0f]}");
                default -> cmd(p, "summon armor_stand 0 200 " + (z - 6) + " {Rotation:[0f,0f]}");
            }
            cam.accept(p);
        });
        step(Math.max(25, MG_LATEST_IMPACT + 1 + frame + 10), shot, 0, 0, CameraType.FIRST_PERSON, p -> {
            CelestialBoss titan = magmaForce(p, id);
            if (titan == null) return;
            cmd(p, "tick freeze");
            cmd(p, "tick step " + (titan.attack(id).impactTick() + 1 + frame));
        });
    }

    /** The Magma Titan near the player, or null. */
    private static com.celestialascent.titans.MagmaTitan magmaTitan(ServerPlayer p) {
        return p.serverLevel().getEntitiesOfClass(com.celestialascent.titans.MagmaTitan.class, p.getBoundingBox().inflate(48))
                .stream().findFirst().orElse(null);
    }

    /** Forces one of the Magma Titan's attacks on its target (the stand nearest it); the titan, or null. */
    private static CelestialBoss magmaForce(ServerPlayer p, String id) {
        var titan = magmaTitan(p);
        if (titan == null) return null;
        net.minecraft.world.entity.LivingEntity target = p.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.decoration.ArmorStand.class,
                        p.getBoundingBox().inflate(48))
                .stream().min(java.util.Comparator.comparingDouble(e -> e.distanceToSqr(titan))).orElse(null);
        if (target == null) return null;
        titan.setTarget(target);
        titan.forceAttack(id, target);
        return titan;
    }

    /**
     * The arena: the shrine floor with a netherrack patch (natural ground) and a torch, seen from above before, at stage
     * 2 (magma cracks run out through the floor), at stage 3 (three lava streams flow out, their zones), during the fight
     * (the streams' zones, its attacks and broods held) and after the death scene (it must match before); then the stage
     * change from in front at eye height (the cracks running).
     */
    private static void magmaArenaShots() {
        step(40, "boss2_magma_titan_arena_before", 0, 0, CameraType.FIRST_PERSON, p -> {
            cmd(p, "tick unfreeze");
            magmaStage(p, 6000);
            cmd(p, "fill -9 199 8 -5 199 16 minecraft:netherrack");
            cmd(p, "setblock 6 200 4 minecraft:torch");
            cmd(p, magmaSummon(0, true));
            look(p, -20, 222, MG_Z - 22, 0, 199, MG_Z);
        });
        step(5, "boss2_magma_titan_arena_hold", 0, 0, CameraType.FIRST_PERSON, p -> {
            var titan = magmaTitan(p);
            if (titan != null) for (var a : titan.moveset()) titan.setCooldown(a, 10_000);
        });
        step(80, "boss2_magma_titan_arena_phase2", 0, 0, "data merge entity @e[type=celestialascent:magma_titan,limit=1] {Health:380f}");
        step(5, "boss2_magma_titan_arena_phase2_hold", 0, 0, CameraType.FIRST_PERSON, p -> {
            cmd(p, "kill @e[type=celestialascent:magma_brood]");
            var titan = magmaTitan(p);
            if (titan != null) for (var a : titan.moveset()) titan.setCooldown(a, 10_000);
        });
        step(80, "boss2_magma_titan_arena_phase3", 0, 0, "data merge entity @e[type=celestialascent:magma_titan,limit=1] {Health:170f}");
        step(5, "boss2_magma_titan_arena_during_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
            cmd(p, "kill @e[type=celestialascent:magma_brood]");
            var titan = magmaTitan(p);
            if (titan != null) for (var a : titan.moveset()) titan.setCooldown(a, 10_000);
        });
        step(45, "boss2_magma_titan_arena_during", 0, 0, CameraType.FIRST_PERSON, p -> {});
        step(170, "boss2_magma_titan_arena_after", 0, 0, CameraType.FIRST_PERSON, p -> {
            cmd(p, "kill @e[type=celestialascent:magma_titan]");
            cmd(p, "kill @e[type=celestialascent:magma_brood]");
        });
        step(30, "boss2_magma_titan_stage_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
            magmaStage(p, 6000);
            cmd(p, magmaSummon(0, true));
            look(p, 0, 206, MG_Z - 15, 0, 200.5, MG_Z); // from above its feet: the titan stands over the title card
        });
        step(30, "boss2_magma_titan_stage2", 0, 0, "data merge entity @e[type=celestialascent:magma_titan,limit=1] {Health:380f}");
        step(50, "boss2_magma_titan_stage2_end", 0, 0, CameraType.FIRST_PERSON, p -> cmd(p, "kill @e[type=celestialascent:magma_brood]"));
        step(30, "boss2_magma_titan_stage3_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
            magmaStage(p, 6000);
            cmd(p, magmaSummon(1, true));
            look(p, 0, 206, MG_Z - 15, 0, 200.5, MG_Z);
        });
        step(30, "boss2_magma_titan_stage3", 0, 0, "data merge entity @e[type=celestialascent:magma_titan,limit=1] {Health:170f}");
        step(50, "boss2_magma_titan_stage3_end", 0, 0, CameraType.FIRST_PERSON, p -> cmd(p, "kill @e[type=celestialascent:magma_brood]"));
    }

    // ------------------------------------------------------------------ the Magma Titan's stage-b tour

    /**
     * The camera of the Magma Titan's scene shots: in front of it to its right and above it, aimed at its feet, so the
     * titan stands in the upper half of the view, above the title card.
     */
    private static void magmaClose(ServerPlayer p) {
        look(p, -5.5, 205, MG_Z - 9.5, 0, 199.4, MG_Z);
    }

    /** The camera of its pose shots: where a player fighting it stands, at eye height ({@code high}: farther, for raised arms). */
    private static void magmaEye(ServerPlayer p, boolean high) {
        if (high) look(p, -6.5, 200.5, MG_Z - 9, 0, 203.2, MG_Z);
        else look(p, -4.6, 200, MG_Z - 6.2, 0, 201.3, MG_Z);
    }

    /** A Magma Titan for the scene shots: stage {@code phase}, no intro, facing the camera; seen from the eye with {@code eye}. */
    private static void magmaSceneSetup(ServerPlayer p, int phase, boolean ai, boolean eye) {
        cmd(p, "tick unfreeze");
        magmaStage(p, 6000);
        cmd(p, magmaSummon(phase, ai));
        if (eye) magmaEye(p, false);
        else magmaClose(p);
    }

    /**
     * The intro: the player's Magma Titan kill is forgotten first (the showcase player has defeated every boss: the
     * 40-tick veterans' intro, no card), given back after. The HUD shot comes 56 ticks in (it has burst out of its crust
     * and risen, the card is in). Then the intro frozen at its clip ticks ({@link CelestialBoss#sceneTickOf}): curled
     * under its crust (4), heaving (11), bursting out (16, 20: the crust flying apart), rising (30), risen (40), beating
     * its chest (56), roaring (72), the slam (88: lava at its fists), the glare (100).
     */
    private static void magmaIntroShots() {
        String summon = "summon celestialascent:magma_titan " + MG_X + " " + MG_Y + " " + MG_Z + " {Rotation:[180f,0f],PersistenceRequired:1b}";
        for (String sfx : new String[]{"", "_de"}) {
            step(40, "hud_boss2_magma_titan_intro" + sfx + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
                cmd(p, "tick unfreeze");
                magmaStage(p, 6000);
                forgetKill(p, "magma_titan");
                if (sfx.equals("_de")) client(() -> {
                    if (languageBefore == null) languageBefore = Minecraft.getInstance().options.languageCode;
                    language("de_de");
                });
                look(p, 0, 204.5, MG_Z - 14, 0, 201, MG_Z);
            });
            step(56, "hud_boss2_magma_titan_intro" + sfx, 0, 0, CameraType.FIRST_PERSON, p -> {
                cmd(p, summon);
                look(p, 0, 204.5, MG_Z - 14, 0, 201, MG_Z);
            });
        }
        STEPS.add(new Step(10, p -> client(() -> {
            if (languageBefore != null) language(languageBefore);
            languageBefore = null;
        }), null, 0, 0, CameraType.FIRST_PERSON));
        for (int t : new int[]{4, 11, 16, 20, 30, 40, 51, 56, 72, 88, 100}) {   // 51: a chest-beat
            step(20, "boss2_magma_titan_intro_t" + t + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
                cmd(p, "tick unfreeze");
                magmaStage(p, 6000);
                forgetKill(p, "magma_titan");
                magmaClose(p);
            });
            step(t + FROZEN_MARGIN, "boss2_magma_titan_intro_t" + t, 0, 0, CameraType.FIRST_PERSON, p -> {
                cmd(p, summon);
                cmd(p, "tick freeze");
                var titan = magmaTitan(p);
                // The intro starts on the titan's first tick; its clip tick t shows sceneTickOf(INTRO, t) ticks later.
                if (titan != null) cmd(p, "tick step " + (1 + titan.sceneTickOf(com.celestialascent.boss.BossScene.INTRO, t)));
            });
        }
        STEPS.add(new Step(5, Showcase::restoreKills, null, 0, 0, CameraType.FIRST_PERSON)); // the kill back
    }

    /** The cinematic-scenes setting before the Magma Titan's plain death shots turned it off, until they put it back. */
    private static Boolean magmaScenesBefore;

    /**
     * The scenes, frozen at their clip ticks ({@link CelestialBoss#sceneTickOf}): each stage change (6 the jolt, 14 its
     * fists striking the ground as the cracks run or the streams flow, 22, 40 the chest-beat or the roar), the stagger
     * (rocked, slumped onto its knuckles, heaving, rising) and the death with cinematic scenes and without (the faster
     * plain clip).
     */
    private static void magmaSceneShots() {
        // The camera is a spectator here: the stage change's shockwave pushes every other player back.
        int[][] stages = {{1, 6}, {1, 14}, {1, 22}, {1, 40}, {2, 6}, {2, 14}, {2, 24}, {2, 40}};
        for (int[] st : stages) {
            int to = st[0], t = st[1];
            String shot = "boss2_magma_titan_phase" + (to + 1) + "_t" + t;
            step(30, shot + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
                magmaSceneSetup(p, to - 1, false, false);
                cmd(p, "gamemode spectator");
            });
            step(t + FROZEN_MARGIN, shot, 0, 0, CameraType.FIRST_PERSON, p -> {
                cmd(p, "data merge entity @e[type=celestialascent:magma_titan,limit=1] {NoAI:0b,Health:" + (to == 1 ? 380 : 170) + "f}");
                cmd(p, "tick freeze");
                var titan = magmaTitan(p);
                if (titan != null) cmd(p, "tick step " + (1 + titan.sceneTickOf(com.celestialascent.boss.BossScene.TRANSITION, t)));
            });
        }
        step(5, null, 0, 0, "gamemode creative");
        for (int t : new int[]{4, 12, 26, 42}) {
            String shot = "boss2_magma_titan_stagger" + (t == 12 ? "" : "_t" + t);
            step(30, shot + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> magmaSceneSetup(p, 0, false, true));
            step(t + FROZEN_MARGIN, shot, 0, 0, CameraType.FIRST_PERSON, p -> {
                cmd(p, "data merge entity @e[type=celestialascent:magma_titan,limit=1] {NoAI:0b}");
                int lag = 0;
                for (CelestialBoss b : p.serverLevel().getEntitiesOfClass(CelestialBoss.class, p.getBoundingBox().inflate(32))) {
                    b.hurt(b.damageSources().indirectMagic(p, p), (float) (0.07 * b.effectiveMaxHealth())); // past its armor
                    b.addPoise(CelestialBoss.POISE_SHARE);
                    lag = b.clipLag();
                }
                cmd(p, "tick freeze");
                cmd(p, "tick step " + (t + 1 + lag));
            });
        }
        magmaDeathShots("");
        // The plain death (fights.cinematicScenes off: 80 ticks): the same clip ticks, the faster clip; put back right after.
        STEPS.add(new Step(5, p -> {
            if (magmaScenesBefore == null) magmaScenesBefore = com.celestialascent.core.ModConfig.CINEMATIC_SCENES.get();
            com.celestialascent.core.ModConfig.CINEMATIC_SCENES.set(false);
        }, null, 0, 0, CameraType.FIRST_PERSON));
        magmaDeathShots("_plain");
        STEPS.add(new Step(5, p -> {
            cmd(p, "tick unfreeze");
            if (magmaScenesBefore != null) com.celestialascent.core.ModConfig.CINEMATIC_SCENES.set(magmaScenesBefore);
            magmaScenesBefore = null;
        }, null, 0, 0, CameraType.FIRST_PERSON));
    }

    /**
     * The death at clip ticks 26 (dropped onto its knees, dust and lava at them), 62 (slumped onto its fists, lava where
     * they land) and 100 (crumbling into the ground, rock flung out, magma spikes round it), frozen on the DEATH tick that
     * shows each: {@code suffix} "" with cinematic scenes, "_plain" without.
     */
    private static void magmaDeathShots(String suffix) {
        String[] deaths = {"death_1", "death_2", "death_3"};
        int[] at = {26, 62, 100};
        for (int k = 0; k < 3; k++) {
            int t = at[k];
            String shot = "boss2_magma_titan_" + deaths[k] + suffix;
            step(30, shot + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
                magmaSceneSetup(p, 0, false, false);
                look(p, -4.5, 204, MG_Z - 7.5, 0, 198.4, MG_Z); // closer, aimed under its feet: it kneels low, over the card
            });
            step(t + FROZEN_MARGIN, shot, 0, 0, CameraType.FIRST_PERSON, p -> {
                var titan = magmaTitan(p);
                cmd(p, "kill @e[type=celestialascent:magma_titan]");
                cmd(p, "tick freeze");
                if (titan != null) cmd(p, "tick step " + titan.sceneTickOf(com.celestialascent.boss.BossScene.DEATH, t));
            });
        }
    }

    /**
     * The blends, frame by frame, from where a fighter stands: the molten rain (a stage-3 attack, from idle_p3's crouch)
     * starting (0 = still idle, then 1 to 6 ticks), its end back into the idle (its last tick to 6 after), and the head
     * as a stagger starts (the look fades out while the stagger clip takes the head over).
     */
    private static void magmaBlendShots() {
        int rain = 131;
        magmaSequence("boss2_magma_titan_blend_start", 2, true, p -> magmaForce(p, "molten_rain"), 0, new int[]{1, 2, 3, 4, 5, 6});
        magmaSequence("boss2_magma_titan_blend_end", 2, true, p -> magmaForce(p, "molten_rain"), rain - 2,
                new int[]{rain, rain + 1, rain + 2, rain + 4, rain + 6});
        magmaSequence("boss2_magma_titan_blend_stagger", 0, false, p -> {
            for (CelestialBoss b : p.serverLevel().getEntitiesOfClass(CelestialBoss.class, p.getBoundingBox().inflate(32))) {
                b.hurt(b.damageSources().indirectMagic(p, p), (float) (0.07 * b.effectiveMaxHealth())); // past its armor
                b.addPoise(CelestialBoss.POISE_SHARE);
            }
        }, 0, new int[]{1, 2, 3, 4, 5, 7});
    }

    /** As {@link #stormSequence}, for the Magma Titan: its AI on, turned back to its stand as the frames freeze. */
    private static void magmaSequence(String name, int phase, boolean stand, Consumer<ServerPlayer> start, int skip, int[] frames) {
        step(40, name + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
            magmaSceneSetup(p, phase, false, true); // no AI while it waits: it would wander off its spot
            if (stand) cmd(p, "summon armor_stand 0 200 " + (MG_Z - 10) + " {Rotation:[0f,0f]}");
        });
        step(10, skip > 0 ? null : name + "_t0", 0, 0, CameraType.FIRST_PERSON, p -> {
            cmd(p, "tick freeze");
            magmaFaceStand(p);
        });
        int[] at = {0};
        for (int k : frames) {
            int from = at[0];
            at[0] = k;
            step(10 + (from == 0 ? skip : 0), name + "_t" + k, 0, 0, CameraType.FIRST_PERSON, p -> {
                if (from == 0) {
                    cmd(p, "data merge entity @e[type=celestialascent:magma_titan,limit=1] {NoAI:0b}");
                    start.accept(p);
                }
                if (skip > 0 && from > 0) magmaFaceStand(p); // after a long skip with its AI on it had turned to the camera
                cmd(p, "tick step " + (k - from));
            });
        }
        STEPS.add(new Step(5, p -> cmd(p, "tick unfreeze"), null, 0, 0, CameraType.FIRST_PERSON));
    }

    /** As {@link #stormFaceStand}, for the Magma Titan: turned back to where it was summoned facing, server and client. */
    private static void magmaFaceStand(ServerPlayer p) {
        for (var t : p.serverLevel().getEntitiesOfClass(com.celestialascent.titans.MagmaTitan.class, p.getBoundingBox().inflate(48))) {
            t.setYRot(180);
            t.setYHeadRot(180);
            t.setYBodyRot(180);
        }
        client(() -> {
            for (var e : Minecraft.getInstance().level.entitiesForRendering()) {
                if (!(e instanceof com.celestialascent.titans.MagmaTitan t)) continue;
                t.setYRot(180);
                t.yRotO = 180;
                t.setYHeadRot(180);
                t.yHeadRotO = 180;
                t.setYBodyRot(180);
                t.yBodyRotO = 180;
            }
        });
    }

    /**
     * The base loops: the three stand loops side by side (stage 1, 2, 3 from left to right), each stage's alone, each
     * stage's walk across the view; the fire geyser from the side (anti-air: the uppercut and the fire on the flier, a
     * tick after the impact) and the minion beside its titan.
     */
    private static void magmaLoopShots() {
        step(50, "boss2_magma_titan_idles", 0, 4, CameraType.FIRST_PERSON, p -> {
            cmd(p, "tick unfreeze");
            magmaStage(p, 6000);
            for (int k = 0; k < 3; k++) {
                // looking south (+z), +x is on the left: stage 1 at +x
                cmd(p, "summon celestialascent:magma_titan " + ((1 - k) * 7) + " 200 8 {NoAI:1b,Rotation:[180f,0f],PersistenceRequired:1b,IntroDone:1b,Phase:" + k + "}");
            }
            cmd(p, "tp @s 0 203 -6 0 4");
        });
        for (int k = 0; k < 3; k++) {
            int phase = k;
            step(40, "boss2_magma_titan_idle_p" + (k + 1), 0, 0, CameraType.FIRST_PERSON, p -> magmaSceneSetup(p, phase, false, true));
        }
        for (int k = 0; k < 3; k++) {
            int phase = k;
            String shot = "boss2_magma_titan_walk_p" + (k + 1);
            step(10, shot + "_setup", 0, 6, CameraType.FIRST_PERSON, p -> {
                cmd(p, "tick unfreeze");
                magmaStage(p, 6000);
                cmd(p, "summon celestialascent:magma_titan -12 200 8 {Rotation:[-90f,0f],PersistenceRequired:1b,IntroDone:1b,Phase:" + phase + "}");
                look(p, -4.5, 201.8, 1.0, -7.5, 201.6, 8);
            });
            step(36, shot, 0, 6, CameraType.FIRST_PERSON, p -> {
                for (CelestialBoss b : p.serverLevel().getEntitiesOfClass(CelestialBoss.class, p.getBoundingBox().inflate(48))) {
                    b.getNavigation().moveTo(16, 200, 8, 1.0);
                }
            });
            step(6, shot + "_2", 0, 6, CameraType.FIRST_PERSON, p -> {});
        }
        step(40, "boss2_magma_titan_antiair_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
            cmd(p, "tick unfreeze");
            magmaStage(p, 6000);
            cmd(p, magmaSummon(0, true));
            cmd(p, "summon armor_stand 0 207 " + (MG_Z - 7) + " {NoGravity:1b,ShowArms:1b,Rotation:[180f,0f],"
                    + "ArmorItems:[{id:\"minecraft:iron_boots\",count:1},{id:\"minecraft:iron_leggings\",count:1},"
                    + "{id:\"minecraft:elytra\",count:1},{id:\"minecraft:iron_helmet\",count:1}]}");
            look(p, -11.5, 203.5, MG_Z - 4.5, 0, 205, MG_Z - 3.5);
        });
        step(36, "boss2_magma_titan_antiair", 0, 0, CameraType.FIRST_PERSON, p -> {
            CelestialBoss titan = magmaForce(p, "fire_geyser");
            if (titan == null) return;
            cmd(p, "tick freeze");
            cmd(p, "tick step " + (titan.attack("fire_geyser").impactTick() + 1 + 1));
        });
        step(60, "boss2_magma_titan_minion", 0, 6, CameraType.FIRST_PERSON, p -> {
            cmd(p, "tick unfreeze");
            magmaStage(p, 6000);
            CelestialBoss titan = showMagma(p, 0.5, 200, 10.5, 180);
            showBrood(p, titan, -3.0, 200, 6.0, 200, false);
            showBrood(p, titan, 3.6, 200, 5.6, 158, false);
            cmd(p, "tp @s 0.5 202.5 0 0 8");
        });
    }

    /** A Magma Titan without AI (no intro, it stands) for broods to belong to. */
    private static CelestialBoss showMagma(ServerPlayer p, double x, double y, double z, float yaw) {
        CelestialBoss t = com.celestialascent.titans.Titans.MAGMA_TITAN.get().create(p.serverLevel());
        t.moveTo(x, y, z, yaw, 0);
        t.setYHeadRot(yaw);
        t.setYBodyRot(yaw);
        t.setNoAi(true);
        t.skipIntro();
        t.setPersistenceRequired();
        p.serverLevel().addFreshEntity(t);
        return t;
    }

    /** A Magma Brood of that titan without AI (it stands where put), facing {@code yaw}; {@code emerging}: it appears. */
    private static void showBrood(ServerPlayer p, CelestialBoss titan, double x, double y, double z, float yaw, boolean emerging) {
        var m = com.celestialascent.titans.Titans.MAGMA_BROOD.get().create(p.serverLevel());
        m.moveTo(x, y, z, yaw, 0);
        m.setYHeadRot(yaw);
        m.setYBodyRot(yaw);
        m.setNoAi(true);
        m.setBoss(titan);
        if (emerging) m.startEmerging();
        p.serverLevel().addFreshEntity(m);
    }

    /**
     * The Magma Brood: up close in a front three-quarter view at its own height, three beside a Magma Titan for scale,
     * its spawn (out of the ground), the bite's tell and impact, its death caught as it rolls over, and at night (its
     * seams, feet and eyes glow). The close-ups' titan stands behind the camera. Nothing has AI.
     */
    private static void magmaMinionShots() {
        step(60, "boss2_minion_magma_brood", 0, 16, CameraType.FIRST_PERSON, p -> {
            magmaStage(p, 6000);
            CelestialBoss titan = showMagma(p, 0.5, 200, -24, 0);
            showBrood(p, titan, 0.5, 200, 4.5, 155, false);
            cmd(p, "gamemode spectator");
            cmd(p, "tp @s 0.5 199.3 2.3 0 16");
        });
        step(60, "boss2_minion_magma_brood_group", 0, 6, CameraType.FIRST_PERSON, p -> {
            magmaStage(p, 6000);
            CelestialBoss titan = showMagma(p, 0.5, 200, 10.5, 180);
            showBrood(p, titan, -2.6, 200, 6.0, 200, false);
            showBrood(p, titan, 3.4, 200, 5.6, 158, false);
            showBrood(p, titan, 0.8, 200, 4.0, 176, false);
            cmd(p, "gamemode spectator");
            cmd(p, "tp @s 0.5 201.6 -3.2 0 8");
        });
        step(7, "boss2_minion_magma_brood_spawn", 0, 16, CameraType.FIRST_PERSON, p -> {
            magmaStage(p, 6000);
            CelestialBoss titan = showMagma(p, 0.5, 200, -24, 0);
            showBrood(p, titan, 0.5, 200, 4.5, 160, true);
            cmd(p, "gamemode spectator");
            cmd(p, "tp @s 0.5 199.3 2.3 0 16");
        });
        step(30, "boss2_minion_magma_brood_swing_setup", 0, 16, CameraType.FIRST_PERSON, p -> {
            magmaStage(p, 6000);
            CelestialBoss titan = showMagma(p, 0.5, 200, -24, 0);
            showBrood(p, titan, 0.5, 200, 4.5, 145, false);
            cmd(p, "gamemode spectator");
            cmd(p, "tp @s 0.5 199.3 2.3 0 16");
        });
        step(7, "boss2_minion_magma_brood_swing", 0, 16, CameraType.FIRST_PERSON,
                p -> forShardlings(p, m -> m.triggerAnim("attack", "attack")));
        step(30, "boss2_minion_magma_brood_swing_end", 0, 16, CameraType.FIRST_PERSON, p -> {});
        step(10, "boss2_minion_magma_brood_swing_impact", 0, 16, CameraType.FIRST_PERSON,
                p -> forShardlings(p, m -> m.triggerAnim("attack", "attack")));
        step(30, "boss2_minion_magma_brood_death_setup", 0, 16, CameraType.FIRST_PERSON, p -> {
            magmaStage(p, 6000);
            CelestialBoss titan = showMagma(p, 0.5, 200, -24, 0);
            showBrood(p, titan, 0.5, 200, 4.5, 145, false);
            cmd(p, "gamemode spectator");
            cmd(p, "tp @s 0.5 199.3 2.3 0 16");
        });
        step(10, "boss2_minion_magma_brood_death", 0, 16, CameraType.FIRST_PERSON, p -> forShardlings(p, m -> m.kill()));
        step(60, "boss2_minion_magma_brood_night", 0, 6, CameraType.FIRST_PERSON, p -> {
            magmaStage(p, 18000);
            CelestialBoss titan = showMagma(p, 0.5, 200, 10.5, 180);
            showBrood(p, titan, -2.6, 200, 6.0, 200, false);
            showBrood(p, titan, 3.4, 200, 5.6, 158, false);
            showBrood(p, titan, 0.8, 200, 4.0, 176, false);
            cmd(p, "gamemode spectator");
            cmd(p, "tp @s 0.5 201.6 -3.2 0 8");
        });
        STEPS.add(new Step(5, p -> {
            discardBosses(p);
            cmd(p, "time set 6000");
            cmd(p, "gamemode creative");
            p.getAbilities().flying = true;
            p.onUpdateAbilities();
        }, null, 0, 0, CameraType.FIRST_PERSON));
    }
}

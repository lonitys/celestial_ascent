package com.celestialascent.client;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.Telegraph;
import com.celestialascent.core.Content;
import com.celestialascent.core.Fx;
import com.celestialascent.progress.Constellations;
import com.celestialascent.progress.Progress;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

import java.util.ArrayList;
import java.util.List;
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
        // Exhaustion: a 7% hit staggers a fresh titan; its bar shows the "Exhausted" tag (and the titan the "phase" pose
        // until it has its own "stagger" animation). The killed stage-3 titan's bar is gone after its death scene (140
        // ticks). Only damage with an attacker counts toward poise, so the hit is the player's: magic, which its armor does
        // not reduce below 6%.
        step(150, "hud_boss2_stagger_clear", 0, 0, "kill @e[type=!minecraft:player]");
        step(40, "hud_boss2_stagger_bar", 0, 5, "summon celestialascent:frost_titan 0 200 10 {Rotation:[180f,0f],PersistenceRequired:1b,IntroDone:1b}",
                "tp @s 0 202 -3 0 5");
        step(12, "hud_boss2_stagger", 0, 5, CameraType.FIRST_PERSON, p -> {
            for (CelestialBoss b : p.serverLevel().getEntitiesOfClass(CelestialBoss.class, p.getBoundingBox().inflate(32))) {
                b.hurt(b.damageSources().indirectMagic(p, p), (float) (0.07 * b.effectiveMaxHealth())); // magic: past its armor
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
                {"abyss", "abyss"}, {"abyss", "void_armor"}, {"ascendant", null}, {"evolution", null}, {"weapons", null}, {"weapons", "forge"}, {"weapons", "counters"}, {"constellations", null}, {"projecte", null}};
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
        step(200, "fallen_stars", 0, 15, "gamemode spectator", "time set 6000",
                "execute in celestialascent:fallen_stars run tp @s 0 235 0 0 15");
        step(40, "fallen_stars_sky", 0, -35, "execute in celestialascent:fallen_stars run tp @s 0 235 0 135 -35");
        step(200, "sanctum", 0, 30, "execute in celestialascent:fallen_stars run tp @s -303 140 5 0 30");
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
        step(300, "ruined_capital", 0, 35, "execute in minecraft:the_end run tp @s -1316 85 60 0 35");
        step(300, "star_gate", 0, 35, "execute in minecraft:the_end run tp @s -1052 75 -725 0 35");
        cityTour();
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
        // An attack longer than its clip (the Sentinel Construct's overload, 84 ticks, plays its 36-tick laser clip; the
        // Frost Titan has its own clip for every attack now): mid-clip, then after the clip, where "main" keeps the idle
        // loop instead of easing into the rest pose.
        step(20, "boss2_anim_attack_long_setup", -60, 6, CameraType.FIRST_PERSON, p -> {
            aiStage(p, "smooth_quartz", 6000);
            cmd(p, "summon celestialascent:sentinel_construct 0 200 8 {Rotation:[180f,0f],PersistenceRequired:1b,IntroDone:1b,Phase:2}");
            cmd(p, "summon armor_stand 0 200 4 {Rotation:[0f,0f]}");
            cmd(p, "tp @s -7 202.5 1 -60 6");
        });
        step(20, "boss2_anim_attack_long_mid", -60, 6, CameraType.FIRST_PERSON, p -> {
            var stand = p.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.decoration.ArmorStand.class, p.getBoundingBox().inflate(32))
                    .stream().findFirst().orElse(null);
            for (CelestialBoss b : p.serverLevel().getEntitiesOfClass(CelestialBoss.class, p.getBoundingBox().inflate(48))) {
                if (stand == null) continue;
                b.setTarget(stand);
                b.forceAttack("overload", stand);
            }
        });
        step(40, "boss2_anim_attack_long_after", -60, 6, CameraType.FIRST_PERSON, p -> {}); // clip over at 36, attack runs to 84
        step(5, null, 0, 0, "kill @e[type=minecraft:armor_stand]");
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

        static void end() {
            if (failures == 0) com.mojang.logging.LogUtils.getLogger().info("[AnimCheck] PASS: {} frames watched", frames);
            else com.mojang.logging.LogUtils.getLogger().error("[AnimCheck] {} failures in {} frames", failures, frames);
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

    /** Forces one of the Frost Titan's attacks on its target (the stand, pig or flier around it); the titan, or null. */
    private static CelestialBoss frostForce(ServerPlayer p, String id) {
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
        STEPS.add(new Step(5, p -> {
            cmd(p, "tick unfreeze");
            discardBosses(p);
        }, null, 0, 0, CameraType.FIRST_PERSON));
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
     * The blends, frame by frame, where a pop would show (the seraph's "main" has no blend: every clip must start and end
     * on its neighbours' pose): a stage-3 attack (judgement_beam) starting from idle_p3, 0 (still idle) to 6 ticks after it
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
            }
        }, 0, new int[]{1, 2, 3, 4, 5, 7});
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
        STEPS.add(new Step(5, p -> {
            cmd(p, "tick unfreeze");
            cmd(p, "gamerule mobGriefing true");
            discardBosses(p);
        }, null, 0, 0, CameraType.FIRST_PERSON));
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
            }
        }, 0, new int[]{1, 2, 3, 4, 5, 7});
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
        STEPS.add(new Step(25, p -> client(() -> {
            Minecraft mc = Minecraft.getInstance();
            if ("de_de".equals(mc.options.languageCode)) {
                open.run();
                return;
            }
            if (languageBefore == null) languageBefore = mc.options.languageCode;
            language("de_de").thenRun(() -> mc.execute(open));
        }), shot, 0, 30, CameraType.FIRST_PERSON));
    }

    @SubscribeEvent
    public static void showcaseTick(ClientTickEvent.Post e) {
        if (!ENABLED) return;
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
        mc.getToasts().clear(); // advancement and recipe toasts would cover the shots
        mc.options.hideGui = step.shot() == null || !step.shot().startsWith("hud_"); // HUD shots keep the HUD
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
        String[] deaths = {"death_1", "death_2", "death_3"};
        int[] at = {25, 81, 100};
        for (int k = 0; k < 3; k++) {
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
        for (int t : new int[]{4, 11, 16, 20, 30, 40, 56, 72, 88, 100}) {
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

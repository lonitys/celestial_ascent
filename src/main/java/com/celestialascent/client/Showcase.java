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
        sentinelShots();
        colossusShots();
        sovereignShots();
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
                {"shadow_step", 0, "stand_far", new int[]{-8, -2, 1}},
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
        for (int t : new int[]{2, 12, 20, 23, 28, 36, 52, 66, 72, 86, 104}) {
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
     * the card camera, and two of its beats from in front of it ({@code _halo}: the halo shattering, {@code _collapse}: the
     * star's implosion; {@link #sovereignDeathEye}, so the DEFEATED card lies under its feet), the cinematic ones only.
     */
    private static void sovereignDeathShots(String suffix) {
        String[] deaths = {"death_1", "death_2", "death_3", "death_halo", "death_collapse"};
        int[] at = {56, 92, 110, com.celestialascent.abyss.VoidSovereign.DEATH_HALO + 2, com.celestialascent.abyss.VoidSovereign.DEATH_COLLAPSE};
        for (int k = 0; k < (suffix.isEmpty() ? 5 : 3); k++) {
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
}

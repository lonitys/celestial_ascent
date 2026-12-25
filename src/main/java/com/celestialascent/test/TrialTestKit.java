package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.abyss.Abyss;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.ascension.AscensionItems;
import com.celestialascent.boss.ascension.AscensionProgress;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.core.ModConfig;
import com.celestialascent.core.Travel;
import com.celestialascent.progress.Progress;
import com.celestialascent.trial.ArenaKind;
import com.celestialascent.trial.PendingItems;
import com.celestialascent.trial.Rush;
import com.celestialascent.trial.RunArena;
import com.celestialascent.trial.TrialArena;
import com.celestialascent.trial.TrialItems;
import com.celestialascent.trial.TrialRecords;
import com.celestialascent.trial.TrialRun;
import com.celestialascent.trial.TrialRuns;
import com.celestialascent.trial.TrialStart;
import com.celestialascent.trial.TrialTimings;
import com.celestialascent.zenith.ZenithArena;
import com.celestialascent.zenith.ZenithBlocks;
import com.mojang.authlib.GameProfile;
import com.mojang.logging.LogUtils;
import io.netty.buffer.Unpooled;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestInfo;
import net.minecraft.gametest.framework.GameTestListener;
import net.minecraft.gametest.framework.GameTestRunner;
import net.minecraft.gametest.framework.GameTestTicker;
import net.minecraft.network.Connection;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.network.payload.AdvancedOpenScreenPayload;
import net.neoforged.neoforge.network.registration.ChannelAttributes;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Helpers of the B2b tests. The Trial reaches past a test's floor (an arena thousands of blocks away, players moved,
 * runs saved in the overworld's data), and FailedTestCleanup sweeps only a failed test's own area: so every test hands
 * what it puts elsewhere to {@link #afterTest}, which runs when the test ends, passed or failed.
 */
final class TrialTestKit {
    private TrialTestKit() {}

    private static final Logger LOGGER = LogUtils.getLogger();

    /** Runs {@code cleanup} when the test ends, passed, failed or timed out (vanilla's per-test listener). */
    static void afterTest(GameTestHelper h, Runnable cleanup) {
        h.testInfo.addListener(new GameTestListener() {
            @Override
            public void testStructureLoaded(GameTestInfo test) {}

            @Override
            public void testPassed(GameTestInfo test, GameTestRunner runner) {
                run(test);
            }

            @Override
            public void testFailed(GameTestInfo test, GameTestRunner runner) {
                run(test); // called from inside the test's tick: an exception here would crash the test server
            }

            @Override
            public void testAddedForRerun(GameTestInfo oldTest, GameTestInfo newTest, GameTestRunner runner) {}

            private void run(GameTestInfo test) {
                try {
                    cleanup.run();
                } catch (RuntimeException e) {
                    LOGGER.warn("B2b cleanup after {} failed", test.getTestName(), e);
                }
            }
        });
    }

    /**
     * Lets go of the chunks a test forced ({@code untick}, as EnderColossusTests.tickArea returns it) however the test
     * ends, unless its batch has ended with it. The runner's own listener, added to every test of a batch as the batch
     * starts and so called before any of {@link #afterTest}'s, lets every forced chunk go when the batch's last test is
     * done and at once places the next batch, whose structures force their own chunks; a release after that could let go
     * of chunks a test of the next batch needs. A test that is not its batch's last lets go of its own chunks only (the
     * ones it forced itself).
     */
    static void untickWhileBatchRuns(GameTestHelper h, Runnable untick) {
        List<GameTestInfo> batch = List.copyOf(GameTestTicker.SINGLETON.testInfos);
        afterTest(h, () -> {
            if (!batch.stream().allMatch(GameTestInfo::isDone)) untick.run();
        });
    }

    /**
     * The server config switches a test of a config batch changed, each with its value from before the batch's first
     * change. Taken once per switch: the batch's tests run side by side, so a later one would see the switch changed
     * already, and a restore of its own could switch it back while a sibling still runs, or leave it changed for good.
     * Restored after the batch ({@link #restoreBatchConfig}).
     */
    private static final Map<ModConfigSpec.BooleanValue, Boolean> CONFIG_BEFORE = new LinkedHashMap<>();

    /**
     * Sets a server config switch for a test of a config batch (a batch of its own, since the config is the server's);
     * the batch's {@code @AfterBatch} calls {@link #restoreBatchConfig}, which runs however its tests ended (a timeout too).
     */
    static void configForBatch(ModConfigSpec.BooleanValue value, boolean to) {
        CONFIG_BEFORE.putIfAbsent(value, value.get());
        value.set(to);
    }

    /** Arena changes off (fights.arenaChanges) for a test of a refused batch ({@link #configForBatch}). */
    static void refuseArenaChanges() {
        configForBatch(ModConfig.ARENA_CHANGES, false);
    }

    /** After a config batch: every switch its tests changed ({@link #configForBatch}) back as it was. */
    static void restoreBatchConfig() {
        CONFIG_BEFORE.forEach(ModConfigSpec.BooleanValue::set);
        CONFIG_BEFORE.clear();
    }

    /**
     * The game rules a test of a rule batch changed, each with its value from before the batch's first change: taken once
     * per rule, as {@link #CONFIG_BEFORE} (the batch's tests run side by side). Restored after the batch
     * ({@link #restoreBatchRules}).
     */
    private static final Map<GameRules.Key<GameRules.BooleanValue>, Boolean> RULES_BEFORE = new LinkedHashMap<>();

    /**
     * Mob griefing off (the server's game rule) for a test of a batch of its own, whose {@code @AfterBatch} calls
     * {@link #restoreBatchRules}, which runs however its tests ended (a timeout too).
     */
    static void refuseMobGriefing(MinecraftServer server) {
        GameRules.BooleanValue rule = server.getGameRules().getRule(GameRules.RULE_MOBGRIEFING);
        RULES_BEFORE.putIfAbsent(GameRules.RULE_MOBGRIEFING, rule.get());
        rule.set(false, server);
    }

    /** After a rule batch: every game rule its tests changed ({@link #refuseMobGriefing}) back as it was. */
    static void restoreBatchRules(MinecraftServer server) {
        RULES_BEFORE.forEach((key, before) -> server.getGameRules().getRule(key).set(before, server));
        RULES_BEFORE.clear();
    }

    /** Takes the player with this UUID out of the player list, whichever instance it is now (a respawn makes a new one). */
    static void removePlayer(GameTestHelper h, UUID id) {
        var list = h.getLevel().getServer().getPlayerList();
        ServerPlayer now = list.getPlayer(id);
        if (now != null) list.remove(now);
    }

    /** Logs a profile in again (Bosses2Tests.survivalPlayer's connection): the saved player loads, PlayerLoggedInEvent fires; removed when the test ends. */
    static ServerPlayer login(GameTestHelper h, GameProfile profile) {
        var server = h.getLevel().getServer();
        CommonListenerCookie cookie = CommonListenerCookie.createInitial(profile, false);
        ServerPlayer p = new ServerPlayer(server, h.getLevel(), profile, cookie.clientInformation());
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        server.getPlayerList().placeNewPlayer(connection, p, cookie);
        UUID id = p.getUUID();
        afterTest(h, () -> removePlayer(h, id));
        return p;
    }

    /** A survival player (Bosses2Tests.survivalPlayer) at an absolute position, removed when the test ends. */
    static ServerPlayer player(GameTestHelper h, Vec3 at) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 8.5));
        p.moveTo(at.x, at.y, at.z);
        UUID id = p.getUUID();
        afterTest(h, () -> removePlayer(h, id));
        return p;
    }

    /** A survival player on the test's floor (helper coordinates), removed when the test ends. */
    static ServerPlayer playerOnFloor(GameTestHelper h, Vec3 rel) {
        return player(h, h.absoluteVec(rel));
    }

    /**
     * A survival player named {@code name} on the test's floor (as Bosses2Tests.survivalPlayer, whose players all share one
     * name: the best times list names), removed when the test ends.
     */
    static ServerPlayer namedPlayerOnFloor(GameTestHelper h, String name, Vec3 rel) {
        var server = h.getLevel().getServer();
        CommonListenerCookie cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), name), false);
        ServerPlayer p = new ServerPlayer(server, h.getLevel(), cookie.gameProfile(), cookie.clientInformation());
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        server.getPlayerList().placeNewPlayer(connection, p, cookie);
        UUID id = p.getUUID();
        afterTest(h, () -> removePlayer(h, id));
        p.setGameMode(GameType.SURVIVAL);
        p.moveTo(h.absoluteVec(rel));
        return p;
    }

    static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, path);
    }

    /** Each test's own far grid (decision K: one origin per test, so tests never overlap): ids below. */
    static final int K_ARENA = 0, K_FROST = 1, K_TIDE = 2, K_STORM = 3, K_MAGMA = 4, K_SENTINEL = 5, K_COLOSSUS = 6, K_VOID = 7,
            K_SERAPH = 8, K_LEVIATHAN = 9, K_HERALD = 10, K_STALE = 11;
    /** The run tests' own grids (after the arena tests' 0 to 11). */
    static final int K_START_ROSTER = 12, K_START_REFUSALS = 13, K_START_TIER3 = 14, K_START_CREATIVE = 15;
    /** The Herald's supernova in the arena: out of the run tests' range. */
    static final int K_HERALD_NOVA = 40;
    /** The flow's grids. */
    static final int K_FLOW_SEQUENCE = 16, K_FLOW_FAILURE = 17, K_FLOW_MISSING = 18;
    /** The flow's guards: the win held through the last death scene, a corpse that never goes, a death undone. */
    static final int K_FLOW_WON_EMPTY = 41, K_FLOW_CORPSE = 42, K_FLOW_UNDONE = 43;
    /** The start's guards: the switch off, every slot full, the roster's exclusions, a failed teleport. */
    static final int K_START_OFF = 44, K_START_FULL = 45, K_START_EXCLUDED = 46, K_START_GUARDED = 47;
    /** The rules' grids. */
    static final int K_DEATH = 19, K_DEATH_GONE = 20, K_LOGOUT = 21, K_LEVEL = 22, K_BUILD = 23;
    /** The rules' guards: a death another listener cancels, keepInventory on, a re-login on the death screen, an anchor spawn. */
    static final int K_DEATH_CANCELLED = 48, K_DEATH_KEEP_RULE = 49, K_DEATH_RELOG = 50, K_DEATH_ANCHOR = 51;
    /** The stop, the crash, the beacon and the switch. */
    static final int K_STOP = 24, K_CRASH = 25, K_BEACON = 26, K_BEACON_WON = 27, K_CONFIG = 28;
    /** The stop's and the end's guards: a won run stopped while returning, the drops gone at a run's end, a boss refused at its spawn. */
    static final int K_STOP_WON = 52, K_END_DROPS = 53, K_SPAWN_REFUSED = 54;
    /**
     * The rules' further guards: another mod's death drops, a logout with the inventory open, a logout whose altar is gone, an
     * anchor spawn with the altar gone, an undone death then a logout, a return that throws.
     */
    static final int K_DEATH_DROPS = 55, K_LOGOUT_OPEN = 56, K_LOGOUT_ALTAR_GONE = 57, K_DEATH_ANCHOR_GONE = 58, K_DEATH_UNDONE_LOGOUT = 59,
            K_FLOW_GUARDED_RETURN = 60;
    /** The spawn's and the arrival's guards: a boss refused, then spawned (the clock, the count reset), the leftovers cleared at the arrival, the current boss loaded again. */
    static final int K_SPAWN_RESET = 61, K_ARRIVAL_CLEARS = 62, K_BOSS_RELOAD = 63;
    /** What a win pays. */
    static final int K_WIN_FIRST = 29, K_WIN_REPEAT = 30, K_WIN_FULL = 32;
    /** The payout's guards: players gone in the tick the last boss dies, a win with no winner, a winner dead at the payout. */
    static final int K_WIN_SAME_TICK = 65, K_WIN_NOBODY = 66, K_WIN_DEAD = 67, K_WIN_LOGGED_OUT = 68;
    /** A logout with another menu open (a crafting table's grid). */
    static final int K_LOGOUT_MENU = 70;
    /** The altar's menu. */
    static final int K_MENU = 31;
    /** The menu's refusals: a spectator, a dead starter, one who walked away. */
    static final int K_MENU_REFUSE = 71;
    /** The payout's further guards: a winner outside the arena at the payout, items owed to a player a login leaves in an arena, a won run stopped then logged into. */
    static final int K_WIN_OUTSIDE = 72, K_OWED_IN_ARENA = 73, K_STOP_WON_LOGIN = 74;
    /**
     * The final fix's: the bosses' own blocks broken in a running arena, a pause sparing the players' things, a logout with
     * a full inventory keeping the XP, a start nobody reached, a Titans run and an Empire & Abyss run to a win.
     */
    static final int K_BUILD_BOSS = 75, K_PAUSE_SPARES = 76, K_LOGOUT_XP = 77, K_NOBODY_ARRIVED = 78, K_RUN_TITANS = 79, K_RUN_EMPIRE = 80;
    /**
     * B3a's grids (decision L: 33 to 39, 64, 69 and 81 upward are free): one per test that places an arena, in the plan's
     * order. A test added by an amendment takes the next free id after the highest here.
     */
    static final int K_RUSH_TERMS = 33, K_ZENITH_WIN_GUARD = 34, K_ZENITH_TEMPLATE = 35;
    static final int K_Z_REFUSALS = 36, K_Z_ROSTER = 37, K_Z_PAYMENT = 38, K_Z_TIERS_OFF = 39;
    /** The Zenith run's flow and his loot. */
    static final int K_Z_ARRIVAL = 64, K_Z_WIN = 69, K_Z_LOST = 81, K_Z_STALE = 82, K_Z_STOP = 83, K_Z_CRASH = 84, K_Z_LOGOUT = 85;
    /** The bound sky and the fall rescue. */
    static final int K_SKY_BOUND = 86, K_SKY_RELEASED = 87, K_RESCUE = 88, K_RESCUE_NEVER_KILLS = 89, K_RESCUE_STAYS = 90;
    /** The Elements realm on a placed throne. */
    static final int K_REALM_ELEMENTS = 91;
    /** The Ender realm on a placed throne. */
    static final int K_REALM_ENDER = 92;
    /** The Stars realm on a placed throne. */
    static final int K_REALM_STARS = 93;
    /** The Void realm on a placed throne. */
    static final int K_REALM_VOID = 94;
    /** The arena proofs, one per realm on a placed throne, and a skipped realm on one. */
    static final int K_PROOF_STORM = 95, K_PROOF_RODS = 96, K_PROOF_GAPS = 97, K_PROOF_SHADOW = 98, K_PROOF_SKIP = 99;
    /** The end-to-end ZENITH runs with the knight's AI on. */
    static final int K_E2E_WIN = 100, K_E2E_DEATH = 101, K_E2E_LOST = 102, K_E2E_STOP = 103, K_E2E_LOGOUT = 104;
    /** The altar's chosen tier reaches the run, and a tier with splitters pays them. */
    static final int K_Z_ALTAR_TIER = 105, K_Z_SPLITTERS = 106;
    /** A full inventory is owed the Spark, delivered after the return. */
    static final int K_Z_FULL_INVENTORY = 107;
    /** A run's player below the line outside the box is the run's, not the no-run fallback's (108 is the next free id). */
    static final int K_RESCUE_FALLBACK = 108;
    /**
     * The Elements realm spreading in rings and stopped by a stage change halfway, and the realm's fixed floor
     * and lamp in a running Zenith arena (109 and 110 are the next free ids; 92 to 104 stay the plan's).
     */
    static final int K_REALM_SPREAD = 109, K_REALM_FIXED = 110;
    /**
     * His lunge and his Verdict never end inside an Ender pillar, and a ring spread that starts away
     * from C rises from its inner edge (111 and 112 are the next free ids; 93 to 104 stay the plan's).
     */
    static final int K_REALM_PILLAR_MOVES = 111, K_REALM_RING_SPREAD = 112;
    /**
     * Starfall's test on a throne of its own, since its stars fall on every player within 32 of him, and in the
     * test area that reaches a neighbouring test's players (113 is the next free id; 94 to 104 stay the plan's).
     */
    static final int K_REALM_STARFALL = 113;
    /**
     * The Ender realm's upkeep (a pylon and a pillar column that a player kept from rising rise later), its marked spots
     * where the arena refuses, and its state across a reload (114 to 116 are the next free ids; 94 to 104 stay the plan's).
     */
    static final int K_REALM_BLOCKED = 114, K_REALM_MARKED = 115, K_REALM_RELOAD = 116;
    /**
     * His hazards against a raised shield on a throne of their own: Starfall among them falls on every player within 32 of
     * him (117 is the next free id; 94 to 104 stay the plan's).
     */
    static final int K_ASCENDANT_HAZARDS = 117;
    /**
     * The Ender realm's pylon kept down for the whole phase by an armor stand on its spot, firing from that spot as its
     * stand-in (118 is the next free id; 94 to 104 stay the plan's).
     */
    static final int K_REALM_KEPT_DOWN = 118;
    /**
     * The Void realm's own thrones (119 to 123 are the next free ids; 95 to 104 stay the plan's): Void Grasp, which pulls
     * every player within 16 of him and so would reach a neighbouring test's players in the test area; the holes where the
     * arena refuses them (a batch of its own); a hole that spares his pending landing, and his fall back home; the rift's
     * line of holes; the holes in flight across a reload.
     */
    static final int K_REALM_GRASP = 119, K_REALM_VOID_REFUSED = 120, K_REALM_VOID_KEEPS = 121, K_REALM_RIFT = 122,
            K_REALM_VOID_RELOAD = 123;
    /**
     * The Ender realm reloaded where the arena refuses, a silenced pylon staying silent (124 is the next free id; 95 to
     * 104 stay the plan's).
     */
    static final int K_REALM_MARKED_RELOAD = 124;
    /**
     * The Ender realm's pylon 1 kept down by an armor stand on its spot: its column of light from its own clock on (125 is
     * the next free id; 95 to 104 stay the plan's).
     */
    static final int K_REALM_KEPT_DOWN_1 = 125;
    /**
     * His tier rules on thrones of their own (126 and 127 are the next free ids; 95 to 104 stay the plan's): the Void
     * realm's holes, their edges and the rift's holes lasting x1.5 at tier IV; at tier III the rift run while the Stars
     * realm stands, opening no hole there.
     */
    static final int K_TIER_FOUR_HOLES = 126, K_TIER_RIFT_IN_STARS = 127;
    /**
     * His echoes across the whole throne, on a throne of its own (128 is the next free id; 95 to 104 stay the plan's): an
     * echo 55 blocks from him, on the far side of the disc, is still his.
     */
    static final int K_ECHO_ACROSS = 128;
    /**
     * His gate lamps where the arena refuses his changes (mob griefing off, a batch of their own; 129 to 131 are the next
     * free ids): lit, then dark at the teardown and at the run's end; lit again after a reload; put out with no knight to
     * come back (a crash).
     */
    static final int K_LAMPS_RUN = 129, K_LAMPS_RELOAD = 130, K_LAMPS_CRASH = 131;
    /** B3b (132 up): his flight's bounds on a throne of its own. */
    static final int K_FLIGHT_BOUNDS = 132;
    /** His break on a throne: the lift over C, the rise in place, the sky freed in a run, a reload mid-break, plain scenes. */
    static final int K_BREAK_LIFT = 133, K_BREAK_RISE = 134, K_BREAK_SKY = 135, K_BREAK_RELOAD = 136, K_BREAK_PLAIN = 137;
    /** The islands: the seams broken and restored, players on seams moved, a refusing arena whole, a knight loaded past the break. */
    static final int K_SEAMS = 138, K_SEAM_PLAYERS = 139, K_SEAMS_REFUSED = 140, K_SEAMS_LOADED = 141;
    /** The aerial arena: the soft edge for fliers, a rescue beside his body. */
    static final int K_SOFT_EDGE = 142, K_RESCUE_NEAR = 143;
    /** His moves on a throne: Crown Dive on a flier's island. */
    static final int K_DIVE_ISLAND = 144;
    /** The giants on a throne: the island-sized cascade. */
    static final int K_CASCADE_GIANT = 145;
    /** The giants on a throne: Blink Chain from island to island. */
    static final int K_BLINK_GIANT = 146;
    /** The Last Ascension on thrones of their own (its blast fills the box): seals and waves, the stagger, its cleanup, the push. */
    static final int K_ULT_SEALS = 147, K_ULT_STAGGER = 148, K_ULT_CLEANUP = 149, K_ULT_PUSH = 150;
    /** Tiers and rewards: a refused participant's trophy claim; the finale at tiers III and IV. */
    static final int K_TROPHY_RELEASE = 151, K_TIERS_FINALE = 152;
    /** The Great Rush's last act: its colosseum and its Zenith on grids of their own; a run that holds its Zenith slot. */
    static final int K_GREAT_COLOSSEUM = 153, K_GREAT_ZENITH = 154, K_GREAT_HELD = 155, K_GREAT_HELD_ZENITH = 156;
    /** His finale's arena proofs (decision N): the seals, the gale on a flier and on the ground, the dive. */
    static final int K_PROOF_SEALS = 157, K_PROOF_GALE_AIR = 158, K_PROOF_GALE_GROUND = 159, K_PROOF_DIVE = 160;
    /** Whole Zenith runs through his real break: cinematic, and with the scenes off. */
    static final int K_E2E_BREAK = 161, K_E2E_PLAIN = 162;
    /** The giants on a throne: Blink Chain broken off at a point taken after its warning, and one planned short. */
    static final int K_BLINK_BREAK = 163;
    /** The hint after his break on a throne, reaching a far island. */
    static final int K_HINT_ISLANDS = 164;
    /** The Great Rush's roster: its colosseum and its Zenith (165 and 166, the next free ids). */
    static final int K_GREAT_ROSTER = 165, K_GREAT_ROSTER_ZENITH = 166;
    /** The Great Rush's move into the Zenith when it fails: one move, every move (colosseum and Zenith each), the Zenith gone. */
    static final int K_MOVE_ONE = 167, K_MOVE_ONE_ZENITH = 168, K_MOVE_ALL = 169, K_MOVE_ALL_ZENITH = 170, K_MOVE_GONE = 171;
    /** The giant's Blink Chain begun where its first point is: its first cut of no length warned as a short line (172, the next free id). */
    static final int K_BLINK_IN_PLACE = 172;
    /** His reach in the aerial arena: a flier held under his crown and one under the islands, struck by the gale and the grasp. */
    static final int K_EDGE_REACH = 173;
    /** The Great Rush through his real break: its colosseum and its Zenith. */
    static final int K_GREAT_BREAK = 174, K_GREAT_BREAK_ZENITH = 175;
    /** The Great Rush's move into the Zenith with the players' pets: its colosseum and its Zenith. */
    static final int K_MOVE_PET = 176, K_MOVE_PET_ZENITH = 177;
    /** The kit's cleanup of an arena whose chunks its batch's end already let go. */
    static final int K_CLEANUP_UNTRACKED = 178;
    /** His zones drawn over the gaps: his five other moves on a throne (none of theirs is); the gale over a low giant. */
    static final int K_OVER_GAPS = 179, K_LOW_GIANT = 180;
    /** C1: a Void Shroud in a run (the player stays in it, nothing stashed). */
    static final int K_C1_SHROUD_RUN = 181;
    /** C2: Double Jump and Air Step under a real bound sky (a Zenith run's arena). */
    static final int K_C2_SKY_RUN = 182;

    /** A level no server has: a run there needs no arena, and TrialFlow aborts it at its next step (its level is missing). */
    static final ResourceKey<Level> NOWHERE = ResourceKey.create(Registries.DIMENSION, id("test_nowhere"));

    /**
     * A cheap run in {@link #NOWHERE} (no arena, no chunks, nothing paid) holding {@code slot}, with this roster, at an
     * altar of its own there (one per slot). Not added: the caller adds it to TrialRuns and takes it out again.
     */
    static TrialRun cheapRun(int slot, Collection<UUID> roster) {
        return new TrialRun(UUID.randomUUID(), GlobalPos.of(NOWHERE, new BlockPos(slot, 0, 0)), NOWHERE, slot, BlockPos.ZERO, Rush.STARS,
                AscensionTier.I, TrialTimings.FAST, UUID.randomUUID(), List.of(), roster, 0);
    }

    /**
     * Adds a rush boss (its rushRun set) to the level as the flow's own spawn does: its run holds it as its current boss as
     * it joins, so it is no stale rush boss (TrialEvents.onJoin, which discards those). The holding run, a cheap
     * one in {@link #NOWHERE} with the boss's run id and nobody on its roster, is in the store only while the boss joins
     * (taken out in the same tick), so no step of the flow ever sees it. Asserted to be added: a boss that
     * joined without it would be discarded as stale, and the test would check a boss that is gone.
     */
    static void addHeld(GameTestHelper h, CelestialBoss boss) {
        ServerLevel level = h.getLevel();
        TrialRuns runs = TrialRuns.get(level.getServer());
        TrialRun holder = new TrialRun(boss.rushRun(), GlobalPos.of(NOWHERE, new BlockPos(-1, 0, 0)), NOWHERE, TrialRuns.SLOTS - 1, BlockPos.ZERO,
                Rush.STARS, AscensionTier.I, TrialTimings.FAST, UUID.randomUUID(), List.of(), List.of(), 0);
        holder.fighting(boss.getUUID(), level.getGameTime());
        h.assertTrue(runs.add(holder), "the run holding the boss is added (no other run at its altar)");
        try {
            level.addFreshEntity(boss);
        } finally {
            runs.remove(holder);
        }
    }

    /**
     * How many lines (chat or action bar) with this key the player was sent: Bosses2Tests.received, counted. A player
     * without a test connection throws, as {@link #receivedCount(ServerPlayer, String, boolean)} does.
     */
    static int receivedCount(ServerPlayer p, String key) {
        return receivedCount(p, key, false);
    }

    /**
     * How many lines with this key the player was sent, with {@code overlay} only those on the action bar. A test player's
     * connection keeps every packet; a player without one fails loudly, so a count of none always means none was sent.
     */
    static int receivedCount(ServerPlayer p, String key, boolean overlay) {
        if (!(p.connection.getConnection().channel() instanceof EmbeddedChannel channel)) {
            throw new IllegalStateException(p.getGameProfile().getName() + " has no test connection: its lines are not kept");
        }
        int n = 0;
        for (Object o : channel.outboundMessages()) {
            if (o instanceof ClientboundSystemChatPacket chat && (!overlay || chat.overlay())
                    && chat.content().getContents() instanceof TranslatableContents t && t.getKey().equals(key)) n++;
        }
        return n;
    }

    /**
     * Lets a test player's connection take NeoForge's menu-opening payload with extra data (neoforge:advanced_open_screen),
     * as a modded client's negotiated connection does: the test connection negotiated nothing, and NeoForge refuses to send
     * a payload over a channel the client has not declared (NetworkRegistry.checkPacket).
     */
    static void acceptsMenuData(ServerPlayer p) {
        ChannelAttributes.getOrCreateAdHocChannels(p.connection.getConnection()).add(AdvancedOpenScreenPayload.TYPE.id());
    }

    /**
     * The extra data a menu's opening sent the player (the last opening of that window, {@link #acceptsMenuData}), as the
     * client's menu factory reads it; null if none was sent.
     */
    static @Nullable RegistryFriendlyByteBuf menuDataSent(GameTestHelper h, ServerPlayer p, int windowId) {
        if (!(p.connection.getConnection().channel() instanceof EmbeddedChannel channel)) return null;
        byte[] data = null;
        for (Object o : channel.outboundMessages()) {
            if (o instanceof ClientboundCustomPayloadPacket c && c.payload() instanceof AdvancedOpenScreenPayload open && open.windowId() == windowId) {
                data = open.additionalData();
            }
        }
        return data == null ? null : new RegistryFriendlyByteBuf(Unpooled.wrappedBuffer(data), h.getLevel().registryAccess());
    }

    /** Blocks between two tests' grid origins: a whole row of slots (32 x 2048), so no slot of one test's row reaches the next test's. */
    static final int GRID_SPACING = TrialArena.GRID_ROW * TrialArena.GRID_STEP;

    /**
     * Test {@code k}'s grid: origins {@link #GRID_SPACING} blocks apart (final fix: they were 8192 apart, so a test's slot 4
     * was the next test's slot 0), C at y 151 (the floor's top at 150), far from the GameTest grid.
     */
    static TrialArena.Grid grid(int k) {
        return new TrialArena.Grid(new BlockPos(20_000 + k * GRID_SPACING, 151, 20_000));
    }

    /**
     * The colosseum at slot 0 of test {@code k}'s grid, force-loaded and ticking entities, held as the test's ground and
     * taken away when the test ends. Returns its centre C. Its floor's top is checked to be Trial Stone under C and 8 and
     * 16 out on the four axes, where the bosses edit it: the Frost and Magma tests ask that their freeze and
     * cracks act on Trial Stone, so a template with another floor fails here, at the start, not on that other block.
     */
    static BlockPos arena(GameTestHelper h, int k) {
        BlockPos c = grid(k).centre(0);
        ServerLevel level = h.getLevel();
        h.assertTrue(TrialArena.place(level, c), "the colosseum's template placed");
        TrialArena.force(level, c, true);
        CoreTests.untilTheyTick(level, c.getX() >> 4, c.getZ() >> 4, 2); // the forced 6 x 6 runs from -3 to +2: radius 2 checks only forced chunks
        FailedTestCleanup.holdGround(h, TrialArena.box(c));
        afterTest(h, () -> clearArena(level, c));
        List<BlockPos> tops = new ArrayList<>(List.of(c.below()));
        for (int r : new int[]{8, 16}) {
            for (Direction d : Direction.Plane.HORIZONTAL) tops.add(c.relative(d, r).below());
        }
        for (BlockPos top : tops) {
            h.assertTrue(level.getBlockState(top).is(TrialItems.TRIAL_STONE.get()), "the floor's top is trial stone at C + " + top.subtract(c)
                    + ", not " + level.getBlockState(top));
        }
        return c;
    }

    /**
     * The Zenith's throne at slot 0 of test {@code k}'s grid (B3a), force-loaded and ticking, held as the test's ground and
     * taken away when the test ends. Returns its centre C. The floor's top under C is checked to be Zenith Stone.
     */
    static BlockPos zenithArena(GameTestHelper h, int k) {
        BlockPos c = grid(k).centre(0);
        ServerLevel level = h.getLevel();
        h.assertTrue(ZenithArena.place(level, c), "the throne's template placed");
        ZenithArena.force(level, c, true);
        untilTheyTick(level, ZenithArena.chunks(c)); // exactly the forced chunks
        FailedTestCleanup.holdGround(h, ZenithArena.box(c));
        RunArena arena = new RunArena(ArenaKind.ZENITH, level.dimension(), 0, c);
        afterTest(h, () -> clearArena(level, arena));
        h.assertTrue(level.getBlockState(c.below()).is(ZenithBlocks.ZENITH_STONE.get()), "the floor's top under C is Zenith Stone, not "
                + level.getBlockState(c.below()));
        return c;
    }

    /** Takes a colosseum away: see {@link #clearArena(ServerLevel, RunArena)}; the slot is not used by the clearing. */
    static void clearArena(ServerLevel level, BlockPos c) {
        clearArena(level, new RunArena(ArenaKind.COLOSSEUM, level.dimension(), 0, c));
    }

    /**
     * Takes any kind of arena away (B3a): every entity in its box but players, every block of its template's box, its
     * chunks let go. Its chunks are forced again first, so the sweep sees what lies there: when the test is its batch's
     * last, the runner's own listener, called before the kit's ({@link #untickWhileBatchRuns}), has let every forced chunk
     * go and placed the next batch, whose ground it loads at once; the arena's chunks have then dropped below entity
     * tracking, the level's entity lookups no longer see them, and what the test left there (a thing the pause spared, as
     * pauseSparesThePlayersThings' item frame) would be saved with its chunk and loaded into the next run at that slot.
     * Forcing them puts their tickets back, and their promotion to tracking is the main thread's next chunk task, so the
     * cleanup runs those first ({@link #untilArenaTicks}); the entities are still in their chunks then (the runner lets
     * them go in the same tick, and the level unloads its chunks' entities on its own tick only).
     */
    static void clearArena(ServerLevel level, RunArena arena) {
        arena.force(level, true);
        untilArenaTicks(level, arena);
        arena.sweep(level);
        for (ItemEntity e : level.getEntitiesOfClass(ItemEntity.class, arena.box())) e.discard();
        for (ExperienceOrb o : level.getEntitiesOfClass(ExperienceOrb.class, arena.box())) o.discard();
        BlockPos from = arena.centre().offset(arena.kind().templateOffset());
        Vec3i size = arena.kind().templateSize();
        BlockPos to = from.offset(size.getX() - 1, size.getY() - 1, size.getZ() - 1);
        BlockState air = Blocks.AIR.defaultBlockState();
        for (BlockPos p : BlockPos.betweenClosed(from, to)) {
            if (!level.getBlockState(p).isAir()) level.setBlock(p, air, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }
        arena.force(level, false);
    }

    /** The player has defeated every boss of the rush once, and won tier {@code highest} at each (0: the kills only). */
    static void unlock(ServerPlayer p, Rush rush, int highest) {
        for (ResourceLocation boss : rush.bosses()) {
            Progress.recordKill(p, boss);
            if (highest > 0) AscensionProgress.set(p, boss, highest);
        }
    }

    /** A Trial Altar on the test's floor at helper (8, 2, 8), facing north; its global position. */
    static GlobalPos altar(GameTestHelper h) {
        BlockPos rel = new BlockPos(8, 2, 8);
        h.setBlock(rel, TrialItems.TRIAL_ALTAR.get().defaultBlockState());
        return GlobalPos.of(h.getLevel().dimension(), h.absolutePos(rel));
    }

    /** An Ascension Altar on the test's floor at helper (8, 2, 8); its global position (B3a: a ZENITH run's altar). */
    static GlobalPos ascensionAltar(GameTestHelper h) {
        BlockPos rel = new BlockPos(8, 2, 8);
        h.setBlock(rel, Abyss.ASCENSION_ALTAR.get().defaultBlockState());
        return GlobalPos.of(h.getLevel().dimension(), h.absolutePos(rel));
    }

    /**
     * A ZENITH run at slot 0 of test {@code k}'s grid in the test overworld, added as TrialStart adds one, without its
     * template (a test that needs the throne places it: ZenithArena.place); its chunks forced and ticking, its ground held,
     * the players on its arrival spots (the first is the starter), ARRIVING until now + the timings' arrival; taken away
     * when the test ends.
     */
    static TrialRun zenithRun(GameTestHelper h, int k, GlobalPos altar, AscensionTier tier, TrialTimings timings, List<ItemStack> paid,
                              ServerPlayer... players) {
        ServerLevel level = h.getLevel();
        RunArena arena = new RunArena(ArenaKind.ZENITH, level.dimension(), 0, grid(k).centre(0));
        List<UUID> roster = Arrays.stream(players).map(Entity::getUUID).toList();
        TrialRun run = new TrialRun(UUID.randomUUID(), altar, arena, TrialRun.Kind.ZENITH, null, tier, timings, players[0].getUUID(), paid, roster,
                level.getGameTime() + timings.arrival());
        h.assertTrue(TrialRuns.get(level.getServer()).add(run), "the Zenith run is added (no other run at its altar)");
        arena.force(level, true);
        held(h, run);
        for (int i = 0; i < players.length; i++) Travel.teleport(players[i], level, arena.arrival(i), arena.arrivalYaw(i), 0f);
        return run;
    }

    /** Gives the player {@code n} Ascension Seals. */
    static void seals(ServerPlayer p, int n) {
        p.getInventory().add(new ItemStack(AscensionItems.SEAL.get(), n));
    }

    /**
     * Starts a run from {@code altar} with the arena in the test overworld on test {@code k}'s grid and the fast timings
     * (TrialStart.tryStart, as the altar's menu does); its chunks ticking, its ground held, and the run taken away when
     * the test ends. Null if refused.
     */
    static @Nullable TrialRun start(GameTestHelper h, ServerPlayer starter, GlobalPos altar, Rush rush, AscensionTier tier, int k) {
        return start(h, starter, altar, rush, tier, k, TrialTimings.FAST);
    }

    /** {@link #start} with these timings (a long arrival: a run without a boss for a while). */
    static @Nullable TrialRun start(GameTestHelper h, ServerPlayer starter, GlobalPos altar, Rush rush, AscensionTier tier, int k, TrialTimings timings) {
        return start(h, starter, altar, h.getLevel(), rush, tier, k, timings);
    }

    /**
     * {@link #start} with the arena's level given ({@code null}: no trial dimension, a refusal): a start a test expects
     * refused goes through here too, so should it start after all the run is taken away when the test ends.
     */
    static @Nullable TrialRun start(GameTestHelper h, ServerPlayer starter, GlobalPos altar, @Nullable ServerLevel arena, Rush rush, AscensionTier tier,
                                    int k, TrialTimings timings) {
        TrialRun run = TrialStart.tryStart(starter, altar, arena, rush, tier, grid(k), timings);
        if (run != null) held(h, run);
        return run;
    }

    /**
     * A Great Rush's start in the test level (B3b decision K): its colosseum on test {@code k}'s grid, its last act's Zenith
     * arena on test {@code kz}'s (one level holds both kinds here, so each needs a grid of its own), FAST timings; held as
     * {@link #start}'s.
     */
    static @Nullable TrialRun startGreat(GameTestHelper h, ServerPlayer starter, GlobalPos altar, AscensionTier tier, int k, int kz) {
        TrialRun run = TrialStart.tryStart(starter, altar, h.getLevel(), Rush.GREAT, tier, grid(k), TrialTimings.FAST, h.getLevel(), grid(kz));
        if (run != null) held(h, run);
        return run;
    }

    /**
     * A run a test started: its chunks ticking, its ground held, and the run taken away when the test ends (every kind of
     * arena: its own box, B3a).
     */
    static void held(GameTestHelper h, TrialRun run) {
        BlockPos c = run.centre();
        if (run.arena().kind() == com.celestialascent.trial.ArenaKind.ZENITH) {
            untilTheyTick(h.getLevel(), com.celestialascent.zenith.ZenithArena.chunks(c)); // exactly the throne's forced chunks
        } else {
            CoreTests.untilTheyTick(h.getLevel(), c.getX() >> 4, c.getZ() >> 4, 2); // the colosseum's forced chunks
        }
        List<RunArena> all = run.arenas(); // the Great Rush's reserved Zenith too: its own grid, cleared at the end
        for (RunArena a : all) FailedTestCleanup.holdGround(h, a.box());
        afterTest(h, () -> endRun(h, run, all));
    }

    /**
     * Waits (at most 10 s) until the chunks an arena forces tick its entities, as {@link #held} does for a run's arena:
     * a throne's exact set ({@code ZenithArena.chunks}), a colosseum's 6 x 6 ({@code TrialArena.chunks}).
     */
    static void untilArenaTicks(ServerLevel level, RunArena arena) {
        BlockPos c = arena.centre();
        untilTheyTick(level, arena.kind() == ArenaKind.ZENITH ? ZenithArena.chunks(c) : TrialArena.chunks(c));
    }

    /**
     * Waits (at most 10 s) until every one of {@code chunks} is entity-ticking: the exact forced set of a non-square arena.
     * The Zenith's forced chunks are c-2 to c+1 round its centre's chunk c ({@code ZenithArena.chunks}), so the square wait of
     * radius 2 would wait for c+2, which never ticks entities, and stall every Zenith test for the full 10 s.
     */
    static void untilTheyTick(ServerLevel level, List<net.minecraft.world.level.ChunkPos> chunks) {
        long until = net.minecraft.Util.getMillis() + 10_000;
        while (net.minecraft.Util.getMillis() < until) {
            if (chunks.stream().allMatch(c -> level.isPositionEntityTicking(c.getWorldPosition()))) return;
            if (!level.getChunkSource().pollTask()) java.util.concurrent.locks.LockSupport.parkNanos(100_000L);
        }
    }

    /**
     * The best times of a rush and tier cleared now and when the test ends (the test world keeps its data between runs): a
     * test whose run is won clears what it adds.
     */
    static void clearBestTimes(GameTestHelper h, Rush rush, AscensionTier tier) {
        MinecraftServer server = h.getLevel().getServer();
        TrialRecords.get(server).clear(rush, tier);
        afterTest(h, () -> TrialRecords.get(server).clear(rush, tier));
    }

    /** Kills each boss of the run as soon as it has ticked (genericKill: its death recorded), then discards it (no death scene to wait for). */
    static void killBossesAsTheyCome(GameTestHelper h, TrialRun run) {
        h.onEachTick(() -> {
            CelestialBoss b = run.currentBoss(h.getLevel());
            if (b == null || !b.isAlive() || b.tickCount < 1) return;
            b.hurt(b.damageSources().genericKill(), Float.MAX_VALUE);
            b.discard();
        });
    }

    /** {@link #endRun(GameTestHelper, TrialRun, List)} with the arenas the run holds now. */
    static void endRun(GameTestHelper h, TrialRun run) {
        endRun(h, run, run.arenas());
    }

    /**
     * A test's run taken away: its boss and bar gone, the run removed, its arena cleared, its players' pending returns and
     * items dropped. The bar of this very instance goes too when the store holds another (the crash test reloads the runs).
     * Every arena in {@code arenas} is cleared (a Great Rush's colosseum stays placed after its move).
     */
    static void endRun(GameTestHelper h, TrialRun run, List<RunArena> arenas) {
        MinecraftServer server = h.getLevel().getServer();
        TrialRuns runs = TrialRuns.get(server);
        run.bar().removeAllPlayers();
        TrialRun held = runs.byId(run.id());
        if (held != null) {
            CelestialBoss boss = held.currentBoss(h.getLevel());
            if (boss != null) boss.discard();
            held.bar().removeAllPlayers();
            runs.remove(held);
        }
        for (RunArena a : arenas) clearArena(h.getLevel(), a);
        for (UUID id : run.roster()) {
            runs.takePendingReturn(id);
            PendingItems.get(server).take(id);
        }
    }
}

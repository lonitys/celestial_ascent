package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.BossMinion;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.ascension.AscensionAltar;
import com.celestialascent.boss.ascension.AscensionItems;
import com.celestialascent.boss.ascension.AscensionProgress;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.boss.ascension.TrophyBlock;
import com.celestialascent.core.CAReg;
import com.celestialascent.economy.Coins;
import com.celestialascent.empire.EnderColossus;
import com.celestialascent.empire.SentinelConstruct;
import com.celestialascent.progress.Progress;
import com.celestialascent.trial.PendingItems;
import com.celestialascent.trial.Rush;
import com.celestialascent.trial.RushTrophyBlock;
import com.celestialascent.trial.TrialAltarBlock;
import com.celestialascent.trial.TrialArena;
import com.celestialascent.trial.TrialItems;
import com.celestialascent.trial.TrialProgress;
import com.celestialascent.trial.TrialRecords;
import com.celestialascent.trial.TrialRewards;
import com.celestialascent.trial.TrialRun;
import com.celestialascent.trial.TrialRuns;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.BlockItemStateProperties;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/** The Trial's rewards (B2b decision F): the rush trophy; what a win pays, once and every time; the best times. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class TrialRewardTests {
    private TrialRewardTests() {}

    static final String TROPHY = "b2b_trophy";

    /** The rush and tier a rush trophy's stack carries. */
    static BlockItemStateProperties props(ItemStack s) {
        return s.getOrDefault(DataComponents.BLOCK_STATE, BlockItemStateProperties.EMPTY);
    }

    /** Placed from its item it takes its rush and tier and faces the player; pick-block and breaking, even in a blast, give it back with both. */
    @GameTest(template = CoreTests.FLOOR, batch = TROPHY)
    public static void rushTrophyPlacedAndBroken(GameTestHelper h) {
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 1.5));
        ItemStack stack = TrialItems.rushTrophy(Rush.STARS, AscensionTier.IV);
        BlockPos floor = h.absolutePos(new BlockPos(8, 1, 6));
        BlockPlaceContext ctx = new BlockPlaceContext(h.getLevel(), p, InteractionHand.MAIN_HAND, stack,
                new BlockHitResult(Vec3.atCenterOf(floor).add(0, 0.5, 0), Direction.UP, floor, false));
        ((BlockItem) stack.getItem()).place(ctx);
        BlockPos at = floor.above();
        BlockState state = h.getLevel().getBlockState(at);
        h.assertTrue(state.is(TrialItems.RUSH_TROPHY.get()), "placed");
        CoreTests.eq(h, 4, state.getValue(RushTrophyBlock.TIER), "its tier in the block state");
        CoreTests.eq(h, Rush.STARS, state.getValue(RushTrophyBlock.RUSH), "its rush in the block state");
        CoreTests.eq(h, Direction.NORTH, state.getValue(RushTrophyBlock.FACING), "facing the player who placed it (north of it)");
        CoreTests.eq(h, 1200f, state.getBlock().getExplosionResistance(), "blast resistance 1200");
        ItemStack picked = state.getBlock().getCloneItemStack(h.getLevel(), at, state);
        h.assertTrue(picked.is(TrialItems.RUSH_TROPHY_ITEM.get()) && props(picked).get(RushTrophyBlock.RUSH) == Rush.STARS
                && Integer.valueOf(4).equals(props(picked).get(RushTrophyBlock.TIER)), "pick-block gives it with its rush and tier");
        for (int i = 0; i < 20; i++) {
            List<ItemStack> drops = state.getDrops(new LootParams.Builder(h.getLevel()).withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(at))
                    .withParameter(LootContextParams.TOOL, ItemStack.EMPTY).withParameter(LootContextParams.EXPLOSION_RADIUS, 100f));
            h.assertTrue(drops.size() == 1 && drops.get(0).is(TrialItems.RUSH_TROPHY_ITEM.get()), "it drops itself, also in a blast");
            CoreTests.eq(h, 4, props(drops.get(0)).get(RushTrophyBlock.TIER), "with its tier");
            CoreTests.eq(h, Rush.STARS, props(drops.get(0)).get(RushTrophyBlock.RUSH), "with its rush");
        }
        h.getLevel().setBlockAndUpdate(at, Blocks.AIR.defaultBlockState());
        h.succeed();
    }

    /** Its name (rush and tier), fire-resistant, and its frame per tier: starstone at I, then B2a's bronze, silver, gold, starlight. */
    @GameTest(template = CoreTests.FLOOR, batch = TROPHY)
    public static void rushTrophyNameAndFrames(GameTestHelper h) {
        ItemStack s = TrialItems.rushTrophy(Rush.GREAT, AscensionTier.II);
        TranslatableContents name = (TranslatableContents) s.getHoverName().getContents();
        CoreTests.eq(h, "block.celestialascent.rush_trophy.named", name.getKey(), "named after rush and tier");
        h.assertTrue(s.has(DataComponents.FIRE_RESISTANT), "fire-resistant, as B2a's trophy");
        CoreTests.eq(h, "trial.celestialascent.rush.great.trophy", ((TranslatableContents) ((net.minecraft.network.chat.Component) name.getArgs()[0])
                .getContents()).getKey(), "the Great Rush's trophy");
        CoreTests.eq(h, RushTrophyBlock.STARSTONE, RushTrophyBlock.frameColor(1), "tier I: a plain starstone frame");
        for (int t = 2; t <= AscensionTier.MAX; t++) CoreTests.eq(h, TrophyBlock.frameColor(t), RushTrophyBlock.frameColor(t), "tier " + t + " as B2a's trophy");
        h.succeed();
    }

    /**
     * Task 18 fix: the creative tab (and JEI with it) shows all 20 rush trophies, Titans to Great, tiers I to V each, right
     * after the plain one (the splitters' way: CAReg.TAB_EXTRAS); built as a client builds the tab, so no stack comes twice.
     */
    @GameTest(template = CoreTests.FLOOR, batch = TROPHY)
    public static void creativeTabShowsAllRushTrophies(GameTestHelper h) {
        h.assertTrue(CAReg.TAB_ORDER.contains(TrialItems.RUSH_TROPHY_ITEM), "the rush trophy in the tab's order");
        List<Supplier<ItemStack>> extras = CAReg.TAB_EXTRAS.get(TrialItems.RUSH_TROPHY_ITEM);
        h.assertTrue(extras != null, "its variants after it");
        CoreTests.eq(h, Rush.values().length * AscensionTier.MAX, extras.size(), "one per rush and tier");
        int i = 0;
        for (Rush r : Rush.values()) {
            for (AscensionTier t : AscensionTier.values()) {
                ItemStack s = extras.get(i++).get();
                h.assertTrue(s.is(TrialItems.RUSH_TROPHY_ITEM.get()) && props(s).get(RushTrophyBlock.RUSH) == r
                        && Integer.valueOf(t.number).equals(props(s).get(RushTrophyBlock.TIER)), "variant " + i + ": " + r + " " + t);
            }
        }
        ServerLevel level = h.getLevel();
        CreativeModeTab tab = CAReg.TAB.get();
        tab.buildContents(new CreativeModeTab.ItemDisplayParameters(level.enabledFeatures(), false, level.registryAccess()));
        Set<String> shown = tab.getDisplayItems().stream().filter(s -> s.is(TrialItems.RUSH_TROPHY_ITEM.get()) && props(s).get(RushTrophyBlock.RUSH) != null)
                .map(s -> props(s).get(RushTrophyBlock.RUSH) + "/" + props(s).get(RushTrophyBlock.TIER)).collect(Collectors.toSet());
        CoreTests.eq(h, Rush.values().length * AscensionTier.MAX, shown.size(), "the built tab shows the 20: " + shown);
        h.succeed();
    }

    /**
     * Task 18 fix: the rush trophy's resources are all there. Its generated blockstate has a variant for every facing, rush
     * and tier (4 x 4 x 5 = 80), each naming its rush's model; that model, the item model's parent and overrides, and every
     * model of the mod they name as a parent exist, and so does every texture of the mod those models name. Read from the
     * classpath (the server's resource manager holds data, not assets), as the Trial Stone's blockstate test does.
     */
    @GameTest(template = CoreTests.FLOOR, batch = TROPHY)
    public static void rushTrophyResourcesAllThere(GameTestHelper h) {
        String mod = CelestialAscent.MODID + ":";
        JsonObject variants = asset(h, "blockstates/rush_trophy.json").getAsJsonObject("variants");
        CoreTests.eq(h, 4 * Rush.values().length * AscensionTier.MAX, variants.size(), "a variant per facing, rush and tier");
        Deque<String> models = new ArrayDeque<>();
        for (Direction d : Direction.Plane.HORIZONTAL) {
            for (Rush r : Rush.values()) {
                for (int t = 1; t <= AscensionTier.MAX; t++) {
                    String key = "facing=" + d.getSerializedName() + ",rush=" + r.getSerializedName() + ",tier=" + t;
                    h.assertTrue(variants.has(key), "the variant " + key);
                    String model = variants.getAsJsonObject(key).get("model").getAsString();
                    CoreTests.eq(h, mod + "block/rush_trophy_" + r.key(), model, key + ": its rush's model");
                    models.add(model);
                }
            }
        }
        JsonObject item = asset(h, "models/item/rush_trophy.json");
        models.add(item.get("parent").getAsString());
        for (JsonElement o : item.getAsJsonArray("overrides")) models.add(o.getAsJsonObject().get("model").getAsString());
        Set<String> seen = new HashSet<>();
        int textures = 0;
        while (!models.isEmpty()) {
            String m = models.pop();
            if (!m.startsWith(mod) || !seen.add(m)) continue; // vanilla's parents (block/block) are the game's
            JsonObject json = asset(h, "models/" + m.substring(mod.length()) + ".json");
            if (json.has("parent")) models.add(json.get("parent").getAsString());
            if (!json.has("textures")) continue;
            for (Map.Entry<String, JsonElement> tex : json.getAsJsonObject("textures").entrySet()) {
                String ref = tex.getValue().getAsString();
                if (!ref.startsWith(mod)) continue; // a #reference or the game's own
                String path = "/assets/" + CelestialAscent.MODID + "/textures/" + ref.substring(mod.length()) + ".png";
                h.assertTrue(TrialRewardTests.class.getResource(path) != null, m + "'s texture " + path + " exists");
                textures++;
            }
        }
        h.assertTrue(seen.containsAll(Set.of(mod + "block/rush_trophy_base", mod + "item/rush_trophy_great")), "the base and the item models read: " + seen);
        h.assertTrue(textures >= 4 + 5, "the emblems and the base's textures checked: " + textures);
        h.succeed();
    }

    /** An asset of the mod (its path under assets/celestialascent), read from the classpath. */
    private static JsonObject asset(GameTestHelper h, String path) {
        String at = "/assets/" + CelestialAscent.MODID + "/" + path;
        try (var in = TrialRewardTests.class.getResourceAsStream(at)) {
            h.assertTrue(in != null, at + " exists");
            return JsonParser.parseReader(new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    /** Rush trophies of this rush and tier in the player's inventory. */
    static int trophies(ServerPlayer p, Rush rush, AscensionTier tier) {
        int n = 0;
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            ItemStack s = p.getInventory().getItem(i);
            if (s.is(TrialItems.RUSH_TROPHY_ITEM.get()) && props(s).get(RushTrophyBlock.RUSH) == rush
                    && Integer.valueOf(tier.number).equals(props(s).get(RushTrophyBlock.TIER))) n += s.getCount();
        }
        return n;
    }

    /** Asserts that the player got nothing of a win: no rush trophy or Trial Star, no coins, nothing owed, the rush not won, no win's line. */
    static void paidNothing(GameTestHelper h, ServerPlayer p, Rush rush, AscensionTier tier, String who) {
        CoreTests.eq(h, 0, trophies(p, rush, tier) + p.getInventory().countItem(TrialItems.TRIAL_STAR.get()), who + ": no trophy, no star");
        CoreTests.eq(h, 0L, Coins.countInventory(p), who + ": no coins");
        CoreTests.eq(h, List.of(), PendingItems.get(p.server).of(p.getUUID()), who + ": nothing owed");
        CoreTests.eq(h, 0, TrialProgress.highest(p, rush), who + ": the rush not won");
        h.assertFalse(Bosses2Tests.received(p, "trial.celestialascent.won"), who + ": no win's line");
    }

    /** Kills each boss of the run once it has ticked (its death recorded) and discards it; at the last one {@code atLast} runs first, in that tick. */
    static void killWithLast(GameTestHelper h, TrialRun run, Runnable atLast) {
        boolean[] last = {false};
        h.onEachTick(() -> {
            if (last[0] || run.phase() != TrialRun.Phase.FIGHT) return;
            CelestialBoss b = run.currentBoss(h.getLevel());
            if (b == null || !b.isAlive() || b.tickCount < 1) return;
            if (run.lastBoss()) {
                last[0] = true;
                atLast.run();
            }
            b.hurt(b.damageSources().genericKill(), Float.MAX_VALUE);
            b.discard();
        });
    }

    /**
     * Decision F: a first win at tier II pays everyone active at the win a rush trophy, a Trial Star, a splitter of each boss
     * (x1.5 of one, rounded down) and the rush's coins, and counts as a tier II win at each boss; a player who gave up gets
     * nothing; the time is the server's first best time, with the winners' names.
     */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_win_first", timeoutTicks = 300)
    public static void firstWinPaysTrophyStarSplittersAndCoins(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        MinecraftServer server = level.getServer();
        TrialRecords.get(server).clear(Rush.STARS, AscensionTier.II);
        TrialTestKit.afterTest(h, () -> TrialRecords.get(server).clear(Rush.STARS, AscensionTier.II));
        GlobalPos altar = TrialTestKit.altar(h);
        ServerPlayer starter = TrialTestKit.namedPlayerOnFloor(h, "trial-starter", new Vec3(8.5, 2, 5.5));
        ServerPlayer friend = TrialTestKit.namedPlayerOnFloor(h, "trial-friend", new Vec3(11.5, 2, 8.5));
        ServerPlayer leaver = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 11.5));
        TrialTestKit.unlock(starter, Rush.STARS, 1);
        TrialTestKit.seals(starter, 3);
        TrialRun run = TrialTestKit.start(h, starter, altar, Rush.STARS, AscensionTier.II, TrialTestKit.K_WIN_FIRST);
        h.assertTrue(run != null && run.roster().size() == 3, "all three went");
        BlockPos beacon = run.centre().offset(TrialArena.BEACON);
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(beacon), Direction.UP, beacon, false);
        level.getBlockState(beacon).useWithoutItem(level, leaver, hit); // asked to use it again
        long asked = level.getGameTime();
        h.onEachTick(() -> {
            if (!run.isActive(leaver.getUUID()) || level.getGameTime() - asked < TrialRun.MIN_GAP) return;
            h.assertTrue(run.timeTicks() < 0, "the leaver gives up before the win");
            level.getBlockState(beacon).useWithoutItem(level, leaver, hit); // a real second use: gave up
            h.assertFalse(run.isActive(leaver.getUUID()), "the leaver is out");
        });
        TrialTestKit.killBossesAsTheyCome(h, run);
        h.succeedWhen(() -> {
            h.assertTrue(TrialRuns.get(server).byId(run.id()) == null, "the run is over");
            for (ServerPlayer p : List.of(starter, friend)) {
                String who = p.getGameProfile().getName();
                CoreTests.eq(h, 1, trophies(p, Rush.STARS, AscensionTier.II), who + ": a Stars rush trophy of tier II");
                CoreTests.eq(h, 1, p.getInventory().countItem(TrialItems.TRIAL_STAR.get()), who + ": a Trial Star");
                for (ResourceLocation b : Rush.STARS.bosses()) {
                    CoreTests.eq(h, Rush.STARS.splitterReward(AscensionTier.II), AscensionAltar.splitters(p, b), who + ", " + b + ": its splitters x1.5");
                    h.assertFalse(AscensionProgress.hasTrophy(p, b, AscensionTier.II), who + ", " + b + ": no boss trophy on top");
                    h.assertTrue(Progress.has(p, b), who + ", " + b + ": the kill recorded");
                }
                CoreTests.eq(h, Rush.STARS.coins(), Coins.countInventory(p), who + ": the rush's coins");
                CoreTests.eq(h, 2, TrialProgress.highest(p, Rush.STARS), who + ": the rush won at tier II");
                h.assertTrue(TrialProgress.firstWon(p, Rush.STARS, AscensionTier.II), who + ": its first win marked");
                h.assertTrue(Bosses2Tests.received(p, "trial.celestialascent.won") && Bosses2Tests.received(p, "trial.celestialascent.record"),
                        who + ": the win's and the record's lines");
            }
            for (ResourceLocation b : Rush.STARS.bosses()) {
                CoreTests.eq(h, 2, AscensionProgress.highest(starter, b), b + ": the starter (tier I won) went up to II");
                CoreTests.eq(h, 1, AscensionProgress.highest(friend, b), b + ": the newcomer went up one tier (spec §2)");
            }
            h.assertFalse(run.winners().contains(leaver.getUUID()), "the leaver is no winner");
            paidNothing(h, leaver, Rush.STARS, AscensionTier.II, "the player who gave up");
            List<TrialRecords.Entry> best = TrialRecords.get(server).best(Rush.STARS, AscensionTier.II);
            CoreTests.eq(h, 1, best.size(), "one best time");
            CoreTests.eq(h, run.timeTicks(), best.get(0).ticks(), "the run's time");
            CoreTests.eq(h, Set.of("trial-starter", "trial-friend"), Set.copyOf(best.get(0).names()), "the winners' names");
        });
    }

    /** Decision F: a second win at the same rush and tier pays coins (and splitters from II) again, no second trophy or star; two times listed. */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_win_repeat", timeoutTicks = 400)
    public static void repeatWinPaysNoSecondTrophy(GameTestHelper h) {
        MinecraftServer server = h.getLevel().getServer();
        TrialRecords.get(server).clear(Rush.STARS, AscensionTier.I);
        TrialTestKit.afterTest(h, () -> TrialRecords.get(server).clear(Rush.STARS, AscensionTier.I));
        GlobalPos altar = TrialTestKit.altar(h);
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 5.5));
        TrialTestKit.unlock(p, Rush.STARS, 0);
        TrialTestKit.seals(p, 6);
        TrialRun[] runs = {TrialTestKit.start(h, p, altar, Rush.STARS, AscensionTier.I, TrialTestKit.K_WIN_REPEAT), null};
        h.assertTrue(runs[0] != null, "the first run started");
        h.onEachTick(() -> { // one callback for both runs: no callback registers another
            TrialRun now = runs[1] != null ? runs[1] : runs[0];
            if (TrialRuns.get(server).byId(now.id()) == null) {
                if (runs[1] == null && p.position().distanceTo(Vec3.atCenterOf(altar.pos())) < 3) {
                    CoreTests.eq(h, 1, trophies(p, Rush.STARS, AscensionTier.I), "the first win's trophy (tier I)");
                    CoreTests.eq(h, Rush.STARS.coins(), Coins.countInventory(p), "the first win's coins");
                    runs[1] = TrialTestKit.start(h, p, altar, Rush.STARS, AscensionTier.I, TrialTestKit.K_WIN_REPEAT);
                    h.assertTrue(runs[1] != null, "the second run started");
                }
                return;
            }
            var b = now.currentBoss(h.getLevel());
            if (b == null || !b.isAlive() || b.tickCount < 1) return;
            b.hurt(b.damageSources().genericKill(), Float.MAX_VALUE);
            b.discard();
        });
        h.succeedWhen(() -> {
            h.assertTrue(runs[1] != null && TrialRuns.get(server).byId(runs[1].id()) == null, "the second run is over");
            CoreTests.eq(h, 1, trophies(p, Rush.STARS, AscensionTier.I), "still one trophy");
            CoreTests.eq(h, 1, p.getInventory().countItem(TrialItems.TRIAL_STAR.get()), "still one Trial Star");
            CoreTests.eq(h, 2 * Rush.STARS.coins(), Coins.countInventory(p), "the coins twice");
            for (ResourceLocation b : Rush.STARS.bosses()) CoreTests.eq(h, 0, AscensionAltar.splitters(p, b), b + ": no splitter at tier I");
            CoreTests.eq(h, 1 << 1, TrialProgress.firstWins(p, Rush.STARS), "one first win: tier I");
            List<Long> times = TrialRecords.get(server).best(Rush.STARS, AscensionTier.I).stream().map(TrialRecords.Entry::ticks).collect(Collectors.toList());
            CoreTests.eq(h, 2, times.size(), "both times listed");
            h.assertTrue(times.get(0) <= times.get(1), "fastest first: " + times);
        });
    }

    /**
     * A winner with a full inventory: nothing is dropped in the arena; the trophy, the star and the coins are owed and
     * handed over at the return to the altar.
     */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_win_full", timeoutTicks = 300)
    public static void fullInventoryRewardsComeAtTheReturn(GameTestHelper h) {
        MinecraftServer server = h.getLevel().getServer();
        TrialRecords.get(server).clear(Rush.STARS, AscensionTier.I);
        TrialTestKit.afterTest(h, () -> TrialRecords.get(server).clear(Rush.STARS, AscensionTier.I));
        GlobalPos altar = TrialTestKit.altar(h);
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 5.5));
        TrialTestKit.unlock(p, Rush.STARS, 0);
        TrialTestKit.seals(p, 3);
        TrialRun run = TrialTestKit.start(h, p, altar, Rush.STARS, AscensionTier.I, TrialTestKit.K_WIN_FULL);
        h.assertTrue(run != null, "the run started");
        Inventory inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) inv.setItem(i, new ItemStack(Items.COBBLESTONE, 64)); // every slot full
        TrialTestKit.killBossesAsTheyCome(h, run);
        boolean[] returning = {false};
        h.onEachTick(() -> {
            if (returning[0] || run.phase() != TrialRun.Phase.RETURNING) return;
            returning[0] = true; // won, before the return
            List<ItemStack> owed = PendingItems.get(server).of(p.getUUID());
            h.assertTrue(owed.stream().anyMatch(s -> s.is(TrialItems.RUSH_TROPHY_ITEM.get())) && owed.stream().anyMatch(s -> s.is(TrialItems.TRIAL_STAR.get())),
                    "the trophy and the star owed, not dropped: " + owed);
            CoreTests.eq(h, 0, h.getLevel().getEntitiesOfClass(ItemEntity.class, TrialArena.box(run.centre())).size(), "nothing dropped in the arena");
            inv.clearContent(); // room made before the return
        });
        h.succeedWhen(() -> {
            h.assertTrue(returning[0] && TrialRuns.get(server).byId(run.id()) == null, "the run is over");
            CoreTests.eq(h, 1, trophies(p, Rush.STARS, AscensionTier.I), "the trophy handed over at the altar");
            CoreTests.eq(h, 1, inv.countItem(TrialItems.TRIAL_STAR.get()), "the star too");
            CoreTests.eq(h, Rush.STARS.coins(), Coins.countInventory(p), "and the coins");
            CoreTests.eq(h, List.of(), PendingItems.get(server).of(p.getUUID()), "nothing owed any more");
            h.assertTrue(Bosses2Tests.received(p, "trial.celestialascent.delivered"), "with a line saying so");
        });
    }

    /**
     * Coordinator amendment 4: the winners are checked as the last boss dies. A player moved out of the arena's box and one
     * dead whose death the run has not seen (another mod cancelled it before the Trial saw it), both in that tick and so
     * still in the active set until the flow's next step, win nothing; the one left in the arena is paid, and named alone
     * among the best times.
     */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_win_same_tick", timeoutTicks = 300)
    public static void playersGoneAsTheLastBossDiesWinNothing(GameTestHelper h) {
        MinecraftServer server = h.getLevel().getServer();
        TrialRecords.get(server).clear(Rush.STARS, AscensionTier.I);
        TrialTestKit.afterTest(h, () -> TrialRecords.get(server).clear(Rush.STARS, AscensionTier.I));
        GlobalPos altar = TrialTestKit.altar(h);
        ServerPlayer stays = TrialTestKit.namedPlayerOnFloor(h, "trial-stays", new Vec3(8.5, 2, 5.5));
        ServerPlayer out = TrialTestKit.namedPlayerOnFloor(h, "trial-out", new Vec3(11.5, 2, 8.5));
        ServerPlayer dead = TrialTestKit.namedPlayerOnFloor(h, "trial-dead", new Vec3(8.5, 2, 11.5));
        TrialTestKit.unlock(stays, Rush.STARS, 0);
        TrialTestKit.seals(stays, 3);
        TrialRun run = TrialTestKit.start(h, stays, altar, Rush.STARS, AscensionTier.I, TrialTestKit.K_WIN_SAME_TICK);
        h.assertTrue(run != null && run.active().size() == 3, "all three went");
        killWithLast(h, run, () -> {
            Vec3 away = h.absoluteVec(new Vec3(3.5, 2, 3.5));
            out.teleportTo(away.x, away.y, away.z); // out of the arena's box, in its level
            dead.setHealth(0); // dead, with no death event: the run has not seen it
            h.assertTrue(run.isActive(out.getUUID()) && run.isActive(dead.getUUID()), "both still active until the flow's next step");
        });
        h.succeedWhen(() -> {
            h.assertTrue(TrialRuns.get(server).byId(run.id()) == null, "the run is over");
            CoreTests.eq(h, Set.of(stays.getUUID()), run.winners(), "the one winner held: the player in the arena");
            CoreTests.eq(h, 1, trophies(stays, Rush.STARS, AscensionTier.I), "the winner's trophy");
            CoreTests.eq(h, 1, stays.getInventory().countItem(TrialItems.TRIAL_STAR.get()), "the winner's star");
            CoreTests.eq(h, Rush.STARS.coins(), Coins.countInventory(stays), "the winner's coins");
            paidNothing(h, out, Rush.STARS, AscensionTier.I, "the player out of the box");
            paidNothing(h, dead, Rush.STARS, AscensionTier.I, "the dead player");
            List<TrialRecords.Entry> best = TrialRecords.get(server).best(Rush.STARS, AscensionTier.I);
            CoreTests.eq(h, 1, best.size(), "one best time");
            CoreTests.eq(h, List.of("trial-stays"), best.get(0).names(), "the winner's name alone");
        });
    }

    /**
     * Coordinator amendment 5: a win with no winner is a failure. The only player leaves the arena's box in the tick the
     * last boss dies, so nobody is held; at the boss's removal the run fails (the costs spent, no rewards, no progress, no
     * best time, the failure's line) instead of winning without names.
     */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_win_nobody", timeoutTicks = 300)
    public static void winWithNoWinnerFails(GameTestHelper h) {
        MinecraftServer server = h.getLevel().getServer();
        TrialRecords.get(server).clear(Rush.STARS, AscensionTier.II);
        TrialTestKit.afterTest(h, () -> TrialRecords.get(server).clear(Rush.STARS, AscensionTier.II));
        GlobalPos altar = TrialTestKit.altar(h);
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 5.5));
        TrialTestKit.unlock(p, Rush.STARS, 1);
        TrialTestKit.seals(p, 3);
        TrialRun run = TrialTestKit.start(h, p, altar, Rush.STARS, AscensionTier.II, TrialTestKit.K_WIN_NOBODY);
        h.assertTrue(run != null, "the run started");
        killWithLast(h, run, () -> {
            Vec3 away = h.absoluteVec(new Vec3(3.5, 2, 3.5));
            p.teleportTo(away.x, away.y, away.z); // out of the arena's box in the tick the last boss dies
        });
        h.succeedWhen(() -> {
            h.assertTrue(TrialRuns.get(server).byId(run.id()) == null, "the run is over");
            h.assertTrue(run.winners().isEmpty(), "nobody held");
            h.assertTrue(Bosses2Tests.received(p, "trial.celestialascent.failed"), "it failed, and the roster is told");
            paidNothing(h, p, Rush.STARS, AscensionTier.II, "the player");
            for (ResourceLocation b : Rush.STARS.bosses()) {
                CoreTests.eq(h, 1, AscensionProgress.highest(p, b), b + ": no tier II won");
                CoreTests.eq(h, 0, AscensionAltar.splitters(p, b), b + ": no splitter");
            }
            CoreTests.eq(h, List.of(), TrialRecords.get(server).best(Rush.STARS, AscensionTier.II), "no best time");
            CoreTests.eq(h, -1L, run.timeTicks(), "no time taken");
            CoreTests.eq(h, 0, AscensionAltar.seals(p), "the costs are spent");
        });
    }

    /**
     * Decision F and coordinator amendment 7: a winner who dies during the last boss's death scene is still paid, all of it
     * owed (never into the dead inventory, which the respawn does not keep), and it is handed over at the respawn, with
     * the progress recorded on the dead player. At tier III, where a win's splitters x1.5 (3 of each boss) differ from a
     * single win's (2).
     */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_win_dead", timeoutTicks = 300)
    public static void winnerDeadAtThePayoutGetsItAllAtTheRespawn(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        MinecraftServer server = level.getServer();
        TrialRecords.get(server).clear(Rush.STARS, AscensionTier.III);
        TrialTestKit.afterTest(h, () -> TrialRecords.get(server).clear(Rush.STARS, AscensionTier.III));
        GlobalPos altar = TrialTestKit.altar(h);
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 5.5));
        TrialTestKit.unlock(p, Rush.STARS, 2);
        TrialTestKit.seals(p, 3);
        for (ResourceLocation b : Rush.STARS.bosses()) p.getInventory().add(AscensionItems.splitter(b, Rush.STARS.splittersPerBoss(AscensionTier.III)));
        TrialRun run = TrialTestKit.start(h, p, altar, Rush.STARS, AscensionTier.III, TrialTestKit.K_WIN_DEAD);
        h.assertTrue(run != null, "the run started at tier III");
        for (ResourceLocation b : Rush.STARS.bosses()) CoreTests.eq(h, 0, AscensionAltar.splitters(p, b), b + ": its splitters paid at the start");
        CelestialBoss[] last = {null};
        ServerPlayer[] back = {null};
        h.onEachTick(() -> {
            if (back[0] != null) return;
            if (last[0] == null) {
                if (run.phase() != TrialRun.Phase.FIGHT) return;
                CelestialBoss b = run.currentBoss(level);
                if (b == null || !b.isAlive() || b.tickCount < 1) return;
                b.hurt(b.damageSources().genericKill(), Float.MAX_VALUE);
                if (!run.lastBoss()) {
                    b.discard();
                    return;
                }
                last[0] = b; // its death scene plays
                h.assertTrue(run.winners().contains(p.getUUID()), "the player held as a winner");
                return;
            }
            if (p.isAlive()) {
                p.hurt(p.damageSources().genericKill(), Float.MAX_VALUE); // dies during the last boss's death scene
                h.assertTrue(p.isDeadOrDying(), "the winner died");
                last[0].discard(); // the death scene's end: the win and its payout at the flow's next step
                return;
            }
            if (run.timeTicks() < 0) return; // not won yet
            CoreTests.eq(h, 0, trophies(p, Rush.STARS, AscensionTier.III) + p.getInventory().countItem(TrialItems.TRIAL_STAR.get()),
                    "nothing into the dead inventory");
            List<ItemStack> owed = PendingItems.get(server).of(p.getUUID());
            h.assertTrue(owed.stream().anyMatch(s -> s.is(TrialItems.RUSH_TROPHY_ITEM.get())) && owed.stream().anyMatch(s -> s.is(TrialItems.TRIAL_STAR.get())),
                    "the trophy and the star owed: " + owed);
            CoreTests.eq(h, Rush.STARS.coins(), owed.stream().mapToLong(Coins::valueOf).sum(), "the coins owed too");
            back[0] = server.getPlayerList().respawn(p, false, Entity.RemovalReason.KILLED);
        });
        h.succeedWhen(() -> {
            h.assertTrue(back[0] != null, "respawned after the win");
            ServerPlayer q = back[0];
            CoreTests.eq(h, 1, trophies(q, Rush.STARS, AscensionTier.III), "the trophy handed over at the respawn");
            CoreTests.eq(h, 1, q.getInventory().countItem(TrialItems.TRIAL_STAR.get()), "the star too");
            CoreTests.eq(h, Rush.STARS.coins(), Coins.countInventory(q), "and the coins");
            for (ResourceLocation b : Rush.STARS.bosses()) {
                CoreTests.eq(h, Rush.STARS.splitterReward(AscensionTier.III), AscensionAltar.splitters(q, b), b + ": its splitters x1.5");
                CoreTests.eq(h, 3, AscensionProgress.highest(q, b), b + ": tier III won, kept over the death");
            }
            CoreTests.eq(h, List.of(), PendingItems.get(server).of(q.getUUID()), "nothing owed any more");
            h.assertTrue(Bosses2Tests.received(q, "trial.celestialascent.delivered"), "with a line saying so");
            CoreTests.eq(h, 3, TrialProgress.highest(q, Rush.STARS), "the rush won at tier III, kept over the death");
            h.assertTrue(TrialProgress.firstWon(q, Rush.STARS, AscensionTier.III), "its first win marked");
            h.assertTrue(Bosses2Tests.received(q, "trial.celestialascent.won"), "the win's line");
        });
    }

    /**
     * Coordinator amendment 5, the winners online: the only winner held at the last boss's death logs out during its death
     * scene, so at its removal nobody can be paid or named: the run fails (no best time without names), and the player,
     * owed nothing, comes back to the altar at the next login.
     */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_win_logged_out", timeoutTicks = 300)
    public static void winWhoseWinnersAllLoggedOutFails(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        MinecraftServer server = level.getServer();
        TrialRecords.get(server).clear(Rush.STARS, AscensionTier.I);
        TrialTestKit.afterTest(h, () -> TrialRecords.get(server).clear(Rush.STARS, AscensionTier.I));
        GlobalPos altar = TrialTestKit.altar(h);
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 5.5));
        TrialTestKit.unlock(p, Rush.STARS, 0);
        TrialTestKit.seals(p, 3);
        TrialRun run = TrialTestKit.start(h, p, altar, Rush.STARS, AscensionTier.I, TrialTestKit.K_WIN_LOGGED_OUT);
        h.assertTrue(run != null, "the run started");
        GameProfile profile = p.getGameProfile();
        CelestialBoss[] last = {null};
        boolean[] gone = {false};
        h.onEachTick(() -> {
            if (gone[0]) return;
            if (last[0] == null) {
                if (run.phase() != TrialRun.Phase.FIGHT) return;
                CelestialBoss b = run.currentBoss(level);
                if (b == null || !b.isAlive() || b.tickCount < 1) return;
                b.hurt(b.damageSources().genericKill(), Float.MAX_VALUE);
                if (!run.lastBoss()) {
                    b.discard();
                    return;
                }
                last[0] = b; // its death scene plays
                h.assertTrue(run.winners().contains(p.getUUID()), "the player held as a winner");
                return;
            }
            gone[0] = true;
            server.getPlayerList().remove(p); // logs out during the death scene
            last[0].discard(); // its end: the payout at the flow's next step finds nobody online
        });
        ServerPlayer[] again = {null};
        h.succeedWhen(() -> {
            h.assertTrue(gone[0] && TrialRuns.get(server).byId(run.id()) == null, "the run is over");
            CoreTests.eq(h, List.of(), TrialRecords.get(server).best(Rush.STARS, AscensionTier.I), "no best time without names");
            CoreTests.eq(h, -1L, run.timeTicks(), "no time taken: it failed");
            if (again[0] == null) again[0] = TrialTestKit.login(h, profile);
            h.assertTrue(again[0].position().distanceTo(TrialAltarBlock.standBeside(level, altar.pos())) < 0.01, "back at the altar: " + again[0].position());
            paidNothing(h, again[0], Rush.STARS, AscensionTier.I, "the player who logged out");
        });
    }

    /** The stacks lying within 3 blocks of the player (what a delivery dropped at their feet). */
    private static List<ItemStack> atTheFeet(ServerPlayer p) {
        return p.serverLevel().getEntitiesOfClass(ItemEntity.class, p.getBoundingBox().inflate(3)).stream().map(ItemEntity::getItem).toList();
    }

    /**
     * Task 19 fix: a winner already out of the arena at the payout (they gave up by the beacon during the last boss's death
     * scene, so they stand at the altar) gets what did not fit at once, not at a later login: with a full inventory the
     * trophy, the star and the coins land at their feet by the altar right after the payout, nothing stays owed and nothing
     * lies in the arena. A winner still in the arena keeps the overflow owed (it would land where the run's end sweeps)
     * until the return.
     */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_win_outside", timeoutTicks = 300)
    public static void winnerOutsideAtThePayoutGetsTheOverflowAtOnce(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        MinecraftServer server = level.getServer();
        TrialRecords.get(server).clear(Rush.STARS, AscensionTier.I);
        TrialTestKit.afterTest(h, () -> TrialRecords.get(server).clear(Rush.STARS, AscensionTier.I));
        GlobalPos altar = TrialTestKit.altar(h);
        ServerPlayer stays = TrialTestKit.namedPlayerOnFloor(h, "trial-stays", new Vec3(8.5, 2, 5.5));
        ServerPlayer leaves = TrialTestKit.namedPlayerOnFloor(h, "trial-leaves", new Vec3(11.5, 2, 8.5));
        TrialTestKit.unlock(stays, Rush.STARS, 0);
        TrialTestKit.seals(stays, 3);
        TrialRun run = TrialTestKit.start(h, stays, altar, Rush.STARS, AscensionTier.I, TrialTestKit.K_WIN_OUTSIDE);
        h.assertTrue(run != null && run.active().size() == 2, "both went");
        for (ServerPlayer p : List.of(stays, leaves)) {
            Inventory inv = p.getInventory();
            for (int i = 0; i < inv.getContainerSize(); i++) inv.setItem(i, new ItemStack(Items.COBBLESTONE, 64)); // every slot full
        }
        BlockPos beacon = run.centre().offset(TrialArena.BEACON);
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(beacon), Direction.UP, beacon, false);
        CelestialBoss[] last = {null};
        long[] asked = {-1};
        boolean[] paid = {false};
        h.onEachTick(() -> {
            if (paid[0]) return;
            if (last[0] == null) {
                if (run.phase() != TrialRun.Phase.FIGHT) return;
                CelestialBoss b = run.currentBoss(level);
                if (b == null || !b.isAlive() || b.tickCount < 1) return;
                b.hurt(b.damageSources().genericKill(), Float.MAX_VALUE);
                if (!run.lastBoss()) {
                    b.discard();
                    return;
                }
                last[0] = b; // its death scene plays
                h.assertTrue(run.winners().contains(leaves.getUUID()), "the leaver held as a winner");
                level.getBlockState(beacon).useWithoutItem(level, leaves, hit); // asked to use it again
                asked[0] = level.getGameTime();
                return;
            }
            if (run.isActive(leaves.getUUID())) {
                if (level.getGameTime() - asked[0] < TrialRun.MIN_GAP) return;
                level.getBlockState(beacon).useWithoutItem(level, leaves, hit); // a real second use: gives up during the death scene
                h.assertFalse(run.isActive(leaves.getUUID()), "the leaver is out");
                h.assertTrue(leaves.position().distanceTo(TrialAltarBlock.standBeside(level, altar.pos())) < 0.01, "at the altar: " + leaves.position());
                h.assertTrue(last[0].isDeadOrDying() && !last[0].isRemoved(), "the last boss still in its death scene");
                last[0].discard(); // its end: the win and its payout at the flow's next step
                return;
            }
            if (run.phase() != TrialRun.Phase.RETURNING) return;
            paid[0] = true; // right after the payout
            CoreTests.eq(h, List.of(), PendingItems.get(server).of(leaves.getUUID()), "nothing stays owed to the winner outside the arena");
            List<ItemStack> dropped = atTheFeet(leaves);
            CoreTests.eq(h, 1, dropped.stream().filter(s -> s.is(TrialItems.RUSH_TROPHY_ITEM.get()) && props(s).get(RushTrophyBlock.RUSH) == Rush.STARS)
                    .mapToInt(ItemStack::getCount).sum(), "the rush trophy at their feet by the altar (a full inventory): " + dropped);
            CoreTests.eq(h, 1, dropped.stream().filter(s -> s.is(TrialItems.TRIAL_STAR.get())).mapToInt(ItemStack::getCount).sum(), "the Trial Star too");
            CoreTests.eq(h, Rush.STARS.coins(), dropped.stream().mapToLong(Coins::valueOf).sum(), "and the coins");
            h.assertTrue(Bosses2Tests.received(leaves, "trial.celestialascent.delivered"), "with a line saying so");
            List<ItemStack> owed = PendingItems.get(server).of(stays.getUUID());
            h.assertTrue(owed.stream().anyMatch(s -> s.is(TrialItems.RUSH_TROPHY_ITEM.get())) && owed.stream().anyMatch(s -> s.is(TrialItems.TRIAL_STAR.get())),
                    "the winner still in the arena keeps the overflow owed: " + owed);
            CoreTests.eq(h, 0, level.getEntitiesOfClass(ItemEntity.class, TrialArena.box(run.centre())).size(), "nothing lies in the arena");
            stays.getInventory().clearContent(); // room before the return
        });
        h.succeedWhen(() -> {
            h.assertTrue(paid[0] && TrialRuns.get(server).byId(run.id()) == null, "the run is over");
            CoreTests.eq(h, 1, trophies(stays, Rush.STARS, AscensionTier.I), "the winner in the arena got the trophy at the return");
            CoreTests.eq(h, List.of(), PendingItems.get(server).of(stays.getUUID()), "nothing owed any more");
            CoreTests.eq(h, List.of(), PendingItems.get(server).of(leaves.getUUID()), "nor to the one who left");
            level.getEntitiesOfClass(ItemEntity.class, leaves.getBoundingBox().inflate(3)).forEach(ItemEntity::discard); // the test floor left clean
        });
    }

    /**
     * A survival player whose inventory breaks while {@code breakAtAdd[0]} counts down (a broken mod's inventory): its
     * adds go through until the count reaches 0, and that add puts half of its stack in and throws. Removed when the test ends.
     */
    private static ServerPlayer playerWithABrokenInventory(GameTestHelper h, Vec3 rel, int[] breakAtAdd) {
        MinecraftServer server = h.getLevel().getServer();
        CommonListenerCookie cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), "trial-broken"), false);
        ServerPlayer p = new ServerPlayer(server, h.getLevel(), cookie.gameProfile(), cookie.clientInformation()) {
            private Inventory broken;

            @Override
            public Inventory getInventory() {
                Inventory real = super.getInventory();
                if (breakAtAdd[0] <= 0) return real;
                if (broken == null) {
                    broken = new Inventory(this) {
                        @Override
                        public boolean add(ItemStack stack) {
                            if (--breakAtAdd[0] > 0) return real.add(stack);
                            real.add(stack.split(stack.getCount() / 2)); // half of it went in
                            throw new IllegalStateException("a test's broken inventory");
                        }
                    };
                }
                return broken;
            }
        };
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        server.getPlayerList().placeNewPlayer(connection, p, cookie);
        UUID id = p.getUUID();
        TrialTestKit.afterTest(h, () -> {
            TrialTestKit.removePlayer(h, id);
            PendingItems.get(server).take(id);
        });
        p.setGameMode(GameType.SURVIVAL);
        p.moveTo(h.absoluteVec(rel));
        return p;
    }

    /** Rush trophies of this rush and tier among the stacks. */
    private static int trophiesIn(List<ItemStack> stacks, Rush rush, AscensionTier tier) {
        return stacks.stream().filter(s -> s.is(TrialItems.RUSH_TROPHY_ITEM.get()) && props(s).get(RushTrophyBlock.RUSH) == rush
                && Integer.valueOf(tier.number).equals(props(s).get(RushTrophyBlock.TIER))).mapToInt(ItemStack::getCount).sum();
    }

    /**
     * Task 19 fix, as the Task 21 fix has it: a payment cut short (the inventory throws as the first coin stack goes in)
     * owes what was not given (the coin stack's rest and every stack after it), so the stacks held and owed are one win's
     * rewards, nothing lost and nothing twice. The first win's claim is spent, its trophy and star being held by then, so
     * the next win at that rush and tier pays no second trophy or star; and the win is recorded all the same (the rush's
     * progress, each boss's win and kill) before the exception goes on.
     */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_win_cut_short", timeoutTicks = 100)
    public static void paymentCutShortPaysOnceAndRecordsTheWin(GameTestHelper h) {
        MinecraftServer server = h.getLevel().getServer();
        int[] breakAtAdd = {0};
        ServerPlayer p = playerWithABrokenInventory(h, new Vec3(8.5, 2, 8.5), breakAtAdd);
        p.getInventory().clearContent();
        breakAtAdd[0] = 3; // the trophy, the star, then the first coin stack breaks the inventory
        RuntimeException thrown = null;
        try {
            TrialRewards.pay(p, Rush.STARS, AscensionTier.I);
        } catch (RuntimeException e) {
            thrown = e;
        }
        h.assertTrue(thrown != null, "the broken inventory's exception went on");
        h.assertTrue(TrialProgress.firstWon(p, Rush.STARS, AscensionTier.I), "the first win's claim spent: its trophy and star are held");
        CoreTests.eq(h, 1, TrialProgress.highest(p, Rush.STARS), "the rush's win recorded all the same");
        for (ResourceLocation b : Rush.STARS.bosses()) {
            h.assertTrue(Progress.has(p, b), b + ": the kill recorded all the same");
            CoreTests.eq(h, 1, AscensionProgress.highest(p, b), b + ": tier I won");
        }
        List<ItemStack> owed = PendingItems.get(server).of(p.getUUID());
        long heldCoins = Coins.countInventory(p), owedCoins = owed.stream().mapToLong(Coins::valueOf).sum();
        h.assertTrue(heldCoins > 0 && owedCoins > 0, "half the coin stack went in, the rest owed: " + heldCoins + " held, " + owedCoins + " owed");
        CoreTests.eq(h, Rush.STARS.coins(), heldCoins + owedCoins, "the coins held and owed: the win's, once");
        CoreTests.eq(h, 1, trophies(p, Rush.STARS, AscensionTier.I), "the trophy given before the break");
        CoreTests.eq(h, 1, p.getInventory().countItem(TrialItems.TRIAL_STAR.get()), "and the star");
        h.assertFalse(owed.stream().anyMatch(s -> s.is(TrialItems.RUSH_TROPHY_ITEM.get()) || s.is(TrialItems.TRIAL_STAR.get())), "neither owed as well: " + owed);
        PendingItems.get(server).take(p.getUUID());
        p.getInventory().clearContent();
        h.assertFalse(TrialRewards.pay(p, Rush.STARS, AscensionTier.I), "the next win is no first win");
        CoreTests.eq(h, 0, trophies(p, Rush.STARS, AscensionTier.I), "no second trophy");
        CoreTests.eq(h, 0, p.getInventory().countItem(TrialItems.TRIAL_STAR.get()), "no second star");
        CoreTests.eq(h, Rush.STARS.coins(), Coins.countInventory(p), "its coins paid");
        CoreTests.eq(h, List.of(), PendingItems.get(server).of(p.getUUID()), "nothing owed");
        h.succeed();
    }

    /**
     * Task 21 fix: the inventory throws at the trophy itself. What a throwing inventory did not take is owed, and so is
     * every stack after it: the trophy and the star are owed (nothing held), so the claim is spent with them (left unset,
     * the next win would pay a second trophy and star on top of the owed ones). The splitters and coins are owed too, the
     * win is recorded all the same (the rush's progress, each boss's win and kill), and the exception goes on.
     */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_win_cut_short", timeoutTicks = 100)
    public static void paymentCutShortAtTheTrophy(GameTestHelper h) {
        MinecraftServer server = h.getLevel().getServer();
        int[] breakAtAdd = {0};
        ServerPlayer p = playerWithABrokenInventory(h, new Vec3(11.5, 2, 8.5), breakAtAdd);
        p.getInventory().clearContent();
        breakAtAdd[0] = 1; // the trophy's add breaks the inventory (half of one: nothing goes in)
        RuntimeException thrown = null;
        try {
            TrialRewards.pay(p, Rush.STARS, AscensionTier.II);
        } catch (RuntimeException e) {
            thrown = e;
        }
        h.assertTrue(thrown != null, "the broken inventory's exception went on");
        CoreTests.eq(h, 0, trophies(p, Rush.STARS, AscensionTier.II) + p.getInventory().countItem(TrialItems.TRIAL_STAR.get()), "neither trophy nor star held");
        CoreTests.eq(h, 0L, Coins.countInventory(p), "no coins held");
        List<ItemStack> owed = PendingItems.get(server).of(p.getUUID());
        CoreTests.eq(h, 1, trophiesIn(owed, Rush.STARS, AscensionTier.II), "the trophy owed: " + owed);
        CoreTests.eq(h, 1, owed.stream().filter(s -> s.is(TrialItems.TRIAL_STAR.get())).mapToInt(ItemStack::getCount).sum(), "the star owed");
        for (ResourceLocation b : Rush.STARS.bosses()) {
            CoreTests.eq(h, Rush.STARS.splitterReward(AscensionTier.II), owed.stream().filter(s -> s.is(AscensionItems.SPLITTER.get()) && b.equals(AscensionItems.bossOf(s)))
                    .mapToInt(ItemStack::getCount).sum(), b + ": its splitters owed");
        }
        CoreTests.eq(h, Rush.STARS.coins(), owed.stream().mapToLong(Coins::valueOf).sum(), "the coins owed");
        h.assertTrue(TrialProgress.firstWon(p, Rush.STARS, AscensionTier.II), "the claim spent with the trophy and the star owed");
        CoreTests.eq(h, 2, TrialProgress.highest(p, Rush.STARS), "the rush's win at tier II recorded all the same");
        for (ResourceLocation b : Rush.STARS.bosses()) {
            h.assertTrue(Progress.has(p, b), b + ": the kill recorded all the same");
            CoreTests.eq(h, 1, AscensionProgress.highest(p, b), b + ": the newcomer up one tier (spec §2)");
        }
        PendingItems.get(server).take(p.getUUID()); // handed over
        h.assertFalse(TrialRewards.pay(p, Rush.STARS, AscensionTier.II), "the next win is no first win");
        CoreTests.eq(h, 0, trophies(p, Rush.STARS, AscensionTier.II) + p.getInventory().countItem(TrialItems.TRIAL_STAR.get()), "no second trophy or star");
        CoreTests.eq(h, Rush.STARS.coins(), Coins.countInventory(p), "its coins paid");
        h.succeed();
    }

    /**
     * Task 23 fix 2: the inventory throws at the trophy, and the claim run after it throws as well (a broken mod's hook; a
     * player's attachment write cannot be made to throw, so the test hands giveAll a claim that does). The inventory's
     * exception is the one that goes on, the claim's added to it as suppressed (not the other way round, which would hide
     * the cause); the owing ran before the claim, so the trophy, the star and the coins are all owed.
     */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_win_cut_short", timeoutTicks = 100)
    public static void throwingClaimKeepsTheInventorysException(GameTestHelper h) {
        MinecraftServer server = h.getLevel().getServer();
        int[] breakAtAdd = {0};
        ServerPlayer p = playerWithABrokenInventory(h, new Vec3(5.5, 2, 8.5), breakAtAdd);
        p.getInventory().clearContent();
        List<ItemStack> items = new java.util.ArrayList<>(List.of(TrialItems.rushTrophy(Rush.STARS, AscensionTier.III), new ItemStack(TrialItems.TRIAL_STAR.get())));
        items.addAll(Coins.breakdown(Rush.STARS.coins()));
        breakAtAdd[0] = 1; // the trophy's add breaks the inventory
        boolean[] claimTried = {false};
        RuntimeException thrown = null;
        try {
            TrialRewards.giveAll(p, items, 2, () -> {
                claimTried[0] = true;
                throw new IllegalStateException("a test's broken claim");
            });
        } catch (RuntimeException e) {
            thrown = e;
        }
        h.assertTrue(thrown != null, "an exception went on");
        CoreTests.eq(h, "a test's broken inventory", thrown.getMessage(), "the inventory's exception goes on, not the claim's");
        CoreTests.eq(h, List.of("a test's broken claim"), java.util.Arrays.stream(thrown.getSuppressed()).map(Throwable::getMessage).toList(),
                "the claim's exception suppressed by it");
        h.assertTrue(claimTried[0], "the claim was tried");
        List<ItemStack> owed = PendingItems.get(server).of(p.getUUID());
        CoreTests.eq(h, 1, trophiesIn(owed, Rush.STARS, AscensionTier.III), "the trophy owed: " + owed);
        CoreTests.eq(h, 1, owed.stream().filter(s -> s.is(TrialItems.TRIAL_STAR.get())).mapToInt(ItemStack::getCount).sum(), "the star owed");
        CoreTests.eq(h, Rush.STARS.coins(), owed.stream().mapToLong(Coins::valueOf).sum(), "the coins owed");
        h.succeed();
    }

    /**
     * After a first win at tier I, alone: the rush's rewards held once (a rush trophy, a Trial Star, the coins; no splitters
     * at tier I), nothing owed, the rush won once with its first win, each boss killed and won, one best time (the run's),
     * one win's line, the player back at the altar.
     */
    private static void paidOnce(GameTestHelper h, ServerPlayer p, GlobalPos altar, TrialRun run) {
        ServerLevel level = h.getLevel();
        Rush rush = run.rush();
        h.assertTrue(TrialRuns.get(level.getServer()).byId(run.id()) == null, "the run is over");
        CoreTests.eq(h, 1, trophies(p, rush, AscensionTier.I), "one rush trophy of tier I");
        CoreTests.eq(h, 1, p.getInventory().countItem(TrialItems.TRIAL_STAR.get()), "one Trial Star");
        CoreTests.eq(h, rush.coins(), Coins.countInventory(p), "the rush's coins, once");
        CoreTests.eq(h, List.of(), PendingItems.get(level.getServer()).of(p.getUUID()), "nothing owed");
        CoreTests.eq(h, 1, TrialProgress.highest(p, rush), "the rush won at tier I");
        CoreTests.eq(h, 1 << 1, TrialProgress.firstWins(p, rush), "one first win, tier I");
        for (ResourceLocation b : rush.bosses()) {
            h.assertTrue(Progress.has(p, b), b + ": the kill recorded");
            h.assertTrue(AscensionProgress.highest(p, b) >= 1, b + ": the win at tier I recorded");
            h.assertFalse(AscensionProgress.hasTrophy(p, b, AscensionTier.I), b + ": no boss trophy");
        }
        List<TrialRecords.Entry> best = TrialRecords.get(level.getServer()).best(rush, AscensionTier.I);
        CoreTests.eq(h, 1, best.size(), "one best time");
        CoreTests.eq(h, run.timeTicks(), best.get(0).ticks(), "the run's time");
        CoreTests.eq(h, 1, TrialTestKit.receivedCount(p, "trial.celestialascent.won"), "one win's line");
        h.assertTrue(p.position().distanceTo(TrialAltarBlock.standBeside(level, altar.pos())) < 0.01, "back at the altar: " + p.position());
    }

    /**
     * Final fix (coverage): a Titans run to a win, its four titans one after another in ladder order (each killed as it
     * comes), paid once ({@link #paidOnce}).
     */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_win_titans", timeoutTicks = 400)
    public static void titansRushWinsAndPaysOnce(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        TrialTestKit.clearBestTimes(h, Rush.TITANS, AscensionTier.I);
        TrialTestKit.afterTest(h, () -> CoreTests.clearWeather(level)); // should a Storm Titan's stage change start a storm
        GlobalPos altar = TrialTestKit.altar(h);
        ServerPlayer p = TrialTestKit.namedPlayerOnFloor(h, "trial-titans", new Vec3(8.5, 2, 5.5));
        TrialTestKit.unlock(p, Rush.TITANS, 0);
        TrialTestKit.seals(p, Rush.TITANS.seals());
        TrialRun run = TrialTestKit.start(h, p, altar, Rush.TITANS, AscensionTier.I, TrialTestKit.K_RUN_TITANS);
        h.assertTrue(run != null && run.roster().size() == 1, "started alone");
        CoreTests.eq(h, 0, AscensionAltar.seals(p), "a seal per titan paid");
        List<ResourceLocation> order = new ArrayList<>();
        h.onEachTick(() -> {
            if (run.phase() != TrialRun.Phase.FIGHT) return;
            CelestialBoss b = run.currentBoss(level);
            if (b == null || !b.isAlive() || b.tickCount < 1) return;
            order.add(BuiltInRegistries.ENTITY_TYPE.getKey(b.getType()));
            b.hurt(b.damageSources().genericKill(), Float.MAX_VALUE);
            b.discard();
        });
        h.succeedWhen(() -> {
            CoreTests.eq(h, Rush.TITANS.bosses(), order, "the four titans once each, in ladder order");
            paidOnce(h, p, altar, run);
        });
    }

    /**
     * Final fix (coverage): an Empire & Abyss run to a win: the Sentinel Construct, then the Ender Colossus, whose stage
     * change calls its guards (they share the run's rush and stay; one a player kills on its own drops nothing in the
     * arena), then the Void Sovereign; paid once ({@link #paidOnce}).
     */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_win_empire", timeoutTicks = 600)
    public static void empireAbyssRushWinsAndPaysOnce(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        TrialTestKit.clearBestTimes(h, Rush.EMPIRE_ABYSS, AscensionTier.I);
        GlobalPos altar = TrialTestKit.altar(h);
        ServerPlayer p = TrialTestKit.namedPlayerOnFloor(h, "trial-empire", new Vec3(8.5, 2, 5.5));
        p.getAbilities().invulnerable = true; // the Colossus and its guards stand a while: none takes the only player out
        TrialTestKit.unlock(p, Rush.EMPIRE_ABYSS, 0);
        TrialTestKit.seals(p, Rush.EMPIRE_ABYSS.seals());
        TrialRun run = TrialTestKit.start(h, p, altar, Rush.EMPIRE_ABYSS, AscensionTier.I, TrialTestKit.K_RUN_EMPIRE);
        h.assertTrue(run != null && run.roster().size() == 1, "started alone");
        CoreTests.eq(h, 0, AscensionAltar.seals(p), "a seal per boss paid");
        List<ResourceLocation> order = new ArrayList<>();
        List<SentinelConstruct> guards = new ArrayList<>();
        int[] stageAt = {-1};
        SentinelConstruct[] killed = {null};
        Supplier<List<SentinelConstruct>> guardsNow = () -> level.getEntitiesOfClass(SentinelConstruct.class, TrialArena.box(run.centre()),
                CelestialBoss::minorBoss);
        h.onEachTick(() -> {
            if (TrialRuns.get(level.getServer()).byId(run.id()) == null) return;
            for (SentinelConstruct g : guardsNow.get()) if (g.isAlive()) g.setNoAi(true); // as EnderColossusTests: held still
            if (run.phase() != TrialRun.Phase.FIGHT) return;
            CelestialBoss b = run.currentBoss(level);
            if (b == null || !b.isAlive() || b.tickCount < 1) return;
            if (b instanceof EnderColossus colossus) {
                for (BossMinion m : colossus.minions()) m.discard(); // its Riftlings
                if (stageAt[0] < 0) { // its stage change: the guards come
                    AiRuleTests.idle(colossus);
                    colossus.setHealth(colossus.getMaxHealth() * 0.6f);
                    stageAt[0] = colossus.tickCount;
                    return;
                }
                if (killed[0] == null) {
                    if (colossus.tickCount - stageAt[0] < CelestialBoss.TRANSITION_TICKS + 4) return; // its stage-change scene first
                    AiRuleTests.idle(colossus);
                    guards.addAll(guardsNow.get());
                    h.assertFalse(guards.isEmpty(), "the stage change called its guards, and they stayed");
                    for (SentinelConstruct g : guards) CoreTests.eq(h, run.id(), g.rushRun(), "a guard shares the run's rush");
                    SentinelConstruct g = guards.get(0);
                    g.creditDamage(p, g.getMaxHealth()); // enough for its loot
                    g.invulnerableTime = 0;
                    g.hurt(level.damageSources().playerAttack(p), 1f); // a player hit it just now: its XP
                    g.hurt(level.damageSources().genericKill(), Float.MAX_VALUE);
                    h.assertTrue(g.isDeadOrDying() && !g.diesWithParent(), "a guard killed on its own");
                    killed[0] = g;
                    return;
                }
                if (!killed[0].isRemoved()) return; // its death scene, at whose end a drop would come
                CoreTests.eq(h, List.of(0, 0), List.of(level.getEntitiesOfClass(ItemEntity.class, TrialArena.box(run.centre())).size(),
                        level.getEntitiesOfClass(ExperienceOrb.class, TrialArena.box(run.centre())).size()), "the rush guard dropped nothing: items, XP orbs");
            }
            order.add(BuiltInRegistries.ENTITY_TYPE.getKey(b.getType()));
            b.hurt(b.damageSources().genericKill(), Float.MAX_VALUE);
            b.discard();
        });
        h.succeedWhen(() -> {
            CoreTests.eq(h, Rush.EMPIRE_ABYSS.bosses(), order, "the three bosses once each, in ladder order");
            h.assertTrue(killed[0] != null, "the Colossus called its guards");
            h.assertTrue(guards.stream().allMatch(SentinelConstruct::isRemoved), "its guards went with it");
            paidOnce(h, p, altar, run);
        });
    }
}

package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.economy.Bank;
import com.celestialascent.economy.CoinTier;
import com.celestialascent.economy.Coins;
import com.celestialascent.economy.Economy;
import com.celestialascent.economy.ShopStallBlockEntity;
import com.celestialascent.progress.Progress;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/** Logic tests for frameworks and the economy. Run with ./gradlew runGameTestServer. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class CoreTests {
    private CoreTests() {}

    static final String FLOOR = "test_floor";

    /**
     * Removes a finished boss test's boss and mock player. The framework leaves both behind, and the boss keeps
     * fighting the player while the next batch runs on the same ground: the player's death changed the player count
     * around the next batch's titan (titanKillRecordsProgressAndOwnedLoot failed now and then).
     * Ported from port/forge-1.20.1 (5672d65).
     */
    static void cleanUp(GameTestHelper h, net.minecraft.world.entity.Entity boss, ServerPlayer player) {
        boss.discard();
        h.getLevel().getServer().getPlayerList().remove(player);
        clearWeather(h.getLevel()); // the Storm Titan's stage change starts a thunderstorm
    }

    /**
     * Takes a passing test's players out of the player list, which the framework never does: a player left behind stays
     * in the world for the rest of the run, and one moved onto the test's ground counts as a participant of every later
     * boss within 64 blocks (B1: its health per player, its gear scaling). Players already gone are skipped.
     */
    static void removePlayers(GameTestHelper h, ServerPlayer... players) {
        var list = h.getLevel().getServer().getPlayerList();
        for (ServerPlayer p : players) if (list.getPlayer(p.getUUID()) == p) list.remove(p);
    }

    /**
     * Clear sky right now. The Storm Titan starts a thunderstorm when it changes stage, and with the weather cycle off
     * (GameTest worlds) it never ends: on Forge 1.20.x, whose test world is saved, not even between runs. Rain makes
     * targets "wet" (Tide's +2 damage). Setting the levels too ends the rain this tick instead of fading it out.
     */
    static void clearWeather(net.minecraft.server.level.ServerLevel level) {
        level.setWeatherParameters(20_000_000, 0, false, false);
        level.setRainLevel(0);
        level.setThunderLevel(0);
    }

    /**
     * Runs the chunk system on the server thread (as a blocking chunk load does) until every chunk within {@code radius}
     * of chunk ({@code cx}, {@code cz}) ticks entities, 10 s at most. For a test that forces chunks round its floor: a
     * forced chunk ticks entities only once the chunks 2 round it have loaded too, in wall-clock time, while the GameTest
     * server runs ahead, so a mob that walks, flies or stands there froze until then (the Leviathan's island tests, the
     * Colossus's crystals). Called right after forcing them, it makes the test's first tick come after.
     */
    static void untilTheyTick(net.minecraft.server.level.ServerLevel level, int cx, int cz, int radius) {
        long until = net.minecraft.Util.getMillis() + 10_000;
        while (net.minecraft.Util.getMillis() < until) {
            boolean all = true;
            for (int x = cx - radius; x <= cx + radius && all; x++) {
                for (int z = cz - radius; z <= cz + radius && all; z++) all = level.isPositionEntityTicking(new BlockPos(x << 4, 0, z << 4));
            }
            if (all) return;
            if (!level.getChunkSource().pollTask()) java.util.concurrent.locks.LockSupport.parkNanos(100_000L);
        }
    }

    static void eq(GameTestHelper h, Object expected, Object actual, String what) {
        if (!java.util.Objects.equals(expected, actual)) h.fail(what + ": expected " + expected + " but was " + actual);
    }

    @GameTest(template = FLOOR)
    public static void coinBreakdownIsGreedy(GameTestHelper h) {
        List<ItemStack> parts = Coins.breakdown(1_234_567);
        long sum = parts.stream().mapToLong(Coins::valueOf).sum();
        eq(h, 1_234_567L, sum, "breakdown total");
        eq(h, Economy.coin(CoinTier.VOID), parts.get(0).getItem(), "largest coin first");
        eq(h, 7, parts.size(), "one stack per tier");
        eq(h, 0, Coins.breakdown(0).size(), "zero amount");
        h.succeed();
    }

    @GameTest(template = FLOOR)
    public static void paymentMakesChange(GameTestHelper h) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        p.getInventory().clearContent();
        p.getInventory().add(new ItemStack(Economy.coin(CoinTier.GOLD), 2)); // 200
        h.assertTrue(Coins.removeFromInventory(p, 35), "pay 35 from 200");
        eq(h, 165L, Coins.countInventory(p), "change returned");
        h.assertTrue(!Coins.removeFromInventory(p, 1000), "cannot overpay");
        eq(h, 165L, Coins.countInventory(p), "failed payment takes nothing");
        removePlayers(h, p);
        h.succeed();
    }

    @GameTest(template = FLOOR)
    public static void bankDepositWithdraw(GameTestHelper h) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        Bank bank = Bank.get(h.getLevel().getServer());
        long start = bank.balance(p.getUUID());
        bank.deposit(p.getUUID(), 500);
        eq(h, start + 500, bank.balance(p.getUUID()), "after deposit");
        h.assertTrue(!bank.withdraw(p.getUUID(), start + 501), "overdraw refused");
        h.assertTrue(bank.withdraw(p.getUUID(), 200), "withdraw 200");
        eq(h, start + 300, bank.balance(p.getUUID()), "after withdraw");
        removePlayers(h, p);
        h.succeed();
    }

    @GameTest(template = FLOOR)
    public static void shopPurchaseTransfersItemsAndMoney(GameTestHelper h) {
        BlockPos rel = new BlockPos(2, 1, 2);
        h.setBlock(rel, Economy.SHOP_STALL.get());
        ShopStallBlockEntity be = (ShopStallBlockEntity) h.getLevel().getBlockEntity(h.absolutePos(rel));
        ServerPlayer seller = h.makeMockServerPlayerInLevel();
        ServerPlayer buyer = h.makeMockServerPlayerInLevel();
        be.setOwner(seller);
        be.setPrice(50);
        be.setBundle(4);
        be.stock.setItem(0, new ItemStack(Items.DIAMOND, 6));

        Bank bank = Bank.get(h.getLevel().getServer());
        long sellerBefore = bank.balance(seller.getUUID());
        buyer.getInventory().clearContent();
        buyer.getInventory().add(new ItemStack(Economy.coin(CoinTier.SILVER), 6)); // 60

        eq(h, ShopStallBlockEntity.Purchase.OWN_SHOP, be.buy(seller), "owner cannot buy");
        eq(h, ShopStallBlockEntity.Purchase.OK, be.buy(buyer), "first purchase");
        eq(h, 2, be.stockCount(), "stock reduced by bundle");
        eq(h, 10L, Coins.countInventory(buyer), "buyer paid 50");
        eq(h, sellerBefore + 50, bank.balance(seller.getUUID()), "seller credited");
        h.assertTrue(buyer.getInventory().countItem(Items.DIAMOND) == 4, "buyer received 4 diamonds");
        eq(h, ShopStallBlockEntity.Purchase.OUT_OF_STOCK, be.buy(buyer), "only 2 left of a 4-bundle");
        be.stock.setItem(1, new ItemStack(Items.DIAMOND, 10));
        eq(h, ShopStallBlockEntity.Purchase.CANNOT_AFFORD, be.buy(buyer), "buyer has 10 left");
        removePlayers(h, seller, buyer);
        h.succeed();
    }

    @GameTest(template = FLOOR)
    public static void bossHealthScalesWithPlayers(GameTestHelper h) {
        eq(h, 400.0, CelestialBoss.scaledHealth(400, 1, 0.5), "solo");
        eq(h, 800.0, CelestialBoss.scaledHealth(400, 3, 0.5), "three players");
        eq(h, 400.0, CelestialBoss.scaledHealth(400, 0, 0.5), "no players counts as one");
        eq(h, 1.0, CelestialBoss.damageScaleFor(900), "under the cap: no scaling");
        h.assertTrue(Math.abs(CelestialBoss.damageScaleFor(3000) - 3000 / 1024.0) < 1e-9, "Void Sovereign keeps 3000 effective HP");
        h.succeed();
    }

    @GameTest(template = FLOOR)
    public static void bossPhasesFromHealth(GameTestHelper h) {
        float[] t = {0.66f, 0.33f};
        eq(h, 0, CelestialBoss.phaseFor(1.0f, t), "full health");
        eq(h, 1, CelestialBoss.phaseFor(0.6f, t), "below 66%");
        eq(h, 2, CelestialBoss.phaseFor(0.1f, t), "below 33%");
        // Health set to exactly a threshold share reaches the stage for every max health: float rounding of
        // (max * share) / max lands up to an ulp above the threshold for some maxima (e.g. 429-454 at 0.6).
        float[] t6 = {0.6f, 0.3f};
        for (int max = 100; max <= 3000; max++) {
            float m = max;
            if (CelestialBoss.phaseFor((m * 0.6f) / m, t6) != 1 || CelestialBoss.phaseFor((m * 0.3f) / m, t6) != 2)
                throw new net.minecraft.gametest.framework.GameTestAssertException("a threshold share misses its stage at max health " + max);
        }
        h.succeed();
    }

    @GameTest(template = FLOOR)
    public static void progressRecordsFirstKillOnly(GameTestHelper h) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "frost_titan");
        h.assertTrue(!Progress.has(p, id), "fresh player has no kills");
        h.assertTrue(Progress.recordKill(p, id), "first kill is new");
        h.assertTrue(!Progress.recordKill(p, id), "second kill is not new");
        h.assertTrue(Progress.has(p, id), "kill remembered");
        h.assertTrue(p.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR)
                .getModifier(ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "constellation_frost")) != null, "constellation bonus applied");
        removePlayers(h, p);
        h.succeed();
    }

    @GameTest(template = FLOOR)
    public static void stationKeepsSlotsOnReload(GameTestHelper h) {
        BlockPos rel = new BlockPos(2, 1, 2);
        h.setBlock(rel, com.celestialascent.titans.Titans.TITAN_FORGE.get());
        var be = (com.celestialascent.core.station.StationBlockEntity) h.getLevel().getBlockEntity(h.absolutePos(rel));
        var lookup = h.getLevel().registryAccess();
        be.items.setItem(2, new ItemStack(com.celestialascent.titans.Titans.TITAN_SHARD.get(), 3)); // a material, no base item
        var tag = be.saveWithoutMetadata(lookup);
        be.items.removeAllItems();
        be.loadWithComponents(tag, lookup);
        h.assertTrue(be.items.getItem(0).isEmpty(), "base slot stays empty after reload");
        eq(h, 3, be.items.getItem(2).getCount(), "shards stay in their slot");
        h.succeed();
    }

    @GameTest(template = FLOOR)
    public static void retrogenSeesPlayerBuilds(GameTestHelper h) {
        var level = h.getLevel();
        // Natural blocks only: no build found.
        h.setBlock(new BlockPos(2, 1, 2), net.minecraft.world.level.block.Blocks.STONE);
        h.setBlock(new BlockPos(3, 1, 2), net.minecraft.world.level.block.Blocks.DIRT);
        h.setBlock(new BlockPos(4, 1, 2), net.minecraft.world.level.block.Blocks.OAK_LOG);
        h.setBlock(new BlockPos(5, 1, 2), net.minecraft.world.level.block.Blocks.OAK_LEAVES);
        h.setBlock(new BlockPos(6, 1, 2), net.minecraft.world.level.block.Blocks.IRON_ORE);
        var box = net.minecraft.world.level.levelgen.structure.BoundingBox.fromCorners(h.absolutePos(new BlockPos(1, 1, 1)), h.absolutePos(new BlockPos(7, 3, 4)));
        h.assertTrue(com.celestialascent.retrogen.SiteCheck.findPlayerBuild(level, box) == null, "natural blocks are not a build");
        for (var block : java.util.List.of(net.minecraft.world.level.block.Blocks.CHEST, net.minecraft.world.level.block.Blocks.OAK_PLANKS,
                net.minecraft.world.level.block.Blocks.TORCH, net.minecraft.world.level.block.Blocks.GLASS, net.minecraft.world.level.block.Blocks.RED_BED)) {
            h.setBlock(new BlockPos(3, 2, 3), block);
            BlockPos found = com.celestialascent.retrogen.SiteCheck.findPlayerBuild(level, box);
            h.assertTrue(h.absolutePos(new BlockPos(3, 2, 3)).equals(found), block + " counts as a player build");
            h.setBlock(new BlockPos(3, 2, 3), net.minecraft.world.level.block.Blocks.AIR);
        }
        h.succeed();
    }
}

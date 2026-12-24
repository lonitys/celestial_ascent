package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.economy.Bank;
import com.celestialascent.economy.Coins;
import com.celestialascent.empire.Empire;
import com.celestialascent.empire.PylonBlock;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/** The coins of the builds (decisions I.1–I.3): an amount in its reader's language, a shortfall named, a pylon paid before it gives. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class CoinsTests {
    private CoinsTests() {}

    static final String COINS = "c2_coins";

    /**
     * Decision I.1: an amount groups its thousands by its reader's language, never the machine's locale: '.' for every
     * German, ',' for every other language. The server (a dedicated one here) formats for itself in English, and for a
     * player in the language that player's client reported.
     */
    @GameTest(template = CoreTests.FLOOR, batch = COINS)
    public static void coinsReadInTheReadersLanguage(GameTestHelper h) {
        CoreTests.eq(h, "15,900 ✦", Coins.format(15_900, "en_us"), "English groups with a comma");
        CoreTests.eq(h, "15.900 ✦", Coins.format(15_900, "de_de"), "German with a dot");
        CoreTests.eq(h, "1.234.567 ✦", Coins.format(1_234_567, "de_ch"), "every German with a dot");
        CoreTests.eq(h, "1,234,567 ✦", Coins.format(1_234_567, "fr_fr"), "every other language with a comma");
        CoreTests.eq(h, "999 ✦", Coins.format(999, "de_de"), "no group under a thousand");
        CoreTests.eq(h, "0 ✦", Coins.format(0, "en_us"), "nothing");
        CoreTests.eq(h, "0 ✦", Coins.format(0, "de_de"), "nothing, in German too");
        CoreTests.eq(h, "-1,234 ✦", Coins.format(-1_234, "en_us"), "a negative amount: one minus before its groups");
        CoreTests.eq(h, "-999 ✦", Coins.format(-999, "de_de"), "and no group under a thousand");
        String min = Coins.format(Long.MIN_VALUE, "en_us");
        h.assertTrue(min.startsWith("-9,223,") && min.chars().filter(c -> c == '-').count() == 1, "Long.MIN_VALUE with one minus: " + min);
        CoreTests.eq(h, "en_us", Coins.localLanguage.get(), "a dedicated server reads English");
        CoreTests.eq(h, "585,000 ✦", Coins.format(585_000), "so its own format is English");
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 4.5));
        try {
            CoreTests.eq(h, "3,000 ✦", Coins.format(3_000, p), "a player who reports English");
            language(p, "de_de");
            CoreTests.eq(h, "3.000 ✦", Coins.format(3_000, p), "a player who reports German reads a dot");
        } finally {
            CoreTests.removePlayers(h, p);
        }
        h.succeed();
    }

    /**
     * Decision I.2: Coins.pay takes from the carried coins or the bank, never both, so a cost is payable when one of them
     * alone covers it; the refusal names the price and the shortfall (the price less the larger source); a charge that
     * cannot be paid takes nothing; a creative player pays nothing.
     */
    @GameTest(template = CoreTests.FLOOR, batch = COINS)
    public static void aShortfallNamesWhatOneSourceLacks(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 4.5));
        Bank bank = Bank.get(p.server);
        try {
            p.getInventory().clearContent();
            Coins.give(p, 3_000);
            bank.deposit(p.getUUID(), 4_000);
            h.assertFalse(Coins.canPay(p, 5_000), "3,000 carried and 4,000 banked: neither alone pays 5,000");
            CoreTests.eq(h, 1_000L, Coins.shortfall(p, 5_000), "the shortfall: 5,000 less the larger source");
            h.assertFalse(Coins.charge(p, 5_000), "so the charge fails");
            CoreTests.eq(h, 3_000L, Coins.countInventory(p), "and takes nothing carried");
            CoreTests.eq(h, 4_000L, bank.balance(p.getUUID()), "nor from the bank");
            Component msg = Coins.shortfallMessage(p, 5_000);
            h.assertTrue(msg.getContents() instanceof TranslatableContents t && t.getKey().equals("message.celestialascent.coins_short")
                    && t.getArgs().length == 2 && "5,000 ✦".equals(t.getArgs()[0]) && "1,000 ✦".equals(t.getArgs()[1]),
                    "the refusal names the price and the shortfall: " + msg);
            h.assertTrue(Coins.canPay(p, 4_000) && Coins.shortfall(p, 4_000) == 0, "the bank alone pays 4,000");
            h.assertTrue(Coins.charge(p, 4_000), "the charge takes it from the bank");
            CoreTests.eq(h, 0L, bank.balance(p.getUUID()), "the bank paid");
            CoreTests.eq(h, 3_000L, Coins.countInventory(p), "the carried coins kept");
            p.setGameMode(GameType.CREATIVE);
            h.assertTrue(Coins.canPay(p, 1_000_000) && Coins.charge(p, 1_000_000), "a creative player pays nothing");
            CoreTests.eq(h, 3_000L, Coins.countInventory(p), "and keeps every coin");
        } finally {
            bank.withdraw(p.getUUID(), bank.balance(p.getUUID()));
            CoreTests.removePlayers(h, p);
        }
        h.succeed();
    }

    /**
     * Decision I.3: a pylon whose cost neither the carried coins nor the bank covers alone (2,000 each, 3,000 asked) takes
     * nothing, stays broken and names the shortfall; once the bank holds 3,000 it takes the plating, the purpur and the
     * bank's coins and is restored. A German reader without the items reads the cost with a dot; a creative player restores
     * it without items and pays nothing.
     */
    @GameTest(template = CoreTests.FLOOR, batch = COINS)
    public static void aPylonTakesNothingItCannotBePaidFor(GameTestHelper h) {
        BlockPos rel = new BlockPos(4, 1, 4);
        BlockState broken = Empire.PYLON.get().defaultBlockState().setValue(PylonBlock.KIND, PylonBlock.Kind.CRAFT);
        h.setBlock(rel, broken);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(7.5, 2, 4.5));
        Bank bank = Bank.get(p.server);
        BlockPos abs = h.absolutePos(rel);
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(abs), Direction.UP, abs, false);
        try {
            p.getInventory().clearContent();
            language(p, "de_de");
            h.getLevel().getBlockState(abs).useWithoutItem(h.getLevel(), p, hit);
            Object[] needs = sent(p, "message.celestialascent.pylon_needs");
            h.assertTrue(needs != null && needs.length == 3 && "3.000 ✦".equals(needs[2]),
                    "no items: the needs name the cost in the reader's German: " + (needs == null ? "none" : List.of(needs)));
            h.assertFalse(h.getLevel().getBlockState(abs).getValue(PylonBlock.RESTORED), "no items: not restored");
            language(p, "en_us");
            p.getInventory().add(new ItemStack(Empire.IMPERIAL_PLATING.get(), PylonBlock.PLATING));
            p.getInventory().add(new ItemStack(Items.PURPUR_BLOCK, PylonBlock.PURPUR));
            Coins.give(p, 2_000);
            bank.deposit(p.getUUID(), 2_000);
            h.getLevel().getBlockState(abs).useWithoutItem(h.getLevel(), p, hit);
            h.assertFalse(h.getLevel().getBlockState(abs).getValue(PylonBlock.RESTORED), "neither source pays 3,000: not restored");
            CoreTests.eq(h, PylonBlock.PLATING, p.getInventory().countItem(Empire.IMPERIAL_PLATING.get()), "the plating kept");
            CoreTests.eq(h, PylonBlock.PURPUR, p.getInventory().countItem(Items.PURPUR_BLOCK), "the purpur kept");
            CoreTests.eq(h, 2_000L, Coins.countInventory(p), "the carried coins kept");
            CoreTests.eq(h, 2_000L, bank.balance(p.getUUID()), "the bank kept");
            h.assertTrue(Bosses2Tests.received(p, "message.celestialascent.coins_short"), "the refusal names the shortfall");
            bank.deposit(p.getUUID(), 1_000);
            h.getLevel().getBlockState(abs).useWithoutItem(h.getLevel(), p, hit);
            h.assertTrue(h.getLevel().getBlockState(abs).getValue(PylonBlock.RESTORED), "3,000 in the bank: restored");
            CoreTests.eq(h, 0L, bank.balance(p.getUUID()), "the bank paid it");
            CoreTests.eq(h, 2_000L, Coins.countInventory(p), "the carried coins untouched");
            CoreTests.eq(h, 0, p.getInventory().countItem(Empire.IMPERIAL_PLATING.get()), "the plating taken");
            h.setBlock(rel, broken);
            p.setGameMode(GameType.CREATIVE);
            h.getLevel().getBlockState(abs).useWithoutItem(h.getLevel(), p, hit);
            h.assertTrue(h.getLevel().getBlockState(abs).getValue(PylonBlock.RESTORED), "a creative player without the items: restored");
            CoreTests.eq(h, 2_000L, Coins.countInventory(p), "and every carried coin kept");
            CoreTests.eq(h, 0L, bank.balance(p.getUUID()), "the bank as it was");
        } finally {
            bank.withdraw(p.getUUID(), bank.balance(p.getUUID()));
            for (ItemEntity e : h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(abs).inflate(4))) e.discard(); // the forge it gave
            CoreTests.removePlayers(h, p);
        }
        h.succeed();
    }

    /** Sets the language a test player's client reports (the server formats its messages in it). */
    private static void language(ServerPlayer p, String language) {
        ClientInformation c = p.clientInformation();
        p.updateOptions(new ClientInformation(language, c.viewDistance(), c.chatVisibility(), c.chatColors(), c.modelCustomisation(),
                c.mainHand(), c.textFilteringEnabled(), c.allowsListing()));
    }

    /** The arguments of the last system message with that key a test player was sent, or null (its connection keeps every packet). */
    private static Object[] sent(ServerPlayer p, String key) {
        Object[] args = null;
        if (!(p.connection.getConnection().channel() instanceof EmbeddedChannel channel)) return null;
        for (Object o : channel.outboundMessages()) {
            if (o instanceof ClientboundSystemChatPacket chat && chat.content().getContents() instanceof TranslatableContents t
                    && t.getKey().equals(key)) args = t.getArgs();
        }
        return args;
    }
}

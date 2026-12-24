package com.celestialascent.test;

import com.celestialascent.core.station.StationBlockEntity;
import com.celestialascent.core.station.StationMenu;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;

/**
 * The station tests' helpers: a station placed on the test floor, its menu opened for a player as the block's use opens
 * it, a button pressed as the server takes a client's press, the station's tick run by hand. Everything runs within the
 * test's one tick: the level ticks neither the station nor the player in between.
 */
final class StationTestKit {
    private StationTestKit() {}

    /** Places {@code block} (a station) at {@code rel} and returns its block entity. */
    static StationBlockEntity station(GameTestHelper h, Block block, BlockPos rel) {
        h.setBlock(rel, block);
        return (StationBlockEntity) h.getLevel().getBlockEntity(h.absolutePos(rel));
    }

    /** The server's menu of {@code be}, open for {@code p} (its containerMenu). */
    static StationMenu open(ServerPlayer p, StationBlockEntity be) {
        StationMenu menu = new StationMenu(0, p.getInventory(), be);
        p.containerMenu = menu;
        return menu;
    }

    /** A button press as the server takes it from a client ({@link #press}), its answer dropped. */
    static void click(ServerPlayer p, StationMenu menu, int buttonId) {
        press(p, menu, buttonId);
    }

    /**
     * A button press as the server takes it from a client (ServerGamePacketListenerImpl: the menu's clickMenuButton, then
     * its changes sent): whether the menu took it.
     */
    static boolean press(ServerPlayer p, StationMenu menu, int buttonId) {
        boolean took = menu.clickMenuButton(p, buttonId);
        menu.broadcastChanges();
        return took;
    }

    /** Runs the station's server tick {@code ticks} times, as the level would over that many ticks. */
    static void runTicks(GameTestHelper h, StationBlockEntity be, int ticks) {
        for (int i = 0; i < ticks; i++) StationBlockEntity.serverTick(h.getLevel(), be.getBlockPos(), be.getBlockState(), be);
    }
}

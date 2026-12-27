package com.celestialascent.test;

import com.celestialascent.core.station.StationBlockEntity;
import com.celestialascent.core.station.StationMenu;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerSynchronizer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;

import java.util.ArrayList;
import java.util.List;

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

    /**
     * Whether a test player was sent a line with that translation key on the action bar (a system message as an overlay),
     * where the station's refusals go (decision D.6), not in the chat (its connection keeps every packet).
     */
    static boolean onActionBar(ServerPlayer p, String key) {
        if (!(p.connection.getConnection().channel() instanceof EmbeddedChannel channel)) return false;
        for (Object o : channel.outboundMessages()) {
            if (o instanceof ClientboundSystemChatPacket chat && chat.overlay() && chat.content().getContents() instanceof TranslatableContents t
                    && t.getKey().equals(key)) return true;
        }
        return false;
    }

    /**
     * What {@code menu} sends its viewer's client for menu slot {@code slot} from now on, each change in order (a recording
     * synchronizer, as ServerPlayer's sends a slot packet): a test's menus have none of their own.
     */
    static List<ItemStack> watchSlot(StationMenu menu, int slot) {
        List<ItemStack> sent = new ArrayList<>();
        menu.setSynchronizer(new ContainerSynchronizer() {
            @Override
            public void sendInitialData(AbstractContainerMenu m, NonNullList<ItemStack> items, ItemStack carried, int[] data) {}

            @Override
            public void sendSlotChange(AbstractContainerMenu m, int i, ItemStack s) {
                if (i == slot) sent.add(s.copy());
            }

            @Override
            public void sendCarriedChange(AbstractContainerMenu m, ItemStack s) {}

            @Override
            public void sendDataChange(AbstractContainerMenu m, int id, int value) {}
        });
        return sent;
    }
}

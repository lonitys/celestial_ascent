package com.celestialascent.core.station;

import com.celestialascent.core.CAMenu;
import com.celestialascent.economy.Coins;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * A station's menu: the base slot, the material slots and the output, the player's inventory, and the tabs (decision
 * D.1): Evolve (the recipe's slots), Perks and Sockets (the piece's build, StationEdits). The tab is each menu's own, set
 * on both sides by a tab button: the screen switches its client menu and sends the id, the server's menu follows. Outside
 * Evolve the material and output slots are inactive (hidden), take no item, and a shift-click from the inventory goes
 * into the base slot alone. Every other button is checked and applied on the server ({@link StationEdits#click}). The
 * data: the station's progress, its length, its condition and why it waits (StationBlockEntity.data), then the viewer's
 * own bank balance in four short slots (CAMenu.longData), for the screen's costs.
 */
public class StationMenu extends CAMenu {
    public static final int DATA_PROGRESS = 0, DATA_MAX = 1, DATA_CONDITION = 2, DATA_WAIT = 3, DATA_BANK = 4, DATA_COUNT = 8;

    public final StationType type;
    @Nullable private final StationBlockEntity be;
    private final ContainerData data;
    private final int outputIndex;
    private int tab = StationButtons.TAB_EVOLVE;

    public static StationMenu client(int id, Inventory inv, RegistryFriendlyByteBuf buf) {
        StationType type = StationType.byId(buf.readUtf());
        return new StationMenu(id, inv, type, null, new SimpleContainer(type.size()), new SimpleContainerData(DATA_COUNT));
    }

    public StationMenu(int id, Inventory inv, StationBlockEntity be) {
        this(id, inv, be.type, be, be.items, viewerData(be.data, inv.player));
    }

    private StationMenu(int id, Inventory inv, StationType type, @Nullable StationBlockEntity be, Container c, ContainerData data) {
        super(Stations.MENU.get(), id);
        this.type = type;
        this.be = be;
        this.data = data;
        addSlot(new Slot(c, 0, type.base[0], type.base[1]));
        for (int i = 0; i < type.mats.length; i++) {
            addSlot(new Slot(c, i + 1, type.mats[i][0], type.mats[i][1]) {
                @Override
                public boolean mayPlace(ItemStack s) {
                    return tab == StationButtons.TAB_EVOLVE && super.mayPlace(s);
                }

                @Override
                public boolean isActive() {
                    return tab == StationButtons.TAB_EVOLVE;
                }
            });
        }
        outputIndex = slots.size();
        addSlot(new Slot(c, type.size() - 1, type.output[0], type.output[1]) {
            @Override
            public boolean mayPlace(ItemStack s) {
                return false;
            }

            @Override
            public boolean isActive() {
                return tab == StationButtons.TAB_EVOLVE;
            }
        });
        addPlayerInventory(inv, 8, 84);
        addDataSlots(data);
    }

    /** The server's data: the station's four values, then the viewer's bank balance (four 16-bit chunks). */
    private static ContainerData viewerData(ContainerData station, Player viewer) {
        ContainerData bank = CAMenu.longData(() -> Coins.bank(viewer));
        return new ContainerData() {
            @Override
            public int get(int i) {
                return i < DATA_BANK ? station.get(i) : bank.get(i - DATA_BANK);
            }

            @Override
            public void set(int i, int v) {}

            @Override
            public int getCount() {
                return DATA_COUNT;
            }
        };
    }

    public float progress() {
        int max = data.get(DATA_MAX);
        return max <= 0 ? 0 : data.get(DATA_PROGRESS) / (float) max;
    }

    public boolean conditionOk() {
        return data.get(DATA_CONDITION) == 1;
    }

    /** The tab this menu shows (StationButtons.TAB_*). */
    public int tab() {
        return tab;
    }

    /** Why the station's matched recipe waits (StationBlockEntity.WAIT_*), on both sides. */
    public int waitReason() {
        return data.get(DATA_WAIT);
    }

    /** The viewer's bank balance, on both sides. */
    public long bank() {
        return CAMenu.readLong(data, DATA_BANK);
    }

    /** The station's block entity: the server's menu only (the client's knows none). */
    public @Nullable StationBlockEntity blockEntity() {
        return be;
    }

    /**
     * A button (StationButtons): a tab switches this menu's tab on either side; any other is the server's, checked and
     * applied by StationEdits (a client's menu edits nothing). Vanilla calls this on the server for a client's
     * handleInventoryButtonClick and sends the menu's changes when it returns true.
     */
    @Override
    public boolean clickMenuButton(Player player, int id) {
        StationButtons.Button b = StationButtons.decode(id);
        if (b == null) return false;
        if (b.kind() == StationButtons.Kind.TAB) {
            tab = b.tab();
            return true;
        }
        if (!(player instanceof ServerPlayer sp) || be == null) return false;
        return StationEdits.click(sp, this, be, b);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem()) return ItemStack.EMPTY;
        ItemStack stack = slot.getItem();
        ItemStack copy = stack.copy();
        int stationSlots = outputIndex + 1;
        if (index < stationSlots) {
            if (!moveItemStackTo(stack, stationSlots, slots.size(), true)) return ItemStack.EMPTY;
        } else if (!moveItemStackTo(stack, 0, tab == StationButtons.TAB_EVOLVE ? outputIndex : 1, false)) {
            return ItemStack.EMPTY; // outside Evolve only the base slot takes a shift-clicked stack
        }
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();
        return copy;
    }

    @Override
    public boolean stillValid(Player player) {
        if (be == null) return true;
        return !be.isRemoved() && player.distanceToSqr(be.getBlockPos().getCenter()) <= 64;
    }
}

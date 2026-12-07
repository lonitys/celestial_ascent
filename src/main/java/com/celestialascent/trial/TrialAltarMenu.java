package com.celestialascent.trial;

import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.core.CAMenu;
import com.celestialascent.core.Travel;
import io.netty.handler.codec.DecoderException;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * The Trial Altar's menu (B2b decision G): no slots; its state comes as the menu's extra data ({@link Data}: no custom
 * payload, no protocol bump); Start is a vanilla menu button ({@link #button}) that the server checks again before it
 * starts the run. The server's menu keeps where its runs go: the trial dimension, the default grid and timings in the
 * game; GameTests build it with the test overworld, a far grid and the fast timings.
 */
public class TrialAltarMenu extends CAMenu {
    /** Button ids: rush.ordinal() x BUTTONS + tier (1 to 5). */
    public static final int BUTTONS = 8;

    /**
     * One rush as the player who opened the menu sees it: unlocked, what opens it (its condition), the tier cap, the first
     * wins per tier (bit n: tier n), a win's coins, the best times per tier (index tier - 1, fastest first, with names).
     * Costs and splitter rewards are Rush's pure functions of the rush and tier: the client computes them.
     */
    public record RushInfo(boolean unlocked, Component condition, int cap, int firstWins, long coins, List<List<TrialRecords.Entry>> best) {
        public RushInfo {
            best = List.copyOf(best);
        }
    }

    /**
     * The menu's state for the player who opened it (decision G): the switch, a run at this altar, every rush (by ordinal).
     * A snapshot taken when the menu opens: the screen shows it unchanged while it stays open, and the server checks
     * everything again at every Start ({@link TrialAltarMenu#clickMenuButton}), whatever the snapshot said.
     */
    public record Data(boolean enabled, boolean running, List<RushInfo> rushes) {
        /**
         * The most names one best time carries in the extra data (far more than the screen's line shows): {@link #write}
         * writes no more, {@link #read} refuses more.
         */
        public static final int MAX_NAMES = 256;

        public Data {
            rushes = List.copyOf(rushes);
        }

        public RushInfo rush(Rush r) {
            return rushes.get(r.ordinal());
        }

        /** What {@code p} sees at {@code altar} now. */
        public static Data of(ServerPlayer p, GlobalPos altar) {
            TrialRecords records = TrialRecords.get(p.server);
            List<RushInfo> rushes = new ArrayList<>();
            for (Rush r : Rush.values()) {
                List<List<TrialRecords.Entry>> best = new ArrayList<>();
                for (AscensionTier t : AscensionTier.values()) best.add(records.best(r, t));
                rushes.add(new RushInfo(r.unlocked(p), r.condition(), r.cap(p).number, TrialProgress.firstWins(p, r), r.coins(), best));
            }
            return new Data(TrialConfig.enabled(), TrialRuns.get(p.server).at(altar) != null, rushes);
        }

        /** The extra data (every list with its size first, so {@link #read} needs no count of its own; at most {@link #MAX_NAMES} names a time). */
        public void write(RegistryFriendlyByteBuf buf) {
            buf.writeBoolean(enabled);
            buf.writeBoolean(running);
            buf.writeVarInt(rushes.size());
            for (RushInfo i : rushes) {
                buf.writeBoolean(i.unlocked());
                ComponentSerialization.STREAM_CODEC.encode(buf, i.condition());
                buf.writeVarInt(i.cap());
                buf.writeVarInt(i.firstWins());
                buf.writeVarLong(i.coins());
                buf.writeVarInt(i.best().size());
                for (List<TrialRecords.Entry> list : i.best()) {
                    buf.writeVarInt(list.size());
                    for (TrialRecords.Entry e : list) {
                        buf.writeVarLong(e.ticks());
                        List<String> names = e.names().size() > MAX_NAMES ? e.names().subList(0, MAX_NAMES) : e.names();
                        buf.writeVarInt(names.size());
                        for (String n : names) buf.writeUtf(n);
                    }
                }
            }
        }

        /**
         * The extra data back (the client's menu). Every count is checked as it is read (Task 20 fix): every rush, every
         * tier per rush, at most {@link TrialRecords#KEEP} best times per tier and {@link #MAX_NAMES} names per time, none
         * negative; a corrupt buffer fails here with a {@link DecoderException}, not later on a missing index.
         */
        public static Data read(RegistryFriendlyByteBuf buf) {
            boolean enabled = buf.readBoolean(), running = buf.readBoolean();
            int count = count(buf, Rush.values().length, Rush.values().length, "rushes");
            List<RushInfo> rushes = new ArrayList<>();
            for (int r = 0; r < count; r++) {
                boolean unlocked = buf.readBoolean();
                Component condition = ComponentSerialization.STREAM_CODEC.decode(buf);
                int cap = buf.readVarInt(), firsts = buf.readVarInt();
                long coins = buf.readVarLong();
                int tiers = count(buf, AscensionTier.MAX, AscensionTier.MAX, "tiers");
                List<List<TrialRecords.Entry>> best = new ArrayList<>();
                for (int t = 0; t < tiers; t++) {
                    int n = count(buf, 0, TrialRecords.KEEP, "best times");
                    List<TrialRecords.Entry> list = new ArrayList<>();
                    for (int k = 0; k < n; k++) {
                        long ticks = buf.readVarLong();
                        int names = count(buf, 0, MAX_NAMES, "names");
                        List<String> who = new ArrayList<>();
                        for (int m = 0; m < names; m++) who.add(buf.readUtf());
                        list.add(new TrialRecords.Entry(ticks, who));
                    }
                    best.add(List.copyOf(list));
                }
                rushes.add(new RushInfo(unlocked, condition, cap, firsts, coins, best));
            }
            return new Data(enabled, running, rushes);
        }

        /** A count from the buffer, refused outside {@code min} to {@code max} (a corrupt buffer). */
        private static int count(RegistryFriendlyByteBuf buf, int min, int max, String what) {
            int n = buf.readVarInt();
            if (n < min || n > max) {
                throw new DecoderException("Trial altar menu data: " + n + " " + what + ", expected " + (min == max ? String.valueOf(min) : min + " to " + max));
            }
            return n;
        }
    }

    public final Data data;
    @Nullable
    private final GlobalPos altar;
    @Nullable
    private final ServerLevel arena;
    private final TrialArena.Grid grid;
    private final TrialTimings timings;

    /** The client's menu (IMenuTypeExtension): its state from the extra data; it knows no altar and starts nothing. */
    public static TrialAltarMenu client(int id, Inventory inv, RegistryFriendlyByteBuf buf) {
        return new TrialAltarMenu(id, Data.read(buf), null, null, TrialArena.Grid.DEFAULT, TrialTimings.DEFAULT);
    }

    /** The server's menu: its altar, and where its runs go (the arena's level, null without one, its grid and timings). */
    public TrialAltarMenu(int id, Data data, @Nullable GlobalPos altar, @Nullable ServerLevel arena, TrialArena.Grid grid, TrialTimings timings) {
        super(TrialItems.MENU.get(), id);
        this.data = data;
        this.altar = altar;
        this.arena = arena;
        this.grid = grid;
        this.timings = timings;
    }

    /** Opens the menu of the altar at {@code pos} (in {@code p}'s level) for {@code p}: the state as extra data, runs into the trial dimension. */
    public static void open(ServerPlayer p, BlockPos pos) {
        GlobalPos altar = GlobalPos.of(p.level().dimension(), pos);
        Data data = Data.of(p, altar);
        ServerLevel arena = p.server.getLevel(Travel.TRIAL);
        p.openMenu(new SimpleMenuProvider((id, inv, player) -> new TrialAltarMenu(id, data, altar, arena, TrialArena.Grid.DEFAULT, TrialTimings.DEFAULT),
                Component.translatable("container.celestialascent.trial_altar")), data::write);
    }

    /** The button of a rush and tier. */
    public static int button(Rush rush, AscensionTier tier) {
        return rush.ordinal() * BUTTONS + tier.number;
    }

    /** The server's altar (null on the client). */
    public @Nullable GlobalPos altar() {
        return altar;
    }

    /**
     * Start (decision G), from a client never trusted: the id must name a rush and a tier 1 to 5; the menu must still be
     * valid (beside a standing altar: a player who walked away is refused, {@code refuse.away}); then everything is checked
     * again (TrialStart.refusal: the switch, a dead or spectating starter, the dimension, a run at this altar, the starter
     * in a run, the unlock, the cap, the cost, a free slot). A refusal is a red line on the action bar and the menu stays
     * open. Else the menu closes and TrialStart.tryStart starts the run: closed before its teleport, as a close sent after
     * a change of level would also close the client's loading screen. Only an arena that cannot be placed (tryStart's own
     * refusal, shown the same way) still refuses then, with the menu closed.
     */
    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (!(player instanceof ServerPlayer sp) || altar == null || id < 0) return false;
        Rush rush = Rush.byIndex(id / BUTTONS);
        int tier = id % BUTTONS;
        if (rush == null || tier < 1 || tier > AscensionTier.MAX) return false;
        AscensionTier t = AscensionTier.of(tier);
        Component no = stillValid(sp) ? TrialStart.refusal(sp, altar, arena, rush, t) : Component.translatable("trial.celestialascent.refuse.away");
        if (no != null) {
            sp.displayClientMessage(no.copy().withStyle(ChatFormatting.RED), true);
            return false;
        }
        if (sp.containerMenu == this) sp.closeContainer();
        return TrialStart.tryStart(sp, altar, arena, rush, t, grid, timings) != null;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return ItemStack.EMPTY;
    }

    /**
     * Open while the player stays in the altar's level within the roster's radius of it (8 blocks, TrialStart) and the
     * altar stands; the client's menu (no altar) always.
     */
    @Override
    public boolean stillValid(Player player) {
        return altar == null || (player.level().dimension().equals(altar.dimension())
                && player.distanceToSqr(Vec3.atCenterOf(altar.pos())) <= TrialStart.ROSTER_RADIUS * TrialStart.ROSTER_RADIUS
                && player.level().getBlockState(altar.pos()).getBlock() instanceof TrialAltarBlock);
    }
}

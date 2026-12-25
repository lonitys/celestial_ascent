package com.celestialascent.core.station;

import com.celestialascent.abyss.Abyss;
import com.celestialascent.armor.SetId;
import com.celestialascent.boss.ascension.AscensionItems;
import com.celestialascent.economy.Coins;
import com.celestialascent.evolution.EvolutionCosts;
import com.celestialascent.evolution.Stages;
import com.celestialascent.evolution.perk.PerkOption;
import com.celestialascent.evolution.perk.Perks;
import com.celestialascent.evolution.socket.Sockets;
import com.celestialascent.trial.PendingItems;
import com.celestialascent.trial.TrialFlow;
import com.celestialascent.weapons.Weapons;
import com.mojang.logging.LogUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Containers;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.loading.FMLEnvironment;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * What a station's buttons change on the piece in its base slot (decisions B.1, B.2, D.5–D.7; answer Q9), checked again
 * on the server for every press: the menu still valid (the player beside a standing station), the tab the button belongs
 * to, a piece of evolving gear, the station, the stage, the cost. The Sockets tab's insert takes the splitter from the
 * carried stack; an upgrade into the next set of a piece with a build waits for a player's confirm (StationBlockEntity),
 * and its splitters go to that player at the finish ({@link #returnSplitters}). A refusal is a red line on the action bar
 * naming its reason ({@code message.celestialascent.station.<reason>}; a cost the player cannot pay:
 * Coins.shortfallMessage) and changes nothing. Every edit is made on the slot's own stack, then
 * {@code items.setChanged()} syncs it to every viewer and to the floating item; the clicking player pays. The station's
 * condition (the Sky Altar's night sky) gates its recipes and stage-ups only, never an edit.
 */
public final class StationEdits {
    private StationEdits() {}

    private static final Logger LOGGER = LogUtils.getLogger();

    /** Within this many blocks of the station, the player who confirmed an upgrade gets its splitters at once (answer Q8). */
    public static final double RETURN_RADIUS = 8;

    /**
     * Every reason a press is refused for ({@code message.celestialascent.station.<reason>}), in one list: the screen
     * echoes exactly these (StationLayout.echoed) and the coin shortfall, and a GameTest fits each into its box.
     */
    public static final Set<String> REFUSALS = Collections.unmodifiableSet(new LinkedHashSet<>(List.of("away", "wrong_tab", "no_piece",
            "no_next_stage", "pick_elsewhere", "wrong_station", "not_reached", "already_chosen", "not_chosen", "same_perk",
            "socket_closed", "socket_full", "not_a_splitter", "socket_empty", "socket_moved", "nothing_to_confirm",
            "already_confirmed")));

    /**
     * Whether perks and sockets of {@code piece} may be changed at a station of type {@code here} (decision D.5): at the
     * station of the piece's own set (Weapons.station) and at the Ascension Altar. The station's condition does not count.
     */
    public static boolean mayEdit(StationType here, ItemStack piece) {
        SetId set = Stages.setOf(piece);
        return set != null && Stages.evolves(piece) && (here == Weapons.station(set) || here == Abyss.ASCENSION);
    }

    /** The station of the piece's own set, where (besides the Ascension Altar) its perks and sockets are changed; null for other items. */
    public static @Nullable StationType home(ItemStack piece) {
        SetId set = Stages.setOf(piece);
        return set == null ? null : Weapons.station(set);
    }

    /** Whether a station of type {@code here} takes the pick of the piece's next stage: it is the station that does that stage-up (decision D.5). */
    public static boolean picksHere(StationType here, ItemStack piece) {
        if (Perks.nextStage(piece) < Perks.FIRST_STAGE) return false;
        EvolutionCosts.Step step = EvolutionCosts.step(piece);
        return step != null && step.station() == here;
    }

    /** A press of a button other than a tab, on the server: checked, then applied; false (and a line on the action bar) when refused. */
    public static boolean click(ServerPlayer p, StationMenu menu, StationBlockEntity be, StationButtons.Button b) {
        Component no = refusalOrEdit(p, menu, be, b);
        if (no != null) {
            p.displayClientMessage(no, true);
            return false;
        }
        be.items.setChanged();
        return true;
    }

    /** The refusal of a press, or null once its edit is made. */
    private static @Nullable Component refusalOrEdit(ServerPlayer p, StationMenu menu, StationBlockEntity be, StationButtons.Button b) {
        // Vanilla drops a press on a menu that is no longer valid before clickMenuButton: this one is the second line of
        // defence (and the tests', which press the menu directly).
        if (!menu.stillValid(p)) return refuse("away");
        if (b.needsTab() != menu.tab()) return refuse("wrong_tab");
        ItemStack piece = be.items.getItem(0);
        if (!Stages.evolves(piece)) return refuse("no_piece");
        return switch (b.kind()) {
            case PICK -> pick(be, piece, b.option());
            case CHOOSE -> choose(be, piece, b.stage(), b.option());
            case RECHOOSE -> rechoose(p, be, piece, b.stage(), b.option());
            case INSERT -> insert(menu, be, piece, b.frame());
            case REMOVE -> remove(p, be, piece, b);
            case CONFIRM_UPGRADE -> confirm(p, be);
            case TAB -> refuse("wrong_tab");
        };
    }

    /** The Evolve tab's pick of the next stage's perk (decision B.1): stored at once as that stage's choice; free, changeable. */
    private static @Nullable Component pick(StationBlockEntity be, ItemStack piece, PerkOption option) {
        int next = Perks.nextStage(piece);
        if (next < Perks.FIRST_STAGE) return refuse("no_next_stage");
        if (!picksHere(be.type, piece)) {
            EvolutionCosts.Step step = EvolutionCosts.step(piece);
            return step == null ? refuse("no_next_stage") : refuse("pick_elsewhere", stationName(step.station()));
        }
        Perks.set(piece, next, option);
        return null;
    }

    /** The free choice of a reached stage without one (decision B.2). */
    private static @Nullable Component choose(StationBlockEntity be, ItemStack piece, int stage, PerkOption option) {
        if (!mayEdit(be.type, piece)) return wrongStation(piece);
        if (!Perks.reached(piece, stage)) return refuse("not_reached");
        if (Perks.choice(piece, stage) != PerkOption.NONE) return refuse("already_chosen");
        Perks.set(piece, stage, option);
        return null;
    }

    /** Replacing a reached stage's choice by the other option, for that stage's coins (spec §3.1; decision I.2). */
    private static @Nullable Component rechoose(ServerPlayer p, StationBlockEntity be, ItemStack piece, int stage, PerkOption option) {
        if (!mayEdit(be.type, piece)) return wrongStation(piece);
        if (!Perks.reached(piece, stage)) return refuse("not_reached");
        PerkOption now = Perks.choice(piece, stage);
        if (now == PerkOption.NONE) return refuse("not_chosen");
        if (now == option) return refuse("same_perk");
        long cost = Perks.rechooseCost(stage);
        if (!Coins.canPay(p, cost) || !Coins.charge(p, cost)) return Coins.shortfallMessage(p, cost);
        Perks.set(piece, stage, option);
        return null;
    }

    /**
     * A splitter into an open, empty socket frame (decision D.4): one taken from the stack the player carries (the menu's
     * carried stack, the server's own), of a known boss; free.
     */
    private static @Nullable Component insert(StationMenu menu, StationBlockEntity be, ItemStack piece, int frame) {
        if (!mayEdit(be.type, piece)) return wrongStation(piece);
        if (frame >= Sockets.open(piece)) return refuse("socket_closed");
        if (frame < Sockets.of(piece).size()) return refuse("socket_full");
        ItemStack carried = menu.getCarried();
        ResourceLocation boss = Sockets.bossOf(carried);
        if (boss == null) return refuse("not_a_splitter");
        if (!Sockets.insert(piece, boss)) return refuse("socket_closed");
        carried.shrink(1);
        if (carried.isEmpty()) menu.setCarried(ItemStack.EMPTY);
        return null;
    }

    /**
     * A socket's splitter out, intact, for Sockets.REMOVE_COST (spec §4.1): into the inventory, or at the player's feet.
     * The press names its frame, the boss the screen showed there (StationButtons.bossIndex) and how many sockets the
     * screen saw filled: a removal moves the later sockets up, so a second press sent before the first one's answer
     * reached the screen is refused unless the piece still has exactly that many filled and that frame still holds that
     * boss (a double click removes one splitter and charges once, also with one boss in every socket).
     */
    private static @Nullable Component remove(ServerPlayer p, StationBlockEntity be, ItemStack piece, StationButtons.Button b) {
        if (!mayEdit(be.type, piece)) return wrongStation(piece);
        List<ResourceLocation> now = Sockets.of(piece);
        int frame = b.frame();
        if (frame >= now.size()) return refuse("socket_empty");
        ResourceLocation out = now.get(frame);
        if (now.size() != b.filled() || frame >= b.filled() || StationButtons.bossIndex(out) != b.boss()) return refuse("socket_moved");
        // Every refusal comes before the charge: once paid, the frame (checked filled above) gives its splitter.
        if (!Coins.canPay(p, Sockets.REMOVE_COST) || !Coins.charge(p, Sockets.REMOVE_COST)) return Coins.shortfallMessage(p, Sockets.REMOVE_COST);
        Sockets.remove(piece, frame);
        ItemStack back = AscensionItems.splitter(out, 1);
        p.getInventory().add(back);
        if (!back.isEmpty()) p.drop(back, false);
        return null;
    }

    /**
     * The confirm of an upgrade into the next set that waits for one (decision B.3): its splitters will go to {@code p}. A
     * confirm another player made stands while the base stays as it was (theirs are the splitters); the same player's
     * second confirm changes nothing.
     */
    private static @Nullable Component confirm(ServerPlayer p, StationBlockEntity be) {
        if (!be.upgradeNeedsConfirm()) return refuse("nothing_to_confirm");
        UUID by = be.confirmer();
        if (by != null && !by.equals(p.getUUID())) return refuse("already_confirmed");
        return be.confirm(p) ? null : refuse("away");
    }

    /**
     * Whether an upgrade into the next set would lose something of the piece: a socketed splitter or a reached stage's perk
     * (a pending pick is free to make again); such an upgrade waits for a confirm (decision B.3).
     */
    public static boolean carriesBuild(ItemStack piece) {
        return Sockets.has(piece) || !Perks.reachedPerks(piece).isEmpty();
    }

    /**
     * Hands a finished upgrade's splitters to the player who confirmed it (answer Q8): one online, alive, in the station's
     * level and within {@link #RETURN_RADIUS} blocks gets them in the inventory, the rest at the feet, with a line saying
     * so; any other player is owed them (PendingItems: delivered at the next login, respawn or return), and one online gets
     * them at once where TrialFlow.deliverOwed can hand them over (not in an arena, not dead); without a player they drop
     * at the station.
     */
    public static void returnSplitters(ServerLevel level, BlockPos station, @Nullable UUID player, List<ItemStack> splitters) {
        hand(level, station, player, copies(splitters));
    }

    /** The splitters to hand over: copies of the non-empty ones, in a list {@link #hand} takes each from once it is handed over. */
    private static List<ItemStack> copies(List<ItemStack> splitters) {
        return splitters.stream().filter(s -> !s.isEmpty()).map(ItemStack::copy).collect(Collectors.toCollection(ArrayList::new));
    }

    /**
     * {@link #returnSplitters}'s work on {@code left}: each stack leaves the list once it is handed over (in the inventory
     * or dropped; owed ones once PendingItems holds them), so what an exception leaves in it is what was not handed over.
     */
    private static void hand(ServerLevel level, BlockPos station, @Nullable UUID player, List<ItemStack> left) {
        if (left.isEmpty()) return;
        ServerPlayer p = player == null ? null : level.getServer().getPlayerList().getPlayer(player);
        if (p != null && !p.isDeadOrDying() && p.level() == level && p.distanceToSqr(Vec3.atCenterOf(station)) <= RETURN_RADIUS * RETURN_RADIUS) {
            while (!left.isEmpty()) {
                ItemStack s = left.getFirst();
                p.getInventory().add(s);
                if (!s.isEmpty()) p.drop(s, false);
                left.removeFirst();
            }
            p.sendSystemMessage(Component.translatable("message.celestialascent.station.splitters_back").withStyle(ChatFormatting.GOLD));
            return;
        }
        if (player != null) {
            PendingItems.get(level.getServer()).add(player, left);
            left.clear();
            if (p != null) TrialFlow.deliverOwed(p);
            return;
        }
        while (!left.isEmpty()) {
            Containers.dropItemStack(level, station.getX() + 0.5, station.getY() + 1, station.getZ() + 0.5, left.getFirst());
            left.removeFirst();
        }
    }

    /**
     * {@link #returnSplitters} from the station's tick, after the base is used up: an exception (another mod's listener on
     * the drop at the player's feet, or on the delivery of what is owed) is logged, as TrialFlow's deliverSafely does, so
     * it never crashes the server with a ticking block entity. The log names the splitters not yet handed over (each
     * boss and count), so an admin can give them back.
     */
    static void returnSafely(ServerLevel level, BlockPos station, @Nullable UUID player, List<ItemStack> splitters) {
        List<ItemStack> left = copies(splitters);
        try {
            hand(level, station, player, left);
        } catch (RuntimeException e) {
            LOGGER.error("Station at {}: returning a finished upgrade's splitters to {} failed; not handed over: {}", station, player,
                    described(left), e);
        }
    }

    /** Each stack as its splitter's boss and count ("celestialascent:tide_titan x1"), any other as ItemStack.toString. */
    private static String described(List<ItemStack> stacks) {
        return stacks.stream().map(s -> {
            ResourceLocation boss = s.is(AscensionItems.SPLITTER.get()) ? AscensionItems.bossOf(s) : null;
            return boss == null ? s.toString() : boss + " x" + s.getCount();
        }).collect(Collectors.joining(", ", "[", "]"));
    }

    /** The refusal of an edit at a station of another set, naming the piece's own. */
    static Component wrongStation(ItemStack piece) {
        StationType home = home(piece);
        return refuse("wrong_station", home == null ? Component.literal("?") : stationName(home));
    }

    /** A station's name, as its menu's title. */
    static Component stationName(StationType type) {
        return Component.translatable("container.celestialascent." + type.id);
    }

    /** A refusal's red line; its reason one of {@link #REFUSALS} (a new one is added there: development throws for any other). */
    static Component refuse(String reason, Object... args) {
        if (!FMLEnvironment.production && !REFUSALS.contains(reason)) throw new IllegalArgumentException("not one of StationEdits.REFUSALS: " + reason);
        return Component.translatable(StationLayout.REFUSAL_PREFIX + reason, args).withStyle(ChatFormatting.RED);
    }
}

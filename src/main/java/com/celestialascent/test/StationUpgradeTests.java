package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.abyss.Abyss;
import com.celestialascent.armor.SetId;
import com.celestialascent.boss.ascension.AscensionItems;
import com.celestialascent.core.station.StationBlockEntity;
import com.celestialascent.core.station.StationButtons;
import com.celestialascent.core.station.StationEdits;
import com.celestialascent.core.station.StationMenu;
import com.celestialascent.core.station.StationType;
import com.celestialascent.economy.Bank;
import com.celestialascent.economy.Coins;
import com.celestialascent.empire.Empire;
import com.celestialascent.evolution.Stages;
import com.celestialascent.evolution.perk.PerkOption;
import com.celestialascent.evolution.perk.Perks;
import com.celestialascent.evolution.socket.Sockets;
import com.celestialascent.stars.Stars;
import com.celestialascent.titans.Element;
import com.celestialascent.titans.Titans;
import com.celestialascent.trial.PendingItems;
import com.celestialascent.weapons.WeaponKind;
import com.celestialascent.weapons.Weapons;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.UUID;

/**
 * The station's sockets and the upgrade into the next set (spec §4.1, §4.4, §5.1; decisions B.3, D.4, D.5; answers Q8,
 * Q9; P10): a splitter in from the carried stack, one out for an Ender Aster, the upgrade waiting for a confirm that holds
 * only for the base as confirmed, the splitters back to the confirmer wherever that player is, and the wrong station
 * refusing every button.
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class StationUpgradeTests {
    private StationUpgradeTests() {}

    static final String UPGRADE = "c2_station_upgrade";
    /** Two players at one station (a second player's confirm): a batch of its own. */
    static final String CONFIRM = "c2_station_upgrade_confirm";

    /**
     * Decision D.4: in the Sockets tab, a press on an open, empty frame takes one splitter of a known boss from the stack
     * the player carries into that socket, for free; a second copy of one boss goes in too. A filled frame, a frame the
     * stage has not opened (stage IV: two), a splitter of no boss, any other item and the Perks tab are refused, and the
     * carried stack keeps every splitter then.
     */
    @GameTest(template = CoreTests.FLOOR, batch = UPGRADE)
    public static void aSplitterGoesFromTheCarriedStackIntoAFreeSocket(GameTestHelper h) {
        StationBlockEntity be = StationTestKit.station(h, Empire.IMPERIAL_FORGE.get(), new BlockPos(2, 1, 2));
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 2.5));
        try {
            p.getInventory().clearContent();
            be.items.setItem(0, BuildTestKit.at(Empire.CHESTPLATE.get(), 4));
            StationMenu menu = StationTestKit.open(p, be);
            StationTestKit.click(p, menu, StationButtons.tab(StationButtons.TAB_SOCKETS));
            menu.setCarried(StageFiveTests.splitters("frost_titan", 3));
            h.assertTrue(StationTestKit.press(p, menu, StationButtons.insert(0)), "a Frost Titan splitter into the first socket");
            ItemStack base = be.items.getItem(0);
            CoreTests.eq(h, List.of(BuildTestKit.boss("frost_titan")), Sockets.of(base), "socketed");
            CoreTests.eq(h, 2, menu.getCarried().getCount(), "one taken from the carried stack");
            h.assertFalse(StationTestKit.press(p, menu, StationButtons.insert(0)), "a filled socket");
            h.assertTrue(StationTestKit.onActionBar(p, "message.celestialascent.station.socket_full"), "refused: remove it first");
            h.assertFalse(StationTestKit.press(p, menu, StationButtons.insert(2)), "stage IV opens two sockets: no third");
            h.assertTrue(StationTestKit.onActionBar(p, "message.celestialascent.station.socket_closed"), "refused: not open yet");
            CoreTests.eq(h, 2, menu.getCarried().getCount(), "the refusals took nothing");
            menu.setCarried(new ItemStack(AscensionItems.SPLITTER.get(), 4));
            h.assertFalse(StationTestKit.press(p, menu, StationButtons.insert(1)), "a splitter of no boss");
            h.assertTrue(StationTestKit.onActionBar(p, "message.celestialascent.station.not_a_splitter"), "refused: no boss's splitter");
            CoreTests.eq(h, 4, menu.getCarried().getCount(), "kept");
            menu.setCarried(new ItemStack(Items.DIAMOND));
            h.assertFalse(StationTestKit.press(p, menu, StationButtons.insert(1)), "a diamond goes into no socket");
            menu.setCarried(StageFiveTests.splitters("frost_titan", 1));
            h.assertTrue(StationTestKit.press(p, menu, StationButtons.insert(1)), "a second Frost Titan splitter: two copies of one boss on a piece");
            h.assertTrue(menu.getCarried().isEmpty(), "the last one taken");
            CoreTests.eq(h, 2, Sockets.of(base).size(), "both sockets filled");
            h.assertFalse(Bosses2Tests.received(p, "message.celestialascent.coins_short"), "inserting is free");
            be.items.setItem(0, BuildTestKit.at(Empire.CHESTPLATE.get(), 5));
            StationTestKit.click(p, menu, StationButtons.tab(StationButtons.TAB_PERKS));
            menu.setCarried(StageFiveTests.splitters("void_sovereign", 1));
            h.assertFalse(StationTestKit.press(p, menu, StationButtons.insert(0)), "from the Perks tab: refused");
            h.assertTrue(menu.getCarried().getCount() == 1 && !Sockets.has(be.items.getItem(0)), "nothing moved");
        } finally {
            be.items.clearContent();
            CoreTests.removePlayers(h, p);
        }
        h.succeed();
    }

    /**
     * Spec §4.1, decision D.4: Remove takes a socket's splitter out for 10,000 coins (an Ender Aster) and gives it back
     * intact: into the inventory, or at the player's feet when it is full (the bank paying, nothing carried). The same
     * press sent twice (a double click, the second before the screen saw the first one's answer) removes one splitter and
     * charges once, with one boss stacked in every socket as with three bosses: the later sockets moved up and one fewer
     * is filled, so the press no longer names the piece as it is. A press whose frame holds another boss than it names (the
     * same count filled) is refused too. An empty frame and a player who cannot pay are refused (the splitter stays); a
     * creative player removes for free; the last removal takes the component away. A socket holding a boss off the ladder
     * (a removed boss) has its Remove too: its id decodes to the stride's last place, the press takes it out for an Ender
     * Aster, and the splitter it gives back carries that boss's id.
     */
    @GameTest(template = CoreTests.FLOOR, batch = UPGRADE)
    public static void removingASplitterCostsAnEnderAster(GameTestHelper h) {
        StationBlockEntity be = StationTestKit.station(h, Empire.IMPERIAL_FORGE.get(), new BlockPos(2, 1, 2));
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 2.5));
        Bank bank = Bank.get(p.server);
        ResourceLocation frost = BuildTestKit.boss("frost_titan"), sentinel = BuildTestKit.boss("sentinel_construct");
        try {
            p.getInventory().clearContent();
            be.items.setItem(0, BuildTestKit.sockets(BuildTestKit.at(Empire.CHESTPLATE.get(), 5), "frost_titan", "frost_titan", "frost_titan"));
            ItemStack base = be.items.getItem(0);
            Coins.give(p, 30_000);
            StationMenu menu = StationTestKit.open(p, be);
            StationTestKit.click(p, menu, StationButtons.tab(StationButtons.TAB_SOCKETS));
            int frostOut = StationButtons.remove(0, frost, Sockets.of(base).size());
            h.assertTrue(StationTestKit.press(p, menu, frostOut), "one of three Frost Titan splitters out");
            CoreTests.eq(h, List.of(frost, frost), Sockets.of(base), "two left, moved up");
            CoreTests.eq(h, 20_000L, Coins.countInventory(p), "an Ender Aster paid");
            CoreTests.eq(h, 1, count(p, "frost_titan"), "the splitter in the inventory");
            boolean again = StationTestKit.press(p, menu, frostOut);
            CoreTests.eq(h, 20_000L, Coins.countInventory(p), "the same press twice, one boss in every socket: charged once");
            h.assertFalse(again, "the stale second press refused: two sockets filled now, not three");
            h.assertTrue(StationTestKit.onActionBar(p, "message.celestialascent.station.socket_moved"), "as a socket whose splitter moved");
            CoreTests.eq(h, List.of(frost, frost), Sockets.of(base), "both others stay");
            CoreTests.eq(h, 1, count(p, "frost_titan"), "one splitter out");

            be.items.setItem(0, BuildTestKit.sockets(BuildTestKit.at(Empire.CHESTPLATE.get(), 5), "frost_titan", "void_sovereign", "sentinel_construct"));
            base = be.items.getItem(0);
            int voidOut = StationButtons.remove(1, BuildTestKit.boss("void_sovereign"), Sockets.of(base).size());
            h.assertTrue(StationTestKit.press(p, menu, voidOut), "the Void Sovereign splitter out");
            CoreTests.eq(h, List.of(frost, sentinel), Sockets.of(base), "the others move up");
            CoreTests.eq(h, 10_000L, Coins.countInventory(p), "another Ender Aster paid");
            CoreTests.eq(h, 1, count(p, "void_sovereign"), "the splitter in the inventory");
            h.assertFalse(StationTestKit.press(p, menu, voidOut), "a stale second press of the same Remove: refused");
            CoreTests.eq(h, List.of(frost, sentinel), Sockets.of(base), "the Sentinel Construct's stays");
            CoreTests.eq(h, 10_000L, Coins.countInventory(p), "charged once");
            h.assertFalse(StationTestKit.press(p, menu, StationButtons.remove(1, BuildTestKit.boss("void_sovereign"), 2)),
                    "two filled as the press says, but its frame holds another boss: refused");
            CoreTests.eq(h, 10_000L, Coins.countInventory(p), "nothing paid for it");
            CoreTests.eq(h, List.of(frost, sentinel), Sockets.of(base), "nothing taken");

            p.getInventory().clearContent();
            for (int i = 0; i < 36; i++) p.getInventory().setItem(i, new ItemStack(Items.DIRT, 64));
            bank.deposit(p.getUUID(), Sockets.REMOVE_COST);
            h.assertTrue(StationTestKit.press(p, menu, StationButtons.remove(0, frost, 2)), "a full inventory: the bank pays");
            CoreTests.eq(h, 0L, bank.balance(p.getUUID()), "from the bank");
            h.assertFalse(h.getLevel().getEntitiesOfClass(ItemEntity.class, p.getBoundingBox().inflate(3),
                    e -> frost.equals(Sockets.bossOf(e.getItem()))).isEmpty(), "the splitter at the player's feet");
            CoreTests.eq(h, List.of(sentinel), Sockets.of(base), "one left");

            p.getInventory().clearContent();
            h.assertFalse(StationTestKit.press(p, menu, StationButtons.remove(1, sentinel, 2)), "an empty frame");
            h.assertTrue(StationTestKit.onActionBar(p, "message.celestialascent.station.socket_empty"), "refused: nothing in it");
            h.assertFalse(StationTestKit.press(p, menu, StationButtons.remove(0, sentinel, 1)), "no coins, no bank");
            h.assertTrue(StationTestKit.onActionBar(p, "message.celestialascent.coins_short"), "refused with the shortfall");
            CoreTests.eq(h, 1, Sockets.of(base).size(), "the splitter stays");
            p.setGameMode(GameType.CREATIVE);
            h.assertTrue(StationTestKit.press(p, menu, StationButtons.remove(0, sentinel, 1)), "a creative player removes for free");
            h.assertFalse(Sockets.has(base), "the last one out: no component left");
            CoreTests.eq(h, 1, count(p, "sentinel_construct"), "the splitter back");

            p.setGameMode(GameType.SURVIVAL);
            p.getInventory().clearContent();
            Coins.give(p, Sockets.REMOVE_COST);
            ResourceLocation gone = ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "removed_boss");
            be.items.setItem(0, BuildTestKit.sockets(BuildTestKit.at(Empire.CHESTPLATE.get(), 5), "removed_boss"));
            base = be.items.getItem(0);
            int goneOut = StationButtons.remove(0, gone, Sockets.of(base).size());
            CoreTests.eq(h, new StationButtons.Button(StationButtons.Kind.REMOVE, -1, 0, PerkOption.NONE, 0, StationButtons.REMOVE_STRIDE - 1, 1),
                    StationButtons.decode(goneOut), "an off-ladder boss's Remove decodes to the stride's last place");
            h.assertTrue(StationTestKit.press(p, menu, goneOut), "a removed boss's splitter out");
            h.assertFalse(Sockets.has(base), "its socket emptied");
            CoreTests.eq(h, 0L, Coins.countInventory(p), "for an Ender Aster");
            int back = 0;
            for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
                ItemStack s = p.getInventory().getItem(i);
                if (s.is(AscensionItems.SPLITTER.get()) && gone.equals(AscensionItems.bossOf(s))) back += s.getCount();
            }
            CoreTests.eq(h, 1, back, "the splitter back carries the removed boss's id");
        } finally {
            bank.withdraw(p.getUUID(), bank.balance(p.getUUID()));
            for (ItemEntity e : h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(h.absolutePos(new BlockPos(0, 0, 0))).expandTowards(16, 8, 16))) e.discard();
            be.items.clearContent();
            CoreTests.removePlayers(h, p);
        }
        h.succeed();
    }

    /**
     * Decision B.3 and P10 on a real ticked station: a Frost Titan helmet at stage III with two perks and a Frost Titan
     * splitter, with the Imperial helmet's materials, in the Imperial Forge. The upgrade waits (WAIT_CONFIRM, no progress)
     * and nothing leaves the piece. The confirm comes from the Evolve tab only; once confirmed it runs; a second player's
     * confirm is refused while the first one's stands; a change of the base clears it (the upgrade waits again); a reload
     * forgets it (kept in memory only). Confirmed again, the upgrade finishes: an Imperial helmet at stage I without perks
     * or sockets, and the splitter back with the player who confirmed, beside the station, with a line saying so. Two
     * viewers of one station on different tabs (p on Evolve, q on Perks) each keep their own tab and slots, and an edit by
     * one reaches the other's client: q's free choice in p's base slot, p's pick in q's.
     *
     * <p>First, both halves of the gate, each for one tick: the same helmet without a build upgrades at once, as before C2
     * (WAIT_NONE, progress 1), and one socket alone, no perk, already makes it wait (an old stage III piece's splitter is
     * what the confirm keeps). The block entity's own confirm refuses a player beyond the menu's reach and a base whose
     * upgrade needs none.
     */
    @GameTest(template = CoreTests.FLOOR, batch = CONFIRM)
    public static void anUpgradeWaitsForItsConfirmAndReturnsTheSplitters(GameTestHelper h) {
        StationBlockEntity be = StationTestKit.station(h, Empire.IMPERIAL_FORGE.get(), new BlockPos(2, 1, 2));
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 2.5));
        ServerPlayer q = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 4.5));
        ServerPlayer far = Bosses2Tests.survivalPlayer(h, new Vec3(14.5, 2, 14.5));
        try {
            p.getInventory().clearContent();
            q.getInventory().clearContent();
            be.items.setItem(0, StageFiveTests.titanAt(Titans.HELMET.get(), Element.FROST, 3, 0));
            be.items.setItem(1, new ItemStack(Empire.IMPERIAL_PLATING.get(), 4));
            be.items.setItem(2, new ItemStack(Empire.ENDER_GEAR.get(), 2));
            StationTestKit.runTicks(h, be, 1);
            CoreTests.eq(h, StationBlockEntity.WAIT_NONE, be.waitReason(), "a stage III helmet without a build: no confirm");
            CoreTests.eq(h, 1, be.data.get(StationMenu.DATA_PROGRESS), "it runs at once, as before");
            h.assertFalse(be.confirm(p), "the block entity's confirm: refused, nothing waits for one");
            be.items.setItem(0, BuildTestKit.sockets(StageFiveTests.titanAt(Titans.HELMET.get(), Element.FROST, 3, 0), "frost_titan"));
            StationTestKit.runTicks(h, be, 1);
            CoreTests.eq(h, StationBlockEntity.WAIT_CONFIRM, be.waitReason(), "one socket alone, no perk: it waits for a confirm");
            CoreTests.eq(h, 0, be.data.get(StationMenu.DATA_PROGRESS), "with no progress");
            h.assertTrue(!be.inReach(far) && !be.confirm(far), "beyond the menu's reach: the block entity's confirm refuses");
            h.assertTrue(be.confirmer() == null, "no confirmer");
            ItemStack titan = BuildTestKit.sockets(BuildTestKit.perks(StageFiveTests.titanAt(Titans.HELMET.get(), Element.FROST, 3, 0),
                    PerkOption.A, PerkOption.B), "frost_titan");
            be.items.setItem(0, titan);
            be.items.setItem(1, new ItemStack(Empire.IMPERIAL_PLATING.get(), 4));
            be.items.setItem(2, new ItemStack(Empire.ENDER_GEAR.get(), 2));
            StationTestKit.runTicks(h, be, Empire.FORGE.processTicks + 10);
            h.assertTrue(be.items.getItem(be.outputSlot()).isEmpty(), "no upgrade without a confirm");
            CoreTests.eq(h, StationBlockEntity.WAIT_CONFIRM, be.waitReason(), "waiting for one");
            CoreTests.eq(h, 0, be.data.get(StationMenu.DATA_PROGRESS), "with no progress");
            ItemStack base = be.items.getItem(0);
            h.assertTrue(Sockets.of(base).size() == 1 && Perks.reachedPerks(base).size() == 2, "nothing has left the piece");
            StationMenu menu = StationTestKit.open(p, be);
            StationTestKit.click(p, menu, StationButtons.tab(StationButtons.TAB_PERKS));
            h.assertFalse(StationTestKit.press(p, menu, StationButtons.CONFIRM_UPGRADE), "a confirm from the Perks tab: refused");
            StationTestKit.click(p, menu, StationButtons.tab(StationButtons.TAB_EVOLVE));
            h.assertTrue(StationTestKit.press(p, menu, StationButtons.CONFIRM_UPGRADE), "p confirms");
            StationTestKit.runTicks(h, be, 1);
            CoreTests.eq(h, StationBlockEntity.WAIT_CONFIRMED, be.waitReason(), "confirmed");
            CoreTests.eq(h, 1, be.data.get(StationMenu.DATA_PROGRESS), "it runs");
            StationMenu other = StationTestKit.open(q, be);
            h.assertFalse(StationTestKit.press(q, other, StationButtons.CONFIRM_UPGRADE), "a second player's confirm");
            h.assertTrue(StationTestKit.onActionBar(q, "message.celestialascent.station.already_confirmed"), "refused: p's stands");
            CoreTests.eq(h, p.getUUID(), be.confirmer(), "the splitters stay p's");

            base.set(DataComponents.CUSTOM_NAME, Component.literal("Renamed"));
            StationTestKit.runTicks(h, be, 1);
            CoreTests.eq(h, StationBlockEntity.WAIT_CONFIRM, be.waitReason(), "a change of the base clears the confirm");
            h.assertTrue(be.confirmer() == null && be.data.get(StationMenu.DATA_PROGRESS) == 0, "no confirmer, no progress");

            h.assertTrue(StationTestKit.press(p, menu, StationButtons.CONFIRM_UPGRADE), "confirmed again");
            StationTestKit.runTicks(h, be, 1);
            var lookup = h.getLevel().registryAccess();
            CompoundTag tag = be.saveWithoutMetadata(lookup);
            StationBlockEntity reloaded = new StationBlockEntity(be.getBlockPos(), be.getBlockState());
            reloaded.loadWithComponents(tag, lookup);
            StationBlockEntity.serverTick(h.getLevel(), be.getBlockPos(), be.getBlockState(), reloaded);
            CoreTests.eq(h, StationBlockEntity.WAIT_CONFIRM, reloaded.waitReason(), "a reload forgets the confirm: the upgrade waits for a new one");
            h.assertTrue(Sockets.has(reloaded.items.getItem(0)), "the reloaded base still holds its splitter");

            StationTestKit.runTicks(h, be, Empire.FORGE.processTicks);
            ItemStack out = be.items.getItem(be.outputSlot());
            h.assertTrue(out.is(Empire.HELMET.get()) && Stages.stage(out) == 1 && !Perks.has(out) && !Sockets.has(out),
                    "an Imperial helmet at stage I, without perks or sockets: " + out.getComponentsPatch());
            h.assertTrue(be.items.getItem(0).isEmpty(), "the base used up");
            CoreTests.eq(h, 1, count(p, "frost_titan"), "the Frost Titan splitter back with p");
            h.assertTrue(Bosses2Tests.received(p, "message.celestialascent.station.splitters_back"), "with a line saying so");
            CoreTests.eq(h, 0, count(q, "frost_titan"), "none for q");
            h.assertTrue(be.waitReason() == StationBlockEntity.WAIT_NONE && be.confirmer() == null, "the confirm spent");

            be.items.clearContent();
            be.items.setItem(0, BuildTestKit.at(Empire.HELMET.get(), 3));
            StationTestKit.click(q, other, StationButtons.tab(StationButtons.TAB_PERKS));
            h.assertTrue(menu.tab() == StationButtons.TAB_EVOLVE && other.tab() == StationButtons.TAB_PERKS, "two viewers, two tabs: p on Evolve, q on Perks");
            h.assertTrue(menu.getSlot(1).isActive() && !other.getSlot(1).isActive(), "each menu's slots by its own tab");
            List<ItemStack> toP = StationTestKit.watchSlot(menu, 0), toQ = StationTestKit.watchSlot(other, 0);
            h.assertTrue(StationTestKit.press(q, other, StationButtons.choose(2, PerkOption.A)), "q chooses stage II in the Perks tab");
            menu.broadcastChanges();
            h.assertTrue(!toP.isEmpty() && Perks.choice(toP.get(toP.size() - 1), 2) == PerkOption.A, "p's client gets the choice in its base slot: " + toP);
            h.assertTrue(StationTestKit.press(p, menu, StationButtons.pick(PerkOption.B)), "p picks stage IV in the Evolve tab");
            other.broadcastChanges();
            ItemStack seen = toQ.isEmpty() ? ItemStack.EMPTY : toQ.get(toQ.size() - 1);
            h.assertTrue(Perks.choice(seen, 2) == PerkOption.A && Perks.choice(seen, 4) == PerkOption.B, "q's client gets the pick in its base slot: " + toQ);
            CoreTests.eq(h, StationButtons.TAB_PERKS, other.tab(), "and stays on Perks");
        } finally {
            be.items.clearContent();
            CoreTests.removePlayers(h, p, q, far);
        }
        h.succeed();
    }

    /**
     * Answer Q8: the splitters of a confirmed upgrade go to their player: within 8 blocks of the station into the
     * inventory, or at the feet when it is full; an offline player is owed them (PendingItems, delivered at the next
     * login); an online player farther away is owed them and handed them at once (TrialFlow.deliverOwed, with its line);
     * without a player they drop at the station. Nothing to return sends nothing.
     */
    @GameTest(template = CoreTests.FLOOR, batch = UPGRADE)
    public static void theSplittersGoToTheirPlayerWhereverThatPlayerIs(GameTestHelper h) {
        BlockPos station = h.absolutePos(new BlockPos(2, 1, 2));
        ServerPlayer near = Bosses2Tests.survivalPlayer(h, new Vec3(3.5, 2, 2.5));
        ServerPlayer far = Bosses2Tests.survivalPlayer(h, new Vec3(14.5, 2, 14.5));
        UUID offline = UUID.randomUUID();
        PendingItems pending = PendingItems.get(h.getLevel().getServer());
        try {
            near.getInventory().clearContent();
            far.getInventory().clearContent();
            StationEdits.returnSplitters(h.getLevel(), station, near.getUUID(), List.of(StageFiveTests.splitters("tide_titan", 1),
                    StageFiveTests.splitters("sun_herald", 1)));
            h.assertTrue(count(near, "tide_titan") == 1 && count(near, "sun_herald") == 1, "beside the station: into the inventory");
            h.assertTrue(Bosses2Tests.received(near, "message.celestialascent.station.splitters_back"), "with a line saying so");

            for (int i = 0; i < 36; i++) near.getInventory().setItem(i, new ItemStack(Items.DIRT, 64));
            StationEdits.returnSplitters(h.getLevel(), station, near.getUUID(), List.of(StageFiveTests.splitters("magma_titan", 1)));
            h.assertFalse(h.getLevel().getEntitiesOfClass(ItemEntity.class, near.getBoundingBox().inflate(3),
                    e -> BuildTestKit.boss("magma_titan").equals(Sockets.bossOf(e.getItem()))).isEmpty(), "a full inventory: at the player's feet");

            StationEdits.returnSplitters(h.getLevel(), station, offline, List.of(StageFiveTests.splitters("storm_titan", 1)));
            List<ItemStack> owed = pending.of(offline);
            h.assertTrue(owed.size() == 1 && BuildTestKit.boss("storm_titan").equals(Sockets.bossOf(owed.get(0))), "an offline player is owed it");

            h.assertTrue(far.distanceToSqr(Vec3.atCenterOf(station)) > StationEdits.RETURN_RADIUS * StationEdits.RETURN_RADIUS, "far is more than 8 blocks away");
            StationEdits.returnSplitters(h.getLevel(), station, far.getUUID(), List.of(StageFiveTests.splitters("void_sovereign", 1)));
            CoreTests.eq(h, 1, count(far, "void_sovereign"), "an online player farther away: handed it at once");
            h.assertTrue(pending.of(far.getUUID()).isEmpty(), "nothing left owed");
            h.assertTrue(Bosses2Tests.received(far, "trial.celestialascent.delivered"), "with the delivery's line");

            StationEdits.returnSplitters(h.getLevel(), station, null, List.of(StageFiveTests.splitters("first_ascendant", 1)));
            h.assertFalse(h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(station).inflate(2),
                    e -> BuildTestKit.boss("first_ascendant").equals(Sockets.bossOf(e.getItem()))).isEmpty(), "no player: dropped at the station");
            AABB floor = new AABB(h.absolutePos(new BlockPos(0, 0, 0))).expandTowards(16, 8, 16);
            int drops = h.getLevel().getEntitiesOfClass(ItemEntity.class, floor).size();
            StationEdits.returnSplitters(h.getLevel(), station, near.getUUID(), List.of());
            CoreTests.eq(h, drops, h.getLevel().getEntitiesOfClass(ItemEntity.class, floor).size(), "nothing to return: nothing dropped");
        } finally {
            pending.take(offline);
            for (ItemEntity e : h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(h.absolutePos(new BlockPos(0, 0, 0))).expandTowards(16, 8, 16))) e.discard();
            CoreTests.removePlayers(h, near, far);
        }
        h.succeed();
    }

    /**
     * Decision D.5, answer Q9: perks and sockets of a piece are changed at its own set's station and at the Ascension
     * Altar, nowhere else (every set's helmet and sword at every station; vanilla gear nowhere). At the Titan Forge an
     * Imperial chestplate's every button is refused, nothing changed, nothing paid, nothing taken from the carried stack:
     * the choice, the re-choice, the insert, the removal; the Evolve tab's pick (its next stage is made elsewhere) and
     * confirm (no upgrade waits) too. At the Ascension Altar the same presses go through, and at the Sky Altar by day a
     * Stellar piece is edited although the altar's own condition (the night sky) does not hold.
     */
    @GameTest(template = CoreTests.FLOOR, batch = UPGRADE)
    public static void theWrongStationRefusesEveryButton(GameTestHelper h) {
        List<Item> pieces = List.of(Titans.HELMET.get(), Empire.HELMET.get(), Stars.HELMET.get(), Abyss.VOID_HELMET.get(), Abyss.ASC_HELMET.get());
        for (int i = 0; i < SetId.values().length; i++) {
            SetId set = SetId.values()[i];
            for (Item item : List.of(pieces.get(i), Weapons.get(set, WeaponKind.SWORD).get())) {
                CoreTests.eq(h, set, Stages.setOf(item), item + " is of its set");
                for (StationType type : StationType.all()) {
                    boolean expected = type == Weapons.station(set) || type == Abyss.ASCENSION;
                    CoreTests.eq(h, expected, StationEdits.mayEdit(type, new ItemStack(item)), item + " at " + type.id);
                }
            }
        }
        for (StationType type : StationType.all()) {
            h.assertFalse(StationEdits.mayEdit(type, new ItemStack(Items.DIAMOND_HELMET)) || StationEdits.mayEdit(type, ItemStack.EMPTY),
                    "vanilla gear and an empty slot at " + type.id);
        }

        StationBlockEntity titan = StationTestKit.station(h, Titans.TITAN_FORGE.get(), new BlockPos(2, 1, 2));
        StationBlockEntity altar = StationTestKit.station(h, Abyss.ASCENSION_ALTAR.get(), new BlockPos(6, 1, 2));
        StationBlockEntity sky = StationTestKit.station(h, Stars.SKY_ALTAR.get(), new BlockPos(10, 1, 2));
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(6.5, 2, 4.5));
        try {
            p.getInventory().clearContent();
            Coins.give(p, 100_000);
            ItemStack chest = BuildTestKit.sockets(BuildTestKit.perks(BuildTestKit.at(Empire.CHESTPLATE.get(), 4), PerkOption.A), "frost_titan");
            titan.items.setItem(0, chest);
            ItemStack before = chest.copy();
            StationMenu menu = StationTestKit.open(p, titan);
            menu.setCarried(StageFiveTests.splitters("tide_titan", 1));
            int[][] presses = {{StationButtons.TAB_PERKS, StationButtons.choose(3, PerkOption.A)}, {StationButtons.TAB_PERKS, StationButtons.rechoose(2, PerkOption.B)},
                    {StationButtons.TAB_SOCKETS, StationButtons.insert(1)}, {StationButtons.TAB_SOCKETS, StationButtons.remove(0, BuildTestKit.boss("frost_titan"), 1)},
                    {StationButtons.TAB_EVOLVE, StationButtons.pick(PerkOption.A)}, {StationButtons.TAB_EVOLVE, StationButtons.CONFIRM_UPGRADE}};
            for (int[] press : presses) {
                StationTestKit.click(p, menu, StationButtons.tab(press[0]));
                h.assertFalse(StationTestKit.press(p, menu, press[1]), "at the Titan Forge: button " + press[1] + " refused");
            }
            h.assertTrue(StationTestKit.onActionBar(p, "message.celestialascent.station.wrong_station"), "the edits name the piece's own station");
            h.assertTrue(StationTestKit.onActionBar(p, "message.celestialascent.station.pick_elsewhere"), "the pick its next stage's");
            h.assertTrue(StationTestKit.onActionBar(p, "message.celestialascent.station.nothing_to_confirm"), "the confirm: no upgrade waits");
            h.assertTrue(ItemStack.matches(before, titan.items.getItem(0)), "the piece unchanged");
            CoreTests.eq(h, 100_000L, Coins.countInventory(p), "nothing paid");
            CoreTests.eq(h, 1, menu.getCarried().getCount(), "the carried splitter kept");

            altar.items.setItem(0, titan.items.removeItemNoUpdate(0));
            StationMenu atAltar = StationTestKit.open(p, altar);
            atAltar.setCarried(menu.getCarried().copy());
            menu.setCarried(ItemStack.EMPTY);
            StationTestKit.click(p, atAltar, StationButtons.tab(StationButtons.TAB_PERKS));
            h.assertTrue(StationTestKit.press(p, atAltar, StationButtons.choose(3, PerkOption.A)), "at the Ascension Altar: the free choice");
            StationTestKit.click(p, atAltar, StationButtons.tab(StationButtons.TAB_SOCKETS));
            h.assertTrue(StationTestKit.press(p, atAltar, StationButtons.insert(1)), "and the insert");
            CoreTests.eq(h, 2, Sockets.of(altar.items.getItem(0)).size(), "two splitters now");

            BlockPos skyPos = h.absolutePos(new BlockPos(10, 1, 2));
            long dayBefore = h.getLevel().getDayTime();
            h.getLevel().setDayTime(6000); // by day (the test floor's barrier ceiling lets the sky through, as LadderTests.skyAltarNeedsNightSky shows)
            try {
                h.assertFalse(Stars.SKY_ALTAR_TYPE.conditionMet(h.getLevel(), skyPos), "by day the Sky Altar's condition does not hold");
                sky.items.setItem(0, BuildTestKit.at(Stars.CHESTPLATE.get(), 3));
                StationMenu atSky = StationTestKit.open(p, sky);
                StationTestKit.click(p, atSky, StationButtons.tab(StationButtons.TAB_PERKS));
                h.assertTrue(StationTestKit.press(p, atSky, StationButtons.choose(2, PerkOption.B)), "a Stellar piece's choice at the Sky Altar all the same");
                CoreTests.eq(h, PerkOption.B, Perks.choice(sky.items.getItem(0), 2), "stored");
            } finally {
                h.getLevel().setDayTime(dayBefore);
            }
        } finally {
            for (StationBlockEntity be : List.of(titan, altar, sky)) be.items.clearContent();
            CoreTests.removePlayers(h, p);
        }
        h.succeed();
    }

    /** How many splitters of {@code boss} the player's inventory holds. */
    private static int count(ServerPlayer p, String boss) {
        ResourceLocation id = BuildTestKit.boss(boss);
        int n = 0;
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            ItemStack s = p.getInventory().getItem(i);
            if (id.equals(Sockets.bossOf(s))) n += s.getCount();
        }
        return n;
    }
}

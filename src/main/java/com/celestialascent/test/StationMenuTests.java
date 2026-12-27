package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.abyss.Abyss;
import com.celestialascent.boss.difficulty.BossReference;
import com.celestialascent.core.station.StationBlockEntity;
import com.celestialascent.core.station.StationButtons;
import com.celestialascent.core.station.StationMenu;
import com.celestialascent.economy.Bank;
import com.celestialascent.economy.Coins;
import com.celestialascent.empire.Empire;
import com.celestialascent.evolution.EvolutionCosts;
import com.celestialascent.evolution.Stages;
import com.celestialascent.evolution.perk.PerkId;
import com.celestialascent.evolution.perk.PerkOption;
import com.celestialascent.evolution.perk.Perks;
import com.celestialascent.evolution.socket.Sockets;
import com.celestialascent.titans.Element;
import com.celestialascent.titans.Titans;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The station's menu (spec §3.1, §5.1; decisions B.1, B.2, D.1, D.5–D.7; answer Q9): the button table, the tabs and what
 * they leave in play, the pending pick (free, changeable, at the station of the next stage), the stage-up that waits for
 * it on a ticked station, the free choice of an empty reached stage, and the paid re-choice, with every server check.
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class StationMenuTests {
    private StationMenuTests() {}

    static final String STATION = "c2_station";

    /**
     * Decision D.6: one id table. Every encoder's id decodes to its own button (the tabs, the two picks, the eight free
     * choices and eight re-choices of stages II to V, the three inserts, a removal for each count of filled sockets, each
     * frame among them and each boss it may hold: a ladder boss, or any boss off the ladder in one shared place, and the
     * confirm), no two share an id (25 buttons and 72 removals: 97 ids with the ladder's 11 bosses, removals 100 to 207),
     * every other id from -1 to 220 decodes to nothing (among them the removals of a frame past the filled sockets, which
     * no screen sends), and the encoders refuse what has no button. A removal names the boss expected in its socket and
     * how many sockets were filled (the server refuses a press made before a removal moved the splitters up). Each button
     * names the tab it belongs to.
     */
    @GameTest(template = CoreTests.FLOOR, batch = STATION)
    public static void everyButtonIdReadsBack(GameTestHelper h) {
        Set<Integer> ids = new HashSet<>();
        for (int t = StationButtons.TAB_EVOLVE; t <= StationButtons.TAB_SOCKETS; t++) {
            int id = StationButtons.tab(t);
            CoreTests.eq(h, new StationButtons.Button(StationButtons.Kind.TAB, t, 0, PerkOption.NONE, -1, -1, 0), StationButtons.decode(id), "tab " + t);
            h.assertTrue(ids.add(id), "one id each: tab " + t);
        }
        for (PerkOption o : List.of(PerkOption.A, PerkOption.B)) {
            int pick = StationButtons.pick(o);
            CoreTests.eq(h, new StationButtons.Button(StationButtons.Kind.PICK, -1, 0, o, -1, -1, 0), StationButtons.decode(pick), "pick " + o);
            h.assertTrue(ids.add(pick), "one id each: pick " + o);
            for (int stage = 2; stage <= 5; stage++) {
                int choose = StationButtons.choose(stage, o), rechoose = StationButtons.rechoose(stage, o);
                CoreTests.eq(h, new StationButtons.Button(StationButtons.Kind.CHOOSE, -1, stage, o, -1, -1, 0), StationButtons.decode(choose), "choose " + stage + o);
                CoreTests.eq(h, new StationButtons.Button(StationButtons.Kind.RECHOOSE, -1, stage, o, -1, -1, 0), StationButtons.decode(rechoose), "re-choose " + stage + o);
                h.assertTrue(ids.add(choose) && ids.add(rechoose), "one id each: stage " + stage + o);
            }
        }
        for (int f = 0; f < Sockets.MAX; f++) {
            CoreTests.eq(h, new StationButtons.Button(StationButtons.Kind.INSERT, -1, 0, PerkOption.NONE, f, -1, 0), StationButtons.decode(StationButtons.insert(f)), "insert " + f);
            h.assertTrue(ids.add(StationButtons.insert(f)), "one id each: insert " + f);
        }
        int bosses = BossReference.BOSSES.size();
        ResourceLocation removed = ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "removed_boss");
        CoreTests.eq(h, bosses + 1, StationButtons.REMOVE_STRIDE, "a removal's stride: the ladder's bosses and one place for any other");
        for (int filled = 1; filled <= Sockets.MAX; filled++) {
            for (int f = 0; f < filled; f++) {
                for (int b = 0; b <= bosses; b++) {
                    ResourceLocation boss = b < bosses ? Sockets.id(BossReference.BOSSES.get(b)) : removed; // the last place: off the ladder
                    int remove = StationButtons.remove(f, boss, filled);
                    String what = "remove " + f + " of " + filled + " " + boss;
                    CoreTests.eq(h, new StationButtons.Button(StationButtons.Kind.REMOVE, -1, 0, PerkOption.NONE, f, b, filled), StationButtons.decode(remove), what);
                    h.assertTrue(ids.add(remove), "one id each: " + what);
                }
            }
        }
        CoreTests.eq(h, bosses, StationButtons.bossIndex(removed), "a boss no longer on the ladder: past the ladder's places");
        CoreTests.eq(h, bosses, StationButtons.bossIndex(ResourceLocation.withDefaultNamespace("zombie")), "another mod's id too");
        CoreTests.eq(h, new StationButtons.Button(StationButtons.Kind.CONFIRM_UPGRADE, -1, 0, PerkOption.NONE, -1, -1, 0),
                StationButtons.decode(StationButtons.CONFIRM_UPGRADE), "the upgrade's confirm");
        h.assertTrue(ids.add(StationButtons.CONFIRM_UPGRADE), "one id: the confirm");
        CoreTests.eq(h, 25 + 6 * (bosses + 1), ids.size(), "25 buttons and a removal per filled count, frame and boss place (97 with 11 bosses)");
        CoreTests.eq(h, 207, ids.stream().mapToInt(Integer::intValue).max().orElse(0), "the last removal's id");
        CoreTests.eq(h, StationButtons.remove(2, removed, 3), StationButtons.remove(2, Sockets.id("zombie"), 3), "every boss off the ladder shares its place");
        int none = 0;
        for (int id = -1; id <= 220; id++) {
            if (ids.contains(id)) continue;
            h.assertTrue(StationButtons.decode(id) == null, "no button " + id);
            if (id >= StationButtons.REMOVE && id < StationButtons.REMOVE + Sockets.MAX * Sockets.MAX * StationButtons.REMOVE_STRIDE) none++;
        }
        CoreTests.eq(h, 3 * (bosses + 1), none, "the removals' range holds no button for a frame past the filled sockets");
        ResourceLocation frost = Sockets.id("frost_titan");
        List<Runnable> outside = List.of(() -> StationButtons.tab(3), () -> StationButtons.pick(PerkOption.NONE), () -> StationButtons.choose(1, PerkOption.A),
                () -> StationButtons.rechoose(6, PerkOption.B), () -> StationButtons.insert(3), () -> StationButtons.remove(-1, frost, 1),
                () -> StationButtons.remove(3, frost, 3), () -> StationButtons.remove(1, frost, 1), () -> StationButtons.remove(0, frost, 0),
                () -> StationButtons.remove(0, frost, 4));
        for (int i = 0; i < outside.size(); i++) {
            boolean refused = false;
            try {
                outside.get(i).run();
            } catch (IllegalArgumentException expected) {
                refused = true;
            }
            h.assertTrue(refused, "an encoder refuses what has no button (case " + i + ")");
        }
        CoreTests.eq(h, StationButtons.TAB_EVOLVE, StationButtons.decode(StationButtons.pick(PerkOption.A)).needsTab(), "a pick belongs to Evolve");
        CoreTests.eq(h, StationButtons.TAB_EVOLVE, StationButtons.decode(StationButtons.CONFIRM_UPGRADE).needsTab(), "so does the confirm");
        CoreTests.eq(h, StationButtons.TAB_PERKS, StationButtons.decode(StationButtons.rechoose(4, PerkOption.B)).needsTab(), "a re-choice to Perks");
        CoreTests.eq(h, StationButtons.TAB_SOCKETS, StationButtons.decode(StationButtons.remove(2, Sockets.id("void_sovereign"), 3)).needsTab(), "a removal to Sockets");
        h.succeed();
    }

    /**
     * Decisions D.1, D.6: a menu opens on Evolve, with the material and output slots in play. A tab button switches the
     * server's menu: in Perks and Sockets the material and output slots are hidden and take no item, the base slot stays,
     * and a shift-click from the inventory goes into the base slot alone, also where a hidden material slot already holds
     * the same material (vanilla's merge pass asks no slot whether it takes the item); back in Evolve a shift-click fills
     * the material slots again. The menu's data: the station's wait and the viewer's own bank balance (four short slots);
     * a client's menu has as many data slots and reads them back, as NeoForge's int payload and as vanilla's signed short
     * packet bring them (a chunk with its top bit set arrives negative), and switches its own tab but edits nothing.
     */
    @GameTest(template = CoreTests.FLOOR, batch = STATION)
    public static void theTabsGateTheSlots(GameTestHelper h) {
        StationBlockEntity be = StationTestKit.station(h, Empire.IMPERIAL_FORGE.get(), new BlockPos(2, 1, 2));
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 2.5));
        Bank bank = Bank.get(p.server);
        long balance = 123_456_789_012L;
        try {
            p.getInventory().clearContent();
            be.items.setItem(0, EvolutionCosts.sample(Empire.HELMET.get(), null, 1));
            StationMenu menu = StationTestKit.open(p, be);
            CoreTests.eq(h, StationButtons.TAB_EVOLVE, menu.tab(), "a menu opens on Evolve");
            ItemStack plating = new ItemStack(Empire.IMPERIAL_PLATING.get(), 3);
            Slot base = menu.getSlot(0), mat = menu.getSlot(1), out = menu.getSlot(be.outputSlot());
            h.assertTrue(mat.mayPlace(plating) && mat.isActive() && out.isActive(), "Evolve: the materials and the output in play");
            int inv = be.type.size(); // the menu's first inventory slot
            for (int tab : List.of(StationButtons.TAB_PERKS, StationButtons.TAB_SOCKETS)) {
                StationTestKit.click(p, menu, StationButtons.tab(tab));
                CoreTests.eq(h, tab, menu.tab(), "the server's menu follows the tab");
                h.assertFalse(mat.mayPlace(plating) || mat.isActive() || out.isActive(), "tab " + tab + ": no material goes in, the materials and the output hidden");
                h.assertTrue(base.isActive() && base.mayPlace(new ItemStack(Empire.CHESTPLATE.get())), "tab " + tab + ": the base slot stays");
                menu.getSlot(inv).set(plating.copy());
                h.assertTrue(menu.quickMoveStack(p, inv).isEmpty(), "tab " + tab + ": a shift-click moves no material");
                h.assertTrue(menu.getSlot(1).getItem().isEmpty() && menu.getSlot(inv).getItem().getCount() == 3, "tab " + tab + ": the plating stays in the inventory");
                be.items.setItem(1, plating.copy()); // the hidden material slot holds plating already: the merge pass would add to it
                h.assertTrue(menu.quickMoveStack(p, inv).isEmpty(), "tab " + tab + ": a shift-click adds nothing to a hidden slot's stack");
                CoreTests.eq(h, 3, be.items.getItem(1).getCount(), "tab " + tab + ": the hidden slot's plating unchanged");
                CoreTests.eq(h, 3, menu.getSlot(inv).getItem().getCount(), "tab " + tab + ": and the inventory's");
                be.items.setItem(1, ItemStack.EMPTY);
            }
            ItemStack helmet = base.getItem().copy();
            base.set(ItemStack.EMPTY);
            menu.getSlot(inv + 1).set(helmet);
            h.assertFalse(menu.quickMoveStack(p, inv + 1).isEmpty(), "Sockets: a shift-clicked piece goes into the base slot");
            h.assertTrue(base.getItem().is(Empire.HELMET.get()) && menu.getSlot(inv + 1).getItem().isEmpty(), "the helmet is in the station");
            StationTestKit.click(p, menu, StationButtons.tab(StationButtons.TAB_EVOLVE));
            menu.quickMoveStack(p, inv);
            CoreTests.eq(h, 3, menu.getSlot(1).getItem().getCount(), "Evolve: a shift-click fills the material slots again");

            CoreTests.eq(h, StationBlockEntity.WAIT_NONE, menu.waitReason(), "nothing waits before the station ticks");
            bank.deposit(p.getUUID(), balance);
            CoreTests.eq(h, balance, menu.bank(), "the viewer's own bank balance, in four short data slots");
            RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), h.getLevel().registryAccess());
            buf.writeUtf(be.type.id);
            StationMenu client = StationMenu.client(1, p.getInventory(), buf);
            for (int i = 0; i < 4; i++) client.setData(StationMenu.DATA_BANK + i, (int) ((balance >>> (16 * i)) & 0xFFFF));
            client.setData(StationMenu.DATA_WAIT, StationBlockEntity.WAIT_PICK);
            CoreTests.eq(h, balance, client.bank(), "the client's menu reads the balance back");
            // Vanilla's ClientboundContainerSetDataPacket carries a short: chunk 1 of this balance, 0xBE99, arrives as -16743.
            for (int i = 0; i < 4; i++) client.setData(StationMenu.DATA_BANK + i, (short) (balance >>> (16 * i)));
            h.assertTrue((short) (balance >>> 16) < 0, "the balance has a chunk with its top bit set");
            CoreTests.eq(h, balance, client.bank(), "the client's menu reads the balance back from signed shorts too");
            CoreTests.eq(h, StationBlockEntity.WAIT_PICK, client.waitReason(), "and the wait");
            h.assertTrue(client.clickMenuButton(p, StationButtons.tab(StationButtons.TAB_SOCKETS)) && client.tab() == StationButtons.TAB_SOCKETS,
                    "a client's menu switches its own tab");
            h.assertFalse(client.clickMenuButton(p, StationButtons.choose(2, PerkOption.A)), "and edits nothing: only the server's menu does");
            h.assertTrue(client.blockEntity() == null && menu.blockEntity() == be, "the client's menu knows no block entity");
        } finally {
            bank.withdraw(p.getUUID(), bank.balance(p.getUUID()));
            be.items.clearContent();
            CoreTests.removePlayers(h, p);
        }
        h.succeed();
    }

    /**
     * Decisions B.1, D.5: the Evolve tab's pick of the next stage's perk is stored on the piece at once, pending (the piece
     * keeps its stage, the perk does not act yet), and changing it is free. It is made at the station that does the next
     * stage: an Imperial piece's at the Imperial Forge, not at the Titan Forge; a stage IV piece's at the Ascension Altar
     * (stage V of every set), not at its set's forge. A stage V piece has nothing to pick. The server refuses a pick from
     * another tab and from a player who walked away, and each refusal names its reason on the action bar.
     */
    @GameTest(template = CoreTests.FLOOR, batch = STATION)
    public static void thePendingPickIsFreeAndMadeWhereTheStageIs(GameTestHelper h) {
        StationBlockEntity forge = StationTestKit.station(h, Empire.IMPERIAL_FORGE.get(), new BlockPos(2, 1, 2));
        StationBlockEntity titan = StationTestKit.station(h, Titans.TITAN_FORGE.get(), new BlockPos(6, 1, 2));
        StationBlockEntity altar = StationTestKit.station(h, Abyss.ASCENSION_ALTAR.get(), new BlockPos(10, 1, 2));
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(6.5, 2, 4.5));
        try {
            p.getInventory().clearContent();
            forge.items.setItem(0, BuildTestKit.at(Empire.HELMET.get(), 1));
            StationMenu menu = StationTestKit.open(p, forge);
            h.assertTrue(StationTestKit.press(p, menu, StationButtons.pick(PerkOption.A)), "a stage I piece picks its stage II perk at the station of that stage");
            ItemStack base = forge.items.getItem(0);
            CoreTests.eq(h, PerkOption.A, Perks.choice(base, 2), "stored on the piece at once");
            CoreTests.eq(h, 1, Stages.stage(base), "which stays at stage I");
            CoreTests.eq(h, PerkId.HUNTERS_SIGHT, Perks.pendingPerk(base), "pending: Hunter's Sight");
            h.assertTrue(Perks.reachedPerks(base).isEmpty(), "and not acting yet");
            h.assertTrue(StationTestKit.press(p, menu, StationButtons.pick(PerkOption.B)), "changed");
            CoreTests.eq(h, PerkId.CLEAR_HEAD, Perks.pendingPerk(base), "to Clear Head");
            h.assertFalse(Bosses2Tests.received(p, "message.celestialascent.coins_short"), "free: no coins asked, none carried");
            StationTestKit.click(p, menu, StationButtons.tab(StationButtons.TAB_PERKS));
            h.assertFalse(StationTestKit.press(p, menu, StationButtons.pick(PerkOption.A)), "a pick from the Perks tab: refused");
            h.assertTrue(StationTestKit.onActionBar(p, "message.celestialascent.station.wrong_tab"), "as another tab's button");
            CoreTests.eq(h, PerkOption.B, Perks.choice(base, 2), "the pick unchanged");

            titan.items.setItem(0, BuildTestKit.at(Empire.CHESTPLATE.get(), 1));
            StationMenu atTitan = StationTestKit.open(p, titan);
            h.assertFalse(StationTestKit.press(p, atTitan, StationButtons.pick(PerkOption.A)), "an Imperial piece's pick at the Titan Forge: refused");
            h.assertTrue(StationTestKit.onActionBar(p, "message.celestialascent.station.pick_elsewhere"), "named: its next stage is made elsewhere");
            h.assertFalse(Perks.has(titan.items.getItem(0)), "nothing stored");

            forge.items.setItem(0, BuildTestKit.at(Empire.CHESTPLATE.get(), 4));
            StationMenu again = StationTestKit.open(p, forge);
            h.assertFalse(StationTestKit.press(p, again, StationButtons.pick(PerkOption.B)), "a stage IV piece at its set's forge: stage V is not made there");
            h.assertFalse(Perks.has(forge.items.getItem(0)), "nothing stored there");
            altar.items.setItem(0, forge.items.removeItemNoUpdate(0));
            StationMenu atAltar = StationTestKit.open(p, altar);
            h.assertTrue(StationTestKit.press(p, atAltar, StationButtons.pick(PerkOption.B)), "at the Ascension Altar: picked");
            CoreTests.eq(h, PerkId.UNBENDING, Perks.pendingPerk(altar.items.getItem(0)), "stage V B: Unbending");

            altar.items.setItem(0, BuildTestKit.at(Empire.CHESTPLATE.get(), 5));
            h.assertFalse(StationTestKit.press(p, atAltar, StationButtons.pick(PerkOption.A)), "a stage V piece has no next stage");
            h.assertTrue(StationTestKit.onActionBar(p, "message.celestialascent.station.no_next_stage"), "refused as such");

            altar.items.setItem(0, BuildTestKit.at(Empire.HELMET.get(), 4));
            p.moveTo(h.absoluteVec(new Vec3(10.5, 2, 14.5))); // 12 blocks from the altar
            h.assertFalse(StationTestKit.press(p, atAltar, StationButtons.pick(PerkOption.A)), "from 12 blocks away: refused");
            h.assertTrue(StationTestKit.onActionBar(p, "message.celestialascent.station.away"), "the player is too far");
            h.assertFalse(Perks.has(altar.items.getItem(0)), "nothing stored");
        } finally {
            for (StationBlockEntity be : List.of(forge, titan, altar)) be.items.clearContent();
            CoreTests.removePlayers(h, p);
        }
        h.succeed();
    }

    /**
     * Decision B.1 on a real ticked station: an Imperial helmet at stage I, ready, with stage II's materials, in the Imperial
     * Forge. Its recipe matches (the gate is not in it: JEI's pages and C1's recipe tests stay as they are), but the
     * stage-up waits for its pick: no progress, WAIT_PICK, which the menu shows. Once picked it runs and finishes: the
     * helmet at stage II with the pick as its stage II perk, acting; the base and the materials used; the stage-up's
     * message to the player beside it. An upgrade into the next set (a Titan helmet at stage I) is no stage-up: it runs at
     * once. Nor do the Titan Forge's other recipes wait, each ticked once: a Netherite helmet's infusion into a Titan helmet
     * (another item, whose stage I is above the netherite's 0) and a stage II Titan helmet's re-infusion with another
     * element (the same item at the same stage).
     */
    @GameTest(template = CoreTests.FLOOR, batch = STATION)
    public static void theStageUpWaitsForAPick(GameTestHelper h) {
        StationBlockEntity be = StationTestKit.station(h, Empire.IMPERIAL_FORGE.get(), new BlockPos(2, 1, 2));
        StationBlockEntity forge = StationTestKit.station(h, Titans.TITAN_FORGE.get(), new BlockPos(6, 1, 2));
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 2.5));
        try {
            be.items.setItem(0, EvolutionCosts.sample(Empire.HELMET.get(), null, 1));
            be.items.setItem(1, new ItemStack(Empire.IMPERIAL_PLATING.get(), 3));
            be.items.setItem(2, new ItemStack(Empire.ENDER_GEAR.get(), 2));
            h.assertTrue(Empire.FORGE.find(be.items.getItem(0), List.of(be.items.getItem(1), be.items.getItem(2), be.items.getItem(3))) != null,
                    "the recipe matches: the gate is not in it");
            StationTestKit.runTicks(h, be, Empire.FORGE.processTicks + 10);
            h.assertTrue(be.items.getItem(be.outputSlot()).isEmpty(), "no stage-up without a pick");
            CoreTests.eq(h, StationBlockEntity.WAIT_PICK, be.waitReason(), "waiting for the stage II pick");
            CoreTests.eq(h, 0, be.data.get(StationMenu.DATA_PROGRESS), "with no progress");
            StationMenu menu = StationTestKit.open(p, be);
            CoreTests.eq(h, StationBlockEntity.WAIT_PICK, menu.waitReason(), "the menu shows why");
            h.assertTrue(StationTestKit.press(p, menu, StationButtons.pick(PerkOption.B)), "the pick");
            StationTestKit.runTicks(h, be, 1);
            CoreTests.eq(h, StationBlockEntity.WAIT_NONE, be.waitReason(), "nothing to wait for");
            CoreTests.eq(h, 1, be.data.get(StationMenu.DATA_PROGRESS), "it runs");
            StationTestKit.runTicks(h, be, Empire.FORGE.processTicks - 1);
            ItemStack out = be.items.getItem(be.outputSlot());
            h.assertTrue(out.is(Empire.HELMET.get()) && Stages.stage(out) == 2, "the helmet at stage II: " + out.getComponentsPatch());
            CoreTests.eq(h, PerkOption.B, Perks.choice(out, 2), "the pick is its stage II perk");
            CoreTests.eq(h, List.of(PerkId.CLEAR_HEAD), Perks.reachedPerks(out), "and acts: Clear Head");
            h.assertTrue(be.items.getItem(0).isEmpty() && be.items.getItem(1).isEmpty() && be.items.getItem(2).isEmpty(), "the base and the materials used");
            h.assertTrue(Bosses2Tests.received(p, "message.celestialascent.evolved"), "the stage-up's message");

            be.items.clearContent();
            ItemStack titanHelmet = new ItemStack(Titans.HELMET.get());
            titanHelmet.set(Titans.ELEMENT.get(), Element.FROST);
            be.items.setItem(0, titanHelmet);
            be.items.setItem(1, new ItemStack(Empire.IMPERIAL_PLATING.get(), 4));
            be.items.setItem(2, new ItemStack(Empire.ENDER_GEAR.get(), 2));
            StationTestKit.runTicks(h, be, 1);
            CoreTests.eq(h, StationBlockEntity.WAIT_NONE, be.waitReason(), "an upgrade into the next set is no stage-up: no pick waits");
            CoreTests.eq(h, 1, be.data.get(StationMenu.DATA_PROGRESS), "it runs at once");

            forge.items.setItem(0, new ItemStack(Items.NETHERITE_HELMET));
            forge.items.setItem(1, new ItemStack(Titans.CORES.get(Element.FROST).get()));
            forge.items.setItem(2, new ItemStack(Titans.TITAN_SHARD.get(), 4));
            StationTestKit.runTicks(h, forge, 1);
            CoreTests.eq(h, StationBlockEntity.WAIT_NONE, forge.waitReason(), "a Netherite helmet's infusion into a Titan helmet: no pick waits");
            CoreTests.eq(h, 1, forge.data.get(StationMenu.DATA_PROGRESS), "the infusion runs");
            forge.items.clearContent();
            StationTestKit.runTicks(h, forge, 1);
            CoreTests.eq(h, 0, forge.data.get(StationMenu.DATA_PROGRESS), "an empty forge starts over");
            forge.items.setItem(0, StageFiveTests.titanAt(Titans.HELMET.get(), Element.FROST, 2, 0));
            forge.items.setItem(1, new ItemStack(Titans.CORES.get(Element.TIDE).get()));
            forge.items.setItem(2, new ItemStack(Titans.TITAN_SHARD.get(), 2));
            StationTestKit.runTicks(h, forge, 1);
            CoreTests.eq(h, StationBlockEntity.WAIT_NONE, forge.waitReason(), "a stage II Frost Titan helmet without perks re-infused with Tide: no pick waits");
            CoreTests.eq(h, 1, forge.data.get(StationMenu.DATA_PROGRESS), "the re-infusion runs");
        } finally {
            be.items.clearContent();
            forge.items.clearContent();
            CoreTests.removePlayers(h, p);
        }
        h.succeed();
    }

    /**
     * Decision B.2: a reached stage without a choice (an older piece at stage III; a piece whose perks were cleared) is
     * chosen in the Perks tab with one press, for free; a chosen stage takes no second free choice, an unreached one none
     * at all. The Evolve tab refuses a choice, and so does a station without a piece of evolving gear (none, or a vanilla
     * chestplate).
     */
    @GameTest(template = CoreTests.FLOOR, batch = STATION)
    public static void anEmptyReachedStageIsChosenForFree(GameTestHelper h) {
        StationBlockEntity be = StationTestKit.station(h, Empire.IMPERIAL_FORGE.get(), new BlockPos(2, 1, 2));
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 2.5));
        try {
            p.getInventory().clearContent();
            be.items.setItem(0, BuildTestKit.at(Empire.CHESTPLATE.get(), 3));
            StationMenu menu = StationTestKit.open(p, be);
            h.assertFalse(StationTestKit.press(p, menu, StationButtons.choose(2, PerkOption.A)), "a choice from the Evolve tab: refused");
            h.assertTrue(StationTestKit.onActionBar(p, "message.celestialascent.station.wrong_tab"), "as another tab's button");
            StationTestKit.click(p, menu, StationButtons.tab(StationButtons.TAB_PERKS));
            h.assertTrue(StationTestKit.press(p, menu, StationButtons.choose(2, PerkOption.A)), "stage II, reached and empty: chosen with one press");
            h.assertTrue(StationTestKit.press(p, menu, StationButtons.choose(3, PerkOption.B)), "stage III too");
            ItemStack chest = be.items.getItem(0);
            CoreTests.eq(h, List.of(PerkId.BATTLE_LUST, PerkId.BULWARK), Perks.reachedPerks(chest), "both act");
            h.assertFalse(Bosses2Tests.received(p, "message.celestialascent.coins_short"), "for free, with no coin carried");
            h.assertFalse(StationTestKit.press(p, menu, StationButtons.choose(2, PerkOption.B)), "a chosen stage takes no second free choice");
            h.assertTrue(StationTestKit.onActionBar(p, "message.celestialascent.station.already_chosen"), "refused: re-choose it");
            CoreTests.eq(h, PerkOption.A, Perks.choice(chest, 2), "stage II unchanged");
            h.assertFalse(StationTestKit.press(p, menu, StationButtons.choose(4, PerkOption.A)), "stage IV is not reached");
            h.assertTrue(StationTestKit.onActionBar(p, "message.celestialascent.station.not_reached"), "refused as such");
            CoreTests.eq(h, PerkOption.NONE, Perks.choice(chest, 4), "nothing stored for IV");
            Perks.clear(chest);
            h.assertTrue(StationTestKit.press(p, menu, StationButtons.choose(2, PerkOption.B)) && Perks.choice(chest, 2) == PerkOption.B,
                    "a piece whose perks were cleared chooses again, for free");

            be.items.setItem(0, ItemStack.EMPTY);
            h.assertFalse(StationTestKit.press(p, menu, StationButtons.choose(2, PerkOption.A)), "an empty base slot: refused");
            h.assertTrue(StationTestKit.onActionBar(p, "message.celestialascent.station.no_piece"), "no piece to choose for");
            ItemStack diamond = new ItemStack(Items.DIAMOND_CHESTPLATE);
            be.items.setItem(0, diamond);
            h.assertFalse(StationTestKit.press(p, menu, StationButtons.choose(2, PerkOption.A)), "a vanilla chestplate has no perks");
            h.assertFalse(Perks.has(diamond), "and gets none");
        } finally {
            be.items.clearContent();
            CoreTests.removePlayers(h, p);
        }
        h.succeed();
    }

    /**
     * Spec §3.1, decisions B.2 and I.2: re-choosing a reached stage's perk costs its coins (II 1,000, III 5,000, IV 10,000,
     * V 50,000), from the carried coins or, when they alone cannot pay, the bank. A player who cannot pay is refused with the
     * shortfall and keeps the old perk; re-choosing the chosen perk and re-choosing a stage without a choice (chosen for
     * free instead) are refused before any cost; a creative player pays nothing. An edit marks the station to be saved
     * (decision D.7: items.setChanged, which also sends the block update the floating item reads).
     */
    @GameTest(template = CoreTests.FLOOR, batch = STATION)
    public static void reChoosingCostsItsStagesCoins(GameTestHelper h) {
        StationBlockEntity be = StationTestKit.station(h, Empire.IMPERIAL_FORGE.get(), new BlockPos(2, 1, 2));
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 2.5));
        Bank bank = Bank.get(p.server);
        try {
            p.getInventory().clearContent();
            be.items.setItem(0, BuildTestKit.perks(BuildTestKit.at(Empire.HELMET.get(), 5), PerkOption.A, PerkOption.A, PerkOption.A, PerkOption.A));
            ItemStack helmet = be.items.getItem(0);
            Coins.give(p, 66_000);
            StationMenu menu = StationTestKit.open(p, be);
            StationTestKit.click(p, menu, StationButtons.tab(StationButtons.TAB_PERKS));
            var chunk = h.getLevel().getChunkAt(be.getBlockPos());
            chunk.setUnsaved(false);
            long[] left = {65_000, 60_000, 50_000, 0};
            for (int stage = 2; stage <= 5; stage++) {
                h.assertTrue(StationTestKit.press(p, menu, StationButtons.rechoose(stage, PerkOption.B)), "re-choosing stage " + stage);
                CoreTests.eq(h, left[stage - 2], Coins.countInventory(p), "stage " + stage + " paid its cost");
                CoreTests.eq(h, PerkOption.B, Perks.choice(helmet, stage), "stage " + stage + " now B");
            }
            h.assertTrue(chunk.isUnsaved(), "the edit marks the station to be saved (items.setChanged)");
            CoreTests.eq(h, List.of(PerkId.CLEAR_HEAD, PerkId.VIGILANCE, PerkId.IRON_WILL, PerkId.PRESENCE_OF_MIND), Perks.reachedPerks(helmet), "the four B perks act");
            h.assertFalse(StationTestKit.press(p, menu, StationButtons.rechoose(2, PerkOption.A)), "no coins left: refused");
            h.assertTrue(StationTestKit.onActionBar(p, "message.celestialascent.coins_short"), "with the shortfall");
            CoreTests.eq(h, PerkOption.B, Perks.choice(helmet, 2), "the old perk kept");
            h.assertFalse(StationTestKit.press(p, menu, StationButtons.rechoose(3, PerkOption.B)), "the chosen perk again: refused");
            h.assertTrue(StationTestKit.onActionBar(p, "message.celestialascent.station.same_perk"), "as already chosen");
            Perks.set(helmet, 4, PerkOption.NONE);
            h.assertFalse(StationTestKit.press(p, menu, StationButtons.rechoose(4, PerkOption.A)), "a stage without a choice is not re-chosen");
            h.assertTrue(StationTestKit.onActionBar(p, "message.celestialascent.station.not_chosen"), "it is chosen for free");
            CoreTests.eq(h, PerkOption.NONE, Perks.choice(helmet, 4), "nothing paid, nothing stored");
            bank.deposit(p.getUUID(), 1_000);
            h.assertTrue(StationTestKit.press(p, menu, StationButtons.rechoose(2, PerkOption.A)), "the bank pays stage II");
            CoreTests.eq(h, 0L, bank.balance(p.getUUID()), "1,000 from the bank");
            p.setGameMode(GameType.CREATIVE);
            h.assertTrue(StationTestKit.press(p, menu, StationButtons.rechoose(5, PerkOption.A)), "a creative player re-chooses stage V");
            h.assertTrue(Coins.countInventory(p) == 0 && bank.balance(p.getUUID()) == 0, "and pays nothing");
            CoreTests.eq(h, PerkOption.A, Perks.choice(helmet, 5), "stage V now A");
        } finally {
            bank.withdraw(p.getUUID(), bank.balance(p.getUUID()));
            be.items.clearContent();
            CoreTests.removePlayers(h, p);
        }
        h.succeed();
    }
}

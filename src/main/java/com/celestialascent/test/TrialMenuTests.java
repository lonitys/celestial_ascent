package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.ascension.AscensionAltar;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.core.ModConfig;
import com.celestialascent.economy.Coins;
import com.celestialascent.trial.Rush;
import com.celestialascent.trial.TrialAltarLayout;
import com.celestialascent.trial.TrialAltarMenu;
import com.celestialascent.trial.TrialProgress;
import com.celestialascent.trial.TrialRecords;
import com.celestialascent.trial.TrialRun;
import com.celestialascent.trial.TrialRuns;
import com.celestialascent.trial.TrialTimings;
import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/** The Trial Altar's menu (B2b decision G): what it shows a player, its round trip, its Start's checks; the screen's texts fit. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class TrialMenuTests {
    private TrialMenuTests() {}

    static final String DATA = "b2b_menu_data";

    /** The switch before {@link #menuDataForAPlayer} changed it, or null. */
    private static Boolean trialBefore;

    /**
     * The data for a player: locks and their conditions, caps, first wins, coins, best times, the switch, a run at the
     * altar; the extra data's round trip.
     */
    @GameTest(template = CoreTests.FLOOR, batch = DATA)
    public static void menuDataForAPlayer(GameTestHelper h) {
        MinecraftServer server = h.getLevel().getServer();
        TrialRecords.get(server).clear(Rush.STARS, AscensionTier.II);
        TrialTestKit.afterTest(h, () -> {
            TrialRecords.get(server).clear(Rush.STARS, AscensionTier.II);
            restoreTrial(h.getLevel());
        });
        GlobalPos altar = TrialTestKit.altar(h);
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 5.5));
        TrialTestKit.unlock(p, Rush.STARS, 0);
        TrialProgress.claimFirst(p, Rush.STARS, AscensionTier.II);
        TrialRecords.get(server).add(Rush.STARS, AscensionTier.II, 1234, List.of("Ann", "Bo"));
        TrialAltarMenu.Data data = TrialAltarMenu.Data.of(p, altar);
        h.assertTrue(data.enabled() && !data.running(), "on, no run at the altar");
        CoreTests.eq(h, Rush.values().length, data.rushes().size(), "every rush");
        h.assertFalse(data.rush(Rush.TITANS).unlocked(), "the Titans are locked");
        CoreTests.eq(h, Rush.TITANS.condition(), data.rush(Rush.TITANS).condition(), "with their condition");
        CoreTests.eq(h, Rush.GREAT.condition(), data.rush(Rush.GREAT).condition(), "the Great Rush's condition");
        h.assertTrue(data.rush(Rush.STARS).unlocked(), "the Stars are open");
        CoreTests.eq(h, 2, data.rush(Rush.STARS).cap(), "its cap: tier II (the kills)");
        CoreTests.eq(h, 1, data.rush(Rush.TITANS).cap(), "a rush never fought: tier I");
        CoreTests.eq(h, 1 << 2, data.rush(Rush.STARS).firstWins(), "its first win at II");
        CoreTests.eq(h, Rush.STARS.coins(), data.rush(Rush.STARS).coins(), "the coins a win pays");
        CoreTests.eq(h, Rush.GREAT.coins(), data.rush(Rush.GREAT).coins(), "the Great Rush's coins");
        CoreTests.eq(h, AscensionTier.MAX, data.rush(Rush.STARS).best().size(), "best times per tier");
        CoreTests.eq(h, List.of(new TrialRecords.Entry(1234, List.of("Ann", "Bo"))), data.rush(Rush.STARS).best().get(1), "tier II's best time");
        RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), h.getLevel().registryAccess());
        data.write(buf);
        CoreTests.eq(h, data, TrialAltarMenu.Data.read(buf), "the extra data's round trip");
        CoreTests.eq(h, 0, buf.readableBytes(), "read to its end");
        TrialRun fake = new TrialRun(UUID.randomUUID(), altar, Level.OVERWORLD, 999, new BlockPos(0, 101, 0), Rush.STARS, AscensionTier.I,
                TrialTimings.FAST, p.getUUID(), List.of(), List.of(p.getUUID()), 0);
        TrialRuns.get(server).add(fake);
        try {
            h.assertTrue(TrialAltarMenu.Data.of(p, altar).running(), "a run at the altar shows");
        } finally {
            TrialRuns.get(server).remove(fake); // the same tick: the flow never stepped it
        }
        trialBefore = ModConfig.ASCENSION_TRIAL_ENABLED.get();
        ModConfig.ASCENSION_TRIAL_ENABLED.set(false);
        h.assertFalse(TrialAltarMenu.Data.of(p, altar).enabled(), "the switch off shows");
        restoreTrial(h.getLevel());
        h.succeed();
    }

    /** The switch back as it was before the test (a server that runs with the Trial off keeps it off), however the test ended. */
    @AfterBatch(batch = DATA)
    public static void restoreTrial(ServerLevel level) {
        if (trialBefore != null) ModConfig.ASCENSION_TRIAL_ENABLED.set(trialBefore);
        trialBefore = null;
    }

    static final String CLICK = "b2b_menu_click";

    /** The switch back after {@link #startButtonIsCheckedAgain} (it switches the Trial off for one click), however it ended. */
    @AfterBatch(batch = CLICK)
    public static void restoreTrialAfterClick(ServerLevel level) {
        restoreTrial(level);
    }

    /**
     * Extra data laid out as Data.write lays it out, with these counts: rushes, tiers per rush, best times per tier, names
     * per time (the counts written as given, the entries after them as many).
     */
    static RegistryFriendlyByteBuf written(GameTestHelper h, int rushes, int tiers, int times, int names) {
        RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), h.getLevel().registryAccess());
        buf.writeBoolean(true);
        buf.writeBoolean(false);
        buf.writeVarInt(rushes);
        for (int r = 0; r < rushes; r++) {
            buf.writeBoolean(true);
            ComponentSerialization.STREAM_CODEC.encode(buf, Component.literal("open"));
            buf.writeVarInt(1);
            buf.writeVarInt(0);
            buf.writeVarLong(10);
            buf.writeVarInt(tiers);
            for (int t = 0; t < tiers; t++) {
                buf.writeVarInt(times);
                for (int k = 0; k < times; k++) {
                    buf.writeVarLong(100 + k);
                    buf.writeVarInt(names);
                    for (int m = 0; m < names; m++) buf.writeUtf("P" + m);
                }
            }
        }
        return buf;
    }

    /** Whether Data.read refuses the buffer with a DecoderException (anything else thrown fails the test). */
    static boolean refused(RegistryFriendlyByteBuf buf) {
        try {
            TrialAltarMenu.Data.read(buf);
            return false;
        } catch (DecoderException e) {
            return true;
        }
    }

    /**
     * Task 20 fix: Data.read checks every count before it reads on: the rushes are every rush, the tiers per rush every
     * tier, the best times per tier at most {@link TrialRecords#KEEP}, the names per time at most
     * {@link TrialAltarMenu.Data#MAX_NAMES} (none negative), so a corrupt buffer fails there, as a DecoderException, and not
     * later on a missing index. Data.write never writes more names than read takes.
     */
    @GameTest(template = CoreTests.FLOOR, batch = TrialPureTests.PURE)
    public static void menuDataCountsCheckedOnRead(GameTestHelper h) {
        int rushes = Rush.values().length, tiers = AscensionTier.MAX, keep = TrialRecords.KEEP, names = TrialAltarMenu.Data.MAX_NAMES;
        RegistryFriendlyByteBuf full = written(h, rushes, tiers, keep, names);
        TrialAltarMenu.Data most = TrialAltarMenu.Data.read(full);
        CoreTests.eq(h, 0, full.readableBytes(), "the most a buffer holds reads to its end");
        CoreTests.eq(h, rushes, most.rushes().size(), "every rush");
        CoreTests.eq(h, names, most.rush(Rush.GREAT).best().get(tiers - 1).get(keep - 1).names().size(), "every name of the last time");
        h.assertTrue(refused(written(h, rushes - 1, tiers, 0, 0)), "a rush missing");
        h.assertTrue(refused(written(h, rushes + 1, tiers, 0, 0)), "a rush too many");
        h.assertTrue(refused(written(h, -1, tiers, 0, 0)), "a negative rush count");
        h.assertTrue(refused(written(h, rushes, tiers - 1, 0, 0)), "a tier missing");
        h.assertTrue(refused(written(h, rushes, tiers + 1, 0, 0)), "a tier too many");
        h.assertTrue(refused(written(h, rushes, tiers, keep + 1, 1)), "a best time too many");
        h.assertTrue(refused(written(h, rushes, tiers, -1, 1)), "a negative count of times");
        h.assertTrue(refused(written(h, rushes, tiers, 1, names + 1)), "a name too many");
        h.assertTrue(refused(written(h, rushes, tiers, 1, -1)), "a negative count of names");
        List<String> crowd = new ArrayList<>();
        for (int m = 0; m < names + 3; m++) crowd.add("W" + m);
        List<TrialAltarMenu.RushInfo> infos = new ArrayList<>();
        for (Rush r : Rush.values()) {
            List<List<TrialRecords.Entry>> best = new ArrayList<>();
            for (AscensionTier t : AscensionTier.values()) best.add(t == AscensionTier.I ? List.of(new TrialRecords.Entry(50, crowd)) : List.of());
            infos.add(new TrialAltarMenu.RushInfo(true, r.condition(), 1, 0, r.coins(), best));
        }
        RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), h.getLevel().registryAccess());
        new TrialAltarMenu.Data(true, false, infos).write(buf);
        TrialAltarMenu.Data back = TrialAltarMenu.Data.read(buf);
        CoreTests.eq(h, crowd.subList(0, names), back.rush(Rush.TITANS).best().get(0).get(0).names(), "a crowd of winners written as the first MAX_NAMES");
        CoreTests.eq(h, 0, buf.readableBytes(), "and read to its end");
        h.succeed();
    }

    /**
     * clickMenuButton (decision G): out-of-range ids, a locked rush, a tier above the cap, a missing cost, the Trial
     * switched off (Task 20 fix) refused on the action bar with the menu kept and nothing paid; a valid one starts and
     * closes the menu; then another player's Start at the same altar is refused, a run being there (Task 20 fix).
     */
    @GameTest(template = CoreTests.FLOOR, batch = CLICK, timeoutTicks = 100)
    public static void startButtonIsCheckedAgain(GameTestHelper h) {
        GlobalPos altar = TrialTestKit.altar(h);
        TrialTestKit.afterTest(h, () -> { // whatever click starts a run (pass or fail): it goes with the test's end
            TrialRun r = TrialRuns.get(h.getLevel().getServer()).at(altar);
            if (r != null) TrialTestKit.endRun(h, r);
        });
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 5.5));
        TrialTestKit.unlock(p, Rush.STARS, 0);
        TrialAltarMenu menu = new TrialAltarMenu(1, TrialAltarMenu.Data.of(p, altar), altar, h.getLevel(),
                TrialTestKit.grid(TrialTestKit.K_MENU), TrialTimings.FAST);
        p.containerMenu = menu;
        h.assertFalse(menu.clickMenuButton(p, -1) || menu.clickMenuButton(p, Rush.values().length * TrialAltarMenu.BUTTONS)
                || menu.clickMenuButton(p, TrialAltarMenu.BUTTONS * Rush.STARS.ordinal())
                || menu.clickMenuButton(p, TrialAltarMenu.BUTTONS * Rush.STARS.ordinal() + AscensionTier.MAX + 1), "ids out of range (tier 0 or 6) do nothing");
        h.assertFalse(menu.clickMenuButton(p, TrialAltarMenu.button(Rush.TITANS, AscensionTier.I)), "a locked rush");
        h.assertTrue(Bosses2Tests.received(p, "trial.celestialascent.refuse.locked"), "refused as locked");
        h.assertFalse(menu.clickMenuButton(p, TrialAltarMenu.button(Rush.STARS, AscensionTier.III)), "a tier above the cap");
        h.assertTrue(Bosses2Tests.received(p, "trial.celestialascent.refuse.tier"), "refused for its tier");
        h.assertFalse(menu.clickMenuButton(p, TrialAltarMenu.button(Rush.STARS, AscensionTier.I)), "no seals");
        h.assertTrue(Bosses2Tests.received(p, "trial.celestialascent.refuse.missing"), "refused for what is missing");
        h.assertTrue(p.containerMenu == menu, "a refusal keeps the menu open");
        h.assertTrue(TrialRuns.get(h.getLevel().getServer()).at(altar) == null, "no run yet");
        TrialTestKit.seals(p, 3);
        boolean startedWhileOff;
        trialBefore = ModConfig.ASCENSION_TRIAL_ENABLED.get();
        try {
            ModConfig.ASCENSION_TRIAL_ENABLED.set(false);
            startedWhileOff = menu.clickMenuButton(p, TrialAltarMenu.button(Rush.STARS, AscensionTier.I));
        } finally {
            restoreTrial(h.getLevel());
        }
        h.assertFalse(startedWhileOff, "the Trial switched off: no start, though paid for");
        h.assertTrue(Bosses2Tests.received(p, "trial.celestialascent.refuse.off"), "refused: the Trial is off");
        h.assertTrue(p.containerMenu == menu, "the menu kept open");
        CoreTests.eq(h, 3, AscensionAltar.seals(p), "nothing paid while off");
        h.assertTrue(TrialRuns.get(h.getLevel().getServer()).at(altar) == null, "no run while off");
        h.assertTrue(menu.clickMenuButton(p, TrialAltarMenu.button(Rush.STARS, AscensionTier.I)), "paid: it starts");
        TrialRun run = TrialRuns.get(h.getLevel().getServer()).at(altar);
        h.assertTrue(run != null && run.rush() == Rush.STARS && run.tier() == AscensionTier.I, "the run of that rush and tier");
        h.assertTrue(run.isActive(p.getUUID()), "with its starter");
        CoreTests.eq(h, 0, AscensionAltar.seals(p), "its seals paid");
        h.assertTrue(p.containerMenu == p.inventoryMenu, "the menu closed");
        // Another player comes to the altar after the start (so the roster did not take them) and could pay for the same run.
        ServerPlayer q = TrialTestKit.playerOnFloor(h, new Vec3(9.5, 2, 5.5));
        TrialTestKit.unlock(q, Rush.STARS, 0);
        TrialTestKit.seals(q, 3);
        TrialAltarMenu other = new TrialAltarMenu(2, TrialAltarMenu.Data.of(q, altar), altar, h.getLevel(),
                TrialTestKit.grid(TrialTestKit.K_MENU), TrialTimings.FAST);
        q.containerMenu = other;
        h.assertFalse(other.clickMenuButton(q, TrialAltarMenu.button(Rush.STARS, AscensionTier.I)), "a run at this altar: no second start");
        h.assertTrue(Bosses2Tests.received(q, "trial.celestialascent.refuse.running"), "refused: a run is going here");
        h.assertTrue(q.containerMenu == other, "the menu kept open");
        CoreTests.eq(h, 3, AscensionAltar.seals(q), "nothing paid");
        h.assertTrue(TrialRuns.get(h.getLevel().getServer()).at(altar) == run && !run.roster().contains(q.getUUID()), "the first run alone at the altar, without them");
        h.succeed();
    }

    /**
     * Amendment: a starter who is a spectator or dead is refused, nothing paid; so is one who walked away from the altar or
     * whose altar is gone (the menu is no longer valid): the run starts only from beside a standing altar.
     */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_menu_refuse", timeoutTicks = 100)
    public static void startRefusedForASpectatorTheDeadAndTheAway(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        GlobalPos altar = TrialTestKit.altar(h);
        TrialTestKit.afterTest(h, () -> { // a run a broken check let start goes with the test's end
            TrialRun r = TrialRuns.get(level.getServer()).at(altar);
            if (r != null) TrialTestKit.endRun(h, r);
        });
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 5.5));
        TrialTestKit.unlock(p, Rush.STARS, 0);
        TrialTestKit.seals(p, 3);
        TrialAltarMenu menu = new TrialAltarMenu(1, TrialAltarMenu.Data.of(p, altar), altar, level,
                TrialTestKit.grid(TrialTestKit.K_MENU_REFUSE), TrialTimings.FAST);
        p.containerMenu = menu;
        int stars = TrialAltarMenu.button(Rush.STARS, AscensionTier.I);
        p.setGameMode(GameType.SPECTATOR);
        h.assertFalse(menu.clickMenuButton(p, stars), "a spectator cannot start");
        h.assertTrue(Bosses2Tests.received(p, "trial.celestialascent.refuse.dead_or_spectating"), "refused as a spectator");
        p.setGameMode(GameType.SURVIVAL);
        p.moveTo(h.absoluteVec(new Vec3(8.5, 2, 18.5))); // 10 blocks from the altar
        h.assertFalse(menu.stillValid(p), "walked away: the menu is no longer valid");
        h.assertFalse(menu.clickMenuButton(p, stars), "nor does its Start");
        h.assertTrue(Bosses2Tests.received(p, "trial.celestialascent.refuse.away"), "refused as away");
        p.moveTo(h.absoluteVec(new Vec3(8.5, 2, 5.5)));
        h.assertTrue(menu.stillValid(p), "back beside it: valid again");
        h.setBlock(new BlockPos(8, 2, 8), Blocks.AIR);
        h.assertFalse(menu.stillValid(p) || menu.clickMenuButton(p, stars), "the altar gone: no start");
        TrialTestKit.altar(h);
        CoreTests.eq(h, 3, AscensionAltar.seals(p), "nothing paid so far");
        p.getInventory().clearContent(); // nothing to drop: the death is the test's, outside a run
        p.hurt(p.damageSources().genericKill(), Float.MAX_VALUE);
        h.assertTrue(p.isDeadOrDying(), "the player died");
        h.assertFalse(menu.clickMenuButton(p, stars), "the dead cannot start");
        CoreTests.eq(h, 2, TrialTestKit.receivedCount(p, "trial.celestialascent.refuse.dead_or_spectating"), "refused as dead (the second such line)");
        h.assertTrue(TrialRuns.get(level.getServer()).at(altar) == null, "no run started");
        h.succeed();
    }

    /**
     * A right-click on the altar opens its menu, at that altar; the client gets the opener's data as the menu's extra data
     * (read back from the payload sent, as the client's menu reads it).
     */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_menu_open")
    public static void altarOpensItsMenu(GameTestHelper h) {
        GlobalPos altar = TrialTestKit.altar(h);
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 6.5));
        TrialTestKit.unlock(p, Rush.STARS, 0);
        TrialTestKit.acceptsMenuData(p);
        h.getLevel().getBlockState(altar.pos()).useWithoutItem(h.getLevel(), p,
                new BlockHitResult(Vec3.atCenterOf(altar.pos()), Direction.UP, altar.pos(), false));
        h.assertTrue(p.containerMenu instanceof TrialAltarMenu m && altar.equals(m.altar()), "its menu, at this altar");
        TrialAltarMenu menu = (TrialAltarMenu) p.containerMenu;
        CoreTests.eq(h, TrialAltarMenu.Data.of(p, altar), menu.data, "the opener's data");
        RegistryFriendlyByteBuf sent = TrialTestKit.menuDataSent(h, p, menu.containerId);
        h.assertTrue(sent != null, "the menu's extra data sent");
        TrialAltarMenu client = TrialAltarMenu.client(menu.containerId, p.getInventory(), sent);
        CoreTests.eq(h, menu.data, client.data, "the client's menu reads the same data");
        h.assertTrue(client.altar() == null, "the client's menu knows no altar");
        h.assertTrue(client.data.rush(Rush.STARS).unlocked() && !client.data.rush(Rush.TITANS).unlocked(), "the opener's locks");
        p.closeContainer();
        h.succeed();
    }

    /**
     * Every text of the altar's screen fits its place in English and German (the default font, {@link FontWidths}): every
     * line the screen draws, its widest case each (the Great Rush's tier V cost, each rush's first-win line, the Great
     * Rush's tier V win, a 13-letter winner); and the screen's places themselves stack inside the texture's insets. Task 21
     * fix: the cost, first-win, each-win and best-time lines are composed by the same helpers the screen uses
     * ({@link TrialAltarLayout#costLine} and the others); a best time's names end with "…" where they would run past the
     * column (a 16-letter name, a 5-way tie of long names), and so does any line the screen has to cut.
     */
    @GameTest(template = CoreTests.FLOOR, batch = TrialPureTests.PURE)
    public static void trialScreenTextsFit(GameTestHelper h) {
        for (String lang : List.of("en_us", "de_de")) {
            Map<String, String> text = GuideTests.langFile(lang);
            h.assertTrue(text.containsKey("trial.celestialascent.menu.start"), lang + " has the screen's texts (run runData?)");
            String title = text.get("container.celestialascent.trial_altar");
            h.assertTrue(FontWidths.width(title) <= TrialAltarLayout.WIDTH - 2 * TrialAltarLayout.LEFT_X, lang + " the title: " + title);
            int small = TrialAltarLayout.smallTextWidth();
            for (Rush r : Rush.values()) {
                String name = text.get("trial.celestialascent.rush." + r.key());
                h.assertTrue(FontWidths.width(name) <= TrialAltarLayout.rushTextWidth(), lang + " \"" + name + "\" (" + FontWidths.width(name) + " px) fits its button");
                String condition = text.get("trial.celestialascent.rush." + r.key() + ".condition");
                h.assertTrue(FontWidths.lines(condition, small) <= TrialAltarLayout.CONDITION_LINES, lang + " a locked rush's condition in the cost's place: " + condition);
            }
            for (AscensionTier t : AscensionTier.values()) {
                String line = t == AscensionTier.I ? String.format(Locale.ROOT, text.get("ascension.celestialascent.tier_plain"), t.roman())
                        : String.format(Locale.ROOT, text.get("ascension.celestialascent.tier_line"), t.roman(), text.get(t.nameKey()));
                h.assertTrue(FontWidths.width(line) <= TrialAltarLayout.tierTextWidth(), lang + " \"" + line + "\" fits between the arrows");
            }
            // The cost, the first win's and each win's lines as the screen composes them (TrialAltarLayout's helpers, Task 21 fix).
            TrialAltarLayout.Texts texts = (key, args) -> String.format(Locale.ROOT, text.get(key), args);
            String cost = TrialAltarLayout.costLine(texts, Rush.GREAT, AscensionTier.V);
            h.assertTrue(cost.contains(String.format(Locale.ROOT, text.get("trial.celestialascent.menu.each_splitters"), AscensionTier.V.splitters())),
                    lang + " the tier V cost names its splitters: " + cost);
            h.assertTrue(FontWidths.lines(cost, small) <= TrialAltarLayout.COST_LINES, lang + " the Great Rush's tier V cost: " + cost);
            for (Rush r : Rush.values()) {
                String first = TrialAltarLayout.firstLine(texts, r);
                h.assertTrue(first.contains(text.get("trial.celestialascent.rush." + r.key() + ".trophy")), lang + " the first win names its trophy: " + first);
                h.assertTrue(FontWidths.lines(first, small) <= TrialAltarLayout.FIRST_LINES, lang + " the first win's rewards: " + first);
            }
            String each = TrialAltarLayout.eachLine(texts, Rush.GREAT, AscensionTier.V, Rush.GREAT.coins());
            h.assertTrue(each.contains(Coins.format(Rush.GREAT.coins())), lang + " each win names its coins: " + each);
            h.assertTrue(FontWidths.lines(each, small) <= TrialAltarLayout.EACH_LINES, lang + " each win's rewards: " + each);
            String one = TrialAltarLayout.eachLine(texts, Rush.GREAT, AscensionTier.II, Rush.GREAT.coins());
            h.assertTrue(one.contains(text.get("trial.celestialascent.menu.each_splitter")), lang + " tier II: one splitter of each boss: " + one);
            h.assertTrue(FontWidths.lines(one, small) <= TrialAltarLayout.EACH_LINES, lang + " each win's rewards with one splitter: " + one);
            CoreTests.eq(h, String.format(Locale.ROOT, text.get("trial.celestialascent.menu.each"), Coins.format(Rush.GREAT.coins())),
                    TrialAltarLayout.eachLine(texts, Rush.GREAT, AscensionTier.I, Rush.GREAT.coins()), lang + " tier I: the coins alone");
            // A best time's line: its names end with "…" where they would run past the column (a 16-letter name, a 5-way tie).
            String time = String.format(Locale.ROOT, text.get("trial.celestialascent.time"), 75, "00", 0);
            String best = TrialAltarLayout.bestLine(texts, TrialRecords.KEEP, time, List.of("Steve_Builder"), small, FontWidths::width);
            CoreTests.eq(h, String.format(Locale.ROOT, text.get("trial.celestialascent.menu.best_line"), TrialRecords.KEEP, time, "Steve_Builder"), best,
                    lang + " a best time with a 13-letter name, whole");
            h.assertTrue(FontWidths.width(best) <= small, lang + " a best time with a 13-letter name on one line: " + best);
            String longest = "WWWWWWWWWWWWWWWW"; // 16 letters, the longest a name has, of the widest letter
            String sixteen = TrialAltarLayout.bestLine(texts, TrialRecords.KEEP, time, List.of(longest), small, FontWidths::width);
            h.assertTrue(FontWidths.width(sixteen) <= small, lang + " a 16-letter name fits the column: " + sixteen + " (" + FontWidths.width(sixteen) + " px)");
            h.assertTrue(sixteen.endsWith(longest) || sixteen.endsWith(TrialAltarLayout.ELLIPSIS), lang + " whole, or cut with \"…\": " + sixteen);
            List<String> tie = List.of("Kai_the_Wanderer", "Lena_Sternfeuer1", "Mo", "Ilse_Wolkenreich", "Johanna_Brightwa");
            String five = TrialAltarLayout.bestLine(texts, TrialRecords.KEEP, time, tie, small, FontWidths::width);
            h.assertTrue(FontWidths.width(five) <= small, lang + " a 5-way tie fits the column: " + five + " (" + FontWidths.width(five) + " px)");
            h.assertTrue(five.endsWith(TrialAltarLayout.ELLIPSIS), lang + " its names end with \"…\": " + five);
            h.assertTrue(five.startsWith(String.format(Locale.ROOT, text.get("trial.celestialascent.menu.best_line"), TrialRecords.KEEP, time, "Kai")),
                    lang + " the rank, the time and the first name kept: " + five);
            h.assertFalse(five.contains(", " + TrialAltarLayout.ELLIPSIS) || five.contains(" " + TrialAltarLayout.ELLIPSIS), lang + " no comma or space before \"…\": " + five);
            for (AscensionTier t : AscensionTier.values()) {
                String heading = String.format(Locale.ROOT, text.get("trial.celestialascent.menu.best"),
                        String.format(Locale.ROOT, text.get("ascension.celestialascent.tier_plain"), t.roman()));
                h.assertTrue(FontWidths.lines(heading, small) == 1, lang + " the best times' heading on one line: " + heading);
            }
            String none = text.get("trial.celestialascent.menu.best_none");
            h.assertTrue(FontWidths.lines(none, small) == 1, lang + " no time yet, on one line: " + none);
            String done = text.get("trial.celestialascent.menu.first_done");
            h.assertTrue(FontWidths.lines(done, small) <= TrialAltarLayout.FIRST_LINES, lang + " a first win already had: " + done);
            String off = text.get("trial.celestialascent.menu.off");
            h.assertTrue(FontWidths.lines(off, small) <= TrialAltarLayout.OFF_LINES, lang + " the Trial off: " + off);
            String running = text.get("trial.celestialascent.menu.running");
            h.assertTrue(FontWidths.width(running) <= TrialAltarLayout.wideTextWidth(), lang + " a run going here, across the screen: " + running);
            String start = text.get("trial.celestialascent.menu.start");
            h.assertTrue(FontWidths.width(start) <= TrialAltarLayout.START_W - 8, lang + " the Start button's text: " + start);
        }
        // The screen's overflow mark (Task 21 fix): a text too long for its room ends with "…" inside it; one that fits stays whole.
        String sentence = "The quick brown fox jumps over the lazy dog, again and again";
        String cut = TrialAltarLayout.fit(sentence, 100, FontWidths::width);
        h.assertTrue(cut.endsWith(TrialAltarLayout.ELLIPSIS) && FontWidths.width(cut) <= 100 && FontWidths.width(cut) > 100 - 2 * FontWidths.width("W"),
                "an overflowing line cut with \"…\", as much of it kept as fits: " + cut + " (" + FontWidths.width(cut) + " px)");
        CoreTests.eq(h, "Kai, Lena…", TrialAltarLayout.cut("Kai, Lena, Mo", FontWidths.width("Kai, Lena, M") - 1, FontWidths::width), "no comma before \"…\"");
        CoreTests.eq(h, sentence, TrialAltarLayout.fit(sentence, FontWidths.width(sentence), FontWidths::width), "a line that fits stays whole");
        h.assertTrue(TrialAltarLayout.cut("Kai", FontWidths.width("Kai"), FontWidths::width).endsWith(TrialAltarLayout.ELLIPSIS)
                && FontWidths.width(TrialAltarLayout.cut("Kai", FontWidths.width("Kai"), FontWidths::width)) <= FontWidths.width("Kai"),
                "the last line shown of a longer text always ends with \"…\", inside its room");
        // The places stack inside the texture's insets: the left column's blocks one under another, the right column's
        // lines, the running line between the insets and Start, Start above the bottom trim.
        int column = TrialAltarLayout.COLUMN_BOTTOM;
        h.assertTrue(TrialAltarLayout.bottom(TrialAltarLayout.TEXT_Y, Math.max(TrialAltarLayout.COST_LINES, TrialAltarLayout.CONDITION_LINES))
                < TrialAltarLayout.firstY(), "the cost (or a locked rush's condition) ends above the first win's rewards");
        h.assertTrue(TrialAltarLayout.bottom(TrialAltarLayout.firstY(), TrialAltarLayout.FIRST_LINES) < TrialAltarLayout.eachY(),
                "the first win's rewards end above each win's");
        h.assertTrue(TrialAltarLayout.bottom(TrialAltarLayout.eachY(), TrialAltarLayout.EACH_LINES) <= column, "each win's rewards end inside the column");
        h.assertTrue(TrialAltarLayout.bottom(TrialAltarLayout.TEXT_Y, TrialAltarLayout.OFF_LINES) <= column, "the Trial-off line inside the column");
        h.assertTrue(TrialAltarLayout.bottom(TrialAltarLayout.bestY(TrialRecords.KEEP - 1), 1) <= column, "the fifth best time inside the column");
        h.assertTrue(TrialAltarLayout.runningY() > column + 1 && TrialAltarLayout.bottom(TrialAltarLayout.runningY(), 1) < TrialAltarLayout.START_Y,
                "the running line between the columns' insets and Start");
        h.assertTrue(TrialAltarLayout.START_Y + TrialAltarLayout.START_H <= TrialAltarLayout.HEIGHT - 6, "Start above the bottom trim");
        h.assertTrue(TrialAltarLayout.rushY(Rush.GREAT) + TrialAltarLayout.RUSH_H < TrialAltarLayout.TIER_Y
                && TrialAltarLayout.TIER_Y + TrialAltarLayout.ARROW_H < TrialAltarLayout.TEXT_Y - 3, "the rushes, the tier row and the columns one under another");
        h.succeed();
    }
}

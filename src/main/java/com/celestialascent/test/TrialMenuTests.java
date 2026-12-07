package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.ascension.AscensionAltar;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.core.ModConfig;
import com.celestialascent.trial.Rush;
import com.celestialascent.trial.TrialAltarMenu;
import com.celestialascent.trial.TrialProgress;
import com.celestialascent.trial.TrialRecords;
import com.celestialascent.trial.TrialRun;
import com.celestialascent.trial.TrialRuns;
import com.celestialascent.trial.TrialTimings;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.RegistryFriendlyByteBuf;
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

import java.util.List;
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

    /**
     * clickMenuButton (decision G): out-of-range ids, a locked rush, a tier above the cap, a missing cost refused on the
     * action bar with the menu kept; a valid one starts and closes the menu.
     */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_menu_click", timeoutTicks = 100)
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
        h.assertTrue(menu.clickMenuButton(p, TrialAltarMenu.button(Rush.STARS, AscensionTier.I)), "paid: it starts");
        TrialRun run = TrialRuns.get(h.getLevel().getServer()).at(altar);
        h.assertTrue(run != null && run.rush() == Rush.STARS && run.tier() == AscensionTier.I, "the run of that rush and tier");
        h.assertTrue(run.isActive(p.getUUID()), "with its starter");
        CoreTests.eq(h, 0, AscensionAltar.seals(p), "its seals paid");
        h.assertTrue(p.containerMenu == p.inventoryMenu, "the menu closed");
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
}

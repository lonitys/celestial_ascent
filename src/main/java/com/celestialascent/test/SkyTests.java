package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.abyss.Abyss;
import com.celestialascent.armor.ArmorSets;
import com.celestialascent.ascendant.FirstAscendant;
import com.celestialascent.ascendant.SkyBinding;
import com.celestialascent.trial.TrialFlow;
import com.celestialascent.trial.TrialRun;
import com.celestialascent.trial.TrialTimings;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.zenith.FallRescue;
import com.celestialascent.zenith.ZenithArena;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForgeMod;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/** B3a Task 9 (decision G): the bound sky and the fall rescue. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class SkyTests {
    private SkyTests() {}

    static final String SKY = "b3a_sky";

    /** A player in the full Ascendant set (its flight bonus applied as its tick would). */
    static void ascendantSet(ServerPlayer p) {
        p.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Abyss.ASC_HELMET.get()));
        p.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Abyss.ASC_CHESTPLATE.get()));
        p.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Abyss.ASC_LEGGINGS.get()));
        p.setItemSlot(EquipmentSlot.FEET, new ItemStack(Abyss.ASC_BOOTS.get()));
        ArmorSets.syncBonuses(p);
    }

    static boolean mayFly(ServerPlayer p) {
        return p.getAttributeValue(NeoForgeMod.CREATIVE_FLIGHT) > 0;
    }

    /** Arriving in the arena binds the sky: the Ascendant set's flight is off, a flight is stopped, the player is told once. */
    @GameTest(template = CoreTests.FLOOR, batch = SKY, timeoutTicks = 100)
    public static void boundOnArrival(GameTestHelper h) {
        GlobalPos altar = TrialTestKit.ascensionAltar(h);
        ServerPlayer p = ZenithTestKit.worthy(h, new Vec3(8.5, 2, 6.5), 0);
        ServerPlayer creative = ZenithTestKit.worthy(h, new Vec3(6.5, 2, 6.5), 0);
        ascendantSet(p);
        h.assertTrue(mayFly(p), "the Ascendant set flies");
        TrialRun run = TrialTestKit.zenithRun(h, TrialTestKit.K_SKY_BOUND, altar, AscensionTier.I, TrialTimings.ZENITH_FAST, List.of(), p, creative);
        creative.setGameMode(GameType.CREATIVE);
        p.getAbilities().flying = true;
        SkyBinding.tick(p);
        SkyBinding.tick(creative);
        h.assertTrue(SkyBinding.bound(p), "bound in the arena");
        h.assertFalse(mayFly(p), "the set's flight is off");
        h.assertFalse(p.getAbilities().flying, "the flight stopped");
        h.assertTrue(Bosses2Tests.received(p, "message.celestialascent.zenith.sky_bound"), "told so");
        SkyBinding.tick(p);
        h.assertTrue(SkyBinding.bound(p), "a second tick changes nothing");
        h.assertFalse(SkyBinding.bound(creative), "creative players are never bound");
        h.assertTrue(creative.getAttribute(NeoForgeMod.CREATIVE_FLIGHT).getModifier(SkyBinding.MODIFIER) == null, "and carry no modifier");
        CoreTests.removePlayers(h, p, creative);
        h.succeed();
    }

    /** Leaving the arena, leaving the run and his stage 5 each release the sky at the next tick. */
    @GameTest(template = CoreTests.FLOOR, batch = SKY, timeoutTicks = 200)
    public static void releasedOnEveryWayOut(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        GlobalPos altar = TrialTestKit.ascensionAltar(h);
        ServerPlayer p = ZenithTestKit.worthy(h, new Vec3(8.5, 2, 6.5), 0);
        ServerPlayer q = ZenithTestKit.worthy(h, new Vec3(6.5, 2, 6.5), 0);
        ascendantSet(p);
        ascendantSet(q);
        TrialRun run = ZenithTestKit.throneRun(h, TrialTestKit.K_SKY_RELEASED, altar, List.of(), p, q);
        Vec3 in = p.position();
        SkyBinding.tick(p);
        h.assertFalse(mayFly(p), "bound");
        p.teleportTo(level, in.x + 60, in.y, in.z, 0, 0);
        SkyBinding.tick(p);
        h.assertTrue(mayFly(p), "out of the box: free");
        p.teleportTo(level, in.x, in.y, in.z, 0, 0);
        SkyBinding.tick(p);
        h.assertFalse(mayFly(p), "back in: bound again");
        TrialFlow.leave(p, false);
        SkyBinding.tick(p);
        h.assertTrue(mayFly(p), "out of the run: free");
        boolean[] checked = {false};
        h.onEachTick(() -> {
            FirstAscendant k = ZenithTestKit.knight(h, run);
            if (checked[0] || k == null) return;
            checked[0] = true;
            SkyBinding.tick(q);
            h.assertFalse(mayFly(q), "bound while he fights in his realms");
            CompoundTag t = k.saveWithoutId(new CompoundTag());
            t.putInt("Phase", FirstAscendant.ASCENDED);
            k.load(t);
            SkyBinding.tick(q);
            h.assertTrue(mayFly(q), "his stage 5 frees the sky (B3b)");
        });
        h.succeedWhen(() -> h.assertTrue(checked[0], "the knight came"));
    }

    /** Below the floor - 12 a player lands on the central island's floor and pays a fifth of their health. */
    @GameTest(template = CoreTests.FLOOR, batch = SKY, timeoutTicks = 200)
    public static void fallRescueLandsOnTheFloor(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        GlobalPos altar = TrialTestKit.ascensionAltar(h);
        ServerPlayer p = ZenithTestKit.worthy(h, new Vec3(8.5, 2, 6.5), 0);
        TrialRun run = ZenithTestKit.throneRun(h, TrialTestKit.K_RESCUE, altar, List.of(), p);
        BlockPos c = run.centre();
        p.teleportTo(level, c.getX() + 12.5, c.getY() - 14, c.getZ() + 3.5, 0, 0);
        p.fallDistance = 14;
        h.succeedWhen(() -> {
            h.assertTrue(p.tickCount > 60, "past the test player's own 60 unhurtable ticks");
            h.assertTrue(FallRescue.tick(p), "rescued");
            CoreTests.eq(h, (double) c.getY(), p.getY(), "standing on the floor's top");
            h.assertTrue(Math.hypot(p.getX() - c.getX() - 0.5, p.getZ() - c.getZ() - 0.5) <= ZenithArena.CENTRAL_RADIUS, "on the central island");
            DifficultyWiringTests.near(h, 16, p.getHealth(), 1e-4, "a fifth of 20 health paid");
            CoreTests.eq(h, 0f, p.fallDistance, "no fall damage carried");
        });
    }

    /** The rescue never kills, and a second fall within 10 ticks is not caught; after that it is, for no health left to pay. */
    @GameTest(template = CoreTests.FLOOR, batch = SKY, timeoutTicks = 200)
    public static void fallRescueNeverKillsAndNeverTwice(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        GlobalPos altar = TrialTestKit.ascensionAltar(h);
        ServerPlayer p = ZenithTestKit.worthy(h, new Vec3(8.5, 2, 6.5), 0);
        TrialRun run = ZenithTestKit.throneRun(h, TrialTestKit.K_RESCUE_NEVER_KILLS, altar, List.of(), p);
        BlockPos c = run.centre();
        long[] first = {-1};
        h.onEachTick(() -> {
            if (p.tickCount <= 60) return;
            long now = level.getGameTime();
            if (first[0] < 0) {
                p.setHealth(3);
                p.teleportTo(level, c.getX() + 0.5, c.getY() - 14, c.getZ() + 0.5, 0, 0);
                h.assertTrue(FallRescue.tick(p), "the first fall caught");
                DifficultyWiringTests.near(h, 1, p.getHealth(), 1e-4, "never below 1 health");
                p.teleportTo(level, c.getX() + 0.5, c.getY() - 14, c.getZ() + 0.5, 0, 0);
                h.assertFalse(FallRescue.tick(p), "not twice within 10 ticks");
                first[0] = now;
            } else if (now - first[0] == FallRescue.GUARD + 1) {
                h.assertTrue(FallRescue.tick(p), "caught again after the guard");
                h.assertTrue(p.isAlive(), "alive");
                DifficultyWiringTests.near(h, 1, p.getHealth(), 1e-4, "nothing left to pay");
                h.succeed();
            }
        });
    }

    /** A rescued player is still in the run after the run's step; one who falls out of the box unrescued is out of it. */
    @GameTest(template = CoreTests.FLOOR, batch = SKY, timeoutTicks = 200)
    public static void rescuedPlayerStaysInTheRun(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        GlobalPos altar = TrialTestKit.ascensionAltar(h);
        ServerPlayer p = ZenithTestKit.worthy(h, new Vec3(8.5, 2, 6.5), 0);
        ServerPlayer q = ZenithTestKit.worthy(h, new Vec3(6.5, 2, 6.5), 0);
        TrialRun run = ZenithTestKit.throneRun(h, TrialTestKit.K_RESCUE_STAYS, altar, List.of(), p, q);
        BlockPos c = run.centre();
        h.succeedWhen(() -> {
            h.assertTrue(p.tickCount > 60 && run.phase() == TrialRun.Phase.FIGHT, "the fight is on");
            p.teleportTo(level, c.getX() + 0.5, c.getY() - ZenithArena.RESCUE_BELOW - 2, c.getZ() + 0.5, 0, 0);
            q.teleportTo(level, c.getX() + 0.5, c.getY() - ZenithArena.BOX_BELOW - 2, c.getZ() + 0.5, 0, 0);
            FallRescue.tick(p); // the player tick (PlayerTickEvent.Pre) comes before the run's step (ServerTickEvent.Post)
            TrialFlow.tick(level.getServer());
            h.assertTrue(run.isActive(p.getUUID()), "the rescued player is still in the run");
            h.assertFalse(run.isActive(q.getUUID()), "one below the box is out of it");
        });
    }

    /** The geometry: the rescue line lies inside the box and below the floor; outside every run nothing is rescued. */
    @GameTest(template = CoreTests.FLOOR, batch = SKY)
    public static void theRescueLineLiesInsideTheBox(GameTestHelper h) {
        BlockPos c = new BlockPos(0, 101, 0);
        double line = c.getY() - ZenithArena.RESCUE_BELOW;
        h.assertTrue(ZenithArena.box(c).minY < line, "the box reaches below the rescue line");
        CoreTests.eq(h, 12.0, (c.getY() - 1) - line, "the line is the floor - 12");
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 6.5));
        Vec3 at = p.position().add(0, -30, 0);
        p.teleportTo(h.getLevel(), at.x, at.y, at.z, 0, 0);
        h.assertFalse(FallRescue.tick(p), "no run, not the Zenith: nothing happens");
        CoreTests.eq(h, at, p.position(), "the player stays");
        CoreTests.removePlayers(h, p);
        h.succeed();
    }
}

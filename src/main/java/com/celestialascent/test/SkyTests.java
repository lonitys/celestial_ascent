package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.abyss.Abyss;
import com.celestialascent.armor.ArmorSets;
import com.celestialascent.ascendant.FirstAscendant;
import com.celestialascent.ascendant.SkyBinding;
import com.celestialascent.ascendant.finale.FinaleEdge;
import com.celestialascent.boss.BossScene;
import com.celestialascent.trial.TrialArena;
import com.celestialascent.trial.TrialFlow;
import com.celestialascent.trial.TrialRun;
import com.celestialascent.trial.TrialTimings;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.zenith.FallRescue;
import com.celestialascent.zenith.ZenithArena;
import com.celestialascent.zenith.ZenithFallDamage;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.NeoForgeMod;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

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

    /** The player whose {@code zenith_fall} {@link #LATE_SCALING} multiplies (only while it is on the bus). */
    private static volatile UUID scaled;
    /**
     * Another mod's scaling that listens after the clamp (the lowest priority, registered later than ZenithEvents): it
     * multiplies a {@code zenith_fall} on {@link #scaled} by 1000 after ZenithEvents.neverKills held it. One instance, so
     * the bus can unregister it.
     */
    private static final Consumer<LivingDamageEvent.Pre> LATE_SCALING = e -> {
        if (e.getSource().is(ZenithFallDamage.TYPE) && e.getEntity().getUUID().equals(scaled)) e.setNewDamage(e.getNewDamage() * 1000f);
    };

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
        AttributeInstance flight = p.getAttribute(NeoForgeMod.CREATIVE_FLIGHT);
        h.assertTrue(flight.getModifier(SkyBinding.MODIFIER) != null, "the binding's modifier is on");
        h.assertFalse(flight.save().getList("modifiers", Tag.TAG_COMPOUND).stream()
                .anyMatch(m -> SkyBinding.MODIFIER.toString().equals(((CompoundTag) m).getString("id"))), "and transient: never saved with the player");
        h.assertTrue(Bosses2Tests.received(p, "message.celestialascent.zenith.sky_bound"), "told so");
        SkyBinding.tick(p);
        h.assertTrue(SkyBinding.bound(p), "a second tick changes nothing");
        h.assertFalse(SkyBinding.bound(creative), "creative players are never bound");
        h.assertTrue(creative.getAttribute(NeoForgeMod.CREATIVE_FLIGHT).getModifier(SkyBinding.MODIFIER) == null, "and carry no modifier");
        CoreTests.removePlayers(h, p, creative);
        h.succeed();
    }

    /**
     * Leaving the arena, leaving the run, his sky freed at the break's beat and the fight's end (his death, then the return:
     * spec §2.5) each release the sky at the next tick; from his death on it stays free at every tick, through the return.
     * His aerial arena's edge holds through his DEATH scene too (no AI step runs in it, while the run's drop rule goes on):
     * a flier past it then is held on the 42 circle and pushed back.
     */
    @GameTest(template = CoreTests.FLOOR, batch = SKY, timeoutTicks = 400)
    public static void releasedOnEveryWayOut(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        GlobalPos altar = TrialTestKit.ascensionAltar(h);
        ServerPlayer p = ZenithTestKit.worthy(h, new Vec3(8.5, 2, 6.5), 0);
        ServerPlayer q = ZenithTestKit.worthy(h, new Vec3(6.5, 2, 6.5), 0);
        ascendantSet(p);
        ascendantSet(q);
        TrialRun run = ZenithTestKit.throneRun(h, TrialTestKit.K_SKY_RELEASED, altar, List.of(), p, q);
        BlockPos c = run.centre();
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
        boolean[] checked = {false}, returning = {false}, edged = {false};
        h.onEachTick(() -> {
            if (checked[0]) { // from his death on, at every tick: his death scene, the tick he is gone, the return
                SkyBinding.tick(q);
                h.assertTrue(mayFly(q), "free after his death (" + run.phase() + (ZenithTestKit.knight(h, run) == null ? ", he is gone)" : ", his death scene)"));
                if (!edged[0]) { // his death scene's first tick, the flier put 43 out the tick before
                    edged[0] = true;
                    FirstAscendant k = ZenithTestKit.knight(h, run);
                    h.assertTrue(k != null && k.isDeadOrDying(), "in his death scene");
                    double out = Math.hypot(q.getX() - (c.getX() + 0.5), q.getZ() - (c.getZ() + 0.5));
                    h.assertTrue(out <= FinaleEdge.EDGE_HOLD + 1e-6, "the edge holds through his death: the flier held at 42, not " + out);
                    h.assertTrue(q.getDeltaMovement().x <= -FinaleEdge.EDGE_PUSH + 1e-9, "and pushed back: " + q.getDeltaMovement());
                }
                if (run.phase() == TrialRun.Phase.RETURNING) returning[0] = true;
                return;
            }
            FirstAscendant k = ZenithTestKit.knight(h, run);
            if (k == null || k.tickCount < 1) return;
            checked[0] = true;
            SkyBinding.tick(q);
            h.assertFalse(mayFly(q), "bound while he fights in his realms");
            CompoundTag realms = k.saveWithoutId(new CompoundTag());
            CompoundTag t = realms.copy();
            t.putInt("Phase", FirstAscendant.ASCENDED);
            // Inside his break's scene, 40 of its 140 ticks run: before the sky's beat (100).
            t.putByte("Scene", (byte) BossScene.TRANSITION.ordinal());
            t.putInt("SceneTicks", FirstAscendant.BREAK_TICKS - 40);
            t.putInt("SceneLength", FirstAscendant.BREAK_TICKS);
            k.load(t);
            h.assertTrue(k.inTransition(), "loaded inside his break's scene");
            SkyBinding.tick(q);
            h.assertFalse(mayFly(q), "his break before its sky's beat: still bound");
            t.putBoolean("SkyFree", true);
            k.load(t);
            SkyBinding.tick(q);
            h.assertTrue(mayFly(q), "his break from its sky's beat on frees the sky");
            CompoundTag past = realms.copy(); // stage 5 outside his break: the ascended form, before his first AI step
            past.putInt("Phase", FirstAscendant.ASCENDED);
            past.putByte("Scene", (byte) BossScene.NONE.ordinal());
            past.putInt("SceneTicks", 0);
            k.load(past);
            h.assertFalse(k.inScene() || k.finale().skyFree(), "no scene, his form not yet completed by an AI step");
            SkyBinding.tick(q);
            h.assertTrue(mayFly(q), "his stage 5 outside his break frees the sky at once");
            k.load(realms);
            SkyBinding.tick(q);
            h.assertFalse(mayFly(q), "back in his realms: bound again");
            ZenithTestKit.defeat(k, q);
            h.assertTrue(k.isDeadOrDying(), "he fell in his ascended form");
            SkyBinding.tick(q);
            h.assertTrue(mayFly(q), "his death frees the sky at the next tick");
            q.getAbilities().flying = true; // the set's flight, his sky free: aloft 43 out, at rest
            q.teleportTo(level, c.getX() + 43.5, c.getY() + 10, c.getZ() + 0.5, 0, 0);
            q.setDeltaMovement(Vec3.ZERO);
        });
        h.succeedWhen(() -> {
            h.assertTrue(checked[0], "the knight came");
            h.assertTrue(returning[0], "the sky checked while the run returns");
        });
    }

    /** Below the floor - 12 a player lands on the floor right above where they fell (the final review's M6: island 2 there) and pays a fifth of their health. */
    @GameTest(template = CoreTests.FLOOR, batch = SKY, timeoutTicks = 200)
    public static void fallRescueLandsOnTheFloor(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        GlobalPos altar = TrialTestKit.ascensionAltar(h);
        ServerPlayer p = ZenithTestKit.worthy(h, new Vec3(8.5, 2, 6.5), 0);
        TrialRun run = ZenithTestKit.throneRun(h, TrialTestKit.K_RESCUE, altar, List.of(), p);
        BlockPos c = run.centre();
        p.teleportTo(level, c.getX() + 12.5, c.getY() - 14, c.getZ() + 3.5, 0, 0);
        p.fallDistance = 14;
        boolean[] done = {false};
        h.onEachTick(() -> {
            if (done[0] || p.tickCount <= 60) return; // past the test player's own 60 unhurtable ticks
            done[0] = true; // once: a failed check is reported as it is, not hidden by a retry from the floor
            h.assertTrue(FallRescue.tick(p), "rescued");
            CoreTests.eq(h, (double) c.getY(), p.getY(), "standing on the floor's top");
            CoreTests.eq(h, new Vec3(c.getX() + 12.5, c.getY(), c.getZ() + 3.5), p.position(), "right above where they fell");
            CoreTests.eq(h, 2, ZenithArena.island(12, 3), "on island 2");
            DifficultyWiringTests.near(h, 16, p.getHealth(), 1e-4, "a fifth of 20 health paid");
            CoreTests.eq(h, 0f, p.fallDistance, "no fall damage carried");
            h.succeed();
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
                // Amplified by anything (another mod's scaling), zenith_fall still stops at the last point
                // (ZenithEvents.neverKills); absorption counts as health, as it comes off after LivingDamageEvent.Pre.
                p.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 200, 0));
                p.setAbsorptionAmount(4);
                p.setHealth(3);
                DifficultyWiringTests.near(h, 4, p.getAbsorptionAmount(), 1e-4, "4 absorption to spend");
                p.invulnerableTime = 0;
                p.hurt(ZenithFallDamage.of(level), 1000f);
                h.assertTrue(p.isAlive(), "a thousandfold rescue cost never kills");
                DifficultyWiringTests.near(h, 1, p.getHealth(), 1e-4, "it stops at the last point");
                DifficultyWiringTests.near(h, 0, p.getAbsorptionAmount(), 1e-4, "the absorption spent first, as health");
                // A mod listening after the clamp outruns it: the Post backstop (ZenithEvents.neverKillsAfter) alone holds
                // the player at the last point.
                p.setHealth(3);
                p.invulnerableTime = 0;
                scaled = p.getUUID();
                NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, false, LivingDamageEvent.Pre.class, LATE_SCALING);
                try {
                    p.hurt(ZenithFallDamage.of(level), 2f);
                } finally {
                    NeoForge.EVENT_BUS.unregister(LATE_SCALING);
                    scaled = null;
                }
                h.assertTrue(p.isAlive(), "scaled past the clamp by a later listener, the fall still never kills");
                DifficultyWiringTests.near(h, 1, p.getHealth(), 1e-4, "the backstop sets the last point back");
                h.succeed();
            }
        });
    }

    /**
     * A rescued player stands on the floor and is still in the run after the run's step; one who falls out of the box
     * unrescued is out of it. The test calls the rescue before the run's step, as play does: that order itself
     * (PlayerTickEvent.Pre before ServerTickEvent.Post) is ZenithEvents' wiring, which mock players cannot exercise.
     */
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
            h.assertTrue(FallRescue.tick(p), "rescued"); // the player tick (PlayerTickEvent.Pre) comes before the run's step (ServerTickEvent.Post)
            CoreTests.eq(h, (double) c.getY(), p.getY(), "standing on the floor's top"); // this arena's C.y (the test grid's y, not the Zenith's FLOOR_TOP + 1)
            TrialFlow.tick(level.getServer());
            h.assertTrue(run.isActive(p.getUUID()), "the rescued player is still in the run");
            h.assertFalse(run.isActive(q.getUUID()), "one below the box is out of it");
        });
    }

    /**
     * The no-run fallback (in the Zenith dimension below the line; the test level stands in for it) takes only a player in
     * no run, neither creative nor spectator. A run's player below the line outside the box is left to the run, whose step
     * drops them with the "left the arena" line and returns them to the Ascension Altar; one in no run goes to their
     * respawn point; a creative one in no run stays where they explore.
     */
    @GameTest(template = CoreTests.FLOOR, batch = SKY, timeoutTicks = 100)
    public static void aRunPlayerOutsideTheBoxIsNotSentToSpawn(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        GlobalPos altar = TrialTestKit.ascensionAltar(h);
        ServerPlayer a = ZenithTestKit.worthy(h, new Vec3(8.5, 2, 6.5), 0);
        ServerPlayer b = ZenithTestKit.worthy(h, new Vec3(6.5, 2, 6.5), 0);
        ServerPlayer loner = TrialTestKit.playerOnFloor(h, new Vec3(4.5, 2, 6.5));
        ServerPlayer creative = TrialTestKit.playerOnFloor(h, new Vec3(2.5, 2, 6.5));
        creative.setGameMode(GameType.CREATIVE);
        BlockPos spawn = h.absolutePos(new BlockPos(3, 2, 3));
        loner.setRespawnPosition(level.dimension(), spawn, 0f, true, false); // forced, in this test's own area
        TrialRun run = TrialTestKit.zenithRun(h, TrialTestKit.K_RESCUE_FALLBACK, altar, AscensionTier.I, TrialTimings.ZENITH_FAST, List.of(), a, b);
        BlockPos c = run.centre();
        Vec3 under = new Vec3(c.getX() + 0.5, ZenithArena.FLOOR_TOP - ZenithArena.RESCUE_BELOW - 2, c.getZ() + 0.5); // below the fallback's line
        h.assertFalse(run.arena().inside(under), "the spot lies outside the run's box");
        for (ServerPlayer p : List.of(a, loner, creative)) p.teleportTo(level, under.x, under.y, under.z, 0, 0);
        ResourceKey<Level> zenith = level.dimension(); // the test level stands in for the Zenith dimension
        h.assertFalse(FallRescue.tick(a, zenith), "a run's player outside the box: not the fallback's");
        CoreTests.eq(h, under, a.position(), "left where they are, for the run");
        TrialFlow.tick(level.getServer()); // the run's step, as later in the same server tick
        h.assertFalse(run.isActive(a.getUUID()), "the run's step drops them");
        h.assertTrue(Bosses2Tests.received(a, "zenith.celestialascent.left_arena"), "told they left the arena");
        h.assertTrue(a.position().distanceTo(Vec3.atCenterOf(altar.pos())) < 4, "back beside the Ascension Altar: " + a.position());
        h.assertTrue(run.isActive(b.getUUID()), "the other player is still in the run");
        h.assertTrue(FallRescue.tick(loner, zenith), "one in no run: the fallback's");
        h.assertTrue(loner.position().distanceTo(Vec3.atBottomCenterOf(spawn)) < 0.5, "at their respawn point: " + loner.position());
        h.assertFalse(FallRescue.tick(creative, zenith), "a creative one in no run: not the fallback's");
        CoreTests.eq(h, under, creative.position(), "left where they explore");
        CoreTests.removePlayers(h, a, b, loner, creative);
        h.succeed();
    }

    /** The geometry: the rescue line lies inside the box and below the floor; outside every run nothing is rescued. */
    @GameTest(template = CoreTests.FLOOR, batch = SKY)
    public static void theRescueLineLiesInsideTheBox(GameTestHelper h) {
        BlockPos c = TrialArena.Grid.DEFAULT.centre(0);
        double line = c.getY() - ZenithArena.RESCUE_BELOW;
        h.assertTrue(ZenithArena.box(c).minY < line, "the box reaches below the rescue line");
        CoreTests.eq(h, 12.0, (c.getY() - 1) - line, "the line is the floor - 12");
        CoreTests.eq(h, line, (double) ZenithArena.FLOOR_TOP - ZenithArena.RESCUE_BELOW + 1, "the no-run fallback's line is the runs' line");
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 6.5));
        Vec3 at = p.position().add(0, -30, 0);
        p.teleportTo(h.getLevel(), at.x, at.y, at.z, 0, 0);
        h.assertFalse(FallRescue.tick(p), "no run, not the Zenith: nothing happens");
        CoreTests.eq(h, at, p.position(), "the player stays");
        CoreTests.removePlayers(h, p);
        h.succeed();
    }
}

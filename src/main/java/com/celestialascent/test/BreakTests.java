package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.core.ModConfig;
import com.celestialascent.ascendant.Ascendant;
import com.celestialascent.ascendant.FirstAscendant;
import com.celestialascent.ascendant.SkyBinding;
import com.celestialascent.ascendant.finale.Finale;
import com.celestialascent.ascendant.finale.SeamBreak;
import com.celestialascent.boss.BossTimings;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.WarningZone;
import com.celestialascent.trial.TrialRun;
import com.celestialascent.zenith.FallRescue;
import com.celestialascent.zenith.ZenithArena;
import com.celestialascent.zenith.ZenithBlocks;
import com.google.gson.JsonObject;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/** The armour break (spec §2.1, §2.3, §2.5; decisions A, B1, D): the 140-tick scene and its beats. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class BreakTests {
    static final String BREAK = "b3b_break";
    /** Cinematic scenes off (a batch of its own: the config is the server's). */
    static final String BREAK_PLAIN = "b3b_break_plain";

    /** Ticks since the running scene began (0 on the step that began it), or -1 outside his break. */
    static long breakTick(FirstAscendant k) {
        return k.phase() == FirstAscendant.ASCENDED && k.inTransition() ? k.level().getGameTime() - k.sceneStart() : -1;
    }

    /**
     * {@code k} saved and loaded again as a chunk's unload and load do (remove() is not called, so his arena edits stand):
     * his warnings in the throne's box gone with him; the knight loaded from his save added, his moves cooled, discarded
     * when the test ends.
     */
    static FirstAscendant reload(GameTestHelper h, FirstAscendant k, BlockPos c) {
        ServerLevel level = h.getLevel();
        CompoundTag tag = k.saveWithoutId(new CompoundTag());
        k.setRemoved(Entity.RemovalReason.UNLOADED_TO_CHUNK);
        for (WarningZone z : level.getEntitiesOfClass(WarningZone.class, ZenithArena.box(c))) z.discard();
        FirstAscendant b = Ascendant.FIRST_ASCENDANT.get().create(level);
        b.load(tag);
        h.assertTrue(level.addFreshEntity(b), "loaded again");
        TrialTestKit.afterTest(h, b::discard);
        AiRuleTests.idle(b);
        return b;
    }

    /** The throne's back (three bricks over the seat's north side) and its crown (the gold block on top), relative to C. */
    static AABB throneBackAndCrown(BlockPos c) {
        BlockPos back = c.offset(ZenithArena.THRONE).north();
        return new AABB(back).expandTowards(0, 3, 0);
    }

    /**
     * At 40 % his break begins: a TRANSITION of 140 ticks into stage 5 (his own; the realm changes stay 70), written to his
     * timings as transitionByStage. Standing at the central island's edge (9 out, the seam at 10 within 3) he rises to
     * C + 3 by tick 36, the giant's scale growing from tick 40 to 100 about his feet (vanilla's nudge, which re-centres a
     * small box as it grows, would sink him), his body clear of every block; no gravity from its first tick, untouchable
     * through it; after it he flies, held over C (no target).
     */
    @GameTest(template = CoreTests.FLOOR, batch = BREAK, timeoutTicks = 300)
    public static void theBreakLiftsAndGrowsHim(GameTestHelper h) {
        BlockPos c = TrialTestKit.zenithArena(h, TrialTestKit.K_BREAK_LIFT);
        FirstAscendant k = AscendantKitTests.knightOnThrone(h, c, FirstAscendant.VOID);
        CoreTests.eq(h, 140, k.transitionTicks(FirstAscendant.ASCENDED, true), "his break: 140");
        CoreTests.eq(h, 60, k.transitionTicks(FirstAscendant.ASCENDED, false), "60 with scenes off");
        CoreTests.eq(h, 70, k.transitionTicks(FirstAscendant.VOID, true), "a realm change: 70");
        JsonObject byStage = BossTimings.of(k).getAsJsonObject("scenes").getAsJsonObject("transitionByStage");
        h.assertTrue(byStage != null && byStage.size() == 1 && byStage.getAsJsonObject("5").get("cinematic").getAsInt() == 140
                && byStage.getAsJsonObject("5").get("plain").getAsInt() == 60, "his timings: the break's own lengths, stage 5 only: " + byStage);
        Vec3 high = Vec3.atBottomCenterOf(c).add(0, Finale.LIFT_HIGH, 0);
        boolean[] seen = new boolean[4];
        double[] lastY = {Double.NaN};
        h.runAfterDelay(3, () -> {
            k.teleportTo(c.getX() + 0.5, c.getY(), c.getZ() + 9.5);
            k.setHealth(k.getMaxHealth() * 0.39f);
        });
        h.onEachTick(() -> {
            long t = breakTick(k);
            if (t >= 1 && t <= Finale.LIFT_END) {
                h.assertTrue(Double.isNaN(lastY[0]) || k.getY() >= lastY[0] - 1e-6, "the lift only rises: " + lastY[0] + " to " + k.getY());
                lastY[0] = k.getY();
            }
            if (t == 1) {
                seen[0] = true;
                CoreTests.eq(h, 140, k.sceneLength(), "a 140-tick scene");
                h.assertTrue(k.isNoGravity(), "no gravity from the break's start");
                h.assertTrue(k.finale().liftGoal().distanceTo(high) < 1e-6, "near a seam: he rises over C, not " + k.finale().liftGoal());
                h.assertFalse(k.isDeadOrDying(), "the blow past 40 % is a hit, no death");
            } else if (t == Finale.LIFT_END + 1) {
                seen[1] = true;
                h.assertTrue(k.position().distanceTo(high) < 0.1, "risen to C + 3 by the lift's end: " + h.relativeVec(k.position()));
                DifficultyWiringTests.near(h, 1, k.formScale(), 1e-6, "not grown yet");
            } else if (t == (Finale.GROW_FROM + Finale.GROW_TO) / 2) {
                seen[2] = true;
                DifficultyWiringTests.near(h, 1 + (FirstAscendant.GIANT_SCALE - 1) / 2, k.formScale(), 1e-3, "half grown halfway");
                h.assertTrue(h.getLevel().noCollision(k), "growing clear of every block, at " + h.relativeVec(k.position()));
                h.assertTrue(k.position().distanceTo(high) < 1e-3, "he grows about his feet (no sinking): " + h.relativeVec(k.position()));
            } else if (t == Finale.GROW_TO) {
                seen[3] = true;
                DifficultyWiringTests.near(h, FirstAscendant.GIANT_SCALE, k.formScale(), 1e-6, "the giant at 100");
                h.assertTrue(h.getLevel().noCollision(k), "grown clear of every block, at " + h.relativeVec(k.position()));
                h.assertTrue(k.finale().skyFree(), "the sky free at 100");
            }
        });
        h.runAfterDelay(3 + 2 + 140 + 10, () -> {
            for (int i = 0; i < 4; i++) h.assertTrue(seen[i], "beat " + i + " seen");
            h.assertFalse(k.inScene(), "the scene over");
            CoreTests.eq(h, FirstAscendant.ASCENDED, k.phase(), "stage 5");
            h.assertTrue(k.flies(), "he flies");
            DifficultyWiringTests.near(h, k.getMaxHealth() * 0.39f, k.getHealth(), 1, "untouched through the scene");
            h.assertTrue(k.position().distanceTo(high) < 0.5, "held over C with no target: " + h.relativeVec(k.position()));
            AscendantKitTests.clearBody(h, k, "after the break");
            h.succeed();
        });
    }

    /**
     * The lift's rule (decision D): 2 above his spot where his grown body (2.7 x 9) fits and no seam lies within 3; else
     * over C: a block in the grown body's way (the throne's back and crown over its seat), or a seam near; something over C
     * itself, the lowest open sky above it. In the middle of the south island he rises in place; a block put in his grown
     * body's way after the lift sends him over C as his growth begins, before he grows.
     */
    @GameTest(template = CoreTests.FLOOR, batch = BREAK, timeoutTicks = 300)
    public static void farFromTheSeamsHeRisesInPlace(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos c = TrialTestKit.zenithArena(h, TrialTestKit.K_BREAK_RISE);
        FirstAscendant k = AscendantKitTests.knightOnThrone(h, c, FirstAscendant.VOID);
        Vec3 spot = new Vec3(c.getX() + 0.5, c.getY(), c.getZ() + 19.5);
        Vec3 high = Vec3.atBottomCenterOf(c).add(0, Finale.LIFT_HIGH, 0);
        h.runAfterDelay(3, () -> {
            k.teleportTo(spot.x, spot.y, spot.z);
            h.assertTrue(k.finale().liftTarget().distanceTo(spot.add(0, Finale.LIFT, 0)) < 1e-6, "the island's middle: 2 above his spot");
            BlockPos block = BlockPos.containing(spot.x, spot.y + 7, spot.z);
            level.setBlock(block, Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
            h.assertTrue(k.finale().liftTarget().distanceTo(high) < 1e-6, "a block in his grown body's way: over C");
            level.setBlock(block, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            // On the throne's seat (the north island, no seam within 3): the back and crown stand in his grown body.
            Vec3 seat = Vec3.atBottomCenterOf(c.offset(ZenithArena.THRONE)).add(0, 0.5, 0);
            k.teleportTo(seat.x, seat.y, seat.z);
            h.assertFalse(k.finale().grownFits(seat.add(0, Finale.LIFT, 0)), "over the seat the throne's back and crown are in his way");
            h.assertTrue(k.finale().liftTarget().distanceTo(high) < 1e-6, "on the throne's seat: over C");
            k.teleportTo(c.getX() + 0.5, c.getY(), c.getZ() + 9.5);
            h.assertTrue(k.finale().liftTarget().distanceTo(high) < 1e-6, "a seam within 3: over C");
            BlockPos roof = c.above(8); // in his grown body 3 over C (C.y + 3 to + 12): the lowest open sky is over it
            level.setBlock(roof, Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
            h.assertTrue(k.finale().openSky().distanceTo(high.add(0, 6, 0)) < 1e-6, "a block over C: just above it, not " + k.finale().openSky());
            level.setBlock(roof, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            k.teleportTo(spot.x, spot.y, spot.z);
            k.setHealth(k.getMaxHealth() * 0.39f);
        });
        BlockPos blocked = BlockPos.containing(spot.x, spot.y + Finale.LIFT + 7, spot.z); // in his grown body, over his head
        h.onEachTick(() -> {
            long t = breakTick(k);
            if (t == Finale.LIFT_END + 1) {
                h.assertTrue(k.position().distanceTo(spot.add(0, Finale.LIFT, 0)) < 0.1, "risen in place: " + h.relativeVec(k.position()));
                level.setBlock(blocked, Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
            } else if (t == Finale.GROW_FROM + 1) {
                level.setBlock(blocked, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                h.assertTrue(k.position().distanceTo(high) < 1e-6, "a block where he would grow: over C first, not " + h.relativeVec(k.position()));
                h.assertTrue(k.formScale() > 1, "growing there");
                h.assertTrue(level.noCollision(k), "his body clear");
                h.succeed();
            }
        });
    }

    /**
     * In a run: the sky stays bound through the break's first 100 ticks and is free from tick 100, with the line "The sky
     * is free" on the action bar of the player in the arena. His break begins on the dais before the throne, where he
     * spawned: he grows there, his body clear of every block and of the throne's back and crown. A fall rescue at the
     * break's tick 80, the rim's seams still standing, lands on an island, never on a seam about to break: under the south
     * gate's arch (a seam, column (0, 28)) on island 1's edge beside it.
     */
    @GameTest(template = CoreTests.FLOOR, batch = BREAK, timeoutTicks = 400)
    public static void theSkyIsFreeAtItsBeat(GameTestHelper h) {
        GlobalPos altar = TrialTestKit.ascensionAltar(h);
        ServerPlayer p = ZenithTestKit.worthy(h, new Vec3(8.5, 2, 6.5), 0);
        TrialRun run = ZenithTestKit.liveThroneRun(h, TrialTestKit.K_BREAK_SKY, altar, List.of(), p);
        BlockPos c = run.centre();
        boolean[] struck = {false}, before = {false};
        h.onEachTick(() -> {
            FirstAscendant k = ZenithTestKit.knight(h, run);
            if (k == null || k.isDeadOrDying()) return;
            if (!struck[0]) {
                struck[0] = true;
                k.setHealth(k.getMaxHealth() * 0.39f);
                return;
            }
            long t = breakTick(k);
            if (t == 80) {
                CoreTests.eq(h, ZenithArena.SEAM, ZenithArena.island(0, 28), "column (0, 28): a seam under the south gate's arch");
                h.assertTrue(h.getLevel().getBlockState(c.offset(0, -1, 28)).is(ZenithBlocks.ZENITH_SEAM_STONE.get()), "the rim's seam still stands at 80");
                p.teleportTo(h.getLevel(), c.getX() + 0.5, c.getY() - ZenithArena.RESCUE_BELOW - 1, c.getZ() + 28.5, 0, 0);
                h.assertTrue(FallRescue.tick(p), "rescued during the break");
                int dx = Mth.floor(p.getX()) - c.getX(), dz = Mth.floor(p.getZ()) - c.getZ();
                h.assertTrue(ZenithArena.island(dx, dz) >= 0, "on an island, not on a seam about to break: column (" + dx + ", " + dz + ")");
                CoreTests.eq(h, new Vec3(c.getX() + 0.5, c.getY(), c.getZ() + 27.5), p.position(), "on island 1's edge beside the fall, the nearest island column");
            } else if (t == Finale.SKY_FREE - 2) {
                before[0] = true;
                h.assertTrue(SkyBinding.bound(p), "still bound before the beat");
                h.assertFalse(k.skyFree(), "not free yet");
            } else if (t == Finale.SKY_FREE + 1) {
                h.assertTrue(before[0], "checked before the beat");
                h.assertTrue(k.skyFree(), "free from the beat on");
                h.assertFalse(SkyBinding.bound(p), "the sky is free");
                h.assertTrue(ZenithTestKit.receivedOnActionBar(p, "message.celestialascent.zenith.sky_free"), "the line on the action bar");
                DifficultyWiringTests.near(h, FirstAscendant.GIANT_SCALE, k.formScale(), 1e-6, "the giant");
                h.assertTrue(h.getLevel().noCollision(k), "grown clear of every block, at " + h.relativeVec(k.position()));
                h.assertFalse(k.getBoundingBox().intersects(throneBackAndCrown(run.centre())),
                        "clear of the throne's back and crown: " + k.getBoundingBox() + ", C " + run.centre());
                h.succeed();
            }
        });
    }

    /**
     * A knight saved in the middle of his break and loaded again (decision D: only a knight outside a run meets this):
     * the rest of his 140-tick scene (not the 70 a realm change is clamped to), and his first AI step finishes what was
     * left at once (the giant's scale, every seam broken, the sky free) where he stands, and his look follows his size,
     * not the scene still running: his plates gone, his wings and halo whole. The same tag loaded into him once
     * his break is behind him (a load on a live entity, as /data merge does): the load forgets the break he finished, so
     * the resumed break again finishes at once.
     */
    @GameTest(template = CoreTests.FLOOR, batch = BREAK, timeoutTicks = 300)
    public static void aBreakResumedAfterAReloadFinishesAtOnce(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos c = TrialTestKit.zenithArena(h, TrialTestKit.K_BREAK_RELOAD);
        FirstAscendant k = AscendantKitTests.knightOnThrone(h, c, FirstAscendant.VOID);
        FirstAscendant[] back = {null};
        Vec3[] at = {null};
        CompoundTag[] mid = {null};
        h.runAfterDelay(3, () -> k.setHealth(k.getMaxHealth() * 0.39f));
        h.onEachTick(() -> {
            if (back[0] != null) return;
            if (breakTick(k) != 50) return;
            h.assertTrue(k.formScale() > 1 && k.formScale() < 1.5, "10 ticks into his growth: barely grown, " + k.formScale());
            mid[0] = k.saveWithoutId(new CompoundTag());
            at[0] = k.position();
            back[0] = reload(h, k, c);
        });
        h.runAfterDelay(3 + 2 + 50 + 3, () -> {
            FirstAscendant b = back[0];
            h.assertTrue(b != null, "reloaded at tick 50");
            h.assertTrue(b.inTransition() && b.phase() == FirstAscendant.ASCENDED, "still in his break");
            h.assertTrue(b.sceneTicksLeft() > CelestialBoss.TRANSITION_TICKS, "the rest of his 140, not clamped to 70: " + b.sceneTicksLeft());
            DifficultyWiringTests.near(h, FirstAscendant.GIANT_SCALE, b.formScale(), 1e-6, "grown at once");
            h.assertTrue(b.breakProgress(0f) < Finale.GROW_TO, "the scene short of the growth's end: " + b.breakProgress(0f));
            for (String bone : FirstAscendant.PLATES) CoreTests.eq(h, 0f, b.boneShown(bone, 0f), bone + " gone with his size");
            for (String bone : FirstAscendant.B3B_BONES) CoreTests.eq(h, 1f, b.boneShown(bone, 0f), bone + " whole with his size");
            h.assertTrue(b.finale().skyFree(), "the sky free at once");
            CoreTests.eq(h, SeamBreak.SEAM_EDITS, b.arena().count(), "every seam at once (none had broken by 50)");
            h.assertTrue(b.position().distanceTo(at[0]) < 0.5, "no lift after a reload: where he was");
            h.assertTrue(level.noCollision(b), "grown clear of every block, at " + h.relativeVec(b.position()));
        });
        h.runAfterDelay(3 + 2 + 140 + 10, () -> {
            FirstAscendant b = back[0];
            h.assertFalse(b.inScene(), "the scene ran out");
            h.assertTrue(b.flies(), "his ascended form");
            b.load(mid[0].copy());
            h.assertTrue(b.inTransition() && b.formScale() < 1.5 && !b.finale().skyFree(), "loaded into his break again, barely grown, the sky bound");
        });
        h.runAfterDelay(3 + 2 + 140 + 10 + 3, () -> {
            FirstAscendant b = back[0];
            h.assertTrue(b.inTransition(), "still in the break loaded into him");
            DifficultyWiringTests.near(h, FirstAscendant.GIANT_SCALE, b.formScale(), 1e-6, "a break loaded into a live knight past his own: grown at once");
            h.assertTrue(b.finale().skyFree(), "and the sky free at once");
            h.succeed();
        });
    }

    /**
     * With cinematic scenes off his break takes 60 ticks, every beat scaled by 60 / 140: the sky free at 43, not 42. The
     * hint after it waits for the sky line to have stood its time (Finale.HINT_AFTER_SKY), not for the scene's end at 60:
     * at 83, once, to the player on island 1.
     */
    @GameTest(template = CoreTests.FLOOR, batch = BREAK_PLAIN, timeoutTicks = 200)
    public static void thePlainBreakTakesSixty(GameTestHelper h) {
        TrialTestKit.configForBatch(ModConfig.CINEMATIC_SCENES, false);
        BlockPos c = TrialTestKit.zenithArena(h, TrialTestKit.K_BREAK_PLAIN);
        FirstAscendant k = AscendantKitTests.knightOnThrone(h, c, FirstAscendant.VOID);
        ServerPlayer p = AscendantKitTests.victim(h, AscendantKitTests.FRONT);
        p.teleportTo(h.getLevel(), c.getX() + 0.5, c.getY(), c.getZ() + 20.5, 0, 0);
        int sky = Finale.beat(Finale.SKY_FREE, 60);
        CoreTests.eq(h, 43, sky, "100 x 60 / 140, rounded");
        long[] start = {-1};
        h.runAfterDelay(3, () -> k.setHealth(k.getMaxHealth() * 0.39f));
        h.onEachTick(() -> {
            long t = breakTick(k);
            if (t >= 0) start[0] = k.sceneStart();
            if (t == 1) CoreTests.eq(h, 60, k.sceneLength(), "a 60-tick scene");
            if (t == sky - 1) h.assertFalse(k.finale().skyFree(), "not free at 42");
            if (t == sky) {
                h.assertTrue(k.finale().skyFree(), "free at 43");
                DifficultyWiringTests.near(h, FirstAscendant.GIANT_SCALE, k.formScale(), 1e-6, "grown by then (100 scaled: 43)");
            }
            // on the action bar a tick after its beat: a test player's packets go out at the tick's end
            if (t == sky + 1) h.assertTrue(ZenithTestKit.receivedOnActionBar(p, "message.celestialascent.zenith.sky_free"), "the sky line at 43");
            long since = start[0] < 0 ? -1 : h.getLevel().getGameTime() - start[0];
            if (since == sky + Finale.HINT_AFTER_SKY - 1) {
                h.assertFalse(k.inScene(), "the scene over at 60");
                CoreTests.eq(h, 0, TrialTestKit.receivedCount(p, SceneLineTests.ASCENDED_HINT, true), "no hint before the sky line has stood its time");
            }
            if (since == sky + Finale.HINT_AFTER_SKY + 1) {
                CoreTests.eq(h, 1, TrialTestKit.receivedCount(p, SceneLineTests.ASCENDED_HINT, true), "the hint 40 after the sky line");
                h.succeed();
            }
        });
    }

    @AfterBatch(batch = BREAK_PLAIN)
    public static void restoreScenes(ServerLevel level) {
        TrialTestKit.restoreBatchConfig();
    }
}

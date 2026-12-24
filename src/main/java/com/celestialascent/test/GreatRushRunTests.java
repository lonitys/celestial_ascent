package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.ascendant.FirstAscendant;
import com.celestialascent.ascendant.SkyBinding;
import com.celestialascent.ascendant.finale.Finale;
import com.celestialascent.ascendant.finale.SeamBreak;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.ascension.AscensionAltar;
import com.celestialascent.boss.ascension.AscensionProgress;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.boss.difficulty.BossTuning;
import com.celestialascent.economy.Coins;
import com.celestialascent.progress.Progress;
import com.celestialascent.trial.ArenaKind;
import com.celestialascent.trial.Rush;
import com.celestialascent.trial.RunArena;
import com.celestialascent.trial.TrialAltarBlock;
import com.celestialascent.trial.TrialFlow;
import com.celestialascent.trial.TrialItems;
import com.celestialascent.trial.TrialProgress;
import com.celestialascent.trial.TrialRecords;
import com.celestialascent.trial.TrialRun;
import com.celestialascent.trial.TrialRuns;
import com.celestialascent.trial.TrialStart;
import com.celestialascent.trial.TrialTimings;
import com.celestialascent.zenith.FallRescue;
import com.celestialascent.zenith.ZenithArena;
import com.celestialascent.zenith.ZenithBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** The Great Rush's last act in the Zenith (spec §3.6, §4.2, §4.4; decision K). */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class GreatRushRunTests {
    static final String RUN = "b3b_rush_run";
    /** The Great Rush through his real break: a batch of its own (its run alone is some 600 ticks). */
    static final String BREAK = "b3b_rush_break";

    /** A player who may start the Great Rush: every boss killed, him too, the three regional rushes won, its seals. */
    static ServerPlayer ready(GameTestHelper h, String name) {
        ServerPlayer p = TrialTestKit.namedPlayerOnFloor(h, name, new Vec3(8.5, 2, 5.5));
        for (Rush r : List.of(Rush.TITANS, Rush.EMPIRE_ABYSS, Rush.STARS)) {
            TrialTestKit.unlock(p, r, 0);
            TrialProgress.recordWin(p, r, AscensionTier.I);
        }
        Progress.recordKill(p, TrialRun.ZENITH_BOSS);
        TrialTestKit.seals(p, Rush.GREAT.seals());
        return p;
    }

    /** Whether the chunk holding {@code at} is force-loaded in {@code level}. */
    private static boolean forced(ServerLevel level, BlockPos at) {
        return level.getForcedChunks().contains(ChunkPos.asLong(at.getX() >> 4, at.getZ() >> 4));
    }

    /**
     * Spec §4.4: a Great Rush with FAST timings, each boss killed as it comes. The ten fight in the colosseum; the Zenith
     * arena it reserved at the start waits there, placed and not forced; at the pause after the Void Sovereign the run
     * moves into it, on its own grid: the player is there, ARRIVING again, the bar names the Zenith, the sky is bound, the
     * Zenith's chunks forced and the colosseum's let go, a fall rescued as in his own fight; he fights there as a rush boss,
     * his run link the rush's; his death wins the rush: one win's line, one best time, the eleven once each in ladder order.
     */
    @GameTest(template = CoreTests.FLOOR, batch = RUN, timeoutTicks = 900)
    public static void theGreatRushEndsInTheZenith(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        TrialTestKit.clearBestTimes(h, Rush.GREAT, AscensionTier.I);
        TrialTestKit.afterTest(h, () -> CoreTests.clearWeather(level)); // should a Storm Titan's stage change start a storm
        GlobalPos altar = TrialTestKit.altar(h);
        ServerPlayer p = ready(h, "great-rush");
        TrialRun run = TrialTestKit.startGreat(h, p, altar, AscensionTier.I, TrialTestKit.K_GREAT_COLOSSEUM, TrialTestKit.K_GREAT_ZENITH);
        h.assertTrue(run != null && run.roster().size() == 1, "started alone");
        CoreTests.eq(h, 0, AscensionAltar.seals(p), "eleven seals paid");
        RunArena colosseum = run.arena(), zenith = run.next();
        h.assertTrue(zenith != null && zenith.kind() == ArenaKind.ZENITH
                && zenith.centre().equals(TrialTestKit.grid(TrialTestKit.K_GREAT_ZENITH).centre(zenith.slot())),
                "the Zenith arena reserved at the start, on its own grid: " + zenith);
        h.assertTrue(level.getBlockState(zenith.centre().below()).is(ZenithBlocks.ZENITH_STONE.get()), "its throne placed at the start");
        h.assertFalse(forced(level, zenith.centre()), "its chunks not forced before the move");
        List<ResourceLocation> order = new ArrayList<>();
        boolean[] arrived = {false};
        h.onEachTick(() -> {
            if (!arrived[0] && run.arena().kind() == ArenaKind.ZENITH && run.phase() == TrialRun.Phase.ARRIVING) {
                arrived[0] = true;
                // Forced from the move on: wait until its chunks tick entities, so he never spawns into one that does not.
                TrialTestKit.untilTheyTick(level, ZenithArena.chunks(zenith.centre()));
                CoreTests.eq(h, TrialRun.ZENITH_BOSS, run.bossType(), "the last act's boss: him");
                h.assertTrue(run.next() == null, "the Zenith arena is the run's own now");
                h.assertTrue(zenith.inside(p.position()) && !colosseum.inside(p.position()), "the player moved into the Zenith: " + p.position());
                CoreTests.eq(h, "trial.celestialascent.bar.zenith", ((TranslatableContents) run.bar().getName().getContents()).getKey(),
                        "the bar names the Zenith");
                h.assertTrue(SkyBinding.bound(p), "the sky bound in the last act");
                h.assertTrue(forced(level, zenith.centre()) && !forced(level, colosseum.centre()), "the Zenith forced, the colosseum let go");
                // A fall below the line is rescued onto the throne (FallRescue reads the stage's arena, as the sky does).
                p.teleportTo(level, p.getX(), zenith.centre().getY() - ZenithArena.RESCUE_BELOW - 2, p.getZ(), p.getYRot(), p.getXRot());
                h.assertTrue(FallRescue.tick(p) && zenith.inside(p.position()) && p.getY() >= zenith.centre().getY() - 1,
                        "a fall in the last act rescued: " + p.position());
            }
            if (run.phase() != TrialRun.Phase.FIGHT) return;
            CelestialBoss b = run.currentBoss(level);
            if (b == null || !b.isAlive() || b.tickCount < 1) return;
            ResourceLocation id = BuiltInRegistries.ENTITY_TYPE.getKey(b.getType());
            order.add(id);
            if (id.equals(TrialRun.ZENITH_BOSS)) {
                h.assertTrue(zenith.inside(b.position()) && b.inRush(), "he fights in the Zenith, as a rush boss");
                // The soft edge's runners and the drop rule find the rush through his link (FinaleEdge, TrialRuns.runOf).
                h.assertTrue(TrialRuns.get(level.getServer()).runOf(b) == run, "his run link: the Great Rush's");
            } else {
                h.assertTrue(colosseum.inside(b.position()) && !SkyBinding.bound(p), id + " in the colosseum, the sky free there");
            }
            b.hurt(b.damageSources().genericKill(), Float.MAX_VALUE);
            b.discard();
        });
        h.succeedWhen(() -> {
            CoreTests.eq(h, Rush.GREAT.bosses(), order, "the eleven once each, in ladder order");
            h.assertTrue(arrived[0], "the last act arrived in the Zenith");
            CoreTests.eq(h, 1, TrialTestKit.receivedCount(p, "trial.celestialascent.won"), "one win's line");
            CoreTests.eq(h, 1, TrialRecords.get(level.getServer()).best(Rush.GREAT, AscensionTier.I).size(), "one best time");
        });
    }

    /**
     * The Great Rush through his real break (spec §3.6, §4.4), FAST timings. The ten are killed as they come in the
     * colosseum; the last act arrives in the Zenith, the sky bound there. He fights as a rush boss, his intro skipped and
     * his moves cooled, the player sturdy and healed each tick: no blow of his decides the test. Once his first realm
     * stands, his health is pushed past 40 %: the real break runs its 140 ticks, the sky still bound at its tick 99 and
     * free after its beat at 100, every seam an edit of his by then; after it he flies, the giant (scale 3). The player's
     * blow kills him, and at his removal the rush is won and paid as every rush is: one win's line and one best time, the
     * Great Rush won at tier I and its first win's claim spent, its trophy, its Trial Star and its coins in the player's
     * inventory, his tier I win and kill recorded with the other ten's. Then the player is back beside the altar, the run
     * gone, both arenas released (no run holds them, their chunks let go), and the throne's floor as it was placed, the
     * seams back.
     */
    @GameTest(template = CoreTests.FLOOR, batch = BREAK, timeoutTicks = 1400)
    public static void theGreatRushCrossesHisBreak(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        MinecraftServer server = level.getServer();
        TrialRuns runs = TrialRuns.get(server);
        TrialTestKit.clearBestTimes(h, Rush.GREAT, AscensionTier.I);
        TrialTestKit.afterTest(h, () -> CoreTests.clearWeather(level)); // should a Storm Titan's stage change start a storm
        GlobalPos altar = TrialTestKit.altar(h);
        ServerPlayer p = ready(h, "great-break");
        TrialArenaMechanicsTests.sturdy(p);
        CoreTests.eq(h, 0, AscensionProgress.get(p).entry(TrialRun.ZENITH_BOSS).highest(), "no win of his recorded before the rush");
        TrialRun run = TrialTestKit.startGreat(h, p, altar, AscensionTier.I, TrialTestKit.K_GREAT_BREAK, TrialTestKit.K_GREAT_BREAK_ZENITH);
        h.assertTrue(run != null, "started");
        RunArena colosseum = run.arena(), zenith = run.next();
        BlockPos c = zenith.centre();
        Map<BlockPos, BlockState> placed = ZenithTestKit.throneFloor(level, c); // placed at the start, before he comes
        boolean[] arrived = {false}, pushed = {false}, killed = {false};
        boolean[] seen = new boolean[5];
        h.onEachTick(() -> {
            if (p.isAlive()) p.setHealth(p.getMaxHealth());
            if (!arrived[0] && run.arena().kind() == ArenaKind.ZENITH && run.phase() == TrialRun.Phase.ARRIVING) {
                arrived[0] = true;
                TrialTestKit.untilTheyTick(level, ZenithArena.chunks(c)); // forced from the move on: he never spawns into a chunk that does not tick
                h.assertTrue(zenith.inside(p.position()) && !colosseum.inside(p.position()), "the last act in the Zenith: " + p.position());
                h.assertTrue(SkyBinding.bound(p), "the sky bound in the last act");
            }
            if (run.phase() != TrialRun.Phase.FIGHT) return;
            CelestialBoss b = run.currentBoss(level);
            if (b == null || !b.isAlive() || b.tickCount < 1) return;
            if (!(b instanceof FirstAscendant k)) {
                b.hurt(b.damageSources().genericKill(), Float.MAX_VALUE);
                b.discard();
                return;
            }
            if (!seen[0]) {
                seen[0] = true;
                h.assertTrue(zenith.inside(k.position()) && k.inRush(), "he fights in the Zenith, as a rush boss");
                k.skipIntro();
            }
            AiRuleTests.idle(k); // his own picks held, every tick: no blow of his decides the test
            long t = BreakTests.breakTick(k);
            if (!pushed[0]) {
                if (k.realmUp() != 0 || k.inScene()) return; // his first realm up
                pushed[0] = true;
                k.setHealth(k.getMaxHealth() * 0.39f); // past 40 %: his next step begins the break
            } else if (t == 1) {
                seen[1] = true;
                CoreTests.eq(h, FirstAscendant.BREAK_TICKS, k.sceneLength(), "the real break: 140 ticks");
            } else if (t == Finale.SKY_FREE - 1) {
                seen[2] = true;
                h.assertFalse(k.finale().skyFree(), "the sky still bound before its beat");
                h.assertTrue(SkyBinding.bound(p), "the player's sky still bound before its beat");
            } else if (t == Finale.SKY_FREE + 1) {
                seen[3] = true;
                h.assertTrue(level.getBlockState(c.offset(0, -1, 10)).isAir(), "the seams gone by the sky's beat");
                CoreTests.eq(h, SeamBreak.SEAM_EDITS, k.arena().positions(SeamBreak.TAG).size(), "every seam an edit of his under " + SeamBreak.TAG);
                h.assertTrue(k.finale().skyFree() && !SkyBinding.bound(p), "the sky free");
                h.assertTrue(ZenithTestKit.receivedOnActionBar(p, "message.celestialascent.zenith.sky_free"), "the line on the action bar");
            } else if (t < 0 && seen[3] && !killed[0] && !k.inScene()) {
                seen[4] = true;
                killed[0] = true;
                h.assertTrue(k.flies() && Math.abs(k.formScale() - FirstAscendant.GIANT_SCALE) < 1e-6, "after it he flies, the giant: scale " + k.formScale());
                h.assertFalse(k.riposteOpen(), "no riposte open: it would refuse the blow");
                k.retune(BossTuning.legacy().withPerPlayer(0)); // raw damage, no safety net (ZenithTestKit.shares)
                ZenithTestKit.kill(k, p);
                h.assertTrue(k.isDeadOrDying(), "killed by the player's blow");
            }
        });
        h.succeedWhen(() -> {
            h.assertTrue(arrived[0], "the last act arrived in the Zenith");
            for (int i = 0; i < seen.length; i++) h.assertTrue(seen[i], "beat " + i + " seen");
            h.assertTrue(runs.byId(run.id()) == null, "the run ended after the return");
            CoreTests.eq(h, 1, TrialTestKit.receivedCount(p, "trial.celestialascent.won"), "one win's line");
            CoreTests.eq(h, 1, TrialRecords.get(server).best(Rush.GREAT, AscensionTier.I).size(), "one best time");
            CoreTests.eq(h, AscensionTier.I.number, TrialProgress.highest(p, Rush.GREAT), "the Great Rush won at tier I");
            h.assertTrue(TrialProgress.firstWon(p, Rush.GREAT, AscensionTier.I), "its first win's claim spent");
            CoreTests.eq(h, 1, TrialRewardTests.trophies(p, Rush.GREAT, AscensionTier.I), "its trophy");
            CoreTests.eq(h, 1, p.getInventory().countItem(TrialItems.TRIAL_STAR.get()), "its Trial Star");
            CoreTests.eq(h, Rush.GREAT.coins(), Coins.countInventory(p), "its coins");
            for (ResourceLocation boss : Rush.GREAT.bosses()) {
                h.assertTrue(Progress.has(p, boss) && AscensionProgress.get(p).entry(boss).highest() >= AscensionTier.I.number,
                        boss + ": its tier I win and kill recorded");
            }
            h.assertTrue(p.position().distanceTo(TrialAltarBlock.standBeside(level, altar.pos())) < 0.01, "back beside the altar: " + p.position());
            for (RunArena a : List.of(colosseum, zenith)) {
                h.assertFalse(runs.arenaAt(level, a.centre()) || forced(level, a.centre()), a.kind() + " released");
            }
            ZenithTestKit.floorRestored(h, level, placed, "the throne's floor as placed, the seams back");
        });
    }

    /**
     * Decision K: without a Zenith to go to, or with every throne in use (cheap Zenith runs in no level fill its slots, all
     * taken out again in the same tick), the Great Rush is refused with nothing paid, each time with the Zenith's own line;
     * started, it holds the lowest free Zenith slot (a Zenith run takes another; nobody builds in it) until it ends.
     */
    @GameTest(template = CoreTests.FLOOR, batch = RUN)
    public static void aGreatRushHoldsItsZenithSlot(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        TrialRuns runs = TrialRuns.get(level.getServer());
        GlobalPos altar = TrialTestKit.altar(h);
        ServerPlayer p = ready(h, "great-held");
        TrialRun none = TrialStart.tryStart(p, altar, level, Rush.GREAT, AscensionTier.I, TrialTestKit.grid(TrialTestKit.K_GREAT_HELD),
                TrialTimings.FAST, null, TrialTestKit.grid(TrialTestKit.K_GREAT_HELD_ZENITH));
        if (none != null) TrialTestKit.held(h, none); // should it start after all, taken away when the test ends
        h.assertTrue(none == null, "refused without a Zenith");
        CoreTests.eq(h, Rush.GREAT.seals(), AscensionAltar.seals(p), "nothing paid");
        CoreTests.eq(h, 1, TrialTestKit.receivedCount(p, "zenith.celestialascent.refuse.dimension", true), "told why: no Zenith");
        List<TrialRun> fillers = new ArrayList<>();
        TrialTestKit.afterTest(h, () -> fillers.forEach(runs::remove)); // should the test fail midway
        TrialRun full;
        try {
            for (int slot = 0; slot < TrialRuns.SLOTS; slot++) {
                TrialRun filler = new TrialRun(UUID.randomUUID(), GlobalPos.of(TrialTestKit.NOWHERE, new BlockPos(slot, 0, 0)),
                        new RunArena(ArenaKind.ZENITH, TrialTestKit.NOWHERE, slot, BlockPos.ZERO), TrialRun.Kind.ZENITH, null, AscensionTier.I,
                        TrialTimings.FAST, UUID.randomUUID(), List.of(), List.of(), 0);
                if (runs.add(filler)) fillers.add(filler);
            }
            CoreTests.eq(h, -1, runs.freeSlot(ArenaKind.ZENITH), "every throne taken");
            full = TrialStart.tryStart(p, altar, level, Rush.GREAT, AscensionTier.I, TrialTestKit.grid(TrialTestKit.K_GREAT_HELD),
                    TrialTimings.FAST, level, TrialTestKit.grid(TrialTestKit.K_GREAT_HELD_ZENITH));
        } finally {
            fillers.forEach(runs::remove);
        }
        if (full != null) TrialTestKit.held(h, full);
        h.assertTrue(full == null, "refused with every throne in use");
        CoreTests.eq(h, Rush.GREAT.seals(), AscensionAltar.seals(p), "nothing paid for it either");
        CoreTests.eq(h, 1, TrialTestKit.receivedCount(p, "zenith.celestialascent.refuse.full", true), "told why: every throne in use");
        int free = runs.freeSlot(ArenaKind.ZENITH);
        TrialRun run = TrialTestKit.startGreat(h, p, altar, AscensionTier.I, TrialTestKit.K_GREAT_HELD, TrialTestKit.K_GREAT_HELD_ZENITH);
        h.assertTrue(run != null && run.next() != null, "started, its Zenith held");
        CoreTests.eq(h, free, run.next().slot(), "at the lowest free Zenith slot");
        h.assertTrue(runs.freeSlot(ArenaKind.ZENITH) != free, "its slot held: a Zenith run takes another");
        h.assertTrue(runs.arenaAt(level, run.next().centre()), "nobody builds in the reserved arena");
        TrialFlow.abortNow(level.getServer(), run);
        CoreTests.eq(h, free, runs.freeSlot(ArenaKind.ZENITH), "freed with the run");
        CoreTests.eq(h, Rush.GREAT.seals(), AscensionAltar.seals(p), "the abort's refund");
        h.succeed();
    }
}

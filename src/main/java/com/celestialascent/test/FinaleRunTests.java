package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.ascendant.Ascendant;
import com.celestialascent.ascendant.Echoes;
import com.celestialascent.ascendant.FirstAscendant;
import com.celestialascent.ascendant.SkyBinding;
import com.celestialascent.ascendant.finale.Finale;
import com.celestialascent.ascendant.finale.SeamBreak;
import com.celestialascent.boss.ArenaEditData;
import com.celestialascent.boss.ascension.AscensionAltar;
import com.celestialascent.boss.ascension.AscensionItems;
import com.celestialascent.boss.ascension.AscensionProgress;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.core.ModConfig;
import com.celestialascent.progress.Progress;
import com.celestialascent.trial.PendingItems;
import com.celestialascent.trial.TrialAltarBlock;
import com.celestialascent.trial.TrialRun;
import com.celestialascent.trial.TrialRuns;
import com.celestialascent.zenith.ZenithArena;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForgeMod;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * Whole Zenith runs through his real break to his real death (spec §1.5, §2.3, §2.5; decision N), with his AI on
 * (ZenithTestKit.liveThroneRun): the four realms in turn, the break's scene in the live run, his death in his ascended
 * form from where the break left him (ZenithTestKit.finish), the payout and the return. Each stands on a throne of its
 * own, in a batch of its own: the cinematic break alone is 140 ticks, the whole run some 550.
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class FinaleRunTests {
    private FinaleRunTests() {}

    static final String E2E = "b3b_e2e";
    /** Cinematic scenes off: a batch of its own (the config is the server's). */
    static final String E2E_PLAIN = "b3b_e2e_plain";

    private static boolean skyBound(ServerPlayer p) {
        return p.getAttribute(NeoForgeMod.CREATIVE_FLIGHT).getModifier(SkyBinding.MODIFIER) != null;
    }

    private static int sparks(ServerPlayer p) {
        return AscensionAltar.count(p, FinaleRunTests::spark);
    }

    private static boolean spark(ItemStack s) {
        return s.is(Ascendant.SPARK_OF_THE_FIRST.get());
    }

    /** His trophy of a tier (the trophy item, his boss and that tier on it). */
    private static Predicate<ItemStack> trophy(AscensionTier tier) {
        return s -> s.is(AscensionItems.TROPHY_ITEM.get()) && ZenithTestKit.KNIGHT.equals(s.get(AscensionItems.BOSS.get()))
                && Integer.valueOf(tier.number).equals(s.get(AscensionItems.TIER.get()));
    }

    /** His splitters. */
    private static boolean splitter(ItemStack s) {
        return s.is(AscensionItems.SPLITTER.get()) && ZenithTestKit.KNIGHT.equals(s.get(AscensionItems.BOSS.get()));
    }

    /** How many of the stacks match, by count. */
    private static int count(List<ItemStack> stacks, Predicate<ItemStack> what) {
        return stacks.stream().filter(what).mapToInt(ItemStack::getCount).sum();
    }

    /** The stacks lying within 4 blocks of the player (what a delivery to a full inventory dropped at their feet). */
    private static List<ItemStack> atTheFeet(ServerPlayer p) {
        return p.serverLevel().getEntitiesOfClass(ItemEntity.class, p.getBoundingBox().inflate(4)).stream().map(ItemEntity::getItem).toList();
    }

    /**
     * The throne as it was placed after the run: every block of its floor as it was ({@link ZenithTestKit#throneFloor}:
     * the seams back with the rest), no edit of his left under the seams' tag, none at all.
     */
    private static void throneRestored(GameTestHelper h, ServerLevel level, Map<BlockPos, BlockState> placed, UUID knight) {
        ZenithTestKit.floorRestored(h, level, placed, "the floor restored");
        ArenaEditData data = ArenaEditData.get(level);
        CoreTests.eq(h, List.of(), data.positions(level, knight, SeamBreak.TAG), "no edit of his left under " + SeamBreak.TAG);
        CoreTests.eq(h, 0, data.count(knight), "no edit of his left at all");
    }

    /**
     * The realms in turn (a blow to the next threshold as each comes up), then in the Void realm the blow past 40 %: his
     * break. Returns, each tick, the stage the drive has reached: 0 to 3 the realms, 4 the break begun. {@code voidEchoes}
     * gets the Void realm's echoes as that blow lands (its teardown at the break takes them).
     */
    private static int[] driveToTheBreak(GameTestHelper h, TrialRun run, Set<UUID> voidEchoes) {
        float[] push = {0.80f, 0.65f, 0.50f, 0.39f};
        int[] next = {0};
        h.onEachTick(() -> {
            FirstAscendant k = ZenithTestKit.knight(h, run);
            if (k == null || k.isDeadOrDying() || next[0] > 3 || k.realmUp() != next[0] || k.inScene()) return;
            if (next[0] == 3) Echoes.of(k).forEach(e -> voidEchoes.add(e.getUUID()));
            k.setHealth(k.getMaxHealth() * push[next[0]++]);
        });
        return next;
    }

    /** {@code p} put on the seam south of the central island, column (0, 10) from C, on the floor's level. */
    private static void ontoTheSeam(GameTestHelper h, BlockPos c, ServerPlayer p) {
        p.teleportTo(h.getLevel(), c.getX() + 0.5, c.getY(), c.getZ() + 10.5, 180f, 0f);
        CoreTests.eq(h, ZenithArena.SEAM, ZenithArena.island(0, 10), "on a seam");
    }

    /** {@code p}, put {@link #ontoTheSeam}, stands on the central island's edge now, on its floor (the break moved them). */
    private static void movedOffTheSeam(GameTestHelper h, BlockPos c, ServerPlayer p, String who) {
        // the player's own column, not the nearest island (ZenithArena.islandOf gives the central one for the seam at (0, 10) too)
        int dx = Mth.floor(p.getX()) - c.getX(), dz = Mth.floor(p.getZ()) - c.getZ();
        CoreTests.eq(h, 0, ZenithArena.island(dx, dz), who + " moved onto the central island: column (" + dx + ", " + dz + ")");
        int inner = ZenithArena.CENTRAL_RADIUS - 1;
        h.assertTrue(dx * dx + dz * dz > inner * inner, "onto its edge: column (" + dx + ", " + dz + ")");
        DifficultyWiringTests.near(h, c.getY(), p.getY(), 1e-6, who + " stands on its floor");
    }

    /** The Void realm's echoes stood as the break came (2 or 3), and every one is gone from the level now. */
    private static void echoesGone(GameTestHelper h, FirstAscendant k, Set<UUID> voidEchoes) {
        h.assertTrue(voidEchoes.size() >= 2, "the Void realm's echoes stood as the break came: " + voidEchoes.size());
        for (UUID id : voidEchoes) h.assertTrue(h.getLevel().getEntity(id) == null, "the Void realm's echoes vanished as the break began");
        CoreTests.eq(h, List.of(), Echoes.of(k), "none of his echoes left (the realm's teardown)");
    }

    /**
     * The whole ascent at tier II through his break: the four realms, then the break's 140 ticks in the live run. The Void
     * realm's echoes are gone as it begins; b, put on the seam south of the central island on its first tick, stands on
     * the central island's edge from its tick 68; the seams are gone by its tick 100, when the sky frees (both players'
     * flight back, the line on their action bar), every one an edit of his under the seams' tag; after it he flies, the
     * giant. Then his death from there (no riposte open) and the payout: both players' loot shares, his death claiming a
     * tier II trophy for each (their first win there); a's Spark, trophy and splitter in the inventory, b's (a full
     * inventory) owed while b stood in the arena and handed over beside the Ascension Altar. Both back there, the sky
     * released, his kill and the tier II win recorded for each, each trophy claim kept (paid); the throne's floor as
     * placed, the seams restored with him and no edit of his left.
     */
    @GameTest(template = CoreTests.FLOOR, batch = E2E, timeoutTicks = 1400)
    public static void aWholeAscentThroughTheBreak(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        MinecraftServer server = level.getServer();
        GlobalPos altar = TrialTestKit.ascensionAltar(h);
        ServerPlayer a = ZenithTestKit.worthy(h, new Vec3(8.5, 2, 6.5), 0);
        ServerPlayer b = ZenithTestKit.worthy(h, new Vec3(6.5, 2, 6.5), 0);
        for (ServerPlayer p : List.of(a, b)) AscensionProgress.set(p, ZenithTestKit.KNIGHT, 1); // tier I won: tier II open
        for (int i = 0; i < 36; i++) b.getInventory().setItem(i, new ItemStack(Items.DIRT, 64)); // no room: b's loot is owed
        TrialRun run = ZenithTestKit.liveThroneRun(h, TrialTestKit.K_E2E_BREAK, altar, AscensionTier.II, List.of(), a, b);
        BlockPos c = run.centre();
        Map<BlockPos, BlockState> placed = ZenithTestKit.throneFloor(level, c); // as the throne was placed, before he comes
        Set<UUID> voidEchoes = new HashSet<>();
        int[] drive = driveToTheBreak(h, run, voidEchoes);
        boolean[] seen = new boolean[5];
        boolean[] owed = {false}, finished = {false}, died = {false};
        UUID[] knight = {null};
        h.onEachTick(() -> {
            if (run.phase() == TrialRun.Phase.RETURNING && !owed[0]) {
                List<ItemStack> due = PendingItems.get(server).of(b.getUUID());
                owed[0] = count(due, FinaleRunTests::spark) == 1 && count(due, trophy(AscensionTier.II)) == 1;
            }
            FirstAscendant k = ZenithTestKit.knight(h, run);
            if (k == null) return;
            knight[0] = k.getUUID();
            if (k.isDeadOrDying()) {
                if (finished[0] && !died[0]) {
                    died[0] = true;
                    CoreTests.eq(h, Set.of(a.getUUID(), b.getUUID()), Set.copyOf(k.ascensionTrophies()),
                            "his death claimed a tier II trophy for each (their first win there)");
                }
                return;
            }
            long t = BreakTests.breakTick(k);
            if (t == 1) {
                seen[0] = true;
                CoreTests.eq(h, FirstAscendant.BREAK_TICKS, k.sceneLength(), "a 140-tick break");
                echoesGone(h, k, voidEchoes);
                ontoTheSeam(h, c, b);
            } else if (t == SeamBreak.MOVE_PLAYERS + 2) {
                seen[1] = true;
                movedOffTheSeam(h, c, b, "b");
            } else if (t == Finale.SKY_FREE - 1) {
                seen[2] = true;
                for (ServerPlayer p : List.of(a, b)) {
                    SkyBinding.tick(p);
                    h.assertTrue(skyBound(p), "the sky still bound before its beat");
                }
            } else if (t == Finale.SKY_FREE + 1) {
                seen[3] = true;
                h.assertTrue(level.getBlockState(c.offset(0, -1, 10)).isAir(), "the seams gone by the sky's beat");
                CoreTests.eq(h, SeamBreak.SEAM_EDITS, k.arena().positions(SeamBreak.TAG).size(), "every seam an edit of his under " + SeamBreak.TAG);
                for (ServerPlayer p : List.of(a, b)) {
                    SkyBinding.tick(p);
                    h.assertFalse(skyBound(p), "the sky free");
                    h.assertTrue(ZenithTestKit.receivedOnActionBar(p, "message.celestialascent.zenith.sky_free"), "the line on the action bar");
                }
            } else if (t < 0 && drive[0] == 4 && seen[3] && !finished[0] && !k.inScene()) {
                seen[4] = true;
                finished[0] = true;
                h.assertTrue(k.flies() && Math.abs(k.formScale() - FirstAscendant.GIANT_SCALE) < 1e-6, "after it he flies, the giant");
                h.assertFalse(k.riposteOpen(), "no riposte open: it would refuse the blows");
                ZenithTestKit.finish(k, a, b);
                double need = ModConfig.BOSS_LOOT_SHARE.get();
                for (ServerPlayer p : List.of(a, b)) h.assertTrue(k.lootShare(p.getUUID()) >= need, "a loot share each");
                h.assertTrue(k.isDeadOrDying(), "dead from the blow at 4 %");
            }
        });
        h.succeedWhen(() -> {
            for (int i = 0; i < seen.length; i++) h.assertTrue(seen[i], "beat " + i + " seen");
            h.assertTrue(died[0], "he died in his ascended form, his trophy claims seen");
            h.assertTrue(TrialRuns.get(server).byId(run.id()) == null, "the run ended after the return");
            CoreTests.eq(h, 1, sparks(a), "a holds one Spark of the First");
            CoreTests.eq(h, 1, AscensionAltar.count(a, trophy(AscensionTier.II)), "a holds his tier II trophy");
            CoreTests.eq(h, AscensionTier.II.splitterReward(), AscensionAltar.count(a, FinaleRunTests::splitter), "a holds tier II's splitter");
            h.assertTrue(owed[0], "b's Spark and trophy were owed while b stood in the arena");
            h.assertTrue(Bosses2Tests.received(b, "trial.celestialascent.delivered"), "b's owed loot handed over beside the altar");
            CoreTests.eq(h, List.of(), PendingItems.get(server).of(b.getUUID()), "nothing owed to b any more");
            List<ItemStack> dropped = atTheFeet(b); // b's inventory is full: the delivery drops it at b's feet
            CoreTests.eq(h, 1, count(dropped, FinaleRunTests::spark), "b's Spark at b's feet");
            CoreTests.eq(h, 1, count(dropped, trophy(AscensionTier.II)), "b's tier II trophy at b's feet");
            CoreTests.eq(h, AscensionTier.II.splitterReward(), count(dropped, FinaleRunTests::splitter), "b's splitter at b's feet");
            for (ServerPlayer p : List.of(a, b)) {
                String who = p == a ? "a" : "b";
                h.assertTrue(Progress.has(p, ZenithTestKit.KNIGHT), "his kill recorded for " + who);
                CoreTests.eq(h, AscensionTier.II.number, AscensionProgress.highest(p, ZenithTestKit.KNIGHT), "tier II won for " + who);
                h.assertTrue(AscensionProgress.hasTrophy(p, ZenithTestKit.KNIGHT, AscensionTier.II), "the trophy claim kept (paid) for " + who);
                h.assertTrue(p.position().distanceTo(TrialAltarBlock.standBeside(level, altar.pos())) < 0.01, "back beside the Ascension Altar: " + who);
                SkyBinding.tick(p);
                h.assertFalse(skyBound(p), "the sky released");
            }
            throneRestored(h, level, placed, knight[0]);
        });
    }

    /**
     * Cinematic scenes off, in a live run at tier I: his break takes 60 ticks, the Void realm's echoes gone as it begins;
     * a, put on the seam south of the central island on its first tick, stands on the central island's edge two ticks
     * after the scaled move (29); the sky free at its scaled beat (43, not before: a's sky bound at 42, free at 43, the
     * line on a's action bar by 44), every seam broken by then; then his death from there and a's payout, once: one Spark, his
     * kill and tier I won recorded (no trophy at tier I). The throne's floor as placed after the run, no edit of his left.
     */
    @GameTest(template = CoreTests.FLOOR, batch = E2E_PLAIN, timeoutTicks = 1000)
    public static void aPlainBreakInARun(GameTestHelper h) {
        TrialTestKit.configForBatch(ModConfig.CINEMATIC_SCENES, false);
        ServerLevel level = h.getLevel();
        MinecraftServer server = level.getServer();
        GlobalPos altar = TrialTestKit.ascensionAltar(h);
        ServerPlayer a = ZenithTestKit.worthy(h, new Vec3(8.5, 2, 6.5), 0);
        TrialRun run = ZenithTestKit.liveThroneRun(h, TrialTestKit.K_E2E_PLAIN, altar, List.of(), a);
        BlockPos c = run.centre();
        Map<BlockPos, BlockState> placed = ZenithTestKit.throneFloor(level, c);
        Set<UUID> voidEchoes = new HashSet<>();
        int[] drive = driveToTheBreak(h, run, voidEchoes);
        int sky = Finale.beat(Finale.SKY_FREE, FirstAscendant.BREAK_TICKS_PLAIN);
        int moved = Finale.beat(SeamBreak.MOVE_PLAYERS, FirstAscendant.BREAK_TICKS_PLAIN) + 2;
        CoreTests.eq(h, 43, sky, "the sky's beat at 43 of 60");
        CoreTests.eq(h, 31, moved, "the move at 29 of 60, seen two ticks after");
        boolean[] seen = new boolean[6];
        UUID[] knight = {null};
        h.onEachTick(() -> {
            FirstAscendant k = ZenithTestKit.knight(h, run);
            if (k == null || k.isDeadOrDying()) return;
            knight[0] = k.getUUID();
            long t = BreakTests.breakTick(k);
            if (t == 1) {
                seen[0] = true;
                CoreTests.eq(h, FirstAscendant.BREAK_TICKS_PLAIN, k.sceneLength(), "a 60-tick break");
                echoesGone(h, k, voidEchoes);
                ontoTheSeam(h, c, a);
            } else if (t == moved) {
                seen[1] = true;
                movedOffTheSeam(h, c, a, "a");
            } else if (t == sky - 1) {
                seen[2] = true;
                h.assertFalse(k.finale().skyFree(), "the sky still bound at " + (sky - 1));
                SkyBinding.tick(a);
                h.assertTrue(skyBound(a), "a's sky still bound at " + (sky - 1));
            } else if (t == sky) {
                seen[3] = true;
                h.assertTrue(k.finale().skyFree(), "the sky free at " + sky);
                CoreTests.eq(h, SeamBreak.SEAM_EDITS, k.arena().positions(SeamBreak.TAG).size(), "every seam broken by then");
                SkyBinding.tick(a);
                h.assertFalse(skyBound(a), "a's sky free at " + sky);
            } else if (t == sky + 1) {
                seen[4] = true; // the line read a tick after the beat, as the cinematic test reads it (its connection holds it by then)
                h.assertTrue(ZenithTestKit.receivedOnActionBar(a, "message.celestialascent.zenith.sky_free"), "the line on a's action bar");
            } else if (t < 0 && drive[0] == 4 && seen[4] && !seen[5] && !k.inScene()) {
                seen[5] = true;
                ZenithTestKit.finish(k, a);
            }
        });
        h.succeedWhen(() -> {
            for (int i = 0; i < seen.length; i++) h.assertTrue(seen[i], "beat " + i + " seen");
            h.assertTrue(TrialRuns.get(server).byId(run.id()) == null, "the run ended after the return");
            CoreTests.eq(h, 1, sparks(a), "a holds one Spark of the First, once");
            h.assertTrue(Progress.has(a, ZenithTestKit.KNIGHT), "his kill recorded");
            CoreTests.eq(h, AscensionTier.I.number, AscensionProgress.highest(a, ZenithTestKit.KNIGHT), "tier I won");
            CoreTests.eq(h, 0, AscensionAltar.count(a, s -> s.is(AscensionItems.TROPHY_ITEM.get())), "no trophy at tier I");
            throneRestored(h, level, placed, knight[0]);
        });
    }

    @AfterBatch(batch = E2E_PLAIN)
    public static void restoreScenes(ServerLevel level) {
        TrialTestKit.restoreBatchConfig();
    }
}

package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.trial.ArenaKind;
import com.celestialascent.trial.Rush;
import com.celestialascent.trial.RunArena;
import com.celestialascent.trial.TrialRun;
import com.celestialascent.trial.TrialTimings;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.UUID;

/**
 * B3a decisions D1, D2: a run's kind and its one arena, saved flat in the run's tag; a B2b save (no kind, no arena) loads
 * as a colosseum rush; a Zenith run needs no rush, a rush run still does.
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class RunKindSaveTests {
    private RunKindSaveTests() {}

    static final String SAVE = "b3a_run_save";

    private static TrialRun rushRun() {
        return new TrialRun(UUID.randomUUID(), GlobalPos.of(TrialTestKit.NOWHERE, new BlockPos(3, 4, 5)), TrialTestKit.NOWHERE, 7,
                new BlockPos(14336, 101, 2048), Rush.TITANS, AscensionTier.II, TrialTimings.FAST, UUID.randomUUID(), List.of(),
                List.of(UUID.randomUUID()), 40);
    }

    private static TrialRun zenithRun() {
        return new TrialRun(UUID.randomUUID(), GlobalPos.of(TrialTestKit.NOWHERE, new BlockPos(-3, 70, 9)),
                new RunArena(ArenaKind.ZENITH, TrialTestKit.NOWHERE, 3, new BlockPos(6144, 101, 0)), TrialRun.Kind.ZENITH, null,
                AscensionTier.III, TrialTimings.FAST, UUID.randomUUID(), List.of(), List.of(UUID.randomUUID()), 40);
    }

    /** A rush run keeps its kind, its colosseum and its rush through a save. */
    @GameTest(template = CoreTests.FLOOR, batch = SAVE)
    public static void rushRunKeepsItsKindAndArena(GameTestHelper h) {
        TrialRun run = rushRun();
        CompoundTag tag = run.save(h.getLevel().registryAccess());
        CoreTests.eq(h, "RUSH", tag.getString("Kind"), "the kind is saved");
        CoreTests.eq(h, ArenaKind.COLOSSEUM.key(), tag.getString("Arena"), "the arena's kind is saved by its template");
        CoreTests.eq(h, 7, tag.getInt("Slot"), "the slot stays a top-level key (TrialSaveTests edits it there)");
        TrialRun back = TrialRun.load(tag, h.getLevel().registryAccess());
        h.assertTrue(back != null, "the run loads");
        CoreTests.eq(h, TrialRun.Kind.RUSH, back.kind(), "kind");
        CoreTests.eq(h, run.arena(), back.arena(), "arena");
        CoreTests.eq(h, Rush.TITANS, back.rush(), "rush");
        CoreTests.eq(h, Rush.TITANS.bosses(), back.bosses(), "its bosses are the rush's");
        h.succeed();
    }

    /** A Zenith run saves no rush and loads with its one boss, the First Ascendant. */
    @GameTest(template = CoreTests.FLOOR, batch = SAVE)
    public static void zenithRunRoundTrip(GameTestHelper h) {
        TrialRun run = zenithRun();
        CompoundTag tag = run.save(h.getLevel().registryAccess());
        CoreTests.eq(h, "ZENITH", tag.getString("Kind"), "the kind is saved");
        CoreTests.eq(h, "celestialascent:zenith/throne", tag.getString("Arena"), "the throne's template");
        h.assertFalse(tag.contains("Rush"), "a Zenith run saves no rush");
        TrialRun back = TrialRun.load(tag, h.getLevel().registryAccess());
        h.assertTrue(back != null, "the Zenith run loads without a rush");
        CoreTests.eq(h, TrialRun.Kind.ZENITH, back.kind(), "kind");
        CoreTests.eq(h, null, back.rush(), "no rush");
        CoreTests.eq(h, run.arena(), back.arena(), "arena");
        CoreTests.eq(h, List.of(ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "first_ascendant")), back.bosses(), "one boss");
        h.assertTrue(back.lastBoss(), "its one boss is its last: it never pauses");
        CoreTests.eq(h, AscensionTier.III, back.tier(), "tier");
        h.succeed();
    }

    /** A B2b save has neither "Kind" nor "Arena": it is a rush in a colosseum. */
    @GameTest(template = CoreTests.FLOOR, batch = SAVE)
    public static void oldB2bSaveLoadsAsARush(GameTestHelper h) {
        TrialRun run = rushRun();
        CompoundTag tag = run.save(h.getLevel().registryAccess());
        tag.remove("Kind");
        tag.remove("Arena");
        TrialRun back = TrialRun.load(tag, h.getLevel().registryAccess());
        h.assertTrue(back != null, "a B2b save loads");
        CoreTests.eq(h, TrialRun.Kind.RUSH, back.kind(), "as a rush");
        CoreTests.eq(h, new RunArena(ArenaKind.COLOSSEUM, TrialTestKit.NOWHERE, 7, new BlockPos(14336, 101, 2048)), back.arena(),
                "with one colosseum from its loose fields");
        h.succeed();
    }

    /** An arena or kind no code knows drops the run (as an unknown rush does). */
    @GameTest(template = CoreTests.FLOOR, batch = SAVE)
    public static void unknownArenaOrKindDropsTheRun(GameTestHelper h) {
        CompoundTag arena = rushRun().save(h.getLevel().registryAccess());
        arena.putString("Arena", "celestialascent:nope");
        CoreTests.eq(h, null, TrialRun.load(arena, h.getLevel().registryAccess()), "an unknown arena");
        CompoundTag kind = rushRun().save(h.getLevel().registryAccess());
        kind.putString("Kind", "NOPE");
        CoreTests.eq(h, null, TrialRun.load(kind, h.getLevel().registryAccess()), "an unknown kind");
        h.succeed();
    }

    /** A rush run without its rush is dropped; a Zenith run never had one; a run's kind and rush must agree. */
    @GameTest(template = CoreTests.FLOOR, batch = SAVE)
    public static void aRushSaveNeedsItsRushAZenithSaveDoesNot(GameTestHelper h) {
        CompoundTag rush = rushRun().save(h.getLevel().registryAccess());
        rush.remove("Rush");
        CoreTests.eq(h, null, TrialRun.load(rush, h.getLevel().registryAccess()), "a rush without its rush");
        CompoundTag zenith = zenithRun().save(h.getLevel().registryAccess());
        zenith.putString("Rush", "titans");
        TrialRun back = TrialRun.load(zenith, h.getLevel().registryAccess());
        h.assertTrue(back != null && back.rush() == null, "a Zenith run ignores a stray rush key");
        boolean refused = false;
        try {
            new TrialRun(UUID.randomUUID(), GlobalPos.of(TrialTestKit.NOWHERE, BlockPos.ZERO),
                    new RunArena(ArenaKind.ZENITH, TrialTestKit.NOWHERE, 0, BlockPos.ZERO), TrialRun.Kind.ZENITH, Rush.STARS,
                    AscensionTier.I, TrialTimings.FAST, UUID.randomUUID(), List.of(), List.of(), 0);
        } catch (IllegalArgumentException e) {
            refused = true;
        }
        h.assertTrue(refused, "a Zenith run with a rush is refused");
        h.succeed();
    }
}

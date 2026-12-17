package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.progress.Progress;
import com.celestialascent.trial.ArenaKind;
import com.celestialascent.trial.Rush;
import com.celestialascent.trial.RushTerms;
import com.celestialascent.trial.RunArena;
import com.celestialascent.trial.TrialRecords;
import com.celestialascent.trial.TrialRun;
import com.celestialascent.trial.TrialStart;
import com.celestialascent.trial.TrialTimings;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The Great Rush with him (spec §3.6; decision K): its condition, who goes along, its best times dropped once, the move
 * into its last act.
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class GreatRushTests {
    static final String RUSH = "b3b_rush";
    /** Starts a Great Rush with players near the altar: a batch of its own. */
    static final String ROSTER = "b3b_rush_roster";
    static final String LEFT_OUT = "trial.celestialascent.refuse.left_out";

    /** A saved list of times for {@code key} ("great/1"): one entry of {@code ticks}, its winner "Ann". */
    private static CompoundTag list(String key, long ticks) {
        CompoundTag t = new CompoundTag();
        t.putString("Key", key);
        ListTag entries = new ListTag();
        CompoundTag e = new CompoundTag();
        e.putLong("Ticks", ticks);
        ListTag names = new ListTag();
        names.add(StringTag.valueOf("Ann"));
        e.put("Names", names);
        entries.add(e);
        t.put("Entries", entries);
        return t;
    }

    /**
     * A save from before him (no Version, previews 10 to 12): its Great Rush times go, at every tier, the other rushes'
     * stay, and the drop marks the store to be saved; the save then writes Version 2, and a Great Rush time saved after it
     * stays through the next load, which has nothing to drop and leaves the store clean.
     */
    @GameTest(template = CoreTests.FLOOR, batch = RUSH)
    public static void oldGreatRushTimesGoOnce(GameTestHelper h) {
        var registries = h.getLevel().registryAccess();
        CompoundTag old = new CompoundTag();
        ListTag best = new ListTag();
        best.add(list("great/1", 9000));
        best.add(list("great/5", 12000));
        best.add(list("titans/1", 3000));
        old.put("Best", best);
        TrialRecords r = TrialRecords.load(old, registries);
        h.assertTrue(r.isDirty(), "the drop is saved: the next save writes the version");
        CoreTests.eq(h, List.of(), r.best(Rush.GREAT, AscensionTier.I), "the ten-boss Great Rush time is gone");
        CoreTests.eq(h, List.of(), r.best(Rush.GREAT, AscensionTier.V), "at every tier");
        CoreTests.eq(h, List.of(new TrialRecords.Entry(3000, List.of("Ann"))), r.best(Rush.TITANS, AscensionTier.I), "the Titans' time stays");
        r.add(Rush.GREAT, AscensionTier.I, 15000, List.of("Bo"));
        CompoundTag saved = r.save(new CompoundTag(), registries);
        CoreTests.eq(h, TrialRecords.VERSION, saved.getInt("Version"), "the save writes its version");
        CoreTests.eq(h, 2, TrialRecords.VERSION, "version 2: the Great Rush with him");
        TrialRecords again = TrialRecords.load(saved, registries);
        h.assertFalse(again.isDirty(), "a save of this version loads clean: nothing dropped");
        CoreTests.eq(h, List.of(new TrialRecords.Entry(15000, List.of("Bo"))), again.best(Rush.GREAT, AscensionTier.I), "an eleven-boss time stays");
        CoreTests.eq(h, List.of(new TrialRecords.Entry(3000, List.of("Ann"))), again.best(Rush.TITANS, AscensionTier.I), "and so do the others");
        h.succeed();
    }

    /**
     * Spec §3.6, nobody meets him first in a rush: a Great Rush takes its starter (every unlock) and a companion who has
     * defeated him; a companion who has not stays behind and is told why, once, on the action bar. The three regional rushes
     * take that companion as B2b did, whether or not they have unlocked anything.
     */
    @GameTest(template = CoreTests.FLOOR, batch = ROSTER, timeoutTicks = 100)
    public static void nobodyMeetsHimFirstInARush(GameTestHelper h) {
        GlobalPos altar = TrialTestKit.altar(h);
        ServerPlayer starter = GreatRushRunTests.ready(h, "great-roster");
        ServerPlayer friend = TrialTestKit.playerOnFloor(h, new Vec3(6.5, 2, 8.5));
        Progress.recordKill(friend, TrialRun.ZENITH_BOSS);
        ServerPlayer stranger = TrialTestKit.playerOnFloor(h, new Vec3(10.5, 2, 8.5));
        Vec3 strangerAt = stranger.position();
        h.assertTrue(Rush.GREAT.unlocked(starter), "the starter has every unlock");
        h.assertTrue(new RushTerms(Rush.GREAT).mayGo(friend), "one who has defeated him may go");
        h.assertFalse(new RushTerms(Rush.GREAT).mayGo(stranger), "one who has not may not");
        for (Rush r : List.of(Rush.TITANS, Rush.EMPIRE_ABYSS, Rush.STARS)) {
            h.assertTrue(new RushTerms(r).mayGo(stranger), r + ": anyone near may go (B2b)");
            List<ServerPlayer> left = new ArrayList<>();
            CoreTests.eq(h, Set.of(starter, friend, stranger), Set.copyOf(TrialStart.whoGoes(starter, altar, new RushTerms(r), left)),
                    r + ": everyone near goes, the stranger too");
            CoreTests.eq(h, List.of(), left, r + ": nobody left out");
        }
        TrialRun run = TrialTestKit.startGreat(h, starter, altar, AscensionTier.I, TrialTestKit.K_GREAT_ROSTER, TrialTestKit.K_GREAT_ROSTER_ZENITH);
        h.assertTrue(run != null, "the Great Rush starts");
        CoreTests.eq(h, List.of(starter.getUUID(), friend.getUUID()), List.copyOf(run.roster()), "the starter and the friend go");
        h.assertTrue(run.arena().inside(friend.position()), "the friend stands in the colosseum");
        CoreTests.eq(h, strangerAt, stranger.position(), "the stranger stays");
        CoreTests.eq(h, 1, TrialTestKit.receivedCount(stranger, LEFT_OUT, true), "and is told why, once, on the action bar");
        CoreTests.eq(h, 0, TrialTestKit.receivedCount(friend, LEFT_OUT) + TrialTestKit.receivedCount(starter, LEFT_OUT), "those who go are told nothing");
        Map<String, String> en = GuideTests.langFile("en_us"), de = GuideTests.langFile("de_de");
        CoreTests.eq(h, "Only those who defeated the First Ascendant may face him in the Great Rush.", en.get(LEFT_OUT), "the English line");
        CoreTests.eq(h, "Nur wer den Ersten Aufgestiegenen besiegt hat, darf sich ihm im Großen Ansturm stellen.", de.get(LEFT_OUT), "the German line");
        h.succeed();
    }

    /**
     * The Great Rush's condition names him in both languages (the altar shows it in a locked rush's cost; its three small
     * lines: TrialMenuTests measures them), and its cost is a seal per boss: eleven.
     */
    @GameTest(template = CoreTests.FLOOR, batch = RUSH)
    public static void theGreatRushAsksForHim(GameTestHelper h) {
        Map<String, String> en = GuideTests.langFile("en_us"), de = GuideTests.langFile("de_de");
        String key = "trial.celestialascent.rush.great.condition";
        CoreTests.eq(h, "Win the other three rushes and defeat the First Ascendant.", en.get(key), "the English condition");
        CoreTests.eq(h, "Gewinne die anderen drei Anstürme und besiege den Ersten Aufgestiegenen.", de.get(key), "the German condition");
        CoreTests.eq(h, 11, Rush.GREAT.seals(), "a seal per boss: eleven");
        h.succeed();
    }

    /**
     * The move's own steps (decision K): a Great Rush holds its colosseum and its Zenith (both saved: the flat keys the
     * current one's, Next the other, loaded back; a save without Next loads without one); at the Void Sovereign's pause the
     * next boss up and the Zenith current in one step, the colosseum handed back; then ARRIVING again, the last death
     * cleared; no second move; saved after it, the flat keys are the Zenith's and Next is gone.
     */
    @GameTest(template = CoreTests.FLOOR, batch = RUSH)
    public static void theMoveSwapsTheArenaFirst(GameTestHelper h) {
        var registries = h.getLevel().registryAccess();
        RunArena colosseum = new RunArena(ArenaKind.COLOSSEUM, Level.OVERWORLD, 3, new BlockPos(100, 101, 0));
        RunArena zenith = new RunArena(ArenaKind.ZENITH, Level.OVERWORLD, 5, new BlockPos(0, 101, 2048));
        TrialRun run = new TrialRun(UUID.randomUUID(), GlobalPos.of(Level.OVERWORLD, BlockPos.ZERO), colosseum, TrialRun.Kind.RUSH, Rush.GREAT,
                AscensionTier.I, TrialTimings.FAST, UUID.randomUUID(), List.of(), List.of(), 0, zenith);
        CoreTests.eq(h, List.of(colosseum, zenith), run.arenas(), "both arenas held, the current first");
        CompoundTag before = run.save(registries);
        CoreTests.eq(h, colosseum.slot(), before.getInt("Slot"), "the flat keys: the current arena's");
        h.assertTrue(before.contains("Next", Tag.TAG_COMPOUND), "the next arena under Next");
        TrialRun loaded = TrialRun.load(before, registries);
        h.assertTrue(loaded != null && colosseum.equals(loaded.arena()) && zenith.equals(loaded.next()), "both loaded back");
        CompoundTag older = before.copy();
        older.remove("Next");
        TrialRun old = TrialRun.load(older, registries);
        h.assertTrue(old != null && old.next() == null && colosseum.equals(old.arena()), "a save without Next: no next arena");
        for (int i = 0; i < 9; i++) run.nextBoss();
        CoreTests.eq(h, 9, run.bossIndex(), "the Void Sovereign's index");
        run.died(500);
        RunArena left = run.nextArena();
        CoreTests.eq(h, colosseum, left, "the colosseum handed back");
        CoreTests.eq(h, zenith, run.arena(), "the Zenith current");
        h.assertTrue(run.next() == null, "nothing next");
        CoreTests.eq(h, TrialRun.ZENITH_BOSS, run.bossType(), "his index");
        run.arriving(1234);
        CoreTests.eq(h, TrialRun.Phase.ARRIVING, run.phase(), "arriving again");
        CoreTests.eq(h, 1234L, run.deadline(), "until the arrival's end");
        CoreTests.eq(h, -1L, run.deathTick(), "the last death behind it");
        h.assertTrue(run.nextArena() == null, "no second move");
        CompoundTag after = run.save(registries);
        h.assertFalse(after.contains("Next"), "no Next after the move");
        CoreTests.eq(h, zenith.slot(), after.getInt("Slot"), "the flat keys: the Zenith's");
        CoreTests.eq(h, ArenaKind.ZENITH.key(), after.getString("Arena"), "its kind");
        h.succeed();
    }
}

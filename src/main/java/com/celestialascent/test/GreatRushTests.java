package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.trial.Rush;
import com.celestialascent.trial.TrialRecords;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.Map;

/** The Great Rush with him (spec §3.6; decision K): its condition, its best times dropped once. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class GreatRushTests {
    static final String RUSH = "b3b_rush";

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
     * stay; the save then writes Version 2, and a Great Rush time saved after it stays through the next load.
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
        CoreTests.eq(h, List.of(), r.best(Rush.GREAT, AscensionTier.I), "the ten-boss Great Rush time is gone");
        CoreTests.eq(h, List.of(), r.best(Rush.GREAT, AscensionTier.V), "at every tier");
        CoreTests.eq(h, List.of(new TrialRecords.Entry(3000, List.of("Ann"))), r.best(Rush.TITANS, AscensionTier.I), "the Titans' time stays");
        r.add(Rush.GREAT, AscensionTier.I, 15000, List.of("Bo"));
        CompoundTag saved = r.save(new CompoundTag(), registries);
        CoreTests.eq(h, TrialRecords.VERSION, saved.getInt("Version"), "the save writes its version");
        CoreTests.eq(h, 2, TrialRecords.VERSION, "version 2: the Great Rush with him");
        TrialRecords again = TrialRecords.load(saved, registries);
        CoreTests.eq(h, List.of(new TrialRecords.Entry(15000, List.of("Bo"))), again.best(Rush.GREAT, AscensionTier.I), "an eleven-boss time stays");
        CoreTests.eq(h, List.of(new TrialRecords.Entry(3000, List.of("Ann"))), again.best(Rush.TITANS, AscensionTier.I), "and so do the others");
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
}

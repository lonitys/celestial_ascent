package com.celestialascent.trial;

import com.celestialascent.boss.ascension.AscensionTier;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The server's best Trial times (B2b spec §3, decision D16): per rush and tier the fastest {@link #KEEP}, each with the
 * names of the players who won it, saved with the world (overworld data {@value #NAME}). The altar's menu shows them.
 */
public final class TrialRecords extends SavedData {
    public static final String NAME = "celestialascent_trial_records";
    /** Times kept per rush and tier. */
    public static final int KEEP = 5;
    /**
     * The save's version: 2 since the Great Rush holds the First Ascendant (B3b). A save below it holds Great Rush times of
     * ten bosses (previews 10 to 12), which {@link #load} drops once; the next save writes 2.
     */
    public static final int VERSION = 2;
    private static final Factory<TrialRecords> FACTORY = new Factory<>(TrialRecords::new, TrialRecords::load, null);

    /** One time: ticks from the first boss's spawn to the last boss's death, and the winners' names. */
    public record Entry(long ticks, List<String> names) {
        public Entry {
            names = List.copyOf(names);
        }
    }

    private final Map<String, List<Entry>> best = new LinkedHashMap<>();

    public static TrialRecords get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(FACTORY, NAME);
    }

    private static String key(Rush rush, AscensionTier tier) {
        return rush.key() + "/" + tier.number;
    }

    /** The best times of a rush and tier, fastest first. */
    public List<Entry> best(Rush rush, AscensionTier tier) {
        return List.copyOf(best.getOrDefault(key(rush, tier), List.of()));
    }

    /** Enters a win's time: its place (1 to {@link #KEEP}; a tie comes after the earlier time), or 0 when it is not among them. */
    public int add(Rush rush, AscensionTier tier, long ticks, List<String> names) {
        List<Entry> list = new ArrayList<>(best.getOrDefault(key(rush, tier), List.of()));
        int at = 0;
        while (at < list.size() && list.get(at).ticks() <= ticks) at++;
        if (at >= KEEP) return 0;
        list.add(at, new Entry(ticks, names));
        while (list.size() > KEEP) list.remove(list.size() - 1);
        best.put(key(rush, tier), list);
        setDirty();
        return at + 1;
    }

    /** Forgets a rush and tier's times: an operator's fix, GameTests (the test world keeps its data between runs). */
    public void clear(Rush rush, AscensionTier tier) {
        if (best.remove(key(rush, tier)) != null) setDirty();
    }

    /** A time as the menu and the chat show it: minutes, seconds, tenths ("12:34.5"). */
    public static String format(long ticks) {
        long tenths = Math.max(0, ticks) / 2;
        return String.format(Locale.ROOT, "%d:%02d.%d", tenths / 600, (tenths / 10) % 60, tenths % 10);
    }

    /** A time for the chat and the menu in the reader's language: "12:34.5", in German "12:34,5" (key trial.celestialascent.time). */
    public static MutableComponent time(long ticks) {
        long tenths = Math.max(0, ticks) / 2;
        return Component.translatable("trial.celestialascent.time", tenths / 600, String.format(Locale.ROOT, "%02d", (tenths / 10) % 60), tenths % 10);
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag lists = new ListTag();
        best.forEach((k, list) -> {
            CompoundTag t = new CompoundTag();
            t.putString("Key", k);
            ListTag entries = new ListTag();
            for (Entry e : list) {
                CompoundTag et = new CompoundTag();
                et.putLong("Ticks", e.ticks());
                ListTag names = new ListTag();
                for (String n : e.names()) names.add(StringTag.valueOf(n));
                et.put("Names", names);
                entries.add(et);
            }
            t.put("Entries", entries);
            lists.add(t);
        });
        tag.putInt("Version", VERSION);
        tag.put("Best", lists);
        return tag;
    }

    /** Public for the reload tests (ArenaEditData's pattern). */
    public static TrialRecords load(CompoundTag tag, HolderLookup.Provider registries) {
        TrialRecords r = new TrialRecords();
        boolean before = tag.getInt("Version") < VERSION; // a Great Rush of ten: its times go
        for (Tag t : tag.getList("Best", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) t;
            if (!c.contains("Key", Tag.TAG_STRING)) continue; // a list for no rush and tier
            if (before && c.getString("Key").startsWith(Rush.GREAT.key() + "/")) {
                r.setDirty(); // dropped once: the next save writes the version
                continue;
            }
            List<Entry> list = new ArrayList<>();
            for (Tag e : c.getList("Entries", Tag.TAG_COMPOUND)) {
                CompoundTag et = (CompoundTag) e;
                // No time: it would load as 0 ticks and hold first place for good. No time is negative. A time without names
                // is kept without them.
                if (!et.contains("Ticks", Tag.TAG_ANY_NUMERIC) || et.getLong("Ticks") < 0) continue;
                List<String> names = new ArrayList<>();
                for (Tag n : et.getList("Names", Tag.TAG_STRING)) names.add(n.getAsString());
                list.add(new Entry(et.getLong("Ticks"), names));
            }
            list.sort(Comparator.comparingLong(Entry::ticks));
            r.best.put(c.getString("Key"), list.size() > KEEP ? new ArrayList<>(list.subList(0, KEEP)) : list);
        }
        return r;
    }
}

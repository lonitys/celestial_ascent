package com.celestialascent.titans;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.ServerLevelData;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * The weather a level had before the Storm Titans' thunderstorm, kept for the level rather than for a titan: two titans
 * fighting at once in one level shared one sky, and each saved what it found, so the second one's "weather before" was
 * the first one's storm, put back as the world's weather when it died.
 * <ul>
 *   <li>A titan whose stage change starts the storm holds it ({@link #begin}); the first holder saves the weather before
 *       it (clear, rain and thunder times; raining, thundering), a later one keeps that save.</li>
 *   <li>A titan whose fight ends lets go ({@link #end}: its death, a discard; never a chunk unload, which keeps the storm
 *       and the save for the fight to resume). The last one to let go puts the weather before back, while the storm still
 *       runs (less than {@link StormTitan#STORM_TICKS} since it last began, still thundering). With the weather cycle
 *       turned off since the storm began ({@code doWeatherCycle} false), a storm still thundering is put back whatever
 *       its age: without the cycle it never ends by itself, and left alone it would thunder for ever.</li>
 *   <li>A storm over or changed (it ran out, a /weather command, a long unload) is the world's weather: the save, with
 *       its stale times, is dropped, and so are its holders (a titan unloaded for good holds nothing any more): the next
 *       storm starts afresh.</li>
 * </ul>
 * Saved with the level ({@link #NAME}), so it outlives the titans' unloads.
 */
public final class StormWeather extends SavedData {
    public static final String NAME = "celestialascent_storm_weather";

    /** The weather before the storm, or null while none is saved. */
    private CompoundTag before;
    /** Game time the storm last began. */
    private long start;
    /** The titans whose fight holds the storm. */
    private final Set<UUID> holders = new HashSet<>();

    private static final Factory<StormWeather> FACTORY = new Factory<>(StormWeather::new, StormWeather::load, null);

    public static StormWeather get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(FACTORY, NAME);
    }

    /** The titan {@code titan} starts the storm: saved weather before it if it is the first, the thunderstorm from now. */
    void begin(ServerLevel level, UUID titan) {
        ServerLevelData d = (ServerLevelData) level.getLevelData();
        if (before != null && stale(level)) forget();
        if (before == null) {
            CompoundTag w = new CompoundTag();
            w.putInt("ClearTime", d.getClearWeatherTime());
            w.putInt("RainTime", d.getRainTime());
            w.putInt("ThunderTime", d.getThunderTime());
            w.putBoolean("Raining", d.isRaining());
            w.putBoolean("Thundering", d.isThundering());
            before = w;
            holders.clear();
        }
        holders.add(titan);
        level.setWeatherParameters(0, StormTitan.STORM_TICKS, true, true);
        start = level.getGameTime();
        setDirty();
    }

    /**
     * The titan {@code titan}'s fight is over: it lets go; the last one puts the weather before back, if the storm still
     * runs ({@link #stale}), or still thunders while the weather cycle is off (a storm the cycle can no longer end: its
     * age says nothing then).
     */
    void end(ServerLevel level, UUID titan) {
        if (!holders.remove(titan)) return;
        setDirty();
        if (!holders.isEmpty() || before == null) return;
        boolean cycleOff = !level.getGameRules().getBoolean(GameRules.RULE_WEATHER_CYCLE);
        if (!stale(level) || (cycleOff && level.getLevelData().isThundering())) {
            ServerLevelData d = (ServerLevelData) level.getLevelData();
            d.setClearWeatherTime(before.getInt("ClearTime"));
            d.setRainTime(before.getInt("RainTime"));
            d.setThunderTime(before.getInt("ThunderTime"));
            d.setRaining(before.getBoolean("Raining"));
            d.setThundering(before.getBoolean("Thundering"));
        }
        before = null;
    }

    /** Whether the storm is over or changed: older than its time, or no longer thundering. */
    private boolean stale(ServerLevel level) {
        return level.getGameTime() - start >= StormTitan.STORM_TICKS || !level.getLevelData().isThundering();
    }

    private void forget() {
        before = null;
        holders.clear();
        setDirty();
    }

    /** Whether a weather before the storm is saved (a GameTest hook). */
    public boolean saved() {
        return before != null;
    }

    /** Whether that titan holds the storm (a GameTest hook). */
    public boolean holds(UUID titan) {
        return holders.contains(titan);
    }

    /** GameTest hook: the storm began at {@code gameTime} (as if the level were loaded again much later). */
    public void backdate(long gameTime) {
        start = gameTime;
        setDirty();
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider lookup) {
        if (before != null) tag.put("Before", before.copy());
        tag.putLong("Start", start);
        ListTag list = new ListTag();
        for (UUID u : holders) list.add(NbtUtils.createUUID(u));
        tag.put("Holders", list);
        return tag;
    }

    private static StormWeather load(CompoundTag tag, HolderLookup.Provider lookup) {
        StormWeather w = new StormWeather();
        w.before = tag.contains("Before", Tag.TAG_COMPOUND) ? tag.getCompound("Before").copy() : null;
        w.start = tag.getLong("Start");
        for (Tag t : tag.getList("Holders", Tag.TAG_INT_ARRAY)) w.holders.add(NbtUtils.loadUUID(t));
        return w;
    }
}

package com.celestialascent.trial;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.BossDrops;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.boss.difficulty.BossReference;
import com.celestialascent.economy.Coins;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Set;

/**
 * The Trial's rushes (B2b spec §3, decision D1): three by region and the Great Rush of every boss. A rush's bosses are
 * the ladder ({@link BossReference#BOSSES}) filtered by membership, so they come in ladder order and the Great Rush takes
 * B3's boss as soon as B3 adds its row. The cost and reward math here is pure (decisions D4 and F): what a run costs
 * and pays, the same on the server and in the altar's screen.
 */
public enum Rush implements StringRepresentable {
    TITANS("titans", Set.of("frost_titan", "tide_titan", "storm_titan", "magma_titan")),
    EMPIRE_ABYSS("empire_abyss", Set.of("sentinel_construct", "ender_colossus", "void_sovereign")),
    STARS("stars", Set.of("astral_seraph", "nebula_leviathan", "sun_herald")),
    GREAT("great", null);

    /** A win's splitters and coins: this many times a single win's splitters and the bosses' mean coin loot (spec §3). */
    public static final double REWARD = 1.5;

    private final String key;
    private final List<ResourceLocation> bosses;

    Rush(String key, @Nullable Set<String> members) {
        this.key = key;
        this.bosses = BossReference.BOSSES.stream().filter(id -> members == null || members.contains(id))
                .map(id -> ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, id)).toList();
    }

    /** Its key: lang keys, saves, the rush trophy's block state. */
    public String key() {
        return key;
    }

    @Override
    public String getSerializedName() {
        return key;
    }

    /** Its bosses (their ids), in ladder order. */
    public List<ResourceLocation> bosses() {
        return bosses;
    }

    public static @Nullable Rush byKey(String key) {
        for (Rush r : values()) if (r.key.equals(key)) return r;
        return null;
    }

    public static @Nullable Rush byIndex(int i) {
        return i >= 0 && i < values().length ? values()[i] : null;
    }

    /** "Titans", "Empire & Abyss", "Stars", "Great Rush". */
    public MutableComponent title() {
        return Component.translatable("trial.celestialascent.rush." + key);
    }

    /** What opens it: "Defeat all four Elemental Titans once." */
    public MutableComponent condition() {
        return Component.translatable("trial.celestialascent.rush." + key + ".condition");
    }

    /** Ascension Seals a run costs: one per boss, at every tier (decision D4). */
    public int seals() {
        return bosses.size();
    }

    /** Splitters of each boss a run at {@code tier} costs: as a single summon (III 1, IV 2, V 3). */
    public int splittersPerBoss(AscensionTier tier) {
        return tier.splitters();
    }

    /** Splitters of each boss a win at {@code tier} pays: a single win's x{@link #REWARD}, rounded down (II 1, III 3, IV 4, V 6; I none). */
    public int splitterReward(AscensionTier tier) {
        return (int) Math.floor(REWARD * tier.splitterReward());
    }

    /** Coins a win pays (fixed, not rolled): x{@link #REWARD} the sum of the bosses' mean coin loot, rounded down. */
    public long coins() {
        long twice = 0;
        for (ResourceLocation boss : bosses) twice += coinsTwice(boss);
        return (long) Math.floor(twice * REWARD / 2);
    }

    /** Twice the mean coin loot of one boss: per coin pool of its BossDrops entry (min + max) x the coin's value; 0 without an entry. */
    public static long coinsTwice(ResourceLocation boss) {
        var type = BuiltInRegistries.ENTITY_TYPE.getOptional(boss);
        if (type.isEmpty()) return 0;
        var entry = BossDrops.of(type.get());
        if (entry.isEmpty()) return 0;
        long sum = 0;
        for (BossDrops.Drop d : entry.get().drops()) sum += (long) (d.min() + d.max()) * Coins.unitValue(new ItemStack(d.item().get()));
        return sum;
    }
}

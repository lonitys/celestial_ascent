package com.celestialascent.boss.ascension;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.difficulty.BossReference;
import com.celestialascent.core.CAReg;
import com.celestialascent.progress.Progress;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Each player's Ascension tiers (B2a spec §2), a player attachment copied on death: per boss (its id) the highest tier
 * won and the tiers whose trophy was given. A boss's tiers open with its first kill: a player who has the boss in their
 * {@link Progress} counts as having won tier I ({@link #highest}), so old saves need no conversion.
 */
public final class AscensionProgress {
    /**
     * One boss: the highest tier won here (0: none recorded; the migration reads {@link Progress} on top) and the trophies
     * given (bit n for tier n).
     */
    public record Entry(int highest, int trophies) {
        public static final Codec<Entry> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.fieldOf("highest").forGetter(Entry::highest),
                Codec.INT.optionalFieldOf("trophies", 0).forGetter(Entry::trophies)).apply(i, Entry::new));
        public static final Entry NONE = new Entry(0, 0);
    }

    public static final Codec<AscensionProgress> CODEC = Codec.unboundedMap(ResourceLocation.CODEC, Entry.CODEC)
            .xmap(AscensionProgress::new, p -> Map.copyOf(p.entries));

    public static final Supplier<AttachmentType<AscensionProgress>> TYPE = CAReg.ATTACHMENTS.register("ascension",
            () -> AttachmentType.builder(() -> new AscensionProgress(Map.of())).serialize(CODEC).copyOnDeath().build());

    private final Map<ResourceLocation, Entry> entries;

    public AscensionProgress(Map<ResourceLocation, Entry> entries) {
        this.entries = new HashMap<>(entries);
    }

    public static AscensionProgress get(Player p) {
        return p.getData(TYPE);
    }

    /** This boss's entry as stored ({@link Entry#NONE} for none). */
    public Entry entry(ResourceLocation boss) {
        return entries.getOrDefault(boss, Entry.NONE);
    }

    /** The highest tier this player has won at that boss (0 to 5): the stored one, at least 1 with a kill in Progress. */
    public static int highest(Player p, ResourceLocation boss) {
        int own = Math.max(0, Math.min(AscensionTier.MAX, get(p).entry(boss).highest()));
        return Math.max(own, Progress.has(p, boss) ? 1 : 0);
    }

    /** The highest tier this player may select at that boss: the one after the highest won, at most V (never killed: I). */
    public static AscensionTier unlocked(Player p, ResourceLocation boss) {
        return AscensionTier.of(highest(p, boss) + 1);
    }

    /**
     * The group rule (spec §2): after a win at tier {@code tier}, a participant who had won {@code won} has won
     * {@code max(won, min(won + 1, tier))}; in unlocked tiers that is the spec's {@code min(own + 1, N + 1)}, never lower.
     */
    public static int afterWin(int won, int tier) {
        return Math.max(won, Math.min(won + 1, tier));
    }

    /**
     * Records a win at {@code tier} for one participant under the group rule ({@link #afterWin}, from {@link #highest}),
     * and sends the Codex its new number. Returns whether the highest tier won rose. Public for B2b's rush.
     */
    public static boolean recordWin(ServerPlayer p, ResourceLocation boss, AscensionTier tier) {
        int before = highest(p, boss), after = afterWin(before, tier.number);
        AscensionProgress progress = get(p);
        Entry e = progress.entry(boss);
        if (after > e.highest()) {
            progress.entries.put(boss, new Entry(after, e.trophies()));
            p.setData(TYPE, progress); // marks the attachment for saving
            sync(p);
        }
        return after > before;
    }

    /** Marks the trophy of that boss and tier as given: true the first time (never for tier I), false after. Public for B2b's rush. */
    public static boolean claimTrophy(ServerPlayer p, ResourceLocation boss, AscensionTier tier) {
        if (!tier.hasTrophy()) return false;
        AscensionProgress progress = get(p);
        Entry e = progress.entry(boss);
        int bit = 1 << tier.number;
        if ((e.trophies() & bit) != 0) return false;
        progress.entries.put(boss, new Entry(e.highest(), e.trophies() | bit));
        p.setData(TYPE, progress);
        return true;
    }

    /**
     * Unmarks the trophy of that boss and tier, so the next first win there pays it again: for a claim whose trophy never
     * came (the boss's death claimed it, then the boss was removed before the payout). True if it was marked. Public for
     * B2b's rush.
     */
    public static boolean releaseTrophy(ServerPlayer p, ResourceLocation boss, AscensionTier tier) {
        AscensionProgress progress = get(p);
        Entry e = progress.entry(boss);
        int bit = 1 << tier.number;
        if ((e.trophies() & bit) == 0) return false;
        progress.entries.put(boss, new Entry(e.highest(), e.trophies() & ~bit));
        p.setData(TYPE, progress);
        return true;
    }

    /** Whether that boss's trophy of that tier was given to this player. */
    public static boolean hasTrophy(Player p, ResourceLocation boss, AscensionTier tier) {
        return (get(p).entry(boss).trophies() & (1 << tier.number)) != 0;
    }

    /** Sets the highest tier won at a boss (0 to 5), trophies kept: GameTests, the showcase, an operator's fix. */
    public static void set(ServerPlayer p, ResourceLocation boss, int highest) {
        AscensionProgress progress = get(p);
        Entry e = progress.entry(boss);
        progress.entries.put(boss, new Entry(Math.max(0, Math.min(AscensionTier.MAX, highest)), e.trophies()));
        p.setData(TYPE, progress);
        sync(p);
    }

    /** The highest tier won at each boss of the ladder ({@link BossReference#BOSSES}), in its order (the Codex's front page). */
    public static Map<ResourceLocation, Integer> wonByBoss(Player p) {
        Map<ResourceLocation, Integer> out = new LinkedHashMap<>();
        for (String id : BossReference.BOSSES) {
            ResourceLocation rl = ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, id);
            out.put(rl, highest(p, rl));
        }
        return out;
    }

    /** Sends the player's tiers to its client; nothing for mock players and clients without the mod. */
    public static void sync(ServerPlayer p) {
        if (p.connection == null || !p.connection.hasChannel(AscensionSync.TYPE)) return;
        PacketDistributor.sendToPlayer(p, new AscensionSync(wonByBoss(p)));
    }
}

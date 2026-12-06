package com.celestialascent.trial;

import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.core.CAReg;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.attachment.AttachmentType;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Each player's Trial wins (B2b decision F), a player attachment copied on death: per rush (its key) the highest tier won
 * and the tiers whose first-win reward (a rush trophy and a Trial Star) was given (bit n for tier n, I included). The
 * Great Rush opens with the other three won at any tier (Rush.unlocked).
 */
public final class TrialProgress {
    public record Entry(int highest, int firsts) {
        public static final Codec<Entry> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.fieldOf("highest").forGetter(Entry::highest),
                Codec.INT.optionalFieldOf("firsts", 0).forGetter(Entry::firsts)).apply(i, Entry::new));
        public static final Entry NONE = new Entry(0, 0);
    }

    public static final Codec<TrialProgress> CODEC = Codec.unboundedMap(Codec.STRING, Entry.CODEC)
            .xmap(TrialProgress::new, p -> Map.copyOf(p.entries));

    public static final Supplier<AttachmentType<TrialProgress>> TYPE = CAReg.ATTACHMENTS.register("trial",
            () -> AttachmentType.builder(() -> new TrialProgress(Map.of())).serialize(CODEC).copyOnDeath().build());

    private final Map<String, Entry> entries;

    public TrialProgress(Map<String, Entry> entries) {
        this.entries = new HashMap<>(entries);
    }

    public static TrialProgress get(Player p) {
        return p.getData(TYPE);
    }

    public Entry entry(Rush rush) {
        return entries.getOrDefault(rush.key(), Entry.NONE);
    }

    /** The highest tier this player has won the rush at (0: never won). */
    public static int highest(Player p, Rush rush) {
        return Math.max(0, Math.min(AscensionTier.MAX, get(p).entry(rush).highest()));
    }

    public static boolean won(Player p, Rush rush) {
        return highest(p, rush) >= 1;
    }

    /** The tiers whose first win this player has had (bit n for tier n). */
    public static int firstWins(Player p, Rush rush) {
        return get(p).entry(rush).firsts();
    }

    public static boolean firstWon(Player p, Rush rush, AscensionTier tier) {
        return (firstWins(p, rush) & (1 << tier.number)) != 0;
    }

    /** Marks the first win of this rush and tier: true the first time (its trophy and Trial Star are due), false after. */
    public static boolean claimFirst(ServerPlayer p, Rush rush, AscensionTier tier) {
        TrialProgress progress = get(p);
        Entry e = progress.entry(rush);
        int bit = 1 << tier.number;
        if ((e.firsts() & bit) != 0) return false;
        progress.entries.put(rush.key(), new Entry(e.highest(), e.firsts() | bit));
        p.setData(TYPE, progress);
        return true;
    }

    /** Records a win of the rush at {@code tier}: the highest tier won never drops. */
    public static void recordWin(ServerPlayer p, Rush rush, AscensionTier tier) {
        TrialProgress progress = get(p);
        Entry e = progress.entry(rush);
        if (tier.number <= e.highest()) return;
        progress.entries.put(rush.key(), new Entry(tier.number, e.firsts()));
        p.setData(TYPE, progress);
    }

    /** Sets the highest tier won, first wins kept: GameTests, the showcase, an operator's fix. */
    public static void set(ServerPlayer p, Rush rush, int highest) {
        TrialProgress progress = get(p);
        Entry e = progress.entry(rush);
        progress.entries.put(rush.key(), new Entry(Math.max(0, Math.min(AscensionTier.MAX, highest)), e.firsts()));
        p.setData(TYPE, progress);
    }
}

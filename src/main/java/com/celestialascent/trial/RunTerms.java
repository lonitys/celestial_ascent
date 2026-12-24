package com.celestialascent.trial;

import com.celestialascent.boss.ascension.AscensionTier;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * What a kind of run asks of its start (B3a decisions D1, D6, I): {@link TrialStart} runs the shared checks (dead or
 * spectating, the arena's level, at the altar, a run at the altar, the starter in a run, a free slot of {@link #arenaKind},
 * the arena placed) and asks these terms for the rest. The rushes' are {@link RushTerms}; the Zenith's are
 * {@code zenith.ZenithTerms}.
 */
public interface RunTerms {
    TrialRun.Kind kind();

    /** The rush of a RUSH run; null for any other kind. */
    @Nullable Rush rush();

    ArenaKind arenaKind();

    /** The start of the kind's texts: the shared refusals are {@code <prefix>refuse.<why>} (for example {@code trial.celestialascent.}). */
    String textPrefix();

    /** Whether the start is switched off on this server (checked first). */
    boolean off();

    /** The kind's own refusal of this starter at this tier (checked after the shared ones, before the free slot), or null. */
    @Nullable Component refusal(ServerPlayer starter, AscensionTier tier);

    /** Whether a player near the altar who passes the shared roster checks goes along. */
    default boolean mayGo(ServerPlayer p) {
        return true;
    }

    /** A player near the altar who may not go along is told why (once, as the run starts). */
    default void tellLeftOut(ServerPlayer p) {}

    /** Takes the price from the starter (who passed {@link #refusal}); returns copies of what was taken, kept for a refund. */
    List<ItemStack> pay(ServerPlayer starter, AscensionTier tier);
}

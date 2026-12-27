package com.celestialascent.evolution.perk;

import com.celestialascent.core.CAReg;
import com.celestialascent.evolution.Stages;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.registries.DeferredHolder;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;
import java.util.List;

/**
 * The perks on a piece of gear (spec §3; the {@code celestialascent:perks} component): one choice of two for every stage
 * from II to V. An absent component means no choice at all, and the component is never stored all NONE, so a piece whose
 * choices are cleared is equal again to one that never had any (decision C.10). What a perk does lives in the build's
 * dispatch (evolution.build), never in the stack.
 */
public final class Perks {
    private Perks() {}

    /** The first stage with a perk choice: stage II. */
    public static final int FIRST_STAGE = 2;

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<PerkChoices>> PERKS =
            CAReg.COMPONENTS.registerComponentType("perks", b -> b.persistent(PerkChoices.CODEC).networkSynchronized(PerkChoices.STREAM_CODEC));

    /** Re-choosing a reached stage's perk (spec §3.1), in coins: II a Titan Aster, III five, IV an Ender Aster, V five. */
    private static final long[] RECHOOSE_COST = {1_000, 5_000, 10_000, 50_000};
    /** What a piece without reached perks answers: one shared list. */
    private static final List<PerkId> NO_PERKS = List.of();

    /** What re-choosing the perk of {@code stage} (II to V) costs. */
    public static long rechooseCost(int stage) {
        if (stage < FIRST_STAGE || stage > Stages.MAX_STAGE) throw new IllegalArgumentException("no perk at stage " + stage);
        return RECHOOSE_COST[stage - FIRST_STAGE];
    }

    /**
     * Whether the piece has at least one choice. A value with none (written by hand, a command or a loot table; the helpers
     * never store one) is no build, as an absent component.
     */
    public static boolean has(ItemStack s) {
        return !choices(s).isEmpty();
    }

    /** The piece's choices; NONE when it has none. */
    public static PerkChoices choices(ItemStack s) {
        return s.getOrDefault(PERKS.get(), PerkChoices.NONE);
    }

    /** The choice of a stage (II to V); NONE when there is none. */
    public static PerkOption choice(ItemStack s, int stage) {
        return choices(s).get(stage);
    }

    /** Sets {@code stage}'s choice; when no stage is left with one, the component goes. */
    public static void set(ItemStack s, int stage, PerkOption option) {
        PerkChoices next = choices(s).with(stage, option);
        if (next.isEmpty()) s.remove(PERKS.get());
        else s.set(PERKS.get(), next);
    }

    public static void clear(ItemStack s) {
        s.remove(PERKS.get());
    }

    /** Whether the piece has reached {@code stage}, a stage with a perk (II up to its own). */
    public static boolean reached(ItemStack s, int stage) {
        return stage >= FIRST_STAGE && stage <= Stages.stage(s);
    }

    /** The stage whose pick is pending (decision B.1): the next one of evolving gear below the last stage, else 0. */
    public static int nextStage(ItemStack s) {
        int st = Stages.stage(s);
        return st >= 1 && st < Stages.MAX_STAGE ? st + 1 : 0;
    }

    /** Whether a reached stage has no choice (an older piece, or one whose perks were cleared): chosen for free (decision B.2). */
    public static boolean emptyReached(ItemStack s, int stage) {
        return reached(s, stage) && choice(s, stage) == PerkOption.NONE;
    }

    /** The chosen perk of a stage (reached or pending), or null: no choice, or no evolving gear. */
    public static @Nullable PerkId perk(ItemStack s, int stage) {
        PerkKind kind = PerkKind.of(s);
        return kind == null ? null : PerkId.of(kind, stage, choice(s, stage));
    }

    /**
     * The chosen perks of the stages the piece has reached (II up to its own), in stage order: the ones that act. Immutable;
     * a piece without any is answered with one shared empty list (the dispatch asks for every piece at every event).
     */
    public static List<PerkId> reachedPerks(ItemStack s) {
        PerkChoices c = choices(s);
        if (c.isEmpty()) return NO_PERKS;
        PerkKind kind = PerkKind.of(s);
        int last = Math.min(Stages.stage(s), Stages.MAX_STAGE);
        if (kind == null || last < FIRST_STAGE) return NO_PERKS;
        PerkId[] out = new PerkId[last - FIRST_STAGE + 1];
        int n = 0;
        for (int stage = FIRST_STAGE; stage <= last; stage++) {
            PerkId id = PerkId.of(kind, stage, c.get(stage));
            if (id != null) out[n++] = id;
        }
        return n == 0 ? NO_PERKS : List.of(Arrays.copyOf(out, n));
    }

    /** The pending pick (decision B.1): the chosen perk of the next stage, or null. */
    public static @Nullable PerkId pendingPerk(ItemStack s) {
        int next = nextStage(s);
        return next == 0 ? null : perk(s, next);
    }
}

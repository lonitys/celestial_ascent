package com.celestialascent.core.station;

import com.celestialascent.boss.difficulty.BossReference;
import com.celestialascent.evolution.Stages;
import com.celestialascent.evolution.perk.PerkOption;
import com.celestialascent.evolution.perk.Perks;
import com.celestialascent.evolution.socket.Sockets;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

/**
 * The station menu's button ids (decision D.6, the TrialAltarMenu.button pattern): one table for the screen, which sends
 * them (handleInventoryButtonClick), the menu, which decodes them ({@link #decode}), and the tests; nothing else writes
 * an id. The tabs are 0 to 2; the next stage's pending pick 10 + the option (A 0, B 1); the free choice of an empty
 * reached stage 20 + (stage - 2) x 2 + the option; the paid re-choice of a reached stage 30 + the same; a splitter into
 * socket frame f 40 + f; the confirm of an upgrade into the next set 60; a splitter out of frame f of a piece with n
 * filled sockets 100 + ((n - 1) x 3 + f) x {@link #REMOVE_STRIDE} + the index of the boss expected there
 * ({@link #bossIndex}: a ladder boss's place, or one place after them for any boss off the ladder), 100 to 207, never
 * sent for a frame past the filled ones. A removal moves the later sockets up,
 * so a second press sent before the screen saw the first one's answer would name the next splitter by its frame alone,
 * and with one boss stacked in every socket by its boss too: with the boss and the count of filled sockets in its id, the
 * server refuses it unless the piece still has that many and that frame still holds that boss.
 */
public final class StationButtons {
    private StationButtons() {}

    public static final int TAB_EVOLVE = 0, TAB_PERKS = 1, TAB_SOCKETS = 2;
    public static final int PICK = 10;
    public static final int CHOOSE = 20;
    public static final int RECHOOSE = 30;
    public static final int INSERT = 40;
    public static final int CONFIRM_UPGRADE = 60;
    public static final int REMOVE = 100;
    /**
     * A removal's ids per count of filled sockets and frame: one per ladder boss (BossReference.BOSSES order), then one for
     * any boss off the ladder (a removed boss, another mod's id), whose splitter comes out like any other.
     */
    public static final int REMOVE_STRIDE = BossReference.BOSSES.size() + 1;

    private static final int TABS = 3;
    /** The stages with a perk choice: II to V. */
    private static final int STAGES = Stages.MAX_STAGE - Perks.FIRST_STAGE + 1;

    public enum Kind { TAB, PICK, CHOOSE, RECHOOSE, INSERT, REMOVE, CONFIRM_UPGRADE }

    /**
     * A decoded button: its kind and what it names (a tab; a stage II to V and an option; a socket frame 0 to 2; for a
     * removal the boss expected in that frame, as {@link #bossIndex}, and how many sockets were filled when it was
     * pressed, 1 to 3). A field the kind does not use is -1 (tab, frame, boss), 0 (stage, filled) or NONE (option).
     */
    public record Button(Kind kind, int tab, int stage, PerkOption option, int frame, int boss, int filled) {
        /** The tab whose screen shows this button (the server refuses it from another); -1 for a tab button. */
        public int needsTab() {
            return switch (kind) {
                case TAB -> -1;
                case PICK, CONFIRM_UPGRADE -> TAB_EVOLVE;
                case CHOOSE, RECHOOSE -> TAB_PERKS;
                case INSERT, REMOVE -> TAB_SOCKETS;
            };
        }
    }

    public static int tab(int tab) {
        if (tab < 0 || tab >= TABS) throw new IllegalArgumentException("no tab " + tab);
        return tab;
    }

    public static int pick(PerkOption o) {
        return PICK + index(o);
    }

    public static int choose(int stage, PerkOption o) {
        return CHOOSE + stageIndex(stage) * 2 + index(o);
    }

    public static int rechoose(int stage, PerkOption o) {
        return RECHOOSE + stageIndex(stage) * 2 + index(o);
    }

    public static int insert(int frame) {
        return INSERT + frame(frame);
    }

    /**
     * The removal of the splitter in socket {@code frame}, made for the boss {@code boss} the screen shows there on a piece
     * with {@code filled} sockets filled. A socket holding a boss off the ladder (a boss no longer on it) has one too, under
     * the place {@link #bossIndex} gives every such id: its splitter comes back as it went in.
     */
    public static int remove(int frame, ResourceLocation boss, int filled) {
        if (filled < 1 || filled > Sockets.MAX) throw new IllegalArgumentException("no removal from " + filled + " filled sockets");
        if (frame(frame) >= filled) throw new IllegalArgumentException("no splitter in frame " + frame + " of " + filled + " filled sockets");
        return REMOVE + ((filled - 1) * Sockets.MAX + frame) * REMOVE_STRIDE + bossIndex(boss);
    }

    /**
     * A socketed boss's place in a removal's id: its index in BossReference.BOSSES, or BOSSES.size() (the stride's last
     * place) for any other id.
     */
    public static int bossIndex(ResourceLocation boss) {
        int i = Sockets.known(boss) ? BossReference.BOSSES.indexOf(boss.getPath()) : -1;
        return i < 0 ? BossReference.BOSSES.size() : i;
    }

    /** The button of an id, or null for an id that names none (a client is never trusted with its ids). */
    public static @Nullable Button decode(int id) {
        if (id >= 0 && id < TABS) return new Button(Kind.TAB, id, 0, PerkOption.NONE, -1, -1, 0);
        if (id >= PICK && id < PICK + 2) return new Button(Kind.PICK, -1, 0, option(id - PICK), -1, -1, 0);
        if (id >= CHOOSE && id < CHOOSE + STAGES * 2) {
            return new Button(Kind.CHOOSE, -1, Perks.FIRST_STAGE + (id - CHOOSE) / 2, option((id - CHOOSE) % 2), -1, -1, 0);
        }
        if (id >= RECHOOSE && id < RECHOOSE + STAGES * 2) {
            return new Button(Kind.RECHOOSE, -1, Perks.FIRST_STAGE + (id - RECHOOSE) / 2, option((id - RECHOOSE) % 2), -1, -1, 0);
        }
        if (id >= INSERT && id < INSERT + Sockets.MAX) return new Button(Kind.INSERT, -1, 0, PerkOption.NONE, id - INSERT, -1, 0);
        if (id == CONFIRM_UPGRADE) return new Button(Kind.CONFIRM_UPGRADE, -1, 0, PerkOption.NONE, -1, -1, 0);
        if (id >= REMOVE && id < REMOVE + Sockets.MAX * Sockets.MAX * REMOVE_STRIDE) {
            int pair = (id - REMOVE) / REMOVE_STRIDE, filled = pair / Sockets.MAX + 1, frame = pair % Sockets.MAX;
            if (frame >= filled) return null; // no splitter there: never sent
            return new Button(Kind.REMOVE, -1, 0, PerkOption.NONE, frame, (id - REMOVE) % REMOVE_STRIDE, filled);
        }
        return null;
    }

    private static int index(PerkOption o) {
        return switch (o) {
            case A -> 0;
            case B -> 1;
            case NONE -> throw new IllegalArgumentException("no button for NONE");
        };
    }

    private static PerkOption option(int index) {
        return index == 0 ? PerkOption.A : PerkOption.B;
    }

    private static int stageIndex(int stage) {
        if (stage < Perks.FIRST_STAGE || stage > Stages.MAX_STAGE) throw new IllegalArgumentException("no perk at stage " + stage);
        return stage - Perks.FIRST_STAGE;
    }

    private static int frame(int frame) {
        if (frame < 0 || frame >= Sockets.MAX) throw new IllegalArgumentException("no socket frame " + frame);
        return frame;
    }
}

package com.celestialascent.ascendant.finale;

import com.celestialascent.ascendant.FirstAscendant;
import com.celestialascent.boss.ArenaEditData;
import com.celestialascent.boss.ArenaEdits;
import com.celestialascent.zenith.ZenithArena;
import com.celestialascent.zenith.ZenithBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * The seams' break (spec §2.3; decisions D, E): at his break every seam column of a Zenith throne goes to air through the
 * floor's three layers, as his arena edits ({@link ArenaEdits}) under {@link #TAG}, spread evenly from C outward over the
 * break's ticks 70 to 100 ({@link #dueBy}), each tick's ring heard as one low crack at C. Only a column topped with seam
 * stone breaks: the seam pattern never cuts through a real island's stone (a knight whose home over Zenith Stone is not
 * a throne's C). Its top first: a column whose top the arena refuses (a claim) stays whole, a bridge. Where the arena
 * refuses his changes altogether, the platform stays whole. At tick 68 the players standing on seams move to the nearest
 * island edge ({@link #movePlayers}). The tag is plain and never expires: no realm teardown touches it, his removal
 * restores it (restoreForGood), and the slot's next placement stamps the template anew.
 * <p>C's own column is never broken, whatever the geometry says: Finale reads the throne from its floor block after a
 * reload (FirstAscendant.throne), so no edit of the break may change it.
 */
public final class SeamBreak {
    /** The seams' tag: plain (not fixed: nobody breaks air), not a realm tag, no expiry. */
    public static final String TAG = "finale/seams";
    /** Seam columns on the template, and the edits they take (three layers each). */
    public static final int SEAM_COLUMNS = 1406, SEAM_EDITS = 3 * SEAM_COLUMNS;
    /** The break's beats for the seams, in its cinematic ticks (plain: scaled, Finale.beat). */
    public static final int MOVE_PLAYERS = 68, SEAMS_FROM = 70, SEAMS_TO = 100;
    /** A player on a seam counts as standing on it with its feet within this of the floor's top. */
    public static final double ON_FLOOR = 1.5;
    /** The crack of a ring breaking: heard over the whole box (16 blocks a unit of volume), low. */
    static final float CRACK_VOLUME = 3f, CRACK_PITCH = 0.5f;

    private final FinaleHost host;
    private final Finale finale;
    /** Saved ({@code SeamsBroken}): the islands are final for this life ({@link #settled}). */
    private boolean settled;
    /** Not saved: the seam columns taken this life, in {@link ZenithArena#seamsOutward}'s order; players moved. */
    private int taken;
    private boolean moved;

    SeamBreak(FinaleHost host, Finale finale) {
        this.host = host;
        this.finale = finale;
    }

    /**
     * Whether the islands are final for this life: the seams broken, or kept whole for good by an arena that refused his
     * changes. Not whether the islands stand apart: on a refusing arena it is true and every seam stands.
     */
    public boolean settled() {
        return settled;
    }

    void load(boolean wasSettled) {
        settled = wasSettled;
        taken = 0;
        moved = false;
    }

    /**
     * How many seam columns are due by break tick {@code t} of a scene of {@code length}: none before its tick 70, all from
     * its 100, evenly between (some 46 a tick at the cinematic 140).
     */
    public static int dueBy(long t, int length) {
        int from = Finale.beat(SEAMS_FROM, length), to = Finale.beat(SEAMS_TO, length);
        if (t < from) return 0;
        if (t >= to) return SEAM_COLUMNS;
        return (int) Math.min(SEAM_COLUMNS, Math.ceil(SEAM_COLUMNS * (double) (t - from + 1) / (to - from + 1)));
    }

    /** One step of the break at its tick {@code t}: on a throne whose arena lets him, the players moved at 68, the seams due. */
    void breakTick(long t, int length) {
        if (settled || !finale.onThrone()) return;
        if (!host.arena().allowed()) {
            if (t >= Finale.beat(SEAMS_TO, length)) settled = true; // refused: the platform stays whole
            return;
        }
        if (!moved && t >= Finale.beat(MOVE_PLAYERS, length)) {
            moved = true;
            movePlayers();
        }
        takeUpTo(dueBy(t, length));
    }

    /**
     * The players on seams moved now, once this life, where his arena lets him (a break resumed after a reload, or a knight
     * that came into stage 5 past it, before every seam goes at once): as at the break's tick 68.
     */
    void movePlayersOnce() {
        if (moved || settled || !finale.onThrone() || !host.arena().allowed()) return;
        moved = true;
        movePlayers();
    }

    /** Every seam at once (a break resumed after a reload, a knight that came past it): idempotent per column. */
    void breakAll() {
        if (settled || !finale.onThrone()) return;
        if (host.arena().allowed()) takeUpTo(SEAM_COLUMNS);
        settled = true;
    }

    /** The seam columns up to the {@code n}th taken; one crack at C if any of them broke now. */
    private void takeUpTo(int n) {
        List<ZenithArena.Column> seams = ZenithArena.seamsOutward();
        BlockPos c = finale.centre();
        int broke = 0;
        while (taken < Math.min(n, seams.size())) {
            ZenithArena.Column s = seams.get(taken++);
            if (s.dx() == 0 && s.dz() == 0) continue; // C's own floor block: the throne is read from it
            if (breakColumn(c.offset(s.dx(), 0, s.dz()))) broke++;
        }
        if (broke > 0) crack(c);
        if (taken >= seams.size()) settled = true;
    }

    /**
     * A seam column (floor level: the air block over its top) to air through the floor's three layers, its top first. Only
     * a column topped with seam stone: one gone already, or topped with anything else (a real island's Zenith Stone), is
     * left; one whose top the arena refuses stays whole. True if its top went.
     */
    private boolean breakColumn(BlockPos column) {
        Level level = host.level();
        BlockPos top = column.below();
        if (!level.getBlockState(top).is(ZenithBlocks.ZENITH_SEAM_STONE.get())) return false;
        if (!host.arena().set(top, Blocks.AIR.defaultBlockState(), TAG, ArenaEditData.FOREVER)) return false;
        for (int y = 2; y <= ZenithArena.FLOOR_THICK; y++) {
            BlockPos pos = column.below(y);
            if (floorBlock(level.getBlockState(pos))) host.arena().set(pos, Blocks.AIR.defaultBlockState(), TAG, ArenaEditData.FOREVER);
        }
        return true;
    }

    /** A ring broke: one low stone crack at C, heard over the whole box (not from a silenced knight). */
    private void crack(BlockPos c) {
        if (host.boss().isSilent()) return;
        host.level().playSound(null, c.getX() + 0.5, c.getY(), c.getZ() + 0.5, SoundEvents.DEEPSLATE_BREAK, host.boss().getSoundSource(),
                CRACK_VOLUME, CRACK_PITCH);
    }

    /** The throne's floor: its stone and seam stone on top, its bricks under them. */
    static boolean floorBlock(BlockState s) {
        return FirstAscendant.zenithFloor(s) || s.is(ZenithBlocks.ZENITH_BRICKS.get());
    }

    /**
     * Every player in the arena's box who stands on a seam column (by the column under its feet, topped with seam stone:
     * one the break takes), on or near the floor (feet within {@link #ON_FLOOR} of its top), to the top of the nearest
     * island edge column that is free (feet and head in air, a floor under them), as the fall rescue moves a player: at
     * rest, its fall forgotten. No cost. Spectators and creative fliers stay; items, XP and other creatures are not moved
     * (B3a decision G).
     */
    void movePlayers() {
        BlockPos c = finale.centre();
        Level level = host.level();
        for (Player p : finale.playersInArena()) {
            if (p.isCreative() && p.getAbilities().flying) continue;
            int dx = Mth.floor(p.getX()) - c.getX(), dz = Mth.floor(p.getZ()) - c.getZ();
            if (ZenithArena.island(dx, dz) != ZenithArena.SEAM) continue;
            if (!level.getBlockState(c.offset(dx, -1, dz)).is(ZenithBlocks.ZENITH_SEAM_STONE.get())) continue; // no break there
            double above = p.getY() - c.getY();
            if (above < -0.01 || above > ON_FLOOR) continue;
            Vec3 to = edgeSpot(level, c, dx, dz);
            if (to == null || !(p instanceof ServerPlayer sp) || !(level instanceof ServerLevel sl)) continue;
            sp.teleportTo(sl, to.x, to.y, to.z, sp.getYRot(), sp.getXRot());
            sp.setDeltaMovement(Vec3.ZERO);
            sp.fallDistance = 0;
            sp.hurtMarked = true;
        }
    }

    /**
     * The top of the nearest island edge column to (dx, dz) where a player fits (feet and head in air over a floor block):
     * past a blocked edge to the next nearest.
     */
    static @Nullable Vec3 edgeSpot(Level level, BlockPos c, int dx, int dz) {
        for (ZenithArena.Column e : ZenithArena.edgesNearest(dx, dz)) {
            BlockPos feet = c.offset(e.dx(), 0, e.dz());
            if (level.getBlockState(feet).isAir() && level.getBlockState(feet.above()).isAir() && floorBlock(level.getBlockState(feet.below()))) {
                return Vec3.atBottomCenterOf(feet);
            }
        }
        return null;
    }
}

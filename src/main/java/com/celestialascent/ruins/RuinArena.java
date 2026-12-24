package com.celestialascent.ruins;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/**
 * One fight floor of a ruin: a boss fights here (spec 5). Most ruins have one, on the core; the ruined capital has two
 * (the Sentinel Construct on the core, the Ender Colossus in its throne hall, a piece of its own). The audit
 * ({@link RuinAudit}), the GameTests ({@code test.RuinChecks}) and the showcase check every arena a ruin declares.
 *
 * @param name       what the checks call it ("core", "throne hall")
 * @param piece      the arena's piece: null for the core, else a regular expression its template name contains a match of
 *                   ("throne_hall"); the first such piece of the start
 * @param altar      what the arena is measured from: the boss altar, the throne, the pylon
 * @param fightFloor the fight floor's radius round the altar: flat, no holes, its headroom free
 * @param ringOuter  the fight ring's outer radius: nothing over 1 block high between the floor and it (arena edits)
 * @param altarAbove how far the altar stands above the fight floor
 * @param headroom   how high over the floor the ring must be clear and the floor open (a roofed hall: up to its roof)
 */
public record RuinArena(String name, String piece, Predicate<BlockState> altar, double fightFloor, double ringOuter, int altarAbove, int headroom) {
    /** The titans' altars and the summoning altars (Seraph, Leviathan, Herald). */
    public static final Predicate<BlockState> BOSS_ALTAR = s -> s.getBlock() instanceof com.celestialascent.titans.AltarBlock
            || s.getBlock() instanceof com.celestialascent.boss.SummonAltarBlock;

    /** An arena on the core, measured from a boss altar, open to the sky (14 blocks of headroom). */
    public static RuinArena core(double fightFloor, double ringOuter, int altarAbove) {
        return new RuinArena("core", null, BOSS_ALTAR, fightFloor, ringOuter, altarAbove, 14);
    }

    public boolean onCore() {
        return piece == null;
    }

    /** The arena's piece in a start: its core, or the first piece whose template name matches {@link #piece}; or null. */
    public StructurePiece pieceIn(StructureStart start) {
        if (onCore()) return RuinStructure.core(start);
        java.util.regex.Pattern p = java.util.regex.Pattern.compile(piece);
        for (StructurePiece s : start.getPieces()) if (p.matcher(RuinAudit.name(s)).find()) return s;
        return null;
    }

    /** The arena's altar in a placed start (the lowest one in its piece), or null. */
    public BlockPos findAltar(LevelReader level, StructureStart start) {
        StructurePiece p = pieceIn(start);
        return p == null ? null : findAltar(level, p.getBoundingBox());
    }

    /** The lowest block of the arena's altar kind in a box, or null. */
    public BlockPos findAltar(LevelReader level, BoundingBox box) {
        for (int y = box.minY(); y <= box.maxY(); y++) {
            for (BlockPos q : BlockPos.betweenClosed(box.minX(), y, box.minZ(), box.maxX(), y, box.maxZ())) {
                if (altar.test(level.getBlockState(q))) return q.immutable();
            }
        }
        return null;
    }

    /** The fight floor's height for an altar at {@code altar}. */
    public int floor(BlockPos altar) {
        return altar.getY() - altarAbove;
    }

    /** Blocks over 1 high in the fight ring (between the fight floor's radius and the ring's, up to the headroom), at most {@code max}. */
    public List<BlockPos> ringBlocked(LevelReader level, BlockPos altar, int max) {
        List<BlockPos> out = new ArrayList<>();
        int floor = floor(altar), r = (int) Math.ceil(ringOuter);
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                double d = Math.hypot(dx, dz);
                if (d <= fightFloor || d > ringOuter) continue;
                for (int y = floor + 2; y <= floor + headroom; y++) {
                    BlockPos p = new BlockPos(altar.getX() + dx, y, altar.getZ() + dz);
                    BlockState s = level.getBlockState(p);
                    if (!s.isAir() && !s.canBeReplaced()) {
                        out.add(p);
                        if (out.size() >= max) return out;
                    }
                }
            }
        }
        return out;
    }
}

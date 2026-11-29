package com.celestialascent.ruins;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;

/**
 * Checks a generated ruin for integration faults (spec 3, the showcase and the audit command): rigid pieces standing
 * over open space (a solid block of the bottom layer with air, water or plants right under it: floating), and for the
 * core, anything over one block high in its fight ring.
 */
public final class RuinAudit {
    private RuinAudit() {}

    public record Report(int pieces, int floating, int checked, int ringBlocked, String worst) {
        @Override
        public String toString() {
            return pieces + " pieces, " + floating + " of " + checked + " bottom columns over open space"
                    + (worst.isEmpty() ? "" : " (most in " + worst + ")") + ", " + ringBlocked + " blocks over 1 high in the fight ring";
        }
    }

    /** The piece's template location ("celestialascent:ruins/frost/core_a"), or its class. */
    public static String name(StructurePiece p) {
        if (p instanceof PoolElementStructurePiece pe) {
            String s = pe.getElement().toString();
            int a = s.indexOf("celestialascent:");
            if (a >= 0) {
                int b = s.indexOf(']', a);
                return s.substring(a, b < 0 ? s.length() : b);
            }
            return s;
        }
        return p.getClass().getSimpleName();
    }

    /** Whether a piece is a rigid surface piece (not a path, not underground). */
    static boolean surfacePiece(StructurePiece p) {
        if (!(p instanceof PoolElementStructurePiece pe) || pe.getElement().getProjection() != StructureTemplatePool.Projection.RIGID) return false;
        String n = name(p);
        return !n.contains("vault_stairs") && !n.contains("vault_ante") && !n.contains("vault_corridor") && !n.contains("vault_cap")
                && !n.contains("vault_treasury") && !n.contains("vault_crypt") && !n.contains("vault_choir");
    }

    private static boolean open(BlockState s) {
        return s.isAir() || !s.getFluidState().isEmpty() || (s.canBeReplaced() && !s.blocksMotion());
    }

    /**
     * The boss altar in a ruin's core (a titan altar or a summoning altar standing in the core's lowest 8 layers), or
     * null. The fight ring is measured from it.
     */
    public static BlockPos findAltar(ServerLevel level, BoundingBox core) {
        for (BlockPos q : BlockPos.betweenClosed(core.minX(), core.minY(), core.minZ(), core.maxX(), core.minY() + 8, core.maxZ())) {
            BlockState s = level.getBlockState(q);
            if (s.getBlock() instanceof com.celestialascent.titans.AltarBlock || s.getBlock() instanceof com.celestialascent.boss.SummonAltarBlock) {
                return q.immutable();
            }
        }
        return null;
    }

    /** Audits a placed ruin; {@code altar} (or null) is its boss altar (the fight ring is measured from it). */
    public static Report audit(ServerLevel level, StructureStart start, BlockPos altar) {
        int floating = 0, checked = 0, worstCount = 0;
        String worst = "";
        java.util.List<String> where = new java.util.ArrayList<>();
        for (StructurePiece p : start.getPieces()) {
            if (!surfacePiece(p) || !(p instanceof PoolElementStructurePiece pe)) continue;
            // The piece's own bottom layer (its template's y = 0 blocks that need support), not the land in its box.
            var template = level.getStructureManager().get(net.minecraft.resources.ResourceLocation.parse(name(p))).orElse(null);
            if (template == null || template.palettes.isEmpty()) continue;
            int here = 0;
            for (var info : template.palettes.get(0).blocks()) {
                if (info.pos().getY() != 0 || !FoundationProcessor.supports(info.state()) || info.state().is(net.minecraft.world.level.block.Blocks.JIGSAW)) continue;
                BlockPos at = net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.transform(info.pos(),
                        net.minecraft.world.level.block.Mirror.NONE, pe.getRotation(), BlockPos.ZERO).offset(pe.getPosition());
                BlockPos below = at.below();
                // Over another piece of the ruin (the vault's stair shaft under its hall) is by design.
                if (start.getPieces().stream().anyMatch(o -> o != p && o.getBoundingBox().isInside(below))) continue;
                checked++;
                if (open(level.getBlockState(below))) {
                    here++;
                    if (where.size() < 4) where.add(below.toShortString() + " " + level.getBlockState(below).getBlock().getName().getString());
                }
            }
            floating += here;
            if (here > worstCount) {
                worstCount = here;
                worst = name(p).replace("celestialascent:", "");
            }
        }
        int blocked = 0;
        if (altar != null) {
            int floor = altar.getY() - 3;
            for (int dx = -25; dx <= 25; dx++) {
                for (int dz = -25; dz <= 25; dz++) {
                    double d = Math.hypot(dx, dz);
                    if (d <= 15.5 || d > 24.5) continue;
                    for (int y = floor + 2; y <= floor + 14; y++) {
                        BlockState s = level.getBlockState(new BlockPos(altar.getX() + dx, y, altar.getZ() + dz));
                        if (!s.isAir() && !s.canBeReplaced()) blocked++;
                    }
                }
            }
        }
        return new Report(start.getPieces().size(), floating, checked, blocked, worst + (where.isEmpty() ? "" : " " + where));
    }
}

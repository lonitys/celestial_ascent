package com.celestialascent.ruins;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;

/**
 * Checks a generated ruin for integration faults (spec 3, the showcase and the audit command): rigid pieces standing
 * over open space (a solid block of the bottom layer with air, water or plants right under it: floating), and for every
 * arena the ruin declares ({@link RuinArena}: the core's, a throne hall's), anything over one block high in its fight
 * ring.
 */
public final class RuinAudit {
    private RuinAudit() {}

    public record Report(int pieces, int floating, int checked, int ringBlocked, String worst, String arenas) {
        public Report(int pieces, int floating, int checked, int ringBlocked, String worst) {
            this(pieces, floating, checked, ringBlocked, worst, "");
        }

        @Override
        public String toString() {
            return pieces + " pieces, " + floating + " of " + checked + " bottom columns over open space"
                    + (worst.isEmpty() ? "" : " (most in " + worst + ")") + ", " + ringBlocked + " blocks over 1 high in the fight ring"
                    + (arenas.isEmpty() ? "" : "s (" + arenas + ")");
        }
    }

    /** The frost shrine's arena, for callers that know only an altar ({@link #audit(ServerLevel, StructureStart, BlockPos)}). */
    static final RuinArena DEFAULT_ARENA = RuinArena.core(15.5, 24.5, 3);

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


    private static boolean open(BlockState s) {
        return s.isAir() || !s.getFluidState().isEmpty() || (s.canBeReplaced() && !s.blocksMotion());
    }

    /**
     * The boss altar in a ruin's core (a titan altar or a summoning altar standing in the core's lowest 8 layers), or
     * null. The fight ring is measured from it. For other arenas (another piece, another altar, a high floor layer) see
     * {@link RuinArena#findAltar}.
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

    /**
     * Audits a placed ruin with every arena it declares: floating surface pieces, and per arena the blocks over 1 high in
     * its fight ring (an arena whose piece or altar is missing counts as one blocked block and is named).
     */
    public static Report audit(ServerLevel level, StructureStart start, java.util.List<RuinArena> arenas) {
        Report base = audit(level, start, (BlockPos) null);
        int blocked = 0;
        StringBuilder sb = new StringBuilder();
        for (RuinArena a : arenas) {
            BlockPos altar = a.findAltar(level, start);
            int here = altar == null ? 1 : a.ringBlocked(level, altar, Integer.MAX_VALUE).size();
            blocked += here;
            if (sb.length() > 0) sb.append(", ");
            sb.append(a.name()).append(": ").append(altar == null ? "no altar" : here + " at " + altar.toShortString());
        }
        return new Report(base.pieces(), base.floating(), base.checked(), blocked, base.worst(), sb.toString());
    }

    /** Audits a placed ruin; {@code altar} (or null) is its boss altar (the fight ring is measured from it, frost's radii). */
    public static Report audit(ServerLevel level, StructureStart start, BlockPos altar) {
        int floating = 0, checked = 0, worstCount = 0;
        String worst = "";
        java.util.List<String> where = new java.util.ArrayList<>();
        // A sky island (its structure's sky_island flag; the sanctums over the Fallen Stars, R-2c) brings its own underside:
        // the core's bottom layer hangs over the void by design, so it is not counted.
        boolean skyCore = start.getStructure() instanceof RuinStructure r && r.skyIsland();
        for (StructurePiece p : start.getPieces()) {
            // Rigid pieces on the surface (the core and the buildings on its paths; any ruin, see RuinStructure.surfacePiece).
            if (!RuinStructure.surfacePiece(p, p == start.getPieces().get(0)) || !(p instanceof PoolElementStructurePiece pe)) continue;
            if (skyCore && p == start.getPieces().get(0)) continue;
            // The piece's own bottom layer (its template's y = 0 blocks that need support), not the land in its box. A core
            // at a fixed height that is no sky island (R-2b: a hall carved into the rock; a sky island's core is left out
            // above) is judged by its floor layer (ground_level): what lies under that is its own shell, over whatever the
            // rock holds there by design. Every other piece and ruin: layer 0, as before.
            var template = level.getStructureManager().get(net.minecraft.resources.ResourceLocation.parse(name(p))).orElse(null);
            if (template == null || template.palettes.isEmpty()) continue;
            int layer = p == start.getPieces().get(0) && start.getStructure() instanceof RuinStructure ruin && ruin.site().fixedY().isPresent()
                    ? ruin.groundLevel() : 0;
            // (over that floor only what the template leaves to the world counts: its own air under a bridge is by design)
            java.util.Set<BlockPos> own = new java.util.HashSet<>();
            if (layer > 0) for (var info : template.palettes.get(0).blocks()) own.add(info.pos());
            int here = 0;
            for (var info : template.palettes.get(0).blocks()) {
                if (info.pos().getY() != layer || !FoundationProcessor.supports(info.state()) || info.state().is(net.minecraft.world.level.block.Blocks.JIGSAW)) continue;
                if (own.contains(info.pos().below())) {
                    checked++; // over its own block or air: as built
                    continue;
                }
                BlockPos at = net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.transform(info.pos(),
                        net.minecraft.world.level.block.Mirror.NONE, pe.getRotation(), BlockPos.ZERO).offset(pe.getPosition());
                BlockPos below = at.below();
                // Over another piece of the ruin (the vault's stair shaft under its hall) is by design.
                if (start.getPieces().stream().anyMatch(o -> o != p && o instanceof PoolElementStructurePiece && o.getBoundingBox().isInside(below))) continue;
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
        int blocked = altar == null ? 0 : DEFAULT_ARENA.ringBlocked(level, altar, Integer.MAX_VALUE).size();
        return new Report(start.getPieces().size(), floating, checked, blocked, worst + (where.isEmpty() ? "" : " " + where));
    }
}

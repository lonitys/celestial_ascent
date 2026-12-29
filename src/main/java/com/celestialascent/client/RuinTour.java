package com.celestialascent.client;

import com.celestialascent.ruins.Lore;
import com.celestialascent.ruins.LoreTabletBlock;
import com.celestialascent.ruins.LoreTabletBlockEntity;
import com.celestialascent.ruins.RuinAudit;
import com.celestialascent.ruins.RuinPlacer;
import com.celestialascent.ruins.Ruins;
import com.celestialascent.ruins.SiteSearch;
import com.celestialascent.ruins.RuinArena;
import com.celestialascent.ruins.site.RuinSite;
import com.celestialascent.ruins.site.RuinSites;
import com.mojang.logging.LogUtils;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderSet;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Showcase "ruin tour" (Ruins 2.0): for every ruin with a tour ({@code ruins.site.RuinSite#tour}), finds it in real terrain
 * of the dev world (fresh land far out, several sites so the variants show; prepare it with tools/devworld/prepare.sh),
 * audits each ({@link RuinAudit}: floating parts, every arena's fight ring) and photographs it from above, from a corner,
 * along the approach, into the arena, from outside at ground level on two sides (how the skirt meets the land), at an
 * outer building, at the vault hall (from above and from the ground on its uphill side) and inside the vault; reads a
 * tablet (the codex opens at its inscription); at night once. Then its boss check on the last site: the boss at the main
 * arena's altar, its stage change and a forced attack, and its death restoring the arena (compared block by block).
 *
 * <p>Every step is named ruin_KEY_*, so {@code -PshowcaseOnly="ruin_.*"} runs the tours alone and
 * {@code -PshowcaseOnly="ruin_frost_.*"} one ruin's.
 */
final class RuinTour {
    private RuinTour() {}

    private static final org.slf4j.Logger LOG = LogUtils.getLogger();

    /** The site being photographed (server thread). */
    private static StructureStart start;
    /** Whether the ruin being shown stands in a dimension with a ceiling (the Nether, the Abyss): see {@link #surfaceY}. */
    private static boolean ceiling;
    private static BlockPos altar;
    private static Map<BlockPos, BlockState> arenaBefore;

    /**
     * One ruin's tour, from its site (R-2: a ruin's tour lives in its own {@code ruins.site.<Name>Site#tour}; nothing to add
     * here): its structure id, the shot prefix (ruin_KEY_SITE_...), the plan (dimension, origins, pieces, boss) and arenas.
     */
    record Tour(String structure, String key, RuinSite.Tour plan, List<RuinArena> arenas) {
        String dimension() {
            return plan.dimension();
        }

        RuinSite.TourPieces pieces() {
            return plan.pieces();
        }
    }

    static final List<Tour> TOURS = RuinSites.ALL.stream().filter(s -> s.tour() != null)
            .map(s -> new Tour(s.structure(), s.key(), s.tour(), s.arenas().isEmpty() ? List.of(RuinArena.core(15.5, 24.5, 3)) : s.arenas())).toList();

    /** The ruin being shown (server thread). */
    private static Tour tour = TOURS.isEmpty() ? null : TOURS.get(0);

    static void add() {
        for (Tour t : TOURS) {
            addTour(t);
            List<RuinSite.BossCheck> bosses = t.plan().bosses();
            for (int k = 0; k < bosses.size(); k++) bossCheck(t, bosses.get(k), k == 0 ? "_boss" : "_boss" + k);
        }
        Showcase.step(20, "ruin_stats", 0, 0, CameraType.FIRST_PERSON, p -> LOG.info("[ruins] site checks this session: {}", SiteSearch.STATS));
    }

    private static void addTour(Tour t) {
        RuinSite.TourPieces pieces = t.pieces();
        for (int k = 0; k < t.plan().origins().length; k++) {
            String s = "ruin_" + t.key() + "_" + k;
            int[] o = t.plan().origins()[k];
            Showcase.step(1500, s + "_find", 0, 90, CameraType.FIRST_PERSON, p -> {
                tour = t;
                find(p, o[0], o[1]);
            });
            Showcase.step(450, s + "_top", 0, 90, CameraType.FIRST_PERSON, p -> view(p, new Vec3(0, overhead(105), 0.1), Vec3.ZERO));
            Showcase.step(250, s + "_aerial", 0, 0, CameraType.FIRST_PERSON, p -> view(p, new Vec3(52, 44, 52), new Vec3(0, -4, 0)));
            Showcase.step(250, s + "_approach", 0, 0, CameraType.FIRST_PERSON, RuinTour::approach);
            Showcase.step(200, s + "_arena", 0, 0, CameraType.FIRST_PERSON, RuinTour::arena);
            for (int a = 1; a < t.arenas().size(); a++) {
                // the ruin's other arenas (the capital's throne hall): from inside at its ring's edge, and from above
                int arena = a;
                Showcase.step(200, s + "_arena" + a, 0, 0, CameraType.FIRST_PERSON, p -> otherArena(p, arena, false));
                Showcase.step(200, s + "_arena" + a + "_top", 0, 0, CameraType.FIRST_PERSON, p -> otherArena(p, arena, true));
                if (a == 1) Showcase.step(200, s + "_arena1_back", 0, 0, CameraType.FIRST_PERSON, p -> behindArena(p, 1));
            }
            Showcase.step(200, s + "_edge", 0, 0, CameraType.FIRST_PERSON, p -> edge(p, 20));
            Showcase.step(200, s + "_edge2", 0, 0, CameraType.FIRST_PERSON, p -> edge(p, 200));
            if (pieces.outer() != null) Showcase.step(200, s + "_outer", 0, 0, CameraType.FIRST_PERSON, p -> piece(p, pieces.outer(), 5, 12, 4));
            if (pieces.hall() != null) {
                Showcase.step(200, s + "_hall", 0, 0, CameraType.FIRST_PERSON, p -> piece(p, pieces.hall(), 4, 13, -4));
                Showcase.step(150, s + "_hall_ground", 0, 0, CameraType.FIRST_PERSON, p -> pieceFromGround(p, pieces.hall(), 13, 4));
            }
            if (pieces.shaft() != null) Showcase.step(120, s + "_shaft", 0, 0, CameraType.FIRST_PERSON, RuinTour::shaft);
            if (pieces.vaultEntry() != null) Showcase.step(150, s + "_vault", 0, 0, CameraType.FIRST_PERSON, p -> inside(p, pieces.vaultEntry()));
            if (pieces.vaultRooms() != null) Showcase.step(150, s + "_vault_room", 0, 0, CameraType.FIRST_PERSON, p -> inside(p, pieces.vaultRooms()));
            if (k == 0 && pieces.vaultEntry() != null) {
                Showcase.step(120, s + "_codex", 0, 0, CameraType.FIRST_PERSON, RuinTour::readTablet);
                Showcase.step(20, s + "_codex_close", 0, 0, CameraType.FIRST_PERSON, p -> Showcase.client(() -> Minecraft.getInstance().setScreen(null)));
                Showcase.step(120, s + "_night", 0, 0, CameraType.FIRST_PERSON, p -> {
                    Showcase.cmd(p, "time set 18000");
                    view(p, new Vec3(-40, 30, 46), new Vec3(0, -2, 0));
                });
                Showcase.step(20, s + "_day", 0, 0, CameraType.FIRST_PERSON, p -> Showcase.cmd(p, "time set 6000"));
            }
        }
    }

    // ------------------------------------------------------------------ finding and framing

    /** For the steps of other tours: to the ruin {@code key}, its tour's site {@code k}; its main arena's altar, or null. */
    static BlockPos visit(ServerPlayer p, String key, int k) {
        tour = TOURS.stream().filter(t -> t.key().equals(key)).findFirst().orElseThrow();
        int[] origin = tour.plan().origins()[k];
        find(p, origin[0], origin[1]);
        return altar;
    }

    private static void find(ServerPlayer p, int ox, int oz) {
        Showcase.cmd(p, "effect clear @s");
        Showcase.cmd(p, "time set 6000");
        Showcase.cmd(p, "gamemode spectator");
        start = null;
        altar = null;
        ceiling = false;
        ServerLevel level = p.server.getLevel(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.DIMENSION,
                net.minecraft.resources.ResourceLocation.parse(tour.dimension())));
        if (level == null) return;
        ceiling = level.dimensionType().hasCeiling();
        var holder = RuinPlacer.structure(level, tour.structure()).orElse(null);
        if (holder == null) return;
        long t0 = System.nanoTime();
        // The ruin's structure tag when it has one (R-2a: the storm shrine's tag holds its compact fallback too, as the maps do),
        // less the structures that have a tour of their own (the merge: the star gate's tag holds the medium and compact gates,
        // which R-2c tours on their own; the main gate's tour would mostly find those)
        java.util.Set<String> ownTours = TOURS.stream().map(Tour::structure).filter(s -> !s.equals(tour.structure())).collect(java.util.stream.Collectors.toSet());
        HolderSet<net.minecraft.world.level.levelgen.structure.Structure> targets = level.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.STRUCTURE)
                .getTag(net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.STRUCTURE, holder.key().location()))
                .<HolderSet<net.minecraft.world.level.levelgen.structure.Structure>>map(t -> HolderSet.direct(t.stream()
                        .filter(h -> h.unwrapKey().map(k -> !ownTours.contains(k.location().getPath())).orElse(true)).toList()))
                .orElse(HolderSet.direct(holder));
        var found = level.getChunkSource().getGenerator().findNearestMapStructure(level, targets, new BlockPos(ox, 100, oz), 100, false);
        long ms = (System.nanoTime() - t0) / 1_000_000;
        if (found == null) {
            LOG.warn("[showcase] no {} near {} {} ({} ms)", tour.structure(), ox, oz, ms);
            return;
        }
        BlockPos at = found.getFirst();
        start = level.getChunk(at.getX() >> 4, at.getZ() >> 4, ChunkStatus.STRUCTURE_STARTS).getStartForStructure(found.getSecond().value());
        if (start == null || start.getPieces().isEmpty()) return;
        BoundingBox core = start.getPieces().get(0).getBoundingBox();
        // Load the core's chunks now, so the altar can be found and the arena audited (the ruin generates with them).
        for (int cx = core.minX() >> 4; cx <= core.maxX() >> 4; cx++) for (int cz = core.minZ() >> 4; cz <= core.maxZ() >> 4; cz++) level.getChunk(cx, cz);
        altar = tour.arenas().get(0).findAltar(level, start);
        underCeilingLight(p);
        LOG.info("[showcase] {} near {} {} found in {} ms at {}: core {} {} rotation {}, {} pieces: {}", tour.structure(), ox, oz, ms, at.toShortString(),
                RuinAudit.name(start.getPieces().get(0)), core, ((net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece) start.getPieces().get(0)).getRotation(),
                start.getPieces().size(), start.getPieces().stream().map(RuinAudit::name).map(n -> n.replace("celestialascent:ruins/" + tour.key() + "/", "")).toList());
        var site = SiteSearch.find(SiteSearch.terrain(new net.minecraft.world.level.levelgen.structure.Structure.GenerationContext(level.registryAccess(),
                        level.getChunkSource().getGenerator(), level.getChunkSource().getGenerator().getBiomeSource(), level.getChunkSource().randomState(),
                        level.getStructureManager(), level.getSeed(), start.getChunkPos(), level, b -> true)),
                ((com.celestialascent.ruins.RuinStructure) found.getSecond().value()).site(), start.getChunkPos().getMiddleBlockX(), start.getChunkPos().getMiddleBlockZ(), null);
        LOG.info("[showcase] its site: {}", site.map(Object::toString).orElse("?"));
        view(p, new Vec3(0, overhead(95), 0.1), Vec3.ZERO);
    }

    /**
     * In a hall a ruin carves into the rock (the Abyss citadel: its dark caves) every shot is taken with night vision, else
     * it shows nothing but black, and the dimension's thick fog is thinned ({@link #thinFog}) so the hall's far side shows.
     */
    private static void underCeilingLight(ServerPlayer p) {
        thinFog = false;
        ServerLevel level = p.server.getLevel(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.DIMENSION,
                net.minecraft.resources.ResourceLocation.parse(tour.dimension())));
        if (level != null && carvedHall(level)) {
            Showcase.cmd(p, "effect give @s night_vision 999 0 true");
            thinFog = true;
        }
    }

    /** While true (a carved hall's shots), the Abyss's sky effects report no thick fog (client.SkyRenderer). */
    static volatile boolean thinFog;

    /**
     * Whether the ruin being shown is a hall it carves into the rock: in a dimension with a ceiling, at a fixed height, and
     * with its own roof over its main altar (its core's template holds blocks over it: the citadel's dome). The Nether's
     * lava-sea ruins are not (open over their altar), so their cameras stay as they are.
     */
    static boolean carvedHall(ServerLevel level) {
        if (!level.dimensionType().hasCeiling() || start == null || altar == null
                || !(start.getStructure() instanceof com.celestialascent.ruins.RuinStructure ruin) || ruin.site().fixedY().isEmpty()) return false;
        var core = com.celestialascent.ruins.RuinStructure.core(start);
        BoundingBox b = core.getBoundingBox();
        for (int y = altar.getY() + 4; y <= b.maxY(); y++) {
            if (!level.getBlockState(new BlockPos(altar.getX(), y, altar.getZ())).isAir() && b.isInside(altar.getX(), y, altar.getZ())) return true;
        }
        return false;
    }

    /** The overworld's cloud layer (y 192): a camera over it sees the ruin through the clouds. */
    static final int CLOUDS = 192;

    /** How high over the altar an overhead camera goes: {@code up}, but under the cloud layer (a high site's shot was fog). */
    private static double overhead(double up) {
        if (ceiling) return Math.min(up, CEILING_UP); // under a roof (R-2a, the Nether): high up there is rock
        return altar == null ? up : Math.max(40, Math.min(up, CLOUDS - 6 - altar.getY()));
    }

    /** How high over the altar an overhead camera goes under a ceiling: in the open air over the Nether's lava sea. */
    static final int CEILING_UP = 40;

    /**
     * The first free block over the ground (fluids count as ground) of a column: the heightmap under the sky (no leaves
     * counted); under a ceiling (whose heightmap is the roof) the first block with air over it, looked for downward from
     * above the altar. Under the sky, over the void (beyond an End island's edge: no block in the column) the main arena's
     * floor instead, and beside a sky island (R-2c fix round: the plain's hills under it hid the island) 9 under its floor:
     * the eye looks at its side.
     */
    private static int surfaceY(ServerLevel level, int x, int z) {
        if (!ceiling || altar == null) {
            int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            if (altar == null) return top;
            int floor = tour.arenas().get(0).floor(altar);
            if (skyIsland(level) && top < floor - 6) return floor - 9;
            return top <= level.getMinBuildHeight() ? floor + 1 : top;
        }
        BlockPos.MutableBlockPos q = new BlockPos.MutableBlockPos(x, altar.getY() + 24, z);
        while (q.getY() > altar.getY() - 32 && level.getBlockState(q).isAir()) q.move(0, -1, 0);
        return q.getY() + 1;
    }

    /** Whether the ruin being shown is a sky island ({@code sky_island}: the sanctums over the Fallen Stars). */
    private static boolean skyIsland(ServerLevel level) {
        if (start != null && start.getStructure() instanceof com.celestialascent.ruins.RuinStructure r) return r.skyIsland();
        return RuinPlacer.structure(level, tour.structure()).map(h -> h.value() instanceof com.celestialascent.ruins.RuinStructure r && r.skyIsland()).orElse(false);
    }

    /** Teleports to the altar plus {@code eye}, looking at the altar plus {@code look}. */
    private static void view(ServerPlayer p, Vec3 eye, Vec3 look) {
        if (altar == null) return;
        Vec3 a = Vec3.atBottomCenterOf(altar);
        lookFrom(p, a.add(eye), a.add(look));
    }

    private static void lookFrom(ServerPlayer p, Vec3 from, Vec3 to) {
        from = clearEye(p.server.getLevel(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.DIMENSION,
                net.minecraft.resources.ResourceLocation.parse(tour.dimension()))), from, to);
        double dx = to.x - from.x, dy = to.y - from.y, dz = to.z - from.z;
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz)));
        Showcase.cmd(p, String.format(java.util.Locale.ROOT, "execute in %s run tp @s %.2f %.2f %.2f %.1f %.1f",
                tour.dimension(), from.x, from.y - 1.62, from.z, yaw, pitch));
    }

    /**
     * A camera that would stand inside the rock (a ruin under a ceiling, the Abyss citadel's hall: its overhead and outside
     * cameras land in the stone round it) comes in along its line of sight to the open space round what it looks at: as
     * far out from the target as that space reaches, a block and a half short of the rock. A camera in the open stays.
     */
    private static Vec3 clearEye(ServerLevel level, Vec3 eye, Vec3 target) {
        // in a carved hall an eye in the open may still be in a cavern behind the rock: there the view must reach the target
        boolean inside = level != null && open(level, BlockPos.containing(eye));
        if (level == null || inside && !carvedHall(level)) return eye;
        Vec3 d = eye.subtract(target);
        double len = d.length();
        if (len < 2) return eye;
        d = d.scale(1 / len);
        double from = 0;
        while (from < 10 && !open(level, BlockPos.containing(target.add(d.scale(from))))) from += 0.5; // a target in the floor or a dais
        double reach = -1;
        for (double t = from + 0.5; t < len; t += 0.5) {
            if (!open(level, BlockPos.containing(target.add(d.scale(t))))) break;
            reach = t;
        }
        if (reach >= len - 0.5) return eye; // a clear view all the way
        if (reach < from + 3) {
            // little open space toward the eye: an eye inside a block (a pillar in a vault room) goes to what there is
            return inside || reach < 0 ? eye : target.add(d.scale(Math.max(from, reach - 0.5)));
        }
        return target.add(d.scale(reach - 1.5));
    }

    private static boolean open(ServerLevel level, BlockPos p) {
        BlockState s = level.getBlockState(p);
        return s.isAir() || s.getCollisionShape(level, p).isEmpty();
    }

    private static StructurePiece first(String pattern) {
        if (start == null) return null;
        for (StructurePiece piece : start.getPieces()) if (RuinAudit.name(piece).matches(".*(" + pattern + ").*")) return piece;
        return null;
    }

    /** From the arrival gate (beyond it, a little up), looking along the approach at the shrine. */
    private static void approach(ServerPlayer p) {
        audit(p);
        StructurePiece gate = tour.pieces().approachEnd() == null ? null : first(tour.pieces().approachEnd());
        if (gate == null || altar == null) {
            view(p, new Vec3(0, 20, 60), Vec3.ZERO);
            return;
        }
        Vec3 g = Vec3.atBottomCenterOf(gate.getBoundingBox().getCenter()).with(net.minecraft.core.Direction.Axis.Y, gate.getBoundingBox().minY());
        Vec3 a = Vec3.atBottomCenterOf(altar);
        Vec3 away = new Vec3(g.x - a.x, 0, g.z - a.z).normalize();
        lookFrom(p, g.add(away.scale(8)).add(0, 6, 0), a.add(0, 4, 0));
    }

    /**
     * Into another arena of the ruin (number {@code k} of its arenas): from its ring's edge on the side toward the main
     * altar, at eye height, at its altar; or ({@code top}) from high over that side, looking down at the altar.
     */
    private static void otherArena(ServerPlayer p, int k, boolean top) {
        if (start == null || altar == null) return;
        RuinArena a = tour.arenas().get(k);
        BlockPos other = a.findAltar(p.serverLevel(), start);
        if (other == null) return;
        Vec3 o = Vec3.atBottomCenterOf(other), m = Vec3.atBottomCenterOf(altar);
        Vec3 dir = new Vec3(m.x - o.x, 0, m.z - o.z);
        dir = dir.lengthSqr() < 0.01 ? new Vec3(0, 0, 1) : dir.normalize();
        double floor = a.floor(other);
        if (top) lookFrom(p, new Vec3(o.x + dir.x * 6, floor + 30, o.z + dir.z * 6), new Vec3(o.x, floor, o.z));
        else lookFrom(p, new Vec3(o.x + dir.x * (a.ringOuter() - 1), floor + 1 + 1.62, o.z + dir.z * (a.ringOuter() - 1)),
                new Vec3(o.x, floor + 1.5, o.z));
    }

    /** The way from the ruin's second arena to its main altar (no second arena: south), level. */
    private static Vec3 awayFromOthers(ServerLevel level, Vec3 a) {
        if (tour.arenas().size() < 2 || start == null) return new Vec3(0, 0, 1);
        BlockPos o = tour.arenas().get(1).findAltar(level, start);
        if (o == null) return new Vec3(0, 0, 1);
        Vec3 d = new Vec3(a.x - o.getX() - 0.5, 0, a.z - o.getZ() - 0.5);
        return d.lengthSqr() < 0.01 ? new Vec3(0, 0, 1) : d.normalize();
    }

    /**
     * From outside behind another arena (number {@code k}): beyond its back wall on the far side from the main altar, a
     * little to the side and 10 up (or 3 over the land there), looking at the foot of that wall: how the hall's back meets
     * the island and its edge (the capital's throne hall). The edge cameras look at the main altar, so from behind the
     * hall their view is blocked and they end beside it.
     */
    private static void behindArena(ServerPlayer p, int k) {
        if (start == null || altar == null) return;
        ServerLevel level = p.serverLevel();
        RuinArena arena = tour.arenas().get(k);
        BlockPos o = arena.findAltar(level, start);
        if (o == null) return;
        Vec3 a = Vec3.atBottomCenterOf(altar), h = Vec3.atBottomCenterOf(o);
        Vec3 dir = new Vec3(h.x - a.x, 0, h.z - a.z);
        if (dir.lengthSqr() < 1) return;
        dir = dir.normalize();
        Vec3 foot = h.add(dir.scale(arena.ringOuter() + 3)); // past the ring and the wall's inner course
        foot = new Vec3(foot.x, arena.floor(o) - 1, foot.z);
        double turn = Math.toRadians(30);
        Vec3 side = new Vec3(dir.x * Math.cos(turn) - dir.z * Math.sin(turn), 0, dir.x * Math.sin(turn) + dir.z * Math.cos(turn));
        Vec3 eye = foot.add(side.scale(20)).add(0, 11, 0);
        int x = (int) Math.floor(eye.x), z = (int) Math.floor(eye.z);
        level.getChunk(x >> 4, z >> 4);
        double ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        if (eye.y < ground + 3) eye = new Vec3(eye.x, ground + 3, eye.z);
        lookFrom(p, eye, foot);
    }

    /** From the fight ring's edge on the approach avenue, at eye height, into the arena. */
    private static void arena(ServerPlayer p) {
        if (altar == null) return;
        StructurePiece gate = tour.pieces().approachPaths() == null ? null : first(tour.pieces().approachPaths());
        Vec3 a = Vec3.atBottomCenterOf(altar);
        Vec3 dir = gate == null ? awayFromOthers(p.serverLevel(), a)
                : new Vec3(gate.getBoundingBox().getCenter().getX() - a.x, 0, gate.getBoundingBox().getCenter().getZ() - a.z).normalize();
        Vec3 dirSnap = Math.abs(dir.x) > Math.abs(dir.z) ? new Vec3(Math.signum(dir.x), 0, 0) : new Vec3(0, 0, Math.signum(dir.z));
        Vec3 eye = a.add(dirSnap.scale(24)).add(0, -1, 0).add(0, 1.62, 0);
        // (R-2c: past a small ruin's edge the land can stand over the floor: the eye goes onto it, not into it)
        BlockPos e = BlockPos.containing(eye);
        ServerLevel level = p.serverLevel();
        if (!level.getBlockState(e).getCollisionShape(level, e).isEmpty() || !level.getBlockState(e.above()).getCollisionShape(level, e.above()).isEmpty()) {
            eye = new Vec3(eye.x, surfaceY(level, e.getX(), e.getZ()) + 1.62, eye.z);
        }
        lookFrom(p, eye, a.add(0, -0.5, 0));
    }

    /**
     * From outside, on the ground beyond the ruin's edge (and its skirt), at {@code degrees} around it, looking at the
     * wall's foot: how the ruin meets the land. If a tree's crown or an ice spike is in front of the camera there (or over
     * it), the nearest clear spot (a little round the ruin, nearer or farther) is taken; if none is, the lowest clear spot
     * above them (round the ruin too), and as a last resort a high view down at the edge.
     */
    private static void edge(ServerPlayer p, double degrees) {
        if (altar == null) return;
        ServerLevel level = p.serverLevel();
        Vec3 a = Vec3.atBottomCenterOf(altar), look = a.add(0, -1, 0);
        if (carvedHall(level)) {
            // Under a ceiling (the Abyss citadel's carved hall) the land's height is the roof: from the hall's own edge
            // instead, out along that bearing until the rock, a little up, looking back at the altar.
            double ang = Math.toRadians(degrees);
            Vec3 dir = new Vec3(Math.cos(ang), 0, Math.sin(ang));
            Vec3 from = a.add(0, 4, 0);
            double reach = 0;
            for (double t = 1; t < 64; t += 0.5) {
                if (!open(level, BlockPos.containing(from.add(dir.scale(t))))) break;
                reach = t;
            }
            lookFrom(p, from.add(dir.scale(Math.max(2, reach - 1.5))), look);
            return;
        }
        int[] turns = {0, 10, -10, 20, -20, 30, -30, 45, -45};
        int[] radii = {54, 48, 60, 42};
        for (int r : radii) {
            for (int turn : turns) {
                Vec3 eye = groundEye(level, a, degrees + turn, r);
                // not down in the void or on a lower island (the End, no sky light and no ceiling): from there the camera
                // sees an island's underside (on a mountain's flank, storm's peaks, a spot far below is fine)
                if (!level.dimensionType().hasSkyLight() && !level.dimensionType().hasCeiling() && eye.y < a.y - 14) continue;
                if (usable(level, eye, look)) {
                    lookFrom(p, eye, look);
                    return;
                }
            }
        }
        // In a forest or among ice spikes: up from the wanted spots until the view clears the crowns and the spikes (never
        // an eye in or under packed ice: that shot showed nothing but ice).
        for (int up = 2; up <= 40; up += 2) {
            for (int turn : turns) {
                Vec3 eye = groundEye(level, a, degrees + turn, 54).add(0, up, 0);
                if (usable(level, eye, look)) {
                    lookFrom(p, eye, look);
                    return;
                }
            }
        }
        Vec3 high = groundEye(level, a, degrees, 40).add(0, 40, 0);
        lookFrom(p, high, look);
    }

    /**
     * The spot {@code r} blocks from the altar at {@code degrees}, 3 blocks over the ground (no leaves counted). Over the void
     * (beyond an End island's edge: no block in the column) 3 blocks over the main arena's floor instead, beside the island
     * (R-2c: the camera stood at the world's bottom and looked up at the island's underside).
     */
    private static Vec3 groundEye(ServerLevel level, Vec3 a, double degrees, int r) {
        double ang = Math.toRadians(degrees);
        int x = (int) Math.round(a.x + Math.cos(ang) * r), z = (int) Math.round(a.z + Math.sin(ang) * r);
        level.getChunk(x >> 4, z >> 4);
        return new Vec3(x + 0.5, surfaceY(level, x, z) + 3, z + 0.5);
    }

    /**
     * A usable camera spot: a clear view toward the target, no ice over the eye (under a spike's overhang), and no leaves,
     * logs or ice within 2 blocks round it (a crown beside the eye fills half the wide shot though the view line is free).
     */
    private static boolean usable(ServerLevel level, Vec3 eye, Vec3 target) {
        if (!clearView(level, eye, target, 24)) return false;
        BlockPos e = BlockPos.containing(eye);
        if (ceiling) for (int up = 1; up <= 8; up++) if (!level.getBlockState(e.above(up)).isAir()) return false; // not under an overhang
        for (int up = 0; up <= 16; up++) if (level.getBlockState(e.above(up)).is(net.minecraft.tags.BlockTags.ICE)) return false;
        for (BlockPos q : BlockPos.betweenClosed(e.offset(-2, -1, -2), e.offset(2, 2, 2))) {
            BlockState s = level.getBlockState(q);
            if (s.is(net.minecraft.tags.BlockTags.LEAVES) || s.is(net.minecraft.tags.BlockTags.LOGS) || s.is(net.minecraft.tags.BlockTags.ICE)) return false;
        }
        return true;
    }

    /**
     * Whether the view from {@code eye} toward {@code target} is usable: nothing solid right at the eye (its first 3
     * blocks), and no leaves, logs or ice of any kind (a tree's crown, an ice spike) in its first {@code reach} blocks. The
     * land rising in front is fine.
     */
    private static boolean clearView(ServerLevel level, Vec3 eye, Vec3 target, double reach) {
        Vec3 d = target.subtract(eye).normalize();
        for (double t = 0; t <= reach; t += 0.5) {
            BlockPos q = BlockPos.containing(eye.add(d.scale(t)));
            BlockState s = level.getBlockState(q);
            if (s.is(net.minecraft.tags.BlockTags.LEAVES) || s.is(net.minecraft.tags.BlockTags.LOGS) || s.is(net.minecraft.tags.BlockTags.ICE)) {
                return false; // a tree's crown or an ice spike
            }
            if (t <= 3 && !s.isAir() && !s.canBeReplaced()) return false;
        }
        return true;
    }

    /** Beside a piece (by name): the camera offset (right, up, back) in the piece's frame, looking at its middle. */
    private static void piece(ServerPlayer p, String name, double right, double up, double back) {
        StructurePiece piece = first(name);
        if (piece == null || altar == null) return;
        if (carvedHall(p.serverLevel())) {
            inside(p, name); // carved into the rock: from inside it
            return;
        }
        BoundingBox b = piece.getBoundingBox();
        Vec3 c = new Vec3(b.getCenter().getX() + 0.5, b.minY() + 1, b.getCenter().getZ() + 0.5);
        Vec3 a = Vec3.atBottomCenterOf(altar);
        Vec3 toCore = new Vec3(a.x - c.x, 0, a.z - c.z).normalize();
        Vec3 side = new Vec3(-toCore.z, 0, toCore.x);
        Vec3 eye = c.add(toCore.scale(9 + back)).add(side.scale(right)).add(0, up, 0);
        // Nothing of another piece in front of the camera (R-2c fix round: a dome rib filled a hall shot): up 3 at a time.
        ServerLevel level = p.serverLevel();
        for (int k = 0; k < 6; k++) {
            var hit = level.clip(new net.minecraft.world.level.ClipContext(eye, c, net.minecraft.world.level.ClipContext.Block.COLLIDER,
                    net.minecraft.world.level.ClipContext.Fluid.NONE, p));
            if (hit.getType() == net.minecraft.world.phys.HitResult.Type.MISS || b.isInside(hit.getBlockPos()) || hit.getLocation().distanceTo(c) < 3) break;
            eye = eye.add(0, 3, 0);
        }
        lookFrom(p, eye, c);
    }

    /**
     * A piece at eye height from the ground between it and the core ({@code back} blocks toward the core from its middle,
     * {@code right} to the side): whether it stands on its pad or sits in a pit on the uphill side.
     */
    private static void pieceFromGround(ServerPlayer p, String name, double back, double right) {
        StructurePiece piece = first(name);
        if (piece == null || altar == null) return;
        ServerLevel level = p.serverLevel();
        BoundingBox b = piece.getBoundingBox();
        Vec3 c = new Vec3(b.getCenter().getX() + 0.5, b.minY() + 2, b.getCenter().getZ() + 0.5);
        Vec3 a = Vec3.atBottomCenterOf(altar);
        Vec3 toCore = new Vec3(a.x - c.x, 0, a.z - c.z).normalize();
        Vec3 at = c.add(toCore.scale(back)).add(new Vec3(-toCore.z, 0, toCore.x).scale(right));
        int x = (int) Math.floor(at.x), z = (int) Math.floor(at.z);
        level.getChunk(x >> 4, z >> 4);
        // in a carved hall the heightmap is the roof: at the piece's own floor instead (inside its carved space); else the
        // first free block over the ground (surfaceY: under the Nether's roof, over the void, beside a sky island)
        double ground = carvedHall(level) ? b.minY() + 1 : surfaceY(level, x, z);
        lookFrom(p, new Vec3(at.x, ground + 1.62, at.z), c);
    }

    /**
     * Down the vault's spiral shaft: from the open spot in its top layers with the deepest drop of air under it (the well
     * the stair winds round; a fixed corner put the eye inside a step or the wall on some rotations) to the shaft's
     * bottom on the other side.
     */
    private static void shaft(ServerPlayer p) {
        StructurePiece shaft = first(tour.pieces().shaft());
        if (shaft == null) return;
        ServerLevel level = p.serverLevel();
        BoundingBox b = shaft.getBoundingBox();
        BlockPos best = null;
        int deepest = -1;
        for (int y = b.maxY(); y >= b.maxY() - 6 && y > b.minY() + 2; y--) {
            for (int x = b.minX() + 1; x < b.maxX(); x++) {
                for (int z = b.minZ() + 1; z < b.maxZ(); z++) {
                    BlockPos q = new BlockPos(x, y, z);
                    if (!level.getBlockState(q).isAir() || !level.getBlockState(q.above()).isAir()) continue;
                    int drop = 0;
                    while (drop < b.getYSpan() && level.getBlockState(q.below(drop + 1)).isAir()) drop++;
                    if (drop > deepest) {
                        deepest = drop;
                        best = q;
                    }
                }
            }
        }
        Showcase.cmd(p, "effect give @s night_vision 999 0 true");
        Vec3 eye = best == null ? new Vec3(b.minX() + 1.5, b.maxY() - 0.5, b.minZ() + 1.5) : Vec3.atCenterOf(best).add(0, 0.6, 0);
        double tx = eye.x < (b.minX() + b.maxX() + 1) / 2.0 ? b.maxX() - 1.5 : b.minX() + 1.5, tz = eye.z < (b.minZ() + b.maxZ() + 1) / 2.0 ? b.maxZ() - 1.5 : b.minZ() + 1.5;
        lookFrom(p, eye, new Vec3(tx, b.minY() + 1, tz));
    }

    /** Inside a vault chamber (night vision on), looking at its lore tablet or chest. */
    private static void inside(ServerPlayer p, String names) {
        StructurePiece room = first(names);
        if (room == null) return;
        ServerLevel level = p.serverLevel();
        BoundingBox b = room.getBoundingBox();
        BlockPos target = null;
        for (BlockPos q : BlockPos.betweenClosed(b.minX(), b.minY(), b.minZ(), b.maxX(), b.maxY(), b.maxZ())) {
            if (level.getBlockState(q).is(Ruins.LORE_TABLET.get())) {
                target = q.immutable();
                break;
            }
        }
        Vec3 c = new Vec3(b.getCenter().getX() + 0.5, b.minY() + 1, b.getCenter().getZ() + 0.5);
        Vec3 t = target == null ? c : Vec3.atCenterOf(target);
        Vec3 dir = new Vec3(c.x - t.x, 0, c.z - t.z);
        Vec3 eye = (dir.lengthSqr() < 0.1 ? c.add(2, 0, 2) : c.add(dir.normalize().scale(3.5))).add(0, 1.4, 0);
        // the room's floor under the eye (R-2c: a room in a rock shell has its floor above its box's bottom)
        int ex = (int) Math.floor(eye.x), ez = (int) Math.floor(eye.z);
        for (int y = b.minY(); y <= b.maxY() - 2; y++) {
            BlockPos f = new BlockPos(ex, y, ez);
            if (!level.getBlockState(f).getCollisionShape(level, f).isEmpty() && level.getBlockState(f.above()).getCollisionShape(level, f.above()).isEmpty()
                    && level.getBlockState(f.above(2)).getCollisionShape(level, f.above(2)).isEmpty()) {
                eye = new Vec3(eye.x, y + 2.4, eye.z);
                break;
            }
        }
        Showcase.cmd(p, "effect give @s night_vision 999 0 true");
        lookFrom(p, eye, t);
    }

    /** Reads the vault entry chamber's tablet as a fresh reader: the codex opens at its inscription. */
    private static void readTablet(ServerPlayer p) {
        StructurePiece room = first(tour.pieces().vaultEntry());
        if (room == null) return;
        ServerLevel level = p.serverLevel();
        BoundingBox b = room.getBoundingBox();
        for (BlockPos q : BlockPos.betweenClosed(b.minX(), b.minY(), b.minZ(), b.maxX(), b.maxY(), b.maxZ())) {
            if (level.getBlockEntity(q) instanceof LoreTabletBlockEntity be) {
                Lore.clear(p);
                LoreTabletBlock.read(p, be.lore(), q.immutable());
                return;
            }
        }
    }

    private static void audit(ServerPlayer p) {
        if (start == null) return;
        LOG.info("[showcase] audit: {}", RuinAudit.audit(p.serverLevel(), start, tour.arenas()));
    }

    // ------------------------------------------------------------------ the boss on the real ruin

    /**
     * Frames {@code ticks[k]} ticks after an action ({@code shots[k]}, each with the {@code camera}). Only the frames the
     * showcase filter lets run are scheduled ({@link Showcase#shoots}), the first of them carrying the action: a filtered-out
     * step runs nothing, so an action on a frame the filter skips (a boss's stage change on its _fx_ frame) would not run
     * under a filter that keeps only the later frames. Every frame keeps its time from the action, whichever run.
     */
    private static void framesAfter(java.util.function.Consumer<ServerPlayer> action, java.util.function.Consumer<ServerPlayer> camera, String[] shots,
                                    int[] ticks) {
        int last = 0;
        boolean first = true;
        for (int k = 0; k < shots.length; k++) {
            if (!Showcase.shoots(shots[k])) continue;
            Showcase.step(ticks[k] - last, shots[k], 0, 0, CameraType.FIRST_PERSON, first ? action : camera);
            last = ticks[k];
            first = false;
        }
    }

    /** Ruins whose boss checks also take frames of the bosses' effects (one per dimension: the Ruins 2.0 merge with Fx 2.0). */
    static final java.util.Set<String> FX_RUINS = java.util.Set.of("frost", "magma", "capital", "herald", "citadel");

    /** The boss of the ruin being shown, summoned by its boss check (server thread), and the altar of its arena. */
    private static com.celestialascent.boss.CelestialBoss boss;
    private static BlockPos bossAltar;

    /**
     * On the ruin's last site: a boss summoned at its arena's altar (home: the altar; 7 blocks before an altar that faces
     * somewhere, such as the Empty Throne, else 7 south of it), a pig as its target; its stage change (the Frost Titan's
     * freeze), its forced attack (glacier walls), then its death, after which its arena must be as before (logged: blocks
     * that differ). Steps named ruin_KEY_boss_* (the main arena's boss), ruin_KEY_boss1_* (the next one's).
     */
    private static void bossCheck(Tour t, RuinSite.BossCheck check, String suffix) {
        String s = "ruin_" + t.key() + suffix;
        RuinArena arenaOf = t.arenas().get(Math.min(check.arena(), t.arenas().size() - 1));
        Showcase.step(80, s + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
            boss = null;
            bossAltar = null;
            if (altar == null || start == null) return;
            ServerLevel level = p.serverLevel();
            bossAltar = check.arena() == 0 ? altar : arenaOf.findAltar(level, start);
            if (bossAltar == null) return;
            Showcase.cmd(p, "effect clear @s");
            underCeilingLight(p);
            arenaBefore = snapshot(level, arenaOf, bossAltar);
            int above = arenaOf.altarAbove();
            BlockState altarState = level.getBlockState(bossAltar);
            var facingProp = net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING;
            net.minecraft.core.Direction front = altarState.hasProperty(facingProp) ? altarState.getValue(facingProp) : net.minecraft.core.Direction.SOUTH;
            BlockPos spawn = bossAltar.relative(front, 7).below(above - 1);
            BlockPos pigAt = bossAltar.relative(front, -8).below(above - 1);
            var pig = EntityType.PIG.create(level);
            pig.moveTo(pigAt.getX() + 0.5, pigAt.getY(), pigAt.getZ() + 0.5);
            pig.setNoAi(true);
            pig.setPersistenceRequired();
            level.addFreshEntity(pig);
            var type = EntityType.byString(check.entity()).orElse(null);
            if (type == null || !(type.create(level) instanceof com.celestialascent.boss.CelestialBoss b)) {
                LOG.warn("[showcase] no boss {}", check.entity());
                return;
            }
            b.moveTo(spawn.getX() + 0.5, spawn.getY(), spawn.getZ() + 0.5, front.toYRot() + 180, 0);
            b.setHome(bossAltar);
            var tag = new net.minecraft.nbt.CompoundTag();
            b.saveWithoutId(tag);
            tag.putBoolean("IntroDone", true);
            tag.putBoolean("PersistenceRequired", true);
            b.load(tag);
            level.addFreshEntity(b);
            boss = b;
            bossView(p, check, new Vec3(-16, 14, -22), new Vec3(0, -2, 2));
        });
        java.util.function.Consumer<ServerPlayer> stage = p -> {
            if (boss != null) boss.setHealth(boss.getMaxHealth() * check.stage2Health());
            bossView(p, check, new Vec3(-16, 18, -22), new Vec3(0, -2, 4));
        };
        java.util.function.Consumer<ServerPlayer> attack = p -> {
            var pig = p.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.animal.Pig.class, p.getBoundingBox().inflate(64)).stream().findFirst().orElse(null);
            if (boss != null && pig != null) {
                boss.setTarget(pig);
                boss.forceAttack(check.attack(), pig);
            }
            bossView(p, check, new Vec3(-18, 16, -20), new Vec3(0, -2, 5));
        };
        // The bosses' effects (Fx 2.0, stage c) on one ruin per dimension: frames into the stage change and the attack,
        // besides the usual ones, which keep their times (_stage 140 ticks after the change, _attack 60 after the attack)
        boolean fx = FX_RUINS.contains(t.key());
        framesAfter(stage, p -> bossView(p, check, new Vec3(-16, 18, -22), new Vec3(0, -2, 4)),
                fx ? new String[]{s + "_fx_stage_t20", s + "_stage"} : new String[]{s + "_stage"}, fx ? new int[]{20, 140} : new int[]{140});
        framesAfter(attack, p -> bossView(p, check, new Vec3(-18, 16, -20), new Vec3(0, -2, 5)),
                fx ? new String[]{s + "_fx_attack_t12", s + "_fx_attack_t28", s + "_attack"} : new String[]{s + "_attack"},
                fx ? new int[]{12, 28, 60} : new int[]{60});
        Showcase.step(80, s + "_after", 0, 0, CameraType.FIRST_PERSON, p -> bossView(p, check, new Vec3(-18, 16, -20), new Vec3(0, -2, 5)));
        Showcase.step(320, s + "_dying", 0, 0, CameraType.FIRST_PERSON, p -> {
            if (boss != null) boss.kill();
            Showcase.cmd(p, "kill @e[type=minecraft:pig]");
        });
        Showcase.step(80, s + "_restored", 0, 0, CameraType.FIRST_PERSON, p -> {
            if (bossAltar == null || arenaBefore == null) return;
            ServerLevel level = p.serverLevel();
            Map<BlockPos, BlockState> after = snapshot(level, arenaOf, bossAltar);
            int diff = 0;
            StringBuilder sb = new StringBuilder();
            for (var e : arenaBefore.entrySet()) {
                BlockState now = after.get(e.getKey());
                if (!e.getValue().equals(now)) {
                    if (diff++ < 8) sb.append(' ').append(e.getKey().toShortString()).append(' ').append(e.getValue().getBlock()).append("->").append(now.getBlock());
                }
            }
            LOG.info("[showcase] arena restore check on the real ruin ({}): {} blocks differ from before the fight{}", arenaOf.name(), diff, sb);
            bossView(p, check, new Vec3(-16, 18, -22), new Vec3(0, -2, 4));
        });
    }

    /**
     * A boss check's camera: on the main arena from the offsets given (from its altar, as the frost tour's); in another
     * arena (a hall with walls round it) from high over its ring on the main arena's side, looking down at the boss.
     */
    private static void bossView(ServerPlayer p, RuinSite.BossCheck check, Vec3 eye, Vec3 look) {
        if (bossAltar == null) return;
        if (check.arena() == 0 && carvedHall(p.serverLevel())) {
            // inside a carved hall: from over the fight ring's edge under the dome, looking down at the boss
            view(p, new Vec3(-11, 10, -13), new Vec3(0, -1, 3));
            return;
        }
        if (check.arena() == 0) {
            view(p, eye, look);
            return;
        }
        Vec3 o = Vec3.atBottomCenterOf(bossAltar), m = Vec3.atBottomCenterOf(altar);
        Vec3 dir = new Vec3(m.x - o.x, 0, m.z - o.z);
        dir = dir.lengthSqr() < 0.01 ? new Vec3(0, 0, 1) : dir.normalize();
        Vec3 side = new Vec3(-dir.z, 0, dir.x);
        lookFrom(p, o.add(dir.scale(10)).add(side.scale(5)).add(0, eye.y + 2, 0), o.add(dir.scale(4)).add(0, -1, 0));
    }

    /**
     * An arena's blocks: 33 blocks round its altar, from below the floor (a sky island: 20 under it, R-2c: the leviathan's
     * rim break takes island columns up to 16 deep) to above the walls' reach.
     */
    private static Map<BlockPos, BlockState> snapshot(ServerLevel level, RuinArena arena, BlockPos at) {
        Map<BlockPos, BlockState> out = new HashMap<>();
        int floor = arena.floor(at);
        int under = skyIsland(level) ? 20 : 3;
        for (BlockPos q : BlockPos.betweenClosed(at.getX() - 33, floor - under, at.getZ() - 33, at.getX() + 33, floor + 16, at.getZ() + 33)) {
            out.put(q.immutable(), level.getBlockState(q));
        }
        return out;
    }
}

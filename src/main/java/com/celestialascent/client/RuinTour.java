package com.celestialascent.client;

import com.celestialascent.ruins.Lore;
import com.celestialascent.ruins.LoreTabletBlock;
import com.celestialascent.ruins.LoreTabletBlockEntity;
import com.celestialascent.ruins.RuinAudit;
import com.celestialascent.ruins.RuinPlacer;
import com.celestialascent.ruins.Ruins;
import com.celestialascent.ruins.SiteSearch;
import com.celestialascent.titans.FrostTitan;
import com.celestialascent.titans.Titans;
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
 * Showcase "ruin tour" (Ruins 2.0): finds frost shrines in real terrain of the dev world (fresh land far out, several
 * sites so the variants show; prepare it with tools/devworld/prepare.sh), audits each ({@link RuinAudit}: floating
 * parts, the fight ring) and photographs it from above, from a corner, along the approach, into the arena, from outside
 * at ground level on two sides (how the skirt meets the land), at an outer building, at the vault hall (from above and
 * from the ground on its uphill side) and inside the vault; reads a tablet (the codex opens at its inscription); at
 * night once. Then the boss check: the Frost Titan at
 * the shrine's altar, its stage 2 freeze and glacier walls, and its death restoring the arena (compared block by block).
 *
 * <p>Every step is named ruin_frost_*, so {@code -PshowcaseOnly="ruin_.*"} runs the tour alone.
 */
final class RuinTour {
    private RuinTour() {}

    private static final org.slf4j.Logger LOG = LogUtils.getLogger();

    /** The site being photographed (server thread). */
    private static StructureStart start;
    private static BlockPos altar;
    private static Map<BlockPos, BlockState> arenaBefore;

    /**
     * One ruin's tour: its structure id, the shot prefix (ruin_KEY_SITE_...), its dimension, and far-out origins in the
     * dev world (seed 1448277976, land nobody generated yet) to search from; each search takes the nearest.
     * R-2: add a line per ruin (origins found with /celestialascent ruins find in a dev server).
     */
    record Tour(String structure, String key, String dimension, int[][] origins) {}

    static final List<Tour> TOURS = List.of(
            // frost shrines found from these (R-1's locate positions; the fourth now finds its neighbour: R-1's fourth
            // straddled a stony shore, which the stricter biome share refuses)
            new Tour("frost_shrine", "frost", "minecraft:overworld", new int[][]{{-19024, 34368}, {36160, 24976}, {-41376, -18704}, {-56304, 4064}}));

    /** The ruin being shown (server thread). */
    private static Tour tour = TOURS.get(0);

    static void add() {
        for (Tour t : TOURS) addTour(t);
        bossCheck();
        Showcase.step(20, "ruin_frost_stats", 0, 0, CameraType.FIRST_PERSON, p -> LOG.info("[ruins] site checks this session: {}", SiteSearch.STATS));
    }

    private static void addTour(Tour t) {
        for (int k = 0; k < t.origins().length; k++) {
            String s = "ruin_" + t.key() + "_" + k;
            int[] o = t.origins()[k];
            Showcase.step(1500, s + "_find", 0, 90, CameraType.FIRST_PERSON, p -> {
                tour = t;
                find(p, o[0], o[1]);
            });
            Showcase.step(450, s + "_top", 0, 90, CameraType.FIRST_PERSON, p -> view(p, new Vec3(0, 105, 0.1), Vec3.ZERO));
            Showcase.step(250, s + "_aerial", 0, 0, CameraType.FIRST_PERSON, p -> view(p, new Vec3(52, 44, 52), new Vec3(0, -4, 0)));
            Showcase.step(250, s + "_approach", 0, 0, CameraType.FIRST_PERSON, RuinTour::approach);
            Showcase.step(200, s + "_arena", 0, 0, CameraType.FIRST_PERSON, RuinTour::arena);
            Showcase.step(200, s + "_edge", 0, 0, CameraType.FIRST_PERSON, p -> edge(p, 20));
            Showcase.step(200, s + "_edge2", 0, 0, CameraType.FIRST_PERSON, p -> edge(p, 200));
            Showcase.step(200, s + "_outer", 0, 0, CameraType.FIRST_PERSON, p -> piece(p, "watch_post|shrine_house", 5, 12, 4));
            Showcase.step(200, s + "_hall", 0, 0, CameraType.FIRST_PERSON, p -> piece(p, "vault_hall", 4, 13, -4));
            Showcase.step(150, s + "_hall_ground", 0, 0, CameraType.FIRST_PERSON, p -> pieceFromGround(p, "vault_hall", 13, 4));
            Showcase.step(120, s + "_shaft", 0, 0, CameraType.FIRST_PERSON, RuinTour::shaft);
            Showcase.step(150, s + "_vault", 0, 0, CameraType.FIRST_PERSON, p -> inside(p, "vault_ante"));
            Showcase.step(150, s + "_vault_room", 0, 0, CameraType.FIRST_PERSON, p -> inside(p, "vault_treasury|vault_crypt|vault_choir"));
            if (k == 0) {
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

    private static void find(ServerPlayer p, int ox, int oz) {
        Showcase.cmd(p, "effect clear @s");
        Showcase.cmd(p, "time set 6000");
        Showcase.cmd(p, "gamemode spectator");
        start = null;
        altar = null;
        ServerLevel level = p.server.getLevel(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.DIMENSION,
                net.minecraft.resources.ResourceLocation.parse(tour.dimension())));
        if (level == null) return;
        var holder = RuinPlacer.structure(level, tour.structure()).orElse(null);
        if (holder == null) return;
        long t0 = System.nanoTime();
        var found = level.getChunkSource().getGenerator().findNearestMapStructure(level, HolderSet.direct(holder), new BlockPos(ox, 100, oz), 100, false);
        long ms = (System.nanoTime() - t0) / 1_000_000;
        if (found == null) {
            LOG.warn("[showcase] no {} near {} {} ({} ms)", tour.structure(), ox, oz, ms);
            return;
        }
        BlockPos at = found.getFirst();
        start = level.getChunk(at.getX() >> 4, at.getZ() >> 4, ChunkStatus.STRUCTURE_STARTS).getStartForStructure(holder.value());
        if (start == null || start.getPieces().isEmpty()) return;
        BoundingBox core = start.getPieces().get(0).getBoundingBox();
        // Load the core's chunks now, so the altar can be found and the arena audited (the ruin generates with them).
        for (int cx = core.minX() >> 4; cx <= core.maxX() >> 4; cx++) for (int cz = core.minZ() >> 4; cz <= core.maxZ() >> 4; cz++) level.getChunk(cx, cz);
        altar = RuinAudit.findAltar(level, core);
        LOG.info("[showcase] {} near {} {} found in {} ms at {}: core {} {} rotation {}, {} pieces: {}", tour.structure(), ox, oz, ms, at.toShortString(),
                RuinAudit.name(start.getPieces().get(0)), core, ((net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece) start.getPieces().get(0)).getRotation(),
                start.getPieces().size(), start.getPieces().stream().map(RuinAudit::name).map(n -> n.replace("celestialascent:ruins/" + tour.key() + "/", "")).toList());
        var site = SiteSearch.find(SiteSearch.terrain(new net.minecraft.world.level.levelgen.structure.Structure.GenerationContext(level.registryAccess(),
                        level.getChunkSource().getGenerator(), level.getChunkSource().getGenerator().getBiomeSource(), level.getChunkSource().randomState(),
                        level.getStructureManager(), level.getSeed(), start.getChunkPos(), level, b -> true)),
                ((com.celestialascent.ruins.RuinStructure) holder.value()).site(), start.getChunkPos().getMiddleBlockX(), start.getChunkPos().getMiddleBlockZ(), null);
        LOG.info("[showcase] its site: {}", site.map(Object::toString).orElse("?"));
        view(p, new Vec3(0, 95, 0.1), Vec3.ZERO);
    }

    /** Teleports to the altar plus {@code eye}, looking at the altar plus {@code look}. */
    private static void view(ServerPlayer p, Vec3 eye, Vec3 look) {
        if (altar == null) return;
        Vec3 a = Vec3.atBottomCenterOf(altar);
        lookFrom(p, a.add(eye), a.add(look));
    }

    private static void lookFrom(ServerPlayer p, Vec3 from, Vec3 to) {
        double dx = to.x - from.x, dy = to.y - from.y, dz = to.z - from.z;
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz)));
        Showcase.cmd(p, String.format(java.util.Locale.ROOT, "execute in %s run tp @s %.2f %.2f %.2f %.1f %.1f",
                tour.dimension(), from.x, from.y - 1.62, from.z, yaw, pitch));
    }

    private static StructurePiece first(String pattern) {
        if (start == null) return null;
        for (StructurePiece piece : start.getPieces()) if (RuinAudit.name(piece).matches(".*(" + pattern + ").*")) return piece;
        return null;
    }

    /** From the arrival gate (beyond it, a little up), looking along the approach at the shrine. */
    private static void approach(ServerPlayer p) {
        audit(p);
        StructurePiece gate = first("approach_gate");
        if (gate == null || altar == null) {
            view(p, new Vec3(0, 20, 60), Vec3.ZERO);
            return;
        }
        Vec3 g = Vec3.atBottomCenterOf(gate.getBoundingBox().getCenter()).with(net.minecraft.core.Direction.Axis.Y, gate.getBoundingBox().minY());
        Vec3 a = Vec3.atBottomCenterOf(altar);
        Vec3 away = new Vec3(g.x - a.x, 0, g.z - a.z).normalize();
        lookFrom(p, g.add(away.scale(8)).add(0, 6, 0), a.add(0, 4, 0));
    }

    /** From the fight ring's edge on the approach avenue, at eye height, into the arena. */
    private static void arena(ServerPlayer p) {
        if (altar == null) return;
        StructurePiece gate = first("approach_[ab]");
        Vec3 a = Vec3.atBottomCenterOf(altar);
        Vec3 dir = gate == null ? new Vec3(0, 0, 1) : new Vec3(gate.getBoundingBox().getCenter().getX() - a.x, 0, gate.getBoundingBox().getCenter().getZ() - a.z).normalize();
        Vec3 dirSnap = Math.abs(dir.x) > Math.abs(dir.z) ? new Vec3(Math.signum(dir.x), 0, 0) : new Vec3(0, 0, Math.signum(dir.z));
        lookFrom(p, a.add(dirSnap.scale(24)).add(0, -1, 0).add(0, 1.62, 0), a.add(0, -0.5, 0));
    }

    /**
     * From outside, on the ground beyond the ruin's edge (and its skirt), at {@code degrees} around it, looking at the
     * wall's foot: how the ruin meets the land. If a tree's crown (or anything else) is in front of the camera there, the
     * nearest clear spot (a little round the ruin, nearer or farther) is taken, and above the treetops if none is clear.
     */
    private static void edge(ServerPlayer p, double degrees) {
        if (altar == null) return;
        ServerLevel level = p.serverLevel();
        Vec3 a = Vec3.atBottomCenterOf(altar), look = a.add(0, -1, 0);
        int[] turns = {0, 10, -10, 20, -20, 30, -30, 45, -45};
        int[] radii = {54, 48, 60, 42};
        for (int r : radii) {
            for (int turn : turns) {
                double ang = Math.toRadians(degrees + turn);
                int x = (int) Math.round(a.x + Math.cos(ang) * r), z = (int) Math.round(a.z + Math.sin(ang) * r);
                level.getChunk(x >> 4, z >> 4);
                Vec3 eye = new Vec3(x + 0.5, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) + 3, z + 0.5);
                if (clearView(level, eye, look, 24)) {
                    lookFrom(p, eye, look);
                    return;
                }
            }
        }
        // In a forest: up from the wanted spot until the view clears the crowns.
        double ang = Math.toRadians(degrees);
        int x = (int) Math.round(a.x + Math.cos(ang) * 54), z = (int) Math.round(a.z + Math.sin(ang) * 54);
        Vec3 eye = new Vec3(x + 0.5, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) + 3, z + 0.5);
        for (int up = 0; up < 40 && !clearView(level, eye, look, 24); up += 2) eye = eye.add(0, 2, 0);
        lookFrom(p, eye, look);
    }

    /**
     * Whether the view from {@code eye} toward {@code target} is usable: nothing solid right at the eye (its first 3
     * blocks), and no leaves, logs or packed ice (a tree's crown, an ice spike) in its first {@code reach} blocks. The land
     * rising in front is fine.
     */
    private static boolean clearView(ServerLevel level, Vec3 eye, Vec3 target, double reach) {
        Vec3 d = target.subtract(eye).normalize();
        for (double t = 0; t <= reach; t += 0.5) {
            BlockPos q = BlockPos.containing(eye.add(d.scale(t)));
            BlockState s = level.getBlockState(q);
            if (s.is(net.minecraft.tags.BlockTags.LEAVES) || s.is(net.minecraft.tags.BlockTags.LOGS) || s.is(net.minecraft.world.level.block.Blocks.PACKED_ICE)) {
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
        BoundingBox b = piece.getBoundingBox();
        Vec3 c = new Vec3(b.getCenter().getX() + 0.5, b.minY() + 1, b.getCenter().getZ() + 0.5);
        Vec3 a = Vec3.atBottomCenterOf(altar);
        Vec3 toCore = new Vec3(a.x - c.x, 0, a.z - c.z).normalize();
        Vec3 side = new Vec3(-toCore.z, 0, toCore.x);
        lookFrom(p, c.add(toCore.scale(9 + back)).add(side.scale(right)).add(0, up, 0), c);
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
        lookFrom(p, new Vec3(at.x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) + 1.62, at.z), c);
    }

    /** Down the vault's spiral shaft, from over one corner step to the bottom of the opposite corner. */
    private static void shaft(ServerPlayer p) {
        StructurePiece shaft = first("vault_stairs");
        if (shaft == null) return;
        BoundingBox b = shaft.getBoundingBox();
        Showcase.cmd(p, "effect give @s night_vision 999 0 true");
        lookFrom(p, new Vec3(b.minX() + 1.5, b.maxY() - 0.5, b.minZ() + 1.5), new Vec3(b.maxX() - 1.5, b.minY() + 1, b.maxZ() - 1.5));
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
        Showcase.cmd(p, "effect give @s night_vision 999 0 true");
        lookFrom(p, eye, t);
    }

    /** Reads the antechamber's tablet as a fresh reader: the codex opens at its inscription. */
    private static void readTablet(ServerPlayer p) {
        StructurePiece room = first("vault_ante");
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
        LOG.info("[showcase] audit: {}", RuinAudit.audit(p.serverLevel(), start, altar));
    }

    // ------------------------------------------------------------------ the boss on the real ruin

    /**
     * On the last site: the Frost Titan summoned at the altar's spot (home: the altar), a pig as its target; stage 2 (its
     * freeze), glacier walls, then its death, after which the arena must be as before (logged: blocks that differ).
     */
    private static void bossCheck() {
        Showcase.step(80, "ruin_frost_boss_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
            if (altar == null) return;
            ServerLevel level = p.serverLevel();
            Showcase.cmd(p, "effect clear @s");
            arenaBefore = snapshot(level);
            BlockPos spawn = altar.offset(0, -2, 7);
            var pig = EntityType.PIG.create(level);
            pig.moveTo(altar.getX() + 0.5, altar.getY() - 2, altar.getZ() - 8.5);
            pig.setNoAi(true);
            pig.setPersistenceRequired();
            level.addFreshEntity(pig);
            FrostTitan titan = Titans.FROST_TITAN.get().create(level);
            titan.moveTo(spawn.getX() + 0.5, spawn.getY(), spawn.getZ() + 0.5, 180, 0);
            titan.setHome(altar);
            var tag = new net.minecraft.nbt.CompoundTag();
            titan.saveWithoutId(tag);
            tag.putBoolean("IntroDone", true);
            tag.putBoolean("PersistenceRequired", true);
            titan.load(tag);
            level.addFreshEntity(titan);
            view(p, new Vec3(-16, 14, -22), new Vec3(0, -2, 2));
        });
        Showcase.step(140, "ruin_frost_boss_freeze", 0, 0, CameraType.FIRST_PERSON, p -> {
            Showcase.cmd(p, "data merge entity @e[type=celestialascent:frost_titan,limit=1] {Health:240f}");
            view(p, new Vec3(-16, 18, -22), new Vec3(0, -2, 4));
        });
        Showcase.step(60, "ruin_frost_boss_walls", 0, 0, CameraType.FIRST_PERSON, p -> {
            Showcase.frostForce(p, "glacier_wall");
            view(p, new Vec3(-18, 16, -20), new Vec3(0, -2, 5));
        });
        Showcase.step(320, "ruin_frost_boss_dying", 0, 0, CameraType.FIRST_PERSON, p -> {
            Showcase.cmd(p, "kill @e[type=celestialascent:frost_titan]");
            Showcase.cmd(p, "kill @e[type=minecraft:pig]");
        });
        Showcase.step(80, "ruin_frost_boss_restored", 0, 0, CameraType.FIRST_PERSON, p -> {
            if (altar == null || arenaBefore == null) return;
            ServerLevel level = p.serverLevel();
            Map<BlockPos, BlockState> after = snapshot(level);
            int diff = 0;
            StringBuilder sb = new StringBuilder();
            for (var e : arenaBefore.entrySet()) {
                BlockState now = after.get(e.getKey());
                if (!e.getValue().equals(now)) {
                    if (diff++ < 8) sb.append(' ').append(e.getKey().toShortString()).append(' ').append(e.getValue().getBlock()).append("->").append(now.getBlock());
                }
            }
            LOG.info("[showcase] arena restore check on the real ruin: {} blocks differ from before the fight{}", diff, sb);
            view(p, new Vec3(-16, 18, -22), new Vec3(0, -2, 4));
        });
    }

    /** The arena's blocks: 33 blocks round the altar, from below the floor to above the walls' reach. */
    private static Map<BlockPos, BlockState> snapshot(ServerLevel level) {
        Map<BlockPos, BlockState> out = new HashMap<>();
        int floor = altar.getY() - 3;
        for (BlockPos q : BlockPos.betweenClosed(altar.getX() - 33, floor - 3, altar.getZ() - 33, altar.getX() + 33, floor + 16, altar.getZ() + 33)) {
            out.put(q.immutable(), level.getBlockState(q));
        }
        return out;
    }
}

package com.celestialascent.test;

import com.celestialascent.boss.BossMinion;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.guide.LoreEntries;
import com.celestialascent.ruins.LoreTabletBlockEntity;
import com.celestialascent.ruins.RuinArena;
import com.celestialascent.ruins.RuinAudit;
import com.celestialascent.ruins.RuinPlacer;
import com.celestialascent.ruins.RuinSkirtPiece;
import com.celestialascent.ruins.RuinStructure;
import com.celestialascent.ruins.Ruins;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.phys.AABB;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.function.Consumer;

/**
 * The GameTest checks every ruin shares (Ruins 2.0), with nothing about any one ruin in here: a {@link Case} describes the
 * ruin, and {@code RuinTests} has one short test per check and ruin. R-2: add a Case and copy the frost tests' lines.
 *
 * <p>Tests that place a ruin use their own spot far from the test grid, and put the land back as the generator made it
 * (the superflat layers) before and after ({@link #restore}): the test world is kept between runs, and a run must never
 * build on the last one's blocks. Chunks are kept loaded with a ticket that runs out by itself ({@link #keepLoaded}),
 * never forced.
 */
public final class RuinChecks {
    private RuinChecks() {}

    /**
     * One ruin for the checks: its structure id, its vault's first pool (the piece the vault hangs from, built alone for
     * the vault check), the inscription that names the summoning item, the vault chests' loot table, and its arenas
     * ({@link RuinArena}: each with its piece, altar, fight floor, ring and headroom; one is usually on the core, the
     * ruined capital has a second in its throne hall).
     */
    public record Case(String structure, String vaultPool, String sigil, ResourceKey<LootTable> loot, List<RuinArena> arenas) {
        /** A ruin with one arena, on its core, measured from a boss altar {@code altarAbove} over the floor. */
        public Case(String structure, String vaultPool, String sigil, ResourceKey<LootTable> loot, double fightFloor, double ringOuter, int altarAbove) {
            this(structure, vaultPool, sigil, loot, List.of(RuinArena.core(fightFloor, ringOuter, altarAbove)));
        }

        /** A ruin's case from its site (structure id, vault table, arenas), its vault's first pool and its summoning inscription. */
        public static Case of(com.celestialascent.ruins.site.RuinSite site, String vaultPool, String sigil) {
            return new Case(site.structure(), vaultPool, sigil, site.vault().table(), site.arenas());
        }

        /** The arena on the core (the site's middle, at the site's ground height), or the first one. */
        public RuinArena main() {
            return arenas.stream().filter(RuinArena::onCore).findFirst().orElse(arenas.get(0));
        }

        public Holder<Structure> holder(ServerLevel level) {
            return RuinPlacer.structure(level, structure).orElseThrow(() -> new IllegalStateException("no structure " + structure));
        }

        public RuinStructure ruin(ServerLevel level) {
            return (RuinStructure) holder(level).value();
        }
    }

    /** The generator's ground (the top solid block's height) at a column. */
    static int ground(ServerLevel level, int x, int z) {
        return level.getChunkSource().getGenerator().getFirstOccupiedHeight(x, z, Heightmap.Types.OCEAN_FLOOR_WG, level, level.getChunkSource().randomState());
    }

    /**
     * Where the tests put a ruin's floor: a sky island ({@code sky_island}, R-2c: the sanctums over the Fallen Stars, whose
     * underside and vault hang 26 blocks under the floor; at the superflat ground they would lie under the world's bottom)
     * at its site's {@code fixed_y}; another core at a fixed height (R-2b: the Abyss citadel's hall) at the ground raised by
     * its layers under its floor ({@code ground_level}: its shell), so its bottom layer stands on the superflat ground
     * (a few blocks over the world's bottom: no room under it there); every other ruin at the ground, its layers under the
     * floor in the ground as in the world (the tide's and the star gate's two), unless they would reach under the world's
     * bottom: then raised by them as well (R-2b: the ruined capital's keel of 6; the compact star gate's rock of 19).
     */
    static int floorY(ServerLevel level, Case c, int x, int z) {
        RuinStructure r = c.ruin(level);
        var fixedY = r.site().fixedY();
        if (r.skyIsland() && fixedY.isPresent()) return fixedY.get();
        int ground = ground(level, x, z);
        // the core's bottom layer lies at ground - ground_level (RuinStructure.assemble starts the piece one over it), and
        // the block under it must be in the world, or the audit reads the column as floating
        boolean lift = fixedY.isPresent() || ground - r.groundLevel() - 1 < level.getMinBuildHeight();
        return ground + (lift ? r.groundLevel() : 0);
    }

    /** The ruin's start with its core centred on (x, z), its floor at {@link #floorY}, its layout from {@code seed}. */
    static StructureStart start(ServerLevel level, Case c, int x, int z, long seed) {
        return c.ruin(level).startAt(level, c.holder(level), x, z, floorY(level, c, x, z), seed);
    }

    static StructureStart start(ServerLevel level, Case c, int x, int z) {
        return start(level, c, x, z, level.getSeed());
    }

    /** Everything a placed start can touch: its box (the skirt's margin included), its foundations below, room above. */
    static BoundingBox area(StructureStart start) {
        BoundingBox b = start.getBoundingBox();
        return new BoundingBox(b.minX() - 2, b.minY() - 40, b.minZ() - 2, b.maxX() + 2, b.maxY() + 12, b.maxZ() + 2);
    }

    /** Puts an area back to the generator's terrain (the superflat layers here) and removes every entity but players in it. */
    static void restore(ServerLevel level, BoundingBox box) {
        var gen = level.getChunkSource().getGenerator();
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        int minY = Math.max(level.getMinBuildHeight(), box.minY()), maxY = Math.min(level.getMaxBuildHeight() - 1, box.maxY());
        for (ChunkPos cp : RuinPlacer.chunks(box)) level.getChunk(cp.x, cp.z);
        for (int x = box.minX(); x <= box.maxX(); x++) {
            for (int z = box.minZ(); z <= box.maxZ(); z++) {
                var column = gen.getBaseColumn(x, z, level, level.getChunkSource().randomState());
                for (int y = minY; y <= maxY; y++) {
                    BlockState want = column.getBlock(y);
                    if (level.getBlockState(p.set(x, y, z)) != want) level.setBlock(p, want, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                }
            }
        }
        for (Entity e : level.getEntitiesOfClass(Entity.class, AABB.of(box), e -> !(e instanceof ServerPlayer))) e.discard();
    }

    private static final TicketType<ChunkPos> TICKET = TicketType.create("celestialascent_ruin_test", Comparator.comparingLong(ChunkPos::toLong), 600);

    /** Keeps a box's chunks loaded with their entities ticking for {@code 600} ticks: a ticket that runs out by itself. */
    static void keepLoaded(ServerLevel level, BoundingBox box) {
        for (ChunkPos cp : RuinPlacer.chunks(box)) level.getChunkSource().addRegionTicket(TICKET, cp, 2, cp);
    }

    /**
     * Holds a ruin's ground for the helper's test while it runs ({@link FailedTestCleanup#holdGround}): the ruin tests place
     * their ruins, guardians and bosses thousands of blocks from their grid spot, where the base's cleanup would otherwise
     * drop a mob of this mod that loads from disk ({@code dropLeftovers}) and a failed neighbour's sweep would not know them.
     */
    static void hold(GameTestHelper h, BoundingBox area) {
        FailedTestCleanup.holdGround(h, AABB.of(area).inflate(16));
    }

    /** The main arena's altar in the placed ruin (the core's), or null. */
    static BlockPos altar(ServerLevel level, StructureStart start, Case c) {
        return c.main().findAltar(level, start);
    }

    /**
     * What is wrong with the arenas of a placed start, per arena (empty if nothing): its piece and altar are there, nothing
     * over 1 block high stands in its fight ring, its fight floor has no holes and its headroom (most of it open up to the
     * arena's headroom), and the altar can be reached on foot from the ring's edge within the arena's piece.
     */
    public static List<String> arenaProblems(ServerLevel level, StructureStart start, List<RuinArena> arenas) {
        List<String> out = new ArrayList<>();
        for (RuinArena a : arenas) {
            StructurePiece piece = a.pieceIn(start);
            if (piece == null) {
                out.add(a.name() + ": no piece " + a.piece());
                continue;
            }
            BlockPos altar = a.findAltar(level, piece.getBoundingBox());
            if (altar == null) {
                out.add(a.name() + ": no altar in " + RuinAudit.name(piece));
                continue;
            }
            int floor = a.floor(altar);
            List<BlockPos> blocked = a.ringBlocked(level, altar, 6);
            if (!blocked.isEmpty()) out.add(a.name() + ": blocks over 1 high in the fight ring " + blocked.stream()
                    .map(p -> p.toShortString() + " " + level.getBlockState(p).getBlock()).toList());
            // A big floor has a dais round the altar and pillars near its edge; a small one (a hall) is checked whole.
            double inner = a.fightFloor() > 8 ? a.fightFloor() - 4.5 : a.fightFloor() - 0.5;
            int dais = a.fightFloor() > 8 ? 3 : 0, r = (int) Math.ceil(inner), checked = 0, open = 0;
            List<String> holes = new ArrayList<>();
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    if (Math.hypot(dx, dz) > inner || Math.abs(dx) <= dais && Math.abs(dz) <= dais) continue;
                    BlockPos p = new BlockPos(altar.getX() + dx, floor, altar.getZ() + dz);
                    checked++;
                    if (level.getBlockState(p).isAir() && holes.size() < 4) holes.add(p.toShortString());
                    if (level.getBlockState(p.above(Math.min(6, a.headroom()))).isAir() && level.getBlockState(p.above(a.headroom())).isAir()) open++;
                }
            }
            if (!holes.isEmpty()) out.add(a.name() + ": holes in the fight floor " + holes);
            if (open < checked * 0.9) out.add(a.name() + ": the fight floor lacks its headroom: " + open + " of " + checked + " open");
            String walk = walkTo(level, altar.offset((int) a.ringOuter() - 1, -a.altarAbove() + 1, 0), altar, piece.getBoundingBox());
            if (walk != null) out.add(a.name() + ": walking from the ring's edge to the altar: " + walk);
        }
        return out;
    }

    // ------------------------------------------------------------------ the checks

    /**
     * The ruin generates in full on flat land: the core first and the skirt right after it, the altar where the core's
     * middle is with the fight floor at the site's ground height, nothing over 1 block high in the fight ring, the fight
     * floor flat with its headroom, and the altar reachable on foot from the ring's edge. {@code pieces} checks the ruin's
     * own piece list (its names).
     */
    static void generates(GameTestHelper h, Case c, int x, int z, Consumer<List<String>> pieces) {
        ServerLevel level = h.getLevel();
        StructureStart start = start(level, c, x, z); // raised by the core's layers under its floor (floorY)
        h.assertTrue(start.isValid(), "the ruin assembles");
        BoundingBox area = area(start);
        hold(h, area);
        restore(level, area);
        List<String> names = start.getPieces().stream().map(RuinAudit::name).toList();
        h.assertTrue(RuinStructure.core(start) != null && names.get(0).contains("core"), "the core comes first: " + names.get(0));
        if (c.ruin(level).skirt().isPresent()) h.assertTrue(start.getPieces().get(1) instanceof RuinSkirtPiece, "the skirt right after the core");
        pieces.accept(names);
        RuinPlacer.place(level, start);
        BoundingBox core = RuinStructure.core(start).getBoundingBox();
        BlockPos altar = altar(level, start, c);
        h.assertTrue(altar != null, "the main arena's altar stands in its piece");
        if (c.main().onCore()) {
            CoreTests.eq(h, floorY(level, c, x, z), c.main().floor(altar), "the core's fight floor lies at the site's ground height");
            CoreTests.eq(h, (core.minX() + core.maxX()) / 2, altar.getX(), "the altar in the core's middle (x)");
        }
        // Every arena the ruin declares: its ring clear, its floor whole with its headroom, its altar reachable on foot.
        CoreTests.eq(h, List.of(), arenaProblems(level, start, c.arenas()), "what is wrong with the arenas");
        var audit = RuinAudit.audit(level, start, c.arenas());
        // A sky island (R-2c) hangs in the air here by design: its land is not the test world's, so only its rings are
        // audited (its integration is checked in the tour's shots).
        boolean sky = c.ruin(level).skyIsland();
        h.assertTrue((sky || audit.checked() > 1000 && audit.floating() == 0) && audit.ringBlocked() == 0, "no surface piece floats, no ring blocked: " + audit);
        restore(level, area);
    }

    /**
     * The vault, built from its first pool in the air (rigid pieces: terrain does not matter): 2 to 4 chambers well below
     * the piece it hangs from, chests rolling the ruin's vault table, known inscriptions with the summoning one among them,
     * and guardians that belong to no boss and stay put.
     */
    static void vault(GameTestHelper h, Case c, int x, int z) {
        ServerLevel level = h.getLevel();
        var pool = RuinPlacer.pool(level, c.vaultPool()).orElse(null);
        h.assertTrue(pool != null, "the vault pool exists");
        StructureStart start = RuinPlacer.assemble(level, c.holder(level), pool, new BlockPos(x, 40, z), 8, 80);
        h.assertTrue(start.isValid(), "the vault assembles");
        BoundingBox whole = start.getBoundingBox(), area = whole.inflatedBy(4);
        hold(h, area);
        restore(level, area);
        keepLoaded(level, whole); // far from the test grid: the guardians must tick
        List<StructurePiece> below = start.getPieces().stream().filter(p -> !RuinStructure.surfacePiece(p, false) && p != start.getPieces().get(0)).toList();
        h.assertTrue(below.size() >= 3, "the vault's pieces under its hall: " + start.getPieces().stream().map(RuinAudit::name).toList());
        int hallFloor = start.getPieces().get(0).getBoundingBox().minY();
        BoundingBox box = RuinPlacer.place(level, start);
        int chests = 0;
        Set<String> tablets = new HashSet<>();
        for (BlockPos p : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ())) {
            BlockState s = level.getBlockState(p);
            if (s.getBlock() instanceof ChestBlock && level.getBlockEntity(p) instanceof ChestBlockEntity chest) {
                CoreTests.eq(h, c.loot(), chest.getLootTable(), "a vault chest's loot table");
                if (p.getY() <= hallFloor - 6) chests++;
            }
            if (s.is(Ruins.LORE_TABLET.get()) && level.getBlockEntity(p) instanceof LoreTabletBlockEntity t) tablets.add(t.lore());
        }
        h.assertTrue(chests >= 2, "chests well below the hall: " + chests);
        h.assertTrue(tablets.contains(c.sigil()), "the tablet naming the summoning item: " + tablets);
        h.assertTrue(tablets.size() >= 2 && tablets.stream().allMatch(id -> LoreEntries.get(id) != null), "known inscriptions: " + tablets);
        h.runAfterDelay(20, () -> {
            List<Mob> guardians = level.getEntitiesOfClass(Mob.class, AABB.of(box), m -> m.isPersistenceRequired() && m.isAlive());
            h.assertTrue(guardians.size() >= 2, "guardians keep watch: " + guardians.size());
            for (Mob m : guardians) {
                if (m instanceof BossMinion bm) h.assertTrue(bm.isGuardian() && bm.bossId() == null, "a guardian minion belongs to no boss");
            }
            h.runAfterDelay(45, () -> {
                for (Mob m : guardians) h.assertTrue(!m.isRemoved(), "a guardian stays (no boss to leave with): " + m);
                restore(level, area);
                h.succeed();
            });
        });
    }

    /** The top block's height of the land {@link #sculpt} makes at a column. */
    static int sculpted(int ground, int x, int z) {
        return ground + Math.max(-2, (int) Math.round(2 + 3.5 * Math.sin(x / 30.0) + 3 * Math.cos(z / 34.0)));
    }

    /**
     * Land that is not flat, the same every time, as rough as a site may be (rising up to 8 blocks above the floor):
     * hills up to 8 or 9 blocks over the ground and hollows 2 blocks into it (the superflat test world has only three
     * blocks over its bottom), stone under dirt under grass.
     */
    static void sculpt(ServerLevel level, BoundingBox box, int ground) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int x = box.minX(); x <= box.maxX(); x++) {
            for (int z = box.minZ(); z <= box.maxZ(); z++) {
                int top = sculpted(ground, x, z);
                for (int y = Math.min(top, ground) - 1; y <= Math.max(top, ground) + 1; y++) {
                    BlockState want = y > top ? Blocks.AIR.defaultBlockState() : y == top ? Blocks.GRASS_BLOCK.defaultBlockState()
                            : y >= top - 2 ? Blocks.DIRT.defaultBlockState() : Blocks.STONE.defaultBlockState();
                    level.setBlock(p.set(x, y, z), want, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                }
            }
        }
    }

    /** Every block of an area, as block state ids (compact enough for a whole ruin). */
    static int[] read(ServerLevel level, BoundingBox box) {
        int[] out = new int[box.getXSpan() * box.getYSpan() * box.getZSpan()];
        int i = 0;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int x = box.minX(); x <= box.maxX(); x++)
            for (int z = box.minZ(); z <= box.maxZ(); z++)
                for (int y = box.minY(); y <= box.maxY(); y++) out[i++] = Block.getId(level.getBlockState(p.set(x, y, z)));
        return out;
    }

    /**
     * Trees on the sculpted land round a ruin, where the skirt cuts or fills: at chunk borders (their crowns reach into the
     * next chunk) on all four sides of the core, and a bush whose leaves lie on the ground across a chunk border.
     */
    static void plantTrees(ServerLevel level, StructureStart start, int ground) {
        BoundingBox core = RuinStructure.core(start).getBoundingBox();
        int cx = (core.minX() + core.maxX()) / 2, cz = (core.minZ() + core.maxZ()) / 2;
        BlockState oak = Blocks.OAK_LOG.defaultBlockState();
        int[][] spots = {{(core.maxX() + 4) | 15, cz}, {(core.minX() - 4) & ~15, cz + 3}, {cx + 5, (core.maxZ() + 4) | 15}, {cx - 6, (core.minZ() - 4) & ~15}};
        for (int[] s : spots) SkirtTests.tree(level, s[0], s[1], sculpted(ground, s[0], s[1]) + 1, 5, oak, false, -2, 2);
        // a bush: one log at a chunk's east edge, its leaves round it on the ground (one in the next chunk)
        int bx = (core.maxX() + 9) | 15, bz = cz - 9, by = sculpted(ground, bx, bz) + 1;
        level.setBlock(new BlockPos(bx, by, bz), Blocks.JUNGLE_LOG.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {0, 0}}) {
            int x = bx + d[0], z = bz + d[1], y = d[0] == 0 && d[1] == 0 ? by + 1 : Math.max(by, sculpted(ground, x, z) + 1);
            level.setBlock(new BlockPos(x, y, z), Blocks.OAK_LEAVES.defaultBlockState().setValue(net.minecraft.world.level.block.LeavesBlock.DISTANCE, 1),
                    Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }
    }

    private static int countLogs(ServerLevel level, BoundingBox box) {
        int n = 0;
        for (BlockPos p : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ())) {
            if (level.getBlockState(p).is(net.minecraft.tags.BlockTags.LOGS)) n++;
        }
        return n;
    }

    /**
     * World generation places a ruin one chunk at a time, in whatever order the chunks come: on the same hilly land, with
     * trees across chunk borders where the skirt cuts, the ruin comes out block for block the same whether its chunks are
     * placed west to east or in reverse (skirt, trees, foundations, cover and steps included). Another seed gives another
     * layout.
     */
    static void deterministic(GameTestHelper h, Case c, int x, int z) {
        ServerLevel level = h.getLevel();
        StructureStart start = start(level, c, x, z);
        BoundingBox area = area(start);
        hold(h, area);
        BoundingBox land = start.getBoundingBox();
        int ground = ground(level, x, z);
        List<ChunkPos> order = RuinPlacer.chunks(start.getBoundingBox());
        // The hilly land and its trees test the skirt; a sky island (R-2c) floats far over that land and never touches it (it
        // would be left behind outside the area restored): the land is shaped only for a ruin that is no sky island.
        boolean shape = !c.ruin(level).skyIsland();
        restore(level, area);
        if (shape) {
            sculpt(level, land, ground);
            plantTrees(level, start, ground);
        }
        int logs = countLogs(level, area);
        RuinPlacer.place(level, start, order);
        // (a ruin without a skirt takes no trees: under a ceiling, or a sky island over no land; its pieces' own blocks are
        // all that is compared)
        if (shape && c.ruin(level).skirt().isPresent()) {
            h.assertTrue(countLogs(level, area) < logs, "the skirt took some of the trees (else they show nothing): " + logs + " logs before");
        }
        int[] first = read(level, area);
        restore(level, area);
        if (shape) {
            sculpt(level, land, ground);
            plantTrees(level, start, ground);
        }
        List<ChunkPos> reversed = new ArrayList<>(order);
        java.util.Collections.reverse(reversed);
        RuinPlacer.place(level, start(level, c, x, z), reversed); // a fresh start: the same layout, nothing carried over
        int[] second = read(level, area);
        int diff = 0;
        List<String> where = new ArrayList<>();
        int ys = area.getYSpan(), zs = area.getZSpan();
        for (int i = 0; i < first.length; i++) {
            if (first[i] == second[i]) continue;
            diff++;
            if (where.size() < 6) {
                int yy = area.minY() + i % ys, zz = area.minZ() + (i / ys) % zs, xx = area.minX() + i / (ys * zs);
                where.add(xx + " " + yy + " " + zz + " " + Block.stateById(first[i]) + " / " + Block.stateById(second[i]));
            }
        }
        CoreTests.eq(h, 0, diff, "blocks that differ between the two chunk orders " + where);
        String layout = layout(start);
        boolean other = false;
        for (long s = 1; s <= 4 && !other; s++) other = !layout(start(level, c, x, z, level.getSeed() + s)).equals(layout);
        h.assertTrue(other, "another seed gives another layout");
        restore(level, area);
    }

    private static String layout(StructureStart start) {
        StringBuilder sb = new StringBuilder();
        for (StructurePiece p : start.getPieces()) {
            sb.append(RuinAudit.name(p)).append(p.getBoundingBox()).append(';');
            if (p instanceof PoolElementStructurePiece pe) sb.append(pe.getRotation()).append(';');
        }
        return sb.toString();
    }

    /**
     * The core's rotation is what {@link RuinStructure#predictedRotation} says (the jigsaw's first draw) and its altar
     * lands exactly on the site's middle at the floor's height plus the altar's: worldgen and the port pass rely on it.
     * Read from the core's template, over several seeds.
     */
    static void altarWherePredicted(GameTestHelper h, Case c, int x, int z) {
        ServerLevel level = h.getLevel();
        int ground = floorY(level, c, x, z);
        for (long seed : new long[]{level.getSeed(), 1, 2, 3, 77, 1448277976L}) {
            StructureStart start = start(level, c, x, z, seed);
            PoolElementStructurePiece core = RuinStructure.core(start);
            CoreTests.eq(h, RuinStructure.predictedRotation(seed, new ChunkPos(x >> 4, z >> 4)), core.getRotation(), "the core's rotation (seed " + seed + ")");
            BlockPos altar = null;
            var template = level.getStructureManager().get(ResourceLocation.parse(RuinAudit.name(core))).orElseThrow();
            for (var info : template.palettes.get(0).blocks()) {
                if (c.main().altar().test(info.state())) {
                    altar = StructureTemplate.transform(info.pos(), Mirror.NONE, core.getRotation(), BlockPos.ZERO).offset(core.getPosition());
                }
            }
            h.assertTrue(altar != null, "the core has an altar");
            CoreTests.eq(h, new BlockPos(x, ground + c.main().altarAbove(), z), altar, "where the altar lands (seed " + seed + ", " + core.getRotation() + ")");
        }
    }

    /** What a piece's template holds: lore tablet inscriptions and chest loot tables (cached per template). */
    private static final Map<String, List<String>> CONTENTS = new HashMap<>();

    private static List<String> contents(ServerLevel level, StructurePiece p) {
        if (!(p instanceof PoolElementStructurePiece)) return List.of();
        return CONTENTS.computeIfAbsent(RuinAudit.name(p), n -> {
            List<String> out = new ArrayList<>();
            level.getStructureManager().get(ResourceLocation.tryParse(n)).ifPresent(t -> {
                for (var info : t.palettes.get(0).blocks()) {
                    if (info.nbt() == null) continue;
                    if (info.nbt().contains("Lore")) out.add("tablet:" + info.nbt().getString("Lore"));
                    if (info.nbt().contains("LootTable")) out.add("chest:" + info.nbt().getString("LootTable"));
                }
            });
            return out;
        });
    }

    /**
     * Many starts, assembled only (no blocks placed), over many seeds: every one has its vault (rigid pieces under the
     * surface), the tablet naming the summoning item and at least two vault chests.
     */
    static void manyStarts(GameTestHelper h, Case c, int x, int z, int seeds) {
        ServerLevel level = h.getLevel();
        List<String> missing = new ArrayList<>();
        // At a real ruin's height: the superflat test world's ground lies three blocks over the world's bottom, where a
        // vault 17 blocks down has no room (the jigsaw keeps to the build height). The layout comes from a generator whose
        // ground is at 70 everywhere.
        var fixed = new FixedHeight(level.getChunkSource().getGenerator().getBiomeSource(), 70);
        for (long s = 0; s < seeds; s++) {
            var chunk = new ChunkPos(x >> 4, z >> 4);
            var ctx = new Structure.GenerationContext(level.registryAccess(), fixed, fixed.getBiomeSource(), level.getChunkSource().randomState(),
                    level.getStructureManager(), 9000 + s * 7919, chunk, level, b -> true);
            StructureStart start = c.ruin(level).startWith(ctx, c.holder(level), x, z, 69);
            if (!start.isValid()) {
                missing.add(s + ": no start");
                continue;
            }
            long vaultPieces = start.getPieces().stream().filter(p -> p instanceof PoolElementStructurePiece && !RuinStructure.surfacePiece(p, p == start.getPieces().get(0))
                    && ((PoolElementStructurePiece) p).getElement().getProjection() == net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool.Projection.RIGID).count();
            List<String> all = new ArrayList<>();
            for (StructurePiece p : start.getPieces()) all.addAll(contents(level, p));
            long chests = all.stream().filter(e -> e.equals("chest:" + c.loot().location())).count();
            if (vaultPieces < 3 || !all.contains("tablet:" + c.sigil()) || chests < 2) {
                missing.add(s + ": " + vaultPieces + " vault pieces, sigil " + all.contains("tablet:" + c.sigil()) + ", " + chests + " chests"
                        + (missing.isEmpty() ? " " + start.getPieces().stream().map(p -> RuinAudit.name(p).replaceAll(".*/", "") + p.getBoundingBox()).toList() : ""));
            }
        }
        CoreTests.eq(h, List.of(), missing, "starts without their vault, sigil tablet or chests (of " + seeds + ")");
    }

    /** A generator for assembling only: the ground (the first free block) at one height everywhere, nothing generated. */
    static final class FixedHeight extends net.minecraft.world.level.chunk.ChunkGenerator {
        private final int height;

        FixedHeight(net.minecraft.world.level.biome.BiomeSource biomes, int height) {
            super(biomes);
            this.height = height;
        }

        @Override
        protected com.mojang.serialization.MapCodec<? extends net.minecraft.world.level.chunk.ChunkGenerator> codec() {
            throw new UnsupportedOperationException("assembly only");
        }

        @Override
        public void applyCarvers(net.minecraft.server.level.WorldGenRegion level, long seed, net.minecraft.world.level.levelgen.RandomState random,
                                 net.minecraft.world.level.biome.BiomeManager biomes, net.minecraft.world.level.StructureManager structures,
                                 net.minecraft.world.level.chunk.ChunkAccess chunk, net.minecraft.world.level.levelgen.GenerationStep.Carving step) {}

        @Override
        public void buildSurface(net.minecraft.server.level.WorldGenRegion level, net.minecraft.world.level.StructureManager structures,
                                 net.minecraft.world.level.levelgen.RandomState random, net.minecraft.world.level.chunk.ChunkAccess chunk) {}

        @Override
        public void spawnOriginalMobs(net.minecraft.server.level.WorldGenRegion level) {}

        @Override
        public int getGenDepth() {
            return 384;
        }

        @Override
        public java.util.concurrent.CompletableFuture<net.minecraft.world.level.chunk.ChunkAccess> fillFromNoise(net.minecraft.world.level.levelgen.blending.Blender blender,
                net.minecraft.world.level.levelgen.RandomState random, net.minecraft.world.level.StructureManager structures, net.minecraft.world.level.chunk.ChunkAccess chunk) {
            return java.util.concurrent.CompletableFuture.completedFuture(chunk);
        }

        @Override
        public int getSeaLevel() {
            return 63;
        }

        @Override
        public int getMinY() {
            return -64;
        }

        @Override
        public int getBaseHeight(int x, int z, Heightmap.Types type, net.minecraft.world.level.LevelHeightAccessor level, net.minecraft.world.level.levelgen.RandomState random) {
            return height;
        }

        @Override
        public net.minecraft.world.level.NoiseColumn getBaseColumn(int x, int z, net.minecraft.world.level.LevelHeightAccessor level, net.minecraft.world.level.levelgen.RandomState random) {
            BlockState[] states = new BlockState[level.getHeight()];
            for (int i = 0; i < states.length; i++) states[i] = level.getMinBuildHeight() + i < height ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState();
            return new net.minecraft.world.level.NoiseColumn(level.getMinBuildHeight(), states);
        }

        @Override
        public void addDebugScreenInfo(List<String> info, net.minecraft.world.level.levelgen.RandomState random, BlockPos pos) {}
    }

    /**
     * The boss's arena edits on the real ruin core: the boss at its altar ({@code spawn}: no intro, home at the altar),
     * {@code fight} drives its arena edits (stage changes, forced attacks) against a target; by {@code settle} ticks the
     * edits must have happened (none refused for want of room), and once the boss is gone every block of the arena is as
     * it was before the fight.
     */
    static void arenaRoundTrip(GameTestHelper h, Case c, int x, int z, BiFunction<ServerLevel, BlockPos, CelestialBoss> spawn,
                               ArenaFight fight, int settle, int minEdits) {
        arenaRoundTrip(h, c, c.main(), x, z, spawn, fight, settle, minEdits);
    }

    /** {@link #arenaRoundTrip(GameTestHelper, Case, int, int, BiFunction, ArenaFight, int, int)} on one of the ruin's arenas (a throne hall). */
    static void arenaRoundTrip(GameTestHelper h, Case c, RuinArena arenaOf, int x, int z, BiFunction<ServerLevel, BlockPos, CelestialBoss> spawn,
                               ArenaFight fight, int settle, int minEdits) {
        arenaRoundTrip(h, c, arenaOf, x, z, (level, start) -> {}, spawn, fight, settle, minEdits);
    }

    /**
     * {@link #arenaRoundTrip(GameTestHelper, Case, RuinArena, int, int, BiFunction, ArenaFight, int, int)} with the placed
     * ruin first brought into the state the fight finds it in ({@code prepare}: the capital's barrier cleared by its pylon).
     */
    static void arenaRoundTrip(GameTestHelper h, Case c, RuinArena arenaOf, int x, int z, java.util.function.BiConsumer<ServerLevel, StructureStart> prepare,
                               BiFunction<ServerLevel, BlockPos, CelestialBoss> spawn, ArenaFight fight, int settle, int minEdits) {
        ServerLevel level = h.getLevel();
        StructureStart start = start(level, c, x, z);
        BoundingBox area = area(start);
        hold(h, area);
        restore(level, area);
        RuinPlacer.place(level, start);
        keepLoaded(level, area);
        prepare.accept(level, start);
        BlockPos altar = arenaOf.findAltar(level, start);
        h.assertTrue(altar != null, "the altar of the " + arenaOf.name() + " arena stands in its piece");
        int floor = arenaOf.floor(altar);
        // From 3 under the floor (a sky island: 20, R-2c: the Nebula Leviathan's rim break takes island columns up to 16 deep)
        // to 16 over it.
        int under = c.ruin(level).skyIsland() ? 20 : 3;
        BoundingBox arena = new BoundingBox(altar.getX() - 33, floor - under, altar.getZ() - 33, altar.getX() + 33, floor + 16, altar.getZ() + 33);
        int[] before = read(level, arena);
        CelestialBoss boss = spawn.apply(level, altar);
        var target = net.minecraft.world.entity.EntityType.PIG.create(level);
        target.moveTo(altar.getX() + 0.5, floor + 1, altar.getZ() - 8.5);
        target.setNoAi(true);
        target.setInvulnerable(true);
        level.addFreshEntity(target);
        fight.drive(h, boss, target);
        h.runAfterDelay(settle, () -> {
            int edits = boss.arena().count();
            h.assertTrue(edits >= minEdits, "the boss changed its arena on the ruin: " + edits + " edits (stage " + (boss.phase() + 1)
                    + ", allowed " + boss.arena().allowed() + ", home " + boss.home().toShortString() + ", at " + boss.blockPosition().toShortString() + ")");
            boss.discard(); // a boss that goes restores its edits right away
            target.discard();
            // every edit it recorded is restored, also one outside the box compared below (an edit is kept until restored)
            CoreTests.eq(h, 0, boss.arena().count(), "edits of the boss not restored once it is gone");
            int[] after = read(level, arena);
            int diff = 0;
            for (int i = 0; i < before.length; i++) if (before[i] != after[i]) diff++;
            CoreTests.eq(h, 0, diff, "blocks that differ from before the fight once the boss is gone");
            restore(level, area);
            h.succeed();
        });
    }

    /** Drives a boss's arena edits in a test (schedules them with the helper). */
    @FunctionalInterface
    interface ArenaFight {
        void drive(GameTestHelper h, CelestialBoss boss, LivingEntity target);
    }

    // ------------------------------------------------------------------ walking

    /**
     * Breadth-first walk (a player's moves: step up 1, drop up to 3, 1.8 high) from {@code from} (feet) to a spot next
     * to the altar on the dais. Returns null when it gets there, else why not.
     */
    static String walkTo(ServerLevel level, BlockPos from, BlockPos altar, BoundingBox area) {
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        Set<BlockPos> seen = new HashSet<>();
        if (!stand(level, from)) return "cannot stand at the start " + from.toShortString();
        queue.add(from);
        seen.add(from);
        while (!queue.isEmpty()) {
            BlockPos p = queue.poll();
            if (Math.abs(p.getX() - altar.getX()) <= 1 && Math.abs(p.getZ() - altar.getZ()) <= 1 && p.getY() == altar.getY() && !p.equals(altar)) {
                return null;
            }
            for (Direction d : Direction.Plane.HORIZONTAL) {
                for (int dy = 1; dy >= -3; dy--) {
                    BlockPos n = p.relative(d).above(dy);
                    if (!area.isInside(n) || seen.contains(n)) continue;
                    if (dy == 1 && !passable(level, p.above(2))) continue;
                    if (stand(level, n)) {
                        seen.add(n);
                        queue.add(n);
                        break;
                    }
                    if (!passable(level, n) || !passable(level, n.above())) break; // a wall: no dropping through it
                }
            }
        }
        return "no way found (" + seen.size() + " spots reached)";
    }

    private static boolean passable(ServerLevel level, BlockPos p) {
        var shape = level.getBlockState(p).getCollisionShape(level, p);
        return shape.isEmpty() || shape.max(Direction.Axis.Y) <= 0.5;
    }

    private static boolean stand(ServerLevel level, BlockPos feet) {
        if (!passable(level, feet) || !level.getBlockState(feet.above()).getCollisionShape(level, feet.above()).isEmpty()) return false;
        var here = level.getBlockState(feet).getCollisionShape(level, feet);
        if (!here.isEmpty()) return true; // on a slab, a stair or snow
        var below = level.getBlockState(feet.below()).getCollisionShape(level, feet.below());
        return !below.isEmpty() && below.max(Direction.Axis.Y) >= 0.99;
    }
}

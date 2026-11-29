package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.BossMinion;
import com.celestialascent.guide.GuideBook;
import com.celestialascent.guide.GuideChapters;
import com.celestialascent.guide.LoreEntries;
import com.celestialascent.ruins.Lore;
import com.celestialascent.ruins.LoreTabletBlock;
import com.celestialascent.ruins.LoreTabletBlockEntity;
import com.celestialascent.ruins.RuinLoot;
import com.celestialascent.ruins.RuinPlacer;
import com.celestialascent.ruins.RuinStructure;
import com.celestialascent.ruins.Ruins;
import com.celestialascent.ruins.SiteRules;
import com.celestialascent.ruins.SiteSearch;
import com.celestialascent.titans.Element;
import com.celestialascent.titans.FrostShardling;
import com.celestialascent.titans.Titans;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.pools.SinglePoolElement;
import net.minecraft.world.level.levelgen.structure.templatesystem.LiquidSettings;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Ruins 2.0 (the frost shrine pilot): the site check, the whole ruin generating, its fight ring and altar, its vault,
 * the processors' determinism, lore tablets and their codex chapter, vault loot and guardians.
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class RuinTests {
    private RuinTests() {}

    static final String BATCH = "ruins";
    /** Far from the test grid: each test that builds a ruin uses its own spot. */
    static final int RUIN_X = 12000, VAULT_X = 12400, PROC_X = 12800, Z = 12000;

    // ------------------------------------------------------------------ site check

    /** A made-up terrain: ground height by position, water up to a level, every biome fitting unless told. */
    private static SiteSearch.Terrain terrain(java.util.function.IntBinaryOperator ground, int waterLevel, boolean biome) {
        return new SiteSearch.Terrain() {
            @Override
            public int ground(int x, int z) {
                return ground.applyAsInt(x, z);
            }

            @Override
            public int surface(int x, int z) {
                return Math.max(ground.applyAsInt(x, z), waterLevel);
            }

            @Override
            public boolean biome(int x, int y, int z) {
                return biome;
            }
        };
    }

    @GameTest(template = CoreTests.FLOOR)
    public static void siteCheckRules(GameTestHelper h) {
        SiteRules r = SiteRules.DEFAULT;
        var flat = SiteSearch.find(terrain((x, z) -> 70, -64, true), r, 0, 0, null);
        h.assertTrue(flat.isPresent(), "flat dry land is a site");
        CoreTests.eq(h, 70, flat.get().y(), "the floor goes at the ground");
        CoreTests.eq(h, 0, flat.get().x(), "flat land: the chunk's middle itself");
        h.assertTrue(SiteSearch.find(terrain((x, z) -> 70 + x / 2, -64, true), r, 0, 0, null).isEmpty(),
                "a hillside (1 in 2 everywhere) is refused");
        // Flat under the core but a mountain wall rising 30 blocks just outside: a mountain face.
        h.assertTrue(SiteSearch.find(terrain((x, z) -> Math.hypot(x, z) > 30 ? 100 : 70, -64, true),
                new SiteRules(0, 12, 24, 6, 5, 40, 14, 12, SiteRules.Water.DRY, SiteRules.Level.GROUND, 0.7f, -64, 320, Optional.empty()),
                0, 0, null).isEmpty(), "a disc cut into a mountain face is refused");
        // A plateau whose edge drops 40 blocks right past the core: a cliff.
        h.assertTrue(SiteSearch.find(terrain((x, z) -> x > 28 ? 30 : 70, -64, true),
                new SiteRules(0, 12, 24, 6, 5, 40, 14, 12, SiteRules.Water.DRY, SiteRules.Level.GROUND, 0.7f, -64, 320, Optional.empty()),
                0, 0, null).isEmpty(), "a site on a cliff edge is refused");
        // A slope at the chunk's middle, a flat bench 24 blocks east: the bench is found.
        var bench = SiteSearch.find(terrain((x, z) -> x >= -6 ? 80 : 80 + (-6 - x), -64, true),
                new SiteRules(24, 12, 18, 6, 4, 0, 14, 12, SiteRules.Water.DRY, SiteRules.Level.GROUND, 0.7f, -64, 320, Optional.empty()),
                0, 0, null);
        h.assertTrue(bench.isPresent() && bench.get().x() > 0, "the flatter spot nearby is taken: " + bench);
        h.assertTrue(SiteSearch.find(terrain((x, z) -> 55, 62, true), r, 0, 0, null).isEmpty(), "a lake is refused for a dry ruin");
        h.assertTrue(SiteSearch.find(terrain((x, z) -> 55, 62, true),
                new SiteRules(0, 12, 24, 6, 5, 0, 14, 12, SiteRules.Water.SUBMERGED, SiteRules.Level.GROUND, 0.7f, -64, 320, Optional.empty()),
                0, 0, null).isPresent(), "a submerged ruin takes the lake");
        h.assertTrue(SiteSearch.find(terrain((x, z) -> 70, -64, false), r, 0, 0, null).isEmpty(), "the wrong biome is refused");
        h.assertTrue(SiteSearch.find(terrain((x, z) -> 70, -64, true),
                new SiteRules(0, 12, 24, 6, 5, 0, 14, 12, SiteRules.Water.DRY, SiteRules.Level.GROUND, 0.7f, 100, 320, Optional.empty()),
                0, 0, null).isEmpty(), "a highland ruin is refused in the lowlands");
        var lava = SiteSearch.find(terrain((x, z) -> 200, -64, true),
                new SiteRules(0, 12, 24, 6, 5, 0, 14, 12, SiteRules.Water.ANY, SiteRules.Level.GROUND, 0.7f, -64, 320, Optional.of(31)), 0, 0, null);
        h.assertTrue(lava.isPresent() && lava.get().y() == 31, "a fixed height ignores the terrain (lava sea)");
        h.succeed();
    }

    // ------------------------------------------------------------------ the whole ruin

    private static RuinStructure frost(GameTestHelper h) {
        var holder = RuinPlacer.structure(h.getLevel(), "frost_shrine").orElse(null);
        h.assertTrue(holder != null && holder.value() instanceof RuinStructure, "frost_shrine is a ruin structure");
        return (RuinStructure) holder.value();
    }

    private static String template(StructurePiece p) {
        if (p instanceof PoolElementStructurePiece pe && pe.getElement() instanceof SinglePoolElement se) {
            return se.toString();
        }
        return p.getClass().getSimpleName();
    }

    /** The altar of the frost shrine in a box, or null. */
    private static BlockPos findAltar(ServerLevel level, BoundingBox box) {
        BlockState altar = Titans.ALTARS.get(Element.FROST).get().defaultBlockState();
        for (BlockPos p : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ())) {
            if (level.getBlockState(p).is(altar.getBlock())) return p.immutable();
        }
        return null;
    }

    /**
     * The frost shrine generates in full on flat land (no exception), with its core, paths, buildings and vault hall;
     * then on the core: the fight ring (15.5 to 24.5 blocks from the altar) holds nothing over 1 block high, and the
     * altar can be walked to from the ring's edge.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = BATCH)
    public static void frostRuinGeneratesWithClearRingAndReachableAltar(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        RuinStructure ruin = frost(h);
        var holder = RuinPlacer.structure(level, "frost_shrine").get();
        int ground = level.getChunkSource().getGenerator().getFirstOccupiedHeight(RUIN_X, Z,
                net.minecraft.world.level.levelgen.Heightmap.Types.OCEAN_FLOOR_WG, level, level.getChunkSource().randomState());
        StructureStart start = ruin.startAt(level, holder, RUIN_X, Z, ground);
        h.assertTrue(start.isValid(), "the ruin assembles");
        List<StructurePiece> pieces = start.getPieces();
        List<String> names = pieces.stream().map(RuinTests::template).toList();
        h.assertTrue(names.get(0).contains("ruins/frost/core_"), "the core comes first: " + names.get(0));
        h.assertTrue(names.stream().filter(n -> n.contains("_path_") || n.contains("approach_a") || n.contains("approach_b")).count() >= 4,
                "four paths leave the gates: " + names);
        h.assertTrue(names.stream().anyMatch(n -> n.contains("vault_hall_")), "the vault hall stands at the end of a wing: " + names);
        h.assertTrue(names.stream().filter(n -> n.contains("watch_post") || n.contains("shrine_house")).count() == 2, "two outlying buildings: " + names);
        h.assertTrue(names.stream().anyMatch(n -> n.contains("approach_gate")), "the approach ends in an arrival gate: " + names);
        BoundingBox box = RuinPlacer.place(level, start);
        BoundingBox core = pieces.get(0).getBoundingBox();
        BlockPos altar = findAltar(level, core);
        h.assertTrue(altar != null, "the altar stands in the core");
        int floor = altar.getY() - 3;
        CoreTests.eq(h, ground, floor, "the fight floor lies at the site's ground height");
        CoreTests.eq(h, (core.minX() + core.maxX()) / 2, altar.getX(), "the altar in the core's middle (x)");
        // Fight ring: nothing taller than 1 block (snow layers on rubble are fine: they are replaceable).
        List<String> blocked = new ArrayList<>();
        for (int dx = -25; dx <= 25; dx++) {
            for (int dz = -25; dz <= 25; dz++) {
                double d = Math.hypot(dx, dz);
                if (d <= 15.5 || d > 24.5) continue;
                for (int y = floor + 2; y <= floor + 14; y++) {
                    BlockPos p = altar.offset(dx, y - altar.getY(), dz);
                    BlockState s = level.getBlockState(p);
                    if (!s.isAir() && !s.canBeReplaced()) blocked.add(p.toShortString() + " " + s.getBlock());
                }
            }
        }
        h.assertTrue(blocked.isEmpty(), "the fight ring is clear above 1 block: " + blocked.stream().limit(5).toList());
        // The fight floor itself: flat (one height) and open overhead to the old headroom, but for the pillars and dais.
        int open = 0;
        for (int dx = -14; dx <= 14; dx++) {
            for (int dz = -14; dz <= 14; dz++) {
                if (Math.hypot(dx, dz) > 11 || Math.abs(dx) <= 3 && Math.abs(dz) <= 3) continue;
                BlockPos p = altar.offset(dx, -3, dz);
                if (level.getBlockState(p).isAir()) h.fail("a hole in the fight floor at " + p.toShortString());
                if (level.getBlockState(p.above(6)).isAir() && level.getBlockState(p.above(14)).isAir()) open++;
            }
        }
        h.assertTrue(open > 300, "the fight floor has its headroom: " + open);
        CoreTests.eq(h, null, walkTo(level, altar.offset(23, -2, 0), altar, core), "walking from the ring's edge to the altar");
        // Every gate's path starts at the core's edge.
        h.assertTrue(level.getBlockState(new BlockPos(altar.getX(), floor, core.minZ())).is(Blocks.STONE_BRICKS)
                || level.getBlockState(new BlockPos(altar.getX(), floor, core.minZ())).is(Blocks.CRACKED_STONE_BRICKS), "the north gate is paved");
        // Its mobs (guardians in the vault, if it fits here) go again so they do not wander the test world.
        for (Entity e : level.getEntitiesOfClass(Entity.class, AABB.of(box).inflate(4), e -> !(e instanceof ServerPlayer))) e.discard();
        h.succeed();
    }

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

    /**
     * The vault, built from the vault hall pool in the air (its pieces are rigid, so terrain does not matter): the stair
     * down, the antechamber and at least one chamber more; chests rolling the frost vault table, lore tablets (the
     * summoning one among them), guardians that belong to no boss.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = BATCH)
    public static void frostVaultHasChambersChestsTabletsAndGuardians(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        var owner = RuinPlacer.structure(level, "frost_shrine").get();
        var pool = RuinPlacer.pool(level, "ruins/frost/vault_hall").orElse(null);
        h.assertTrue(pool != null, "the vault hall pool exists");
        StructureStart start = RuinPlacer.assemble(level, owner, pool, new BlockPos(VAULT_X, 40, Z), 8, 80);
        h.assertTrue(start.isValid(), "the vault assembles");
        List<String> names = start.getPieces().stream().map(RuinTests::template).toList();
        h.assertTrue(names.stream().anyMatch(n -> n.contains("vault_stairs")), "a stair goes down: " + names);
        h.assertTrue(names.stream().anyMatch(n -> n.contains("vault_ante_")), "the antechamber: " + names);
        long chambers = names.stream().filter(n -> n.contains("vault_ante_") || n.contains("vault_treasury") || n.contains("vault_crypt")
                || n.contains("vault_choir")).count();
        h.assertTrue(chambers >= 2 && chambers <= 4, "2 to 4 chambers: " + names);
        BlockPos hallFloor = new BlockPos(0, start.getPieces().get(0).getBoundingBox().minY(), 0);
        BoundingBox whole = start.getBoundingBox();
        forceChunks(level, whole, true); // far from the test grid: kept loaded so the guardians tick
        BoundingBox box = RuinPlacer.place(level, start);
        int vaultTop = start.getPieces().stream().filter(p -> template(p).contains("vault_ante_")).findFirst().get().getBoundingBox().maxY();
        h.assertTrue(vaultTop <= hallFloor.getY() - 6, "the vault lies well below the hall's floor (" + vaultTop + " vs " + hallFloor.getY() + ")");
        int chests = 0;
        Set<String> tablets = new HashSet<>();
        for (BlockPos p : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ())) {
            BlockState s = level.getBlockState(p);
            if (s.getBlock() instanceof ChestBlock && level.getBlockEntity(p) instanceof ChestBlockEntity chest) {
                CoreTests.eq(h, RuinLoot.key("frost"), chest.getLootTable(), "a vault chest's loot table");
                chests++;
            }
            if (s.is(Ruins.LORE_TABLET.get()) && level.getBlockEntity(p) instanceof LoreTabletBlockEntity t) tablets.add(t.lore());
        }
        h.assertTrue(chests >= 2, "chests in the vault: " + chests);
        h.assertTrue(tablets.contains("frost_shrine/sigil"), "the tablet naming the summoning item: " + tablets);
        h.assertTrue(tablets.size() >= 2 && tablets.stream().allMatch(id -> LoreEntries.get(id) != null), "known inscriptions: " + tablets);
        // The vault's mobs show once their (forced) chunks have their entities loaded: look a moment later.
        h.runAfterDelay(20, () -> {
            List<Mob> guardians = level.getEntitiesOfClass(Mob.class, AABB.of(box), m -> m.isPersistenceRequired() && m.isAlive());
            h.assertTrue(guardians.size() >= 2, "guardians keep watch: " + guardians.size());
            for (Mob m : guardians) {
                if (m instanceof BossMinion bm) h.assertTrue(bm.isGuardian() && bm.bossId() == null, "a guardian minion belongs to no boss");
            }
            h.runAfterDelay(45, () -> {
                for (Mob m : guardians) h.assertTrue(!m.isRemoved(), "a guardian stays (no boss to leave with): " + m);
                for (Entity e : level.getEntitiesOfClass(Entity.class, AABB.of(box).inflate(4), e -> !(e instanceof ServerPlayer))) e.discard();
                forceChunks(level, whole, false);
                h.succeed();
            });
        });
    }

    static void forceChunks(ServerLevel level, BoundingBox box, boolean on) {
        for (int cx = box.minX() >> 4; cx <= box.maxX() >> 4; cx++)
            for (int cz = box.minZ() >> 4; cz <= box.maxZ() >> 4; cz++) level.setChunkForced(cx, cz, on);
    }

    // ------------------------------------------------------------------ processors

    /** A ruin piece placed twice at the same spot comes out block for block the same (rot, cover, foundation by position). */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 100, batch = BATCH)
    public static void ruinProcessorsAreDeterministic(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        var pool = RuinPlacer.pool(level, "ruins/frost/vault_hall").get().value();
        var element = (SinglePoolElement) pool.getShuffledTemplates(net.minecraft.util.RandomSource.create(1)).stream()
                .filter(e -> e.toString().contains("vault_hall_a")).findFirst().orElseThrow();
        int ground = level.getChunkSource().getGenerator().getFirstOccupiedHeight(PROC_X, Z,
                net.minecraft.world.level.levelgen.Heightmap.Types.OCEAN_FLOOR_WG, level, level.getChunkSource().randomState());
        BlockPos at = new BlockPos(PROC_X, ground + 4, Z); // raised: the foundation builds down 3 blocks
        BoundingBox area = new BoundingBox(at.getX() - 2, ground + 1, at.getZ() - 2, at.getX() + 16, at.getY() + 12, at.getZ() + 16);
        for (int cx = area.minX() >> 4; cx <= area.maxX() >> 4; cx++) for (int cz = area.minZ() >> 4; cz <= area.maxZ() >> 4; cz++) level.getChunk(cx, cz);
        Map<BlockPos, BlockState> first = placeAndRead(level, element, at, area);
        Map<BlockPos, BlockState> second = placeAndRead(level, element, at, area);
        int diff = 0;
        for (var e : first.entrySet()) if (!e.getValue().equals(second.get(e.getKey()))) diff++;
        CoreTests.eq(h, 0, diff, "blocks that differ between two placements");
        long foundation = first.entrySet().stream().filter(e -> e.getKey().getY() < at.getY() && !e.getValue().isAir()).count();
        h.assertTrue(foundation > 60, "the foundation filled under the raised hall: " + foundation);
        long snow = first.values().stream().filter(s -> s.is(Blocks.SNOW)).count();
        h.assertTrue(snow > 5, "the cover laid snow: " + snow);
        for (BlockPos p : BlockPos.betweenClosed(area.minX(), area.minY(), area.minZ(), area.maxX(), area.maxY(), area.maxZ())) {
            level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
        }
        h.succeed();
    }

    /**
     * Over a drop of 9 (more than the ruin list's solid depth of 5) the foundation builds stilts, not a wall: full columns
     * on the 4-block grid and at the corners, arches along the grid lines (deep next to a stilt, one block mid-span),
     * only the top layer in between.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 100, batch = BATCH)
    public static void foundationBuildsStiltsOverBigDrops(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        var pool = RuinPlacer.pool(level, "ruins/frost/vault_hall").get().value();
        var element = (SinglePoolElement) pool.getShuffledTemplates(net.minecraft.util.RandomSource.create(1)).stream()
                .filter(e -> e.toString().contains("vault_hall_a")).findFirst().orElseThrow();
        int x0 = PROC_X + 64;
        int ground = level.getChunkSource().getGenerator().getFirstOccupiedHeight(x0, Z,
                net.minecraft.world.level.levelgen.Heightmap.Types.OCEAN_FLOOR_WG, level, level.getChunkSource().randomState());
        BlockPos at = new BlockPos(x0, ground + 10, Z);
        BoundingBox area = new BoundingBox(at.getX() - 2, ground + 1, at.getZ() - 2, at.getX() + 16, at.getY() + 12, at.getZ() + 16);
        for (int cx = area.minX() >> 4; cx <= area.maxX() >> 4; cx++) for (int cz = area.minZ() >> 4; cz <= area.maxZ() >> 4; cz++) level.getChunk(cx, cz);
        placeAndRead(level, element, at, area);
        java.util.function.BiFunction<Integer, Integer, Integer> filled = (dx, dz) -> {
            int n = 0;
            for (int y = at.getY() - 1; y > ground; y--) if (!level.getBlockState(at.offset(dx, y - at.getY(), dz)).isAir()) n++;
            return n;
        };
        int drop = at.getY() - 1 - ground;
        int stilts = 0;
        for (int dx = 0; dx <= 12; dx += 4) for (int dz = 0; dz <= 12; dz += 4) if (filled.apply(dx, dz) == drop) stilts++;
        CoreTests.eq(h, 16, stilts, "stilts on the 4-block grid reaching the ground");
        CoreTests.eq(h, 1, filled.apply(2, 0), "mid-span of an edge arch: only the top layer");
        h.assertTrue(filled.apply(1, 0) >= 2 && filled.apply(1, 0) < drop, "next to a stilt the arch is deeper: " + filled.apply(1, 0));
        CoreTests.eq(h, 1, filled.apply(2, 2), "between the grid lines: only the top layer");
        for (BlockPos p : BlockPos.betweenClosed(area.minX(), area.minY(), area.minZ(), area.maxX(), area.maxY(), area.maxZ())) {
            level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
        }
        h.succeed();
    }

    private static Map<BlockPos, BlockState> placeAndRead(ServerLevel level, SinglePoolElement element, BlockPos at, BoundingBox area) {
        for (BlockPos p : BlockPos.betweenClosed(area.minX(), area.minY(), area.minZ(), area.maxX(), area.maxY(), area.maxZ())) {
            level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
        }
        BoundingBox chunkBox = new BoundingBox(area.minX() - 16, level.getMinBuildHeight(), area.minZ() - 16, area.maxX() + 16,
                level.getMaxBuildHeight() - 1, area.maxZ() + 16);
        element.place(level.getStructureManager(), level, level.structureManager(), level.getChunkSource().getGenerator(), at, at,
                Rotation.NONE, chunkBox, net.minecraft.util.RandomSource.create(7), LiquidSettings.APPLY_WATERLOGGING, false);
        Map<BlockPos, BlockState> out = new HashMap<>();
        for (BlockPos p : BlockPos.betweenClosed(area.minX(), area.minY(), area.minZ(), area.maxX(), area.maxY(), area.maxZ())) {
            out.put(p.immutable(), level.getBlockState(p));
        }
        return out;
    }

    // ------------------------------------------------------------------ lore

    /**
     * Reading a tablet records its inscription for that player only (once: the second read is not new), opens nothing
     * for a mock player, and a worn tablet (unknown id) records nothing. The codex chapter then shows the read one in
     * full and the others as hints; the tablet's item keeps its inscription.
     */
    @GameTest(template = CoreTests.FLOOR)
    public static void loreTabletsUnlockCodexPages(GameTestHelper h) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        ServerPlayer other = h.makeMockServerPlayerInLevel();
        BlockPos at = new BlockPos(1, 2, 1);
        h.setBlock(at, Ruins.LORE_TABLET.get());
        BlockPos abs = h.absolutePos(at);
        LoreTabletBlockEntity be = (LoreTabletBlockEntity) h.getLevel().getBlockEntity(abs);
        be.setLore("frost_shrine/sigil");
        h.assertTrue(LoreTabletBlock.read(p, be.lore(), abs), "the first read is new");
        h.assertFalse(LoreTabletBlock.read(p, be.lore(), abs), "the second read is not");
        h.assertTrue(Lore.has(p, "frost_shrine/sigil"), "recorded for the reader");
        h.assertFalse(Lore.has(other, "frost_shrine/sigil"), "not for anyone else");
        h.assertFalse(LoreTabletBlock.read(p, "no_such/inscription", abs), "a worn tablet records nothing");
        CoreTests.eq(h, Set.of("frost_shrine/sigil"), Set.copyOf(Lore.read(p)), "what the player has read");
        // The codex: read in full, the rest as hints, each with its anchor (the tablet opens the codex there).
        LoreEntries.Entry sigil = LoreEntries.get("frost_shrine/sigil");
        List<GuideBook.Element> page = LoreEntries.expand(GuideChapters.byId(GuideChapters.LORE), Lore.read(p));
        h.assertTrue(page.contains(new GuideBook.Heading(sigil.titleKey())), "the read inscription's title");
        h.assertTrue(page.stream().anyMatch(e -> e instanceof GuideBook.Text t && t.key().equals(sigil.textKey())), "its text");
        long hints = page.stream().filter(e -> e instanceof GuideBook.Text t && t.tip() && t.key().endsWith(".hint")).count();
        CoreTests.eq(h, (long) LoreEntries.entries().size() - 1, hints, "hints for the unread ones");
        for (String id : LoreEntries.entries().keySet()) h.assertTrue(page.contains(new GuideBook.Anchor(id)), "an anchor for " + id);
        h.assertTrue(LoreEntries.entries().values().stream().anyMatch(e -> e.args().stream().anyMatch(a ->
                a instanceof GuideBook.ItemArg ia && ia.item().get().asItem() == Titans.SIGILS.get(Element.FROST).get())), "one names the Frost Sigil");
        // The item keeps the inscription (the block entity's implicit component).
        ItemStack stack = new ItemStack(Ruins.LORE_TABLET.get());
        stack.applyComponents(be.collectComponents());
        CoreTests.eq(h, "frost_shrine/sigil", stack.get(Ruins.LORE.get()), "the tablet item's inscription");
        h.getLevel().getServer().getPlayerList().remove(p);
        h.getLevel().getServer().getPlayerList().remove(other);
        h.succeed();
    }

    // ------------------------------------------------------------------ loot and guardians

    /** Every vault table (frost, and the R-2 scaffolding), rolled many times: never a boss drop, diamonds often, the sigil rarely. */
    @GameTest(template = CoreTests.FLOOR)
    public static void vaultLootNeverBeatsTheBoss(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        for (RuinLoot.Vault vault : RuinLoot.ALL) {
            var table = level.getServer().reloadableRegistries().getLootTable(vault.table());
            h.assertTrue(table != net.minecraft.world.level.storage.loot.LootTable.EMPTY, "the " + vault.id() + " vault table exists");
            Set<net.minecraft.world.item.Item> forbidden = new HashSet<>();
            vault.forbidden().forEach(s -> forbidden.add(s.get().asItem()));
            int sigils = 0, diamonds = 0, rolls = 400;
            for (int i = 0; i < rolls; i++) {
                LootParams params = new LootParams.Builder(level).withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(h.absolutePos(BlockPos.ZERO)))
                        .create(LootContextParamSets.CHEST);
                for (ItemStack s : table.getRandomItems(params)) {
                    if (forbidden.contains(s.getItem())) h.fail("a " + vault.id() + " vault chest gave a boss drop: " + s);
                    if (s.is(vault.summon().get().asItem())) sigils++;
                    if (s.is(net.minecraft.world.item.Items.DIAMOND)) diamonds++;
                }
            }
            h.assertTrue(sigils > 0 && sigils < rolls / 8, vault.id() + ": the summoning item now and then: " + sigils);
            h.assertTrue(diamonds > rolls / 25, vault.id() + ": diamonds, a tier below the titan: " + diamonds);
        }
        h.succeed();
    }

    /** A guardian shardling (no boss) keeps watch; an ordinary one without its boss leaves. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 80)
    public static void guardianShardlingsStayWithoutABoss(GameTestHelper h) {
        FrostShardling guard = h.spawn(Titans.FROST_SHARDLING.get(), new BlockPos(2, 2, 2));
        CompoundTag tag = new CompoundTag();
        guard.saveWithoutId(tag);
        tag.putBoolean("Guardian", true);
        guard.load(tag);
        FrostShardling stray = h.spawn(Titans.FROST_SHARDLING.get(), new BlockPos(5, 2, 5));
        h.assertTrue(guard.isGuardian(), "the Guardian flag loads");
        h.runAfterDelay(50, () -> {
            h.assertTrue(guard.isAlive() && !guard.isRemoved(), "the guardian is still there");
            h.assertTrue(guard.hasRestriction() && guard.getRestrictRadius() == BossMinion.GUARD_LEASH, "it keeps watch where it stands");
            h.assertTrue(stray.isRemoved(), "a minion without a boss leaves");
            CompoundTag saved = new CompoundTag();
            guard.saveWithoutId(saved);
            h.assertTrue(saved.getBoolean("Guardian") && saved.contains("GuardPos"), "saved as a guardian, with its post");
            guard.discard();
            h.succeed();
        });
    }
}

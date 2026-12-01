package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.empire.Empire;
import com.celestialascent.core.Travel;
import com.celestialascent.ruins.RuinPlacer;
import com.celestialascent.ruins.RuinStructure;
import com.celestialascent.ruins.site.StarGateSite;
import com.celestialascent.stars.StarGatePedestalBlock;
import com.celestialascent.stars.StarCompassItem;
import com.celestialascent.stars.StarPortalBlock;
import com.celestialascent.stars.StarPortalBlock.Arrival;
import com.celestialascent.stars.Stars;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/**
 * The star gate's own GameTests (Ruins 2.0, R-2c): one short test per shared check ({@link RuinChecks}), and the gate itself
 * on the ruin (a dragon head and the Imperial Seal open the portal where the old gate opened it). Its band: X 60000 to
 * 61500, Z 12000 (RUIN-GUIDE, "Parallel lanes"). No arena round trip: the gate has no boss.
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class StarGateRuinTests {
    private StarGateRuinTests() {}

    static final String BATCH = "ruins_star_gate";
    static final int GEN_X = 60000, VAULT_X = 60500, DET_X = 61000, Z = 12000;

    static final RuinChecks.Case GATE = RuinChecks.Case.of(StarGateSite.SITE, "ruins/star_gate/vault_hall", "star_gate/sigil");
    /** The compact gate (R-2c fix round): the main gate's vault table, inscriptions and plaza. */
    static final RuinChecks.Case COMPACT = new RuinChecks.Case(StarGateSite.COMPACT.structure(), "ruins/star_gate/vault_hall", "star_gate/sigil",
            StarGateSite.SITE.vault().table(), StarGateSite.SITE.arenas());
    static final int COMPACT_Z = 12500;
    /** The medium gate (R-2c second fix round): the main gate's vault, inscriptions and plaza. */
    static final RuinChecks.Case MEDIUM = new RuinChecks.Case(StarGateSite.MEDIUM.structure(), "ruins/star_gate/vault_hall", "star_gate/sigil",
            StarGateSite.SITE.vault().table(), StarGateSite.SITE.arenas());
    static final int MEDIUM_Z = 13000;

    /** The medium gate generates in full: its core, its skirt, the archive at the north gap, the arrival arch at the south, no paths. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = BATCH)
    public static void mediumGateGeneratesWithOpenPlazaAndReachablePedestal(GameTestHelper h) {
        RuinChecks.generates(h, MEDIUM, GEN_X, MEDIUM_Z, names -> {
            h.assertTrue(names.get(0).contains("medium_core_"), "its core first: " + names);
            h.assertTrue(names.stream().anyMatch(n -> n.contains("medium_hall_")), "the slim archive at the north gap: " + names);
            h.assertTrue(names.stream().anyMatch(n -> n.contains("approach_gate")), "the arrival arch at the south gap: " + names);
            h.assertTrue(names.stream().noneMatch(n -> n.contains("_path_") || n.contains("tower_") || n.contains("chart_house_")), "no paths, no outlying buildings: " + names);
        });
        h.succeed();
    }

    /**
     * The medium gate comes out the same in either chunk order (each from a fresh start), and another seed gives another
     * layout. (The shared check's trees stand by the start's box, which a medium gate's vault widens or not: its skirt is
     * the main gate's, tested there.)
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 300, batch = BATCH)
    public static void mediumGateIsTheSameInAnyChunkOrder(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        StructureStart start = RuinChecks.start(level, MEDIUM, DET_X, MEDIUM_Z);
        var area = RuinChecks.area(start);
        var order = RuinPlacer.chunks(start.getBoundingBox());
        try {
            RuinChecks.restore(level, area);
            RuinPlacer.place(level, start, order);
            List<BlockState> first = read(level, area);
            RuinChecks.restore(level, area);
            var reversed = new java.util.ArrayList<>(order);
            java.util.Collections.reverse(reversed);
            RuinPlacer.place(level, RuinChecks.start(level, MEDIUM, DET_X, MEDIUM_Z), reversed);
            h.assertTrue(first.equals(read(level, area)), "the same blocks in either chunk order");
        } finally {
            RuinChecks.restore(level, area);
        }
        var names = new java.util.HashSet<String>();
        for (long seed = 0; seed < 8; seed++) {
            var core = RuinStructure.core(RuinChecks.start(level, MEDIUM, DET_X, MEDIUM_Z, seed));
            names.add(com.celestialascent.ruins.RuinAudit.name(core) + " " + core.getRotation());
        }
        h.assertTrue(names.size() > 1, "other seeds, other layouts: " + names);
        h.succeed();
    }

    @GameTest(template = CoreTests.FLOOR, batch = BATCH)
    public static void mediumGatePedestalLandsWherePredicted(GameTestHelper h) {
        RuinChecks.altarWherePredicted(h, MEDIUM, GEN_X + 160, MEDIUM_Z + 160);
        h.succeed();
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = BATCH)
    public static void mediumGateStartsAlwaysHaveTheirVault(GameTestHelper h) {
        RuinChecks.manyStarts(h, MEDIUM, GEN_X + 200, MEDIUM_Z + 200, 64);
        h.succeed();
    }

    /**
     * The medium gate on a block of land 30 high (as on an island): nothing of it floats, and its vault's pieces (the
     * spiral, the antechamber, corridors, rooms) are closed: every block just outside a vault piece's box is solid or another
     * vault piece, in four starts.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 400, batch = BATCH)
    public static void mediumGateVaultIsInTheRockAndNothingFloats(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        for (long seed : new long[]{level.getSeed(), 2, 5, 11}) {
            int base = RuinChecks.ground(level, GEN_X + 600, MEDIUM_Z), ground = base + 30;
            StructureStart start = MEDIUM.ruin(level).startAt(level, MEDIUM.holder(level), GEN_X + 600, MEDIUM_Z, ground, seed);
            h.assertTrue(start.isValid(), "the medium gate assembles (seed " + seed + ")");
            var area = RuinChecks.area(start);
            RuinChecks.restore(level, area);
            try {
                for (BlockPos q : BlockPos.betweenClosed(area.minX(), base + 1, area.minZ(), area.maxX(), ground, area.maxZ())) {
                    level.setBlock(q, Blocks.END_STONE.defaultBlockState(), 2 | 16);
                }
                RuinPlacer.place(level, start);
                var audit = com.celestialascent.ruins.RuinAudit.audit(level, start, MEDIUM.arenas());
                h.assertTrue(audit.checked() > 1000 && audit.floating() == 0, "nothing of it floats (seed " + seed + "): " + audit);
                var vault = start.getPieces().stream().filter(p -> com.celestialascent.ruins.RuinAudit.name(p).contains("/vault_")
                        && !com.celestialascent.ruins.RuinAudit.name(p).contains("vault_hall")).toList();
                h.assertTrue(vault.size() >= 3, "the vault's pieces (seed " + seed + "): " + vault.size());
                List<String> open = new java.util.ArrayList<>();
                for (var p : vault) {
                    BoundingBox b = p.getBoundingBox();
                    for (BlockPos q : BlockPos.betweenClosed(b.minX() - 1, b.minY() - 1, b.minZ() - 1, b.maxX() + 1, b.maxY() + 1, b.maxZ() + 1)) {
                        if (b.isInside(q)) continue;
                        int out = (q.getX() < b.minX() || q.getX() > b.maxX() ? 1 : 0) + (q.getY() < b.minY() || q.getY() > b.maxY() ? 1 : 0)
                                + (q.getZ() < b.minZ() || q.getZ() > b.maxZ() ? 1 : 0);
                        if (out != 1 || !level.getBlockState(q).isAir()) continue;
                        BlockPos qq = q.immutable();
                        if (start.getPieces().stream().noneMatch(o -> o != p && o.getBoundingBox().isInside(qq))) open.add(qq.toShortString());
                    }
                }
                h.assertTrue(open.isEmpty(), "the vault is closed (seed " + seed + "); open: " + open.subList(0, Math.min(6, open.size())));
            } finally {
                RuinChecks.restore(level, area);
            }
        }
        h.succeed();
    }

    /**
     * The compact gate generates in full on a block of land (R-2c fix round; stone 24 high over the superflat ground: its
     * vault and rock lie 19 under its floor): its core first and its skirt right after it, the pedestal in the core's middle
     * at the ground's height, the plaza open, the pedestal reachable, nothing of it floating, its vault's rooms open with
     * their chests and tablets.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = BATCH)
    public static void compactGateGeneratesWithItsVault(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        int ground = RuinChecks.ground(level, GEN_X, COMPACT_Z) + 24;
        StructureStart start = COMPACT.ruin(level).startAt(level, COMPACT.holder(level), GEN_X, COMPACT_Z, ground, level.getSeed());
        h.assertTrue(start.isValid(), "the compact gate assembles");
        var names = start.getPieces().stream().map(com.celestialascent.ruins.RuinAudit::name).toList();
        h.assertTrue(names.get(0).contains("compact_core_"), "its core first: " + names);
        h.assertTrue(start.getPieces().get(1) instanceof com.celestialascent.ruins.RuinSkirtPiece, "its skirt right after the core");
        var area = RuinChecks.area(start);
        RuinChecks.restore(level, area);
        try {
            int base = RuinChecks.ground(level, GEN_X, COMPACT_Z);
            for (BlockPos q : BlockPos.betweenClosed(area.minX(), base + 1, area.minZ(), area.maxX(), ground, area.maxZ())) {
                level.setBlock(q, Blocks.END_STONE.defaultBlockState(), 2 | 16);
            }
            RuinPlacer.place(level, start);
            BlockPos pedestal = COMPACT.main().findAltar(level, start);
            h.assertTrue(pedestal != null, "the pedestal stands in the core");
            var core = RuinStructure.core(start).getBoundingBox();
            CoreTests.eq(h, (core.minX() + core.maxX()) / 2, pedestal.getX(), "the pedestal in the core's middle (x)");
            CoreTests.eq(h, ground, COMPACT.main().floor(pedestal), "the plaza at the ground's height");
            int chests = 0, sigils = 0, open = 0;
            for (BlockPos q : BlockPos.betweenClosed(core.minX(), ground - 18, core.minZ(), core.maxX(), ground - 2, core.maxZ())) {
                var st = level.getBlockState(q);
                if (st.is(Blocks.CHEST)) chests++;
                if (st.isAir()) open++;
                if (level.getBlockEntity(q) instanceof com.celestialascent.ruins.LoreTabletBlockEntity) sigils++;
            }
            h.assertTrue(chests >= 3 && sigils >= 2 && open > 500, "the vault under the floor: " + chests + " chests, " + sigils + " tablets, " + open + " open blocks");
            CoreTests.eq(h, List.of(), RuinChecks.arenaProblems(level, start, COMPACT.arenas()), "what is wrong with the plaza");
            var audit = com.celestialascent.ruins.RuinAudit.audit(level, start, COMPACT.arenas());
            h.assertTrue(audit.checked() > 500 && audit.floating() == 0, "nothing of it floats: " + audit);
        } finally {
            RuinChecks.restore(level, area);
        }
        h.succeed();
    }

    /**
     * The compact gate comes out the same in either chunk order (west to east, then east to west, each from a fresh start),
     * and another seed gives another layout. (The shared check's trees stand beyond its smaller skirt's reach.)
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 300, batch = BATCH)
    public static void compactGateIsTheSameInAnyChunkOrder(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        StructureStart start = RuinChecks.start(level, COMPACT, DET_X, COMPACT_Z);
        var area = RuinChecks.area(start);
        var order = RuinPlacer.chunks(start.getBoundingBox());
        try {
            RuinChecks.restore(level, area);
            RuinPlacer.place(level, start, order);
            List<BlockState> first = read(level, area);
            RuinChecks.restore(level, area);
            var reversed = new java.util.ArrayList<>(order);
            java.util.Collections.reverse(reversed);
            RuinPlacer.place(level, RuinChecks.start(level, COMPACT, DET_X, COMPACT_Z), reversed);
            h.assertTrue(first.equals(read(level, area)), "the same blocks in either chunk order");
        } finally {
            RuinChecks.restore(level, area);
        }
        var names = new java.util.HashSet<String>();
        for (long seed = 0; seed < 8; seed++) {
            var core = RuinStructure.core(RuinChecks.start(level, COMPACT, DET_X, COMPACT_Z, seed));
            names.add(com.celestialascent.ruins.RuinAudit.name(core) + " " + core.getRotation());
        }
        h.assertTrue(names.size() > 1, "other seeds, other layouts: " + names);
        h.succeed();
    }

    @GameTest(template = CoreTests.FLOOR, batch = BATCH)
    public static void compactGatePedestalLandsWherePredicted(GameTestHelper h) {
        RuinChecks.altarWherePredicted(h, COMPACT, GEN_X + 160, COMPACT_Z + 160);
        h.succeed();
    }

    /**
     * Over 64 seeds every compact gate has its vault (it is built into each of its 3 cores): the sigil tablet, the keepers'
     * tablet and 3 chests rolling the star gate's table in every core a start can draw.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = BATCH)
    public static void compactGateStartsAlwaysHaveTheirVault(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        var cores = new java.util.TreeSet<String>();
        for (long seed = 0; seed < 64; seed++) cores.add(com.celestialascent.ruins.RuinAudit.name(RuinStructure.core(RuinChecks.start(level, COMPACT, GEN_X + 200, COMPACT_Z + 200, seed))));
        CoreTests.eq(h, 3, cores.size(), "the starts draw all 3 cores: " + cores);
        for (String name : cores) {
            var template = level.getStructureManager().get(net.minecraft.resources.ResourceLocation.parse(name)).orElseThrow();
            int chests = 0;
            java.util.Set<String> lore = new java.util.TreeSet<>();
            for (var info : template.palettes.get(0).blocks()) {
                if (info.nbt() == null) continue;
                if (info.state().is(Blocks.CHEST) && COMPACT.loot().location().toString().equals(info.nbt().getString("LootTable"))) chests++;
                if (info.nbt().contains("Lore")) lore.add(info.nbt().getString("Lore"));
            }
            h.assertTrue(chests == 3 && lore.contains("star_gate/sigil") && lore.contains("star_gate/keepers"), name + ": " + chests + " chests, tablets " + lore);
        }
        h.succeed();
    }

    /**
     * The three gates share the star gate's set (main 90, medium 9, compact 1: vanilla tries the others when the drawn one
     * finds no site) and its structure tag (the star compass finds all three).
     */
    @GameTest(template = CoreTests.FLOOR, batch = BATCH)
    public static void bothGatesShareTheSetAndTheCompassTag(GameTestHelper h) {
        var access = h.getLevel().registryAccess();
        var set = access.registryOrThrow(net.minecraft.core.registries.Registries.STRUCTURE_SET)
                .get(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "star_gate"));
        h.assertTrue(set != null, "the star gate's set");
        var ids = set.structures().stream().map(e -> e.structure().unwrapKey().orElseThrow().location().getPath() + ":" + e.weight()).toList();
        CoreTests.eq(h, List.of("star_gate:90", "star_gate_medium:9", "star_gate_compact:1"), ids, "the set's structures and weights");
        var tag = access.registryOrThrow(net.minecraft.core.registries.Registries.STRUCTURE).getTag(StarCompassItem.STAR_GATE).orElseThrow();
        CoreTests.eq(h, 3, tag.size(), "the compass's tag holds the three gates");
        h.succeed();
    }

    /** The star gate generates in full: core, skirt, four paths, two outlying buildings, the archive and the arrival arch. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = BATCH)
    public static void starGateRuinGeneratesWithOpenPlazaAndReachablePedestal(GameTestHelper h) {
        RuinChecks.generates(h, GATE, GEN_X, Z, names -> {
            h.assertTrue(names.stream().filter(n -> n.contains("_path_") || n.contains("approach_a") || n.contains("approach_b")).count() >= 4,
                    "four paths leave the gaps: " + names);
            h.assertTrue(names.stream().anyMatch(n -> n.contains("vault_hall_")), "the archive stands at the end of the north wing: " + names);
            h.assertTrue(names.stream().filter(n -> n.contains("tower_") || n.contains("chart_house_")).count() == 2, "two outlying buildings: " + names);
            h.assertTrue(names.stream().anyMatch(n -> n.contains("approach_gate")), "the approach ends in an arrival arch: " + names);
        });
        h.succeed();
    }

    /** The star gate's vault: chambers, chests rolling its table, the tablet naming the Imperial Seal, guardians that stay. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = BATCH)
    public static void starGateVaultHasChambersChestsTabletsAndGuardians(GameTestHelper h) {
        RuinChecks.vault(h, GATE, VAULT_X, Z);
    }

    /** The star gate comes out the same in any chunk order, on hilly land; another seed, another layout. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = BATCH)
    public static void starGateRuinIsTheSameInAnyChunkOrder(GameTestHelper h) {
        RuinChecks.deterministic(h, GATE, DET_X, Z);
        h.succeed();
    }

    /** The star gate's core turns as predicted, and its pedestal lands on the site's middle. */
    @GameTest(template = CoreTests.FLOOR, batch = BATCH)
    public static void starGatePedestalLandsWherePredicted(GameTestHelper h) {
        RuinChecks.altarWherePredicted(h, GATE, GEN_X + 160, Z + 160);
        h.succeed();
    }

    /** Over many seeds every star gate has its vault, the sigil tablet and its chests. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = BATCH)
    public static void starGateStartsAlwaysHaveTheirVault(GameTestHelper h) {
        RuinChecks.manyStarts(h, GATE, GEN_X + 200, Z + 200, 64);
        h.succeed();
    }

    /**
     * The gate works on the ruin as it did on the old disc: the pedestal faces the gate, whose sealed 3 x 3 of crying obsidian
     * lies five blocks in front of it and one lower, ringed by the frame with its four pillars; a dragon head, then the
     * Imperial Seal turn exactly that 3 x 3 into the portal. Over several seeds (every core variant and rotation).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = BATCH)
    public static void starGateOpensOnTheRuin(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        for (RuinChecks.Case gate : List.of(GATE, MEDIUM, COMPACT)) // the main, medium and compact gates: the same gate, opened the same way
        for (long seed : new long[]{level.getSeed(), 1, 2, 3, 5, 8}) {
            StructureStart start = RuinChecks.start(level, gate, GEN_X + 500, Z, seed);
            var area = RuinChecks.area(start);
            RuinChecks.restore(level, area);
            RuinPlacer.place(level, start);
            BlockPos pedestal = gate.main().findAltar(level, start);
            h.assertTrue(pedestal != null, "the pedestal stands in the core (seed " + seed + ", " + gate.structure() + ")");
            var state = level.getBlockState(pedestal);
            h.assertFalse(state.getValue(StarGatePedestalBlock.HEAD), "no head on it yet");
            BlockPos centre = StarGatePedestalBlock.gateCenter(pedestal, state);
            Direction facing = state.getValue(StarGatePedestalBlock.FACING);
            for (int dx = -2; dx <= 2; dx++) {
                for (int dz = -2; dz <= 2; dz++) {
                    var at = level.getBlockState(centre.offset(dx, 0, dz));
                    boolean inner = Math.abs(dx) <= 1 && Math.abs(dz) <= 1;
                    h.assertTrue(inner ? at.is(Blocks.CRYING_OBSIDIAN) : at.is(Stars.STAR_GATE_FRAME.get()),
                            (inner ? "the sealed centre" : "the frame") + " at " + dx + " " + dz + " (seed " + seed + ", facing " + facing + "): " + at);
                    if (Math.abs(dx) == 2 && Math.abs(dz) == 2) {
                        for (int y = 1; y <= 4; y++) h.assertTrue(level.getBlockState(centre.offset(dx, y, dz)).is(Stars.STAR_GATE_FRAME.get()), "a frame pillar");
                    } else if (!inner || dx != 0 || dz != 0) {
                        h.assertTrue(level.getBlockState(centre.offset(dx, 1, dz)).isAir() && level.getBlockState(centre.offset(dx, 2, dz)).isAir(),
                                "nothing stands on the gate at " + dx + " " + dz + " (seed " + seed + ")");
                    }
                }
            }
            ServerPlayer p = h.makeMockServerPlayerInLevel();
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DRAGON_HEAD));
            level.getBlockState(pedestal).useItemOn(p.getMainHandItem(), level, p, InteractionHand.MAIN_HAND, hit(pedestal));
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Empire.IMPERIAL_SEAL.get()));
            level.getBlockState(pedestal).useItemOn(p.getMainHandItem(), level, p, InteractionHand.MAIN_HAND, hit(pedestal));
            int portal = 0;
            for (BlockPos q : BlockPos.betweenClosed(centre.offset(-3, -1, -3), centre.offset(3, 2, 3))) {
                if (level.getBlockState(q).is(Stars.STAR_PORTAL.get())) portal++;
            }
            CoreTests.eq(h, 9, portal, "the portal's blocks round the gate's centre (seed " + seed + ")");
            h.assertTrue(level.getBlockState(centre).is(Stars.STAR_PORTAL.get()), "the portal fills the sealed centre");
            level.getServer().getPlayerList().remove(p);
            RuinChecks.restore(level, area);
        }
        h.succeed();
    }

    /**
     * Arrivals from the gate land on the Fallen Stars' own ground (R-2c), never on a sanctum floating over the gate's column
     * (about one gate in ten sent every arrival onto one: pillar tops, a bridge, the fight floor, and turned a floor block
     * into the return portal). A sanctum's core placed over the column, 40 blocks over generated terrain, so the world's
     * surface there ends on its fight floor: the arrival stands on the natural ground under it, the return portal goes on
     * natural ground, and no block of the sanctum changes. The test server bakes only its preset's dimensions (no Fallen
     * Stars), so this runs the same code in its End, end stone the natural ground; the dev world's tour checks the Fallen Stars.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 600, batch = BATCH)
    public static void starGateArrivalsLandOnTheGroundNotOnASanctum(GameTestHelper h) {
        ServerLevel stars = h.getLevel().getServer().getLevel(net.minecraft.world.level.Level.END);
        java.util.function.Predicate<BlockState> natural = st -> st.is(Blocks.END_STONE);
        var gen = stars.getChunkSource().getGenerator();
        int x = 61500, z = 40000, ground = 0;
        for (int i = 0; i < 400 && ground < 40; i++) { // a column on an outer island
            x += 32;
            ground = gen.getBaseHeight(x, z, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, stars, stars.getChunkSource().randomState());
        }
        h.assertTrue(ground >= 40, "an outer End island near " + x + " " + z);
        var holder = RuinPlacer.structure(stars, "seraph_sanctum").orElseThrow();
        RuinStructure ruin = (RuinStructure) holder.value();
        int floorY = ground + 40;
        PoolElementStructurePiece core = RuinStructure.core(ruin.startAt(stars, holder, x, z, floorY, 1));
        h.assertTrue(core != null, "the sanctum assembles");
        StructureStart start = new StructureStart(ruin, new ChunkPos(x >> 4, z >> 4), 0, new PiecesContainer(List.of(core)));
        BoundingBox box = core.getBoundingBox();
        List<BlockState> before = read(stars, box);
        Arrival a = null;
        try {
            RuinPlacer.place(stars, start);
            int surface = stars.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            h.assertTrue(surface > floorY, "the world's surface at the gate's column ends on the sanctum now: " + surface);
            List<BlockState> placed = read(stars, box);
            a = StarPortalBlock.arrival(stars, x, z, natural);
            h.assertTrue(a != null, "an arrival spot near the column");
            h.assertTrue(a.stand().getY() < box.minY(), "the arrival stands under the sanctum, on the plain: " + a);
            h.assertTrue(Math.abs(a.stand().getX() - x) <= StarPortalBlock.ARRIVAL_SEARCH && Math.abs(a.stand().getZ() - z) <= StarPortalBlock.ARRIVAL_SEARCH,
                    "near the gate's column: " + a);
            for (BlockPos at : List.of(a.stand().below(), a.portal())) {
                var st = stars.getBlockState(at);
                h.assertTrue(natural.test(st), "natural ground at " + at.toShortString() + ": " + st);
            }
            h.assertTrue(stars.getBlockState(a.stand()).getCollisionShape(stars, a.stand()).isEmpty()
                    && stars.getBlockState(a.stand().above()).getCollisionShape(stars, a.stand().above()).isEmpty(), "room to stand");
            BlockPos stand = StarPortalBlock.arrive(stars, x, z, a);
            CoreTests.eq(h, a.stand(), stand, "the traveller stands where the arrival was found");
            h.assertTrue(stars.getBlockState(a.portal()).is(Stars.STAR_PORTAL.get()), "the return portal in the natural ground");
            h.assertTrue(placed.equals(read(stars, box)), "no block of the sanctum changed");
        } finally {
            write(stars, box, before);
            if (a != null) stars.setBlock(a.portal(), Blocks.END_STONE.defaultBlockState(), 2 | 16);
        }
        h.succeed();
    }

    /**
     * The Fallen Stars' holes lead to the Abyss (R-2c measured the real level: about 4 % of its columns are open from the sky
     * to the void, the nearest within about 150 blocks of nine places in ten). A player who has not beaten the Sun Herald
     * and drops out of the bottom stays (the Abyss rejects them); one who has arrives on the Abyss's ground, the fall of 200
     * blocks forgotten. The test server has neither dimension (it bakes only its preset's): its End stands in for the Abyss.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = BATCH)
    public static void aWorthyFallThroughTheFallenStarsLandsAliveInTheAbyss(GameTestHelper h) {
        var server = h.getLevel().getServer();
        ServerLevel abyss = server.getLevel(net.minecraft.world.level.Level.END);
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        try {
            p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
            p.teleportTo(1500.5, -63, 1500.5);
            p.setHealth(p.getMaxHealth());
            p.fallDistance = 200;
            h.assertFalse(com.celestialascent.abyss.Abyss.fallInto(p, abyss), "without the Sun Herald beaten the Abyss rejects the player");
            h.assertTrue(p.level() == h.getLevel(), "and they stay");
            com.celestialascent.progress.Progress.recordKill(p, net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "sun_herald"));
            p.fallDistance = 200;
            float hp = p.getHealth(); // (the Herald's constellation raises the maximum)
            h.assertTrue(com.celestialascent.abyss.Abyss.fallInto(p, abyss), "with the Sun Herald beaten the fall leads on");
            h.assertTrue(p.level() == abyss, "into the other level");
            CoreTests.eq(h, 0f, p.fallDistance, "the fall is forgotten (no fall damage on landing)");
            BlockPos at = p.blockPosition();
            h.assertTrue(abyss.getBlockState(at.below()).isSolid() && abyss.getBlockState(at).getCollisionShape(abyss, at).isEmpty()
                    && abyss.getBlockState(at.above()).getCollisionShape(abyss, at.above()).isEmpty(), "standing on ground at " + at.toShortString());
            h.assertTrue(p.isAlive() && p.getHealth() == hp, "alive and unhurt: " + p.getHealth() + ", before " + hp);
        } finally {
            server.getPlayerList().remove(p);
        }
        h.succeed();
    }

    /** A column on an outer End island (the test server's End stands in for the Fallen Stars) whose own spot qualifies. */
    private static BlockPos islandColumn(ServerLevel end, int x, int z, java.util.function.Predicate<BlockState> natural) {
        var gen = end.getChunkSource().getGenerator();
        for (int i = 0; i < 600; i++, x += 24) {
            int ground = gen.getBaseHeight(x, z, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, end, end.getChunkSource().randomState());
            if (ground < 40) continue;
            Arrival a = StarPortalBlock.arrival(end, x, z, natural);
            if (a != null && a.stand().getX() == x && a.stand().getZ() == z) return a.stand();
        }
        return null;
    }

    private static int portals(ServerLevel level, BlockPos around) {
        int n = 0, r = StarPortalBlock.ARRIVAL_SEARCH + 4;
        for (BlockPos q : BlockPos.betweenClosed(around.offset(-r, -8, -r), around.offset(r, 8, r))) {
            if (level.getBlockState(q).is(Stars.STAR_PORTAL.get())) n++;
        }
        return n;
    }

    /**
     * Repeated trips from the same gate reuse their return portal (R-2c second fix round: the second trip refused its own
     * portal's column, which is no longer natural starstone, and turned another block further on into a portal): two
     * arrivals from one column stand on the same spot, and exactly one portal block is there.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 600, batch = BATCH)
    public static void repeatedArrivalsReuseTheirReturnPortal(GameTestHelper h) {
        ServerLevel end = h.getLevel().getServer().getLevel(net.minecraft.world.level.Level.END);
        java.util.function.Predicate<BlockState> natural = st -> st.is(Blocks.END_STONE);
        BlockPos column = islandColumn(end, 63500, 41000, natural);
        h.assertTrue(column != null, "an island column for the test");
        Arrival first = StarPortalBlock.arrival(end, column.getX(), column.getZ(), natural);
        BlockPos portal = first.portal();
        try {
            BlockPos stand1 = StarPortalBlock.arrive(end, column.getX(), column.getZ(), first);
            CoreTests.eq(h, 1, portals(end, column), "portal blocks after the first trip");
            Arrival second = StarPortalBlock.arrival(end, column.getX(), column.getZ(), natural);
            h.assertTrue(second != null, "the second trip finds its spot");
            BlockPos stand2 = StarPortalBlock.arrive(end, column.getX(), column.getZ(), second);
            CoreTests.eq(h, stand1, stand2, "both trips stand on the same spot");
            CoreTests.eq(h, portal, second.portal(), "the second trip reuses the first trip's portal");
            CoreTests.eq(h, 1, portals(end, column), "portal blocks after the second trip");
        } finally {
            end.setBlock(portal, Blocks.END_STONE.defaultBlockState(), 2 | 16);
        }
        h.succeed();
    }

    /**
     * An arrival keeps off a column a structure piece reaches into (within 3 over the ground), even where the structure has
     * put no block there yet: a start registered over the arrival's own column (its piece's box over the ground, no blocks
     * placed) moves the arrival off that box. (Deleting the check fails this test: the column itself is natural ground.)
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 600, batch = BATCH)
    public static void arrivalsKeepOffAStructureOverTheirColumn(GameTestHelper h) {
        ServerLevel end = h.getLevel().getServer().getLevel(net.minecraft.world.level.Level.END);
        java.util.function.Predicate<BlockState> natural = st -> st.is(Blocks.END_STONE);
        BlockPos column = islandColumn(end, 64500, 42000, natural);
        h.assertTrue(column != null, "an island column for the test");
        var structure = RuinPlacer.structure(end, "seraph_sanctum").orElseThrow().value();
        ChunkPos at = new ChunkPos(column);
        var chunk = end.getChunk(at.x, at.z);
        var starts = new java.util.HashMap<>(chunk.getAllStarts());
        BoundingBox box = new BoundingBox(column.getX() - 2, column.getY() + 1, column.getZ() - 2, column.getX() + 2, column.getY() + 4, column.getZ() + 2);
        // as world generation does: the start in its chunk, a reference to it in every chunk its box covers
        var covered = RuinPlacer.chunks(box);
        var refs = new java.util.HashMap<ChunkPos, java.util.Map<net.minecraft.world.level.levelgen.structure.Structure, it.unimi.dsi.fastutil.longs.LongSet>>();
        for (ChunkPos cp : covered) refs.put(cp, new java.util.HashMap<>(end.getChunk(cp.x, cp.z).getAllReferences()));
        try {
            var element = net.minecraft.world.level.levelgen.structure.pools.StructurePoolElement.single("celestialascent:ruins/seraph/vault_cap")
                    .apply(net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool.Projection.RIGID);
            var piece = new PoolElementStructurePiece(end.getStructureManager(), element, new BlockPos(box.minX(), box.minY(), box.minZ()), 0,
                    net.minecraft.world.level.block.Rotation.NONE, box, net.minecraft.world.level.levelgen.structure.templatesystem.LiquidSettings.APPLY_WATERLOGGING);
            chunk.setStartForStructure(structure, new StructureStart(structure, at, 0, new PiecesContainer(List.of(piece))));
            for (ChunkPos cp : covered) end.getChunk(cp.x, cp.z).addReferenceForStructure(structure, at.toLong());
            Arrival a = StarPortalBlock.arrival(end, column.getX(), column.getZ(), natural);
            h.assertTrue(a != null, "an arrival spot near the column");
            h.assertFalse(box.isInside(a.stand().getX(), box.minY(), a.stand().getZ()), "the arrival stands off the structure's box: " + a);
            h.assertFalse(box.isInside(a.portal().getX(), box.minY(), a.portal().getZ()), "and its portal too: " + a);
        } finally {
            chunk.setAllStarts(starts);
            for (ChunkPos cp : covered) end.getChunk(cp.x, cp.z).setAllReferences(refs.get(cp));
        }
        h.succeed();
    }

    private static List<BlockState> read(ServerLevel level, BoundingBox box) {
        List<BlockState> out = new java.util.ArrayList<>();
        for (BlockPos q : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ())) out.add(level.getBlockState(q));
        return out;
    }

    private static void write(ServerLevel level, BoundingBox box, List<BlockState> states) {
        int i = 0;
        for (BlockPos q : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ())) {
            level.setBlock(q, states.get(i++), 2 | 16);
        }
    }

    private static BlockHitResult hit(BlockPos pos) {
        return new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
    }
}

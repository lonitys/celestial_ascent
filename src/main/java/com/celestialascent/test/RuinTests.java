package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.BossMinion;
import com.celestialascent.guide.GuideBook;
import com.celestialascent.guide.GuideChapters;
import com.celestialascent.guide.LoreEntries;
import com.celestialascent.ruins.Lore;
import com.celestialascent.ruins.LoreTabletBlock;
import com.celestialascent.ruins.LoreTabletBlockEntity;
import com.celestialascent.ruins.RuinAudit;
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
    /** Far from the test grid: each test that builds a ruin uses its own spot (a ruin and its skirt fit in 300 blocks). */
    static final int RUIN_X = 12000, VAULT_X = 12400, PROC_X = 12800, DET_X = 13300, ARENA_X = 13800, SKIRT_X = 14300, ARENAS_X = 14800, Z = 12000;

    /** The frost shrine for the shared checks ({@link RuinChecks}). R-2: one Case per ruin, then its lines below. */
    static final RuinChecks.Case FROST = new RuinChecks.Case("frost_shrine", "ruins/frost/vault_hall", "frost_shrine/sigil",
            RuinLoot.key("frost"), 15.5, 24.5, 3);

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

    /** An End island: a disc of end stone round (cx, cz) at height 60 (a little rough), the void (the world's bottom: 0) elsewhere. */
    private static SiteSearch.Terrain island(int cx, int cz, int radius) {
        return new SiteSearch.Terrain() {
            @Override
            public int ground(int x, int z) {
                return Math.hypot(x - cx, z - cz) <= radius ? 60 + Math.floorMod(x * 7 + z * 13, 3) : -1;
            }

            @Override
            public int surface(int x, int z) {
                return ground(x, z);
            }

            @Override
            public boolean biome(int x, int y, int z) {
                return true;
            }

            @Override
            public int bottom() {
                return 0;
            }
        };
    }

    /**
     * Sites on End islands ({@code void: ignore}): over the void the generator reads the world's bottom, so with the
     * default rule (every sample counts) the island's edge is a cliff and even a site in an island's middle is refused;
     * with {@code void: ignore} the void samples are left out (the island is found, at its height) as long as enough of
     * the core stands on land ({@code min_solid}), and the search takes the spot on the island. The codec reads the rule.
     */
    @GameTest(template = CoreTests.FLOOR)
    public static void siteSearchOnIslandsIgnoresTheVoid(GameTestHelper h) {
        java.util.function.Function<SiteRules.VoidRule, SiteRules> rules = v -> new SiteRules(0, 12, 24, 6, 5, 40, 14, 12, SiteRules.Water.ANY,
                SiteRules.Level.GROUND, 0f, 40, 200, Optional.empty(), v);
        SiteRules.VoidRule ignore = new SiteRules.VoidRule(true, 24, 0.8f);
        SiteSearch.Stats drop = new SiteSearch.Stats();
        h.assertTrue(SiteSearch.find(island(0, 0, 32), rules.apply(SiteRules.VoidRule.DROP), 0, 0, drop).isEmpty(),
                "counting the void as a drop, an island just wider than the core is a cliff");
        CoreTests.eq(h, 1, drop.rejects.get(SiteSearch.Reject.CLIFF).get(), "refused as a cliff");
        var onIsland = SiteSearch.find(island(0, 0, 32), rules.apply(ignore), 0, 0, null);
        h.assertTrue(onIsland.isPresent(), "void: ignore takes the island");
        h.assertTrue(onIsland.get().y() >= 60 && onIsland.get().y() <= 62 && onIsland.get().drop() <= 2, "at its height, no drop at the edge: " + onIsland);
        SiteSearch.Stats small = new SiteSearch.Stats();
        h.assertTrue(SiteSearch.find(island(0, 0, 18), rules.apply(ignore), 0, 0, small).isEmpty(),
                "an island smaller than the core leaves too few solid samples");
        CoreTests.eq(h, 1, small.rejects.get(SiteSearch.Reject.VOID).get(), "refused for the void");
        h.assertTrue(SiteSearch.find(island(0, 0, 18), rules.apply(new SiteRules.VoidRule(true, 24, 0.5f)), 0, 0, null).isPresent(),
                "with a lower min_solid it does");
        // The island lies east of the chunk's middle: the search moves onto it.
        SiteRules searching = new SiteRules(24, 12, 24, 6, 5, 40, 14, 12, SiteRules.Water.ANY, SiteRules.Level.GROUND, 0f, 40, 200, Optional.empty(), ignore);
        var moved = SiteSearch.find(island(24, 0, 30), searching, 0, 0, null);
        h.assertTrue(moved.isPresent() && moved.get().x() >= 12, "the spot on the island is taken: " + moved);
        var json = com.google.gson.JsonParser.parseString("{\"void\": {\"mode\": \"ignore\", \"depth\": 16, \"min_solid\": 0.7}}");
        var parsed = SiteRules.CODEC.parse(com.mojang.serialization.JsonOps.INSTANCE, json).getOrThrow();
        CoreTests.eq(h, new SiteRules.VoidRule(true, 16, 0.7f), parsed.voids(), "the codec reads the void rule");
        CoreTests.eq(h, SiteRules.VoidRule.DROP, SiteRules.CODEC.parse(com.mojang.serialization.JsonOps.INSTANCE, com.google.gson.JsonParser.parseString("{}"))
                .getOrThrow().voids(), "and drop by default");
        h.assertTrue(SiteRules.CODEC.parse(com.mojang.serialization.JsonOps.INSTANCE, com.google.gson.JsonParser.parseString("{\"void\": {\"mode\": \"skip\"}}"))
                .error().isPresent(), "an unknown mode is refused");
        h.succeed();
    }

    /**
     * The star gate keeps 8 chunks from the ruined capital (both stand in the outer End's highlands and midlands): a star
     * gate cell whose start chunk lies within 8 chunks of a capital's is taken by the capital's exclusion zone, one farther
     * out is not, and the capital never gives way (only one side may name the other: two zones naming each other would
     * ask each other without end).
     */
    @GameTest(template = CoreTests.FLOOR)
    public static void starGatesKeepTheirDistanceFromCapitals(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        var sets = level.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.STRUCTURE_SET);
        var gate = (net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement) sets.get(
                ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "star_gate")).placement();
        var capital = (net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement) sets.get(
                ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "ruined_capital")).placement();
        var state = level.getChunkSource().getGeneratorState();
        long seed = state.getLevelSeed();
        java.util.List<net.minecraft.world.level.ChunkPos> capitals = new ArrayList<>();
        for (int i = -12; i <= 12; i++) {
            for (int j = -12; j <= 12; j++) {
                var c = capital.getPotentialStructureChunk(seed, i * capital.spacing(), j * capital.spacing());
                h.assertTrue(capital.isStructureChunk(state, c.x, c.z), "a capital never gives way: " + c);
                capitals.add(c);
            }
        }
        int near = 0, far = 0;
        for (int i = -10; i <= 10; i++) {
            for (int j = -10; j <= 10; j++) {
                var g = gate.getPotentialStructureChunk(seed, i * gate.spacing(), j * gate.spacing());
                boolean close = capitals.stream().anyMatch(c -> Math.abs(c.x - g.x) <= 8 && Math.abs(c.z - g.z) <= 8);
                CoreTests.eq(h, !close, gate.isStructureChunk(state, g.x, g.z), "a star gate cell at " + g + (close ? " near" : " far from") + " a capital");
                if (close) near++;
                else far++;
            }
        }
        h.assertTrue(near > 20 && far > 100, "star gate cells near and far from capitals: " + near + " / " + far);
        h.succeed();
    }

    /**
     * Rules whose outer ring holds no sample of its grid are refused by the codec; built directly, the search leaves the
     * outer check out instead of reading index -1 (it crashed world generation before).
     */
    @GameTest(template = CoreTests.FLOOR)
    public static void siteRulesRefuseAnEmptyOuterRing(GameTestHelper h) {
        var json = com.google.gson.JsonParser.parseString("{\"core_radius\": 24, \"outer_radius\": 26, \"sample_step\": 6}");
        h.assertTrue(SiteRules.CODEC.parse(com.mojang.serialization.JsonOps.INSTANCE, json).error().isPresent(), "an empty outer ring is refused");
        var ok = com.google.gson.JsonParser.parseString("{\"core_radius\": 24, \"outer_radius\": 40, \"sample_step\": 6}");
        h.assertTrue(SiteRules.CODEC.parse(com.mojang.serialization.JsonOps.INSTANCE, ok).result().isPresent(), "a ring with samples is fine");
        SiteRules direct = new SiteRules(0, 12, 24, 6, 5, 26, 14, 12, SiteRules.Water.DRY, SiteRules.Level.GROUND, 0.7f, -64, 320, Optional.empty());
        h.assertTrue(SiteSearch.find(terrain((x, z) -> 70, -64, true), direct, 0, 0, null).isPresent(), "built directly, no crash");
        h.succeed();
    }

    /**
     * A candidate gets a coarse look from 9 samples first: on a steep hillside no candidate reaches the full rating, so the
     * search costs at most 18 samples per candidate (ground and water) instead of over a hundred.
     */
    @GameTest(template = CoreTests.FLOOR)
    public static void siteSearchRefusesSteepLandFromNineSamples(GameTestHelper h) {
        int[] calls = {0};
        SiteSearch.Terrain counting = new SiteSearch.Terrain() {
            @Override
            public int ground(int x, int z) {
                calls[0]++;
                return 70 + x / 2;
            }

            @Override
            public int surface(int x, int z) {
                calls[0]++;
                return 70 + x / 2;
            }

            @Override
            public boolean biome(int x, int y, int z) {
                return true;
            }
        };
        SiteSearch.Stats stats = new SiteSearch.Stats();
        h.assertTrue(SiteSearch.find(counting, SiteRules.DEFAULT, 0, 0, stats).isEmpty(), "a hillside is refused");
        CoreTests.eq(h, 0, stats.candidates.get(), "candidates that got the full rating");
        CoreTests.eq(h, 1, stats.rejects.get(SiteSearch.Reject.STEEP).get(), "refused as steep");
        int candidates = 13; // search radius 24 on a grid of 12
        h.assertTrue(calls[0] <= candidates * 18, "terrain samples: " + calls[0]);
        h.succeed();
    }

    /** A chunk's site is searched once: world generation, structure checks and retrogen share the cached result. */
    @GameTest(template = CoreTests.FLOOR)
    public static void ruinSitesAreCachedPerChunk(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        RuinStructure ruin = frost(h);
        var gen = level.getChunkSource().getGenerator();
        net.minecraft.world.level.ChunkPos chunk = new net.minecraft.world.level.ChunkPos((RUIN_X + 3000) >> 4, (Z + 3000) >> 4);
        var ctx = new net.minecraft.world.level.levelgen.structure.Structure.GenerationContext(level.registryAccess(), gen, gen.getBiomeSource(),
                level.getChunkSource().randomState(), level.getStructureManager(), level.getSeed(), chunk, level, ruin.biomes()::contains);
        h.assertFalse(ruin.siteKnown(gen, chunk), "not searched yet");
        int before = SiteSearch.STATS.checks.get();
        var first = ruin.site(ctx);
        var second = ruin.site(ctx);
        CoreTests.eq(h, 1, SiteSearch.STATS.checks.get() - before, "searches for two asks");
        CoreTests.eq(h, first, second, "the same result");
        h.assertTrue(ruin.siteKnown(gen, chunk), "known now");
        // Off the server thread: prefetch starts the search, and the site is known a moment later.
        net.minecraft.world.level.ChunkPos other = new net.minecraft.world.level.ChunkPos(chunk.x + 40, chunk.z);
        h.assertFalse(ruin.prefetch(level, other), "the background search has only started");
        h.succeedWhen(() -> h.assertTrue(ruin.siteKnown(gen, other), "the background search finished"));
    }

    /**
     * The shrine-map trade never searches on the server thread: the offer comes at once (here, in a superflat world
     * without frost shrines, as no offer at all). The map flow on a tag this world has placements for (villages, though
     * the test world generates no structures): the map is handed out uncharted, the survey walks the grid a cell or so
     * per tick within its budget, and when it finds its target the very map handed out is charted in place, its red cross
     * on the target.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200)
    public static void shrineMapsAreChartedOverTicks(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        com.celestialascent.retrogen.StructureSurvey.clear();
        com.celestialascent.retrogen.StructureSurvey.clearSaved(level.getServer()); // the last run's found targets are saved with the world
        var villager = EntityType.VILLAGER.create(level);
        villager.moveTo(RUIN_X + 5000, -60, Z + 5000);
        long t0 = System.nanoTime();
        var offer = Titans.shrineMap(Element.FROST).getOffer(villager, level.getRandom());
        double ms = (System.nanoTime() - t0) / 1e6;
        h.assertTrue(ms < 250, "the frost map offer took " + ms + " ms on the server thread (no search: a loose cap, wall clock)");
        h.assertTrue(offer == null || com.celestialascent.titans.ShrineMaps.uncharted(offer.getResult()), "no frost shrine here: no offer, or an uncharted map");
        var villages = net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.STRUCTURE, ResourceLocation.withDefaultNamespace("village"));
        BlockPos from = new BlockPos(RUIN_X - 20000, 0, Z - 20000);
        ItemStack map = com.celestialascent.titans.ShrineMaps.offer(level, villages, from, net.minecraft.network.chat.Component.literal("Village Map"));
        h.assertTrue(map != null && com.celestialascent.titans.ShrineMaps.uncharted(map), "handed out uncharted");
        var survey = com.celestialascent.retrogen.StructureSurvey.request(level, villages, from, true);
        h.runAfterDelay(40, () -> {
            // The budget itself is checked on a fake clock (SurveyTests): wall clock timings here would be flaky by design.
            h.assertFalse(survey.done(), "the walk goes on over many ticks");
            h.assertTrue(survey.ticks() >= 30, "it walked every tick: " + survey.ticks());
            BlockPos target = new BlockPos(RUIN_X - 19800, 70, Z - 19750);
            com.celestialascent.retrogen.StructureSurvey.finishNow(survey, target);
            // Its biome preview is sampled off the server thread: the map is charted in place once that is done.
            h.succeedWhen(() -> {
                h.assertFalse(com.celestialascent.titans.ShrineMaps.uncharted(map), "the handed-out map is charted in place");
                h.assertTrue(map.get(net.minecraft.core.component.DataComponents.MAP_ID) != null, "it has a map id");
                CoreTests.eq(h, target.getX() + " " + target.getZ(), com.celestialascent.ruins.RuinCommands.mapTarget(map), "its red cross");
                com.celestialascent.retrogen.StructureSurvey.clear();
                com.celestialascent.retrogen.StructureSurvey.clearSaved(level.getServer());
            });
        });
    }

    // ------------------------------------------------------------------ the whole ruin (shared checks, frost lines)

    private static RuinStructure frost(GameTestHelper h) {
        var holder = RuinPlacer.structure(h.getLevel(), "frost_shrine").orElse(null);
        h.assertTrue(holder != null && holder.value() instanceof RuinStructure, "frost_shrine is a ruin structure");
        return (RuinStructure) holder.value();
    }

    /** The frost shrine generates in full: core, skirt, four paths, two outlying buildings, the vault hall and the arrival gate. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = BATCH)
    public static void frostRuinGeneratesWithClearRingAndReachableAltar(GameTestHelper h) {
        RuinChecks.generates(h, FROST, RUIN_X, Z, names -> {
            h.assertTrue(names.stream().filter(n -> n.contains("_path_") || n.contains("approach_a") || n.contains("approach_b")).count() >= 4,
                    "four paths leave the gates: " + names);
            h.assertTrue(names.stream().anyMatch(n -> n.contains("vault_hall_")), "the vault hall stands at the end of a wing: " + names);
            h.assertTrue(names.stream().filter(n -> n.contains("watch_post") || n.contains("shrine_house")).count() == 2, "two outlying buildings: " + names);
            h.assertTrue(names.stream().anyMatch(n -> n.contains("approach_gate")), "the approach ends in an arrival gate: " + names);
        });
        h.succeed();
    }

    /** The frost vault: chambers, chests rolling the frost vault table, the sigil tablet, guardians that stay. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = BATCH)
    public static void frostVaultHasChambersChestsTabletsAndGuardians(GameTestHelper h) {
        RuinChecks.vault(h, FROST, VAULT_X, Z);
    }

    /** The frost shrine comes out the same in any chunk order, on hilly land; another seed, another layout. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = BATCH)
    public static void frostRuinIsTheSameInAnyChunkOrder(GameTestHelper h) {
        RuinChecks.deterministic(h, FROST, DET_X, Z);
        h.succeed();
    }

    /** The frost core turns as predicted, and its altar lands on the site's middle. */
    @GameTest(template = CoreTests.FLOOR, batch = BATCH)
    public static void frostAltarLandsWherePredicted(GameTestHelper h) {
        RuinChecks.altarWherePredicted(h, FROST, RUIN_X + 160, Z + 160);
        h.succeed();
    }

    /** Over many seeds every frost shrine has its vault, the sigil tablet and its chests. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = BATCH)
    public static void frostStartsAlwaysHaveTheirVault(GameTestHelper h) {
        RuinChecks.manyStarts(h, FROST, RUIN_X + 200, Z + 200, 64);
        h.succeed();
    }

    /**
     * The Frost Titan on the real frost core: its stage change freezes the ground and its glacier walls rise (arena edits
     * on the ruin's blocks, none refused), and once it is gone the arena is as before, block for block.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 400, batch = "ruins_arena")
    public static void frostArenaRestoresOnTheRuin(GameTestHelper h) {
        int wallAt = 2 + com.celestialascent.boss.CelestialBoss.TRANSITION_TICKS + 20;
        RuinChecks.arenaRoundTrip(h, FROST, ARENA_X, Z, (level, altar) -> {
            level.getServer().setDifficulty(net.minecraft.world.Difficulty.NORMAL, true);
            com.celestialascent.titans.FrostTitan titan = Titans.FROST_TITAN.get().create(level);
            CompoundTag tag = new CompoundTag();
            tag.putBoolean("IntroDone", true);
            tag.putBoolean("PersistenceRequired", true);
            titan.load(tag);
            titan.moveTo(altar.getX() + 0.5, altar.getY() - 2, altar.getZ() + 7.5, 180, 0);
            titan.setHome(altar);
            level.addFreshEntity(titan);
            return titan;
        }, (helper, boss, target) -> {
            AiRuleTests.idle(boss); // only what the test forces
            AiRuleTests.pin(boss, target);
            helper.onEachTick(() -> {
                if (boss.isAlive()) boss.setTarget(target);
            });
            helper.runAfterDelay(2, () -> boss.setHealth(boss.getMaxHealth() * 0.6f)); // stage 2: the ground freezes
            helper.runAfterDelay(wallAt, () -> boss.forceAttack("glacier_wall", target));
        }, wallAt + 90, 20);
    }

    /**
     * A ruin with two arenas (as the ruined capital: the Sentinel on the core, the Colossus in its throne hall, a piece of
     * its own): a small made-up core with a frost altar and a roofed hall with the Empty Throne, at another height. Both
     * pass the arena checks; a pillar in the hall's fight ring (not the core's) is found and named, by the checks and the
     * audit.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 100, batch = BATCH)
    public static void everyArenaOfARuinIsChecked(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        int x0 = ARENAS_X, z0 = Z, y0 = RuinChecks.ground(level, x0, z0) + 20;
        BoundingBox all = new BoundingBox(x0 - 2, y0 - 2, z0 - 2, x0 + 70, y0 + 16, z0 + 30);
        RuinChecks.restore(level, all);
        BlockState floorBlock = Blocks.STONE_BRICKS.defaultBlockState();
        // The core: a 25 x 25 floor, the altar in its middle.
        for (int x = 0; x < 25; x++) for (int z = 0; z < 25; z++) level.setBlock(new BlockPos(x0 + x, y0, z0 + z), floorBlock, 2);
        level.setBlock(new BlockPos(x0 + 12, y0 + 1, z0 + 12), Titans.ALTARS.get(Element.FROST).get().defaultBlockState(), 2);
        var templates = level.getStructureManager();
        ResourceLocation coreId = ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "test/arena_core");
        ResourceLocation hallId = ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "test/arena_hall");
        templates.getOrCreate(coreId).fillFromWorld(level, new BlockPos(x0, y0, z0), new net.minecraft.core.Vec3i(25, 10, 25), false, null);
        // The throne hall: a 15 x 15 floor, walls and a roof 6 over it, the Empty Throne in its middle.
        int hx = x0 + 35;
        for (int x = 0; x < 15; x++) {
            for (int z = 0; z < 15; z++) {
                level.setBlock(new BlockPos(hx + x, y0, z0 + z), floorBlock, 2);
                level.setBlock(new BlockPos(hx + x, y0 + 6, z0 + z), floorBlock, 2);
                if (x == 0 || z == 0 || x == 14 || z == 14) for (int y = 1; y <= 5; y++) level.setBlock(new BlockPos(hx + x, y0 + y, z0 + z), floorBlock, 2);
            }
        }
        level.setBlock(new BlockPos(hx + 7, y0 + 1, z0 + 7), com.celestialascent.empire.Empire.THRONE.get().defaultBlockState(), 2);
        templates.getOrCreate(hallId).fillFromWorld(level, new BlockPos(hx, y0, z0), new net.minecraft.core.Vec3i(15, 7, 15), false, null);
        RuinChecks.restore(level, all);
        // The start: the core, and the hall 40 blocks east of it and 3 higher.
        java.util.function.BiFunction<ResourceLocation, BlockPos, PoolElementStructurePiece> piece = (id, at) -> {
            var element = net.minecraft.world.level.levelgen.structure.pools.StructurePoolElement.single(id.toString())
                    .apply(net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool.Projection.RIGID);
            return new PoolElementStructurePiece(templates, element, at, 0, Rotation.NONE, element.getBoundingBox(templates, at, Rotation.NONE),
                    LiquidSettings.APPLY_WATERLOGGING);
        };
        StructureStart start = new StructureStart(frost(h), new net.minecraft.world.level.ChunkPos(x0 >> 4, z0 >> 4), 0,
                new net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer(List.of(
                        piece.apply(coreId, new BlockPos(x0, y0, z0)), piece.apply(hallId, new BlockPos(x0 + 40, y0 + 3, z0)))));
        RuinPlacer.place(level, start);
        List<com.celestialascent.ruins.RuinArena> arenas = List.of(
                new com.celestialascent.ruins.RuinArena("core", null, com.celestialascent.ruins.RuinArena.BOSS_ALTAR, 6.5, 10.5, 1, 8),
                new com.celestialascent.ruins.RuinArena("throne hall", "test/arena_hall", s -> s.getBlock() instanceof com.celestialascent.empire.ThroneBlock,
                        3.5, 5.5, 1, 5));
        CoreTests.eq(h, List.of(), RuinChecks.arenaProblems(level, start, arenas), "what is wrong with the two arenas");
        BlockPos throne = arenas.get(1).findAltar(level, start);
        CoreTests.eq(h, new BlockPos(x0 + 47, y0 + 4, z0 + 7), throne, "the throne found in the hall's piece");
        CoreTests.eq(h, 0, RuinAudit.audit(level, start, arenas).ringBlocked(), "blocks the audit finds in the fight rings");
        for (int y = 1; y <= 3; y++) level.setBlock(throne.offset(5, y - 1, 0), floorBlock, 2); // a pillar 5 from the throne
        List<String> problems = RuinChecks.arenaProblems(level, start, arenas);
        h.assertTrue(problems.size() == 1 && problems.get(0).startsWith("throne hall: blocks over 1 high"), "the hall's ring is checked: " + problems);
        var audit = RuinAudit.audit(level, start, arenas);
        h.assertTrue(audit.ringBlocked() == 2 && audit.arenas().contains("throne hall: 2"), "the audit names the hall: " + audit);
        RuinChecks.restore(level, all);
        h.succeed();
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
        RuinChecks.restore(level, area.inflatedBy(2));
        Map<BlockPos, BlockState> first = placeAndRead(level, element, at, area);
        Map<BlockPos, BlockState> second = placeAndRead(level, element, at, area);
        int diff = 0;
        for (var e : first.entrySet()) if (!e.getValue().equals(second.get(e.getKey()))) diff++;
        CoreTests.eq(h, 0, diff, "blocks that differ between two placements");
        long foundation = first.entrySet().stream().filter(e -> e.getKey().getY() < at.getY() && !e.getValue().isAir()).count();
        h.assertTrue(foundation > 60, "the foundation filled under the raised hall: " + foundation);
        long snow = first.values().stream().filter(s -> s.is(Blocks.SNOW)).count();
        h.assertTrue(snow > 5, "the cover laid snow: " + snow);
        RuinChecks.restore(level, area.inflatedBy(2));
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
        RuinChecks.restore(level, area.inflatedBy(2));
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
        RuinChecks.restore(level, area.inflatedBy(2));
        h.succeed();
    }

    /**
     * Over a pit deeper than the foundation reaches (a ravine, deep water, a lava sea) no column finds ground: each gets
     * only its top layer, never a wall or a stilt hanging in the air.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 100, batch = BATCH)
    public static void foundationWithoutGroundBuildsOnlyItsTop(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        var pool = RuinPlacer.pool(level, "ruins/frost/vault_hall").get().value();
        var element = (SinglePoolElement) pool.getShuffledTemplates(net.minecraft.util.RandomSource.create(1)).stream()
                .filter(e -> e.toString().contains("vault_hall_a")).findFirst().orElseThrow();
        int x0 = PROC_X + 128;
        int ground = RuinChecks.ground(level, x0, Z);
        BlockPos at = new BlockPos(x0, ground + 40, Z); // 39 blocks of air under it: more than the ruin list's max depth (32)
        BoundingBox area = new BoundingBox(at.getX() - 2, ground + 1, at.getZ() - 2, at.getX() + 16, at.getY() + 12, at.getZ() + 16);
        RuinChecks.restore(level, area.inflatedBy(2));
        placeAndRead(level, element, at, area);
        int deepest = 0;
        for (int dx = 0; dx <= 12; dx++) {
            for (int dz = 0; dz <= 12; dz++) {
                int n = 0;
                for (int y = at.getY() - 1; y > ground; y--) if (!level.getBlockState(at.offset(dx, y - at.getY(), dz)).isAir()) n++;
                deepest = Math.max(deepest, n);
            }
        }
        CoreTests.eq(h, 1, deepest, "blocks under the floor where no ground is in reach (only the top layer)");
        RuinChecks.restore(level, area.inflatedBy(2));
        h.succeed();
    }

    /**
     * The skirt blends hilly land into the core: right at the core's edge the land lies at the floor's height, and around
     * the core no column stands more than a block above or below its neighbour (no bank, no cut face); the land is still
     * grass on top (the local surface, cut or filled).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = BATCH)
    public static void skirtBlendsTheLandIntoTheCore(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        StructureStart start = RuinChecks.start(level, FROST, SKIRT_X, Z);
        BoundingBox area = RuinChecks.area(start);
        int ground = RuinChecks.ground(level, SKIRT_X, Z);
        RuinChecks.restore(level, area);
        RuinChecks.sculpt(level, start.getBoundingBox(), ground);
        RuinPlacer.place(level, start);
        var skirt = RuinStructure.skirtOf(start);
        h.assertTrue(skirt != null, "the frost shrine has a skirt");
        var core = skirt.footprints().get(0);
        BoundingBox coreBox = RuinStructure.core(start).getBoundingBox();
        int steep = 0, edgeOff = 0, notGrass = 0, checked = 0;
        List<String> where = new ArrayList<>();
        for (int x = coreBox.minX() - 10; x <= coreBox.maxX() + 10; x++) {
            for (int z = coreBox.minZ() - 10; z <= coreBox.maxZ() + 10; z++) {
                if (core.filled(x, z) || core.filled(x + 1, z) || core.filled(x, z + 1) || insidePiece(start, x, z) || insidePiece(start, x + 1, z) || insidePiece(start, x, z + 1)) continue;
                int hh = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
                int east = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x + 1, z);
                int south = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z + 1);
                checked++;
                if (Math.abs(hh - east) > 1 || Math.abs(hh - south) > 1) {
                    steep++;
                    if (where.size() < 4) where.add(x + " " + z + ": " + hh + "/" + east + "/" + south);
                }
                if (!level.getBlockState(new BlockPos(x, hh - 1, z)).is(Blocks.GRASS_BLOCK)) {
                    notGrass++;
                    if (where.size() < 3) {
                        int sculpted = RuinChecks.sculpted(ground, x, z) + 1;
                        where.add("not grass " + x + " " + (hh - 1) + " " + z + " " + level.getBlockState(new BlockPos(x, hh - 1, z)).getBlock()
                                + " target " + skirt.target(x, z, sculpted) + " from " + sculpted + " footprints " + skirt.footprints().stream()
                                .map(f -> f.minX() + "," + f.minZ() + " " + f.sizeX() + "x" + f.sizeZ() + " floor " + f.floorY()).toList());
                    }
                }
                boolean nextToCore = core.filled(x - 1, z) || core.filled(x + 2, z) || core.filled(x, z - 1) || core.filled(x, z + 2);
                if (nextToCore && Math.abs(hh - (core.floorY() + 1)) > 1) edgeOff++;
            }
        }
        h.assertTrue(checked > 2000, "columns around the core: " + checked);
        CoreTests.eq(h, 0, steep, "columns more than a block above or below a neighbour around the core " + where);
        CoreTests.eq(h, 0, edgeOff, "columns right at the core's edge more than a block off its floor");
        h.assertTrue(notGrass < checked / 50, "the blended land keeps its grass: " + notGrass + " of " + checked + " not grass " + where);
        RuinChecks.restore(level, area);
        h.succeed();
    }

    private static boolean insidePiece(StructureStart start, int x, int z) {
        for (StructurePiece p : start.getPieces()) {
            if (p instanceof com.celestialascent.ruins.RuinSkirtPiece) continue;
            BoundingBox b = p.getBoundingBox();
            if (x >= b.minX() - 1 && x <= b.maxX() + 1 && z >= b.minZ() - 1 && z <= b.maxZ() + 1) return true;
        }
        return false;
    }

    /**
     * Side cover reaches across chunk borders: a wall block in the chunk to the west hangs its vine into the chunk being
     * placed (before, a vine was only placed when the wall's own chunk was, and then it was outside the box).
     */
    @GameTest(template = CoreTests.FLOOR, batch = BATCH)
    public static void coverHangsVinesAcrossChunkBorders(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        var cover = new com.celestialascent.ruins.CoverProcessor(Optional.empty(), 0, Optional.of(net.minecraft.world.level.levelgen.feature.stateproviders.BlockStateProvider.simple(Blocks.VINE)),
                1f, Optional.empty(), Optional.empty(), 1024, com.celestialascent.ruins.CoverProcessor.Medium.AIR);
        int cx = (PROC_X + 200) >> 4;
        net.minecraft.world.level.ChunkPos east = new net.minecraft.world.level.ChunkPos(cx + 1, Z >> 4);
        level.getChunk(cx, Z >> 4);
        level.getChunk(east.x, east.z);
        BlockPos wall = new BlockPos(east.getMinBlockX() - 1, RuinChecks.ground(level, east.getMinBlockX(), Z) + 5, east.getMinBlockZ() + 4);
        var info = new net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.StructureBlockInfo(wall, Blocks.STONE_BRICKS.defaultBlockState(), null);
        var settings = new net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings()
                .setBoundingBox(new BoundingBox(east.getMinBlockX(), level.getMinBuildHeight(), east.getMinBlockZ(), east.getMaxBlockX(), level.getMaxBuildHeight() - 1, east.getMaxBlockZ()))
                .setRotation(Rotation.NONE);
        var out = cover.finalizeProcessing(level, wall, wall, List.of(info), List.of(info), settings);
        var vine = out.stream().filter(b -> b.pos().equals(wall.east())).findFirst();
        h.assertTrue(vine.isPresent() && vine.get().state().is(Blocks.VINE), "a vine east of the wall, in the next chunk: " + out);
        h.assertTrue(vine.get().state().getValue(net.minecraft.world.level.block.VineBlock.WEST), "facing the wall");
        h.succeed();
    }

    /** Cover with medium water grows where the world has water (sea pickles, waterlogged), and never in air. */
    @GameTest(template = CoreTests.FLOOR, batch = BATCH)
    public static void coverGrowsUnderWater(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        var cover = new com.celestialascent.ruins.CoverProcessor(Optional.of(net.minecraft.world.level.levelgen.feature.stateproviders.BlockStateProvider.simple(Blocks.SEA_PICKLE)), 1f,
                Optional.empty(), 0, Optional.empty(), Optional.empty(), 1024, com.celestialascent.ruins.CoverProcessor.Medium.WATER);
        int x = PROC_X + 240, y = RuinChecks.ground(level, x, Z) + 5;
        level.getChunk(x >> 4, Z >> 4);
        BlockPos wet = new BlockPos(x, y, Z), dry = new BlockPos(x + 3, y, Z);
        level.setBlock(wet.above(), Blocks.WATER.defaultBlockState(), 2);
        var settings = new net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings().setRotation(Rotation.NONE);
        var a = new net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.StructureBlockInfo(wet, Blocks.STONE.defaultBlockState(), null);
        var b = new net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.StructureBlockInfo(dry, Blocks.STONE.defaultBlockState(), null);
        var out = cover.finalizeProcessing(level, wet, wet, List.of(a, b), List.of(a, b), settings);
        var pickle = out.stream().filter(i -> i.pos().equals(wet.above())).findFirst();
        h.assertTrue(pickle.isPresent() && pickle.get().state().is(Blocks.SEA_PICKLE), "a sea pickle in the water: " + out);
        h.assertTrue(pickle.get().state().getValue(net.minecraft.world.level.block.SeaPickleBlock.WATERLOGGED), "waterlogged");
        h.assertTrue(out.stream().noneMatch(i -> i.pos().equals(dry.above())), "none in the air");
        level.setBlock(wet.above(), Blocks.AIR.defaultBlockState(), 2);
        h.succeed();
    }

    /**
     * terrain_steps puts a path on the real ground in a live world: vanilla's terrain matching reads the surface
     * heightmap, which counts a snow layer, so the path sat a block up on the snow; now its blocks replace the ground's
     * top block. And a list whose blocks no longer pair with the template's is left alone instead of being misread.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 100, batch = BATCH)
    public static void pathsLieOnTheGroundUnderSnow(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        var pool = RuinPlacer.pool(level, "ruins/frost/wings").get().value();
        var element = (SinglePoolElement) pool.getShuffledTemplates(net.minecraft.util.RandomSource.create(1)).stream()
                .filter(e -> e.toString().contains("wing_path_a")).findFirst().orElseThrow();
        int x0 = PROC_X + 300, ground = RuinChecks.ground(level, x0, Z);
        BoundingBox area = new BoundingBox(x0 - 4, ground - 2, Z - 4, x0 + 16, ground + 8, Z + 16);
        RuinChecks.restore(level, area);
        for (int x = area.minX(); x <= area.maxX(); x++)
            for (int z = area.minZ(); z <= area.maxZ(); z++) level.setBlock(new BlockPos(x, ground + 1, z), Blocks.SNOW.defaultBlockState(), 2);
        BoundingBox chunkBox = new BoundingBox(area.minX() - 16, level.getMinBuildHeight(), area.minZ() - 16, area.maxX() + 16, level.getMaxBuildHeight() - 1, area.maxZ() + 16);
        BlockPos at = new BlockPos(x0, ground, Z);
        element.place(level.getStructureManager(), level, level.structureManager(), level.getChunkSource().getGenerator(), at, at,
                Rotation.NONE, chunkBox, net.minecraft.util.RandomSource.create(7), LiquidSettings.APPLY_WATERLOGGING, false);
        int onGround = 0, onSnow = 0;
        for (int x = x0; x < x0 + 11; x++) {
            for (int z = Z; z < Z + 9; z++) {
                BlockState top = level.getBlockState(new BlockPos(x, ground, z)), up = level.getBlockState(new BlockPos(x, ground + 1, z));
                boolean groundLeft = top.is(Blocks.GRASS_BLOCK) || top.is(Blocks.DIRT);
                if (!groundLeft) onGround++;
                if (groundLeft && !up.isAir() && !up.is(Blocks.SNOW)) onSnow++; // a path block over the old ground: on the snow
            }
        }
        h.assertTrue(onGround > 20, "path blocks in place of the ground's top: " + onGround);
        CoreTests.eq(h, 0, onSnow, "path blocks on top of the snow layer");
        var steps = new com.celestialascent.ruins.StepsProcessor(Map.of(Blocks.STONE_BRICKS, Blocks.STONE_BRICK_STAIRS), 0);
        var one = new net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.StructureBlockInfo(BlockPos.ZERO, Blocks.STONE_BRICKS.defaultBlockState(), null);
        var settings = new net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings();
        var kept = steps.finalizeProcessing(level, BlockPos.ZERO, BlockPos.ZERO, List.of(one, one), List.of(one), settings);
        CoreTests.eq(h, 1, kept.size(), "a shorter list than the template's is left as it is");
        RuinChecks.restore(level, area);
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
        long ruinsWithUnread = LoreEntries.ruins().keySet().stream().filter(r -> LoreEntries.entries().values().stream()
                .anyMatch(e -> e.ruin().equals(r) && !e.id().equals("frost_shrine/sigil"))).count();
        CoreTests.eq(h, ruinsWithUnread, hints, "one hint card per ruin with unread inscriptions, not one per inscription");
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

    /** Items a vault may share with its boss's drops or another boss's summoning (none so far: add with a reason). */
    static final Set<net.minecraft.world.item.Item> VAULT_ALLOWED = Set.of(
            // the titans' everyday coin: a vault gives one to three, the titan four to nine (and its titan coins, never in a vault)
            com.celestialascent.economy.Economy.COINS.get(com.celestialascent.economy.CoinTier.GOLD).get());

    /**
     * Every vault table (frost, and the R-2 scaffolding), rolled many times: never a summoning item but its own boss's,
     * never anything its boss drops (both lists come from the data the recipe viewers use: BossSummons, BossDrops), no
     * enchanted book with the mod's treasure enchantments; diamonds often, its own summoning item rarely.
     */
    @GameTest(template = CoreTests.FLOOR)
    public static void vaultLootNeverBeatsTheBoss(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        var summons = com.celestialascent.boss.BossSummons.all();
        var enchantments = level.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT);
        for (RuinLoot.Vault vault : RuinLoot.ALL) {
            var table = level.getServer().reloadableRegistries().getLootTable(vault.table());
            h.assertTrue(table != net.minecraft.world.level.storage.loot.LootTable.EMPTY, "the " + vault.id() + " vault table exists");
            net.minecraft.world.item.Item own = vault.summon().get().asItem();
            var boss = summons.stream().filter(sm -> sm.inputs().stream().anyMatch(in -> in.get().is(own))).findFirst().orElse(null);
            h.assertTrue(boss != null, vault.id() + ": its summoning item calls a boss");
            Set<net.minecraft.world.item.Item> forbidden = new HashSet<>();
            for (var sm : summons) for (var in : sm.inputs()) forbidden.add(in.get().getItem());
            forbidden.remove(own);
            for (var d : com.celestialascent.boss.BossSummons.drops(boss)) forbidden.add(d.item().get().asItem());
            forbidden.removeAll(VAULT_ALLOWED);
            int sigils = 0, diamonds = 0, books = 0, rolls = 400;
            for (int i = 0; i < rolls; i++) {
                LootParams params = new LootParams.Builder(level).withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(h.absolutePos(BlockPos.ZERO)))
                        .create(LootContextParamSets.CHEST);
                for (ItemStack s : table.getRandomItems(params)) {
                    if (forbidden.contains(s.getItem())) h.fail("a " + vault.id() + " vault chest gave a boss's drop or another boss's summoning: " + s);
                    if (s.is(own)) sigils++;
                    if (s.is(net.minecraft.world.item.Items.DIAMOND)) diamonds++;
                    var stored = s.get(net.minecraft.core.component.DataComponents.STORED_ENCHANTMENTS);
                    if (stored != null) {
                        books++;
                        for (var key : com.celestialascent.weapons.Enchants.ALL) {
                            var holder = enchantments.getHolder(key);
                            if (holder.isPresent() && stored.getLevel(holder.get()) > 0) h.fail("a " + vault.id() + " vault book with a treasure enchantment: " + s);
                        }
                    }
                }
            }
            h.assertTrue(sigils > 0 && sigils < rolls / 8, vault.id() + ": its summoning item now and then: " + sigils);
            h.assertTrue(diamonds > rolls / 25, vault.id() + ": diamonds, a tier below the titan: " + diamonds);
            h.assertTrue(books > 0, vault.id() + ": enchanted books come up: " + books);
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
        BlockPos post = guard.blockPosition();
        h.assertTrue(guard.hasRestriction() && guard.getRestrictCenter().equals(post), "its post is set as it loads, where it was placed");
        guard.teleportTo(guard.getX() + 3, guard.getY(), guard.getZ()); // pushed before its first boss check (tick 20)
        h.runAfterDelay(50, () -> {
            h.assertTrue(guard.isAlive() && !guard.isRemoved(), "the guardian is still there");
            h.assertTrue(guard.hasRestriction() && guard.getRestrictRadius() == BossMinion.GUARD_LEASH, "it keeps watch where it stands");
            CoreTests.eq(h, post, guard.getRestrictCenter(), "its post stayed where it was placed, not where it was pushed");
            h.assertTrue(stray.isRemoved(), "a minion without a boss leaves");
            CompoundTag saved = new CompoundTag();
            guard.saveWithoutId(saved);
            h.assertTrue(saved.getBoolean("Guardian") && saved.contains("GuardPos"), "saved as a guardian, with its post");
            guard.discard();
            h.succeed();
        });
    }
}

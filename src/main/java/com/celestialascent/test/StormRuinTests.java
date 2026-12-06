package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.ruins.RuinPlacer;
import com.celestialascent.ruins.site.StormSite;
import com.celestialascent.titans.StormTitan;
import com.celestialascent.titans.Titans;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;

/**
 * The storm shrine's own GameTests (R-2a): one short test per shared check ({@link RuinChecks}), its own batches and spots
 * (the storm's band: X 42500 to 44500, Z 12000), the ring the Storm Titan's rods need on the real core, and its rods on it.
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class StormRuinTests {
    private StormRuinTests() {}

    static final String BATCH = "ruins_storm", ARENA_BATCH = "ruins_storm_arena";
    static final int GEN_X = 42500, VAULT_X = 43000, DET_X = 43500, ARENA_X = 44000, RODS_X = 44500, Z = 12000;

    static final RuinChecks.Case STORM = RuinChecks.Case.of(StormSite.SITE, "ruins/storm/vault_hall", "storm_shrine/sigil");

    /** The storm shrine generates in full: core, skirt, four paths, two outlying buildings, the conductor hall and the arrival gate. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = BATCH)
    public static void stormRuinGeneratesWithClearRingAndReachableAltar(GameTestHelper h) {
        RuinChecks.generates(h, STORM, GEN_X, Z, names -> {
            h.assertTrue(names.stream().filter(n -> n.contains("_path_") || n.contains("approach_a") || n.contains("approach_b")).count() >= 4,
                    "four paths leave the gates: " + names);
            h.assertTrue(names.stream().anyMatch(n -> n.contains("conductor_hall_")), "the conductor hall stands at the end of a wing: " + names);
            h.assertTrue(names.stream().filter(n -> n.contains("rod_tower") || n.contains("weather_chapel")).count() == 2, "two outlying buildings: " + names);
            h.assertTrue(names.stream().anyMatch(n -> n.contains("storm_gate")), "the approach ends in an arrival gate: " + names);
        });
        h.succeed();
    }

    /** The storm vault: chambers, chests rolling the storm vault table, the sigil tablet, wisps on watch that stay. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = BATCH)
    public static void stormVaultHasChambersChestsTabletsAndGuardians(GameTestHelper h) {
        RuinChecks.vault(h, STORM, VAULT_X, Z);
    }

    /** The storm shrine comes out the same in any chunk order, on hilly land; another seed, another layout. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = BATCH)
    public static void stormRuinIsTheSameInAnyChunkOrder(GameTestHelper h) {
        RuinChecks.deterministic(h, STORM, DET_X, Z);
        h.succeed();
    }

    /** The storm core turns as predicted, and its altar lands on the site's middle. */
    @GameTest(template = CoreTests.FLOOR, batch = BATCH)
    public static void stormAltarLandsWherePredicted(GameTestHelper h) {
        RuinChecks.altarWherePredicted(h, STORM, GEN_X + 160, Z + 160);
        h.succeed();
    }

    /** Over many seeds every storm shrine has its vault, the sigil tablet and its chests. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = BATCH)
    public static void stormStartsAlwaysHaveTheirVault(GameTestHelper h) {
        RuinChecks.manyStarts(h, STORM, GEN_X + 200, Z + 200, 64);
        h.succeed();
    }

    /**
     * The ring the Storm Titan's rods grow on (spec 5: "rods at radius 7") is open floor on every core variant: round the
     * altar at 7 blocks, every cell is a full floor block at the fight floor's height with two blocks of air over it (a rod
     * is two lightning rods stacked), no fluid.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 100, batch = BATCH)
    public static void stormRodRingIsOpenOnTheCore(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        List<String> bad = new ArrayList<>();
        for (long seed : new long[]{level.getSeed(), 1, 2, 3, 5, 8}) {
            StructureStart start = RuinChecks.start(level, STORM, RODS_X, Z, seed);
            var area = RuinChecks.area(start);
            RuinChecks.hold(h, area);
            RuinChecks.restore(level, area);
            RuinPlacer.place(level, start);
            BlockPos altar = RuinChecks.altar(level, start, STORM);
            h.assertTrue(altar != null, "the altar stands");
            int floor = STORM.main().floor(altar);
            for (int k = 0; k < 72; k++) {
                double a = Math.toRadians(k * 5);
                BlockPos p = new BlockPos(altar.getX() + (int) Math.round(Math.cos(a) * StormTitan.ROD_RING), floor,
                        altar.getZ() + (int) Math.round(Math.sin(a) * StormTitan.ROD_RING));
                BlockState ground = level.getBlockState(p);
                boolean ok = ground.isCollisionShapeFullBlock(level, p) && level.getFluidState(p).isEmpty()
                        && level.getBlockState(p.above()).isAir() && level.getBlockState(p.above(2)).isAir();
                if (!ok && bad.size() < 6) bad.add("seed " + seed + " " + p.toShortString() + " " + ground.getBlock() + " / " + level.getBlockState(p.above()).getBlock());
            }
            RuinChecks.restore(level, area);
        }
        CoreTests.eq(h, List.of(), bad, "cells of the rods' ring (7 from the altar) that are not open floor");
        h.succeed();
    }

    /**
     * The storm shrine keeps off villages (its own {@code avoid}: its set's one exclusion zone names the frost shrine): a
     * chunk 3 chunks from a village start whose biome takes a village (the flat test world is plains) gets no storm shrine,
     * the chunk of a village cell farthest from every village start round it is free; and the biome counts: with the land
     * an ocean (no village stands there), the same chunk near the village start is free.
     */
    @GameTest(template = CoreTests.FLOOR, batch = BATCH)
    public static void stormKeepsOffVillages(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        var ruin = STORM.ruin(level);
        var set = level.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.STRUCTURE_SET)
                .get(net.minecraft.resources.ResourceLocation.withDefaultNamespace("villages"));
        h.assertTrue(set != null && set.placement() instanceof net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement,
                "vanilla's villages are a random spread set");
        var p = (net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement) set.placement();
        long seed = level.getSeed();
        int sp = p.spacing(), gx = Math.floorDiv(RODS_X >> 4, sp), gz = Math.floorDiv(Z >> 4, sp);
        net.minecraft.world.level.ChunkPos village = p.getPotentialStructureChunk(seed, gx * sp, gz * sp);
        var biome = level.getBiome(new BlockPos(village.getMiddleBlockX(), RuinChecks.ground(level, village.getMiddleBlockX(), village.getMiddleBlockZ()),
                village.getMiddleBlockZ()));
        h.assertTrue(set.structures().stream().anyMatch(e -> e.structure().value().biomes().contains(biome)), "a village could stand in the test world: " + biome);
        var close = new net.minecraft.world.level.ChunkPos(village.x + 3, village.z - 2);
        h.assertTrue(ruin.avoids(context(level, close)), "3 chunks from a village start: kept off");
        var ocean = new net.minecraft.world.level.biome.FixedBiomeSource(level.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.BIOME)
                .getHolderOrThrow(net.minecraft.world.level.biome.Biomes.OCEAN));
        h.assertFalse(ruin.avoids(context(level, close, ocean)), "the same chunk where the land is an ocean (no village there): free");
        net.minecraft.world.level.ChunkPos far = null;
        int best = -1;
        for (int dx = 0; dx < sp; dx++) {
            for (int dz = 0; dz < sp; dz++) {
                int cx = gx * sp + dx, cz = gz * sp + dz, near = Integer.MAX_VALUE;
                for (int i = -1; i <= 1; i++) {
                    for (int j = -1; j <= 1; j++) {
                        var v = p.getPotentialStructureChunk(seed, (gx + i) * sp, (gz + j) * sp);
                        near = Math.min(near, Math.max(Math.abs(v.x - cx), Math.abs(v.z - cz)));
                    }
                }
                if (near > best) {
                    best = near;
                    far = new net.minecraft.world.level.ChunkPos(cx, cz);
                }
            }
        }
        h.assertTrue(best > 8, "a chunk of the cell more than 8 chunks from every village start: " + best);
        h.assertFalse(ruin.avoids(context(level, far)), best + " chunks from every village start: free");
        h.succeed();
    }

    /** A structure's biomes, as sorted ids. */
    private static List<String> biomeIds(net.minecraft.world.level.levelgen.structure.Structure s) {
        return s.biomes().stream().map(b -> b.unwrapKey().orElseThrow().location().toString()).sorted().toList();
    }

    /** A ruin's avoid list as its codec writes it (the sets and their distances; holders as ids). */
    private static String avoidJson(ServerLevel level, net.minecraft.world.level.levelgen.structure.Structure s) {
        var ops = net.minecraft.resources.RegistryOps.create(com.mojang.serialization.JsonOps.INSTANCE, level.registryAccess());
        var json = net.minecraft.world.level.levelgen.structure.Structure.DIRECT_CODEC.encodeStart(ops, s).getOrThrow();
        return String.valueOf(json.getAsJsonObject().get("avoid"));
    }

    /** A chunk 3 chunks from the village start of the cell round the rods' spot (the flat test world takes villages). */
    private static net.minecraft.world.level.ChunkPos nearVillage(ServerLevel level) {
        var p = (net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement) level.registryAccess()
                .registryOrThrow(net.minecraft.core.registries.Registries.STRUCTURE_SET).get(net.minecraft.resources.ResourceLocation.withDefaultNamespace("villages")).placement();
        int sp = p.spacing(), gx = Math.floorDiv(RODS_X >> 4, sp), gz = Math.floorDiv(Z >> 4, sp);
        var village = p.getPotentialStructureChunk(level.getSeed(), gx * sp, gz * sp);
        return new net.minecraft.world.level.ChunkPos(village.x + 3, village.z - 2);
    }

    private static net.minecraft.world.level.levelgen.structure.Structure.GenerationContext context(ServerLevel level, net.minecraft.world.level.ChunkPos chunk) {
        return context(level, chunk, level.getChunkSource().getGenerator().getBiomeSource());
    }

    private static net.minecraft.world.level.levelgen.structure.Structure.GenerationContext context(ServerLevel level, net.minecraft.world.level.ChunkPos chunk,
                                                                                                  net.minecraft.world.level.biome.BiomeSource biomes) {
        var gen = level.getChunkSource().getGenerator();
        return new net.minecraft.world.level.levelgen.structure.Structure.GenerationContext(level.registryAccess(), gen, biomes,
                level.getChunkSource().randomState(), level.getStructureManager(), level.getSeed(), chunk, level, b -> true);
    }

    /**
     * The storm shrine's land round its disc (fix round): on hilly land with trees, placed chunk by chunk, no lone columns,
     * no cuts of 3 or more between natural columns and no bank of 2 or more over the core's floor (the cut ring of the
     * first tour); the check is the tide's ({@link TideRuinTests#roughLandAfterPlacing}).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = BATCH)
    public static void stormLandRoundTheDiscIsSmooth(GameTestHelper h) {
        CoreTests.eq(h, List.of(), TideRuinTests.roughLandAfterPlacing(h, STORM, RODS_X, COMPACT_Z), "lone columns, cuts and banks round the storm shrine");
        h.succeed();
    }

    /**
     * A mesa for the high ground rule: flat land at 100, a flat top {@code height} higher round (cx, cz) out to 20 blocks,
     * its sides falling evenly to the land at 40.
     */
    private static com.celestialascent.ruins.SiteSearch.Terrain mesa(int cx, int cz, int height) {
        return new com.celestialascent.ruins.SiteSearch.Terrain() {
            @Override
            public int ground(int x, int z) {
                return (int) Math.floor(100 + height * Math.min(1, Math.max(0, (40 - Math.hypot(x - cx, z - cz)) / 20)));
            }

            @Override
            public int surface(int x, int z) {
                return ground(x, z);
            }

            @Override
            public boolean biome(int x, int y, int z) {
                return true;
            }
        };
    }

    /**
     * The storm shrine's high ground rule (fix round; second fix round: each half fails without its part of the rule):
     * a mesa 6 high, its top 24 blocks east of the chunk's middle: with the storm's rule the site stands on its top;
     * without the rule, and with the rule's max_below alone (weight 0), on the low land 24 blocks west (the flatter
     * ground scores better there), so the weight's preference for higher ground is what moves it up. In a bowl the core
     * lies under the land round it and is refused (LOW), while without the rule the bowl's floor is a site. The rule is
     * read from the structure's JSON.
     */
    @GameTest(template = CoreTests.FLOOR, batch = BATCH)
    public static void stormStandsOnHighGround(GameTestHelper h) {
        var r = STORM.ruin(h.getLevel()).site();
        h.assertTrue(r.highGround().on() && r.highGround().maxBelow() <= 1 && r.highGround().weight() >= 1, "the storm shrine asks for high ground: " + r.highGround());
        var noRule = new com.celestialascent.ruins.SiteRules(r.searchRadius(), r.searchStep(), r.coreRadius(), r.sampleStep(), r.maxSpread(),
                r.outerRadius(), r.maxOuterRise(), r.maxOuterDrop(), r.water(), r.level(), r.biomeShare(), r.minY(), r.maxY(), r.fixedY(), r.voids(), r.open());
        var noWeight = new com.celestialascent.ruins.SiteRules(r.searchRadius(), r.searchStep(), r.coreRadius(), r.sampleStep(), r.maxSpread(),
                r.outerRadius(), r.maxOuterRise(), r.maxOuterDrop(), r.water(), r.level(), r.biomeShare(), r.minY(), r.maxY(), r.fixedY(), r.voids(), r.open(),
                new com.celestialascent.ruins.SiteRules.HighGround(r.highGround().maxBelow(), 0f));
        var land = mesa(24, 0, 6);
        var top = com.celestialascent.ruins.SiteSearch.find(land, r, 0, 0, null);
        h.assertTrue(top.isPresent() && top.get().x() >= 12 && top.get().y() >= 104, "with the rule the site stands on the mesa: " + top);
        var low = com.celestialascent.ruins.SiteSearch.find(land, noRule, 0, 0, null);
        h.assertTrue(low.isPresent() && low.get().x() <= 0 && low.get().y() <= 101, "without the rule it stands on the low land: " + low);
        var unweighted = com.celestialascent.ruins.SiteSearch.find(land, noWeight, 0, 0, null);
        h.assertTrue(unweighted.isPresent() && unweighted.get().x() <= 0, "with max_below alone (weight 0) too: the weight moves it up: " + unweighted);
        // a flat-bottomed bowl, 48 across, its rim rising gently (0.4 a block: no mountain face)
        var bowl = new com.celestialascent.ruins.SiteSearch.Terrain() {
            @Override
            public int ground(int x, int z) {
                double d = Math.hypot(x, z);
                return 100 + (int) Math.max(0, (d - 24) * 0.4);
            }

            @Override
            public int surface(int x, int z) {
                return ground(x, z);
            }

            @Override
            public boolean biome(int x, int y, int z) {
                return true;
            }
        };
        h.assertTrue(com.celestialascent.ruins.SiteSearch.find(bowl, noRule, 0, 0, null).isPresent(), "without the rule the bowl's floor is a site");
        h.assertTrue(com.celestialascent.ruins.SiteSearch.find(bowl, r, 0, 0, null).isEmpty(), "a bowl is refused: the core lies under its rim");
        h.succeed();
    }

    // ------------------------------------------------------------------ the compact fallback (fix round)

    /** The compact storm shrine: the same core without wings and approach, the vault wing alone (its own spots, Z 12600). */
    static final RuinChecks.Case COMPACT = new RuinChecks.Case("storm_shrine_compact", "ruins/storm/vault_hall", "storm_shrine/sigil",
            StormSite.SITE.vault().table(), StormSite.SITE.arenas());
    static final int COMPACT_Z = 12600;

    /**
     * The storm set holds the full shrine and its compact fallback (weights 19 and 1: vanilla's ChunkGenerator draws one
     * by weight and tries the other where the first finds no site), both in the storm_shrine structure tag the maps and
     * the compass look up, both with the same biomes (by id), both keeping off frost shrines and villages as far (their
     * avoid lists, and a chunk near a village start refused by both), the set itself with no exclusion zone of vanilla's
     * (it took cells whatever their biome).
     */
    @GameTest(template = CoreTests.FLOOR, batch = BATCH)
    public static void stormSetHoldsItsCompactFallback(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        var sets = level.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.STRUCTURE_SET);
        var set = sets.get(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "storm_shrine"));
        h.assertTrue(set != null, "the storm set");
        var names = set.structures().stream().map(e -> e.structure().unwrapKey().orElseThrow().location().getPath() + ":" + e.weight()).toList();
        CoreTests.eq(h, List.of("storm_shrine:19", "storm_shrine_compact:1"), names, "the set's structures and weights");
        var placement = net.minecraft.world.level.levelgen.structure.placement.StructurePlacement.CODEC
                .encodeStart(com.mojang.serialization.JsonOps.INSTANCE, set.placement()).getOrThrow().getAsJsonObject();
        h.assertFalse(placement.has("exclusion_zone"), "no vanilla exclusion zone (frost and villages by avoid): " + placement);
        var tag = level.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.STRUCTURE)
                .getTag(net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.STRUCTURE,
                        net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "storm_shrine"))).orElseThrow();
        CoreTests.eq(h, 2, tag.size(), "the storm_shrine tag holds both");
        h.assertTrue(com.celestialascent.ruins.site.RuinSites.byStructure("storm_shrine_compact").orElse(null) == StormSite.SITE,
                "the compact one has the storm's site (its arena, vault, inscriptions)");
        var full = STORM.ruin(level);
        var compact = COMPACT.ruin(level);
        CoreTests.eq(h, biomeIds(full), biomeIds(compact), "the compact one stands in the same biomes");
        h.assertTrue(biomeIds(full).contains("minecraft:cherry_grove") && biomeIds(full).contains("minecraft:jagged_peaks"), "the storm's biomes: " + biomeIds(full));
        h.assertTrue(compact.site().maxSpread() > full.site().maxSpread() && !compact.site().highGround().on(), "its slope rules are relaxed");
        CoreTests.eq(h, avoidJson(level, full), avoidJson(level, compact), "they keep off the same sets, as far");
        h.assertTrue(avoidJson(level, full).contains("frost_shrine") && avoidJson(level, full).contains("minecraft:villages"), "frost shrines and villages: " + avoidJson(level, full));
        var village = nearVillage(level);
        h.assertTrue(full.avoids(context(level, village)) && compact.avoids(context(level, village)), "both keep off a chunk 3 from a village start");
        h.succeed();
    }

    /** The compact storm shrine generates: core, skirt, the vault wing and its hall; no outer building, no approach. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = BATCH)
    public static void stormCompactGenerates(GameTestHelper h) {
        RuinChecks.generates(h, COMPACT, GEN_X, COMPACT_Z, names -> {
            h.assertTrue(names.stream().anyMatch(n -> n.contains("compact_core_")), "a compact core: " + names);
            h.assertTrue(names.stream().anyMatch(n -> n.contains("vault_path_")) && names.stream().anyMatch(n -> n.contains("conductor_hall_")),
                    "the vault wing and its hall: " + names);
            h.assertTrue(names.stream().noneMatch(n -> n.contains("rod_tower") || n.contains("weather_chapel") || n.contains("storm_gate")
                    || n.contains("approach_") || n.contains("wing_path")), "no wings and no approach: " + names);
        });
        h.succeed();
    }

    /** The compact storm shrine comes out the same in any chunk order; another seed, another layout. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = BATCH)
    public static void stormCompactIsTheSameInAnyChunkOrder(GameTestHelper h) {
        RuinChecks.deterministic(h, COMPACT, DET_X, COMPACT_Z);
        h.succeed();
    }

    /** The compact core turns as predicted, its altar on the site's middle. */
    @GameTest(template = CoreTests.FLOOR, batch = BATCH)
    public static void stormCompactAltarLandsWherePredicted(GameTestHelper h) {
        RuinChecks.altarWherePredicted(h, COMPACT, GEN_X + 160, COMPACT_Z + 160);
        h.succeed();
    }

    /** Over many seeds every compact storm shrine has its vault, the sigil tablet and its chests. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = BATCH)
    public static void stormCompactStartsAlwaysHaveTheirVault(GameTestHelper h) {
        RuinChecks.manyStarts(h, COMPACT, GEN_X + 200, COMPACT_Z + 200, 64);
        h.succeed();
    }

    /**
     * The fewest of the Storm Titan's {@link StormTitan#ROD_COUNT} rods an arena test on a ruin accepts. The ring finds a
     * spot for every rod on both cores, from any start angle, as stage 2 begins; but the stage change calls its two Storm
     * Wisps right after, 3 to 6 blocks round the titan, and a rod never grows into a creature (a storm point strikes there
     * instead): a wisp in a rod's place as that rod rises takes it. With both wisps in the way 4 rods grow. Each rod is
     * two arena edits, the titan's only ones, so the round trip's minimum follows from this.
     */
    static final int MIN_RODS = 4;

    /** The Storm Titan's rods on the compact core, and its arena restored losslessly. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 400, batch = ARENA_BATCH)
    public static void stormCompactArenaRestoresOnTheRuin(GameTestHelper h) {
        arena(h, COMPACT, ARENA_X, COMPACT_Z);
    }

    /**
     * The Storm Titan on the real storm core: its stage change drives its lightning rods into the ruin's floor (arena edits,
     * none refused), and once it is gone the arena is as before, block for block.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 400, batch = ARENA_BATCH)
    public static void stormArenaRestoresOnTheRuin(GameTestHelper h) {
        arena(h, STORM, ARENA_X, Z);
    }

    private static void arena(GameTestHelper h, RuinChecks.Case c, int x, int z) {
        int settle = 2 + com.celestialascent.boss.CelestialBoss.TRANSITION_TICKS + 30;
        RuinChecks.arenaRoundTrip(h, c, x, z, (level, altar) -> {
            level.getServer().setDifficulty(net.minecraft.world.Difficulty.NORMAL, true);
            StormTitan titan = Titans.STORM_TITAN.get().create(level);
            CompoundTag tag = new CompoundTag();
            tag.putBoolean("IntroDone", true);
            tag.putBoolean("PersistenceRequired", true);
            titan.load(tag);
            titan.moveTo(altar.getX() + 0.5, altar.getY() - 2, altar.getZ() + 7.5, 180, 0);
            titan.setHome(altar);
            level.addFreshEntity(titan);
            return titan;
        }, (helper, boss, target) -> {
            AiRuleTests.idle(boss);
            AiRuleTests.pin(boss, target);
            helper.onEachTick(() -> {
                if (boss.isAlive()) boss.setTarget(target);
            });
            helper.runAfterDelay(2, () -> boss.setHealth(boss.getMaxHealth() * 0.6f)); // stage 2: the rods rise
            helper.runAfterDelay(settle - 4, () -> {
                int rods = boss.arena().positions(StormTitan.RODS).size();
                // At least MIN_RODS of 6: a stage-change wisp in a rod's place as it rises takes that rod.
                helper.assertTrue(rods >= 2 * MIN_RODS, "the rods grew on the ruin's floor: " + rods / 2 + " of " + StormTitan.ROD_COUNT);
            });
        }, settle, 2 * MIN_RODS); // the same rods as edits, two a rod
    }
}

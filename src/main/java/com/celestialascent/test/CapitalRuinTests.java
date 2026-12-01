package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.BossMinion;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.empire.Empire;
import com.celestialascent.empire.EnderColossus;
import com.celestialascent.empire.PylonBlock;
import com.celestialascent.empire.SentinelConstruct;
import com.celestialascent.ruins.RuinPlacer;
import com.celestialascent.ruins.RuinStructure;
import com.celestialascent.ruins.site.CapitalSite;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Difficulty;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * The ruined capital's own GameTests (Ruins 2.0, R-2b): one short test per shared check ({@link RuinChecks}), both its
 * arenas (the Sentinel's plaza on the core's middle, the Colossus's throne hall), and what only the capital has: its three
 * pylons, and the hall's Imperial Barrier, which the Pylon of the Throne's restore must clear.
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class CapitalRuinTests {
    private CapitalRuinTests() {}

    static final String BATCH = "ruins_capital", ARENA_BATCH = "ruins_capital_arena", THRONE_BATCH = "ruins_capital_throne";
    /** Its spots, 500 blocks apart, far from the test grid (the capital's band: X 50000 to 53500, Z 12000). */
    static final int GEN_X = 50000, VAULT_X = 50500, DET_X = 51000, ARENA_X = 51500, THRONE_X = 52000, BARRIER_X = 52500, Z = 12000;

    static final RuinChecks.Case CAPITAL = RuinChecks.Case.of(CapitalSite.SITE, "ruins/capital/vault_gate", "ruined_capital/sigil");

    /**
     * The capital generates: the core first, the skirt after it, both arenas clear (the plaza round the Pylon of the Throne
     * at the core's middle, the throne hall round the Empty Throne), the three pylons standing in the quarter. (The bridges
     * and the vault hang below the floor: the superflat test world has no room for them under its ground; manyStarts and
     * the vault check build them.)
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 300, batch = BATCH)
    public static void capitalGeneratesWithBothArenasClear(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        RuinChecks.generates(h, CAPITAL, GEN_X, Z, names -> h.assertTrue(names.get(0).contains("ruins/capital/core_"), "the core: " + names.get(0)));
        // the three pylons, broken, read from the core's template (a second placement would only cost time)
        StructureStart start = RuinChecks.start(level, CAPITAL, GEN_X, Z);
        Set<PylonBlock.Kind> kinds = EnumSet.noneOf(PylonBlock.Kind.class);
        var template = level.getStructureManager().get(net.minecraft.resources.ResourceLocation.parse(
                com.celestialascent.ruins.RuinAudit.name(RuinStructure.core(start)))).orElseThrow();
        for (var info : template.palettes.get(0).blocks()) {
            if (info.state().getBlock() instanceof PylonBlock) {
                kinds.add(info.state().getValue(PylonBlock.KIND));
                h.assertFalse(info.state().getValue(PylonBlock.RESTORED), "a pylon stands broken");
            }
        }
        CoreTests.eq(h, EnumSet.allOf(PylonBlock.Kind.class), kinds, "the three pylons");
        h.succeed();
    }

    /** The capital's vault: the treasury gate (the sigil tablet), the spiral stair, chambers, chests, guardians that stay. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = BATCH)
    public static void capitalVaultHasChambersChestsTabletsAndGuardians(GameTestHelper h) {
        RuinChecks.vault(h, CAPITAL, VAULT_X, Z);
    }

    /** The capital comes out the same in any chunk order, on hilly land; another seed, another layout. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 300, batch = BATCH)
    public static void capitalIsTheSameInAnyChunkOrder(GameTestHelper h) {
        RuinChecks.deterministic(h, CAPITAL, DET_X, Z);
        h.succeed();
    }

    /** The capital's core turns as predicted, and the Pylon of the Throne lands on the site's middle. */
    @GameTest(template = CoreTests.FLOOR, batch = BATCH)
    public static void capitalPylonLandsWherePredicted(GameTestHelper h) {
        RuinChecks.altarWherePredicted(h, CAPITAL, GEN_X + 160, Z + 160);
        h.succeed();
    }

    /** Over many seeds every capital has its vault, the sigil tablet and its chests. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = BATCH)
    public static void capitalStartsAlwaysHaveTheirVault(GameTestHelper h) {
        RuinChecks.manyStarts(h, CAPITAL, GEN_X + 200, Z + 200, 64);
        h.succeed();
    }

    /**
     * The Imperial Barrier seals the throne hall's gate, and restoring the Pylon of the Throne (its 48-block reach) clears
     * every barrier block of the capital; the other two pylons leave it.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = BATCH)
    public static void capitalThronePylonOpensTheHall(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        // the core alone (the gate, the hall and the pylons are all in it): no skirt, no bridges
        StructureStart whole = RuinChecks.start(level, CAPITAL, BARRIER_X, Z);
        var corePiece = RuinStructure.core(whole);
        StructureStart start = new StructureStart(whole.getStructure(), whole.getChunkPos(), 0,
                new net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer(List.of(corePiece)));
        BoundingBox core = corePiece.getBoundingBox();
        BoundingBox area = new BoundingBox(core.minX() - 2, core.minY() - 20, core.minZ() - 2, core.maxX() + 2, core.maxY() + 8, core.maxZ() + 2);
        RuinChecks.hold(h, area);
        RuinChecks.restore(level, area);
        RuinPlacer.place(level, start);
        List<BlockPos> barriers = new ArrayList<>();
        BlockPos throne = null;
        List<BlockPos> others = new ArrayList<>();
        for (BlockPos p : BlockPos.betweenClosed(core.minX(), core.minY(), core.minZ(), core.maxX(), core.minY() + 14, core.maxZ())) {
            BlockState s = level.getBlockState(p);
            if (s.is(Empire.IMPERIAL_BARRIER.get())) barriers.add(p.immutable());
            if (s.getBlock() instanceof PylonBlock) {
                if (s.getValue(PylonBlock.KIND) == PylonBlock.Kind.THRONE) throne = p.immutable();
                else others.add(p.immutable());
            }
        }
        h.assertTrue(barriers.size() >= 40, "the barrier fills the hall's gate: " + barriers.size());
        h.assertTrue(throne != null && others.size() == 2, "the three pylons");
        for (BlockPos o : others) PylonBlock.restore(level, o, level.getBlockState(o));
        CoreTests.eq(h, barriers.size(), (int) barriers.stream().filter(b -> level.getBlockState(b).is(Empire.IMPERIAL_BARRIER.get())).count(),
                "barrier blocks left after the pylons of craft and trade");
        PylonBlock.restore(level, throne, level.getBlockState(throne));
        CoreTests.eq(h, 0, (int) barriers.stream().filter(b -> level.getBlockState(b).is(Empire.IMPERIAL_BARRIER.get())).count(),
                "barrier blocks left after the Pylon of the Throne");
        // the merchant and the forge the other restores brought
        RuinChecks.restore(level, area);
        h.succeed();
    }

    /**
     * The Sentinel Construct on the real plaza: home at the Pylon of the Throne, its stage change raises its four pylons on
     * the plaza (arena edits on the ruin's blocks, none refused), and once it is gone the arena is as before.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 400, batch = ARENA_BATCH)
    public static void capitalPlazaRestoresAfterTheSentinel(GameTestHelper h) {
        int settle = 2 + CelestialBoss.TRANSITION_TICKS + 20;
        RuinChecks.arenaRoundTrip(h, CAPITAL, CapitalSite.PLAZA, ARENA_X, Z, (level, pylon) -> {
            level.getServer().setDifficulty(Difficulty.NORMAL, true);
            SentinelConstruct boss = Empire.SENTINEL.get().create(level);
            CompoundTag tag = new CompoundTag();
            tag.putBoolean("IntroDone", true);
            tag.putBoolean("PersistenceRequired", true);
            boss.load(tag);
            // where the pylon calls it: three blocks south of the pylon, one over it
            boss.moveTo(pylon.getX() + 0.5, pylon.getY() - 1, pylon.getZ() + 3.5, 180, 0);
            boss.setHome(pylon);
            level.addFreshEntity(boss);
            return boss;
        }, (helper, boss, target) -> {
            AiRuleTests.idle(boss);
            AiRuleTests.pin(boss, target);
            helper.onEachTick(() -> {
                if (boss.isAlive()) boss.setTarget(target);
                for (BossMinion m : boss.minions()) m.discard(); // its drones only fly round; the pylons are what counts
            });
            helper.runAfterDelay(2, () -> boss.setHealth(boss.getMaxHealth() * 0.6f)); // stage 2: the pylons rise
        }, settle, SentinelConstruct.PYLON_COUNT * SentinelConstruct.PYLON_HEIGHT);
    }

    /**
     * The Ender Colossus in the real throne hall as a player finds it (the barrier in its gate cleared by the Pylon of the
     * Throne): home at the Empty Throne, standing where the throne calls it (7 blocks before it), its stage change raises
     * all three of its crystal pillars in the hall (the hall is wide enough for them 10 out round it), guards step out;
     * once it is gone the hall is as before.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 400, batch = THRONE_BATCH)
    public static void capitalThroneHallRestoresAfterTheColossus(GameTestHelper h) {
        int settle = 2 + CelestialBoss.TRANSITION_TICKS + 20;
        RuinChecks.arenaRoundTrip(h, CAPITAL, CapitalSite.THRONE_HALL, THRONE_X, Z, (level, start) -> {
            // the pylon's restore clears every barrier block of the capital
            BoundingBox all = RuinChecks.area(start);
            for (BlockPos p : BlockPos.betweenClosed(all.minX(), all.minY(), all.minZ(), all.maxX(), all.maxY(), all.maxZ())) {
                if (level.getBlockState(p).is(Empire.IMPERIAL_BARRIER.get())) level.setBlock(p, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 2);
            }
        }, (level, throne) -> {
            level.getServer().setDifficulty(Difficulty.NORMAL, true);
            EnderColossus boss = Empire.COLOSSUS.get().create(level);
            CompoundTag tag = new CompoundTag();
            tag.putBoolean("IntroDone", true);
            tag.putBoolean("PersistenceRequired", true);
            boss.load(tag);
            var facing = level.getBlockState(throne).getValue(net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING);
            BlockPos spawn = throne.relative(facing, 7);
            boss.moveTo(spawn.getX() + 0.5, spawn.getY() - 1, spawn.getZ() + 0.5, facing.toYRot() + 180, 0);
            boss.setHome(throne);
            level.addFreshEntity(boss);
            return boss;
        }, (helper, boss, target) -> {
            AiRuleTests.idle(boss);
            AiRuleTests.pin(boss, target);
            helper.onEachTick(() -> {
                if (boss.isAlive()) boss.setTarget(target);
                // its guards and Riftlings stand still: the pillars are what counts (their own edits would be theirs)
                for (SentinelConstruct g : helper.getLevel().getEntitiesOfClass(SentinelConstruct.class, boss.getBoundingBox().inflate(48))) g.setNoAi(true);
                for (BossMinion m : boss.minions()) m.setNoAi(true);
            });
            helper.runAfterDelay(2, () -> boss.setHealth(boss.getMaxHealth() * 0.6f)); // stage 2: the pillars rise
        }, settle, EnderColossus.PILLAR_COUNT * EnderColossus.PILLAR_HEIGHT);
    }

    /**
     * Every piece of every capital (64 seeds, assembled only) stays within 56 blocks of the core's middle (the star gate's
     * zone); the skirt (the land's blending round it, 14 more) is no piece.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = BATCH)
    public static void capitalStaysWithinItsReach(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        var fixed = new RuinChecks.FixedHeight(level.getChunkSource().getGenerator().getBiomeSource(), 70);
        List<String> far = new ArrayList<>();
        int pieces = 0;
        for (long seed = 0; seed < 64; seed++) {
            var chunk = new net.minecraft.world.level.ChunkPos((GEN_X + 300) >> 4, Z >> 4);
            var ctx = new net.minecraft.world.level.levelgen.structure.Structure.GenerationContext(level.registryAccess(), fixed, fixed.getBiomeSource(),
                    level.getChunkSource().randomState(), level.getStructureManager(), 5000 + seed * 104729, chunk, level, b -> true);
            StructureStart start = CAPITAL.ruin(level).startWith(ctx, CAPITAL.holder(level), GEN_X + 300, Z, 69);
            BoundingBox core = RuinStructure.core(start).getBoundingBox();
            int cx = (core.minX() + core.maxX()) / 2, cz = (core.minZ() + core.maxZ()) / 2;
            for (var piece : start.getPieces()) {
                if (piece instanceof com.celestialascent.ruins.RuinSkirtPiece) continue; // the land's blending, no piece of the ruin
                BoundingBox b = piece.getBoundingBox();
                int reach = Math.max(Math.max(cx - b.minX(), b.maxX() - cx), Math.max(cz - b.minZ(), b.maxZ() - cz));
                pieces++;
                if (reach > 56 && far.size() < 6) far.add(seed + ": " + com.celestialascent.ruins.RuinAudit.name(piece).replaceAll(".*/", "") + " " + reach);
            }
        }
        h.assertTrue(pieces > 64 * 8, "pieces looked at: " + pieces);
        CoreTests.eq(h, List.of(), far, "pieces farther than 56 blocks from the core's middle");
        h.succeed();
    }

    /**
     * The capital is rare (a whole island under it), so a master Titansmith sells a map to the nearest one (fix round): one
     * trade at level 5 (6 gold coins and a compass), shown in recipe viewers; its offer comes at once, without a search on
     * the server thread, as an uncharted map whose survey looks for the {@code ruined_capital} tag in the End from the
     * trader's x and z.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 100, batch = BATCH)
    public static void capitalMapIsSoldByMasterTitansmiths(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        com.celestialascent.retrogen.StructureSurvey.clear();
        String key = "filled_map.celestialascent.ruined_capital";
        List<com.celestialascent.economy.Professions.Trade> maps = new ArrayList<>();
        for (var t : com.celestialascent.economy.Professions.trades(com.celestialascent.economy.Professions.TITANSMITH)) {
            var name = t.display().result().get().get(net.minecraft.core.component.DataComponents.ITEM_NAME);
            if (name != null && name.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents tc && tc.getKey().equals(key)) maps.add(t);
        }
        CoreTests.eq(h, 1, maps.size(), "Titansmith trades selling the capital map");
        var trade = maps.get(0);
        CoreTests.eq(h, 5, trade.display().level(), "the map's trade level (master)");
        var villager = net.minecraft.world.entity.EntityType.VILLAGER.create(level);
        villager.moveTo(GEN_X + 4000, -60, Z + 4000);
        long t0 = System.nanoTime();
        var offer = trade.listing().getOffer(villager, level.getRandom());
        double ms = (System.nanoTime() - t0) / 1e6;
        h.assertTrue(ms < 250, "the capital map's offer took " + ms + " ms on the server thread (no search: a loose cap, wall clock)");
        h.assertTrue(offer != null, "an offer (the End has capital cells)");
        ItemStack map = offer.getResult();
        h.assertTrue(map.is(net.minecraft.world.item.Items.FILLED_MAP) && com.celestialascent.titans.ShrineMaps.uncharted(map), "handed out as an uncharted map");
        CompoundTag mark = map.getOrDefault(net.minecraft.core.component.DataComponents.CUSTOM_DATA, net.minecraft.world.item.component.CustomData.EMPTY)
                .copyTag().getCompound("celestialascent_survey");
        CoreTests.eq(h, "celestialascent:ruined_capital minecraft:the_end " + (GEN_X + 4000) + " " + (Z + 4000),
                mark.getString("Tag") + " " + mark.getString("Dim") + " " + mark.getInt("X") + " " + mark.getInt("Z"), "its survey");
        CoreTests.eq(h, 6, offer.getCostA().getCount(), "gold coins");
        h.assertTrue(offer.getCostB().is(net.minecraft.world.item.Items.COMPASS), "and a compass");
        com.celestialascent.retrogen.StructureSurvey.clear();
        h.succeed();
    }

    /**
     * The throne hall never hangs over the void, and no edge is a single hanging layer. On a made-up End island (ground
     * inside an irregular radius, the void beyond), for 64 seeds (each its own core rotation) round sites near the island's
     * edge: every site the search accepts has the island's ground under every column of the hall as the core is really
     * placed (assembled with that seed: the zone turns with the core); without the hall's zone some sites would hang it out
     * over the void. And every floor column of every core has at least two blocks of keel under it.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = BATCH)
    public static void capitalHallStandsOnTheIsland(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        RuinStructure ruin = CAPITAL.ruin(level);
        com.celestialascent.ruins.SiteSearch.Terrain island = new com.celestialascent.ruins.SiteSearch.Terrain() {
            @Override
            public int ground(int x, int z) {
                double a = Math.atan2(z, x), r = 62 + 7 * Math.sin(a * 3) + 4 * Math.cos(a * 5);
                return Math.hypot(x, z) <= r ? 70 + Math.floorMod(x * 7 + z * 13, 3) : -64;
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
                return -64;
            }
        };
        var fixed = new RuinChecks.FixedHeight(level.getChunkSource().getGenerator().getBiomeSource(), 70);
        var template = level.getStructureManager();
        int accepted = 0, overVoidWithoutZone = 0;
        List<String> bad = new ArrayList<>();
        for (long seed = 0; seed < 64; seed++) {
            double a = seed * 2.399963; // a golden angle per seed: chunks all round the island
            int mx = (int) Math.round(Math.cos(a) * 18), mz = (int) Math.round(Math.sin(a) * 18);
            var chunk = new net.minecraft.world.level.ChunkPos(Math.floorDiv(mx, 16), Math.floorDiv(mz, 16));
            var with = com.celestialascent.ruins.SiteSearch.find(island, ruin.site(), chunk.getMiddleBlockX(), chunk.getMiddleBlockZ(), null,
                    ruin.zoneTest(island, seed, chunk));
            var without = com.celestialascent.ruins.SiteSearch.find(island, ruin.site(), chunk.getMiddleBlockX(), chunk.getMiddleBlockZ(), null);
            if (without.isPresent() && hallOverVoid(level, ruin, fixed, island, seed, chunk, without.get()) > 0) overVoidWithoutZone++;
            if (with.isEmpty()) continue;
            accepted++;
            int over = hallOverVoid(level, ruin, fixed, island, seed, chunk, with.get());
            if (over > 0 && bad.size() < 6) bad.add("seed " + seed + ": " + over + " hall columns over the void");
        }
        h.assertTrue(accepted >= 16, "sites accepted near the island's edge: " + accepted);
        h.assertTrue(overVoidWithoutZone > 0, "without the hall's zone some sites hang the hall over the void");
        CoreTests.eq(h, List.of(), bad, "accepted sites whose hall hangs over the void");
        // the keel: every floor column of every core variant has two blocks under it (the ladder down to the vault aside)
        int g = ruin.groundLevel();
        for (String v : List.of("a", "b", "c")) {
            var t = template.get(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "ruins/capital/core_" + v)).orElseThrow();
            java.util.Map<BlockPos, BlockState> blocks = new java.util.HashMap<>();
            for (var info : t.palettes.get(0).blocks()) blocks.put(info.pos(), info.state());
            List<BlockPos> thin = new ArrayList<>();
            for (var e : blocks.entrySet()) {
                BlockPos p = e.getKey();
                if (p.getY() != g || e.getValue().isAir() || e.getValue().is(net.minecraft.world.level.block.Blocks.LADDER)) continue;
                for (int k = 1; k <= 2; k++) {
                    BlockState under = blocks.get(p.below(k));
                    if ((under == null || under.isAir()) && thin.size() < 4) thin.add(p);
                }
            }
            CoreTests.eq(h, List.of(), thin, "core_" + v + ": floor columns with less than two blocks of keel under them");
        }
        h.succeed();
    }

    /**
     * The capital keeps its box off end cities (the merge: {@code avoid} by {@code box_margin}): in the test server's End, the
     * first end city start found from (1000, 1000) on, generated as vanilla does; a box 8 blocks off its east side is kept off
     * by the capital's own avoid (margin 16), and free for a margin of 4 (so the boxes, not the start chunks, decide). And
     * the verdict world generation uses (worked out with the cached site search, cleanup item 2) is the one a fresh
     * assembly gives, and the structure check follows it: for the capital cells round that end city, {@code avoidsAt}
     * equals the box test on a capital assembled anew, and a refused cell has no generation point.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = BATCH)
    public static void capitalKeepsItsBoxOffEndCities(GameTestHelper h) {
        ServerLevel end = h.getLevel().getServer().getLevel(net.minecraft.world.level.Level.END);
        RuinStructure ruin = CAPITAL.ruin(h.getLevel());
        h.assertTrue(ruin.avoidsByBox(), "the capital keeps off end cities by box");
        var sets = end.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.STRUCTURE_SET);
        var cities = sets.get(net.minecraft.resources.ResourceLocation.withDefaultNamespace("end_cities"));
        var spread = (net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement) cities.placement();
        var gen = end.getChunkSource().getGenerator();
        StructureStart city = null;
        for (int k = 0; k < 400 && city == null; k++) {
            var c = spread.getPotentialStructureChunk(end.getSeed(), (3 + k % 20) * spread.spacing(), (3 + k / 20) * spread.spacing());
            for (var e : cities.structures()) {
                var st = e.structure().value().generate(end.registryAccess(), gen, gen.getBiomeSource(), end.getChunkSource().randomState(),
                        end.getStructureManager(), end.getSeed(), c, 0, end, e.structure().value().biomes()::contains);
                if (st.isValid()) city = st;
            }
        }
        h.assertTrue(city != null, "an end city in the test server's End");
        BoundingBox b = city.getBoundingBox();
        BoundingBox beside = new BoundingBox(b.maxX() + 9, b.minY(), b.minZ(), b.maxX() + 48, b.maxY(), b.minZ() + 39);
        var chunk = new net.minecraft.world.level.ChunkPos(beside.getCenter());
        var ctx = new net.minecraft.world.level.levelgen.structure.Structure.GenerationContext(end.registryAccess(), gen, gen.getBiomeSource(),
                end.getChunkSource().randomState(), end.getStructureManager(), end.getSeed(), chunk, end, x -> true);
        h.assertTrue(ruin.avoidsBox(ctx, beside), "8 blocks off an end city's box (" + b + "): kept off");
        var loose = List.of(new RuinStructure.Avoid(net.minecraft.resources.ResourceLocation.withDefaultNamespace("end_cities"), 12, java.util.Optional.of(4)));
        h.assertFalse(RuinStructure.avoidsBox(ctx, loose, beside), "the same box with a margin of 4: free");
        var capitals = (net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement) sets.get(
                net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "ruined_capital")).placement();
        var at = new net.minecraft.world.level.ChunkPos(b.getCenter());
        int gx0 = Math.floorDiv(at.x, capitals.spacing()), gz0 = Math.floorDiv(at.z, capitals.spacing()), sites = 0, refused = 0;
        for (int gx = gx0 - 1; gx <= gx0 + 1; gx++) {
            for (int gz = gz0 - 1; gz <= gz0 + 1; gz++) {
                var cell = capitals.getPotentialStructureChunk(end.getSeed(), gx * capitals.spacing(), gz * capitals.spacing());
                java.util.function.Supplier<net.minecraft.world.level.levelgen.structure.Structure.GenerationContext> fresh = () ->
                        new net.minecraft.world.level.levelgen.structure.Structure.GenerationContext(end.registryAccess(), gen, gen.getBiomeSource(),
                                end.getChunkSource().randomState(), end.getStructureManager(), end.getSeed(), cell, end, ruin.biomes()::contains);
                var site = ruin.site(fresh.get());
                if (site.isEmpty()) continue;
                sites++;
                boolean verdict = ruin.avoidsAt(fresh.get(), site.get());
                var anew = fresh.get();
                StructureStart built = ruin.startWith(anew, CAPITAL.holder(h.getLevel()), site.get().x(), site.get().z(), site.get().y());
                CoreTests.eq(h, ruin.avoidsBox(anew, built.getBoundingBox()), verdict, "the cached box verdict at " + cell + " is a fresh assembly's");
                if (verdict) {
                    refused++;
                    h.assertTrue(ruin.findValidGenerationPoint(fresh.get()).isEmpty(), "a refused cell has no generation point: " + cell);
                }
            }
        }
        com.mojang.logging.LogUtils.getLogger().info("capitalKeepsItsBoxOffEndCities: {} capital sites round the end city, {} refused by box", sites, refused);
        h.succeed();
    }

    /** How many of the throne hall's floor columns, as the core is placed at {@code site} with {@code seed}, lie over the void. */
    private static int hallOverVoid(ServerLevel level, RuinStructure ruin, RuinChecks.FixedHeight fixed, com.celestialascent.ruins.SiteSearch.Terrain island,
                                    long seed, net.minecraft.world.level.ChunkPos chunk, com.celestialascent.ruins.SiteSearch.Site site) {
        var ctx = new net.minecraft.world.level.levelgen.structure.Structure.GenerationContext(level.registryAccess(), fixed, fixed.getBiomeSource(),
                level.getChunkSource().randomState(), level.getStructureManager(), seed, chunk, level, b -> true);
        StructureStart start = ruin.startWith(ctx, CAPITAL.holder(level), site.x(), site.z(), site.y());
        var core = RuinStructure.core(start);
        var t = level.getStructureManager().get(net.minecraft.resources.ResourceLocation.parse(com.celestialascent.ruins.RuinAudit.name(core))).orElseThrow();
        int g = ruin.groundLevel(), over = 0;
        BlockPos throneAt = null;
        for (var info : t.palettes.get(0).blocks()) if (info.state().getBlock() instanceof com.celestialascent.empire.ThroneBlock) throneAt = info.pos();
        for (var info : t.palettes.get(0).blocks()) {
            BlockPos p = info.pos();
            // the hall: its walls and floor, 17 round the throne (the interior 15, the walls 2)
            if (p.getY() != g || info.state().isAir() || Math.abs(p.getX() - throneAt.getX()) > 17 || Math.abs(p.getZ() - throneAt.getZ()) > 17) continue;
            BlockPos w = net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.transform(p, net.minecraft.world.level.block.Mirror.NONE,
                    core.getRotation(), BlockPos.ZERO).offset(core.getPosition());
            if (island.ground(w.getX(), w.getZ()) <= island.bottom()) over++;
        }
        return over;
    }
}

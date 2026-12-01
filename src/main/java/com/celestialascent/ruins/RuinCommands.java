package com.celestialascent.ruins;

import com.celestialascent.CelestialAscent;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.logging.LogUtils;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderSet;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/**
 * Development tools for the ruins (not registered in production):
 * <ul>
 *   <li>{@code /celestialascent ruins stats}: the site checks so far (count, accepted, time per check, refusals);</li>
 *   <li>{@code /celestialascent ruins place <id>}: builds that ruin here, its floor at the ground under you;</li>
 *   <li>{@code /celestialascent ruins find <id> <x> <z>}: locates the nearest one, audits it ({@link RuinAudit});</li>
 *   <li>{@code /celestialascent ruins bench <x> <z> <chunks>}: times generating the chunks (fully) in a square of that
 *       many chunks around (x, z) and logs it (world generation cost);</li>
 *   <li>{@code mapbench <element> <x> <z>}: times the Titansmith's shrine-map offer of a villager at (x, z);</li>
 *   <li>{@code sitebench <id> <x> <z> <cells> [biome_share]}: times the site search alone at the structure cells around (x, z),
 *       optionally with another biome share (the find rate a stricter rule would have); {@code ... <cells> rules <json>}
 *       uses these site rules instead (the {@code "site"} object), for any structure with a random spread set, also one
 *       not converted yet (what rules a new ruin should get). It also counts the cells another set's exclusion zone takes.
 *       A ruin's solid zones are checked too, as its core would be turned; {@code "solid_zones": false} in the given rules
 *       leaves them out;</li>
 *   <li>{@code profile <id> <x> <z> <piece>}: finds the ruin like {@code find}, then logs the land along the line from
 *       the core's middle through the piece whose name contains {@code piece} (a building): per block the height, the top
 *       block, the skirt's wanted height and the piece's floor (is it on its pad, or in a pit?);</li>
 *   <li>{@code placebench <id> <x> <z> <times> [piece]}: times placing the ruin's core (or the piece at that index of
 *       its start: 1 is the skirt), per chunk;</li>
 *   <li>{@code heights <x0> <z0> <x1> <z1>}: logs the land's height (motion blocking, no leaves) over that rectangle, one
 *       row per z (at most 64 x 64; loads the chunks): where a bank or a pit is.</li>
 * </ul>
 */
@EventBusSubscriber(modid = CelestialAscent.MODID)
public final class RuinCommands {
    private RuinCommands() {}

    private static final org.slf4j.Logger LOG = LogUtils.getLogger();

    @SubscribeEvent
    public static void register(RegisterCommandsEvent e) {
        if (net.neoforged.fml.loading.FMLEnvironment.production) return;
        e.getDispatcher().register(Commands.literal("celestialascent").requires(s -> s.hasPermission(2))
                .then(Commands.literal("ruins")
                        .then(Commands.literal("stats").executes(ctx -> say(ctx.getSource(), "site checks: " + SiteSearch.STATS)))
                        .then(Commands.literal("place").then(Commands.argument("id", StringArgumentType.word()).executes(ctx -> {
                            var src = ctx.getSource();
                            ServerLevel level = src.getLevel();
                            var holder = RuinPlacer.structure(level, StringArgumentType.getString(ctx, "id")).orElse(null);
                            if (holder == null || !(holder.value() instanceof RuinStructure ruin)) return say(src, "no such ruin");
                            BlockPos at = BlockPos.containing(src.getPosition());
                            int ground = level.getHeight(Heightmap.Types.OCEAN_FLOOR, at.getX(), at.getZ()) - 1;
                            StructureStart start = ruin.startAt(level, holder, at.getX(), at.getZ(), ground);
                            if (!start.isValid()) return say(src, "the ruin did not assemble");
                            var box = RuinPlacer.place(level, start);
                            return say(src, "placed " + start.getPieces().size() + " pieces in " + box);
                        })))
                        .then(Commands.literal("find").then(Commands.argument("id", StringArgumentType.word())
                                .then(Commands.argument("x", IntegerArgumentType.integer()).then(Commands.argument("z", IntegerArgumentType.integer()).executes(ctx -> {
                                    var src = ctx.getSource();
                                    ServerLevel level = src.getLevel();
                                    var holder = RuinPlacer.structure(level, StringArgumentType.getString(ctx, "id")).orElse(null);
                                    if (holder == null) return say(src, "no such structure");
                                    long t0 = System.nanoTime();
                                    var found = level.getChunkSource().getGenerator().findNearestMapStructure(level, HolderSet.direct(holder),
                                            new BlockPos(IntegerArgumentType.getInteger(ctx, "x"), 100, IntegerArgumentType.getInteger(ctx, "z")), 100, false);
                                    long ms = (System.nanoTime() - t0) / 1_000_000;
                                    if (found == null) return say(src, "none found (" + ms + " ms)");
                                    BlockPos p = found.getFirst();
                                    StructureStart start = level.getChunk(p.getX() >> 4, p.getZ() >> 4, ChunkStatus.STRUCTURE_STARTS).getStartForStructure(holder.value());
                                    String what = start == null ? "?" : start.getPieces().size() + " pieces, core " + RuinAudit.name(start.getPieces().get(0))
                                            + " " + start.getPieces().get(0).getBoundingBox();
                                    if (start != null) {
                                        var box = start.getBoundingBox();
                                        for (int cx = box.minX() >> 4; cx <= box.maxX() >> 4; cx++)
                                            for (int cz = box.minZ() >> 4; cz <= box.maxZ() >> 4; cz++) level.getChunk(cx, cz);
                                        // The ruin's arenas from its site (a capital has two), else one like frost's on the core.
                                        var arenas = com.celestialascent.ruins.site.RuinSites.byStructure(holder.unwrapKey().get().location().getPath())
                                                .map(com.celestialascent.ruins.site.RuinSite::arenas).filter(l -> !l.isEmpty())
                                                .orElse(java.util.List.of(RuinArena.core(15.5, 24.5, 3)));
                                        BlockPos altar = arenas.get(0).findAltar(level, start);
                                        what += "; altar " + (altar == null ? "none" : altar.toShortString()) + "; audit: " + RuinAudit.audit(level, start, arenas);
                                        for (var piece : start.getPieces()) LOG.info("[ruins]   {} {}", RuinAudit.name(piece), piece.getBoundingBox());
                                    }
                                    return say(src, "found " + holder.unwrapKey().get().location() + " at " + p.toShortString() + " in " + ms + " ms: " + what);
                                })))))
                        .then(Commands.literal("column").then(Commands.argument("x", IntegerArgumentType.integer()).then(Commands.argument("z", IntegerArgumentType.integer())
                                .then(Commands.argument("y", IntegerArgumentType.integer()).executes(ctx -> {
                                    var src = ctx.getSource();
                                    ServerLevel level = src.getLevel();
                                    int x = IntegerArgumentType.getInteger(ctx, "x"), z = IntegerArgumentType.getInteger(ctx, "z"), y = IntegerArgumentType.getInteger(ctx, "y");
                                    StringBuilder sb = new StringBuilder("column " + x + " " + z + ":");
                                    for (int yy = y + 4; yy >= y - 8; yy--) {
                                        sb.append(' ').append(yy).append('=').append(net.minecraft.core.registries.BuiltInRegistries.BLOCK
                                                .getKey(level.getBlockState(new BlockPos(x, yy, z)).getBlock()).getPath());
                                    }
                                    return say(src, sb.toString());
                                })))))
                        .then(Commands.literal("profile").then(Commands.argument("id", StringArgumentType.word())
                                .then(Commands.argument("x", IntegerArgumentType.integer()).then(Commands.argument("z", IntegerArgumentType.integer())
                                        .then(Commands.argument("piece", StringArgumentType.word()).executes(ctx -> profile(ctx.getSource(),
                                                StringArgumentType.getString(ctx, "id"), IntegerArgumentType.getInteger(ctx, "x"), IntegerArgumentType.getInteger(ctx, "z"),
                                                StringArgumentType.getString(ctx, "piece"))))))))
                        .then(Commands.literal("mapbench").then(Commands.argument("element", StringArgumentType.word())
                                .then(Commands.argument("x", IntegerArgumentType.integer()).then(Commands.argument("z", IntegerArgumentType.integer()).executes(ctx ->
                                        mapBench(ctx.getSource(), StringArgumentType.getString(ctx, "element"), IntegerArgumentType.getInteger(ctx, "x"),
                                                IntegerArgumentType.getInteger(ctx, "z")))))))
                        .then(Commands.literal("sitebench").then(Commands.argument("id", StringArgumentType.word())
                                .then(Commands.argument("x", IntegerArgumentType.integer()).then(Commands.argument("z", IntegerArgumentType.integer())
                                        .then(Commands.argument("cells", IntegerArgumentType.integer(0, 40)).executes(ctx ->
                                                siteBench(ctx.getSource(), StringArgumentType.getString(ctx, "id"), IntegerArgumentType.getInteger(ctx, "x"),
                                                        IntegerArgumentType.getInteger(ctx, "z"), IntegerArgumentType.getInteger(ctx, "cells"), -1))
                                                .then(Commands.argument("biome_share", com.mojang.brigadier.arguments.FloatArgumentType.floatArg(0, 1)).executes(ctx ->
                                                        siteBench(ctx.getSource(), StringArgumentType.getString(ctx, "id"), IntegerArgumentType.getInteger(ctx, "x"),
                                                                IntegerArgumentType.getInteger(ctx, "z"), IntegerArgumentType.getInteger(ctx, "cells"),
                                                                com.mojang.brigadier.arguments.FloatArgumentType.getFloat(ctx, "biome_share"))))
                                                .then(Commands.literal("rules").then(Commands.argument("json", StringArgumentType.greedyString()).executes(ctx ->
                                                        siteBench(ctx.getSource(), StringArgumentType.getString(ctx, "id"), IntegerArgumentType.getInteger(ctx, "x"),
                                                                IntegerArgumentType.getInteger(ctx, "z"), IntegerArgumentType.getInteger(ctx, "cells"), -1,
                                                                StringArgumentType.getString(ctx, "json"))))))))))
                        .then(Commands.literal("placebench").then(Commands.argument("id", StringArgumentType.word())
                                .then(Commands.argument("x", IntegerArgumentType.integer()).then(Commands.argument("z", IntegerArgumentType.integer())
                                        .then(Commands.argument("times", IntegerArgumentType.integer(1, 50)).executes(ctx ->
                                                placeBench(ctx.getSource(), StringArgumentType.getString(ctx, "id"), IntegerArgumentType.getInteger(ctx, "x"),
                                                        IntegerArgumentType.getInteger(ctx, "z"), IntegerArgumentType.getInteger(ctx, "times"), 0))
                                                .then(Commands.argument("piece", IntegerArgumentType.integer(0, 64)).executes(ctx ->
                                                        placeBench(ctx.getSource(), StringArgumentType.getString(ctx, "id"), IntegerArgumentType.getInteger(ctx, "x"),
                                                                IntegerArgumentType.getInteger(ctx, "z"), IntegerArgumentType.getInteger(ctx, "times"),
                                                                IntegerArgumentType.getInteger(ctx, "piece")))))))))
                        .then(Commands.literal("heights").then(Commands.argument("x0", IntegerArgumentType.integer()).then(Commands.argument("z0", IntegerArgumentType.integer())
                                .then(Commands.argument("x1", IntegerArgumentType.integer()).then(Commands.argument("z1", IntegerArgumentType.integer()).executes(ctx ->
                                        heights(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "x0"), IntegerArgumentType.getInteger(ctx, "z0"),
                                                IntegerArgumentType.getInteger(ctx, "x1"), IntegerArgumentType.getInteger(ctx, "z1"))))))))
                        .then(Commands.literal("bench").then(Commands.argument("x", IntegerArgumentType.integer())
                                .then(Commands.argument("z", IntegerArgumentType.integer()).then(Commands.argument("chunks", IntegerArgumentType.integer(1, 24)).executes(ctx -> {
                                    var src = ctx.getSource();
                                    ServerLevel level = src.getLevel();
                                    int cx = IntegerArgumentType.getInteger(ctx, "x") >> 4, cz = IntegerArgumentType.getInteger(ctx, "z") >> 4;
                                    int n = IntegerArgumentType.getInteger(ctx, "chunks"), half = n / 2;
                                    long t0 = System.nanoTime();
                                    for (int i = -half; i < n - half; i++)
                                        for (int j = -half; j < n - half; j++) level.getChunk(cx + i, cz + j);
                                    double ms = (System.nanoTime() - t0) / 1e6;
                                    String msg = String.format(java.util.Locale.ROOT, "bench %d x %d chunks around %s: %.0f ms (%.1f ms per chunk)",
                                            n, n, new ChunkPos(cx, cz), ms, ms / (n * n));
                                    LOG.info("[ruins] {}", msg);
                                    return say(src, msg);
                                })))))));
    }

    /**
     * The Titansmith's shrine-map trade for {@code element}, offered by a villager standing at (x, z) (not added to the
     * world): how long the offer takes on the server thread, and where its map points.
     */
    private static int mapBench(CommandSourceStack src, String element, int x, int z) {
        ServerLevel level = src.getLevel();
        com.celestialascent.titans.Element e;
        try {
            e = com.celestialascent.titans.Element.valueOf(element.toUpperCase(java.util.Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            return say(src, "no such element");
        }
        var villager = net.minecraft.world.entity.EntityType.VILLAGER.create(level);
        level.getChunk(x >> 4, z >> 4);
        villager.moveTo(x + 0.5, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z + 0.5);
        long t0 = System.nanoTime();
        var offer = com.celestialascent.titans.Titans.shrineMap(e).getOffer(villager, level.getRandom());
        double ms = (System.nanoTime() - t0) / 1e6;
        return say(src, String.format(java.util.Locale.ROOT, "mapbench %s at %d %d: offer in %.1f ms on the server thread, map target %s",
                e.key, x, z, ms, offer == null ? "none" : mapTarget(offer.getResult())));
    }

    /** Where a filled map's first decoration points ("x z"), or "pending" for a map without one yet. */
    public static String mapTarget(net.minecraft.world.item.ItemStack map) {
        var decorations = map.get(net.minecraft.core.component.DataComponents.MAP_DECORATIONS);
        if (decorations == null || decorations.decorations().isEmpty()) return "pending";
        var d = decorations.decorations().values().iterator().next();
        return Math.round(d.x()) + " " + Math.round(d.z());
    }

    /**
     * The site search alone for ruin {@code id} at the potential chunk of every structure cell within {@code cells} cells
     * of (x, z) (the same chunks for every run: the seed decides them): time per check, accepted sites. Uncached.
     */
    /** Whether vanilla's biome check passes at a site's core centre (its floor height): the structure's biomes there. */
    private static boolean centreBiome(ServerLevel level, net.minecraft.world.level.chunk.ChunkGenerator gen, net.minecraft.world.level.levelgen.structure.Structure st,
                                       SiteSearch.Site site) {
        return st.biomes().contains(gen.getBiomeSource().getNoiseBiome(net.minecraft.core.QuartPos.fromBlock(site.x()), net.minecraft.core.QuartPos.fromBlock(site.y()),
                net.minecraft.core.QuartPos.fromBlock(site.z()), level.getChunkSource().randomState().sampler()));
    }

    /**
     * The share of cells with a ruin and the mean distance to the nearest one it gives (a random spread of density
     * share / (spacing x 16)^2: half the spacing over the root of the share); with a fallback in the set, the same for the set.
     */
    private static String distances(net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement p, int found, int all, int setFound) {
        double cell = p.spacing() * 16.0;
        String one = String.format(java.util.Locale.ROOT, "%.1f %% of cells, mean distance %s", 100.0 * found / all,
                found == 0 ? "over " + Math.round(cell / 2 / Math.sqrt(1.0 / all)) : String.valueOf(Math.round(cell / 2 / Math.sqrt(found / (double) all))));
        if (setFound < 0) return one;
        return one + String.format(java.util.Locale.ROOT, "; the whole set: %d sites, %.1f %%, mean distance %s", setFound, 100.0 * setFound / all,
                setFound == 0 ? "-" : String.valueOf(Math.round(cell / 2 / Math.sqrt(setFound / (double) all))));
    }

    private static int siteBench(CommandSourceStack src, String id, int x, int z, int cells, float biomeShare) {
        return siteBench(src, id, x, z, cells, biomeShare, null);
    }

    private static int siteBench(CommandSourceStack src, String id, int x, int z, int cells, float biomeShare, String rulesJson) {
        ServerLevel level = src.getLevel();
        var holder = RuinPlacer.structure(level, id).orElse(null);
        if (holder == null) return say(src, "no such structure");
        var structure = holder.value();
        SiteRules r;
        boolean zones = true;
        if (rulesJson != null) {
            var json = com.google.gson.JsonParser.parseString(rulesJson);
            if (json.isJsonObject() && json.getAsJsonObject().has("solid_zones")) zones = json.getAsJsonObject().get("solid_zones").getAsBoolean();
            var parsed = SiteRules.CODEC.parse(com.mojang.serialization.JsonOps.INSTANCE, com.google.gson.JsonParser.parseString(rulesJson));
            if (parsed.error().isPresent()) return say(src, "bad rules: " + parsed.error().get().message());
            r = parsed.getOrThrow();
        } else if (structure instanceof RuinStructure ruin) {
            r = ruin.site();
        } else {
            return say(src, "no such ruin (give its rules: ... <cells> rules <json>)");
        }
        var set = level.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.STRUCTURE_SET).stream()
                .filter(s -> s.structures().stream().anyMatch(en -> en.structure().value() == structure)).findFirst().orElse(null);
        if (set == null || !(set.placement() instanceof net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement p)) {
            return say(src, "no random spread set");
        }
        var gen = level.getChunkSource().getGenerator();
        var state = level.getChunkSource().getGeneratorState();
        long seed = state.getLevelSeed();
        int sx = Math.floorDiv(x >> 4, p.spacing()), sz = Math.floorDiv(z >> 4, p.spacing());
        SiteSearch.Stats stats = new SiteSearch.Stats();
        int excluded = 0, foundFree = 0, avoided = 0, offBiome = 0, setFree = 0;
        // R-2a fix round: the other ruins of the same set (a fallback), each with its own rules; vanilla tries them in turn
        java.util.List<RuinStructure> others = set.structures().stream().map(en -> en.structure().value())
                .filter(st -> st != structure && st instanceof RuinStructure).map(st -> (RuinStructure) st).toList();
        if (biomeShare >= 0) { // what-if: the same rules with another biome share (find rate)
            r = new SiteRules(r.searchRadius(), r.searchStep(), r.coreRadius(), r.sampleStep(), r.maxSpread(), r.outerRadius(), r.maxOuterRise(),
                    r.maxOuterDrop(), r.water(), r.level(), biomeShare, r.minY(), r.maxY(), r.fixedY(), r.voids(), r.open(), r.highGround());
        }
        long t0 = System.nanoTime();
        for (int i = -cells; i <= cells; i++) {
            for (int j = -cells; j <= cells; j++) {
                ChunkPos c = p.getPotentialStructureChunk(seed, (sx + i) * p.spacing(), (sz + j) * p.spacing());
                boolean free = p.isStructureChunk(state, c.x, c.z);
                if (!free) excluded++; // another set's exclusion zone takes this cell
                var ctx = new net.minecraft.world.level.levelgen.structure.Structure.GenerationContext(level.registryAccess(), gen, gen.getBiomeSource(),
                        level.getChunkSource().randomState(), level.getStructureManager(), seed, c, level, structure.biomes()::contains);
                SiteSearch.Terrain terrain = SiteSearch.terrain(ctx);
                SiteRules rules = r;
                // a ruin's solid zones (the capital's throne hall) with the rules given or its own, turned as its core would be
                // (given rules with "solid_zones": false leave them out: the find rate as it was before the zones)
                java.util.function.Predicate<SiteSearch.Site> also = structure instanceof RuinStructure ruin && !ruin.solidZones().isEmpty() && zones
                        ? s -> RuinStructure.zonesSolid(terrain, rules, ruin.solidZones(), s, RuinStructure.predictedRotation(seed, c)) : s -> true;
                var found = SiteSearch.find(terrain, r, c.getMiddleBlockX(), c.getMiddleBlockZ(), stats, also);
                // vanilla's own biome check at the core's centre (Structure.isValidBiome), which the site search does not make
                boolean site = found.isPresent() && centreBiome(level, gen, structure, found.get());
                if (found.isPresent() && !site) offBiome++;
                // a ruin's own "avoid" sets (R-2a) take a site as another set's exclusion zone takes a cell
                if (site && free && structure instanceof RuinStructure rs && rs.avoidsAt(ctx, found.get())) {
                    avoided++;
                    free = false;
                }
                if (site && free) foundFree++;
                boolean any = site && free;
                for (RuinStructure o : any || !free ? java.util.List.<RuinStructure>of() : others) {
                    var octx = new net.minecraft.world.level.levelgen.structure.Structure.GenerationContext(level.registryAccess(), gen, gen.getBiomeSource(),
                            level.getChunkSource().randomState(), level.getStructureManager(), seed, c, level, o.biomes()::contains);
                    SiteSearch.Terrain oterrain = SiteSearch.terrain(octx);
                    var of = SiteSearch.find(oterrain, o.site(), c.getMiddleBlockX(), c.getMiddleBlockZ(), null, o.zoneTest(oterrain, seed, c));
                    if (of.isPresent() && centreBiome(level, gen, o, of.get()) && !o.avoidsAt(octx, of.get())) any = true;
                }
                if (any) setFree++;
            }
        }
        double ms = (System.nanoTime() - t0) / 1e6;
        int all = (2 * cells + 1) * (2 * cells + 1);
        return say(src, String.format(java.util.Locale.ROOT, "sitebench %s in %s (biome share %.2f, void %s)%s: %.0f ms in all; %s; %d of %d cells excluded by another set, %d sites in the others (%d more kept off an avoided set, %d off biome at the centre); %s",
                id, level.dimension().location(), r.biomeShare(), r.voids().ignore() ? "ignore" : "drop", rulesJson != null ? " with given rules" : "", ms, stats,
                excluded, all, foundFree, avoided, offBiome, distances(p, foundFree, all, others.isEmpty() ? -1 : setFree)));
    }

    /**
     * Places the core of ruin {@code id} (centred on (x, z), at the generator's ground there), or the piece at index
     * {@code index} of its start (1: the skirt), into each chunk it covers, {@code times} times after a first placement
     * that loads the chunks (and does the skirt's cutting): the time per chunk the piece costs.
     */
    private static int placeBench(CommandSourceStack src, String id, int x, int z, int times, int index) {
        ServerLevel level = src.getLevel();
        var holder = RuinPlacer.structure(level, id).orElse(null);
        if (holder == null || !(holder.value() instanceof RuinStructure ruin)) return say(src, "no such ruin");
        var gen = level.getChunkSource().getGenerator();
        int ground = gen.getFirstOccupiedHeight(x, z, Heightmap.Types.OCEAN_FLOOR_WG, level, level.getChunkSource().randomState());
        StructureStart start = ruin.startAt(level, holder, x, z, ground);
        if (!start.isValid()) return say(src, "the ruin did not assemble");
        if (index >= start.getPieces().size()) return say(src, "the start has only " + start.getPieces().size() + " pieces");
        var core = start.getPieces().get(index);
        var box = core.getBoundingBox();
        java.util.List<ChunkPos> chunks = new java.util.ArrayList<>();
        for (int cx = box.minX() >> 4; cx <= box.maxX() >> 4; cx++)
            for (int cz = box.minZ() >> 4; cz <= box.maxZ() >> 4; cz++) {
                level.getChunk(cx, cz);
                chunks.add(new ChunkPos(cx, cz));
            }
        long total = 0;
        for (int n = 0; n <= times; n++) {
            long t0 = System.nanoTime();
            for (ChunkPos cp : chunks) {
                var chunkBox = new net.minecraft.world.level.levelgen.structure.BoundingBox(cp.getMinBlockX(), level.getMinBuildHeight(), cp.getMinBlockZ(),
                        cp.getMaxBlockX(), level.getMaxBuildHeight() - 1, cp.getMaxBlockZ());
                core.postProcess(level, level.structureManager(), gen, level.getRandom(), chunkBox, cp, box.getCenter());
            }
            if (n > 0) total += System.nanoTime() - t0;
        }
        double perChunk = total / 1e6 / times / chunks.size();
        return say(src, String.format(java.util.Locale.ROOT, "placebench %s %s %s: %d chunks, %.2f ms per chunk (%d runs)",
                id, index == 0 ? "core" : "piece " + index, RuinAudit.name(core), chunks.size(), perChunk, times));
    }

    /** The land's heights over a rectangle, a row per z, logged (see the class comment). */
    private static int heights(CommandSourceStack src, int x0, int z0, int x1, int z1) {
        ServerLevel level = src.getLevel();
        int ax = Math.min(x0, x1), bx = Math.min(Math.max(x0, x1), ax + 63), az = Math.min(z0, z1), bz = Math.min(Math.max(z0, z1), az + 63);
        StringBuilder sb = new StringBuilder(String.format(java.util.Locale.ROOT, "heights x %d..%d (columns), z %d..%d (rows):", ax, bx, az, bz));
        for (int z = az; z <= bz; z++) {
            sb.append(String.format(java.util.Locale.ROOT, "%n  %6d:", z));
            for (int x = ax; x <= bx; x++) {
                level.getChunk(x >> 4, z >> 4);
                sb.append(String.format(java.util.Locale.ROOT, " %3d", level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z)));
            }
        }
        LOG.info("[ruins] {}", sb);
        return say(src, "heights logged");
    }

    /** The land along the line from the core's middle through a piece and 16 blocks beyond it (see the class comment). */
    private static int profile(CommandSourceStack src, String id, int x, int z, String name) {
        ServerLevel level = src.getLevel();
        var holder = RuinPlacer.structure(level, id).orElse(null);
        if (holder == null) return say(src, "no such structure");
        var found = level.getChunkSource().getGenerator().findNearestMapStructure(level, HolderSet.direct(holder), new BlockPos(x, 100, z), 100, false);
        if (found == null) return say(src, "none found");
        BlockPos at = found.getFirst();
        StructureStart start = level.getChunk(at.getX() >> 4, at.getZ() >> 4, ChunkStatus.STRUCTURE_STARTS).getStartForStructure(holder.value());
        if (start == null || start.getPieces().isEmpty()) return say(src, "no start");
        var box = start.getBoundingBox();
        for (int cx = box.minX() >> 4; cx <= box.maxX() >> 4; cx++)
            for (int cz = box.minZ() >> 4; cz <= box.maxZ() >> 4; cz++) level.getChunk(cx, cz);
        var piece = start.getPieces().stream().filter(p -> RuinAudit.name(p).contains(name)).findFirst().orElse(null);
        var skirt = RuinStructure.skirtOf(start);
        if (piece == null || skirt == null) return say(src, "no piece " + name + " or no skirt");
        var core = start.getPieces().get(0).getBoundingBox().getCenter();
        var b = piece.getBoundingBox();
        double px = b.getCenter().getX() + 0.5, pz = b.getCenter().getZ() + 0.5, dx = px - core.getX(), dz = pz - core.getZ(), len = Math.hypot(dx, dz);
        StringBuilder sb = new StringBuilder("profile " + RuinAudit.name(piece) + " " + b + " (floor " + b.minY() + ", its pad's height "
                + (b.minY() + 1) + "), core floor " + start.getPieces().get(0).getBoundingBox().minY() + ":");
        // Four lines out of the piece's middle: toward the core, away from it, and to either side (heights, top blocks).
        double[][] dirs = {{-dx / len, -dz / len}, {dx / len, dz / len}, {-dz / len, dx / len}, {dz / len, -dx / len}};
        String[] names = {"to core", "away", "left", "right"};
        for (int d = 0; d < 4; d++) {
            sb.append(String.format(java.util.Locale.ROOT, "%n  %-8s", names[d]));
            for (int k = 0; k <= 22; k += 2) {
                int qx = (int) Math.floor(px + dirs[d][0] * k), qz = (int) Math.floor(pz + dirs[d][1] * k);
                int h = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, qx, qz);
                String top = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(level.getBlockState(new BlockPos(qx, h - 1, qz)).getBlock()).getPath();
                sb.append(String.format(java.util.Locale.ROOT, " %d:%d%s", k, h, top.contains("snow") || top.contains("grass") || top.contains("dirt")
                        || top.equals("stone") ? "" : "*"));
            }
        }
        LOG.info("[ruins] {}", sb);
        return say(src, "profile logged for " + RuinAudit.name(piece));
    }

    private static int say(CommandSourceStack src, String msg) {
        LOG.info("[ruins] {}", msg);
        src.sendSuccess(() -> Component.literal(msg), false);
        return 1;
    }
}

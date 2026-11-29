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
 *       optionally with another biome share (the find rate a stricter rule would have);</li>
 *   <li>{@code placebench <id> <x> <z> <times>}: times placing the ruin's core, per chunk.</li>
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
                                        BlockPos altar = RuinAudit.findAltar(level, start.getPieces().get(0).getBoundingBox());
                                        what += "; altar " + (altar == null ? "none" : altar.toShortString()) + "; audit: " + RuinAudit.audit(level, start, altar);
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
                                                                com.mojang.brigadier.arguments.FloatArgumentType.getFloat(ctx, "biome_share")))))))))
                        .then(Commands.literal("placebench").then(Commands.argument("id", StringArgumentType.word())
                                .then(Commands.argument("x", IntegerArgumentType.integer()).then(Commands.argument("z", IntegerArgumentType.integer())
                                        .then(Commands.argument("times", IntegerArgumentType.integer(1, 50)).executes(ctx ->
                                                placeBench(ctx.getSource(), StringArgumentType.getString(ctx, "id"), IntegerArgumentType.getInteger(ctx, "x"),
                                                        IntegerArgumentType.getInteger(ctx, "z"), IntegerArgumentType.getInteger(ctx, "times"))))))))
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
    private static int siteBench(CommandSourceStack src, String id, int x, int z, int cells, float biomeShare) {
        ServerLevel level = src.getLevel();
        var holder = RuinPlacer.structure(level, id).orElse(null);
        if (holder == null || !(holder.value() instanceof RuinStructure ruin)) return say(src, "no such ruin");
        var set = level.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.STRUCTURE_SET).stream()
                .filter(s -> s.structures().stream().anyMatch(en -> en.structure().value() == ruin)).findFirst().orElse(null);
        if (set == null || !(set.placement() instanceof net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement p)) {
            return say(src, "no random spread set");
        }
        var gen = level.getChunkSource().getGenerator();
        long seed = level.getChunkSource().getGeneratorState().getLevelSeed();
        int sx = Math.floorDiv(x >> 4, p.spacing()), sz = Math.floorDiv(z >> 4, p.spacing());
        SiteSearch.Stats stats = new SiteSearch.Stats();
        SiteRules r = ruin.site();
        if (biomeShare >= 0) { // what-if: the same rules with another biome share (find rate)
            r = new SiteRules(r.searchRadius(), r.searchStep(), r.coreRadius(), r.sampleStep(), r.maxSpread(), r.outerRadius(), r.maxOuterRise(),
                    r.maxOuterDrop(), r.water(), r.level(), biomeShare, r.minY(), r.maxY(), r.fixedY());
        }
        long t0 = System.nanoTime();
        for (int i = -cells; i <= cells; i++) {
            for (int j = -cells; j <= cells; j++) {
                ChunkPos c = p.getPotentialStructureChunk(seed, (sx + i) * p.spacing(), (sz + j) * p.spacing());
                var ctx = new net.minecraft.world.level.levelgen.structure.Structure.GenerationContext(level.registryAccess(), gen, gen.getBiomeSource(),
                        level.getChunkSource().randomState(), level.getStructureManager(), seed, c, level, ruin.biomes()::contains);
                SiteSearch.find(SiteSearch.terrain(ctx), r, c.getMiddleBlockX(), c.getMiddleBlockZ(), stats);
            }
        }
        double ms = (System.nanoTime() - t0) / 1e6;
        return say(src, String.format(java.util.Locale.ROOT, "sitebench %s (biome share %.2f): %.0f ms in all; %s", id, r.biomeShare(), ms, stats));
    }

    /**
     * Places the core of ruin {@code id} (centred on (x, z), at the generator's ground there) into each chunk it covers,
     * {@code times} times after a first placement that loads the chunks: the time per chunk the core piece costs.
     */
    private static int placeBench(CommandSourceStack src, String id, int x, int z, int times) {
        ServerLevel level = src.getLevel();
        var holder = RuinPlacer.structure(level, id).orElse(null);
        if (holder == null || !(holder.value() instanceof RuinStructure ruin)) return say(src, "no such ruin");
        var gen = level.getChunkSource().getGenerator();
        int ground = gen.getFirstOccupiedHeight(x, z, Heightmap.Types.OCEAN_FLOOR_WG, level, level.getChunkSource().randomState());
        StructureStart start = ruin.startAt(level, holder, x, z, ground);
        if (!start.isValid()) return say(src, "the ruin did not assemble");
        var core = start.getPieces().get(0);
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
        return say(src, String.format(java.util.Locale.ROOT, "placebench %s core %s: %d chunks, %.2f ms per chunk (%d runs)",
                id, RuinAudit.name(core), chunks.size(), perChunk, times));
    }

    private static int say(CommandSourceStack src, String msg) {
        LOG.info("[ruins] {}", msg);
        src.sendSuccess(() -> Component.literal(msg), false);
        return 1;
    }
}

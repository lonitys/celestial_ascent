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
 *       many chunks around (x, z) and logs it (world generation cost).</li>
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
                                        BlockPos altar = null;
                                        var core = start.getPieces().get(0).getBoundingBox();
                                        var altarBlock = com.celestialascent.titans.Titans.ALTARS.get(com.celestialascent.titans.Element.FROST).get();
                                        for (BlockPos q : BlockPos.betweenClosed(core.minX(), core.minY(), core.minZ(), core.maxX(), core.minY() + 6, core.maxZ())) {
                                            if (level.getBlockState(q).is(altarBlock)) {
                                                altar = q.immutable();
                                                break;
                                            }
                                        }
                                        what += "; audit: " + RuinAudit.audit(level, start, altar);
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

    private static int say(CommandSourceStack src, String msg) {
        LOG.info("[ruins] {}", msg);
        src.sendSuccess(() -> Component.literal(msg), false);
        return 1;
    }
}

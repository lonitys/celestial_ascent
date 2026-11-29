package com.celestialascent.titans;

import com.celestialascent.CelestialAscent;
import com.celestialascent.retrogen.StructureSurvey;
import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.saveddata.maps.MapDecorationTypes;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import java.util.List;
import java.util.Optional;

/**
 * The Titansmith's shrine maps, without stalling the server. Finding the nearest shrine can take seconds (the ruins' site
 * search, chunks to generate), so the trade hands out the map at once and a {@link StructureSurvey} finds its target over
 * the next ticks: until then the map is <em>uncharted</em> (a filled map without a map id, marked in its custom data,
 * with a lore line). When the survey is done the map in the villager's offer is charted in place; copies already traded
 * are charted in their holder's inventory (checked every second), and an offer whose villager was reloaded meanwhile is
 * charted when a player next talks to the villager. The map's biome preview is sampled off the server thread too.
 */
@EventBusSubscriber(modid = CelestialAscent.MODID)
public final class ShrineMaps {
    private ShrineMaps() {}

    private static final org.slf4j.Logger LOG = LogUtils.getLogger();

    /**
     * The custom data key of an uncharted map: {Tag, Dim, X, Y, Z} of its survey, and {TX, TY, TZ} of its target once the
     * survey found it (a map that knows its target is charted there, never by a new survey: after a restart the shrine it
     * found is referenced already, and a new walk would skip it).
     */
    static final String MARK = "celestialascent_survey";

    /**
     * The map for a trade at {@code origin} in {@code level}: charted if the survey for it is done, uncharted (charted
     * later) while it runs, or null if it is done and found nothing (no trade, as vanilla does).
     */
    public static ItemStack offer(ServerLevel level, TagKey<Structure> tag, BlockPos origin, Component name) {
        StructureSurvey.Survey survey = StructureSurvey.request(level, tag, origin, true);
        if (survey.done() && survey.result().isEmpty()) return null;
        if (survey.done() && preview(level, survey.result().get()).isDone()) return charted(level, survey.result().get(), name);
        ItemStack map = new ItemStack(Items.FILLED_MAP);
        map.set(DataComponents.ITEM_NAME, name);
        map.set(DataComponents.LORE, new ItemLore(List.of(Component.translatable("filled_map.celestialascent.uncharted"))));
        CompoundTag mark = new CompoundTag();
        mark.putString("Tag", tag.location().toString());
        mark.putString("Dim", level.dimension().location().toString());
        mark.putInt("X", origin.getX());
        mark.putInt("Y", origin.getY());
        mark.putInt("Z", origin.getZ());
        CompoundTag root = new CompoundTag();
        root.put(MARK, mark);
        map.set(DataComponents.CUSTOM_DATA, CustomData.of(root));
        survey.whenDone(found -> chart(map, level, found));
        return map;
    }

    /** The maps' scale (as vanilla's explorer maps): 1 pixel for 4 blocks. */
    static final byte SCALE = 2;

    /** Biome previews (watery or not, 128 x 128 samples) per dimension and map centre, computed off the server thread. */
    private static final java.util.Map<String, java.util.concurrent.CompletableFuture<boolean[]>> PREVIEWS = new java.util.concurrent.ConcurrentHashMap<>();
    /** When (server tick) a preview failed: maps charted meanwhile go without it, and it is tried again after {@link #RETRY_TICKS}. */
    private static final java.util.Map<String, Integer> FAILED_AT = new java.util.concurrent.ConcurrentHashMap<>();
    /** A failed preview is sampled again this long after it failed (a minute), not kept failed until the server restarts. */
    static final int RETRY_TICKS = 1200;

    /** The centre a map made at (x, z) gets (MapItemSavedData's grid). */
    static int centre(int c) {
        int size = 128 * (1 << SCALE);
        return Mth.floor((c + 64.0) / size) * size + size / 2 - 64;
    }

    /**
     * The biome preview of the map around {@code target}: which of its 128 x 128 samples are watery (vanilla's
     * renderBiomePreviewMap reads 16 384 biomes on the server thread, a tenth of a second and more; here the generator's
     * biome source answers on the background executor).
     */
    static java.util.concurrent.CompletableFuture<boolean[]> preview(ServerLevel level, BlockPos target) {
        int cx = centre(target.getX()), cz = centre(target.getZ());
        String key = previewKey(level, target);
        var old = PREVIEWS.get(key);
        int now = level.getServer().getTickCount();
        if (old != null && failed(old) && now - FAILED_AT.getOrDefault(key, now) >= RETRY_TICKS) { // failed a while ago: try again
            PREVIEWS.remove(key, old);
            FAILED_AT.remove(key);
        }
        return PREVIEWS.computeIfAbsent(key, k -> {
            var source = level.getChunkSource().getGenerator().getBiomeSource();
            var sampler = level.getChunkSource().randomState().sampler();
            return java.util.concurrent.CompletableFuture.supplyAsync(() -> {
                int step = 1 << SCALE, x0 = cx / step - 64, z0 = cz / step - 64;
                boolean[] watery = new boolean[128 * 128];
                for (int z = 0; z < 128; z++) {
                    for (int x = 0; x < 128; x++) {
                        var biome = source.getNoiseBiome(net.minecraft.core.QuartPos.fromBlock((x0 + x) * step), 0,
                                net.minecraft.core.QuartPos.fromBlock((z0 + z) * step), sampler);
                        watery[z * 128 + x] = biome.is(net.minecraft.tags.BiomeTags.WATER_ON_MAP_OUTLINES);
                    }
                }
                return watery;
            }, net.minecraft.Util.backgroundExecutor()).exceptionally(ex -> {
                LOG.warn("[ruins] a shrine map's biome preview failed; the map is charted without it (tried again in a minute)", ex);
                FAILED_AT.put(k, now);
                return null;
            });
        });
    }

    /** Whether a finished preview failed (it threw, or came back empty). */
    private static boolean failed(java.util.concurrent.CompletableFuture<boolean[]> f) {
        return f.isDone() && (f.isCompletedExceptionally() || f.getNow(null) == null);
    }

    private static String previewKey(ServerLevel level, BlockPos target) {
        return level.dimension().location() + "|" + centre(target.getX()) + "|" + centre(target.getZ());
    }

    /** Sets the biome preview future for a target's map (tests: a preview that failed just now). */
    public static void previewForTest(ServerLevel level, BlockPos target, java.util.concurrent.CompletableFuture<boolean[]> preview) {
        previewForTest(level, target, preview, 0);
    }

    /** Sets the biome preview future for a target's map, as if it had failed {@code failedTicksAgo} ago (tests: the retry). */
    public static void previewForTest(ServerLevel level, BlockPos target, java.util.concurrent.CompletableFuture<boolean[]> preview, int failedTicksAgo) {
        String key = previewKey(level, target);
        FAILED_AT.remove(key);
        if (preview == null) {
            PREVIEWS.remove(key);
            return;
        }
        PREVIEWS.put(key, preview);
        if (failed(preview)) FAILED_AT.put(key, level.getServer().getTickCount() - failedTicksAgo);
    }

    /** The preview a map of this target would use now (tests). */
    public static java.util.concurrent.CompletableFuture<boolean[]> previewNowForTest(ServerLevel level, BlockPos target) {
        return preview(level, target);
    }

    /** Draws a biome preview onto a map's data: vanilla's renderBiomePreviewMap, from samples taken beforehand. */
    static void drawPreview(MapItemSavedData data, boolean[] watery) {
        for (int x = 1; x < 127; x++) {
            for (int z = 1; z < 127; z++) {
                int around = 0;
                for (int dx = -1; dx < 2; dx++) {
                    for (int dz = -1; dz < 2; dz++) {
                        if ((dx != 0 || dz != 0) && watery[(z + dz) * 128 + x + dx]) around++;
                    }
                }
                net.minecraft.world.level.material.MapColor.Brightness brightness = net.minecraft.world.level.material.MapColor.Brightness.LOWEST;
                net.minecraft.world.level.material.MapColor color = net.minecraft.world.level.material.MapColor.NONE;
                if (watery[z * 128 + x]) {
                    color = net.minecraft.world.level.material.MapColor.COLOR_ORANGE;
                    if (around > 7 && z % 2 == 0) {
                        switch ((x + (int) (Mth.sin(z + 0.0F) * 7.0F)) / 8 % 5) {
                            case 0, 4 -> brightness = net.minecraft.world.level.material.MapColor.Brightness.LOW;
                            case 1, 3 -> brightness = net.minecraft.world.level.material.MapColor.Brightness.NORMAL;
                            case 2 -> brightness = net.minecraft.world.level.material.MapColor.Brightness.HIGH;
                            default -> { }
                        }
                    } else if (around > 7) {
                        color = net.minecraft.world.level.material.MapColor.NONE;
                    } else if (around > 5) {
                        brightness = net.minecraft.world.level.material.MapColor.Brightness.NORMAL;
                    } else if (around > 1) {
                        brightness = net.minecraft.world.level.material.MapColor.Brightness.LOW;
                    }
                } else if (around > 0) {
                    color = net.minecraft.world.level.material.MapColor.COLOR_BROWN;
                    brightness = around > 3 ? net.minecraft.world.level.material.MapColor.Brightness.NORMAL : net.minecraft.world.level.material.MapColor.Brightness.LOWEST;
                }
                if (color != net.minecraft.world.level.material.MapColor.NONE) data.setColor(x, z, color.getPackedId(brightness));
            }
        }
    }

    /**
     * A charted shrine map: centred on the target, the biome preview drawn (from {@link #preview}, which must be done),
     * a red cross on the arena. Cheap on the server thread.
     */
    public static ItemStack charted(ServerLevel level, BlockPos target, Component name) {
        long t0 = System.nanoTime();
        ItemStack map = MapItem.create(level, target.getX(), target.getZ(), SCALE, true, true);
        MapItemSavedData data = MapItem.getSavedData(map, level);
        var preview = preview(level, target);
        boolean[] watery = preview.isDone() && !preview.isCompletedExceptionally() ? preview.getNow(null) : null;
        if (data != null && watery != null) drawPreview(data, watery);
        MapItemSavedData.addTargetDecoration(map, target, "+", MapDecorationTypes.RED_X);
        map.set(DataComponents.ITEM_NAME, name);
        LOG.debug("[ruins] charted a shrine map at {} in {} ms", target.toShortString(), (System.nanoTime() - t0) / 1_000_000);
        return map;
    }

    /** Whether a stack is an uncharted shrine map. */
    public static boolean uncharted(ItemStack stack) {
        if (!stack.is(Items.FILLED_MAP)) return false;
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data != null && data.contains(MARK);
    }

    /** Charts an uncharted map in place with a survey's result (or marks it as finding nothing). */
    public static void chart(ItemStack stack, ServerLevel level, Optional<BlockPos> found) {
        if (!uncharted(stack)) return;
        if (found.isEmpty()) {
            stack.set(DataComponents.LORE, new ItemLore(List.of(Component.translatable("filled_map.celestialascent.nothing"))));
            stack.remove(DataComponents.CUSTOM_DATA);
            return;
        }
        // The target goes into the map's mark at once: whatever happens before it is charted, it keeps this target.
        CustomData.update(DataComponents.CUSTOM_DATA, stack, root -> {
            CompoundTag mark = root.getCompound(MARK);
            mark.putInt("TX", found.get().getX());
            mark.putInt("TY", found.get().getY());
            mark.putInt("TZ", found.get().getZ());
            root.put(MARK, mark);
        });
        var preview = preview(level, found.get());
        if (!preview.isDone()) { // the biome preview is still being sampled: chart it once it is (or failed), on the server thread
            preview.whenCompleteAsync((r, ex) -> chart(stack, level, found), level.getServer());
            return;
        }
        ItemStack made = charted(level, found.get(), stack.getOrDefault(DataComponents.ITEM_NAME, Component.empty()));
        stack.set(DataComponents.MAP_ID, made.get(DataComponents.MAP_ID));
        stack.set(DataComponents.MAP_DECORATIONS, made.get(DataComponents.MAP_DECORATIONS));
        stack.remove(DataComponents.LORE);
        stack.remove(DataComponents.CUSTOM_DATA);
    }

    /**
     * Charts {@code stack} now if it knows its target or its survey is done, else makes sure the survey runs and charts it
     * when done. A mark that does not parse (a map made by hand, broken data) is ignored.
     */
    public static void resolve(ItemStack stack, ServerLevel any) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null) return;
        CompoundTag mark = data.copyTag().getCompound(MARK);
        ResourceLocation dim = ResourceLocation.tryParse(mark.getString("Dim")), tagId = ResourceLocation.tryParse(mark.getString("Tag"));
        if (dim == null || tagId == null) return;
        ServerLevel level = any.getServer().getLevel(ResourceKey.create(Registries.DIMENSION, dim));
        if (level == null) return;
        if (mark.contains("TX")) {
            chart(stack, level, Optional.of(new BlockPos(mark.getInt("TX"), mark.getInt("TY"), mark.getInt("TZ"))));
            return;
        }
        TagKey<Structure> tag = TagKey.create(Registries.STRUCTURE, tagId);
        BlockPos origin = new BlockPos(mark.getInt("X"), mark.getInt("Y"), mark.getInt("Z"));
        StructureSurvey.Survey survey = StructureSurvey.request(level, tag, origin, true);
        if (survey.done()) chart(stack, level, survey.result());
    }

    /** Every second: uncharted maps a player carries are charted once their survey is done. */
    @SubscribeEvent
    public static void playerTick(PlayerTickEvent.Post e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || p.tickCount % 20 != 0) return;
        var inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            if (uncharted(s)) resolve(s, p.serverLevel());
        }
        if (uncharted(p.containerMenu.getCarried())) resolve(p.containerMenu.getCarried(), p.serverLevel());
    }

    /** Talking to a villager: its uncharted map offers (from before a reload) get charted or their survey restarted. */
    @SubscribeEvent
    public static void interact(PlayerInteractEvent.EntityInteract e) {
        if (!(e.getTarget() instanceof AbstractVillager v) || !(e.getLevel() instanceof ServerLevel sl)) return;
        for (MerchantOffer offer : v.getOffers()) {
            if (uncharted(offer.getResult())) resolve(offer.getResult(), sl);
        }
    }

    @SubscribeEvent
    public static void stopping(net.neoforged.neoforge.event.server.ServerStoppingEvent e) {
        PREVIEWS.clear();
        FAILED_AT.clear();
    }

    /** The level a shrine of {@code e} is searched in, and where from (the Nether's coordinates for magma). */
    static Optional<ServerLevel> levelFor(ServerLevel here, Element e) {
        return Optional.ofNullable(e == Element.MAGMA ? here.getServer().getLevel(Level.NETHER) : here);
    }
}

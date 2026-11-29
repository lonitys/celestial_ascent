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
 * charted when a player next talks to the villager.
 */
@EventBusSubscriber(modid = CelestialAscent.MODID)
public final class ShrineMaps {
    private ShrineMaps() {}

    private static final org.slf4j.Logger LOG = LogUtils.getLogger();

    /** The custom data key of an uncharted map: {Tag, Dim, X, Y, Z} of its survey. */
    static final String MARK = "celestialascent_survey";

    /**
     * The map for a trade at {@code origin} in {@code level}: charted if the survey for it is done, uncharted (charted
     * later) while it runs, or null if it is done and found nothing (no trade, as vanilla does).
     */
    public static ItemStack offer(ServerLevel level, TagKey<Structure> tag, BlockPos origin, Component name) {
        StructureSurvey.Survey survey = StructureSurvey.request(level, tag, origin, true);
        if (survey.done()) return survey.result().map(target -> charted(level, target, name)).orElse(null);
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

    /** A charted shrine map: centred on the target, the biome preview drawn, a red cross on the arena. */
    static ItemStack charted(ServerLevel level, BlockPos target, Component name) {
        long t0 = System.nanoTime();
        ItemStack map = MapItem.create(level, target.getX(), target.getZ(), (byte) 2, true, true);
        MapItem.renderBiomePreviewMap(level, map);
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
        ItemStack made = charted(level, found.get(), stack.getOrDefault(DataComponents.ITEM_NAME, Component.empty()));
        stack.set(DataComponents.MAP_ID, made.get(DataComponents.MAP_ID));
        stack.set(DataComponents.MAP_DECORATIONS, made.get(DataComponents.MAP_DECORATIONS));
        stack.remove(DataComponents.LORE);
        stack.remove(DataComponents.CUSTOM_DATA);
    }

    /** Charts {@code stack} now if its survey is done, else makes sure the survey runs and charts it when done. */
    static void resolve(ItemStack stack, ServerLevel any) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null) return;
        CompoundTag mark = data.copyTag().getCompound(MARK);
        ServerLevel level = any.getServer().getLevel(ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(mark.getString("Dim"))));
        if (level == null) return;
        TagKey<Structure> tag = TagKey.create(Registries.STRUCTURE, ResourceLocation.parse(mark.getString("Tag")));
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

    /** The level a shrine of {@code e} is searched in, and where from (the Nether's coordinates for magma). */
    static Optional<ServerLevel> levelFor(ServerLevel here, Element e) {
        return Optional.ofNullable(e == Element.MAGMA ? here.getServer().getLevel(Level.NETHER) : here);
    }
}

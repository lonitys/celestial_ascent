package com.celestialascent.evolution.build;

import com.celestialascent.CelestialAscent;
import com.celestialascent.evolution.Stages;
import com.celestialascent.evolution.perk.Perks;
import com.celestialascent.evolution.socket.Sockets;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.AnvilUpdateEvent;
import net.neoforged.neoforge.event.GrindstoneEvent;

/**
 * The vanilla paths that would lose a piece's socketed splitters, its perks or its stage (decision C.11, answer Q7). The
 * crafting grid's repair builds a new stack that keeps only curses, so it never takes a piece above stage I or one with
 * perks or sockets ({@link #repairable}, which the gear's isRepairable reads). An anvil consumes its right-hand item, so a
 * socketed one is refused there; renaming, with the right slot empty, stays. A grindstone combining two pieces consumes the
 * bottom one and, with a piece the crafting repair refuses, repairs nothing: such a bottom piece is refused (a top one is
 * vanilla's own refusal through isRepairable); a piece alone keeps every component when its enchantments come off.
 * Smithing needs no guard: the mod's armour is trimmable, but a trim copies the piece with every component
 * (SmithingTrimRecipe.assemble), and the netherite upgrade takes diamond gear.
 */
@EventBusSubscriber(modid = CelestialAscent.MODID)
public final class BuildGuards {
    private BuildGuards() {}

    /** Whether the crafting grid may repair this stack: not above stage I, no perks, no sockets. */
    public static boolean repairable(ItemStack s) {
        return Stages.stage(s) <= 1 && !Perks.has(s) && !Sockets.has(s);
    }

    @SubscribeEvent
    public static void anvil(AnvilUpdateEvent e) {
        if (Sockets.has(e.getRight())) e.setCanceled(true);
    }

    /**
     * A grindstone combining two pieces consumes the bottom one, and repairs nothing with a piece the crafting repair
     * refuses (GrindstoneMenu.mergeItems): such a bottom piece (above stage I, perks, sockets) is refused.
     */
    @SubscribeEvent
    public static void grindstone(GrindstoneEvent.OnPlaceItem e) {
        if (!e.getTopItem().isEmpty() && !e.getBottomItem().isEmpty() && !repairable(e.getBottomItem())) e.setCanceled(true);
    }
}

package com.celestialascent.evolution.build;

import com.celestialascent.CelestialAscent;
import com.celestialascent.evolution.Stages;
import com.celestialascent.evolution.perk.Perks;
import com.celestialascent.evolution.socket.Sockets;
import com.celestialascent.titans.Titans;
import com.celestialascent.weapons.CelestialWeapon;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.AnvilUpdateEvent;
import net.neoforged.neoforge.event.GrindstoneEvent;

/**
 * The vanilla paths that would lose a piece's socketed splitters, its perks or its stage (decision C.11, answer Q7). The
 * crafting grid's repair builds a new stack that keeps only curses, so it never takes a piece above stage I, an infused one
 * or one with resonance, perks or sockets ({@link #repairable}, which the gear's isRepairable reads). An anvil consumes its
 * right-hand item, so a socketed one is refused there, and an evolved bow or crossbow, which wears as made at a station, so
 * the anvil would merge two of them; renaming, with the right slot empty, stays. A grindstone combining two pieces consumes the
 * bottom one and, with a piece the crafting repair refuses, repairs nothing: such a bottom piece is refused (a top one is
 * vanilla's own refusal through isRepairable); a piece alone keeps every component when its enchantments come off.
 * Smithing needs no guard: the mod's armour is trimmable, but a trim copies the piece with every component
 * (SmithingTrimRecipe.assemble), and the netherite upgrade takes diamond gear.
 */
@EventBusSubscriber(modid = CelestialAscent.MODID)
public final class BuildGuards {
    private BuildGuards() {}

    /** Whether the crafting grid may repair this stack: not above stage I, no resonance, no element, no perks, no sockets. */
    public static boolean repairable(ItemStack s) {
        return Stages.stage(s) <= 1 && Stages.resonance(s) == 0 && !s.has(Titans.ELEMENT.get()) && !Perks.has(s) && !Sockets.has(s);
    }

    /** The right-hand item is used up: refused with sockets; a bow or crossbow also above stage I or with perks. */
    @SubscribeEvent
    public static void anvil(AnvilUpdateEvent e) {
        ItemStack right = e.getRight();
        CelestialWeapon w = CelestialWeapon.of(right);
        boolean evolved = w != null && w.kind().ranged() && (Stages.stage(right) > 1 || Perks.has(right));
        if (evolved || Sockets.has(right)) e.setCanceled(true);
    }

    /**
     * A grindstone combining two pieces consumes the bottom one, and repairs nothing with a piece the crafting repair
     * refuses (GrindstoneMenu.mergeItems): such a bottom piece (above stage I, infused, resonance, perks, sockets) is refused.
     */
    @SubscribeEvent
    public static void grindstone(GrindstoneEvent.OnPlaceItem e) {
        if (!e.getTopItem().isEmpty() && !e.getBottomItem().isEmpty() && !repairable(e.getBottomItem())) e.setCanceled(true);
    }
}

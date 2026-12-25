package com.celestialascent.compat.jei;

import com.celestialascent.client.StationScreen;
import mezz.jei.api.gui.handlers.IGuiContainerHandler;
import net.minecraft.client.renderer.Rect2i;

import java.util.List;

/**
 * A station screen's areas outside its panel (the tabs above it, the Evolve tab's card beside it) and its refusal box while
 * it shows, which JEI's overlays keep off (its centred search bar would lie over a box below the panel).
 */
final class StationGuiHandler implements IGuiContainerHandler<StationScreen> {
    @Override
    public List<Rect2i> getGuiExtraAreas(StationScreen screen) {
        return screen.extraAreas();
    }
}

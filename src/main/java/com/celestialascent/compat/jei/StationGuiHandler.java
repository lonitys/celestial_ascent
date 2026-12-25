package com.celestialascent.compat.jei;

import com.celestialascent.client.StationScreen;
import mezz.jei.api.gui.handlers.IGuiContainerHandler;
import net.minecraft.client.renderer.Rect2i;

import java.util.List;

/**
 * A station screen's areas outside its panel (the tabs above it, the Evolve tab's card beside it), which JEI's grids beside
 * the panel keep off. The screen's refusal box is none of them: JEI hands these areas to those grids alone, and places its
 * centred search bar (a non-default option) from the panel's rectangle without them.
 */
final class StationGuiHandler implements IGuiContainerHandler<StationScreen> {
    @Override
    public List<Rect2i> getGuiExtraAreas(StationScreen screen) {
        return screen.extraAreas();
    }
}

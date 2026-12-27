package com.celestialascent.evolution.perk;

import com.celestialascent.evolution.build.Hooks;

/** What a perk does (its kind's class implements the hooks it needs; evolution.build.Parts maps each PerkId to one). */
public interface Perk extends Hooks {
    /** A perk that does nothing beyond what the table declares (an item modifier, or nothing yet). */
    Perk NONE = new Perk() {};
}

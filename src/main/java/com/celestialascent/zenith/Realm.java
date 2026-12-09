package com.celestialascent.zenith;

import net.minecraft.core.Direction;
import net.minecraft.util.StringRepresentable;

/**
 * The First Ascendant's four realms (B3a decision E), one per phase in this order, each with its gate on the throne's rim
 * (decision C: south Elements, east Ender, north Stars, west Void), its lamp's colour and its card's key.
 */
public enum Realm implements StringRepresentable {
    ELEMENTS("elements", 0x4FC3F7, Direction.SOUTH),
    ENDER("ender", 0x3DDC97, Direction.EAST),
    STARS("stars", 0xFFF2C0, Direction.NORTH),
    VOID("void", 0x9A5CFF, Direction.WEST);

    private final String key;
    private final int colour;
    private final Direction gate;

    Realm(String key, int colour, Direction gate) {
        this.key = key;
        this.colour = colour;
        this.gate = gate;
    }

    public String key() {
        return key;
    }

    /** The realm's colour (its lamp, its echoes' tint, its gem): 0xRRGGBB. */
    public int colour() {
        return colour;
    }

    /** The side of the rim its gate stands on. */
    public Direction gate() {
        return gate;
    }

    /** The realm of a phase 0 to 3 (the boss's stage index); a later phase keeps the Void's. */
    public static Realm byPhase(int phase) {
        Realm[] all = values();
        return all[Math.max(0, Math.min(all.length - 1, phase))];
    }

    @Override
    public String getSerializedName() {
        return key;
    }
}

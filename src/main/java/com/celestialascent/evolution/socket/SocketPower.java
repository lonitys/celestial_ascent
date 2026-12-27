package com.celestialascent.evolution.socket;

import com.celestialascent.evolution.build.Hooks;

/** What a socket power does (its side's class implements the hooks it needs; evolution.build.Parts maps each PowerId to one). */
public interface SocketPower extends Hooks {
    /** A power that does nothing beyond what the table declares (its modifiers, or nothing yet). */
    SocketPower NONE = new SocketPower() {};
}

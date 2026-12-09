package com.celestialascent.boss;

import net.minecraft.world.entity.LivingEntity;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * One damage-over-time clock per boss (B1, rule R3; B3a decision E4e, moved from the Void Sovereign's private dotStrike
 * unchanged): a pulse on a victim is passed over, with nothing of strike, when a pulse of any source of that boss landed on
 * it less than {@link #gate()} ticks ago. Only a pulse that landed counts; one swallowed by the victim's damage immunity
 * or refused leaves the gate open. Vanilla's immunity alone would not do: it swallows only hits less than 10 ticks after
 * the last, so two sources would land two a second. Server side only; not saved (after a reload one pulse may come a
 * little early).
 */
public final class DotGate {
    private final int gate;
    /** The game time a pulse last landed on each victim, by UUID, pruned as it goes. */
    private final Map<UUID, Long> hits = new HashMap<>();

    public DotGate(int gate) {
        this.gate = gate;
    }

    public int gate() {
        return gate;
    }

    /** One pulse of {@code damage} on {@code e} from {@code boss} as a hazard (CelestialBoss.strikeHazard); whether it landed. */
    public boolean strike(CelestialBoss boss, LivingEntity e, float damage) {
        long now = boss.level().getGameTime();
        hits.values().removeIf(t -> now - t >= gate);
        if (hits.containsKey(e.getUUID())) return false;
        if (!boss.strikeHazard(e, damage)) return false;
        hits.put(e.getUUID(), now);
        return true;
    }
}

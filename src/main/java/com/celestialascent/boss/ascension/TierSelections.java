package com.celestialascent.boss.ascension;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * The tier each player has selected at one summoning block (B2a spec §2), saved with the block ({@link #KEY}). The
 * default is tier I, which is not stored. What a player may summon is clamped to what they have unlocked when they
 * summon ({@link AscensionAltar#selected(TierSelections, net.minecraft.world.entity.player.Player,
 * net.minecraft.resources.ResourceLocation)}), so a selection never outlives a lost tier.
 */
public final class TierSelections {
    /** The block entity's NBT key. */
    public static final String KEY = "AscensionTiers";

    private final Map<UUID, Integer> chosen = new HashMap<>();

    /** This player's selection (1 to 5; 1 for none). */
    public int get(UUID player) {
        return chosen.getOrDefault(player, 1);
    }

    /** Selects a tier for a player (clamped to V; I or less clears it). */
    public void set(UUID player, int tier) {
        if (tier <= 1) chosen.remove(player);
        else chosen.put(player, Math.min(tier, AscensionTier.MAX));
    }

    public void save(CompoundTag tag) {
        if (chosen.isEmpty()) return;
        ListTag list = new ListTag();
        chosen.forEach((id, t) -> {
            CompoundTag e = new CompoundTag();
            e.putUUID("Player", id);
            e.putInt("Tier", t);
            list.add(e);
        });
        tag.put(KEY, list);
    }

    public void load(CompoundTag tag) {
        chosen.clear();
        for (Tag t : tag.getList(KEY, Tag.TAG_COMPOUND)) {
            CompoundTag e = (CompoundTag) t;
            if (e.hasUUID("Player")) set(e.getUUID("Player"), e.getInt("Tier"));
        }
    }
}

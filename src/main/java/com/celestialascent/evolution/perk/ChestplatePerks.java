package com.celestialascent.evolution.perk;

import com.celestialascent.armor.PlayerStamps;
import com.celestialascent.evolution.build.Build;
import com.celestialascent.evolution.build.BuildStamps;
import com.celestialascent.evolution.build.Hit;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingKnockBackEvent;

import java.util.ArrayDeque;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * The chestplate's perks (spec §3.2; decisions E, B.8).
 *
 * <p>Padding and Unbending's health are the table's item modifiers, so Padding is not in this map. The damage bonuses
 * are shares of the build's percentage sum (melee hits and arrows alike; at most +30 % against a boss or a player), and
 * Lifesteal, of melee hits alone, is a share of the build's lifesteal (at most 5 % of the damage dealt to either). Bulwark cuts a
 * boss's knockback and its pushes (SafePush's victim factor). Second Skin is a player-level absorption room with its barrier.
 */
public final class ChestplatePerks {
    private ChestplatePerks() {}

    /** Battle Lust: each wearer's last kill (a respawn forgets it). */
    private static final BuildStamps LUST = new BuildStamps();
    /** Second Skin: each wearer's last barrier, its cooldown (a PlayerStamps: it may outlive a death). */
    private static final PlayerStamps SKIN = new PlayerStamps();
    /**
     * Bloodrush: each wearer's last kills (game times, oldest first, at most BLOODRUSH_MAX). These are a list of stamps:
     * like PlayerStamps, a time later than now (another world's clock) counts as none, and Build.onForget clears them at
     * logout and at respawn.
     */
    private static final Map<UUID, ArrayDeque<Long>> KILLS = new HashMap<>();

    static {
        Build.onForget(KILLS::remove);
    }

    /** The chestplate's perks that have a behaviour, for evolution.build.Parts. */
    public static Map<PerkId, Perk> perks() {
        Map<PerkId, Perk> m = new EnumMap<>(PerkId.class);
        m.put(PerkId.BATTLE_LUST, new Perk() {
            @Override
            public void kill(ServerPlayer p, LivingEntity victim, int n) {
                LUST.stamp(p, p.level().getGameTime());
            }

            @Override
            public float percent(ServerPlayer p, LivingEntity target, Hit hit, int n) {
                return LUST.within(p, p.level().getGameTime(), PerkValues.BATTLE_LUST_TICKS) ? PerkValues.BATTLE_LUST : 0;
            }
        });
        m.put(PerkId.LIFESTEAL, new Perk() {
            @Override
            public float lifesteal(ServerPlayer p, LivingEntity target, Hit hit, int n) {
                return hit.melee() ? PerkValues.LIFESTEAL : 0;
            }
        });
        m.put(PerkId.BULWARK, new Perk() {
            @Override
            public void knockback(ServerPlayer p, LivingKnockBackEvent e, boolean byBoss, int n) {
                if (byBoss) e.setStrength(e.getStrength() * (1 - PerkValues.BULWARK));
            }

            @Override
            public double pushFactor(ServerPlayer p, int n) {
                return 1 - PerkValues.BULWARK;
            }
        });
        m.put(PerkId.BLOODRUSH, new Perk() {
            @Override
            public void kill(ServerPlayer p, LivingEntity victim, int n) {
                bloodrushKill(p, p.level().getGameTime());
            }

            @Override
            public float percent(ServerPlayer p, LivingEntity target, Hit hit, int n) {
                return PerkValues.BLOODRUSH * bloodrushKills(p, p.level().getGameTime());
            }
        });
        m.put(PerkId.SECOND_SKIN, new Perk() {
            @Override
            public void playerModifiers(ServerPlayer p, int n, Build.Modifiers out) {
                out.add(Attributes.MAX_ABSORPTION, PerkId.SECOND_SKIN.key() + "_absorption", PerkValues.SECOND_SKIN,
                        AttributeModifier.Operation.ADD_VALUE);
            }

            @Override
            public void tick(ServerPlayer p, int n) {
                secondSkin(p);
            }
        });
        m.put(PerkId.TITAN_HEART, new Perk() {
            @Override
            public float percent(ServerPlayer p, LivingEntity target, Hit hit, int n) {
                return p.getHealth() > PerkValues.TITAN_HEART_ABOVE * p.getMaxHealth() ? PerkValues.TITAN_HEART : 0;
            }
        });
        m.put(PerkId.UNBENDING, new Perk() {
            @Override
            public void preDamage(ServerPlayer p, LivingDamageEvent.Pre e, int n) {
                unbending(p, e);
            }
        });
        return m;
    }

    /** Bloodrush: a kill at {@code now}; kills older than BLOODRUSH_TICKS (or of a later clock) go, the oldest beyond BLOODRUSH_MAX too. */
    private static void bloodrushKill(ServerPlayer p, long now) {
        ArrayDeque<Long> kills = KILLS.computeIfAbsent(p.getUUID(), u -> new ArrayDeque<>());
        kills.removeIf(t -> t > now || now - t >= PerkValues.BLOODRUSH_TICKS);
        kills.addLast(now);
        while (kills.size() > PerkValues.BLOODRUSH_MAX) kills.removeFirst();
    }

    /** Bloodrush: the kills that count at {@code now}, within BLOODRUSH_TICKS and none of a later clock, at most BLOODRUSH_MAX. */
    private static int bloodrushKills(ServerPlayer p, long now) {
        ArrayDeque<Long> kills = KILLS.get(p.getUUID());
        if (kills == null) return 0;
        int n = 0;
        for (long t : kills) if (t <= now && now - t < PerkValues.BLOODRUSH_TICKS) n++;
        return Math.min(PerkValues.BLOODRUSH_MAX, n);
    }

    /**
     * Second Skin: every {@link PerkValues#SECOND_SKIN_EVERY} ticks the wearer's absorption becomes at least
     * {@link PerkValues#SECOND_SKIN}; more (a golden apple's) stays. The barrier waits for its room: the build's
     * MAX_ABSORPTION modifier comes with the player sync, which ArmorSets' tick runs before this one, so a tick without
     * that room (none yet) never spends the cooldown on a barrier the room would cut to nothing. The first tick with it
     * gives the barrier.
     */
    private static void secondSkin(ServerPlayer p) {
        if (p.getMaxAbsorption() + 1.0E-4f < PerkValues.SECOND_SKIN) return;
        long now = p.level().getGameTime();
        if (!SKIN.ready(p, now, PerkValues.SECOND_SKIN_EVERY)) return;
        SKIN.stamp(p, now);
        if (p.getAbsorptionAmount() < PerkValues.SECOND_SKIN) p.setAbsorptionAmount(PerkValues.SECOND_SKIN);
    }

    /**
     * Unbending: a hit that takes more than {@link PerkValues#UNBENDING_HEAVY} of the wearer's max health after armour,
     * enchantments and Resistance (LivingDamageEvent.Pre, before absorption and the LOWEST safety nets) deals
     * {@link PerkValues#UNBENDING} less. The fixed costs and damage that bypasses invulnerability pass, as through every
     * player defence.
     */
    private static void unbending(ServerPlayer p, LivingDamageEvent.Pre e) {
        DamageSource src = e.getSource();
        if (src.is(DamageTypeTags.BYPASSES_INVULNERABILITY) || src.is(DamageTypeTags.BYPASSES_EFFECTS)) return;
        if (e.getNewDamage() > PerkValues.UNBENDING_HEAVY * p.getMaxHealth()) e.setNewDamage(e.getNewDamage() * (1 - PerkValues.UNBENDING));
    }
}

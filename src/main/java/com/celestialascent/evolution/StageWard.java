package com.celestialascent.evolution;

import com.celestialascent.CelestialAscent;
import com.celestialascent.armor.ArmorSets;
import com.celestialascent.armor.CelestialArmorItem;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

/**
 * The stage ward: every armour piece a player wears at stage IV or V takes {@link StageValues#ward} off the player's
 * incoming damage, the pieces' shares summed (a full set: 8 % at IV, 16 % at V). Vanilla caps armour at 30 and toughness
 * at 20, which every full set reaches by stage III, so the armour stages IV and V add cannot make a full set tougher; the
 * ward has no cap. At NORMAL priority: after the one-shot cap (HIGH), so it cuts the capped hit as the armour abilities
 * do, and before the listeners at LOW and LOWEST. Damage that bypasses invulnerability (the void, /kill) is left alone,
 * and so are the costs that pass every defence ({@code #minecraft:bypasses_effects}, which vanilla's Resistance and
 * Protection let through too: the Zenith fall rescue's and the Void realm's fifth of the max health, starving).
 * It is no attribute, so the boss gear score (which scores stage I copies anyway) never counts it.
 */
@EventBusSubscriber(modid = CelestialAscent.MODID)
public final class StageWard {
    private StageWard() {}

    /** The share of incoming damage the armour pieces an entity wears take off: 0 to 0.16. */
    public static double ward(LivingEntity e) {
        double sum = 0;
        for (ItemStack s : ArmorSets.pieces(e)) {
            if (s.getItem() instanceof CelestialArmorItem) sum += StageValues.ward(Stages.stage(s));
        }
        return sum;
    }

    @SubscribeEvent(priority = EventPriority.NORMAL)
    public static void onIncomingDamage(LivingIncomingDamageEvent e) {
        if (!(e.getEntity() instanceof Player p) || p.level().isClientSide()) return;
        if (e.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY) || e.getSource().is(DamageTypeTags.BYPASSES_EFFECTS)) return;
        double ward = ward(p);
        if (ward > 0) e.setAmount((float) (e.getAmount() * (1 - ward)));
    }
}

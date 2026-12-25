package com.celestialascent.evolution;

import com.celestialascent.CelestialAscent;
import com.celestialascent.armor.ArmorSets;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.evolution.build.SideHits;
import com.celestialascent.weapons.CelestialWeapon;
import com.celestialascent.weapons.Enchants;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;

import java.util.ArrayList;
import java.util.List;

/**
 * Resonance: fighting fills it. Monsters give a third of their health to the player who killed them, a boss half of its
 * health to everyone at the fight; the worn armour and the weapon in the main hand resonate (multitools also from ores).
 * Once full, the next stage is completed at a station ({@link EvolutionCosts}).
 */
@EventBusSubscriber(modid = CelestialAscent.MODID)
public final class Resonance {
    private Resonance() {}

    /** Resonance a multitool gains per ore block mined. */
    public static final int ORE_RESONANCE = 2;

    /** Resonance a kill is worth: bosses half their (true) health, the dragon 300, monsters a third of theirs. */
    public static int worth(LivingEntity victim) {
        // With the preset's and the gear scaling's health on purpose: a longer fight pays more, about the same per minute.
        if (victim instanceof CelestialBoss boss) return (int) (boss.effectiveMaxHealth() / 2);
        if (victim instanceof EnderDragon) return 300;
        if (victim instanceof Enemy) return Mth.ceil(victim.getMaxHealth() / 3f);
        return 0;
    }

    /** Adds resonance to every worn piece that can still grow. Returns the pieces that just became ready. */
    public static List<ItemStack> addResonance(Player p, int amount) {
        List<ItemStack> ready = new ArrayList<>();
        if (amount <= 0) return ready;
        for (ItemStack s : ArmorSets.pieces(p)) {
            if (resonate(s, amount, p.level())) ready.add(s);
        }
        return ready;
    }

    /**
     * Adds resonance to one evolving stack, up to what its next stage needs; the Resonance enchantment adds 25% per level.
     * True if the stack just became ready to evolve.
     */
    public static boolean resonate(ItemStack s, int amount, Level level) {
        if (amount <= 0 || !Stages.evolves(s) || Stages.stage(s) >= Stages.MAX_STAGE) return false;
        int need = Stages.required(s), before = Stages.resonance(s);
        if (before >= need) return false;
        int gained = Math.round(amount * Enchants.resonanceFactor(s, level));
        int after = Math.min(need, before + gained);
        s.set(Stages.RESONANCE.get(), after);
        return after >= need;
    }

    /** Resonance for a held weapon or tool; tells the player when it is full. */
    public static void resonateHeld(ServerPlayer p, ItemStack s, int amount) {
        if (resonate(s, amount, p.level())) announceFull(p, s);
    }

    private static void announceFull(ServerPlayer p, ItemStack s) {
        ItemStack at = EvolutionCosts.stationFor(s);
        Component station = at == null ? Component.empty() : at.getHoverName();
        p.sendSystemMessage(Component.translatable("message.celestialascent.resonance_full", s.getHoverName(), station).withStyle(ChatFormatting.LIGHT_PURPLE));
        p.level().playSound(null, p.blockPosition(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 1f, 1.2f);
    }

    @SubscribeEvent
    public static void onKill(LivingDeathEvent e) {
        LivingEntity victim = e.getEntity();
        if (victim.level().isClientSide) return;
        if (victim instanceof CelestialBoss b && b.diesWithParent()) return; // a guard dying with its boss: no reward
        int worth = worth(victim);
        if (worth <= 0) return;
        List<ServerPlayer> earners = new ArrayList<>();
        if (victim instanceof CelestialBoss || victim instanceof EnderDragon) {
            // Everyone at the fight resonates, not only the one who landed the last hit.
            earners.addAll(victim.level().getEntitiesOfClass(ServerPlayer.class, victim.getBoundingBox().inflate(64), pl -> pl.isAlive() && !pl.isSpectator()));
        } else if (e.getSource().getEntity() instanceof ServerPlayer killer) {
            earners.add(killer);
        }
        boolean boss = victim instanceof CelestialBoss || victim instanceof EnderDragon;
        for (ServerPlayer p : earners) {
            for (ItemStack s : addResonance(p, worth)) announceFull(p, s);
            // The weapon in the main hand: the one that landed the kill (a side hit of its build too, which names no direct
            // entity), or for bosses whatever each player fights with.
            ItemStack held = p.getMainHandItem();
            boolean landed = e.getSource().getDirectEntity() == p || SideHits.is(e.getSource());
            if (held.getItem() instanceof CelestialWeapon && (boss || landed)) resonateHeld(p, held, worth);
        }
    }
}

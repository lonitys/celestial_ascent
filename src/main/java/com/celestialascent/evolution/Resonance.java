package com.celestialascent.evolution;

import com.celestialascent.CelestialAscent;
import com.celestialascent.armor.ArmorSets;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.evolution.build.SideHits;
import com.celestialascent.weapons.CelestialWeapon;
import com.celestialascent.weapons.Enchants;
import com.celestialascent.weapons.ranged.Shot;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Resonance: fighting fills it. Monsters give a third of their health to the player who killed them, a boss half of its
 * health to everyone at the fight; the worn armour and the weapon in the main hand resonate, or for an arrow's kill, and for
 * whatever that arrow set off ({@link #byArrow}), the bow it came from ({@link #weaponOf}) (multitools also from ores).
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

    /** The arrow that set off what hurts right now ({@link #byArrow}), or null. */
    private static @Nullable AbstractArrow calling;

    /**
     * Runs {@code hits}, what {@code arrow} sets off besides its own hit (a falling star, Storm's arc, a burst of its bow's
     * build): what they kill is the arrow's kill and feeds its bow, whichever way they hurt, a side hit ({@link SideHits}) or
     * magic. With null they are the player's own, as a sword's are, also inside another arrow's.
     *
     * <p>Every part of a build runs inside this already when an arrow's hit or kill calls it (BuildEvents: afterHit and kill),
     * a perk's as a socket power's, so none calls it itself. Only what comes later than the hit does: {@link #keeping}.
     */
    public static void byArrow(@Nullable AbstractArrow arrow, Runnable hits) {
        AbstractArrow outer = calling;
        calling = arrow;
        try {
            hits.run();
        } finally {
            calling = outer;
        }
    }

    /**
     * {@code later}, what the hit under way sets off some ticks after it (Scheduler.later), as the kill of the same arrow, if it
     * is one's hit, as it would be now.
     */
    public static Runnable keeping(Runnable later) {
        AbstractArrow arrow = calling;
        return () -> byArrow(arrow, later);
    }

    /**
     * The arrow of ours whose kill it is, or null: the one that hit, or the one that set off what killed, if its own shooter
     * did (what they set off may make another player kill something).
     */
    private static @Nullable AbstractArrow arrowOf(DamageSource src) {
        AbstractArrow shot = Shot.arrow(src);
        return shot != null ? shot : calling != null && calling.getOwner() == src.getEntity() ? calling : null;
    }

    /**
     * The bow or crossbow {@code arrow} came from, in {@code p}'s main hand, off hand or inventory; empty when it is there no
     * more. The very stack it left ({@link Shot#stack}), as long as that lies where it was. A click in the inventory or a
     * reload makes another stack of it: then the one that is the arrow's copy of it in item, element, stage and enchantments
     * (durability and resonance change while it flies) and has the least resonance not below the copy's, as a weapon only
     * gains; of several equal ones the first in that order.
     */
    static ItemStack weaponOf(ServerPlayer p, AbstractArrow arrow) {
        ItemStack left = Shot.stack(arrow), copy = Shot.weapon(arrow), best = ItemStack.EMPTY;
        List<ItemStack> all = new ArrayList<>(List.of(p.getMainHandItem(), p.getOffhandItem()));
        all.addAll(p.getInventory().items);
        for (ItemStack s : all) {
            if (s.isEmpty()) continue;
            if (s == left) return s;
            if (likeCopy(s, copy) && (best.isEmpty() || Stages.resonance(s) < Stages.resonance(best))) best = s;
        }
        return best;
    }

    private static boolean likeCopy(ItemStack s, ItemStack copy) {
        return ItemStack.isSameItem(s, copy) && CelestialWeapon.element(s) == CelestialWeapon.element(copy) && Stages.stage(s) == Stages.stage(copy)
                && s.getEnchantments().equals(copy.getEnchantments()) && Stages.resonance(s) >= Stages.resonance(copy);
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
        AbstractArrow arrow = boss ? null : arrowOf(e.getSource());
        for (ServerPlayer p : earners) {
            for (ItemStack s : addResonance(p, worth)) announceFull(p, s);
            if (arrow != null) { // never the weapon held by now
                resonateHeld(p, weaponOf(p, arrow), worth);
                continue;
            }
            // The weapon in the main hand: the one that landed the kill (a side hit of its build too, which names no direct
            // entity), or for bosses whatever each player fights with.
            ItemStack held = p.getMainHandItem();
            boolean landed = e.getSource().getDirectEntity() == p || SideHits.is(e.getSource());
            if (held.getItem() instanceof CelestialWeapon && (boss || landed)) resonateHeld(p, held, worth);
        }
    }
}

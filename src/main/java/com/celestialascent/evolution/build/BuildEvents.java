package com.celestialascent.evolution.build;

import com.celestialascent.CelestialAscent;
import com.celestialascent.evolution.perk.PerkId;
import com.celestialascent.evolution.perk.PerkKind;
import com.celestialascent.evolution.perk.Perks;
import com.celestialascent.evolution.socket.PowerId;
import com.celestialascent.evolution.socket.Sockets;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.ItemAttributeModifierEvent;
import net.neoforged.neoforge.event.enchanting.GetEnchantmentLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingEquipmentChangeEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.BlockDropsEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import java.util.List;

/**
 * The build's one dispatch (decision C.2): every event a perk or a socket power reacts to, read once per event from the
 * player's build ({@link Build#of}) and handed to its parts' {@link Hooks}. No part has a listener of its own. A FakePlayer
 * has no build.
 */
@EventBusSubscriber(modid = CelestialAscent.MODID)
public final class BuildEvents {
    private BuildEvents() {}

    /** Every part's tick, after ArmorSets' tick (which syncs the build's player modifiers before it restores a relogged health). */
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onTick(PlayerTickEvent.Post e) {
        ServerPlayer p = Build.player(e.getEntity());
        if (p != null) Build.tick(p);
    }

    /**
     * The table's unconditional item modifiers (PerkId.itemModifier, PowerId.itemModifier) on the piece, in its kind's slot
     * group, under the build's ids: a perk's once, a weapon power's once per socket (its index in the id). Both sides: the
     * tooltip and the client's own attributes read them.
     */
    @SubscribeEvent
    public static void itemAttributes(ItemAttributeModifierEvent e) {
        ItemStack s = e.getItemStack();
        if (!Perks.has(s) && !Sockets.has(s)) return;
        PerkKind kind = PerkKind.of(s);
        if (kind == null) return;
        EquipmentSlotGroup group = EquipmentSlotGroup.bySlot(kind.slot());
        for (PerkId id : Perks.reachedPerks(s)) {
            Attr a = id.itemModifier();
            if (a != null) e.addModifier(a.attribute(), new AttributeModifier(Build.modifierId(id.key() + "_" + a.name()), a.amount(), a.operation()), group);
        }
        if (kind.worn()) return;
        List<ResourceLocation> sockets = Sockets.of(s);
        for (int i = 0; i < sockets.size(); i++) {
            PowerId power = PowerId.of(sockets.get(i), PowerId.Side.WEAPON);
            Attr a = power == null ? null : power.itemModifier();
            if (a != null) {
                e.addModifier(a.attribute(), new AttributeModifier(Build.modifierId(power.key() + "_" + a.name() + "_" + i), a.amount(), a.operation()), group);
            }
        }
    }

    /** A part that left the build (a piece taken off or swapped, the main hand changed): its unequip. */
    @SubscribeEvent
    public static void equipment(LivingEquipmentChangeEvent e) {
        ServerPlayer p = Build.player(e.getEntity());
        if (p == null || ItemStack.isSameItemSameComponents(e.getFrom(), e.getTo())) return;
        Build was = Build.ofStack(e.getFrom(), e.getSlot());
        if (was.isEmpty()) return;
        Build now = Build.of(p);
        for (PerkId id : was.perks()) if (!now.has(id)) Parts.perk(id).unequip(p);
        for (PowerId id : was.powers().keySet()) if (now.copies(id) == 0) Parts.power(id).unequip(p);
    }

    @SubscribeEvent
    public static void logout(PlayerEvent.PlayerLoggedOutEvent e) {
        Build.forget(e.getEntity().getUUID());
    }

    /** A respawn makes a new player entity: every part's per-player state goes, as at a logout (decision C.3). */
    @SubscribeEvent
    public static void respawn(PlayerEvent.PlayerRespawnEvent e) {
        Build.forget(e.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void fall(LivingFallEvent e) {
        ServerPlayer p = Build.player(e.getEntity());
        if (p == null) return;
        Build b = Build.of(p);
        if (!b.isEmpty()) b.forEach((h, n) -> h.fall(p, e, n));
    }

    @SubscribeEvent
    public static void jump(LivingEvent.LivingJumpEvent e) {
        ServerPlayer p = Build.player(e.getEntity());
        if (p == null) return;
        Build b = Build.of(p);
        if (!b.isEmpty()) b.forEach((h, n) -> h.jump(p, n));
    }

    /** A kill by the holder (a death another listener cancelled, the Void Shroud's, never reaches this). */
    @SubscribeEvent
    public static void kill(LivingDeathEvent e) {
        ServerPlayer p = Build.player(e.getSource().getEntity());
        if (p == null || p == e.getEntity()) return;
        Build b = Build.of(p);
        if (!b.isEmpty()) b.forEach((h, n) -> h.kill(p, e.getEntity(), n));
    }

    @SubscribeEvent
    public static void effectAdded(MobEffectEvent.Added e) {
        ServerPlayer p = Build.player(e.getEntity());
        if (p == null) return;
        Build b = Build.of(p);
        if (!b.isEmpty()) b.forEach((h, n) -> h.effectAdded(p, e, n));
    }

    /** A block broken (LOW, as WeaponAbilities.broke: neither reads the other's work; a cancelled break never gets here). */
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void breakBlock(BlockEvent.BreakEvent e) {
        ServerPlayer p = Build.player(e.getPlayer());
        if (p == null) return;
        Build b = Build.of(p);
        if (!b.isEmpty()) b.forEach((h, n) -> h.breakBlock(p, e, n));
    }

    /** A broken block's drops, before the multitool's direct drops (HIGH: WeaponAbilities.drops is NORMAL). */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void drops(BlockDropsEvent e) {
        ServerPlayer p = Build.player(e.getBreaker());
        if (p == null) return;
        Build b = Build.of(p);
        if (!b.isEmpty()) b.forEach((h, n) -> h.drops(p, e, n));
    }

    /** The mining speed, on the client and the server alike (both must agree, or the server refuses the break). */
    @SubscribeEvent
    public static void breakSpeed(PlayerEvent.BreakSpeed e) {
        Player p = e.getEntity();
        if (p instanceof FakePlayer) return;
        Build b = Build.of(p);
        if (!b.isEmpty()) b.forEach((h, n) -> h.breakSpeed(p, e, n));
    }

    /** An enchantment level asked of a stack: its own reached perks (no player: decision fact, GetEnchantmentLevelEvent). */
    @SubscribeEvent
    public static void enchantments(GetEnchantmentLevelEvent e) {
        ItemStack s = e.getStack();
        if (!Perks.has(s)) return;
        for (PerkId id : Perks.reachedPerks(s)) Parts.perk(id).enchantments(s, e);
    }
}

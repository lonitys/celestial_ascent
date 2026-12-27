package com.celestialascent.armor;

import com.celestialascent.CelestialAscent;
import net.minecraft.core.Holder;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityInvulnerabilityCheckEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Set detection, set attribute bonuses and ability dispatch: a full set's (all four pieces), and each set's 2-piece bonus
 * (two or more of its pieces; a full set has it too, and two sets of two pieces each have both).
 */
@EventBusSubscriber(modid = CelestialAscent.MODID)
public final class ArmorSets {
    private ArmorSets() {}

    public record AttrBonus(Holder<Attribute> attribute, ResourceLocation id, double amount, AttributeModifier.Operation op) {}

    private static final Map<SetId, List<ArmorAbility>> ABILITIES = new EnumMap<>(SetId.class);
    private static final Map<SetId, List<AttrBonus>> BONUSES = new EnumMap<>(SetId.class);
    private static final Map<UUID, SetId> WORN = new HashMap<>();
    /** 2-piece abilities and attribute bonuses per set (spec §2.1). */
    private static final Map<SetId, List<ArmorAbility>> PAIR_ABILITIES = new EnumMap<>(SetId.class);
    private static final Map<SetId, List<AttrBonus>> PAIR_BONUSES = new EnumMap<>(SetId.class);
    /** The sets each player wore two or more pieces of at its last tick. */
    private static final Map<UUID, Set<SetId>> PAIRED = new HashMap<>();
    /** How many pieces of a set bring its 2-piece bonus. */
    public static final int PAIR = 2;
    /**
     * The health a player logged out (or left the End) with, kept under {@link Player#PERSISTED_NBT_TAG} when it was above
     * the max health's base value: a login sets the saved health before the transient set bonuses are back (it is clamped to
     * the max health then: LivingEntity.readAdditionalSaveData), and so does the End's exit ({@link #onClone}), so the first
     * tick with them restores it.
     */
    public static final String HEALTH_ON_LOGOUT = CelestialAscent.MODID + ".health_on_logout";
    private static final EquipmentSlot[] SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

    public static void ability(SetId set, ArmorAbility ability) {
        ABILITIES.computeIfAbsent(set, s -> new ArrayList<>()).add(ability);
    }

    public static void bonus(SetId set, Holder<Attribute> attr, String name, double amount, AttributeModifier.Operation op) {
        BONUSES.computeIfAbsent(set, s -> new ArrayList<>())
                .add(new AttrBonus(attr, ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "set_" + set.key + "_" + name), amount, op));
    }

    /** A set's 2-piece ability: ticked (and asked as {@link #ability}s are) while two or more of its pieces are worn. */
    public static void pairAbility(SetId set, ArmorAbility ability) {
        PAIR_ABILITIES.computeIfAbsent(set, s -> new ArrayList<>()).add(ability);
    }

    /** A set's 2-piece attribute bonus, id {@code celestialascent:set2_<set>_<name>}: on while two or more of its pieces are worn. */
    public static void pairBonus(SetId set, Holder<Attribute> attr, String name, double amount, AttributeModifier.Operation op) {
        PAIR_BONUSES.computeIfAbsent(set, s -> new ArrayList<>())
                .add(new AttrBonus(attr, ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "set2_" + set.key + "_" + name), amount, op));
    }

    /** How many pieces of each set are worn (sets with none left out). */
    public static Map<SetId, Integer> pieceCounts(LivingEntity e) {
        Map<SetId, Integer> out = new EnumMap<>(SetId.class);
        for (EquipmentSlot slot : SLOTS) {
            if (e.getItemBySlot(slot).getItem() instanceof CelestialArmorItem a) out.merge(a.set, 1, Integer::sum);
        }
        return out;
    }

    /** The sets worn with {@link #PAIR} or more pieces. */
    public static Set<SetId> pairedSets(LivingEntity e) {
        Set<SetId> out = EnumSet.noneOf(SetId.class);
        pieceCounts(e).forEach((set, n) -> {
            if (n >= PAIR) out.add(set);
        });
        return out;
    }

    private static List<ArmorAbility> pairAbilities(Set<SetId> sets) {
        List<ArmorAbility> out = new ArrayList<>();
        for (SetId s : sets) out.addAll(PAIR_ABILITIES.getOrDefault(s, List.of()));
        return out;
    }

    /** The set worn in all four armor slots, or null. */
    public static SetId fullSet(LivingEntity e) {
        SetId found = null;
        for (EquipmentSlot slot : SLOTS) {
            ItemStack s = e.getItemBySlot(slot);
            if (!(s.getItem() instanceof CelestialArmorItem a)) return null;
            if (found == null) found = a.set;
            else if (found != a.set) return null;
        }
        return found;
    }

    /** The four worn armor stacks, helmet first. */
    public static List<ItemStack> pieces(LivingEntity e) {
        List<ItemStack> out = new ArrayList<>(4);
        for (EquipmentSlot slot : SLOTS) out.add(e.getItemBySlot(slot));
        return out;
    }

    private static List<ArmorAbility> abilities(SetId set) {
        return set == null ? List.of() : ABILITIES.getOrDefault(set, List.of());
    }

    /** The full set's abilities, then the 2-piece abilities of every set worn in pairs: what the hurt and invulnerability hooks ask. */
    private static List<ArmorAbility> allAbilities(ServerPlayer p) {
        List<ArmorAbility> out = new ArrayList<>(abilities(fullSet(p)));
        out.addAll(pairAbilities(pairedSets(p)));
        return out;
    }

    /**
     * Applies or removes set attribute bonuses so they match the sets the player wears: the full set's ({@link #fullSet})
     * and every 2-piece bonus of a set worn with two or more pieces ({@link #pairedSets}); and the build's player-level
     * modifiers (evolution.build.Build.syncPlayer), as the player tick does when they change; calling it again changes
     * nothing. For test.BenchGear: mock players never tick.
     */
    public static void syncBonuses(ServerPlayer p) {
        syncBonuses(p, fullSet(p));
        syncPairBonuses(p, pairedSets(p));
        com.celestialascent.evolution.build.Build.syncPlayer(p); // the build's player modifiers (perks, socket powers) with them
    }

    /** Applies or removes set attribute bonuses so they match {@code set}. */
    static void syncBonuses(ServerPlayer p, SetId set) {
        for (Map.Entry<SetId, List<AttrBonus>> e : BONUSES.entrySet()) {
            for (AttrBonus b : e.getValue()) {
                AttributeInstance inst = p.getAttribute(b.attribute());
                if (inst == null) continue;
                if (e.getKey() == set) inst.addOrUpdateTransientModifier(new AttributeModifier(b.id(), b.amount(), b.op()));
                else inst.removeModifier(b.id());
            }
        }
    }

    /** Applies or removes 2-piece attribute bonuses so they match {@code sets}. */
    static void syncPairBonuses(ServerPlayer p, Set<SetId> sets) {
        for (Map.Entry<SetId, List<AttrBonus>> e : PAIR_BONUSES.entrySet()) {
            for (AttrBonus b : e.getValue()) {
                AttributeInstance inst = p.getAttribute(b.attribute());
                if (inst == null) continue;
                if (sets.contains(e.getKey())) inst.addOrUpdateTransientModifier(new AttributeModifier(b.id(), b.amount(), b.op()));
                else inst.removeModifier(b.id());
            }
        }
    }

    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post e) {
        if (!(e.getEntity() instanceof ServerPlayer p)) return;
        // 2-piece: a change of pieces that changes no full set still changes the pairs (decision C.3).
        Set<SetId> pairs = pairedSets(p);
        Set<SetId> pairsBefore = PAIRED.getOrDefault(p.getUUID(), Set.of());
        if (!pairs.equals(pairsBefore)) {
            Set<SetId> dropped = EnumSet.noneOf(SetId.class);
            for (SetId s : pairsBefore) if (!pairs.contains(s)) dropped.add(s);
            for (ArmorAbility a : pairAbilities(dropped)) a.onUnequip(p);
            syncPairBonuses(p, pairs);
            if (pairs.isEmpty()) PAIRED.remove(p.getUUID());
            else PAIRED.put(p.getUUID(), EnumSet.copyOf(pairs));
        }
        SetId set = fullSet(p);
        SetId before = WORN.get(p.getUUID());
        if (set != before) {
            for (ArmorAbility a : abilities(before)) a.onUnequip(p);
            syncBonuses(p, set);
            if (set == null) WORN.remove(p.getUUID());
            else WORN.put(p.getUUID(), set);
            // Losing creative flight mid-air: stop flying (the attribute alone does not do this).
            if (!p.isCreative() && !p.isSpectator() && !p.mayFly() && p.getAbilities().flying) {
                p.getAbilities().flying = false;
                p.onUpdateAbilities();
            }
        }
        // The build's player modifiers (its socket powers' health among them) before a relogged health comes back (R10).
        com.celestialascent.evolution.build.Build.syncPlayer(p);
        restoreHealth(p);
        for (ArmorAbility a : abilities(set)) a.tick(p);
        for (ArmorAbility a : pairAbilities(pairs)) a.tick(p);
    }

    /**
     * The health kept over a logout ({@link #HEALTH_ON_LOGOUT}) back at the first tick after the login, once the set
     * bonuses are applied: up to the max health, never lowering it, not for a dead player; then the key goes.
     */
    private static void restoreHealth(ServerPlayer p) {
        CompoundTag data = p.getPersistentData();
        if (!data.contains(Player.PERSISTED_NBT_TAG, Tag.TAG_COMPOUND)) return;
        CompoundTag kept = data.getCompound(Player.PERSISTED_NBT_TAG);
        if (!kept.contains(HEALTH_ON_LOGOUT, Tag.TAG_ANY_NUMERIC)) return;
        float health = Math.min(kept.getFloat(HEALTH_ON_LOGOUT), p.getMaxHealth());
        kept.remove(HEALTH_ON_LOGOUT);
        if (!p.isDeadOrDying() && health > p.getHealth()) p.setHealth(health);
    }

    /**
     * A worn set's own invulnerability ({@link ArmorAbility#invulnerableTo}: the Void set's dash, the Ascendant set's
     * immunities, the Titan set's frost).
     */
    @SubscribeEvent
    public static void onInvulnerabilityCheck(EntityInvulnerabilityCheckEvent e) {
        if (e.isInvulnerable() || !(e.getEntity() instanceof ServerPlayer p)) return;
        for (ArmorAbility a : allAbilities(p)) {
            if (a.invulnerableTo(p, e.getSource())) {
                e.setInvulnerable(true);
                return;
            }
        }
    }

    @SubscribeEvent
    public static void onHurt(LivingIncomingDamageEvent e) {
        if (e.getEntity() instanceof ServerPlayer victim) {
            for (ArmorAbility a : allAbilities(victim)) a.onHurt(victim, e);
        }
        if (e.getSource().getEntity() instanceof ServerPlayer attacker && attacker != e.getEntity()) {
            for (ArmorAbility a : abilities(fullSet(attacker))) a.onAttack(attacker, e.getEntity(), e);
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent e) {
        WORN.remove(e.getEntity().getUUID());
        PAIRED.remove(e.getEntity().getUUID());
        // The logout event comes before the player is saved (PlayerList.remove).
        keepHealth(e.getEntity(), e.getEntity());
    }

    /**
     * Keeps {@code from}'s health in {@code to}'s persisted data ({@link #HEALTH_ON_LOGOUT}) when it is above the max
     * health's base value, for the first tick to restore; else no value stays, so an older one is never restored.
     */
    private static void keepHealth(Player from, Player to) {
        AttributeInstance max = from.getAttribute(Attributes.MAX_HEALTH);
        CompoundTag data = to.getPersistentData();
        CompoundTag kept = data.getCompound(Player.PERSISTED_NBT_TAG); // the stored one, if there is one
        if (max != null && from.getHealth() > max.getBaseValue()) {
            kept.putFloat(HEALTH_ON_LOGOUT, from.getHealth());
            data.put(Player.PERSISTED_NBT_TAG, kept);
        } else {
            kept.remove(HEALTH_ON_LOGOUT);
        }
    }

    /**
     * Leaving the End makes a new player entity that keeps everything (ServerPlayer.restoreFrom), but sets its health before
     * the transient set bonuses are back, so it is clamped to the base max health: the health is kept as at a logout, and
     * the first tick with the bonuses restores it. Not after a death.
     */
    @SubscribeEvent
    public static void onClone(PlayerEvent.Clone e) {
        if (!e.isWasDeath()) keepHealth(e.getOriginal(), e.getEntity());
    }

    /**
     * A respawn makes a new player entity without the old one's transient set modifiers (ServerPlayer.restoreFrom copies
     * only base values), under the same UUID: forgetting what it wore lets its next tick apply every bonus again, also when
     * it kept its armour on (keepInventory, leaving the End).
     */
    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent e) {
        WORN.remove(e.getEntity().getUUID());
        PAIRED.remove(e.getEntity().getUUID());
    }

    /** Called from the ability-key payload. Never for a spectator or a dead player (a death screen can still send it). */
    public static void onKey(ServerPlayer p, int key) {
        if (p.isSpectator() || !p.isAlive()) return;
        for (ArmorAbility a : abilities(fullSet(p))) a.onKey(p, key);
    }
}

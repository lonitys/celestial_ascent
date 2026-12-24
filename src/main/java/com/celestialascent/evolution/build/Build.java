package com.celestialascent.evolution.build;

import com.celestialascent.evolution.Stages;
import com.celestialascent.evolution.perk.PerkId;
import com.celestialascent.evolution.perk.PerkKind;
import com.celestialascent.evolution.perk.Perks;
import com.celestialascent.evolution.socket.PowerId;
import com.celestialascent.evolution.socket.Sockets;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.util.FakePlayer;
import org.jetbrains.annotations.Nullable;

import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BiConsumer;
import java.util.function.BiPredicate;
import java.util.function.Consumer;
import java.util.function.ToDoubleBiFunction;

/**
 * A player's build (spec §6.1, decision C.2): the perks of the stages each worn armour piece and the main hand's weapon
 * have reached, and the boss powers of their sockets (armour pieces' as armour powers, the main hand's as weapon powers),
 * each power counted at most {@link #MAX_COPIES} times. Read fresh from the items for every event ({@link #of}): no tick
 * fills it, so a player that never ticks (a GameTest's, the bench's attackers) has its build too. The dispatch
 * (BuildEvents) calls the parts' {@link Hooks}; the player-level modifiers are kept in step by {@link #syncPlayer}.
 */
public final class Build {
    /** The most copies of one power that count, across every worn and held item (spec §4.1; per power, decision B.4). */
    public static final int MAX_COPIES = 3;
    /** The slots a build reads, in the order a tooltip counts copies (decision J.1). */
    public static final List<EquipmentSlot> SLOTS = List.of(EquipmentSlot.FEET, EquipmentSlot.LEGS, EquipmentSlot.CHEST, EquipmentSlot.HEAD,
            EquipmentSlot.MAINHAND);
    /** The only attributes a build's player-level modifiers touch; {@link #syncPlayer} keeps exactly these in step. */
    public static final List<Holder<Attribute>> PLAYER_ATTRIBUTES = List.of(Attributes.MAX_HEALTH, Attributes.MOVEMENT_SPEED,
            Attributes.MAX_ABSORPTION, Attributes.GRAVITY);
    public static final Build EMPTY = new Build(new EnumMap<>(PerkId.class), new EnumMap<>(PowerId.class));

    /** Per-player state of the parts, cleared at logout and at respawn ({@link #forget}). */
    private static final List<Consumer<UUID>> FORGET = new CopyOnWriteArrayList<>();

    private final EnumMap<PerkId, EquipmentSlot> perks;
    private final EnumMap<PowerId, Integer> raw;

    private Build(EnumMap<PerkId, EquipmentSlot> perks, EnumMap<PowerId, Integer> raw) {
        this.perks = perks;
        this.raw = raw;
    }

    // ---- collection

    /** The player's build, read from what it wears and holds now. Any side. */
    public static Build of(Player p) {
        EnumMap<PerkId, EquipmentSlot> perks = new EnumMap<>(PerkId.class);
        EnumMap<PowerId, Integer> raw = new EnumMap<>(PowerId.class);
        for (EquipmentSlot slot : SLOTS) add(p.getItemBySlot(slot), slot, perks, raw);
        return perks.isEmpty() && raw.isEmpty() ? EMPTY : new Build(perks, raw);
    }

    /** One stack's build as if it were in {@code slot} (what taking it off loses). */
    public static Build ofStack(ItemStack s, EquipmentSlot slot) {
        EnumMap<PerkId, EquipmentSlot> perks = new EnumMap<>(PerkId.class);
        EnumMap<PowerId, Integer> raw = new EnumMap<>(PowerId.class);
        add(s, slot, perks, raw);
        return perks.isEmpty() && raw.isEmpty() ? EMPTY : new Build(perks, raw);
    }

    /** A stack's parts when it sits in {@code slot}: only a piece of the kind that acts there (an armour piece worn, a weapon in the main hand). */
    private static void add(ItemStack s, EquipmentSlot slot, EnumMap<PerkId, EquipmentSlot> perks, EnumMap<PowerId, Integer> raw) {
        if (s.isEmpty() || (!Perks.has(s) && !Sockets.has(s))) return;
        PerkKind kind = PerkKind.of(s);
        if (kind == null || kind.slot() != slot) return;
        for (PerkId id : Perks.reachedPerks(s)) perks.putIfAbsent(id, slot);
        PowerId.Side side = kind.worn() ? PowerId.Side.ARMOR : PowerId.Side.WEAPON;
        for (ResourceLocation boss : Sockets.of(s)) {
            PowerId power = PowerId.of(boss, side);
            if (power != null) raw.merge(power, 1, Integer::sum);
        }
    }

    public boolean isEmpty() {
        return perks.isEmpty() && raw.isEmpty();
    }

    public boolean has(PerkId id) {
        return perks.containsKey(id);
    }

    /** The perks that act, in PerkId order. */
    public Set<PerkId> perks() {
        return Collections.unmodifiableSet(perks.keySet());
    }

    /** The slot a perk acts from, or null. */
    public @Nullable EquipmentSlot slotOf(PerkId id) {
        return perks.get(id);
    }

    /** A power's counted copies: at most {@link #MAX_COPIES}. */
    public int copies(PowerId id) {
        return Math.min(MAX_COPIES, raw.getOrDefault(id, 0));
    }

    /** A power's copies before the cap (a tooltip marks the ones over it). */
    public int rawCopies(PowerId id) {
        return raw.getOrDefault(id, 0);
    }

    /** Every power present with its counted copies, in PowerId order. */
    public Map<PowerId, Integer> powers() {
        EnumMap<PowerId, Integer> out = new EnumMap<>(PowerId.class);
        raw.forEach((id, n) -> out.put(id, Math.min(MAX_COPIES, n)));
        return Collections.unmodifiableMap(out);
    }

    /** Every part with its count: each perk (1) in PerkId order, then each power (its counted copies) in PowerId order. */
    public void forEach(BiConsumer<Hooks, Integer> each) {
        for (PerkId id : perks.keySet()) each.accept(Parts.perk(id), 1);
        for (Map.Entry<PowerId, Integer> e : raw.entrySet()) each.accept(Parts.power(e.getKey()), Math.min(MAX_COPIES, e.getValue()));
    }

    /** The sum of a query over every part. */
    public double sum(ToDoubleBiFunction<Hooks, Integer> each) {
        double s = 0;
        for (PerkId id : perks.keySet()) s += each.applyAsDouble(Parts.perk(id), 1);
        for (Map.Entry<PowerId, Integer> e : raw.entrySet()) s += each.applyAsDouble(Parts.power(e.getKey()), Math.min(MAX_COPIES, e.getValue()));
        return s;
    }

    /** Whether a query holds for any part. */
    public boolean any(BiPredicate<Hooks, Integer> each) {
        for (PerkId id : perks.keySet()) if (each.test(Parts.perk(id), 1)) return true;
        for (Map.Entry<PowerId, Integer> e : raw.entrySet()) if (each.test(Parts.power(e.getKey()), Math.min(MAX_COPIES, e.getValue()))) return true;
        return false;
    }

    // ---- modifiers

    /** Collects a build's player-level modifiers: one under {@link #playerModifierId}(name); a second one under the same name adds to the first. */
    @FunctionalInterface
    public interface Modifiers {
        void add(Holder<Attribute> attribute, String name, double amount, AttributeModifier.Operation op);
    }

    private static final String PREFIX = "build_";
    private static final String PLAYER = "player_";

    /** An item build modifier's id: {@code celestialascent:stage_build_<name>}, a stage modifier's prefix (the gear score skips it, decision H.2). */
    public static ResourceLocation modifierId(String name) {
        return Stages.modifierId(PREFIX + name);
    }

    /** A player-level build modifier's id: {@code celestialascent:stage_build_player_<name>} ({@link #syncPlayer}'s own). */
    public static ResourceLocation playerModifierId(String name) {
        return modifierId(PLAYER + name);
    }

    /** Whether an id is a build modifier's, an item's or a player-level one. */
    public static boolean isBuildModifier(ResourceLocation id) {
        return Stages.isStageModifier(id) && id.getPath().startsWith("stage_" + PREFIX);
    }

    /** Whether an id is one {@link #syncPlayer} sets; an item's build modifiers are vanilla's equipment handling's. */
    public static boolean isPlayerModifier(ResourceLocation id) {
        return Stages.isStageModifier(id) && id.getPath().startsWith("stage_" + PREFIX + PLAYER);
    }

    private record Wanted(Holder<Attribute> attribute, double amount, AttributeModifier.Operation op) {}

    /**
     * The player-level modifiers in step with the build (decision C.9, answer Q1): the armour powers' declared ones times
     * their counted copies, then every part's conditional ones (a living holder's, no spectator's). Only on
     * {@link #PLAYER_ATTRIBUTES}, under {@link #playerModifierId}; a modifier is set only when its value changes (no attribute
     * update every tick), a player-level build modifier nothing wants any more comes off, every other modifier stays (an
     * item's build modifiers too: vanilla's equipment handling puts them on and takes them off). ArmorSets' tick calls this
     * before it restores a relogged health (R10), and ArmorSets.syncBonuses with the set bonuses (the bench, mock players).
     */
    public static void syncPlayer(ServerPlayer p) {
        Map<ResourceLocation, Wanted> wanted = new HashMap<>();
        Build b = of(p);
        Modifiers out = (attribute, name, amount, op) -> {
            if (!PLAYER_ATTRIBUTES.contains(attribute)) {
                throw new IllegalArgumentException("a build's player modifier on " + attribute.getRegisteredName() + ", not one of Build.PLAYER_ATTRIBUTES");
            }
            wanted.merge(playerModifierId(name), new Wanted(attribute, amount, op), (a, c) -> new Wanted(a.attribute(), a.amount() + c.amount(), a.op()));
        };
        for (Map.Entry<PowerId, Integer> e : b.raw.entrySet()) {
            int n = Math.min(MAX_COPIES, e.getValue());
            for (Attr a : e.getKey().playerModifiers()) out.add(a.attribute(), e.getKey().key() + "_" + a.name(), a.amount() * n, a.operation());
        }
        if (p.isAlive() && !p.isSpectator()) b.forEach((h, n) -> h.playerModifiers(p, n, out));
        for (Holder<Attribute> attribute : PLAYER_ATTRIBUTES) {
            AttributeInstance inst = p.getAttribute(attribute);
            if (inst == null) continue;
            for (AttributeModifier m : List.copyOf(inst.getModifiers())) {
                Wanted w = wanted.get(m.id());
                if (isPlayerModifier(m.id()) && (w == null || !w.attribute().equals(attribute))) inst.removeModifier(m.id());
            }
            for (Map.Entry<ResourceLocation, Wanted> e : wanted.entrySet()) {
                Wanted w = e.getValue();
                if (!w.attribute().equals(attribute)) continue;
                AttributeModifier now = inst.getModifier(e.getKey());
                if (now == null || now.amount() != w.amount() || now.operation() != w.op()) {
                    inst.addOrUpdateTransientModifier(new AttributeModifier(e.getKey(), w.amount(), w.op()));
                }
            }
        }
    }

    /** Every part's tick (a living holder that is no spectator). BuildEvents, every server tick. */
    public static void tick(ServerPlayer p) {
        if (!p.isAlive() || p.isSpectator()) return;
        Build b = of(p);
        if (!b.isEmpty()) b.forEach((h, n) -> h.tick(p, n));
    }

    // ---- per-player state

    /** A part's per-player state, cleared when the player logs out or respawns (a cooldown belongs in a PlayerStamps, what outlives a death under PERSISTED_NBT_TAG). */
    public static void onForget(Consumer<UUID> cleaner) {
        FORGET.add(cleaner);
    }

    /** Runs every cleaner for the player (BuildEvents at logout and at respawn). */
    public static void forget(UUID player) {
        for (Consumer<UUID> c : FORGET) c.accept(player);
    }

    /** The entity as a player with a build: a ServerPlayer that is no FakePlayer (a machine's has none), else null. */
    public static @Nullable ServerPlayer player(@Nullable Entity e) {
        return e instanceof ServerPlayer p && !(e instanceof FakePlayer) ? p : null;
    }
}

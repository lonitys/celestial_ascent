package com.celestialascent.evolution.build;

import com.celestialascent.armor.AbilityTargets;
import com.celestialascent.ascendant.finale.RealmSeal;
import com.celestialascent.evolution.Stages;
import com.celestialascent.evolution.perk.PerkId;
import com.celestialascent.evolution.perk.PerkKind;
import com.celestialascent.evolution.perk.Perks;
import com.celestialascent.evolution.socket.PowerId;
import com.celestialascent.evolution.socket.Sockets;
import com.celestialascent.weapons.CelestialWeapon;
import com.celestialascent.weapons.ranged.Shot;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.entity.PartEntity;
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
 * fills it, so a player that never ticks (a GameTest's, the bench's attackers) has its build too. For an arrow's hit or kill
 * the weapon is the one that shot it ({@link #of(Player, DamageSource)}), whatever the player holds by then. The dispatch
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

    /**
     * The player's build, read from what it wears and holds now. Any side. Every tick and every build event asks it, so a
     * player without a piece with perks or sockets in its slots gets {@link #EMPTY} before anything is allocated.
     */
    public static Build of(Player p) {
        return with(p, p.getMainHandItem());
    }

    /**
     * The build behind what {@code src} does for {@code p}, a hit or a kill: the worn armour and the weapon that dealt it. For
     * an arrow of {@code p}'s Celestial bow or crossbow that is the weapon it was shot from, as it was then, if it was shot
     * from the main hand; from the off hand no weapon. For anything else it is the main hand's, but a punch with a bow or
     * crossbow has none of its parts (nor its abilities, BossCounters.weapon). The one place that asks: no caller puts an
     * arrow's build together itself.
     */
    public static Build of(Player p, DamageSource src) {
        AbstractArrow arrow = shotBy(p, src);
        if (arrow != null) return with(p, Shot.of(arrow).mainHand() ? Shot.weapon(arrow) : ItemStack.EMPTY);
        return with(p, melee(p, src) && CelestialWeapon.ranged(p.getMainHandItem()) ? ItemStack.EMPTY : p.getMainHandItem());
    }

    /** The build of what {@code p} wears with {@code held} in the main hand. */
    private static Build with(Player p, ItemStack held) {
        EnumMap<PerkId, EquipmentSlot> perks = null;
        EnumMap<PowerId, Integer> raw = null;
        for (int i = 0; i < SLOTS.size(); i++) {
            EquipmentSlot slot = SLOTS.get(i);
            ItemStack s = slot == EquipmentSlot.MAINHAND ? held : p.getItemBySlot(slot);
            if (!actsIn(s, slot)) continue;
            if (perks == null) {
                perks = new EnumMap<>(PerkId.class);
                raw = new EnumMap<>(PowerId.class);
            }
            add(s, slot, perks, raw);
        }
        return perks == null || (perks.isEmpty() && raw.isEmpty()) ? EMPTY : new Build(perks, raw);
    }

    /** One stack's build as if it were in {@code slot} (what taking it off loses). */
    public static Build ofStack(ItemStack s, EquipmentSlot slot) {
        if (!actsIn(s, slot)) return EMPTY;
        EnumMap<PerkId, EquipmentSlot> perks = new EnumMap<>(PerkId.class);
        EnumMap<PowerId, Integer> raw = new EnumMap<>(PowerId.class);
        add(s, slot, perks, raw);
        return perks.isEmpty() && raw.isEmpty() ? EMPTY : new Build(perks, raw);
    }

    /**
     * The slot in which a piece's perks and sockets act: an armour piece's own, the main hand for a weapon of ours (one of a
     * kind without perks has sockets all the same); null for anything else.
     */
    public static @Nullable EquipmentSlot slot(ItemStack s) {
        PerkKind kind = PerkKind.of(s);
        if (kind != null) return kind.slot();
        return CelestialWeapon.of(s) != null ? EquipmentSlot.MAINHAND : null;
    }

    /** Whether a stack in {@code slot} gives parts: it has perks or sockets and acts there ({@link #slot}). */
    private static boolean actsIn(ItemStack s, EquipmentSlot slot) {
        return !s.isEmpty() && (Perks.has(s) || Sockets.has(s)) && slot(s) == slot;
    }

    /** A stack's parts in {@code slot}, for a stack {@link #actsIn} that slot. */
    private static void add(ItemStack s, EquipmentSlot slot, EnumMap<PerkId, EquipmentSlot> perks, EnumMap<PowerId, Integer> raw) {
        for (PerkId id : Perks.reachedPerks(s)) perks.putIfAbsent(id, slot);
        PowerId.Side side = PowerId.Side.of(slot);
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
        return counted(raw.getOrDefault(id, 0));
    }

    /** The copies of a power that count out of {@code raw}: the one place the cap of {@link #MAX_COPIES} is applied. */
    private static int counted(int raw) {
        return Math.min(MAX_COPIES, raw);
    }

    /** A power's copies before the cap (a tooltip marks the ones over it). */
    public int rawCopies(PowerId id) {
        return raw.getOrDefault(id, 0);
    }

    /** Every power present with its counted copies, in PowerId order. */
    public Map<PowerId, Integer> powers() {
        EnumMap<PowerId, Integer> out = new EnumMap<>(PowerId.class);
        raw.forEach((id, n) -> out.put(id, counted(n)));
        return Collections.unmodifiableMap(out);
    }

    /** Every part with its count: each perk (1) in PerkId order, then each power (its counted copies) in PowerId order. */
    public void forEach(BiConsumer<Hooks, Integer> each) {
        for (PerkId id : perks.keySet()) each.accept(Parts.perk(id), 1);
        for (Map.Entry<PowerId, Integer> e : raw.entrySet()) each.accept(Parts.power(e.getKey()), counted(e.getValue()));
    }

    /** The sum of a query over every part. */
    public double sum(ToDoubleBiFunction<Hooks, Integer> each) {
        double s = 0;
        for (PerkId id : perks.keySet()) s += each.applyAsDouble(Parts.perk(id), 1);
        for (Map.Entry<PowerId, Integer> e : raw.entrySet()) s += each.applyAsDouble(Parts.power(e.getKey()), counted(e.getValue()));
        return s;
    }

    /** Whether a query holds for any part. */
    public boolean any(BiPredicate<Hooks, Integer> each) {
        for (PerkId id : perks.keySet()) if (each.test(Parts.perk(id), 1)) return true;
        for (Map.Entry<PowerId, Integer> e : raw.entrySet()) if (each.test(Parts.power(e.getKey()), counted(e.getValue()))) return true;
        return false;
    }

    // ---- modifiers

    /**
     * Collects a build's player-level modifiers: one under {@link #playerModifierId}(name); a second one under the same name,
     * attribute and operation adds to the first. One name on another attribute or operation is a part's mistake: it throws
     * in development and keeps the first contribution alone in production.
     */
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

    /** The paths every build modifier's id, and every player-level one's, starts with: under Stages' own prefix. */
    private static final String BUILD_PATH = modifierId("").getPath(), PLAYER_PATH = playerModifierId("").getPath();

    /** Whether an id is a build modifier's, an item's or a player-level one. */
    public static boolean isBuildModifier(ResourceLocation id) {
        return Stages.isStageModifier(id) && id.getPath().startsWith(BUILD_PATH);
    }

    /** Whether an id is one {@link #syncPlayer} sets; an item's build modifiers are vanilla's equipment handling's. */
    public static boolean isPlayerModifier(ResourceLocation id) {
        return Stages.isStageModifier(id) && id.getPath().startsWith(PLAYER_PATH);
    }

    private record Wanted(Holder<Attribute> attribute, double amount, AttributeModifier.Operation op) {}

    /**
     * The player-level modifiers in step with the build (decision C.9, answer Q1): the armour powers' declared ones times
     * their counted copies, then every part's conditional ones (a living holder's, no spectator's). Only on
     * {@link #PLAYER_ATTRIBUTES}, under {@link #playerModifierId}; a modifier is set only when its value changes (no attribute
     * update every tick), a player-level build modifier nothing wants any more comes off, every other modifier stays (an
     * item's build modifiers too: vanilla's equipment handling puts them on and takes them off). A modifier whose attribute
     * or operation changed comes off before the new one goes on (addOrUpdateTransientModifier would leave the old entry in
     * its old operation's map, still counted). ArmorSets' tick calls this before it restores a relogged health (R10), and
     * ArmorSets.syncBonuses with the set bonuses (the bench, mock players). Each attribute's modifiers are copied once a
     * sync; a player without a build wants none, so nothing else is collected.
     */
    public static void syncPlayer(ServerPlayer p) {
        Build b = of(p);
        Map<ResourceLocation, Wanted> wanted = b.isEmpty() ? Map.of() : wanted(p, b);
        for (Holder<Attribute> attribute : PLAYER_ATTRIBUTES) {
            AttributeInstance inst = p.getAttribute(attribute);
            if (inst == null) continue;
            // getModifiers() is already a copy (an ImmutableSet): removing while going through it is safe.
            for (AttributeModifier m : inst.getModifiers()) {
                if (!isPlayerModifier(m.id())) continue;
                Wanted w = wanted.get(m.id());
                if (w == null || !w.attribute().equals(attribute) || w.op() != m.operation()) inst.removeModifier(m.id());
            }
            for (Map.Entry<ResourceLocation, Wanted> e : wanted.entrySet()) {
                Wanted w = e.getValue();
                if (!w.attribute().equals(attribute)) continue;
                AttributeModifier now = inst.getModifier(e.getKey()); // null, or one of w's operation: the loop above took any other off
                if (now == null || now.amount() != w.amount()) inst.addOrUpdateTransientModifier(new AttributeModifier(e.getKey(), w.amount(), w.op()));
            }
        }
    }

    /** What the build wants on the player: the armour powers' declared modifiers times their counted copies, then the parts' conditional ones. */
    private static Map<ResourceLocation, Wanted> wanted(ServerPlayer p, Build b) {
        Map<ResourceLocation, Wanted> wanted = new HashMap<>();
        Modifiers out = (attribute, name, amount, op) -> {
            if (!PLAYER_ATTRIBUTES.contains(attribute)) {
                throw new IllegalArgumentException("a build's player modifier on " + attribute.getRegisteredName() + ", not one of Build.PLAYER_ATTRIBUTES");
            }
            wanted.merge(playerModifierId(name), new Wanted(attribute, amount, op), Build::merged);
        };
        for (Map.Entry<PowerId, Integer> e : b.raw.entrySet()) {
            int n = counted(e.getValue());
            for (Attr a : e.getKey().playerModifiers()) out.add(a.attribute(), e.getKey().key() + "_" + a.name(), a.amount() * n, a.operation());
        }
        if (p.isAlive() && !p.isSpectator()) b.forEach((h, n) -> h.playerModifiers(p, n, out));
        return wanted;
    }

    /**
     * Two contributions under one name: summed when they share the attribute and the operation. On another attribute or
     * operation the sum would land on the first one's: a part's mistake, which throws in development; production keeps the
     * first contribution alone.
     */
    private static Wanted merged(Wanted a, Wanted c) {
        if (a.attribute().equals(c.attribute()) && a.op() == c.op()) return new Wanted(a.attribute(), a.amount() + c.amount(), a.op());
        if (!FMLEnvironment.production) {
            throw new IllegalStateException("two of a build's player modifiers under one name: " + a.attribute().getRegisteredName() + " " + a.op()
                    + " and " + c.attribute().getRegisteredName() + " " + c.op());
        }
        return a;
    }

    /** Every part's tick (a living holder that is no spectator). BuildEvents, every server tick. */
    public static void tick(ServerPlayer p) {
        if (!p.isAlive() || p.isSpectator()) return;
        Build b = of(p);
        if (!b.isEmpty()) b.forEach((h, n) -> h.tick(p, n));
    }

    // ---- per-player state

    /**
     * A part's per-player state, cleared when the player logs out or respawns (a cooldown belongs in a PlayerStamps, what
     * outlives a death under PERSISTED_NBT_TAG). A cleaner stays registered as long as the game runs, so it keeps no
     * player, no level and no server (a test's cleaner neither): only what it clears, by UUID.
     */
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

    // ---- hits (decisions C.4, C.5, G.1, G.2; answer Q6)

    /** The most a build's percentage bonuses add to a hit on a boss (spec §3.3) or on another player (ruling B.30). */
    public static final float BOSS_PERCENT_CAP = 0.30f;
    /** The most a build's lifesteal heals of the damage dealt to a boss (spec §3.3) or to another player (ruling B.30). */
    public static final float BOSS_LIFESTEAL_CAP = 0.05f;
    /** The most of a non-boss's armour a build's hits ignore (decision B.14: one combined pierce; the Void weapon keeps its own). */
    public static final float PIERCE_CAP = 0.5f;
    /** A fully charged blow: vanilla's own test in Player.attack (its attack strength over 0.9). */
    public static final float CHARGED_SCALE = 0.9f;

    /** A player's mark of a game tick: its target's entity id, and for a swing whether it was fully charged and sneaking. */
    private record Mark(int target, long tick, boolean charged, boolean sneaking) {}

    private static final Map<UUID, Mark> SWINGS = new HashMap<>();
    private static final Map<UUID, Mark> CRITS = new HashMap<>();
    /** How deep the server thread is in {@link #abilityHits}. */
    private static int abilityDepth;

    static {
        onForget(id -> {
            SWINGS.remove(id);
            CRITS.remove(id);
        });
    }

    /** A real swing at {@code target} this tick (AttackEntityEvent, in Player.attack before its hit). */
    public static void markSwing(ServerPlayer p, Entity target) {
        SWINGS.put(p.getUUID(), new Mark(whole(target).getId(), p.level().getGameTime(), p.getAttackStrengthScale(0.5f) > CHARGED_SCALE, p.isShiftKeyDown()));
    }

    /** A final critical hit on {@code target} this tick (CriticalHitEvent at LOWEST). */
    public static void markCrit(ServerPlayer p, Entity target) {
        CRITS.put(p.getUUID(), new Mark(whole(target).getId(), p.level().getGameTime(), false, false));
    }

    /** The entity a hit on {@code e} hurts: a multipart entity's parent (the Ender Dragon's parts), else {@code e}. */
    public static Entity whole(Entity e) {
        return e instanceof PartEntity<?> part ? part.getParent() : e;
    }

    private static @Nullable Mark now(Map<UUID, Mark> marks, ServerPlayer p) {
        Mark m = marks.get(p.getUUID());
        return m != null && m.tick() == p.level().getGameTime() ? m : null;
    }

    /** Whether a mark names {@code target}: compared as the marks store it ({@link #whole}), so a dragon's part names the dragon. */
    private static boolean names(@Nullable Mark m, Entity target) {
        return m != null && m.target() == whole(target).getId();
    }

    /** Whether this tick's swing was at {@code target}. */
    public static boolean swung(ServerPlayer p, Entity target) {
        return names(now(SWINGS, p), target);
    }

    /** Whether this tick's final crit was on {@code target}. */
    public static boolean crit(ServerPlayer p, Entity target) {
        return names(now(CRITS, p), target);
    }

    /** Whether this tick's swing at {@code target} was fully charged. */
    public static boolean charged(ServerPlayer p, Entity target) {
        Mark m = now(SWINGS, p);
        return names(m, target) && m.charged();
    }

    /** Whether this tick's swing at {@code target} was a sneaking one. */
    public static boolean sneakSwing(ServerPlayer p, Entity target) {
        Mark m = now(SWINGS, p);
        return names(m, target) && m.sneaking();
    }

    /** A melee hit of the player: a playerAttack it deals itself (its held weapon's, the bench's too). */
    public static boolean melee(Player p, DamageSource src) {
        return src.is(DamageTypes.PLAYER_ATTACK) && src.getEntity() == p && src.getDirectEntity() == p;
    }

    /** The arrow of {@code p}'s own Celestial bow or crossbow that deals this damage, or null. */
    private static @Nullable AbstractArrow shotBy(Player p, DamageSource src) {
        return src.getEntity() == p ? Shot.arrow(src) : null;
    }

    /**
     * Whether a hit is one of the player's own weapon: a melee hit, or an arrow of a Celestial bow or crossbow they shot. Only
     * then the build adds to it. Never a side hit, magic, a vanilla bow's arrow or one that is no shot any more.
     */
    public static boolean own(ServerPlayer p, DamageSource src) {
        return melee(p, src) || shotBy(p, src) != null;
    }

    /**
     * Whether a hit is the main target of a real swing (answer Q6; a shot's is {@link Shot#main}): a melee hit outside
     * {@link #abilityHits}, on the target this tick's swing marked, or any target when the player has no swing this tick (a bare hurt:
     * the tests' and the bench's hits). A sweep victim shares its tick with a mark for another target, so it never is.
     */
    public static boolean mainTarget(ServerPlayer p, Entity target, DamageSource src) {
        if (abilityDepth > 0 || !melee(p, src)) return false;
        Mark m = now(SWINGS, p);
        return m == null || names(m, target);
    }

    /** Runs hits that are no swing's (a set ability's playerAttack hits): never a main target, so no on-hit part reacts. */
    public static void abilityHits(Runnable hits) {
        abilityDepth++;
        try {
            hits.run();
        } finally {
            abilityDepth--;
        }
    }

    /** Whether the server thread is inside {@link #abilityHits} now. */
    public static boolean inAbilityHits() {
        return abilityDepth > 0;
    }

    /** The hit as the attacker hooks see it. A shot answers for itself: neither this tick's swing nor {@link #abilityHits} is asked. */
    public static Hit hitOf(ServerPlayer p, LivingEntity target, DamageSource src) {
        Shot shot = Shot.of(shotBy(p, src));
        if (shot != null) return new Hit(src, false, shot, shot.main(target), false, shot.full(), capsAsBoss(target), capsNumbers(target));
        boolean main = mainTarget(p, target, src);
        return new Hit(src, melee(p, src), null, main, main && crit(p, target), main && charged(p, target), capsAsBoss(target), capsNumbers(target));
    }

    /**
     * Whether {@code e} is a boss to a build's hits ({@link Hit#boss}): every boss (AbilityTargets.boss) and the First
     * Ascendant's realm seals. A seal is no boss to the abilities (it takes no effect and no push), but it is a skill check
     * sized in his reference gear's hits, three a seal within the charge: an uncapped build would bring it down in two.
     */
    public static boolean capsAsBoss(Entity e) {
        return AbilityTargets.boss(e) || e instanceof RealmSeal;
    }

    /**
     * Whether a build's hits on {@code e} meet the two caps ({@link Hit#capped}: +{@link #BOSS_PERCENT_CAP} to the hit,
     * {@link #BOSS_LIFESTEAL_CAP} lifesteal): a boss or a seal ({@link #capsAsBoss}), and every player (ruling B.30): the
     * percentages are sized for monsters, and armour lets a player's extra damage through more than in proportion. A player
     * is no boss otherwise.
     */
    public static boolean capsNumbers(Entity e) {
        return capsAsBoss(e) || e instanceof Player;
    }

    /**
     * The sum of the build's percentage bonuses on a hit of the player's own weapon (against a boss its pierce too, decision
     * B.14); 0 for any other source ({@link #own}: a side hit, magic: decision C.4). Uncapped, changes nothing.
     */
    public static float percent(ServerPlayer p, LivingEntity target, DamageSource src) {
        if (!own(p, src)) return 0;
        Build b = of(p, src);
        return b.isEmpty() ? 0 : percent(b, p, target, hitOf(p, target, src));
    }

    /** {@link #percent} of an own hit whose build and Hit the caller has read already (the dispatch reads each once a hit). */
    static float percent(Build b, ServerPlayer p, LivingEntity target, Hit hit) {
        double sum = b.sum((h, n) -> h.percent(p, target, hit, n));
        if (hit.boss()) sum += b.sum((h, n) -> h.pierce(p, target, hit, n));
        return (float) sum;
    }

    /**
     * 1 plus the sum, at most +{@link #BOSS_PERCENT_CAP} where the caps hold ({@link #capsNumbers}); a sum below 0 counts as
     * 0, so a build never makes a hit weaker than without it.
     */
    public static float capped(float sum, boolean caps) {
        float s = Math.max(0, sum);
        return 1 + (caps ? Math.min(BOSS_PERCENT_CAP, s) : s);
    }

    /**
     * The factor a build puts on a hit of {@code src} on {@code target}: 1 for damage that bypasses invulnerability, without
     * a player attacker (a FakePlayer has no build) and on the attacker itself; else {@link #capped} of {@link #percent},
     * capped for every boss, realm seal and player ({@link #capsNumbers}). A query: CelestialBoss.finalDamage applies it to a
     * mod boss's hit after its armour (ruling B.29); BuildEvents' HIGH listener applies the same to any other target's hit
     * before it.
     */
    public static float bossFactor(LivingEntity target, DamageSource src) {
        if (src.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return 1;
        ServerPlayer p = player(src.getEntity());
        if (p == null || p == target) return 1;
        return capped(percent(p, target, src), capsNumbers(target));
    }

    /**
     * What lifesteal heals of {@code dealt}: the sum, at most {@link #BOSS_LIFESTEAL_CAP} where the caps hold
     * ({@link #capsNumbers}); never from nothing.
     */
    public static float lifestealHeal(float sum, float dealt, boolean caps) {
        return (caps ? Math.min(BOSS_LIFESTEAL_CAP, sum) : sum) * Math.max(0, dealt);
    }

    /**
     * The least {@link #pushFactor} there is (the coordinator's ruling B.17, spec §3.3): a build may weaken a boss's push
     * down to half, never cancel it. Bulwark, Firm Stance and Roots while sneaking give 0.75 x 0.9 x 0.5 = 0.3375: half.
     */
    public static final double PUSH_FACTOR_FLOOR = 0.5;

    /**
     * The most {@link #pushFactor} there is: a build only weakens a boss's push, never strengthens it (a stronger push
     * would also throw the Ender Colossus's victim past the home it is thrown toward).
     */
    public static final double PUSH_FACTOR_CEILING = 1;

    /**
     * The factor on a boss's push of {@code victim} (SafePush): the product of its build's parts, within
     * [{@link #PUSH_FACTOR_FLOOR}, {@link #PUSH_FACTOR_CEILING}]; 1 for anything but a player.
     */
    public static double pushFactor(@Nullable Entity victim) {
        ServerPlayer p = player(victim);
        if (p == null) return 1;
        Build b = of(p);
        if (b.isEmpty()) return 1;
        double[] f = {1};
        b.forEach((h, n) -> f[0] *= h.pushFactor(p, n));
        return clampPushFactor(f[0]);
    }

    /** A product of the parts' push factors held within [{@link #PUSH_FACTOR_FLOOR}, {@link #PUSH_FACTOR_CEILING}]. */
    public static double clampPushFactor(double product) {
        return Math.min(PUSH_FACTOR_CEILING, Math.max(PUSH_FACTOR_FLOOR, product));
    }
}

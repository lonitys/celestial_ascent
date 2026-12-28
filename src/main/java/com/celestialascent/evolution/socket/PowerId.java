package com.celestialascent.evolution.socket;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.evolution.build.Attr;
import com.celestialascent.evolution.build.Shown;
import com.celestialascent.weapons.CelestialWeapon;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static com.celestialascent.evolution.build.Shown.num;
import static com.celestialascent.evolution.build.Shown.pct;
import static com.celestialascent.evolution.build.Shown.secs;
import static com.celestialascent.evolution.socket.PowerValues.*;

/**
 * The 22 boss powers (spec §4.2): each ladder boss's splitter gives one power in an armour piece's socket and another in a
 * weapon's, in BossReference.BOSSES order, the armour power first. A boss's two powers are two powers: each counts at most
 * 3 times across the build (decision B.4). An entry is data: its boss and side, the numbers its line shows, and its
 * declared modifiers (a weapon power's item modifier, times its sockets, on no bow or crossbow; an armour power's player
 * modifiers, times its counted copies, answer Q1). What it does is its side's hooks (evolution.build.Parts). Lines:
 * evolution.build.BuildTexts.
 */
public enum PowerId {
    FROST_TITAN_ARMOR("frost_titan", Side.ARMOR, secs(FROST_ARMOR_TICKS)),
    FROST_TITAN_WEAPON("frost_titan", Side.WEAPON, secs(FROST_WEAPON_TICKS)),
    TIDE_TITAN_ARMOR("tide_titan", Side.ARMOR, secs(TIDE_HEAL_EVERY)),
    TIDE_TITAN_WEAPON("tide_titan", Side.WEAPON),
    STORM_TITAN_ARMOR("storm_titan", Side.ARMOR, null, List.of(Attr.times(Attributes.MOVEMENT_SPEED, "speed", STORM_SPEED)), pct(STORM_SPEED)),
    STORM_TITAN_WEAPON("storm_titan", Side.WEAPON, pct(STORM_CHANCE), num(STORM_DAMAGE)),
    MAGMA_TITAN_ARMOR("magma_titan", Side.ARMOR, num(MAGMA_ARMOR_SECONDS)),
    MAGMA_TITAN_WEAPON("magma_titan", Side.WEAPON, num(MAGMA_WEAPON_SECONDS)),
    SENTINEL_CONSTRUCT_ARMOR("sentinel_construct", Side.ARMOR, pct(SENTINEL_WARD)),
    SENTINEL_CONSTRUCT_WEAPON("sentinel_construct", Side.WEAPON, pct(SENTINEL_PIERCE), pct(SENTINEL_PIERCE)), // the armour ignored, the damage on a boss (decision B.14)
    ENDER_COLOSSUS_ARMOR("ender_colossus", Side.ARMOR, pct(COLOSSUS_DODGE)),
    ENDER_COLOSSUS_WEAPON("ender_colossus", Side.WEAPON, Attr.add(Attributes.ENTITY_INTERACTION_RANGE, "reach", COLOSSUS_REACH), List.of(), num(COLOSSUS_REACH)),
    ASTRAL_SERAPH_ARMOR("astral_seraph", Side.ARMOR, pct(SERAPH_FALL)),
    ASTRAL_SERAPH_WEAPON("astral_seraph", Side.WEAPON, pct(SERAPH_FLYING)),
    NEBULA_LEVIATHAN_ARMOR("nebula_leviathan", Side.ARMOR, pct(NEBULA_DODGE)),
    NEBULA_LEVIATHAN_WEAPON("nebula_leviathan", Side.WEAPON, secs(NEBULA_BLIND_TICKS), secs(NEBULA_BLIND_EVERY)),
    SUN_HERALD_ARMOR("sun_herald", Side.ARMOR, secs(HERALD_HEAL_EVERY)),
    SUN_HERALD_WEAPON("sun_herald", Side.WEAPON, pct(HERALD_UNDEAD)),
    VOID_SOVEREIGN_ARMOR("void_sovereign", Side.ARMOR, null, List.of(Attr.add(Attributes.MAX_HEALTH, "health", VOID_HEALTH)), num(VOID_HEALTH)),
    VOID_SOVEREIGN_WEAPON("void_sovereign", Side.WEAPON, pct(VOID_LIFESTEAL)),
    FIRST_ASCENDANT_ARMOR("first_ascendant", Side.ARMOR, null, List.of(Attr.add(Attributes.MAX_HEALTH, "health", ASCENDANT_HEALTH),
            Attr.times(Attributes.MOVEMENT_SPEED, "speed", ASCENDANT_SPEED)), pct(ASCENDANT_WARD), num(ASCENDANT_HEALTH), pct(ASCENDANT_SPEED)),
    FIRST_ASCENDANT_WEAPON("first_ascendant", Side.WEAPON, pct(ASCENDANT_DAMAGE));

    /** Where a splitter sits: an armour piece's socket, or a weapon's (the multitool's too, decision B.4). */
    public enum Side {
        ARMOR,
        WEAPON;

        public String key() {
            return name().toLowerCase(Locale.ROOT);
        }

        /** The side of a piece whose sockets act in {@code slot} (Build.slot). */
        public static Side of(EquipmentSlot slot) {
            return slot == EquipmentSlot.MAINHAND ? WEAPON : ARMOR;
        }
    }

    public final String bossPath;
    public final Side side;
    private final ResourceLocation boss;
    private final @Nullable Attr item;
    private final List<Attr> player;
    private final List<Shown> shown;

    PowerId(String bossPath, Side side, Shown... shown) {
        this(bossPath, side, null, List.of(), shown);
    }

    PowerId(String bossPath, Side side, @Nullable Attr item, List<Attr> player, Shown... shown) {
        this.bossPath = bossPath;
        this.side = side;
        this.boss = ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, bossPath);
        this.item = item;
        this.player = List.copyOf(player);
        this.shown = List.of(shown);
    }

    /** The boss's id, as a socket holds it. */
    public ResourceLocation boss() {
        return boss;
    }

    /** "frost_titan_armor". */
    public String key() {
        return bossPath + "_" + side.key();
    }

    /** "socket.celestialascent.frost_titan.armor". */
    public String lineKey() {
        return "socket.celestialascent." + bossPath + "." + side.key();
    }

    /** The line of this power on a bow or crossbow: the Ender Colossus's is another there, an arrow's speed for the reach. */
    public String rangedLineKey() {
        return this == ENDER_COLOSSUS_WEAPON ? "socket.celestialascent." + bossPath + ".ranged" : lineKey();
    }

    /** The line of this power on {@code s}. */
    public String lineKey(ItemStack s) {
        return CelestialWeapon.ranged(s) ? rangedLineKey() : lineKey();
    }

    /** The boss's accent colour (its warning zones, boss bar, the splitter's tint). */
    public int color() {
        return CelestialBoss.accentColor(bossPath);
    }

    /** A weapon power's item modifier for one copy (the held weapon gives it once, times its copies there), or null. */
    public @Nullable Attr itemModifier() {
        return item;
    }

    /** An armour power's player modifiers for one copy, times its counted copies (answer Q1); empty for most. */
    public List<Attr> playerModifiers() {
        return player;
    }

    public List<Shown> shown() {
        return shown;
    }

    /** The numbers {@link #rangedLineKey}'s text shows. */
    public List<Shown> rangedShown() {
        return this == ENDER_COLOSSUS_WEAPON ? List.of(pct(COLOSSUS_ARROW_SPEED)) : shown;
    }

    /** The same boss's power on the other side. */
    public PowerId other() {
        PowerId o = of(boss, side == Side.ARMOR ? Side.WEAPON : Side.ARMOR);
        if (o == null) throw new IllegalStateException("no other side for " + this);
        return o;
    }

    /** The power of a boss (a ladder boss's id) on a side; null for an unknown boss. */
    public static @Nullable PowerId of(ResourceLocation boss, Side side) {
        return BY_BOSS.get(side).get(boss);
    }

    /** A side's 11 powers, in BossReference.BOSSES order. */
    public static List<PowerId> of(Side side) {
        return BY_SIDE.get(side);
    }

    /** Each side's powers by their boss's id: the dispatch asks it for every socket at every event. */
    private static final Map<Side, Map<ResourceLocation, PowerId>> BY_BOSS = new EnumMap<>(Side.class);
    private static final Map<Side, List<PowerId>> BY_SIDE = new EnumMap<>(Side.class);

    static {
        for (Side side : Side.values()) {
            Map<ResourceLocation, PowerId> byBoss = new HashMap<>();
            List<PowerId> list = new ArrayList<>(11);
            for (PowerId p : values()) {
                if (p.side != side) continue;
                byBoss.put(p.boss, p);
                list.add(p);
            }
            BY_BOSS.put(side, Collections.unmodifiableMap(byBoss));
            BY_SIDE.put(side, List.copyOf(list));
        }
    }
}

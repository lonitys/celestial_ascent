package com.celestialascent.evolution.perk;

import com.celestialascent.evolution.Stages;
import com.celestialascent.evolution.build.Attr;
import com.celestialascent.evolution.build.Shown;
import com.celestialascent.weapons.ranged.RangedValues;
import net.minecraft.world.entity.ai.attributes.Attributes;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static com.celestialascent.evolution.build.Shown.num;
import static com.celestialascent.evolution.build.Shown.pct;
import static com.celestialascent.evolution.build.Shown.secs;
import static com.celestialascent.evolution.perk.PerkKind.BATTLEAXE;
import static com.celestialascent.evolution.perk.PerkKind.BOOTS;
import static com.celestialascent.evolution.perk.PerkKind.BOW;
import static com.celestialascent.evolution.perk.PerkKind.CHESTPLATE;
import static com.celestialascent.evolution.perk.PerkKind.CROSSBOW;
import static com.celestialascent.evolution.perk.PerkKind.HELMET;
import static com.celestialascent.evolution.perk.PerkKind.LEGGINGS;
import static com.celestialascent.evolution.perk.PerkKind.MULTITOOL;
import static com.celestialascent.evolution.perk.PerkKind.SWORD;
import static com.celestialascent.evolution.perk.PerkOption.A;
import static com.celestialascent.evolution.perk.PerkOption.B;

/**
 * The 72 perks (spec §3.2, with decisions B.7–B.9; the bow's and the crossbow's: the ranged spec §3): each kind's A and B at
 * each stage II to V, A mostly attack or active, B mostly defence or utility. Append only. An entry is data: its kind, stage
 * and option, the numbers its text shows, and the one unconditional item modifier it may declare; what it does is its kind's
 * hooks (evolution.build.Parts). Names and texts: evolution.build.BuildTexts, under {@link #nameKey} and {@link #descKey}.
 */
public enum PerkId {
    HUNTERS_SIGHT(HELMET, 2, A, null, num(PerkValues.HUNTERS_SIGHT_RANGE), secs(PerkValues.HUNTERS_SIGHT_TICKS)),
    CLEAR_HEAD(HELMET, 2, B, null),
    HEADHUNTER(HELMET, 3, A, null, pct(PerkValues.HEADHUNTER)),
    VIGILANCE(HELMET, 3, B, null, pct(PerkValues.VIGILANCE)),
    WEAK_SPOT(HELMET, 4, A, null, pct(PerkValues.WEAK_SPOT), pct(PerkValues.WEAK_SPOT_BELOW)),
    IRON_WILL(HELMET, 4, B, null, pct(PerkValues.IRON_WILL_BELOW), pct(PerkValues.IRON_WILL)),
    FOCUS(HELMET, 5, A, null, num(PerkValues.FOCUS_EVERY), pct(PerkValues.FOCUS)),
    PRESENCE_OF_MIND(HELMET, 5, B, null, pct(PerkValues.PRESENCE_HEAVY), secs(PerkValues.PRESENCE_TICKS), secs(PerkValues.PRESENCE_COOLDOWN)),

    BATTLE_LUST(CHESTPLATE, 2, A, null, pct(PerkValues.BATTLE_LUST), secs(PerkValues.BATTLE_LUST_TICKS)),
    PADDING(CHESTPLATE, 2, B, Attr.add(Attributes.MAX_HEALTH, "health", PerkValues.PADDING_HEALTH), num(PerkValues.PADDING_HEALTH)),
    LIFESTEAL(CHESTPLATE, 3, A, null, pct(PerkValues.LIFESTEAL)),
    BULWARK(CHESTPLATE, 3, B, null, pct(PerkValues.BULWARK)),
    BLOODRUSH(CHESTPLATE, 4, A, null, pct(PerkValues.BLOODRUSH), secs(PerkValues.BLOODRUSH_TICKS), num(PerkValues.BLOODRUSH_MAX)),
    SECOND_SKIN(CHESTPLATE, 4, B, null, secs(PerkValues.SECOND_SKIN_EVERY), num(PerkValues.SECOND_SKIN)),
    TITAN_HEART(CHESTPLATE, 5, A, null, pct(PerkValues.TITAN_HEART), pct(PerkValues.TITAN_HEART_ABOVE)),
    UNBENDING(CHESTPLATE, 5, B, Attr.add(Attributes.MAX_HEALTH, "health", PerkValues.UNBENDING_HEALTH), num(PerkValues.UNBENDING_HEALTH), pct(PerkValues.UNBENDING_HEAVY), pct(PerkValues.UNBENDING)),

    CHARGE(LEGGINGS, 2, A, null, pct(PerkValues.CHARGE)),
    FIRM_STANCE(LEGGINGS, 2, B, null, pct(PerkValues.FIRM_STANCE)),
    BREAKTHROUGH(LEGGINGS, 3, A, null),
    ENDURANCE(LEGGINGS, 3, B, null, pct(PerkValues.ENDURANCE)),
    NIMBLE(LEGGINGS, 4, A, null, pct(PerkValues.NIMBLE), secs(PerkValues.NIMBLE_TICKS)),
    ROCK(LEGGINGS, 4, B, null, pct(PerkValues.ROCK)),
    HUNTING_FEVER(LEGGINGS, 5, A, null, pct(PerkValues.HUNTING_FEVER)),
    ROOTS(LEGGINGS, 5, B, null, pct(PerkValues.ROOTS)),

    LIGHT_FOOT(BOOTS, 2, A, Attr.add(Attributes.STEP_HEIGHT, "step", PerkValues.LIGHT_FOOT), num(PerkValues.LIGHT_FOOT)),
    SOFT_LANDING(BOOTS, 2, B, null, pct(1 - PerkValues.SOFT_LANDING)),
    SPRING(BOOTS, 3, A, Attr.add(Attributes.JUMP_STRENGTH, "jump", PerkValues.SPRING), num(PerkValues.SPRING_BLOCKS)),
    SURE_FOOTING(BOOTS, 3, B, Attr.add(Attributes.MOVEMENT_EFFICIENCY, "efficiency", PerkValues.SURE_FOOTING_EFFICIENCY)),
    STOMPER(BOOTS, 4, A, null, num(PerkValues.STOMPER_FROM), num(PerkValues.STOMPER_RADIUS), num(PerkValues.STOMPER_MAX)),
    FEATHERFALL(BOOTS, 4, B, null, num(PerkValues.FEATHERFALL_SAFE)),
    DOUBLE_JUMP(BOOTS, 5, A, null, secs(PerkValues.DOUBLE_JUMP_COOLDOWN)),
    AIR_STEP(BOOTS, 5, B, null, secs(PerkValues.AIR_STEP_TICKS)),

    EDGE(SWORD, 2, A, null, pct(PerkValues.EDGE)),
    FLOW(SWORD, 2, B, Attr.times(Attributes.ATTACK_SPEED, "speed", PerkValues.FLOW), pct(PerkValues.FLOW)),
    KEEN_EDGE(SWORD, 3, A, null, pct(PerkValues.KEEN_EDGE)),
    BLEED(SWORD, 3, B, null, num(PerkValues.BLEED_DAMAGE), secs(PerkValues.BLEED_TICKS)),
    EXECUTION(SWORD, 4, A, null, pct(PerkValues.EXECUTION), pct(PerkValues.EXECUTION_BELOW), pct(PerkValues.EXECUTION_BOSS)),
    SCYTHE(SWORD, 4, B, null, pct(PerkValues.SCYTHE)),
    STAR_BLADE(SWORD, 5, A, null, num(PerkValues.STAR_BLADE_EVERY), num(PerkValues.STAR_BLADE_RANGE), pct(PerkValues.STAR_BLADE)),
    SOUL_HARVEST(SWORD, 5, B, null, num(PerkValues.SOUL_HARVEST / 2)),

    HEFT(BATTLEAXE, 2, A, null, pct(PerkValues.HEFT)),
    WOODCUTTER(BATTLEAXE, 2, B, null, pct(PerkValues.WOODCUTTER)),
    CLEAVER(BATTLEAXE, 3, A, null, pct(PerkValues.CLEAVER), pct(PerkValues.CLEAVER)), // the armour ignored, the damage on a boss (decision B.14)
    CONCUSSION(BATTLEAXE, 3, B, null, secs(PerkValues.CONCUSSION_TICKS)),
    QUAKE(BATTLEAXE, 4, A, null, pct(PerkValues.QUAKE), num(PerkValues.QUAKE_RADIUS)),
    ARMORBREAKER(BATTLEAXE, 4, B, null, num(PerkValues.ARMORBREAKER), secs(PerkValues.ARMORBREAKER_TICKS), num(PerkValues.ARMORBREAKER_MAX), pct(PerkValues.ARMORBREAKER_BOSS)),
    EXECUTIONERS_AXE(BATTLEAXE, 5, A, null, pct(PerkValues.EXECUTIONERS_AXE)),
    WHIRLWIND(BATTLEAXE, 5, B, null, pct(PerkValues.WHIRLWIND), num(PerkValues.WHIRLWIND_RADIUS), secs(PerkValues.WHIRLWIND_COOLDOWN)),

    EFFICIENCY(MULTITOOL, 2, A, Attr.times(Attributes.BLOCK_BREAK_SPEED, "speed", PerkValues.EFFICIENCY), pct(PerkValues.EFFICIENCY)),
    FORTUNES_FAVOR(MULTITOOL, 2, B, null, num(PerkValues.FORTUNES_FAVOR)),
    LONG_REACH(MULTITOOL, 3, A, Attr.add(Attributes.BLOCK_INTERACTION_RANGE, "reach", PerkValues.LONG_REACH), num(PerkValues.LONG_REACH)),
    SMELTING(MULTITOOL, 3, B, null),
    TUNNELER(MULTITOOL, 4, A, null),
    LUMBERJACK(MULTITOOL, 4, B, null, num(PerkValues.LUMBERJACK_MAX)),
    VEIN_FINDER(MULTITOOL, 5, A, null, num(PerkValues.VEIN_FINDER_MAX)),
    MAGNET(MULTITOOL, 5, B, null, num(PerkValues.MAGNET_RADIUS)),

    TAUT_STRING(BOW, 2, A, null, pct(PerkValues.TAUT_STRING)),
    LIGHT_STEP(BOW, 2, B, null),
    EAGLE_EYE(BOW, 3, A, null, pct(PerkValues.EAGLE_EYE), pct(PerkValues.EAGLE_EYE_MAX)),
    SWIFT_ESCAPE(BOW, 3, B, null, pct(PerkValues.SWIFT_ESCAPE), secs(PerkValues.SWIFT_ESCAPE_TICKS)),
    VOLLEY(BOW, 4, A, null, num(PerkValues.VOLLEY_EVERY), pct(RangedValues.VOLLEY)),
    GALE_ARROW(BOW, 4, B, null, pct(PerkValues.GALE_ARROW)),
    COMET_ARROW(BOW, 5, A, null, num(PerkValues.COMET_EVERY), pct(PerkValues.COMET), num(PerkValues.COMET_RADIUS)),
    SKYHUNTER(BOW, 5, B, null, secs(PerkValues.SKYHUNTER_TICKS)),

    HEAVY_BOLT(CROSSBOW, 2, A, null, pct(PerkValues.HEAVY_BOLT)),
    QUICK_CRANK(CROSSBOW, 2, B, null, pct(PerkValues.QUICK_CRANK)),
    ARMOR_PIERCER(CROSSBOW, 3, A, null, pct(PerkValues.ARMOR_PIERCER), pct(PerkValues.ARMOR_PIERCER)), // the armour ignored, the damage on a boss
    NAIL_BOLT(CROSSBOW, 3, B, null, secs(PerkValues.NAIL_BOLT_TICKS), secs(PerkValues.NAIL_BOLT_EVERY)),
    BLAST_BOLT(CROSSBOW, 4, A, null, pct(PerkValues.BLAST_BOLT), num(PerkValues.BLAST_BOLT_RADIUS)),
    RUNNING_RELOAD(CROSSBOW, 4, B, null),
    SIEGE_BOLT(CROSSBOW, 5, A, null, pct(PerkValues.SIEGE_BOLT)),
    COVER(CROSSBOW, 5, B, null, pct(PerkValues.COVER));

    /** Every name, in English and German, fits this many pixels of the vanilla font (the Perks tab's two options a row). */
    public static final int NAME_MAX_WIDTH = 90;

    public final PerkKind kind;
    public final int stage;
    public final PerkOption option;
    private final @Nullable Attr item;
    private final List<Shown> shown;

    PerkId(PerkKind kind, int stage, PerkOption option, @Nullable Attr item, Shown... shown) {
        this.kind = kind;
        this.stage = stage;
        this.option = option;
        this.item = item;
        this.shown = List.of(shown);
    }

    /** The lower-case name: "hunters_sight". */
    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }

    public String nameKey() {
        return "perk.celestialascent." + key();
    }

    public String descKey() {
        return nameKey() + ".desc";
    }

    /** The unconditional item modifier this perk declares (applied in its kind's slot group), or null. */
    public @Nullable Attr itemModifier() {
        return item;
    }

    /** The numbers its text shows, in order. */
    public List<Shown> shown() {
        return shown;
    }

    /** The other option of the same kind and stage. */
    public PerkId other() {
        PerkId o = of(kind, stage, option.other());
        if (o == null) throw new IllegalStateException("no other option for " + this);
        return o;
    }

    /** The perk of a kind, stage (II to V) and option; null for NONE or another stage. */
    public static @Nullable PerkId of(PerkKind kind, int stage, PerkOption option) {
        if (option == PerkOption.NONE || stage < Perks.FIRST_STAGE || stage > Stages.MAX_STAGE) return null;
        return BY_PLACE[kind.ordinal()][stage - Perks.FIRST_STAGE][option == A ? 0 : 1];
    }

    /** A kind's eight perks, in stage order, A before B. */
    public static List<PerkId> of(PerkKind kind) {
        return BY_KIND.get(kind);
    }

    /** Every perk by its place, {@code [kind][stage - II][A 0, B 1]}: the dispatch asks it for every piece at every event. */
    private static final PerkId[][][] BY_PLACE = new PerkId[PerkKind.values().length][Stages.MAX_STAGE - Perks.FIRST_STAGE + 1][2];
    private static final Map<PerkKind, List<PerkId>> BY_KIND = new EnumMap<>(PerkKind.class);

    static {
        Map<PerkKind, List<PerkId>> lists = new EnumMap<>(PerkKind.class);
        for (PerkId id : values()) {
            BY_PLACE[id.kind.ordinal()][id.stage - Perks.FIRST_STAGE][id.option == A ? 0 : 1] = id;
            lists.computeIfAbsent(id.kind, k -> new ArrayList<>(8)).add(id);
        }
        for (PerkKind k : PerkKind.values()) BY_KIND.put(k, List.copyOf(lists.getOrDefault(k, List.of())));
    }
}

package com.celestialascent.evolution;

import com.celestialascent.CelestialAscent;
import com.celestialascent.armor.CelestialArmorItem;
import com.celestialascent.armor.SetId;
import com.celestialascent.core.CAReg;
import com.celestialascent.evolution.perk.Perks;
import com.celestialascent.evolution.socket.Sockets;
import com.celestialascent.weapons.CelestialWeapon;
import com.mojang.serialization.Codec;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.registries.DeferredHolder;

/**
 * The evolution stage of every piece of the five armour sets and every weapon and tool of the five tiers: a stage from I to
 * {@link #MAX_STAGE} ({@link #STAGE}), and the resonance fighting fills toward the next one ({@link #RESONANCE},
 * {@link Resonance}). Its costs are {@link EvolutionCosts}', its fixed values {@link StageValues}'. Both components keep the
 * ids they had in armor.ArmorStages, so old saves read unchanged.
 */
public final class Stages {
    private Stages() {}

    public static final int MAX_STAGE = 5;
    /** Resonance needed to leave each stage (index = the stage), up to MAX_STAGE - 1: spec §1.1. */
    private static final int[] REQUIRED = {0, 600, 1800, 4000, 8000};

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> STAGE =
            CAReg.COMPONENTS.registerComponentType("armor_stage", b -> b.persistent(Codec.intRange(1, MAX_STAGE)).networkSynchronized(ByteBufCodecs.VAR_INT));
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> RESONANCE =
            CAReg.COMPONENTS.registerComponentType("resonance", b -> b.persistent(Codec.intRange(0, Integer.MAX_VALUE)).networkSynchronized(ByteBufCodecs.VAR_INT));

    public static boolean evolves(ItemStack s) {
        return setOf(s.getItem()) != null;
    }

    /** The set (tier) of an evolving armour piece or weapon, or null. */
    public static SetId setOf(Item item) {
        if (item instanceof CelestialArmorItem a) return a.set;
        if (item instanceof CelestialWeapon w) return w.set();
        return null;
    }

    public static SetId setOf(ItemStack s) {
        return setOf(s.getItem());
    }

    public static int stage(ItemStack s) {
        return evolves(s) ? s.getOrDefault(STAGE.get(), 1) : 0;
    }

    public static int resonance(ItemStack s) {
        return s.getOrDefault(RESONANCE.get(), 0);
    }

    /** Resonance needed for the next stage, or 0 at the last stage. */
    public static int required(ItemStack s) {
        int st = stage(s);
        return st >= MAX_STAGE || st < 1 ? 0 : REQUIRED[st];
    }

    public static boolean ready(ItemStack s) {
        return evolves(s) && stage(s) < MAX_STAGE && resonance(s) >= required(s);
    }

    /** The evolved copy: next stage, resonance spent, fully repaired. */
    public static ItemStack evolve(ItemStack s) {
        ItemStack out = s.copy();
        out.set(STAGE.get(), Math.min(MAX_STAGE, stage(s) + 1));
        out.remove(RESONANCE.get());
        repair(out);
        return out;
    }

    /**
     * Repairs what a station made. A bow or crossbow gets a damage of 0, as a new one has it, and wears on. From every other
     * piece the component goes, as ever, and with it the wear: ItemStack.isDamageableItem asks for it, so a piece made at a
     * station takes no damage any more.
     */
    public static void repair(ItemStack s) {
        if (s.getItem() instanceof CelestialWeapon w && w.kind().ranged()) s.set(DataComponents.DAMAGE, 0);
        else s.remove(DataComponents.DAMAGE);
    }

    /** Clears stage and resonance (an armour piece upgraded into the next set starts over). */
    public static void reset(ItemStack s) {
        s.remove(STAGE.get());
        s.remove(RESONANCE.get());
    }

    /**
     * The stack as the boss gear score sees it (B1 spec §2): at stage I, without perks or sockets. A stage is earned by kills
     * (resonance, bosses above all), like the constellations, a perk by the stages, a socket's power by the bosses'
     * splitters; climbing the ladder must never make a boss tougher, so nothing a stage, a perk or a socket adds counts (the
     * weapons' damage, the armour's armour and toughness, a perk's health, whatever another handler reads from them). The
     * stack itself when it carries none of the three, else a copy without them: every stage above I, every perk (a pending
     * pick on a stage I piece too) and every socket.
     * <p>
     * The contract: these bonuses come from the STAGE, PERKS and SOCKETS components, through an ItemAttributeModifierEvent
     * handler or a player-level modifier, with ids {@link #isStageModifier} knows, never baked into the stack's
     * ATTRIBUTE_MODIFIERS; otherwise the gear score would count them.
     */
    public static ItemStack asFirstStage(ItemStack s) {
        if (!s.has(STAGE.get()) && !Perks.has(s) && !Sockets.has(s)) return s;
        ItemStack out = s.copy();
        out.remove(STAGE.get());
        Perks.clear(out);
        Sockets.clear(out);
        return out;
    }

    /** The path prefix of every attribute modifier a stage adds ({@link #modifierId}; {@link #isStageModifier}). */
    private static final String STAGE_MODIFIER = "stage_";

    /** A stage modifier's id: {@code celestialascent:stage_<path>}. */
    public static ResourceLocation modifierId(String path) {
        return ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, STAGE_MODIFIER + path);
    }

    /**
     * Whether an attribute modifier id is one a stage adds ({@code celestialascent:stage_...}), as
     * {@code Constellations.isModifier} tells the constellations' ids. The boss gear score drops these from a player's own
     * modifiers even when the item now in the slot no longer provides them (an equipment change applies a tick late). An
     * item's stage gives such an id, and so does a build (evolution.build.Build.modifierId: a perk's or a socket power's,
     * on the item or on the player), so the score leaves those out too.
     */
    public static boolean isStageModifier(ResourceLocation id) {
        return id.getNamespace().equals(CelestialAscent.MODID) && id.getPath().startsWith(STAGE_MODIFIER);
    }

    /**
     * The stage from which a model bone shows (client.StageBones, the art's armorlib.stage_level): k for a bone named
     * {@code stage<k>_...} with k from 2 to {@link #MAX_STAGE} (the bare prefix {@code stage<k>_} too, as the art's
     * stage_level reads it), else 1 (always shown).
     */
    public static int boneStage(String bone) {
        if (bone.length() >= 7 && bone.startsWith("stage") && bone.charAt(6) == '_') {
            int k = bone.charAt(5) - '0';
            if (k >= 2 && k <= MAX_STAGE) return k;
        }
        return 1;
    }
}

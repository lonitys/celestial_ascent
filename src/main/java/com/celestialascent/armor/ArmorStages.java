package com.celestialascent.armor;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.ascension.SplitterItem;
import com.celestialascent.core.station.StationRecipe;
import com.celestialascent.evolution.EvolutionCosts;
import com.celestialascent.evolution.Numerals;
import com.celestialascent.evolution.Resonance;
import com.celestialascent.evolution.StageValues;
import com.celestialascent.evolution.Stages;
import com.celestialascent.weapons.CelestialWeapon;
import com.celestialascent.weapons.WeaponKind;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.ItemAttributeModifierEvent;
import net.neoforged.neoforge.registries.DeferredHolder;

import java.util.ArrayList;
import java.util.List;

/**
 * Armour evolution: what is armour's own (a full set's stage, a piece's stage bonuses, the tooltip, the pieces), and one-line
 * delegates to the stage logic in evolution/ for everything older callers ask this class for. Every piece of the five sets,
 * and every weapon and tool of the five tiers, has a stage ({@link Stages}); fighting fills its resonance
 * ({@link Resonance}); once full, the evolution is completed at a station ({@link EvolutionCosts}). Each armour stage adds
 * armour and toughness ({@link StageValues}), shows new model parts (bones named stage2_ and up) and, for a full set,
 * strengthens the set ability by the lowest stage among the four pieces.
 */
@EventBusSubscriber(modid = CelestialAscent.MODID)
public final class ArmorStages {
    private ArmorStages() {}

    public static final int MAX_STAGE = Stages.MAX_STAGE;
    // CelestialAscent registers the stage and resonance components by reading this field (it initialises Stages): keep it, or move that point.
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> STAGE = Stages.STAGE;
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> RESONANCE = Stages.RESONANCE;
    /** Resonance a multitool gains per ore block mined. */
    public static final int ORE_RESONANCE = Resonance.ORE_RESONANCE;

    public static boolean evolves(ItemStack s) {
        return Stages.evolves(s);
    }

    public static int stage(ItemStack s) {
        return Stages.stage(s);
    }

    public static int resonance(ItemStack s) {
        return Stages.resonance(s);
    }

    public static int required(ItemStack s) {
        return Stages.required(s);
    }

    public static boolean ready(ItemStack s) {
        return Stages.ready(s);
    }

    public static void reset(ItemStack s) {
        Stages.reset(s);
    }

    public static ItemStack asFirstStage(ItemStack s) {
        return Stages.asFirstStage(s);
    }

    public static boolean isStageModifier(ResourceLocation id) {
        return Stages.isStageModifier(id);
    }

    public static void recipes() {
        EvolutionCosts.recipes();
    }

    public static int worth(LivingEntity victim) {
        return Resonance.worth(victim);
    }

    public static List<ItemStack> addResonance(Player p, int amount) {
        return Resonance.addResonance(p, amount);
    }

    public static boolean resonate(ItemStack s, int amount, Level level) {
        return Resonance.resonate(s, amount, level);
    }

    public static void resonateHeld(ServerPlayer p, ItemStack s, int amount) {
        Resonance.resonateHeld(p, s, amount);
    }

    /** Lowest stage among a full set's pieces (0 without a full set): the set ability's strength. */
    public static int setStage(LivingEntity e) {
        if (ArmorSets.fullSet(e) == null) return 0;
        int min = MAX_STAGE;
        for (ItemStack s : ArmorSets.pieces(e)) min = Math.min(min, stage(s));
        return min;
    }

    // ------------------------------------------------------------------ stats

    /** Each stage adds armour and toughness to the piece, and from stage III some knockback resistance ({@link StageValues}). */
    @SubscribeEvent
    public static void attributes(ItemAttributeModifierEvent e) {
        ItemStack s = e.getItemStack();
        int st = stage(s);
        if (st < 2 || !(s.getItem() instanceof CelestialArmorItem a)) return;
        EquipmentSlot slot = a.getEquipmentSlot();
        EquipmentSlotGroup group = EquipmentSlotGroup.bySlot(slot);
        String n = slot.getName();
        e.addModifier(Attributes.ARMOR, new AttributeModifier(Stages.modifierId("armor_" + n), StageValues.armor(st), AttributeModifier.Operation.ADD_VALUE), group);
        e.addModifier(Attributes.ARMOR_TOUGHNESS, new AttributeModifier(Stages.modifierId("toughness_" + n), StageValues.toughness(st), AttributeModifier.Operation.ADD_VALUE), group);
        if (StageValues.knockback(st) > 0) {
            e.addModifier(Attributes.KNOCKBACK_RESISTANCE, new AttributeModifier(Stages.modifierId("knockback_" + n), StageValues.knockback(st),
                    AttributeModifier.Operation.ADD_VALUE), group);
        }
    }

    // ------------------------------------------------------------------ tooltip

    /** Stage, resonance bar and what the next evolution needs, a line each. */
    public static void tooltip(ItemStack s, List<Component> lines) {
        tooltip(s, lines, false);
    }

    /**
     * {@link #tooltip(ItemStack, List)}; with {@code shared}, for a page short of room (evolution.build.BuildTooltip.paged),
     * the stage shares its line: with its resonance; at full resonance with the station and the materials alone, as "Ready"
     * says that it is full; at stage V with "Fully evolved" and an armour piece's ward.
     */
    public static void tooltip(ItemStack s, List<Component> lines, boolean shared) {
        int st = stage(s);
        if (st < 1) return;
        Component stage = Component.translatable("tooltip.celestialascent.stage", Numerals.roman(st))
                .withStyle(st >= MAX_STAGE ? ChatFormatting.LIGHT_PURPLE : ChatFormatting.AQUA);
        if (st >= MAX_STAGE) {
            stageLines(lines, stage, Component.literal(" ").append(Component.translatable("tooltip.celestialascent.max_stage")).withStyle(ChatFormatting.DARK_PURPLE), shared);
            if (shared && s.getItem() instanceof CelestialArmorItem) {
                Component ward = Component.translatable("tooltip.celestialascent.stage_ward_short", Math.round(StageValues.ward(st) * 100)).withStyle(ChatFormatting.AQUA);
                lines.add(com.celestialascent.evolution.build.BuildTooltip.beside(lines.removeLast(), ward));
            }
            return;
        }
        int res = resonance(s), need = required(s);
        // Clamped: a hand-made stack may hold more resonance than its stage needs.
        int filled = net.minecraft.util.Mth.clamp(Math.round(20f * res / need), 0, 20);
        EvolutionCosts.Step next = res >= need ? EvolutionCosts.step(s) : null;
        Component bar = Component.literal("|".repeat(filled)).withStyle(ChatFormatting.LIGHT_PURPLE)
                .append(Component.literal("|".repeat(20 - filled)).withStyle(ChatFormatting.DARK_GRAY));
        if (!shared || next == null) stageLines(lines, stage, Component.literal(" ").append(bar).append(Component.literal(" ")).append(
                Component.translatable("tooltip.celestialascent.resonance", res, need).withStyle(ChatFormatting.GRAY)), shared);
        if (next != null) {
            Component station = new ItemStack(next.stationBlock().get()).getHoverName();
            MutableComponent ready = Component.literal(" ").append(Component.translatable("tooltip.celestialascent.ready", station)).withStyle(ChatFormatting.GREEN);
            if (shared) stageLines(lines, stage, ready, true);
            else lines.add(ready);
            boolean first = true;
            for (StationRecipe.Mat m : next.mats()) {
                ItemStack[] options = m.ingredient().getItems();
                if (options.length == 0) continue;
                // Every item the slot takes (two splitters of any listed boss, any core), each named once; splitters that
                // differ only by boss as one name with the bosses joined.
                MutableComponent line = Component.literal((!shared ? "   " : first ? " · " : ", ") + m.count() + " × ").withStyle(ChatFormatting.GRAY);
                first = false;
                if (shared) ready.append(line);
                else lines.add(line);
                Component splitters = SplitterItem.nameOfAny(options);
                if (splitters != null) {
                    line.append(splitters);
                    continue;
                }
                List<String> named = new ArrayList<>();
                for (ItemStack o : options) {
                    String key = o.getHoverName().getString();
                    if (named.contains(key)) continue;
                    if (!named.isEmpty()) line.append(" / ");
                    line.append(o.getHoverName());
                    named.add(key);
                }
            }
        } else {
            String hint = !(s.getItem() instanceof CelestialWeapon w) ? "resonance_hint" : w.kind() == WeaponKind.MULTITOOL ? "resonance_hint_tool" : "resonance_hint_weapon";
            lines.add(Component.literal(" ").append(Component.translatable("tooltip.celestialascent." + hint)).withStyle(ChatFormatting.DARK_GRAY));
        }
    }

    /** The stage and its state (its resonance, that it is ready or the last): a line each, or one. */
    private static void stageLines(List<Component> lines, Component stage, Component state, boolean shared) {
        if (shared) {
            lines.add(Component.empty().append(stage).append(Component.literal(" ·").withStyle(ChatFormatting.DARK_GRAY)).append(state));
        } else {
            lines.add(stage);
            lines.add(state);
        }
    }

    /** All evolvable armour items (for tests and the codex). */
    public static List<Item> pieces() {
        List<Item> out = new ArrayList<>();
        for (var holder : com.celestialascent.core.CAReg.ITEMS.getEntries()) if (holder.get() instanceof CelestialArmorItem) out.add(holder.get());
        return out;
    }
}

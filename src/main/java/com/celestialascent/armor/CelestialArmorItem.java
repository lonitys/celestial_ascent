package com.celestialascent.armor;

import com.celestialascent.armor.client.CelestialArmorRenderer;
import net.minecraft.ChatFormatting;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.Unbreakable;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.animatable.GeoItem;
import software.bernie.geckolib.animatable.client.GeoRenderProvider;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.List;
import java.util.function.Consumer;

/**
 * Armor piece of one of the five sets, rendered as a 3D GeckoLib model
 * (geo/item/armor/&lt;set&gt;_armor.geo.json, textures/item/armor/&lt;set&gt;_armor[variant].png).
 */
public class CelestialArmorItem extends ArmorItem implements GeoItem {
    private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("idle");
    public final SetId set;
    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

    public CelestialArmorItem(SetId set, Type type, Properties props) {
        super(ArmorTiers.material(set), type, configure(set, type, props));
        this.set = set;
    }

    private static Properties configure(SetId set, Type type, Properties p) {
        p = p.stacksTo(1).rarity(set.rarity).fireResistant();
        if (set.durability > 0) {
            p = p.durability(type.getDurability(set.durability));
        } else {
            p = p.component(DataComponents.UNBREAKABLE, new Unbreakable(false));
        }
        return p;
    }

    /** Texture suffix for this stack (e.g. titan element); "" for the default texture. */
    public String textureVariant(ItemStack stack) {
        return "";
    }

    /** Crafting repair builds a new stack: never for a piece above stage I or with perks or sockets (BuildGuards.repairable). */
    @Override
    public boolean isRepairable(ItemStack stack) {
        return super.isRepairable(stack) && com.celestialascent.evolution.build.BuildGuards.repairable(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> lines, TooltipFlag flag) {
        // From stage II on two pages (evolution.build.BuildTooltip): the piece, and with Shift held its set.
        boolean paged = com.celestialascent.evolution.build.BuildTooltip.paged(stack);
        if (!paged || flag.hasShiftDown()) setLines(stack, lines);
        else lines.add(com.celestialascent.evolution.build.BuildTooltip.beside(setName(stack), com.celestialascent.evolution.build.BuildTooltip.hint(stack)));
        if (!paged || !flag.hasShiftDown()) {
            ArmorStages.tooltip(stack, lines, paged);
            // Stages IV and V: this piece's share of the stage ward (evolution.StageWard), which the armour caps leave alone.
            // At stage V of a page short of room the stage's line has it already.
            double ward = com.celestialascent.evolution.StageValues.ward(ArmorStages.stage(stack));
            if (ward > 0 && !(paged && ArmorStages.stage(stack) >= ArmorStages.MAX_STAGE)) {
                lines.add(Component.literal(" ").append(Component.translatable("tooltip.celestialascent.stage_ward", Math.round(ward * 100)))
                        .withStyle(ChatFormatting.AQUA));
            }
            // C2: the piece's perks and sockets, after its stage's lines (ArmorStages.tooltip's first two stay where tests pin them).
            com.celestialascent.evolution.build.BuildTooltip.append(stack, lines);
        }
        super.appendHoverText(stack, ctx, lines, flag);
    }

    /** The set the piece belongs to, for the piece's own page: its first line, with the hint at the page behind Shift. */
    protected Component setName(ItemStack stack) {
        return Component.translatable("tooltip.celestialascent.set_name." + set.key).withStyle(ChatFormatting.GOLD);
    }

    /** What the set does: its lines, the 2-piece bonus, what its ability gains at set stages II to V. */
    private void setLines(ItemStack stack, List<Component> lines) {
        lines.add(Component.translatable("tooltip.celestialascent.set." + set.key).withStyle(ChatFormatting.GOLD));
        for (int i = 1; i <= 6; i++) {
            String key = "tooltip.celestialascent.set." + set.key + "." + i;
            if (!net.minecraft.locale.Language.getInstance().has(key)) break;
            lines.add(Component.literal(" ").append(Component.translatable(key)).withStyle(ChatFormatting.GRAY));
        }
        // The 2-piece bonus: any two pieces of this set.
        lines.add(Component.literal(" ").append(Component.translatable("tooltip.celestialascent.set2." + set.key)).withStyle(ChatFormatting.GRAY));
        // What the set ability gains at set stages II to V (the lowest stage of the four pieces counts).
        for (int st = 2; st <= ArmorStages.MAX_STAGE; st++) {
            boolean active = ArmorStages.stage(stack) >= st;
            lines.add(Component.literal(" ").append(Component.translatable("tooltip.celestialascent.set_stage." + set.key + "." + st,
                            com.celestialascent.evolution.Numerals.roman(st)))
                    .withStyle(active ? ChatFormatting.AQUA : ChatFormatting.DARK_GRAY));
        }
    }

    @Override
    public void createGeoRenderer(Consumer<GeoRenderProvider> consumer) {
        consumer.accept(new GeoRenderProvider() {
            private CelestialArmorRenderer renderer;

            @Override
            public <T extends LivingEntity> HumanoidModel<?> getGeoArmorRenderer(@Nullable T entity, ItemStack stack,
                                                                                 @Nullable EquipmentSlot slot, @Nullable HumanoidModel<T> original) {
                if (renderer == null) renderer = new CelestialArmorRenderer(set);
                return renderer;
            }
        });
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "idle", 0, state -> state.setAndContinue(IDLE)));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }
}

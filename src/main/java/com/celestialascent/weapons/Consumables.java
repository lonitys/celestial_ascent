package com.celestialascent.weapons;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.core.CAReg;
import com.celestialascent.core.Content;
import com.celestialascent.core.ModConfig;
import com.celestialascent.titans.Titans;
import com.mojang.serialization.Codec;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.brewing.RegisterBrewingRecipesEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

import java.util.List;

/**
 * Boss-fight consumables. Celestial Oil coats a weapon for 5 minutes (1.25x against bosses, shown by the
 * enchantment glint and the tooltip). The Potion of Steadfastness takes 40% off the damage of boss ultimates.
 */
@EventBusSubscriber(modid = CelestialAscent.MODID)
public final class Consumables {
    private Consumables() {}

    /** Game time at which a weapon's Celestial Oil runs out. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Long>> OIL =
            CAReg.COMPONENTS.registerComponentType("celestial_oil", b -> b.persistent(Codec.LONG).networkSynchronized(ByteBufCodecs.VAR_LONG));

    public static final DeferredItem<CelestialOilItem> CELESTIAL_OIL = Content.itemAfter("celestial_oil",
            () -> new CelestialOilItem(new Item.Properties().rarity(Rarity.RARE).stacksTo(16)), Titans.TITAN_SHARD);

    /** The steadfast effect has no behaviour of its own; the damage event below reads it. */
    public static final DeferredHolder<MobEffect, MobEffect> STEADFAST = CAReg.MOB_EFFECTS.register("steadfast",
            () -> new MobEffect(MobEffectCategory.BENEFICIAL, 0xFFC83C) {});

    public static final int STEADFAST_TICKS = 3 * 60 * 20, LONG_STEADFAST_TICKS = 8 * 60 * 20;
    public static final float STEADFAST_REDUCTION = 0.40f;

    // Visible instances, so the potion takes the effect's gold colour; the swirls are switched off below.
    public static final DeferredHolder<Potion, Potion> STEADFAST_POTION = CAReg.POTIONS.register("steadfast",
            () -> new Potion("steadfast", new MobEffectInstance(STEADFAST, STEADFAST_TICKS)));
    public static final DeferredHolder<Potion, Potion> LONG_STEADFAST_POTION = CAReg.POTIONS.register("long_steadfast",
            () -> new Potion("steadfast", new MobEffectInstance(STEADFAST, LONG_STEADFAST_TICKS)));

    static {
        // The potions follow the oil in the creative tab.
        CAReg.TAB_EXTRAS.put(CELESTIAL_OIL, List.of(
                () -> PotionContents.createItemStack(Items.POTION, STEADFAST_POTION),
                () -> PotionContents.createItemStack(Items.POTION, LONG_STEADFAST_POTION),
                () -> PotionContents.createItemStack(Items.SPLASH_POTION, STEADFAST_POTION),
                () -> PotionContents.createItemStack(Items.LINGERING_POTION, STEADFAST_POTION)));
    }

    // ------------------------------------------------------------------ oil

    public static int oilTicks() {
        try {
            return ModConfig.OIL_SECONDS.get() * 20;
        } catch (IllegalStateException notLoaded) {
            return ModConfig.OIL_SECONDS.getDefault() * 20;
        }
    }

    /** Anything that fights or digs: swords, axes, pickaxes, shovels, hoes, maces, tridents and our weapons. */
    public static boolean oilable(ItemStack s) {
        return s.is(Weapons.WEAPONS) || s.is(ItemTags.WEAPON_ENCHANTABLE) || s.is(ItemTags.MINING_ENCHANTABLE) || s.is(ItemTags.TRIDENT_ENCHANTABLE);
    }

    /** True while the stack's oil lasts. */
    public static boolean oiled(ItemStack s, long gameTime) {
        Long until = s.get(OIL.get());
        return until != null && gameTime < until;
    }

    /** Coats a weapon: oil until now + oilSeconds, with the enchantment glint as the visible sign. */
    public static void applyOil(ItemStack weapon, long gameTime) {
        weapon.set(OIL.get(), gameTime + oilTicks());
        weapon.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
    }

    /** Removes run-out oil (and its glint) from a stack. True if something changed. */
    public static boolean expire(ItemStack s, long gameTime) {
        Long until = s.get(OIL.get());
        if (until == null || gameTime < until) return false;
        s.remove(OIL.get());
        s.remove(DataComponents.ENCHANTMENT_GLINT_OVERRIDE);
        return true;
    }

    @SubscribeEvent
    public static void tick(PlayerTickEvent.Post e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || p.tickCount % 20 != 0) return;
        long now = p.level().getGameTime();
        var inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            if (!s.isEmpty() && expire(s, now) && (s == p.getMainHandItem() || s == p.getOffhandItem())) {
                p.displayClientMessage(Component.translatable("message.celestialascent.oil_expired", s.getHoverName()).withStyle(ChatFormatting.GRAY), true);
            }
        }
    }

    /** Right-click with the oil while the other hand holds a weapon or tool. */
    public static class CelestialOilItem extends Item {
        public CelestialOilItem(Properties props) {
            super(props);
        }

        @Override
        public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
            ItemStack oil = player.getItemInHand(hand);
            ItemStack weapon = player.getItemInHand(hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND);
            if (!oilable(weapon)) {
                if (!level.isClientSide) player.displayClientMessage(Component.translatable("message.celestialascent.oil_needs_weapon"), true);
                return InteractionResultHolder.fail(oil);
            }
            if (!level.isClientSide) {
                applyOil(weapon, level.getGameTime());
                oil.consume(1, player);
                level.playSound(null, player.blockPosition(), SoundEvents.BREWING_STAND_BREW, SoundSource.PLAYERS, 0.8f, 1.3f);
                level.playSound(null, player.blockPosition(), SoundEvents.HONEY_BLOCK_SLIDE, SoundSource.PLAYERS, 0.8f, 1.1f);
                player.displayClientMessage(Component.translatable("message.celestialascent.oil_applied", weapon.getHoverName(), oilTicks() / 1200)
                        .withStyle(ChatFormatting.GOLD), true);
            }
            return InteractionResultHolder.sidedSuccess(oil, level.isClientSide);
        }

        @Override
        public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> lines, TooltipFlag flag) {
            lines.add(Component.translatable("tooltip.celestialascent.celestial_oil", oilTicks() / 1200).withStyle(ChatFormatting.GRAY));
            lines.add(Component.translatable("tooltip.celestialascent.celestial_oil.use").withStyle(ChatFormatting.DARK_GRAY));
        }
    }

    // ------------------------------------------------------------------ steadfast

    /** A brewing mix: base potion + ingredient -> potion. */
    public record Mix(net.minecraft.core.Holder<Potion> from, java.util.function.Supplier<? extends net.minecraft.world.level.ItemLike> ingredient,
                      net.minecraft.core.Holder<Potion> to) {}

    /** Our brewing mixes, registered below and checked by the EMC GameTest. */
    public static final List<Mix> MIXES = List.of(
            new Mix(Potions.AWKWARD, Titans.TITAN_SHARD, STEADFAST_POTION),
            new Mix(STEADFAST_POTION, () -> Items.REDSTONE, LONG_STEADFAST_POTION));

    @SubscribeEvent
    public static void brewing(RegisterBrewingRecipesEvent e) {
        for (Mix m : MIXES) e.getBuilder().addMix(m.from(), m.ingredient().get().asItem(), m.to());
    }

    /** Particle-free: steadfast shows its icon, never swirls. Neo: EffectParticleModificationEvent. */
    @SubscribeEvent
    public static void noSwirls(net.neoforged.neoforge.event.entity.living.EffectParticleModificationEvent e) {
        if (e.getEffect().is(STEADFAST)) e.setVisible(false);
    }

    /** Steadfast: 40% less damage from a boss ultimate (nothing else). */
    @SubscribeEvent
    public static void steadfast(LivingIncomingDamageEvent e) {
        if (!e.getEntity().hasEffect(STEADFAST)) return;
        if (e.getSource().getEntity() instanceof CelestialBoss boss && boss.dealingUltimate()) e.setAmount(e.getAmount() * (1 - STEADFAST_REDUCTION));
    }

    public static void init() {
        // Crafted: the oil takes its EMC from its recipe, the steadfast potions from their brewing (see compat.Emc).
    }
}

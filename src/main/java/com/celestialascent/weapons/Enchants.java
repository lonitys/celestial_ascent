package com.celestialascent.weapons;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.economy.CoinTier;
import com.celestialascent.economy.Professions;
import com.celestialascent.weapons.ranged.Shot;
import net.minecraft.advancements.critereon.EntityPredicate;
import net.minecraft.advancements.critereon.EntityTypePredicate;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.worldgen.BootstrapContext;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.EnchantmentTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.EnchantedBookItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentEffectComponents;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.minecraft.world.item.enchantment.LevelBasedValue;
import net.minecraft.world.item.enchantment.effects.AddValue;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.predicates.LootItemEntityPropertyCondition;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

import java.util.List;
import java.util.Optional;

/**
 * The four treasure enchantments. They are data-driven (datagen writes them from {@link #bootstrap}): Celestial Bane
 * is pure JSON, the other three are markers read here. They come from boss loot (BossDrops) and the Relic Dealer.
 */
@EventBusSubscriber(modid = CelestialAscent.MODID)
public final class Enchants {
    private Enchants() {}

    private static ResourceKey<Enchantment> key(String name) {
        return ResourceKey.create(Registries.ENCHANTMENT, ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, name));
    }

    /**
     * +2.5 damage per level against bosses (tag celestialascent:bosses). A shot of our bows and crossbows counts it in its own
     * damage (ShotDamage), so its effect leaves those out (Shot.NotAShot).
     */
    public static final ResourceKey<Enchantment> CELESTIAL_BANE = key("celestial_bane");
    /** Its damage per level on a sword's hit; an arrow and a bolt get RangedValues.factor of it. */
    public static final float BANE_DAMAGE = 2.5f;
    /** What Celestial Bane does not go with: vanilla's damage enchantments, as Sharpness, and Power. */
    public static final TagKey<Enchantment> BANE_EXCLUSIVE = TagKey.create(Registries.ENCHANTMENT,
            ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "exclusive_set/celestial_bane"));
    /** For 6/8/10 s after a boss changes stage, hits on it do +20/35/50%. */
    public static final ResourceKey<Enchantment> STAGE_BREAKER = key("stage_breaker");
    /** 6% less damage per level from mod-boss attacks, at most 40% across all pieces. */
    public static final ResourceKey<Enchantment> STARWARD = key("starward");
    /** +25% resonance per level for the enchanted item. */
    public static final ResourceKey<Enchantment> RESONANCE = key("resonance");

    /** All four, in the order books are listed. */
    public static final List<ResourceKey<Enchantment>> ALL = List.of(CELESTIAL_BANE, STAGE_BREAKER, STARWARD, RESONANCE);

    public static int maxLevel(ResourceKey<Enchantment> key) {
        return key == CELESTIAL_BANE ? 5 : key == STARWARD ? 4 : 3;
    }

    private static final int[] BREAKER_SECONDS = {6, 8, 10};
    private static final float[] BREAKER_BONUS = {0.20f, 0.35f, 0.50f};
    public static final float STARWARD_PER_LEVEL = 0.06f;
    public static final float STARWARD_CAP = 0.40f;
    public static final float RESONANCE_PER_LEVEL = 0.25f;

    public static int breakerSeconds(int level) {
        return BREAKER_SECONDS[Math.min(3, Math.max(1, level)) - 1];
    }

    public static float breakerBonus(int level) {
        return BREAKER_BONUS[Math.min(3, Math.max(1, level)) - 1];
    }

    // ------------------------------------------------------------------ datagen

    public static void bootstrap(BootstrapContext<Enchantment> ctx) {
        HolderGetter<Item> items = ctx.lookup(Registries.ITEM);
        HolderGetter<Enchantment> enchantments = ctx.lookup(Registries.ENCHANTMENT);
        register(ctx, CELESTIAL_BANE, Enchantment.enchantment(Enchantment.definition(items.getOrThrow(Weapons.WEAPON_ENCHANTABLE),
                        2, 5, Enchantment.dynamicCost(5, 8), Enchantment.dynamicCost(25, 8), 4, EquipmentSlotGroup.MAINHAND))
                .exclusiveWith(enchantments.getOrThrow(BANE_EXCLUSIVE))
                .withEffect(EnchantmentEffectComponents.DAMAGE, new AddValue(LevelBasedValue.perLevel(BANE_DAMAGE)),
                        LootItemEntityPropertyCondition.hasProperties(LootContext.EntityTarget.THIS,
                                EntityPredicate.Builder.entity().entityType(EntityTypePredicate.of(Weapons.BOSSES)))
                                .and(() -> Shot.NotAShot.INSTANCE)));
        register(ctx, STAGE_BREAKER, Enchantment.enchantment(Enchantment.definition(items.getOrThrow(Weapons.WEAPON_ENCHANTABLE),
                2, 3, Enchantment.dynamicCost(10, 10), Enchantment.dynamicCost(40, 10), 4, EquipmentSlotGroup.MAINHAND)));
        register(ctx, STARWARD, Enchantment.enchantment(Enchantment.definition(items.getOrThrow(ItemTags.ARMOR_ENCHANTABLE),
                        2, 4, Enchantment.dynamicCost(10, 9), Enchantment.dynamicCost(30, 9), 4, EquipmentSlotGroup.ARMOR))
                .exclusiveWith(enchantments.getOrThrow(EnchantmentTags.ARMOR_EXCLUSIVE)));
        register(ctx, RESONANCE, Enchantment.enchantment(Enchantment.definition(items.getOrThrow(Weapons.RESONANCE_ENCHANTABLE),
                2, 3, Enchantment.dynamicCost(15, 9), Enchantment.dynamicCost(65, 9), 4, EquipmentSlotGroup.ANY)));
    }

    private static void register(BootstrapContext<Enchantment> ctx, ResourceKey<Enchantment> key, Enchantment.Builder builder) {
        ctx.register(key, builder.build(key.location()));
    }

    // ------------------------------------------------------------------ lookups

    public static Optional<Holder.Reference<Enchantment>> holder(Level level, ResourceKey<Enchantment> key) {
        return level.registryAccess().registryOrThrow(Registries.ENCHANTMENT).getHolder(key);
    }

    /** Level of one of our enchantments on a stack (0 if absent or the level has no registry yet). */
    public static int level(ItemStack s, ResourceKey<Enchantment> key, Level level) {
        if (s.isEmpty() || level == null) return 0;
        return holder(level, key).map(h -> EnchantmentHelper.getItemEnchantmentLevel(h, s)).orElse(0);
    }

    /** An enchanted book of one of our enchantments. */
    public static ItemStack book(HolderLookup.RegistryLookup<Enchantment> lookup, ResourceKey<Enchantment> key, int lvl) {
        return lookup.get(key).map(h -> EnchantedBookItem.createForEnchantment(new EnchantmentInstance(h, lvl))).orElse(ItemStack.EMPTY);
    }

    /** Book for recipe viewers, from whatever registries are at hand (client or server). */
    public static ItemStack displayBook(ResourceKey<Enchantment> key, int lvl) {
        // Neo: CommonHooks.resolveLookup finds the server's or the client's registries.
        HolderLookup.RegistryLookup<Enchantment> lookup = CommonHooks.resolveLookup(Registries.ENCHANTMENT);
        return lookup == null ? ItemStack.EMPTY : book(lookup, key, lvl);
    }

    // ------------------------------------------------------------------ effects

    /** Resonance: 1 + 25% per level. */
    public static float resonanceFactor(ItemStack s, Level level) {
        return 1 + RESONANCE_PER_LEVEL * level(s, RESONANCE, level);
    }

    /**
     * Stage Breaker on the weapon, inside the window after the boss's last stage change: 1.2 / 1.35 / 1.5. The window opens
     * when the change is complete, at the end of its TRANSITION scene ({@link CelestialBoss#ticksSinceStageChange}).
     */
    public static float stageBreaker(CelestialBoss boss, ItemStack weapon) {
        int lvl = level(weapon, STAGE_BREAKER, boss.level());
        if (lvl <= 0 || boss.ticksSinceStageChange() > breakerSeconds(lvl) * 20L) return 1f;
        return 1 + breakerBonus(lvl);
    }

    /** Starward across the four armor slots: 6% per level, at most 40%. */
    public static float starwardReduction(Player p) {
        int total = 0;
        for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            total += level(p.getItemBySlot(slot), STARWARD, p.level());
        }
        return Math.min(STARWARD_CAP, total * STARWARD_PER_LEVEL);
    }

    /** Starward: less damage from anything a mod boss deals (its attacks, its projectiles, its ultimate). */
    @SubscribeEvent
    public static void starward(LivingIncomingDamageEvent e) {
        if (!(e.getEntity() instanceof Player p) || !(e.getSource().getEntity() instanceof CelestialBoss)) return;
        float r = starwardReduction(p);
        if (r > 0) e.setAmount(e.getAmount() * (1 - r));
    }

    // ------------------------------------------------------------------ where to get them

    /** Levels a boss's book rolls: titans the lower half of each range, later bosses up to the maximum. */
    public static int lootMaxLevel(ResourceKey<Enchantment> key, boolean lowerHalf) {
        int max = maxLevel(key);
        return lowerHalf ? (max + 1) / 2 : max;
    }

    /** The Relic Dealer sells every book at level I (Journeyman, 2 Titan Asters) and level II (Master, 1 Ender Aster). */
    public static void init() {
        for (ResourceKey<Enchantment> key : ALL) {
            bookTrade(key, 1, 3, CoinTier.TITAN, 2);
            bookTrade(key, 2, 5, CoinTier.ENDER, 1);
        }
    }

    private static void bookTrade(ResourceKey<Enchantment> key, int lvl, int villagerLevel, CoinTier coin, int price) {
        Professions.trade(Professions.RELIC_DEALER, villagerLevel, (trader, random) -> {
                    ItemStack book = book(trader.level().registryAccess().lookupOrThrow(Registries.ENCHANTMENT), key, lvl);
                    return book.isEmpty() ? null : new MerchantOffer(new ItemCost(Professions.coin(coin), price), book, 3, 20, 0.05f);
                },
                new Professions.TradeDisplay(villagerLevel, () -> new ItemStack(Professions.coin(coin), price), () -> ItemStack.EMPTY, () -> displayBook(key, lvl)));
    }
}

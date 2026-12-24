package com.celestialascent.core;

import com.celestialascent.CelestialAscent;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/** Shared deferred registers. Content modules add entries from their own classes. */
public final class CAReg {
    private CAReg() {}
    private static final String M = CelestialAscent.MODID;

    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(M);
    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(M);
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, M);
    public static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE, M);
    public static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, M);
    public static final DeferredRegister.DataComponents COMPONENTS = DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, M);
    public static final DeferredRegister<AttachmentType<?>> ATTACHMENTS = DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, M);
    public static final DeferredRegister<ArmorMaterial> ARMOR_MATERIALS = DeferredRegister.create(Registries.ARMOR_MATERIAL, M);
    public static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, M);
    public static final DeferredRegister<PoiType> POI = DeferredRegister.create(Registries.POINT_OF_INTEREST_TYPE, M);
    public static final DeferredRegister<VillagerProfession> PROFESSIONS = DeferredRegister.create(Registries.VILLAGER_PROFESSION, M);
    public static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(Registries.SOUND_EVENT, M);
    public static final DeferredRegister<net.minecraft.world.effect.MobEffect> MOB_EFFECTS = DeferredRegister.create(Registries.MOB_EFFECT, M);
    public static final DeferredRegister<net.minecraft.world.item.alchemy.Potion> POTIONS = DeferredRegister.create(Registries.POTION, M);
    public static final DeferredRegister<net.minecraft.world.level.levelgen.structure.StructureType<?>> STRUCTURE_TYPES =
            DeferredRegister.create(Registries.STRUCTURE_TYPE, M);
    /** Structure processors (the ruins' foundation, cover and steps, {@link com.celestialascent.ruins.Ruins}). */
    public static final DeferredRegister<net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType> STRUCTURE_PIECES =
            DeferredRegister.create(Registries.STRUCTURE_PIECE, M);
    public static final DeferredRegister<net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorType<?>> STRUCTURE_PROCESSORS =
            DeferredRegister.create(Registries.STRUCTURE_PROCESSOR, M);
    /** Loot conditions (the arena edit condition, {@link com.celestialascent.boss.ArenaLoot}). */
    public static final DeferredRegister<net.minecraft.world.level.storage.loot.predicates.LootItemConditionType> LOOT_CONDITIONS =
            DeferredRegister.create(Registries.LOOT_CONDITION_TYPE, M);
    /** Global loot modifier codecs (no drops from boss-placed blocks, {@link com.celestialascent.boss.ArenaLoot}). */
    public static final DeferredRegister<com.mojang.serialization.MapCodec<? extends net.neoforged.neoforge.common.loot.IGlobalLootModifier>> LOOT_MODIFIERS =
            DeferredRegister.create(NeoForgeRegistries.Keys.GLOBAL_LOOT_MODIFIER_SERIALIZERS, M);

    /** The trade city: a jigsaw structure that only starts on flat, dry ground. */
    public static final DeferredHolder<net.minecraft.world.level.levelgen.structure.StructureType<?>,
            net.minecraft.world.level.levelgen.structure.StructureType<com.celestialascent.economy.CityStructure>> CITY_STRUCTURE =
            STRUCTURE_TYPES.register("city", () -> () -> com.celestialascent.economy.CityStructure.CODEC);

    /**
     * A boss attack's warning zone (telegraph decal, {@link com.celestialascent.boss.WarningZone}): no hitbox, never
     * saved or summoned, tracked as far as it is drawn (96 blocks) and never resent, because it never moves.
     */
    public static final DeferredHolder<EntityType<?>, EntityType<com.celestialascent.boss.WarningZone>> WARNING_ZONE = ENTITIES.register("warning_zone",
            () -> EntityType.Builder.<com.celestialascent.boss.WarningZone>of(com.celestialascent.boss.WarningZone::new, net.minecraft.world.entity.MobCategory.MISC)
                    .sized(0f, 0f).noSave().noSummon().fireImmune().clientTrackingRange(6).updateInterval(Integer.MAX_VALUE).build("warning_zone"));

    /** Items shown in the creative tab, in registration order. */
    public static final List<Supplier<? extends net.minecraft.world.level.ItemLike>> TAB_ORDER = new ArrayList<>();
    /** Extra stacks (potions) shown in the creative tab right after an item of {@link #TAB_ORDER}. */
    public static final java.util.Map<Supplier<? extends net.minecraft.world.level.ItemLike>, List<Supplier<ItemStack>>> TAB_EXTRAS = new java.util.HashMap<>();

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> TAB = TABS.register("main", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.celestialascent"))
            .icon(() -> new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(
                    net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(M, "ascendant_chestplate"))))
            .displayItems((params, out) -> TAB_ORDER.forEach(s -> {
                out.accept(s.get());
                for (Supplier<ItemStack> extra : TAB_EXTRAS.getOrDefault(s, List.of())) out.accept(extra.get());
            }))
            .build());

    public static void register(IEventBus bus) {
        ITEMS.register(bus);
        BLOCKS.register(bus);
        BLOCK_ENTITIES.register(bus);
        ENTITIES.register(bus);
        MENUS.register(bus);
        COMPONENTS.register(bus);
        ATTACHMENTS.register(bus);
        ARMOR_MATERIALS.register(bus);
        TABS.register(bus);
        POI.register(bus);
        PROFESSIONS.register(bus);
        SOUNDS.register(bus);
        MOB_EFFECTS.register(bus);
        POTIONS.register(bus);
        STRUCTURE_TYPES.register(bus);
        STRUCTURE_PROCESSORS.register(bus);
        STRUCTURE_PIECES.register(bus);
        LOOT_CONDITIONS.register(bus);
        LOOT_MODIFIERS.register(bus);
    }
}

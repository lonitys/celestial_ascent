package com.celestialascent.boss;

import com.celestialascent.core.CAReg;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraft.world.level.storage.loot.predicates.LootItemConditionType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.loot.IGlobalLootModifier;
import net.neoforged.neoforge.common.loot.LootModifier;
import net.neoforged.neoforge.registries.DeferredHolder;

/**
 * Boss-placed blocks cannot be farmed: a global loot modifier ({@code celestialascent:no_drops}) with the condition
 * {@code celestialascent:arena_edit} empties the drops of a block that is the block a boss placed at a recorded arena
 * edit ({@link ArenaEditData#isBossPlaced}). Loot modifiers run for every block loot roll, so this covers a player
 * breaking the block as well as an explosion (1.21.1 explosions fire no BlockDropsEvent). A player's own block on such a
 * position drops as usual. The modifier's JSON is made by datagen (ArenaLootGen).
 */
public final class ArenaLoot {
    private ArenaLoot() {}

    /** Loads the class, so its registrations are queued before the registers fire. */
    public static void init() {}

    /** True for block loot whose broken block is the block a boss placed at that recorded position. */
    public static final class BossPlacedBlock implements LootItemCondition {
        public static final BossPlacedBlock INSTANCE = new BossPlacedBlock();
        public static final MapCodec<BossPlacedBlock> CODEC = MapCodec.unit(INSTANCE);

        private BossPlacedBlock() {}

        @Override
        public LootItemConditionType getType() {
            return CONDITION.get();
        }

        @Override
        public boolean test(LootContext context) {
            BlockState broken = context.getParamOrNull(LootContextParams.BLOCK_STATE);
            Vec3 origin = context.getParamOrNull(LootContextParams.ORIGIN);
            ServerLevel level = context.getLevel();
            // The records are plain maps of the server thread: loot another mod rolls elsewhere is left alone.
            if (broken == null || origin == null || !level.getServer().isSameThread()) return false;
            return ArenaEditData.get(level).isBossPlaced(BlockPos.containing(origin), broken);
        }
    }

    /** Drops nothing when its conditions hold. */
    public static final class NoDrops extends LootModifier {
        public static final MapCodec<NoDrops> CODEC = RecordCodecBuilder.mapCodec(inst -> codecStart(inst).apply(inst, NoDrops::new));

        public NoDrops(LootItemCondition[] conditions) {
            super(conditions);
        }

        @Override
        protected ObjectArrayList<ItemStack> doApply(ObjectArrayList<ItemStack> generatedLoot, LootContext context) {
            return new ObjectArrayList<>();
        }

        @Override
        public MapCodec<? extends IGlobalLootModifier> codec() {
            return NO_DROPS.get();
        }
    }

    public static final DeferredHolder<LootItemConditionType, LootItemConditionType> CONDITION =
            CAReg.LOOT_CONDITIONS.register("arena_edit", () -> new LootItemConditionType(BossPlacedBlock.CODEC));
    public static final DeferredHolder<MapCodec<? extends IGlobalLootModifier>, MapCodec<NoDrops>> NO_DROPS =
            CAReg.LOOT_MODIFIERS.register("no_drops", () -> NoDrops.CODEC);
}

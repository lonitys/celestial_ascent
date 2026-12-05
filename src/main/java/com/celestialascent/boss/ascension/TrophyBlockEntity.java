package com.celestialascent.boss.ascension;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * A trophy's boss ({@code "Boss"} in its NBT), carried to and from the item ({@link AscensionItems#BOSS}, and the block
 * state's tier as {@link AscensionItems#TIER}). The client gets it too (chunk data, updates): its renderer draws the boss.
 */
public class TrophyBlockEntity extends BlockEntity {
    @Nullable
    private ResourceLocation boss;

    public TrophyBlockEntity(BlockPos pos, BlockState state) {
        super(AscensionItems.TROPHY_BE.get(), pos, state);
    }

    public @Nullable ResourceLocation boss() {
        return boss;
    }

    /** Its boss's entity type, or null (none, or an id no longer registered). */
    public @Nullable EntityType<?> bossType() {
        return boss == null ? null : BuiltInRegistries.ENTITY_TYPE.getOptional(boss).orElse(null);
    }

    public void setBoss(@Nullable ResourceLocation boss) {
        this.boss = boss;
        setChanged();
        if (level != null && !level.isClientSide) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider lookup) {
        super.saveAdditional(tag, lookup);
        if (boss != null) tag.putString("Boss", boss.toString());
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider lookup) {
        super.loadAdditional(tag, lookup);
        boss = tag.contains("Boss") ? ResourceLocation.tryParse(tag.getString("Boss")) : null;
    }

    /** The client copy gets the boss too (chunk data and updates): the renderer draws it, creative pick-block copies it. */
    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider lookup) {
        CompoundTag tag = super.getUpdateTag(lookup);
        if (boss != null) tag.putString("Boss", boss.toString());
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    protected void applyImplicitComponents(DataComponentInput input) {
        super.applyImplicitComponents(input);
        ResourceLocation id = input.get(AscensionItems.BOSS.get());
        if (id != null) boss = id;
    }

    @Override
    protected void collectImplicitComponents(DataComponentMap.Builder components) {
        super.collectImplicitComponents(components);
        if (boss != null) components.set(AscensionItems.BOSS.get(), boss);
        components.set(AscensionItems.TIER.get(), getBlockState().getValue(TrophyBlock.TIER));
    }

    @Override
    public void removeComponentsFromTag(CompoundTag tag) {
        super.removeComponentsFromTag(tag);
        tag.remove("Boss");
    }
}

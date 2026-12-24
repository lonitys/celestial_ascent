package com.celestialascent.ruins;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Holds a lore tablet's inscription id ({@code "Lore"} in its NBT, as the ruin generators write it into structure
 * templates), and carries it to and from the item ({@code celestialascent:lore}).
 */
public class LoreTabletBlockEntity extends BlockEntity {
    private String lore = "";

    public LoreTabletBlockEntity(BlockPos pos, BlockState state) {
        super(Ruins.LORE_TABLET_BE.get(), pos, state);
    }

    public String lore() {
        return lore;
    }

    public void setLore(String lore) {
        this.lore = lore == null ? "" : lore;
        setChanged();
        if (level != null && !level.isClientSide) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider lookup) {
        super.saveAdditional(tag, lookup);
        if (!lore.isEmpty()) tag.putString("Lore", lore);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider lookup) {
        super.loadAdditional(tag, lookup);
        lore = tag.getString("Lore");
    }

    /** The client copy gets the inscription too (chunk data and updates), so creative pick-block copies it. */
    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider lookup) {
        CompoundTag tag = super.getUpdateTag(lookup);
        if (!lore.isEmpty()) tag.putString("Lore", lore);
        return tag;
    }

    @Override
    public net.minecraft.network.protocol.Packet<net.minecraft.network.protocol.game.ClientGamePacketListener> getUpdatePacket() {
        return net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    protected void applyImplicitComponents(DataComponentInput input) {
        super.applyImplicitComponents(input);
        String id = input.get(Ruins.LORE.get());
        if (id != null) lore = id;
    }

    @Override
    protected void collectImplicitComponents(DataComponentMap.Builder components) {
        super.collectImplicitComponents(components);
        if (!lore.isEmpty()) components.set(Ruins.LORE.get(), lore);
    }

    @Override
    public void removeComponentsFromTag(CompoundTag tag) {
        super.removeComponentsFromTag(tag);
        tag.remove("Lore");
    }
}

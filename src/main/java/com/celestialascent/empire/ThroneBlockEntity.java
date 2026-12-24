package com.celestialascent.empire;

import com.celestialascent.boss.ascension.AscensionAltar;
import com.celestialascent.boss.ascension.TierSelections;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The Empty Throne's entity (B2a): each player's selected tier. A throne placed before B2a has none saved; the level
 * makes one the first time it is asked for ({@code Level.getBlockEntity}, {@code LevelChunk.EntityCreationType.IMMEDIATE}),
 * so old capitals work without a conversion.
 */
public class ThroneBlockEntity extends BlockEntity implements AscensionAltar.Holder {
    private final TierSelections tiers = new TierSelections();

    public ThroneBlockEntity(BlockPos pos, BlockState state) {
        super(Empire.THRONE_BE.get(), pos, state);
    }

    @Override
    public TierSelections tierSelections() {
        return tiers;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider lookup) {
        super.saveAdditional(tag, lookup);
        tiers.save(tag);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider lookup) {
        super.loadAdditional(tag, lookup);
        tiers.load(tag);
    }
}

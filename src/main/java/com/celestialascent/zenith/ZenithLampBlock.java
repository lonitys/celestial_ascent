package com.celestialascent.zenith;

import com.mojang.serialization.MapCodec;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;

/** A realm gate's lamp (B3a decision C): its realm's colour, dark (light 4) until its realm is active, then lit (light 15) as a boss edit. */
public class ZenithLampBlock extends Block {
    public static final EnumProperty<Realm> REALM = EnumProperty.create("realm", Realm.class);
    public static final BooleanProperty LIT = BlockStateProperties.LIT;
    public static final MapCodec<ZenithLampBlock> CODEC = simpleCodec(ZenithLampBlock::new);

    public ZenithLampBlock(Properties props) {
        super(props);
        registerDefaultState(stateDefinition.any().setValue(REALM, Realm.ELEMENTS).setValue(LIT, false));
    }

    @Override
    protected MapCodec<? extends Block> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        b.add(REALM, LIT);
    }
}

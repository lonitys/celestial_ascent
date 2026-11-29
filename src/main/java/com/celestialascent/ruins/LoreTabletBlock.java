package com.celestialascent.ruins;

import com.celestialascent.core.FacingBlock;
import com.celestialascent.guide.LoreEntries;
import com.mojang.serialization.MapCodec;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * An ancient tablet in a ruin. Using it reads its inscription ({@link LoreTabletBlockEntity#lore()}, an id of
 * {@link LoreEntries}): the inscription is recorded for that player ({@link Lore}) and the codex opens at it, in the
 * inscriptions chapter. A tablet without a known inscription is worn beyond reading. Mined, it drops itself with its
 * inscription (the {@code celestialascent:lore} component), so it can be set up elsewhere.
 */
public class LoreTabletBlock extends FacingBlock implements EntityBlock {
    /** Plinth and the standing slab, front (the inscription) toward north. */
    static final VoxelShape SHAPE = Shapes.or(
            Shapes.box(1 / 16.0, 0, 3 / 16.0, 15 / 16.0, 3 / 16.0, 13 / 16.0),
            Shapes.box(2 / 16.0, 3 / 16.0, 6 / 16.0, 14 / 16.0, 15 / 16.0, 10 / 16.0));

    public LoreTabletBlock(Properties props) {
        super(props, SHAPE);
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return simpleCodec(LoreTabletBlock::new);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new LoreTabletBlockEntity(pos, state);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level.isClientSide) return InteractionResult.SUCCESS;
        if (player instanceof ServerPlayer sp && level.getBlockEntity(pos) instanceof LoreTabletBlockEntity be) read(sp, be.lore(), pos);
        return InteractionResult.CONSUME;
    }

    /**
     * A player reads an inscription: recorded (the first time with a chime and a message naming it) and shown in the
     * codex. Returns true if it was new to them.
     */
    public static boolean read(ServerPlayer player, String id, BlockPos at) {
        LoreEntries.Entry entry = LoreEntries.get(id);
        if (entry == null) {
            player.displayClientMessage(Component.translatable("message.celestialascent.lore_worn").withStyle(ChatFormatting.GRAY), true);
            return false;
        }
        boolean first = Lore.unlock(player, id);
        Component title = Component.translatable(entry.titleKey()).withStyle(ChatFormatting.AQUA);
        if (first) {
            player.displayClientMessage(Component.translatable("message.celestialascent.lore_read", title), true);
            ServerLevel sl = player.serverLevel();
            sl.playSound(null, at, SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.BLOCKS, 0.8f, 0.7f);
            sl.sendParticles(ParticleTypes.ENCHANT, at.getX() + 0.5, at.getY() + 1.1, at.getZ() + 0.5, 24, 0.3, 0.3, 0.3, 0.6);
        } else {
            player.level().playSound(null, at, SoundEvents.BOOK_PAGE_TURN, SoundSource.BLOCKS, 1f, 0.9f);
        }
        Lore.sync(player, id);
        return first;
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext ctx, List<Component> lines, TooltipFlag flag) {
        String id = stack.get(Ruins.LORE.get());
        LoreEntries.Entry entry = id == null ? null : LoreEntries.get(id);
        if (entry != null) lines.add(Component.translatable(entry.titleKey()).withStyle(ChatFormatting.AQUA));
        else lines.add(Component.translatable("tooltip.celestialascent.lore_blank").withStyle(ChatFormatting.GRAY));
    }
}

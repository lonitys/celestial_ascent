package com.celestialascent.empire;

import com.celestialascent.boss.ascension.AscensionAltar;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.core.FacingBlock;
import com.celestialascent.core.Scheduler;
import com.celestialascent.trial.PendingItems;
import com.mojang.serialization.MapCodec;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/** The Empty Throne: offer a Dragon Heart to wake the Ender Colossus. */
public class ThroneBlock extends FacingBlock implements EntityBlock, AscensionAltar.SummoningBlock {
    public ThroneBlock(Properties props) {
        super(props, Shapes.or(Shapes.box(0, 0, 0, 1, 0.5, 1), Shapes.box(0, 0.5, 0.75, 1, 1, 1)));
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return simpleCodec(ThroneBlock::new);
    }

    /** The tier each player selected here (B2a); a throne placed before B2a gets it the first time it is asked for. */
    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new ThroneBlockEntity(pos, state);
    }

    /** The Ender Colossus (B2a: the tier its players select here is for it). */
    @Override
    public ResourceLocation ascensionBoss(BlockState state) {
        return EntityType.getKey(Empire.COLOSSUS.get());
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
                                              InteractionHand hand, BlockHitResult hit) {
        if (!stack.is(Empire.DRAGON_HEART.get())) {
            if (!level.isClientSide) player.displayClientMessage(Component.translatable("message.celestialascent.throne_hint"), true);
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        if (level.isClientSide) return ItemInteractionResult.SUCCESS;
        ServerLevel sl = (ServerLevel) level;
        if (!level.getEntitiesOfClass(EnderColossus.class, new AABB(pos).inflate(64)).isEmpty()) {
            player.displayClientMessage(Component.translatable("message.celestialascent.titan_present").withStyle(ChatFormatting.RED), true);
            return ItemInteractionResult.CONSUME;
        }
        // The selected tier's cost (B2a), after the throne's own refusal: a refusal takes nothing, not the heart either.
        // Practically unreachable (the level makes the entity on demand), but a throne must never go dead: no entity means tier I.
        AscensionTier tier = level.getBlockEntity(pos) instanceof ThroneBlockEntity be
                ? AscensionAltar.payFor(player, be.tierSelections(), ascensionBoss(state))
                : AscensionAltar.payFor(player, AscensionTier.I, ascensionBoss(state));
        if (tier == null) return ItemInteractionResult.CONSUME;
        // B2b (decision H): the stake is kept until the Colossus wakes; a stop or a crash before that refunds it.
        UUID ritual = PendingItems.get(sl.getServer()).ritualPaid(player, PendingItems.ritualCost(tier, ascensionBoss(state), stack.copyWithCount(1)));
        if (!player.getAbilities().instabuild) stack.shrink(1);
        Vec3 c = Vec3.atCenterOf(pos);
        sl.playSound(null, pos, SoundEvents.END_PORTAL_SPAWN, SoundSource.BLOCKS, 2f, 0.6f);
        for (int t = 0; t < 60; t += 4) {
            int tick = t;
            Scheduler.later(sl, t + 1, () -> sl.sendParticles(ParticleTypes.REVERSE_PORTAL, c.x, c.y + 1 + tick / 15.0, c.z, 30, 1.2, 0.6, 1.2, 0.08));
        }
        Scheduler.later(sl, 60, () -> {
            EnderColossus boss = Empire.COLOSSUS.get().create(sl);
            if (boss == null) return;
            var facing = state.getValue(FACING);
            BlockPos spawn = pos.relative(facing, 7);
            boss.moveTo(spawn.getX() + 0.5, spawn.getY(), spawn.getZ() + 0.5, facing.toYRot() + 180, 0);
            boss.setAscensionTier(tier); // before it joins the level: its intro, bar and health know it
            boss.setHome(pos);
            // The stake is spent once the Colossus is in the level; a spawn that failed stays refundable (decision H).
            if (sl.addFreshEntity(boss)) PendingItems.get(sl.getServer()).ritualDone(ritual);
            sl.sendParticles(ParticleTypes.EXPLOSION_EMITTER, boss.getX(), boss.getY() + 2, boss.getZ(), 1, 0, 0, 0, 0);
            sl.playSound(null, pos, SoundEvents.WITHER_SPAWN, SoundSource.HOSTILE, 3f, 0.5f);
            Component msg = Component.translatable("message.celestialascent.colossus_awakens").withColor(0x8E6BFF);
            for (Player p : sl.getEntitiesOfClass(Player.class, new AABB(pos).inflate(64))) p.sendSystemMessage(msg);
        });
        return ItemInteractionResult.CONSUME;
    }
}

package com.celestialascent.core.station;

import net.minecraft.core.NonNullList;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.level.block.Block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import com.celestialascent.evolution.Stages;
import com.celestialascent.evolution.perk.PerkKind;
import com.celestialascent.evolution.perk.PerkOption;
import com.celestialascent.evolution.perk.Perks;
import com.celestialascent.evolution.EvolutionCosts;
import com.celestialascent.evolution.socket.Sockets;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.Nullable;
import java.util.UUID;

import java.util.ArrayList;
import java.util.List;

/**
 * Shared block entity for all upgrade stations. Slot 0 = base, 1..n = materials, last = output. Its tick runs the slots'
 * recipe; a stage-up waits for the piece's pick of the stage it reaches ({@link #WAIT_PICK}), an upgrade into the next
 * set of a piece with a build for a player's confirm ({@link #WAIT_CONFIRM}).
 */
public class StationBlockEntity extends BlockEntity implements com.celestialascent.boss.ascension.AscensionAltar.Holder {
    public final StationType type;
    public final SimpleContainer items;
    /**
     * Why a matched recipe waits instead of running ({@link #waitReason}, the menu's DATA_WAIT): nothing; a stage-up without
     * the pick of the stage it reaches (decision B.1); an upgrade into the next set waiting for a confirm, and confirmed
     * (decision B.3).
     */
    public static final int WAIT_NONE = 0, WAIT_PICK = 1, WAIT_CONFIRM = 2, WAIT_CONFIRMED = 3;

    private int progress;
    private boolean conditionOk = true;
    private int waitReason = WAIT_NONE;
    /**
     * Who confirmed the waiting upgrade into the next set, and the base as it was then (decision B.3): the fingerprint any
     * change of the base breaks. It is bound to the base alone: a change of the materials keeps it, as only the base's
     * build is at stake (its splitters and perks). Kept in memory only (never saved): after a reload the upgrade waits for
     * a new confirm, and nothing has left the piece.
     */
    private @Nullable UUID confirmer;
    private ItemStack confirmedBase = ItemStack.EMPTY;
    /** Each player's tier at this station, used where the station is a summoning block (the Ascension Altar, B3a decision I). */
    private final com.celestialascent.boss.ascension.TierSelections tiers = new com.celestialascent.boss.ascension.TierSelections();

    @Override
    public com.celestialascent.boss.ascension.TierSelections tierSelections() {
        return tiers;
    }

    public final ContainerData data = new ContainerData() {
        @Override
        public int get(int i) {
            return switch (i) {
                case 0 -> progress;
                case 1 -> type.processTicks;
                case 2 -> conditionOk ? 1 : 0;
                default -> waitReason;
            };
        }

        @Override
        public void set(int i, int v) {}

        @Override
        public int getCount() {
            return 4;
        }
    };

    public StationBlockEntity(BlockPos pos, BlockState state) {
        super(Stations.BE.get(), pos, state);
        this.type = ((StationBlock) state.getBlock()).type();
        this.items = new SimpleContainer(type.size()) {
            @Override
            public void setChanged() {
                super.setChanged();
                StationBlockEntity.this.setChanged();
                syncToClients(); // the renderer shows the item floating above the station
            }
        };
    }

    /** Client copy: whether the station is working (the floating item spins faster). */
    private boolean active;
    private boolean sentActive;
    private boolean loading;

    public boolean active() {
        return active;
    }

    /** Why the slots' matched recipe waits (a WAIT_ value), as of the last tick. */
    public int waitReason() {
        return waitReason;
    }

    private void syncToClients() {
        if (!loading && level != null && !level.isClientSide) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    /** Writes the slots with their slot numbers (a plain SimpleContainer tag would shift items between slots on reload). */
    private void saveItems(CompoundTag tag, HolderLookup.Provider lookup) {
        NonNullList<ItemStack> list = NonNullList.withSize(items.getContainerSize(), ItemStack.EMPTY);
        for (int i = 0; i < list.size(); i++) list.set(i, items.getItem(i));
        ContainerHelper.saveAllItems(tag, list, true, lookup);
    }

    private void loadItems(CompoundTag tag, HolderLookup.Provider lookup) {
        loading = true;
        try {
            ListTag stored = tag.getList("Items", Tag.TAG_COMPOUND);
            items.removeAllItems();
            if (!stored.isEmpty() && !stored.getCompound(0).contains("Slot")) {
                items.fromTag(stored, lookup); // saves from before slot numbers were written
                return;
            }
            NonNullList<ItemStack> list = NonNullList.withSize(items.getContainerSize(), ItemStack.EMPTY);
            ContainerHelper.loadAllItems(tag, list, lookup);
            for (int i = 0; i < list.size(); i++) items.setItem(i, list.get(i));
        } finally {
            loading = false;
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider lookup) {
        CompoundTag tag = new CompoundTag();
        saveItems(tag, lookup);
        tag.putBoolean("Active", progress > 0);
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    public int outputSlot() {
        return type.size() - 1;
    }

    private List<ItemStack> mats() {
        List<ItemStack> out = new ArrayList<>();
        for (int i = 1; i <= type.mats.length; i++) out.add(items.getItem(i));
        return out;
    }

    /**
     * Each tick: the slots' recipe runs while the output slot is free and the station's condition holds, and finishes after
     * processTicks. A stage-up (a higher stage of the same piece) waits, its progress at 0, until the piece has a pick for
     * the stage it reaches (decision B.1, {@link #WAIT_PICK}). An upgrade into the next set of a piece with sockets or a
     * reached perk waits until a player confirms it ({@link #WAIT_CONFIRM}, decision B.3), then runs
     * ({@link #WAIT_CONFIRMED}); the confirm holds while the base stays exactly as confirmed. When a confirmed upgrade
     * finishes, the piece's splitters leave it right before the base is used up and go to that player
     * (StationEdits.returnSplitters). The recipe itself matches as ever, so the recipe viewers and the recipe tests see the
     * station as it was. The recipe's result is made once a tick, from a copy of the base: the gate reads it, and the
     * finish puts it in the output slot.
     */
    public static void serverTick(Level level, BlockPos pos, BlockState state, StationBlockEntity be) {
        be.conditionOk = be.type.conditionMet(level, pos);
        ItemStack base = be.items.getItem(0);
        if (be.confirmer != null && !be.confirmed(base)) be.clearConfirm(); // any change of the base
        StationRecipe r = be.type.find(base, be.mats());
        ItemStack result = r == null ? ItemStack.EMPTY : r.result().apply(base.copy());
        be.waitReason = r == null ? WAIT_NONE : be.waitFor(base, result);
        if (r == null || !be.items.getItem(be.outputSlot()).isEmpty() || !be.conditionOk || be.waits()) {
            if (be.progress != 0) {
                be.progress = 0;
                be.setChanged();
            }
            if (be.sentActive) {
                be.sentActive = false;
                be.syncToClients();
            }
            return;
        }
        be.progress++;
        if (level instanceof ServerLevel sl && be.progress % 5 == 0) {
            sl.sendParticles(ParticleTypes.ENCHANT, pos.getX() + 0.5, pos.getY() + 1.2, pos.getZ() + 0.5, 6, 0.3, 0.3, 0.3, 0.4);
        }
        if (be.progress >= be.type.processTicks) {
            boolean evolved = com.celestialascent.armor.ArmorStages.stage(result) > com.celestialascent.armor.ArmorStages.stage(base)
                    && result.is(base.getItem());
            // A confirmed upgrade: its splitters leave the piece now, before the base is used up, for the player who confirmed.
            List<ItemStack> splitters = be.waitReason == WAIT_CONFIRMED ? Sockets.takeAll(base) : List.of();
            UUID owner = be.confirmer;
            be.clearConfirm();
            base.shrink(1);
            for (int i = 0; i < r.mats().size(); i++) be.items.getItem(i + 1).shrink(r.mats().get(i).count());
            be.items.setItem(be.outputSlot(), result);
            be.progress = 0;
            level.playSound(null, pos, SoundEvents.SMITHING_TABLE_USE, SoundSource.BLOCKS, 1f, 0.8f);
            level.playSound(null, pos, SoundEvents.BEACON_POWER_SELECT, SoundSource.BLOCKS, 0.6f, 1.4f);
            if (level instanceof ServerLevel sl) {
                sl.sendParticles(ParticleTypes.END_ROD, pos.getX() + 0.5, pos.getY() + 1.1, pos.getZ() + 0.5, 30, 0.3, 0.4, 0.3, 0.08);
                if (evolved) {
                    sl.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, pos.getX() + 0.5, pos.getY() + 1.4, pos.getZ() + 0.5, 60, 0.4, 0.6, 0.4, 0.4);
                    level.playSound(null, pos, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.BLOCKS, 1f, 1f);
                    var msg = evolvedMessage(result);
                    for (var p : sl.getEntitiesOfClass(net.minecraft.server.level.ServerPlayer.class, new net.minecraft.world.phys.AABB(pos).inflate(8))) p.sendSystemMessage(msg);
                }
                StationEdits.returnSafely(sl, pos, owner, splitters);
            }
        }
        be.setChanged();
        if (be.sentActive != be.progress > 0) {
            be.sentActive = be.progress > 0;
            be.syncToClients();
        }
    }

    /**
     * Why the matched recipe, whose result for this base is {@code result}, waits (a WAIT_ value): a stage-up without the
     * pick of the stage it reaches ({@link #waitsForPick}); an upgrade into the next set of a piece with a build, unconfirmed
     * or confirmed.
     */
    private int waitFor(ItemStack base, ItemStack result) {
        int to = stageUp(base, result);
        if (to > 0) return waitsForPick(PerkKind.of(base), Perks.choice(base, to)) ? WAIT_PICK : WAIT_NONE;
        if (needsConfirm(base, result)) return confirmed(base) ? WAIT_CONFIRMED : WAIT_CONFIRM;
        return WAIT_NONE;
    }

    /** Whether a stage-up waits for a pick: none is made yet. A piece without perks ({@code kind} null) has none to make and never waits. */
    public static boolean waitsForPick(@Nullable PerkKind kind, PerkOption picked) {
        return kind != null && picked == PerkOption.NONE;
    }

    /** Whether the matched recipe may not run now. */
    private boolean waits() {
        return waitReason == WAIT_PICK || waitReason == WAIT_CONFIRM;
    }

    /**
     * An upgrade into the next set (its result, {@code result}, takes the piece back to stage I) that would lose the piece's
     * splitters or perks.
     */
    private static boolean needsConfirm(ItemStack base, ItemStack result) {
        return EvolutionCosts.resultResetsStage(base, result) && StationEdits.carriesBuild(base);
    }

    /** Whether a player confirmed the upgrade of exactly this base. */
    private boolean confirmed(ItemStack base) {
        return confirmer != null && ItemStack.matches(confirmedBase, base);
    }

    private void clearConfirm() {
        confirmer = null;
        confirmedBase = ItemStack.EMPTY;
    }

    /** Whether the slots' recipe now is an upgrade into the next set that waits for a confirm (decision B.3). */
    public boolean upgradeNeedsConfirm() {
        ItemStack base = items.getItem(0);
        StationRecipe r = type.find(base, mats());
        return r != null && needsConfirm(base, r.result().apply(base.copy()));
    }

    /** How far from the station's centre its menu stays open, in blocks. */
    public static final double MENU_REACH = 8;

    /** Whether {@code p} is within a station menu's reach of this standing station (StationMenu.stillValid). */
    public boolean inReach(Player p) {
        return !isRemoved() && p.distanceToSqr(worldPosition.getCenter()) <= MENU_REACH * MENU_REACH;
    }

    /**
     * Confirms the waiting upgrade for {@code p}, for the base as it is now: its splitters go to {@code p} at the finish.
     * Refused (false, nothing kept) unless {@code p} stands beside the station (in its level, within {@link #inReach}) and
     * the slots' recipe is an upgrade that waits for a confirm ({@link #upgradeNeedsConfirm}). It replaces a confirm that
     * stands: the one-confirmer rule is the caller's (StationEdits.confirm checks {@link #confirmer} first).
     */
    public boolean confirm(ServerPlayer p) {
        if (p.level() != level || !inReach(p) || !upgradeNeedsConfirm()) return false;
        confirmer = p.getUUID();
        confirmedBase = items.getItem(0).copy();
        return true;
    }

    /** The player whose confirm stands (the base unchanged since), or null. */
    public @Nullable UUID confirmer() {
        return confirmed(items.getItem(0)) ? confirmer : null;
    }

    /**
     * The stage a recipe takes its base to when its result, {@code result}, is the same item at a higher stage (a
     * stage-up), else 0 (an upgrade, an infusion, a charge).
     */
    private static int stageUp(ItemStack base, ItemStack result) {
        int to = Stages.stage(result);
        return result.is(base.getItem()) && to > Stages.stage(base) ? to : 0;
    }

    /** The message to the players near a station whose piece just evolved: its name and its new stage's numeral. */
    public static net.minecraft.network.chat.MutableComponent evolvedMessage(ItemStack result) {
        return net.minecraft.network.chat.Component.translatable("message.celestialascent.evolved", result.getHoverName(),
                com.celestialascent.evolution.Numerals.roman(com.celestialascent.armor.ArmorStages.stage(result))).withStyle(net.minecraft.ChatFormatting.LIGHT_PURPLE);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider lookup) {
        super.saveAdditional(tag, lookup);
        saveItems(tag, lookup);
        tag.putInt("Progress", progress);
        tiers.save(tag);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider lookup) {
        super.loadAdditional(tag, lookup);
        loadItems(tag, lookup);
        progress = tag.getInt("Progress");
        active = tag.getBoolean("Active");
        tiers.load(tag); // a save from before B3a has no choices: everyone at tier I
    }
}

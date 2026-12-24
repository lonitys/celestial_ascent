package com.celestialascent.boss.ascension;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.CelestialBoss;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/**
 * The summoning blocks' side of the tiers (B2a spec §2, Choosing and Costs): what a player has selected at a block, the
 * sneak + right-click that cycles it, what a tier costs on top of the summoning item and the payment at the summon.
 */
@EventBusSubscriber(modid = CelestialAscent.MODID)
public final class AscensionAltar {
    private AscensionAltar() {}

    /** A boss's summoning block: the boss (its id) it summons in this state, or null when it summons none now. */
    public interface SummoningBlock {
        @Nullable
        ResourceLocation ascensionBoss(BlockState state);
    }

    /** A summoning block's entity: the tier each player has selected there, saved with it. */
    public interface Holder {
        TierSelections tierSelections();
    }

    /** The tier a player summons a boss at for a stored choice: the choice, clamped to what they have unlocked; I with tiers off. */
    public static AscensionTier selected(int chosen, Player p, ResourceLocation boss) {
        if (!AscensionTier.enabled()) return AscensionTier.I;
        return AscensionTier.of(Math.min(chosen, AscensionProgress.unlocked(p, boss).number));
    }

    /** The tier this player summons the boss at from this block. */
    public static AscensionTier selected(TierSelections sel, Player p, ResourceLocation boss) {
        return selected(sel.get(p.getUUID()), p, boss);
    }

    /** The tier after {@code now} among I to {@code unlocked}, round to I after the top. */
    public static int next(int now, int unlocked) {
        return now >= unlocked ? 1 : now + 1;
    }

    /** Sneak + right-click: the next unlocked tier, stored for the player, shown on the action bar. */
    public static AscensionTier cycle(TierSelections sel, ServerPlayer p, ResourceLocation boss) {
        AscensionTier t = cycled(sel.get(p.getUUID()), p, boss);
        if (AscensionTier.enabled()) sel.set(p.getUUID(), t.number); // tiers off: the stored choice stays for when they are back
        return t;
    }

    /** The tier after a stored choice, shown on the action bar ("Tier III · Unbound: 1 seal, 1 splitter"); I with tiers off. */
    private static AscensionTier cycled(int chosen, ServerPlayer p, ResourceLocation boss) {
        if (!AscensionTier.enabled()) {
            p.displayClientMessage(Component.translatable("ascension.celestialascent.off").withStyle(ChatFormatting.GRAY), true);
            return AscensionTier.I;
        }
        AscensionTier unlocked = AscensionProgress.unlocked(p, boss);
        AscensionTier t = AscensionTier.of(next(selected(chosen, p, boss).number, unlocked.number));
        Component line = unlocked == AscensionTier.I ? Component.translatable("ascension.celestialascent.first_kill")
                : Component.translatable("ascension.celestialascent.selected", t.title(), t.costText());
        p.displayClientMessage(line.copy().withColor(CelestialBoss.accentColor(boss.getPath())), true);
        return t;
    }

    /** Ascension Seals in the player's inventory. */
    public static int seals(Player p) {
        return count(p, s -> s.is(AscensionItems.SEAL.get()));
    }

    /** That boss's splitters in the player's inventory. */
    public static int splitters(Player p, ResourceLocation boss) {
        return count(p, s -> s.is(AscensionItems.SPLITTER.get()) && boss.equals(AscensionItems.bossOf(s)));
    }

    /** Whether the player can pay a summon at this tier on top of its item (in creative always). */
    public static boolean canPay(Player p, ResourceLocation boss, AscensionTier t) {
        return p.getAbilities().instabuild || (seals(p) >= t.seals() && splitters(p, boss) >= t.splitters());
    }

    /** Takes a tier's cost from the inventory (nothing in creative). Check {@link #canPay} first. */
    public static void pay(Player p, ResourceLocation boss, AscensionTier t) {
        if (p.getAbilities().instabuild) return;
        take(p, s -> s.is(AscensionItems.SEAL.get()), t.seals());
        take(p, s -> s.is(AscensionItems.SPLITTER.get()) && boss.equals(AscensionItems.bossOf(s)), t.splitters());
    }

    /**
     * The refusal on the action bar, naming only what is missing of that boss's tier cost: one seal and no splitter held
     * at tier IV reads "Tier IV · Besieging – missing: 2 splitters".
     */
    public static void refuse(Player p, AscensionTier t, ResourceLocation boss) {
        // Only after canPay refused (payFor): with nothing missing it would read "missing: no extra cost".
        int seals = Math.max(0, t.seals() - seals(p)), splitters = Math.max(0, t.splitters() - splitters(p, boss));
        p.displayClientMessage(Component.translatable("ascension.celestialascent.missing", t.title(), AscensionTier.costText(seals, splitters))
                .withStyle(ChatFormatting.RED), true);
    }

    /** A summon at this tier, paid: the tier, its cost taken; or null after the refusal was shown, nothing taken. */
    public static @Nullable AscensionTier payFor(Player p, AscensionTier t, ResourceLocation boss) {
        if (!canPay(p, boss, t)) {
            refuse(p, t, boss);
            return null;
        }
        pay(p, boss, t);
        if (t != AscensionTier.I && !p.getAbilities().instabuild) {
            p.displayClientMessage(Component.translatable("ascension.celestialascent.paid", t.title(), t.costText())
                    .withColor(CelestialBoss.accentColor(boss.getPath())), true);
        }
        return t;
    }

    /** A summon at a block, paid: the player's selection there ({@link #selected}), or null after a refusal. */
    public static @Nullable AscensionTier payFor(Player p, TierSelections sel, ResourceLocation boss) {
        return payFor(p, selected(sel, p, boss), boss);
    }

    /** The Abyssal Beacon (an item): the tier selected on the stack ({@link AscensionItems#TIER}), clamped as at a block. */
    public static AscensionTier selectedOnStack(ItemStack stack, Player p, ResourceLocation boss) {
        return selected(stack.getOrDefault(AscensionItems.TIER.get(), 1), p, boss);
    }

    /** Sneak + use of the Abyssal Beacon: the next unlocked tier, kept on the stack (none for tier I). */
    public static AscensionTier cycleStack(ItemStack stack, ServerPlayer p, ResourceLocation boss) {
        AscensionTier t = cycled(stack.getOrDefault(AscensionItems.TIER.get(), 1), p, boss);
        if (!AscensionTier.enabled()) return t; // tiers off: the beacon keeps its choice
        if (t == AscensionTier.I) stack.remove(AscensionItems.TIER.get());
        else stack.set(AscensionItems.TIER.get(), t.number);
        return t;
    }

    /** Items that match in the player's whole inventory (main, hotbar, armor, off-hand). Public for B2b's rush. */
    public static int count(Player p, Predicate<ItemStack> what) {
        Inventory inv = p.getInventory();
        int n = 0;
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            if (what.test(s)) n += s.getCount();
        }
        return n;
    }

    /**
     * Takes {@code n} matching items from the inventory in slot order and returns what it took (a copy per stack it took
     * from); it takes what there is, so check the count first. Public for B2b's rush, which keeps what it took for a refund.
     */
    public static List<ItemStack> take(Player p, Predicate<ItemStack> what, int n) {
        Inventory inv = p.getInventory();
        List<ItemStack> taken = new ArrayList<>();
        for (int i = 0; i < inv.getContainerSize() && n > 0; i++) {
            ItemStack s = inv.getItem(i);
            if (what.test(s)) {
                int t = Math.min(n, s.getCount());
                taken.add(s.copyWithCount(t));
                s.shrink(t);
                n -= t;
            }
        }
        return taken;
    }

    /**
     * Sneak + right-click on a summoning block cycles the tier unless the main hand holds a block, or the main hand is
     * empty and the off-hand holds one (vanilla's sneak-place then runs, so players can still build against the block):
     * the next tier there, instead of the block's own use or the item's (both sides cancel, the client swings). Vanilla
     * skips a block's own use while its player sneaks with an item in hand, so the blocks could not see it themselves.
     * Spectators only look. A beacon (or any other non-block item) in hand cycles the block's tier when its player
     * sneak-clicks a summoning block; that is intended.
     */
    @SubscribeEvent
    public static void sneakCycle(PlayerInteractEvent.RightClickBlock e) {
        Player p = e.getEntity();
        if (e.getHand() != InteractionHand.MAIN_HAND || !p.isSecondaryUseActive() || p.isSpectator()) return;
        if (p.getMainHandItem().getItem() instanceof BlockItem) return; // sneak-place stays vanilla's
        if (p.getMainHandItem().isEmpty() && p.getOffhandItem().getItem() instanceof BlockItem) return; // from the off-hand too
        BlockState state = e.getLevel().getBlockState(e.getPos());
        if (!(state.getBlock() instanceof SummoningBlock block)) return;
        ResourceLocation boss = block.ascensionBoss(state);
        if (boss == null) return;
        e.setCanceled(true);
        e.setCancellationResult(InteractionResult.sidedSuccess(e.getLevel().isClientSide()));
        BlockEntity be = e.getLevel().getBlockEntity(e.getPos());
        if (p instanceof ServerPlayer sp && be instanceof Holder holder) {
            cycle(holder.tierSelections(), sp, boss);
            be.setChanged();
        }
    }
}

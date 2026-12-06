package com.celestialascent.trial;

import com.celestialascent.core.CAReg;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.attachment.AttachmentType;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * What a player who died in a run had (B2b decision D11): every inventory slot by index (main, hotbar, armor, off-hand),
 * the XP, and the run's altar (where they respawn while it stands). Taken at the death, so nothing drops and the
 * keepInventory gamerule does not matter; given back at the respawn. A player attachment copied on death; empty, it is
 * not saved.
 */
public record TrialStash(Optional<GlobalPos> altar, List<ItemStack> items, int level, int total, float progress) {
    public static final TrialStash NONE = new TrialStash(Optional.empty(), List.of(), 0, 0, 0f);

    public static final Codec<TrialStash> CODEC = RecordCodecBuilder.create(i -> i.group(
            GlobalPos.CODEC.optionalFieldOf("altar").forGetter(TrialStash::altar),
            ItemStack.OPTIONAL_CODEC.listOf().fieldOf("items").forGetter(TrialStash::items),
            Codec.INT.optionalFieldOf("level", 0).forGetter(TrialStash::level),
            Codec.INT.optionalFieldOf("total", 0).forGetter(TrialStash::total),
            Codec.FLOAT.optionalFieldOf("progress", 0f).forGetter(TrialStash::progress)).apply(i, TrialStash::new));

    public static final Supplier<AttachmentType<TrialStash>> TYPE = CAReg.ATTACHMENTS.register("trial_stash",
            () -> AttachmentType.builder(() -> NONE).serialize(CODEC, s -> !s.isEmpty()).copyOnDeath().build());

    public boolean isEmpty() {
        return altar.isEmpty() && level == 0 && total == 0 && progress == 0 && items.stream().allMatch(ItemStack::isEmpty);
    }

    public static TrialStash get(Player p) {
        return p.getData(TYPE);
    }

    /**
     * At a death in a run: every slot and the XP into the stash with the run's altar; the inventory emptied, the XP 0. Past
     * the slots also the stack on the cursor and the 2 x 2 crafting grid (a death with the inventory open: the menu would
     * drop them at the respawn, at the death spot in the arena); they come back as extra stacks.
     */
    public static void stash(ServerPlayer p, GlobalPos altar) {
        Inventory inv = p.getInventory();
        List<ItemStack> items = new ArrayList<>();
        for (int i = 0; i < inv.getContainerSize(); i++) items.add(inv.getItem(i).copy());
        items.add(p.containerMenu.getCarried().copy());
        p.containerMenu.setCarried(ItemStack.EMPTY);
        CraftingContainer grid = p.inventoryMenu.getCraftSlots();
        for (int i = 0; i < grid.getContainerSize(); i++) items.add(grid.getItem(i).copy());
        grid.clearContent();
        p.setData(TYPE, new TrialStash(Optional.of(altar), List.copyOf(items), p.experienceLevel, p.totalExperience, p.experienceProgress));
        inv.clearContent();
        p.experienceLevel = 0;
        p.totalExperience = 0;
        p.experienceProgress = 0;
    }

    /**
     * At the respawn: every stack back in its own slot where it is free (else into the inventory, else dropped at the
     * player's feet), the XP back, the stash emptied. False if there was nothing.
     */
    public static boolean restore(ServerPlayer p) {
        TrialStash s = get(p);
        if (s.isEmpty()) return false;
        p.removeData(TYPE);
        Inventory inv = p.getInventory();
        List<ItemStack> later = new ArrayList<>();
        for (int i = 0; i < s.items().size(); i++) {
            ItemStack stack = s.items().get(i).copy();
            if (stack.isEmpty()) continue;
            if (i < inv.getContainerSize() && inv.getItem(i).isEmpty()) inv.setItem(i, stack);
            else later.add(stack);
        }
        for (ItemStack stack : later) {
            inv.add(stack);
            if (!stack.isEmpty()) p.drop(stack, false);
        }
        p.experienceLevel = s.level();
        p.totalExperience = s.total();
        p.experienceProgress = s.progress();
        return true;
    }
}

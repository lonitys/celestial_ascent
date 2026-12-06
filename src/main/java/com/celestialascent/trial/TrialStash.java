package com.celestialascent.trial;

import com.celestialascent.core.CAReg;
import com.mojang.datafixers.util.Pair;
import com.mojang.logging.LogUtils;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.attachment.AttachmentType;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * What a player who died in a run had (B2b decision D11): every inventory slot by index (main, hotbar, armor, off-hand),
 * the XP, and the run's altar (where they respawn while it stands). Taken at the death, so nothing drops and the
 * keepInventory gamerule does not matter; given back at the respawn. A player attachment copied on death; empty, it is
 * not saved. {@code extra} holds what a second {@link #stash} found while this one was still held (it never overwrites).
 */
public record TrialStash(Optional<GlobalPos> altar, List<ItemStack> items, int level, int total, float progress, List<ItemStack> extra) {
    private static final Logger LOGGER = LogUtils.getLogger();

    public static final TrialStash NONE = new TrialStash(Optional.empty(), List.of(), 0, 0, 0f, List.of());

    /**
     * One stack, read leniently: a stack that no longer parses (say, an item of a removed mod) is logged and read as an
     * empty slot, so it costs only itself, not the whole stash (NeoForge drops an attachment its codec cannot read).
     */
    private static final Codec<ItemStack> LENIENT_STACK = new Codec<>() {
        @Override
        public <T> DataResult<Pair<ItemStack, T>> decode(DynamicOps<T> ops, T input) {
            DataResult<Pair<ItemStack, T>> read;
            try {
                read = ItemStack.OPTIONAL_CODEC.decode(ops, input);
            } catch (RuntimeException e) {
                read = DataResult.error(e::toString);
            }
            if (read.result().isPresent()) return read;
            LOGGER.warn("A Trial stash stack could not be read and is skipped: {} ({})", input,
                    read.error().map(DataResult.Error::message).orElse("?"));
            return DataResult.success(Pair.of(ItemStack.EMPTY, input));
        }

        @Override
        public <T> DataResult<T> encode(ItemStack input, DynamicOps<T> ops, T prefix) {
            return ItemStack.OPTIONAL_CODEC.encode(input, ops, prefix);
        }
    };

    public static final Codec<TrialStash> CODEC = RecordCodecBuilder.create(i -> i.group(
            GlobalPos.CODEC.optionalFieldOf("altar").forGetter(TrialStash::altar),
            LENIENT_STACK.listOf().fieldOf("items").forGetter(TrialStash::items),
            Codec.INT.optionalFieldOf("level", 0).forGetter(TrialStash::level),
            Codec.INT.optionalFieldOf("total", 0).forGetter(TrialStash::total),
            Codec.FLOAT.optionalFieldOf("progress", 0f).forGetter(TrialStash::progress),
            LENIENT_STACK.listOf().optionalFieldOf("extra", List.of()).forGetter(TrialStash::extra)).apply(i, TrialStash::new));

    public static final Supplier<AttachmentType<TrialStash>> TYPE = CAReg.ATTACHMENTS.register("trial_stash",
            () -> AttachmentType.builder(() -> NONE).serialize(CODEC, s -> !s.isEmpty()).copyOnDeath().build());

    public boolean isEmpty() {
        return altar.isEmpty() && level == 0 && total == 0 && progress == 0 && items.stream().allMatch(ItemStack::isEmpty)
                && extra.stream().allMatch(ItemStack::isEmpty);
    }

    public static TrialStash get(Player p) {
        return p.getData(TYPE);
    }

    /**
     * At a death in a run: every slot and the XP into the stash with the run's altar; the inventory emptied, the XP 0. Past
     * the slots also the stack on the cursor and the 2 x 2 crafting grid (a death with the inventory open: the menu would
     * drop them at the respawn, at the death spot in the arena); they come back as extra stacks.
     * <p>
     * A second call while a stash is held (a death handler firing twice, a second death before the restore) never
     * overwrites it: the held stash stays as it is (its slots, its altar) and gets what the second call finds added
     * (every non-empty stack into {@code extra}, the XP added, see {@link #merge}).
     */
    public static void stash(ServerPlayer p, GlobalPos altar) {
        Inventory inv = p.getInventory();
        List<ItemStack> found = new ArrayList<>();
        for (int i = 0; i < inv.getContainerSize(); i++) found.add(inv.getItem(i).copy());
        found.add(p.containerMenu.getCarried().copy());
        CraftingContainer grid = p.inventoryMenu.getCraftSlots();
        for (int i = 0; i < grid.getContainerSize(); i++) found.add(grid.getItem(i).copy());
        TrialStash held = get(p);
        p.setData(TYPE, held.isEmpty()
                ? new TrialStash(Optional.of(altar), List.copyOf(found), p.experienceLevel, p.totalExperience, p.experienceProgress, List.of())
                : held.merge(found, p.experienceLevel, p.totalExperience, p.experienceProgress));
        p.containerMenu.setCarried(ItemStack.EMPTY);
        grid.clearContent();
        inv.clearContent();
        p.experienceLevel = 0;
        p.totalExperience = 0;
        p.experienceProgress = 0;
    }

    /**
     * This stash with a second snapshot added: its altar and slots kept, every non-empty stack found appended to
     * {@code extra}. The XP: both snapshots counted in points (the points vanilla's {@code Player.getXpNeededForNextLevel}
     * asks from level 0 to the level, plus the progress into the next), summed, and turned back into a level and progress
     * as vanilla's level-ups do; the totals (the score's points) summed.
     */
    TrialStash merge(List<ItemStack> found, int addLevel, int addTotal, float addProgress) {
        List<ItemStack> more = new ArrayList<>(extra);
        for (ItemStack s : found) if (!s.isEmpty()) more.add(s.copy());
        int sumTotal = (int) Math.min(Integer.MAX_VALUE, Math.max(0L, (long) total + addTotal));
        if (addLevel <= 0 && addProgress <= 0) return new TrialStash(altar, items, level, sumTotal, progress, List.copyOf(more));
        double points = points(level, progress) + points(addLevel, addProgress);
        long lo = 0, hi = Integer.MAX_VALUE;
        while (lo < hi) { // the highest level whose points are at most the sum
            long mid = (lo + hi + 1) >>> 1;
            if (pointsBelow(mid) <= points) lo = mid;
            else hi = mid - 1;
        }
        float into = (float) Math.max(0, (points - pointsBelow(lo)) / xpNeeded(lo));
        return new TrialStash(altar, items, (int) lo, sumTotal, Math.min(into, Math.nextDown(1f)), List.copyOf(more));
    }

    /** A level and its progress in points. */
    private static double points(int level, float progress) {
        int l = Math.max(0, level);
        return pointsBelow(l) + Math.max(0f, progress) * xpNeeded(l);
    }

    /** Vanilla's Player.getXpNeededForNextLevel at {@code level}. */
    private static double xpNeeded(long level) {
        return level >= 30 ? 112 + (level - 30) * 9.0 : level >= 15 ? 37 + (level - 15) * 5.0 : 7 + level * 2.0;
    }

    /** The points from level 0 to {@code level}: the sum of {@link #xpNeeded} below it, in closed form. */
    private static double pointsBelow(long level) {
        double l = level;
        if (level <= 16) return l * l + 6 * l;
        if (level <= 31) return 2.5 * l * l - 40.5 * l + 360;
        return 4.5 * l * l - 162.5 * l + 2220;
    }

    /**
     * At the respawn: every stack back in its own slot where it is free (else into the inventory, else dropped at the
     * player's feet), then the extra stacks the same way, the XP back; the stash is emptied last, so nothing is lost if
     * anything fails midway. False if there was nothing.
     */
    public static boolean restore(ServerPlayer p) {
        TrialStash s = get(p);
        if (s.isEmpty()) return false;
        Inventory inv = p.getInventory();
        List<ItemStack> later = new ArrayList<>();
        for (int i = 0; i < s.items().size(); i++) {
            ItemStack stack = s.items().get(i).copy();
            if (stack.isEmpty()) continue;
            if (i < inv.getContainerSize() && inv.getItem(i).isEmpty()) inv.setItem(i, stack);
            else later.add(stack);
        }
        for (ItemStack stack : s.extra()) if (!stack.isEmpty()) later.add(stack.copy());
        for (ItemStack stack : later) {
            inv.add(stack);
            if (!stack.isEmpty()) p.drop(stack, false);
        }
        p.experienceLevel = s.level();
        p.totalExperience = s.total();
        p.experienceProgress = s.progress();
        p.removeData(TYPE);
        return true;
    }
}

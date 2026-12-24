package com.celestialascent.test;

import com.celestialascent.evolution.Stages;
import com.celestialascent.evolution.build.Build;
import com.celestialascent.evolution.perk.PerkId;
import com.celestialascent.evolution.perk.PerkOption;
import com.celestialascent.evolution.perk.Perks;
import com.celestialascent.evolution.socket.Sockets;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/** The shared helpers of the builds' tests (perks and sockets): gear at a stage with its choices and splitters, worn and held. */
final class BuildTestKit {
    private BuildTestKit() {}

    /** A boss's id by its path, as a socket holds it. */
    static ResourceLocation boss(String path) {
        return Sockets.id(path);
    }

    /** A stack of {@code item} at {@code stage} (stage I: no stage component, as a fresh piece). */
    static ItemStack at(Item item, int stage) {
        ItemStack s = new ItemStack(item);
        if (stage > 1) s.set(Stages.STAGE.get(), stage);
        return s;
    }

    /** Sets the choices of stages II, III, IV and V in that order (NONE leaves a stage empty); returns {@code s}. */
    static ItemStack perks(ItemStack s, PerkOption... fromStageTwo) {
        for (int i = 0; i < fromStageTwo.length; i++) Perks.set(s, Perks.FIRST_STAGE + i, fromStageTwo[i]);
        return s;
    }

    /**
     * Sets the sockets to these bosses' splitters, as given (no stage check); returns {@code s}. At most Sockets.MAX: a
     * longer list would pass in memory and throw only when the stack is saved or synced, so it throws here.
     */
    static ItemStack sockets(ItemStack s, String... bossPaths) {
        if (bossPaths.length > Sockets.MAX) throw new IllegalArgumentException(bossPaths.length + " sockets, at most " + Sockets.MAX);
        List<ResourceLocation> ids = new ArrayList<>();
        for (String b : bossPaths) ids.add(boss(b));
        if (ids.isEmpty()) s.remove(Sockets.SOCKETS.get());
        else s.set(Sockets.SOCKETS.get(), List.copyOf(ids));
        return s;
    }

    /** Puts each piece into its own armour slot. */
    static void wear(ServerPlayer p, ItemStack... pieces) {
        for (ItemStack s : pieces) p.setItemSlot(p.getEquipmentSlotForItem(s), s);
    }

    /** Puts {@code weapon} into hotbar slot 0 and selects it: the main hand. */
    static void hold(ServerPlayer p, ItemStack weapon) {
        p.getInventory().setItem(0, weapon);
        p.getInventory().selected = 0;
    }

    /** A stack of {@code item} at {@code stage} with each of these perks chosen at its own stage. */
    static ItemStack piece(Item item, int stage, PerkId... perks) {
        ItemStack s = at(item, stage);
        for (PerkId id : perks) Perks.set(s, id.stage, id.option);
        return s;
    }

    /** The equipment applied as a real tick applies it: item modifiers, set bonuses, the build's player modifiers. */
    static void apply(ServerPlayer p) {
        BenchGear.applyEquipment(p);
    }

    /** A build's tick for a player that never ticks itself: every part's tick, then the player modifiers' sync. */
    static void tick(ServerPlayer p) {
        Build.tick(p);
        Build.syncPlayer(p);
    }
}

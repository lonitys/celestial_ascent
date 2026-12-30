package com.celestialascent.test;

import com.celestialascent.evolution.Stages;
import com.celestialascent.evolution.build.Build;
import com.celestialascent.evolution.build.Parts;
import com.celestialascent.evolution.perk.PerkId;
import com.celestialascent.evolution.perk.PerkOption;
import com.celestialascent.evolution.perk.Perks;
import com.celestialascent.evolution.socket.PowerId;
import com.celestialascent.evolution.socket.SocketPower;
import com.celestialascent.evolution.socket.Sockets;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.CriticalHitEvent;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** The shared helpers of the builds' tests (perks and sockets): gear at a stage with its choices and splitters, worn and held. */
final class BuildTestKit {
    private BuildTestKit() {}

    /** A plain tooltip with Shift held, as the client's flag tells it (the tooltip's second page, BuildTooltip.paged). */
    static final TooltipFlag SHIFT = new TooltipFlag() {
        @Override
        public boolean isAdvanced() {
            return false;
        }

        @Override
        public boolean isCreative() {
            return false;
        }

        @Override
        public boolean hasShiftDown() {
            return true;
        }
    };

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

    /** Runs {@code r} with {@code probe} in the place of what a socket power does. */
    static void withPower(PowerId id, SocketPower probe, Runnable r) {
        Map<PowerId, SocketPower> powers = powers();
        SocketPower was = powers.put(id, probe);
        try {
            r.run();
        } finally {
            if (was == null) powers.remove(id);
            else powers.put(id, was);
        }
    }

    @SuppressWarnings("unchecked")
    private static Map<PowerId, SocketPower> powers() {
        try {
            Field f = Parts.class.getDeclaredField("POWERS");
            f.setAccessible(true);
            return (Map<PowerId, SocketPower>) f.get(null);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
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

    /**
     * A build's tick for a player that never ticks itself, in a real tick's order: the player modifiers' sync first
     * (ArmorSets.onTick, NORMAL), then every part's tick (BuildEvents.onTick, LOW). A part whose modifier follows its own
     * tick's state syncs itself when that state changes, so no test may lean on a tick of lag.
     */
    static void tick(ServerPlayer p) {
        Build.syncPlayer(p);
        Build.tick(p);
    }

    /** A real swing's mark: posts AttackEntityEvent (this tick's swing at {@code target}), no damage. */
    static void swing(ServerPlayer p, LivingEntity target) {
        NeoForge.EVENT_BUS.post(new AttackEntityEvent(p, target));
    }

    /**
     * A final critical hit's mark: posts CriticalHitEvent as Player.attack does for a vanilla crit. The real event runs
     * WeaponAbilities.crit too, which calls a falling star for a Stellar weapon at night or an Ascendant weapon in the main
     * hand: a crit test holds another weapon.
     */
    static void crit(ServerPlayer p, LivingEntity target) {
        NeoForge.EVENT_BUS.post(new CriticalHitEvent(p, target, 1.5f, true));
    }

    /** A melee hit of the player's held weapon, as the tests and the bench deal it. */
    static boolean meleeHit(ServerPlayer p, LivingEntity target, float amount) {
        return target.hurt(p.damageSources().playerAttack(p), amount);
    }

    /** A fully charged attack strength: the player's real tick, 25 times (Player.tick raises the attack ticker). */
    static void charge(ServerPlayer p) {
        for (int i = 0; i < 25; i++) p.doTick();
    }
}

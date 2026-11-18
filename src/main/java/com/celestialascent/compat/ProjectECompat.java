package com.celestialascent.compat;

import com.celestialascent.CelestialAscent;
import com.celestialascent.armor.ArmorSets;
import com.celestialascent.armor.CelestialArmorItem;
import com.celestialascent.core.ModConfig;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.capabilities.EntityCapability;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.reflect.Method;
import java.math.BigInteger;

/**
 * Optional ProjectE integration without a compile-time dependency: worn Celestial armor slowly
 * repairs itself by spending the wearer's transmutation EMC. The piece's value comes from ProjectE
 * ({@code IEMCProxy}): crafted pieces have no fixed value of ours (see {@link Emc}).
 */
@EventBusSubscriber(modid = CelestialAscent.MODID)
public final class ProjectECompat {
    private ProjectECompat() {}

    private static final Logger LOG = LoggerFactory.getLogger("celestialascent/projecte");
    private static boolean tried;
    private static EntityCapability<Object, Void> knowledge;
    private static Method getEmc, setEmc, syncEmc, getValue;
    private static Object emcProxy;

    /** True when ProjectE is installed and its knowledge and EMC APIs were found. */
    @SuppressWarnings("unchecked")
    public static boolean available() {
        if (tried) return knowledge != null;
        tried = true;
        if (!ModList.get().isLoaded("projecte")) return false;
        try {
            Class<?> k = Class.forName("moze_intel.projecte.api.capabilities.IKnowledgeProvider");
            getEmc = k.getMethod("getEmc");
            setEmc = k.getMethod("setEmc", BigInteger.class);
            syncEmc = k.getMethod("syncEmc", ServerPlayer.class);
            Class<?> proxy = Class.forName("moze_intel.projecte.api.proxy.IEMCProxy");
            emcProxy = proxy.getField("INSTANCE").get(null);
            getValue = proxy.getMethod("getValue", ItemLike.class);
            knowledge = (EntityCapability<Object, Void>) (EntityCapability<?, Void>) EntityCapability.createVoid(
                    ResourceLocation.fromNamespaceAndPath("projecte", "knowledge"), k);
            LOG.info("ProjectE detected: EMC armor repair enabled");
            return true;
        } catch (ReflectiveOperationException | LinkageError e) {
            LOG.warn("ProjectE present but its API could not be reached; EMC repair disabled", e);
            knowledge = null;
            return false;
        }
    }

    /** EMC per durability point: a fraction of the piece's EMC value spread over its durability. */
    public static long costPerPoint(long itemEmc, int maxDamage) {
        if (maxDamage <= 0) return Long.MAX_VALUE;
        return Math.max(16, itemEmc / maxDamage / 8);
    }

    /** ProjectE's EMC value of an item, 0 without ProjectE or without a value. */
    public static long value(ItemLike item) {
        if (!available()) return 0;
        try {
            return (long) getValue.invoke(emcProxy, item);
        } catch (ReflectiveOperationException e) {
            return 0;
        }
    }

    /** The player's transmutation EMC, or null without ProjectE (used by the GameTests). */
    public static BigInteger emc(ServerPlayer p) {
        Object provider = available() ? p.getCapability(knowledge) : null;
        if (provider == null) return null;
        try {
            return (BigInteger) getEmc.invoke(provider);
        } catch (ReflectiveOperationException ex) {
            return null;
        }
    }

    /** Sets the player's transmutation EMC (GameTests); false without ProjectE. */
    public static boolean setEmc(ServerPlayer p, BigInteger value) {
        Object provider = available() ? p.getCapability(knowledge) : null;
        if (provider == null) return false;
        try {
            setEmc.invoke(provider, value);
            return true;
        } catch (ReflectiveOperationException ex) {
            return false;
        }
    }

    @SubscribeEvent
    public static void tick(PlayerTickEvent.Post e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || p.tickCount % 20 != 0 || !ModConfig.PROJECTE_REPAIR.get() || !available()) return;
        repair(p);
    }

    /** Spends EMC on up to 5 durability points per damaged Celestial armor piece (once a second from the tick). */
    public static void repair(ServerPlayer p) {
        Object provider = available() ? p.getCapability(knowledge) : null;
        if (provider == null) return;
        try {
            BigInteger emc = (BigInteger) getEmc.invoke(provider);
            BigInteger start = emc;
            for (ItemStack s : ArmorSets.pieces(p)) {
                if (!(s.getItem() instanceof CelestialArmorItem) || !s.isDamaged()) continue;
                long value = (long) getValue.invoke(emcProxy, s.getItem());
                if (value <= 0) continue;
                BigInteger cost = BigInteger.valueOf(costPerPoint(value, s.getMaxDamage()));
                int points = Math.min(5, s.getDamageValue());
                while (points > 0 && emc.compareTo(cost) >= 0) {
                    emc = emc.subtract(cost);
                    s.setDamageValue(s.getDamageValue() - 1);
                    points--;
                }
            }
            if (!emc.equals(start)) {
                setEmc.invoke(provider, emc);
                sync(provider, p);
            }
        } catch (ReflectiveOperationException ex) {
            LOG.warn("EMC repair failed; disabling", ex);
            knowledge = null;
        }
    }

    /** Tells the client about the new EMC (ProjectE's own packet); a failure here does not undo the repair. */
    private static void sync(Object provider, ServerPlayer p) {
        if (p.connection == null) return;
        try {
            syncEmc.invoke(provider, p);
        } catch (ReflectiveOperationException ex) {
            LOG.debug("EMC sync to {} failed", p.getScoreboardName(), ex);
        }
    }
}

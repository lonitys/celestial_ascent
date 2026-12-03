package com.celestialascent.titans;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.ArenaEditData;
import com.google.common.collect.MapMaker;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityInvulnerabilityCheckEvent;
import org.jetbrains.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * A Magma Titan's own magma is no vanilla hot floor (B1 Task 24): {@code MagmaBlock.stepOn}'s damage (1 a hit, about 2
 * a second through the hurt immunity) to a creature on one of its magma edits ({@link #isTitanMagma}: a
 * {@link MagmaTitan#CRACKS}, {@link MagmaTitan#STREAMS} or {@link MagmaTitan#FIST_CRACKS} edit; the arena record
 * decides, any Magma Titan's) is refused, and the step is kept ({@link #lastStep}). Its titan's burn clock burns it
 * instead, once a pulse, inside {@link MagmaTitan#BURN_CAP}: whoever stands on its magma at the pulse or stepped on it
 * since the last one, unless vanilla would have refused it the hot floor anyway ({@link #vanillaRefuses}). While that
 * titan is in a scene or unloaded its magma does not burn.
 * <p>
 * Natural magma, a player's, and magma that was already there when the titan cracked the ground keep vanilla's hot
 * floor (never recorded: {@link com.celestialascent.boss.ArenaEdits#set} records nothing where the block is already the
 * one asked for). So do the magma rings of the magma shrine's floor (rings at 4, 8, 12 and 16 blocks from the altar,
 * tools/make_shrines.py), structure blocks, also where a crack or a stream crosses them: on a ring cell a player can
 * take the clock's {@link MagmaTitan#BURN_CAP} and vanilla's hot floor (about 2 a second, unscaled) together, with
 * vanilla's escapes from the latter. The rings are the arena's, visible and avoidable, and the same as in 1.1.0 (B1:
 * the cap is on the titan's own damage over time).
 * <p>
 * Refused through the invulnerability check, as the armor sets' immunities are: a cancelled incoming-damage event
 * leaves the damage on NeoForge 21.1's damage stack. Server thread only; nothing is saved.
 */
@EventBusSubscriber(modid = CelestialAscent.MODID)
public final class MagmaHotFloor {
    private MagmaHotFloor() {}

    /**
     * A creature's last step on a Magma Titan's magma that was refused vanilla's hot floor: the block and the game
     * time.
     */
    public record Step(BlockPos pos, long time) {}

    /**
     * Each creature's last refused step (server thread; weak keys: a creature gone takes its step with it). The keys
     * compare by identity, not with {@code Entity.equals} (the entity id): a respawned player is a new
     * {@code ServerPlayer} with the dead one's id, and must neither find the dead one's step nor have its own kept
     * under the dead one.
     */
    private static final Map<LivingEntity, Step> STEPS = new MapMaker().weakKeys().makeMap();

    /** True while {@link #vanillaRefuses} asks (the server thread): this listener refuses nothing then. */
    private static boolean asking;

    /**
     * Whether an arena edit's tag is one of a Magma Titan's magma ({@link MagmaTitan#CRACKS},
     * {@link MagmaTitan#STREAMS}, {@link MagmaTitan#FIST_CRACKS}).
     */
    static boolean magmaTag(@Nullable String tag) {
        return MagmaTitan.CRACKS.equals(tag) || MagmaTitan.STREAMS.equals(tag) || MagmaTitan.FIST_CRACKS.equals(tag);
    }

    /**
     * Whether the block is one of a Magma Titan's magma edits, as the arena record has it (a magma edit standing
     * there): also while the titan that laid it is unloaded.
     */
    static boolean isTitanMagma(ServerLevel level, BlockPos p) {
        return magmaTag(ArenaEditData.get(level).standingTag(level, p));
    }

    /**
     * Whether vanilla would refuse {@code e} a hot floor's hit, this listener's own refusal aside: the invulnerability
     * check ({@code isInvulnerableTo}, with every other listener of it: a fire-immune type, Frost Walker or any
     * enchantment immune to it, a player's {@code doFireDamage} game rule, the Ascendant set's refusal of fire), or
     * Fire Resistance against fire damage, which vanilla's {@code hurt} checks apart. Asked with {@link #asking} set,
     * so this listener neither answers for its own magma nor keeps a step.
     */
    static boolean vanillaRefuses(ServerLevel s, LivingEntity e) {
        DamageSource hot = s.damageSources().hotFloor();
        boolean outer = asking;
        asking = true;
        try {
            return e.isInvulnerableTo(hot)
                    || (hot.is(DamageTypeTags.IS_FIRE) && e.hasEffect(MobEffects.FIRE_RESISTANCE));
        } finally {
            asking = outer;
        }
    }

    /**
     * The creature's last step refused on a Magma Titan's magma, or null (none kept, or its titan burned it for it).
     * GameTest hook too.
     */
    @Nullable
    public static Step lastStep(LivingEntity e) {
        return STEPS.get(e);
    }

    /** Every kept step taken at game time {@code since} or later, by creature (a copy). */
    static Map<LivingEntity, Step> stepsSince(long since) {
        Map<LivingEntity, Step> out = new LinkedHashMap<>();
        STEPS.forEach((e, step) -> {
            if (step.time() >= since) out.put(e, step);
        });
        return out;
    }

    /** Forgets the creature's step: its titan's clock burned it for that step (once a pulse however many). */
    static void forget(LivingEntity e) {
        STEPS.remove(e);
    }

    /**
     * Vanilla's hot floor on a Magma Titan's magma: refused, and the step kept. Asked exactly where vanilla would hurt
     * ({@code MagmaBlock.stepOn} already skips a sneaking creature), at the block {@code stepOn} is given
     * ({@code getOnPosLegacy}).
     */
    @SubscribeEvent
    @SuppressWarnings("deprecation") // getOnPosLegacy: the position MagmaBlock.stepOn is given
    public static void onInvulnerabilityCheck(EntityInvulnerabilityCheckEvent e) {
        if (asking || e.isInvulnerable() || !e.getSource().is(DamageTypes.HOT_FLOOR)) return;
        if (!(e.getEntity() instanceof LivingEntity victim) || !(victim.level() instanceof ServerLevel s)) return;
        BlockPos on = victim.getOnPosLegacy();
        if (!isTitanMagma(s, on)) return;
        e.setInvulnerable(true);
        STEPS.put(victim, new Step(on.immutable(), s.getGameTime()));
    }
}

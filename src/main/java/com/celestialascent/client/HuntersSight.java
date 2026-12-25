package com.celestialascent.client;

import com.celestialascent.CelestialAscent;
import com.celestialascent.armor.AbilityTargets;
import com.celestialascent.evolution.build.Build;
import com.celestialascent.evolution.perk.PerkId;
import com.celestialascent.evolution.perk.PerkValues;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;

/**
 * Hunter's Sight (a helmet's stage II A perk; decisions E and B.12): a monster under the wearer's crosshair within
 * {@link PerkValues#HUNTERS_SIGHT_RANGE} blocks glows for {@link PerkValues#HUNTERS_SIGHT_TICKS} ticks after the last
 * look, on the wearer's own screen only.
 *
 * <p>Each client tick picks the entity under the crosshair (a block in the way stops the look), and the {@link Tracker}
 * remembers it. The mod's client mixin on Minecraft.shouldEntityAppearGlowing asks {@link #glows}. No entity's glowing
 * flag changes and the server does nothing, so no other player sees it and no boss's state is touched.
 */
@EventBusSubscriber(modid = CelestialAscent.MODID, value = Dist.CLIENT)
public final class HuntersSight {
    private HuntersSight() {}

    private static final Tracker TRACKER = new Tracker();

    /** Whether {@code e} glows for the local player by Hunter's Sight: the client mixin's one call, every frame and entity. */
    public static boolean glows(Entity e) {
        if (TRACKER.isEmpty()) return false;
        Minecraft mc = Minecraft.getInstance();
        return mc.level != null && e.level() == mc.level && TRACKER.glows(e.getId(), mc.level.getGameTime());
    }

    /** The local player's look: marks the monster under its crosshair while its helmet has the perk; forgets all otherwise. */
    @SubscribeEvent
    public static void tick(ClientTickEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null || mc.level == null || !Build.of(p).has(PerkId.HUNTERS_SIGHT)) {
            TRACKER.clear();
            return;
        }
        long now = mc.level.getGameTime();
        TRACKER.prune(now);
        Entity seen = lookedAt(p);
        if (seen != null) TRACKER.saw(seen.getId(), now);
    }

    /**
     * The entity under the crosshair within range, up to the first block in the way, if it is a candidate
     * ({@link Tracker#candidate}); else null. A pig or a player in front of a monster hides it, as the look stops there.
     */
    private static @Nullable Entity lookedAt(LocalPlayer p) {
        double range = PerkValues.HUNTERS_SIGHT_RANGE;
        Vec3 eye = p.getEyePosition();
        Vec3 look = p.getViewVector(1f);
        HitResult block = p.pick(range, 1f, false);
        double reach = block.getType() == HitResult.Type.MISS ? range : block.getLocation().distanceTo(eye);
        Vec3 end = eye.add(look.scale(reach));
        AABB box = p.getBoundingBox().expandTowards(look.scale(reach)).inflate(1);
        EntityHitResult hit = ProjectileUtil.getEntityHitResult(p, eye, end, box, x -> !x.isSpectator() && x.isPickable(), reach * reach);
        return hit != null && Tracker.candidate(p, hit.getEntity()) ? hit.getEntity() : null;
    }

    /**
     * What the wearer has looked at, by entity id: each glows until {@link PerkValues#HUNTERS_SIGHT_TICKS} ticks after its
     * last look. A mark from a later clock (another world's) shows nothing.
     *
     * <p>It reads no client class, so the GameTests (a dedicated server) use it without its outer class, whose other half
     * reads the client.
     */
    public static final class Tracker {
        private final Map<Integer, Long> until = new HashMap<>();

        /** The wearer looked at entity {@code id} at {@code now}: it glows for the next HUNTERS_SIGHT_TICKS ticks. */
        public void saw(int id, long now) {
            until.put(id, now + PerkValues.HUNTERS_SIGHT_TICKS);
        }

        /** Whether entity {@code id} glows at {@code now}. */
        public boolean glows(int id, long now) {
            Long end = until.get(id);
            return end != null && now < end && now >= end - PerkValues.HUNTERS_SIGHT_TICKS;
        }

        /** Forgets every mark that has run out, and every mark of a later clock. */
        public void prune(long now) {
            until.values().removeIf(end -> now >= end || now < end - PerkValues.HUNTERS_SIGHT_TICKS);
        }

        public void clear() {
            until.clear();
        }

        public boolean isEmpty() {
            return until.isEmpty();
        }

        public int size() {
            return until.size();
        }

        /**
         * Whether the perk marks {@code e} for {@code viewer}: a living monster (an Enemy, bosses and minions too), no
         * player's ally, no one on the viewer's team, within {@link PerkValues#HUNTERS_SIGHT_RANGE} blocks, never the viewer.
         */
        public static boolean candidate(Player viewer, Entity e) {
            return e != viewer && e instanceof LivingEntity le && le.isAlive() && !le.isSpectator() && e instanceof Enemy
                    && !AbilityTargets.ally(e) && !viewer.isAlliedTo(e)
                    && viewer.distanceToSqr(e) <= (double) PerkValues.HUNTERS_SIGHT_RANGE * PerkValues.HUNTERS_SIGHT_RANGE;
        }
    }
}

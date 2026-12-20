package com.celestialascent.abyss;

import com.celestialascent.CelestialAscent;
import com.celestialascent.armor.AbilityTargets;
import com.celestialascent.armor.ArmorAbility;
import com.celestialascent.armor.ArmorSets;
import com.celestialascent.armor.ArmorStages;
import com.celestialascent.armor.PlayerFx;
import com.celestialascent.armor.PlayerStamps;
import com.celestialascent.armor.SetId;
import com.celestialascent.boss.SafePush;
import com.celestialascent.core.Fx2;
import com.celestialascent.core.Travel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Void set: void dash on the ability key (brief invulnerability), immunity to wither and darkness,
 * and the void cannot claim you: falling out of the world returns you to your last footing. At set stage IV the dash
 * leaves a rift that pulls monsters in (Void Rift); at V a death becomes 3 s of intangibility (Void Shroud), once every
 * 5 minutes.
 */
@EventBusSubscriber(modid = CelestialAscent.MODID)
public class VoidAbilities implements ArmorAbility {
    public static final int DASH_COOLDOWN = 80;
    /** Ticks the dash makes the wearer invulnerable. */
    public static final int DASH_INVULNERABLE = 12;
    /** The dash's cooldown never goes below this: above its invulnerable ticks. */
    public static final int DASH_FLOOR = DASH_INVULNERABLE + 1;

    /** The dash's cooldown at a set stage: a fifth less a stage, rounded, at least {@link #DASH_FLOOR} (80, 64, 51, 41, 33). */
    public static int dashCooldown(int setStage) {
        return com.celestialascent.evolution.StageValues.recast(DASH_COOLDOWN, DASH_FLOOR, setStage);
    }

    /** Void Rift (set stage IV): its life (ticks), reach and pull a tick. */
    public static final int RIFT_TICKS = 40;
    public static final double RIFT_RADIUS = 5, RIFT_PULL = 0.15;
    /** Void Shroud (set stage V): the health it leaves (share of max), its intangibility and cooldown (ticks: 5 minutes). */
    public static final float SHROUD_HEALTH = 0.3f;
    public static final int SHROUD_TICKS = 60, SHROUD_COOLDOWN = 6000;
    /**
     * The key of the game time of a player's last Shroud, in its persisted data (Player.PERSISTED_NBT_TAG inside the
     * persistent data): saved with the player and copied to the respawned one, so a logout, a restart and a death all keep it.
     */
    public static final String SHROUD_KEY = CelestialAscent.MODID + ":void_shroud";
    private static final int VOID_COLOR = 0x8A2BE2;

    private record Rift(ResourceKey<Level> level, Vec3 at) {}

    /** Each player's last rift, its spot and level (one at a time: a new dash moves it). */
    private static final Map<UUID, Rift> RIFTS = new HashMap<>();
    /** When each player's last rift opened: it is open for {@link #RIFT_TICKS} from then. */
    private static final PlayerStamps RIFT_OPENED = new PlayerStamps();
    /** When each player was last Shrouded: intangible for {@link #SHROUD_TICKS} from then (the cooldown is in its persisted data). */
    private static final PlayerStamps SHROUDED = new PlayerStamps();

    /** The spot of the player's open rift, or null. */
    public static @Nullable Vec3 riftAt(ServerPlayer p) {
        Rift r = RIFTS.get(p.getUUID());
        return r == null || !RIFT_OPENED.within(p, p.level().getGameTime(), RIFT_TICKS) || r.level() != p.level().dimension() ? null : r.at();
    }

    /** Each wearer's last dash: its cooldown, and its {@link #DASH_INVULNERABLE} invulnerable ticks from then. */
    private final PlayerStamps lastDash = new PlayerStamps();
    /**
     * Where each wearer last stood, and in which level: a footing is the way back only in its own level. Shared by the Void
     * set and the Ascendant's (one is worn at a time) and cleared at logout ({@link #onLogout}), so a footing never outlives
     * the world it was taken in (single player opens many worlds in one game, each with its own levels of the same names).
     */
    private static final Map<UUID, Footing> LAST_FOOTING = new HashMap<>();

    private record Footing(ResourceKey<Level> level, BlockPos pos) {}

    @Override
    public void tick(ServerPlayer p) {
        Vec3 rift = riftAt(p);
        if (rift != null) pull(p, rift);
        else RIFTS.remove(p.getUUID());
        if (p.hasEffect(MobEffects.WITHER)) p.removeEffect(MobEffects.WITHER);
        if (p.hasEffect(MobEffects.DARKNESS)) p.removeEffect(MobEffects.DARKNESS);
        if (p.onGround()) LAST_FOOTING.put(p.getUUID(), new Footing(p.level().dimension(), p.blockPosition()));
        boolean intoVoid = p.getY() < p.level().getMinBuildHeight() - 8;
        // In the Fallen Stars the void is the way into the Abyss, so it is left alone there.
        if (intoVoid && p.level().dimension() != Travel.FALLEN_STARS) {
            BlockPos back = rescueSpot(p);
            if (back == null) return;
            p.teleportTo(back.getX() + 0.5, back.getY() + 1, back.getZ() + 0.5);
            p.resetFallDistance();
            p.setDeltaMovement(Vec3.ZERO);
            p.serverLevel().playSound(null, back, SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1f, 0.5f);
        }
    }

    /** The rift's pull: each monster within {@link #RIFT_RADIUS} of its spot, never a boss, drawn {@link #RIFT_PULL} toward it, made safe. */
    private static void pull(ServerPlayer p, Vec3 at) {
        for (LivingEntity e : AbilityTargets.monstersNear(p, at, RIFT_RADIUS)) {
            if (AbilityTargets.boss(e)) continue;
            Vec3 to = new Vec3(at.x - e.getX(), 0, at.z - e.getZ());
            if (to.lengthSqr() < 0.36) continue;
            Vec3 v = SafePush.of(e, to.normalize().scale(RIFT_PULL));
            e.push(v.x, v.y, v.z);
            e.hurtMarked = true;
        }
    }

    /** A player who logs out leaves no rift's spot and no footing behind (its stamps go at the logout too: PlayerStamps). */
    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent e) {
        RIFTS.remove(e.getEntity().getUUID());
        LAST_FOOTING.remove(e.getEntity().getUUID());
    }

    /**
     * Where the void rescue puts a wearer back: its last footing if it stood in this level; with none here, the shared
     * spawn position, but only in the overworld, whose spawn it is; else nowhere, and the void claims the wearer as it would
     * anyone. A footing (or the spawn) of another level lies over this level's void, and the rescue would loop until the
     * void's damage killed the wearer. One footing per wearer, with its level: the last ground it stood on anywhere. So in a
     * level where it has no footing (but the overworld, with its spawn) there is no rescue: an Ascendant wearer, immune to the
     * void's damage, flies back up.
     */
    private BlockPos rescueSpot(ServerPlayer p) {
        Footing f = LAST_FOOTING.get(p.getUUID());
        if (f != null && f.level() == p.level().dimension()) return f.pos();
        return p.level().dimension() == Level.OVERWORLD ? p.level().getSharedSpawnPos() : null;
    }

    @Override
    public void onKey(ServerPlayer p, int key) {
        if (key != 0) return;
        long now = p.level().getGameTime();
        int stage = ArmorStages.setStage(p);
        if (!lastDash.ready(p, now, dashCooldown(stage))) return;
        lastDash.stamp(p, now);
        // Set stage IV of a worn Void set: the dash leaves a rift where it started (never an Ascendant wearer's).
        if (stage >= 4 && ArmorSets.fullSet(p) == SetId.VOID) {
            RIFTS.put(p.getUUID(), new Rift(p.level().dimension(), p.position()));
            RIFT_OPENED.stamp(p, now);
            PlayerFx.send(p, Fx2.volume(p.position(), 1.2, 2.4, RIFT_TICKS).material(Fx2.Material.VOID).color(VOID_COLOR).with(Fx2.VORTEX));
            PlayerFx.send(p, Fx2.pool(p.position(), RIFT_RADIUS, RIFT_TICKS).inner(RIFT_RADIUS - 0.8).material(Fx2.Material.NEBULA).color(VOID_COLOR));
        }
        Vec3 look = p.getLookAngle();
        p.setDeltaMovement(look.x * 2.4, Math.max(0.2, look.y * 1.4), look.z * 2.4);
        p.hurtMarked = true;
        p.resetFallDistance();
        p.serverLevel().sendParticles(ParticleTypes.REVERSE_PORTAL, p.getX(), p.getY() + 1, p.getZ(), 40, 0.4, 0.8, 0.4, 0.2);
        p.serverLevel().playSound(null, p.blockPosition(), SoundEvents.ENDER_DRAGON_FLAP, SoundSource.PLAYERS, 0.8f, 1.6f);
        if (stage >= 3) {
            // Set stage III: the dash tears through the monsters it passes.
            java.util.Set<UUID> hit = new java.util.HashSet<>();
            for (int t = 1; t <= 8; t++) {
                com.celestialascent.core.Scheduler.later(p.serverLevel(), t, () -> {
                    if (!p.isAlive()) return;
                    for (var e : p.level().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(1.2),
                            e -> e != p && e instanceof net.minecraft.world.entity.monster.Enemy && hit.add(e.getUUID()))) {
                        e.hurt(p.damageSources().playerAttack(p), 5);
                        p.serverLevel().sendParticles(ParticleTypes.REVERSE_PORTAL, e.getX(), e.getY() + 1, e.getZ(), 20, 0.3, 0.5, 0.3, 0.2);
                    }
                });
            }
        }
    }

    /**
     * Invulnerable for a moment after the dash, as vanilla's invulnerability is: to everything but what bypasses it
     * (falling out of the world, {@code /kill}) and a creative player's hits; and so for 3 s after a Void Shroud. Never from
     * a stamp of a later clock (another world's).
     */
    @Override
    public boolean invulnerableTo(ServerPlayer p, DamageSource source) {
        long now = p.level().getGameTime();
        boolean dash = lastDash.within(p, now, DASH_INVULNERABLE), shroud = SHROUDED.within(p, now, SHROUD_TICKS);
        return (dash || shroud) && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) && !source.isCreativePlayer();
    }

    /**
     * Void Shroud: at set stage V of a worn Void set, a death (not by damage that bypasses invulnerability, and only once a
     * held totem has had its turn: vanilla checks it before the death) becomes {@link #SHROUD_HEALTH} of max health and
     * {@link #SHROUD_TICKS} of intangibility ({@link #invulnerableTo}), once every {@link #SHROUD_COOLDOWN} ticks, the time
     * kept in the player's persisted data ({@link #SHROUD_KEY}; a time later than now, another world's, counts as none).
     * HIGH: before the Trial's own listener (LOWEST, which skips a cancelled death), so a player in a run stays in it with
     * everything.
     */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void shroud(LivingDeathEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || e.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return;
        if (ArmorSets.fullSet(p) != SetId.VOID || ArmorStages.setStage(p) < 5) return;
        long now = p.level().getGameTime();
        // The persisted part of the player's data, which NeoForge copies to the respawned player (ServerPlayer.restoreFrom).
        CompoundTag data = p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        if (data.contains(SHROUD_KEY)) {
            long since = now - data.getLong(SHROUD_KEY);
            if (since >= 0 && since < SHROUD_COOLDOWN) return;
        }
        data.putLong(SHROUD_KEY, now);
        p.getPersistentData().put(Player.PERSISTED_NBT_TAG, data);
        e.setCanceled(true);
        p.setHealth(p.getMaxHealth() * SHROUD_HEALTH);
        SHROUDED.stamp(p, now);
        PlayerFx.send(p, Fx2.dome(p.position().add(0, 0.1, 0), 1.6, SHROUD_TICKS).material(Fx2.Material.VOID).color(VOID_COLOR));
        p.serverLevel().playSound(null, p.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1f, 0.4f);
    }

    /** The Void 2-piece (spec §2.1): immune to Darkness (removed each tick, as the full set does). */
    public static class TwoPiece implements ArmorAbility {
        @Override
        public void tick(ServerPlayer p) {
            if (p.hasEffect(MobEffects.DARKNESS)) p.removeEffect(MobEffects.DARKNESS);
        }
    }
}

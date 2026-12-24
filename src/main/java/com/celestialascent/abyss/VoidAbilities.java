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
import com.celestialascent.core.Fx2Shapes;
import com.celestialascent.core.Scheduler;
import com.celestialascent.core.Travel;
import com.celestialascent.evolution.StageValues;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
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
        return StageValues.recast(DASH_COOLDOWN, DASH_FLOOR, setStage);
    }

    /** Void Rift (set stage IV): its life (ticks), reach and pull a tick on land. */
    public static final int RIFT_TICKS = 40;
    public static final double RIFT_RADIUS = 5, RIFT_PULL = 0.15;
    /** A monster this near the rift's spot (blocks, across) is not pulled: it is there. */
    public static final double RIFT_DEAD_ZONE = 0.6;
    /**
     * The most speed across, toward its rift, the pull builds (blocks a tick): its own pull and about a zombie's walk on
     * land (0.12). A monster already that fast toward the rift (sliding, or running there itself) is not pulled faster.
     */
    public static final double RIFT_MAX_SPEED = RIFT_PULL + 0.12;
    /** Ticks after a rift opens in which a dash opens no other: one rift every 5 s (the dash itself works as ever). */
    public static final int RIFT_GAP = 100;
    /** Void Shroud (set stage V): the health it leaves (share of max), its intangibility and cooldown (ticks: 5 minutes). */
    public static final float SHROUD_HEALTH = 0.3f;
    public static final int SHROUD_TICKS = 60, SHROUD_COOLDOWN = 6000;
    /**
     * The key of the game time of a player's last Shroud, in its persisted data (Player.PERSISTED_NBT_TAG inside the
     * persistent data): saved with the player and copied to the respawned one, so a logout, a restart and a death all keep it.
     */
    public static final String SHROUD_KEY = CelestialAscent.MODID + ":void_shroud";
    private static final int VOID_COLOR = 0x8A2BE2;
    /** The Void set's crack magenta: the rift's rim. */
    private static final int CRACK_COLOR = 0xFF4FD6;
    /** How many beams of light make the rift's rim (a polygon close to its circle). */
    public static final int RIM_BEAMS = 12;

    private record Rift(ResourceKey<Level> level, Vec3 at) {}

    /** Each player's last rift, its spot and level (one at a time: a new dash moves it). */
    private static final Map<UUID, Rift> RIFTS = new HashMap<>();
    /** When each player's last rift opened: it is open for {@link #RIFT_TICKS} from then, and the next waits {@link #RIFT_GAP}. */
    private static final PlayerStamps RIFT_OPENED = new PlayerStamps();
    /** When each player was last Shrouded: intangible for {@link #SHROUD_TICKS} from then (the cooldown is in its persisted data). */
    private static final PlayerStamps SHROUDED = new PlayerStamps();

    /** The spot of the player's open rift, or null. */
    public static @Nullable Vec3 riftAt(ServerPlayer p) {
        Rift r = RIFTS.get(p.getUUID());
        boolean open = r != null && RIFT_OPENED.within(p, p.level().getGameTime(), RIFT_TICKS) && r.level() == p.level().dimension();
        return open ? r.at() : null;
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

    /**
     * The rift's pull, each of its owner's ticks: every monster within {@link #RIFT_RADIUS} of its spot, never a boss, drawn
     * toward it ({@link #pullOn}), and only from the open rift nearest it ({@link #nearest}: several players' rifts never
     * add up). Made safe as a pull must be (LANE-GUIDE §8): a monster on the ground has its whole velocity across, its drift
     * with this tick's pull, kept on its ground ({@link SafePush#keptOnGround}, judged where that drift comes to rest), so a
     * rift past an edge, over a hole or lava draws it to the edge and no farther. One in the air or swimming is left alone,
     * but for one that never falls (a vex, a phantom, a ghast), which no ground holds up.
     */
    private static void pull(ServerPlayer p, Vec3 at) {
        for (LivingEntity e : AbilityTargets.monstersNear(p, at, RIFT_RADIUS)) {
            if (AbilityTargets.boss(e) || !e.onGround() && SafePush.falls(e) || !nearest(p, at, e)) continue;
            Vec3 to = new Vec3(at.x - e.getX(), 0, at.z - e.getZ());
            if (to.lengthSqr() < RIFT_DEAD_ZONE * RIFT_DEAD_ZONE) continue;
            Vec3 dir = to.normalize();
            double s = pullOn(e, dir);
            if (s <= 0) continue;
            Vec3 u = e.getDeltaMovement(), v = new Vec3(u.x + dir.x * s, 0, u.z + dir.z * s);
            if (e.onGround()) v = SafePush.keptOnGround(e, v);
            e.setDeltaMovement(v.x, u.y, v.z);
            e.hasImpulse = true;
            e.hurtMarked = true;
        }
    }

    /**
     * This tick's pull on {@code e} along {@code dir} (across): {@link #RIFT_PULL} on land, and wherever else it is (ice,
     * water, lava, the air) the push that settles where that settles on land (LANE-GUIDE trap 10: a pull a tick settles at
     * {@code p f / (1 - f)} with the victim's friction f, so the same push would fling it across ice); never past
     * {@link #RIFT_MAX_SPEED} toward the rift with the speed {@code e} already has (none at all once it is that fast).
     */
    private static double pullOn(LivingEntity e, Vec3 dir) {
        double f = Mth.clamp(SafePush.pullFriction(e), SafePush.MIN_PULL_FRICTION, SafePush.MAX_PULL_FRICTION);
        double settled = RIFT_PULL * SafePush.LAND_FRICTION / (1 - SafePush.LAND_FRICTION);
        return Math.min(settled * (1 - f) / f, RIFT_MAX_SPEED - e.getDeltaMovement().dot(dir));
    }

    /**
     * Whether {@code p}'s rift at {@code at} is the open rift nearest {@code e} in its level among those whose owner may
     * pull it ({@link AbilityTargets#monster}: a monster on one owner's team is still another owner's to pull), so a
     * monster within reach of several takes one pull a tick, from the nearest (a tie goes to the owner whose id sorts
     * first).
     */
    private static boolean nearest(ServerPlayer p, Vec3 at, LivingEntity e) {
        double d = e.getBoundingBox().distanceToSqr(at);
        for (UUID id : RIFTS.keySet()) {
            if (id.equals(p.getUUID())) continue;
            ServerPlayer o = p.server.getPlayerList().getPlayer(id);
            Vec3 other = o == null || o.level() != p.level() || !AbilityTargets.monster(o, e) ? null : riftAt(o);
            if (other == null) continue;
            double d2 = e.getBoundingBox().distanceToSqr(other);
            if (d2 < d || d2 == d && id.compareTo(p.getUUID()) < 0) return false;
        }
        return true;
    }

    /** Taking the set off closes the wearer's rift: only a wearer's ticks pull, so it would only stand in another rift's way. */
    @Override
    public void onUnequip(ServerPlayer p) {
        RIFTS.remove(p.getUUID());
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
        // Set stage IV of a worn Void set: the dash leaves a rift where it started (never an Ascendant wearer's), one every
        // RIFT_GAP ticks at most.
        if (stage >= 4 && ArmorSets.fullSet(p) == SetId.VOID && RIFT_OPENED.ready(p, now, RIFT_GAP)) {
            RIFTS.put(p.getUUID(), new Rift(p.level().dimension(), p.position()));
            RIFT_OPENED.stamp(p, now);
            // Its look, readable by day: a dark swirl of void over the rift's whole reach (a whirlpool lying low on dry
            // ground, its arms turning into a dark eye), a bright magenta rim at its edge (the set's crack colour) and a
            // dark core of void over the eye. The rim, at the height the whirlpool's outer water stands at (or the swirl
            // hides it): a ring of short beams of magenta light round the edge (a beam keeps its colour by day, where a
            // ring of light turns pale), each a little past its neighbours' soft ends, over a dark ring of void. The beams end
            // 5 blocks off the player, so by a world border the rim keeps only those with both ends inside it: one past it
            // would be refused (BossFx.prepare: thrown in development, a warning in production).
            Vec3 at = p.position();
            WorldBorder border = p.level().getWorldBorder();
            PlayerFx.send(p, Fx2.whirlpool(at, RIFT_RADIUS, RIFT_TICKS).material(Fx2.Material.VOID).color(VOID_COLOR).with(Fx2.SHALLOW));
            PlayerFx.send(p, Fx2.pool(at.add(0, Fx2Shapes.SHALLOW_RIM, 0), RIFT_RADIUS + 0.35, RIFT_TICKS).inner(RIFT_RADIUS - 0.35)
                    .material(Fx2.Material.VOID).color(CRACK_COLOR).with(Fx2.RING));
            double step = 2 * Math.PI / RIM_BEAMS, over = step * 0.15;
            for (int k = 0; k < RIM_BEAMS; k++) {
                double a0 = k * step - over, a1 = (k + 1) * step + over;
                Vec3 from = at.add(Math.cos(a0) * RIFT_RADIUS, Fx2Shapes.SHALLOW_RIM, Math.sin(a0) * RIFT_RADIUS);
                Vec3 to = at.add(Math.cos(a1) * RIFT_RADIUS, Fx2Shapes.SHALLOW_RIM, Math.sin(a1) * RIFT_RADIUS);
                if (border.isWithinBounds(from.x, from.z) && border.isWithinBounds(to.x, to.z)) {
                    PlayerFx.send(p, Fx2.beam(from, to, 0.28, RIFT_TICKS).color(CRACK_COLOR));
                }
            }
            PlayerFx.send(p, Fx2.dome(at, 0.9, RIFT_TICKS).height(1.6).material(Fx2.Material.VOID).color(VOID_COLOR));
        }
        Vec3 look = p.getLookAngle();
        p.setDeltaMovement(look.x * 2.4, Math.max(0.2, look.y * 1.4), look.z * 2.4);
        p.hurtMarked = true;
        p.resetFallDistance();
        p.serverLevel().sendParticles(ParticleTypes.REVERSE_PORTAL, p.getX(), p.getY() + 1, p.getZ(), 40, 0.4, 0.8, 0.4, 0.2);
        p.serverLevel().playSound(null, p.blockPosition(), SoundEvents.ENDER_DRAGON_FLAP, SoundSource.PLAYERS, 0.8f, 1.6f);
        if (stage >= 3) {
            // Set stage III: the dash tears through the monsters it passes.
            Set<UUID> hit = new HashSet<>();
            for (int t = 1; t <= 8; t++) {
                Scheduler.later(p.serverLevel(), t, () -> {
                    if (!p.isAlive()) return;
                    for (var e : p.level().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(1.2),
                            e -> e != p && e instanceof Enemy && hit.add(e.getUUID()))) {
                        e.hurt(p.damageSources().playerAttack(p), 5);
                        p.serverLevel().sendParticles(ParticleTypes.REVERSE_PORTAL, e.getX(), e.getY() + 1, e.getZ(),
                                20, 0.3, 0.5, 0.3, 0.2);
                    }
                });
            }
        }
    }

    /**
     * Invulnerable for a moment after the dash, and for 3 s after a Void Shroud: to everything but what bypasses
     * invulnerability (falling out of the world, {@code /kill}), a creative player's hits and the fixed costs, which come
     * through as the stage ward lets them pass (damage that bypasses effects: the Zenith fall rescue's fifth, the Void
     * realm's, starvation), so a dash timed before a fall rescue does not make it free. Never from a stamp of a later
     * clock (another world's).
     */
    @Override
    public boolean invulnerableTo(ServerPlayer p, DamageSource source) {
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) || source.isCreativePlayer()) return false;
        long now = p.level().getGameTime();
        if (lastDash.within(p, now, DASH_INVULNERABLE)) return !source.is(DamageTypeTags.BYPASSES_EFFECTS);
        return SHROUDED.within(p, now, SHROUD_TICKS) && !source.is(DamageTypeTags.BYPASSES_EFFECTS);
    }

    /**
     * Void Shroud: at set stage V of a worn Void set, a death (not by damage that bypasses invulnerability, and only once a
     * held totem has had its turn: vanilla checks it before the death) becomes {@link #SHROUD_HEALTH} of max health and
     * {@link #SHROUD_TICKS} of intangibility ({@link #invulnerableTo}), once every {@link #SHROUD_COOLDOWN} ticks, the time
     * kept in the player's persisted data ({@link #SHROUD_KEY}, read by {@link #sinceShroud}). HIGH: before the Trial's own
     * listener (LOWEST, which skips a cancelled death), so a player in a run stays in it with everything. Like any hook on
     * the death it comes after the death's sound (vanilla's hurt plays it) and its game event (sent before NeoForge's death
     * event): a Shroud sounds like a death, then the Enderman's call follows.
     */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void shroud(LivingDeathEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || e.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return;
        if (ArmorSets.fullSet(p) != SetId.VOID || ArmorStages.setStage(p) < 5) return;
        long now = p.level().getGameTime();
        if (sinceShroud(p, now) < SHROUD_COOLDOWN) return;
        // The persisted part of the player's data, which NeoForge copies to the respawned player (ServerPlayer.restoreFrom).
        CompoundTag data = p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        data.putLong(SHROUD_KEY, now);
        p.getPersistentData().put(Player.PERSISTED_NBT_TAG, data);
        e.setCanceled(true);
        p.setHealth(p.getMaxHealth() * SHROUD_HEALTH);
        SHROUDED.stamp(p, now);
        PlayerFx.send(p, Fx2.dome(p.position().add(0, 0.1, 0), 1.6, SHROUD_TICKS).material(Fx2.Material.VOID).color(VOID_COLOR));
        p.serverLevel().playSound(null, p.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1f, 0.4f);
    }

    /**
     * Ticks since the player's last Void Shroud (its persisted {@link #SHROUD_KEY}), {@link Long#MAX_VALUE} with none. A
     * time later than {@code now} (player data saved after its world's time, or carried over from a world whose clock was
     * further on) counts as none and is dropped: kept, it would lock the Shroud for up to 5 minutes once the clock passed it.
     */
    private static long sinceShroud(ServerPlayer p, long now) {
        CompoundTag data = p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        if (!data.contains(SHROUD_KEY)) return Long.MAX_VALUE;
        long since = now - data.getLong(SHROUD_KEY);
        if (since >= 0) return since;
        data.remove(SHROUD_KEY);
        return Long.MAX_VALUE;
    }

    /** A player's Shroud time of a later clock is dropped as it logs in ({@link #sinceShroud}), before that clock comes. */
    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) sinceShroud(p, p.level().getGameTime());
    }

    /** The Void 2-piece (spec §2.1): immune to Darkness (removed each tick, as the full set does). */
    public static class TwoPiece implements ArmorAbility {
        @Override
        public void tick(ServerPlayer p) {
            if (p.hasEffect(MobEffects.DARKNESS)) p.removeEffect(MobEffects.DARKNESS);
        }
    }
}

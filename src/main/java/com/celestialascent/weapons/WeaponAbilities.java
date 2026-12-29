package com.celestialascent.weapons;

import com.celestialascent.CelestialAscent;
import com.celestialascent.armor.ArmorStages;
import com.celestialascent.armor.PlayerStamps;
import com.celestialascent.armor.SetId;
import com.celestialascent.core.Fx;
import com.celestialascent.core.Scheduler;
import com.celestialascent.core.Travel;
import com.celestialascent.evolution.Resonance;
import com.celestialascent.evolution.build.SideHits;
import com.celestialascent.evolution.perk.CrossbowPerks;
import com.celestialascent.stars.Stars;
import com.celestialascent.titans.Element;
import com.celestialascent.weapons.ranged.RangedAbilities;
import com.celestialascent.weapons.ranged.Shot;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.CriticalHitEvent;
import net.neoforged.neoforge.event.level.BlockDropsEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import org.jetbrains.annotations.Nullable;

import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

/**
 * What the weapons do. Sword and battleaxe: titan elements, Ender Strike (Imperial), falling stars on critical
 * hits (Stellar), armor pierce and lifesteal (Void), and all of them at once (Ascendant). Bow and crossbow: the same on
 * the arrow's hit, with their own parts in {@link RangedAbilities}. Multitool: 3x3 mining
 * (Imperial+), ore sense (Stellar+), drops into the inventory (Void+). Values grow with the evolution stage.
 */
@EventBusSubscriber(modid = CelestialAscent.MODID)
public final class WeaponAbilities {
    private WeaponAbilities() {}

    public enum Ability { FROST, TIDE, STORM, MAGMA, ENDER_STRIKE, FALLING_STAR, VOID, AREA_MINING, ORE_SENSE, DIRECT_DROPS }

    // ---- values per stage (I to V; spec §1.3: each row continues its step, cooldowns shrink to a floor) -------------
    private static final int[] FROST_TICKS = {60, 80, 100, 120, 140};
    private static final double[] TIDE_KNOCKBACK = {1, 1.5, 2, 2.5, 3};
    public static final float TIDE_WET_BONUS = 2;
    public static final float STORM_CHANCE = 0.2f;
    private static final int[] STORM_TARGETS = {2, 3, 4, 5, 6};
    private static final float[] STORM_SHARE = {0.3f, 0.4f, 0.5f, 0.6f, 0.7f};
    private static final int[] MAGMA_SECONDS = {4, 6, 8, 10, 12};
    private static final int[] ENDER_RANGE = {6, 8, 10, 12, 14};
    private static final int[] ENDER_COOLDOWN = {160, 140, 120, 100, 85};
    /** The Ender Strike's cooldown never goes below this (ticks). */
    public static final int ENDER_COOLDOWN_FLOOR = 60;
    private static final float[] STAR_DAMAGE = {4, 6, 8, 10, 12};
    public static final int STAR_COOLDOWN = 60;
    public static final double STAR_RADIUS = 2;
    private static final float[] VOID_PIERCE = {0.2f, 0.3f, 0.4f, 0.45f, 0.5f};
    /** The share of a hit that ignores armour never goes above this. */
    public static final float VOID_PIERCE_CAP = 0.5f;
    private static final float[] VOID_HEAL = {0.05f, 0.08f, 0.12f, 0.14f, 0.16f};
    private static final int[] ORE_RADIUS = {5, 7, 9, 10, 11};
    public static final int ORE_GLOW_TICKS = 100;

    private static int i(int stage) {
        return Mth.clamp(stage, 1, com.celestialascent.evolution.Stages.MAX_STAGE) - 1;
    }

    public static int frostTicks(int stage) { return FROST_TICKS[i(stage)]; }
    public static double tideKnockback(int stage) { return TIDE_KNOCKBACK[i(stage)]; }
    public static int stormTargets(int stage) { return STORM_TARGETS[i(stage)]; }
    public static float stormShare(int stage) { return STORM_SHARE[i(stage)]; }
    public static int magmaSeconds(int stage) { return MAGMA_SECONDS[i(stage)]; }
    public static int enderRange(int stage) { return ENDER_RANGE[i(stage)]; }
    public static int enderCooldown(int stage) { return Math.max(ENDER_COOLDOWN_FLOOR, ENDER_COOLDOWN[i(stage)]); }
    public static float starDamage(int stage) { return STAR_DAMAGE[i(stage)]; }
    public static float voidPierce(int stage) { return Math.min(VOID_PIERCE_CAP, VOID_PIERCE[i(stage)]); }
    public static float voidHeal(int stage) { return VOID_HEAL[i(stage)]; }
    public static int oreRadius(int stage) { return ORE_RADIUS[i(stage)]; }

    /** Showcase only: every storm hit arcs. */
    public static boolean alwaysArc;

    /** Abilities of a weapon or tool (empty for anything else). */
    public static Set<Ability> abilities(ItemStack s) {
        CelestialWeapon w = CelestialWeapon.of(s);
        Set<Ability> out = EnumSet.noneOf(Ability.class);
        if (w == null) return out;
        SetId set = w.set();
        if (w.kind() == WeaponKind.MULTITOOL) {
            if (set.ordinal() >= SetId.IMPERIAL.ordinal()) out.add(Ability.AREA_MINING);
            if (set.ordinal() >= SetId.STELLAR.ordinal()) out.add(Ability.ORE_SENSE);
            if (set.ordinal() >= SetId.VOID.ordinal()) out.add(Ability.DIRECT_DROPS);
            return out;
        }
        switch (set) {
            case TITAN -> {
                Element el = CelestialWeapon.element(s);
                if (el != null) out.add(switch (el) {
                    case FROST -> Ability.FROST;
                    case TIDE -> Ability.TIDE;
                    case STORM -> Ability.STORM;
                    case MAGMA -> Ability.MAGMA;
                });
            }
            case IMPERIAL -> out.add(Ability.ENDER_STRIKE);
            case STELLAR -> out.add(Ability.FALLING_STAR);
            case VOID -> out.add(Ability.VOID);
            case ASCENDANT -> out.addAll(List.of(Ability.FROST, Ability.MAGMA, Ability.ENDER_STRIKE, Ability.FALLING_STAR, Ability.VOID));
        }
        return out;
    }

    public static boolean has(ItemStack s, Ability a) {
        return abilities(s).contains(a);
    }

    public static int stage(ItemStack s) {
        return Math.max(1, ArmorStages.stage(s));
    }

    // ------------------------------------------------------------------ hits

    /** Tide: +2 damage on wet targets. Void: part of the hit ignores armor. */
    @SubscribeEvent
    public static void incoming(LivingIncomingDamageEvent e) {
        ItemStack weapon = BossCounters.weapon(e.getSource());
        if (weapon.isEmpty() || CelestialWeapon.of(weapon) == null) return;
        Set<Ability> abilities = abilities(weapon);
        int st = stage(weapon);
        if (abilities.contains(Ability.TIDE) && e.getEntity().isInWaterOrRain()) e.setAmount(e.getAmount() + TIDE_WET_BONUS);
        if (abilities.contains(Ability.VOID)) {
            float keep = 1 - voidPierce(st);
            // Neo: scale the armor reduction, which is the same as that share of the hit ignoring armor.
            e.addReductionModifier(DamageContainer.Reduction.ARMOR, (container, reduction) -> reduction * keep);
        }
    }

    /** Frost slows, Magma burns, Storm arcs, Void heals the attacker; an arrow's own parts are {@link RangedAbilities#hit}. */
    @SubscribeEvent
    public static void damaged(LivingDamageEvent.Post e) {
        ItemStack weapon = BossCounters.weapon(e.getSource());
        if (weapon.isEmpty() || CelestialWeapon.of(weapon) == null || !(e.getSource().getEntity() instanceof ServerPlayer p)) return;
        LivingEntity target = e.getEntity();
        Set<Ability> abilities = abilities(weapon);
        int st = stage(weapon);
        if (abilities.contains(Ability.FROST)) target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, frostTicks(st), 1), p);
        if (abilities.contains(Ability.MAGMA)) target.igniteForSeconds(magmaSeconds(st));
        AbstractArrow arrow = Shot.arrow(e.getSource());
        // an arrow that came down on its own shooter gives them nothing; one whose shooter has left this world has no one here to act for
        if (p == target || p.level() != target.level()) return;
        if (abilities.contains(Ability.STORM) && (alwaysArc || p.getRandom().nextFloat() < STORM_CHANCE)) {
            Resonance.byArrow(arrow, () -> arc(p, target, e.getOriginalDamage() * stormShare(st), stormTargets(st)));
        }
        if (arrow != null) {
            RangedAbilities.hit(p, target, arrow, e);
            return;
        }
        if (abilities.contains(Ability.VOID) && e.getNewDamage() > 0) p.heal(e.getNewDamage() * voidHeal(st));
    }

    /** Chain lightning from the target to the nearest other enemies around it. */
    static void arc(ServerPlayer p, LivingEntity from, float damage, int count) {
        ServerLevel level = p.serverLevel();
        List<LivingEntity> near = level.getEntitiesOfClass(LivingEntity.class, from.getBoundingBox().inflate(6),
                        e -> e != from && e != p && e.isAlive() && e instanceof Enemy && !p.isAlliedTo(e)).stream()
                .sorted(Comparator.comparingDouble(e -> e.distanceToSqr(from))).limit(count).toList();
        if (near.isEmpty()) return;
        DamageSource src = new DamageSource(level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(DamageTypes.LIGHTNING_BOLT), p);
        Vec3 a = from.position().add(0, from.getBbHeight() * 0.6, 0);
        for (LivingEntity e : near) {
            Vec3 b = e.position().add(0, e.getBbHeight() * 0.6, 0);
            Fx.bolt(level, a, b, Element.STORM.color, 6);
            e.hurt(src, damage);
            a = b;
        }
        level.playSound(null, from.blockPosition(), SoundEvents.LIGHTNING_BOLT_IMPACT, SoundSource.PLAYERS, 0.7f, 1.7f);
    }

    // ------------------------------------------------------------------ falling stars

    /** Each player's last falling star from a weapon (its cooldown; another world's stamp counts as none, logout clears it). */
    private static final PlayerStamps LAST_STAR = new PlayerStamps();

    /** Stellar weapons at night (or in the Fallen Stars), Ascendant ones any time: a critical hit calls a falling star. */
    @SubscribeEvent
    public static void crit(CriticalHitEvent e) {
        if (!e.isCriticalHit() || !(e.getEntity() instanceof ServerPlayer p) || !(e.getTarget() instanceof LivingEntity target)) return;
        ItemStack weapon = p.getMainHandItem();
        CelestialWeapon w = CelestialWeapon.of(weapon);
        if (w != null && !w.kind().ranged()) star(p, target, weapon, null); // a bow's stars are its arrows'
    }

    /**
     * The falling star of {@code weapon}, a sword's crit or a full shot's hit on {@code target}, onto where that stands: if it
     * has one, the night is there (never asked of an Ascendant one) and the player's last star, from whichever weapon, is
     * {@link #STAR_COOLDOWN} ticks ago. {@code arrow}: the shot that calls it, or null.
     */
    public static void star(ServerPlayer p, LivingEntity target, ItemStack weapon, @Nullable AbstractArrow arrow) {
        if (!has(weapon, Ability.FALLING_STAR)) return;
        if (CelestialWeapon.of(weapon).set() != SetId.ASCENDANT && !starrySky(p.level())) return;
        long now = p.level().getGameTime();
        if (!LAST_STAR.ready(p, now, STAR_COOLDOWN)) return;
        LAST_STAR.stamp(p, now);
        starfall(p, target.position(), starDamage(stage(weapon)), arrow, arrow == null ? null : target);
    }

    public static boolean starrySky(Level level) {
        return Travel.starryNight(level.dimension()) || Stars.nightSky(level);
    }

    /** A star crystal falls onto {@code at} and hurts everything but players within 2 blocks when it lands. */
    public static void starfall(ServerPlayer p, Vec3 at, float damage) {
        starfall(p, at, damage, null, null);
    }

    /**
     * {@link #starfall(ServerPlayer, Vec3, float)}, called by {@code arrow} with its hit on {@code hit} (or both null): what it
     * kills is the arrow's kill, and it does not push whom that hit has nailed (CrossbowPerks.ownStar).
     */
    private static void starfall(ServerPlayer p, Vec3 at, float damage, @Nullable AbstractArrow arrow, @Nullable LivingEntity hit) {
        ServerLevel level = p.serverLevel();
        long called = level.getGameTime();
        Fx.fall(level, at, Stars.STAR_CRYSTAL.get().defaultBlockState(), 1.0f, 12f, 10);
        Scheduler.later(level, 10, () -> Resonance.byArrow(arrow, () -> {
            AABB box = new AABB(at, at).inflate(STAR_RADIUS + 1);
            for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, box, e -> e.isAlive() && !(e instanceof Player) && !p.isAlliedTo(e) && !com.celestialascent.armor.AbilityTargets.ally(e))) {
                if (e.position().distanceTo(at) > STAR_RADIUS + e.getBbWidth() / 2) continue;
                Runnable strike = () -> e.hurt(SideHits.star(p), damage);
                if (e == hit) CrossbowPerks.ownStar(e, called, strike);
                else strike.run();
            }
            level.playSound(null, BlockPos.containing(at), SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.PLAYERS, 1.2f, 0.9f);
            level.playSound(null, BlockPos.containing(at), SoundEvents.FIREWORK_ROCKET_BLAST, SoundSource.PLAYERS, 0.8f, 0.7f);
        }));
    }

    // ------------------------------------------------------------------ right-click

    /** Right-click: Ender Strike on swords and battleaxes, the 3x3 switch on multitools. Null = not handled. */
    static InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        CelestialWeapon w = CelestialWeapon.of(stack);
        if (w == null) return null;
        if (w.kind() == WeaponKind.MULTITOOL) {
            if (!player.isSecondaryUseActive() || !has(stack, Ability.AREA_MINING)) return null;
            if (!level.isClientSide) {
                boolean on = !stack.getOrDefault(Weapons.AREA_MINING.get(), false);
                stack.set(Weapons.AREA_MINING.get(), on);
                player.displayClientMessage(Component.translatable("message.celestialascent.area_mining." + (on ? "on" : "off"))
                        .withStyle(on ? ChatFormatting.AQUA : ChatFormatting.GRAY), true);
                level.playSound(null, player.blockPosition(), SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.PLAYERS, 0.5f, on ? 1.4f : 0.9f);
            }
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
        }
        if (hand != InteractionHand.MAIN_HAND || !has(stack, Ability.ENDER_STRIKE)) return null;
        int st = stage(stack);
        LivingEntity target = lookTarget(player, enderRange(st));
        if (target == null) return null;
        if (player instanceof ServerPlayer sp) {
            if (!enderStrike(sp, target)) return InteractionResultHolder.fail(stack);
            player.getCooldowns().addCooldown(stack.getItem(), enderCooldown(st));
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    /** The living thing the player looks at within range (blocks stop the look). */
    public static LivingEntity lookTarget(Player player, double range) {
        return lookTarget(player, range, e -> true);
    }

    /** {@link #lookTarget(Player, double)}, past everything {@code also} refuses. */
    public static LivingEntity lookTarget(Player player, double range, Predicate<Entity> also) {
        Level level = player.level();
        Vec3 eye = player.getEyePosition(), look = player.getViewVector(1f);
        Vec3 end = eye.add(look.scale(range));
        BlockHitResult block = level.clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        if (block.getType() != HitResult.Type.MISS) end = block.getLocation();
        AABB box = player.getBoundingBox().expandTowards(look.scale(range)).inflate(1.0);
        EntityHitResult hit = ProjectileUtil.getEntityHitResult(level, player, eye, end, box,
                e -> e instanceof LivingEntity le && le.isAlive() && !e.isSpectator() && e.isPickable() && !(e instanceof ArmorStand) && !player.isAlliedTo(e) && !com.celestialascent.armor.AbilityTargets.ally(e)
                        && also.test(e));
        return hit != null && hit.getEntity() instanceof LivingEntity le ? le : null;
    }

    /** Dash to the near side of the target, face it and strike it with the held weapon. False if there is no room. */
    public static boolean enderStrike(ServerPlayer p, LivingEntity target) {
        ServerLevel level = p.serverLevel();
        Vec3 dir = new Vec3(p.getX() - target.getX(), 0, p.getZ() - target.getZ());
        dir = dir.lengthSqr() < 1e-4 ? Vec3.directionFromRotation(0, p.getYRot()).scale(-1) : dir.normalize();
        double gap = target.getBbWidth() / 2 + p.getBbWidth() / 2 + 0.4;
        Vec3 dest = null;
        for (double up : new double[]{0, 1, -1}) {
            Vec3 at = target.position().add(dir.scale(gap)).add(0, up, 0);
            if (level.noCollision(p, p.getDimensions(p.getPose()).makeBoundingBox(at))) {
                dest = at;
                break;
            }
        }
        if (dest == null) return false;
        Vec3 from = p.position();
        Vec3 face = target.position().add(0, target.getBbHeight() * 0.5, 0).subtract(dest.add(0, p.getEyeHeight(), 0));
        float yaw = (float) (Mth.atan2(face.z, face.x) * Mth.RAD_TO_DEG) - 90f;
        float pitch = (float) -(Mth.atan2(face.y, Math.sqrt(face.x * face.x + face.z * face.z)) * Mth.RAD_TO_DEG);
        level.playSound(null, BlockPos.containing(from), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.8f, 1.3f);
        p.teleportTo(level, dest.x, dest.y, dest.z, yaw, pitch);
        p.setYHeadRot(yaw);
        p.resetFallDistance();
        p.attack(target);
        p.swing(InteractionHand.MAIN_HAND, true);
        level.playSound(null, BlockPos.containing(dest), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1f, 0.7f);
        return true;
    }

    // ------------------------------------------------------------------ multitool

    /** An ore's glow: the tick it ends, and its copy's entity id (not the entity: its level may be unloaded before that). */
    private record Glow(long end, int copy) {}

    /** The ores that glow right now (one glow per ore). */
    private static final Map<GlobalPos, Glow> GLOWING = new HashMap<>();

    /**
     * A block a multitool broke: ore resonance for every ore (one of an area's, a vein's or a tree's too); then, for the
     * block the player mined itself (not one of a multi-block break's, MultiBreak.nested), the blocks it mines besides: a
     * perk's (evolution.perk.MultitoolPerks.moreBlocks: a vein, a tree it fells, Tunneler's wider area; never for a machine's
     * FakePlayer, which has no build), else the 3x3 when it is switched on; last the ore sense, so that no ore it mined
     * itself glows on in the hole. A wrong tool mines nothing besides, and its ore sense works. An ore that glows from an
     * earlier break loses its glow as it goes, whatever tool the player mines it with ({@link #unlight}).
     * Which blocks those are is decided once, here, from the world as it is before the first of them goes, and this is the
     * only listener that mines any. A second one would judge a world the first has mined already (a build whose only plank
     * the 3x3 took looks like a tree), and which of two runs first differs between a jar and the dev folder.
     * LOW and never for a refused break: every refusal at NORMAL (TrialEvents: the arena, a boss's fixed edit) comes
     * first, so a refused centre mines and resonates nothing.
     */
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void broke(BlockEvent.BreakEvent e) {
        if (e.isCanceled() || !(e.getPlayer() instanceof ServerPlayer p) || !(e.getLevel() instanceof ServerLevel level)) return;
        unlight(level, e.getPos());
        ItemStack tool = p.getMainHandItem();
        CelestialWeapon w = CelestialWeapon.of(tool);
        if (w == null || w.kind() != WeaponKind.MULTITOOL) return;
        BlockState state = e.getState();
        boolean ore = state.is(Tags.Blocks.ORES);
        if (ore) ArmorStages.resonateHeld(p, tool, ArmorStages.ORE_RESONANCE);
        if (MultiBreak.nested(p)) return;
        int sense = ore && has(tool, Ability.ORE_SENSE) ? oreRadius(stage(tool)) : 0; // read before the mining, which may use the tool up
        if (tool.isCorrectToolForDrops(state)) {
            List<BlockPos> more = com.celestialascent.evolution.build.Build.player(p) == null ? null // a FakePlayer has no build, no perk takes its break
                    : com.celestialascent.evolution.perk.MultitoolPerks.moreBlocks(p, level, e.getPos(), tool, state);
            if (more == null && areaOn(tool)) more = MultiBreak.area(p, level, e.getPos(), state, 1);
            if (more != null) MultiBreak.breakAll(p, more);
        }
        if (sense > 0) senseOres(level, e.getPos(), sense);
    }

    /** Whether a multitool's 3x3 is there and switched on (Imperial and later; sneak + right click in the air). */
    public static boolean areaOn(ItemStack tool) {
        return has(tool, Ability.AREA_MINING) && tool.getOrDefault(Weapons.AREA_MINING.get(), false);
    }

    /** Every ore within the radius glows through walls for 5 seconds (block display copies with an outline). */
    static void senseOres(ServerLevel level, BlockPos center, int radius) {
        long now = level.getGameTime();
        GLOWING.values().removeIf(glow -> glow.end() <= now);
        int shown = 0;
        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-radius, -radius, -radius), center.offset(radius, radius, radius))) {
            if (pos.equals(center) || pos.distSqr(center) > (double) radius * radius) continue;
            BlockState s = level.getBlockState(pos);
            if (!s.is(Tags.Blocks.ORES)) continue;
            GlobalPos at = GlobalPos.of(level.dimension(), pos.immutable());
            if (GLOWING.containsKey(at)) continue;
            GLOWING.put(at, new Glow(now + ORE_GLOW_TICKS, Fx.glowBlock(level, at.pos(), s, oreColor(s), ORE_GLOW_TICKS).getId()));
            if (++shown >= 128) break;
        }
    }

    /** The glow of an ore that goes ends with it: its copy would hang in the hole for the rest of its 5 seconds. */
    private static void unlight(ServerLevel level, BlockPos pos) {
        Glow glow = GLOWING.isEmpty() ? null : GLOWING.remove(GlobalPos.of(level.dimension(), pos));
        Entity copy = glow == null ? null : level.getEntity(glow.copy());
        if (copy != null) copy.discard();
    }

    /**
     * The glows end with their world: in single player the next one runs in the same game and may have an earlier clock, on
     * which an ore at the same position would count as lit until that clock has passed the old glow's end.
     */
    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent e) {
        GLOWING.clear();
    }

    /** Outline colour of an ore: the colour of what it drops. */
    public static int oreColor(BlockState s) {
        if (s.is(Tags.Blocks.ORES_DIAMOND)) return 0x5CF2E8;
        if (s.is(Tags.Blocks.ORES_EMERALD)) return 0x3CE070;
        if (s.is(Tags.Blocks.ORES_GOLD)) return 0xFFD23C;
        if (s.is(Tags.Blocks.ORES_IRON)) return 0xE8B898;
        if (s.is(Tags.Blocks.ORES_COPPER)) return 0xE8783C;
        if (s.is(Tags.Blocks.ORES_REDSTONE)) return 0xFF3030;
        if (s.is(Tags.Blocks.ORES_LAPIS)) return 0x3C64FF;
        if (s.is(Tags.Blocks.ORES_COAL)) return 0x707070;
        if (s.is(Tags.Blocks.ORES_QUARTZ)) return 0xF4ECE0;
        if (s.is(Tags.Blocks.ORES_NETHERITE_SCRAP)) return 0xB07AE0;
        if (s.is(Stars.STARDUST_ORE.get())) return 0x9CC8FF;
        if (s.is(com.celestialascent.abyss.Abyss.VOID_ESSENCE_ORE.get())) return 0xE040FF;
        return 0xFFFFFF;
    }

    /** Void and Ascendant multitools: drops go into the inventory; what does not fit drops as usual. */
    @SubscribeEvent
    public static void drops(BlockDropsEvent e) {
        if (!(e.getBreaker() instanceof ServerPlayer p) || !has(e.getTool(), Ability.DIRECT_DROPS)) return;
        intoInventory(p, e);
    }

    /**
     * A broken block's drops into {@code p}'s inventory (the direct drops, and the Magnet perk's): what does not fit stays in
     * the event and drops as usual; a soft pickup sound when anything went in.
     */
    public static void intoInventory(ServerPlayer p, BlockDropsEvent e) {
        boolean any = false;
        for (var it = e.getDrops().iterator(); it.hasNext(); ) {
            ItemStack s = it.next().getItem();
            int before = s.getCount();
            p.getInventory().add(s);
            if (s.getCount() != before) any = true;
            if (s.isEmpty()) it.remove();
        }
        if (any) p.level().playSound(null, p.blockPosition(), SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.2f, 1.4f + p.getRandom().nextFloat() * 0.4f);
    }

    /** True if the entity is a valid Ender Strike target for the player (tests). */
    public static boolean strikeable(Player p, Entity e) {
        return e instanceof LivingEntity le && le.isAlive() && !(e instanceof ArmorStand) && !p.isAlliedTo(e) && !com.celestialascent.armor.AbilityTargets.ally(e);
    }
}

package com.celestialascent.titans;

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
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.core.Holder;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.NeoForgeMod;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Elemental abilities of a full Titan set. Each element counts how many pieces carry it:
 * one piece = level I, two or more = level II. At set stage IV a sprinting jump's landing strikes with the worn elements
 * (Titan Stride); at V the G key strikes with all of them at once (Primal Force).
 */
@EventBusSubscriber(modid = CelestialAscent.MODID)
public class TitanAbilities implements ArmorAbility {
    static final ResourceLocation SPEED = ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "titan_storm_speed");
    static final ResourceLocation SWIM = ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "titan_tide_swim");
    /** Titan Stride (set stage IV): its reach, damage and the least gap between two strides (ticks). */
    public static final double STRIDE_RADIUS = 3;
    public static final float STRIDE_DAMAGE = 2;
    public static final int STRIDE_GAP = 20;
    /** Primal Force (set stage V, G): its reach, damage and cooldown (ticks). */
    public static final double PRIMAL_RADIUS = 6;
    public static final float PRIMAL_DAMAGE = 8;
    public static final int PRIMAL_COOLDOWN = 900;
    private static final PlayerStamps LAST_STRIDE = new PlayerStamps(), LAST_PRIMAL = new PlayerStamps();
    /** The shockwave ring of a strike with no element worn (an un-infused set): stone grey. */
    private static final int PLAIN_RING = 0xB8B2A6;

    /** Element levels for the worn set (overridden by Ascendant armor to grant all at II). */
    public Map<Element, Integer> levels(ServerPlayer p) {
        Map<Element, Integer> out = new EnumMap<>(Element.class);
        for (ItemStack s : ArmorSets.pieces(p)) {
            Element e = TitanArmorItem.element(s);
            if (e != null) out.merge(e, 1, Integer::sum);
        }
        out.replaceAll((e, n) -> Math.min(2, n));
        if (ArmorStages.setStage(p) >= 2) out.replaceAll((e, lv) -> Math.min(2, lv + 1)); // set stage II
        return out;
    }

    private static int lvl(Map<Element, Integer> m, Element e) {
        return m.getOrDefault(e, 0);
    }

    private static void keep(ServerPlayer p, Holder<MobEffect> effect, int amp) {
        MobEffectInstance cur = p.getEffect(effect);
        if (cur == null || cur.getDuration() < 220) p.addEffect(new MobEffectInstance(effect, 400, amp, true, false, true));
    }

    /**
     * Sets the transient modifier {@code id} to {@code amount} (0: none). It is written only when it is missing or its value
     * differs: every write marks the attribute dirty, which sends it to the wearer and every tracker.
     */
    private static void modifier(ServerPlayer p, Holder<Attribute> attr, ResourceLocation id, double amount) {
        AttributeInstance inst = p.getAttribute(attr);
        if (inst == null) return;
        if (amount == 0) {
            inst.removeModifier(id);
            return;
        }
        AttributeModifier cur = inst.getModifier(id);
        if (cur != null && cur.amount() == amount && cur.operation() == AttributeModifier.Operation.ADD_MULTIPLIED_BASE) return;
        inst.addOrUpdateTransientModifier(new AttributeModifier(id, amount, AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
    }

    @Override
    public void tick(ServerPlayer p) {
        Map<Element, Integer> L = levels(p);
        if (p.tickCount % 40 == 0 && ArmorStages.setStage(p) >= 3 && ArmorSets.fullSet(p) == SetId.TITAN) {
            p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 60, 0, true, false, true));
        }
        int frost = lvl(L, Element.FROST), tide = lvl(L, Element.TIDE), storm = lvl(L, Element.STORM), magma = lvl(L, Element.MAGMA);

        if (frost > 0) {
            p.setTicksFrozen(0);
            if (p.onGround()) replaceDisk(p, 1 + frost, Blocks.WATER.defaultBlockState(), Blocks.FROSTED_ICE.defaultBlockState(), true);
        }
        if (tide > 0) {
            keep(p, MobEffects.WATER_BREATHING, 0);
            if (tide >= 2 && p.isInWater()) keep(p, MobEffects.DOLPHINS_GRACE, 0);
            if (tide >= 2 && p.isEyeInFluid(FluidTags.WATER)) keep(p, MobEffects.NIGHT_VISION, 0);
        }
        modifier(p, NeoForgeMod.SWIM_SPEED, SWIM, tide * 0.35);
        modifier(p, Attributes.MOVEMENT_SPEED, SPEED, storm * 0.10);
        if (magma > 0) {
            keep(p, MobEffects.FIRE_RESISTANCE, 0);
            p.clearFire();
            if (magma >= 2 && (p.onGround() || p.isInLava())) {
                replaceDisk(p, 2, Blocks.LAVA.defaultBlockState(), Titans.COOLED_MAGMA.get().defaultBlockState(), false);
            }
        }
    }

    /** Replaces source fluid blocks in a disk under the player's feet (frost walker style). */
    private static void replaceDisk(ServerPlayer p, int radius, BlockState from, BlockState to, boolean melts) {
        ServerLevel level = p.serverLevel();
        BlockPos feet = p.blockPosition();
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (BlockPos pos : BlockPos.betweenClosed(feet.offset(-radius, -1, -radius), feet.offset(radius, -1, radius))) {
            if (pos.distToCenterSqr(p.getX(), pos.getY() + 0.5, p.getZ()) > radius * radius) continue;
            m.set(pos.getX(), pos.getY() + 1, pos.getZ());
            BlockState state = level.getBlockState(pos);
            if (state == from && level.getBlockState(m).isAir()) {
                level.setBlockAndUpdate(pos, to);
                level.scheduleTick(pos, to.getBlock(), melts ? Mth.nextInt(p.getRandom(), 60, 120) : Mth.nextInt(p.getRandom(), 80, 140));
            }
        }
    }

    /** Frost (level I or more) makes the wearer immune to freezing, refused before it is taken. */
    @Override
    public boolean invulnerableTo(ServerPlayer p, DamageSource source) {
        return source.is(DamageTypes.FREEZE) && lvl(levels(p), Element.FROST) > 0;
    }

    @Override
    public void onHurt(ServerPlayer p, LivingIncomingDamageEvent e) {
        Map<Element, Integer> L = levels(p);
        DamageSource src = e.getSource();
        if (!(src.getEntity() instanceof LivingEntity attacker) || src.getDirectEntity() != attacker || attacker == p) return;
        int frost = lvl(L, Element.FROST), storm = lvl(L, Element.STORM), magma = lvl(L, Element.MAGMA);
        if (frost >= 1) attacker.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, frost >= 2 ? 3 : 1), p);
        if (frost >= 2) attacker.setTicksFrozen(Math.min(attacker.getTicksFrozen() + 140, 300));
        if (storm >= 2 && p.getRandom().nextFloat() < 0.25f) {
            LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(p.serverLevel());
            if (bolt != null) {
                bolt.moveTo(attacker.position());
                bolt.setVisualOnly(true);
                p.serverLevel().addFreshEntity(bolt);
            }
            attacker.hurt(p.damageSources().lightningBolt(), 6);
        }
        if (magma >= 2 && !attacker.fireImmune()) attacker.igniteForSeconds(5);
    }

    /** Primal Force: G at set stage V of a worn Titan set (never an Ascendant wearer's: the gate is the worn set). */
    @Override
    public void onKey(ServerPlayer p, int key) {
        if (key != 1 || ArmorSets.fullSet(p) != SetId.TITAN || ArmorStages.setStage(p) < 5) return;
        long now = p.level().getGameTime();
        if (!LAST_PRIMAL.ready(p, now, PRIMAL_COOLDOWN)) return;
        LAST_PRIMAL.stamp(p, now);
        strike(p, worn(p), PRIMAL_RADIUS, PRIMAL_DAMAGE, true);
        p.serverLevel().playSound(null, p.blockPosition(), SoundEvents.TRIDENT_THUNDER.value(), SoundSource.PLAYERS, 1.2f, 0.8f);
    }

    /**
     * Titan Stride: a sprinting jump's landing (the fall a real server runs from the move packet) at set stage IV of a worn
     * Titan set, at most once every {@link #STRIDE_GAP} ticks.
     */
    @SubscribeEvent
    public static void onLand(LivingFallEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || !p.isSprinting() || e.getDistance() < 0.5f) return;
        if (ArmorSets.fullSet(p) != SetId.TITAN || ArmorStages.setStage(p) < 4) return;
        long now = p.level().getGameTime();
        if (!LAST_STRIDE.ready(p, now, STRIDE_GAP)) return;
        LAST_STRIDE.stamp(p, now);
        strike(p, worn(p), STRIDE_RADIUS, STRIDE_DAMAGE, false);
    }

    /** The elements of the worn titan pieces. */
    static Set<Element> worn(ServerPlayer p) {
        Set<Element> out = EnumSet.noneOf(Element.class);
        for (ItemStack s : ArmorSets.pieces(p)) {
            Element el = TitanArmorItem.element(s);
            if (el != null) out.add(el);
        }
        return out;
    }

    /**
     * Strikes every monster within {@code radius} of the player once: {@code damage} as the player's magic (a storm
     * piece adds 1, at Primal Force 3, to the same magic hit: no lightning damage); then, only if the hit landed, each
     * worn element's touch: frost Slowness II (3 s, at Primal Force 4 s), tide a horizontal push away (0.6, 1.2), magma
     * fire (3 s, 5 s). Bosses take the damage through their own hurt (under their 8 % cap) and are never pushed; a
     * stride, which may come every second, gives them no touch at all, so it never keeps one slowed or burning.
     */
    static void strike(ServerPlayer p, Set<Element> elements, double radius, float damage, boolean primal) {
        Vec3 c = p.position();
        List<LivingEntity> hit = AbilityTargets.monstersNear(p, c, radius);
        float total = damage + (elements.contains(Element.STORM) ? (primal ? 3 : 1) : 0);
        for (LivingEntity e : hit) {
            if (!e.hurt(p.damageSources().indirectMagic(p, p), total)) continue; // refused (a scene, invulnerability): no touch
            boolean boss = AbilityTargets.boss(e);
            if (boss && !primal) continue;
            if (elements.contains(Element.FROST)) e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, primal ? 80 : 60, 1), p);
            if (elements.contains(Element.MAGMA) && !e.fireImmune()) e.igniteForSeconds(primal ? 5 : 3);
            if (elements.contains(Element.TIDE) && !boss) {
                Vec3 away = new Vec3(e.getX() - c.x, 0, e.getZ() - c.z);
                away = away.lengthSqr() < 1e-6 ? new Vec3(1, 0, 0) : away.normalize();
                double s = primal ? 1.2 : 0.6;
                // On top of the hit's own knockback (which lifts): the two made safe together (never into the void or lava);
                // one that flies takes them whole, as no landing holds for it (ruling B.20).
                Vec3 pushed = e.getDeltaMovement().add(away.x * s, 0, away.z * s);
                e.setDeltaMovement(SafePush.flies(e) ? pushed : SafePush.of(e, pushed));
                e.hasImpulse = true;
                e.hurtMarked = true;
            }
        }
        strikeFx(p, elements, radius, primal, hit);
    }

    /**
     * The strike's look: per element a ring on the ground (ice, water, lava; light for storm) and, at Primal Force, debris and
     * bolts; with no element worn a plain stone-grey ring, so a strike is never unseen.
     */
    private static void strikeFx(ServerPlayer p, Set<Element> elements, double radius, boolean primal, List<LivingEntity> hit) {
        Vec3 g = p.position();
        int ticks = primal ? 16 : 10;
        if (elements.isEmpty()) {
            PlayerFx.send(p, Fx2.pool(g, radius, ticks).inner(Math.max(0.5, radius - 1.4)).material(Fx2.Material.CLOUD).color(PLAIN_RING)
                    .with(Fx2.SPREAD));
        }
        for (Element el : elements) {
            Fx2.Material m = switch (el) {
                case FROST -> Fx2.Material.ICE;
                case TIDE -> Fx2.Material.WATER;
                case STORM -> Fx2.Material.LIGHT;
                case MAGMA -> Fx2.Material.LAVA;
            };
            PlayerFx.send(p, Fx2.pool(g, radius, ticks).inner(Math.max(0.5, radius - 1.4)).height(el == Element.TIDE ? 0.45 : 0.12)
                    .material(m).color(el.color).with(Fx2.SPREAD));
            if (!primal) continue;
            switch (el) {
                case FROST -> PlayerFx.send(p, Fx2.debris(g.add(0, 0.6, 0), g, radius * 0.8, Fx2.Piece.ICE_SHARD, ticks + 4).count(18).height(2.2));
                case MAGMA -> PlayerFx.send(p, Fx2.debris(g.add(0, 0.6, 0), g, radius * 0.8, Fx2.Piece.LAVA_BOMB, ticks + 4).count(10).height(2.5));
                case STORM -> {
                    // a bolt onto each monster struck (at most six), or onto the ring when there is none
                    List<Vec3> spots = hit.isEmpty() ? List.of(g.add(radius * 0.7, 0, 0), g.add(-radius * 0.7, 0, 0))
                            : hit.stream().limit(6).map(LivingEntity::position).toList();
                    for (Vec3 at : spots) PlayerFx.send(p, Fx2.bolt(at.add(0, 26, 0), at, 8).color(0x9FC4FF));
                }
                default -> { }
            }
        }
    }

    @Override
    public void onUnequip(ServerPlayer p) {
        modifier(p, NeoForgeMod.SWIM_SPEED, SWIM, 0);
        modifier(p, Attributes.MOVEMENT_SPEED, SPEED, 0);
    }

    /**
     * The Titan 2-piece (spec §2.1): each element of the worn titan pieces at level I, whatever the count (frost: freeze
     * immunity, frost walk, the slow on attackers; tide: water breathing, swim; storm: +10 % speed; magma: fire resistance).
     * Idle while the full Titan set is worn: its own levels hold these, and it writes the same modifiers.
     */
    public static class TwoPiece extends TitanAbilities {
        private static boolean full(ServerPlayer p) {
            return ArmorSets.fullSet(p) == SetId.TITAN;
        }

        @Override
        public Map<Element, Integer> levels(ServerPlayer p) {
            Map<Element, Integer> out = super.levels(p);
            out.replaceAll((e, n) -> Math.min(1, n));
            return out;
        }

        @Override
        public void tick(ServerPlayer p) {
            if (!full(p)) super.tick(p);
        }

        @Override
        public boolean invulnerableTo(ServerPlayer p, DamageSource source) {
            return !full(p) && super.invulnerableTo(p, source);
        }

        @Override
        public void onHurt(ServerPlayer p, LivingIncomingDamageEvent e) {
            if (!full(p)) super.onHurt(p, e);
        }

        @Override
        public void onUnequip(ServerPlayer p) {
            if (!full(p)) super.onUnequip(p);
        }
    }
}

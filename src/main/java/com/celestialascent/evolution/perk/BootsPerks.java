package com.celestialascent.evolution.perk;

import com.celestialascent.armor.PlayerFx;
import com.celestialascent.armor.PlayerStamps;
import com.celestialascent.ascendant.SkyBinding;
import com.celestialascent.core.Fx2;
import com.celestialascent.effects.GroundedEffect;
import com.celestialascent.evolution.build.Build;
import com.celestialascent.evolution.build.BuildStamps;
import com.celestialascent.evolution.build.SideHits;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;

import java.util.EnumMap;
import java.util.Map;

/**
 * The boots' perks (spec §3.2, §3.3; decisions E, B.13; answer Q2).
 *
 * <p>Light Foot, Spring and Sure Footing's soul sand and honey are the table's item modifiers. Sure Footing's ice and
 * cobwebs are the mod's two common mixins (mixin.SureFootingFrictionMixin, mixin.SureFootingWebMixin), each calling one
 * method here on both sides.
 *
 * <p>Double Jump comes from the client as a payload (DoubleJump) and is checked here again. Air Step is the server's: it
 * sees the wearer leave the ground past a drop without a jump. Neither lifts anyone under the Zenith's bound sky or while
 * Grounded. The fall perks that soften a landing do nothing while Grounded (B.13), so Grounded's landing keeps its
 * damage; Stomper strikes others and works then too.
 */
public final class BootsPerks {
    private BootsPerks() {}

    /**
     * Stomper's ring: a pale earth tone, drawn twice on one ring. Light (added to the ground, with its bright rim) reads on
     * dark stone, where a dust cloud alone vanishes (its sheet is a mid grey); the dust cloud under it keeps the ring on
     * pale ground, where added light washes out. The Titan Stride's rings race out at a steady speed: a plain grey cloud
     * 0xB8B2A6, or its elements' (ice, water, gold light, lava).
     */
    private static final int STOMPER_RING = 0xE6D8B8;
    /**
     * Stomper's ring's life: out to its radius in its first 3.6 ticks, fast and then slowing (a plain ring pool's growth,
     * 0.3 of its life), then held there and gone over its last 3 ticks.
     */
    private static final int STOMPER_RING_TICKS = 12;
    /** Stomper's ring's band, from its inner edge to its outer (each edge soft over 0.8 at full size, so about half of it reads whole). */
    private static final double STOMPER_RING_BAND = 1.2;
    /** Air Step: a leave of the ground with a block this near under the feet is a step down, no edge. */
    private static final double AIR_STEP_DROP = 1.05;

    /** Double Jump: each wearer's last jump in the air, its cooldown (a cooldown may outlive a death: a PlayerStamps). */
    private static final PlayerStamps DOUBLE_JUMPED = new PlayerStamps();
    /** Air Step: each wearer's hover, from its start; cleared when a landing or a jump ends it early, and at a respawn. */
    private static final BuildStamps HOVER = new BuildStamps();
    /** Air Step: the last tick each wearer stood on the ground. */
    private static final BuildStamps ON_GROUND = new BuildStamps();
    /** Air Step: each wearer's last jump from the ground (LivingJumpEvent). */
    private static final BuildStamps JUMPED = new BuildStamps();

    /** The boots' perks that have a behaviour, for evolution.build.Parts (Double Jump's is its payload's: doubleJump). */
    public static Map<PerkId, Perk> perks() {
        Map<PerkId, Perk> m = new EnumMap<>(PerkId.class);
        m.put(PerkId.SOFT_LANDING, new Perk() {
            @Override
            public void fall(ServerPlayer p, LivingFallEvent e, int n) {
                if (!p.hasEffect(GroundedEffect.GROUNDED)) e.setDamageMultiplier(e.getDamageMultiplier() * PerkValues.SOFT_LANDING);
            }
        });
        m.put(PerkId.STOMPER, new Perk() {
            @Override
            public void fall(ServerPlayer p, LivingFallEvent e, int n) {
                stomp(p, e.getDistance());
            }
        });
        m.put(PerkId.FEATHERFALL, new Perk() {
            @Override
            public void fall(ServerPlayer p, LivingFallEvent e, int n) {
                if (!p.hasEffect(GroundedEffect.GROUNDED)) e.setDistance(Math.max(0, e.getDistance() - PerkValues.FEATHERFALL));
            }
        });
        m.put(PerkId.AIR_STEP, new Perk() {
            @Override
            public void tick(ServerPlayer p, int n) {
                airStep(p);
            }

            @Override
            public void jump(ServerPlayer p, int n) {
                long now = p.level().getGameTime();
                JUMPED.stamp(p, now);
                if (HOVER.within(p, now, PerkValues.AIR_STEP_TICKS)) endHover(p);
            }

            @Override
            public void playerModifiers(ServerPlayer p, int n, Build.Modifiers out) {
                if (HOVER.within(p, p.level().getGameTime(), PerkValues.AIR_STEP_TICKS)) {
                    out.add(Attributes.GRAVITY, PerkId.AIR_STEP.key() + "_gravity", -1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
                }
            }
        });
        return m;
    }

    // ---- the mixins' two calls (both sides)

    /**
     * Sure Footing on ice (the friction mixin, LivingEntity.travel): for a wearer the ground's friction is at most
     * {@link PerkValues#SURE_FOOTING_FRICTION}, plain ground's, so ice (0.98) and slime (0.8) hold it as stone does.
     * Anything else, and any ground no more slippery than that, keeps its friction. Called for every living thing's move
     * outside fluids, each tick: over plain ground it returns at once, over slippery ground it reads the feet's stack only.
     */
    public static float friction(LivingEntity e, float friction) {
        if (friction <= PerkValues.SURE_FOOTING_FRICTION || !(e instanceof Player p) || p instanceof FakePlayer) return friction;
        return wears(p, PerkId.SURE_FOOTING) ? PerkValues.SURE_FOOTING_FRICTION : friction;
    }

    /**
     * Sure Footing in cobwebs (the cobweb mixin, Player.makeStuckInBlock): whether the block lets a wearer through. Only a
     * cobweb does; a sweet berry bush and powder snow hold it as before.
     */
    public static boolean ignoresStuck(Player p, BlockState state) {
        return state.is(Blocks.COBWEB) && !(p instanceof FakePlayer) && wears(p, PerkId.SURE_FOOTING);
    }

    /** Whether the boots on the player's feet have reached this perk (a boots perk acts from the feet alone). */
    private static boolean wears(Player p, PerkId perk) {
        return Perks.reachedPerks(p.getItemBySlot(EquipmentSlot.FEET)).contains(perk);
    }

    // ---- Double Jump and Air Step

    /**
     * The air perks' checks that both sides can make (decision E, Double Jump). The player must be in the air, alive, no
     * spectator, not creative. It must not be flying or free to fly (the Ascendant flight's double tap wins), gliding,
     * riding, in a fluid (NeoForge's fluid types: water, lava and every modded fluid) or Grounded. The client's key (client.DoubleJumpClient) asks this before it sends.
     */
    public static boolean mayJumpInAir(Player p) {
        return p.isAlive() && !p.isSpectator() && !p.isCreative() && !p.onGround() && !p.getAbilities().flying && !p.mayFly()
                && !p.isFallFlying() && !p.isPassenger() && !p.isInFluidType() && !p.hasEffect(GroundedEffect.GROUNDED);
    }

    /** {@link #mayJumpInAir}, and a sky that is not bound (the Zenith's, SkyBinding.bound): only the server knows it. */
    public static boolean mayMoveInAir(ServerPlayer p) {
        return mayJumpInAir(p) && !SkyBinding.bound(p);
    }

    /**
     * Double Jump (the payload DoubleJump; decisions E, C.7): a second jump in the air for a wearer that may move in the
     * air ({@link #mayMoveInAir}), at most every {@link PerkValues#DOUBLE_JUMP_COOLDOWN} ticks. It gives an upward speed of
     * {@link PerkValues#DOUBLE_JUMP_SPEED} on the client's own last horizontal movement (ServerPlayer.getKnownMovement: the
     * server keeps no walking speed of a player). The motion is sent to the client (hurtMarked) and the fall so far is
     * forgotten. Returns whether it jumped. Every check is the server's own: the client only asks, and does not predict the
     * jump (a prediction and the sent motion would lift it twice).
     */
    public static boolean doubleJump(ServerPlayer p) {
        if (p instanceof FakePlayer || !wears(p, PerkId.DOUBLE_JUMP) || !mayMoveInAir(p)) return false;
        long now = p.level().getGameTime();
        if (!DOUBLE_JUMPED.ready(p, now, PerkValues.DOUBLE_JUMP_COOLDOWN)) return false;
        DOUBLE_JUMPED.stamp(p, now);
        Vec3 known = p.getKnownMovement();
        p.setDeltaMovement(known.x, PerkValues.DOUBLE_JUMP_SPEED, known.z);
        p.hurtMarked = true;
        p.resetFallDistance();
        return true;
    }

    /**
     * Air Step: on the first tick off the ground (it stood there this tick or the last) without a jump (none this tick or
     * the last), past a drop (no block within {@link #AIR_STEP_DROP} under its feet: a step down a stair or a block is no
     * edge), the wearer hovers. Its GRAVITY is x0 for {@link PerkValues#AIR_STEP_TICKS} ticks (the player modifier above),
     * once per leave of the ground, and its speed up or down becomes 0: without gravity it would keep the fall it has
     * begun, or the rise of the blow that threw it off. Its speed across stays ({@link #speedAcross}). A landing ends it,
     * and so does a bound sky, Grounded or a push upwards on the way (with no gravity it would rise until the hover's end).
     * The client follows the synced attribute and the motion one round trip later, both sent together. A real tick syncs
     * the player's modifiers before the parts' tick, so this syncs them itself when the hover starts or ends early: the
     * modifier is on the tick that decided it.
     */
    private static void airStep(ServerPlayer p) {
        long now = p.level().getGameTime();
        boolean hovering = HOVER.within(p, now, PerkValues.AIR_STEP_TICKS);
        if (p.onGround()) {
            ON_GROUND.stamp(p, now);
            if (hovering) endHover(p);
            return;
        }
        if (hovering) {
            if (!mayMoveInAir(p) || p.getDeltaMovement().y > 0) endHover(p);
            return;
        }
        if (ON_GROUND.within(p, now, 2) && !JUMPED.within(p, now, 2) && mayMoveInAir(p)
                && p.level().noCollision(p, p.getBoundingBox().move(0, -AIR_STEP_DROP, 0))) {
            ON_GROUND.clear(p);
            HOVER.stamp(p, now);
            Vec3 across = speedAcross(p);
            p.setDeltaMovement(across.x, 0, across.z);
            p.hurtMarked = true;
            p.hasImpulse = true; // the gravity goes out with the motion, not at the next update
            Build.syncPlayer(p);
        }
    }

    /**
     * The speed a wearer leaves the ground with, as its client has it: the motion Air Step sends takes the place of all the
     * client's own. The server keeps no walking speed of a player, only the client's last movement
     * (ServerPlayer.getKnownMovement), and the client has slowed that by its ground's friction since (sent back whole, a
     * sprinter would leap ahead at the edge). A push of this tick, still to be sent (hurtMarked), or one the client has yet
     * to answer, faster than its own movement, wins: it would be lost otherwise.
     */
    private static Vec3 speedAcross(ServerPlayer p) {
        Vec3 known = p.getKnownMovement(), push = p.getDeltaMovement();
        AABB from = p.getBoundingBox().move(known.reverse());
        float ground = p.level().findSupportingBlock(p, new AABB(from.minX, from.minY - 1.0E-5, from.minZ, from.maxX, from.minY, from.maxZ))
                .map(at -> friction(p, p.level().getBlockState(at).getFriction(p.level(), at, p))).orElse(1F);
        Vec3 own = known.scale(ground * 0.91F); // as LivingEntity.travel slows it: by the ground's friction, and by 0.91 anywhere
        return p.hurtMarked || push.horizontalDistanceSqr() > own.horizontalDistanceSqr() ? push : own;
    }

    private static void endHover(ServerPlayer p) {
        HOVER.clear(p);
        Build.syncPlayer(p);
    }

    // ---- Stomper

    /**
     * Stomper (decisions E, C.8): a landing from {@link PerkValues#STOMPER_FROM} blocks or more strikes every monster
     * within {@link PerkValues#STOMPER_RADIUS} blocks of the wearer, bosses too. It deals 1 for each whole block beyond 3,
     * at most {@link PerkValues#STOMPER_MAX}, as a side hit each: no melee hit, through the hurt cooldown, a boss's 8 % cap
     * in its hurt. Its look, readable by day: a ring of pale dust and light on the ground that runs out to the struck
     * monsters fast, then slows (a ring pool's own growth: its inner edge follows its outer one), holds there and fades out,
     * and stones thrown up from it. It fires together with the Titan set's Stride, and while Grounded too: Grounded's
     * landing keeps its own damage.
     */
    private static void stomp(ServerPlayer p, float distance) {
        if (distance < PerkValues.STOMPER_FROM) return;
        float damage = Math.min(PerkValues.STOMPER_MAX, (int) (distance - (PerkValues.STOMPER_FROM - 1)));
        Vec3 at = p.position();
        SideHits.hitAll(p, SideHits.around(p, at, PerkValues.STOMPER_RADIUS, null), damage);
        Fx2.Spec ring = Fx2.pool(at, PerkValues.STOMPER_RADIUS, STOMPER_RING_TICKS).inner(PerkValues.STOMPER_RADIUS - STOMPER_RING_BAND)
                .color(STOMPER_RING).with(Fx2.RING);
        PlayerFx.send(p, ring.material(Fx2.Material.CLOUD));
        PlayerFx.send(p, ring.material(Fx2.Material.LIGHT));
        PlayerFx.send(p, Fx2.debris(at.add(0, 0.4, 0), at, PerkValues.STOMPER_RADIUS * 0.8, Fx2.Piece.ROCK, 14).count(8).height(1.2));
    }
}

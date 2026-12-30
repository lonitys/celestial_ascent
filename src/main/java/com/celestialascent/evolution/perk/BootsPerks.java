package com.celestialascent.evolution.perk;

import com.celestialascent.armor.PlayerFx;
import com.celestialascent.armor.PlayerStamps;
import com.celestialascent.ascendant.SkyBinding;
import com.celestialascent.boss.SafePush;
import com.celestialascent.core.Fx2;
import com.celestialascent.effects.GroundedEffect;
import com.celestialascent.evolution.build.Build;
import com.celestialascent.evolution.build.BuildStamps;
import com.celestialascent.evolution.build.SideHits;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.neoforge.event.entity.living.LivingKnockBackEvent;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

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
    /**
     * Air Step: a hover starts less than this many ticks after the wearer last stood on the ground, and none does so soon
     * after a jump. The client's fall comes a tick or two after the last ground the server saw, later when a packet is late.
     */
    private static final int AIR_STEP_WINDOW = 4;
    /** Air Step: how far under the feet of a hovering wearer the ground it has come down on is looked for. */
    private static final double HOVER_GROUND = 1.0E-3;
    /** Air Step's gravity modifier, by its build player-level name. */
    private static final String HOVER_GRAVITY = PerkId.AIR_STEP.key() + "_gravity";
    private static final ResourceLocation HOVER_GRAVITY_ID = Build.playerModifierId(HOVER_GRAVITY);

    /** Double Jump: each wearer's last jump in the air, its cooldown (a cooldown may outlive a death: a PlayerStamps). */
    private static final PlayerStamps DOUBLE_JUMPED = new PlayerStamps();
    /** Air Step: each wearer's hover, from its start; cleared when a landing, a jump or a push ends it early, and at a respawn. */
    private static final BuildStamps HOVER = new BuildStamps();
    /** Air Step: the last tick each wearer stood on the ground; cleared by a hover's start and by a rise or a push. */
    private static final BuildStamps ON_GROUND = new BuildStamps();
    /** Air Step: each wearer's last jump from the ground (LivingJumpEvent). */
    private static final BuildStamps JUMPED = new BuildStamps();
    /** Air Step: the share of its speed across the ground each wearer last stood on leaves it a tick (Sure Footing's friction counts). */
    private static final Map<UUID, Double> GROUND_DRAG = new HashMap<>();

    static {
        Build.onForget(GROUND_DRAG::remove);
    }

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
            public void knockback(ServerPlayer p, LivingKnockBackEvent e, boolean byBoss, int n) {
                pushed(p);
            }

            @Override
            public void playerModifiers(ServerPlayer p, int n, Build.Modifiers out) {
                if (HOVER.within(p, p.level().getGameTime(), PerkValues.AIR_STEP_TICKS)) {
                    out.add(Attributes.GRAVITY, HOVER_GRAVITY, -1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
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

    /** Whether the player's last push, this tick or the one before, is their own Double Jump. */
    static boolean jumpedInAir(ServerPlayer p) {
        return !DOUBLE_JUMPED.ready(p, p.level().getGameTime(), 2);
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
     * Air Step: when its client falls off the ground without a jump, past a drop (no block within {@link #AIR_STEP_DROP}
     * under its feet: a step down a stair or a block is no edge), the wearer hovers. Its GRAVITY is x0 for
     * {@link PerkValues#AIR_STEP_TICKS} ticks (the player modifier above), once per leave of the ground, and its speed down
     * becomes 0: without gravity it would keep the fall it has begun. Its speed across stays ({@link #speedAcross}).
     *
     * <p>Only the client's own movement tells a fall from a jump. The server moves the wearer too, right after each packet,
     * and that move leaves the ground a tick before the client does: on the client's last tick of ground the server has it
     * in the air already, and a jump may still come, which the server then takes for no jump (it posts no LivingJumpEvent
     * for one in the air). So a hover starts only once the client has reported a fall: the fall distance, which its packets
     * alone change, and which one on the ground takes back. The packet of a landing still moves down, though its client
     * stands and may jump next. (Under Slow Falling the game forgets the fall every tick: no hover, that wearer falls slowly
     * already.) While the wearer rises (a jump the server did not see, a launch) or is pushed or hit ({@link #pushed}) none
     * starts, and it stands on no ground any more: the way down from there starts none either. On a ladder, or down through
     * scaffolding, it climbs: no hover.
     *
     * <p>A landing ends the hover. Without gravity the server's own move never touches the ground, so onGround() stays
     * false then: the ground is looked for right under the feet. A bound sky, Grounded and every push or hit end it too
     * (ruling B.31): one upwards would rise until the hover's end, and one across would carry the wearer ten ticks farther
     * than {@link SafePush} judged it, over ground it was to land on. hurtMarked tells of it: whatever pushes a player sets
     * it, and the tracker takes the hover's own mark back, with the motion, in the level's tick before the player's next.
     * The client follows the synced attribute and the motion one round trip later, both sent together: it has fallen about a
     * quarter of a block by then in single player. A real tick syncs the player's modifiers before the parts' tick, so this
     * syncs them itself when the hover starts or ends early: the modifier is on the tick that decided it.
     */
    private static void airStep(ServerPlayer p) {
        long now = p.level().getGameTime();
        boolean hovering = HOVER.within(p, now, PerkValues.AIR_STEP_TICKS);
        if (p.onGround() || hovering && !p.level().noCollision(p, p.getBoundingBox().move(0, -HOVER_GROUND, 0))) {
            ON_GROUND.stamp(p, now);
            BlockPos under = p.getBlockPosBelowThatAffectsMyMovement();
            GROUND_DRAG.put(p.getUUID(), friction(p, p.level().getBlockState(under).getFriction(p.level(), under, p)) * SafePush.AIR_DRAG);
            if (hovering) endHover(p);
            return;
        }
        Vec3 known = p.getKnownMovement(), push = p.getDeltaMovement();
        if (hovering) {
            if (!mayMoveInAir(p) || push.y > 0 || p.hurtMarked) endHover(p);
            return;
        }
        if (known.y > 0 || push.y > 0 || p.hurtMarked) ON_GROUND.clear(p); // it rises or was pushed: no edge it stepped off
        if (p.fallDistance <= 0) return; // its client reports no fall: it stands on its last block still, has just landed, or rises
        if (ON_GROUND.within(p, now, AIR_STEP_WINDOW) && !JUMPED.within(p, now, AIR_STEP_WINDOW) && mayMoveInAir(p) && !p.onClimbable()
                && p.level().noCollision(p, p.getBoundingBox().move(0, -AIR_STEP_DROP, 0))) {
            ON_GROUND.clear(p);
            HOVER.stamp(p, now);
            Vec3 across = speedAcross(p, known, push);
            p.setDeltaMovement(across.x, 0, across.z);
            p.hurtMarked = true;
            p.hasImpulse = true; // the gravity goes out with the motion, not at the next update
            Build.syncPlayer(p);
        }
    }

    /**
     * The speed a wearer leaves the ground with, as its client has it: the motion Air Step sends takes the place of all the
     * client's own. The server keeps no walking speed of a player, only the client's last movement {@code known}, and the
     * client has slowed that since as LivingEntity.travel does (sent back whole, a sprinter would leap ahead at the edge): by
     * the ground it left when that was its first move off it, else by the air (two moves came in one tick). The first falls
     * by one tick of its gravity, the second by nearly two. A push it got on the ground (a boss's pull) and has yet to
     * answer, faster than its own movement, wins: it would be lost otherwise.
     */
    private static Vec3 speedAcross(ServerPlayer p, Vec3 known, Vec3 push) {
        boolean first = known.y > -1.5 * p.getGravity();
        Vec3 own = known.scale(first ? GROUND_DRAG.getOrDefault(p.getUUID(), SafePush.AIR_DRAG) : SafePush.AIR_DRAG);
        return push.horizontalDistanceSqr() > own.horizontalDistanceSqr() ? push : own;
    }

    /**
     * Whether Air Step holds {@code e} up now: its gravity is 0 for a moment, but it is no flier. Whatever follows a fall of
     * it asks for the gravity it falls with after ({@link SafePush#gravity}).
     */
    public static boolean hovers(LivingEntity e) {
        AttributeInstance gravity = e instanceof Player ? e.getAttribute(Attributes.GRAVITY) : null;
        return gravity != null && gravity.hasModifier(HOVER_GRAVITY_ID);
    }

    private static void endHover(ServerPlayer p) {
        HOVER.clear(p);
        Build.syncPlayer(p);
    }

    /**
     * A knockback of the wearer ends its hover, and none starts from this leave of the ground. {@link #airStep} sees most
     * pushes by their mark (hurtMarked), but not two knockbacks: a player's swing takes the mark back in the same call
     * (Player.attack sends the motion itself), and the mark of a blow from core.Scheduler, which runs after the players'
     * ticks, is gone by the next of them (the tracker has sent it).
     */
    private static void pushed(ServerPlayer p) {
        ON_GROUND.clear(p);
        if (HOVER.within(p, p.level().getGameTime(), PerkValues.AIR_STEP_TICKS)) endHover(p);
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

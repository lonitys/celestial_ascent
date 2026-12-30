package com.celestialascent.evolution.perk;

import com.celestialascent.armor.PlayerFx;
import com.celestialascent.core.Fx2;
import com.celestialascent.evolution.build.Build;
import com.celestialascent.evolution.build.BuildStamps;
import com.celestialascent.evolution.build.Hit;
import com.celestialascent.evolution.build.SideHits;
import com.celestialascent.weapons.CelestialWeapon;
import com.celestialascent.weapons.ranged.CelestialBowItem;
import com.celestialascent.weapons.ranged.Shot;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingKnockBackEvent;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * The bow's perks. A bow's perks are in the build of the arrows shot from the main hand, whatever its shooter holds when they
 * land (Build.of), and in their holder's while the bow is there. Taut String and Eagle Eye add to the percentage sum of every
 * arrow of a shot. Swift Escape and Comet Arrow answer to its main hit, Volley to the full shot itself, Gale Arrow to every
 * arrow that leaves the bow. Skyhunter is the holder's fall. Light Step has no hook: it is in the walking input
 * (RangedValues.walkFactor), which the client multiplies.
 *
 * <p>What a perk keeps for its holder goes when the bow leaves the main hand. An arrow may land after that: its share of the
 * damage stays, but it starts and counts nothing any more ({@link #held}), or a count would begin for a bow put away.
 */
public final class BowPerks {
    private BowPerks() {}

    /** Volley: each player's full shots since the last volley. Comet Arrow: their full main hits since the last comet. */
    private static final Map<UUID, Integer> SHOTS = new HashMap<>(), HITS = new HashMap<>();
    /** Swift Escape: each player's last main hit. */
    private static final BuildStamps ESCAPED = new BuildStamps();
    /** Skyhunter: each player's glide since they left the ground. */
    private static final Map<UUID, Glide> GLIDES = new HashMap<>();
    /** Skyhunter's gravity modifier, by its build player-level name. */
    private static final String GLIDE_GRAVITY = PerkId.SKYHUNTER.key() + "_gravity";

    static {
        Build.onForget(id -> {
            SHOTS.remove(id);
            HITS.remove(id);
            GLIDES.remove(id);
        });
    }

    /** The bow's perks, for evolution.build.Parts. */
    public static Map<PerkId, Perk> perks() {
        EnumMap<PerkId, Perk> m = new EnumMap<>(PerkId.class);
        m.put(PerkId.TAUT_STRING, new Perk() {
            @Override
            public float percent(ServerPlayer p, LivingEntity target, Hit hit, int n) {
                return PerkValues.TAUT_STRING;
            }
        });
        m.put(PerkId.LIGHT_STEP, new Perk() {}); // the walking input (RangedValues.walkFactor)
        m.put(PerkId.EAGLE_EYE, new Perk() {
            @Override
            public float percent(ServerPlayer p, LivingEntity target, Hit hit, int n) {
                return hit.shot() == null ? 0 : eagleEye(Math.sqrt(target.getBoundingBox().distanceToSqr(hit.shot().from())));
            }
        });
        m.put(PerkId.SWIFT_ESCAPE, SWIFT_ESCAPE);
        m.put(PerkId.VOLLEY, VOLLEY);
        m.put(PerkId.GALE_ARROW, new Perk() {
            @Override
            public double arrowSpeed(ServerPlayer p, int n) {
                return 1 + PerkValues.GALE_ARROW;
            }
        });
        m.put(PerkId.COMET_ARROW, COMET_ARROW);
        m.put(PerkId.SKYHUNTER, SKYHUNTER);
        return m;
    }

    /** Eagle Eye's share at {@code blocks} from where the arrow left the bow to the nearest point of the target. */
    static float eagleEye(double blocks) {
        return Math.min(PerkValues.EAGLE_EYE_MAX, (int) blocks * PerkValues.EAGLE_EYE);
    }

    /** Whether the player holds a bow with this perk in the main hand now. */
    private static boolean held(ServerPlayer p, PerkId perk) {
        return Build.of(p).has(perk);
    }

    /** Every main hit starts the two seconds again; they never add up. */
    private static final Perk SWIFT_ESCAPE = new Perk() {
        @Override
        public void afterHit(ServerPlayer p, LivingEntity target, LivingDamageEvent.Post e, Hit hit, int n) {
            if (!held(p, PerkId.SWIFT_ESCAPE)) return;
            ESCAPED.stamp(p, p.level().getGameTime());
            Build.syncPlayer(p);
        }

        @Override
        public void playerModifiers(ServerPlayer p, int n, Build.Modifiers out) {
            if (!ESCAPED.within(p, p.level().getGameTime(), PerkValues.SWIFT_ESCAPE_TICKS)) return;
            out.add(Attributes.MOVEMENT_SPEED, PerkId.SWIFT_ESCAPE.key() + "_speed", PerkValues.SWIFT_ESCAPE, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        }

        @Override
        public void unequip(ServerPlayer p) {
            ESCAPED.clear(p);
        }
    };

    /** One more in {@code counts}; whether it is the {@code every}th, which starts the count again. */
    private static boolean nth(Map<UUID, Integer> counts, ServerPlayer p, int every) {
        int n = counts.merge(p.getUUID(), 1, Integer::sum);
        if (n >= every) counts.remove(p.getUUID());
        return n >= every;
    }

    /** A half draw is no full shot ({@link com.celestialascent.evolution.build.Hooks#shot}): it neither counts nor starts the count again. */
    private static final Perk VOLLEY = new Perk() {
        @Override
        public void shot(ServerPlayer p, AbstractArrow arrow, Shot shot, int n) {
            if (nth(SHOTS, p, PerkValues.VOLLEY_EVERY)) CelestialBowItem.volley(p, arrow, shot, PerkValues.VOLLEY_ANGLE);
        }

        @Override
        public void unequip(ServerPlayer p) {
            SHOTS.remove(p.getUUID());
        }
    };

    // ---- Comet Arrow

    /** The splinters of a burst's ice: a deep blue, so that they stay a colour by day. */
    private static final int BURST_ICE = 0x5C9CFF;

    /**
     * How a burst looks: the ticks its bubble takes to its radius, whether only the bubble's outline shows, so that it hides
     * nothing inside, and how many splinters of ice it throws, for how long.
     */
    record Burst(int ticks, boolean outline, int ice, int iceTicks) {}

    private static final Burst COMET_LOOK = new Burst(9, false, 12, 14);

    private static final Perk COMET_ARROW = new Perk() {
        @Override
        public void afterHit(ServerPlayer p, LivingEntity target, LivingDamageEvent.Post e, Hit hit, int n) {
            if (hit.charged() && held(p, PerkId.COMET_ARROW) && nth(HITS, p, PerkValues.COMET_EVERY)) {
                burst(p, target, e, hit, PerkValues.COMET, PerkValues.COMET_RADIUS, COMET_LOOK);
            }
        }

        @Override
        public void unequip(ServerPlayer p) {
            HITS.remove(p.getUUID());
        }
    };

    /**
     * An arrow bursts in the target it struck: the other monsters within {@code radius} blocks of the target's middle, bosses
     * too, take {@code share} of the weapon's own damage as side hits, as from the axe's Quake: what made the hit on the target
     * stronger or weaker is that hit's alone. It breaks no block and sets nothing on fire. Its look: a bubble of nebula, or the
     * violet outline of one, that grows out of the target's middle to the radius, and blue splinters of ice.
     */
    static void burst(ServerPlayer p, LivingEntity target, LivingDamageEvent.Post e, Hit hit, float share, double radius, Burst look) {
        AbstractArrow arrow = Shot.arrow(e.getSource());
        if (arrow == null || hit.shot() == null) return;
        Vec3 c = target.getBoundingBox().getCenter();
        SideHits.hitAll(p, SideHits.around(p, c, radius, target), share * CelestialWeapon.damage(Shot.weapon(arrow)));
        Fx2.Spec bubble = Fx2.dome(c.subtract(0, radius, 0), radius, look.ticks).with(Fx2.SPHERE).with(Fx2.SPREAD);
        PlayerFx.send(p, look.outline ? bubble.material(Fx2.Material.VOID).with(Fx2.RIM) : bubble.material(Fx2.Material.NEBULA));
        PlayerFx.send(p, Fx2.debris(c, target.position(), radius, Fx2.Piece.ICE_SHARD, look.iceTicks).count(look.ice).height(1).color(BURST_ICE));
    }

    // ---- Skyhunter

    /**
     * A leave of the ground of a player with Skyhunter: the ticks they glided since, whether they do now, and whether it is over
     * until they land ({@link #landed}).
     */
    private static final class Glide {
        final ResourceKey<Level> in;
        int ticks;
        boolean on, over;

        Glide(ResourceKey<Level> in) {
            this.in = in;
        }
    }

    private static final Perk SKYHUNTER = new Perk() {
        @Override
        public void tick(ServerPlayer p, int n) {
            glide(p);
        }

        @Override
        public void playerModifiers(ServerPlayer p, int n, Build.Modifiers out) {
            Glide g = GLIDES.get(p.getUUID());
            if (g != null && g.on) out.add(Attributes.GRAVITY, GLIDE_GRAVITY, -PerkValues.SKYHUNTER, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        }

        /** A knockback rules a glide out, as every push does ({@link #glide}); this one the tick may not see. */
        @Override
        public void knockback(ServerPlayer p, LivingKnockBackEvent e, boolean byBoss, int n) {
            end(p);
        }

        /** Not forgotten: taking the bow up again in the air starts no new glide. */
        @Override
        public void unequip(ServerPlayer p) {
            if (GLIDES.containsKey(p.getUUID())) end(p);
        }
    };

    /**
     * Skyhunter: while its holder draws the bow in the main hand and falls, their gravity is a fifth, for at most
     * {@link PerkValues#SKYHUNTER_TICKS} ticks between two landings; the ticks run only then. Where Air Step holds nobody up it
     * does not act either (BootsPerks.mayMoveInAir: Grounded, a bound sky, flying, water), and while Air Step holds them it
     * waits, and goes on after it. They fall by what their client reports, as there.
     *
     * <p>A push or a hit in the air ends it until the next landing, also before it has begun, as it does with Air Step's hover
     * (ruling B.31): SafePush judges where a push lands by the gravity without the glide. The holder's own Double Jump and the
     * motion Air Step sends are none, their other moves are. A new level ends it as well.
     *
     * <p>It takes nothing off a fall's damage but the speed: vanilla counts the blocks a player falls, not how fast.
     */
    private static void glide(ServerPlayer p) {
        if (p.onGround()) return;
        Glide g = GLIDES.get(p.getUUID());
        if (g != null && g.in != p.level().dimension() || pushed(p, g != null && g.on)) {
            end(p);
            return;
        }
        boolean glides = (g == null || !g.over) && draws(p) && p.fallDistance > 0 && BootsPerks.mayMoveInAir(p) && !BootsPerks.hovers(p);
        if (g == null) {
            if (!glides) return;
            GLIDES.put(p.getUUID(), g = new Glide(p.level().dimension()));
        }
        if (glides && g.ticks == PerkValues.SKYHUNTER_TICKS) {
            end(p);
            return;
        }
        if (glides) g.ticks++;
        if (glides == g.on) return;
        g.on = glides;
        p.hasImpulse = true; // the gravity goes out now, not at the next update
        Build.syncPlayer(p);
    }

    /** A player's tick, whatever they hold (BuildEvents.onTick): on the ground the glide of the fall before is forgotten. */
    public static void landed(ServerPlayer p) {
        if (!p.onGround()) return;
        Glide g = GLIDES.remove(p.getUUID());
        if (g != null && g.on) Build.syncPlayer(p);
    }

    /** No glide until the next landing. */
    private static void end(ServerPlayer p) {
        Glide g = GLIDES.computeIfAbsent(p.getUUID(), id -> new Glide(p.level().dimension()));
        g.over = true;
        if (!g.on) return;
        g.on = false;
        p.hasImpulse = true;
        Build.syncPlayer(p);
    }

    private static boolean draws(Player p) {
        return p.isUsingItem() && p.getUsedItemHand() == InteractionHand.MAIN_HAND && p.getUseItem().getItem() instanceof CelestialBowItem;
    }

    /**
     * Whether something but their Double Jump and Air Step moved the player since their last tick (BootsPerks.airStep sees a push
     * the same way). Upward motion says so only of one who {@code glides}: one who does not may have jumped off the ground. Air
     * Step marks the player itself as its hover starts, in this very tick; a push while it holds them has ended it by now, as the
     * boots' tick comes before the weapon's.
     */
    private static boolean pushed(ServerPlayer p, boolean glides) {
        return (p.hurtMarked || glides && p.getDeltaMovement().y > 0) && !BootsPerks.jumpedInAir(p) && !BootsPerks.hovers(p);
    }

    /** Whether Skyhunter lowers the gravity of {@code e} now: only for a moment, so nobody judges a push by it (SafePush.gravity). */
    public static boolean glides(LivingEntity e) {
        AttributeInstance gravity = e instanceof Player ? e.getAttribute(Attributes.GRAVITY) : null;
        return gravity != null && gravity.hasModifier(Build.playerModifierId(GLIDE_GRAVITY));
    }
}

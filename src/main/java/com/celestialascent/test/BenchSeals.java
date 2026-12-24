package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.ascendant.FirstAscendant;
import com.celestialascent.ascendant.finale.LastAscension;
import com.celestialascent.ascendant.finale.RealmSeal;
import com.celestialascent.boss.BossAttack;
import com.celestialascent.boss.SafePush;
import com.mojang.logging.LogUtils;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * The fight bench's swings at the First Ascendant's realm seals (B3b decision M; BenchCompat.side). While the seals of
 * his Last Ascension stand and still count (until its last wave: its windup and its active part), the attackers' swings
 * go to them, not to him, as a group's would. Each attacker is a flier on a seal of its own while there is one (the
 * nearest no other attacker is on, else the nearest), keeping to it until it breaks. It swings a full-strength hit
 * through the real damage path as soon as its weapon allows ({@code ready}, the bench's {@code interval}: 10 ticks with
 * his reference set) and the seal's hurt immunity lets a full hit land (as BossBench.IMMUNE_ABOVE has it for him).
 * Between seals it flies straight at the seal's box at creative flight's steady speeds, across and up as a player flies,
 * each on its own: across at {@link #flightSpeed} (0.544 blocks a tick, no sprint), up or down at most
 * {@link #climbSpeed} (0.375); it swings once its eyes are within its interaction range of the box (5 blocks: a
 * player's 3 and the Ascendant set's 2). Each flier starts where the bench's ring stood its attacker as the seals came,
 * and moves on its own: the bench teleports the attacker itself with him (the reach bias), not its flier. A tick that
 * begins with the flier out of reach of its seal is a travel tick.
 * <p>
 * Those ticks are fight ticks (he can be hurt): the time a group spends on the seals is part of his fight, and the swings
 * it costs are not swung at him. Off his charge the attackers swing at him as at every boss.
 * <p>
 * Recorded per Last Ascension ({@link Charge}, the {@link #LOG} line as it ends) and per fight ({@link #done}): the seals'
 * health, the hits, the travel ticks, when the first and last hit landed and the last seal broke (ticks from the seals'
 * raise, which comes with the attack's start: its rise of {@link LastAscension#RISE} ticks, then the charge of
 * {@link LastAscension#CHARGE}, the first wave at {@link LastAscension#WINDUP}), the seals still standing as the charge
 * ended (the first wave's), and the blast the attackers took (its waves, after armor, before absorption).
 */
@EventBusSubscriber(modid = CelestialAscent.MODID)
public final class BenchSeals implements BenchCompat.Side {
    private static final Logger LOGGER = LogUtils.getLogger();
    public static final String LOG = "[BenchSeals]";

    /** The fights whose blast is measured, by his UUID (server thread): empty outside his bench fights. */
    private static final Map<UUID, BenchSeals> RUNNING = new HashMap<>();

    /** One Last Ascension's seals as the bench met them; ticks from the seals' raise (the first tick the bench saw them). */
    static final class Charge {
        final int number, raise;
        final float health;
        int hits, travel, broken, firstHit = -1, lastHit = -1, allBroken = -1, intact = -1;
        /** The shortest gap between two hits of the same attacker (none yet: max). */
        int minGap = Integer.MAX_VALUE;
        /** The longest step of a flier in one tick, across and up or down. */
        double maxAcross, maxClimb;
        double blast;
        final Map<UUID, Integer> hitsBySeal = new HashMap<>();

        Charge(int number, int raise, float health) {
            this.number = number;
            this.raise = raise;
            this.health = health;
        }

        String line(String head) {
            return String.format(Locale.ROOT, "%s %s charge=%d health=%.1f hits=%d travel=%d firstHit=%d lastHit=%d broken=%d allBroken=%d"
                    + " intact=%d blast=%.1f maxAcross=%.3f maxClimb=%.3f window=%d chargeTicks=%d", LOG, head, number, health, hits,
                    travel, firstHit, lastHit, broken, allBroken, intact, blast, maxAcross, maxClimb, LastAscension.WINDUP,
                    LastAscension.CHARGE);
        }
    }

    private final FirstAscendant k;
    private final List<ServerPlayer> attackers;
    private final String head;
    private final List<Charge> charges = new ArrayList<>();
    /** Each attacker's flier, its seal, the last hit it landed (bench ticks); none while no seal stands. */
    private final Vec3[] flier;
    private final UUID[] on;
    private final int[] lastHit;
    private Charge current;
    /** The seals alive at the end of the last step of the charge (what its first wave reads). */
    private int aliveLastStep;
    /** Ticks whose swings went to the seals. */
    private int sealTicks;
    private boolean done;

    BenchSeals(FirstAscendant k, List<ServerPlayer> attackers, String preset, int run) {
        this.k = k;
        this.attackers = attackers;
        this.head = "boss=first_ascendant preset=" + preset + " players=" + attackers.size() + " run=" + run;
        this.flier = new Vec3[attackers.size()];
        this.on = new UUID[attackers.size()];
        this.lastHit = new int[attackers.size()];
        RUNNING.put(k.getUUID(), this);
    }

    /** Creative flight's steady speed for this player, blocks a tick (its push of flying speed x 0.98 against the air's 0.91). */
    static double flightSpeed(ServerPlayer p) {
        return p.getAbilities().getFlyingSpeed() * 0.98 / (1 - SafePush.AIR_DRAG);
    }

    /** What a creative flier keeps of its vertical motion each tick (Player.travel). */
    static final double FLIGHT_VERTICAL_DRAG = 0.6;

    /**
     * Creative flight's steady climb (and sink) for this player, blocks a tick: jump (or sneak) adds flying speed x 3 to
     * its vertical motion each tick (LocalPlayer.aiStep), which keeps {@link #FLIGHT_VERTICAL_DRAG} of it: 0.375 at the
     * default flying speed.
     */
    static double climbSpeed(ServerPlayer p) {
        return p.getAbilities().getFlyingSpeed() * 3.0 / (1 - FLIGHT_VERTICAL_DRAG);
    }

    /** The Last Ascensions met so far, the running one last. */
    List<Charge> charges() {
        return List.copyOf(charges);
    }

    /** Whether his seals count now: his Last Ascension runs, before its recovery (its waves read them). */
    private boolean sealsCount() {
        BossAttack a = k.currentAttack();
        return a != null && LastAscension.ID.equals(a.id) && k.currentWindow() != BossAttack.Window.RECOVERY;
    }

    private List<RealmSeal> alive() {
        List<RealmSeal> out = new ArrayList<>();
        if (!(k.level() instanceof ServerLevel level)) return out;
        for (UUID id : k.finale().seals()) if (level.getEntity(id) instanceof RealmSeal s && s.isAlive()) out.add(s);
        return out;
    }

    @Override
    public boolean swing(int tick, int[] ready, int interval) {
        List<RealmSeal> seals = sealsCount() ? alive() : List.of();
        if (current != null && current.intact < 0 && k.currentWindow() == BossAttack.Window.ACTIVE) current.intact = aliveLastStep;
        if (seals.isEmpty()) {
            end();
            return false;
        }
        if (current == null) {
            current = new Charge(charges.size() + 1, tick, seals.get(0).getMaxHealth());
            charges.add(current);
            for (int i = 0; i < attackers.size(); i++) {
                flier[i] = attackers.get(i).position();
                on[i] = null;
                lastHit[i] = Integer.MIN_VALUE;
            }
        }
        sealTicks++;
        for (int i = 0; i < attackers.size(); i++) step(i, seals, tick, ready, interval);
        aliveLastStep = alive().size();
        return true;
    }

    /** Attacker {@code i}'s tick at the seals: its seal (kept, or the nearest), a travel tick while out of reach, a hit once ready. */
    private void step(int i, List<RealmSeal> seals, int tick, int[] ready, int interval) {
        // His seals age only in a ticking chunk: their orbit and their hurt immunity run in their own tick. They orbit 6
        // blocks round him, past the floor's edge; BossBench.Arena forces the chunks round the floor, so they tick there.
        ServerPlayer p = attackers.get(i);
        RealmSeal seal = null;
        for (RealmSeal s : seals) if (s.getUUID().equals(on[i])) seal = s;
        if (seal == null) {
            seal = nearest(i, seals);
            on[i] = seal.getUUID();
        }
        double reach = p.entityInteractionRange();
        Vec3 eye = flier[i].add(0, p.getEyeHeight(), 0);
        AABB box = seal.getBoundingBox();
        if (box.distanceToSqr(eye) > reach * reach) current.travel++;
        Vec3 to = closest(box, eye).subtract(eye);
        double flat = Math.sqrt(to.x * to.x + to.z * to.z), across = Math.min(flightSpeed(p), flat), climb = climbSpeed(p);
        double up = Math.clamp(to.y, -climb, climb), scale = flat > 1e-6 ? across / flat : 0;
        flier[i] = flier[i].add(to.x * scale, up, to.z * scale);
        current.maxAcross = Math.max(current.maxAcross, flat > 1e-6 ? across : 0);
        current.maxClimb = Math.max(current.maxClimb, Math.abs(up));
        eye = flier[i].add(0, p.getEyeHeight(), 0);
        if (box.distanceToSqr(eye) > reach * reach || tick < ready[i] || seal.invulnerableTime > BossBench.IMMUNE_ABOVE) return;
        hit(seal, p);
        ready[i] = tick + interval;
        current.hits++;
        current.hitsBySeal.merge(seal.getUUID(), 1, Integer::sum);
        if (lastHit[i] != Integer.MIN_VALUE) current.minGap = Math.min(current.minGap, tick - lastHit[i]);
        lastHit[i] = tick;
        if (current.firstHit < 0) current.firstHit = tick - current.raise;
        current.lastHit = tick - current.raise;
        if (!seal.isAlive()) {
            current.broken++;
            if (current.broken == LastAscension.SEALS) current.allBroken = tick - current.raise;
        }
    }

    /** The nearest seal to attacker {@code i}'s flier that no other attacker is on, else the nearest of all. */
    private RealmSeal nearest(int i, List<RealmSeal> seals) {
        RealmSeal best = null, bestFree = null;
        double d = Double.MAX_VALUE, dFree = Double.MAX_VALUE;
        for (RealmSeal s : seals) {
            double dist = s.getBoundingBox().distanceToSqr(flier[i]);
            boolean taken = false;
            for (int j = 0; j < on.length; j++) taken |= j != i && s.getUUID().equals(on[j]);
            if (dist < d) {
                d = dist;
                best = s;
            }
            if (!taken && dist < dFree) {
                dFree = dist;
                bestFree = s;
            }
        }
        return bestFree != null ? bestFree : best;
    }

    private static Vec3 closest(AABB box, Vec3 p) {
        return new Vec3(Math.clamp(p.x, box.minX, box.maxX), Math.clamp(p.y, box.minY, box.maxY), Math.clamp(p.z, box.minZ, box.maxZ));
    }

    /** One melee hit on a seal through the real damage path, as the bench's on him (BossBench.hit): attack damage plus enchantments. */
    static void hit(RealmSeal seal, ServerPlayer p) {
        DamageSource src = p.damageSources().playerAttack(p);
        float damage = (float) p.getAttributeValue(Attributes.ATTACK_DAMAGE);
        damage = EnchantmentHelper.modifyDamage(p.serverLevel(), p.getMainHandItem(), seal, src, damage);
        seal.hurt(src, damage);
    }

    /** The running Last Ascension's seals are done with (all broken, or its waves past): its line. */
    private void end() {
        if (current == null) return;
        if (current.intact < 0) current.intact = aliveLastStep;
        LOGGER.info(current.line(head));
        current = null;
    }

    /**
     * The blast on an attacker of a fight measured here: what it took from him in his Last Ascension's active part, its two
     * waves (after armor, before absorption). His hazards that linger from before the charge strike in its windup, not
     * counted here.
     */
    @SubscribeEvent
    public static void hurt(LivingDamageEvent.Post e) {
        if (RUNNING.isEmpty() || !(e.getEntity() instanceof ServerPlayer p)) return;
        Entity by = e.getSource().getEntity();
        BenchSeals s = by == null ? null : RUNNING.get(by.getUUID());
        if (s == null || !s.attackers.contains(p)) return;
        BossAttack a = s.k.currentAttack();
        if (a == null || !LastAscension.ID.equals(a.id) || s.k.currentWindow() != BossAttack.Window.ACTIVE || s.charges.isEmpty()) return;
        s.charges.get(s.charges.size() - 1).blast += e.getNewDamage() + e.getReduction(DamageContainer.Reduction.ABSORPTION);
    }

    @Override
    public void done() {
        if (done) return;
        done = true;
        end();
        RUNNING.remove(k.getUUID());
        int raised = charges.size() * LastAscension.SEALS, broken = 0, hits = 0, travel = 0;
        double blast = 0;
        for (Charge c : charges) {
            broken += c.broken;
            hits += c.hits;
            travel += c.travel;
            blast += c.blast;
        }
        LOGGER.info(String.format(Locale.ROOT, "%s %s fight charges=%d raised=%d broken=%d hits=%d travel=%d sealTicks=%d blast=%.1f",
                LOG, head, charges.size(), raised, broken, hits, travel, sealTicks, blast));
    }
}

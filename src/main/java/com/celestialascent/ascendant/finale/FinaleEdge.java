package com.celestialascent.ascendant.finale;

import com.celestialascent.ascendant.FirstAscendant;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.trial.TrialRun;
import com.celestialascent.trial.TrialRuns;
import com.celestialascent.zenith.ZenithArena;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.RelativeMovement;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The soft edge of his aerial arena (decision E), on each of his server ticks once his sky is free on a throne
 * ({@link #tick}): after his AI step, and through his DEATH scene too, where no AI step runs while the run's drop rule
 * goes on (FirstAscendant.tick). One for his whole life, owned by his {@link Finale}: its constructor only stores the
 * host and the form, and nothing here reads the host before his first tick in stage 5.
 */
public final class FinaleEdge {
    /**
     * The soft edge's push back toward C (blocks a tick): the outward part of a flier's speed past the edge becomes at least
     * this much inward, each tick out there ({@link #tick}).
     */
    public static final double EDGE_PUSH = 0.8;
    /** The ticks between two edge lines ("The Zenith ends here") to one player. */
    public static final int EDGE_GAP = 40;
    /**
     * The edge's hold (flat from C): a flier past it is put back onto it on their own radial line, by the server, whatever
     * their client's speed (a rocket's boost outruns the push), well inside the box's 46 where the run drops a player.
     */
    public static final double EDGE_HOLD = 42;
    /**
     * The ceiling's hold outside his ascended form ({@link #ceilingHold}): C + this, 6 under the box's top
     * (ZenithArena.TOP).
     */
    public static final int CEILING_HOLD = ZenithArena.TOP - 6;
    /**
     * The ceiling's hold in his ascended form ({@link #ceilingHold}): C + this, 6 over his flight's ceiling (his feet at
     * most C + 24, FinaleMotion.FLIGHT_CEILING), so 3 under his crown when he flies there (the giant is 9 tall: C + 33).
     * Held there, a flier stays in reach of the moves that strike up his body (the gale's column to his head, the giant
     * grasp's slash up his body): none perches over his crown, out of every move's reach (spec §2.4: fliers are hit as
     * well).
     */
    public static final int ASCENDED_CEILING_HOLD = FinaleMotion.FLIGHT_CEILING + 6;
    /**
     * How far past the box (flat, and over its top) the holds still take a player of his run: a burst of their move
     * packets between two of his ticks (network jitter, a server under 20 ticks a second) can carry a fast flier from the
     * hold past the box's 46 before he sees them, and the run would drop them at that tick's end.
     */
    public static final double RUN_REACH = 16;
    /** How far past a hold a flier may be before it moves them: what a hold leaves of rounding never holds them again. */
    static final double HOLD_SLACK = 1e-4;

    private final FinaleHost host;
    private final Finale finale;
    /** The last edge line each player was told (not saved: a line again after a reload at worst). */
    private final Map<UUID, Long> edgeTold = new HashMap<>();

    FinaleEdge(FinaleHost host, Finale finale) {
        this.host = host;
        this.finale = finale;
    }

    /**
     * One tick of the edge, once his sky is free on a throne. Each player of the arena flying or gliding
     * ({@link FinaleMotion#aloft}) more than ZenithArena.SOFT_EDGE (flat) from C is pushed back on every tick out there:
     * the outward part of their speed becomes {@link #EDGE_PUSH} inward, its tangential and vertical parts kept. Past
     * {@link #EDGE_HOLD} they are held: put back onto that circle on their own radial line, their height, look and gliding
     * kept, by a teleport the server keeps until their client takes it, so neither a rocket's boost nor their latency
     * carries them to the box's 46, where the run drops a player (its step comes at the server tick's end, after his).
     * Above C + {@link #ceilingHold} (C + 30, under his crown: the edge holds only in his ascended form) the same: held
     * there, the upward part of their speed a push down. Each is told "The Zenith ends here" at most once every
     * {@link #EDGE_GAP} ticks. The players of the arena are those in its box
     * ({@link Finale#playersInArena}) and, of his run, those up to {@link #RUN_REACH} past it ({@link #strayRunners}).
     * Spectators, players outside the box and not of his run, and players on the ground (not aloft: on no island out
     * there, the fall rescue has them) are left alone. hurtMarked sends the new speed to a pushed player's client.
     */
    public void tick() {
        if (host.phase() < FirstAscendant.ASCENDED || !finale.skyFree() || !finale.onThrone() || !(host.level() instanceof ServerLevel sl)) return;
        BlockPos c = finale.centre();
        double cx = c.getX() + 0.5, cz = c.getZ() + 0.5, ceiling = c.getY() + ceilingHold();
        long now = sl.getGameTime();
        Component line = null;
        List<Player> players = new ArrayList<>(finale.playersInArena());
        players.addAll(strayRunners(sl, c));
        for (Player p : players) {
            if (!FinaleMotion.aloft(p)) continue;
            double dx = p.getX() - cx, dz = p.getZ() - cz, d = Math.hypot(dx, dz);
            boolean out = d > ZenithArena.SOFT_EDGE, high = p.getY() > ceiling;
            if (!out && !high) continue;
            Vec3 v = p.getDeltaMovement();
            double x = p.getX(), y = p.getY(), z = p.getZ();
            if (out) {
                double ux = dx / d, uz = dz / d, radial = v.x * ux + v.z * uz, by = Math.min(radial, -EDGE_PUSH) - radial;
                v = v.add(ux * by, 0, uz * by);
                if (d > EDGE_HOLD + HOLD_SLACK) {
                    x = cx + ux * EDGE_HOLD;
                    z = cz + uz * EDGE_HOLD;
                }
            }
            if (high) {
                v = new Vec3(v.x, Math.min(v.y, -EDGE_PUSH), v.z);
                y = ceiling;
            }
            p.setDeltaMovement(v);
            p.hurtMarked = true;
            if ((x != p.getX() || y != p.getY() || z != p.getZ()) && p instanceof ServerPlayer sp) hold(sl, sp, x, y, z);
            Long last = edgeTold.get(p.getUUID());
            if (last != null && now - last < EDGE_GAP && now >= last) continue;
            edgeTold.put(p.getUUID(), now);
            if (line == null) line = Component.translatable("message.celestialascent.zenith.edge").withColor(CelestialBoss.accentColor("first_ascendant"));
            p.displayClientMessage(line, true);
        }
    }

    /**
     * The ceiling's hold over C: {@link #ASCENDED_CEILING_HOLD} in his ascended form (stage 5, the form set up and its sky
     * free: the only time {@link #tick} holds anyone), else {@link #CEILING_HOLD} (a knight not yet ascended; with no
     * knight there is no edge). It reads his state as it is, so it may be asked at any time.
     */
    public int ceilingHold() {
        return host.phase() >= FirstAscendant.ASCENDED && finale.ascended() && finale.skyFree() ? ASCENDED_CEILING_HOLD : CEILING_HOLD;
    }

    /**
     * The players of his run (TrialRuns.runLink) past the box, but not past it by more than {@link #RUN_REACH}, flat from
     * C or over its top (none below its floor): in his level, alive, not spectating. Off a run, none: the box alone holds
     * its players.
     */
    private List<Player> strayRunners(ServerLevel sl, BlockPos c) {
        if (TrialRuns.runLink(host.boss()) == null) return List.of(); // off a run: the store is not looked up
        TrialRun run = TrialRuns.get(sl.getServer()).runOf(host.boss());
        if (run == null) return List.of();
        List<Player> out = new ArrayList<>();
        for (UUID id : run.active()) {
            ServerPlayer p = sl.getServer().getPlayerList().getPlayer(id);
            if (p == null || p.level() != sl || !p.isAlive() || p.isSpectator() || ZenithArena.inside(c, p.position())) continue;
            double d = Math.hypot(p.getX() - (c.getX() + 0.5), p.getZ() - (c.getZ() + 0.5));
            if (d <= ZenithArena.BOX_RADIUS + RUN_REACH && p.getY() >= c.getY() - ZenithArena.BOX_BELOW
                    && p.getY() <= c.getY() + ZenithArena.TOP + RUN_REACH) out.add(p);
        }
        return out;
    }

    /**
     * A flier held at the edge: moved to (x, y, z) on the server and on their client, their look as their client has it
     * (the rotation relative, by nothing), where their box fits there; where it does not (a throne built outside the
     * Zenith, terrain at the hold), the push alone. The server takes no move of theirs until their client confirms the
     * teleport. The teleport resets their client's speed, so the speed the edge set is sent right behind it: a held glider
     * keeps it instead of stalling for the tick until hurtMarked would bring it.
     */
    private static void hold(ServerLevel sl, ServerPlayer sp, double x, double y, double z) {
        if (!sl.noCollision(sp, sp.getBoundingBox().move(x - sp.getX(), y - sp.getY(), z - sp.getZ()))) return;
        sp.connection.teleport(x, y, z, sp.getYRot(), sp.getXRot(), EnumSet.of(RelativeMovement.Y_ROT, RelativeMovement.X_ROT));
        sp.connection.send(new ClientboundSetEntityMotionPacket(sp));
    }
}

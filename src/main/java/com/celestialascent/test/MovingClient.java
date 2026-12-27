package com.celestialascent.test;

import com.celestialascent.boss.SafePush;
import com.celestialascent.evolution.perk.BootsPerks;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.network.protocol.game.ServerboundAcceptTeleportationPacket;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * A player with its own game at the other end, for what a movement looks like to the server. The client moves by vanilla's
 * rules (LivingEntity.travel, Entity.move, jumpFromGround), westwards; each of its moves goes through the real
 * {@code handleMovePlayer}, then its connection ticks it (the server's own move, then the tick events), and what the server
 * sends, the motion and the gravity, reaches the client a round trip later. {@code setOnGround} alone shows none of that:
 * the server's own move leaves the ground a tick before the client, and a jump of that tick is none to the server.
 *
 * <p>One {@link #tick} a game tick. Heights are over the ground it starts on, distances past the start's block edge count
 * westwards. It has no walls and no steps, and no push of other entities.
 */
final class MovingClient {
    /** What the server sent: the motion (null: only the gravity), and when the client has it. */
    private record Sent(long due, Vec3 motion, double gravity) {}

    final ServerPlayer p;
    private final GameTestHelper h;
    private final int roundTrip;
    private final double top, z, grip;
    private final List<Sent> sent = new ArrayList<>();
    private final List<ServerboundMovePlayerPacket> packets = new ArrayList<>();

    /** The client's own position (absolute), speed and ground, its keys, and the ticks it has run. */
    double x, y, vx, vy;
    boolean ground = true, walks = true, jumps;
    long t;
    /** Runs before the client's tick, and between its packets and the server's tick (an ability, a boss's push). */
    Consumer<MovingClient> keys = c -> {}, server = c -> {};
    /** Asked after the client's move: whether its packet comes a tick late, together with the next one. */
    Predicate<MovingClient> late = c -> false;

    /** The highest it was over its start, how many hovers the server began, the tick of the last one, and the ticks its client stood still in the air. */
    double apex;
    int hovers, level;
    long hoverAt = -1;
    /** The client's speed across before and after the motion of the hover's start, and its height then. */
    double before, after, hoverHeight;
    private double gravity, serverGravity;

    /** Stands at {@code start} (relative, the feet) on blocks of {@code floor}, {@code roundTrip} ticks from its server. */
    MovingClient(GameTestHelper h, Vec3 start, Block floor, int roundTrip, boolean sprints) {
        this.h = h;
        this.roundTrip = roundTrip;
        p = Bosses2Tests.survivalPlayer(h, start);
        accept();
        Vec3 at = h.absoluteVec(start);
        p.moveTo(at.x, at.y, at.z);
        p.setDeltaMovement(Vec3.ZERO);
        p.setOnGround(true);
        p.setSprinting(sprints);
        p.connection.resetPosition();
        p.hurtMarked = false;
        x = at.x;
        y = top = at.y;
        z = at.z;
        grip = floor.getFriction();
        vy = -SafePush.GRAVITY * SafePush.VERTICAL_DRAG; // as one that has stood there
        gravity = serverGravity = p.getAttributeValue(Attributes.GRAVITY);
    }

    /** Confirms a teleport the server waits for (its number is the server's own secret: any of the first few). */
    private void accept() {
        for (int id = 0; id < 8; id++) p.connection.handleAcceptTeleportPacket(new ServerboundAcceptTeleportationPacket(id));
    }

    /** Its height over its start. */
    double height() {
        return y - top;
    }

    /** Whether its box has left the blocks from the relative {@code edge} eastwards. */
    boolean past(double edge) {
        return x + p.getBbWidth() / 2 < h.absoluteVec(new Vec3(edge, 0, 0)).x;
    }

    /** The server puts it at {@code to} (relative); its client stands still there once it knows. */
    void teleport(Vec3 to) {
        Vec3 at = h.absoluteVec(to);
        p.teleportTo(at.x, at.y, at.z);
        x = at.x;
        y = at.y;
        vx = vy = 0;
        ground = false;
        accept();
    }

    /**
     * The push the server has set reaches the client, with the gravity it has now; {@code sooner}: it went out before the
     * player's own tick (a packet's answer does, and what the scheduler set after the last tick).
     */
    void send(int sooner) {
        serverGravity = p.getAttributeValue(Attributes.GRAVITY);
        if (p.hurtMarked) sent.add(new Sent(t + roundTrip - sooner, p.getDeltaMovement(), serverGravity));
        p.hurtMarked = false;
    }

    /**
     * A blow whose motion the server sends on its own, inside the call, and takes back from the player (Player.attack at a
     * player): the client has it as an answer's.
     */
    void struck(Runnable blow) {
        p.connection.resumeFlushing(); // the server holds a tick's packets back until its end
        Queue<Object> out = ((EmbeddedChannel) p.connection.getConnection().channel()).outboundMessages();
        out.clear();
        blow.run();
        double g = serverGravity = p.getAttributeValue(Attributes.GRAVITY);
        for (Object o : out) {
            if (o instanceof ClientboundSetEntityMotionPacket m && m.getId() == p.getId()) sent.add(new Sent(t + roundTrip - 1, new Vec3(m.getXa(), m.getYa(), m.getZa()), g));
        }
    }

    /** One tick: the client's, its packets, the server's. */
    void tick() {
        while (!sent.isEmpty() && sent.getFirst().due <= t) {
            Sent s = sent.removeFirst();
            if (s.gravity == 0 && gravity != 0) {
                before = vx;
                after = s.motion == null ? vx : s.motion.x;
                hoverHeight = height();
            }
            if (s.motion != null) {
                vx = s.motion.x;
                vy = s.motion.y;
            }
            gravity = s.gravity;
        }
        keys.accept(this);
        double from = y;
        move();
        if (!ground && Math.abs(y - from) < 1e-9) level++;
        apex = Math.max(apex, height());
        packets.add(new ServerboundMovePlayerPacket.Pos(x, y, z, ground));
        if (!late.test(this)) {
            packets.forEach(p.connection::handleMovePlayer);
            packets.clear();
        }
        server.accept(this);
        p.connection.tick();
        double now = p.getAttributeValue(Attributes.GRAVITY);
        if (now == 0 && serverGravity != 0) {
            hovers++;
            hoverAt = t;
        }
        boolean changed = now != serverGravity;
        serverGravity = now;
        if (p.hurtMarked) send(0);
        else if (changed) sent.add(new Sent(t + roundTrip, null, now));
        t++;
    }

    /** The client's own tick, as LivingEntity.aiStep, travel and Entity.move have it for a player who holds the walking key. */
    private void move() {
        double drag = (ground ? BootsPerks.friction(p, (float) grip) : 1F) * 0.91F;
        if (jumps && ground) {
            vy = p.getAttributeValue(Attributes.JUMP_STRENGTH);
            if (p.isSprinting()) vx -= 0.2;
        }
        jumps = false;
        if (Math.abs(vx) < 0.003) vx = 0;
        if (Math.abs(vy) < 0.003) vy = 0;
        double sprint = p.isSprinting() ? 1.3 : 1;
        if (walks) vx -= 0.98 * sprint * (ground ? 0.1 * 0.216 / Math.pow(BootsPerks.friction(p, (float) grip), 3) : 0.02);
        if (h.getLevel().getBlockState(BlockPos.containing(x, y, z)).is(BlockTags.CLIMBABLE)) {
            vx = Math.clamp(vx, -0.15, 0.15);
            vy = Math.max(vy, -0.15);
        }
        double pull = vy <= 0 && p.hasEffect(MobEffects.SLOW_FALLING) ? Math.min(gravity, SafePush.SLOW_FALLING_GRAVITY) : gravity;
        double half = p.getBbWidth() / 2;
        Vec3 want = new Vec3(vx, vy, 0);
        Vec3 way = Entity.collideBoundingBox(p, want, new AABB(x - half, y, z - half, x + half, y + p.getBbHeight(), z + half), h.getLevel(), List.of());
        ground = way.y != want.y && want.y < 0;
        x += way.x;
        y += way.y;
        vx = way.x == want.x ? vx * drag : 0;
        vy = ((way.y == want.y ? vy : 0) - pull) * 0.98;
    }
}

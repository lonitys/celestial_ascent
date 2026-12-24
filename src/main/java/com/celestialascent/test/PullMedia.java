package com.celestialascent.test;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Victims of a boss's pull away from plain land (the Empire lane's black hole and gravity well, trap 10 and
 * {@code SafePush.walkablePull}): a player walking out on packed ice, one walking out in the air (a sprint-jump's flight,
 * held), and a pig in a pool of water. Test players have no physics, so a walker is modelled as trap 10 says: each tick
 * the server's velocity is the pull it was just given plus the velocity before, times its medium's drag (vanilla's
 * {@code LivingEntity.travel}), and the walker adds one tick of its own push in that medium. The pig swims for real (a
 * mob's travel in water is that same recursion), so its settled speed is measured. The values are to be confirmed by hand
 * in a real client.
 */
final class PullMedia {
    /** Drag a tick across: land (0.6 x 0.91), packed ice (0.98 x 0.91), the air, water. */
    static final double LAND = 0.6F * 0.91F, ICE = 0.98F * 0.91F, AIR = 0.91F, WATER = 0.8F;
    /** A player's own push a tick walking forward: on land, on packed ice (0.216 / 0.98^3 of it), in the air, in water. */
    static final double WALK = 0.1 * 0.98F, WALK_ICE = 0.1 * 0.98F * (0.21600002F / (0.98F * 0.98F * 0.98F)), AIR_PUSH = 0.02F * 0.98F,
            WATER_PUSH = 0.02F * 0.98F;
    /**
     * A sprinting player's own push a tick: on packed ice (movement speed 0.13 for 0.1), in the air (vanilla's
     * {@code Player.getFlyingSpeed}: 0.026 for 0.02, a sprint-jump's flight).
     */
    static final double SPRINT_ICE = WALK_ICE * 1.3F, AIR_SPRINT = 0.025999999F * 0.98F;

    private final GameTestHelper h;
    private final Map<BlockPos, BlockState> before = new LinkedHashMap<>();
    private final List<Pig> pigs = new ArrayList<>();
    private final List<ServerPlayer> players = new ArrayList<>();
    final List<Walker> walkers = new ArrayList<>();

    PullMedia(GameTestHelper h) {
        this.h = h;
    }

    private void set(BlockPos rel, Block block) {
        before.putIfAbsent(rel, h.getBlockState(rel));
        h.setBlock(rel, block);
    }

    /** One walker: a player, its medium's drag and own push, the server's velocity (x, z), and how close it came. */
    static final class Walker {
        final ServerPlayer p;
        final String where;
        final double drag, own;
        final boolean onGround;
        double ux, uz, closest = Double.MAX_VALUE, settled;

        Walker(ServerPlayer p, String where, double drag, double own, boolean onGround) {
            this.p = p;
            this.where = where;
            this.drag = drag;
            this.own = own;
            this.onGround = onGround;
        }

        /** One tick of trap 10's model round the pull's centre {@code c}: the pull it got, the drag, its own push out. */
        void tick(Vec3 c) {
            Vec3 push = p.getDeltaMovement();   // what the boss pulled since the last tick (zeroed below)
            ux = (ux + push.x) * drag;
            uz = (uz + push.z) * drag;
            settled = Math.hypot(ux, uz);
            Vec3 out = new Vec3(p.getX() - c.x, 0, p.getZ() - c.z).normalize();
            p.teleportTo(p.getX() + ux + out.x * own, p.getY(), p.getZ() + uz + out.z * own);
            p.setDeltaMovement(Vec3.ZERO);
            p.setOnGround(onGround);
            closest = Math.min(closest, Math.hypot(p.getX() - c.x, p.getZ() - c.z));
        }
    }

    /**
     * A survival player walking out on packed ice: the floor (y 1) under it turned to packed ice from x0 to x1 and z0 to
     * z1 (relative), the player on it, on the ground.
     */
    Walker iceWalker(Vec3 rel, int x0, int x1, int z0, int z1) {
        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) set(new BlockPos(x, 1, z), Blocks.PACKED_ICE);
        }
        return walker(rel, "on ice", ICE, WALK_ICE, true);
    }

    /** A survival player walking out in the air (off the ground, as through a sprint-jump), its flight's push. */
    Walker airWalker(Vec3 rel) {
        return walker(rel, "in the air", AIR, AIR_PUSH, false);
    }

    /** {@link #iceWalker} sprinting out ({@link #SPRINT_ICE}), the player sprinting. */
    Walker iceSprinter(Vec3 rel, int x0, int x1, int z0, int z1) {
        return sprinter(iceWalker(rel, x0, x1, z0, z1), "sprinting on ice", SPRINT_ICE);
    }

    /** {@link #airWalker} sprinting out ({@link #AIR_SPRINT}: a sprint-jump), the player sprinting. */
    Walker airSprinter(Vec3 rel) {
        return sprinter(airWalker(rel), "sprinting in the air", AIR_SPRINT);
    }

    /** The walker {@code w} as a sprinter: the same player and drag, sprinting, with the sprint's own push. */
    private Walker sprinter(Walker w, String where, double own) {
        walkers.remove(w);
        w.p.setSprinting(true);
        Walker s = new Walker(w.p, where, w.drag, own, w.onGround);
        walkers.add(s);
        return s;
    }

    /** A survival player walking out on the floor (stone), or standing still there ({@code own} 0). */
    Walker landWalker(Vec3 rel, double own) {
        return walker(rel, own > 0 ? "on land" : "standing on land", LAND, own, true);
    }

    private Walker walker(Vec3 rel, String where, double drag, double own, boolean onGround) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, rel);
        p.setOnGround(onGround);
        players.add(p);
        Walker w = new Walker(p, where, drag, own, onGround);
        walkers.add(w);
        return w;
    }

    /**
     * A pig without free will in a 5 by 5 pool of water on the floor (walls round it), its middle at x, z (relative): it
     * swims as a mob does, its speed across kept 0.8 a tick.
     */
    Pig waterPig(int x, int z) {
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                boolean wall = Math.abs(dx) == 3 || Math.abs(dz) == 3;
                set(new BlockPos(x + dx, 2, z + dz), wall ? Blocks.STONE : Blocks.WATER);
                if (wall) set(new BlockPos(x + dx, 3, z + dz), Blocks.STONE);
            }
        }
        Pig pig = h.spawnWithNoFreeWill(EntityType.PIG, new Vec3(x + 0.5, 2.1, z + 0.5));
        pigs.add(pig);
        return pig;
    }

    /** Ticks every walker round the pull's centre (call it each test tick while the pull runs). */
    void tick(Vec3 c) {
        for (Walker w : walkers) w.tick(c);
    }

    void cleanUp() {
        pigs.forEach(Pig::discard);
        players.forEach(p -> h.getLevel().getServer().getPlayerList().remove(p));
        List<Map.Entry<BlockPos, BlockState>> blocks = new ArrayList<>(before.entrySet());
        for (int i = blocks.size() - 1; i >= 0; i--) h.setBlock(blocks.get(i).getKey(), blocks.get(i).getValue());
    }
}

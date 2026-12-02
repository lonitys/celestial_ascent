package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.difficulty.BossReference;
import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.locks.LockSupport;
import java.util.function.Consumer;

/**
 * The fight bench (B1 spec §4): one boss fight measured the same way every time, on 2.0 and (copied into a temporary
 * worktree, plan Task 22) on 1.1.0. What differs between the versions is in {@link BenchCompat}; this file, {@link BenchGear},
 * {@link BenchTests} and {@link BossReference} use only what both have.
 * <ul>
 *   <li>Attackers: survival test players with the boss's reference gear ({@link BossReference}), kept at fixed spots round
 *       the boss. The boss's attacks go through their real path onto them; every tick they are made whole again (health,
 *       {@link #SOAK} absorption, no effects, fire or frost: a mock player never ticks an effect away, and a minion's
 *       Weakness would cut their damage for good). Their max health stays a player's: the gear scaling reads it. Each hits
 *       through the real damage path, {@code boss.hurt} with a player attack for its attack damage plus its enchantment
 *       damage, every {@code ceil(20 / attack speed)} ticks whenever the boss can be hurt (ideal uptime), their swings
 *       spread evenly. The boss's hurt immunity (10 ticks) applies to them all together, as it does to real players.</li>
 *   <li>Chores ({@link BenchCompat#chores}): what a group breaks or kills in a real fight, done by a helper
 *       {@link #REACTION} ticks after it appears, without costing the attackers time.</li>
 *   <li>Recorded: the fight length in ticks the boss could be hurt (scenes and transitions left out: the safety net's
 *       target length is in these ticks), the total ticks, the most adds alive at once, whether it ended; and what
 *       BenchCompat reads of the boss (none in 1.1.0): its staggers, what the safety net held back in shares of max health
 *       (all of it, and while the boss was staggered), the net's shimmers, the gear scaling's multipliers at the end.</li>
 * </ul>
 */
public final class BossBench {
    private BossBench() {}

    /** Every bench batch starts with this; TestFilter runs them only with -Pbench. */
    public static final String BATCH_PREFIX = "bench_";
    public static final String LOG = "[Bench]";
    /** Ticks a chore waits for its helper (an add to kill, a crystal to break). */
    public static final int REACTION = 100;
    /** The longest fight the bench waits for. */
    public static final int MAX_TICKS = 36_000;
    /** Where the boss stands, and how far from its feet the attackers stand. */
    static final BlockPos AT = new BlockPos(8, 2, 8);
    static final double RING = 3.5;
    /**
     * Absorption the attackers get back every tick (the attribute's top), so no hit kills them. Absorption, not max health:
     * the gear score counts max health, and an attacker with more of it than the reference would raise the boss's damage.
     */
    static final float SOAK = 2048;
    /**
     * Chunks round the boss's chunk that tick for the fight ({@link #tickArea}): 4, so 64 to 79 blocks every way, beyond its
     * home leash (48 blocks) and what stands round it there.
     */
    static final int CHUNKS = 4;

    /**
     * The 1.1.0 baseline (plan Task 22): fight ticks at reference gear by "boss_players". A Standard fight of the 2.0 bench
     * with an entry must land within ±20 % of it (spec §4, BenchTests.check).
     */
    public static final Map<String, Integer> BASELINE_110 = Map.of();

    /**
     * One fight's numbers ({@link #line}). {@code netHeld} and {@code netHeldStaggered} are shares of the boss's max health
     * (0.01 is 1 %); {@code gearHealth} and {@code gearDamage} the gear scaling's multipliers when the fight ended.
     */
    public record Result(String boss, String preset, int players, int fightTicks, int totalTicks, int maxAdds, boolean finished,
                         int staggers, double netHeld, double netHeldStaggered, int shimmers, double gearHealth, double gearDamage) {
        public String line() {
            return LOG + " version=" + BenchCompat.VERSION + " boss=" + boss + " preset=" + preset + " players=" + players
                    + " fightTicks=" + fightTicks + " totalTicks=" + totalTicks + " maxAdds=" + maxAdds + " finished=" + finished
                    + String.format(Locale.ROOT, " staggers=%d netHeld=%.4f netHeldStaggered=%.4f shimmers=%d gearH=%.2f gearD=%.2f",
                    staggers, netHeld, netHeldStaggered, shimmers, gearHealth, gearDamage);
        }
    }

    /** One fight, set up on this tick; {@code done} gets the result once the boss dies or MAX_TICKS have passed. */
    public static void fight(GameTestHelper h, String bossId, String preset, int players, Consumer<Result> done) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        BossReference.Row row = BossReference.row(bossId);
        EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, bossId));
        CelestialBoss boss = (CelestialBoss) h.spawn(type, AT);
        Runnable release = tickArea(h, boss.blockPosition(), CHUNKS);
        List<ServerPlayer> attackers = new ArrayList<>();
        List<Vec3> offsets = new ArrayList<>();
        for (int i = 0; i < players; i++) {
            double a = Math.PI * 2 * i / players;
            Vec3 off = new Vec3(Math.cos(a) * RING, 0, Math.sin(a) * RING);
            ServerPlayer p = player(h, boss.position().add(off));
            p.getAttribute(Attributes.MAX_ABSORPTION).setBaseValue(SOAK);
            BenchGear.equip(p, row);
            restore(p);
            attackers.add(p);
            offsets.add(off);
        }
        // After the attackers stand, so the boss's first scaling counts them and their gear.
        BenchCompat.prepare(boss, preset);
        int interval = (int) Math.ceil(20 / attackers.get(0).getAttributeValue(Attributes.ATTACK_SPEED));
        int[] ticks = {0, 0, 0, 0}; // total, fight, most adds, staggers
        double[] held = {0, 0}; // the net's total at the last look, held back while staggered
        boolean[] state = {false, false}; // over, staggered at the last look
        h.onEachTick(() -> {
            if (state[0]) return;
            if (!boss.isAlive() || boss.isDeadOrDying() || ticks[0] >= MAX_TICKS) {
                state[0] = true;
                Result r = new Result(bossId, preset, players, ticks[1], ticks[0], ticks[2], boss.isDeadOrDying(), ticks[3],
                        BenchCompat.netHeld(boss), held[1], BenchCompat.shimmers(boss), BenchCompat.gearHealth(boss),
                        BenchCompat.gearDamage(boss));
                BenchCompat.done(boss);
                boss.discard();
                for (ServerPlayer p : attackers) h.getLevel().getServer().getPlayerList().remove(p);
                CoreTests.clearWeather(h.getLevel());
                release.run();
                done.accept(r);
                return;
            }
            ticks[0]++;
            for (int i = 0; i < attackers.size(); i++) {
                ServerPlayer p = attackers.get(i);
                Vec3 to = boss.position().add(offsets.get(i));
                p.teleportTo(to.x, to.y, to.z);
                p.setDeltaMovement(Vec3.ZERO);
                restore(p);
            }
            BenchCompat.chores(boss, ticks[0]);
            ticks[2] = Math.max(ticks[2], BenchCompat.adds(boss));
            if (BenchCompat.canBeHurt(boss)) {
                ticks[1]++;
                for (int i = 0; i < attackers.size(); i++) {
                    if ((ticks[1] + i * interval / attackers.size()) % interval == 0) hit(boss, attackers.get(i));
                }
            }
            // Staggers, and what the net held back since the last look while the boss is staggered.
            boolean staggered = BenchCompat.staggered(boss);
            double net = BenchCompat.netHeld(boss);
            if (staggered) held[1] += net - held[0];
            held[0] = net;
            if (staggered && !state[1]) ticks[3]++;
            state[1] = staggered;
        });
    }

    /**
     * Forces the chunks within {@code radius} chunks of {@code at} that are not forced yet, and waits (on the server thread,
     * running the chunk system's tasks, 10 s at most) until all of them tick entities: the GameTest grid forces only the
     * floor's chunks, and a boss that walks off them stops (its AI, its hurt immunity running out), as do the attackers
     * that follow it. The area is the fight's ground for FailedTestCleanup too ({@link BenchCompat#holdGround}). Vanilla
     * calls only, the same in 1.1.0. Returns what puts the chunks back.
     */
    static Runnable tickArea(GameTestHelper h, BlockPos at, int radius) {
        ServerLevel level = h.getLevel();
        ChunkPos mid = new ChunkPos(at);
        BenchCompat.holdGround(h, new AABB((mid.x - radius) << 4, at.getY() - 64, (mid.z - radius) << 4,
                (mid.x + radius + 1) << 4, at.getY() + 64, (mid.z + radius + 1) << 4));
        List<ChunkPos> forced = new ArrayList<>();
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                ChunkPos c = new ChunkPos(mid.x + dx, mid.z + dz);
                if (level.getForcedChunks().contains(c.toLong())) continue;
                level.setChunkForced(c.x, c.z, true);
                forced.add(c);
            }
        }
        long until = Util.getMillis() + 10_000;
        while (Util.getMillis() < until && !allTick(level, mid, radius)) {
            if (!level.getChunkSource().pollTask()) LockSupport.parkNanos(100_000L);
        }
        return () -> {
            for (ChunkPos c : forced) level.setChunkForced(c.x, c.z, false);
        };
    }

    private static boolean allTick(ServerLevel level, ChunkPos mid, int radius) {
        for (int x = mid.x - radius; x <= mid.x + radius; x++) {
            for (int z = mid.z - radius; z <= mid.z + radius; z++) {
                if (!level.isPositionEntityTicking(new BlockPos(x << 4, 0, z << 4))) return false;
            }
        }
        return true;
    }

    /**
     * An attacker made whole: full health and absorption, no effects, fire or frost. Packets sent to it are dropped (its
     * test connection keeps every one, which a long fight would pile up).
     */
    static void restore(ServerPlayer p) {
        p.removeAllEffects();
        p.setHealth(p.getMaxHealth());
        p.setAbsorptionAmount(SOAK);
        p.clearFire();
        p.setTicksFrozen(0);
        if (p.connection.getConnection().channel() instanceof EmbeddedChannel channel) channel.outboundMessages().clear();
    }

    /** One melee hit through the real damage path: the attack damage plus the enchantment damage, as Player.attack. */
    static void hit(CelestialBoss boss, ServerPlayer p) {
        DamageSource src = p.damageSources().playerAttack(p);
        float damage = (float) p.getAttributeValue(Attributes.ATTACK_DAMAGE);
        damage = EnchantmentHelper.modifyDamage(p.serverLevel(), p.getMainHandItem(), boss, src, damage);
        boss.hurt(src, damage);
    }

    /** A survival test player at an absolute position, built the same way in both versions. */
    static ServerPlayer player(GameTestHelper h, Vec3 at) {
        var server = h.getLevel().getServer();
        CommonListenerCookie cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), "bench"), false);
        ServerPlayer p = new ServerPlayer(server, h.getLevel(), cookie.gameProfile(), cookie.clientInformation());
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        server.getPlayerList().placeNewPlayer(connection, p, cookie);
        p.setGameMode(GameType.SURVIVAL);
        p.moveTo(at.x, at.y, at.z);
        return p;
    }
}

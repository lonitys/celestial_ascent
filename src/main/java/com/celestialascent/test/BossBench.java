package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.difficulty.BossReference;
import com.mojang.authlib.GameProfile;
import com.mojang.logging.LogUtils;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestInfo;
import net.minecraft.gametest.framework.GameTestListener;
import net.minecraft.gametest.framework.GameTestRunner;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityEvent;
import net.neoforged.neoforge.event.entity.living.LivingHealEvent;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.locks.LockSupport;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/**
 * The fight bench (B1 spec §4): one boss fight measured the same way every time, on 2.0 and (copied into a temporary
 * worktree) on 1.1.0. What differs between the versions is in {@link BenchCompat}; this file, {@link BenchGear},
 * {@link BenchTests} and {@link BossReference} use only what both have.
 * <p>
 * <b>The model.</b> The attackers are survival test players with the boss's reference gear ({@link BossReference}). Each
 * swings at full strength as soon as vanilla allows it ({@link #fullStrengthTicks}: 12 ticks at an attack speed of
 * exactly 1.6; 13 for a real sword, whose float modifier -2.4F leaves the attribute just under 1.6, so its swing at 12
 * ticks falls a ten-millionth short of full strength, which the bench counts strictly and real play does not notice), and a
 * swing lands whenever the boss's hurt immunity allows a full hit (its {@code invulnerableTime} at 10 or below, as
 * {@code LivingEntity.hurt} has it): of the attackers ready then, the next in turn swings (round-robin), one hit a tick.
 * So one attacker is bound by its weapon (a sword's hit every 13 ticks on the bench, every 12 in real play), a group by
 * the boss's immunity (a hit every 10 ticks, 2 a second, the gear score's cap), and nobody swings into the immunity for
 * nothing. Hits go through the real damage
 * path ({@code boss.hurt} with a player attack, for the attack damage plus the enchantment damage, as Player.attack) and
 * only while the boss can be hurt (ideal uptime: no walking, no dodging, scenes and transitions left out). Critical hits
 * and sweeps are left out. The bias is the same in both versions.
 * <p>
 * <b>Where they stand.</b> In a ring round the boss, {@code bbWidth / 2 + 2} blocks from its feet: inside the distance at
 * which its chase stops ({@code 2.5 + bbWidth / 2}, both versions), so it never walks after them, and within its reach.
 * The ring turns with the boss: attacker 0 stands between it and where it spawned, so a lunge at it heads back into the
 * arena. The boss's attacks go through their real path onto them; every tick they are made whole again ({@link #restore}:
 * health, {@link #SOAK} absorption, no effects, fire or frost, since a mock player never ticks an effect away and a
 * minion's Weakness would cut their damage for good). Their max health stays a player's: the gear score reads it.
 * <p>
 * <b>Chores</b> ({@link BenchCompat#chores}): what a group breaks or kills in a real fight, done by a helper
 * {@link #REACTION} ticks after it appears, without costing the attackers time. What a group must break with its own
 * swings in a fixed window, the First Ascendant's realm seals, is no chore: while they stand, the attackers' swings go
 * to them instead of the boss ({@link BenchCompat#side}, BenchSeals: the weapon's cadence and the flight between them),
 * in ticks that count as fight ticks. Every other boss has no such targets.
 * <p>
 * <b>Runs.</b> A test fights {@link #runs} times in a row (5, 49 for bosses with random heals), each with a fresh boss
 * and fresh attackers on swept ground ({@link Arena}), and the median fight length counts ({@link Median}): random
 * repairs, drones and crystals make single fights vary by up to a third.
 * <p>
 * <b>Seeded</b>: each fight has a seed ({@link #seed}); the boss's own random gets it, every other
 * entity made in the level during the fight gets one derived from it in the order they are made ({@link #constructed}),
 * every fight starts on the same phase of the game clock ({@link #PHASE}) and the sun stands still at noon
 * ({@link #DAY_TIME}). A rerun after the same tests repeats nearly every fight to the tick (the Herald's and the Void
 * Sovereign's move by a few ticks). After other tests, the Standard solo fights of six bosses still repeat to the tick
 * and the Astral Seraph's all but one; the Sun Herald's, the Void Sovereign's and the Ender Colossus's vary by up to
 * 26, 39 and 2869 ticks a fight, their medians by 0.55 % at most; other presets vary too (the Colossus at 4 players
 * under Relaxed by up to 3390 ticks a fight). What still varies is not known. The balance pass found the entities' UUIDs
 * are not it (seeded, the Void Sovereign's and the Colossus's 4-player fights still varied), nor the boss's own random
 * (two same-seed fights draw the same until an event lands a tick later in one), and what ran before in the same
 * server matters (BALANCE.md, "After the balance pass"). So the numbers that count come from one full bench run, and a
 * target's rounding to 20 ticks can land one step apart on a rerun, harmless against the ±10 % pin, the ±20 %
 * comparison of the solo fights and the 4-player band (BenchTests.check: Standard at 4 players within x1.10 to x1.50 of
 * the solo fight of the same run, since the user's decision of 2026-12-04).
 * <p>
 * <b>Recorded</b> per fight ({@link Result}): the fight length in ticks the boss could be hurt (the safety net's target
 * length is in these ticks), the total ticks, the most adds alive at once, whether it ended, the boss's farthest
 * distance from its spawn, its health left and what it healed (shares of max health, every heal through
 * {@code LivingEntity.heal}); and what BenchCompat reads of the boss (none in 1.1.0): its staggers, what the safety net
 * held back in shares of max health (all of it, and while the boss was staggered), the net's shimmers, the gear
 * scaling's multipliers at the end.
 */
@EventBusSubscriber(modid = CelestialAscent.MODID)
public final class BossBench {
    private BossBench() {}

    private static final Logger LOGGER = LogUtils.getLogger();

    /** Every bench batch starts with this; TestFilter runs them only with -Pbench. */
    public static final String BATCH_PREFIX = "bench_";
    public static final String LOG = "[Bench]";
    public static final String LOG_MEDIAN = "[BenchMedian]";
    /** Ticks a chore waits for its helper (an add to kill, a crystal to break). */
    public static final int REACTION = 100;
    /** The longest fight the bench waits for. */
    public static final int MAX_TICKS = 36_000;
    /** Fights per test; the median counts ({@link #runs}). */
    public static final int RUNS = 5;
    /**
     * Bosses that need more fights: their heals come at random (the Sentinel Construct's self-repair, the Astral
     * Seraph's choir, the Ender Colossus's crystals), so their fights fall into clusters by how many heals came. 49
     * fights (each seeded, {@link #seed}) are a sample representative enough that the median is the game's, and steady
     * for the ±20 % comparison with 1.1.0.
     */
    public static final Map<String, Integer> RUNS_BY_BOSS = Map.of("sentinel_construct", 49, "astral_seraph", 49,
            "ender_colossus", 49);
    /** Ticks between two fights of a test (at least: each starts on the game clock's {@link #PHASE}). */
    static final int GAP = 20;
    /** Every fight starts when the game time is a multiple of this ({@link #aligned}). */
    static final int PHASE = 40;
    /**
     * The time of day of every fight, held every tick: noon. Mobs that stroll at random weigh where they go by the
     * light ({@code Monster.getWalkTargetValue}), and a running clock would bring night into some fights and not
     * others.
     */
    static final long DAY_TIME = 6000;
    /** How many fights a test of this boss runs: {@link #RUNS_BY_BOSS}, else {@link #RUNS}. */
    public static int runs(String bossId) {
        return RUNS_BY_BOSS.getOrDefault(bossId, RUNS);
    }

    /**
     * A test's timeout: {@code runs} fights of at most {@link #MAX_TICKS}, the gaps between them (each up to
     * {@link #PHASE} longer for the clock's phase), and a margin.
     */
    public static int timeout(int runs) {
        return runs * (MAX_TICKS + GAP + PHASE + 1) + 400;
    }
    /** Where the boss spawns (relative to the test). */
    static final BlockPos AT = new BlockPos(8, 2, 8);
    /** How much farther than its half width from the boss's feet the attackers stand (its chase stops at 2.5). */
    static final double RING = 2.0;

    /** Where the attackers stand from the boss's feet: {@link #RING} beyond its half width now (a growing boss: its ring grows). */
    static double ring(CelestialBoss boss) {
        return boss.getBbWidth() / 2 + RING;
    }

    /**
     * Absorption the attackers get back every tick (the attribute's top), so no hit kills them. Absorption, not max health:
     * the gear score counts max health, and an attacker with more of it than the reference would raise the boss's damage.
     */
    static final float SOAK = 2048;
    /**
     * Chunks round the spawn's chunk that tick for the fight ({@link Arena}): 4, so 64 to 79 blocks every way, beyond a
     * boss's home leash (48 blocks) and what stands round it there.
     */
    static final int CHUNKS = 4;
    /** The boss's hurt immunity at or below which a full hit lands (LivingEntity.hurt: above 10 only what exceeds the last hit). */
    static final int IMMUNE_ABOVE = 10;

    /**
     * The 1.1.0 baseline: median fight ticks at reference gear by "boss_players", measured at 56f46e07
     * (BALANCE.md, "1.1.0 baseline"). A Standard solo median of the 2.0 bench must land within ±20 % of its entry (spec
     * §4, BenchTests.check). The 4-player entries are kept for information only: since the user's decision of 2026-12-04
     * a boss gets +20 % health per extra player under Standard, not 1.1.0's +50 %, so a 4-player fight is held to its own
     * solo fight instead (BenchTests.GROUP_LOW to GROUP_HIGH). The Astral Seraph's solo entry is the mean of two runs (its
     * medians differed by 5.6 %); its 4-player fight did not end in 1.1.0 either (its choir), so it has no entry.
     */
    public static final Map<String, Integer> BASELINE_110 = Map.ofEntries(
            Map.entry("frost_titan_1", 861), Map.entry("frost_titan_4", 1683),
            Map.entry("tide_titan_1", 965), Map.entry("tide_titan_4", 1933),
            Map.entry("storm_titan_1", 835), Map.entry("storm_titan_4", 1713),
            Map.entry("magma_titan_1", 1615), Map.entry("magma_titan_4", 3503),
            Map.entry("sentinel_construct_1", 627), Map.entry("sentinel_construct_4", 1233),
            Map.entry("ender_colossus_1", 3158), Map.entry("ender_colossus_4", 7543),
            Map.entry("astral_seraph_1", 2610),
            Map.entry("nebula_leviathan_1", 2824), Map.entry("nebula_leviathan_4", 7133),
            Map.entry("sun_herald_1", 4826), Map.entry("sun_herald_4", 10233),
            Map.entry("void_sovereign_1", 9259), Map.entry("void_sovereign_4", 17833));

    /**
     * One fight's numbers ({@link #line}). {@code netHeld}, {@code netHeldStaggered}, {@code hpLeft} and {@code healed} are
     * shares of the boss's max health (0.01 is 1 %); {@code gearHealth} and {@code gearDamage} the gear scaling's
     * multipliers when the fight ended; {@code maxDrift} the boss's farthest horizontal distance from its spawn, in blocks.
     */
    public record Result(String boss, String preset, int players, int run, int fightTicks, int totalTicks, int maxAdds,
                         boolean finished, int staggers, double netHeld, double netHeldStaggered, int shimmers, double gearHealth,
                         double gearDamage, double maxDrift, double hpLeft, double healed) {
        public String line() {
            return LOG + " version=" + BenchCompat.VERSION + " boss=" + boss + " preset=" + preset + " players=" + players
                    + " run=" + run + " fightTicks=" + fightTicks + " totalTicks=" + totalTicks + " maxAdds=" + maxAdds
                    + " finished=" + finished + String.format(Locale.ROOT,
                    " staggers=%d netHeld=%.4f netHeldStaggered=%.4f shimmers=%d gearH=%.2f gearD=%.2f maxDrift=%.1f hpLeft=%.4f healed=%.4f",
                    staggers, netHeld, netHeldStaggered, shimmers, gearHealth, gearDamage, maxDrift, hpLeft, healed);
        }
    }

    /**
     * A test's fights ({@link #line}): {@code requested} were asked for; {@code runs} holds those fought, which stop at the
     * first that did not end. {@link #fightTicks} is the median of their fight lengths.
     */
    public record Median(String boss, String preset, int players, int requested, List<Result> runs) {
        public int fightTicks() {
            return median(runs.stream().mapToInt(Result::fightTicks).toArray());
        }

        public int minTicks() {
            return runs.stream().mapToInt(Result::fightTicks).min().orElse(0);
        }

        public int maxTicks() {
            return runs.stream().mapToInt(Result::fightTicks).max().orElse(0);
        }

        /** Whether every fight asked for was fought and ended. */
        public boolean finished() {
            return runs.size() == requested && runs.stream().allMatch(Result::finished);
        }

        public String line() {
            return LOG_MEDIAN + " version=" + BenchCompat.VERSION + " boss=" + boss + " preset=" + preset + " players=" + players
                    + " runs=" + runs.size() + "/" + requested + " fightTicks=" + fightTicks() + " min=" + minTicks()
                    + " max=" + maxTicks() + " finished=" + finished();
        }
    }

    /**
     * The seed of one fight: its boss's own random gets it ({@code Entity.getRandom()}, which picks its attacks and
     * places what they place), every entity made during the fight one derived from it ({@link #constructed}). A fight's
     * seeds are the same in every run and in both versions; how far the fight itself repeats, the class says (Seeded).
     */
    static long seed(String bossId, String preset, int players, int run) {
        return mix(Objects.hash(bossId, preset, players, run));
    }

    /**
     * SplitMix64's finalizer: spreads a hash over all 64 bits. The fights of a test differ only in their number, and
     * vanilla's legacy random gives nearly the same first draws for neighbouring seeds.
     */
    static long mix(long z) {
        z += 0x9E3779B97F4A7C15L;
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }

    /** The median of some values (the upper one of the middle two for an even count; 0 for none). */
    static int median(int[] values) {
        if (values.length == 0) return 0;
        int[] sorted = values.clone();
        Arrays.sort(sorted);
        return sorted[sorted.length / 2];
    }

    /**
     * Vanilla's shortest gap between two full-strength swings at this attack speed: the attack strength ticker counts the
     * player's ticks from its last swing (Player.tick), and Player.attack hits at full strength once
     * {@code getAttackStrengthScale(0.5f)} reaches 1, i.e. once {@code (ticks + 0.5) / (20 / speed)} does, in floats as
     * vanilla computes it: 12 ticks at exactly 1.6, the cadence of real play; 13 for a vanilla sword, whose float
     * modifier (-2.4F) leaves the attribute at 1.5999999, so 12.5 ticks fall a ten-millionth short of 1 (the bench's
     * strict count; a player's swing at 12 deals practically a full hit).
     */
    static int fullStrengthTicks(double attackSpeed) {
        float delay = (float) (1.0 / attackSpeed * 20.0);
        int ticks = 1;
        while ((ticks + 0.5F) / delay < 1.0F && ticks < 10_000) ticks++;
        return ticks;
    }

    /**
     * {@code runs} fights of one boss, one after another from this tick; {@code done} gets them once all have ended, or
     * once one has not ended within {@link #MAX_TICKS}.
     */
    public static void fights(GameTestHelper h, String bossId, String preset, int players, int runs, Consumer<Median> done) {
        fights(h, bossId, preset, players, runs, (boss, attackers) -> {}, done);
    }

    /** How the attackers of a fight hit its boss: the sword's way ({@link #SWORD}), unless the fight brings its own. */
    interface Attack {
        Attack SWORD = new Attack() {};

        /** Ticks between two hits of an attacker, asked once, at the fight's start. */
        default int interval(ServerPlayer p) {
            return fullStrengthTicks(p.getAttributeValue(Attributes.ATTACK_SPEED));
        }

        /** Whether an attacker whose hit is ready keeps it this tick; the sword's waits for the boss's immunity. */
        default boolean waits(CelestialBoss boss) {
            return boss.invulnerableTime > IMMUNE_ABOVE;
        }

        default void hit(CelestialBoss boss, ServerPlayer p) {
            BossBench.hit(boss, p);
        }
    }

    /** {@link #fights} that asks {@code ready} at every fight's start, the boss and its attackers prepared: it fails a wrong one there. */
    static void fights(GameTestHelper h, String bossId, String preset, int players, int runs, BiConsumer<CelestialBoss, List<ServerPlayer>> ready,
                       Consumer<Median> done) {
        fights(h, bossId, preset, players, runs, ready, Attack.SWORD, done);
    }

    /** {@link #fights} with attackers that hit in their own way. */
    static void fights(GameTestHelper h, String bossId, String preset, int players, int runs, BiConsumer<CelestialBoss, List<ServerPlayer>> ready,
                       Attack attack, Consumer<Median> done) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        Arena arena = new Arena(h, h.absolutePos(AT), CHUNKS);
        List<Result> results = new ArrayList<>();
        Runnable[] next = new Runnable[1];
        next[0] = () -> {
            arena.sweep();
            new Fight(h, arena, bossId, preset, players, results.size() + 1, ready, attack, r -> {
                LOGGER.info(r.line());
                results.add(r);
                arena.sweep();
                if (r.finished() && results.size() < runs) {
                    later(h, aligned(h, GAP), next[0]);
                } else {
                    arena.release();
                    done.accept(new Median(bossId, preset, players, runs, List.copyOf(results)));
                }
            }).start();
        };
        later(h, aligned(h, 1), next[0]);
    }

    /**
     * Ticks from now to the first game tick at least {@code delay} away on which the game time is a multiple of
     * {@link #PHASE}: some hazards run on the game clock (a pylon's zap every 40 ticks, the Herald's sun fire and the
     * Magma Titan's cracks every 20), so a fight started on another phase would meet them at other moments.
     */
    static int aligned(GameTestHelper h, int delay) {
        long at = h.getLevel().getGameTime() + delay;
        return delay + (int) Math.floorMod(-at, (long) PHASE);
    }

    /**
     * Runs {@code task} after {@code delay} ticks as a new schedule entry. GameTestInfo keys its schedule by the Runnable
     * and, while iterating it, runs an entry and then removes it: a callback that put the same instance back would lose it
     * at once. A callback that adds a new entry is safe here: a bench test schedules nothing else, so its schedule holds
     * one entry at a time (and the new one is due on a later tick).
     */
    static void later(GameTestHelper h, int delay, Runnable task) {
        h.runAfterDelay(delay, new Runnable() {
            @Override
            public void run() {
                task.run();
            }
        });
    }

    /**
     * The ground of a test's fights: the chunks round the spawn forced (the GameTest grid forces only the floor's, and a
     * boss that walks off them stops: its AI, its hurt immunity running out; so do the attackers following it), held as
     * the test's ground for FailedTestCleanup ({@link BenchCompat#holdGround}), swept between fights, and given back
     * however the test ends: by {@link #release} before the test passes or fails on its own (the fights' end, the
     * survey's), and otherwise (a fight that threw, a timeout) by the GameTest runner, which frees every forced chunk as a
     * batch ends, and a bench batch holds one test. A listener on the test sweeps after a failure. Vanilla calls only, the
     * same in 1.1.0.
     */
    static final class Arena {
        private final GameTestHelper h;
        private final ServerLevel level;
        private final AABB area;
        private final List<ChunkPos> forced = new ArrayList<>();
        private boolean released;
        /** The fight running now, cleaned up if the test fails. */
        private Fight current;

        Arena(GameTestHelper h, BlockPos at, int radius) {
            this.h = h;
            this.level = h.getLevel();
            ChunkPos mid = new ChunkPos(at);
            area = new AABB((mid.x - radius) << 4, at.getY() - 64, (mid.z - radius) << 4,
                    (mid.x + radius + 1) << 4, at.getY() + 64, (mid.z + radius + 1) << 4);
            BenchCompat.holdGround(h, area);
            for (int dx = -radius; dx <= radius; dx++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    ChunkPos c = new ChunkPos(mid.x + dx, mid.z + dz);
                    if (level.getForcedChunks().contains(c.toLong())) continue;
                    level.setChunkForced(c.x, c.z, true);
                    forced.add(c);
                }
            }
            // Forced is not ticking yet: run the chunk system on the server thread until they all tick, 10 s at most.
            long until = Util.getMillis() + 10_000;
            while (Util.getMillis() < until && !allTick(mid, radius)) {
                if (!level.getChunkSource().pollTask()) LockSupport.parkNanos(100_000L);
            }
            h.testInfo.addListener(new GameTestListener() {
                @Override
                public void testStructureLoaded(GameTestInfo test) {}

                @Override
                public void testPassed(GameTestInfo test, GameTestRunner runner) {}

                /*
                 * No release() in this listener. The runner's own listener on the test, added before this one
                 * (GameTestRunner.runBatch), has already run as the one-test batch ended: it freed every forced chunk,
                 * these too, and placed the next batch, whose structures force chunks of their own. Freeing ours now would
                 * free those of theirs it shares, and a test waits for its chunks forever (it never starts, so it never
                 * times out).
                 */
                @Override
                public void testFailed(GameTestInfo test, GameTestRunner runner) {
                    // Called from inside the test's tick: never throw out of it.
                    try {
                        if (current != null) current.cleanUp();
                        sweep();
                    } catch (RuntimeException e) {
                        LOGGER.warn("{} could not clean up after {}", LOG, test.getTestName(), e);
                    }
                }

                @Override
                public void testAddedForRerun(GameTestInfo oldTest, GameTestInfo newTest, GameTestRunner runner) {}
            });
        }

        private boolean allTick(ChunkPos mid, int radius) {
            for (int x = mid.x - radius; x <= mid.x + radius; x++) {
                for (int z = mid.z - radius; z <= mid.z + radius; z++) {
                    if (!level.isPositionEntityTicking(new BlockPos(x << 4, 0, z << 4))) return false;
                }
            }
            return true;
        }

        /** Everything but players on the fight's ground goes: what a fight left (drops, adds, projectiles, leftovers). */
        void sweep() {
            // A discarded boss takes its minions along, which may come up later in this list: skip what is gone.
            for (Entity e : level.getEntities((Entity) null, area, e -> !(e instanceof Player))) if (!e.isRemoved()) e.discard();
            CoreTests.clearWeather(level);
        }

        /** The forced chunks back as they were (once): call it before the test passes or fails, never from its listeners. */
        void release() {
            if (released) return;
            released = true;
            for (ChunkPos c : forced) level.setChunkForced(c.x, c.z, false);
        }
    }

    /** Healing of the bosses being benched, by UUID: shares of max health (server thread). */
    private static final Map<UUID, double[]> HEALED = new HashMap<>();

    /** What a benched boss heals, as it heals: the final amount, after every other listener, as far as its max health lets it. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void healed(LivingHealEvent e) {
        LivingEntity b = e.getEntity();
        if (b.level().isClientSide || HEALED.isEmpty()) return; // a dev client's /test shares this static map
        double[] sum = HEALED.get(b.getUUID());
        if (sum == null || b.getHealth() <= 0 || !(e.getAmount() > 0)) return;
        sum[0] += Math.min(e.getAmount(), b.getMaxHealth() - b.getHealth()) / b.getMaxHealth();
    }

    /**
     * The bench fights running now, whose level's new entities {@link #constructed} seeds (server thread): a fight is
     * in it from its start until its clean-up ({@link Fight#cleanUp}: its end, or its test's failure or timeout through
     * the arena's listener), so outside a bench fight it is empty and the listener touches nothing.
     */
    private static final List<Fight> SEEDING = new ArrayList<>();

    /**
     * Every entity made in a benched fight's level while the fight runs (its adds, its projectiles, the attackers, the
     * displays of its effects) gets a seed of its own, derived from the fight's in the order they are made, at once
     * (its constructor's end, before a projectile aims or an add rolls its spawn). Their own randoms decide fights too:
     * a guard's mortar breaks a crystal or not. It acts only while a bench fight runs ({@link #SEEDING}), on the server
     * thread, never for a fight that is over or whose test is done, and drops a fight not stepped for {@link #STALE}
     * ticks; a bench batch holds one test, so no other test makes entities in the level meanwhile.
     */
    @SubscribeEvent
    public static void constructed(EntityEvent.EntityConstructing e) {
        if (SEEDING.isEmpty()) return; // no bench fight runs: the normal suite and other tests are never touched
        // Only the server thread: a client's, worldgen's or a worker's entities never touch the list or the counts.
        if (!(e.getEntity().level() instanceof ServerLevel level) || !level.getServer().isSameThread()) return;
        long now = level.getGameTime();
        // A fight not stepped for a while is gone (its test dropped without the arena's listener: /test clearall, a
        // dev client stopped), and one of another server or world never comes back.
        SEEDING.removeIf(f -> f.h.getLevel().getServer() != level.getServer() || Math.abs(now - f.steppedAt) > STALE);
        for (Fight f : SEEDING) {
            // Over or failed: the runner may start the next batch before the arena's listener cleans this fight up.
            if (f.over || f.h.testInfo.isDone() || f.h.getLevel() != level) continue;
            e.getEntity().getRandom().setSeed(mix(f.seed + 0x9E3779B97F4A7C15L * ++f.made));
            return;
        }
    }

    /** Game ticks after its last step at which a fight in {@link #SEEDING} counts as gone ({@link #constructed}). */
    static final int STALE = 400;

    /** One fight of a test: a fresh boss and fresh attackers, stepped every tick until the boss dies or MAX_TICKS pass. */
    private static final class Fight {
        private final GameTestHelper h;
        private final Arena arena;
        private final String bossId, preset;
        private final int players, run;
        private final BiConsumer<CelestialBoss, List<ServerPlayer>> prepared;
        private final Attack attack;
        private final Consumer<Result> done;
        private final List<ServerPlayer> attackers = new ArrayList<>();
        private CelestialBoss boss;
        private Vec3 spawn;
        private double[] healed;
        /** The fight's seed ({@link #seed}) and how many entities it has seeded ({@link #constructed}). */
        private final long seed;
        private long made;
        /** Ticks between an attacker's hits ({@link Attack#interval}); the bench tick each may swing next; whose turn it is. */
        private int interval;
        private int[] ready;
        private int turn;
        private int total, fight, maxAdds, staggers;
        /** The net's total at the last look, and what it held back while the boss was staggered. */
        private double netSeen, netStaggered;
        private boolean wasStaggered, over, cleaned;
        /** The game time of its start or last step ({@link #STALE}). */
        private long steppedAt;
        /** The ring's turn: the angle from the boss toward its spawn (kept while the boss stands on it). */
        private double facing;
        private double maxDrift;
        /** The fight's targets besides the boss (BenchCompat.side), or null: its swings go to them first. */
        private BenchCompat.Side side;

        Fight(GameTestHelper h, Arena arena, String bossId, String preset, int players, int run, BiConsumer<CelestialBoss, List<ServerPlayer>> prepared,
              Attack attack, Consumer<Result> done) {
            this.h = h;
            this.arena = arena;
            this.bossId = bossId;
            this.preset = preset;
            this.players = players;
            this.run = run;
            this.prepared = prepared;
            this.attack = attack;
            this.done = done;
            this.seed = seed(bossId, preset, players, run);
        }

        void start() {
            BossReference.Row row = BossReference.row(bossId);
            EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, bossId));
            h.getLevel().setDayTime(DAY_TIME); // noon, held every tick ({@link #step})
            arena.current = this; // a failure from here on cleans this fight up (the arena's listener), SEEDING too
            steppedAt = h.getLevel().getGameTime();
            SEEDING.add(this); // from here on every new entity of the level is seeded, the boss first
            boss = (CelestialBoss) h.spawn(type, AT);
            // Its stream from here on is the fight's seed; what its constructor drew came from the listener's seed.
            boss.getRandom().setSeed(seed);
            spawn = boss.position();
            healed = new double[1];
            HEALED.put(boss.getUUID(), healed);
            for (int i = 0; i < players; i++) {
                ServerPlayer p = player(h, boss.position());
                p.getAttribute(Attributes.MAX_ABSORPTION).setBaseValue(SOAK);
                BenchGear.equip(p, row);
                restore(p);
                attackers.add(p);
            }
            place();
            // After the attackers stand, so the boss's first scaling counts them and their gear.
            BenchCompat.prepare(boss, preset);
            prepared.accept(boss, attackers);
            interval = attack.interval(attackers.get(0));
            ready = new int[players];
            side = BenchCompat.side(boss, attackers, preset, run);
            later(h, 1, this::step);
        }

        private void step() {
            if (over) return;
            if (!boss.isAlive() || boss.isDeadOrDying() || total >= MAX_TICKS) {
                finish();
                return;
            }
            total++;
            steppedAt = h.getLevel().getGameTime();
            h.getLevel().setDayTime(DAY_TIME); // the sun stands still ({@link #DAY_TIME})
            place();
            for (ServerPlayer p : attackers) restore(p);
            double dx = boss.getX() - spawn.x, dz = boss.getZ() - spawn.z;
            maxDrift = Math.max(maxDrift, Math.sqrt(dx * dx + dz * dz));
            BenchCompat.chores(boss, total);
            maxAdds = Math.max(maxAdds, BenchCompat.adds(boss));
            if (BenchCompat.canBeHurt(boss)) {
                fight++;
                swing();
            }
            // Staggers, and what the net held back since the last look while the boss is staggered.
            boolean staggered = BenchCompat.staggered(boss);
            double net = BenchCompat.netHeld(boss);
            if (staggered) netStaggered += net - netSeen;
            netSeen = net;
            if (staggered && !wasStaggered) staggers++;
            wasStaggered = staggered;
            later(h, 1, this::step);
        }

        /**
         * The attackers round the boss: {@link #RING} blocks beyond its half width (it grows with its stages), attacker 0
         * between it and its spawn, the others evenly round.
         */
        private void place() {
            double tx = spawn.x - boss.getX(), tz = spawn.z - boss.getZ();
            if (tx * tx + tz * tz >= 1) facing = Math.atan2(tz, tx);
            double r = ring(boss);
            for (int i = 0; i < attackers.size(); i++) {
                double a = facing + Math.PI * 2 * i / attackers.size();
                ServerPlayer p = attackers.get(i);
                p.teleportTo(boss.getX() + Math.cos(a) * r, boss.getY(), boss.getZ() + Math.sin(a) * r);
                p.setDeltaMovement(Vec3.ZERO);
            }
        }

        /**
         * One hit unless the attackers wait ({@link Attack#waits}: the sword's do while the boss's immunity allows no full
         * hit): the next ready attacker in turn swings. While the fight's side targets stand ({@link BenchCompat#side}), the
         * swings go to them instead, none to the boss.
         */
        private void swing() {
            if (side != null && side.swing(total, ready, interval)) return;
            for (int k = 0; k < attackers.size(); k++) {
                int i = (turn + k) % attackers.size();
                if (total < ready[i]) continue;
                if (attack.waits(boss)) return;
                attack.hit(boss, attackers.get(i));
                ready[i] = total + interval;
                turn = (i + 1) % attackers.size();
                return;
            }
        }

        private void finish() {
            over = true;
            Result r = new Result(bossId, preset, players, run, fight, total, maxAdds, boss.isDeadOrDying(), staggers,
                    BenchCompat.netHeld(boss), netStaggered, BenchCompat.shimmers(boss), BenchCompat.gearHealth(boss),
                    BenchCompat.gearDamage(boss), maxDrift, Math.max(0, boss.getHealth()) / boss.getMaxHealth(), healed[0]);
            cleanUp();
            done.accept(r);
        }

        /** The boss and the attackers gone (once): the boss takes its minions and arena edits with it. */
        void cleanUp() {
            if (cleaned) return;
            cleaned = true;
            over = true;
            SEEDING.remove(this); // first: nothing made after this fight is seeded, whatever fails below
            if (arena.current == this) arena.current = null;
            if (boss == null) return; // it failed before its boss stood
            HEALED.remove(boss.getUUID());
            if (side != null) side.done();
            BenchCompat.done(boss);
            if (!boss.isRemoved()) boss.discard();
            var list = h.getLevel().getServer().getPlayerList();
            for (ServerPlayer p : attackers) if (list.getPlayer(p.getUUID()) == p) list.remove(p);
            CoreTests.clearWeather(h.getLevel());
        }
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

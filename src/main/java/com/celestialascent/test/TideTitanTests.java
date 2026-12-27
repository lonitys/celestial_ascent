package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.BossAttack;
import com.celestialascent.boss.BossMinion;
import com.celestialascent.boss.BossScene;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.Telegraph;
import com.celestialascent.boss.WarningZone;
import com.celestialascent.core.ModConfig;
import com.celestialascent.effects.GroundedEffect;
import com.celestialascent.titans.BrineCrawler;
import com.celestialascent.titans.TideBubble;
import com.celestialascent.titans.TideTitan;
import com.celestialascent.titans.Titans;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.ThrownTrident;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.entity.Visibility;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;

/**
 * The Tide Titan on the 2.0 framework: every attack runs to its end on a real titan and lands on a survival player in
 * its zone, holding still through its recovery; the combo; the lunge, the bubble, the undertow and the tsunami's jump;
 * the tide (water only into air, held in by its reef wall, gone with a gap in the wall, raised at the stage changes,
 * drained on time also after a reload, its stand-in without arena edits); the hiding answer; the Brine Crawler; and a
 * real fight whose arena is restored.
 *
 * <p>As in {@link FrostTitanTests}: the titan stands in the test floor (stone at y 1) or on it (y 2, without AI until
 * the forced attack, when the attack moves it); players stand on it at y 2; each titan's only target is its test's
 * player; attacks start at {@link #START}, once survival test players can be hurt. The tide reaches past the floor, so
 * every test that raises it has a batch of its own.
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class TideTitanTests {
    private TideTitanTests() {}

    private static final String ATTACKS = "tide_attacks", MECHANICS = "tide_mechanics";
    /** First tick a survival test player can be hurt, with a margin. */
    static final int START = 65;
    private static final BlockPos TITAN_AT = new BlockPos(8, 1, 11), TITAN_ON = new BlockPos(8, 2, 11);
    private static final Vec3 NEAR = new Vec3(8.5, 2, 8.5), MID = new Vec3(8.5, 2, 6.5), FAR = new Vec3(8.5, 2, 3.5);

    // ------------------------------------------------------------------ helpers

    /** A Tide Titan in {@code phase} (loaded so, without a stage change: no transition, no tide, no minions), no intro. */
    static TideTitan titan(GameTestHelper h, BlockPos at, int phase) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        TideTitan boss = Titans.TIDE_TITAN.get().create(h.getLevel());
        CompoundTag tag = new CompoundTag();
        tag.putInt("Phase", phase);
        tag.putBoolean("IntroDone", true);
        boss.load(tag);
        Vec3 pos = h.absoluteVec(Vec3.atBottomCenterOf(at));
        boss.moveTo(pos.x, pos.y, pos.z, 0, 0);
        h.getLevel().addFreshEntity(boss);
        return boss;
    }

    static void target(GameTestHelper h, CelestialBoss boss, ServerPlayer p) {
        AiRuleTests.pin(boss, p);
        boss.setTarget(p);
        h.onEachTick(() -> {
            if (boss.isAlive()) boss.setTarget(p);
        });
    }

    private static void target(GameTestHelper h, TideTitan[] holder, ServerPlayer p) {
        AiRuleTests.pin(holder[0], p);
        holder[0].setTarget(p);
        h.onEachTick(() -> {
            if (holder[0].isAlive()) holder[0].setTarget(p);
        });
    }

    private static float[] tracker(GameTestHelper h, CelestialBoss boss, ServerPlayer p) {
        float[] dealt = {0};
        h.onEachTick(() -> {
            float lost = p.getMaxHealth() - p.getHealth();
            DamageSource src = p.getLastDamageSource();
            if (lost > 0 && src != null && src.getEntity() == boss) dealt[0] += lost;
            p.setHealth(p.getMaxHealth());
        });
        return dealt;
    }

    private static ServerPlayer flyer(GameTestHelper h, Vec3 relative) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, relative);
        p.getAbilities().mayfly = true;
        p.getAbilities().flying = true;
        p.onUpdateAbilities();
        return p;
    }

    static void done(GameTestHelper h, CelestialBoss boss, ServerPlayer... players) {
        AiRuleTests.unpin(boss);
        boss.discard();
        for (ServerPlayer p : players) h.getLevel().getServer().getPlayerList().remove(p);
        CoreTests.clearWeather(h.getLevel());
    }

    private static void clearDrops(GameTestHelper h, AABB around) {
        for (ItemEntity d : h.getLevel().getEntitiesOfClass(ItemEntity.class, around)) d.discard();
        for (ExperienceOrb o : h.getLevel().getEntitiesOfClass(ExperienceOrb.class, around)) o.discard();
    }

    /** The blocks of the test's area and 4 blocks round it, helper y 0 to 5, by position. */
    private static Map<BlockPos, BlockState> snapshot(GameTestHelper h) {
        Map<BlockPos, BlockState> out = new HashMap<>();
        for (int x = -4; x < 20; x++) {
            for (int z = -4; z < 20; z++) {
                for (int y = 0; y <= 5; y++) {
                    BlockPos p = h.absolutePos(new BlockPos(x, y, z));
                    out.put(p, h.getLevel().getBlockState(p));
                }
            }
        }
        return out;
    }

    private static List<String> changes(GameTestHelper h, Map<BlockPos, BlockState> before) {
        List<String> out = new ArrayList<>();
        before.forEach((p, s) -> {
            BlockState now = h.getLevel().getBlockState(p);
            if (now != s && out.size() < 8) out.add(p + ": " + s + " -> " + now);
        });
        return out;
    }

    /** Water (sources and flowing) in the test's area and 12 blocks round it, helper y -4 to 6. */
    private static List<BlockPos> water(GameTestHelper h, boolean flowingOnly) {
        List<BlockPos> out = new ArrayList<>();
        for (int x = -12; x < 28; x++) {
            for (int z = -12; z < 28; z++) {
                for (int y = -4; y <= 6; y++) {
                    BlockPos p = h.absolutePos(new BlockPos(x, y, z));
                    var f = h.getLevel().getFluidState(p);
                    if (!f.isEmpty() && (!flowingOnly || !f.isSource())) out.add(p);
                }
            }
        }
        return out;
    }

    private static List<WarningZone> zones(GameTestHelper h, CelestialBoss boss, Telegraph.Shape shape) {
        return h.getLevel().getEntitiesOfClass(WarningZone.class, boss.getBoundingBox().inflate(20), z -> z.isSteady() && z.shape() == shape);
    }

    /** Of these positions (relative), the ones holding a waterlogged block. */
    private static List<BlockPos> soaked(GameTestHelper h, List<BlockPos> relative) {
        List<BlockPos> out = new ArrayList<>();
        for (BlockPos r : relative) {
            BlockState s = h.getBlockState(r);
            if (s.hasProperty(BlockStateProperties.WATERLOGGED) && s.getValue(BlockStateProperties.WATERLOGGED)) out.add(r);
        }
        return out;
    }

    /** Puts blocks back without waking anything (test cleanup, after the titan is gone). */
    private static void quietly(GameTestHelper h, BlockState state, List<BlockPos> relative) {
        int quiet = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
        for (BlockPos r : relative) h.getLevel().setBlock(h.absolutePos(r), state, quiet);
    }

    /** Forces rising_tide on the titan at {@link #START}; the impact tick (the first layer rises then). */
    private static int risingTide(GameTestHelper h, TideTitan[] boss, ServerPlayer p) {
        BossAttack tide = boss[0].attack("rising_tide");
        h.runAfterDelay(START, () -> boss[0].forceAttack(tide, p));
        return START + 1 + tide.impactTick();
    }

    /** Every water block in the test's area and round it is one of the tide's edits (none flows, none strays). */
    private static void onlyTideWater(GameTestHelper h, TideTitan boss) {
        CoreTests.eq(h, List.of(), water(h, true), "flowing water (the fluids have ticked)");
        Set<BlockPos> edits = new HashSet<>(boss.arena().positions(TideTitan.TIDE));
        edits.addAll(boss.arena().positions(TideTitan.TIDE_HIGH));
        CoreTests.eq(h, List.of(), water(h, false).stream().filter(q -> !edits.contains(q)).limit(5).toList(), "water that is no tide edit");
    }

    // ------------------------------------------------------------------ every attack

    /**
     * Forces one attack on a titan in {@code phase} standing on the floor at {@code titanOn} (without AI until then),
     * its target at {@code playerAt}, and runs it to its end: the titan is alive, a damaging attack has hurt the
     * player, and through its whole RECOVERY the titan held still, kept the attack and dealt no ultimate damage.
     */
    private static void attackRuns(GameTestHelper h, String id, int phase, BlockPos titanOn, Vec3 playerAt, boolean flying,
                                   boolean damages, BiConsumer<TideTitan, ServerPlayer> after) {
        ServerPlayer p = flying ? flyer(h, playerAt) : Bosses2Tests.survivalPlayer(h, playerAt);
        TideTitan boss = titan(h, titanOn, phase);
        boss.setNoAi(true);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        float[] dealt = tracker(h, boss, p);
        BossAttack a = boss.attack(id);
        h.assertTrue(a != null, "the titan has " + id);
        List<String> problems = new ArrayList<>();
        Vec3[] still = {null};
        int[] recovery = {0};
        boolean[] running = {false};
        h.onEachTick(() -> {
            if (!running[0]) return;
            if (boss.currentAttack() != a) {
                if (recovery[0] > 0) running[0] = false;
                return;
            }
            if (!boss.inRecovery()) return;
            recovery[0]++;
            if (still[0] == null) still[0] = boss.position();
            else if (boss.position().distanceTo(still[0]) > 1e-4) problems.add("moved in its recovery at " + h.getTick() + ": " + boss.position());
            if (boss.dealingUltimate()) problems.add("ultimate damage in its recovery at " + h.getTick());
        });
        h.runAfterDelay(START, () -> {
            dealt[0] = 0;
            boss.setNoAi(false);
            boss.setTarget(p);
            boss.forceAttack(a, p);
            running[0] = true;
        });
        h.runAfterDelay(START + a.duration() + 4, () -> {
            h.assertTrue(boss.isAlive(), id + ": the titan survived its attack");
            h.assertTrue(boss.currentAttack() != a, id + " ended");
            CoreTests.eq(h, List.of(), problems, id + ": its recovery");
            h.assertTrue(recovery[0] >= a.recoveryTicks() - 1, id + ": recovery ticks seen " + recovery[0] + " of " + a.recoveryTicks());
            if (damages) h.assertTrue(dealt[0] > 0, id + " hurt the player inside its zone");
            if (after != null) after.accept(boss, p);
            done(h, boss, p);
            h.succeed();
        });
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = ATTACKS)
    public static void tridentThrowRuns(GameTestHelper h) {
        attackRuns(h, "trident_throw", 0, TITAN_ON, MID, false, true, null);
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = ATTACKS)
    public static void tidalWaveRuns(GameTestHelper h) {
        attackRuns(h, "tidal_wave", 0, TITAN_ON, FAR, false, true, null);
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = ATTACKS)
    public static void whirlpoolRuns(GameTestHelper h) {
        attackRuns(h, "whirlpool", 0, TITAN_ON, NEAR, false, true, null);
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = ATTACKS)
    public static void riptideLungeRuns(GameTestHelper h) {
        // From the floor's south edge north over the player: the lunge ends on the floor.
        attackRuns(h, "riptide_lunge", 0, new BlockPos(8, 2, 14), MID, false, true, null);
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = ATTACKS, skyAccess = true)
    public static void tridentVolleyRuns(GameTestHelper h) {
        attackRuns(h, "trident_volley", 0, TITAN_ON, new Vec3(8.5, 10, 4.5), true, true, (b, p) -> {
            h.assertTrue(p.hasEffect(GroundedEffect.GROUNDED), "the volley grounded the flier");
            h.assertFalse(p.getAbilities().flying, "no longer flying");
        });
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = ATTACKS)
    public static void waterJetRuns(GameTestHelper h) {
        attackRuns(h, "water_jet", 1, TITAN_ON, MID, false, true, null);
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = ATTACKS)
    public static void bubblePrisonRuns(GameTestHelper h) {
        attackRuns(h, "bubble_prison", 1, TITAN_ON, MID, false, true, (b, p) -> {
            List<TideBubble> bubbles = b.bubbles();
            CoreTests.eq(h, 1, bubbles.size(), "bubbles at the attack's end (it holds longer)");
            h.assertTrue(bubbles.get(0).victim() == p, "the player is in it");
        });
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "tide_rising_run")
    public static void risingTideRuns(GameTestHelper h) {
        attackRuns(h, "rising_tide", 1, TITAN_ON, FAR, false, false, (b, p) -> {
            h.assertTrue(b.hasTide(), "the tide stands");
            h.assertTrue(b.arena().count() > 100, "as arena edits, " + b.arena().count());
        });
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 220, batch = ATTACKS)
    public static void tsunamiRuns(GameTestHelper h) {
        attackRuns(h, "tsunami", 2, TITAN_ON, FAR, false, true, (b, p) ->
                h.assertTrue(b.isStaggered(), "the completed ultimate exhausts the titan"));
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 220, batch = ATTACKS)
    public static void undertowRuns(GameTestHelper h) {
        attackRuns(h, "undertow", 2, TITAN_ON, NEAR, false, true, null);
    }

    /**
     * Every designed hit of the repeating moves lands on a player who stands still: the whirlpool's eye stings on each of
     * its {@link TideTitan#WHIRL_EVERY}-tick beats, the jet hits on each of its {@link TideTitan#JET_EVERY}-tick beats
     * (none falls in the vanilla damage cooldown, which nothing here resets).
     */
    private static void everyHitLands(GameTestHelper h, String id, int phase, Vec3 playerAt, int every) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, playerAt);
        TideTitan boss = titan(h, TITAN_AT, phase);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        int[] hits = {0};
        boolean[] counting = {false};
        h.onEachTick(() -> {
            float lost = p.getMaxHealth() - p.getHealth();
            DamageSource src = p.getLastDamageSource();
            if (counting[0] && lost > 0 && src != null && src.getEntity() == boss) hits[0]++;
            p.setHealth(p.getMaxHealth());
        });
        BossAttack a = boss.attack(id);
        int designed = (a.activeTicks() - 1) / every + 1;
        h.runAfterDelay(START, () -> {
            counting[0] = true;
            boss.forceAttack(a, p);
        });
        h.runAfterDelay(START + a.duration() + 3, () -> {
            CoreTests.eq(h, designed, hits[0], id + ": hits that landed on the player standing in it");
            done(h, boss, p);
            h.succeed();
        });
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = MECHANICS)
    public static void whirlpoolEveryStingLands(GameTestHelper h) {
        everyHitLands(h, "whirlpool", 0, NEAR, TideTitan.WHIRL_EVERY);
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = MECHANICS)
    public static void waterJetEveryHitLands(GameTestHelper h) {
        everyHitLands(h, "water_jet", 1, MID, TideTitan.JET_EVERY);
    }

    /**
     * water_jet measures its length along its own line, not along where the titan faces as it starts: the titan faces
     * away from its target, with a pillar right behind it (where a point 1.5 ahead of its facing lies, at the jet's
     * height), and a wall on the jet's line past the target. Its zone reaches the target and stops at the wall, half a
     * block short of it, as before. In a batch of its own: it builds on its floor.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 100, batch = "tide_jet_facing")
    public static void waterJetLengthFollowsItsLine(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, MID);
        TideTitan boss = titan(h, TITAN_ON, 1);
        boss.setNoAi(true);
        List<BlockPos> built = new ArrayList<>();
        for (int y = 2; y <= 6; y++) {
            built.add(new BlockPos(8, y, 13)); // the pillar behind it
            for (int x = 7; x <= 9; x++) built.add(new BlockPos(x, y, 4)); // the wall past the target, on its line
        }
        for (BlockPos b : built) h.setBlock(b, Blocks.STONE);
        h.runAfterDelay(2, () -> {
            try {
                // A quarter block on toward the pillar, facing it: the titan (2 wide) stays clear of it, while the
                // point 1.5 ahead of its facing at the jet's height lies inside it, not on a face.
                Vec3 c = boss.position();
                boss.moveTo(c.x, c.y, c.z + 0.25, 0, 0);
                boss.setYBodyRot(0);
                boss.setYHeadRot(0);
                h.assertTrue(h.getLevel().getBlockState(BlockPos.containing(boss.front(1.5, 0.7))).is(Blocks.STONE),
                        "the pillar stands where its facing's front point is");
                h.assertTrue(h.getLevel().noCollision(boss, boss.getBoundingBox()), "the titan is clear of the pillar");
                boss.forceAttack("water_jet", p);
                List<WarningZone> zones = h.getLevel().getEntitiesOfClass(WarningZone.class,
                        boss.getBoundingBox().inflate(24), z -> z.shape() == Telegraph.Shape.LINE && !z.isRemoved());
                CoreTests.eq(h, 1, zones.size(), "the jet's zone");
                Telegraph zone = zones.get(0).telegraph();
                h.assertTrue(zone.contains(p.position()), "the zone reaches its target: " + zone.length() + " long");
                double wallFace = h.absoluteVec(new Vec3(8.5, 2, 5)).z; // the wall's face toward the titan
                double end = zone.origin().z - zone.length(); // the jet runs toward -z
                h.assertTrue(end >= wallFace - 1e-6 && end <= wallFace + 1, "it stops at the wall: ends "
                        + (end - wallFace) + " before its face");
            } finally {
                for (BlockPos b : built) h.setBlock(b, Blocks.AIR);
                done(h, boss, p);
            }
            h.succeed();
        });
    }

    /**
     * A creative-style flier hovering only 3 blocks up (below the flying rule's 6-block height; its flight counts at once)
     * is answered by the trident volley and grounded, though no zone on the ground reaches it.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 160, batch = MECHANICS, skyAccess = true)
    public static void lowHovererMeetsTheVolley(GameTestHelper h) {
        ServerPlayer p = flyer(h, new Vec3(8.5, 5, 4.5));
        TideTitan boss = titan(h, TITAN_AT, 0);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        boolean[] volleyed = {false};
        h.onEachTick(() -> {
            if (boss.currentAttack() == boss.attack("trident_volley")) volleyed[0] = true;
            p.setHealth(p.getMaxHealth());
        });
        h.succeedWhen(() -> {
            h.assertTrue(volleyed[0], "the titan answered with its volley");
            h.assertTrue(p.hasEffect(GroundedEffect.GROUNDED), "grounded");
            h.assertFalse(p.getAbilities().flying, "no longer flying");
            done(h, boss, p);
        });
    }

    /** Every attack of the titan has a test above (a new attack without one fails here). */
    @GameTest(template = CoreTests.FLOOR)
    public static void everyAttackIsTested(GameTestHelper h) {
        TideTitan boss = Titans.TIDE_TITAN.get().create(h.getLevel());
        List<String> ids = boss.moveset().stream().map(a -> a.id).sorted().toList();
        CoreTests.eq(h, List.of("bubble_prison", "riptide_lunge", "rising_tide", "tidal_wave", "trident_throw", "trident_volley", "tsunami",
                "undertow", "water_jet", "whirlpool"), ids, "the Tide Titan's attacks");
        for (BossAttack a : boss.moveset()) {
            h.assertTrue(a.windupTicks() > 0 && a.recoveryTicks() > 0, a.id + " has a windup and a recovery (no legacy duration)");
        }
        for (String s1 : List.of("trident_throw", "tidal_wave", "whirlpool", "riptide_lunge", "trident_volley")) {
            h.assertTrue(boss.attack(s1).allowedIn(0), s1 + ": from stage 1");
        }
        for (String s2 : List.of("water_jet", "bubble_prison", "rising_tide")) {
            h.assertTrue(!boss.attack(s2).allowedIn(0) && boss.attack(s2).allowedIn(1), s2 + ": from stage 2");
        }
        for (String s3 : List.of("tsunami", "undertow")) {
            h.assertTrue(!boss.attack(s3).allowedIn(1) && boss.attack(s3).allowedIn(2), s3 + ": stage 3");
        }
        h.assertTrue(boss.attack("riptide_lunge").isGapCloser(), "riptide_lunge is the gap closer");
        h.assertTrue(boss.attack("trident_volley").isAntiAir(), "trident_volley is the anti-air move");
        h.assertTrue(boss.attack("tsunami").isUltimate(), "tsunami is the ultimate");
        CoreTests.eq(h, Titans.BRINE_CRAWLER.get(), boss.shownMinion(), "its minion");
        boss.discard();
        h.succeed();
    }

    // ------------------------------------------------------------------ combo

    /** riptide_rush runs its chain from stage 2: trident_throw, riptide_lunge, whirlpool, and the lunge hits. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 280, batch = MECHANICS)
    public static void comboRunsItsChain(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, MID);
        TideTitan boss = titan(h, new BlockPos(8, 2, 14), 1);
        boss.setNoAi(true);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        float[] dealt = tracker(h, boss, p);
        List<String> order = new ArrayList<>();
        float[] beforeWhirl = {-1};
        h.onEachTick(() -> {
            BossAttack now = boss.currentAttack();
            if (now == null || (!order.isEmpty() && order.get(order.size() - 1).equals(now.id))) return;
            order.add(now.id);
            if (now.id.equals("whirlpool")) beforeWhirl[0] = dealt[0];
        });
        h.runAfterDelay(START, () -> {
            boss.setNoAi(false);
            boss.setTarget(p);
            boss.forceCombo("riptide_rush", p);
        });
        int length = boss.attack("trident_throw").duration() + boss.attack("riptide_lunge").duration() + boss.attack("whirlpool").duration();
        h.runAfterDelay(START + length + 4, () -> {
            CoreTests.eq(h, List.of("trident_throw", "riptide_lunge", "whirlpool"), order, "the chain");
            h.assertTrue(beforeWhirl[0] > 0, "the throw or the lunge hurt the player before the whirlpool, " + beforeWhirl[0]);
            h.assertTrue(boss.currentCombo() == null && boss.cooldownLeft(boss.attack("whirlpool")) > 0, "the combo is over");
            done(h, boss, p);
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ the lunge

    /**
     * riptide_lunge on a player 5.5 blocks ahead: the titan spears forward its full 12 blocks along the floor (through
     * the player), hits it once (10 before the scaling) and flings it aside.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 160, batch = MECHANICS)
    public static void lungeSpearsTwelveBlocks(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, NEAR);
        TideTitan boss = titan(h, new BlockPos(8, 2, 14), 0);
        boss.setNoAi(true);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        float[] dealt = tracker(h, boss, p);
        BossAttack lunge = boss.attack("riptide_lunge");
        Vec3[] from = {null};
        h.runAfterDelay(START, () -> {
            from[0] = boss.position();
            boss.setNoAi(false);
            boss.forceAttack(lunge, p);
        });
        h.runAfterDelay(START + 1 + lunge.impactTick() + TideTitan.LUNGE_TICKS + 2, () -> {
            double moved = boss.position().subtract(from[0]).horizontalDistance();
            h.assertTrue(Math.abs(moved - TideTitan.LUNGE_DISTANCE) < 0.6, "the titan speared 12 blocks, " + moved);
            h.assertTrue(boss.getZ() < from[0].z - 11, "toward the player (north), at z " + boss.getZ());
            h.assertTrue(dealt[0] >= 9, "the lunge hurt the player once, " + dealt[0]);
            h.assertTrue(dealt[0] < 25, "and only once, " + dealt[0]);
            h.assertTrue(p.getDeltaMovement().horizontalDistance() > 0.5, "the player was flung aside, " + p.getDeltaMovement());
            done(h, boss, p);
            h.succeed();
        });
    }

    /** A wall across the lunge's line stops it short (it never moves into the wall); its zone ends there too. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 160, batch = MECHANICS)
    public static void lungeStopsAtAWall(GameTestHelper h) {
        for (int x = 3; x <= 13; x++) {
            for (int y = 2; y <= 7; y++) h.setBlock(new BlockPos(x, y, 7), Blocks.STONE_BRICKS);
        }
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 3.5));
        TideTitan boss = titan(h, new BlockPos(8, 2, 14), 0);
        boss.setNoAi(true);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        BossAttack lunge = boss.attack("riptide_lunge");
        double[] fromZ = {0};
        h.runAfterDelay(START, () -> {
            fromZ[0] = boss.getZ();
            boss.setNoAi(false);
            boss.forceAttack(lunge, p);
        });
        h.runAfterDelay(START + 2, () -> {
            List<WarningZone> lines = h.getLevel().getEntitiesOfClass(WarningZone.class, boss.getBoundingBox().inflate(20),
                    z -> z.shape() == Telegraph.Shape.LINE);
            h.assertTrue(!lines.isEmpty() && lines.stream().allMatch(z -> z.length() < 8), "the zone ends before the wall");
        });
        h.runAfterDelay(START + 1 + lunge.impactTick() + TideTitan.LUNGE_TICKS + 2, () -> {
            double moved = fromZ[0] - boss.getZ();
            h.assertTrue(moved > 2 && moved < 6, "stopped before the wall, moved " + moved);
            h.assertTrue(boss.getZ() - boss.getBbWidth() / 2 >= h.absoluteVec(new Vec3(0, 0, 8)).z - 0.01, "not into the wall, at z " + boss.getZ());
            done(h, boss, p);
            int quiet = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
            for (int x = 3; x <= 13; x++) {
                for (int y = 2; y <= 7; y++) h.getLevel().setBlock(h.absolutePos(new BlockPos(x, y, 7)), Blocks.AIR.defaultBlockState(), quiet);
            }
            h.succeed();
        });
    }

    /**
     * The ranged rule: arrows from 16 blocks away bring riptide_lunge, the titan's gap closer, not the ward. The titan is
     * kept busy meanwhile (a test attack), so it is the rule that starts the lunge when it is free, not the titan's own
     * pick (the rule forgets the ranged damage as it does).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 160, batch = MECHANICS)
    public static void rangedCheeseBringsTheLunge(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(1.5, 2, 2.5));
        TideTitan boss = titan(h, new BlockPos(13, 1, 13), 0);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        BossAttack busy = BossAttack.of("test_busy").windup(0).active(30).recovery(0).noAnimation();
        boolean[] lunged = {false};
        int[] hitsAtLunge = {-1};
        h.onEachTick(() -> {
            if (boss.currentAttack() == boss.attack("riptide_lunge") && !lunged[0]) {
                lunged[0] = true;
                hitsAtLunge[0] = boss.ai().projectileHits();
            }
        });
        h.runAfterDelay(START - 1, () -> {
            boss.setCooldown(boss.attack("riptide_lunge"), 0);
            boss.forceAttack(busy, p);
        });
        for (int i = 0; i < 5; i++) {
            h.runAfterDelay(START + i, () -> {
                net.minecraft.world.entity.projectile.Arrow arrow = new net.minecraft.world.entity.projectile.Arrow(boss.level(), p,
                        new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.ARROW), null);
                boss.invulnerableTime = 0;
                boss.hurt(boss.damageSources().arrow(arrow, p), 2f);
            });
        }
        h.runAfterDelay(START + 50, () -> {
            h.assertTrue(lunged[0], "the titan answered with riptide_lunge");
            CoreTests.eq(h, 0, hitsAtLunge[0], "projectile hits on record as the lunge began (the rule forgot them: the rule started it)");
            h.assertFalse(boss.isWarded(), "no ward when the lunge could answer");
            done(h, boss, p);
            h.succeed();
        });
    }

    /** The flying rule: a flier 8 blocks up is grounded by the titan's own trident volley, not by the framework's pulse. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 160, batch = MECHANICS, skyAccess = true)
    public static void flierMeetsTheVolley(GameTestHelper h) {
        ServerPlayer p = flyer(h, new Vec3(8.5, 10, 4.5));
        TideTitan boss = titan(h, TITAN_AT, 0);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        List<String> used = new ArrayList<>();
        h.onEachTick(() -> {
            BossAttack a = boss.currentAttack();
            if (a != null && (used.isEmpty() || !used.get(used.size() - 1).equals(a.id))) used.add(a.id);
            p.setHealth(p.getMaxHealth());
        });
        h.succeedWhen(() -> {
            h.assertTrue(p.hasEffect(GroundedEffect.GROUNDED), "grounded");
            CoreTests.eq(h, List.of("trident_volley"), used, "the titan's answer");
            done(h, boss, p);
        });
    }

    // ------------------------------------------------------------------ the bubble

    /**
     * bubble_prison holds the player in a bubble: it stays where the bubble caught it, its breath runs down, the bubble
     * stings; another player's blow on the bubble pops it at once, and the player is free.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = MECHANICS)
    public static void bubbleHoldsUntilItIsHit(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, MID);
        ServerPlayer friend = Bosses2Tests.survivalPlayer(h, new Vec3(10.5, 2, 6.5));
        TideTitan boss = titan(h, TITAN_AT, 1);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        float[] dealt = tracker(h, boss, p);
        BossAttack bubble = boss.attack("bubble_prison");
        int impact = START + 1 + bubble.impactTick();
        Vec3[] held = {null};
        h.runAfterDelay(START, () -> boss.forceAttack(bubble, p));
        h.runAfterDelay(impact + 2, () -> {
            CoreTests.eq(h, 1, boss.bubbles().size(), "a bubble");
            h.assertTrue(boss.bubbles().get(0).victim() == p, "round the player");
            held[0] = p.position();
            h.assertTrue(p.getY() > h.absoluteVec(MID).y + 0.2, "lifted off the ground, at " + p.getY());
            p.setDeltaMovement(1, 0, 0); // tries to move away
        });
        h.runAfterDelay(impact + TideTitan.BUBBLE_PULSE + 3, () -> {
            h.assertTrue(p.position().distanceTo(held[0]) < 0.01, "held where it was caught");
            h.assertTrue(p.getAirSupply() < p.getMaxAirSupply() * 0.75, "its breath runs down, " + p.getAirSupply());
            h.assertTrue(dealt[0] > 0, "the bubble stings");
            TideBubble b = boss.bubbles().get(0);
            friend.attack(b);
            h.assertTrue(b.isRemoved() && b.popped(), "the friend's blow popped the bubble");
        });
        h.runAfterDelay(impact + TideTitan.BUBBLE_PULSE + 5, () -> {
            CoreTests.eq(h, List.of(), boss.bubbles(), "bubbles left");
            int air = p.getAirSupply();
            h.assertTrue(air > 0, "the player kept some breath, " + air);
            done(h, boss, p, friend);
            h.succeed();
        });
    }

    /** Left alone, the bubble pops by itself after {@link TideTitan#BUBBLE_TICKS}, the player's breath gone by then. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 220, batch = MECHANICS)
    public static void bubblePopsOnItsOwn(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, MID);
        TideTitan boss = titan(h, TITAN_AT, 1);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        tracker(h, boss, p);
        BossAttack bubble = boss.attack("bubble_prison");
        int impact = START + 1 + bubble.impactTick();
        h.runAfterDelay(START, () -> boss.forceAttack(bubble, p));
        h.runAfterDelay(impact + TideTitan.BUBBLE_TICKS - 3, () -> {
            CoreTests.eq(h, 1, boss.bubbles().size(), "the bubble still holds");
            h.assertTrue(p.getAirSupply() <= p.getMaxAirSupply() / 10, "the breath nearly gone, " + p.getAirSupply());
        });
        h.runAfterDelay(impact + TideTitan.BUBBLE_TICKS + 2, () -> {
            CoreTests.eq(h, List.of(), boss.bubbles(), "bubbles after its time");
            h.assertTrue(h.getLevel().getEntitiesOfClass(TideBubble.class, boss.getBoundingBox().inflate(20)).isEmpty(), "no bubble entity left");
            done(h, boss, p);
            h.succeed();
        });
    }

    /** The bubble's creature dying, or its titan going, pops it at once. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = MECHANICS)
    public static void bubblePopsWithItsVictimOrTitan(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, MID);
        ServerPlayer q = Bosses2Tests.survivalPlayer(h, new Vec3(3.5, 2, 6.5));
        TideTitan boss = titan(h, TITAN_AT, 1);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        BossAttack bubble = boss.attack("bubble_prison");
        int impact = START + 1 + bubble.impactTick();
        TideBubble[] second = {null};
        h.runAfterDelay(START, () -> boss.forceAttack(bubble, p));
        h.runAfterDelay(impact + 2, () -> {
            CoreTests.eq(h, 1, boss.bubbles().size(), "a bubble round the player");
            p.kill();
        });
        h.runAfterDelay(impact + 4, () -> {
            CoreTests.eq(h, List.of(), boss.bubbles(), "the bubble of a dead player");
            second[0] = TideBubble.trap(boss, q, TideTitan.BUBBLE_TICKS);
            h.assertTrue(second[0] != null && !second[0].isRemoved(), "a bubble round the second player");
            AiRuleTests.unpin(boss);
            boss.discard();
        });
        h.runAfterDelay(impact + 6, () -> {
            h.assertTrue(second[0].isRemoved(), "the bubble went with its titan");
            for (ServerPlayer s : List.of(p, q)) h.getLevel().getServer().getPlayerList().remove(s);
            h.succeed();
        });
    }

    /**
     * The bubble frees its creature's hands (using an item on it passes through: eat, drink, block), takes it out of its
     * boat, and lets go when it is suddenly far away (an ender pearl, /tp) instead of pulling it back.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 120, batch = MECHANICS)
    public static void bubbleFreesHandsAndLetsGoFarAway(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, MID);
        TideTitan boss = titan(h, TITAN_AT, 1);
        boss.setNoAi(true);
        Boat boat = EntityType.BOAT.create(h.getLevel());
        Vec3 at = h.absoluteVec(MID);
        boat.moveTo(at.x, at.y, at.z, 0, 0);
        h.getLevel().addFreshEntity(boat);
        TideBubble[] bubble = {null};
        Vec3[] held = {null};
        h.runAfterDelay(2, () -> {
            h.assertTrue(p.startRiding(boat, true) && p.isPassenger(), "the player sits in a boat");
            bubble[0] = TideBubble.trap(boss, p, TideTitan.BUBBLE_TICKS);
            h.assertTrue(bubble[0] != null, "a bubble");
            h.assertFalse(p.isPassenger(), "taken out of its boat");
            CoreTests.eq(h, InteractionResult.PASS, bubble[0].interact(p, InteractionHand.MAIN_HAND), "using an item on the bubble");
        });
        h.runAfterDelay(6, () -> {
            h.assertFalse(p.isPassenger(), "not seated again");
            h.assertFalse(bubble[0].popped(), "the bubble holds");
            held[0] = p.position();
            p.teleportTo(p.getX() + 6, p.getY(), p.getZ());
        });
        h.runAfterDelay(8, () -> {
            h.assertTrue(bubble[0].popped(), "the bubble let go of a player 6 blocks away");
            h.assertTrue(p.position().distanceTo(held[0]) > 5, "and did not pull it back, " + p.position().distanceTo(held[0]));
            boat.discard();
            done(h, boss, p);
            h.succeed();
        });
    }

    /**
     * The titan's own trident flies through its bubble as through air: it neither pops the bubble nor is stopped by it.
     * Shot along the bubble's side, past the pig inside. In a batch of its own: the trident flies on.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 100, batch = "tide_bubble_trident")
    public static void titansTridentPassesThroughItsBubble(GameTestHelper h) {
        TideTitan boss = titan(h, new BlockPos(13, 1, 13), 1);
        boss.setNoAi(true);
        Pig pig = h.spawn(EntityType.PIG, new Vec3(6.5, 2, 6.5));
        pig.setNoAi(true);
        TideBubble[] bubble = {null};
        ThrownTrident[] trident = {null};
        double[] fromX = {0};
        h.runAfterDelay(2, () -> {
            bubble[0] = TideBubble.trap(boss, pig, 80);
            h.assertTrue(bubble[0] != null, "a bubble round the pig");
            AABB box = bubble[0].getBoundingBox();
            double z = pig.getZ() + 0.9, y = (box.minY + box.maxY) / 2; // through the bubble, beside the pig
            trident[0] = new ThrownTrident(h.getLevel(), boss, new ItemStack(Items.TRIDENT));
            trident[0].pickup = AbstractArrow.Pickup.DISALLOWED;
            trident[0].setNoGravity(true);
            trident[0].setPos(pig.getX() - 4, y, z);
            trident[0].shoot(1, 0, 0, 1.5f, 0f);
            fromX[0] = pig.getX();
            h.getLevel().addFreshEntity(trident[0]);
        });
        h.runAfterDelay(9, () -> {
            h.assertFalse(bubble[0].popped(), "the titan's trident did not pop its bubble");
            h.assertTrue(trident[0].getX() > fromX[0] + 3, "the trident flew on through it, at " + (trident[0].getX() - fromX[0]) + " past the pig");
            trident[0].discard();
            bubble[0].pop();
            pig.discard();
            AiRuleTests.unpin(boss);
            boss.discard();
            h.succeed();
        });
    }

    /**
     * The titan's trident let through its bubble does not tunnel through a wall right behind it: in the tick it crosses
     * the bubble its whole step also reaches past a one-block wall (the bubble round a pig standing against the wall),
     * and it stops in the wall instead of flying on beyond it. In a batch of its own.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 100, batch = "tide_bubble_wall")
    public static void titansTridentStopsAtAWallBehindItsBubble(GameTestHelper h) {
        TideTitan boss = titan(h, new BlockPos(13, 1, 13), 1);
        boss.setNoAi(true);
        List<BlockPos> wall = new ArrayList<>();
        for (int z = 5; z <= 8; z++) {
            for (int y = 2; y <= 4; y++) wall.add(new BlockPos(7, y, z));
        }
        for (BlockPos w : wall) h.setBlock(w, Blocks.STONE);
        Pig pig = h.spawn(EntityType.PIG, new Vec3(6.5, 2, 6.5)); // its far side 0.05 from the wall's face at x 7
        pig.setNoAi(true);
        TideBubble[] bubble = {null};
        ThrownTrident[] trident = {null};
        double[] wallFar = {0}, wallNear = {0};
        h.runAfterDelay(2, () -> {
            bubble[0] = TideBubble.trap(boss, pig, 80);
            h.assertTrue(bubble[0] != null, "a bubble round the pig");
            AABB box = bubble[0].getBoundingBox();
            // Beside the pig through the bubble; one 3-block step from 0.25 outside the bubble's (inflated) box ends past the wall.
            double z = pig.getZ() + 0.9, y = (box.minY + box.maxY) / 2, x = box.minX - 0.3 - 0.25;
            trident[0] = new ThrownTrident(h.getLevel(), boss, new ItemStack(Items.TRIDENT));
            trident[0].pickup = AbstractArrow.Pickup.DISALLOWED;
            trident[0].setNoGravity(true);
            trident[0].setPos(x, y, z);
            trident[0].shoot(1, 0, 0, 3.0f, 0f);
            wallFar[0] = h.absoluteVec(new Vec3(8, 0, 0)).x;
            wallNear[0] = h.absoluteVec(new Vec3(7, 0, 0)).x;
            h.assertTrue(x + 3.0 > wallFar[0], "the trident's first step would end past the wall");
            h.getLevel().addFreshEntity(trident[0]);
        });
        h.runAfterDelay(8, () -> {
            h.assertFalse(bubble[0].popped(), "the titan's trident did not pop its bubble");
            h.assertTrue(trident[0].getX() < wallFar[0], "the trident stopped at the wall, at " + (trident[0].getX() - wallFar[0]) + " from its far side");
            // ... in it, not bounced back off the bubble: it reached the wall's near face.
            h.assertTrue(trident[0].getX() >= wallNear[0], "the trident reached the wall, at " + (trident[0].getX() - wallNear[0]) + " from its near face");
            trident[0].discard();
            bubble[0].pop();
            pig.discard();
            AiRuleTests.unpin(boss);
            boss.discard();
            quietly(h, Blocks.AIR.defaultBlockState(), wall);
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ undertow and tsunami

    /**
     * undertow: a player 8 blocks away is dragged toward the titan (its velocity points at it, growing), and at the end
     * the water crashes round the titan: a player within its circle is hurt. Both stand on the floor (test players never
     * tick: {@code SafePush.sprintablePull} reads where they stand).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = MECHANICS)
    public static void undertowDragsAndCrashes(GameTestHelper h) {
        ServerPlayer far = Bosses2Tests.survivalPlayer(h, FAR);
        ServerPlayer near = Bosses2Tests.survivalPlayer(h, NEAR);
        TideTitan boss = titan(h, TITAN_AT, 2);
        target(h, boss, far);
        AiRuleTests.idle(boss);
        float[] nearHurt = tracker(h, boss, near);
        tracker(h, boss, far);
        BossAttack undertow = boss.attack("undertow");
        int impact = START + 1 + undertow.impactTick();
        h.runAfterDelay(START, () -> {
            for (ServerPlayer q : List.of(far, near)) q.setOnGround(true);
            boss.forceAttack(undertow, far);
        });
        h.runAfterDelay(impact + 6, () -> {
            Vec3 v = far.getDeltaMovement();
            h.assertTrue(v.z > 0.3 && Math.abs(v.x) < 0.2, "dragged south toward the titan, velocity " + v);
            nearHurt[0] = 0;
        });
        h.runAfterDelay(impact + TideTitan.UNDERTOW_PULL + 2, () -> {
            h.assertTrue(nearHurt[0] > 0, "the crash hurt the player beside the titan");
            done(h, boss, far, near);
            h.succeed();
        });
    }

    /** The tsunami's wall of water: a player on the ground in its band is hit, one flying over it is not. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 220, batch = MECHANICS, skyAccess = true)
    public static void tsunamiOnlyAJumpClears(GameTestHelper h) {
        ServerPlayer ground = Bosses2Tests.survivalPlayer(h, FAR);
        ServerPlayer high = flyer(h, new Vec3(10.5, 5, 4.5));
        TideTitan boss = titan(h, TITAN_AT, 2);
        target(h, boss, ground);
        AiRuleTests.idle(boss);
        float[] groundHurt = tracker(h, boss, ground), highHurt = tracker(h, boss, high);
        BossAttack tsunami = boss.attack("tsunami");
        h.runAfterDelay(START, () -> {
            groundHurt[0] = 0;
            highHurt[0] = 0;
            boss.forceAttack(tsunami, ground);
        });
        h.runAfterDelay(START + tsunami.duration() + 2, () -> {
            h.assertTrue(groundHurt[0] > 0, "the player on the ground was hit");
            CoreTests.eq(h, 0f, highHurt[0], "damage to the player above the wave");
            done(h, boss, ground, high);
            h.succeed();
        });
    }

    /**
     * The tsunami persists (LANE-GUIDE rule 20): its target dies as the wave begins to roll, and a player on the ground
     * further along its path is still hit, once (a lost target ended the run before, and its hits with it). In a batch
     * of its own.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 220, batch = "tide_tsunami_persists")
    public static void tsunamiOutlivesItsTarget(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, FAR);
        Pig pig = h.spawnWithNoFreeWill(EntityType.PIG, NEAR);
        TideTitan boss = titan(h, TITAN_AT, 2);
        AiRuleTests.idle(boss);
        AiRuleTests.pin(boss, pig);
        boss.setTarget(pig);
        h.onEachTick(() -> {
            if (boss.isAlive() && pig.isAlive()) boss.setTarget(pig);
        });
        float[] dealt = tracker(h, boss, p);
        BossAttack tsunami = boss.attack("tsunami");
        int impact = START + 1 + tsunami.impactTick();
        h.runAfterDelay(START, () -> {
            dealt[0] = 0;
            boss.forceAttack(tsunami, pig);
        });
        h.runAfterDelay(impact + 2, pig::kill);
        h.runAfterDelay(impact + 6, () -> {
            h.assertTrue(pig.isDeadOrDying(), "the target died");
            h.assertTrue(boss.currentAttack() == tsunami, "the tsunami rolls on without its target");
        });
        h.runAfterDelay(START + tsunami.duration() + 2, () -> {
            float want = (float) (12 * ModConfig.BOSS_DAMAGE_MULT.get());
            h.assertTrue(Math.abs(dealt[0] - want) < 0.01f, "the player further along was hit once after the target died, " + dealt[0] + " of " + want);
            pig.discard();
            done(h, boss, p);
            h.succeed();
        });
    }

    /**
     * The whirlpool persists (LANE-GUIDE rule 20): its target, a pig 5 blocks out, is killed 2 ticks after the impact;
     * the attack runs on, and a player inside its reach (8 blocks out, outside the eye) is still drawn in on the ticks
     * after that, up to the pull's end (a lost target ended the run before, and its pull with it). In a batch of its own
     * (the pull reaches 14 blocks).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "tide_whirlpool_persists")
    public static void whirlpoolOutlivesItsTarget(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, FAR);
        Pig pig = h.spawnWithNoFreeWill(EntityType.PIG, MID);
        TideTitan boss = titan(h, TITAN_AT, 0);
        AiRuleTests.idle(boss);
        AiRuleTests.pin(boss, pig);
        boss.setTarget(pig);
        h.onEachTick(() -> {
            if (boss.isAlive() && pig.isAlive()) boss.setTarget(pig);
        });
        BossAttack whirlpool = boss.attack("whirlpool");
        int impact = START + 1 + whirlpool.impactTick(), kill = impact + 2;
        Vec3 centre = h.absoluteVec(Vec3.atBottomCenterOf(TITAN_AT));
        int[] drawn = {0};
        // Test players never move: each tick reads the pull the whirlpool put into the player's velocity, then clears it.
        h.onEachTick(() -> {
            if (h.getTick() <= kill) return;
            Vec3 v = p.getDeltaMovement(), in = new Vec3(centre.x - p.getX(), 0, centre.z - p.getZ()).normalize();
            if (v.x * in.x + v.z * in.z > 0.01) drawn[0]++;
            p.setDeltaMovement(Vec3.ZERO);
        });
        h.runAfterDelay(START, () -> {
            p.setOnGround(true);
            p.setDeltaMovement(Vec3.ZERO);
            boss.forceAttack(whirlpool, pig);
        });
        h.runAfterDelay(kill, pig::kill);
        h.runAfterDelay(kill + 4, () -> {
            h.assertTrue(pig.isDeadOrDying(), "the target died");
            h.assertTrue(boss.currentAttack() == whirlpool, "the whirlpool runs on without its target");
        });
        h.runAfterDelay(START + whirlpool.duration() + 2, () -> {
            // the pull's ticks after the kill: 37 (activeTicks - 3); a run that ends with its target draws at most 1
            int want = whirlpool.activeTicks() - 10;
            h.assertTrue(drawn[0] >= want, "the player inside its reach was drawn in after the target died, on " + drawn[0]
                    + " ticks (at least " + want + ")");
            pig.discard();
            done(h, boss, p);
            h.succeed();
        });
    }

    /**
     * A wave's hit that the victim's damage cooldown swallows is not lost: the player took a stronger hit from elsewhere
     * just before the wave reached it (it ignores weaker hits for the next 10 ticks), the front passes it meanwhile, and
     * the wave's hit lands once the cooldown is over, while the wave still rolls, and only once. {@code hitAt}: ticks
     * after the impact of the stronger hit. In a batch of its own: the wave would give other tests' players a cooldown.
     */
    private static void immuneVictimIsHitLater(GameTestHelper h, String id, int phase, Vec3 playerAt, int hitAt, float damage) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, playerAt);
        TideTitan boss = titan(h, TITAN_AT, phase);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        float[] dealt = tracker(h, boss, p);
        BossAttack a = boss.attack(id);
        int impact = START + 1 + a.impactTick();
        h.runAfterDelay(START, () -> boss.forceAttack(a, p));
        h.runAfterDelay(impact + hitAt, () -> {
            dealt[0] = 0;
            h.assertTrue(p.hurt(h.getLevel().damageSources().generic(), 15), "the stronger hit landed");
        });
        h.runAfterDelay(impact + hitAt + 6, () -> CoreTests.eq(h, 0f, dealt[0], id + ": damage while the cooldown lasts"));
        h.runAfterDelay(START + a.duration() + 2, () -> {
            float want = (float) (damage * ModConfig.BOSS_DAMAGE_MULT.get());
            h.assertTrue(Math.abs(dealt[0] - want) < 0.01f, id + ": its hit landed once after the cooldown, " + dealt[0] + " of " + want);
            done(h, boss, p);
            h.succeed();
        });
    }

    /** The tidal wave on a player 3 blocks ahead: its crest passes on its third step, during the cooldown. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "tide_wave_immune")
    public static void immuneVictimTakesTheTidalWaveLater(GameTestHelper h) {
        immuneVictimIsHitLater(h, "tidal_wave", 0, NEAR, -1, 9);
    }

    /**
     * The tsunami on a player 8 blocks ahead: the crest's pass over it (its 13th to 17th step) decides, so its wall
     * reaches it on its 18th step, once the front has gone past (B1), during the cooldown.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 220, batch = "tide_tsunami_immune")
    public static void immuneVictimTakesTheTsunamiLater(GameTestHelper h) {
        immuneVictimIsHitLater(h, "tsunami", 2, FAR, 16, 12);
    }

    /**
     * A player's own push per tick (blocks): wading or swimming, walking and sprinting on land (movement speed 0.02, 0.1,
     * 0.13 times the 0.98 input; on ground of friction 0.6 the input factor 0.216 / 0.6^3 is 1); and the friction kept per
     * tick (water's, land's 0.6 x 0.91).
     */
    private static final double WADE = 0.0196, WALK = 0.098, SPRINT = 0.127, WATER_FRICTION = 0.8, LAND_FRICTION = 0.546;
    /** The friction a sprint-swimmer keeps per tick (vanilla's travel: 0.9 for the water's 0.8); its push is a wader's. */
    private static final double SWIM_SPRINT_FRICTION = 0.9;

    /**
     * One tick of a player against a pull, as the game moves it (test players have no physics of their own). The server
     * keeps its own copy of a player's velocity, which only the pull and friction change: it never hears the player's
     * input, and every tick's motion packet (the pull marks the player) replaces the client's velocity with it. So the
     * player's own push counts for that one tick only: the server's velocity, this tick's pull in it, loses its friction,
     * and the player moves by it plus one tick of its own push, away from the titan.
     */
    private static void pulledTick(ServerPlayer q, Vec3 centre, double ownPush, double friction) {
        Vec3 v = q.getDeltaMovement().multiply(friction, 0, friction);
        Vec3 away = new Vec3(q.getX() - centre.x, 0, q.getZ() - centre.z).normalize();
        q.setPos(q.getX() + v.x + away.x * ownPush, q.getY(), q.getZ() + v.z + away.z * ownPush);
        q.setDeltaMovement(v.x, 0, v.z);
    }

    /**
     * A pull ({@code id}) on two players {@code start} blocks from the titan: one moving away from it with its own push
     * {@code ownPush} a tick, one standing still, both moved by {@link #pulledTick} through the pull's 40 ticks
     * ({@code friction}: water's or land's). With {@code tide} the tide rises first (both stand in it). {@code check} gets
     * the start and the two distances as the pull ends. In a batch of its own (the tide, or the wide pull).
     */
    private static void pullRun(GameTestHelper h, String id, boolean tide, double ownPush, double friction, double start, PullCheck check) {
        pullRun(h, id, tide, false, ownPush, friction, friction, start, check);
    }

    /**
     * {@link #pullRun(GameTestHelper, String, boolean, double, double, double, PullCheck)} with the mover sprinting
     * ({@code sprint}: it sprints as the pull starts) at its own friction ({@code moverFriction}: a sprint-swimmer keeps
     * 0.9), the one standing still at {@code standerFriction}.
     */
    private static void pullRun(GameTestHelper h, String id, boolean tide, boolean sprint, double ownPush, double moverFriction,
                                double standerFriction, double start, PullCheck check) {
        Vec3 c = h.absoluteVec(Vec3.atBottomCenterOf(TITAN_AT));
        Vec3 rel = Vec3.atBottomCenterOf(TITAN_AT);
        ServerPlayer mover = Bosses2Tests.survivalPlayer(h, new Vec3(rel.x, 2, rel.z - start));
        ServerPlayer stander = Bosses2Tests.survivalPlayer(h, new Vec3(rel.x - start, 2, rel.z));
        TideTitan[] boss = {titan(h, TITAN_AT, 2)};
        target(h, boss, mover);
        AiRuleTests.idle(boss[0]);
        tracker(h, boss[0], mover);
        tracker(h, boss[0], stander);
        if (tide) risingTide(h, boss, mover);
        BossAttack pull = boss[0].attack(id);
        int pullStart = tide ? START + boss[0].attack("rising_tide").duration() + 2 : START;
        int pullImpact = pullStart + 1 + pull.impactTick(), pullEnd = pullImpact + 39;
        double[] end = {0, 0};
        h.runAfterDelay(pullStart, () -> {
            boolean wet = h.getLevel().getFluidState(mover.blockPosition()).isSource() && h.getLevel().getFluidState(stander.blockPosition()).isSource();
            h.assertTrue(wet == tide, tide ? "both players stand in the tide" : "both players stand on dry ground");
            AiRuleTests.idle(boss[0]);
            for (ServerPlayer q : List.of(mover, stander)) {
                // Test players never tick: one tick makes them see the water they stand in (isInWater, as walkablePull
                // reads it), and they stand on the floor.
                if (tide) q.doTick();
                q.setOnGround(true);
                q.setDeltaMovement(Vec3.ZERO);
            }
            mover.setSprinting(sprint);
            boss[0].forceAttack(pull, mover);
        });
        for (int t = pullImpact; t <= pullEnd; t++) {
            int tick = t;
            h.runAfterDelay(t, () -> {
                pulledTick(mover, c, ownPush, moverFriction);
                pulledTick(stander, c, 0, standerFriction);
                if (tick == pullEnd) {
                    end[0] = mover.position().subtract(c).horizontalDistance();
                    end[1] = stander.position().subtract(c).horizontalDistance();
                }
            });
        }
        h.runAfterDelay(pullEnd + 1, () -> {
            check.check(start, end[0], end[1]);
            done(h, boss[0], mover, stander);
            h.succeed();
        });
    }

    @FunctionalInterface
    private interface PullCheck {
        void check(double start, double mover, double stander);
    }

    /**
     * The undertow in the tide: its pull goes through {@code SafePush.sprintablePull}, so in water it settles at 0.9 of a
     * sprint-swimmer's own push (0.0196, as a wader's; the sprint keeps 0.9 of its speed for 0.8, which piled the pull
     * up to 0.081 before): swimming out with the sprint gets away (about 0.2 blocks), standing still is drawn in (about
     * 0.6); both stay out of its crash.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 260, batch = "tide_pull_undertow_tide")
    public static void sprintSwimmerEscapesTheUndertowInTheTide(GameTestHelper h) {
        pullRun(h, "undertow", true, true, WADE, SWIM_SPRINT_FRICTION, WATER_FRICTION, 7, (start, swimmer, stander) -> {
            h.assertTrue(swimmer > start + 0.1, "the sprint-swimmer got away, from " + start + " to " + swimmer);
            h.assertTrue(stander < start - 0.3, "standing still is drawn in, from " + start + " to " + stander);
            h.assertTrue(swimmer > TideTitan.UNDERTOW_CRASH && stander > TideTitan.UNDERTOW_CRASH,
                    "from " + start + " blocks both stay out of the crash: " + swimmer + ", " + stander);
        });
    }

    /**
     * The whirlpool in the tide: its pull goes through {@code SafePush.walkablePull}, so in water it settles at 0.9 of a
     * wader's own push: wading against it gets away (slowly), standing still is drawn in; both stay out of its eye.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 260, batch = "tide_pull_whirlpool_tide")
    public static void wadingEscapesTheWhirlpoolInTheTide(GameTestHelper h) {
        pullRun(h, "whirlpool", true, WADE, WATER_FRICTION, 7, (start, wader, stander) -> {
            h.assertTrue(wader >= start, "the wader is not drawn in, from " + start + " to " + wader);
            h.assertTrue(stander < start - 0.3, "standing still is drawn in, from " + start + " to " + stander);
            h.assertTrue(wader > 3.5 && stander > 3.5, "both stay out of the eye: " + wader + ", " + stander);
        });
    }

    /**
     * The undertow on land: a player sprinting against it gets away ("run against the pull": about 0.9 blocks), standing
     * still is drawn in (about 4.2 blocks).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "tide_pull_undertow_land")
    public static void sprinterEscapesTheUndertowOnLand(GameTestHelper h) {
        pullRun(h, "undertow", false, SPRINT, LAND_FRICTION, 8, (start, sprinter, stander) -> {
            h.assertTrue(sprinter > start + 0.5, "the sprinter got away, from " + start + " to " + sprinter);
            h.assertTrue(stander < start - 3.5, "standing still is drawn in, from " + start + " to " + stander);
        });
    }

    /** The undertow on land: walking against it is not enough, it is drawn in slowly (about 0.3 blocks over the 2 s). */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "tide_pull_undertow_walk")
    public static void walkerIsDrawnInSlowlyByTheUndertowOnLand(GameTestHelper h) {
        pullRun(h, "undertow", false, WALK, LAND_FRICTION, 8, (start, walker, stander) -> {
            h.assertTrue(walker < start && walker > start - 1, "the walker is drawn in slowly, from " + start + " to " + walker);
            h.assertTrue(walker > stander + 3, "far less than standing still: " + walker + " against " + stander);
        });
    }

    /** The whirlpool on land: a player sprinting against it gets away, standing still is drawn in. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "tide_pull_whirlpool_land")
    public static void sprinterEscapesTheWhirlpoolOnLand(GameTestHelper h) {
        pullRun(h, "whirlpool", false, SPRINT, LAND_FRICTION, 8, (start, sprinter, stander) -> {
            h.assertTrue(sprinter > start + 0.5, "the sprinter got away, from " + start + " to " + sprinter);
            h.assertTrue(stander < start - 2, "standing still is drawn in, from " + start + " to " + stander);
        });
    }

    /**
     * The whirlpool on land is still strong: walking against it (0.098 a tick) only just gets away (its draw, under
     * walkablePull's land cap, settles at 0.088), far less than a sprinter, and standing still is drawn in.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "tide_pull_whirlpool_walk")
    public static void walkerBarelyEscapesTheWhirlpoolOnLand(GameTestHelper h) {
        pullRun(h, "whirlpool", false, WALK, LAND_FRICTION, 8, (start, walker, stander) -> {
            h.assertTrue(walker > start - 0.05 && walker < start + 1, "the walker only just gets away, from " + start + " to " + walker);
            h.assertTrue(stander < start - 2, "standing still is drawn in, from " + start + " to " + stander);
        });
    }

    /**
     * Away from plain land the whirlpool's pull is {@code SafePush.walkablePull} of it, per victim (trap 10, modelled as
     * {@link PullMedia} does): a player walking out on packed ice and one in the air (a sprint-jump's flight, held), 6
     * blocks off its middle, are never drawn closer; on a pig in a pool of water the pull settles below a swimmer's
     * push. Before, the 0.09 land pull settled at 0.73 on ice and 0.91 in the air against their own 0.023 and 0.020.
     * In a batch of its own (the pull reaches 14 blocks).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "tide_pull_whirlpool_media")
    public static void whirlpoolCanBeWalkedOutOffLand(GameTestHelper h) {
        PullMedia media = new PullMedia(h);
        PullMedia.Walker onIce = media.iceWalker(new Vec3(2.5, 2, 11.5), 1, 4, 10, 12);   // 6 west of the titan, on ice
        PullMedia.Walker inAir = media.airWalker(new Vec3(14.5, 3, 11.5));                 // 6 east of it, a jump up
        net.minecraft.world.entity.animal.Pig swimmer = media.waterPig(8, 4);              // 7 north of it, in a pool
        TideTitan boss = titan(h, TITAN_AT, 2);
        boss.setNoAi(true);
        AiRuleTests.idle(boss);
        net.minecraft.world.entity.animal.Pig pig = h.spawn(EntityType.PIG, new Vec3(8.5, 2, 13.5));
        pig.setNoAi(true);
        pig.setInvulnerable(true);
        BossAttack a = boss.attack("whirlpool");
        double[] inward = {0};
        boolean[] running = {false};
        int[] ticks = {0};
        Vec3[] centre = {null};
        h.onEachTick(() -> {
            if (!running[0]) return;
            ticks[0]++;
            media.tick(centre[0]);
            if (ticks[0] > a.impactTick() + 10) {
                Vec3 v = swimmer.getDeltaMovement(), in = new Vec3(centre[0].x - swimmer.getX(), 0, centre[0].z - swimmer.getZ()).normalize();
                inward[0] = Math.max(inward[0], v.x * in.x + v.z * in.z);
            }
        });
        h.runAfterDelay(START, () -> {
            boss.setNoAi(false);
            for (PullMedia.Walker w : media.walkers) w.p.setDeltaMovement(Vec3.ZERO);
            centre[0] = boss.position();
            boss.setTarget(pig);
            boss.forceAttack(a, pig);
            running[0] = true;
        });
        h.runAfterDelay(START + a.duration() + 2, () -> {
            for (PullMedia.Walker w : List.of(onIce, inAir)) {
                h.assertTrue(w.closest > 5.95, w.where + ": the walker is never drawn closer than it began (6): " + w.closest);
            }
            // Read after the titan's push of the tick (the pig ticks first): its settled pull is that less the water's drag.
            double settled = inward[0] * PullMedia.WATER;
            h.assertTrue(settled > 0.001 && settled < PullMedia.WATER_PUSH, "in water: the pig's pull settles below a swimmer's push "
                    + PullMedia.WATER_PUSH + ": " + settled);
            pig.discard();
            AiRuleTests.unpin(boss);
            boss.discard();
            media.cleanUp();
            h.succeed();
        });
    }

    /**
     * Away from plain land the undertow's pull is {@code SafePush.sprintablePull} of it, per victim (trap 10, modelled as
     * {@link PullMedia} does): it settles at 0.9 of a sprinter's own push there, so a player sprinting out on packed ice
     * and one in the air (a sprint-jump's flight, held), 6 blocks off its middle, are never drawn closer, while the pull
     * they feel settles above a walker's push there (the undertow stays one to sprint out of). Before, the 0.09 land pull
     * settled at 0.74 on ice and 0.91 in the air against their sprint of 0.029 and 0.0255. Timed by the titan's clock; in
     * a batch of its own (the pull reaches 16 blocks).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 260, batch = "tide_pull_undertow_media")
    public static void undertowCanBeSprintedOutOffLand(GameTestHelper h) {
        PullMedia media = new PullMedia(h);
        PullMedia.Walker onIce = media.iceSprinter(new Vec3(2.5, 2, 11.5), 1, 4, 10, 12);   // 6 west of the titan, on ice
        PullMedia.Walker inAir = media.airSprinter(new Vec3(14.5, 3, 11.5));                 // 6 east of it, a jump up
        TideTitan boss = titan(h, TITAN_AT, 2);
        BossClock clock = BossClock.of(h, boss);
        boss.setNoAi(true);
        AiRuleTests.idle(boss);
        Pig pig = h.spawn(EntityType.PIG, new Vec3(8.5, 2, 13.5));
        pig.setNoAi(true);
        pig.setInvulnerable(true);
        BossAttack a = boss.attack("undertow");
        Map<PullMedia.Walker, Double> settled = new HashMap<>();
        boolean[] running = {false};
        Vec3[] centre = {null};
        h.onEachTick(() -> {
            if (!running[0]) return;
            media.tick(centre[0]);
            for (PullMedia.Walker w : media.walkers) settled.merge(w, w.settled, Math::max);
        });
        clock.at(START, () -> {
            boss.setNoAi(false);
            for (PullMedia.Walker w : media.walkers) w.p.setDeltaMovement(Vec3.ZERO);
            centre[0] = boss.position();
            boss.setTarget(pig);
            boss.forceAttack(a, pig);
            running[0] = true;
        });
        clock.at(START + a.duration() + 2, () -> {
            double[][] pushes = {{PullMedia.SPRINT_ICE, PullMedia.WALK_ICE}, {PullMedia.AIR_SPRINT, PullMedia.AIR_PUSH}};
            List<PullMedia.Walker> sprinters = List.of(onIce, inAir);
            for (int n = 0; n < 2; n++) {
                PullMedia.Walker w = sprinters.get(n);
                double u = settled.getOrDefault(w, 0.0), sprint = pushes[n][0], walk = pushes[n][1];
                h.assertTrue(w.closest > 5.95, w.where + ": the sprinter is never drawn closer than it began (6): " + w.closest);
                h.assertTrue(u < 0.9 * sprint + 1e-6, w.where + ": the pull settles at " + u + ", within 0.9 of the sprint's push " + sprint);
                h.assertTrue(u > walk, w.where + ": and above a walker's push " + walk + ": " + u);
            }
            pig.discard();
            AiRuleTests.unpin(boss);
            boss.discard();
            media.cleanUp();
            h.succeed();
        });
    }

    /**
     * In the tide there is no jumping, but swimming up clears the tsunami: a swimmer at the surface (off the floor, its
     * eyes above the water) is not hit, a player standing on the floor in the water is. In a batch of its own.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 260, batch = "tide_tsunami_swim")
    public static void surfacedSwimmerClearsTheTsunami(GameTestHelper h) {
        ServerPlayer ground = Bosses2Tests.survivalPlayer(h, FAR);
        Vec3 surface = new Vec3(11.5, 2.5, 4.5);
        ServerPlayer swimmer = Bosses2Tests.survivalPlayer(h, surface);
        TideTitan[] boss = {titan(h, TITAN_AT, 2)};
        target(h, boss, ground);
        AiRuleTests.idle(boss[0]);
        float[] groundHurt = tracker(h, boss[0], ground), swimmerHurt = tracker(h, boss[0], swimmer);
        h.onEachTick(() -> { // it keeps itself at the surface
            Vec3 at = h.absoluteVec(surface);
            swimmer.setPos(at.x, at.y, at.z);
            swimmer.setDeltaMovement(Vec3.ZERO);
        });
        risingTide(h, boss, ground);
        BossAttack tsunami = boss[0].attack("tsunami");
        int at = START + boss[0].attack("rising_tide").duration() + 2;
        h.runAfterDelay(at, () -> {
            h.assertTrue(boss[0].hasTide(), "the tide stands, two blocks high");
            groundHurt[0] = 0;
            swimmerHurt[0] = 0;
            AiRuleTests.idle(boss[0]);
            boss[0].forceAttack(tsunami, ground);
        });
        h.runAfterDelay(at + tsunami.duration() + 2, () -> {
            h.assertTrue(groundHurt[0] > 0, "the player standing in the water was hit");
            CoreTests.eq(h, 0f, swimmerHurt[0], "damage to the swimmer at the surface");
            done(h, boss[0], ground, swimmer);
            h.succeed();
        });
    }

    /** Chunks a test forced to load (players far past its floor must be in loaded chunks to be found), or empty. */
    private static final List<net.minecraft.world.level.ChunkPos> forced = new ArrayList<>();

    @AfterBatch(batch = "tide_tsunami_end")
    public static void unforceChunks(ServerLevel level) {
        for (var c : forced) level.setChunkForced(c.x, c.z, false);
        forced.clear();
    }

    /**
     * The tsunami hits only inside the zone it showed: a player on the ground just past its far end is not hit, one just
     * inside it is (its last steps reach there). Their chunks, 26 blocks past the floor, are forced to load for the test.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 220, batch = "tide_tsunami_end")
    public static void tsunamiHitsOnlyInsideItsZone(GameTestHelper h) {
        double past = 0.25;
        List<BlockPos> under = List.of(new BlockPos(8, 1, -16), new BlockPos(8, 1, -15), new BlockPos(5, 1, -15));
        for (BlockPos u : under) {
            var c = new net.minecraft.world.level.ChunkPos(h.absolutePos(u));
            if (!forced.contains(c) && h.getLevel().setChunkForced(c.x, c.z, true)) forced.add(c);
            h.setBlock(u, Blocks.STONE);
        }
        Vec3 titanAt = Vec3.atBottomCenterOf(TITAN_AT);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, titanAt.z - 26.4 - past));
        ServerPlayer inside = Bosses2Tests.survivalPlayer(h, new Vec3(5.5, 2, titanAt.z - 26.4 + 0.3));
        TideTitan boss = titan(h, TITAN_AT, 2);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        float[] hurt = tracker(h, boss, p), insideHurt = tracker(h, boss, inside);
        BossAttack tsunami = boss.attack("tsunami");
        h.runAfterDelay(START, () -> {
            hurt[0] = 0;
            insideHurt[0] = 0;
            boss.forceAttack(tsunami, p);
        });
        h.runAfterDelay(START + tsunami.duration() + 1, () -> h.assertTrue(insideHurt[0] > 0, "the player just inside the zone's end was hit"));
        h.runAfterDelay(START + 3, () -> {
            List<WarningZone> lines = h.getLevel().getEntitiesOfClass(WarningZone.class, boss.getBoundingBox().inflate(40), z -> z.shape() == Telegraph.Shape.LINE);
            h.assertTrue(lines.stream().anyMatch(z -> Math.abs(z.length() - 26.4) < 0.01), "its zone is 26.4 long");
        });
        h.runAfterDelay(START + tsunami.duration() + 2, () -> {
            CoreTests.eq(h, 0f, hurt[0], "damage to the player " + past + " past the zone's end");
            done(h, boss, p, inside);
            quietly(h, Blocks.AIR.defaultBlockState(), under);
            unforceChunks(h.getLevel());
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ the tide

    /** The titan saved and loaded again (a chunk unload and load): a new entity with the same UUID and saved data. */
    private static TideTitan reload(GameTestHelper h, TideTitan boss, ServerPlayer target) {
        CompoundTag saved = boss.saveWithoutId(new CompoundTag());
        AiRuleTests.unpin(boss);
        boss.setRemoved(net.minecraft.world.entity.Entity.RemovalReason.UNLOADED_TO_CHUNK);
        TideTitan back = Titans.TIDE_TITAN.get().create(h.getLevel());
        back.load(saved);
        h.getLevel().addFreshEntity(back);
        AiRuleTests.pin(back, target);
        back.setTarget(target);
        AiRuleTests.idle(back);
        return back;
    }

    /**
     * rising_tide over the floor, through a reload: water sources go only into the air over the floor, held in by the
     * reef wall (every water block an edit tagged tide, no flowing water anywhere, a natural water source sunk in the
     * floor left as it is), stage 3 adds the second layer. Halfway, the titan is saved and loaded again: it finds its
     * reef wall by the tag, and the tide drains on time, after {@link TideTitan#TIDE_TICKS}: no water left, flowing or
     * not, and every block as before. In a batch of its own: the reef reaches past the floor.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 820, batch = "tide_flood")
    public static void tideFloodsHeldInAndDrains(GameTestHelper h) {
        // A natural water source sunk into the floor (stone under it: below the test floor there is air).
        BlockPos naturalRel = new BlockPos(3, 1, 8), underRel = naturalRel.below();
        BlockState under = h.getBlockState(underRel);
        h.setBlock(underRel, Blocks.STONE);
        h.setBlock(naturalRel, Blocks.WATER);
        BlockPos natural = h.absolutePos(naturalRel);
        Map<BlockPos, BlockState> before = snapshot(h);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 2.5));
        TideTitan[] boss = {titan(h, new BlockPos(8, 1, 8), 2)};
        target(h, boss, p);
        AiRuleTests.idle(boss[0]);
        BossAttack tide = boss[0].attack("rising_tide");
        int impact = START + 1 + tide.impactTick();
        h.runAfterDelay(START, () -> boss[0].forceAttack(tide, p));
        h.runAfterDelay(impact + TideTitan.TIDE_LAYER_DELAY + 12, () -> {
            CoreTests.eq(h, List.of(), water(h, true), "flowing water (the fluids have ticked)");
            List<BlockPos> all = water(h, false);
            all.remove(natural);
            Set<BlockPos> edits = new HashSet<>(boss[0].arena().positions(TideTitan.TIDE));
            edits.addAll(boss[0].arena().positions(TideTitan.TIDE_HIGH));
            h.assertTrue(all.size() > 150, "the tide stands, " + all.size() + " water blocks");
            List<BlockPos> stray = all.stream().filter(q -> !edits.contains(q)).limit(5).toList();
            CoreTests.eq(h, List.of(), stray, "water that is no tide edit");
            BlockPos low = h.absolutePos(new BlockPos(8, 2, 4)), high = low.above();
            h.assertTrue(h.getLevel().getFluidState(low).isSource() && h.getLevel().getFluidState(high).isSource(), "two layers in stage 3");
            h.assertTrue(h.getLevel().getFluidState(natural).isSource() && !edits.contains(natural), "the natural water is left as it was");
            h.assertTrue(h.getLevel().getBlockState(natural.above()).is(TideTitan.REEF.getBlock()), "the reef wall closes over the natural water");
            h.assertTrue(!boss[0].tideReef().isEmpty() && boss[0].tideReef().stream().allMatch(q -> h.getLevel().getBlockState(q).is(TideTitan.REEF.getBlock())),
                    "the reef wall stands");
        });
        h.runAfterDelay(impact + TideTitan.TIDE_TICKS / 2, () -> {
            boss[0] = reload(h, boss[0], p);
            h.assertTrue(boss[0].hasTide(), "after the reload the titan finds its tide by the tag");
        });
        h.runAfterDelay(impact + TideTitan.TIDE_TICKS + 12, () -> {
            CoreTests.eq(h, List.of(natural), water(h, false), "water left after the tide drained (the natural source only)");
            h.assertFalse(boss[0].hasTide(), "no tide");
            CoreTests.eq(h, List.of(), changes(h, before), "blocks that differ after the tide");
            done(h, boss[0], p);
            CoreTests.eq(h, List.of(), changes(h, before), "blocks that differ once the titan is gone");
            h.setBlock(naturalRel, Blocks.STONE);
            h.setBlock(underRel, under);
            h.succeed();
        });
    }

    /**
     * A gap in the reef wall (a player breaks a block of it) drains the whole tide on the next tick, before any water
     * could flow out: then no water anywhere, also after the fluids have ticked.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "tide_gap")
    public static void reefGapDrainsTheTide(GameTestHelper h) {
        Map<BlockPos, BlockState> before = snapshot(h);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 2.5));
        TideTitan boss = titan(h, new BlockPos(8, 1, 8), 1);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        BossAttack tide = boss.attack("rising_tide");
        int impact = START + 1 + tide.impactTick();
        h.runAfterDelay(START, () -> boss.forceAttack(tide, p));
        h.runAfterDelay(impact + 8, () -> {
            h.assertTrue(boss.hasTide(), "the tide stands");
            BlockPos gap = boss.tideReef().get(0);
            h.getLevel().destroyBlock(gap, false); // as a player breaks it: neighbours woken
        });
        h.runAfterDelay(impact + 10, () -> {
            h.assertFalse(boss.hasTide(), "the gap drained the tide");
            CoreTests.eq(h, List.of(), water(h, false), "water right after");
        });
        h.runAfterDelay(impact + 25, () -> {
            CoreTests.eq(h, List.of(), water(h, false), "water once the fluids have ticked");
            done(h, boss, p);
            CoreTests.eq(h, List.of(), changes(h, before), "blocks that differ once the titan is gone");
            h.succeed();
        });
    }

    /**
     * Waterloggable blocks beside the tide stay dry: vanilla makes a water source in a cell with two source neighbours
     * over solid ground, and a fence or a slab takes one (it would pour water for ever once the tide drained). A fence
     * post and a bottom slab inside the planned pool, and a fence on a one-block step at its edge (beside the second
     * layer): the tide shrinks away from each, none is waterlogged 10 ticks after the second layer rose, no water flows,
     * and after the drain no water is left anywhere. In a batch of its own: the reef reaches past the floor.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "tide_waterlog")
    public static void tideKeepsWaterloggablesDry(GameTestHelper h) {
        BlockPos fence = new BlockPos(5, 2, 8), slab = new BlockPos(11, 2, 8), step = new BlockPos(8, 2, 4), stepFence = step.above();
        h.setBlock(fence, Blocks.OAK_FENCE);
        h.setBlock(slab, Blocks.STONE_SLAB);
        h.setBlock(step, Blocks.STONE);
        h.setBlock(stepFence, Blocks.OAK_FENCE);
        List<BlockPos> dry = List.of(fence, slab, stepFence);
        Map<BlockPos, BlockState> before = snapshot(h);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 1.5));
        TideTitan[] boss = {titan(h, new BlockPos(8, 1, 8), 2)};
        target(h, boss, p);
        AiRuleTests.idle(boss[0]);
        int impact = risingTide(h, boss, p);
        h.runAfterDelay(impact + TideTitan.TIDE_LAYER_DELAY + 10, () -> {
            h.assertTrue(boss[0].hasTide(), "the tide stands");
            BlockPos low = h.absolutePos(new BlockPos(8, 2, 12));
            h.assertTrue(h.getLevel().getFluidState(low).isSource() && h.getLevel().getFluidState(low.above()).isSource(), "two layers");
            CoreTests.eq(h, List.of(), soaked(h, dry), "waterlogged blocks 10 ticks after the second layer rose");
            onlyTideWater(h, boss[0]);
            h.getLevel().destroyBlock(boss[0].tideReef().get(0), false); // a gap in the reef: the tide drains
        });
        h.runAfterDelay(impact + TideTitan.TIDE_LAYER_DELAY + 25, () -> {
            h.assertFalse(boss[0].hasTide(), "the tide drained");
            CoreTests.eq(h, List.of(), water(h, false), "water after the drain");
            CoreTests.eq(h, List.of(), soaked(h, dry), "waterlogged blocks after the drain");
            done(h, boss[0], p);
            CoreTests.eq(h, List.of(), changes(h, before), "blocks that differ once the titan is gone");
            quietly(h, Blocks.AIR.defaultBlockState(), List.of(fence, slab, stepFence, step));
            h.succeed();
        });
    }

    /**
     * A tide closed by walls all round has no reef wall, and is watched all the same: both layers rise in a courtyard of
     * walls along the floor's edges, and breaking one wall block drains the whole tide on the next tick, before any water
     * could flow out. In a batch of its own.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "tide_courtyard")
    public static void courtyardTideWithoutReefIsWatched(GameTestHelper h) {
        Set<BlockPos> wallSet = new HashSet<>();
        for (int i = 0; i < 16; i++) {
            for (int y = 2; y <= 3; y++) {
                wallSet.addAll(List.of(new BlockPos(i, y, 0), new BlockPos(i, y, 15), new BlockPos(0, y, i), new BlockPos(15, y, i)));
            }
        }
        List<BlockPos> walls = List.copyOf(wallSet);
        for (BlockPos w : walls) h.setBlock(w, Blocks.STONE_BRICKS);
        BlockPos broken = new BlockPos(0, 2, 8);
        Map<BlockPos, BlockState> before = snapshot(h);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 3.5));
        TideTitan[] boss = {titan(h, new BlockPos(8, 1, 8), 2)};
        target(h, boss, p);
        AiRuleTests.idle(boss[0]);
        int impact = risingTide(h, boss, p);
        int up = impact + TideTitan.TIDE_LAYER_DELAY + 4;
        h.runAfterDelay(up, () -> {
            h.assertTrue(boss[0].hasTide(), "the courtyard's tide stands");
            CoreTests.eq(h, List.of(), boss[0].tideReef(), "its reef wall (the walls close it)");
            BlockPos low = h.absolutePos(new BlockPos(8, 2, 12));
            h.assertTrue(h.getLevel().getFluidState(low).isSource() && h.getLevel().getFluidState(low.above()).isSource(), "both layers rose");
            h.getLevel().destroyBlock(h.absolutePos(broken), false);
        });
        h.runAfterDelay(up + 1, () -> {
            h.assertFalse(boss[0].hasTide(), "the broken wall drained the tide");
            CoreTests.eq(h, List.of(), water(h, false), "water right after");
        });
        h.runAfterDelay(up + 16, () -> {
            CoreTests.eq(h, List.of(), water(h, false), "water once the fluids have ticked");
            done(h, boss[0], p);
            quietly(h, Blocks.STONE_BRICKS.defaultBlockState(), List.of(broken));
            CoreTests.eq(h, List.of(), changes(h, before), "blocks that differ once the titan is gone");
            quietly(h, Blocks.AIR.defaultBlockState(), walls);
            h.succeed();
        });
    }

    /**
     * Something the tide's closure rests on breaks (a player digs, a piston pulls, a creeper): the whole tide drains on
     * the next tick, before water first moves. {@code breach} breaks it; {@code reload} saves and loads the titan first, so
     * it finds its water again from the saved record.
     */
    private static void breachDrainsTheTide(GameTestHelper h, BlockPos breach, boolean reload) {
        BlockPos pillar = new BlockPos(5, 2, 8); // a wall of the player's inside the pool: water all round it, no reef
        h.setBlock(pillar, Blocks.STONE_BRICKS);
        Map<BlockPos, BlockState> before = snapshot(h);
        BlockState broken = h.getBlockState(breach);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 2.5));
        TideTitan[] boss = {titan(h, new BlockPos(8, 1, 8), 1)};
        target(h, boss, p);
        AiRuleTests.idle(boss[0]);
        int impact = risingTide(h, boss, p);
        if (reload) h.runAfterDelay(impact + 6, () -> boss[0] = reload(h, boss[0], p));
        h.runAfterDelay(impact + 10, () -> {
            h.assertTrue(boss[0].hasTide(), "the tide stands");
            h.assertTrue(h.getLevel().getFluidState(h.absolutePos(new BlockPos(4, 2, 8))).isSource()
                    && h.getLevel().getFluidState(h.absolutePos(new BlockPos(6, 2, 8))).isSource(), "water both sides of the wall");
            h.getLevel().destroyBlock(h.absolutePos(breach), false); // as a player breaks it: neighbours woken
        });
        h.runAfterDelay(impact + 11, () -> {
            h.assertFalse(boss[0].hasTide(), "the breach drained the tide");
            CoreTests.eq(h, List.of(), water(h, false), "water right after");
        });
        h.runAfterDelay(impact + 26, () -> {
            CoreTests.eq(h, List.of(), water(h, false), "water once the fluids have ticked");
            done(h, boss[0], p);
            quietly(h, broken, List.of(breach));
            CoreTests.eq(h, List.of(), changes(h, before), "blocks that differ once the titan is gone");
            quietly(h, Blocks.AIR.defaultBlockState(), List.of(pillar));
            h.succeed();
        });
    }

    /** A floor block under the water dug out: the tide drains on the next tick (below the test floor is air). */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "tide_floor_dug")
    public static void floorDugUnderTheTideDrainsIt(GameTestHelper h) {
        breachDrainsTheTide(h, new BlockPos(8, 1, 4), false);
    }

    /** A wall the tide rests on (no reef there) broken: the tide drains on the next tick. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "tide_side_wall")
    public static void sideWallBrokenDrainsTheTide(GameTestHelper h) {
        breachDrainsTheTide(h, new BlockPos(5, 2, 8), false);
    }

    /** After a reload the titan still watches its tide: a floor block dug out drains it on the next tick. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "tide_reload_breach")
    public static void breachAfterAReloadDrainsTheTide(GameTestHelper h) {
        breachDrainsTheTide(h, new BlockPos(11, 1, 5), true);
    }

    /**
     * A player's slab put into the tide's water is waterlogged by it; the tide's drain takes that water too (also after
     * a reload, which finds the slab beside its water), so the slab pours nothing afterwards. Meanwhile the slab is no
     * gap in the tide. In a batch of its own.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "tide_slab")
    public static void slabInTheTideIsDriedWithIt(GameTestHelper h) {
        Map<BlockPos, BlockState> before = snapshot(h);
        BlockPos slab = new BlockPos(5, 2, 5);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 2.5));
        TideTitan[] boss = {titan(h, new BlockPos(8, 1, 8), 1)};
        target(h, boss, p);
        AiRuleTests.idle(boss[0]);
        int impact = risingTide(h, boss, p);
        h.runAfterDelay(impact + 6, () -> {
            h.assertTrue(h.getLevel().getFluidState(h.absolutePos(slab)).isSource(), "the slab's place is tide water");
            h.getLevel().setBlock(h.absolutePos(slab), Blocks.STONE_SLAB.defaultBlockState().setValue(BlockStateProperties.WATERLOGGED, true), Block.UPDATE_ALL);
        });
        h.runAfterDelay(impact + 8, () -> boss[0] = reload(h, boss[0], p));
        h.runAfterDelay(impact + 16, () -> {
            h.assertTrue(boss[0].hasTide(), "the slab is no gap: the tide stands");
            CoreTests.eq(h, List.of(slab), soaked(h, List.of(slab)), "the slab is waterlogged");
            h.getLevel().destroyBlock(boss[0].tideReef().get(0), false);
        });
        h.runAfterDelay(impact + 18, () -> {
            h.assertFalse(boss[0].hasTide(), "the reef gap drained the tide");
            CoreTests.eq(h, List.of(), soaked(h, List.of(slab)), "the slab after the drain");
        });
        h.runAfterDelay(impact + 32, () -> {
            CoreTests.eq(h, List.of(), water(h, false), "water once the fluids have ticked");
            done(h, boss[0], p);
            quietly(h, Blocks.AIR.defaultBlockState(), List.of(slab));
            CoreTests.eq(h, List.of(), changes(h, before), "blocks that differ once the titan is gone");
            h.succeed();
        });
    }

    /**
     * The titan unloaded with its tide standing (its chunk unloads: the edits stay for its return) still has its tide
     * watched: a player's slab put into the water, then the reef wall broken in a loaded chunk, drains the whole tide on
     * the next tick, before any water flows, and the slab gives the titan's water back (the record's own rule, with no
     * titan there to see it). Without it the water poured out of the gap, free to make new sources outside the record,
     * and the slab poured for ever after the expiry. In a batch of its own.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 220, batch = "tide_orphan")
    public static void tideWithItsTitanUnloadedStillDrains(GameTestHelper h) {
        Map<BlockPos, BlockState> before = snapshot(h);
        BlockPos slab = new BlockPos(5, 2, 5);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 2.5));
        TideTitan[] boss = {titan(h, new BlockPos(8, 1, 8), 1)};
        target(h, boss, p);
        AiRuleTests.idle(boss[0]);
        int impact = risingTide(h, boss, p);
        BlockPos[] gap = {null};
        h.runAfterDelay(impact + 6, () -> {
            h.assertTrue(boss[0].hasTide(), "the tide stands");
            h.assertTrue(h.getLevel().getFluidState(h.absolutePos(slab)).isSource(), "the slab's place is tide water");
            h.getLevel().setBlock(h.absolutePos(slab), Blocks.STONE_SLAB.defaultBlockState().setValue(BlockStateProperties.WATERLOGGED, true), Block.UPDATE_ALL);
            gap[0] = boss[0].tideReef().get(0);
            AiRuleTests.unpin(boss[0]);
            boss[0].setRemoved(net.minecraft.world.entity.Entity.RemovalReason.UNLOADED_TO_CHUNK); // remove() is not called: the edits stay
        });
        h.runAfterDelay(impact + 8, () -> {
            h.assertTrue(TideTitan.tideOrphaned(boss[0].getUUID()), "the tide is watched without its titan");
            CoreTests.eq(h, List.of(slab), soaked(h, List.of(slab)), "the slab is waterlogged");
            h.assertFalse(water(h, false).isEmpty(), "the tide's water stands");
            h.getLevel().destroyBlock(gap[0], false); // as a player breaks it: neighbours woken
        });
        h.runAfterDelay(impact + 10, () -> {
            CoreTests.eq(h, List.of(), water(h, false), "water right after the gap");
            CoreTests.eq(h, List.of(), soaked(h, List.of(slab)), "the slab after the drain");
            h.assertFalse(TideTitan.tideOrphaned(boss[0].getUUID()), "the drained tide is let go");
        });
        h.runAfterDelay(impact + 25, () -> {
            CoreTests.eq(h, List.of(), water(h, false), "water once the fluids have ticked");
            for (ServerPlayer q : List.of(p)) h.getLevel().getServer().getPlayerList().remove(q);
            quietly(h, Blocks.AIR.defaultBlockState(), List.of(slab));
            CoreTests.eq(h, 0, com.celestialascent.boss.ArenaEditData.get(h.getLevel()).count(boss[0].getUUID()), "records left");
            CoreTests.eq(h, List.of(), changes(h, before), "blocks that differ once the tide drained");
            h.succeed();
        });
    }

    /**
     * A level that unloads (a world closed, the server stopping) lets go of the tides orphaned in it: the titan unloaded
     * with its tide standing, the level's unload event (as the server sends it) leaves no tide of that level watched,
     * so no level is held past its unload. The record still ends the tide (here at once, as an early end does). In a
     * batch of its own: the event lets go of every orphaned tide of the level.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 220, batch = "tide_orphan_unload")
    public static void levelUnloadLetsGoOfItsOrphanedTides(GameTestHelper h) {
        Map<BlockPos, BlockState> before = snapshot(h);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 2.5));
        TideTitan[] boss = {titan(h, new BlockPos(8, 1, 8), 1)};
        target(h, boss, p);
        AiRuleTests.idle(boss[0]);
        int impact = risingTide(h, boss, p);
        h.runAfterDelay(impact + 6, () -> {
            h.assertTrue(boss[0].hasTide(), "the tide stands");
            AiRuleTests.unpin(boss[0]);
            boss[0].setRemoved(net.minecraft.world.entity.Entity.RemovalReason.UNLOADED_TO_CHUNK); // the edits stay
        });
        h.runAfterDelay(impact + 8, () -> {
            h.assertTrue(TideTitan.tideOrphaned(boss[0].getUUID()), "the tide is watched without its titan");
            TideTitan.TideWatch.onLevelUnload(new net.neoforged.neoforge.event.level.LevelEvent.Unload(h.getLevel()));
            h.assertFalse(TideTitan.tideOrphaned(boss[0].getUUID()), "the level's unload let go of its tide");
            com.celestialascent.boss.ArenaEditData data = com.celestialascent.boss.ArenaEditData.get(h.getLevel());
            data.expire(h.getLevel(), boss[0].getUUID(), TideTitan.TIDE_HIGH);
            data.expire(h.getLevel(), boss[0].getUUID(), TideTitan.TIDE);
        });
        h.runAfterDelay(impact + 25, () -> {
            CoreTests.eq(h, List.of(), water(h, false), "water once the record ended the tide");
            h.getLevel().getServer().getPlayerList().remove(p);
            CoreTests.eq(h, 0, com.celestialascent.boss.ArenaEditData.get(h.getLevel()).count(boss[0].getUUID()), "records left");
            CoreTests.eq(h, List.of(), changes(h, before), "blocks that differ once the tide drained");
            h.succeed();
        });
    }

    /**
     * The hand-off on a real chunk unload, not a simulated one. Vanilla ends a titan's tracking as its chunk goes out of
     * reach ({@code onRemovedFromLevel} and the {@code EntityLeaveLevelEvent}, with no removal reason yet) and marks it
     * {@code UNLOADED_TO_CHUNK} only as it stores it, when that removal no longer ends a tracking; a test's
     * {@code setRemoved(UNLOADED_TO_CHUNK)} on a tracked titan (the two tests above) is not what the game does, and the
     * hand-off never happened in the game while it waited for that reason. Here the titan raises its tide on the floor
     * and is then carried into a far chunk this test holds (forced, then let go, as {@code heldGroundKeepsItsReloadedMob}
     * does): that chunk unloads with it, the tide is watched without it, and with a slab put into its water, the reef
     * wall broken drains it on the next tick and dries the slab. The far chunk loaded again brings the titan back from
     * disk with no tide left to watch. The far chunk is asked for as the test begins, and what the chunk system's own
     * threads still have to do for it is waited for in real time ({@link #settled}): the tide stands 600 ticks, which a
     * test server runs through in a second or two. Once the chunk's entities are loaded, its unload needs no thread, only
     * the next ticks. In a batch of its own.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 1500, batch = "tide_orphan_real")
    public static void tideOrphanedByARealChunkUnload(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        Map<BlockPos, BlockState> before = snapshot(h);
        BlockPos slab = new BlockPos(5, 2, 5);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 2.5));
        TideTitan[] boss = {titan(h, new BlockPos(8, 1, 8), 1)};
        AiRuleTests.pin(boss[0], p);
        boss[0].setTarget(p);
        AiRuleTests.idle(boss[0]);
        int impact = risingTide(h, boss, p);
        UUID id = boss[0].getUUID();
        BlockPos farAt = h.absolutePos(new BlockPos(8, 2, 8)).offset(300, 40, -700);
        ChunkPos chunk = new ChunkPos(farAt);
        Vec3 far = new Vec3(chunk.getMiddleBlockX() + 0.5, farAt.getY(), chunk.getMiddleBlockZ() + 0.5);
        FailedTestCleanup.holdGround(h, new AABB(far, far).inflate(24, 400, 24));
        level.setChunkForced(chunk.x, chunk.z, true);
        BooleanSupplier farRuns = () -> level.isPositionEntityTicking(BlockPos.containing(far)) && level.areEntitiesLoaded(chunk.toLong());
        int[] step = {0}, ticked = {0};
        long[] wait = {0}, until = {0};
        BlockPos[] gap = {null};
        h.onEachTick(() -> {
            long now = level.getGameTime();
            switch (step[0]) {
                case 0 -> { // the tide stands: a slab into its water, then the titan carried to the far chunk
                    if (!boss[0].hasTide()) {
                        if (h.getTick() > impact + 200) h.fail("the tide did not rise");
                        return;
                    }
                    settled(h, farRuns, "the far chunk did not load");
                    until[0] = now - 1 + TideTitan.TIDE_TICKS; // it rose on an earlier tick: its time is up before this
                    h.assertTrue(level.getFluidState(h.absolutePos(slab)).isSource(), "the slab's place is tide water");
                    level.setBlock(h.absolutePos(slab), Blocks.STONE_SLAB.defaultBlockState().setValue(BlockStateProperties.WATERLOGGED, true), Block.UPDATE_ALL);
                    gap[0] = boss[0].tideReef().get(0);
                    AiRuleTests.unpin(boss[0]);
                    boss[0].setTarget(null);
                    boss[0].setNoAi(true);
                    boss[0].setNoGravity(true);
                    boss[0].setHome(BlockPos.containing(far));
                    boss[0].teleportTo(far.x, far.y, far.z);
                    ticked[0] = boss[0].tickCount;
                    wait[0] = now + 300;
                    step[0] = 1;
                }
                case 1 -> { // it ticks in the far chunk, still watching its own tide; then the chunk is let go
                    if (!level.isPositionEntityTicking(boss[0].blockPosition()) || boss[0].tickCount <= ticked[0] + 1) {
                        if (now > wait[0]) h.fail("the titan never ticked in the far chunk");
                        return;
                    }
                    h.assertFalse(TideTitan.tideOrphaned(id), "a titan in a ticking chunk watches its tide itself");
                    level.setChunkForced(chunk.x, chunk.z, false);
                    wait[0] = now + 600;
                    step[0] = 2;
                }
                case 2 -> { // the far chunk unloads, the titan with it: the tide is watched without it
                    if (!boss[0].isRemoved()) {
                        if (now > wait[0]) h.fail("the far chunk did not unload");
                        return;
                    }
                    h.assertTrue(now < until[0], "the far chunk unloaded before the tide's time was up");
                    CoreTests.eq(h, net.minecraft.world.entity.Entity.RemovalReason.UNLOADED_TO_CHUNK, boss[0].getRemovalReason(), "how the titan went");
                    h.assertTrue(level.getEntity(id) == null, "the titan is not in the level");
                    h.assertTrue(TideTitan.tideOrphaned(id), "the tide is watched without its titan");
                    h.assertFalse(water(h, false).isEmpty(), "the tide's water stands");
                    CoreTests.eq(h, List.of(slab), soaked(h, List.of(slab)), "the slab is waterlogged");
                    level.destroyBlock(gap[0], false); // as a player breaks it: neighbours woken
                    step[0] = 3;
                }
                case 3 -> { // the next tick: drained through the record, before any water flowed
                    CoreTests.eq(h, List.of(), water(h, false), "water right after the gap");
                    CoreTests.eq(h, List.of(), soaked(h, List.of(slab)), "the slab after the drain");
                    h.assertFalse(TideTitan.tideOrphaned(id), "the drained tide is let go");
                    level.setChunkForced(chunk.x, chunk.z, true);
                    settled(h, farRuns, "the far chunk did not load again");
                    wait[0] = now + 600;
                    step[0] = 4;
                }
                case 4 -> { // the far chunk loaded again: the titan comes back from disk, with no tide to watch
                    if (!(level.getEntity(id) instanceof TideTitan back) || back.tickCount < 2) {
                        if (now > wait[0]) h.fail("the titan did not come back from disk");
                        return;
                    }
                    h.assertFalse(back.hasTide(), "the titan back from disk has no tide");
                    h.assertFalse(TideTitan.tideOrphaned(id), "and no tide is watched for it");
                    back.discard();
                    level.setChunkForced(chunk.x, chunk.z, false);
                    level.getServer().getPlayerList().remove(p);
                    quietly(h, Blocks.AIR.defaultBlockState(), List.of(slab));
                    CoreTests.eq(h, List.of(), water(h, false), "water once the fluids have ticked");
                    CoreTests.eq(h, 0, com.celestialascent.boss.ArenaEditData.get(level).count(id), "records left");
                    CoreTests.eq(h, List.of(), changes(h, before), "blocks that differ once the tide drained");
                    step[0] = 5;
                    h.succeed();
                }
                default -> {}
            }
        });
    }

    /**
     * Waits in real time, no game tick passing, until the chunk system has done its part: its threads need their time on a
     * busy machine, however many ticks a test server runs meanwhile. The server blocks as vanilla's own waits do
     * (managedBlock: its tasks and its chunks' go on, which read the entities back too), and what was read joins the level
     * as on each tick. Fails after 30 s.
     */
    private static void settled(GameTestHelper h, BooleanSupplier done, String otherwise) {
        ServerLevel level = h.getLevel();
        long end = System.nanoTime() + 30_000_000_000L;
        level.getServer().managedBlock(() -> {
            level.entityManager.tick();
            return done.getAsBoolean() || System.nanoTime() > end;
        });
        h.assertTrue(done.getAsBoolean(), otherwise);
    }

    /**
     * A titan whose chunk goes out of reach and comes back into reach before it unloads (vanilla's chunk status change,
     * both ways in one tick, through the level's entity manager): the tide goes to the watch as the titan's tracking
     * ends, and the same titan takes it back on its next tick (vanilla calls no {@code onAddedToLevel} for a tracking
     * that starts again), so no watch is left on its water: one left there would drain a later tide of the titan by its
     * tags. The titan alone watches it again: the reef wall broken drains it on the next tick. In a batch of its own.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 400, batch = "tide_orphan_back")
    public static void tideComesBackWithItsTitanBeforeTheUnload(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        Map<BlockPos, BlockState> before = snapshot(h);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 2.5));
        TideTitan[] boss = {titan(h, new BlockPos(8, 1, 8), 1)};
        target(h, boss, p);
        AiRuleTests.idle(boss[0]);
        int impact = risingTide(h, boss, p);
        UUID id = boss[0].getUUID();
        int[] step = {0}, ticked = {0}, at = {0};
        h.onEachTick(() -> {
            switch (step[0]) {
                case 0 -> { // the tide stands: the titan's chunk out of reach and back in one tick
                    if (!boss[0].hasTide()) {
                        if (h.getTick() > impact + 200) h.fail("the tide did not rise");
                        return;
                    }
                    ChunkPos c = new ChunkPos(boss[0].blockPosition());
                    Visibility was = level.isPositionEntityTicking(boss[0].blockPosition()) ? Visibility.TICKING : Visibility.TRACKED;
                    level.entityManager.updateChunkStatus(c, Visibility.HIDDEN);
                    h.assertTrue(level.getEntity(id) == null, "its tracking ended");
                    h.assertFalse(boss[0].isRemoved(), "not removed: its chunk has not unloaded");
                    h.assertTrue(TideTitan.tideOrphaned(id), "the tide is watched without its titan");
                    level.entityManager.updateChunkStatus(c, was);
                    h.assertTrue(level.getEntity(id) == boss[0], "the same titan is tracked again");
                    ticked[0] = boss[0].tickCount;
                    at[0] = (int) h.getTick();
                    step[0] = 1;
                }
                case 1 -> { // its next tick takes the tide back
                    if (boss[0].tickCount == ticked[0]) {
                        if (h.getTick() > at[0] + 100) h.fail("the titan never ticked again");
                        return;
                    }
                    h.assertFalse(TideTitan.tideOrphaned(id), "its next tick took the tide back from the watch");
                    h.assertTrue(boss[0].hasTide(), "its tide stands");
                    level.destroyBlock(boss[0].tideReef().get(0), false);
                    step[0] = 2;
                }
                case 2 -> { // the next tick: the titan's own watch drained it
                    h.assertFalse(boss[0].hasTide(), "the reef gap drained the tide");
                    CoreTests.eq(h, List.of(), water(h, false), "water right after the gap");
                    at[0] = (int) h.getTick();
                    step[0] = 3;
                }
                case 3 -> {
                    if (h.getTick() < at[0] + 15) return;
                    CoreTests.eq(h, List.of(), water(h, false), "water once the fluids have ticked");
                    done(h, boss[0], p);
                    CoreTests.eq(h, List.of(), changes(h, before), "blocks that differ once the titan is gone");
                    step[0] = 4;
                    h.succeed();
                }
                default -> {}
            }
        });
    }

    /**
     * A creature where the reef wall would go keeps its place: no wall block goes into it (it would suffocate, or a crawler
     * die), the tide shrinks there instead. A player stands in the floor's north-west corner, in the cell where both
     * layers' wall would stand (the tide's round edge cuts the corner; the test's barrier walls close it elsewhere). In a
     * batch of its own.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "tide_reef_body")
    public static void reefNeverGoesIntoACreature(GameTestHelper h) {
        Map<BlockPos, BlockState> before = snapshot(h);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(1.5, 2, 0.5));
        TideTitan[] boss = {titan(h, new BlockPos(8, 1, 8), 2)};
        target(h, boss, p);
        AiRuleTests.idle(boss[0]);
        int impact = risingTide(h, boss, p);
        h.runAfterDelay(impact + TideTitan.TIDE_LAYER_DELAY + 4, () -> {
            h.assertTrue(boss[0].hasTide(), "the tide stands");
            List<BlockPos> inside = new ArrayList<>();
            for (BlockPos q : BlockPos.betweenClosed(h.absolutePos(new BlockPos(0, 2, 0)), h.absolutePos(new BlockPos(3, 4, 3)))) {
                if (h.getLevel().getBlockState(q).is(TideTitan.REEF.getBlock()) && new AABB(q).intersects(p.getBoundingBox())) inside.add(q.immutable());
            }
            CoreTests.eq(h, List.of(), inside, "reef blocks inside the player");
            for (BlockPos in : List.of(new BlockPos(1, 2, 1), new BlockPos(2, 2, 0), new BlockPos(1, 3, 1), new BlockPos(2, 3, 0))) {
                h.assertTrue(h.getBlockState(in).is(TideTitan.REEF.getBlock()), "the wall stands a step inward, at " + in + ": " + h.getBlockState(in));
            }
            onlyTideWater(h, boss[0]);
        });
        h.runAfterDelay(impact + TideTitan.TIDE_LAYER_DELAY + 8, () -> {
            done(h, boss[0], p);
            CoreTests.eq(h, List.of(), changes(h, before), "blocks that differ once the titan is gone");
            h.succeed();
        });
    }

    /**
     * Lava near the planned tide (a pool on a ledge two blocks past where the reef would stand, a block higher: it could
     * flow over the wall into the water and leave stone outside the record): no tide, the tide field instead, no edit.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "tide_lava")
    public static void lavaNearRefusesTheTide(GameTestHelper h) {
        List<BlockPos> basin = List.of(new BlockPos(8, 2, -3), new BlockPos(7, 3, -3), new BlockPos(9, 3, -3), new BlockPos(8, 3, -4), new BlockPos(8, 3, -2));
        BlockPos lava = new BlockPos(8, 3, -3);
        for (BlockPos b : basin) h.setBlock(b, Blocks.STONE);
        h.setBlock(lava, Blocks.LAVA);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 2.5));
        TideTitan[] boss = {titan(h, new BlockPos(8, 1, 8), 1)};
        target(h, boss, p);
        AiRuleTests.idle(boss[0]);
        int impact = risingTide(h, boss, p);
        h.runAfterDelay(impact + 3, () -> {
            h.assertFalse(boss[0].hasTide(), "no tide with lava near");
            CoreTests.eq(h, 0, boss[0].arena().count(), "edits");
            h.assertTrue(zones(h, boss[0], Telegraph.Shape.CIRCLE).stream().anyMatch(z -> Math.abs(z.size() - TideTitan.TIDE_RADIUS) < 0.01),
                    "the tide field instead");
            CoreTests.eq(h, List.of(h.absolutePos(lava)), water(h, false), "fluids in the area (the lava only)");
            done(h, boss[0], p);
            quietly(h, Blocks.AIR.defaultBlockState(), List.of(lava));
            quietly(h, Blocks.AIR.defaultBlockState(), basin);
            h.succeed();
        });
    }

    /** The biome of the test area before {@link #coldTideFallsBack} made it snowy, or null. */
    private static String biomeBefore;
    private static BlockPos coldFrom, coldTo;

    private static void fillBiome(ServerLevel level, BlockPos from, BlockPos to, String biome) {
        var server = level.getServer();
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withLevel(level).withSuppressedOutput().withPermission(4),
                "fillbiome " + from.getX() + " " + from.getY() + " " + from.getZ() + " " + to.getX() + " " + to.getY() + " " + to.getZ() + " " + biome);
    }

    @AfterBatch(batch = "tide_cold")
    public static void restoreBiome(ServerLevel level) {
        if (biomeBefore != null) fillBiome(level, coldFrom, coldTo, biomeBefore);
        biomeBefore = null;
    }

    /**
     * Where the tide would freeze (a snowy biome: ice formed from its water would outlive it), the tide field stands in
     * for it: no water, no edit. The test area is made snowy for the test and put back.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "tide_cold")
    public static void coldTideFallsBack(GameTestHelper h) {
        coldFrom = h.absolutePos(new BlockPos(-14, -4, -14));
        coldTo = h.absolutePos(new BlockPos(30, 8, 30));
        biomeBefore = h.getLevel().getBiome(h.absolutePos(new BlockPos(8, 2, 8))).unwrapKey().orElseThrow().location().toString();
        fillBiome(h.getLevel(), coldFrom, coldTo, "minecraft:snowy_plains");
        BlockPos at = h.absolutePos(new BlockPos(8, 2, 8));
        h.assertTrue(h.getLevel().getBiome(at).value().coldEnoughToSnow(at), "the test area is snowy now");
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 2.5));
        TideTitan[] boss = {titan(h, new BlockPos(8, 1, 8), 1)};
        target(h, boss, p);
        AiRuleTests.idle(boss[0]);
        int impact = risingTide(h, boss, p);
        h.runAfterDelay(impact + 3, () -> {
            h.assertFalse(boss[0].hasTide(), "no tide where it would freeze");
            CoreTests.eq(h, 0, boss[0].arena().count(), "edits");
            CoreTests.eq(h, List.of(), water(h, false), "water");
            h.assertTrue(zones(h, boss[0], Telegraph.Shape.CIRCLE).stream().anyMatch(z -> Math.abs(z.size() - TideTitan.TIDE_RADIUS) < 0.01),
                    "the tide field instead");
            done(h, boss[0], p);
            restoreBiome(h.getLevel());
            h.succeed();
        });
    }

    /**
     * Stage changes raise the tide: at stage 2 two Brine Crawlers come out on dry ground, then the tide rises one block
     * (none above it); at stage 3 the old tide drains as the change begins, more crawlers come (at most four alive), and
     * the tide rises two blocks. Once the titan has died and its death scene is over, every block is as before and its
     * crawlers are dead. In a batch of its own: the reef reaches past the floor.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 460, batch = "tide_stages")
    public static void stageChangesRaiseTheTide(GameTestHelper h) {
        Map<BlockPos, BlockState> before = snapshot(h);
        TideTitan boss = titan(h, new BlockPos(8, 1, 8), 0); // in the floor: it cannot walk; no target: it does not attack
        BossClock clock = BossClock.of(h, boss);
        BlockPos low = h.absolutePos(new BlockPos(5, 2, 8)), high = low.above();
        int stage2 = 2, stage3 = 2 + CelestialBoss.TRANSITION_TICKS + 8;
        int rise = boss.tideSurgeTick(); // the clip's trident strikes the ground: the tide surges
        boolean[] dryCrawlers = {false};
        clock.at(stage2, () -> boss.setHealth(boss.getMaxHealth() * 0.6f));
        clock.at(stage2 + 3, () -> {
            CoreTests.eq(h, 2, boss.minionCount(), "crawlers at stage 2");
            h.assertTrue(boss.minions().stream().allMatch(m -> m instanceof BrineCrawler && !m.isInWater()), "on dry ground");
            h.assertFalse(boss.hasTide(), "no tide yet");
            for (BossMinion m : boss.minions()) m.setNoAi(true);
            dryCrawlers[0] = true;
        });
        // The tide waits for the clip's trident to strike the ground (tideSurgeTick: in step with "phase2").
        clock.at(stage2 + rise - 2, () -> h.assertFalse(boss.hasTide(), "no tide before the trident strikes"));
        clock.at(stage2 + rise + 4, () -> {
            CoreTests.eq(h, BossScene.TRANSITION, boss.scene(), "still in the stage change");
            h.assertTrue(boss.hasTide(), "the tide rose in the stage change");
            h.assertTrue(h.getLevel().getFluidState(low).isSource() && h.getLevel().getFluidState(high).isEmpty(), "one block high");
        });
        clock.at(stage3, () -> boss.setHealth(boss.getMaxHealth() * 0.3f));
        clock.at(stage3 + 1, () -> {
            h.assertFalse(boss.hasTide(), "the old tide drained as the change began");
            h.assertTrue(h.getLevel().getFluidState(low).isEmpty(), "no water left");
            CoreTests.eq(h, CelestialBoss.MAX_MINIONS, boss.minionCount(), "crawlers at stage 3 (the cap)");
            for (BossMinion m : boss.minions()) m.setNoAi(true);
        });
        clock.at(stage3 + rise + TideTitan.TIDE_LAYER_DELAY + 4, () -> {
            CoreTests.eq(h, 2, boss.phase(), "stage 3");
            h.assertTrue(h.getLevel().getFluidState(low).isSource() && h.getLevel().getFluidState(high).isSource(), "two blocks high");
            boss.hurt(h.getLevel().damageSources().genericKill(), Float.MAX_VALUE);
        });
        clock.at(stage3 + rise + TideTitan.TIDE_LAYER_DELAY + 8 + CelestialBoss.DEATH_TICKS, () -> {
            h.assertTrue(dryCrawlers[0], "the crawlers were checked");
            h.assertTrue(boss.isRemoved(), "the death scene is over");
            CoreTests.eq(h, 0, h.getLevel().getEntitiesOfClass(BrineCrawler.class, new AABB(h.absolutePos(BlockPos.ZERO)).inflate(24),
                    m -> m.isAlive()).size(), "crawlers alive after the titan's death");
            CoreTests.eq(h, List.of(), changes(h, before), "blocks that differ after the fight");
            CoreTests.eq(h, 0, boss.arena().count(), "no edit left");
            clearDrops(h, new AABB(h.absolutePos(BlockPos.ZERO)).inflate(32));
            for (BrineCrawler m : h.getLevel().getEntitiesOfClass(BrineCrawler.class, new AABB(h.absolutePos(BlockPos.ZERO)).inflate(24))) m.discard();
            h.succeed();
        });
    }

    /** The config before arenaChangesOffFallsBack changed it, or null. */
    private static Boolean arenaBefore;

    @AfterBatch(batch = "tide_arena_off")
    public static void restoreArenaChanges(ServerLevel level) {
        if (arenaBefore != null) ModConfig.ARENA_CHANGES.set(arenaBefore);
        arenaBefore = null;
    }

    /**
     * {@code fights.arenaChanges=false}: no block changes all fight long. The stage change's tide becomes a steady tide
     * field that slows only (no damage at a stage change); rising_tide's becomes one that slows and stings, and stays
     * when the attack is cut short right after its impact.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 260, batch = "tide_arena_off")
    public static void arenaChangesOffFallsBack(GameTestHelper h) {
        arenaBefore = ModConfig.ARENA_CHANGES.get();
        ModConfig.ARENA_CHANGES.set(false);
        Map<BlockPos, BlockState> before = snapshot(h);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, MID);
        TideTitan boss = titan(h, new BlockPos(8, 1, 8), 0);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        float[] hurt = tracker(h, boss, p);
        int rise = boss.tideSurgeTick(); // the clip's trident strikes the ground: the tide surges
        h.runAfterDelay(START, () -> boss.setHealth(boss.getMaxHealth() * 0.6f));
        // The crawlers the stage change brings would bite the player: their hit's damage cooldown would swallow the
        // field's smaller sting (and their bites are not the titan's). They go at once.
        h.runAfterDelay(START + 3, () -> {
            for (BossMinion m : boss.minions()) m.discard();
        });
        h.runAfterDelay(START + rise + 3, () -> {
            List<WarningZone> fields = zones(h, boss, Telegraph.Shape.CIRCLE);
            h.assertTrue(fields.stream().anyMatch(z -> Math.abs(z.size() - TideTitan.TIDE_RADIUS) < 0.01), "a tide field the size of the tide");
            h.assertFalse(boss.hasTide(), "no tide");
        });
        h.runAfterDelay(START + rise + 30, () -> {
            h.assertTrue(p.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "the stage change's field slows");
            CoreTests.eq(h, 0f, hurt[0], "damage at the stage change");
        });
        int tideAt = START + CelestialBoss.TRANSITION_TICKS + 5;
        BossAttack tide = boss.attack("rising_tide");
        h.runAfterDelay(tideAt, () -> {
            CoreTests.eq(h, BossScene.NONE, boss.scene(), "the stage change is over");
            hurt[0] = 0;
            p.removeAllEffects();
            boss.forceAttack(tide, p);
        });
        // The attack cut short just after its impact (in ACTIVE): its field is a steady zone and stays, stinging on.
        h.runAfterDelay(tideAt + 1 + tide.impactTick() + 2, () -> {
            h.assertTrue(boss.currentAttack() == tide, "rising_tide still runs");
            boss.abortAttack();
        });
        h.runAfterDelay(tideAt + 1 + tide.impactTick() + 45, () -> {
            h.assertTrue(zones(h, boss, Telegraph.Shape.CIRCLE).stream().anyMatch(z -> Math.abs(z.size() - TideTitan.TIDE_RADIUS) < 0.01),
                    "the attack's field outlived the attack cut short");
            h.assertTrue(hurt[0] > 0, "the attack's tide field stings");
            h.assertTrue(p.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "and slows");
            CoreTests.eq(h, List.of(), changes(h, before), "blocks changed with arena changes off");
            CoreTests.eq(h, 0, boss.arena().count(), "no edit");
            ModConfig.ARENA_CHANGES.set(arenaBefore);
            arenaBefore = null;
            done(h, boss, p);
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ hiding, minions, a real fight

    /**
     * A target hiding behind a wall: the hiding rule calls the titan's answer, a water spout that throws the target up and
     * toward the titan (out over its cover); the titan stays where it stood and no block changes.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 160, batch = MECHANICS)
    public static void hidingTargetIsDraggedOut(GameTestHelper h) {
        for (int z = 5; z <= 11; z++) {
            for (int y = 2; y <= 4; y++) h.setBlock(new BlockPos(7, y, z), Blocks.STONE_BRICKS);
        }
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(5.5, 2, 8.5));
        TideTitan boss = titan(h, new BlockPos(12, 1, 8), 0);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        Vec3[] at = {null};
        h.runAfterDelay(3, () -> {
            at[0] = boss.position();
            h.assertFalse(boss.hasLineOfSight(p), "the wall hides the player");
        });
        h.runAfterDelay(130, () -> {
            h.assertTrue(boss.ai().hiddenAnswers() >= 1, "the hiding rule answered");
            Vec3 v = p.getDeltaMovement();
            h.assertTrue(v.y > 0.9 && v.x > 0.3, "thrown up and toward the titan (east), velocity " + v);
            h.assertTrue(boss.position().subtract(at[0]).horizontalDistance() < 0.5, "the titan did not teleport");
            CoreTests.eq(h, 0, boss.arena().count(), "no block changed");
            done(h, boss, p);
            int quiet = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
            for (int z = 5; z <= 11; z++) {
                for (int y = 2; y <= 4; y++) h.getLevel().setBlock(h.absolutePos(new BlockPos(7, y, z)), Blocks.AIR.defaultBlockState(), quiet);
            }
            h.succeed();
        });
    }

    /**
     * The Brine Crawler's snap: once its spawn is over it walks to a survival player, winds up and hits on its impact
     * tick, for 5 times the boss damage multiplier, and drives the breath out of the player. In a batch of its own: the
     * survival player would draw the other tests' minions and bosses.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "tide_minion_combat")
    public static void crawlerSnapsAndTakesBreath(GameTestHelper h) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        TideTitan boss = titan(h, new BlockPos(13, 1, 13), 0);
        boss.setNoAi(true);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 4.5));
        BossMinion[] m = {null};
        long[] swungAt = {-1}, hitAt = {-1};
        float[] lost = {0};
        int[] airAfter = {-1};
        h.runAfterDelay(62, () -> {
            CoreTests.eq(h, 1, boss.summonMinions(1), "the crawler appears");
            m[0] = boss.minions().get(0);
            h.assertTrue(m[0] instanceof BrineCrawler, "a Brine Crawler");
            Vec3 pos = h.absoluteVec(new Vec3(4.5, 2, 7.5));
            m[0].moveTo(pos.x, pos.y, pos.z, 180, 0);
            m[0].setTarget(p);
        });
        h.onEachTick(() -> {
            if (m[0] == null) return;
            if (swungAt[0] < 0 && m[0].swingTick() >= 0) swungAt[0] = h.getTick();
            if (hitAt[0] < 0 && p.getHealth() < p.getMaxHealth()) {
                hitAt[0] = h.getTick();
                lost[0] = p.getMaxHealth() - p.getHealth();
                airAfter[0] = p.getAirSupply();
            }
        });
        h.succeedWhen(() -> {
            h.assertTrue(hitAt[0] > 0, "the crawler hit the player");
            CoreTests.eq(h, (long) m[0].attackImpactTick(), hitAt[0] - swungAt[0], "ticks from the swing to the hit");
            float want = (float) (5 * ModConfig.BOSS_DAMAGE_MULT.get());
            h.assertTrue(Math.abs(lost[0] - want) < 0.01f, "the hit took " + lost[0] + ", expected " + want);
            CoreTests.eq(h, p.getMaxAirSupply() - BrineCrawler.BREATH_DRAIN, airAfter[0], "the player's breath after the snap");
            boss.discard();
            h.getLevel().getServer().getPlayerList().remove(p);
        });
    }

    /** Brine Crawlers: at most four per titan, all of its kind, its allies; they die with it. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 60, batch = "boss_minions")
    public static void crawlersCapAndDieWithTheTitan(GameTestHelper h) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        TideTitan boss = titan(h, new BlockPos(8, 1, 8), 0);
        boss.setNoAi(true);
        List<BossMinion> made = new ArrayList<>();
        h.runAfterDelay(2, () -> {
            CoreTests.eq(h, CelestialBoss.MAX_MINIONS, boss.summonMinions(10), "crawlers made of ten asked for");
            made.addAll(boss.minions());
            for (BossMinion m : made) {
                m.setNoAi(true);
                h.assertTrue(m instanceof BrineCrawler && boss.isAlly(m), "a Brine Crawler of the titan's side");
                // It cannot jump in water (it walks the bottom), so it steps up the tide's one-block reef wall instead.
                h.assertTrue(m.getAttributeValue(Attributes.STEP_HEIGHT) >= 1.0, "a crawler steps up a block, " + m.getAttributeValue(Attributes.STEP_HEIGHT));
            }
            boss.hurt(h.getLevel().damageSources().genericKill(), Float.MAX_VALUE);
        });
        h.runAfterDelay(5, () -> {
            h.assertTrue(made.stream().allMatch(m -> m.isDeadOrDying() || m.isRemoved()), "the crawlers die with the titan");
            AiRuleTests.unpin(boss);
            boss.discard();
            for (BossMinion m : made) m.discard();
            h.succeed();
        });
    }

    /**
     * A real fight on the titan's own AI through all three stages (its tides included), then its death: once the death
     * scene is over, the arena is exactly as before. In a batch of its own: its arena reaches past the floor.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 760, batch = "tide_fight")
    public static void realFightRestoresTheArena(GameTestHelper h) {
        Map<BlockPos, BlockState> before = snapshot(h);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 4.5));
        TideTitan boss = titan(h, TITAN_AT, 0);
        target(h, boss, p);
        List<String> seen = new ArrayList<>();
        boolean[] flooded = {false};
        int fightEnd = 520;
        for (int t = 1; t <= fightEnd; t++) {
            int tick = t;
            h.runAfterDelay(t, () -> {
                if (!boss.isAlive()) return;
                p.setHealth(p.getMaxHealth());
                p.removeAllEffects();
                p.setAirSupply(p.getMaxAirSupply());
                if (p.distanceTo(boss) > 12) p.teleportTo(boss.getX(), p.getY(), boss.getZ() - 6);
                if (boss.currentAttack() != null && !seen.contains(boss.currentAttack().id)) seen.add(boss.currentAttack().id);
                if (boss.hasTide()) flooded[0] = true;
                if (tick == 140) boss.setHealth(boss.getMaxHealth() * 0.6f);
                if (tick == 300) boss.setHealth(boss.getMaxHealth() * 0.3f);
            });
        }
        h.runAfterDelay(fightEnd + 2, () -> {
            h.assertTrue(boss.isAlive(), "the titan survived its own fight");
            CoreTests.eq(h, 2, boss.phase(), "it reached stage 3");
            h.assertTrue(seen.size() >= 3, "it used at least three attacks, " + seen);
            h.assertTrue(flooded[0], "the tide rose during the fight");
            boss.hurt(h.getLevel().damageSources().genericKill(), Float.MAX_VALUE);
        });
        h.runAfterDelay(fightEnd + 6 + CelestialBoss.DEATH_TICKS, () -> {
            h.assertTrue(boss.isRemoved(), "the death scene is over");
            CoreTests.eq(h, List.of(), changes(h, before), "blocks that differ after the fight");
            CoreTests.eq(h, List.of(), water(h, false), "water left after the fight");
            CoreTests.eq(h, 0, boss.arena().count(), "no edit left");
            clearDrops(h, new AABB(h.absolutePos(BlockPos.ZERO)).inflate(32));
            for (BrineCrawler m : h.getLevel().getEntitiesOfClass(BrineCrawler.class, new AABB(h.absolutePos(BlockPos.ZERO)).inflate(24))) m.discard();
            AiRuleTests.unpin(boss);
            h.getLevel().getServer().getPlayerList().remove(p);
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ the scene effects, in step with the clips

    /** The titan's running effects of one kind. */
    private static List<com.celestialascent.core.Fx2.Handle> running(CelestialBoss boss, com.celestialascent.core.Fx2.Kind kind) {
        return boss.runningFx().stream().filter(f -> f.spec().kind() == kind).toList();
    }

    /**
     * The intro's vortex of water ({@link TideTitan#onIntro}): as the intro starts the titan stands in it (a spinning
     * funnel of water, Fx 2.0); it surges on {@link TideTitan#whirlSurge()} (the clip's {@link TideTitan#INTRO_SURGE},
     * shown the clip's lag later): the vortex is gone and {@link TideTitan#WHIRL_ARCS} arcs of water fly off it, none
     * left {@link TideTitan#WHIRL_FLIGHT} ticks after that.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 140, batch = "tide_intro_whirl")
    public static void introWhirlSurgesAndClears(GameTestHelper h) {
        TideTitan boss = h.spawn(Titans.TIDE_TITAN.get(), new BlockPos(8, 2, 8));
        BossClock clock = BossClock.of(h, boss);
        CoreTests.eq(h, TideTitan.INTRO_SURGE + boss.clipLag(), boss.whirlSurge(), "the surge: the clip's, shown its lag later");
        clock.at(3, () -> {
            CoreTests.eq(h, BossScene.INTRO, boss.scene(), "the intro runs");
            h.assertTrue(boss.introVortex().running(), "the vortex stands round the titan");
            CoreTests.eq(h, com.celestialascent.core.Fx2.Kind.FUNNEL, boss.introVortex().spec().kind(), "a funnel of water");
            CoreTests.eq(h, 0, running(boss, com.celestialascent.core.Fx2.Kind.TUBE).size(), "no arcs before the surge");
        });
        clock.at(boss.whirlSurge() + 2, () -> {
            h.assertTrue(!boss.introVortex().running(), "the vortex is gone with the surge");
            CoreTests.eq(h, TideTitan.WHIRL_ARCS, running(boss, com.celestialascent.core.Fx2.Kind.TUBE).size(), "arcs of water flung off it");
        });
        clock.at(boss.whirlSurge() + TideTitan.WHIRL_FLIGHT + 2, () -> {
            CoreTests.eq(h, 0, running(boss, com.celestialascent.core.Fx2.Kind.TUBE).size(), "arcs left after their flight");
            boss.discard();
            h.succeed();
        });
    }

    /** A titan removed mid-intro takes its vortex with it at once (removal ends its effects): nothing stands on. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 100, batch = "tide_intro_whirl")
    public static void introWhirlGoesWithTheTitan(GameTestHelper h) {
        TideTitan boss = h.spawn(Titans.TIDE_TITAN.get(), new BlockPos(8, 2, 8));
        BossClock clock = BossClock.of(h, boss);
        int surge = boss.whirlSurge();
        com.celestialascent.core.Fx2.Handle[] vortex = {null};
        clock.at(3, () -> {
            vortex[0] = boss.introVortex();
            h.assertTrue(vortex[0].running(), "the vortex stands round the titan");
            boss.discard();
            h.assertTrue(!vortex[0].running(), "the vortex ended once the titan is gone");
            CoreTests.eq(h, List.of(), boss.runningFx(), "effects left once the titan is gone");
        });
        clock.at(surge + 2, () -> {
            CoreTests.eq(h, List.of(), boss.runningFx(), "effects after the surge's time (nothing surges, nothing comes back)");
            h.succeed();
        });
    }

    /** The cinematic-scenes setting before {@link #deathDissolvesInStepInBothModes} turned it off, or null. */
    private static Boolean scenesBefore;

    @AfterBatch(batch = "tide_plain_death")
    public static void restoreScenes(ServerLevel level) {
        if (scenesBefore != null) ModConfig.CINEMATIC_SCENES.set(scenesBefore);
        scenesBefore = null;
    }

    /**
     * The death's effects in step with its clip in both scene modes ({@link TideTitan#deathFx}): with cinematic scenes
     * the titan dissolves on the clip's {@link TideTitan#DEATH_DISSOLVE}, shown its lag later; without them the 80-tick
     * death plays the 140-tick clip at 1.75 and it dissolves on the tick the faster clip shows that, well before the
     * titan is removed: the sheet of water its body collapses into ({@link TideTitan#DEATH_POOL}) spreads on exactly
     * that tick. In a batch of its own (the config is global); the config goes back once the death has begun (it keeps
     * the length it began with).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 140, batch = "tide_plain_death")
    public static void deathDissolvesInStepInBothModes(GameTestHelper h) {
        TideTitan boss = titan(h, TITAN_AT, 0);
        CoreTests.eq(h, TideTitan.DEATH_DISSOLVE + boss.clipLag(), boss.deathDissolveTick(), "cinematic: the clip's tick, shown its lag later");
        h.assertTrue(boss.deathDissolveTick() < CelestialBoss.DEATH_TICKS - 20, "cinematic: it dissolves before the end");
        scenesBefore = ModConfig.CINEMATIC_SCENES.get();
        ModConfig.CINEMATIC_SCENES.set(false);
        int[] ringAt = {-1}, dissolve = {-1};
        h.onEachTick(() -> {
            if (ringAt[0] < 0 && boss.isDeadOrDying() && !boss.isRemoved() && running(boss, com.celestialascent.core.Fx2.Kind.POOL).stream()
                    .anyMatch(f -> Math.abs(f.spec().width() - TideTitan.DEATH_POOL) < 1e-4 && f.spec().inner() == 0)) ringAt[0] = boss.deathTime;
        });
        h.runAfterDelay(2, () -> boss.hurt(h.getLevel().damageSources().genericKill(), Float.MAX_VALUE));
        h.runAfterDelay(4, () -> {
            CoreTests.eq(h, BossScene.DEATH, boss.scene(), "the plain death");
            CoreTests.eq(h, CelestialBoss.DEATH_TICKS_PLAIN, boss.sceneLength(), "synced plain death length");
            dissolve[0] = boss.deathDissolveTick();
            CoreTests.eq(h, (int) Math.round(1 + (boss.mainBlendTicks() + TideTitan.DEATH_DISSOLVE) / 1.75), dissolve[0], "the dissolve tick");
            h.assertTrue(dissolve[0] < CelestialBoss.DEATH_TICKS_PLAIN - 10, "it dissolves well before the end: " + dissolve[0]);
            restoreScenes(h.getLevel()); // the death keeps the length it began with
        });
        h.runAfterDelay(100, () -> {
            h.assertTrue(boss.isRemoved(), "removed after the plain death");
            CoreTests.eq(h, dissolve[0], ringAt[0], "the sheet of water spread on the dissolve's tick");
            CoreTests.eq(h, List.of(), boss.runningFx(), "effects left after the death scene");
            clearDrops(h, new AABB(h.absolutePos(BlockPos.ZERO)).inflate(16));
            h.succeed();
        });
    }
}

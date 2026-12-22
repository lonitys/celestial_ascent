package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.armor.ArmorStages;
import com.celestialascent.armor.SetId;
import com.celestialascent.boss.BossAttack;
import com.celestialascent.boss.BossMinion;
import com.celestialascent.boss.BossScene;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.Telegraph;
import com.celestialascent.boss.WarningZone;
import com.celestialascent.core.ModConfig;
import com.celestialascent.effects.GroundedEffect;
import com.celestialascent.stars.AstralSeraph;
import com.celestialascent.stars.CrystalWarden;
import com.celestialascent.stars.Stars;
import com.celestialascent.weapons.WeaponAbilities;
import com.celestialascent.weapons.WeaponKind;
import com.celestialascent.weapons.Weapons;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;

/**
 * The Astral Seraph on the 2.0 framework (stage a): every attack runs to its end on a real seraph and lands on a
 * survival player inside its zone, holding still through its recovery; the combo; the dive's skim, the halo's way back,
 * the beam that follows, the choir's healing and burst, the pillars that shield it and crumble, their stand-ins without
 * arena edits; its Crystal Wardens; the chase of a flier, the ranged and hiding answers; and a real fight whose arena is
 * restored.
 *
 * <p>The seraph flies (no gravity): it stands on the test floor (helper y 2) without AI until the forced attack, so it
 * does not fly off to circle its target first. Each seraph's only target is its test's player ({@link AiRuleTests#pin}).
 * Survival test players cannot be hurt for their first 60 ticks, so attacks start at {@link #START}. Tests whose arena
 * edits, minions or zones reach past the 16x16 floor have a batch of their own.
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class AstralSeraphTests {
    private AstralSeraphTests() {}

    private static final String ATTACKS = "seraph_attacks", MECHANICS = "seraph_mechanics";
    /** First tick a survival test player can be hurt, with a margin. */
    private static final int START = 65;
    /** Where the seraph stands for most tests: on the floor, near its south edge. */
    private static final BlockPos SERAPH_ON = new BlockPos(8, 2, 14);
    private static final Vec3 NEAR = new Vec3(8.5, 2, 11.5), MID = new Vec3(8.5, 2, 8.5), FAR = new Vec3(8.5, 2, 5.5);

    // ------------------------------------------------------------------ helpers

    /** An Astral Seraph in {@code phase} (loaded so, without a stage change: no pillars, no minions), no intro. */
    static AstralSeraph seraph(GameTestHelper h, BlockPos at, int phase) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true); // peaceful would cancel the damage to players
        AstralSeraph boss = Stars.SERAPH.get().create(h.getLevel());
        CompoundTag tag = new CompoundTag();
        tag.putInt("Phase", phase);
        tag.putBoolean("IntroDone", true);
        boss.load(tag);
        Vec3 pos = h.absoluteVec(Vec3.atBottomCenterOf(at));
        boss.moveTo(pos.x, pos.y, pos.z, 0, 0);
        h.getLevel().addFreshEntity(boss);
        return boss;
    }

    /** Pins the boss on the player and keeps it so each tick. */
    static void target(GameTestHelper h, CelestialBoss boss, ServerPlayer p) {
        AiRuleTests.pin(boss, p);
        boss.setTarget(p);
        h.onEachTick(() -> {
            if (boss.isAlive()) boss.setTarget(p);
        });
    }

    /**
     * Damage the boss deals to a player, summed: the player is healed back to full every tick. Its immunity frames are
     * left as they are (a hit no stronger than the last within 10 ticks is ignored), so a test sees what a player takes.
     */
    static float[] tracker(GameTestHelper h, CelestialBoss boss, ServerPlayer p) {
        return tracker(h, () -> boss, p);
    }

    /** {@link #tracker(GameTestHelper, CelestialBoss, ServerPlayer)} for whichever seraph the supplier gives (a reloaded one). */
    private static float[] tracker(GameTestHelper h, java.util.function.Supplier<? extends CelestialBoss> boss, ServerPlayer p) {
        float[] dealt = {0};
        h.onEachTick(() -> {
            float lost = p.getMaxHealth() - p.getHealth();
            DamageSource src = p.getLastDamageSource();
            if (lost > 0 && src != null && src.getEntity() == boss.get()) dealt[0] += lost;
            p.setHealth(p.getMaxHealth());
        });
        return dealt;
    }

    /** A survival player flying in creative style ({@code abilities.flying}, as modpacks grant), at {@code relative}. */
    private static ServerPlayer flier(GameTestHelper h, Vec3 relative) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, relative);
        p.getAbilities().mayfly = true;
        p.getAbilities().flying = true;
        p.onUpdateAbilities();
        return p;
    }

    /**
     * The seraph saved and loaded again, as a chunk unload and load would do: a new entity with the same UUID and saved
     * data (its in-memory state gone). It is pinned on {@code target} and idle like the old one. Adds no tick callbacks.
     */
    private static AstralSeraph reload(GameTestHelper h, AstralSeraph boss, ServerPlayer target) {
        CompoundTag saved = boss.saveWithoutId(new CompoundTag());
        AiRuleTests.unpin(boss);
        boss.setRemoved(net.minecraft.world.entity.Entity.RemovalReason.UNLOADED_TO_CHUNK); // remove() is not called
        AstralSeraph back = Stars.SERAPH.get().create(h.getLevel());
        back.load(saved);
        h.getLevel().addFreshEntity(back);
        AiRuleTests.pin(back, target);
        back.setTarget(target);
        AiRuleTests.idle(back);
        return back;
    }

    static void done(GameTestHelper h, CelestialBoss boss, ServerPlayer... players) {
        AiRuleTests.unpin(boss);
        boss.discard();
        for (ServerPlayer p : players) h.getLevel().getServer().getPlayerList().remove(p);
    }

    static void clearDrops(GameTestHelper h, AABB around) {
        for (ItemEntity d : h.getLevel().getEntitiesOfClass(ItemEntity.class, around)) d.discard();
        for (ExperienceOrb o : h.getLevel().getEntitiesOfClass(ExperienceOrb.class, around)) o.discard();
    }

    /** The block states of the floor and the six layers above it (helper y 1 to 7), by position. */
    private static Map<BlockPos, BlockState> snapshot(GameTestHelper h) {
        Map<BlockPos, BlockState> out = new HashMap<>();
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                for (int y = 1; y <= 7; y++) {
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

    /** Steady warning zones of that shape within 24 blocks of the boss. */
    private static List<WarningZone> steadyZones(GameTestHelper h, CelestialBoss boss, Telegraph.Shape shape) {
        return h.getLevel().getEntitiesOfClass(WarningZone.class, boss.getBoundingBox().inflate(24), z -> z.isSteady() && z.shape() == shape);
    }

    /** The health a hit of 20 that its armour takes its share of (generic damage) takes off the boss now. */
    private static float armouredHit(CelestialBoss boss) {
        boss.invulnerableTime = 0;
        float before = boss.getHealth();
        boss.hurt(boss.damageSources().generic(), 20);
        return before - boss.getHealth();
    }

    // ------------------------------------------------------------------ every attack

    /**
     * Forces one attack on a seraph in {@code phase} standing at {@code at}, its target at {@code playerAt}, and runs it to
     * its end: the seraph is alive, a damaging attack has hurt the player, and through its whole RECOVERY the seraph held
     * still, kept the attack as its current one and dealt no ultimate damage. {@code after} adds checks at the end.
     */
    private static void attackRuns(GameTestHelper h, String id, int phase, BlockPos at, Vec3 playerAt, boolean damages,
                                   BiConsumer<AstralSeraph, ServerPlayer> after) {
        attackRuns(h, id, phase, at, playerAt, false, damages, after);
    }

    /** {@link #attackRuns}, its target flying in creative style if {@code flying}. */
    private static void attackRuns(GameTestHelper h, String id, int phase, BlockPos at, Vec3 playerAt, boolean flying, boolean damages,
                                   BiConsumer<AstralSeraph, ServerPlayer> after) {
        ServerPlayer p = flying ? flier(h, playerAt) : Bosses2Tests.survivalPlayer(h, playerAt);
        AstralSeraph boss = seraph(h, at, phase);
        boss.setNoAi(true); // no flying off to circle the player before the attack
        target(h, boss, p);
        AiRuleTests.idle(boss);
        float[] dealt = tracker(h, boss, p);
        BossAttack a = boss.attack(id);
        h.assertTrue(a != null, "the seraph has " + id);
        List<String> problems = new ArrayList<>();
        Vec3[] still = {null};
        int[] recovery = {0};
        boolean[] running = {false};
        h.onEachTick(() -> {
            if (!running[0]) return;
            if (boss.currentAttack() != a) {
                if (recovery[0] > 0) running[0] = false; // over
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
            h.assertTrue(boss.isAlive(), id + ": the seraph survived its attack");
            h.assertTrue(boss.currentAttack() != a, id + " ended");
            CoreTests.eq(h, List.of(), problems, id + ": its recovery");
            h.assertTrue(recovery[0] >= a.recoveryTicks() - 1, id + ": recovery ticks seen " + recovery[0] + " of " + a.recoveryTicks());
            if (damages) h.assertTrue(dealt[0] > 0, id + " hurt the player inside its zone");
            if (after != null) after.accept(boss, p);
            done(h, boss, p);
            h.succeed();
        });
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "seraph_lances_run")
    public static void lightLancesRuns(GameTestHelper h) {
        attackRuns(h, "light_lances", 0, SERAPH_ON, MID, true, null);
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = ATTACKS)
    public static void wingGustRuns(GameTestHelper h) {
        attackRuns(h, "wing_gust", 0, SERAPH_ON, MID, true, (b, p) ->
                h.assertTrue(p.getDeltaMovement().z < -1, "the gust blew the player away from the seraph: " + p.getDeltaMovement()));
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = ATTACKS)
    public static void diveRuns(GameTestHelper h) {
        attackRuns(h, "dive", 0, SERAPH_ON, FAR, true, null);
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = ATTACKS)
    public static void haloDiscRuns(GameTestHelper h) {
        attackRuns(h, "halo_disc", 0, SERAPH_ON, MID, true, null);
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 220, batch = "seraph_nova_run")
    public static void radiantNovaRuns(GameTestHelper h) {
        attackRuns(h, "radiant_nova", 1, SERAPH_ON, MID, true, null);
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = ATTACKS)
    public static void featherStormRuns(GameTestHelper h) {
        attackRuns(h, "feather_storm", 1, SERAPH_ON, MID, true, null);
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 220, batch = ATTACKS)
    public static void judgementBeamRuns(GameTestHelper h) {
        attackRuns(h, "judgement_beam", 2, SERAPH_ON, MID, true, null);
    }

    /** crystal_wardens hurts nobody itself: two Crystal Wardens of the seraph's appear. In a batch of its own (minions). */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "seraph_wardens_run")
    public static void crystalWardensRuns(GameTestHelper h) {
        attackRuns(h, "crystal_wardens", 1, new BlockPos(8, 2, 8), FAR, false, (b, p) -> {
            CoreTests.eq(h, AstralSeraph.WARDENS_SUMMONED, b.minionCount(), "wardens summoned");
            for (BossMinion m : b.minions()) h.assertTrue(m instanceof CrystalWarden, "a Crystal Warden");
        });
    }

    /**
     * crystal_choir (the ultimate) hurts nobody while it runs (its crystals burst much later): its crystals stand as
     * arena edits, and the completed ultimate exhausts the seraph. Seraph in the middle of the floor: the crystals rise on
     * it. In a batch of its own (arena edits).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "seraph_choir_run")
    public static void crystalChoirRuns(GameTestHelper h) {
        attackRuns(h, "crystal_choir", 2, new BlockPos(8, 2, 8), FAR, false, (b, p) -> {
            h.assertTrue(b.isStaggered(), "the completed ultimate exhausts the seraph");
            h.assertFalse(b.choirCrystals().isEmpty(), "its crystals stand");
            CoreTests.eq(h, 2L * b.choirCrystals().size(), (long) b.arena().count(), "each crystal and its pedestal arena edits");
        });
    }

    /** Every attack of the seraph has a test above (a new attack without one fails here), with its flags and windows. */
    @GameTest(template = CoreTests.FLOOR)
    public static void everyAttackIsTested(GameTestHelper h) {
        AstralSeraph boss = Stars.SERAPH.get().create(h.getLevel());
        List<String> ids = boss.moveset().stream().map(a -> a.id).sorted().toList();
        CoreTests.eq(h, List.of("crystal_choir", "crystal_wardens", "dive", "feather_storm", "halo_disc", "judgement_beam",
                "light_lances", "radiant_nova", "wing_gust"), ids, "the Astral Seraph's attacks");
        for (BossAttack a : boss.moveset()) {
            h.assertTrue(a.windupTicks() > 0 && a.recoveryTicks() > 0, a.id + " has a windup and a recovery (no legacy duration)");
            h.assertFalse(a.isAntiAir(), a.id + ": a flier has no anti-air move (it chases)");
        }
        for (String id : List.of("light_lances", "wing_gust", "dive", "halo_disc")) h.assertTrue(boss.attack(id).allowedIn(0), id + ": stage 1");
        for (String id : List.of("radiant_nova", "feather_storm", "crystal_wardens")) {
            h.assertTrue(boss.attack(id).allowedIn(1) && !boss.attack(id).allowedIn(0), id + ": from stage 2");
        }
        for (String id : List.of("crystal_choir", "judgement_beam")) {
            h.assertTrue(boss.attack(id).allowedIn(2) && !boss.attack(id).allowedIn(1), id + ": stage 3");
        }
        h.assertTrue(boss.attack("dive").isGapCloser(), "dive is the gap closer");
        h.assertTrue(boss.attack("crystal_choir").isUltimate(), "crystal_choir is the ultimate");
        CoreTests.eq(h, Stars.CRYSTAL_WARDEN.get(), boss.shownMinion(), "its minion");
        boss.discard();
        h.succeed();
    }

    // ------------------------------------------------------------------ a flier

    /** Hovering 8 blocks up (creative-style flight), the flier under the seraph's moves. */
    private static final Vec3 ALOFT = new Vec3(8.5, 10, 8.5);

    /** The lances fall on a flier where it flies: their circle at its height, their hit the column they fall through. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "seraph_lances_flier", skyAccess = true)
    public static void flierIsHitByTheLances(GameTestHelper h) {
        attackRuns(h, "light_lances", 0, SERAPH_ON, ALOFT, true, true, null);
    }

    /** The dive skims at a flier's height and goes through it. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = ATTACKS, skyAccess = true)
    public static void flierIsHitByTheDive(GameTestHelper h) {
        attackRuns(h, "dive", 0, SERAPH_ON, ALOFT, true, true, (b, p) ->
                h.assertTrue(b.getY() > p.getY() - 1.5, "the seraph skimmed up at the flier's height: " + b.getY() + " vs " + p.getY()));
    }

    /** The gust at a flier: its zone lies at the flier's height and hits it there, and only there (no ground player). */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "seraph_air_cones", skyAccess = true)
    public static void flierIsHitByTheGust(GameTestHelper h) {
        airConeSparesTheGround(h, "wing_gust", 0);
    }

    /** The feathers at a flier: as the gust, their zone at its height hits it, and no player on the ground under it. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "seraph_air_cones", skyAccess = true)
    public static void flierIsHitByTheFeathers(GameTestHelper h) {
        airConeSparesTheGround(h, "feather_storm", 1);
    }

    /**
     * A cone move at a flier, with a teammate on the ground under its way: the seraph hovers 1 block above the flier and 4
     * out (as it does chasing), the flier 6 blocks above the floor, and a ground player 10 blocks out along the aim, inside
     * the cone from the seraph's chest at the flier's eyes but 6 blocks under the zone it is shown (at the flier's height).
     * What is shown is what hits: the flier is hit, the ground player is not.
     */
    private static void airConeSparesTheGround(GameTestHelper h, String id, int phase) {
        ServerPlayer flier = flier(h, new Vec3(8.5, 8, 10.5));
        ServerPlayer below = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 4.5));
        AstralSeraph boss = seraph(h, new BlockPos(8, 9, 14), phase); // it flies: no gravity, and no AI until the attack
        boss.setNoAi(true);
        target(h, boss, flier);
        AiRuleTests.idle(boss);
        float[] up = tracker(h, boss, flier), down = tracker(h, boss, below);
        BossAttack a = boss.attack(id);
        h.runAfterDelay(START, () -> {
            up[0] = 0;
            down[0] = 0;
            boss.setNoAi(false);
            boss.forceAttack(a, flier);
        });
        h.runAfterDelay(START + a.duration() + 3, () -> {
            h.assertTrue(up[0] > 0, id + " hit the flier inside its zone");
            CoreTests.eq(h, 0f, down[0], id + ": damage to the ground player under its way (shown no zone)");
            done(h, boss, flier, below);
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ hits with real immunity frames

    /**
     * Every lance wave lands on a player who stands still, with its immunity frames as they are: the waves come
     * {@link AstralSeraph#HIT_GAP} ticks apart, so none is swallowed (5 ticks apart, every second one was). In a batch of
     * its own, like every test of the lances (they fall on every player within 40 blocks: a neighbouring test's hits would
     * give this player immunity frames).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "seraph_lances_waves")
    public static void everyLanceWaveLands(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, MID);
        AstralSeraph boss = seraph(h, SERAPH_ON, 0);
        boss.setNoAi(true);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        float[] dealt = tracker(h, boss, p);
        // It stands still: a test player has no physics, so a hit's knockback would stay in its velocity for good and the
        // lances (aimed where it is going) would follow that.
        h.onEachTick(() -> p.setDeltaMovement(Vec3.ZERO));
        BossAttack lances = boss.attack("light_lances");
        h.runAfterDelay(START, () -> {
            dealt[0] = 0;
            boss.setNoAi(false);
            boss.forceAttack(lances, p);
        });
        h.runAfterDelay(START + lances.duration() + 3, () -> {
            float want = (float) (AstralSeraph.LANCE_WAVES * AstralSeraph.LANCE_DAMAGE * ModConfig.BOSS_DAMAGE_MULT.get());
            h.assertTrue(Math.abs(dealt[0] - want) < 0.05f, "every wave landed: " + dealt[0] + ", expected " + want);
            done(h, boss, p);
            h.succeed();
        });
    }

    /**
     * The halo's far end, with real immunity frames: a player 15.5 blocks along the lane is hit on the way out and again
     * as the disc turns there (3 to 4 ticks later): the return clears that run's own outward hit's immunity.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 160, batch = MECHANICS)
    public static void haloDiscHitsTwiceAtTheFarEnd(GameTestHelper h) {
        // Along the floor's diagonal, from its corner: the lane (from 2 blocks in front of the seraph) is 16 long.
        double along = AstralSeraph.DISC_FROM + AstralSeraph.DISC_REACH - 0.5;
        double d = along / Math.sqrt(2);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(1.5 + d, 2, 1.5 + d));
        AstralSeraph boss = seraph(h, new BlockPos(1, 2, 1), 0);
        boss.setNoAi(true);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        float[] dealt = tracker(h, boss, p);
        BossAttack disc = boss.attack("halo_disc");
        h.runAfterDelay(START, () -> {
            dealt[0] = 0;
            boss.setNoAi(false);
            boss.forceAttack(disc, p);
        });
        h.runAfterDelay(START + disc.duration() + 3, () -> {
            float want = (float) (2 * AstralSeraph.DISC_DAMAGE * ModConfig.BOSS_DAMAGE_MULT.get());
            h.assertTrue(Math.abs(dealt[0] - want) < 0.05f, "hit out and back at the far end: " + dealt[0] + ", expected " + want);
            done(h, boss, p);
            h.succeed();
        });
    }

    /** Players whose next hit from a seraph is cancelled whole (as a mod, a shield or immunity frames would swallow it). */
    private static final java.util.Set<java.util.UUID> SWALLOW_NEXT = java.util.concurrent.ConcurrentHashMap.newKeySet();
    private static boolean swallowListening;

    private static void swallowNextHit(ServerPlayer p) {
        if (!swallowListening) {
            swallowListening = true;
            NeoForge.EVENT_BUS.addListener(EventPriority.NORMAL, false, LivingIncomingDamageEvent.class, e -> {
                if (e.getSource().getEntity() instanceof AstralSeraph && SWALLOW_NEXT.remove(e.getEntity().getUUID())) e.setCanceled(true);
            });
        }
        SWALLOW_NEXT.add(p.getUUID());
    }

    /**
     * A move that hits each target once marks it struck only when the hit landed: the player's first hit from {@code id}
     * is swallowed whole, and the move tries again while the player is still in its reach (the next tick), so the player
     * takes {@code want} (before the boss damage multiplier) all the same.
     */
    private static void swallowedHitIsTriedAgain(GameTestHelper h, String id, int phase, Vec3 playerAt, float want) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, playerAt);
        AstralSeraph boss = seraph(h, SERAPH_ON, phase);
        boss.setNoAi(true);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        float[] dealt = tracker(h, boss, p);
        BossAttack a = boss.attack(id);
        h.runAfterDelay(START, () -> {
            dealt[0] = 0;
            swallowNextHit(p);
            boss.setNoAi(false);
            boss.forceAttack(a, p);
        });
        h.runAfterDelay(START + a.duration() + 3, () -> {
            h.assertFalse(SWALLOW_NEXT.remove(p.getUUID()), id + ": a hit was swallowed");
            float scaled = (float) (want * ModConfig.BOSS_DAMAGE_MULT.get());
            h.assertTrue(Math.abs(dealt[0] - scaled) < 0.05f, id + ": the swallowed hit was tried again: " + dealt[0] + ", expected " + scaled);
            done(h, boss, p);
            h.succeed();
        });
    }

    /** The halo's outward hit, swallowed, is tried again the next tick: out and back, 22 all the same. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 160, batch = MECHANICS)
    public static void haloDiscTriesASwallowedHitAgain(GameTestHelper h) {
        swallowedHitIsTriedAgain(h, "halo_disc", 0, FAR, 2 * AstralSeraph.DISC_DAMAGE);
    }

    /**
     * The nova's band, its hit swallowed, tries again the next tick (it covers a player 6 blocks out for two ticks). In a
     * batch of its own: the nova reaches 24 blocks.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "seraph_nova_retry")
    public static void radiantNovaTriesASwallowedHitAgain(GameTestHelper h) {
        swallowedHitIsTriedAgain(h, "radiant_nova", 1, MID, AstralSeraph.NOVA_DAMAGE);
    }

    // ------------------------------------------------------------------ the combo

    /** falling_light runs its chain in stage 2: dive, wing_gust, light_lances, and hurts the player. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 240, batch = "seraph_combo")
    public static void comboRunsItsChain(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, MID);
        AstralSeraph boss = seraph(h, SERAPH_ON, 1);
        boss.setNoAi(true);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        float[] dealt = tracker(h, boss, p);
        List<String> order = new ArrayList<>();
        h.onEachTick(() -> {
            BossAttack now = boss.currentAttack();
            if (now == null || (!order.isEmpty() && order.get(order.size() - 1).equals(now.id))) return;
            order.add(now.id);
        });
        h.runAfterDelay(START, () -> {
            dealt[0] = 0;
            boss.setNoAi(false);
            boss.setTarget(p);
            boss.forceCombo("falling_light", p);
        });
        int length = boss.attack("dive").duration() + boss.attack("wing_gust").duration() + boss.attack("light_lances").duration();
        h.runAfterDelay(START + length + 4, () -> {
            CoreTests.eq(h, List.of("dive", "wing_gust", "light_lances"), order, "the chain");
            h.assertTrue(dealt[0] > 0, "the combo hurt the player");
            h.assertTrue(boss.currentCombo() == null && boss.cooldownLeft(boss.attack("light_lances")) > 0, "the combo is over");
            done(h, boss, p);
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ the moves

    /**
     * The dive: the seraph swoops down to its target's spot and skims along the strip past it, there on its last skim tick;
     * the player in the strip is hit once, for the dive's damage.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 160, batch = MECHANICS)
    public static void diveSkimsThroughItsTarget(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, MID);
        AstralSeraph boss = seraph(h, SERAPH_ON, 0);
        boss.setNoAi(true);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        float[] dealt = tracker(h, boss, p);
        BossAttack dive = boss.attack("dive");
        double[] from = {0};
        h.runAfterDelay(START, () -> {
            dealt[0] = 0;
            from[0] = boss.getZ();
            boss.setNoAi(false);
            boss.forceAttack(dive, p);
        });
        h.runAfterDelay(START + 1 + dive.impactTick() + AstralSeraph.DIVE_SEGMENTS + 1, () -> {
            double past = p.getZ() - boss.getZ();
            h.assertTrue(past > AstralSeraph.DIVE_SEGMENTS * AstralSeraph.DIVE_SPACING - AstralSeraph.DIVE_BEFORE - 1,
                    "the seraph skimmed past its target: " + past + " blocks beyond it");
            h.assertTrue(Math.abs(boss.getY() - p.getY()) < 1, "low over the ground at the end of the skim: " + (boss.getY() - p.getY()));
            float want = (float) (AstralSeraph.DIVE_DAMAGE * ModConfig.BOSS_DAMAGE_MULT.get());
            h.assertTrue(Math.abs(dealt[0] - want) < 0.05f, "hit once for the dive's damage: " + dealt[0] + ", expected " + want);
            done(h, boss, p);
            h.succeed();
        });
    }

    /** The halo comes back: a player on its lane is hit twice, once on the way out and once on the way back. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 160, batch = MECHANICS)
    public static void haloDiscComesBack(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, FAR);
        AstralSeraph boss = seraph(h, SERAPH_ON, 0);
        boss.setNoAi(true);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        float[] dealt = tracker(h, boss, p);
        BossAttack disc = boss.attack("halo_disc");
        h.runAfterDelay(START, () -> {
            dealt[0] = 0;
            boss.setNoAi(false);
            boss.forceAttack(disc, p);
        });
        int impact = START + 1 + disc.impactTick();
        float once = (float) (AstralSeraph.DISC_DAMAGE * ModConfig.BOSS_DAMAGE_MULT.get());
        h.runAfterDelay(impact + AstralSeraph.DISC_OUT + 1, () ->
                h.assertTrue(Math.abs(dealt[0] - once) < 0.05f, "hit once on the way out: " + dealt[0]));
        h.runAfterDelay(impact + AstralSeraph.DISC_OUT + AstralSeraph.DISC_HANG + AstralSeraph.DISC_BACK + 2, () -> {
            h.assertTrue(Math.abs(dealt[0] - 2 * once) < 0.05f, "hit again on the way back: " + dealt[0] + ", expected " + 2 * once);
            done(h, boss, p);
            h.succeed();
        });
    }

    /**
     * The judgement beam follows its target with a delay: a target that keeps moving is never struck, and each strike's
     * circle lay where the target stood {@link AstralSeraph#BEAM_DELAY} ticks before (all six, each in its own place).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 220, batch = MECHANICS)
    public static void judgementBeamFollowsAMovingTarget(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 4.5));
        AstralSeraph boss = seraph(h, SERAPH_ON, 2);
        boss.setNoAi(true);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        float[] dealt = tracker(h, boss, p);
        BossAttack beam = boss.attack("judgement_beam");
        List<Vec3> circles = new ArrayList<>();
        // It walks round a circle of radius 4 at half a block a tick: 8 blocks on by the time a strike lands.
        Vec3 centre = h.absoluteVec(new Vec3(8, 2, 8));
        int[] walk = {0};
        h.onEachTick(() -> {
            if (h.getTick() < START) return;
            double a = walk[0]++ * 0.125;
            p.teleportTo(centre.x + Math.cos(a) * 4, centre.y, centre.z + Math.sin(a) * 4);
            for (WarningZone z : h.getLevel().getEntitiesOfClass(WarningZone.class, new AABB(centre, centre).inflate(12),
                    z -> z.shape() == Telegraph.Shape.CIRCLE && Math.abs(z.size() - AstralSeraph.BEAM_RADIUS) < 0.01)) {
                Vec3 at = z.position();
                if (circles.stream().noneMatch(c -> c.distanceTo(at) < 0.01)) circles.add(at);
            }
        });
        h.runAfterDelay(START, () -> {
            dealt[0] = 0;
            boss.setNoAi(false);
            boss.forceAttack(beam, p);
        });
        h.runAfterDelay(START + beam.duration() + 3, () -> {
            CoreTests.eq(h, 0f, dealt[0], "damage to a target that kept moving");
            CoreTests.eq(h, AstralSeraph.BEAM_STRIKES, circles.size(), "a circle per strike, each where the target stood then");
            done(h, boss, p);
            h.succeed();
        });
    }

    /**
     * The column a strike comes down through is measured as its zone is, by the feet: the target stands on a pillar 4
     * blocks high, and a player on the floor beside it (as in a pit by the circle) is inside the circle across but 4 blocks
     * below it, more than the zone's 3, though its head reaches into them. The beam strikes the target, not the player
     * below.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 220, batch = MECHANICS)
    public static void beamColumnSparesAPlayerBelowItsCircle(GameTestHelper h) {
        BlockPos pillar = new BlockPos(8, 2, 8);
        for (int y = 0; y < 4; y++) h.setBlock(pillar.above(y), Blocks.STONE_BRICKS);
        ServerPlayer top = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 6, 8.5));
        ServerPlayer below = Bosses2Tests.survivalPlayer(h, new Vec3(9.81, 2, 8.5)); // 1.31 across from the circle's middle
        AstralSeraph boss = seraph(h, SERAPH_ON, 2);
        boss.setNoAi(true);
        target(h, boss, top);
        AiRuleTests.idle(boss);
        float[] onTop = tracker(h, boss, top), under = tracker(h, boss, below);
        BossAttack beam = boss.attack("judgement_beam");
        h.runAfterDelay(START, () -> {
            onTop[0] = 0;
            under[0] = 0;
            boss.setNoAi(false);
            boss.forceAttack(beam, top);
        });
        h.runAfterDelay(START + beam.duration() + 3, () -> {
            h.assertTrue(onTop[0] > 0, "the beam struck its target on the pillar");
            CoreTests.eq(h, 0f, under[0], "damage to the player 4 blocks below the circle");
            done(h, boss, top, below);
            for (int y = 0; y < 4; y++) h.setBlock(pillar.above(y), Blocks.AIR);
            h.succeed();
        });
    }

    /**
     * The choir heals the seraph while its crystals stand ({@link AstralSeraph#CHOIR_HEAL} of its health without the
     * per-player bonus a second each, {@link CelestialBoss#healBase()}),
     * and no more once they are broken but one; that last one bursts after {@link AstralSeraph#CHOIR_TICKS} and hurts the
     * player beside it, and is gone then. In a batch of its own (arena edits).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 460, batch = "seraph_choir")
    public static void choirHealsUntilBrokenThenBursts(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 2.5));
        AstralSeraph boss = seraph(h, new BlockPos(8, 2, 8), 2);
        boss.setNoAi(true);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        float[] dealt = tracker(h, boss, p);
        holdInPlace(h, () -> boss);
        BossAttack choir = boss.attack("crystal_choir");
        int risen = START + 1 + choir.impactTick() + 2;
        float[] health = {0};
        BlockPos[] kept = {null};
        h.runAfterDelay(START, () -> {
            boss.setNoAi(false);
            boss.forceAttack(choir, p);
        });
        h.runAfterDelay(risen, () -> {
            CoreTests.eq(h, AstralSeraph.CHOIR_CRYSTALS, boss.choirCrystals().size(), "crystals risen");
            boss.setHealth(boss.getMaxHealth() * 0.5f);
            health[0] = boss.getHealth();
        });
        h.runAfterDelay(risen + 40, () -> {
            float healed = boss.getHealth() - health[0];
            float want = 2 * AstralSeraph.CHOIR_CRYSTALS * AstralSeraph.CHOIR_HEAL * boss.healBase();
            h.assertTrue(Math.abs(healed - want) < 1, "two seconds of three crystals' healing: " + healed + ", expected " + want);
            // Break all but one; the player stands beside the last one.
            List<BlockPos> crystals = boss.choirCrystals();
            kept[0] = standByCrystal(h, p, crystals);
            for (BlockPos c : crystals) if (!c.equals(kept[0])) h.getLevel().destroyBlock(c, false);
        });
        h.runAfterDelay(risen + 42, () -> health[0] = boss.getHealth());
        h.runAfterDelay(risen + 82, () -> {
            float healed = boss.getHealth() - health[0];
            float want = 2 * AstralSeraph.CHOIR_HEAL * boss.healBase();
            h.assertTrue(Math.abs(healed - want) < 1, "two seconds of one crystal's healing: " + healed + ", expected " + want);
            dealt[0] = 0;
        });
        h.runAfterDelay(START + AstralSeraph.CHOIR_TICKS + 30, () -> {
            h.assertTrue(dealt[0] > 0, "the unbroken crystal burst and hurt the player beside it");
            CoreTests.eq(h, List.of(), boss.choirCrystals(), "crystals left after the burst");
            CoreTests.eq(h, 0, boss.arena().count(), "no edit left");
            done(h, boss, p);
            clearDrops(h, new AABB(h.absolutePos(BlockPos.ZERO)).inflate(24));
            h.succeed();
        });
    }

    /**
     * The choir's burst warning belongs to no attack: it shows while a summons is winding up, the summons is cut short
     * (its own zones go), and the warning stays, steady, until the burst lands on the player beside the last crystal. In
     * a batch of its own (arena edits).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 460, batch = "seraph_choir_cut")
    public static void choirWarningOutlivesACutAttack(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 2.5));
        AstralSeraph boss = seraph(h, new BlockPos(8, 2, 8), 2);
        boss.setNoAi(true);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        float[] dealt = tracker(h, boss, p);
        holdInPlace(h, () -> boss);
        BossAttack choir = boss.attack("crystal_choir"), wardens = boss.attack("crystal_wardens");
        int impact = START + 1 + choir.impactTick();
        int warn = impact + AstralSeraph.CHOIR_TICKS - AstralSeraph.CHOIR_WARN;
        h.runAfterDelay(START, () -> {
            boss.setNoAi(false);
            boss.forceAttack(choir, p);
        });
        h.runAfterDelay(impact + 2, () -> {
            List<BlockPos> crystals = boss.choirCrystals();
            h.assertFalse(crystals.isEmpty(), "crystals risen");
            BlockPos kept = standByCrystal(h, p, crystals);
            for (BlockPos c : crystals) if (!c.equals(kept)) h.getLevel().destroyBlock(c, false);
        });
        h.runAfterDelay(warn - 5, () -> boss.forceAttack(wardens, p)); // winding up when the warning shows
        h.runAfterDelay(warn + 4, () -> {
            h.assertTrue(burstZones(h, boss) >= 1, "the burst's warning shows");
            boss.abortAttack();
            dealt[0] = 0;
        });
        h.runAfterDelay(warn + 5, () -> h.assertTrue(burstZones(h, boss) >= 1, "the warning stays when the summons is cut short"));
        h.runAfterDelay(impact + AstralSeraph.CHOIR_TICKS + 3, () -> {
            h.assertTrue(dealt[0] > 0, "the burst landed on the player by the crystal");
            CoreTests.eq(h, List.of(), boss.choirCrystals(), "crystals left after the burst");
            done(h, boss, p);
            clearDrops(h, new AABB(h.absolutePos(BlockPos.ZERO)).inflate(24));
            h.succeed();
        });
    }

    /**
     * The seraph's death ends the choir: killed while the burst's warning shows, it leaves no warning and no burst to come
     * (none could land behind it), and none lands on the player beside the crystal. In a batch of its own (arena edits).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 460, batch = "seraph_choir_death")
    public static void deathEndsTheChoir(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 2.5));
        AstralSeraph boss = seraph(h, new BlockPos(8, 2, 8), 2);
        boss.setNoAi(true);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        float[] dealt = tracker(h, boss, p);
        holdInPlace(h, () -> boss);
        BossAttack choir = boss.attack("crystal_choir");
        int impact = START + 1 + choir.impactTick();
        int warn = impact + AstralSeraph.CHOIR_TICKS - AstralSeraph.CHOIR_WARN;
        h.runAfterDelay(START, () -> {
            boss.setNoAi(false);
            boss.forceAttack(choir, p);
        });
        h.runAfterDelay(impact + 2, () -> {
            List<BlockPos> crystals = boss.choirCrystals();
            h.assertFalse(crystals.isEmpty(), "crystals risen");
            standByCrystal(h, p, crystals);
        });
        h.runAfterDelay(warn + 4, () -> {
            h.assertTrue(burstZones(h, boss) >= 1, "the burst's warning shows");
            boss.hurt(h.getLevel().damageSources().genericKill(), Float.MAX_VALUE);
            dealt[0] = 0;
        });
        h.runAfterDelay(warn + 6, () -> {
            h.assertTrue(boss.isDeadOrDying() && boss.scene() == BossScene.DEATH, "the seraph is in its death scene");
            CoreTests.eq(h, 0L, burstZones(h, boss), "burst warnings once it died");
            CoreTests.eq(h, -1L, boss.choirBurstAt(), "a burst still to come once it died");
        });
        h.runAfterDelay(impact + AstralSeraph.CHOIR_TICKS + 5, () -> {
            CoreTests.eq(h, 0f, dealt[0], "damage after its death");
            CoreTests.eq(h, 0L, burstZones(h, boss), "burst warnings in its death scene");
            done(h, boss, p);
            clearDrops(h, new AABB(h.absolutePos(BlockPos.ZERO)).inflate(24));
            h.succeed();
        });
    }

    /**
     * The choir crystal nearest the floor's middle (they rise 9 blocks round the seraph, some past the floor); the player
     * stands on the ground 2.5 blocks from its pedestal toward the middle: on the floor, within its burst.
     */
    static BlockPos standByCrystal(GameTestHelper h, ServerPlayer p, List<BlockPos> crystals) {
        Vec3 mid = h.absoluteVec(new Vec3(8.5, 2, 8.5));
        BlockPos kept = crystals.stream().min(java.util.Comparator.comparingDouble(c -> Vec3.atBottomCenterOf(c).distanceToSqr(mid.x, c.getY(), mid.z)))
                .orElseThrow();
        Vec3 base = Vec3.atBottomCenterOf(kept.below());
        Vec3 toMid = new Vec3(mid.x - base.x, 0, mid.z - base.z).normalize();
        Vec3 at = base.add(toMid.scale(2.5));
        p.teleportTo(at.x, base.y, at.z);
        return kept;
    }

    /**
     * Holds the seraph where it first stood, every tick: circling its target, or blinking to it (the hiding rule), it
     * could leave the floor for a chunk that does not tick and freeze there. Registered at the start.
     */
    static void holdInPlace(GameTestHelper h, java.util.function.Supplier<AstralSeraph> boss) {
        Vec3[] at = {null};
        h.onEachTick(() -> {
            AstralSeraph b = boss.get();
            if (!b.isAlive() || b.isRemoved()) return;
            if (at[0] == null) at[0] = b.position();
            b.moveTo(at[0].x, at[0].y, at[0].z);
            b.setDeltaMovement(Vec3.ZERO);
        });
    }

    /** The choir's burst warnings now: steady circles of the burst's reach. */
    private static long burstZones(GameTestHelper h, CelestialBoss boss) {
        return steadyZones(h, boss, Telegraph.Shape.CIRCLE).stream()
                .filter(z -> Math.abs(z.size() - AstralSeraph.CHOIR_BURST_REACH) < 0.01).count();
    }

    /**
     * The choir's burst survives a reload: the seraph is saved and loaded again mid-choir (a new entity), and the burst
     * still comes on time, from the new one, on the player beside the last crystal. In a batch of its own (arena edits).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 460, batch = "seraph_choir_reload")
    public static void choirBurstsAfterAReload(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 2.5));
        AstralSeraph[] holder = {seraph(h, new BlockPos(8, 2, 8), 2)};
        holder[0].setNoAi(true);
        AiRuleTests.pin(holder[0], p);
        holder[0].setTarget(p);
        h.onEachTick(() -> {
            if (holder[0].isAlive() && !holder[0].isRemoved()) holder[0].setTarget(p);
        });
        AiRuleTests.idle(holder[0]);
        float[] dealt = tracker(h, () -> holder[0], p);
        holdInPlace(h, () -> holder[0]);
        BossAttack choir = holder[0].attack("crystal_choir");
        int impact = START + 1 + choir.impactTick();
        long[] burstAt = {-1};
        h.runAfterDelay(START, () -> {
            holder[0].setNoAi(false);
            holder[0].forceAttack(choir, p);
        });
        h.runAfterDelay(impact + 2, () -> {
            burstAt[0] = holder[0].choirBurstAt();
            List<BlockPos> crystals = holder[0].choirCrystals();
            h.assertFalse(crystals.isEmpty(), "crystals risen");
            BlockPos kept = standByCrystal(h, p, crystals);
            for (BlockPos c : crystals) if (!c.equals(kept)) h.getLevel().destroyBlock(c, false);
        });
        h.runAfterDelay(impact + 120, () -> {
            holder[0] = reload(h, holder[0], p);
            CoreTests.eq(h, burstAt[0], holder[0].choirBurstAt(), "the burst's time, saved");
            dealt[0] = 0;
        });
        h.runAfterDelay(impact + AstralSeraph.CHOIR_TICKS + 3, () -> {
            h.assertTrue(dealt[0] > 0, "the reloaded seraph's crystal burst on the player beside it");
            CoreTests.eq(h, List.of(), holder[0].choirCrystals(), "crystals left after the burst");
            CoreTests.eq(h, -1L, holder[0].choirBurstAt(), "no burst still to come");
            done(h, holder[0], p);
            clearDrops(h, new AABB(h.absolutePos(BlockPos.ZERO)).inflate(24));
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ the pillars

    /**
     * Stage 2's crystal pillars: three rise round the seraph (arena edits, a crystal on top), and while one has its
     * crystal the seraph loses {@link AstralSeraph#PILLAR_WARD} of the health a hit takes, with its own armour on (the cut
     * comes after the armour). Their crystals broken, the pillars crumble (their edits end) and the damage is whole again;
     * after the death scene every block is as before. In a batch of its own: the pillars may stand past the floor.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 480, batch = "seraph_pillars")
    public static void pillarsShieldUntilBroken(GameTestHelper h) {
        Map<BlockPos, BlockState> before = snapshot(h);
        AstralSeraph boss = seraph(h, new BlockPos(8, 2, 8), 0); // no player: no target, the seraph stays put
        BossClock clock = BossClock.of(h, boss);
        float[] whole = {0}, warded = {0};
        clock.at(3, () -> whole[0] = armouredHit(boss));
        clock.at(5, () -> boss.setHealth(boss.getMaxHealth() * 0.6f));
        int after = 5 + CelestialBoss.TRANSITION_TICKS + 4;
        clock.at(after, () -> {
            CoreTests.eq(h, BossScene.NONE, boss.scene(), "the stage change is over");
            List<Integer> standing = new ArrayList<>();
            for (int k = 0; k < AstralSeraph.PILLARS; k++) if (boss.pillarStands(k)) standing.add(k);
            CoreTests.eq(h, List.of(0, 1, 2), standing, "pillars with their crystal");
            CoreTests.eq(h, AstralSeraph.PILLARS * AstralSeraph.PILLAR_HEIGHT, boss.arena().count(), "each pillar's blocks are arena edits");
            h.assertTrue(boss.shielded(), "the pillars shield the seraph");
            warded[0] = armouredHit(boss);
            h.assertTrue(whole[0] > 0 && Math.abs(warded[0] / whole[0] - AstralSeraph.PILLAR_WARD) < 0.01f,
                    "a hit while shielded took " + warded[0] + ", the same hit before " + whole[0]);
            for (int k = 0; k < AstralSeraph.PILLARS; k++) h.getLevel().destroyBlock(boss.pillarCrystal(k), false);
        });
        clock.at(after + 25, () -> {
            h.assertFalse(boss.shielded(), "no pillar shields it once their crystals are broken");
            CoreTests.eq(h, 0, boss.arena().count(), "the pillars crumbled: their edits ended");
            float now = armouredHit(boss);
            h.assertTrue(Math.abs(now / whole[0] - 1) < 0.01f, "a hit unshielded again took " + now + ", before " + whole[0]);
            boss.hurt(h.getLevel().damageSources().genericKill(), Float.MAX_VALUE);
        });
        clock.at(after + 30 + CelestialBoss.DEATH_TICKS, () -> {
            h.assertTrue(boss.isRemoved(), "the death scene is over");
            CoreTests.eq(h, List.of(), changes(h, before), "blocks that differ after the fight");
            clearDrops(h, new AABB(h.absolutePos(BlockPos.ZERO)).inflate(24));
            h.succeed();
        });
    }

    /** The health a player's melee hit of 20 with {@code weapon} in hand takes off the boss now. */
    private static float meleeHit(CelestialBoss boss, ServerPlayer p, ItemStack weapon) {
        p.setItemInHand(InteractionHand.MAIN_HAND, weapon);
        boss.invulnerableTime = 0;
        float before = boss.getHealth();
        boss.hurt(p.damageSources().playerAttack(p), 20);
        return before - boss.getHealth();
    }

    /**
     * The pillars' ward holds against armour piercing: a stage-3 Void weapon scales the armour's share of its hit (a
     * reduction modifier on NeoForge's ARMOR reduction), and its hit still loses exactly {@link AstralSeraph#PILLAR_WARD}
     * of its health loss to the shield, as an armoured hit without one does. In a batch of its own: the pillars may stand
     * past the floor.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 260, batch = "seraph_pillars_pierce")
    public static void pillarWardHoldsAgainstArmourPierce(GameTestHelper h) {
        AstralSeraph boss = seraph(h, new BlockPos(8, 2, 8), 0);
        BossClock clock = BossClock.of(h, boss);
        ServerPlayer p = h.makeMockServerPlayerInLevel(); // creative: the seraph takes no target and stays put
        ItemStack pierce = new ItemStack(Weapons.get(SetId.VOID, WeaponKind.BATTLEAXE).get());
        pierce.set(ArmorStages.STAGE.get(), 3);
        h.assertTrue(WeaponAbilities.has(pierce, WeaponAbilities.Ability.VOID), "a Void weapon (it pierces armour)");
        float[] plain = {0}, pierced = {0};
        clock.at(3, () -> {
            plain[0] = armouredHit(boss);
            pierced[0] = meleeHit(boss, p, pierce);
        });
        clock.at(5, () -> boss.setHealth(boss.getMaxHealth() * 0.6f));
        int after = 5 + CelestialBoss.TRANSITION_TICKS + 4;
        clock.at(after, () -> {
            CoreTests.eq(h, BossScene.NONE, boss.scene(), "the stage change is over");
            h.assertTrue(boss.shielded(), "the pillars shield the seraph");
            float plainWarded = armouredHit(boss), piercedWarded = meleeHit(boss, p, pierce);
            h.assertTrue(plain[0] > 0 && Math.abs(plainWarded / plain[0] - AstralSeraph.PILLAR_WARD) < 0.01f,
                    "an armoured hit while shielded took " + plainWarded + ", the same hit before " + plain[0]);
            h.assertTrue(pierced[0] > 0 && Math.abs(piercedWarded / pierced[0] - AstralSeraph.PILLAR_WARD) < 0.01f,
                    "a piercing hit while shielded took " + piercedWarded + ", the same hit before " + pierced[0]
                            + " (" + piercedWarded / pierced[0] + " of it)");
            done(h, boss, p);
            clearDrops(h, new AABB(h.absolutePos(BlockPos.ZERO)).inflate(24));
            h.succeed();
        });
    }

    /**
     * The safety net (B1) cuts after the pillars' ward: the ward is the seraph's own cut, and the window meters what it
     * leaves ({@link CelestialBoss#finalDamage}). A window of 4 % and a magic hit (past armour) of 5 %: the ward leaves
     * 3.5 %, the window lets it through whole, nothing is held back. Were the net first, it would cut the hit to 4 % and
     * shimmer, and the ward would leave 2.8 %. In a batch of its own: the pillars may stand past the floor.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 260, batch = "b1_net_ward")
    public static void safetyNetCutsAfterTheWard(GameTestHelper h) {
        AstralSeraph boss = seraph(h, new BlockPos(8, 2, 8), 0);
        int target = com.celestialascent.boss.difficulty.BossReference.row("astral_seraph").targetTicks();
        boss.retune(com.celestialascent.boss.difficulty.BossTuning.DEFAULT.withGearScaling(0).withMinFightShare(2500.0 / target));
        BossClock clock = BossClock.of(h, boss);
        ServerPlayer p = h.makeMockServerPlayerInLevel(); // creative: the seraph takes no target and stays put
        clock.at(5, () -> boss.setHealth(boss.getMaxHealth() * 0.6f));
        int after = 5 + CelestialBoss.TRANSITION_TICKS + 4;
        clock.at(after, () -> {
            CoreTests.eq(h, BossScene.NONE, boss.scene(), "the stage change is over");
            h.assertTrue(boss.shielded(), "the pillars shield the seraph");
            CoreTests.eq(h, 2500, boss.minFightTicks(), "the minimum fight");
            CoreTests.eq(h, 0f, boss.paceLost(), "a fresh window");
            float before = boss.getHealth();
            boss.invulnerableTime = 0;
            boss.hurt(boss.damageSources().magic(), (float) (0.05 * boss.effectiveMaxHealth()));
            float lost = (before - boss.getHealth()) / boss.getMaxHealth();
            h.assertTrue(Math.abs(lost - 0.05f * AstralSeraph.PILLAR_WARD) < 0.001f, "the ward's share of the hit: " + lost);
            CoreTests.eq(h, 0, boss.absorbShimmers(), "nothing held back");
            h.assertTrue(Math.abs(boss.paceLost() - 0.05f * AstralSeraph.PILLAR_WARD) < 0.001f, "the window counts it: " + boss.paceLost());
            done(h, boss, p);
            clearDrops(h, new AABB(h.absolutePos(BlockPos.ZERO)).inflate(24));
            h.succeed();
        });
    }

    /** The config before arenaChangesOffFallsBack changed it, or null. */
    private static Boolean arenaBefore;

    /** After the arena-off batch, however its test ended: the config is back as it was. */
    @AfterBatch(batch = "seraph_arena_off")
    public static void restoreArenaChanges(ServerLevel level) {
        if (arenaBefore != null) ModConfig.ARENA_CHANGES.set(arenaBefore);
        arenaBefore = null;
    }

    /**
     * {@code fights.arenaChanges=false}: no block changes. Stage 2's pillars become radiant wells (steady zones) that never
     * strike during the stage change but strike a player standing in one after it; nothing shields the seraph. The choir's
     * crystals become wells too, and nothing heals it. In a batch of its own, since the config is global. The stage
     * change's scene counts the seraph's own ticks and the wells pulse on the level's, so the strike is checked after the
     * scene's real end and the second pulse after it; the stage 3 steps follow the second stage change's real end the
     * same way.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 460, batch = "seraph_arena_off")
    public static void arenaChangesOffFallsBack(GameTestHelper h) {
        arenaBefore = ModConfig.ARENA_CHANGES.get();
        ModConfig.ARENA_CHANGES.set(false);
        Map<BlockPos, BlockState> before = snapshot(h);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 1.5));
        Bosses2Tests.hurtable(p);
        AstralSeraph boss = seraph(h, new BlockPos(8, 2, 8), 0);
        BossClock clock = BossClock.of(h, boss);
        boss.setNoAi(true);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        float[] dealt = tracker(h, boss, p);
        Vec3[] well = {null};
        clock.at(START - 5, () -> boss.setNoAi(false));
        Vec3 middle = h.absoluteVec(new Vec3(8.5, 2, 8.5));
        clock.at(START, () -> {
            boss.moveTo(middle.x, middle.y, middle.z);
            boss.setHealth(boss.getMaxHealth() * 0.6f);
        });
        clock.at(START + 3, () -> {
            List<WarningZone> wells = steadyZones(h, boss, Telegraph.Shape.CIRCLE).stream()
                    .filter(z -> Math.abs(z.size() - AstralSeraph.WELL_RADIUS) < 0.01).toList();
            CoreTests.eq(h, AstralSeraph.PILLARS, wells.size(), "a radiant well for each pillar");
            h.assertFalse(boss.shielded(), "nothing shields the seraph");
            well[0] = wells.get(0).position();
            p.teleportTo(well[0].x, well[0].y, well[0].z);
            dealt[0] = 0;
        });
        clock.at(START + CelestialBoss.TRANSITION_TICKS, () -> {
            CoreTests.eq(h, 0f, dealt[0], "no strike during the stage change");
            p.teleportTo(well[0].x, well[0].y, well[0].z);
        });
        // on the boss's clock: the first stage change's real end, the strike's check, the second stage change's real end
        long[] sceneEnd = {-1}, struck = {-1}, stage3At = {-1};
        h.onEachTick(() -> {
            if (sceneEnd[0] < 0 && clock.lag() >= 0 && clock.tick() > START + 3 && boss.scene() == BossScene.NONE) sceneEnd[0] = clock.tick();
            // stage 3's index and its scene are set together, so stage 3 without a scene is after that scene
            if (stage3At[0] < 0 && struck[0] >= 0 && boss.phase() == 2 && boss.scene() == BossScene.NONE) stage3At[0] = clock.tick();
        });
        atClock(h, clock, () -> sceneEnd[0] < 0 ? -1 : sceneEnd[0] + 2L * AstralSeraph.WELL_EVERY + 4, () -> {
            h.assertTrue(dealt[0] > 0, "the well struck the player standing in it after the stage change");
            Vec3 away = h.absoluteVec(new Vec3(8.5, 2, 1.5));
            p.teleportTo(away.x, away.y, away.z);
            boss.setHealth(boss.getMaxHealth() * 0.3f);
            struck[0] = clock.tick();
        });
        java.util.function.LongSupplier choirAt = () -> stage3At[0] < 0 ? -1 : stage3At[0] + 5;
        BossAttack choir = boss.attack("crystal_choir");
        atClock(h, clock, choirAt, () -> {
            CoreTests.eq(h, 2, boss.phase(), "stage 3");
            CoreTests.eq(h, BossScene.NONE, boss.scene(), "the stage change is over");
            boss.moveTo(middle.x, middle.y, middle.z); // its crystals on the floor, round the middle
            boss.setDeltaMovement(Vec3.ZERO);
            boss.forceAttack(choir, p);
        });
        atClock(h, clock, () -> choirAt.getAsLong() < 0 ? -1 : choirAt.getAsLong() + 1 + choir.impactTick() + 2, () -> {
            long wells = steadyZones(h, boss, Telegraph.Shape.CIRCLE).stream().filter(z -> Math.abs(z.size() - 1.2f) < 0.01).count();
            h.assertTrue(wells >= 1, "the choir's crystals became wells: " + wells);
            CoreTests.eq(h, List.of(), boss.choirCrystals(), "no crystal");
            boss.setHealth(boss.getMaxHealth() * 0.3f);
        });
        atClock(h, clock, () -> choirAt.getAsLong() < 0 ? -1 : choirAt.getAsLong() + 1 + choir.impactTick() + 45, () -> {
            h.assertTrue(boss.getHealth() <= boss.getMaxHealth() * 0.3f + 0.01f, "nothing healed it: " + boss.getHealth() / boss.getMaxHealth());
            CoreTests.eq(h, List.of(), changes(h, before), "blocks changed with arena changes off");
            CoreTests.eq(h, 0, boss.arena().count(), "no edit");
            ModConfig.ARENA_CHANGES.set(arenaBefore);
            arenaBefore = null;
            done(h, boss, p);
            h.succeed();
        });
    }

    /**
     * Runs {@code r} once, on the first test tick at which the boss's clock ({@link BossClock#tick}) has reached
     * {@code at}, once that is known ({@code at} gives -1 until then): a step timed by what the boss did, registered at
     * setup with the rest.
     */
    private static void atClock(GameTestHelper h, BossClock clock, java.util.function.LongSupplier at, Runnable r) {
        boolean[] ran = {false};
        h.onEachTick(() -> {
            long t = at.getAsLong();
            if (!ran[0] && t >= 0 && clock.lag() >= 0 && clock.tick() >= t) {
                ran[0] = true;
                r.run();
            }
        });
    }

    // ------------------------------------------------------------------ the minion

    /**
     * crystal_wardens adds two Crystal Wardens, never more than four of the seraph's minions alive: forced again with two
     * alive it makes two more, and then the attack can no longer start; the wardens die with the seraph. In a batch of
     * its own: minions.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "seraph_minions")
    public static void wardensKeepTheCapAndDieWithTheSeraph(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 2.5));
        AstralSeraph boss = seraph(h, new BlockPos(8, 2, 8), 1);
        boss.setNoAi(true);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        BossAttack wardens = boss.attack("crystal_wardens");
        int run = wardens.duration() + 2;
        h.onEachTick(() -> p.setHealth(p.getMaxHealth())); // the wardens go for the player
        h.runAfterDelay(5, () -> {
            boss.setNoAi(false);
            boss.forceAttack(wardens, p);
        });
        h.runAfterDelay(5 + run, () -> {
            CoreTests.eq(h, 2, boss.minionCount(), "wardens after the first summons");
            boss.setCooldown(wardens, 0);
            h.assertTrue(boss.canStart(wardens, p), "with two alive it can summon again");
            boss.forceAttack(wardens, p);
        });
        h.runAfterDelay(5 + 2 * run, () -> {
            CoreTests.eq(h, CelestialBoss.MAX_MINIONS, boss.minionCount(), "wardens at the cap");
            boss.forceAttack(wardens, p);
        });
        h.runAfterDelay(5 + 3 * run, () -> {
            CoreTests.eq(h, CelestialBoss.MAX_MINIONS, boss.minionCount(), "still at the cap after a third summons");
            boss.setCooldown(wardens, 0);
            h.assertFalse(boss.canStart(wardens, p), "at the cap the summons cannot start");
            boss.hurt(h.getLevel().damageSources().genericKill(), Float.MAX_VALUE);
        });
        h.runAfterDelay(5 + 3 * run + 3, () -> {
            long alive = h.getLevel().getEntitiesOfClass(CrystalWarden.class, new AABB(h.absolutePos(BlockPos.ZERO)).inflate(24), CrystalWarden::isAlive).size();
            CoreTests.eq(h, 0L, alive, "wardens alive once the seraph died");
            h.getLevel().getServer().getPlayerList().remove(p);
            clearDrops(h, new AABB(h.absolutePos(BlockPos.ZERO)).inflate(24));
            h.succeed();
        });
    }

    /**
     * The Crystal Warden's ram: once its spawn is over it moves to a survival player, winds up and hits on its impact tick
     * (not before), for 6 times the boss damage multiplier, and weakens the player. In a batch of its own: the survival
     * player would draw the other tests' minions and bosses.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "seraph_minion_combat")
    public static void wardenRamsAndWeakens(GameTestHelper h) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        AstralSeraph boss = seraph(h, new BlockPos(13, 2, 13), 0);
        boss.setNoAi(true);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 4.5));
        BossMinion[] m = {null};
        long[] swungAt = {-1}, hitAt = {-1}, emergedAt = {-1};
        float[] lost = {0};
        h.runAfterDelay(62, () -> {
            CoreTests.eq(h, 1, boss.summonMinions(1), "the warden appears");
            m[0] = boss.minions().get(0);
            Vec3 at = h.absoluteVec(new Vec3(4.5, 2, 7.5));
            m[0].moveTo(at.x, at.y, at.z, 180, 0);
            m[0].setTarget(p);
        });
        h.onEachTick(() -> {
            if (m[0] == null) return;
            if (emergedAt[0] < 0 && !m[0].isEmerging()) emergedAt[0] = h.getTick();
            if (swungAt[0] < 0 && m[0].swingTick() >= 0) swungAt[0] = h.getTick();
            if (hitAt[0] < 0 && p.getHealth() < p.getMaxHealth()) {
                hitAt[0] = h.getTick();
                lost[0] = p.getMaxHealth() - p.getHealth();
            }
        });
        h.succeedWhen(() -> {
            h.assertTrue(hitAt[0] > 0, "the warden hit the player");
            h.assertTrue(swungAt[0] >= emergedAt[0] && emergedAt[0] >= 62 + BossMinion.SPAWN_TICKS,
                    "no ram during its spawn: emerged at " + emergedAt[0] + ", swung at " + swungAt[0]);
            CoreTests.eq(h, (long) m[0].attackImpactTick(), hitAt[0] - swungAt[0], "ticks from the swing to the hit");
            float want = (float) (6 * ModConfig.BOSS_DAMAGE_MULT.get());
            h.assertTrue(Math.abs(lost[0] - want) < 0.01f, "the hit took " + lost[0] + ", expected " + want);
            h.assertTrue(p.hasEffect(MobEffects.WEAKNESS), "the hit weakens the player");
            h.assertTrue(p.getLastDamageSource() != null && p.getLastDamageSource().getEntity() == m[0], "the warden dealt it");
            boss.discard();
            h.getLevel().getServer().getPlayerList().remove(p);
        });
    }

    // ------------------------------------------------------------------ AI rules

    /**
     * A flier: the seraph has no anti-air move and never grounds it; it chases instead, level with it (its hover height
     * drops to {@link AstralSeraph#CHASE_HOVER}) and closing in.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 140, batch = MECHANICS, skyAccess = true)
    public static void flierIsChasedNotGrounded(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 12, 2.5));
        p.getAbilities().mayfly = true;
        p.getAbilities().flying = true;
        p.onUpdateAbilities();
        AstralSeraph boss = seraph(h, SERAPH_ON, 0);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        double[] startDist = {0};
        h.onEachTick(() -> p.setHealth(p.getMaxHealth()));
        h.runAfterDelay(2, () -> startDist[0] = boss.distanceTo(p));
        h.runAfterDelay(100, () -> {
            h.assertTrue(boss.chasingFlier(), "it chases the flier");
            h.assertFalse(p.hasEffect(GroundedEffect.GROUNDED), "the flier is not grounded");
            h.assertTrue(p.getAbilities().flying, "still flying");
            h.assertTrue(boss.distanceTo(p) < startDist[0] - 2, "it closed in: " + startDist[0] + " -> " + boss.distanceTo(p));
            h.assertTrue(Math.abs(boss.getY() - p.getY()) < AstralSeraph.CHASE_HOVER + 2,
                    "level with the flier: " + (boss.getY() - p.getY()) + " above it");
            done(h, boss, p);
            h.succeed();
        });
    }

    /**
     * The chase's lag: a target only high above the ground (no flight) is chased after {@link BossAi#HIGH_TICKS} ticks up
     * there, not before; back on the ground for a moment it is still chased, and after {@link AstralSeraph#CHASE_OFF_TICKS}
     * ticks no longer.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = MECHANICS, skyAccess = true)
    public static void chaseWaitsAndLingers(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 10, 4.5)); // no physics: it stays 8 up
        AstralSeraph boss = seraph(h, SERAPH_ON, 0);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        h.onEachTick(() -> p.setHealth(p.getMaxHealth()));
        h.runAfterDelay(2, () -> h.assertTrue(com.celestialascent.boss.BossAi.heightAboveGround(p) > com.celestialascent.boss.BossAi.FLY_HEIGHT,
                "the player is high above the floor"));
        h.runAfterDelay(com.celestialascent.boss.BossAi.HIGH_TICKS - 15, () -> h.assertFalse(boss.chasingFlier(), "not chased yet"));
        h.runAfterDelay(com.celestialascent.boss.BossAi.HIGH_TICKS + 10, () -> {
            h.assertTrue(boss.chasingFlier(), "chased after its wait");
            Vec3 down = h.absoluteVec(new Vec3(8.5, 2, 4.5));
            p.teleportTo(down.x, down.y, down.z);
        });
        h.runAfterDelay(com.celestialascent.boss.BossAi.HIGH_TICKS + 20, () -> h.assertTrue(boss.chasingFlier(), "still chased a moment after landing"));
        h.runAfterDelay(com.celestialascent.boss.BossAi.HIGH_TICKS + 15 + AstralSeraph.CHASE_OFF_TICKS + 5, () -> {
            h.assertFalse(boss.chasingFlier(), "no longer chased once down a while");
            done(h, boss, p);
            h.succeed();
        });
    }

    /** The ranged rule: arrows from about 20 blocks away bring the dive, the seraph's gap closer, not the ward. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 120, batch = MECHANICS)
    public static void rangedCheeseBringsTheDive(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(0.5, 2, 0.5));
        AstralSeraph boss = seraph(h, new BlockPos(15, 2, 15), 0);
        boss.setNoAi(true); // no flying in to circle the player before the arrows
        target(h, boss, p);
        AiRuleTests.idle(boss);
        boss.setCooldown(boss.attack("dive"), 0);
        boolean[] dived = {false};
        h.onEachTick(() -> {
            if (boss.currentAttack() == boss.attack("dive")) dived[0] = true;
            p.setHealth(p.getMaxHealth());
        });
        h.runAfterDelay(START - 1, () -> boss.setNoAi(false));
        for (int i = 0; i < 5; i++) {
            h.runAfterDelay(START + i, () -> {
                net.minecraft.world.entity.projectile.Arrow arrow = new net.minecraft.world.entity.projectile.Arrow(boss.level(), p,
                        new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.ARROW), null);
                boss.invulnerableTime = 0;
                boss.hurt(boss.damageSources().arrow(arrow, p), 2f);
            });
        }
        h.runAfterDelay(START + 30, () -> {
            h.assertTrue(dived[0], "the seraph answered with its dive");
            h.assertFalse(boss.isWarded(), "no ward when the dive could answer");
            done(h, boss, p);
            h.succeed();
        });
    }

    /** A stone hut round the player (5x5 inside, 4 high, roofed), so no boss outside can see it. */
    private static List<BlockPos> hut(GameTestHelper h, int x0, int z0) {
        List<BlockPos> out = new ArrayList<>();
        for (int x = x0; x <= x0 + 6; x++) {
            for (int z = z0; z <= z0 + 6; z++) {
                for (int y = 2; y <= 6; y++) {
                    boolean wall = x == x0 || x == x0 + 6 || z == z0 || z == z0 + 6 || y == 6;
                    if (!wall) continue;
                    BlockPos at = new BlockPos(x, y, z);
                    h.setBlock(at, Blocks.STONE_BRICKS);
                    out.add(h.absolutePos(at));
                }
            }
        }
        return out;
    }

    private static void clearHut(GameTestHelper h, List<BlockPos> hut) {
        int quiet = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
        for (BlockPos w : hut) h.getLevel().setBlock(w, Blocks.AIR.defaultBlockState(), quiet);
    }

    /**
     * The hiding rule: a target out of sight in a hut for 80 ticks is answered by the seraph's own hook, which blinks it
     * next to the target (inside the hut: no arena edit, no broken wall).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = MECHANICS)
    public static void hidingTargetIsBlinkedTo(GameTestHelper h) {
        List<BlockPos> hut = hut(h, 1, 1);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 4.5));
        AstralSeraph boss = seraph(h, new BlockPos(12, 2, 13), 0);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        h.onEachTick(() -> p.setHealth(p.getMaxHealth()));
        h.runAfterDelay(3, () -> h.assertFalse(boss.hasLineOfSight(p), "the hut hides the player"));
        h.runAfterDelay(150, () -> {
            h.assertTrue(boss.ai().hiddenAnswers() >= 1, "the hiding rule answered");
            h.assertTrue(boss.distanceTo(p) < 4, "the seraph blinked next to the player: " + boss.distanceTo(p));
            CoreTests.eq(h, 0, boss.arena().count(), "no arena edit (it blinks, it does not break the hut)");
            done(h, boss, p);
            clearHut(h, hut);
            h.succeed();
        });
    }

    /** The hiding answer blows the target out of hiding with the wing gust, when the gust can start: it starts at once. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 100, batch = MECHANICS)
    public static void hidingAnswerGustsTheTarget(GameTestHelper h) {
        List<BlockPos> hut = hut(h, 1, 1);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 4.5));
        AstralSeraph boss = seraph(h, new BlockPos(12, 2, 13), 0);
        boss.setNoAi(true);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        boss.setCooldown(boss.attack("wing_gust"), 0);
        h.runAfterDelay(5, () -> {
            h.assertFalse(boss.hasLineOfSight(p), "the hut hides the player");
            h.assertTrue(boss.answerHidden(p), "the seraph answered");
            h.assertTrue(boss.distanceTo(p) < 4, "it blinked next to the player: " + boss.distanceTo(p));
            CoreTests.eq(h, boss.attack("wing_gust"), boss.currentAttack(), "its wing gust started");
            done(h, boss, p);
            clearHut(h, hut);
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ a real fight

    /**
     * A real fight on the seraph's own AI through all three stages (its pillars, choir crystals and minions included),
     * then its death: once the death scene is over, the arena is exactly as before. In a batch of its own: the seraph
     * circles past the floor, and its arena reaches past it.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 760, batch = "seraph_fight")
    public static void realFightRestoresTheArena(GameTestHelper h) {
        Map<BlockPos, BlockState> before = snapshot(h);
        Vec3 stand = h.absoluteVec(new Vec3(8.5, 2, 8.5));
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 8.5));
        AstralSeraph boss = seraph(h, new BlockPos(8, 2, 13), 0);
        target(h, boss, p);
        List<String> seen = new ArrayList<>();
        int fightEnd = 540;
        for (int t = 1; t <= fightEnd; t++) {
            int tick = t;
            h.runAfterDelay(t, () -> {
                if (!boss.isAlive()) return;
                p.setHealth(p.getMaxHealth());
                p.removeAllEffects();
                p.teleportTo(stand.x, stand.y, stand.z); // the player stays in the middle; the seraph circles it
                if (boss.currentAttack() != null && !seen.contains(boss.currentAttack().id)) seen.add(boss.currentAttack().id);
                if (tick == 140) boss.setHealth(boss.getMaxHealth() * 0.6f);
                if (tick == 320) boss.setHealth(boss.getMaxHealth() * 0.3f);
            });
        }
        h.runAfterDelay(fightEnd + 2, () -> {
            h.assertTrue(boss.isAlive(), "the seraph survived its own fight");
            CoreTests.eq(h, 2, boss.phase(), "it reached stage 3");
            h.assertTrue(seen.size() >= 3, "it used at least three attacks, " + seen);
            h.assertTrue(boss.arena().count() > 0, "the arena changed during the fight (pillars)");
            boss.hurt(h.getLevel().damageSources().genericKill(), Float.MAX_VALUE);
        });
        h.runAfterDelay(fightEnd + 6 + CelestialBoss.DEATH_TICKS, () -> {
            h.assertTrue(boss.isRemoved(), "the death scene is over");
            CoreTests.eq(h, List.of(), changes(h, before), "blocks that differ after the fight");
            CoreTests.eq(h, 0, boss.arena().count(), "no edit left");
            clearDrops(h, new AABB(h.absolutePos(BlockPos.ZERO)).inflate(32));
            AiRuleTests.unpin(boss);
            h.getLevel().getServer().getPlayerList().remove(p);
            h.succeed();
        });
    }
    // ------------------------------------------------------------------ the animation set: intro and death effects

    /**
     * The seraph's sprays of feathers (Fx 2.0 feather debris of more than one feather: its ambient single feathers are left
     * out) running now that started at most {@code maxAge} ticks ago (0: this tick).
     */
    static int featherSprays(AstralSeraph boss, int maxAge) {
        return (int) boss.runningFx().stream().filter(f -> f.spec().kind() == com.celestialascent.core.Fx2.Kind.DEBRIS
                && com.celestialascent.core.Fx2Shapes.debrisPiece(f.spec()) == com.celestialascent.core.Fx2.Piece.FEATHER
                && com.celestialascent.core.Fx2Shapes.debrisCount(f.spec()) > 1 && f.age() <= maxAge).count();
    }

    /**
     * Records, as a seraph dies, its height over {@code floor} on the fall's DEATH tick (into {@code atFall}) and the DEATH
     * tick its dissolve's ring of feathers starts (into {@code dissolvedAt}): the tick {@link AstralSeraph#DISSOLVE_SPRAYS}
     * sprays start at once (a wing pair's failing throws two). The death's effects run in the entity's tick: seen on their
     * tick.
     */
    private static void watchDeath(GameTestHelper h, AstralSeraph boss, double floor, double[] atFall, int[] dissolvedAt) {
        h.onEachTick(() -> {
            if (!boss.isDeadOrDying() || boss.isRemoved()) return;
            if (boss.deathTime == boss.sceneTickOf(BossScene.DEATH, AstralSeraph.DEATH_FALL)) atFall[0] = boss.getY() - floor;
            if (dissolvedAt[0] < 0 && featherSprays(boss, 0) >= AstralSeraph.DISSOLVE_SPRAYS) dissolvedAt[0] = boss.deathTime;
        });
    }

    /**
     * The intro: the cocoon of wings opens on the clip's {@link AstralSeraph#INTRO_UNFURL}, shown {@link CelestialBoss#clipLag}
     * ticks behind the scene ({@link AstralSeraph#introUnfurl}): its sprays of feathers start on exactly that scene tick,
     * none before, and are gone again once they have drifted.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 120, batch = "seraph_intro", skyAccess = true)
    public static void introOpensItsWingsOnTheClip(GameTestHelper h) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        AstralSeraph boss = h.spawn(Stars.SERAPH.get(), new BlockPos(8, 2, 8));
        BossClock clock = BossClock.of(h, boss);
        CoreTests.eq(h, AstralSeraph.INTRO_UNFURL + boss.clipLag(), boss.introUnfurl(), "the unfurl: the clip's, shown its lag later");
        long[] seenAt = {-1};
        h.onEachTick(() -> {
            if (seenAt[0] < 0 && boss.scene() == BossScene.INTRO && featherSprays(boss, 1000) > 0) {
                seenAt[0] = h.getLevel().getGameTime() - boss.sceneStart();
            }
        });
        clock.at(4, () -> CoreTests.eq(h, BossScene.INTRO, boss.scene(), "the intro runs"));
        clock.at(boss.introUnfurl() + 3, () -> {
            // The feathers come from a scheduled task (ServerTickEvent.Post), which runs after this test's tick callbacks
            // in the same server tick: the test sees them one tick after the scene tick they appear on.
            CoreTests.eq(h, (long) boss.introUnfurl() + 1, seenAt[0], "the feathers fly on the unfurl's scene tick");
            CoreTests.eq(h, AstralSeraph.UNFURL_SPRAYS, featherSprays(boss, 1000), "its sprays of feathers");
        });
        clock.at(boss.introUnfurl() + AstralSeraph.FEATHER_LIFE + 4, () -> {
            CoreTests.eq(h, 0, featherSprays(boss, 1000), "feathers left once they have drifted");
            boss.discard();
            h.succeed();
        });
    }

    /**
     * The death in the air: a seraph killed standing on the floor rises as the blow throws it up, until it has
     * {@link AstralSeraph#DEATH_ROOM} of air under it, before its fall begins (its clip falls that far, never into the
     * ground), then stays there; its ring of feathers flies on {@link AstralSeraph#deathDissolveTick} (the clip's dissolve,
     * shown its lag later), and it is removed at the end of the scene.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "seraph_death", skyAccess = true)
    public static void deathRisesForItsFallAndDissolvesOnTheClip(GameTestHelper h) {
        AstralSeraph boss = seraph(h, new BlockPos(8, 2, 8), 0);
        double floor = boss.getY();
        int[] dissolvedAt = {-1};
        double[] atFall = {-1};
        watchDeath(h, boss, floor, atFall, dissolvedAt);
        h.runAfterDelay(2, () -> {
            boss.hurt(h.getLevel().damageSources().genericKill(), Float.MAX_VALUE);
            CoreTests.eq(h, BossScene.DEATH, boss.scene(), "the death");
            CoreTests.eq(h, AstralSeraph.DEATH_DISSOLVE + 1 + boss.clipLag(), boss.deathDissolveTick(), "the dissolve: the clip's, shown its lag later");
        });
        h.runAfterDelay(2 + CelestialBoss.DEATH_TICKS - 10, () -> {
            h.assertTrue(atFall[0] >= AstralSeraph.DEATH_ROOM && atFall[0] < AstralSeraph.DEATH_ROOM + AstralSeraph.DEATH_RISE + 1e-6,
                    "room for the fall as it begins: " + atFall[0] + " blocks over the floor");
            CoreTests.eq(h, atFall[0], boss.getY() - floor, "it stays at that height after the fall began");
            CoreTests.eq(h, boss.deathDissolveTick(), dissolvedAt[0], "its ring of feathers flew on the dissolve's tick");
        });
        h.runAfterDelay(2 + CelestialBoss.DEATH_TICKS + 4, () -> {
            h.assertTrue(boss.isRemoved(), "removed after the death");
            clearDrops(h, new AABB(h.absolutePos(BlockPos.ZERO)).inflate(24));
            h.succeed();
        });
    }

    /** The cinematic-scenes setting before plainDeathFitsItsClip turned it off, or null. */
    private static Boolean scenesBefore;

    /** After the plain-death batch, however its test ended: the config is back as it was. */
    @AfterBatch(batch = "seraph_plain_death")
    public static void restoreScenes(ServerLevel level) {
        if (scenesBefore != null) ModConfig.CINEMATIC_SCENES.set(scenesBefore);
        scenesBefore = null;
    }

    /**
     * {@code fights.cinematicScenes=false}: no intro (so no cocoon feathers); the 80-tick death plays the 140-tick clip at
     * 1.75 and its effects keep up with it: the rise for the fall is done before the faster fall begins, and the
     * dissolve's feathers fly on {@link AstralSeraph#deathDissolveTick} (scene tick round(1 + 97 / 1.75)), well before the
     * seraph is removed. In a batch of its own, since the config is global; it is put back as soon as the death has begun
     * (the death keeps the length it began with), and after the batch whatever happened.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 160, batch = "seraph_plain_death", skyAccess = true)
    public static void plainDeathFitsItsClip(GameTestHelper h) {
        scenesBefore = ModConfig.CINEMATIC_SCENES.get();
        ModConfig.CINEMATIC_SCENES.set(false);
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        AstralSeraph boss = h.spawn(Stars.SERAPH.get(), new BlockPos(8, 2, 8)); // a fresh one: no intro without scenes
        double floor = boss.getY();
        int[] dissolvedAt = {-1};
        double[] atFall = {-1};
        watchDeath(h, boss, floor, atFall, dissolvedAt);
        h.runAfterDelay(4, () -> {
            CoreTests.eq(h, BossScene.NONE, boss.scene(), "no intro without cinematic scenes");
            CoreTests.eq(h, 0, featherSprays(boss, 1000), "no cocoon feathers either");
            boss.hurt(h.getLevel().damageSources().genericKill(), Float.MAX_VALUE);
        });
        h.runAfterDelay(6, () -> {
            CoreTests.eq(h, BossScene.DEATH, boss.scene(), "the plain death");
            CoreTests.eq(h, CelestialBoss.DEATH_TICKS_PLAIN, boss.sceneLength(), "synced plain death length");
            CoreTests.eq(h, 1.75, boss.sceneSpeed(BossScene.DEATH), "the 140-tick clip into the 80-tick death");
            CoreTests.eq(h, (int) Math.round(1 + (boss.mainBlendTicks() + AstralSeraph.DEATH_DISSOLVE + 1) / 1.75), boss.deathDissolveTick(),
                    "the dissolve tick");
            h.assertTrue(boss.deathDissolveTick() < CelestialBoss.DEATH_TICKS_PLAIN - 10, "the dissolve comes well before the end");
            restoreScenes(h.getLevel()); // the death keeps the length it began with
        });
        h.runAfterDelay(4 + CelestialBoss.DEATH_TICKS_PLAIN + 4, () -> {
            h.assertTrue(boss.isRemoved(), "removed after the plain death");
            h.assertTrue(atFall[0] >= AstralSeraph.DEATH_ROOM, "room for the faster fall as it begins: " + atFall[0] + " blocks");
            CoreTests.eq(h, boss.deathDissolveTick(), dissolvedAt[0], "its ring of feathers flew on the dissolve's tick");
            clearDrops(h, new AABB(h.absolutePos(BlockPos.ZERO)).inflate(24));
            h.succeed();
        });
    }

    /**
     * The seraph's light lances lead a player by its own walking, as the Sun Herald's rain does: a player's walking never shows in its
     * delta movement on the server (a test player keeps its last knockback there for ever), so a player is led by
     * {@code getKnownMovement} (zero for a player that sent no move), 10 of its moves ahead, level; a mob by its delta
     * movement.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 40, batch = MECHANICS)
    public static void lancesLeadAPlayerByItsOwnMove(GameTestHelper h) {
        AstralSeraph boss = seraph(h, SERAPH_ON, 0);
        boss.setNoAi(true);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 6.5));
        p.setDeltaMovement(0.8, 0.1, 0); // a knockback the test player keeps
        Vec3 lead = boss.lanceLead(p);
        h.assertTrue(lead.distanceTo(p.position()) < 1e-9, "no move sent: led to where it stands, not by its delta movement: " + lead.subtract(p.position()));
        p.setKnownMovement(new Vec3(0.12, 0.3, -0.05));
        lead = boss.lanceLead(p);
        h.assertTrue(lead.distanceTo(p.position().add(1.2, 0, -0.5)) < 1e-9, "led 10 of its moves ahead, level: " + lead.subtract(p.position()));
        net.minecraft.world.entity.animal.Pig pig = h.spawn(net.minecraft.world.entity.EntityType.PIG, new BlockPos(12, 2, 6));
        pig.setNoAi(true);
        pig.setDeltaMovement(0.05, 0, 0.02);
        lead = boss.lanceLead(pig);
        h.assertTrue(lead.distanceTo(pig.position().add(0.5, 0, 0.2)) < 1e-9, "a mob: by its delta movement: " + lead.subtract(pig.position()));
        pig.discard();
        done(h, boss, p);
        h.succeed();
    }
}

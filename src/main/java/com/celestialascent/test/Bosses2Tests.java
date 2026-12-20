package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.abyss.Abyss;
import com.celestialascent.boss.AttackEndProbe;
import com.celestialascent.boss.BossAttack;
import com.celestialascent.boss.BossAttack.Window;
import com.celestialascent.boss.BossCombo;
import com.celestialascent.boss.BossScene;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.Telegraph;
import com.celestialascent.boss.WarningZone;
import com.celestialascent.core.Fx;
import com.celestialascent.core.ModConfig;
import com.celestialascent.empire.Empire;
import com.celestialascent.progress.Progress;
import com.celestialascent.stars.Stars;
import com.celestialascent.titans.Element;
import com.celestialascent.titans.Titans;
import com.celestialascent.weapons.BossCounters;
import com.celestialascent.weapons.Enchants;
import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Tests for the boss overhaul (2.0): the attack timeline, warning zones, combos, exhaustion and, later, the rest of the combat framework. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class Bosses2Tests {
    private Bosses2Tests() {}

    @GameTest(template = CoreTests.FLOOR)
    public static void attackWindowsSplitDuration(GameTestHelper h) {
        BossAttack a = BossAttack.of("t").windup(10).active(5).recovery(8);
        CoreTests.eq(h, Window.WINDUP, a.window(0), "window at 0");
        CoreTests.eq(h, Window.WINDUP, a.window(9), "window at 9");
        CoreTests.eq(h, Window.ACTIVE, a.window(10), "window at 10");
        CoreTests.eq(h, Window.ACTIVE, a.window(14), "window at 14");
        CoreTests.eq(h, Window.RECOVERY, a.window(15), "window at 15");
        CoreTests.eq(h, Window.RECOVERY, a.window(22), "window at 22");
        CoreTests.eq(h, 10, a.impactTick(), "impact tick");
        CoreTests.eq(h, 23, a.duration(), "total duration");

        // Attacks not yet converted keep their old timing: all of duration(n) is ACTIVE.
        BossAttack d = BossAttack.of("d").duration(30);
        CoreTests.eq(h, 0, d.windupTicks(), "legacy windup");
        CoreTests.eq(h, 30, d.activeTicks(), "legacy active");
        CoreTests.eq(h, 0, d.recoveryTicks(), "legacy recovery");
        CoreTests.eq(h, 30, d.duration(), "legacy duration");
        h.succeed();
    }

    /**
     * The attack logic runs through WINDUP (telegraphs) and ACTIVE, and stops in RECOVERY: the player's opening.
     * The hit (onImpact) lands once, on the first ACTIVE tick, before that tick's onTick. One shared log pins the order
     * (FrostTitanTests pins it through a real boss's loop too).
     */
    @GameTest(template = CoreTests.FLOOR)
    public static void attackTicksFollowWindows(GameTestHelper h) {
        List<String> log = new ArrayList<>();
        BossAttack a = BossAttack.of("t").windup(3).active(2).recovery(2)
                .onTick((b, t, i) -> log.add("tick " + i))
                .onImpact((b, t, i) -> log.add("impact " + i));
        for (int i = 0; i < a.duration(); i++) a.tick(null, null, i);
        CoreTests.eq(h, List.of("tick 0", "tick 1", "tick 2", "impact 3", "tick 3", "tick 4"), log, "callbacks in order");
        h.succeed();
    }

    /** Timing mistakes fail when the boss registers its attacks, not as a silent no-op attack in a fight. */
    @GameTest(template = CoreTests.FLOOR)
    public static void attackTimingIsValidated(GameTestHelper h) {
        assertThrows(h, IllegalArgumentException.class, () -> BossAttack.of("x").active(0), "active(0)");
        assertThrows(h, IllegalArgumentException.class, () -> BossAttack.of("x").duration(0), "duration(0)");
        assertThrows(h, IllegalArgumentException.class, () -> BossAttack.of("x").windup(-1), "windup(-1)");
        assertThrows(h, IllegalArgumentException.class, () -> BossAttack.of("x").recovery(-1), "recovery(-1)");
        // duration(n) is the legacy single window: mixing it with windows that are already set is a mistake.
        assertThrows(h, IllegalStateException.class, () -> BossAttack.of("x").windup(5).duration(30), "windup then duration");
        assertThrows(h, IllegalStateException.class, () -> BossAttack.of("x").recovery(5).duration(30), "recovery then duration");

        // ...and the other way round: windows after duration(n) would silently make a longer attack.
        assertThrows(h, IllegalStateException.class, () -> BossAttack.of("x").duration(30).windup(5), "duration then windup");
        assertThrows(h, IllegalStateException.class, () -> BossAttack.of("x").duration(30).recovery(5), "duration then recovery");
        CoreTests.eq(h, 30, BossAttack.of("x").duration(30).windup(0).recovery(0).duration(), "zero windows after duration");

        // An attack with windows names its ACTIVE time (checked once the boss has registered its attacks): it must
        // not silently get the default 20 ticks.
        assertThrows(h, IllegalStateException.class, () -> BossAttack.of("x").windup(10).recovery(5).validate(), "windup + recovery without active(n)");
        assertThrows(h, IllegalStateException.class, () -> BossAttack.of("x").recovery(5).validate(), "recovery without active(n)");
        assertThrows(h, IllegalStateException.class, () -> BossAttack.of("x").windup(0).validate(), "windup(0) without active(n)");
        BossAttack.of("x").windup(10).active(20).recovery(5).validate();
        BossAttack.of("x").active(20).windup(10).validate();
        BossAttack.of("x").duration(30).validate();
        BossAttack.of("x").validate();
        // Skipping the windup in a chain needs a windup to skip.
        assertThrows(h, IllegalStateException.class, () -> BossAttack.of("x").duration(30).chainSkipsWindup().validate(), "chainSkipsWindup without windup");
        BossAttack.of("x").windup(10).active(5).chainSkipsWindup().validate();
        h.assertFalse(BossAttack.of("x").windup(10).active(5).skipsWindupInChain(), "a chained attack keeps its windup by default");

        // The smallest valid timings are accepted.
        BossAttack min = BossAttack.of("x").windup(0).active(1).recovery(0);
        CoreTests.eq(h, 1, min.duration(), "shortest attack");
        CoreTests.eq(h, 1, BossAttack.of("x").windup(0).recovery(0).duration(1).duration(), "duration after zero windows");
        // A weight below 1 would break the AI's weighted draw.
        assertThrows(h, IllegalStateException.class, () -> BossAttack.of("x").duration(30).weight(0).validate(), "weight 0");
        BossAttack.of("x").duration(30).weight(1).validate();
        h.succeed();
    }

    /**
     * Every boss of the mod registers attacks that pass validation (its constructor checks them) and only names a
     * {@code variantOf} base that exists on the same boss, since a variant shares its base's cooldown.
     */
    @GameTest(template = CoreTests.FLOOR)
    public static void variantsNameAnAttackOfTheirBoss(GameTestHelper h) {
        int bosses = 0;
        for (EntityType<?> type : BuiltInRegistries.ENTITY_TYPE) {
            if (!EntityType.getKey(type).getNamespace().equals(CelestialAscent.MODID)) continue;
            if (!(type.create(h.getLevel()) instanceof CelestialBoss boss)) continue;
            bosses++;
            for (BossAttack a : boss.moveset()) {
                if (!a.baseId().equals(a.id) && boss.attack(a.baseId()) == null) {
                    h.fail(EntityType.getKey(type) + ": attack " + a.id + " is a variant of " + a.baseId() + ", which this boss does not have");
                }
            }
        }
        h.assertTrue(bosses >= 10, "found every boss type, found " + bosses);
        h.succeed();
    }

    /**
     * A combo is checked when its boss registers it: its links exist, there are at least two, its phase allows them and
     * leaves a phase in which all of them run, its weight can be drawn, its id is unique, no link follows itself, and
     * an ultimate (which exhausts the boss) can only be the last link.
     */
    @GameTest(template = CoreTests.FLOOR, batch = "boss_combos")
    public static void comboIsValidated(GameTestHelper h) {
        CelestialBoss boss = h.spawn(Titans.FROST_TITAN.get(), new BlockPos(8, 1, 11));
        BossCombo.of("test_ok", "slam", "ice_spikes").validate(boss);
        BossCombo.of("test_late", "slam", "blizzard").phase(1).validate(boss);
        assertThrows(h, IllegalStateException.class, () -> BossCombo.of("test_missing", "slam", "no_such_attack").validate(boss), "missing attack id");
        assertThrows(h, IllegalStateException.class, () -> BossCombo.of("test_single", "slam").validate(boss), "a single link");
        assertThrows(h, IllegalStateException.class, () -> BossCombo.of("test_early", "slam", "blizzard").validate(boss),
                "combo phase lower than a link's (blizzard is phase 1)");
        assertThrows(h, IllegalArgumentException.class, () -> boss.forceCombo("no_such_combo", null), "forceCombo of an unknown combo");
        assertThrows(h, IllegalArgumentException.class, () -> boss.forceCombo(BossCombo.of("test_missing", "slam", "no_such_attack"), null),
                "forceCombo with an unknown link");

        // A weight below 1 would break the AI's weighted draw.
        assertThrows(h, IllegalStateException.class, () -> BossCombo.of("test_weight", "slam", "ice_spikes").weight(0).validate(boss), "weight 0");
        // A phase window no phase can satisfy: a link ends before the combo starts, or the boss has no such phase.
        BossAttack early = BossAttack.of("test_early_only").phases(0, 0).active(2).noAnimation();
        BossAttack any = BossAttack.of("test_any").active(2).noAnimation();
        BossCombo.ofAttacks("test_window_ok", early, any).validate(boss);
        assertThrows(h, IllegalStateException.class, () -> BossCombo.ofAttacks("test_window", early, any).phase(1).validate(boss),
                "a link that ends in phase 0, in a combo from phase 1");
        assertThrows(h, IllegalStateException.class, () -> BossCombo.of("test_phase3", "slam", "ice_spikes").phase(3).validate(boss),
                "phase 3 on a boss with phases 0 to 2");
        // The same attack twice in a row: GeckoLib would not restart its animation.
        assertThrows(h, IllegalStateException.class, () -> BossCombo.of("test_twice", "slam", "slam").validate(boss), "a link twice in a row");
        BossCombo.of("test_again", "slam", "ice_spikes", "slam").validate(boss);
        // An ultimate exhausts the boss, so nothing can follow it. (In stage 3 the slam is slam_triple: slam stops at phase 1.)
        assertThrows(h, IllegalStateException.class, () -> BossCombo.of("test_ult_first", "absolute_zero", "slam_triple").phase(2).validate(boss),
                "an ultimate before another link");
        BossCombo.of("test_ult_last", "slam_triple", "absolute_zero").phase(2).validate(boss);
        assertThrows(h, IllegalStateException.class, () -> BossCombo.of("test_slam_late", "slam", "absolute_zero").phase(2).validate(boss),
                "a link that ends in phase 1 (slam), in a combo from phase 2");
        // Combo ids are unique on a boss (cooldowns and forceCombo go by id).
        boss.addCombo(BossCombo.of("test_dup", "slam", "ice_spikes"));
        assertThrows(h, IllegalStateException.class, () -> boss.addCombo(BossCombo.of("test_dup", "ice_spikes", "slam")), "a second combo test_dup");
        assertThrows(h, IllegalStateException.class, () -> BossCombo.of("test_dup", "ice_spikes", "slam").validate(boss), "validate a duplicate id");
        boss.discard();
        h.succeed();
    }

    /** Attacks that only record when they start, for the combo tests; each runs for {@code ticks}. */
    private static BossAttack recorder(String id, int ticks, List<String> started) {
        return BossAttack.of(id).active(ticks).noAnimation().onStart((b, t, i) -> started.add(id));
    }

    /**
     * The test hook runs a combo of real Frost Titan attacks: each link starts as the previous one ends, with no tick
     * without an attack in between (no global cooldown), and the combo is reported while it runs. The synced
     * isAttacking() stays true from the first link to the end of the last, so clients never see the boss idle between
     * links.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 160, batch = "boss_combos")
    public static void comboRunsFullChain(GameTestHelper h) {
        ServerPlayer[] p = new ServerPlayer[1];
        CelestialBoss boss = bossWithTarget(h, p);
        BossCombo combo = BossCombo.of("test_chain", "slam", "ice_spikes");
        List<String> order = new ArrayList<>();
        List<String> problems = new ArrayList<>();
        boolean[] recording = {false};
        BossAttack[] last = {null};
        h.runAfterDelay(2, () -> {
            boss.setTarget(p[0]);
            boss.forceCombo(combo, p[0]);
            recording[0] = true;
        });
        h.onEachTick(() -> {
            if (!recording[0]) return;
            BossAttack now = boss.currentAttack();
            if (now != null && now != last[0]) order.add(now.id);
            if (now == null && order.size() < 2) problems.add("no attack at tick " + h.getTick() + " after " + order);
            if (now != null && boss.currentCombo() != combo) problems.add("currentCombo at tick " + h.getTick() + " was " + boss.currentCombo());
            if (now != null && !boss.isAttacking()) problems.add("isAttacking() false at tick " + h.getTick() + " during " + now.id);
            if (now == null) recording[0] = false;
            last[0] = now;
        });
        h.runAfterDelay(2 + boss.attack("slam").duration() + boss.attack("ice_spikes").duration() + 4, () -> {
            CoreTests.eq(h, List.of("slam", "ice_spikes"), order, "attacks in the order they started");
            CoreTests.eq(h, List.of(), problems, "problems while the combo ran");
            h.assertTrue(boss.currentCombo() == null, "no combo after its last link");
            h.assertTrue(boss.currentAttack() == null, "no attack right after the combo (the global cooldown is back)");
            CoreTests.cleanUp(h, boss, p[0]);
            h.succeed();
        });
    }

    /**
     * Chain timing, tick by tick: a link starts on the tick its predecessor ended and runs its first tick on the next
     * one. A chained link keeps its WINDUP unless it has chainSkipsWindup; then it starts at its impact tick and hits on
     * its first tick, too late for a telegraph. As first link, such an attack still plays its windup.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 140, batch = "boss_combos")
    public static void comboChainTiming(GameTestHelper h) {
        ServerPlayer[] p = new ServerPlayer[1];
        CelestialBoss boss = bossWithTarget(h, p);
        BossClock clock = BossClock.of(h, boss);
        Vec3 at = h.absoluteVec(new Vec3(4.5, 1, 4.5));
        List<String> log = new ArrayList<>();
        List<String> telegraphs = new ArrayList<>();
        BossAttack skip = BossAttack.of("test_skip").windup(6).active(3).recovery(2).chainSkipsWindup().noAnimation()
                .onStart((b, t, i) -> {
                    log.add("skip start " + i + " @" + b.level().getGameTime());
                    try {
                        WarningZone z = b.telegraph(Telegraph.circle(at, 2));
                        telegraphs.add("zone " + z.life());
                    } catch (IllegalStateException e) {
                        telegraphs.add("refused");
                    }
                })
                .onTick((b, t, i) -> log.add("skip tick " + i + " @" + b.level().getGameTime()))
                .onImpact((b, t, i) -> log.add("skip impact " + i + " @" + b.level().getGameTime()));
        BossAttack keep = BossAttack.of("test_keep").windup(2).active(2).recovery(1).noAnimation()
                .onStart((b, t, i) -> log.add("keep start " + i + " @" + b.level().getGameTime()))
                .onTick((b, t, i) -> log.add("keep tick " + i + " @" + b.level().getGameTime()))
                .onImpact((b, t, i) -> log.add("keep impact " + i + " @" + b.level().getGameTime()));
        long[] t0 = {0};
        clock.at(2, () -> {
            boss.setTarget(p[0]);
            t0[0] = h.getLevel().getGameTime();
            boss.forceCombo(BossCombo.ofAttacks("test_timing", skip, keep, skip), p[0]);
        });
        clock.at(30, () -> {
            long s = t0[0];
            List<String> want = new ArrayList<>();
            // First link: starts at s with its full windup; ticks 0..8 run on s+1..s+9, the impact on tick 6, then
            // RECOVERY (ticks 9, 10 on s+10, s+11) runs no attack logic. It ends on s+11.
            want.add("skip start 0 @" + s);
            for (int i = 0; i <= 8; i++) {
                if (i == 6) want.add("skip impact 6 @" + (s + 7));
                want.add("skip tick " + i + " @" + (s + 1 + i));
            }
            // Second link: starts on s+11, the tick the first ended (no global cooldown), keeps its windup.
            long k = s + 11;
            want.add("keep start 0 @" + k);
            for (int i = 0; i <= 3; i++) {
                if (i == 2) want.add("keep impact 2 @" + (k + 3));
                want.add("keep tick " + i + " @" + (k + 1 + i));
            }
            // Third link: starts on k+5 at its impact tick, so it hits on its very next tick.
            long c = k + 5;
            want.add("skip start 6 @" + c);
            want.add("skip impact 6 @" + (c + 1));
            for (int i = 6; i <= 8; i++) want.add("skip tick " + i + " @" + (c + 1 + i - 6));
            CoreTests.eq(h, want, log, "attack callbacks");
            CoreTests.eq(h, List.of("zone 7", "refused"), telegraphs, "telegraph with a full windup, then with the windup skipped");
            h.assertTrue(boss.currentCombo() == null, "the combo is over");
            CoreTests.cleanUp(h, boss, p[0]);
            h.succeed();
        });
    }

    /**
     * A link that ends early ends its combo: no further link starts. The links already done keep their delayed hits,
     * the cut one loses its own. Shown for an attack forced over the combo and for a stage change.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 120, batch = "boss_combos")
    public static void comboAbortsWhenALinkEndsEarly(GameTestHelper h) {
        ServerPlayer[] p = new ServerPlayer[1];
        CelestialBoss boss = bossWithTarget(h, p);
        List<String> started = new ArrayList<>();
        int[] hits = {0, 0, 0};
        BossAttack quick = BossAttack.of("test_quick").windup(1).active(1).noAnimation()
                .onStart((b, t, i) -> {
                    started.add("test_quick");
                    b.later(25, () -> hits[0]++); // lands after the combo was cut: this link completed
                });
        BossAttack slow = BossAttack.of("test_slow").windup(20).active(1).noAnimation()
                .onStart((b, t, i) -> {
                    started.add("test_slow");
                    b.later(15, () -> hits[1]++); // dropped: this link is cut first
                });
        BossAttack after = recorder("test_after", 5, started);
        BossAttack other = recorder("test_other", 3, started);
        // Forced attack over the second link.
        h.runAfterDelay(2, () -> {
            boss.setTarget(p[0]);
            boss.forceCombo(BossCombo.ofAttacks("test_cut", quick, slow, after), p[0]);
        });
        BossCombo[] cut = {null};
        h.runAfterDelay(9, () -> {
            h.assertTrue(boss.currentAttack() == slow, "the second link runs");
            cut[0] = boss.currentCombo();
            CoreTests.eq(h, 0, boss.cooldownLeft(cut[0]), "no combo cooldown while the combo runs");
            boss.forceAttack(other, p[0]);
            h.assertTrue(boss.currentCombo() == null, "the forced attack ended the combo");
            CoreTests.eq(h, cut[0].cooldownTicks(), boss.cooldownLeft(cut[0]), "a combo cut short starts its cooldown when it ends");
        });
        h.runAfterDelay(30, () -> {
            CoreTests.eq(h, List.of("test_quick", "test_slow", "test_other"), started, "attacks started");
            CoreTests.eq(h, 1, hits[0], "delayed hit of the completed link");
            CoreTests.eq(h, 0, hits[1], "delayed hit of the cut link");
            started.clear();
            BossAttack windup = BossAttack.of("test_windup").windup(20).active(1).noAnimation()
                    .onStart((b, t, i) -> {
                        started.add("test_windup");
                        b.later(10, () -> hits[2]++);
                    });
            boss.setTarget(p[0]);
            boss.forceCombo(BossCombo.ofAttacks("test_staged", windup, after), p[0]);
        });
        // Stage change during the first link.
        h.runAfterDelay(33, () -> boss.setHealth(boss.getMaxHealth() * 0.6f));
        h.runAfterDelay(35, () -> {
            CoreTests.eq(h, 1, boss.phase(), "stage changed");
            h.assertTrue(boss.currentAttack() == null && boss.currentCombo() == null, "the stage change ended the combo");
        });
        h.runAfterDelay(70, () -> {
            CoreTests.eq(h, List.of("test_windup"), started, "attacks started after the stage change");
            CoreTests.eq(h, 0, hits[2], "delayed hit of the link cut by the stage change");
            CoreTests.cleanUp(h, boss, p[0]);
            h.succeed();
        });
    }

    /**
     * A combo is picked like an attack: by its phase, range and cooldown, and only when its first link could start
     * on its own right then (in range, off cooldown); later links may be out of range. Its cooldown starts when it
     * ends, and each link's when that link ends. Every link must be allowed in the current phase.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 220, batch = "boss_combos")
    public static void comboStartsLikeAnAttack(GameTestHelper h) {
        ServerPlayer[] p = new ServerPlayer[1];
        CelestialBoss boss = bossWithTarget(h, p);
        BossClock clock = BossClock.of(h, boss);
        // ice_spikes reaches 3 to 18 blocks, slam 0 to 5.5; the target stands about 7 blocks away.
        BossCombo spikesFirst = BossCombo.of("test_spikes_first", "ice_spikes", "slam");
        int spikes = boss.attack("ice_spikes").duration(), slam = boss.attack("slam").duration();
        int end = 2 + spikes + slam; // forced on tick 2: the first link ends on tick 2 + spikes, the second on end
        BossAttack free = BossAttack.of("test_free").active(2).noAnimation();
        BossAttack early = BossAttack.of("test_early_only").phases(0, 0).active(2).noAnimation();
        clock.at(1, () -> {
            boss.setTarget(p[0]);
            double d = boss.distanceTo(p[0]);
            h.assertTrue(d > 5.5 && d < 18, "the target stands where only ice_spikes reaches, was " + d);
            h.assertTrue(boss.canStart(spikesFirst, p[0]), "first link in range, the second needn't be");
            h.assertFalse(boss.canStart(BossCombo.of("test_slam_first", "slam", "ice_spikes"), p[0]), "first link out of range");
            h.assertFalse(boss.canStart(BossCombo.of("test_late", "ice_spikes", "slam").phase(1), p[0]), "combo phase not reached");
            h.assertFalse(boss.canStart(BossCombo.of("test_near", "ice_spikes", "slam").range(0, d - 1), p[0]), "beyond the combo's range");
            h.assertFalse(boss.canStart(BossCombo.of("test_far", "ice_spikes", "slam").range(d + 1, 64), p[0]), "inside the combo's minimum range");
            h.assertTrue(boss.canStart(BossCombo.ofAttacks("test_phase0", free, early), p[0]), "every link allowed in phase 0");
        });
        clock.at(2, () -> {
            boss.setTarget(p[0]);
            boss.forceCombo(spikesFirst, p[0]);
        });
        clock.at(4, () -> {
            CoreTests.eq(h, 0, boss.cooldownLeft(spikesFirst), "the combo's cooldown waits for its end");
            CoreTests.eq(h, 0, boss.cooldownLeft(boss.attack("ice_spikes")), "a link's cooldown starts when the link ends");
        });
        clock.at(2 + spikes + 5, () -> {
            h.assertTrue(boss.currentAttack() == boss.attack("slam"), "the second link runs");
            h.assertTrue(boss.cooldownLeft(boss.attack("ice_spikes")) > 0, "the first link set its own cooldown");
            h.assertFalse(boss.canStart(BossCombo.of("test_spikes_again", "ice_spikes", "frost_breath"), p[0]), "first link on cooldown");
        });
        clock.at(end + 4, () -> {
            h.assertTrue(boss.currentCombo() == null, "the combo is over");
            h.assertTrue(boss.cooldownLeft(boss.attack("slam")) > 0, "the second link set its own cooldown");
            int left = boss.cooldownLeft(spikesFirst);
            // It ended on tick `end` (the two links' durations from tick 2), give or take the tick order.
            h.assertTrue(left > spikesFirst.cooldownTicks() - 6 && left <= spikesFirst.cooldownTicks() - 3,
                    "the combo's cooldown started when it ended, " + left + " of " + spikesFirst.cooldownTicks() + " left");
            h.assertFalse(boss.canStart(spikesFirst, p[0]), "a combo on cooldown");
            boss.setHealth(boss.getMaxHealth() * 0.6f);
        });
        clock.at(end + 6, () -> {
            CoreTests.eq(h, 1, boss.phase(), "stage changed");
            h.assertFalse(boss.canStart(BossCombo.ofAttacks("test_phase1", free, early), p[0]), "a link no longer allowed in phase 1");
            h.assertTrue(boss.canStart(BossCombo.ofAttacks("test_phase1_ok", free, free), p[0]), "links allowed in phase 1");
            CoreTests.cleanUp(h, boss, p[0]);
            h.succeed();
        });
    }

    /** An attack and its variant share one cooldown, whichever of them ran, so the boss never fires them back to back. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 60, batch = "boss_combos")
    public static void variantSharesItsBaseCooldown(GameTestHelper h) {
        ServerPlayer[] p = new ServerPlayer[1];
        CelestialBoss boss = bossWithTarget(h, p);
        BossAttack base = BossAttack.of("test_base").active(3).cooldown(100).noAnimation();
        BossAttack variant = BossAttack.of("test_base_strong").variantOf("test_base").active(3).cooldown(100).noAnimation();
        BossAttack base2 = BossAttack.of("test_base2").active(3).cooldown(100).noAnimation();
        BossAttack variant2 = BossAttack.of("test_base2_strong").variantOf("test_base2").active(3).cooldown(100).noAnimation();
        BossAttack unrelated = BossAttack.of("test_unrelated").active(3).noAnimation();
        h.runAfterDelay(2, () -> {
            h.assertTrue(boss.canStart(base, p[0]) && boss.canStart(variant2, p[0]), "all free before any ran");
            boss.setTarget(p[0]);
            boss.forceAttack(variant, p[0]); // the variant ran: its base waits
        });
        h.runAfterDelay(10, () -> {
            boss.setTarget(p[0]);
            boss.forceAttack(base2, p[0]); // the base ran: its variant waits
        });
        h.runAfterDelay(18, () -> {
            h.assertTrue(boss.currentAttack() == null, "both attacks ended");
            h.assertTrue(boss.cooldownLeft(variant) > 0, "the variant is on cooldown");
            CoreTests.eq(h, boss.cooldownLeft(variant), boss.cooldownLeft(base), "the base's cooldown after its variant");
            h.assertFalse(boss.canStart(base, p[0]), "the base waits for its variant's cooldown");
            h.assertTrue(boss.cooldownLeft(base2) > 0, "the second base is on cooldown");
            CoreTests.eq(h, boss.cooldownLeft(base2), boss.cooldownLeft(variant2), "the variant's cooldown after its base");
            h.assertFalse(boss.canStart(variant2, p[0]), "the variant waits for its base's cooldown");
            CoreTests.eq(h, 0, boss.cooldownLeft(unrelated), "an unrelated attack's cooldown");
            h.assertTrue(boss.canStart(unrelated, p[0]), "an unrelated attack is free");
            CoreTests.cleanUp(h, boss, p[0]);
            h.succeed();
        });
    }

    /**
     * The AI's own weighted draw picks a combo. Every attack of the moveset is on cooldown and the combo's links are
     * no attacks of the boss (so its first link cannot be drawn on its own): the combo is the only option, and the
     * boss starts it by itself once its global cooldown is over. The combo's cooldown starts when it ends.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 120, batch = "boss_combos")
    public static void aiDrawPicksACombo(GameTestHelper h) {
        ServerPlayer[] p = new ServerPlayer[1];
        CelestialBoss boss = bossWithTarget(h, p);
        List<String> started = new ArrayList<>();
        BossCombo combo = BossCombo.ofAttacks("test_drawn", recorder("test_drawn_a", 3, started), recorder("test_drawn_b", 3, started));
        int[] cooldownWhileRunning = {-1};
        h.runAfterDelay(1, () -> {
            for (BossAttack a : boss.moveset()) boss.setCooldown(a, 10_000);
            boss.addCombo(combo);
        });
        h.onEachTick(() -> {
            if (boss.currentCombo() == combo && cooldownWhileRunning[0] < 0) cooldownWhileRunning[0] = boss.cooldownLeft(combo);
        });
        h.runAfterDelay(90, () -> {
            h.assertTrue(cooldownWhileRunning[0] >= 0, "the AI started the combo by itself");
            CoreTests.eq(h, List.of("test_drawn_a", "test_drawn_b"), started, "attacks started");
            CoreTests.eq(h, 0, cooldownWhileRunning[0], "no combo cooldown while it runs");
            h.assertTrue(boss.currentCombo() == null, "the combo is over");
            h.assertTrue(boss.cooldownLeft(combo) > 0, "the combo's cooldown runs after its end");
            CoreTests.cleanUp(h, boss, p[0]);
            h.succeed();
        });
    }

    /**
     * abortAttack ends the running attack early on any tick, even its last: called from the attack's own last tick, its
     * zone whose hit is still to come and its delayed hit go, onEnd runs once, its cooldown starts and the boss is free.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 80, batch = "warning_zones")
    public static void abortOnTheLastTick(GameTestHelper h) {
        ServerPlayer[] p = new ServerPlayer[1];
        CelestialBoss boss = bossWithTarget(h, p);
        Vec3 at = h.absoluteVec(new Vec3(4.5, 1, 4.5));
        int[] hits = {0}, ends = {0};
        WarningZone[] zone = {null};
        BossAttack quick = BossAttack.of("test_abort").windup(2).active(3).recovery(0).cooldown(77).noAnimation()
                .onImpact((b, t, i) -> {
                    zone[0] = b.telegraph(Telegraph.circle(at, 2), CelestialBoss.accentColor("frost_titan"), 12);
                    b.later(12, () -> hits[0]++);
                })
                .onTick((b, t, i) -> {
                    if (i == 4) b.abortAttack(); // its last tick
                })
                .onEnd((b, t, i) -> ends[0]++);
        h.runAfterDelay(2, () -> {
            boss.setTarget(p[0]);
            boss.forceAttack(quick, p[0]);
        });
        h.runAfterDelay(12, () -> {
            h.assertTrue(boss.currentAttack() == null && !boss.isAttacking(), "the attack is over");
            h.assertTrue(zone[0] != null && zone[0].isRemoved(), "its zone whose hit was still to come is gone");
            CoreTests.eq(h, 1, ends[0], "onEnd runs once");
            h.assertTrue(boss.cooldownLeft(quick) > 70, "its cooldown started, " + boss.cooldownLeft(quick) + " left");
        });
        h.runAfterDelay(30, () -> {
            CoreTests.eq(h, 0, hits[0], "its delayed hit was dropped");
            CoreTests.cleanUp(h, boss, p[0]);
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ exhaustion (stagger)

    /** A target and a Frost Titan without armor, so the health it loses is the damage after its own rules. */
    private static CelestialBoss staggerBoss(GameTestHelper h, ServerPlayer[] target) {
        CelestialBoss boss = bossWithTarget(h, target);
        boss.getAttribute(Attributes.ARMOR).setBaseValue(0);
        boss.getAttribute(Attributes.ARMOR_TOUGHNESS).setBaseValue(0);
        return boss;
    }

    /** The player hits the boss for a share of its true max health; returns the share of its max health it lost. */
    private static float hitShare(CelestialBoss boss, ServerPlayer p, float share) {
        return hitShare(boss, boss.damageSources().playerAttack(p), share);
    }

    /** {@link #hitShare(CelestialBoss, ServerPlayer, float)} with any damage source. */
    private static float hitShare(CelestialBoss boss, DamageSource src, float share) {
        boss.invulnerableTime = 0;
        float before = boss.getHealth();
        boss.hurt(src, (float) (share * boss.effectiveMaxHealth()));
        return (before - boss.getHealth()) / boss.getMaxHealth();
    }

    private static void near(GameTestHelper h, double expected, double actual, String what) {
        if (Math.abs(expected - actual) > 1e-4) h.fail(what + ": expected " + expected + " but was " + actual);
    }

    /**
     * Poise: just over the poise share of max health lost within 3 s staggers the boss; 5%, or damage older than 3 s, does
     * not. The stagger aborts the running attack (its zone and delayed hit go with it) and lasts 50 ticks, in which the
     * boss starts nothing, stands still, does not walk or turn toward a player beside it and takes 25% more damage
     * (compared by health lost). More damage neither extends it nor starts another; its bonus ends with it.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "boss_stagger")
    public static void staggerOnPoise(GameTestHelper h) {
        ServerPlayer[] p = new ServerPlayer[1];
        CelestialBoss boss = staggerBoss(h, p);
        Vec3 at = h.absoluteVec(new Vec3(4.5, 1, 4.5));
        int[] hits = {0};
        WarningZone[] zone = {null};
        BossAttack slow = BossAttack.of("test_slow").windup(30).active(1).noAnimation()
                .onStart((b, t, i) -> {
                    zone[0] = b.telegraph(Telegraph.circle(at, 2));
                    b.later(20, () -> hits[0]++);
                });
        float[] normal = {0}, yaw = {0};
        Vec3[] pos = {null};
        List<Long> staggered = new ArrayList<>();
        List<String> problems = new ArrayList<>();
        h.onEachTick(() -> {
            if (!boss.isStaggered()) return;
            staggered.add(h.getTick());
            if (boss.currentAttack() != null) problems.add("attack " + boss.currentAttack().id + " at tick " + h.getTick());
            if (boss.isAttacking()) problems.add("isAttacking() at tick " + h.getTick());
            if (!boss.getNavigation().isDone()) problems.add("walking at tick " + h.getTick());
            // Goals stop on the goal selector's next full tick (every other tick), so from the third staggered tick on
            // nothing may walk the boss or turn its head. (Bosses cannot path on the test floor, so this checks the
            // mechanism rather than the position alone.)
            if (staggered.size() > 2) {
                for (var g : boss.goalSelector.getAvailableGoals()) {
                    if (g.isRunning() && (g.getFlags().contains(Goal.Flag.MOVE) || g.getFlags().contains(Goal.Flag.LOOK))) {
                        problems.add(g.getGoal().getClass().getSimpleName() + " running at tick " + h.getTick());
                    }
                }
            }
        });
        h.runAfterDelay(2, () -> {
            near(h, 0.025, hitShare(boss, p[0], 0.025f), "a 2.5% hit");
            hitShare(boss, p[0], 0.025f);
        });
        h.runAfterDelay(4, () -> h.assertFalse(boss.isStaggered(), "5% within 3 s does not stagger"));
        h.runAfterDelay(65, () -> normal[0] = hitShare(boss, p[0], 0.02f));
        h.runAfterDelay(70, () -> hitShare(boss, p[0], 0.025f));
        h.runAfterDelay(72, () -> h.assertFalse(boss.isStaggered(), "4.5% within 3 s does not stagger (the first 5% are older)"));
        h.runAfterDelay(76, () -> {
            boss.setTarget(p[0]);
            boss.forceAttack(slow, p[0]);
        });
        h.runAfterDelay(80, () -> hitShare(boss, p[0], CelestialBoss.POISE_SHARE - 0.04f)); // just over the poise share within 15 ticks
        h.runAfterDelay(81, () -> {
            h.assertTrue(boss.isStaggered(), "just over the poise share within 3 s staggers");
            h.assertTrue(boss.currentAttack() == null, "the stagger aborted the running attack");
            h.assertTrue(zone[0] != null && zone[0].isRemoved(), "the aborted attack's zone is gone");
            near(h, normal[0] * CelestialBoss.STAGGER_DAMAGE, hitShare(boss, p[0], 0.02f), "the same hit while staggered");
            // Beside the boss on its own level (the mock player does not fall): a free boss would walk and turn to it.
            p[0].moveTo(boss.position().add(-6.5, 0, 0));
        });
        h.runAfterDelay(84, () -> {
            pos[0] = boss.position();
            yaw[0] = boss.yBodyRot;
        });
        h.runAfterDelay(100, () -> {
            hitShare(boss, p[0], 0.03f);
            hitShare(boss, p[0], 0.03f);
        });
        h.runAfterDelay(128, () -> {
            h.assertTrue(boss.isStaggered(), "still staggered");
            h.assertTrue(boss.position().distanceTo(pos[0]) < 0.05, "the boss stood still, moved " + boss.position().distanceTo(pos[0]));
            float turned = Math.abs(Mth.wrapDegrees(boss.yBodyRot - yaw[0]));
            h.assertTrue(turned < 2, "the boss did not turn to the player beside it, turned " + turned);
        });
        h.runAfterDelay(140, () -> {
            h.assertFalse(boss.isStaggered(), "the stagger is over");
            CoreTests.eq(h, CelestialBoss.STAGGER_TICKS, staggered.size(), "ticks staggered (more damage did not extend it)");
            CoreTests.eq(h, List.of(), problems, "problems while staggered");
        });
        h.runAfterDelay(170, () -> near(h, normal[0], hitShare(boss, p[0], 0.02f), "the same hit after the stagger"));
        h.runAfterDelay(172, () -> {
            h.assertFalse(boss.isStaggered(), "no second stagger");
            CoreTests.eq(h, 0, hits[0], "the aborted attack's delayed hit was dropped");
            CoreTests.cleanUp(h, boss, p[0]);
            h.succeed();
        });
    }

    /**
     * No stun-lock: a second burst of just over the poise share within 20 s of a stagger does not stagger the boss again;
     * one after 20 s does.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 560, batch = "boss_stagger")
    public static void staggerLockout(GameTestHelper h) {
        ServerPlayer[] p = new ServerPlayer[1];
        CelestialBoss boss = staggerBoss(h, p);
        BossClock clock = BossClock.of(h, boss);
        // GameTestInfo keys scheduled tasks by the Runnable: every call below needs its own lambda.
        Runnable burst = () -> {
            boss.setHealth(boss.getMaxHealth()); // whole again: four bursts would cross its first stage threshold (66 %)
            hitShare(boss, p[0], 0.025f);
            hitShare(boss, p[0], 0.025f);
            hitShare(boss, p[0], CelestialBoss.POISE_SHARE - 0.045f);
        };
        clock.at(2, () -> burst.run());
        clock.at(3, () -> h.assertTrue(boss.isStaggered(), "the first burst staggers"));
        clock.at(70, () -> {
            h.assertFalse(boss.isStaggered(), "the first stagger is over");
            burst.run();
        });
        clock.at(72, () -> h.assertFalse(boss.isStaggered(), "a second burst within 20 s does not stagger"));
        clock.at(380, () -> burst.run());
        clock.at(382, () -> h.assertFalse(boss.isStaggered(), "nor one 19 s after the stagger"));
        clock.at(450, () -> burst.run());
        clock.at(452, () -> {
            h.assertTrue(boss.isStaggered(), "a burst 22 s after the stagger staggers again");
            CoreTests.cleanUp(h, boss, p[0]);
            h.succeed();
        });
    }

    /**
     * Every ultimate that completes exhausts the boss: it staggers as the ultimate ends, also within 20 s of an earlier
     * stagger, and a combo never chains past it. An ultimate cut short does not stagger it.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 320, batch = "boss_stagger")
    public static void staggerAfterUltimate(GameTestHelper h) {
        ServerPlayer[] p = new ServerPlayer[1];
        CelestialBoss boss = staggerBoss(h, p);
        BossClock clock = BossClock.of(h, boss);
        BossAttack ultimate = boss.attack("absolute_zero");
        h.assertTrue(ultimate != null && ultimate.isUltimate(), "the Frost Titan has its ultimate");
        clock.at(2, () -> {
            boss.setTarget(p[0]);
            boss.forceAttack(ultimate, p[0]);
        });
        clock.at(50, () -> h.assertTrue(boss.currentAttack() == ultimate && !boss.isStaggered(), "the ultimate runs"));
        clock.at(2 + ultimate.duration() + 2, () -> {
            h.assertTrue(boss.currentAttack() == null, "the ultimate ended");
            h.assertTrue(boss.isStaggered(), "the boss is exhausted after its ultimate");
        });
        List<String> started = new ArrayList<>();
        BossAttack shortUlt = BossAttack.of("test_ult").ultimate().windup(10).active(3).noAnimation()
                .onStart((b, t, i) -> started.add("test_ult"));
        BossAttack after = recorder("test_after_ult", 3, started);
        // Cut short in its windup: no stagger.
        clock.at(170, () -> {
            h.assertFalse(boss.isStaggered(), "the first stagger is over");
            boss.forceAttack(shortUlt, p[0]);
        });
        clock.at(175, boss::abortAttack);
        clock.at(177, () -> h.assertFalse(boss.isStaggered(), "an ultimate cut short does not exhaust the boss"));
        // As a combo's first link (forceCombo takes combos that validate refuses): no link follows the ultimate.
        BossCombo chain = BossCombo.ofAttacks("test_ult_chain", shortUlt, after);
        clock.at(180, () -> boss.forceCombo(chain, p[0]));
        clock.at(180 + shortUlt.duration() + 3, () -> {
            h.assertTrue(boss.isStaggered(), "staggered after the ultimate link, within 20 s of the last stagger");
            h.assertTrue(boss.currentCombo() == null && boss.currentAttack() == null, "the combo ended with the ultimate");
            h.assertTrue(boss.cooldownLeft(chain) > 0, "the combo's cooldown started");
            CoreTests.eq(h, List.of("test_ult", "test_ult"), started, "attacks started (no link after the ultimate)");
            CoreTests.cleanUp(h, boss, p[0]);
            h.succeed();
        });
    }

    /**
     * A stage change takes over from a stagger: the TRANSITION ends it at once, and poise starts afresh (K5).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 120, batch = "boss_stagger")
    public static void stageChangeEndsStagger(GameTestHelper h) {
        ServerPlayer[] p = new ServerPlayer[1];
        CelestialBoss boss = staggerBoss(h, p);
        BossClock clock = BossClock.of(h, boss);
        clock.at(2, () -> {
            hitShare(boss, p[0], 0.025f);
            hitShare(boss, p[0], 0.025f);
            hitShare(boss, p[0], CelestialBoss.POISE_SHARE - 0.045f);
        });
        clock.at(3, () -> {
            h.assertTrue(boss.isStaggered(), "just over the poise share within 3 s staggers");
            h.assertTrue(boss.poise() > CelestialBoss.POISE_SHARE, "the poise is broken");
            boss.setHealth(boss.getMaxHealth() * 0.6f);
        });
        clock.at(5, () -> {
            CoreTests.eq(h, 1, boss.phase(), "stage changed");
            h.assertTrue(boss.inTransition(), "the stage change plays its transition");
            h.assertFalse(boss.isStaggered(), "the stage change ended the stagger");
            near(h, 0, boss.poise(), "poise after the stage change");
            CoreTests.cleanUp(h, boss, p[0]);
            h.succeed();
        });
    }

    /**
     * Only damage with an attacker entity counts toward poise: lava, fire and unowned magic hurt the boss but never
     * stagger it (no lava traps), while damage from a player, owned by one, or from any other attacker (a golem, a pet,
     * another mob) does.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 40, batch = "boss_stagger")
    public static void poiseOnlyFromAttackers(GameTestHelper h) {
        ServerPlayer[] p = new ServerPlayer[1];
        CelestialBoss boss = staggerBoss(h, p);
        h.runAfterDelay(2, () -> {
            var ds = boss.damageSources();
            float lost = hitShare(boss, ds.lava(), 0.035f) + hitShare(boss, ds.inFire(), 0.035f) + hitShare(boss, ds.magic(), 0.035f);
            h.assertTrue(lost > CelestialBoss.POISE_SHARE, "environmental damage hurts the boss past its poise share, it lost " + lost);
            near(h, 0, boss.poise(), "poise from damage without an attacker");
        });
        h.runAfterDelay(4, () -> {
            h.assertFalse(boss.isStaggered(), "lava, fire and unowned magic never stagger");
            hitShare(boss, boss.damageSources().indirectMagic(p[0], p[0]), 0.03f); // a potion the player threw
            // Any attacker counts, not only players (the codex says so): an iron golem's blow.
            net.minecraft.world.entity.animal.IronGolem golem = EntityType.IRON_GOLEM.create(h.getLevel());
            hitShare(boss, boss.damageSources().mobAttack(golem), 0.025f);
            hitShare(boss, p[0], CelestialBoss.POISE_SHARE - 0.05f);
        });
        h.runAfterDelay(6, () -> {
            h.assertTrue(boss.isStaggered(), "just over the poise share with an attacker within 3 s staggers");
            CoreTests.cleanUp(h, boss, p[0]);
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ attack callbacks (review fixes)

    /**
     * abortAttack from the attack's own onStart ends it right there (onEnd once, its cooldown), and from one of its
     * delayed parts (later) on that tick, which drops its other delayed hits (K5).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 60, batch = "warning_zones")
    public static void abortFromOnStartAndLater(GameTestHelper h) {
        ServerPlayer[] p = new ServerPlayer[1];
        CelestialBoss boss = bossWithTarget(h, p);
        int[] ends = {0, 0}, hits = {0};
        BossAttack fromStart = BossAttack.of("test_abort_start").windup(5).active(5).cooldown(66).noAnimation()
                .onStart((b, t, i) -> b.abortAttack())
                .onEnd((b, t, i) -> ends[0]++);
        BossAttack fromLater = BossAttack.of("test_abort_later").windup(20).active(5).cooldown(55).noAnimation()
                .onStart((b, t, i) -> {
                    b.later(5, b::abortAttack);
                    b.later(10, () -> hits[0]++);
                })
                .onEnd((b, t, i) -> ends[1]++);
        h.runAfterDelay(2, () -> {
            boss.setTarget(p[0]);
            boss.forceAttack(fromStart, p[0]);
            h.assertTrue(boss.currentAttack() == null && !boss.isAttacking(), "aborted from its own onStart");
            CoreTests.eq(h, 1, ends[0], "onEnd ran once");
            CoreTests.eq(h, 66, boss.cooldownLeft(fromStart), "its cooldown started");
        });
        h.runAfterDelay(4, () -> {
            boss.setTarget(p[0]);
            boss.forceAttack(fromLater, p[0]);
        });
        h.runAfterDelay(6, () -> h.assertTrue(boss.currentAttack() == fromLater, "it runs until its delayed abort"));
        h.runAfterDelay(13, () -> {
            h.assertTrue(boss.currentAttack() == null && !boss.isAttacking(), "aborted from a delayed part");
            CoreTests.eq(h, 1, ends[1], "onEnd ran once");
            h.assertTrue(boss.cooldownLeft(fromLater) > 45, "its cooldown started, " + boss.cooldownLeft(fromLater) + " left");
        });
        h.runAfterDelay(22, () -> {
            CoreTests.eq(h, 0, hits[0], "its other delayed hit was dropped");
            CoreTests.cleanUp(h, boss, p[0]);
            h.succeed();
        });
    }

    /**
     * An ending attack's onEnd cannot start another attack or combo (K1): the start is refused, the end completes (no
     * attack left running, its cooldown set) and in development throws afterwards. The boss is not stuck: the next
     * forced attack runs.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 40, batch = "warning_zones")
    public static void onEndCannotStartAnAttack(GameTestHelper h) {
        ServerPlayer[] p = new ServerPlayer[1];
        CelestialBoss boss = bossWithTarget(h, p);
        List<String> started = new ArrayList<>();
        BossAttack other = recorder("test_other", 5, started);
        BossAttack second = recorder("test_second", 5, started);
        BossAttack startsAttack = BossAttack.of("test_end_attack").windup(10).active(2).cooldown(44).noAnimation()
                .onEnd((b, t, i) -> b.forceAttack(other, t));
        BossAttack startsCombo = BossAttack.of("test_end_combo").windup(10).active(2).cooldown(33).noAnimation()
                .onEnd((b, t, i) -> b.forceCombo(BossCombo.ofAttacks("test_from_end", other, second), t));
        h.runAfterDelay(2, () -> {
            boss.setTarget(p[0]);
            boss.forceAttack(startsAttack, p[0]);
            assertThrows(h, IllegalStateException.class, boss::abortAttack, "forceAttack from onEnd");
            h.assertTrue(boss.currentAttack() == null && !boss.isAttacking(), "the attack ended, nothing started from its end");
            CoreTests.eq(h, 44, boss.cooldownLeft(startsAttack), "its cooldown started");
            boss.forceAttack(startsCombo, p[0]);
            assertThrows(h, IllegalStateException.class, boss::abortAttack, "forceCombo from onEnd");
            h.assertTrue(boss.currentAttack() == null && boss.currentCombo() == null, "no combo started from its end");
            CoreTests.eq(h, 33, boss.cooldownLeft(startsCombo), "its cooldown started");
            CoreTests.eq(h, List.of(), started, "attacks started from an onEnd");
            boss.forceAttack(other, p[0]);
            h.assertTrue(boss.currentAttack() == other, "the next forced attack runs");
            CoreTests.cleanUp(h, boss, p[0]);
            h.succeed();
        });
    }

    /** An attack that restarts itself from its own onTick runs again from its tick 0 (K2): the run counts, not the attack. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 40, batch = "warning_zones")
    public static void restartFromOwnTickStartsAtZero(GameTestHelper h) {
        ServerPlayer[] p = new ServerPlayer[1];
        CelestialBoss boss = bossWithTarget(h, p);
        List<Integer> ticks = new ArrayList<>();
        boolean[] restarted = {false};
        BossAttack[] self = {null};
        self[0] = BossAttack.of("test_restart").active(6).noAnimation()
                .onTick((b, t, i) -> {
                    ticks.add(i);
                    if (i == 3 && !restarted[0]) {
                        restarted[0] = true;
                        b.forceAttack(self[0], t);
                    }
                });
        h.runAfterDelay(2, () -> {
            boss.setTarget(p[0]);
            boss.forceAttack(self[0], p[0]);
        });
        h.runAfterDelay(20, () -> {
            CoreTests.eq(h, List.of(0, 1, 2, 3, 0, 1, 2, 3, 4, 5), ticks, "attack ticks run");
            CoreTests.cleanUp(h, boss, p[0]);
            h.succeed();
        });
    }

    /**
     * {@code attackEndedEarly()} (what a boss's onEnd reads to stop the effects of hits still to come; here through
     * {@link AttackEndProbe}) is false outside an onEnd (in onStart, in onTick, between attacks) and on a normal end, a
     * combo's link chaining into the next one too; true on every early end: another attack forced over it, its target
     * lost, a stagger, a scene (a stage change).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "boss_ended_early")
    public static void attackEndedEarlyOnlyOnAnEarlyEnd(GameTestHelper h) {
        CelestialBoss boss = h.spawn(Titans.FROST_TITAN.get(), new BlockPos(8, 1, 11));
        boss.skipIntro();
        for (BossAttack a : boss.moveset()) boss.setCooldown(a, 100_000);
        boss.getAttribute(Attributes.ARMOR).setBaseValue(0);
        boss.getAttribute(Attributes.ARMOR_TOUGHNESS).setBaseValue(0);
        Pig[] target = {endTarget(h, boss)};
        List<String> ends = new ArrayList<>(), problems = new ArrayList<>();
        h.onEachTick(() -> {
            if (target[0].isAlive()) {
                target[0].setHealth(target[0].getMaxHealth());
                if (boss.isAlive()) boss.setTarget(target[0]);
            }
            if (AttackEndProbe.endedEarly(boss)) problems.add("true between attacks' callbacks at " + h.getTick());
        });
        java.util.function.BiFunction<String, Integer, BossAttack> probe = (id, windup) -> BossAttack.of(id).windup(windup).active(2)
                .noAnimation()
                .onStart((b, t, i) -> {
                    if (AttackEndProbe.endedEarly(b)) problems.add(id + ": true in onStart");
                })
                .onTick((b, t, i) -> {
                    if (AttackEndProbe.endedEarly(b)) problems.add(id + ": true in onTick " + i);
                })
                .onEnd((b, t, i) -> ends.add(id + " " + AttackEndProbe.endedEarly(b)));
        h.runAfterDelay(2, () -> boss.forceAttack(probe.apply("normal", 3), target[0]));
        h.runAfterDelay(10, () -> boss.forceCombo(BossCombo.ofAttacks("test_ended_early_combo", probe.apply("link_a", 3),
                probe.apply("link_b", 3)), target[0]));
        h.runAfterDelay(25, () -> boss.forceAttack(probe.apply("forced_over", 20), target[0]));
        h.runAfterDelay(28, () -> boss.forceAttack(probe.apply("after", 2), target[0]));
        h.runAfterDelay(36, () -> boss.forceAttack(probe.apply("target_lost", 20), target[0]));
        h.runAfterDelay(39, () -> target[0].discard());
        h.runAfterDelay(42, () -> target[0] = endTarget(h, boss));
        h.runAfterDelay(46, () -> boss.forceAttack(probe.apply("stagger", 20), target[0]));
        h.runAfterDelay(48, () -> {
            hitShare(boss, boss.damageSources().mobAttack(target[0]), 0.05f);
            hitShare(boss, boss.damageSources().mobAttack(target[0]), CelestialBoss.POISE_SHARE - 0.045f);
        });
        h.runAfterDelay(50, () -> h.assertTrue(boss.isStaggered(), "just over the poise share within 3 s staggered it"));
        h.runAfterDelay(52, () -> boss.forceAttack(probe.apply("scene", 30), target[0]));
        h.runAfterDelay(54, () -> boss.setHealth(boss.getMaxHealth() * 0.6f));
        h.runAfterDelay(60, () -> {
            CoreTests.eq(h, BossScene.TRANSITION, boss.scene(), "the stage change");
            CoreTests.eq(h, List.of("normal false", "link_a false", "link_b false", "forced_over true", "after false", "target_lost true",
                    "stagger true", "scene true"), ends, "attackEndedEarly() in each onEnd");
            CoreTests.eq(h, List.of(), problems, "attackEndedEarly() outside an onEnd");
            AiRuleTests.unpin(boss);
            target[0].discard();
            boss.discard();
            h.succeed();
        });
    }

    /**
     * {@code attackFx} (the effects of the running attack, kept on its run): while it runs they are listed; a finished
     * attack's run out on their own, an attack cut short (another forced over it, its target lost) stops them after its
     * onEnd, one started another way and counted with {@code attackFx(handle)} too; {@code stopAttackFx} in an onEnd stops
     * them on a normal end as well; one started while no attack runs is an ordinary effect, which a later cut attack
     * leaves alone. Nothing is listed between attacks.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "boss_ended_early")
    public static void attackFxStopsOnlyWithAnEarlyEnd(GameTestHelper h) {
        CelestialBoss boss = h.spawn(Titans.FROST_TITAN.get(), new BlockPos(8, 1, 11));
        boss.skipIntro();
        for (BossAttack a : boss.moveset()) boss.setCooldown(a, 100_000);
        Pig[] target = {endTarget(h, boss)};
        h.onEachTick(() -> {
            if (target[0].isAlive()) {
                target[0].setHealth(target[0].getMaxHealth());
                if (boss.isAlive()) boss.setTarget(target[0]);
            }
        });
        Map<String, com.celestialascent.core.Fx2.Handle> fx = new HashMap<>();
        List<String> problems = new ArrayList<>();
        Vec3 at = h.absoluteVec(new Vec3(8.5, 1.05, 8.5));
        java.util.function.BiFunction<String, Integer, BossAttack> attack = (id, windup) -> BossAttack.of(id).windup(windup).active(2)
                .noAnimation()
                .onStart((b, t, i) -> {
                    fx.put(id, b.attackFx(com.celestialascent.core.Fx2.pool(at, 2, 200)));
                    fx.put(id + " (handle)", b.attackFx(b.fxStartedAgo(com.celestialascent.core.Fx2.pool(at, 1.5, 200), 3)));
                    if (b.attackFx().size() != 2) problems.add(id + ": listed " + b.attackFx().size() + " while it runs");
                })
                .onEnd((b, t, i) -> {
                    if (id.startsWith("stopped")) AttackEndProbe.stopAttackFx(b);
                });
        h.runAfterDelay(2, () -> boss.forceAttack(attack.apply("finished", 3), target[0]));
        h.runAfterDelay(12, () -> {
            h.assertTrue(boss.attackFx().isEmpty(), "nothing listed between attacks");
            fx.put("between", boss.attackFx(com.celestialascent.core.Fx2.pool(at, 1, 200)));
            boss.forceAttack(attack.apply("forced_over", 20), target[0]);
        });
        h.runAfterDelay(15, () -> boss.forceAttack(attack.apply("stopped_at_its_end", 2), target[0]));
        h.runAfterDelay(24, () -> boss.forceAttack(attack.apply("target_lost", 20), target[0]));
        h.runAfterDelay(27, () -> target[0].discard());
        h.runAfterDelay(32, () -> {
            for (String id : List.of("finished", "finished (handle)", "between")) h.assertTrue(fx.get(id).running(), id + ": still running");
            for (String id : List.of("forced_over", "forced_over (handle)", "stopped_at_its_end", "stopped_at_its_end (handle)",
                    "target_lost", "target_lost (handle)")) {
                h.assertTrue(!fx.get(id).running(), id + ": stopped");
            }
            CoreTests.eq(h, List.of(), problems, "listed while running");
            h.assertTrue(boss.attackFx().isEmpty(), "nothing listed after");
            AiRuleTests.unpin(boss);
            boss.discard();
            h.succeed();
        });
    }

    /** A still pig in front of the boss, its only target. */
    private static Pig endTarget(GameTestHelper h, CelestialBoss boss) {
        Pig p = h.spawn(EntityType.PIG, new Vec3(8.5, 2, 5.5));
        p.setNoAi(true);
        AiRuleTests.pin(boss, p);
        boss.setTarget(p);
        return p;
    }

    // ------------------------------------------------------------------ scenes

    /** The INTRO's length: none without scenes, short when every player around has defeated the boss before. */
    @GameTest(template = CoreTests.FLOOR)
    public static void introLengthRules(GameTestHelper h) {
        ServerPlayer a = h.makeMockServerPlayerInLevel(), b = h.makeMockServerPlayerInLevel();
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "frost_titan");
        h.assertFalse(Progress.allDefeated(List.of(), id), "nobody around: nobody has seen it");
        h.assertFalse(Progress.allDefeated(List.of(a, b), id), "two new players");
        a.setData(Progress.TYPE, new Progress(List.of(id)));
        h.assertFalse(Progress.allDefeated(List.of(a, b), id), "one veteran and one new player");
        b.setData(Progress.TYPE, new Progress(List.of(id)));
        h.assertTrue(Progress.allDefeated(List.of(a, b), id), "two veterans");
        CoreTests.eq(h, CelestialBoss.INTRO_TICKS, CelestialBoss.introTicks(true, false), "the full intro");
        CoreTests.eq(h, CelestialBoss.INTRO_TICKS_SEEN, CelestialBoss.introTicks(true, true), "the short intro");
        CoreTests.eq(h, 120, CelestialBoss.INTRO_TICKS, "full intro ticks");
        CoreTests.eq(h, 40, CelestialBoss.INTRO_TICKS_SEEN, "short intro ticks");
        CoreTests.eq(h, 0, CelestialBoss.introTicks(false, false), "no intro without scenes");
        CoreTests.eq(h, 0, CelestialBoss.introTicks(false, true), "no intro without scenes, veterans");
        h.getLevel().getServer().getPlayerList().remove(a);
        h.getLevel().getServer().getPlayerList().remove(b);
        h.succeed();
    }

    /**
     * A fresh boss plays its INTRO from its first tick: no damage (tick 10), no attack, no forced attack, its cooldowns
     * wait; afterwards (tick 130) it can be hurt.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 260, batch = "boss_scenes")
    public static void introBlocksDamage(GameTestHelper h) {
        ServerPlayer[] p = new ServerPlayer[1];
        CelestialBoss boss = bossWithTarget(h, p, false);
        BossClock clock = BossClock.of(h, boss);
        BossAttack slam = boss.attack("slam");
        clock.at(2, () -> boss.setCooldown(slam, 50));
        clock.at(10, () -> {
            CoreTests.eq(h, BossScene.INTRO, boss.scene(), "a fresh boss plays its intro");
            int left = boss.sceneTicksLeft();
            h.assertTrue(left > CelestialBoss.INTRO_TICKS - 12 && left <= CelestialBoss.INTRO_TICKS - 9, "intro ticks left at tick 10: " + left);
            CoreTests.eq(h, 0f, hitShare(boss, p[0], 0.02f), "damage during the intro");
            h.assertTrue(boss.currentAttack() == null && !boss.isAttacking(), "no attack during the intro");
            CoreTests.eq(h, 50, boss.cooldownLeft(slam), "cooldown during the intro");
            assertThrows(h, IllegalStateException.class, () -> boss.forceAttack(slam, p[0]), "a forced attack during the intro");
            h.assertFalse(boss.startAttackInternal(slam, p[0]), "the boss's own rules start nothing during the intro");
            h.assertTrue(boss.currentAttack() == null, "no attack after the refused internal start");
        });
        clock.at(130, () -> {
            CoreTests.eq(h, BossScene.NONE, boss.scene(), "the intro is over");
            h.assertTrue(hitShare(boss, p[0], 0.02f) > 0.01f, "the boss can be hurt after its intro");
            h.assertTrue(boss.startAttackInternal(slam, p[0]) && boss.currentAttack() == slam, "an internal start runs after the intro");
            CoreTests.cleanUp(h, boss, p[0]);
            h.succeed();
        });
    }

    /**
     * A boss loaded from disk plays no intro once it has had one, and neither does one saved before 2.0 ("Phase", no
     * "IntroDone"); a summoned one (only the tags given) and one saved before its first tick do.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 80, batch = "boss_scenes")
    public static void loadedBossPlaysNoIntro(GameTestHelper h) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        p.setGameMode(GameType.SURVIVAL);
        p.moveTo(h.absoluteVec(new Vec3(8, 1, 4)));
        CelestialBoss played = Titans.FROST_TITAN.get().create(h.getLevel());
        played.skipIntro();
        CompoundTag saved = played.saveWithoutId(new CompoundTag());
        h.assertTrue(saved.getBoolean("IntroDone"), "a boss past its intro is marked");
        CompoundTag fresh = Titans.FROST_TITAN.get().create(h.getLevel()).saveWithoutId(new CompoundTag());
        h.assertFalse(fresh.getBoolean("IntroDone"), "a boss saved before its first tick is not");
        CompoundTag old = new CompoundTag();
        old.putInt("Phase", 0);
        old.putFloat("DamageScale", 1f);
        CelestialBoss loaded = placed(h, saved, 2.5);
        CelestialBoss summoned = placed(h, new CompoundTag(), 6.5);
        CelestialBoss beforeTwo = placed(h, old, 10.5);
        CelestialBoss unticked = placed(h, fresh, 14.5);
        // On the clock of the one that starts ticking last (they decide on their first tick).
        BossClock clock = new BossClock(h, () -> java.util.stream.Stream.of(loaded, summoned, beforeTwo, unticked).min(java.util.Comparator.comparingInt(b -> b.tickCount)).orElseThrow());
        clock.at(3, () -> {
            CoreTests.eq(h, BossScene.NONE, loaded.scene(), "scene of a boss loaded from disk");
            CoreTests.eq(h, BossScene.INTRO, summoned.scene(), "scene of a summoned boss");
            CoreTests.eq(h, BossScene.NONE, beforeTwo.scene(), "scene of a boss saved before 2.0");
            CoreTests.eq(h, BossScene.INTRO, unticked.scene(), "scene of a boss saved before its first tick");
            loaded.discard();
            beforeTwo.discard();
            unticked.discard();
            CoreTests.cleanUp(h, summoned, p);
            h.succeed();
        });
    }

    /** A frost titan loaded from a tag (a new UUID) and placed at x on the test floor. */
    private static CelestialBoss placed(GameTestHelper h, CompoundTag tag, double x) {
        CelestialBoss boss = Titans.FROST_TITAN.get().create(h.getLevel());
        CompoundTag copy = tag.copy();
        copy.remove("UUID");
        boss.load(copy);
        Vec3 at = h.absoluteVec(new Vec3(x, 1, 11.5));
        boss.moveTo(at.x, at.y, at.z);
        h.getLevel().addFreshEntity(boss);
        return boss;
    }

    /**
     * A stage change plays its TRANSITION for 70 ticks: no damage, no stagger however hard it is hit, no attack (not even
     * from the boss's own rules), the cooldowns wait. Its shockwave alone pushes the target back, exactly once at full
     * strength (set, not added: the frost titan's own stage-change burst no longer pushes). Afterwards the boss can be
     * hurt again.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 180, batch = "boss_scenes")
    public static void transitionBlocksDamage(GameTestHelper h) {
        ServerPlayer[] p = new ServerPlayer[1];
        CelestialBoss boss = staggerBoss(h, p);
        BossClock clock = BossClock.of(h, boss);
        BossAttack slam = boss.attack("slam");
        int[] inTransition = {0};
        Vec3[] push = {null};
        h.onEachTick(() -> {
            if (!boss.inTransition()) return;
            if (inTransition[0]++ == 0) push[0] = p[0].getDeltaMovement();
        });
        clock.at(2, () -> {
            boss.setCooldown(slam, 50);
            boss.setHealth(boss.getMaxHealth() * 0.6f);
        });
        clock.at(6, () -> {
            h.assertTrue(boss.inTransition(), "the stage change plays its transition");
            h.assertTrue(push[0] != null && Math.abs(push[0].horizontalDistance() - CelestialBoss.SHOCKWAVE_KNOCKBACK) < 0.05,
                    "the shockwave pushed the target once at full strength, " + push[0]);
            h.assertFalse(boss.startAttackInternal(slam, p[0]), "the boss's own rules start nothing during the transition");
            float before = boss.getHealth();
            for (int k = 0; k < 4; k++) CoreTests.eq(h, 0f, hitShare(boss, p[0], 0.03f), "damage during the transition");
            CoreTests.eq(h, before, boss.getHealth(), "health during the transition");
        });
        clock.at(8, () -> h.assertFalse(boss.isStaggered(), "no stagger during the transition"));
        clock.at(60, () -> {
            h.assertTrue(boss.inTransition(), "still in the transition");
            h.assertTrue(boss.currentAttack() == null && !boss.isAttacking(), "no attack during the transition");
            CoreTests.eq(h, 50, boss.cooldownLeft(slam), "cooldown during the transition");
        });
        clock.at(80, () -> {
            CoreTests.eq(h, BossScene.NONE, boss.scene(), "the transition is over");
            CoreTests.eq(h, CelestialBoss.TRANSITION_TICKS, inTransition[0], "ticks in the transition");
            h.assertTrue(hitShare(boss, p[0], 0.02f) > 0.01f, "the boss can be hurt after the transition");
            CoreTests.cleanUp(h, boss, p[0]);
            h.succeed();
        });
    }

    /**
     * The boss dies into its DEATH scene: the kill counts at once, but its loot and XP appear only at the end (none at
     * deathTime 100), when it is removed (deathTime 140).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 220, batch = "boss_scenes")
    public static void deathSceneDelaysLoot(GameTestHelper h) {
        ServerPlayer[] p = new ServerPlayer[1];
        CelestialBoss boss = bossWithTarget(h, p);
        h.runAfterDelay(2, () -> {
            boss.creditDamage(p[0], boss.getMaxHealth()); // eligible for loot
            hitShare(boss, p[0], 0.01f); // hurt by the player: XP
            boss.hurt(h.getLevel().damageSources().genericKill(), Float.MAX_VALUE);
        });
        h.runAfterDelay(3, () -> {
            CoreTests.eq(h, BossScene.DEATH, boss.scene(), "the boss dies into its death scene");
            h.assertTrue(Progress.has(p[0], boss.bossId()), "the kill counts right away");
            h.assertTrue(boss.sceneTicksLeft() > CelestialBoss.DEATH_TICKS - 5, "death scene ticks left: " + boss.sceneTicksLeft());
        });
        boolean[] checked = {false};
        AABB around = new AABB(boss.blockPosition()).inflate(14);
        h.onEachTick(() -> {
            if (checked[0] || boss.deathTime != 100) return;
            checked[0] = true;
            h.assertFalse(boss.isRemoved(), "still dying at deathTime 100");
            CoreTests.eq(h, List.of(), h.getLevel().getEntitiesOfClass(ItemEntity.class, around), "items at deathTime 100");
            CoreTests.eq(h, List.of(), h.getLevel().getEntitiesOfClass(ExperienceOrb.class, around), "XP orbs at deathTime 100");
            h.assertFalse(received(p[0], "message.celestialascent.constellation"), "first-kill message at deathTime 100");
        });
        h.succeedWhen(() -> {
            h.assertTrue(checked[0], "checked at deathTime 100");
            h.assertTrue(boss.isRemoved(), "removed after its death scene");
            h.assertTrue(received(p[0], "message.celestialascent.constellation"), "the first-kill message comes at the end");
            List<ItemEntity> drops = h.getLevel().getEntitiesOfClass(ItemEntity.class, around);
            h.assertTrue(drops.stream().anyMatch(d -> d.getItem().is(Titans.CORES.get(Element.FROST).get())), "the loot appears at the end");
            h.assertFalse(h.getLevel().getEntitiesOfClass(ExperienceOrb.class, around).isEmpty(), "the XP appears at the end");
            for (ItemEntity d : drops) d.discard();
            for (ExperienceOrb o : h.getLevel().getEntitiesOfClass(ExperienceOrb.class, around)) o.discard();
            h.getLevel().getServer().getPlayerList().remove(p[0]);
        });
    }

    /**
     * Stage Breaker's window opens when the TRANSITION ends, when the boss can be hurt again: not during it, in full
     * right after it.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 120, batch = "boss_scenes")
    public static void stageBreakerStartsAfterTransition(GameTestHelper h) {
        ServerPlayer[] p = new ServerPlayer[1];
        CelestialBoss boss = bossWithTarget(h, p);
        ItemStack three = new ItemStack(Items.NETHERITE_SWORD);
        three.enchant(Enchants.holder(h.getLevel(), Enchants.STAGE_BREAKER).orElseThrow(), 3);
        h.runAfterDelay(2, () -> boss.setHealth(boss.getMaxHealth() * 0.6f));
        h.runAfterDelay(40, () -> {
            h.assertTrue(boss.inTransition(), "in the transition");
            CoreTests.eq(h, 1f, Enchants.stageBreaker(boss, three), "Stage Breaker during the transition");
        });
        h.runAfterDelay(76, () -> {
            h.assertFalse(boss.inScene(), "the transition is over");
            h.assertTrue(boss.ticksSinceStageChange() <= 5, "the window counts from the transition's end, " + boss.ticksSinceStageChange());
            near(h, 1.5f, Enchants.stageBreaker(boss, three), "Stage Breaker III right after the transition");
            p[0].setItemInHand(InteractionHand.MAIN_HAND, three);
            near(h, 1.5f, BossCounters.bossHit(boss, p[0].damageSources().playerAttack(p[0])), "the bonus scales the hit");
            CoreTests.cleanUp(h, boss, p[0]);
            h.succeed();
        });
    }

    /**
     * {@code fights.cinematicScenes=false}: no intro, a 30-tick transition, an 80-tick death. In a batch of its own,
     * since the config is global; it is restored afterwards, also when a check fails.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "boss_scenes_off")
    public static void scenesOffSkipsIntro(GameTestHelper h) {
        boolean before = ModConfig.CINEMATIC_SCENES.get();
        scenesBefore = before;
        Runnable restore = () -> ModConfig.CINEMATIC_SCENES.set(before);
        ModConfig.CINEMATIC_SCENES.set(false);
        ServerPlayer[] p = new ServerPlayer[1];
        CelestialBoss boss = bossWithTarget(h, p, false);
        int[] inTransition = {0};
        h.onEachTick(() -> {
            if (boss.inTransition()) inTransition[0]++;
        });
        h.runAfterDelay(3, () -> restoring(restore, () -> {
            CoreTests.eq(h, BossScene.NONE, boss.scene(), "no intro without scenes");
            h.assertTrue(hitShare(boss, p[0], 0.02f) > 0.01f, "the boss can be hurt right away");
            boss.setHealth(boss.getMaxHealth() * 0.6f);
        }));
        h.runAfterDelay(6, () -> restoring(restore, () -> h.assertTrue(boss.inTransition(), "a stage change still plays its transition")));
        h.runAfterDelay(45, () -> restoring(restore, () -> {
            CoreTests.eq(h, BossScene.NONE, boss.scene(), "the short transition is over");
            CoreTests.eq(h, CelestialBoss.TRANSITION_TICKS_PLAIN, inTransition[0], "ticks in the transition without scenes");
            boss.hurt(h.getLevel().damageSources().genericKill(), Float.MAX_VALUE);
        }));
        h.runAfterDelay(46, () -> {
            restore.run();
            CoreTests.eq(h, BossScene.DEATH, boss.scene(), "the boss dies into its death scene");
            h.assertTrue(boss.sceneTicksLeft() <= CelestialBoss.DEATH_TICKS_PLAIN, "a short death scene: " + boss.sceneTicksLeft() + " ticks left");
        });
        h.runAfterDelay(118, () -> h.assertFalse(boss.isRemoved(), "still dying 73 ticks after its death"));
        h.runAfterDelay(132, () -> {
            h.assertTrue(boss.isRemoved(), "removed 80 ticks after its death");
            h.getLevel().getServer().getPlayerList().remove(p[0]);
            h.succeed();
        });
    }

    /**
     * Saved and loaded in the middle of its DEATH scene, a boss finishes it: the loot drops once, owned by the player
     * fixed at its death, the XP drops, and the first-kill message is sent.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 300, batch = "boss_scenes")
    public static void deathSurvivesReload(GameTestHelper h) {
        ServerPlayer[] p = new ServerPlayer[1];
        CelestialBoss boss = bossWithTarget(h, p);
        BossClock clock = BossClock.of(h, boss);
        CelestialBoss[] copy = {null};
        AABB around = new AABB(boss.blockPosition()).inflate(14);
        clock.at(2, () -> {
            boss.creditDamage(p[0], boss.getMaxHealth()); // eligible for loot
            hitShare(boss, p[0], 0.01f); // hurt by the player: XP
            boss.hurt(h.getLevel().damageSources().genericKill(), Float.MAX_VALUE);
        });
        clock.at(30, () -> {
            CoreTests.eq(h, BossScene.DEATH, boss.scene(), "dying");
            CompoundTag tag = boss.saveWithoutId(new CompoundTag());
            boss.discard();
            copy[0] = placed(h, tag, 8.5);
        });
        clock.at(32, () -> {
            CoreTests.eq(h, BossScene.DEATH, copy[0].scene(), "the reloaded boss goes on dying");
            h.assertTrue(copy[0].deathTime >= 28 && copy[0].deathTime < 40, "its death time went on, " + copy[0].deathTime);
            CoreTests.eq(h, List.of(), h.getLevel().getEntitiesOfClass(ItemEntity.class, around), "items right after the reload");
        });
        h.succeedWhen(() -> {
            h.assertTrue(copy[0] != null && copy[0].isRemoved(), "the reloaded boss finished its death scene");
            List<ItemEntity> drops = h.getLevel().getEntitiesOfClass(ItemEntity.class, around);
            List<ItemEntity> cores = drops.stream().filter(d -> d.getItem().is(Titans.CORES.get(Element.FROST).get())).toList();
            CoreTests.eq(h, 1, cores.size(), "frost cores (the loot dropped once)");
            h.assertTrue(drops.stream().allMatch(d -> p[0].getUUID().equals(d.getTarget())), "every drop belongs to the player fixed at death");
            h.assertFalse(h.getLevel().getEntitiesOfClass(ExperienceOrb.class, around).isEmpty(), "the XP drops after the reload");
            h.assertTrue(received(p[0], "message.celestialascent.constellation"), "the first-kill message after the reload");
            for (ItemEntity d : drops) d.discard();
            for (ExperienceOrb o : h.getLevel().getEntitiesOfClass(ExperienceOrb.class, around)) o.discard();
            h.getLevel().getServer().getPlayerList().remove(p[0]);
        });
    }

    /**
     * Loot for a recipient who is not here drops at the boss, owned by them and lasting 20 minutes: one who is offline
     * (a UUID no player has, put into the recipients through the damage record) and one who is dead when the loot comes,
     * so it cannot land where they died. A recipient alive in this level gets theirs at their feet.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 240, batch = "boss_scenes")
    public static void lootForAbsentRecipientsDropsAtTheBoss(GameTestHelper h) {
        ServerPlayer[] p = new ServerPlayer[1];
        CelestialBoss boss = bossWithTarget(h, p);
        ServerPlayer dead = h.makeMockServerPlayerInLevel();
        dead.moveTo(h.absoluteVec(new Vec3(2, 1, 2)));
        UUID offline = UUID.randomUUID();
        Vec3[] at = {null};
        h.runAfterDelay(2, () -> {
            boss.creditDamage(p[0], boss.getMaxHealth());
            boss.creditDamage(dead, boss.getMaxHealth());
            boss.creditDamage(offline, boss.getMaxHealth());
            at[0] = boss.position();
            boss.hurt(h.getLevel().damageSources().genericKill(), Float.MAX_VALUE);
        });
        // Dead (no health) when the loot comes on the last tick but one.
        h.onEachTick(() -> {
            if (boss.isDeadOrDying() && boss.deathTime == CelestialBoss.DEATH_TICKS - 4) dead.setHealth(0);
        });
        AABB around = new AABB(boss.blockPosition()).inflate(14);
        h.succeedWhen(() -> {
            h.assertTrue(boss.isRemoved(), "removed after its death scene");
            List<ItemEntity> drops = h.getLevel().getEntitiesOfClass(ItemEntity.class, around);
            for (UUID owner : List.of(offline, dead.getUUID())) {
                List<ItemEntity> theirs = drops.stream().filter(d -> owner.equals(d.getTarget())).toList();
                String who = owner == offline ? "the offline recipient" : "the dead recipient";
                h.assertFalse(theirs.isEmpty(), "loot of " + who);
                for (ItemEntity d : theirs) {
                    double dx = d.getX() - at[0].x, dz = d.getZ() - at[0].z;
                    h.assertTrue(dx * dx + dz * dz < 2.5 * 2.5, "loot of " + who + " at the boss, " + Math.sqrt(dx * dx + dz * dz) + " blocks away");
                    CoreTests.eq(h, CelestialBoss.OWNED_AT_BOSS_LIFESPAN, d.lifespan, "lifespan of the loot of " + who);
                }
            }
            List<ItemEntity> mine = drops.stream().filter(d -> p[0].getUUID().equals(d.getTarget())).toList();
            h.assertFalse(mine.isEmpty(), "loot of the recipient who is here");
            for (ItemEntity d : mine) {
                h.assertTrue(d.distanceToSqr(p[0]) < 2.5 * 2.5, "loot at the feet of the recipient who is here");
                CoreTests.eq(h, 6000, d.lifespan, "lifespan of loot at a player's feet (vanilla)");
            }
            for (ItemEntity d : drops) d.discard();
            for (ExperienceOrb o : h.getLevel().getEntitiesOfClass(ExperienceOrb.class, around)) o.discard();
            dead.setHealth(dead.getMaxHealth());
            h.getLevel().getServer().getPlayerList().remove(dead);
            h.getLevel().getServer().getPlayerList().remove(p[0]);
        });
    }

    /** The drop-spot tests reach 20 blocks above the floor and through it: a batch of their own. */
    private static final String DROP_BATCH = "boss_drop_spot";

    /**
     * A boss that dies 20 blocks above a void (an empty column through the floor, nothing under it within the test's
     * height) with nobody eligible drops its plain loot and its XP on top of its home's ground, not into the void.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 240, batch = DROP_BATCH, skyAccess = true)
    public static void voidDeathDropsAtHome(GameTestHelper h) {
        CelestialBoss boss = voidBoss(h);
        boss.setHome(h.absolutePos(new BlockPos(8, 1, 2)));
        Drops[] drops = watchDrops(h);
        h.runAfterDelay(2, () -> killWithXp(h, boss));
        Vec3 spot = h.absoluteVec(new Vec3(8.5, 2, 2.5)); // on top of the home block
        h.succeedWhen(() -> {
            Drops d = dropped(h, boss, drops);
            h.assertTrue(d.items().stream().anyMatch(i -> i.getItem().is(Titans.CORES.get(Element.FROST).get())), "the plain loot drops");
            h.assertTrue(d.items().stream().allMatch(i -> i.getTarget() == null), "nobody owns the plain loot");
            h.assertFalse(d.orbs().isEmpty(), "the XP drops");
            appearedAt(h, d, d.items(), spot, "plain loot");
            appearedAt(h, d, d.orbs(), spot, "XP");
            falls(h, d, true);
            clearDropArea(h);
        });
    }

    /**
     * Over the void, the loot of a recipient who is not here (offline) and the XP go to the nearest recipient alive in
     * this level, not to the farther one or to the boss's home; the recipients here get theirs at their feet as always.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 240, batch = DROP_BATCH, skyAccess = true)
    public static void voidDeathGivesAbsentLootToTheNearestRecipient(GameTestHelper h) {
        CelestialBoss boss = voidBoss(h);
        boss.setHome(h.absolutePos(new BlockPos(2, 1, 14)));
        ServerPlayer near = h.makeMockServerPlayerInLevel();
        near.moveTo(h.absoluteVec(new Vec3(8.5, 2, 4.5)));
        ServerPlayer far = h.makeMockServerPlayerInLevel();
        far.moveTo(h.absoluteVec(new Vec3(14.5, 2, 13.5)));
        UUID offline = UUID.randomUUID();
        Drops[] drops = watchDrops(h);
        h.runAfterDelay(2, () -> {
            boss.creditDamage(near, boss.getMaxHealth());
            boss.creditDamage(far, boss.getMaxHealth());
            boss.creditDamage(offline, boss.getMaxHealth());
            hitShare(boss, near, 0.01f); // hurt by a player: XP
            boss.hurt(h.getLevel().damageSources().genericKill(), Float.MAX_VALUE);
        });
        h.succeedWhen(() -> {
            Drops d = dropped(h, boss, drops);
            List<ItemEntity> nears = owned(d, near.getUUID()), fars = owned(d, far.getUUID()), absent = owned(d, offline);
            h.assertFalse(nears.isEmpty() || fars.isEmpty(), "loot of the recipients who are here");
            appearedAt(h, d, nears, near.position(), "loot of the nearer recipient");
            appearedAt(h, d, fars, far.position(), "loot of the farther recipient");
            h.assertFalse(absent.isEmpty(), "loot of the offline recipient");
            appearedAt(h, d, absent, near.position(), "loot of the offline recipient");
            for (ItemEntity i : absent) CoreTests.eq(h, CelestialBoss.OWNED_AT_BOSS_LIFESPAN, i.lifespan, "lifespan of the offline recipient's loot");
            CoreTests.eq(h, d.items().size(), nears.size() + fars.size() + absent.size(), "drops, all owned");
            h.assertFalse(d.orbs().isEmpty(), "the XP drops");
            appearedAt(h, d, d.orbs(), near.position(), "XP");
            falls(h, d, true);
            clearDropArea(h);
            h.getLevel().getServer().getPlayerList().remove(near);
            h.getLevel().getServer().getPlayerList().remove(far);
        });
    }

    /**
     * Over ground (the floor 5 blocks below it), the drops come at the boss as before: its plain loot and XP appear at
     * its position, not at its home, and fall.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 240, batch = DROP_BATCH, skyAccess = true)
    public static void groundDeathDropsAtTheBoss(GameTestHelper h) {
        CelestialBoss boss = hoveringBoss(h, 7);
        boss.setHome(h.absolutePos(new BlockPos(2, 1, 14)));
        Drops[] drops = watchDrops(h);
        Vec3[] at = {null};
        h.runAfterDelay(2, () -> {
            at[0] = boss.position();
            killWithXp(h, boss);
        });
        h.succeedWhen(() -> {
            Drops d = dropped(h, boss, drops);
            h.assertTrue(d.items().stream().anyMatch(i -> i.getItem().is(Titans.CORES.get(Element.FROST).get())), "the plain loot drops");
            h.assertFalse(d.orbs().isEmpty(), "the XP drops");
            h.assertTrue(at[0].distanceTo(h.absoluteVec(new Vec3(8.5, 7, 8.5))) < 1e-4, "the boss hung where it was put: " + at[0]);
            appearedAt(h, d, d.items(), at[0], "plain loot");
            appearedAt(h, d, d.orbs(), at[0], "XP");
            falls(h, d, true);
            clearDropArea(h);
        });
    }

    /**
     * Over the void, with no recipient here and a home that is over the void too, there is no safe spot near: the plain
     * loot and the XP appear at the boss and are held there (no gravity, no motion), still in place 20 ticks later.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 260, batch = DROP_BATCH, skyAccess = true)
    public static void voidDeathWithNowhereSafeHoldsTheDrops(GameTestHelper h) {
        CelestialBoss boss = voidBoss(h);
        boss.setHome(h.absolutePos(new BlockPos(8, 22, 8)));
        Drops[] drops = watchDrops(h);
        h.runAfterDelay(2, () -> killWithXp(h, boss));
        Vec3 at = h.absoluteVec(new Vec3(8.5, 22, 8.5));
        h.succeedWhen(() -> {
            Drops d = dropped(h, boss, drops);
            h.assertTrue(h.getTick() >= d.tick() + 20, "20 ticks after the drop");
            h.assertFalse(d.items().isEmpty(), "the plain loot drops");
            h.assertFalse(d.orbs().isEmpty(), "the XP drops");
            appearedAt(h, d, d.items(), at, "plain loot");
            appearedAt(h, d, d.orbs(), at, "XP");
            falls(h, d, false);
            for (Map.Entry<Entity, Vec3> e : d.at().entrySet()) {
                if (e.getKey().isRemoved()) continue; // merged into another stack or orb
                h.assertTrue(e.getKey().position().distanceTo(e.getValue()) < 0.05,
                        e.getKey().getType().toShortString() + " still where it appeared, " + e.getKey().position() + " vs " + e.getValue());
            }
            clearDropArea(h);
        });
    }

    /** What a boss's death dropped as it was on the tick it appeared (game tick {@code tick}): items, XP orbs, where. */
    private record Drops(long tick, List<ItemEntity> items, List<ExperienceOrb> orbs, Map<Entity, Vec3> at) {}

    /** The drop-spot tests' area: the floor and its barrier walls, the air above to y 32, the column under the floor. */
    private static AABB dropArea(GameTestHelper h) {
        return new AABB(h.absoluteVec(new Vec3(-1, -4, -1)), h.absoluteVec(new Vec3(17, 32, 17)));
    }

    /**
     * Watches {@link #dropArea} for the tick the first item appears there and keeps every item and XP orb in it then,
     * with their positions: the test ticks after the entities, so those are the positions they appeared at.
     */
    private static Drops[] watchDrops(GameTestHelper h) {
        AABB area = dropArea(h);
        Drops[] out = {null};
        h.onEachTick(() -> {
            if (out[0] != null) return;
            List<ItemEntity> items = h.getLevel().getEntitiesOfClass(ItemEntity.class, area);
            if (items.isEmpty()) return;
            List<ExperienceOrb> orbs = h.getLevel().getEntitiesOfClass(ExperienceOrb.class, area);
            Map<Entity, Vec3> at = new HashMap<>();
            for (Entity e : items) at.put(e, e.position());
            for (Entity e : orbs) at.put(e, e.position());
            out[0] = new Drops(h.getTick(), items, orbs, at);
        });
        return out;
    }

    /** The drops of the boss's death, once the death is over (the boss removed) and they were seen. */
    private static Drops dropped(GameTestHelper h, CelestialBoss boss, Drops[] drops) {
        h.assertTrue(boss.isRemoved(), "removed after its death scene");
        h.assertTrue(drops[0] != null, "the death dropped something");
        return drops[0];
    }

    private static List<ItemEntity> owned(Drops d, UUID owner) {
        return d.items().stream().filter(i -> owner.equals(i.getTarget())).toList();
    }

    /** Each of these drops appeared exactly at {@code spot} (owned loot half a block up: {@link CelestialBoss#dropOwned}). */
    private static void appearedAt(GameTestHelper h, Drops d, List<? extends Entity> which, Vec3 spot, String what) {
        for (Entity e : which) {
            Vec3 at = d.at().get(e);
            double dx = at.x - spot.x, dy = at.y - spot.y, dz = at.z - spot.z;
            h.assertTrue(dx * dx + dz * dz < 1e-6 && dy > -1e-4 && dy < 0.5001, what + " appeared at " + at + ", not at " + spot);
        }
    }

    /** Whether every drop falls (has gravity), or every one is held in place. */
    private static void falls(GameTestHelper h, Drops d, boolean falls) {
        for (Entity e : d.at().keySet()) {
            h.assertTrue(e.isNoGravity() != falls, e.getType().toShortString() + (falls ? " falls" : " is held: no gravity"));
            if (!falls) CoreTests.eq(h, Vec3.ZERO, e.getDeltaMovement(), e.getType().toShortString() + " motion while held");
        }
    }

    private static void clearDropArea(GameTestHelper h) {
        AABB area = dropArea(h);
        for (ItemEntity i : h.getLevel().getEntitiesOfClass(ItemEntity.class, area)) i.discard();
        for (ExperienceOrb o : h.getLevel().getEntitiesOfClass(ExperienceOrb.class, area)) o.discard();
    }

    /** A Frost Titan 20 blocks above the floor over a 3x3 column cleared through it: nothing under it within the test. */
    private static CelestialBoss voidBoss(GameTestHelper h) {
        for (int x = 7; x <= 9; x++) {
            for (int z = 7; z <= 9; z++) h.setBlock(new BlockPos(x, 1, z), net.minecraft.world.level.block.Blocks.AIR);
        }
        return hoveringBoss(h, 22);
    }

    /** A Frost Titan at helper (8.5, y, 8.5) without AI: it does nothing and stays where it is put, also in the air. */
    private static CelestialBoss hoveringBoss(GameTestHelper h, int y) {
        CelestialBoss boss = h.spawn(Titans.FROST_TITAN.get(), new BlockPos(8, y, 8));
        boss.skipIntro();
        boss.setNoAi(true);
        return boss;
    }

    /**
     * Kills the boss right after a player hit it lightly and left: the XP drops (a player hurt it just before it died),
     * nobody is eligible for loot (1% of its health is below the share), so its plain loot drops, and no player is near.
     */
    private static void killWithXp(GameTestHelper h, CelestialBoss boss) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        p.moveTo(h.absoluteVec(new Vec3(1.5, 2, 1.5)));
        hitShare(boss, p, 0.01f);
        boss.hurt(h.getLevel().damageSources().genericKill(), Float.MAX_VALUE);
        h.getLevel().getServer().getPlayerList().remove(p);
    }

    // ------------------------------------------------------------------ the stage change's shockwave over the void

    /** The shockwave tests build a platform 20 blocks up and push past the floor: a batch of their own. */
    private static final String SHOCKWAVE_BATCH = "boss_shockwave";

    /**
     * On a platform over the void (20 blocks above the floor), the stage change's shockwave never pushes a player off it.
     * A player 4 blocks from the boss with the edge 4.5 blocks behind them, whom the full push would carry 12 blocks out
     * over the void, gets a shorter push away from the boss that still lands on the platform. A player on its last
     * block, whom even a short push would carry off, only hops. The mock players have no physics, so the test follows the
     * velocity the shockwave set the way vanilla moves a living thing in the air.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 100, batch = SHOCKWAVE_BATCH, skyAccess = true)
    public static void shockwaveNeverPushesIntoTheVoid(GameTestHelper h) {
        for (int x = 0; x <= 12; x++) {
            for (int z = 3; z <= 13; z++) h.setBlock(new BlockPos(x, PLATFORM_Y, z), PLATFORM);
        }
        CelestialBoss boss = h.spawn(Titans.FROST_TITAN.get(), new Vec3(4.5, PLATFORM_Y + 1, 8.5));
        BossClock clock = BossClock.of(h, boss);
        boss.skipIntro();
        ServerPlayer nearEdge = standing(h, new Vec3(8.5, PLATFORM_Y + 1, 8.5)); // the edge at x 13
        ServerPlayer onEdge = standing(h, new Vec3(4.5, PLATFORM_Y + 1, 3.5)); // on the last block of the z 3 row
        Vec3[] centre = {null};
        Vec3[] push = new Vec3[2];
        h.onEachTick(() -> {
            if (centre[0] != null || !boss.inTransition()) return;
            centre[0] = boss.position();
            push[0] = nearEdge.getDeltaMovement();
            push[1] = onEdge.getDeltaMovement();
        });
        clock.at(2, () -> {
            for (BossAttack a : boss.moveset()) boss.setCooldown(a, 10_000);
            boss.setHealth(boss.getMaxHealth() * 0.6f);
        });
        clock.at(6, () -> {
            h.assertTrue(centre[0] != null, "the boss changed stage");
            for (ServerPlayer p : List.of(nearEdge, onEdge)) {
                Vec3 full = fullShockwave(centre[0], p.position());
                h.assertTrue(voidColumn(h, flightLanding(p.position(), full)),
                        "the full push from " + h.relativeVec(p.position()) + " would land over the void");
            }
            Vec3 near = push[0];
            Vec3 away = fullShockwave(centre[0], nearEdge.position());
            h.assertTrue(near.horizontalDistance() > 0.1 && near.x * away.x + near.z * away.z > 0,
                    "the player near the edge is still pushed away from the boss, " + near);
            h.assertTrue(near.horizontalDistance() < CelestialBoss.SHOCKWAVE_KNOCKBACK - 0.01, "but less than in full, " + near);
            Vec3 lands = flightLanding(nearEdge.position(), near);
            h.assertTrue(h.getBlockState(platformBlock(h, lands)).is(PLATFORM), "it lands on the platform, at " + h.relativeVec(lands));
            h.assertTrue(push[1].horizontalDistance() < 1e-6, "the player on the edge is not pushed sideways, " + push[1]);
            h.assertTrue(push[1].y > 0.3, "it hops, " + push[1]);
            boss.discard();
            h.getLevel().getServer().getPlayerList().remove(nearEdge);
            h.getLevel().getServer().getPlayerList().remove(onEdge);
            for (int x = 0; x <= 12; x++) {
                for (int z = 3; z <= 13; z++) h.setBlock(new BlockPos(x, PLATFORM_Y, z), net.minecraft.world.level.block.Blocks.AIR);
            }
            h.succeed();
        });
    }

    /**
     * On wide ground the shockwave pushes as it always has: a player 4 blocks from the boss gets the full push (1.5 blocks
     * a tick away from it, 0.525 up) and lands on the floor 12 blocks away. A pig pushed toward a wall 2.5 blocks behind
     * it is stopped by the wall and ends in the open, not in the wall: vanilla movement collides, so the push never puts
     * anyone into a block.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 120, batch = SHOCKWAVE_BATCH)
    public static void shockwaveOnWideGroundPushesInFull(GameTestHelper h) {
        for (int x = 0; x <= 3; x++) {
            for (int y = 2; y <= 4; y++) h.setBlock(new BlockPos(x, y, 8), PLATFORM); // the wall behind the pig
        }
        CelestialBoss boss = h.spawn(Titans.FROST_TITAN.get(), new Vec3(1.5, 2, 1.5));
        BossClock clock = BossClock.of(h, boss);
        boss.skipIntro();
        double d = 4 / Math.sqrt(2);
        ServerPlayer p = standing(h, new Vec3(1.5 + d, 2, 1.5 + d)); // pushed along the diagonal, over the floor
        var pig = h.spawnWithNoFreeWill(EntityType.PIG, new Vec3(1.5, 2, 5.5));
        Vec3[] centre = {null};
        Vec3[] push = {null};
        long[] at = {0};
        h.onEachTick(() -> {
            if (centre[0] != null || !boss.inTransition()) return;
            centre[0] = boss.position();
            push[0] = p.getDeltaMovement();
            at[0] = clock.tick();
            boss.minions().forEach(Entity::discard); // its shardlings would bump the pig
        });
        clock.at(2, () -> {
            for (BossAttack a : boss.moveset()) boss.setCooldown(a, 10_000);
            boss.setHealth(boss.getMaxHealth() * 0.6f);
        });
        clock.at(6, () -> {
            h.assertTrue(centre[0] != null, "the boss changed stage");
            Vec3 full = fullShockwave(centre[0], p.position());
            h.assertTrue(push[0].distanceTo(full) < 0.01, "the full push, " + push[0] + " vs " + full);
            Vec3 lands = flightLanding(p.position(), push[0]);
            h.assertTrue(lands.subtract(p.position()).horizontalDistance() > 12, "it carries 12 blocks, to " + h.relativeVec(lands));
            Vec3 rel = h.relativeVec(lands);
            h.assertFalse(h.getBlockState(new BlockPos(Mth.floor(rel.x), 1, Mth.floor(rel.z))).isAir(), "it lands on the floor, at " + rel);
        });
        clock.at(30, () -> {
            h.assertTrue(clock.tick() >= at[0] + 20, "20 ticks after the push");
            Vec3 rel = h.relativeVec(pig.position());
            h.assertTrue(rel.z > 6.5, "the pig was pushed to the wall, at " + rel);
            h.assertTrue(rel.z < 8 - pig.getBbWidth() / 2 + 1e-3, "it stopped at the wall, at " + rel);
            h.assertFalse(pig.isInWall(), "the pig is not in the wall");
            h.assertTrue(h.getLevel().noCollision(pig, pig.getBoundingBox().deflate(1e-3)), "the pig overlaps no block, at " + rel);
            pig.discard();
            CoreTests.cleanUp(h, boss, p);
            h.succeed();
        });
    }

    /** Height of the void test's platform blocks (players stand one higher). */
    private static final int PLATFORM_Y = 20;
    /** Not natural ground, so the Frost Titan's stage change does not freeze it. */
    private static final net.minecraft.world.level.block.Block PLATFORM = net.minecraft.world.level.block.Blocks.SMOOTH_STONE;

    /** A mock survival player standing at a test position. */
    private static ServerPlayer standing(GameTestHelper h, Vec3 rel) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        p.setGameMode(GameType.SURVIVAL);
        p.moveTo(h.absoluteVec(rel));
        return p;
    }

    /** The shockwave's full push on whoever stands at {@code at}: 1.5 blocks a tick away from the boss, 0.525 up. */
    private static Vec3 fullShockwave(Vec3 centre, Vec3 at) {
        Vec3 away = new Vec3(at.x - centre.x, 0, at.z - centre.z).normalize().scale(CelestialBoss.SHOCKWAVE_KNOCKBACK);
        return new Vec3(away.x, 0.35 * CelestialBoss.SHOCKWAVE_KNOCKBACK, away.z);
    }

    /**
     * Where a living thing pushed with {@code v} from {@code from} comes back to its launch height, in vanilla's air:
     * each tick it moves, then its vertical speed loses gravity 0.08 and keeps 0.98, its horizontal speed keeps 0.91.
     * At most 20 ticks.
     */
    private static Vec3 flightLanding(Vec3 from, Vec3 v) {
        Vec3 at = from;
        for (int t = 0; t < 20; t++) {
            at = at.add(v);
            if (at.y <= from.y) break;
            v = new Vec3(v.x * 0.91, (v.y - 0.08) * 0.98, v.z * 0.91);
        }
        return at;
    }

    /** The platform block (test height {@link #PLATFORM_Y}) under an absolute position. */
    private static BlockPos platformBlock(GameTestHelper h, Vec3 abs) {
        Vec3 rel = h.relativeVec(abs);
        return new BlockPos(Mth.floor(rel.x), PLATFORM_Y, Mth.floor(rel.z));
    }

    /**
     * No block in the column under an absolute position within 6 blocks of the platform's height: the void, as far as a
     * push from the platform goes (lower down, a neighbouring test's floor may lie there).
     */
    private static boolean voidColumn(GameTestHelper h, Vec3 abs) {
        BlockPos top = platformBlock(h, abs);
        for (int y = PLATFORM_Y - 6; y <= PLATFORM_Y + 5; y++) {
            if (!h.getBlockState(top.atY(y)).isAir()) return false;
        }
        return true;
    }

    /** A crafted tag cannot make a boss invulnerable for long: a loaded scene lasts at most that scene's full length. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 20, batch = "boss_scenes")
    public static void loadedSceneTicksAreClamped(GameTestHelper h) {
        CompoundTag intro = new CompoundTag();
        intro.putBoolean("IntroDone", true);
        intro.putByte("Scene", (byte) BossScene.INTRO.ordinal());
        intro.putInt("SceneTicks", 1_000_000);
        CompoundTag transition = intro.copy();
        transition.putByte("Scene", (byte) BossScene.TRANSITION.ordinal());
        CelestialBoss a = placed(h, intro, 4.5), b = placed(h, transition, 12.5);
        CoreTests.eq(h, CelestialBoss.INTRO_TICKS, a.sceneTicksLeft(), "intro ticks of a crafted tag");
        CoreTests.eq(h, CelestialBoss.TRANSITION_TICKS, b.sceneTicksLeft(), "transition ticks of a crafted tag");
        a.discard();
        b.discard();
        h.succeed();
    }

    /**
     * Saved and loaded in the middle of its TRANSITION, a boss finishes it: it stays invulnerable for the rest, and the
     * Stage Breaker window opens when it ends.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 180, batch = "boss_scenes")
    public static void transitionSurvivesReload(GameTestHelper h) {
        ServerPlayer[] p = new ServerPlayer[1];
        CelestialBoss boss = bossWithTarget(h, p);
        BossClock clock = BossClock.of(h, boss);
        CelestialBoss[] copy = {null};
        clock.at(2, () -> boss.setHealth(boss.getMaxHealth() * 0.6f));
        clock.at(20, () -> {
            h.assertTrue(boss.inTransition(), "in the transition");
            CompoundTag tag = boss.saveWithoutId(new CompoundTag());
            boss.discard();
            copy[0] = placed(h, tag, 8.5);
        });
        clock.at(22, () -> {
            h.assertTrue(copy[0].inTransition(), "the reloaded boss goes on with its transition");
            int left = copy[0].sceneTicksLeft();
            h.assertTrue(left > 45 && left <= 52, "transition ticks left after the reload: " + left);
            CoreTests.eq(h, 0f, hitShare(copy[0], p[0], 0.02f), "damage during the reloaded transition");
        });
        clock.at(76, () -> {
            CoreTests.eq(h, BossScene.NONE, copy[0].scene(), "the transition is over");
            h.assertTrue(copy[0].ticksSinceStageChange() <= 5, "Stage Breaker counts from its end, " + copy[0].ticksSinceStageChange());
            CoreTests.cleanUp(h, copy[0], p[0]);
            h.succeed();
        });
    }

    /**
     * A minor boss (the Ender Colossus's guards) plays no scenes: no intro, the plain 30-tick transition and 80-tick
     * death. The flag is saved.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "boss_scenes")
    public static void minorBossPlaysNoScenes(GameTestHelper h) {
        ServerPlayer[] p = new ServerPlayer[1];
        CelestialBoss boss = bossWithTarget(h, p, false);
        boss.setMinorBoss(true);
        int[] inTransition = {0};
        h.onEachTick(() -> {
            if (boss.inTransition()) inTransition[0]++;
        });
        h.runAfterDelay(3, () -> {
            CoreTests.eq(h, BossScene.NONE, boss.scene(), "no intro for a minor boss");
            h.assertTrue(boss.saveWithoutId(new CompoundTag()).getBoolean("MinorBoss"), "the flag is saved");
            boss.setHealth(boss.getMaxHealth() * 0.6f);
        });
        h.runAfterDelay(40, () -> {
            CoreTests.eq(h, BossScene.NONE, boss.scene(), "the transition is over");
            CoreTests.eq(h, CelestialBoss.TRANSITION_TICKS_PLAIN, inTransition[0], "ticks in a minor boss's transition");
            boss.hurt(h.getLevel().damageSources().genericKill(), Float.MAX_VALUE);
        });
        h.runAfterDelay(41, () -> h.assertTrue(boss.sceneTicksLeft() <= CelestialBoss.DEATH_TICKS_PLAIN, "a short death scene"));
        h.runAfterDelay(114, () -> h.assertFalse(boss.isRemoved(), "still dying 74 ticks after its death"));
        h.runAfterDelay(125, () -> {
            h.assertTrue(boss.isRemoved(), "removed 80 ticks after its death");
            h.getLevel().getServer().getPlayerList().remove(p[0]);
            h.succeed();
        });
    }

    /**
     * When every player around has defeated the boss before, its intro is short (40 ticks). In a batch of its own: every
     * player within 64 blocks counts, also mock players earlier tests left here; they are made veterans until the boss
     * has decided, then put back.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 140, batch = "boss_intro_veteran")
    public static void shortIntroForVeterans(GameTestHelper h) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        p.moveTo(h.absoluteVec(new Vec3(8, 1, 4)));
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "frost_titan");
        Vec3 at = h.absoluteVec(new Vec3(8.5, 1, 11.5));
        Map<ServerPlayer, Progress> before = new HashMap<>();
        for (ServerPlayer other : h.getLevel().getEntitiesOfClass(ServerPlayer.class, new AABB(at, at).inflate(80))) {
            Progress old = Progress.get(other);
            before.put(other, old);
            List<ResourceLocation> kills = new ArrayList<>(old.kills());
            if (!kills.contains(id)) kills.add(id);
            other.setData(Progress.TYPE, new Progress(kills));
        }
        CelestialBoss boss = h.spawn(Titans.FROST_TITAN.get(), new BlockPos(8, 1, 11));
        BossClock clock = BossClock.of(h, boss);
        clock.at(3, () -> {
            before.forEach((pl, old) -> {
                if (pl != p) pl.setData(Progress.TYPE, old);
            });
            CoreTests.eq(h, BossScene.INTRO, boss.scene(), "veterans still see an intro");
            h.assertTrue(boss.sceneTicksLeft() <= CelestialBoss.INTRO_TICKS_SEEN, "a short intro: " + boss.sceneTicksLeft() + " ticks left");
            CoreTests.eq(h, CelestialBoss.INTRO_TICKS_SEEN, boss.sceneLength(), "synced length of the veterans' intro");
        });
        clock.at(45, () -> {
            CoreTests.eq(h, BossScene.NONE, boss.scene(), "the short intro is over");
            CoreTests.cleanUp(h, boss, p);
            h.succeed();
        });
    }

    /**
     * Auras and ambient hazards (passiveTick) wait during a scene: the Void Sovereign's darkness aura of its third stage
     * reaches no one during the stage change, and does right after it. (A survival player: the mock player counts as
     * creative, and auras skip creative players.)
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 260, batch = "boss_scenes")
    public static void passiveTickPausedInScenes(GameTestHelper h) {
        ServerPlayer p = survivalPlayer(h, new Vec3(8, 1, 4));
        CelestialBoss boss = h.spawn(Abyss.VOID_SOVEREIGN.get(), new BlockPos(8, 1, 11));
        BossClock clock = BossClock.of(h, boss);
        boss.skipIntro();
        List<Long> darkDuring = new ArrayList<>();
        boolean[] darkAfter = {false};
        clock.at(1, () -> {
            for (BossAttack a : boss.moveset()) boss.setCooldown(a, 10_000);
        });
        h.onEachTick(() -> {
            p.setHealth(p.getMaxHealth());
            boolean dark = p.hasEffect(MobEffects.DARKNESS);
            if (boss.inTransition() && dark) darkDuring.add(clock.tick());
            if (!boss.inScene() && boss.phase() == 2 && dark) darkAfter[0] = true;
            p.removeEffect(MobEffects.DARKNESS); // only a fresh one counts
        });
        clock.at(2, () -> boss.setHealth(boss.getMaxHealth() * 0.2f));
        clock.at(4, () -> h.assertTrue(boss.phase() == 2 && boss.inTransition(), "the third stage begins with its transition"));
        clock.at(130, () -> {
            CoreTests.eq(h, List.of(), darkDuring, "ticks the aura reached the player during the transition");
            h.assertTrue(darkAfter[0], "the aura works after the transition");
            CoreTests.cleanUp(h, boss, p);
            h.succeed();
        });
    }

    /**
     * A boss's blink snaps on the client, nothing else does: vanilla spreads a move over 3 client ticks, a streak across 10
     * to 30 blocks for a teleport, but a boss sends its position only every 3 ticks, so a fast move it really makes (the
     * Storm Titan's dash, 3 blocks a tick; the Tide's lunge; a long fall) arrives as jumps of 4 to 9 blocks that must
     * still glide. {@code CelestialBoss.snapsOnLerp} decides by the {@code BLINK_EVENT} flag alone: with it, any real move
     * snaps (a packet that only turns it keeps the flag); without it, none does, however long. A teleport announces
     * itself ({@code blinkCount}): {@code teleportNear} (the hiding and anti-cheese blink) and {@code teleportTo} itself.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 20, batch = "boss_snap")
    public static void onlyBlinksSnapOnTheClient(GameTestHelper h) {
        Vec3 at = new Vec3(100, 64, -40);
        h.assertFalse(CelestialBoss.snapsOnLerp(false, at, at.add(9, 0, 0)), "a dash's 9-block packet glides");
        h.assertFalse(CelestialBoss.snapsOnLerp(false, at, at.add(0, -12, 0)), "a long fall glides");
        h.assertFalse(CelestialBoss.snapsOnLerp(false, at, at.add(30, 0, 0)), "without the flag nothing snaps, however far");
        h.assertTrue(CelestialBoss.snapsOnLerp(true, at, at.add(12, 0, 0)), "a blink snaps");
        h.assertTrue(CelestialBoss.snapsOnLerp(true, at, at.add(0.3, 0, 0.2)), "a short blink snaps too");
        h.assertFalse(CelestialBoss.snapsOnLerp(true, at, at), "a packet with only a turn waits for the move");
        CelestialBoss boss = h.spawn(Titans.FROST_TITAN.get(), new BlockPos(8, 2, 12));
        boss.setNoAi(true);
        boss.skipIntro();
        Pig pig = h.spawn(EntityType.PIG, new Vec3(8.5, 2, 4.5));
        pig.setNoAi(true);
        CoreTests.eq(h, 0, boss.blinkCount(), "blinks of a boss just spawned");
        h.assertTrue(boss.teleportNear(pig), "it teleports next to the pig");
        CoreTests.eq(h, 1, boss.blinkCount(), "blinks after the teleport next to the pig");
        Vec3 back = h.absoluteVec(new Vec3(8.5, 2, 12.5));
        boss.teleportTo(back.x, back.y, back.z);
        CoreTests.eq(h, 2, boss.blinkCount(), "blinks after a plain teleport");
        boss.teleportTo(boss.getX(), boss.getY(), boss.getZ());
        CoreTests.eq(h, 2, boss.blinkCount(), "blinks after a teleport to where it stands (none: no move would come)");
        boss.discard();
        pig.discard();
        h.succeed();
    }

    /**
     * The client's blink flag, step by step ({@code CelestialBoss.blinkLerp}, what {@code lerpTo} does with it): the move
     * it announced uses it up (snaps, flag gone), a packet with only a new turn keeps it for the move to come, and it
     * holds for {@code BLINK_WAIT} ticks: a lerp after that drops it and glides. Without a flag nothing snaps. And the
     * server announces only a teleport that goes somewhere ({@code blinkMoves}): one to where the boss stands would send
     * no move, and its flag would snap the next real move instead.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 20, batch = "boss_snap")
    public static void blinkFlagIsUsedUpKeptOrDropped(GameTestHelper h) {
        Vec3 at = new Vec3(100, 64, -40), there = at.add(12, 0, 0);
        int came = 500, wait = CelestialBoss.BLINK_WAIT;
        CelestialBoss.BlinkLerp none = CelestialBoss.blinkLerp(-1, came, at, there);
        h.assertTrue(!none.snaps() && none.blinkAt() == -1, "no flag: the move glides, " + none);
        CelestialBoss.BlinkLerp move = CelestialBoss.blinkLerp(came, came + 2, at, there);
        h.assertTrue(move.snaps() && move.blinkAt() == -1, "the announced move snaps and uses the flag up, " + move);
        CelestialBoss.BlinkLerp turn = CelestialBoss.blinkLerp(came, came + 1, at, at);
        h.assertTrue(!turn.snaps() && turn.blinkAt() == came, "a packet with only a turn keeps the flag, " + turn);
        CelestialBoss.BlinkLerp after = CelestialBoss.blinkLerp(turn.blinkAt(), came + 3, at, there);
        h.assertTrue(after.snaps() && after.blinkAt() == -1, "the move after the turn snaps, " + after);
        CelestialBoss.BlinkLerp last = CelestialBoss.blinkLerp(came, came + wait, at, there);
        h.assertTrue(last.snaps(), "the flag still holds " + wait + " ticks on, " + last);
        CelestialBoss.BlinkLerp late = CelestialBoss.blinkLerp(came, came + wait + 1, at, there);
        h.assertTrue(!late.snaps() && late.blinkAt() == -1, "past its wait the flag is dropped and the move glides, " + late);
        CelestialBoss.BlinkLerp lateTurn = CelestialBoss.blinkLerp(came, came + wait + 1, at, at);
        h.assertTrue(!lateTurn.snaps() && lateTurn.blinkAt() == -1, "a turn past its wait drops it too, " + lateTurn);
        h.assertFalse(CelestialBoss.blinkMoves(at, at), "a teleport to where it stands is no blink");
        h.assertFalse(CelestialBoss.blinkMoves(at, at.add(0.002, 0, 0)), "nor one by less than vanilla's smallest sent move");
        h.assertTrue(CelestialBoss.blinkMoves(at, at.add(0.01, 0, 0)), "a short real move is one");
        h.assertTrue(CelestialBoss.blinkMoves(at, there), "a long one is");
        h.succeed();
    }

    /**
     * A staggered boss's own auras and ambient attacks pause ({@code auraTick} is not called), while what it placed in
     * the arena works on ({@code passiveTick} runs every tick of the stagger); the auras come back as it ends. A
     * {@link TestBoss}, staggered once both hooks have run a few times: timed by its own ticks, not the test's (a boss
     * can start ticking late).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "boss_scenes")
    public static void aurasPauseWhileStaggered(GameTestHelper h) {
        TestBoss boss = new TestBoss(h.getLevel());
        Vec3 at = h.absoluteVec(Vec3.atBottomCenterOf(new BlockPos(8, 1, 11)));
        boss.moveTo(at.x, at.y, at.z, 0, 0);
        boss.skipIntro();
        h.getLevel().addFreshEntity(boss);
        int[] state = {0}; // 0 before the stagger, 1 in it, 2 after it
        int[] passiveIn = {0}, auraIn = {0}, auraAfter = {0}, last = {0, 0};
        h.onEachTick(() -> {
            int dp = boss.passiveTicks - last[0], da = boss.auraTicks - last[1];
            last[0] = boss.passiveTicks;
            last[1] = boss.auraTicks;
            if (boss.isStaggered()) {
                state[0] = 1;
                passiveIn[0] += dp;
                auraIn[0] += da;
            } else if (state[0] >= 1) {
                state[0] = 2;
                auraAfter[0] += da;
            } else if (boss.passiveTicks > 5 && boss.auraTicks > 5) {
                boss.staggerForTest();
            }
        });
        h.succeedWhen(() -> {
            h.assertTrue(state[0] == 2 && auraAfter[0] >= 3, "the stagger came and went, and the auras came back");
            CoreTests.eq(h, 0, auraIn[0], "aura ticks while staggered");
            h.assertTrue(passiveIn[0] >= CelestialBoss.STAGGER_TICKS - 1, "passive ticks while staggered: " + passiveIn[0]);
            boss.discard();
        });
    }

    /**
     * {@link TestBoss} borrows the Frost Titan's entity type, so saved with a chunk it would load again as a real Frost
     * Titan: it is never saved (a chunk that unloads with it, a test that fails before its discard, leave nothing).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 20, batch = "boss_scenes")
    public static void testBossIsNeverSaved(GameTestHelper h) {
        TestBoss boss = new TestBoss(h.getLevel());
        h.assertFalse(boss.shouldBeSaved(), "a test boss is saved");
        h.succeed();
    }

    /**
     * A stage change deals no damage (spec 1.6): nothing the boss itself does during its TRANSITION hurts a survival
     * player beside it. Its attacks are kept on cooldown, so only its stage change (the shockwave, onPhaseChange) could;
     * minions it calls fight on their own. The Ender Colossus's guards are minor bosses (no scenes of their own).
     */
    private static void transitionHarmless(GameTestHelper h, EntityType<? extends CelestialBoss> type) {
        h.getLevel().getServer().setDifficulty(net.minecraft.world.Difficulty.NORMAL, true);
        // 5.5 blocks from the boss: inside the reach its stage-change bursts had before (7 to 9 blocks).
        ServerPlayer p = survivalPlayer(h, new Vec3(8, 1, 6));
        CelestialBoss boss = h.spawn(type, new BlockPos(8, 1, 11));
        boss.skipIntro();
        List<String> hits = new ArrayList<>();
        int[] inTransition = {0};
        h.runAfterDelay(1, () -> {
            for (BossAttack a : boss.moveset()) boss.setCooldown(a, 10_000);
        });
        h.onEachTick(() -> {
            if (boss.inTransition()) {
                inTransition[0]++;
                DamageSource last = p.getLastDamageSource();
                if (last != null && last.getEntity() == boss) hits.add(last.getMsgId() + " at tick " + h.getTick());
            }
            // Kept alive and open to every hit (no damage immunity after one), without taking damage.
            p.setHealth(p.getMaxHealth());
            p.invulnerableTime = 0;
            p.clearFire();
            p.setTicksFrozen(0);
            p.removeAllEffects();
            p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 40, 4, false, false));
        });
        // New players cannot be hurt for their first 60 ticks: the stage change comes after that.
        h.runAfterDelay(65, () -> boss.setHealth(boss.getMaxHealth() * 0.6f));
        h.runAfterDelay(65 + CelestialBoss.TRANSITION_TICKS + 5, () -> {
            CoreTests.eq(h, CelestialBoss.TRANSITION_TICKS, inTransition[0], "ticks in the transition");
            CoreTests.eq(h, List.of(), hits, "damage the boss dealt during its stage change");
            if (boss instanceof com.celestialascent.empire.EnderColossus) {
                List<CelestialBoss> guards = h.getLevel().getEntitiesOfClass(com.celestialascent.empire.SentinelConstruct.class,
                        boss.getBoundingBox().inflate(12), g -> g != boss).stream().map(g -> (CelestialBoss) g).toList();
                h.assertFalse(guards.isEmpty(), "the Colossus called its guards");
                for (CelestialBoss guard : guards) {
                    h.assertTrue(guard.minorBoss(), "a guard the Colossus called is a minor boss");
                    guard.discard();
                }
            }
            for (var e : h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.monster.Drowned.class, boss.getBoundingBox().inflate(12))) e.discard();
            CoreTests.cleanUp(h, boss, p);
            h.succeed();
        });
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "boss_transitions") public static void frostStageChangeHarmless(GameTestHelper h) { transitionHarmless(h, Titans.FROST_TITAN.get()); }
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "boss_transitions") public static void tideStageChangeHarmless(GameTestHelper h) { transitionHarmless(h, Titans.TIDE_TITAN.get()); }
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "boss_transitions") public static void stormStageChangeHarmless(GameTestHelper h) { transitionHarmless(h, Titans.STORM_TITAN.get()); }
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "boss_transitions") public static void magmaStageChangeHarmless(GameTestHelper h) { transitionHarmless(h, Titans.MAGMA_TITAN.get()); }
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "boss_transitions") public static void sentinelStageChangeHarmless(GameTestHelper h) { transitionHarmless(h, Empire.SENTINEL.get()); }
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "boss_transitions") public static void colossusStageChangeHarmless(GameTestHelper h) { transitionHarmless(h, Empire.COLOSSUS.get()); }
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "boss_transitions") public static void seraphStageChangeHarmless(GameTestHelper h) { transitionHarmless(h, Stars.SERAPH.get()); }
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "boss_transitions") public static void leviathanStageChangeHarmless(GameTestHelper h) { transitionHarmless(h, Stars.LEVIATHAN.get()); }
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "boss_transitions") public static void heraldStageChangeHarmless(GameTestHelper h) { transitionHarmless(h, Stars.HERALD.get()); }
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "boss_transitions") public static void sovereignStageChangeHarmless(GameTestHelper h) { transitionHarmless(h, Abyss.VOID_SOVEREIGN.get()); }

    /**
     * {@code strike} tells whether the hit landed (moves that hit each target once mark it struck only then): false for a
     * new player's spawn invulnerability, for a hit no stronger than one within the target's damage immunity (10 ticks),
     * and for an ally; true for a hit on a player open to it, for a stronger hit within the immunity (it lands for the
     * difference), and for any hit once the immunity is over. A hit a shield blocks counts as landed (true, no health
     * taken), so a move does not try it again at the cost of more shield durability; a new player raising a shield is
     * still not hit (false): spawn invulnerability stops the hit before the shield. In a batch of its own: a survival
     * player near other tests' bosses would change what they count.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 120, batch = "boss_strike")
    public static void strikeTellsWhetherTheHitLanded(GameTestHelper h) {
        h.getLevel().getServer().setDifficulty(net.minecraft.world.Difficulty.NORMAL, true); // peaceful cancels mob damage to players
        ServerPlayer p = survivalPlayer(h, new Vec3(4, 1, 4));
        // Without AI, so only the test's strikes hit the player. spawnWithNoFreeWill keeps the target selector: about one
        // run in five the titan took the player as its target on its first tick and attacked it, and a frost breath hit
        // just as the immunity ended (tick 75 to 77) started a new one, which swallowed the weaker hit at tick 77.
        CelestialBoss boss = h.spawn(Titans.FROST_TITAN.get(), new BlockPos(8, 1, 11));
        boss.setNoAi(true);
        boss.skipIntro();
        h.runAfterDelay(1, () -> {
            h.assertFalse(boss.strike(p, 2), "a hit on a new player (spawn invulnerability)");
            h.assertFalse(boss.strike(boss, 2), "a hit on an ally (itself)");
            raiseShield(h, p, boss);
            h.assertFalse(boss.strike(p, 3), "a hit on a new player blocking with a shield (spawn invulnerability)");
            CoreTests.eq(h, 0, p.getOffhandItem().getDamageValue(), "shield damage when spawn invulnerability stopped the hit");
            p.stopUsingItem();
        });
        // New players cannot be hurt for their first 60 ticks.
        h.runAfterDelay(65, () -> {
            p.setHealth(p.getMaxHealth());
            p.invulnerableTime = 0;
            h.assertTrue(boss.strike(p, 3), "a hit on a player open to it");
            p.setHealth(p.getMaxHealth());
            h.assertFalse(boss.strike(p, 2), "a weaker hit within the damage immunity");
            h.assertFalse(boss.strike(p, 3), "an equal hit within the damage immunity");
            CoreTests.eq(h, p.getMaxHealth(), p.getHealth(), "health after the swallowed hits");
            h.assertTrue(boss.strike(p, 4), "a stronger hit within the damage immunity (it lands for the difference)");
            h.assertTrue(p.getHealth() < p.getMaxHealth(), "the stronger hit took health");
            p.setHealth(p.getMaxHealth());
        });
        // The immunity lasts while invulnerableTime (20 after a fresh hit, one less each tick) is above 10.
        h.runAfterDelay(65 + 12, () -> {
            CoreTests.eq(h, 20 - 12, p.invulnerableTime, "the player's immunity counter 12 ticks after the hit (no other hit since)");
            h.assertTrue(boss.strike(p, 2), "a weaker hit once the immunity is over");
        });
        h.runAfterDelay(65 + 12 + 12, () -> {
            raiseShield(h, p, boss);
            p.setHealth(p.getMaxHealth());
            h.assertTrue(boss.strike(p, 3), "a hit blocked by a shield (it counts as landed)");
            CoreTests.eq(h, p.getMaxHealth(), p.getHealth(), "health after the blocked hit");
            h.assertTrue(p.getOffhandItem().getDamageValue() > 0, "the shield took the blocked hit");
            CoreTests.cleanUp(h, boss, p);
            h.succeed();
        });
    }

    /**
     * A hazard ({@code strikeHazard}, {@link com.celestialascent.boss.BossHazardDamage}) passes a raised shield facing the
     * boss and knocks nobody back; a blow ({@code strike}) is still blocked by that shield and knocks back away from the
     * boss. The hazard is the boss's: its source's entity, the type's death message, scaled like the blow. In a batch of
     * its own: survival players near other tests' bosses would change what they count.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 120, batch = "boss_strike_hazard")
    public static void hazardPassesAShieldWithoutKnockback(GameTestHelper h) {
        h.getLevel().getServer().setDifficulty(net.minecraft.world.Difficulty.NORMAL, true);
        ServerPlayer shielded = survivalPlayer(h, new Vec3(4, 1, 4)), open = survivalPlayer(h, new Vec3(12, 1, 4));
        CelestialBoss boss = h.spawn(Titans.FROST_TITAN.get(), new BlockPos(8, 1, 11));
        boss.setNoAi(true);
        boss.skipIntro();
        float scaled = (float) (3 * ModConfig.BOSS_DAMAGE_MULT.get());
        // New players cannot be hurt for their first 60 ticks.
        h.runAfterDelay(65, () -> {
            raiseShield(h, shielded, boss);
            for (ServerPlayer p : List.of(shielded, open)) {
                p.setHealth(p.getMaxHealth());
                p.invulnerableTime = 0;
                p.setDeltaMovement(Vec3.ZERO);
            }
            h.assertTrue(boss.strikeHazard(shielded, 3), "the hazard landed on the shielded player");
            near(h, shielded.getMaxHealth() - scaled, shielded.getHealth(), "health after the hazard (the shield blocked nothing)");
            CoreTests.eq(h, 0, shielded.getOffhandItem().getDamageValue(), "shield damage from the hazard");
            CoreTests.eq(h, Vec3.ZERO, shielded.getDeltaMovement(), "the hazard's knockback on the shielded player");
            DamageSource src = shielded.getLastDamageSource();
            h.assertTrue(src != null && src.is(com.celestialascent.boss.BossHazardDamage.TYPE) && src.getEntity() == boss
                    && src.getDirectEntity() == boss, "the boss's hazard: " + src);
            CoreTests.eq(h, "death.attack.celestialascent.boss_hazard",
                    ((TranslatableContents) src.getLocalizedDeathMessage(shielded).getContents()).getKey(), "its death message");
            h.assertTrue(boss.strikeHazard(open, 3), "the hazard landed on the open player");
            CoreTests.eq(h, Vec3.ZERO, open.getDeltaMovement(), "the hazard's knockback on the open player");
        });
        // A blow, once the hazard's damage immunity is over: blocked by the shield, knocking back away from the boss.
        h.runAfterDelay(65 + 12, () -> {
            for (ServerPlayer p : List.of(shielded, open)) {
                p.setHealth(p.getMaxHealth());
                p.setDeltaMovement(Vec3.ZERO);
            }
            h.assertTrue(shielded.isBlocking(), "the shield is still raised");
            h.assertTrue(boss.strike(shielded, 3), "the blow counts as landed (blocked)");
            CoreTests.eq(h, shielded.getMaxHealth(), shielded.getHealth(), "health after the blocked blow");
            h.assertTrue(shielded.getOffhandItem().getDamageValue() > 0, "the shield took the blow");
            h.assertTrue(boss.strike(open, 3), "the blow landed on the open player");
            near(h, open.getMaxHealth() - scaled, open.getHealth(), "health after the blow (scaled as the hazard)");
            Vec3 away = open.position().subtract(boss.position());
            Vec3 v = open.getDeltaMovement();
            h.assertTrue(v.x * away.x + v.z * away.z > 0.05, "the blow knocked the open player away from the boss: " + v);
            CoreTests.cleanUp(h, boss, shielded);
            CoreTests.cleanUp(h, boss, open);
            h.succeed();
        });
    }

    /**
     * Raises a shield in the test player's off hand, facing that entity, until it blocks: a raised shield blocks after 5
     * ticks of use. A real player's connection ticks that use every tick ({@code doTick}); the test player's connection
     * is never ticked, so this ticks it.
     */
    static void raiseShield(GameTestHelper h, ServerPlayer p, Entity facing) {
        p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.SHIELD));
        p.startUsingItem(InteractionHand.OFF_HAND);
        for (int i = 0; i < 5; i++) p.doTick();
        p.lookAt(EntityAnchorArgument.Anchor.FEET, facing.position());
        h.assertTrue(p.isBlocking(), "the player blocks with its shield");
    }

    /**
     * A player that really plays in survival, at a position on the test floor. The GameTest mock player always reports
     * creative, which auras and other player-only effects skip.
     */
    static ServerPlayer survivalPlayer(GameTestHelper h, Vec3 relative) {
        var server = h.getLevel().getServer();
        CommonListenerCookie cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), "test-survival-player"), false);
        ServerPlayer p = new ServerPlayer(server, h.getLevel(), cookie.gameProfile(), cookie.clientInformation());
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        server.getPlayerList().placeNewPlayer(connection, p, cookie);
        p.setGameMode(GameType.SURVIVAL);
        p.moveTo(h.absoluteVec(relative));
        return p;
    }

    /**
     * Ends a fresh test player's spawn protection now: a ServerPlayer refuses every hit that does not bypass
     * invulnerability for its first 60 ticks (ServerPlayer.spawnInvulnerableTime, counted down by ServerPlayer.tick, which
     * the level runs once a tick; LANE-GUIDE §8), so a test that hurts one at once runs those ticks here first. That tick
     * is the light one (game mode, container sync, criteria; it also counts the hurt cooldown down): it fires no
     * PlayerTickEvent and moves nothing.
     */
    static void hurtable(ServerPlayer p) {
        for (int i = 0; i <= 60; i++) p.tick();
    }

    /** Whether a test player was sent a system message with that translation key (its connection keeps every packet). */
    static boolean received(ServerPlayer p, String key) {
        if (!(p.connection.getConnection().channel() instanceof EmbeddedChannel channel)) return false;
        for (Object o : channel.outboundMessages()) {
            if (o instanceof ClientboundSystemChatPacket chat && chat.content().getContents() instanceof TranslatableContents t
                    && t.getKey().equals(key)) return true;
        }
        return false;
    }

    /** The config before scenesOffSkipsIntro changed it, or null. */
    private static Boolean scenesBefore;

    /** After the scenes-off batch, however its test ended (a timeout too): the config is back as it was. */
    @AfterBatch(batch = "boss_scenes_off")
    public static void restoreScenes(ServerLevel level) {
        if (scenesBefore != null) ModConfig.CINEMATIC_SCENES.set(scenesBefore);
        scenesBefore = null;
    }

    /** Runs a check of a test that changed the config, putting the config back if the check fails. */
    private static void restoring(Runnable restore, Runnable check) {
        try {
            check.run();
        } catch (RuntimeException e) {
            restore.run();
            throw e;
        }
    }

    private static void assertThrows(GameTestHelper h, Class<? extends RuntimeException> type, Runnable r, String what) {
        try {
            r.run();
        } catch (RuntimeException e) {
            if (type.isInstance(e)) return;
            h.fail(what + ": expected " + type.getSimpleName() + " but got " + e);
        }
        h.fail(what + ": expected " + type.getSimpleName() + " but nothing was thrown");
    }

    @GameTest(template = CoreTests.FLOOR)
    public static void attackFlagsAndVariants(GameTestHelper h) {
        BossAttack plain = BossAttack.of("slam");
        h.assertFalse(plain.isGapCloser(), "plain attack is no gap closer");
        h.assertFalse(plain.isAntiAir(), "plain attack is no anti-air move");
        CoreTests.eq(h, "slam", plain.baseId(), "base id of a base attack");

        BossAttack variant = BossAttack.of("slam_triple").variantOf("slam").gapCloser().antiAir();
        h.assertTrue(variant.isGapCloser(), "gap closer flag");
        h.assertTrue(variant.isAntiAir(), "anti-air flag");
        CoreTests.eq(h, "slam", variant.baseId(), "base id of a variant");
        h.succeed();
    }

    /**
     * A warning zone fills over its life, removes itself when it is full and is never written to disk: a telegraph
     * must not outlive its attack or come back with a reloaded chunk.
     */
    @GameTest(template = CoreTests.FLOOR)
    public static void warningZoneExpires(GameTestHelper h) {
        Telegraph t = Telegraph.circle(h.absoluteVec(new Vec3(2.5, 1, 2.5)), 2);
        WarningZone zone = Fx.warn(h.getLevel(), t, 20, CelestialBoss.accentColor("frost_titan"));
        h.assertFalse(zone.shouldBeSaved(), "a warning zone is never saved");
        h.assertFalse(zone.save(new CompoundTag()), "a warning zone writes no save data");
        CoreTests.eq(h, 20, zone.life(), "life");
        CoreTests.eq(h, 0x7FE6F5, zone.color(), "colour (frost accent)");
        CoreTests.eq(h, t.reach(), zone.reach(), "zone reach = telegraph reach");
        h.runAtTickTime(10, () -> {
            h.assertTrue(zone.isAlive(), "zone alive halfway through its life");
            h.assertFalse(zone.shouldBeSaved(), "a live warning zone is never saved");
            float fill = zone.fill(0);
            h.assertTrue(fill > 0.3f && fill < 0.7f, "zone about half full halfway through its life, was " + fill);
        });
        h.runAtTickTime(25, () -> {
            h.assertTrue(zone.isRemoved(), "zone removed after its life");
            CoreTests.eq(h, Entity.RemovalReason.DISCARDED, zone.getRemovalReason(), "removal reason");
            h.assertTrue(h.getLevel().getEntity(zone.getId()) == null, "zone gone from the level");
            h.succeed();
        });
    }

    /**
     * Telegraph.moving(): a steady zone drawn at full strength from its first tick to its last (sweeping walls and
     * rings). It is steady too, survives the copies (grown, facing, sanitized), and steady() / moving() replace each
     * other, the last one wins.
     */
    @GameTest(template = CoreTests.FLOOR)
    public static void telegraphMovingModifier(GameTestHelper h) {
        Vec3 o = new Vec3(10, 64, 10);
        Telegraph plain = Telegraph.ring(o, 2, 3), steady = plain.steady(), moving = plain.moving();
        h.assertFalse(plain.isMoving() || plain.isSteady(), "a plain zone is neither steady nor moving");
        h.assertTrue(steady.isSteady() && !steady.isMoving(), "steady() is not moving");
        h.assertTrue(moving.isMoving() && moving.isSteady(), "moving() is steady and moving");
        h.assertTrue(moving.grown(1).isMoving() && moving.facing(30).isMoving() && moving.sanitized().isMoving(), "the copies keep it");
        h.assertTrue(Telegraph.ring(o, 3, 3).moving().sanitized().isMoving(), "a fixed zone keeps it");
        h.assertTrue(moving.steady().isSteady() && !moving.steady().isMoving(), "steady() after moving(): a lingering hazard");
        h.assertTrue(steady.moving().isMoving(), "moving() after steady()");
        h.assertTrue(moving.toString().contains("moving"), "toString names it: " + moving);
        CoreTests.eq(h, plain.size(), moving.size(), "same area");
        h.succeed();
    }

    /**
     * A moving zone keeps its flag from the Telegraph through the WarningZone to the client: the entity data a client
     * gets with the zone (its non-default values, applied to a fresh zone as the client does) says moving and steady,
     * and carries the server tick it was made on. Plain and steady zones stay as they were.
     */
    @GameTest(template = CoreTests.FLOOR)
    public static void movingZoneFlagIsSynced(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        Vec3 at = h.absoluteVec(new Vec3(2.5, 2, 2.5));
        int color = CelestialBoss.accentColor("storm_titan");
        WarningZone moving = Fx.warn(level, Telegraph.ring(at, 1.5, 2.5).moving(), 4, color);
        WarningZone steady = Fx.warn(level, Telegraph.ring(at, 1.5, 2.5).steady(), 4, color);
        WarningZone plain = Fx.warn(level, Telegraph.ring(at, 1.5, 2.5), 4, color);
        h.assertTrue(moving.isMoving() && moving.isSteady(), "the zone is moving and steady");
        h.assertTrue(moving.telegraph().isMoving(), "its telegraph is moving");
        CoreTests.eq(h, 1f, moving.fill(0), "a moving zone is full from its first tick");
        CoreTests.eq(h, (int) level.getGameTime(), moving.born(), "made on this server tick");
        h.assertFalse(steady.isMoving() || plain.isMoving(), "steady and plain zones are not moving");
        WarningZone client = synced(level, moving);
        h.assertTrue(client.isMoving() && client.isSteady(), "the client's copy is moving and steady");
        CoreTests.eq(h, moving.born(), client.born(), "the client's copy knows the tick it was made on");
        CoreTests.eq(h, 4, client.life(), "the client's copy has its life");
        h.assertTrue(synced(level, steady).isSteady() && !synced(level, steady).isMoving(), "a steady zone's copy is not moving");
        h.assertFalse(synced(level, plain).isSteady() || synced(level, plain).isMoving(), "a plain zone's copy is neither");
        h.succeed();
    }

    /** A fresh zone with the entity data a client gets when it starts tracking {@code zone}. */
    static WarningZone synced(ServerLevel level, WarningZone zone) {
        WarningZone copy = new WarningZone(com.celestialascent.core.CAReg.WARNING_ZONE.get(), level);
        List<net.minecraft.network.syncher.SynchedEntityData.DataValue<?>> values = zone.getEntityData().getNonDefaultValues();
        if (values != null) copy.getEntityData().assignValues(values);
        return copy;
    }

    /**
     * Consecutive moving zones hand over: a newer moving zone of the same shape and colour nearby, made in the older
     * one's last tick or later, takes over (the renderer then draws only the newer one), so a zone re-made every 3
     * ticks that lives 4 never shows twice. A zone made in the same tick (another part of the sweep), one made earlier
     * in the older one's life, another shape or colour, a far one, or a zone that is not moving does not.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 30)
    public static void movingZonesHandOver(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        Vec3 at = h.absoluteVec(new Vec3(4.5, 2, 4.5));
        int color = CelestialBoss.accentColor("storm_titan"), other = CelestialBoss.accentColor("frost_titan");
        WarningZone[] z = new WarningZone[10];
        h.runAtTickTime(1, () -> {
            z[0] = Fx.warn(level, Telegraph.ring(at, 2, 3).moving(), 4, color);                  // A: the sweep, life 4
            z[1] = Fx.warn(level, Telegraph.ring(at, 4, 4.5).moving(), 4, color);                // its sibling, same tick
            z[2] = Fx.warn(level, Telegraph.ring(at, 2, 3).steady(), 4, color);                  // a steady zone
        });
        h.runAtTickTime(3, () -> {
            z[3] = Fx.warn(level, Telegraph.ring(at, 1.8, 2.8).moving(), 4, color);              // 2 ticks later: early
            h.assertFalse(z[0].handedOver(), "nothing took over yet");
        });
        h.runAtTickTime(4, () -> {
            CoreTests.eq(h, 3, (int) level.getGameTime() - z[0].born(), "A was made 3 ticks ago");
            h.assertTrue(z[0].isAlive(), "A lives its last tick");
            z[4] = Fx.warn(level, Telegraph.ring(at, 1.6, 2.6).moving(), 4, color);              // B: the next one
            z[5] = Fx.warn(level, Telegraph.circle(at, 2).moving(), 4, color);                   // another shape
            z[6] = Fx.warn(level, Telegraph.ring(at, 1.6, 2.6).moving(), 4, other);              // another colour
            z[7] = Fx.warn(level, Telegraph.ring(at.add(12, 0, 0), 1.6, 2.6).moving(), 4, color); // too far
            z[8] = Fx.warn(level, Telegraph.ring(at, 1.6, 2.6).steady(), 4, color);              // not moving
            WarningZone a = z[0], b = z[4];
            h.assertTrue(b.takesOverFrom(a), "the next zone takes over");
            h.assertFalse(a.takesOverFrom(b), "an older zone never takes over");
            h.assertFalse(z[1].takesOverFrom(a) || a.takesOverFrom(z[1]), "zones of the same tick do not");
            h.assertFalse(z[3].takesOverFrom(a), "a zone made 2 ticks into a 4-tick life does not");
            h.assertFalse(z[5].takesOverFrom(a), "another shape does not");
            h.assertFalse(z[6].takesOverFrom(a), "another colour does not");
            h.assertFalse(z[7].takesOverFrom(a), "a far zone does not");
            h.assertFalse(z[8].takesOverFrom(z[2]) || z[8].takesOverFrom(a), "steady zones do not");
            h.assertFalse(b.takesOverFrom(z[2]), "a steady zone is never handed over");
            h.assertTrue(a.handedOver(), "A is handed over");
            h.assertTrue(z[1].handedOver(), "its sibling too (the whole sweep moved on)");
            h.assertFalse(z[2].handedOver(), "the steady zone is not");
            h.assertFalse(b.handedOver(), "the newest zone is not");
            h.assertFalse(z[3].handedOver(), "the early zone is not yet: B came 2 ticks into its life");
        });
        h.runAtTickTime(6, () -> {
            h.assertFalse(z[3].handedOver(), "the early zone is not handed over by B, made 2 ticks before its last tick");
            z[9] = Fx.warn(level, Telegraph.ring(at, 1.4, 2.4).moving(), 4, color); // in the early zone's last tick
            h.assertTrue(z[9].takesOverFrom(z[3]) && z[3].handedOver(), "the early zone is, once one comes in its last tick");
            h.assertFalse(z[4].handedOver(), "B is not: the new one came 2 ticks into its life");
            h.succeed();
        });
    }

    /**
     * A zone that cannot be shown: the strict constructor and (in development, where GameTests run) Fx.warn throw;
     * a production server draws the sanitized zone instead, which always passes the strict check.
     */
    @GameTest(template = CoreTests.FLOOR)
    public static void warningZoneArgumentsAreValidated(GameTestHelper h) {
        var level = h.getLevel();
        Vec3 at = h.absoluteVec(new Vec3(2.5, 1, 2.5));
        Vec3 dir = new Vec3(0, 0, 1);
        Telegraph circle = Telegraph.circle(at, 2);
        Telegraph[] bad = {Telegraph.square(at, dir, 0), Telegraph.line(at, at, 1), Telegraph.cone(at, dir, 30, 0),
                Telegraph.cone(at, dir, 120, 8), Telegraph.ring(at, 3, 3)};
        assertThrows(h, IllegalArgumentException.class, () -> new WarningZone(level, circle, 0, 0xFFFFFF), "life 0");
        for (Telegraph t : bad) {
            assertThrows(h, IllegalArgumentException.class, () -> new WarningZone(level, t, 10, 0xFFFFFF), "strict: " + t);
        }
        assertThrows(h, IllegalArgumentException.class, () -> Fx.warn(level, Telegraph.cone(at, dir, 120, 8), 10, 0xFFFFFF),
                "Fx.warn throws in development");
        assertThrows(h, IllegalArgumentException.class, () -> new WarningZone(level, Telegraph.cone(at, null, 30, 5), 10, 0xFFFFFF),
                "strict: a cone without direction");

        Telegraph cone = Telegraph.cone(at, dir, 120, 0).sanitized();
        CoreTests.eq(h, 90f, cone.size(), "sanitized cone angle");
        CoreTests.eq(h, 0.1f, cone.length(), "sanitized cone reach");
        Telegraph ring = Telegraph.ring(at, 3, 3).sanitized();
        CoreTests.eq(h, 2.95f, ring.length(), "sanitized ring inner radius");
        CoreTests.eq(h, 0f, Telegraph.ring(at, -1, 3).sanitized().length(), "negative inner radius");
        CoreTests.eq(h, 0.1f, Telegraph.line(at, at, 1).sanitized().length(), "sanitized line length");
        for (Telegraph t : bad) {
            if (t.size() > 0) h.assertTrue(t.sanitized().problem(1) == null, "sanitized " + t + " passes the strict check");
        }
        h.assertTrue(circle.problem(1) == null, "a valid zone has no problem");
        Telegraph[] broken = {Telegraph.circle(at, Double.NaN), Telegraph.circle(new Vec3(Double.NaN, at.y, at.z), 2),
                Telegraph.line(at, at.add(Double.POSITIVE_INFINITY, 0, 0), 1), Telegraph.circle(at, 70)};
        for (Telegraph t : broken) {
            assertThrows(h, IllegalArgumentException.class, () -> new WarningZone(level, t, 10, 0xFFFFFF), "strict: " + t);
        }
        h.assertFalse(broken[0].isFinite(), "a NaN size is not finite");
        Telegraph big = Telegraph.circle(at, 70).sanitized();
        h.assertTrue(big.reach() <= Telegraph.MAX_REACH && big.problem(1) == null, "a too big circle shrinks to the reach cap");
        Telegraph longLine = Telegraph.line(at, at.add(100, 0, 0), 2).sanitized();
        h.assertTrue(longLine.reach() <= Telegraph.MAX_REACH && longLine.problem(1) == null, "a too long line shrinks to the reach cap");
        Telegraph edgeRing = Telegraph.ring(at, 69.95, 70).sanitized();
        h.assertTrue(edgeRing.problem(1) == null, "a shrunk ring keeps a band");
        h.assertTrue(level.getEntitiesOfClass(WarningZone.class, AABB.ofSize(at, 8, 8, 8)).isEmpty(), "rejected zones are not spawned");
        h.succeed();
    }

    /** The hit test of every shape: inside, outside, on the rim, the ring's safe hole, turned shapes, height. */
    @GameTest(template = CoreTests.FLOOR)
    public static void telegraphContains(GameTestHelper h) {
        Vec3 o = new Vec3(10, 64, 10);
        Telegraph circle = Telegraph.circle(o, 2);
        in(h, circle, 11, 64, 10, true, "circle inside");
        in(h, circle, 12, 64, 10, true, "circle rim");
        in(h, circle, 12.01, 64, 10, false, "circle outside");
        in(h, circle, 10, 66.4, 10, true, "circle, 2.4 above");
        in(h, circle, 10, 66.6, 10, false, "circle, 2.6 above (higher than the zone can climb)");
        in(h, circle, 10, 61.1, 10, true, "circle, 2.9 below");
        in(h, circle, 10, 60.9, 10, false, "circle, 3.1 below");

        Telegraph ring = Telegraph.ring(o, 1, 3);
        in(h, ring, 10.5, 64, 10, false, "ring hole");
        in(h, ring, 11, 64, 10, true, "ring inner rim");
        in(h, ring, 12, 64, 10, true, "ring band");
        in(h, ring, 10, 64, 13, true, "ring outer rim");
        in(h, ring, 13.1, 64, 10, false, "ring outside");

        Telegraph south = Telegraph.line(o, o.add(0, 0, 5), 1);
        in(h, south, 10.9, 64, 14, true, "line inside");
        in(h, south, 10, 64, 15, true, "line end rim");
        in(h, south, 11.1, 64, 12, false, "line beside");
        in(h, south, 10, 64, 9.9, false, "line behind its origin");
        in(h, south, 10, 64, 15.1, false, "line past its end");
        Telegraph east = Telegraph.line(o, o.add(5, 0, 0), 1);
        in(h, east, 14, 64, 10.9, true, "east line inside");
        in(h, east, 14, 64, 11.1, false, "east line beside");
        in(h, east, 10, 64, 14, false, "east line, where a south line would be");

        Telegraph cone = Telegraph.cone(o, new Vec3(1, 0, 0), 30, 4);
        in(h, cone, 13, 64, 10, true, "cone inside");
        in(h, cone, 10, 64, 10, true, "cone apex");
        in(h, cone, 10 + 2 * Math.cos(Math.toRadians(29)), 64, 10 + 2 * Math.sin(Math.toRadians(29)), true, "cone at 29 degrees");
        in(h, cone, 10 + 2 * Math.cos(Math.toRadians(31)), 64, 10 + 2 * Math.sin(Math.toRadians(31)), false, "cone at 31 degrees");
        in(h, cone, 14, 64, 10, true, "cone reach rim");
        in(h, cone, 14.1, 64, 10, false, "cone past its reach");
        in(h, cone, 9, 64, 10, false, "cone behind its apex");

        Telegraph square = Telegraph.square(o, null, 2);
        in(h, square, 11.9, 64, 11.9, true, "square inside");
        in(h, square, 12, 64, 12, true, "square corner");
        in(h, square, 12.1, 64, 10, false, "square outside");
        Telegraph turned = Telegraph.square(o, new Vec3(1, 0, 1), 2);
        in(h, turned, 12.5, 64, 10, true, "turned square, toward its corner");
        in(h, turned, 11.9, 64, 11.9, false, "turned square, past its side");
        h.succeed();
    }

    private static void in(GameTestHelper h, Telegraph t, double x, double y, double z, boolean expected, String what) {
        if (t.contains(new Vec3(x, y, z)) != expected) h.fail(what + ": expected " + (expected ? "inside" : "outside") + " of " + t);
    }

    @GameTest(template = CoreTests.FLOOR)
    public static void telegraphYawAndReach(GameTestHelper h) {
        Vec3 o = new Vec3(10, 64, 10);
        CoreTests.eq(h, -90f, Telegraph.yawOf(new Vec3(1, 0, 0)), "yaw of +x");
        CoreTests.eq(h, 0f, Telegraph.yawOf(new Vec3(0, 0, 1)), "yaw of +z");
        h.assertTrue(Float.isNaN(Telegraph.yawOf(new Vec3(0, 1, 0))), "a vertical direction has no yaw");
        CoreTests.eq(h, -90f, Telegraph.cone(o, new Vec3(1, 0, 0), 30, 4).yaw(), "cone yaw");
        h.assertTrue(Telegraph.cone(o, null, 30, 4).needsDirection(), "a cone without direction needs one");
        h.assertFalse(Telegraph.circle(o, 2).needsDirection(), "a circle needs no direction");
        CoreTests.eq(h, 2f, Telegraph.circle(o, 2).reach(), "circle reach");
        CoreTests.eq(h, 3f, Telegraph.ring(o, 1, 3).reach(), "ring reach");
        CoreTests.eq(h, (float) Math.hypot(5, 1), Telegraph.line(o, o.add(0, 0, 5), 1).reach(), "line reach");
        CoreTests.eq(h, 4f, Telegraph.cone(o, new Vec3(1, 0, 0), 30, 4).reach(), "cone reach");
        h.assertTrue(Math.abs(Telegraph.square(o, null, 2).reach() - 2 * Math.sqrt(2)) < 1e-5, "square reach");
        h.assertTrue(Telegraph.circle(o, 2).steady().isSteady(), "steady copy");
        h.succeed();
    }

    /**
     * The zones around a boss's tagged blocks ({@link com.celestialascent.boss.BossArtifacts#zonesAround}): one per run of
     * touching columns, along the run's own line (a thick diagonal wall too), a circle for a lone column, at the run's
     * lowest block; and a big blob in one pass (linear: a 64 x 64 square is one zone).
     */
    @GameTest(template = CoreTests.FLOOR)
    public static void artifactZonesFollowTheRuns(GameTestHelper h) {
        List<BlockPos> blocks = new java.util.ArrayList<>();
        for (int x = 0; x < 10; x++) {
            blocks.add(new BlockPos(x, 64, 0));
            blocks.add(new BlockPos(x, 65, 0)); // a second row: the zone lies at the lowest
        }
        for (int k = 0; k < 8; k++) { // a thick diagonal wall: each step shares a side with the next
            blocks.add(new BlockPos(20 + k, 64, 20 + k));
            blocks.add(new BlockPos(21 + k, 64, 20 + k));
        }
        blocks.add(new BlockPos(40, 66, 0)); // a lone column
        List<Telegraph> zones = com.celestialascent.boss.BossArtifacts.zonesAround(blocks, 0.6, 3);
        CoreTests.eq(h, 3, zones.size(), "one zone per run");
        Telegraph wall = zones.stream().filter(z -> z.contains(new Vec3(5, 64, 0.5))).findFirst().orElse(null);
        h.assertTrue(wall != null, "the straight wall's zone covers its middle");
        in(h, wall, 5, 64, 3.9, true, "beside the wall, within its reach");
        in(h, wall, 5, 64, 5, false, "beside the wall, past its reach");
        in(h, wall, 11.4, 64, 0.5, true, "past the wall's end, within half its reach");
        in(h, wall, 13, 64, 0.5, false, "past the wall's end, beyond half its reach");
        CoreTests.eq(h, 64.0, wall.origin().y, "the zone lies at the run's lowest block");
        Telegraph diagonal = zones.stream().filter(z -> z.contains(new Vec3(25, 64, 24.5))).findFirst().orElse(null);
        h.assertTrue(diagonal != null, "the diagonal wall's zone covers its middle");
        in(h, diagonal, 21, 64, 20.5, true, "the diagonal wall's first step");
        in(h, diagonal, 28.5, 64, 27.5, true, "the diagonal wall's last step");
        in(h, diagonal, 31, 64, 21, false, "well off the diagonal wall's line");
        Telegraph lone = zones.stream().filter(z -> z.contains(new Vec3(40.5, 66, 0.5))).findFirst().orElse(null);
        h.assertTrue(lone != null, "the lone column's zone");
        in(h, lone, 40.5, 66, 4, true, "within the lone column's reach");
        in(h, lone, 40.5, 66, 5, false, "past the lone column's reach");
        List<BlockPos> blob = new java.util.ArrayList<>();
        for (int x = 0; x < 64; x++) {
            for (int z = 0; z < 64; z++) blob.add(new BlockPos(100 + x, 64, z));
        }
        CoreTests.eq(h, 1, com.celestialascent.boss.BossArtifacts.zonesAround(blob, 0.6, 3).size(), "a 64 x 64 blob is one run");
        h.succeed();
    }

    /**
     * Which surface a big zone lies on, per block column (the client's carpet): steps up through at most two solid
     * blocks, down into pits, never onto a roof above it or a fence beside it, nothing on a wall or under a low ledge.
     */
    @GameTest(template = CoreTests.FLOOR)
    public static void zoneGroundSurfaces(GameTestHelper h) {
        var level = h.getLevel();
        net.minecraft.world.level.block.state.BlockState stone = net.minecraft.world.level.block.Blocks.STONE.defaultBlockState();
        // The template's stone floor ends up at relative y 1 (air from y 2), so the zone's ground is y 2.
        h.setBlock(new BlockPos(3, 2, 2), stone);                                      // a 1-block step
        h.setBlock(new BlockPos(4, 2, 2), stone);                                      // a 2-block step
        h.setBlock(new BlockPos(4, 3, 2), stone);
        for (int y = 2; y <= 4; y++) h.setBlock(new BlockPos(5, y, 2), stone);         // a wall
        h.setBlock(new BlockPos(6, 5, 2), stone);                                      // a roof three blocks up
        h.setBlock(new BlockPos(7, 2, 2), net.minecraft.world.level.block.Blocks.OAK_FENCE.defaultBlockState());
        h.setBlock(new BlockPos(8, 2, 2), net.minecraft.world.level.block.Blocks.SMOOTH_STONE_SLAB.defaultBlockState());
        h.setBlock(new BlockPos(9, 3, 2), stone);                                      // a ledge one block up: no headroom
        h.setBlock(new BlockPos(10, 4, 2), stone);                                     // a roof whose top is exactly 3 up
        var snow = net.minecraft.world.level.block.Blocks.SNOW.defaultBlockState();
        h.setBlock(new BlockPos(11, 2, 2), snow);                                      // one snow layer: no collision
        h.setBlock(new BlockPos(12, 2, 2), snow.setValue(net.minecraft.world.level.block.SnowLayerBlock.LAYERS, 2));
        h.setBlock(new BlockPos(13, 2, 2), net.minecraft.world.level.block.Blocks.WHITE_CARPET.defaultBlockState());
        double base = h.absoluteVec(new Vec3(0, 2, 0)).y;                             // the floor's top
        surfaceIs(h, 2, base, 0, "plain floor");
        surfaceIs(h, 3, base, 1, "1-block step");
        surfaceIs(h, 4, base, 2, "2-block step");
        surfaceIs(h, 5, base, Float.NaN, "3-block wall");
        surfaceIs(h, 6, base, 0, "under a roof three blocks up");
        surfaceIs(h, 7, base, 0, "beside a fence, on the ground");
        surfaceIs(h, 8, base, 0.5f, "a bottom slab");
        surfaceIs(h, 9, base, Float.NaN, "under a ledge with one block of headroom");
        surfaceIs(h, 10, base, 0, "under a roof whose top is exactly 3 up");
        surfaceIs(h, 11, base, 2 / 16f, "on top of one snow layer");
        surfaceIs(h, 12, base, 4 / 16f, "on top of two snow layers (drawn higher than they collide)");
        surfaceIs(h, 13, base, 1 / 16f, "on top of a carpet");
        BlockPos snowColumn = h.absolutePos(new BlockPos(11, 2, 2));
        double ground = com.celestialascent.boss.ZoneGround.groundY(level, snowColumn.getX(), snowColumn.getZ(), base, 16);
        h.assertTrue(Math.abs(ground - (base + 2 / 16.0)) < 1e-6, "zone origins (boss.ground) sit on one snow layer, was " + (ground - base));
        // A small zone whose origin is the ground's top under a cover is lifted onto it (renderer), at most 0.25.
        liftIs(h, 11, base, 2 / 16f, "one snow layer");
        liftIs(h, 12, base, 4 / 16f, "two snow layers");
        liftIs(h, 13, base, 1 / 16f, "a carpet");
        liftIs(h, 8, base, 0, "a slab is a step, not a cover");
        liftIs(h, 2, base, 0, "bare ground");
        liftIs(h, 11, base + 2 / 16.0, 0, "an origin already on the snow");
        surfaceIs(h, 2, base + 1, -1, "a zone one block higher looks down");
        surfaceIs(h, 2, base + 3, -3, "three blocks down is still in range");
        surfaceIs(h, 2, base + 3.5, Float.NaN, "deeper is out of range");
        h.succeed();
    }

    private static void liftIs(GameTestHelper h, int x, double originY, float expected, String what) {
        BlockPos at = h.absolutePos(new BlockPos(x, 2, 2));
        float got = com.celestialascent.boss.ZoneGround.originLift(h.getLevel(), at.getX(), at.getZ(), originY);
        if (Math.abs(got - expected) > 1e-4) h.fail("origin lift, " + what + ": expected " + expected + " but was " + got);
    }

    private static void surfaceIs(GameTestHelper h, int x, double baseY, float expected, String what) {
        BlockPos at = h.absolutePos(new BlockPos(x, 2, 2));
        float got = com.celestialascent.boss.ZoneGround.surface(h.getLevel(), at.getX(), at.getZ(), baseY);
        boolean ok = Float.isNaN(expected) ? Float.isNaN(got) : Math.abs(got - expected) < 1e-4;
        if (!ok) {
            h.fail(what + ": expected " + expected + " but was " + got + " (column " + at + ", baseY " + baseY + ", blocks "
                    + h.getLevel().getBlockState(at.below()) + " / " + h.getLevel().getBlockState(at) + ")");
        }
    }

    /**
     * Laying a zone on uneven ground cuts its quads along the block columns: the pieces add up to the quad (no gap, no
     * overlap), stay in their columns, an edge on a column edge leaves no sliver in the next column, and attributes
     * are interpolated exactly at the cuts.
     */
    @GameTest(template = CoreTests.FLOOR)
    public static void carpetCutCoversTheQuad(GameTestHelper h) {
        double c = Math.cos(Math.toRadians(30)), s = Math.sin(Math.toRadians(30));
        float[][] rect = {{-1.5f, 1.5f, 1.5f, -1.5f}, {-0.6f, -0.6f, 0.6f, 0.6f}};
        float[] rx = new float[4], rz = new float[4];
        for (int i = 0; i < 4; i++) {
            rx[i] = (float) (rect[0][i] * c - rect[1][i] * s);
            rz[i] = (float) (rect[0][i] * s + rect[1][i] * c);
        }
        checkCut(h, 100.37, -20.81, rx, rz, -1, "turned rectangle");
        checkCut(h, 5.5, 7.25, new float[]{0, 2.6f, 1.1f, 0}, new float[]{0, 1.3f, 3.7f, 0}, -1, "fan triangle (a corner twice)");
        checkCut(h, 10, 10, new float[]{0.25f, 1, 1, 0.25f}, new float[]{0.25f, 0.25f, 1.75f, 1.75f}, 11, "edge on a column edge");
        checkCut(h, 10, 10, new float[]{-1, 1.5f, 0.5f}, new float[]{-1, -0.25f, 2}, -1, "corner on a column corner");
        h.succeed();
    }

    /** An affine attribute the cut must carry over exactly. */
    private static float affine(float x, float z) {
        return 0.3f * x - 0.7f * z + 2;
    }

    private static void checkCut(GameTestHelper h, double ox, double oz, float[] xs, float[] zs, int noColumnX, String what) {
        int n = xs.length;
        float[][] poly = new float[4][com.celestialascent.boss.CarpetCut.MAX_CORNERS];
        for (int i = 0; i < n; i++) {
            poly[0][i] = xs[i];
            poly[1][i] = zs[i];
            poly[2][i] = affine(xs[i], zs[i]);
            poly[3][i] = 0.5f;
        }
        float want = com.celestialascent.boss.CarpetCut.area(poly, n);
        float[] got = {0};
        new com.celestialascent.boss.CarpetCut().cut(poly, n, ox, oz, (pp, m, bx, bz, west, east, north, south) -> {
            got[0] += com.celestialascent.boss.CarpetCut.area(pp, m);
            if (bx == noColumnX) h.fail(what + ": a sliver in column " + bx);
            for (int k = 0; k < m; k++) {
                float x = pp[0][k], z = pp[1][k];
                if (x < west - 1e-4f || x > east + 1e-4f || z < north - 1e-4f || z > south + 1e-4f) {
                    h.fail(what + ": corner (" + x + ", " + z + ") outside its column " + bx + "/" + bz);
                }
                if (Math.abs(pp[2][k] - affine(x, z)) > 1e-4f) h.fail(what + ": attribute at a cut is " + pp[2][k] + ", not " + affine(x, z));
                if (Math.abs(pp[3][k] - 0.5f) > 1e-6f) h.fail(what + ": alpha changed at a cut");
            }
        });
        if (Math.abs(got[0] - want) > 1e-4f) h.fail(what + ": pieces add up to " + got[0] + ", the quad is " + want);
    }

    /**
     * A boss and a survival target for the attack tests; the target is kept alive and targeted every tick. The boss
     * plays no intro (these tests are not about scenes).
     */
    private static CelestialBoss bossWithTarget(GameTestHelper h, ServerPlayer[] target) {
        return bossWithTarget(h, target, true);
    }

    /** {@link #bossWithTarget(GameTestHelper, ServerPlayer[])}, with its intro unless {@code skipIntro}. */
    private static CelestialBoss bossWithTarget(GameTestHelper h, ServerPlayer[] target, boolean skipIntro) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        p.setGameMode(GameType.SURVIVAL);
        p.moveTo(h.absoluteVec(new Vec3(8, 1, 4)));
        CelestialBoss boss = h.spawn(Titans.FROST_TITAN.get(), new BlockPos(8, 1, 11));
        if (skipIntro) boss.skipIntro();
        target[0] = p;
        h.onEachTick(() -> {
            p.setHealth(p.getMaxHealth());
            p.removeAllEffects();
            p.clearFire();
            p.setTicksFrozen(0);
            if (boss.isAlive()) boss.setTarget(p);
        });
        return boss;
    }

    /**
     * The timing contract: a zone from boss.telegraph is full and removed on the attack's onImpact tick, whether it was
     * spawned in onStart or in onTick(k).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 140, batch = "warning_zones")
    public static void telegraphFullOnImpactTick(GameTestHelper h) {
        ServerPlayer[] p = new ServerPlayer[1];
        CelestialBoss boss = bossWithTarget(h, p);
        BossClock clock = BossClock.of(h, boss);
        Vec3 at = h.absoluteVec(new Vec3(4.5, 1, 4.5));
        WarningZone[] zones = new WarningZone[2];
        long[] removedAt = {-1, -1};
        long[] impactAt = {-1};
        BossAttack attack = BossAttack.of("test_telegraph").windup(10).active(2).recovery(0).noAnimation()
                .onStart((b, t, i) -> zones[0] = b.telegraph(Telegraph.circle(at, 2)))
                .onTick((b, t, i) -> {
                    if (i == 3) zones[1] = b.telegraph(Telegraph.ring(at, 1, 3));
                })
                .onImpact((b, t, i) -> impactAt[0] = b.level().getGameTime());
        clock.at(2, () -> {
            boss.setTarget(p[0]);
            boss.forceAttack(attack, p[0]);
        });
        h.onEachTick(() -> {
            for (int k = 0; k < 2; k++) {
                if (zones[k] != null && removedAt[k] < 0 && zones[k].isRemoved()) removedAt[k] = h.getLevel().getGameTime();
            }
        });
        clock.at(30, () -> {
            h.assertTrue(impactAt[0] > 0, "the attack hit");
            h.assertTrue(zones[0] != null && zones[1] != null, "both zones spawned");
            CoreTests.eq(h, 11, zones[0].life(), "onStart zone life (windup + 1)");
            CoreTests.eq(h, 7, zones[1].life(), "onTick(3) zone life (windup - 3)");
            CoreTests.eq(h, impactAt[0], removedAt[0], "onStart zone removed on the impact tick");
            CoreTests.eq(h, impactAt[0], removedAt[1], "onTick(3) zone removed on the impact tick");
            CoreTests.cleanUp(h, boss, p[0]);
            h.succeed();
        });
    }

    /**
     * Zones belong to their attack: cancelled in WINDUP (another attack forced over it), its pending zones are gone
     * within a tick while an already shown steady hazard stays; when the boss is removed, every zone goes.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 80, batch = "warning_zones")
    public static void telegraphsGoWithTheirAttack(GameTestHelper h) {
        ServerPlayer[] p = new ServerPlayer[1];
        CelestialBoss boss = bossWithTarget(h, p);
        Vec3 at = h.absoluteVec(new Vec3(4.5, 1, 4.5));
        WarningZone[] z = new WarningZone[3];
        BossAttack slow = BossAttack.of("test_slow").windup(30).active(1).noAnimation()
                .onStart((b, t, i) -> {
                    z[0] = b.telegraph(Telegraph.circle(at, 2));
                    z[1] = b.telegraph(Telegraph.circle(at.add(4, 0, 0), 2).steady(), CelestialBoss.accentColor("frost_titan"), 200);
                })
                .onTick((b, t, i) -> {
                    if (i == 0) z[2] = b.telegraph(Telegraph.square(at, null, 2));
                });
        BossAttack other = BossAttack.of("test_other").active(5).noAnimation();
        h.runAfterDelay(1, () -> assertThrows(h, IllegalStateException.class, () -> boss.telegraph(Telegraph.circle(at, 2)),
                "telegraph(t) with no attack running"));
        h.runAfterDelay(2, () -> {
            boss.setTarget(p[0]);
            boss.forceAttack(slow, p[0]);
        });
        h.runAfterDelay(8, () -> {
            for (WarningZone zone : z) h.assertTrue(zone != null && zone.isAlive(), "zones live during the windup");
            boss.forceAttack(other, p[0]);
        });
        h.runAfterDelay(9, () -> {
            h.assertTrue(z[0].isRemoved(), "onStart zone of the cancelled attack removed");
            h.assertTrue(z[2].isRemoved(), "onTick zone of the cancelled attack removed");
            h.assertTrue(z[1].isAlive(), "a steady hazard already shown stays");
            boss.discard();
        });
        h.runAfterDelay(10, () -> {
            h.assertTrue(z[1].isRemoved(), "the boss's zones go with the boss");
            CoreTests.cleanUp(h, boss, p[0]);
            h.succeed();
        });
    }

    /**
     * Delayed hits belong to their attack like its zones: three hits scheduled with boss.later, each with a zone full on
     * its tick. Cancelled in the WINDUP, no hit lands and no zone remains; run to the end, all three land.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 120, batch = "warning_zones")
    public static void delayedHitsFollowTheirAttack(GameTestHelper h) {
        ServerPlayer[] p = new ServerPlayer[1];
        CelestialBoss boss = bossWithTarget(h, p);
        Vec3 at = h.absoluteVec(new Vec3(3.5, 1, 4.5));
        int[] hits = {0}, hazard = {0};
        List<WarningZone> zones = new ArrayList<>();
        BossAttack volley = BossAttack.of("test_volley").windup(10).active(1).recovery(25).noAnimation()
                .onStart((b, t, i) -> {
                    for (int k = 0; k < 3; k++) {
                        int delay = 14 + 5 * k;
                        zones.add(b.telegraph(Telegraph.circle(at.add(2 * k, 0, 0), 1.5), CelestialBoss.accentColor("frost_titan"), delay));
                        b.later(delay, () -> hits[0]++);
                    }
                    b.laterUnlessDead(16, () -> hazard[0]++); // a steady hazard's damage: only the boss's death stops it
                });
        BossAttack other = BossAttack.of("test_other").active(5).noAnimation();
        h.runAfterDelay(2, () -> {
            boss.setTarget(p[0]);
            boss.forceAttack(volley, p[0]);
        });
        h.runAfterDelay(6, () -> boss.forceAttack(other, p[0])); // cancelled in its WINDUP
        h.runAfterDelay(7, () -> {
            for (WarningZone z : zones) h.assertTrue(z.isRemoved(), "the cancelled volley's zones are gone");
        });
        h.runAfterDelay(40, () -> {
            CoreTests.eq(h, 0, hits[0], "hits of the cancelled volley");
            CoreTests.eq(h, 1, hazard[0], "laterUnlessDead runs although the attack was cancelled");
            zones.clear();
            boss.setTarget(p[0]);
            boss.forceAttack(volley, p[0]);
        });
        h.runAfterDelay(85, () -> {
            CoreTests.eq(h, 3, hits[0], "hits of the volley run to its end");
            for (WarningZone z : zones) h.assertTrue(z.isRemoved(), "its zones expired on their hits");
            CoreTests.cleanUp(h, boss, p[0]);
            h.succeed();
        });
    }

    /** boss.later scheduled past the attack's normal end still runs: only an early end drops it. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 60, batch = "warning_zones")
    public static void laterPastTheEndStillLands(GameTestHelper h) {
        ServerPlayer[] p = new ServerPlayer[1];
        CelestialBoss boss = bossWithTarget(h, p);
        int[] hits = {0};
        BossAttack quick = BossAttack.of("test_quick").windup(2).active(1).recovery(0).noAnimation()
                .onStart((b, t, i) -> b.later(12, () -> hits[0]++));
        h.runAfterDelay(2, () -> {
            boss.setTarget(p[0]);
            boss.forceAttack(quick, p[0]);
        });
        h.runAfterDelay(8, () -> h.assertTrue(boss.currentAttack() != quick, "the attack ended normally before its delayed hit"));
        h.runAfterDelay(25, () -> {
            CoreTests.eq(h, 1, hits[0], "the delayed hit after the attack's end");
            CoreTests.cleanUp(h, boss, p[0]);
            h.succeed();
        });
    }
}

package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.abyss.Abyss;
import com.celestialascent.boss.BossHazardDamage;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.stars.Stars;
import com.celestialascent.titans.Titans;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;

/**
 * The bosses' area and environmental hazards ({@code strikeHazard}, {@link BossHazardDamage}) pass a raised shield and
 * knock nobody back: one representative hazard of several bosses, forced on a survival player who stands still with a
 * shield raised toward the boss. Before the hazards had their own type, each of these was a blow: the shield blocked
 * it whole and vanilla's knockback pushed the player away from the boss. The framework's own check (a blow is still
 * blocked) is {@code Bosses2Tests.hazardPassesAShieldWithoutKnockback}; which hit is which is in
 * {@code docs/bosses2/PHASE3.md} ("Hazards and blows"). Each test in a batch of its own: zones under every player near.
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class HazardTests {
    private HazardTests() {}

    /** First tick a survival test player can be hurt, with a margin. */
    private static final int START = 65;
    private static final BlockPos BOSS_AT = new BlockPos(8, 1, 11);
    private static final Vec3 PLAYER_AT = new Vec3(8.5, 2, 4.5);

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 260, batch = "hazard_magma")
    public static void magmaLavaPoolPassesAShield(GameTestHelper h) {
        passesAShield(h, Titans.MAGMA_TITAN.get(), 1, "lava_pool");
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 220, batch = "hazard_storm", skyAccess = true)
    public static void stormLightningCallPassesAShield(GameTestHelper h) {
        passesAShield(h, Titans.STORM_TITAN.get(), 0, "lightning_call");
    }

    /**
     * The sky bolt is lightning from the sky (a hazard, as the sky's other strikes and the Magma Titan's fire geyser): it
     * passes the flier's shield. Its pull down toward the titan (grounding) is the move's own; no knockback away from it.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 220, batch = "hazard_storm_bolt", skyAccess = true)
    public static void stormSkyBoltPassesAShield(GameTestHelper h) {
        passesAShield(h, Titans.STORM_TITAN.get(), 0, "sky_bolt", new Vec3(8.5, 8, 4.5), true, p -> {
            p.getAbilities().mayfly = true;
            p.getAbilities().flying = true;
            p.onUpdateAbilities();
        });
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 240, batch = "hazard_tide")
    public static void tideBubbleStingPassesAShield(GameTestHelper h) {
        passesAShield(h, Titans.TIDE_TITAN.get(), 1, "bubble_prison");
    }

    /**
     * The undertow's crash is a blast round the titan (a blow, as eruption, sunburst, stomp and void_slam): a raised
     * shield toward the titan blocks it (the shield takes it, the player loses nothing to it), and a player beside it
     * without a shield is hurt by {@code mob_attack}. The pull before it moves them on purpose and hurts nobody.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 260, batch = "hazard_tide_crash")
    public static void tideUndertowCrashIsABlow(GameTestHelper h) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 8.5));
        ServerPlayer open = Bosses2Tests.survivalPlayer(h, new Vec3(10.5, 2, 9.5));
        CelestialBoss boss = loaded(h, Titans.TIDE_TITAN.get(), 2);
        AiRuleTests.pin(boss, p);
        AiRuleTests.idle(boss);
        for (com.celestialascent.boss.BossAttack a : boss.moveset()) boss.setCooldown(a, 100_000);
        float[] hazard = {0};
        List<String> openHits = new ArrayList<>();
        int[] state = {0}; // 0 waiting, 1 the shield raised, 2 the attack forced
        h.onEachTick(() -> {
            if (boss.isAlive()) boss.setTarget(p);
            int ticked = Math.min(p.tickCount, open.tickCount); // timed by the players' own ticks (see passesAShield)
            if (state[0] == 0 && h.getTick() >= START - 10 && ticked >= START - 10) {
                Bosses2Tests.raiseShield(h, p, boss);
                state[0] = 1;
            } else if (state[0] == 1 && ticked >= START) {
                boss.forceAttack("undertow", p);
                state[0] = 2;
            } else if (state[0] == 2) {
                for (ServerPlayer q : List.of(p, open)) {
                    float lost = q.getMaxHealth() - q.getHealth();
                    DamageSource src = q.getLastDamageSource();
                    if (lost > 0 && src != null && src.getEntity() == boss) {
                        if (src.is(BossHazardDamage.TYPE)) hazard[0] += lost;
                        else if (q == open) openHits.add(src.getMsgId());
                    }
                }
            }
            p.setHealth(p.getMaxHealth());
            open.setHealth(open.getMaxHealth());
        });
        h.runAfterDelay(START + 1, () -> h.succeedWhen(() -> {
            h.assertTrue(state[0] == 2, "forced");
            h.assertTrue(p.isBlocking(), "the shield is still raised");
            h.assertTrue(p.getOffhandItem().getDamageValue() > 0, "the shield took the crash");
            CoreTests.eq(h, 0f, hazard[0], "hazard damage from the undertow");
            CoreTests.eq(h, List.of("mob"), openHits, "the crash on the player without a shield: a blow (mob_attack)");
            AiRuleTests.unpin(boss);
            CoreTests.cleanUp(h, boss, p);
            CoreTests.cleanUp(h, boss, open);
        }));
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 240, batch = "hazard_herald", skyAccess = true)
    public static void heraldEclipsePassesAShield(GameTestHelper h) {
        passesAShield(h, Stars.HERALD.get(), 1, "eclipse");
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 240, batch = "hazard_seraph", skyAccess = true)
    public static void seraphLightLancesPassAShield(GameTestHelper h) {
        passesAShield(h, Stars.SERAPH.get(), 0, "light_lances");
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 240, batch = "hazard_sovereign")
    public static void sovereignCollapsePassesAShield(GameTestHelper h) {
        passesAShield(h, Abyss.VOID_SOVEREIGN.get(), 1, "collapse");
    }

    /**
     * A boss of {@code type} in {@code phase} (loaded so: no stage change), idle, forces {@code attack} on a survival
     * player standing still with a shield raised toward it. Passes once the boss's hazard took health from the player,
     * while the shield took nothing, no hit of the boss knocked the player about, and every hit of the boss was a hazard.
     */
    private static void passesAShield(GameTestHelper h, EntityType<? extends CelestialBoss> type, int phase, String attack) {
        passesAShield(h, type, phase, attack, PLAYER_AT, false, p -> {});
    }

    /** A boss of {@code type} loaded in {@code phase} (no stage change), its intro done, at {@link #BOSS_AT}. */
    private static CelestialBoss loaded(GameTestHelper h, EntityType<? extends CelestialBoss> type, int phase) {
        CelestialBoss boss = type.create(h.getLevel());
        CompoundTag tag = new CompoundTag();
        tag.putInt("Phase", phase);
        tag.putBoolean("IntroDone", true);
        boss.load(tag);
        Vec3 at = h.absoluteVec(Vec3.atBottomCenterOf(BOSS_AT));
        boss.moveTo(at.x, at.y, at.z, 0, 0);
        h.getLevel().addFreshEntity(boss);
        return boss;
    }

    /**
     * {@link #passesAShield(GameTestHelper, EntityType, int, String)} on a player at {@code playerAt}, made ready by
     * {@code setup} (a flier); with {@code pullsOnPurpose} the move's own pull toward the boss is allowed (a grounding),
     * and only a push away from it counts as a knockback.
     */
    private static void passesAShield(GameTestHelper h, EntityType<? extends CelestialBoss> type, int phase, String attack,
                                      Vec3 playerAt, boolean pullsOnPurpose, java.util.function.Consumer<ServerPlayer> setup) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, playerAt);
        setup.accept(p);
        CelestialBoss boss = loaded(h, type, phase);
        AiRuleTests.pin(boss, p);
        AiRuleTests.idle(boss);
        // Every attack waits, its anti-air too (AiRuleTests.idle leaves that free): the forced one is the test's.
        for (com.celestialascent.boss.BossAttack a : boss.moveset()) boss.setCooldown(a, 100_000);
        float[] hazard = {0};
        List<String> blows = new ArrayList<>(), pushed = new ArrayList<>();
        int[] state = {0}; // 0 waiting, 1 the shield raised, 2 the attack forced
        h.onEachTick(() -> {
            if (boss.isAlive()) boss.setTarget(p);
            // Timed by the player's own ticks: its 60 unhurtable ticks count only once its chunk ticks it (a freshly loaded
            // spot of the grid can start ticking its entities late), and a single hit would fall into them.
            if (state[0] == 0 && h.getTick() >= START - 10 && p.tickCount >= START - 10) {
                Bosses2Tests.raiseShield(h, p, boss);
                setup.accept(p); // again: raising the shield ticks the player
                p.setDeltaMovement(Vec3.ZERO);
                state[0] = 1;
            } else if (state[0] == 1 && p.tickCount >= START) {
                boss.forceAttack(attack, p);
                state[0] = 2;
            } else if (state[0] == 2) {
                float lost = p.getMaxHealth() - p.getHealth();
                DamageSource src = p.getLastDamageSource();
                if (lost > 0 && src != null && src.getEntity() == boss) {
                    if (src.is(BossHazardDamage.TYPE)) hazard[0] += lost;
                    else blows.add(src.getMsgId() + " at " + h.getTick());
                }
                // Test players have no physics: a knockback shows as the velocity it left until it is cleared.
                Vec3 v = p.getDeltaMovement(), away = p.position().subtract(boss.position());
                boolean knocked = pullsOnPurpose ? v.x * away.x + v.z * away.z > 1e-9 : v.lengthSqr() > 1e-9;
                if (knocked && pushed.size() < 4) pushed.add(v + " at " + h.getTick());
            }
            p.setHealth(p.getMaxHealth());
            p.setDeltaMovement(Vec3.ZERO);
        });
        h.runAfterDelay(START + 1, () -> h.succeedWhen(() -> {
            CoreTests.eq(h, List.of(), pushed, attack + ": the player knocked about");
            CoreTests.eq(h, List.of(), blows, attack + ": hits of the boss that were no hazard");
            CoreTests.eq(h, 0, p.getOffhandItem().getDamageValue(), attack + ": shield damage");
            h.assertTrue(p.isBlocking(), attack + ": the shield is still raised");
            h.assertTrue(state[0] == 2, attack + ": forced");
            h.assertTrue(hazard[0] > 0, attack + ": the hazard took health past the raised shield");
            AiRuleTests.unpin(boss);
            CoreTests.cleanUp(h, boss, p);
        }));
    }
}

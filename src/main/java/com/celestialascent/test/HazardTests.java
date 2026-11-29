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

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 240, batch = "hazard_tide")
    public static void tideBubbleStingPassesAShield(GameTestHelper h) {
        passesAShield(h, Titans.TIDE_TITAN.get(), 1, "bubble_prison");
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
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, PLAYER_AT);
        CelestialBoss boss = type.create(h.getLevel());
        CompoundTag tag = new CompoundTag();
        tag.putInt("Phase", phase);
        tag.putBoolean("IntroDone", true);
        boss.load(tag);
        Vec3 at = h.absoluteVec(Vec3.atBottomCenterOf(BOSS_AT));
        boss.moveTo(at.x, at.y, at.z, 0, 0);
        h.getLevel().addFreshEntity(boss);
        AiRuleTests.pin(boss, p);
        AiRuleTests.idle(boss);
        float[] hazard = {0};
        List<String> blows = new ArrayList<>(), pushed = new ArrayList<>();
        h.onEachTick(() -> {
            if (boss.isAlive()) boss.setTarget(p);
            if (h.getTick() >= START) {
                float lost = p.getMaxHealth() - p.getHealth();
                DamageSource src = p.getLastDamageSource();
                if (lost > 0 && src != null && src.getEntity() == boss) {
                    if (src.is(BossHazardDamage.TYPE)) hazard[0] += lost;
                    else blows.add(src.getMsgId() + " at " + h.getTick());
                }
                // Test players have no physics: a knockback shows as the velocity it left until it is cleared.
                if (p.getDeltaMovement().lengthSqr() > 1e-9 && pushed.size() < 4) pushed.add(p.getDeltaMovement() + " at " + h.getTick());
            }
            p.setHealth(p.getMaxHealth());
            p.setDeltaMovement(Vec3.ZERO);
        });
        h.runAfterDelay(START - 10, () -> {
            Bosses2Tests.raiseShield(h, p, boss);
            p.setDeltaMovement(Vec3.ZERO);
        });
        h.runAfterDelay(START, () -> boss.forceAttack(attack, p));
        h.runAfterDelay(START + 1, () -> h.succeedWhen(() -> {
            CoreTests.eq(h, List.of(), pushed, attack + ": the player knocked about");
            CoreTests.eq(h, List.of(), blows, attack + ": hits of the boss that were no hazard");
            CoreTests.eq(h, 0, p.getOffhandItem().getDamageValue(), attack + ": shield damage");
            h.assertTrue(p.isBlocking(), attack + ": the shield is still raised");
            h.assertTrue(hazard[0] > 0, attack + ": the hazard took health past the raised shield");
            AiRuleTests.unpin(boss);
            CoreTests.cleanUp(h, boss, p);
        }));
    }
}

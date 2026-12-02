package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.difficulty.BossTuning;
import com.celestialascent.boss.difficulty.Preset;
import com.celestialascent.titans.FrostTitan;
import com.celestialascent.titans.Titans;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/**
 * B1 wired into the boss (spec §1, §2): presets applied, gear scaling with its ratchet, a player leaving. Every test that
 * depends on who stands near the boss has a batch of its own: other tests' players would count as its participants.
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class DifficultyWiringTests {
    private DifficultyWiringTests() {}

    static final BlockPos AT = new BlockPos(8, 1, 11);

    /** A Frost Titan in the floor without AI or intro; difficulty normal (peaceful cancels damage to players). */
    static FrostTitan frost(GameTestHelper h) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        FrostTitan boss = h.spawn(Titans.FROST_TITAN.get(), AT);
        boss.setNoAi(true);
        boss.skipIntro();
        return boss;
    }

    /** Runs {@code r} once, on the first test tick the player can be hurt (after its own 60 ticks). Call while setting up. */
    static void whenHurtable(GameTestHelper h, ServerPlayer p, Runnable r) {
        boolean[] done = {false};
        h.onEachTick(() -> {
            if (!done[0] && p.tickCount > 61) {
                done[0] = true;
                r.run();
            }
        });
    }

    static void near(GameTestHelper h, double expected, double actual, double eps, String what) {
        if (Math.abs(expected - actual) > eps) h.fail(what + ": expected " + expected + " but was " + actual);
    }

    /** Ascendant gear (far above every reference): the sword with Sharpness V on slot 0, and if asked the armor with Protection IV. */
    static void ascendant(GameTestHelper h, ServerPlayer p, boolean armor) {
        p.getInventory().clearContent();
        p.getInventory().setItem(0, BenchGear.enchanted(h.getLevel(), "celestialascent:ascendant_sword", Enchantments.SHARPNESS, 5));
        p.getInventory().selected = 0;
        if (!armor) return;
        for (String piece : List.of("helmet", "chestplate", "leggings", "boots")) {
            ItemStack s = BenchGear.enchanted(h.getLevel(), "celestialascent:ascendant_" + piece, Enchantments.PROTECTION, 4);
            p.setItemSlot(p.getEquipmentSlotForItem(s), s);
        }
    }

    /** Each preset sets the health and the damage factor (no players near: one player's health). */
    @GameTest(template = CoreTests.FLOOR, batch = "b1_presets")
    public static void presetScalesHealthAndDamage(GameTestHelper h) {
        FrostTitan boss = frost(h);
        for (Preset p : Preset.values()) {
            boss.retune(BossTuning.forPreset(p).withGearScaling(0));
            near(h, boss.baseMaxHealth() * p.health, boss.effectiveMaxHealth(), 0.05, p.id + " health");
            near(h, p.damage, boss.damageFactor(), 1e-9, p.id + " damage factor");
        }
        boss.discard();
        h.succeed();
    }

    /** The preset's factor multiplies the extra health per added player; above 1024 it goes through the damage scale. */
    @GameTest(template = CoreTests.FLOOR, batch = "b1_presets_players")
    public static void presetScalesThePerPlayerHealth(GameTestHelper h) {
        FrostTitan boss = frost(h);
        List<ServerPlayer> players = List.of(Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 4.5)),
                Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 4.5)), Bosses2Tests.survivalPlayer(h, new Vec3(12.5, 2, 4.5)));
        for (Preset p : Preset.values()) {
            boss.retune(BossTuning.forPreset(p).withGearScaling(0));
            near(h, CelestialBoss.scaledHealth(boss.baseMaxHealth() * p.health, 3, 0.5 * p.perPlayerFactor), boss.effectiveMaxHealth(), 0.05,
                    p.id + " with three players");
        }
        // The loop ends on Finale: 400 x 1.25 x (1 + 2 x 0.6) = 1100, above the cap. The attribute stops at the cap and the
        // rest goes through the damage scale (effectiveMaxHealth above checked the full 1100).
        h.assertTrue(CelestialBoss.scaledHealth(boss.baseMaxHealth() * Preset.FINALE.health, 3, 0.5 * Preset.FINALE.perPlayerFactor)
                > CelestialBoss.ATTRIBUTE_CAP, "finale with three players is above the cap");
        near(h, CelestialBoss.ATTRIBUTE_CAP, boss.getMaxHealth(), 0.5, "finale with three players: the attribute is at the cap");
        boss.discard();
        for (ServerPlayer pl : players) h.getLevel().getServer().getPlayerList().remove(pl);
        h.succeed();
    }

    /** The boss's hits use its damage factor. */
    @GameTest(template = CoreTests.FLOOR, batch = "b1_strike", timeoutTicks = 200)
    public static void strikeUsesTheDamageFactor(GameTestHelper h) {
        FrostTitan boss = frost(h);
        ServerPlayer victim = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 4.5));
        boss.retune(BossTuning.forPreset(Preset.FINALE).withGearScaling(0));
        whenHurtable(h, victim, () -> {
            float before = victim.getHealth();
            h.assertTrue(boss.strike(victim, 4), "the hit landed");
            near(h, 6, before - victim.getHealth(), 1e-3, "4 x finale's 1.5");
            CoreTests.cleanUp(h, boss, victim);
            h.succeed();
        });
    }
}

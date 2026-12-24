package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.ascendant.Ascendant;
import com.celestialascent.ascendant.FirstAscendant;
import com.celestialascent.ascendant.finale.RealmSeal;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.boss.difficulty.BossTuning;
import com.celestialascent.boss.difficulty.Preset;
import com.celestialascent.zenith.Realm;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The Last Ascension's realm seals (spec §2.4; decision G). */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class SealTests {
    static final String SEALS = "b3b_seals";

    /** A seal of the knight's realm {@code index}, kept by him, at {@code rel} until its first tick places it on its orbit. */
    static RealmSeal seal(GameTestHelper h, FirstAscendant k, int index, Vec3 rel) {
        RealmSeal s = Ascendant.REALM_SEAL.get().create(h.getLevel());
        s.setUp(k, index, RealmSeal.healthFor(k));
        Vec3 at = h.absoluteVec(rel);
        s.moveTo(at.x, at.y, at.z, 0, 0);
        k.finale().keepSeal(s.getUUID());
        h.getLevel().addFreshEntity(s);
        TrialTestKit.afterTest(h, s::discard);
        return s;
    }

    /**
     * A seal takes a player's blow and a player's arrow; it refuses his blow (its own knight's), another boss's, a boss
     * minion's and another seal's, and his zones never pick it (his ally). It is no minion; its type is never saved nor
     * summoned, no portal takes it, and its health at tier I, solo, is 26. The template keeps its ceiling: his AI is off
     * from before his first tick, so he neither grows nor flies.
     */
    @GameTest(template = CoreTests.FLOOR, batch = SEALS, timeoutTicks = 120)
    public static void aSealTakesAPlayersBlowsAndArrowsButNotHis(GameTestHelper h) {
        FirstAscendant k = AscendantKitTests.knight(h, new BlockPos(8, 2, 3), FirstAscendant.ASCENDED);
        k.setNoAi(true); // he holds still, so the arrow meets the seal where its orbit takes it (the seals orbit from their own tick)
        ServerPlayer p = AscendantKitTests.victim(h, new Vec3(2.5, 2, 12.5));
        RealmSeal s = seal(h, k, 0, new Vec3(8.5, 5, 9.5));
        RealmSeal other = seal(h, k, 1, new Vec3(12.5, 5, 9.5));
        h.runAfterDelay(2, () -> {
            DifficultyWiringTests.near(h, RealmSeal.SEAL_BASE, s.getMaxHealth(), 1e-4, "26 at tier I, solo");
            CoreTests.eq(h, Realm.ELEMENTS, s.realm(), "seal 0: the Elements");
            h.assertTrue(k.isAlly(s), "his ally: his zones pass it by");
            h.assertFalse(k.isEnemy(s), "no enemy of his");
            h.assertFalse(s.getType().canSerialize(), "never saved: its type is noSave, so a chunk's unload takes it away");
            h.assertFalse(s.getType().canSummon(), "never summoned");
            h.assertFalse(s.canChangeDimensions(h.getLevel(), h.getLevel()), "no portal takes it");
            h.assertFalse(((Entity) s) instanceof net.minecraft.world.entity.Mob, "no mob, no minion");
            s.invulnerableTime = 0;
            h.assertFalse(s.hurt(k.damageSources().mobAttack(k), 10f), "his blow refused");
            s.invulnerableTime = 0;
            h.assertFalse(s.hurt(other.damageSources().mobAttack(other), 10f), "another seal's refused");
            com.celestialascent.boss.CelestialBoss titan = com.celestialascent.titans.Titans.FROST_TITAN.get().create(h.getLevel());
            s.invulnerableTime = 0;
            h.assertFalse(s.hurt(titan.damageSources().mobAttack(titan), 10f), "another boss's blow refused");
            titan.discard();
            com.celestialascent.boss.BossMinion shard = com.celestialascent.titans.Titans.FROST_SHARDLING.get().create(h.getLevel());
            s.invulnerableTime = 0;
            h.assertFalse(s.hurt(shard.damageSources().mobAttack(shard), 10f), "a boss minion's blow refused");
            shard.discard();
            DifficultyWiringTests.near(h, 26, s.getHealth(), 1e-4, "untouched");
            s.invulnerableTime = 0;
            h.assertTrue(s.hurt(p.damageSources().playerAttack(p), 10f), "a player's blow lands");
            DifficultyWiringTests.near(h, 16, s.getHealth(), 1e-4, "10 off");
            // An arrow of the player's, shot at it from 3 blocks.
            ServerLevel level = h.getLevel();
            Arrow arrow = new Arrow(level, p, new ItemStack(Items.ARROW), null);
            Vec3 from = s.position().add(0, 0.5, -3);
            arrow.setPos(from.x, from.y, from.z);
            arrow.setDeltaMovement(0, 0, 2.5);
            arrow.setBaseDamage(4);
            s.invulnerableTime = 0;
            level.addFreshEntity(arrow);
        });
        h.runAfterDelay(12, () -> {
            h.assertTrue(s.getHealth() < 16 - 1e-3, "the arrow struck it: " + s.getHealth());
            h.succeed();
        });
    }

    /**
     * Kept by his knight, a seal orbits him 6 blocks out at his chest's height; given up (he keeps it no more) it is
     * discarded at its next tick, with no death and nothing dropped. A seal he keeps goes the same way when he is removed
     * (discarded, not killed). The sky open over the test (skyAccess): with his AI on, the giant grows and flies above the
     * template's ceiling.
     */
    @GameTest(template = CoreTests.FLOOR, batch = SEALS, timeoutTicks = 120, skyAccess = true)
    public static void aSealOrbitsHimAndGoesWhenHeLetsGo(GameTestHelper h) {
        FirstAscendant k = AscendantKitTests.knight(h, new BlockPos(8, 2, 8), FirstAscendant.ASCENDED);
        RealmSeal s = seal(h, k, 2, new Vec3(8.5, 5, 14.5));
        h.runAfterDelay(10, () -> {
            double flat = Math.hypot(s.getX() - k.getX(), s.getZ() - k.getZ());
            DifficultyWiringTests.near(h, RealmSeal.ORBIT_RADIUS, flat, 0.05, "6 out");
            double chest = k.getY() + k.getBbHeight() * RealmSeal.ORBIT_CHEST - s.getBbHeight() / 2;
            DifficultyWiringTests.near(h, chest, s.getY(), 0.05, "at his chest's height");
            k.finale().letSealsGo();
        });
        RealmSeal[] kept = new RealmSeal[1];
        h.runAfterDelay(12, () -> {
            h.assertTrue(s.isRemoved(), "discarded once he lets it go");
            CoreTests.eq(h, Entity.RemovalReason.DISCARDED, s.getRemovalReason(), "discarded, not killed");
            kept[0] = seal(h, k, 3, new Vec3(8.5, 5, 2.5));
            k.discard(); // he is removed, not killed
        });
        h.runAfterDelay(14, () -> {
            h.assertTrue(kept[0].isRemoved(), "the seal he kept goes once he is removed");
            CoreTests.eq(h, Entity.RemovalReason.DISCARDED, kept[0].getRemovalReason(), "discarded with him, not killed");
            h.succeed();
        });
    }

    /**
     * The seals' health is 26 solo at tier I, Standard ({@link RealmSeal#SEAL_BASE}), times his group's factor, his tier's
     * health and his preset's own (Relaxed: 0.7 of Standard's), and nothing else (decision G): the hardest case, one
     * player at tier V on Finale, is 58.5; neither the config's health multipliers (a global healthMultiplier of 3, his
     * own section's health of 2) nor his gear scaling (an armed player far beyond his reference gear) change it. His
     * group's factor is pinned with health per player on (0.5): every player his rescale counts adds half, a player of a
     * test beside this one among them if near enough. Every difficulty value comes through his retune (the GameTest hook
     * that stands in for the server's config, which the batch's tests share): the preset by BossTuning.forPreset, the
     * global multiplier and his section by BossTuning.resolve's Globals and Overrides, as the config's would be resolved,
     * so no config value is touched; the kit's tuning is put back after each. The sky open over the test (skyAccess): his
     * AI is on, and the giant flies above the template's ceiling.
     */
    @GameTest(template = CoreTests.FLOOR, batch = SEALS, skyAccess = true)
    public static void theSealsHealthScalesWithHim(GameTestHelper h) {
        FirstAscendant k = AscendantKitTests.knight(h, new BlockPos(8, 2, 8), FirstAscendant.ASCENDED);
        DifficultyWiringTests.near(h, 26, RealmSeal.healthFor(k), 1e-3, "26 at tier I, solo, Standard");
        k.setAscensionTier(AscensionTier.III);
        float standard = RealmSeal.healthFor(k);
        DifficultyWiringTests.near(h, 26 * AscensionTier.III.health(), standard, 1e-3, "tier III's health multiplier");
        k.retune(BossTuning.forPreset(Preset.RELAXED).withPerPlayer(0)); // Relaxed as the config gives it, his tier on top
        DifficultyWiringTests.near(h, 0.7 * standard, RealmSeal.healthFor(k), 1e-3, "Relaxed: 0.7 of the Standard seal's health");
        // The config's health multipliers: a global healthMultiplier of 3, then his own section's health of 2.
        k.retune(BossTuning.resolve(Preset.STANDARD, new BossTuning.Globals(3.0, 1.0, 0, true), BossTuning.Overrides.NONE)
                .withGearScaling(0).withMinFightShare(0));
        DifficultyWiringTests.near(h, 3 * AscensionTier.III.health(), k.tuning().health(), 1e-6, "his tuning carries the global x3");
        DifficultyWiringTests.near(h, standard, RealmSeal.healthFor(k), 1e-3, "a global healthMultiplier changes nothing");
        k.retune(BossTuning.resolve(Preset.STANDARD, BossTuning.Globals.DEFAULT, new BossTuning.Overrides(2.0, -1, -1, 0, 0, -1))
                .withPerPlayer(0));
        DifficultyWiringTests.near(h, 2 * AscensionTier.III.health(), k.tuning().health(), 1e-6, "his tuning carries his section's x2");
        DifficultyWiringTests.near(h, standard, RealmSeal.healthFor(k), 1e-3, "his own section's health changes nothing");
        // The hardest case: one player, tier V (x1.8), Finale (x1.25).
        k.setAscensionTier(AscensionTier.V);
        k.retune(BossTuning.forPreset(Preset.FINALE).withPerPlayer(0));
        DifficultyWiringTests.near(h, 58.5, RealmSeal.healthFor(k), 1e-3, "tier V on Finale, solo: 58.5, three hits of 20 a seal");
        k.setAscensionTier(AscensionTier.III);
        k.retune(BossTuning.legacy().withPerPlayer(0)); // the kit's tuning again
        DifficultyWiringTests.near(h, standard, RealmSeal.healthFor(k), 1e-3, "Standard at tier III again");
        ServerPlayer armed = AscendantKitTests.victim(h, new Vec3(4.5, 2, 8.5));
        AscendantKitTests.victim(h, new Vec3(12.5, 2, 8.5));
        k.retune(BossTuning.legacy().withPerPlayer(0.5)); // rescales at once: the players near him counted
        int n = k.participants().size();
        h.assertTrue(n >= 2, "both players counted: " + n);
        DifficultyWiringTests.near(h, 26 * (1 + 0.5 * (n - 1)) * AscensionTier.III.health(), RealmSeal.healthFor(k), 1e-3,
                "his group's factor: half again for each player past the first");
        // His gear scaling: one of them armed far beyond the gear he expects (a tenth of his reference gear).
        DifficultyWiringTests.ascendant(h, armed, false);
        k.retune(BossTuning.legacy().withPerPlayer(0).withGearScaling(1).withReferenceGear(0.1));
        double gear = k.gearMultipliers().health();
        h.assertTrue(gear > 1.05, "his gear scaling raises his health: x" + gear);
        DifficultyWiringTests.near(h, standard, RealmSeal.healthFor(k), 1e-3, "his gear scaling changes nothing");
        k.retune(BossTuning.legacy().withPerPlayer(0)); // the kit's tuning again
        h.succeed();
    }
}

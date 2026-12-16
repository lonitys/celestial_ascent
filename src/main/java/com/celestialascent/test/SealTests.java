package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.ascendant.Ascendant;
import com.celestialascent.ascendant.FirstAscendant;
import com.celestialascent.ascendant.finale.RealmSeal;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.boss.difficulty.BossTuning;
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
        s.setUp(k, index, k.sealHealth());
        Vec3 at = h.absoluteVec(rel);
        s.moveTo(at.x, at.y, at.z, 0, 0);
        k.finale().keepSeal(s.getUUID());
        h.getLevel().addFreshEntity(s);
        TrialTestKit.afterTest(h, s::discard);
        return s;
    }

    /**
     * A seal takes a player's blow and a player's arrow; it refuses his blow (its own knight's), another boss's and another
     * seal's, and his zones never pick it (his ally). It is no minion, never saved, and its health at tier I, solo, is 30.
     * The template keeps its ceiling: his AI is off from before his first tick, so he neither grows nor flies.
     */
    @GameTest(template = CoreTests.FLOOR, batch = SEALS, timeoutTicks = 120)
    public static void aSealTakesAPlayersBlowsAndArrowsButNotHis(GameTestHelper h) {
        FirstAscendant k = AscendantKitTests.knight(h, new BlockPos(8, 2, 3), FirstAscendant.ASCENDED);
        k.setNoAi(true); // he holds still, so the arrow meets the seal where its orbit takes it (the seals orbit from their own tick)
        ServerPlayer p = AscendantKitTests.victim(h, new Vec3(2.5, 2, 12.5));
        RealmSeal s = seal(h, k, 0, new Vec3(8.5, 5, 9.5));
        RealmSeal other = seal(h, k, 1, new Vec3(12.5, 5, 9.5));
        h.runAfterDelay(2, () -> {
            DifficultyWiringTests.near(h, RealmSeal.BASE_HEALTH, s.getMaxHealth(), 1e-4, "30 at tier I, solo");
            CoreTests.eq(h, Realm.ELEMENTS, s.realm(), "seal 0: the Elements");
            h.assertTrue(k.isAlly(s), "his ally: his zones pass it by");
            h.assertFalse(k.isEnemy(s), "no enemy of his");
            h.assertFalse(s.shouldBeSaved(), "never saved");
            h.assertFalse(((Entity) s) instanceof net.minecraft.world.entity.Mob, "no mob, no minion");
            s.invulnerableTime = 0;
            h.assertFalse(s.hurt(k.damageSources().mobAttack(k), 10f), "his blow refused");
            s.invulnerableTime = 0;
            h.assertFalse(s.hurt(other.damageSources().mobAttack(other), 10f), "another seal's refused");
            com.celestialascent.boss.CelestialBoss titan = com.celestialascent.titans.Titans.FROST_TITAN.get().create(h.getLevel());
            s.invulnerableTime = 0;
            h.assertFalse(s.hurt(titan.damageSources().mobAttack(titan), 10f), "another boss's blow refused");
            titan.discard();
            DifficultyWiringTests.near(h, 30, s.getHealth(), 1e-4, "untouched");
            s.invulnerableTime = 0;
            h.assertTrue(s.hurt(p.damageSources().playerAttack(p), 10f), "a player's blow lands");
            DifficultyWiringTests.near(h, 20, s.getHealth(), 1e-4, "10 off");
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
            h.assertTrue(s.getHealth() < 20 - 1e-3, "the arrow struck it: " + s.getHealth());
            h.succeed();
        });
    }

    /**
     * Kept by his knight, a seal orbits him 6 blocks out at his chest's height; given up (he keeps it no more) it is
     * discarded at its next tick, with no death and nothing dropped. The sky open over the test (skyAccess): with his AI
     * on, the giant grows and flies above the template's ceiling.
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
        h.runAfterDelay(12, () -> {
            h.assertTrue(s.isRemoved(), "discarded once he lets it go");
            CoreTests.eq(h, Entity.RemovalReason.DISCARDED, s.getRemovalReason(), "discarded, not killed");
            h.succeed();
        });
    }

    /**
     * The seals' health scales with his group health and his tier's health, from 30 solo at tier I (decision G). His group's
     * factor is pinned with health per player on (0.5): every player his rescale counts adds half, a player of a test
     * beside this one among them if near enough. The sky open over the test (skyAccess): his AI is on, and the giant flies
     * above the template's ceiling.
     */
    @GameTest(template = CoreTests.FLOOR, batch = SEALS, skyAccess = true)
    public static void theSealsHealthScalesWithHim(GameTestHelper h) {
        FirstAscendant k = AscendantKitTests.knight(h, new BlockPos(8, 2, 8), FirstAscendant.ASCENDED);
        DifficultyWiringTests.near(h, 30, k.sealHealth(), 1e-3, "30 at tier I, solo");
        k.setAscensionTier(AscensionTier.III);
        DifficultyWiringTests.near(h, 30 * AscensionTier.III.health(), k.sealHealth(), 1e-3, "tier III's health multiplier");
        DifficultyWiringTests.near(h, 30 * (k.getMaxHealth() / k.healBase()) * k.activeTier().health(), k.sealHealth(), 1e-3, "his group's factor too");
        AscendantKitTests.victim(h, new Vec3(4.5, 2, 8.5));
        AscendantKitTests.victim(h, new Vec3(12.5, 2, 8.5));
        k.retune(BossTuning.legacy().withPerPlayer(0.5)); // rescales at once: the players near him counted
        int n = k.participants().size();
        h.assertTrue(n >= 2, "both players counted: " + n);
        DifficultyWiringTests.near(h, 30 * (1 + 0.5 * (n - 1)) * AscensionTier.III.health(), k.sealHealth(), 1e-3,
                "his group's factor: half again for each player past the first");
        h.succeed();
    }
}

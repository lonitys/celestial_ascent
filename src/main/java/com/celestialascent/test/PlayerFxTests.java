package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.armor.AbilityTargets;
import com.celestialascent.armor.PlayerFx;
import com.celestialascent.core.Fx2;
import com.celestialascent.empire.Empire;
import com.celestialascent.empire.SentinelConstruct;
import com.celestialascent.empire.ShieldDrone;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/** The shared parts of the set abilities 2.0 (decisions C.4, C.5): player Fx and the boss limits' helper. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class PlayerFxTests {
    private PlayerFxTests() {}

    static final String FX = "c1_fx";

    /** Whether sending this spec throws (development's guard), as BossFx.prepare does for a boss's effect. */
    static boolean refused(ServerPlayer p, Fx2.Spec spec) {
        try {
            PlayerFx.send(p, spec);
            return false;
        } catch (IllegalArgumentException expected) {
            return true;
        }
    }

    /**
     * Decision C.4: an effect goes out under the player's entity id, seeded, logged with the player among its receivers (a
     * mock player has no channel, so nothing is really sent); a wave with no horizontal direction, a bolt of no length and
     * an effect outside the world border are refused as a boss's are.
     */
    @GameTest(template = CoreTests.FLOOR, batch = FX)
    public static void playerFxSendsToTheOwnerAndKeepsTheGuards(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 4.5));
        try {
            int before = PlayerFx.sentBy(p).size();
            Fx2.Spec sent = PlayerFx.send(p, Fx2.pool(p.position(), 3, 20).material(Fx2.Material.LIGHT));
            h.assertTrue(sent != null && sent.seed() != 0, "sent, with a seed");
            List<PlayerFx.Sent> mine = PlayerFx.sentBy(p);
            CoreTests.eq(h, before + 1, mine.size(), "one effect more under the player");
            PlayerFx.Sent last = mine.get(mine.size() - 1);
            h.assertTrue(last.to().contains(p.getUUID()), "the player gets its own effect");
            CoreTests.eq(h, sent, last.spec(), "as it was sent");
            Vec3 at = p.position();
            h.assertTrue(refused(p, Fx2.wave(at, at.add(0, 4, 0), 1, 1, 20)), "a wave with no horizontal direction");
            h.assertTrue(refused(p, Fx2.bolt(at, at, 8)), "a bolt of no length");
            Vec3 out = new Vec3(h.getLevel().getWorldBorder().getMaxX() + 10, at.y, at.z);
            h.assertTrue(refused(p, Fx2.pool(out, 3, 20)), "an effect outside the world border");
        } finally {
            CoreTests.removePlayers(h, p);
        }
        h.succeed();
    }

    /** Decision C.5: every CelestialBoss is a boss for the limits, minor or not; minions and zombies are not; who is a monster. */
    @GameTest(template = CoreTests.FLOOR, batch = FX)
    public static void abilityTargetsTellBossesAndMonsters(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 4.5));
        SentinelConstruct boss = Empire.SENTINEL.get().create(h.getLevel());
        SentinelConstruct guard = Empire.SENTINEL.get().create(h.getLevel());
        ShieldDrone drone = Empire.SHIELD_DRONE.get().create(h.getLevel());
        Zombie zombie = h.spawn(EntityType.ZOMBIE, new BlockPos(8, 2, 8));
        Villager villager = h.spawn(EntityType.VILLAGER, new BlockPos(10, 2, 8));
        try {
            guard.setMinorBoss(true);
            h.assertTrue(AbilityTargets.boss(boss) && AbilityTargets.boss(guard), "a boss and a minor boss are bosses");
            h.assertFalse(AbilityTargets.boss(drone) || AbilityTargets.boss(zombie) || AbilityTargets.boss(p), "a minion, a zombie, a player are not");
            h.assertTrue(AbilityTargets.monster(p, zombie) && AbilityTargets.monster(p, drone), "a zombie and a minion are monsters");
            h.assertFalse(AbilityTargets.monster(p, villager) || AbilityTargets.monster(p, p), "a villager and the player are not");
            h.assertTrue(AbilityTargets.monstersNear(p, h.absoluteVec(new Vec3(8.5, 2, 8.5)), 2).contains(zombie), "the zombie is near its own spot");
            h.assertFalse(AbilityTargets.monstersNear(p, h.absoluteVec(new Vec3(8.5, 2, 8.5)), 2).contains(villager), "the villager never");
        } finally {
            boss.discard();
            guard.discard();
            drone.discard();
            zombie.discard();
            villager.discard();
            CoreTests.removePlayers(h, p);
        }
        h.succeed();
    }
}

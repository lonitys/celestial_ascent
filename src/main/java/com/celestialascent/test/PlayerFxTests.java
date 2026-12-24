package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.armor.AbilityTargets;
import com.celestialascent.armor.PlayerFx;
import com.celestialascent.ascendant.Ascendant;
import com.celestialascent.ascendant.finale.RealmSeal;
import com.celestialascent.core.Fx2;
import com.celestialascent.empire.Empire;
import com.celestialascent.empire.SentinelConstruct;
import com.celestialascent.empire.ShieldDrone;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.Collections;
import java.util.List;
import java.util.UUID;

/** The shared parts of the set abilities 2.0 (decisions C.4, C.5): player Fx and the boss limits' helper. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class PlayerFxTests {
    private PlayerFxTests() {}

    static final String FX = "c1_fx";

    /** Whether sending this spec under {@code owner} throws (development's guards), as BossFx.prepare does for a boss's effect. */
    static boolean refused(Entity owner, Fx2.Spec spec) {
        try {
            PlayerFx.send(owner, spec);
            return false;
        } catch (IllegalArgumentException expected) {
            return true;
        }
    }

    /**
     * Decision C.4: an effect goes out under the player's entity id, seeded, logged with the player among its receivers (a
     * mock player has no channel, so nothing is really sent); a wave with no horizontal direction and a bolt of no length
     * are refused as a boss's are, and so are an effect longer than 3 s and a boss as the owner; an effect past the world
     * border is left out without a throw (decision R23), and by a shrunk border the parts inside it go out while a part
     * past it and a line across it do not (the border put back however it ends); a fake player's effect goes to no one. A
     * second player beside the owner, once it tracks the owner, is a receiver too (the trackers' path).
     */
    @GameTest(template = CoreTests.FLOOR, batch = FX)
    public static void playerFxSendsToTheOwnerAndKeepsTheGuards(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 4.5));
        ServerPlayer q = Bosses2Tests.survivalPlayer(h, new Vec3(6.5, 2, 4.5));
        SentinelConstruct boss = Empire.SENTINEL.get().create(h.getLevel());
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
            int logged = PlayerFx.sentBy(p).size();
            h.assertTrue(!refused(p, Fx2.pool(out, 3, 20)) && PlayerFx.sentBy(p).size() == logged,
                    "an effect outside the world border is left out, not thrown");
            WorldBorder border = h.getLevel().getWorldBorder();
            double centreX = border.getCenterX(), centreZ = border.getCenterZ(), size = border.getSize();
            try {
                border.setCenter(at.x - 7, at.z); // 20 across: its east edge 3 blocks east of the player
                border.setSize(20);
                int n = PlayerFx.sentBy(p).size();
                Fx2.Spec inside = PlayerFx.send(p, Fx2.pool(at, 1, 20).material(Fx2.Material.LIGHT));
                Fx2.Spec across = PlayerFx.send(p, Fx2.beam(at, at.add(5, 0, 0), 0.3, 20));
                Fx2.Spec past = PlayerFx.send(p, Fx2.pool(at.add(5, 0, 0), 1, 20));
                Fx2.Spec alsoInside = PlayerFx.send(p, Fx2.beam(at, at.add(-2, 1, 0), 0.3, 20));
                h.assertTrue(inside != null && alsoInside != null && across == null && past == null,
                        "by a shrunk border the parts inside it go out, a line across it and a part past it not, and nothing throws");
                CoreTests.eq(h, n + 2, PlayerFx.sentBy(p).size(), "the two parts inside logged, the two past the border not");
            } finally {
                border.setCenter(centreX, centreZ);
                border.setSize(size);
            }
            h.assertTrue(refused(p, Fx2.pool(at, 3, PlayerFx.MAX_LIFE + 1)), "an effect longer than 3 s");
            h.assertFalse(refused(p, Fx2.pool(at, 3, PlayerFx.MAX_LIFE)), "an effect of 3 s");
            h.assertTrue(refused(boss, Fx2.pool(at, 3, 20)), "a boss as the owner (its own BossFx ids would collide)");
            FakePlayer fake = FakePlayerFactory.getMinecraft(h.getLevel());
            h.assertTrue(PlayerFx.send(fake, Fx2.pool(at, 3, 20)) != null, "a fake player's effect is sent");
            List<PlayerFx.Sent> fakes = PlayerFx.sentBy(fake);
            CoreTests.eq(h, List.of(), fakes.get(fakes.size() - 1).to(), "to no one: a fake player is no receiver");
            // q as a client's player would be: its chunk view moved onto the test (a move packet does this), its nearest
            // chunks sent (a mock connection never ticks, so nothing sends them by itself), the move seen again: it now
            // tracks the owner, and the trackers' path runs.
            h.getLevel().getChunkSource().move(q);
            q.connection.chunkSender.sendNextChunks(q);
            h.getLevel().getChunkSource().move(q);
            h.assertTrue(PlayerFx.send(p, Fx2.pool(at, 3, 20).material(Fx2.Material.LIGHT)) != null, "sent with a second player beside the owner");
            List<PlayerFx.Sent> again = PlayerFx.sentBy(p);
            List<UUID> to = again.get(again.size() - 1).to();
            CoreTests.eq(h, 1, Collections.frequency(to, q.getUUID()), "the player beside it, tracking the owner, once: " + to);
            CoreTests.eq(h, 1, Collections.frequency(to, p.getUUID()), "the owner once: " + to);
        } finally {
            boss.discard();
            CoreTests.removePlayers(h, p, q);
        }
        h.succeed();
    }

    /**
     * Decisions C.5 and R11: every CelestialBoss is a boss for the limits, minor or not, and so is a vanilla boss (the
     * Wither, by the boss tags); minions and zombies are not. Who is a monster: not a villager, the player, a realm seal (no
     * Enemy) or a zombie on the player's team; and only within the radius.
     */
    @GameTest(template = CoreTests.FLOOR, batch = FX)
    public static void abilityTargetsTellBossesAndMonsters(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 4.5));
        SentinelConstruct boss = Empire.SENTINEL.get().create(h.getLevel());
        SentinelConstruct guard = Empire.SENTINEL.get().create(h.getLevel());
        ShieldDrone drone = Empire.SHIELD_DRONE.get().create(h.getLevel());
        WitherBoss wither = EntityType.WITHER.create(h.getLevel());
        RealmSeal seal = Ascendant.REALM_SEAL.get().create(h.getLevel());
        Zombie zombie = h.spawn(EntityType.ZOMBIE, new BlockPos(8, 2, 8));
        Zombie far = h.spawn(EntityType.ZOMBIE, new BlockPos(12, 2, 8)); // in monstersNear's query box, 3.7 blocks off
        Zombie mate = h.spawn(EntityType.ZOMBIE, new BlockPos(4, 2, 10));
        Villager villager = h.spawn(EntityType.VILLAGER, new BlockPos(10, 2, 8));
        Scoreboard board = h.getLevel().getScoreboard();
        PlayerTeam team = board.getPlayerTeam("c1_fx_mates") != null ? board.getPlayerTeam("c1_fx_mates") : board.addPlayerTeam("c1_fx_mates");
        try {
            guard.setMinorBoss(true);
            h.assertTrue(AbilityTargets.boss(boss) && AbilityTargets.boss(guard), "a boss and a minor boss are bosses");
            h.assertTrue(AbilityTargets.boss(wither), "a Wither is a boss (the boss tags)");
            h.assertFalse(AbilityTargets.boss(drone) || AbilityTargets.boss(zombie) || AbilityTargets.boss(p), "a minion, a zombie, a player are not");
            h.assertTrue(AbilityTargets.monster(p, zombie) && AbilityTargets.monster(p, drone), "a zombie and a minion are monsters");
            h.assertFalse(AbilityTargets.monster(p, villager) || AbilityTargets.monster(p, p), "a villager and the player are not");
            h.assertTrue(AbilityTargets.monstersNear(p, h.absoluteVec(new Vec3(8.5, 2, 8.5)), 2).contains(zombie), "the zombie is near its own spot");
            h.assertFalse(AbilityTargets.monstersNear(p, h.absoluteVec(new Vec3(8.5, 2, 8.5)), 2).contains(villager), "the villager never");
            h.assertTrue(AbilityTargets.monster(p, far), "the far zombie is a monster");
            h.assertFalse(AbilityTargets.monstersNear(p, h.absoluteVec(new Vec3(8.5, 2, 8.5)), 2).contains(far), "but beyond the radius");
            h.assertFalse(AbilityTargets.monster(p, seal), "a realm seal is no monster (no Enemy)");
            h.assertTrue(AbilityTargets.monster(p, mate), "a zombie is a monster");
            board.addPlayerToTeam(p.getScoreboardName(), team);
            board.addPlayerToTeam(mate.getScoreboardName(), team);
            h.assertFalse(AbilityTargets.monster(p, mate), "but not one on the player's team");
        } finally {
            board.removePlayerTeam(team);
            boss.discard();
            guard.discard();
            drone.discard();
            wither.discard();
            seal.discard();
            zombie.discard();
            far.discard();
            mate.discard();
            villager.discard();
            CoreTests.removePlayers(h, p);
        }
        h.succeed();
    }
}

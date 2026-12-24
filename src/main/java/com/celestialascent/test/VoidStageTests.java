package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.abyss.VoidAbilities;
import com.celestialascent.armor.ArmorSets;
import com.celestialascent.armor.PlayerFx;
import com.celestialascent.armor.PlayerStamps;
import com.celestialascent.core.Fx2;
import com.celestialascent.core.Fx2Hits;
import com.celestialascent.empire.Empire;
import com.celestialascent.empire.SentinelConstruct;
import com.celestialascent.evolution.Stages;
import com.celestialascent.trial.TrialRun;
import com.celestialascent.trial.TrialStash;
import com.celestialascent.zenith.FallRescue;
import com.celestialascent.zenith.ZenithFallDamage;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** The Void set's stage IV and V abilities (spec §2.2): the Void Rift and the Void Shroud, and their limits. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class VoidStageTests {
    private VoidStageTests() {}

    static final String VOID = "c1_void", VOID_RUN = "c1_void_run";
    /** The scoreboard team of the rift test's third wearer and a monster beside its rift. */
    static final String RIFT_MATES = "c1_rift_mates";

    static void wearVoid(ServerPlayer p, int stage) {
        for (String piece : List.of("helmet", "chestplate", "leggings", "boots")) {
            ItemStack s = BenchGear.enchanted(p.serverLevel(), "celestialascent:void_" + piece, null, 0);
            s.set(Stages.STAGE.get(), stage);
            p.setItemSlot(p.getEquipmentSlotForItem(s), s);
        }
        ArmorSets.syncBonuses(p);
    }

    static void tick(ServerPlayer p) {
        ArmorSets.onTick(new PlayerTickEvent.Post(p));
    }

    /** The player's persisted data (Player.PERSISTED_NBT_TAG), where the Void Shroud keeps its time. */
    static CompoundTag persisted(ServerPlayer p) {
        return p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
    }

    /** Writes the time of the player's last Void Shroud into its persisted data, as a Shroud at {@code at} would. */
    static void lastShroud(ServerPlayer p, long at) {
        CompoundTag data = persisted(p);
        data.putLong(VoidAbilities.SHROUD_KEY, at);
        p.getPersistentData().put(Player.PERSISTED_NBT_TAG, data);
    }

    /** A NoAi zombie standing on the floor (a NoAi mob never moves, so the test says it stands: the rift pulls only those). */
    static Zombie standingZombie(GameTestHelper h, Vec3 at) {
        Zombie z = h.spawn(EntityType.ZOMBIE, at);
        z.setNoAi(true);
        z.setOnGround(true);
        return z;
    }

    /** The height of the rift's platform blocks, inside the template: their top 4 blocks over the floor's. */
    static final int EDGE_Y = 5;

    /**
     * Void Rift (set stage IV): the dash leaves a rift at its start for 2 s; each of the player's set ticks pulls a
     * monster standing within 5 blocks toward it, not one just outside them (its box 5.2 off), never a boss; its look
     * is a void vortex with a rim of twelve beams, all of it living the rift's 2 s (by a world border the rim keeps
     * only the beams inside it: {@link #rimByABorder}); none for an Ascendant wearer's dash. Rifts never add up: a
     * monster within reach of two takes one pull, from the nearest (another wearer's, 2 blocks off). A logout takes the
     * rift's spot with it (a stamp forged after the logout finds none). The nearest counts only rifts whose owner may
     * pull the monster: one on a third wearer's scoreboard team, nearer that wearer's rift, is still pulled by the
     * player's. Taking a piece off closes the wearer's rift (onUnequip): a monster nearer it is the player's rift's to
     * pull at once. One rift every 5 s (decision R15): a dash 50 ticks after it works but opens none; one 100 ticks
     * after it opens one. That one opens a block past a platform's edge, over open air (the dash then carries its
     * player off), with a husk (a zombie the sun does not burn, its physics running) 4 blocks from the edge; so does
     * another wearer's at the same time, far off, at a platform of packed ice. On the stone the speed cap binds: the
     * speed a pull leaves builds to RIFT_MAX_SPEED and no faster (uncapped, the land's pull would build it to 0.33 a
     * tick). On the ice the pull is scaled by the ice's friction, so the husk never goes much faster than the land's
     * settled speed with one scaled pull (about 0.2; unscaled, the pull would build it to the cap). The pull keeps each
     * husk's whole drift on its ground, so after the rifts' 2 s each stands near its edge, on its platform, on its
     * side. One flat schedule, registered at setup; the cleanup (players, mobs, the team, the platforms) runs however
     * the test ends.
     */
    @GameTest(template = CoreTests.FLOOR, batch = VOID, timeoutTicks = 160)
    public static void voidRiftPullsMonstersIn(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 8.5));
        ServerPlayer asc = Bosses2Tests.survivalPlayer(h, new Vec3(12.5, 2, 12.5));
        ServerPlayer other = Bosses2Tests.survivalPlayer(h, new Vec3(3.5, 2, 8.5));
        ServerPlayer iced = Bosses2Tests.survivalPlayer(h, new Vec3(12.5, 2, 4.5));
        Zombie zombie = standingZombie(h, new Vec3(5.5, 2, 8.5)), outside = standingZombie(h, new Vec3(14, 2, 8.5));
        SentinelConstruct boss = h.spawn(Empire.SENTINEL.get(), new BlockPos(8, 2, 4));
        boss.setNoAi(true);
        boss.skipIntro();
        Map<BlockPos, BlockState> before = new HashMap<>();
        for (int x = 0; x <= 4; x++) { // two platforms, 4 blocks over the floor: stone to its +x edge at x 5, at z 0 to 3;
            for (int z = 0; z <= 2; z++) { // packed ice from its -x edge at x 7, at z 13 to 16
                for (BlockPos b : List.of(new BlockPos(x, EDGE_Y, z), new BlockPos(x + 7, EDGE_Y, z + 13))) {
                    before.put(b, h.getBlockState(b));
                    h.setBlock(b, b.getX() < 5 ? Blocks.STONE : Blocks.PACKED_ICE);
                }
            }
        }
        Husk onStone = h.spawnWithNoFreeWill(EntityType.HUSK, new Vec3(1, EDGE_Y + 1, 1.5));
        Husk onIce = h.spawnWithNoFreeWill(EntityType.HUSK, new Vec3(11, EDGE_Y + 1, 14.5));
        // a third wearer with a name of its own (the survival players share one, and a team holds names), its rift nearer
        // two monsters than the player's: one on its team, one it holds until it takes a piece off
        ServerPlayer mate = TrialTestKit.namedPlayerOnFloor(h, "c1-rift-mate", new Vec3(4.5, 2, 13.5));
        Zombie teamed = standingZombie(h, new Vec3(5.0, 2, 11.2)), held = standingZombie(h, new Vec3(6.2, 2, 11.6));
        Scoreboard board = h.getLevel().getScoreboard();
        PlayerTeam team = board.getPlayerTeam(RIFT_MATES) != null ? board.getPlayerTeam(RIFT_MATES) : board.addPlayerTeam(RIFT_MATES);
        board.addPlayerToTeam(mate.getScoreboardName(), team);
        board.addPlayerToTeam(teamed.getScoreboardName(), team);
        TrialTestKit.afterTest(h, () -> {
            CoreTests.removePlayers(h, p, asc, other, iced, mate);
            for (var e : List.of(zombie, outside, boss, onStone, onIce, teamed, held)) e.discard();
            if (board.getPlayerTeam(RIFT_MATES) != null) board.removePlayerTeam(board.getPlayerTeam(RIFT_MATES));
            before.forEach(h::setBlock);
        });
        wearVoid(p, 4);
        wearVoid(other, 4);
        wearVoid(iced, 4);
        wearVoid(mate, 4);
        tick(mate); // its set is worn (ArmorSets' record), so taking a piece off later is an unequip
        rimByABorder(h);
        int fx = PlayerFx.sentBy(p).size();
        ArmorSets.onKey(p, 0);
        Vec3 rift = VoidAbilities.riftAt(p);
        h.assertTrue(rift != null, "the dash left a rift");
        List<Fx2.Spec> look = PlayerFx.sentBy(p).subList(fx, PlayerFx.sentBy(p).size()).stream().map(PlayerFx.Sent::spec).toList();
        h.assertTrue(look.stream().anyMatch(s -> s.material() == Fx2.Material.VOID), "its void look");
        List<Fx2.Spec> rim = look.stream().filter(s -> s.kind() == Fx2.Kind.BEAM).toList();
        CoreTests.eq(h, VoidAbilities.RIM_BEAMS, rim.size(), "its rim: twelve beams");
        h.assertTrue(rim.stream().allMatch(s -> s.from().distanceTo(s.to()) > 1), "each beam a chord of the rim, none of no length");
        h.assertTrue(look.stream().allMatch(s -> Fx2Hits.life(s) == VoidAbilities.RIFT_TICKS), "the whole look, its rim too, lives as the rift: 2 s");
        for (var e : List.of(zombie, outside, boss)) e.setDeltaMovement(Vec3.ZERO);
        tick(p);
        Vec3 toward = rift.subtract(zombie.position());
        h.assertTrue(zombie.getDeltaMovement().horizontalDistance() > 0.1 && zombie.getDeltaMovement().dot(toward) > 0,
                "the zombie is pulled toward it");
        h.assertTrue(outside.getDeltaMovement().horizontalDistance() < 1e-6, "one just outside the 5 blocks is not");
        h.assertTrue(boss.getDeltaMovement().horizontalDistance() < 1e-6, "a boss is never pulled");
        ArmorSets.onKey(other, 0);
        Vec3 nearer = VoidAbilities.riftAt(other);
        h.assertTrue(nearer != null && nearer.distanceTo(zombie.position()) < rift.distanceTo(zombie.position()),
                "another wearer's rift, nearer the zombie");
        zombie.setDeltaMovement(Vec3.ZERO);
        tick(p);
        tick(other);
        Vec3 once = nearer.subtract(zombie.position()).multiply(1, 0, 1).normalize().scale(VoidAbilities.RIFT_PULL);
        h.assertTrue(zombie.getDeltaMovement().distanceTo(once) < 1e-4,
                "within reach of two rifts: one pull, from the nearest, not one from each: " + zombie.getDeltaMovement());
        CoreTests.removePlayers(h, other);
        PlayerStamps.stampEverywhere(other, h.getLevel().getGameTime()); // a rift stamp forged after the logout
        h.assertTrue(VoidAbilities.riftAt(other) == null, "a logout takes the rift's spot with it");
        PlayerStamps.onLogout(new PlayerEvent.PlayerLoggedOutEvent(other)); // the forged stamps go again
        TitanStageTests.wearAscendant(asc, 5);
        asc.setShiftKeyDown(true);
        ArmorSets.onKey(asc, 0);
        h.assertTrue(VoidAbilities.riftAt(asc) == null, "an Ascendant wearer's dash leaves no rift (amendment 2)");
        ArmorSets.onKey(mate, 0);
        Vec3 mates = VoidAbilities.riftAt(mate);
        h.assertTrue(mates != null && mates.distanceTo(teamed.position()) < rift.distanceTo(teamed.position())
                && mates.distanceTo(held.position()) < rift.distanceTo(held.position()), "the third wearer's rift, nearer both monsters");
        for (var e : List.of(teamed, held)) e.setDeltaMovement(Vec3.ZERO);
        tick(p);
        Vec3 toRift = rift.subtract(teamed.position()).multiply(1, 0, 1).normalize().scale(VoidAbilities.RIFT_PULL);
        h.assertTrue(teamed.getDeltaMovement().distanceTo(toRift) < 1e-4,
                "a monster on the third wearer's team, nearer its rift, is still the player's to pull: " + teamed.getDeltaMovement());
        h.assertTrue(held.getDeltaMovement().horizontalDistance() < 1e-6, "the one the third wearer's rift holds, the player's leaves");
        mate.setItemSlot(EquipmentSlot.FEET, ItemStack.EMPTY);
        tick(mate);
        h.assertTrue(VoidAbilities.riftAt(mate) == null, "taking a piece off closes the wearer's rift");
        held.setDeltaMovement(Vec3.ZERO);
        tick(mate);
        tick(p);
        toRift = rift.subtract(held.position()).multiply(1, 0, 1).normalize().scale(VoidAbilities.RIFT_PULL);
        h.assertTrue(held.getDeltaMovement().distanceTo(toRift) < 1e-4,
                "the closed rift holds the monster beside it no more: the player's pulls it now: " + held.getDeltaMovement());
        for (var e : List.of(teamed, held)) e.discard();
        board.removePlayerTeam(team);
        h.runAfterDelay(VoidAbilities.RIFT_TICKS + 1, () -> {
            zombie.setDeltaMovement(Vec3.ZERO);
            tick(p);
            h.assertTrue(VoidAbilities.riftAt(p) == null && zombie.getDeltaMovement().horizontalDistance() < 1e-6, "after 2 s it is gone");
        });
        h.runAfterDelay(50, () -> {
            h.assertFalse(p.isInvulnerableTo(p.damageSources().generic()), "50 ticks on, before the next dash: tangible");
            ArmorSets.onKey(p, 0);
            h.assertTrue(p.isInvulnerableTo(p.damageSources().generic()), "50 ticks after the rift the dash itself works");
            h.assertTrue(VoidAbilities.riftAt(p) == null, "but opens no rift: one every 5 s");
        });
        double[] fastest = {0, 0}; // the stone's and the ice's husk: the fastest across a pull leaves them, over the rifts' life
        Runnable gauge = () -> {
            fastest[0] = Math.max(fastest[0], onStone.getDeltaMovement().horizontalDistance());
            fastest[1] = Math.max(fastest[1], onIce.getDeltaMovement().horizontalDistance());
        };
        h.runAfterDelay(VoidAbilities.RIFT_GAP, () -> {
            h.assertTrue(onStone.onGround() && onIce.onGround(), "the husks stand on their platforms");
            p.moveTo(h.absoluteVec(new Vec3(6, EDGE_Y + 1, 1.5))); // a block past the stone's edge, open air under it
            ArmorSets.onKey(p, 0);
            h.assertTrue(VoidAbilities.riftAt(p) != null, "100 ticks after the rift a dash opens one again");
            p.moveTo(h.absoluteVec(new Vec3(8.5, 2, 8.5))); // the dash carries it off
            iced.moveTo(h.absoluteVec(new Vec3(6, EDGE_Y + 1, 14.5))); // a block past the ice's edge
            ArmorSets.onKey(iced, 0);
            h.assertTrue(VoidAbilities.riftAt(iced) != null, "the other wearer's rift at the ice");
            iced.moveTo(h.absoluteVec(new Vec3(12.5, 2, 4.5)));
            tick(p);
            tick(iced);
            gauge.run();
        });
        for (int t = 1; t < VoidAbilities.RIFT_TICKS; t++) {
            h.runAfterDelay(VoidAbilities.RIFT_GAP + t, () -> {
                tick(p);
                tick(iced);
                gauge.run();
            });
        }
        h.runAfterDelay(VoidAbilities.RIFT_GAP + VoidAbilities.RIFT_TICKS + 1, () -> {
            tick(p);
            tick(iced);
            h.assertTrue(VoidAbilities.riftAt(p) == null && VoidAbilities.riftAt(iced) == null, "the edges' rifts are gone after 2 s");
            h.assertTrue(fastest[0] > VoidAbilities.RIFT_MAX_SPEED - 1e-3 && fastest[0] <= VoidAbilities.RIFT_MAX_SPEED + 1e-9,
                    "on the stone the pull builds the husk's speed to its cap, and no faster: " + fastest[0]);
            h.assertTrue(fastest[1] < 0.21, "on the ice the friction-scaled pull keeps the husk near the land's settled speed, "
                    + "never near the cap " + VoidAbilities.RIFT_MAX_SPEED + ": " + fastest[1]);
            Vec3 stone = h.relativeVec(onStone.position()), ice = h.relativeVec(onIce.position());
            h.assertTrue(stone.x > 4 && ice.x < 8, "the husks were pulled to the edges: " + stone + ", " + ice);
            h.assertTrue(onStone.onGround() && Math.abs(stone.y - (EDGE_Y + 1)) < 1e-6 && stone.x < 5,
                    "the stone's husk stands on its platform, on its side of the edge: " + stone);
            h.assertTrue(onIce.onGround() && Math.abs(ice.y - (EDGE_Y + 1)) < 1e-6 && ice.x > 7,
                    "the ice's husk stands on its platform, on its side of the edge: " + ice);
            h.succeed();
        });
    }

    /**
     * A Void IV wearer dashes 3 blocks from a world border (the rift's rim of beams ends 5 blocks off it): the dash works
     * (tangible before, invulnerable and moving after) and opens its rift, and the rim keeps only its beams with both ends
     * inside the border, fewer than all but some (PlayerFx leaves the others out, decision R23). All in one call, so no
     * tick runs while the border is shrunk and no other test sees it; the border is put back and the wearer removed (its
     * rift with it) however it ends.
     */
    static void rimByABorder(GameTestHelper h) {
        ServerPlayer edge = Bosses2Tests.survivalPlayer(h, new Vec3(14.5, 2, 14.5));
        WorldBorder border = h.getLevel().getWorldBorder();
        double centreX = border.getCenterX(), centreZ = border.getCenterZ(), size = border.getSize();
        try {
            wearVoid(edge, 4);
            border.setCenter(edge.getX() - 17, edge.getZ()); // 40 across: its east edge 3 blocks east of the wearer
            border.setSize(40);
            h.assertFalse(edge.isInvulnerableTo(edge.damageSources().generic()), "by the border, before the dash: tangible");
            int fx = PlayerFx.sentBy(edge).size();
            ArmorSets.onKey(edge, 0);
            h.assertTrue(edge.isInvulnerableTo(edge.damageSources().generic()) && edge.getDeltaMovement().length() > 1
                    && VoidAbilities.riftAt(edge) != null, "by the border the dash works and opens its rift");
            List<Fx2.Spec> beams = PlayerFx.sentBy(edge).subList(fx, PlayerFx.sentBy(edge).size()).stream().map(PlayerFx.Sent::spec)
                    .filter(s -> s.kind() == Fx2.Kind.BEAM).toList();
            h.assertTrue(!beams.isEmpty() && beams.size() < VoidAbilities.RIM_BEAMS, "the rim keeps some of its beams, not all: " + beams.size());
            h.assertTrue(beams.stream().allMatch(s -> border.isWithinBounds(s.from().x, s.from().z) && border.isWithinBounds(s.to().x, s.to().z)),
                    "only beams inside the border");
        } finally {
            border.setCenter(centreX, centreZ);
            border.setSize(size);
            CoreTests.removePlayers(h, edge);
        }
    }

    /**
     * Void Shroud (set stage V): a death becomes 30 % of max health and 3 s of intangibility, to all but what bypasses
     * invulnerability and fixed costs (decision R16: a fall rescue's fifth is still paid); once every 5 minutes, ready
     * again after exactly 5 minutes and not a tick before; kept in the player's persisted data (saved with the player,
     * copied to the respawned one through restoreFrom); a time of a later clock is dropped at login, and at a death counts
     * as none; a second death within those minutes is a death; /kill is never undone. The dash's 12 invulnerable ticks let
     * the fixed costs through too (decision R22: a fall rescue's fifth is paid within them), the Ascendant set's dash's too
     * (its starving it refuses anyway: never hungry). The cleanup runs however the test ends.
     */
    @GameTest(template = CoreTests.FLOOR, batch = VOID, timeoutTicks = 100)
    public static void voidShroudCheatsDeathOnceInFiveMinutes(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 8.5));
        ServerPlayer four = Bosses2Tests.survivalPlayer(h, new Vec3(12.5, 2, 12.5));
        ServerPlayer killed = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 4.5));
        ServerPlayer ready = Bosses2Tests.survivalPlayer(h, new Vec3(12.5, 2, 4.5));
        ServerPlayer early = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 12.5));
        ServerPlayer later = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 12.5));
        ServerPlayer reborn = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 4.5));
        ServerPlayer dasher = Bosses2Tests.survivalPlayer(h, new Vec3(2.5, 2, 8.5));
        ServerPlayer ascDasher = Bosses2Tests.survivalPlayer(h, new Vec3(2.5, 2, 12.5));
        TrialTestKit.afterTest(h, () -> CoreTests.removePlayers(h, p, four, killed, ready, early, later, reborn, dasher, ascDasher));
        for (ServerPlayer q : List.of(p, four, killed, ready, early, later, dasher, ascDasher)) Bosses2Tests.hurtable(q);
        wearVoid(four, 4);
        four.hurt(four.damageSources().generic(), 1000);
        h.assertTrue(four.isDeadOrDying(), "set stage IV: a death");
        wearVoid(p, 5);
        long when = h.getLevel().getGameTime();
        p.hurt(p.damageSources().generic(), 1000);
        h.assertTrue(p.isAlive(), "set stage V: alive");
        GearScoreTests.near(h, p.getMaxHealth() * 0.3, p.getHealth(), 1e-3, "30 % of max health");
        h.assertTrue(p.isInvulnerableTo(p.damageSources().generic()), "intangible");
        h.assertFalse(p.isInvulnerableTo(p.damageSources().genericKill()), "but not to what bypasses invulnerability");
        CoreTests.eq(h, when, persisted(p).getLong(VoidAbilities.SHROUD_KEY), "the time kept in its persisted data");
        h.assertFalse(p.getPersistentData().contains(VoidAbilities.SHROUD_KEY), "not at the persistent data's top level (a death would lose it)");
        CompoundTag saved = new CompoundTag();
        p.saveWithoutId(saved);
        CoreTests.eq(h, when, saved.getCompound("NeoForgeData").getCompound(Player.PERSISTED_NBT_TAG).getLong(VoidAbilities.SHROUD_KEY),
                "saved with the player: a logout keeps it");
        reborn.restoreFrom(p, false); // what PlayerList.respawn does after a death
        CoreTests.eq(h, when, persisted(reborn).getLong(VoidAbilities.SHROUD_KEY), "copied to the respawned player: a death keeps it");
        h.assertFalse(p.isInvulnerableTo(ZenithFallDamage.of(h.getLevel())), "intangible, but not to a fixed cost");
        float health = p.getHealth();
        FallRescue.pay(p);
        GearScoreTests.near(h, health - Math.min(p.getMaxHealth() / 5, health - 1), p.getHealth(), 1e-3,
                "a fall rescue during the 3 s still costs its fifth");
        wearVoid(dasher, 1);
        ArmorSets.onKey(dasher, 0);
        h.assertTrue(dasher.isInvulnerableTo(dasher.damageSources().generic()), "the dash's 12 ticks: invulnerable");
        float dashed = dasher.getHealth();
        FallRescue.pay(dasher);
        GearScoreTests.near(h, dashed - Math.min(dasher.getMaxHealth() / 5, dashed - 1), dasher.getHealth(), 1e-3,
                "a fall rescue within the dash's 12 ticks still costs its fifth (decision R22)");
        h.assertFalse(dasher.isInvulnerableTo(ZenithFallDamage.of(h.getLevel())), "the dash gives way to a fixed cost");
        TitanStageTests.wearAscendant(ascDasher, 1);
        ascDasher.setShiftKeyDown(true); // sneaking: the Ascendant set's H dashes (the Void set's dash) instead of blinking
        ArmorSets.onKey(ascDasher, 0);
        h.assertTrue(ascDasher.isInvulnerableTo(ascDasher.damageSources().generic()), "the Ascendant set's dash: invulnerable");
        float ascHealth = ascDasher.getHealth();
        FallRescue.pay(ascDasher);
        GearScoreTests.near(h, ascHealth - Math.min(ascDasher.getMaxHealth() / 5, ascHealth - 1), ascDasher.getHealth(), 1e-3,
                "a fall rescue within the Ascendant set's dash still costs its fifth (decision R22)");
        h.assertTrue(ascDasher.isInvulnerableTo(ascDasher.damageSources().starve()), "starving the Ascendant set refuses anyway");
        wearVoid(killed, 5);
        killed.hurt(killed.damageSources().genericKill(), Float.MAX_VALUE);
        h.assertTrue(killed.isDeadOrDying(), "/kill is never undone");
        wearVoid(ready, 5);
        lastShroud(ready, when - VoidAbilities.SHROUD_COOLDOWN);
        ready.hurt(ready.damageSources().generic(), 1000);
        h.assertTrue(ready.isAlive() && persisted(ready).getLong(VoidAbilities.SHROUD_KEY) == when, "5 minutes after the last Shroud: a Shroud");
        wearVoid(early, 5);
        lastShroud(early, when - VoidAbilities.SHROUD_COOLDOWN + 1);
        early.hurt(early.damageSources().generic(), 1000);
        h.assertTrue(early.isDeadOrDying(), "a tick before the 5 minutes are up: a death");
        wearVoid(later, 5);
        lastShroud(later, when + 100);
        VoidAbilities.onLogin(new PlayerEvent.PlayerLoggedInEvent(later));
        h.assertFalse(persisted(later).contains(VoidAbilities.SHROUD_KEY), "a time of a later clock is dropped at login");
        lastShroud(later, when + 100);
        later.hurt(later.damageSources().generic(), 1000);
        h.assertTrue(later.isAlive() && persisted(later).getLong(VoidAbilities.SHROUD_KEY) == when,
                "at a death it counts as none: a Shroud, which keeps its own time");
        h.runAfterDelay(VoidAbilities.SHROUD_TICKS + 1, () -> {
            h.assertFalse(p.isInvulnerableTo(p.damageSources().generic()), "3 s later: tangible again");
            p.invulnerableTime = 0;
            p.hurt(p.damageSources().generic(), 1000);
            h.assertTrue(p.isDeadOrDying(), "a second death within 5 minutes is a death");
            h.succeed();
        });
    }

    /** Decision C.8: a held totem fires first (vanilla's order) and the Shroud stays ready for the next death. */
    @GameTest(template = CoreTests.FLOOR, batch = VOID)
    public static void voidShroudLetsTheTotemGoFirst(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 8.5));
        try {
            Bosses2Tests.hurtable(p);
            wearVoid(p, 5);
            p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.TOTEM_OF_UNDYING));
            p.hurt(p.damageSources().generic(), 1000);
            h.assertTrue(p.isAlive() && p.getOffhandItem().isEmpty(), "the totem saved it");
            h.assertFalse(persisted(p).contains(VoidAbilities.SHROUD_KEY), "the Shroud was not used");
            p.invulnerableTime = 0;
            p.hurt(p.damageSources().generic(), 1000);
            h.assertTrue(p.isAlive() && persisted(p).contains(VoidAbilities.SHROUD_KEY), "the next death: the Shroud");
        } finally {
            CoreTests.removePlayers(h, p);
        }
        h.succeed();
    }

    /**
     * Decision C.8 in a Trial run: the Shroud's player stays in the run with everything; nothing is stashed, also a server
     * tick later (the Trial's rescue of undone deaths, rescueUndoneDeaths, has nothing to do).
     */
    @GameTest(template = CoreTests.FLOOR, batch = VOID_RUN, timeoutTicks = 100)
    public static void voidShroudKeepsAPlayerInTheirRun(GameTestHelper h) {
        GlobalPos altar = TrialTestKit.altar(h);
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 5.5));
        ServerPlayer friend = TrialTestKit.playerOnFloor(h, new Vec3(11.5, 2, 8.5));
        Bosses2Tests.hurtable(p);
        TrialRun run = TrialRuleTests.runWithFriend(h, altar, p, friend, TrialTestKit.K_C1_SHROUD_RUN);
        wearVoid(p, 5);
        p.getInventory().setItem(0, new ItemStack(Items.DIAMOND_SWORD));
        p.hurt(p.damageSources().generic(), 1000);
        h.assertTrue(p.isAlive(), "the Shroud undid the death");
        h.assertTrue(persisted(p).contains(VoidAbilities.SHROUD_KEY), "the Shroud took it");
        h.assertTrue(run.isActive(p.getUUID()), "still in the run");
        h.assertTrue(p.getInventory().getItem(0).is(Items.DIAMOND_SWORD) && !p.hasData(TrialStash.TYPE), "nothing stashed, the sword in hand");
        long t0 = h.getLevel().getGameTime();
        h.succeedWhen(() -> {
            h.assertTrue(h.getLevel().getGameTime() > t0, "a server tick later");
            h.assertTrue(run.isActive(p.getUUID()) && p.getInventory().getItem(0).is(Items.DIAMOND_SWORD) && !p.hasData(TrialStash.TYPE),
                    "still in the run, nothing moved or stashed");
        });
    }
}

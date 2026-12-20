package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.abyss.VoidAbilities;
import com.celestialascent.armor.ArmorSets;
import com.celestialascent.armor.PlayerFx;
import com.celestialascent.core.Fx2;
import com.celestialascent.empire.Empire;
import com.celestialascent.empire.SentinelConstruct;
import com.celestialascent.evolution.Stages;
import com.celestialascent.trial.TrialRun;
import com.celestialascent.trial.TrialStash;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/** The Void set's stage IV and V abilities (spec §2.2): the Void Rift and the Void Shroud, and their limits. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class VoidStageTests {
    private VoidStageTests() {}

    static final String VOID = "c1_void", VOID_RUN = "c1_void_run";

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

    /**
     * Void Rift (set stage IV): the dash leaves a rift at its start for 2 s; each of the player's set ticks pulls a monster
     * within 5 blocks toward it, never a boss; its look is a void vortex; none for an Ascendant wearer's dash.
     */
    @GameTest(template = CoreTests.FLOOR, batch = VOID, timeoutTicks = 100)
    public static void voidRiftPullsMonstersIn(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 8.5));
        ServerPlayer asc = Bosses2Tests.survivalPlayer(h, new Vec3(12.5, 2, 12.5));
        Zombie zombie = h.spawn(EntityType.ZOMBIE, new BlockPos(5, 2, 8));
        zombie.setNoAi(true);
        SentinelConstruct boss = h.spawn(Empire.SENTINEL.get(), new BlockPos(8, 2, 4));
        boss.setNoAi(true);
        boss.skipIntro();
        wearVoid(p, 4);
        int fx = PlayerFx.sentBy(p).size();
        ArmorSets.onKey(p, 0);
        Vec3 rift = VoidAbilities.riftAt(p);
        h.assertTrue(rift != null, "the dash left a rift");
        h.assertTrue(PlayerFx.sentBy(p).subList(fx, PlayerFx.sentBy(p).size()).stream().anyMatch(s -> s.spec().material() == Fx2.Material.VOID), "its void look");
        zombie.setDeltaMovement(Vec3.ZERO);
        boss.setDeltaMovement(Vec3.ZERO);
        tick(p);
        Vec3 toward = rift.subtract(zombie.position());
        h.assertTrue(zombie.getDeltaMovement().horizontalDistance() > 0.1 && zombie.getDeltaMovement().dot(toward) > 0, "the zombie is pulled toward it");
        h.assertTrue(boss.getDeltaMovement().horizontalDistance() < 1e-6, "a boss is never pulled");
        TitanStageTests.wearAscendant(asc, 5);
        asc.setShiftKeyDown(true);
        ArmorSets.onKey(asc, 0);
        h.assertTrue(VoidAbilities.riftAt(asc) == null, "an Ascendant wearer's dash leaves no rift (amendment 2)");
        h.runAfterDelay(VoidAbilities.RIFT_TICKS + 1, () -> {
            zombie.setDeltaMovement(Vec3.ZERO);
            tick(p);
            h.assertTrue(VoidAbilities.riftAt(p) == null && zombie.getDeltaMovement().horizontalDistance() < 1e-6, "after 2 s it is gone");
            CoreTests.cleanUp(h, boss, p);
            CoreTests.removePlayers(h, asc);
            zombie.discard();
            h.succeed();
        });
    }

    /**
     * Void Shroud (set stage V): a death becomes 30 % of max health and 3 s of intangibility (all but what bypasses
     * invulnerability); once every 5 minutes, kept in the player's persisted data (saved with the player, copied to a
     * respawned one); a second death within those minutes is a death; /kill is never undone.
     */
    @GameTest(template = CoreTests.FLOOR, batch = VOID, timeoutTicks = 100)
    public static void voidShroudCheatsDeathOnceInFiveMinutes(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 8.5));
        ServerPlayer four = Bosses2Tests.survivalPlayer(h, new Vec3(12.5, 2, 12.5));
        ServerPlayer killed = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 4.5));
        Bosses2Tests.hurtable(p);
        Bosses2Tests.hurtable(four);
        Bosses2Tests.hurtable(killed);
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
        CoreTests.eq(h, when, persisted(p).getLong(VoidAbilities.SHROUD_KEY), "the time kept in its persisted data (a death keeps it too)");
        h.assertFalse(p.getPersistentData().contains(VoidAbilities.SHROUD_KEY), "not at the persistent data's top level (a death would lose it)");
        CompoundTag saved = new CompoundTag();
        p.saveWithoutId(saved);
        CoreTests.eq(h, when, saved.getCompound("NeoForgeData").getCompound(Player.PERSISTED_NBT_TAG).getLong(VoidAbilities.SHROUD_KEY),
                "saved with the player: a logout keeps it");
        wearVoid(killed, 5);
        killed.hurt(killed.damageSources().genericKill(), Float.MAX_VALUE);
        h.assertTrue(killed.isDeadOrDying(), "/kill is never undone");
        h.runAfterDelay(VoidAbilities.SHROUD_TICKS + 1, () -> {
            h.assertFalse(p.isInvulnerableTo(p.damageSources().generic()), "3 s later: tangible again");
            p.invulnerableTime = 0;
            p.hurt(p.damageSources().generic(), 1000);
            h.assertTrue(p.isDeadOrDying(), "a second death within 5 minutes is a death");
            CoreTests.removePlayers(h, p, four, killed);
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

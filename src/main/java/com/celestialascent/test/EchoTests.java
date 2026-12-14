package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.abyss.Abyss;
import com.celestialascent.abyss.VoidWraith;
import com.celestialascent.ascendant.Echoes;
import com.celestialascent.ascendant.FirstAscendant;
import com.celestialascent.boss.BossMinion;
import com.celestialascent.boss.EchoCapable;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.boss.ascension.OneShotCap;
import com.celestialascent.boss.difficulty.BossReference;
import com.celestialascent.core.ModConfig;
import com.celestialascent.titans.Titans;
import com.celestialascent.zenith.Realm;
import com.celestialascent.zenith.ZenithArena;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** B3a: the knight's echoes (spec §2.2 and §2.3; decisions E10, E4f, L). */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class EchoTests {
    /**
     * His echoes' batch. No other test of it may make a player: aVoidEchoIsNotDespawnedFarFromPlayers asserts that the
     * nearest player is more than 128 blocks from each echo (vanilla's despawn range), which a player of a test running
     * beside it would break. A test that needs a player goes in a batch of its own.
     */
    static final String ECHOES = "b3a_echoes";
    /** The echoes with boss minions off: a batch of its own, since fights.bossMinions is the server's. */
    static final String ECHOES_OFF = "b3a_echoes_off";
    /**
     * Where the knight stands: on the floor's top (helper y 2), not in it as AscendantKitTests.AT has him, since an echo's
     * spot is looked for from his feet down, and a knight in the floor block sinks through it to the gap under the test
     * floor. A second knight's spot 8 blocks north.
     */
    private static final BlockPos ON_FLOOR = new BlockPos(8, 2, 12), ON_FLOOR_NORTH = ON_FLOOR.north(8);

    /**
     * AscendantKitTests.knight on the floor at {@code at}, held there (no speed), with his realm let go before his first AI
     * tick, so the realm's echoes come with it.
     */
    private static FirstAscendant live(GameTestHelper h, BlockPos at, int phase) {
        FirstAscendant k = AscendantKitTests.knight(h, at, phase);
        k.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0); // he holds his spot
        k.quiet(false);
        return k;
    }

    private static FirstAscendant live(GameTestHelper h, int phase) {
        return live(h, ON_FLOOR, phase);
    }

    /** Gone without a death: discarded, never dying. */
    private static void vanished(GameTestHelper h, LivingEntity e, String what) {
        h.assertTrue(e.isRemoved() && e.getRemovalReason() == Entity.RemovalReason.DISCARDED && !e.isDeadOrDying(),
                what + ": " + e.getType() + " removed " + e.getRemovalReason() + ", dying " + e.isDeadOrDying());
    }

    /** With the realm 2 or 3 echoes arrive: Elements minions, flagged, tinted in the realm's colour, at half health, without XP. */
    @GameTest(template = CoreTests.FLOOR, batch = ECHOES, timeoutTicks = 100)
    public static void echoesArriveWithTheRealm(GameTestHelper h) {
        FirstAscendant k = live(h, 0);
        Set<EntityType<?>> elements = Set.of(Titans.FROST_SHARDLING.get(), Titans.BRINE_CRAWLER.get(), Titans.STORM_WISP.get(), Titans.MAGMA_BROOD.get());
        h.runAfterDelay(5, () -> {
            CoreTests.eq(h, 0, k.realmUp(), "the Elements realm stands");
            List<LivingEntity> echoes = Echoes.of(k);
            h.assertTrue(echoes.size() >= 2 && echoes.size() <= 3, "2 or 3 echoes: " + echoes.size());
            for (LivingEntity e : echoes) {
                h.assertTrue(elements.contains(e.getType()), "an Elements minion: " + e.getType());
                EchoCapable c = (EchoCapable) e;
                h.assertTrue(c.isEcho(), "flagged");
                CoreTests.eq(h, Realm.ELEMENTS.colour(), c.echoTint(), "tinted in the realm's colour");
                AttributeInstance a = e.getAttribute(Attributes.MAX_HEALTH);
                AttributeModifier half = a.getModifier(EchoCapable.ECHO_HEALTH);
                h.assertTrue(half != null && half.amount() == -0.5 && half.operation() == AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL, "half health: " + half);
                AscendantKitTests.near(h, (float) a.getBaseValue() / 2, e.getMaxHealth(), "half of its normal health");
                AscendantKitTests.near(h, e.getMaxHealth(), e.getHealth(), "at its full (halved) health");
                h.assertFalse(((BossMinion) e).shouldDropExperience(), "no XP");
                CoreTests.eq(h, k.getUUID(), ((BossMinion) e).bossId(), "his");
            }
            h.succeed();
        });
    }

    /** An echo lives 400 ticks, then goes: discarded, no death, nothing dropped. */
    @GameTest(template = CoreTests.FLOOR, batch = ECHOES, timeoutTicks = 100)
    public static void echoesLiveFourHundredTicks(GameTestHelper h) {
        FirstAscendant k = live(h, 0);
        LivingEntity[] one = {null};
        h.runAfterDelay(5, () -> {
            one[0] = Echoes.of(k).get(0);
            int left = ((EchoCapable) one[0]).echoTicksLeft();
            h.assertTrue(left > 390 && left <= Echoes.LIFETIME, "400 ticks of life: " + left);
            ((EchoCapable) one[0]).setEchoTicksLeft(3);
        });
        h.runAfterDelay(11, () -> {
            vanished(h, one[0], "its life over");
            CoreTests.eq(h, 0, h.getLevel().getEntitiesOfClass(ExperienceOrb.class, one[0].getBoundingBox().inflate(4)).size(), "no XP");
            CoreTests.eq(h, 0, h.getLevel().getEntitiesOfClass(ItemEntity.class, one[0].getBoundingBox().inflate(4)).size(), "no loot");
            h.succeed();
        });
    }

    /**
     * Echoes of realm phase {@code realm} spawned up to his cap: as many as the cap leaves room for, each one coming (a spot
     * found for it); then he is at the cap ({@link Echoes#atCap}), and the next does not come because of it.
     */
    private static void upToTheCap(GameTestHelper h, FirstAscendant k, int realm, String what) {
        int more = k.echoCap() - Echoes.of(k).size();
        for (int i = 1; i <= more; i++) {
            h.assertFalse(Echoes.atCap(k), what + ": below the cap before echo " + i + " of " + more);
            h.assertTrue(Echoes.spawn(k, realm) != null, what + ": echo " + i + " of " + more + " up to the cap came (a spot found)");
        }
        h.assertTrue(Echoes.atCap(k), what + ": at the cap with " + Echoes.of(k).size());
        h.assertTrue(Echoes.spawn(k, realm) == null, what + ": none past the cap");
    }

    /** At most 3 alive, from tier IV on 4 (decision E10: x1.5 rounded down): each up to the cap comes, none past it. */
    @GameTest(template = CoreTests.FLOOR, batch = ECHOES, timeoutTicks = 100)
    public static void echoCapAndTierFour(GameTestHelper h) {
        FirstAscendant k = live(h, 0);
        h.runAfterDelay(5, () -> {
            CoreTests.eq(h, 3, k.echoCap(), "a cap of 3 at tier I");
            upToTheCap(h, k, 0, "tier I");
            CoreTests.eq(h, 3, Echoes.of(k).size(), "3 at tier I");
            k.setAscensionTier(AscensionTier.IV);
            CoreTests.eq(h, 4, k.echoCap(), "a cap of 4 at tier IV");
            upToTheCap(h, k, 0, "tier IV");
            CoreTests.eq(h, 4, Echoes.of(k).size(), "4 at tier IV");
            h.succeed();
        });
    }

    /**
     * On a throne his echoes are looked for over its whole arena, not only round him: he may stand up to 44 blocks from C,
     * and an echo on the far side of the disc, here 55 blocks from him on the floor, is still his. It counts toward his
     * cap and vanishes at the realm's end. On a throne of its own; his realm held, so that no echo of its own comes.
     */
    @GameTest(template = CoreTests.FLOOR, batch = ECHOES, timeoutTicks = 100)
    public static void anEchoAcrossTheThroneIsStillHis(GameTestHelper h) {
        BlockPos c = TrialTestKit.zenithArena(h, TrialTestKit.K_ECHO_ACROSS);
        FirstAscendant k = AscendantKitTests.knightOnThrone(h, c, 0);
        Vec3 his = Vec3.atBottomCenterOf(c.offset(-26, 0, 6)), across = Vec3.atBottomCenterOf(c.offset(29, 0, 6));
        k.moveTo(his.x, his.y, his.z, 0, 0); // on the disc's west side; his home stays C, the throne's
        k.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0); // he holds his spot
        List<LivingEntity> all = new ArrayList<>();
        h.runAfterDelay(5, () -> {
            CoreTests.eq(h, 0, k.realmUp(), "the Elements realm stands");
            CoreTests.eq(h, c, k.throne(), "on the throne");
            CoreTests.eq(h, List.of(), Echoes.of(k), "no echo yet");
            LivingEntity far = Echoes.spawn(k, 0);
            h.assertTrue(far != null, "an echo came beside him");
            far.moveTo(across.x, across.y, across.z);
            double apart = Math.hypot(far.getX() - k.getX(), far.getZ() - k.getZ());
            h.assertTrue(apart > 54.9, "55 blocks from him: " + apart);
            h.assertTrue(ZenithArena.inside(c, far.position()), "still on the throne");
            CoreTests.eq(h, List.of(far), Echoes.of(k), "still his echo");
            upToTheCap(h, k, 0, "the one across among them");
            CoreTests.eq(h, 3, Echoes.of(k).size(), "3 at tier I");
            h.assertTrue(Echoes.of(k).contains(far), "the one across counted toward the cap");
            all.addAll(Echoes.of(k));
            k.setHealth(k.getMaxHealth() * 0.80f); // his next AI tick begins the change to the Ender realm
        });
        h.runAfterDelay(9, () -> {
            CoreTests.eq(h, 1, k.phase(), "stage 2 began");
            for (LivingEntity e : all) vanished(h, e, "vanished at the realm's end");
            h.succeed();
        });
    }

    /** The realm ends: its echoes vanish without a death. */
    @GameTest(template = CoreTests.FLOOR, batch = ECHOES, timeoutTicks = 100)
    public static void echoesVanishAtTheRealmsEnd(GameTestHelper h) {
        FirstAscendant k = live(h, 0);
        List<LivingEntity> before = new ArrayList<>();
        h.runAfterDelay(5, () -> {
            before.addAll(Echoes.of(k));
            h.assertFalse(before.isEmpty(), "echoes came");
            k.setHealth(k.getMaxHealth() * 0.80f); // his next AI tick begins the change to the Ender realm
        });
        h.runAfterDelay(9, () -> {
            CoreTests.eq(h, 1, k.phase(), "stage 2 began");
            for (LivingEntity e : before) vanished(h, e, "vanished with its realm");
            for (LivingEntity e : Echoes.of(k)) { // none in the TRANSITION; if it is already over, only the Ender realm's
                CoreTests.eq(h, Realm.ENDER.colour(), ((EchoCapable) e).echoTint(), "no Elements echo left: " + e.getType());
            }
            h.succeed();
        });
    }

    /**
     * The Void realm's echoes are Void Wraiths serving him: his allies, fighting for him (his row in the per-hit cap), at half
     * of 40; a minion's and a wraith's echo flag, life and owner survive a save; and as he is removed for good, his wraiths
     * go with him at once, as his minions do.
     */
    @GameTest(template = CoreTests.FLOOR, batch = ECHOES, timeoutTicks = 100)
    public static void echoFlagIsSavedAndAWraithServesHim(GameTestHelper h) {
        FirstAscendant k = live(h, 3);
        h.runAfterDelay(5, () -> {
            List<LivingEntity> echoes = Echoes.of(k);
            h.assertFalse(echoes.isEmpty(), "Void echoes came");
            for (LivingEntity e : echoes) {
                h.assertTrue(e instanceof VoidWraith, "a Void Wraith: " + e.getType());
                VoidWraith w = (VoidWraith) e;
                h.assertTrue(w.isEcho() && w.fightsForBoss(), "an echo fighting for a boss");
                CoreTests.eq(h, Realm.VOID.colour(), w.echoTint(), "tinted in the Void's colour");
                h.assertTrue(k.isAlly(w), "his ally");
                h.assertTrue(OneShotCap.rowOf(w.damageSources().mobAttack(w)) == BossReference.row("first_ascendant"), "its hits are his in the per-hit cap");
                AscendantKitTests.near(h, 20f, w.getMaxHealth(), "half of 40");
                h.assertTrue(w.owner() == k, "he owns it");
            }

            ServerLevel level = h.getLevel();
            BossMinion m = (BossMinion) Titans.FROST_SHARDLING.get().create(level);
            m.makeEcho(Realm.ELEMENTS.colour(), 123);
            CompoundTag tag = m.saveWithoutId(new CompoundTag());
            BossMinion again = (BossMinion) Titans.FROST_SHARDLING.get().create(level);
            again.load(tag);
            CoreTests.eq(h, Realm.ELEMENTS.colour(), again.echoTint(), "the tint saved");
            CoreTests.eq(h, 123, again.echoTicksLeft(), "the life saved");
            h.assertTrue(again.getAttribute(Attributes.MAX_HEALTH).hasModifier(EchoCapable.ECHO_HEALTH), "the half health saved");
            m.discard();
            again.discard();

            VoidWraith w = Abyss.VOID_WRAITH.get().create(level);
            w.setBoss(k);
            w.makeEcho(Realm.VOID.colour(), 77);
            CompoundTag wt = w.saveWithoutId(new CompoundTag());
            VoidWraith back = Abyss.VOID_WRAITH.get().create(level);
            back.load(wt);
            CoreTests.eq(h, Realm.VOID.colour(), back.echoTint(), "the wraith's tint saved");
            CoreTests.eq(h, 77, back.echoTicksLeft(), "the wraith's life saved");
            CoreTests.eq(h, k.getUUID(), back.sovereignId(), "the wraith's owner saved");
            CoreTests.eq(h, "first_ascendant", back.ownerPath(), "the owner's type saved: its hits stay his while he is not loaded");
            h.assertTrue(back.getAttribute(Attributes.MAX_HEALTH).hasModifier(EchoCapable.ECHO_HEALTH), "the wraith's half health saved");
            w.discard();
            back.discard();

            k.discard();
            for (LivingEntity e : echoes) vanished(h, e, "gone with him");
            h.succeed();
        });
    }

    /**
     * A Void echo serves him past its owner checks (every VoidWraith.CHECK_TICKS ticks, from its 20th): after its first
     * check each wraith is still alive and his. One whose life runs out is discarded without a death, dropping nothing.
     * And once he is unloaded (as a chunk unload does: remove() is not called, so his echoes do not vanish with him), each
     * wraith left leaves at its next check, where his last spot has its entities loaded.
     */
    @GameTest(template = CoreTests.FLOOR, batch = ECHOES, timeoutTicks = 100)
    public static void aVoidEchoServesHimPastItsChecks(GameTestHelper h) {
        FirstAscendant k = live(h, 3);
        List<VoidWraith> wraiths = new ArrayList<>();
        List<Integer> tickAtUnload = new ArrayList<>();
        int unload = 34;
        h.runAfterDelay(5, () -> {
            for (LivingEntity e : Echoes.of(k)) wraiths.add((VoidWraith) e);
            h.assertTrue(wraiths.size() >= 2, "2 or 3 Void echoes: " + wraiths.size());
        });
        h.runAfterDelay(30, () -> { // they came on his first tick: each is past its 20th tick, its first check
            for (VoidWraith w : wraiths) {
                h.assertTrue(w.isAlive(), "still here after its check, removed " + w.getRemovalReason() + " at its tick " + w.tickCount);
                h.assertTrue(w.tickCount > VoidWraith.CHECK_TICKS, "past its first check, at its tick " + w.tickCount);
                h.assertTrue(w.owner() == k, "still his after its check");
            }
            CoreTests.eq(h, wraiths.size(), Echoes.of(k).size(), "every one still his echo");
            wraiths.get(0).setEchoTicksLeft(2);
        });
        h.runAfterDelay(unload, () -> {
            VoidWraith spent = wraiths.get(0);
            vanished(h, spent, "its life over");
            h.assertFalse(spent.shouldDropExperience(), "an echo gives no XP");
            AABB round = spent.getBoundingBox().inflate(4);
            CoreTests.eq(h, 0, h.getLevel().getEntitiesOfClass(ExperienceOrb.class, round).size(), "no XP");
            CoreTests.eq(h, 0, h.getLevel().getEntitiesOfClass(ItemEntity.class, round).size(), "no loot");
            for (VoidWraith w : wraiths.subList(1, wraiths.size())) {
                h.assertTrue(w.isAlive(), "the others live on");
                tickAtUnload.add(w.tickCount);
            }
            k.setRemoved(Entity.RemovalReason.UNLOADED_TO_CHUNK); // as a chunk unload does: remove() is not called
        });
        h.runAfterDelay(unload + VoidWraith.CHECK_TICKS + 2, () -> {
            for (int i = 1; i < wraiths.size(); i++) {
                VoidWraith w = wraiths.get(i);
                int next = (tickAtUnload.get(i - 1) / VoidWraith.CHECK_TICKS + 1) * VoidWraith.CHECK_TICKS;
                vanished(h, w, "gone once he was");
                CoreTests.eq(h, next, w.tickCount, "it left at its next check, its tick " + next + " (a removed entity ticks no more)");
            }
            h.succeed();
        });
    }

    /**
     * A Void echo stays until its owner or its life sends it off, as his minion echoes do (a boss's minion never despawns
     * far from players): with the nearest player more than 128 blocks off, where vanilla despawns a monster, the level's
     * despawn check (Mob.checkDespawn, which the level runs before each tick of a mob) leaves each of his Void echoes, and
     * still takes a wraith that is no echo (as the Void Sovereign's and the wild ones), as before.
     */
    @GameTest(template = CoreTests.FLOOR, batch = ECHOES, timeoutTicks = 100)
    public static void aVoidEchoIsNotDespawnedFarFromPlayers(GameTestHelper h) {
        FirstAscendant k = live(h, 3);
        ServerLevel level = h.getLevel();
        h.runAfterDelay(5, () -> {
            List<VoidWraith> echoes = new ArrayList<>();
            for (LivingEntity e : Echoes.of(k)) echoes.add((VoidWraith) e);
            h.assertTrue(echoes.size() >= 2, "2 or 3 Void echoes: " + echoes.size());
            VoidWraith plain = Abyss.VOID_WRAITH.get().create(level);
            plain.moveTo(h.absoluteVec(new Vec3(4.5, 3, 4.5)));
            h.assertTrue(level.addFreshEntity(plain), "a wraith that is no echo");
            TrialTestKit.afterTest(h, plain::discard);
            h.assertFalse(plain.isEcho(), "the plain wraith is no echo");
            // The one player near, moved 200 blocks off: no tick runs before it goes, so no chunk loads round it.
            ServerPlayer far = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 8.5));
            far.setPos(far.getX() + 200, far.getY(), far.getZ());
            try {
                List<VoidWraith> all = new ArrayList<>(echoes);
                all.add(plain);
                for (VoidWraith w : all) {
                    var nearest = level.getNearestPlayer(w, -1.0);
                    h.assertTrue(nearest != null && nearest.distanceTo(w) > 128, "the nearest player more than 128 blocks off: "
                            + (nearest == null ? "none" : nearest.distanceTo(w)));
                    w.checkDespawn();
                }
            } finally {
                CoreTests.removePlayers(h, far);
            }
            for (VoidWraith w : echoes) h.assertTrue(w.isAlive(), "a Void echo far from every player stays: removed " + w.getRemovalReason());
            h.assertTrue(plain.isRemoved() && plain.getRemovalReason() == Entity.RemovalReason.DISCARDED,
                    "a wraith that is no echo still despawns far from every player: removed " + plain.getRemovalReason());
            h.succeed();
        });
    }

    /**
     * His death (in B3a the break, spec §2.3: any echo left vanishes): his echoes vanish with it, the minions and the wraiths
     * alike, without a death. Two knights, one in the Elements realm, one in the Void's.
     */
    @GameTest(template = CoreTests.FLOOR, batch = ECHOES, timeoutTicks = 100)
    public static void echoesVanishAsHeDies(GameTestHelper h) {
        FirstAscendant elements = live(h, 0), voids = live(h, ON_FLOOR_NORTH, 3);
        List<LivingEntity> before = new ArrayList<>();
        h.runAfterDelay(5, () -> {
            for (FirstAscendant k : List.of(elements, voids)) {
                List<LivingEntity> echoes = Echoes.of(k);
                h.assertFalse(echoes.isEmpty(), "echoes came in realm " + k.realmUp());
                before.addAll(echoes);
                k.setHealth(k.getMaxHealth() * 0.30f); // past the break: his next AI step ends the fight
            }
        });
        h.runAfterDelay(8, () -> {
            for (FirstAscendant k : List.of(elements, voids)) h.assertTrue(k.isDeadOrDying(), "he died in realm " + k.realmUp());
            for (LivingEntity e : before) vanished(h, e, "vanished as he died");
            h.succeed();
        });
    }

    /**
     * A reload (the knight saved and loaded again, as a chunk unload and load do: the same UUID, his echoes left in the
     * level) resumes his realm without new echoes: the realm's own are still his, and the one left of them is all there is.
     */
    @GameTest(template = CoreTests.FLOOR, batch = ECHOES, timeoutTicks = 100)
    public static void aReloadBringsNoNewEchoes(GameTestHelper h) {
        FirstAscendant k = live(h, 0);
        LivingEntity[] kept = {null};
        FirstAscendant[] now = {k};
        h.runAfterDelay(5, () -> {
            List<LivingEntity> echoes = Echoes.of(k);
            h.assertFalse(echoes.isEmpty(), "echoes came");
            kept[0] = echoes.get(0);
            for (LivingEntity e : echoes) if (e != kept[0]) e.discard(); // one left: a fresh arrival would bring 2 or 3
            CompoundTag tag = k.saveWithoutId(new CompoundTag());
            k.setRemoved(Entity.RemovalReason.UNLOADED_TO_CHUNK); // as a chunk unload does: remove() is not called
            FirstAscendant back = com.celestialascent.ascendant.Ascendant.FIRST_ASCENDANT.get().create(h.getLevel());
            back.load(tag);
            h.assertTrue(h.getLevel().addFreshEntity(back), "the knight is loaded again");
            AiRuleTests.idle(back);
            TrialTestKit.afterTest(h, back::discard);
            now[0] = back;
        });
        h.runAfterDelay(9, () -> {
            FirstAscendant back = now[0];
            CoreTests.eq(h, 0, back.realmUp(), "the Elements realm stands again");
            CoreTests.eq(h, List.of(kept[0]), Echoes.of(back), "only the echo left before the reload, his still");
            h.succeed();
        });
    }

    /** With boss minions off (fights.bossMinions) no echo comes with his realm, as no boss calls minions then. */
    @GameTest(template = CoreTests.FLOOR, batch = ECHOES_OFF, timeoutTicks = 100)
    public static void noEchoesWithMinionsOff(GameTestHelper h) {
        TrialTestKit.configForBatch(ModConfig.BOSS_MINIONS, false);
        FirstAscendant k = live(h, 0);
        h.runAfterDelay(5, () -> {
            CoreTests.eq(h, 0, k.realmUp(), "the Elements realm stands");
            CoreTests.eq(h, List.of(), Echoes.of(k), "no echo");
            h.succeed();
        });
    }

    /** After the minions-off batch, however its tests ended: the config as it was. */
    @AfterBatch(batch = ECHOES_OFF)
    public static void restoreConfig(ServerLevel level) {
        TrialTestKit.restoreBatchConfig();
    }
}

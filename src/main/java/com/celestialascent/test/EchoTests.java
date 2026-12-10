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
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** B3a: the knight's echoes (spec §2.2 and §2.3; decisions E10, E4f, L). */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class EchoTests {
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

    /** At most 3 alive, from tier IV on 4 (decision E10: x1.5 rounded down). */
    @GameTest(template = CoreTests.FLOOR, batch = ECHOES, timeoutTicks = 100)
    public static void echoCapAndTierFour(GameTestHelper h) {
        FirstAscendant k = live(h, 0);
        h.runAfterDelay(5, () -> {
            while (Echoes.spawn(k, 0) != null) {
                h.assertTrue(Echoes.of(k).size() <= 3, "never past 3");
            }
            CoreTests.eq(h, 3, Echoes.of(k).size(), "3 at tier I");
            k.setAscensionTier(AscensionTier.IV);
            h.assertTrue(Echoes.spawn(k, 0) != null, "a fourth at tier IV");
            h.assertTrue(Echoes.spawn(k, 0) == null, "no fifth");
            CoreTests.eq(h, 4, Echoes.of(k).size(), "4 at tier IV");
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

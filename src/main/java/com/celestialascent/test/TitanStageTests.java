package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.armor.ArmorSets;
import com.celestialascent.armor.PlayerFx;
import com.celestialascent.boss.SafePush;
import com.celestialascent.core.Fx2;
import com.celestialascent.empire.Empire;
import com.celestialascent.empire.SentinelConstruct;
import com.celestialascent.evolution.Stages;
import com.celestialascent.titans.Element;
import com.celestialascent.titans.TitanAbilities;
import com.celestialascent.titans.Titans;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Vex;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/** The Titan set's stage IV and V abilities (spec §2.2): Titan Stride and Primal Force, and their limits. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class TitanStageTests {
    private TitanStageTests() {}

    static final String TITAN = "c1_titan";

    /** A full Titan set at a stage, its pieces infused helmet first with {@code elements} (none: un-infused). */
    static void wearTitan(ServerPlayer p, int stage, Element... elements) {
        List<ItemStack> set = List.of(new ItemStack(Titans.HELMET.get()), new ItemStack(Titans.CHESTPLATE.get()),
                new ItemStack(Titans.LEGGINGS.get()), new ItemStack(Titans.BOOTS.get()));
        EquipmentSlot[] slots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
        for (int i = 0; i < 4; i++) {
            ItemStack s = set.get(i);
            if (elements.length > 0) s.set(Titans.ELEMENT.get(), elements[i % elements.length]);
            s.set(Stages.STAGE.get(), stage);
            p.setItemSlot(slots[i], s);
        }
    }

    /** A full Ascendant set at a stage. */
    static void wearAscendant(ServerPlayer p, int stage) {
        for (String piece : List.of("helmet", "chestplate", "leggings", "boots")) {
            ItemStack s = BenchGear.enchanted(p.serverLevel(), "celestialascent:ascendant_" + piece, null, 0);
            s.set(Stages.STAGE.get(), stage);
            p.setItemSlot(p.getEquipmentSlotForItem(s), s);
        }
    }

    static Zombie zombie(GameTestHelper h, double x, double z) {
        Zombie z1 = h.spawn(EntityType.ZOMBIE, new BlockPos((int) x, 2, (int) z));
        z1.setNoAi(true);
        return z1;
    }

    /** A sprint-jump's landing: the fall the server runs from the move packet (LivingFallEvent). */
    static void land(ServerPlayer p) {
        p.causeFallDamage(1.25f, 1f, p.damageSources().fall());
    }

    /**
     * Titan Stride (set stage IV): a sprinting landing hits every monster within 3 blocks for 2 with each worn element's touch
     * (frost slows, tide pushes away and level, magma burns; storm adds 1 in the same hit); at most once a second; never
     * without a sprint, from a fall under half a block, below stage IV, or for an Ascendant wearer (amendment 2); an
     * un-infused set strikes with a plain ring. High over the ground a flier takes the tide's push whole, and a walker at a
     * ledge stops on it.
     */
    @GameTest(template = CoreTests.FLOOR, batch = TITAN)
    public static void titanStrideLandsWithTheWornElements(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 4.5));
        ServerPlayer ascendant = Bosses2Tests.survivalPlayer(h, new Vec3(5.5, 2, 4.5));
        ServerPlayer storm = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 6.5));
        ServerPlayer plain = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 2.5));
        ServerPlayer high = Bosses2Tests.survivalPlayer(h, new Vec3(10.5, 20, 10.5));
        Zombie near = zombie(h, 6, 4), far = zombie(h, 12, 4), ledge = zombie(h, 14, 14);
        Vex vex = h.spawn(EntityType.VEX, new BlockPos(14, 2, 12));
        vex.setNoAi(true);
        try {
            wearTitan(p, 3, Element.FROST, Element.MAGMA, Element.FROST, Element.TIDE);
            p.setSprinting(true);
            land(p);
            CoreTests.eq(h, 20f, near.getHealth(), "set stage III: no stride");
            wearTitan(p, 4, Element.FROST, Element.MAGMA, Element.FROST, Element.TIDE);
            p.setSprinting(false);
            land(p);
            CoreTests.eq(h, 20f, near.getHealth(), "no sprint: no stride");
            p.setSprinting(true);
            p.causeFallDamage(0.4f, 1f, p.damageSources().fall());
            CoreTests.eq(h, 20f, near.getHealth(), "a fall under half a block: no stride");
            int fx = PlayerFx.sentBy(p).size();
            land(p);
            GearScoreTests.near(h, 18, near.getHealth(), 1e-4, "the stride: 2 (magic, through armour)");
            h.assertTrue(near.hasEffect(MobEffects.MOVEMENT_SLOWDOWN) && near.getEffect(MobEffects.MOVEMENT_SLOWDOWN).getAmplifier() == 1, "frost: Slowness II");
            h.assertTrue(near.isOnFire(), "magma: on fire");
            Vec3 v = near.getDeltaMovement();
            h.assertTrue(v.horizontalDistance() > 0.45 && v.x > 0, "tide: pushed away from the player (+x), past the hit's own knockback (0.4): " + v);
            h.assertTrue(Math.abs(v.y) < 1e-6, "the push is level: no lift of its own (a fresh zombie is not on the ground, the hit lifts none): " + v);
            CoreTests.eq(h, 20f, far.getHealth(), "a monster 8 blocks off is untouched");
            h.assertTrue(PlayerFx.sentBy(p).size() >= fx + 3, "a shockwave ring per worn element (frost, magma, tide)");
            near.invulnerableTime = 0;
            land(p);
            GearScoreTests.near(h, 18, near.getHealth(), 1e-4, "at most once a second");
            // Another player (its own gap), in the Ascendant set at stage V: the Titan's abilities are not the Ascendant's.
            wearAscendant(ascendant, 5);
            ArmorSets.syncBonuses(ascendant);
            ascendant.setSprinting(true);
            near.invulnerableTime = 0;
            // An Ascendant wearer flies (the set's creative flight): vanilla sends a flier's landing no LivingFallEvent, so the gate is asked directly.
            TitanAbilities.onLand(new LivingFallEvent(ascendant, 1.25f, 1f));
            GearScoreTests.near(h, 18, near.getHealth(), 1e-4, "an Ascendant wearer has no stride");
            CoreTests.removePlayers(h, ascendant); // its Crown (set stage IV and up) would raise the next players' strides by 10 %
            // Other players (each its own gap): a storm set's stride, then an un-infused set's.
            wearTitan(storm, 4, Element.STORM);
            storm.setSprinting(true);
            near.invulnerableTime = 0;
            land(storm);
            GearScoreTests.near(h, 15, near.getHealth(), 1e-4, "storm: 2 and 1 as lightning, in the same hit (a second hit of 1 would be refused)");
            wearTitan(plain, 4);
            plain.setSprinting(true);
            near.invulnerableTime = 0;
            land(plain);
            GearScoreTests.near(h, 13, near.getHealth(), 1e-4, "an un-infused set's stride: 2");
            h.assertTrue(PlayerFx.sentBy(plain).stream().anyMatch(s -> s.spec().kind() == Fx2.Kind.POOL), "and a plain ring: never unseen");
            // High over the test's barrier roof, no landing in reach: a flier keeps the hit's knockback and takes the tide's push whole
            // (ruling B.20); a walker at a ledge is stopped on it, as ever.
            h.setBlock(new BlockPos(8, 19, 10), Blocks.STONE);
            Vec3 edge = h.absoluteVec(new Vec3(8.05, 20, 10.5)), air = h.absoluteVec(new Vec3(12.5, 20, 10.5));
            ledge.moveTo(edge.x, edge.y, edge.z);
            vex.moveTo(air.x, air.y, air.z);
            h.assertFalse(SafePush.landsOnGround(vex, new Vec3(1, 0, 0)), "no landing in the Vex's reach");
            wearTitan(high, 4, Element.TIDE);
            high.setSprinting(true);
            land(high);
            GearScoreTests.near(h, 0.4 + 0.6, vex.getDeltaMovement().x, 1e-6, "a Vex high over the ground: the knockback and the push, whole");
            h.assertTrue(ledge.getHealth() < ledge.getMaxHealth(), "the zombie at the ledge is struck");
            GearScoreTests.near(h, 0, ledge.getDeltaMovement().horizontalDistance(), 1e-9, "and stopped at the ledge");
        } finally {
            vex.discard();
            h.setBlock(new BlockPos(8, 19, 10), Blocks.AIR);
            CoreTests.removePlayers(h, p, ascendant, storm, plain, high);
        }
        h.succeed();
    }

    /**
     * Primal Force (G at set stage V): every monster within 6 blocks takes 8, plus 3 as lightning for a storm piece, and each
     * worn element's touch (frost Slowness II for 4 s, tide a push away); its look is the ice ring, the wave, the bolts and
     * the lava burst; 45 s of cooldown; nothing at IV, nothing from a spectator or a dead player.
     */
    @GameTest(template = CoreTests.FLOOR, batch = TITAN)
    public static void primalForceStrikesEveryWornElement(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 4.5));
        Zombie near = zombie(h, 9, 4), far = zombie(h, 13, 4);
        try {
            wearTitan(p, 4, Element.FROST, Element.TIDE, Element.STORM, Element.MAGMA);
            ArmorSets.onKey(p, 1);
            CoreTests.eq(h, 20f, near.getHealth(), "set stage IV: G does nothing");
            wearTitan(p, 5, Element.FROST, Element.TIDE, Element.STORM, Element.MAGMA);
            p.setGameMode(GameType.SPECTATOR);
            ArmorSets.onKey(p, 1);
            p.setGameMode(GameType.SURVIVAL);
            CoreTests.eq(h, 20f, near.getHealth(), "a spectator's G does nothing");
            p.setHealth(0);
            ArmorSets.onKey(p, 1);
            p.setHealth(20);
            CoreTests.eq(h, 20f, near.getHealth(), "a dead player's G does nothing");
            int fx = PlayerFx.sentBy(p).size();
            ArmorSets.onKey(p, 1);
            GearScoreTests.near(h, 9, near.getHealth(), 1e-4, "8, and 3 as lightning (storm)");
            MobEffectInstance slow = near.getEffect(MobEffects.MOVEMENT_SLOWDOWN);
            h.assertTrue(slow != null && slow.getAmplifier() == 1 && slow.getDuration() == 80, "frost: Slowness II for 4 s: " + slow);
            h.assertTrue(near.isOnFire(), "magma burns");
            Vec3 v = near.getDeltaMovement();
            h.assertTrue(v.horizontalDistance() > 0.45 && v.x > 0, "tide: pushed away from the player (+x), past the hit's own knockback (0.4): " + v);
            CoreTests.eq(h, 20f, far.getHealth(), "a monster 9 blocks off is untouched");
            List<PlayerFx.Sent> sent = PlayerFx.sentBy(p).subList(fx, PlayerFx.sentBy(p).size());
            Set<Fx2.Material> mats = sent.stream().map(s -> s.spec().material()).collect(Collectors.toSet());
            h.assertTrue(mats.containsAll(Set.of(Fx2.Material.ICE, Fx2.Material.WATER, Fx2.Material.LAVA)), "ice, water, lava: " + mats);
            h.assertTrue(sent.stream().anyMatch(s -> s.spec().kind() == Fx2.Kind.BOLT), "and lightning");
            int after = PlayerFx.sentBy(p).size();
            near.invulnerableTime = 0;
            ArmorSets.onKey(p, 1);
            GearScoreTests.near(h, 9, near.getHealth(), 1e-4, "cooldown: no second strike");
            CoreTests.eq(h, after, PlayerFx.sentBy(p).size(), "and no second look");
            CoreTests.eq(h, 900, TitanAbilities.PRIMAL_COOLDOWN, "45 s");
        } finally {
            CoreTests.removePlayers(h, p);
        }
        h.succeed();
    }

    /**
     * The limits (decision C.5, the coordinator's R12): a boss takes both strikes through its own hurt, under its 8 % cap (at
     * 50 health the cap is 4, under Primal Force's 8); the stride gives it its 2 only, no touch (it may come every second);
     * Primal Force slows and burns it too; neither ever pushes it.
     */
    @GameTest(template = CoreTests.FLOOR, batch = TITAN)
    public static void primalForceSparesABossItsLimits(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 4.5));
        SentinelConstruct boss = h.spawn(Empire.SENTINEL.get(), new BlockPos(7, 2, 4));
        try {
            boss.setNoAi(true);
            boss.skipIntro();
            boss.getAttribute(Attributes.MAX_HEALTH).setBaseValue(50);
            boss.setHealth(50);
            CoreTests.eq(h, 50f, boss.getMaxHealth(), "a boss of 50 health: its cap is 4");
            wearTitan(p, 4, Element.FROST, Element.MAGMA, Element.TIDE);
            p.setSprinting(true);
            land(p);
            GearScoreTests.near(h, 48, boss.getHealth(), 1e-3, "the stride: its 2 through the boss's hurt");
            h.assertFalse(boss.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "the stride never slows a boss");
            h.assertFalse(boss.isOnFire(), "nor burns it");
            h.assertTrue(boss.getDeltaMovement().horizontalDistance() < 1e-6, "nor pushes it: " + boss.getDeltaMovement());
            wearTitan(p, 5, Element.FROST, Element.MAGMA, Element.TIDE);
            boss.invulnerableTime = 0;
            float before = boss.getHealth();
            ArmorSets.onKey(p, 1);
            float lost = before - boss.getHealth();
            h.assertTrue(lost > 0 && lost <= 4 + 1e-3, "Primal Force's 8 through the boss's hurt, under its cap of 4: " + lost);
            h.assertTrue(boss.hasEffect(MobEffects.MOVEMENT_SLOWDOWN) && boss.isOnFire(), "Primal Force keeps its frost and fire on a boss");
            h.assertTrue(boss.getDeltaMovement().horizontalDistance() < 1e-6, "the tide never pushes a boss: " + boss.getDeltaMovement());
        } finally {
            CoreTests.cleanUp(h, boss, p);
        }
        h.succeed();
    }
}

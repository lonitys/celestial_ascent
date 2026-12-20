package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.armor.ArmorSets;
import com.celestialascent.armor.PlayerFx;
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
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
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

    /** A full Titan set at a stage, its pieces infused helmet first with {@code elements}. */
    static void wearTitan(ServerPlayer p, int stage, Element... elements) {
        List<ItemStack> set = List.of(new ItemStack(Titans.HELMET.get()), new ItemStack(Titans.CHESTPLATE.get()),
                new ItemStack(Titans.LEGGINGS.get()), new ItemStack(Titans.BOOTS.get()));
        EquipmentSlot[] slots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
        for (int i = 0; i < 4; i++) {
            ItemStack s = set.get(i);
            s.set(Titans.ELEMENT.get(), elements[i % elements.length]);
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
     * (frost slows, tide pushes, magma burns); at most once a second; never without a sprint, below stage IV, or for an
     * Ascendant wearer (amendment 2).
     */
    @GameTest(template = CoreTests.FLOOR, batch = TITAN)
    public static void titanStrideLandsWithTheWornElements(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 4.5));
        ServerPlayer ascendant = Bosses2Tests.survivalPlayer(h, new Vec3(5.5, 2, 4.5));
        Zombie near = zombie(h, 6, 4), far = zombie(h, 12, 4);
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
            int fx = PlayerFx.sentBy(p).size();
            land(p);
            GearScoreTests.near(h, 18, near.getHealth(), 1e-4, "the stride: 2 (magic, through armour)");
            h.assertTrue(near.hasEffect(MobEffects.MOVEMENT_SLOWDOWN) && near.getEffect(MobEffects.MOVEMENT_SLOWDOWN).getAmplifier() == 1, "frost: Slowness II");
            h.assertTrue(near.isOnFire(), "magma: on fire");
            h.assertTrue(near.getDeltaMovement().horizontalDistance() > 0.45, "tide: pushed away, past the hit's own knockback (0.4): " + near.getDeltaMovement());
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
        } finally {
            CoreTests.removePlayers(h, p, ascendant);
        }
        h.succeed();
    }

    /**
     * Primal Force (G at set stage V): every monster within 6 blocks takes 8, plus 3 as lightning for a storm piece, and each
     * worn element's touch; its look is the ice ring, the wave, the bolts and the lava burst; 45 s of cooldown; nothing at IV.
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
            int fx = PlayerFx.sentBy(p).size();
            ArmorSets.onKey(p, 1);
            GearScoreTests.near(h, 9, near.getHealth(), 1e-4, "8, and 3 as lightning (storm)");
            h.assertTrue(near.hasEffect(MobEffects.MOVEMENT_SLOWDOWN) && near.isOnFire(), "frost slows, magma burns");
            h.assertTrue(near.getDeltaMovement().horizontalDistance() > 0.45, "tide: pushed away, past the hit's own knockback (0.4): " + near.getDeltaMovement());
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

    /** The limits (decision C.5): Primal Force hits a boss through its own hurt (under its 8 % cap) and never pushes it. */
    @GameTest(template = CoreTests.FLOOR, batch = TITAN)
    public static void primalForceSparesABossItsLimits(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 4.5));
        SentinelConstruct boss = h.spawn(Empire.SENTINEL.get(), new BlockPos(9, 2, 4));
        try {
            boss.setNoAi(true);
            boss.skipIntro();
            wearTitan(p, 5, Element.TIDE);
            float before = boss.getHealth();
            ArmorSets.onKey(p, 1);
            float lost = before - boss.getHealth();
            h.assertTrue(lost > 0 && lost <= boss.getMaxHealth() * 0.08f + 1e-3, "the boss took the strike through its hurt, under its cap: " + lost);
            h.assertTrue(boss.getDeltaMovement().horizontalDistance() < 1e-6, "the tide never pushes a boss: " + boss.getDeltaMovement());
        } finally {
            CoreTests.cleanUp(h, boss, p);
        }
        h.succeed();
    }
}

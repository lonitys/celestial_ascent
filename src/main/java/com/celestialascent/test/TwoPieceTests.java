package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.armor.ArmorSets;
import com.celestialascent.armor.SetId;
import com.celestialascent.boss.difficulty.BossReference;
import com.celestialascent.boss.difficulty.GearScore;
import com.celestialascent.effects.GroundedEffect;
import com.celestialascent.titans.Element;
import com.celestialascent.titans.Titans;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForgeMod;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.Map;

/** Set bonuses 2.0 (spec §2.1): two pieces of a set bring its 2-piece bonus, mixed sets both, a full set its own too. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class TwoPieceTests {
    private TwoPieceTests() {}

    static final String TWO = "c1_two_piece";

    static void wear(ServerPlayer p, String set, String... pieces) {
        for (String piece : pieces) {
            ItemStack s = BenchGear.enchanted(p.serverLevel(), "celestialascent:" + set + "_" + piece, null, 0);
            p.setItemSlot(p.getEquipmentSlotForItem(s), s);
        }
    }

    /** One player tick's set dispatch (ArmorSets.onTick), without the movement a doTick() would also run. */
    static void tick(ServerPlayer p) {
        ArmorSets.onTick(new PlayerTickEvent.Post(p));
    }

    static boolean has(ServerPlayer p, Holder<Attribute> attr, String id) {
        return p.getAttribute(attr).getModifier(ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, id)) != null;
    }

    /**
     * {@code p} respawned with its armour kept on (keepInventory), as PlayerList.respawn does it: a new player entity under
     * the same UUID, without the old one's transient modifiers, on the old one's connection, and the respawn event fired
     * for the new one. It is in no player list: the test removes {@code p}.
     */
    static ServerPlayer respawned(GameTestHelper h, ServerPlayer p) {
        ServerPlayer again = new ServerPlayer(h.getLevel().getServer(), h.getLevel(), p.getGameProfile(), p.clientInformation());
        again.connection = p.connection;
        for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            again.setItemSlot(slot, p.getItemBySlot(slot).copy());
        }
        ArmorSets.onRespawn(new PlayerEvent.PlayerRespawnEvent(again, false));
        return again;
    }

    /**
     * The Titan 2-piece (the coordinator's answer Q1: each worn element's whole level I): frost's freeze immunity and its
     * slow on an attacker, storm's +10 % speed, tide's water breathing and faster swimming, magma's fire resistance; one
     * piece gives none of it.
     */
    @GameTest(template = CoreTests.FLOOR, batch = TWO)
    public static void titanTwoPieceGivesItsElementsAtLevelOne(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 4.5));
        Zombie zombie = h.spawnWithNoFreeWill(EntityType.ZOMBIE, new BlockPos(6, 2, 4));
        try {
            Bosses2Tests.hurtable(p);
            ItemStack helm = new ItemStack(Titans.HELMET.get()), chest = new ItemStack(Titans.CHESTPLATE.get());
            helm.set(Titans.ELEMENT.get(), Element.FROST);
            chest.set(Titans.ELEMENT.get(), Element.STORM);
            p.setItemSlot(EquipmentSlot.HEAD, helm);
            tick(p);
            h.assertFalse(p.isInvulnerableTo(p.damageSources().freeze()), "one piece: nothing");
            p.setItemSlot(EquipmentSlot.CHEST, chest);
            tick(p);
            CoreTests.eq(h, Map.of(SetId.TITAN, 2), ArmorSets.pieceCounts(p), "two titan pieces");
            h.assertTrue(p.isInvulnerableTo(p.damageSources().freeze()), "frost I: freeze immunity");
            GearScoreTests.near(h, 0.10, p.getAttribute(Attributes.MOVEMENT_SPEED).getModifier(
                    ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "titan_storm_speed")).amount(), 1e-9, "storm I: +10 % speed");
            p.hurt(p.damageSources().mobAttack(zombie), 1);
            MobEffectInstance slow = zombie.getEffect(MobEffects.MOVEMENT_SLOWDOWN);
            h.assertTrue(slow != null && slow.getAmplifier() == 1, "frost I: the attacker slowed (Slowness II)");
            ItemStack tideBoots = new ItemStack(Titans.BOOTS.get());
            tideBoots.set(Titans.ELEMENT.get(), Element.TIDE);
            p.setItemSlot(EquipmentSlot.FEET, tideBoots);
            tick(p);
            h.assertTrue(p.hasEffect(MobEffects.WATER_BREATHING), "tide I: water breathing");
            h.assertTrue(has(p, NeoForgeMod.SWIM_SPEED, "titan_tide_swim"), "tide I: faster swimming");
            GearScoreTests.near(h, 0.35, p.getAttribute(NeoForgeMod.SWIM_SPEED).getModifier(
                    ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "titan_tide_swim")).amount(), 1e-9, "tide I: swimming +35 %");
            ItemStack magmaBoots = new ItemStack(Titans.BOOTS.get());
            magmaBoots.set(Titans.ELEMENT.get(), Element.MAGMA);
            p.setItemSlot(EquipmentSlot.FEET, magmaBoots);
            tick(p);
            h.assertTrue(p.hasEffect(MobEffects.FIRE_RESISTANCE), "magma I (magma boots, still three pieces): fire resistance");
            h.assertFalse(has(p, NeoForgeMod.SWIM_SPEED, "titan_tide_swim"), "no tide piece left: the faster swimming goes");
            p.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
            p.setItemSlot(EquipmentSlot.FEET, ItemStack.EMPTY);
            tick(p);
            h.assertFalse(has(p, Attributes.MOVEMENT_SPEED, "titan_storm_speed"), "down to one piece: the speed goes");
            h.assertFalse(p.isInvulnerableTo(p.damageSources().freeze()), "and the freeze immunity");
        } finally {
            CoreTests.removePlayers(h, p);
            zombie.discard();
        }
        h.succeed();
    }

    /** The Imperial 2-piece: +0.5 entity and block reach; the full set's +1 and the 2-piece's +0.5 together. */
    @GameTest(template = CoreTests.FLOOR, batch = TWO)
    public static void imperialTwoPieceReaches(GameTestHelper h) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        try {
            double entity = p.getAttributeValue(Attributes.ENTITY_INTERACTION_RANGE), block = p.getAttributeValue(Attributes.BLOCK_INTERACTION_RANGE);
            wear(p, "imperial", "helmet", "boots");
            ArmorSets.syncBonuses(p);
            GearScoreTests.near(h, entity + 0.5, p.getAttributeValue(Attributes.ENTITY_INTERACTION_RANGE), 1e-9, "two pieces: +0.5 reach");
            GearScoreTests.near(h, block + 0.5, p.getAttributeValue(Attributes.BLOCK_INTERACTION_RANGE), 1e-9, "two pieces: +0.5 block reach");
            h.assertTrue(has(p, Attributes.ENTITY_INTERACTION_RANGE, "set2_imperial_reach"), "by its own id");
            wear(p, "imperial", "chestplate", "leggings");
            ArmorSets.syncBonuses(p);
            GearScoreTests.near(h, entity + 1.5, p.getAttributeValue(Attributes.ENTITY_INTERACTION_RANGE), 1e-9, "the full set: +1 and +0.5");
            p.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
            p.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
            p.setItemSlot(EquipmentSlot.LEGS, ItemStack.EMPTY);
            ArmorSets.syncBonuses(p);
            GearScoreTests.near(h, entity, p.getAttributeValue(Attributes.ENTITY_INTERACTION_RANGE), 1e-9, "one piece: none");
        } finally {
            CoreTests.removePlayers(h, p);
        }
        h.succeed();
    }

    /**
     * The Stellar 2-piece: slow falling while sneaking in the air and falling; not while Grounded, not without sneaking;
     * idle under the full Stellar set (the coordinator's decision R2), which glides while not sneaking and whose wearer
     * sneaks to drop fast.
     */
    @GameTest(template = CoreTests.FLOOR, batch = TWO)
    public static void stellarTwoPieceSlowFallsWhileSneaking(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 4.5));
        try {
            wear(p, "stellar", "leggings", "boots");
            p.setOnGround(false);
            p.setDeltaMovement(0, -0.5, 0);
            p.setShiftKeyDown(false);
            tick(p);
            h.assertFalse(p.hasEffect(MobEffects.SLOW_FALLING), "two pieces, not sneaking: no slow falling (the glide is the full set's)");
            p.setShiftKeyDown(true);
            tick(p);
            h.assertTrue(p.hasEffect(MobEffects.SLOW_FALLING), "sneaking in the air: slow falling");
            p.removeEffect(MobEffects.SLOW_FALLING);
            p.addEffect(new MobEffectInstance(GroundedEffect.GROUNDED, 100));
            tick(p);
            h.assertFalse(p.hasEffect(MobEffects.SLOW_FALLING), "never while Grounded");
            p.removeEffect(GroundedEffect.GROUNDED);
            wear(p, "stellar", "helmet", "chestplate");
            p.setDeltaMovement(0, -0.5, 0);
            tick(p);
            h.assertFalse(p.hasEffect(MobEffects.SLOW_FALLING), "the full set, sneaking: it drops fast (its glide and sneak-to-drop win)");
            p.setShiftKeyDown(false);
            tick(p);
            h.assertTrue(p.hasEffect(MobEffects.SLOW_FALLING), "the full set, not sneaking: its own glide");
        } finally {
            CoreTests.removePlayers(h, p);
        }
        h.succeed();
    }

    /** The Void 2-piece: immune to Darkness. */
    @GameTest(template = CoreTests.FLOOR, batch = TWO)
    public static void voidTwoPieceIgnoresDarkness(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 4.5));
        try {
            wear(p, "void", "helmet");
            p.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 200));
            tick(p);
            h.assertTrue(p.hasEffect(MobEffects.DARKNESS), "one piece: Darkness stays");
            wear(p, "void", "chestplate");
            tick(p);
            h.assertFalse(p.hasEffect(MobEffects.DARKNESS), "two pieces: Darkness goes");
        } finally {
            CoreTests.removePlayers(h, p);
        }
        h.succeed();
    }

    /**
     * The Ascendant 2-piece: +4 health, scored like the full set's (B1); a full set has 20 + 20 + 4; the reference row says
     * 44. A respawn with the armour kept on (keepInventory) brings both back at the new entity's first tick
     * (ArmorSets.onRespawn), though the pieces worn never changed.
     */
    @GameTest(template = CoreTests.FLOOR, batch = TWO)
    public static void ascendantTwoPieceHealthCounts(GameTestHelper h) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        try {
            wear(p, "ascendant", "helmet", "chestplate");
            BenchGear.applyEquipment(p);
            GearScoreTests.near(h, 24, p.getAttributeValue(Attributes.MAX_HEALTH), 1e-9, "two pieces: +4 health");
            GearScoreTests.near(h, 24, GearScore.maxHealth(p), 1e-9, "the gear score counts it");
            tick(p);
            ServerPlayer again = respawned(h, p);
            GearScoreTests.near(h, 20, again.getAttributeValue(Attributes.MAX_HEALTH), 1e-9, "a new entity has no set modifier");
            tick(again);
            GearScoreTests.near(h, 24, again.getAttributeValue(Attributes.MAX_HEALTH), 1e-9, "respawned with the two pieces on: +4 health again");
            wear(p, "ascendant", "leggings", "boots");
            BenchGear.applyEquipment(p);
            GearScoreTests.near(h, 44, GearScore.maxHealth(p), 1e-9, "the full set: 20 + 20 + 4");
            GearScoreTests.near(h, 44, BossReference.row("first_ascendant").maxHealth(), 1e-9, "the First Ascendant's reference row (decision B.5)");
            tick(p);
            ServerPlayer third = respawned(h, p);
            tick(third);
            GearScoreTests.near(h, 44, third.getAttributeValue(Attributes.MAX_HEALTH), 1e-9, "respawned with the full set on: 20 + 20 + 4 again");
            h.assertTrue(third.getAttributeValue(NeoForgeMod.CREATIVE_FLIGHT) > 0, "and the full set's flight");
        } finally {
            CoreTests.removePlayers(h, p);
        }
        h.succeed();
    }

    /** Decision C.3: two Imperial and two Void pieces get both 2-piece bonuses; a piece taken off, no full set changing, drops one. */
    @GameTest(template = CoreTests.FLOOR, batch = TWO)
    public static void mixedSetsGetBothAndLoseOneWithAPiece(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 4.5));
        try {
            wear(p, "imperial", "helmet", "chestplate");
            wear(p, "void", "leggings", "boots");
            tick(p);
            CoreTests.eq(h, Map.of(SetId.IMPERIAL, 2, SetId.VOID, 2), ArmorSets.pieceCounts(p), "two and two");
            h.assertTrue(has(p, Attributes.ENTITY_INTERACTION_RANGE, "set2_imperial_reach"), "the Imperial 2-piece");
            p.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 200));
            tick(p);
            h.assertFalse(p.hasEffect(MobEffects.DARKNESS), "the Void 2-piece");
            p.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.NETHERITE_BOOTS));
            p.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.NETHERITE_HELMET));
            tick(p);
            h.assertFalse(has(p, Attributes.ENTITY_INTERACTION_RANGE, "set2_imperial_reach"), "one Imperial piece left: its bonus goes at the next tick");
            p.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 200));
            tick(p);
            h.assertTrue(p.hasEffect(MobEffects.DARKNESS), "one Void piece left: Darkness stays");
        } finally {
            CoreTests.removePlayers(h, p);
        }
        h.succeed();
    }
}

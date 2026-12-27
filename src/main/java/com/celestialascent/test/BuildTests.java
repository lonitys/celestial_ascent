package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.armor.ArmorSets;
import com.celestialascent.armor.SetId;
import com.celestialascent.boss.difficulty.GearScore;
import com.celestialascent.empire.Empire;
import com.celestialascent.evolution.Stages;
import com.celestialascent.evolution.build.Build;
import com.celestialascent.evolution.perk.PerkId;
import com.celestialascent.evolution.perk.PerkOption;
import com.celestialascent.evolution.perk.PerkValues;
import com.celestialascent.evolution.socket.PowerId;
import com.celestialascent.evolution.socket.PowerValues;
import com.celestialascent.titans.Element;
import com.celestialascent.titans.FrostTitan;
import com.celestialascent.titans.MagmaTitan;
import com.celestialascent.titans.Titans;
import com.celestialascent.weapons.WeaponKind;
import com.celestialascent.weapons.Weapons;
import net.minecraft.core.Holder;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The build's dispatch (spec §3.1, §4.1, §6.1; decisions C.2, C.9, H; answer Q1): read from the items without a tick,
 * each power counted at most three times, the declared modifiers on the item and on the player under the build's ids, the
 * gear score left as it was, and the modifiers gone with their gear.
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class BuildTests {
    private BuildTests() {}

    static final String BUILD = "c2_build";

    /**
     * Decision C.2: a player that never ticks has its build, read from what it wears and holds: the reached perks (not a
     * pending pick), the armour pieces' sockets as armour powers, the main hand's as weapon powers. An armour piece in the
     * hand and a weapon in the off hand give nothing; one stack's build alone (ofStack) is what that slot would give.
     */
    @GameTest(template = CoreTests.FLOOR, batch = BUILD)
    public static void aBuildIsReadWithoutATick(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 4.5));
        try {
            h.assertTrue(Build.of(p) == Build.EMPTY && Build.of(p).isEmpty(), "nothing worn: the empty build");
            ItemStack helmet = BuildTestKit.perks(BuildTestKit.at(Empire.HELMET.get(), 3), PerkOption.A, PerkOption.B, PerkOption.A);
            ItemStack chest = BuildTestKit.sockets(BuildTestKit.at(Empire.CHESTPLATE.get(), 4), "void_sovereign", "frost_titan");
            ItemStack sword = BuildTestKit.sockets(BuildTestKit.perks(BuildTestKit.at(Weapons.get(SetId.IMPERIAL, WeaponKind.SWORD).get(), 3),
                    PerkOption.B), "storm_titan");
            BuildTestKit.wear(p, helmet, chest);
            BuildTestKit.hold(p, sword);
            Build b = Build.of(p);
            CoreTests.eq(h, Set.of(PerkId.HUNTERS_SIGHT, PerkId.VIGILANCE, PerkId.FLOW), b.perks(),
                    "the worn helmet's II and III and the held sword's II; the helmet's IV A is pending");
            CoreTests.eq(h, EquipmentSlot.HEAD, b.slotOf(PerkId.VIGILANCE), "the helmet's perk acts from the head");
            CoreTests.eq(h, 1, b.copies(PowerId.VOID_SOVEREIGN_ARMOR), "the chest's Void splitter: an armour power");
            CoreTests.eq(h, 1, b.copies(PowerId.FROST_TITAN_ARMOR), "and its Frost one");
            CoreTests.eq(h, 1, b.copies(PowerId.STORM_TITAN_WEAPON), "the sword's Storm splitter: a weapon power");
            CoreTests.eq(h, 0, b.copies(PowerId.STORM_TITAN_ARMOR), "never the other side");
            CoreTests.eq(h, Set.of(PerkId.HUNTERS_SIGHT, PerkId.VIGILANCE), Build.ofStack(helmet, EquipmentSlot.HEAD).perks(), "one helmet's build");
            h.assertTrue(Build.ofStack(helmet, EquipmentSlot.MAINHAND).isEmpty(), "a helmet held: nothing");
            BuildTestKit.hold(p, BuildTestKit.sockets(BuildTestKit.at(Empire.LEGGINGS.get(), 5), "sun_herald"));
            p.setItemSlot(EquipmentSlot.OFFHAND, sword);
            Build held = Build.of(p);
            h.assertFalse(held.has(PerkId.FLOW), "a sword in the off hand: none of its perks");
            CoreTests.eq(h, 0, held.copies(PowerId.SUN_HERALD_ARMOR) + held.copies(PowerId.SUN_HERALD_WEAPON), "leggings in the hand: none of their powers");
            CoreTests.eq(h, 1, held.copies(PowerId.VOID_SOVEREIGN_ARMOR), "the worn chest still counts");
        } finally {
            CoreTests.removePlayers(h, p);
        }
        h.succeed();
    }

    /**
     * Spec §4.1, decisions B.4 and B.5: twelve Void Sovereign splitters in four armour pieces count three times, the held
     * sword's three are another power counted on their own; each power's hooks are called once with its count; the
     * declared player modifiers scale with the counted copies (+2 health a copy: +6, answer Q1), and a second power's next
     * to them. A relog keeps the health they allow: the tick syncs them before it restores the kept health (R10).
     */
    @GameTest(template = CoreTests.FLOOR, batch = BUILD)
    public static void aPowerCountsAtMostThreeTimes(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 4.5));
        try {
            BuildTestKit.wear(p, voids(Empire.HELMET.get()), voids(Empire.CHESTPLATE.get()), voids(Empire.LEGGINGS.get()), voids(Empire.BOOTS.get()));
            BuildTestKit.hold(p, voids(Weapons.get(SetId.VOID, WeaponKind.SWORD).get()));
            Build b = Build.of(p);
            CoreTests.eq(h, 12, b.rawCopies(PowerId.VOID_SOVEREIGN_ARMOR), "twelve Void splitters in the armour");
            CoreTests.eq(h, 3, b.copies(PowerId.VOID_SOVEREIGN_ARMOR), "three count");
            CoreTests.eq(h, 3, b.copies(PowerId.VOID_SOVEREIGN_WEAPON), "the sword's three: another power, counted on its own");
            CoreTests.eq(h, Map.of(PowerId.VOID_SOVEREIGN_ARMOR, 3, PowerId.VOID_SOVEREIGN_WEAPON, 3), b.powers(), "the counted powers");
            int[] calls = {0};
            b.forEach((part, n) -> {
                if (n == 3) calls[0]++;
            });
            CoreTests.eq(h, 2, calls[0], "each power's hooks once, with its three copies");
            float before = p.getMaxHealth();
            Build.syncPlayer(p);
            GearScoreTests.near(h, 3 * PowerValues.VOID_HEALTH, amount(p, Attributes.MAX_HEALTH, "void_sovereign_armor_health"), 1e-9,
                    "+2 health a counted copy: +6");
            GearScoreTests.near(h, before + 6, p.getMaxHealth(), 1e-6, "on the player");
            p.setItemSlot(EquipmentSlot.HEAD, BuildTestKit.sockets(BuildTestKit.at(Empire.HELMET.get(), 5), "first_ascendant", "first_ascendant", "first_ascendant"));
            Build.syncPlayer(p);
            CoreTests.eq(h, 9, Build.of(p).rawCopies(PowerId.VOID_SOVEREIGN_ARMOR), "nine Void splitters left");
            GearScoreTests.near(h, 3 * PowerValues.VOID_HEALTH, amount(p, Attributes.MAX_HEALTH, "void_sovereign_armor_health"), 1e-9, "still three count");
            GearScoreTests.near(h, 3 * PowerValues.ASCENDANT_HEALTH, amount(p, Attributes.MAX_HEALTH, "first_ascendant_armor_health"), 1e-9,
                    "the First Ascendant's +1 health a copy");
            GearScoreTests.near(h, 3 * PowerValues.ASCENDANT_SPEED, amount(p, Attributes.MOVEMENT_SPEED, "first_ascendant_armor_speed"), 1e-9,
                    "and his +3 % speed a copy");
            // R10, answer Q1: a relog keeps the health the build's player modifiers allow: the tick syncs them before it restores.
            float full = p.getMaxHealth();
            p.setHealth(full);
            ArmorSets.onLogout(new PlayerEvent.PlayerLoggedOutEvent(p));
            ServerPlayer relogged = TwoPieceTests.relogged(h, p);
            GearScoreTests.near(h, 20, relogged.getHealth(), 1e-6, "logged in again: clamped to the max health without the build");
            TwoPieceTests.tick(relogged);
            GearScoreTests.near(h, full, relogged.getHealth(), 1e-6, "its first tick: the build's health, then the relogged health (R10)");
        } finally {
            CoreTests.removePlayers(h, p);
        }
        h.succeed();
    }

    /**
     * Decision H.4, spec §4.1 and §1.5: a Titan set and a frost titan sword at stage V score exactly the same with a full
     * build as without: the chest's Padding and Unbending and the sword's Flow (item modifiers, dropped by the stage-I
     * copy), the Void and First Ascendant armour powers (player modifiers under the build's prefix, which the score skips),
     * the Colossus weapon reach; the applied values grew.
     */
    @GameTest(template = CoreTests.FLOOR, batch = BUILD)
    public static void perksAndSocketsLeaveTheGearScoreAsItWas(GameTestHelper h) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        FrostTitan frost = Titans.FROST_TITAN.get().create(h.getLevel());
        MagmaTitan magma = Titans.MAGMA_TITAN.get().create(h.getLevel());
        try {
            p.getInventory().clearContent();
            for (String piece : List.of("helmet", "chestplate", "leggings", "boots")) {
                ItemStack s = BenchGear.enchanted(h.getLevel(), "celestialascent:titan_" + piece, Enchantments.PROTECTION, 0);
                s.set(Stages.STAGE.get(), 5);
                p.setItemSlot(p.getEquipmentSlotForItem(s), s);
            }
            ItemStack sword = BenchGear.enchanted(h.getLevel(), "celestialascent:titan_sword", Enchantments.SHARPNESS, 0);
            sword.set(Titans.ELEMENT.get(), Element.FROST);
            sword.set(Stages.STAGE.get(), 5);
            p.getInventory().setItem(0, sword);
            p.getInventory().selected = 0;
            BuildTestKit.apply(p);
            double offense = GearScore.offense(p, magma), defense = GearScore.defense(p, frost, 9), health = GearScore.maxHealth(p);
            double armor = GearScore.armor(p), toughness = GearScore.toughness(p);
            double maxHealth = p.getMaxHealth(), speed = p.getAttributeValue(Attributes.ATTACK_SPEED), reach = p.getAttributeValue(Attributes.ENTITY_INTERACTION_RANGE);
            ItemStack chest = p.getItemBySlot(EquipmentSlot.CHEST);
            BuildTestKit.perks(chest, PerkOption.B, PerkOption.A, PerkOption.A, PerkOption.B);
            BuildTestKit.sockets(chest, "void_sovereign", "void_sovereign", "void_sovereign");
            BuildTestKit.sockets(p.getItemBySlot(EquipmentSlot.HEAD), "sentinel_construct", "first_ascendant", "void_sovereign");
            BuildTestKit.perks(sword, PerkOption.B, PerkOption.A, PerkOption.A, PerkOption.A);
            BuildTestKit.sockets(sword, "first_ascendant", "ender_colossus", "storm_titan");
            BuildTestKit.apply(p);
            GearScoreTests.near(h, maxHealth + PerkValues.PADDING_HEALTH + PerkValues.UNBENDING_HEALTH + 3 * PowerValues.VOID_HEALTH + PowerValues.ASCENDANT_HEALTH,
                    p.getMaxHealth(), 1e-6, "applied: Padding, Unbending, three of four Void splitters, the First Ascendant's +1");
            GearScoreTests.near(h, speed * (1 + PerkValues.FLOW), p.getAttributeValue(Attributes.ATTACK_SPEED), 1e-6, "applied: Flow's +5 % attack speed");
            GearScoreTests.near(h, reach + PowerValues.COLOSSUS_REACH, p.getAttributeValue(Attributes.ENTITY_INTERACTION_RANGE), 1e-6, "applied: the Colossus reach");
            GearScoreTests.near(h, offense, GearScore.offense(p, magma), 0, "offense as without the build");
            GearScoreTests.near(h, defense, GearScore.defense(p, frost, 9), 0, "defense as without it");
            GearScoreTests.near(h, health, GearScore.maxHealth(p), 0, "max health as without it");
            GearScoreTests.near(h, armor, GearScore.armor(p), 0, "armour as without it");
            GearScoreTests.near(h, toughness, GearScore.toughness(p), 0, "toughness as without it");
            p.getInventory().selected = 4; // the sword on the hotbar, not held
            BuildTestKit.apply(p);
            GearScoreTests.near(h, offense, GearScore.offense(p, magma), 0, "the build's sword on the hotbar, not held: offense as without it");
        } finally {
            frost.discard();
            magma.discard();
            CoreTests.removePlayers(h, p);
        }
        h.succeed();
    }

    /**
     * Decision C.9: the build's modifiers carry the build's prefix under the stage prefix (the gear score skips them), the
     * player-level ones a prefix of their own; an item modifier sits in its piece's slot alone, and the sync leaves it on the
     * player (vanilla's equipment handling owns it); a player modifier goes when its gear goes, a second sync sets nothing
     * again, a modifier the build did not add stays, and one whose operation changed between two syncs is replaced, not
     * kept beside the new one under its old operation. A respawn posted on the bus and a logout through the player list
     * each run every part's cleaner.
     */
    @GameTest(template = CoreTests.FLOOR, batch = BUILD)
    public static void aBuildsModifiersComeOffWithTheirGear(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 4.5));
        AttributeInstance maxHealth = p.getAttribute(Attributes.MAX_HEALTH);
        ResourceLocation foreign = ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "test_foreign_health");
        try {
            maxHealth.addTransientModifier(new AttributeModifier(foreign, 1, AttributeModifier.Operation.ADD_VALUE));
            ItemStack chest = BuildTestKit.sockets(BuildTestKit.perks(BuildTestKit.at(Empire.CHESTPLATE.get(), 5), PerkOption.B), "void_sovereign");
            BuildTestKit.wear(p, chest);
            Build.syncPlayer(p);
            ResourceLocation id = Build.playerModifierId("void_sovereign_armor_health");
            AttributeModifier first = maxHealth.getModifier(id);
            h.assertTrue(first != null, "the Void splitter's +2 health is on");
            h.assertTrue(Build.isPlayerModifier(id) && Build.isBuildModifier(id) && Stages.isStageModifier(id),
                    "under the build's player prefix, which the gear score skips: " + id);
            h.assertFalse(Build.isPlayerModifier(Build.modifierId("padding_health")), "an item's id is no player modifier's");
            Build.syncPlayer(p);
            h.assertTrue(maxHealth.getModifier(id) == first, "unchanged, it is not set again");
            BuildTestKit.apply(p); // the chest's item modifiers on the player as an equip puts them there, then the sync
            h.assertTrue(maxHealth.getModifier(Build.modifierId("padding_health")) != null, "the sync leaves the item's Padding on the player");
            h.assertTrue(maxHealth.getModifier(id) == first, "and its own modifier as it was");
            List<AttributeModifier> padding = new ArrayList<>();
            chest.forEachModifier(EquipmentSlot.CHEST, (attr, m) -> {
                if (m.id().equals(Build.modifierId("padding_health"))) padding.add(m);
            });
            CoreTests.eq(h, 1, padding.size(), "Padding's item modifier in the chest's slot");
            GearScoreTests.near(h, PerkValues.PADDING_HEALTH, padding.get(0).amount(), 1e-9, "+2 health");
            List<AttributeModifier> head = new ArrayList<>();
            chest.forEachModifier(EquipmentSlot.HEAD, (attr, m) -> {
                if (Build.isBuildModifier(m.id())) head.add(m);
            });
            CoreTests.eq(h, 0, head.size(), "and in no other slot");
            p.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
            Build.syncPlayer(p);
            h.assertTrue(maxHealth.getModifier(id) == null, "the chest off: the modifier goes");
            h.assertTrue(maxHealth.getModifier(foreign) != null, "a modifier the build did not add stays");
            // The Void health under another operation, as a sync that wanted that operation left it: the next sync replaces it.
            double bare = maxHealth.getValue();
            maxHealth.addTransientModifier(new AttributeModifier(id, 0.5, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
            p.setItemSlot(EquipmentSlot.CHEST, chest);
            Build.syncPlayer(p);
            List<AttributeModifier> under = maxHealth.getModifiers().stream().filter(m -> m.id().equals(id)).toList();
            h.assertTrue(under.size() == 1 && under.get(0).operation() == AttributeModifier.Operation.ADD_VALUE,
                    "one modifier under the id, with the new operation: " + under);
            GearScoreTests.near(h, bare + PowerValues.VOID_HEALTH, maxHealth.getValue(), 1e-9, "the old operation's entry is gone: +2 health alone counts");
            p.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
            Build.syncPlayer(p);
            GearScoreTests.near(h, bare, maxHealth.getValue(), 1e-9, "the chest off again: nothing of either left");
            UUID mine = p.getUUID();
            ForgetWatch.watch(mine);
            NeoForge.EVENT_BUS.post(new PlayerEvent.PlayerRespawnEvent(p, false));
            h.assertTrue(ForgetWatch.seen(), "a respawn's forget runs every part's cleaner (BuildEvents.respawn)");
            ForgetWatch.watch(mine);
            CoreTests.removePlayers(h, p); // PlayerList.remove posts the logout
            h.assertTrue(ForgetWatch.seen(), "a logout's too (BuildEvents.logout)");
        } finally {
            ForgetWatch.watch(null);
            maxHealth.removeModifier(foreign);
            CoreTests.removePlayers(h, p);
        }
        h.succeed();
    }

    /**
     * Whether the build's forget ran for one watched UUID: a single cleaner for the whole run, registered at the first
     * watch, that keeps no player, level or server (Build.onForget's rule).
     */
    private static final class ForgetWatch {
        private static @Nullable UUID watched;
        private static boolean seen;

        static {
            Build.onForget(u -> {
                if (u.equals(watched)) seen = true;
            });
        }

        static void watch(@Nullable UUID player) {
            watched = player;
            seen = false;
        }

        static boolean seen() {
            return seen;
        }
    }

    /** A piece of gear at stage V with three Void Sovereign splitters. */
    private static ItemStack voids(Item item) {
        return BuildTestKit.sockets(BuildTestKit.at(item, 5), "void_sovereign", "void_sovereign", "void_sovereign");
    }

    /** A player-level build modifier's amount on the player, NaN when there is none. */
    private static double amount(ServerPlayer p, Holder<Attribute> attribute, String name) {
        AttributeModifier m = p.getAttribute(attribute).getModifier(Build.playerModifierId(name));
        return m == null ? Double.NaN : m.amount();
    }
}

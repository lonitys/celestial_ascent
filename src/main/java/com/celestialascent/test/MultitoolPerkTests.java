package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.armor.ArmorStages;
import com.celestialascent.armor.SetId;
import com.celestialascent.evolution.build.Build;
import com.celestialascent.evolution.build.Parts;
import com.celestialascent.evolution.perk.MultitoolPerks;
import com.celestialascent.evolution.perk.PerkId;
import com.celestialascent.evolution.perk.PerkKind;
import com.celestialascent.evolution.perk.PerkOption;
import com.celestialascent.evolution.perk.PerkValues;
import com.celestialascent.weapons.MultiBreak;
import com.celestialascent.weapons.WeaponAbilities;
import com.celestialascent.weapons.WeaponKind;
import com.celestialascent.weapons.Weapons;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/**
 * The multitool's perks (spec §3.2; decisions E "Multitool" and "General", B.7): Quick Hands, Fortune's Favor, Long Reach,
 * Smelting, Tunneler, Lumberjack, Vein Finder, Magnet, each on its own in the main hand at the stage that reached it; and
 * the multitool's own break: a refused centre mines nothing around it, one nesting guard for every multi-block break. The
 * walls stand in the x-y plane at z = {@link #WALL_Z}; the player looks at them along +z.
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class MultitoolPerkTests {
    private MultitoolPerkTests() {}

    static final String TOOL = "c2_tool";
    /** The z of every wall a test mines. */
    private static final int WALL_Z = 6;

    /**
     * Quick Hands (EFFICIENCY): the table's +15 % mining speed (of the total) as the multitool's main-hand modifier: stone mines 15 %
     * faster; in the off hand nothing. Every multitool perk acts through its kind's hooks or the table's item modifier.
     */
    @GameTest(template = CoreTests.FLOOR, batch = TOOL)
    public static void quickHandsSpeedsUpMiningInTheMainHand(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 1, 4.5));
        BlockState stone = Blocks.STONE.defaultBlockState();
        try {
            // MultitoolPerks.moreBlocks answers for these three, each in a test of its own below
            Set<PerkId> mining = EnumSet.of(PerkId.TUNNELER, PerkId.LUMBERJACK, PerkId.VEIN_FINDER);
            for (PerkId id : PerkId.of(PerkKind.MULTITOOL)) {
                h.assertTrue(Parts.hasBehaviour(id) || id.itemModifier() != null || mining.contains(id), "the multitool's " + id + " acts");
            }
            ItemStack plain = BuildTestKit.at(tool(SetId.TITAN), 2), fast = BuildTestKit.piece(tool(SetId.TITAN), 2, PerkId.EFFICIENCY);
            BuildTestKit.hold(p, plain);
            BuildTestKit.apply(p);
            float plainSpeed = p.getDestroySpeed(stone);
            double base = p.getAttributeValue(Attributes.BLOCK_BREAK_SPEED);
            BuildTestKit.hold(p, fast);
            BuildTestKit.apply(p);
            GearScoreTests.near(h, base * (1 + PerkValues.EFFICIENCY), p.getAttributeValue(Attributes.BLOCK_BREAK_SPEED), 1e-9,
                    "+15 % of the total break speed, in the main hand");
            GearScoreTests.near(h, plainSpeed * (1 + PerkValues.EFFICIENCY), p.getDestroySpeed(stone), 1e-4, "stone mines 15 % faster");
            List<AttributeModifier> mods = new ArrayList<>();
            fast.forEachModifier(EquipmentSlot.MAINHAND, (attr, m) -> {
                if (m.id().equals(Build.modifierId("efficiency_speed"))) mods.add(m);
            });
            h.assertTrue(mods.size() == 1 && mods.get(0).operation() == AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL,
                    "one main-hand item modifier of the total: " + mods);
            BuildTestKit.hold(p, plain);
            p.setItemSlot(EquipmentSlot.OFFHAND, fast);
            BuildTestKit.apply(p);
            GearScoreTests.near(h, base, p.getAttributeValue(Attributes.BLOCK_BREAK_SPEED), 1e-9, "in the off hand: nothing");
        } finally {
            CoreTests.removePlayers(h, p);
        }
        h.succeed();
    }

    /**
     * Fortune's Favor (decision B.7: GetEnchantmentLevelEvent knows no use of the stack): every gameplay query of the
     * multitool's Fortune (a single one, as block loot asks, and the list of all) reads one level more, on top of an enchanted Fortune too; nothing is baked into
     * the stack; never with Silk Touch; a pending pick adds nothing.
     */
    @GameTest(template = CoreTests.FLOOR, batch = TOOL)
    public static void fortunesFavorAddsAFortuneLevel(GameTestHelper h) {
        var lookup = h.getLevel().registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
        Holder<Enchantment> fortune = lookup.getOrThrow(Enchantments.FORTUNE), silk = lookup.getOrThrow(Enchantments.SILK_TOUCH);
        ItemStack plain = BuildTestKit.at(tool(SetId.TITAN), 2), lucky = BuildTestKit.piece(tool(SetId.TITAN), 2, PerkId.FORTUNES_FAVOR);
        CoreTests.eq(h, 0, plain.getEnchantmentLevel(fortune), "a plain multitool: no Fortune");
        CoreTests.eq(h, PerkValues.FORTUNES_FAVOR, lucky.getEnchantmentLevel(fortune), "Fortune's Favor: Fortune I for block loot");
        CoreTests.eq(h, PerkValues.FORTUNES_FAVOR, lucky.getAllEnchantments(lookup).getLevel(fortune), "and in the list of all its enchantments");
        CoreTests.eq(h, 0, EnchantmentHelper.getTagEnchantmentLevel(fortune, lucky), "nothing baked into the stack");
        ItemStack three = BuildTestKit.piece(tool(SetId.TITAN), 2, PerkId.FORTUNES_FAVOR);
        three.enchant(fortune, 3);
        CoreTests.eq(h, 3 + PerkValues.FORTUNES_FAVOR, three.getEnchantmentLevel(fortune), "on Fortune III: IV");
        ItemStack silky = BuildTestKit.piece(tool(SetId.TITAN), 2, PerkId.FORTUNES_FAVOR);
        silky.enchant(silk, 1);
        CoreTests.eq(h, 0, silky.getEnchantmentLevel(fortune), "never with Silk Touch");
        CoreTests.eq(h, 0, silky.getAllEnchantments(lookup).getLevel(fortune), "nor in its list");
        CoreTests.eq(h, 1, silky.getEnchantmentLevel(silk), "its Silk Touch as it was");
        CoreTests.eq(h, 0, BuildTestKit.perks(BuildTestKit.at(tool(SetId.TITAN), 1), PerkOption.B).getEnchantmentLevel(fortune),
                "a pending pick: none");
        h.succeed();
    }

    /** Long Reach: the table's +1 block of reach in the main hand: a block 5 blocks off comes within reach; off hand nothing. */
    @GameTest(template = CoreTests.FLOOR, batch = TOOL)
    public static void longReachAddsABlockOfReach(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 1, 4.0));
        BlockPos far = h.absolutePos(new BlockPos(4, 2, 9)); // 5 blocks ahead of the eyes
        try {
            ItemStack plain = BuildTestKit.at(tool(SetId.TITAN), 3), reach = BuildTestKit.piece(tool(SetId.TITAN), 3, PerkId.LONG_REACH);
            BuildTestKit.hold(p, plain);
            BuildTestKit.apply(p);
            double base = p.blockInteractionRange();
            h.assertFalse(p.canInteractWithBlock(far, 0), "a block 5 blocks off: out of reach");
            BuildTestKit.hold(p, reach);
            BuildTestKit.apply(p);
            GearScoreTests.near(h, base + PerkValues.LONG_REACH, p.blockInteractionRange(), 1e-9, "+1 block in the main hand");
            h.assertTrue(p.canInteractWithBlock(far, 0), "now in reach");
            BuildTestKit.hold(p, plain);
            p.setItemSlot(EquipmentSlot.OFFHAND, reach);
            BuildTestKit.apply(p);
            GearScoreTests.near(h, base, p.blockInteractionRange(), 1e-9, "in the off hand: nothing");
        } finally {
            CoreTests.removePlayers(h, p);
        }
        h.succeed();
    }

    /**
     * Smelting (decision E): a gold ore drops a gold ingot through the smelting recipe, with the recipe's 1 XP (the ore
     * gives none of its own); with Silk Touch the ore itself and no XP; on a Void multitool it runs before the direct drops,
     * so the ingot goes into the inventory; beside Magnet on one multitool it runs first (PerkId order), so the ingot and
     * its XP reach the holder.
     */
    @GameTest(template = CoreTests.FLOOR, batch = TOOL)
    public static void smeltingSmeltsOreDrops(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 1, 4.5));
        ServerLevel level = h.getLevel();
        Holder<Enchantment> silk = level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.SILK_TOUCH);
        BlockPos a = h.absolutePos(new BlockPos(6, 1, 6)), b = h.absolutePos(new BlockPos(9, 1, 6)), c = h.absolutePos(new BlockPos(12, 1, 6));
        for (BlockPos pos : List.of(a, b, c)) level.setBlockAndUpdate(pos, Blocks.GOLD_ORE.defaultBlockState());
        try {
            BuildTestKit.hold(p, BuildTestKit.piece(tool(SetId.TITAN), 3, PerkId.SMELTING));
            p.gameMode.destroyBlock(a);
            CoreTests.eq(h, List.of("1 gold_ingot"), drops(level, a), "a gold ore drops an ingot, smelted");
            CoreTests.eq(h, 1, xp(level, a), "and the recipe's 1 XP");
            ItemStack silky = BuildTestKit.piece(tool(SetId.TITAN), 3, PerkId.SMELTING);
            silky.enchant(silk, 1);
            BuildTestKit.hold(p, silky);
            p.gameMode.destroyBlock(b);
            CoreTests.eq(h, List.of("1 gold_ore"), drops(level, b), "Silk Touch: the ore itself, unsmelted");
            CoreTests.eq(h, 0, xp(level, b), "and no XP");
            p.getInventory().clearContent();
            BuildTestKit.hold(p, BuildTestKit.piece(tool(SetId.VOID), 3, PerkId.SMELTING));
            p.gameMode.destroyBlock(c);
            CoreTests.eq(h, 1, p.getInventory().countItem(Items.GOLD_INGOT), "a Void multitool's direct drops take the ingot: smelting comes first");
            CoreTests.eq(h, 0, p.getInventory().countItem(Items.RAW_GOLD), "no raw gold");
            CoreTests.eq(h, List.of(), drops(level, c), "nothing on the ground");
            BlockPos d = h.absolutePos(new BlockPos(6, 1, 10));
            level.setBlockAndUpdate(d, Blocks.GOLD_ORE.defaultBlockState());
            p.getInventory().clearContent();
            BuildTestKit.hold(p, BuildTestKit.piece(tool(SetId.TITAN), 5, PerkId.SMELTING, PerkId.MAGNET));
            p.gameMode.destroyBlock(d);
            CoreTests.eq(h, 1, p.getInventory().countItem(Items.GOLD_INGOT), "with Magnet too: Smelting first, the ingot in the inventory");
            CoreTests.eq(h, 1, xp(level, p.blockPosition()), "and the recipe's XP at the holder's feet");
        } finally {
            CoreTests.removePlayers(h, p);
        }
        h.succeed();
    }

    /**
     * Tunneler (decision E): sneaking, a Titan multitool (no 3x3 of its own) mines a 3x3; standing, the block alone; where
     * the 3x3 is on (Imperial), sneaking mines a 5x5 and standing the 3x3 as before. The hardness rule holds: an obsidian in
     * the 5x5 stays.
     */
    @GameTest(template = CoreTests.FLOOR, batch = TOOL)
    public static void tunnelerWidensTheAreaWhileSneaking(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 1, 3.0));
        try {
            ItemStack titan = BuildTestKit.piece(tool(SetId.TITAN), 4, PerkId.TUNNELER);
            ItemStack imperial = BuildTestKit.piece(tool(SetId.IMPERIAL), 4, PerkId.TUNNELER);
            imperial.set(Weapons.AREA_MINING.get(), true);
            CoreTests.eq(h, 9, mined(h, p, titan, true), "a Titan multitool, sneaking: 3x3");
            CoreTests.eq(h, 1, mined(h, p, titan, false), "standing: the block alone");
            CoreTests.eq(h, 25, mined(h, p, imperial, true), "its 3x3 on, sneaking: 5x5");
            CoreTests.eq(h, 9, mined(h, p, imperial, false), "its 3x3 on, standing: the 3x3 as before");
            wall(h, 4, 4, 3, Blocks.STONE);
            h.setBlock(new BlockPos(6, 6, WALL_Z), Blocks.OBSIDIAN); // a corner of the 5x5, far harder than stone
            lookAt(h, p, 4, 4);
            BuildTestKit.hold(p, imperial);
            p.setShiftKeyDown(true);
            breakAt(h, p, 4, 4, WALL_Z);
            p.setShiftKeyDown(false);
            CoreTests.eq(h, 24, 48 - count(h, 4, 4, 3, Blocks.STONE), "the hardness rule: the 5x5 but its obsidian");
            h.assertBlockPresent(Blocks.OBSIDIAN, new BlockPos(6, 6, WALL_Z));
        } finally {
            CoreTests.removePlayers(h, p);
        }
        h.succeed();
    }

    /**
     * Lumberjack (decision E; never a player's build: a log group must touch grown leaves): a broken log of a grown tree
     * (its logs touch at least 3 leaves that grew, LeavesBlock.PERSISTENT false) fells the logs of the same block connected to it, up and
     * sideways from the break, never down (the stump stays), each mined as the player mines it, at most 128 with it; a log
     * wall without leaves, the same tree with placed leaves, and a log of a grown tree broken while sneaking break alone; a
     * birch log beside the oak and the leaves stay. A grown tree that looks built (the coordinator's ruling B.18: planks
     * against its trunk, a stripped log in it) is no tree: the broken log alone; a torch on the ground builds nothing
     * (ruling B.22), one on a wall does, a lantern too. On a Lumberjack multitool with the 3x3 on, a log wall, where no
     * tree is felled, is mined as the 3x3 mines stone; sneaking, one log. One break is judged once, before anything is
     * mined, and mined in one way: a grown tree falls and the 3x3 round its break stays; a build whose only plank the 3x3
     * takes loses the 3x3 alone.
     */
    @GameTest(template = CoreTests.FLOOR, batch = TOOL)
    public static void lumberjackFellsOnlyAGrownTree(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(1.5, 1, 1.5));
        try {
            tree(h, 3, 3, true);
            h.setBlock(new BlockPos(2, 3, 3), Blocks.BIRCH_LOG);
            for (int x = 11; x <= 14; x++) for (int y = 1; y <= 4; y++) h.setBlock(new BlockPos(x, y, 3), Blocks.OAK_LOG);
            tree(h, 8, 3, false);
            tree(h, 3, 9, true);
            ItemStack tool = BuildTestKit.piece(tool(SetId.TITAN), 4, PerkId.LUMBERJACK);
            BuildTestKit.hold(p, tool);
            int worn = tool.getDamageValue();
            breakAt(h, p, 3, 2, 3);
            CoreTests.eq(h, 0, logs(h, 3, 3, 2), "a grown tree: its logs from the break up fall, the branch too");
            CoreTests.eq(h, true, h.getBlockState(new BlockPos(3, 1, 3)).is(Blocks.OAK_LOG), "the stump under the break stays");
            CoreTests.eq(h, 5, tool.getDamageValue() - worn, "each log mined as the player mines it");
            h.assertBlockPresent(Blocks.BIRCH_LOG, new BlockPos(2, 3, 3));
            h.assertBlockPresent(Blocks.OAK_LEAVES, new BlockPos(3, 6, 3));
            breakAt(h, p, 12, 1, 3);
            int wall = 0;
            for (int x = 11; x <= 14; x++) for (int y = 1; y <= 4; y++) if (h.getBlockState(new BlockPos(x, y, 3)).is(Blocks.OAK_LOG)) wall++;
            CoreTests.eq(h, 15, wall, "a log wall without leaves: the broken log alone");
            breakAt(h, p, 8, 2, 3);
            CoreTests.eq(h, 5, logs(h, 8, 3, 1), "placed leaves: no tree, the broken log alone");
            p.setShiftKeyDown(true);
            breakAt(h, p, 3, 2, 9);
            p.setShiftKeyDown(false);
            CoreTests.eq(h, 5, logs(h, 3, 9, 1), "sneaking: the broken log alone");
            for (int x = 9; x <= 13; x++) for (int y = 1; y <= 6; y++) for (int z = 9; z <= 13; z++) h.setBlock(new BlockPos(x, y, z), Blocks.OAK_LOG);
            BlockState grown = Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, false);
            for (BlockPos at : List.of(new BlockPos(8, 1, 9), new BlockPos(8, 2, 9), new BlockPos(8, 1, 10))) h.setBlock(at, grown);
            worn = tool.getDamageValue();
            breakAt(h, p, 9, 1, 9);
            int stand = 0;
            for (int x = 9; x <= 13; x++) for (int y = 1; y <= 6; y++) for (int z = 9; z <= 13; z++) {
                if (h.getBlockState(new BlockPos(x, y, z)).is(Blocks.OAK_LOG)) stand++;
            }
            CoreTests.eq(h, 150 - PerkValues.LUMBERJACK_MAX, stand, "150 logs of a grown tree: at most 128 with the one broken");
            CoreTests.eq(h, PerkValues.LUMBERJACK_MAX, tool.getDamageValue() - worn, "each through destroyBlock");
            tree(h, 6, 14, true);
            for (int y = 1; y <= 3; y++) h.setBlock(new BlockPos(7, y, 14), Blocks.OAK_PLANKS); // a plank wall against the trunk
            breakAt(h, p, 6, 2, 14);
            CoreTests.eq(h, 4, logs(h, 6, 14, 3), "a grown tree against a plank wall: the broken log alone");
            h.assertBlockPresent(Blocks.AIR, new BlockPos(6, 2, 14));
            tree(h, 2, 14, true);
            h.setBlock(new BlockPos(2, 5, 14), Blocks.STRIPPED_OAK_LOG);
            breakAt(h, p, 2, 2, 14);
            CoreTests.eq(h, 3, logs(h, 2, 14, 3), "a stripped log in a grown tree: the broken log alone");
            ItemStack area = BuildTestKit.piece(tool(SetId.IMPERIAL), 4, PerkId.LUMBERJACK);
            area.set(Weapons.AREA_MINING.get(), true);
            BuildTestKit.hold(p, area);
            wall(h, 12, 7, 1, Blocks.OAK_LOG);
            lookAt(h, p, 12, 7);
            breakAt(h, p, 12, 7, WALL_Z);
            CoreTests.eq(h, 0, count(h, 12, 7, 1, Blocks.OAK_LOG), "the 3x3 on: a log wall, where no tree is felled, mined as stone is");
            wall(h, 12, 7, 1, Blocks.OAK_LOG);
            p.setShiftKeyDown(true);
            breakAt(h, p, 12, 7, WALL_Z);
            p.setShiftKeyDown(false);
            CoreTests.eq(h, 8, count(h, 12, 7, 1, Blocks.OAK_LOG), "the 3x3 on, sneaking: one log");
            for (Block b : List.of(Blocks.TORCH, Blocks.SOUL_TORCH, Blocks.REDSTONE_TORCH)) {
                h.assertFalse(MultitoolPerks.builtNear(b.defaultBlockState()), "on the ground, no build: " + b);
            }
            for (Block b : List.of(Blocks.WALL_TORCH, Blocks.SOUL_WALL_TORCH, Blocks.REDSTONE_WALL_TORCH, Blocks.LANTERN, Blocks.SOUL_LANTERN)) {
                h.assertTrue(MultitoolPerks.builtNear(b.defaultBlockState()), "a build's light: " + b);
            }
            clear(h, 9, 14, 9, 14);
            for (int x = 11; x <= 13; x++) h.setBlock(new BlockPos(x, 1, 12), Blocks.DIRT);
            for (int y = 2; y <= 5; y++) h.setBlock(new BlockPos(12, y, 12), Blocks.OAK_LOG);
            for (BlockPos at : List.of(new BlockPos(12, 6, 12), new BlockPos(11, 5, 12), new BlockPos(13, 5, 12))) h.setBlock(at, grown);
            h.setBlock(new BlockPos(13, 2, 12), Blocks.STONE);
            h.setBlock(new BlockPos(11, 2, 12), Blocks.TORCH);
            worn = area.getDamageValue();
            lookAt(h, p, 12, 2, 12);
            breakAt(h, p, 12, 2, 12);
            for (int y = 2; y <= 5; y++) h.assertBlockPresent(Blocks.AIR, new BlockPos(12, y, 12)); // the torch beside it builds nothing
            for (int x = 11; x <= 13; x++) h.assertBlockPresent(Blocks.DIRT, new BlockPos(x, 1, 12)); // the 3x3 mined nothing round it
            h.assertBlockPresent(Blocks.STONE, new BlockPos(13, 2, 12));
            CoreTests.eq(h, 4, area.getDamageValue() - worn, "the 3x3 on, a grown tree: the wear is its 4 logs' alone");
            clear(h, 9, 14, 9, 14);
            for (int x = 11; x <= 12; x++) for (int y = 1; y <= 6; y++) for (int z = 12; z <= 13; z++) h.setBlock(new BlockPos(x, y, z), Blocks.OAK_LOG);
            for (BlockPos at : List.of(new BlockPos(11, 7, 12), new BlockPos(12, 7, 12), new BlockPos(11, 7, 13), new BlockPos(12, 7, 13))) h.setBlock(at, grown);
            h.setBlock(new BlockPos(10, 2, 12), Blocks.OAK_PLANKS); // its only plank, inside the 3x3
            lookAt(h, p, 11, 2, 12);
            breakAt(h, p, 11, 2, 12);
            h.assertBlockPresent(Blocks.AIR, new BlockPos(10, 2, 12));
            int left = 0;
            for (int x = 11; x <= 12; x++) for (int y = 1; y <= 6; y++) for (int z = 12; z <= 13; z++) {
                if (h.getBlockState(new BlockPos(x, y, z)).is(Blocks.OAK_LOG)) left++;
            }
            CoreTests.eq(h, 18, left, "a leafy build, its plank in the 3x3: the 3x3 mines its 6 logs and the plank, the rest stands");
        } finally {
            p.setShiftKeyDown(false);
            CoreTests.removePlayers(h, p);
        }
        h.succeed();
    }

    /**
     * Vein Finder (decision E): a broken ore mines the ores of the same block connected to it, at most 16 with it, each as
     * the player mines it; the vein wins over the 3x3 that is on (the stone around it stays, and the vein's own breaks
     * start no 3x3: the shared guard); a stone mines its 3x3 as before. The ore sense looks after the mining: of a whole
     * vein mined and another ore beside it only the other ore glows, and no glowing copy hangs in the hole; nor does one an
     * earlier break lit, once its ore is mined (the block itself, one of a vein's, or with another tool). An ore that glows
     * is not lit twice, but no glow outlives its server: the next world's ores at the same positions light up.
     */
    @GameTest(template = CoreTests.FLOOR, batch = TOOL)
    public static void veinFinderMinesTheVeinNotTheArea(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(2.5, 1, 3.0));
        try {
            wall(h, 4, 4, 3, Blocks.STONE);
            for (int x = 2; x <= 6; x++) for (int y = 2; y <= 5; y++) h.setBlock(new BlockPos(x, y, WALL_Z), Blocks.GOLD_ORE);
            wall(h, 11, 4, 2, Blocks.STONE);
            ItemStack tool = BuildTestKit.piece(tool(SetId.IMPERIAL), 5, PerkId.VEIN_FINDER);
            tool.set(Weapons.AREA_MINING.get(), true);
            BuildTestKit.hold(p, tool);
            lookAt(h, p, 2, 4);
            int worn = tool.getDamageValue();
            p.gameMode.destroyBlock(h.absolutePos(new BlockPos(2, 4, WALL_Z))); // the vein's left edge, stone beside it
            CoreTests.eq(h, 20 - PerkValues.VEIN_FINDER_MAX, count(h, 4, 4, 3, Blocks.GOLD_ORE), "the vein: 16 blocks with the one broken, 4 of the 20 left");
            CoreTests.eq(h, 29, count(h, 4, 4, 3, Blocks.STONE), "the vein wins over the 3x3: the stone around it stays");
            CoreTests.eq(h, PerkValues.VEIN_FINDER_MAX, tool.getDamageValue() - worn, "each ore mined as the player mines it");
            p.gameMode.destroyBlock(h.absolutePos(new BlockPos(11, 4, WALL_Z)));
            CoreTests.eq(h, 25 - 9, count(h, 11, 4, 2, Blocks.STONE), "a stone: the 3x3 mines it as before");
            wall(h, 11, 4, 2, Blocks.STONE);
            BuildTestKit.hold(p, BuildTestKit.piece(tool(SetId.STELLAR), 5, PerkId.VEIN_FINDER)); // the first with the ore sense
            for (int x = 10; x <= 12; x++) h.setBlock(new BlockPos(x, 4, WALL_Z), Blocks.DIAMOND_ORE);
            h.setBlock(new BlockPos(12, 5, WALL_Z), Blocks.IRON_ORE);
            lookAt(h, p, 11, 4);
            p.gameMode.destroyBlock(h.absolutePos(new BlockPos(11, 4, WALL_Z)));
            CoreTests.eq(h, 0, count(h, 11, 4, 2, Blocks.DIAMOND_ORE), "the whole vein is mined");
            CoreTests.eq(h, List.of("iron_ore"), glowing(h, 11, 4, 2), "after it only the ore left beside it glows: no copy of the vein's in the hole");
            wall(h, 11, 4, 2, Blocks.STONE);
            for (int x = 10; x <= 12; x++) h.setBlock(new BlockPos(x, 3, WALL_Z), Blocks.DIAMOND_ORE);
            for (int x : new int[]{9, 11, 13}) h.setBlock(new BlockPos(x, 6, WALL_Z), Blocks.COAL_ORE);
            h.setBlock(new BlockPos(12, 5, WALL_Z), Blocks.IRON_ORE);
            p.gameMode.destroyBlock(h.absolutePos(new BlockPos(12, 5, WALL_Z)));
            CoreTests.eq(h, List.of("coal_ore", "coal_ore", "coal_ore", "diamond_ore", "diamond_ore", "diamond_ore"), glowing(h, 11, 4, 2).stream().sorted().toList(),
                    "an ore mined beside a vein lights it; the ore's own glow, lit by the break before, goes with it");
            p.gameMode.destroyBlock(h.absolutePos(new BlockPos(11, 3, WALL_Z)));
            CoreTests.eq(h, List.of("coal_ore", "coal_ore", "coal_ore"), glowing(h, 11, 4, 2), "the lit vein mined: its copies go with it, the others glow on");
            BuildTestKit.hold(p, new ItemStack(Items.NETHERITE_PICKAXE));
            p.gameMode.destroyBlock(h.absolutePos(new BlockPos(11, 6, WALL_Z)));
            CoreTests.eq(h, List.of("coal_ore", "coal_ore"), glowing(h, 11, 4, 2), "one mined with another tool: its copy too");
            BuildTestKit.hold(p, new ItemStack(tool(SetId.STELLAR)));
            for (boolean stopped : new boolean[]{false, true}) {
                if (stopped) WeaponAbilities.onServerStopped(new ServerStoppedEvent(h.getLevel().getServer()));
                h.setBlock(new BlockPos(12, 5, WALL_Z), Blocks.IRON_ORE);
                p.gameMode.destroyBlock(h.absolutePos(new BlockPos(12, 5, WALL_Z)));
                CoreTests.eq(h, stopped ? 4 : 2, glowing(h, 11, 4, 2).size(), "the two ores left: " + (stopped ? "after the server's stop they are lit anew" : "lit already, not twice"));
            }
        } finally {
            CoreTests.removePlayers(h, p);
        }
        h.succeed();
    }

    /**
     * Magnet (decision E): a mined block's drops go into the inventory and its XP comes as orbs at the holder's feet
     * (none at the block); every tick loose items and orbs within 6 blocks fly to the holder at MAGNET_PULL, but an item
     * the holder threw, another player's owned item, one not yet free to pick up, one without gravity (a boss's drops held
     * on their safe spot) and one 8 blocks off stay; with the multitool not held, nothing flies.
     */
    @GameTest(template = CoreTests.FLOOR, batch = TOOL)
    public static void magnetBringsDropsAndPullsLooseItems(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 1, 4.5));
        ServerLevel level = h.getLevel();
        BlockPos stone = h.absolutePos(new BlockPos(6, 1, 6)), sculk = h.absolutePos(new BlockPos(8, 1, 8));
        level.setBlockAndUpdate(stone, Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(sculk, Blocks.SCULK.defaultBlockState()); // 1 XP, no drop without Silk Touch
        List<Entity> made = new ArrayList<>();
        try {
            p.getInventory().clearContent();
            BuildTestKit.hold(p, BuildTestKit.piece(tool(SetId.TITAN), 5, PerkId.MAGNET));
            p.gameMode.destroyBlock(stone);
            CoreTests.eq(h, 1, p.getInventory().countItem(Items.COBBLESTONE), "the stone's drop in the inventory");
            CoreTests.eq(h, List.of(), drops(level, stone), "nothing on the ground");
            p.gameMode.destroyBlock(sculk);
            CoreTests.eq(h, 0, xp(level, sculk), "the sculk's XP not at the block");
            CoreTests.eq(h, 1, xp(level, p.blockPosition()), "but at the holder's feet");
            Vec3 at = p.position();
            ItemEntity close = loose(level, at.add(0, 0, 4)), far = loose(level, at.add(0, 0, 8)), thrown = loose(level, at.add(3, 0, 0));
            ItemEntity owned = loose(level, at.add(-3, 0, 1)), delayed = loose(level, at.add(2, 0, -2)), held = loose(level, at.add(-2, 1, -2));
            delayed.setPickUpDelay(40);
            held.setNoGravity(true);
            thrown.setThrower(p);
            owned.setTarget(java.util.UUID.randomUUID()); // another player's own item (a boss's loot share)
            ExperienceOrb orb = new ExperienceOrb(level, at.x - 3, at.y, at.z, 3);
            orb.setDeltaMovement(Vec3.ZERO);
            level.addFreshEntity(orb);
            made.addAll(List.of(close, far, thrown, owned, delayed, held, orb));
            BuildTestKit.tick(p);
            GearScoreTests.near(h, -MultitoolPerks.MAGNET_PULL, close.getDeltaMovement().z, 1e-9, "a loose item 4 blocks off flies to the holder");
            GearScoreTests.near(h, MultitoolPerks.MAGNET_PULL, orb.getDeltaMovement().x, 1e-9, "an orb too");
            GearScoreTests.near(h, 0, far.getDeltaMovement().length(), 1e-9, "8 blocks off: left alone");
            GearScoreTests.near(h, 0, thrown.getDeltaMovement().length(), 1e-9, "an item the holder threw: left alone");
            GearScoreTests.near(h, 0, owned.getDeltaMovement().length(), 1e-9, "another player's owned item: left alone");
            GearScoreTests.near(h, 0, delayed.getDeltaMovement().length(), 1e-9, "an item not yet free to pick up: left alone");
            GearScoreTests.near(h, 0, held.getDeltaMovement().length(), 1e-9, "an item without gravity (a boss's held drops): left alone");
            close.setDeltaMovement(Vec3.ZERO);
            p.getInventory().selected = 2; // an empty hotbar slot
            BuildTestKit.tick(p);
            GearScoreTests.near(h, 0, close.getDeltaMovement().length(), 1e-9, "the multitool not held: nothing flies");
        } finally {
            made.forEach(Entity::discard);
            CoreTests.removePlayers(h, p);
        }
        h.succeed();
    }

    /**
     * Decision E "General": WeaponAbilities.broke runs at LOW (after every refusal at NORMAL) and does nothing for a
     * cancelled break, so a refused centre mines and resonates nothing around it; a block broken inside a multi-block break
     * (MultiBreak.breakAll) starts no 3x3 of its own (the shared guard, off again after it); an allowed break mines the 3x3
     * and resonates its ore as before. Inside a multi-block break each block keeps its own refusals: one whose BreakEvent
     * a listener cancels and one the player could not mine at all (a BreakSpeed refusal, as protection mods refuse: no
     * destroy progress) stay while the rest go, and an unbreakable block is never broken. (Spawn protection and the world
     * border, MultiBreak's mayInteract, cannot be driven on a GameTest server: checked in the code.)
     */
    @GameTest(template = CoreTests.FLOOR, batch = TOOL)
    public static void aRefusedBreakMinesNothingAroundIt(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 1, 3.0));
        SubscribeEvent listener;
        try {
            listener = WeaponAbilities.class.getMethod("broke", BlockEvent.BreakEvent.class).getAnnotation(SubscribeEvent.class);
        } catch (NoSuchMethodException e) {
            throw new IllegalStateException(e);
        }
        try {
            h.assertTrue(listener != null && listener.priority() == EventPriority.LOW, "broke runs at LOW, after every refusal at NORMAL");
            wall(h, 4, 4, 1, Blocks.STONE);
            h.setBlock(new BlockPos(4, 4, WALL_Z), Blocks.IRON_ORE);
            wall(h, 11, 4, 1, Blocks.STONE);
            ItemStack tool = BuildTestKit.at(tool(SetId.IMPERIAL), 2);
            tool.set(Weapons.AREA_MINING.get(), true);
            BuildTestKit.hold(p, tool);
            lookAt(h, p, 4, 4);
            BlockPos centre = h.absolutePos(new BlockPos(4, 4, WALL_Z));
            BlockEvent.BreakEvent refused = new BlockEvent.BreakEvent(h.getLevel(), centre, h.getLevel().getBlockState(centre), p);
            refused.setCanceled(true);
            WeaponAbilities.broke(refused);
            CoreTests.eq(h, 8, count(h, 4, 4, 1, Blocks.STONE), "a refused centre mines nothing around it");
            CoreTests.eq(h, 0, ArmorStages.resonance(p.getMainHandItem()), "and resonates nothing");
            h.assertFalse(MultiBreak.nested(p), "no multi-block break running");
            MultiBreak.breakAll(p, List.of(h.absolutePos(new BlockPos(11, 4, WALL_Z))));
            h.assertFalse(MultiBreak.nested(p), "the guard is off again after it");
            CoreTests.eq(h, 8, count(h, 11, 4, 1, Blocks.STONE), "a block broken inside a multi-block break starts no area of its own");
            p.gameMode.destroyBlock(centre);
            CoreTests.eq(h, 0, count(h, 4, 4, 1, Blocks.STONE), "an allowed break: the 3x3 as before");
            CoreTests.eq(h, ArmorStages.ORE_RESONANCE, ArmorStages.resonance(p.getMainHandItem()), "and the ore's resonance");
            wall(h, 11, 4, 1, Blocks.STONE);
            BlockPos cancelled = h.absolutePos(new BlockPos(10, 5, WALL_Z)), slowed = h.absolutePos(new BlockPos(12, 3, WALL_Z));
            Consumer<BlockEvent.BreakEvent> refuse = e -> {
                if (e.getPos().equals(cancelled)) e.setCanceled(true);
            };
            Consumer<PlayerEvent.BreakSpeed> noSpeed = e -> {
                if (e.getPosition().filter(slowed::equals).isPresent()) e.setCanceled(true);
            };
            NeoForge.EVENT_BUS.addListener(EventPriority.NORMAL, false, BlockEvent.BreakEvent.class, refuse);
            NeoForge.EVENT_BUS.addListener(EventPriority.NORMAL, false, PlayerEvent.BreakSpeed.class, noSpeed);
            try {
                lookAt(h, p, 11, 4);
                breakAt(h, p, 11, 4, WALL_Z);
            } finally {
                NeoForge.EVENT_BUS.unregister(refuse);
                NeoForge.EVENT_BUS.unregister(noSpeed);
            }
            CoreTests.eq(h, 2, count(h, 11, 4, 1, Blocks.STONE), "inside the 3x3: a refused block and one with no destroy progress stay, the rest goes");
            h.assertBlockPresent(Blocks.STONE, new BlockPos(10, 5, WALL_Z));
            h.assertBlockPresent(Blocks.STONE, new BlockPos(12, 3, WALL_Z));
            h.setBlock(new BlockPos(11, 4, WALL_Z), Blocks.BEDROCK);
            CoreTests.eq(h, 0, MultiBreak.breakAll(p, List.of(h.absolutePos(new BlockPos(11, 4, WALL_Z)))), "an unbreakable block is never broken");
            h.assertBlockPresent(Blocks.BEDROCK, new BlockPos(11, 4, WALL_Z));
        } finally {
            CoreTests.removePlayers(h, p);
        }
        h.succeed();
    }

    /** A multitool of the set. */
    private static Item tool(SetId set) {
        return Weapons.get(set, WeaponKind.MULTITOOL).get();
    }

    /** A square wall of {@code block} in the x-y plane at {@link #WALL_Z}, {@code 2 r + 1} wide, centred on (cx, cy). */
    private static void wall(GameTestHelper h, int cx, int cy, int r, Block block) {
        for (int x = cx - r; x <= cx + r; x++) for (int y = cy - r; y <= cy + r; y++) h.setBlock(new BlockPos(x, y, WALL_Z), block);
    }

    /** How many blocks of the wall's square are {@code block}. */
    private static int count(GameTestHelper h, int cx, int cy, int r, Block block) {
        int n = 0;
        for (int x = cx - r; x <= cx + r; x++) for (int y = cy - r; y <= cy + r; y++) if (h.getBlockState(new BlockPos(x, y, WALL_Z)).is(block)) n++;
        return n;
    }

    /** The blocks that stand where a glowing copy of an ore hangs in the wall's square: air for one left in a hole. */
    private static List<String> glowing(GameTestHelper h, int cx, int cy, int r) {
        AABB square = AABB.encapsulatingFullBlocks(h.absolutePos(new BlockPos(cx - r, cy - r, WALL_Z)), h.absolutePos(new BlockPos(cx + r, cy + r, WALL_Z)))
                .move(-0.5, -0.5, -0.5); // a copy has no size and hangs at its block's lowest corner
        List<String> out = new ArrayList<>();
        for (Display.BlockDisplay d : h.getLevel().getEntitiesOfClass(Display.BlockDisplay.class, square)) {
            out.add(BuiltInRegistries.BLOCK.getKey(h.getLevel().getBlockState(d.blockPosition()).getBlock()).getPath());
        }
        return out;
    }

    /** The player's eyes 3 blocks in front of the wall's block (cx, cy), looking at it along +z (its pick finds that face). */
    private static void lookAt(GameTestHelper h, ServerPlayer p, int cx, int cy) {
        lookAt(h, p, cx, cy, WALL_Z);
    }

    /** The player's eyes 3 blocks in front of the block (cx, cy, cz), looking at it along +z. */
    private static void lookAt(GameTestHelper h, ServerPlayer p, int cx, int cy, int cz) {
        Vec3 at = h.absoluteVec(new Vec3(cx + 0.5, cy + 0.5 - p.getEyeHeight(), cz - 3.0));
        p.moveTo(at.x, at.y, at.z, 0, 0);
    }

    /** Air over the floor in these columns. */
    private static void clear(GameTestHelper h, int x0, int x1, int z0, int z1) {
        for (int x = x0; x <= x1; x++) for (int y = 1; y <= 8; y++) for (int z = z0; z <= z1; z++) h.setBlock(new BlockPos(x, y, z), Blocks.AIR);
    }

    /** Builds the 7x7 stone wall again, mines its middle with {@code tool} (sneaking or not) and counts the blocks gone. */
    private static int mined(GameTestHelper h, ServerPlayer p, ItemStack tool, boolean sneaking) {
        wall(h, 4, 4, 3, Blocks.STONE);
        lookAt(h, p, 4, 4);
        BuildTestKit.hold(p, tool);
        p.setShiftKeyDown(sneaking);
        p.gameMode.destroyBlock(h.absolutePos(new BlockPos(4, 4, WALL_Z)));
        p.setShiftKeyDown(false);
        return 49 - count(h, 4, 4, 3, Blocks.STONE);
    }

    /** Mines the test's block at (x, y, z) as the player mines it. */
    private static void breakAt(GameTestHelper h, ServerPlayer p, int x, int y, int z) {
        p.gameMode.destroyBlock(h.absolutePos(new BlockPos(x, y, z)));
    }

    /**
     * A small oak: logs (x, 1..5, z), a branch (x + 1, 5, z + 1) corner to corner with the top, four oak leaves round the
     * top, {@code grown} (PERSISTENT false, as a tree grows them) or placed (PERSISTENT true, as a player places them).
     */
    private static void tree(GameTestHelper h, int x, int z, boolean grown) {
        for (int y = 1; y <= 5; y++) h.setBlock(new BlockPos(x, y, z), Blocks.OAK_LOG);
        h.setBlock(new BlockPos(x + 1, 5, z + 1), Blocks.OAK_LOG);
        BlockState leaf = Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, !grown);
        for (BlockPos at : List.of(new BlockPos(x, 6, z), new BlockPos(x - 1, 5, z), new BlockPos(x + 1, 6, z + 1), new BlockPos(x, 5, z - 1))) {
            h.setBlock(at, leaf);
        }
    }

    /** The small oak's logs still standing: its column from y {@code from} up, and its branch. */
    private static int logs(GameTestHelper h, int x, int z, int from) {
        int n = 0;
        for (int y = from; y <= 5; y++) if (h.getBlockState(new BlockPos(x, y, z)).is(Blocks.OAK_LOG)) n++;
        if (h.getBlockState(new BlockPos(x + 1, 5, z + 1)).is(Blocks.OAK_LOG)) n++;
        return n;
    }

    /** The item entities lying at a block: "count path" each. */
    private static List<String> drops(ServerLevel level, BlockPos pos) {
        List<String> out = new ArrayList<>();
        for (ItemEntity e : level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(0.75))) {
            out.add(e.getItem().getCount() + " " + BuiltInRegistries.ITEM.getKey(e.getItem().getItem()).getPath());
        }
        return out;
    }

    /** The XP the orbs at a block hold. */
    private static int xp(ServerLevel level, BlockPos pos) {
        int sum = 0;
        for (ExperienceOrb o : level.getEntitiesOfClass(ExperienceOrb.class, new AABB(pos).inflate(0.75))) sum += o.getValue();
        return sum;
    }

    /** A loose stone item at rest, free to pick up. */
    private static ItemEntity loose(ServerLevel level, Vec3 at) {
        ItemEntity e = new ItemEntity(level, at.x, at.y, at.z, new ItemStack(Items.STONE), 0, 0, 0);
        e.setNoPickUpDelay();
        level.addFreshEntity(e);
        return e;
    }
}

package com.celestialascent.evolution.perk;

import com.celestialascent.weapons.MultiBreak;
import com.celestialascent.weapons.WeaponAbilities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.item.crafting.SmeltingRecipe;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.event.enchanting.GetEnchantmentLevelEvent;
import net.neoforged.neoforge.event.level.BlockDropsEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * The multitool's perks (spec §3.2, decisions E "Multitool", B.7). Quick Hands and Long Reach are the table's item
 * modifiers alone. Fortune's Favor reads one Fortune level more on the multitool (GetEnchantmentLevelEvent: no tool-use
 * context, and only block loot reads Fortune), never with Silk Touch. Smelting smelts an ore's drops before the direct
 * drops (the drops hook is HIGH). Tunneler, Lumberjack (a grown tree only) and Vein Finder break more blocks through
 * weapons.MultiBreak (its one nesting guard, each block through destroyBlock); vein and tree win over every area for ores
 * and logs, and the 3x3 of WeaponAbilities steps aside wherever one of them takes a break ({@link #takesOver}). Magnet
 * brings the drops and their XP to the holder and pulls loose items and orbs while the multitool is held. On one
 * multitool Smelting comes before Magnet: the dispatch runs a stack's perks in PerkId order, so the ingot and the recipe's
 * XP reach the holder.
 */
public final class MultitoolPerks {
    private MultitoolPerks() {}

    /** Blocks a tick a loose item or orb flies at toward Magnet's holder. */
    public static final double MAGNET_PULL = 0.4;
    /** The grown leaves (LeavesBlock.PERSISTENT false) a log group must touch to be a tree Lumberjack fells. */
    public static final int TREE_LEAVES = 3;

    /** The multitool's perks that have behaviour (Quick Hands and Long Reach are the table's modifiers alone). */
    public static Map<PerkId, Perk> perks() {
        EnumMap<PerkId, Perk> m = new EnumMap<>(PerkId.class);
        m.put(PerkId.FORTUNES_FAVOR, FORTUNES_FAVOR);
        m.put(PerkId.SMELTING, SMELTING);
        m.put(PerkId.TUNNELER, TUNNELER);
        m.put(PerkId.LUMBERJACK, LUMBERJACK);
        m.put(PerkId.VEIN_FINDER, VEIN_FINDER);
        m.put(PerkId.MAGNET, MAGNET);
        return m;
    }

    /**
     * Whether a perk of {@code tool} mines this break instead of the multitool's 3x3: Vein Finder on an ore, Lumberjack on a
     * log, Tunneler while sneaking. A query; WeaponAbilities.broke reads it.
     */
    public static boolean takesOver(Player p, ItemStack tool, BlockState state) {
        return veinOrTree(tool, state) || p.isShiftKeyDown() && Perks.reachedPerks(tool).contains(PerkId.TUNNELER);
    }

    /** Whether the tool's vein or tree takes this block: Vein Finder on an ore, Lumberjack on a log. */
    private static boolean veinOrTree(ItemStack tool, BlockState state) {
        List<PerkId> perks = Perks.reachedPerks(tool);
        return perks.contains(PerkId.VEIN_FINDER) && state.is(Tags.Blocks.ORES) || perks.contains(PerkId.LUMBERJACK) && state.is(BlockTags.LOGS);
    }

    /** +1 Fortune on every gameplay query of the multitool (a single one, as block loot asks, or all), never with Silk Touch. */
    private static final Perk FORTUNES_FAVOR = new Perk() {
        @Override
        public void enchantments(ItemStack stack, GetEnchantmentLevelEvent e) {
            if (!e.isTargetting(Enchantments.FORTUNE)) return;
            Optional<Holder.Reference<Enchantment>> silk = e.getHolder(Enchantments.SILK_TOUCH);
            if (silk.isPresent() && (EnchantmentHelper.getTagEnchantmentLevel(silk.get(), stack) > 0 || e.getEnchantments().getLevel(silk.get()) > 0)) return;
            Holder<Enchantment> fortune = e.getTargetEnchant() != null ? e.getTargetEnchant() : e.getHolder(Enchantments.FORTUNE).orElse(null);
            if (fortune == null) return;
            ItemEnchantments.Mutable all = e.getEnchantments();
            all.set(fortune, all.getLevel(fortune) + PerkValues.FORTUNES_FAVOR);
        }
    };

    /**
     * An ore's drops that are raw materials or ores (#c:raw_materials, #c:ores) come out of the smelting recipe, with its XP as
     * a furnace pays it (the whole part, the fraction as a chance); never with Silk Touch (its ore block would smelt).
     */
    private static final Perk SMELTING = new Perk() {
        @Override
        public void drops(ServerPlayer p, BlockDropsEvent e, int n) {
            ServerLevel level = e.getLevel();
            if (!e.getState().is(Tags.Blocks.ORES) || silkTouch(level, e.getTool())) return;
            float xp = 0;
            for (ItemEntity drop : e.getDrops()) {
                ItemStack s = drop.getItem();
                if (!s.is(Tags.Items.RAW_MATERIALS) && !s.is(Tags.Items.ORES)) continue;
                SingleRecipeInput input = new SingleRecipeInput(s);
                Optional<RecipeHolder<SmeltingRecipe>> recipe = level.getRecipeManager().getRecipeFor(RecipeType.SMELTING, input, level);
                if (recipe.isEmpty()) continue;
                ItemStack out = recipe.get().value().assemble(input, level.registryAccess());
                if (out.isEmpty()) continue;
                xp += recipe.get().value().getExperience() * s.getCount();
                drop.setItem(out.copyWithCount(out.getCount() * s.getCount()));
            }
            int whole = Mth.floor(xp);
            float part = Mth.frac(xp);
            if (part > 0 && level.random.nextFloat() < part) whole++;
            if (whole > 0) e.setDroppedExperience(e.getDroppedExperience() + whole);
        }
    };

    /** Sneaking: one ring wider than the tool's own area (3x3 where its 3x3 is off or absent, 5x5 where it is on). */
    private static final Perk TUNNELER = new Perk() {
        @Override
        public void breakBlock(ServerPlayer p, BlockEvent.BreakEvent e, int n) {
            if (!p.isShiftKeyDown() || MultiBreak.nested(p) || !(e.getLevel() instanceof ServerLevel level)) return;
            ItemStack tool = p.getMainHandItem();
            BlockState state = e.getState();
            if (veinOrTree(tool, state) || !tool.isCorrectToolForDrops(state)) return;
            MultiBreak.breakAll(p, MultiBreak.area(p, level, e.getPos(), state, WeaponAbilities.areaOn(tool) ? 2 : 1));
        }
    };

    /**
     * A grown tree only (never a player's build: a log group must touch grown leaves): not while sneaking (one log on
     * purpose), the connected logs up and sideways from the break, felled only if they touch TREE_LEAVES grown leaves.
     */
    private static final Perk LUMBERJACK = new Perk() {
        @Override
        public void breakBlock(ServerPlayer p, BlockEvent.BreakEvent e, int n) {
            if (!e.getState().is(BlockTags.LOGS) || p.isShiftKeyDown()) return;
            ServerLevel level = spreads(p, e);
            if (level == null) return;
            List<BlockPos> logs = MultiBreak.connected(level, e.getPos(), e.getState().getBlock(), PerkValues.LUMBERJACK_MAX, true);
            if (grownTree(level, e.getPos(), logs)) MultiBreak.breakAll(p, logs);
        }
    };

    /** The ore's vein, every way from the break. */
    private static final Perk VEIN_FINDER = new Perk() {
        @Override
        public void breakBlock(ServerPlayer p, BlockEvent.BreakEvent e, int n) {
            if (!e.getState().is(Tags.Blocks.ORES)) return;
            ServerLevel level = spreads(p, e);
            if (level != null) MultiBreak.breakAll(p, MultiBreak.connected(level, e.getPos(), e.getState().getBlock(), PerkValues.VEIN_FINDER_MAX, false));
        }
    };

    private static final Perk MAGNET = new Perk() {
        /** The drops into the inventory; the block's XP as orbs at the holder's feet (a pickup, so Mending takes it). */
        @Override
        public void drops(ServerPlayer p, BlockDropsEvent e, int n) {
            WeaponAbilities.intoInventory(p, e);
            int xp = e.getDroppedExperience();
            ServerLevel level = e.getLevel();
            if (xp <= 0 || !level.getGameRules().getBoolean(GameRules.RULE_DOBLOCKDROPS)) return;
            e.setDroppedExperience(0);
            ExperienceOrb.award(level, p.position(), xp);
        }

        /** Every tick: loose items and orbs within MAGNET_RADIUS fly to the holder's feet at MAGNET_PULL. */
        @Override
        public void tick(ServerPlayer p, int n) {
            Vec3 to = p.position();
            AABB box = p.getBoundingBox().inflate(PerkValues.MAGNET_RADIUS);
            for (Entity loose : p.level().getEntities((Entity) null, box, e -> pulled(p, e))) {
                Vec3 d = to.subtract(loose.position());
                double dist = d.length();
                if (dist < 0.5 || dist > PerkValues.MAGNET_RADIUS) continue;
                loose.setDeltaMovement(d.scale(MAGNET_PULL / dist));
                loose.hasImpulse = true;
            }
        }
    };

    /**
     * What Magnet pulls: an orb, or an item free to pick up that the holder did not throw itself and that is no other
     * player's own (a boss's loot share, its trophy: CelestialBoss.dropOwned sets the item's target, whom alone it lets
     * pick it up).
     */
    private static boolean pulled(ServerPlayer p, Entity e) {
        if (!e.isAlive()) return false;
        if (e instanceof ItemEntity item) {
            UUID ownedBy = item.getTarget(); // the one player who may pick it up, or null: anyone
            return !item.hasPickUpDelay() && item.getOwner() != p && (ownedBy == null || ownedBy.equals(p.getUUID()));
        }
        return e instanceof ExperienceOrb;
    }

    /**
     * The level a tree or a vein may spread through from this break: the player's own break (not one of a multi-block
     * break's), on the server, with the tool that mines the block for drops; else null.
     */
    private static @Nullable ServerLevel spreads(ServerPlayer p, BlockEvent.BreakEvent e) {
        if (MultiBreak.nested(p) || !(e.getLevel() instanceof ServerLevel level) || !p.getMainHandItem().isCorrectToolForDrops(e.getState())) return null;
        return level;
    }

    /**
     * Whether a log group (the broken log and {@code logs}) is a grown tree: at least TREE_LEAVES leaves that grew
     * (LeavesBlock.PERSISTENT false; a player's placed leaves are persistent) within 1 block of its logs, in loaded chunks.
     */
    private static boolean grownTree(ServerLevel level, BlockPos start, List<BlockPos> logs) {
        Set<BlockPos> leaves = new HashSet<>();
        List<BlockPos> group = new ArrayList<>(logs);
        group.add(start);
        for (BlockPos log : group) {
            for (int dx = -1; dx <= 1; dx++) {
                for (int dy = -1; dy <= 1; dy++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        BlockPos at = log.offset(dx, dy, dz);
                        if (!level.isLoaded(at)) continue;
                        BlockState s = level.getBlockState(at);
                        if (s.getBlock() instanceof LeavesBlock && !s.getValue(LeavesBlock.PERSISTENT) && leaves.add(at) && leaves.size() >= TREE_LEAVES) {
                            return true;
                        }
                    }
                }
            }
        }
        return false;
    }

    /** Whether the tool has Silk Touch (a gameplay query). */
    private static boolean silkTouch(ServerLevel level, ItemStack tool) {
        Optional<Holder.Reference<Enchantment>> silk = level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).get(Enchantments.SILK_TOUCH);
        return silk.isPresent() && tool.getEnchantmentLevel(silk.get()) > 0;
    }
}

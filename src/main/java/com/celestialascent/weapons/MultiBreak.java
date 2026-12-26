package com.celestialascent.weapons;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Breaking more than the block a player mines: the multitool's 3x3 (WeaponAbilities.broke), its perks' wider area, veins
 * and trees (evolution.perk.MultitoolPerks). One nesting guard for all of them: a block broken inside one ({@link #nested})
 * starts none of its own, so an area never chains into the next and a vein never mines a 3x3 around each of its ores. Every
 * block goes through the player's own destroyBlock: its BreakEvent (the arena's and a boss's refusals hold block by block,
 * a refused one is skipped), the tool's wear, its drops through BlockDropsEvent, an ore's resonance; and before it what
 * vanilla asks only of the first block (breakAll). Server thread only.
 */
public final class MultiBreak {
    private MultiBreak() {}

    /** The players breaking a multi-block break's extra blocks right now. */
    private static final Set<UUID> BREAKING = new HashSet<>();

    /** Whether {@code p} is breaking a multi-block break's extra blocks now: a block it breaks is one of them. */
    public static boolean nested(Player p) {
        return BREAKING.contains(p.getUUID());
    }

    /**
     * Breaks each position as {@code p} mines it, inside the guard (never inside another break: then nothing). Each block
     * is held to what vanilla checks only for the block a player starts mining: a position the player may not touch
     * (spawn protection, the world border: {@code mayInteract}), an unbreakable block and one the player could not mine
     * at all (no destroy progress: a {@code BreakSpeed} refusal, as protection mods use) are skipped, and so is one that is
     * air by now. Stops when the main hand holds no CelestialWeapon any more, or when its tool has a single use left: that
     * last use is for the block the player mines itself, which vanilla breaks after this event, so the tool never breaks
     * inside a multi-block break and the player's own block keeps its drops. How many broke.
     */
    public static int breakAll(ServerPlayer p, List<BlockPos> positions) {
        if (positions.isEmpty() || !BREAKING.add(p.getUUID())) return 0;
        int broken = 0;
        try {
            ServerLevel level = p.serverLevel();
            for (BlockPos pos : positions) {
                ItemStack tool = p.getMainHandItem();
                if (CelestialWeapon.of(tool) == null || tool.isDamageableItem() && tool.getMaxDamage() - tool.getDamageValue() <= 1) break;
                BlockState s = level.getBlockState(pos);
                if (s.isAir() || !level.mayInteract(p, pos) || s.getDestroySpeed(level, pos) < 0) continue;
                if (s.getDestroyProgress(p, level, pos) <= 0) continue;
                if (p.gameMode.destroyBlock(pos)) broken++;
            }
        } finally {
            BREAKING.remove(p.getUUID());
        }
        return broken;
    }

    /**
     * The blocks around {@code center} in the plane of the face being mined (the player's pick, else the side it faces most),
     * {@code radius} rings of them ((2 radius + 1)^2 - 1): never air, never unbreakable, nothing much harder than the block
     * mined (no obsidian around stone: at most 3 times its hardness plus 1), only what the held tool mines for drops.
     */
    public static List<BlockPos> area(ServerPlayer p, ServerLevel level, BlockPos center, BlockState centerState, int radius) {
        HitResult hit = p.pick(p.blockInteractionRange() + 1, 0, false);
        Direction face = hit instanceof BlockHitResult bh && bh.getType() == HitResult.Type.BLOCK && bh.getBlockPos().equals(center)
                ? bh.getDirection() : Direction.orderedByNearest(p)[0];
        float centerHardness = centerState.getDestroySpeed(level, center);
        ItemStack tool = p.getMainHandItem();
        List<BlockPos> out = new ArrayList<>();
        for (int a = -radius; a <= radius; a++) {
            for (int b = -radius; b <= radius; b++) {
                if (a == 0 && b == 0) continue;
                BlockPos pos = switch (face.getAxis()) {
                    case X -> center.offset(0, a, b);
                    case Y -> center.offset(a, 0, b);
                    case Z -> center.offset(a, b, 0);
                };
                BlockState s = level.getBlockState(pos);
                if (s.isAir()) continue;
                float hardness = s.getDestroySpeed(level, pos);
                if (hardness < 0 || hardness > centerHardness * 3 + 1 || !tool.isCorrectToolForDrops(s)) continue;
                out.add(pos);
            }
        }
        return out;
    }

    /**
     * The blocks connected to {@code start} that are {@code block}, through all 26 neighbours, breadth first (nearest
     * first), at most {@code max - 1} of them besides {@code start} (a vein's or a tree's {@code max} counts the block
     * broken); only in loaded chunks; with {@code upward} none below {@code start} (a tree: up and sideways from the break,
     * so its stump and anything under it stay).
     */
    public static List<BlockPos> connected(ServerLevel level, BlockPos start, Block block, int max, boolean upward) {
        List<BlockPos> out = new ArrayList<>();
        if (max <= 1) return out;
        Set<BlockPos> seen = new HashSet<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        seen.add(start.immutable());
        queue.add(start.immutable());
        while (!queue.isEmpty()) {
            BlockPos at = queue.poll();
            for (int dx = -1; dx <= 1; dx++) {
                for (int dy = -1; dy <= 1; dy++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        if (dx == 0 && dy == 0 && dz == 0) continue;
                        BlockPos next = at.offset(dx, dy, dz);
                        if (upward && next.getY() < start.getY()) continue;
                        if (!seen.add(next) || !level.isLoaded(next) || !level.getBlockState(next).is(block)) continue;
                        out.add(next);
                        if (out.size() >= max - 1) return out;
                        queue.add(next);
                    }
                }
            }
        }
        return out;
    }
}

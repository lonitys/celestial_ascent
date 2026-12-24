package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.abyss.Abyss;
import com.celestialascent.abyss.VoidSovereign;
import com.celestialascent.abyss.VoidWraith;
import com.celestialascent.ruins.RuinAudit;
import com.celestialascent.ruins.RuinPlacer;
import com.celestialascent.ruins.RuinStructure;
import com.celestialascent.ruins.site.CitadelSite;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The Abyss citadel's own GameTests (Ruins 2.0, R-2b): one short test per shared check ({@link RuinChecks}), the Void
 * Sovereign's abyssal throne on its real throne floor, and what only the citadel needs: a closed shell round its carved
 * hall (the Abyss's random caverns must never break in) and a throne floor the throne can crumble (full blocks with full
 * blocks under them, nothing on them, out to 18 blocks), and guardian wraiths that keep to their posts.
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class CitadelRuinTests {
    private CitadelRuinTests() {}

    static final String BATCH = "ruins_citadel", ARENA_BATCH = "ruins_citadel_arena", DAIS_BATCH = "ruins_citadel_dais";
    /** Its spots, 500 blocks apart, far from the test grid (the citadel's band: X 54000 to 57500, Z 12000). */
    static final int GEN_X = 54000, VAULT_X = 54500, DET_X = 55000, ARENA_X = 55500, FLOOR_X = 56000, DAIS_X = 57000, Z = 12000;

    static final RuinChecks.Case CITADEL = RuinChecks.Case.of(CitadelSite.SITE, "ruins/citadel/vault_hall", "abyss_citadel/sigil");

    /**
     * The citadel generates: its hall (the core) first, galleries from its four gates, outposts at their ends, the reliquary
     * at the north gallery's end; the throne floor clear with its headroom under the dome, the anchor stone reachable.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 300, batch = BATCH)
    public static void citadelGeneratesWithClearThroneFloor(GameTestHelper h) {
        RuinChecks.generates(h, CITADEL, GEN_X, Z, names -> {
            h.assertTrue(names.get(0).contains("ruins/citadel/core_"), "the hall first: " + names.get(0));
            h.assertTrue(names.stream().filter(n -> n.contains("gallery_")).count() == 4, "a gallery from each of the four gates: " + names);
            h.assertTrue(names.stream().anyMatch(n -> n.contains("reliquary_")), "the reliquary at the north gallery's end: " + names);
            h.assertTrue(names.stream().filter(n -> n.contains("guard_hall_") || n.contains("shrine_")).count() == 3, "an outpost at each other gallery: " + names);
        });
        h.succeed();
    }

    /** The citadel's vault: the reliquary (the sigil tablet), the spiral stair, chambers, chests, guardian wraiths that stay. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = BATCH)
    public static void citadelVaultHasChambersChestsTabletsAndGuardians(GameTestHelper h) {
        RuinChecks.vault(h, CITADEL, VAULT_X, Z);
    }

    /** The citadel comes out the same in any chunk order; another seed, another layout. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 300, batch = BATCH)
    public static void citadelIsTheSameInAnyChunkOrder(GameTestHelper h) {
        RuinChecks.deterministic(h, CITADEL, DET_X, Z);
        h.succeed();
    }

    /** The citadel's hall turns as predicted, and the anchor stone lands on the site's middle. */
    @GameTest(template = CoreTests.FLOOR, batch = BATCH)
    public static void citadelAnchorLandsWherePredicted(GameTestHelper h) {
        RuinChecks.altarWherePredicted(h, CITADEL, GEN_X + 160, Z + 160);
        h.succeed();
    }

    /** Over many seeds every citadel has its vault, the sigil tablet and its chests. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = BATCH)
    public static void citadelStartsAlwaysHaveTheirVault(GameTestHelper h) {
        RuinChecks.manyStarts(h, CITADEL, GEN_X + 200, Z + 200, 64);
        h.succeed();
    }

    /**
     * Every carved space of the citadel is closed: no air of any of its templates touches structure void (where the Abyss's
     * rock, or one of its caverns, would be), except at the template's edge (the tunnels' mouths, the outposts' exits).
     */
    @GameTest(template = CoreTests.FLOOR, batch = BATCH)
    public static void citadelShellsAreClosed(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        List<String> open = new ArrayList<>();
        for (String name : List.of("core_a", "core_b", "core_c", "gallery_a", "gallery_b", "gallery_c", "vault_gallery_a", "vault_gallery_b",
                "guard_hall_a", "guard_hall_b", "shrine_a", "shrine_b", "reliquary_a", "reliquary_b", "vault_stairs", "vault_ante_a", "vault_ante_b",
                "vault_ossuary", "vault_chain_hall", "vault_scriptorium", "vault_corridor_a", "vault_corridor_b", "vault_corridor_c")) {
            var template = level.getStructureManager().get(ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "ruins/citadel/" + name)).orElseThrow();
            var size = template.getSize();
            Set<BlockPos> filled = new HashSet<>();
            List<BlockPos> air = new ArrayList<>();
            for (var info : template.palettes.get(0).blocks()) {
                if (info.state().is(Blocks.STRUCTURE_VOID)) continue;
                filled.add(info.pos());
                if (info.state().isAir()) air.add(info.pos());
            }
            int holes = 0;
            for (BlockPos p : air) {
                for (net.minecraft.core.Direction d : net.minecraft.core.Direction.values()) {
                    BlockPos q = p.relative(d);
                    boolean inside = q.getX() >= 0 && q.getY() >= 0 && q.getZ() >= 0 && q.getX() < size.getX() && q.getY() < size.getY() && q.getZ() < size.getZ();
                    if (inside && !filled.contains(q)) holes++;
                }
            }
            if (holes > 0) open.add(name + ": " + holes);
        }
        CoreTests.eq(h, List.of(), open, "air touching structure void inside a citadel template");
        h.succeed();
    }

    /**
     * The throne floor as the Void Sovereign's abyssal throne needs it: out to 18 blocks from the anchor (beyond the dais)
     * every column is a full block with a full block under it and air over it, at the floor's height.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = BATCH)
    public static void citadelThroneFloorCanCrumble(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        StructureStart whole = RuinChecks.start(level, CITADEL, FLOOR_X, Z);
        var core = RuinStructure.core(whole);
        StructureStart start = new StructureStart(whole.getStructure(), whole.getChunkPos(), 0,
                new net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer(List.of(core)));
        BoundingBox box = core.getBoundingBox();
        BoundingBox area = new BoundingBox(box.minX() - 2, box.minY() - 4, box.minZ() - 2, box.maxX() + 2, box.maxY() + 4, box.maxZ() + 2);
        RuinChecks.hold(h, area);
        RuinChecks.restore(level, area);
        RuinPlacer.place(level, start);
        BlockPos anchor = CitadelSite.THRONE_FLOOR.findAltar(level, start);
        h.assertTrue(anchor != null, "the anchor stone stands on the dais");
        int floor = CitadelSite.THRONE_FLOOR.floor(anchor), checked = 0;
        List<String> bad = new ArrayList<>();
        for (int dx = -18; dx <= 18; dx++) {
            for (int dz = -18; dz <= 18; dz++) {
                double d = Math.hypot(dx, dz);
                if (d > VoidSovereign.THRONE_OUTER || Math.abs(dx) <= 3 && Math.abs(dz) <= 3) continue;
                BlockPos f = new BlockPos(anchor.getX() + dx, floor, anchor.getZ() + dz);
                checked++;
                BlockState s = level.getBlockState(f), under = level.getBlockState(f.below()), over = level.getBlockState(f.above());
                if (!s.isCollisionShapeFullBlock(level, f) || !under.isCollisionShapeFullBlock(level, f.below()) || !over.isAir()) {
                    if (bad.size() < 6) bad.add(f.toShortString() + " " + s.getBlock() + "/" + under.getBlock() + "/" + over.getBlock());
                }
            }
        }
        h.assertTrue(checked > 900, "columns checked: " + checked);
        CoreTests.eq(h, List.of(), bad, "throne floor columns the throne could not crumble");
        RuinChecks.restore(level, area);
        h.succeed();
    }

    /**
     * A guardian wraith (no Sovereign) pushed 20 blocks off its post comes back and then keeps within its leash: over the 80
     * ticks after it is back it never strays more than a block and a half past it (a vex alone wanders up to 10 blocks round its bound origin, so this
     * fails without the leash); it is saved as a guardian, with its post.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 400, batch = BATCH)
    public static void citadelGuardianWraithKeepsToItsPost(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        level.getServer().setDifficulty(Difficulty.NORMAL, true);
        // far from the test grid (no test's player to chase), in the air over the superflat ground
        var at = new net.minecraft.world.phys.Vec3(FLOOR_X + 300.5, 100, Z + 300.5);
        BoundingBox around = new BoundingBox(FLOOR_X + 280, 90, Z + 280, FLOOR_X + 320, 110, Z + 320);
        RuinChecks.hold(h, around);
        RuinChecks.keepLoaded(level, around);
        level.getChunk((FLOOR_X + 300) >> 4, (Z + 300) >> 4);
        VoidWraith w = Abyss.VOID_WRAITH.get().create(level);
        w.moveTo(at.x, at.y, at.z, 0, 0);
        CompoundTag tag = new CompoundTag();
        w.saveWithoutId(tag);
        tag.putBoolean("Guardian", true);
        tag.putBoolean("PersistenceRequired", true);
        w.load(tag);
        level.addFreshEntity(w);
        BlockPos post = w.post();
        h.assertTrue(w.isGuardian() && post != null && post.equals(BlockPos.containing(at)), "its post is where it was placed: " + post);
        h.assertTrue(w.sovereignId() == null, "it belongs to no Sovereign");
        h.assertTrue(post != null && w.getBoundOrigin() != null && w.getBoundOrigin().equals(post), "its bound origin is its post");
        h.runAfterDelay(2, () -> w.teleportTo(at.x + 20, at.y, at.z)); // pushed 20 blocks away
        // its chunk may take a while to tick in a busy test server: the watch starts once it is back within its leash
        double[] worst = {0};
        int[] back = {-1};
        h.onEachTick(() -> {
            double d = Math.sqrt(w.distanceToSqr(at));
            if (back[0] < 0 && h.getTick() > 2 && w.tickCount > 0 && d <= VoidWraith.GUARD_LEASH) back[0] = (int) h.getTick();
            if (back[0] >= 0 && h.getTick() <= back[0] + 80) worst[0] = Math.max(worst[0], d);
            if (back[0] >= 0 && h.getTick() == back[0] + 80) {
                h.assertTrue(w.isAlive() && !w.isRemoved(), "the guardian is still there");
                h.assertTrue(worst[0] <= VoidWraith.GUARD_LEASH + 1.5, "back at its post and within its leash: at most "
                        + String.format("%.1f", worst[0]) + " blocks off over the 80 ticks after it came back");
                CompoundTag saved = new CompoundTag();
                w.saveWithoutId(saved);
                h.assertTrue(saved.getBoolean("Guardian") && saved.contains("GuardPos"), "saved as a guardian, with its post");
                w.discard();
                h.succeed();
            }
        });
    }

    /**
     * The Void Sovereign standing on the dais right by the anchor stone (the dais lies flush in the floor): its abyssal
     * throne still crumbles the floor's outermost ring round it (it measures from the floor it stands on), and once it is
     * gone the floor is as before. In a batch of its own.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 400, batch = DAIS_BATCH)
    public static void citadelThroneCastOnTheDaisCrumbles(GameTestHelper h) {
        int settle = 2 + 30 + VoidSovereign.THRONE_WARN + 20;
        RuinChecks.arenaRoundTrip(h, CITADEL, CitadelSite.THRONE_FLOOR, DAIS_X, Z, (level, anchor) -> {
            level.getServer().setDifficulty(Difficulty.NORMAL, true);
            VoidSovereign boss = Abyss.VOID_SOVEREIGN.get().create(level);
            CompoundTag tag = new CompoundTag();
            tag.putInt("Phase", 2);
            tag.putBoolean("IntroDone", true);
            tag.putBoolean("PersistenceRequired", true);
            boss.load(tag);
            boss.moveTo(anchor.getX() + 0.5, anchor.getY(), anchor.getZ() + 2.5, 180, 0); // on the dais, by the anchor
            boss.setHome(anchor);
            level.addFreshEntity(boss);
            return boss;
        }, (helper, boss, target) -> {
            AiRuleTests.idle(boss);
            AiRuleTests.pin(boss, target);
            helper.onEachTick(() -> {
                if (boss.isAlive()) boss.setTarget(target);
            });
            helper.runAfterDelay(2, () -> boss.forceAttack("abyssal_throne", target));
        }, settle, 60);
    }

    /**
     * The Void Sovereign on the real throne floor: home at the anchor stone, its abyssal throne crumbles the outermost
     * ring of the floor (arena edits on the citadel's blocks, none refused), and once it is gone the floor is as before.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 400, batch = ARENA_BATCH)
    public static void citadelThroneFloorRestoresAfterTheSovereign(GameTestHelper h) {
        int settle = 2 + 30 + VoidSovereign.THRONE_WARN + 20;
        RuinChecks.arenaRoundTrip(h, CITADEL, CitadelSite.THRONE_FLOOR, ARENA_X, Z, (level, anchor) -> {
            level.getServer().setDifficulty(Difficulty.NORMAL, true);
            VoidSovereign boss = Abyss.VOID_SOVEREIGN.get().create(level);
            CompoundTag tag = new CompoundTag();
            tag.putInt("Phase", 2);
            tag.putBoolean("IntroDone", true);
            tag.putBoolean("PersistenceRequired", true);
            boss.load(tag);
            boss.moveTo(anchor.getX() + 0.5, anchor.getY() - 1, anchor.getZ() + 7.5, 180, 0);
            boss.setHome(anchor);
            level.addFreshEntity(boss);
            return boss;
        }, (helper, boss, target) -> {
            AiRuleTests.idle(boss);
            AiRuleTests.pin(boss, target);
            helper.onEachTick(() -> {
                if (boss.isAlive()) boss.setTarget(target);
            });
            helper.runAfterDelay(2, () -> boss.forceAttack("abyssal_throne", target));
        }, settle, 60);
    }
}

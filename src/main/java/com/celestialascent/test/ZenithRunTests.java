package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.ascendant.Ascendant;
import com.celestialascent.ascendant.Echoes;
import com.celestialascent.ascendant.FirstAscendant;
import com.celestialascent.ascendant.SkyBinding;
import com.celestialascent.ascendant.realm.EnderRealm;
import com.celestialascent.boss.ArenaEditData;
import com.celestialascent.boss.ArenaEdits;
import com.celestialascent.boss.ascension.AscensionAltar;
import com.celestialascent.boss.difficulty.BossTuning;
import com.celestialascent.trial.PendingItems;
import com.celestialascent.trial.TrialAltarBlock;
import com.celestialascent.trial.TrialFlow;
import com.celestialascent.trial.TrialRun;
import com.celestialascent.trial.TrialRuns;
import com.celestialascent.trial.TrialStash;
import com.celestialascent.zenith.Realm;
import com.celestialascent.zenith.ZenithArena;
import com.celestialascent.zenith.ZenithBlocks;
import com.celestialascent.zenith.ZenithLampBlock;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForgeMod;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * ZENITH runs from start to end with the knight's AI on (decision L; ZenithTestKit.liveThroneRun): the whole ascent
 * through his four realms to the break, a death, the lost fight, a stop in the middle of a realm, a logout and the login
 * after it. Every realm here is set up for real (never held quiet), so 2 or 3 echoes come with each; no test measures
 * his damage on a player, so their blows decide nothing, and the whole ascent counts them.
 * Only the whole ascent's last blows strike him (ZenithTestKit.defeat, in his ascended form), after asserting that no
 * riposte is open.
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class ZenithRunTests {
    private ZenithRunTests() {}

    static final String E2E = "b3a_e2e";
    /** His gate lamps where the arena refuses his changes: mob griefing off, the server's rule, so a batch of their own. */
    static final String LAMPS_REFUSED = "b3a_lamps_refused";

    private static int sparks(ServerPlayer p) {
        return AscensionAltar.count(p, s -> s.is(Ascendant.SPARK_OF_THE_FIRST.get()));
    }

    /** Whether the player carries the bound sky's modifier now. */
    private static boolean skyBound(ServerPlayer p) {
        return p.getAttribute(NeoForgeMod.CREATIVE_FLIGHT).getModifier(SkyBinding.MODIFIER) != null;
    }

    private static Vec3 beside(ServerLevel level, GlobalPos altar) {
        return TrialAltarBlock.standBeside(level, altar.pos());
    }

    /**
     * The throne's floor within {@link ZenithArena#FLOOR_RADIUS} (30.5) of C (its disc), its top and the layers under it,
     * {@link ZenithArena#FLOOR_THICK} (3) in all: every block a realm may change there (the quarters, the star glass and
     * the lanterns under it, the cracked ring, a hole three layers deep).
     */
    private static Map<BlockPos, BlockState> floor(ServerLevel level, BlockPos c) {
        Map<BlockPos, BlockState> out = new HashMap<>();
        int r = (int) Math.ceil(ZenithArena.FLOOR_RADIUS);
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                if (dx * dx + dz * dz > ZenithArena.FLOOR_RADIUS * ZenithArena.FLOOR_RADIUS) continue;
                for (int dy = -ZenithArena.FLOOR_THICK; dy <= -1; dy++) out.put(c.offset(dx, dy, dz), level.getBlockState(c.offset(dx, dy, dz)));
            }
        }
        return out;
    }

    /** Every block of a {@link #floor} snapshot as it was. */
    private static void floorRestored(GameTestHelper h, ServerLevel level, Map<BlockPos, BlockState> before, String what) {
        for (Map.Entry<BlockPos, BlockState> e : before.entrySet()) {
            BlockState now = level.getBlockState(e.getKey());
            if (!now.equals(e.getValue())) h.fail(what + ": " + e.getKey() + " is " + now + ", was " + e.getValue());
        }
    }

    /** A block the Ender realm raises on a throne, where it stands. */
    private record Raised(BlockPos pos, Block block) {}

    /** Every block the Ender realm raises on the throne at C: each pillar's four columns, each pylon's body and its two rods. */
    private static List<Raised> enderBlocks(BlockPos c) {
        List<Raised> out = new ArrayList<>();
        for (int[] s : EnderRealm.PILLARS) {
            for (int dx = 0; dx < 2; dx++) {
                for (int dz = 0; dz < 2; dz++) {
                    for (int y = 0; y < s[2]; y++) out.add(new Raised(c.offset(s[0] + dx, y, s[1] + dz), Blocks.PURPUR_PILLAR));
                }
            }
        }
        for (int[] py : EnderRealm.PYLONS) {
            for (int y = 0; y <= EnderRealm.PYLON_HEIGHT + 1; y++) {
                out.add(new Raised(c.offset(py[0], y, py[1]), y < EnderRealm.PYLON_HEIGHT ? Blocks.PURPUR_BLOCK : Blocks.END_ROD));
            }
        }
        return out;
    }

    /**
     * The whole ascent: the knight comes, and each realm in turn stands on his own clock (its lamp lit, the one before dark,
     * 2 or 3 echoes come, none of the realm before's left, both players' sky bound); a blow takes him to the next threshold
     * until the Void realm, then, once its cracked ring has spread ({@link FirstAscendant#REALM_SPREAD_TICKS}: the crack
     * checked, 25 out, comes on the spread's fourth tick, and none comes after his death), then in his ascended form
     * (ZenithTestKit.defeat), no riposte open. His echoes vanish at his death; his DEATH scene, then his loot: a's Spark in
     * the inventory, b's (a full inventory) owed in the arena and handed over beside the altar after the return. Both back
     * beside the Ascension Altar, the sky released, every block of the throne's floor as it was placed (each realm's changes
     * gone, his last realm's cracks with him) and every lamp dark.
     */
    @GameTest(template = CoreTests.FLOOR, batch = E2E, timeoutTicks = 1000)
    public static void aWholeAscentAndHisDeath(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        MinecraftServer server = level.getServer();
        GlobalPos altar = TrialTestKit.ascensionAltar(h);
        ServerPlayer a = ZenithTestKit.worthy(h, new Vec3(8.5, 2, 6.5), 0);
        ServerPlayer b = ZenithTestKit.worthy(h, new Vec3(6.5, 2, 6.5), 0);
        for (int i = 0; i < 36; i++) b.getInventory().setItem(i, new ItemStack(Items.DIRT, 64)); // no room: b's loot is owed
        TrialRun run = ZenithTestKit.liveThroneRun(h, TrialTestKit.K_E2E_WIN, altar, List.of(), a, b);
        BlockPos c = run.centre();
        BlockPos crack = c.offset(0, -1, 25);
        Map<BlockPos, BlockState> placed = floor(level, c); // as the throne was placed, before he comes
        float[] push = {0.80f, 0.65f, 0.50f};
        int[] next = {0};
        boolean[] owed = {false}, struck = {false}, vanished = {false};
        Set<UUID> before = new HashSet<>(); // the echoes of the realm before
        h.onEachTick(() -> {
            if (run.phase() == TrialRun.Phase.RETURNING && !owed[0]) {
                owed[0] = PendingItems.get(server).of(b.getUUID()).stream().anyMatch(s -> s.is(Ascendant.SPARK_OF_THE_FIRST.get()));
            }
            FirstAscendant k = ZenithTestKit.knight(h, run);
            if (k != null && k.isDeadOrDying() && !vanished[0]) {
                vanished[0] = true;
                CoreTests.eq(h, List.of(), Echoes.of(k), "his echoes vanished at his death");
            }
            if (k != null && !k.isDeadOrDying() && next[0] == 4 && !struck[0] && k.realmTicks() > FirstAscendant.REALM_SPREAD_TICKS) {
                struck[0] = true;
                h.assertTrue(level.getBlockState(crack).is(Blocks.CRACKED_DEEPSLATE_TILES), "the Void realm's ring cracked, not " + level.getBlockState(crack));
                h.assertFalse(k.riposteOpen(), "no riposte open: it would refuse the blows"); // the cooling holds it back
                ZenithTestKit.defeat(k, a, b);                                                // his loot shares, then his death in stage 5
                return;
            }
            if (k == null || k.isDeadOrDying() || next[0] > 3 || k.realmUp() != next[0]) return;
            int r = next[0]++;
            Realm realm = Realm.byPhase(r);
            h.assertTrue(ArenaProofTests.lit(level, c, realm), realm + ": its lamp lit");
            if (r > 0) h.assertFalse(ArenaProofTests.lit(level, c, Realm.byPhase(r - 1)), realm + ": the realm before went dark");
            List<LivingEntity> echoes = Echoes.of(k);
            h.assertTrue(echoes.size() >= 2 && echoes.size() <= k.echoCap(), realm + ": 2 or 3 echoes came, not " + echoes.size());
            for (LivingEntity e : echoes) h.assertFalse(before.contains(e.getUUID()), realm + ": an echo of the realm before is left");
            before.clear();
            echoes.forEach(e -> before.add(e.getUUID()));
            for (ServerPlayer p : List.of(a, b)) {
                SkyBinding.tick(p);
                h.assertTrue(skyBound(p), realm + ": the sky bound");
            }
            if (r < 3) k.setHealth(k.getMaxHealth() * push[r]); // the next threshold; in the Void realm the blow waits for its cracks
        });
        h.succeedWhen(() -> {
            CoreTests.eq(h, 4, next[0], "all four realms stood, in order");
            h.assertTrue(struck[0] && vanished[0], "he fell past the break in the Void realm");
            h.assertTrue(TrialRuns.get(server).byId(run.id()) == null, "the run ended after the return");
            h.assertTrue(owed[0], "b's Spark was owed while b stood in the arena");
            CoreTests.eq(h, 1, sparks(a), "a holds one Spark of the First");
            h.assertTrue(Bosses2Tests.received(b, "trial.celestialascent.delivered"), "b's owed Spark handed over beside the altar");
            CoreTests.eq(h, List.of(), PendingItems.get(server).of(b.getUUID()), "nothing owed to b any more");
            for (ServerPlayer p : List.of(a, b)) {
                h.assertTrue(p.position().distanceTo(beside(level, altar)) < 0.01, "back beside the Ascension Altar: " + p.position());
                SkyBinding.tick(p);
                h.assertFalse(skyBound(p), "the sky released");
            }
            floorRestored(h, level, placed, "every realm's floor restored, the Void realm's cracks gone with him");
            for (Realm r : Realm.values()) h.assertFalse(ArenaProofTests.lit(level, c, r), r + "'s lamp dark again");
        });
    }

    /**
     * A death in the Elements realm (decisions D, G): nothing dropped (no stack, no XP orb), every slot and the XP kept
     * with the Ascension Altar, out of the run; the respawn beside the Ascension Altar brings it all back, and the sky is
     * free. Two ticks on, the run goes on: the friend in it, the knight in his realm.
     */
    @GameTest(template = CoreTests.FLOOR, batch = E2E, timeoutTicks = 300)
    public static void deathKeepsEverythingAndRespawnsAtTheAltar(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        GlobalPos altar = TrialTestKit.ascensionAltar(h);
        ServerPlayer p = ZenithTestKit.worthy(h, new Vec3(8.5, 2, 6.5), 0);
        ServerPlayer friend = ZenithTestKit.worthy(h, new Vec3(6.5, 2, 6.5), 0);
        TrialRun run = ZenithTestKit.liveThroneRun(h, TrialTestKit.K_E2E_DEATH, altar, List.of(), p, friend);
        boolean[] done = {false};
        long[] at = {0};
        BlockPos[] died = {null};
        h.onEachTick(() -> {
            FirstAscendant k = ZenithTestKit.knight(h, run);
            if (done[0] || k == null || k.realmUp() != 0) return;
            done[0] = true;
            at[0] = level.getGameTime();
            Inventory inv = p.getInventory();
            inv.setItem(0, new ItemStack(Items.DIAMOND_SWORD));
            inv.setItem(39, new ItemStack(Items.DIAMOND_HELMET));
            p.experienceLevel = 5;
            p.totalExperience = 55;
            SkyBinding.tick(p);
            h.assertTrue(skyBound(p), "the sky bound in the fight");
            died[0] = p.blockPosition();
            p.hurt(p.damageSources().genericKill(), Float.MAX_VALUE);
            h.assertTrue(p.isDeadOrDying(), "p died in the Elements realm");
            h.assertTrue(inv.isEmpty(), "nothing left in the inventory to drop");
            CoreTests.eq(h, 0, level.getEntitiesOfClass(ItemEntity.class, new AABB(died[0]).inflate(4)).size(), "nothing dropped on the throne");
            CoreTests.eq(h, 0, level.getEntitiesOfClass(ExperienceOrb.class, new AABB(died[0]).inflate(4)).size(), "no XP dropped on the throne");
            CoreTests.eq(h, Optional.of(altar), TrialStash.get(p).altar(), "kept with the Ascension Altar");
            h.assertFalse(run.isActive(p.getUUID()), "out of the run");
            ServerPlayer back = level.getServer().getPlayerList().respawn(p, false, Entity.RemovalReason.KILLED);
            h.assertTrue(back.level() == level && back.position().distanceTo(beside(level, altar)) < 0.01,
                    "respawned beside the Ascension Altar: " + back.position());
            Inventory now = back.getInventory();
            h.assertTrue(now.getItem(0).is(Items.DIAMOND_SWORD) && now.getItem(39).is(Items.DIAMOND_HELMET), "every stack back in its own slot");
            CoreTests.eq(h, 5, back.experienceLevel, "the XP back");
            SkyBinding.tick(back);
            h.assertFalse(skyBound(back), "the sky free after the respawn");
        });
        h.succeedWhen(() -> {
            h.assertTrue(done[0] && level.getGameTime() >= at[0] + 2, "two ticks after the death");
            fightsOn(h, run, friend, "the friend");
            CoreTests.eq(h, 0, level.getEntitiesOfClass(ExperienceOrb.class, new AABB(died[0]).inflate(4)).size(), "still no XP on the throne");
        });
    }

    /**
     * The run goes on after a player left it: still in the store, {@code other} still in it, its knight alive in his
     * first realm.
     */
    private static void fightsOn(GameTestHelper h, TrialRun run, ServerPlayer other, String who) {
        TrialRun live = TrialRuns.get(h.getLevel().getServer()).byId(run.id());
        h.assertTrue(live != null, "the run goes on");
        h.assertTrue(live.isActive(other.getUUID()), who + " is still in it");
        FirstAscendant k = ZenithTestKit.knight(h, live);
        h.assertTrue(k != null && k.isAlive() && k.realmUp() == 0, "the knight fights on in his realm");
    }

    /**
     * Everyone dead in the Elements realm, its lamp lit (decision D): the ascent fails, the knight is discarded and his
     * realm's floor (every block of the throne's) and lamp restored, the run is gone, the roster told, the sigil spent, and
     * each dead player's things wait with the altar.
     * They die once the realm's quarters have spread over the floor ({@link FirstAscendant#REALM_SPREAD_TICKS} from its
     * setup: the south quarter's block, 14 out, changes on the spread's sixth tick).
     */
    @GameTest(template = CoreTests.FLOOR, batch = E2E, timeoutTicks = 300)
    public static void everyoneDeadLosesTheFight(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        MinecraftServer server = level.getServer();
        GlobalPos altar = TrialTestKit.ascensionAltar(h);
        ServerPlayer a = ZenithTestKit.worthy(h, new Vec3(8.5, 2, 6.5), 0);
        ServerPlayer b = ZenithTestKit.worthy(h, new Vec3(6.5, 2, 6.5), 0);
        List<ItemStack> paid = List.of(new ItemStack(Ascendant.ZENITH_SIGIL.get()));
        TrialRun run = ZenithTestKit.liveThroneRun(h, TrialTestKit.K_E2E_LOST, altar, paid, a, b);
        BlockPos c = run.centre();
        BlockPos south = c.offset(0, -1, 14);
        Map<BlockPos, BlockState> placed = floor(level, c); // as the throne was placed, before he comes
        FirstAscendant[] k = {null};
        h.onEachTick(() -> {
            FirstAscendant knight = ZenithTestKit.knight(h, run);
            if (k[0] != null || knight == null || knight.realmUp() != 0 || knight.realmTicks() <= FirstAscendant.REALM_SPREAD_TICKS) return;
            k[0] = knight;
            h.assertTrue(level.getBlockState(south).is(Blocks.PACKED_ICE), "the Elements realm changed the floor");
            h.assertTrue(ArenaProofTests.lit(level, c, Realm.ELEMENTS), "the Elements lamp lit");
            for (ServerPlayer p : List.of(a, b)) p.hurt(p.damageSources().genericKill(), Float.MAX_VALUE);
        });
        h.succeedWhen(() -> {
            h.assertTrue(k[0] != null && k[0].isRemoved(), "the knight is discarded");
            h.assertTrue(TrialRuns.get(server).byId(run.id()) == null, "the ascent failed and ended");
            for (ServerPlayer p : List.of(a, b)) {
                h.assertTrue(Bosses2Tests.received(p, "zenith.celestialascent.failed"), "told the ascent failed");
                CoreTests.eq(h, Optional.of(altar), TrialStash.get(p).altar(), "their things wait with the altar");
            }
            floorRestored(h, level, placed, "his realm's floor restored");
            h.assertFalse(ArenaProofTests.lit(level, c, Realm.ELEMENTS), "the Elements lamp dark");
            CoreTests.eq(h, List.of(), PendingItems.get(server).of(a.getUUID()), "the sigil is spent");
        });
    }

    /**
     * A server stop in the Ender realm, its pillars, pylons and rods standing and its lamp lit (decision D): the run
     * aborted, the knight gone and every block of his realms restored (each pillar's four columns, the pylons and their
     * rods, the throne's floor), the lamp dark, the sigil owed back, a return to the altar at the next login, and the sky
     * released.
     */
    @GameTest(template = CoreTests.FLOOR, batch = E2E, timeoutTicks = 300)
    public static void aStopMidRealmRestoresTheThroneAndRefunds(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        MinecraftServer server = level.getServer();
        GlobalPos altar = TrialTestKit.ascensionAltar(h);
        ServerPlayer p = ZenithTestKit.worthy(h, new Vec3(8.5, 2, 6.5), 0);
        List<ItemStack> paid = List.of(new ItemStack(Ascendant.ZENITH_SIGIL.get()));
        TrialRun run = ZenithTestKit.liveThroneRun(h, TrialTestKit.K_E2E_STOP, altar, paid, p);
        BlockPos c = run.centre();
        Map<BlockPos, BlockState> placed = floor(level, c); // as the throne was placed, before he comes
        List<Raised> ender = enderBlocks(c);
        FirstAscendant[] k = {null};
        boolean[] stopped = {false};
        h.onEachTick(() -> {
            FirstAscendant knight = ZenithTestKit.knight(h, run);
            if (stopped[0] || knight == null || knight.isDeadOrDying()) return;
            if (k[0] == null && knight.realmUp() == 0) {
                k[0] = knight;
                knight.setHealth(knight.getMaxHealth() * 0.80f); // on to the Ender realm
                return;
            }
            if (k[0] == null || knight.realmUp() != 1 || knight.rods(0).size() < 2 || knight.rods(1).size() < 2) return;
            stopped[0] = true;
            // Every block the restore below expects gone stands now: each pillar's four columns, the pylons' bodies and rods.
            for (Raised r : ender) h.assertTrue(level.getBlockState(r.pos()).is(r.block()), r.block() + " stands at C + " + r.pos().subtract(c));
            h.assertTrue(ArenaProofTests.lit(level, c, Realm.ENDER), "the Ender lamp lit");
            SkyBinding.tick(p);
            h.assertTrue(skyBound(p), "the sky bound in the fight");
            TrialFlow.abortAtStop(server, run);
        });
        h.succeedWhen(() -> {
            h.assertTrue(stopped[0] && k[0].isRemoved(), "stopped in the Ender realm: the knight is gone");
            h.assertTrue(TrialRuns.get(server).byId(run.id()) == null, "the run was aborted");
            for (Raised r : ender) h.assertTrue(level.getBlockState(r.pos()).isAir(), r.block() + " gone at C + " + r.pos().subtract(c));
            floorRestored(h, level, placed, "the floor of both his realms restored");
            h.assertFalse(ArenaProofTests.lit(level, c, Realm.ENDER), "the Ender lamp dark");
            h.assertTrue(TrialSaveTests.same(paid, PendingItems.get(server).of(p.getUUID())), "the sigil owed back");
            CoreTests.eq(h, altar, TrialRuns.get(server).pendingReturns().get(p.getUUID()), "a return to the altar at the next login");
            SkyBinding.tick(p);
            h.assertFalse(skyBound(p), "the sky released");
        });
    }

    /**
     * A logout in the Elements realm and the login after it (decisions D, G): out of the run with a pending return; the
     * login puts the player beside the Ascension Altar with the Trial's line, the inventory back, and no bound sky (the
     * modifier is transient: never saved). Two ticks on, the run goes on: the other in it, the knight in his realm.
     */
    @GameTest(template = CoreTests.FLOOR, batch = E2E, timeoutTicks = 300)
    public static void logoutAndLoginInside(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        MinecraftServer server = level.getServer();
        GlobalPos altar = TrialTestKit.ascensionAltar(h);
        ServerPlayer p = ZenithTestKit.worthy(h, new Vec3(8.5, 2, 6.5), 0);
        ServerPlayer friend = ZenithTestKit.worthy(h, new Vec3(6.5, 2, 6.5), 0);
        TrialRun run = ZenithTestKit.liveThroneRun(h, TrialTestKit.K_E2E_LOGOUT, altar, List.of(), p, friend);
        boolean[] done = {false};
        long[] at = {0};
        h.onEachTick(() -> {
            FirstAscendant k = ZenithTestKit.knight(h, run);
            if (done[0] || k == null || k.realmUp() != 0) return;
            done[0] = true;
            at[0] = level.getGameTime();
            friend.getInventory().setItem(0, new ItemStack(Items.DIAMOND, 3));
            SkyBinding.tick(friend);
            h.assertTrue(skyBound(friend), "the friend's sky bound in the fight");
            GameProfile profile = friend.getGameProfile();
            server.getPlayerList().remove(friend);
            h.assertFalse(run.isActive(profile.getId()), "out of the run");
            CoreTests.eq(h, altar, TrialRuns.get(server).pendingReturns().get(profile.getId()), "a pending return to the Ascension Altar");
            ServerPlayer again = TrialTestKit.login(h, profile);
            h.assertTrue(again.position().distanceTo(beside(level, altar)) < 0.01, "back beside the Ascension Altar: " + again.position());
            h.assertFalse(TrialRuns.get(server).pendingReturns().containsKey(profile.getId()), "the return is done");
            h.assertTrue(Bosses2Tests.received(again, "trial.celestialascent.returned"), "with the return's line");
            CoreTests.eq(h, 3, again.getInventory().countItem(Items.DIAMOND), "the inventory back with the login");
            h.assertFalse(skyBound(again), "a login carries no bound sky");
        });
        h.succeedWhen(() -> {
            h.assertTrue(done[0] && level.getGameTime() >= at[0] + 2, "two ticks after the logout");
            fightsOn(h, run, p, "p");
        });
    }

    // ------------------------------------------------------------------ the gate lamps where the arena refuses

    /**
     * Mob griefing off, so the arena refuses his changes (a live run): the Elements realm changes no block of the floor
     * and its pylons would stand in as marked spots, but its gate's lamp, the throne's own signal of his realm, is lit all
     * the same, his one edit, recorded under the lamps' tag. At the stage change the teardown puts it out; after the
     * TRANSITION the Ender gate's lamp lights (its pylons marked spots: the arena still refuses), and the run's end
     * ({@link TrialFlow#end}, which discards him) puts that one out, with no edit of his left.
     */
    @GameTest(template = CoreTests.FLOOR, batch = LAMPS_REFUSED, timeoutTicks = 400)
    public static void theGateLightsWhereTheArenaRefusesAndGoesDarkWithTheRun(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        MinecraftServer server = level.getServer();
        TrialTestKit.refuseMobGriefing(server);
        GlobalPos altar = TrialTestKit.ascensionAltar(h);
        ServerPlayer p = ZenithTestKit.worthy(h, new Vec3(8.5, 2, 6.5), 0);
        TrialRun run = ZenithTestKit.liveThroneRun(h, TrialTestKit.K_LAMPS_RUN, altar, List.of(), p);
        BlockPos c = run.centre();
        Map<BlockPos, BlockState> placed = floor(level, c); // as the throne was placed, before he comes
        int[] stage = {0}; // 0: his first realm awaited, 1: its teardown, 2: the Ender realm, 3: the run ended
        h.onEachTick(() -> {
            FirstAscendant k = ZenithTestKit.knight(h, run);
            if (k == null || stage[0] == 3) return;
            if (stage[0] == 0 && k.realmUp() == 0 && k.realmTicks() > FirstAscendant.REALM_SPREAD_TICKS) {
                h.assertFalse(k.arena().allowed(), "the arena refuses his changes: mob griefing is off");
                floorRestored(h, level, placed, "no quarter: the floor as it was placed");
                h.assertTrue(ArenaProofTests.lit(level, c, Realm.ELEMENTS), "the Elements lamp lit all the same");
                CoreTests.eq(h, 1, k.arena().count(), "his one edit: the lamp");
                CoreTests.eq(h, FirstAscendant.TAG_LAMPS, k.arena().standingTag(c.offset(ZenithArena.lamp(Realm.ELEMENTS))), "recorded under the lamps' tag");
                k.setHealth(k.getMaxHealth() * 0.80f); // on to the Ender realm
                stage[0] = 1;
            } else if (stage[0] == 1 && k.realmUp() == -1) {
                CoreTests.eq(h, 1, k.phase(), "stage 2 began");
                h.assertFalse(ArenaProofTests.lit(level, c, Realm.ELEMENTS), "the Elements lamp dark at the teardown");
                CoreTests.eq(h, 0, k.arena().count(), "no edit of his left");
                stage[0] = 2;
            } else if (stage[0] == 2 && k.realmUp() == 1) {
                h.assertTrue(ArenaProofTests.lit(level, c, Realm.ENDER), "the Ender lamp lit");
                h.assertFalse(ArenaProofTests.lit(level, c, Realm.ELEMENTS), "the Elements lamp still dark");
                h.assertTrue(k.marked(0) && k.marked(1), "both pylons marked spots: the arena still refuses");
                CoreTests.eq(h, 1, k.arena().count(), "his one edit: the lamp");
                TrialFlow.end(server, run);
                h.assertTrue(k.isRemoved(), "the run's end discarded him");
                h.assertFalse(ArenaProofTests.lit(level, c, Realm.ENDER), "the Ender lamp dark at the run's end");
                CoreTests.eq(h, 0, ArenaEditData.get(level).count(k.getUUID()), "no edit of his left");
                stage[0] = 3;
            }
        });
        h.succeedWhen(() -> CoreTests.eq(h, 3, stage[0], "lit in both realms, dark at the teardown and at the run's end"));
    }

    /**
     * Mob griefing off, a reload in the Ender realm (the knight saved and loaded again, as a chunk unload and load do: the
     * same UUID, his edits kept): while he is away his lamp stays lit and recorded with the level; back, his setup expires
     * the old layer and lights the lamp again, one edit of his under the lamps' tag. Then a stage change's teardown puts it
     * out.
     */
    @GameTest(template = CoreTests.FLOOR, batch = LAMPS_REFUSED, timeoutTicks = 200)
    public static void theLitGateComesBackWithHimAfterAReload(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        TrialTestKit.refuseMobGriefing(level.getServer());
        BlockPos c = TrialTestKit.zenithArena(h, TrialTestKit.K_LAMPS_RELOAD);
        BlockPos lamp = c.offset(ZenithArena.lamp(Realm.ENDER));
        FirstAscendant k = AscendantKitTests.knightOnThrone(h, c, 1);
        FirstAscendant[] now = {k};
        h.runAfterDelay(5, () -> { // his first tick set the realm up
            CoreTests.eq(h, 1, k.realmUp(), "the Ender realm stands");
            h.assertTrue(ArenaProofTests.lit(level, c, Realm.ENDER), "its lamp lit where the arena refuses");
            CoreTests.eq(h, 1, k.arena().count(), "his one edit: the lamp");
            CompoundTag tag = k.saveWithoutId(new CompoundTag());
            k.setRemoved(Entity.RemovalReason.UNLOADED_TO_CHUNK); // as a chunk unload does: remove() is not called, his edits stay
            h.assertTrue(ArenaProofTests.lit(level, c, Realm.ENDER), "the lamp stays lit while he is away");
            CoreTests.eq(h, 1, ArenaEditData.get(level).count(k.getUUID()), "and recorded with the level");
            FirstAscendant back = Ascendant.FIRST_ASCENDANT.get().create(level);
            back.load(tag);
            back.retune(BossTuning.legacy().withPerPlayer(0));
            back.quiet(true);
            h.assertTrue(level.addFreshEntity(back), "the knight is loaded again");
            AiRuleTests.idle(back);
            TrialTestKit.afterTest(h, back::discard);
            now[0] = back;
        });
        h.runAfterDelay(10, () -> { // his first tick back set the realm up again
            FirstAscendant back = now[0];
            CoreTests.eq(h, k.getUUID(), back.getUUID(), "the same knight");
            CoreTests.eq(h, 1, back.realmUp(), "the Ender realm stands again");
            h.assertTrue(ArenaProofTests.lit(level, c, Realm.ENDER), "its lamp lit again");
            CoreTests.eq(h, 1, back.arena().count(), "one edit of his: the lamp");
            CoreTests.eq(h, FirstAscendant.TAG_LAMPS, back.arena().standingTag(lamp), "under the lamps' tag");
            back.setHealth(back.getMaxHealth() * 0.65f); // on to the Stars realm
        });
        h.runAfterDelay(14, () -> {
            FirstAscendant back = now[0];
            CoreTests.eq(h, 2, back.phase(), "stage 3 began");
            CoreTests.eq(h, -1, back.realmUp(), "the Ender realm torn down");
            h.assertFalse(ArenaProofTests.lit(level, c, Realm.ENDER), "the Ender lamp dark at the teardown");
            CoreTests.eq(h, 0, back.arena().count(), "no edit of his left");
            h.succeed();
        });
    }

    /**
     * Mob griefing off, a crash in the Elements realm: the knight saved with his lamp lit never comes back (unloaded, as a
     * stop leaves him). His lamp is an edit of his like any other: recorded with the level, so the safety sweep for a boss
     * gone for good puts it out without him, and no record of his is left.
     */
    @GameTest(template = CoreTests.FLOOR, batch = LAMPS_REFUSED, timeoutTicks = 100)
    public static void aKnightWhoNeverComesBackLeavesNoLampLit(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        TrialTestKit.refuseMobGriefing(level.getServer());
        BlockPos c = TrialTestKit.zenithArena(h, TrialTestKit.K_LAMPS_CRASH);
        BlockPos lamp = c.offset(ZenithArena.lamp(Realm.ELEMENTS));
        FirstAscendant k = AscendantKitTests.knightOnThrone(h, c, 0);
        h.runAfterDelay(5, () -> {
            CoreTests.eq(h, 0, k.realmUp(), "the Elements realm stands");
            h.assertTrue(ArenaProofTests.lit(level, c, Realm.ELEMENTS), "its lamp lit where the arena refuses");
            k.setRemoved(Entity.RemovalReason.UNLOADED_TO_CHUNK); // saved and away: remove() is not called, his edits stay
            ArenaEditData data = ArenaEditData.get(level);
            CoreTests.eq(h, 1, data.count(k.getUUID()), "the lamp recorded with the level");
            data.release(k.getUUID()); // gone for good: his edits go as their chunks load, without the 30 minutes' wait
            data.sweep(level, new ChunkPos(lamp));
            h.assertFalse(ArenaProofTests.lit(level, c, Realm.ELEMENTS), "the safety sweep put the lamp out without him");
            CoreTests.eq(h, 0, data.count(k.getUUID()), "no record of his left");
            h.succeed();
        });
    }

    /**
     * A signal ({@link ArenaEdits#signal}) changes only how a block looks, never the ground. Where the arena refuses his
     * changes (mob griefing off, and a claim on the lamp too), the lamp's {@code LIT} goes through, is recorded under its
     * tag and is restored dark. A stone turned to dirt (another block), a slab waterlogged (another fluid: a water
     * source) and a trapdoor opened (another collision shape) are refused, as {@code set} is refused there, and each
     * block stays as it was.
     */
    @GameTest(template = CoreTests.FLOOR, batch = LAMPS_REFUSED)
    public static void aSignalChangesOnlyHowABlockLooks(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        TrialTestKit.refuseMobGriefing(level.getServer());
        FirstAscendant k = AscendantKitTests.knight(h, AscendantKitTests.AT, 0); // his home there: every block below in reach
        BlockPos stone = new BlockPos(2, 2, 2), slab = new BlockPos(4, 2, 2), trapdoor = new BlockPos(6, 2, 2), lamp = new BlockPos(10, 2, 2);
        h.setBlock(stone, Blocks.STONE.defaultBlockState());
        h.setBlock(slab, Blocks.OAK_SLAB.defaultBlockState());
        h.setBlock(trapdoor, Blocks.OAK_TRAPDOOR.defaultBlockState());
        h.setBlock(lamp, ZenithBlocks.ZENITH_LAMP.get().defaultBlockState());
        h.runAfterDelay(2, () -> {
            ArenaEdits arena = k.arena();
            BlockPos atStone = h.absolutePos(stone), atSlab = h.absolutePos(slab), atTrapdoor = h.absolutePos(trapdoor), atLamp = h.absolutePos(lamp);
            BlockState dirt = Blocks.DIRT.defaultBlockState();
            h.assertFalse(arena.allowed(), "the arena refuses his changes: mob griefing is off");
            h.assertFalse(arena.set(atStone, dirt), "set refused: mob griefing is off");
            h.assertFalse(arena.signal(atStone, dirt, FirstAscendant.TAG_LAMPS, ArenaEditData.FOREVER), "a signal turning stone to dirt: another block");
            h.assertTrue(level.getBlockState(atStone).is(Blocks.STONE), "the stone stays");
            BlockState dry = level.getBlockState(atSlab);
            h.assertFalse(arena.signal(atSlab, dry.setValue(BlockStateProperties.WATERLOGGED, true), FirstAscendant.TAG_LAMPS, ArenaEditData.FOREVER),
                    "a signal waterlogging a slab: another fluid, a water source");
            CoreTests.eq(h, dry, level.getBlockState(atSlab), "the slab stays dry");
            BlockState shut = level.getBlockState(atTrapdoor);
            h.assertFalse(arena.signal(atTrapdoor, shut.setValue(BlockStateProperties.OPEN, true), FirstAscendant.TAG_LAMPS, ArenaEditData.FOREVER),
                    "a signal opening a trapdoor: another collision shape");
            CoreTests.eq(h, shut, level.getBlockState(atTrapdoor), "the trapdoor stays shut");
            CoreTests.eq(h, 0, arena.count(), "nothing recorded");
            BlockState dark = level.getBlockState(atLamp), lit = dark.setValue(ZenithLampBlock.LIT, true);
            boolean signalled;
            ArenaTests.ClaimGuard.guarded = atLamp; // a claim mod protecting the lamp: a signal asks no claim
            try {
                signalled = arena.signal(atLamp, lit, FirstAscendant.TAG_LAMPS, ArenaEditData.FOREVER);
            } finally {
                ArenaTests.ClaimGuard.guarded = null;
            }
            h.assertTrue(signalled, "a signal lighting the lamp (the same block, fluid and shape), past mob griefing and the claim");
            CoreTests.eq(h, lit, level.getBlockState(atLamp), "the lamp lit");
            CoreTests.eq(h, 1, arena.count(), "the lamp recorded");
            CoreTests.eq(h, FirstAscendant.TAG_LAMPS, arena.standingTag(atLamp), "under its tag");
            arena.restoreAll();
            CoreTests.eq(h, dark, level.getBlockState(atLamp), "the lamp restored dark");
            CoreTests.eq(h, 0, arena.count(), "no edit of his left");
            h.succeed();
        });
    }

    /** After the lamps' batch, however its tests ended (a timeout too): mob griefing back as it was. */
    @AfterBatch(batch = LAMPS_REFUSED)
    public static void restoreMobGriefing(ServerLevel level) {
        TrialTestKit.restoreBatchRules(level.getServer());
    }
}

package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.ascendant.Ascendant;
import com.celestialascent.ascendant.FirstAscendant;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.ascension.AscensionAltar;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.boss.difficulty.BossTuning;
import com.celestialascent.core.ModConfig;
import com.celestialascent.progress.Progress;
import com.celestialascent.trial.TrialRun;
import com.celestialascent.trial.TrialTimings;
import com.celestialascent.zenith.ZenithArena;
import com.celestialascent.zenith.ZenithStart;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** B3a: helpers for the Zenith's tests (players who may ascend, sigils, starts held by the test). */
final class ZenithTestKit {
    private ZenithTestKit() {}

    static final ResourceLocation KNIGHT = TrialRun.ZENITH_BOSS;
    static final ResourceLocation SOVEREIGN = ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "void_sovereign");

    /** A survival player standing at {@code rel} who has beaten the Void Sovereign, with {@code sigils} Zenith Sigils. */
    static ServerPlayer worthy(GameTestHelper h, Vec3 rel, int sigils) {
        ServerPlayer p = TrialTestKit.playerOnFloor(h, rel);
        Progress.recordKill(p, SOVEREIGN);
        if (sigils > 0) p.getInventory().add(new ItemStack(Ascendant.ZENITH_SIGIL.get(), sigils));
        return p;
    }

    static int sigils(ServerPlayer p) {
        return AscensionAltar.count(p, s -> s.is(Ascendant.ZENITH_SIGIL.get()));
    }

    /** A Zenith start from {@code altar} at test {@code k}'s grid in the test level (ZENITH_FAST), held by the test if it starts. */
    static @Nullable TrialRun start(GameTestHelper h, int k, ServerPlayer starter, GlobalPos altar, AscensionTier tier) {
        TrialRun run = ZenithStart.start(starter, altar, h.getLevel(), tier, TrialTestKit.grid(k), TrialTimings.ZENITH_FAST);
        if (run != null) TrialTestKit.held(h, run);
        return run;
    }

    /**
     * A ZENITH run on the placed throne at test {@code k}'s grid (ZENITH_FAST), the players on the pad, held by the test. The
     * knight, once he comes, has no AI: the tests drive him, and his attacks would hit the test players once
     * their own 60 unhurtable ticks are over. He is spawned by the flow's own tick and gets {@code noAi} from this callback,
     * so his AI runs once before it (the spawn path is production code); the intro holds him through that tick, and the
     * kit's tests that give him attacks must account for it. Call it at the test's start (it registers a tick callback).
     */
    static TrialRun throneRun(GameTestHelper h, int k, GlobalPos altar, List<ItemStack> paid, ServerPlayer... players) {
        TrialTestKit.zenithArena(h, k);
        TrialRun run = TrialTestKit.zenithRun(h, k, altar, AscensionTier.I, TrialTimings.ZENITH_FAST, paid, players);
        h.onEachTick(() -> {
            FirstAscendant knight = knight(h, run);
            if (knight != null && !knight.isNoAi()) knight.setNoAi(true);
        });
        return run;
    }

    /**
     * A ZENITH run on the placed throne at test {@code k}'s grid (ZENITH_FAST), held by the test, as it plays: the knight
     * keeps his AI, so his realms come on his own clock, each set up for real (never held quiet): its arena changes at
     * once, 2 or 3 echoes with it, its signature beats only once a test waits for them. Once he comes his intro is
     * skipped, and every move of his stays cooled (AiRuleTests.idle, each tick; his riposte_stance among them, so no
     * riposte opens to refuse a blow): no blow of his decides a test. His AI runs once before this callback first sees him
     * (the flow spawns him in the server tick's end), and his intro holds him through that tick. The players are sturdy
     * (100 health), healed each tick while alive and online (looked up by their ids, so a respawned or logged-in player
     * too), and stand at C's centre + (3, 0, 6), (-3, 0, 6), (3, 0, 7), ...: on the central island, out of every void
     * hole's reach. Call it at the test's start (it registers a tick callback).
     */
    static TrialRun liveThroneRun(GameTestHelper h, int k, GlobalPos altar, List<ItemStack> paid, ServerPlayer... players) {
        return liveThroneRun(h, k, altar, AscensionTier.I, paid, players);
    }

    /** {@link #liveThroneRun} at an Ascension tier of the test's choosing (the players' unlock is the test's). */
    static TrialRun liveThroneRun(GameTestHelper h, int k, GlobalPos altar, AscensionTier tier, List<ItemStack> paid, ServerPlayer... players) {
        BlockPos c = TrialTestKit.zenithArena(h, k);
        TrialRun run = TrialTestKit.zenithRun(h, k, altar, tier, TrialTimings.ZENITH_FAST, paid, players);
        for (int i = 0; i < players.length; i++) {
            ServerPlayer p = players[i];
            TrialArenaMechanicsTests.sturdy(p);
            p.teleportTo(h.getLevel(), c.getX() + 0.5 + (i % 2 == 0 ? 3 : -3), c.getY(), c.getZ() + 6.5 + i / 2, 180f, 0f);
            TrialArenaMechanicsTests.stand(p);
        }
        List<UUID> ids = Arrays.stream(players).map(ServerPlayer::getUUID).toList();
        boolean[] seen = {false};
        h.onEachTick(() -> {
            for (UUID id : ids) {
                ServerPlayer p = h.getLevel().getServer().getPlayerList().getPlayer(id);
                if (p != null && p.isAlive()) p.setHealth(p.getMaxHealth());
            }
            FirstAscendant knight = knight(h, run);
            if (knight == null || knight.isDeadOrDying()) return;
            if (!seen[0]) {
                seen[0] = true;
                knight.skipIntro();
            }
            AiRuleTests.idle(knight);
        });
        return run;
    }

    /** The run's knight once he stands in the arena, or null. */
    static @Nullable FirstAscendant knight(GameTestHelper h, TrialRun run) {
        CelestialBoss b = run.currentBoss(h.getLevel());
        return b instanceof FirstAscendant k ? k : null;
    }

    /**
     * His death as a fight past the break brings it, without its 140 ticks: each player's loot share by blows at his full
     * health ({@link #shares}), then loaded as the break leaves him ({@link #ascended}), then the killing blow
     * ({@link #kill}) in his ascended form. Every player is a loot recipient, and his death pays by the usual rule.
     */
    static void defeat(FirstAscendant k, ServerPlayer... players) {
        shares(k, players);
        ascended(k);
        kill(k, players[0]);
    }

    /**
     * His death from where he is, for a knight already in his ascended form (his real break behind him): each player's loot
     * share ({@link #shares}), then the first player's killing blow ({@link #kill}). No load: his form, his flight and the
     * islands stay as the break made them. The shares retune the live knight to legacy tuning mid-run, so his death comes
     * under it, not under the run's: the Standard preset's safety net, its gear scaling and the per-player scaling are
     * not exercised here.
     */
    static void finish(FirstAscendant k, ServerPlayer... players) {
        shares(k, players);
        kill(k, players[0]);
    }

    /**
     * The killing blow: {@code by}'s blow at 4 % of his health (a capped blow takes about 4.6 % of his max health through
     * his armor), a second or a third if one falls short. Under his tuning as it stands: a run's knight keeps the Standard
     * preset's safety net, so a test retunes him first ({@link #shares} does).
     */
    static void kill(FirstAscendant k, ServerPlayer by) {
        k.setHealth(k.getMaxHealth() * 0.04f);
        for (int i = 0; i < 3 && !k.isDeadOrDying(); i++) strike(k, by);
    }

    /**
     * Each player strikes him until they hold a loot share ({@code bosses.lootShare}), at most 10 strikes each, each at his
     * full health so that no stage is crossed (in stage 5 he stays there): a hit takes at most 8 % of his max health
     * before his armor, about 4.6 % after it, so a player needs two. Raw damage and no safety net first (legacy tuning):
     * the run's knight keeps the Standard preset's net, which would hold back most of these same-tick hits.
     */
    private static void shares(FirstAscendant k, ServerPlayer... players) {
        k.retune(BossTuning.legacy().withPerPlayer(0));
        k.skipIntro();
        double need = ModConfig.BOSS_LOOT_SHARE.get();
        for (ServerPlayer p : players) {
            for (int i = 0; i < 10 && k.lootShare(p.getUUID()) < need; i++) {
                k.setHealth(k.getMaxHealth());
                strike(k, p);
            }
            if (k.lootShare(p.getUUID()) < need) {
                throw new GameTestAssertException("no loot share after 10 strikes: " + p.getGameProfile().getName() + " holds "
                        + k.lootShare(p.getUUID()) + " of the " + need + " needed");
            }
        }
    }

    /**
     * The knight as his break leaves him, without its 140 ticks ({@link FirstAscendant#ascendNow}): loaded again from his
     * own save, in stage 5 (index 4), his form complete (Ascended, SkyFree, the giant's Scale). Loaded, not stepped: a
     * knight with his AI off (throneRun) stays where he is, the giant's scale set without a check that he fits; one whose
     * AI runs flies from his next step, which moves the players standing on seams to island edges and breaks the seams
     * (FirstAscendant.ascendNow). His loot shares
     * stay (they are not saved, and a load keeps them). A realm standing as he loads stays up (the load does not tear it
     * down, and his passive step keeps running it): call this on a knight about to die, or on one whose realm is not yet
     * set up.
     */
    static void ascended(FirstAscendant k) {
        k.ascendNow();
    }

    /**
     * The throne's floor within {@link ZenithArena#FLOOR_RADIUS} (30.5) of C (its disc), its top and the layers under it,
     * {@link ZenithArena#FLOOR_THICK} (3) in all: every block a realm or the break's seams may change there (the quarters,
     * the star glass and the lanterns under it, the cracked ring, a hole three layers deep, the seams).
     */
    static Map<BlockPos, BlockState> throneFloor(ServerLevel level, BlockPos c) {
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

    /** Every block of a {@link #throneFloor} snapshot as it was; else the test fails with {@code what} and the first block changed. */
    static void floorRestored(GameTestHelper h, ServerLevel level, Map<BlockPos, BlockState> before, String what) {
        for (Map.Entry<BlockPos, BlockState> e : before.entrySet()) {
            BlockState now = level.getBlockState(e.getKey());
            if (!now.equals(e.getValue())) h.fail(what + ": " + e.getKey() + " is " + now + ", was " + e.getValue());
        }
    }

    /** One melee blow of the player's, its cooldown gone first. */
    private static void strike(FirstAscendant k, ServerPlayer p) {
        k.invulnerableTime = 0;
        k.hurt(p.damageSources().playerAttack(p), 1e6f);
    }

    /**
     * Whether the player was sent this translatable line on the action bar (an overlay message), not in chat
     * ({@link TrialTestKit#receivedCount(ServerPlayer, String, boolean)}): a player without a test connection throws, so a
     * negative assert never passes for a player whose lines are not kept.
     */
    static boolean receivedOnActionBar(ServerPlayer p, String key) {
        return TrialTestKit.receivedCount(p, key, true) > 0;
    }

    /** The translation key of a component (a refusal), or "" for a literal one. */
    static String key(@Nullable Component c) {
        return c != null && c.getContents() instanceof TranslatableContents t ? t.getKey() : "";
    }
}

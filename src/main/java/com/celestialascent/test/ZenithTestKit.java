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
import com.celestialascent.zenith.ZenithStart;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;
import java.util.List;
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
     * knight, once he comes, has no AI: the tests drive him, and from Task 10 on his attacks would hit the test players once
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
        BlockPos c = TrialTestKit.zenithArena(h, k);
        TrialRun run = TrialTestKit.zenithRun(h, k, altar, AscensionTier.I, TrialTimings.ZENITH_FAST, paid, players);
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
     * Each player strikes him until they hold a loot share ({@code bosses.lootShare}), each strike at his full health so
     * that no stage is crossed: a hit takes at most 8 % of his max health before his armor, about 4.6 % after it, so a
     * player needs two. Then, at just above the break, the first player's blow takes him past it: he dies of it (the
     * temporary end), and every player is a loot recipient. Raw damage and no safety net first (legacy tuning): the run's
     * knight keeps the Standard preset's net, which would hold back most of these same-tick hits.
     */
    static void defeat(FirstAscendant k, ServerPlayer... players) {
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
        k.setHealth(k.getMaxHealth() * (FirstAscendant.BREAK + 0.02f));
        strike(k, players[0]);
    }

    /** One melee blow of the player's, its cooldown gone first. */
    private static void strike(FirstAscendant k, ServerPlayer p) {
        k.invulnerableTime = 0;
        k.hurt(p.damageSources().playerAttack(p), 1e6f);
    }

    /** Whether the player was sent this translatable line on the action bar (an overlay message), not in chat. */
    static boolean receivedOnActionBar(ServerPlayer p, String key) {
        if (!(p.connection.getConnection().channel() instanceof EmbeddedChannel channel)) return false;
        for (Object o : channel.outboundMessages()) {
            if (o instanceof ClientboundSystemChatPacket chat && chat.overlay() && key(chat.content()).equals(key)) return true;
        }
        return false;
    }

    /** The translation key of a component (a refusal), or "" for a literal one. */
    static String key(@Nullable Component c) {
        return c != null && c.getContents() instanceof TranslatableContents t ? t.getKey() : "";
    }
}

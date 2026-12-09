package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.ascension.AscensionProgress;
import com.celestialascent.boss.ascension.AscensionSync;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.boss.ascension.TierSelections;
import com.celestialascent.boss.difficulty.BossReference;
import com.celestialascent.progress.Progress;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.Map;
import java.util.UUID;

/** Each player's tiers (B2a spec §2): the group rule, the migration from Progress, trophies once, the saves. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class AscensionProgressTests {
    private AscensionProgressTests() {}

    static final String PROGRESS = "b2a_progress";
    static final ResourceLocation FROST = ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "frost_titan");

    /** won' = max(won, min(won + 1, N)): the spec's min(own + 1, N + 1) on the unlocked tier. */
    @GameTest(template = CoreTests.FLOOR, batch = AscensionTierTests.PURE)
    public static void groupRuleTable(GameTestHelper h) {
        int[][] cases = { // {won before, tier of the win, won after}
                {0, 1, 1}, {0, 5, 1}, {1, 1, 1}, {1, 2, 2}, {2, 5, 3}, {3, 3, 3}, {3, 4, 4}, {4, 2, 4}, {4, 5, 5}, {5, 5, 5}};
        for (int[] c : cases) {
            CoreTests.eq(h, c[2], AscensionProgress.afterWin(c[0], c[1]), "won " + c[0] + ", a win at " + c[1]);
        }
        h.succeed();
    }

    /** The attachment's codec writes and reads every boss's tier and trophies. */
    @GameTest(template = CoreTests.FLOOR, batch = AscensionTierTests.PURE)
    public static void codecRoundTrip(GameTestHelper h) {
        ResourceLocation void_ = ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "void_sovereign");
        AscensionProgress p = new AscensionProgress(Map.of(FROST, new AscensionProgress.Entry(3, 0b1100), void_, new AscensionProgress.Entry(1, 0)));
        Tag tag = AscensionProgress.CODEC.encodeStart(NbtOps.INSTANCE, p).getOrThrow();
        AscensionProgress back = AscensionProgress.CODEC.parse(NbtOps.INSTANCE, tag).getOrThrow();
        CoreTests.eq(h, new AscensionProgress.Entry(3, 0b1100), back.entry(FROST), "frost");
        CoreTests.eq(h, new AscensionProgress.Entry(1, 0), back.entry(void_), "void");
        CoreTests.eq(h, AscensionProgress.Entry.NONE, back.entry(ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "sun_herald")), "none");
        h.succeed();
    }

    /** A block's selections: per player, default I, at most V, saved and loaded; tier I is not stored. */
    @GameTest(template = CoreTests.FLOOR, batch = AscensionTierTests.PURE)
    public static void selectionsSaveAndLoad(GameTestHelper h) {
        UUID a = UUID.randomUUID(), b = UUID.randomUUID(), c = UUID.randomUUID();
        TierSelections s = new TierSelections();
        CoreTests.eq(h, 1, s.get(a), "default tier I");
        s.set(a, 3);
        s.set(b, 9);
        s.set(c, 2);
        s.set(c, 1);
        CoreTests.eq(h, 3, s.get(a), "a's tier");
        CoreTests.eq(h, 5, s.get(b), "at most V");
        CoreTests.eq(h, 1, s.get(c), "set back to I");
        CompoundTag tag = new CompoundTag();
        s.save(tag);
        CoreTests.eq(h, 2, tag.getList(TierSelections.KEY, Tag.TAG_COMPOUND).size(), "tier I is not stored");
        TierSelections back = new TierSelections();
        back.load(tag);
        CoreTests.eq(h, 3, back.get(a), "a after a load");
        CoreTests.eq(h, 5, back.get(b), "b after a load");
        CoreTests.eq(h, 1, back.get(c), "c after a load");
        CompoundTag empty = new CompoundTag();
        new TierSelections().save(empty);
        h.assertFalse(empty.contains(TierSelections.KEY), "no selections: no tag");
        h.succeed();
    }

    /** An entry written before trophies existed ({highest: 2}) reads with none given. */
    @GameTest(template = CoreTests.FLOOR, batch = AscensionTierTests.PURE)
    public static void entryWithoutTrophiesDecodes(GameTestHelper h) {
        CompoundTag frost = new CompoundTag();
        frost.putInt("highest", 2);
        CompoundTag tag = new CompoundTag();
        tag.put(FROST.toString(), frost);
        AscensionProgress back = AscensionProgress.CODEC.parse(NbtOps.INSTANCE, tag).getOrThrow();
        CoreTests.eq(h, new AscensionProgress.Entry(2, 0), back.entry(FROST), "tier II won, no trophies");
        h.succeed();
    }

    @GameTest(template = CoreTests.FLOOR, batch = AscensionTierTests.PURE)
    public static void syncPayloadRoundTrip(GameTestHelper h) {
        AscensionSync m = new AscensionSync(Map.of(FROST, 3, ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "tide_titan"), 0));
        ByteBuf buf = Unpooled.buffer();
        AscensionSync.STREAM_CODEC.encode(buf, m);
        CoreTests.eq(h, m, AscensionSync.STREAM_CODEC.decode(buf), "round trip");
        CoreTests.eq(h, 0, buf.readableBytes(), "the decode reads the whole payload");
        buf.release();
        h.succeed();
    }

    /** Old saves: a kill in Progress counts as tier I won, so tier II is selectable at once; no kill: tier I only. */
    @GameTest(template = CoreTests.FLOOR, batch = PROGRESS)
    public static void aKillCountsAsTierOneWon(GameTestHelper h) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        CoreTests.eq(h, 0, AscensionProgress.highest(p, FROST), "never killed");
        CoreTests.eq(h, AscensionTier.I, AscensionProgress.unlocked(p, FROST), "only tier I");
        Progress.recordKill(p, FROST);
        CoreTests.eq(h, 1, AscensionProgress.highest(p, FROST), "a kill is tier I won");
        CoreTests.eq(h, AscensionTier.II, AscensionProgress.unlocked(p, FROST), "tier II selectable");
        CoreTests.eq(h, 1, AscensionProgress.wonByBoss(p).get(FROST), "the Codex's number");
        CoreTests.eq(h, BossReference.BOSSES.size(), AscensionProgress.wonByBoss(p).size(), "every boss of the ladder");
        CoreTests.removePlayers(h, p);
        h.succeed();
    }

    /** One player's wins under the group rule, and the trophies: each tier's once, none for tier I. */
    @GameTest(template = CoreTests.FLOOR, batch = PROGRESS)
    public static void winsAndTrophies(GameTestHelper h) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        AscensionProgress.set(p, FROST, 2);
        h.assertTrue(AscensionProgress.recordWin(p, FROST, AscensionTier.V), "a win at V raises a tier II winner");
        CoreTests.eq(h, 3, AscensionProgress.highest(p, FROST), "to tier III won (one step)");
        CoreTests.eq(h, AscensionTier.IV, AscensionProgress.unlocked(p, FROST), "tier IV selectable");
        h.assertFalse(AscensionProgress.recordWin(p, FROST, AscensionTier.II), "a win at II raises nothing");
        CoreTests.eq(h, 3, AscensionProgress.highest(p, FROST), "still III");
        h.assertTrue(AscensionProgress.claimTrophy(p, FROST, AscensionTier.III), "the first tier III trophy");
        h.assertFalse(AscensionProgress.claimTrophy(p, FROST, AscensionTier.III), "never a second");
        h.assertTrue(AscensionProgress.claimTrophy(p, FROST, AscensionTier.V), "tier V's is its own");
        h.assertFalse(AscensionProgress.claimTrophy(p, FROST, AscensionTier.I), "tier I has none");
        h.assertTrue(AscensionProgress.hasTrophy(p, FROST, AscensionTier.III), "recorded");
        CoreTests.eq(h, 3, AscensionProgress.highest(p, FROST), "trophies leave the tier alone");
        h.assertTrue(AscensionProgress.releaseTrophy(p, FROST, AscensionTier.III), "a claim released (its boss gone before the payout)");
        h.assertFalse(AscensionProgress.hasTrophy(p, FROST, AscensionTier.III), "released");
        h.assertTrue(AscensionProgress.hasTrophy(p, FROST, AscensionTier.V), "the other tier's claim kept");
        h.assertFalse(AscensionProgress.releaseTrophy(p, FROST, AscensionTier.II), "nothing to release where nothing was claimed");
        h.assertTrue(AscensionProgress.claimTrophy(p, FROST, AscensionTier.III), "the next first win claims it again");
        CoreTests.eq(h, 3, AscensionProgress.highest(p, FROST), "a release leaves the tier alone");
        AscensionProgress.set(p, FROST, 9);
        CoreTests.eq(h, 5, AscensionProgress.highest(p, FROST), "set clamps to V");
        CoreTests.eq(h, AscensionTier.V, AscensionProgress.unlocked(p, FROST), "nothing above V");
        CoreTests.removePlayers(h, p);
        h.succeed();
    }

    /** A stored tier out of range (a crafted or corrupt save) reads clamped: 99 as V won, -2 as none (no kill either). */
    @GameTest(template = CoreTests.FLOOR, batch = PROGRESS)
    public static void corruptTierReadsClamped(GameTestHelper h) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        p.setData(AscensionProgress.TYPE, new AscensionProgress(Map.of(FROST, new AscensionProgress.Entry(99, 0))));
        CoreTests.eq(h, 5, AscensionProgress.highest(p, FROST), "99 reads as tier V won");
        CoreTests.eq(h, AscensionTier.V, AscensionProgress.unlocked(p, FROST), "nothing above V");
        p.setData(AscensionProgress.TYPE, new AscensionProgress(Map.of(FROST, new AscensionProgress.Entry(-2, 0))));
        CoreTests.eq(h, 0, AscensionProgress.highest(p, FROST), "-2 reads as nothing won");
        CoreTests.eq(h, AscensionTier.I, AscensionProgress.unlocked(p, FROST), "only tier I");
        CoreTests.removePlayers(h, p);
        h.succeed();
    }
}

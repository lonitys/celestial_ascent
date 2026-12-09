package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.ascension.AscensionAltar;
import com.celestialascent.boss.ascension.AscensionItems;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.trial.ArenaKind;
import com.celestialascent.trial.Rush;
import com.celestialascent.trial.RushTerms;
import com.celestialascent.trial.RunArena;
import com.celestialascent.trial.RunTerms;
import com.celestialascent.trial.TrialRun;
import com.celestialascent.trial.TrialRuns;
import com.celestialascent.trial.TrialStart;
import com.celestialascent.trial.TrialTimings;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** B3a decisions D2, D5, D6: slots per arena kind; a start asks its kind's terms for the switch, its refusals, the roster and the price. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class RunStartTests {
    private RunStartTests() {}

    static final String START = "b3a_run_start";

    /** A Zenith run never blocks a colosseum slot, nor a colosseum run a Zenith slot; freeSlot() is the colosseum's. */
    @GameTest(template = CoreTests.FLOOR, batch = START)
    public static void slotsAreCountedPerKind(GameTestHelper h) {
        TrialRuns runs = TrialRuns.get(h.getLevel().getServer());
        int colosseum = runs.freeSlot(ArenaKind.COLOSSEUM);
        int zenith = runs.freeSlot(ArenaKind.ZENITH);
        CoreTests.eq(h, colosseum, runs.freeSlot(), "freeSlot() counts the colosseum's slots");
        TrialRun z = new TrialRun(UUID.randomUUID(), GlobalPos.of(TrialTestKit.NOWHERE, new BlockPos(-7, 0, 0)),
                new RunArena(ArenaKind.ZENITH, TrialTestKit.NOWHERE, colosseum, BlockPos.ZERO), TrialRun.Kind.ZENITH, null, AscensionTier.I,
                TrialTimings.FAST, UUID.randomUUID(), List.of(), List.of(), 0);
        h.assertTrue(runs.add(z), "the Zenith run is added");
        try { // the same tick: the flow never steps it
            CoreTests.eq(h, colosseum, runs.freeSlot(ArenaKind.COLOSSEUM), "a Zenith run at the colosseum's free slot leaves it free");
            h.assertTrue(runs.freeSlot(ArenaKind.ZENITH) != colosseum, "but holds that Zenith slot");
        } finally {
            runs.remove(z);
        }
        TrialRun c = new TrialRun(UUID.randomUUID(), GlobalPos.of(TrialTestKit.NOWHERE, new BlockPos(-8, 0, 0)), TrialTestKit.NOWHERE, zenith,
                BlockPos.ZERO, Rush.STARS, AscensionTier.I, TrialTimings.FAST, UUID.randomUUID(), List.of(), List.of(), 0);
        h.assertTrue(runs.add(c), "the colosseum run is added");
        try {
            CoreTests.eq(h, zenith, runs.freeSlot(ArenaKind.ZENITH), "a colosseum run at the Zenith's free slot leaves it free");
            h.assertTrue(runs.freeSlot(ArenaKind.COLOSSEUM) != zenith, "but holds that colosseum slot");
        } finally {
            runs.remove(c);
        }
        h.succeed();
    }

    /** A rush started through its terms (RushTerms) is B2b's: the colosseum, the rush, paid, the starter on the pad. */
    @GameTest(template = CoreTests.FLOOR, batch = START, timeoutTicks = 100)
    public static void rushStartsThroughItsTerms(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        GlobalPos altar = TrialTestKit.altar(h);
        ServerPlayer starter = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 5.5));
        TrialTestKit.unlock(starter, Rush.STARS, 0);
        TrialTestKit.seals(starter, 3);
        TrialRun run = TrialStart.tryStart(starter, altar, level, new RushTerms(Rush.STARS), AscensionTier.I,
                TrialTestKit.grid(TrialTestKit.K_RUSH_TERMS), TrialTimings.FAST);
        h.assertTrue(run != null, "the rush started");
        TrialTestKit.held(h, run);
        CoreTests.eq(h, TrialRun.Kind.RUSH, run.kind(), "a rush");
        CoreTests.eq(h, Rush.STARS, run.rush(), "its rush");
        CoreTests.eq(h, ArenaKind.COLOSSEUM, run.arena().kind(), "in a colosseum");
        CoreTests.eq(h, TrialTestKit.grid(TrialTestKit.K_RUSH_TERMS).centre(run.slot()), run.centre(), "at its slot's centre");
        CoreTests.eq(h, 0, AscensionAltar.seals(starter), "three seals paid");
        h.assertTrue(TrialSaveTests.same(List.of(new ItemStack(AscensionItems.SEAL.get(), 3)), run.paid()), "what was paid is kept");
        h.assertTrue(starter.position().distanceTo(run.arena().arrival(0)) < 0.01, "the starter on the first arrival spot");
        h.succeed();
    }

    /** The terms' switch comes first, their own refusal after the shared checks; a player the terms bar stays and is listed apart. */
    @GameTest(template = CoreTests.FLOOR, batch = START)
    public static void termsDecideTheirRefusalAndRoster(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        GlobalPos altar = TrialTestKit.altar(h);
        ServerPlayer starter = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 5.5));
        ServerPlayer barred = TrialTestKit.playerOnFloor(h, new Vec3(12.5, 2, 8.5));
        ServerPlayer friend = TrialTestKit.playerOnFloor(h, new Vec3(5.5, 2, 8.5));
        Stub off = new Stub(true, null, barred.getUUID());
        CoreTests.eq(h, "test.celestialascent.refuse.off", key(TrialStart.refusal(starter, altar, level, off, AscensionTier.I)),
                "the terms' switch, with their text prefix");
        Stub no = new Stub(false, Component.translatable("test.celestialascent.stub_no"), barred.getUUID());
        CoreTests.eq(h, "test.celestialascent.stub_no", key(TrialStart.refusal(starter, altar, level, no, AscensionTier.I)), "the terms' own refusal");
        CoreTests.eq(h, "test.celestialascent.refuse.dimension", key(TrialStart.refusal(starter, altar, null, no, AscensionTier.I)),
                "the shared checks before the terms' own");
        Stub yes = new Stub(false, null, barred.getUUID());
        h.assertTrue(TrialStart.refusal(starter, altar, level, yes, AscensionTier.I) == null, "no refusal");
        List<ServerPlayer> left = new ArrayList<>();
        List<ServerPlayer> going = TrialStart.whoGoes(starter, altar, yes, left);
        h.assertTrue(going.get(0) == starter, "the starter first");
        CoreTests.eq(h, Set.of(starter, friend), Set.copyOf(going), "the friend goes, the barred player stays");
        CoreTests.eq(h, List.of(barred), left, "the barred player is listed apart (to be told)");
        CoreTests.eq(h, Set.of(starter, friend, barred), Set.copyOf(TrialStart.whoGoes(starter, altar)), "without terms, everyone near goes (B2b)");
        h.succeed();
    }

    private static String key(@Nullable Component c) {
        return c != null && c.getContents() instanceof TranslatableContents t ? t.getKey() : String.valueOf(c);
    }

    /** Terms for the test: a rush of the Stars in a colosseum, switched off or not, refusing or not, barring one player. */
    private record Stub(boolean off, @Nullable Component no, UUID barred) implements RunTerms {
        @Override public TrialRun.Kind kind() { return TrialRun.Kind.RUSH; }
        @Override public Rush rush() { return Rush.STARS; }
        @Override public ArenaKind arenaKind() { return ArenaKind.COLOSSEUM; }
        @Override public String textPrefix() { return "test.celestialascent."; }
        @Override public @Nullable Component refusal(ServerPlayer starter, AscensionTier tier) { return no; }
        @Override public boolean mayGo(ServerPlayer p) { return !p.getUUID().equals(barred); }
        @Override public List<ItemStack> pay(ServerPlayer starter, AscensionTier tier) { return List.of(); }
    }
}

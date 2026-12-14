package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.abyss.Abyss;
import com.celestialascent.ascendant.Ascendant;
import com.celestialascent.boss.ascension.AscensionAltar;
import com.celestialascent.boss.ascension.AscensionItems;
import com.celestialascent.boss.ascension.AscensionProgress;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.core.ModConfig;
import com.celestialascent.core.station.StationBlockEntity;
import com.celestialascent.trial.ArenaKind;
import com.celestialascent.trial.TrialRun;
import com.celestialascent.trial.TrialRuns;
import com.celestialascent.trial.TrialStart;
import com.celestialascent.trial.TrialTimings;
import com.celestialascent.zenith.ZenithStart;
import com.celestialascent.zenith.ZenithTerms;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.Map;

/** B3a Task 7 (decision I): the start of an ascent at the Ascension Altar. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class ZenithStartTests {
    private ZenithStartTests() {}

    static final String START = "b3a_start";

    /** Every refusal of the Zenith's own terms, in order, takes nothing and starts nothing. */
    @GameTest(template = CoreTests.FLOOR, batch = START, timeoutTicks = 100)
    public static void refusalsTakeNothing(GameTestHelper h) {
        GlobalPos altar = TrialTestKit.ascensionAltar(h);
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 6.5));
        p.getInventory().add(new ItemStack(Ascendant.ZENITH_SIGIL.get(), 2));
        CoreTests.eq(h, "zenith.celestialascent.refuse.not_worthy",
                ZenithTestKit.key(TrialStart.refusal(p, altar, h.getLevel(), ZenithTerms.INSTANCE, AscensionTier.I)), "the Void Sovereign not beaten");
        com.celestialascent.progress.Progress.recordKill(p, ZenithTestKit.SOVEREIGN);
        CoreTests.eq(h, "zenith.celestialascent.refuse.tier",
                ZenithTestKit.key(TrialStart.refusal(p, altar, h.getLevel(), ZenithTerms.INSTANCE, AscensionTier.II)), "tier II not unlocked");
        AscensionProgress.recordWin(p, ZenithTestKit.KNIGHT, AscensionTier.I);
        CoreTests.eq(h, "zenith.celestialascent.refuse.missing",
                ZenithTestKit.key(TrialStart.refusal(p, altar, h.getLevel(), ZenithTerms.INSTANCE, AscensionTier.II)), "tier II's seal missing");
        p.getInventory().clearContent();
        CoreTests.eq(h, "zenith.celestialascent.refuse.sigil",
                ZenithTestKit.key(TrialStart.refusal(p, altar, h.getLevel(), ZenithTerms.INSTANCE, AscensionTier.I)), "no sigil");
        CoreTests.eq(h, "zenith.celestialascent.refuse.dimension",
                ZenithTestKit.key(TrialStart.refusal(p, altar, null, ZenithTerms.INSTANCE, AscensionTier.I)), "no Zenith level");
        p.getInventory().add(new ItemStack(Ascendant.ZENITH_SIGIL.get(), 1));
        CoreTests.eq(h, null, ZenithTestKit.start(h, TrialTestKit.K_Z_REFUSALS, p, altar, AscensionTier.II), "a refused start starts nothing");
        CoreTests.eq(h, 1, ZenithTestKit.sigils(p), "and takes nothing");
        CoreTests.eq(h, null, TrialRuns.get(h.getLevel().getServer()).runOf(p.getUUID()), "no run holds the player");
        CoreTests.removePlayers(h, p);
        h.succeed();
    }

    /** The starter and those near who beat the Void Sovereign go up; the others are told why and stay. */
    @GameTest(template = CoreTests.FLOOR, batch = START, timeoutTicks = 100)
    public static void whoGoesUp(GameTestHelper h) {
        GlobalPos altar = TrialTestKit.ascensionAltar(h);
        ServerPlayer starter = ZenithTestKit.worthy(h, new Vec3(8.5, 2, 6.5), 1);
        ServerPlayer friend = ZenithTestKit.worthy(h, new Vec3(6.5, 2, 8.5), 0);
        ServerPlayer stranger = TrialTestKit.playerOnFloor(h, new Vec3(10.5, 2, 8.5));
        Vec3 strangerAt = stranger.position();
        TrialRun run = ZenithTestKit.start(h, TrialTestKit.K_Z_ROSTER, starter, altar, AscensionTier.I);
        h.assertTrue(run != null, "the ascent starts");
        CoreTests.eq(h, List.of(starter.getUUID(), friend.getUUID()), List.copyOf(run.roster()), "the starter and the friend go");
        h.assertTrue(run.arena().inside(friend.position()), "the friend stands in the Zenith's arena");
        CoreTests.eq(h, strangerAt, stranger.position(), "the stranger stays");
        h.assertTrue(Bosses2Tests.received(stranger, "zenith.celestialascent.refuse.left_out"), "and is told why");
        CoreTests.removePlayers(h, starter, friend, stranger);
        h.succeed();
    }

    /** One sigil and the tier's cost are taken and kept for a refund; the run is a ZENITH run in a Zenith arena. */
    @GameTest(template = CoreTests.FLOOR, batch = START, timeoutTicks = 100)
    public static void sigilAndTierCostArePaidAndKept(GameTestHelper h) {
        GlobalPos altar = TrialTestKit.ascensionAltar(h);
        ServerPlayer p = ZenithTestKit.worthy(h, new Vec3(8.5, 2, 6.5), 2);
        AscensionProgress.recordWin(p, ZenithTestKit.KNIGHT, AscensionTier.I);
        p.getInventory().add(new ItemStack(AscensionItems.SEAL.get(), 1));
        TrialRun run = ZenithTestKit.start(h, TrialTestKit.K_Z_PAYMENT, p, altar, AscensionTier.II);
        h.assertTrue(run != null, "the ascent starts at tier II");
        CoreTests.eq(h, TrialRun.Kind.ZENITH, run.kind(), "a ZENITH run");
        CoreTests.eq(h, ArenaKind.ZENITH, run.arena().kind(), "in a Zenith arena");
        CoreTests.eq(h, null, run.rush(), "no rush");
        CoreTests.eq(h, AscensionTier.II, run.tier(), "at tier II");
        CoreTests.eq(h, 1, ZenithTestKit.sigils(p), "one sigil used");
        CoreTests.eq(h, 0, AscensionAltar.seals(p), "the seal paid");
        CoreTests.eq(h, 2, run.paid().size(), "both kept for a refund");
        h.assertTrue(run.paid().stream().anyMatch(s -> s.is(Ascendant.ZENITH_SIGIL.get()) && s.getCount() == 1), "the sigil kept");
        h.assertTrue(run.paid().stream().anyMatch(s -> s.is(AscensionItems.SEAL.get()) && s.getCount() == 1), "the seal kept");
        CoreTests.removePlayers(h, p);
        h.succeed();
    }

    /** The tier chosen at the altar (its TierSelections) is the run's tier: the altar path reads the Holder. */
    @GameTest(template = CoreTests.FLOOR, batch = START, timeoutTicks = 100)
    public static void theAltarsChosenTierStartsTheRun(GameTestHelper h) {
        GlobalPos altar = TrialTestKit.ascensionAltar(h);
        ServerPlayer p = ZenithTestKit.worthy(h, new Vec3(8.5, 2, 6.5), 1);
        AscensionProgress.recordWin(p, ZenithTestKit.KNIGHT, AscensionTier.I);
        p.getInventory().add(new ItemStack(AscensionItems.SEAL.get(), 1));
        ((AscensionAltar.Holder) h.getLevel().getBlockEntity(altar.pos())).tierSelections().set(p.getUUID(), 2);
        TrialRun run = ZenithStart.startAtAltar(p, altar.pos(), h.getLevel(), TrialTestKit.grid(TrialTestKit.K_Z_ALTAR_TIER), TrialTimings.ZENITH_FAST);
        if (run != null) TrialTestKit.held(h, run);
        h.assertTrue(run != null, "the ascent starts through the altar path");
        CoreTests.eq(h, AscensionTier.II, run.tier(), "at the tier chosen at the altar");
        CoreTests.eq(h, 0, AscensionAltar.seals(p), "its seal paid");
        CoreTests.removePlayers(h, p);
        h.succeed();
    }

    /** A tier with splitters takes the knight's splitters too, exactly the tier's number; the sigil, seals and the extra splitter stay right. */
    @GameTest(template = CoreTests.FLOOR, batch = START, timeoutTicks = 100)
    public static void aTierWithSplittersTakesThem(GameTestHelper h) {
        GlobalPos altar = TrialTestKit.ascensionAltar(h);
        ServerPlayer p = ZenithTestKit.worthy(h, new Vec3(8.5, 2, 6.5), 1);
        AscensionTier tier = AscensionTier.III; // the first tier with splitters (III 1, IV 2, V 3)
        h.assertTrue(tier.splitters() >= 1, "tier III costs splitters");
        AscensionProgress.set(p, ZenithTestKit.KNIGHT, tier.number - 1);
        p.getInventory().add(new ItemStack(AscensionItems.SEAL.get(), tier.seals() + 1));
        p.getInventory().add(AscensionItems.splitter(ZenithTestKit.KNIGHT, tier.splitters() + 1));
        TrialRun run = ZenithTestKit.start(h, TrialTestKit.K_Z_SPLITTERS, p, altar, tier);
        h.assertTrue(run != null, "the ascent starts at tier III");
        CoreTests.eq(h, tier, run.tier(), "at tier III");
        CoreTests.eq(h, 0, ZenithTestKit.sigils(p), "the sigil gone");
        CoreTests.eq(h, 1, AscensionAltar.seals(p), "exactly the tier's seals gone");
        CoreTests.eq(h, 1, AscensionAltar.splitters(p, ZenithTestKit.KNIGHT), "exactly the tier's splitters gone, the extra one stays");
        int paidSplitters = run.paid().stream().filter(s -> s.is(AscensionItems.SPLITTER.get())).mapToInt(ItemStack::getCount).sum();
        CoreTests.eq(h, tier.splitters(), paidSplitters, "the splitters kept for a refund");
        CoreTests.removePlayers(h, p);
        h.succeed();
    }

    /** With tiers off an ascent is at tier I and costs the sigil only. */
    @GameTest(template = CoreTests.FLOOR, batch = START, timeoutTicks = 100)
    public static void tiersOffStartsAtTierOne(GameTestHelper h) {
        GlobalPos altar = TrialTestKit.ascensionAltar(h);
        ServerPlayer p = ZenithTestKit.worthy(h, new Vec3(8.5, 2, 6.5), 1);
        AscensionProgress.recordWin(p, ZenithTestKit.KNIGHT, AscensionTier.II);
        p.getInventory().add(new ItemStack(AscensionItems.SEAL.get(), 3));
        TrialRun run;
        boolean before = ModConfig.ASCENSION_ENABLED.get();
        try {
            ModConfig.ASCENSION_ENABLED.set(false);
            run = ZenithTestKit.start(h, TrialTestKit.K_Z_TIERS_OFF, p, altar, AscensionTier.III);
        } finally {
            ModConfig.ASCENSION_ENABLED.set(before);
        }
        h.assertTrue(run != null, "the ascent starts");
        CoreTests.eq(h, AscensionTier.I, run.tier(), "tiers off: tier I");
        CoreTests.eq(h, 3, AscensionAltar.seals(p), "no seal taken");
        CoreTests.eq(h, 0, ZenithTestKit.sigils(p), "the sigil taken");
        CoreTests.removePlayers(h, p);
        h.succeed();
    }

    /**
     * The Zenith's terms: their kind, arena and texts (every refusal under its prefix in both languages); not gated by the
     * Trial's switch; creative passes without a sigil and pays nothing.
     */
    @GameTest(template = CoreTests.FLOOR, batch = START)
    public static void zenithTermsAndCreative(GameTestHelper h) {
        ZenithTerms t = ZenithTerms.INSTANCE;
        CoreTests.eq(h, TrialRun.Kind.ZENITH, t.kind(), "a ZENITH run");
        CoreTests.eq(h, null, t.rush(), "no rush");
        CoreTests.eq(h, ArenaKind.ZENITH, t.arenaKind(), "the throne");
        CoreTests.eq(h, "zenith.celestialascent.", t.textPrefix(), "its own texts");
        // TrialStart.refusal builds <prefix>refuse.<why> for the shared checks too (Task 7 amendment): each key, the shared
        // checks' and the Zenith's own, is in both languages.
        Map<String, String> en = GuideTests.langFile("en_us"), de = GuideTests.langFile("de_de");
        for (String why : List.of("off", "dead_or_spectating", "dimension", "away", "running", "in_run", "full", "arena",
                "not_worthy", "left_out", "tier", "sigil", "missing")) {
            String key = t.textPrefix() + "refuse." + why;
            h.assertTrue(en.containsKey(key), "the English text of " + key);
            h.assertTrue(de.containsKey(key), "the German text of " + key);
        }
        h.assertFalse(t.off(), "the Trial's switch does not gate the Zenith (decision D6)");
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 6.5));
        h.assertFalse(t.mayGo(p), "a player who has not beaten the Void Sovereign may not go");
        com.celestialascent.progress.Progress.recordKill(p, ZenithTestKit.SOVEREIGN);
        h.assertTrue(t.mayGo(p), "one who has may");
        p.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
        CoreTests.eq(h, null, t.refusal(p, AscensionTier.I), "creative needs no sigil");
        CoreTests.eq(h, List.of(), t.pay(p, AscensionTier.I), "and pays nothing");
        CoreTests.removePlayers(h, p);
        h.succeed();
    }

    /** The altar is the knight's summoning block: its entity keeps tier choices and its items, and an old save loads. */
    @GameTest(template = CoreTests.FLOOR, batch = START)
    public static void altarIsASummoningBlock(GameTestHelper h) {
        h.assertTrue(Abyss.ASCENSION_ALTAR.get() instanceof AscensionAltar.SummoningBlock, "a summoning block");
        GlobalPos altar = TrialTestKit.ascensionAltar(h);
        BlockState state = h.getLevel().getBlockState(altar.pos());
        CoreTests.eq(h, ZenithTestKit.KNIGHT, ((AscensionAltar.SummoningBlock) state.getBlock()).ascensionBoss(state), "for the First Ascendant");
        StationBlockEntity be = (StationBlockEntity) h.getLevel().getBlockEntity(altar.pos());
        h.assertTrue(be instanceof AscensionAltar.Holder, "its entity keeps the players' tiers");
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 6.5));
        ((AscensionAltar.Holder) be).tierSelections().set(p.getUUID(), 3);
        be.items.setItem(0, new ItemStack(Ascendant.ZENITH_SIGIL.get()));
        CompoundTag tag = be.saveWithoutMetadata(h.getLevel().registryAccess());
        be.items.removeAllItems(); // nothing for the altar to drop when the test's floor is cleared
        StationBlockEntity fresh = new StationBlockEntity(altar.pos(), state);
        fresh.loadWithComponents(tag, h.getLevel().registryAccess());
        CoreTests.eq(h, 3, ((AscensionAltar.Holder) fresh).tierSelections().get(p.getUUID()), "the choice saved");
        h.assertTrue(fresh.items.getItem(0).is(Ascendant.ZENITH_SIGIL.get()), "the items saved");
        CompoundTag old = tag.copy();
        old.remove(com.celestialascent.boss.ascension.TierSelections.KEY);
        StationBlockEntity before = new StationBlockEntity(altar.pos(), state);
        before.loadWithComponents(old, h.getLevel().registryAccess());
        CoreTests.eq(h, 1, ((AscensionAltar.Holder) before).tierSelections().get(p.getUUID()), "an old save loads with no choice (tier I)");
        h.assertTrue(before.items.getItem(0).is(Ascendant.ZENITH_SIGIL.get()), "and its items");
        CoreTests.removePlayers(h, p);
        h.succeed();
    }

    /** A right-click with a sigil in the main hand goes to the start (here refused: no Zenith level in tests); without one, the station opens. */
    @GameTest(template = CoreTests.FLOOR, batch = START)
    public static void altarHandsTheSigilToTheStart(GameTestHelper h) {
        GlobalPos altar = TrialTestKit.ascensionAltar(h);
        BlockPos abs = altar.pos();
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(abs), Direction.UP, abs, false);
        ServerPlayer p = ZenithTestKit.worthy(h, new Vec3(8.5, 2, 6.5), 0);
        ItemStack sigil = new ItemStack(Ascendant.ZENITH_SIGIL.get());
        p.setItemInHand(InteractionHand.MAIN_HAND, sigil);
        BlockState state = h.getLevel().getBlockState(abs);
        ItemInteractionResult r = state.useItemOn(sigil, h.getLevel(), p, InteractionHand.MAIN_HAND, hit);
        h.assertTrue(r.consumesAction(), "the sigil's click is the altar's");
        h.assertTrue(Bosses2Tests.received(p, "zenith.celestialascent.refuse.dimension"), "the start answered (no Zenith level in tests)");
        CoreTests.eq(h, 1, p.getMainHandItem().getCount(), "nothing taken");
        ItemStack other = new ItemStack(net.minecraft.world.item.Items.STICK);
        p.setItemInHand(InteractionHand.MAIN_HAND, other);
        CoreTests.eq(h, ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION,
                state.useItemOn(other, h.getLevel(), p, InteractionHand.MAIN_HAND, hit), "anything else: the station as before");
        CoreTests.removePlayers(h, p);
        h.succeed();
    }
}

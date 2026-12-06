package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.abyss.Abyss;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.ascension.AscensionAltar;
import com.celestialascent.boss.ascension.AscensionItems;
import com.celestialascent.boss.ascension.AscensionProgress;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.boss.ascension.TierSelections;
import com.celestialascent.core.FacingBlock;
import com.celestialascent.core.ModConfig;
import com.celestialascent.progress.Progress;
import com.celestialascent.empire.Empire;
import com.celestialascent.empire.EnderColossus;
import com.celestialascent.empire.PylonBlock;
import com.celestialascent.empire.SentinelConstruct;
import com.celestialascent.empire.ThroneBlockEntity;
import com.celestialascent.stars.AstralSeraph;
import com.celestialascent.stars.Stars;
import com.celestialascent.titans.AltarBlock;
import com.celestialascent.titans.Element;
import com.celestialascent.titans.FrostTitan;
import com.celestialascent.titans.Titans;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** Choosing a tier at the summoning blocks (B2a spec §2): cycling, the sneak listener, costs, refusal, the hand-off. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class AscensionAltarTests {
    private AscensionAltarTests() {}

    static final String ALTAR = "b2a_altar";
    static final ResourceLocation FROST = AscensionProgressTests.FROST;

    static BlockHitResult hit(BlockPos abs) {
        return new BlockHitResult(Vec3.atCenterOf(abs).add(0, 0.5, 0), Direction.UP, abs, false);
    }

    /**
     * Waits for the boss a summon brings (its summon comes 60 to 80 ticks after the click), discards every one found, then
     * a tick later checks that it was exactly one, runs {@code checks} on it and succeeds. Every check of a summon test runs
     * here, after the boss exists and is gone: a check failing earlier would leave the scheduled boss to arrive after the
     * failed test's cleanup swept its ground, and a second boss (a bug) is discarded before its count fails. The tick
     * between: what the summon's tick sent a player (the pylon's refusal) is flushed to their connection only at the end of
     * that tick, after the tests ran (the server suspends flushing while it ticks).
     */
    static <T extends CelestialBoss> void afterTheBoss(GameTestHelper h, Class<T> type, AABB where, String came, Consumer<T> checks) {
        List<T> found = new ArrayList<>();
        h.startSequence()
                .thenWaitUntil(() -> h.assertFalse(h.getLevel().getEntitiesOfClass(type, where).isEmpty(), came))
                .thenExecute(() -> {
                    found.addAll(h.getLevel().getEntitiesOfClass(type, where));
                    for (T boss : found) boss.discard();
                })
                .thenIdle(1)
                .thenExecute(() -> {
                    CoreTests.eq(h, 1, found.size(), came + ": exactly one");
                    checks.accept(found.get(0));
                })
                .thenSucceed();
    }

    /** The translation keys in a component: its own, its arguments' and its siblings', depth first. */
    static List<String> keys(Component c) {
        List<String> out = new ArrayList<>();
        if (c.getContents() instanceof TranslatableContents t) {
            out.add(t.getKey());
            for (Object a : t.getArgs()) if (a instanceof Component arg) out.addAll(keys(arg));
        }
        for (Component s : c.getSiblings()) out.addAll(keys(s));
        return out;
    }

    /** I to the highest unlocked and round again; per player; a stored tier above what is unlocked counts as that. */
    @GameTest(template = CoreTests.FLOOR, batch = ALTAR)
    public static void cycleThroughTheUnlockedTiers(GameTestHelper h) {
        ServerPlayer a = h.makeMockServerPlayerInLevel(), b = h.makeMockServerPlayerInLevel();
        TierSelections sel = new TierSelections();
        CoreTests.eq(h, AscensionTier.I, AscensionAltar.cycle(sel, a, FROST), "never killed: only tier I");
        AscensionProgress.set(a, FROST, 2); // tier III unlocked
        CoreTests.eq(h, AscensionTier.II, AscensionAltar.cycle(sel, a, FROST), "II");
        CoreTests.eq(h, AscensionTier.III, AscensionAltar.cycle(sel, a, FROST), "III");
        CoreTests.eq(h, AscensionTier.I, AscensionAltar.cycle(sel, a, FROST), "round to I");
        CoreTests.eq(h, AscensionTier.II, AscensionAltar.cycle(sel, a, FROST), "II again");
        CoreTests.eq(h, AscensionTier.I, AscensionAltar.selected(sel, b, FROST), "another player's own: I");
        sel.set(a.getUUID(), 5);
        CoreTests.eq(h, AscensionTier.III, AscensionAltar.selected(sel, a, FROST), "clamped to what is unlocked");
        CoreTests.eq(h, 1, AscensionAltar.next(5, 3), "next after the top is I");
        CoreTests.removePlayers(h, a, b);
        h.succeed();
    }

    /** The cost check and payment: a seal from II on, the boss's own splitters from III on, nothing taken in creative. */
    @GameTest(template = CoreTests.FLOOR, batch = ALTAR)
    public static void costsArePaidOrRefused(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(3.5, 2, 3.5));
        ResourceLocation tide = ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "tide_titan");
        h.assertTrue(AscensionAltar.canPay(p, FROST, AscensionTier.I), "tier I is free");
        h.assertFalse(AscensionAltar.canPay(p, FROST, AscensionTier.II), "no seal");
        p.getInventory().add(new ItemStack(AscensionItems.SEAL.get(), 2));
        p.getInventory().add(AscensionItems.splitter(tide, 3));
        h.assertTrue(AscensionAltar.canPay(p, FROST, AscensionTier.II), "a seal is enough for II");
        h.assertFalse(AscensionAltar.canPay(p, FROST, AscensionTier.III), "another boss's splitters don't count");
        p.getInventory().add(AscensionItems.splitter(FROST, 2));
        h.assertTrue(AscensionAltar.canPay(p, FROST, AscensionTier.IV), "a seal and two of its splitters for IV");
        h.assertFalse(AscensionAltar.canPay(p, FROST, AscensionTier.V), "not three");
        CoreTests.eq(h, AscensionTier.IV, AscensionAltar.payFor(p, AscensionTier.IV, FROST), "paid");
        CoreTests.eq(h, 1, AscensionAltar.seals(p), "one seal taken");
        CoreTests.eq(h, 0, AscensionAltar.splitters(p, FROST), "two splitters taken");
        CoreTests.eq(h, 3, AscensionAltar.splitters(p, tide), "the other boss's kept");
        h.assertTrue(AscensionAltar.payFor(p, AscensionTier.III, FROST) == null, "refused without its splitter");
        CoreTests.eq(h, 1, AscensionAltar.seals(p), "nothing taken on a refusal");
        p.getAbilities().instabuild = true;
        CoreTests.eq(h, AscensionTier.V, AscensionAltar.payFor(p, AscensionTier.V, FROST), "creative pays nothing");
        CoreTests.eq(h, 1, AscensionAltar.seals(p), "still one seal");
        CoreTests.removePlayers(h, p);
        h.succeed();
    }

    /**
     * Sneak + right-click on a shrine altar cycles (and keeps the block's own use from running), with an empty hand too; the
     * selection is saved; a block in hand is sneak-placed instead; a spectator changes nothing.
     */
    @GameTest(template = CoreTests.FLOOR, batch = "b2a_altar_sneak")
    public static void sneakRightClickCyclesAndIsSaved(GameTestHelper h) {
        BlockPos rel = new BlockPos(8, 2, 8), abs = h.absolutePos(rel);
        h.setBlock(rel, Titans.ALTARS.get(Element.FROST).get());
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 5.5));
        AscensionProgress.set(p, FROST, 1); // tier II unlocked
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Titans.SIGILS.get(Element.FROST).get()));
        p.setShiftKeyDown(true);
        PlayerInteractEvent.RightClickBlock e = NeoForge.EVENT_BUS.post(new PlayerInteractEvent.RightClickBlock(p, InteractionHand.MAIN_HAND, abs, hit(abs)));
        h.assertTrue(e.isCanceled(), "the sneak click is the tier's, not the altar's");
        AltarBlock.AltarBlockEntity be = (AltarBlock.AltarBlockEntity) h.getLevel().getBlockEntity(abs);
        CoreTests.eq(h, 2, be.tierSelections().get(p.getUUID()), "tier II selected");
        CoreTests.eq(h, 1, p.getMainHandItem().getCount(), "the sigil is not offered");
        p.setShiftKeyDown(false);
        PlayerInteractEvent.RightClickBlock plain = NeoForge.EVENT_BUS.post(new PlayerInteractEvent.RightClickBlock(p, InteractionHand.MAIN_HAND, abs, hit(abs)));
        h.assertFalse(plain.isCanceled(), "a plain click is the altar's own");
        CompoundTag tag = be.saveWithoutMetadata(h.getLevel().registryAccess());
        AltarBlock.AltarBlockEntity back = new AltarBlock.AltarBlockEntity(abs, h.getLevel().getBlockState(abs));
        back.loadWithComponents(tag, h.getLevel().registryAccess());
        CoreTests.eq(h, 2, back.tierSelections().get(p.getUUID()), "the selection survives a save");
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(net.minecraft.world.level.block.Blocks.STONE));
        p.setShiftKeyDown(true);
        PlayerInteractEvent.RightClickBlock build = NeoForge.EVENT_BUS.post(new PlayerInteractEvent.RightClickBlock(p, InteractionHand.MAIN_HAND, abs, hit(abs)));
        h.assertFalse(build.isCanceled(), "a block in hand is sneak-placed, not a tier click");
        CoreTests.eq(h, 2, be.tierSelections().get(p.getUUID()), "a sneak-place leaves the selection");
        p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        p.setGameMode(net.minecraft.world.level.GameType.SPECTATOR);
        PlayerInteractEvent.RightClickBlock look = NeoForge.EVENT_BUS.post(new PlayerInteractEvent.RightClickBlock(p, InteractionHand.MAIN_HAND, abs, hit(abs)));
        h.assertFalse(look.isCanceled(), "a spectator only looks");
        CoreTests.eq(h, 2, be.tierSelections().get(p.getUUID()), "a spectator leaves the selection");
        p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        PlayerInteractEvent.RightClickBlock bare = NeoForge.EVENT_BUS.post(new PlayerInteractEvent.RightClickBlock(p, InteractionHand.MAIN_HAND, abs, hit(abs)));
        h.assertTrue(bare.isCanceled(), "an empty hand cycles too");
        CoreTests.eq(h, 1, be.tierSelections().get(p.getUUID()), "round to I after II");
        p.setShiftKeyDown(false);
        h.setBlock(rel, net.minecraft.world.level.block.Blocks.AIR);
        CoreTests.removePlayers(h, p);
        h.succeed();
    }

    /** A shrine altar refuses a tier III summon without its splitter: no titan, the sigil and the seal kept. */
    @GameTest(template = CoreTests.FLOOR, batch = "b2a_altar_refuse", timeoutTicks = 120)
    public static void summonRefusedWithoutTheCost(GameTestHelper h) {
        BlockPos rel = new BlockPos(8, 2, 4), abs = h.absolutePos(rel);
        h.setBlock(rel, Titans.ALTARS.get(Element.FROST).get());
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 1.5));
        AscensionProgress.set(p, FROST, 2);
        AltarBlock.AltarBlockEntity be = (AltarBlock.AltarBlockEntity) h.getLevel().getBlockEntity(abs);
        be.tierSelections().set(p.getUUID(), 3);
        ItemStack sigil = new ItemStack(Titans.SIGILS.get(Element.FROST).get());
        p.setItemInHand(InteractionHand.MAIN_HAND, sigil);
        p.getInventory().add(new ItemStack(AscensionItems.SEAL.get()));
        BlockState state = h.getLevel().getBlockState(abs);
        ItemInteractionResult answer = state.useItemOn(sigil, h.getLevel(), p, InteractionHand.MAIN_HAND, hit(abs));
        int sigils = p.getMainHandItem().getCount(), seals = AscensionAltar.seals(p);
        h.runAfterDelay(80, () -> { // past the ritual's 60 ticks: a titan summoned in spite of the refusal is here now
            List<FrostTitan> titans = h.getLevel().getEntitiesOfClass(FrostTitan.class, new AABB(abs).inflate(32));
            for (FrostTitan t : titans) t.discard(); // before any check: a failed check leaves no titan behind
            h.setBlock(rel, net.minecraft.world.level.block.Blocks.AIR);
            CoreTests.eq(h, ItemInteractionResult.CONSUME, answer, "answered");
            CoreTests.eq(h, 1, sigils, "the sigil kept");
            CoreTests.eq(h, 1, seals, "the seal kept");
            h.assertTrue(titans.isEmpty(), "no titan came");
            CoreTests.removePlayers(h, p);
            h.succeed();
        });
    }

    /** A paid tier III summon at a shrine altar: the seal and the titan's splitter taken, the titan comes at tier III. */
    @GameTest(template = CoreTests.FLOOR, batch = "b2a_altar_summon", timeoutTicks = 160)
    public static void titanAltarSummonsAtTheSelectedTier(GameTestHelper h) {
        BlockPos rel = new BlockPos(8, 2, 4), abs = h.absolutePos(rel);
        h.setBlock(rel, Titans.ALTARS.get(Element.FROST).get());
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 1.5));
        AscensionProgress.set(p, FROST, 2);
        AltarBlock.AltarBlockEntity be = (AltarBlock.AltarBlockEntity) h.getLevel().getBlockEntity(abs);
        be.tierSelections().set(p.getUUID(), 3);
        ItemStack sigil = new ItemStack(Titans.SIGILS.get(Element.FROST).get());
        p.setItemInHand(InteractionHand.MAIN_HAND, sigil);
        p.getInventory().add(new ItemStack(AscensionItems.SEAL.get()));
        p.getInventory().add(AscensionItems.splitter(FROST, 1));
        h.getLevel().getBlockState(abs).useItemOn(sigil, h.getLevel(), p, InteractionHand.MAIN_HAND, hit(abs));
        int seals = AscensionAltar.seals(p), splitters = AscensionAltar.splitters(p, FROST), sigils = p.getMainHandItem().getCount();
        boolean confirmed = Bosses2Tests.received(p, "ascension.celestialascent.paid");
        afterTheBoss(h, FrostTitan.class, new AABB(abs).inflate(32), "the titan came", titan -> {
            h.setBlock(rel, net.minecraft.world.level.block.Blocks.AIR);
            CoreTests.eq(h, 0, seals, "the seal taken");
            CoreTests.eq(h, 0, splitters, "the splitter taken");
            CoreTests.eq(h, 0, sigils, "the sigil offered");
            h.assertTrue(confirmed, "the paid tier is confirmed on the action bar");
            CoreTests.eq(h, AscensionTier.III, titan.ascensionTier(), "at tier III");
            CoreTests.removePlayers(h, p);
        });
    }

    static final String SUMMON_OFF = "b2a_altar_summon_off";

    /**
     * With tiers off ({@code ascension.enabled = false}) a summon is the normal fight: a player who selected tier III at a
     * shrine altar, with a seal and a splitter to pay it, gets a tier I titan for the sigil alone, and the choice stays.
     */
    @GameTest(template = CoreTests.FLOOR, batch = SUMMON_OFF, timeoutTicks = 160)
    public static void summonWithTiersOffIsTierOne(GameTestHelper h) {
        BlockPos rel = new BlockPos(8, 2, 4), abs = h.absolutePos(rel);
        h.setBlock(rel, Titans.ALTARS.get(Element.FROST).get());
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 1.5));
        AscensionProgress.set(p, FROST, 2); // tier III unlocked
        AltarBlock.AltarBlockEntity be = (AltarBlock.AltarBlockEntity) h.getLevel().getBlockEntity(abs);
        be.tierSelections().set(p.getUUID(), 3);
        ItemStack sigil = new ItemStack(Titans.SIGILS.get(Element.FROST).get());
        p.setItemInHand(InteractionHand.MAIN_HAND, sigil);
        p.getInventory().add(new ItemStack(AscensionItems.SEAL.get()));
        p.getInventory().add(AscensionItems.splitter(FROST, 1));
        try {
            ModConfig.ASCENSION_ENABLED.set(false);
            h.getLevel().getBlockState(abs).useItemOn(sigil, h.getLevel(), p, InteractionHand.MAIN_HAND, hit(abs));
        } finally {
            AscensionWiringTests.restoreConfig(h.getLevel()); // the tier is fixed at the click: the titan brings it
        }
        int seals = AscensionAltar.seals(p), splitters = AscensionAltar.splitters(p, FROST), sigils = p.getMainHandItem().getCount();
        boolean confirmed = Bosses2Tests.received(p, "ascension.celestialascent.paid");
        afterTheBoss(h, FrostTitan.class, new AABB(abs).inflate(32), "the titan came", titan -> {
            h.setBlock(rel, net.minecraft.world.level.block.Blocks.AIR);
            CoreTests.eq(h, AscensionTier.I, titan.ascensionTier(), "tiers off: the titan comes at tier I");
            CoreTests.eq(h, 1, seals, "no seal taken");
            CoreTests.eq(h, 1, splitters, "no splitter taken");
            CoreTests.eq(h, 0, sigils, "the sigil offered, as for any summon");
            h.assertFalse(confirmed, "no paid tier confirmed");
            CoreTests.eq(h, 3, be.tierSelections().get(p.getUUID()), "the choice kept for when tiers are back");
            CoreTests.removePlayers(h, p);
        });
    }

    @AfterBatch(batch = SUMMON_OFF)
    public static void restoreConfigAfterSummonOff(net.minecraft.server.level.ServerLevel level) {
        AscensionWiringTests.restoreConfig(level);
    }

    /** A celestial altar (a SummonAltarBlock) hands its tier over too: the Seraph at tier II for a seal and its Stardust. */
    @GameTest(template = CoreTests.FLOOR, batch = "b2a_altar_stars", timeoutTicks = 160)
    public static void celestialAltarSummonsAtTheSelectedTier(GameTestHelper h) {
        BlockPos rel = new BlockPos(8, 2, 3), abs = h.absolutePos(rel);
        h.setBlock(rel, Stars.SERAPH_ALTAR.get());
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 1.5));
        ResourceLocation seraph = ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "astral_seraph");
        AscensionProgress.set(p, seraph, 1);
        ItemStack dust = new ItemStack(Stars.STARDUST.get(), 16);
        p.setItemInHand(InteractionHand.MAIN_HAND, dust);
        p.getInventory().add(new ItemStack(AscensionItems.SEAL.get()));
        p.setShiftKeyDown(true);
        NeoForge.EVENT_BUS.post(new PlayerInteractEvent.RightClickBlock(p, InteractionHand.MAIN_HAND, abs, hit(abs)));
        p.setShiftKeyDown(false);
        h.getLevel().getBlockState(abs).useItemOn(dust, h.getLevel(), p, InteractionHand.MAIN_HAND, hit(abs));
        int seals = AscensionAltar.seals(p), dustLeft = p.getMainHandItem().getCount();
        afterTheBoss(h, AstralSeraph.class, new AABB(abs).inflate(32), "the Seraph came", boss -> {
            h.setBlock(rel, net.minecraft.world.level.block.Blocks.AIR);
            CoreTests.eq(h, 0, seals, "the seal taken");
            CoreTests.eq(h, 0, dustLeft, "the Stardust offered");
            CoreTests.eq(h, AscensionTier.II, boss.ascensionTier(), "at tier II");
            CoreTests.removePlayers(h, p);
        });
    }

    /**
     * The throne gets its block entity (one placed before B2a, with none saved, on first use), cycles, refuses tier II
     * without a seal (the heart kept), and wakes the Colossus at the selected tier for a seal and its heart.
     */
    @GameTest(template = CoreTests.FLOOR, batch = "b2a_altar_throne", timeoutTicks = 160)
    public static void throneSummonsAtTheSelectedTier(GameTestHelper h) {
        BlockPos rel = new BlockPos(8, 2, 3), abs = h.absolutePos(rel);
        h.setBlock(rel, Empire.THRONE.get().defaultBlockState().setValue(FacingBlock.FACING, Direction.SOUTH));
        h.assertTrue(h.getLevel().getBlockEntity(abs) instanceof ThroneBlockEntity, "the throne has its block entity");
        h.getLevel().removeBlockEntity(abs); // as a throne placed before B2a: none saved
        h.assertTrue(h.getLevel().getChunkAt(abs).getBlockEntity(abs, LevelChunk.EntityCreationType.CHECK) == null, "an old throne has none");
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 1.5));
        ResourceLocation colossus = ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "ender_colossus");
        AscensionProgress.set(p, colossus, 1);
        ItemStack heart = new ItemStack(Empire.DRAGON_HEART.get());
        p.setItemInHand(InteractionHand.MAIN_HAND, heart);
        p.setShiftKeyDown(true);
        NeoForge.EVENT_BUS.post(new PlayerInteractEvent.RightClickBlock(p, InteractionHand.MAIN_HAND, abs, hit(abs)));
        p.setShiftKeyDown(false);
        int selected = ((ThroneBlockEntity) h.getLevel().getBlockEntity(abs)).tierSelections().get(p.getUUID());
        ItemInteractionResult refusal = h.getLevel().getBlockState(abs).useItemOn(heart, h.getLevel(), p, InteractionHand.MAIN_HAND, hit(abs));
        int keptHearts = p.getMainHandItem().getCount();
        p.getInventory().add(new ItemStack(AscensionItems.SEAL.get()));
        h.getLevel().getBlockState(abs).useItemOn(heart, h.getLevel(), p, InteractionHand.MAIN_HAND, hit(abs));
        int seals = AscensionAltar.seals(p), hearts = p.getMainHandItem().getCount();
        afterTheBoss(h, EnderColossus.class, new AABB(abs).inflate(32), "the Colossus woke", boss -> {
            h.setBlock(rel, net.minecraft.world.level.block.Blocks.AIR);
            CoreTests.eq(h, 2, selected, "tier II selected (the old throne's entity made on first use)");
            CoreTests.eq(h, ItemInteractionResult.CONSUME, refusal, "answered without a seal");
            CoreTests.eq(h, 1, keptHearts, "a refusal keeps the heart");
            CoreTests.eq(h, 0, seals, "the seal taken");
            CoreTests.eq(h, 0, hearts, "the heart offered");
            CoreTests.eq(h, AscensionTier.II, boss.ascensionTier(), "at tier II");
            CoreTests.removePlayers(h, p);
        });
    }

    /**
     * The pylon calls its Sentinel at the tier of the nearest player near it who chose one there, paid from that player's
     * seal; a nearer player who chose nothing neither sets the tier nor pays.
     */
    @GameTest(template = CoreTests.FLOOR, batch = "b2a_altar_pylon", timeoutTicks = 160)
    public static void pylonCallsAtTheNearestPlayersTier(GameTestHelper h) {
        BlockPos rel = new BlockPos(8, 2, 3), abs = h.absolutePos(rel);
        h.setBlock(rel, Empire.PYLON.get());
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 9.5));
        ServerPlayer near = Bosses2Tests.survivalPlayer(h, new Vec3(5.5, 2, 3.5));
        ResourceLocation sentinel = ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "sentinel_construct");
        AscensionProgress.set(p, sentinel, 1);
        AscensionProgress.set(near, sentinel, 1);
        p.getInventory().add(new ItemStack(AscensionItems.SEAL.get()));
        near.getInventory().add(new ItemStack(AscensionItems.SEAL.get()));
        PylonBlock.PylonBlockEntity be = (PylonBlock.PylonBlockEntity) h.getLevel().getBlockEntity(abs);
        be.tierSelections().set(p.getUUID(), 2);
        afterTheBoss(h, SentinelConstruct.class, new AABB(abs).inflate(32), "the pylon called its Sentinel", boss -> {
            h.setBlock(rel, net.minecraft.world.level.block.Blocks.AIR); // first: no second call from it after a failed check
            CoreTests.eq(h, AscensionTier.II, boss.ascensionTier(), "at the tier of the nearest player who chose one");
            CoreTests.eq(h, 0, AscensionAltar.seals(p), "paid with that player's seal");
            CoreTests.eq(h, 1, AscensionAltar.seals(near), "the nearer player who chose nothing pays nothing");
            CoreTests.removePlayers(h, p, near);
        });
    }

    /**
     * Sneak + right-click on an unrestored pylon cycles there (a plain click stays its restoration; a restored pylon offers
     * nothing); one who chose a tier they cannot pay sees the refusal, keeps everything, and the Sentinel still comes, at I.
     */
    @GameTest(template = CoreTests.FLOOR, batch = "b2a_altar_pylon_refuse", timeoutTicks = 160)
    public static void pylonCallsAtTierOneAfterARefusal(GameTestHelper h) {
        BlockPos rel = new BlockPos(8, 2, 3), abs = h.absolutePos(rel);
        BlockPos doneRel = new BlockPos(2, 2, 12), done = h.absolutePos(doneRel);
        h.setBlock(rel, Empire.PYLON.get());
        h.setBlock(doneRel, Empire.PYLON.get().defaultBlockState().setValue(PylonBlock.RESTORED, true));
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 9.5));
        ResourceLocation sentinel = ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "sentinel_construct");
        AscensionProgress.set(p, sentinel, 2); // tier III unlocked
        p.getInventory().add(new ItemStack(AscensionItems.SEAL.get())); // a seal, but none of its splitters
        p.setShiftKeyDown(true);
        boolean[] cycled = new boolean[2];
        for (int i = 0; i < 2; i++) {
            cycled[i] = NeoForge.EVENT_BUS.post(new PlayerInteractEvent.RightClickBlock(p, InteractionHand.MAIN_HAND, abs, hit(abs))).isCanceled();
        }
        PylonBlock.PylonBlockEntity be = (PylonBlock.PylonBlockEntity) h.getLevel().getBlockEntity(abs);
        int selected = be.tierSelections().get(p.getUUID());
        boolean idle = NeoForge.EVENT_BUS.post(new PlayerInteractEvent.RightClickBlock(p, InteractionHand.MAIN_HAND, done, hit(done))).isCanceled();
        int storedThere = ((PylonBlock.PylonBlockEntity) h.getLevel().getBlockEntity(done)).tierSelections().get(p.getUUID());
        p.setShiftKeyDown(false);
        boolean plain = NeoForge.EVENT_BUS.post(new PlayerInteractEvent.RightClickBlock(p, InteractionHand.MAIN_HAND, abs, hit(abs))).isCanceled();
        afterTheBoss(h, SentinelConstruct.class, new AABB(abs).inflate(32), "the pylon called its Sentinel all the same", boss -> {
            h.setBlock(rel, net.minecraft.world.level.block.Blocks.AIR); // first: no second call from it after a failed check
            h.setBlock(doneRel, net.minecraft.world.level.block.Blocks.AIR);
            h.assertTrue(cycled[0] && cycled[1], "a sneak click on an unrestored pylon is the tier's");
            CoreTests.eq(h, 3, selected, "tier III selected");
            h.assertFalse(idle, "a restored pylon calls no one: nothing to choose there");
            CoreTests.eq(h, 1, storedThere, "nothing stored there");
            h.assertFalse(plain, "a plain click stays the pylon's restoration");
            CoreTests.eq(h, AscensionTier.I, boss.ascensionTier(), "at tier I after the refusal");
            CoreTests.eq(h, 1, AscensionAltar.seals(p), "nothing taken");
            h.assertTrue(Bosses2Tests.received(p, "ascension.celestialascent.missing"), "the refusal shown");
            CoreTests.eq(h, 3, be.tierSelections().get(p.getUUID()), "the choice kept");
            CoreTests.removePlayers(h, p);
        });
    }

    /** Sneak + use of the Abyssal Beacon cycles the tier kept on it (anywhere); the summon clamps it to what is unlocked. */
    @GameTest(template = CoreTests.FLOOR, batch = ALTAR)
    public static void beaconKeepsItsTierOnTheStack(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 8.5));
        ResourceLocation sovereign = ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "void_sovereign");
        AscensionProgress.set(p, sovereign, 2);
        ItemStack beacon = new ItemStack(Abyss.ABYSSAL_BEACON.get());
        p.setItemInHand(InteractionHand.MAIN_HAND, beacon);
        p.setShiftKeyDown(true);
        beacon.use(h.getLevel(), p, InteractionHand.MAIN_HAND);
        CoreTests.eq(h, 2, beacon.get(AscensionItems.TIER.get()), "II on the beacon");
        beacon.use(h.getLevel(), p, InteractionHand.MAIN_HAND);
        CoreTests.eq(h, 3, beacon.get(AscensionItems.TIER.get()), "III");
        beacon.use(h.getLevel(), p, InteractionHand.MAIN_HAND);
        h.assertFalse(beacon.has(AscensionItems.TIER.get()), "round to I: no tier kept");
        CoreTests.eq(h, 1, beacon.getCount(), "choosing never uses it up");
        beacon.set(AscensionItems.TIER.get(), 5);
        CoreTests.eq(h, AscensionTier.III, AscensionAltar.selectedOnStack(beacon, p, sovereign), "clamped to what is unlocked");
        p.setShiftKeyDown(false);
        beacon.use(h.getLevel(), p, InteractionHand.MAIN_HAND); // a plain use, here outside the Abyss: refused
        CoreTests.eq(h, 5, beacon.get(AscensionItems.TIER.get()), "a plain use doesn't cycle");
        CoreTests.eq(h, 1, beacon.getCount(), "nor is the beacon used up outside the Abyss");
        CoreTests.removePlayers(h, p);
        h.succeed();
    }

    /** The beacon's summon path (after the Abyss check): an unpaid tier III is refused and takes nothing; a paid tier II uses it up and calls a tier II Sovereign. */
    @GameTest(template = CoreTests.FLOOR, batch = "b2a_altar_beacon", timeoutTicks = 200)
    public static void beaconSummonIsPaidAndTiered(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 8.5));
        ResourceLocation sovereign = ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "void_sovereign");
        AscensionProgress.set(p, sovereign, 2);
        ItemStack beacon = new ItemStack(Abyss.ABYSSAL_BEACON.get());
        p.setItemInHand(InteractionHand.MAIN_HAND, beacon);
        beacon.set(AscensionItems.TIER.get(), 3);
        AABB around = new AABB(p.blockPosition()).inflate(128);
        net.minecraft.world.InteractionResultHolder<ItemStack> refused =
                com.celestialascent.abyss.AbyssItems.AbyssalBeacon.summon(h.getLevel(), p, InteractionHand.MAIN_HAND, beacon);
        int keptBeacons = beacon.getCount();
        boolean noneYet = h.getLevel().getEntitiesOfClass(com.celestialascent.abyss.VoidSovereign.class, around).isEmpty();
        beacon.set(AscensionItems.TIER.get(), 2);
        p.getInventory().add(new ItemStack(AscensionItems.SEAL.get()));
        net.minecraft.world.InteractionResultHolder<ItemStack> called =
                com.celestialascent.abyss.AbyssItems.AbyssalBeacon.summon(h.getLevel(), p, InteractionHand.MAIN_HAND, beacon);
        int seals = AscensionAltar.seals(p), beacons = beacon.getCount();
        afterTheBoss(h, com.celestialascent.abyss.VoidSovereign.class, around, "the Sovereign woke", boss -> {
            h.assertTrue(refused.getResult() == net.minecraft.world.InteractionResult.FAIL, "tier III without a seal is refused");
            CoreTests.eq(h, 1, keptBeacons, "the beacon kept");
            h.assertTrue(noneYet, "nothing called");
            h.assertTrue(called.getResult() != net.minecraft.world.InteractionResult.FAIL, "tier II with a seal is accepted");
            CoreTests.eq(h, 0, seals, "the seal taken");
            CoreTests.eq(h, 0, beacons, "the beacon used up");
            CoreTests.eq(h, AscensionTier.II, boss.ascensionTier(), "at tier II");
            CoreTests.removePlayers(h, p);
        });
    }

    /**
     * A refusal names only what is missing (the Codex: "your action bar says what is missing"): one seal and no splitter
     * held at tier IV shows 2 splitters and no seal; nothing is taken.
     */
    @GameTest(template = CoreTests.FLOOR, batch = ALTAR)
    public static void refusalNamesWhatIsMissing(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(3.5, 2, 3.5));
        try {
            p.getInventory().add(new ItemStack(AscensionItems.SEAL.get()));
            h.assertTrue(AscensionAltar.payFor(p, AscensionTier.IV, FROST) == null, "tier IV refused without its splitters");
            CoreTests.eq(h, 1, AscensionAltar.seals(p), "nothing taken");
            Component line = DifficultyVisibilityTests.sent(p, "ascension.celestialascent.missing");
            h.assertTrue(line != null, "the refusal shown");
            Object[] args = ((TranslatableContents) line.getContents()).getArgs();
            h.assertTrue(args.length == 2 && args[1] instanceof Component, "the tier and what is missing: " + List.of(args));
            Component missing = (Component) args[1];
            CoreTests.eq(h, List.of("ascension.celestialascent.cost.splitters"), keys(missing), "only the splitters are missing");
            CoreTests.eq(h, List.of(2), List.of(((TranslatableContents) missing.getContents()).getArgs()), "two of them");
            h.assertFalse(keys(line).stream().anyMatch(k -> k.startsWith("ascension.celestialascent.cost.seal")), "no seal named");
        } finally {
            CoreTests.removePlayers(h, p);
        }
        h.succeed();
    }

    /** The cost split over two slots (1 + 2 splitters) pays tier IV exactly, and nothing else is taken. */
    @GameTest(template = CoreTests.FLOOR, batch = ALTAR)
    public static void costsAcrossSlots(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(3.5, 2, 3.5));
        p.getInventory().add(new ItemStack(AscensionItems.SEAL.get(), 2));
        p.getInventory().add(AscensionItems.splitter(FROST, 1));
        p.getInventory().setItem(20, AscensionItems.splitter(FROST, 2));
        CoreTests.eq(h, 3, AscensionAltar.splitters(p, FROST), "1 + 2 over two slots");
        h.assertTrue(AscensionAltar.canPay(p, FROST, AscensionTier.IV), "two of three suffice for IV");
        AscensionAltar.pay(p, FROST, AscensionTier.IV);
        CoreTests.eq(h, 1, AscensionAltar.splitters(p, FROST), "exactly two taken");
        CoreTests.eq(h, 1, AscensionAltar.seals(p), "exactly one seal taken");
        CoreTests.removePlayers(h, p);
        h.succeed();
    }

    /** A boss killed before the tiers (in Progress, no ascension entry) has tier II available. */
    @GameTest(template = CoreTests.FLOOR, batch = ALTAR)
    public static void aKillWithoutAnEntryUnlocksTierII(GameTestHelper h) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        Progress.recordKill(p, FROST);
        CoreTests.eq(h, 0, AscensionProgress.get(p).entry(FROST).highest(), "no ascension entry");
        CoreTests.eq(h, AscensionTier.II, AscensionAltar.selected(2, p, FROST), "tier II is available");
        CoreTests.eq(h, AscensionTier.II, AscensionAltar.selected(5, p, FROST), "and the top");
        CoreTests.removePlayers(h, p);
        h.succeed();
    }

    /** With the main hand empty, a block in the off-hand is sneak-placed as in vanilla; a non-block there still cycles. */
    @GameTest(template = CoreTests.FLOOR, batch = "b2a_altar_offhand")
    public static void offHandBlockStillSneakPlaces(GameTestHelper h) {
        BlockPos rel = new BlockPos(8, 2, 8), abs = h.absolutePos(rel);
        h.setBlock(rel, Titans.ALTARS.get(Element.FROST).get());
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 5.5));
        AscensionProgress.set(p, FROST, 1);
        AltarBlock.AltarBlockEntity be = (AltarBlock.AltarBlockEntity) h.getLevel().getBlockEntity(abs);
        p.setShiftKeyDown(true);
        p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY); // a new player holds the Codex
        p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(net.minecraft.world.level.block.Blocks.STONE));
        PlayerInteractEvent.RightClickBlock e = NeoForge.EVENT_BUS.post(new PlayerInteractEvent.RightClickBlock(p, InteractionHand.MAIN_HAND, abs, hit(abs)));
        h.assertFalse(e.isCanceled(), "a block in the off-hand is sneak-placed ");
        CoreTests.eq(h, 1, be.tierSelections().get(p.getUUID()), "the selection is untouched");
        p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Titans.SIGILS.get(Element.FROST).get()));
        PlayerInteractEvent.RightClickBlock cyc = NeoForge.EVENT_BUS.post(new PlayerInteractEvent.RightClickBlock(p, InteractionHand.MAIN_HAND, abs, hit(abs)));
        h.assertTrue(cyc.isCanceled(), "a non-block in the off-hand still cycles");
        CoreTests.eq(h, 2, be.tierSelections().get(p.getUUID()), "tier II");
        p.setShiftKeyDown(false);
        h.setBlock(rel, net.minecraft.world.level.block.Blocks.AIR);
        CoreTests.removePlayers(h, p);
        h.succeed();
    }

    /** Cycling with tiers off shows the message and leaves the stored choice (on a block and on the beacon) alone. */
    @GameTest(template = CoreTests.FLOOR, batch = "b2a_altar_off")
    public static void cyclingWithTiersOffKeepsTheChoice(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 8.5));
        ResourceLocation sovereign = ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "void_sovereign");
        AscensionProgress.set(p, FROST, 2);
        AscensionProgress.set(p, sovereign, 2);
        TierSelections sel = new TierSelections();
        sel.set(p.getUUID(), 3);
        ItemStack beacon = new ItemStack(Abyss.ABYSSAL_BEACON.get());
        beacon.set(AscensionItems.TIER.get(), 3);
        try {
            ModConfig.ASCENSION_ENABLED.set(false);
            AscensionAltar.cycle(sel, p, FROST);
            AscensionAltar.cycleStack(beacon, p, sovereign);
            CoreTests.eq(h, 3, sel.get(p.getUUID()), "the block's stored choice stays III");
            CoreTests.eq(h, 3, beacon.get(AscensionItems.TIER.get()), "the beacon keeps III");
            h.assertTrue(Bosses2Tests.received(p, "ascension.celestialascent.off"), "the tiers-off message shown");
            ModConfig.ASCENSION_ENABLED.set(true);
            CoreTests.eq(h, AscensionTier.III, AscensionAltar.selected(sel, p, FROST), "back on: the choice is there again");
        } finally {
            AscensionWiringTests.restoreConfig(h.getLevel());
        }
        CoreTests.removePlayers(h, p);
        h.succeed();
    }

    @AfterBatch(batch = "b2a_altar_off")
    public static void restoreConfigAfterOff(net.minecraft.server.level.ServerLevel level) {
        AscensionWiringTests.restoreConfig(level);
    }

    /** The beacon's tooltip names the stored tier from II on, and nothing for tier I. */
    @GameTest(template = CoreTests.FLOOR, batch = ALTAR)
    public static void beaconTooltipShowsItsTier(GameTestHelper h) {
        ItemStack beacon = new ItemStack(Abyss.ABYSSAL_BEACON.get());
        List<Component> lines = new ArrayList<>();
        beacon.getItem().appendHoverText(beacon, Item.TooltipContext.EMPTY, lines, TooltipFlag.NORMAL);
        h.assertFalse(lines.stream().anyMatch(AscensionAltarTests::isTierLine), "no tier line for tier I: " + lines);
        beacon.set(AscensionItems.TIER.get(), 3);
        lines.clear();
        beacon.getItem().appendHoverText(beacon, Item.TooltipContext.EMPTY, lines, TooltipFlag.NORMAL);
        h.assertTrue(lines.stream().anyMatch(AscensionAltarTests::isTierLine), "the tier line for III: " + lines);
        h.succeed();
    }

    private static boolean isTierLine(Component c) {
        return c.getContents() instanceof TranslatableContents tc && tc.getKey().equals("item.celestialascent.abyssal_beacon.tier");
    }
}

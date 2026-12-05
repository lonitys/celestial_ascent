package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.ascension.AscensionAltar;
import com.celestialascent.boss.ascension.AscensionItems;
import com.celestialascent.boss.ascension.AscensionProgress;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.boss.ascension.TierSelections;
import com.celestialascent.stars.AstralSeraph;
import com.celestialascent.stars.Stars;
import com.celestialascent.titans.AltarBlock;
import com.celestialascent.titans.Element;
import com.celestialascent.titans.FrostTitan;
import com.celestialascent.titans.Titans;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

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
        CoreTests.eq(h, ItemInteractionResult.CONSUME, state.useItemOn(sigil, h.getLevel(), p, InteractionHand.MAIN_HAND, hit(abs)), "answered");
        CoreTests.eq(h, 1, p.getMainHandItem().getCount(), "the sigil kept");
        CoreTests.eq(h, 1, AscensionAltar.seals(p), "the seal kept");
        h.runAfterDelay(80, () -> {
            List<FrostTitan> titans = h.getLevel().getEntitiesOfClass(FrostTitan.class, new AABB(abs).inflate(32));
            h.assertTrue(titans.isEmpty(), "no titan came");
            h.setBlock(rel, net.minecraft.world.level.block.Blocks.AIR);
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
        CoreTests.eq(h, 0, AscensionAltar.seals(p), "the seal taken");
        CoreTests.eq(h, 0, AscensionAltar.splitters(p, FROST), "the splitter taken");
        CoreTests.eq(h, 0, p.getMainHandItem().getCount(), "the sigil offered");
        h.succeedWhen(() -> {
            List<FrostTitan> titans = h.getLevel().getEntitiesOfClass(FrostTitan.class, new AABB(abs).inflate(32));
            h.assertTrue(titans.size() == 1, "the titan came");
            FrostTitan titan = titans.get(0);
            CoreTests.eq(h, AscensionTier.III, titan.ascensionTier(), "at tier III");
            titan.discard();
            h.setBlock(rel, net.minecraft.world.level.block.Blocks.AIR);
            CoreTests.removePlayers(h, p);
        });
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
        CoreTests.eq(h, 0, AscensionAltar.seals(p), "the seal taken");
        CoreTests.eq(h, 0, p.getMainHandItem().getCount(), "the Stardust offered");
        h.succeedWhen(() -> {
            List<AstralSeraph> found = h.getLevel().getEntitiesOfClass(AstralSeraph.class, new AABB(abs).inflate(32));
            h.assertTrue(found.size() == 1, "the Seraph came");
            CoreTests.eq(h, AscensionTier.II, found.get(0).ascensionTier(), "at tier II");
            found.get(0).discard();
            h.setBlock(rel, net.minecraft.world.level.block.Blocks.AIR);
            CoreTests.removePlayers(h, p);
        });
    }
}

package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.ascension.AscensionAltar;
import com.celestialascent.boss.ascension.AscensionItems;
import com.celestialascent.boss.ascension.AscensionProgress;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.core.ModConfig;
import com.celestialascent.progress.Progress;
import com.celestialascent.trial.Rush;
import com.celestialascent.trial.TrialProgress;
import com.celestialascent.trial.TrialStash;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;

/** The Trial's player side (B2b decisions D2 to D4, D11, F): unlocks, the tier cap, the cost, the two attachments. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class TrialPlayerTests {
    private TrialPlayerTests() {}

    static final String UNLOCK = "b2b_unlock", UNLOCK_OFF = "b2b_unlock_off", COST = "b2b_cost", SAVES = "b2b_saves", STASH = "b2b_stash";

    private static ResourceLocation id(String path) {
        return TrialTestKit.id(path);
    }

    private static int count(List<ItemStack> stacks, Predicate<ItemStack> what) {
        int n = 0;
        for (ItemStack s : stacks) if (what.test(s)) n += s.getCount();
        return n;
    }

    /** The keys of a list's parts (Rush.missing: its parts are siblings, separated by plain ", "). */
    private static List<String> keys(Component c) {
        List<String> out = new ArrayList<>();
        for (Component s : c.getSiblings()) if (s.getContents() instanceof TranslatableContents t) out.add(t.getKey());
        return out;
    }

    /** Decision D2: a regional rush opens with every one of its bosses killed once; the Great Rush with the other three won and his kill. */
    @GameTest(template = CoreTests.FLOOR, batch = UNLOCK)
    public static void rushesOpenWithTheirKillsAndWins(GameTestHelper h) {
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 8.5));
        for (Rush r : Rush.values()) h.assertFalse(r.unlocked(p), r + " is locked for a newcomer");
        for (String b : List.of("frost_titan", "tide_titan", "storm_titan")) Progress.recordKill(p, id(b));
        h.assertFalse(Rush.TITANS.unlocked(p), "three titans of four");
        Progress.recordKill(p, id("magma_titan"));
        h.assertTrue(Rush.TITANS.unlocked(p), "all four titans");
        h.assertFalse(Rush.EMPIRE_ABYSS.unlocked(p) || Rush.STARS.unlocked(p), "the other rushes stay locked");
        TrialTestKit.unlock(p, Rush.EMPIRE_ABYSS, 0);
        TrialTestKit.unlock(p, Rush.STARS, 0);
        h.assertTrue(Rush.EMPIRE_ABYSS.unlocked(p) && Rush.STARS.unlocked(p), "each by its own kills");
        h.assertFalse(Rush.GREAT.unlocked(p), "every boss killed but no rush won");
        TrialProgress.recordWin(p, Rush.TITANS, AscensionTier.I);
        TrialProgress.recordWin(p, Rush.EMPIRE_ABYSS, AscensionTier.V);
        h.assertFalse(Rush.GREAT.unlocked(p), "two rushes won");
        TrialProgress.recordWin(p, Rush.STARS, AscensionTier.II);
        h.assertFalse(Rush.GREAT.unlocked(p), "the three rushes won, but not him");
        Progress.recordKill(p, id("first_ascendant"));
        h.assertTrue(Rush.GREAT.unlocked(p), "the three rushes won, at any tier, and his kill");
        h.succeed();
    }

    /** Decision D3: the tier cap is the lowest tier unlocked among the rush's bosses. */
    @GameTest(template = CoreTests.FLOOR, batch = UNLOCK)
    public static void tierCapIsTheLowestUnlocked(GameTestHelper h) {
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 8.5));
        CoreTests.eq(h, AscensionTier.I, Rush.STARS.cap(p), "no boss killed: tier I");
        TrialTestKit.unlock(p, Rush.TITANS, 0);
        CoreTests.eq(h, AscensionTier.II, Rush.TITANS.cap(p), "the kills open tier II at each titan");
        AscensionProgress.set(p, id("frost_titan"), 4);
        CoreTests.eq(h, AscensionTier.II, Rush.TITANS.cap(p), "the lowest titan sets the cap");
        for (ResourceLocation b : Rush.TITANS.bosses()) AscensionProgress.set(p, b, 3);
        CoreTests.eq(h, AscensionTier.IV, Rush.TITANS.cap(p), "tier III won at each: IV");
        for (ResourceLocation b : Rush.TITANS.bosses()) AscensionProgress.set(p, b, 5);
        CoreTests.eq(h, AscensionTier.V, Rush.TITANS.cap(p), "tier V won at each: V, the highest");
        h.succeed();
    }

    /** Decision D3: with tiers off every rush runs at tier I. */
    @GameTest(template = CoreTests.FLOOR, batch = UNLOCK_OFF)
    public static void tierCapWithTiersOff(GameTestHelper h) {
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 8.5));
        TrialTestKit.unlock(p, Rush.TITANS, 4);
        tiersBefore = ModConfig.ASCENSION_ENABLED.get();
        try {
            ModConfig.ASCENSION_ENABLED.set(true);
            CoreTests.eq(h, AscensionTier.V, Rush.TITANS.cap(p), "with tiers on");
            ModConfig.ASCENSION_ENABLED.set(false);
            CoreTests.eq(h, AscensionTier.I, Rush.TITANS.cap(p), "with tiers off");
        } finally {
            restoreTiers(h.getLevel());
        }
        h.succeed();
    }

    /** The tiers' switch before {@link #tierCapWithTiersOff} changed it, or null. */
    private static Boolean tiersBefore;

    /** The tiers' switch back as it was before the test (final fix: a server that runs with tiers off keeps them off), however the test ended. */
    @AfterBatch(batch = UNLOCK_OFF)
    public static void restoreTiers(ServerLevel level) {
        if (tiersBefore != null) ModConfig.ASCENSION_ENABLED.set(tiersBefore);
        tiersBefore = null;
    }

    /** Decision D4: a seal per boss, from III the summon's splitters of each boss; a refusal names what is missing; creative pays nothing. */
    @GameTest(template = CoreTests.FLOOR, batch = COST)
    public static void rushCostAndPayment(GameTestHelper h) {
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 8.5));
        ResourceLocation seraph = id("astral_seraph"), leviathan = id("nebula_leviathan"), herald = id("sun_herald");
        p.getInventory().add(new ItemStack(AscensionItems.SEAL.get(), 2));
        h.assertFalse(Rush.STARS.canPay(p, AscensionTier.I), "two seals for three bosses");
        CoreTests.eq(h, List.of("trial.celestialascent.cost.seal"), keys(Rush.STARS.missing(p, AscensionTier.I)), "one seal missing");
        p.getInventory().add(new ItemStack(AscensionItems.SEAL.get(), 2));
        h.assertTrue(Rush.STARS.canPay(p, AscensionTier.I), "tier I: a seal per boss");
        h.assertFalse(Rush.STARS.canPay(p, AscensionTier.III), "tier III wants a splitter of each boss too");
        CoreTests.eq(h, List.of("trial.celestialascent.cost.boss_splitter", "trial.celestialascent.cost.boss_splitter",
                "trial.celestialascent.cost.boss_splitter"), keys(Rush.STARS.missing(p, AscensionTier.III)), "a splitter of each boss missing");
        p.getInventory().add(AscensionItems.splitter(seraph, 1));
        p.getInventory().add(AscensionItems.splitter(leviathan, 2));
        CoreTests.eq(h, List.of("trial.celestialascent.cost.boss_splitter"), keys(Rush.STARS.missing(p, AscensionTier.III)),
                "only the Sun Herald's splitter missing");
        CoreTests.eq(h, List.of("trial.celestialascent.cost.boss_splitters", "trial.celestialascent.cost.boss_splitter",
                "trial.celestialascent.cost.boss_splitters"), keys(Rush.STARS.missing(p, AscensionTier.V)),
                "tier V: two more of the Seraph's, one more of the Leviathan's, three of the Herald's");
        p.getInventory().add(AscensionItems.splitter(herald, 1));
        h.assertTrue(Rush.STARS.canPay(p, AscensionTier.III), "tier III can be paid");
        List<ItemStack> paid = Rush.STARS.pay(p, AscensionTier.III);
        CoreTests.eq(h, 3, count(paid, s -> s.is(AscensionItems.SEAL.get())), "three seals taken");
        for (ResourceLocation b : Rush.STARS.bosses()) {
            CoreTests.eq(h, 1, count(paid, s -> s.is(AscensionItems.SPLITTER.get()) && b.equals(AscensionItems.bossOf(s))), "one splitter of " + b + " taken");
        }
        CoreTests.eq(h, 1, AscensionAltar.seals(p), "a seal left");
        CoreTests.eq(h, 1, AscensionAltar.splitters(p, leviathan), "a Leviathan splitter left");
        CoreTests.eq(h, 0, AscensionAltar.splitters(p, herald), "no Herald splitter left");
        // The two helpers B2b made public.
        CoreTests.eq(h, 1, AscensionAltar.count(p, s -> s.is(AscensionItems.SEAL.get())), "count");
        List<ItemStack> took = AscensionAltar.take(p, s -> s.is(AscensionItems.SEAL.get()), 5);
        CoreTests.eq(h, 1, count(took, s -> s.is(AscensionItems.SEAL.get())), "take takes what there is and returns it");
        CoreTests.eq(h, 0, AscensionAltar.seals(p), "no seal left");
        p.setGameMode(GameType.CREATIVE);
        h.assertTrue(Rush.STARS.canPay(p, AscensionTier.V), "a creative player can pay any tier");
        CoreTests.eq(h, List.of(), Rush.STARS.pay(p, AscensionTier.V), "and pays nothing");
        CoreTests.eq(h, 1, AscensionAltar.splitters(p, leviathan), "nothing taken in creative");
        h.succeed();
    }

    /** TrialProgress (decision F): the highest tier won per rush, the first wins per tier, its codec. */
    @GameTest(template = CoreTests.FLOOR, batch = SAVES)
    public static void trialProgressCountsWinsAndFirstWins(GameTestHelper h) {
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 8.5));
        CoreTests.eq(h, 0, TrialProgress.highest(p, Rush.STARS), "nothing won");
        h.assertTrue(TrialProgress.claimFirst(p, Rush.STARS, AscensionTier.II), "the first win at II");
        h.assertFalse(TrialProgress.claimFirst(p, Rush.STARS, AscensionTier.II), "only once");
        h.assertTrue(TrialProgress.claimFirst(p, Rush.STARS, AscensionTier.I), "tier I has a first win of its own");
        h.assertTrue(TrialProgress.firstWon(p, Rush.STARS, AscensionTier.II) && !TrialProgress.firstWon(p, Rush.STARS, AscensionTier.III), "per tier");
        TrialProgress.recordWin(p, Rush.STARS, AscensionTier.III);
        TrialProgress.recordWin(p, Rush.STARS, AscensionTier.II);
        CoreTests.eq(h, 3, TrialProgress.highest(p, Rush.STARS), "the highest tier won stays");
        h.assertTrue(TrialProgress.won(p, Rush.STARS) && !TrialProgress.won(p, Rush.TITANS), "won per rush");
        CoreTests.eq(h, (1 << 1) | (1 << 2), TrialProgress.firstWins(p, Rush.STARS), "bit n for tier n");
        var ops = h.getLevel().registryAccess().createSerializationContext(NbtOps.INSTANCE);
        Tag tag = TrialProgress.CODEC.encodeStart(ops, TrialProgress.get(p)).getOrThrow();
        TrialProgress back = TrialProgress.CODEC.parse(ops, tag).getOrThrow();
        CoreTests.eq(h, TrialProgress.get(p).entry(Rush.STARS), back.entry(Rush.STARS), "a round trip");
        CompoundTag old = new CompoundTag(), titans = new CompoundTag();
        titans.putInt("highest", 2);
        old.put("titans", titans);
        CoreTests.eq(h, new TrialProgress.Entry(2, 0), TrialProgress.CODEC.parse(ops, old).getOrThrow().entry(Rush.TITANS), "a save without first wins");
        h.succeed();
    }

    /** TrialStash (decision D11): every slot and the XP taken, kept with the altar, given back in the same slots; its codec. */
    @GameTest(template = CoreTests.FLOOR, batch = SAVES)
    public static void trialStashTakesAndGivesBack(GameTestHelper h) {
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 8.5));
        Inventory inv = p.getInventory();
        inv.setItem(0, new ItemStack(Items.DIAMOND_SWORD));
        inv.setItem(5, new ItemStack(Items.BREAD, 12));
        inv.setItem(39, new ItemStack(Items.DIAMOND_HELMET)); // armor: slots 36 (feet) to 39 (head)
        inv.setItem(40, new ItemStack(Items.SHIELD));         // the off-hand
        p.containerMenu.setCarried(new ItemStack(Items.ARROW, 5));                   // on the cursor
        p.inventoryMenu.getCraftSlots().setItem(0, new ItemStack(Items.APPLE, 2));    // in the 2 x 2 crafting grid
        p.experienceLevel = 7;
        p.totalExperience = 160;
        p.experienceProgress = 0.25f;
        GlobalPos altar = GlobalPos.of(h.getLevel().dimension(), h.absolutePos(new BlockPos(8, 2, 8)));
        TrialStash.stash(p, altar);
        h.assertTrue(inv.isEmpty(), "nothing left to drop");
        h.assertTrue(p.containerMenu.getCarried().isEmpty() && p.inventoryMenu.getCraftSlots().isEmpty(), "nor on the cursor or in the crafting grid");
        CoreTests.eq(h, 0, p.experienceLevel, "no XP left to drop");
        CoreTests.eq(h, 0, p.totalExperience, "no XP points left");
        TrialStash s = TrialStash.get(p);
        CoreTests.eq(h, Optional.of(altar), s.altar(), "the run's altar");
        var ops = h.getLevel().registryAccess().createSerializationContext(NbtOps.INSTANCE);
        TrialStash back = TrialStash.CODEC.parse(ops, TrialStash.CODEC.encodeStart(ops, s).getOrThrow()).getOrThrow();
        CoreTests.eq(h, s.altar(), back.altar(), "the altar's round trip");
        CoreTests.eq(h, s.items().size(), back.items().size(), "every slot's round trip");
        for (int i = 0; i < s.items().size(); i++) h.assertTrue(ItemStack.matches(s.items().get(i), back.items().get(i)), "slot " + i + "'s round trip");
        CoreTests.eq(h, List.of(7, 160), List.of(back.level(), back.total()), "the XP's round trip");
        h.assertTrue(TrialStash.restore(p), "given back");
        h.assertTrue(inv.getItem(0).is(Items.DIAMOND_SWORD) && inv.getItem(5).getCount() == 12 && inv.getItem(39).is(Items.DIAMOND_HELMET)
                && inv.getItem(40).is(Items.SHIELD), "every stack in its own slot");
        CoreTests.eq(h, List.of(5, 2), List.of(inv.countItem(Items.ARROW), inv.countItem(Items.APPLE)), "the cursor's and the grid's stacks back");
        CoreTests.eq(h, List.of(7, 160), List.of(p.experienceLevel, p.totalExperience), "the XP back");
        h.assertTrue(Math.abs(p.experienceProgress - 0.25f) < 1e-6, "the XP bar back");
        h.assertTrue(TrialStash.get(p).isEmpty(), "the stash is empty");
        h.assertFalse(TrialStash.restore(p), "nothing to give back twice");
        h.succeed();
    }

    /** A sword with an enchantment, a custom name and damage: components a stash must keep. */
    private static ItemStack namedSword(GameTestHelper h) {
        ItemStack sword = new ItemStack(Items.DIAMOND_SWORD);
        sword.enchant(h.getLevel().registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.SHARPNESS), 4);
        sword.set(DataComponents.CUSTOM_NAME, Component.literal("Edge of Dusk"));
        sword.setDamageValue(17);
        return sword;
    }

    private static GlobalPos altarOf(GameTestHelper h) {
        return GlobalPos.of(h.getLevel().dimension(), h.absolutePos(new BlockPos(8, 2, 8)));
    }

    /** A stack's components survive stash, the codec and restore; a stack that no longer parses costs only its own slot. */
    @GameTest(template = CoreTests.FLOOR, batch = STASH)
    public static void trialStashKeepsComponentsAndSkipsAnUnreadableStack(GameTestHelper h) {
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 8.5));
        ItemStack sword = namedSword(h);
        p.getInventory().setItem(3, sword.copy());
        p.getInventory().setItem(7, new ItemStack(Items.BREAD, 9));
        TrialStash.stash(p, altarOf(h));
        var ops = h.getLevel().registryAccess().createSerializationContext(NbtOps.INSTANCE);
        Tag saved = TrialStash.CODEC.encodeStart(ops, TrialStash.get(p)).getOrThrow();
        TrialStash back = TrialStash.CODEC.parse(ops, saved).getOrThrow();
        p.setData(TrialStash.TYPE, back);
        h.assertTrue(TrialStash.restore(p), "given back");
        h.assertTrue(ItemStack.matches(sword, p.getInventory().getItem(3)), "the enchantment, the name and the damage kept, in its own slot");
        CompoundTag broken = (CompoundTag) saved.copy();
        ListTag items = broken.getList("items", Tag.TAG_COMPOUND);
        items.getCompound(3).putString("id", "gone_mod:lost_blade"); // an item of a removed mod
        TrialStash lenient = TrialStash.CODEC.parse(ops, broken).getOrThrow();
        CoreTests.eq(h, back.items().size(), lenient.items().size(), "every slot keeps its index");
        h.assertTrue(lenient.items().get(3).isEmpty(), "the unreadable stack is skipped");
        h.assertTrue(ItemStack.matches(new ItemStack(Items.BREAD, 9), lenient.items().get(7)), "the rest of the stash loads");
        h.succeed();
    }

    /** A restore puts a stack whose slot is taken elsewhere, and drops what has no room at the player's feet. */
    @GameTest(template = CoreTests.FLOOR, batch = STASH)
    public static void trialStashRestoreFindsRoomOrDrops(GameTestHelper h) {
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 8.5));
        Inventory inv = p.getInventory();
        inv.setItem(2, new ItemStack(Items.GOLDEN_APPLE, 3));
        inv.setItem(4, new ItemStack(Items.ENDER_PEARL, 8));
        TrialStash.stash(p, altarOf(h));
        inv.setItem(2, new ItemStack(Items.COBBLESTONE, 20)); // picked up after the respawn, before the restore
        h.assertTrue(TrialStash.restore(p), "given back");
        h.assertTrue(inv.getItem(2).is(Items.COBBLESTONE) && inv.getItem(2).getCount() == 20, "the stack in the slot stays");
        CoreTests.eq(h, 3, inv.countItem(Items.GOLDEN_APPLE), "the displaced stack elsewhere in the inventory");
        h.assertTrue(inv.getItem(4).is(Items.ENDER_PEARL) && inv.getItem(4).getCount() == 8, "a free slot gets its own stack");
        ItemStack apples = new ItemStack(Items.GOLDEN_APPLE, 3);
        inv.clearContent();
        inv.setItem(2, apples.copy());
        TrialStash.stash(p, altarOf(h));
        for (int i = 0; i < 36; i++) inv.setItem(i, new ItemStack(Items.DIRT, 64)); // a full inventory
        h.assertTrue(TrialStash.restore(p), "given back again");
        List<ItemEntity> dropped = h.getLevel().getEntitiesOfClass(ItemEntity.class, p.getBoundingBox().inflate(3),
                e -> ItemStack.matches(apples, e.getItem()));
        CoreTests.eq(h, 1, dropped.size(), "no room: dropped at the feet");
        dropped.forEach(ItemEntity::discard);
        h.succeed();
    }

    /**
     * A second stash while one is held (a death handler firing twice, a second death before the restore) never loses
     * anything: the held slots and altar stay, what the second finds is added, the XP summed in points; one restore gives
     * back both.
     */
    @GameTest(template = CoreTests.FLOOR, batch = STASH)
    public static void trialStashTwiceMerges(GameTestHelper h) {
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 8.5));
        Inventory inv = p.getInventory();
        inv.setItem(0, new ItemStack(Items.DIAMOND_SWORD));
        inv.setItem(9, new ItemStack(Items.GOLD_INGOT, 30));
        p.experienceLevel = 7;
        p.totalExperience = 160;
        p.experienceProgress = 0.5f;
        GlobalPos altar = altarOf(h);
        TrialStash.stash(p, altar);
        inv.setItem(0, new ItemStack(Items.IRON_PICKAXE)); // picked up before the second call, one in the first's slot
        inv.setItem(20, new ItemStack(Items.EMERALD, 4));
        p.containerMenu.setCarried(new ItemStack(Items.ARROW, 6));
        p.experienceLevel = 2;
        p.totalExperience = 30;
        p.experienceProgress = 0.25f;
        TrialStash.stash(p, GlobalPos.of(h.getLevel().dimension(), h.absolutePos(new BlockPos(1, 2, 1))));
        h.assertTrue(inv.isEmpty() && p.containerMenu.getCarried().isEmpty(), "cleared again");
        CoreTests.eq(h, List.of(0, 0), List.of(p.experienceLevel, p.totalExperience), "no XP left");
        CoreTests.eq(h, Optional.of(altar), TrialStash.get(p).altar(), "the held stash's altar stays");
        TrialStash.stash(p, altar); // a third call on nothing adds nothing
        h.assertTrue(TrialStash.restore(p), "given back once");
        h.assertTrue(inv.getItem(0).is(Items.DIAMOND_SWORD), "the held stash's slot wins");
        CoreTests.eq(h, List.of(1, 30, 1, 4, 6), List.of(inv.countItem(Items.DIAMOND_SWORD), inv.countItem(Items.GOLD_INGOT),
                inv.countItem(Items.IRON_PICKAXE), inv.countItem(Items.EMERALD), inv.countItem(Items.ARROW)), "everything from both calls");
        // 7 levels and a half: 101.5 points; 2 levels and a quarter: 18.75; together 120.25 = level 8 (112) and 8.25 of its 23.
        CoreTests.eq(h, List.of(8, 190), List.of(p.experienceLevel, p.totalExperience), "the summed XP");
        h.assertTrue(Math.abs(p.experienceProgress - 8.25f / 23f) < 1e-4, "the summed XP's bar: " + p.experienceProgress);
        h.assertFalse(TrialStash.restore(p), "nothing to give back twice");
        h.succeed();
    }

    /** The stash goes with the death to the respawned player (the attachment's copy on death) and is given back there. */
    @GameTest(template = CoreTests.FLOOR, batch = STASH)
    public static void trialStashCopiedOnDeath(GameTestHelper h) {
        ServerPlayer dead = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 8.5));
        ItemStack sword = namedSword(h);
        dead.getInventory().setItem(0, sword.copy());
        dead.getInventory().setItem(38, new ItemStack(Items.ELYTRA)); // the chest slot
        dead.containerMenu.setCarried(new ItemStack(Items.ARROW, 5));
        dead.experienceLevel = 12;
        dead.totalExperience = 300;
        dead.experienceProgress = 0.5f;
        GlobalPos altar = altarOf(h);
        TrialStash.stash(dead, altar);
        ServerPlayer respawned = TrialTestKit.playerOnFloor(h, new Vec3(6.5, 2, 6.5));
        respawned.getInventory().clearContent(); // a respawned player starts empty (a test player gets the Codex at its login)
        respawned.restoreFrom(dead, false); // what PlayerList.respawn does after a death
        CoreTests.eq(h, Optional.of(altar), TrialStash.get(respawned).altar(), "the stash went with the death");
        h.assertTrue(TrialStash.restore(respawned), "given back to the new player");
        Inventory inv = respawned.getInventory();
        h.assertTrue(ItemStack.matches(sword, inv.getItem(0)) && inv.getItem(38).is(Items.ELYTRA), "every stack in its own slot, components and all");
        CoreTests.eq(h, 5, inv.countItem(Items.ARROW), "the cursor's stack back");
        CoreTests.eq(h, List.of(12, 300), List.of(respawned.experienceLevel, respawned.totalExperience), "the XP back");
        h.succeed();
    }
}

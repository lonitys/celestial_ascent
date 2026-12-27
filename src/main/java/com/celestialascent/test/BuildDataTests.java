package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.armor.ArmorStages;
import com.celestialascent.armor.SetId;
import com.celestialascent.boss.ascension.AscensionItems;
import com.celestialascent.empire.Empire;
import com.celestialascent.evolution.Stages;
import com.celestialascent.evolution.build.BuildGuards;
import com.celestialascent.evolution.perk.PerkChoices;
import com.celestialascent.evolution.perk.PerkOption;
import com.celestialascent.evolution.perk.Perks;
import com.celestialascent.evolution.socket.Sockets;
import com.celestialascent.titans.Element;
import com.celestialascent.titans.Titans;
import com.celestialascent.weapons.WeaponKind;
import com.celestialascent.weapons.Weapons;
import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;
import io.netty.buffer.Unpooled;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RepairItemRecipe;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AnvilUpdateEvent;
import net.neoforged.neoforge.event.GrindstoneEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/**
 * The builds' data (spec §3.1, §4.1, §5.2; decisions C.10, C.11, H.1; answer Q7): the perks and sockets components and
 * their helpers, the gear score's stage-I copy without them, the upgrade into the next set clearing them, and the vanilla
 * paths that would lose a socketed splitter refused.
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class BuildDataTests {
    private BuildDataTests() {}

    static final String DATA = "c2_data";

    /**
     * Decision C.10: no component means no choice, an all-NONE value is never stored (a cleared piece equals a fresh one),
     * both codecs read back what they wrote, and an option this version does not know reads as NONE (a decode failure would
     * delete the item). Sockets open by stage (1/2/3 at III/IV/V), three at most (the kit refuses a fourth); an unknown
     * boss's id survives a save, a load and a sync, known to no logic, and comes back as a plain splitter with its id. A
     * piece with perks and sockets survives a save and a load and a sync unchanged.
     */
    @GameTest(template = CoreTests.FLOOR, batch = DATA)
    public static void perkAndSocketComponentsReadBack(GameTestHelper h) {
        var lookup = h.getLevel().registryAccess();
        ItemStack fresh = new ItemStack(Empire.HELMET.get());
        ItemStack helmet = BuildTestKit.at(Empire.HELMET.get(), 3);
        CoreTests.eq(h, PerkChoices.NONE, Perks.choices(fresh), "no component: no choices");
        CoreTests.eq(h, PerkOption.NONE, Perks.choice(helmet, 2), "no component: stage II has none");
        Perks.set(helmet, 2, PerkOption.A);
        Perks.set(helmet, 4, PerkOption.B);
        CoreTests.eq(h, new PerkChoices(PerkOption.A, PerkOption.NONE, PerkOption.B, PerkOption.NONE), Perks.choices(helmet), "II A and IV B stored");
        h.assertTrue(Perks.reached(helmet, 2) && Perks.reached(helmet, 3) && !Perks.reached(helmet, 4) && !Perks.reached(helmet, 1),
                "a stage III piece has reached II and III");
        CoreTests.eq(h, 4, Perks.nextStage(helmet), "its next stage is IV");
        h.assertTrue(Perks.emptyReached(helmet, 3) && !Perks.emptyReached(helmet, 2) && !Perks.emptyReached(helmet, 4),
                "III is reached and empty: a free choice; IV is not reached");
        Perks.set(helmet, 2, PerkOption.NONE);
        Perks.set(helmet, 4, PerkOption.NONE);
        h.assertFalse(Perks.has(helmet), "all NONE: the component goes");
        h.assertTrue(ItemStack.matches(helmet, BuildTestKit.at(Empire.HELMET.get(), 3)), "and the piece equals one that never had a choice");
        CoreTests.eq(h, 0, Perks.nextStage(BuildTestKit.at(Empire.HELMET.get(), 5)), "stage V has no next stage");
        CoreTests.eq(h, 0, Perks.nextStage(new ItemStack(Items.DIAMOND_HELMET)), "a vanilla helmet has none");
        CoreTests.eq(h, 1_000L, Perks.rechooseCost(2), "re-choosing II: a Titan Aster");
        CoreTests.eq(h, 5_000L, Perks.rechooseCost(3), "III: five Titan Asters");
        CoreTests.eq(h, 10_000L, Perks.rechooseCost(4), "IV: an Ender Aster");
        CoreTests.eq(h, 50_000L, Perks.rechooseCost(5), "V: five Ender Asters");
        PerkChoices some = new PerkChoices(PerkOption.B, PerkOption.A, PerkOption.NONE, PerkOption.B);
        JsonElement json = PerkChoices.CODEC.encodeStart(JsonOps.INSTANCE, some).getOrThrow();
        CoreTests.eq(h, some, PerkChoices.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow(), "the saved choices read back");
        RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), lookup);
        PerkChoices.STREAM_CODEC.encode(buf, some);
        CoreTests.eq(h, some, PerkChoices.STREAM_CODEC.decode(buf), "the synced choices read back");
        CompoundTag unknown = new CompoundTag();
        unknown.putString("ii", "b");
        unknown.putString("iii", "c");
        unknown.putString("v", "a");
        CoreTests.eq(h, new PerkChoices(PerkOption.B, PerkOption.NONE, PerkOption.NONE, PerkOption.A),
                PerkChoices.CODEC.parse(NbtOps.INSTANCE, unknown).getOrThrow(), "an unknown option reads as NONE, the others as given");

        CoreTests.eq(h, List.of(0, 0, 0, 1, 2, 3), List.of(Sockets.open(0), Sockets.open(1), Sockets.open(2), Sockets.open(3), Sockets.open(4),
                Sockets.open(5)), "sockets by stage: none at I and II, then 1, 2, 3");
        ItemStack chest = BuildTestKit.at(Empire.CHESTPLATE.get(), 4);
        CoreTests.eq(h, 2, Sockets.free(chest), "stage IV: two free");
        h.assertTrue(Sockets.insert(chest, Sockets.id("void_sovereign")) && Sockets.insert(chest, Sockets.id("frost_titan")), "two splitters in");
        h.assertFalse(Sockets.insert(chest, Sockets.id("tide_titan")), "no third at stage IV");
        h.assertFalse(Sockets.insert(BuildTestKit.at(Empire.CHESTPLATE.get(), 5), ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "no_such_boss")),
                "an unknown boss goes into no socket");
        h.assertFalse(Sockets.insert(BuildTestKit.sockets(BuildTestKit.at(Empire.CHESTPLATE.get(), 5), "frost_titan", "frost_titan", "frost_titan"),
                Sockets.id("tide_titan")), "no fourth: all three full");
        try {
            BuildTestKit.sockets(new ItemStack(Empire.BOOTS.get()), "frost_titan", "tide_titan", "storm_titan", "magma_titan");
            h.fail("four sockets: the kit throws");
        } catch (IllegalArgumentException expected) {
            // more than Sockets.MAX would throw only when the stack is saved or synced
        }
        CoreTests.eq(h, List.of(Sockets.id("void_sovereign"), Sockets.id("frost_titan")), Sockets.of(chest), "in socket order");
        ItemStack odd = BuildTestKit.sockets(BuildTestKit.at(Empire.BOOTS.get(), 5), "frost_titan", "removed_boss");
        Tag saved = odd.save(lookup);
        ItemStack loaded = ItemStack.parse(lookup, saved).orElse(ItemStack.EMPTY);
        h.assertFalse(loaded.isEmpty(), "a piece with an unknown boss's id loads");
        CoreTests.eq(h, Sockets.of(odd), Sockets.of(loaded), "its sockets as saved");
        h.assertFalse(Sockets.known(Sockets.of(loaded).get(1)), "the unknown id is kept, but known to no logic");
        buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), lookup);
        ItemStack.STREAM_CODEC.encode(buf, odd);
        CoreTests.eq(h, Sockets.of(odd), Sockets.of(ItemStack.STREAM_CODEC.decode(buf)), "and syncs");
        CoreTests.eq(h, Sockets.id("frost_titan"), Sockets.remove(odd, 0), "frame 0 comes out");
        CoreTests.eq(h, List.of(ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "removed_boss")), Sockets.of(odd), "the rest moves up");
        h.assertTrue(Sockets.remove(odd, 3) == null, "no frame 3");
        ItemStack stray = BuildTestKit.sockets(BuildTestKit.at(Empire.HELMET.get(), 3), "not_a_boss");
        List<ItemStack> strays = Sockets.takeAll(stray);
        h.assertTrue(strays.size() == 1 && strays.get(0).is(AscensionItems.SPLITTER.get()) && strays.get(0).getCount() == 1,
                "an unknown boss's splitter comes back, one");
        CoreTests.eq(h, Sockets.id("not_a_boss"), AscensionItems.bossOf(strays.get(0)), "with its id");
        h.assertTrue(Sockets.bossOf(strays.get(0)) == null, "a plain splitter: no known boss");
        h.assertFalse(stray.has(Sockets.SOCKETS.get()), "and the component is cleared");
        ItemStack built = BuildTestKit.sockets(BuildTestKit.perks(BuildTestKit.at(Empire.CHESTPLATE.get(), 5), PerkOption.A, PerkOption.B,
                PerkOption.NONE, PerkOption.B), "storm_titan", "storm_titan", "sun_herald");
        h.assertTrue(ItemStack.isSameItemSameComponents(built, ItemStack.parseOptional(lookup, (CompoundTag) built.save(lookup))),
                "perks and sockets survive a save and a load");
        buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), lookup);
        ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, built);
        h.assertTrue(ItemStack.isSameItemSameComponents(built, ItemStack.OPTIONAL_STREAM_CODEC.decode(buf)), "and a sync");
        List<ItemStack> back = Sockets.takeAll(chest);
        CoreTests.eq(h, 2, back.size(), "every splitter comes back");
        CoreTests.eq(h, Sockets.id("void_sovereign"), Sockets.bossOf(back.get(0)), "each a splitter of its boss");
        CoreTests.eq(h, 1, back.get(0).getCount(), "one each");
        h.assertFalse(Sockets.has(chest), "and the sockets are empty");
        h.succeed();
    }

    /**
     * Decision H.1: the gear score's copy (Stages.asFirstStage) drops the stage, the perks and the sockets, also from a stack
     * that has perks without a stage (a stage I piece with a pending pick) or sockets alone; it keeps every other component,
     * and the stack itself is untouched. A stack with none of the three is returned as it is, and so is one whose sockets
     * list is empty (no build, as an absent component).
     */
    @GameTest(template = CoreTests.FLOOR, batch = DATA)
    public static void theGearScoreCopyDropsPerksAndSockets(GameTestHelper h) {
        ItemStack plain = new ItemStack(Empire.HELMET.get());
        h.assertTrue(Stages.asFirstStage(plain) == plain, "nothing to drop: the stack itself");
        ItemStack pending = BuildTestKit.perks(new ItemStack(Empire.HELMET.get()), PerkOption.A);
        ItemStack copy = Stages.asFirstStage(pending);
        h.assertTrue(copy != pending && !Perks.has(copy), "perks without a stage: a copy without them");
        h.assertTrue(Perks.has(pending), "the original keeps them");
        ItemStack socketsOnly = BuildTestKit.sockets(new ItemStack(Empire.HELMET.get()), "nebula_leviathan");
        ItemStack bare = Stages.asFirstStage(socketsOnly);
        h.assertTrue(bare != socketsOnly && !bare.has(Sockets.SOCKETS.get()), "sockets without a stage or perks: a copy without them");
        h.assertTrue(Sockets.has(socketsOnly), "the original keeps its sockets");
        ItemStack emptyList = new ItemStack(Empire.HELMET.get());
        emptyList.set(Sockets.SOCKETS.get(), List.of());
        h.assertTrue(Stages.asFirstStage(emptyList) == emptyList, "an empty sockets list set by hand: as without the component, the stack itself");
        ItemStack full = BuildTestKit.sockets(BuildTestKit.perks(BuildTestKit.at(Empire.CHESTPLATE.get(), 5), PerkOption.A, PerkOption.B,
                PerkOption.A, PerkOption.B), "void_sovereign", "first_ascendant", "frost_titan");
        full.set(DataComponents.CUSTOM_NAME, Component.literal("Kept"));
        ItemStack first = Stages.asFirstStage(full);
        h.assertFalse(first.has(Stages.STAGE.get()) || Perks.has(first) || Sockets.has(first), "the copy: stage I, no perks, no sockets");
        CoreTests.eq(h, Component.literal("Kept"), first.get(DataComponents.CUSTOM_NAME), "every other component stays");
        CoreTests.eq(h, 5, Stages.stage(full), "the original is untouched");
        h.assertTrue(ItemStack.matches(ArmorStages.asFirstStage(full), first), "ArmorStages delegates to the same copy");
        h.succeed();
    }

    /**
     * Spec §4.4, decision B.3's safety net: an upgrade into the next set (Empire.upgrade, and Weapons.upgrade through it)
     * starts the piece over at stage I without perks or sockets; the base itself is left as it is (a station hands the
     * splitters back before it upgrades). An infusion keeps the stage, the perks and the sockets (decision C.10).
     */
    @GameTest(template = CoreTests.FLOOR, batch = DATA)
    public static void anUpgradeReturnsAPieceWithoutItsBuild(GameTestHelper h) {
        ItemStack titan = BuildTestKit.sockets(BuildTestKit.perks(BuildTestKit.at(Titans.HELMET.get(), 5), PerkOption.A, PerkOption.A,
                PerkOption.B, PerkOption.B), "frost_titan", "tide_titan", "storm_titan");
        titan.set(Titans.ELEMENT.get(), Element.FROST);
        ItemStack imperial = Empire.upgrade(titan, Empire.HELMET.get());
        h.assertTrue(imperial.is(Empire.HELMET.get()), "an Imperial helmet");
        h.assertFalse(imperial.has(Stages.STAGE.get()) || Perks.has(imperial) || Sockets.has(imperial), "at stage I, without perks or sockets");
        h.assertTrue(Perks.has(titan) && Sockets.has(titan), "the base itself is untouched");
        ItemStack sword = BuildTestKit.sockets(BuildTestKit.perks(BuildTestKit.at(Weapons.get(SetId.TITAN, WeaponKind.SWORD).get(), 3),
                PerkOption.B, PerkOption.A), "magma_titan");
        ItemStack next = Weapons.upgrade(sword, Weapons.get(SetId.IMPERIAL, WeaponKind.SWORD).get());
        h.assertFalse(next.has(Stages.STAGE.get()) || Perks.has(next) || Sockets.has(next), "a weapon's upgrade clears them too");
        ItemStack infused = Weapons.infuse(sword, Weapons.get(SetId.TITAN, WeaponKind.SWORD).get(), Element.STORM);
        CoreTests.eq(h, Perks.choices(sword), Perks.choices(infused), "an infusion keeps the perks");
        CoreTests.eq(h, Sockets.of(sword), Sockets.of(infused), "and the sockets");
        CoreTests.eq(h, 3, Stages.stage(infused), "and the stage");
        h.succeed();
    }

    /**
     * Decision C.11: an anvil consumes its right-hand item, so a socketed one is refused (its splitters would go with it); a
     * socketed piece on the left keeps its sockets in the result, and renaming one (the right slot empty) stays allowed.
     */
    @GameTest(template = CoreTests.FLOOR, batch = DATA)
    public static void theAnvilRefusesASocketedRightItem(GameTestHelper h) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        try {
            ItemStack plain = BuildTestKit.at(Empire.HELMET.get(), 3);
            ItemStack socketed = BuildTestKit.sockets(BuildTestKit.at(Empire.HELMET.get(), 3), "sentinel_construct");
            h.assertTrue(NeoForge.EVENT_BUS.post(new AnvilUpdateEvent(plain, socketed, "", 0, p)).isCanceled(), "a socketed right-hand piece: refused");
            h.assertFalse(NeoForge.EVENT_BUS.post(new AnvilUpdateEvent(socketed, plain, "", 0, p)).isCanceled(), "a socketed left-hand piece: allowed");
            h.assertFalse(NeoForge.EVENT_BUS.post(new AnvilUpdateEvent(socketed, ItemStack.EMPTY, "Renamed", 0, p)).isCanceled(), "renaming one: allowed");
        } finally {
            CoreTests.removePlayers(h, p);
        }
        h.succeed();
    }

    /**
     * Decision C.11, answer Q7: a grindstone combining two pieces consumes the bottom one, and repairs nothing with one the
     * crafting repair refuses (GrindstoneMenu.mergeItems), so such a bottom piece (sockets, perks, above stage I) is refused;
     * a socketed top piece over a stage I one is not refused here (vanilla's own isRepairable refusal handles a top piece),
     * nor is a piece alone (its enchantments come off, every other component stays).
     */
    @GameTest(template = CoreTests.FLOOR, batch = DATA)
    public static void theGrindstoneRefusesAnEvolvedBottomItem(GameTestHelper h) {
        ItemStack plain = new ItemStack(Empire.HELMET.get());
        ItemStack evolved = BuildTestKit.at(Empire.HELMET.get(), 3);
        ItemStack socketed = BuildTestKit.sockets(BuildTestKit.at(Empire.HELMET.get(), 3), "sun_herald");
        h.assertTrue(NeoForge.EVENT_BUS.post(new GrindstoneEvent.OnPlaceItem(plain, socketed, 0)).isCanceled(), "a socketed bottom piece: refused");
        h.assertTrue(NeoForge.EVENT_BUS.post(new GrindstoneEvent.OnPlaceItem(plain, evolved, 0)).isCanceled(),
                "a stage III bottom piece: refused (consumed, it would repair nothing)");
        h.assertFalse(NeoForge.EVENT_BUS.post(new GrindstoneEvent.OnPlaceItem(socketed, plain, 0)).isCanceled(), "a socketed top piece over a stage I one: not refused here");
        h.assertFalse(NeoForge.EVENT_BUS.post(new GrindstoneEvent.OnPlaceItem(ItemStack.EMPTY, socketed, 0)).isCanceled(), "a socketed piece alone: allowed");
        h.succeed();
    }

    /**
     * Answer Q7: the crafting grid's repair (RepairItemRecipe) builds a new stack that keeps only curses, so it refuses a
     * piece above stage I or with perks or sockets (CelestialArmorItem's and the three weapon classes' isRepairable); two
     * worn stage I pieces of each class repair as in vanilla, and so does one whose sockets list or perks value is empty
     * (set by hand: no build).
     */
    @GameTest(template = CoreTests.FLOOR, batch = DATA)
    public static void craftingRepairRefusesAnEvolvedPiece(GameTestHelper h) {
        RepairItemRecipe repair = new RepairItemRecipe(CraftingBookCategory.MISC);
        ItemStack worn = worn(new ItemStack(Empire.HELMET.get()));
        h.assertTrue(repair.matches(CraftingInput.of(2, 1, List.of(worn, worn(new ItemStack(Empire.HELMET.get())))), h.getLevel()),
                "two worn stage I helmets repair as in vanilla");
        ItemStack staged = worn(BuildTestKit.at(Empire.HELMET.get(), 2));
        ItemStack pending = worn(BuildTestKit.perks(new ItemStack(Empire.HELMET.get()), PerkOption.B));
        ItemStack socketed = worn(BuildTestKit.sockets(BuildTestKit.at(Empire.HELMET.get(), 3), "ender_colossus"));
        for (ItemStack s : List.of(staged, pending, socketed)) {
            h.assertFalse(BuildGuards.repairable(s), "not repairable: " + s.getComponentsPatch());
            h.assertFalse(repair.matches(CraftingInput.of(2, 1, List.of(worn, s)), h.getLevel()), "the grid refuses it: " + s.getComponentsPatch());
        }
        ItemStack emptyList = worn(new ItemStack(Empire.HELMET.get()));
        emptyList.set(Sockets.SOCKETS.get(), List.of());
        ItemStack noChoice = worn(new ItemStack(Empire.HELMET.get()));
        noChoice.set(Perks.PERKS.get(), PerkChoices.NONE);
        h.assertTrue(!Sockets.has(emptyList) && BuildGuards.repairable(emptyList), "an empty sockets list set by hand: no build, repairable");
        h.assertTrue(!Perks.has(noChoice) && BuildGuards.repairable(noChoice), "a perks value without a choice: no build, repairable");
        h.assertTrue(repair.matches(CraftingInput.of(2, 1, List.of(worn, emptyList)), h.getLevel()), "the grid repairs it");
        for (WeaponKind kind : WeaponKind.values()) { // each weapon class's own override
            var item = Weapons.get(SetId.IMPERIAL, kind).get();
            h.assertTrue(repair.matches(CraftingInput.of(2, 1, List.of(worn(new ItemStack(item)), worn(new ItemStack(item)))), h.getLevel()),
                    "two worn stage I " + kind.key + "s repair as in vanilla");
            h.assertFalse(repair.matches(CraftingInput.of(2, 1, List.of(worn(BuildTestKit.at(item, 4)), worn(new ItemStack(item)))), h.getLevel()),
                    "a stage IV " + kind.key + " is refused");
        }
        h.succeed();
    }

    private static ItemStack worn(ItemStack s) {
        s.setDamageValue(50);
        return s;
    }
}

package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.core.ModConfig;
import com.celestialascent.boss.ascension.AscensionItems;
import com.celestialascent.boss.ascension.AscensionProgress;
import com.celestialascent.boss.ascension.AscensionSync;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.progress.Progress;
import com.celestialascent.titans.Element;
import com.celestialascent.titans.FrostTitan;
import com.celestialascent.titans.Titans;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.registration.ChannelAttributes;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * Wins (B2a spec §2): progress for every participant, splitters and the trophy of a first win for each loot recipient.
 * Every test has a batch of its own: the players of a death's batch are its participants.
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class AscensionWinTests {
    private AscensionWinTests() {}

    static final ResourceLocation FROST = AscensionProgressTests.FROST;

    static FrostTitan frostAt(GameTestHelper h, AscensionTier tier) {
        FrostTitan b = DifficultyWiringTests.frost(h);
        b.setAscensionTier(tier);
        return b;
    }

    /** The killing blow: past every guard, as /kill; the loot comes at the end of the DEATH scene (140 ticks). */
    static void kill(FrostTitan b) {
        b.hurt(b.damageSources().genericKill(), Float.MAX_VALUE);
    }

    /** The test's ground and a margin: where its drops land. */
    static AABB area(GameTestHelper h) {
        return new AABB(h.absolutePos(BlockPos.ZERO)).inflate(24);
    }

    /** Drops at a player's feet, owned by that player, that match. */
    static int count(GameTestHelper h, ServerPlayer p, Predicate<ItemStack> what) {
        int n = 0;
        for (ItemEntity e : h.getLevel().getEntitiesOfClass(ItemEntity.class, p.getBoundingBox().inflate(2.5))) {
            if (p.getUUID().equals(e.getTarget()) && what.test(e.getItem())) n += e.getItem().getCount();
        }
        return n;
    }

    /** Drops anywhere on the test's ground owned by {@code owner} that match (an offline recipient's: at the drop spot). */
    static int owned(GameTestHelper h, UUID owner, Predicate<ItemStack> what) {
        int n = 0;
        for (ItemEntity e : h.getLevel().getEntitiesOfClass(ItemEntity.class, area(h))) {
            if (owner.equals(e.getTarget()) && what.test(e.getItem())) n += e.getItem().getCount();
        }
        return n;
    }

    /** The drops and XP a passing test leaves: a later batch on the same ground would count them. */
    static void clearDrops(GameTestHelper h) {
        for (ItemEntity d : h.getLevel().getEntitiesOfClass(ItemEntity.class, area(h))) d.discard();
        for (ExperienceOrb o : h.getLevel().getEntitiesOfClass(ExperienceOrb.class, area(h))) o.discard();
    }

    static Predicate<ItemStack> splitters() {
        return s -> s.is(AscensionItems.SPLITTER.get()) && FROST.equals(AscensionItems.bossOf(s));
    }

    static Predicate<ItemStack> trophy(AscensionTier t) {
        return s -> s.is(AscensionItems.TROPHY_ITEM.get()) && FROST.equals(AscensionItems.bossOf(s))
                && Integer.valueOf(t.number).equals(s.get(AscensionItems.TIER.get()));
    }

    static Predicate<ItemStack> anyTrophy() {
        return s -> s.is(AscensionItems.TROPHY_ITEM.get());
    }

    /** Lets a test player's connection carry the Ascension sync, as a client with the mod does after the handshake. */
    static void acceptsSync(ServerPlayer p) {
        ChannelAttributes.getOrCreateAdHocChannels(p.connection.getConnection()).add(AscensionSync.TYPE.id());
    }

    /** The last Ascension sync a test player was sent (its connection keeps every packet), or null. */
    static @Nullable AscensionSync lastSync(ServerPlayer p) {
        if (!(p.connection.getConnection().channel() instanceof EmbeddedChannel channel)) return null;
        AscensionSync last = null;
        for (Object o : channel.outboundMessages()) {
            if (o instanceof ClientboundCustomPayloadPacket c && c.payload() instanceof AscensionSync s) last = s;
        }
        return last;
    }

    /**
     * A tier II win: one splitter and the tier II trophy for the loot recipient, who goes from tier I won to II. A recipient
     * offline at the death gets its splitter at the drop spot, owned, and no trophy (as no kill record).
     */
    @GameTest(template = CoreTests.FLOOR, batch = "b2a_win_tier2", timeoutTicks = 260)
    public static void tierTwoWinPaysASplitterAndATrophy(GameTestHelper h) {
        ServerPlayer a = Bosses2Tests.survivalPlayer(h, new Vec3(3.5, 2, 3.5));
        UUID away = UUID.randomUUID(); // a recipient who logged off before the death
        Progress.recordKill(a, FROST);
        FrostTitan boss = frostAt(h, AscensionTier.II);
        boss.creditDamage(a, boss.getMaxHealth() * 0.5f);
        boss.creditDamage(away, boss.getMaxHealth() * 0.2f);
        kill(boss);
        h.assertTrue(boss.ascensionTrophies().contains(a.getUUID()), "its trophy decided as it dies");
        h.assertFalse(boss.ascensionTrophies().contains(away), "no trophy for one offline");
        CoreTests.eq(h, 2, AscensionProgress.highest(a, FROST), "tier II won");
        h.succeedWhen(() -> {
            CoreTests.eq(h, 1, count(h, a, splitters()), "one splitter of the Frost Titan");
            CoreTests.eq(h, 1, count(h, a, trophy(AscensionTier.II)), "the tier II trophy");
            CoreTests.eq(h, 1, owned(h, away, splitters()), "the offline recipient's splitter at the drop spot");
            CoreTests.eq(h, 0, owned(h, away, anyTrophy()), "and no trophy");
            clearDrops(h);
            CoreTests.cleanUp(h, boss, a);
        });
    }

    /**
     * Two tier V wins: four splitters each time, the tier V trophy only the first time. Timed by the first boss's clock
     * (its 140-tick death scene runs on its own ticks), the second win waited for (its death scene over).
     */
    @GameTest(template = CoreTests.FLOOR, batch = "b2a_win_repeat", timeoutTicks = 480)
    public static void trophyOncePerTier(GameTestHelper h) {
        ServerPlayer a = Bosses2Tests.survivalPlayer(h, new Vec3(3.5, 2, 3.5));
        AscensionProgress.set(a, FROST, 4);
        FrostTitan first = frostAt(h, AscensionTier.V);
        BossClock clock = BossClock.of(h, first);
        first.creditDamage(a, first.getMaxHealth() * 0.5f);
        kill(first);
        FrostTitan[] second = new FrostTitan[1];
        clock.at(160, () -> {
            h.assertTrue(first.isRemoved(), "the first death scene is over");
            CoreTests.eq(h, 4, count(h, a, splitters()), "four splitters from the first win");
            CoreTests.eq(h, 1, count(h, a, trophy(AscensionTier.V)), "the tier V trophy");
            second[0] = frostAt(h, AscensionTier.V);
            second[0].creditDamage(a, second[0].getMaxHealth() * 0.5f);
            kill(second[0]);
            h.assertTrue(second[0].ascensionTrophies().isEmpty(), "no second trophy");
        });
        h.succeedWhen(() -> {
            h.assertTrue(second[0] != null && second[0].isRemoved(), "the second death scene is over");
            CoreTests.eq(h, 8, count(h, a, splitters()), "four more splitters");
            CoreTests.eq(h, 1, count(h, a, trophy(AscensionTier.V)), "still one trophy");
            CoreTests.eq(h, 5, AscensionProgress.highest(a, FROST), "tier V won");
            clearDrops(h);
            CoreTests.cleanUp(h, second[0], a);
            first.discard();
        });
    }

    /**
     * The group rule at tier V: a tier IV winner goes to V, a newcomer to I (tier II unlocked), a tier II winner who dealt
     * too little goes to III without rewards; both recipients get four splitters and the tier V trophy.
     */
    @GameTest(template = CoreTests.FLOOR, batch = "b2a_win_group", timeoutTicks = 260)
    public static void groupRuleAtTierFive(GameTestHelper h) {
        ServerPlayer veteran = Bosses2Tests.survivalPlayer(h, new Vec3(2.5, 2, 2.5));
        ServerPlayer newcomer = Bosses2Tests.survivalPlayer(h, new Vec3(13.5, 2, 2.5));
        ServerPlayer bystander = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 2.5));
        AscensionProgress.set(veteran, FROST, 4);
        AscensionProgress.set(bystander, FROST, 2);
        FrostTitan boss = frostAt(h, AscensionTier.V);
        boss.creditDamage(veteran, boss.getMaxHealth() * 0.4f);
        boss.creditDamage(newcomer, boss.getMaxHealth() * 0.4f);
        boss.creditDamage(bystander, boss.getMaxHealth() * 0.01f); // under the loot share (0.05)
        kill(boss);
        CoreTests.eq(h, 5, AscensionProgress.highest(veteran, FROST), "the veteran: IV to V");
        CoreTests.eq(h, 1, AscensionProgress.highest(newcomer, FROST), "the newcomer: tier I won");
        CoreTests.eq(h, AscensionTier.II, AscensionProgress.unlocked(newcomer, FROST), "tier II unlocked");
        CoreTests.eq(h, 3, AscensionProgress.highest(bystander, FROST), "the bystander still climbs: II to III");
        h.assertFalse(Progress.has(bystander, FROST), "but it is no kill of its");
        h.succeedWhen(() -> {
            CoreTests.eq(h, 4, count(h, veteran, splitters()), "the veteran's splitters");
            CoreTests.eq(h, 4, count(h, newcomer, splitters()), "the newcomer's splitters");
            CoreTests.eq(h, 0, owned(h, bystander.getUUID(), splitters()), "none for the bystander");
            CoreTests.eq(h, 1, count(h, veteran, trophy(AscensionTier.V)), "the veteran's trophy");
            CoreTests.eq(h, 1, count(h, newcomer, trophy(AscensionTier.V)), "the newcomer's trophy");
            CoreTests.eq(h, 0, owned(h, bystander.getUUID(), anyTrophy()), "none for the bystander");
            clearDrops(h);
            boss.discard();
            CoreTests.removePlayers(h, veteran, newcomer, bystander);
        });
    }

    /**
     * A tier I win pays no splitters and no trophy; a first kill unlocks tier II and says so. The progress is recorded
     * before the kill: after it, the kill alone would count as tier I won, and nothing would seem to rise.
     */
    @GameTest(template = CoreTests.FLOOR, batch = "b2a_win_tier1", timeoutTicks = 260)
    public static void tierOneWinUnlocksTierTwo(GameTestHelper h) {
        ServerPlayer a = Bosses2Tests.survivalPlayer(h, new Vec3(3.5, 2, 3.5));
        FrostTitan boss = frostAt(h, AscensionTier.I);
        boss.creditDamage(a, boss.getMaxHealth() * 0.5f);
        kill(boss);
        CoreTests.eq(h, 1, AscensionProgress.highest(a, FROST), "tier I won, not II");
        CoreTests.eq(h, AscensionTier.II, AscensionProgress.unlocked(a, FROST), "tier II unlocked");
        h.assertTrue(Progress.has(a, FROST), "its first kill");
        Component line = DifficultyVisibilityTests.sent(a, "ascension.celestialascent.unlocked");
        h.assertTrue(line != null, "told that tier II opened");
        Object[] args = ((TranslatableContents) line.getContents()).getArgs();
        h.assertTrue(args.length == 2 && args[1] instanceof Component c && c.getContents() instanceof TranslatableContents t
                && t.getKey().equals("ascension.celestialascent.tier_line") && "II".equals(t.getArgs()[0]), "it names tier II");
        h.succeedWhen(() -> {
            h.assertTrue(!boss.isAlive() && boss.isRemoved(), "the death scene is over");
            CoreTests.eq(h, 0, count(h, a, splitters()), "no splitters at tier I");
            CoreTests.eq(h, 0, count(h, a, anyTrophy()), "no trophy at tier I");
            clearDrops(h);
            CoreTests.removePlayers(h, a);
        });
    }

    /**
     * An add's death is no win (the Colossus's guards are minor bosses, at its tier): no progress stored, no splitters, no
     * trophy, though its kill counts as before. That first kill alone still tells the client (the Codex's front page) that
     * tier I is won.
     */
    @GameTest(template = CoreTests.FLOOR, batch = "b2a_win_minor", timeoutTicks = 260)
    public static void minorBossPaysNothingButItsKillSyncs(GameTestHelper h) {
        ServerPlayer a = Bosses2Tests.survivalPlayer(h, new Vec3(3.5, 2, 3.5));
        acceptsSync(a);
        FrostTitan boss = frostAt(h, AscensionTier.II);
        boss.setMinorBoss(true);
        boss.creditDamage(a, boss.getMaxHealth() * 0.5f);
        kill(boss);
        h.assertTrue(Progress.has(a, FROST), "its kill counts");
        CoreTests.eq(h, AscensionProgress.Entry.NONE, AscensionProgress.get(a).entry(FROST), "no win stored");
        h.assertTrue(boss.ascensionTrophies().isEmpty(), "no trophy");
        h.assertTrue(DifficultyVisibilityTests.sent(a, "ascension.celestialascent.unlocked") == null, "no tier announced");
        AscensionSync sync = lastSync(a);
        h.assertTrue(sync != null, "the first kill sends the client its tiers");
        CoreTests.eq(h, 1, sync.won().get(FROST), "tier I won, from the kill");
        h.succeedWhen(() -> {
            h.assertTrue(!boss.isAlive() && boss.isRemoved(), "the death scene is over");
            h.assertTrue(count(h, a, s -> s.is(Titans.CORES.get(Element.FROST).get())) > 0, "its normal loot");
            CoreTests.eq(h, 0, owned(h, a.getUUID(), splitters()), "no splitters from an add");
            CoreTests.eq(h, 0, owned(h, a.getUUID(), anyTrophy()), "no trophy from an add");
            clearDrops(h);
            CoreTests.removePlayers(h, a);
        });
    }

    /** The age {@link ItemEntity#setUnlimitedLifetime} gives: such an item never ages, so it never expires. */
    static int unlimitedAge(ServerLevel level) {
        ItemEntity probe = new ItemEntity(EntityType.ITEM, level);
        probe.setUnlimitedLifetime();
        return probe.getAge();
    }

    /** The drops owned by {@code owner} on the test's ground that match. */
    static List<ItemEntity> ownedDrops(GameTestHelper h, UUID owner, Predicate<ItemStack> what) {
        return h.getLevel().getEntitiesOfClass(ItemEntity.class, area(h), e -> owner.equals(e.getTarget()) && what.test(e.getItem()));
    }

    /**
     * A trophy is never lost to timing: a tier II win whose recipient's inventory is full leaves the trophy on the ground
     * at their feet for good (an unlimited lifetime), and a recipient dead at the payout gets theirs at the boss for good
     * too, though owned loot there lasts {@link CelestialBoss#OWNED_AT_BOSS_LIFESPAN}; the splitters keep their lifespans.
     */
    @GameTest(template = CoreTests.FLOOR, batch = "b2a_win_full", timeoutTicks = 260)
    public static void trophyOnTheGroundNeverExpires(GameTestHelper h) {
        ServerPlayer a = Bosses2Tests.survivalPlayer(h, new Vec3(3.5, 2, 3.5));
        ServerPlayer dead = Bosses2Tests.survivalPlayer(h, new Vec3(12.5, 2, 3.5));
        for (int i = 0; i < a.getInventory().items.size(); i++) a.getInventory().items.set(i, new ItemStack(Items.COBBLESTONE, 64));
        h.assertTrue(a.getInventory().getFreeSlot() < 0, "a full inventory");
        FrostTitan boss = frostAt(h, AscensionTier.II);
        boss.creditDamage(a, boss.getMaxHealth() * 0.5f);
        boss.creditDamage(dead, boss.getMaxHealth() * 0.3f);
        kill(boss);
        dead.setHealth(0); // dead when the loot comes: theirs drops at the boss
        int unlimited = unlimitedAge(h.getLevel());
        h.succeedWhen(() -> {
            h.assertTrue(boss.isRemoved(), "the death scene is over");
            List<ItemEntity> trophies = ownedDrops(h, a.getUUID(), trophy(AscensionTier.II)), splitters = ownedDrops(h, a.getUUID(), splitters());
            List<ItemEntity> deadTrophies = ownedDrops(h, dead.getUUID(), trophy(AscensionTier.II)), deadSplitters = ownedDrops(h, dead.getUUID(), splitters());
            CoreTests.eq(h, List.of(1, 1, 1, 1), List.of(trophies.size(), splitters.size(), deadTrophies.size(), deadSplitters.size()),
                    "a trophy and a splitter each, at the feet and at the boss");
            CoreTests.eq(h, unlimited, trophies.get(0).getAge(), "the trophy at a full inventory's feet never expires");
            h.assertTrue(splitters.get(0).getAge() != unlimited, "a splitter there keeps its lifespan");
            CoreTests.eq(h, unlimited, deadTrophies.get(0).getAge(), "the trophy at the boss never expires (its lifespan set after it)");
            h.assertTrue(deadSplitters.get(0).getAge() != unlimited, "a splitter at the boss keeps its lifespan");
            CoreTests.eq(h, CelestialBoss.OWNED_AT_BOSS_LIFESPAN, deadSplitters.get(0).lifespan, "the owned lifespan at the boss");
            clearDrops(h);
            CoreTests.removePlayers(h, a, dead);
        });
    }

    /**
     * A boss removed before its payout gives the trophy back: discarded after its death claimed the trophy and before the
     * end of its death scene paid it, it clears the claim for its recipient online, so the next win at that tier pays it.
     */
    @GameTest(template = CoreTests.FLOOR, batch = "b2a_win_removed", timeoutTicks = 100)
    public static void bossRemovedBeforeItsPayoutGivesTheTrophyBack(GameTestHelper h) {
        ServerPlayer a = Bosses2Tests.survivalPlayer(h, new Vec3(3.5, 2, 3.5));
        FrostTitan boss = frostAt(h, AscensionTier.II), next = null;
        try {
            boss.creditDamage(a, boss.getMaxHealth() * 0.5f);
            kill(boss);
            h.assertTrue(boss.ascensionTrophies().contains(a.getUUID()), "its trophy claimed as it dies");
            h.assertTrue(AscensionProgress.hasTrophy(a, FROST, AscensionTier.II), "the claim is stored");
            boss.discard(); // in its death scene: the payout never comes
            h.assertFalse(AscensionProgress.hasTrophy(a, FROST, AscensionTier.II), "the claim is cleared again");
            next = frostAt(h, AscensionTier.II);
            next.creditDamage(a, next.getMaxHealth() * 0.5f);
            kill(next);
            h.assertTrue(next.ascensionTrophies().contains(a.getUUID()), "the next win at tier II claims it");
        } finally {
            if (next != null) next.discard();
            CoreTests.cleanUp(h, boss, a);
        }
        h.succeed();
    }

    static final String NO_LOOT = "b2a_win_noloot";

    /**
     * With {@code doMobLoot} off the death drops nothing, the trophy included: the claim its death made is given back at the
     * end of the death scene, so a later win at that tier with loot pays it. Its own batch: the gamerule.
     */
    @GameTest(template = CoreTests.FLOOR, batch = NO_LOOT, timeoutTicks = 260)
    public static void noMobLootGivesTheClaimBack(GameTestHelper h) {
        ServerPlayer a = Bosses2Tests.survivalPlayer(h, new Vec3(3.5, 2, 3.5));
        h.getLevel().getGameRules().getRule(GameRules.RULE_DOMOBLOOT).set(false, h.getLevel().getServer());
        FrostTitan boss = frostAt(h, AscensionTier.II);
        boss.creditDamage(a, boss.getMaxHealth() * 0.5f);
        kill(boss);
        h.assertTrue(AscensionProgress.hasTrophy(a, FROST, AscensionTier.II), "claimed as it dies");
        h.startSequence()
                .thenWaitUntil(() -> h.assertTrue(boss.isRemoved(), "the death scene is over"))
                .thenExecute(() -> {
                    try {
                        CoreTests.eq(h, 0, owned(h, a.getUUID(), anyTrophy()), "no loot, no trophy");
                        h.assertFalse(AscensionProgress.hasTrophy(a, FROST, AscensionTier.II), "the claim is given back");
                    } finally {
                        restoreMobLoot(h.getLevel());
                        clearDrops(h);
                        CoreTests.removePlayers(h, a);
                    }
                })
                .thenSucceed();
    }

    @AfterBatch(batch = NO_LOOT)
    public static void restoreMobLoot(ServerLevel level) {
        level.getGameRules().getRule(GameRules.RULE_DOMOBLOOT).set(true, level.getServer());
    }

    /** A boss saved while dying keeps whose trophy comes with its loot. */
    @GameTest(template = CoreTests.FLOOR, batch = "b2a_win_save", timeoutTicks = 100)
    public static void dyingBossKeepsItsTrophiesOnASave(GameTestHelper h) {
        ServerPlayer a = Bosses2Tests.survivalPlayer(h, new Vec3(3.5, 2, 3.5));
        AscensionProgress.set(a, FROST, 2);
        FrostTitan boss = frostAt(h, AscensionTier.III);
        boss.creditDamage(a, boss.getMaxHealth() * 0.5f);
        kill(boss);
        CompoundTag tag = boss.saveWithoutId(new CompoundTag());
        CoreTests.eq(h, 1, tag.getList("AscensionTrophies", Tag.TAG_INT_ARRAY).size(), "saved");
        CoreTests.eq(h, 3, tag.getInt("DeathTier"), "the tier it died at is saved");
        FrostTitan back = Titans.FROST_TITAN.get().create(h.getLevel());
        back.load(tag);
        h.assertTrue(back.ascensionTrophies().contains(a.getUUID()), "loaded");
        CoreTests.cleanUp(h, boss, a);
        h.succeed();
    }

    static final String SWITCH = "b2a_win_switch";

    /**
     * The tier paid is the tier it died at: tiers switched off during the death scene change neither the splitters nor the
     * trophy that the win already recorded. (Drop time reading activeTier() would pay nothing and lose the trophy for good.)
     */
    @GameTest(template = CoreTests.FLOOR, batch = SWITCH, timeoutTicks = 260)
    public static void tierSwitchedOffDuringTheDeathSceneStillPays(GameTestHelper h) {
        ServerPlayer a = Bosses2Tests.survivalPlayer(h, new Vec3(3.5, 2, 3.5));
        AscensionProgress.set(a, FROST, 2);
        FrostTitan boss = frostAt(h, AscensionTier.III);
        boss.creditDamage(a, boss.getMaxHealth() * 0.5f);
        kill(boss);
        h.assertTrue(boss.ascensionTrophies().contains(a.getUUID()), "its trophy decided as it dies");
        ModConfig.ASCENSION_ENABLED.set(false);
        h.assertTrue(boss.activeTier() == AscensionTier.I, "tiers are off now");
        h.succeedWhen(() -> {
            h.assertTrue(boss.isRemoved(), "the death scene is over");
            CoreTests.eq(h, 2, count(h, a, splitters()), "the tier III splitters");
            CoreTests.eq(h, 1, count(h, a, trophy(AscensionTier.III)), "the tier III trophy");
            CoreTests.cleanUp(h, boss, a);
        });
    }

    @AfterBatch(batch = SWITCH)
    public static void restoreSwitch(ServerLevel level) {
        ModConfig.ASCENSION_ENABLED.set(true);
    }
}

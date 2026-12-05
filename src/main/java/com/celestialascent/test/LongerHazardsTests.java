package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.abyss.Abyss;
import com.celestialascent.abyss.VoidSovereign;
import com.celestialascent.boss.ArenaEditData;
import com.celestialascent.boss.BossAttack;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.Hazard;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.boss.difficulty.BossTuning;
import com.celestialascent.boss.difficulty.Preset;
import com.celestialascent.empire.Empire;
import com.celestialascent.empire.EnderColossus;
import com.celestialascent.stars.AstralSeraph;
import com.celestialascent.stars.NebulaLeviathan;
import com.celestialascent.stars.Stars;
import com.celestialascent.stars.SunHerald;
import com.celestialascent.titans.FrostTitan;
import com.celestialascent.titans.MagmaTitan;
import com.celestialascent.titans.StormTitan;
import com.celestialascent.titans.TideTitan;
import com.celestialascent.titans.Titans;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntSupplier;

/** Tier IV's longer hazards (B2a spec §1): every arena hazard and lingering zone x1.5, the damage per pulse kept. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class LongerHazardsTests {
    private LongerHazardsTests() {}

    static final String HAZARDS = "b2a_hazards";
    /**
     * The Storm Titan's static field test, apart from the other hazard tests: it runs longest (its field stands 300
     * ticks), and a failure among them cannot take its field or drawn effects with it.
     */
    static final String HAZARDS_STORM = "b2a_hazards_storm";

    /** A duration at tier III (its constant) and at tier IV (x1.5, rounded down), read through its accessor. */
    static void longer(GameTestHelper h, CelestialBoss boss, IntSupplier ticks, int base, String what) {
        boss.setAscensionTier(AscensionTier.III);
        CoreTests.eq(h, base, ticks.getAsInt(), what + " at III");
        boss.setAscensionTier(AscensionTier.IV);
        CoreTests.eq(h, (int) Math.floor(base * 1.5), ticks.getAsInt(), what + " at IV");
    }

    @GameTest(template = CoreTests.FLOOR, batch = HAZARDS)
    public static void titanDurationsAtTierFour(GameTestHelper h) {
        FrostTitan frost = Titans.FROST_TITAN.get().create(h.getLevel());
        longer(h, frost, frost::wallTicks, FrostTitan.WALL_TICKS, "glacier walls");
        longer(h, frost, frost::wallFallbackTicks, FrostTitan.WALL_FALLBACK_TICKS, "frost line");
        longer(h, frost, frost::spikeLinger, FrostTitan.SPIKE_LINGER, "frost spikes");
        longer(h, frost, frost::freezeFallbackTicks, FrostTitan.FREEZE_FALLBACK_TICKS, "frost field");
        TideTitan tide = Titans.TIDE_TITAN.get().create(h.getLevel());
        longer(h, tide, tide::tideTicks, TideTitan.TIDE_TICKS, "the tide");
        longer(h, tide, tide::tideFallbackTicks, TideTitan.TIDE_FALLBACK_TICKS, "tide field");
        StormTitan storm = Titans.STORM_TITAN.get().create(h.getLevel());
        longer(h, storm, storm::staticTicks, StormTitan.STATIC_TICKS, "static fields");
        MagmaTitan magma = Titans.MAGMA_TITAN.get().create(h.getLevel());
        longer(h, magma, magma::poolPulses, MagmaTitan.POOL_PULSES, "lava pool burns");
        longer(h, magma, magma::fistCrackTicks, MagmaTitan.FIST_CRACK_TICKS, "magma_fist's crack");
        longer(h, magma, magma::crackFallbackTicks, MagmaTitan.CRACK_FALLBACK_TICKS, "a refused crack line");
        h.succeed();
    }

    /**
     * The Storm Titan's static field, as it plays at tier IV: its hazard stands 300 ticks, not 200, still stands (drawn
     * too) where it would have gone at tier I, and goes with its drawn effects once its own time runs out (it outlives
     * its attack, which persists).
     */
    @GameTest(template = CoreTests.FLOOR, batch = HAZARDS_STORM, timeoutTicks = 500)
    public static void staticFieldLastsLongerAtTierFour(GameTestHelper h) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 5.5));
        StormTitan boss = MoreAddsTests.inStage(h, Titans.STORM_TITAN.get(), 1, new BlockPos(8, 2, 11));
        boss.setNoAi(false);
        boss.setSkyCalm(true);
        boss.retune(BossTuning.legacy());
        boss.setAscensionTier(AscensionTier.IV);
        AiRuleTests.idle(boss);
        AiRuleTests.pin(boss, p);
        h.onEachTick(() -> p.setHealth(p.getMaxHealth())); // the field under it stings it all its life
        BossClock clock = BossClock.of(h, boss);
        long[] life = {-1}, from = {-1};
        clock.at(5, () -> boss.forceAttack("static_field", p));
        h.onEachTick(() -> {
            if (life[0] >= 0 || boss.staticFields().isEmpty()) return;
            Hazard field = boss.staticFields().get(0);
            from[0] = h.getLevel().getGameTime();
            life[0] = field.until() - from[0];
        });
        clock.at(80, () -> {
            h.assertTrue(life[0] >= 0, "a static field stood");
            CoreTests.eq(h, (long) Math.floor(StormTitan.STATIC_TICKS * 1.5), life[0], "its ticks at tier IV");
            AiRuleTests.idle(boss); // its attack is over (its cooldown set): no second field
        });
        h.onEachTick(() -> {
            if (from[0] < 0) return;
            long age = h.getLevel().getGameTime() - from[0];
            if (age == StormTitan.STATIC_TICKS + 5) {
                h.assertTrue(boss.staticFieldStands(), "the fields still stand past tier I's time");
                h.assertFalse(boss.staticFieldFx().isEmpty(), "and are still drawn");
            } else if (age == life[0] + 5) {
                h.assertFalse(boss.staticFieldStands(), "the fields went once their time ran out");
                CoreTests.eq(h, java.util.List.of(), boss.staticFieldFx(), "their drawn effects stopped with them");
                AiRuleTests.unpin(boss);
                CoreTests.cleanUp(h, boss, p);
                h.succeed();
            }
        });
    }

    /** The Magma Titan's lava pool at tier IV: seven burns on the burn clock, its backstop 7 x 20 + 21 ticks. */
    @GameTest(template = CoreTests.FLOOR, batch = HAZARDS, timeoutTicks = 200)
    public static void lavaPoolBurnsLongerAtTierFour(GameTestHelper h) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 5.5));
        MagmaTitan boss = MoreAddsTests.inStage(h, Titans.MAGMA_TITAN.get(), 1, new BlockPos(8, 2, 11));
        boss.setNoAi(false);
        boss.setHeatCalm(true);
        boss.retune(BossTuning.legacy());
        boss.setAscensionTier(AscensionTier.IV);
        AiRuleTests.idle(boss);
        AiRuleTests.pin(boss, p);
        BossClock clock = BossClock.of(h, boss);
        long[] life = {-1};
        int[] burns = {-1};
        clock.at(5, () -> boss.forceAttack("lava_pool", p));
        h.onEachTick(() -> {
            if (life[0] >= 0 || boss.pools().isEmpty()) return;
            life[0] = boss.pools().get(0).until() - h.getLevel().getGameTime();
            burns[0] = boss.poolBurnsLeft().get(0);
        });
        clock.at(60, () -> {
            AiRuleTests.unpin(boss);
            CoreTests.cleanUp(h, boss, p);
            h.assertTrue(life[0] >= 0, "a pool stood");
            CoreTests.eq(h, 7, burns[0], "burns left as it wells up");
            CoreTests.eq(h, (long) (7 * MagmaTitan.POOL_EVERY + MagmaTitan.BURN_EVERY + 1), life[0], "its backstop");
            h.succeed();
        });
    }

    /**
     * The Frost Titan's glacier walls at tier IV. Their arena group, read from the saved arena record (the site, not
     * {@code wallTicks()}), ends 900 ticks after they rise. They stand longer than glacier_wall's 500 cooldown, and a new
     * wall crossing a standing one would rise on its top, so from tier IV glacier_wall waits while any of them stand, and
     * may start once they are gone; at tier I it may start with them standing, as before. The target stands due south of
     * the titan: then its walls run north, south-east and south-west, and end in the gaps round the floor, clear of the
     * batch's other tests (the reason every other wall test has a batch of its own). They stand one tick.
     */
    @GameTest(template = CoreTests.FLOOR, batch = HAZARDS, timeoutTicks = 200)
    public static void frostWallsWaitForTheirWallsFromTierFour(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 14.5));
        FrostTitan boss = FrostTitanTests.titan(h, new BlockPos(8, 1, 8), 1); // in the floor: it cannot walk off its spot
        AiRuleTests.pin(boss, p);
        boss.setTarget(p);
        AiRuleTests.idle(boss);
        boss.setAscensionTier(AscensionTier.IV);
        BossAttack wall = boss.attack("glacier_wall");
        BossClock clock = BossClock.of(h, boss);
        clock.at(5, () -> boss.forceAttack(wall, p));
        boolean[] checked = {false};
        h.onEachTick(() -> {
            if (checked[0] || !boss.wallsStand()) return;
            checked[0] = true;
            try {
                long now = h.getLevel().getGameTime();
                List<Long> ends = frostLayerEnds(h, boss);
                h.assertFalse(ends.isEmpty(), "the walls are arena edits tagged frost");
                long expected = (long) Math.floor(FrostTitan.WALL_TICKS * 1.5);
                for (long end : ends) h.assertTrue(Math.abs(end - now - expected) <= 1, "the walls' group ends " + expected + " ticks on, not " + (end - now));
                boss.setCooldown(wall, 0);
                h.assertFalse(boss.canStart(wall, p), "tier IV: no new walls while its walls stand");
                boss.setAscensionTier(AscensionTier.I);
                h.assertTrue(boss.canStart(wall, p), "tier I: new walls while its walls stand, as before");
                boss.setAscensionTier(AscensionTier.IV);
                boss.arena().expire(FrostTitan.FROST);
                h.assertFalse(boss.wallsStand(), "the walls are gone");
                h.assertTrue(boss.canStart(wall, p), "tier IV: new walls once they are gone");
            } finally {
                AiRuleTests.unpin(boss);
                CoreTests.cleanUp(h, boss, p);
            }
            h.succeed();
        });
    }

    /** When the boss's arena edits tagged {@link FrostTitan#FROST} end, one entry per layer, read from the saved record. */
    static List<Long> frostLayerEnds(GameTestHelper h, CelestialBoss boss) {
        CompoundTag saved = ArenaEditData.get(h.getLevel()).save(new CompoundTag(), h.getLevel().registryAccess());
        ListTag bosses = saved.getList("Bosses", Tag.TAG_COMPOUND);
        List<Long> out = new ArrayList<>();
        for (int b = 0; b < bosses.size(); b++) {
            CompoundTag t = bosses.getCompound(b);
            if (!boss.getUUID().equals(t.getUUID("Boss"))) continue;
            ListTag tags = t.getList("Tags", Tag.TAG_STRING);
            int[] layerTag = t.getIntArray("LayerTag");
            long[] expires = t.getLongArray("LayerExpires");
            for (int i = 0; i < layerTag.length; i++) {
                if (layerTag[i] >= 0 && FrostTitan.FROST.equals(tags.getString(layerTag[i]))) out.add(expires[i]);
            }
        }
        return out;
    }

    @GameTest(template = CoreTests.FLOOR, batch = HAZARDS)
    public static void empireStarsAndVoidDurationsAtTierFour(GameTestHelper h) {
        EnderColossus colossus = Empire.COLOSSUS.get().create(h.getLevel());
        longer(h, colossus, colossus::riftTicks, EnderColossus.RIFT_TICKS, "rift_storm's rifts");
        AstralSeraph seraph = Stars.SERAPH.get().create(h.getLevel());
        longer(h, seraph, seraph::wellTicks, AstralSeraph.WELL_TICKS, "radiant well");
        NebulaLeviathan leviathan = Stars.LEVIATHAN.get().create(h.getLevel());
        longer(h, leviathan, leviathan::riftTicks, NebulaLeviathan.RIFT_TICKS, "nebula rifts");
        SunHerald herald = Stars.HERALD.get().create(h.getLevel());
        longer(h, herald, herald::patchTicks, SunHerald.PATCH_TICKS, "stage sun fire");
        longer(h, herald, herald::rainFireTicks, SunHerald.RAIN_FIRE_TICKS, "rain sun fire");
        VoidSovereign sovereign = Abyss.VOID_SOVEREIGN.get().create(h.getLevel());
        longer(h, sovereign, sovereign::collapseHold, VoidSovereign.COLLAPSE_HOLD, "collapse pits");
        CoreTests.eq(h, 541, VoidSovereign.THRONE_SPAN, "the throne's span at tier I");
        IntSupplier span = () -> (int) (sovereign.ringRestoreAt(0) + 1 - (sovereign.ringCrumbleAt(0) - VoidSovereign.THRONE_WARN));
        longer(h, sovereign, span, VoidSovereign.THRONE_SPAN, "the throne");
        sovereign.setAscensionTier(AscensionTier.III);
        CoreTests.eq(h, VoidSovereign.THRONE_HOLD, sovereign.throneHold(), "the hold at III");
        sovereign.setAscensionTier(AscensionTier.IV);
        CoreTests.eq(h, 310, sovereign.throneHold(), "the hold at IV: 40 + 811 - 541");
        CoreTests.eq(h, (long) VoidSovereign.THRONE_STEP, sovereign.ringCrumbleAt(1) - sovereign.ringCrumbleAt(0), "the rings' beat stays");
        h.succeed();
    }

    /** The Colossus's rifts at tier IV: still open 200 ticks after they opened (they close at 160 at tier I), gone at 250. */
    @GameTest(template = CoreTests.FLOOR, batch = HAZARDS, timeoutTicks = 360)
    public static void colossusRiftsLastLongerAtTierFour(GameTestHelper h) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 3.5));
        EnderColossus boss = MoreAddsTests.inStage(h, Empire.COLOSSUS.get(), 2, new BlockPos(8, 2, 11));
        boss.setNoAi(false);
        boss.retune(BossTuning.legacy());
        boss.setAscensionTier(AscensionTier.IV);
        AiRuleTests.idle(boss);
        AiRuleTests.pin(boss, p);
        h.onEachTick(() -> p.setHealth(p.getMaxHealth())); // fifteen bullets come for it, not one may end the test early
        BossClock clock = BossClock.of(h, boss);
        int impact = 5 + boss.attack("rift_storm").impactTick() + 1;
        clock.at(5, () -> boss.forceAttack("rift_storm", p));
        clock.at(impact + 2, () -> h.assertFalse(boss.riftSpots().isEmpty(), "the rifts opened"));
        clock.at(impact + 200, () -> h.assertFalse(boss.riftSpots().isEmpty(), "open 200 ticks on at tier IV"));
        clock.at(impact + 250, () -> {
            boolean gone = boss.riftSpots().isEmpty();
            AiRuleTests.unpin(boss);
            CoreTests.cleanUp(h, boss, p);
            h.assertTrue(gone, "closed after 240 ticks");
            h.succeed();
        });
    }

    /**
     * The throne's respite at tier I: its cooldown's rest as it ends, 900 - (541 - 19) under Standard, 720 - 522 under
     * Finale; in tier V's rage under Finale the same at the rage's pace, 576 (900 x 0.8 x 0.8) - 522.
     */
    private static final int RESPITE_STANDARD = 378, RESPITE_FINALE = 198, RESPITE_RAGE_FINALE = 54;
    /** Ticks a respite test's loaded throne has left when it is loaded. */
    private static final int RESPITE_LEAD = 10;
    /** setupTicks for a throne loaded {@link #RESPITE_LEAD} ticks before its end at tier IV (811 ticks after its start). */
    private static final int RESPITE_SETUP = VoidSovereign.THRONE_SPAN * 3 / 2;

    /** What a respite test checks on the tick a loaded throne ended: the throne's cooldown then, before the end, and the ticks the end came late. */
    private interface EndCheck {
        void at(int read, int before, long late);
    }

    /**
     * A loaded throne, watched to its end. {@link #load} puts in a Void Sovereign (in stage 2: no darkness over the batch's
     * other tests; the throne's clock does not depend on the stage) whose throne ends {@link #RESPITE_LEAD} ticks after the
     * load, no ring crumbled: each would come too late after the load and is skipped, so nothing breaks, warns or hurts.
     * Its attacks idle, pinned on the test's player. Made when the test sets up (callbacks never register callbacks); the
     * check runs once, on the first tick the Sovereign has ticked on or past the throne's end (it may start ticking late:
     * {@link BossClock}), after the end, and cleans up whatever it finds.
     */
    private static final class LoadedThrone {
        private VoidSovereign boss;
        private int set;
        private long end;

        LoadedThrone(GameTestHelper h, ServerPlayer p, EndCheck check) {
            boolean[] ran = {false};
            h.onEachTick(() -> {
                if (ran[0] || boss == null || boss.tickCount == 0 || h.getLevel().getGameTime() < end) return;
                ran[0] = true;
                try {
                    // a cooldown loses one on each of the Sovereign's ticks, the end's too (before its throne's tick)
                    int before = Math.max(0, set - boss.tickCount);
                    check.at(boss.cooldownLeft(boss.attack("abyssal_throne")), before, h.getLevel().getGameTime() - end);
                } finally {
                    AiRuleTests.unpin(boss);
                    CoreTests.cleanUp(h, boss, p);
                }
                h.succeed();
            });
        }

        /**
         * Loads the Sovereign now, at {@code tier} under {@code preset}'s pace, its throne's cooldown set to read
         * {@code before} on the tick the throne ends (0: none, as after a reload: the cooldowns are not saved).
         */
        void load(GameTestHelper h, ServerPlayer p, AscensionTier tier, Preset preset, int before) {
            load(h, p, tier, preset, before, false);
        }

        /** The same, saved in its rage ({@code rage}: its tag's "Rage", as a reload of a Sovereign in its rage). */
        void load(GameTestHelper h, ServerPlayer p, AscensionTier tier, Preset preset, int before, boolean rage) {
            BlockPos at = new BlockPos(8, 1, 8);
            long ago = tier.longer(VoidSovereign.THRONE_SPAN) - RESPITE_LEAD;
            CompoundTag tag = VoidSovereignTests.throneTag(h, at, ago, 0);
            if (rage) tag.putBoolean("Rage", true);
            boss = VoidSovereignTests.sovereign(h, at, 1, tag);
            boss.setAscensionTier(tier);
            boss.retune(BossTuning.forPreset(preset));
            CoreTests.eq(h, rage, boss.rage(), "the loaded Sovereign's rage");
            AiRuleTests.pin(boss, p);
            boss.setTarget(p);
            AiRuleTests.idle(boss);
            end = boss.ringRestoreAt(0) + 1;
            CoreTests.eq(h, h.getLevel().getGameTime() + RESPITE_LEAD, end, "the loaded throne's end");
            set = before > 0 ? before + RESPITE_LEAD : 0;
            boss.setCooldown(boss.attack("abyssal_throne"), set);
        }
    }

    /**
     * From tier IV the throne's respite is tier I's at the same pace (Task 10 fix): under Standard the cooldown left as a
     * throne of 811 ticks ends (the 108 its own cooldown leaves: 900 - (811 - 19)) is raised to 378 on that tick.
     */
    @GameTest(template = CoreTests.FLOOR, batch = HAZARDS, setupTicks = RESPITE_SETUP, timeoutTicks = 200)
    public static void throneRespiteAtTierFourIsTierOnes(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 3.5));
        LoadedThrone throne = new LoadedThrone(h, p, (read, before, late) -> // late: 0 unless the Sovereign ticked first past the end
                CoreTests.eq(h, (int) Math.max(before, RESPITE_STANDARD - late), read, "tier IV, Standard: the throne's cooldown as it ends (" + before + " before)"));
        throne.load(h, p, AscensionTier.IV, Preset.STANDARD, 108);
    }

    /**
     * The same under Finale (pace 0.8): the throne's cooldown (720) is gone before a throne of 811 ticks ends, or 0 after a
     * reload; it is 198 on the tick the throne ends.
     */
    @GameTest(template = CoreTests.FLOOR, batch = HAZARDS, setupTicks = RESPITE_SETUP, timeoutTicks = 200)
    public static void throneRespiteAtTierFourUnderFinale(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 3.5));
        LoadedThrone throne = new LoadedThrone(h, p, (read, before, late) ->
                CoreTests.eq(h, (int) Math.max(before, RESPITE_FINALE - late), read, "tier IV, Finale: the throne's cooldown as it ends (" + before + " before)"));
        throne.load(h, p, AscensionTier.IV, Preset.FINALE, 0);
    }

    /**
     * In tier V's rage the respite follows the rage's pace (Task 11): under Finale the throne's cooldown as its attack ends
     * is 576 (900 x 0.8 x 0.8, the throne a threat), gone before a throne of 811 ticks ends; on that tick it is raised to
     * tier I's respite at that pace, 576 - 522 = 54. The Sovereign is loaded in its rage (its health full: the rage stays
     * once begun).
     */
    @GameTest(template = CoreTests.FLOOR, batch = HAZARDS, setupTicks = RESPITE_SETUP, timeoutTicks = 200)
    public static void throneRespiteInRageFollowsTheRagePace(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 3.5));
        LoadedThrone throne = new LoadedThrone(h, p, (read, before, late) ->
                CoreTests.eq(h, (int) Math.max(before, RESPITE_RAGE_FINALE - late), read, "tier V in rage, Finale: the throne's cooldown as it ends (" + before + " before)"));
        throne.load(h, p, AscensionTier.V, Preset.FINALE, 0, true);
    }

    /**
     * Below tier IV a throne's end leaves its cooldown alone: at tier III after a reload (its cooldown 0, not saved) it stays
     * 0, where from tier IV it would be raised to the respite.
     */
    @GameTest(template = CoreTests.FLOOR, batch = HAZARDS, setupTicks = VoidSovereign.THRONE_SPAN, timeoutTicks = 200)
    public static void throneRespiteBelowTierFourIsLeftAlone(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 3.5));
        LoadedThrone throne = new LoadedThrone(h, p, (read, before, late) ->
                CoreTests.eq(h, 0, read, "tier III: the throne's cooldown as it ends after a reload, unchanged"));
        throne.load(h, p, AscensionTier.III, Preset.STANDARD, 0);
    }

    /**
     * Tier I keeps its respite as it was. A real abyssal_throne under Standard: as its attack ends (on its last tick, 19
     * after its impact) its cooldown is 900, and what that has left when the throne ends 522 ticks later is exactly 378,
     * {@link #RESPITE_STANDARD}, the respite tier IV keeps. Then a throne loaded at tier I with that rest left as it ends:
     * the end leaves it unchanged.
     * The real throne goes before its first ring crumbles (its rings reach out to 18 blocks, over the batch's other tests).
     */
    @GameTest(template = CoreTests.FLOOR, batch = HAZARDS, setupTicks = VoidSovereign.THRONE_SPAN, timeoutTicks = 200)
    public static void throneRespiteAtTierOneIsWhatItsCooldownLeaves(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 3.5));
        VoidSovereign fighting = VoidSovereignTests.sovereign(h, new BlockPos(8, 1, 8), 1);
        fighting.retune(BossTuning.forPreset(Preset.STANDARD));
        AiRuleTests.pin(fighting, p);
        fighting.setTarget(p);
        AiRuleTests.idle(fighting);
        BossAttack a = fighting.attack("abyssal_throne");
        LoadedThrone throne = new LoadedThrone(h, p, (read, before, late) ->
                CoreTests.eq(h, before, read, "tier I: the throne's cooldown as it ends, unchanged"));
        BossClock.of(h, fighting).at(5, () -> fighting.forceAttack(a, p));
        boolean[] measured = {false};
        h.onEachTick(() -> {
            if (measured[0] || !fighting.throneRunning() || fighting.currentAttack() != null) return;
            measured[0] = true; // its attack ended on this tick, its cooldown written; its throne runs on
            int left = fighting.cooldownLeft(a);
            long throneLeft = fighting.ringRestoreAt(0) + 1 - h.getLevel().getGameTime();
            AiRuleTests.unpin(fighting);
            fighting.discard();
            CoreTests.eq(h, 900, left, "its cooldown as its attack ends");
            int respite = (int) (left - throneLeft);
            CoreTests.eq(h, RESPITE_STANDARD, respite, "tier I's respite (the throne's end " + throneLeft + " ticks on)");
            throne.load(h, p, AscensionTier.I, Preset.STANDARD, respite);
        });
    }
}

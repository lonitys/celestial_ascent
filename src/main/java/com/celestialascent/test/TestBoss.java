package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.BossAttack;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.titans.Titans;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.BossEvent;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;

/**
 * A minimal ground boss for framework tests, registered nowhere: it borrows the Frost Titan's entity type (its
 * attributes, its size), so no registry, renderer, lang, guide, timings or animation check ever sees it, and the tests
 * that walk the registered bosses never meet it. Made with {@code new TestBoss(level)} and added to the level by the
 * test, which discards it at its end. It is never saved ({@link #shouldBeSaved}): loaded again it would come back as a
 * Frost Titan. That does not make an unload drop it: vanilla stores and unloads only the entities that are saved
 * ({@code PersistentEntitySectionManager.storeChunkSections}), so on a chunk unload it stays in memory in its section,
 * neither tracked nor ticking (and out of reach of every entity search), and is back as the chunk comes into reach
 * again. A test that fails before its discard leaves it to {@link FailedTestCleanup}'s sweep, while its chunk is still
 * loaded. Never reload it.
 * <ul>
 * <li>No anti-air move, no gap closer: the AI rules fall back to the framework's own answers (the grounding pulse for a
 *     flier).</li>
 * <li>One short melee test attack, {@code test_swipe}, without animation.</li>
 * <li>It counts its {@link #passiveTick} and {@link #auraTick} calls.</li>
 * </ul>
 */
public final class TestBoss extends CelestialBoss {
    /** How often each hook ran (server ticks). */
    int passiveTicks, auraTicks;

    public TestBoss(Level level) {
        super(Titans.FROST_TITAN.get(), level);
    }

    @Override
    public ResourceLocation bossId() {
        return ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "test_boss");
    }

    @Override
    public double baseMaxHealth() {
        return 300;
    }

    @Override
    protected BossEvent.BossBarColor barColor() {
        return BossEvent.BossBarColor.WHITE;
    }

    @Override
    protected void registerAttacks() {
        attacks.add(BossAttack.of("test_swipe").range(0, 3).cooldown(60).weight(10).windup(10).active(2).recovery(8).noAnimation()
                .onImpact((b, t, i) -> {
                    if (t != null && distanceTo(t) < 4) hitTarget(t, 2);
                }));
    }

    @Override
    protected void passiveTick(LivingEntity target) {
        passiveTicks++;
    }

    @Override
    protected void auraTick(LivingEntity target) {
        auraTicks++;
    }

    /** Never saved: it would load again as the Frost Titan whose entity type it borrows. */
    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    /** Staggers it now (as a completed ultimate would). */
    void staggerForTest() {
        staggerNow();
    }
}

package com.celestialascent.ascendant;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.BossTimings;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.trial.RunLinked;
import com.celestialascent.trial.TrialRewards;
import com.celestialascent.trial.TrialRun;
import com.celestialascent.trial.TrialRuns;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * The First Ascendant (B3 spec §2, B3a decisions E and F), the knight of the Zenith and the ladder's eleventh boss. Five
 * stages: the four realm phases, Elements, Ender, Stars and Void ({@code phase()} 0 to 3), and the ascended form (4, B3b).
 * In B3a the fight ends at the break, 40 % ({@link #ENDS_AT_BREAK}). He is linked to his Zenith run by his own saved
 * {@link #runId()} (decision E9), never by rushRun: he keeps his loot and records. Tasks 10 to 16 give him his kit, his
 * realms and his echoes.
 */
public class FirstAscendant extends CelestialBoss implements RunLinked {
    public static final double BASE_HEALTH = 4000;
    /**
     * B3a's temporary end (decision A): reaching the break kills him instead of starting stage 5's TRANSITION, with the
     * normal DEATH scene and his full loot, credited to the player who dealt the blow. B3b removes this constant and the two
     * places that read it ({@link #finalDamage}, {@link #customServerAiStep}) when it builds the armour break.
     */
    public static final boolean ENDS_AT_BREAK = true;
    /** The break: the share of his max health where stage 5 begins (his last threshold). */
    public static final float BREAK = 0.40f;
    /** Stage 5's index, the ascended form (B3b); the bound sky ends there. */
    public static final int ASCENDED = 4;
    /** His echoes at a time (decision E10), x1.5 from tier IV on through {@link #scaledCap}. */
    public static final int ECHO_CAP = 3;

    private static final float[] THRESHOLDS = CelestialBoss.stagesOf("first_ascendant");

    private @Nullable UUID runId;

    public FirstAscendant(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        this.xpReward = 6000;
    }

    /** As the Void Sovereign's (decision E1), with his health. */
    public static AttributeSupplier.Builder attributes() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, BASE_HEALTH).add(Attributes.ATTACK_DAMAGE, 24)
                .add(Attributes.MOVEMENT_SPEED, 0.27).add(Attributes.ARMOR, 25).add(Attributes.ARMOR_TOUGHNESS, 15)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0).add(Attributes.FOLLOW_RANGE, 64).add(Attributes.STEP_HEIGHT, 2.0);
    }

    @Override public ResourceLocation bossId() { return ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "first_ascendant"); }
    @Override public double baseMaxHealth() { return BASE_HEALTH; }
    @Override protected BossEvent.BossBarColor barColor() { return BossEvent.BossBarColor.YELLOW; }
    @Override protected float[] phaseThresholds() { return THRESHOLDS; }

    /** Task 10 fills his base kit; Tasks 11 to 14 his realms' moves. */
    @Override
    protected void registerAttacks() {
    }

    /** His echoes are his own (Task 15): the framework's stage-change minions stay off. */
    @Override protected boolean minionsOnStageChange() { return false; }

    /** No stage growth (decision E4h): B3b's ascended form scales him its own way. */
    @Override public float stageSize() { return 1; }
    @Override public float stageScale(float partialTick) { return 1; }
    @Override protected void exportStageSize(BossTimings.Extras x) { x.point("stage_size", 1.0, 1.0, 1.0); }

    /** The most echoes alive at his tier: 3, from tier IV on 4. */
    public int echoCap() {
        return scaledCap(ECHO_CAP);
    }

    // ---- the run link (decision E9) ----------------------------------------------------------

    @Override public @Nullable UUID runId() { return runId; }
    @Override public void setRunId(@Nullable UUID run) { this.runId = run; }

    /**
     * In a Zenith run (B3a decision H) each participant's loot goes through the Trial's give/owe path: only to one still
     * active in the run, alive and inside the arena at the payout. Their loot is never dropped (the inventory, else owed); the
     * XP orbs, and the plain loot drop when no participant qualifies, still land at the drop spot as for any boss, and
     * {@code TrialFlow.end} discards what is left. Summoned outside a run: as every boss.
     */
    @Override
    protected void giveLoot(ServerLevel sl, UUID id, @Nullable ServerPlayer sp, boolean here, ItemStack stack) {
        if (runId == null) {
            super.giveLoot(sl, id, sp, here, stack);
            return;
        }
        TrialRun run = TrialRuns.get(sl.getServer()).byId(runId);
        if (run == null || sp == null || !sp.isAlive() || !run.isActive(id) || !sp.level().dimension().equals(run.arena().level())
                || !run.arena().inside(sp.position())) {
            return;
        }
        TrialRewards.giveOrOwe(sp, stack);
    }

    // ---- the temporary end (decision A) ------------------------------------------------------

    /** Whether his health is at or below the break while the temporary end holds. */
    public boolean pastTheBreak() {
        return ENDS_AT_BREAK && getHealth() / getMaxHealth() <= BREAK + PHASE_EPSILON;
    }

    /**
     * A hit that would take him to the break or below takes all his health instead (B3a): he dies of that hit, so the
     * kill, the DEATH scene and the loot are the blow's, and no TRANSITION to stage 5 begins. Absorption comes off the
     * returned amount after this step, so the blow takes his absorption hearts too: they cannot keep him up until his
     * next AI step.
     */
    @Override
    public float finalDamage(DamageSource src, float damage) {
        float lost = super.finalDamage(src, damage);
        if (ENDS_AT_BREAK && !level().isClientSide && lost > 0 && (getHealth() - lost) / getMaxHealth() <= BREAK + PHASE_EPSILON) {
            return getHealth() + getAbsorptionAmount();
        }
        return lost;
    }

    /** Health set below the break some other way (a command): the fight ends at the next AI step, before any stage change. */
    @Override
    protected void customServerAiStep() {
        if (pastTheBreak() && !isDeadOrDying()) {
            hurt(damageSources().genericKill(), Float.MAX_VALUE);
            return;
        }
        super.customServerAiStep();
    }

    // ---- saving ------------------------------------------------------------------------------

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (runId != null) tag.putUUID("RunId", runId);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        runId = tag.hasUUID("RunId") ? tag.getUUID("RunId") : null;
    }
}

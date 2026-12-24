package com.celestialascent.ascendant.finale;

import com.celestialascent.ascendant.realm.ElementsRealm;
import com.celestialascent.ascendant.realm.RealmHost;
import com.celestialascent.boss.Telegraph;
import com.celestialascent.core.Fx2;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.function.Predicate;

/**
 * What his ascended form (its state {@link Finale}, its flight {@link FinaleMotion}, its moves) asks of the First
 * Ascendant beyond what his realms ask ({@link RealmHost}); he implements it. The framework's own public calls (his
 * scene, navigation, gravity, size, target) come through {@link RealmHost#boss()}.
 */
public interface FinaleHost extends RealmHost {
    /** His ascended form's state, one for his whole life. */
    Finale finale();

    /** His form's scale: 1 the knight, up to FirstAscendant.GIANT_SCALE. */
    float formScale();

    void setFormScale(float scale);

    /** Moves him by {@code by} with vanilla's collision (MoverType.SELF): a scripted move, never through a block. */
    void moveSelf(Vec3 by);

    /**
     * A real effect as if it had started {@code elapsed} ticks ago (CelestialBoss.fxStartedAgo): an instant beam stands at
     * its full reach and width from its first tick, so what is drawn is what hits.
     */
    Fx2.Handle fxStartedAgo(Fx2.Spec spec, int elapsed);

    /**
     * His shadow (the Void realm's Shadow Trail, VoidRealm.leaveShadow): {@code zone} strikes again 40 ticks later with that
     * hit's damage and class, reaching {@code up} over it; in stage 5 only for a run that took a Shadow Echo charge.
     */
    void leaveShadow(Telegraph zone, float damage, boolean hazard, double up);

    /** {@link #leaveShadow(Telegraph, float, boolean, double)} of a pattern of several zones, each player once. */
    void leaveShadow(List<Telegraph> zones, float damage, boolean hazard, double up);

    /**
     * {@link #leaveShadow(Telegraph, float, boolean, double)} reaching {@code down} under the zone too, as its hit's column
     * did ({@link FinaleMoves#columnDepth}): the shadow strikes the column its hit struck.
     */
    void leaveShadow(Telegraph zone, float damage, boolean hazard, double down, double up);

    /**
     * What element {@code el} does to {@code e}, struck by {@code damage} (the Elements realm's rider, ElementsRealm.elementOn):
     * frost slows, the tide throws away from {@code from}, the storm jumps to the nearest other player that {@code jumpTo}
     * accepts, magma burns. The caller's attack must have made a fresh record as it started ({@link RealmHost#freshStrikes},
     * as {@link FinaleMoves#begin} does), or the last attack's spent jump suppresses this one's.
     */
    void elementOn(ElementsRealm.Element el, LivingEntity e, float damage, Vec3 from, Predicate<? super Player> jumpTo);

    /**
     * Runs {@code r} as his ultimate's damage (CelestialBoss.asUltimate): Steadfast sees it as ultimate damage; the
     * one-shot cap applies as to every hit of his.
     */
    void ultimateHit(Runnable r);
}

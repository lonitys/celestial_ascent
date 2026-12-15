package com.celestialascent.ascendant.finale;

import com.celestialascent.ascendant.realm.RealmHost;
import com.celestialascent.boss.Telegraph;
import net.minecraft.world.phys.Vec3;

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
     * His shadow (the Void realm's Shadow Trail, VoidRealm.leaveShadow): {@code zone} strikes again 40 ticks later with that
     * hit's damage and class, reaching {@code up} over it; in stage 5 only for a run that took a Shadow Echo charge.
     */
    void leaveShadow(Telegraph zone, float damage, boolean hazard, double up);
}

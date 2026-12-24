package com.celestialascent.client;

import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.cache.object.GeoBone;

/**
 * Evolution parts of boss and armor models: bones named {@code stage<k>_*} are shown from stage k on (2 to 5,
 * evolution.Stages.boneStage; see tools/art). Newly shown parts can be scaled in (grow).
 */
public final class StageBones {
    private StageBones() {}

    /**
     * {@code scale} false leaves the shown parts' scale as it is (a layer's re-render, client.BossRenderer and
     * armor.client.CelestialArmorRenderer: it draws the scale the model's own pass set).
     */
    public static void apply(BakedGeoModel model, int stage, float grow2, float grow3, boolean scale) {
        for (GeoBone b : model.topLevelBones()) visit(b, stage, grow2, grow3, scale);
    }

    private static void visit(GeoBone b, int stage, float grow2, float grow3, boolean scale) {
        int from = com.celestialascent.evolution.Stages.boneStage(b.getName());
        // stages II and III grow in (a boss's stage change); IV and V (armour only) show at once
        if (from >= 2) show(b, stage >= from, from == 2 ? grow2 : from == 3 ? grow3 : 1, scale);
        for (GeoBone child : b.getChildBones()) visit(child, stage, grow2, grow3, scale);
    }

    private static void show(GeoBone b, boolean visible, float grow, boolean scale) {
        b.setHidden(!visible);
        b.setChildrenHidden(!visible);
        if (visible && scale) {
            float s = Math.max(0.001f, grow);
            b.updateScale(s, s, s);
        }
    }
}

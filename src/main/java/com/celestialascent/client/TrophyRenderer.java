package com.celestialascent.client;

import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.ascension.TrophyBlockEntity;
import com.celestialascent.core.FacingBlock;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.cache.object.GeoCube;
import software.bernie.geckolib.cache.object.GeoQuad;
import software.bernie.geckolib.cache.object.GeoVertex;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

import java.util.HashMap;
import java.util.Map;

/**
 * An Ascension trophy's boss: its real GeckoLib model in miniature on the plinth (B2a spec §2), as JEI's summon page
 * draws it ({@link BossPreview}), {@link #HEIGHT} blocks tall, facing where the block faces, its idle loop playing.
 * The plinth and its frame are the block's own model: a trophy without a boss, or whose boss is not one of this mod's
 * (an id no longer registered, another mod's entity), draws nothing here and shows only them.
 * <p>
 * Cost: every trophy of one boss draws the same display copy (one per type in the client level, kept by
 * {@link BossPreview}) and its footprint is measured once per baked model ({@link #FOOTPRINTS}); nothing is made per
 * frame or per trophy but a small pose stack. GeckoLib animates that copy once per frame, the other trophies of its
 * boss reuse the pose. Drawn within {@link #getViewDistance()} blocks.
 */
public final class TrophyRenderer implements BlockEntityRenderer<TrophyBlockEntity> {
    private static final Logger LOGGER = LogUtils.getLogger();
    /** The miniature's height in blocks (its width counts at 0.8, so a wide model fits the plinth too). */
    public static final float HEIGHT = 0.7f;
    /** The plinth's top (TrophyBlock's shape): 5 pixels. */
    public static final float PLINTH_TOP = 5 / 16f;
    /**
     * The widest a miniature stands across, in blocks (the plinth is 14 pixels): a model longer than the size it is
     * scaled by (the Leviathan's body runs 8.5 blocks, its turning size in JEI is 6.5) is made smaller to keep on it.
     */
    public static final float FOOT = 0.8f;

    /**
     * A model's footprint at rest, in model blocks: the centre of its box across x and z and the box's longer side (the
     * stage 2 and 3 parts left out: a display copy is at stage 1). Measured once per baked model, again after a reload.
     */
    private record Footprint(BakedGeoModel model, float cx, float cz, float extent) {}

    private static final Map<ResourceLocation, Footprint> FOOTPRINTS = new HashMap<>();

    public TrophyRenderer(BlockEntityRendererProvider.Context ctx) {}

    @Override
    public void render(TrophyBlockEntity be, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        EntityType<?> type = be.bossType();
        if (type == null || be.getLevel() == null) return;
        if (!(BossPreview.entity(type).orElse(null) instanceof CelestialBoss e)) return;
        float yaw = be.getBlockState().getValue(FacingBlock.FACING).toYRot();
        e.yBodyRot = e.yBodyRotO = yaw;
        e.setYRot(yaw);
        e.yRotO = yaw;
        e.yHeadRot = e.yHeadRotO = yaw;
        e.setXRot(0);
        e.xRotO = 0;
        // GeckoLib's clock is the entity's tick count (plus the partial tick): the level's time plays the idle loop. Never
        // wrapped (a clock running backwards holds a GeckoLib animation on its first frame until it catches up), and given
        // back afterwards, so JEI's page draws the copy at its own count as before.
        int age = e.tickCount;
        e.tickCount = (int) be.getLevel().getGameTime();
        EntityRenderDispatcher dispatcher = Minecraft.getInstance().getEntityRenderDispatcher();
        boolean hitboxes = dispatcher.shouldRenderHitBoxes();
        dispatcher.setRenderShadow(false); // a shadow would fall where the copy stands in the level, not on the plinth
        dispatcher.setRenderHitBoxes(false);
        try {
            float[] size = BossPreview.visualSize(type);
            float height = size != null ? size[1] : e.getBbHeight(), width = size != null ? size[0] : e.getBbWidth();
            float scale = HEIGHT / Math.max(height, width * 0.8f);
            Footprint foot = footprint(dispatcher, e);
            double cx = 0, cz = 0;
            if (foot != null) {
                if (foot.extent() * scale > FOOT) scale = FOOT / foot.extent();
                // Its footprint's centre over the plinth's: GeckoLib turns the model by 180 - yaw about y.
                float r = (180 - yaw) * Mth.DEG_TO_RAD;
                cx = foot.cx() * Mth.cos(r) + foot.cz() * Mth.sin(r);
                cz = -foot.cx() * Mth.sin(r) + foot.cz() * Mth.cos(r);
            }
            // A pose stack of its own (as small as the pushes GeckoLib makes per bone): a failed draw leaves the
            // dispatcher's pushes on it, never on the level's.
            PoseStack local = new PoseStack();
            local.last().pose().set(pose.last().pose());
            local.last().normal().set(pose.last().normal());
            local.translate(0.5, PLINTH_TOP + (size != null ? size[2] * scale : 0), 0.5);
            local.scale(scale, scale, scale);
            dispatcher.render(e, -cx, 0, -cz, yaw, partialTick, local, buffers, light);
        } catch (RuntimeException ex) {
            LOGGER.warn("cannot render the trophy's {}", type, ex);
            BossPreview.broken(type); // once: the copy is not tried again in this level
        } finally {
            dispatcher.setRenderShadow(true);
            dispatcher.setRenderHitBoxes(hitboxes);
            e.tickCount = age;
        }
    }

    /** The footprint of the boss's GeckoLib model, or null for a boss drawn some other way. */
    private static @Nullable Footprint footprint(EntityRenderDispatcher dispatcher, CelestialBoss boss) {
        if (!(dispatcher.getRenderer(boss) instanceof GeoEntityRenderer<?> geo)) return null;
        @SuppressWarnings("unchecked")
        GeoEntityRenderer<CelestialBoss> renderer = (GeoEntityRenderer<CelestialBoss>) geo;
        GeoModel<CelestialBoss> model = renderer.getGeoModel();
        ResourceLocation id = model.getModelResource(boss, renderer);
        BakedGeoModel baked = model.getBakedModel(id);
        Footprint f = FOOTPRINTS.get(id);
        if (f == null || f.model() != baked) {
            float[] box = {Float.MAX_VALUE, -Float.MAX_VALUE, Float.MAX_VALUE, -Float.MAX_VALUE};
            for (GeoBone bone : baked.topLevelBones()) collect(bone, box);
            f = box[0] > box[1] ? new Footprint(baked, 0, 0, 0)
                    : new Footprint(baked, (box[0] + box[1]) / 2, (box[2] + box[3]) / 2, Math.max(box[1] - box[0], box[3] - box[2]));
            FOOTPRINTS.put(id, f);
        }
        return f;
    }

    /** Widens {minX, maxX, minZ, maxZ} by a bone's cubes and its children's, leaving out the stage parts (StageBones). */
    private static void collect(GeoBone bone, float[] box) {
        if (bone.getName().startsWith("stage2_") || bone.getName().startsWith("stage3_")) return;
        for (GeoCube cube : bone.getCubes()) {
            for (GeoQuad quad : cube.quads()) {
                if (quad == null) continue;
                for (GeoVertex v : quad.vertices()) {
                    box[0] = Math.min(box[0], v.position().x());
                    box[1] = Math.max(box[1], v.position().x());
                    box[2] = Math.min(box[2], v.position().z());
                    box[3] = Math.max(box[3], v.position().z());
                }
            }
        }
        for (GeoBone child : bone.getChildBones()) collect(child, box);
    }

    /** The miniature stands within the block above the plinth. */
    @Override
    public AABB getRenderBoundingBox(TrophyBlockEntity be) {
        return new AABB(be.getBlockPos()).expandTowards(0, 1, 0);
    }

    /** A miniature is small: drawn within 32 blocks (vanilla's 64), so a hall of trophies (each a whole boss model) costs less. */
    @Override
    public int getViewDistance() {
        return 32;
    }
}

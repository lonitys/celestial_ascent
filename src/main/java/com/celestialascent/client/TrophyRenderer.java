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
 * An Ascension trophy's boss: its real GeckoLib model in miniature on the pedestal's cap (B2a spec §2), as JEI's summon
 * page draws it ({@link BossPreview}), {@link #HEIGHT} blocks tall, facing where the block faces, its idle loop playing.
 * A model too wide for the cap is made smaller ({@link #FOOT}); a long one (the Leviathan) is set diagonally, where it has
 * more room ({@link #DIAGONAL}); none is made smaller than {@link #FLOOR} of its size ({@link #fit}).
 * The pedestal, its rim and its band are the block's own model: a trophy without a boss, or whose boss is not one of this
 * mod's (an id no longer registered, another mod's entity), draws nothing here and shows only them.
 * <p>
 * Cost: every trophy of one boss draws the same display copy (one per type in the client level, kept by
 * {@link BossPreview}) and its footprint is measured once per baked model ({@link #FOOTPRINTS}); nothing is made per
 * frame or per trophy but a small pose stack. GeckoLib animates that copy once per frame, the other trophies of its
 * boss reuse the pose. Drawn within {@link #getViewDistance()} blocks.
 */
public final class TrophyRenderer implements BlockEntityRenderer<TrophyBlockEntity> {
    private static final Logger LOGGER = LogUtils.getLogger();
    /** The miniature's height in blocks (its width counts at 0.8, so a wide model fits the cap too). */
    public static final float HEIGHT = 0.85f;
    /** The cap's top, where the miniature's feet are (the block model, TrophyBlock's shape): 10 pixels. */
    public static final float CAP_TOP = 10 / 16f;
    /**
     * The widest a miniature stands across, in blocks (the cap is 12 pixels, the block 16): a model wider than that at
     * its size (the Seraph's wings span 4.25 blocks, 0.98 at its size) is made smaller, centred.
     */
    public static final float FOOT = 0.85f;
    /**
     * The room along the cap's diagonal, in blocks, for a long model ({@link #LONG}: the Leviathan's body runs 8.5 blocks,
     * its fins 2.9): turned 45 degrees it is larger than {@link #FOOT} would let it be (by 1.3 times), and overhangs the
     * cap a little (the cap's diagonal is 1.06, the block's 1.41).
     */
    public static final float DIAGONAL = 1.1f;
    /** A model this many times longer (front to back) than wide is set diagonally; a wide one keeps facing the viewer. */
    public static final float LONG = 1.5f;
    /** No miniature is made smaller than this share of its size by {@link #HEIGHT} alone, whatever its footprint. */
    public static final float FLOOR = 0.6f;
    /**
     * The render box's top over the block's floor, in blocks: the cap and its miniature, with room for a model that stands
     * taller than its hitbox (the Sun Herald's halo), so nothing of it is culled while it is on screen.
     */
    public static final float TOP = 1.75f;

    /**
     * A model's footprint at rest, in model blocks: the centre of its box across x and z, its width (x, side to side) and
     * its length (z, front to back), the stage 2 and 3 parts left out (a display copy is at stage 1). Measured once per
     * baked model, again after a reload.
     */
    private record Footprint(BakedGeoModel model, float cx, float cz, float width, float length) {}

    /** A miniature's scale and the turn (degrees, on top of the block's facing) it stands at. */
    record Fit(float scale, float turn) {}

    private static final Map<ResourceLocation, Footprint> FOOTPRINTS = new HashMap<>();

    public TrophyRenderer(BlockEntityRendererProvider.Context ctx) {}

    @Override
    public void render(TrophyBlockEntity be, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        EntityType<?> type = be.bossType();
        if (type == null || be.getLevel() == null) return;
        if (!(BossPreview.entity(type).orElse(null) instanceof CelestialBoss e)) return;
        // GeckoLib's clock is the entity's tick count (plus the partial tick): the level's time plays the idle loop. Never
        // wrapped (a clock running backwards holds a GeckoLib animation on its first frame until it catches up), and given
        // back afterwards (JEI's page sets the same clock: SummonCategory).
        int age = e.tickCount;
        EntityRenderDispatcher dispatcher = Minecraft.getInstance().getEntityRenderDispatcher();
        boolean hitboxes = dispatcher.shouldRenderHitBoxes();
        dispatcher.setRenderShadow(false); // a shadow would fall where the copy stands in the level, not on the cap
        dispatcher.setRenderHitBoxes(false);
        try {
            float[] size = BossPreview.visualSize(type);
            float height = size != null ? size[1] : e.getBbHeight(), width = size != null ? size[0] : e.getBbWidth();
            Footprint foot = footprint(dispatcher, e);
            float base = HEIGHT / Math.max(height, width * 0.8f);
            Fit fit = foot == null ? new Fit(base, 0) : fit(base, foot.width(), foot.length());
            float scale = fit.scale(), yaw = be.getBlockState().getValue(FacingBlock.FACING).toYRot() + fit.turn();
            e.yBodyRot = e.yBodyRotO = yaw;
            e.setYRot(yaw);
            e.yRotO = yaw;
            e.yHeadRot = e.yHeadRotO = yaw;
            e.setXRot(0);
            e.xRotO = 0;
            e.tickCount = (int) be.getLevel().getGameTime();
            double cx = 0, cz = 0;
            if (foot != null) {
                // Its footprint's centre over the cap's: GeckoLib turns the model by 180 - yaw about y.
                float r = (180 - yaw) * Mth.DEG_TO_RAD;
                cx = foot.cx() * Mth.cos(r) + foot.cz() * Mth.sin(r);
                cz = -foot.cx() * Mth.sin(r) + foot.cz() * Mth.cos(r);
            }
            // A pose stack of its own (as small as the pushes GeckoLib makes per bone): a failed draw leaves the
            // dispatcher's pushes on it, never on the level's.
            PoseStack local = new PoseStack();
            local.last().pose().set(pose.last().pose());
            local.last().normal().set(pose.last().normal());
            local.translate(0.5, CAP_TOP + (size != null ? size[2] * scale : 0), 0.5);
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

    /**
     * How large a miniature is drawn and how it is turned: its size by {@link #HEIGHT} ({@code base}), unless its
     * footprint ({@code width} and {@code length} in model blocks, 0 when unknown) is wider than {@link #FOOT}. Then a
     * long model is turned 45 degrees and fitted to {@link #DIAGONAL} by its length, if that makes it larger; any other is
     * fitted to {@link #FOOT} by its longer side. Never below {@link #FLOOR} of {@code base}.
     */
    static Fit fit(float base, float width, float length) {
        float side = Math.max(width, length);
        if (side * base <= FOOT) return new Fit(base, 0);
        float straight = FOOT / side, diagonal = length >= width * LONG ? DIAGONAL / length : 0;
        if (diagonal > straight) return new Fit(Math.max(Math.min(base, diagonal), base * FLOOR), 45);
        return new Fit(Math.max(straight, base * FLOOR), 0);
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
            f = box[0] > box[1] ? new Footprint(baked, 0, 0, 0, 0)
                    : new Footprint(baked, (box[0] + box[1]) / 2, (box[2] + box[3]) / 2, box[1] - box[0], box[3] - box[2]);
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

    /**
     * Wings, arms and a serpent's tail reach past the pedestal, and the miniature stands up to {@link #TOP} over the
     * block's floor: half a block of room on every side and up to there, so no part of it is culled while on screen.
     */
    @Override
    public AABB getRenderBoundingBox(TrophyBlockEntity be) {
        return new AABB(be.getBlockPos()).inflate(0.5, 0, 0.5).expandTowards(0, TOP - 1, 0);
    }

    /** A miniature is small: drawn within 32 blocks (vanilla's 64), so a hall of trophies (each a whole boss model) costs less. */
    @Override
    public int getViewDistance() {
        return 32;
    }
}

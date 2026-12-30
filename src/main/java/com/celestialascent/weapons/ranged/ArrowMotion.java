package com.celestialascent.weapons.ranged;

import com.celestialascent.CelestialAscent;
import com.celestialascent.core.CAReg;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.function.Supplier;

/**
 * The true motion of a shot that flies faster than vanilla can say. The packets that tell a client of an entity and of its
 * motion (ClientboundAddEntityPacket, ClientboundSetEntityMotionPacket) cut each axis at {@link #LIMIT} blocks a tick, and
 * from there the client flies the arrow by itself: too slow, and off its way, since each axis is cut alone. A Gale Arrow, or
 * a bolt with three Colossus splitters, is faster than that. Whoever begins to track such an arrow gets its motion from here,
 * right after vanilla's packets, and where it is: vanilla says where it was when it last told anyone, up to 20 ticks ago. In
 * flight vanilla sends the motion again every 20 ticks, cut once more: the client knows how fast the arrow flew and puts back
 * what was cut ({@link #fly}). A bolt that pierces someone has bounced off on the client by then, as every one does in vanilla,
 * and flies on with the cut motion. Nothing is sent for a slower arrow or one that is no shot of ours, and nothing changes for
 * them.
 */
@EventBusSubscriber(modid = CelestialAscent.MODID)
public record ArrowMotion(int arrow, Vec3 at, Vec3 motion) implements CustomPacketPayload {
    /** Vanilla's limit on each axis, and what a cut axis arrives as at least (it is sent in steps of 1/8000). */
    private static final double LIMIT = 3.9, CUT = LIMIT - 1 / 4000.0;

    public static final Type<ArrowMotion> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "arrow_motion"));
    private static final StreamCodec<ByteBuf, Vec3> VEC = StreamCodec.composite(
            ByteBufCodecs.DOUBLE, Vec3::x, ByteBufCodecs.DOUBLE, Vec3::y, ByteBufCodecs.DOUBLE, Vec3::z, Vec3::new);
    public static final StreamCodec<RegistryFriendlyByteBuf, ArrowMotion> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, ArrowMotion::arrow, VEC, ArrowMotion::at, VEC, ArrowMotion::motion, ArrowMotion::new);

    /** On a client's arrow that is faster than the limit: the motion it had after its last tick. */
    private static final Supplier<AttachmentType<Vec3>> FLEW = CAReg.ATTACHMENTS.register("arrow_flew",
            () -> AttachmentType.builder(() -> Vec3.ZERO).build());

    /** Loads the class, so its registration is queued before the registers fire. */
    public static void init() {}

    @Override
    public Type<ArrowMotion> type() {
        return TYPE;
    }

    private static boolean fast(Vec3 v) {
        return Math.abs(v.x) > LIMIT || Math.abs(v.y) > LIMIT || Math.abs(v.z) > LIMIT;
    }

    /** A player's client has just been told of the arrow. */
    @SubscribeEvent
    public static void tracked(PlayerEvent.StartTracking e) {
        if (!(e.getTarget() instanceof AbstractArrow arrow) || !fast(arrow.getDeltaMovement()) || Shot.of(arrow) == null) return;
        if (!(e.getEntity() instanceof ServerPlayer p) || !p.connection.hasChannel(TYPE)) return;
        PacketDistributor.sendToPlayer(p, new ArrowMotion(arrow.getId(), arrow.position(), arrow.getDeltaMovement()));
    }

    public static void handle(ArrowMotion m, IPayloadContext ctx) {
        if (ctx.player().level().getEntity(m.arrow) instanceof AbstractArrow arrow) m.apply(arrow);
    }

    /** The client's {@code arrow} is where the server's is and flies as it does. */
    public void apply(AbstractArrow arrow) {
        arrow.setPos(at);
        arrow.shoot(motion.x, motion.y, motion.z, (float) motion.length(), 0); // turns it too: vanilla turned it by the cut motion
        arrow.setOldPosAndRot();
        arrow.setData(FLEW, motion);
    }

    /** Before a tick of the client's arrow: on an axis vanilla has cut again since its last one, it flies on as it did. */
    @SubscribeEvent
    public static void fly(EntityTickEvent.Pre e) {
        if (e.getEntity() instanceof AbstractArrow arrow && arrow.level().isClientSide) uncut(arrow);
    }

    /** After its tick, until it is slow enough for vanilla. */
    @SubscribeEvent
    public static void flew(EntityTickEvent.Post e) {
        if (e.getEntity() instanceof AbstractArrow arrow && arrow.level().isClientSide) remember(arrow);
    }

    /** The client's {@code arrow}: the axes vanilla has cut get their motion back. */
    public static void uncut(AbstractArrow arrow) {
        if (!arrow.hasData(FLEW)) return;
        Vec3 now = arrow.getDeltaMovement(), flew = arrow.getData(FLEW);
        arrow.setDeltaMovement(uncut(now.x, flew.x), uncut(now.y, flew.y), uncut(now.z, flew.z));
    }

    private static double uncut(double now, double flew) {
        return Math.abs(flew) > LIMIT && now * Math.signum(flew) >= CUT && Math.abs(now) <= LIMIT ? flew : now;
    }

    /** The client's {@code arrow} has flown a tick: its motion now, as long as vanilla would cut it. */
    public static void remember(AbstractArrow arrow) {
        if (!arrow.hasData(FLEW)) return;
        if (fast(arrow.getDeltaMovement())) arrow.setData(FLEW, arrow.getDeltaMovement());
        else arrow.removeData(FLEW);
    }
}

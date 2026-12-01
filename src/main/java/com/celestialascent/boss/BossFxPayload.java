package com.celestialascent.boss;

import com.celestialascent.CelestialAscent;
import com.celestialascent.core.Fx2;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.VarInt;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Server to client: a boss's real effect (Fx 2.0) starts, stops, is re-aimed, or all of them end ({@link BossFx}). Sent to the
 * players tracking the boss; a long effect is sent again, with the ticks it has already run, to a player who starts
 * tracking the boss while it runs. The client draws it (client.fx.FxRenderer) until its life is over, it is stopped, or
 * the boss's entity is gone on that client.
 *
 * <p>Layout (registrar version in {@code core.Net}; bump it whenever this changes): entity, op, then for STOP and START the
 * effect's id, then for START the elapsed ticks and the spec, its kind and material as their ids (append-only ordinals,
 * {@link Fx2.Kind}); a kind or material this version does not know decodes as null and the client drops the effect. AIM
 * (registrar version 4) carries the effect's id and its new ends; its {@code spec} holds only those ends (kind and
 * material null).
 *
 * @param entity  the boss's entity id: its effects go with it
 * @param op      {@link #START}, {@link #STOP}, {@link #CLEAR} or {@link #AIM}
 * @param id      the effect's number within the boss (START, STOP, AIM)
 * @param spec    what to draw (START), its new ends only (AIM), else null
 * @param elapsed ticks the effect has already run (START: 0, or more for a late joiner)
 * @param late    START: a re-send to a player who started tracking the boss after the effect began (the client fades
 *                it in, {@code FxStore.FADE_IN_TICKS}); a start sent as it begins (pre-rolled or not) is not
 */
public record BossFxPayload(int entity, int op, int id, Fx2.Spec spec, int elapsed, boolean late) implements CustomPacketPayload {
    public BossFxPayload(int entity, int op, int id, Fx2.Spec spec, int elapsed) {
        this(entity, op, id, spec, elapsed, false);
    }

    public static final int START = 0, STOP = 1, CLEAR = 2, AIM = 3;

    public static final Type<BossFxPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "boss_fx"));
    public static final StreamCodec<ByteBuf, BossFxPayload> STREAM_CODEC = StreamCodec.of(BossFxPayload::write, BossFxPayload::read);

    public static BossFxPayload start(int entity, int id, Fx2.Spec spec, int elapsed) {
        return new BossFxPayload(entity, START, id, spec, Math.max(0, elapsed), false);
    }

    /** A running effect re-sent to a player who started tracking the boss later, {@code elapsed} ticks into it. */
    public static BossFxPayload startLate(int entity, int id, Fx2.Spec spec, int elapsed) {
        return new BossFxPayload(entity, START, id, spec, Math.max(0, elapsed), true);
    }

    public static BossFxPayload stop(int entity, int id) {
        return new BossFxPayload(entity, STOP, id, null, 0);
    }

    public static BossFxPayload clear(int entity) {
        return new BossFxPayload(entity, CLEAR, 0, null, 0);
    }

    /** A running effect's new ends ({@code Fx2.Handle#aim}): its spec carries only them. */
    public static BossFxPayload aim(int entity, int id, Vec3 from, Vec3 to) {
        return new BossFxPayload(entity, AIM, id, new Fx2.Spec(null, null, from, to, 0, 0, 0, 0, 0, 0L, 0, 0), 0);
    }

    private static void write(ByteBuf buf, BossFxPayload msg) {
        VarInt.write(buf, msg.entity);
        buf.writeByte(msg.op);
        if (msg.op == CLEAR) return;
        VarInt.write(buf, msg.id);
        if (msg.op == AIM) {
            writeVec(buf, msg.spec.from());
            writeVec(buf, msg.spec.to());
            return;
        }
        if (msg.op != START) return;
        VarInt.write(buf, msg.elapsed);
        buf.writeBoolean(msg.late);
        Fx2.Spec s = msg.spec;
        buf.writeByte(s.kind().ordinal());
        buf.writeByte(s.material().ordinal());
        writeVec(buf, s.from());
        writeVec(buf, s.to());
        buf.writeFloat(s.width());
        buf.writeFloat(s.height());
        buf.writeFloat(s.inner());
        VarInt.write(buf, s.ticks());
        buf.writeInt(s.color());
        buf.writeLong(s.seed());
        buf.writeInt(s.mask());
        VarInt.write(buf, s.flags());
    }

    private static BossFxPayload read(ByteBuf buf) {
        int entity = VarInt.read(buf);
        int op = buf.readByte();
        if (op == CLEAR) return clear(entity);
        int id = VarInt.read(buf);
        if (op == AIM) {
            Vec3 from = readVec(buf);
            return aim(entity, id, from, readVec(buf));
        }
        if (op != START) return stop(entity, id);
        int elapsed = VarInt.read(buf);
        boolean late = buf.readBoolean();
        Fx2.Kind kind = Fx2.Kind.byId(buf.readUnsignedByte()); // null for an id this version does not know: dropped
        Fx2.Material material = Fx2.Material.byId(buf.readUnsignedByte());
        Vec3 from = readVec(buf), to = readVec(buf);
        float width = buf.readFloat(), height = buf.readFloat(), inner = buf.readFloat();
        int ticks = VarInt.read(buf);
        int color = buf.readInt();
        long seed = buf.readLong();
        int mask = buf.readInt();
        int flags = VarInt.read(buf);
        return new BossFxPayload(entity, START, id, new Fx2.Spec(kind, material, from, to, width, height, inner, ticks, color, seed, mask, flags),
                Math.max(0, elapsed), late);
    }

    private static void writeVec(ByteBuf buf, Vec3 v) {
        buf.writeDouble(v.x);
        buf.writeDouble(v.y);
        buf.writeDouble(v.z);
    }

    private static Vec3 readVec(ByteBuf buf) {
        return new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble());
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(BossFxPayload msg, IPayloadContext ctx) {
        ctx.enqueueWork(() -> com.celestialascent.client.fx.FxRenderer.accept(msg)); // only ever runs on the client
    }
}

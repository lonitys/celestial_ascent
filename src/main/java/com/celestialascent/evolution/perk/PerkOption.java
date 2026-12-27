package com.celestialascent.evolution.perk;

import com.mojang.serialization.Codec;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.ByIdMap;
import net.minecraft.util.StringRepresentable;

import java.util.function.IntFunction;

/**
 * One stage's perk choice on a piece of gear (spec §3.1): none yet, the first option (A, mostly attack or active) or the
 * second (B, mostly defence or utility).
 */
public enum PerkOption implements StringRepresentable {
    NONE("none"),
    A("a"),
    B("b");

    private static final IntFunction<PerkOption> BY_ID = ByIdMap.continuous(PerkOption::ordinal, values(), ByIdMap.OutOfBoundsStrategy.ZERO);
    public static final Codec<PerkOption> CODEC = StringRepresentable.fromEnum(PerkOption::values);
    public static final StreamCodec<ByteBuf, PerkOption> STREAM_CODEC = ByteBufCodecs.idMapper(BY_ID, PerkOption::ordinal);

    private final String key;

    PerkOption(String key) {
        this.key = key;
    }

    @Override
    public String getSerializedName() {
        return key;
    }

    /** The stage's other option: B for A, A for B; NONE stays NONE. */
    public PerkOption other() {
        return switch (this) {
            case A -> B;
            case B -> A;
            case NONE -> NONE;
        };
    }
}

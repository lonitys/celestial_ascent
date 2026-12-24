package com.celestialascent.evolution.perk;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;

/**
 * The perk choices of a piece of gear, the value of the {@code celestialascent:perks} component: one for each stage from II
 * to V. A choice for a stage the piece has not reached yet is a pending pick (decision B.1): it takes effect when the piece
 * evolves to that stage. Saved with a field per stage ("ii" to "v"), each left out while it is NONE; a value this
 * version does not know reads as NONE (a free choice again, decision B.2), so it never fails the whole item.
 */
public record PerkChoices(PerkOption ii, PerkOption iii, PerkOption iv, PerkOption v) {
    public static final PerkChoices NONE = new PerkChoices(PerkOption.NONE, PerkOption.NONE, PerkOption.NONE, PerkOption.NONE);

    public static final Codec<PerkChoices> CODEC = RecordCodecBuilder.create(i -> i.group(
            PerkOption.CODEC.lenientOptionalFieldOf("ii", PerkOption.NONE).forGetter(PerkChoices::ii),
            PerkOption.CODEC.lenientOptionalFieldOf("iii", PerkOption.NONE).forGetter(PerkChoices::iii),
            PerkOption.CODEC.lenientOptionalFieldOf("iv", PerkOption.NONE).forGetter(PerkChoices::iv),
            PerkOption.CODEC.lenientOptionalFieldOf("v", PerkOption.NONE).forGetter(PerkChoices::v)
    ).apply(i, PerkChoices::new));

    public static final StreamCodec<ByteBuf, PerkChoices> STREAM_CODEC = StreamCodec.composite(
            PerkOption.STREAM_CODEC, PerkChoices::ii,
            PerkOption.STREAM_CODEC, PerkChoices::iii,
            PerkOption.STREAM_CODEC, PerkChoices::iv,
            PerkOption.STREAM_CODEC, PerkChoices::v,
            PerkChoices::new);

    public PerkChoices {
        if (ii == null) ii = PerkOption.NONE;
        if (iii == null) iii = PerkOption.NONE;
        if (iv == null) iv = PerkOption.NONE;
        if (v == null) v = PerkOption.NONE;
    }

    /** The choice of a stage from II to V; NONE for any other stage. */
    public PerkOption get(int stage) {
        return switch (stage) {
            case 2 -> ii;
            case 3 -> iii;
            case 4 -> iv;
            case 5 -> v;
            default -> PerkOption.NONE;
        };
    }

    /** These choices with {@code stage}'s set to {@code option}; a stage outside II to V has no perk. */
    public PerkChoices with(int stage, PerkOption option) {
        PerkOption o = option == null ? PerkOption.NONE : option;
        return switch (stage) {
            case 2 -> new PerkChoices(o, iii, iv, v);
            case 3 -> new PerkChoices(ii, o, iv, v);
            case 4 -> new PerkChoices(ii, iii, o, v);
            case 5 -> new PerkChoices(ii, iii, iv, o);
            default -> throw new IllegalArgumentException("no perk at stage " + stage);
        };
    }

    /** Whether no stage has a choice. */
    public boolean isEmpty() {
        return ii == PerkOption.NONE && iii == PerkOption.NONE && iv == PerkOption.NONE && v == PerkOption.NONE;
    }
}

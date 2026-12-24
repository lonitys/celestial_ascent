package com.celestialascent.evolution.socket;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.ascension.AscensionItems;
import com.celestialascent.boss.difficulty.BossReference;
import com.celestialascent.core.CAReg;
import com.celestialascent.evolution.Stages;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.registries.DeferredHolder;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * The core sockets of a piece of gear (spec §4; the {@code celestialascent:sockets} component): up to three Ascension
 * Splitters, each kept as its boss's id, in socket order. Stage III opens one socket, IV a second, V a third. The codec
 * reads any id, a removed boss's too (a decode failure would delete the item); only the logic checks an id against the
 * ladder's bosses ({@link #known}), and a piece gives back every splitter it holds, unknown ones too ({@link #takeAll}).
 */
public final class Sockets {
    private Sockets() {}

    public static final int MAX = 3;
    /** Removing a socketed splitter (spec §4.1), in coins a splitter: an Ender Aster. */
    public static final long REMOVE_COST = 10_000;

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<List<ResourceLocation>>> SOCKETS =
            CAReg.COMPONENTS.registerComponentType("sockets", b -> b.persistent(ResourceLocation.CODEC.sizeLimitedListOf(MAX))
                    .networkSynchronized(ResourceLocation.STREAM_CODEC.apply(ByteBufCodecs.list(MAX))));

    /**
     * Whether the piece holds at least one splitter. An empty list (written by hand, a command or a loot table; the helpers
     * never store one) is no build, as an absent component.
     */
    public static boolean has(ItemStack s) {
        return !s.getOrDefault(SOCKETS.get(), List.of()).isEmpty();
    }

    /** The bosses of the piece's splitters, in socket order (frame 0, 1, 2); empty for none. */
    public static List<ResourceLocation> of(ItemStack s) {
        return List.copyOf(s.getOrDefault(SOCKETS.get(), List.of()));
    }

    /** The sockets a stage opens: none at I and II, then one more a stage (III 1, IV 2, V 3). */
    public static int open(int stage) {
        return Math.max(0, Math.min(MAX, stage - 2));
    }

    /** The sockets the piece's stage opens; none for gear that does not evolve. */
    public static int open(ItemStack s) {
        return Stages.evolves(s) ? open(Stages.stage(s)) : 0;
    }

    /** The open sockets still empty. */
    public static int free(ItemStack s) {
        return Math.max(0, open(s) - of(s).size());
    }

    /** A boss's id by its path: {@code celestialascent:<path>}. */
    public static ResourceLocation id(String bossPath) {
        return ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, bossPath);
    }

    /** Whether the id is one of the ladder's bosses (BossReference.BOSSES), so its powers exist. */
    public static boolean known(@Nullable ResourceLocation boss) {
        return boss != null && boss.getNamespace().equals(CelestialAscent.MODID) && BossReference.BOSSES.contains(boss.getPath());
    }

    /** The boss of an Ascension Splitter of a known boss, else null (a plain splitter, any other item). */
    public static @Nullable ResourceLocation bossOf(ItemStack splitter) {
        if (!splitter.is(AscensionItems.SPLITTER.get())) return null;
        ResourceLocation boss = AscensionItems.bossOf(splitter);
        return known(boss) ? boss : null;
    }

    /**
     * Puts a known boss's splitter into the next free socket; false when none is free, all {@link #MAX} are full or the boss
     * is unknown. It never writes more than {@link #MAX}: the codecs refuse a longer list when they save or sync.
     */
    public static boolean insert(ItemStack piece, ResourceLocation boss) {
        List<ResourceLocation> now = of(piece);
        // free() is 0 at MAX already (open() never passes it); the size check guards a hand-made list all the same.
        if (!known(boss) || free(piece) <= 0 || now.size() >= MAX) return false;
        List<ResourceLocation> next = new ArrayList<>(now);
        next.add(boss);
        piece.set(SOCKETS.get(), List.copyOf(next));
        return true;
    }

    /** Takes the splitter out of socket {@code index} (the ones after it move up); its boss, or null when there is none. */
    public static @Nullable ResourceLocation remove(ItemStack piece, int index) {
        List<ResourceLocation> now = of(piece);
        if (index < 0 || index >= now.size()) return null;
        List<ResourceLocation> next = new ArrayList<>(now);
        ResourceLocation out = next.remove(index);
        if (next.isEmpty()) piece.remove(SOCKETS.get());
        else piece.set(SOCKETS.get(), List.copyOf(next));
        return out;
    }

    /** Every socketed splitter as an item, one each, unknown bosses' too; the piece's sockets are emptied. */
    public static List<ItemStack> takeAll(ItemStack piece) {
        List<ItemStack> out = new ArrayList<>();
        for (ResourceLocation boss : of(piece)) out.add(AscensionItems.splitter(boss, 1));
        piece.remove(SOCKETS.get());
        return out;
    }

    public static void clear(ItemStack piece) {
        piece.remove(SOCKETS.get());
    }
}

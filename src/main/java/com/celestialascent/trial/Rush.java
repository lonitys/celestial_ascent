package com.celestialascent.trial;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.BossDrops;
import com.celestialascent.boss.ascension.AscensionAltar;
import com.celestialascent.boss.ascension.AscensionItems;
import com.celestialascent.boss.ascension.AscensionProgress;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.boss.difficulty.BossReference;
import com.celestialascent.economy.Coins;
import com.celestialascent.progress.Progress;
import com.google.common.base.Suppliers;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;

/**
 * The Trial's rushes (B2b spec §3, decision D1): three by region and the Great Rush of every boss. A rush's bosses are
 * the ladder ({@link BossReference#BOSSES}) filtered by membership, so they come in ladder order; the Great Rush takes
 * every boss, the First Ascendant last (his act in the Zenith, TrialFlow.moveOn). The cost and reward math here is pure
 * (decisions D4 and F): what a run costs and pays, the same on the server and in the altar's screen.
 * <p>
 * The order matters: the rush trophy's item model picks its emblem by {@link #ordinal()} (the item property
 * celestialascent:rush, client.TrialClient, and the overrides ItemModelGen writes from it); the altar menu's Start
 * buttons and its extra data go by it too (TrialAltarMenu: client and server always run the same build). Reordering or
 * inserting a rush needs {@code ./gradlew runData} (or an explicit id in its place); saves and the trophy's block state
 * use {@link #key()}, which never changes.
 */
public enum Rush implements StringRepresentable {
    TITANS("titans", Set.of("frost_titan", "tide_titan", "storm_titan", "magma_titan")),
    EMPIRE_ABYSS("empire_abyss", Set.of("sentinel_construct", "ender_colossus", "void_sovereign")),
    STARS("stars", Set.of("astral_seraph", "nebula_leviathan", "sun_herald")),
    GREAT("great", null);

    /** A win's splitters and coins: this many times a single win's splitters and the bosses' mean coin loot (spec §3). */
    public static final double REWARD = 1.5;

    /** The ladder's last boss, whose kill the Great Rush asks for besides the three regional wins (spec §3.6). */
    private static final ResourceLocation FIRST_ASCENDANT = ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "first_ascendant");

    private final String key;
    private final List<ResourceLocation> bosses;
    /** {@link #coins()}, computed on first use (it needs the registries) and kept: the altar's screen asks every frame. */
    private final Supplier<Long> coins;

    Rush(String key, @Nullable Set<String> members) {
        this.key = key;
        this.bosses = BossReference.BOSSES.stream().filter(id -> members == null || members.contains(id))
                .map(id -> ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, id)).toList();
        this.coins = Suppliers.memoize(this::computeCoins);
    }

    /** Its key: lang keys, saves, the rush trophy's block state. */
    public String key() {
        return key;
    }

    @Override
    public String getSerializedName() {
        return key;
    }

    /** Its bosses (their ids), in ladder order. */
    public List<ResourceLocation> bosses() {
        return bosses;
    }

    public static @Nullable Rush byKey(String key) {
        for (Rush r : values()) if (r.key.equals(key)) return r;
        return null;
    }

    public static @Nullable Rush byIndex(int i) {
        return i >= 0 && i < values().length ? values()[i] : null;
    }

    /** "Titans", "Empire & Abyss", "Stars", "Great Rush". */
    public MutableComponent title() {
        return Component.translatable("trial.celestialascent.rush." + key);
    }

    /** What opens it: "Defeat all four Elemental Titans once." */
    public MutableComponent condition() {
        return Component.translatable("trial.celestialascent.rush." + key + ".condition");
    }

    /** Ascension Seals a run costs: one per boss, at every tier (decision D4). */
    public int seals() {
        return bosses.size();
    }

    /** Splitters of each boss a run at {@code tier} costs: as a single summon (III 1, IV 2, V 3). */
    public int splittersPerBoss(AscensionTier tier) {
        return tier.splitters();
    }

    /** Splitters of each boss a win at {@code tier} pays: a single win's x{@link #REWARD}, rounded down (II 1, III 3, IV 4, V 6; I none). */
    public int splitterReward(AscensionTier tier) {
        return (int) Math.floor(REWARD * tier.splitterReward());
    }

    /**
     * Coins a win pays (fixed, not rolled): x{@link #REWARD} the sum of the bosses' mean coin loot, rounded down. Computed
     * once per rush on the first call and kept. It reads {@link BossDrops}, which needs the registered entity types and
     * items: never call it during mod construction or static init.
     */
    public long coins() {
        return coins.get();
    }

    private long computeCoins() {
        long twice = 0;
        for (ResourceLocation boss : bosses) twice += coinsTwice(boss);
        return (long) Math.floor(twice * REWARD / 2);
    }

    /** Twice the mean coin loot of one boss: per coin pool of its BossDrops entry (min + max) x the coin's value; 0 without an entry. */
    private static long coinsTwice(ResourceLocation boss) {
        var type = BuiltInRegistries.ENTITY_TYPE.getOptional(boss);
        if (type.isEmpty()) return 0;
        var entry = BossDrops.of(type.get());
        if (entry.isEmpty()) return 0;
        long sum = 0;
        for (BossDrops.Drop d : entry.get().drops()) sum += (long) (d.min() + d.max()) * Coins.unitValue(new ItemStack(d.item().get()));
        return sum;
    }

    /**
     * Whether {@code p} may start this rush (decision D2): every one of its bosses killed once; the Great Rush: the other
     * three won, any tier, and the First Ascendant killed once. Who goes along with the starter is {@link #mayGo}'s: on the
     * Great Rush only those who killed him too, so nobody meets him first in a rush (B3b spec §3.6).
     */
    public boolean unlocked(Player p) {
        if (this == GREAT) {
            return TrialProgress.won(p, TITANS) && TrialProgress.won(p, EMPIRE_ABYSS) && TrialProgress.won(p, STARS)
                    && Progress.has(p, FIRST_ASCENDANT);
        }
        for (ResourceLocation boss : bosses) if (!Progress.has(p, boss)) return false;
        return true;
    }

    /**
     * Whether {@code p}, near the altar as a run starts, may go along (RushTerms.mayGo): on the Great Rush only one who has
     * killed the First Ascendant once, so nobody meets him first in a rush (B3b spec §3.6); on the three regional rushes
     * anyone, whether or not they have unlocked it (B2b's roster rule).
     */
    public boolean mayGo(Player p) {
        return this != GREAT || Progress.has(p, FIRST_ASCENDANT);
    }

    /** The highest tier {@code p} may start it at (decision D3): the lowest tier unlocked among its bosses; I with tiers off. */
    public AscensionTier cap(Player p) {
        if (!AscensionTier.enabled()) return AscensionTier.I;
        int cap = AscensionTier.MAX;
        for (ResourceLocation boss : bosses) cap = Math.min(cap, AscensionProgress.unlocked(p, boss).number);
        return AscensionTier.of(cap);
    }

    /** Whether {@code p} can pay a run at {@code tier} (in creative always). */
    public boolean canPay(Player p, AscensionTier tier) {
        if (p.getAbilities().instabuild) return true;
        if (AscensionAltar.seals(p) < seals()) return false;
        int need = splittersPerBoss(tier);
        for (ResourceLocation boss : bosses) if (AscensionAltar.splitters(p, boss) < need) return false;
        return true;
    }

    /** Takes a run's cost (check {@link #canPay} first) and returns what it took, for a refund (decision D15); nothing in creative. */
    public List<ItemStack> pay(Player p, AscensionTier tier) {
        if (p.getAbilities().instabuild) return List.of();
        List<ItemStack> taken = new ArrayList<>(AscensionAltar.take(p, s -> s.is(AscensionItems.SEAL.get()), seals()));
        int need = splittersPerBoss(tier);
        if (need > 0) {
            for (ResourceLocation boss : bosses) {
                taken.addAll(AscensionAltar.take(p, s -> s.is(AscensionItems.SPLITTER.get()) && boss.equals(AscensionItems.bossOf(s)), need));
            }
        }
        return List.copyOf(taken);
    }

    /**
     * What {@code p} lacks for a run at {@code tier}: "1 Ascension Seal, 2 Sun Herald splitters" (its parts are siblings).
     * For the refusal after {@link #canPay} said no. It ignores creative: it counts the inventory even for a creative player,
     * who pays nothing.
     */
    public MutableComponent missing(Player p, AscensionTier tier) {
        MutableComponent out = Component.empty();
        boolean first = true;
        int seals = Math.max(0, seals() - AscensionAltar.seals(p));
        if (seals > 0) {
            out.append(seals == 1 ? Component.translatable("trial.celestialascent.cost.seal") : Component.translatable("trial.celestialascent.cost.seals", seals));
            first = false;
        }
        int need = splittersPerBoss(tier);
        for (ResourceLocation boss : bosses) {
            int miss = Math.max(0, need - AscensionAltar.splitters(p, boss));
            if (miss == 0) continue;
            if (!first) out.append(", ");
            Component name = Component.translatable("entity." + boss.getNamespace() + "." + boss.getPath());
            out.append(miss == 1 ? Component.translatable("trial.celestialascent.cost.boss_splitter", name)
                    : Component.translatable("trial.celestialascent.cost.boss_splitters", miss, name));
            first = false;
        }
        return out;
    }
}

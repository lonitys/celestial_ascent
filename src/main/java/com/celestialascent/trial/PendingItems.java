package com.celestialascent.trial;

import com.celestialascent.boss.ascension.AscensionItems;
import com.celestialascent.boss.ascension.AscensionTier;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Items owed to players (B2b decision D15), delivered at their next login: what a run cost when a server stop or a crash
 * aborted it. Also the summoning rituals' stakes (decision H): what a summon took (the seal, the splitters, the offering),
 * kept from the payment until its boss spawns; a stop or a crash in between turns it into items owed. Overworld data
 * {@value #NAME}.
 */
public final class PendingItems extends SavedData {
    public static final String NAME = "celestialascent_pending_items";
    private static final Factory<PendingItems> FACTORY = new Factory<>(PendingItems::new, PendingItems::load, null);

    /** A summon's stake: who paid and what was taken. */
    public record Ritual(UUID payer, List<ItemStack> items) {}

    private final Map<UUID, List<ItemStack>> owed = new LinkedHashMap<>();
    private final Map<UUID, Ritual> rituals = new LinkedHashMap<>();

    public static PendingItems get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(FACTORY, NAME);
    }

    /** Owes these stacks (copies; empty ones skipped) to the player. Marks the store dirty only if something was added. */
    public void add(UUID player, Collection<ItemStack> stacks) {
        List<ItemStack> copies = stacks.stream().filter(s -> !s.isEmpty()).map(ItemStack::copy).toList();
        if (copies.isEmpty()) return;
        owed.computeIfAbsent(player, k -> new ArrayList<>()).addAll(copies);
        setDirty();
    }

    /** What is owed to the player (copies). */
    public List<ItemStack> of(UUID player) {
        return owed.getOrDefault(player, List.of()).stream().map(ItemStack::copy).toList();
    }

    /** Takes what is owed to the player out of the store. */
    public List<ItemStack> take(UUID player) {
        List<ItemStack> list = owed.remove(player);
        if (list == null) return List.of();
        setDirty();
        return list;
    }

    /**
     * Gives the player what is owed: into the inventory, the rest dropped at their feet; a line says so. False if nothing was
     * owed, or the player is dead (on the death screen: their inventory would be lost with the respawn, which delivers it,
     * TrialEvents.onRespawn).
     */
    public boolean deliver(ServerPlayer p) {
        if (p.isDeadOrDying()) return false;
        List<ItemStack> list = take(p.getUUID());
        if (list.isEmpty()) return false;
        for (ItemStack s : list) {
            p.getInventory().add(s);
            if (!s.isEmpty()) p.drop(s, false);
        }
        p.sendSystemMessage(Component.translatable("trial.celestialascent.delivered").withStyle(ChatFormatting.GOLD));
        return true;
    }

    /** What a summon at {@code tier} takes: its seals, its splitters of {@code boss} (both none at tier I), and the offering. */
    public static List<ItemStack> ritualCost(AscensionTier tier, ResourceLocation boss, ItemStack offering) {
        List<ItemStack> out = new ArrayList<>();
        if (tier.seals() > 0) out.add(new ItemStack(AscensionItems.SEAL.get(), tier.seals()));
        if (tier.splitters() > 0) out.add(AscensionItems.splitter(boss, tier.splitters()));
        if (!offering.isEmpty()) out.add(offering.copy());
        return out;
    }

    /** Records a summon's stake as it is paid; its id, or null for a creative payer (who paid nothing) or an empty stake. */
    public @Nullable UUID ritualPaid(Player payer, List<ItemStack> stacks) {
        if (payer.getAbilities().instabuild) return null;
        List<ItemStack> copies = stacks.stream().filter(s -> !s.isEmpty()).map(ItemStack::copy).toList();
        if (copies.isEmpty()) return null;
        UUID id = UUID.randomUUID();
        rituals.put(id, new Ritual(payer.getUUID(), copies));
        setDirty();
        return id;
    }

    /**
     * The summon's boss spawned: its stake is spent. True if the stake was still pending; false for a null id (a creative
     * payer's summon, or an empty stake) or a stake no longer pending (refunded at a stop or after a crash before this late
     * spawn: its payer got it back, so the caller can tell).
     */
    public boolean ritualDone(@Nullable UUID id) {
        if (id == null || rituals.remove(id) == null) return false;
        setDirty();
        return true;
    }

    public Map<UUID, Ritual> rituals() {
        return Map.copyOf(rituals);
    }

    /** At a stop, or found at a start (a crash): every pending stake becomes items owed to its payer. Returns how many. */
    public int refundRituals() {
        int n = rituals.size();
        for (Ritual r : rituals.values()) add(r.payer(), r.items());
        rituals.clear();
        if (n > 0) setDirty();
        return n;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag owedList = new ListTag();
        owed.forEach((player, stacks) -> {
            CompoundTag t = new CompoundTag();
            t.putUUID("Player", player);
            t.put("Items", writeStacks(stacks, registries));
            owedList.add(t);
        });
        tag.put("Owed", owedList);
        ListTag ritualList = new ListTag();
        rituals.forEach((id, r) -> {
            CompoundTag t = new CompoundTag();
            t.putUUID("Id", id);
            t.putUUID("Payer", r.payer());
            t.put("Items", writeStacks(r.items(), registries));
            ritualList.add(t);
        });
        tag.put("Rituals", ritualList);
        return tag;
    }

    /** Public for the reload tests. */
    public static PendingItems load(CompoundTag tag, HolderLookup.Provider registries) {
        PendingItems out = new PendingItems();
        for (Tag t : tag.getList("Owed", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) t;
            if (!c.hasUUID("Player")) continue;
            List<ItemStack> stacks = readStacks(c.getList("Items", Tag.TAG_COMPOUND), registries);
            if (!stacks.isEmpty()) out.owed.put(c.getUUID("Player"), new ArrayList<>(stacks));
        }
        for (Tag t : tag.getList("Rituals", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) t;
            if (!c.hasUUID("Id") || !c.hasUUID("Payer")) continue;
            List<ItemStack> stacks = readStacks(c.getList("Items", Tag.TAG_COMPOUND), registries);
            if (!stacks.isEmpty()) out.rituals.put(c.getUUID("Id"), new Ritual(c.getUUID("Payer"), stacks)); // nothing readable: no stake
        }
        return out;
    }

    static ListTag writeStacks(List<ItemStack> stacks, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        for (ItemStack s : stacks) if (!s.isEmpty()) list.add(s.save(registries));
        return list;
    }

    static List<ItemStack> readStacks(ListTag list, HolderLookup.Provider registries) {
        List<ItemStack> out = new ArrayList<>();
        for (Tag t : list) {
            ItemStack s = ItemStack.parseOptional(registries, (CompoundTag) t);
            if (!s.isEmpty()) out.add(s);
        }
        return List.copyOf(out);
    }
}

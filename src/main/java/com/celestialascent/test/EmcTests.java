package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.compat.Emc;
import com.celestialascent.compat.ProjectECompat;
import com.celestialascent.core.CAReg;
import com.celestialascent.core.station.StationRecipe;
import com.celestialascent.core.station.StationType;
import com.celestialascent.datagen.EmcGen;
import com.celestialascent.titans.Titans;
import com.celestialascent.weapons.Consumables;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.Reader;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;

/**
 * ProjectE EMC without ProjectE: our fixed values plus ProjectE's values for the vanilla items we use, worked
 * through every crafting, station and brewing recipe we register the way ProjectE does it. No recipe may make
 * something worth more than its ingredients (ProjectE logs that as an "EMC Exploit": craft, sell, repeat).
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class EmcTests {
    private EmcTests() {}

    private static final Logger LOG = LoggerFactory.getLogger("celestialascent/emc");

    /** ProjectE 1.1.0's EMC (its pregenerated_emc.json) for the vanilla items and potions our recipes use. */
    static final Map<String, Long> VANILLA = Map.ofEntries(
            Map.entry("minecraft:amethyst_block", 128L),
            Map.entry("minecraft:amethyst_shard", 32L),
            Map.entry("minecraft:anvil", 7_936L),
            Map.entry("minecraft:beacon", 139_461L),
            Map.entry("minecraft:blast_furnace", 1_291L),
            Map.entry("minecraft:blaze_powder", 768L),
            Map.entry("minecraft:blaze_rod", 1_536L),
            Map.entry("minecraft:blue_ice", 81L),
            Map.entry("minecraft:book", 160L),
            Map.entry("minecraft:bow", 48L),
            Map.entry("minecraft:chest", 64L),
            Map.entry("minecraft:compass", 1_088L),
            Map.entry("minecraft:crossbow", 426L),
            Map.entry("minecraft:crying_obsidian", 768L),
            Map.entry("minecraft:diamond", 8_192L),
            Map.entry("minecraft:echo_shard", 192L),
            Map.entry("minecraft:emerald_block", 147_456L),
            Map.entry("minecraft:ender_eye", 1_792L),
            Map.entry("minecraft:ender_pearl", 1_024L),
            Map.entry("minecraft:glass_bottle", 1L),
            Map.entry("minecraft:glowstone_dust", 384L),
            Map.entry("minecraft:gold_ingot", 2_048L),
            Map.entry("minecraft:iron_block", 2_304L),
            Map.entry("minecraft:iron_ingot", 256L),
            Map.entry("minecraft:lightning_rod", 384L),
            Map.entry("minecraft:lodestone", 57_352L), // B2b: the Trial Altar's; 8 chiseled stone bricks (1 each) and a netherite ingot (57,344)
            Map.entry("minecraft:magma_cream", 800L),
            Map.entry("minecraft:nautilus_shell", 1_024L),
            Map.entry("minecraft:nether_star", 139_264L),
            Map.entry("minecraft:netherite_axe", 89_425L),
            Map.entry("minecraft:netherite_block", 516_096L),
            Map.entry("minecraft:netherite_boots", 97_609L),
            Map.entry("minecraft:netherite_chestplate", 130_377L),
            Map.entry("minecraft:netherite_helmet", 105_801L),
            Map.entry("minecraft:netherite_ingot", 57_344L),
            Map.entry("minecraft:netherite_leggings", 122_185L),
            Map.entry("minecraft:netherite_pickaxe", 89_425L),
            Map.entry("minecraft:netherite_scrap", 12_288L),
            Map.entry("minecraft:netherite_sword", 81_229L),
            Map.entry("minecraft:obsidian", 64L),
            Map.entry("minecraft:polished_blackstone_bricks", 4L),
            Map.entry("minecraft:prismarine_shard", 256L),
            Map.entry("minecraft:red_wool", 48L),
            Map.entry("minecraft:redstone", 64L),
            Map.entry("minecraft:sculk_catalyst", 8_040L),
            Map.entry("minecraft:acacia_planks", 8L),
            Map.entry("minecraft:bamboo_planks", 8L),
            Map.entry("minecraft:birch_planks", 8L),
            Map.entry("minecraft:cherry_planks", 8L),
            Map.entry("minecraft:crimson_planks", 8L),
            Map.entry("minecraft:dark_oak_planks", 8L),
            Map.entry("minecraft:jungle_planks", 8L),
            Map.entry("minecraft:mangrove_planks", 8L),
            Map.entry("minecraft:oak_planks", 8L),
            Map.entry("minecraft:spruce_planks", 8L),
            Map.entry("minecraft:warped_planks", 8L),
            Map.entry("potion:minecraft:awkward", 9L));

    /**
     * Our items without EMC: blocks that only exist in structures (the Trial's arena blocks too), ores (ProjectE gives
     * vanilla ores none either), and the Ascension trophy (a unique reward).
     */
    static final Set<String> NO_EMC = Set.of("frost_altar", "tide_altar", "storm_altar", "magma_altar", "seraph_altar", "leviathan_altar",
            "herald_altar", "imperial_pylon", "imperial_barrier", "empty_throne", "relic_pedestal", "star_gate_frame", "star_gate_pedestal",
            "stardust_ore", "void_essence_ore", "lore_tablet", "ascension_trophy", "trial_stone", "trial_bricks", "trial_lamp", "return_beacon", "rush_trophy",
            "zenith_stone", "zenith_seam_stone", "zenith_bricks", "zenith_lamp");

    /** One ingredient slot: any one of {@code options}, {@code amount} times. */
    record Input(List<String> options, int amount) {}

    /** {@code inputs} make {@code count} of {@code output}. */
    record Conv(String what, List<Input> inputs, String output, int count) {}

    static String key(Item item) {
        return BuiltInRegistries.ITEM.getKey(item).toString();
    }

    static String key(Holder<Potion> potion) {
        return "potion:" + potion.unwrapKey().orElseThrow().location();
    }

    static Input input(Ingredient ing, int amount) {
        return new Input(Arrays.stream(ing.getItems()).map(s -> key(s.getItem())).distinct().toList(), amount);
    }

    /** Every recipe we register: crafting (from the recipe manager), every station recipe example, brewing. */
    static List<Conv> recipes(GameTestHelper h) {
        List<Conv> out = new ArrayList<>();
        for (RecipeHolder<?> r : h.getLevel().getRecipeManager().getRecipes()) {
            if (!r.id().getNamespace().equals(CelestialAscent.MODID)) continue;
            ItemStack result = r.value().getResultItem(h.getLevel().registryAccess());
            List<Input> in = r.value().getIngredients().stream().filter(i -> !i.isEmpty()).map(i -> input(i, 1)).toList();
            out.add(new Conv("recipe " + r.id(), in, key(result.getItem()), result.getCount()));
        }
        for (StationType type : StationType.all()) {
            for (StationRecipe r : type.recipes) {
                for (StationRecipe.Example ex : r.examples().get()) {
                    List<Input> in = new ArrayList<>();
                    in.add(new Input(List.of(key(ex.base().getItem())), 1));
                    for (StationRecipe.Mat m : r.mats()) in.add(input(m.ingredient(), m.count()));
                    out.add(new Conv(type.id + ": " + key(ex.base().getItem()) + " -> " + key(ex.result().getItem()), in, key(ex.result().getItem()), 1));
                }
            }
        }
        // A brewing stand turns three potions and one ingredient into three potions.
        for (Consumables.Mix m : Consumables.MIXES) {
            out.add(new Conv("brewing " + key(m.from()) + " + " + key(m.ingredient().get().asItem()),
                    List.of(new Input(List.of(key(m.from())), 3), new Input(List.of(key(m.ingredient().get().asItem())), 1)), key(m.to()), 3));
        }
        return out;
    }

    static Map<String, Long> fixedValues() {
        Map<String, Long> fixed = new HashMap<>(VANILLA);
        Emc.VALUES.forEach((item, v) -> fixed.put(key(item.asItem()), v));
        return fixed;
    }

    /** What the ingredients cost, or null while one has no value. A slot with options costs its cheapest option. */
    static Long cost(Conv c, Map<String, Long> values) {
        long sum = 0;
        for (Input in : c.inputs()) {
            Long best = in.options().stream().map(values::get).filter(v -> v != null).min(Long::compare).orElse(null);
            if (best == null) return null;
            sum += best * in.amount();
        }
        return sum;
    }

    /** Fixed values, then every item without one gets its cheapest recipe's cost (ProjectE's rule), until nothing changes. */
    static Map<String, Long> resolve(List<Conv> convs, Map<String, Long> fixed) {
        Map<String, Long> values = new HashMap<>(fixed);
        boolean changed = true;
        while (changed) {
            changed = false;
            for (Conv c : convs) {
                if (fixed.containsKey(c.output())) continue;
                Long cost = cost(c, values);
                if (cost == null) continue;
                long v = cost / c.count();
                Long old = values.get(c.output());
                if (old == null || v < old) {
                    values.put(c.output(), v);
                    changed = true;
                }
            }
        }
        return values;
    }

    /** No recipe makes anything worth more than its ingredients, and every item of ours (but world-only blocks) has EMC. */
    @GameTest(template = CoreTests.FLOOR)
    public static void craftingNeverCreatesEmc(GameTestHelper h) {
        List<Conv> convs = recipes(h);
        Map<String, Long> fixed = fixedValues();
        Map<String, Long> values = resolve(convs, fixed);
        List<String> problems = new ArrayList<>();
        int stations = 0;
        for (Conv c : convs) {
            Long cost = cost(c, values);
            if (cost == null) {
                problems.add(c.what() + ": an ingredient has no EMC " + c.inputs().stream().flatMap(i -> i.options().stream())
                        .filter(k -> !values.containsKey(k)).toList() + " (add vanilla items to EmcTests.VANILLA)");
                continue;
            }
            long out = values.getOrDefault(c.output(), 0L) * c.count();
            if (out > cost) problems.add(c.what() + ": makes " + out + " EMC from " + cost);
            if (!c.what().startsWith("recipe ") && !c.what().startsWith("brewing ")) stations++;
        }
        for (var holder : CAReg.ITEMS.getEntries()) {
            String id = key(holder.get());
            if (!NO_EMC.contains(holder.getId().getPath()) && values.getOrDefault(id, 0L) <= 0) problems.add(id + " has no EMC");
        }
        Map<String, Long> ours = new TreeMap<>();
        values.forEach((k, v) -> {
            if (k.startsWith(CelestialAscent.MODID + ":") || k.startsWith("potion:" + CelestialAscent.MODID)) ours.put(k, v);
        });
        LOG.info("EMC of our items and potions: {}", ours);
        h.assertTrue(problems.isEmpty(), problems.size() + " EMC problems: " + String.join("; ", problems));
        h.assertTrue(stations > 100, "station recipes checked: " + stations);
        CoreTests.eq(h, 250_000L, values.get(key(Titans.TITAN_SHARD.get())), "titan shard (the codex quotes it)");
        h.succeed();
    }

    /**
     * Only with ProjectE installed (drop its jar into run/mods; without it this passes without checks): ProjectE's own
     * value of every item of ours equals the one worked out above, and worn armor is repaired from transmutation EMC
     * at {@link ProjectECompat#costPerPoint}, at most 5 points a time.
     */
    @GameTest(template = CoreTests.FLOOR)
    public static void projectEAgreesAndRepairs(GameTestHelper h) {
        if (!net.neoforged.fml.ModList.get().isLoaded("projecte")) {
            h.succeed();
            return;
        }
        h.assertTrue(ProjectECompat.available(), "ProjectE API found");
        Map<String, Long> values = resolve(recipes(h), fixedValues());
        List<String> differ = new ArrayList<>();
        for (var holder : CAReg.ITEMS.getEntries()) {
            long ours = values.getOrDefault(key(holder.get()), 0L), projectE = ProjectECompat.value(holder.get());
            if (ours != projectE) differ.add(key(holder.get()) + ": ours " + ours + ", ProjectE " + projectE);
        }
        h.assertTrue(differ.isEmpty(), "ProjectE values differ: " + differ);

        // A player that never joins: in dev, ProjectE's login packets cannot go through a mock player's connection.
        ServerPlayer p = new ServerPlayer(h.getLevel().getServer(), h.getLevel(), new GameProfile(UUID.randomUUID(), "emc-test"),
                ClientInformation.createDefault());
        ItemStack chest = new ItemStack(Titans.CHESTPLATE.get());
        chest.setDamageValue(10);
        p.setItemSlot(EquipmentSlot.CHEST, chest);
        long cost = ProjectECompat.costPerPoint(ProjectECompat.value(Titans.CHESTPLATE.get()), chest.getMaxDamage());
        h.assertTrue(ProjectECompat.setEmc(p, BigInteger.valueOf(cost * 3 + 1)), "EMC set through the knowledge capability");
        ProjectECompat.repair(p);
        ItemStack worn = p.getItemBySlot(EquipmentSlot.CHEST);
        CoreTests.eq(h, 7, worn.getDamageValue(), "3 points repaired with EMC for 3");
        CoreTests.eq(h, BigInteger.ONE, ProjectECompat.emc(p), "EMC spent");
        ProjectECompat.setEmc(p, BigInteger.valueOf(cost * 100));
        ProjectECompat.repair(p);
        CoreTests.eq(h, 2, worn.getDamageValue(), "at most 5 points per repair");
        CoreTests.eq(h, BigInteger.valueOf(cost * 95), ProjectECompat.emc(p), "5 points paid");
        h.succeed();
    }

    /** Our brewing mixes are really registered (the EMC check above relies on the list). */
    @GameTest(template = CoreTests.FLOOR)
    public static void brewingMixesAreRegistered(GameTestHelper h) {
        for (Consumables.Mix m : Consumables.MIXES) {
            ItemStack out = h.getLevel().potionBrewing().mix(new ItemStack(m.ingredient().get()), PotionContents.createItemStack(Items.POTION, m.from()));
            PotionContents pc = out.get(net.minecraft.core.component.DataComponents.POTION_CONTENTS);
            h.assertTrue(pc != null && pc.is(m.to()), key(m.from()) + " + " + key(m.ingredient().get().asItem()) + " brews " + key(m.to()));
        }
        h.succeed();
    }

    /** The committed pe_custom_conversions file is what datagen would write now (fixed values and station conversions). */
    @GameTest(template = CoreTests.FLOOR)
    public static void emcDataIsUpToDate(GameTestHelper h) {
        Optional<Resource> res = h.getLevel().getServer().getResourceManager()
                .getResource(ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, EmcGen.PATH));
        h.assertTrue(res.isPresent(), EmcGen.PATH + " is missing: run ./gradlew runData");
        try (Reader r = res.get().openAsReader()) {
            JsonElement committed = JsonParser.parseReader(r);
            h.assertTrue(committed.equals(EmcGen.json()), EmcGen.PATH + " is out of date: run ./gradlew runData");
        } catch (java.io.IOException e) {
            h.fail("cannot read " + EmcGen.PATH + ": " + e);
        }
        h.assertTrue(!Emc.stationConversions().isEmpty(), "station conversions");
        h.succeed();
    }
}
